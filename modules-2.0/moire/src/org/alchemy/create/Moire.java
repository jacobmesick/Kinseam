/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Moire brush
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.GeneralPath;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.alchemy.core.*;

/**
 * Moire: the stroke is a band filled with fine lines, and a second, nearly identical set of
 * lines lies on top, turned, stretched or shifted a little. Where the two sets cross, large
 * interference waves appear, and a tiny movement of the top set makes them sweep through the
 * band - so even quiet music moves it a lot. Patterns: Lines (parallel), Rings (around the
 * stroke's middle) and Follow (lines that trace the stroke). The bass turns the top set, a
 * kick snaps its scale, busy music (Change) makes it shimmer and Drift turns it on its own.
 *
 * Both sets are contour lines of a field on a fine grid over the band: the bottom set is
 * traced once per change of the stroke, the top set (the field seen through the moving
 * transform) every frame.
 */
public class Moire extends AlcModule implements AlcConstants {

    static final String[] PATTERNS = {"Lines", "Rings", "Follow"};
    static final int LINES = 0, RINGS = 1, FOLLOW = 2;

    // ---- Settings
    private int pattern = LINES;
    private int size = 140;     // band width px
    private int spacing = 6;    // px between lines
    private int angle = 25;     // 0..100: the top set's resting turn (0..6 degrees)
    private int drift = 20;     // 0..100: slow turning on its own
    private int bass = 50;      // 0..100: the bass turns the top set
    private int kick = 50;      // 0..100: a kick snaps its scale
    private int shimmer = 30;   // 0..100: busy music shakes it
    private int weight = 40;    // line thickness, % of the spacing

    private static final float SAMPLE = 3f;
    private static final int MAX_GRID = 200000;
    private static final float FAR = 1e6f;

    /** One stroke's band */
    private final class Band {

        float half = 1f;   // half the line thickness, px

        final List<float[]> pts = new ArrayList<float[]>();
        final int pattern;
        final float radius, spacing;
        float cell;
        int gw, gh;
        float x0, y0;           // world position of grid point (0,0)
        float[] dist, ga, gb;   // distance to the stroke, bottom field, top field
        boolean[] inside;       // cell is in the band
        int[] need = new int[0];   // grid points that are corners of band cells
        int nNeed;
        float cx, cy, dirx = 1, diry = 0;   // middle and main direction
        boolean dirtyA = true, live = true;
        final AlcShape bottom, top;
        final float seed;

        Band(float seed) {
            this.seed = seed;
            pattern = Moire.this.pattern;
            radius = size / 2f;
            spacing = Moire.this.spacing;
            // filled thin strips: no end caps to draw, so thousands of short pieces stay cheap
            bottom = new AlcShape(new GeneralPath(), canvas.getColor(), canvas.getAlpha(), STYLE_FILL, 1);
            top = new AlcShape(new GeneralPath(), canvas.getColor(), canvas.getAlpha(), STYLE_FILL, 1);
        }
    }

    private Band drawing;
    private final List<Band> live = new ArrayList<Band>();
    /** undone or cleared strokes: an Undo or a Redo brings every one back moving */
    private final AlcUndone<Band> undone = new AlcUndone<Band>() {

        @Override
        protected AlcShape anchor(Band b) {
            return b.bottom;
        }
    };
    // the top set's motion, shared so every band breathes together
    private float turn, scaleKick, bassEnv, changeEnv, time;
    private int lastKick;
    private long lastFrame;
    private AlcToolBarSubSection subToolBarSection;

