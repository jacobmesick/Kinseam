/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Silk Ribbon brush
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.GeneralPath;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.alchemy.core.*;

/**
 * Silk Ribbon: one stroke becomes a ribbon of many fine, translucent strands. Colour flows
 * down every strand through a palette (your two colours, a spectrum, or a palette from the
 * Colour Palette window), moving with the music. Phase sets how the strands move: together
 * as one smooth band, or each on its own timing so they drift apart and cross. Weave sets
 * how colour is shared: flowing waves down the ribbon, or every strand its own colour.
 * <p>
 * Each strand is split into pieces; each piece is an ordinary shape with a small gradient
 * from its start colour to its end colour, so the ribbon stays pure vector. The pieces are
 * made once and moved in place every frame.
 */
public class SilkRibbon extends AlcModule implements AlcConstants {

    static final String TWO = "Your two colours", SPECTRUM = "Spectrum";

    // ---- Settings
    private int strands = 30;    // new strokes
    private int width = 60;      // px
    private int phase = 30;      // 0..100
    private int weave = 0;       // 0..100
    private int flow = 40;       // 0..100: colour speed
    private int kick = 60;
    private int bass = 50;
    private int sparkle = 40;
    private String colours = TWO;

    private static final float SAMPLE = 3f;       // px between pen samples
    private static final float SPINE = 8f;        // px between spine points (the sway is ~200 px long, so 8 is smooth)
    private static final float PIECE = 32f;       // px of spine per piece
    private static final int MAX_PIECES = 12;     // per strand: each piece blends its colours, so few are enough
    private static final float LINE = 1.3f;       // strand thickness, px
    private static final double BANDS = 1.6;      // palette cycles along a strand
    private static final int GROUPS = 8;          // strands of similar colour share one shape per piece
    private static final int MIN_GROUPS = 3;      // the fewest colour groups a ribbon goes down to
    private static final int SHAPE_BUDGET = 480;  // shapes for all live ribbons before they share fewer groups
    private static final int STRAND_BUDGET = 180; // strands for all live ribbons before each draws fewer
    private static final int MIN_STRANDS = 10;    // the fewest strands a ribbon draws
    private static final int PARKED = 2000;         // undone ribbons kept, so a redo brings them back moving

    /** One stroke's ribbon */
    private final class Ribbon {

        final List<float[]> pts = new ArrayList<float[]>();   // x, y, pressure
        final int n;
        final double[] rnd, jit, rPh, rFq;
        final AlcShape[][] pieces;   // [group][piece]
        final int groups;
        int pieceCount;
        Color[] pal;
        float[] spark;          // per strand: extra brightness, decays
        // the pen's line laid out evenly, kept until the pen adds to it
        int laidPts = -1;
        float[][] spine;
        float[] nx, ny, pr;
        double[] taper;

        Ribbon(long seed) {
            n = strands;
            Random r = new Random(seed);
            rnd = new double[n];
            jit = new double[n];
            rPh = new double[n];
            rFq = new double[n];
            spark = new float[n];
            for (int k = 0; k < n; k++) {
                rnd[k] = r.nextDouble();
                jit[k] = r.nextGaussian();
                rPh[k] = r.nextDouble() * Math.PI * 2;
                rFq[k] = 2 + r.nextDouble() * 4;
            }
            groups = Math.min(GROUPS, n);
            pieces = new AlcShape[groups][MAX_PIECES];
            pal = palette();
        }
    }

    private Ribbon drawing;
    private final List<Ribbon> live = new ArrayList<Ribbon>();
    private final List<Ribbon> parked = new ArrayList<Ribbon>();   // undone or cleared, newest last
    private double swayT, flowPos;
    private long lastFrame;
    // the music
    private float kickEnv, bassEnv, changeEnv, quiet = 1f;
    private int lastKick, lastHat;
    private long loudAt;
    private final Random sparkRandom = new Random();
    private static final float QUIET = 0.06f;     // how fast things move in silence
    private AlcToolBarSubSection subToolBarSection;
    private AlcSubComboBox colourBox;
    private boolean fillingList;

