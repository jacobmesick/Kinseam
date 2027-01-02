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
 * Kinseam: a line in stretches of a few pieces, each with the box round it. Who looks for the piece of
 * a line nearest to a place can leave out the stretches too far away to have it, and finds the same one:
 * on a long line that is nearly all of them.
 */
final class AlcStretches {

    /** pieces in a stretch: piece i goes from point i to point i + 1 */
    static final int LONG = 12;

    private final float[] xs, ys;
    private final float[] left, top, right, bottom;
    final int pieces, count;

    AlcStretches(float[] xs, float[] ys, int n) {
        this.xs = xs;
        this.ys = ys;
        pieces = Math.max(0, n - 1);
        count = (pieces + LONG - 1) / LONG;
        left = new float[count];
        top = new float[count];
        right = new float[count];
        bottom = new float[count];
        for (int s = 0; s < count; s++) {
            float l = Float.MAX_VALUE, t = l, r = -l, b = -l;
            for (int i = s * LONG, to = Math.min(pieces, i + LONG); i <= to; i++) {
                l = Math.min(l, xs[i]);
                r = Math.max(r, xs[i]);
                t = Math.min(t, ys[i]);
                b = Math.max(b, ys[i]);
            }
            left[s] = l;
            top[s] = t;
            right[s] = r;
            bottom[s] = b;
        }
    }

    /** how far a place is from a piece, squared, and a little more, for rounding: the nearest piece is no further than this */
    float within(float x, float y, int piece) {
        float dx = xs[piece + 1] - xs[piece], dy = ys[piece + 1] - ys[piece], sq = dx * dx + dy * dy;
        float t = sq < 1e-6f ? 0 : Math.max(0, Math.min(1, ((x - xs[piece]) * dx + (y - ys[piece]) * dy) / sq));
        float ax = x - xs[piece] - dx * t, ay = y - ys[piece] - dy * t;
        return (ax * ax + ay * ay) * 1.001f + 0.1f;
    }

    /** is all of the stretch further from the place than this (squared)? */
    boolean beyond(int stretch, float x, float y, float within) {
        float dx = Math.max(0, Math.max(left[stretch] - x, x - right[stretch])), dy = Math.max(0, Math.max(top[stretch] - y, y - bottom[stretch]));
        return dx * dx + dy * dy > within;
    }
}
