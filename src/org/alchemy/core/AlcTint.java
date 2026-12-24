/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - shared stroke tinting (fade, hush)
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Color;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Several things may want to change how a stroke looks at once: Hush greys and dims every
 * stroke, Stroke Budget fades old ones out, and the brush itself may be animating the colour.
 * AlcTint keeps the stroke's own colour and alpha (its "base") and applies the effects on top,
 * so they multiply instead of fighting. If a brush changes the colour itself, that becomes the
 * new base. When nothing is applied any more, the stroke gets its base back exactly.
 * Swing thread only.
 */
public final class AlcTint {

    private static final class T {

        int r, g, b, a;          // base, as drawn (or as the brush last set it)
        int lr, lg, lb, la;      // what we last set
        float fade = 1, grey, dim, flick = 1, wear = 1;
        /** Age colour: how far towards its end colour (er, eg, eb), straight or round the wheel, and its fade */
        float age, ageAlpha = 1;
        int er, eg, eb;
        boolean wheel;
    }
    private static final IdentityHashMap<AlcShape, T> MAP = new IdentityHashMap<AlcShape, T>();

    private AlcTint() {
    }

    /** Stroke Budget and the like: 1 = as drawn, 0 = gone */
    public static void fade(AlcShape s, float f) {
        T t = entry(s);
        t.fade = Math.max(0f, Math.min(1f, f));
        apply(s, t);
    }

    /** Age colour: mix 0..1 of the way to end (null: none), straight or round the colour wheel; alpha 1 = as drawn */
    public static void age(AlcShape s, Color end, float mix, boolean wheel, float alpha) {
        T t = entry(s);
        t.age = end == null ? 0f : Math.max(0f, Math.min(1f, mix));
        if (end != null) {
            t.er = end.getRed();
            t.eg = end.getGreen();
            t.eb = end.getBlue();
        }
        t.wheel = wheel;
        t.ageAlpha = Math.max(0f, Math.min(1f, alpha));
        apply(s, t);
    }

    /** Wear's fade, 1 = as drawn, 0 = gone: its own channel, so Keep's dissolve and Wear multiply */
    public static void wear(AlcShape s, float f) {
        T t = entry(s);
        t.wear = Math.max(0f, Math.min(1f, f));
        apply(s, t);
    }

    /** Breathe's Flicker: 1 = as drawn, 0 = gone (on top of the others) */
    public static void flicker(AlcShape s, float f) {
        T t = entry(s);
        t.flick = Math.max(0f, Math.min(1f, f));
        apply(s, t);
    }

    /** Hush and the like: grey 0..1 (1 = no colour), dim 0..1 (1 = invisible) */
    public static void hush(AlcShape s, float grey, float dim) {
        T t = entry(s);
        t.grey = Math.max(0f, Math.min(1f, grey));
        t.dim = Math.max(0f, Math.min(1f, dim));
        apply(s, t);
    }

    /** Back to the base and forget the stroke */
    public static void release(AlcShape s) {
        T t = MAP.remove(s);
        if (t != null && s.getColor() != null) {
            if (matches(s, t)) {
                s.setColor(new Color(t.r, t.g, t.b));
                s.setAlpha(t.a);
            }
        }
    }

    /** Forget strokes that are no longer on the canvas */
    public static void prune(Map<AlcShape, Boolean> onCanvas) {
        for (AlcShape s : new ArrayList<AlcShape>(MAP.keySet())) {
            if (!onCanvas.containsKey(s)) {
                MAP.remove(s);
            }
        }
    }

    /** The canvas was cleared */
    public static void forgetAll() {
        MAP.clear();
    }

    private static T entry(AlcShape s) {
        T t = MAP.get(s);
        if (t == null) {
            t = new T();
            base(s, t);
            MAP.put(s, t);
        } else if (!matches(s, t)) {
            base(s, t);   // the brush changed it: that is the stroke's look now
        }
        return t;
    }

    private static boolean matches(AlcShape s, T t) {
        Color c = s.getColor();
        return c != null && c.getRed() == t.lr && c.getGreen() == t.lg && c.getBlue() == t.lb && s.getAlpha() == t.la;
    }

    private static void base(AlcShape s, T t) {
        Color c = s.getColor();
        if (c == null) {
            c = Color.WHITE;
        }
        t.r = t.lr = c.getRed();
        t.g = t.lg = c.getGreen();
        t.b = t.lb = c.getBlue();
        t.a = t.la = s.getAlpha();
    }

    private static void apply(AlcShape s, T t) {
        if (s.getColor() == null) {
            return;
        }
        if (t.fade >= 1f && t.grey <= 0f && t.dim <= 0f && t.flick >= 1f && t.wear >= 1f && t.age <= 0f && t.ageAlpha >= 1f) {
            // nothing applied: exactly as drawn
            t.lr = t.r;
            t.lg = t.g;
            t.lb = t.b;
            t.la = t.a;
            s.setColor(new Color(t.r, t.g, t.b));
            s.setAlpha(t.a);
            MAP.remove(s);
            return;
        }
        float cr = t.r, cg = t.g, cb = t.b;
        if (t.age > 0f) {
            if (t.wheel) {
                float[] h0 = Color.RGBtoHSB(t.r, t.g, t.b, null), h1 = Color.RGBtoHSB(t.er, t.eg, t.eb, null);
                float hb = h1[0] < h0[0] ? h1[0] + 1f : h1[0];   // forward round the wheel: red, yellow, green, blue
                float h = h0[0] + (hb - h0[0]) * t.age;
                int rgb = Color.HSBtoRGB(h - (float) Math.floor(h), h0[1] + (h1[1] - h0[1]) * t.age, h0[2] + (h1[2] - h0[2]) * t.age);
                cr = (rgb >> 16) & 255;
                cg = (rgb >> 8) & 255;
                cb = rgb & 255;
            } else {
                cr = t.r + (t.er - t.r) * t.age;
                cg = t.g + (t.eg - t.g) * t.age;
                cb = t.b + (t.eb - t.b) * t.age;
            }
        }
        float lum = 0.3f * cr + 0.59f * cg + 0.11f * cb;
        int r = Math.round(cr + (lum - cr) * t.grey);
        int g = Math.round(cg + (lum - cg) * t.grey);
        int b = Math.round(cb + (lum - cb) * t.grey);
        int a = Math.round(t.a * t.fade * (1f - t.dim) * t.flick * t.wear * t.ageAlpha);
        r = clamp(r);
        g = clamp(g);
        b = clamp(b);
        a = clamp(a);
        s.setColor(new Color(r, g, b));
        s.setAlpha(a);
        t.lr = r;
        t.lg = g;
        t.lb = b;
        t.la = a;
    }

    private static int clamp(int v) {
        return v < 0 ? 0 : (v > 255 ? 255 : v);
    }
}
