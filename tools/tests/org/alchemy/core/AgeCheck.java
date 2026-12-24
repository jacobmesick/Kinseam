package org.alchemy.core;

import java.awt.Color;
import java.awt.geom.GeneralPath;

/** Brush Lab Age colour (life.trail, life.agefade...): strokes move to their end colour as newer ones arrive. */
public class AgeCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static AlcShape shape(Color c, int alpha) {
        GeneralPath g = new GeneralPath();
        g.moveTo(0, 0);
        g.lineTo(5, 5);
        g.lineTo(0, 5);
        g.closePath();
        return new AlcShape(g, c, alpha, AlcConstants.STYLE_FILL, 1);
    }

    public static void main(String[] args) {
        // ---- the recipe
        AlcRecipe fresh = new AlcRecipe();
        need(!AlcRecipe.ages(fresh) && "off".equals(fresh.ageClock) && "straight".equals(fresh.agePath), "a new brush doesn't age; Clock off, Path straight");
        AlcRecipe r = AlcRecipe.parse("name = Embers\nlife.trail = 12\nlife.agefade = 60\nlife.ageclock = beat\nlife.agepath = wheel\nlayer = dots\n");
        need(r.get("life.trail") == 12 && r.get("life.agefade") == 60 && "beat".equals(r.ageClock) && "wheel".equals(r.agePath) && AlcRecipe.ages(r),
                "Trail, Fade, Clock and Path read; it ages");
        need(AlcRecipe.parse(r.write()).write().equals(r.write()) && r.copy().write().equals(r.write()), "an Age brush round-trips and copies whole");
        AlcRecipe v = r.copy();
        v.applyOver("life.ageclock", "nonsense");
        v.applyOver("life.agepath", "nonsense");
        need("off".equals(v.ageClock) && "straight".equals(v.agePath), "unknown words: Clock off, Path straight");
        need(AlcBrushLabWindow.lifeLabel(r).equals("Life: Age colour"), "the Lab's row: Life: Age colour");
        need(AlcRecipe.trailCount(0) == 0 && AlcRecipe.trailCount(1) == 3 && AlcRecipe.trailCount(80) == 60, "Trail is off, or 3..60");
        need(AlcRecipe.ageMix(0, 12) == 0 && AlcRecipe.ageMix(11, 12) == 1 && Math.abs(AlcRecipe.ageMix(5.5f, 12) - 0.5f) < 1e-6
                && AlcRecipe.ageMix(40, 12) == 1, "a stroke 11 strokes old, Trail 12, has reached its end colour (and stays there)");

        // ---- the tint
        AlcShape a = shape(new Color(255, 0, 0), 200);
        AlcTint.age(a, new Color(0, 0, 255), 0.5f, false, 1f);
        need(a.getColor().getRed() == 128 && a.getColor().getBlue() == 128 && a.getColor().getGreen() == 0, "straight: halfway from red to blue is purple " + a.getColor());
        AlcTint.age(a, new Color(0, 0, 255), 0.5f, true, 1f);
        float[] hsb = Color.RGBtoHSB(a.getColor().getRed(), a.getColor().getGreen(), a.getColor().getBlue(), null);
        need(Math.abs(hsb[0] - 1 / 3f) < 0.02f, "round the colour wheel: halfway from red to blue is green (hue " + hsb[0] + ")");
        AlcTint.age(a, new Color(0, 0, 255), 1f, false, 0.4f);
        need(a.getColor().getBlue() == 255 && a.getAlpha() == 80, "at the end: blue, faded to 40% (" + a.getAlpha() + ")");
        AlcTint.hush(a, 0, 0.5f);
        need(a.getAlpha() == 40, "with Hush dim 0.5 on top: 20% (" + a.getAlpha() + ")");
        AlcTint.hush(a, 0, 0);
        AlcTint.age(a, null, 0, false, 1f);
        need(a.getColor().getRed() == 255 && a.getColor().getBlue() == 0 && a.getAlpha() == 200, "no age, no hush: exactly as drawn");
        System.out.println(fails == 0 ? "AGE OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
