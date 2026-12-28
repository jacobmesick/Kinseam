/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - echo brushes
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.prefs.Preferences;
import javax.swing.Timer;

/**
 * Echo brushes: up to two extra brushes draw the same gesture as the current one, live or a
 * beat-synced moment later, optionally offset. One stroke becomes Circuit Trace + Glitter +
 * Smoke Drift.
 * <p>
 * Brushes share the canvas's in-progress list, and many find "their" shape as the last one in
 * it. So around every brush call the list is narrowed to that brush's own shapes and restored
 * right after: each brush only ever sees what it drew, while the canvas, the GPU path and the
 * recorders still see everything. Affects are driven by the current brush's stroke only.
 */
public final class AlcEchoes {

    public static final int SLOTS = 2;
    public static final String[] DELAY_NAMES = {"Live", "1/16", "1/8", "1/4", "1/2 beat"};
    private static final float[] DELAY_BEATS = {0, 0.25f, 0.5f, 1f, 2f};
    static final int PRESS = 0, DRAG = 1, RELEASE = 2;

    // PREFS before INSTANCE: the constructor reads it
    private static final Preferences PREFS = Preferences.userRoot().node("org/alchemy/echoes");
    private static final AlcEchoes INSTANCE = new AlcEchoes();

    public static AlcEchoes get() {
        return INSTANCE;
    }

    /** One echo: which brush, how far away, how late */
    public static final class Slot {

        public String brush = "";   // "" = none
        public int dx, dy;          // px
        public int delay;           // index into DELAY_NAMES
        boolean down;               // this echo is in a stroke
    }

    private final Slot[] slots = new Slot[SLOTS];
    private boolean on;
    /** in-progress shapes that belong to an echo (slot index); anything else is the current brush's */
    private final IdentityHashMap<AlcShape, Integer> owner = new IdentityHashMap<AlcShape, Integer>();

    private static final class Pending {

        final long due;
        final int slot, kind;
        final MouseEvent e;

        Pending(long due, int slot, int kind, MouseEvent e) {
            this.due = due;
            this.slot = slot;
            this.kind = kind;
            this.e = e;
        }
    }
    private final LinkedList<Pending> queue = new LinkedList<Pending>();
    private Timer timer;
    /** the last gesture's undo step, held until its delayed echoes have landed */
    private Runnable pendingFinish;

    private AlcEchoes() {
        read();
    }

    /** Kinseam sets: read the echo setup again after a set was opened */
    void reload() {
        flush();
        read();
        if (on) {
            loadBrushes();
        }
        AlcEchoesWindow.refresh();
    }

    private void read() {
        on = PREFS.getBoolean("on", false);
        for (int i = 0; i < SLOTS; i++) {
            Slot s = new Slot();
            s.brush = PREFS.get(i + ".brush", "");
            s.dx = PREFS.getInt(i + ".dx", 0);
            s.dy = PREFS.getInt(i + ".dy", 0);
            s.delay = Math.max(0, Math.min(DELAY_NAMES.length - 1, PREFS.getInt(i + ".delay", 0)));
            slots[i] = s;
        }
    }

    // ------------------------------------------------------------------ settings

    public boolean isOn() {
        return on;
    }

    public void setOn(boolean b) {
        on = b;
        PREFS.putBoolean("on", b);
        if (b) {
            loadBrushes();
        }
    }

    public Slot slot(int i) {
        return slots[i];
    }

    public void set(int i, String brush, int dx, int dy, int delay) {
        Slot s = slots[i];
        s.brush = brush == null ? "" : brush;
        s.dx = dx;
        s.dy = dy;
        s.delay = Math.max(0, Math.min(DELAY_NAMES.length - 1, delay));
        PREFS.put(i + ".brush", s.brush);
        PREFS.putInt(i + ".dx", dx);
        PREFS.putInt(i + ".dy", dy);
        PREFS.putInt(i + ".delay", s.delay);
        loadBrushes();
    }

    /** A brush must have been set up before it can take pen events: load echoes now, never mid-stroke */
    void loadBrushes() {
        if (Alchemy.plugins == null || Alchemy.canvas == null || Alchemy.canvas.isPenDownNow()) {
            return;
        }
        for (Slot s : slots) {
            if (s.brush.length() > 0) {
                AlcControl.ensureLoaded(s.brush);
            }
        }
    }

    private AlcModule module(Slot s) {
        if (s.brush.length() == 0 || Alchemy.plugins == null) {
            return null;
        }
        AlcModule[] c = Alchemy.plugins.creates;
        for (int i = 0; i < c.length; i++) {
            if (c[i].getName().equals(s.brush)) {
                // the current brush gets the real stroke already; an unloaded brush can't draw yet
                return i == Alchemy.plugins.currentCreate || !c[i].getLoaded() ? null : c[i];
            }
        }
        return null;
    }

    public String describe() {
        StringBuilder b = new StringBuilder(on ? "Echoes on" : "Echoes off");
        for (int i = 0; i < SLOTS; i++) {
            Slot s = slots[i];
            b.append("; ").append(i + 1).append(": ").append(s.brush.length() == 0 ? "none" : s.brush);
            if (s.brush.length() > 0) {
                b.append(" (").append(DELAY_NAMES[s.delay]);
                if (s.dx != 0 || s.dy != 0) {
                    b.append(", offset ").append(s.dx).append(",").append(s.dy);
                }
                b.append(")");
            }
        }
        return b.toString();
    }

    // ------------------------------------------------------------------ the pen

