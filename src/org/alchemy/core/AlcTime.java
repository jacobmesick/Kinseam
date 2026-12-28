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
 * Kinseam's time, in milliseconds. Normally the computer's clock (System.currentTimeMillis()).
 * While a video is rendered (AlcRender) it is a virtual clock that moves on by exactly one frame
 * per frame, however long the frame took to draw, so brushes, Motion, the audio reactions and
 * Songs all see the music's time, not the computer's.
 * Brushes and Kinseam read the time through here instead of System.currentTimeMillis().
 */
public final class AlcTime {

    private static volatile long virtualMs = -1;

    /** Kinseam living SVG: a recorded pen event is being given to a brush copy, and this thread sees its time */
    private static volatile Thread pretending;
    private static long pretendMs;

    /** This thread's time is ms until pretend(-1); every other thread keeps its own */
    static void pretend(long ms) {
        pretending = null;
        pretendMs = ms;
        if (ms >= 0) {
            pretending = Thread.currentThread();
        }
    }

    private AlcTime() {
    }

    /** Now, in ms (the computer's clock, or the render's clock while rendering) */
    public static long ms() {
        Thread p = pretending;
        if (p != null && p == Thread.currentThread()) {
            return pretendMs;
        }
        long v = virtualMs;
        return v >= 0 ? v : System.currentTimeMillis();
    }

    /** True while a render drives the clock */
    public static boolean isVirtual() {
        return virtualMs >= 0;
    }

    /** Start (ms >= 0) or move the virtual clock; -1 goes back to the computer's clock */
    static void setVirtual(long ms) {
        virtualMs = ms;
    }
}
