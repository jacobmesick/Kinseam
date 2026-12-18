/*
 * This file is part of the Alchemy project - http://al.chemy.org
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.geom.CubicCurve2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Line2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;

/**
 * Kinseam: the Curve, Circle, Ellipse and Arc shape modes as gestures: presses, drags, releases
 * and keys go in; a guide to show while placing and, once done, the points for the brush come
 * out. No canvas here (AlcGeometry shows the guide and traces the points), so it can be tested
 * on its own.
 * <ul>
 * <li>Curve: click to place points (straight lines between them); press and drag to pull a
 * point's handle and bend the curve through it, like a pen tool. Click the first point to close
 * it; double-click, right-click or Enter finishes it open (Shift+Enter closed); Backspace takes
 * back the last point; Esc throws it away.</li>
 * <li>Circle: press at the centre and drag out the radius.</li>
 * <li>Ellipse: drag a box from corner to corner; Shift makes it a circle.</li>
 * <li>Arc: drag from one end to the other, then move the pen to bend it and click.</li>
 * </ul>
 */
final class AlcShapeGesture {

    /** Shape modes, numbered after AlcGeometry's Freehand, Click Polygon and Straighten */
    static final int CURVE = 3, CIRCLE = 4, ELLIPSE = 5, ARC = 6;
    /** points along a curve, at most this far apart (px) */
    static final double STEP = 3;
    /** clicking this close to the first point closes a curve */
    static final double CLOSE = 12;
    /** smaller than this is a tap, not a shape */
    static final double MIN = 3;

    final int kind;
    private boolean down, active, finished, closed;
    private float x0, y0, x1, y1, cx, cy;
    private boolean shift, bending;
    /** Curve: the points and their handles (the way the curve leaves; null = a corner) */
    private final List<Point2D.Float> anchors = new ArrayList<Point2D.Float>();
    private final List<Point2D.Float> handles = new ArrayList<Point2D.Float>();
    private Point2D.Float cursor;
    private List<Point2D.Float> result;

    AlcShapeGesture(int kind) {
        this.kind = kind;
    }

    /** Something is being placed (Esc / Enter mean something) */
    boolean active() {
        return active;
    }

    boolean finished() {
        return finished;
    }

    boolean closed() {
        return closed;
    }

    /** The finished shape's points, from where the brush starts */
    List<Point2D.Float> points() {
        return result;
    }

    // ------------------------------------------------------------ events

    void press(float x, float y, int clicks, boolean right, boolean shift) {
        this.shift = shift;
        if (finished) {
            return;
        }
        switch (kind) {
            case CURVE:
                if (right) {
                    if (active) {
                        finishCurve(false);
                    }
                    return;
                }
                if (active && clicks >= 2) {
                    // the first click of the double-click already placed this point
                    finishCurve(false);
                    return;
                }
                if (active && anchors.size() >= 2 && anchors.get(0).distance(x, y) < CLOSE) {
                    finishCurve(true);
                    return;
                }
                if (!anchors.isEmpty() && anchors.get(anchors.size() - 1).distance(x, y) < 1) {
                    return;
                }
                anchors.add(new Point2D.Float(x, y));
                handles.add(null);
                active = true;
                down = true;
                cursor = new Point2D.Float(x, y);
                return;
            case ARC:
                if (bending) {
                    cx = x;
                    cy = y;
                    finishArc();
                    return;
                }
                break;
            default:
                break;
        }
        if (right) {
            return;
        }
        x0 = x1 = x;
        y0 = y1 = y;
        down = true;
        active = true;
    }

    void drag(float x, float y, boolean shift) {
        this.shift = shift;
        if (!down) {
            return;
        }
        if (kind == CURVE) {
            int i = anchors.size() - 1;
            Point2D.Float p = anchors.get(i);
            handles.set(i, p.distance(x, y) < 2 ? null : new Point2D.Float(x, y));
            cursor = new Point2D.Float(x, y);
            return;
        }
        x1 = x;
        y1 = y;
    }

    void release(float x, float y, boolean shift) {
        this.shift = shift;
        if (!down) {
            return;
        }
        down = false;
        if (kind == CURVE) {
            return;
        }
        x1 = x;
        y1 = y;
        double d = Math.hypot(x1 - x0, y1 - y0);
        if (d < MIN) {
            active = false;   // a tap
            return;
        }
        if (kind == ARC) {
            bending = true;
            cx = (x0 + x1) / 2;
            cy = (y0 + y1) / 2;
            return;
        }
        result = kind == CIRCLE ? circle(x0, y0, x1, y1) : ellipse(x0, y0, x1, y1, shift);
        closed = true;
        finished = true;
        active = false;
    }

    void move(float x, float y) {
        if (kind == CURVE && active) {
            cursor = new Point2D.Float(x, y);
        } else if (kind == ARC && bending) {
            cx = x;
            cy = y;
        }
    }

    /** Enter: finish (Shift: closed). True if it meant something */
    boolean enter(boolean shift) {
        if (kind == CURVE && active) {
            finishCurve(shift);
            return true;
        }
        if (kind == ARC && bending) {
            finishArc();
            return true;
        }
        return false;
    }

