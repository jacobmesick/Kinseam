/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Brush Lab Flow
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

/**
 * Brush Lab Flow, per stroke: after the pen lifts, the stroke's points drift in a flow field for
 * Flow time, then ease to a stop over Ease out. Only the points move, so the output stays vector.
 * <ul>
 * <li>Turbulence: the curl of fractal noise (Bridson, Fluid Simulation for Computer Graphics,
 * 11.3 Procedural Turbulence): it swirls, and being divergence-free it never bunches marks up.</li>
 * <li>Whirlpool: a 2D vortex blob (Bridson ch. 14, Vortex Methods) round the stroke's middle.</li>
 * <li>Rise: lifts like smoke (Bridson ch. 6, buoyancy), with a little turbulence so it wavers.</li>
 * </ul>
 * Time runs in fixed steps of 1/120 s on Kinseam's clock, so a stroke flows the same way however
 * the frames come: live, in a replay or in a rendered video. Pure maths: no Swing.
 */
public final class AlcFlow {

    public static final String[] SOURCES = {"off", "turbulence", "whirlpool", "rise", "fluid"};
    /** FLUID: the canvas fluid (AlcFluid), shared by the whole canvas, which the pen stirs */
    public static final int OFF = 0, TURBULENCE = 1, WHIRLPOOL = 2, RISE = 3, FLUID = 4;
    /** Walls: none, or the edge of the canvas (drawn shapes come later) */
    public static final String[] WALLS = {"off", "edge", "shapes", "both"};
    /** one step of the flow, in ms */
    public static final double STEP_MS = 1000.0 / 120;
    /** Flow time at or past this many seconds: it never stops */
    public static final float NEVER = 60;
    /** neighbouring points of a flowing stroke stay this close, px: it stretches like a thread, never into long straight gaps */
    public static final float MAX_GAP = 8;
    private static final int THREAD_PASSES = 6;
    /** the most steps one advance catches up (a longer gap is skipped over, not replayed) */
    private static final int MAX_STEPS = 600;
    /** how fast a bounce off a wall dies away, in seconds */
    private static final float KICK_FADE = 0.2f;
    /** the wander limit starts slowing a point at this share of it */
    private static final float SOFT = 0.6f;

    private AlcFlow() {
    }

    /** What a stroke flows with: taken when the pen lifts (Strength may be wired Live and change) */
    public static final class Params {

        public int source;
        /** px per second */
        public float strength;
        /** the size of a swirl, px */
        public float size = 120;
        /** layers of smaller swirls, 1..4 */
        public float detail = 2;
        /** how fast the swirls themselves change, 0..100 */
        public float change;
        /** seconds at full strength (NEVER or more: for ever), then seconds slowing to a stop */
        public float flowTime = 3, easeOut = 2;
        /** 0: slides along a wall; 100: bounces straight back */
        public float bounce;
        public boolean edge;
        /** the canvas */
        public float w, h;
        public long seed;
        /** the stroke's middle (the whirlpool turns round it) */
        public float cx, cy;
        /** Walls: Shapes - the shapes already on the canvas as walls (null: none) */
        public AlcWalls walls;
        /** Canvas fluid: the shared fluid it floats in (null: none yet, nothing moves) */
        public AlcFluid fluid;
        /** Canvas fluid: Curl, Thickness (the shared fluid takes the newest stroke's), Stir */
        public float curl = 40, thickness = 20, stir = 100;
    }

    /** 1 at full strength, easing smoothly to 0 over Ease out after Flow time; 0 once stopped */
    public static float ease(double tSec, float flowTime, float easeOut) {
        if (flowTime >= NEVER || tSec < flowTime) {
            return 1;
        }
        if (easeOut <= 0) {
            return 0;
        }
        double u = (tSec - flowTime) / easeOut;
        if (u >= 1) {
            return 0;
        }
        return (float) (1 - u * u * (3 - 2 * u));
    }

