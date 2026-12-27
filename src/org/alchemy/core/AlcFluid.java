/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Copyright (c) 2007-2010 Karl D.D. Willis
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 *
 *  Alchemy is distributed in the hope that it will be useful,
 *  but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  GNU General Public License for more details.
 *
 *  You should have received a copy of the GNU General Public License
 *  along with Alchemy.  If not, see <http://www.gnu.org/licenses/>.
 */
package org.alchemy.core;

/**
 * The canvas fluid: one fluid shared by the whole canvas, on a coarse grid. Pens stir it, strokes
 * float in it (AlcFlow source FLUID), and it calms when left alone.
 * <p>
 * Each step follows Jos Stam's stable fluids (<i>The Art of Fluid Animation</i>, ch. 8: add
 * forces, diffuse, advect, project) with the canvas edge as his boundary step, and puts back the
 * small curls a coarse grid smooths away with vorticity confinement (Bridson, <i>Fluid Simulation
 * for Computer Graphics</i>, 11.2). Velocities are in pixels a second. The fluid is invisible:
 * only the strokes floating in it show it, and the output stays vector. Pure maths: no Swing.
 */
public final class AlcFluid {

    /** cells across the canvas: Coarse, Medium, Fine (Settings > Canvas Fluid) */
    public static final int[] CELLS = {48, 96, 160};
    public static final int COARSE = 0, MEDIUM = 1, FINE = 2;
    public static final String[] QUALITY = {"Coarse", "Medium", "Fine"};
    private static final java.util.prefs.Preferences PREFS = java.util.prefs.Preferences.userRoot().node("org/alchemy/fluid");
    /** the fluid in use, and whether it is stepping (for the performance report) */
    public static volatile AlcFluid current;
    public static volatile boolean awake;
    /** the canvas fluid's cost a frame, ms, smoothed (stepping it and the strokes in it) */
    public static volatile double frameMs;
    /** one step, in ms (the strokes floating in it step twice as often, reading it as it is) */
    public static final double STEP_MS = 1000.0 / 60;
    /** below this many px a second everywhere, it counts as still */
    public static final float STILL = 0.5f;
    /**
     * solver passes. Stam uses 20 for the pressure from zero each time; here the pressure starts
     * from the last step's (it changes little in 1/60 s), so fewer passes reach the same place.
     */
    private static final int PROJECT_PASSES = 12, DIFFUSE_PASSES = 6;

    public final int nx, ny;
    /** the size of a cell, px */
    public final float cell;
    /** Curl, 0..100: how much of the small swirling is put back */
    public float curl = 40;
    /** Thickness, 0..100: thin like smoke .. thick like honey (slows sooner, smooths more) */
    public float thickness = 20;
    /** the canvas edge is a wall (off: the fluid flows out freely) */
    public boolean edge = true;
    /** steps taken (a fluid nobody uses takes none) */
    public long steps;

    private final int sw;
    /** Walls: Shapes - wall cells, by the fluid's own index (null: none) */
    private boolean[] solidCells;
    /**
     * Moving walls (times Push), px/s, null when still: how fast the wall face on each side of a
     * water cell moves (right, left, below, above; + right / down)
     */
    private float[] faceR, faceL, faceD, faceT;
    /** moving walls: each cell's container (0: none), and how many containers */
    private int[] regionCells;
    private int regions;
    /**
     * Pulse: the divergence each open cell should have, 1/s (+ fluid flows out of it, - in), by the
     * fluid's own index; null: none. And each cell's container from the walls (still or moving, for
     * balancing it; null without walls) and how many.
     */
    private float[] src;
    private int[] srcRegion;
    private int srcRegions;
    private float[] u, v, u0, v0;
    private final float[] fu, fv, p, div, w;
    private final float width, height;

    public AlcFluid(int width, int height, int across) {
        this.width = Math.max(1, width);
        this.height = Math.max(1, height);
        nx = Math.max(8, across);
        cell = this.width / nx;
        ny = Math.max(8, Math.round(this.height / cell));
        sw = nx + 2;
        int size = sw * (ny + 2);
        u = new float[size];
        v = new float[size];
        u0 = new float[size];
        v0 = new float[size];
        fu = new float[size];
        fv = new float[size];
        p = new float[size];
        div = new float[size];
        w = new float[size];
    }

