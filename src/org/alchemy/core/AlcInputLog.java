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
import java.awt.Component;
import java.awt.Dialog;
import java.awt.KeyboardFocusManager;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.event.WindowEvent;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

/**
 * Where the pen, the mouse and the keys got to, for the day Kinseam "takes no input": kinseam-input.txt has a line
 * for every two seconds with any. It says how many presses Windows gave Kinseam's window, how many came through to
 * Kinseam, how many the canvas took, and what was in the way. Only counts: never which keys, nor where on the canvas.
 */
final class AlcInputLog {

    private static final long FILE_MAX = 400000;

    // counted on the window's own thread (AlcPenInk), read by the event thread: a count lost to a race doesn't matter
    static volatile int winPenDown, winPenUp, winPenMoves, winMouseDown;

    /** what one line tells */
    static final class Counts {

        int winPenDown, winPenUp, winPenMoves, winMouseDown;
        int press, release, drag, move, keys, took, refused, clears;

        boolean any() {
            return winPenDown + winPenUp + winPenMoves + winMouseDown + press + release + drag + move + keys + took + refused + clears > 0;
        }
    }

    private static Counts c = new Counts();
    private static String lastState = "";
    private static String refusedWhy = "";
    private static ExecutorService writer;

    private AlcInputLog() {
    }

    /** Each event Kinseam gets, on the event thread */
    static void event(AWTEvent e) {
        switch (e.getID()) {
            case MouseEvent.MOUSE_PRESSED:
                c.press++;
                break;
            case MouseEvent.MOUSE_RELEASED:
                c.release++;
                break;
            case MouseEvent.MOUSE_DRAGGED:
                c.drag++;
                break;
            case MouseEvent.MOUSE_MOVED:
                c.move++;
                break;
            case KeyEvent.KEY_PRESSED:
                c.keys++;
                break;
            case WindowEvent.WINDOW_ACTIVATED:
            case WindowEvent.WINDOW_DEACTIVATED:
            case WindowEvent.WINDOW_OPENED:
            case WindowEvent.WINDOW_CLOSED:
                window((WindowEvent) e);
                break;
            default:
        }
    }

    /** The canvas was pressed: did the brush get it? */
    static void pressed(boolean took, String why) {
        if (took) {
            c.took++;
        } else {
            c.refused++;
            refusedWhy = why;
        }
    }

    static void cleared() {
        c.clears++;
    }

    private static void window(WindowEvent e) {
        String what = e.getID() == WindowEvent.WINDOW_ACTIVATED ? "in front" : e.getID() == WindowEvent.WINDOW_DEACTIVATED ? "no longer in front"
                : e.getID() == WindowEvent.WINDOW_OPENED ? "opened" : "closed";
        write(stamp() + "  window " + what + ": " + name(e.getWindow())
                + (e.getOppositeWindow() != null ? "  (other: " + name(e.getOppositeWindow()) + ")" : ""));
    }

    /** Every two seconds, on the event thread */
    static void tick() {
        Counts now = c;
        c = new Counts();
        now.winPenDown = winPenDown;
        now.winPenUp = winPenUp;
        now.winPenMoves = winPenMoves;
        now.winMouseDown = winMouseDown;
        winPenDown = winPenUp = winPenMoves = winMouseDown = 0;
        String state = state();
        if (now.any() || !state.equals(lastState)) {
            write(stamp() + "  " + line(now, refusedWhy, state));
            lastState = state;
        }
        refusedWhy = "";
    }

    static String line(Counts n, String why, String state) {
        StringBuilder b = new StringBuilder();
        b.append("from Windows: pen down ").append(n.winPenDown).append(" up ").append(n.winPenUp).append(" reports ").append(n.winPenMoves)
                .append(", mouse down ").append(n.winMouseDown);
        b.append(" | to Kinseam: press ").append(n.press).append(" release ").append(n.release).append(" drag ").append(n.drag)
                .append(" move ").append(n.move).append(" keys ").append(n.keys);
        b.append(" | canvas took ").append(n.took);
        if (n.refused > 0) {
            b.append(", REFUSED ").append(n.refused).append(" (").append(why).append(')');
        }
        if (n.clears > 0) {
            b.append(", cleared ").append(n.clears);
        }
        if (n.winPenDown + n.winMouseDown > 0 && n.press == 0) {
            b.append(" | PRESSES NOT COMING THROUGH");
        }
        return b.append(" | ").append(state).toString();
    }

    private static String state() {
        KeyboardFocusManager k = KeyboardFocusManager.getCurrentKeyboardFocusManager();
        Window w = k.getActiveWindow();
        Component f = k.getFocusOwner();
        StringBuilder b = new StringBuilder();
        b.append("in front: ").append(w == null ? "another app" : name(w));
        b.append(", keys go to: ").append(f == null ? "nothing in particular" : f.getClass().getSimpleName());
        if (Alchemy.canvas != null && Alchemy.canvas.penDriverOpen()) {
            b.append(", the tablet's driver is connected");
        }
        if (Alchemy.canvas != null && Alchemy.canvas.isPenDownNow()) {
            b.append(", a stroke is being drawn");
        }
        if (Alchemy.canvas != null && !Alchemy.canvas.takesPresses()) {
            b.append(", the canvas waits (toolbar or colour bar open)");
        }
        if (Alchemy.window != null && !Alchemy.window.isEnabled()) {
            b.append(", THE MAIN WINDOW IS SWITCHED OFF");
        }
        for (Window o : Window.getWindows()) {
            if (o instanceof Dialog && o.isShowing() && ((Dialog) o).isModal()) {
                b.append(", WAITING FOR: ").append(name(o)).append(" at ").append(o.getX()).append(',').append(o.getY());
            }
        }
        return b.toString();
    }

    private static String name(Window w) {
        String t = w instanceof Dialog ? ((Dialog) w).getTitle() : w instanceof java.awt.Frame ? "main window" : null;
        return t == null || t.isEmpty() ? w.getClass().getSimpleName() : t;
    }

    private static String stamp() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());
    }

    /** Something seen by another part of Kinseam, in its place among the presses */
    static void note(String s) {
        write(stamp() + "  " + s);
    }

    private static synchronized void write(final String line) {
        if (writer == null) {
            writer = Executors.newSingleThreadExecutor(new ThreadFactory() {

                public Thread newThread(Runnable r) {
                    Thread t = new Thread(r, "Kinseam input log");
                    t.setDaemon(true);
                    return t;
                }
            });
        }
        writer.execute(new Runnable() {

            public void run() {
                try {
                    File dir = new File(System.getProperty("user.dir", "."));
                    File f = new File(dir, "kinseam-input.txt");
                    if (f.length() > FILE_MAX) {
                        File old = new File(dir, "kinseam-input.old.txt");
                        old.delete();
                        f.renameTo(old);
                    }
                    Files.write(f.toPath(), (line + System.lineSeparator()).getBytes(StandardCharsets.UTF_8),
                            StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                } catch (Exception ignored) {
                    // a log must never get in the way
                }
            }
        });
    }
}
