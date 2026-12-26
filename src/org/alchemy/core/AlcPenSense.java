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
    /** a pressed tip counts for this long without a report, ms (a pen taken away may never say it lifted) */
    private static final long HELD = 1000;
    /** a pen that has just touched down hasn't reported its pressure yet, ms */
    private static final long TOUCH = 150;

    private volatile long reported = Long.MIN_VALUE / 2;
    private volatile boolean tip;
    private long pressed = Long.MIN_VALUE / 2;
    private volatile float hardest;

    /** The tablet's pen reported, with this pressure (0..1, as it comes); down: during a stroke */
    void report(float pressure, boolean down, long ms) {
        reported = ms;
        tip = pressure > 0;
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
        pressed = Long.MIN_VALUE / 2;
    }

    /** Is a pointer dx, dy from the tablet's last report the mouse? */
    boolean mouse(float dx, float dy, long ms) {
        if (Math.abs(dx) <= NEAR && Math.abs(dy) <= NEAR) {
            return false;
        }
        long since = ms - reported;
        return !(tip && since < HELD) && !(ms - pressed < TOUCH && since < TOUCH);
    }

    /** the hardest press in a stroke since Kinseam opened, 0..1 (0: no pen has drawn yet) */
    float hardest() {
        return hardest;
    }
}
