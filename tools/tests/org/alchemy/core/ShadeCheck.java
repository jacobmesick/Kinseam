package org.alchemy.core;

import java.awt.BasicStroke;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Line2D;
import java.util.ArrayList;
import java.util.List;

/** Kinseam test: what the card needs to shade strokes (along the stroke, the Travel strips, the timings). */
public class ShadeCheck {

    static int failed;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            failed++;
        }
    }

    public static void main(String[] a) {
        // a ribbon: one closed outline, out along one side and back along the other
        Shape ribbon = new BasicStroke(20, BasicStroke.CAP_BUTT, BasicStroke.JOIN_BEVEL).createStrokedShape(new Line2D.Float(0, 0, 300, 0));
        float[] al = AlcGpuShade.along(ribbon, 0.25f);
        List<float[]> subs = AlcGpuShade.subpaths(ribbon, 0.25f);
        need(subs.size() == 1, "a ribbon is one outline (" + subs.size() + ")");
        float lo = 1, hi = 0;
        for (float v : al) {
            lo = Math.min(lo, v);
            hi = Math.max(hi, v);
        }
        need(al.length >= 4 && lo == 0 && Math.abs(hi - 1) < 1e-4, "along runs 0 to 1 (" + lo + ".." + hi + ")");
        // each point's along matches where it is along the line (within the ribbon's width at the ends)
        float[] p = subs.get(0);
        boolean matches = true;
        for (int i = 0; i < al.length; i++) {
            float want = p[2 * i] / 300f;
            if (Math.abs(al[i] - want) > 0.08f) {
                matches = false;
                System.out.println("  point " + i + " x=" + p[2 * i] + " along=" + al[i]);
            }
        }
        need(matches, "on both sides of a ribbon, along follows the line");

        // a Brush Lab ribbon (n points out, n back) with crowded points: by length, not by point count
        int cn = 53;
        float[] xs = new float[cn], ys = new float[cn], half = new float[cn];
        xs[0] = 0;
        xs[1] = 10;
        for (int i = 2; i < cn - 1; i++) {
            xs[i] = 10 + (i - 1) * 0.2f;   // 50 points in the next 10 px
        }
        xs[cn - 1] = 200;
        java.util.Arrays.fill(half, 3);
        GeneralPath r2 = new GeneralPath();
        AlcLab.ribbon(r2, xs, ys, cn, half);
        float[] a2 = AlcGpuShade.along(r2, 0.25f);
        float[] p2 = AlcGpuShade.subpaths(r2, 0.25f).get(0);
        boolean byLength = a2.length == 2 * cn;
        for (int i = 0; i < a2.length; i++) {
            if (Math.abs(a2[i] - p2[2 * i] / 200f) > 0.02f) {
                byLength = false;
                System.out.println("  point " + i + " x=" + p2[2 * i] + " along=" + a2[i]);
            }
        }
        need(byLength, "crowded points don't stretch along (it goes by length)");

        // dots and stamps: outline k of m is k / (m - 1)
        GeneralPath dots = new GeneralPath();
        for (int k = 0; k < 5; k++) {
            dots.append(new Ellipse2D.Float(k * 20, 0, 8, 8), false);
        }
        float[] a3 = AlcGpuShade.along(dots, 0.25f);
        List<float[]> s3 = AlcGpuShade.subpaths(dots, 0.25f);
        need(s3.size() == 5, "five dots are five outlines");
        boolean steps = true;
        int at = 0;
        for (int k = 0; k < s3.size(); k++) {
            for (int i = 0; i < s3.get(k).length / 2; i++) {
                if (Math.abs(a3[at++] - k / 4f) > 1e-5) {
                    steps = false;
                }
            }
        }
        need(steps, "dot k of 5 is at k / 4");
        GeneralPath one = new GeneralPath();
        one.moveTo(5, 5);
        float[] a4 = AlcGpuShade.along(one, 0.25f);
        need(a4.length == 1 && a4[0] == 0, "one point is at 0");
        need(AlcGpuShade.along(new GeneralPath(), 0.25f).length == 0, "an empty outline has no points");

        // the Travel strips: cover the stroke, carry along from 0 to 1
        float[] t = AlcGpuShade.travelTriangles(ribbon, false, 1, 0.25f);
        need(t.length > 0 && t.length % 9 == 0, "a ribbon's strip is whole triangles (" + t.length / 3 + " vertices)");
        float tlo = 1, thi = 0;
        boolean inside = true, follows = true;
        for (int i = 0; i < t.length; i += 3) {
            tlo = Math.min(tlo, t[i + 2]);
            thi = Math.max(thi, t[i + 2]);
            if (t[i] < -0.5f || t[i] > 300.5f || Math.abs(t[i + 1]) > 10.5f) {
                inside = false;
            }
            if (Math.abs(t[i + 2] - t[i] / 300f) > 0.08f) {
                follows = false;
            }
        }
        need(tlo == 0 && Math.abs(thi - 1) < 1e-4, "the strip's along runs 0 to 1 (" + tlo + ".." + thi + ")");
        need(inside, "the strip stays inside the ribbon");
        need(follows, "the strip's along follows the line");
        float[] tl = AlcGpuShade.travelTriangles(new Line2D.Float(0, 0, 100, 0), true, 4, 0.25f);
        boolean lineOk = tl.length > 0;
        for (int i = 0; i < tl.length; i += 3) {
            lineOk &= Math.abs(tl[i + 1]) <= 2.01f && Math.abs(tl[i + 2] - tl[i] / 100f) < 1e-3;
        }
        need(lineOk, "a stroked line's band is as wide as the line, along by length");
        float[] td = AlcGpuShade.travelTriangles(dots, false, 1, 0.25f);
        need(td.length > 0 && td[2] == 0 && td[td.length - 1] == 1, "dots: the first is at 0 and the last at 1");

        // which strokes need the card
        List<AlcShape> list = new ArrayList<AlcShape>();
        AlcShape flat = new AlcShape(new GeneralPath(ribbon), java.awt.Color.RED, 255, AlcConstants.STYLE_FILL, 1);
        list.add(flat);
        need(!AlcGpuShade.shaded(list), "only flat strokes: nothing to shade");
        AlcShape metal = new AlcShape(new GeneralPath(ribbon), java.awt.Color.RED, 255, AlcConstants.STYLE_FILL, 1);
        metal.setShading(AlcShape.SHADE_METAL, 0.6f, 0);
        list.add(metal);
        need(AlcGpuShade.shaded(list), "a Metal stroke needs shading");

        // the timings settle toward what the card reports
        AlcGpuShade.record(2f, 1f, 0.5f, 3);
        for (int i = 0; i < 40; i++) {
            AlcGpuShade.record(4f, 1f, 0.5f, 3);
        }
        float[] ms = AlcGpuShade.msLastFrame();
        need(Math.abs(ms[0] - 4f) < 0.1f && Math.abs(ms[1] - 1f) < 0.01f && Math.abs(ms[2] - 0.5f) < 0.01f,
                "Metal, Glass and Travel times (" + ms[0] + ", " + ms[1] + ", " + ms[2] + ")");
        need(AlcGpuShade.lastCount() == 3, "and how many strokes");
        need(!AlcGpuShade.ranLastFrame(), "no frame was shaded on the card here");
        // the jump flooding's first step: the power of two at or above the widest rim
        need(AlcGpuShade.firstStep(32) == 32 && AlcGpuShade.firstStep(33) == 64 && AlcGpuShade.firstStep(2.5f) == 4
                && AlcGpuShade.firstStep(0.3f) == 1, "the first jump covers the widest rim");
        System.out.println(failed == 0 ? "SHADE OK" : "SHADE FAILED " + failed);
        System.exit(failed == 0 ? 0 : 1);
    }
}
