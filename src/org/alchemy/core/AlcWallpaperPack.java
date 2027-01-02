/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.Deflater;
import java.util.zip.GZIPOutputStream;

/**
 * Kinseam wallpaper: the two runs of AlcWallpaperBake become one folder for Wallpaper Engine. Every outline is kept as it
 * is in silence, with up to three movements of its own and how much of each it shows for what is heard: learned from how
 * the real brush danced to a song. What crawls or walks is kept as it went. Only outlines and colours go in: no brush, setting, pen point,
 * seed or sound.
 * Arguments: raw-base out-folder title-file zoom glow [signature.png]
 */
public final class AlcWallpaperPack {

    static final int KEYS = 2;                          // silence, the song
    static final int MODES = 3, REST = 45, STEP = 2;    // silence is kept 5 times a second, for 9 s
    private static final double LOOP_FROM = AlcWallpaperSong.FULL * 4 * AlcWallpaperSong.BEAT, LOOP = AlcWallpaperSong.BARS * 4 * AlcWallpaperSong.BEAT;
    static final int Q = 16;                            // sixteenths of a pixel
    private static final String HOME = "/org/alchemy/data/wallpaper/";

    /** one shape in one frame */
    static final class Look {
        String ops;
        int blend, fill, order;
        float[] mirror, extra, xy;
    }

    static final class Run {
        int w, h, background, fps;
        List<Map<String, Look>> frames = new ArrayList<Map<String, Look>>();
    }

    private static final class Shape {
        double order;
        final StringBuilder json = new StringBuilder();
    }

    private final Run[] runs = new Run[KEYS];
    private final ByteArrayOutputStream numbers = new ByteArrayOutputStream(1 << 20);
    private int off;
    private final Map<String, double[]> stands = new HashMap<String, double[]>();   // a puppet's parts in the first frame, for the picture
    String summary;

    private AlcWallpaperPack() {
    }

    public static void main(String[] a) throws Exception {
        try {
            AlcWallpaperPack p = new AlcWallpaperPack();
            p.make(a[0], new File(a[1]), new String(Files.readAllBytes(new File(a[2]).toPath()), StandardCharsets.UTF_8).trim(), Double.parseDouble(a[3]), Double.parseDouble(a[4]), a.length > 5 ? new File(a[5]) : null);
            System.out.println(p.summary);
            System.out.println("done");
        } catch (Throwable t) {
            t.printStackTrace();
            System.exit(1);
        }
    }

    // ------------------------------------------------------------------ reading

