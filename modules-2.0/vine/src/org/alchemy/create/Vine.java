/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Vine brush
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
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.alchemy.core.*;

/**
 * Vine: a vine grows along the stroke, from where you started to where you lifted the pen.
 * Leaves unfurl as it passes, tendrils curl, and buds open into flowers as the music builds,
 * wide open on the drop. On a drop, petals (and with a high Shed, some leaves) come off and
 * drift down, then grow back. In a breakdown it droops a little; in silence it wilts, the
 * leaves hanging and turning brown, and comes back to life with the music.
 * <p>
 * A stroke is seven shapes (stem, leaves, tendrils, flowers, hearts, falling petals, falling
 * leaves), made once and rebuilt in place every frame.
 */
public class Vine extends AlcModule implements AlcConstants {

    static final String GARDEN = "Garden", TWO = "Your two colours", SPECTRUM = "Spectrum";

    // ---- Settings
    private int size = 14;
    private int leaves = 34;     // px between leaves, new strokes
    private int flowers = 35;    // share of nodes that flower, new strokes
    private int grow = 55;
    private int shed = 60;
    private int wilt = 70;
    private String colours = GARDEN;

    private static final int MAX_POINTS = 4000;     // per stroke
    private static final int MAX_NODES = 160;       // per stroke
    private static final int MAX_BITS = 240;        // falling bits per stroke
    private static final double STEP = 3;           // px between stem points
    private static final long UNFURL_MS = 700;
    private static final int PARKED = 32;
    private static final Color STEM = new Color(58, 104, 48), HEART = new Color(250, 206, 90);
    private static final Color[] GREENS = {new Color(72, 150, 64), new Color(96, 168, 76), new Color(58, 134, 88), new Color(110, 160, 60)};

    private static final int LEAF = 0, FLOWER = 1;

    /** A place on the stem with a leaf, and maybe a flower or a tendril */
    private static final class Node {

        double s, jitter, phase, rot;
        int side, kind, petals, left;
        boolean tendril, leafGone;
        long born = -1, regrowAt, lastPetal;
    }

    /** One stroke's vine */
    private final class Stroke {

        final Random random;
        float[] xs = new float[64], ys = new float[64];
        double[] arc = new double[64];
        int count;
        double grown, nextNode;
        int nextSide = 1;
        final double sz = size * pressure(), gap = leaves;
        final int flowerShare = flowers;
        final List<Node> nodes = new ArrayList<Node>();
        final List<VineMath.Bit> bits = new ArrayList<VineMath.Bit>();
        final Color stemC, leafC, flowerC, heartC;
        final AlcShape[] shapes = new AlcShape[7];

        Stroke(long seed) {
            random = new Random(seed);
            nextNode = gap / 2;
            Color[] c = colours(new Random(seed + 1));
            stemC = c[0];
            leafC = c[1];
            flowerC = c[2];
            heartC = c[3];
        }

        double length() {
            return count == 0 ? 0 : arc[count - 1];
        }

        void add(float x, float y) {
            if (count >= MAX_POINTS) {
                return;
            }
            if (count == xs.length) {
                xs = java.util.Arrays.copyOf(xs, count * 2);
                ys = java.util.Arrays.copyOf(ys, count * 2);
                arc = java.util.Arrays.copyOf(arc, count * 2);
            }
            xs[count] = x;
            ys[count] = y;
            arc[count] = count == 0 ? 0 : arc[count - 1] + Math.hypot(x - xs[count - 1], y - ys[count - 1]);
            count++;
            while (nextNode <= length() && nodes.size() < MAX_NODES) {
                Node n = new Node();
                n.s = nextNode;
                n.side = nextSide;
                nextSide = -nextSide;
                n.jitter = 0.8 + 0.4 * random.nextDouble();
                n.phase = random.nextDouble() * 6.28;
                n.rot = random.nextDouble() * 6.28;
                n.kind = random.nextInt(100) < flowerShare ? FLOWER : LEAF;
                n.tendril = n.kind == LEAF && random.nextInt(100) < 30;
                n.petals = 5 + random.nextInt(2);
                n.left = n.petals;
                nodes.add(n);
                nextNode += gap;
            }
        }

