package org.alchemy.core;

import java.util.Arrays;

/** The pen's own nodes: Pressure curve, Press attack, Dwell, Stroke direction, Lean direction */
public class PenNodesCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static AlcGraphRun run(String type, String sets, AlcGraphParts.Ink k) {
        return GraphRunCheck.run("node x " + type + " 0 0\n" + sets
                + "node r ribbon 0 0\nset r.width = 30\nwire pen.o -> r.a\nwire x.o -> r.width\nnode l layer 0 0\nwire r.o -> l.a\nwire l.o -> out.1\n", k, new AlcGraphPins());
    }

    /** what the node says at each point */
    static float[] says(AlcGraphRun r) {
        AlcGraphParts.At p = new AlcGraphParts.At();
        float[] v = new float[r.ink.n];
        for (int i = 0; i < v.length; i++) {
            p.ink = i;
            v[i] = ((AlcGraphNodes.Sig) r.op("x")).at(p);
        }
        return v;
    }

    static float[] says(String type, String sets, AlcGraphParts.Ink k) {
        AlcGraphRun r = run(type, sets, k);
        GraphRunCheck.frame(r, new GraphRunCheck.Fake(), 100);
        need(r.op("x").failed == null, type + " works");
        return says(r);
    }

    static boolean near(float a, double b) {
        return Math.abs(a - b) < 0.02;
    }

    /** a stroke of n points a frame apart, going right */
    static AlcGraphParts.Ink ink(int n) {
        AlcGraphParts.Ink k = GraphRunCheck.ink(n, 7);
        for (int i = 0; i < n; i++) {
            k.xs[i] = 50 + i * 4;
            k.ys[i] = 200;
            k.ts[i] = i * 8;
        }
        k.raw = new float[n];
        Arrays.fill(k.raw, 0.5f);
        return k;
    }

    static float most(float[] v, int from, int to) {
        float m = 0;
        for (int i = from; i < to; i++) {
            m = Math.max(m, v[i]);
        }
        return m;
    }

    public static void main(String[] args) {
        // ---- Pressure curve: the pen's own pressure, before Kinseam squares it
        AlcGraphParts.Ink k = ink(5);
        k.raw = new float[]{0, 0.25f, 0.5f, 0.75f, 1};
        float[] v = says("pencurve", "", k), soft = says("pencurve", "set x.feel = soft\n", k), firm = says("pencurve", "set x.feel = firm\n", k);
        need(near(v[0], 0) && near(v[1], 0.25) && near(v[2], 0.5) && near(v[4], 1), "normal: half a press is half " + Arrays.toString(v));
        need(near(soft[1], 0.5) && near(soft[4], 1) && soft[2] > 0.65, "soft: a light touch goes far " + Arrays.toString(soft));
        need(firm[2] < 0.3 && near(firm[4], 1), "firm: it takes a real press " + Arrays.toString(firm));
        v = says("pencurve", "set x.full = 50\n", k);
        need(near(v[1], 0.5) && near(v[2], 1) && near(v[4], 1), "Full at 50: half a press is all of it");
        k.raw = null;
        need(near(says("pencurve", "", k)[0], k.ps[0]), "a stroke without it uses the pressure it has");

        // ---- Press attack: how suddenly
        k = ink(200);
        for (int i = 0; i < 200; i++) {
            k.raw[i] = Math.min(0.8f, i * 0.008f);   // 0.8 in 800 ms
        }
        float gentle = most(says("penattack", "", k), 0, 200);
        for (int i = 0; i < 200; i++) {
            k.raw[i] = i < 100 ? 0.1f : Math.min(0.9f, 0.1f + (i - 100) * 0.3f);   // a stab in the middle
        }
        v = says("penattack", "", k);
        need(gentle < 0.2, "leaning in slowly is hardly an attack: " + gentle);
        need(most(v, 98, 110) > 0.95, "a stab is: " + most(v, 98, 110));
        need(v[60] < 0.05 && v[199] < 0.05, "only where it was, then it falls away: " + v[60] + " " + v[199]);
        need(v[120] < v[110] && v[120] > 0.2, "over its Fall time");
        need(says("penattack", "set x.ms = 2000\n", k)[199] > 0.25, "a longer Fall lasts longer");
        k.raw[0] = 0.9f;
        Arrays.fill(k.raw, 0, 200, 0.9f);
        v = says("penattack", "set x.where = the whole stroke\n", k);
        need(v[0] > 0.95 && v[199] > 0.95, "The whole stroke: how it landed counts all along");
        k.hit = new float[200];
        Arrays.fill(k.hit, 0);
        k.hit[0] = 0.25f;
        v = says("penattack", "", k);
        need(near(v[0], 0.5) && v[199] < 0.05, "what the tablet felt between two points counts: " + v[0]);

        // ---- Dwell: how long it stayed
        k = ink(100);
        for (int i = 50; i < 100; i++) {
            k.ts[i] += 1200;   // it rested a second and more at point 49
        }
        v = says("dwell", "", k);
        need(v[49] > 0.95, "a rest of a second is all of it: " + v[49]);
        need(v[46] > 0.2 && v[46] < v[49] && v[52] > 0.2 && v[20] == 0 && v[80] == 0, "it spreads around the place, no further " + v[46] + " " + v[52]);
        need(says("dwell", "set x.full = 3000\n", k)[49] < 0.5, "a longer Full after needs a longer rest");
        v = says("dwell", "set x.spread = 100\n", k);
        need(v[30] > 0 && v[20] == 0, "Spread is how far, in pixels");
        k = ink(100);
        need(most(says("dwell", "", k), 0, 100) == 0, "a stroke that never rests has none");
        // held still, right now
        k = ink(30);
        k.born = GraphRunCheck.now - 240;
        k.down = true;
        AlcGraphRun r = run("dwell", "", k);
        GraphRunCheck.frame(r, new GraphRunCheck.Fake(), 100);
        float was = says(r)[29];
        boolean grew = true;
        for (int i = 0; i < 40; i++) {
            GraphRunCheck.frame(r, new GraphRunCheck.Fake(), 100);
            grew &= i < 14 || r.grew();
        }
        float half = says(r)[29];
        need(was == 0 && half > 0.2 && half < 0.8 && grew, "it grows while the pen is held still: " + was + " > " + half);
        for (int i = 0; i < 60; i++) {
            GraphRunCheck.frame(r, new GraphRunCheck.Fake(), 100);
        }
        need(says(r)[29] > 0.95 && !r.grew(), "then it is full, and rests");
        k.down = false;
        for (int i = 0; i < 100; i++) {
            GraphRunCheck.frame(r, new GraphRunCheck.Fake(), 100);
        }
        need(says(r)[29] > 0.95 && !r.lives() && !r.changed(), "and stays after the pen lifts, costing nothing");
        need(most(says("dwell", "", k), 0, 30) > 0.95, "a brush made again from the same stroke still has it");

        // ---- Stroke direction
        k = ink(120);
        for (int i = 0; i < 120; i++) {   // right, then down, then left, then up
            int side = i / 30, at = i % 30;
            k.xs[i] = side == 0 ? 100 + at * 4 : side == 1 ? 220 : side == 2 ? 220 - at * 4 : 100;
            k.ys[i] = side == 0 ? 100 : side == 1 ? 100 + at * 4 : side == 2 ? 220 : 220 - at * 4;
        }
        v = says("strokedirection", "", k);
        need(near(v[15], 0.5) && near(v[45], 1) && near(v[75], 0.5) && near(v[105], 0), "down is full, up is none, sideways half " + v[15] + " " + v[45] + " " + v[75] + " " + v[105]);
        v = says("strokedirection", "set x.toward = 90\nset x.within = 90\n", k);
        need(near(v[15], 1) && near(v[45], 0) && near(v[75], 0) && near(v[105], 0), "Toward the right, within 90: only the right");
        v = says("strokedirection", "set x.toward = 0\nset x.counts = both ways\n", k);
        need(near(v[15], 0) && near(v[45], 1) && near(v[75], 0) && near(v[105], 1), "both ways: up and down alike, a flat nib");
        v = says("strokedirection", "set x.toward = 359\n", k);
        float w = says("strokedirection", "set x.toward = 1\n", k)[105];
        need(Math.abs(v[105] - w) < 0.01 && w > 0.95, "no jump where the circle closes");
        for (int i = 1; i < 30; i++) {
            k.xs[i] = 100;
        }
        need(near(says("strokedirection", "", ink(1))[0], 0.5), "a tap goes nowhere: the middle");

        // ---- Lean direction
        k = ink(40);
        need(near(says("leandirection", "", k)[5], 0.5), "a mouse doesn't lean: the middle");
        k.lean = new float[40];
        for (int i = 0; i < 40; i++) {
            k.lean[i] = (float) Math.toRadians(i < 20 ? 90 : 270);
            k.tilt[i] = 0.6f;
        }
        v = says("leandirection", "", k);
        need(near(v[5], 1) && near(v[30], 0), "leaning right is full, left none " + v[5] + " " + v[30]);
        Arrays.fill(k.tilt, 0.02f);
        v = says("leandirection", "", k);
        need(v[5] < 0.6 && v[30] > 0.4, "a pen that stands up has no direction worth following: near the middle");
        k.lean[5] = Float.NaN;
        need(near(says("leandirection", "", k)[5], 0.5), "and one that doesn't say, the middle");
        need(near(AlcPenSense.lean(0.5f, 0), Math.PI / 2) && near(AlcPenSense.lean(0, -0.5f), 0) && near(AlcPenSense.lean(0, 0.5f), Math.PI)
                && Float.isNaN(AlcPenSense.lean(0, 0)), "tilt to compass: right, up (away from you), toward you, upright");

        // ---- what the tablet reports between two points
        AlcPenSense s = new AlcPenSense();
        need(s.attack() == -1, "no tablet: nothing felt");
        for (int i = 0; i <= 5; i++) {
            s.report(i * 0.16f, true, 1000 + i * 5);
        }
        float a = s.attack();
        need(a > 0.4 && s.attack() == 0, "a stab in 25 ms: " + a + ", and it is told once");
        s.release();
        for (int i = 0; i <= 100; i++) {
            s.report(i * 0.008f, true, 3000 + i * 5);
        }
        need(s.attack() < 0.1, "leaning in for half a second");
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