    /** The flow's velocity at (x, y), t seconds after the pen lifted, in px per second */
    public static void velocity(Params p, float x, float y, double tSec, float[] out) {
        out[0] = 0;
        out[1] = 0;
        if (p.source == TURBULENCE) {
            curl(p, x, y, tSec, Math.max(1, Math.min(4, Math.round(p.detail))), p.strength, out);
        } else if (p.source == WHIRLPOOL) {
            float rx = x - p.cx, ry = y - p.cy;
            double r = Math.hypot(rx, ry);
            if (r < 1e-6) {
                return;
            }
            double q = r / Math.max(1, p.size);
            double speed = p.strength * 1.6 * (1 - Math.exp(-q * q)) / q;
            double dir = ((p.seed >>> 3) & 1) == 0 ? 1 : -1;
            out[0] = (float) (-ry / r * speed * dir);
            out[1] = (float) (rx / r * speed * dir);
        } else if (p.source == FLUID) {
            if (p.fluid != null) {
                p.fluid.sample(x, y, out);
            }
        } else if (p.source == RISE) {
            // smoke: lifted, and wavering (Detail adds small swirls inside the big ones, as for Turbulence)
            curl(p, x, y, tSec, Math.max(1, Math.min(4, Math.round(p.detail))), p.strength * 0.6f, out);
            out[1] -= p.strength;
        }
    }

    /** The curl of fractal noise: u = d(psi)/dy, v = -d(psi)/dx (adds to out) */
    private static void curl(Params p, float x, float y, double tSec, int octaves, float strength, float[] out) {
        double size = Math.max(4, p.size);
        double z = tSec * p.change / 30.0;
        double ox = ((p.seed * 2654435761L) & 1023) + 0.37, oy = ((p.seed * 40503L) & 1023) + 0.71;
        double u = 0, v = 0;
        double amp = 1;
        for (int o = 0; o < octaves; o++) {
            double f = (1 << o) / size;
            double X = x * f + ox + o * 17.3, Y = y * f + oy + o * 31.7, Z = z * (1 << o) + o * 7.1;
            double e = 1e-3;
            // psi_o = strength * amp * noise / f: its slope is strength * amp * noise'
            double dy = (noise(X, Y + e, Z) - noise(X, Y - e, Z)) / (2 * e);
            double dx = (noise(X + e, Y, Z) - noise(X - e, Y, Z)) / (2 * e);
            u += amp * dy;
            v -= amp * dx;
            amp *= 0.5;
        }
        out[0] += (float) (u * strength);
        out[1] += (float) (v * strength);
    }

    // ---------------------------------------------------------------- the moving stroke

    /** A flowing stroke: how far each point has moved from where it was drawn */
    public static final class State {

        final float[] bx, by;
        public final float[] dx, dy;
        final float[] kx, ky;
        final boolean[] held;
        final int n;
        /** the points the flow is worked out at (the rest are in between) and how far along each point is */
        final int[] samples;
        /** Walls: Shapes - held out of the walls (a point drawn inside a wall is free until it gets out); made when walls first come */
        boolean[] wallHeld;
        final float[] arc;
        /** ms since the pen lifted */
        public double ms;
        public boolean done;

        public State(float[] xs, float[] ys, int n, Params p) {
            this.n = n;
            bx = java.util.Arrays.copyOf(xs, n);
            by = java.util.Arrays.copyOf(ys, n);
            dx = new float[n];
            dy = new float[n];
            kx = new float[n];
            ky = new float[n];
            held = new boolean[n];
            for (int i = 0; i < n; i++) {
                held[i] = inside(p, bx[i], by[i]);
            }
            arc = new float[n];
            for (int i = 1; i < n; i++) {
                arc[i] = arc[i - 1] + (float) Math.hypot(bx[i] - bx[i - 1], by[i] - by[i - 1]);
            }
            // the finest swirl decides how close together the flow is worked out (points are far closer)
            int oct = p.source == TURBULENCE || p.source == RISE ? Math.max(1, Math.min(4, Math.round(p.detail))) : 1;
            // the canvas fluid stretches strokes into long threads, so it is read at every point (a cheap
            // lookup): read sparsely, a stretched stretch between two readings goes straight
            float spacing = p.source == FLUID ? 0 : Math.max(2, Math.max(4, p.size) / (1 << (oct - 1)) / 8f);
            java.util.List<Integer> s = new java.util.ArrayList<Integer>();
            float next = 0;
            for (int i = 0; i < n; i++) {
                if (i == 0 || i == n - 1 || arc[i] >= next) {
                    s.add(i);
                    next = arc[i] + spacing;
                }
            }
            samples = new int[s.size()];
            for (int i = 0; i < samples.length; i++) {
                samples[i] = s.get(i);
            }
        }
    }

    private static boolean inside(Params p, float x, float y) {
        return x >= 0 && y >= 0 && x <= p.w && y <= p.h;
    }

    /** Move the stroke on to toMs after the pen lifted, in fixed steps; true if anything moved */
    /** most places along a stroke that push the canvas fluid */
    private static final int GUST_POINTS = 12;
    /** how hard those pushes are, so the fluid moves at about Strength px/s (the pushes overlap) */
    private static final float GUST_GAIN = 0.2f;

