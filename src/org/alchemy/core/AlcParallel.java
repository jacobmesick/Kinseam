/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;

/**
 * Kinseam: multi-core stroke rendering.
 *
 * Java2D draws on the CPU, one thread at a time. Here the frame is cut into
 * horizontal strips and each strip is drawn on its own core (every strip draws
 * only the strokes that cross it). The result is identical to drawing in one go.
 *
 * The number of cores is a user setting (Layers window, saved in preferences),
 * so a show machine can keep cores free for Resolume, OBS or Blender.
 */
public final class AlcParallel implements AlcConstants {

    private static final java.util.prefs.Preferences PREFS =
            java.util.prefs.Preferences.userRoot().node("org/alchemy/perf");
    /** Strips thinner than this are not worth a thread */
    private static final int MIN_STRIP = 48;
    private static int cores = clamp(PREFS.getInt("cores", defaultCores()));
    private static ExecutorService pool;
    private static int poolSize = 0;
    private static boolean failed = false;

    /** A cached picture of some strokes, drawn at x, y */
    public static final class Sprite {

        final BufferedImage image;
        final int x, y;

        Sprite(BufferedImage image, int x, int y) {
            this.image = image;
            this.x = x;
            this.y = y;
        }
    }

    private AlcParallel() {
    }

    /** Cores in this computer */
    public static int maxCores() {
        return Math.max(1, Runtime.getRuntime().availableProcessors());
    }

    /** Default: half the cores (at most 8), leaving the rest for Resolume and friends */
    public static int defaultCores() {
        return Math.max(1, Math.min(8, maxCores() / 2));
    }

    private static int clamp(int n) {
        return Math.max(1, Math.min(maxCores(), n));
    }

    public static int getCores() {
        return cores;
    }

    public static void setCores(int n) {
        cores = clamp(n);
        PREFS.putInt("cores", cores);
    }

