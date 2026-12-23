/*
 *  This file is part of the Kinseam project, a fork of Alchemy (GPL v3 or later).
 */
package org.alchemy.core;

/**
 * The Flag source: a stroke held at one end (or both) that bends and waves in the air - its own
 * wind and flutter plus the canvas fluid - and never stretches. It is a chain of nodes a few pixels
 * apart along the stroke, moved by position-based dynamics: each node is pulled toward the air's
 * velocity (Weight slows the pull), Droop pulls it down, then the links are put back to their
 * length and a softer link to the node after next keeps the drawn bend (Stiffness). The stroke's
 * points ride the chain by how far along it they are; offsets() gives their moves for the Flow layout.
 */
public final class AlcFlag {

    /** the air at a point (the canvas fluid), px per second */
    public interface Air {

        void velocity(float x, float y, float[] out);
    }

    public static final int PIN_START = 0, PIN_END = 1, PIN_BOTH = 2;
    public static final String[] PINS = {"start", "end", "both"};
    /** about this far apart, px */
    private static final float SPACING = 6;
    private static final int MAX_NODES = 300;
    private static final int ITERATIONS = 24;
    /** how far one flutter wave is, px */
    private static final float WAVE = 140;
    /** the pull of Droop 100, px/s^2 */
    private static final float GRAVITY = 900;

    /** px per second */
    public float wind;
    /** degrees from "along the line away from the pin", clockwise on screen */
    public float angle;
    /** 0..100 */
    public float flutter, stiffness = 30, droop, weight = 40;
    /** the Flow time ease: 1 full air, 0 none (it hangs and settles) */
    public float ease = 1;
    public boolean keepEdge = true;

    private final int m, n, pin;
    private final float[] bx, by, x, y, vx, vy, qx, qy, inv, r2, along, sx, sy;
    private final float seg;
    /** each stroke point: the node before it and how far on to the next */
    private final int[] nodeOf;
    private final float[] tOf;
    /** the way the line runs away from the pin, as drawn */
    private final float dirX, dirY;
    private final float phase;
    private float t;
    private final float[] air = new float[2];

    private AlcFlag(float[] xs, float[] ys, int n, int pin, long seed, float[] arc, float total) {
        this.n = n;
        this.pin = pin;
        int nodes = Math.min(MAX_NODES, Math.max(2, (int) Math.ceil(total / SPACING) + 1));
        m = nodes;
        seg = total / (m - 1);
        bx = new float[m];
        by = new float[m];
        int k = 0;
        for (int j = 0; j < m; j++) {
            float s = j * seg;
            while (k < n - 2 && arc[k + 1] < s) {
                k++;
            }
            float span = arc[k + 1] - arc[k];
            float f = span > 0 ? Math.max(0, Math.min(1, (s - arc[k]) / span)) : 0;
            bx[j] = xs[k] + (xs[k + 1] - xs[k]) * f;
            by[j] = ys[k] + (ys[k + 1] - ys[k]) * f;
        }
        bx[m - 1] = xs[n - 1];
        by[m - 1] = ys[n - 1];
        nodeOf = new int[n];
        tOf = new float[n];
        for (int i = 0; i < n; i++) {
            float u = Math.max(0, Math.min(m - 1, arc[i] / seg));
            int j = Math.min(m - 2, (int) u);
            nodeOf[i] = j;
            tOf[i] = u - j;
        }
        x = bx.clone();
        y = by.clone();
        vx = new float[m];
        vy = new float[m];
        qx = new float[m];
        qy = new float[m];
        sx = bx.clone();
        sy = by.clone();
        inv = new float[m];
        java.util.Arrays.fill(inv, 1);
        if (pin == PIN_START || pin == PIN_BOTH) {
            inv[0] = 0;
        }
        if (pin == PIN_END || pin == PIN_BOTH) {
            inv[m - 1] = 0;
        }
        r2 = new float[m];
        for (int j = 0; j + 2 < m; j++) {
            r2[j] = (float) Math.hypot(bx[j + 2] - bx[j], by[j + 2] - by[j]);
        }
        along = new float[m];
        for (int j = 0; j < m; j++) {
            along[j] = pin == PIN_END ? (m - 1 - j) * seg : j * seg;
        }
        float ddx = pin == PIN_END ? bx[0] - bx[m - 1] : bx[m - 1] - bx[0];
        float ddy = pin == PIN_END ? by[0] - by[m - 1] : by[m - 1] - by[0];
        float dl = (float) Math.hypot(ddx, ddy);
        if (dl < 1e-3f) {
            ddx = 1;
            ddy = 0;
            dl = 1;
        }
        dirX = ddx / dl;
        dirY = ddy / dl;
        phase = (float) ((seed * 0x9E3779B97F4A7C15L >>> 40) % 6283) / 1000f;
    }

