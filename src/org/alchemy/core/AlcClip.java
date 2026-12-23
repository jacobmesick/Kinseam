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
import java.awt.geom.PathIterator;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Kinseam Clips: a drawing recorded once and fired later (a logo, an eye...). It keeps the pen
 * strokes with the brush and settings each was drawn with, so firing it draws it again with
 * the brush's own animations; and the finished shapes, for a brush that can't run as a copy.
 * Kept as a text file in the Clips folder next to Kinseam.
 */
final class AlcClip {

    static final String EXT = ".kclip";

    /** One pen event: P press, D drag, R release; x, y from the clip's centre; t ms from its start */
    static final class Pen {

        final char kind;
        long t;
        float x, y;
        final float p;
        final int type;

        Pen(char kind, long t, float x, float y, float p, int type) {
            this.kind = kind;
            this.t = t;
            this.x = x;
            this.y = y;
            this.p = p;
            this.type = type;
        }
    }

    /** One stroke and how it was drawn */
    static final class Stroke {

        String brush = "";
        final Map<String, String> fields = new LinkedHashMap<String, String>();
        int color = 0xff000000, alpha = 255, style, blend;
        float lineWidth = 1;
        final List<Pen> pens = new ArrayList<Pen>();
    }

    /** A finished shape, from the centre: what a brush that can't run as a copy plays */
    static final class Still {

        String brush = "";
        GeneralPath path;
        int color = 0xff000000, alpha = 255, style, blend;
        float lineWidth = 1;
        /** stroke shading (AlcShape.SHADE_*), depth, travel */
        int shading;
        float shadeDepth = 0.5f, travel;
    }

    String name = "Untitled";
    /** The clip's size when it was recorded (its pen points' bounding box) */
    float w, h;
    final List<Stroke> strokes = new ArrayList<Stroke>();
    final List<Still> stills = new ArrayList<Still>();

    // ---------------------------------------------------------------- files

    static File folder() {
        String d = System.getProperty("kinseam.clipsDir");
        File f = new File(d != null ? d : "Clips");
        if (!f.isDirectory()) {
            f.mkdirs();
        }
        return f;
    }

    static String safe(String s) {
        String t = (s == null ? "" : s).replaceAll("[\\\\/:*?\"<>|\\r\\n]", " ").trim();
        return t.length() == 0 ? "Untitled" : t;
    }

    static File fileFor(String name) {
        return new File(folder(), safe(name) + EXT);
    }