    /** Settings > Canvas Fluid: Coarse, Medium (at first) or Fine */
    public static int quality() {
        int q = PREFS.getInt("quality", MEDIUM);
        return q < COARSE || q > FINE ? MEDIUM : q;
    }

    public static void setQuality(int q) {
        PREFS.putInt("quality", Math.max(COARSE, Math.min(FINE, q)));
        AlcWindowMemory.flushSoon();
    }

    /** cells across the canvas at the chosen quality */
    public static int across() {
        return CELLS[quality()];
    }

    /** a quality by name (coarse, medium, fine; any case), or -1 */
    public static int byName(String s) {
        for (int i = 0; i < QUALITY.length; i++) {
            if (QUALITY[i].equalsIgnoreCase(s == null ? "" : s.trim())) {
                return i;
            }
        }
        return -1;
    }

    private int ix(int i, int j) {
        return i + sw * j;
    }

    /**
     * The pen stirs: the fluid near (x, y) is drawn towards the pen's velocity (vx, vy, px/s), by
     * up to amount (0..1) at the middle, falling off over radius px.
     */
    public void stir(float x, float y, float vx, float vy, float radius, float amount) {
        float r = Math.max(cell, radius);
        int ci = (int) (x / cell) + 1, cj = (int) (y / cell) + 1, reach = (int) Math.ceil(r * 1.5f / cell);
        for (int j = Math.max(1, cj - reach); j <= Math.min(ny, cj + reach); j++) {
            for (int i = Math.max(1, ci - reach); i <= Math.min(nx, ci + reach); i++) {
                float dx = (i - 0.5f) * cell - x, dy = (j - 0.5f) * cell - y;
                float k = Math.min(1, amount * (float) Math.exp(-(dx * dx + dy * dy) / (r * r)));
                if (k > 1e-4f) {
                    int c = ix(i, j);
                    u[c] += (vx - u[c]) * k;
                    v[c] += (vy - v[c]) * k;
                }
            }
        }
    }

    /** a push (px/s each second) near (x, y), falling off over radius px; used by the next step */
    public void force(float x, float y, float ax, float ay, float radius) {
        float r = Math.max(cell, radius);
        int ci = (int) (x / cell) + 1, cj = (int) (y / cell) + 1, reach = (int) Math.ceil(r * 1.5f / cell);
        int i0 = Math.max(1, ci - reach), i1 = Math.min(nx, ci + reach);
        int j0 = Math.max(1, cj - reach), j1 = Math.min(ny, cj + reach);
        if (i0 > i1 || j0 > j1) {
            return;
        }
        // the bell curve is a row's times a column's: exp(-(dx^2 + dy^2)/r^2) = exp(-dx^2/r^2) exp(-dy^2/r^2),
        // so a few dozen exp() calls instead of one for every cell (a stroke stirs at 12 places a step)
        float[] kx = new float[i1 - i0 + 1];
        for (int i = i0; i <= i1; i++) {
            float dx = (i - 0.5f) * cell - x;
            kx[i - i0] = (float) Math.exp(-(dx * dx) / (r * r));
        }
        for (int j = j0; j <= j1; j++) {
            float dy = (j - 0.5f) * cell - y;
            float ky = (float) Math.exp(-(dy * dy) / (r * r));
            if (ky <= 1e-4f) {
                continue;   // every cell of the row is fainter still
            }
            int row = ix(0, j);
            for (int i = i0; i <= i1; i++) {
                float k = kx[i - i0] * ky;
                if (k > 1e-4f) {
                    fu[row + i] += ax * k;
                    fv[row + i] += ay * k;
                }
            }
        }
    }

    /** the pushes waiting for the next step (fu or fv), for the tests */
    float[] pushes(boolean across) {
        return across ? fu : fv;
    }

