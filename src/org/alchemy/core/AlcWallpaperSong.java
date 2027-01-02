/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.io.DataOutputStream;
import java.util.Random;

/**
 * Kinseam wallpaper: the song a drawing dances to once, so that its wallpaper can learn how each shape answers what it
 * hears. Every bar is another mix of kick, snare, hats, bass and melody, each also alone and at other loudnesses, so the
 * parts can be told apart. Always the same song: what a wallpaper hears in it is worked out beforehand
 * (data/wallpaper/heard.json, by tools/wallpaper/heard.js, to be run again when this or ears.js changes).
 */
public final class AlcWallpaperSong {

    static final int RATE = 44100, SECONDS = 32;
    static final double BEAT = 60 / 124.0;
    /** these bars have everything in them: what crawls, walks or dances by itself is taken from here, and goes round */
    static final int FULL = 6, BARS = 5;

    private AlcWallpaperSong() {
    }

    /** writes it as big-endian floats, for heard.js */
    public static void main(String[] a) throws Exception {
        DataOutputStream o = new DataOutputStream(new java.io.BufferedOutputStream(new java.io.FileOutputStream(a[0])));
        for (float v : make()) {
            o.writeFloat(v);
        }
        o.close();
    }

    static float[] make() {
        Random r = new Random(20270101);
        double[] x = new double[RATE * SECONDS];
        for (int bar = 0; bar * 4 * BEAT < SECONDS; bar++) {
            // the first bars one thing at a time, then any mix
            boolean kick = bar < 6 ? bar == 0 || bar == 5 : r.nextDouble() < .7, snare = bar < 6 ? bar == 1 || bar == 5 : r.nextDouble() < .65;
            boolean bass = bar < 6 ? bar == 3 : r.nextDouble() < .7, tune = bar < 6 ? bar == 4 : r.nextDouble() < .7, wobble = r.nextDouble() < .3;
            boolean full = bar >= FULL && bar < FULL + BARS;
            kick |= full;
            bass |= full;
            int hats = bar < 6 ? bar == 2 || bar == 5 ? 2 : 0 : r.nextInt(4);
            double loud = bar < 6 ? 1 : .45 + .55 * r.nextDouble(), low = 44 + 18 * r.nextDouble();
            for (int s = 0; s < 16; s++) {
                double at = (bar * 4 + s / 4.0) * BEAT;
                if (kick && (s % 4 == 0 || r.nextDouble() < .1)) {
                    double d = 9 + 7 * r.nextDouble(), g = .75 * loud;
                    for (int i = 0, n = from(x, at); i < .35 * RATE && n + i < x.length; i++) {
                        double u = i / (double) RATE;
                        x[n + i] += g * Math.exp(-u * d) * Math.sin(2 * Math.PI * (low * u + 2.4 * (1 - Math.exp(-u * 35))));
                    }
                }
                if (snare && (s % 8 == 4 || r.nextDouble() < .06)) {
                    double d = 16 + 12 * r.nextDouble(), f = 170 + 50 * r.nextDouble(), g = .55 * loud;
                    for (int i = 0, n = from(x, at); i < .35 * RATE && n + i < x.length; i++) {
                        double u = i / (double) RATE;
                        x[n + i] += g * Math.exp(-u * d) * .35 * (r.nextGaussian() + Math.sin(2 * Math.PI * f * u));
                    }
                }
                if (hats == 1 && s % 4 == 2 || hats == 2 && s % 2 == 0 || hats == 3) {
                    double d = 40 + 80 * r.nextDouble(), g = .1 * loud * (.5 + .5 * r.nextDouble()), p1 = 0, p2 = 0;
                    for (int i = 0, n = from(x, at); i < .2 * RATE && n + i < x.length; i++) {
                        double w = r.nextGaussian();
                        x[n + i] += g * Math.exp(-i * d / RATE) * (w - 2 * p1 + p2);
                        p2 = p1;
                        p1 = w;
                    }
                }
                if (bass && s % 2 == 0 && r.nextDouble() < .8) {
                    double f = note(new int[]{41, 43, 46, 48, 36}[r.nextInt(5)]), d = 3 + 6 * r.nextDouble(), w = new int[]{6, 8, 12}[r.nextInt(3)], g = .28 * loud;
                    for (int i = 0, n = from(x, at); i < .5 * RATE && n + i < x.length; i++) {
                        double u = i / (double) RATE;
                        x[n + i] += g * Math.exp(-u * d) * (wobble ? .5 + .5 * Math.sin(2 * Math.PI * w * u) : 1) * (Math.sin(2 * Math.PI * f * u) + .3 * Math.sin(4 * Math.PI * f * u));
                    }
                }
                if (tune && s % 2 == 0 && r.nextDouble() < .7) {
                    double f = note(new int[]{62, 65, 67, 70, 72, 74, 77, 79, 86}[r.nextInt(9)]), d = 1 + 4 * r.nextDouble(), len = BEAT * (.4 + 1.2 * r.nextDouble());
                    double h3 = .5 * r.nextDouble(), h5 = .3 * r.nextDouble(), g = .13 * loud;
                    for (int i = 0, n = from(x, at); i < len * RATE && n + i < x.length; i++) {
                        double u = i / (double) RATE, p = 2 * Math.PI * f * u;
                        x[n + i] += g * Math.min(1, u * 40) * Math.min(1, (len - u) * 60) * Math.exp(-u * d) * (Math.sin(p) + .5 * Math.sin(2 * p) + h3 * Math.sin(3 * p) + h5 * Math.sin(5 * p));
                    }
                }
            }
        }
        float[] out = new float[x.length];
        for (int i = 0; i < x.length; i++) {
            out[i] = (float) Math.tanh(x[i] * .9);
        }
        return out;
    }

    private static int from(double[] x, double at) {
        return Math.min(x.length, (int) Math.round(at * RATE));
    }

    private static double note(int midi) {
        return 440 * Math.pow(2, (midi - 69) / 12.0);
    }
}
