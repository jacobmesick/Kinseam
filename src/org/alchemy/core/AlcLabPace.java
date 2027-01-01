/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

/**
 * Kinseam: how much of each frame the Brush Lab spends moving its live strokes, in time. Each stroke's
 * layout is timed; a heavy stroke is laid out again no sooner than PACE times its own layout time (so
 * no one stroke takes more than a third of the drawing thread), and a frame takes strokes only while
 * their time fits the frame's budget. The budget follows the frame rate: it shrinks while frames come
 * late with the budget used up, and grows back while they are on time. Strokes left out keep their
 * last shape and are first in line next frame. On a clock of its own (Render Video, wallpapers) nothing is late:
 * every stroke moves every frame, so the same drawing comes out the same.
 */
public final class AlcLabPace {

    public static final int PACE = 3;
    public static final double START_MS = 8, MIN_MS = 2, MAX_MS = 10;
    /** frames further apart than this are late (about 40 frames a second) */
    static final long LATE_MS = 25, ON_TIME_MS = 18;

    private AlcLabPace() {
    }

    /** is a stroke laid out at laidAtMs, whose layout takes layoutNs, due again at nowMs? */
    public static boolean due(long nowMs, long laidAtMs, long layoutNs) {
        return AlcTime.isVirtual() || nowMs - laidAtMs >= layoutNs * PACE / 1000000L;
    }

    /** a stroke's layout time, smoothed: slow to believe it got light, quick to see it got heavy */
    public static long smooth(long prev, long sample) {
        if (prev <= 0) {
            return sample;
        }
        return sample > prev ? (prev + sample) / 2 : prev - (prev - sample) / 4;
    }

    /** does a stroke taking ns fit, after taken strokes have used usedNs of a budgetMs frame? */
    public static boolean fits(int taken, long usedNs, long ns, double budgetMs) {
        return taken == 0 || AlcTime.isVirtual() || usedNs + ns <= budgetMs * 1000000L;
    }

    private static Runnable full;

    /** what gives every stroke all of its lines back (the drawing Brush Lab) */
    public static void onFull(Runnable r) {
        full = r;
    }

    /** Before anything is saved, copied or printed: a stroke that gave up lines to keep frames on time gets them back */
    public static void full() {
        final Runnable r = full;
        if (r == null) {
            return;
        }
        if (javax.swing.SwingUtilities.isEventDispatchThread()) {
            r.run();
            return;
        }
        try {
            javax.swing.SwingUtilities.invokeAndWait(r);
        } catch (Exception ex) {
            System.err.println("Brush Lab: " + ex);
        }
    }

    /**
     * How many lines each stroke keeps when frames come late: the oldest give some up first (half, then half again),
     * the newest never. They get them back once frames have been on time for a while, and if that was too soon it
     * waits longer the next time, so a stroke doesn't come and go.
     */
    public static final class Ease {

        /** the least a stroke keeps */
        public static final float LEAST = 0.25f;
        private static final double LATE = 1.5, GOOD = 1.2, SETTLE_MS = 400, WAIT_MS = 2000, LONGEST_WAIT_MS = 30000, PAUSE_MS = 500;
        private int level;
        private double avg = -1, since, good, wait = WAIT_MS;
        private boolean raised;

        /** a frame came intervalMs after the last, with n strokes that could give up lines; periodMs: how far apart frames should be */
        public void frame(double intervalMs, double periodMs, int n) {
            if (n < 2) {
                level = 0;
                avg = -1;
                return;
            }
            level = Math.min(level, 2 * (n - 1));
            if (intervalMs > PAUSE_MS) {
                return;   // a pause, not a slow frame
            }
            avg = avg < 0 ? periodMs : avg + (intervalMs - avg) * Math.min(1, intervalMs / SETTLE_MS);
            since += intervalMs;
            if (avg > periodMs * LATE) {
                good = 0;
                if (since >= SETTLE_MS && level < 2 * (n - 1)) {
                    wait = raised ? Math.min(LONGEST_WAIT_MS, wait * 2) : wait;
                    raised = false;
                    level = Math.min(2 * (n - 1), level + Math.max(1, n / 8));
                    since = 0;
                }
            } else if (avg < periodMs * GOOD) {
                good += intervalMs;
                if (good >= wait) {
                    wait = level == 0 ? WAIT_MS : wait;
                    raised = level > 0;
                    level = Math.max(0, level - 1);
                    good = 0;
                    since = 0;
                }
            } else {
                good = 0;
            }
        }

        /** how much stroke i of n keeps (0: the oldest) */
        public float part(int i, int n) {
            return i >= n - 1 ? 1 : level > n - 1 + i ? LEAST : level > i ? 0.5f : 1;
        }
    }

    /** the frame's time for layouts, following the frame rate */
    public static final class Budget {

        private double ms = START_MS;

        public double ms() {
            return ms;
        }

        /** a frame came intervalMs after the last; full: its layouts used the budget up (or more was waiting) */
        public void frame(long intervalMs, boolean full) {
            if (intervalMs > LATE_MS && full) {
                ms = Math.max(MIN_MS, ms * 0.85);
            } else if (intervalMs <= ON_TIME_MS) {
                ms = Math.min(MAX_MS, ms + 0.05);
            }
        }
    }
}
