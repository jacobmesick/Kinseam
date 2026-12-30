/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Kinseam living SVG: a drawing as it was made. Every stroke keeps the pen's moves (place, pressure, tilt,
 * time), the brush with all its settings, its colours and its random seed, so any Kinseam can draw it again
 * and have it react to the music playing there. The audio is never part of it.
 * Kept as text inside an ordinary SVG (AlcLiving puts it there and reads it back).
 */
final class AlcLivingDrawing {

    /** Raised only when an older Kinseam could no longer read the file; lines it doesn't know are skipped */
    static final int VERSION = 1;
    private static final int MAX_POINTS = 4000000;

    /** What a drawing is made of, from the bottom of the canvas up: a Stroke, or a Still */
    interface Item {
    }

    /** One pen-down to pen-up of one brush */
    static final class Stroke implements Item {

        /** numbers kept for each pen event: x, y, pressure, tilt x, tilt y, attack */
        static final int WIDE = 6;
        String brush = "";
        /** the brush's plain settings (AlcPreviewSandbox.snapshot) */
        final Map<String, String> fields = new LinkedHashMap<String, String>();
        /** a Brush Lab brush: the whole recipe, and the seed everything it does by chance follows from (null: not one) */
        String recipe;
        Long seed;
        int color = 0xff000000, color2 = 0xffffffff, alpha = 255, style, blend;
        float lineWidth = 1;
        /** the palette strip, and the artist's own palettes the recipe asks for by name */
        final List<Integer> strip = new ArrayList<Integer>();
        final Map<String, String> palettes = new LinkedHashMap<String, String>();
        /** the canvas it was drawn on */
        int w, h;
        /** when it began, ms (of the clock while drawing; from the drawing's start in a file) */
        long start;
        /** when the stroke limit took it off the canvas, on the same clock (-1: it is still there) */
        long gone = -1;
        /** affects that were on (they aren't played again) */
        String affects = "";
        /** it can't be drawn again by itself (a tap that filled what other strokes enclosed): its shapes are kept instead */
        boolean stillOnly;
        /** Freeze stopped it: a saved canvas keeps it as it is, and it comes back still */
        boolean held;
        /** from the canvas it was drawn on to where it stands now */
        AffineTransform place = new AffineTransform();
        /** Mirror's copies, on the canvas it stands on (null: none) */
        AffineTransform[] mirror;
        /** the puppet's part it is drawn on (AlcPuppet.Node.uid), or null; its points are where they are with the part at rest */
        String part;
        /** from where it was drawn to its place on its part, when that is the reverse of it on another part (null: the same) */
        transient AffineTransform turn;
        /** Symmetry: the part on the other side, which has the reverse of it, and from its place on this part to the one there */
        transient String twin;
        transient AffineTransform twinBy;
        transient AffineTransform twinCarry, twinOn;
        transient float twinShow = 1, twinInk;
        /** where its part puts it now, how much it shows, and what that was worked out from (AlcPuppets) */
        transient AffineTransform carry, on;
        transient float show = 1, ink;
        transient long carryFrame = -1;
        private transient Point2D.Float middle;
        private transient int middleOf = -1;

        /** the middle of the stroke as drawn, or null if that isn't known */
        Point2D.Float middle() {
            if (middleOf != n && n > 0) {
                float x0 = Float.MAX_VALUE, y0 = x0, x1 = -x0, y1 = -x0;
                for (int i = 0; i < n; i++) {
                    x0 = Math.min(x0, at(i, 0));
                    x1 = Math.max(x1, at(i, 0));
                    y0 = Math.min(y0, at(i, 1));
                    y1 = Math.max(y1, at(i, 1));
                }
                middle = new Point2D.Float((x0 + x1) / 2, (y0 + y1) / 2);
                place.transform(middle, middle);
                middleOf = n;
            }
            return middle;
        }

        /** a stroke whose drawing isn't known: this shape's middle */
        void middle(java.awt.geom.Rectangle2D b) {
            middle = new Point2D.Float((float) b.getCenterX(), (float) b.getCenterY());
        }

        /** its shapes as saved, for a Kinseam without this brush */
        final List<Still> stills = new ArrayList<Still>();

        int n;
        char[] kind = new char[32];
        byte[] type = new byte[32];
        int[] t = new int[32];
        float[] v = new float[32 * WIDE];

