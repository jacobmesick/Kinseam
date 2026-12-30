/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.List;

/**
 * Records a pen stroke for Kinseam brushes and shows a faint guide line
 * while drawing. Call press / drag / release from the module's mouse handlers.
 */
public final class AlcStrokeRecorder implements AlcConstants {

    private final List<Point2D.Float> points = new ArrayList<Point2D.Float>();
    private AlcShape preview;
    /** The canvas the stroke is on: the brush preview's own canvas while the preview draws */
    private AlcCanvas on;

    private static AlcCanvas canvasNow() {
        return AlcPreviewSandbox.current != null ? AlcPreviewSandbox.current.canvas : Alchemy.canvas;
    }
    private final float minStep;

    public AlcStrokeRecorder(float minStep) {
        this.minStep = minStep;
    }

    public void press(MouseEvent e) {
        points.clear();
        points.add(new Point2D.Float(e.getX(), e.getY()));
        preview = new AlcShape(new Point2D.Float(e.getX(), e.getY()));
        preview.setStyle(STYLE_STROKE);
        preview.setLineWidth(1);
        preview.setAlpha(80);
        on = canvasNow();
        on.guideShapes.add(preview);
        on.redraw();
    }

    public void drag(MouseEvent e) {
        if (points.isEmpty()) {
            return;
        }
        Point2D.Float p = new Point2D.Float(e.getX(), e.getY());
        if (p.distance(points.get(points.size() - 1)) >= minStep) {
            points.add(p);
            if (preview != null) {
                preview.curveTo(p);
            }
            (on != null ? on : canvasNow()).redraw();
        }
    }

    /** Ends the stroke, removes the guide and returns its points (at least one). */
    public List<Point2D.Float> release(MouseEvent e) {
        if (preview != null) {
            (on != null ? on : canvasNow()).guideShapes.remove(preview);
            preview = null;
        }
        List<Point2D.Float> out = new ArrayList<Point2D.Float>(points);
        if (out.isEmpty()) {
            out.add(new Point2D.Float(e.getX(), e.getY()));
        }
        points.clear();
        return out;
    }

    /** The points of the stroke so far (live view). */
    public List<Point2D.Float> current() {
        return points;
    }

    /** Evenly spaced copy of a stroke. */
    public static List<Point2D.Float> resample(List<Point2D.Float> pts, float step) {
        List<Point2D.Float> out = new ArrayList<Point2D.Float>();
        if (pts.isEmpty()) {
            return out;
        }
        out.add(pts.get(0));
        float carry = 0;
        for (int i = 1; i < pts.size(); i++) {
            Point2D.Float a = pts.get(i - 1), b = pts.get(i);
            float d = (float) a.distance(b);
            if (d <= 0) {
                continue;
            }
            float pos = step - carry;
            while (pos <= d) {
                float t = pos / d;
                out.add(new Point2D.Float(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t));
                pos += step;
            }
            carry = d - (pos - step);
        }
        Point2D.Float last = pts.get(pts.size() - 1);
        if (out.get(out.size() - 1).distance(last) > 0.5) {
            out.add(last);
        }
        return out;
    }

    /** Remove shapes from the canvas by identity. */
    public static void removeShapes(java.util.Collection<AlcShape> gone) {
        if (gone.isEmpty()) {
            return;
        }
        java.util.IdentityHashMap<AlcShape, Boolean> set = new java.util.IdentityHashMap<AlcShape, Boolean>();
        for (AlcShape s : gone) {
            set.put(s, Boolean.TRUE);
        }
        java.util.Iterator<AlcShape> it = canvasNow().shapes.iterator();
        while (it.hasNext()) {
            if (set.containsKey(it.next())) {
                it.remove();
            }
        }
    }

    /** every shape of some lists, as a set that is made again only when a list holds something else */
    static final class Listed {

        private AlcShape[] was = new AlcShape[256];
        private int n = -1;
        private java.util.IdentityHashMap<AlcShape, Boolean> set;

        @SafeVarargs
        final synchronized java.util.IdentityHashMap<AlcShape, Boolean> of(java.util.List<AlcShape>... lists) {
            int total = 0;
            for (java.util.List<AlcShape> l : lists) {
                total += l.size();
            }
            boolean same = set != null && total == n;
            if (was.length < total) {
                was = new AlcShape[total + total / 4];
            }
            int at = 0;
            for (java.util.List<AlcShape> l : lists) {
                for (int i = 0, c = l.size(); i < c; i++, at++) {
                    AlcShape s = l.get(i);
                    if (was[at] != s) {
                        was[at] = s;
                        same = false;
                    }
                }
            }
            if (same) {
                return set;
            }
            for (int i = total; i < n; i++) {
                was[i] = null;   // (a cleared canvas's shapes are not held on to)
            }
            n = total;
            java.util.IdentityHashMap<AlcShape, Boolean> m = new java.util.IdentityHashMap<AlcShape, Boolean>(Math.max(32, total * 2));
            for (int i = 0; i < total; i++) {
                m.put(was[i], Boolean.TRUE);
            }
            set = m;
            return m;
        }
    }
    private static final Listed ALL = new Listed(), CANVAS = new Listed();

    /** The shapes on the canvas itself, without the stroke being drawn (read-only; a different set once they change) */
    static java.util.IdentityHashMap<AlcShape, Boolean> settled(AlcCanvas c) {
        return CANVAS.of(c.shapes);
    }


    /** As many shapes went as came, which onCanvas() can't tell: it looks again */
    static void swapped() {
        cached = null;
    }

    /**
     * Identity set of every shape on the canvas, to notice undo / clear.
     * Shared by all brushes until the canvas changes (they all ask every frame);
     * treat it as read-only.
     */
    public static java.util.IdentityHashMap<AlcShape, Boolean> onCanvas() {
        AlcCanvas c = AlcModule.canvas;
        if (c != null && c.sandbox) {
            // the live preview's canvas: its own answer, not cached with the real one
            java.util.IdentityHashMap<AlcShape, Boolean> m = new java.util.IdentityHashMap<AlcShape, Boolean>();
            for (AlcShape sh : c.shapes) {
                m.put(sh, Boolean.TRUE);
            }
            for (AlcShape sh : c.createShapes) {
                m.put(sh, Boolean.TRUE);
            }
            for (AlcShape sh : c.affectShapes) {
                m.put(sh, Boolean.TRUE);
            }
            return m;
        }
        if (c == null) {
            c = Alchemy.canvas;
        }
        return ALL.of(c.shapes, c.createShapes, c.affectShapes);
    }
}
