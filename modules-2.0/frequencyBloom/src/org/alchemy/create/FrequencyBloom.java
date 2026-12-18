/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Frequency Bloom brush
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
 * Frequency Bloom: the stroke plants flowers along its path. Each flower has up to three
 * rings of petals, and each ring listens to a band: the outer ring to the bass and kicks,
 * the middle to the mids and snares, the inner to the highs and hats. In the quiet they
 * close to buds; on a drop they throw wide open, a kick rippling down the stroke from
 * flower to flower. Petals can have gold edges (kintsugi), and the Spiral slider moves
 * them onto the golden-angle spiral of a sunflower, the inner rings turning faster.
 * <p>
 * All the flowers of a stroke share one filled path and one gold rim per ring (a ring
 * has one colour), and one path for the hearts: 7 shapes a stroke at most, made once and
 * rebuilt in place every frame.
 */
public class FrequencyBloom extends AlcModule implements AlcConstants {

    static final String TWO = "Your two colours", SPECTRUM = "Spectrum";

    // ---- Settings
    private int size = 46;       // px, new strokes
    private int spacing = 60;    // px between flowers, new strokes
    private int petals = 7;      // per ring, new strokes
    private int rings = 3;       // new strokes
    private int open = 25;
    private int react = 70;
    private int spin = 20;
    private int spiral = 0;
    private int gold = 70;
    private String colours = TWO;

    private static final int MAX_BLOOMS = 80;      // per stroke
    private static final long GROW_MS = 450;       // a new flower opening up
    private static final long RIPPLE_MS = 30;      // a hit reaching the next flower down the stroke
    private static final int PARKED = 32;          // undone strokes kept, so a redo brings them back moving
    private static final float QUIET = 0.06f;      // how fast things move in silence
    private static final Color GOLD = new Color(236, 194, 86);
    private static final int FILL_ALPHA = 255;
    private static final double[] TAU = {260, 200, 120};   // hit decay per band, ms
    // a crowded canvas: gold rims double the drawing, so past these many moving petals only
    // the outer ring keeps its rim, and past twice as many only the gold hearts are left
    private static final int RIM_BUDGET = 1200;

    /** One flower */
    private static final class Bloom {

        double cx, cy, size, rot0, dir, phase;
        long born;
        int index;
    }

    /** One stroke's flowers */
    private final class Stroke {

        final List<Bloom> blooms = new ArrayList<Bloom>();
        final int perRing = petals, ringCount = rings;
        final double bloomSize = size, gap = spacing;
        final Random random;
        final Color[] pal;
        final double shift;
        final AlcShape[] fill = new AlcShape[rings], edge = new AlcShape[rings];
        AlcShape heart;
        float lastX, lastY;
        double travelled;

        Stroke(long seed) {
            random = new Random(seed);
            pal = palette();
            shift = random.nextDouble();
        }
    }

    private Stroke drawing;
    private final List<Stroke> live = new ArrayList<Stroke>();
    private final List<Stroke> parked = new ArrayList<Stroke>();
    private double spinPos, swayT;
    private int rimRings = 3;
    private long lastFrame;
    private final float[] env = new float[3];          // bass, mid, high levels
    private final long[] hitAt = {-1, -1, -1};         // kick, snare, hat
    private float kickEnv, quiet = 1f;
    private int lastKick, lastSnare, lastHat;
    private long loudAt;
    private AlcToolBarSubSection subToolBarSection;
    private AlcSubComboBox colourBox;
    private boolean fillingList;