    /** still walls (or walls whose motion doesn't push) */
    public void setWalls(AlcWalls w) {
        setWalls(w, 1);
    }

    /**
     * The walls (Bridson ch. 5): wall cells are solid, nothing flows into or out of them faster
     * than the wall itself moves. Moving walls (Bridson ch. 15's moving solids) carry their own
     * velocity, times push (Push 0..2): the water by a wall's face moves with it, and the pressure
     * solve spreads that, so a moving rock leaves a wake and a swelling box squeezes its water. A
     * map of another size (the canvas or the quality changed) is ignored. null: no walls.
     */
    public void setWalls(AlcWalls w, float push) {
        if (w == null || w.empty() || w.nx != nx || w.ny != ny) {
            solidCells = null;
            faceR = faceL = faceD = faceT = null;
            regionCells = null;
            srcRegion = null;
            srcRegions = 0;
            return;
        }
        boolean[] src = w.cells(), dst = new boolean[u.length];
        float[] wx = w.faceX(), wy = w.faceY();
        int[] wr = w.regions();
        boolean moving = w.moving() && push > 0;
        float[] fr = null, fl = null, fd = null, ft = null;
        int[] rc = null;
        if (moving) {
            fr = new float[u.length];
            fl = new float[u.length];
            fd = new float[u.length];
            ft = new float[u.length];
            rc = new int[u.length];
        }
        int most = 0, all = 0;
        int[] sr = new int[u.length];
        for (int j = 1; j <= ny; j++) {
            for (int i = 1; i <= nx; i++) {
                int s = (i - 1) + nx * (j - 1), c = ix(i, j);
                dst[c] = src[s];
                sr[c] = wr[s];
                all = Math.max(all, wr[s]);
                if (moving) {
                    fr[c] = i < nx ? wx[s] * push : 0;
                    fl[c] = i > 1 ? wx[s - 1] * push : 0;
                    fd[c] = j < ny ? wy[s] * push : 0;
                    ft[c] = j > 1 ? wy[s - nx] * push : 0;
                    rc[c] = wr[s];
                    most = Math.max(most, wr[s]);
                }
            }
        }
        solidCells = dst;
        faceR = fr;
        faceL = fl;
        faceD = fd;
        faceT = ft;
        regionCells = rc;
        regions = most;
        srcRegion = sr;
        srcRegions = all;
        zeroSolid();
    }

    /** wall cells move with the wall (still: not at all), and the fluid next to a wall doesn't flow into it faster than it moves */
    private void zeroSolid() {
        boolean[] sc = solidCells;
        if (sc == null) {
            return;
        }
        float[] fr = faceR, fl = faceL, fd = faceD, ft = faceT;
        for (int j = 1; j <= ny; j++) {
            for (int i = 1; i <= nx; i++) {
                int c = ix(i, j);
                if (sc[c]) {
                    u[c] = 0;
                    v[c] = 0;
                    continue;
                }
                // by a still wall the water mustn't flow into it, and may leave it; by a moving wall it
                // moves with the wall's face both ways (pushed when it comes on, following when it goes
                // back: water leaves no gap), or the push would be a ratchet that squeezes a pulsing box
                float r = fr == null ? 0 : fr[c], l = fl == null ? 0 : fl[c];
                float d = fd == null ? 0 : fd[c], t = ft == null ? 0 : ft[c];
                if (sc[c + 1] && (r != 0 ? true : u[c] > 0)) {
                    u[c] = r;
                }
                if (sc[c - 1] && (l != 0 ? true : u[c] < 0)) {
                    u[c] = l;
                }
                if (sc[c + sw] && (d != 0 ? true : v[c] > 0)) {
                    v[c] = d;
                }
                if (sc[c - sw] && (t != 0 ? true : v[c] < 0)) {
                    v[c] = t;
                }
            }
        }
    }

