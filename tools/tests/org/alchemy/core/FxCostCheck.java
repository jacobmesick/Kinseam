package org.alchemy.core;

/** What the effects cost: per stage, from the graphics card's own timestamps */
public class FxCostCheck {

    static int bad;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            bad++;
        }
    }

    public static void main(String[] args) {
        need(!AlcFxCost.measured(System.currentTimeMillis()), "nothing measured before the effects run on the card");
        need(AlcFxCost.summary(System.currentTimeMillis()).length() == 0, "and nothing to say");
        // stages: trails 0.3 ms, glow 1.6 ms, blur off, putting it together 0.2 ms, kaleido and friends 0.5 ms
        long ms = 1000000L;
        long[] t = {0, 3 * ms / 10, 19 * ms / 10, 19 * ms / 10, 21 * ms / 10, 26 * ms / 10};
        boolean[] ran = {true, true, false, true, true};
        for (int i = 0; i < 60; i++) {
            AlcFxCost.frame(t, ran, System.currentTimeMillis());
        }
        long now = System.currentTimeMillis();
        need(AlcFxCost.measured(now), "measured once the card has timed a few frames");
        need(Math.abs(AlcFxCost.stageMs(AlcFxCost.GLOW) - 1.6f) < 0.05f, "Glow: 1.6 ms (" + AlcFxCost.stageMs(AlcFxCost.GLOW) + ")");
        need(AlcFxCost.stageMs(AlcFxCost.BLUR) == 0f, "a stage that didn't run costs nothing");
        need(Math.abs(AlcFxCost.totalMs() - 2.6f) < 0.05f, "effects in all: 2.6 ms (" + AlcFxCost.totalMs() + ")");
        String s = AlcFxCost.summary(now);
        need(s.startsWith("Effects: 2.6 ms a frame") && s.indexOf("Glow 1.6") < s.indexOf("Kaleido") && !s.contains("Blur"),
                "the summary names the dearest first, and leaves out what is off: " + s);
        need(Math.abs(AlcFxCost.restMs(10f, 4f, now) - 3.4f) < 0.05f, "the rest of a 10 ms frame, after 4 ms of brushes and the effects: 3.4 ms");
        need(AlcFxCost.restMs(3f, 4f, now) == 0f, "never below nothing");
        need(Math.abs(AlcFxCost.restMs(10f, 4f, now + 3000) - 6f) < 0.01f, "with the effects off the rest is all but the brushes");
        need(!AlcFxCost.measured(now + 3000), "an old measurement goes stale (effects turned off)");
        need(AlcFxCost.STAGES.length == 5 && AlcFxCost.STAGES[AlcFxCost.POST].contains("Kaleido"), "the stages, as the card runs them");
        System.out.println(bad == 0 ? "FxCostCheck OK" : "FxCostCheck FAILED " + bad);
        System.exit(bad == 0 ? 0 : 1);
    }
}
