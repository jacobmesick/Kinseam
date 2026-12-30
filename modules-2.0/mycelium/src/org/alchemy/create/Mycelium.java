/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Mycelium brush
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.Point;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.PathIterator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import javax.swing.Timer;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.alchemy.core.*;

/**
 * Mycelium: the stroke grows hyphae that wander, branch and seek the other strokes
 * on the canvas. A hypha that reaches another stroke joins it with a node, so separate
 * strokes knit into one network. Bass makes growth spurts, Change (busy music) adds
 * branching, hats release spores and a kick sends a pulse out along the network.
 * It grows at a calm base speed in silence too.
 */
public class Mycelium extends AlcModule implements AlcConstants {

    // ---- Settings
    private int growth = 50;      // 0..100 base speed
    private int branching = 40;   // 0..100
    private int seek = 120;       // px: how far a tip can sense another stroke
    private int spread = 40;      // 1..100 how much network one stroke may grow
    private int width = 1;        // hypha line width
    private int spores = 40;      // 0..100
    private int pulse = 60;       // 0..100

    private static final float STEP = 3f;          // px per growth step
    private static final float CELL = 40f;         // spatial grid cell
    private static final int MAX_TIPS = 48;        // per colony
    private static final int MAX_SPORES = 240;     // per colony
    private static final int MAX_FOREIGN = 30000;  // sampled points of other strokes

    /** A growing tip */
    private static final class Tip {
        float x, y, a, depth;
        int steps, sinceSearch = 99, life;
        float tx = Float.NaN, ty;
    }

    /** One stroke and everything that grew from it */
    private final class Colony {
        final int id;
        final Random rnd;
        final List<float[]> drawn = new ArrayList<float[]>();
        /** segments: x1, y1, x2, y2, depth at the far end */
        final List<float[]> segs = new ArrayList<float[]>();
        final List<Tip> tips = new ArrayList<Tip>();
        final AlcShape hyphae, dots, glow;
        final GeneralPath hyphaePath = new GeneralPath(), dotsPath = new GeneralPath();
        int budget, sporeCount;
        float maxDepth, front = -1;
        boolean growing = true;

        Colony(int id) {
            this.id = id;
            rnd = new Random(0x5EED0000L + id * 7919L);
            hyphae = new AlcShape(new GeneralPath(), canvas.getColor(), canvas.getAlpha(), STYLE_STROKE, width);
            dots = new AlcShape(new GeneralPath(), canvas.getColor(), canvas.getAlpha(), STYLE_FILL, 1);
            glow = new AlcShape(new GeneralPath(), canvas.getColor(), Math.min(255, canvas.getAlpha()), STYLE_STROKE, width + 2.5f);
            budget = 60 + spread * 30;
        }
    }

    private Colony drawing;
    private final List<Colony> live = new ArrayList<Colony>();
    /** undone or cleared strokes: an Undo or a Redo brings every one back moving */
    private final AlcUndone<Colony> undone = new AlcUndone<Colony>() {

        @Override
        protected AlcShape anchor(Colony c) {
            return c.hyphae;
        }
    };
    private int nextId = 1;

    /** points to seek: x, y, owner colony id (0 = any other brush's stroke) */
    private final HashMap<Long, List<float[]>> grid = new HashMap<Long, List<float[]>>();
    private final List<float[]> foreign = new ArrayList<float[]>();

    private Timer timer;
    private long lastFrame;
    private int lastKick, lastHat;
    private float bassEnv;
    private AlcToolBarSubSection subToolBarSection;

