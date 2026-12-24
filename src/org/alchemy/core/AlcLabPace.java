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
 * last shape and are first in line next frame.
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
        return nowMs - laidAtMs >= layoutNs * PACE / 1000000L;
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
        return taken == 0 || usedNs + ns <= budgetMs * 1000000L;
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