    /**
     * Kinseam: run job(0..count-1) on the drawing threads (as many as the cores setting) and
     * wait for all of them. For brushes with many independent pieces to work out each frame.
     * Jobs must not touch the canvas or Swing; small counts run on the calling thread.
     */
    public static void forEach(final int count, final java.util.function.IntConsumer job) {
        int threads = Math.min(getCores(), count);
        // already on a drawing thread (work inside work): do it here rather than wait on the pool
        if (threads <= 1 || Thread.currentThread().getName().startsWith("Alchemy render")) {
            for (int i = 0; i < count; i++) {
                job.accept(i);
            }
            return;
        }
        final java.util.concurrent.atomic.AtomicInteger next = new java.util.concurrent.atomic.AtomicInteger();
        java.util.List<java.util.concurrent.Future<?>> jobs = new java.util.ArrayList<java.util.concurrent.Future<?>>();
        ExecutorService pool = workers();
        for (int t = 1; t < threads; t++) {
            jobs.add(pool.submit(new Runnable() {

                public void run() {
                    int i;
                    while ((i = next.getAndIncrement()) < count) {
                        job.accept(i);
                    }
                }
            }));
        }
        // the calling thread works too
        int i;
        while ((i = next.getAndIncrement()) < count) {
            job.accept(i);
        }
        for (java.util.concurrent.Future<?> f : jobs) {
            try {
                f.get();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }
    }

    /** Kinseam: the drawing threads (as many as the cores setting), for other work split by core */
    static ExecutorService workers() {
        return pool(getCores());
    }

    private static synchronized ExecutorService pool(int threads) {
        if (pool == null || poolSize != threads) {
            if (pool != null) {
                pool.shutdown();
            }
            poolSize = threads;
            pool = Executors.newFixedThreadPool(threads, new ThreadFactory() {

                int n = 0;

                public Thread newThread(Runnable r) {
                    Thread t = new Thread(r, "Alchemy render " + (++n));
                    t.setDaemon(true);
                    // just below the UI thread, above background work
                    t.setPriority(Math.max(Thread.MIN_PRIORITY, Thread.NORM_PRIORITY + 1));
                    return t;
                }
            });
        }
        return pool;
    }

    /**
     * Draw strokes (AlcShape) and cached pictures (Sprite) into an image, in order.
     * @param img   target image
     * @param items AlcShape or Sprite objects, bottom first
     * @param aa    anti-aliasing (Alchemy's Smoothing setting)
     * @param dx    offset added to every item (to draw into a cropped image)
     * @param dy    offset added to every item
     */
    static void paint(final BufferedImage img, final List<?> items, final boolean aa, final int dx, final int dy) {
        paint(img, items, aa, dx, dy, 1f);
    }

    /**
     * Kinseam: the same at a reduced resolution - a stroke at canvas point (x, y) lands on
     * image pixel (x * scale + dx, y * scale + dy). Sprites are already in image pixels.
     */
    static void paint(final BufferedImage img, final List<?> items, final boolean aa, final int dx, final int dy, final float scale) {
        final int n = items.size();
        if (n == 0) {
            return;
        }
        final int w = img.getWidth(), h = img.getHeight();
        int strips = Math.min(cores, Math.max(1, h / MIN_STRIP));
        if (n < 2) {
            strips = 1;
        }
        if (strips <= 1 || failed) {
            paintStrip(img, items, null, null, aa, dx, dy, 0, h, w, scale);
            return;
        }
        // vertical extent of every item, in image coordinates (computed once, shared by the strips)
        final float[] top = new float[n], bottom = new float[n];
        final float[] wide = new float[n];
        for (int i = 0; i < n; i++) {
            Object o = items.get(i);
            if (o instanceof AlcShape) {
                AlcShape s = (AlcShape) o;
                Rectangle2D b = s.drawBounds();   // mirrored copies included
                top[i] = (float) b.getMinY() * scale + dy;
                bottom[i] = (float) b.getMaxY() * scale + dy;
                wide[i] = (float) Math.min(w, b.getWidth() * scale);
            } else {
                Sprite sp = (Sprite) o;
                top[i] = sp.y + dy;
                bottom[i] = sp.y + dy + sp.image.getHeight();
                wide[i] = Math.min(w, sp.image.getWidth());
            }
        }
        // Kinseam: how many threads this frame - the tuner learns what is fastest on this machine
        // (only whole frames teach it; small crops would mislead it)
        final boolean tune = (long) w * h >= 500000;
        strips = tune ? TUNER.pick(strips) : strips;
        if (strips <= 1) {
            long t0 = System.nanoTime();
            paintStrip(img, items, top, bottom, aa, dx, dy, 0, h, w, scale);
            if (tune) {
                TUNER.report(1, System.nanoTime() - t0);
            }
            return;
        }
        // Kinseam: cut the frame where the work is, not into equal heights - strokes bunched in the
        // middle of the canvas would otherwise leave the top and bottom threads with nothing to do
        final int[] cut = balance(top, bottom, wide, n, h, strips);
        strips = cut.length - 1;
        long t0 = System.nanoTime();
        List<Future<?>> jobs = new ArrayList<Future<?>>(strips);
        ExecutorService ex = workers();   // the one pool forEach has too: asking for another size would start new threads every frame
        for (int k = 1; k < strips; k++) {
            final int y0 = cut[k], y1 = cut[k + 1];
            jobs.add(ex.submit(new Runnable() {

                public void run() {
                    paintStrip(img, items, top, bottom, aa, dx, dy, y0, y1, w, scale);
                }
            }));
        }
        try {
            // the calling (UI) thread draws the first strip itself
            paintStrip(img, items, top, bottom, aa, dx, dy, cut[0], cut[1], w, scale);
            for (Future<?> f : jobs) {
                f.get();
            }
            if (tune) {
                TUNER.report(strips, System.nanoTime() - t0);
            }
        } catch (Exception e) {
            // never lose a frame over threading: report once and draw on one core from now on
            failed = true;
            System.err.println("Alchemy: multi-core drawing turned off - " + e);
            for (Future<?> f : jobs) {
                try {
                    f.get();
                } catch (Exception ignore) {
                }
            }
            paintStrip(img, items, null, null, aa, dx, dy, 0, h, w, scale);
        }
    }

    /** Rows are grouped in bands this tall when estimating where the work is */
    private static final int BIN = 4;
    /** No strip thinner than this (a thread per few rows costs more than it saves) */
    private static final int MIN_CUT = 16;

    /**
     * Strip edges (strips + 1 values from 0 to h) that give every strip about the same
     * amount of drawing. Each item counts as its width on every row it covers (roughly
     * the pixels to fill) plus a fixed share per strip it touches (walking its outline).
     */
    static int[] balance(float[] top, float[] bottom, float[] wide, int n, int h, int strips) {
        int bins = (h + BIN - 1) / BIN;
        double[] d = new double[bins + 1];
        for (int i = 0; i < n; i++) {
            int a = Math.max(0, Math.min(bins - 1, (int) Math.floor(top[i] / BIN)));
            int b = Math.max(0, Math.min(bins - 1, (int) Math.floor(bottom[i] / BIN)));
            if (bottom[i] < 0 || top[i] > h) {
                continue;
            }
            // pixels per band, plus a little so that thin, wide-spread items still count
            double perBin = Math.max(1, wide[i]) * BIN + 64;
            d[a] += perBin;
            d[b + 1] -= perBin;
        }
        double[] cum = new double[bins + 1];
        double run = 0, total = 0;
        for (int k = 0; k < bins; k++) {
            run += d[k];
            total += Math.max(0, run);
            cum[k + 1] = total;
        }
        int[] cut = new int[strips + 1];
        cut[0] = 0;
        int out = 1, bin = 0;
        if (total <= 0) {
            for (int k = 1; k <= strips; k++) {
                cut[k] = h * k / strips;
            }
            return cut;
        }
        for (int k = 1; k < strips; k++) {
            double target = total * k / strips;
            while (bin < bins && cum[bin + 1] < target) {
                bin++;
            }
            int y = Math.min(h, (bin + 1) * BIN);
            if (y - cut[out - 1] < MIN_CUT || h - y < MIN_CUT) {
                continue;   // too thin: merge into the next strip
            }
            cut[out++] = y;
        }
        cut[out++] = h;
        return out == cut.length ? cut : java.util.Arrays.copyOf(cut, out);
    }

    // ------------------------------------------------ Kinseam: thread count tuner

    /**
     * Learns how many threads draw a frame fastest on this machine. More threads is not
     * always faster: every thread walks each stroke that crosses its strip, and starting
     * threads costs time. It keeps using the best count it has found and now and then
     * tries one more or one fewer, so it follows the drawing as it gets busier or calmer.
     * The Cores setting (Layers window) is the most it will ever use.
     */
    static final class Tuner {

        private static final int TRY_EVERY = 40;   // frames between trials
        private static final int TRIAL = 6;        // frames per trial
        private int best = -1;
        private double bestMs = 0;                 // smoothed time at the best count
        private int trial = -1, trialFrames = 0;
        private double trialSum = 0;
        private int sinceTrial = 0, dir = -1;
        private volatile boolean enabled = !Boolean.getBoolean("kinseam.noThreadTuning");

        synchronized int pick(int max) {
            if (!enabled) {
                return max;
            }
            if (best < 1 || best > max) {
                best = max;
                bestMs = 0;
                trial = -1;
            }
            if (trial > 0) {
                return trial;
            }
            if (++sinceTrial >= TRY_EVERY && bestMs > 2.0) {   // tiny frames are not worth tuning
                sinceTrial = 0;
                int next = best + dir * Math.max(1, best / 4);
                dir = -dir;
                if (next >= 1 && next <= max && next != best) {
                    trial = next;
                    trialFrames = 0;
                    trialSum = 0;
                    return trial;
                }
            }
            return best;
        }

        synchronized void report(int used, long nanos) {
            double ms = nanos / 1e6;
            if (trial > 0 && used == trial) {
                trialSum += ms;
                if (++trialFrames >= TRIAL) {
                    double avg = trialSum / trialFrames;
                    if (avg < bestMs * 0.92) {
                        best = trial;
                        bestMs = avg;
                        dir = -dir;   // it helped: keep heading the same way next time
                    }
                    trial = -1;
                }
            } else if (used == best) {
                bestMs = bestMs == 0 ? ms : bestMs * 0.85 + ms * 0.15;
            }
        }

        synchronized int getBest() {
            return best;
        }

        void setEnabled(boolean on) {
            enabled = on;
        }
    }
    static final Tuner TUNER = new Tuner();

    /** Threads the tuner currently uses for a full frame (for the Layers window) */
    public static int getTunedThreads() {
        return Math.max(1, TUNER.getBest());
    }

    private static void paintStrip(BufferedImage img, List<?> items, float[] top, float[] bottom,
            boolean aa, int dx, int dy, int y0, int y1, int w, float scale) {
        Graphics2D g = img.createGraphics();
        try {
            g.clipRect(0, y0, w, y1 - y0);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    aa ? RenderingHints.VALUE_ANTIALIAS_ON : RenderingHints.VALUE_ANTIALIAS_OFF);
            g.translate(dx, dy);
            java.awt.geom.AffineTransform pixels = g.getTransform(), canvas = null;
            if (scale != 1f) {
                canvas = new java.awt.geom.AffineTransform(pixels);
                canvas.scale(scale, scale);
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            }
            boolean inCanvas = false;
            for (int i = 0, n = items.size(); i < n; i++) {
                if (top != null && (bottom[i] < y0 || top[i] > y1)) {
                    continue;
                }
                Object o = items.get(i);
                if (o instanceof AlcShape) {
                    if (canvas != null && !inCanvas) {
                        g.setTransform(canvas);
                        inCanvas = true;
                    }
                    drawShape(g, (AlcShape) o);
                } else {
                    if (inCanvas) {
                        g.setTransform(pixels);
                        inCanvas = false;
                    }
                    Sprite sp = (Sprite) o;
                    g.drawImage(sp.image, sp.x, sp.y, null);
                }
            }
        } finally {
            g.dispose();
        }
    }