    /**
     * Pulse: perCell is the divergence each cell should have, 1/s (+ the fluid flows out there, -
     * in), nx * ny by (i - 1) + nx * (j - 1); kept until set again. The pressure solve makes the
     * flow spread from it. Water can't be squeezed: in a container, or the whole canvas when its
     * edge is a wall, what the map adds up to is taken back evenly across it. Wall cells carry
     * nothing. null, or a map of another size, clears it.
     */
    public void setSource(float[] perCell) {
        if (perCell == null || perCell.length != nx * ny) {
            src = null;
            return;
        }
        float[] s = new float[u.length];
        boolean any = false;
        for (int j = 1; j <= ny; j++) {
            for (int i = 1; i <= nx; i++) {
                float q = perCell[(i - 1) + nx * (j - 1)];
                s[ix(i, j)] = q;
                any |= q != 0;
            }
        }
        src = any ? s : null;
    }

    /** a Pulse source is set */
    public boolean hasSource() {
        return src != null;
    }

    /** the source in Stam's units (div is -h^2 x divergence), balanced in each container that can't drain */
    private void addSource(boolean[] sc, float h) {
        float[] s = src;
        if (s == null) {
            return;
        }
        int[] rc = srcRegion;
        int n = (rc == null ? 0 : srcRegions) + 1;
        double[] sum = new double[n];
        int[] count = new int[n];
        for (int j = 1; j <= ny; j++) {
            for (int i = 1; i <= nx; i++) {
                int c = ix(i, j);
                if (sc == null || !sc[c]) {
                    int r = rc == null ? 0 : rc[c];
                    sum[r] += s[c];
                    count[r]++;
                }
            }
        }
        for (int r = 0; r < n; r++) {
            sum[r] = count[r] == 0 || (r == 0 && !edge) ? 0 : sum[r] / count[r];
        }
        float k = h * h;
        for (int j = 1; j <= ny; j++) {
            for (int i = 1; i <= nx; i++) {
                int c = ix(i, j);
                if (sc == null || !sc[c]) {
                    div[c] += k * (float) (s[c] - sum[rc == null ? 0 : rc[c]]);
                }
            }
        }
    }

    /** the fastest motion in a wall cell (for tests: 0 for still walls) */
    public float solidSpeed() {
        boolean[] sc = solidCells;
        float m = 0;
        for (int c = 0; sc != null && c < sc.length; c++) {
            if (sc[c]) {
                m = Math.max(m, Math.abs(u[c]) + Math.abs(v[c]));
            }
        }
        return m;
    }

    /** one step of STEP_MS */
    public void step() {
        float dt = (float) (STEP_MS / 1000);
        int size = u.length;
        for (int c = 0; c < size; c++) {
            u[c] += fu[c] * dt;
            v[c] += fv[c] * dt;
            fu[c] = 0;
            fv[c] = 0;
        }
        if (settle() && src == null && faceR == null) {
            steps++;   // nothing moves and nothing pushes: calm water stays as it is
            return;
        }
        confine(dt);
        float th = Math.max(0, Math.min(100, thickness)) / 100f;
        // calming: thin fluid coasts, thick fluid stops quickly
        float damp = (float) Math.exp(-(0.25f + 3f * th) * dt);
        for (int c = 0; c < size; c++) {
            u[c] *= damp;
            v[c] *= damp;
        }
        if (th > 0) {
            float a = dt * 20f * th;   // the viscosity, in cells^2 a second
            float[] t = u0;
            u0 = u;
            u = t;
            t = v0;
            v0 = v;
            v = t;
            diffuse(1, u, u0, a);
            diffuse(2, v, v0, a);
            zeroSolid();
        }
        float[] t = u0;
        u0 = u;
        u = t;
        t = v0;
        v0 = v;
        v = t;
        advect(1, u, u0, u0, v0, dt);
        advect(2, v, v0, u0, v0, dt);
        zeroSolid();
        project();
        zeroSolid();
        steps++;
    }

    /** px/s: slower than this is still */
    private static final float SETTLED = 1e-5f;

