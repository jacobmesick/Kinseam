/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Topography brush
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
import java.awt.geom.PathIterator;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.alchemy.core.*;

/**
 * Topography: the stroke is a ridge on a map, drawn as contour lines with a heavier index
 * line every fifth, like a survey map. Strokes that overlap become one mountain range (their
 * hills add up and each patch of land is drawn by one stroke, so there are no seams), and
 * other brushes' strokes lift the land they cross. Bass swells the hills, a kick pushes the
 * rings out a step, Flow lets new rings rise at the ridge and roll downhill, and busy music
 * (Change) roughens the ground.
 *
 * Every map sits on one shared lattice (cell size from Detail), so neighbouring maps compare
 * the same grid points and agree on who draws each cell.
 *
 * Where strokes of different colours overlap, each line takes the colours of the hills under it,
 * mixed by how tall each hill is (Blend sets how wide that change is), so the hand-over from one
 * stroke to the next is a smooth fade instead of a stepped seam. Each map has a few colour steps
 * (minor and index shapes per step), picked from the colours its land needs.
 */
public class Topography extends AlcModule implements AlcConstants {

    // ---- Settings
    private int lines = 8;      // contour lines on one ridge
    private int spread = 45;    // px: how wide a ridge's slopes are (sigma)
    private int rise = 50;      // bass swell
    private int flow = 20;      // rings rolling downhill
    private int pulse = 50;     // kick push
    private int rough = 30;     // ground roughness
    private int terrain = 50;   // how much other strokes lift the land
    private int detail = 6;     // 1 coarse .. 10 fine
    private int width = 1;
    private int blend = 60;     // 0 = hard switch between strokes' colours .. 100 = wide fade
    /** colour steps per map (each a minor and an index shape) */
    private static final int STEPS = 8;

    private static final float SAMPLE = 5f;        // px between ridge samples
    private static final float REACH = 4f;         // sigmas a hill reaches
    /** land lower than this can never reach a line (the lowest level with 20 lines, before music) */
    private static final float MIN_BASE = 0.004f;
    private static final int MAX_GRID = 160000;    // grid points per map
    private static final int MAX_FOREIGN = 30000;
    private static final float TERRAIN_SIGMA = 22f;   // px: how wide another stroke's lift is
    private long foreignSig = 0;
    private static final float[] EXP = new float[1025];   // exp(-u/2) for u = d^2/sigma^2 in [0,16]

    static {
        for (int i = 0; i < EXP.length; i++) {
            EXP[i] = (float) Math.exp(-(i * 16f / 1024f) / 2f);
        }
    }

    /** One stroke's piece of the map */
    private final class Map {

        final int id;
        final float sigma;
        final List<float[]> pts = new ArrayList<float[]>();   // x, y, weight
        float cell;
        int gx0, gy0, gw, gh;        // grid origin and size, in lattice cells
        float[] own, terr, noise, base, v;
        boolean[] mine;
        /** the cells this map draws (its own land, not empty) and the grid points they use */
        int[] cells = new int[0], need = new int[0];
        int nCells, nNeed;
        /** what must be worked out again: all of it, or a rectangle (world px) */
        boolean dirtyAll = true;
        float rx0 = Float.NaN, ry0, rx1, ry1;
        boolean live = true;
        /** on the canvas (an undone map is kept, so Redo brings it back into the land) */
        boolean present = true;
        /** step 0 (the stroke's own colour) is minor/major; the rest are blends */
        final AlcShape minor, major;
        final AlcShape[] minors = new AlcShape[STEPS], majors = new AlcShape[STEPS];
        /** the stroke's own colour and alpha, as drawn */
        final int rgb, alpha;
        /** the mixed colour (ARGB) at each grid point, and the colour step of each drawn cell */
        int[] mix;
        byte[] step = new byte[0];
        boolean firstPeak = true;

