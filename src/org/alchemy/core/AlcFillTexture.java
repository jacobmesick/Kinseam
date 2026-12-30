/*
 * This file is part of the Alchemy project - http://al.chemy.org
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import javax.imageio.ImageIO;

/**
 * Kinseam Texture Fill: one texture, as a grey 512 x 512 that repeats without seams, plus
 * smaller copies (each half the size, averaged) so it stays clear when drawn small.
 *
 * Fit Repeats: a pattern that repeats (circles, diamonds...) but whose repeat doesn't divide
 * the image evenly is cut to a whole number of repeats and stretched slightly to fit, so the
 * copies line up. Blend Seams: when the edges still don't match, the image is blended with a
 * copy of itself shifted by half, near the edges only, so the joins disappear.
 */
public final class AlcFillTexture {

    public static final int T = 512;
    /** levels[0] is 512 x 512, levels[1] 256 x 256 ... down to 4 x 4 */
    public final int[][] levels;
    public final String note;   // what was done to it, for the tooltip

    private AlcFillTexture(int[][] levels, String note) {
        this.levels = levels;
        this.note = note;
    }

    public static AlcFillTexture read(File file, boolean fit, boolean blend) throws Exception {
        BufferedImage src = ImageIO.read(file);
        if (src == null) {
            return null;
        }
        // grey at (up to) 2048 px, so a crop keeps its detail
        int sw = src.getWidth(), sh = src.getHeight();
        double down = Math.min(1.0, 2048.0 / Math.max(sw, sh));
        int nw = Math.max(1, (int) Math.round(sw * down)), nh = Math.max(1, (int) Math.round(sh * down));
        float[] full = grey(src, nw, nh);
        String note = "";

        float[] g = resample(full, nw, nh, 0, 0, nw, nh, T, T);
        {
            if (fit) {
                // look for the repeat, then cut to a whole number of repeats
                float cropW = nw, cropH = nh;
                float px = period(g, true), py = period(g, false);
                String fitNote = "";
                if (px > 0) {
                    float pFull = px * nw / (float) T;
                    int k = Math.max(1, (int) Math.floor(nw / pFull + 0.001f));
                    cropW = k * pFull;
                    fitNote += " repeats across fitted (" + k + ")";
                }
                if (py > 0) {
                    float pFull = py * nh / (float) T;
                    int k = Math.max(1, (int) Math.floor(nh / pFull + 0.001f));
                    cropH = k * pFull;
                    fitNote += " repeats down fitted (" + k + ")";
                }
                if (fitNote.length() > 0) {
                    float[] fitted = resample(full, nw, nh, 0, 0, cropW, cropH, T, T);
                    g = fitted;
                    note += fitNote;
                }
            }
            if (blend && seamy(g)) {
                g = blendSeams(g);
                note += " seams blended";
            }
        }
        int[] base = new int[T * T];
        for (int i = 0; i < base.length; i++) {
            base[i] = Math.max(0, Math.min(255, Math.round(g[i])));
        }
        return new AlcFillTexture(mips(base), note.trim());
    }

    // ------------------------------------------------------------ for nodes

    /** those Kinseam makes itself */
    static final String[] MADE = {"none", "clouds", "seams"};
    /** by name and date; a texture still being read stands here as a rough copy of itself */
    private static final Map<String, AlcFillTexture> READ = new HashMap<String, AlcFillTexture>();

    /**
     * One of MADE, or a picture as Layer's Texture names it. Looking for its repeats takes a moment, so a new one is read
     * on a thread of its own: until that is done this gives a rough copy, and afterwards another object. A picture that is
     * missing but called after one of MADE is that one. Null: none
     */
    static AlcFillTexture named(final String name) {
        final File f = AlcGrain.file(name);
        final boolean there = f != null && f.isFile();
        String made = made(name);
        final String key = there ? f.getAbsolutePath() + "|" + f.lastModified() : made != null ? made : name;
        synchronized (READ) {
            if (READ.containsKey(key)) {
                return READ.get(key);
            }
            // (a living SVG brings the pictures it needs, as greys: AlcGrain has them)
            float[] g = there || made == null ? AlcGrain.grey(name) : null;
            AlcFillTexture t = g != null ? rough(g) : made == null ? null : "clouds".equals(made) ? clouds() : seams();
            READ.put(key, t);
            if (there && g != null) {
                Thread th = new Thread("Kinseam texture") {

                    @Override
                    public void run() {
                        AlcFillTexture whole = null;
                        try {
                            whole = read(f, true, true);
                        } catch (Exception e) {
                            System.err.println("Kinseam: could not read " + name + " - " + e);
                        }
                        synchronized (READ) {
                            if (whole != null) {
                                READ.put(key, whole);
                            }
                        }
                    }
                };
                th.setDaemon(true);
                th.start();
            }
            return t;
        }
    }