    /**
     * What has all but stopped, stops. A fading speed halves for ever, and once such numbers are small enough
     * the processor is many times slower with them, in every step of water that looks perfectly calm.
     * @return true if none of it moves
     */
    private boolean settle() {
        boolean calm = true;
        for (int c = 0; c < u.length; c++) {
            if (Math.abs(u[c]) < SETTLED) {
                u[c] = 0;
            } else {
                calm = false;
            }
            if (Math.abs(v[c]) < SETTLED) {
                v[c] = 0;
            } else {
                calm = false;
            }
            if (Math.abs(p[c]) < SETTLED) {
                p[c] = 0;
            }
        }
        if (calm) {
            java.util.Arrays.fill(p, 0);
        }
        return calm;
    }

    /** vorticity confinement (Bridson 11.2): f = Curl * cell * (N x w), N towards stronger swirl */
    private void confine(float dt) {
        if (curl <= 0) {
            return;
        }
        float eps = Math.min(100, curl) / 100f * 2f;
        for (int j = 1; j <= ny; j++) {
            for (int i = 1; i <= nx; i++) {
                w[ix(i, j)] = ((v[ix(i + 1, j)] - v[ix(i - 1, j)]) - (u[ix(i, j + 1)] - u[ix(i, j - 1)])) / (2 * cell);
            }
        }
        for (int j = 2; j < ny; j++) {
            for (int i = 2; i < nx; i++) {
                float gx = (Math.abs(w[ix(i + 1, j)]) - Math.abs(w[ix(i - 1, j)])) / (2 * cell);
                float gy = (Math.abs(w[ix(i, j + 1)]) - Math.abs(w[ix(i, j - 1)])) / (2 * cell);
                float len = (float) Math.sqrt(gx * gx + gy * gy) + 1e-6f;
                float wc = w[ix(i, j)];
                int c = ix(i, j);
                u[c] += dt * eps * cell * (gy / len) * wc;
                v[c] -= dt * eps * cell * (gx / len) * wc;
            }
        }
    }

    private void diffuse(int b, float[] x, float[] x0, float a) {
        float k = 1 + 4 * a;
        for (int n = 0; n < DIFFUSE_PASSES; n++) {
            for (int j = 1; j <= ny; j++) {
                for (int i = 1; i <= nx; i++) {
                    int c = ix(i, j);
                    x[c] = (x0[c] + a * (x[c - 1] + x[c + 1] + x[c - sw] + x[c + sw])) / k;
                }
            }
            bound(b, x);
        }
    }

    private void advect(int b, float[] d, float[] d0, float[] uu, float[] vv, float dt) {
        float s = dt / cell;
        for (int j = 1; j <= ny; j++) {
            for (int i = 1; i <= nx; i++) {
                int c = ix(i, j);
                float x = i - s * uu[c], y = j - s * vv[c];
                x = Math.max(0.5f, Math.min(nx + 0.5f, x));
                y = Math.max(0.5f, Math.min(ny + 0.5f, y));
                int i0 = (int) x, j0 = (int) y;
                float s1 = x - i0, s0 = 1 - s1, t1 = y - j0, t0 = 1 - t1;
                d[c] = s0 * (t0 * d0[ix(i0, j0)] + t1 * d0[ix(i0, j0 + 1)]) + s1 * (t0 * d0[ix(i0 + 1, j0)] + t1 * d0[ix(i0 + 1, j0 + 1)]);
            }
        }
        bound(b, d);
    }

