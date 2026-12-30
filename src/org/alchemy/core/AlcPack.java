/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Shape;
import java.awt.geom.PathIterator;

/**
 * Kinseam's new engine: an outline, packed so the graphics card can draw it with all the others in one go (AlcGpuInk).
 *
 * Most of what brushes make are bands along a line, dots, tiles, petals and stamps, many to a shape. A band's outline
 * goes up one side and back down the other, so its first point is across from its last, its second from its last but
 * one: a strip. The same pairing makes a strip of anything that bulges out all round, and a middle joined to every
 * point makes one of a star. That is a third of the numbers an outline takes as separate triangles, and needs no
 * stencil.
 *
 * It is only used where it is right: when the triangles of a part all turn the same way, and parts turning opposite ways
 * don't touch, what they cover is just what the outline fills. A band folds over itself a little inside a sharp bend; a little of it may (TOLERANCE, MOST). Any other
 * outline (one with a hole, or in pieces that cancel each other out) is drawn as it always was.
 */
final class AlcPack {

    /** -Dkinseam.pack=false: every outline as it always was */
    static boolean on = !"false".equals(System.getProperty("kinseam.pack"));
    /** how much of a part may be folded over */
    private static final float TOLERANCE = 0.02f;
    /** ...or this much, px across and down */
    private static final float SPECK = 0.25f;
    /** ...but never more than this (twice the px): more shows, at the edge of a big shape */
    private static final float MOST = 6;
    private static final float BREAK = 1e30f;

    /** fours: a strip's point and the one across from it (BREAK: the next strip starts); or a piece of line, end to end */
    float[] t = new float[32];   // (small: a canvas can hold 60,000 of these)
    /** how many fours; 0: it couldn't be packed */
    int n;
    boolean lines;
    /** lines: half their width, and how many triangles round off an end */
    float half;
    int round;

    /** corners the card draws for it */
    int corners() {
        return lines ? n * (12 + round * 6) : (n - 1) * 6;
    }

    private void four(float a, float b, float c, float d) {
        int o = n * 4;
        if (o + 4 > t.length) {
            t = java.util.Arrays.copyOf(t, t.length * 2);
        }
        t[o] = a;
        t[o + 1] = b;
        t[o + 2] = c;
        t[o + 3] = d;
        n++;
    }

    /** don't keep much more than it needs */
    private void trim() {
        if (t.length > n * 16 + 4096) {
            t = java.util.Arrays.copyOf(t, n * 4 + 64);
        }
    }

    //////////////////////////////////////////////////////////////
    // LINES
    //////////////////////////////////////////////////////////////
    /** A path drawn as a line this wide, with round ends. False: nothing to pack */
    boolean line(Shape path, float width, double flatness) {
        n = 0;
        lines = true;
        half = Math.max(0.5f, width / 2);   // (as AlcGpu's)
        round = Math.max(3, Math.min(12, (int) Math.ceil(half * 0.75f) + 2));
        float[] c = new float[6];
        float x = 0, y = 0, x0 = 0, y0 = 0;
        boolean drawn = true;   // has this part of the path anything to show yet?
        for (PathIterator it = path.getPathIterator(null, flatness); !it.isDone(); it.next()) {
            int type = it.currentSegment(c);
            if (type == PathIterator.SEG_MOVETO) {
                x = x0 = c[0];
                y = y0 = c[1];
                drawn = false;
                continue;
            }
            float tx = type == PathIterator.SEG_CLOSE ? x0 : c[0], ty = type == PathIterator.SEG_CLOSE ? y0 : c[1];
            if (tx != x || ty != y) {
                four(x, y, tx, ty);
                drawn = true;
            } else if (!drawn) {
                return no();   // a line of one point is a dot: as it was
            }
            x = tx;
            y = ty;
        }
        trim();
        return n > 0;
    }

    private boolean no() {
        n = 0;
        return false;
    }

    //////////////////////////////////////////////////////////////
    // FILLED
    //////////////////////////////////////////////////////////////
    private float[] p = new float[128];
    /** the parts' boxes and which way each turns: five to a part, and where its fours start and end */
    private float[] box = new float[160];
    private int[] from = new int[32], to = new int[32];
    private int parts;
    private boolean both;

    /** A filled path. False: it can't be packed */
    boolean fill(Shape path, double flatness) {
        n = 0;
        lines = false;
        parts = 0;
        both = false;
        PathIterator it = path.getPathIterator(null, flatness);
        if (it.getWindingRule() != PathIterator.WIND_NON_ZERO) {
            return false;
        }
        float[] c = new float[6];
        int k = 0;
        for (; !it.isDone(); it.next()) {
            int type = it.currentSegment(c);
            if (type == PathIterator.SEG_LINETO) {
                k = point(k, c[0], c[1]);
                continue;
            }
            if (!part(k)) {
                return no();
            }
            k = point(0, type == PathIterator.SEG_CLOSE ? p[0] : c[0], type == PathIterator.SEG_CLOSE ? p[1] : c[1]);
        }
        if (!part(k) || both && cut()) {
            return no();
        }
        trim();
        return n > 1;
    }

