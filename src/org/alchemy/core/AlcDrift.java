/*
 *  This file is part of the Kinseam project, a fork of Alchemy (GPL v3 or later).
 */
package org.alchemy.core;

import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.geom.PathIterator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Kinseam Driftwood: strokes that float on the canvas fluid as solid pieces. The current carries
 * and turns a piece, but it never bends: it only moves (x, y) and turns (angle). Pieces bump into
 * each other, still walls and the canvas edge on their real outlines, which are lined with small
 * circles ("particles"), so a curvy or hollow piece meets others where it visibly is.
 * No Swing; the fluid is asked through {@link Current}.
 */
public final class AlcDrift {

    private AlcDrift() {
    }

    /** the current: the fluid's velocity at (x, y), px/s */
    public interface Current {
        void velocity(float x, float y, float[] out);
    }

    /** a particle's radius, px, and their spacing along the outline */
    public static final float R = 4;
    /** the fastest a piece goes, px/s */
    public static final float MAX_SPEED = 1500;
    /** the current is felt this far out from the outline (the water inside a piece moves with it) */
    static final float SAMPLE_OUT = 12;
    /** the most particles a piece samples the current at */
    static final int SAMPLES = 32;
    /** contact passes a substep */
    static final int PASSES = 3;
    /** particles the last bump check hashed (for tests) */
    static volatile int lastHashed;

    /** one floating piece */
    public static final class Body {
        /** the particles, relative to the centre it was drawn at, unturned */
        final float[] lx, ly;
        final float cx0, cy0;
        final float invMass, invInertia;
        /** where its centre is now, its angle (rad, turned from as drawn), and how it moves */
        public float cx, cy, angle, vx, vy, w;
        /** Weight 0..100, Spin 0..100, Bounce 0..100 (they can be changed while it floats: wires) */
        public float weight, spin, bounce;
        /** 0..1: how much it feels the current (Flow time easing it off; 0: calm water, it coasts to a stop) */
        public float ease = 1;
        /** what it bounces off besides other pieces: the canvas edge, the still walls (Walls) */
        public boolean keepEdge = true, keepWalls = true;
        /** Motion's carry: the piece is drawn moved by this (null: where it is) */
        public AffineTransform carry;
        /** the bounding radius round its centre */
        final float reach;
        /** its outline as drawn (everything solid together, flattened), for the wall map; and about half its thickness */
        Shape outline;
        private float half = -1;
        // per step: the carry and its inverse
        private AffineTransform to, back;

        Body(float[] lx, float[] ly, float cx, float cy) {
            this.lx = lx;
            this.ly = ly;
            cx0 = this.cx = cx;
            cy0 = this.cy = cy;
            int n = lx.length;
            double in = 0, far = 0;
            for (int i = 0; i < n; i++) {
                double d2 = lx[i] * lx[i] + ly[i] * ly[i];
                in += d2;
                far = Math.max(far, d2);
            }
            in += n * R * R / 2.0;
            invMass = 1f / n;
            invInertia = (float) (1 / Math.max(in, 1e-3));
            reach = (float) Math.sqrt(far) + R;
        }

        /** its one outline as it was drawn (move() puts it where it is now): the wall it makes in the water */
        public Shape outline() {
            return outline;
        }

        /** about half the outline's thickness (the same wherever it moves): for AlcWalls.fill */
        public float outlineHalf() {
            if (half < 0 && outline != null) {
                half = AlcWalls.halfWidth(outline);
            }
            return half;
        }

        /** how many particles line its outline */
        public int count() {
            return lx.length;
        }

        /** a particle's radius, px */
        public float radius() {
            return R;
        }

        /** particle i, where it is now (the piece's own place: Motion's carry not applied) */
        public void particle(int i, float[] out) {
            float c = (float) Math.cos(angle), s = (float) Math.sin(angle);
            out[0] = cx + c * lx[i] - s * ly[i];
            out[1] = cy + s * lx[i] + c * ly[i];
        }

        /** where a point drawn at (bx, by) is now (own place): the piece's move and turn applied */
        public void place(float bx, float by, float[] out) {
            float c = (float) Math.cos(angle), s = (float) Math.sin(angle);
            float x = bx - cx0, y = by - cy0;
            out[0] = cx + c * x - s * y;
            out[1] = cy + s * x + c * y;
        }

        /** the move and turn since it was drawn, as a transform (own place) */
        public AffineTransform move() {
            AffineTransform t = AffineTransform.getTranslateInstance(cx, cy);
            t.rotate(angle);
            t.translate(-cx0, -cy0);
            return t;
        }

