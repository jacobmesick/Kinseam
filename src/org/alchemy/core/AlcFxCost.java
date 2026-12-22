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
 * Kinseam: what the screen effects cost, per stage, timed by the graphics card itself
 * (timestamps between the stages, read a few frames later so the frame never waits for them).
 * Effects cost about the same every frame, however many strokes there are.
 */
final class AlcFxCost {

    /** the stages, in the order the card runs them; the last is one shader for five effects */
    static final String[] STAGES = {"Trails", "Glow", "Blur", "Putting it together", "Kaleido, Split, Pixel, Edges and Strobe"};
    static final int TRAILS = 0, GLOW = 1, BLUR = 2, COMPOSE = 3, POST = 4;
    /** a measurement older than this is stale: the effects were turned off or the card stopped */
    static final long STALE_MS = 2000;

    private static final float[] ms = new float[STAGES.length];
    private static volatile long at;
    private static int frames;

    private AlcFxCost() {
    }

    /** the card's timestamps (ns) at the start and after each stage; ran: which stages ran */
    static synchronized void frame(long[] stamps, boolean[] ran, long nowMs) {
        for (int i = 0; i < STAGES.length; i++) {
            float d = ran[i] ? Math.max(0, (stamps[i + 1] - stamps[i]) / 1e6f) : 0f;
            ms[i] = frames == 0 || !ran[i] ? d : ms[i] * 0.9f + d * 0.1f;
        }
        frames++;
        at = nowMs;
    }

    static boolean measured(long nowMs) {
        return frames >= 3 && nowMs - at < STALE_MS;
    }

    static synchronized float stageMs(int stage) {
        return ms[stage];
    }

    static synchronized float totalMs() {
        float t = 0;
        for (float f : ms) {
            t += f;
        }
        return t;
    }

    /** what a frame costs beyond its moving brushes and the effects: copy back, Spout, the cached picture */
    static float restMs(float frameMs, float brushMs, long nowMs) {
        return Math.max(0f, frameMs - brushMs - (measured(nowMs) ? totalMs() : 0f));
    }

    /** "Effects: 2.6 ms a frame (Glow 1.6, Kaleido... 0.5, Trails 0.3)", or "" when not measured */
    static synchronized String summary(long nowMs) {
        if (!measured(nowMs)) {
            return "";
        }
        Integer[] order = new Integer[STAGES.length];
        for (int i = 0; i < order.length; i++) {
            order[i] = i;
        }
        java.util.Arrays.sort(order, new java.util.Comparator<Integer>() {

            public int compare(Integer a, Integer b) {
                return Float.compare(ms[b], ms[a]);
            }
        });
        StringBuilder b = new StringBuilder(String.format(java.util.Locale.ROOT, "Effects: %.1f ms a frame", totalMs()));
        String sep = " (";
        for (int i : order) {
            if (ms[i] >= 0.05f) {
                b.append(sep).append(STAGES[i]).append(String.format(java.util.Locale.ROOT, " %.1f", ms[i]));
                sep = ", ";
            }
        }
        if (!sep.equals(" (")) {
            b.append(')');
        }
        return b.toString();
    }
}