        /** sliders turned while it was drawn: after which event, the pin's id, where to */
        final List<Object[]> turns = new ArrayList<Object[]>();
        private transient Map<String, Float> stood;

        /** a slider that this stroke follows as it is drawn stands here now */
        void turned(String pin, float v) {
            if (stood == null) {
                stood = new java.util.HashMap<String, Float>();
            }
            Float was = stood.put(pin, v);
            if (was != null && was != v && n > 0) {   // (where it stood first is in the recipe)
                turns.add(new Object[]{n - 1, pin, v});
            }
        }

        void add(char k, long at, float x, float y, float p, int penType, float tiltX, float tiltY, float attack) {
            if (n == kind.length) {
                int m = n * 2;
                kind = java.util.Arrays.copyOf(kind, m);
                type = java.util.Arrays.copyOf(type, m);
                t = java.util.Arrays.copyOf(t, m);
                v = java.util.Arrays.copyOf(v, m * WIDE);
            }
            kind[n] = k;
            type[n] = (byte) penType;
            t[n] = (int) at;
            int i = n++ * WIDE;
            v[i] = x;
            v[i + 1] = y;
            v[i + 2] = p;
            v[i + 3] = tiltX;
            v[i + 4] = tiltY;
            v[i + 5] = attack;
        }

        float at(int i, int what) {
            return v[i * WIDE + what];
        }

        /** ms from pen-down to its last event */
        int length() {
            return n == 0 ? 0 : t[n - 1];
        }
    }

    /** A finished shape: what a stroke without a recording is kept as */
    static final class Still implements Item {

        String brush = "";
        GeneralPath path;
        int color = 0xff000000, alpha = 255, style, blend;
        float lineWidth = 1;
        int shading;
        float shadeDepth = 0.5f, travel;
        /** a gradient: x1 y1 x2 y2 and its two colours, or null */
        float[] gradient;
        int g1, g2;
        boolean cyclic;
        AffineTransform[] mirror;
        /** the puppet's part it is on, or null */
        String part;
    }

    /** shape files and grain pictures the brushes use, by name: another computer may not have them */
    final Map<String, List<GeneralPath>> stamps = new LinkedHashMap<String, List<GeneralPath>>();
    final Map<String, float[]> grains = new LinkedHashMap<String, float[]>();
    int w, h, background = 0xffffffff;
    /** the puppet its strokes are drawn on, as AlcPuppet writes it, or null */
    String puppet;
    final List<Item> items = new ArrayList<Item>();

    List<Stroke> strokes() {
        List<Stroke> l = new ArrayList<Stroke>();
        for (Item i : items) {
            if (i instanceof Stroke) {
                l.add((Stroke) i);
            }
        }
        return l;
    }

    // ---------------------------------------------------------------- text