        /** where it was last shown (laid out) */
        private float shownX = Float.NaN, shownY, shownA;

        /**
         * It moved or turned since it was last shown, by more than drawing would show (0.05 px at
         * its far end): then it is shown where it is now. A slow drift adds up until it shows.
         */
        public boolean moved() {
            if (!(Math.abs(cx - shownX) > 0.05f || Math.abs(cy - shownY) > 0.05f || Math.abs(angle - shownA) * reach > 0.05f)) {
                return false;
            }
            shownX = cx;
            shownY = cy;
            shownA = angle;
            return true;
        }

        /** how fast it goes, px/s */
        public float speed() {
            return (float) Math.hypot(vx, vy);
        }

        void prepare() {
            to = null;
            back = null;
            if (carry != null && !carry.isIdentity()) {
                try {
                    back = carry.createInverse();
                    to = carry;
                } catch (NoninvertibleTransformException e) {
                    back = null;
                }
            }
        }

        /** own place to drawn place */
        void drawn(float x, float y, float[] out) {
            if (to == null) {
                out[0] = x;
                out[1] = y;
            } else {
                out[0] = (float) (to.getScaleX() * x + to.getShearX() * y + to.getTranslateX());
                out[1] = (float) (to.getShearY() * x + to.getScaleY() * y + to.getTranslateY());
            }
        }

        /** a drawn direction in own terms */
        void ownVector(float x, float y, float[] out) {
            if (back == null) {
                out[0] = x;
                out[1] = y;
            } else {
                out[0] = (float) (back.getScaleX() * x + back.getShearX() * y);
                out[1] = (float) (back.getShearY() * x + back.getScaleY() * y);
            }
        }

        /** an own direction as drawn */
        void drawnVector(float x, float y, float[] out) {
            if (to == null) {
                out[0] = x;
                out[1] = y;
            } else {
                out[0] = (float) (to.getScaleX() * x + to.getShearX() * y);
                out[1] = (float) (to.getShearY() * x + to.getScaleY() * y);
            }
        }

        float invM() {
            return invMass;
        }
    }

    /**
     * A piece from its outline: the shapes' edges lined with particles R apart (a filled shape: its
     * edge; a line: give its stroked outline). Several shapes (a brush's layers, one over another)
     * are one piece: only the edge of everything solid together is lined, so a leaf with a halo, a
     * fill and a rim gets one ring, not one for every edge (rings a few px apart made touching
     * pieces very slow to step). Null when there is nothing to line.
     */
    public static Body body(List<Shape> outline, float weight, float spin, float bounce) {
        if (outline != null && outline.size() > 1) {
            java.awt.geom.Area all = new java.awt.geom.Area();
            for (Shape s : outline) {
                if (s != null) {
                    all.add(new java.awt.geom.Area(s));
                }
            }
            outline = java.util.Collections.<Shape>singletonList(all);
        }
        Shape whole = null;
        if (outline != null && outline.size() == 1 && outline.get(0) != null) {
            PathIterator fl = outline.get(0).getPathIterator(null, 0.5);
            java.awt.geom.Path2D.Float f = new java.awt.geom.Path2D.Float(fl.getWindingRule());
            f.append(fl, false);
            whole = f;
        }
        List<float[]> pts = new ArrayList<float[]>();
        if (outline != null) {
            float[] c = new float[6];
            for (Shape s : outline) {
                if (s == null) {
                    continue;
                }
                PathIterator it = s.getPathIterator(null, 0.5);
                float sx = 0, sy = 0, px = 0, py = 0, left = 0;
                boolean open = false;
                while (!it.isDone()) {
                    int k = it.currentSegment(c);
                    if (k == PathIterator.SEG_MOVETO) {
                        sx = px = c[0];
                        sy = py = c[1];
                        pts.add(new float[]{px, py});
                        left = R;
                        open = true;
                    } else if (k == PathIterator.SEG_LINETO || k == PathIterator.SEG_CLOSE) {
                        float x = k == PathIterator.SEG_CLOSE ? sx : c[0], y = k == PathIterator.SEG_CLOSE ? sy : c[1];
                        if (open) {
                            left = line(pts, px, py, x, y, left);
                            if (k == PathIterator.SEG_CLOSE && pts.size() > 1) {
                                // back at the start: the last one is not on top of the first
                                float[] l = pts.get(pts.size() - 1);
                                if (Math.hypot(l[0] - sx, l[1] - sy) < R / 2) {
                                    pts.remove(pts.size() - 1);
                                }
                                open = false;
                            }
                        }
                        px = x;
                        py = y;
                    }
                    it.next();
                }
            }
        }
        if (pts.isEmpty()) {
            return null;
        }
        // its centre: the middle of its outline's bounds (it turns round there)
        float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
        for (float[] p : pts) {
            x0 = Math.min(x0, p[0]);
            y0 = Math.min(y0, p[1]);
            x1 = Math.max(x1, p[0]);
            y1 = Math.max(y1, p[1]);
        }
        float cx = (x0 + x1) / 2, cy = (y0 + y1) / 2;
        int n = pts.size();
        float[] lx = new float[n], ly = new float[n];
        for (int i = 0; i < n; i++) {
            lx[i] = pts.get(i)[0] - cx;
            ly[i] = pts.get(i)[1] - cy;
        }
        Body b = new Body(lx, ly, cx, cy);
        b.outline = whole;
        b.weight = weight;
        b.spin = spin;
        b.bounce = bounce;
        return b;
    }

