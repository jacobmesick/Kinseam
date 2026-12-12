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
    private int strands = 40;    // new strokes
    private int width = 60;      // px
    private int phase = 30;      // 0..100
    private int weave = 0;       // 0..100
    private int flow = 40;       // 0..100: colour speed
    private int kick = 60;
    private int bass = 50;
    private int sparkle = 40;
    private String colours = TWO;

    private static final float SAMPLE = 3f;       // px between pen samples
    private static final float SPINE = 4f;        // px between spine points
    private static final float PIECE = 32f;       // px of spine per piece
    private static final int MAX_PIECES = 48;     // per strand
    private static final float LINE = 1.3f;
    private static final double BANDS = 1.6;      // palette cycles along a strand

    /** One stroke's ribbon */
    private final class Ribbon {

        final List<float[]> pts = new ArrayList<float[]>();   // x, y, pressure
        final int n;
        final double[] rnd, jit, rPh, rFq;
        final AlcShape[][] pieces;
        int pieceCount;
        Color[] pal;
        float[] spark;          // per strand: extra brightness, decays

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
            pieces = new AlcShape[n][MAX_PIECES];
            pal = palette();
        }
    }

    private Ribbon drawing;
    private final List<Ribbon> live = new ArrayList<Ribbon>();
    private double swayT, flowPos;
    private long lastFrame;
    // music (Task 6 drives these; 0 = none)
    private float kickEnv, bassEnv, changeEnv, quiet = 1f;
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
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                live.clear();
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
        live.clear();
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
        long now = System.currentTimeMillis();
        double dt = Math.min(0.1, (now - lastFrame) / 1000.0);
        lastFrame = now;
        swayT += dt * quiet;
        flowPos += dt * flow / 100.0 * 0.6 * quiet;
        if (live.isEmpty()) {
            return;
        }
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        Iterator<Ribbon> it = live.iterator();
        boolean any = false;
        while (it.hasNext()) {
            Ribbon r = it.next();
            if (r == drawing) {
                continue;   // the pen moves it
            }
            if (r.pieceCount == 0 || !on.containsKey(r.pieces[0][0])) {
                it.remove();   // undone or cleared
                continue;
            }
            update(r);
            any = true;
        }
        if (any) {
            canvas.requestRedraw();
        }
    }

    /** Lay out every strand's pieces for now */
    private void update(Ribbon r) {
        float[][] spine = SilkMath.resample(r.pts, SPINE);
        int m = spine.length;
        if (m < 2) {
            return;
        }
        double len = (m - 1) * SPINE;
        int pc = Math.max(1, Math.min(MAX_PIECES, (int) Math.ceil(len / PIECE)));
        if (pc < r.pieceCount) {
            pc = r.pieceCount;   // pieces only ever grow
        }
        // normals and pressure along the spine
        float[] nx = new float[m], ny = new float[m], pr = new float[m];
        for (int i = 0; i < m; i++) {
            int a = Math.max(0, i - 1), b = Math.min(m - 1, i + 1);
            float dx = spine[b][0] - spine[a][0], dy = spine[b][1] - spine[a][1];
            float d = (float) Math.hypot(dx, dy);
            if (d < 1e-6f) {
                d = 1;
            }
            nx[i] = -dy / d;
            ny[i] = dx / d;
            pr[i] = r.pts.get(Math.round(i / (float) (m - 1) * (r.pts.size() - 1)))[2];
        }
        double ph = Math.min(1, phase / 100.0 + 0.4 * changeEnv);
        double wv = weave / 100.0;
        double swell = (1 + 0.18 * kick / 100.0 * kickEnv) * (1 + 0.25 * bass / 100.0 * bassEnv);
        double[] hw = new double[m];
        for (int i = 0; i < m; i++) {
            double s = i / (double) (m - 1);
            hw[i] = width / 2.0 * pr[i] * SilkMath.taper(s) * (0.75 + 0.25 * Math.sin(s * 7 + 1 + swayT * 0.8)) * swell;
        }
        boolean create = r.pieceCount < pc;
        for (int k = 0; k < r.n; k++) {
            double u = r.n == 1 ? 0 : -1 + 2.0 * k / (r.n - 1);
            double off0 = SilkMath.colourOffset(u, wv, r.rnd[k], r.jit[k]);
            double alpha = Math.min(1, SilkMath.sheenAlpha(u) + r.spark[k]);
            int a = (int) Math.round(alpha * 255);
            for (int j = 0; j < pc; j++) {
                int i0 = (int) Math.round(j * (m - 1) / (double) pc), i1 = (int) Math.round((j + 1) * (m - 1) / (double) pc);
                if (i1 <= i0) {
                    i1 = Math.min(m - 1, i0 + 1);
                }
                GeneralPath p = new GeneralPath();
                float x0 = 0, y0 = 0, x1 = 0, y1 = 0;
                for (int i = i0; i <= i1; i++) {
                    double s = i / (double) (m - 1);
                    double o = u * hw[i] + SilkMath.sway(s, swayT, u, ph, r.rPh[k], r.rFq[k], hw[i]);
                    float x = (float) (spine[i][0] + nx[i] * o), y = (float) (spine[i][1] + ny[i] * o);
                    if (i == i0) {
                        p.moveTo(x, y);
                        x0 = x;
                        y0 = y;
                    } else {
                        p.lineTo(x, y);
                    }
                    x1 = x;
                    y1 = y;
                }
                Color c0 = SilkMath.paletteAt(r.pal, off0 + i0 / (double) (m - 1) * BANDS - flowPos);
                Color c1 = SilkMath.paletteAt(r.pal, off0 + i1 / (double) (m - 1) * BANDS - flowPos);
                Color a0 = new Color(c0.getRed(), c0.getGreen(), c0.getBlue(), a);
                Color a1 = new Color(c1.getRed(), c1.getGreen(), c1.getBlue(), a);
                if (x0 == x1 && y0 == y1) {
                    x1 += 0.01f;   // a gradient needs two different points
                }
                AlcShape sh = r.pieces[k][j];
                if (sh == null) {
                    sh = new AlcShape(p, a0, a, STYLE_STROKE, LINE);
                    r.pieces[k][j] = sh;
                    canvas.createShapes.add(sh);
                } else {
                    sh.setPath(p);
                }
                sh.setColor(a0);
                sh.setGradientPaint(new GradientPaint(x0, y0, a0, x1, y1, a1));
            }
        }
        if (create) {
            r.pieceCount = pc;
        }
    }
}