    private int point(int k, float x, float y) {
        if (k * 2 + 2 > p.length) {
            p = java.util.Arrays.copyOf(p, p.length * 2);
        }
        p[k * 2] = x;
        p[k * 2 + 1] = y;
        return k + 1;
    }

    /** twice the area of a triangle, which way it turns as its sign */
    private static float area(float ax, float ay, float bx, float by, float cx, float cy) {
        return (bx - ax) * (cy - ay) - (by - ay) * (cx - ax);
    }

    /** the outline's part in p, k points. False: neither way of packing covers just what it fills */
    private boolean part(int k) {
        if (k < 3) {
            return true;
        }
        float left = 0, right = 0;
        for (int i = 0, j = k - 1; i + 1 < j; i++, j--) {
            float ax = p[i * 2], ay = p[i * 2 + 1], bx = p[i * 2 + 2], by = p[i * 2 + 3], dx = p[j * 2], dy = p[j * 2 + 1];
            float cx = p[j * 2 - 2], cy = p[j * 2 - 1];
            float one = area(ax, ay, bx, by, dx, dy), two = area(bx, by, cx, cy, dx, dy);
            left += Math.max(0, one) + Math.max(0, two);
            right += Math.max(0, -one) + Math.max(0, -two);
        }
        boolean strip = right(left, right);
        float mx = 0, my = 0;
        if (!strip) {
            // from its middle
            for (int i = 0; i < k; i++) {
                mx += p[i * 2];
                my += p[i * 2 + 1];
            }
            mx /= k;
            my /= k;
            left = right = 0;
            for (int i = 0; i < k; i++) {
                int j = (i + 1) % k;
                float a = area(mx, my, p[i * 2], p[i * 2 + 1], p[j * 2], p[j * 2 + 1]);
                left += Math.max(0, a);
                right += Math.max(0, -a);
            }
            if (!right(left, right)) {
                return false;
            }
        }
        if (n > 0) {
            four(BREAK, 0, 0, 0);
        }
        int first = n;
        if (strip) {
            for (int i = 0, j = k - 1; i <= j; i++, j--) {
                four(p[i * 2], p[i * 2 + 1], p[j * 2], p[j * 2 + 1]);
            }
        } else {
            for (int i = 0; i <= k; i++) {
                int j = i % k;
                four(mx, my, p[j * 2], p[j * 2 + 1]);
            }
        }
        if (left + right > SPECK) {
            if (parts == from.length) {
                box = java.util.Arrays.copyOf(box, box.length * 2);
                from = java.util.Arrays.copyOf(from, parts * 2);
                to = java.util.Arrays.copyOf(to, parts * 2);
            }
            float x0 = p[0], y0 = p[1], x1 = x0, y1 = y0;
            for (int i = 1; i < k; i++) {
                x0 = Math.min(x0, p[i * 2]);
                y0 = Math.min(y0, p[i * 2 + 1]);
                x1 = Math.max(x1, p[i * 2]);
                y1 = Math.max(y1, p[i * 2 + 1]);
            }
            int o = parts * 5;
            box[o] = x0;
            box[o + 1] = y0;
            box[o + 2] = x1;
            box[o + 3] = y1;
            box[o + 4] = left >= right ? 1 : -1;
            both |= box[o + 4] != box[4];
            from[parts] = first;
            to[parts++] = n;
        }
        return true;
    }

    /** Does a part turning one way touch one turning the other? There the outline has a hole, and the parts would not */
    private boolean cut() {
        if (parts > MANY) {
            return true;
        }
        for (int i = 1; i < parts; i++) {
            for (int j = 0, a = i * 5; j < i; j++) {
                int b = j * 5;
                if (box[a + 4] != box[b + 4] && box[a] <= box[b + 2] && box[b] <= box[a + 2]
                        && box[a + 1] <= box[b + 3] && box[b + 1] <= box[a + 3] && touch(i, j)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** more parts than this turning both ways: not worth comparing them all */
    private static final int MANY = 200;

    /** does any piece of part i's strip come near any of part j's (by their boxes)? */
    private boolean touch(int i, int j) {
        for (int a = from[i]; a + 1 < to[i]; a++) {
            float x0 = low(a, 0), x1 = high(a, 0), y0 = low(a, 1), y1 = high(a, 1);
            int o = j * 5;
            if (x0 > box[o + 2] || x1 < box[o] || y0 > box[o + 3] || y1 < box[o + 1]) {
                continue;
            }
            for (int b = from[j]; b + 1 < to[j]; b++) {
                if (x0 <= high(b, 0) && low(b, 0) <= x1 && y0 <= high(b, 1) && low(b, 1) <= y1) {
                    return true;
                }
            }
        }
        return false;
    }

    private float low(int a, int xy) {
        int o = a * 4 + xy;
        return Math.min(Math.min(t[o], t[o + 2]), Math.min(t[o + 4], t[o + 6]));
    }

    private float high(int a, int xy) {
        int o = a * 4 + xy;
        return Math.max(Math.max(t[o], t[o + 2]), Math.max(t[o + 4], t[o + 6]));
    }

    /** nearly all of it turns one way */
    private static boolean right(float left, float right) {
        return Math.min(left, right) <= Math.max(SPECK, Math.min(MOST, Math.max(left, right) * TOLERANCE));   // (false if a point isn't a number)
    }
}