    /** particles along a segment, R apart, carrying the distance left to the next one */
    private static float line(List<float[]> pts, float x0, float y0, float x1, float y1, float left) {
        double len = Math.hypot(x1 - x0, y1 - y0);
        double at = left;
        while (at <= len) {
            float f = (float) (at / len);
            pts.add(new float[]{x0 + (x1 - x0) * f, y0 + (y1 - y0) * f});
            at += R;
        }
        return (float) (at - len);
    }

    /** the time constant the piece eases to the current with, s: light 0.08, heavy about 2 */
    static float tau(float weight) {
        float wgt = Math.max(0, Math.min(100, weight)) / 100f;
        return 0.08f + 2f * (float) Math.pow(wgt, 1.5);
    }

    /**
     * One step of dt seconds: every piece eases towards the current round it (null: calm water),
     * moves, and bumps the others, the still walls (null: none) and, with edge, the canvas edge
     * (w by h). Fast pieces take substeps so they never jump a particle's width.
     */
    public static void step(final List<Body> bodies, final Current current, final AlcWalls still, final boolean edge,
            final float w, final float h, final float dt) {
        if (bodies.isEmpty() || dt <= 0) {
            return;
        }
        final int nb = bodies.size();
        final boolean share = shares(nb) > 1;
        // each piece eases to the current round it: on its own, so side by side on the cores
        java.util.function.IntConsumer ease = new java.util.function.IntConsumer() {

            public void accept(int i) {
                Body b = bodies.get(i);
                b.prepare();
                couple(b, current, dt, new float[2], new float[2], new float[2]);
            }
        };
        if (share) {
            AlcParallel.forEach(nb, ease);
        } else {
            for (int i = 0; i < nb; i++) {
                ease.accept(i);
            }
        }
        float fastest = 0;
        for (Body b : bodies) {
            fastest = Math.max(fastest, b.speed() + Math.abs(b.w) * b.reach);
        }
        int subs = Math.max(1, Math.min(16, (int) Math.ceil(fastest * dt / R)));
        float sdt = dt / subs;
        final boolean walls = still != null && !still.empty();
        // each piece kept out of the still walls and in the canvas: on its own too
        java.util.function.IntConsumer keep = new java.util.function.IntConsumer() {

            public void accept(int i) {
                Body b = bodies.get(i);
                boolean bw = walls && b.keepWalls, be = edge && b.keepEdge;
                if (bw || be) {
                    hold(b, bw ? still : null, be, w, h);
                }
            }
        };
        for (int k = 0; k < subs; k++) {
            for (Body b : bodies) {
                b.cx += b.vx * sdt;
                b.cy += b.vy * sdt;
                b.angle += b.w * sdt;
            }
            for (int pass = 0; pass < PASSES; pass++) {
                if (nb > 1) {
                    collide(bodies);
                }
                if (share) {
                    AlcParallel.forEach(nb, keep);
                } else {
                    for (int i = 0; i < nb; i++) {
                        keep.accept(i);
                    }
                }
            }
        }
        if (Math.abs(bodies.get(0).angle) > 1e4) {
            for (Body b : bodies) {
                b.angle = (float) Math.IEEEremainder(b.angle, 2 * Math.PI);
            }
        }
    }

