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
 * Kinseam wallpaper: the five runs of AlcWallpaperBake become one folder for Wallpaper Engine. Every outline is kept as
 * it is in silence, with how each kind of sound bends it. Only outlines and colours go in: no brush, setting, pen point,
 * seed or sound.
 * Arguments: raw-base out-folder title-file zoom glow [signature.png]
 */
public final class AlcWallpaperPack {

    static final int KEYS = 5;                          // quiet, bass, mid, high, kick
    static final int BASE_STEP = 2, KEY_FRAMES = 10;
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

    // ------------------------------------------------------------------ how things move

    /** where each piece of an outline starts and ends, in points */
    private static int[][] pieces(String ops) {
        List<int[]> out = new ArrayList<int[]>();
        int n = 0, start = 0;
        for (int i = 0; i < ops.length(); i++) {
            char c = ops.charAt(i);
            if (c == 'M' && n > start) {
                out.add(new int[]{start, n});
                start = n;
            }
            n += c == 'M' || c == 'L' ? 1 : c == 'Q' ? 2 : c == 'C' ? 3 : 0;
        }
        if (n > start) {
            out.add(new int[]{start, n});
        }
        return out.toArray(new int[0][]);
    }

    private static double[] middle(float[] a, int s, int e) {
        double x = 0, y = 0;
        for (int i = s; i < e; i++) {
            x += a[2 * i];
            y += a[2 * i + 1];
        }
        return new double[]{x / (e - s), y / (e - s)};
    }

    /** how far pieces wander or turn during one steady sound, against their size: over 1 they travel */
    private static double drift(float[][] run, int[][] subs, boolean turns) {
        List<Double> worst = new ArrayList<Double>();
        for (int j = 0; j < Math.min(80, subs.length); j++) {
            int s = subs[j][0], e = subs[j][1];
            if (e - s < 3) {
                continue;
            }
            float[] a = run[0];
            double[] c0 = middle(a, s, e);
            double big = 0, m = 0;
            for (int i = s; i < e; i++) {
                big = Math.max(big, Math.hypot(a[2 * i] - c0[0], a[2 * i + 1] - c0[1]));
            }
            double size = Math.max(2, big);
            for (int f = 0; f < run.length; f += 3) {
                float[] b = run[f];
                double[] c = middle(b, s, e);
                double re = 0, im = 0;
                for (int i = s; i < e; i++) {
                    double ax = a[2 * i] - c0[0], ay = a[2 * i + 1] - c0[1], bx = b[2 * i] - c[0], by = b[2 * i + 1] - c[1];
                    re += ax * bx + ay * by;
                    im += ax * by - ay * bx;
                }
                double turn = Math.abs(Math.atan2(im, re)) / Math.toRadians(30);
                m = Math.max(m, Math.max(turns ? 0 : Math.hypot(c[0] - c0[0], c[1] - c0[1]) / size / 1.2, big > 2 ? turn : 0));
            }
            worst.add(m);
        }
        return median(worst);
    }

    private static double median(List<Double> v) {
        if (v.isEmpty()) {
            return 0;
        }
        java.util.Collections.sort(v);
        int n = v.size();
        return n % 2 == 1 ? v.get(n / 2) : (v.get(n / 2 - 1) + v.get(n / 2)) / 2;
    }

    /** pieces that sit together (the petals of one flower), as lists of points */
    private static List<int[]> groups(float[] rest, int[][] subs) {
        int n = subs.length;
        double[][] mid = new double[n][];
        double[] rad = new double[n];
        for (int i = 0; i < n; i++) {
            mid[i] = middle(rest, subs[i][0], subs[i][1]);
            rad[i] = 2;
            for (int k = subs[i][0]; k < subs[i][1]; k++) {
                rad[i] = Math.max(rad[i], Math.max(Math.abs(rest[2 * k] - mid[i][0]), Math.abs(rest[2 * k + 1] - mid[i][1])));
            }
        }
        boolean[] used = new boolean[n];
        List<int[]> out = new ArrayList<int[]>();
        for (int first = 0; first < n; first++) {
            if (used[first]) {
                continue;
            }
            List<Integer> todo = new ArrayList<Integer>();
            todo.add(first);
            used[first] = true;
            int count = 0;
            for (int q = 0; q < todo.size(); q++) {
                int i = todo.get(q);
                count += subs[i][1] - subs[i][0];
                for (int j = 0; j < n; j++) {
                    if (!used[j] && Math.hypot(mid[i][0] - mid[j][0], mid[i][1] - mid[j][1]) < 1.3 * (rad[i] + rad[j])) {
                        used[j] = true;
                        todo.add(j);
                    }
                }
            }
            int[] g = new int[count];
            int at = 0;
            for (int i : todo) {
                for (int k = subs[i][0]; k < subs[i][1]; k++) {
                    g[at++] = k;
                }
            }
            out.add(g);
        }
        return out;
    }

