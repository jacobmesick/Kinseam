/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Component;
import java.awt.Point;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.event.MouseMotionListener;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import jpen.PenManager;
import jpen.PenProvider;

/**
 * The connection to the tablet's own driver (Wintab). A driver has room for a few dozen, and JPen never gives one
 * back: each time Kinseam ran, one was gone until the computer was restarted. Kinseam gives its own back.
 */
final class AlcPenDriver {

    private AlcPenDriver() {
    }

    /** The driver is there, but wouldn't connect */
    static boolean refused(PenManager pm) {
        try {
            for (PenProvider.Constructor c : pm.getConstructors()) {
                Throwable t = c.getConstructionException();
                if (t != null && String.valueOf(t.getMessage()).contains("open default context")) {
                    return true;
                }
            }
        } catch (Throwable t) {
            // no telling
        }
        return false;
    }

    /** Give the connection back when Kinseam closes */
    static void closeAtExit(final PenManager pm) {
        Runtime.getRuntime().addShutdownHook(new Thread("Kinseam pen driver") {

            @Override
            public void run() {
                giveBack(pm);
            }
        });
    }

    /** JPen starts to listen when the pointer comes in over the canvas. Connected later, it may be there already */
    static void entered(Component on) {
        if (!on.isShowing() || on.getMousePosition() == null) {
            return;
        }
        Point at = on.getMousePosition();
        for (MouseListener l : on.getMouseListeners()) {
            if (l.getClass().getName().startsWith("jpen.")) {
                l.mouseEntered(new MouseEvent(on, MouseEvent.MOUSE_ENTERED, System.currentTimeMillis(), 0, at.x, at.y, 0, false));
            }
        }
    }

    /** The driver isn't needed any more: JPen stops listening to the canvas, and the connection is given back */
    static void letGo(final PenManager pm, Component on) {
        for (MouseListener l : on.getMouseListeners()) {
            if (l.getClass().getName().startsWith("jpen.")) {
                on.removeMouseListener(l);
            }
        }
        for (MouseMotionListener l : on.getMouseMotionListeners()) {
            if (l.getClass().getName().startsWith("jpen.")) {
                on.removeMouseMotionListener(l);
            }
        }
        rest(pm);
        Thread t = new Thread("Kinseam pen driver") {   // (it waits for JPen's own thread to rest)

            @Override
            public void run() {
                giveBack(pm);
            }
        };
        t.setDaemon(true);
        t.start();
    }

    /** Paused, and not to wake: JPen also listens for the window in front, and then for the next move of the pen */
    private static void rest(PenManager pm) {
        try {
            Method pause = pm.penOwner.getClass().getDeclaredMethod("pause");
            pause.setAccessible(true);
            Object waker = field(pm.penOwner, "unpauser").get(pm.penOwner);
            Method disable = waker.getClass().getDeclaredMethod("disable");
            disable.setAccessible(true);
            pause.invoke(pm.penOwner);
            disable.invoke(waker);
        } catch (Throwable t) {
            // its listeners are gone all the same
        }
    }

    private static synchronized void giveBack(PenManager pm) {
        try {
            for (PenProvider.Constructor c : pm.getConstructors()) {
                PenProvider p = c.getConstructed();
                if (p != null && p.getClass().getName().contains("Wintab") && field(p, "wintabAccess").get(p) != null) {
                    close(p);
                }
            }
        } catch (Throwable t) {
            // it stays the driver's until the computer restarts, as it always did
        }
    }

    /** p: JPen's WintabProvider. True when the connection was given back */
    static boolean close(PenProvider p) throws Exception {
        Field t = field(p, "thread"), a = field(p, "wintabAccess");
        Thread reader = (Thread) t.get(p);
        Object access = a.get(p);
        p.penManagerPaused(true);
        // its thread asks the driver every 10 ms: asking a closed connection would crash. Paused, it rests for good
        for (int i = 0; i < 50 && reader.getState() != Thread.State.WAITING; i++) {
            Thread.sleep(10);
        }
        if (reader.getState() != Thread.State.WAITING) {
            return false;
        }
        a.set(p, null);   // should anything wake it now, it finds nothing to ask
        Method m = access.getClass().getDeclaredMethod("finalize");
        m.setAccessible(true);
        m.invoke(access);
        return true;
    }

    private static Field field(Object o, String name) throws Exception {
        Field f = o.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }
}
