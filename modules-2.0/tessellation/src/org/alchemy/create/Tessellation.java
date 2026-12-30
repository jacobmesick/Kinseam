/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Tessellation brush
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
 * Tessellation: the stroke lays down a band of tiles from a regular tiling (triangles,
 * squares, hexagons or diamonds). Kicks send a wave along the stroke that turns the tiles
 * over like cards, the bass swells them into the gaps, hats make a few flash, and the
 * colours flow along through a palette. In silence it slows to a gentle ripple.
 * <p>
 * Every tile is one filled convex polygon with a single colour, made once and moved in
 * place every frame.
 */
public class Tessellation extends AlcModule implements AlcConstants {

    static final String TWO = "Your two colours", SPECTRUM = "Spectrum";

    // ---- Settings
    private int tiles = AlcTessMath.HEXAGONS;   // new strokes
    private int size = 28;       // px, new strokes
    private int width = 120;     // px, new strokes
    private int angle = 0;       // degrees, new strokes
    private int gap = 20;
    private int mix = 30;
    private int flow = 30;
    private int flip = 70;
    private int swell = 50;
    private int sparkle = 40;
    private String colours = TWO;
    private boolean grid = true;   // new strokes share one canvas grid and fill in each other's cells

    private static final float SAMPLE = 3f;        // px between pen samples
    private static final int MAX_TILES = 1500;     // per stroke
    private static final double BAND = 420;        // px of stroke per palette cycle (Mix 0)
    private static final long FLIP_MS = 260;       // one tile turning over
    private static final double WAVE_SPEED = 1800; // px a second along the stroke
    private static final int PARKED = 32;          // undone strokes kept, so a redo brings them back moving
    private static final float QUIET = 0.06f;      // how fast things move in silence

    /** One tile */
    private static final class Tile {

        double[][] rel;      // corners relative to the centre, grid frame
        double cx, cy;       // centre, canvas
        double s;            // arc length along the stroke
        double edge;         // 0 at the stroke, 1 at the band's edge
        double rnd, rnd2;
        boolean face;
        long flipStart = -1;
        int wave;
        float spark;
        AlcShape shape;
        int kind;            // shape kind or way it lies (AlcTessMath.kind): its own place in the palette
    }

    /** One stroke's tiles */
    private final class Band {

        final List<float[]> pts = new ArrayList<float[]>();   // x, y, pressure
        final List<Tile> tileList = new ArrayList<Tile>();
        final HashMap<Long, Tile> keys = new HashMap<Long, Tile>();
        final int type;
        final double tileSize, halfWidth, cos, sin;
        final Random random;
        Color[] pal;
        double ox, oy;
        final boolean onGrid;
        long waveStart = -1;
        int waveId;

        Band(long seed, float x, float y) {
            type = tiles;
            tileSize = size;
            halfWidth = width / 2.0;
            double a = Math.toRadians(angle);
            cos = Math.cos(a);
            sin = Math.sin(a);
            random = new Random(seed);
            pal = palette();
            onGrid = grid;
            // Grid: one grid for every stroke - the one strokes like this already on the canvas use
            // (so a window resize doesn't move it), else the canvas middle; otherwise it starts at the pen
            ox = onGrid ? canvas.getWidth() / 2.0 : x;
            oy = onGrid ? canvas.getHeight() / 2.0 : y;
            if (onGrid) {
                IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
                for (Band o : live) {
                    if (o.onGrid && o.type == type && o.tileSize == tileSize && o.cos == cos && o.sin == sin
                            && !o.tileList.isEmpty() && on.containsKey(o.tileList.get(0).shape)) {
                        ox = o.ox;
                        oy = o.oy;
                        break;
                    }
                }
            }
        }

        /** Same tiles in the same places: strokes on it fill in each other's cells */
        boolean sameGrid(Band o) {
            return onGrid && o.onGrid && type == o.type && tileSize == o.tileSize && cos == o.cos && sin == o.sin
                    && ox == o.ox && oy == o.oy;
        }
    }

