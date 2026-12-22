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
        need(AlcCost.units(t) > AlcCost.units(g), "a texture costs more than a gradient");
        need(AlcCost.units(null) == 0, "no shape costs nothing");

        need(AlcCost.leavesCard(AlcConstants.BLEND_LIGHTEN, false), "Lighten always leaves the card");
        need(!AlcCost.leavesCard(AlcConstants.BLEND_MULTIPLY, false) && AlcCost.leavesCard(AlcConstants.BLEND_MULTIPLY, true),
                "Multiply leaves the card only with effects or a see-through background");
        need(!AlcCost.leavesCard(AlcConstants.BLEND_ADD, true) && !AlcCost.leavesCard(AlcConstants.BLEND_NORMAL, true), "Normal and Add stay");

        need(AlcCost.strokesPerFrame(0) == Integer.MAX_VALUE && AlcCost.strokesPerFrame(16.7f / 25) == 25, "strokes that fill a 60 FPS frame");
        need("Light".equals(AlcCost.level(60, 99, false)) && "Medium".equals(AlcCost.level(59, 99, false))
                && "Medium".equals(AlcCost.level(20, 99, false)) && "Heavy".equals(AlcCost.level(19, 99, false))
                && "Heavy".equals(AlcCost.level(8, 99, false)) && "Very heavy".equals(AlcCost.level(7, 99, false)), "levels at 60 / 20 / 8");
        need("Light".equals(AlcCost.level(3, 1f, false)), "a stroke that settles within a second is Light");
        need("Very heavy".equals(AlcCost.level(500, 0, true)), "leaving the card is Very heavy");

        float before = AlcCost.msPerUnit();
        need(before > 0, "a starting factor before any show");
        for (int i = 0; i < 300; i++) {
            AlcCost.learn(10f, 20000f);
        }
        need(Math.abs(AlcCost.msPerUnit() - 10f / 20000f) < 10f / 20000f * 0.05f, "the factor learns this computer's frames");
        AlcCost.learn(5f, 0.5f);
        need(Math.abs(AlcCost.msPerUnit() - 10f / 20000f) < 10f / 20000f * 0.05f, "frames with almost nothing drawn are ignored");
        System.exit(bad == 0 ? 0 : 1);
    }
}
