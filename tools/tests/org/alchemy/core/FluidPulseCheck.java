package org.alchemy.core;

/** The canvas fluid's source term (Pulse): a source pushes out, a sink pulls in, closer is faster, balanced. Headless. */
public class FluidPulseCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static final int W = 960, H = 600, ACROSS = 96;

    static AlcFluid water() {
        AlcFluid f = new AlcFluid(W, H, ACROSS);
        f.curl = 0;
        f.thickness = 0;
        return f;
    }

    /** +q over the 3x3 cells round the canvas middle; the rest -q * 9 / (others) when balanced, else 0 */
    static float[] block(AlcFluid f, float q, boolean balanced) {
        float[] m = new float[f.nx * f.ny];
        int ci = f.nx / 2, cj = f.ny / 2;   // 0-based
        int others = m.length - 9;
        for (int j = 0; j < f.ny; j++) {
            for (int i = 0; i < f.nx; i++) {
                boolean in = Math.abs(i - ci) <= 1 && Math.abs(j - cj) <= 1;
                m[i + f.nx * j] = in ? q : balanced ? -q * 9f / others : 0;
            }
        }
        return m;
    }

    /** the middle of the block, px */
    static float mx(AlcFluid f) {
        return (f.nx / 2 + 0.5f) * f.cell;
    }

    static float my(AlcFluid f) {
        return (f.ny / 2 + 0.5f) * f.cell;
    }

    static float u(AlcFluid f, float x, float y) {
        float[] o = new float[2];
        f.sample(x, y, o);
        return o[0];
    }

    static float speed(AlcFluid f, float x, float y) {
        float[] o = new float[2];
        f.sample(x, y, o);
        return (float) Math.hypot(o[0], o[1]);
    }

    static void run(AlcFluid f, int steps) {
        for (int k = 0; k < steps; k++) {
            f.step();
        }
    }

    public static void main(String[] a) {
        // the flux rule: a 3x3-cell block (30 px a side) breathing out 400 px/s at its edge
        AlcFluid f = water();
        float side = 3 * f.cell, q = 400f * (4 * side) / (side * side);
        f.setSource(block(f, q, true));
        need(f.hasSource(), "a source is set");
        run(f, 30);
        float x = mx(f), y = my(f), c = f.cell;
        float right = u(f, x + 5 * c, y), left = u(f, x - 5 * c, y);
        need(right > 0 && left < 0, "a source pushes outwards (right " + right + ", left " + left + ")");
        float near = speed(f, x + 4 * c, y), far = speed(f, x + 12 * c, y);
        need(near > 1.5f * far, "closer is faster (" + near + " at 4 cells, " + far + " at 12)");
        float edge = u(f, x + 1.5f * c, y);
        need(edge > 250 && edge < 550, "the speed is to scale: about 400 px/s at the edge (" + edge + ")");

        AlcFluid s = water();
        s.setSource(block(s, -q, true));
        run(s, 30);
        right = u(s, x + 5 * c, y);
        left = u(s, x - 5 * c, y);
        need(right < 0 && left > 0, "a sink pulls inwards (right " + right + ", left " + left + ")");

        // the fluid balances an unbalanced source itself on a closed canvas
        AlcFluid b = water();
        b.edge = true;
        b.setSource(block(b, q, false));
        run(b, 600);
        float most = b.maxSpeed();
        need(!Float.isNaN(most) && most < 5000, "closed canvas stays balanced (fastest " + most + " px/s after 600 steps)");
        need(u(b, x + 5 * c, y) > 0, "and still pushes outwards");

        // a source round a wall (a rock where the stroke is): in the open cells round it
        AlcFluid r = water();
        AlcWalls w = new AlcWalls(W, H, ACROSS);
        w.begin();
        w.fill(new java.awt.geom.Ellipse2D.Float(x - 15, y - 15, 30, 30));
        w.end();
        r.setWalls(w, 1);
        float[] ring = new float[r.nx * r.ny];
        int ci = r.nx / 2, cj = r.ny / 2, n = 0;
        for (int j = 0; j < r.ny; j++) {
            for (int i = 0; i < r.nx; i++) {
                int d = Math.max(Math.abs(i - ci), Math.abs(j - cj));
                if (d == 3) {
                    ring[i + r.nx * j] = 1;
                    n++;
                }
            }
        }
        for (int k = 0; k < ring.length; k++) {
            ring[k] = ring[k] > 0 ? q * 9f / n : 0;
        }
        r.setSource(ring);
        run(r, 30);
        right = u(r, x + 6 * c, y);
        left = u(r, x - 6 * c, y);
        need(right > 0 && left < 0, "a walled source still pushes (right " + right + ", left " + left + ")");

        AlcFluid z = water();
        z.setSource(new float[5]);
        need(!z.hasSource(), "a wrong-size map is ignored");
        z.setSource(block(z, q, true));
        z.setSource(null);
        need(!z.hasSource(), "null clears the source");

        System.out.println(fails == 0 ? "FLUIDPULSE OK" : "FLUIDPULSE FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