    static List<String> names() {
        List<String> out = new ArrayList<String>();
        File[] fs = folder().listFiles();
        if (fs != null) {
            for (File f : fs) {
                if (f.getName().toLowerCase().endsWith(EXT)) {
                    out.add(f.getName().substring(0, f.getName().length() - EXT.length()));
                }
            }
        }
        java.util.Collections.sort(out, String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    static void delete(String name) {
        fileFor(name).delete();
    }

    static void save(AlcClip c) throws IOException {
        c.name = safe(c.name);
        PrintWriter w = new PrintWriter(new OutputStreamWriter(new FileOutputStream(fileFor(c.name)), "UTF-8"));
        try {
            w.println("# Kinseam clip");
            w.println("name=" + esc(c.name));
            w.println("size=" + c.w + " " + c.h);
            for (Stroke s : c.strokes) {
                w.println("stroke=" + esc(s.brush) + "|" + s.color + "|" + s.alpha + "|" + s.style + "|" + s.blend + "|" + s.lineWidth);
                for (Map.Entry<String, String> e : s.fields.entrySet()) {
                    w.println("field=" + esc(e.getKey()) + "=" + esc(e.getValue()));
                }
                for (Pen p : s.pens) {
                    w.println("pen=" + p.kind + " " + p.t + " " + p.x + " " + p.y + " " + p.p + " " + p.type);
                }
            }
            for (Still s : c.stills) {
                w.println("still=" + esc(s.brush) + "|" + s.color + "|" + s.alpha + "|" + s.style + "|" + s.blend + "|" + s.lineWidth
                        + "|" + pathText(s.path));
                if (s.shading != 0 || s.travel > 0) {
                    w.println("stillshade=" + s.shading + " " + s.shadeDepth + " " + s.travel);   // the still above (older Kinseams skip it)
                }
            }
        } finally {
            w.close();
        }
        if (w.checkError()) {
            throw new IOException("Could not write " + fileFor(c.name));
        }
    }

    static AlcClip load(String name) throws IOException {
        File f = fileFor(name);
        if (!f.isFile()) {
            throw new IOException("No clip called " + safe(name));
        }
        AlcClip c = new AlcClip();
        c.name = safe(name);
        BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
        try {
            Stroke s = null;
            String line;
            while ((line = r.readLine()) != null) {
                int eq = line.indexOf('=');
                if (line.startsWith("#") || eq < 0) {
                    continue;
                }
                String k = line.substring(0, eq), v = line.substring(eq + 1);
                try {
                    if (k.equals("name")) {
                        // the file's name is the clip's name (a copied or renamed file keeps its old line)
                    } else if (k.equals("size")) {
                        String[] p = v.trim().split(" ");
                        c.w = Float.parseFloat(p[0]);
                        c.h = Float.parseFloat(p[1]);
                    } else if (k.equals("stroke")) {
                        String[] p = v.split("\\|", -1);
                        s = new Stroke();
                        s.brush = unesc(p[0]);
                        s.color = Integer.parseInt(p[1]);
                        s.alpha = Integer.parseInt(p[2]);
                        s.style = Integer.parseInt(p[3]);
                        s.blend = Integer.parseInt(p[4]);
                        s.lineWidth = Float.parseFloat(p[5]);
                        c.strokes.add(s);
                    } else if (k.equals("field") && s != null) {
                        int e2 = v.indexOf('=');
                        if (e2 > 0) {
                            s.fields.put(unesc(v.substring(0, e2)), unesc(v.substring(e2 + 1)));
                        }
                    } else if (k.equals("pen") && s != null) {
                        String[] p = v.trim().split(" ");
                        s.pens.add(new Pen(p[0].charAt(0), Long.parseLong(p[1]), Float.parseFloat(p[2]), Float.parseFloat(p[3]),
                                Float.parseFloat(p[4]), Integer.parseInt(p[5])));
                    } else if (k.equals("stillshade") && !c.stills.isEmpty()) {
                        String[] p = v.trim().split(" ");
                        Still st = c.stills.get(c.stills.size() - 1);
                        st.shading = Integer.parseInt(p[0]);
                        st.shadeDepth = Float.parseFloat(p[1]);
                        st.travel = Float.parseFloat(p[2]);
                    } else if (k.equals("still")) {
                        String[] p = v.split("\\|", 7);
                        Still st = new Still();
                        st.brush = unesc(p[0]);
                        st.color = Integer.parseInt(p[1]);
                        st.alpha = Integer.parseInt(p[2]);
                        st.style = Integer.parseInt(p[3]);
                        st.blend = Integer.parseInt(p[4]);
                        st.lineWidth = Float.parseFloat(p[5]);
                        st.path = parsePath(p[6]);
                        c.stills.add(st);
                    }
                } catch (RuntimeException bad) {
                    // a damaged line: skip it, keep the rest of the clip
                }
            }
        } finally {
            r.close();
        }
        return c;
    }

    /** Text keeps one value per line: \, |, = and line breaks are escaped */
    private static String esc(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            switch (ch) {
                case '\\':
                    b.append("\\\\");
                    break;
                case '|':
                    b.append("\\p");
                    break;
                case '=':
                    b.append("\\e");
                    break;
                case '\n':
                    b.append("\\n");
                    break;
                case '\r':
                    b.append("\\r");
                    break;
                default:
                    b.append(ch);
            }
        }
        return b.toString();
    }

    private static String unesc(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                b.append(n == 'p' ? '|' : n == 'e' ? '=' : n == 'n' ? '\n' : n == 'r' ? '\r' : n);
            } else {
                b.append(ch);
            }
        }
        return b.toString();
    }

    // ---------------------------------------------------------------- paths as text

    static String pathText(GeneralPath p) {
        StringBuilder b = new StringBuilder();
        if (p == null) {
            return "";
        }
        float[] c = new float[6];
        for (PathIterator it = p.getPathIterator(null); !it.isDone(); it.next()) {
            int t = it.currentSegment(c);
            int n;
            switch (t) {
                case PathIterator.SEG_MOVETO:
                    b.append('M');
                    n = 2;
                    break;
                case PathIterator.SEG_LINETO:
                    b.append('L');
                    n = 2;
                    break;
                case PathIterator.SEG_QUADTO:
                    b.append('Q');
                    n = 4;
                    break;
                case PathIterator.SEG_CUBICTO:
                    b.append('C');
                    n = 6;
                    break;
                default:
                    b.append('Z');
                    n = 0;
            }
            for (int i = 0; i < n; i++) {
                b.append(' ').append(c[i]);
            }
            b.append(' ');
        }
        return b.toString().trim();
    }

    static GeneralPath parsePath(String s) {
        GeneralPath p = new GeneralPath();
        String[] t = s.trim().split("\\s+");
        int i = 0;
        while (i < t.length) {
            String op = t[i++];
            if (op.length() == 0) {
                continue;
            }
            switch (op.charAt(0)) {
                case 'M':
                    p.moveTo(f(t[i]), f(t[i + 1]));
                    i += 2;
                    break;
                case 'L':
                    p.lineTo(f(t[i]), f(t[i + 1]));
                    i += 2;
                    break;
                case 'Q':
                    p.quadTo(f(t[i]), f(t[i + 1]), f(t[i + 2]), f(t[i + 3]));
                    i += 4;
                    break;
                case 'C':
                    p.curveTo(f(t[i]), f(t[i + 1]), f(t[i + 2]), f(t[i + 3]), f(t[i + 4]), f(t[i + 5]));
                    i += 6;
                    break;
                case 'Z':
                    p.closePath();
                    break;
                default:
                    return p;
            }
        }
        return p;
    }

    private static float f(String s) {
        return Float.parseFloat(s);
    }

    // ---------------------------------------------------------------- timing

    /** Stroke start times with every gap longer than max cut to max (later times move up with it) */
    static long[] squeezePauses(long[] t, long max) {
        long[] out = new long[t.length];
        long cut = 0;
        for (int i = 0; i < t.length; i++) {
            if (i > 0 && t[i] - t[i - 1] > max) {
                cut += t[i] - t[i - 1] - max;
            }
            out[i] = t[i] - cut;
        }
        return out;
    }
}