    /** now, with each group turned back to how it stands at rest: what is left is how it opens and swells */
    private static float[] unturned(float[] now, float[] rest, List<int[]> gs) {
        float[] out = now.clone();
        for (int[] g : gs) {
            double ax = 0, ay = 0, bx = 0, by = 0;
            for (int i : g) {
                ax += rest[2 * i];
                ay += rest[2 * i + 1];
                bx += now[2 * i];
                by += now[2 * i + 1];
            }
            ax /= g.length;
            ay /= g.length;
            bx /= g.length;
            by /= g.length;
            double re = 0, im = 0;
            for (int i : g) {
                double x = rest[2 * i] - ax, y = rest[2 * i + 1] - ay, u = now[2 * i] - bx, v = now[2 * i + 1] - by;
                re += x * u + y * v;
                im += x * v - y * u;
            }
            double t = Math.hypot(re, im);
            if (t > 0) {
                re /= t;
                im /= t;
                for (int i : g) {
                    double u = now[2 * i] - bx, v = now[2 * i + 1] - by;
                    out[2 * i] = (float) (u * re + v * im + bx);
                    out[2 * i + 1] = (float) (v * re - u * im + by);
                }
            }
        }
        return out;
    }

    /** a puppet's parts: for each sound, how each turns about its own joint and where the joint is, 30 times a second */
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
                for (int i = 0; i < n; i++) {
                    double[] m = t.get(i);
                    double th = Math.atan2(m[1], m[0]);
                    turn = i == 0 ? th : turn + Math.IEEEremainder(th - was, 2 * Math.PI);
                    was = th;
                    v[i] = new double[]{Math.toDegrees(turn), m[0] * cx + m[2] * cy + m[4], m[1] * cx + m[3] * cy + m[5]};
                }
                int over = 60;   // the end runs into the beginning: it can go round for ever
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

    /** the kicks are kept at half the rate */
    private int frame(int k, int f) {
        return k == 4 ? Math.min(runs[4].frames.size() - 1, f / 2) : f;
    }

