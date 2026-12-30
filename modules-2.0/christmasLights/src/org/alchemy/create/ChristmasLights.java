/*
 * Christmas Lights - a module for Kinseam (http://al.chemy.org)
 *
 * Draw and a string of Christmas lights follows your stroke: a dark green wire
 * with bulbs hanging from it, each with a glow. The lights blink to the music,
 * stepping on every beat (and keeping a steady 120 BPM of their own when the
 * music stops).
 *
 *   Colors  - Classic (red, green, orange, blue, yellow), Warm White,
 *             Cool White, White & Gold
 *   Pattern - Steady, Alternate, Chase, Sequence (one colour at a time),
 *             Random, Strobe (flash on the beat), Pulse (breathe with the music)
 *   Speed   - steps per beat for Chase / Alternate / Sequence / Random
 *   Pressure - press harder for bigger bulbs (pen tablets)
 *   Aim     - Hang (bulbs hang down), Pen (bulbs point the way the pen points),
 *             Lean (bulbs point the way the pen leans)
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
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
import javax.swing.Timer;
import org.alchemy.core.*;

public class ChristmasLights extends AlcModule implements AlcConstants {

    // ---- Colour sets
    private static final String[] SET_NAMES = {"Classic", "Warm White", "Cool White", "White & Gold"};
    private static final Color[][] SETS = {
        {new Color(0xFF2A2A), new Color(0x1FD15A), new Color(0xFF8A1F), new Color(0x2F6BFF), new Color(0xFFD83A)},
        {new Color(0xFFE2A8)},
        {new Color(0xEAF2FF)},
        {new Color(0xFFF4E2), new Color(0xFFC23D)}
    };
    // ---- Patterns
    private static final String[] PATTERNS = {"Steady", "Alternate", "Chase", "Sequence", "Random", "Strobe", "Pulse"};
    private static final int STEADY = 0, ALTERNATE = 1, CHASE = 2, SEQUENCE = 3, RANDOM = 4, STROBE = 5, PULSE = 6;

    // ---- Settings
    private int colorSet = 0;
    private int pattern = CHASE;
    private int spacing = 34;     // px between bulbs
    private int size = 9;         // bulb size
    private int glow = 60;        // halo strength
    private int speed = 2;        // steps per beat
    private boolean pressure = true;
    private int aim = 1;          // 0 hang, 1 pen direction, 2 pen lean
    private static final String[] AIMS = {"Hang", "Pen", "Lean"};
    private static final int MAXC = 5;

    private static final class Bulb {

        float x, y, ux, uy;      // position on the wire, hanging direction
        float sz;                // this bulb's size
        int color;
        boolean on;
    }

    private static final class Strand {

        final List<float[]> pts = new ArrayList<float[]>();
        final List<Bulb> bulbs = new ArrayList<Bulb>();
        int set, pattern;
        float dist = 0;          // wire length so far
        float nextBulb;
        AlcShape wire, sockets;
        final AlcShape[] off = new AlcShape[MAXC], on = new AlcShape[MAXC], halo = new AlcShape[MAXC], haloIn = new AlcShape[MAXC];
        long lastStep = Long.MIN_VALUE;
        float lastLevel = -1;
        long seed;
    }
    private final List<Strand> live = new ArrayList<Strand>();
    /** undone or cleared strokes: an Undo or a Redo brings every one back moving */
    private final AlcUndone<Strand> undone = new AlcUndone<Strand>() {

        @Override
        protected AlcShape anchor(Strand s) {
            return s.wire;
        }
    };
    private Strand drawing;
    private final Random rnd = new Random();
    private Timer timer;
    private long lastFrame;
    private int lastBeat, lastKick;
    private long beatAt = AlcTime.ms(), lastRealBeat = 0;
    private float beatMs = 500, strobeEnv = 0;
    private AlcToolBarSubSection subToolBarSection;

    public ChristmasLights() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        lastBeat = audio.getBeatCount();
        lastKick = audio.getKickCount();
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                live.clear();
                undone.clear();   // keep the lights as they are lit now
            }
        });
        timer = new AlcClockTimer(16, new ActionListener() {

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
        undone.cleared(live);
    }

    private void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);
        final AlcSubComboBox colors = new AlcSubComboBox("Colours");
        for (String n : SET_NAMES) {
            colors.addItem(n);
        }
        colors.setToolTipText("Bulb colours for the next string you draw");
        colors.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                colorSet = Math.max(0, colors.getSelectedIndex());
            }
        });
        subToolBarSection.add(colors);
        final AlcSubComboBox pat = new AlcSubComboBox("Pattern");
        for (String n : PATTERNS) {
            pat.addItem(n);
        }
        pat.setSelectedIndex(pattern);
        pat.setToolTipText("How the lights blink. Changes every string that is still blinking.");
        pat.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                pattern = Math.max(0, pat.getSelectedIndex());
                for (Strand s : live) {
                    s.pattern = pattern;
                    s.lastStep = Long.MIN_VALUE;
                }
            }
        });
        subToolBarSection.add(pat);
        subToolBarSection.add(AlcSubControls.toggle("Pressure", "Press harder for bigger bulbs (pen tablets)", pressure, new AlcSubControls.Setter() {

            public void set(int v) {
                pressure = v == 1;
            }
        }));
        final AlcSubComboBox aimBox = new AlcSubComboBox("Aim");
        for (String n : AIMS) {
            aimBox.addItem(n);
        }
        aimBox.setSelectedIndex(aim);
        aimBox.setToolTipText("Hang: bulbs hang down. Pen: each bulb points the way the pen points as you draw it. Lean: the way the pen leans.");
        aimBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                aim = Math.max(0, aimBox.getSelectedIndex());
            }
        });
        subToolBarSection.add(aimBox);
        subToolBarSection.add(AlcSubControls.slider("Speed", "Steps per beat (Chase, Alternate, Sequence, Random)", 1, 8, speed, new AlcSubControls.Setter() {

            public void set(int v) {
                speed = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Spacing", "Distance between bulbs, px", 10, 120, spacing, new AlcSubControls.Setter() {

            public void set(int v) {
                spacing = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Size", "Bulb size, px", 3, 30, size, new AlcSubControls.Setter() {

            public void set(int v) {
                size = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Glow", "How much light spills around each bulb", 0, 100, glow, new AlcSubControls.Setter() {

            public void set(int v) {
                glow = v;
            }
        }));
    }

    // ------------------------------------------------------------ drawing

    @Override
    public void mousePressed(MouseEvent e) {
        Strand s = new Strand();
        s.set = colorSet;
        s.pattern = pattern;
        s.seed = rnd.nextLong();
        s.nextBulb = spacing * 0.5f;
        int a = canvas.getAlpha();
        s.wire = new AlcShape(new GeneralPath(), new Color(0x1E4A2A), a, STYLE_STROKE, 2f);
        canvas.createShapes.add(s.wire);
        Color[] cols = SETS[s.set];
        // glows first (behind), then unlit bulbs, then lit bulbs, sockets on top
        for (int c = 0; c < cols.length; c++) {
            s.halo[c] = new AlcShape(new GeneralPath(), cols[c], 0, STYLE_FILL, 1);
            canvas.createShapes.add(s.halo[c]);
        }
        for (int c = 0; c < cols.length; c++) {
            s.haloIn[c] = new AlcShape(new GeneralPath(), cols[c], 0, STYLE_FILL, 1);
            canvas.createShapes.add(s.haloIn[c]);
        }
        for (int c = 0; c < cols.length; c++) {
            Color d = new Color(cols[c].getRed() / 4 + 10, cols[c].getGreen() / 4 + 10, cols[c].getBlue() / 4 + 10);
            s.off[c] = new AlcShape(new GeneralPath(), d, a, STYLE_FILL, 1);
            canvas.createShapes.add(s.off[c]);
        }
        for (int c = 0; c < cols.length; c++) {
            s.on[c] = new AlcShape(new GeneralPath(), cols[c], a, STYLE_FILL, 1);
            canvas.createShapes.add(s.on[c]);
        }
        s.sockets = new AlcShape(new GeneralPath(), new Color(0x163A20), a, STYLE_FILL, 1);
        canvas.createShapes.add(s.sockets);
        s.pts.add(new float[]{e.getX(), e.getY()});
        drawing = s;
        rebuildWire(s);
        canvas.redraw();
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        if (drawing == null) {
            return;
        }
        Strand s = drawing;
        float[] last = s.pts.get(s.pts.size() - 1);
        float x = e.getX(), y = e.getY();
        float dx = x - last[0], dy = y - last[1], d = (float) Math.hypot(dx, dy);
        if (d < 2) {
            return;
        }
        // bulbs every Spacing px along the wire
        float start = s.dist;
        while (s.nextBulb <= start + d) {
            float t = (s.nextBulb - start) / d;
            addBulb(s, last[0] + dx * t, last[1] + dy * t, dx / d, dy / d);
            s.nextBulb += spacing;
        }
        s.dist += d;
        s.pts.add(new float[]{x, y});
        rebuildWire(s);
        light(s, true);
        canvas.redraw();
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        if (drawing == null) {
            return;
        }
        live.add(drawing);
        drawing = null;
        canvas.commitShapes();
        canvas.redraw();
    }

    private void addBulb(Strand s, float x, float y, float tx, float ty) {
        Bulb b = new Bulb();
        b.x = x;
        b.y = y;
        // bulbs hang: the side of the wire that faces down, tipped a little either way
        float nx = -ty, ny = tx;
        if (ny < 0) {
            nx = -nx;
            ny = -ny;
        }
        float hx = nx * 0.6f, hy = ny * 0.6f + 0.4f;
        float tilt = (s.bulbs.size() % 2 == 0 ? 1 : -1) * 0.18f;
        float cx = hx * (float) Math.cos(tilt) - hy * (float) Math.sin(tilt);
        float cy = hx * (float) Math.sin(tilt) + hy * (float) Math.cos(tilt);
        float l = (float) Math.hypot(cx, cy);
        b.ux = cx / l;
        b.uy = cy / l;
        b.sz = size;
        boolean pen = canvas.getPenType() == PEN_STYLUS && canvas.getPenPressure() > 0.0001f;
        if (pen && pressure) {
            b.sz = size * (0.35f + 1.3f * Math.min(1f, canvas.getPenPressure()));
        }
        if (pen && aim > 0) {
            // the pen's tilt says which way it is held; a pen held upright keeps the bulb hanging
            java.awt.geom.Point2D.Float t = canvas.getPenTilt();
            float px = (float) Math.sin(t.x), py = (float) Math.sin(t.y), m = (float) Math.hypot(px, py);
            if (m > 0.12f) {
                float dirx = px / m, diry = py / m;
                if (aim == 1) {
                    dirx = -dirx;   // where the pen points: from its top toward the tip
                    diry = -diry;
                }
                b.ux = dirx;
                b.uy = diry;
            }
        }
        b.color = s.bulbs.size() % SETS[s.set].length;
        b.on = true;
        s.bulbs.add(b);
    }

    private void rebuildWire(Strand s) {
        GeneralPath w = new GeneralPath();
        float[] p0 = s.pts.get(0);
        w.moveTo(p0[0], p0[1]);
        for (int i = 1; i + 1 < s.pts.size(); i++) {
            float[] a = s.pts.get(i), b = s.pts.get(i + 1);
            w.quadTo(a[0], a[1], (a[0] + b[0]) / 2, (a[1] + b[1]) / 2);
        }
        float[] pl = s.pts.get(s.pts.size() - 1);
        w.lineTo(pl[0], pl[1]);
        s.wire.setPath(w);
        GeneralPath k = new GeneralPath(GeneralPath.WIND_NON_ZERO);
        for (Bulb b : s.bulbs) {
            float sz = b.sz;
            // a small socket sitting on the wire
            float px = -b.uy, py = b.ux;
            float w2 = sz * 0.32f, l = sz * 0.55f;
            k.moveTo(b.x + px * w2, b.y + py * w2);
            k.lineTo(b.x + px * w2 + b.ux * l, b.y + py * w2 + b.uy * l);
            k.lineTo(b.x - px * w2 + b.ux * l, b.y - py * w2 + b.uy * l);
            k.lineTo(b.x - px * w2, b.y - py * w2);
            k.closePath();
        }
        s.sockets.setPath(k);
    }

    // ------------------------------------------------------------ blinking

    private void animate() {
        long now = AlcTime.ms();
        float dt = Math.min(0.05f, (now - lastFrame) / 1000f);
        lastFrame = now;
        // the beat: real beats when the music plays, our own 120 BPM when it doesn't
        int b = audio.getBeatCount(), k = audio.getKickCount();
        boolean beat = false;
        if (b != lastBeat || k != lastKick) {
            if (lastRealBeat > 0) {
                float gap = now - lastRealBeat;
                if (gap > 180 && gap < 1500) {
                    beatMs = beatMs * 0.7f + gap * 0.3f;
                }
            }
            lastRealBeat = now;
            beat = true;
        }
        lastBeat = b;
        lastKick = k;
        if (!beat && now - lastRealBeat > 2000 && now - beatAt >= 500) {
            beat = true;
            beatMs = 500;
        }
        if (beat) {
            beatAt = now;
            strobeEnv = 1;
        }
        strobeEnv *= (float) Math.exp(-dt * 9);
        float phase = Math.min(0.999f, (now - beatAt) / Math.max(120f, beatMs));
        final long step = (long) Math.floor((stepBase(now) + phase) * speed);
        if (undone.none(live) && drawing == null) {
            return;
        }
        IdentityHashMap<AlcShape, Boolean> onCanvas = AlcStrokeRecorder.onCanvas();
        boolean changed = false;
        final float level = audio.getLevel();
        final List<Strand> todo = new ArrayList<Strand>();
        Iterator<Strand> it = live.iterator();
        while (it.hasNext()) {
            Strand s = it.next();
            if (!onCanvas.containsKey(s.wire)) {
                undone.keep(s);
                it.remove();
                continue;
            }
            todo.add(s);
        }
        // Kinseam: every stroke stays alive, however many there are, so they are worked out side by side on all cores
        final boolean[] moved = new boolean[todo.size()];
        AlcParallel.forEach(todo.size(), new java.util.function.IntConsumer() {

            public void accept(int i) {
                moved[i] = update(todo.get(i), step, level);
            }
        });
        for (boolean m : moved) {
            changed |= m;
        }
        if (drawing != null) {
            changed |= update(drawing, step, level);
        }
        if (changed) {
            canvas.requestRedraw();
        }
    }

    private long beatsSeen = 0;
    private long lastBeatAtForCount = 0;

    /** Whole beats since start (so sub-steps are continuous) */
    private long stepBase(long now) {
        if (beatAt != lastBeatAtForCount) {
            lastBeatAtForCount = beatAt;
            beatsSeen++;
        }
        return beatsSeen;
    }

    /** Work out which bulbs are lit for this step; true if anything changed */
    private boolean update(Strand s, long step, float level) {
        int n = s.bulbs.size();
        if (n == 0) {
            return false;
        }
        boolean continuous = s.pattern == STROBE || s.pattern == PULSE || s.pattern == STEADY;
        if (!continuous && step == s.lastStep) {
            return false;
        }
        boolean stepChanged = step != s.lastStep;
        s.lastStep = step;
        int ncol = SETS[s.set].length;
        Random r = new Random(s.seed ^ (step * 0x9E3779B97F4A7C15L));
        for (int i = 0; i < n; i++) {
            Bulb b = s.bulbs.get(i);
            switch (s.pattern) {
                case ALTERNATE:
                    b.on = ((i + step) & 1) == 0;
                    break;
                case CHASE:
                    b.on = Math.floorMod(i - step, 4) < 2;   // two on, two off, marching along
                    break;
                case SEQUENCE:
                    b.on = ncol > 1 ? Math.floorMod(step, ncol) == b.color : Math.floorMod(i / 4 - step, 3) == 0;
                    break;
                case RANDOM:
                    b.on = r.nextFloat() < 0.5f;
                    break;
                case STEADY:
                    if (stepChanged) {
                        b.on = r.nextFloat() > 0.06f;   // a gentle twinkle
                    }
                    break;
                default:
                    b.on = true;
            }
        }
        // brightness of the whole string
        float bright;
        if (s.pattern == STROBE) {
            bright = 0.08f + 0.92f * strobeEnv;
        } else if (s.pattern == PULSE) {
            bright = 0.25f + 0.75f * Math.min(1, level * 1.4f + strobeEnv * 0.5f);
        } else {
            bright = 0.85f + 0.15f * Math.min(1, level * 2);
        }
        if (!stepChanged && Math.abs(bright - s.lastLevel) < 0.02f) {
            return false;
        }
        s.lastLevel = bright;
        if (stepChanged) {
            // only a new step moves which bulbs are lit; a brightness change is just alpha
            light(s, false);
        }
        int a = canvas.getAlpha();
        for (int c = 0; c < ncol; c++) {
            s.on[c].setAlpha(Math.round(a * Math.max(0.15f, bright)));
            s.halo[c].setAlpha(Math.round(a * (glow / 100f) * 0.14f * bright));
            s.haloIn[c].setAlpha(Math.round(a * (glow / 100f) * 0.3f * bright));
        }
        return true;
    }

    /** Rebuild the bulb shapes: lit ones in the bright colour with a halo, the rest dim */
    private void light(Strand s, boolean allOn) {
        int ncol = SETS[s.set].length;
        GeneralPath[] onP = new GeneralPath[ncol], offP = new GeneralPath[ncol], haloP = new GeneralPath[ncol], inP = new GeneralPath[ncol];
        // halos are stamped from ready-made sprites (AlcDotSprites) instead of filled every frame
        int nb = s.bulbs.size();
        float[][] hx = new float[ncol][nb], hy = new float[ncol][nb], hr = new float[ncol][nb], ix = new float[ncol][nb], iy = new float[ncol][nb], ir = new float[ncol][nb];
        int[] hn = new int[ncol];
        for (int c = 0; c < ncol; c++) {
            onP[c] = new GeneralPath(GeneralPath.WIND_NON_ZERO);
            offP[c] = new GeneralPath(GeneralPath.WIND_NON_ZERO);
            haloP[c] = new GeneralPath(GeneralPath.WIND_NON_ZERO);
            inP[c] = new GeneralPath(GeneralPath.WIND_NON_ZERO);
        }
        for (Bulb b : s.bulbs) {
            float sz = b.sz;
            boolean lit = allOn || b.on;
            float bx = b.x + b.ux * sz * 0.5f, by = b.y + b.uy * sz * 0.5f;
            bulb(lit ? onP[b.color] : offP[b.color], bx, by, b.ux, b.uy, sz);
            if (lit && glow > 0) {
                float cx = bx + b.ux * sz * 0.8f, cy = by + b.uy * sz * 0.8f;
                int c = b.color, j = hn[c]++;
                hx[c][j] = ix[c][j] = cx;
                hy[c][j] = iy[c][j] = cy;
                hr[c][j] = sz * 2.6f;
                ir[c][j] = sz * 1.5f;
                AlcDotSprites.outline(haloP[c], AlcDotSprites.POLY16, cx, cy, hr[c][j]);
                AlcDotSprites.outline(inP[c], AlcDotSprites.POLY16, cx, cy, ir[c][j]);
            }
        }
        for (int c = 0; c < ncol; c++) {
            s.on[c].setPath(onP[c]);
            s.off[c].setPath(offP[c]);
            s.halo[c].setPath(haloP[c]);
            s.haloIn[c].setPath(inP[c]);
            byte[] kind = new byte[hn[c]];
            java.util.Arrays.fill(kind, AlcDotSprites.POLY16);
            // glows add up where they meet, like real light
            s.halo[c].setDots(hx[c], hy[c], hr[c], kind, hn[c], false);
            s.haloIn[c].setDots(ix[c], iy[c], ir[c], kind, hn[c], false);
        }
        if (allOn) {
            int a = canvas.getAlpha();
            for (int c = 0; c < ncol; c++) {
                s.halo[c].setAlpha(Math.round(a * (glow / 100f) * 0.14f));
                s.haloIn[c].setAlpha(Math.round(a * (glow / 100f) * 0.3f));
            }
        }
    }

    /** A C9-style bulb: narrow neck at the socket, round body, soft point at the tip */
    private static void bulb(GeneralPath p, float x, float y, float ux, float uy, float sz) {
        float px = -uy, py = ux, len = sz * 1.6f;
        int n = 12;
        float[] al = new float[n + 1], w = new float[n + 1];
        for (int k = 0; k <= n; k++) {
            float u = k / (float) n;
            al[k] = u * len;
            w[k] = sz * 0.5f * (float) Math.pow(Math.sin(Math.PI * (0.12 + 0.88 * u)), 0.8) * (1.1f - 0.5f * u);
        }
        p.moveTo(x + px * w[0], y + py * w[0]);
        for (int k = 1; k <= n; k++) {
            p.lineTo(x + ux * al[k] + px * w[k], y + uy * al[k] + py * w[k]);
        }
        for (int k = n; k >= 0; k--) {
            p.lineTo(x + ux * al[k] - px * w[k], y + uy * al[k] - py * w[k]);
        }
        p.closePath();
    }

    private static void disc(GeneralPath p, float x, float y, float r) {
        int sides = 16;
        p.moveTo(x + r, y);
        for (int k = 1; k < sides; k++) {
            double a = k * Math.PI * 2 / sides;
            p.lineTo(x + r * (float) Math.cos(a), y + r * (float) Math.sin(a));
        }
        p.closePath();
    }
}
