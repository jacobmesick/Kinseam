/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.AWTEvent;
import java.awt.Toolkit;
import java.awt.event.AWTEventListener;

/**
 * Kinseam: is the person busy? Background work on the Swing thread (drawing the brush
 * pictures) waits until the mouse, pen and keys have been still for WAIT_MS.
 */
final class AlcIdle {

    /** how long after the last input the app counts as idle */
    static final long WAIT_MS = 2000;
    private static volatile long last = System.currentTimeMillis();
    private static boolean watching;

    private AlcIdle() {
    }

    /** start listening to every mouse, pen and key event (once) */
    static synchronized void watch() {
        if (watching || java.awt.GraphicsEnvironment.isHeadless()) {
            return;
        }
        watching = true;
        Toolkit.getDefaultToolkit().addAWTEventListener(new AWTEventListener() {

            public void eventDispatched(AWTEvent e) {
                touched(System.currentTimeMillis());
            }
        }, AWTEvent.MOUSE_EVENT_MASK | AWTEvent.MOUSE_MOTION_EVENT_MASK | AWTEvent.MOUSE_WHEEL_EVENT_MASK | AWTEvent.KEY_EVENT_MASK);
    }

    static void touched(long now) {
        last = now;
    }

    static boolean quiet(long now) {
        return now - last >= WAIT_MS;
    }
}
