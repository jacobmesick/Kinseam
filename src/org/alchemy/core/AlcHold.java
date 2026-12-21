/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Hold
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Kinseam: Hold, and brush switches that wait. A brush or variation change from a Scene or a Song
 * goes through {@link #brushChange}: it happens now unless the pen is down (then at pen-up, so a
 * stroke is never cut) or Hold is on (then when Hold is let go). Waiting changes run in order; of
 * changes to the same thing (the brush, one control) only the last one waiting is kept.
 */
public final class AlcHold {

    private static boolean held = false;
    private static final List<Runnable> QUEUE = new ArrayList<Runnable>();
    /** what each waiting change changes (null: keep every one) */
    private static final List<String> WHAT = new ArrayList<String>();
    private static final List<Runnable> LISTENERS = new CopyOnWriteArrayList<Runnable>();
    /** tests: pretend the pen is down */
    static boolean penDownForTest = false;

    private AlcHold() {
    }

    public static synchronized boolean held() {
        return held;
    }

    /** is a brush change waiting (for pen-up or for Hold to be let go) */
    public static synchronized boolean waiting() {
        return !QUEUE.isEmpty();
    }

    /** would a brush change made now have to wait */
    public static synchronized boolean wouldWait() {
        return held || penDown() || !QUEUE.isEmpty();
    }

    public static void addListener(Runnable r) {
        LISTENERS.add(r);
    }

    private static boolean penDown() {
        return penDownForTest || Alchemy.canvas != null && Alchemy.canvas.isPenDown();
    }

    public static void setHeld(boolean on) {
        synchronized (AlcHold.class) {
            if (held == on) {
                return;
            }
            held = on;
        }
        if (!on) {
            runIfFree();
        }
        told();
    }

    /** a change to the brush or variation: now if nothing stops it, else when it can (in order) */
    public static void brushChange(Runnable r) {
        brushChange(null, r);
    }

    /** ... a change to this thing ("brush", "value Module/K:Name"): a newer one waiting replaces it */
    public static void brushChange(String what, Runnable r) {
        boolean now;
        synchronized (AlcHold.class) {
            now = !held && !penDown() && QUEUE.isEmpty();
            if (!now) {
                int old = what == null ? -1 : WHAT.indexOf(what);
                if (old >= 0) {
                    QUEUE.remove(old);
                    WHAT.remove(old);
                }
                QUEUE.add(r);
                WHAT.add(what);
            }
        }
        if (now) {
            r.run();
        } else {
            told();
        }
    }

    /** the canvas: a stroke ended */
    public static void penUp() {
        runIfFree();
    }

    private static void runIfFree() {
        List<Runnable> go;
        synchronized (AlcHold.class) {
            if (held || penDown() || QUEUE.isEmpty()) {
                return;
            }
            go = new ArrayList<Runnable>(QUEUE);
            QUEUE.clear();
            WHAT.clear();
        }
        for (Runnable r : go) {
            try {
                r.run();
            } catch (RuntimeException ex) {
                System.err.println("Kinseam Hold: " + ex);
            }
        }
        told();
    }

    private static void told() {
        for (Runnable l : LISTENERS) {
            l.run();
        }
    }
}