    /** the current round the piece: its mean flow and its swirl round the centre, eased towards */
    private static void couple(Body b, Current current, float dt, float[] v, float[] p, float[] d) {
        float tx = 0, ty = 0, tw = 0;
        if (current != null && b.ease > 0) {
            int n = b.count(), m = Math.min(SAMPLES, n);
            double sx = 0, sy = 0, sw = 0, ws = 0;
            float c = (float) Math.cos(b.angle), s = (float) Math.sin(b.angle);
            float[] cd = new float[2];
            b.drawn(b.cx, b.cy, cd);
            for (int j = 0; j < m; j++) {
                int i = m == 1 ? 0 : (int) ((long) j * n / m);
                float rx = c * b.lx[i] - s * b.ly[i], ry = s * b.lx[i] + c * b.ly[i];
                double rl = Math.hypot(rx, ry);
                float ox = rl < 1e-3 ? 0 : (float) (rx / rl * SAMPLE_OUT), oy = rl < 1e-3 ? 0 : (float) (ry / rl * SAMPLE_OUT);
                b.drawn(b.cx + rx + ox, b.cy + ry + oy, p);
                current.velocity(p[0], p[1], v);
                b.ownVector(v[0], v[1], v);
                sx += v[0];
                sy += v[1];
                // its swirl round the centre: (r x v) / |r|^2, weighted by |r|^2 (so the far ends count most)
                float ex = rx + ox, ey = ry + oy;
                double r2 = ex * ex + ey * ey;
                if (r2 > 1) {
                    sw += ex * v[1] - ey * v[0];
                    ws += r2;
                }
            }
            tx = (float) (sx / m) * b.ease;
            ty = (float) (sy / m) * b.ease;
            if (ws > 0) {
                // the swirl less the piece's own sliding (a uniform current turns nothing)
                double ownSw = 0;
                for (int j = 0; j < m; j++) {
                    int i = m == 1 ? 0 : (int) ((long) j * n / m);
                    float rx = c * b.lx[i] - s * b.ly[i], ry = s * b.lx[i] + c * b.ly[i];
                    double rl = Math.hypot(rx, ry);
                    float ex = rx + (rl < 1e-3 ? 0 : (float) (rx / rl * SAMPLE_OUT)), ey = ry + (rl < 1e-3 ? 0 : (float) (ry / rl * SAMPLE_OUT));
                    ownSw += ex * (sy / m) - ey * (sx / m);
                }
                tw = (float) ((sw - ownSw) / ws) * Math.max(0, Math.min(100, b.spin)) / 100f * b.ease;
            }
        }
        float a = 1 - (float) Math.exp(-dt / tau(b.weight));
        b.vx += (tx - b.vx) * a;
        b.vy += (ty - b.vy) * a;
        // a piece with no Spin keeps its angle: its turning eases out too
        b.w += (tw - b.w) * a;
        float sp = b.speed();
        if (sp > MAX_SPEED) {
            b.vx *= MAX_SPEED / sp;
            b.vy *= MAX_SPEED / sp;
        }
        float wMax = MAX_SPEED / Math.max(b.reach, 1);
        b.w = Math.max(-wMax, Math.min(wMax, b.w));
    }

    /** one contact, gathered over the particles touching */
    private static final class Touch {
        double px, py, nx, ny;
        float depth;
        int n;
        /** the outlines cross (drawn on top of each other): parted along the centres */
        boolean crossing;
        /** the two pieces (the bump check) */
        int a, c;
    }

    /**
     * One share of the bump check, for one core: a run of pieces, their touches with the pieces
     * after them, in order. Its own buffers, so shares never write to the same place.
     */
    private static final class Chunk {
        int lo, hi;
        int[] pair = new int[16], hit = new int[16];
        Touch[] pool = new Touch[16];
        int touches;
        final float[] p = new float[2], q = new float[2];

        Touch touch(int a, int c) {
            if (touches == pool.length) {
                pool = java.util.Arrays.copyOf(pool, pool.length * 2);
            }
            Touch t = pool[touches];
            if (t == null) {
                t = pool[touches] = new Touch();
            }
            t.px = t.py = t.nx = t.ny = 0;
            t.depth = 0;
            t.n = 0;
            t.crossing = false;
            t.a = a;
            t.c = c;
            touches++;
            return t;
        }
    }

    /** the bump check's buffers, kept between steps so jostling pieces make no garbage (one set a thread) */
    private static final class Scratch {
        float[] x = new float[256], y = new float[256], sx = new float[256], sy = new float[256];
        int[] body = new int[256], start = new int[64], cell = new int[256], so = new int[256];
        int[] first = new int[16], stride = new int[16];
        boolean[] near = new boolean[16];
        float[] bx = new float[16], by = new float[16], br = new float[16];
        long[] order = new long[16];
        Chunk[] chunks = new Chunk[0];
        final float[] p = new float[2], q = new float[2];