    private static String made(String name) {
        if (name == null || "none".equals(name)) {
            return null;
        }
        for (String m : MADE) {
            if (name.equals(m) || name.equals("fill/" + m + ".png")) {
                return m;
            }
        }
        return null;
    }

    private static AlcFillTexture rough(float[] g) {
        int w = (int) Math.round(Math.sqrt(g.length));
        float[] big = resample(g, w, w, 0, 0, w, w, T, T);
        return of(big, 255);
    }

    private static AlcFillTexture of(float[] g, float by) {
        int[] base = new int[T * T];
        for (int i = 0; i < base.length; i++) {
            base[i] = Math.max(0, Math.min(255, Math.round(g[i] * by)));
        }
        return new AlcFillTexture(mips(base), "");
    }

    /** Soft clouds: layers of noise, each twice as fine and half as strong, that repeat without a seam */
    private static AlcFillTexture clouds() {
        float[] sum = new float[T * T];
        Random random = new Random(7);
        float by = 1;
        for (int n = 4; n <= 128; n *= 2, by *= 0.55f) {
            float[] at = new float[n * n];
            for (int i = 0; i < at.length; i++) {
                at[i] = random.nextFloat();
            }
            for (int y = 0; y < T; y++) {
                float fy = y * n / (float) T;
                int y0 = (int) fy, y1 = (y0 + 1) % n;
                fy = smooth(fy - y0);
                for (int x = 0; x < T; x++) {
                    float fx = x * n / (float) T;
                    int x0 = (int) fx, x1 = (x0 + 1) % n;
                    fx = smooth(fx - x0);
                    float a = at[y0 * n + x0] * (1 - fx) + at[y0 * n + x1] * fx, b = at[y1 * n + x0] * (1 - fx) + at[y1 * n + x1] * fx;
                    sum[y * T + x] += (a * (1 - fy) + b * fy) * by;
                }
            }
        }
        return of(stretched(sum), 255);
    }

    /** Cells of many greys with dark seams between them */
    private static AlcFillTexture seams() {
        int n = 6;
        float[] px = new float[n * n], py = new float[n * n], light = new float[n * n], out = new float[T * T];
        Random random = new Random(11);
        for (int i = 0; i < px.length; i++) {
            px[i] = random.nextFloat();
            py[i] = random.nextFloat();
            light[i] = 0.35f + 0.65f * random.nextFloat();
        }
        for (int y = 0; y < T; y++) {
            for (int x = 0; x < T; x++) {
                float u = x * n / (float) T, v = y * n / (float) T, d1 = 99, d2 = 99, l = 0;
                for (int j = (int) v - 1; j <= (int) v + 1; j++) {
                    for (int i = (int) u - 1; i <= (int) u + 1; i++) {
                        int k = Math.floorMod(j, n) * n + Math.floorMod(i, n);
                        float d = (float) Math.hypot(i + px[k] - u, j + py[k] - v);
                        if (d < d1) {
                            d2 = d1;
                            d1 = d;
                            l = light[k];
                        } else {
                            d2 = Math.min(d2, d);
                        }
                    }
                }
                out[y * T + x] = l * smooth(Math.min(1, (d2 - d1) * 4)) * (1 - 0.35f * Math.min(1, d1));
            }
        }
        return of(stretched(out), 255);
    }

    private static float smooth(float f) {
        return f * f * (3 - 2 * f);
    }

    /** from its darkest to its lightest: 0..1 */
    private static float[] stretched(float[] a) {
        float lo = a[0], hi = a[0];
        for (float v : a) {
            lo = Math.min(lo, v);
            hi = Math.max(hi, v);
        }
        for (int i = 0; i < a.length; i++) {
            a[i] = (a[i] - lo) / Math.max(1e-6f, hi - lo);
        }
        return a;
    }

    // ------------------------------------------------------------ helpers