        /** index of the segment holding arc position s */
        int seg(double s) {
            int lo = 0, hi = count - 1;
            while (lo < hi - 1) {
                int mid = (lo + hi) >>> 1;
                if (arc[mid] <= s) {
                    lo = mid;
                } else {
                    hi = mid;
                }
            }
            return lo;
        }

        /** x, y and the stem's angle at s */
        double[] at(double s) {
            if (count == 1) {
                return new double[]{xs[0], ys[0], 0};
            }
            int i = seg(s);
            double l = arc[i + 1] - arc[i];
            double t = l <= 0 ? 0 : (s - arc[i]) / l;
            return new double[]{xs[i] + (xs[i + 1] - xs[i]) * t, ys[i] + (ys[i + 1] - ys[i]) * t,
                Math.atan2(ys[i + 1] - ys[i], xs[i + 1] - xs[i])};
        }
    }

    private Stroke drawing;
    private final List<Stroke> live = new ArrayList<Stroke>();
    private final List<Stroke> parked = new ArrayList<Stroke>();
    private double bloom = 0.4, vigor = 1, swayT;
    private float kickEnv;
    private int lastKick, lastDrop;
    private long loudAt, lastFrame;
    private AlcToolBarSubSection subToolBarSection;
    private AlcSubComboBox colourBox;
    private boolean fillingList;

    public Vine() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        lastKick = audio.getKickCount();
        lastDrop = AlcAudioSections.get().getDropCount();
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