    private Band drawing;
    private final List<Band> live = new ArrayList<Band>();
    private final List<Band> parked = new ArrayList<Band>();
    private double swayT, flowPos;
    private long lastFrame;
    private float kickEnv, bassEnv, changeEnv, quiet = 1f;
    private int lastKick, lastHat;
    private long loudAt;
    private final Random sparkRandom = new Random();
    private AlcToolBarSubSection subToolBarSection;
    private AlcSubComboBox colourBox;
    private boolean fillingList;

    public Tessellation() {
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

    private void park(List<Band> bs) {
        for (Band b : bs) {
            if (!b.tileList.isEmpty() && b != drawing) {
                parked.add(b);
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
        final AlcSubComboBox tileBox = new AlcSubComboBox("Tiles");
        tileBox.setToolTipText("The tile shape (new strokes). Diamonds: each hexagon split in three, like tumbling blocks. "
                + "Cairo: interlocking pentagons. In the mixed ones each kind of shape takes its own colour");
        for (String n : AlcTessMath.NAMES) {
            tileBox.addItem(n);
        }
        tileBox.getComboBox().setSelectedIndex(Math.max(0, Math.min(AlcTessMath.COUNT - 1, tiles)));
        tileBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                int i = tileBox.getComboBox().getSelectedIndex();
                if (i >= 0) {
                    tiles = i;
                }
            }
        });
        subToolBarSection.add(tileBox);
        final AlcSubToggleButton gridButton = new AlcSubToggleButton("Grid", null);
        gridButton.setSelected(grid);
        gridButton.setToolTipText("New strokes share one grid fixed to the canvas: strokes with the same tiles, size and angle "
                + "land in the same places and fill in each other's empty cells. Off: each stroke's grid starts at the pen");
        gridButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                grid = gridButton.isSelected();
            }
        });
        subToolBarSection.add(gridButton);
        final AlcSubSlider si = slider("Size", 28, 80, size, "How big the tiles are (new strokes)");
        si.setSavedRange(8, 80);   // (it began at 8: smaller tiles cost a lot and hardly show)
        final AlcSubSlider wi = slider("Width", 20, 300, width, "How wide the band of tiles is (new strokes)");
        final AlcSubSlider an = slider("Angle", 0, 180, angle, "Turns the tile grid (new strokes)");
        final AlcSubSlider ga = slider("Gap", 0, 100, gap, "Space between the tiles");
        final AlcSubSlider mi = slider("Mix", 0, 100, mix, "0: colours run in bands along the stroke. 100: a random mosaic");
        final AlcSubSlider fl = slider("Flow", 0, 100, flow, "How fast the colours move along the stroke");
        final AlcSubSlider fp = slider("Flip", 0, 100, flip, "A kick sends a wave along the stroke that turns tiles over: how many turn");
        final AlcSubSlider sw = slider("Swell", 0, 100, swell, "The bass swells the tiles into the gaps");
        final AlcSubSlider sp = slider("Sparkle", 0, 100, sparkle, "Hats make a few tiles flash");
        ChangeListener l = new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                size = si.getValue();
                width = wi.getValue();
                angle = an.getValue();
                gap = ga.getValue();
                mix = mi.getValue();
                flow = fl.getValue();
                flip = fp.getValue();
                swell = sw.getValue();
                sparkle = sp.getValue();
            }
        };
        for (AlcSubSlider x : new AlcSubSlider[]{si, wi, an, ga, mi, fl, fp, sw, sp}) {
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

    private Color[] palette() {
        if (SPECTRUM.equals(colours)) {
            return AlcTessMath.spectrum();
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
        penPressure.start();
        drawing = new Band(System.nanoTime(), e.getX(), e.getY());
        live.add(drawing);
        float p = pressure();
        drawing.pts.add(new float[]{e.getX(), e.getY(), p});
        waiting = p < 0;
        if (!waiting) {
            addTiles(drawing, 0);
        }
        update(drawing, AlcTime.ms());
        canvas.redraw();
    }

    /** 0.2-1, or -1 while a pen that has just touched down hasn't reported its pressure yet */
    private float pressure() {
        return penPressure.next(canvas);
    }

    /** The stroke's first points, drawn before the pen reported, take its first real pressure */
    private void fillWaiting(Band b, float p) {
        for (float[] pt : b.pts) {
            if (pt[2] < 0) {
                pt[2] = p;
            }
        }
        waiting = false;
        addTiles(b, 0);
    }
    private final AlcStrokePressure penPressure = new AlcStrokePressure();
    private boolean waiting;

    @Override
    public void mouseDragged(MouseEvent e) {
        Band b = drawing;
        if (b == null) {
            return;
        }
        float[] last = b.pts.get(b.pts.size() - 1);
        float dx = e.getX() - last[0], dy = e.getY() - last[1];
        float d = (float) Math.hypot(dx, dy);
        if (d < SAMPLE) {
            return;
        }
        int from = b.pts.size() - 1;
        int steps = (int) (d / SAMPLE);
        float p = pressure();
        for (int i = 1; i <= steps; i++) {
            b.pts.add(new float[]{last[0] + dx * i / steps, last[1] + dy * i / steps, p});
        }
        if (waiting && p < 0) {
            return;   // the pen still hasn't reported: draw these once it does
        } else if (waiting) {
            fillWaiting(b, p);
        } else {
            addTiles(b, from);
        }
        update(b, AlcTime.ms());
        canvas.redraw();
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        Band b = drawing;
        if (b == null) {
            return;
        }
        drawing = null;
        if (waiting) {
            fillWaiting(b, penPressure.settle(-1f));
        }
        if (b.tileList.isEmpty()) {
            live.remove(b);
        }
        canvas.commitShapes();
        canvas.redraw();
    }

    /** New tiles near the stroke from sample 'from' on */
    private void addTiles(Band b, int from) {
        int to = b.pts.size() - 1;
        double reach = b.halfWidth + b.tileSize;
        // the samples a new tile can be nearest to: the new ones and those within reach before
        int back = Math.max(0, from - (int) Math.ceil(reach / SAMPLE) - 2);
        float[][] near = new float[to - back + 1][];
        double s0 = 0;
        for (int q = 1; q <= back; q++) {
            s0 += Math.hypot(b.pts.get(q)[0] - b.pts.get(q - 1)[0], b.pts.get(q)[1] - b.pts.get(q - 1)[1]);
        }
        double x0 = Double.MAX_VALUE, y0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, y1 = -Double.MAX_VALUE;
        for (int q = back; q <= to; q++) {
            float[] p = b.pts.get(q);
            near[q - back] = p;
            if (q >= Math.max(0, from - 1)) {
                x0 = Math.min(x0, p[0]);
                y0 = Math.min(y0, p[1]);
                x1 = Math.max(x1, p[0]);
                y1 = Math.max(y1, p[1]);
            }
        }
        // the box around the new part, in the grid's frame
        double gx0 = Double.MAX_VALUE, gy0 = Double.MAX_VALUE, gx1 = -Double.MAX_VALUE, gy1 = -Double.MAX_VALUE;
        double[][] box = {{x0 - reach, y0 - reach}, {x1 + reach, y0 - reach}, {x1 + reach, y1 + reach}, {x0 - reach, y1 + reach}};
        for (double[] c : box) {
            double gx = b.cos * (c[0] - b.ox) + b.sin * (c[1] - b.oy), gy = -b.sin * (c[0] - b.ox) + b.cos * (c[1] - b.oy);
            gx0 = Math.min(gx0, gx);
            gy0 = Math.min(gy0, gy);
            gx1 = Math.max(gx1, gx);
            gy1 = Math.max(gy1, gy);
        }
        int[] r = AlcTessMath.cellRange(b.type, b.tileSize, gx0, gy0, gx1, gy1);
        IdentityHashMap<AlcShape, Boolean> on = null;   // what is on the canvas, looked up once if needed
        int subs = AlcTessMath.subCount(b.type);
        for (int i = r[0]; i <= r[1]; i++) {
            for (int j = r[2]; j <= r[3]; j++) {
                for (int k = 0; k < subs; k++) {
                    long key = AlcTessMath.key(i, j, k);
                    Tile old = b.keys.get(key);
                    if (old != null) {
                        // the stroke came closer: the tile sits further in (tiles are first met
                        // at the stroke's moving tip, near the band's edge)
                        double[] n = AlcTessMath.nearest(near, old.cx, old.cy);
                        int at = Math.min(near.length - 1, (int) Math.round(n[1] / SAMPLE));
                        double hw = b.halfWidth * near[at][2];
                        if (hw > 0 && n[0] / hw < old.edge) {
                            old.edge = n[0] / hw;
                            old.s = s0 + n[1];
                        }
                        continue;
                    }
                    if (b.tileList.size() >= MAX_TILES) {
                        continue;   // full: no new tiles, but the old ones still settle in
                    }
                    double[][] poly = AlcTessMath.tile(b.type, b.tileSize, i, j, k);
                    double[] gc = AlcTessMath.centroid(poly);
                    double cx = b.ox + b.cos * gc[0] - b.sin * gc[1], cy = b.oy + b.sin * gc[0] + b.cos * gc[1];
                    if (cx < x0 - reach || cx > x1 + reach || cy < y0 - reach || cy > y1 + reach) {
                        continue;
                    }
                    double[] n = AlcTessMath.nearest(near, cx, cy);
                    int at = Math.min(near.length - 1, (int) Math.round(n[1] / SAMPLE));
                    double hw = b.halfWidth * near[at][2];
                    if (n[0] > hw) {
                        continue;   // outside the band (for now: the stroke may still come closer)
                    }
                    if (b.onGrid) {
                        if (on == null) {
                            on = AlcStrokeRecorder.onCanvas();
                        }
                        Tile held = heldElsewhere(b, key, on);
                        if (held != null) {
                            // an earlier stroke has this cell: it keeps it, and settles in if this band covers it more
                            double e = hw <= 0 ? 0 : n[0] / hw;
                            if (e < held.edge) {
                                held.edge = e;
                            }
                            continue;
                        }
                    }
                    Tile t = new Tile();
                    t.kind = AlcTessMath.kind(b.type, i, j, k);
                    t.rel = new double[poly.length][];
                    for (int q = 0; q < poly.length; q++) {
                        t.rel[q] = new double[]{poly[q][0] - gc[0], poly[q][1] - gc[1]};
                    }
                    t.cx = cx;
                    t.cy = cy;
                    t.s = s0 + n[1];
                    t.edge = hw <= 0 ? 0 : n[0] / hw;
                    t.rnd = b.random.nextDouble();
                    t.rnd2 = b.random.nextDouble();
                    b.keys.put(key, t);
                    b.tileList.add(t);
                }
            }
        }
    }

    /** The tile another live stroke on the same grid has in this cell, if it is on the canvas */
    private Tile heldElsewhere(Band b, long key, IdentityHashMap<AlcShape, Boolean> on) {
        for (Band o : live) {
            if (o == b || !b.sameGrid(o)) {
                continue;
            }
            Tile t = o.keys.get(key);
            if (t != null && (t.shape == null || on.containsKey(t.shape))) {
                return t;
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- motion

    private void animate() {
        long now = AlcTime.ms();
        double dt = Math.min(0.1, (now - lastFrame) / 1000.0);
        lastFrame = now;
        boolean kicked = listen(now, (float) dt);
        swayT += dt * quiet;
        flowPos += dt * (flow / 100.0 * 0.5 + 0.6 * changeEnv) * quiet;
        if (live.isEmpty() && parked.isEmpty()) {
            return;
        }
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        // redone (or an undone Clear): back on the canvas, so back to moving
        for (Iterator<Band> pi = parked.iterator(); pi.hasNext();) {
            Band b = pi.next();
            if (on.containsKey(b.tileList.get(0).shape)) {
                pi.remove();
                live.add(b);
            }
        }
        boolean any = false;
        for (Iterator<Band> it = live.iterator(); it.hasNext();) {
            Band b = it.next();
            if (kicked && flip > 0) {
                b.waveStart = now;
                b.waveId++;
            }
            if (b == drawing) {
                update(b, now);
                any = true;
                continue;
            }
            if (b.tileList.isEmpty() || !on.containsKey(b.tileList.get(0).shape)) {
                it.remove();   // undone or cleared
                if (!b.tileList.isEmpty()) {
                    park(java.util.Collections.singletonList(b));
                }
                continue;
            }
            update(b, now);
            any = true;
        }
        if (any) {
            canvas.requestRedraw();
        }
    }

    /** The music: kick, bass, Change, hats and silence. True on a new kick */
    private boolean listen(long now, float dt) {
        int kc = audio.getKickCount(), hc = audio.getHatCount();
        boolean kicked = kc != lastKick;
        kickEnv = kicked ? 1f : kickEnv * (float) Math.exp(-dt * 5);
        lastKick = kc;
        bassEnv = Math.max(audio.getBass(), bassEnv * (float) Math.exp(-dt * 5));
        changeEnv = Math.max(audio.getFlux(), changeEnv * (float) Math.exp(-dt * 4));
        boolean hat = hc != lastHat;
        lastHat = hc;
        float fade = (float) Math.exp(-dt / 0.15);
        for (Band b : live) {
            for (Tile t : b.tileList) {
                t.spark *= fade;
            }
            if (hat && sparkle > 0 && !b.tileList.isEmpty()) {
                int count = Math.max(1, Math.round(b.tileList.size() * sparkle / 100f * 0.03f));
                for (int i = 0; i < count; i++) {
                    b.tileList.get(sparkRandom.nextInt(b.tileList.size())).spark = sparkle / 100f;
                }
            }
        }
        if (audio.getLevel() >= 0.01f) {
            loudAt = now;
        }
        float want = now - loudAt > 1000 ? QUIET : 1f;
        quiet += (want - quiet) * Math.min(1f, dt / 1.5f * 3f);
        return kicked;
    }

    /** Lay out every tile of the band for now */
    private void update(Band b, long now) {
        double gapScale = 1 - gap / 100.0 * 0.6;
        double swellF = 1 + 0.3 * swell / 100.0 * bassEnv;
        double mx = mix / 100.0;
        double front = b.waveStart < 0 ? -1 : (now - b.waveStart) / 1000.0 * WAVE_SPEED;
        double flipShare = flip / 100.0;
        for (Tile t : b.tileList) {
            // the kick's wave reaches this tile: it turns over
            if (front >= 0 && t.wave != b.waveId && t.s <= front && t.flipStart < 0) {
                t.wave = b.waveId;
                if (t.rnd2 < flipShare) {
                    t.flipStart = now;
                }
            }
            double xs = 1;
            boolean shown = t.face;
            if (t.flipStart >= 0) {
                double p = (now - t.flipStart) / (double) FLIP_MS;
                if (p >= 1) {
                    t.face = !t.face;
                    shown = t.face;
                    t.flipStart = -1;
                } else {
                    xs = Math.abs(Math.cos(p * Math.PI));
                    shown = p < 0.5 ? t.face : !t.face;
                }
            }
            double edgeScale = 1 - 0.55 * t.edge * t.edge;
            double ripple = 0.94 + 0.06 * Math.sin(t.s * 0.03 - swayT * 2.5);
            double sc = gapScale * edgeScale * swellF * ripple;
            GeneralPath p = new GeneralPath(GeneralPath.WIND_NON_ZERO, t.rel.length + 1);
            for (int q = 0; q < t.rel.length; q++) {
                double gx = t.rel[q][0] * sc * Math.max(0.04, xs), gy = t.rel[q][1] * sc;
                float x = (float) (t.cx + b.cos * gx - b.sin * gy), y = (float) (t.cy + b.sin * gx + b.cos * gy);
                if (q == 0) {
                    p.moveTo(x, y);
                } else {
                    p.lineTo(x, y);
                }
            }
            p.closePath();
            double off = (1 - mx) * (t.s / BAND) + mx * t.rnd + (shown ? 0.5 : 0) - flowPos;
            if (t.kind != 0 && b.pal.length > 1) {
                // mixed tilings: the other kind of shape is the next colour; otherwise a slight shift by the way it lies
                off += (AlcTessMath.mixed(b.type) ? 1.0 : 0.3) / b.pal.length;
            }
            Color c = AlcTessMath.paletteAt(b.pal, off);
            if (t.spark > 0.01f) {
                float k = Math.min(1f, t.spark);
                c = new Color((int) (c.getRed() + (255 - c.getRed()) * k), (int) (c.getGreen() + (255 - c.getGreen()) * k),
                        (int) (c.getBlue() + (255 - c.getBlue()) * k));
            }
            if (t.shape == null) {
                t.shape = new AlcShape(p, c, 255, STYLE_FILL, 1);
                canvas.createShapes.add(t.shape);
            } else {
                t.shape.setPath(p);
                t.shape.setColor(c);
            }
        }
    }
}