    boolean escape() {
        if (!active) {
            return false;
        }
        active = false;
        bending = false;
        down = false;
        anchors.clear();
        handles.clear();
        return true;
    }

    /** Backspace: take back the last curve point */
    boolean backspace() {
        if (kind != CURVE || !active || anchors.size() <= 1) {
            return false;
        }
        anchors.remove(anchors.size() - 1);
        handles.remove(handles.size() - 1);
        return true;
    }

    // ------------------------------------------------------------ the guide

    /** What to show while placing */
    GeneralPath guide() {
        GeneralPath g = new GeneralPath();
        if (!active) {
            return g;
        }
        switch (kind) {
            case CIRCLE: {
                double r = Math.hypot(x1 - x0, y1 - y0);
                g.append(new Ellipse2D.Double(x0 - r, y0 - r, 2 * r, 2 * r), false);
                g.append(new Line2D.Float(x0, y0, x1, y1), false);
                mark(g, x0, y0, 3);
                break;
            }
            case ELLIPSE: {
                Rectangle2D r = box(x0, y0, x1, y1, shift);
                g.append(new Ellipse2D.Double(r.getX(), r.getY(), r.getWidth(), r.getHeight()), false);
                g.append(r, false);
                break;
            }
            case ARC:
                if (bending) {
                    poly(g, arc(x0, y0, cx, cy, x1, y1));
                    mark(g, cx, cy, 3);
                } else {
                    g.append(new Line2D.Float(x0, y0, x1, y1), false);
                }
                mark(g, x0, y0, 3);
                mark(g, x1, y1, 3);
                break;
            case CURVE: {
                List<Point2D.Float> a = new ArrayList<Point2D.Float>(anchors);
                List<Point2D.Float> h = new ArrayList<Point2D.Float>(handles);
                if (!down && cursor != null && a.get(a.size() - 1).distance(cursor) > 1) {
                    a.add(cursor);   // the next segment follows the pen
                    h.add(null);
                }
                poly(g, curve(a, h, false));
                for (int i = 0; i < anchors.size(); i++) {
                    Point2D.Float p = anchors.get(i);
                    mark(g, p.x, p.y, i == 0 ? 5 : 3);
                    Point2D.Float out = handles.get(i);
                    if (out != null) {
                        g.append(new Line2D.Float(2 * p.x - out.x, 2 * p.y - out.y, out.x, out.y), false);
                        g.append(new Ellipse2D.Float(out.x - 2.5f, out.y - 2.5f, 5, 5), false);
                    }
                }
                break;
            }
            default:
                break;
        }
        return g;
    }

    private static void mark(GeneralPath g, float x, float y, float r) {
        g.append(new Rectangle2D.Float(x - r, y - r, r * 2, r * 2), false);
    }

    private static void poly(GeneralPath g, List<Point2D.Float> p) {
        for (int i = 0; i < p.size(); i++) {
            if (i == 0) {
                g.moveTo(p.get(i).x, p.get(i).y);
            } else {
                g.lineTo(p.get(i).x, p.get(i).y);
            }
        }
    }

    // ------------------------------------------------------------ finishing

    private void finishCurve(boolean close) {
        active = false;
        down = false;
        if (anchors.size() < 2) {
            anchors.clear();
            handles.clear();
            return;
        }
        closed = close && anchors.size() >= 2;
        result = curve(anchors, handles, closed);
        if (closed) {
            result.remove(result.size() - 1);   // the tracer joins the end to the start
        }
        finished = true;
    }

    private void finishArc() {
        bending = false;
        active = false;
        result = arc(x0, y0, cx, cy, x1, y1);
        closed = false;
        finished = true;
    }

    // ------------------------------------------------------------ geometry

    /** A circle round (cx, cy) through (px, py), starting there */
    static List<Point2D.Float> circle(float cx, float cy, float px, float py) {
        double r = Math.hypot(px - cx, py - cy);
        double a0 = Math.atan2(py - cy, px - cx);
        return ring(cx, cy, r, r, a0);
    }

    static Rectangle2D box(float x0, float y0, float x1, float y1, boolean square) {
        double w = Math.abs(x1 - x0), h = Math.abs(y1 - y0);
        if (square) {
            double s = Math.max(w, h);
            w = s;
            h = s;
        }
        double x = x1 >= x0 ? x0 : x0 - w, y = y1 >= y0 ? y0 : y0 - h;
        return new Rectangle2D.Double(x, y, w, h);
    }

    /** An ellipse in the box from (x0, y0) to (x1, y1), starting at its top */
    static List<Point2D.Float> ellipse(float x0, float y0, float x1, float y1, boolean square) {
        Rectangle2D b = box(x0, y0, x1, y1, square);
        return ring(b.getCenterX(), b.getCenterY(), b.getWidth() / 2, b.getHeight() / 2, -Math.PI / 2);
    }

