/*
 * Kinseam - Ghosts: the Chromatic Aberration affect's maths, shared by the affect and Brush Lab's
 * Life section. Two coloured copies of a shape pull apart along a turning direction: further with the
 * music's level, a kick further on each snare; their colours follow the pitch, or are red and cyan.
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Color;

public final class AlcGhosts {

    private float amount, snapBump, hue = 0.5f;
    private int lastSnare;
    private boolean heard;

    /** a frame of music: dt in seconds; the level 0..1, the snare count, and the pitch (confidence, 0..1) */
    public void hear(float dt, float level, int snareCount, float pitchConfidence, float pitch) {
        if (!heard) {
            heard = true;
            lastSnare = snareCount;   // the snares before now aren't a hit
        } else if (snareCount != lastSnare) {
            lastSnare = snareCount;
            snapBump = 1f;
        }
        snapBump *= (float) Math.exp(-dt * 8);
        float k = 1f - (float) Math.exp(-dt * 12);
        amount += (level - amount) * k;
        if (pitchConfidence > 0.5f) {
            hue += (pitch - hue) * (1f - (float) Math.exp(-dt * 4));
        }
    }

    /** how far each copy sits from its shape now, px: Split with the level, Snap on the snares */
    public float distance(float split, float snap) {
        return split * (0.15f + amount) + snap * 0.6f * snapBump;
    }

    /** the direction after dt seconds of turning at Turn (0..100), radians */
    public static float turn(float angle, float dt, float turn) {
        return angle + dt * (turn / 100f) * 1.5f;
    }

    /** the two copies' colours: with Pitch, the pitch's hue and its opposite; otherwise red and cyan */
    public Color[] colours(boolean pitch) {
        if (pitch) {
            return new Color[]{Color.getHSBColor(hue, 0.9f, 1f), Color.getHSBColor(hue + 0.5f, 0.9f, 1f)};
        }
        return new Color[]{new Color(255, 30, 40), new Color(0, 230, 255)};
    }

    /** a copy's alpha: Fringe % of its shape's alpha now (at least 1 while the shape shows) */
    public static int alpha(int shapeAlpha, float fringe) {
        return shapeAlpha <= 0 ? 0 : Math.max(1, Math.round(shapeAlpha * fringe / 100f));
    }

    public void reset() {
        amount = 0;
        snapBump = 0;
        heard = false;
    }
}
