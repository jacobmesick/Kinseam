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
 * Is it the tablet pen or the mouse that is drawing? The pointer and the tablet's own reports arrive by
 * different ways, so in a fast stroke they are far apart though it is the pen: how far apart they are can't
 * settle it alone. A tip that is pressed down can: a mouse has none. The tablet reports from its own thread.
 */
final class AlcPenSense {

    /** the pointer this near the tablet's last report is the pen, px */
    static final int NEAR = 12;
    /** between strokes a pressed tip counts for this long without a report, ms (a pen taken away may never say it lifted) */
    private static final long HELD = 1000;
    /** a pen that has just touched down hasn't reported its pressure yet, ms */
    private static final long TOUCH = 150;
    private static final long NEVER = Long.MIN_VALUE / 2;

    private volatile long reported = NEVER;
    private volatile boolean tip;
    private volatile long pressed = NEVER;
    private volatile float hardest;
    private final AlcGraphPen.Meter meter = new AlcGraphPen.Meter();
    private float attack = -1;

    /** The tablet's pen reported, with this pressure (0..1, as it comes); down: during a stroke */
    void report(float pressure, boolean down, long ms) {
        reported = ms;
        tip = pressure > 0;
        synchronized (meter) {
            float a = meter.next(pressure, ms);
            if (tip) {
                attack = Math.max(attack, a);
            }
        }
        if (down && pressure > hardest) {
            hardest = Math.min(1f, pressure);
        }
    }

    /** A stroke begins */
    void press(long ms) {
        pressed = ms;
    }

    /** It ended: the tip is up */
    void release() {
        tip = false;
        pressed = NEVER;
        synchronized (meter) {
            meter.clear();
            attack = -1;
        }
    }

    /** The most sudden press since this was last asked, 0..1 (-1: no tablet has reported in this stroke) */
    float attack() {
        synchronized (meter) {
            float a = attack;
            attack = Math.min(attack, 0);
            return a;
        }
    }

    /** Which way a pen leans, radians clockwise from straight up on the canvas (NaN: it stands up). x, y: its tilt */
    static float lean(float x, float y) {
        return x == 0 && y == 0 ? Float.NaN : (float) Math.atan2(Math.tan(x), -Math.tan(y));
    }

    /** Is a pointer dx, dy from the tablet's last report the mouse? */
    boolean mouse(float dx, float dy, long ms) {
        if (Math.abs(dx) <= NEAR && Math.abs(dy) <= NEAR) {
            return false;
        }
        long since = ms - reported;
        return !drawing() && !(tip && since < HELD) && !(ms - pressed < TOUCH && since < TOUCH);
    }

    /** A stroke is going on and the pen's tip is pressed: it is the pen's stroke to its end, however long it says nothing */
    boolean drawing() {
        return tip && pressed != NEVER;
    }

    /** the hardest press in a stroke since Kinseam opened, 0..1 (0: no pen has drawn yet) */
    float hardest() {
        return hardest;
    }
}
