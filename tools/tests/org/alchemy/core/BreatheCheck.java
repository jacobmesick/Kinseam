package org.alchemy.core;

import java.awt.Color;
import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;

/** Brush Lab Breathe (life.swell, life.kick...): strokes pulse round their own centre with the music; the shared maths. */
public class BreatheCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static void hear(AlcBreathe b, float seconds, float bass, float level, float high, int kicks) {
        for (int i = 0; i < Math.round(seconds * 60); i++) {
            b.hear(1 / 60f, bass, level, high, kicks);
        }
    }

    public static void main(String[] args) {
        // ---- the recipe
        AlcRecipe fresh = new AlcRecipe();
        need(!AlcRecipe.breathes(fresh) && fresh.get("life.swell") == 0 && fresh.get("life.stagger") == 30, "a new brush doesn't breathe; Stagger 30 ready");
        AlcRecipe r = AlcRecipe.parse("name = Breath\nlife.swell = 40\nlife.kick = 25\nlife.wobble = 10\nlife.flicker = 20\nlife.stagger = 60\n"
                + "layer = dots\nwire = life.swell <- Pressure, straight, 0.5 .. 1.5, ink\n");
        need(r.get("life.swell") == 40 && r.get("life.kick") == 25 && r.get("life.wobble") == 10 && r.get("life.flicker") == 20
                && r.get("life.stagger") == 60 && AlcRecipe.breathes(r), "Swell, Kick, Wobble, Flicker, Stagger read; it breathes");
        need(AlcRecipe.parse(r.write()).write().equals(r.write()), "a Breathe brush round-trips");
        need(AlcRecipe.range("life.wobble").max == 45 && AlcRecipe.range("life.swell").max == 100, "Wobble up to 45 degrees, Swell up to 100%");
        need(AlcBrushLabWindow.lifeLabel(r).equals("Life: Breathe"), "the Lab's row: Life: Breathe");
        AlcRecipe wiredOnly = AlcRecipe.parse("name = W\nlayer = dots\nwire = life.kick <- Bass, straight, 0 .. 1, live\n");
        need(AlcRecipe.breathes(wiredOnly), "a wire on Kick alone breathes");

        // ---- the maths, the Living Pulse affect's own
        AlcBreathe b = new AlcBreathe();
        hear(b, 1, 0, 0, 0, 0);
        need(b.scale(40, 25, 30, 0.3f) == 1f && b.rotation(10, 0.3f) == 0 && b.flicker(20, 0.5f) == 1f, "silence: as drawn");
        hear(b, 1, 1, 0, 0, 0);
        float s = b.scale(40, 0, 0, 0.3f);
        need(Math.abs(s - (1 + 0.4f * 0.6f)) < 0.01f, "full bass, Swell 40: grows to 1.24 (" + s + ")");
        need(b.scale(0, 0, 0, 0.3f) == 1f, "Swell 0: no growth with the bass");
        AlcBreathe k = new AlcBreathe();
        hear(k, 0.5f, 0, 0, 0, 0);
        k.hear(1 / 60f, 0, 0, 0, 1);
        float jump = k.scale(0, 100, 0, 0f);
        need(jump > 1.3f, "a kick, Kick 100: it jumps (" + jump + ")");
        hear(k, 1, 0, 0, 0, 1);
        need(k.scale(0, 100, 0, 0f) < 1.01f, "and settles back within a second");
        AlcBreathe st = new AlcBreathe();
        hear(st, 0.7f, 1, 0, 0, 0);
        need(Math.abs(st.scale(40, 0, 100, 0.1f) - st.scale(40, 0, 100, 0.6f)) > 0.01f, "Stagger: strokes out of step with each other");
        need(st.scale(40, 0, 0, 0.1f) == st.scale(40, 0, 0, 0.6f), "Stagger 0: all in step");
        AlcBreathe w = new AlcBreathe();
        hear(w, 1, 0, 1, 0, 0);
        double most = 0;
        for (int i = 0; i < 120; i++) {
            w.hear(1 / 60f, 0, 1, 0, 0);
            most = Math.max(most, Math.abs(w.rotation(30, 0.2f)));
        }
        need(most > Math.toRadians(20) && most <= Math.toRadians(30.01), "Wobble 30 at full level: turns up to 30 degrees (" + Math.toDegrees(most) + ")");
        AlcBreathe f = new AlcBreathe();
        hear(f, 1, 0, 0, 1, 0);
        need(Math.abs(f.flicker(100, 0f) - 0.5f) < 0.02f && f.flicker(100, 1f) < 0.02f && f.flicker(0, 1f) == 1f,
                "Flicker 100 on full hats dims by half to all, at random; Flicker 0 never");

        AffineTransform t = AlcBreathe.about(100, 50, 2f, 0);
        Point2D c = t.transform(new Point2D.Float(100, 50), null), e = t.transform(new Point2D.Float(110, 50), null);
        need(c.distance(100, 50) < 1e-6 && Math.abs(e.getX() - 120) < 1e-6, "it grows round the stroke's centre, which stays put");

        // ---- Flicker as a tint, with Hush on top
        GeneralPath g = new GeneralPath();
        g.moveTo(0, 0);
        g.lineTo(5, 5);
        g.lineTo(0, 5);
        g.closePath();
        AlcShape a = new AlcShape(g, new Color(200, 40, 40), 200, AlcConstants.STYLE_FILL, 1);
        AlcTint.flicker(a, 0.5f);
        need(a.getAlpha() == 100, "flicker 0.5: half the alpha (" + a.getAlpha() + ")");
        AlcTint.hush(a, 0, 0.5f);
        need(a.getAlpha() == 50, "with Hush dim 0.5 on top: a quarter (" + a.getAlpha() + ")");
        AlcTint.flicker(a, 1f);
        AlcTint.hush(a, 0, 0);
        need(a.getAlpha() == 200 && a.getColor().getRed() == 200, "both off: exactly as drawn");
        need(AlcCostProbe.breatheCause(r) != null && AlcCostProbe.breatheCause(r).moving && AlcCostProbe.breatheCause(fresh) == null,
                "Brush Cost: Breathe keeps it moving with the music; a brush without it isn't named");
        System.out.println(fails == 0 ? "BREATHE OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
