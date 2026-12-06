/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.geom.GeneralPath;
import java.util.Arrays;

/**
 * Voronoi cells for Kinseam brushes. Each cell is found by clipping a box
 * with the half-planes between its seed and the nearby seeds, nearest first, and
 * stopping once no further seed can reach the cell - fast enough to recompute
 * a few hundred cells every frame.
 */
public final class AlcVoronoi {

    private AlcVoronoi() {
    }

    /**
     * Cells for the first {@code count} seeds, inside the box (minX, minY)-(maxX, maxY).
     * Only cells for seeds 0..{@code cellsFor}-1 are built (the rest still shape them,
     * e.g. "ghost" seeds that close off the edge of a region).
     *
     * @return one polygon per built seed as {x0, y0, x1, y1, ...}; may be empty
     */
    public static float[][] cells(final float[] sx, final float[] sy, final int count, int cellsFor,
            final float minX, final float minY, final float maxX, final float maxY) {
        final float[][] out = new float[cellsFor][];
        if (cellsFor >= 48) {
            // Kinseam: each cell is worked out on its own, so big weaves use every drawing core
            AlcParallel.forEach(cellsFor, new java.util.function.IntConsumer() {

                public void accept(int i) {
                    out[i] = cell(i, sx, sy, count, minX, minY, maxX, maxY, SCRATCH.get());
                }
            });
        } else {
            Scratch sc = new Scratch();
            for (int i = 0; i < cellsFor; i++) {
                out[i] = cell(i, sx, sy, count, minX, minY, maxX, maxY, sc);
            }
        }
        return out;
    }

    private static final class Scratch {

        long[] keys = new long[0];
        float[] dist = new float[0], bufA = new float[0], bufB = new float[0];

        void size(int count) {
            if (keys.length < count) {
                keys = new long[count];
                dist = new float[count];
            }
            if (bufA.length < (count + 8) * 2) {
                bufA = new float[(count + 8) * 2];
                bufB = new float[(count + 8) * 2];
            }
        }
    }
    private static final ThreadLocal<Scratch> SCRATCH = new ThreadLocal<Scratch>() {

        @Override
        protected Scratch initialValue() {
            return new Scratch();
        }
    };

    private static float[] cell(int i, float[] sx, float[] sy, int count, float minX, float minY, float maxX, float maxY, Scratch sc) {
        sc.size(count);
        long[] keys = sc.keys;
        float[] dist = sc.dist, bufA = sc.bufA, bufB = sc.bufB;
        final float x = sx[i], y = sy[i];
        for (int j = 0; j < count; j++) {
            float dx = sx[j] - x, dy = sy[j] - y;
            dist[j] = dx * dx + dy * dy;
            // positive floats sort like their bit patterns: pack distance + index
            keys[j] = ((long) Float.floatToIntBits(dist[j]) << 32) | j;
        }
        Arrays.sort(keys, 0, count);
        float[] poly = bufA;
        int n = 4;
        poly[0] = minX;
        poly[1] = minY;
        poly[2] = maxX;
        poly[3] = minY;
        poly[4] = maxX;
        poly[5] = maxY;
        poly[6] = minX;
        poly[7] = maxY;
        for (int k = 0; k < count && n > 0; k++) {
            int j = (int) (keys[k] & 0xffffffffL);
            if (j == i) {
                continue;
            }
            // furthest vertex from the seed: seeds further than twice that can't cut
            float r2 = 0;
            for (int v = 0; v < n; v++) {
                float dx = poly[v * 2] - x, dy = poly[v * 2 + 1] - y;
                r2 = Math.max(r2, dx * dx + dy * dy);
            }
            if (dist[j] > 4 * r2) {
                break;
            }
            if (dist[j] < 1e-6f) {
                continue;  // duplicate seed
            }
            float nx = sx[j] - x, ny = sy[j] - y;
            float mx = (sx[j] + x) / 2, my = (sy[j] + y) / 2;
            float[] dst = poly == bufA ? bufB : bufA;
            n = clip(poly, n, nx, ny, mx, my, dst);
            poly = dst;
        }
        return n >= 3 ? Arrays.copyOf(poly, n * 2) : new float[0];
    }

    /** Keep the part of a convex polygon on the seed's side of the bisector. */
    private static int clip(float[] p, int n, float nx, float ny, float mx, float my, float[] out) {
        int m = 0;
        for (int v = 0; v < n; v++) {
            float ax = p[v * 2], ay = p[v * 2 + 1];
            int w = (v + 1) % n;
            float bx = p[w * 2], by = p[w * 2 + 1];
            float da = (ax - mx) * nx + (ay - my) * ny;
            float db = (bx - mx) * nx + (by - my) * ny;
            boolean ina = da <= 0, inb = db <= 0;
            if (ina) {
                out[m++] = ax;
                out[m++] = ay;
            }
            if (ina != inb) {
                float t = da / (da - db);
                out[m++] = ax + (bx - ax) * t;
                out[m++] = ay + (by - ay) * t;
            }
        }
        return m / 2;
    }

    /** Shrink a polygon towards its centre by {@code gap} pixels (approximately). */
    public static float[] inset(float[] poly, float gap) {
        int n = poly.length / 2;
        if (n < 3 || gap <= 0) {
            return poly;
        }
        float cx = 0, cy = 0;
        for (int v = 0; v < n; v++) {
            cx += poly[v * 2];
            cy += poly[v * 2 + 1];
        }
        cx /= n;
        cy /= n;
        float[] out = new float[poly.length];
        for (int v = 0; v < n; v++) {
            float dx = poly[v * 2] - cx, dy = poly[v * 2 + 1] - cy;
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            float k = d > gap ? (d - gap) / d : 0.05f;
            out[v * 2] = cx + dx * k;
            out[v * 2 + 1] = cy + dy * k;
        }
        return out;
    }

    /** Append a polygon to a path as a closed outline. */
    public static void addTo(GeneralPath path, float[] poly) {
        if (poly.length < 6) {
            return;
        }
        path.moveTo(poly[0], poly[1]);
        for (int v = 2; v < poly.length; v += 2) {
            path.lineTo(poly[v], poly[v + 1]);
        }
        path.closePath();
    }
}