    /**
     * Canvas fluid, Strength: a flowing stroke keeps the fluid swirling round it. A swirling push
     * (the curl of noise, so it stirs without piling up) at up to GUST_POINTS places along the
     * stroke, at Strength, eased like the stroke's own flow (none once it has stopped). tMs is
     * the time since the pen lifted. Wired Live to the music, Strength makes it gust.
     */
    public static void gust(State s, Params p, AlcFluid f, double tMs) {
        if (f == null || s.n == 0 || p.strength <= 0) {
            return;
        }
        double t = tMs / 1000;
        float e = ease(t, p.flowTime, p.easeOut);
        if (e <= 0) {
            return;
        }
        Params q = new Params();
        q.source = TURBULENCE;
        q.strength = p.strength;
        q.size = p.size;
        q.change = p.change;
        q.seed = p.seed;
        float[] v = new float[2];
        int m = s.samples.length, k = Math.min(GUST_POINTS, m);
        float radius = Math.max(f.cell * 1.5f, p.size * 0.4f);
        for (int j = 0; j < k; j++) {
            int i = s.samples[k == 1 ? 0 : j * (m - 1) / (k - 1)];
            float x = s.bx[i] + s.dx[i], y = s.by[i] + s.dy[i];
            curl(q, x, y, t, 1, q.strength, v);
            f.force(x, y, v[0] * e * GUST_GAIN, v[1] * e * GUST_GAIN, radius);
        }
    }

