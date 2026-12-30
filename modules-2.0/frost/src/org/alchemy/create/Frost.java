/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Frost brush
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
 * Frost: ice crystals grow out of the stroke. Seeds along the stroke send needles out to
 * either side on a six-fold lattice, and needles branch at +-60 degrees. The bass and busy
 * music make it grow in spurts, hats twinkle glints on the needle tips, a kick flashes a
 * burst of them. In silence frost keeps forming, slowly, until it is complete.
 * <p>
 * The whole crystal is planned while the pen moves and its shapes are made with the stroke
 * (so it undoes as one step); growth reveals it. A full-grown needle never changes again.
 */
public class Frost extends AlcModule implements AlcConstants {

    static final String ICE = "Ice", TWO = "Your two colours", SPECTRUM = "Spectrum";

    // ---- Settings
    private int reach = 70;      // px, longest needle (new strokes)
    private int density = 50;    // seeds along the stroke (new strokes)
    private int branches = 2;    // levels (new strokes)
    private int grow = 50;
    private int bass = 50;
    private int glint = 50;
    private int shimmer = 50;
    private String colours = ICE;

    private static final float SAMPLE = 3f;
    private static final int MAX_NEEDLES = 800;   // per stroke
    private static final int POOL = 24;           // glints per stroke
    private static final int PARKED = 32;
    private static final float QUIET = 0.33f;     // frost forms in stillness: a third of the speed
    private static final long GLINT_MS = 350;

    private static final class Glint {

        double x, y, size;
        long born = -1;
        AlcShape shape;
    }

    /** One stroke's crystal */
    private final class Crystal {

        final List<float[]> pts = new ArrayList<float[]>();   // x, y, pressure
        final List<FrostMath.Needle> needles = new ArrayList<FrostMath.Needle>();
        final List<AlcShape> shapes = new ArrayList<AlcShape>();
        final List<Boolean> done = new ArrayList<Boolean>();
        final Glint[] pool = new Glint[POOL];
        final Random random;
        final double spacing, mainLen;
        final int depth;
        Color[] pal;
        double g;             // the growth clock, px
        double walked, nextSeed;
        boolean complete;

        Crystal(long seed) {
            random = new Random(seed);
            pal = palette();
            spacing = 75 - density * 0.55;
            mainLen = reach;
            depth = branches;
            nextSeed = spacing * 0.5;
            for (int i = 0; i < POOL; i++) {
                pool[i] = new Glint();
            }
        }
    }

    private Crystal drawing;
    private final List<Crystal> live = new ArrayList<Crystal>();
    private final List<Crystal> parked = new ArrayList<Crystal>();
    private long lastFrame;
    private float kickEnv, bassEnv, changeEnv, quiet = 1f;
    private int lastKick, lastHat;
    private long loudAt;
    private final Random glintRandom = new Random();
    private AlcToolBarSubSection subToolBarSection;
    private AlcSubComboBox colourBox;
    private boolean fillingList;

    public Frost() {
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
        park(live);
        live.clear();
    }

