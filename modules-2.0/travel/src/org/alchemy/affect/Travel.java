/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Travel (affect)
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.affect;

import java.awt.Color;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.GeneralPath;
import java.awt.geom.PathIterator;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import javax.swing.Timer;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.alchemy.core.*;

/**
 * Travel (Affect): on the beat, a bright pulse runs along every stroke drawn while it is on,
 * from where the pen started to where it lifted (or back, or both ways in turn). Each stroke
 * gets one light shape of its own, made with the stroke (so Undo takes both), which is empty
 * between pulses. The stroke itself is never changed.
 */
public class Travel extends AlcModule implements AlcConstants {

    static final String[] TRIGGERS = {"Kick", "Snare", "Hat", "Beat", "1/8", "Bar"};
    static final String[] DIRECTIONS = {"Forward", "Back", "Both ways"};
    static final String[] COLOURS = {"White", "Stroke colour", "Second colour"};

    // ---- Settings
    private int trigger = 0;
    private int amount = 100;    // % of strokes that run on each hit
    private int speed = 500;     // ms to run the whole stroke
    private int tail = 25;       // % of the stroke lit at once
    private int size = 4;        // light width px
    private int direction = 0;
    private int colour = 0;

    private static final int MAX_STROKES = 100000;   // every stroke stays alive; this only stops a runaway

    /** One gesture's shapes and its light */
    private static final class Run {

        final IdentityHashMap<AlcShape, Boolean> before;
        final List<AlcShape> shapes = new ArrayList<AlcShape>();
        final List<GeneralPath> seen = new ArrayList<GeneralPath>();
        List<float[]> lines;     // polylines: x, y, cumulative length
        AlcShape light;
        boolean adopted, back;
        long start = -1;
        int alpha = 255;

        Run(IdentityHashMap<AlcShape, Boolean> before) {
            this.before = before;
        }
    }
    private final List<Run> runs = new ArrayList<Run>();
    /** undone or cleared strokes: an Undo or a Redo brings every one back moving */
    private final AlcUndone<Run> undone = new AlcUndone<Run>() {

        @Override
        protected AlcShape anchor(Run r) {
            return r.light;
        }

        @Override
        protected void back(Run r) {
            lights.put(r.light, Boolean.TRUE);
        }
    };
    private final IdentityHashMap<AlcShape, Boolean> lights = new IdentityHashMap<AlcShape, Boolean>();
    private Run pending;
    private final Random random = new Random(0x7EA7E1);
    private int lastKick, lastSnare, lastHat;
    private final long[] lastTick = {Long.MAX_VALUE};
    private AlcToolBarSubSection subToolBarSection;
    private Timer timer;

