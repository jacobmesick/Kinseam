/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

/**
 * How intense the music is, 0 to 1: how many hits there are (kicks, snares, hats) and how loud it is. It follows a
 * build or a drop within half a second and settles over a second or two, so it says how a passage feels, not each hit.
 */
final class AlcIntensity {

    /** seconds over which hits are counted, and over which it rises and settles */
    private static final float COUNT = 1.2f, RISE = 0.35f, SETTLE = 1.1f;
    private int kicks = -1, snares, hats;
    private float busy, now;

    /** A frame, dt seconds after the last. The counts only ever go up (or start again) */
    float step(float dt, float level, int kick, int snare, int hat) {
        if (kicks >= 0) {
            busy += (fresh(kick, kicks) + fresh(snare, snares) + 0.5f * fresh(hat, hats)) / COUNT;
        }
        kicks = kick;
        snares = snare;
        hats = hat;
        busy *= (float) Math.exp(-dt / COUNT);
        // busy: hits a second. A slow kick alone is about 0.3, four to the floor with hats 0.6, a roll 0.85
        float want = 0.6f * (1 - (float) Math.exp(-busy / 5)) + 0.4f * Math.min(1, 1.5f * Math.max(0, level));
        now += (want - now) * (1 - (float) Math.exp(-dt / (want > now ? RISE : SETTLE)));
        return now;
    }

    private static final AlcIntensity HEARD = new AlcIntensity();
    private static long heard = Long.MIN_VALUE;

    /** What Kinseam hears now: worked out once a moment, whoever asks (puppets and brushes get the same) */
    static synchronized float heard(long ms) {
        if (ms != heard) {
            double gap = heard == Long.MIN_VALUE || ms < heard ? 16 : ms - heard;
            if (gap > 1000) {   // nobody asked for a while: what was hit meanwhile is not a burst
                HEARD.kicks = -1;
                HEARD.busy = HEARD.now = 0;
            }
            heard = ms;
            AlcAudio a = AlcAudio.get();
            HEARD.step((float) Math.max(0.001, Math.min(0.1, gap / 1000)), a.getLevel(), a.getKickCount(), a.getSnareCount(), a.getHatCount());
        }
        return HEARD.now;
    }

    float now() {
        return now;
    }

    private static int fresh(int is, int was) {
        return Math.max(0, Math.min(8, is - was));
    }
}
