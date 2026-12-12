/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Light Painting brush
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
 * Light Painting: a long-exposure photograph of a moving light. The stroke becomes a
 * glowing trail - a thin, nearly white core inside soft coloured halos - whose colour
 * drifts along it. Hats throw steel-wool sparks that arc down and fade, a kick strobes
 * the trail into dashes, the bass blooms the glow and busy music makes it flicker.
 * <p>
 * Like Silk Ribbon, the trail is pieces with a small gradient each, drawn as filled strips;
 * sparks are a pool of thin filled quads made with the stroke and reused.
 */
public class LightPainting extends AlcModule implements AlcConstants {

    static final String TWO = "Your two colours", SPECTRUM = "Spectrum";

    // ---- Settings
    private int width = 40;      // px, the whole glow
    private int glow = 60;
    private int flow = 30;
    private int bloom = 50;
    private int sparks = 50;
    private int strobe = 50;
    private int flicker = 30;
    private String colours = TWO;

    private static final float SAMPLE = 3f;       // px between pen samples
    private static final float SPINE = 6f;        // px between spine points
    private static final float PIECE = 16f;       // shortest piece, px
    private static final int MAX_PIECES = 24;
    private static final int CROWD = 8;           // more live trails than this: the faint outermost halo goes
    private static final int PIECE_BUDGET = 192;  // core pieces for all live trails before each uses fewer, longer ones
    private static final double BANDS = 1.2;      // palette cycles along a trail
    private static final int POOL = 40;           // sparks per trail
    private static final double GRAVITY = 520;    // px/s^2
    private static final int PARKED = 32;
    private static final float QUIET = 0.06f;
    // the layers, outer halo first (drawn underneath) to the core
    private static final double[] LAYER_W = {0.5, 0.33, 0.2, 0.09, 0.025};    // half width, x Width
    private static final double[] LAYER_A = {0.06, 0.10, 0.18, 0.5, 1.0};     // alpha (halos x Glow)
    private static final float[] LAYER_HOT = {0f, 0f, 0.1f, 0.3f, 0.8f};      // towards white
    private static final int LAYERS = 5;
    private static final int STROBED = 3;   // the inner halo and the core strobe; the outer glow lingers

    private static final class Spark {

        double x0, y0, vx, vy, life, off;
        long born = -1;
        AlcShape shape;
    }

    /** One stroke's trail */
    private final class Trail {

        final List<float[]> pts = new ArrayList<float[]>();   // x, y, pressure
        final AlcShape[][] pieces = new AlcShape[LAYERS][MAX_PIECES];
        final Spark[] pool = new Spark[POOL];
        final Random random;
        int pieceCount;
        float[][] spine;
        Color[] pal;

        Trail(long seed) {
            random = new Random(seed);
            pal = palette();
            for (int i = 0; i < POOL; i++) {
                pool[i] = new Spark();
            }
        }
    }

    private Trail drawing;
    private final List<Trail> live = new ArrayList<Trail>();
    private final List<Trail> parked = new ArrayList<Trail>();
    private double swayT, flowPos;
    private long lastFrame;
    private float kickEnv, bassEnv, changeEnv, quiet = 1f;
    private int lastKick, lastHat;
    private long loudAt;
    private final Random flick = new Random();
    private AlcToolBarSubSection subToolBarSection;
    private AlcSubComboBox colourBox;
    private boolean fillingList;