        void fit(int nb) {
            if (near.length < nb) {
                int m = nb * 2;
                near = new boolean[m];
                first = new int[m + 1];
                stride = new int[m];
                bx = new float[m];
                by = new float[m];
                br = new float[m];
                order = new long[m];
            }
        }

        Chunk[] chunks(int n, int nb) {
            if (chunks.length < n) {
                Chunk[] c = java.util.Arrays.copyOf(chunks, n);
                for (int i = chunks.length; i < n; i++) {
                    c[i] = new Chunk();
                }
                chunks = c;
            }
            for (int i = 0; i < n; i++) {
                Chunk c = chunks[i];
                c.lo = (int) ((long) i * nb / n);
                c.hi = (int) ((long) (i + 1) * nb / n);
                c.touches = 0;
                if (c.pair.length < nb) {
                    c.pair = new int[nb * 2];
                    c.hit = new int[nb * 2];
                }
                java.util.Arrays.fill(c.pair, 0, nb, -1);
            }
            return chunks;
        }
    }

    private static final ThreadLocal<Scratch> SCRATCH = new ThreadLocal<Scratch>() {

        @Override
        protected Scratch initialValue() {
            return new Scratch();
        }
    };

    /** at least this many pieces before the bump check is shared out over the cores */
    static final int SHARE_FROM = 24;
    /** a piece going faster than this (px/s, its spin's speed at its far end counted) is moving: it bumps with every other particle */
    public static final float COARSE_SPEED = 100;
    private static final java.util.prefs.Preferences PREFS = java.util.prefs.Preferences.userRoot().node("org/alchemy/perf");
    private static volatile boolean quick = PREFS.getBoolean("quickBumps", true);

    /** Performance: moving pieces bump with every other particle (half the work; nobody sees it while they move) */
    public static boolean quickBumps() {
        return quick;
    }

    public static void setQuickBumps(boolean on) {
        quick = on;
        PREFS.putBoolean("quickBumps", on);
    }

    /** every other particle while it moves fast (Quick bumps), all of them once it slows */
    static int stride(Body b) {
        return quick && b.speed() + Math.abs(b.w) * b.reach > COARSE_SPEED ? 2 : 1;
    }

    /** how many shares the work on nb pieces is split into: one on one core or for a few pieces */
    private static int shares(int nb) {
        int cores = AlcParallel.getCores();
        return cores <= 1 || nb < SHARE_FROM ? 1 : Math.min(nb, cores * 4);
    }

    /** an order-keeping int for a float (for sorting by it) */
    private static int sortable(float f) {
        int b = Float.floatToIntBits(f);
        return b ^ ((b >> 31) & 0x7fffffff);
    }