    /** One stroke, exactly as the canvas draws it */
    static void drawShape(Graphics2D g, AlcShape s) {
        // Kinseam blend modes: a stroke that is not Normal mixes with what is under it
        // (only into pictures in memory: screen surfaces can't run a custom composite - the
        // canvas composes blended live strokes off screen first, this is just a safety net)
        if (s.blend != BLEND_NORMAL && onImage(g)) {
            java.awt.Composite saved = g.getComposite();
            g.setComposite(AlcBlend.composite(s.blend));
            try {
                drawPlain(g, s);
            } finally {
                g.setComposite(saved);
            }
            return;
        }
        // Kinseam fast dots: stamp pre-drawn dots instead of filling thousands of tiny outlines
        if (s.dots != null && s.style != STYLE_STROKE && AlcDotSprites.draw(g, s)) {
            return;
        }
        drawPlain(g, s);
    }

    static boolean onImage(Graphics2D g) {
        java.awt.GraphicsConfiguration gc = g.getDeviceConfiguration();
        return gc == null || gc.getDevice().getType() == java.awt.GraphicsDevice.TYPE_IMAGE_BUFFER;
    }

    /** The path (and its mirrored copies) with the Graphics' current composite */
    private static void drawPlain(Graphics2D g, AlcShape s) {
        g.setPaint(s.getPaint());
        java.awt.geom.GeneralPath path = s.drawPath();   // Kinseam Motion: where any carry puts it
        if (s.style == STYLE_STROKE) {
            g.setStroke(new BasicStroke(s.drawWidth(), BasicStroke.CAP_ROUND, BasicStroke.JOIN_BEVEL));
            g.draw(path);
        } else {
            g.fill(path);
        }
        // Kinseam Live Mirror: the same stroke again through each mirror transform
        java.awt.geom.AffineTransform[] m = s.mirror;
        if (m != null) {
            java.awt.geom.AffineTransform saved = g.getTransform();
            for (java.awt.geom.AffineTransform t : m) {
                g.transform(t);
                if (s.style == STYLE_STROKE) {
                    g.draw(path);
                } else {
                    g.fill(path);
                }
                g.setTransform(saved);
            }
        }
    }
}