    private String data(String base, String title, double zoom, double glow) throws IOException {
        for (int k = 0; k < KEYS; k++) {
            runs[k] = load(new File(base + "." + k));
        }
        Run quiet = runs[0];
        final int count = quiet.frames.size();
        int[] bi = new int[(count + BASE_STEP - 1) / BASE_STEP], ki = new int[KEY_FRAMES];
        for (int i = 0; i < bi.length; i++) {
            bi[i] = i * BASE_STEP;
        }
        for (int i = 0; i < KEY_FRAMES; i++) {
            ki[i] = (int) Math.rint(i * (count - 1) / (double) (KEY_FRAMES - 1));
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
        Map<String, Integer> lead = new HashMap<String, Integer>();
        List<Shape> shapes = new ArrayList<Shape>();
        int points = 0, still = 0, moved = 0, travelling = 0;
        for (String n : names) {
            Look l = zero.get(n);
            for (int f = 1; l.xy.length < 4 && f < count; f++) {
                l = at(0, f, n);
            }
            if (l.xy.length < 4) {
                continue;
            }
            boolean[] ok = new boolean[KEYS], there = new boolean[KEYS];
            float[][][] got = new float[KEYS][][];
            for (int k = 0; k < KEYS; k++) {
                ok[k] = there[k] = true;
                got[k] = new float[count][];
                for (int f = 0; f < count; f++) {
                    Look o = at(k, frame(k, f), n);
                    there[k] &= o != null;
                    ok[k] &= o != null && o.ops.equals(l.ops);
                    got[k][f] = o == null ? null : o.xy;
                }
            }
            String ops = l.ops.endsWith("E") ? l.ops.substring(0, l.ops.length() - 1) : l.ops;
            int[][] subs = pieces(ops);
            int src = 0;
            boolean travels = false;
            if (ok[0]) {
                // dots that walk, and things that turn by themselves, are followed; the rest only bends
                double most = -1, q0 = drift(got[0], subs, false);
                int which = 0;
                for (int k = 1; k < 4; k++) {
                    double d = ok[k] ? drift(got[k], subs, false) : -1;
                    if (d > most) {
                        most = d;
                        which = k;
                    }
                }
                if (most > 1 && subs.length == 1 && (ops.indexOf('Z') >= 0 && l.xy.length < 120 || q0 > 1)) {
                    String stroke = n.substring(0, n.indexOf(':'));   // one stroke, one march
                    if (!lead.containsKey(stroke)) {
                        lead.put(stroke, which);
                    }
                    src = lead.get(stroke);
                    travels = ok[src];
                    src = travels ? src : 0;
                }
            }
            Shape s = new Shape();
            StringBuilder j = s.json;
            j.append("{\"o\":").append(quote(ops)).append(",\"e\":").append(l.ops.endsWith("E") ? 1 : 0).append(",\"b\":").append(l.blend).append(",\"f\":").append(l.fill)
                    .append(",\"n\":").append(l.xy.length / 2);
            if (l.mirror.length > 0) {
                j.append(",\"m\":[");   // Mirror's copies
                for (int i = 0; i < l.mirror.length; i += 6) {
                    j.append(i > 0 ? "," : "").append(nums(l.mirror, i, i + 6, 4));
                }
                j.append(']');
            }
            double[][] rest = new double[bi.length][];
            for (int i = 0; i < bi.length; i++) {
                rest[i] = scaled(ok[0] ? got[src][bi[i]] : l.xy, null);
            }
            j.append(",\"p\":").append(put(rest));
            if (!ok[0]) {
                still++;
            } else if (travels && l.xy.length < 120) {
                j.append(",\"j\":").append(jumps(got[src], bi));
            }
            j.append(",\"x\":[");
            String one = null;
            StringBuilder xs = new StringBuilder();
            boolean alike = true;
            for (int i = 0; i < (ok[0] ? bi.length : 1); i++) {
                String x = nums(ok[0] ? at(src, frame(src, bi[i]), n).extra : l.extra, 0, 5, 1);
                one = one == null ? x : one;
                alike &= x.equals(one);
                xs.append(i > 0 ? "," : "").append(x);
            }
            j.append(alike ? one : xs).append(']');
            if (l.extra.length > 5) {
                j.append(",\"g\":").append(nums(l.extra, 5, l.extra.length, 1));
            }
            double[] m0 = there[src] ? meanLook(src, n, count) : new double[]{l.extra[0], l.extra[1], l.extra[2], l.extra[3], l.extra[4]};
            StringBuilder d = new StringBuilder(), c = new StringBuilder();
            boolean moves = false;
            for (int k = 1; k < KEYS; k++) {
                String dk = "0", ck = "0";
                if (there[k]) {
                    double[] m = meanLook(k, n, count);
                    double big = 0;
                    StringBuilder t = new StringBuilder("[");
                    for (int i = 0; i < 5; i++) {
                        big = Math.max(big, Math.abs(m[i] - m0[i]));
                        t.append(i > 0 ? "," : "").append(num(m[i] - m0[i], 1));
                    }
                    if (big > 1) {
                        ck = t.append(']').toString();
                    }
                    if (!travels && ok[0] && ok[k]) {
                        boolean spins = drift(got[k], subs, true) > 1.3;   // spinning, not swaying
                        List<int[]> gs = spins ? groups(got[0][0], subs) : null;
                        double[][] dd = new double[KEY_FRAMES][];
                        double most = 0;
                        for (int i = 0; i < KEY_FRAMES; i++) {
                            float[] now = got[k][ki[i]], r0 = got[0][ki[i]];
                            dd[i] = scaled(spins ? unturned(now, r0, gs) : now, r0);
                            for (double v : dd[i]) {
                                most = Math.max(most, Math.abs(v));
                            }
                        }
                        if (most > .4 * Q) {
                            dk = Integer.toString(put(dd) + 1);
                            moves = true;
                        }
                    }
                }
                d.append(k > 1 ? "," : "").append(dk);
                c.append(k > 1 ? "," : "").append(ck);
            }
            j.append(",\"d\":[").append(d).append("],\"c\":[").append(c).append("],\"t\":").append(travels ? 1 : 0);
            String part = n.substring(n.lastIndexOf(':') + 1);
            if (parts.containsKey(part)) {
                j.append(",\"r\":").append(quote(part));
            }
            j.append('}');
            shapes.add(s);
            points += l.xy.length / 2;
            moved += moves ? 1 : 0;
            travelling += travels ? 1 : 0;
        }
        if (shapes.isEmpty()) {
            throw new IOException("there is nothing in this drawing that a wallpaper can show");
        }
        StringBuilder b = new StringBuilder("window.KINSEAM={\"title\":").append(quote(title)).append(",\"zoom\":").append(num(zoom, 3)).append(",\"glow\":").append(num(glow, 3))
                .append(",\"w\":").append(quiet.w).append(",\"h\":").append(quiet.h).append(",\"bg\":\"").append(String.format("#%06x", quiet.background)).append("\",\"base\":").append(bi.length)
                .append(",\"keys\":").append(KEY_FRAMES).append(",\"secs\":").append(count / (double) quiet.fps).append(",\"q\":").append(Q).append(",\"parts\":{");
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
        summary = parts.size() + " joints, " + shapes.size() + " shapes, " + points + " points; " + moved + " bend with the music, " + travelling + " travel, " + still
                + " keep one outline; " + num(zip.size() / 1e6, 1) + " MB zipped";
        return b.toString();
    }

    private double[] meanLook(int k, String n, int count) {
        double[] m = new double[5];
        for (int f = 0; f < count; f++) {
            float[] x = at(k, frame(k, f), n).extra;
            for (int i = 0; i < 5; i++) {
                m[i] += x[i] / (double) count;
            }
        }
        return m;
    }

    /** round again from the start: a jump, not a walk across the picture */
    private static String jumps(float[][] run, int[] bi) {
        double[][] c = new double[bi.length][];
        double x0 = 1e9, x1 = -1e9, y0 = 1e9, y1 = -1e9;
        for (int i = 0; i < bi.length; i++) {
            c[i] = middle(run[bi[i]], 0, run[bi[i]].length / 2);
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