    public Moire() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        lastKick = audio.getKickCount();
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                live.clear();
                undone.clear();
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
        undone.cleared(live);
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
        final AlcSubComboBox pat = new AlcSubComboBox("Pattern");
        for (String n : PATTERNS) {
            pat.addItem(n);
        }
        pat.setSelectedIndex(pattern);
        pat.setToolTipText("Lines: parallel lines. Rings: circles round the stroke's middle. Follow: lines that trace the stroke (new strokes)");
        pat.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                pattern = Math.max(0, pat.getSelectedIndex());
            }
        });
        subToolBarSection.add(pat);
        final AlcSubSlider si = slider("Size", 20, 400, size, "How wide the band is (new strokes)");
        final AlcSubSlider sp = slider("Spacing", 3, 20, spacing, "Pixels between the lines (new strokes): finer = bigger waves");
        final AlcSubSlider an = slider("Angle", 0, 100, angle, "How far the top set is turned at rest: small = wide slow waves");
        final AlcSubSlider dr = slider("Drift", 0, 100, drift, "The top set turns on its own, so the waves sweep");
        final AlcSubSlider ba = slider("Bass", 0, 100, bass, "The bass turns the top set");
        final AlcSubSlider ki = slider("Kick", 0, 100, kick, "A kick snaps the top set's scale: the waves jump");
        final AlcSubSlider sh = slider("Shimmer", 0, 100, shimmer, "Busy music (Change) shakes the top set");
        final AlcSubSlider we = slider("Weight", 10, 80, weight, "Line thickness, as a share of the spacing: about half gives the strongest waves");
        ChangeListener l = new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                size = si.getValue();
                spacing = sp.getValue();
                angle = an.getValue();
                drift = dr.getValue();
                bass = ba.getValue();
                kick = ki.getValue();
                shimmer = sh.getValue();
                if (weight != we.getValue()) {
                    weight = we.getValue();
                    for (Band b : live) {
                        b.dirtyA = true;
                    }
                }
            }
        };
        for (AlcSubSlider x : new AlcSubSlider[]{si, sp, an, dr, ba, ki, sh, we}) {
            x.addChangeListener(l);
        }
    }

    // ---------------------------------------------------------- Drawing

    @Override
    public void mousePressed(MouseEvent e) {
        drawing = new Band((float) Math.random());
        canvas.createShapes.add(drawing.bottom);
        canvas.createShapes.add(drawing.top);
        live.add(drawing);
        addSample(drawing, e.getX(), e.getY());
        animate();
    }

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
        int n = (int) (d / SAMPLE);
        for (int i = 1; i <= n; i++) {
            addSample(b, last[0] + dx * i / n, last[1] + dy * i / n);
        }
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        if (drawing == null) {
            return;
        }
        drawing = null;
        animate();
        canvas.commitShapes();
        canvas.redraw();
    }

    private void addSample(Band b, float x, float y) {
        b.pts.add(new float[]{x, y});
        if (!covers(b, x, y)) {
            regrid(b);
        } else {
            stamp(b, x, y);
        }
        b.dirtyA = true;
    }

    // ---------------------------------------------------------- The grid

    private boolean covers(Band b, float x, float y) {
        if (b.dist == null) {
            return false;
        }
        float r = b.radius + b.cell;
        return x - r >= Math.max(b.x0, -b.cell) && y - r >= Math.max(b.y0, -b.cell)
                && x + r <= Math.min(b.x0 + (b.gw - 1) * b.cell, canvas.getWidth() + b.cell)
                && y + r <= Math.min(b.y0 + (b.gh - 1) * b.cell, canvas.getHeight() + b.cell);
    }

    private void regrid(Band b) {
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (float[] p : b.pts) {
            minX = Math.min(minX, p[0]);
            minY = Math.min(minY, p[1]);
            maxX = Math.max(maxX, p[0]);
            maxY = Math.max(maxY, p[1]);
        }
        float pad = b.radius + (drawing == b ? 120 : 4);
        float ax = Math.max(-8, minX - pad), ay = Math.max(-8, minY - pad);
        float bx = Math.min(canvas.getWidth() + 8, maxX + pad), by = Math.min(canvas.getHeight() + 8, maxY + pad);
        // straight lines trace exactly on any grid and curves stay smooth on 8 px: a coarse grid means few pieces
        float cell = Math.max(4f, Math.min(10f, b.spacing * 1.3f));
        while (((bx - ax) / cell + 2) * ((by - ay) / cell + 2) > MAX_GRID) {
            cell *= 1.2f;
        }
        b.cell = cell;
        b.x0 = (float) Math.floor(ax / cell) * cell;
        b.y0 = (float) Math.floor(ay / cell) * cell;
        b.gw = Math.max(2, (int) Math.ceil((bx - b.x0) / cell) + 1);
        b.gh = Math.max(2, (int) Math.ceil((by - b.y0) / cell) + 1);
        int n = b.gw * b.gh;
        b.dist = new float[n];
        java.util.Arrays.fill(b.dist, FAR);
        b.ga = new float[n];
        b.gb = new float[n];
        b.inside = new boolean[n];
        for (float[] p : b.pts) {
            stamp(b, p[0], p[1]);
        }
    }

    /** Distance to this sample, where it is the nearest so far */
    private static void stamp(Band b, float x, float y) {
        float r = b.radius + b.cell * 2, cell = b.cell;
        int i0 = Math.max(0, (int) Math.floor((x - r - b.x0) / cell)), i1 = Math.min(b.gw - 1, (int) Math.ceil((x + r - b.x0) / cell));
        int j0 = Math.max(0, (int) Math.floor((y - r - b.y0) / cell)), j1 = Math.min(b.gh - 1, (int) Math.ceil((y + r - b.y0) / cell));
        float r2 = r * r;
        for (int j = j0; j <= j1; j++) {
            float dy = b.y0 + j * cell - y;
            int row = j * b.gw;
            for (int i = i0; i <= i1; i++) {
                float dx = b.x0 + i * cell - x, d2 = dx * dx + dy * dy;
                if (d2 < r2) {
                    float d = (float) Math.sqrt(d2);
                    if (d < b.dist[row + i]) {
                        b.dist[row + i] = d;
                    }
                }
            }
        }
    }

    /** The stroke changed: its middle, direction, band and bottom field */
    private void rebuildA(Band b) {
        float sx = 0, sy = 0;
        for (float[] p : b.pts) {
            sx += p[0];
            sy += p[1];
        }
        b.cx = sx / b.pts.size();
        b.cy = sy / b.pts.size();
        float[] f = b.pts.get(0), l = b.pts.get(b.pts.size() - 1);
        float dx = l[0] - f[0], dy = l[1] - f[1], d = (float) Math.hypot(dx, dy);
        if (d > 10) {
            b.dirx = dx / d;
            b.diry = dy / d;
        }
        int gw = b.gw;
        for (int j = 0; j < b.gh; j++) {
            for (int i = 0; i < gw; i++) {
                int k = j * gw + i;
                b.ga[k] = field(b, b.x0 + i * b.cell, b.y0 + j * b.cell);
            }
        }
        for (int j = 0; j < b.gh - 1; j++) {
            for (int i = 0; i < gw - 1; i++) {
                int k = j * gw + i;
                // any corner in the band: the pieces are clipped to its edge exactly
                b.inside[k] = b.dist[k] <= b.radius || b.dist[k + 1] <= b.radius
                        || b.dist[k + gw] <= b.radius || b.dist[k + gw + 1] <= b.radius;
            }
        }
        boolean[] needs = new boolean[gw * b.gh];
        int nn = 0;
        for (int k = 0; k < b.inside.length; k++) {
            if (b.inside[k]) {
                needs[k] = needs[k + 1] = needs[k + gw] = needs[k + gw + 1] = true;
            }
        }
        for (boolean x : needs) {
            nn += x ? 1 : 0;
        }
        if (b.need.length < nn) {
            b.need = new int[nn];
        }
        nn = 0;
        for (int k = 0; k < needs.length; k++) {
            if (needs[k]) {
                b.need[nn++] = k;
            }
        }
        b.nNeed = nn;
        GeneralPath p = new GeneralPath();
        trace(b, b.ga, p);
        b.bottom.setPath(p);
        b.dirtyA = false;
    }

    /** The pattern's field at a point (lines at whole numbers + 0.5) */
    private static float field(Band b, float x, float y) {
        switch (b.pattern) {
            case RINGS:
                return (float) Math.hypot(x - b.cx, y - b.cy) / b.spacing;
            case FOLLOW:
                return distAt(b, x, y) / b.spacing;
            default:
                // lines run along the stroke's main direction
                return ((x - b.cx) * -b.diry + (y - b.cy) * b.dirx) / b.spacing;
        }
    }

    private static float distAt(Band b, float x, float y) {
        float fx = (x - b.x0) / b.cell, fy = (y - b.y0) / b.cell;
        int i = (int) Math.floor(fx), j = (int) Math.floor(fy);
        if (i < 0 || j < 0 || i >= b.gw - 1 || j >= b.gh - 1) {
            return b.radius * 1.5f;
        }
        fx -= i;
        fy -= j;
        int k = j * b.gw + i;
        float a = Math.min(b.dist[k], b.radius * 1.5f), c = Math.min(b.dist[k + 1], b.radius * 1.5f);
        float d = Math.min(b.dist[k + b.gw], b.radius * 1.5f), e = Math.min(b.dist[k + b.gw + 1], b.radius * 1.5f);
        return (a + (c - a) * fx) * (1 - fy) + (d + (e - d) * fx) * fy;
    }

    // ---------------------------------------------------------- Animation

    private void animate() {
        long now = AlcTime.ms();
        float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        time += dt;
        int k = audio.getKickCount();
        boolean kicked = k != lastKick;
        lastKick = k;
        bassEnv = Math.max(audio.getBass(), bassEnv * (float) Math.exp(-dt * 5));
        changeEnv = Math.max(audio.getFlux(), changeEnv * (float) Math.exp(-dt * 4));
        turn += dt * drift / 100f * 0.035f;   // radians a second at full Drift
        if (kicked && kick > 0) {
            scaleKick = kick / 100f * 0.035f;
        }
        scaleKick *= (float) Math.exp(-dt * 6);
        if (undone.none(live)) {
            return;
        }
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        final List<Band> todo = new ArrayList<Band>();
        Iterator<Band> it = live.iterator();
        boolean any = false;
        while (it.hasNext()) {
            Band b = it.next();
            if (b != drawing && !on.containsKey(b.bottom)) {
                undone.keep(b);
                it.remove();   // undone or cleared
                continue;
            }
            if (b.dist == null) {
                continue;
            }
            todo.add(b);
            any = true;
        }
        // Kinseam: every stroke stays alive, however many there are, so they are worked out side by side on all cores
        AlcParallel.forEach(todo.size(), new java.util.function.IntConsumer() {

            public void accept(int i) {
                if (todo.get(i).dirtyA) {
                    rebuildA(todo.get(i));
                }
                moveTop(todo.get(i));
            }
        });
        if (any) {
            canvas.requestRedraw();
        }
    }

    /**
     * The top set: the same pattern, moved a little. Lines turn about the band's middle; Rings
     * move their centre (two offset ring sets make the classic fringes); Follow stretches its
     * spacing a touch, so beat bands roll along the stroke. Every pattern shimmers and snaps.
     */
    private void moveTop(Band b) {
        float rest = angle / 100f, bassAmt = bass / 100f * bassEnv;
        float s = 1f + scaleKick;
        float jit = shimmer / 100f * 2.5f * changeEnv;
        float tx = jit * (float) Math.sin(time * 23.0f + b.seed * 9), ty = jit * (float) Math.cos(time * 19.0f + b.seed * 5);
        int gw = b.gw;
        float[] gb = b.gb;
        if (b.pattern == RINGS) {
            float off = b.spacing * (0.6f + rest * 5f + bassAmt * 4f);
            float a = turn * 25f + b.seed * 6.28f;
            float ox = b.cx + off * (float) Math.cos(a) + tx, oy = b.cy + off * (float) Math.sin(a) + ty;
            float inv = 1f / (b.spacing * s);
            for (int t = 0; t < b.nNeed; t++) {
                int k = b.need[t];
                gb[k] = (float) Math.hypot(b.x0 + (k % gw) * b.cell - ox, b.y0 + (k / gw) * b.cell - oy) * inv;
            }
        } else if (b.pattern == FOLLOW) {
            // a slightly different spacing: where the two sets fall in and out of step, bands appear
            float stretch = s * (1f + 0.06f + rest * 0.2f + bassAmt * 0.1f + (float) Math.sin(turn * 12f) * 0.04f);
            float inv = 1f / (b.spacing * stretch);
            float shift = turn * 40f % b.spacing;   // the bands roll outwards
            for (int t = 0; t < b.nNeed; t++) {
                int k = b.need[t];
                gb[k] = (distAt(b, b.x0 + (k % gw) * b.cell - tx, b.y0 + (k / gw) * b.cell - ty) + shift) * inv;
            }
        } else {
            float phi = rest * 0.105f + turn + bassAmt * 0.06f + (float) Math.sin(time * 0.37f + b.seed * 6.28f) * 0.004f;
            float cos = (float) Math.cos(-phi) / s, sin = (float) Math.sin(-phi) / s;
            for (int t = 0; t < b.nNeed; t++) {
                int k = b.need[t];
                float x = b.x0 + (k % gw) * b.cell - b.cx - tx, y = b.y0 + (k / gw) * b.cell - b.cy - ty;
                gb[k] = field(b, b.cx + x * cos - y * sin, b.cy + x * sin + y * cos);
            }
        }
        GeneralPath p = new GeneralPath();
        trace(b, gb, p);
        b.top.setPath(p);
    }

    /** Contour lines of a field at every whole number + 0.5, inside the band */
    private void trace(Band b, float[] g, GeneralPath p) {
        int gw = b.gw;
        float s = b.cell;
        b.half = Math.max(0.35f, b.spacing * weight / 200f);
        // Follow: the distance to the stroke is too coarse right on the spine, so the lines start one gap out
        float minLevel = b.pattern == FOLLOW ? Math.max(0.5f, b.cell * 1.3f / b.spacing) : -Float.MAX_VALUE;
        for (int j = 0; j < b.gh - 1; j++) {
            for (int i = 0; i < gw - 1; i++) {
                int k = j * gw + i;
                if (!b.inside[k]) {
                    continue;
                }
                float a = g[k], c1 = g[k + 1], c2 = g[k + gw + 1], d = g[k + gw];
                float lo = Math.min(Math.min(a, c1), Math.min(c2, d)), hi = Math.max(Math.max(a, c1), Math.max(c2, d));
                for (int q = (int) Math.ceil(lo - 0.5f); q + 0.5f < hi; q++) {
                    float l = q + 0.5f;
                    if (l > lo && l >= minLevel) {
                        cellLines(b, p, l, a, c1, c2, d, b.x0 + i * s, b.y0 + j * s, s);
                    }
                }
            }
        }
    }

    /** a(x0,y0) b(x1,y0) c(x1,y1) d(x0,y1); edges 0 ab, 1 bc, 2 dc, 3 ad */

    private static void cellLines(Band cur, GeneralPath p, float l, float a, float b, float c, float d, float x0, float y0, float s) {
        int idx = (a > l ? 1 : 0) | (b > l ? 2 : 0) | (c > l ? 4 : 0) | (d > l ? 8 : 0);
        switch (idx) {
            case 1: case 14: seg(cur, p, 3, 0, l, a, b, c, d, x0, y0, s); break;
            case 2: case 13: seg(cur, p, 0, 1, l, a, b, c, d, x0, y0, s); break;
            case 3: case 12: seg(cur, p, 3, 1, l, a, b, c, d, x0, y0, s); break;
            case 4: case 11: seg(cur, p, 1, 2, l, a, b, c, d, x0, y0, s); break;
            case 6: case 9: seg(cur, p, 0, 2, l, a, b, c, d, x0, y0, s); break;
            case 7: case 8: seg(cur, p, 2, 3, l, a, b, c, d, x0, y0, s); break;
            case 5:
                if ((a + b + c + d) * 0.25f > l) {
                    seg(cur, p, 0, 1, l, a, b, c, d, x0, y0, s);
                    seg(cur, p, 2, 3, l, a, b, c, d, x0, y0, s);
                } else {
                    seg(cur, p, 3, 0, l, a, b, c, d, x0, y0, s);
                    seg(cur, p, 1, 2, l, a, b, c, d, x0, y0, s);
                }
                break;
            case 10:
                if ((a + b + c + d) * 0.25f > l) {
                    seg(cur, p, 3, 0, l, a, b, c, d, x0, y0, s);
                    seg(cur, p, 1, 2, l, a, b, c, d, x0, y0, s);
                } else {
                    seg(cur, p, 0, 1, l, a, b, c, d, x0, y0, s);
                    seg(cur, p, 2, 3, l, a, b, c, d, x0, y0, s);
                }
                break;
            default:
        }
    }

    private static void seg(Band cur, GeneralPath p, int e1, int e2, float l, float a, float b, float c, float d, float x0, float y0, float s) {
        float[] q = edge(e1, l, a, b, c, d, x0, y0, s), r = edge(e2, l, a, b, c, d, x0, y0, s);
        // keep only the part inside the band
        float dq = distAt(cur, q[0], q[1]) - cur.radius, dr = distAt(cur, r[0], r[1]) - cur.radius;
        if (dq > 0 && dr > 0) {
            return;
        }
        if (dq > 0 || dr > 0) {
            float t = dq / (dq - dr);
            float mx = q[0] + (r[0] - q[0]) * t, my = q[1] + (r[1] - q[1]) * t;
            if (dq > 0) {
                q = new float[]{mx, my};
            } else {
                r = new float[]{mx, my};
            }
        }
        // a thin strip a little longer than the piece, so neighbours overlap without gaps
        float dx = r[0] - q[0], dy = r[1] - q[1], len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 1e-4f) {
            return;
        }
        float ux = dx / len, uy = dy / len, nx = -uy * cur.half, ny = ux * cur.half, ex = ux * cur.half * 0.5f, ey = uy * cur.half * 0.5f;
        p.moveTo(q[0] - ex + nx, q[1] - ey + ny);
        p.lineTo(r[0] + ex + nx, r[1] + ey + ny);
        p.lineTo(r[0] + ex - nx, r[1] + ey - ny);
        p.lineTo(q[0] - ex - nx, q[1] - ey - ny);
        p.closePath();
    }

    private static float[] edge(int e, float l, float a, float b, float c, float d, float x0, float y0, float s) {
        switch (e) {
            case 0: return new float[]{x0 + s * t(l, a, b), y0};
            case 1: return new float[]{x0 + s, y0 + s * t(l, b, c)};
            case 2: return new float[]{x0 + s * t(l, d, c), y0 + s};
            default: return new float[]{x0, y0 + s * t(l, a, d)};
        }
    }

    private static float t(float l, float p, float q) {
        float dd = q - p;
        return dd == 0 ? 0.5f : Math.max(0f, Math.min(1f, (l - p) / dd));
    }
}
