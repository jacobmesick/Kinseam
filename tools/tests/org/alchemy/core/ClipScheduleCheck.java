package org.alchemy.core;

/** Clips: which pen events are due, at a speed or instantly */
public class ClipScheduleCheck {

    static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
        System.out.println("ok   " + what);
    }

    public static void main(String[] args) {
        long[] t = {0, 100, 200, 1000};
        check(AlcClips.dueCount(t, 150, 1) == 2, "as drawn: 150 ms in, two events are due");
        check(AlcClips.dueCount(t, 150, 2) == 3, "twice as fast: three are due");
        check(AlcClips.dueCount(t, 0, AlcClips.INSTANT) == 4, "instant: all of them at once");
        check(AlcClips.dueCount(t, 0, 1) == 1, "at the start only the first");
        check(AlcClips.dueCount(t, 99999, 16) == 4, "never more than there are");
        System.out.println("ClipScheduleCheck OK");
    }
}
