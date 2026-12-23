package org.alchemy.core;

import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.util.Collections;
import java.util.List;

/** A stroke's Pulse source map (AlcPulse): zero-sum, source round the shape, the sink at Reach. Headless. */
public class AlcPulseCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static final int NX = 96, NY = 60;
    static final float CELL = 10, CX = 480, CY = 300;

    static float at(float[] m, float x, float y) {
        int i = (int) (x / CELL), j = (int) (y / CELL);
        return m[i + NX * j];
    }

    static double sum(float[] m, boolean positive) {
        double s = 0;
        for (float v : m) {
            if (positive ? v > 0 : v < 0) {
                s += v;
            }
        }
        return s;
    }

    public static void main(String[] a) {
        List<Shape> circle = Collections.<Shape>singletonList(new Ellipse2D.Float(CX - 30, CY - 30, 60, 60));
        float[] all = AlcPulse.map(circle, null, NX, NY, CELL, 0);
        float[] ring = AlcPulse.map(circle, null, NX, NY, CELL, 200);
        for (float[] m : new float[][]{all, ring}) {
            double pos = sum(m, true), neg = sum(m, false);
            need(pos > 0 && Math.abs(pos + neg) < 1e-3 * pos, "sums to zero (" + pos + " out, " + neg + " in)");
        }
        // the source's flux is the shape's outline: pos * cell^2 = 2 pi 30
        double flux = sum(all, true) * CELL * CELL;
        need(Math.abs(flux - 2 * Math.PI * 30) < 0.15 * 2 * Math.PI * 30, "the source's flux is its outline's length (" + flux + ")");
        need(at(all, CX, CY) > 0 && at(all, CX + 35, CY) > 0 && at(all, CX, CY - 35) > 0, "source in and round the shape");
        need(at(all, CX + 300, CY) < 0, "reach 0: taken back far away");
        float far1 = at(all, CX + 300, CY), far2 = at(all, 50, 50);
        need(Math.abs(far1 - far2) < 1e-9, "reach 0 takes it back evenly everywhere (" + far1 + ", " + far2 + ")");
        boolean ringHas = false;
        for (float x = CX + 220; x <= CX + 260; x += CELL) {
            ringHas |= at(ring, x, CY) < 0;
        }
        need(ringHas, "the sink is at Reach (about 200 px out from the source)");
        boolean between = true;
        for (float x = CX + 100; x <= CX + 180; x += CELL) {
            between &= at(ring, x, CY) == 0;
        }
        need(between && at(ring, CX + 400, CY) == 0, "and nowhere else");
        // a wall under the stroke: the source goes in the open cells round it
        boolean[] solid = new boolean[NX * NY];
        for (int j = 0; j < NY; j++) {
            for (int i = 0; i < NX; i++) {
                float x = (i + 0.5f) * CELL - CX, y = (j + 0.5f) * CELL - CY;
                solid[i + NX * j] = x * x + y * y < 30 * 30;
            }
        }
        float[] walled = AlcPulse.map(circle, solid, NX, NY, CELL, 0);
        need(at(walled, CX, CY) == 0, "no source in a wall cell");
        boolean round = false;
        for (float x = CX + 25; x <= CX + 45; x += CELL) {
            round |= at(walled, x, CY) > 0;
        }
        need(round && Math.abs(sum(walled, true) * CELL * CELL - flux) < 1e-3 * flux, "it goes round the wall, the same flux");
        // Reach clamps: below 2 cells it is 2 cells; past the canvas it is the whole canvas
        float[] tiny = AlcPulse.map(circle, null, NX, NY, CELL, 1);
        need(sum(tiny, false) < 0 && at(tiny, CX + 300, CY) == 0, "a tiny Reach is a ring close by");
        float[] huge = AlcPulse.map(circle, null, NX, NY, CELL, 5000);
        need(Math.abs(at(huge, CX + 300, CY) - far1) < 1e-9, "a Reach past the canvas is the whole canvas");
        need(AlcPulse.map(Collections.<Shape>emptyList(), null, NX, NY, CELL, 0) == null, "no shapes: no map");
        System.out.println(fails == 0 ? "ALCPULSE OK" : "ALCPULSE FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