    public SilkRibbon() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        lastKick = audio.getKickCount();
        lastHat = audio.getHatCount();
        loudAt = AlcTime.ms();
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                live.clear();
                parked.clear();
            }
        });
        AlcPalettes.addListener(new Runnable() {

            public void run() {
                fillColourList();
            }
        });
        AlcClockTimer timer = new AlcClockTimer(16, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                animate();
            }
        });
        lastFrame = AlcTime.ms();
        timer.start();
    }

    @Override
    protected void reselect() {
        toolBar.addSubToolBarSection(subToolBarSection);
    }

    @Override
    protected void cleared() {
        park(live);   // an undone Clear brings them back
        live.clear();
    }

    /** Keep ribbons that left the canvas, so a redo can bring them back moving */
    private void park(List<Ribbon> rs) {
        for (Ribbon r : rs) {
            if (r.pieceCount > 0 && r != drawing) {
                parked.add(r);
            }
        }
        while (parked.size() > PARKED) {
            parked.remove(0);
        }
    }

    // ---------------------------------------------------------------- UI

    private AlcSubSlider slider(String name, int min, int max, int value, String tip) {
        AlcSubSlider s = new AlcSubSlider(name, min, max, value);
        s.setToolTipText(tip);
        subToolBarSection.add(s);
        return s;
    }

    private void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);
        colourBox = new AlcSubComboBox("Colours");
        colourBox.setToolTipText("Where the colours come from (new strokes): your two colours, a spectrum, or a palette from the Colour Palette window");
        fillColourList();
        colourBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (!fillingList) {
                    Object o = colourBox.getComboBox().getSelectedItem();
                    colours = o == null ? TWO : o.toString();
                }
            }
        });
        subToolBarSection.add(colourBox);
        final AlcSubSlider st = slider("Strands", 10, 80, strands, "How many strands in a ribbon (new strokes): more is silkier and costs more");
        final AlcSubSlider wi = slider("Width", 10, 200, width, "How wide the ribbon is");
        final AlcSubSlider ph = slider("Phase", 0, 100, phase, "0: the strands sway together as one band. 100: each has its own timing, so they drift apart and cross");
        final AlcSubSlider we = slider("Weave", 0, 100, weave, "0: colour flows down the ribbon in waves. 100: every strand its own colour, like woven threads");
        final AlcSubSlider fl = slider("Flow", 0, 100, flow, "How fast the colour flows down the strands");
        final AlcSubSlider ki = slider("Kick", 0, 100, kick, "A kick surges the colour flow and swells the ribbon");
        final AlcSubSlider ba = slider("Bass", 0, 100, bass, "The bass makes the ribbon breathe wider");
        final AlcSubSlider sp = slider("Sparkle", 0, 100, sparkle, "Hats make a few strands flare brighter");
        ChangeListener l = new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                strands = st.getValue();
                width = wi.getValue();
                phase = ph.getValue();
                weave = we.getValue();
                flow = fl.getValue();
                kick = ki.getValue();
                bass = ba.getValue();
                sparkle = sp.getValue();
            }
        };
        for (AlcSubSlider x : new AlcSubSlider[]{st, wi, ph, we, fl, ki, ba, sp}) {
            x.addChangeListener(l);
        }
    }

    /** The Colours list: built-ins, then the palettes; keeps the choice by name */
    private void fillColourList() {
        if (colourBox == null) {
            return;
        }
        fillingList = true;
        try {
            colourBox.removeAllItems();
            colourBox.addItem(TWO);
            colourBox.addItem(SPECTRUM);
            List<String> names = AlcPalettes.names();
            for (String n : names) {
                colourBox.addItem(n);
            }
            if (!colours.equals(TWO) && !colours.equals(SPECTRUM) && !names.contains(colours)) {
                colours = TWO;   // its palette was deleted or renamed
            }
            colourBox.getComboBox().setSelectedItem(colours);
        } finally {
            fillingList = false;
        }
    }

    /** The colours a new ribbon flows through */
    private Color[] palette() {
        if (SPECTRUM.equals(colours)) {
            return SilkMath.spectrum();
        }
        if (!TWO.equals(colours)) {
            List<Color> c = AlcPalettes.colours(colours);
            if (c != null && !c.isEmpty()) {
                return c.toArray(new Color[c.size()]);
            }
        }
        return new Color[]{canvas.getColor(), canvas.getSecondColor()};
    }

    // ---------------------------------------------------------------- drawing

    @Override
    public void mousePressed(MouseEvent e) {
        drawing = new Ribbon(System.nanoTime());
        live.add(drawing);
        drawing.pts.add(new float[]{e.getX(), e.getY(), pressure()});
    }

    private float pressure() {
        float p = canvas.getPenPressure();
        return p <= 0 ? 1f : Math.max(0.2f, Math.min(1f, p));
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        Ribbon r = drawing;
        if (r == null) {
            return;
        }
        float[] last = r.pts.get(r.pts.size() - 1);
        float dx = e.getX() - last[0], dy = e.getY() - last[1];
        float d = (float) Math.hypot(dx, dy);
        if (d < SAMPLE) {
            return;
        }
        int steps = (int) (d / SAMPLE);
        float p = pressure();
        for (int i = 1; i <= steps; i++) {
            r.pts.add(new float[]{last[0] + dx * i / steps, last[1] + dy * i / steps, p});
        }
        update(r);
        canvas.redraw();
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        Ribbon r = drawing;
        if (r == null) {
            return;
        }
        drawing = null;
        update(r);
        if (r.pieceCount == 0) {
            live.remove(r);   // a tap: nothing to draw
        }
        canvas.commitShapes();
        canvas.redraw();
    }

    // ---------------------------------------------------------------- motion

    private void animate() {
        long now = AlcTime.ms();
        double dt = Math.min(0.1, (now - lastFrame) / 1000.0);
        lastFrame = now;
        listen(now, (float) dt);
        swayT += dt * quiet;
        flowPos += dt * flow / 100.0 * 0.6 * (1 + kick / 100.0 * 2 * kickEnv) * quiet;
        if (live.isEmpty() && parked.isEmpty()) {
            return;
        }
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        // redone (or an undone Clear): back on the canvas, so back to moving
        for (Iterator<Ribbon> pi = parked.iterator(); pi.hasNext();) {
            Ribbon r = pi.next();
            if (on.containsKey(r.pieces[0][0])) {
                pi.remove();
                live.add(r);
            }
        }
        Iterator<Ribbon> it = live.iterator();
        final List<Ribbon> todo = new ArrayList<Ribbon>();
        while (it.hasNext()) {
            Ribbon r = it.next();
            if (r == drawing) {
                continue;   // the pen moves it
            }
            if (r.pieceCount == 0 || !on.containsKey(r.pieces[0][0])) {
                it.remove();   // undone or cleared
                if (r.pieceCount > 0) {
                    park(java.util.Collections.singletonList(r));
                }
                continue;
            }
            todo.add(r);
        }
        if (!todo.isEmpty()) {
            // Kinseam: the ribbons are worked out at once, shared between the cores, then
            // handed to the canvas here on the Swing thread in their order
            final Laid[] laid = new Laid[todo.size()];
            final int count = live.size();
            AlcParallel.forEach(laid.length, new java.util.function.IntConsumer() {

                public void accept(int i) {
                    laid[i] = lay(todo.get(i), count);
                }
            });
            for (int i = 0; i < laid.length; i++) {
                apply(todo.get(i), laid[i]);
            }
            canvas.requestRedraw();
        }
    }

    /** The music: kick, bass, Change, hats and silence */
    private void listen(long now, float dt) {
        int kc = audio.getKickCount(), hc = audio.getHatCount();
        kickEnv = kc != lastKick ? 1f : kickEnv * (float) Math.exp(-dt * 5);
        lastKick = kc;
        bassEnv = Math.max(audio.getBass(), bassEnv * (float) Math.exp(-dt * 5));
        changeEnv = Math.max(audio.getFlux(), changeEnv * (float) Math.exp(-dt * 4));
        boolean hat = hc != lastHat;
        lastHat = hc;
        float fade = (float) Math.exp(-dt / 0.15);   // a sparkle dies away over ~150 ms
        for (Ribbon r : live) {
            for (int k = 0; k < r.n; k++) {
                r.spark[k] *= fade;
            }
            if (hat && sparkle > 0) {
                int count = Math.max(1, Math.round(r.n * sparkle / 100f * 0.12f));
                for (int i = 0; i < count; i++) {
                    r.spark[sparkRandom.nextInt(r.n)] = 0.6f * sparkle / 100f;
                }
            }
        }
        // silence: everything slows to a drift (never stops, never fades) and wakes with the music
        if (audio.getLevel() >= 0.01f) {
            loudAt = now;
        }
        float want = now - loudAt > 1000 ? QUIET : 1f;
        quiet += (want - quiet) * Math.min(1f, dt / 1.5f * 3f);
    }

    /** A ribbon worked out for one frame: what each [group][piece] shows (no path: made empty) */
    private static final class Laid {

        final int pc;
        final GeneralPath[][] path;
        final Color[][] from, to;
        final float[][][] line;   // x0, y0, x1, y1 of the gradient
        final int[] alpha;

        Laid(int groups, int pc) {
            this.pc = pc;
            path = new GeneralPath[groups][pc];
            from = new Color[groups][pc];
            to = new Color[groups][pc];
            line = new float[groups][pc][];
            alpha = new int[groups];
        }
    }

    private void update(Ribbon r) {
        apply(r, lay(r, live.size()));
    }

    /** The pen's line laid out evenly, with its normals and pressure */
    private static void spine(Ribbon r) {
        if (r.laidPts == r.pts.size()) {
            return;
        }
        float[][] spine = SilkMath.resample(r.pts, SPINE);
        int m = spine.length;
        float[] nx = new float[m], ny = new float[m], pr = new float[m];
        double[] taper = new double[m];
        for (int i = 0; i < m && m > 1; i++) {
            int a = Math.max(0, i - 1), b = Math.min(m - 1, i + 1);
            float dx = spine[b][0] - spine[a][0], dy = spine[b][1] - spine[a][1];
            float d = (float) Math.hypot(dx, dy);
            if (d < 1e-6f) {
                d = 1;
            }
            nx[i] = -dy / d;
            ny[i] = dx / d;
            pr[i] = r.pts.get(Math.round(i / (float) (m - 1) * (r.pts.size() - 1)))[2];
            taper[i] = SilkMath.taper(i / (double) (m - 1));
        }
        r.spine = spine;
        r.nx = nx;
        r.ny = ny;
        r.pr = pr;
        r.taper = taper;
        r.laidPts = r.pts.size();
    }

    /** Work out every strand's pieces for now, with this many ribbons live (any thread: touches only this ribbon); null: too short */
    private Laid lay(Ribbon r, int ribbons) {
        spine(r);
        float[][] spine = r.spine;
        int m = spine.length;
        if (m < 2) {
            return null;
        }
        double len = (m - 1) * SPINE;
        int pc = Math.max(1, Math.min(MAX_PIECES, (int) Math.ceil(len / PIECE)));
        if (pc < r.pieceCount) {
            pc = r.pieceCount;   // pieces only ever grow
        }
        float[] nx = r.nx, ny = r.ny, pr = r.pr;
        double ph = Math.min(1, phase / 100.0 + 0.4 * changeEnv);
        double wv = weave / 100.0;
        double swell = (1 + 0.18 * kick / 100.0 * kickEnv) * (1 + 0.25 * bass / 100.0 * bassEnv);
        double[] hw = new double[m];
        for (int i = 0; i < m; i++) {
            double s = i / (double) (m - 1);
            hw[i] = width / 2.0 * pr[i] * r.taper[i] * (0.75 + 0.25 * Math.sin(s * 7 + 1 + swayT * 0.8)) * swell;
        }
        Laid out = new Laid(r.groups, pc);
        final double[] off = new double[r.n];
        double[] alpha = new double[r.n];
        for (int k = 0; k < r.n; k++) {
            double u = r.n == 1 ? 0 : -1 + 2.0 * k / (r.n - 1);
            off[k] = SilkMath.colourOffset(u, wv, r.rnd[k], r.jit[k]);
            alpha[k] = SilkMath.sheenAlpha(u) + r.spark[k];
        }
        // strands of similar colour go together: one shape per group per piece (far fewer
        // shapes to paint). At Weave 0 the groups are neighbouring strands.
        // a crowded canvas: each ribbon draws an even pick of its strands (same width, fewer lines)
        int ns = Math.max(Math.min(MIN_STRANDS, r.n), Math.min(r.n, STRAND_BUDGET / Math.max(1, ribbons)));
        Integer[] order = new Integer[ns];
        for (int q = 0; q < ns; q++) {
            order[q] = ns == 1 ? 0 : (int) Math.round(q * (r.n - 1) / (double) (ns - 1));
        }
        java.util.Arrays.sort(order, new java.util.Comparator<Integer>() {

            public int compare(Integer a, Integer b) {
                return Double.compare(off[a] - Math.floor(off[a]), off[b] - Math.floor(off[b]));
            }
        });
        // the centre line of every strand that is drawn, for now
        float[][] sx = new float[r.n][], sy = new float[r.n][];
        for (int k : order) {
            double u = r.n == 1 ? 0 : -1 + 2.0 * k / (r.n - 1);
            sx[k] = new float[m];
            sy[k] = new float[m];
            for (int i = 0; i < m; i++) {
                double s = i / (double) (m - 1);
                double o = u * hw[i] + SilkMath.sway(s, swayT, u, ph, r.rPh[k], r.rFq[k], hw[i]);
                sx[k][i] = (float) (spine[i][0] + nx[i] * o);
                sy[k][i] = (float) (spine[i][1] + ny[i] * o);
            }
        }
        float h = LINE / 2;
        // many ribbons at once: each one merges its strands into fewer colour groups so the
        // frame keeps its time (the spare group shapes go empty)
        int ge = Math.max(Math.min(MIN_GROUPS, r.groups), Math.min(r.groups, SHAPE_BUDGET / (Math.max(1, ribbons) * MAX_PIECES)));
        for (int g = 0; g < r.groups; g++) {
            if (g >= ge && r.pieceCount >= pc) {
                break;   // spares that exist already only go empty
            }
            int from = g * ns / ge, to = (g + 1) * ns / ge;
            if (g >= ge) {
                from = to = ns;   // a new spare shape: made empty, kept for when there is room again
            }
            // the group's colour: the circular mean of its strands' offsets
            double cs = 0, sn = 0, al = 0;
            for (int q = from; q < to; q++) {
                int k = order[q];
                cs += Math.cos(off[k] * Math.PI * 2);
                sn += Math.sin(off[k] * Math.PI * 2);
                al += alpha[k];
            }
            double off0 = Math.atan2(sn, cs) / (Math.PI * 2);
            int a = (int) Math.round(Math.min(1, al / Math.max(1, to - from)) * 255);
            for (int j = 0; j < pc; j++) {
                int i0 = (int) Math.round(j * (m - 1) / (double) pc), i1 = (int) Math.round((j + 1) * (m - 1) / (double) pc);
                if (i1 <= i0) {
                    i1 = Math.min(m - 1, i0 + 1);
                }
                // each strand a filled thin strip: out along one edge, back along the other
                // (no stroke outline or round caps to work out every frame)
                GeneralPath p = new GeneralPath(GeneralPath.WIND_NON_ZERO, (to - from) * ((i1 - i0 + 1) * 2 + 2));
                for (int q = from; q < to; q++) {
                    int k = order[q];
                    for (int i = i0; i <= i1; i++) {
                        float x = sx[k][i] + nx[i] * h, y = sy[k][i] + ny[i] * h;
                        if (i == i0) {
                            p.moveTo(x, y);
                        } else {
                            p.lineTo(x, y);
                        }
                    }
                    for (int i = i1; i >= i0; i--) {
                        p.lineTo(sx[k][i] - nx[i] * h, sy[k][i] - ny[i] * h);
                    }
                    p.closePath();
                }
                float x0 = spine[i0][0], y0 = spine[i0][1], x1 = spine[i1][0], y1 = spine[i1][1];
                Color c0 = SilkMath.paletteAt(r.pal, off0 + i0 / (double) (m - 1) * BANDS - flowPos);
                Color c1 = SilkMath.paletteAt(r.pal, off0 + i1 / (double) (m - 1) * BANDS - flowPos);
                Color a0 = new Color(c0.getRed(), c0.getGreen(), c0.getBlue(), a);
                Color a1 = new Color(c1.getRed(), c1.getGreen(), c1.getBlue(), a);
                if (x0 == x1 && y0 == y1) {
                    x1 += 0.01f;   // a gradient needs two different points
                }
                out.path[g][j] = p;
                out.from[g][j] = a0;
                out.to[g][j] = a1;
                out.line[g][j] = new float[]{x0, y0, x1, y1};
            }
            out.alpha[g] = a;
            if (g >= ge) {
                java.util.Arrays.fill(out.path[g], null);   // a spare: empty
            }
        }
        return out;
    }

    /** Hand a worked-out ribbon to its shapes (Swing thread) */
    private void apply(Ribbon r, Laid l) {
        if (l == null) {
            return;
        }
        boolean create = r.pieceCount < l.pc;
        for (int g = 0; g < r.groups; g++) {
            boolean spare = l.path[g][0] == null;
            for (int j = 0; j < l.pc; j++) {
                AlcShape sh = r.pieces[g][j];
                if (spare && sh != null) {
                    sh.setPath(new GeneralPath());
                    if (!create) {
                        continue;
                    }
                }
                GeneralPath p = spare ? new GeneralPath() : l.path[g][j];
                Color a0 = l.from[g][j];
                float[] at = l.line[g][j];
                if (sh == null) {
                    sh = new AlcShape(p, a0, l.alpha[g], STYLE_FILL, 1);
                    r.pieces[g][j] = sh;
                    canvas.createShapes.add(sh);
                } else {
                    sh.setPath(p);
                }
                sh.setColor(a0);
                sh.setGradientPaint(new GradientPaint(at[0], at[1], a0, at[2], at[3], l.to[g][j]));
            }
        }
        if (create) {
            r.pieceCount = l.pc;
        }
    }
}
