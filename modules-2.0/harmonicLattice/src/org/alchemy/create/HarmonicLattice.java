/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Harmonic Lattice brush
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.Color;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.alchemy.core.*;

/**
 * Harmonic Lattice: the stroke lays down a band of lattice points (triangles or squares)
 * joined by strings. Every string vibrates in a standing wave pinned at its two points, and
 * the note being played picks the harmonic: a low note bows each string once, a high note
 * makes several humps (with no clear note, the brightness of the sound stands in). A kick
 * plucks the strings that run along the grid, a snare the cross strings, each pluck rippling
 * down the stroke; hats make points sparkle and the bass swells them. The Notes colours tint
 * the lattice with the colour of the note. In silence the strings hum slowly.
 * <p>
 * A stroke's strings share 8 filled shapes (one per colour band along the stroke), plus one
 * for the points and one for the sparkles, rebuilt in place every frame.
 */
public class HarmonicLattice extends AlcModule implements AlcConstants {

    static final String TWO = "Your two colours", SPECTRUM = "Spectrum", NOTES = "Notes";
    static final String[] GRIDS = {"Triangles", "Squares"};

    // ---- Settings
    private int grid = LatticeMath.TRIANGLES;   // new strokes
    private int size = 28;       // px between points, new strokes
    private int width = 120;     // px, new strokes
    private int thickness = 2;   // px
    private int harmonics = 5;
    private int react = 70;
    private int pluck = 70;
    private int hum = 40;
    private int nodes = 50;
    private String colours = TWO;

    private static final float SAMPLE = 3f;        // px between pen samples
    private static final int MAX_NODES = 900;      // per stroke
    private static final int BUCKETS = 8;          // colour bands, one shape each
    private static final double BAND = 480;        // px of stroke per palette cycle
    private static final double SPEED = 1500;      // a pluck travelling down the stroke, px/s
    private static final double TAU = 380;         // a pluck dying away, ms
    private static final double IDLE = 0.08;       // how much the strings hum with no music
    private static final int PARKED = 32;          // undone strokes kept, so a redo brings them back moving
    private static final float QUIET = 0.06f;      // how fast things move in silence

    private static final class Node {

        final int i, j;
        final double x, y, s;
        float spark;

        Node(int i, int j, double x, double y, double s) {
            this.i = i;
            this.j = j;
            this.x = x;
            this.y = y;
            this.s = s;
        }
    }

    private static final class Edge {

        Node a, b;
        int dir, bucket;
        double s, phase;
    }

    /** One stroke's lattice */
    private final class Lattice {

        final List<float[]> pts = new ArrayList<float[]>();   // x, y, pressure, arc length
        final List<Node> nodeList = new ArrayList<Node>();
        final List<Edge> edges = new ArrayList<Edge>();
        final HashMap<Long, Node> keys = new HashMap<Long, Node>();
        final int type = grid;
        final double cell = size, halfWidth = width / 2.0;
        final double ox, oy;
        final Random random;
        final Color[] pal;
        final boolean notes;
        final AlcShape[] strings = new AlcShape[BUCKETS];
        AlcShape dots, sparks;

        Lattice(long seed, float x, float y) {
            ox = x;
            oy = y;
            random = new Random(seed);
            notes = NOTES.equals(colours);
            pal = palette();
        }
    }

    private Lattice drawing;
    private final List<Lattice> live = new ArrayList<Lattice>();
    private final List<Lattice> parked = new ArrayList<Lattice>();
    private double humPos, flowPos;
    private double nEff = 1;          // the harmonic now, eased
    private double noteMix;           // how sure the note colour is, eased
    private Color noteCol = LatticeMath.noteColour(0);
    private long lastFrame;
    private float levelEnv, bassEnv, quiet = 1f;
    private long kickAt = -1, snareAt = -1;
    private int lastKick, lastSnare, lastHat;
    private boolean hatNow;
    private long loudAt;
    private final Random sparkRandom = new Random();
    private AlcToolBarSubSection subToolBarSection;
    private AlcSubComboBox colourBox;
    private boolean fillingList;

    public HarmonicLattice() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        lastKick = audio.getKickCount();
        lastSnare = audio.getSnareCount();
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

