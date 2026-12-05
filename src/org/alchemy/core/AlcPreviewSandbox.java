/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Color;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

/**
 * Kinseam live preview: a second copy of a brush drawing on a private canvas.
 * <p>
 * Brushes reach the canvas and toolbar through AlcModule's shared (static) fields. Whenever
 * the preview copy runs - setup, a pen event, one of its timers - those fields point at the
 * sandbox's own canvas and a toolbar that does nothing, and are put back straight after.
 * Everything happens on the Swing thread, so the real brushes never see the swap.
 * The copy gets the real brush's settings (its fields are copied across), the drawing
 * colour, transparency, style and line weight, and hears the same music.
 */
final class AlcPreviewSandbox {

    /** The sandbox whose brush is running right now (Swing thread), or null */
    static AlcPreviewSandbox current;
    /** Brushes the preview leaves alone (they own hardware or the whole app) */
    private static final String[] NOT_LIVE = {"MidiBrush"};

    final AlcCanvas canvas;
    final AlcModule module;
    final AlcModule real;
    private final AlcAbstractToolBar bar = new AlcAbstractToolBar() {
    };
    final List<AlcClockTimer> timers = new ArrayList<AlcClockTimer>();
    final List<Object> audioListeners = new ArrayList<Object>();
    private boolean disposed;
    private AlcCanvas savedCanvas;
    private AlcAbstractToolBar savedBar;
    private AlcPreviewSandbox savedCurrent;
    private int depth;

    static boolean canPreview(AlcModule m) {
        if (m == null) {
            return false;
        }
        for (String n : NOT_LIVE) {
            if (m.getClass().getSimpleName().equals(n)) {
                return false;
            }
        }
        return true;
    }

    /** A running copy of a brush on a w x h canvas; throws if the brush can't run this way */
    static AlcPreviewSandbox create(AlcModule real, int w, int h) throws Exception {
        AlcPreviewSandbox s = new AlcPreviewSandbox(real, w, h);
        s.enter();
        try {
            s.module.setup();
            s.module.setLoaded(true);
            copySettings(real, s.module, real.getClass());
            s.canvas.sandboxModule = s.module;
        } catch (Throwable t) {
            s.exit();
            s.dispose();
            throw new Exception(t);
        }
        s.exit();
        return s;
    }

    private AlcPreviewSandbox(AlcModule real, int w, int h) throws Exception {
        this.real = real;
        canvas = new AlcCanvas(true);
        canvas.setSize(w, h);
        syncCanvas();
        module = real.getClass().newInstance();
        // the module's own details (name, class loader for its pictures, ...)
        for (Field f : AlcModule.class.getDeclaredFields()) {
            if (!Modifier.isStatic(f.getModifiers())) {
                f.setAccessible(true);
                f.set(module, f.get(real));
            }
        }
    }

    /** Settings are the brush's plain fields: numbers, switches, colours and text */
    private static void copySettings(Object from, Object to, Class<?> c) {
        while (c != null && c != AlcModule.class && c != Object.class) {
            for (Field f : c.getDeclaredFields()) {
                int mod = f.getModifiers();
                if (Modifier.isStatic(mod) || Modifier.isFinal(mod)) {
                    continue;
                }
                Class<?> t = f.getType();
                if (t.isPrimitive() || t == String.class || t == Color.class || t.isEnum()
                        || Number.class.isAssignableFrom(t) || t == Boolean.class) {
                    try {
                        f.setAccessible(true);
                        f.set(to, f.get(from));
                    } catch (Exception ignore) {
                    }
                }
            }
            c = c.getSuperclass();
        }
    }

    /** Colour, transparency, style and weight as on the real canvas */
    void syncCanvas() {
        AlcCanvas r = Alchemy.canvas;
        if (r == null) {
            return;
        }
        canvas.setColor(r.getColor());
        canvas.setAlpha(r.getAlpha());
        canvas.setStyle(r.getStyle());
        canvas.setLineWidth(r.getLineWidth());
    }

    void enter() {
        if (depth++ > 0) {
            return;
        }
        savedCanvas = AlcModule.canvas;
        savedBar = AlcModule.toolBar;
        savedCurrent = current;
        AlcModule.canvas = canvas;
        AlcModule.toolBar = bar;
        current = this;
    }

    void exit() {
        if (--depth > 0) {
            return;
        }
        AlcModule.canvas = savedCanvas;
        AlcModule.toolBar = savedBar;
        current = savedCurrent;
    }

    boolean isDisposed() {
        return disposed;
    }

    /** A pen event to the preview brush, as the real canvas would pass it on */
    void pen(int id, float x, float y) {
        if (disposed) {
            return;
        }
        int mods = id == MouseEvent.MOUSE_RELEASED ? 0 : InputEvent.BUTTON1_DOWN_MASK;
        MouseEvent e = new MouseEvent(canvas, id, System.currentTimeMillis(), mods, Math.round(x), Math.round(y), 1, false, MouseEvent.BUTTON1);
        enter();
        try {
            if (id == MouseEvent.MOUSE_PRESSED) {
                canvas.mousePressed(e);
            } else if (id == MouseEvent.MOUSE_DRAGGED) {
                canvas.mouseDragged(e);
            } else {
                canvas.mouseReleased(e);
            }
        } finally {
            exit();
        }
    }

    /** Wipe the preview canvas (and tell the brush, as Clear does) */
    void clear() {
        enter();
        try {
            canvas.clear();
            module.cleared();
        } finally {
            exit();
        }
    }

    void dispose() {
        if (disposed) {
            return;
        }
        disposed = true;
        for (AlcClockTimer t : new ArrayList<AlcClockTimer>(timers)) {
            t.stop();
        }
        timers.clear();
        for (Object l : audioListeners) {
            if (l instanceof AlcAudio.BeatListener) {
                AlcAudio.get().removeBeatListener((AlcAudio.BeatListener) l);
            }
            if (l instanceof AlcAudio.TransientListener) {
                AlcAudio.get().removeTransientListener((AlcAudio.TransientListener) l);
            }
        }
        audioListeners.clear();
        canvas.sandboxModule = null;
        canvas.shapes.clear();
        canvas.createShapes.clear();
        canvas.affectShapes.clear();
    }

    // ------------------------------------------------------------ settings changes

    private static Runnable onSettingsChanged;

    static void setOnSettingsChanged(Runnable r) {
        onSettingsChanged = r;
    }

    /** A control of a brush moved (the preview starts again with the new settings) */
    static void settingsChanged(AlcModule m) {
        if (current != null || onSettingsChanged == null) {
            return;   // the preview's own controls, while it is being set up
        }
        onSettingsChanged.run();
    }
}
