package org.alchemy.core;

import java.awt.geom.GeneralPath;
import java.awt.geom.Rectangle2D;

/** Brush Lab maths: wire shapes, decay, path modifiers and mark geometry. */
public class LabMathCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static boolean near(double a, double b, double tol) {
        return Math.abs(a - b) <= tol;
    }

    public static void main(String[] args) {
        need(AlcLab.shape("straight", 0.5f) == 0.5f, "straight");
        need(AlcLab.shape("ease in", 0.5f) == 0.25f, "ease in");
        need(AlcLab.shape("ease out", 0.5f) == 0.75f, "ease out");
        need(AlcLab.shape("smooth", 0.5f) == 0.5f && AlcLab.shape("smooth", 1) == 1, "smooth");
        need(AlcLab.shape("step", 0.4f) == 0 && AlcLab.shape("step", 0.6f) == 1, "step");
        need(AlcLab.shape("invert", 0.2f) == 0.8f, "invert");
        need(AlcLab.shape("straight", 7) == 1 && AlcLab.shape("straight", -1) == 0, "clamped 0..1");
        need(AlcLab.shape("straight", Float.NaN) == 0, "NaN -> 0");

        AlcRecipe.Wire w = new AlcRecipe.Wire("L1.width", "Bass");
        w.from = 0.5f;
        w.to = 2;
        need(AlcLab.mult(w, 0) == 0.5f && AlcLab.mult(w, 1) == 2 && AlcLab.mult(w, 0.5f) == 1.25f, "mult from..to");
        w.to = -1;
        need(AlcLab.mult(w, 1) == -1, "negative to");

        need(AlcLab.envelope(0.1f, 0.9f, 16, 200) == 0.9f, "envelope rises at once");
        float e = AlcLab.envelope(1, 0, 200 * Math.log(2), 200);
        need(near(e, 0.5, 0.01), "envelope halves at decay*ln2: " + e);
        need(AlcLab.envelope(1, 0, 16, 0) == 0, "no decay -> follows");

        int n = 51;
        float[] xs = new float[n], ys = new float[n], zero = new float[n], ten = new float[n];
        for (int i = 0; i < n; i++) {
            xs[i] = i * 2;
            ys[i] = 100;
            ten[i] = 10;
        }
        float[][] p = AlcLab.modifyPath(xs, ys, n, 0, zero, zero, 80, 1);
        boolean same = true;
        for (int i = 0; i < n; i++) {
            same &= p[0][i] == xs[i] && p[1][i] == ys[i];
        }
        need(same, "no modifiers -> same path");
        p = AlcLab.modifyPath(xs, ys, n, 0, zero, ten, 80, 1);
        float maxOff = 0;
        for (int i = 0; i < n; i++) {
            maxOff = Math.max(maxOff, Math.abs(p[1][i] - 100));
        }
        need(near(maxOff, 10, 0.5), "wave 10 swings ~10 px: " + maxOff);
        p = AlcLab.modifyPath(xs, ys, n, 0, ten, zero, 80, 1);
        float[][] q = AlcLab.modifyPath(xs, ys, n, 0, ten, zero, 80, 1);
        boolean moved = false, repeat = true;
        for (int i = 0; i < n; i++) {
            moved |= Math.abs(p[1][i] - 100) > 0.5;
            repeat &= p[1][i] == q[1][i];
        }
        need(moved && repeat, "jitter moves the path, the same each time for one seed");
        float[] wob = ys.clone();
        for (int i = 0; i < n; i++) {
            wob[i] = 100 + (i % 2 == 0 ? 6 : -6);
        }
        p = AlcLab.modifyPath(xs, wob, n, 100, zero, zero, 80, 1);
        need(Math.abs(p[1][25] - 100) < 2 && p[1][0] == wob[0] && p[1][n - 1] == wob[n - 1], "smooth flattens wobbles, ends stay");

        need(AlcLab.taper(0, 50) == 0 && AlcLab.taper(1, 50) == 0 && AlcLab.taper(0.5f, 50) == 1, "taper 50: ends 0, middle 1");
        need(AlcLab.taper(0, 0) == 1, "taper 0: no change");

        GeneralPath g = new GeneralPath();
        float[] five = new float[n];
        java.util.Arrays.fill(five, 5);
        AlcLab.ribbon(g, xs, ys, n, five);
        Rectangle2D b = g.getBounds2D();
        need(near(b.getHeight(), 10, 0.01) && near(b.getWidth(), 100, 0.01), "ribbon 10 high, 100 long: " + b);

        GeneralPath[] lines = {new GeneralPath(), new GeneralPath(), new GeneralPath()};
        float[] one = new float[n];
        java.util.Arrays.fill(one, 1);
        AlcLab.lines(lines, xs, ys, n, 3, 6, one);
        need(near(lines[0].getBounds2D().getCenterY(), 94, 0.01) && near(lines[1].getBounds2D().getCenterY(), 100, 0.01)
                && near(lines[2].getBounds2D().getCenterY(), 106, 0.01), "3 lines, gap 6: -6, 0, +6");

        float[] s = new float[100];
        need(AlcLab.marks(xs, ys, n, 10, s, 100) == 11 && s[10] == 100, "11 marks every 10 px on 100 px");
        need(AlcLab.marks(xs, ys, n, 10, s, 4) == 4, "marks capped");
        float[] at = AlcLab.at(xs, ys, AlcLab.arc(xs, ys, n), n, 31);
        need(near(at[0], 31, 0.01) && near(at[1], 100, 0.01) && near(at[2], 0, 0.01), "at(31)");

        GeneralPath d = new GeneralPath();
        AlcLab.ribbon(d, new float[]{5}, new float[]{5}, 1, new float[]{3});
        need(near(d.getBounds2D().getWidth(), 6, 0.01), "one point -> a dot");
        need(AlcLab.marks(new float[]{5}, new float[]{5}, 1, 10, s, 100) == 1, "one point -> one mark");
        AlcLab.modifyPath(new float[]{5}, new float[]{5}, 1, 50, new float[]{3}, new float[]{3}, 80, 1);

        GeneralPath st = new GeneralPath();
        AlcLab.stamp(st, new GeneralPath(new java.awt.geom.Rectangle2D.Double(-0.5, -0.5, 1, 1)), 50, 60, 20, 0);
        need(near(st.getBounds2D().getCenterX(), 50, 0.01) && near(st.getBounds2D().getWidth(), 20, 0.01), "stamp placed and sized");

        // Tint: which of the colour steps a mark uses, and the colour mix
        need(AlcLab.tintSlot(0, 8) == 0 && AlcLab.tintSlot(100, 8) == 7 && AlcLab.tintSlot(50, 8) == 4, "tint slots 0, 4, 7");
        need(AlcLab.tintSlot(-5, 8) == 0 && AlcLab.tintSlot(250, 8) == 7, "tint slots clamped");
        java.awt.Color mid = AlcLab.mix(java.awt.Color.BLACK, java.awt.Color.WHITE, 0.5f);
        need(mid.getRed() == 128 && mid.getGreen() == 128 && mid.getBlue() == 128, "mix halfway: " + mid);
        need(AlcLab.mix(java.awt.Color.BLACK, java.awt.Color.WHITE, 2).equals(java.awt.Color.WHITE), "mix clamped");

        // Fill round: gradients, stretched and rough marks
        java.util.List<java.awt.Color> gst = java.util.Arrays.asList(new java.awt.Color(255, 0, 0), new java.awt.Color(0, 255, 0), new java.awt.Color(0, 0, 255));
        need(AlcLab.gradient(gst, 0).equals(gst.get(0)) && AlcLab.gradient(gst, 0.5f).equals(gst.get(1)) && AlcLab.gradient(gst, 1).equals(gst.get(2)), "gradient hits its stops");
        java.awt.Color gq = AlcLab.gradient(gst, 0.25f);
        need(near(gq.getRed(), 128, 1) && near(gq.getGreen(), 128, 1) && gq.getBlue() == 0, "gradient between the first two stops: " + gq);
        need(AlcLab.gradient(gst, -3).equals(gst.get(0)) && AlcLab.gradient(gst, 9).equals(gst.get(2)), "gradient clamps");
        need(AlcLab.gradient(java.util.Collections.singletonList(gst.get(1)), 0.7f).equals(gst.get(1)), "one stop is that colour");
        GeneralPath sm = new GeneralPath();
        AlcLab.mark(sm, AlcLab.circleUnit(), 100, 100, 10, 3, 0, 0, 1);
        Rectangle2D sb = sm.getBounds2D();
        need(near(sb.getWidth(), 30, 0.5) && near(sb.getHeight(), 10, 0.5), "stretch 3: three times as long as wide " + sb);
        GeneralPath r1 = new GeneralPath(), r2 = new GeneralPath();
        AlcLab.mark(r1, AlcLab.circleUnit(), 0, 0, 20, 1, 0, 100, 7);
        AlcLab.mark(r2, AlcLab.circleUnit(), 0, 0, 20, 1, 0, 100, 8);
        double maxR = 0, minR = 1e9;
        boolean differ = false;
        java.awt.geom.PathIterator i1 = r1.getPathIterator(null), i2 = r2.getPathIterator(null);
        float[] c1 = new float[6], c2 = new float[6];
        while (!i1.isDone() && !i2.isDone()) {
            int t1 = i1.currentSegment(c1);
            i2.currentSegment(c2);
            if (t1 != java.awt.geom.PathIterator.SEG_CLOSE) {
                double rr = Math.hypot(c1[0], c1[1]);
                maxR = Math.max(maxR, rr);
                minR = Math.min(minR, rr);
                differ |= Math.abs(c1[0] - c2[0]) > 0.01 || Math.abs(c1[1] - c2[1]) > 0.01;
            }
            i1.next();
            i2.next();
        }
        need(minR >= 5 && maxR <= 15 && maxR - minR > 1, "rough 100 stays within half to one and a half radius: " + minR + ".." + maxR);
        need(differ, "rough differs from mark to mark");
        GeneralPath tiny = new GeneralPath();
        AlcLab.mark(tiny, AlcLab.circleUnit(), 3, 3, 0.5f, 1, 1, 100, 2);
        Rectangle2D tb = tiny.getBounds2D();
        need(!Double.isNaN(tb.getWidth()) && tb.getWidth() > 0 && tb.getWidth() < 2, "a tiny rough mark is sane: " + tb);
        GeneralPath plainM = new GeneralPath(), plainS = new GeneralPath();
        AlcLab.mark(plainM, AlcStamps.labShapes().get(5), 50, 60, 12, 1, 0.7f, 0, 3);
        AlcLab.stamp(plainS, AlcStamps.labShapes().get(5), 50, 60, 12, 0.7f);
        need(plainM.getBounds2D().equals(plainS.getBounds2D()), "stretch 1, rough 0 is a plain stamp");

        // which colours a layer runs through: a palette, or your two colours
        java.awt.Color mc1 = new java.awt.Color(10, 20, 30), mc2 = new java.awt.Color(200, 100, 50);
        java.util.List<java.awt.Color> two = AlcLab.stops("", mc1, mc2);
        need(two.size() == 2 && two.get(0).equals(mc1) && two.get(1).equals(mc2), "no gradient: your two colours");
        need(AlcLab.stops("No Such Palette 123", mc1, mc2).equals(two), "a missing palette: your two colours");
        java.util.prefs.Preferences pp = java.util.prefs.Preferences.userRoot().node("org/alchemy/palettes");
        pp.put("LabCheck Three", "#ff0000,#00ff00,#0000ff");
        pp.put("LabCheck Empty", "");
        java.util.List<java.awt.Color> three = AlcLab.stops("LabCheck Three", mc1, mc2);
        need(three.size() == 3 && three.get(1).equals(new java.awt.Color(0, 255, 0)), "a palette's colours, in order: " + three);
        need(AlcLab.stops("LabCheck Empty", mc1, mc2).equals(two), "an empty palette: your two colours");
        pp.remove("LabCheck Three");
        pp.remove("LabCheck Empty");

        // a gradient name the palettes can't hold (too long, NUL): your two colours, no exception
        StringBuilder longName = new StringBuilder();
        for (int i = 0; i < 120; i++) {
            longName.append('x');
        }
        boolean threw = false;
        java.util.List<java.awt.Color> odd = null;
        try {
            odd = AlcLab.stops(longName.toString(), mc1, mc2);
            odd = AlcLab.stops("bad\u0000name", mc1, mc2);
        } catch (RuntimeException ex) {
            threw = true;
        }
        need(!threw && two.equals(odd), "an impossible palette name falls back to your two colours");

        // hit randoms: listed after Random/Noise, each with a count that only goes up
        java.util.List<String> src = java.util.Arrays.asList(AlcLab.sources());
        for (String h : new String[]{"Kick random", "Beat random", "Snare random", "Hat random", "Bar random"}) {
            need(src.contains(h) && AlcLab.isHit(h), h + " is a source");
            need(AlcLab.describe(h) != null && AlcLab.describe(h).length() > 10, h + " has a tooltip");
            need(AlcLab.hits(h) >= 0, h + " has a hit count");
        }
        need(src.indexOf("Kick random") > src.indexOf("Noise"), "hit randoms come after Noise");
        need(!AlcLab.isHit("Random") && !AlcLab.isHit("Kick") && AlcLab.hits("Kick") == 0, "other sources are not hit randoms");
        need(AlcLab.music("Kick random", 0) == 0, "a hit random is not a music level");
        // Gradient start: hold then blend
        need(AlcLab.hold(0.3f, 0) == 0.3f && AlcLab.hold(1, 0) == 1, "start 0 leaves the gradient as it was");
        need(AlcLab.hold(0.2f, 0.4f) == 0 && AlcLab.hold(0.4f, 0.4f) == 0, "before the start the first colour holds");
        need(Math.abs(AlcLab.hold(0.7f, 0.4f) - 0.5f) < 1e-4f && AlcLab.hold(1, 0.4f) == 1, "after it, it blends to the last by the end");
        need(AlcLab.hold(0.5f, 1) == 0 && AlcLab.hold(1, 1) == 1 && AlcLab.hold(0.5f, -1) == 0.5f, "start clamps");
        need(AlcLab.hold(Float.NaN, 0.2f) == 0 && AlcLab.hold(0.5f, Float.NaN) == 0.5f, "NaN is safe");
        // pins: a slider 0..100 along the setting's range
        AlcRecipe.Range sr = AlcRecipe.range("L1.stretch");
        need(AlcLab.toPin(sr, 0.2f) == 0 && AlcLab.toPin(sr, 6) == 100 && AlcLab.toPin(sr, 3.1f) == 50, "toPin at the ends and the middle");
        need(Math.abs(AlcLab.fromPin(sr, 50) - 3.1f) < 0.01f && AlcLab.fromPin(sr, 0) == 0.2f && AlcLab.fromPin(sr, 100) == 6f, "fromPin back");
        need(AlcLab.toPin(sr, 99) == 100 && AlcLab.toPin(sr, -5) == 0 && AlcLab.toPin(sr, Float.NaN) == 0 && AlcLab.fromPin(sr, 300) == 6f, "clamped, NaN -> 0");
        System.out.println(fails == 0 ? "LabMathCheck OK" : "LabMathCheck FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
