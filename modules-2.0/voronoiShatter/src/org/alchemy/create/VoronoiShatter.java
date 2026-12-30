/*
 * Voronoi Shatter - a module for Kinseam (http://al.chemy.org)
 *
 * Draw around an area (a loop) and it becomes a pane of glass cut into
 * Voronoi shards. On every kick the shards burst outward from the middle,
 * spinning, then spring back into place. A line that doesn't enclose anything
 * becomes a thick band of shards instead.
 *   Cells   - how many shards (more near the middle with Focus)
 *   Gap     - the cracks between shards
 *   Burst   - how hard a kick throws them; Spin - how much they turn
 *   Return  - how quickly they snap back; Scatter keeps them flying apart
 *   Outline - shard edges only (uses Alchemy's line weight)
 * Shards are live until Freeze (Enter / MIDI / toolbar) bakes them mid-flight.
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Shape;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.GeneralPath;
import java.awt.geom.PathIterator;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import javax.swing.Timer;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.alchemy.core.*;

public class VoronoiShatter extends AlcModule implements AlcConstants {

    // ----------------------------------------------------------- Settings
    private int cellCount = 40;
    private int focus = 40;         // shards smaller near the middle
    private int gap = 2;            // px
    private int burst = 50;
    private int spin = 30;
    private int back = 50;          // return speed
    private boolean scatter = false;
    private int variation = 25;
    private boolean outline = false;
    private boolean onKick = true, onSnare = false;

    // -------------------------------------------------------------- State
    private static class Shard {

        AlcShape shape;
        GeneralPath original;
        float cx, cy;          // centre of the shard
        float dx, dy;          // direction away from the middle (unit)
        float weight;          // random 0.5..1
        float spinDir;
        float pos, vel;        // how far out it is
        float angle, angVel;
    }

    private static class Pane {

        final List<Shard> shards = new ArrayList<Shard>();
        boolean scatter;
    }
    private final List<Pane> panes = new ArrayList<Pane>();
    /** undone or cleared strokes: an Undo or a Redo brings every one back moving */
    private final AlcUndone<Pane> undone = new AlcUndone<Pane>() {

        @Override
        protected AlcShape anchor(Pane p) {
            return p.shards.isEmpty() ? null : p.shards.get(0).shape;
        }
    };
    private final List<Point2D.Float> drawing = new ArrayList<Point2D.Float>();
    private AlcShape preview;
    private final Random random = new Random();
    private int lastKick, lastSnare;
    private long lastFrame;
    private AlcToolBarSubSection subToolBarSection;
    private Timer timer;

    public VoronoiShatter() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        lastKick = audio.getKickCount();
        lastSnare = audio.getSnareCount();
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                panes.clear();
                undone.clear();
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
    protected void reselect() {
        toolBar.addSubToolBarSection(subToolBarSection);
    }

    @Override
    protected void cleared() {
        undone.cleared(panes);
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
        subToolBarSection.add(slider("Cells", "How many shards (new shapes)", 3, 200, cellCount, new IntSetter() {

            public void set(int v) {
                cellCount = v;
            }
        }));
        subToolBarSection.add(slider("Focus", "Smaller shards towards the middle (new shapes)", 0, 100, focus, new IntSetter() {

            public void set(int v) {
                focus = v;
            }
        }));
        subToolBarSection.add(slider("Gap", "Width of the cracks between shards, px (new shapes)", 0, 15, gap, new IntSetter() {

            public void set(int v) {
                gap = v;
            }
        }));
        subToolBarSection.add(slider("Variation", "Shade variation between shards (new shapes)", 0, 100, variation, new IntSetter() {

            public void set(int v) {
                variation = v;
            }
        }));
        subToolBarSection.add(toggle("Outline", "Shard edges only, in Alchemy's line weight (new shapes)", outline, new IntSetter() {

            public void set(int v) {
                outline = v == 1;
            }
        }));
        subToolBarSection.add(toggle("Kick", "Shatter on kick drums", onKick, new IntSetter() {

            public void set(int v) {
                onKick = v == 1;
            }
        }));
        subToolBarSection.add(toggle("Snare", "Shatter on snares and claps", onSnare, new IntSetter() {

            public void set(int v) {
                onSnare = v == 1;
            }
        }));
        subToolBarSection.add(slider("Burst", "How hard a hit throws the shards", 0, 100, burst, new IntSetter() {

            public void set(int v) {
                burst = v;
            }
        }));
        subToolBarSection.add(slider("Spin", "How much shards turn as they fly", 0, 100, spin, new IntSetter() {

            public void set(int v) {
                spin = v;
            }
        }));
        subToolBarSection.add(slider("Return", "How quickly shards snap back", 1, 100, back, new IntSetter() {

            public void set(int v) {
                back = v;
            }
        }));
        subToolBarSection.add(toggle("Scatter", "Shards keep flying apart instead of returning (new shapes)", scatter, new IntSetter() {

            public void set(int v) {
                scatter = v == 1;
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
        Pane p = build();
        drawing.clear();
        if (p != null) {
            for (Shard s : p.shards) {
                canvas.shapes.add(s.shape);
            }
            panes.add(p);
        }
        canvas.requestRedraw();
    }

    // ------------------------------------------------------------- Shards

    private Pane build() {
        int n = drawing.size();
        if (n < 3) {
            return null;
        }
        GeneralPath loop = new GeneralPath();
        loop.moveTo(drawing.get(0).x, drawing.get(0).y);
        float perimeter = 0;
        for (int i = 1; i < n; i++) {
            loop.lineTo(drawing.get(i).x, drawing.get(i).y);
            perimeter += drawing.get(i).distance(drawing.get(i - 1));
        }
        loop.closePath();
        Area region = new Area(loop);
        // An open line encloses almost nothing: shatter a thick band along it instead
        if (area(region) < perimeter * 12) {
            GeneralPath line = new GeneralPath();
            line.moveTo(drawing.get(0).x, drawing.get(0).y);
            for (int i = 1; i < n; i++) {
                line.lineTo(drawing.get(i).x, drawing.get(i).y);
            }
            Shape band = new BasicStroke(60, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND).createStrokedShape(line);
            region = new Area(band);
        }
        Rectangle2D b = region.getBounds2D();
        if (b.getWidth() < 4 || b.getHeight() < 4) {
            return null;
        }
        float mx = (float) b.getCenterX(), my = (float) b.getCenterY();
        float maxR = (float) Math.hypot(b.getWidth(), b.getHeight()) / 2;

        // Seeds inside the region, denser towards the middle with Focus
        int count = cellCount;
        float[] sx = new float[count], sy = new float[count];
        int made = 0, tries = 0;
        while (made < count && tries < count * 400) {
            tries++;
            float x = (float) (b.getX() + random.nextFloat() * b.getWidth());
            float y = (float) (b.getY() + random.nextFloat() * b.getHeight());
            if (!region.contains(x, y)) {
                continue;
            }
            float r = (float) Math.hypot(x - mx, y - my) / maxR;
            if (random.nextFloat() > 1f - (focus / 100f) * 0.85f * Math.min(1f, r)) {
                continue;
            }
            sx[made] = x;
            sy[made] = y;
            made++;
        }
        if (made < 2) {
            return null;
        }
        float[][] cells = AlcVoronoi.cells(sx, sy, made, made,
                (float) b.getMinX() - 2, (float) b.getMinY() - 2, (float) b.getMaxX() + 2, (float) b.getMaxY() + 2);

        Pane pane = new Pane();
        pane.scatter = scatter;
        Color base = canvas.getColor();
        float[] hsb = Color.RGBtoHSB(base.getRed(), base.getGreen(), base.getBlue(), null);
        for (int i = 0; i < made; i++) {
            float[] poly = AlcVoronoi.inset(cells[i], gap / 2f);
            if (poly.length < 6) {
                continue;
            }
            GeneralPath cellPath = new GeneralPath();
            AlcVoronoi.addTo(cellPath, poly);
            Area a = new Area(cellPath);
            a.intersect(region);
            if (a.isEmpty()) {
                continue;
            }
            Shard s = new Shard();
            s.original = new GeneralPath(a);
            Rectangle2D cb = a.getBounds2D();
            s.cx = (float) cb.getCenterX();
            s.cy = (float) cb.getCenterY();
            float dx = s.cx - mx, dy = s.cy - my;
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            if (d < 1) {
                double ang = random.nextFloat() * Math.PI * 2;
                dx = (float) Math.cos(ang);
                dy = (float) Math.sin(ang);
                d = 1;
            }
            s.dx = dx / d;
            s.dy = dy / d;
            // outer shards fly further
            s.weight = (0.5f + 0.5f * random.nextFloat()) * (0.4f + 0.6f * Math.min(1f, d / maxR));
            s.spinDir = random.nextBoolean() ? 1 : -1;
            s.shape = new AlcShape(new GeneralPath(s.original));
            s.shape.setStyle(outline ? STYLE_STROKE : STYLE_FILL);
            float v = (variation / 100f) * (random.nextFloat() * 2 - 1);
            Color c = Color.getHSBColor(hsb[0] + v * 0.04f, clamp(hsb[1] - Math.abs(v) * 0.2f),
                    clamp(hsb[2] + v * 0.35f));
            s.shape.setColor(c);
            pane.shards.add(s);
        }
        return pane.shards.isEmpty() ? null : pane;
    }

    private static float clamp(float v) {
        return Math.max(0, Math.min(1, v));
    }

    private static double area(Area a) {
        double sum = 0;
        float[] c = new float[6];
        float sx = 0, sy = 0, px = 0, py = 0;
        PathIterator it = a.getPathIterator(null, 1);
        while (!it.isDone()) {
            int t = it.currentSegment(c);
            if (t == PathIterator.SEG_MOVETO) {
                sx = px = c[0];
                sy = py = c[1];
            } else if (t == PathIterator.SEG_LINETO) {
                sum += px * c[1] - c[0] * py;
                px = c[0];
                py = c[1];
            } else if (t == PathIterator.SEG_CLOSE) {
                sum += px * sy - sx * py;
                px = sx;
                py = sy;
            }
            it.next();
        }
        return Math.abs(sum) / 2;
    }

    // ---------------------------------------------------------- Animation

    private void animate() {
        long now = AlcTime.ms();
        float dt = Math.min(0.05f, (now - lastFrame) / 1000f);
        lastFrame = now;
        int k = audio.getKickCount(), sn = audio.getSnareCount();
        boolean hit = (onKick && k != lastKick) || (onSnare && sn != lastSnare);
        lastKick = k;
        lastSnare = sn;
        if (undone.none(panes)) {
            return;
        }

        IdentityHashMap<AlcShape, Boolean> onCanvas = AlcStrokeRecorder.onCanvas();
        // spring: stiffness from Return, critically-ish damped
        float stiff = 20 + back * 2.2f;
        float damp = 2 * (float) Math.sqrt(stiff) * 0.75f;
        float kickV = burst * 16f;
        final List<Pane> todo = new ArrayList<Pane>();
        Iterator<Pane> it = panes.iterator();
        while (it.hasNext()) {
            Pane p = it.next();
            if (!onCanvas.containsKey(p.shards.get(0).shape)) {
                undone.keep(p);
                it.remove();
                continue;
            }
            todo.add(p);
            for (Shard s : p.shards) {
                if (hit) {
                    s.vel += kickV * s.weight * (0.7f + 0.6f * random.nextFloat());
                    s.angVel += s.spinDir * (spin / 100f) * 9f * s.weight * (0.5f + random.nextFloat());
                }
                if (p.scatter) {
                    s.vel *= (float) Math.exp(-dt * 1.5);
                    s.angVel *= (float) Math.exp(-dt * 1.5);
                } else {
                    s.vel += (-stiff * s.pos - damp * s.vel) * dt;
                    s.angVel += (-stiff * s.angle - damp * s.angVel) * dt;
                }
                s.pos += s.vel * dt;
                s.angle += s.angVel * dt;
            }
        }
        // Kinseam: every stroke stays alive, however many there are, so they are worked out side by side on all cores
        AlcParallel.forEach(todo.size(), new java.util.function.IntConsumer() {

            public void accept(int i) {
                place(todo.get(i));
            }
        });
        canvas.requestRedraw();
    }

    /** Put a pane's shards where they are now */
    private static void place(Pane p) {
        for (Shard s : p.shards) {
            AffineTransform t = new AffineTransform();
            t.translate(s.cx + s.dx * s.pos, s.cy + s.dy * s.pos);
            t.rotate(s.angle);
            t.translate(-s.cx, -s.cy);
            GeneralPath g = new GeneralPath(s.original);
            g.transform(t);
            s.shape.setPath(g);
        }
    }
}
