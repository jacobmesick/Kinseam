/*
 * Oscilloscope Ribbon - a module for Kinseam (http://al.chemy.org)
 *
 * Draw a stroke and the raw audio waveform rides along it, like an
 * oscilloscope bent to your line.
 *   Ribbon   - a filled band (the waveform mirrored) instead of a single line
 *   Feedback - every frame leaves an echo behind that drifts outward and fades,
 *              like video feedback; Echoes sets how many, Drift how far they go
 * Strokes stay live until Freeze (Enter / MIDI / toolbar) bakes them - with
 * Feedback on, every echo on screen is baked too.
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import javax.swing.Timer;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.alchemy.core.*;

public class OscilloscopeRibbon extends AlcModule implements AlcConstants {

    // ----------------------------------------------------------- Settings
    private int height = 80;        // px for a full-scale wave
    private int window = 512;       // samples shown along the stroke
    private int smooth = 20;        // temporal smoothing of the wave
    private boolean ribbon = false;
    private boolean feedback = false;
    private int echoes = 20;        // feedback copies kept
    private int drift = 30;         // how far echoes travel outward
    private boolean sync = true;    // trigger on a rising zero crossing so the wave stands still

    // -------------------------------------------------------------- State
    private static class Echo {

        final AlcShape shape;
        final int alpha;
        int age = 0;

        Echo(AlcShape s, int a) {
            shape = s;
            alpha = a;
        }
    }

    private static class Scope {

        float[] x, y, nx, ny, wave;
        float cx, cy;               // centroid, for feedback drift
        AlcShape shape;
        boolean ribbon, feedback;
        final LinkedList<Echo> echoes = new LinkedList<Echo>();
        int alpha;
    }
    private final List<Scope> scopes = new ArrayList<Scope>();
    /** undone or cleared strokes: an Undo or a Redo brings every one back moving */
    private final AlcUndone<Scope> undone = new AlcUndone<Scope>() {

        @Override
        protected AlcShape anchor(Scope s) {
            return s.shape;
        }

        /** the copies it left behind go; it leaves new ones */
        @Override
        protected void back(Scope s) {
            for (Echo e : s.echoes) {
                canvas.shapes.remove(e.shape);
            }
            s.echoes.clear();
        }
    };
    private final List<Point2D.Float> drawing = new ArrayList<Point2D.Float>();
    private AlcShape preview;
    private float[] buffer;

    private AlcToolBarSubSection subToolBarSection;
    private Timer timer;

    public OscilloscopeRibbon() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                scopes.clear();
                undone.clear();
            }
        });
        timer = new AlcClockTimer(33, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                animate();
            }
        });
        timer.start();
    }

    @Override
    protected void reselect() {
        toolBar.addSubToolBarSection(subToolBarSection);
    }

    @Override
    protected void cleared() {
        undone.cleared(scopes);
    }

    // ----------------------------------------------------------------- UI
    private interface IntSetter {

        void set(int v);
    }

    private AlcSubSlider slider(String name, String tip, int min, int max, int v, final IntSetter setter) {
        final AlcSubSlider s = new AlcSubSlider(name, min, max, v);
        s.setToolTipText(tip);
        s.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                setter.set(s.getValue());
            }
        });
        return s;
    }

    private AlcSubToggleButton toggle(String name, String tip, boolean on, final IntSetter setter) {
        final AlcSubToggleButton b = new AlcSubToggleButton(name, null);
        b.setSelected(on);
        b.setToolTipText(tip);
        b.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                setter.set(b.isSelected() ? 1 : 0);
            }
        });
        return b;
    }

    private void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);
        subToolBarSection.add(slider("Height", "Wave height in pixels at full volume", 5, 400, height, new IntSetter() {

            public void set(int v) {
                height = v;
            }
        }));
        subToolBarSection.add(slider("Window", "How much sound fits along the stroke: short = smooth, long = busy", 64, 1024, window, new IntSetter() {

            public void set(int v) {
                window = v;
            }
        }));
        subToolBarSection.add(slider("Smooth", "Calm the wave between frames", 0, 95, smooth, new IntSetter() {

            public void set(int v) {
                smooth = v;
            }
        }));
        subToolBarSection.add(toggle("Sync", "Hold the wave still (like an oscilloscope trigger)", sync, new IntSetter() {

            public void set(int v) {
                sync = v == 1;
            }
        }));
        subToolBarSection.add(toggle("Ribbon", "Filled band instead of a line (new strokes)", ribbon, new IntSetter() {

            public void set(int v) {
                ribbon = v == 1;
            }
        }));
        subToolBarSection.add(toggle("Feedback", "Leave fading echoes that drift outward (new strokes)", feedback, new IntSetter() {

            public void set(int v) {
                feedback = v == 1;
            }
        }));
        subToolBarSection.add(slider("Echoes", "Feedback: how many echoes trail behind", 2, 60, echoes, new IntSetter() {

            public void set(int v) {
                echoes = v;
            }
        }));
        subToolBarSection.add(slider("Drift", "Feedback: how far echoes grow outward (negative values shrink)", -100, 100, drift, new IntSetter() {

            public void set(int v) {
                drift = v;
            }
        }));
    }

    // ------------------------------------------------------------ Drawing

    @Override
    public void mousePressed(MouseEvent e) {
        drawing.clear();
        drawing.add(new Point2D.Float(e.getX(), e.getY()));
        preview = new AlcShape(new Point2D.Float(e.getX(), e.getY()));
        preview.setStyle(STYLE_STROKE);
        preview.setLineWidth(1);
        preview.setAlpha(90);
        canvas.guideShapes.add(preview);
        canvas.redraw();
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        Point2D.Float p = new Point2D.Float(e.getX(), e.getY());
        if (p.distance(drawing.get(drawing.size() - 1)) >= 2) {
            drawing.add(p);
            if (preview != null) {
                preview.curveTo(p);
            }
            canvas.redraw();
        }
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        if (preview != null) {
            canvas.guideShapes.remove(preview);
            preview = null;
        }
        Scope s = build();
        drawing.clear();
        if (s != null) {
            scopes.add(s);
            canvas.shapes.add(s.shape);
            update(s);
        }
        canvas.requestRedraw();
    }

    private Scope build() {
        int n = drawing.size();
        if (n < 2) {
            return null;
        }
        float[] cum = new float[n];
        for (int i = 1; i < n; i++) {
            cum[i] = cum[i - 1] + (float) drawing.get(i).distance(drawing.get(i - 1));
        }
        float length = cum[n - 1];
        int count = (int) (length / 3) + 1;
        if (count < 4) {
            return null;
        }
        Scope s = new Scope();
        s.x = new float[count];
        s.y = new float[count];
        s.nx = new float[count];
        s.ny = new float[count];
        s.wave = new float[count];
        int seg = 1;
        for (int i = 0; i < count; i++) {
            float d = Math.min(length, i * length / (count - 1));
            while (seg < n - 1 && cum[seg] < d) {
                seg++;
            }
            Point2D.Float a = drawing.get(seg - 1), b = drawing.get(seg);
            float sl = cum[seg] - cum[seg - 1];
            float t = sl > 0 ? (d - cum[seg - 1]) / sl : 0;
            s.x[i] = a.x + (b.x - a.x) * t;
            s.y[i] = a.y + (b.y - a.y) * t;
            s.cx += s.x[i] / count;
            s.cy += s.y[i] / count;
        }
        for (int i = 0; i < count; i++) {
            int i0 = Math.max(0, i - 3), i1 = Math.min(count - 1, i + 3);
            float dx = s.x[i1] - s.x[i0], dy = s.y[i1] - s.y[i0];
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            if (len < 1e-3f) {
                len = 1;
                dx = 1;
            }
            s.nx[i] = dy / len;
            s.ny[i] = -dx / len;
        }
        s.ribbon = ribbon;
        s.feedback = feedback;
        s.shape = new AlcShape(new GeneralPath());
        s.shape.setStyle(ribbon ? STYLE_FILL : STYLE_STROKE);
        s.alpha = s.shape.getAlpha();
        return s;
    }

    // ---------------------------------------------------------- Animation

    private void animate() {
        if (undone.none(scopes)) {
            return;
        }
        buffer = audio.getWaveform(buffer);
        IdentityHashMap<AlcShape, Boolean> onCanvas = AlcStrokeRecorder.onCanvas();
        IdentityHashMap<AlcShape, Boolean> gone = new IdentityHashMap<AlcShape, Boolean>();
        final List<Scope> todo = new ArrayList<Scope>();
        Iterator<Scope> it = scopes.iterator();
        while (it.hasNext()) {
            Scope s = it.next();
            if (!onCanvas.containsKey(s.shape)) {
                undone.keep(s);
                for (Echo e : s.echoes) {
                    gone.put(e.shape, Boolean.TRUE);
                }
                it.remove();
                continue;
            }
            if (s.feedback) {
                echo(s, gone);
            }
            todo.add(s);
        }
        // Kinseam: every stroke stays alive, however many there are, so they are worked out side by side on all cores
        AlcParallel.forEach(todo.size(), new java.util.function.IntConsumer() {

            public void accept(int i) {
                update(todo.get(i));
            }
        });
        if (!gone.isEmpty()) {
            Iterator<AlcShape> si = canvas.shapes.iterator();
            while (si.hasNext()) {
                if (gone.containsKey(si.next())) {
                    si.remove();
                }
            }
        }
        canvas.requestRedraw();
    }

    /** Leave a copy of the current wave behind; age, drift and fade the older copies. */
    private void echo(Scope s, IdentityHashMap<AlcShape, Boolean> gone) {
        double grow = 1 + drift * 0.0006;
        AffineTransform t = new AffineTransform();
        t.translate(s.cx, s.cy);
        t.scale(grow, grow);
        t.translate(-s.cx, -s.cy);
        Iterator<Echo> it = s.echoes.iterator();
        while (it.hasNext()) {
            Echo e = it.next();
            e.age++;
            if (e.age >= echoes) {
                gone.put(e.shape, Boolean.TRUE);
                it.remove();
                continue;
            }
            GeneralPath p = e.shape.getPath();
            p.transform(t);
            e.shape.setPath(p);
            float k = 1f - e.age / (float) echoes;
            e.shape.setAlpha(Math.max(1, Math.round(e.alpha * k * k)));
        }
        if (s.shape.getPath() != null && s.shape.getPath().getCurrentPoint() != null) {
            AlcShape copy = s.shape.customClone(new GeneralPath(s.shape.getPath()));
            int a = Math.max(1, s.alpha / 2);
            copy.setAlpha(a);
            // insert just below the live wave so the echoes sit behind it
            int idx = canvas.shapes.indexOf(s.shape);
            canvas.shapes.add(Math.max(0, idx), copy);
            s.echoes.addFirst(new Echo(copy, a));
        }
    }

    private void update(Scope s) {
        int count = s.x.length;
        int size = buffer == null ? 0 : buffer.length;
        int win = Math.min(window, Math.max(16, size / 2));
        int start = Math.max(0, size - win - 1);
        if (sync && size > 0) {
            // newest rising zero crossing that still leaves a full window after it
            for (int i = size - win - 1; i > Math.max(1, size - win - win); i--) {
                if (buffer[i - 1] < 0 && buffer[i] >= 0) {
                    start = i;
                    break;
                }
            }
        }
        float k = smooth / 100f;
        for (int i = 0; i < count; i++) {
            float v = 0;
            if (size > 0) {
                float f = start + win * (i / (float) (count - 1));
                int i0 = Math.min(size - 1, (int) f);
                int i1 = Math.min(size - 1, i0 + 1);
                float fr = f - i0;
                v = buffer[i0] * (1 - fr) + buffer[i1] * fr;
            }
            // taper the ends so the wave meets the stroke
            float t = i / (float) (count - 1);
            float taper = Math.min(1f, Math.min(t, 1 - t) * 12f);
            v *= taper;
            s.wave[i] = s.wave[i] * k + v * (1 - k);
        }
        GeneralPath p = new GeneralPath();
        if (s.ribbon) {
            for (int i = 0; i < count; i++) {
                float w = Math.abs(s.wave[i]) * height + 0.5f;
                float x = s.x[i] + s.nx[i] * w, y = s.y[i] + s.ny[i] * w;
                if (i == 0) {
                    p.moveTo(x, y);
                } else {
                    p.lineTo(x, y);
                }
            }
            for (int i = count - 1; i >= 0; i--) {
                float w = Math.abs(s.wave[i]) * height + 0.5f;
                p.lineTo(s.x[i] - s.nx[i] * w, s.y[i] - s.ny[i] * w);
            }
            p.closePath();
        } else {
            for (int i = 0; i < count; i++) {
                float w = s.wave[i] * height;
                float x = s.x[i] + s.nx[i] * w, y = s.y[i] + s.ny[i] * w;
                if (i == 0) {
                    p.moveTo(x, y);
                } else {
                    p.lineTo(x, y);
                }
            }
        }
        s.shape.setPath(p);
    }
}
