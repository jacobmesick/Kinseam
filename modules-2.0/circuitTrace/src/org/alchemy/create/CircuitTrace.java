/*
 * Circuit Trace - a module for Alchemy (http://al.chemy.org)
 *
 * Draw loosely and the brush lays down straight runs: horizontal, vertical and
 * 45 degrees, turning crisp corners where your hand changes direction - the look
 * of circuit boards and subway maps. Pen pressure (or mouse speed) sets the
 * thickness of each run, a hard press at a corner drops a pad, and Lines draws
 * parallel "bus" traces that turn together. Doglegs and tiny parts add variation,
 * and finished traces can pulse with the bass and shake on the beat.
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.Color;
import java.awt.Point;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import javax.swing.Timer;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.alchemy.core.*;

public class CircuitTrace extends AlcModule implements AlcConstants {

    // ---- Settings
    private int width = 8;            // base thickness
    private int snap = 24;            // how far you stray before it turns
    private int corner = CircuitGeometry.CORNER_CUT;
    private int pad = CircuitGeometry.PAD_DOT;
    private int lines = 1;            // parallel traces
    private int gap = 10;             // space between parallel traces
    private int grid = 0;             // 0 = off
    private boolean spectrum = false; // parallel lines in shifting colours (subway style)
    private boolean pressurePads = true;
    private int jog = 35;             // 0..100 how often runs get a 45 degree dogleg
    private int jogSize = 30;         // 1..100 size of each 45 degree step (50 = original)
    private int cuts = 30;            // 0..100 random empty gaps in the lines
    private int bits = 25;            // 0..100 tiny rectangles along the trace
    private int pulse = 40;           // 0..100 thickness pumps with bass and kicks
    private int shake = 25;           // 0..100 traces jitter on kicks and hats

    /** One drawn stroke: its snapped path plus the settings it was drawn with */
    private static final class Trace {

        List<Point2D.Double> pts;
        double[] w;
        boolean[] hard;
        long seed;
        int corner, pad, jog, jogSize, cuts, bits;
        double gap, scale;
        final List<AlcShape> shapes = new ArrayList<AlcShape>();
        final Random shakeRng = new Random();
        float lastMul = -1, lastShake = -1;
    }
    private Trace drawing;
    /** how many of the newest traces react to the music */
    private final List<Trace> live = new ArrayList<Trace>();
    /** undone or cleared strokes: an Undo or a Redo brings every one back moving */
    private final AlcUndone<Trace> undone = new AlcUndone<Trace>() {

        @Override
        protected AlcShape anchor(Trace t) {
            return t.shapes.isEmpty() ? null : t.shapes.get(0);
        }
    };
    private Timer timer;
    private int lastKick, lastHat;
    private float kickEnv, hatEnv;
    private long lastFrame;

    // ---- State
    private final CircuitGeometry geo = new CircuitGeometry();
    private Point lastPoint;
    private long lastTime;
    private float smoothSpeed = 0;
    private AlcToolBarSubSection subToolBarSection;

    public CircuitTrace() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        lastKick = audio.getKickCount();
        lastHat = audio.getHatCount();
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                settleAll();
            }
        });
        timer = new AlcClockTimer(16, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                animate();
            }
        });
        lastFrame = AlcTime.ms();
        timer.start();
    }

    @Override
    protected void cleared() {
        undone.cleared(live);
    }

    @Override
    protected void reselect() {
        toolBar.addSubToolBarSection(subToolBarSection);
    }

    // ---------------------------------------------------------------- UI

    private void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);

        final AlcSubSlider widthSlider = new AlcSubSlider("Width", 1, 60, width);
        widthSlider.setToolTipText("Trace thickness (pen pressure or mouse speed varies it)");
        widthSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                width = widthSlider.getValue();
            }
        });
        subToolBarSection.add(widthSlider);

        final AlcSubSlider snapSlider = new AlcSubSlider("Snap", 4, 120, snap);
        snapSlider.setToolTipText("How far your hand must stray before the trace turns a corner: low = many short runs, high = long clean runs");
        snapSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                snap = snapSlider.getValue();
            }
        });
        subToolBarSection.add(snapSlider);

        final AlcSubComboBox cornerBox = new AlcSubComboBox("Corners");
        cornerBox.addItem("Cut 45");
        cornerBox.addItem("Sharp");
        cornerBox.addItem("Round");
        cornerBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                int i = cornerBox.getSelectedIndex();
                corner = i == 0 ? CircuitGeometry.CORNER_CUT : i == 1 ? CircuitGeometry.CORNER_SHARP : CircuitGeometry.CORNER_ROUND;
            }
        });
        subToolBarSection.add(cornerBox);

        final AlcSubComboBox padBox = new AlcSubComboBox("Ends");
        padBox.addItem("Dot");
        padBox.addItem("Square");
        padBox.addItem("Ring");
        padBox.addItem("Plain");
        padBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                int i = padBox.getSelectedIndex();
                pad = i == 0 ? CircuitGeometry.PAD_DOT : i == 1 ? CircuitGeometry.PAD_SQUARE
                        : i == 2 ? CircuitGeometry.PAD_RING : CircuitGeometry.PAD_NONE;
            }
        });
        subToolBarSection.add(padBox);

        final AlcSubToggleButton pressButton = new AlcSubToggleButton("Press Pads", null);
        pressButton.setSelected(pressurePads);
        pressButton.setToolTipText("Press hard as the trace turns to leave a pad on that corner (pen tablets)");
        pressButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                pressurePads = pressButton.isSelected();
            }
        });
        subToolBarSection.add(pressButton);

        final AlcSubSlider linesSlider = new AlcSubSlider("Lines", 1, 8, lines);
        linesSlider.setToolTipText("Parallel traces that turn together, like a bus on a circuit board or subway lines");
        linesSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                lines = linesSlider.getValue();
            }
        });
        subToolBarSection.add(linesSlider);

        final AlcSubSlider gapSlider = new AlcSubSlider("Gap", 0, 60, gap);
        gapSlider.setToolTipText("Space between parallel traces");
        gapSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                gap = gapSlider.getValue();
            }
        });
        subToolBarSection.add(gapSlider);

        final AlcSubToggleButton spectrumButton = new AlcSubToggleButton("Spectrum", null);
        spectrumButton.setToolTipText("Give each parallel line its own colour, stepping around the colour wheel");
        spectrumButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                spectrum = spectrumButton.isSelected();
            }
        });
        subToolBarSection.add(spectrumButton);

        subToolBarSection.add(AlcSubControls.slider("Jogs", "How often straight runs break into segments with 45 degree doglegs", 0, 100, jog, new AlcSubControls.Setter() {

            public void set(int v) {
                jog = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Jog Size", "How big each 45 degree step is: small nicks to big doglegs", 1, 100, jogSize, new AlcSubControls.Setter() {

            public void set(int v) {
                jogSize = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Gaps", "Random empty cuts in the lines", 0, 100, cuts, new AlcSubControls.Setter() {

            public void set(int v) {
                cuts = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Bits", "Tiny rectangles along the trace, like parts on a circuit board", 0, 100, bits, new AlcSubControls.Setter() {

            public void set(int v) {
                bits = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Pulse", "Thickness pumps with the bass and kick drum (0 = still)", 0, 100, pulse, new AlcSubControls.Setter() {

            public void set(int v) {
                pulse = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Shake", "Traces jitter on kicks and hi-hats (0 = still)", 0, 100, shake, new AlcSubControls.Setter() {

            public void set(int v) {
                shake = v;
            }
        }));

        final AlcSubSlider gridSlider = new AlcSubSlider("Grid", 0, 80, grid);
        gridSlider.setToolTipText("Lock corners to an invisible grid so separate traces line up (0 = off)");
        gridSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                grid = gridSlider.getValue();
            }
        });
        subToolBarSection.add(gridSlider);
    }

    // ----------------------------------------------------------- Drawing

    private boolean usingPen() {
        return canvas.getPenType() == PEN_STYLUS && canvas.getPenPressure() > 0.0001f;
    }

    /** 0..1 "pressure": the pen's, or for a mouse, slower = heavier (like ink) */
    private float pressure(Point p) {
        if (usingPen()) {
            return Math.min(1f, canvas.getPenPressure());
        }
        long now = AlcTime.ms();
        if (lastPoint != null) {
            float dt = Math.max(1, now - lastTime);
            float speed = (float) p.distance(lastPoint) / dt;   // px per ms
            smoothSpeed = smoothSpeed * 0.8f + speed * 0.2f;
        }
        lastPoint = p;
        lastTime = now;
        return Math.max(0f, Math.min(1f, 1f - smoothSpeed / 3f));
    }

    private double widthFor(float pr) {
        return Math.max(1, width * (0.35 + 0.9 * pr));
    }

    @Override
    public void mousePressed(MouseEvent e) {
        Point p = e.getPoint();
        lastPoint = null;
        smoothSpeed = 0;
        geo.snap = snap;
        geo.minRun = Math.max(6, snap * 0.6);
        geo.grid = grid;
        geo.start(p.x, p.y, widthFor(usingPen() ? canvas.getPenPressure() : 0.6f));
        lastPoint = p;
        lastTime = AlcTime.ms();
        Trace t = new Trace();
        t.seed = System.nanoTime();
        t.corner = corner;
        t.pad = pad;
        t.jog = jog;
        t.jogSize = jogSize;
        t.cuts = cuts;
        t.bits = bits;
        t.gap = gap;
        t.scale = Math.max(3, width);
        Color base = canvas.getColor();
        float[] hsb = Color.RGBtoHSB(base.getRed(), base.getGreen(), base.getBlue(), null);
        for (int i = 0; i < lines; i++) {
            Color c = base;
            if (spectrum && lines > 1) {
                float h = hsb[0] + i / (float) lines;
                c = Color.getHSBColor(h - (float) Math.floor(h), Math.max(0.6f, hsb[1]), Math.max(0.7f, hsb[2]));
            }
            AlcShape s = new AlcShape(new GeneralPath(), c, canvas.getAlpha(), STYLE_FILL, 1);
            t.shapes.add(s);
            canvas.createShapes.add(s);
        }
        drawing = t;
        capture(t);
        build(t, 1, 0, 0, 0);
        canvas.redraw();
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        if (drawing == null) {
            return;
        }
        Point p = e.getPoint();
        float pr = pressure(p);
        geo.add(p.x, p.y, widthFor(pr), pressurePads && usingPen() && pr > 0.75f);
        capture(drawing);
        build(drawing, 1, 0, 0, 0);
        canvas.redraw();
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        if (drawing == null) {
            return;
        }
        capture(drawing);
        build(drawing, 1, 0, 0, 0);
        live.add(drawing);
        drawing = null;
        canvas.commitShapes();
        canvas.redraw();
    }

    /** Copy the snapped path out of the geometry into the trace */
    private void capture(Trace t) {
        t.pts = new ArrayList<Point2D.Double>(geo.polyline());
        int runs = Math.max(1, t.pts.size() - 1);
        t.w = new double[runs];
        for (int i = 0; i < runs; i++) {
            t.w[i] = geo.widthOf(i);
        }
        t.hard = new boolean[t.pts.size()];
        for (int i = 0; i < t.pts.size() && i < geo.pressed.size(); i++) {
            t.hard[i] = geo.pressed.get(i);
        }
    }

    /**
     * Rebuild every parallel line of a trace.
     * @param mul    thickness multiplier (pulse)
     * @param dx     shake offset
     * @param dy     shake offset
     * @param side   sideways shake (keeps every angle at 45/90 degrees)
     */
    private void build(Trace t, double mul, double dx, double dy, double side) {
        CircuitGeometry.Built b = CircuitGeometry.jogs(t.pts, t.w, t.hard, t.seed, t.jog / 100.0, t.scale, t.jogSize / 50.0);
        double[] w = b.w;
        if (mul != 1) {
            w = new double[b.w.length];
            for (int i = 0; i < w.length; i++) {
                w[i] = b.w[i] * mul;
            }
        }
        double maxW = 0;
        for (double v : t.w) {
            maxW = Math.max(maxW, v);
        }
        double spacing = maxW + t.gap;
        List<Point2D.Double> pts = b.pts;
        if (dx != 0 || dy != 0) {
            pts = new ArrayList<Point2D.Double>(b.pts.size());
            for (Point2D.Double q : b.pts) {
                pts.add(new Point2D.Double(q.x + dx, q.y + dy));
            }
        }
        int n = t.shapes.size();
        for (int i = 0; i < n; i++) {
            double off = (i - (n - 1) / 2.0) * spacing + side * (i % 2 == 0 ? 1 : -0.6);
            List<Point2D.Double> line = CircuitGeometry.offset(pts, off);
            GeneralPath gp = CircuitGeometry.outline(line, w, b.hard, t.corner, t.pad, 2.2,
                    t.seed + i * 131L, t.cuts / 100.0, t.scale);
            CircuitGeometry.bits(gp, line, w, t.seed + i * 977L, t.bits / 20.0, t.scale);
            t.shapes.get(i).setPath(gp);
        }
    }

    // ---------------------------------------------------------- Music

    private void animate() {
        long now = AlcTime.ms();
        float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        int k = audio.getKickCount(), h = audio.getHatCount();
        if (k != lastKick) {
            lastKick = k;
            kickEnv = 1f;
        }
        if (h != lastHat) {
            lastHat = h;
            hatEnv = 1f;
        }
        kickEnv *= (float) Math.exp(-dt * 7);
        hatEnv *= (float) Math.exp(-dt * 14);
        if (undone.none(live)) {
            return;
        }
        float bass = audio.getBass(), high = audio.getHigh();
        // how much each control moves the traces right now
        float mul = 1f + (pulse / 100f) * (0.9f * kickEnv + 0.7f * bass);
        float amp = (shake / 100f) * (14f * kickEnv + 6f * hatEnv + 3f * high);
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        boolean changed = false;
        final List<Trace> todo = new ArrayList<Trace>();
        final List<double[]> shakes = new ArrayList<double[]>();
        Iterator<Trace> it = live.iterator();
        while (it.hasNext()) {
            Trace t = it.next();
            if (t.shapes.isEmpty() || !on.containsKey(t.shapes.get(0))) {
                undone.keep(t);
                it.remove();   // erased, undone or pushed out by the layer limit
                continue;
            }
            // settle when quiet: no rebuild if nothing visible would change
            if (Math.abs(mul - t.lastMul) < 0.01f && amp < 0.3f && t.lastShake < 0.3f) {
                continue;
            }
            Random r = t.shakeRng;
            double dx = (r.nextFloat() * 2 - 1) * amp, dy = (r.nextFloat() * 2 - 1) * amp;
            double side = (r.nextFloat() * 2 - 1) * amp * 0.6;
            todo.add(t);
            shakes.add(new double[]{mul, dx, dy, side});
            t.lastMul = mul;
            t.lastShake = amp;
            changed = true;
        }
        // Kinseam: every stroke stays alive, however many there are, so they are worked out side by side on all cores
        AlcParallel.forEach(todo.size(), new java.util.function.IntConsumer() {

            public void accept(int i) {
                double[] s = shakes.get(i);
                build(todo.get(i), s[0], s[1], s[2], s[3]);
            }
        });
        if (changed) {
            canvas.requestRedraw();
        }
    }

    /** Bake every trace as it is now (Live freeze) - back to its resting shape, then stop */
    private void settleAll() {
        for (Trace t : live) {
            build(t, 1, 0, 0, 0);
        }
        live.clear();
        undone.clear();
        canvas.requestRedraw();
    }
}