        Map(int id) {
            this.id = id;
            sigma = spread;
            rgb = canvas.getColor().getRGB() & 0xFFFFFF;
            alpha = canvas.getAlpha();
            for (int s = 0; s < STEPS; s++) {
                minors[s] = new AlcShape(new GeneralPath(), canvas.getColor(), alpha, STYLE_STROKE, width);
                majors[s] = new AlcShape(new GeneralPath(), canvas.getColor(), alpha, STYLE_STROKE, width + 1);
            }
            minor = minors[0];
            major = majors[0];
        }

        boolean overlaps(Map o) {
            return o.cell == cell && o.gx0 < gx0 + gw && gx0 < o.gx0 + o.gw && o.gy0 < gy0 + gh && gy0 < o.gy0 + o.gh;
        }

        void dirty(float x0, float y0, float x1, float y1) {
            if (Float.isNaN(rx0)) {
                rx0 = x0; ry0 = y0; rx1 = x1; ry1 = y1;
            } else {
                rx0 = Math.min(rx0, x0); ry0 = Math.min(ry0, y0); rx1 = Math.max(rx1, x1); ry1 = Math.max(ry1, y1);
            }
        }

        float wx0() { return gx0 * cell; }
        float wy0() { return gy0 * cell; }
        float wx1() { return (gx0 + gw - 1) * cell; }
        float wy1() { return (gy0 + gh - 1) * cell; }

        /** this map's own height at a lattice point (0 outside its grid) */
        float ownAt(int gx, int gy) {
            int i = gx - gx0, j = gy - gy0;
            return i < 0 || j < 0 || i >= gw || j >= gh ? 0 : own[j * gw + i];
        }
    }

    private Map drawing;
    private final List<Map> maps = new ArrayList<Map>();   // every map on the canvas
    /** undone or cleared strokes: an Undo or a Redo brings every one back moving */
    private final AlcUndone<Map> undone = new AlcUndone<Map>() {

        @Override
        protected AlcShape anchor(Map m) {
            return m.minor;
        }

        /** it takes its land back in the next step */
        @Override
        protected void back(Map m) {
            m.present = false;
        }
    };
    private int nextId = 1;
    private final List<float[]> foreign = new ArrayList<float[]>();

    // shared motion: every map uses the same values so their lines meet
    private float phase, phaseTarget, bassEnv, changeEnv;
    private float lastScale = -1, lastRough = -1, lastPhase = Float.NaN;
    private int lastKick, lastLines = -1;
    private long lastFrame;
    private boolean renderAll;
    private AlcToolBarSubSection subToolBarSection;