    static Run load(File f) throws IOException {
        DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(f), 1 << 16));
        try {
            Run r = new Run();
            r.w = in.readInt();
            r.h = in.readInt();
            r.background = in.readInt() & 0xffffff;
            r.fps = in.readInt();
            int n = in.readInt();
            in.readInt();
            Map<String, String> same = new HashMap<String, String>();
            for (int i = 0; i < n; i++) {
                Map<String, Look> d = new LinkedHashMap<String, Look>();
                for (int k = in.readInt(); k > 0; k--) {
                    String name = text(in, same);
                    Look l = new Look();
                    l.ops = text(in, same);
                    l.blend = in.readInt();
                    l.fill = in.readInt();
                    l.order = in.readInt();
                    l.mirror = floats(in);
                    l.extra = floats(in);
                    l.xy = floats(in);
                    d.put(name, l);
                }
                r.frames.add(d);
            }
            return r;
        } finally {
            in.close();
        }
    }

    private static String text(DataInputStream in, Map<String, String> same) throws IOException {
        byte[] b = new byte[in.readInt()];
        in.readFully(b);
        String s = new String(b, StandardCharsets.UTF_8), was = same.get(s);
        if (was == null) {
            same.put(s, s);
            return s;
        }
        return was;
    }

    private static float[] floats(DataInputStream in) throws IOException {
        byte[] b = new byte[in.readInt() * 4];
        in.readFully(b);
        float[] f = new float[b.length / 4];
        java.nio.ByteBuffer.wrap(b).asFloatBuffer().get(f);
        return f;
    }

    // ------------------------------------------------------------------ learning

    /** how far things are from where they would be in silence, and what of it the sound explains */
    private static final class Learned {
        double size, fit;           // px; 0..1, on moments it did not learn from
        int modes;
        double[][] how, what;       // how: [mode][feeling]; what: [mode][number]
        int still;                  // moments it could learn from
    }

    private static final double TELLS = .05, FLOWS = .5;  // how well the music must tell where a shape stands: one that rests in silence, one that flows
    private static final double MORE = 1.3;
    private double[][] felt;        // what a wallpaper hears in the song, by moment

    private void hear() throws IOException {
        List<double[]> rows = new ArrayList<double[]>();
        for (String l : own("heard.json").split("\n")) {
            String[] v = l.replaceAll("[\\[\\]\\s]", "").split(",");
            if (v.length < 5) {
                continue;
            }
            double[] d = new double[v.length];
            for (int i = 0; i < d.length; i++) {
                d[i] = Double.parseDouble(v[i]);
            }
            rows.add(d);
        }
        felt = rows.toArray(new double[0][]);
    }

    /** A = L L' */
    private static double[][] cholesky(double[][] a) {
        int n = a.length;
        double[][] l = new double[n][n];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j <= i; j++) {
                double s = a[i][j];
                for (int k = 0; k < j; k++) {
                    s -= l[i][k] * l[j][k];
                }
                l[i][j] = i == j ? Math.sqrt(Math.max(1e-12, s)) : s / l[j][j];
            }
        }
        return l;
    }

    /** the largest eigenvectors of a symmetric matrix, largest first (Jacobi) */
    private static double[][] eigen(double[][] m, int want, double[] sizes) {
        int n = m.length;
        double[][] a = new double[n][], v = new double[n][n];
        for (int i = 0; i < n; i++) {
            a[i] = m[i].clone();
            v[i][i] = 1;
        }
        for (int sweep = 0; sweep < 30; sweep++) {
            double off = 0, all = 0;
            for (int p = 0; p < n; p++) {
                all += a[p][p] * a[p][p];
                for (int q = p + 1; q < n; q++) {
                    off += a[p][q] * a[p][q];
                }
            }
            if (off <= 1e-20 * all) {
                break;
            }
            for (int p = 0; p < n; p++) {
                for (int q = p + 1; q < n; q++) {
                    if (a[p][q] == 0) {
                        continue;
                    }
                    double th = (a[q][q] - a[p][p]) / (2 * a[p][q]), t = (th < 0 ? -1 : 1) / (Math.abs(th) + Math.sqrt(th * th + 1)), c = 1 / Math.sqrt(t * t + 1), s = t * c;
                    for (int k = 0; k < n; k++) {
                        double x = a[k][p], y = a[k][q];
                        a[k][p] = c * x - s * y;
                        a[k][q] = s * x + c * y;
                    }
                    for (int k = 0; k < n; k++) {
                        double x = a[p][k], y = a[q][k];
                        a[p][k] = c * x - s * y;
                        a[q][k] = s * x + c * y;
                    }
                    for (int k = 0; k < n; k++) {
                        double x = v[k][p], y = v[k][q];
                        v[k][p] = c * x - s * y;
                        v[k][q] = s * x + c * y;
                    }
                }
            }
        }
        double[][] out = new double[want][n];
        boolean[] used = new boolean[n];
        for (int w = 0; w < want; w++) {
            int best = -1;
            for (int i = 0; i < n; i++) {
                if (!used[i] && (best < 0 || a[i][i] > a[best][best])) {
                    best = i;
                }
            }
            used[best] = true;
            sizes[w] = a[best][best];
            for (int i = 0; i < n; i++) {
                out[w][i] = v[i][best];
            }
        }
        return out;
    }

    /** least squares from the feelings of these moments to these numbers, and moments of silence that leave all as it is */
    private double[][] solve(float[][] d, int[] at, int from, int to, double[][][] keep) {
        int f = felt[0].length, n = d[at[0]].length;
        double[][] a = new double[f][f], b = new double[f][n];
        for (int k = from; k < to; k++) {
            double[] x = felt[at[k]];
            float[] y = d[at[k]];
            for (int i = 0; i < f; i++) {
                if (x[i] == 0) {
                    continue;
                }
                for (int j = 0; j < f; j++) {
                    a[i][j] += x[i] * x[j];
                }
                double v = x[i];
                double[] r = b[i];
                for (int c = 0; c < n; c++) {
                    r[c] += v * y[c];
                }
            }
        }
        a[f - 1][f - 1] += .3 * (to - from);   // the last feeling is always 1: alone, it is silence
        for (int i = 0; i < f; i++) {
            a[i][i] += 1;
        }
        double[][] l = cholesky(a);
        for (int c = 0; c < n; c++) {
            for (int i = 0; i < f; i++) {
                double s = b[i][c];
                for (int k = 0; k < i; k++) {
                    s -= l[i][k] * b[k][c];
                }
                b[i][c] = s / l[i][i];
            }
        }
        if (keep != null) {   // half way: what is left is the same size as the movement itself, so its main directions are the main movements
            keep[0] = l;
            return b;
        }
        back(l, b);
        return b;
    }

    private static void back(double[][] l, double[][] b) {
        int f = l.length;
        for (int c = 0; c < b[0].length; c++) {
            for (int i = f - 1; i >= 0; i--) {
                double s = b[i][c];
                for (int k = i + 1; k < f; k++) {
                    s -= l[k][i] * b[k][c];
                }
                b[i][c] = s / l[i][i];
            }
        }
    }

    /** d: by moment, how the numbers differ from silence (null: no telling then) */
    private Learned learn(float[][] d, int points) {
        Learned r = new Learned();
        int[] at = new int[Math.min(d.length, felt.length)];
        int n = 0;
        double sum = 0;
        for (int i = 0; i < at.length; i++) {
            if (d[i] != null) {
                at[n++] = i;
                double s = 0;
                for (int c = 0; c < 2 * points; c++) {
                    s += d[i][c] * d[i][c];
                }
                sum += Math.sqrt(s / Math.max(1, points));
            }
        }
        r.still = n;
        r.size = n == 0 ? 0 : sum / n;
        if (n < 120) {
            return r;
        }
        // does it hold for music it didn't learn from? The last quarter tells
        int cut = n * 3 / 4, f = felt[0].length, wide = d[at[0]].length;
        double[][] w = solve(d, at, 0, cut, null);
        double left = 0, all = 0;
        for (int k = cut; k < n; k++) {
            float[] y = d[at[k]];
            for (int c = 0; c < wide; c++) {
                double v = 0;
                for (int i = 0; i < f; i++) {
                    v += w[i][c] * felt[at[k]][i];
                }
                left += (y[c] - v) * (y[c] - v);
                all += y[c] * y[c];
            }
        }
        r.fit = all < 1e-6 ? 0 : 1 - left / all;
        double[][][] l = new double[1][][];
        double[][] b = solve(d, at, 0, n, l), g = new double[f][f];
        for (int i = 0; i < f; i++) {
            for (int j = 0; j <= i; j++) {
                double s = 0;
                for (int c = 0; c < wide; c++) {
                    s += b[i][c] * b[j][c];
                }
                g[i][j] = g[j][i] = s;
            }
        }
        double[] sizes = new double[MODES];
        double[][] u = eigen(g, MODES, sizes);
        double whole = 0, got = 0;
        for (int i = 0; i < f; i++) {
            whole += g[i][i];
        }
        while (r.modes < MODES && got < .93 * whole && sizes[r.modes] > 1e-9) {
            got += sizes[r.modes++];
        }
        // what isn't explained is missing from the movement: make up for it, so that it is as large as Kinseam's
        double real = 0;
        for (int k = 0; k < n; k++) {
            for (float v : d[at[k]]) {
                real += v * v;
            }
        }
        double more = Math.min(MORE, Math.sqrt(real / Math.max(1e-9, got)));
        r.how = new double[r.modes][];
        r.what = new double[r.modes][wide];
        for (int m = 0; m < r.modes; m++) {
            double[][] h = new double[f][1];
            for (int i = 0; i < f; i++) {
                h[i][0] = u[m][i];
                for (int c = 0; c < wide; c++) {
                    r.what[m][c] += u[m][i] * b[i][c] * more;
                }
            }
            back(l[0], h);
            r.how[m] = new double[f];
            for (int i = 0; i < f; i++) {
                r.how[m][i] = h[i][0];
            }
        }
        return r;
    }

    private static double[] middle(float[] a, int s, int e) {
        double x = 0, y = 0;
        for (int i = s; i < e; i++) {
            x += a[2 * i];
            y += a[2 * i + 1];
        }
        return new double[]{x / (e - s), y / (e - s)};
    }

    private static double median(List<Double> v) {
        if (v.isEmpty()) {
            return 0;
        }
        java.util.Collections.sort(v);
        int n = v.size();
        return n % 2 == 1 ? v.get(n / 2) : (v.get(n / 2 - 1) + v.get(n / 2)) / 2;
    }

    /** a puppet's parts: in silence and in the song's full bars, how each turns about its own joint and where the joint is, 30 times a second */
    private Map<String, String> joints(String base) throws IOException {
        Map<String, String> out = new LinkedHashMap<String, String>();
        List<Map<String, List<double[]>>> runs = new ArrayList<Map<String, List<double[]>>>();
        for (int k = 0; k < KEYS; k++) {
            File f = new File(base + "." + k + ".parts");
            if (!f.isFile()) {
                return out;
            }
            Map<String, List<double[]>> d = new LinkedHashMap<String, List<double[]>>();
            for (String l : Files.readAllLines(f.toPath(), StandardCharsets.UTF_8)) {
                String[] a = l.trim().split("\\s+");
                if (a.length < 8) {
                    continue;
                }
                double[] m = new double[6];
                for (int i = 0; i < 6; i++) {
                    m[i] = Double.parseDouble(a[i + 2]);
                }
                if (!d.containsKey(a[1])) {
                    d.put(a[1], new ArrayList<double[]>());
                }
                d.get(a[1]).add(m);
                if (k == 0 && !stands.containsKey(a[1])) {
                    stands.put(a[1], m);
                }
            }
            runs.add(d);
        }
        for (String u : runs.get(0).keySet()) {
            int n = runs.get(0).get(u).size();
            boolean all = n > 120;
            for (Map<String, List<double[]>> r : runs) {
                all &= r.containsKey(u) && r.get(u).size() == n;
            }
            if (!all) {
                continue;
            }
            double[] mean = new double[6];
            double scale = 0;
            for (Map<String, List<double[]>> r : runs) {
                for (double[] m : r.get(u)) {
                    for (int i = 0; i < 6; i++) {
                        mean[i] += m[i] / n / KEYS;
                    }
                    scale += Math.hypot(m[0], m[1]) / n / KEYS;
                }
            }
            // the joint: the point that moves least (x' = m0 x + m2 y + m4, y' = m1 x + m3 y + m5)
            double aa = 0, ab = 0, bb = 0, ra = 0, rb = 0, most = 0;
            for (Map<String, List<double[]>> r : runs) {
                for (double[] m : r.get(u)) {
                    for (int row = 0; row < 2; row++) {
                        double p = m[row] - mean[row], q = m[row + 2] - mean[row + 2], t = -(m[row + 4] - mean[row + 4]);
                        aa += p * p;
                        ab += p * q;
                        bb += q * q;
                        ra += p * t;
                        rb += q * t;
                        most = Math.max(most, Math.max(Math.abs(p), Math.abs(q)));
                    }
                }
            }
            double cx = 0, cy = 0, det = aa * bb - ab * ab;
            if (most > 1e-4 && det > 1e-12 * aa * bb) {
                cx = (ra * bb - rb * ab) / det;
                cy = (rb * aa - ra * ab) / det;
            }
            double[] z = runs.get(0).get(u).get(0);
            StringBuilder b = new StringBuilder("{\"c\":[" + num(cx, 2) + "," + num(cy, 2) + "],\"s\":" + num(scale, 4)
                    + ",\"f\":" + (z[0] * z[3] - z[1] * z[2] < 0 ? 1 : 0) + ",\"k\":[");
            for (int k = 0; k < KEYS; k++) {
                List<double[]> t = runs.get(k).get(u);
                double[][] v = new double[n][];
                double turn = 0, was = 0;
                final int all60 = t.size();
                n = all60;
                v = new double[n][];
                for (int i = 0; i < n; i++) {
                    double[] m = t.get(i);
                    double th = Math.atan2(m[1], m[0]);
                    turn = i == 0 ? th : turn + Math.IEEEremainder(th - was, 2 * Math.PI);
                    was = th;
                    v[i] = new double[]{Math.toDegrees(turn), m[0] * cx + m[2] * cy + m[4], m[1] * cx + m[3] * cy + m[5]};
                }
                int over = 60, start = k == 0 ? 0 : (int) Math.round(LOOP_FROM * 60);   // the end runs into the beginning: it can go round for ever
                n = Math.min(all60, start + (int) Math.round(LOOP * 60) + over) - start;
                v = Arrays.copyOfRange(v, start, start + n);
                List<double[]> keep = new ArrayList<double[]>();
                for (int i = 0; i < n - over; i += 2) {
                    double[] o = v[i].clone();
                    if (i < over) {
                        double w = i / (double) (over - 1);
                        for (int c = 0; c < 3; c++) {
                            o[c] = v[n - over + i][c] * (1 - w) + v[i][c] * w;
                        }
                    }
                    keep.add(o);
                }
                double[] mid = new double[3];
                for (double[] o : keep) {
                    for (int c = 0; c < 3; c++) {
                        mid[c] += o[c] / keep.size();
                    }
                }
                b.append(k > 0 ? "," : "").append("[[").append(num(mid[0], 2)).append(',').append(num(mid[1], 2)).append(',').append(num(mid[2], 2)).append("],[");
                for (int i = 0; i < keep.size(); i++) {
                    double[] o = keep.get(i);
                    b.append(i > 0 ? "," : "").append('[').append(num(o[0] - mid[0], 2)).append(',').append(num(o[1] - mid[1], 2)).append(',').append(num(o[2] - mid[2], 2)).append(']');
                }
                b.append("]]");
            }
            out.put(u, b.append("]}").toString());
        }
        return out;
    }

    // ------------------------------------------------------------------ writing

    /** small numbers zip well: each frame as its difference from the one before */
    private int put(double[][] a) {
        int at = off, n = a[0].length;
        short[] was = new short[n];
        for (double[] f : a) {
            for (int i = 0; i < n; i++) {
                double v = Math.rint(f[i]);
                short s = (short) (v != v ? 0 : Math.max(-32768, Math.min(32767, v)));
                short d = (short) (s - was[i]);
                was[i] = s;
                numbers.write(d);
                numbers.write(d >> 8);
            }
        }
        off += a.length * n;
        return at;
    }

    private static double[] scaled(float[] a, float[] less) {
        double[] d = new double[a.length];
        for (int i = 0; i < d.length; i++) {
            d[i] = (less == null ? a[i] : (double) a[i] - less[i]) * Q;
        }
        return d;
    }

    static String num(double v, int places) {
        if (v != v || Double.isInfinite(v)) {
            return "0";
        }
        double p = Math.pow(10, places), r = Math.rint(v * p) / p;
        return r == Math.rint(r) && Math.abs(r) < 1e9 ? Long.toString((long) r) : Double.toString(r).contains("E") ? new java.math.BigDecimal(r).setScale(places, java.math.RoundingMode.HALF_EVEN).toPlainString() : Double.toString(r);
    }

    private static String nums(float[] a, int from, int to, int places) {
        StringBuilder b = new StringBuilder("[");
        for (int i = from; i < to; i++) {
            b.append(i > from ? "," : "").append(num(a[i], places));
        }
        return b.append(']').toString();
    }

    static String quote(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' || c == '\\') {
                b.append('\\').append(c);
            } else if (c < 32 || c > 126 || c == '<' || c == '>' || c == '&') {
                b.append(String.format("\\u%04x", (int) c));
            } else {
                b.append(c);
            }
        }
        return b.append('"').toString();
    }

    private Look at(int k, int f, String n) {
        return runs[k].frames.get(f).get(n);
    }

    private static float[] numbers(Look l, double weigh) {
        float[] v = Arrays.copyOf(l.xy, l.xy.length + l.extra.length);
        for (int i = 0; i < l.extra.length; i++) {
            v[l.xy.length + i] = (float) (l.extra[i] * weigh);
        }
        return v;
    }

    private static double apart(Look a, Look b) {
        double d = 0;
        for (int i = 0; i < a.xy.length; i++) {
            d = Math.max(d, Math.abs(a.xy[i] - b.xy[i]));
        }
        for (int i = 0; i < a.extra.length; i++) {
            d = Math.max(d, Math.abs(a.extra[i] - b.extra[i]) * (i == 4 || i > 4 && i < 9 ? 1 : .15));
        }
        return d;
    }

    private static float[] mix(float[] a, float[] b, float u) {
        float[] r = new float[a.length];
        for (int i = 0; i < r.length; i++) {
            r[i] = a[i] + (b[i] - a[i]) * u;
        }
        return r;
    }

    private final Map<String, Integer> forms = new java.util.LinkedHashMap<String, Integer>();

    private String forms() {
        StringBuilder b = new StringBuilder();
        for (String o : forms.keySet()) {
            b.append(b.length() > 0 ? "," : "").append(quote(o));
        }
        return b.toString();
    }

    /** The moments of the song's full bars at which a kick struck */
    private String hits(int from, int loops) {
        StringBuilder b = new StringBuilder("[");
        for (int f = 0; f < loops && from + f < felt.length; f++) {
            if (from + f > 0 && felt[from + f][12] > felt[from + f - 1][12] + .25) {
                b.append(b.length() > 1 ? "," : "").append(f);
            }
        }
        return b.append(']').toString();
    }

    /** Did it go there, or is it another one (a light that went out here and on there)? */
    private static boolean near(float[] a, float[] b) {
        double ax = 0, ay = 0, bx = 0, by = 0, size = 0;
        int n = a.length / 2;
        for (int i = 0; i < n; i++) {
            ax += a[2 * i] / n;
            ay += a[2 * i + 1] / n;
            bx += b[2 * i] / n;
            by += b[2 * i + 1] / n;
        }
        for (int i = 0; i < n; i++) {
            size = Math.max(size, Math.hypot(a[2 * i] - ax, a[2 * i + 1] - ay));
        }
        return Math.hypot(ax - bx, ay - by) < Math.max(8, size);
    }

    /** One place in the picture, moment by moment (null: nothing there): runs of moments with the same outline, moved between */
    private String film(List<Look> film, List<String> who) {
        StringBuilder b = new StringBuilder("[");
        for (int a = 0, e; a < film.size(); a = e) {
            e = a + 1;
            Look l = film.get(a);
            if (l == null || l.xy.length < 4) {
                continue;
            }
            while (e < film.size() && alike(film.get(e), l) && film.get(e).xy.length == l.xy.length && near(film.get(e - 1).xy, film.get(e).xy) && (who == null || who.get(e).equals(who.get(a)))) {
                e++;
            }
            boolean odd = l.ops.endsWith("E");
            String ops = odd ? l.ops.substring(0, l.ops.length() - 1) : l.ops;
            if (!forms.containsKey(ops)) {
                forms.put(ops, forms.size());
            }
            double[][] at = new double[e - a][];
            StringBuilder xs = new StringBuilder();
            String one = null;
            boolean alike = true;
            for (int i = a; i < e; i++) {
                at[i - a] = scaled(film.get(i).xy, null);
                String x = nums(film.get(i).extra, 0, l.extra.length, 0);
                one = one == null ? x : one;
                alike &= one.equals(x);
                xs.append(i > a ? "," : "").append(x);
            }
            b.append(b.length() > 1 ? "," : "").append("{\"at\":").append(a).append(",\"c\":").append(e - a).append(",\"o\":").append(forms.get(ops)).append(",\"e\":").append(odd ? 1 : 0)
                    .append(",\"n\":").append(l.xy.length / 2).append(",\"p\":").append(put(at)).append(",\"x\":[").append(alike ? one : xs).append("]}");
        }
        return b.append(']').toString();
    }

    /** What is there only for moments of the song (bolts, sparks, splinters): as many places for a stroke as it ever shows at once */
    private int sparks(List<Shape> shapes, java.util.Set<String> known, int from, int loops) {
        Map<String, List<List<String>>> places = new java.util.LinkedHashMap<String, List<List<String>>>();
        for (int f = 0; f <= loops; f++) {
            Map<String, Look> all = runs[1].frames.get(from + f);
            Map<String, List<String>> now = new HashMap<String, List<String>>();
            for (Map.Entry<String, Look> e : all.entrySet()) {
                if (!known.contains(e.getKey()) && e.getValue().xy.length >= 4 && e.getValue().extra[3] >= 1) {
                    Look l = e.getValue();
                    String k = e.getKey().substring(0, e.getKey().indexOf(':')) + ":" + l.fill + ":" + l.blend + ":" + l.mirror.length;
                    if (!now.containsKey(k)) {
                        now.put(k, new ArrayList<String>());
                    }
                    now.get(k).add(e.getKey());
                }
            }
            for (Map.Entry<String, List<String>> e : now.entrySet()) {
                List<List<String>> have = places.get(e.getKey());
                if (have == null) {
                    places.put(e.getKey(), have = new ArrayList<List<String>>());
                }
                List<String> left = new ArrayList<String>(e.getValue());
                for (List<String> p : have) {   // what was there a moment ago stays where it is
                    String was = p.size() == f && f > 0 ? p.get(f - 1) : null;
                    if (was != null && left.remove(was)) {
                        p.add(was);
                    }
                }
                for (List<String> p : have) {
                    while (p.size() < f) {
                        p.add(null);
                    }
                    if (p.size() == f) {
                        p.add(left.isEmpty() ? null : left.remove(0));
                    }
                }
                for (String n : left) {
                    List<String> p = new ArrayList<String>();
                    while (p.size() < f) {
                        p.add(null);
                    }
                    p.add(n);
                    have.add(p);
                }
            }
        }
        int made = 0;
        for (Map.Entry<String, List<List<String>>> e : places.entrySet()) {
            String stroke = e.getKey().substring(0, e.getKey().indexOf(':') + 1);
            double over = -1;
            for (Map.Entry<String, Look> o : runs[0].frames.get(0).entrySet()) {
                if (o.getKey().startsWith(stroke)) {
                    over = Math.max(over, o.getValue().order);
                }
            }
            if (over < 0) {
                over = 1e9;
            }
            for (List<String> p : e.getValue()) {
                List<Look> film = new ArrayList<Look>();
                List<String> who = new ArrayList<String>();
                Look any = null;
                for (int f = 0; f <= loops; f++) {
                    String n = f < p.size() ? p.get(f) : null;
                    Look l = n == null ? null : at(1, from + f, n);
                    film.add(l);
                    who.add(String.valueOf(n));
                    any = any == null ? l : any;
                }
                Shape s = new Shape();
                s.order = over + .001 * ++made;
                s.json.append("{\"b\":").append(any.blend).append(",\"f\":").append(any.fill).append(",\"n\":0,\"c\":0");
                if (any.mirror.length > 0) {
                    s.json.append(",\"m\":[");
                    for (int i = 0; i < any.mirror.length; i += 6) {
                        s.json.append(i > 0 ? "," : "").append(nums(any.mirror, i, i + 6, 4));
                    }
                    s.json.append(']');
                }
                s.json.append(",\"y\":").append(film(film, who)).append('}');
                shapes.add(s);
            }
        }
        java.util.Collections.sort(shapes, new java.util.Comparator<Shape>() {
            public int compare(Shape a, Shape b) {
                return Double.compare(a.order, b.order);
            }
        });
        return made;
    }

    /** How far a stroke's points move on average from the moment before to this one */
    private double went(int run, String stroke, int f) {
        double sum = 0;
        int of = 0;
        for (Map.Entry<String, Look> e : runs[run].frames.get(f).entrySet()) {
            Look a = e.getKey().startsWith(stroke) ? at(run, f - 1, e.getKey()) : null, b = e.getValue();
            if (a != null && alike(a, b) && b.xy.length > 1) {
                double d = 0;
                for (int i = 0; i < b.xy.length; i += 2) {
                    d += Math.hypot(b.xy[i] - a.xy[i], b.xy[i + 1] - a.xy[i + 1]);
                }
                sum += d / (b.xy.length / 2);
                of++;
            }
        }
        return sum / Math.max(1, of);
    }

    /** d: how far a stroke goes from each moment of the song's full bars to the next (1: as far as on average), w: how the music tells it, s: in silence */
    private String ride(String stroke, int from, int loops) {
        int n = Math.min(runs[1].frames.size(), felt.length);
        float[][] went = new float[n][1];
        int[] at = new int[n - 1];
        double mean = 1e-6, still = 0;
        for (int f = 1; f < n; f++) {
            went[f][0] = (float) went(1, stroke, f);
            mean += went[f][0] / (n - 1);
            still += f < runs[0].frames.size() ? went(0, stroke, f) / (n - 1) : 0;
            at[f - 1] = f;
        }
        double[][] w = solve(went, at, 0, n - 1, null);
        StringBuilder b = new StringBuilder("{\"w\":[");
        for (int i = 0; i < w.length; i++) {
            b.append(i > 0 ? "," : "").append(num(w[i][0] / mean, 4));
        }
        b.append("],\"s\":").append(num(still / mean, 3)).append(",\"d\":[");
        for (int f = 1; f <= loops; f++) {
            b.append(f > 1 ? "," : "").append(num(Math.max(.15, went[from + f][0] / mean), 2));
        }
        return b.append("]}").toString();
    }

    private static boolean alike(Look a, Look b) {
        return a != null && b != null && a.xy.length == b.xy.length && a.extra.length == b.extra.length && a.ops.equals(b.ops);
    }

    private String data(String base, String title, double zoom, double glow) throws IOException {
        hear();
        for (int k = 0; k < KEYS; k++) {
            runs[k] = load(new File(base + "." + k));
        }
        Run quiet = runs[0], song = runs[1];
        final int count = Math.min(quiet.frames.size(), song.frames.size()), rest = Math.min(REST, (quiet.frames.size() + STEP - 1) / STEP);
        final int loop0 = (int) Math.round(LOOP_FROM * song.fps), loops = Math.min(song.frames.size() - loop0 - 1, (int) Math.round(LOOP * song.fps));
        if (loops < 10) {
            throw new IOException("the song was cut short");
        }
        List<String> names = new ArrayList<String>();
        for (Map.Entry<String, Look> e : quiet.frames.get(0).entrySet()) {
            boolean all = true;
            for (Map<String, Look> f : quiet.frames) {
                all &= f.containsKey(e.getKey());
            }
            if (all) {
                names.add(e.getKey());
            }
        }
        final Map<String, Look> zero = quiet.frames.get(0);
        java.util.Collections.sort(names, new java.util.Comparator<String>() {
            public int compare(String a, String b) {
                return zero.get(a).order - zero.get(b).order;
            }
        });
        Map<String, String> parts = joints(base);
        List<Shape> shapes = new ArrayList<Shape>();
        Map<String, Integer> rides = new HashMap<String, Integer>();
        StringBuilder rideJson = new StringBuilder();
        final int blend = Math.min(10, loop0);
        int points = 0, fixed = 0, moved = 0, travelling = 0, other = 0;
        for (String n : names) {
            Look l = zero.get(n);
            for (int f = 1; l.xy.length < 4 && f < count; f++) {
                l = at(0, f, n);
            }
            if (l.xy.length < 4) {
                continue;
            }
            int pts = l.xy.length / 2, e = l.extra.length;
            double weigh = Math.max(.1, .15 * Math.sqrt(2.0 * pts / e));   // a colour counts beside all its points
            float[][] d = new float[count][];
            boolean steady = true, silentStill = true;
            for (int f = 0; f < count; f++) {
                Look z = at(0, f, n), m = at(1, f, n);
                steady &= alike(z, l);
                silentStill &= alike(z, l) && apart(z, l) < .35;
                if (alike(z, l) && alike(m, l)) {
                    d[f] = numbers(m, weigh);
                    float[] v = numbers(z, weigh);
                    for (int i = 0; i < v.length; i++) {
                        d[f][i] -= v[i];
                    }
                }
            }
            String ops = l.ops.endsWith("E") ? l.ops.substring(0, l.ops.length() - 1) : l.ops;
            Learned how = learn(d, pts);
            // what the music doesn't tell where it stands (what flows, crawls, spins) goes the way it went in the song, as
            // fast as the music of now makes its stroke go
            boolean goes = how.still > count * 9 / 10 && how.fit < (silentStill ? TELLS : FLOWS) && how.size > .12;
            for (int f = -blend; goes && f <= loops; f++) {
                goes = alike(at(1, loop0 + f, n), l);
            }
            boolean answers = !goes && how.modes > 0 && how.size > .12;
            int run = goes ? 1 : 0, from = goes ? loop0 : 0, by = goes ? 1 : STEP, keep = goes ? loops + 2 : steady && !silentStill ? rest : 1;
            Shape s = new Shape();
            StringBuilder j = s.json;
            j.append("{\"o\":").append(quote(ops)).append(",\"e\":").append(l.ops.endsWith("E") ? 1 : 0).append(",\"b\":").append(l.blend).append(",\"f\":").append(l.fill)
                    .append(",\"n\":").append(pts).append(",\"c\":").append(keep);
            if (l.mirror.length > 0) {
                j.append(",\"m\":[");   // Mirror's copies
                for (int i = 0; i < l.mirror.length; i += 6) {
                    j.append(i > 0 ? "," : "").append(nums(l.mirror, i, i + 6, 4));
                }
                j.append(']');
            }
            double[][] stands = new double[keep][];
            String one = null;
            StringBuilder xs = new StringBuilder();
            boolean alike = true;
            List<float[]> track = new ArrayList<float[]>();
            for (int i = 0; i < keep; i++) {
                Look o = keep == 1 ? l : at(run, from + i * by, n);
                float[] xy = o.xy, ex = o.extra;
                if (goes) {   // first how it stands in silence, then the song, its end led over into its beginning
                    o = i == 0 ? l : at(1, loop0 + i - 1, n);
                    xy = o.xy;
                    ex = o.extra;
                    float u = (i - 1 - loops + blend) / (float) blend;
                    if (i > 0 && u > 0) {
                        Look to = at(1, loop0 + i - 1 - loops, n);
                        xy = mix(xy, to.xy, u);
                        ex = mix(ex, to.extra, u);
                    }
                }
                stands[i] = scaled(xy, null);
                track.add(xy);
                String x = nums(ex, 0, e, 1);
                one = one == null ? x : one;
                alike &= x.equals(one);
                xs.append(i > 0 ? "," : "").append(x);
            }
            j.append(",\"p\":").append(put(stands)).append(",\"x\":[").append(alike ? one : xs).append(']');
            if (goes) {
                String stroke = n.substring(0, n.indexOf(':'));
                if (!rides.containsKey(stroke)) {
                    rides.put(stroke, rides.size() + 1);
                    rideJson.append(rideJson.length() > 0 ? "," : "").append(ride(stroke + ":", loop0, loops));
                }
                j.append(",\"t\":").append(rides.get(stroke));
                double idle = 0, real = 0;   // how far it goes in silence, beside how far it goes in the song
                for (int f = 0; f < count; f++) {
                    Look z = at(0, f, n), m = at(1, f, n);
                    idle += alike(z, l) ? apart(z, l) : 0;
                    real += alike(m, l) ? apart(m, l) : 0;
                }
                if (!silentStill && idle > .03 * real) {
                    j.append(",\"i\":").append(num(Math.min(1, idle / real), 2));
                }
                if (pts < 60) {
                    j.append(",\"j\":").append(jumps(track));
                }
            }
            if (answers) {
                double[][] what = new double[how.modes][2 * pts];
                j.append(",\"w\":[");
                StringBuilder v = new StringBuilder();
                boolean colours = false;
                for (int m = 0; m < how.modes; m++) {
                    double big = 1e-9;
                    for (int i = 0; i < 2 * pts; i++) {
                        big = Math.max(big, Math.abs(how.what[m][i]));
                    }
                    double unit = big > 1e-6 ? 1000 / big : 1;   // as finely as the numbers allow
                    for (int i = 0; i < 2 * pts; i++) {
                        what[m][i] = how.what[m][i] * unit * Q;
                    }
                    j.append(m > 0 ? ",[" : "[");
                    for (int i = 0; i < how.how[m].length; i++) {
                        j.append(i > 0 ? "," : "").append(num(how.how[m][i] / unit, 7));
                    }
                    j.append(']');
                    v.append(m > 0 ? ",[" : "[");
                    for (int i = 0; i < e; i++) {
                        double c = how.what[m][2 * pts + i] / weigh * unit;
                        colours |= Math.abs(c) / unit * 1 > .5;
                        v.append(i > 0 ? "," : "").append(num(c, 1));
                    }
                    v.append(']');
                }
                j.append("],\"a\":").append(put(what));
                if (colours) {
                    j.append(",\"v\":[").append(v).append(']');
                }
            }
            String part = n.substring(n.lastIndexOf(':') + 1);
            if (parts.containsKey(part)) {
                j.append(",\"r\":").append(quote(part));
            }
            j.append('}');
            shapes.add(s);
            s.order = l.order;
            points += pts;
            moved += answers ? 1 : 0;
            travelling += goes ? 1 : 0;
            fixed += !answers && keep == 1 ? 1 : 0;
            if (how.still < count * 9 / 10) {
                int came = 0;
                for (int f = 0; f <= loops; f++) {
                    Look o = at(1, loop0 + f, n);
                    came += o != null && !alike(o, l) ? 1 : 0;
                }
                if (came > loops / 20) {   // its outline is another one every moment: shown as it was, in the song
                    List<Look> film = new ArrayList<Look>();
                    for (int f = 0; f <= loops; f++) {
                        film.add(at(1, loop0 + f, n));
                    }
                    j.setLength(j.length() - 1);
                    j.append(",\"y\":").append(film(film, null)).append('}');
                    other++;
                }
            }
        }
        other += sparks(shapes, new java.util.HashSet<String>(names), loop0, loops);
        if (shapes.isEmpty()) {
            throw new IOException("there is nothing in this drawing that a wallpaper can show");
        }
        StringBuilder b = new StringBuilder("window.KINSEAM={\"title\":").append(quote(title)).append(",\"zoom\":").append(num(zoom, 3)).append(",\"glow\":").append(num(glow, 3))
                .append(",\"w\":").append(quiet.w).append(",\"h\":").append(quiet.h).append(",\"bg\":\"").append(String.format("#%06x", quiet.background)).append("\",\"secs\":")
                .append(num((rest - 1) * STEP / (double) quiet.fps, 3)).append(",\"beats\":").append(AlcWallpaperSong.BARS * 4).append(",\"beat\":").append(num(AlcWallpaperSong.BEAT, 5)).append(",\"q\":").append(Q).append(",\"rides\":[").append(rideJson).append("],\"forms\":[").append(forms()).append("],\"hits\":").append(hits(loop0, loops)).append(",\"film\":").append(loops).append(",\"parts\":{");
        boolean first = true;
        for (Map.Entry<String, String> e : parts.entrySet()) {
            b.append(first ? "" : ",").append(quote(e.getKey())).append(':').append(e.getValue());
            first = false;
        }
        b.append("},\"shapes\":[");
        for (int i = 0; i < shapes.size(); i++) {
            b.append(i > 0 ? "," : "").append(shapes.get(i).json);
        }
        ByteArrayOutputStream zip = new ByteArrayOutputStream();
        GZIPOutputStream gz = new GZIPOutputStream(zip) {
            {
                def.setLevel(Deflater.BEST_COMPRESSION);
            }
        };
        numbers.writeTo(gz);
        gz.close();
        b.append("]};\nKINSEAM.z=\"").append(Base64.getEncoder().encodeToString(zip.toByteArray())).append("\";\n");
        summary = parts.size() + " joints, " + shapes.size() + " shapes, " + points + " points; " + moved + " answer the music, " + travelling + " go with the beat, " + fixed
                + " never move, " + other + " change form; " + num(zip.size() / 1e6, 1) + " MB zipped";
        return b.toString();
    }

    /** round again from the start: a jump, not a walk across the picture */
    private static String jumps(List<float[]> run) {
        double[][] c = new double[run.size()][];
        double x0 = 1e9, x1 = -1e9, y0 = 1e9, y1 = -1e9;
        for (int i = 0; i < c.length; i++) {
            c[i] = middle(run.get(i), 0, run.get(i).length / 2);
            x0 = Math.min(x0, c[i][0]);
            x1 = Math.max(x1, c[i][0]);
            y0 = Math.min(y0, c[i][1]);
            y1 = Math.max(y1, c[i][1]);
        }
        List<Double> hops = new ArrayList<Double>();
        for (int i = 1; i < c.length; i++) {
            hops.add(Math.hypot(c[i][0] - c[i - 1][0], c[i][1] - c[i - 1][1]));
        }
        double mid = median(new ArrayList<Double>(hops));
        StringBuilder b = new StringBuilder("[");
        for (int i = 0; i < hops.size(); i++) {
            if (hops.get(i) > .5 * Math.hypot(x1 - x0, y1 - y0) && hops.get(i) > 2 * mid) {
                b.append(b.length() > 1 ? "," : "").append(i);
            }
        }
        return b.append(']').toString();
    }

    static byte[] read(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            for (int n; (n = in.read(b)) > 0;) {
                o.write(b, 0, n);
            }
            return o.toByteArray();
        } finally {
            in.close();
        }
    }

    private static String own(String name) throws IOException {
        return new String(read(AlcWallpaperPack.class.getResourceAsStream(HOME + name)), StandardCharsets.UTF_8);
    }

    private static String put(String page, String what, String with) throws IOException {
        int i = page.indexOf(what);
        if (i < 0) {
            throw new IOException("the wallpaper page has no " + what);
        }
        return page.substring(0, i) + with + page.substring(i + what.length());
    }

    /** everything inside one index.html: nothing can be left behind when it is copied or imported */
    private void make(String base, File out, String title, double zoom, double glow, File signature) throws IOException {
        String page = own("index.html");
        page = put(page, "<script src=\"data.js\"></script>", "<script>\n" + data(base, title, zoom, glow) + "</script>");
        page = put(page, "<script src=\"ears.js\"></script>", "<script>\n" + own("ears.js").replace("</", "<\\/") + "\n</script>");
        page = put(page, "<script src=\"viewer.js\"></script>", "<script>\n" + own("viewer.js").replace("</", "<\\/") + "\n</script>");
        page = put(page, "src=\"kinseam.svg\"", "src=\"data:image/svg+xml;base64," + Base64.getEncoder().encodeToString(own("kinseam.svg").getBytes(StandardCharsets.UTF_8)) + "\"");
        if (signature != null && signature.isFile()) {
            page = put(page, "src=\"signature.png\"", "src=\"data:image/png;base64," + Base64.getEncoder().encodeToString(Files.readAllBytes(signature.toPath())) + "\"");
        } else {
            page = page.replaceFirst("<img id=\"signature\"[^>]*>", "");
        }
        if (!out.isDirectory() && !out.mkdirs()) {
            throw new IOException("the folder can't be made: " + out);
        }
        BufferedImage p = preview(512);
        javax.imageio.ImageIO.write(p, "jpg", new File(out, "preview.jpg"));
        Files.write(new File(out, "index.html").toPath(), page.getBytes(StandardCharsets.UTF_8));
        // last: Wallpaper Engine lists a folder by this file, so it is never listed half made
        Files.write(new File(out, "project.json").toPath(), own("project.json").replace("\"TITLE\"", quote("Kinseam - " + title)).getBytes(StandardCharsets.UTF_8));
    }

    // ------------------------------------------------------------------ the square picture for the list

    private BufferedImage preview(int size) {
        Run r = runs[0];
        BufferedImage im = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = im.createGraphics();
        g.setColor(new Color(r.background));
        g.fillRect(0, 0, size, size);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        double k = size / (double) Math.min(r.w, r.h);
        g.translate((size - r.w * k) / 2, (size - r.h * k) / 2);
        g.scale(k, k);
        final Map<Look, double[]> on = new java.util.IdentityHashMap<Look, double[]>();
        for (Map.Entry<String, Look> e : r.frames.get(0).entrySet()) {
            on.put(e.getValue(), stands.get(e.getKey().substring(e.getKey().lastIndexOf(':') + 1)));
        }
        List<Look> all = new ArrayList<Look>(r.frames.get(0).values());
        java.util.Collections.sort(all, new java.util.Comparator<Look>() {
            public int compare(Look a, Look b) {
                return a.order - b.order;
            }
        });
        AffineTransform at = g.getTransform();
        for (Look l : all) {
            Path2D p = new Path2D.Float(l.ops.endsWith("E") ? Path2D.WIND_EVEN_ODD : Path2D.WIND_NON_ZERO);
            float[] a = l.xy;
            int i = 0;
            for (char c : l.ops.toCharArray()) {
                if (c == 'M') {
                    p.moveTo(a[i], a[i + 1]);
                    i += 2;
                } else if (c == 'L') {
                    p.lineTo(a[i], a[i + 1]);
                    i += 2;
                } else if (c == 'Q') {
                    p.quadTo(a[i], a[i + 1], a[i + 2], a[i + 3]);
                    i += 4;
                } else if (c == 'C') {
                    p.curveTo(a[i], a[i + 1], a[i + 2], a[i + 3], a[i + 4], a[i + 5]);
                    i += 6;
                } else if (c == 'Z') {
                    p.closePath();
                }
            }
            float[] x = l.extra;
            g.setComposite(AlphaComposite.SrcOver);
            if (x.length > 16) {
                g.setPaint(new GradientPaint(x[5], x[6], colour(x, 9), x[7], x[8], colour(x, 13), (l.fill & 2) != 0));
            } else {
                g.setPaint(colour(x, 0));
            }
            g.setStroke(new BasicStroke(Math.max(.2f, x[4]), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            for (int m = -6; m < l.mirror.length; m += 6) {
                if (m >= 0) {
                    g.transform(new AffineTransform(Arrays.copyOfRange(l.mirror, m, m + 6)));
                }
                if (on.get(l) != null) {
                    g.transform(new AffineTransform(on.get(l)));
                }
                if ((l.fill & 1) != 0) {
                    g.fill(p);
                } else {
                    g.draw(p);
                }
                g.setTransform(at);
            }
        }
        g.dispose();
        return im;
    }

    private static Color colour(float[] x, int i) {
        return new Color(byt(x[i]), byt(x[i + 1]), byt(x[i + 2]), byt(x[i + 3]));
    }

    private static int byt(float v) {
        return Math.max(0, Math.min(255, Math.round(v)));
    }
}
