/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Brush Lab
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;

/**
 * Brush Lab maths: how a wire shapes its input, how hits decay, how the path is smoothed,
 * shaken and waved, and the vector marks laid along it (ribbons, lines, dots, stamps).
 * Everything here is plain geometry; the music sources are read in {@link #music}.
 */
public final class AlcLab {

    /** Pen sources: part of what you drew, the same Ink or Live */
    public static final String[] PEN = {"Pressure", "Speed", "Tilt", "Along"};
    /** Chance: Random is fixed per mark; Noise drifts along the stroke (and in time when Live) */
    public static final String[] CHANCE = {"Random", "Noise"};
    /** Hit randoms: a new random amount for every mark on each kick, beat, snare, hat or bar */
    public static final String[] HITS = {"Kick random", "Beat random", "Snare random", "Hat random", "Bar random"};
    /** Time: Age rises from 0 to 1 over the stroke's first 8 seconds */
    public static final String[] TIME = {"Age"};
    /** The song sections, 0..1 */
    public static final String[] SECTIONS = {"Build", "Drop", "Breakdown"};

    /** how intense the music is (AlcIntensity) */
    public static final String INTENSITY = "Intensity";

    private AlcLab() {
    }

    public static boolean isPen(String source) {
        return AlcRecipe.indexOf(PEN, source) >= 0;
    }

    public static boolean isHit(String source) {
        return AlcRecipe.indexOf(HITS, source) >= 0;
    }

    /**
     * A hit random's count now: it goes up by one on each hit (0 for other sources). Kick, Snare and Hat
     * count the hits heard; Beat and Bar count the tempo clock's beats and bars.
     */
    public static long hits(String source) {
        if ("Kick random".equals(source)) {
            return AlcAudio.get().getKickCount();
        } else if ("Snare random".equals(source)) {
            return AlcAudio.get().getSnareCount();
        } else if ("Hat random".equals(source)) {
            return AlcAudio.get().getHatCount();
        } else if ("Beat random".equals(source) || "Bar random".equals(source)) {
            double b = AlcAudioClock.get().beatsNow();
            if (!(Math.abs(b) < 1e12)) {
                return 0;
            }
            long n = (long) Math.floor("Bar random".equals(source) ? b / 4 : b);
            return Math.max(0, n);
        }
        return 0;
    }

    /** what can make a layer's colours change places: the choices of Swap on, sliders and nodes alike */
    public static final String[] SWAPS = {"off", "beat", "bar", "kick", "snare"};

    /** the hits a Swap on counts, as hits() knows them (null: off) */
    public static String swapSource(String on) {
        int k = AlcRecipe.indexOf(SWAPS, on);
        return k <= 0 ? null : Character.toUpperCase(on.charAt(0)) + on.substring(1) + " random";
    }

    /**
     * How far a swap has got: 0 as they were, 1 swapped. It heads for the side the count of hits asks for, taking fade ms
     * to cross, from wherever it is: a hit halfway turns it round without a jump
     */
    public static float swap(float at, long hits, double dtMs, float fade) {
        float to = hits % 2 != 0 ? 1 : 0;
        if (fade < 1) {
            return to;
        }
        float step = (float) (dtMs / fade);
        return Math.abs(to - at) <= step + 0.0001f ? to : at + (to > at ? step : -step);
    }

    /** these colours, faded into the same ones from the other end */
    public static java.util.List<java.awt.Color> swapped(java.util.List<java.awt.Color> l, float at) {
        if (at <= 0) {
            return l;
        }
        java.util.List<java.awt.Color> out = new java.util.ArrayList<java.awt.Color>(l.size());
        for (int i = 0; i < l.size(); i++) {
            java.awt.Color b = l.get(l.size() - 1 - i);
            out.add(at >= 1 ? b : mix(l.get(i), b, at));
        }
        return out;
    }

