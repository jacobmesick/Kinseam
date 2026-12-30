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

    private static java.util.IdentityHashMap<AlcShape, Boolean> cached;
    private static long cachedAt;
    private static int cs, cc, ca;
    private static AlcShape cLast;

    /** As many shapes went as came, which onCanvas() can't tell: it looks again */
    static void swapped() {
        cached = null;
    }

    /**
     * Identity set of every shape on the canvas, to notice undo / clear.
     * Shared by all brushes for a few milliseconds (they all ask every frame);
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
        int s = c.shapes.size(), cr = c.createShapes.size(), af = c.affectShapes.size();
        AlcShape last = s > 0 ? c.shapes.get(s - 1) : null;
        long now = System.nanoTime();
        if (cached != null && now - cachedAt < 8000000L && s == cs && cr == cc && af == ca && last == cLast) {
            return cached;
        }
        java.util.IdentityHashMap<AlcShape, Boolean> m = new java.util.IdentityHashMap<AlcShape, Boolean>(Math.max(32, (s + cr + af) * 2));
        for (AlcShape sh : c.shapes) {
            m.put(sh, Boolean.TRUE);
        }
        for (AlcShape sh : c.createShapes) {
            m.put(sh, Boolean.TRUE);
        }
        for (AlcShape sh : c.affectShapes) {
            m.put(sh, Boolean.TRUE);
        }
        cached = m;
        cachedAt = now;
        cs = s;
        cc = cr;
        ca = af;
        cLast = last;
        return m;
    }
}