    public static boolean advance(State s, Params p, double toMs) {
        if (s.done || s.n == 0) {
            return false;
        }
        int steps = (int) Math.floor((toMs - s.ms) / STEP_MS + 1e-9);
        if (steps <= 0) {
            return false;
        }
        if (steps > MAX_STEPS) {
            s.ms = toMs - MAX_STEPS * STEP_MS;   // a long gap (a frozen canvas, a hidden window): skip it
            steps = MAX_STEPS;
        }
        boolean moved = false;
        float dt = (float) (STEP_MS / 1000);
        float limit = Math.max(4, p.size) * 1.5f;
        // the canvas fluid held in by the canvas edge needs no limit: the walls hold it
        boolean wander = !(p.source == FLUID && p.edge);
        boolean walls = p.walls != null && !p.walls.empty();
        float half = walls ? p.walls.cell * 0.5f : 0;
        float[] nrm = new float[2];
        if (walls && s.wallHeld == null) {
            s.wallHeld = new boolean[s.n];
            for (int i = 0; i < s.n; i++) {
                s.wallHeld[i] = p.walls.distance(s.bx[i] + s.dx[i], s.by[i] + s.dy[i]) >= 0;
            }
        }
        float bounce = Math.max(0, Math.min(100, p.bounce)) / 100f;
        float fade = (float) Math.exp(-dt / KICK_FADE);
        float[] v = new float[2];
        int m = s.samples.length;
        float[] su = new float[m], sv = new float[m];
        for (int k = 0; k < steps; k++) {
            double t = s.ms / 1000;
            float e = ease(t, p.flowTime, p.easeOut);
            if (e <= 0) {
                s.done = true;
                break;
            }
            for (int j = 0; j < m; j++) {
                int i = s.samples[j];
                velocity(p, s.bx[i] + s.dx[i], s.by[i] + s.dy[i], t, v);
                su[j] = v[0] * e;
                sv[j] = v[1] * e;
            }
            int j = 0;
            for (int i = 0; i < s.n; i++) {
                while (j < m - 1 && s.samples[j + 1] < i) {
                    j++;
                }
                float u, w;
                int a = s.samples[j];
                if (i == a || j == m - 1) {
                    u = su[j];
                    w = sv[j];
                } else {
                    int b = s.samples[j + 1];
                    float f = (s.arc[i] - s.arc[a]) / Math.max(1e-6f, s.arc[b] - s.arc[a]);
                    u = su[j] + (su[j + 1] - su[j]) * f;
                    w = sv[j] + (sv[j + 1] - sv[j]) * f;
                }
                u += s.kx[i];
                w += s.ky[i];
                s.kx[i] *= fade;
                s.ky[i] *= fade;
                float ox = s.bx[i] + s.dx[i], oy = s.by[i] + s.dy[i];
                float x = ox + u * dt, y = oy + w * dt;
                if (walls) {
                    // no tunnelling: at most half a cell a step
                    float mx = x - ox, my = y - oy;
                    double ml = Math.hypot(mx, my);
                    if (ml > half) {
                        x = ox + (float) (mx * half / ml);
                        y = oy + (float) (my * half / ml);
                    }
                    float d = p.walls.distance(x, y);
                    if (s.wallHeld[i]) {
                        if (d < 0) {
                            // into a wall: put it back on the near side, keep the motion along the wall,
                            // and turn the motion into it back by Bounce (0 slides, 100 bounces straight back)
                            p.walls.normal(x, y, nrm);
                            x -= nrm[0] * d;
                            y -= nrm[1] * d;
                            float vn = u * nrm[0] + w * nrm[1];
                            float kn = s.kx[i] * nrm[0] + s.ky[i] * nrm[1];
                            if (kn < 0) {
                                s.kx[i] -= kn * nrm[0];
                                s.ky[i] -= kn * nrm[1];
                            }
                            if (vn < 0) {
                                s.kx[i] += nrm[0] * -vn * (1 + bounce) * bounce;
                                s.ky[i] += nrm[1] * -vn * (1 + bounce) * bounce;
                            }
                        }
                    } else if (d > 0) {
                        s.wallHeld[i] = true;   // drawn on top of a wall: free until it has left it, then held
                    }
                }
                if (p.edge) {
                    if (s.held[i]) {
                        // the canvas edge is a wall: the motion into it is turned back by Bounce
                        if (x < 0) {
                            x = -x * bounce;
                            s.kx[i] = Math.abs(u) * (1 + bounce) * bounce;
                        } else if (x > p.w) {
                            x = p.w - (x - p.w) * bounce;
                            s.kx[i] = -Math.abs(u) * (1 + bounce) * bounce;
                        }
                        if (y < 0) {
                            y = -y * bounce;
                            s.ky[i] = Math.abs(w) * (1 + bounce) * bounce;
                        } else if (y > p.h) {
                            y = p.h - (y - p.h) * bounce;
                            s.ky[i] = -Math.abs(w) * (1 + bounce) * bounce;
                        }
                        x = Math.max(0, Math.min(p.w, x));
                        y = Math.max(0, Math.min(p.h, y));
                    } else if (inside(p, x, y)) {
                        s.held[i] = true;   // drawn off the canvas: free until it comes on, then held
                    }
                }
                float ndx = x - s.bx[i], ndy = y - s.by[i];
                if (wander && !(walls && p.walls.enclosed(s.bx[i], s.by[i]))) {   // in a container the walls are the limit
                    // it can't wander off: no further than 1.5 swirls from where it was drawn. A soft limit:
                    // motion away from where it was drawn slows smoothly to nothing as it nears the limit
                    // (a hard stop leaves straight runs and corners in the line)
                    double d = Math.hypot(ndx, ndy);
                    if (d > limit * SOFT) {
                        float mx = ndx - s.dx[i], my = ndy - s.dy[i];
                        double out = (mx * ndx + my * ndy) / d;
                        if (out > 0) {
                            double f = Math.min(1, (d - limit * SOFT) / (limit * (1 - SOFT)));
                            double sk = f * f * (3 - 2 * f);
                            mx -= (float) (sk * out * ndx / d);
                            my -= (float) (sk * out * ndy / d);
                        }
                        ndx = s.dx[i] + mx;
                        ndy = s.dy[i] + my;
                        d = Math.hypot(ndx, ndy);
                        if (d > limit) {
                            ndx *= limit / d;
                            ndy *= limit / d;
                        }
                    }
                }
                if (ndx != s.dx[i] || ndy != s.dy[i]) {
                    moved = true;
                }
                s.dx[i] = ndx;
                s.dy[i] = ndy;
            }
            thread(s, p, walls, nrm);
            s.ms += STEP_MS;
        }
        if (ease(s.ms / 1000, p.flowTime, p.easeOut) <= 0) {
            s.done = true;
        }
        return moved;
    }