    private static float[] grey(BufferedImage src, int w, int h) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D gr = img.createGraphics();
        gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        gr.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        gr.drawImage(src, 0, 0, w, h, null);
        gr.dispose();
        int[] px = ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
        float[] out = new float[w * h];
        for (int i = 0; i < out.length; i++) {
            int n = px[i];
            out[i] = ((n >> 16 & 0xFF) * 77 + (n >> 8 & 0xFF) * 150 + (n & 0xFF) * 29) / 256f;
        }
        return out;
    }

    /** The region (x0, y0, cw, ch) of a w x h image, to ow x oh: averaged when shrinking, smooth when growing */
    private static float[] resample(float[] a, int w, int h, float x0, float y0, float cw, float ch, int ow, int oh) {
        float[] out = new float[ow * oh];
        float sx = cw / ow, sy = ch / oh;
        int nx = Math.max(1, (int) Math.ceil(sx)), ny = Math.max(1, (int) Math.ceil(sy));
        for (int y = 0; y < oh; y++) {
            for (int x = 0; x < ow; x++) {
                float sum = 0;
                for (int j = 0; j < ny; j++) {
                    float fy = y0 + (y + (j + 0.5f) / ny) * sy - 0.5f;
                    for (int i = 0; i < nx; i++) {
                        float fx = x0 + (x + (i + 0.5f) / nx) * sx - 0.5f;
                        sum += bilinear(a, w, h, fx, fy);
                    }
                }
                out[y * ow + x] = sum / (nx * ny);
            }
        }
        return out;
    }

    private static float bilinear(float[] a, int w, int h, float x, float y) {
        int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y);
        float fx = x - x0, fy = y - y0;
        int xa = Math.max(0, Math.min(w - 1, x0)), xb = Math.max(0, Math.min(w - 1, x0 + 1));
        int ya = Math.max(0, Math.min(h - 1, y0)), yb = Math.max(0, Math.min(h - 1, y0 + 1));
        float top = a[ya * w + xa] * (1 - fx) + a[ya * w + xb] * fx;
        float bot = a[yb * w + xa] * (1 - fx) + a[yb * w + xb] * fx;
        return top * (1 - fy) + bot * fy;
    }

    /**
     * The repeat length (in pixels of a 512 image) across (x) or down, or 0 when it doesn't
     * clearly repeat. Correlation of the image with itself moved along by each distance:
     * the first distance where it matches almost as well as the best match is the repeat.
     */
    private static float period(float[] a, boolean across) {
        int n = T, minLag = 8, maxLag = 480;
        double[] r = new double[maxLag + 2];
        double best = 0;
        for (int lag = minLag; lag <= maxLag + 1; lag++) {
            double sab = 0, saa = 0, sbb = 0, sa = 0, sb = 0;
            int cnt = 0;
            for (int line = 2; line < n; line += 4) {
                for (int i = 0; i + lag < n; i += 2) {
                    float va = across ? a[line * n + i] : a[i * n + line];
                    float vb = across ? a[line * n + i + lag] : a[(i + lag) * n + line];
                    sa += va;
                    sb += vb;
                    sab += va * vb;
                    saa += va * va;
                    sbb += vb * vb;
                    cnt++;
                }
            }
            if (cnt < 50) {
                continue;
            }
            double ma = sa / cnt, mb = sb / cnt;
            double cov = sab / cnt - ma * mb, va = saa / cnt - ma * ma, vb = sbb / cnt - mb * mb;
            r[lag] = va > 1e-3 && vb > 1e-3 ? cov / Math.sqrt(va * vb) : 0;
            if (lag <= maxLag && r[lag] > best && lag > minLag) {
                // only peaks count (not the slope down from lag 0)
                best = Math.max(best, r[lag]);
            }
        }
        // the best peak, then the first peak nearly as good (the true repeat, not a multiple)
        double peakBest = 0;
        for (int lag = minLag + 1; lag < maxLag; lag++) {
            if (r[lag] > r[lag - 1] && r[lag] >= r[lag + 1]) {
                peakBest = Math.max(peakBest, r[lag]);
            }
        }
        if (peakBest < 0.6) {
            return 0;   // not a repeating pattern
        }
        for (int lag = minLag + 1; lag < maxLag; lag++) {
            if (r[lag] > r[lag - 1] && r[lag] >= r[lag + 1] && r[lag] >= peakBest * 0.9) {
                // a little finer than a whole pixel
                double a0 = r[lag - 1], a1 = r[lag], a2 = r[lag + 1];
                double den = a0 - 2 * a1 + a2;
                double off = Math.abs(den) > 1e-9 ? 0.5 * (a0 - a2) / den : 0;
                float p = (float) (lag + Math.max(-0.5, Math.min(0.5, off)));
                // already lines up across the join (as well as it does inside): nothing to do
                if (wrapMatch(a, lag, across) >= r[lag] - 0.15) {
                    return 0;
                }
                return p;
            }
        }
        return 0;
    }

    /** How well the pattern one repeat (lag) further on matches, for the pairs that cross the join */
    private static double wrapMatch(float[] a, int lag, boolean across) {
        int n = T;
        double sab = 0, saa = 0, sbb = 0, sa = 0, sb = 0;
        int cnt = 0;
        for (int line = 1; line < n; line += 2) {
            for (int i = n - lag; i < n; i++) {
                int j = i + lag - n;
                float va = across ? a[line * n + i] : a[i * n + line];
                float vb = across ? a[line * n + j] : a[j * n + line];
                sa += va;
                sb += vb;
                sab += va * vb;
                saa += va * va;
                sbb += vb * vb;
                cnt++;
            }
        }
        double ma = sa / cnt, mb = sb / cnt;
        double cov = sab / cnt - ma * mb, va = saa / cnt - ma * ma, vb = sbb / cnt - mb * mb;
        return va > 1e-3 && vb > 1e-3 ? cov / Math.sqrt(va * vb) : 1;
    }

    /**
     * Does the join stand out? The step across the wrap (last column to first) is compared with
     * the biggest step between any two neighbouring columns inside - a grid line at the edge is
     * a normal step, a real seam is bigger than anything inside. Same for rows.
     */
    static boolean seamy(float[] a) {
        return seamy(a, true) || seamy(a, false);
    }

    /** How much the joins stand out (lower is better) */
    private static double seamScore(float[] a) {
        return excess(a, true) + excess(a, false);
    }

    private static double excess(float[] a, boolean across) {
        double[] r = steps(a, across);
        return Math.max(0, r[1] - r[0]);
    }

    /** {biggest step inside, step across the wrap} */
    private static double[] steps(float[] a, boolean across) {
        double max = 0, wrap = 0;
        for (int c = 0; c < T; c++) {
            int c2 = (c + 1) % T;
            double sum = 0;
            for (int k = 0; k < T; k++) {
                float v1 = across ? a[k * T + c] : a[c * T + k];
                float v2 = across ? a[k * T + c2] : a[c2 * T + k];
                sum += Math.abs(v1 - v2);
            }
            sum /= T;
            if (c == T - 1) {
                wrap = sum;
            } else {
                max = Math.max(max, sum);
            }
        }
        return new double[]{max, wrap};
    }

    private static boolean seamy(float[] a, boolean across) {
        double[] r = steps(a, across);
        return r[1] > r[0] * 1.25 + 3;
    }

    /** Across, then down: near the edges, use the copy shifted by half (whose join is in the middle) */
    private static float[] blendSeams(float[] a) {
        float[] b = new float[T * T];
        float[] w = new float[T];
        for (int i = 0; i < T; i++) {
            float d = Math.abs(i + 0.5f - T / 2f) / (T / 2f);     // 0 middle, 1 edge
            float t = Math.max(0, Math.min(1, (d - 0.72f) / 0.28f));
            w[i] = t * t * (3 - 2 * t);
        }
        for (int y = 0; y < T; y++) {
            for (int x = 0; x < T; x++) {
                float s = a[y * T + ((x + T / 2) % T)];
                b[y * T + x] = a[y * T + x] * (1 - w[x]) + s * w[x];
            }
        }
        float[] c = new float[T * T];
        for (int y = 0; y < T; y++) {
            for (int x = 0; x < T; x++) {
                float s = b[((y + T / 2) % T) * T + x];
                c[y * T + x] = b[y * T + x] * (1 - w[y]) + s * w[y];
            }
        }
        return c;
    }

    /** Each level half the size of the one before, each pixel the average of four (wrapping) */
    private static int[][] mips(int[] base) {
        int count = 0;
        for (int s = T; s >= 4; s >>= 1) {
            count++;
        }
        int[][] lv = new int[count][];
        lv[0] = base;
        int s = T;
        for (int l = 1; l < count; l++) {
            int ns = s / 2;
            int[] prev = lv[l - 1], next = new int[ns * ns];
            for (int y = 0; y < ns; y++) {
                for (int x = 0; x < ns; x++) {
                    int i = (y * 2) * s + x * 2;
                    next[y * ns + x] = (prev[i] + prev[i + 1] + prev[i + s] + prev[i + s + 1] + 2) >> 2;
                }
            }
            lv[l] = next;
            s = ns;
        }
        return lv;
    }
}