    public Topography() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        lastKick = audio.getKickCount();
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                for (Map m : maps) {
                    m.live = false;
                }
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
        undone.cleared(maps);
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
        final AlcSubSlider li = slider("Lines", 3, 20, lines, "Contour lines on one ridge (every fifth is a heavier index line)");
        final AlcSubSlider sp = slider("Spread", 12, 150, spread, "How wide the slopes are, in pixels (new strokes)");
        final AlcSubSlider ri = slider("Rise", 0, 100, rise, "The bass swells the hills: the rings spread out");
        final AlcSubSlider fl = slider("Flow", 0, 100, flow, "New rings rise at the ridge and roll downhill");
        final AlcSubSlider pu = slider("Pulse", 0, 100, pulse, "A kick pushes the rings out a step");
        final AlcSubSlider ro = slider("Rough", 0, 100, rough, "Rough ground: the lines wander (busy music adds more)");
        final AlcSubSlider te = slider("Terrain", 0, 100, terrain, "Other brushes' strokes lift the land they cross");
        final AlcSubSlider de = slider("Detail", 1, 10, detail, "How finely the lines are traced (fine costs more)");
        final AlcSubSlider wi = slider("Width", 1, 6, width, "Line width (index lines are one heavier)");
        final AlcSubSlider bl = slider("Blend", 0, 100, blend, "Where strokes of different colours meet, the lines fade from one colour to the other (0 = a hard switch)");
        ChangeListener l = new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                lines = li.getValue();
                spread = sp.getValue();
                rise = ri.getValue();
                flow = fl.getValue();
                pulse = pu.getValue();
                rough = ro.getValue();
                if (terrain != te.getValue()) {
                    terrain = te.getValue();
                    for (Map m : maps) {
                        m.dirtyAll = true;
                    }
                    renderAll = true;
                }
                width = wi.getValue();
                if (blend != bl.getValue()) {
                    blend = bl.getValue();
                    for (Map m : maps) {
                        m.dirtyAll = true;
                    }
                    renderAll = true;
                }
                if (detail != de.getValue()) {
                    detail = de.getValue();
                    regridAll();
                }
            }
        };
        for (AlcSubSlider x : new AlcSubSlider[]{li, sp, ri, fl, pu, ro, te, de, wi, bl}) {
            x.addChangeListener(l);
        }
    }

    private float cellSize() {
        return 4f + (10 - detail) * 1.3f;
    }

    // ---------------------------------------------------------- Drawing

    @Override
    public void mousePressed(MouseEvent e) {
        if (sampleForeign()) {
            // the other strokes changed: every map takes the same new terrain, so their lines still meet
            for (Map m : maps) {
                splatTerrain(m);
                m.dirtyAll = true;
            }
            renderAll = true;
        }
        drawing = new Map(nextId++);
        drawing.cell = cellSize();
        for (int s = 0; s < STEPS; s++) {
            canvas.createShapes.add(drawing.minors[s]);
            canvas.createShapes.add(drawing.majors[s]);
        }
        maps.add(drawing);
        // forget undone maps beyond what Undo could bring back
        int absent = 0;
        for (int i = maps.size() - 1; i >= 0; i--) {
            if (!maps.get(i).present && ++absent > 60) {
                maps.remove(i);
            }
        }
        // a single touch is a summit: weight 1, until the stroke moves on
        addSample(drawing, e.getX(), e.getY(), 1f);
        animate();
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        Map m = drawing;
        if (m == null) {
            return;
        }
        float[] last = m.pts.get(m.pts.size() - 1);
        float dx = e.getX() - last[0], dy = e.getY() - last[1];
        float d = (float) Math.hypot(dx, dy);
        if (d < SAMPLE) {
            return;
        }
        float w = SAMPLE / (m.sigma * 2.5066f);   // a long ridge comes out about 1 high
        if (m.firstPeak) {
            m.firstPeak = false;
            float[] f = m.pts.get(0);
            splat(m, f[0], f[1], w - 1f, m.own, m.sigma);
            f[2] = w;
            touched(m, f[0], f[1]);
        }
        int n = (int) (d / SAMPLE);
        for (int i = 1; i <= n; i++) {
            addSample(m, last[0] + dx * i / n, last[1] + dy * i / n, w);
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

    private void addSample(Map m, float x, float y, float w) {
        m.pts.add(new float[]{x, y, w});
        if (!covers(m, x, y)) {
            regrid(m);    // splats every sample, this one included
        } else {
            splat(m, x, y, w, m.own, m.sigma);
        }
        touched(m, x, y);
    }

    /** a hill changed at (x, y): every map whose grid it reaches works that patch out again */
    private void touched(Map m, float x, float y) {
        float r = REACH * m.sigma;
        changed(x - r, y - r, x + r, y + r);
    }

    private void changed(float x0, float y0, float x1, float y1) {
        for (Map o : maps) {
            if (o.present && o.own != null && o.wx0() <= x1 && x0 <= o.wx1() && o.wy0() <= y1 && y0 <= o.wy1()) {
                o.dirty(x0, y0, x1, y1);
            }
        }
    }

    // ---------------------------------------------------------- The field

    private boolean covers(Map m, float x, float y) {
        if (m.own == null) {
            return false;
        }
        float r = REACH * m.sigma;
        int ax = (int) Math.floor((x - r) / m.cell), bx = (int) Math.ceil((x + r) / m.cell);
        int ay = (int) Math.floor((y - r) / m.cell), by = (int) Math.ceil((y + r) / m.cell);
        int[] c = clip(m.cell, ax, ay, bx, by);
        return c[0] >= m.gx0 && c[1] >= m.gy0 && c[2] < m.gx0 + m.gw && c[3] < m.gy0 + m.gh;
    }

    /** a lattice rectangle clipped to the canvas (plus a cell) */
    private int[] clip(float cell, int ax, int ay, int bx, int by) {
        int mx = (int) Math.ceil(canvas.getWidth() / cell) + 1, my = (int) Math.ceil(canvas.getHeight() / cell) + 1;
        return new int[]{Math.max(-1, ax), Math.max(-1, ay), Math.min(mx, bx), Math.min(my, by)};
    }

    /** (Re)build a map's grid around all its samples, with room to grow */
    private void regrid(Map m) {
        float r = REACH * m.sigma;
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (float[] p : m.pts) {
            minX = Math.min(minX, p[0]);
            minY = Math.min(minY, p[1]);
            maxX = Math.max(maxX, p[0]);
            maxY = Math.max(maxY, p[1]);
        }
        float cell = m.cell;
        int pad = drawing == m ? 12 : 1;
        int[] c = clip(cell, (int) Math.floor((minX - r) / cell) - pad, (int) Math.floor((minY - r) / cell) - pad,
                (int) Math.ceil((maxX + r) / cell) + pad, (int) Math.ceil((maxY + r) / cell) + pad);
        int gw = Math.max(2, c[2] - c[0] + 1), gh = Math.max(2, c[3] - c[1] + 1);
        if ((long) gw * gh > MAX_GRID) {
            // a huge drawing: keep the pad small rather than refusing
            c = clip(cell, (int) Math.floor((minX - r) / cell), (int) Math.floor((minY - r) / cell),
                    (int) Math.ceil((maxX + r) / cell), (int) Math.ceil((maxY + r) / cell));
            gw = Math.max(2, c[2] - c[0] + 1);
            gh = Math.max(2, c[3] - c[1] + 1);
        }
        m.gx0 = c[0];
        m.gy0 = c[1];
        m.gw = gw;
        m.gh = gh;
        int n = gw * gh;
        m.own = new float[n];
        m.terr = new float[n];
        m.noise = new float[n];
        m.base = new float[n];
        m.v = new float[n];
        m.mine = new boolean[n];
        m.mix = new int[n];
        for (float[] p : m.pts) {
            splat(m, p[0], p[1], p[2], m.own, m.sigma);
        }
        splatTerrain(m);
        float scale = 1f / Math.max(30f, m.sigma * 1.6f);
        for (int j = 0; j < gh; j++) {
            for (int i = 0; i < gw; i++) {
                float x = (m.gx0 + i) * cell, y = (m.gy0 + j) * cell;
                m.noise[j * gw + i] = 0.7f * valueNoise(x * scale, y * scale) + 0.3f * valueNoise(x * scale * 2.7f + 31.7f, y * scale * 2.7f - 12.1f);
            }
        }
        m.dirtyAll = true;
    }

    /** Other strokes lift the land: one fixed hill width for every map, so neighbours agree */
    private void splatTerrain(Map m) {
        java.util.Arrays.fill(m.terr, 0f);
        float ts = TERRAIN_SIGMA, tw = 8f / (ts * 2.5066f) * 0.8f, cell = m.cell;
        float x0 = m.gx0 * cell, y0 = m.gy0 * cell, x1 = (m.gx0 + m.gw) * cell, y1 = (m.gy0 + m.gh) * cell, tr = REACH * ts;
        for (float[] f : foreign) {
            if (f[0] > x0 - tr && f[0] < x1 + tr && f[1] > y0 - tr && f[1] < y1 + tr) {
                splat(m, f[0], f[1], tw, m.terr, ts);
            }
        }
    }

    private void regridAll() {
        float cell = cellSize();
        for (Map m : maps) {
            m.cell = cell;
            regrid(m);
        }
        renderAll = true;
    }

    /** Add a gaussian hill at (x, y) to a grid */
    private static void splat(Map m, float x, float y, float w, float[] into, float sigma) {
        float cell = m.cell, r = REACH * sigma, inv = 1f / (sigma * sigma);
        int ax = Math.max(0, (int) Math.floor((x - r) / cell) - m.gx0), bx = Math.min(m.gw - 1, (int) Math.ceil((x + r) / cell) - m.gx0);
        int ay = Math.max(0, (int) Math.floor((y - r) / cell) - m.gy0), by = Math.min(m.gh - 1, (int) Math.ceil((y + r) / cell) - m.gy0);
        for (int j = ay; j <= by; j++) {
            float dy = (m.gy0 + j) * cell - y;
            int row = j * m.gw;
            for (int i = ax; i <= bx; i++) {
                float dx = (m.gx0 + i) * cell - x;
                float u = (dx * dx + dy * dy) * inv;
                if (u < 16f) {
                    into[row + i] += w * EXP[(int) (u * 64f)];
                }
            }
        }
    }

    /** smooth value noise in -1..1, the same everywhere for every map */
    private static float valueNoise(float x, float y) {
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y);
        float fx = x - xi, fy = y - yi;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        float a = hash(xi, yi), b = hash(xi + 1, yi), c = hash(xi, yi + 1), d = hash(xi + 1, yi + 1);
        return (a + (b - a) * fx) + ((c + (d - c) * fx) - (a + (b - a) * fx)) * fy;
    }

    private static float hash(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xffff) / 32767.5f - 1f;
    }

    /** Points on every other brush's strokes: they lift the land. True if they changed */
    private boolean sampleForeign() {
        IdentityHashMap<AlcShape, Boolean> mine = new IdentityHashMap<AlcShape, Boolean>();
        for (Map m : maps) {
            for (int s = 0; s < STEPS; s++) {
                mine.put(m.minors[s], Boolean.TRUE);
                mine.put(m.majors[s], Boolean.TRUE);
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
                    foreign.add(new float[]{c[0], c[1]});
                    lx = c[0];
                    ly = c[1];
                }
                pi.next();
            }
        }
        long sig = foreign.size();
        for (float[] f : foreign) {
            sig = sig * 31 + Float.floatToIntBits(f[0]) * 17 + Float.floatToIntBits(f[1]);
        }
        boolean changed = sig != foreignSig;
        foreignSig = sig;
        return changed;
    }

    /**
     * Height before the music: own hill + the hills of overlapping maps + terrain, and who
     * draws where (the highest own hill; ties go to the older map). Only the dirty part is
     * worked out again; the list of cells to draw is then rebuilt.
     */
    private void buildBase(Map m) {
        List<Map> near = new ArrayList<Map>();
        for (Map o : maps) {
            if (o != m && o.present && o.own != null && m.overlaps(o)) {
                near.add(o);
            }
        }
        float tw = terrain / 100f;
        // Blend: hill heights to the power p weigh the colours (1 = wide fade, higher = quicker)
        float bf = blend / 100f, pw = 1f + 12f * (1f - bf) * (1f - bf);
        int ownArgb = (m.alpha << 24) | m.rgb;
        int i0 = 0, j0 = 0, i1 = m.gw - 1, j1 = m.gh - 1;
        if (!m.dirtyAll) {
            i0 = Math.max(0, (int) Math.floor(m.rx0 / m.cell) - m.gx0);
            j0 = Math.max(0, (int) Math.floor(m.ry0 / m.cell) - m.gy0);
            i1 = Math.min(m.gw - 1, (int) Math.ceil(m.rx1 / m.cell) - m.gx0);
            j1 = Math.min(m.gh - 1, (int) Math.ceil(m.ry1 / m.cell) - m.gy0);
        }
        for (int j = j0; j <= j1; j++) {
            for (int i = i0; i <= i1; i++) {
                int k = j * m.gw + i;
                float own = m.own[k], sum = 0;
                boolean mine = own > 0;
                float wt = 0, ca = 0, cr = 0, cg = 0, cb = 0;
                if (blend > 0 && own > 0) {
                    wt = (float) Math.pow(own, pw);
                    ca = wt * m.alpha;
                    cr = wt * (m.rgb >> 16 & 255);
                    cg = wt * (m.rgb >> 8 & 255);
                    cb = wt * (m.rgb & 255);
                }
                for (Map o : near) {
                    float h = o.ownAt(m.gx0 + i, m.gy0 + j);
                    sum += h;
                    if (h > own || (h == own && h > 0 && o.id < m.id)) {
                        mine = false;
                    }
                    if (wt > 0 && h > 0) {
                        float w = (float) Math.pow(h, pw);
                        wt += w;
                        ca += w * o.alpha;
                        cr += w * (o.rgb >> 16 & 255);
                        cg += w * (o.rgb >> 8 & 255);
                        cb += w * (o.rgb & 255);
                    }
                }
                m.mix[k] = wt > 0 && wt < Float.POSITIVE_INFINITY
                        ? (Math.round(ca / wt) << 24) | (Math.round(cr / wt) << 16) | (Math.round(cg / wt) << 8) | Math.round(cb / wt)
                        : ownArgb;
                float land = own + sum;
                m.base[k] = land + tw * m.terr[k] * Math.min(1f, land * 3f);
                m.mine[k] = mine;
            }
        }
        m.dirtyAll = false;
        m.rx0 = Float.NaN;
        // the cells to draw, and the points they need
        int gw = m.gw, nc = 0;
        if (m.cells.length < (gw - 1) * (m.gh - 1)) {
            m.cells = new int[(gw - 1) * (m.gh - 1)];
        }
        boolean[] needs = new boolean[gw * m.gh];
        float[] b = m.base;
        for (int j = 0; j < m.gh - 1; j++) {
            for (int i = 0; i < gw - 1; i++) {
                int k = j * gw + i;
                if (m.mine[k] && Math.max(Math.max(b[k], b[k + 1]), Math.max(b[k + gw], b[k + gw + 1])) >= MIN_BASE) {
                    m.cells[nc++] = k;
                    needs[k] = needs[k + 1] = needs[k + gw] = needs[k + gw + 1] = true;
                }
            }
        }
        m.nCells = nc;
        pickSteps(m);
        int nn = 0;
        for (boolean x : needs) {
            if (x) {
                nn++;
            }
        }
        if (m.need.length < nn) {
            m.need = new int[nn];
        }
        nn = 0;
        for (int k = 0; k < needs.length; k++) {
            if (needs[k]) {
                m.need[nn++] = k;
            }
        }
        m.nNeed = nn;
    }

    // ---------------------------------------------------------- Animation

    private void animate() {
        long now = AlcTime.ms();
        float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        int k = audio.getKickCount();
        boolean kick = k != lastKick;
        lastKick = k;
        bassEnv = Math.max(audio.getBass(), bassEnv * (float) Math.exp(-dt * 5));
        changeEnv = Math.max(audio.getFlux(), changeEnv * (float) Math.exp(-dt * 3));
        // rings move out: Flow drifts, a kick jumps (eased)
        phaseTarget += dt * flow / 100f * 0.8f;
        if (kick && pulse > 0) {
            phaseTarget += pulse / 100f * 0.6f;
        }
        phase += (phaseTarget - phase) * Math.min(1f, dt * 9f);
        if (phase > 1000f) {   // keep the numbers small; a multiple of 5 keeps the index lines
            phase -= 1000f;
            phaseTarget -= 1000f;
            lastPhase = Float.NaN;
        }
        if (undone.none(maps)) {
            return;
        }
        // undone or pushed out by the layer limit: the land it held goes to its neighbours; redone: it takes it back
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        for (Map m : maps) {
            boolean here = m == drawing || on.containsKey(m.minor);
            if (here != m.present && m.own != null) {
                m.present = here;
                m.dirtyAll = true;
                changed(m.wx0(), m.wy0(), m.wx1(), m.wy1());
            }
        }
        float scale = 1f + rise / 100f * 1.3f * bassEnv;
        float ra = rough / 100f * 0.45f * (1f + 2f * changeEnv);
        boolean moved = Math.abs(scale - lastScale) > 0.002f || Math.abs(ra - lastRough) > 0.002f
                || Float.isNaN(lastPhase) || Math.abs(phase - lastPhase) > 0.001f || lines != lastLines;
        boolean any = false;
        for (Map m : maps) {
            if (m.own == null || !m.present) {
                continue;
            }
            boolean rebuilt = m.dirtyAll || !Float.isNaN(m.rx0);
            if (rebuilt) {
                buildBase(m);   // frozen maps too, so they give up land they no longer own
            }
            if (rebuilt || (moved && m.live) || renderAll) {
                render(m, scale, ra);
                any = true;
            }
        }
        renderAll = false;
        lastScale = scale;
        lastRough = ra;
        lastPhase = phase;
        lastLines = lines;
        if (any) {
            canvas.requestRedraw();
        }
    }

    /** Trace the contour lines of one map (marching squares on its own cells) */
    private void render(Map m, float scale, float ra) {
        float[] v = m.v;
        int[] need = m.need;
        for (int t = 0; t < m.nNeed; t++) {
            int i = need[t];
            v[i] = m.base[i] * (1f + ra * m.noise[i]) * scale;
        }
        float sp = 1f / (lines + 1);
        GeneralPath[] minor = new GeneralPath[STEPS], major = new GeneralPath[STEPS];
        for (int s = 0; s < STEPS; s++) {
            minor[s] = new GeneralPath();
            major[s] = new GeneralPath();
        }
        byte[] step = m.step;
        float cell = m.cell;
        int[] cells = m.cells;
        for (int t = 0; t < m.nCells; t++) {
            int k = cells[t];
            {
                int i = k % m.gw, j = k / m.gw;
                float a = v[k], b = v[k + 1], c = v[k + m.gw + 1], d = v[k + m.gw];
                float lo = Math.min(Math.min(a, b), Math.min(c, d)), hi = Math.max(Math.max(a, b), Math.max(c, d));
                if (hi < sp * 0.5f) {
                    continue;
                }
                // line number q sits at height (q - phase) * sp
                int q0 = (int) Math.ceil(lo / sp + phase), q1 = (int) Math.floor(hi / sp + phase);
                for (int q = q0; q <= q1; q++) {
                    float level = (q - phase) * sp;
                    if (level < sp * 0.5f || level <= lo || level >= hi) {
                        continue;
                    }
                    float x0 = (m.gx0 + i) * cell, y0 = (m.gy0 + j) * cell;
                    int st = step[t];
                    cellLines(((q % 5) + 5) % 5 == 0 ? major[st] : minor[st], level, a, b, c, d, x0, y0, cell);
                }
            }
        }
        for (int s = 0; s < STEPS; s++) {
            m.minors[s].setPath(minor[s]);
            m.majors[s].setPath(major[s]);
            if (m.minors[s].getLineWidth() != width) {
                m.minors[s].setLineWidth(width);
                m.majors[s].setLineWidth(width + 1);
            }
        }
    }

    /**
     * Each drawn cell's colour (the mix at its corners) goes to one of the map's colour steps:
     * step 0 is the stroke's own colour, the others are picked farthest-first from the colours
     * the land needs, so a fade gets evenly spaced steps from end to end.
     */
    private void pickSteps(Map m) {
        int nc = m.nCells, gw = m.gw;
        if (m.step.length < nc) {
            m.step = new byte[Math.max(nc, m.cells.length)];
        }
        int[] col = new int[nc];
        int[] mix = m.mix;
        for (int t = 0; t < nc; t++) {
            int k = m.cells[t];
            col[t] = avg4(mix[k], mix[k + 1], mix[k + gw], mix[k + gw + 1]);
        }
        int[] centre = new int[STEPS];
        centre[0] = (m.alpha << 24) | m.rgb;
        int n = 1;
        int[] best = new int[nc];   // distance to the nearest step so far
        for (int t = 0; t < nc; t++) {
            best[t] = dist(col[t], centre[0]);
        }
        while (n < STEPS) {
            int far = -1, fd = 6;   // steps closer than this are not worth a shape
            for (int t = 0; t < nc; t++) {
                if (best[t] > fd) {
                    fd = best[t];
                    far = t;
                }
            }
            if (far < 0) {
                break;
            }
            centre[n] = col[far];
            for (int t = 0; t < nc; t++) {
                best[t] = Math.min(best[t], dist(col[t], centre[n]));
            }
            n++;
        }
        for (int t = 0; t < nc; t++) {
            int bs = 0, bd = Integer.MAX_VALUE;
            for (int s = 0; s < n; s++) {
                int d = dist(col[t], centre[s]);
                if (d < bd) {
                    bd = d;
                    bs = s;
                }
            }
            m.step[t] = (byte) bs;
        }
        for (int s = 0; s < n; s++) {
            int a = centre[s] >>> 24;
            Color c = new Color(centre[s] & 0xFFFFFF);
            for (AlcShape sh : new AlcShape[]{m.minors[s], m.majors[s]}) {
                sh.setAlpha(a);
                sh.setColor(c);
            }
        }
    }

    private static int avg4(int p, int q, int r, int s) {
        int out = 0;
        for (int sh = 0; sh <= 24; sh += 8) {
            out |= ((((p >>> sh) & 255) + ((q >>> sh) & 255) + ((r >>> sh) & 255) + ((s >>> sh) & 255) + 2) / 4) << sh;
        }
        return out;
    }

    private static int dist(int p, int q) {
        int d = 0;
        for (int sh = 0; sh <= 24; sh += 8) {
            d += Math.abs(((p >>> sh) & 255) - ((q >>> sh) & 255));
        }
        return d;
    }

    /** a(x0,y0) b(x1,y0) c(x1,y1) d(x0,y1); edges 0 ab, 1 bc, 2 dc, 3 ad */
    private static void cellLines(GeneralPath p, float l, float a, float b, float c, float d, float x0, float y0, float s) {
        int idx = (a > l ? 1 : 0) | (b > l ? 2 : 0) | (c > l ? 4 : 0) | (d > l ? 8 : 0);
        switch (idx) {
            case 1: case 14: seg(p, 3, 0, l, a, b, c, d, x0, y0, s); break;
            case 2: case 13: seg(p, 0, 1, l, a, b, c, d, x0, y0, s); break;
            case 3: case 12: seg(p, 3, 1, l, a, b, c, d, x0, y0, s); break;
            case 4: case 11: seg(p, 1, 2, l, a, b, c, d, x0, y0, s); break;
            case 6: case 9: seg(p, 0, 2, l, a, b, c, d, x0, y0, s); break;
            case 7: case 8: seg(p, 2, 3, l, a, b, c, d, x0, y0, s); break;
            case 5:
                if ((a + b + c + d) * 0.25f > l) {
                    seg(p, 0, 1, l, a, b, c, d, x0, y0, s);
                    seg(p, 2, 3, l, a, b, c, d, x0, y0, s);
                } else {
                    seg(p, 3, 0, l, a, b, c, d, x0, y0, s);
                    seg(p, 1, 2, l, a, b, c, d, x0, y0, s);
                }
                break;
            case 10:
                if ((a + b + c + d) * 0.25f > l) {
                    seg(p, 3, 0, l, a, b, c, d, x0, y0, s);
                    seg(p, 1, 2, l, a, b, c, d, x0, y0, s);
                } else {
                    seg(p, 0, 1, l, a, b, c, d, x0, y0, s);
                    seg(p, 2, 3, l, a, b, c, d, x0, y0, s);
                }
                break;
            default:
        }
    }

    private static void seg(GeneralPath p, int e1, int e2, float l, float a, float b, float c, float d, float x0, float y0, float s) {
        float[] q = edge(e1, l, a, b, c, d, x0, y0, s), r = edge(e2, l, a, b, c, d, x0, y0, s);
        p.moveTo(q[0], q[1]);
        p.lineTo(r[0], r[1]);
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
