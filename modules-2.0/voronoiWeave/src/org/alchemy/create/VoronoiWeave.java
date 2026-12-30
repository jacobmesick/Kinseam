/*
 * Voronoi Cellular Weave - a module for Kinseam (http://al.chemy.org)
 *
 * Draw a stroke and it fills with a living cellular mesh - like cells under a
 * microscope, a leaf's veins or a honeycomb - that wobbles and breathes with
 * the music. The cells are recomputed every frame from seeds that drift.
 *   Width   - how wide the band of cells is
 *   Size    - cell size
 *   Wobble  - how far seeds drift with the music; Pulse - cells swell on kicks
 *   Web     - cell walls only (Alchemy's line weight); off: filled cells
 *   Nuclei  - a dot at the heart of each cell
 * Weaves are live until Freeze (Enter / MIDI / toolbar) bakes them.
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.Color;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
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

public class VoronoiWeave extends AlcModule implements AlcConstants {

    // ----------------------------------------------------------- Settings
    private int width = 120;        // band width, px
    private int size = 28;          // cell size, px
    private int wobble = 40;
    private int pulse = 40;
    private int gap = 3;            // gap between filled cells
    private int variation = 30;
    private boolean web = true;
    private boolean nuclei = false;
    private static final int MAX_SEEDS = 260;

    // -------------------------------------------------------------- State
    private static class Weave {

        int real;                  // seeds 0..real-1 are cells, the rest are ghosts at the edges
        float[] bx, by;            // base positions
        float[] sx, sy;            // current positions
        float[] phase, rate;
        float minX, minY, maxX, maxY;
        float cell;                // cell size used
        boolean web, nuclei;
        int gap;
        AlcShape webShape, nucleiShape;
        AlcShape[] cellShapes;
        AlcShape anchor;
    }
    private final List<Weave> weaves = new ArrayList<Weave>();
    /** undone or cleared strokes: an Undo or a Redo brings every one back moving */
    private final AlcUndone<Weave> undone = new AlcUndone<Weave>() {

        @Override
        protected AlcShape anchor(Weave w) {
            return w.anchor;
        }
    };
    private final List<Point2D.Float> drawing = new ArrayList<Point2D.Float>();
    private AlcShape preview;
    private final Random random = new Random();
    private float time, kickBump;
    private int lastKick;
    private long lastFrame;
    private AlcToolBarSubSection subToolBarSection;
    private Timer timer;

    public VoronoiWeave() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        lastKick = audio.getKickCount();
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                weaves.clear();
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
    }

    @Override
    protected void cleared() {
        undone.cleared(weaves);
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
        subToolBarSection.add(slider("Width", "Width of the band of cells, px (new strokes)", 20, 500, width, new IntSetter() {

            public void set(int v) {
                width = v;
            }
        }));
        subToolBarSection.add(slider("Size", "Cell size, px (new strokes)", 8, 120, size, new IntSetter() {

            public void set(int v) {
                size = v;
            }
        }));
        subToolBarSection.add(slider("Wobble", "How far cells drift with the music", 0, 100, wobble, new IntSetter() {

            public void set(int v) {
                wobble = v;
            }
        }));
        subToolBarSection.add(slider("Pulse", "Cells jolt on every kick", 0, 100, pulse, new IntSetter() {

            public void set(int v) {
                pulse = v;
            }
        }));
        subToolBarSection.add(toggle("Web", "Cell walls only (off: filled cells) (new strokes)", web, new IntSetter() {

            public void set(int v) {
                web = v == 1;
            }
        }));
        subToolBarSection.add(slider("Gap", "Space between filled cells, px (new strokes)", 0, 15, gap, new IntSetter() {

            public void set(int v) {
                gap = v;
            }
        }));
        subToolBarSection.add(slider("Variation", "Filled cells: shade variation (new strokes)", 0, 100, variation, new IntSetter() {

            public void set(int v) {
                variation = v;
            }
        }));
        subToolBarSection.add(toggle("Nuclei", "A dot at the heart of each cell (new strokes)", nuclei, new IntSetter() {

            public void set(int v) {
                nuclei = v == 1;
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
        preview.setAlpha(80);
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
        Weave w = build();
        drawing.clear();
        if (w != null) {
            canvas.shapes.add(w.anchor);
            if (w.cellShapes != null) {
                for (AlcShape s : w.cellShapes) {
                    canvas.shapes.add(s);
                }
            }
            if (w.webShape != null) {
                canvas.shapes.add(w.webShape);
            }
            if (w.nucleiShape != null) {
                canvas.shapes.add(w.nucleiShape);
            }
            update(w);
            weaves.add(w);
        }
        canvas.requestRedraw();
    }

    private Weave build() {
        if (drawing.isEmpty()) {
            return null;
        }
        // Resample the stroke (a click makes a round blob)
        List<Point2D.Float> line = new ArrayList<Point2D.Float>();
        line.add(drawing.get(0));
        for (Point2D.Float p : drawing) {
            if (p.distance(line.get(line.size() - 1)) >= 4) {
                line.add(p);
            }
        }
        float half = width / 2f;
        float cell = size;
        // keep the seed count sensible for long or wide strokes
        float length = 0;
        for (int i = 1; i < line.size(); i++) {
            length += line.get(i).distance(line.get(i - 1));
        }
        float areaPx = (length + width) * width;
        cell = Math.max(cell, (float) Math.sqrt(areaPx / MAX_SEEDS));

        List<float[]> real = new ArrayList<float[]>();
        List<float[]> ghost = new ArrayList<float[]>();
        float spacing = cell;
        // Seeds: jittered grid along the stroke, across the band
        float[] cum = new float[line.size()];
        for (int i = 1; i < line.size(); i++) {
            cum[i] = cum[i - 1] + (float) line.get(i).distance(line.get(i - 1));
        }
        float total = cum[line.size() - 1];
        int along = Math.max(1, (int) Math.ceil(total / spacing));
        int across = Math.max(1, (int) Math.round(width / spacing));
        for (int a = 0; a <= along; a++) {
            float[] pn = pointAt(line, cum, Math.min(total, a * spacing));
            for (int c = 0; c < across; c++) {
                float off = -half + (c + 0.5f) * (width / (float) across);
                float jx = (random.nextFloat() - 0.5f) * spacing * 0.8f;
                float jy = (random.nextFloat() - 0.5f) * spacing * 0.8f;
                off = Math.max(-half + 2, Math.min(half - 2, off + jy * 0.6f));
                real.add(new float[]{pn[0] + pn[2] * off + pn[3] * jx, pn[1] + pn[3] * off - pn[2] * jx});
            }
            // ghosts just outside each side close the cells off neatly
            float g = half + spacing * 0.5f;
            ghost.add(new float[]{pn[0] + pn[2] * g, pn[1] + pn[3] * g});
            ghost.add(new float[]{pn[0] - pn[2] * g, pn[1] - pn[3] * g});
        }
        // round caps of ghosts at both ends
        for (int end = 0; end < 2; end++) {
            float[] pn = pointAt(line, cum, end == 0 ? 0 : total);
            float tx = end == 0 ? -pn[3] : pn[3], ty = end == 0 ? pn[2] : -pn[2];  // outward tangent
            if (line.size() < 2) {
                tx = 1;
                ty = 0;
            }
            float g = half + spacing * 0.5f;
            int steps = Math.max(4, (int) (Math.PI * g / spacing));
            for (int k = 1; k < steps; k++) {
                double ang = Math.PI * k / steps - Math.PI / 2;
                float ca = (float) Math.cos(ang), sa = (float) Math.sin(ang);
                // rotate the outward tangent by ang, around the end point
                float vx = tx * ca - ty * sa, vy = tx * sa + ty * ca;
                ghost.add(new float[]{pn[0] + vx * g, pn[1] + vy * g});
            }
        }
        if (real.size() < 2) {
            return null;
        }
        Weave w = new Weave();
        w.real = real.size();
        int n = real.size() + ghost.size();
        w.bx = new float[n];
        w.by = new float[n];
        w.sx = new float[n];
        w.sy = new float[n];
        w.phase = new float[n];
        w.rate = new float[n];
        w.minX = Float.MAX_VALUE;
        w.minY = Float.MAX_VALUE;
        w.maxX = -Float.MAX_VALUE;
        w.maxY = -Float.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            float[] s = i < w.real ? real.get(i) : ghost.get(i - w.real);
            w.bx[i] = w.sx[i] = s[0];
            w.by[i] = w.sy[i] = s[1];
            w.phase[i] = random.nextFloat() * 6.283f;
            w.rate[i] = 0.6f + random.nextFloat() * 0.9f;
            w.minX = Math.min(w.minX, s[0]);
            w.minY = Math.min(w.minY, s[1]);
            w.maxX = Math.max(w.maxX, s[0]);
            w.maxY = Math.max(w.maxY, s[1]);
        }
        w.minX -= spacing;
        w.minY -= spacing;
        w.maxX += spacing;
        w.maxY += spacing;
        w.cell = spacing;
        w.web = web;
        w.nuclei = nuclei;
        w.gap = gap;
        w.anchor = new AlcShape(new GeneralPath());
        w.anchor.setAlpha(0);
        if (web) {
            w.webShape = new AlcShape(new GeneralPath());
            w.webShape.setStyle(STYLE_STROKE);
        } else {
            Color base = canvas.getColor();
            float[] hsb = Color.RGBtoHSB(base.getRed(), base.getGreen(), base.getBlue(), null);
            w.cellShapes = new AlcShape[w.real];
            for (int i = 0; i < w.real; i++) {
                AlcShape s = new AlcShape(new GeneralPath());
                s.setStyle(STYLE_FILL);
                float v = (variation / 100f) * (random.nextFloat() * 2 - 1);
                s.setColor(Color.getHSBColor(hsb[0] + v * 0.05f, Math.max(0, Math.min(1, hsb[1] - Math.abs(v) * 0.2f)),
                        Math.max(0, Math.min(1, hsb[2] + v * 0.35f))));
                w.cellShapes[i] = s;
            }
        }
        if (nuclei) {
            w.nucleiShape = new AlcShape(new GeneralPath());
            w.nucleiShape.setStyle(STYLE_FILL);
            if (!web) {
                // dark nuclei on light cells
                Color c = canvas.getColor();
                w.nucleiShape.setColor(new Color(c.getRed() / 3, c.getGreen() / 3, c.getBlue() / 3));
            }
        }
        return w;
    }

    /** x, y and unit normal (nx, ny) at a distance along the line. */
    private float[] pointAt(List<Point2D.Float> line, float[] cum, float d) {
        int n = line.size();
        if (n == 1) {
            return new float[]{line.get(0).x, line.get(0).y, 0, 1};
        }
        int i = 1;
        while (i < n - 1 && cum[i] < d) {
            i++;
        }
        Point2D.Float a = line.get(i - 1), b = line.get(i);
        float seg = cum[i] - cum[i - 1];
        float t = seg > 0 ? (d - cum[i - 1]) / seg : 0;
        // smooth normal from a wider window
        Point2D.Float a2 = line.get(Math.max(0, i - 3)), b2 = line.get(Math.min(n - 1, i + 2));
        float dx = b2.x - a2.x, dy = b2.y - a2.y;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 1e-3f) {
            dx = 1;
            dy = 0;
            len = 1;
        }
        return new float[]{a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, -dy / len, dx / len};
    }

    // ---------------------------------------------------------- Animation

    private void animate() {
        long now = AlcTime.ms();
        float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        int k = audio.getKickCount();
        if (k != lastKick) {
            lastKick = k;
            kickBump = 1f;
        }
        kickBump *= (float) Math.exp(-dt * 6);
        float level = audio.getLevel(), bass = audio.getBass();
        time += dt * (0.6f + 2.5f * level);
        if (undone.none(weaves)) {
            return;
        }
        IdentityHashMap<AlcShape, Boolean> onCanvas = AlcStrokeRecorder.onCanvas();
        final List<Weave> todo = new ArrayList<Weave>();
        Iterator<Weave> it = weaves.iterator();
        while (it.hasNext()) {
            Weave w = it.next();
            if (!onCanvas.containsKey(w.anchor)) {
                undone.keep(w);
                IdentityHashMap<AlcShape, Boolean> gone = new IdentityHashMap<AlcShape, Boolean>();
                if (w.webShape != null) {
                    gone.put(w.webShape, Boolean.TRUE);
                }
                if (w.nucleiShape != null) {
                    gone.put(w.nucleiShape, Boolean.TRUE);
                }
                if (w.cellShapes != null) {
                    for (AlcShape s : w.cellShapes) {
                        gone.put(s, Boolean.TRUE);
                    }
                }
                Iterator<AlcShape> si = canvas.shapes.iterator();
                while (si.hasNext()) {
                    if (gone.containsKey(si.next())) {
                        si.remove();
                    }
                }
                it.remove();
                continue;
            }
            float amp = w.cell * 0.45f * (wobble / 100f) * (0.35f + 0.9f * bass + 0.4f * level);
            float jolt = w.cell * 0.35f * (pulse / 100f) * kickBump;
            for (int i = 0; i < w.real; i++) {
                float ph = w.phase[i], r = w.rate[i];
                float ox = (float) Math.sin(time * r + ph) * amp + (float) Math.sin(ph * 3.1f) * jolt;
                float oy = (float) Math.cos(time * r * 0.83f + ph * 1.7f) * amp + (float) Math.cos(ph * 2.3f) * jolt;
                w.sx[i] = w.bx[i] + ox;
                w.sy[i] = w.by[i] + oy;
            }
            todo.add(w);
        }
        // Kinseam: every stroke stays alive, however many there are, so they are worked out side by side on all cores
        AlcParallel.forEach(todo.size(), new java.util.function.IntConsumer() {

            public void accept(int i) {
                update(todo.get(i));
            }
        });
        canvas.requestRedraw();
    }

    private void update(Weave w) {
        int n = w.bx.length;
        float[][] cells = AlcVoronoi.cells(w.sx, w.sy, n, w.real, w.minX, w.minY, w.maxX, w.maxY);
        if (w.web) {
            GeneralPath p = new GeneralPath();
            for (int i = 0; i < w.real; i++) {
                AlcVoronoi.addTo(p, cells[i]);
            }
            w.webShape.setPath(p);
        } else {
            for (int i = 0; i < w.real; i++) {
                GeneralPath p = new GeneralPath();
                AlcVoronoi.addTo(p, AlcVoronoi.inset(cells[i], w.gap / 2f));
                w.cellShapes[i].setPath(p);
            }
        }
        if (w.nucleiShape != null) {
            GeneralPath p = new GeneralPath();
            float r = Math.max(1.5f, w.cell * 0.09f);
            for (int i = 0; i < w.real; i++) {
                // nucleus sits at the cell's centre, which wanders less than the seed
                float[] c = cells[i];
                if (c.length < 6) {
                    continue;
                }
                float cx = 0, cy = 0;
                int m = c.length / 2;
                for (int v = 0; v < m; v++) {
                    cx += c[v * 2];
                    cy += c[v * 2 + 1];
                }
                p.append(new Ellipse2D.Float(cx / m - r, cy / m - r, r * 2, r * 2), false);
            }
            w.nucleiShape.setPath(p);
        }
    }
}
