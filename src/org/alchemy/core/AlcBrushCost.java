/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Color;
import java.util.HashMap;
import java.util.Map;

/**
 * Kinseam brush cost meter: how heavy each brush is to draw live.
 * <p>
 * Every brush starts with an estimate measured on a modest 2-core computer with no
 * graphics card help. Once you have used a brush, the meter shows what it actually
 * costs on this computer: the time a frame takes to draw while it is the brush in use,
 * against the time one frame has at the current frame rate cap.
 */
public final class AlcBrushCost {

    public static final int LIGHT = 0, MEDIUM = 1, HEAVY = 2;
    private static final String[] WORDS = {"light", "medium", "heavy"};
    private static final Color[] COLORS = {AlcTheme.JADE, AlcTheme.GOLD, AlcTheme.CINNABAR};

    /** Estimates: frame time with four strokes, 2-core laptop-class machine (Kinseam benchmark, Dec 2026) */
    private static final Map<String, Integer> ESTIMATE = new HashMap<String, Integer>();

    static {
        for (String s : new String[]{"Shapes", "SpeedShapes", "XShapes", "PressureShapes", "ScrawlShapes", "SplatterShapes",
            "DetachShapes", "TypeShapes", "MicShapes", "Kintsugi", "PulseDots", "OscilloscopeRibbon", "PerlinFlow",
            "HarmonicStipple", "CircuitTrace", "TransientStamp", "MidiBrush", "SpinShapes", "VoronoiShatter",
            "ParticleBurst", "Glitter", "GradientTrail"}) {
            ESTIMATE.put(s, LIGHT);
        }
        for (String s : new String[]{"VoronoiWeave", "ChristmasLights", "FrequencyComb", "HarmonicSmoke", "SmokeDrift"}) {
            ESTIMATE.put(s, MEDIUM);
        }
        for (String s : new String[]{"Lightning", "FlowField", "StormClouds", "InkBleed", "RibbonShapes"}) {
            ESTIMATE.put(s, HEAVY);
        }
    }

    /** Measured on this computer: smoothed draw time while the brush is in use, ms */
    private static final Map<String, float[]> MEASURED = new HashMap<String, float[]>();

    private AlcBrushCost() {
    }

    private static String key(AlcModule m) {
        return m.getClass().getSimpleName();
    }

    /** A frame was drawn while this brush was in use */
    static synchronized void record(AlcModule m, float ms) {
        if (m == null) {
            return;
        }
        if (m.getClass().getSimpleName().equals("BrushLab") && AlcRecipes.current() != null) {
            put(recipeKey(AlcRecipes.current()), ms);   // each Brush Lab brush measured on its own
        }
        put(key(m), ms);
    }

    /** the key a Brush Lab brush's own reading is kept under */
    static String recipeKey(String brush) {
        return "BrushLab/" + brush;
    }

    /** a Brush Lab brush's cost measured here (LIGHT, MEDIUM, HEAVY), or -1 if not drawn enough yet */
    public static synchronized int recipeLevel(String brush) {
        float[] v = MEASURED.get(recipeKey(brush));
        if (v == null || v[1] < 30) {
            return -1;
        }
        return levelOf(v[0]);
    }

    public static synchronized float recipeMeasured(String brush) {
        float[] v = MEASURED.get(recipeKey(brush));
        return v != null && v[1] >= 30 ? v[0] : -1;
    }

    static Color colorOf(int level) {
        return COLORS[Math.max(0, Math.min(2, level))];
    }

    private static int levelOf(float ms) {
        float period = 1000f / Math.max(10, Alchemy.canvas != null ? Alchemy.canvas.getMaxFps() : 60);
        return ms > period * 0.6f ? HEAVY : ms > period * 0.3f ? MEDIUM : LIGHT;
    }

    private static void put(String k, float ms) {
        float[] v = MEASURED.get(k);
        if (v == null) {
            MEASURED.put(k, new float[]{ms, 1});
        } else {
            v[0] = v[0] * 0.95f + ms * 0.05f;
            v[1]++;
        }
    }

    /** Measured ms per frame here, or -1 if not used enough yet */
    public static synchronized float measured(AlcModule m) {
        float[] v = m == null ? null : MEASURED.get(key(m));
        return v != null && v[1] >= 30 ? v[0] : -1;
    }

    /** LIGHT, MEDIUM or HEAVY: from this computer if measured, otherwise the estimate */
    public static int level(AlcModule m) {
        float ms = measured(m);
        if (ms >= 0) {
            float period = 1000f / Math.max(10, Alchemy.canvas != null ? Alchemy.canvas.getMaxFps() : 60);
            return ms > period * 0.6f ? HEAVY : ms > period * 0.3f ? MEDIUM : LIGHT;
        }
        Integer e = m == null ? null : ESTIMATE.get(key(m));
        return e == null ? LIGHT : e;
    }

    public static Color color(AlcModule m) {
        return COLORS[level(m)];
    }

    /** One line for the brush's tooltip */
    public static String describe(AlcModule m) {
        float ms = measured(m);
        if (ms >= 0) {
            return String.format("Cost here: %s (about %.1f ms a frame)", WORDS[level(m)], ms);
        }
        Integer e = ESTIMATE.get(key(m));
        return "Cost on a modest laptop: " + WORDS[e == null ? LIGHT : e];
    }
}