    public LightPainting() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        lastKick = audio.getKickCount();
        lastHat = audio.getHatCount();
        loudAt = System.currentTimeMillis();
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
        lastFrame = System.currentTimeMillis();
        timer.start();
    }

    @Override
    protected void reselect() {
        toolBar.addSubToolBarSection(subToolBarSection);
    }

    @Override
    protected void cleared() {
        park(live);
        live.clear();
    }

    private void park(List<Trail> ts) {
        for (Trail t : ts) {
            if (t.pieceCount > 0 && t != drawing) {
                parked.add(t);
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
        final AlcSubSlider wi = slider("Width", 6, 160, width, "How wide the glow is, core and halos together");
        final AlcSubSlider gl = slider("Glow", 0, 100, glow, "How strong the halos are");
        final AlcSubSlider fl = slider("Flow", 0, 100, flow, "How fast the colour drifts along the trail");
        final AlcSubSlider bl = slider("Bloom", 0, 100, bloom, "The bass widens and brightens the glow");
        final AlcSubSlider sp = slider("Sparks", 0, 100, sparks, "Hats throw steel-wool sparks off the trail");
        final AlcSubSlider st = slider("Strobe", 0, 100, strobe, "A kick strobes the trail into dashes");
        final AlcSubSlider fk = slider("Flicker", 0, 100, flicker, "Busy music makes the halos waver");
        ChangeListener l = new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                width = wi.getValue();
                glow = gl.getValue();
                flow = fl.getValue();
                bloom = bl.getValue();
                sparks = sp.getValue();
                strobe = st.getValue();
                flicker = fk.getValue();
            }
        };
        for (AlcSubSlider x : new AlcSubSlider[]{wi, gl, fl, bl, sp, st, fk}) {
            x.addChangeListener(l);
        }
    }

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
                colours = TWO;
            }
            colourBox.getComboBox().setSelectedItem(colours);
        } finally {
            fillingList = false;
        }
    }

    private Color[] palette() {
        if (SPECTRUM.equals(colours)) {
            return LightMath.spectrum();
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
        drawing = new Trail(System.nanoTime());
        live.add(drawing);
        drawing.pts.add(new float[]{e.getX(), e.getY(), pressure()});
        // the spark pool is made with the stroke, so it undoes with it
        for (Spark s : drawing.pool) {
            s.shape = new AlcShape(new GeneralPath(), Color.WHITE, 255, STYLE_FILL, 1);
            canvas.createShapes.add(s.shape);
        }
        update(drawing, System.currentTimeMillis());
        canvas.redraw();
    }

    private float pressure() {
        float p = canvas.getPenPressure();
        return p <= 0 ? 1f : Math.max(0.2f, Math.min(1f, p));
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        Trail t = drawing;
        if (t == null) {
            return;
        }
        float[] last = t.pts.get(t.pts.size() - 1);
        float dx = e.getX() - last[0], dy = e.getY() - last[1];
        float d = (float) Math.hypot(dx, dy);
        if (d < SAMPLE) {
            return;
        }
        int steps = (int) (d / SAMPLE);
        float p = pressure();
        for (int i = 1; i <= steps; i++) {
            t.pts.add(new float[]{last[0] + dx * i / steps, last[1] + dy * i / steps, p});
        }
        update(t, System.currentTimeMillis());
        canvas.redraw();
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        Trail t = drawing;
        if (t == null) {
            return;
        }
        drawing = null;
        update(t, System.currentTimeMillis());
        stack(t);
        canvas.commitShapes();
        canvas.redraw();
    }

    // ---------------------------------------------------------------- motion

    private void animate() {
        long now = System.currentTimeMillis();
        double dt = Math.min(0.1, (now - lastFrame) / 1000.0);
        lastFrame = now;
        listen(now, (float) dt);
        swayT += dt * quiet;
        flowPos += dt * flow / 100.0 * 0.5 * quiet;
        if (live.isEmpty() && parked.isEmpty()) {
            return;
        }
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        for (Iterator<Trail> pi = parked.iterator(); pi.hasNext();) {
            Trail t = pi.next();
            if (on.containsKey(t.pieces[0][0])) {
                pi.remove();
                live.add(t);
            }
        }
        boolean any = false;
        for (Iterator<Trail> it = live.iterator(); it.hasNext();) {
            Trail t = it.next();
            if (t != drawing && (t.pieceCount == 0 || !on.containsKey(t.pieces[0][0]))) {
                it.remove();
                if (t.pieceCount > 0) {
                    park(java.util.Collections.singletonList(t));
                }
                continue;
            }
            update(t, now);
            any = true;
        }
        if (any) {
            canvas.requestRedraw();
        }
    }

    /** The music: kick, bass, Change, hats (sparks) and silence */
    private void listen(long now, float dt) {
        int kc = audio.getKickCount(), hc = audio.getHatCount();
        kickEnv = kc != lastKick ? 1f : kickEnv * (float) Math.exp(-dt * 6);
        lastKick = kc;
        bassEnv = Math.max(audio.getBass(), bassEnv * (float) Math.exp(-dt * 5));
        changeEnv = Math.max(audio.getFlux(), changeEnv * (float) Math.exp(-dt * 4));
        boolean hat = hc != lastHat;
        lastHat = hc;
        if (hat && sparks > 0) {
            int count = Math.round(sparks / 100f * 14);
            for (Trail t : live) {
                for (int i = 0; i < count; i++) {
                    throwSpark(t, now);
                }
            }
        }
        if (audio.getLevel() >= 0.01f) {
            loudAt = now;
        }
        float want = now - loudAt > 1000 ? QUIET : 1f;
        quiet += (want - quiet) * Math.min(1f, dt / 1.5f * 3f);
    }

    /** A spark leaves a random point of the trail: the oldest one of the pool is reused */
    private void throwSpark(Trail t, long now) {
        float[][] sp = t.spine;
        if (sp == null || sp.length == 0) {
            return;
        }
        Spark s = t.pool[0];
        for (Spark q : t.pool) {
            if (q.born < 0) {
                s = q;
                break;
            }
            if (q.born < s.born) {
                s = q;
            }
        }
        int i = t.random.nextInt(sp.length);
        double a = t.random.nextDouble() * Math.PI * 2, v = 140 + t.random.nextDouble() * 360;
        s.x0 = sp[i][0];
        s.y0 = sp[i][1];
        s.vx = Math.cos(a) * v;
        s.vy = Math.sin(a) * v - 120;   // a little lift, then gravity
        s.life = 0.45 + t.random.nextDouble() * 0.55;
        s.off = sp.length == 1 ? 0 : i / (double) (sp.length - 1) * BANDS;
        s.born = now;
    }

    /** Lay out the trail and its sparks for now */
    private void update(Trail t, long now) {
        float[][] sp = LightMath.resample(t.pts, SPINE);
        if (sp.length < 2) {
            float[] p = t.pts.get(0);
            sp = new float[][]{{p[0] - 0.5f, p[1]}, {p[0] + 0.5f, p[1]}};   // a tap: a small glow
        }
        t.spine = sp;
        int m = sp.length;
        float[][] nr = LightMath.normals(sp);
        double len = (m - 1) * SPINE;
        int pc = Math.max(1, Math.min(MAX_PIECES, (int) Math.ceil(len / PIECE)));
        if (pc < t.pieceCount) {
            pc = t.pieceCount;   // pieces only ever grow
        }
        // a crowded canvas: lay the trail out in fewer, longer pieces; the spare ones go empty
        int made = pc;
        boolean crowded = live.size() > CROWD;
        int lean = Math.max(6, PIECE_BUDGET / Math.max(1, live.size()));
        if (pc > lean && t != drawing) {
            pc = lean;
        }
        double bloomF = 1 + 0.6 * bloom / 100.0 * bassEnv;
        double glowF = glow / 100.0 * 1.4 * (1 + 0.5 * bloom / 100.0 * bassEnv);
        double breathe = 0.85 + 0.15 * Math.sin(swayT * 1.7);
        double strobeCut = strobe / 100.0 * kickEnv;
        double flickAmt = flicker / 100.0 * 0.6 * changeEnv;
        double[] shape = new double[m];
        for (int i = 0; i < m; i++) {
            double d0 = i * SPINE, d1 = (m - 1 - i) * SPINE;
            float pr = t.pts.get(Math.round(i / (float) (m - 1) * (t.pts.size() - 1)))[2];
            shape[i] = pr * (len < 24 ? 1 : Math.min(1, Math.min(d0, d1) / 12 + 0.25));
        }
        // the outer glow: longer pieces (each joint of translucent pieces shows a faint seam)
        int hc = Math.max(1, (pc + 2) / 3);
        double flh = 1 - flickAmt * flick.nextDouble();
        for (int j = 0; j < hc; j++) {
            int i0 = (int) Math.round(j * (m - 1) / (double) hc), i1 = (int) Math.round((j + 1) * (m - 1) / (double) hc);
            if (i1 <= i0) {
                i1 = Math.min(m - 1, i0 + 1);
            }
            Color c0 = LightMath.paletteAt(t.pal, i0 / (double) (m - 1) * BANDS - flowPos);
            Color c1 = LightMath.paletteAt(t.pal, i1 / (double) (m - 1) * BANDS - flowPos);
            for (int l = 0; l < STROBED; l++) {
                if (l == 0 && crowded) {
                    // it covers the most pixels for the least light: a crowded canvas skips it
                    if (t.pieces[0][j] != null) {
                        t.pieces[0][j].setPath(new GeneralPath());
                        continue;
                    }
                }
                layer(t, l, j, sp, nr, shape, i0, i1, width * LAYER_W[l] * bloomF, Math.min(1, LAYER_A[l] * glowF * breathe * flh), c0, c1);
            }
        }
        for (int j = 0; j < pc; j++) {
            int i0 = (int) Math.round(j * (m - 1) / (double) pc), i1 = (int) Math.round((j + 1) * (m - 1) / (double) pc);
            if (i1 <= i0) {
                i1 = Math.min(m - 1, i0 + 1);
            }
            double cut = (j % 2 == 1) ? 1 - strobeCut : 1;   // the strobe: every other piece goes dark
            double fl = 1 - flickAmt * flick.nextDouble();
            Color c0 = LightMath.paletteAt(t.pal, i0 / (double) (m - 1) * BANDS - flowPos);
            Color c1 = LightMath.paletteAt(t.pal, i1 / (double) (m - 1) * BANDS - flowPos);
            for (int l = STROBED; l < LAYERS; l++) {
                boolean core = l == LAYERS - 1;
                double hwMul = width * LAYER_W[l] * (core ? 1 : bloomF);
                double a = (core ? 1 : Math.min(1, LAYER_A[l] * glowF * breathe * fl)) * cut;
                layer(t, l, j, sp, nr, shape, i0, i1, hwMul, a, c0, c1);
            }
        }
        for (int j = pc; j < made; j++) {
            for (int l = 0; l < LAYERS; l++) {
                if (t.pieces[l][j] != null) {
                    t.pieces[l][j].setPath(new GeneralPath());
                }
            }
        }
        for (int j = (pc + 2) / 3; j < (made + 2) / 3; j++) {
            for (int l = 0; l < STROBED; l++) {
                if (t.pieces[l][j] != null) {
                    t.pieces[l][j].setPath(new GeneralPath());
                }
            }
        }
        t.pieceCount = Math.max(t.pieceCount, made);
        // sparks: a short bright streak along the way they fly, fading out
        for (Spark s : t.pool) {
            if (s.shape == null) {
                continue;
            }
            if (s.born < 0) {
                continue;
            }
            double age = (now - s.born) / 1000.0;
            if (age >= s.life) {
                s.born = -1;
                s.shape.setPath(new GeneralPath());
                continue;
            }
            double[] q = LightMath.sparkAt(s.x0, s.y0, s.vx, s.vy, GRAVITY, age);
            double vx = q[2], vy = q[3], v = Math.hypot(vx, vy);
            double tail = Math.min(38, v * 0.05), ux = v < 1e-6 ? 1 : vx / v, uy = v < 1e-6 ? 0 : vy / v;
            double w = 1.2;
            GeneralPath p = new GeneralPath(GeneralPath.WIND_NON_ZERO, 5);
            p.moveTo((float) (q[0] - uy * w), (float) (q[1] + ux * w));
            p.lineTo((float) (q[0] + uy * w), (float) (q[1] - ux * w));
            p.lineTo((float) (q[0] - ux * tail + uy * w * 0.3), (float) (q[1] - uy * tail - ux * w * 0.3));
            p.lineTo((float) (q[0] - ux * tail - uy * w * 0.3), (float) (q[1] - uy * tail + ux * w * 0.3));
            p.closePath();
            double fade = Math.pow(1 - age / s.life, 0.8);
            Color c = LightMath.hot(LightMath.paletteAt(t.pal, s.off - flowPos), 0.8f);
            s.shape.setPath(p);
            s.shape.setAlpha((int) Math.round(fade * 255));
            s.shape.setColor(c);
        }
    }

    /**
     * Pieces are made as the pen moves, so a later halo piece can sit over an earlier core
     * piece: put the trail's shapes back in layer order (sparks, outer glow ... core), where
     * its first shape was, leaving other brushes' shapes (echoes) as they are.
     */
    private void stack(Trail t) {
        List<AlcShape> order = new ArrayList<AlcShape>();
        for (Spark s : t.pool) {
            if (s.shape != null) {
                order.add(s.shape);
            }
        }
        for (int l = 0; l < LAYERS; l++) {
            for (AlcShape sh : t.pieces[l]) {
                if (sh != null) {
                    order.add(sh);
                }
            }
        }
        IdentityHashMap<AlcShape, Boolean> mine = new IdentityHashMap<AlcShape, Boolean>();
        for (AlcShape sh : order) {
            mine.put(sh, Boolean.TRUE);
        }
        List<AlcShape> list = canvas.createShapes;
        int at = -1;
        for (int i = 0; i < list.size(); i++) {
            if (mine.containsKey(list.get(i))) {
                at = i;
                break;
            }
        }
        if (at < 0 || mine.size() != order.size()) {
            return;
        }
        List<AlcShape> kept = new ArrayList<AlcShape>(list.size());
        for (AlcShape sh : list) {
            if (!mine.containsKey(sh)) {
                kept.add(sh);
            }
        }
        if (kept.size() + order.size() != list.size()) {
            return;   // some of the trail isn't in this list: leave it
        }
        int before = 0;
        for (int i = 0; i < at; i++) {
            if (!mine.containsKey(list.get(i))) {
                before++;
            }
        }
        kept.addAll(before, order);
        list.clear();
        list.addAll(kept);
    }

    /** One layer's piece: a filled strip with a gradient from its start colour to its end colour */
    private void layer(Trail t, int l, int j, float[][] sp, float[][] nr, double[] shape, int i0, int i1,
            double hwMul, double a, Color c0, Color c1) {
        double[] hw = new double[sp.length];
        for (int i = i0; i <= i1; i++) {
            hw[i] = Math.max(0.6, hwMul * shape[i]);
        }
        GeneralPath p = new GeneralPath(GeneralPath.WIND_NON_ZERO, (i1 - i0 + 1) * 2 + 2);
        LightMath.strip(p, sp, nr, hw, i0, i1);
        int alpha = (int) Math.round(Math.max(0, Math.min(1, a)) * 255);
        Color a0 = withAlpha(LightMath.hot(c0, LAYER_HOT[l]), alpha);
        Color a1 = withAlpha(LightMath.hot(c1, LAYER_HOT[l]), alpha);
        float x0 = sp[i0][0], y0 = sp[i0][1], x1 = sp[i1][0], y1 = sp[i1][1];
        if (x0 == x1 && y0 == y1) {
            x1 += 0.01f;
        }
        AlcShape sh = t.pieces[l][j];
        if (sh == null) {
            sh = new AlcShape(p, a0, alpha, STYLE_FILL, 1);
            t.pieces[l][j] = sh;
            canvas.createShapes.add(sh);
        } else {
            sh.setPath(p);
        }
        sh.setAlpha(alpha);   // export and the GPU path read colour + alpha
        sh.setColor(a0);
        sh.setGradientPaint(new GradientPaint(x0, y0, a0, x1, y1, a1));
    }

    private static Color withAlpha(Color c, int a) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, Math.min(255, a)));
    }
}