    /**
     * Pieces bumping each other. Which could touch at all (their reaches overlap): a sweep along x
     * of the pieces sorted by their left edge. Their particles (every other one for a fast piece)
     * are hashed on a grid of 2R (counting-sorted into buckets); each touching pair's contact is
     * gathered, the pieces shared out over the cores (each share its own touches, in order), then
     * all resolved one after another in piece order: the same to the bit on any number of cores.
     */
    private static void collide(final List<Body> bodies) {
        final int nb = bodies.size();
        final Scratch k = SCRATCH.get();
        float[] p = k.p, q = k.q;
        k.fit(nb);
        final boolean[] near = k.near;
        float[] bx = k.bx, by = k.by, br = k.br;
        long[] order = k.order;
        for (int a = 0; a < nb; a++) {
            Body A = bodies.get(a);
            A.drawn(A.cx, A.cy, p);
            bx[a] = p[0];
            by[a] = p[1];
            br[a] = A.reach * scale(A) + R;
            near[a] = false;
            order[a] = ((long) sortable(p[0] - br[a]) << 32) | a;
        }
        java.util.Arrays.sort(order, 0, nb);
        boolean any = false;
        for (int ia = 0; ia < nb; ia++) {
            int a = (int) order[ia];
            float xa = bx[a], ya = by[a], ra = br[a], right = xa + ra;
            for (int ic = ia + 1; ic < nb; ic++) {
                int c = (int) order[ic];
                if (bx[c] - br[c] >= right) {
                    break;   // sorted by left edge: none further along can reach back
                }
                float dx = bx[c] - xa, dy = by[c] - ya, rr = ra + br[c];
                if (dx * dx + dy * dy < rr * rr) {
                    near[a] = near[c] = true;
                    any = true;
                }
            }
        }
        if (!any) {
            lastHashed = 0;
            return;
        }
        final int[] first = k.first, stride = k.stride;
        int total = 0;
        for (int bi = 0; bi < nb; bi++) {
            first[bi] = total;
            if (near[bi]) {
                Body b = bodies.get(bi);
                stride[bi] = stride(b);
                total += (b.count() + stride[bi] - 1) / stride[bi];
            }
        }
        first[nb] = total;
        if (k.x.length < total) {
            int m = Math.max(total, k.x.length * 2);
            k.x = new float[m];
            k.y = new float[m];
            k.sx = new float[m];
            k.sy = new float[m];
            k.body = new int[m];
            k.so = new int[m];
            k.cell = new int[m];
        }
        final float[] xs = k.x, ys = k.y;
        final int[] owner = k.body, cellOf = k.cell;
        final int n = shares(nb);
        final Chunk[] ch = k.chunks(n, nb);
        // where each particle is now
        java.util.function.IntConsumer place = new java.util.function.IntConsumer() {

            public void accept(int ci) {
                Chunk c = ch[ci];
                float[] cp = c.p;
                for (int bi = c.lo; bi < c.hi; bi++) {
                    if (!near[bi]) {
                        continue;
                    }
                    Body b = bodies.get(bi);
                    float co = (float) Math.cos(b.angle), si = (float) Math.sin(b.angle);
                    int at = first[bi];
                    for (int i = 0; i < b.count(); i += stride[bi]) {
                        b.drawn(b.cx + co * b.lx[i] - si * b.ly[i], b.cy + si * b.lx[i] + co * b.ly[i], cp);
                        xs[at] = cp[0];
                        ys[at] = cp[1];
                        owner[at] = bi;
                        at++;
                    }
                }
            }
        };
        for (int ci = 0; ci < n; ci++) {
            place.accept(ci);   // quick: not worth waking the cores for
        }
        lastHashed = total;
        // a grid over them, cells at least 2R (bigger if they are spread far apart), in rows:
        // a particle's neighbours are three runs of the sorted particles, one a row
        float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
        for (int i = 0; i < total; i++) {
            x0 = Math.min(x0, xs[i]);
            x1 = Math.max(x1, xs[i]);
            y0 = Math.min(y0, ys[i]);
            y1 = Math.max(y1, ys[i]);
        }
        float cs = 2 * R;
        long cells;
        while ((cells = ((long) ((x1 - x0) / cs) + 1) * ((long) ((y1 - y0) / cs) + 1)) > Math.max(1 << 16, 8L * total)) {
            cs *= 2;
        }
        final float cellSize = cs, gx0 = x0, gy0 = y0;
        final int gw = (int) ((x1 - x0) / cs) + 1, gh = (int) ((y1 - y0) / cs) + 1;
        if (k.start.length < cells + 1) {
            k.start = new int[(int) cells + 1];
        }
        final int[] start = k.start;
        java.util.Arrays.fill(start, 0, (int) cells + 1, 0);
        for (int i = 0; i < total; i++) {
            int c = Math.min(gw - 1, (int) ((xs[i] - gx0) / cellSize)) + gw * Math.min(gh - 1, (int) ((ys[i] - gy0) / cellSize));
            cellOf[i] = c;
            start[c + 1]++;
        }
        for (int c = 0; c < cells; c++) {
            start[c + 1] += start[c];
        }
        final float[] sxs = k.sx, sys = k.sy;
        final int[] sown = k.so;
        for (int i = 0; i < total; i++) {
            int at = start[cellOf[i]]++;
            sxs[at] = xs[i];
            sys[at] = ys[i];
            sown[at] = owner[i];
        }
        for (int c = (int) cells; c > 0; c--) {
            start[c] = start[c - 1];
        }
        start[0] = 0;
        final float r2 = 2 * R;
        // each share: its pieces' touches with the pieces after them
        java.util.function.IntConsumer gather = new java.util.function.IntConsumer() {

            public void accept(int ci) {
                Chunk ck = ch[ci];
                int[] pair = ck.pair, hit = ck.hit;
                float[] cp = ck.p, cq = ck.q;
                for (int bi = ck.lo; bi < ck.hi; bi++) {
                    if (!near[bi]) {
                        continue;
                    }
                    int hits = 0;   // this piece's touch with each other piece
                    for (int i = first[bi], end = first[bi + 1]; i < end; i++) {
                        float x = xs[i], y = ys[i];
                        int gx = cellOf[i] % gw, gy = cellOf[i] / gw;
                        int ga = Math.max(0, gx - 1), gb = Math.min(gw - 1, gx + 1);
                        for (int row = Math.max(0, gy - 1), rowEnd = Math.min(gh - 1, gy + 1); row <= rowEnd; row++) {
                            for (int s2 = start[ga + row * gw], s3 = start[gb + row * gw + 1]; s2 < s3; s2++) {
                                int oc = sown[s2];
                                if (oc <= bi) {
                                    continue;   // each pair of pieces once, from the lower one
                                }
                                float jx = sxs[s2], jy = sys[s2];
                                float dx = jx - x, dy = jy - y;
                                float d2 = dx * dx + dy * dy;
                                if (d2 >= r2 * r2) {
                                    continue;
                                }
                                float d = (float) Math.sqrt(d2);
                                Touch t;
                                if (pair[oc] < 0) {
                                    pair[oc] = ck.touches;
                                    hit[hits++] = oc;
                                    t = ck.touch(bi, oc);
                                } else {
                                    t = ck.pool[pair[oc]];
                                }
                                double ux, uy;
                                if (d > 1e-4f) {
                                    ux = dx / d;
                                    uy = dy / d;
                                } else {
                                    // on top of each other: apart along the centres
                                    Body A = bodies.get(bi), C = bodies.get(oc);
                                    A.drawn(A.cx, A.cy, cp);
                                    C.drawn(C.cx, C.cy, cq);
                                    double cl = Math.hypot(cq[0] - cp[0], cq[1] - cp[1]);
                                    ux = cl < 1e-6 ? 1 : (cq[0] - cp[0]) / cl;
                                    uy = cl < 1e-6 ? 0 : (cq[1] - cp[1]) / cl;
                                }
                                t.px += (x + jx) / 2;
                                t.py += (y + jy) / 2;
                                t.nx += ux;
                                t.ny += uy;
                                t.depth = Math.max(t.depth, r2 - d);
                                t.n++;
                                t.crossing |= d < R / 2;
                            }
                        }
                    }
                    for (int h = 0; h < hits; h++) {
                        pair[hit[h]] = -1;
                    }
                }
            }
        };
        if (n > 1) {
            AlcParallel.forEach(n, gather);
        } else {
            gather.accept(0);
        }
        for (int ci = 0; ci < n; ci++) {
            Chunk ck = ch[ci];
            for (int ti = 0; ti < ck.touches; ti++) {
                Touch t = ck.pool[ti];
                int a = t.a, c = t.c;
                if (t.crossing) {
                    // outlines that cross have no one way out: apart along the centres
                    Body A = bodies.get(a), C = bodies.get(c);
                    A.drawn(A.cx, A.cy, p);
                    C.drawn(C.cx, C.cy, q);
                    t.nx = q[0] - p[0];
                    t.ny = q[1] - p[1];
                    if (Math.hypot(t.nx, t.ny) < 1e-6) {
                        t.nx = 1;
                        t.ny = 0;
                    }
                    t.depth = Math.max(t.depth, R);
                }
                double nl = Math.hypot(t.nx, t.ny);
                if (nl < 1e-9) {
                    continue;
                }
                resolve(bodies.get(a), bodies.get(c), (float) (t.px / t.n), (float) (t.py / t.n),
                        (float) (t.nx / nl), (float) (t.ny / nl), t.depth);
            }
        }
    }