    private void park(List<Stroke> ss) {
        for (Stroke s : ss) {
            if (s.shapes[0] != null && s != drawing) {
                parked.add(s);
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
        colourBox.setToolTipText("Garden: green leaves, flowers in your first colour. Your two colours: leaves in the first, flowers in the second. "
                + "Spectrum: a different flower colour each stroke. Or a palette from the Colour Palette window (new strokes)");
        fillColourList();
        colourBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (!fillingList) {
                    Object o = colourBox.getComboBox().getSelectedItem();
                    colours = o == null ? GARDEN : o.toString();
                }
            }
        });
        subToolBarSection.add(colourBox);
        final AlcSubSlider si = slider("Size", 4, 40, size, "How big the stem, leaves and flowers are (new strokes; pen pressure too)");
        final AlcSubSlider le = slider("Leaves", 12, 120, leaves, "How far apart the leaves are along the vine (new strokes)");
        final AlcSubSlider fl = slider("Flowers", 0, 100, flowers, "How many leaves have a flower (new strokes). 0: just leaves and tendrils");
        final AlcSubSlider gr = slider("Grow", 0, 100, grow, "How fast the vine grows along your stroke (the music speeds it up). 100: at once");
        final AlcSubSlider sh = slider("Shed", 0, 100, shed, "How much falls on a drop: petals first, then leaves. They grow back. 0: nothing falls");
        final AlcSubSlider wi = slider("Wilt", 0, 100, wilt, "How far it wilts in silence: leaves hang and turn brown, flowers close. 0: never");
        ChangeListener l = new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                size = si.getValue();
                leaves = le.getValue();
                flowers = fl.getValue();
                grow = gr.getValue();
                shed = sh.getValue();
                wilt = wi.getValue();
            }
        };
        for (AlcSubSlider x : new AlcSubSlider[]{si, le, fl, gr, sh, wi}) {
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
            colourBox.addItem(GARDEN);
            colourBox.addItem(TWO);
            colourBox.addItem(SPECTRUM);
            List<String> names = AlcPalettes.names();
            for (String n : names) {
                colourBox.addItem(n);
            }
            if (!colours.equals(GARDEN) && !colours.equals(TWO) && !colours.equals(SPECTRUM) && !names.contains(colours)) {
                colours = GARDEN;
            }
            colourBox.getComboBox().setSelectedItem(colours);
        } finally {
            fillingList = false;
        }
    }

    /** stem, leaf, flower and heart colours for a new stroke */
    private Color[] colours(Random r) {
        Color green = GREENS[r.nextInt(GREENS.length)];
        if (TWO.equals(colours)) {
            Color a = canvas.getColor(), b = canvas.getSecondColor();
            return new Color[]{a.darker(), a, b, HEART};
        }
        if (SPECTRUM.equals(colours)) {
            return new Color[]{STEM, green, Color.getHSBColor(r.nextFloat(), 0.65f, 1f), HEART};
        }
        if (!GARDEN.equals(colours)) {
            List<Color> c = AlcPalettes.colours(colours);
            if (c != null && !c.isEmpty()) {
                Color leaf = c.get(0), fl = c.get(Math.min(c.size() - 1, 1 + r.nextInt(Math.max(1, c.size() - 1))));
                return new Color[]{leaf.darker(), leaf, fl, c.size() > 2 ? c.get(c.size() - 1) : HEART};
            }
        }
        return new Color[]{STEM, green, canvas.getColor(), HEART};
    }

    private float pressure() {
        float p = canvas.getPenPressure();
        return p <= 0 ? 1f : Math.max(0.3f, Math.min(1f, p));
    }

    // ---------------------------------------------------------------- drawing

    @Override
    public void mousePressed(MouseEvent e) {
        Stroke s = new Stroke(org.alchemy.core.AlcLiving.seed());
        drawing = s;
        live.add(s);
        s.add(e.getX(), e.getY());
        update(s, AlcTime.ms(), 0);
        canvas.redraw();
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        Stroke s = drawing;
        if (s == null) {
            return;
        }
        float lx = s.xs[s.count - 1], ly = s.ys[s.count - 1];
        double d = Math.hypot(e.getX() - lx, e.getY() - ly);
        if (d < STEP) {
            return;
        }
        // even steps, so the stem bends smoothly
        int n = (int) (d / STEP);
        for (int i = 1; i <= n; i++) {
            double f = i * STEP / d;
            s.add((float) (lx + (e.getX() - lx) * f), (float) (ly + (e.getY() - ly) * f));
        }
        canvas.redraw();
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        Stroke s = drawing;
        if (s == null) {
            return;
        }
        drawing = null;
        if (s.count < 2) {
            // a tap: a tiny sprout still grows
            s.add(e.getX() + 0.5f, e.getY() - 6);
        }
        update(s, AlcTime.ms(), 0);
        canvas.commitShapes();
        canvas.redraw();
    }

    // ---------------------------------------------------------------- motion

    private void animate() {
        long now = AlcTime.ms();
        double dt = Math.min(0.1, (now - lastFrame) / 1000.0);
        lastFrame = now;
        boolean dropped = listen(now, dt);
        if (live.isEmpty() && parked.isEmpty()) {
            return;
        }
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        for (Iterator<Stroke> pi = parked.iterator(); pi.hasNext();) {
            Stroke s = pi.next();
            if (on.containsKey(s.shapes[0])) {
                pi.remove();
                live.add(s);
            }
        }
        boolean any = false;
        for (Iterator<Stroke> it = live.iterator(); it.hasNext();) {
            Stroke s = it.next();
            if (s != drawing && (s.shapes[0] == null || !on.containsKey(s.shapes[0]))) {
                it.remove();
                if (s.shapes[0] != null) {
                    park(java.util.Collections.singletonList(s));
                }
                continue;
            }
            if (dropped) {
                shedNow(s, now);
            }
            update(s, now, dt);
            any = true;
        }
        if (any) {
            canvas.requestRedraw();
        }
    }

    /** The music: loudness, kicks, sections. True on a new drop */
    private boolean listen(long now, double dt) {
        float level = audio.getLevel();
        if (!VineMath.isQuiet(level)) {
            loudAt = now;
        }
        int kc = audio.getKickCount();
        kickEnv = kc != lastKick ? 1f : kickEnv * (float) Math.exp(-dt * 5);
        lastKick = kc;
        AlcAudioSections sec = AlcAudioSections.get();
        int section = sec.getSection();
        double bt = VineMath.bloomTarget(section, sec.getSectionBars(), level, sec.isReady());
        bloom = VineMath.approach(bloom, bt, dt, bt > bloom ? 1.2 : 2.5);
        double vt = VineMath.vigorTarget(level, (now - loudAt) / 1000.0, section);
        vigor = VineMath.approach(vigor, vt, dt, vt > vigor ? 1.0 : 3.0);
        swayT += dt * (0.3 + 0.7 * vigor);
        int dc = sec.getDropCount();
        boolean dropped = dc != lastDrop;
        lastDrop = dc;
        return dropped;
    }

    /** A drop: petals come off, and with a high Shed some leaves */
    private void shedNow(Stroke s, long now) {
        if (shed <= 0) {
            return;
        }
        for (Node n : s.nodes) {
            if (n.born < 0 || s.bits.size() >= MAX_BITS) {
                continue;
            }
            double[] p = s.at(n.s);
            if (n.kind == FLOWER) {
                int k = VineMath.shedCount(n.left, shed);
                double[] c = flowerCentre(s, n, p);
                for (int i = 0; i < k && s.bits.size() < MAX_BITS; i++) {
                    double a = n.rot + (n.left - 1 - i) * 2 * Math.PI / n.petals;
                    VineMath.Bit b = new VineMath.Bit(c[0] + Math.cos(a) * s.sz * 0.6, c[1] + Math.sin(a) * s.sz * 0.6, a, s.random.nextLong());
                    b.size = s.sz * 0.9;
                    s.bits.add(b);
                }
                n.left -= k;
                n.lastPetal = now + 1500;
            }
            if (!n.leafGone && VineMath.leafFalls(s.random.nextDouble(), shed)) {
                double a = VineMath.leafAngle(p[2], n.side, 0, 0);
                VineMath.Bit b = new VineMath.Bit(p[0] + Math.cos(a) * s.sz * 0.8, p[1] + Math.sin(a) * s.sz * 0.8, a, s.random.nextLong());
                b.leaf = true;
                b.size = s.sz * 1.5 * n.jitter;
                s.bits.add(b);
                n.leafGone = true;
                n.regrowAt = now + 3000 + s.random.nextInt(3000);
            }
        }
    }

    private double[] flowerCentre(Stroke s, Node n, double[] p) {
        double a = p[2] - n.side * 0.7;
        return new double[]{p[0] + Math.cos(a) * s.sz * 0.7, p[1] + Math.sin(a) * s.sz * 0.7};
    }

    private static double ease(double t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    /** Lay out the whole vine for now */
    private void update(Stroke s, long now, double dt) {
        double total = s.length();
        if (grow >= 100) {
            s.grown = total;
        } else {
            s.grown = Math.min(total, s.grown + dt * VineMath.growSpeed(grow, audio.getLevel()));
        }
        if (s.count < 2 && s.grown <= 0) {
            s.grown = 0;
        }
        double w = Math.max(1.2, s.sz * 0.42) * (0.85 + 0.15 * vigor);
        double wiltAmt = wilt / 100.0;
        double droop = (1 - vigor) * wiltAmt;

        // the stem: a tapered ribbon up to the growing tip
        GeneralPath stem = new GeneralPath(GeneralPath.WIND_NON_ZERO, s.count * 2 + 4);
        if (s.count >= 2 && s.grown > 0.5) {
            int last = s.seg(s.grown);
            double[] tip = s.at(s.grown);
            int n = last + 2;
            double[] lx = new double[n], ly = new double[n], rx = new double[n], ry = new double[n];
            for (int i = 0; i < n; i++) {
                double x, y, a, sa;
                if (i <= last) {
                    x = s.xs[i];
                    y = s.ys[i];
                    int j = Math.min(i + 1, s.count - 1), k = Math.max(0, i - 1);
                    a = Math.atan2(s.ys[j] - s.ys[k], s.xs[j] - s.xs[k]);
                    sa = s.arc[i];
                } else {
                    x = tip[0];
                    y = tip[1];
                    a = tip[2];
                    sa = s.grown;
                }
                double hw = VineMath.width(sa, s.grown, w) / 2;
                lx[i] = x - Math.sin(a) * hw;
                ly[i] = y + Math.cos(a) * hw;
                rx[i] = x + Math.sin(a) * hw;
                ry[i] = y - Math.cos(a) * hw;
            }
            stem.moveTo((float) lx[0], (float) ly[0]);
            for (int i = 1; i < n; i++) {
                stem.lineTo((float) lx[i], (float) ly[i]);
            }
            for (int i = n - 1; i >= 0; i--) {
                stem.lineTo((float) rx[i], (float) ry[i]);
            }
            stem.closePath();
        }

        GeneralPath leafP = new GeneralPath(), curlP = new GeneralPath(), flowerP = new GeneralPath(), heartP = new GeneralPath();
        for (Node n : s.nodes) {
            if (n.s > s.grown) {
                break;
            }
            if (n.born < 0) {
                n.born = now;
            }
            if (n.leafGone && now >= n.regrowAt && vigor > 0.5) {
                n.leafGone = false;
                n.born = now;   // unfurls again
            }
            double g = ease((now - n.born) / (double) UNFURL_MS);
            double[] p = s.at(n.s);
            double sway = 0.10 * Math.sin(swayT * 2.2 + n.phase) * (0.4 + 0.6 * vigor) + 0.18 * kickEnv * n.side * vigor;
            if (!n.leafGone) {
                double len = s.sz * 2.1 * n.jitter * g * (0.8 + 0.2 * vigor);
                double a = VineMath.leafAngle(p[2], n.side, droop, sway);
                leafP.append(VineMath.leaf(p[0], p[1], a, len, len * 0.34), false);
            }
            if (n.tendril) {
                curlP.append(VineMath.tendril(p[0], p[1], p[2] - n.side * 1.2 + sway * 0.5, -n.side, s.sz * 2.6, g * (0.7 + 0.3 * vigor)), false);
            }
            if (n.kind == FLOWER) {
                // petals grow back one by one while the vine is lively
                if (n.left < n.petals && vigor > 0.6 && now - n.lastPetal > 1200) {
                    n.left++;
                    n.lastPetal = now;
                }
                double fg = ease((now - n.born - UNFURL_MS * 0.5) / (double) UNFURL_MS);
                if (fg > 0) {
                    double[] c = flowerCentre(s, n, p);
                    double open = bloom * (0.35 + 0.65 * (1 - droop));
                    double r = s.sz * 1.4 * n.jitter * fg;
                    double rot = n.rot + 0.15 * Math.sin(swayT + n.phase);
                    flowerP.append(VineMath.flower(c[0], c[1], r, n.petals, open, rot, n.left), false);
                    double hr = r * (0.16 + 0.08 * open) * (1 + 0.4 * kickEnv * vigor);
                    heartP.append(new Ellipse2D.Double(c[0] - hr, c[1] - hr, 2 * hr, 2 * hr), false);
                }
            }
        }

        // falling petals and leaves
        GeneralPath fallP = new GeneralPath(), fallL = new GeneralPath();
        for (Iterator<VineMath.Bit> it = s.bits.iterator(); it.hasNext();) {
            VineMath.Bit b = it.next();
            if (dt > 0) {
                b.step(dt);
            }
            if (!b.alive()) {
                it.remove();
                continue;
            }
            double k = Math.min(1, b.life * 1.6);   // shrinks away at the end
            if (b.leaf) {
                fallL.append(VineMath.leaf(b.x, b.y, b.rot, b.size * k, b.size * k * 0.34), false);
            } else {
                fallP.append(VineMath.petal(b.x, b.y, b.rot, b.size * k, b.size * k * 0.35), false);
            }
        }

        Color stemC = VineMath.tint(s.stemC, vigor, wiltAmt), leafC = VineMath.tint(s.leafC, vigor, wiltAmt);
        Color flowerC = VineMath.tint(s.flowerC, vigor, wiltAmt * 0.6), heartC = VineMath.tint(s.heartC, vigor, wiltAmt * 0.6);
        GeneralPath[] paths = {stem, curlP, leafP, fallL, flowerP, fallP, heartP};
        Color[] cs = {stemC, stemC, leafC, leafC, flowerC, flowerC, heartC};
        for (int i = 0; i < 7; i++) {
            if (s.shapes[i] == null) {
                boolean line = i == 1;
                s.shapes[i] = new AlcShape(paths[i], cs[i], 255, line ? STYLE_STROKE : STYLE_FILL, line ? (float) Math.max(1, s.sz / 9) : 1);
                canvas.createShapes.add(s.shapes[i]);
            } else {
                s.shapes[i].setPath(paths[i]);
                s.shapes[i].setColor(cs[i]);
            }
        }
    }
}