    /** The canvas hands every pen event for the current brush here (instead of calling it directly) */
    void pen(int kind, MouseEvent e) {
        AlcModule main = Alchemy.plugins.creates[Alchemy.plugins.currentCreate];
        if (!on && owner.isEmpty()) {
            drawn(main, kind, e);
            return;
        }
        // the current brush, seeing only its own shapes
        List<AlcShape> cs = Alchemy.canvas.createShapes;
        List<AlcShape> echoes = new ArrayList<AlcShape>();
        for (Iterator<AlcShape> it = cs.iterator(); it.hasNext();) {
            AlcShape s = it.next();
            if (owner.containsKey(s)) {
                echoes.add(s);
                it.remove();
            }
        }
        try {
            drawn(main, kind, e);
        } finally {
            cs.addAll(echoes);
        }
        if (!on) {
            return;
        }
        long now = AlcTime.ms();
        double beat = 60000.0 / Math.max(40, AlcAudioClock.get().getBpm());
        for (int i = 0; i < SLOTS; i++) {
            Slot s = slots[i];
            if (module(s) == null && !s.down) {
                continue;
            }
            MouseEvent moved = new MouseEvent(Alchemy.canvas, e.getID(), e.getWhen(), e.getModifiersEx(),
                    e.getX() + s.dx, e.getY() + s.dy, e.getClickCount(), false, e.getButton());
            if (s.delay == 0) {
                safeEcho(i, kind, moved);
            } else {
                queue.add(new Pending(now + (long) (DELAY_BEATS[s.delay] * beat), i, kind, moved));
                startTimer();
            }
        }
    }

    private void startTimer() {
        if (timer == null) {
            timer = new Timer(4, new ActionListener() {

                public void actionPerformed(ActionEvent ev) {
                    long now = AlcTime.ms();
                    while (!queue.isEmpty() && queue.getFirst().due <= now) {
                        Pending p = queue.removeFirst();
                        safeEcho(p.slot, p.kind, p.e);
                    }
                    if (queue.isEmpty()) {
                        timer.stop();
                        finishPending();
                    }
                }
            });
        }
        if (!timer.isRunning()) {
            timer.start();
        }
    }

    /** An echo brush that fails must never break your own stroke: it is switched off instead */
    private void safeEcho(int slot, int kind, MouseEvent e) {
        try {
            echo(slot, kind, e);
        } catch (Throwable t) {
            System.err.println("Echo " + slots[slot].brush + " failed and was switched off: " + t);
            t.printStackTrace();
            slots[slot].down = false;
            set(slot, "", slots[slot].dx, slots[slot].dy, slots[slot].delay);
        }
    }

    /** One echo brush gets one pen event, seeing only the shapes it drew itself */
    private void echo(int slot, int kind, MouseEvent e) {
        Slot s = slots[slot];
        AlcModule m = module(s);
        if (m == null) {
            s.down = false;
            return;
        }
        if (kind == PRESS) {
            s.down = true;
        } else if (!s.down) {
            return;   // switched on mid-stroke: wait for the next press
        }
        AlcCanvas c = Alchemy.canvas;
        List<AlcShape> cs = c.createShapes, as = c.affectShapes;
        List<AlcShape> others = new ArrayList<AlcShape>(), mine = new ArrayList<AlcShape>();
        for (AlcShape sh : cs) {
            Integer o = owner.get(sh);
            if (o != null && o == slot) {
                mine.add(sh);
            } else {
                others.add(sh);
            }
        }
        List<AlcShape> affects = new ArrayList<AlcShape>(as);
        cs.clear();
        cs.addAll(mine);
        as.clear();
        c.echoBrush = s.brush;
        try {
            drawn(m, kind, e);
        } finally {
            c.echoBrush = null;
            // whatever it left in progress is still its own; what it committed has gone to the canvas
            for (AlcShape sh : mine) {
                owner.remove(sh);
            }
            for (AlcShape sh : cs) {
                owner.put(sh, slot);
                if (sh.brush == null) {
                    sh.brush = s.brush;
                }
            }
            List<AlcShape> still = new ArrayList<AlcShape>(cs);
            cs.clear();
            cs.addAll(others);
            cs.addAll(still);
            as.clear();
            as.addAll(affects);
        }
        if (kind == RELEASE) {
            s.down = false;
        }
        c.requestRedraw();
    }

    /** A brush gets a pen event, and it is remembered for a living SVG */
    private static void drawn(AlcModule m, int kind, MouseEvent e) {
        AlcLiving.get().before(m, e, kind == PRESS ? 'P' : kind == DRAG ? 'D' : 'R');
        try {
            call(m, kind, e);
        } finally {
            AlcLiving.get().after();
        }
    }

    private static void call(AlcModule m, int kind, MouseEvent e) {
        if (kind == PRESS) {
            m.mousePressed(e);
        } else if (kind == DRAG) {
            m.mouseDragged(e);
        } else {
            m.mouseReleased(e);
        }
    }

    /** The pen lifted: close its undo step now, or once its delayed echoes have landed */
    void afterStroke(Runnable finish) {
        if (queue.isEmpty()) {
            finish.run();
        } else {
            finishPending();
            pendingFinish = finish;
        }
    }

    /** A new gesture starts: everything still on its way from the last one lands now */
    void flush() {
        while (!queue.isEmpty()) {
            Pending p = queue.removeFirst();
            safeEcho(p.slot, p.kind, p.e);
        }
        finishPending();
    }

    private void finishPending() {
        Runnable r = pendingFinish;
        pendingFinish = null;
        if (r != null) {
            r.run();
        }
    }

    /** The canvas was cleared or undone: forget what was in progress */
    void forget() {
        owner.clear();
        queue.clear();
        finishPending();   // keep the canvas's undo groups in pairs
        for (Slot s : slots) {
            s.down = false;
        }
    }
}
