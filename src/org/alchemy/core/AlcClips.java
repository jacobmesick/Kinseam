/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.MouseInfo;
import java.awt.Point;
import java.awt.PointerInfo;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.prefs.Preferences;

/**
 * Kinseam Clips: record a drawing once, fire it later at the pen's spot - smaller, faster or
 * at once - still animating like the original, while you keep drawing. Swing thread only.
 */
public final class AlcClips {

    /** Speed setting meaning "at once" (1-16 are 1x-16x) */
    static final int INSTANT = 17;
    static final int MAX_ANIMATING = 8;
    static final long MAX_PAUSE = 2000;

    private static final AlcClips INSTANCE = new AlcClips();
    private static final Preferences PREFS = Preferences.userRoot().node("org/alchemy/clips");

    public static AlcClips get() {
        return INSTANCE;
    }

    private AlcClips() {
    }

    // ---------------------------------------------------------------- MIDI

    static final String MIDI_PREFIX = "clip:";
    static final String RECORD_KEY = "cliprecord";
    static final String MODULE = "Clips";

    /** Pads: Record clip, then one per clip */
    static List<String> midiKeys() {
        List<String> out = new ArrayList<String>();
        out.add(RECORD_KEY);
        for (String n : AlcClip.names()) {
            out.add(MIDI_PREFIX + n);
        }
        return out;
    }

    /** A clip pad was pressed: fire it at the pen */
    static void fromMidi(final String name) {
        javax.swing.SwingUtilities.invokeLater(new Runnable() {

            public void run() {
                try {
                    get().fireAtPen(name);
                } catch (Exception ex) {
                    AlcMidiMap.toast(Alchemy.window.getContentPane(), "No clip called " + name);
                }
            }
        });
    }

    /** The Record clip pad: start, or stop and save with a numbered name */
    static void recordFromMidi() {
        javax.swing.SwingUtilities.invokeLater(new Runnable() {

            public void run() {
                AlcClips c = get();
                if (!c.isRecording()) {
                    c.startRecording();
                    AlcMidiMap.toast(Alchemy.window.getContentPane(), "Recording a clip");
                    return;
                }
                try {
                    String n = c.freeName("Clip");
                    AlcClip clip = c.stopRecording(n);
                    AlcMidiMap.toast(Alchemy.window.getContentPane(), clip == null ? "Nothing drawn: no clip" : "Saved clip " + clip.name);
                } catch (Exception ex) {
                    AlcMidiMap.toast(Alchemy.window.getContentPane(), "Clip not saved: " + ex.getMessage());
                }
            }
        });
    }

    /** "Clip 1", "Clip 2"... the first not taken */
    String freeName(String base) {
        List<String> names = AlcClip.names();
        for (int i = 1;; i++) {
            if (!names.contains(base + " " + i)) {
                return base + " " + i;
            }
        }
    }

    /** True if a clip of this name is saved already */
    static boolean exists(String name) {
        return AlcClip.fileFor(name).isFile();
    }

    /** Rename a clip; its MIDI pad goes with it */
    void rename(String from, String to) throws java.io.IOException {
        String old = AlcClip.safe(from);
        AlcClip c = AlcClip.load(old);
        c.name = AlcClip.safe(to);
        if (c.name.equals(old)) {
            return;
        }
        java.io.File src = AlcClip.fileFor(old);
        if (!c.name.equalsIgnoreCase(old)) {
            if (AlcClip.fileFor(c.name).exists()) {
                throw new java.io.IOException("There is already a clip called " + c.name);
            }
            AlcClip.save(c);
            src.delete();
        } else {
            // only the case changes: on Windows and the Mac that is the same file, so move it aside first
            java.io.File aside = new java.io.File(src.getParentFile(), "." + System.nanoTime() + ".renaming");
            if (!src.renameTo(aside)) {
                throw new java.io.IOException("Could not rename " + old);
            }
            try {
                AlcClip.save(c);
            } catch (java.io.IOException ex) {
                aside.renameTo(src);
                throw ex;
            }
            aside.delete();
        }
        Integer id = AlcMidiMap.get().getBinding(MIDI_PREFIX + old);
        if (id != null) {
            AlcMidiMap.get().unbind(MIDI_PREFIX + old);
            AlcMidiMap.get().bind(MIDI_PREFIX + c.name, id);
        }
        changed();
    }

    // ---------------------------------------------------------------- the Size and Speed sliders

    private AlcSubSlider sizeSlider, speedSlider;

