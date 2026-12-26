/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - strokes that breathe with the music (Living Pulse, Brush Lab Breathe)
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.geom.AffineTransform;

/**
 * Breathing with the music: strokes grow with the bass (Swell), jump on each kick (Kick), turn
 * with the level (Wobble) and dim on the hats (Flicker), each a little out of step with the
 * others (Stagger, by each stroke's phase 0..1). The audio is smoothed a little so they breathe
 * instead of shivering. The Living Pulse affect keeps one for the canvas, the Brush Lab one for
 * all its Breathe brushes. Settings are in percent (Wobble in degrees), as on their sliders.
 */
public final class AlcBreathe {

    private float bass, level, high, bump, time;
    private int lastKick = Integer.MIN_VALUE;

    /** one frame of the music: dt seconds; the kick count goes up by one each kick */
    public void hear(float dt, float bassNow, float levelNow, float highNow, int kickCount) {
        dt = Math.max(0f, Math.min(0.1f, dt));
        time += dt;
        float k = 1f - (float) Math.exp(-dt * 18);
        bass += (bassNow - bass) * k;
        level += (levelNow - level) * k;
        high += (highNow - high) * k;
        if (lastKick == Integer.MIN_VALUE) {
            lastKick = kickCount;   // the first frame: the kicks so far are not news
        } else if (kickCount != lastKick) {
            lastKick = kickCount;
            bump = 1f;
        }
        bump *= (float) Math.exp(-dt * 7);
        if (bump < 1e-4f) {
            bump = 0;
        }
    }

    /** the bass now, 0..1, smoothed */
    public float bass() {
        return bass;
    }

    /** the last kick: 1 as it lands, dying away */
    public float bump() {
        return bump;
    }

    /** how big the stroke is now, 1 = as drawn */
    public float scale(float swell, float kick, float stagger, float phase) {
        float lag = (stagger / 100f) * (float) Math.sin(time * 2.2f + phase * 6.283f);
        float b = Math.max(0, bass * (1 + 0.5f * lag));
        float s = 1f + (swell / 100f) * 0.6f * b + (kick / 100f) * 0.35f * bump * (1 - 0.5f * phase * stagger / 100f);
        return s;
    }

    /** how far it is turned now, radians */
    public double rotation(float wobble, float phase) {
        if (wobble == 0 || level == 0) {
            return 0;
        }
        return Math.toRadians(wobble * level * Math.sin(time * 3 + phase * 6.283));
    }

    /** its brightness now, 0..1 (rnd: 0..1, a fresh random number each frame) */
    public float flicker(float flicker, float rnd) {
        if (flicker <= 0) {
            return 1f;
        }
        return Math.max(0f, 1f - (flicker / 100f) * Math.min(1f, high * 1.5f) * (0.5f + 0.5f * rnd));
    }

    /** grow by scale and turn by rot round (cx, cy) */
    public static AffineTransform about(float cx, float cy, float scale, double rot) {
        AffineTransform t = new AffineTransform();
        t.translate(cx, cy);
        t.rotate(rot);
        t.scale(scale, scale);
        t.translate(-cx, -cy);
        return t;
    }
}
