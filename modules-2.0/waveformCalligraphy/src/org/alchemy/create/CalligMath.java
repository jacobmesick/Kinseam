/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Waveform Calligraphy brush: the maths, kept apart so it can be tested headless
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.geom.GeneralPath;

/** The broad nib, tapering, recording the waveform into the ink, drying, and the outline */
final class CalligMath {

    private CalligMath() {
    }

    /** A broad nib's width (0..1) moving at angle 'dir' with the nib held at 'nibAngle' */
    static double nib(double dir, double nibAngle, double hair) {
        return hair + (1 - hair) * Math.abs(Math.sin(dir - nibAngle));
    }

    private static double smooth(double x) {
        x = Math.max(0, Math.min(1, x));
        return x * x * (3 - 2 * x);
    }

    /** 0 at both ends of a 'len' px stroke, 1 once 'ramp' px in */
    static double taper(double s, double len, double ramp) {
        return smooth(s / ramp) * smooth((len - s) / ramp);
    }

    /**
     * 'count' values from the newest end of the waveform, oldest first: each the average of a
     * slice of 'stride' samples (a smooth edge rather than aliased steps; a fast buzz averages out)
     */
    static float[] record(float[] wave, int n, int count, int stride) {
        float[] out = new float[count];
        if (wave == null || n <= 0) {
            return out;
        }
        for (int j = 0; j < count; j++) {
            int e = Math.max(0, Math.min(n - 1, n - 1 - (count - 1 - j) * stride));
            int from = Math.max(0, e - stride + 1);
            float sum = 0;
            for (int i = from; i <= e; i++) {
                sum += wave[i];
            }
            out[j] = sum / (e - from + 1);
        }
        return out;
    }

    /** Each value eased on from the one before (starting from 'prev'), 'k' of the way each step */
    static float[] follow(float prev, float[] raw, float k) {
        float[] out = new float[raw.length];
        for (int i = 0; i < raw.length; i++) {
            prev += (raw[i] - prev) * k;
            out[i] = prev;
        }
        return out;
    }

    /** A waveform value scaled to the recent peak, -1..1 (quiet sound is not blown up) */
    static double norm(float v, float peak) {
        double x = v / Math.max(peak, 0.05);
        return Math.max(-1, Math.min(1, x));
    }

    /** How wet ink 'ageMs' old is: 1 until 'dryS' seconds, then drying over a second (dryS 0: never) */
    static double wet(long ageMs, double dryS) {
        if (dryS <= 0) {
            return 1;
        }
        double t = ageMs / 1000.0 - dryS;
        return t <= 0 ? 1 : Math.max(0, 1 - t);
    }

    /**
     * Adds the stroke's outline: the first 'count' points offset by left[i] on the left going
     * forward, then by right[i] on the right coming back. Directions are smoothed over 2 points
     * each way.
     */
    static void outline(GeneralPath g, float[][] pts, int count, double[] left, double[] right) {
        if (count < 2) {
            return;
        }
        float[] nx = new float[count], ny = new float[count];
        for (int i = 0; i < count; i++) {
            float[] a = pts[Math.max(0, i - 2)], b = pts[Math.min(count - 1, i + 2)];
            double dx = b[0] - a[0], dy = b[1] - a[1], len = Math.hypot(dx, dy);
            if (len < 1e-9) {
                nx[i] = i > 0 ? nx[i - 1] : 0;
                ny[i] = i > 0 ? ny[i - 1] : 1;
            } else {
                nx[i] = (float) (-dy / len);
                ny[i] = (float) (dx / len);
            }
        }
        for (int i = 0; i < count; i++) {
            float x = (float) (pts[i][0] + nx[i] * left[i]), y = (float) (pts[i][1] + ny[i] * left[i]);
            if (i == 0) {
                g.moveTo(x, y);
            } else {
                g.lineTo(x, y);
            }
        }
        for (int i = count - 1; i >= 0; i--) {
            g.lineTo((float) (pts[i][0] - nx[i] * right[i]), (float) (pts[i][1] - ny[i] * right[i]));
        }
        g.closePath();
    }
}