    /** Size and Speed as controls MIDI knobs, Modulation and Scenes can reach (made once, on the Swing thread) */
    static void installControls() {
        AlcClips c = get();
        if (c.sizeSlider != null) {
            return;
        }
        c.sizeSlider = new AlcSubSlider("Clip size", 10, 100, c.getSize());
        c.sizeSlider.setToolTipText("How big a fired clip is: % of the size it was drawn");
        c.sizeSlider.addChangeListener(new javax.swing.event.ChangeListener() {

            public void stateChanged(javax.swing.event.ChangeEvent e) {
                get().setSize(get().sizeSlider.getValue());
            }
        });
        c.speedSlider = new AlcSubSlider("Clip speed", 1, INSTANT, c.getSpeed());
        c.speedSlider.setToolTipText("How fast a fired clip draws: 1-16 times as it was drawn; all the way up = instant");
        c.speedSlider.addChangeListener(new javax.swing.event.ChangeListener() {

            public void stateChanged(javax.swing.event.ChangeEvent e) {
                get().setSpeed(get().speedSlider.getValue());
            }
        });
        AlcMidiMap.get().register(MODULE, c.sizeSlider);
        AlcMidiMap.get().register(MODULE, c.speedSlider);
    }

    AlcSubSlider sizeSlider() {
        installControls();
        return sizeSlider;
    }

    AlcSubSlider speedSlider() {
        installControls();
        return speedSlider;
    }

    // ---------------------------------------------------------------- settings

    int getSize() {
        return Math.max(10, Math.min(100, PREFS.getInt("size", 40)));
    }

    void setSize(int s) {
        PREFS.putInt("size", Math.max(10, Math.min(100, s)));
    }

    int getSpeed() {
        return Math.max(1, Math.min(INSTANT, PREFS.getInt("speed", 2)));
    }

    void setSpeed(int s) {
        PREFS.putInt("speed", Math.max(1, Math.min(INSTANT, s)));
    }

    /** How many of these event times (ms from the start) are due after elapsed ms at this speed */
    static int dueCount(long[] t, long elapsedMs, int speed) {
        if (speed >= INSTANT) {
            return t.length;
        }
        double at = elapsedMs * (double) Math.max(1, speed);
        int n = 0;
        while (n < t.length && t[n] <= at) {
            n++;
        }
        return n;
    }

    // ---------------------------------------------------------------- recording

    private AlcClip recording;
    private long recStart;
    private AlcClip.Stroke recStroke;
    private IdentityHashMap<AlcShape, Boolean> before;

    boolean isRecording() {
        return recording != null;
    }

    void startRecording() {
        AlcCanvas c = Alchemy.canvas;
        recording = new AlcClip();
        recStart = AlcTime.ms();
        recStroke = null;
        before = new IdentityHashMap<AlcShape, Boolean>();
        for (AlcShape s : c.shapes) {
            before.put(s, Boolean.TRUE);
        }
    }

    /** A pen event on the real canvas (not a brush copy's, not a playing Song's) */
    void pen(MouseEvent e, char kind) {
        AlcClip r = recording;
        if (r == null || AlcSongs.get().isFeedingSong()) {
            return;
        }
        AlcCanvas c = Alchemy.canvas;
        java.awt.geom.Point2D.Float p = c.getPenLocation();
        float x = p != null ? p.x : e.getX(), y = p != null ? p.y : e.getY();
        long t = AlcTime.ms() - recStart;
        if (kind == 'P') {
            AlcPlugins pl = Alchemy.plugins;
            AlcModule brush = pl.creates[pl.currentCreate];
            AlcClip.Stroke s = new AlcClip.Stroke();
            s.brush = brush.getName();
            s.fields.putAll(AlcPreviewSandbox.snapshot(brush));
            s.color = c.getColor().getRGB();
            s.alpha = c.getAlpha();
            s.style = c.getStyle();
            s.lineWidth = c.getLineWidth();
            s.blend = c.getBlend();
            r.strokes.add(s);
            recStroke = s;
        } else if (recStroke == null) {
            return;   // a drag or release without its press (recording started mid-stroke)
        }
        recStroke.pens.add(new AlcClip.Pen(kind, t, x, y, c.getPenPressure(), c.getPenType()));
        if (kind == 'R') {
            recStroke = null;
        }
    }

