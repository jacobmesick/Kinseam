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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
    /** its brush holds still: the canvas it is for was cleared, and an Undo may bring that back (AlcLivingRun) */
    boolean resting;
    final List<AlcClockTimer> timers = new ArrayList<AlcClockTimer>();
    final List<Object> audioListeners = new ArrayList<Object>();
    /** what takes this copy off the lists it signed up to (brushes changed, palettes changed) */
    private final List<Runnable> signOffs = new ArrayList<Runnable>();
    /** a living SVG's stroke: its recipe, seed, second colour and palettes, and the stroke itself (null: the artist's own) */
    AlcRecipe recipe;
    Long seed;
    /** sliders that were turned while the stroke was drawn: where they stand at the event it is at */
    final Map<String, Float> turned = new HashMap<String, Float>();
    Color second;
    java.util.Map<String, String> palettes;
    AlcLivingDrawing.Stroke drawn;
    private AlcLivingDrawing.Stroke savedDrawn;
    private static int living;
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

    /**
     * Something listens: if it belongs to a copy being set up, it stops when the copy closes. Left on, every
     * copy that ever ran would still answer each brush change, and switching brushes gets slower all night.
     */
    static void untilClosed(final List<Runnable> listeners, final Runnable r) {
        if (current != null) {
            current.signOffs.add(new Runnable() {

                public void run() {
                    listeners.remove(r);
                }
            });
        }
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

    /** Kinseam Clips: a brush copy that takes a recorded snapshot of settings, not the real brush's */
    static AlcPreviewSandbox createFrom(AlcModule real, java.util.Map<String, String> fields, int w, int h) throws Exception {
        AlcPreviewSandbox s = new AlcPreviewSandbox(real, w, h);
        s.enter();
        try {
            s.module.setup();
            s.module.setLoaded(true);
            copySettings(real, s.module, real.getClass());   // anything the snapshot lacks
            applySnapshot(s.module, fields);
            s.canvas.sandboxModule = s.module;
        } catch (Throwable t) {
            s.exit();
            s.dispose();
            throw new Exception(t);
        }
        s.exit();
        return s;
    }

    private static boolean plain(Class<?> t) {
        return t.isPrimitive() || t == String.class || t == Color.class || t.isEnum()
                || Number.class.isAssignableFrom(t) || t == Boolean.class;
    }

    /** Kinseam Clips: a brush's settings (the plain fields the preview copies) as text */
    static java.util.Map<String, String> snapshot(Object module) {
        java.util.Map<String, String> out = new java.util.LinkedHashMap<String, String>();
        Class<?> c = module.getClass();
        while (c != null && c != AlcModule.class && c != Object.class) {
            for (Field f : c.getDeclaredFields()) {
                int mod = f.getModifiers();
                if (Modifier.isStatic(mod) || Modifier.isFinal(mod) || !plain(f.getType())) {
                    continue;
                }
                try {
                    f.setAccessible(true);
                    Object v = f.get(module);
                    if (v == null) {
                        continue;
                    }
                    String text = v instanceof Color ? Integer.toHexString(((Color) v).getRGB())
                            : v instanceof Enum ? ((Enum<?>) v).name() : String.valueOf(v);
                    out.put(c.getSimpleName() + "." + f.getName(), text);
                } catch (Exception ignore) {
                }
            }
            c = c.getSuperclass();
        }
        return out;
    }

    /** Kinseam Clips: put a snapshot back; settings the brush no longer has, or bad values, are skipped */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void applySnapshot(Object module, java.util.Map<String, String> fields) {
        Class<?> c = module.getClass();
        while (c != null && c != AlcModule.class && c != Object.class) {
            for (Field f : c.getDeclaredFields()) {
                int mod = f.getModifiers();
                if (Modifier.isStatic(mod) || Modifier.isFinal(mod) || !plain(f.getType())) {
                    continue;
                }
                String v = fields.get(c.getSimpleName() + "." + f.getName());
                if (v == null) {
                    continue;
                }
                try {
                    Class<?> t = f.getType();
                    Object o;
                    if (t == int.class || t == Integer.class) {
                        o = Integer.valueOf(v);
                    } else if (t == float.class || t == Float.class) {
                        o = Float.valueOf(v);
                    } else if (t == double.class || t == Double.class) {
                        o = Double.valueOf(v);
                    } else if (t == long.class || t == Long.class) {
                        o = Long.valueOf(v);
                    } else if (t == short.class || t == Short.class) {
                        o = Short.valueOf(v);
                    } else if (t == byte.class || t == Byte.class) {
                        o = Byte.valueOf(v);
                    } else if (t == boolean.class || t == Boolean.class) {
                        o = Boolean.valueOf(v);
                    } else if (t == char.class) {
                        o = v.length() > 0 ? Character.valueOf(v.charAt(0)) : null;
                    } else if (t == String.class) {
                        o = v;
                    } else if (t == Color.class) {
                        o = new Color((int) Long.parseLong(v, 16), true);
                    } else if (t.isEnum()) {
                        o = Enum.valueOf((Class) t, v);
                    } else {
                        continue;
                    }
                    if (o == null) {
                        continue;
                    }
                    f.setAccessible(true);
                    f.set(module, o);
                } catch (Exception skip) {
                    // a value this brush can't take: keep its own
                }
            }
            c = c.getSuperclass();
        }
    }

    /** Kinseam Clips: the drawing colour, transparency, style, weight and blend for the next stroke */
    void style(int color, int alpha, int style, float lineWidth, int blend) {
        canvas.setColor(new Color(color, true));
        canvas.setAlpha(alpha);
        canvas.setStyle(style);
        canvas.setLineWidth(lineWidth);
        canvas.setBlend(blend);
    }

    /** Kinseam living SVG: the next stroke draws exactly as this one was drawn */
    void applyStroke(AlcLivingDrawing.Stroke s) throws java.io.IOException {
        AlcRecipe r = null;
        if (s.recipe != null) {
            r = AlcRecipe.parse(s.recipe);
            r.name += " (living " + ++living + ")";   // its pins stand where they were saved, whatever a brush of that name does here
        }
        recipe = r;
        seed = s.seed == null && AlcTime.isVirtual() ? Long.valueOf(s.brush.hashCode() * 31L + s.length() * 7919L) : s.seed;   // (older drawings saved none: two renders still come out alike)
        turned.clear();
        second = new Color(s.color2);
        palettes = s.palettes;
        drawn = s;
        canvas.swatch.clear();
        for (int c : s.strip) {
            canvas.swatch.add(new Color(c, true));
        }
        applySnapshot(module, s.fields);
        style(s.color, s.alpha, s.style, s.lineWidth, s.blend);
    }

    /** Kinseam Clips: a pen event with its recorded pressure */
    void pen(int id, float x, float y, float pressure) {
        canvas.sandboxPressure = pressure;
        pen(id, x, y);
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

    private int savedBlend;

    /** time the brush copy has spent moving its strokes, and in how many goes (Swing thread) */
    long workNanos, workRuns;

    void enter() {
        if (depth++ > 0) {
            return;
        }
        savedCanvas = AlcModule.canvas;
        savedBar = AlcModule.toolBar;
        savedCurrent = current;
        savedBlend = AlcShape.newBlend;
        savedDrawn = AlcShape.newDrawn;
        AlcShape.newDrawn = drawn;
        AlcShape.newBlend = canvas.getBlend();   // the copy's shapes take its own blend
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
        AlcShape.newDrawn = savedDrawn;
        AlcShape.newBlend = savedBlend;   // the real brush keeps its own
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
        MouseEvent e = new MouseEvent(canvas, id, AlcTime.ms(), mods, Math.round(x), Math.round(y), 1, false, MouseEvent.BUTTON1);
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
        for (Runnable r : signOffs) {
            r.run();
        }
        signOffs.clear();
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