    public Mycelium() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        lastKick = audio.getKickCount();
        lastHat = audio.getHatCount();
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                settleAll();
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
        grid.clear();
        foreign.clear();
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
        final AlcSubSlider g = slider("Growth", 0, 100, growth, "How fast the hyphae grow (bass adds spurts)");
        final AlcSubSlider b = slider("Branching", 0, 100, branching, "How often a hypha forks (busy music forks more)");
        final AlcSubSlider s = slider("Seek", 20, 300, seek, "How far a tip can sense another stroke and grow towards it");
        final AlcSubSlider r = slider("Spread", 1, 100, spread, "How much network one stroke can grow before it rests");
        final AlcSubSlider w = slider("Width", 1, 8, width, "Hypha thickness");
        final AlcSubSlider sp = slider("Spores", 0, 100, spores, "Specks released on the hi-hats");
        final AlcSubSlider pu = slider("Pulse", 0, 100, pulse, "A kick sends a bright pulse out along the network");
        ChangeListener l = new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                growth = g.getValue();
                branching = b.getValue();
                seek = s.getValue();
                spread = r.getValue();
                width = w.getValue();
                spores = sp.getValue();
                pulse = pu.getValue();
            }
        };
        for (AlcSubSlider x : new AlcSubSlider[]{g, b, s, r, w, sp, pu}) {
            x.addChangeListener(l);
        }
    }

    // ---------------------------------------------------------- Drawing

    @Override
    public void mousePressed(MouseEvent e) {
        Point p = e.getPoint();
        drawing = new Colony(nextId++);
        drawing.drawn.add(new float[]{p.x, p.y});
        drawing.hyphaePath.moveTo(p.x, p.y);
        canvas.createShapes.add(drawing.hyphae);
        canvas.createShapes.add(drawing.dots);
        canvas.createShapes.add(drawing.glow);
        drawing.hyphae.setPath(new GeneralPath(drawing.hyphaePath));
        canvas.redraw();
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        if (drawing == null) {
            return;
        }
        Point p = e.getPoint();
        float[] last = drawing.drawn.get(drawing.drawn.size() - 1);
        if (Math.hypot(p.x - last[0], p.y - last[1]) < 2) {
            return;
        }
        drawing.drawn.add(new float[]{p.x, p.y});
        drawing.hyphaePath.lineTo(p.x, p.y);
        drawing.hyphae.setPath(new GeneralPath(drawing.hyphaePath));
        canvas.redraw();
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        if (drawing == null) {
            return;
        }
        Colony c = drawing;
        drawing = null;
        canvas.commitShapes();
        sampleForeign(c);
        // the drawn line belongs to this colony: other colonies can seek it
        float along = 0;
        float[] prev = null;
        for (float[] q : c.drawn) {
            if (prev != null) {
                along += (float) Math.hypot(q[0] - prev[0], q[1] - prev[1]);
            }
            addPoint(q[0], q[1], c.id);
            prev = q;
        }
        seedTips(c, along);
        live.add(c);
        canvas.redraw();
    }

    /** Tips start along the stroke, every 40 px or so, heading off to either side */
    private void seedTips(Colony c, float length) {
        int n = Math.max(2, Math.min(MAX_TIPS / 2, (int) (length / 22) + 3));
        List<float[]> d = c.drawn;
        for (int i = 0; i < n; i++) {
            int k = Math.min(d.size() - 1, (int) ((i + 0.5f) / n * d.size()));
            float[] q = d.get(k), r = d.get(Math.min(d.size() - 1, k + 1)), o = d.get(Math.max(0, k - 1));
            float dir = (float) Math.atan2(r[1] - o[1], r[0] - o[0]);
            if (d.size() < 3) {
                dir = c.rnd.nextFloat() * 6.283f;
            }
            Tip t = new Tip();
            t.x = q[0];
            t.y = q[1];
            t.a = dir + (c.rnd.nextBoolean() ? 1 : -1) * (1.2f + c.rnd.nextFloat() * 0.7f);
            t.life = 60 + c.rnd.nextInt(110);
            c.tips.add(t);
        }
    }

    // --------------------------------------------------------- The grid

    private static long key(int cx, int cy) {
        return (((long) cx) << 32) ^ (cy & 0xffffffffL);
    }

    private void addPoint(float x, float y, int owner) {
        long k = key((int) Math.floor(x / CELL), (int) Math.floor(y / CELL));
        List<float[]> l = grid.get(k);
        if (l == null) {
            l = new ArrayList<float[]>(8);
            grid.put(k, l);
        }
        l.add(new float[]{x, y, owner});
    }

    /** Points on every other brush's strokes, so the network can reach them too */
    private void sampleForeign(Colony skip) {
        IdentityHashMap<AlcShape, Boolean> mine = new IdentityHashMap<AlcShape, Boolean>();
        for (Colony c : live) {
            mine.put(c.hyphae, Boolean.TRUE);
            mine.put(c.dots, Boolean.TRUE);
            mine.put(c.glow, Boolean.TRUE);
        }
        mine.put(skip.hyphae, Boolean.TRUE);
        mine.put(skip.dots, Boolean.TRUE);
        mine.put(skip.glow, Boolean.TRUE);
        // drop the old foreign points, then take a fresh look (strokes may have been undone)
        for (float[] f : foreign) {
            List<float[]> l = grid.get(key((int) Math.floor(f[0] / CELL), (int) Math.floor(f[1] / CELL)));
            if (l != null) {
                l.remove(f);
            }
        }
        foreign.clear();
        for (AlcShape s : canvas.shapes) {
            if (mine.containsKey(s) || s.getPath() == null || foreign.size() > MAX_FOREIGN) {
                continue;
            }
            PathIterator pi = s.getPath().getPathIterator(null, 1.0);
            float[] c = new float[6];
            float lx = Float.NaN, ly = 0;
            while (!pi.isDone()) {
                int t = pi.currentSegment(c);
                if (t != PathIterator.SEG_CLOSE && (Float.isNaN(lx) || Math.hypot(c[0] - lx, c[1] - ly) >= 8)) {
                    float[] f = new float[]{c[0], c[1], 0};
                    foreign.add(f);
                    long k = key((int) Math.floor(c[0] / CELL), (int) Math.floor(c[1] / CELL));
                    List<float[]> l = grid.get(k);
                    if (l == null) {
                        l = new ArrayList<float[]>(8);
                        grid.put(k, l);
                    }
                    l.add(f);
                    lx = c[0];
                    ly = c[1];
                }
                pi.next();
            }
        }
    }

    /** The nearest point within reach that belongs to some other stroke, or null */
    private float[] nearest(float x, float y, int owner, float reach) {
        int r = (int) Math.ceil(reach / CELL);
        int cx = (int) Math.floor(x / CELL), cy = (int) Math.floor(y / CELL);
        float best = reach * reach;
        float[] hit = null;
        for (int i = -r; i <= r; i++) {
            for (int j = -r; j <= r; j++) {
                List<float[]> l = grid.get(key(cx + i, cy + j));
                if (l == null) {
                    continue;
                }
                for (float[] p : l) {
                    if ((int) p[2] == owner) {
                        continue;
                    }
                    float dx = p[0] - x, dy = p[1] - y, d = dx * dx + dy * dy;
                    if (d < best) {
                        best = d;
                        hit = p;
                    }
                }
            }
        }
        return hit;
    }

    // ---------------------------------------------------------- Animation

    private void animate() {
        long now = AlcTime.ms();
        float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        int k = audio.getKickCount(), h = audio.getHatCount();
        boolean kick = k != lastKick, hat = h != lastHat;
        lastKick = k;
        lastHat = h;
        float bass = audio.getBass();
        bassEnv = Math.max(bass, bassEnv * (float) Math.exp(-dt * 4));
        float change = audio.getFlux();
        if (undone.none(live)) {
            return;
        }
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        // px per second: a calm base, bass spurts on top
        float speed = (4 + growth * 0.5f) * (1 + 2.5f * bassEnv);
        float forkChance = branching / 100f * 0.09f * (1 + 3 * change);
        boolean changed = false;
        Iterator<Colony> it = live.iterator();
        while (it.hasNext()) {
            Colony c = it.next();
            if (!on.containsKey(c.hyphae)) {
                undone.keep(c);
                it.remove();   // undone, cleared or pushed out by the layer limit
                continue;
            }
            boolean grew = false, dotted = false;
            if (c.growing) {
                float steps = speed * dt / STEP;
                int whole = (int) steps + (c.rnd.nextFloat() < steps - (int) steps ? 1 : 0);
                for (int s = 0; s < whole && c.growing; s++) {
                    dotted |= step(c, forkChance);
                    grew = true;
                }
                if (c.tips.isEmpty() || c.segs.size() >= c.budget) {
                    c.growing = false;
                    c.tips.clear();
                }
            }
            if (hat && spores > 0 && c.sporeCount < MAX_SPORES) {
                dotted |= sporeBurst(c);
            }
            if (kick && pulse > 0 && c.maxDepth > 20) {
                c.front = 0;
            }
            boolean glowing = false;
            if (c.front >= 0) {
                c.front += dt * (250 + pulse * 6);
                glowing = true;
                if (c.front > c.maxDepth + 40) {
                    c.front = -1;
                }
            }
            if (grew) {
                c.hyphae.setPath(new GeneralPath(c.hyphaePath));
                changed = true;
            }
            if (dotted) {
                c.dots.setPath(new GeneralPath(c.dotsPath));
                changed = true;
            }
            if (glowing || c.glow.getPath().getCurrentPoint() != null) {
                c.glow.setPath(glowPath(c));
                changed = true;
            }
        }
        if (changed) {
            canvas.requestRedraw();
        }
    }

    /** Grow every tip of a colony by one step; true if a node was added */
    private boolean step(Colony c, float forkChance) {
        boolean node = false;
        float w = canvas.getWidth(), hgt = canvas.getHeight();
        List<Tip> born = null;
        Iterator<Tip> it = c.tips.iterator();
        while (it.hasNext()) {
            Tip t = it.next();
            // look for something to grow towards every few steps
            if (++t.sinceSearch > 6) {
                t.sinceSearch = 0;
                float[] p = nearest(t.x, t.y, c.id, seek);
                t.tx = p == null ? Float.NaN : p[0];
                t.ty = p == null ? 0 : p[1];
            }
            float wander = (float) c.rnd.nextGaussian() * 0.22f;
            if (!Float.isNaN(t.tx)) {
                float want = (float) Math.atan2(t.ty - t.y, t.tx - t.x);
                float d = want - t.a;
                d = (float) Math.atan2(Math.sin(d), Math.cos(d));
                t.a += d * 0.1f + wander * 0.8f;   // drawn towards it, but still wandering
            } else {
                t.a += wander;
            }
            float nx = t.x + (float) Math.cos(t.a) * STEP, ny = t.y + (float) Math.sin(t.a) * STEP;
            c.hyphaePath.moveTo(t.x, t.y);
            c.hyphaePath.lineTo(nx, ny);
            t.depth += STEP;
            c.segs.add(new float[]{t.x, t.y, nx, ny, t.depth});
            c.maxDepth = Math.max(c.maxDepth, t.depth);
            t.x = nx;
            t.y = ny;
            t.steps++;
            if (t.steps % 3 == 0) {
                addPoint(nx, ny, c.id);   // other colonies can find this hypha
            }
            // reached another stroke: join it with a node and stop
            if (!Float.isNaN(t.tx) && Math.hypot(t.tx - nx, t.ty - ny) < STEP * 1.5f) {
                float r = 1.5f + width * 0.8f;
                c.dotsPath.append(new Ellipse2D.Float(nx - r, ny - r, r * 2, r * 2), false);
                node = true;
                it.remove();
                continue;
            }
            if (nx < -20 || ny < -20 || nx > w + 20 || ny > hgt + 20 || --t.life <= 0) {
                it.remove();
                continue;
            }
            if (c.rnd.nextFloat() < forkChance && c.tips.size() + (born == null ? 0 : born.size()) < MAX_TIPS) {
                Tip f = new Tip();
                f.x = nx;
                f.y = ny;
                f.depth = t.depth;
                f.a = t.a + (c.rnd.nextBoolean() ? 1 : -1) * (0.4f + c.rnd.nextFloat() * 0.5f);
                f.life = 40 + c.rnd.nextInt(90);
                t.life += 10;
                if (born == null) {
                    born = new ArrayList<Tip>();
                }
                born.add(f);
            }
        }
        if (born != null) {
            c.tips.addAll(born);
        }
        return node;
    }

    /** Hi-hat: a few specks drift off from the newest growth */
    private boolean sporeBurst(Colony c) {
        int n = 1 + spores / 25;
        if (c.segs.isEmpty()) {
            return false;
        }
        for (int i = 0; i < n && c.sporeCount < MAX_SPORES; i++) {
            int from = Math.max(0, c.segs.size() - 120);
            float[] s = c.segs.get(from + c.rnd.nextInt(c.segs.size() - from));
            float a = c.rnd.nextFloat() * 6.283f, d = 4 + c.rnd.nextFloat() * 14;
            float r = 0.6f + c.rnd.nextFloat() * (0.5f + width * 0.4f);
            c.dotsPath.append(new Ellipse2D.Float(s[2] + (float) Math.cos(a) * d - r,
                    s[3] + (float) Math.sin(a) * d - r, r * 2, r * 2), false);
            c.sporeCount++;
        }
        return true;
    }

    /** The bright band where the kick's pulse is right now */
    private GeneralPath glowPath(Colony c) {
        GeneralPath p = new GeneralPath();
        if (c.front < 0) {
            return p;
        }
        float band = 18 + pulse * 0.3f;
        for (float[] s : c.segs) {
            if (Math.abs(s[4] - c.front) < band) {
                p.moveTo(s[0], s[1]);
                p.lineTo(s[2], s[3]);
            }
        }
        return p;
    }

    /** Stop growing and pulsing: what's there stays as it is */
    private void settle(Colony c) {
        c.tips.clear();
        c.growing = false;
        c.front = -1;
        c.glow.setPath(new GeneralPath());
    }

    private void settleAll() {
        for (Colony c : live) {
            settle(c);
        }
        live.clear();
        undone.clear();
        canvas.redraw();
    }
}
