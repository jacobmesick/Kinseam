/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

/**
 * Pen pressure for brushes that size what they draw by it. A real reading is used as it is.
 * A pen that reads 0 is touching down (the tablet hasn't reported this stroke yet: the value
 * left over is from lifting off last time) or lifting off: it keeps the stroke's last real
 * pressure instead of jumping to full size. A mouse, with no pressure, draws full size.
 * One per brush; call start() when a stroke begins.
 */
public final class AlcStrokePressure {

    /** the smallest size a light touch gives */
    public static final float MIN = 0.2f;
    /** a pen stroke that never reported a pressure (a quick tap) */
    public static final float TAP = 0.5f;
    private float last = -1f;

    /** A new stroke: forget the last one's pressure */
    public void start() {
        last = -1f;
    }

    /** Pressure 0.2-1 for this pen event, or -1 if a pen hasn't reported yet in this stroke */
    public float next(boolean stylus, float raw) {
        if (raw > 0) {
            last = Math.max(MIN, Math.min(1f, raw));
            return last;
        }
        return stylus ? last : 1f;
    }

    /** The pressure for this brush's canvas now (see next) */
    public float next(AlcCanvas c) {
        return next(c.getPenType() == AlcConstants.PEN_STYLUS, c.getPenPressure());
    }

    /** A pressure still waiting at the end of a stroke becomes the middle size */
    public float settle(float p) {
        return p < 0 ? TAP : p;
    }
}