    /** Every source, in the order the Lab lists them */
    public static String[] sources() {
        String[] m = AlcModulation.sources();
        java.util.List<String> l = new java.util.ArrayList<String>();
        java.util.Collections.addAll(l, PEN);
        java.util.Collections.addAll(l, m);
        l.add(INTENSITY);
        java.util.Collections.addAll(l, SECTIONS);
        java.util.Collections.addAll(l, TIME);
        java.util.Collections.addAll(l, CHANCE);
        java.util.Collections.addAll(l, HITS);
        return l.toArray(new String[0]);
    }

    /** One line about a source, for tooltips */
    public static String describe(String source) {
        if ("Pressure".equals(source)) {
            return "How hard you press the pen (a mouse counts as full)";
        } else if ("Speed".equals(source)) {
            return "How fast you drew that part of the stroke";
        } else if ("Tilt".equals(source)) {
            return "How far the pen leans (pen tablets that report it)";
        } else if ("Along".equals(source)) {
            return "0 where the stroke starts, 1 where it ends";
        } else if ("Random".equals(source)) {
            return "A different amount for every mark (Live: changes all the time)";
        } else if ("Noise".equals(source)) {
            return "Drifts smoothly along the stroke (Live: and in time)";
        } else if ("Kick random".equals(source)) {
            return "A new random amount for every mark on each kick drum";
        } else if ("Beat random".equals(source)) {
            return "A new random amount for every mark on each beat of the tempo";
        } else if ("Snare random".equals(source)) {
            return "A new random amount for every mark on each snare or clap";
        } else if ("Hat random".equals(source)) {
            return "A new random amount for every mark on each hi-hat";
        } else if ("Bar random".equals(source)) {
            return "A new random amount for every mark at the start of each bar";
        } else if ("Age".equals(source)) {
            return "Rises from 0 to 1 over the stroke's first 8 seconds";
        } else if ("Build".equals(source)) {
            return "Rises through a build-up in the song";
        } else if ("Drop".equals(source)) {
            return "1 while the song is in a drop";
        } else if ("Breakdown".equals(source)) {
            return "1 while the song is in a breakdown";
        }
        return INTENSITY.equals(source) ? "How intense the music is: how many hits, and how loud. It follows a build or a drop, not every beat" : AlcModulation.describe(source);
    }

    /** A music source now, 0..1 (0 for pen, time and chance sources, or unknown names) */
    public static float music(String source, long now) {
        if (isHit(source)) {
            return 0;
        }
        AlcAudioSections sec = AlcAudioSections.get();
        if ("Build".equals(source)) {
            return sec.getSection() == AlcAudioSections.BUILD ? Math.min(1f, 0.25f + 0.125f * sec.getSectionBars()) : 0;
        } else if ("Drop".equals(source)) {
            return sec.getSection() == AlcAudioSections.DROP ? 1 : 0;
        } else if ("Breakdown".equals(source)) {
            return sec.getSection() == AlcAudioSections.BREAKDOWN ? 1 : 0;
        }
        if (INTENSITY.equals(source)) {
            return AlcIntensity.heard(now);
        }
        AlcModulation m = AlcModulation.get();
        m.countBars();
        float v = m.signal(source, AlcAudio.get(), now);
        return v > 0 ? Math.min(1, v) : 0;
    }

    // ---------------------------------------------------------------- wires

    /** A wire's shape applied to an input 0..1 (clamped; NaN reads as 0) */
    public static float shape(String shape, float f) {
        if (!(f > 0)) {
            f = 0;
        } else if (f > 1) {
            f = 1;
        }
        if ("ease in".equals(shape)) {
            return f * f;
        } else if ("ease out".equals(shape)) {
            return 1 - (1 - f) * (1 - f);
        } else if ("smooth".equals(shape)) {
            return f * f * (3 - 2 * f);
        } else if ("step".equals(shape)) {
            return f >= 0.5f ? 1 : 0;
        } else if ("invert".equals(shape)) {
            return 1 - f;
        }
        return f;
    }