    public FrequencyBloom() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        lastKick = audio.getKickCount();
        lastSnare = audio.getSnareCount();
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
        park(live);   // an undone Clear brings them back
        live.clear();
    }

    private void park(List<Stroke> ss) {
        for (Stroke s : ss) {
            if (!s.blooms.isEmpty() && s != drawing) {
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
        colourBox.setToolTipText("Where the colours come from (new strokes): your two colours (outer ring to inner), a spectrum, or a palette from the Colour Palette window");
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
        final AlcSubSlider si = slider("Size", 10, 160, size, "How big the flowers are (new strokes; pen pressure too)");
        final AlcSubSlider sp = slider("Spacing", 10, 240, spacing, "How far apart the flowers are along the stroke (new strokes)");
        final AlcSubSlider pe = slider("Petals", 3, 16, petals, "Petals in each ring (new strokes)");
        final AlcSubSlider ri = slider("Rings", 1, 3, rings, "Rings of petals (new strokes). Outside: bass and kicks. Middle: mids and snares. Inside: highs and hats");
        final AlcSubSlider op = slider("Open", 0, 100, open, "How open the flowers stay in the quiet. 0: tight buds");
        final AlcSubSlider re = slider("React", 0, 100, react, "How far the music throws the petals open");
        final AlcSubSlider sn = slider("Spin", 0, 100, spin, "How fast the flowers turn (kicks push them on)");
        final AlcSubSlider sl = slider("Spiral", 0, 100, spiral, "0: rings of petals. 100: the golden spiral of a sunflower, the inner rings turning faster, like a vortex");
        final AlcSubSlider go = slider("Gold", 0, 100, gold, "Gold edges on the petals and a gold heart, like kintsugi. 0: none");
        ChangeListener l = new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                size = si.getValue();
                spacing = sp.getValue();
                petals = pe.getValue();
                rings = ri.getValue();
                open = op.getValue();
                react = re.getValue();
                spin = sn.getValue();
                spiral = sl.getValue();
                gold = go.getValue();
            }
        };
        for (AlcSubSlider x : new AlcSubSlider[]{si, sp, pe, ri, op, re, sn, sl, go}) {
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
            return BloomMath.spectrum();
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
        Stroke s = new Stroke(System.nanoTime());
        drawing = s;
        live.add(s);
        s.lastX = e.getX();
        s.lastY = e.getY();
        plant(s, e.getX(), e.getY());
        long now = System.currentTimeMillis();
        update(s, now);
        canvas.redraw();
    }

    private float pressure() {
        float p = canvas.getPenPressure();
        return p <= 0 ? 1f : Math.max(0.2f, Math.min(1f, p));
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        Stroke s = drawing;
        if (s == null) {
            return;
        }
        float dx = e.getX() - s.lastX, dy = e.getY() - s.lastY;
        double d = Math.hypot(dx, dy);
        if (d < 1) {
            return;
        }
        // a flower every 'gap' px along the path
        double need = s.gap - s.travelled;
        double at = need;
        while (at <= d && s.blooms.size() < MAX_BLOOMS) {
            double f = at / d;
            plant(s, (float) (s.lastX + dx * f), (float) (s.lastY + dy * f));
            at += s.gap;
        }
        s.travelled = (s.travelled + d) % s.gap;
        s.lastX = e.getX();
        s.lastY = e.getY();
        update(s, System.currentTimeMillis());
        canvas.redraw();
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        Stroke s = drawing;
        if (s == null) {
            return;
        }
        drawing = null;
        if (s.blooms.isEmpty()) {
            live.remove(s);
        }
        canvas.commitShapes();
        canvas.redraw();
    }

    private void plant(Stroke s, float x, float y) {
        if (s.blooms.size() >= MAX_BLOOMS) {
            return;
        }
        Bloom b = new Bloom();
        b.cx = x;
        b.cy = y;
        b.size = s.bloomSize * pressure() * (0.85 + 0.3 * s.random.nextDouble());
        b.rot0 = s.random.nextDouble() * 2 * Math.PI;
        b.dir = s.random.nextBoolean() ? 1 : -1;
        b.phase = s.random.nextDouble() * 2 * Math.PI;
        b.born = System.currentTimeMillis();
        b.index = s.blooms.size();
        s.blooms.add(b);
    }

    // ---------------------------------------------------------------- motion

    private void animate() {
        long now = System.currentTimeMillis();
        double dt = Math.min(0.1, (now - lastFrame) / 1000.0);
        lastFrame = now;
        listen(now, (float) dt);
        swayT += dt * quiet;
        spinPos += dt * (spin / 100.0) * (0.8 + 2.5 * kickEnv) * quiet;
        if (live.isEmpty() && parked.isEmpty()) {
            return;
        }
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        // redone (or an undone Clear): back on the canvas, so back to moving
        for (Iterator<Stroke> pi = parked.iterator(); pi.hasNext();) {
            Stroke s = pi.next();
            if (on.containsKey(s.fill[0])) {
                pi.remove();
                live.add(s);
            }
        }
        int petalsLive = 0;
        for (Stroke s : live) {
            petalsLive += s.blooms.size() * s.perRing * s.ringCount;
        }
        rimRings = BloomMath.rimRings(petalsLive, RIM_BUDGET);
        boolean any = false;
        for (Iterator<Stroke> it = live.iterator(); it.hasNext();) {
            Stroke s = it.next();
            if (s == drawing) {
                update(s, now);
                any = true;
                continue;
            }
            if (s.blooms.isEmpty() || !on.containsKey(s.fill[0])) {
                it.remove();   // undone or cleared
                if (!s.blooms.isEmpty()) {
                    park(java.util.Collections.singletonList(s));
                }
                continue;
            }
            update(s, now);
            any = true;
        }
        if (any) {
            canvas.requestRedraw();
        }
    }

    /** The music: band levels, kick/snare/hat times and silence */
    private void listen(long now, float dt) {
        float fall = (float) Math.exp(-dt * 4);
        float mid = (audio.getBand(2) + audio.getBand(3) + audio.getBand(4)) / 3f;
        env[BloomMath.BASS] = Math.max(audio.getBass(), env[BloomMath.BASS] * fall);
        env[BloomMath.MID] = Math.max(mid, env[BloomMath.MID] * fall);
        env[BloomMath.HIGH] = Math.max(audio.getHigh(), env[BloomMath.HIGH] * fall);
        int kc = audio.getKickCount(), sc = audio.getSnareCount(), hc = audio.getHatCount();
        if (kc != lastKick) {
            hitAt[BloomMath.BASS] = now;
            kickEnv = 1f;
        } else {
            kickEnv *= (float) Math.exp(-dt * 5);
        }
        if (sc != lastSnare) {
            hitAt[BloomMath.MID] = now;
        }
        if (hc != lastHat) {
            hitAt[BloomMath.HIGH] = now;
        }
        lastKick = kc;
        lastSnare = sc;
        lastHat = hc;
        if (audio.getLevel() >= 0.01f) {
            loudAt = now;
        }
        float want = now - loudAt > 1000 ? QUIET : 1f;
        quiet += (want - quiet) * Math.min(1f, dt / 1.5f * 3f);
    }

    /** Lay out every flower of the stroke for now */
    private void update(Stroke s, long now) {
        double rest = open / 100.0, rc = react / 100.0, sl = spiral / 100.0;
        int goldA = gold > 0 ? 255 : 0;
        int n = s.blooms.size();
        GeneralPath[] fills = new GeneralPath[s.ringCount], edges = new GeneralPath[s.ringCount];
        for (int r = 0; r < s.ringCount; r++) {
            fills[r] = new GeneralPath(GeneralPath.WIND_NON_ZERO, n * s.perRing * 4 + 1);
            edges[r] = new GeneralPath(GeneralPath.WIND_NON_ZERO, goldA > 0 && r < rimRings ? n * s.perRing * 4 + 1 : 1);
        }
        // the gold edge: a slightly bigger petal filled underneath (stroking the curves costs
        // three times as much as filling them)
        double rim = Math.max(1, s.bloomSize / 40.0);
        GeneralPath hearts = new GeneralPath(GeneralPath.WIND_NON_ZERO, n * 6 + 1);
        for (Bloom b : s.blooms) {
            double g = BloomMath.grow((now - b.born) / (double) GROW_MS);
            long delay = Math.min(1500, b.index * RIPPLE_MS);
            for (int r = 0; r < s.ringCount; r++) {
                int band = BloomMath.band(r, s.ringCount);
                double hit = BloomMath.hitEnv(now, hitAt[band], delay, TAU[band]);
                double o = BloomMath.openness(rest, env[band], hit, rc);
                o = Math.max(0, Math.min(1, o + 0.03 * Math.sin(swayT * 2 + b.phase + r)));
                double len = BloomMath.petalLength(b.size, r, o) * g;
                double half = BloomMath.halfWidth(len, s.perRing, o);
                double inner = b.size * 0.05 * g;
                // the inner rings turn faster as the spiral winds up
                double turn = b.rot0 + b.dir * spinPos * (1 + 0.9 * sl * r);
                for (int i = 0; i < s.perRing; i++) {
                    int k = r * s.perRing + i;
                    double a = turn + BloomMath.layoutAngle(k, s.perRing, r, sl);
                    BloomMath.append(fills[r], BloomMath.petal(b.cx, b.cy, a, inner, len, half));
                    if (goldA > 0 && r < rimRings) {
                        BloomMath.append(edges[r], BloomMath.petal(b.cx, b.cy, a, inner, len + 1.6 * rim * g, half + rim * g));
                    }
                }
            }
            // the heart: beats with the hats
            double hat = BloomMath.hitEnv(now, hitAt[BloomMath.HIGH], delay, TAU[BloomMath.HIGH]);
            double hr = b.size * 0.07 * g * (1 + 0.5 * hat * rc);
            hearts.append(new Ellipse2D.Double(b.cx - hr, b.cy - hr, 2 * hr, 2 * hr), false);
        }
        for (int r = 0; r < s.ringCount; r++) {
            Color c = BloomMath.ringColour(s.pal, r, s.ringCount, s.shift);
            if (s.fill[r] == null) {
                s.edge[r] = new AlcShape(edges[r], GOLD, goldA, STYLE_FILL, 1);
                canvas.createShapes.add(s.edge[r]);
                s.fill[r] = new AlcShape(fills[r], c, FILL_ALPHA, STYLE_FILL, 1);
                canvas.createShapes.add(s.fill[r]);
            } else {
                s.fill[r].setPath(fills[r]);
                s.fill[r].setColor(c);
                s.edge[r].setPath(edges[r]);
                s.edge[r].setAlpha(goldA);
            }
        }
        Color hc = gold > 0 ? GOLD : BloomMath.ringColour(s.pal, s.ringCount - 1, s.ringCount, s.shift + 0.5);
        int ha = gold > 0 ? Math.max(goldA, 120) : 255;
        if (s.heart == null) {
            s.heart = new AlcShape(hearts, hc, ha, STYLE_FILL, 1);
            canvas.createShapes.add(s.heart);
        } else {
            s.heart.setPath(hearts);
            s.heart.setColor(hc);
            s.heart.setAlpha(ha);
        }
    }
}