    /** how much the carry scales the piece (its reach as drawn) */
    private static float scale(Body b) {
        if (b.to == null) {
            return 1;
        }
        return (float) Math.max(Math.hypot(b.to.getScaleX(), b.to.getShearY()), Math.hypot(b.to.getShearX(), b.to.getScaleY()));
    }

    private static long key(int gx, int gy) {
        return ((long) gx << 32) ^ (gy & 0xffffffffL);
    }

    /**
     * A contact at drawn point (px, py), normal (nx, ny) from A to B (B null: something that doesn't
     * move), overlapping by depth: pushed apart, and bounced if they were closing.
     */
    private static void resolve(Body A, Body B, float px, float py, float nx, float ny, float depth) {
        float[] o = new float[2], d = new float[2];
        // in each piece's own terms
        A.ownVector(nx, ny, d);
        float anx = d[0], any = d[1];
        A.drawn(A.cx, A.cy, o);
        A.ownVector(px - o[0], py - o[1], d);
        float arx = d[0], ary = d[1];
        float avx = A.vx - A.w * ary, avy = A.vy + A.w * arx;
        A.drawnVector(avx, avy, d);
        avx = d[0];
        avy = d[1];
        float bnx = 0, bny = 0, brx = 0, bry = 0, bvx = 0, bvy = 0;
        float iB = 0, iIB = 0;
        if (B != null) {
            B.ownVector(nx, ny, d);
            bnx = d[0];
            bny = d[1];
            B.drawn(B.cx, B.cy, o);
            B.ownVector(px - o[0], py - o[1], d);
            brx = d[0];
            bry = d[1];
            bvx = B.vx - B.w * bry;
            bvy = B.vy + B.w * brx;
            B.drawnVector(bvx, bvy, d);
            bvx = d[0];
            bvy = d[1];
            iB = B.invMass;
            iIB = B.invInertia;
        }
        float iA = A.invMass, iIA = A.invInertia;
        float ca = arx * any - ary * anx, cb = brx * bny - bry * bnx;
        float k = iA + iB + ca * ca * iIA + cb * cb * iIB;
        if (k <= 0) {
            return;
        }
        // pushed apart (no speed added: it only parts them), at most a particle's width a pass
        float push = Math.min(depth, R) / (iA + iB) * 0.8f;
        A.ownVector(nx, ny, d);
        A.cx -= d[0] * push * iA;
        A.cy -= d[1] * push * iA;
        if (B != null) {
            B.ownVector(nx, ny, d);
            B.cx += d[0] * push * iB;
            B.cy += d[1] * push * iB;
        }
        float vn = (bvx - avx) * nx + (bvy - avy) * ny;
        if (vn >= 0) {
            return;   // already parting
        }
        float e = Math.max(0, Math.min(100, B == null ? A.bounce : (A.bounce + B.bounce) / 2)) / 100f;
        float j = -(1 + e) * vn / k;
        A.vx -= anx * j * iA;
        A.vy -= any * j * iA;
        A.w -= ca * j * iIA;
        if (B != null) {
            B.vx += bnx * j * iB;
            B.vy += bny * j * iB;
            B.w += cb * j * iIB;
        }
    }