    /** Stop recording and save it as name; null (nothing saved) if nothing was drawn or name is null (cancel) */
    AlcClip stopRecording(String name) throws java.io.IOException {
        AlcClip r = recording;
        recording = null;
        if (r == null || name == null) {
            before = null;
            changed();
            return null;   // not recording, or cancelled
        }
        AlcCanvas c = Alchemy.canvas;
        List<AlcClip.Pen> all = new ArrayList<AlcClip.Pen>();
        for (AlcClip.Stroke s : r.strokes) {
            all.addAll(s.pens);
        }
        if (all.isEmpty()) {
            return null;
        }
        // close a stroke still being drawn
        AlcClip.Stroke last = r.strokes.get(r.strokes.size() - 1);
        AlcClip.Pen lp = last.pens.get(last.pens.size() - 1);
        if (lp.kind != 'R') {
            last.pens.add(new AlcClip.Pen('R', lp.t, lp.x, lp.y, 0, lp.type));
            all.add(last.pens.get(last.pens.size() - 1));
        }
        float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
        for (AlcClip.Pen p : all) {
            x0 = Math.min(x0, p.x);
            y0 = Math.min(y0, p.y);
            x1 = Math.max(x1, p.x);
            y1 = Math.max(y1, p.y);
        }
        float mx = (x0 + x1) / 2, my = (y0 + y1) / 2;
        r.w = Math.max(1, x1 - x0);
        r.h = Math.max(1, y1 - y0);
        // from the centre; long pauses cut short
        java.util.Collections.sort(all, new java.util.Comparator<AlcClip.Pen>() {

            public int compare(AlcClip.Pen a, AlcClip.Pen b) {
                return a.t < b.t ? -1 : a.t > b.t ? 1 : 0;
            }
        });
        long[] t = new long[all.size()];
        for (int i = 0; i < t.length; i++) {
            t[i] = all.get(i).t;
        }
        long first = t[0];
        long[] q = AlcClip.squeezePauses(t, MAX_PAUSE);
        for (int i = 0; i < t.length; i++) {
            AlcClip.Pen p = all.get(i);
            p.t = q[i] - first;
            p.x -= mx;
            p.y -= my;
        }
        // the finished shapes, for brushes that can't run as a copy
        java.awt.geom.AffineTransform toCentre = java.awt.geom.AffineTransform.getTranslateInstance(-mx, -my);
        for (AlcShape s : c.shapes) {
            if (before.containsKey(s) || s.getPath() == null) {
                continue;
            }
            AlcClip.Still st = new AlcClip.Still();
            st.brush = s.brush != null ? s.brush : last.brush;
            java.awt.geom.GeneralPath gp = new java.awt.geom.GeneralPath(s.getPath());
            gp.transform(toCentre);
            st.path = gp;
            st.color = s.getColor() != null ? s.getColor().getRGB() : 0xff000000;
            st.alpha = s.getAlpha();
            st.style = s.getStyle();
            st.blend = s.getBlend();
            st.shading = s.getShading();
            st.shadeDepth = s.getShadeDepth();
            st.travel = s.getTravel();
            st.lineWidth = s.getLineWidth();
            r.stills.add(st);
        }
        before = null;
        r.name = AlcClip.safe(name);
        AlcClip.save(r);
        changed();
        return r;
    }

    // ---------------------------------------------------------------- firing

    private final List<AlcClipRun> runs = new ArrayList<AlcClipRun>();
    private AlcClockTimer timer;

