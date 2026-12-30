/*
 * Frequency Comb - a module for Kinseam (http://al.chemy.org)
 *
 * Draw a stroke and it becomes a live spectrum analyser bent along your line:
 * teeth stand out from the stroke, bass at the start and treble at the end,
 * each tooth as tall as that slice of the music.
 *   Teeth   - a line per tooth (uses Alchemy's line weight)
 *   Skyline - one filled shape, like a city skyline of the spectrum
 *   Mirror  - teeth grow out of both sides of the stroke
 * Strokes stay live until you press Freeze (Enter / MIDI / toolbar), which bakes
 * them exactly as they look at that moment.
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
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import javax.swing.Timer;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.alchemy.core.*;

public class FrequencyComb extends AlcModule implements AlcConstants {

    // ----------------------------------------------------------- Settings
    private int spacing = 8;        // px between teeth (new strokes)
    private int height = 120;       // tallest tooth, px
    private int lowHz = 30, highHz = 16000;
    private int tilt = 40;          // lift the treble, which is naturally quieter
    private int release = 50;       // how slowly teeth fall back
    private boolean mirror = false;
    private boolean skyline = false;
    private boolean flip = false;   // grow on the other side of the stroke

    // -------------------------------------------------------------- State
    private static class Comb {

        float[] x, y, nx, ny;     // tooth roots and normals
        float[] value;            // smoothed levels
        AlcShape shape;
        boolean skyline, mirror, flip;
    }
    private final List<Comb> combs = new ArrayList<Comb>();   // newest last
    /** undone or cleared strokes: an Undo or a Redo brings every one back moving */
    private final AlcUndone<Comb> undone = new AlcUndone<Comb>() {

        @Override
        protected AlcShape anchor(Comb c) {
            return c.shape;
        }
    };
    private final List<Point2D.Float> drawing = new ArrayList<Point2D.Float>();
    private AlcShape preview;

    private AlcToolBarSubSection subToolBarSection;
    private Timer timer;
    private long lastFrame;

    public FrequencyComb() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                combs.clear();
                undone.clear();
            }
        });
        timer = new AlcClockTimer(33, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                animate();
            }
        });
        lastFrame = AlcTime.ms();
        timer.start();
    }

    @Override
    protected void reselect() {
        toolBar.addSubToolBarSection(subToolBarSection);
        // keeps animating while other brushes are used, like Pulse Dots
    }

    @Override
    protected void cleared() {
        undone.cleared(combs);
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
        subToolBarSection.add(slider("Height", "Tallest tooth in pixels", 10, 500, height, new IntSetter() {

            public void set(int v) {
                height = v;
            }
        }));
        subToolBarSection.add(slider("Spacing", "Pixels between teeth (new strokes)", 3, 60, spacing, new IntSetter() {

            public void set(int v) {
                spacing = v;
            }
        }));
        subToolBarSection.add(slider("Low", "Frequency at the start of the stroke, Hz", 20, 1000, lowHz, new IntSetter() {

            public void set(int v) {
                lowHz = v;
            }
        }));
        subToolBarSection.add(slider("High", "Frequency at the end of the stroke, Hz", 1000, 20000, highHz, new IntSetter() {

            public void set(int v) {
                highHz = v;
            }
        }));
        subToolBarSection.add(slider("Tilt", "Boost the treble end, which is naturally quieter", 0, 100, tilt, new IntSetter() {

            public void set(int v) {
                tilt = v;
            }
        }));
        subToolBarSection.add(slider("Release", "How slowly teeth fall back down", 0, 100, release, new IntSetter() {

            public void set(int v) {
                release = v;
            }
        }));
        subToolBarSection.add(toggle("Mirror", "Teeth on both sides of the stroke (new strokes)", mirror, new IntSetter() {

            public void set(int v) {
                mirror = v == 1;
            }
        }));
        subToolBarSection.add(toggle("Flip", "Teeth on the other side of the stroke (new strokes)", flip, new IntSetter() {

            public void set(int v) {
                flip = v == 1;
            }
        }));
        subToolBarSection.add(toggle("Skyline", "One filled shape instead of separate teeth (new strokes)", skyline, new IntSetter() {

            public void set(int v) {
                skyline = v == 1;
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
        Comb c = build();
        drawing.clear();
        if (c != null) {
            combs.add(c);
            canvas.shapes.add(c.shape);
            update(c, 0);
        }
        canvas.requestRedraw();
    }

    /** Resample the drawn stroke into evenly spaced tooth roots with smooth normals. */
    private Comb build() {
        int n = drawing.size();
        if (n < 2) {
            return null;
        }
        float[] cum = new float[n];
        for (int i = 1; i < n; i++) {
            cum[i] = cum[i - 1] + (float) drawing.get(i).distance(drawing.get(i - 1));
        }
        float length = cum[n - 1];
        int count = (int) (length / spacing) + 1;
        if (count < 3) {
            return null;
        }
        Comb c = new Comb();
        c.x = new float[count];
        c.y = new float[count];
        c.nx = new float[count];
        c.ny = new float[count];
        c.value = new float[count];
        c.mirror = mirror;
        c.skyline = skyline;
        c.flip = flip;
        int seg = 1;
        for (int i = 0; i < count; i++) {
            float d = Math.min(length, i * spacing);
            while (seg < n - 1 && cum[seg] < d) {
                seg++;
            }
            Point2D.Float a = drawing.get(seg - 1), b = drawing.get(seg);
            float sl = cum[seg] - cum[seg - 1];
            float t = sl > 0 ? (d - cum[seg - 1]) / sl : 0;
            c.x[i] = a.x + (b.x - a.x) * t;
            c.y[i] = a.y + (b.y - a.y) * t;
        }
        // Normals from neighbours, smoothed so teeth fan out evenly around curves
        for (int i = 0; i < count; i++) {
            int i0 = Math.max(0, i - 2), i1 = Math.min(count - 1, i + 2);
            float dx = c.x[i1] - c.x[i0], dy = c.y[i1] - c.y[i0];
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            if (len < 1e-3f) {
                len = 1;
                dx = 1;
            }
            float s = c.flip ? -1 : 1;
            c.nx[i] = s * dy / len;
            c.ny[i] = s * -dx / len;
        }
        c.shape = new AlcShape(new GeneralPath());
        c.shape.setStyle(c.skyline ? STYLE_FILL : STYLE_STROKE);
        return c;
    }

    // ---------------------------------------------------------- Animation

    private void animate() {
        long now = AlcTime.ms();
        float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        if (undone.none(combs)) {
            return;
        }
        // Drop combs removed by undo / clear
        IdentityHashMap<AlcShape, Boolean> onCanvas = AlcStrokeRecorder.onCanvas();
        final List<Comb> todo = new ArrayList<Comb>();
        Iterator<Comb> it = combs.iterator();
        while (it.hasNext()) {
            Comb c = it.next();
            if (!onCanvas.containsKey(c.shape)) {
                undone.keep(c);
                it.remove();
            } else {
                todo.add(c);
            }
        }
        // Kinseam: every stroke stays alive, however many there are, so they are worked out side by side on all cores
        final float step = dt;
        AlcParallel.forEach(todo.size(), new java.util.function.IntConsumer() {

            public void accept(int i) {
                update(todo.get(i), step);
            }
        });
        canvas.requestRedraw();
    }

    private void update(Comb c, float dt) {
        int count = c.x.length;
        float lo = Math.max(10, Math.min(lowHz, highHz - 10));
        float hi = Math.max(lo + 10, highHz);
        float ratio = (float) Math.pow(hi / lo, 1.0 / count);
        // release: 0 -> instant fall, 100 -> very slow
        float fall = (float) Math.exp(-dt * (2 + (100 - release) * 0.3f));
        for (int i = 0; i < count; i++) {
            float f0 = (float) (lo * Math.pow(ratio, i));
            float v = audio.getRange(f0, f0 * ratio * 1.2f);
            float t = count > 1 ? i / (float) (count - 1) : 0;
            v *= 1f + (tilt / 100f) * 2.5f * t;
            v = Math.min(1f, v);
            c.value[i] = v > c.value[i] ? v : c.value[i] * fall + v * (1 - fall);
        }

        GeneralPath p = new GeneralPath();
        if (c.skyline) {
            // outer edge forward, inner edge (stroke or mirror) back
            for (int i = 0; i < count; i++) {
                float l = len(c, i);
                float x = c.x[i] + c.nx[i] * l, y = c.y[i] + c.ny[i] * l;
                if (i == 0) {
                    p.moveTo(x, y);
                } else {
                    p.lineTo(x, y);
                }
            }
            for (int i = count - 1; i >= 0; i--) {
                float l = c.mirror ? -len(c, i) : 0;
                p.lineTo(c.x[i] + c.nx[i] * l, c.y[i] + c.ny[i] * l);
            }
            p.closePath();
        } else {
            for (int i = 0; i < count; i++) {
                float l = Math.max(0.5f, len(c, i));
                float b = c.mirror ? -l : 0;
                p.moveTo(c.x[i] + c.nx[i] * b, c.y[i] + c.ny[i] * b);
                p.lineTo(c.x[i] + c.nx[i] * l, c.y[i] + c.ny[i] * l);
            }
        }
        c.shape.setPath(p);
    }

    private float len(Comb c, int i) {
        return height * (float) Math.pow(c.value[i], 0.8);
    }
}