    String write() {
        long first = Long.MAX_VALUE;
        for (Stroke s : strokes()) {
            first = Math.min(first, s.start);
        }
        StringBuilder b = new StringBuilder();
        line(b, "version", String.valueOf(VERSION));
        line(b, "canvas", w + " " + h + " " + Integer.toHexString(background));
        if (puppet != null) {
            line(b, "puppet", AlcClip.esc(puppet));
        }
        for (Map.Entry<String, List<GeneralPath>> e : stamps.entrySet()) {
            for (GeneralPath p : e.getValue()) {
                line(b, "stamp", AlcClip.esc(e.getKey()) + "|" + AlcClip.pathText(p));
            }
        }
        for (Map.Entry<String, float[]> e : grains.entrySet()) {
            byte[] g = new byte[e.getValue().length];
            for (int i = 0; i < g.length; i++) {
                g[i] = (byte) Math.round(e.getValue()[i] * 255);
            }
            line(b, "grain", AlcClip.esc(e.getKey()) + "|" + java.util.Base64.getEncoder().encodeToString(g));
        }
        String fields = "", recipe = "";   // said again only when they change: most strokes share them
        for (Item it : items) {
            if (it instanceof Still) {
                write(b, "still", (Still) it);
                continue;
            }
            Stroke s = (Stroke) it;
            line(b, "stroke", AlcClip.esc(s.brush));
            line(b, "ink", Integer.toHexString(s.color) + " " + Integer.toHexString(s.color2) + " " + s.alpha + " " + s.style + " " + s.blend
                    + " " + s.lineWidth);
            line(b, "on", s.w + " " + s.h + " " + (s.start - first));
            if (s.part != null) {
                line(b, "part", s.part);
            }
            if (s.gone >= 0) {
                line(b, "gone", String.valueOf(Math.max(0, s.gone - first)));
            }
            if (!s.place.isIdentity()) {
                line(b, "place", matrix(s.place));
            }
            mirrors(b, "mirror", s.mirror);
            StringBuilder f = new StringBuilder();
            for (Map.Entry<String, String> e : s.fields.entrySet()) {
                line(f, "field", AlcClip.esc(e.getKey()) + "=" + AlcClip.esc(e.getValue()));
            }
            if (fields.contentEquals(f) && f.length() > 0) {
                line(b, "fields", "same");
            } else {
                b.append(fields = f.toString());
            }
            if (s.seed != null) {
                line(b, "seed", String.valueOf(s.seed));
            }
            if (s.recipe != null) {
                line(b, "recipe", s.recipe.equals(recipe) ? "" : AlcClip.esc(recipe = s.recipe));   // empty: the one before
            }
            for (Map.Entry<String, String> e : s.palettes.entrySet()) {
                line(b, "palette", AlcClip.esc(e.getKey()) + "=" + e.getValue());
            }
            if (!s.strip.isEmpty()) {
                StringBuilder c = new StringBuilder();
                for (int rgb : s.strip) {
                    c.append(c.length() == 0 ? "" : " ").append(Integer.toHexString(rgb));
                }
                line(b, "strip", c.toString());
            }
            if (s.affects.length() > 0) {
                line(b, "affects", AlcClip.esc(s.affects));
            }
            for (int i = 0, q = 0; i < s.n; i++) {
                for (; q < s.turns.size() && (Integer) s.turns.get(q)[0] <= i; q++) {
                    line(b, "turn", s.turns.get(q)[2] + " " + AlcClip.esc((String) s.turns.get(q)[1]));   // before the event it came with
                }
                b.append("pen=").append(s.kind[i]).append(' ').append(s.t[i]).append(' ').append(num(s.at(i, 0))).append(' ')
                        .append(num(s.at(i, 1))).append(' ').append(s.at(i, 2)).append(' ').append(s.type[i]);
                if (s.at(i, 3) != 0 || s.at(i, 4) != 0 || s.at(i, 5) >= 0) {
                    b.append(' ').append(s.at(i, 3)).append(' ').append(s.at(i, 4)).append(' ').append(s.at(i, 5));
                }
                b.append('\n');
            }
            for (Still st : s.stills) {
                write(b, "own", st);
            }
        }
        return b.toString();
    }

    private static void write(StringBuilder b, String key, Still s) {
        line(b, key, AlcClip.esc(s.brush) + "|" + s.color + "|" + s.alpha + "|" + s.style + "|" + s.blend + "|" + s.lineWidth + "|"
                + s.shading + "|" + s.shadeDepth + "|" + s.travel + "|" + pathText(s.path));
        if (s.gradient != null) {
            line(b, "gradient", s.gradient[0] + " " + s.gradient[1] + " " + s.gradient[2] + " " + s.gradient[3] + " " + s.g1 + " " + s.g2
                    + " " + s.cyclic);
        }
        mirrors(b, "stillmirror", s.mirror);
        if (s.part != null) {
            line(b, "part", s.part);
        }
    }

    private static void line(StringBuilder b, String key, String value) {
        b.append(key).append('=').append(value).append('\n');
    }

    /** two decimals are finer than any screen: the file stays small */
    private static String num(float f) {
        float r = Math.round(f * 100) / 100f;
        return r == (int) r ? String.valueOf((int) r) : String.valueOf(r);
    }

    private static String pathText(GeneralPath p) {
        StringBuilder b = new StringBuilder();
        for (String t : AlcClip.pathText(p).split(" ")) {
            if (b.length() > 0) {
                b.append(' ');
            }
            b.append(t.length() == 0 || Character.isLetter(t.charAt(0)) ? t : num(Float.parseFloat(t)));
        }
        return b.toString();
    }

