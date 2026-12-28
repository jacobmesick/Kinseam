/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * A knob or fader takes a setting over where it stands: until it has come to the value the setting has (or passed it),
 * nothing moves. So the first touch never makes a jump on stage, also after the setting was changed on the screen.
 */
final class AlcMidiPickup {

    /** client property of the sliders that are taken over like this */
    static final String PROPERTY = "kinseam.pickup";
    /** within this share of the slider's range the knob has it */
    private static final float NEAR = 0.04f;

    private static final class Hold {

        int id = -1, knob, wrote;
        boolean has;
    }

    private static final Map<AlcSubSlider, Hold> HOLDS = new WeakHashMap<AlcSubSlider, Hold>();

    private AlcMidiPickup() {
    }

    /** May the knob set this slider to v? now: what it is set to (its home while the music moves it) */
    static boolean takes(AlcSubSlider s, int id, int v, int now) {
        Hold h = HOLDS.get(s);
        if (h == null) {
            HOLDS.put(s, h = new Hold());
        }
        boolean same = h.id == id;
        if (!same || !h.has || h.wrote != now) {
            h.has = Math.abs(v - now) <= Math.max(1, (s.getMax() - s.getMin()) * NEAR)
                    || same && (h.knob - now) * (long) (v - now) <= 0;
        }
        h.id = id;
        h.knob = v;
        h.wrote = h.has ? v : now;
        return h.has;
    }
}
