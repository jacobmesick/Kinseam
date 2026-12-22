package org.alchemy.core;

import java.util.Random;

/**
 * Steady Hand: the pen point is steadied before any brush sees it. Slow, shaky movement is smoothed
 * a lot; fast movement hardly at all (so it doesn't trail behind the pen); the line always ends
 * where the pen lifts; Off changes nothing.
 */
public class SteadyCheck {

    static int bad;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            bad++;
        }
    }

    static final int HZ = 200;   // a tablet's report rate
    static final long STEP = 1_000_000_000L / HZ;

    /** how far the points stray from the true line y = 300, as RMS, after the first 0.3 s */
    static double shake(int level, double speed, double noise, long seed) {
        AlcSteady.Stroke s = new AlcSteady.Stroke(level);
        Random r = new Random(seed);
        double sum = 0;
        int n = 0;
        for (int i = 0; i < HZ * 2; i++) {
            float x = (float) (100 + speed * i / HZ), y = (float) (300 + r.nextGaussian() * noise);
            float[] p = i == 0 ? s.start(x, y, i * STEP) : s.move(x, y, i * STEP);
            if (i > HZ * 3 / 10) {
                sum += (p[1] - 300) * (p[1] - 300);
                n++;
            }
        }
        return Math.sqrt(sum / n);
    }

    /** how far behind the pen the steadied point is at the end of a fast straight stroke */
    static double lag(int level, double speed) {
        AlcSteady.Stroke s = new AlcSteady.Stroke(level);
        float[] p = null;
        float x = 0;
        for (int i = 0; i < HZ / 4; i++) {
            x = (float) (100 + speed * i / HZ);
            p = i == 0 ? s.start(x, 300, i * STEP) : s.move(x, 300, i * STEP);
        }
        return x - p[0];
    }

    public static void main(String[] args) {
        need(AlcSteady.LEVELS.length == 4 && AlcSteady.LEVELS[0].equals("Off"), "four strengths: Off, Light, Medium, Strong");

        // a slow line with a shaky hand (1.5 px of tremor at 40 px a second)
        double raw = shake(AlcSteady.OFF, 40, 1.5, 1);
        double light = shake(AlcSteady.LIGHT, 40, 1.5, 1), medium = shake(AlcSteady.MEDIUM, 40, 1.5, 1), strong = shake(AlcSteady.STRONG, 40, 1.5, 1);
        need(Math.abs(raw - 1.5) < 0.2, "Off: the points as the pen gave them (" + f(raw) + " px of shake)");
        need(light < raw * 0.7, "Light takes out at least 30% of the shake: " + f(light));
        need(medium < raw * 0.5, "Medium at least half: " + f(medium));
        need(strong < raw * 0.3, "Strong at least 70%: " + f(strong));

        // a fast gesture (1500 px a second) stays with the pen
        need(lag(AlcSteady.OFF, 1500) == 0, "Off: no lag");
        need(lag(AlcSteady.LIGHT, 1500) <= 2, "Light keeps up with a fast stroke: " + f(lag(AlcSteady.LIGHT, 1500)) + " px behind");
        need(lag(AlcSteady.MEDIUM, 1500) <= 4, "Medium too: " + f(lag(AlcSteady.MEDIUM, 1500)) + " px behind");
        need(lag(AlcSteady.STRONG, 1500) <= 8, "Strong stays close: " + f(lag(AlcSteady.STRONG, 1500)) + " px behind");

        // the line ends where the pen lifts
        AlcSteady.Stroke s = new AlcSteady.Stroke(AlcSteady.STRONG);
        s.start(100, 100, 0);
        for (int i = 1; i < 40; i++) {
            s.move(100 + i * 10, 100, i * STEP);
        }
        float[] last = s.move(500, 120, 40 * STEP);
        float[] end = s.end(500, 120);
        need(last[0] < 499 && end != null && end[0] == 500 && end[1] == 120, "lifting the pen catches the line up to the real end point");
        AlcSteady.Stroke still = new AlcSteady.Stroke(AlcSteady.STRONG);
        still.start(50, 50, 0);
        for (int i = 1; i < 200; i++) {
            still.move(50, 50, i * STEP);
        }
        need(still.end(50, 50) == null, "nothing extra when the line already ends there");

        // the first point is where the pen touched down
        float[] first = new AlcSteady.Stroke(AlcSteady.STRONG).start(321, 123, 0);
        need(first[0] == 321 && first[1] == 123, "the stroke starts where the pen touches down");

        // pressure doesn't flicker (a jumpy sensor: 0.5 +/- 0.1)
        AlcSteady.Stroke ps = new AlcSteady.Stroke(AlcSteady.MEDIUM);
        Random r = new Random(5);
        double pr = 0, rr = 0;
        for (int i = 0; i < HZ; i++) {
            float in = (float) (0.5 + r.nextGaussian() * 0.1);
            float out = i == 0 ? ps.startPressure(in, 0) : ps.pressure(in, i * STEP);
            if (i > HZ / 5) {
                pr += (out - 0.5) * (out - 0.5);
                rr += (in - 0.5) * (in - 0.5);
            }
        }
        need(Math.sqrt(pr) < Math.sqrt(rr) * 0.6, "pressure flicker is calmed (" + f(Math.sqrt(pr / (HZ * 0.8))) + " vs " + f(Math.sqrt(rr / (HZ * 0.8))) + ")");

        // the same moment twice (two events in one tick) doesn't blow up
        AlcSteady.Stroke same = new AlcSteady.Stroke(AlcSteady.STRONG);
        same.start(10, 10, 1000);
        float[] q = same.move(20, 10, 1000);
        need(!Float.isNaN(q[0]) && q[0] >= 10 && q[0] <= 20, "two points at the same instant stay sane (" + q[0] + ")");

        System.out.println(bad == 0 ? "SteadyCheck OK" : "SteadyCheck FAILED " + bad);
        System.exit(bad == 0 ? 0 : 1);
    }

    static String f(double v) {
        return String.format(java.util.Locale.ROOT, "%.2f", v);
    }
}