    /** Points round an ellipse, about STEP apart, from angle a0, not repeating the first */
    private static List<Point2D.Float> ring(double cx, double cy, double rx, double ry, double a0) {
        double perimeter = Math.PI * (3 * (rx + ry) - Math.sqrt((3 * rx + ry) * (rx + 3 * ry)));
        int n = (int) Math.max(24, Math.min(2000, Math.ceil(perimeter / STEP)));
        List<Point2D.Float> p = new ArrayList<Point2D.Float>(n);
        for (int i = 0; i < n; i++) {
            double a = a0 + 2 * Math.PI * i / n;
            p.add(new Point2D.Float((float) (cx + Math.cos(a) * rx), (float) (cy + Math.sin(a) * ry)));
        }
        return p;
    }

    /** The arc from (ax, ay) through (mx, my) to (bx, by); a straight line if they are in a row */
    static List<Point2D.Float> arc(float ax, float ay, float mx, float my, float bx, float by) {
        double d = 2 * (ax * (my - by) + mx * (by - ay) + bx * (ay - my));
        double chord = Math.hypot(bx - ax, by - ay);
        if (Math.abs(d) < 1e-6 * Math.max(1, chord * chord) || Line2D.ptLineDist(ax, ay, bx, by, mx, my) < 0.5) {
            return line(ax, ay, bx, by);
        }
        double a2 = ax * ax + ay * ay, m2 = mx * mx + my * my, b2 = bx * bx + by * by;
        double ux = (a2 * (my - by) + m2 * (by - ay) + b2 * (ay - my)) / d;
        double uy = (a2 * (bx - mx) + m2 * (ax - bx) + b2 * (mx - ax)) / d;
        double r = Math.hypot(ax - ux, ay - uy);
        double s = Math.atan2(ay - uy, ax - ux), m = Math.atan2(my - uy, mx - ux), e = Math.atan2(by - uy, bx - ux);
        // go round the way that passes the middle point
        double sweep = norm(e - s), toMid = norm(m - s);
        if (toMid > sweep) {
            sweep -= 2 * Math.PI;   // the other way round
        }
        int n = (int) Math.max(8, Math.min(2000, Math.ceil(Math.abs(sweep) * r / STEP)));
        List<Point2D.Float> p = new ArrayList<Point2D.Float>(n + 1);
        for (int i = 0; i <= n; i++) {
            double a = s + sweep * i / n;
            p.add(new Point2D.Float((float) (ux + Math.cos(a) * r), (float) (uy + Math.sin(a) * r)));
        }
        p.set(0, new Point2D.Float(ax, ay));
        p.set(n, new Point2D.Float(bx, by));
        return p;
    }

    /** an angle in 0..2 PI */
    private static double norm(double a) {
        a %= 2 * Math.PI;
        return a < 0 ? a + 2 * Math.PI : a;
    }

    private static List<Point2D.Float> line(float ax, float ay, float bx, float by) {
        int n = (int) Math.max(1, Math.ceil(Math.hypot(bx - ax, by - ay) / STEP));
        List<Point2D.Float> p = new ArrayList<Point2D.Float>(n + 1);
        for (int i = 0; i <= n; i++) {
            float t = i / (float) n;
            p.add(new Point2D.Float(ax + (bx - ax) * t, ay + (by - ay) * t));
        }
        return p;
    }

    /**
     * The curve through the anchors: a cubic between each pair, leaving a point along its
     * handle and arriving along the mirror of the next point's handle (straight where there
     * are none). Closed: back to the first point at the end.
     */
    static List<Point2D.Float> curve(List<Point2D.Float> a, List<Point2D.Float> h, boolean closed) {
        List<Point2D.Float> p = new ArrayList<Point2D.Float>();
        if (a.isEmpty()) {
            return p;
        }
        p.add(a.get(0));
        int segs = closed ? a.size() : a.size() - 1;
        for (int i = 0; i < segs; i++) {
            Point2D.Float p0 = a.get(i), p3 = a.get((i + 1) % a.size());
            Point2D.Float out = h.get(i), nextOut = h.get((i + 1) % a.size());
            Point2D.Float p1 = out != null ? out : p0;
            Point2D.Float p2 = nextOut != null ? new Point2D.Float(2 * p3.x - nextOut.x, 2 * p3.y - nextOut.y) : p3;
            CubicCurve2D.Float cc = new CubicCurve2D.Float(p0.x, p0.y, p1.x, p1.y, p2.x, p2.y, p3.x, p3.y);
            double len = p0.distance(p1) + p1.distance(p2) + p2.distance(p3);   // a bound on its length
            int n = (int) Math.max(1, Math.min(2000, Math.ceil(len / STEP)));
            for (int k = 1; k <= n; k++) {
                double t = k / (double) n, u = 1 - t;
                double x = u * u * u * cc.x1 + 3 * u * u * t * cc.ctrlx1 + 3 * u * t * t * cc.ctrlx2 + t * t * t * cc.x2;
                double y = u * u * u * cc.y1 + 3 * u * u * t * cc.ctrly1 + 3 * u * t * t * cc.ctrly2 + t * t * t * cc.y2;
                p.add(new Point2D.Float((float) x, (float) y));
            }
        }
        return p;
    }
}