    /** What a wire multiplies its setting by, for input f */
    public static float mult(AlcRecipe.Wire w, float f) {
        return w.from + (w.to - w.from) * shape(w.shape, f);
    }

    /** Hits: rise at once, fall away over decayMs */
    public static float envelope(float prev, float target, double dtMs, int decayMs) {
        if (target >= prev || decayMs <= 0) {
            return target;
        }
        return (float) (target + (prev - target) * Math.exp(-dtMs / decayMs));
    }

    /** Smooth value noise in -1..1, by position, repeatable per seed */
    public static float noise(long seed, double x) {
        double fl = Math.floor(x);
        long k = (long) fl;
        double t = x - fl;
        t = t * t * (3 - 2 * t);
        return (float) (hash(seed, k) + (hash(seed, k + 1) - hash(seed, k)) * t);
    }

    static double hash(long seed, long k) {
        long h = seed * 0x9E3779B97F4A7C15L + k * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 31;
        h *= 0x94D049BB133111EBL;
        h ^= h >>> 29;
        return ((h >>> 11) / (double) (1L << 53)) * 2 - 1;
    }

    // ---------------------------------------------------------------- path

    /** Distance along the path at each point */
    public static float[] arc(float[] xs, float[] ys, int n) {
        float[] a = new float[Math.max(1, n)];
        for (int i = 1; i < n; i++) {
            a[i] = a[i - 1] + (float) Math.hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1]);
        }
        return a;
    }

    /**
     * The path after Smooth (0..100), then Jitter and Wave (pixels, per point) across it.
     * The two ends stay where you put them.
     */
    public static float[][] modifyPath(float[] xs, float[] ys, int n, float smooth, float[] jitter, float[] wave, float wavelength, long seed) {
        float[] x = java.util.Arrays.copyOf(xs, n), y = java.util.Arrays.copyOf(ys, n);
        int r = Math.round(Math.max(0, Math.min(100, smooth)) / 100f * 12);
        if (r > 0 && n > 2) {
            float[] sx = new float[n], sy = new float[n];
            for (int i = 0; i < n; i++) {
                int k = Math.min(r, Math.min(i, n - 1 - i));
                float tx = 0, ty = 0;
                for (int j = i - k; j <= i + k; j++) {
                    tx += xs[j];
                    ty += ys[j];
                }
                sx[i] = tx / (2 * k + 1);
                sy[i] = ty / (2 * k + 1);
            }
            x = sx;
            y = sy;
        }
        boolean any = false;
        for (int i = 0; i < n; i++) {
            any |= jitter[i] != 0 || wave[i] != 0;
        }
        if (!any || n < 2) {
            return new float[][]{x, y};
        }
        float[] a = arc(x, y, n);
        float[] ox = new float[n], oy = new float[n];
        double wl = Math.max(1, wavelength);
        for (int i = 0; i < n; i++) {
            int j = Math.min(i + 1, n - 1), k = Math.max(0, i - 1);
            double ang = Math.atan2(y[j] - y[k], x[j] - x[k]);
            double off = wave[i] * Math.sin(2 * Math.PI * a[i] / wl) + jitter[i] * noise(seed, a[i] / 24.0);
            ox[i] = (float) (x[i] - Math.sin(ang) * off);
            oy[i] = (float) (y[i] + Math.cos(ang) * off);
        }
        return new float[][]{ox, oy};
    }

    /** Width factor at a place along the stroke (0..1) for Taper (0..100) */
    public static float taper(float along, float taper) {
        float t = Math.max(0, Math.min(100, taper)) / 200f;
        if (t <= 0) {
            return 1;
        }
        float f = Math.min(1, Math.min(along, 1 - along) / t);
        f = Math.max(0, f);
        return f * f * (3 - 2 * f);
    }

    /** x, y and the path's angle at a distance along it */
    public static float[] at(float[] xs, float[] ys, float[] arc, int n, float s) {
        if (n < 2) {
            return new float[]{xs[0], ys[0], 0};
        }
        int lo = 0, hi = n - 1;
        while (lo < hi - 1) {
            int mid = (lo + hi) >>> 1;
            if (arc[mid] <= s) {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        float l = arc[lo + 1] - arc[lo];
        float t = l <= 0 ? 0 : Math.max(0, Math.min(1, (s - arc[lo]) / l));
        return new float[]{xs[lo] + (xs[lo + 1] - xs[lo]) * t, ys[lo] + (ys[lo + 1] - ys[lo]) * t,
            (float) Math.atan2(ys[lo + 1] - ys[lo], xs[lo + 1] - xs[lo])};
    }

    // ---------------------------------------------------------------- marks

    /** A filled band along the path, halfWidth per point; one point makes a dot */
    public static void ribbon(GeneralPath out, float[] xs, float[] ys, int n, float[] half) {
        if (n < 1) {
            return;
        }
        if (n == 1) {
            dot(out, xs[0], ys[0], half[0]);
            return;
        }
        float[] lx = new float[n], ly = new float[n], rx = new float[n], ry = new float[n];
        for (int i = 0; i < n; i++) {
            int j = Math.min(i + 1, n - 1), k = Math.max(0, i - 1);
            double a = Math.atan2(ys[j] - ys[k], xs[j] - xs[k]);
            float h = Math.max(0, half[i]);
            float sx = (float) Math.sin(a) * h, cy = (float) Math.cos(a) * h;
            lx[i] = xs[i] - sx;
            ly[i] = ys[i] + cy;
            rx[i] = xs[i] + sx;
            ry[i] = ys[i] - cy;
        }
        out.moveTo(lx[0], ly[0]);
        for (int i = 1; i < n; i++) {
            out.lineTo(lx[i], ly[i]);
        }
        for (int i = n - 1; i >= 0; i--) {
            out.lineTo(rx[i], ry[i]);
        }
        out.closePath();
    }

    /** count thin ribbons side by side, gap apart, centred on the path; line i into out[i] */
    public static void lines(GeneralPath[] out, float[] xs, float[] ys, int n, int count, float gap, float[] half) {
        for (int i = 0; i < count && i < out.length; i++) {
            float d = (i - (count - 1) / 2f) * gap;
            float[][] o = offset(xs, ys, n, d);
            ribbon(out[i], o[0], o[1], n, half);
        }
    }

    /** The path moved sideways by d (positive = to the right of travel, down for left-to-right) */
    public static float[][] offset(float[] xs, float[] ys, int n, float d) {
        float[] ox = new float[n], oy = new float[n];
        for (int i = 0; i < n; i++) {
            int j = Math.min(i + 1, n - 1), k = Math.max(0, i - 1);
            double a = n < 2 ? 0 : Math.atan2(ys[j] - ys[k], xs[j] - xs[k]);
            ox[i] = (float) (xs[i] - Math.sin(a) * d);
            oy[i] = (float) (ys[i] + Math.cos(a) * d);
        }
        return new float[][]{ox, oy};
    }

    /** Places for marks every spacing px from the start (arc positions into outS); how many */
    public static int marks(float[] xs, float[] ys, int n, float spacing, float[] outS, int max) {
        if (n < 1 || max < 1) {
            return 0;
        }
        float[] a = arc(xs, ys, n);
        float total = a[n - 1], sp = Math.max(0.5f, spacing);
        int c = 0;
        for (float s = 0; s <= total + 0.001f && c < max && c < outS.length; s += sp) {
            outS[c++] = s;
        }
        return c;
    }

    public static void dot(GeneralPath out, float x, float y, float r) {
        r = Math.max(0.25f, r);
        out.append(new Ellipse2D.Float(x - r, y - r, 2 * r, 2 * r), false);
    }

    /** A unit shape (about 1 across, centred on 0,0) scaled to size, turned and placed */
    public static void stamp(GeneralPath out, GeneralPath unit, float x, float y, float size, float angle) {
        AffineTransform t = new AffineTransform();
        t.translate(x, y);
        t.rotate(angle);
        t.scale(size, size);
        out.append(unit.getPathIterator(t), false);
    }

    private static final GeneralPath CIRCLE = new GeneralPath(new Ellipse2D.Float(-0.5f, -0.5f, 1, 1));

    /** A circle 1 across, centred on 0,0 */
    public static GeneralPath circleUnit() {
        return CIRCLE;
    }

    /**
     * A unit shape placed like {@link #stamp}, but size x stretch long along the angle and size
     * wide, with a ragged edge for rough (0..100): each outline point moves in or out from the
     * mark's centre by up to half (three sine wobbles round the mark, phases from the seed).
     */
    public static void mark(GeneralPath out, GeneralPath unit, float x, float y, float size, float stretch, float angle, float rough, long seed) {
        AffineTransform t = new AffineTransform();
        t.translate(x, y);
        t.rotate(angle);
        t.scale(size * stretch, size);
        if (!(rough > 0)) {
            out.append(unit.getPathIterator(t), false);
            return;
        }
        float k = Math.min(100, rough) / 100f * 0.5f;
        double p1 = Math.PI * (1 + hash(seed, 1)), p2 = Math.PI * (1 + hash(seed, 2)), p3 = Math.PI * (1 + hash(seed, 3));
        java.awt.geom.PathIterator it = unit.getPathIterator(t, Math.max(0.05, size * 0.02));
        float[] c = new float[6];
        while (!it.isDone()) {
            int type = it.currentSegment(c);
            if (type == java.awt.geom.PathIterator.SEG_CLOSE) {
                out.closePath();
            } else {
                double dx = c[0] - x, dy = c[1] - y;
                double th = Math.atan2(dy, dx) - angle;
                double f = 1 + k * (0.5 * Math.sin(3 * th + p1) + 0.3 * Math.sin(5 * th + p2) + 0.2 * Math.sin(7 * th + p3));
                float px = (float) (x + dx * f), py = (float) (y + dy * f);
                if (type == java.awt.geom.PathIterator.SEG_MOVETO) {
                    out.moveTo(px, py);
                } else {
                    out.lineTo(px, py);
                }
            }
            it.next();
        }
    }

    /** The colours a layer runs through: the named palette's, or (none, missing, empty) your two */
    public static java.util.List<java.awt.Color> stops(String gradient, java.awt.Color c1, java.awt.Color c2) {
        if (gradient != null && gradient.startsWith("two:")) {
            // the brush's own two colours (broken: yours)
            java.awt.Color[] two = AlcRecipe.twoColours(gradient);
            return two != null ? java.util.Arrays.asList(two) : java.util.Arrays.asList(c1, c2);
        }
        if (gradient != null && gradient.length() > 0) {
            try {
                java.util.List<java.awt.Color> p = AlcPalettes.colours(gradient);
                if (p != null && !p.isEmpty()) {
                    return p;
                }
            } catch (RuntimeException ex) {
                // a name the palettes can't hold (too long, NUL...): your two colours
            }
        }
        return java.util.Arrays.asList(c1, c2);
    }

    /**
     * Gradient start, hold then blend: a place t (0..1) along the stroke moved so the gradient starts at
     * `start` (0..1): before it 0 (the first colour holds), after it 0..1 by the end.
     */
    public static float hold(float t, float start) {
        float st = Float.isNaN(start) ? 0 : Math.max(0, Math.min(0.99f, start));
        if (Float.isNaN(t) || t <= st) {
            return 0;
        }
        return Math.min(1, (t - st) / (1 - st));
    }

    /** Ping pong: the stops there and back again, so many times (0: as they are). Two colours twice: 1 2 1 2 1 */
    public static java.util.List<java.awt.Color> pingPong(java.util.List<java.awt.Color> stops, int times) {
        int n = stops.size();
        if (times < 1 || n < 2) {
            return stops;
        }
        java.util.List<java.awt.Color> l = new java.util.ArrayList<java.awt.Color>();
        for (int i = 0; i <= times * 2 * (n - 1); i++) {
            int k = i % (2 * (n - 1));
            l.add(stops.get(k < n ? k : 2 * (n - 1) - k));
        }
        return l;
    }

    /** what moves a ping pong gradient along: the choices of Slide, sliders and nodes alike */
    public static final String[] SLIDES = {"off", "time", "beat", "bass", "kick"};
    public static final String[] SLIDE_WAYS = {"one way", "back and forth"};
    /** strokes that slide: each from where it began, or all at the same place at the same time */
    public static final String[] SLIDE_SYNCS = {"each its own", "in step"};

    /** The stops of a ping pong of so many times, moved this far along (1: once there and back). Its ends meet, so there is no seam */
    public static java.util.List<java.awt.Color> slid(java.util.List<java.awt.Color> stops, int times, float by, int steps) {
        if (times < 1 || by == 0 || stops.size() < 3) {
            return stops;
        }
        int cells = Math.max(1, steps - 1), n = cells * Math.max(1, (int) Math.ceil(96.0 / cells));   // a stop just where each step looks
        java.util.List<java.awt.Color> l = new java.util.ArrayList<java.awt.Color>(n + 1);
        for (int i = 0; i <= n; i++) {
            float t = i / (float) n - by / times;
            l.add(gradient(stops, t - (float) Math.floor(t)));
        }
        return l;
    }

    /** How far one stroke's gradient has slid */
    public static final class Slide {

        /** how far along it is: a stroke's own, or one that strokes sliding in step share */
        private static final class Travel {

            /** 0..2: there-and-backs, and for back and forth 1..2 is the way home */
            double at;
            /** what is left of the steps the beats asked for */
            double due;
            long beats, last = Long.MIN_VALUE;
            boolean begun;
        }
        /** strokes in step, for each music they hear (a brush's little pictures hear their own) */
        private static final java.util.Map<AlcGraphParts.Music, java.util.Map<String, Travel>> TOGETHER = new java.util.WeakHashMap<AlcGraphParts.Music, java.util.Map<String, Travel>>();
        /** no stroke has moved it for this long, ms: it goes on from where it stopped */
        private static final long PAUSE = 1000;

        /** there-and-backs a second, at most: a place changes from light to dark and back twice, under the three flashes that are safe */
        private static final double FASTEST = 2;
        /** a step on the beat takes this long, seconds */
        private static final double GLIDE = 0.15;
        /** a smaller move than this isn't worth drawing again */
        private static final double SEEN = 1 / 128.0;
        private final int by;
        private final boolean back;
        private Travel to = new Travel();
        /** which strokes it keeps step with (null: none) */
        private final String step;
        private double shown;

        /**
         * sync: one of SLIDE_SYNCS. speed: as it is set; strokes keep step when it, what moves them and the way are
         * the same. wired: something moves the speed, so only this brush's own strokes do ("": nothing does)
         */
        public Slide(String by, String way, String sync, float speed, String wired) {
            this.by = Math.max(0, AlcRecipe.indexOf(SLIDES, by));
            back = SLIDE_WAYS[1].equals(way);
            step = SLIDE_SYNCS[1].equals(sync) ? by + "|" + back + "|" + Math.round(speed * 100) + "|" + wired : null;
        }

        /** does it keep step with other strokes? */
        public boolean inStep() {
            return step != null;
        }

        private Travel shared(AlcGraphParts.Music music) {
            java.util.Map<String, Travel> all = TOGETHER.get(music);
            if (all == null) {
                TOGETHER.put(music, all = new java.util.HashMap<String, Travel>());
            }
            Travel t = all.get(step);
            if (t == null) {
                all.put(step, t = new Travel());
            }
            return t;
        }

        public boolean on() {
            return by > 0;
        }

        /** A frame on. speed: percent of a there-and-back, a second or a beat; at full Bass or Kick four times that a second */
        public void step(AlcGraphParts.Music music, long now, double dtMs, float speed) {
            if (by == 0) {
                return;
            }
            if (step != null) {
                to = shared(music);
                if (dtMs <= 0 && to.last != Long.MIN_VALUE) {
                    return;   // drawn between frames: just where the others are
                }
                // the first of them in a frame moves them all; the others find no time has gone by
                long gone = to.last == Long.MIN_VALUE ? 0 : now - to.last;
                if (gone < 0 || gone > PAUSE) {
                    gone = 0;
                    to.begun = false;
                }
                to.last = now;
                dtMs = gone;
            }
            double s = Float.isNaN(speed) ? 0 : speed / 100.0, dt = Math.max(0, dtMs) / 1000, most = FASTEST * dt, go;
            if (by == 1) {
                go = s * dt;
            } else if (by == 2) {
                long n = music.hits("Beat random");
                if (to.begun && n > to.beats) {
                    to.due = Math.max(-1, Math.min(1, to.due + s));   // a roll of beats doesn't queue up
                }
                to.beats = n;
                double rate = Math.abs(s) / GLIDE * dt;
                go = Math.max(-rate, Math.min(rate, to.due));
            } else {
                float f = music.now(by == 3 ? "Bass" : "Kick");
                go = Float.isNaN(f) ? 0 : s * 4 * Math.max(0, f) * dt;
            }
            to.begun = true;
            go = Math.max(-most, Math.min(most, go));
            to.due -= by == 2 ? go : 0;
            to.at = (to.at + go) % 2;
            to.at = to.at < 0 ? to.at + 2 : to.at;
        }

        /** has it moved since it was last drawn? */
        public boolean moved() {
            double d = Math.abs(to.at - shown);
            return Math.min(d, 2 - d) >= SEEN || d > 0 && by == 2 && Math.abs(to.due) < 1e-6;   // (it rests just where the beat put it)
        }

        /** how far the colours are to be moved now; drawn says they are */
        public float shift(boolean drawn) {
            if (drawn) {
                shown = to.at;
            }
            return (float) (back ? 1 - Math.abs(to.at - 1) : to.at % 1);
        }
    }

    /** A place t (0..1, clamped) on a gradient of evenly spaced stops (one stop: that colour) */
    public static java.awt.Color gradient(java.util.List<java.awt.Color> stops, float t) {
        int n = stops.size();
        if (n == 1) {
            return stops.get(0);
        }
        float f = (Float.isNaN(t) ? 0 : Math.max(0, Math.min(1, t))) * (n - 1);
        int i = Math.min(n - 2, (int) f);
        return mix(stops.get(i), stops.get(i + 1), f - i);
    }

    /** Which of `slots` colour steps a Tint (0..100) falls in: 0 is your first colour, slots-1 your second */
    public static int tintSlot(float tint, int slots) {
        float t = Float.isNaN(tint) ? 0 : Math.max(0, Math.min(100, tint)) / 100f;
        return Math.round(t * (slots - 1));
    }

    /** a to b by t (0..1, clamped), opaque */
    public static java.awt.Color mix(java.awt.Color a, java.awt.Color b, float t) {
        t = Math.max(0, Math.min(1, t));
        return new java.awt.Color(Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
                Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
    }

    /** A pin slider's place (0..100) for a setting's value along its range */
    public static int toPin(AlcRecipe.Range g, float v) {
        if (Float.isNaN(v) || g.max <= g.min) {
            return 0;
        }
        return Math.max(0, Math.min(100, Math.round(100 * (v - g.min) / (g.max - g.min))));
    }

    /** A setting's value for a pin slider's place (0..100) */
    public static float fromPin(AlcRecipe.Range g, int p) {
        int c = Math.max(0, Math.min(100, p));
        return c == 0 ? g.min : c == 100 ? g.max : g.min + (g.max - g.min) * c / 100f;
    }
}
