package org.alchemy.core;

import java.awt.Color;
import java.awt.geom.GeneralPath;

/** Brush Lab Wear (life.wear...): this brush's strokes crumble, thin and fade away over some bars. */
public class WearCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static AlcShape square(int alpha) {
        GeneralPath g = new GeneralPath();
        g.moveTo(0, 0);
        g.lineTo(100, 0);
        g.lineTo(100, 100);
        g.lineTo(0, 100);
        g.closePath();
        return new AlcShape(g, new Color(255, 0, 0), alpha, AlcConstants.STYLE_FILL, 1);
    }

    static double area(java.awt.Shape s) {
        int n = 0;
        for (int x = 0; x < 100; x += 2) {
            for (int y = 0; y < 100; y += 2) {
                if (s.contains(x + 1, y + 1)) {
                    n++;
                }
            }
        }
        return n / 2500.0;
    }

    public static void main(String[] args) {
        // ---- the recipe
        AlcRecipe fresh = new AlcRecipe();
        need(!AlcRecipe.wears(fresh), "a new brush doesn't wear");
        need(fresh.get("life.crumble") == 60 && fresh.get("life.thin") == 50 && fresh.get("life.chip") == 30,
                "defaults as the Erode affect's: Crumble 60, Thin 50, Chip 30");
        AlcRecipe r = AlcRecipe.parse("name = Embers\nlife.wear = 4\nlife.crumble = 90\nlife.thin = 20\nlife.chip = 0\nlayer = shape\n");
        need(r.get("life.wear") == 4 && r.get("life.crumble") == 90 && r.get("life.thin") == 20 && r.get("life.chip") == 0 && AlcRecipe.wears(r),
                "Wear, Crumble, Thin and Chip read; it wears");
        need(AlcRecipe.parse(r.write()).write().equals(r.write()) && r.copy().write().equals(r.write()), "a Wear brush round-trips and copies whole");
        need(AlcBrushLabWindow.lifeLabel(r).equals("Life: Wear"), "the Lab's row: Life: Wear");
        need(AlcCostProbe.wearCause(r) != null && AlcCostProbe.wearCause(fresh) == null, "Brush Cost names Wear");

        // ---- one shape wearing (the affect's own)
        AlcShape s = square(200);
        AlcWear w = new AlcWear(s, 7919L, 0);
        double barMs = 2000;
        w.step(barMs * 2, barMs, 4, false, 30);
        need(Math.abs(w.age - 0.5) < 1e-6, "two bars of a four-bar Wear: half way (" + w.age + ")");
        need(w.fade() == 1f, "not fading yet (it fades over the last quarter)");
        need(w.due(1000), "a new look is due once it has been still a moment");
        w.build(50, 60);
        double left = area(s.getPath());
        need(left < 0.97 && left > 0.2, "built: bites taken out of the square (" + left + " of it left)");
        need(!w.due(1000), "and nothing more is due until its age moves on");
        w.step(0, barMs, 4, true, 30);
        need(w.age > 0.5 + 1e-6, "a kick chips it further: " + w.age);
        w.restore();
        need(area(s.getPath()) > 0.99, "restored: whole again");

        // ---- the tint: Wear's fade is its own channel, on top of Keep's
        AlcShape t = square(200);
        AlcTint.wear(t, 0.5f);
        need(t.getAlpha() == 100, "Wear fade 0.5: alpha 200 -> 100 (" + t.getAlpha() + ")");
        AlcTint.fade(t, 0.5f);
        need(t.getAlpha() == 50, "with Keep's dissolve 0.5 on top: 50 (" + t.getAlpha() + ")");
        AlcTint.fade(t, 1f);
        AlcTint.wear(t, 1f);
        need(t.getAlpha() == 200, "both back: exactly as drawn");
        System.out.println(fails == 0 ? "WEAR OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