    static String matrix(AffineTransform a) {
        double[] m = new double[6];
        a.getMatrix(m);
        StringBuilder b = new StringBuilder();
        for (double d : m) {
            b.append(b.length() == 0 ? "" : " ").append(d);
        }
        return b.toString();
    }

    static AffineTransform matrix(String s) {
        String[] p = s.trim().split(" ");
        double[] m = new double[6];
        for (int i = 0; i < 6; i++) {
            m[i] = Double.parseDouble(p[i]);
            if (Double.isNaN(m[i]) || Double.isInfinite(m[i])) {
                throw new NumberFormatException("not a place");
            }
        }
        return new AffineTransform(m);
    }

    private static void mirrors(StringBuilder b, String key, AffineTransform[] m) {
        if (m != null) {
            for (AffineTransform a : m) {
                line(b, key, matrix(a));
            }
        }
    }

    private static AffineTransform[] plus(AffineTransform[] m, AffineTransform a) {
        AffineTransform[] out = m == null ? new AffineTransform[1] : java.util.Arrays.copyOf(m, m.length + 1);
        out[out.length - 1] = a;
        return out;
    }

    private static int hex(String s) {
        return (int) Long.parseLong(s, 16);
    }

    /** Damaged or unknown lines are skipped; what can be read is kept */
    static AlcLivingDrawing read(String text) throws IOException {
        AlcLivingDrawing d = new AlcLivingDrawing();
        BufferedReader r = new BufferedReader(new StringReader(text));
        Stroke s = null;
        Still still = null;
        Map<String, String> fields = new LinkedHashMap<String, String>();
        String recipe = null, line;
        int points = 0;
        while ((line = r.readLine()) != null) {
            int eq = line.indexOf('=');
            if (eq < 0) {
                continue;
            }
            String k = line.substring(0, eq), v = line.substring(eq + 1);
            try {
                if (k.equals("version")) {
                    if (Integer.parseInt(v.trim()) > VERSION) {
                        throw new IOException("made by a newer Kinseam");
                    }
                } else if (k.equals("canvas")) {
                    String[] p = v.split(" ");
                    d.w = size(p[0]);
                    d.h = size(p[1]);
                    d.background = hex(p[2]);
                } else if (k.equals("puppet")) {
                    d.puppet = AlcClip.unesc(v);
                } else if (k.equals("part") && still != null) {
                    still.part = v;
                } else if (k.equals("stamp") || k.equals("grain")) {
                    int bar = v.lastIndexOf('|');
                    String name = AlcClip.unesc(v.substring(0, bar));
                    if (k.equals("stamp")) {
                        if (!d.stamps.containsKey(name)) {
                            d.stamps.put(name, new ArrayList<GeneralPath>());
                        }
                        d.stamps.get(name).add(AlcClip.parsePath(v.substring(bar + 1)));
                    } else {
                        byte[] g = java.util.Base64.getDecoder().decode(v.substring(bar + 1));
                        float[] grey = new float[g.length];
                        for (int i = 0; i < g.length; i++) {
                            grey[i] = (g[i] & 255) / 255f;
                        }
                        d.grains.put(name, grey);
                    }
                } else if (k.equals("stroke")) {
                    s = new Stroke();
                    still = null;
                    s.brush = AlcClip.unesc(v);
                    s.w = d.w;
                    s.h = d.h;
                    d.items.add(s);
                } else if (k.equals("still") || k.equals("own") && s != null) {
                    String[] p = v.split("\\|", 10);
                    Still q = new Still();
                    q.brush = AlcClip.unesc(p[0]);
                    q.color = Integer.parseInt(p[1]);
                    q.alpha = Integer.parseInt(p[2]);
                    q.style = Integer.parseInt(p[3]);
                    q.blend = Integer.parseInt(p[4]);
                    q.lineWidth = Float.parseFloat(p[5]);
                    q.shading = Integer.parseInt(p[6]);
                    q.shadeDepth = Float.parseFloat(p[7]);
                    q.travel = Float.parseFloat(p[8]);
                    q.path = AlcClip.parsePath(p[9]);
                    still = q;
                    if (k.equals("own")) {
                        s.stills.add(q);
                    } else {
                        d.items.add(q);
                    }
                } else if (k.equals("gradient") && still != null) {
                    String[] p = v.split(" ");
                    still.g1 = Integer.parseInt(p[4]);
                    still.g2 = Integer.parseInt(p[5]);
                    still.cyclic = Boolean.parseBoolean(p[6]);
                    still.gradient = new float[]{Float.parseFloat(p[0]), Float.parseFloat(p[1]), Float.parseFloat(p[2]), Float.parseFloat(p[3])};
                } else if (k.equals("stillmirror") && still != null) {
                    still.mirror = plus(still.mirror, matrix(v));
                } else if (s == null) {
                    // nothing it could belong to
                } else if (k.equals("ink")) {
                    String[] p = v.split(" ");
                    s.color = hex(p[0]);
                    s.color2 = hex(p[1]);
                    s.alpha = Integer.parseInt(p[2]);
                    s.style = Integer.parseInt(p[3]);
                    s.blend = Integer.parseInt(p[4]);
                    s.lineWidth = Float.parseFloat(p[5]);
                } else if (k.equals("on")) {
                    String[] p = v.split(" ");
                    s.w = size(p[0]);
                    s.h = size(p[1]);
                    s.start = Math.max(0, Long.parseLong(p[2]));
                } else if (k.equals("gone")) {
                    s.gone = Math.max(0, Long.parseLong(v.trim()));
                } else if (k.equals("part")) {
                    s.part = v;
                } else if (k.equals("place")) {
                    s.place = matrix(v);
                } else if (k.equals("mirror")) {
                    s.mirror = plus(s.mirror, matrix(v));
                } else if (k.equals("fields")) {
                    s.fields.putAll(fields);
                } else if (k.equals("field")) {
                    int e = v.indexOf('=');
                    if (s.fields.isEmpty()) {
                        fields = s.fields;
                    }
                    s.fields.put(AlcClip.unesc(v.substring(0, e)), AlcClip.unesc(v.substring(e + 1)));
                } else if (k.equals("seed")) {
                    s.seed = Long.valueOf(v);
                } else if (k.equals("recipe")) {
                    s.recipe = recipe = v.length() == 0 ? recipe : AlcClip.unesc(v);
                } else if (k.equals("palette")) {
                    int e = v.indexOf('=');
                    s.palettes.put(AlcClip.unesc(v.substring(0, e)), v.substring(e + 1));
                } else if (k.equals("strip")) {
                    for (String c : v.split(" ")) {
                        s.strip.add(hex(c));
                    }
                } else if (k.equals("affects")) {
                    s.affects = AlcClip.unesc(v);
                } else if (k.equals("turn")) {
                    int e = v.indexOf(' ');
                    float to = Float.parseFloat(v.substring(0, e));
                    if (s.turns.size() < MAX_POINTS && !Float.isNaN(to)) {
                        s.turns.add(new Object[]{s.n, AlcClip.unesc(v.substring(e + 1)), to});
                    }
                } else if (k.equals("pen")) {
                    if (++points > MAX_POINTS) {
                        throw new IOException("too many pen points");
                    }
                    String[] p = v.split(" ");
                    boolean more = p.length >= 9;
                    s.add(p[0].charAt(0), Long.parseLong(p[1]), Float.parseFloat(p[2]), Float.parseFloat(p[3]), Float.parseFloat(p[4]),
                            Integer.parseInt(p[5]), more ? Float.parseFloat(p[6]) : 0, more ? Float.parseFloat(p[7]) : 0,
                            more ? Float.parseFloat(p[8]) : -1);
                }
            } catch (RuntimeException bad) {
                // a damaged line: skip it, keep the rest of the drawing
            }
        }
        for (int i = d.items.size() - 1; i >= 0; i--) {
            if (d.items.get(i) instanceof Stroke && ((Stroke) d.items.get(i)).n == 0) {
                List<Still> kept = ((Stroke) d.items.remove(i)).stills;   // its pen was lost: its shapes are left
                d.items.addAll(i, kept);
            }
        }
        if (d.w < 1 || d.h < 1) {
            throw new IOException("the recording in it is damaged");
        }
        return d;
    }

    private static int size(String s) {
        int n = Integer.parseInt(s.trim());
        if (n < 1 || n > 32768) {
            throw new NumberFormatException("not a canvas size");
        }
        return n;
    }
}
