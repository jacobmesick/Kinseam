/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Roots brush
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
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.alchemy.core.*;

/**
 * Roots: roots grow down from the stroke. Seeds along the stroke each send a root down; it
 * wanders while gravity pulls it, and branches to the sides. A kick sends a glow of sap from
 * the stroke down every root, the bass makes them grow in spurts, busy music makes the sap
 * brighter and faster. In silence they keep growing slowly and the sap beats like a heart.
 * <p>
 * The whole root system is planned while the pen moves and its shapes are made with the
 * stroke (so it undoes as one step); growth reveals it. A grown root never changes again.
 */
public class Roots extends AlcModule implements AlcConstants {

    static final String EARTH = "Earth", TWO = "Your two colours", SPECTRUM = "Spectrum";

    // ---- Settings
    private int depth = 160;     // px, how far roots reach (new strokes)
    private int density = 50;    // seeds along the stroke (new strokes)
    private int branches = 2;    // levels (new strokes)
    private int thickness = 6;   // px at the base (new strokes)
    private int wiggle = 50;     // (new strokes)
    private int grow = 50;
    private int bass = 50;
    private int sap = 60;
    private String colours = EARTH;

    private static final float SAMPLE = 3f;
    private static final int MAX_ROOTS = 300;    // per stroke
    private static final int MAX_PULSES = 4;     // per stroke
    private static final int PARKED = 32;
    private static final float QUIET = 0.3f;     // in silence they grow at a third of the speed
    private static final long HEARTBEAT_MS = 2500;

    /** One stroke's root system */
    private final class System_ {

        final List<float[]> pts = new ArrayList<float[]>();
        final List<RootMath.Root> roots = new ArrayList<RootMath.Root>();
        final List<Double> base = new ArrayList<Double>();       // distance from the stroke
        final List<AlcShape> shapes = new ArrayList<AlcShape>();
        final List<Boolean> done = new ArrayList<Boolean>();
        final List<Integer> sapRoots = new ArrayList<Integer>();
        final List<AlcShape> sapShapes = new ArrayList<AlcShape>();
        final List<double[]> pulses = new ArrayList<double[]>();  // {position px, speed px/s}
        final Random random;
        final double spacing, reach, width, wig;
        final int levels;
        Color[] pal;
        double g, walked, nextSeed, farthest;
        boolean complete, sapShown;
        AlcShape ground;      // the rhizome along the stroke, drawn with the pen

        System_(long seed) {
            random = new Random(seed);
            pal = palette();
            spacing = 90 - density * 0.6;
            reach = depth;
            width = thickness;
            wig = wiggle / 50.0;
            levels = branches;
            nextSeed = spacing * 0.4;
        }
    }

    private System_ drawing;
    private final List<System_> live = new ArrayList<System_>();
    private final List<System_> parked = new ArrayList<System_>();
    private long lastFrame, lastPulse;
    private float bassEnv, changeEnv, quiet = 1f;
    private int lastKick;
    private long loudAt;
    private AlcToolBarSubSection subToolBarSection;
    private AlcSubComboBox colourBox;
    private boolean fillingList;

    public Roots() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        lastKick = audio.getKickCount();
        loudAt = java.lang.System.currentTimeMillis();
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
        lastFrame = java.lang.System.currentTimeMillis();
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