    /** a piece kept out of the still walls and inside the canvas edge */
    private static void hold(Body b, AlcWalls still, boolean edge, float w, float h) {
        float[] p = new float[2], q = new float[2], nrm = new float[2];
        Touch wall = null, side = null;
        float co = (float) Math.cos(b.angle), si = (float) Math.sin(b.angle);
        for (int i = 0, st = stride(b); i < b.count(); i += st) {
            b.drawn(b.cx + co * b.lx[i] - si * b.ly[i], b.cy + si * b.lx[i] + co * b.ly[i], q);
            float x = q[0], y = q[1];
            if (still != null) {
                float dist = still.distance(x, y), gap = R + still.cell * 0.25f;
                if (dist < gap) {
                    still.normal(x, y, nrm);
                    if (nrm[0] != 0 || nrm[1] != 0) {
                        if (wall == null) {
                            wall = new Touch();
                        }
                        wall.px += x;
                        wall.py += y;
                        wall.nx -= nrm[0];   // from the piece to the wall
                        wall.ny -= nrm[1];
                        wall.depth = Math.max(wall.depth, gap - dist);
                        wall.n++;
                    }
                }
            }
            if (edge) {
                float ex = 0, ey = 0, dp = 0;
                if (x < R) {
                    ex = -1;
                    dp = R - x;
                } else if (x > w - R) {
                    ex = 1;
                    dp = x - (w - R);
                }
                if (y < R) {
                    ey = -1;
                    dp = Math.max(dp, R - y);
                } else if (y > h - R) {
                    ey = 1;
                    dp = Math.max(dp, y - (h - R));
                }
                if (dp > 0) {
                    if (side == null) {
                        side = new Touch();
                    }
                    side.px += x;
                    side.py += y;
                    side.nx += ex;
                    side.ny += ey;
                    side.depth = Math.max(side.depth, dp);
                    side.n++;
                }
            }
        }
        for (Touch t : new Touch[]{wall, side}) {
            if (t == null) {
                continue;
            }
            double nl = Math.hypot(t.nx, t.ny);
            if (nl < 1e-9) {
                continue;
            }
            resolve(b, null, (float) (t.px / t.n), (float) (t.py / t.n), (float) (t.nx / nl), (float) (t.ny / nl), t.depth);
        }
    }
}
