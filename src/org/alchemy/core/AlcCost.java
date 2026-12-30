/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.geom.PathIterator;
import java.awt.geom.Rectangle2D;
import java.util.prefs.Preferences;

/**
 * Kinseam: what a shape costs to draw while it moves (a shape that has stopped changing is
 * cached by the canvas and costs almost nothing). The units are turned into milliseconds
 * with a factor learnt from this computer's own live frames.
 */
final class AlcCost {

    /** the frame budget at 60 FPS, in ms */
    static final float FRAME_MS = 16.7f;
    /** levels: strokes that fill a 60 FPS frame */
    static final int LIGHT = 60, MEDIUM = 20, HEAVY = 8;
    /** a stroke that settles within this many seconds is one level lighter (it is cached at once) */
    static final float QUICK_SETTLE = 1f;
    /** the factor before any show has been seen (ms per unit) */
    static final float START_MS_PER_UNIT = 0.0001f;
    private static final Preferences PREFS = Preferences.userRoot().node("org/alchemy/cost");
    private static float msPerUnit = PREFS.getFloat("msPerUnit", START_MS_PER_UNIT);
    private static int learnt;

    private AlcCost() {
    }

    /** px of filled area per unit */
    private static final float AREA_PX = 400f;

    /** the parts of a shape's cost, for explaining it */
    static final String[] PARTS = {"edges", "filled area", "see-through", "texture or gradient", "outline"};
    static final int EDGES = 0, AREA = 1, SEE_THROUGH = 2, PAINT = 3, OUTLINE = 4;

    /** The work units of drawing one shape once */
    static float units(AlcShape s) {
        float u = 0;
        for (float f : breakdown(s)) {
            u += f;
        }
        return u;
    }

    /** The work units of drawing one shape once, by part (PARTS) */
    static float[] breakdown(AlcShape s) {
        return breakdown(s, s != null && onCard(s));
    }

    /** is this shape drawn on the graphics card now (not when the card is off, failed, or its blend sends the frame to the processor) */
    static boolean onCard(AlcShape s) {
        return AlcGpu.isActive() && !leavesCard(s.blend, effectsOrSeeThrough());
    }

    /**
     * Gradients, against a solid flat fill (measured: Java2D, a 600x400 fill): on the processor 3x
     * solid and 6.4x see-through; on the graphics card a mode of the shader that draws flat colour.
     */
    static final float GRADIENT_CPU = 3f, GRADIENT_CPU_SEE_THROUGH = 6.4f, GRADIENT_CARD = 1.02f;

    static float[] breakdown(AlcShape s, boolean onCard) {
        float[] out = new float[PARTS.length];
        if (s == null || !s.hasPath() || s.getAlpha() <= 0 || s.getStyle() == AlcConstants.STYLE_CLIP) {
            return out;
        }
        int segments = 0;
        float[] c = new float[6];
        AlcInk ink = s.getInk();   // (the new engine: weighed by its points, without building its outline)
        if (ink != null) {
            segments = ink.segments();
        }
        for (PathIterator it = ink != null ? null : s.getPath().getPathIterator(null); it != null && !it.isDone(); it.next()) {
            int t = it.currentSegment(c);
            segments += t == PathIterator.SEG_CUBICTO ? 4 : t == PathIterator.SEG_QUADTO ? 3 : 1;
        }
        Rectangle2D b = ink != null ? ink.bounds() : s.getPath().getBounds2D();
        double w = Math.min(1920, b.getWidth()), h = Math.min(1080, b.getHeight());
        out[EDGES] = segments;
        int style = s.getStyle();
        if (style != AlcConstants.STYLE_STROKE) {
            float area = (float) (w * h) / AREA_PX;
            float paint = 1f;
            boolean gradient = false;
            if (s.getGrain() != null || s.getTexturePaint() != null) {
                paint = 3f;          // a texture tile, tinted and laid over the area
            } else if (s.getGradientPaint() != null) {
                gradient = true;
                paint = onCard ? GRADIENT_CARD : GRADIENT_CPU;
            }
            out[AREA] = area;
            out[PAINT] = area * (paint - 1);
            if (s.getAlpha() < 255) {
                if (gradient && !onCard) {
                    // the measured see-through gradient, beyond its solid cost, is the blending's
                    out[SEE_THROUGH] = area * (GRADIENT_CPU_SEE_THROUGH - GRADIENT_CPU);
                } else {
                    out[SEE_THROUGH] = area * paint * 0.6f;   // blended with everything under it
                }
            }
        }
        if (style == AlcConstants.STYLE_STROKE || style == AlcConstants.STYLE_BOTH) {
            float lw = Math.max(1f, s.getLineWidth());
            out[OUTLINE] = segments * 2 + (float) (w + h) * 2 * lw / AREA_PX;
        }
        return out;
    }