    private void park(List<System_> cs) {
        for (System_ c : cs) {
            if (!c.shapes.isEmpty() && c != drawing) {
                parked.add(c);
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
        colourBox.setToolTipText("Where the colours come from (new strokes): earth, your two colours, a spectrum, or a palette from the Colour Palette window");
        fillColourList();
        colourBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (!fillingList) {
                    Object o = colourBox.getComboBox().getSelectedItem();
                    colours = o == null ? EARTH : o.toString();
                }
            }
        });
        subToolBarSection.add(colourBox);
        final AlcSubSlider de = slider("Depth", 40, 400, depth, "How far down the roots reach (new strokes)");
        final AlcSubSlider dn = slider("Density", 0, 100, density, "How many roots start along the stroke (new strokes)");
        final AlcSubSlider br = slider("Branches", 0, 3, branches, "How many times the roots branch (new strokes)");
        final AlcSubSlider th = slider("Thickness", 1, 20, thickness, "How thick the roots are at the stroke (new strokes)");
        final AlcSubSlider wi = slider("Wiggle", 0, 100, wiggle, "How much the roots wander (new strokes)");
        final AlcSubSlider gr = slider("Grow", 0, 100, grow, "How fast the roots grow");
        final AlcSubSlider ba = slider("Bass", 0, 100, bass, "The bass and busy music make them grow in spurts");
        final AlcSubSlider sa = slider("Sap", 0, 100, sap, "Kicks send glowing sap down the roots");
        ChangeListener l = new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                depth = de.getValue();
                density = dn.getValue();
                branches = br.getValue();
                thickness = th.getValue();
                wiggle = wi.getValue();
                grow = gr.getValue();
                bass = ba.getValue();
                sap = sa.getValue();
            }
        };
        for (AlcSubSlider x : new AlcSubSlider[]{de, dn, br, th, wi, gr, ba, sa}) {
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
            colourBox.addItem(EARTH);
            colourBox.addItem(TWO);
            colourBox.addItem(SPECTRUM);
            List<String> names = AlcPalettes.names();
            for (String n : names) {
                colourBox.addItem(n);
            }
            if (!colours.equals(EARTH) && !colours.equals(TWO) && !colours.equals(SPECTRUM) && !names.contains(colours)) {
                colours = EARTH;
            }
            colourBox.getComboBox().setSelectedItem(colours);
        } finally {
            fillingList = false;
        }
    }

    private Color[] palette() {
        if (EARTH.equals(colours)) {
            return RootMath.earth();
        }
        if (SPECTRUM.equals(colours)) {
            return RootMath.spectrum();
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
        drawing = new System_(java.lang.System.nanoTime());
        live.add(drawing);
        drawing.pts.add(new float[]{e.getX(), e.getY(), pressure()});
        drawing.ground = new AlcShape(new GeneralPath(), RootMath.paletteAt(drawing.pal, 0), 235, STYLE_FILL, 1);
        canvas.createShapes.add(drawing.ground);
        canvas.redraw();
    }

    private float pressure() {
        float p = canvas.getPenPressure();
        return p <= 0 ? 1f : Math.max(0.2f, Math.min(1f, p));
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        System_ c = drawing;
        if (c == null) {
            return;
        }
        float[] last = c.pts.get(c.pts.size() - 1);
        float dx = e.getX() - last[0], dy = e.getY() - last[1];
        float d = (float) Math.hypot(dx, dy);
        if (d < SAMPLE) {
            return;
        }
        int steps = (int) (d / SAMPLE);
        float p = pressure();
        for (int i = 1; i <= steps; i++) {
            float x = last[0] + dx * i / steps, y = last[1] + dy * i / steps;
            c.pts.add(new float[]{x, y, p});
            c.walked += d / steps;
            if (c.walked >= c.nextSeed) {
                c.nextSeed += c.spacing * (0.7 + c.random.nextDouble() * 0.6);
                root(c, x, y, p, Math.PI / 2 + c.random.nextGaussian() * 0.25, 0.75 + c.random.nextDouble() * 0.35);
            }
        }
        ground(c);
        canvas.redraw();
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        System_ c = drawing;
        if (c == null) {
            return;
        }
        drawing = null;
        if (c.roots.isEmpty()) {
            // a tap: a little tuft of roots
            float[] p = c.pts.get(0);
            for (int k = -1; k <= 1; k++) {
                root(c, p[0], p[1], p[2], Math.PI / 2 + k * 0.55 + c.random.nextGaussian() * 0.1, k == 0 ? 1.0 : 0.7);
            }
        }
        // the sap runs on top of the roots
        for (int i = 0; i < c.roots.size(); i++) {
            if (c.roots.get(i).depth <= 1) {
                AlcShape sh = new AlcShape(new GeneralPath(), Color.WHITE, 0, STYLE_FILL, 1);
                c.sapRoots.add(i);
                c.sapShapes.add(sh);
                canvas.createShapes.add(sh);
            }
        }
        if (c.shapes.isEmpty()) {
            live.remove(c);
        }
        if (c.pts.size() < 2) {
            canvas.createShapes.remove(c.ground);   // a tap has no rhizome
        }
        canvas.commitShapes();
        canvas.redraw();
    }

    /** The rhizome along the stroke: every STEP px of the stroke, thinning towards the pen */
    private void ground(System_ c) {
        List<float[]> pts = new ArrayList<float[]>();
        double since = RootMath.STEP;
        float[] prev = null;
        for (float[] q : c.pts) {
            if (prev != null) {
                since += Math.hypot(q[0] - prev[0], q[1] - prev[1]);
            }
            prev = q;
            if (since >= RootMath.STEP) {
                pts.add(new float[]{q[0], q[1]});
                since = 0;
            }
        }
        if (pts.size() < 2) {
            return;
        }
        RootMath.Root r = new RootMath.Root();
        r.path = pts.toArray(new float[pts.size()][]);
        r.len = (pts.size() - 1) * RootMath.STEP;
        r.width = Math.max(1.2, c.width * 0.6);
        r.parent = -1;
        GeneralPath p = new GeneralPath(GeneralPath.WIND_NON_ZERO, pts.size() * 2 + 2);
        RootMath.outline(r, r.len, p);
        c.ground.setPath(p);
    }

    /** A main root and its branches, with their (empty) shapes */
    private void root(System_ c, double x, double y, float p, double angle, double share) {
        int from = c.roots.size();
        RootMath.plan(c.roots, c.random, x, y, angle, c.reach * share * p, Math.max(1.2, c.width * p), c.levels, c.wig, c.g, MAX_ROOTS);
        if (c.roots.size() == from) {
            return;
        }
        double start0 = c.roots.get(from).start;
        for (int i = from; i < c.roots.size(); i++) {
            RootMath.Root r = c.roots.get(i);
            double b = r.start - start0;
            c.base.add(b);
            c.farthest = Math.max(c.farthest, b + r.len);
            AlcShape sh = new AlcShape(new GeneralPath(), colourOf(c, r), alphaOf(r), STYLE_FILL, 1);
            c.shapes.add(sh);
            c.done.add(Boolean.FALSE);
            canvas.createShapes.add(sh);
        }
    }

    private Color colourOf(System_ c, RootMath.Root r) {
        return RootMath.paletteAt(c.pal, r.depth * 0.25 + r.shade * 0.2);
    }

    private static int alphaOf(RootMath.Root r) {
        return Math.max(150, 245 - r.depth * 30);
    }

    // ---------------------------------------------------------------- motion

    private void animate() {
        long now = java.lang.System.currentTimeMillis();
        double dt = Math.min(0.1, (now - lastFrame) / 1000.0);
        lastFrame = now;
        boolean kicked = listen(now, (float) dt);
        if (live.isEmpty() && parked.isEmpty()) {
            return;
        }
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        for (Iterator<System_> pi = parked.iterator(); pi.hasNext();) {
            System_ c = pi.next();
            if (on.containsKey(c.shapes.get(0))) {
                pi.remove();
                live.add(c);
            }
        }
        // the sap: on a kick, or a slow heartbeat in silence
        double pulseSpeed = 0;
        if (sap > 0) {
            if (kicked) {
                pulseSpeed = 260 + 340 * changeEnv;
            } else if (quiet < 0.6f && now - lastPulse > HEARTBEAT_MS) {
                pulseSpeed = 140;
            }
            if (pulseSpeed > 0) {
                lastPulse = now;
            }
        }
        double speed = (8 + grow / 100.0 * 60) * (1 + 1.5 * bass / 100.0 * bassEnv + bass / 100.0 * changeEnv) * quiet;
        boolean any = false;
        for (Iterator<System_> it = live.iterator(); it.hasNext();) {
            System_ c = it.next();
            if (c != drawing && (c.shapes.isEmpty() || !on.containsKey(c.shapes.get(0)))) {
                it.remove();
                if (!c.shapes.isEmpty()) {
                    park(java.util.Collections.singletonList(c));
                }
                continue;
            }
            c.g += speed * dt;
            if (c != drawing && pulseSpeed > 0) {
                if (c.pulses.size() >= MAX_PULSES) {
                    c.pulses.remove(0);
                }
                c.pulses.add(new double[]{0, pulseSpeed});
            }
            any |= update(c, dt);
        }
        if (any) {
            canvas.requestRedraw();
        }
    }

    /** The music: kick, bass, Change and silence. True on a new kick */
    private boolean listen(long now, float dt) {
        int kc = audio.getKickCount();
        boolean kicked = kc != lastKick;
        lastKick = kc;
        bassEnv = Math.max(audio.getBass(), bassEnv * (float) Math.exp(-dt * 5));
        changeEnv = Math.max(audio.getFlux(), changeEnv * (float) Math.exp(-dt * 4));
        if (audio.getLevel() >= 0.01f) {
            loudAt = now;
        }
        float want = now - loudAt > 1000 ? QUIET : 1f;
        quiet += (want - quiet) * Math.min(1f, dt / 1.5f * 3f);
        return kicked;
    }

    /** Grow the roots to the clock and move the sap. True if anything changed */
    private boolean update(System_ c, double dt) {
        boolean changed = false;
        if (!c.complete) {
            boolean all = true;
            for (int i = 0; i < c.roots.size(); i++) {
                if (c.done.get(i)) {
                    continue;
                }
                RootMath.Root r = c.roots.get(i);
                double grown = c.g - r.start;
                if (grown <= 0) {
                    all = false;
                    continue;
                }
                GeneralPath p = new GeneralPath(GeneralPath.WIND_NON_ZERO, 64);
                RootMath.outline(r, grown, p);
                c.shapes.get(i).setPath(p);
                changed = true;
                if (grown >= r.len) {
                    c.done.set(i, Boolean.TRUE);   // full grown: never touched again
                } else {
                    all = false;
                }
            }
            c.complete = all && c != drawing;
        }
        if (c.pulses.isEmpty()) {
            if (c.sapShown) {
                for (AlcShape sh : c.sapShapes) {
                    sh.setPath(new GeneralPath());
                }
                c.sapShown = false;
                changed = true;
            }
            return changed;
        }
        for (Iterator<double[]> it = c.pulses.iterator(); it.hasNext();) {
            double[] pu = it.next();
            pu[0] += pu[1] * dt;
            if (pu[0] > c.farthest + 40) {
                it.remove();
            }
        }
        double half = 14 + sap * 0.22;
        int alpha = (int) Math.min(255, 70 + sap * 1.2 + 60 * changeEnv);
        for (int k = 0; k < c.sapShapes.size(); k++) {
            int i = c.sapRoots.get(k);
            RootMath.Root r = c.roots.get(i);
            double b = c.base.get(i), grown = Math.min(r.len, c.g - r.start);
            GeneralPath p = new GeneralPath(GeneralPath.WIND_NON_ZERO, 32);
            for (double[] pu : c.pulses) {
                double s = pu[0] - b;
                RootMath.stretch(r, s - half, Math.min(grown, s + half), 0.75, p);
            }
            AlcShape sh = c.sapShapes.get(k);
            sh.setPath(p);
            sh.setAlpha(alpha);
            sh.setColor(glow(colourOf(c, r)));
        }
        c.sapShown = true;
        return true;
    }

    /** A root colour lit up: most of the way to warm white */
    private static Color glow(Color c) {
        double k = 0.7;
        return new Color((int) (c.getRed() + (255 - c.getRed()) * k), (int) (c.getGreen() + (246 - c.getGreen()) * k),
                (int) (c.getBlue() + (214 - c.getBlue()) * k));
    }
}