    /** make the flow divergence-free (Stam's project, with spacing in cells) */
    private void project() {
        float h = cell;
        boolean[] sc = solidCells;
        float[] fr = faceR, fl = faceL, fd = faceD, ft = faceT;
        for (int j = 1; j <= ny; j++) {
            for (int i = 1; i <= nx; i++) {
                int c = ix(i, j);
                float ur = u[c + 1], ul = u[c - 1], vd = v[c + sw], vt = v[c - sw];
                if (fr != null && !sc[c]) {
                    // a moving wall next door: its face's own speed on this side
                    if (sc[c + 1]) {
                        ur = fr[c];
                    }
                    if (sc[c - 1]) {
                        ul = fl[c];
                    }
                    if (sc[c + sw]) {
                        vd = fd[c];
                    }
                    if (sc[c - sw]) {
                        vt = ft[c];
                    }
                }
                div[c] = -0.5f * h * (ur - ul + vd - vt);
            }
        }
        addSource(sc, h);
        bound(0, div);
        boundP(p);
        balance(sc);
        for (int n = 0; n < PROJECT_PASSES; n++) {
            for (int j = 1; j <= ny; j++) {
                for (int i = 1; i <= nx; i++) {
                    int c = ix(i, j);
                    if (sc == null) {
                        p[c] = (div[c] + p[c - 1] + p[c + 1] + p[c - sw] + p[c + sw]) / 4;
                    } else if (!sc[c]) {
                        // a wall pushes back: no pressure difference across it (its neighbours' only)
                        float sum = 0;
                        int open = 0;
                        if (!sc[c - 1]) {
                            sum += p[c - 1];
                            open++;
                        }
                        if (!sc[c + 1]) {
                            sum += p[c + 1];
                            open++;
                        }
                        if (!sc[c - sw]) {
                            sum += p[c - sw];
                            open++;
                        }
                        if (!sc[c + sw]) {
                            sum += p[c + sw];
                            open++;
                        }
                        p[c] = open == 0 ? 0 : (div[c] + sum) / open;
                    }
                }
            }
            boundP(p);
        }
        for (int j = 1; j <= ny; j++) {
            for (int i = 1; i <= nx; i++) {
                int c = ix(i, j);
                if (sc == null) {
                    u[c] -= 0.5f * (p[c + 1] - p[c - 1]) / h;
                    v[c] -= 0.5f * (p[c + sw] - p[c - sw]) / h;
                } else if (!sc[c]) {
                    float pc = p[c];
                    u[c] -= 0.5f * ((sc[c + 1] ? pc : p[c + 1]) - (sc[c - 1] ? pc : p[c - 1])) / h;
                    v[c] -= 0.5f * ((sc[c + sw] ? pc : p[c + sw]) - (sc[c - sw] ? pc : p[c - sw])) / h;
                }
            }
        }
        bound(1, u);
        bound(2, v);
    }

    /**
     * Moving walls round a container (a box whose walls swell): water can't be squeezed, so the
     * container's water can't grow or shrink. What its walls push in, net, over the whole container
     * is taken out evenly across it (and so the open canvas when its edge is a wall), so the walls
     * slosh the water rather than pour it into a sink in the middle. Still walls push nothing.
     */
    private void balance(boolean[] sc) {
        int[] rc = regionCells;
        if (sc == null || rc == null) {
            return;
        }
        int n = regions + 1;
        double[] sum = new double[n];
        int[] count = new int[n];
        for (int j = 1; j <= ny; j++) {
            for (int i = 1; i <= nx; i++) {
                int c = ix(i, j);
                if (!sc[c]) {
                    sum[rc[c]] += div[c];
                    count[rc[c]]++;
                }
            }
        }
        for (int r = edge ? 0 : 1; r < n; r++) {
            sum[r] = count[r] == 0 ? 0 : sum[r] / count[r];
        }
        if (!edge) {
            sum[0] = 0;   // open to the canvas edge with the edge open: the water can go out
        }
        for (int j = 1; j <= ny; j++) {
            for (int i = 1; i <= nx; i++) {
                int c = ix(i, j);
                if (!sc[c]) {
                    div[c] -= (float) sum[rc[c]];
                }
            }
        }
    }

