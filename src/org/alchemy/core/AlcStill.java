/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

/**
 * Kinseam: stillness. While it is set, the frame clock skips the animation timers of the live
 * brushes (and the music's swell on strokes), and at ALL also Motion's, so everything drawn
 * holds where it is. Affects, the canvas and the output keep running. Nothing is held while
 * the pen is down, so drawing still works. Hush sets it when the music thins out.
 */
public final class AlcStill {

    public static final int OFF = 0, BRUSHES = 1, ALL = 2;
    public static final String[] LEVELS = {"Off", "Brushes", "Brushes and Motion"};
    static final int NONE = 0, BRUSH = 1, MOTION = 2;

    private static volatile int level = OFF;

    private AlcStill() {
    }

    public static void set(int l) {
        level = Math.max(OFF, Math.min(ALL, l));
    }

    public static int level() {
        return level;
    }

    /** What a timer is, from its listener's class name */
    static int kind(String listenerClass) {
        if (listenerClass == null) {
            return NONE;
        }
        if (listenerClass.startsWith("org.alchemy.create.") || listenerClass.startsWith("org.alchemy.core.AlcMusic")) {
            return BRUSH;
        }
        if (listenerClass.startsWith("org.alchemy.core.AlcMotion")) {
            return MOTION;
        }
        return NONE;
    }

    /** Is a timer of this kind held at this level? */
    static boolean held(int kind, int level, boolean penDown) {
        if (penDown || kind == NONE) {
            return false;
        }
        return kind == BRUSH ? level >= BRUSHES : level >= ALL;
    }

    /** For the frame clock: hold this timer now? */
    static boolean held(AlcClockTimer t) {
        int l = level;
        if (l == OFF) {
            return false;
        }
        return held(t.kind(), l, Alchemy.canvas != null && Alchemy.canvas.isPenDown());
    }
}
