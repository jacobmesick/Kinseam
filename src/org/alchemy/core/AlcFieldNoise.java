/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.util.Random;

/** Kinseam: AlcMath's Perlin noise (0..1), the same every time Kinseam starts, and without making its cosine table at every call */
final class AlcFieldNoise {

    private static final int Y = 4, Z = 8, SIZE = 4095, OCTAVES = 4, TURN = 720;
    private static final float[] TABLE = new float[SIZE + 1], EASE = new float[TURN / 2 + 1];

    static {
        Random r = new Random(20261230);
        for (int i = 0; i <= SIZE; i++) {
            TABLE[i] = r.nextFloat();
        }
        for (int i = 0; i < EASE.length; i++) {
            EASE[i] = 0.5f * (1 - (float) Math.cos(i * Math.PI * 2 / TURN));
        }
    }

    private AlcFieldNoise() {
    }

    private static float ease(float f) {
        return EASE[(int) (f * (TURN / 2))];
    }

    static float at(float x, float y, float z) {
        x = Math.abs(x);
        y = Math.abs(y);
        z = Math.abs(z);
        int xi = (int) x, yi = (int) y, zi = (int) z;
        float xf = x - xi, yf = y - yi, zf = z - zi, sum = 0, loud = 0.5f;
        for (int o = 0; o < OCTAVES; o++) {
            int of = xi + (yi << Y) + (zi << Z);
            float ex = ease(xf), ey = ease(yf), a = plane(of, ex, ey), b = plane(of + (1 << Z), ex, ey);
            sum += (a + ease(zf) * (b - a)) * loud;
            loud *= 0.5f;
            xi <<= 1;
            yi <<= 1;
            zi <<= 1;
            xf *= 2;
            yf *= 2;
            zf *= 2;
            if (xf >= 1) {
                xi++;
                xf--;
            }
            if (yf >= 1) {
                yi++;
                yf--;
            }
            if (zf >= 1) {
                zi++;
                zf--;
            }
        }
        return sum;
    }

    private static float plane(int of, float ex, float ey) {
        float a = TABLE[of & SIZE], b = TABLE[of + (1 << Y) & SIZE];
        a += ex * (TABLE[of + 1 & SIZE] - a);
        b += ex * (TABLE[of + (1 << Y) + 1 & SIZE] - b);
        return a + ey * (b - a);
    }
}