    /**
     * A flowing stroke is a thread: where the flow pulls two neighbouring points more than MAX_GAP
     * apart, both are drawn back towards each other (a rope's constraint, as in Jakobsen's cloth),
     * so the line stretches and curls but never jumps a long straight gap, which could cut across
     * a wall. Points pulled into a wall are put back out of it.
     */
    private static void thread(State s, Params p, boolean walls, float[] nrm) {
        for (int pass = 0; pass < THREAD_PASSES; pass++) {
            for (int i = 1; i < s.n; i++) {
                float ax = s.bx[i - 1] + s.dx[i - 1], ay = s.by[i - 1] + s.dy[i - 1];
                float gx = s.bx[i] + s.dx[i] - ax, gy = s.by[i] + s.dy[i] - ay;
                float d = (float) Math.sqrt(gx * gx + gy * gy);
                if (d > MAX_GAP) {
                    float k = (d - MAX_GAP) / d * 0.5f;
                    s.dx[i - 1] += gx * k;
                    s.dy[i - 1] += gy * k;
                    s.dx[i] -= gx * k;
                    s.dy[i] -= gy * k;
                }
            }
        }
        // what's left: from the middle outwards, each point is brought within MAX_GAP of the one before it
        int mid = s.n / 2;
        for (int i = mid + 1; i < s.n; i++) {
            tie(s, i, i - 1);
        }
        for (int i = mid - 1; i >= 0; i--) {
            tie(s, i, i + 1);
        }
        if (!walls && !p.edge) {
            return;
        }
        for (int i = 0; i < s.n; i++) {
            float x = s.bx[i] + s.dx[i], y = s.by[i] + s.dy[i];
            if (walls && s.wallHeld[i]) {
                float d = p.walls.distance(x, y);
                if (d < 0) {
                    p.walls.normal(x, y, nrm);
                    x -= nrm[0] * d;
                    y -= nrm[1] * d;
                }
            }
            if (p.edge && s.held[i]) {
                x = Math.max(0, Math.min(p.w, x));
                y = Math.max(0, Math.min(p.h, y));
            }
            s.dx[i] = x - s.bx[i];
            s.dy[i] = y - s.by[i];
        }
    }

    /** point i moved to within MAX_GAP of point j */
    private static void tie(State s, int i, int j) {
        float jx = s.bx[j] + s.dx[j], jy = s.by[j] + s.dy[j];
        float gx = s.bx[i] + s.dx[i] - jx, gy = s.by[i] + s.dy[i] - jy;
        float d = (float) Math.sqrt(gx * gx + gy * gy);
        if (d > MAX_GAP) {
            s.dx[i] = jx + gx * MAX_GAP / d - s.bx[i];
            s.dy[i] = jy + gy * MAX_GAP / d - s.by[i];
        }
    }

    // ---------------------------------------------------------------- noise

    private static final int[] PERM = new int[512];

    static {
        java.util.Random r = new java.util.Random(1867);
        int[] p = new int[256];
        for (int i = 0; i < 256; i++) {
            p[i] = i;
        }
        for (int i = 255; i > 0; i--) {
            int j = r.nextInt(i + 1);
            int t = p[i];
            p[i] = p[j];
            p[j] = t;
        }
        for (int i = 0; i < 512; i++) {
            PERM[i] = p[i & 255];
        }
    }

    /** Improved Perlin noise in 3D, about -1..1 */
    static double noise(double x, double y, double z) {
        int X = (int) Math.floor(x) & 255, Y = (int) Math.floor(y) & 255, Z = (int) Math.floor(z) & 255;
        x -= Math.floor(x);
        y -= Math.floor(y);
        z -= Math.floor(z);
        double u = fade(x), v = fade(y), w = fade(z);
        int A = PERM[X] + Y, AA = PERM[A] + Z, AB = PERM[A + 1] + Z, B = PERM[X + 1] + Y, BA = PERM[B] + Z, BB = PERM[B + 1] + Z;
        return lerp(w, lerp(v, lerp(u, grad(PERM[AA], x, y, z), grad(PERM[BA], x - 1, y, z)),
                lerp(u, grad(PERM[AB], x, y - 1, z), grad(PERM[BB], x - 1, y - 1, z))),
                lerp(v, lerp(u, grad(PERM[AA + 1], x, y, z - 1), grad(PERM[BA + 1], x - 1, y, z - 1)),
                        lerp(u, grad(PERM[AB + 1], x, y - 1, z - 1), grad(PERM[BB + 1], x - 1, y - 1, z - 1))));
    }

    private static double fade(double t) {
        return t * t * t * (t * (t * 6 - 15) + 10);
    }

    private static double lerp(double t, double a, double b) {
        return a + t * (b - a);
    }

    private static double grad(int hash, double x, double y, double z) {
        int h = hash & 15;
        double u = h < 8 ? x : y, v = h < 4 ? y : h == 12 || h == 14 ? x : z;
        return ((h & 1) == 0 ? u : -u) + ((h & 2) == 0 ? v : -v);
    }
}
