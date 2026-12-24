package org.alchemy.core;

/** Brush Lab's frame budget in time: a heavy stroke moves less often, and the frame's share follows the frame rate. */
public class LabPaceCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    public static void main(String[] args) {
        long ms = 1000000L;
        // pace: laid out again no sooner than PACE times its own layout time
        need(AlcLabPace.due(1000, 0, 0), "a stroke never laid out is due");
        need(AlcLabPace.due(1010, 1000, 2 * ms), "a light stroke (2 ms) moves every frame");
        need(!AlcLabPace.due(1100, 1000, 100 * ms), "a heavy stroke (100 ms) isn't laid out again 100 ms later");
        need(AlcLabPace.due(1300, 1000, 100 * ms), "it is 300 ms later: it takes no more than a third of the time");

        need(AlcLabPace.smooth(0, 40 * ms) == 40 * ms, "the first time measured is taken as it is");
        long s = AlcLabPace.smooth(40 * ms, 0);
        need(s > 20 * ms && s < 40 * ms, "one quick layout doesn't make a heavy stroke look light: " + s / ms + " ms");

        // the frame's time for layouts: starts at START_MS, shrinks while frames are late, grows back when they're on time
        AlcLabPace.Budget b = new AlcLabPace.Budget();
        need(b.ms() == AlcLabPace.START_MS, "the budget starts at " + AlcLabPace.START_MS + " ms");
        for (int i = 0; i < 40; i++) {
            b.frame(60, true);
        }
        need(b.ms() == AlcLabPace.MIN_MS, "frames 60 ms apart with the budget used: down to " + AlcLabPace.MIN_MS + " ms (" + b.ms() + ")");
        for (int i = 0; i < 400; i++) {
            b.frame(16, true);
        }
        need(b.ms() == AlcLabPace.MAX_MS, "frames on time: back up to " + AlcLabPace.MAX_MS + " ms (" + b.ms() + ")");
        double before = b.ms();
        b.frame(60, false);
        need(b.ms() == before, "a late frame that didn't use the budget doesn't shrink it (something else was slow)");

        // fits: the first stroke always goes; then while the estimate fits
        need(AlcLabPace.fits(0, 0, 500 * ms, 8), "the first stroke of a frame always goes, however heavy");
        need(AlcLabPace.fits(1, 4 * ms, 3 * ms, 8), "4 + 3 ms fits in 8");
        need(!AlcLabPace.fits(1, 6 * ms, 3 * ms, 8), "6 + 3 ms doesn't");

        System.out.println(fails == 0 ? "LAB PACE OK" : "LAB PACE FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