    /** Fire a clip with its centre at (x, y) on the canvas; speed 1-16 or INSTANT */
    AlcClipRun fire(String name, float x, float y, int sizePct, int speed) throws java.io.IOException {
        AlcClip clip = AlcClip.load(name);
        sizePct = Math.max(10, Math.min(100, sizePct));
        speed = Math.max(1, Math.min(INSTANT, speed));
        AlcCanvas c = Alchemy.canvas;
        AlcSongs.get().clip(clip.name, x / Math.max(1, c.getWidth()), y / Math.max(1, c.getHeight()), sizePct, speed);
        // the oldest ones stop animating (their strokes stay)
        int animating = 0;
        for (AlcClipRun r : runs) {
            if (!r.isFrozen()) {
                animating++;
            }
        }
        for (int i = 0; i < runs.size() && animating >= MAX_ANIMATING; i++) {
            if (!runs.get(i).isFrozen()) {
                runs.get(i).freeze();
                animating--;
            }
        }
        final AlcClipRun run = new AlcClipRun(clip, x, y, sizePct, speed);
        runs.add(run);
        run.tick();   // instant clips land now
        undoStep(run);
        if (timer == null) {
            // made here, never inside a brush copy, so it runs with the real canvas
            timer = new AlcClockTimer(16, new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    tickAll();
                }
            });
        }
        timer.start();
        changed();
        return run;
    }

    /** Fire at the pen's spot, with the Size and Speed settings */
    void fireAtPen(String name) throws java.io.IOException {
        fireAt(name, getSize(), getSpeed());
    }

    /** Fire at the pen's spot */
    void fireAt(String name, int size, int speed) throws java.io.IOException {
        Point p = penSpot();
        fire(name, p.x, p.y, size, speed);
    }

    /** Delete a clip (it stops being offered; firings already on the canvas stay) */
    void delete(String name) {
        AlcClip.delete(name);
        AlcMidiMap.get().unbind(MIDI_PREFIX + AlcClip.safe(name));
        changed();
    }

    /** The clips playing now: name, strokes on the canvas, their bounds, and a fingerprint of their shapes */
    List<Object> describeRuns() {
        List<Object> out = new ArrayList<Object>();
        for (AlcClipRun r : runs) {
            List<AlcShape> sh = r.shapes();
            java.awt.geom.Rectangle2D b = null;
            double sig = 0;
            for (AlcShape s : sh) {
                if (s.getPath() == null) {
                    continue;
                }
                java.awt.geom.Rectangle2D sb = s.getPath().getBounds2D();
                b = b == null ? sb : b.createUnion(sb);
                sig += sb.getX() * 3 + sb.getY() * 7 + sb.getWidth() * 11 + sb.getHeight() * 13;
            }
            out.add(org.alchemy.mcp.Json.obj("name", r.clip.name, "strokes", sh.size(), "animating", !r.isFrozen(),
                    "x", b == null ? 0 : Math.round(b.getX()), "y", b == null ? 0 : Math.round(b.getY()),
                    "w", b == null ? 0 : Math.round(b.getWidth()), "h", b == null ? 0 : Math.round(b.getHeight()),
                    "fingerprint", Math.round(sig)));
        }
        return out;
    }

    /** Where the pointer is over the canvas; else where it last was; else the centre */
    private Point penSpot() {
        AlcCanvas c = Alchemy.canvas;
        int w = c.getWidth(), h = c.getHeight();
        try {
            PointerInfo pi = MouseInfo.getPointerInfo();
            if (pi != null && c.isShowing()) {
                Point s = pi.getLocation();
                Point o = c.getLocationOnScreen();
                int x = s.x - o.x, y = s.y - o.y;
                if (x >= 0 && y >= 0 && x < w && y < h) {
                    return new Point(x, y);
                }
            }
        } catch (Exception headless) {
            // no pointer to ask (headless, or the window is closing)
        }
        java.awt.geom.Point2D.Float pen = c.getPenLocation();
        if (pen != null && pen.x >= 0 && pen.y >= 0 && pen.x < w && pen.y < h && (pen.x != 0 || pen.y != 0)) {
            return new Point(Math.round(pen.x), Math.round(pen.y));
        }
        return new Point(w / 2, h / 2);
    }

    private void undoStep(final AlcClipRun run) {
        final List<AlcShape> taken = new ArrayList<AlcShape>();
        AlcHistory.record("Clip " + run.clip.name, null, new Runnable() {

            public void run() {
                run.freeze();
                AlcCanvas c = Alchemy.canvas;
                IdentityHashMap<AlcShape, Boolean> mine = new IdentityHashMap<AlcShape, Boolean>();
                for (AlcShape s : run.shapes()) {
                    mine.put(s, Boolean.TRUE);
                }
                taken.clear();
                for (int i = 0; i < c.shapes.size(); i++) {
                    if (mine.containsKey(c.shapes.get(i))) {
                        taken.add(c.shapes.get(i));
                    }
                }
                for (AlcShape s : taken) {
                    c.removeOutsideStroke(s);
                }
                c.redraw(true);
            }
        }, new Runnable() {

            public void run() {
                AlcCanvas c = Alchemy.canvas;
                for (AlcShape s : taken) {
                    c.addOutsideStroke(s);
                }
                c.redraw(true);
            }
        });
    }

    private void tickAll() {
        for (int i = 0; i < runs.size(); i++) {
            AlcClipRun r = runs.get(i);
            try {
                r.tick();
            } catch (Throwable t) {
                // a clip must never stop the show
                System.err.println("Kinseam Clips: " + r.clip.name + " stopped - " + t);
                r.freeze();
            }
        }
        boolean any = false;
        for (int i = runs.size() - 1; i >= 0; i--) {
            if (runs.get(i).done()) {
                runs.remove(i);
                any = true;
            }
        }
        if (runs.isEmpty() && timer != null) {
            timer.stop();
        }
        if (any) {
            changed();
        }
    }

    /** The canvas was cleared: every clip stops */
    void cleared() {
        for (AlcClipRun r : runs) {
            r.freeze();
        }
        runs.clear();
        if (timer != null) {
            timer.stop();
        }
        changed();
    }

    /** Clips still drawing or animating */
    int running() {
        int n = 0;
        for (AlcClipRun r : runs) {
            if (!r.isFrozen()) {
                n++;
            }
        }
        return n;
    }

    String status() {
        if (recording != null) {
            return "Recording a clip: " + recording.strokes.size() + (recording.strokes.size() == 1 ? " stroke" : " strokes");
        }
        int n = running();
        return n == 0 ? "No clips playing" : n + (n == 1 ? " clip" : " clips") + " drawing or animating";
    }

    // ---------------------------------------------------------------- listeners (the Clips window)

    private final List<Runnable> listeners = new ArrayList<Runnable>();

    void addListener(Runnable r) {
        listeners.add(r);
    }

    void changed() {
        for (Runnable r : new ArrayList<Runnable>(listeners)) {
            r.run();
        }
    }
}