    /**
     * The border cells. With the edge as a wall (Stam's set_bnd) the motion across it is turned
     * back; without, the border copies its neighbour and the fluid flows out.
     */
    private void bound(int b, float[] x) {
        boolean wall = edge;
        for (int j = 1; j <= ny; j++) {
            x[ix(0, j)] = wall && b == 1 ? -x[ix(1, j)] : x[ix(1, j)];
            x[ix(nx + 1, j)] = wall && b == 1 ? -x[ix(nx, j)] : x[ix(nx, j)];
        }
        for (int i = 1; i <= nx; i++) {
            x[ix(i, 0)] = wall && b == 2 ? -x[ix(i, 1)] : x[ix(i, 1)];
            x[ix(i, ny + 1)] = wall && b == 2 ? -x[ix(i, ny)] : x[ix(i, ny)];
        }
        x[ix(0, 0)] = 0.5f * (x[ix(1, 0)] + x[ix(0, 1)]);
        x[ix(0, ny + 1)] = 0.5f * (x[ix(1, ny + 1)] + x[ix(0, ny)]);
        x[ix(nx + 1, 0)] = 0.5f * (x[ix(nx, 0)] + x[ix(nx + 1, 1)]);
        x[ix(nx + 1, ny + 1)] = 0.5f * (x[ix(nx, ny + 1)] + x[ix(nx + 1, ny)]);
    }

    /** the pressure's border: a wall pushes back (copy); an open edge has no pressure (0) */
    private void boundP(float[] x) {
        if (edge) {
            bound(0, x);
            return;
        }
        for (int j = 0; j <= ny + 1; j++) {
            x[ix(0, j)] = 0;
            x[ix(nx + 1, j)] = 0;
        }
        for (int i = 0; i <= nx + 1; i++) {
            x[ix(i, 0)] = 0;
            x[ix(i, ny + 1)] = 0;
        }
    }

    /** the velocity at (x, y), px/s (bilinear between cell middles; off the canvas: its nearest edge) */
    public void sample(float x, float y, float[] out) {
        float gx = Math.max(0.5f, Math.min(nx + 0.5f, x / cell + 0.5f));
        float gy = Math.max(0.5f, Math.min(ny + 0.5f, y / cell + 0.5f));
        if (Float.isNaN(gx) || Float.isNaN(gy)) {
            out[0] = 0;
            out[1] = 0;
            return;
        }
        int i0 = Math.min(nx, (int) gx), j0 = Math.min(ny, (int) gy);
        float s1 = gx - i0, s0 = 1 - s1, t1 = gy - j0, t0 = 1 - t1;
        int a = ix(i0, j0), b = ix(i0 + 1, j0), c = ix(i0, j0 + 1), d = ix(i0 + 1, j0 + 1);
        out[0] = s0 * (t0 * u[a] + t1 * u[c]) + s1 * (t0 * u[b] + t1 * u[d]);
        out[1] = s0 * (t0 * v[a] + t1 * v[c]) + s1 * (t0 * v[b] + t1 * v[d]);
    }

    /** calm water again */
    public void clear() {
        java.util.Arrays.fill(u, 0);
        java.util.Arrays.fill(v, 0);
        java.util.Arrays.fill(fu, 0);
        java.util.Arrays.fill(fv, 0);
        java.util.Arrays.fill(p, 0);
    }

    public boolean still() {
        return maxSpeed() < STILL;
    }

    public float maxSpeed() {
        float m = 0;
        for (int j = 1; j <= ny; j++) {
            for (int i = 1; i <= nx; i++) {
                int c = ix(i, j);
                m = Math.max(m, u[c] * u[c] + v[c] * v[c]);
            }
        }
        return (float) Math.sqrt(m);
    }

    /** the largest divergence, per second (for tests) */
    public float maxDivergence() {
        float m = 0;
        for (int j = 1; j <= ny; j++) {
            for (int i = 1; i <= nx; i++) {
                int c = ix(i, j);
                m = Math.max(m, Math.abs((u[c + 1] - u[c - 1] + v[c + sw] - v[c - sw]) / (2 * cell)));
            }
        }
        return m;
    }

    /** the total swirl, |curl| summed over the cells (for tests) */
    public float vorticity() {
        float t = 0;
        for (int j = 1; j <= ny; j++) {
            for (int i = 1; i <= nx; i++) {
                t += Math.abs(((v[ix(i + 1, j)] - v[ix(i - 1, j)]) - (u[ix(i, j + 1)] - u[ix(i, j - 1)])) / (2 * cell));
            }
        }
        return t;
    }

    public float width() {
        return width;
    }

    public float height() {
        return height;
    }
}