    private void park(List<Crystal> cs) {
        for (Crystal c : cs) {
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
        colourBox.setToolTipText("Where the colours come from (new strokes): ice, your two colours, a spectrum, or a palette from the Colour Palette window");
        fillColourList();
        colourBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (!fillingList) {
                    Object o = colourBox.getComboBox().getSelectedItem();
                    colours = o == null ? ICE : o.toString();
                }
            }
        });
        subToolBarSection.add(colourBox);
        final AlcSubSlider re = slider("Reach", 20, 200, reach, "How far the needles grow (new strokes)");
        final AlcSubSlider de = slider("Density", 0, 50, density, "How many crystals start along the stroke (new strokes)");
        de.setSavedRange(0, 100);   // (it went to 100: crystals so small and many cost a lot and hardly show)
        final AlcSubSlider br = slider("Branches", 0, 3, branches, "How many times the needles branch (new strokes)");
        final AlcSubSlider gr = slider("Grow", 0, 100, grow, "How fast the frost grows");
        final AlcSubSlider ba = slider("Bass", 0, 100, bass, "The bass and busy music make it grow in spurts");
        final AlcSubSlider gl = slider("Glint", 0, 100, glint, "Hats twinkle on the needle tips");
        final AlcSubSlider sh = slider("Shimmer", 0, 100, shimmer, "A kick flashes a burst of glints");
        ChangeListener l = new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                reach = re.getValue();
                density = de.getValue();
                branches = br.getValue();
                grow = gr.getValue();
                bass = ba.getValue();
                glint = gl.getValue();
                shimmer = sh.getValue();
            }
        };
        for (AlcSubSlider x : new AlcSubSlider[]{re, de, br, gr, ba, gl, sh}) {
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
            colourBox.addItem(ICE);
            colourBox.addItem(TWO);
            colourBox.addItem(SPECTRUM);
            List<String> names = AlcPalettes.names();
            for (String n : names) {
                colourBox.addItem(n);
            }
            if (!colours.equals(ICE) && !colours.equals(TWO) && !colours.equals(SPECTRUM) && !names.contains(colours)) {
                colours = ICE;
            }
            colourBox.getComboBox().setSelectedItem(colours);
        } finally {
            fillingList = false;
        }
    }

    private Color[] palette() {
        if (ICE.equals(colours)) {
            return FrostMath.ice();
        }
        if (SPECTRUM.equals(colours)) {
            return FrostMath.spectrum();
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
        drawing = new Crystal(System.nanoTime());
        live.add(drawing);
        drawing.pts.add(new float[]{e.getX(), e.getY(), pressure()});
        canvas.redraw();
    }

    private float pressure() {
        float p = canvas.getPenPressure();
        return p <= 0 ? 1f : Math.max(0.2f, Math.min(1f, p));
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        Crystal c = drawing;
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
        double dir = Math.atan2(dy, dx);
        for (int i = 1; i <= steps; i++) {
            float x = last[0] + dx * i / steps, y = last[1] + dy * i / steps;
            c.pts.add(new float[]{x, y, p});
            c.walked += d / steps;
            if (c.walked >= c.nextSeed) {
                c.nextSeed += c.spacing * (0.8 + c.random.nextDouble() * 0.4);
                seed(c, x, y, p, dir);
            }
        }
        canvas.redraw();
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        Crystal c = drawing;
        if (c == null) {
            return;
        }
        drawing = null;
        if (c.needles.isEmpty()) {
            // a tap: a six-armed snowflake
            float[] p = c.pts.get(0);
            double turn = c.random.nextDouble() * 0.12 - 0.06;
            for (int k = 0; k < 6; k++) {
                main(c, p[0], p[1], p[2], k * Math.PI / 3 + turn, 0.85);
            }
        }
        // the glints go on top of the ice
        for (Glint gl : c.pool) {
            gl.shape = new AlcShape(new GeneralPath(), Color.WHITE, 255, STYLE_FILL, 1);
            canvas.createShapes.add(gl.shape);
        }
        if (c.shapes.isEmpty()) {
            live.remove(c);
        }
        canvas.commitShapes();
        canvas.redraw();
    }

    /** A seed on the stroke: a needle out to either side, and one along it to the next seed */
    private void seed(Crystal c, float x, float y, float p, double dir) {
        int from = c.needles.size();
        FrostMath.plan(c.needles, c.random, x, y, FrostMath.snap(dir, 0), c.spacing * 1.15, 1.0 + c.mainLen * 0.006,
                Math.min(1, c.depth), c.g, MAX_NEEDLES);
        shapes(c, from);
        for (int side = -1; side <= 1; side += 2) {
            double a = FrostMath.snap(dir + side * Math.PI / 2 + (c.random.nextDouble() - 0.5) * 0.9, (c.random.nextDouble() - 0.5) * 0.08);
            main(c, x, y, p, a, 0.55 + c.random.nextDouble() * 0.45);
        }
    }

    private void main(Crystal c, double x, double y, float p, double angle, double share) {
        int from = c.needles.size();
        FrostMath.plan(c.needles, c.random, x, y, angle, c.mainLen * share * p, 1.2 + c.mainLen * 0.008, c.depth, c.g, MAX_NEEDLES);
        shapes(c, from);
    }

    /** Shapes for the needles planned from 'from' on (empty until they grow) */
    private void shapes(Crystal c, int from) {
        for (int i = from; i < c.needles.size(); i++) {
            FrostMath.Needle n = c.needles.get(i);
            AlcShape sh = new AlcShape(new GeneralPath(), colourOf(c, n), alphaOf(n), STYLE_FILL, 1);
            c.shapes.add(sh);
            c.done.add(Boolean.FALSE);
            canvas.createShapes.add(sh);
        }
    }

    private Color colourOf(Crystal c, FrostMath.Needle n) {
        return FrostMath.paletteAt(c.pal, n.depth * 0.22 + n.shade * 0.15);
    }

    private static int alphaOf(FrostMath.Needle n) {
        return Math.max(110, 240 - n.depth * 40);
    }

    // ---------------------------------------------------------------- motion

    private void animate() {
        long now = AlcTime.ms();
        double dt = Math.min(0.1, (now - lastFrame) / 1000.0);
        lastFrame = now;
        boolean kicked = listen(now, (float) dt);
        if (live.isEmpty() && parked.isEmpty()) {
            return;
        }
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        for (Iterator<Crystal> pi = parked.iterator(); pi.hasNext();) {
            Crystal c = pi.next();
            if (on.containsKey(c.shapes.get(0))) {
                pi.remove();
                live.add(c);
            }
        }
        double speed = (2 + grow / 100.0 * 16) * (1 + 1.5 * bass / 100.0 * bassEnv + bass / 100.0 * changeEnv) * quiet;
        boolean any = false;
        for (Iterator<Crystal> it = live.iterator(); it.hasNext();) {
            Crystal c = it.next();
            if (c != drawing && (c.shapes.isEmpty() || !on.containsKey(c.shapes.get(0)))) {
                it.remove();
                if (!c.shapes.isEmpty()) {
                    park(java.util.Collections.singletonList(c));
                }
                continue;
            }
            c.g += speed * dt;
            if (c != drawing) {
                sparkle(c, now, kicked);
            }
            any |= update(c, now);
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
        if (hat && glint > 0) {
            int count = Math.max(1, Math.round(glint / 100f * 4));
            for (Crystal c : live) {
                if (c != drawing) {
                    for (int i = 0; i < count; i++) {
                        glint(c, now);
                    }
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

    private void sparkle(Crystal c, long now, boolean kicked) {
        if (kicked && shimmer > 0) {
            int count = Math.round(shimmer / 100f * 14);
            for (int i = 0; i < count; i++) {
                glint(c, now);
            }
        }
    }

    /** A glint on a grown needle tip: the oldest of the pool is reused */
    private void glint(Crystal c, long now) {
        if (c.needles.isEmpty() || c.pool[0].shape == null) {
            return;
        }
        FrostMath.Needle n = null;
        double len = 0;
        for (int tries = 0; tries < 6 && n == null; tries++) {
            FrostMath.Needle q = c.needles.get(glintRandom.nextInt(c.needles.size()));
            double l = FrostMath.grown(q, c.g);
            if (l > 3) {
                n = q;
                len = l;
            }
        }
        if (n == null) {
            return;
        }
        Glint gl = c.pool[0];
        for (Glint q : c.pool) {
            if (q.born < 0) {
                gl = q;
                break;
            }
            if (q.born < gl.born) {
                gl = q;
            }
        }
        gl.x = n.x + Math.cos(n.angle) * len;
        gl.y = n.y + Math.sin(n.angle) * len;
        gl.size = 3 + glintRandom.nextDouble() * 5;
        gl.born = now;
    }

    /** Grow the crystal to its clock, and move its glints. True if anything changed */
    private boolean update(Crystal c, long now) {
        boolean changed = false;
        if (!c.complete) {
            boolean all = true;
            for (int i = 0; i < c.needles.size(); i++) {
                if (c.done.get(i)) {
                    continue;
                }
                FrostMath.Needle n = c.needles.get(i);
                double len = FrostMath.grown(n, c.g);
                if (len <= 0) {
                    all = false;
                    continue;
                }
                double[][] t = FrostMath.needle(n.x, n.y, n.angle, len, n.halfW * Math.min(1, 0.4 + len / Math.max(1, n.maxLen)));
                GeneralPath p = new GeneralPath(GeneralPath.WIND_NON_ZERO, 4);
                p.moveTo((float) t[0][0], (float) t[0][1]);
                p.lineTo((float) t[1][0], (float) t[1][1]);
                p.lineTo((float) t[2][0], (float) t[2][1]);
                p.closePath();
                c.shapes.get(i).setPath(p);
                changed = true;
                if (len >= n.maxLen) {
                    c.done.set(i, Boolean.TRUE);   // full grown: never touched again
                } else {
                    all = false;
                }
            }
            c.complete = all && c != drawing;
        }
        for (Glint gl : c.pool) {
            if (gl.shape == null || gl.born < 0) {
                continue;
            }
            double age = (now - gl.born) / (double) GLINT_MS;
            changed = true;
            if (age >= 1) {
                gl.born = -1;
                gl.shape.setPath(new GeneralPath());
                continue;
            }
            // a four-point star that flares and fades
            double r = gl.size * Math.sin(Math.PI * Math.min(1, age * 1.4)), w = r * 0.22;
            GeneralPath p = new GeneralPath(GeneralPath.WIND_NON_ZERO, 9);
            for (int q = 0; q < 8; q++) {
                double a = q * Math.PI / 4, rr = q % 2 == 0 ? r : w;
                float x = (float) (gl.x + Math.cos(a) * rr), y = (float) (gl.y + Math.sin(a) * rr);
                if (q == 0) {
                    p.moveTo(x, y);
                } else {
                    p.lineTo(x, y);
                }
            }
            p.closePath();
            gl.shape.setPath(p);
            gl.shape.setAlpha((int) Math.round(255 * (1 - age)));
            gl.shape.setColor(Color.WHITE);
        }
        return changed;
    }
}
