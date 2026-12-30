package org.alchemy.core;

import java.awt.Color;
import java.awt.geom.GeneralPath;

/** The cost model: what makes a shape dear to draw, the levels, and the machine factor */
public class CostCheck {

    static int bad;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            bad++;
        }
    }

    static float sum(float[] f) {
        float t = 0;
        for (float x : f) {
            t += x;
        }
        return t;
    }

    static AlcShape poly(int segments, float size, int alpha, int style) {
        GeneralPath p = new GeneralPath();
        p.moveTo(0, 0);
        for (int i = 1; i <= segments; i++) {
            double a = i * 2 * Math.PI / segments;
            p.lineTo((float) (size / 2 + size / 2 * Math.cos(a)), (float) (size / 2 + size / 2 * Math.sin(a)));
        }
        p.closePath();
        AlcShape s = new AlcShape(new java.awt.Point(0, 0), Color.WHITE, alpha, style, 2);
        s.setPath(p);
        return s;
    }

    public static void main(String[] args) throws Exception {
        java.util.prefs.Preferences.userRoot().node("org/alchemy/cost").clear();
        float known = AlcCost.msPerUnit();
        need(Math.abs(AlcCost.msPerUnitNow(100000, 1f) * 100000 - 1f) < 1e-4f, "costing now: never more than the picture took to draw");
        need(AlcCost.msPerUnitNow(10, 5f) == known && AlcCost.msPerUnitNow(0, 5f) == known && AlcCost.msPerUnitNow(10, 0) == known, "and the learnt cost otherwise");
        // (60 strokes of each at 1920x1080 on an RTX 5090, less the 0.55 ms any frame takes: units as outlines, shapes, ms measured)
        Object[][] timed = {{"Moire", 1630000f, 120, 3.84f}, {"Frost", 140000f, 30828, 5.26f}, {"Silk Ribbon", 450000f, 5760, 1.45f}, {"Tessellation", 70000f, 1702, 0.49f}};
        for (Object[] m : timed) {
            float says = AlcCost.inkMs((Float) m[1], (Integer) m[2]), took = (Float) m[3];
            need(says > took * 0.66f && says < took * 1.5f, "the new engine draws " + m[0] + " in about what was measured: " + says + ", " + took);
        }
        AlcCostProbe.Result pr = new AlcCostProbe.Result();
        pr.measured = true;
        pr.units = 1194;
        pr.outlined = 1194;
        pr.shapes = 3;
        pr.flowMs = 5;
        float usual = pr.msPerStroke();
        pr.work = 0.0067f;
        need(usual > 5 && Math.abs(pr.msPerStroke() - AlcCost.inkMs(1194, 3) - 0.0067f) < 1e-6f, "the new engine: drawing and the brush's own timed work, Flow not counted twice");
        need(pr.strokes() > 300, "and many more strokes fit (" + pr.strokes() + ")");
        need(AlcCost.units(poly(100, 50, 255, AlcConstants.STYLE_FILL)) > AlcCost.units(poly(10, 50, 255, AlcConstants.STYLE_FILL)),
                "more segments cost more");
        need(AlcCost.units(poly(20, 400, 255, AlcConstants.STYLE_FILL)) > AlcCost.units(poly(20, 40, 255, AlcConstants.STYLE_FILL)),
                "a bigger fill costs more");
        need(AlcCost.units(poly(20, 200, 60, AlcConstants.STYLE_FILL)) > AlcCost.units(poly(20, 200, 255, AlcConstants.STYLE_FILL)),
                "a see-through fill costs more than an opaque one");
        need(AlcCost.units(poly(20, 200, 255, AlcConstants.STYLE_BOTH)) > AlcCost.units(poly(20, 200, 255, AlcConstants.STYLE_FILL)),
                "fill and outline cost more than the fill");
        AlcShape g = poly(20, 200, 255, AlcConstants.STYLE_FILL);
        g.setGradientPaint(new java.awt.GradientPaint(0, 0, Color.RED, 100, 0, Color.BLUE));
        need(AlcCost.units(g) > AlcCost.units(poly(20, 200, 255, AlcConstants.STYLE_FILL)), "a gradient costs more than a flat colour");
        AlcShape t = poly(20, 200, 255, AlcConstants.STYLE_FILL);
        t.setGrain("paper", 1, 100);
        need(Math.abs(AlcCost.breakdown(t, false)[AlcCost.PAINT] - AlcCost.breakdown(g, false)[AlcCost.PAINT])
                < AlcCost.breakdown(g, false)[AlcCost.AREA] * 0.2f, "on the processor a texture and a solid gradient cost about the same");
        need(AlcCost.units(t) > AlcCost.breakdown(g, true)[AlcCost.AREA] + AlcCost.breakdown(g, true)[AlcCost.PAINT]
                + AlcCost.breakdown(g, true)[AlcCost.EDGES], "on the graphics card a texture costs more than a gradient");
        need(AlcCost.units(null) == 0, "no shape costs nothing");
        float[] parts = AlcCost.breakdown(t);
        float sum = 0;
        for (float f : parts) {
            sum += f;
        }
        need(parts.length == AlcCost.PARTS.length && Math.abs(sum - AlcCost.units(t)) < 0.01f, "the breakdown adds up to the cost");
        need(parts[AlcCost.PAINT] > 0 && AlcCost.breakdown(poly(20, 200, 255, AlcConstants.STYLE_FILL))[AlcCost.PAINT] == 0,
                "the texture shows in the breakdown, a flat fill has none");
        need(AlcCost.breakdown(poly(20, 200, 60, AlcConstants.STYLE_FILL))[AlcCost.SEE_THROUGH] > 0, "see-through shows in the breakdown");
        AlcShape moving1 = poly(20, 200, 255, AlcConstants.STYLE_FILL), moving2 = poly(20, 200, 255, AlcConstants.STYLE_FILL);
        need(AlcCostProbe.print(moving1) == AlcCostProbe.print(moving2), "the same shape prints the same");
        moving2.setPath(poly(20, 210, 255, AlcConstants.STYLE_FILL).getPath());
        need(AlcCostProbe.print(moving1) != AlcCostProbe.print(moving2), "a shape that moved prints differently");
        AlcCostProbe.Watch w = new AlcCostProbe.Watch(1000);
        java.util.List<AlcShape> list = new java.util.ArrayList<AlcShape>();
        list.add(moving1);
        w.sample(1000, list);
        w.sample(1500, list);
        list.set(0, moving2);
        w.sample(1800, list);
        w.sample(2500, list);
        need(Math.abs(w.settleSeconds() - 0.8f) < 0.001f, "the watch finds the last change after letting go (0.8 s)");
        need(!w.settled(3000) && w.settled(1800 + AlcCostProbe.QUIET_MS), "settled once quiet for a while");
        list.add(poly(5, 5, 255, AlcConstants.STYLE_FILL));
        w.sample(2600, list);
        need(Math.abs(w.settleSeconds() - 1.6f) < 0.001f, "a new shape counts as a change");

        need(AlcCost.leavesCard(AlcConstants.BLEND_LIGHTEN, false), "Lighten always leaves the card");
        need(!AlcCost.leavesCard(AlcConstants.BLEND_MULTIPLY, false) && AlcCost.leavesCard(AlcConstants.BLEND_MULTIPLY, true),
                "Multiply leaves the card only with effects or a see-through background");
        need(!AlcCost.leavesCard(AlcConstants.BLEND_ADD, true) && !AlcCost.leavesCard(AlcConstants.BLEND_NORMAL, true), "Normal and Add stay");

        need(AlcCost.strokesPerFrame(0) == Integer.MAX_VALUE && AlcCost.strokesPerFrame(16.7f / 25) == 25, "strokes that fill a 60 FPS frame");
        need("Light".equals(AlcCost.level(60, 99, false)) && "Medium".equals(AlcCost.level(59, 99, false))
                && "Medium".equals(AlcCost.level(20, 99, false)) && "Heavy".equals(AlcCost.level(19, 99, false))
                && "Heavy".equals(AlcCost.level(8, 99, false)) && "Very heavy".equals(AlcCost.level(7, 99, false)), "levels at 60 / 20 / 8");
        need("Light".equals(AlcCost.level(30, 1f, false)) && "Medium".equals(AlcCost.level(10, 0.5f, false))
                && "Heavy".equals(AlcCost.level(3, 0f, false)), "a stroke that settles within a second is one level lighter");
        need("Very heavy".equals(AlcCost.level(500, 0, true)), "leaving the card is Very heavy");

        float before = AlcCost.msPerUnit();
        need(before > 0, "a starting factor before any show");
        // frames cost a fixed part (effects, Spout, the cached picture) plus a part per unit of moving strokes:
        // only the part per unit is the factor
        float k = 0.0002f;
        float[] us = {0, 5000, 20000, 50000};
        for (int i = 0; i < 400; i++) {
            AlcCost.learn(3f + k * us[i % 4], us[i % 4]);
        }
        need(Math.abs(AlcCost.msPerUnit() - k) < k * 0.1f, "the factor is the cost per unit, not the fixed part: " + AlcCost.msPerUnit());
        for (int i = 0; i < 300; i++) {
            AlcCost.learn(13f, 1000f);   // effects turned on, one light stroke moving: says nothing about the strokes
        }
        need(Math.abs(AlcCost.msPerUnit() - k) < k * 0.1f, "a slow frame with little moving doesn't make every brush look heavy: " + AlcCost.msPerUnit());
        // gradients: measured on the processor (Java2D, one 600x400 fill): about 3x a flat fill solid,
        // 6.4x see-through; on the graphics card a gradient is a mode of the same shader: about free
        AlcShape gs = poly(20, 400, 255, AlcConstants.STYLE_FILL);
        gs.setGradientPaint(new java.awt.GradientPaint(0, 0, Color.ORANGE, 400, 0, Color.BLUE));
        float[] cpu = AlcCost.breakdown(gs, false), card = AlcCost.breakdown(gs, true);
        float area = cpu[AlcCost.AREA];
        need(Math.abs((cpu[AlcCost.AREA] + cpu[AlcCost.PAINT]) / area - 3f) < 0.2f, "a solid gradient on the processor: about 3x a flat fill");
        need(card[AlcCost.PAINT] < area * 0.1f, "on the graphics card a gradient costs about nothing more");
        AlcShape gt = poly(20, 400, 120, AlcConstants.STYLE_FILL);
        gt.setGradientPaint(new java.awt.GradientPaint(0, 0, Color.ORANGE, 400, 0, Color.BLUE));
        float[] cpuT = AlcCost.breakdown(gt, false);
        float fill = cpuT[AlcCost.AREA] + cpuT[AlcCost.PAINT] + cpuT[AlcCost.SEE_THROUGH];
        need(Math.abs(fill / area - 6.4f) < 0.4f, "a see-through gradient on the processor: about 6.4x a solid flat fill: " + fill / area);
        need(cpuT[AlcCost.PAINT] > 0, "and its gradient share is named, for the Weight box");
        // with no graphics card in use (as in this check), shapes are scored as the processor draws them
        need(AlcCost.units(gs) == sum(cpu), "units() follows where the frame is drawn");
        // the canvas teaches the factor: units of the strokes still moving (settled ones are cached)
        if (Alchemy.preferences == null) {
            Alchemy.preferences = new AlcPreferences();
        }
        AlcCanvas c = new AlcCanvas(true);
        c.setSize(400, 300);
        c.shapes.add(poly(20, 100, 255, AlcConstants.STYLE_FILL));
        c.shapes.add(poly(20, 100, 60, AlcConstants.STYLE_FILL));
        float u = c.movingUnits();
        need(Math.abs(u - AlcCost.units(c.shapes.get(0)) - AlcCost.units(c.shapes.get(1))) < 0.01f, "new strokes count as moving");
        // the live split, by the brush that drew each stroke
        c.shapes.get(0).costName = "Ink Bleed";
        c.shapes.get(1).costName = "Ribbon";
        c.shapes.add(poly(10, 100, 255, AlcConstants.STYLE_FILL));
        c.shapes.get(2).costName = "Ink Bleed";
        java.util.List<java.util.Map.Entry<String, float[]>> by = c.costByBrush();
        need(by.size() == 2 && by.get(0).getKey().equals("Ink Bleed") && by.get(0).getValue()[1] == 2,
                "the live split: per brush, dearest first, with its moving strokes");
        need("Shapes".equals(AlcCanvas.costName("Shapes")) && AlcCanvas.costName(null) == null,
                "the live split names a brush by its name (and copes with none)");
        // the brush list measures in the background only when nothing on the canvas is moving and frames are quick
        need(!AlcBrushCosts.roomToMeasure(c, 2f), "not while strokes are moving on the canvas");
        AlcCanvas still = new AlcCanvas(true);
        need(AlcBrushCosts.roomToMeasure(still, 2f) && !AlcBrushCosts.roomToMeasure(still, 12f), "only while frames are quick");
        System.exit(bad == 0 ? 0 : 1);
    }
}