    /** a flag from the stroke's points; null when there's nothing to wave (a dot) */
    public static AlcFlag make(float[] xs, float[] ys, int n, int pin, long seed) {
        if (n < 2) {
            return null;
        }
        float[] arc = new float[n];
        for (int i = 1; i < n; i++) {
            arc[i] = arc[i - 1] + (float) Math.hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1]);
        }
        if (arc[n - 1] < 1) {
            return null;
        }
        return new AlcFlag(xs, ys, n, Math.max(0, Math.min(2, pin)), seed, arc, arc[n - 1]);
    }

    /** one step of dt seconds; air is the canvas fluid (null: none); w, h the canvas */
    public void step(Air airAt, float w, float h, float dt) {
        if (dt <= 0) {
            return;
        }
        t += dt;
        double a = Math.toRadians(angle);
        float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
        float wx = dirX * ca - dirY * sa, wy = dirX * sa + dirY * ca;   // the wind's way
        float px = -wy, py = wx;   // across it
        float e = Math.max(0, Math.min(1, ease));
        float fl = Math.max(0, Math.min(100, flutter)) / 100f;
        float amp = fl * (0.5f * Math.abs(wind) + 60);
        float omega = (float) (2 * Math.PI * (0.8 + 1.6 * fl));
        float st = Math.max(0, Math.min(100, stiffness)) / 100f;
        float k = (float) (2 * Math.PI / (WAVE * (1 + 2 * st)));
        float wt = Math.max(0, Math.min(100, weight)) / 100f;
        float tau = 0.05f + 0.6f * (float) Math.pow(wt, 1.5);
        float pull = 1 - (float) Math.exp(-dt / tau);
        float g = Math.max(0, Math.min(100, droop)) / 100f * GRAVITY;
        float total = (m - 1) * seg;
        for (int j = 0; j < m; j++) {
            if (inv[j] == 0) {
                qx[j] = x[j];
                qy[j] = y[j];
                vx[j] = 0;
                vy[j] = 0;
                continue;
            }
            float ux = 0, uy = 0;
            if (airAt != null) {
                airAt.velocity(x[j], y[j], air);
                ux = air[0];
                uy = air[1];
            }
            // a wave running from the pin to the free end, growing along it, with a little wobble
            float s = along[j];
            float grow = total > 0 ? Math.min(1, 0.25f + s / total) : 1;
            float wave = (float) (Math.sin(k * s - omega * t + phase) + 0.3 * Math.sin(2.7 * k * s - 1.9 * omega * t + 2 * phase));
            ux = (ux + wx * wind) * e;
            uy = (uy + wy * wind) * e;
            vx[j] += (ux - vx[j]) * pull;
            vy[j] += (uy - vy[j]) * pull + g * dt;
            // flutter is the flag's own wobble: a push across the wind (Weight damps it, doesn't stop it)
            float push = amp * omega * grow * wave * e * dt;
            vx[j] += px * push;
            vy[j] += py * push;
            vx[j] *= 0.998f;
            vy[j] *= 0.998f;
            qx[j] = x[j] + vx[j] * dt;
            qy[j] = y[j] + vy[j] * dt;
        }
        float bendK = 0.01f + 0.6f * st * st;
        int passes = pin == PIN_BOTH ? ITERATIONS * 2 : ITERATIONS;
        for (int it = 0; it < passes; it++) {
            if (pin == PIN_END) {
                for (int j = m - 2; j >= 0; j--) {
                    link(j, j + 1, seg, 1);
                }
            } else {
                for (int j = 0; j + 1 < m; j++) {
                    link(j, j + 1, seg, 1);
                }
            }
            if (bendK > 0) {
                for (int j = 0; j + 2 < m; j++) {
                    link(j, j + 2, r2[j], bendK);
                }
            }
            if (keepEdge) {
                for (int j = 0; j < m; j++) {
                    if (inv[j] != 0) {
                        qx[j] = Math.max(0, Math.min(w, qx[j]));
                        qy[j] = Math.max(0, Math.min(h, qy[j]));
                    }
                }
            }
        }
        if (keepEdge) {
            for (int j = 0; j < m; j++) {
                if (inv[j] != 0) {
                    qx[j] = Math.max(0, Math.min(w, qx[j]));
                    qy[j] = Math.max(0, Math.min(h, qy[j]));
                }
            }
        }
        for (int j = 0; j < m; j++) {
            if (inv[j] == 0) {
                continue;
            }
            vx[j] = (qx[j] - x[j]) / dt;
            vy[j] = (qy[j] - y[j]) / dt;
            x[j] = qx[j];
            y[j] = qy[j];
        }
    }

    /** put nodes i and j back d apart, by share k (pinned nodes don't move) */
    private void link(int i, int j, float d, float k) {
        float wi = inv[i], wj = inv[j], ws = wi + wj;
        if (ws == 0) {
            return;
        }
        float ex = qx[j] - qx[i], ey = qy[j] - qy[i];
        float len = (float) Math.sqrt(ex * ex + ey * ey);
        if (len < 1e-6f) {
            return;
        }
        float c = (len - d) / len * k / ws;
        qx[i] += ex * c * wi;
        qy[i] += ey * c * wi;
        qx[j] -= ex * c * wj;
        qy[j] -= ey * c * wj;
    }

    /** each stroke point's move from where it was drawn */
    public void offsets(float[] dx, float[] dy) {
        for (int i = 0; i < n; i++) {
            int j = nodeOf[i];
            float f = tOf[i];
            dx[i] = (x[j] - bx[j]) * (1 - f) + (x[j + 1] - bx[j + 1]) * f;
            dy[i] = (y[j] - by[j]) * (1 - f) + (y[j + 1] - by[j + 1]) * f;
        }
    }

    /** the fastest node, px per second */
    public float speed() {
        float s = 0;
        for (int j = 0; j < m; j++) {
            s = Math.max(s, vx[j] * vx[j] + vy[j] * vy[j]);
        }
        return (float) Math.sqrt(s);
    }

    /** the chain's length now, px */
    public float length() {
        float s = 0;
        for (int j = 1; j < m; j++) {
            s += (float) Math.hypot(x[j] - x[j - 1], y[j] - y[j - 1]);
        }
        return s;
    }

    /** moved since it was last shown (and remember this as shown): it needs laying out again */
    public boolean moved() {
        boolean any = false;
        for (int j = 0; j < m; j++) {
            if (Math.abs(x[j] - sx[j]) > 0.05f || Math.abs(y[j] - sy[j]) > 0.05f) {
                any = true;
                break;
            }
        }
        if (any) {
            System.arraycopy(x, 0, sx, 0, m);
            System.arraycopy(y, 0, sy, 0, m);
        }
        return any;
    }

    /** nodes in the chain (for Brush Cost) */
    public int nodes() {
        return m;
    }
}
