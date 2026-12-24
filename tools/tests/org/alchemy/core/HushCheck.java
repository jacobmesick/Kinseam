package org.alchemy.core;

/** Brush Lab Hush (life.grey, life.dim...): this brush's strokes grey and dim when the music thins; the shared detector. */
public class HushCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    /** seconds of a level at 60 frames a second */
    static float run(AlcHushMeter m, float seconds, float level, boolean breakdown, int listen, float when, float ease) {
        float h = 0;
        for (int i = 0; i < Math.round(seconds * 60); i++) {
            h = m.step(1 / 60f, level, breakdown, listen, when, ease);
        }
        return h;
    }

    public static void main(String[] args) {
        // ---- the recipe
        String old = AlcRecipe.parse("name = Old\nlayer = lines\n").write();
        need(old.indexOf("life.") < 0, "an old brush has no Life lines");
        AlcRecipe fresh = new AlcRecipe();
        need(!AlcRecipe.hushes(fresh) && fresh.get("life.grey") == 0 && fresh.get("life.dim") == 0, "a new brush doesn't hush");
        need("both".equals(fresh.lifeListen) && !fresh.lifeHold, "Listen: both, Hold off by default");
        AlcRecipe r = AlcRecipe.parse("name = Ghost Ink\nlife.grey = 85\nlife.dim = 40\nlife.ease = 10\nlife.when = 70\n"
                + "life.listen = breakdowns\nlife.hold = on\nlayer = dots\nwire = life.dim <- Treble, straight, 0.5 .. 1, live\n");
        need(r.get("life.grey") == 85 && r.get("life.dim") == 40 && r.get("life.ease") == 10 && r.get("life.when") == 70, "Grey, Dim, Ease, When read");
        need("breakdowns".equals(r.lifeListen) && r.lifeHold && AlcRecipe.hushes(r), "Listen and Hold read; it hushes");
        need(AlcRecipe.parse(r.write()).write().equals(r.write()) && r.copy().write().equals(r.write()), "a Hush brush round-trips and copies whole");
        need("breakdowns".equals(r.canonical().get("life.listen")) && "on".equals(r.canonical().get("life.hold")), "variations can change Listen and Hold");
        AlcRecipe v = r.copy();
        v.applyOver("life.listen", "loud");
        v.applyOver("life.hold", "off");
        need("both".equals(v.lifeListen) && !v.lifeHold, "an unknown Listen reads as both; Hold off reads");
        AlcRecipe holdOnly = AlcRecipe.parse("name = H\nlife.hold = on\nlayer = dots\n");
        need(AlcRecipe.hushes(holdOnly), "Hold alone is a hush (the strokes stop, keeping their colour)");
        need(AlcRecipe.range("life.ease").min == 1 && AlcRecipe.range("life.ease").max == 80 && AlcRecipe.range("life.when").def == 50,
                "Ease 1..80 tenths of a second, When 50 by default (as the Hush affect)");

        // ---- the detector, the Hush affect's own maths
        AlcHushMeter m = new AlcHushMeter();
        need(run(m, 3, 0f, false, AlcHushMeter.QUIET, 50, 20) == 0, "silence from the start: nothing to compare with, no hush");
        run(m, 4, 0.8f, false, AlcHushMeter.QUIET, 50, 20);
        need(m.get() < 0.01f, "loud music: no hush");
        float h = run(m, 1, 0.08f, false, AlcHushMeter.QUIET, 50, 20);
        need(h > 0.3f && h < 0.95f, "it goes quiet: the hush rises over Ease (" + h + " after 1 s of Ease 2 s)");
        h = run(m, 4, 0.08f, false, AlcHushMeter.QUIET, 50, 20);
        need(h > 0.95f, "and is all the way down after a while (" + h + ")");
        h = run(m, 3, 0.8f, false, AlcHushMeter.QUIET, 50, 20);
        need(h < 0.05f, "loud again: it comes back (" + h + ")");
        AlcHushMeter b = new AlcHushMeter();
        run(b, 3, 0.8f, false, AlcHushMeter.BREAKDOWNS, 50, 20);
        need(run(b, 2, 0.08f, false, AlcHushMeter.BREAKDOWNS, 50, 20) < 0.01f, "Listen: breakdowns - a quiet part alone doesn't hush");
        need(run(b, 3, 0.8f, true, AlcHushMeter.BREAKDOWNS, 50, 20) > 0.9f, "a breakdown does, however loud");
        AlcHushMeter fast = new AlcHushMeter(), slow = new AlcHushMeter();
        run(fast, 3, 0.8f, false, 0, 50, 2);
        run(slow, 3, 0.8f, false, 0, 50, 60);
        float hf = run(fast, 0.5f, 0.08f, false, 0, 50, 2), hs = run(slow, 0.5f, 0.08f, false, 0, 50, 60);
        need(hf > 0.15f && hf > hs * 5, "a short Ease hushes much faster than a long one (" + hf + " vs " + hs + ")");
        AlcHushMeter soon = new AlcHushMeter(), late = new AlcHushMeter();
        run(soon, 3, 0.8f, false, 0, 100, 2);
        run(late, 3, 0.8f, false, 0, 0, 2);
        float a = run(soon, 2, 0.3f, false, 0, 100, 2), z = run(late, 2, 0.3f, false, 0, 0, 2);
        need(a > z, "a higher When hushes sooner (" + a + " vs " + z + ")");
        need(AlcHushMeter.held(false, 0.6f) && !AlcHushMeter.held(false, 0.4f) && AlcHushMeter.held(true, 0.4f) && !AlcHushMeter.held(true, 0.3f),
                "Hold: on past half way, off again below 0.35 (no flicker)");
        need(AlcBrushLabWindow.lifeLabel(new AlcRecipe()).equals("Life: Off"), "the Lab's row: Life: Off");
        need(AlcBrushLabWindow.lifeLabel(r).equals("Life: Hush"), "a Hush brush: Life: Hush");
        need(AlcBrushLabWindow.lifeLabel(AlcRecipe.parse("name = K\nlife.keep = 8\nlife.dim = 30\nlayer = dots\n")).equals("Life: Keep 8, Hush"),
                "Keep and Hush: Life: Keep 8, Hush");
        System.out.println(fails == 0 ? "HUSH OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