    private void park(List<Lattice> ls) {
        for (Lattice l : ls) {
            if (!l.nodeList.isEmpty() && l != drawing) {
                parked.add(l);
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
        colourBox.setToolTipText("Where the colours come from (new strokes): your two colours, a spectrum, Notes (your two colours tinted with the colour of the note being played), or a palette from the Colour Palette window");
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
        final AlcSubComboBox gridBox = new AlcSubComboBox("Grid");
        gridBox.setToolTipText("The lattice (new strokes): triangles (strings in three directions) or squares (two)");
        for (String n : GRIDS) {
            gridBox.addItem(n);
        }
        gridBox.getComboBox().setSelectedIndex(grid);
        gridBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                int i = gridBox.getComboBox().getSelectedIndex();
                if (i >= 0) {
                    grid = i;
                }
            }
        });
        subToolBarSection.add(gridBox);
        final AlcSubSlider si = slider("Size", 12, 80, size, "Space between the lattice points (new strokes)");
        final AlcSubSlider wi = slider("Width", 20, 300, width, "How wide the band of lattice is (new strokes; pen pressure too)");
        final AlcSubSlider th = slider("Thickness", 1, 8, thickness, "How thick the strings are");
        final AlcSubSlider ha = slider("Harmonics", 1, 8, harmonics, "The highest harmonic: the top note makes this many humps on each string. 1: always one bow");
        final AlcSubSlider re = slider("React", 0, 100, react, "How far the music swings the strings");
        final AlcSubSlider pl = slider("Pluck", 0, 100, pluck, "How hard kicks (strings along the grid) and snares (cross strings) pluck");
        final AlcSubSlider hu = slider("Hum", 0, 100, hum, "How fast the strings vibrate");
        final AlcSubSlider no = slider("Points", 0, 100, nodes, "How big the lattice points are (they swell with the bass and sparkle with the hats). 0: none");
        ChangeListener l = new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                size = si.getValue();
                width = wi.getValue();
                thickness = th.getValue();
                harmonics = ha.getValue();
                react = re.getValue();
                pluck = pl.getValue();
                hum = hu.getValue();
                nodes = no.getValue();
            }
        };
        for (AlcSubSlider x : new AlcSubSlider[]{si, wi, th, ha, re, pl, hu, no}) {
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
            colourBox.addItem(NOTES);
            List<String> names = AlcPalettes.names();
            for (String n : names) {
                colourBox.addItem(n);
            }
            if (!colours.equals(TWO) && !colours.equals(SPECTRUM) && !colours.equals(NOTES) && !names.contains(colours)) {
                colours = TWO;   // its palette was deleted or renamed
            }
            colourBox.getComboBox().setSelectedItem(colours);
        } finally {
            fillingList = false;
        }
    }

    private Color[] palette() {
        if (SPECTRUM.equals(colours)) {
            return LatticeMath.spectrum();
        }
        if (!TWO.equals(colours) && !NOTES.equals(colours)) {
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
        penPressure.start();
        Lattice l = new Lattice(org.alchemy.core.AlcLiving.seed(), e.getX(), e.getY());
        drawing = l;
        live.add(l);
        l.pts.add(new float[]{e.getX(), e.getY(), pressure(), 0});
        waiting = l.pts.get(0)[2] < 0;
        if (!waiting) {
            grow(l, 0);
        }
        update(l, AlcTime.ms());
        canvas.redraw();
    }

    /** 0.2-1, or -1 while a pen that has just touched down hasn't reported its pressure yet */
    private float pressure() {
        return penPressure.next(canvas);
    }

    /** The stroke's first points, drawn before the pen reported, take its first real pressure */
    private void fillWaiting(Lattice l, float p) {
        for (float[] pt : l.pts) {
            if (pt[2] < 0) {
                pt[2] = p;
            }
        }
        waiting = false;
        grow(l, 0);
    }
    private final AlcStrokePressure penPressure = new AlcStrokePressure();
    private boolean waiting;

    @Override
    public void mouseDragged(MouseEvent e) {
        Lattice l = drawing;
        if (l == null) {
            return;
        }
        float[] last = l.pts.get(l.pts.size() - 1);
        float dx = e.getX() - last[0], dy = e.getY() - last[1];
        float d = (float) Math.hypot(dx, dy);
        if (d < SAMPLE) {
            return;
        }
        int from = l.pts.size() - 1;
        int steps = (int) (d / SAMPLE);
        float p = pressure();
        for (int i = 1; i <= steps; i++) {
            l.pts.add(new float[]{last[0] + dx * i / steps, last[1] + dy * i / steps, p, last[3] + d * i / steps});
        }
        if (waiting && p < 0) {
            return;   // the pen still hasn't reported: draw these once it does
        } else if (waiting) {
            fillWaiting(l, p);
        } else {
            grow(l, from);
        }
        update(l, AlcTime.ms());
        canvas.redraw();
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        Lattice l = drawing;
        if (l == null) {
            return;
        }
        drawing = null;
        if (waiting) {
            fillWaiting(l, penPressure.settle(-1f));
        }
        if (l.nodeList.isEmpty()) {
            live.remove(l);
        }
        canvas.commitShapes();
        canvas.redraw();
    }

    /** New lattice points near the stroke from sample 'from' on, joined to their neighbours */
    private void grow(Lattice l, int from) {
        int to = l.pts.size() - 1;
        double reach = l.halfWidth;
        int back = Math.max(0, from - (int) Math.ceil(2 * reach / SAMPLE) - 2);
        double x0 = Double.MAX_VALUE, y0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, y1 = -Double.MAX_VALUE;
        for (int q = Math.max(0, from - 1); q <= to; q++) {
            float[] p = l.pts.get(q);
            x0 = Math.min(x0, p[0]);
            y0 = Math.min(y0, p[1]);
            x1 = Math.max(x1, p[0]);
            y1 = Math.max(y1, p[1]);
        }
        int[] r = LatticeMath.range(l.type, l.cell, x0 - reach - l.ox, y0 - reach - l.oy, x1 + reach - l.ox, y1 + reach - l.oy);
        int[][] nb = LatticeMath.neighbours(l.type);
        for (int i = r[0]; i <= r[1]; i++) {
            for (int j = r[2]; j <= r[3]; j++) {
                if (l.nodeList.size() >= MAX_NODES) {
                    return;
                }
                long key = LatticeMath.key(i, j);
                if (l.keys.containsKey(key)) {
                    continue;
                }
                double[] g = LatticeMath.node(l.type, l.cell, i, j);
                double x = l.ox + g[0], y = l.oy + g[1];
                if (x < x0 - reach || x > x1 + reach || y < y0 - reach || y > y1 + reach) {
                    continue;
                }
                // the nearest pen sample
                double best = Double.MAX_VALUE;
                float[] near = null;
                for (int q = back; q <= to; q++) {
                    float[] p = l.pts.get(q);
                    double dd = (p[0] - x) * (p[0] - x) + (p[1] - y) * (p[1] - y);
                    if (dd < best) {
                        best = dd;
                        near = p;
                    }
                }
                if (near == null || Math.sqrt(best) > l.halfWidth * near[2]) {
                    continue;
                }
                Node n = new Node(i, j, x, y, near[3]);
                l.keys.put(key, n);
                l.nodeList.add(n);
                for (int k = 0; k < nb.length; k++) {
                    for (int sg = -1; sg <= 1; sg += 2) {
                        Node m = l.keys.get(LatticeMath.key(i + sg * nb[k][0], j + sg * nb[k][1]));
                        if (m != null) {
                            Edge e = new Edge();
                            e.a = n;
                            e.b = m;
                            e.dir = k;
                            e.s = (n.s + m.s) / 2;
                            e.phase = l.random.nextDouble() * 2 * Math.PI;
                            double c = e.s / BAND;
                            e.bucket = (int) ((c - Math.floor(c)) * BUCKETS) % BUCKETS;
                            l.edges.add(e);
                        }
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- motion

    private void animate() {
        long now = AlcTime.ms();
        double dt = Math.min(0.1, (now - lastFrame) / 1000.0);
        lastFrame = now;
        listen(now, (float) dt);
        humPos += dt * (0.3 + 3.0 * hum / 100.0) * quiet;
        flowPos += dt * 0.03 * quiet;
        if (live.isEmpty() && parked.isEmpty()) {
            return;
        }
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        // redone (or an undone Clear): back on the canvas, so back to moving
        for (Iterator<Lattice> pi = parked.iterator(); pi.hasNext();) {
            Lattice l = pi.next();
            if (on.containsKey(l.strings[0])) {
                pi.remove();
                live.add(l);
            }
        }
        boolean any = false;
        for (Iterator<Lattice> it = live.iterator(); it.hasNext();) {
            Lattice l = it.next();
            sparkle(l, (float) dt);
            if (l == drawing) {
                update(l, now);
                any = true;
                continue;
            }
            if (l.nodeList.isEmpty() || !on.containsKey(l.strings[0])) {
                it.remove();   // undone or cleared
                if (!l.nodeList.isEmpty()) {
                    park(java.util.Collections.singletonList(l));
                }
                continue;
            }
            update(l, now);
            any = true;
        }
        hatNow = false;
        if (any) {
            canvas.requestRedraw();
        }
    }

    /** The music: level, bass, kick/snare/hat, the note and silence */
    private void listen(long now, float dt) {
        float fall = (float) Math.exp(-dt * 4);
        levelEnv = Math.max(audio.getLevel(), levelEnv * fall);
        bassEnv = Math.max(audio.getBass(), bassEnv * fall);
        int kc = audio.getKickCount(), sc = audio.getSnareCount(), hc = audio.getHatCount();
        if (kc != lastKick) {
            kickAt = now;
        }
        if (sc != lastSnare) {
            snareAt = now;
        }
        hatNow = hatNow || hc != lastHat;
        lastKick = kc;
        lastSnare = sc;
        lastHat = hc;
        // the note picks the harmonic; with no clear note, the brightness stands in
        float hz = audio.getPitch();
        boolean sure = hz > 0 && audio.getPitchConfidence() > 0.4f;
        double target = sure ? audio.getPitchNormalized() : audio.getBrightness();
        nEff += (LatticeMath.harmonic(target, harmonics) - nEff) * Math.min(1, dt * 4);
        if (sure) {
            noteCol = LatticeMath.noteColour(LatticeMath.pitchClass(hz));
            noteMix += (1 - noteMix) * Math.min(1, dt * 6);
        } else {
            noteMix *= Math.exp(-dt / 2);
        }
        if (audio.getLevel() >= 0.01f) {
            loudAt = now;
        }
        float want = now - loudAt > 1000 ? QUIET : 1f;
        quiet += (want - quiet) * Math.min(1f, dt / 1.5f * 3f);
    }

    private void sparkle(Lattice l, float dt) {
        float fade = (float) Math.exp(-dt / 0.15);
        for (Node n : l.nodeList) {
            n.spark *= fade;
        }
        if (hatNow && nodes > 0 && !l.nodeList.isEmpty()) {
            int count = Math.max(1, Math.round(l.nodeList.size() * 0.04f));
            for (int i = 0; i < count; i++) {
                l.nodeList.get(sparkRandom.nextInt(l.nodeList.size())).spark = 1f;
            }
        }
    }

    private Color bucketColour(Lattice l, int b) {
        Color c = LatticeMath.paletteAt(l.pal, b / (double) BUCKETS - flowPos);
        return l.notes ? LatticeMath.mix(c, noteCol, 0.75 * noteMix) : c;
    }

    /** Lay out every string and point of the lattice for now */
    private void update(Lattice l, long now) {
        double maxAmp = l.cell * 0.3, rc = react / 100.0, pk = pluck / 100.0;
        double n = nEff;
        int k = Math.min(20, 3 * (int) Math.ceil(n) + 3);
        double rate = 2 * Math.PI * humPos * (1 + 0.35 * (n - 1));
        double half = thickness / 2.0;
        GeneralPath[] paths = new GeneralPath[BUCKETS];
        for (int b = 0; b < BUCKETS; b++) {
            paths[b] = new GeneralPath(GeneralPath.WIND_NON_ZERO, (l.edges.size() / BUCKETS + 1) * (2 * k + 4));
        }
        for (Edge e : l.edges) {
            double p = LatticeMath.pluck(now, e.dir == 0 ? kickAt : snareAt, e.s, SPEED, TAU);
            double a = maxAmp * Math.min(1.2, IDLE + rc * (0.45 * levelEnv + 0.9 * pk * p));
            LatticeMath.string(paths[e.bucket], e.a.x, e.a.y, e.b.x, e.b.y, a * Math.cos(rate + e.phase), n, half, k);
        }
        for (int b = 0; b < BUCKETS; b++) {
            Color c = bucketColour(l, b);
            if (l.strings[b] == null) {
                l.strings[b] = new AlcShape(paths[b], c, 255, STYLE_FILL, 1);
                canvas.createShapes.add(l.strings[b]);
            } else {
                l.strings[b].setPath(paths[b]);
                l.strings[b].setColor(c);
            }
        }
        // the points: swell with the bass; sparkles on top
        double rDot = nodes / 100.0 * l.cell * 0.14 * (1 + 0.6 * bassEnv * rc);
        GeneralPath dots = new GeneralPath(), sparks = new GeneralPath();
        if (rDot > 0.2) {
            for (Node nd : l.nodeList) {
                dots.append(new Ellipse2D.Double(nd.x - rDot, nd.y - rDot, 2 * rDot, 2 * rDot), false);
                if (nd.spark > 0.05f) {
                    double rs = rDot * (1 + 0.7 * nd.spark);
                    sparks.append(new Ellipse2D.Double(nd.x - rs, nd.y - rs, 2 * rs, 2 * rs), false);
                }
            }
        }
        Color dc = LatticeMath.mix(bucketColour(l, BUCKETS / 2), Color.WHITE, 0.45);
        if (l.dots == null) {
            l.dots = new AlcShape(dots, dc, 255, STYLE_FILL, 1);
            canvas.createShapes.add(l.dots);
            l.sparks = new AlcShape(sparks, Color.WHITE, 255, STYLE_FILL, 1);
            canvas.createShapes.add(l.sparks);
        } else {
            l.dots.setPath(dots);
            l.dots.setColor(dc);
            l.sparks.setPath(sparks);
        }
    }
}
