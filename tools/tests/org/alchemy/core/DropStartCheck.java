package org.alchemy.core;

/**
 * The drop detector as Kinseam starts: the tempo clock is still finding the bar, so the first bars are cut short
 * and hold mostly a kick. They must not set what a full bar sounds like, or the music coming back is
 * taken for a build that never ends. The levels are measured from the demo loop on a real start.
 */
public class DropStartCheck {

    static final AlcAudioSections S = AlcAudioSections.get();
    static final float BLOCK = 512 / 44.1f;
    static final int BAR = 2000;   // the clock's own 120 BPM
    static double at = 1e9;

    /** ms of music; the bar line comes at the end */
    static void bar(int ms, float bass, float level, boolean kicks) {
        double end = at + ms;
        long beat = -1;
        for (; at < end; at += BLOCK) {
            double in = BAR - (end - at);
            boolean kick = kicks && (long) (in / 500) != beat;
            beat = (long) (in / 500);
            S.feed((long) at, (long) in, level, bass, 0.02f, kick, BLOCK);
        }
    }

    static int run(int first, int second, float back) {
        S.reset();
        int was = S.getDropCount();
        if (first > 0) {
            bar(first, 0.0944f, 0.15f, true);
        }
        if (second > 0) {
            bar(second, 0.0919f, 0.15f, true);
        }
        for (int i = 0; i < 4; i++) {
            bar(BAR, 0.0706f, 0.15f, true);
        }
        for (int k = 0; k < 2; k++) {
            for (int i = 0; i < 4; i++) {
                bar(BAR, 0.0014f, 0.003f, false);
            }
            for (int i = 0; i < 6; i++) {
                bar(BAR, back, 0.15f, true);
            }
        }
        return S.getDropCount() - was;
    }

    public static void main(String[] x) {
        boolean ok = true;
        for (int[] c : new int[][]{{0, 0}, {500, 0}, {500, 1000}, {1000, 1000}}) {
            int n = run(c[0], c[1], 0.0706f);
            boolean good = n == 2;
            ok &= good;
            System.out.println((good ? "ok   " : "FAIL ") + "first bars of " + c[0] + " and " + c[1] + " ms: both returns are drops (" + n + ", now " + S.getSectionName() + ")");
        }
        System.exit(ok ? 0 : 1);
    }
}