    public Travel() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        lastKick = audio.getKickCount();
        lastSnare = audio.getSnareCount();
        lastHat = audio.getHatCount();
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                for (Run r : runs) {
                    r.start = -1;
                    if (r.light != null) {
                        r.light.setPath(new GeneralPath());
                    }
                }
                runs.clear();
                undone.clear();
            }
        });
        timer = new AlcClockTimer(16, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                animate();
            }
        });
        timer.start();
    }

    @Override
    protected void reselect() {
        toolBar.addSubToolBarSection(subToolBarSection);
        if (!timer.isRunning()) {
            timer.start();
        }
    }

    /** Turned off: the lights go out; strokes drawn from now on don't travel */
    @Override
    protected void deselect() {
        for (Run r : runs) {
            if (r.light != null) {
                r.light.setPath(new GeneralPath());
            }
        }
        runs.clear();
        undone.clear();
        timer.stop();
        canvas.requestRedraw();
    }

    @Override
    protected void cleared() {
        undone.cleared(runs);
        lights.clear();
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

    private AlcSubComboBox list(String name, String tip, String[] items, int v, final IntSetter setter) {
        final AlcSubComboBox b = new AlcSubComboBox(name);
        for (String i : items) {
            b.addItem(i);
        }
        b.setSelectedIndex(v);
        b.setToolTipText(tip);
        b.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (b.getSelectedIndex() >= 0) {
                    setter.set(b.getSelectedIndex());
                }
            }
        });
        return b;
    }

    private void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);
        subToolBarSection.add(list("On", "What sends a light along the strokes: a drum or the tempo clock", TRIGGERS, trigger, new IntSetter() {

            public void set(int v) {
                trigger = v;
            }
        }));
        subToolBarSection.add(list("Way", "Forward: from where the pen started. Back: from where it lifted. Both ways: in turn",
                DIRECTIONS, direction, new IntSetter() {

            public void set(int v) {
                direction = v;
            }
        }));
        subToolBarSection.add(list("Light", "The light's colour (new strokes)", COLOURS, colour, new IntSetter() {

            public void set(int v) {
                colour = v;
            }
        }));
        subToolBarSection.add(slider("Amount", "How many of the strokes light up on each hit", 0, 100, amount, new IntSetter() {

            public void set(int v) {
                amount = v;
            }
        }));
        subToolBarSection.add(slider("Speed", "How long the light takes to run the whole stroke, ms", 80, 3000, speed, new IntSetter() {

            public void set(int v) {
                speed = v;
            }
        }));
        subToolBarSection.add(slider("Tail", "How much of the stroke is lit at once, %", 3, 80, tail, new IntSetter() {

            public void set(int v) {
                tail = v;
            }
        }));
        subToolBarSection.add(slider("Size", "How thick the light is, px (new strokes)", 1, 24, size, new IntSetter() {

            public void set(int v) {
                size = v;
            }
        }));
    }

    // ------------------------------------------------------------ Strokes

    @Override
    public void mousePressed(MouseEvent e) {
        pending = new Run(committed());
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        final Run r = pending;
        pending = null;
        if (r == null) {
            return;
        }
        // the light is made with the stroke, so the stroke's Undo takes it too
        Color c = colour == 1 ? canvas.getColor() : colour == 2 ? canvas.getSecondColor() : Color.WHITE;
        r.light = new AlcShape(new GeneralPath(), c, 255, STYLE_STROKE, size);
        lights.put(r.light, Boolean.TRUE);
        canvas.affectShapes.add(r.light);
        if (canvas.createShapes.isEmpty()) {
            canvas.commitShapes();
        }
        runs.add(r);
        while (runs.size() > MAX_STROKES) {
            runs.remove(0);
        }
        // the brush (and delayed echoes) may still add shapes for a moment
        Timer t = new Timer(200, new ActionListener() {

            public void actionPerformed(ActionEvent ev) {
                adopt(r);
            }
        });
        t.setRepeats(false);
        t.start();
    }

    private void adopt(Run r) {
        for (AlcShape s : AlcStrokeRecorder.onCanvas().keySet()) {
            if (!r.before.containsKey(s) && !lights.containsKey(s) && s.getPath() != null) {
                r.shapes.add(s);
            }
        }
        r.adopted = true;
        flatten(r);
    }

    /** The gesture's shapes as polylines with their running length */
    private static void flatten(Run r) {
        r.lines = new ArrayList<float[]>();
        r.seen.clear();
        for (AlcShape s : r.shapes) {
            r.seen.add(s.getPath());
            PathIterator pi = s.getPath().getPathIterator(null, 1.0);
            float[] c = new float[6];
            float[] buf = new float[96];
            int n = 0;
            float len = 0, lx = 0, ly = 0;
            while (!pi.isDone()) {
                int type = pi.currentSegment(c);
                if (type == PathIterator.SEG_MOVETO && n > 0) {
                    if (n >= 6) {
                        r.lines.add(java.util.Arrays.copyOf(buf, n));
                    }
                    n = 0;
                    len = 0;
                }
                if (type == PathIterator.SEG_MOVETO || type == PathIterator.SEG_LINETO) {
                    if (n > 0) {
                        len += (float) Math.hypot(c[0] - lx, c[1] - ly);
                    }
                    if (n + 3 > buf.length) {
                        buf = java.util.Arrays.copyOf(buf, buf.length * 2);
                    }
                    buf[n++] = c[0];
                    buf[n++] = c[1];
                    buf[n++] = len;
                    lx = c[0];
                    ly = c[1];
                }
                pi.next();
            }
            if (n >= 6) {
                r.lines.add(java.util.Arrays.copyOf(buf, n));
            }
        }
    }

    /**
     * What was on the canvas before this stroke. Affects hear the pen go down after the brush,
     * which may already have made the stroke's first shape (in createShapes): that one is new.
     */
    private IdentityHashMap<AlcShape, Boolean> committed() {
        IdentityHashMap<AlcShape, Boolean> m = new IdentityHashMap<AlcShape, Boolean>();
        for (AlcShape s : canvas.shapes) {
            m.put(s, Boolean.TRUE);
        }
        return m;
    }

    // ---------------------------------------------------------- Animation

    private boolean fired() {
        int k = audio.getKickCount(), s = audio.getSnareCount(), h = audio.getHatCount();
        boolean kick = k != lastKick, snare = s != lastSnare, hat = h != lastHat;
        lastKick = k;
        lastSnare = s;
        lastHat = h;
        switch (trigger) {
            case 1: return snare;
            case 2: return hat;
            case 3: return AlcAudioClock.get().ticked(3, lastTick);
            case 4: return AlcAudioClock.get().ticked(5, lastTick);
            case 5: return AlcAudioClock.get().ticked(1, lastTick);
            default: return kick;
        }
    }

    private void animate() {
        long now = AlcTime.ms();
        boolean hit = fired();
        if (undone.none(runs)) {
            return;
        }
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        boolean changed = false;
        Iterator<Run> it = runs.iterator();
        while (it.hasNext()) {
            Run r = it.next();
            if (!r.adopted || r.light == null) {
                continue;
            }
            if (!on.containsKey(r.light)) {
                if (r.start >= 0) {
                    r.start = -1;
                }
                continue;   // undone: it may come back with Redo
            }
            if (hit && random.nextInt(100) < amount) {
                r.start = now;
                r.back = direction == 1 || (direction == 2 && !r.back);   // Both ways: turn about each run
            }
            if (r.start < 0) {
                continue;
            }
            // a brush may still be moving its stroke: follow it
            for (int i = 0; i < r.shapes.size(); i++) {
                if (r.shapes.get(i).getPath() != r.seen.get(i)) {
                    flatten(r);
                    break;
                }
            }
            float t = (now - r.start) / (float) Math.max(80, speed);
            float tl = tail / 100f;
            if (t > 1f + tl) {
                r.start = -1;
                r.light.setPath(new GeneralPath());
                changed = true;
                continue;
            }
            // the lit part runs from head - tail to head; it fades in and out at the ends
            float head = t * (1f + tl), from = head - tl;
            GeneralPath p = new GeneralPath();
            for (float[] l : r.lines) {
                segment(p, l, Math.max(0, from), Math.min(1, head), r.back);
            }
            int a = (int) (255 * Math.min(1f, Math.min(t * 8f, (1f + tl - t) * 6f)));
            r.light.setAlpha(Math.max(0, Math.min(255, a)));
            r.light.setPath(p);
            changed = true;
        }
        if (changed) {
            canvas.requestRedraw();
        }
    }

    /** The part of a polyline between two shares of its length (from its end if back) */
    private static void segment(GeneralPath p, float[] l, float a, float b, boolean back) {
        if (b <= a) {
            return;
        }
        float total = l[l.length - 1];
        if (total <= 0) {
            return;
        }
        float s0 = (back ? 1 - b : a) * total, s1 = (back ? 1 - a : b) * total;
        boolean started = false;
        for (int i = 3; i < l.length; i += 3) {
            float d0 = l[i - 1], d1 = l[i + 2];
            if (d1 < s0 || d0 > s1 || d1 <= d0) {
                continue;
            }
            float u0 = Math.max(0, (s0 - d0) / (d1 - d0)), u1 = Math.min(1, (s1 - d0) / (d1 - d0));
            float x0 = l[i - 3] + (l[i] - l[i - 3]) * u0, y0 = l[i - 2] + (l[i + 1] - l[i - 2]) * u0;
            float x1 = l[i - 3] + (l[i] - l[i - 3]) * u1, y1 = l[i - 2] + (l[i + 1] - l[i - 2]) * u1;
            if (!started) {
                p.moveTo(x0, y0);
                started = true;
            }
            p.lineTo(x1, y1);
        }
    }
}