    /** effects on, or a see-through background: Multiply leaves the card then */
    static boolean effectsOrSeeThrough() {
        return AlcGpuFx.active() || (Alchemy.window != null && Alchemy.window.isTransparent());
    }

    /** Does this blend send the whole frame to the processor (AlcGpu draws only these on the card)? */
    static boolean leavesCard(int blend, boolean effectsOrSeeThrough) {
        if (!AlcBlend.onCard(blend)) {
            return true;
        }
        return blend == AlcConstants.BLEND_MULTIPLY && effectsOrSeeThrough;
    }

    /**
     * Drawing on the new engine, ms: so much for every shape, and so much for a unit of the shapes it gets as outlines (a line it draws
     * from the pen's points costs next to nothing more, however long). Fitted by hand to 60 strokes each of Wisp, Frost, Silk Ribbon, Moire,
     * Tessellation and Neon Lines at 1920x1080 on an RTX 5090 with an i7-14700KF (kinseam-dev/release-61/inkcost.py): within a third
     * of each. The brush's own work comes on top: the probe times it.
     */
    static final float INK_SHAPE_MS = 0.00016f, INK_UNIT_MS = 0.000002f;

    static float inkMs(float outlineUnits, int shapes) {
        return outlineUnits * INK_UNIT_MS + shapes * INK_SHAPE_MS;
    }

    /** how many moving strokes like this fill a 60 FPS frame */
    static int strokesPerFrame(float msPerMovingStroke) {
        if (msPerMovingStroke <= 0) {
            return Integer.MAX_VALUE;
        }
        return Math.round(FRAME_MS / msPerMovingStroke);
    }

    static String level(float strokesPerFrame, float settleSeconds, boolean leavesCard) {
        if (leavesCard) {
            return "Very heavy";
        }
        String[] names = {"Light", "Medium", "Heavy", "Very heavy"};
        int i = strokesPerFrame >= LIGHT ? 0 : strokesPerFrame >= MEDIUM ? 1 : strokesPerFrame >= HEAVY ? 2 : 3;
        if (settleSeconds <= QUICK_SETTLE && i > 0) {
            i--;   // still at once: it costs only while it is drawn and cached
        }
        return names[i];
    }

    /** ms per unit on this computer */
    static float msPerUnit() {
        return msPerUnit;
    }

    /**
     * ms per unit for the frames drawn now: the moving strokes can't have taken longer than the whole picture did.
     * (The new engine draws many lines far quicker than the learnt factor says.)
     */
    static float msPerUnitNow(float totalUnits, float msPerRender) {
        return totalUnits > 0 && msPerRender > 0 ? Math.min(msPerUnit, msPerRender / totalUnits) : msPerUnit;
    }

    /** the last frame learnt from: units moving and its time */
    private static float lastUnits = -1, lastMs;

    /**
     * a live frame took frameMs with units of moving work: learn this computer's factor, the cost per
     * unit. A frame also costs a fixed part (effects, Spout, the cached picture) that is nearly the same
     * from one sample to the next (they are 10 frames apart), so the factor is learnt from the change in
     * frame time over the change in units, when enough changed to show it. A jump in the fixed part alone
     * (effects switched on) changes no units and teaches nothing.
     */
    static synchronized void learn(float frameMs, float units) {
        if (AlcInk.wanted()) {
            return;   // the new engine draws far quicker: its frames would spoil the figure for the others
        }
        if (frameMs <= 0 || Float.isNaN(frameMs) || Float.isNaN(units) || units < 0) {
            return;
        }
        float du = units - lastUnits, df = frameMs - lastMs;
        boolean first = lastUnits < 0;
        lastUnits = units;
        lastMs = frameMs;
        if (first || Math.abs(du) * msPerUnit < 0.5f || Math.abs(du) < 0.25f * Math.max(units, units - du)) {
            return;   // too little changed: frame-to-frame jitter would drown it
        }
        float k = Math.max(START_MS_PER_UNIT / 50, Math.min(START_MS_PER_UNIT * 50, df / du));
        msPerUnit += (k - msPerUnit) * 0.05f;
        if (++learnt % 600 == 0) {
            PREFS.putFloat("msPerUnit", msPerUnit);
        }
    }
}
