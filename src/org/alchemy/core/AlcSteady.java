/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.util.prefs.Preferences;

/**
 * Kinseam: Steady Hand. The pen point (and its pressure) is steadied before any brush sees it,
 * with a "One Euro" filter (Casiez, Roussel and Vogel, CHI 2012): a low-pass filter whose cutoff
 * rises with the pen's speed. Moving slowly, it smooths a lot and takes out tremor and tablet
 * jitter; moving fast, it smooths almost nothing, so a quick gesture doesn't trail behind the pen.
 * A relative of the Kalman filter with two settings instead of a motion model to tune.
 */
final class AlcSteady {

    static final int OFF = 0, LIGHT = 1, MEDIUM = 2, STRONG = 3;
    static final String[] LEVELS = {"Off", "Light", "Medium", "Strong"};
    /** per strength: the cutoff when still (Hz) and how fast it rises with speed (per px/s) */
    private static final float[] MIN_CUTOFF = {0, 3.0f, 1.2f, 0.5f};
    private static final float[] BETA = {0, 0.1f, 0.03f, 0.02f};
    /** pressure: a steady cutoff (Hz) - it has no speed worth following */
    private static final float[] PRESSURE_CUTOFF = {0, 12f, 7f, 4f};
    /** how fast the speed itself is smoothed (Hz) */
    private static final float D_CUTOFF = 1f;

    private static final Preferences P = Preferences.userRoot().node("org/alchemy/steady");

    private AlcSteady() {
    }

    /** the chosen strength (Light at first) */
    static int level() {
        int l = P.getInt("level", LIGHT);
        return l < OFF || l > STRONG ? LIGHT : l;
    }

    static void setLevel(int l) {
        P.putInt("level", Math.max(OFF, Math.min(STRONG, l)));
        AlcWindowMemory.flushSoon();
    }

    /** the strength by name (Off, Light, Medium, Strong; any case), or -1 */
    static int byName(String s) {
        for (int i = 0; i < LEVELS.length; i++) {
            if (LEVELS[i].equalsIgnoreCase(s == null ? "" : s.trim())) {
                return i;
            }
        }
        return -1;
    }

    /** one stroke's steadying: start at the pen-down, move for each point, end at the lift */
    static final class Stroke {

        private final int level;
        private final Filter x, y, p;
        private float outX, outY, rawX, rawY;

        Stroke(int level) {
            this.level = Math.max(OFF, Math.min(STRONG, level));
            x = new Filter(MIN_CUTOFF[this.level], BETA[this.level]);
            y = new Filter(MIN_CUTOFF[this.level], BETA[this.level]);
            p = new Filter(PRESSURE_CUTOFF[this.level], 0);
        }

        boolean on() {
            return level != OFF;
        }

        /** the pen touched down here: the stroke starts exactly there */
        float[] start(float px, float py, long nanos) {
            x.reset(px, nanos);
            y.reset(py, nanos);
            rawX = outX = px;
            rawY = outY = py;
            return new float[]{px, py};
        }

        /** the pen moved here; returns where the brush is given it */
        float[] move(float px, float py, long nanos) {
            rawX = px;
            rawY = py;
            if (level == OFF) {
                outX = px;
                outY = py;
            } else {
                // one speed for both axes, so a diagonal is treated like a straight line across
                float sx = x.speedAt(px, nanos), sy = y.speedAt(py, nanos);
                float speed = (float) Math.hypot(sx, sy);
                outX = x.filter(px, nanos, speed);
                outY = y.filter(py, nanos, speed);
            }
            return new float[]{outX, outY};
        }

        /** the pen lifted here: the last point to give the brush so the line ends there (null: it already does) */
        float[] end(float px, float py) {
            if (level == OFF || Math.hypot(px - outX, py - outY) < 0.5) {
                return null;
            }
            outX = px;
            outY = py;
            return new float[]{px, py};
        }

        float rawX() {
            return rawX;
        }

        float rawY() {
            return rawY;
        }

        float startPressure(float v, long nanos) {
            p.reset(v, nanos);
            return v;
        }

        float pressure(float v, long nanos) {
            return level == OFF ? v : p.filter(v, nanos, 0);
        }
    }

    /** a One Euro filter on one value */
    private static final class Filter {

        private final float minCutoff, beta;
        private float value, speed;
        private long last;
        private boolean started;

        Filter(float minCutoff, float beta) {
            this.minCutoff = minCutoff;
            this.beta = beta;
        }

        void reset(float v, long nanos) {
            value = v;
            speed = 0;
            last = nanos;
            started = true;
        }

        private float dt(long nanos) {
            // two events in the same tick: count it as a millisecond, never as no time at all
            return Math.max(0.001f, (nanos - last) / 1e9f);
        }

        /** the smoothed speed (units a second) if the value moved to v now (doesn't keep it) */
        float speedAt(float v, long nanos) {
            if (!started) {
                return 0;
            }
            float dt = dt(nanos);
            return lerp(speed, (v - value) / dt, alpha(D_CUTOFF, dt));
        }

        float filter(float v, long nanos, float overallSpeed) {
            if (!started) {
                reset(v, nanos);
                return v;
            }
            float dt = dt(nanos);
            speed = lerp(speed, (v - value) / dt, alpha(D_CUTOFF, dt));
            float cutoff = minCutoff + beta * Math.abs(overallSpeed);
            value = lerp(value, v, alpha(cutoff, dt));
            last = nanos;
            return value;
        }

        private static float alpha(float cutoff, float dt) {
            float tau = (float) (1 / (2 * Math.PI * cutoff));
            return 1 / (1 + tau / dt);
        }

        private static float lerp(float from, float to, float a) {
            return from + (to - from) * a;
        }
    }
}
