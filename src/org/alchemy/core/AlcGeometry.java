/*
 * This file is part of the Alchemy project - http://al.chemy.org
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Color;
import java.awt.KeyEventDispatcher;
import java.awt.KeyboardFocusManager;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.List;
import java.util.prefs.Preferences;

/**
 * Kinseam: geometric shapes with any brush (toolbar: Shape).
 *
 * Click Polygon - click each corner; a guide follows the mouse. Click the first corner to close
 * the shape, double-click (or Enter) to finish it open, Esc to cancel.
 * Straighten - draw roughly; when the pen lifts, corners are found and the edges made straight
 * (hold Shift as you lift to snap the edges to 15 degree steps). A stroke ending near its start
 * closes.
 *
 * Curve, Circle, Ellipse and Arc - see AlcShapeGesture.
 *
 * Every way, the finished shape is then "traced" for the brush: it gets a press, drags along the
 * straight edges and a release, exactly as if you had drawn it by hand - so every brush, affect,
 * undo, songs and recording work as usual.
 */
final class AlcGeometry {

    static final int FREEHAND = 0, POLYGON = 1, STRAIGHTEN = 2;
    static final String[] NAMES = {"Freehand", "Click Polygon", "Straighten", "Curve", "Circle", "Ellipse", "Arc"};
    /** the same, as MCP calls them */
    static final String[] KEYS = {"freehand", "polygon", "straighten", "curve", "circle", "ellipse", "arc"};
    private static final Preferences PREFS = Preferences.userRoot().node("org/alchemy/geometry");
    private static int mode = Math.max(0, Math.min(NAMES.length - 1, PREFS.getInt("mode", FREEHAND)));
    /** Curve, Circle, Ellipse, Arc: the shape being placed */
    private static AlcShapeGesture gesture;
    /** The shape is being traced for the brush: events pass straight through */
    static volatile boolean replaying;

    private static final List<Point2D.Float> pts = new ArrayList<Point2D.Float>();
    private static AlcShape guide;
    private static boolean polygonOpen;      // Click Polygon: corners placed, not finished yet
    private static Point2D.Float cursor;
    private static KeyEventDispatcher keys;
    private static Runnable onChange;

    private AlcGeometry() {
    }

    static int getMode() {
        return mode;
    }

    static void setMode(int m) {
        cancel();
        mode = Math.max(0, Math.min(NAMES.length - 1, m));
        PREFS.putInt("mode", mode);
        AlcWindowMemory.flushSoon();
        if (onChange != null) {
            onChange.run();
        }
        if (Alchemy.window != null) {
            AlcMidiMap.toast(Alchemy.window.getContentPane(), "Shape: " + NAMES[mode]);
        }
    }

    /** Kinseam MCP: switch for a moment without a toast or saving it */
    static void setModeQuietly(int m) {
        cancel();
        mode = Math.max(0, Math.min(NAMES.length - 1, m));
    }

    /** A mode whose shape is placed with clicks (a drawn stroke can't be one) */
    static boolean clicky(int m) {
        return m == POLYGON || m == AlcShapeGesture.CURVE || m == AlcShapeGesture.ARC;
    }

    /** The MCP name of a mode, or -1 */
    static int modeFor(String key) {
        String k = key == null ? "" : key.toLowerCase();
        for (int i = 0; i < KEYS.length; i++) {
            if (k.startsWith(KEYS[i].substring(0, Math.min(4, KEYS[i].length())))) {
                return i;
            }
        }
        return -1;
    }

    static void cycle() {
        setMode((mode + 1) % NAMES.length);
    }

    static void onChange(Runnable r) {
        onChange = r;
    }

    /** Only the person's own pen: not songs, recordings or a shape being traced */
    private static boolean live(AlcCanvas c) {
        return mode != FREEHAND && !replaying && !AlcSongs.get().isFeeding() && !AlcAutoDraw.get().isReplaying();
    }

    // ------------------------------------------------------------ events from the canvas

    /** @return true if the canvas should not pass this on to the brush */
    static boolean pressed(AlcCanvas c, MouseEvent e) {
        if (!live(c)) {
            return false;
        }
        Point2D.Float p = new Point2D.Float(e.getX(), e.getY());
        if (mode >= AlcShapeGesture.CURVE) {
            if (gesture == null || gesture.kind != mode || gesture.finished()) {
                gesture = new AlcShapeGesture(mode);
            }
            gesture.press(p.x, p.y, e.getClickCount(), javax.swing.SwingUtilities.isRightMouseButton(e), e.isShiftDown());
            follow(c, p);
            return true;
        }
        if (mode == STRAIGHTEN) {
            pts.clear();
            pts.add(p);
            showGuide(c, false);
            return true;
        }
        // Click Polygon
        if (javax.swing.SwingUtilities.isRightMouseButton(e)) {
            if (polygonOpen) {
                finish(c, false);
            }
            return true;
        }
        if (!polygonOpen) {
            pts.clear();
            pts.add(p);
            polygonOpen = true;
            cursor = p;
            listenForKeys(c);
            showGuide(c, true);
            return true;
        }
        if (e.getClickCount() >= 2) {
            // double-click: the first click of it already placed this corner
            finish(c, false);
            return true;
        }
        if (pts.size() >= 3 && p.distance(pts.get(0)) < 12) {
            finish(c, true);
            return true;
        }
        if (p.distance(pts.get(pts.size() - 1)) > 2) {
            pts.add(p);
        }
        showGuide(c, true);
        return true;
    }

    static boolean dragged(AlcCanvas c, MouseEvent e) {
        if (!live(c)) {
            return false;
        }
        Point2D.Float p = new Point2D.Float(e.getX(), e.getY());
        if (mode >= AlcShapeGesture.CURVE) {
            if (gesture != null) {
                gesture.drag(p.x, p.y, e.isShiftDown());
                follow(c, p);
            }
            return true;
        }
        if (mode == STRAIGHTEN) {
            if (!pts.isEmpty() && p.distance(pts.get(pts.size() - 1)) >= 1.5) {
                pts.add(p);
                showGuide(c, false);
            }
            return true;
        }
        cursor = p;
        showGuide(c, true);
        return polygonOpen;
    }

    static boolean released(AlcCanvas c, MouseEvent e) {
        if (!live(c)) {
            return false;
        }
        if (mode >= AlcShapeGesture.CURVE) {
            if (gesture != null) {
                Point2D.Float p = new Point2D.Float(e.getX(), e.getY());
                boolean was = gesture.active();
                gesture.release(p.x, p.y, e.isShiftDown());
                if (was && !gesture.active() && !gesture.finished()) {
                    // a tap: the brush gets it as a tap
                    gesture = null;
                    clearGuide(c);
                    List<Point2D.Float> one = new ArrayList<Point2D.Float>();
                    one.add(p);
                    trace(c, one, false);
                    return true;
                }
                follow(c, p);
            }
            return true;
        }
        if (mode == STRAIGHTEN) {
            if (pts.size() < 2) {
                // a tap: the brush gets it as a tap
                clearGuide(c);
                List<Point2D.Float> one = new ArrayList<Point2D.Float>(pts);
                pts.clear();
                if (!one.isEmpty()) {
                    trace(c, one, false);
                }
                return true;
            }
            List<Point2D.Float> raw = new ArrayList<Point2D.Float>(pts);
            pts.clear();
            clearGuide(c);
            straightenAndTrace(c, raw, e.isShiftDown());
            return true;
        }
        return polygonOpen;
    }

    static void moved(AlcCanvas c, MouseEvent e) {
        if (mode >= AlcShapeGesture.CURVE && gesture != null && gesture.active() && !replaying) {
            gesture.move(e.getX(), e.getY());
            follow(c, null);
            return;
        }
        if (mode == POLYGON && polygonOpen && !replaying) {
            cursor = new Point2D.Float(e.getX(), e.getY());
            showGuide(c, true);
        }
    }

    // ------------------------------------------------------------ Curve, Circle, Ellipse, Arc

    /** After an event: show the guide while placing; trace the shape once it is done */
    private static void follow(AlcCanvas c, Point2D.Float p) {
        AlcShapeGesture g = gesture;
        if (g == null) {
            return;
        }
        if (g.finished()) {
            gesture = null;
            clearGuide(c);
            stopKeys();
            trace(c, g.points(), g.closed());
        } else if (g.active()) {
            listenForKeys(c);
            setGuide(c, g.guide());
        } else {
            gesture = null;
            clearGuide(c);
            stopKeys();
        }
    }

    // ------------------------------------------------------------ the guide

    private static void showGuide(AlcCanvas c, boolean withCursor) {
        GeneralPath path = new GeneralPath();
        for (int i = 0; i < pts.size(); i++) {
            Point2D.Float p = pts.get(i);
            if (i == 0) {
                path.moveTo(p.x, p.y);
            } else {
                path.lineTo(p.x, p.y);
            }
        }
        if (withCursor && cursor != null && !pts.isEmpty()) {
            path.lineTo(cursor.x, cursor.y);
        }
        // small squares on the corners (Click Polygon), the first one bigger: click it to close
        if (withCursor) {
            for (int i = 0; i < pts.size(); i++) {
                Point2D.Float p = pts.get(i);
                float r = i == 0 ? 5 : 3;
                path.append(new java.awt.geom.Rectangle2D.Float(p.x - r, p.y - r, r * 2, r * 2), false);
            }
        }
        setGuide(c, path);
    }

    private static void setGuide(AlcCanvas c, GeneralPath path) {
        if (guide == null) {
            guide = new AlcShape(path, new Color(0xDDB65C), 220, AlcConstants.STYLE_STROKE, 1.5f);
            c.guideShapes.add(guide);
        } else {
            guide.setPath(path);
            if (!c.guideShapes.contains(guide)) {
                c.guideShapes.add(guide);
            }
        }
        c.redraw();
        c.requestRedraw();
    }

    private static void clearGuide(AlcCanvas c) {
        if (guide != null) {
            c.guideShapes.remove(guide);
            guide = null;
            c.redraw();
            c.requestRedraw();
        }
    }

    // ------------------------------------------------------------ Click Polygon

    private static void finish(AlcCanvas c, boolean closed) {
        List<Point2D.Float> corners = new ArrayList<Point2D.Float>(pts);
        cancel();
        if (corners.size() >= 2) {
            trace(c, corners, closed);
        }
    }

    /** Throw away a polygon being placed (Esc, or changing mode) */
    static void cancel() {
        polygonOpen = false;
        pts.clear();
        cursor = null;
        gesture = null;
        if (Alchemy.canvas != null) {
            clearGuide(Alchemy.canvas);
        }
        stopKeys();
    }

    private static void stopKeys() {
        if (keys != null) {
            KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(keys);
            keys = null;
        }
    }

    private static void listenForKeys(final AlcCanvas c) {
        if (keys != null) {
            return;
        }
        keys = new KeyEventDispatcher() {

            public boolean dispatchKeyEvent(KeyEvent e) {
                if (e.getID() != KeyEvent.KEY_PRESSED) {
                    return false;
                }
                AlcShapeGesture g = gesture;
                if (g != null && g.active()) {
                    if (e.getKeyCode() == KeyEvent.VK_ESCAPE) {
                        cancel();
                        return true;
                    }
                    if (e.getKeyCode() == KeyEvent.VK_ENTER && g.enter(e.isShiftDown())) {
                        follow(c, null);
                        return true;
                    }
                    if (e.getKeyCode() == KeyEvent.VK_BACK_SPACE && !e.isControlDown() && g.backspace()) {
                        follow(c, null);
                        return true;
                    }
                    return false;
                }
                if (!polygonOpen) {
                    return false;
                }
                if (e.getKeyCode() == KeyEvent.VK_ESCAPE) {
                    cancel();
                    return true;
                }
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    finish(c, e.isShiftDown());   // Shift+Enter closes it
                    return true;
                }
                if (e.getKeyCode() == KeyEvent.VK_BACK_SPACE && !e.isControlDown() && pts.size() > 1) {
                    pts.remove(pts.size() - 1);   // take back the last corner
                    showGuide(c, true);
                    return true;
                }
                return false;
            }
        };
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(keys);
    }

    // ------------------------------------------------------------ Straighten

    private static void straightenAndTrace(AlcCanvas c, List<Point2D.Float> raw, boolean snap) {
        // closed if it ends near where it began
        float len = 0;
        for (int i = 1; i < raw.size(); i++) {
            len += raw.get(i).distance(raw.get(i - 1));
        }
        Point2D.Float first = raw.get(0), last = raw.get(raw.size() - 1);
        boolean closed = raw.size() > 4 && first.distance(last) < Math.max(18f, len * 0.08f);
        // corners: the fewest points that stay within a few pixels of what was drawn
        java.awt.geom.Rectangle2D b = bounds(raw);
        float tol = (float) Math.max(4.0, Math.hypot(b.getWidth(), b.getHeight()) * 0.035);
        List<Point2D.Float> corners;
        if (closed) {
            // split at the point furthest from the start, so the start isn't forced to be a corner
            int far = 0;
            double fd = -1;
            for (int i = 0; i < raw.size(); i++) {
                double d = raw.get(i).distance(first);
                if (d > fd) {
                    fd = d;
                    far = i;
                }
            }
            List<Point2D.Float> a = simplify(raw.subList(0, far + 1), tol);
            List<Point2D.Float> bb = simplify(raw.subList(far, raw.size()), tol);
            corners = new ArrayList<Point2D.Float>(a);
            corners.addAll(bb.subList(1, bb.size()));
            corners.remove(corners.size() - 1);   // the end is the start again
            corners = dropStraight(dropShort(corners, true, Math.max(tol * 3, len * 0.05f)), true);
        } else {
            corners = dropStraight(dropShort(simplify(raw, tol), false, Math.max(tol * 3, len * 0.05f)), false);
        }
        if (snap) {
            corners = snapAngles(corners, closed);
        }
        trace(c, corners, closed);
    }

    private static java.awt.geom.Rectangle2D bounds(List<Point2D.Float> p) {
        java.awt.geom.Rectangle2D.Float r = new java.awt.geom.Rectangle2D.Float(p.get(0).x, p.get(0).y, 0, 0);
        for (Point2D.Float q : p) {
            r.add(q);
        }
        return r;
    }

    /** Ramer-Douglas-Peucker: keep the points the line can't do without */
    private static List<Point2D.Float> simplify(List<Point2D.Float> p, float tol) {
        List<Point2D.Float> out = new ArrayList<Point2D.Float>();
        if (p.size() < 3) {
            out.addAll(p);
            return out;
        }
        boolean[] keep = new boolean[p.size()];
        keep[0] = keep[p.size() - 1] = true;
        rdp(p, 0, p.size() - 1, tol, keep);
        for (int i = 0; i < p.size(); i++) {
            if (keep[i]) {
                out.add(p.get(i));
            }
        }
        return out;
    }

    private static void rdp(List<Point2D.Float> p, int a, int b, float tol, boolean[] keep) {
        if (b <= a + 1) {
            return;
        }
        Point2D.Float pa = p.get(a), pb = p.get(b);
        double max = -1;
        int idx = -1;
        for (int i = a + 1; i < b; i++) {
            double d = java.awt.geom.Line2D.ptSegDist(pa.x, pa.y, pb.x, pb.y, p.get(i).x, p.get(i).y);
            if (d > max) {
                max = d;
                idx = i;
            }
        }
        if (max > tol) {
            keep[idx] = true;
            rdp(p, a, idx, tol, keep);
            rdp(p, idx, b, tol, keep);
        }
    }

    /** Two corners very close together are one corner (a little kink isn't an edge) */
    private static List<Point2D.Float> dropShort(List<Point2D.Float> p, boolean closed, float min) {
        List<Point2D.Float> out = new ArrayList<Point2D.Float>(p);
        boolean changed = true;
        while (changed && out.size() > (closed ? 3 : 2)) {
            changed = false;
            int n = out.size();
            for (int i = 0; i < (closed ? n : n - 1); i++) {
                Point2D.Float a = out.get(i), b = out.get((i + 1) % n);
                if (a.distance(b) < min) {
                    boolean aEnd = !closed && i == 0, bEnd = !closed && i + 1 == n - 1;
                    if (bEnd) {
                        out.remove(i);   // keep the end where it was
                    } else if (aEnd) {
                        out.remove(i + 1);
                    } else {
                        out.set(i, new Point2D.Float((a.x + b.x) / 2, (a.y + b.y) / 2));
                        out.remove((i + 1) % n);
                    }
                    changed = true;
                    break;
                }
            }
        }
        return out;
    }

    /** Corners where the line hardly turns (under 20 degrees) aren't corners */
    private static List<Point2D.Float> dropStraight(List<Point2D.Float> p, boolean closed) {
        List<Point2D.Float> out = new ArrayList<Point2D.Float>(p);
        boolean changed = true;
        while (changed && out.size() > (closed ? 3 : 2)) {
            changed = false;
            int n = out.size();
            for (int i = closed ? 0 : 1; i < (closed ? n : n - 1); i++) {
                Point2D.Float a = out.get((i - 1 + n) % n), m = out.get(i), b = out.get((i + 1) % n);
                double a1 = Math.atan2(m.y - a.y, m.x - a.x), a2 = Math.atan2(b.y - m.y, b.x - m.x);
                double turn = Math.abs(Math.IEEEremainder(a2 - a1, Math.PI * 2));
                if (turn < Math.toRadians(20)) {
                    out.remove(i);
                    changed = true;
                    break;
                }
            }
        }
        return out;
    }

    /** Shift: every edge turned to the nearest 15 degrees, keeping its length (a closed shape is closed again) */
    private static List<Point2D.Float> snapAngles(List<Point2D.Float> p, boolean closed) {
        if (p.size() < 2) {
            return p;
        }
        List<Point2D.Float> out = new ArrayList<Point2D.Float>();
        out.add(p.get(0));
        int edges = closed ? p.size() : p.size() - 1;
        float x = p.get(0).x, y = p.get(0).y;
        double step = Math.toRadians(15);
        for (int i = 0; i < edges - (closed ? 1 : 0); i++) {
            Point2D.Float a = p.get(i), b = p.get((i + 1) % p.size());
            double ang = Math.round(Math.atan2(b.y - a.y, b.x - a.x) / step) * step;
            double len = a.distance(b);
            x += (float) (Math.cos(ang) * len);
            y += (float) (Math.sin(ang) * len);
            out.add(new Point2D.Float(x, y));
        }
        return out;
    }

    // ------------------------------------------------------------ tracing the shape for the brush

    /** The brush draws the shape: press at the first corner, drags along the edges, release */
    private static void trace(AlcCanvas c, List<Point2D.Float> corners, boolean closed) {
        List<Point2D.Float> path = new ArrayList<Point2D.Float>(corners);
        if (closed && corners.size() > 2) {
            path.add(corners.get(0));
        }
        int mods = InputEvent.BUTTON1_DOWN_MASK;
        long when = AlcTime.ms();
        replaying = true;
        try {
            Point2D.Float p0 = path.get(0);
            c.mousePressed(event(c, MouseEvent.MOUSE_PRESSED, when, mods, p0));
            Point2D.Float prev = p0;
            for (int i = 1; i < path.size(); i++) {
                Point2D.Float q = path.get(i);
                double d = prev.distance(q);
                int steps = Math.max(1, (int) Math.ceil(d / 3.0));
                for (int k = 1; k <= steps; k++) {
                    float t = (float) k / steps;
                    when += 4;
                    c.mouseDragged(event(c, MouseEvent.MOUSE_DRAGGED, when, mods,
                            new Point2D.Float(prev.x + (q.x - prev.x) * t, prev.y + (q.y - prev.y) * t)));
                }
                prev = q;
            }
            when += 4;
            c.mouseReleased(event(c, MouseEvent.MOUSE_RELEASED, when, 0, prev));
        } finally {
            replaying = false;
        }
    }

    private static MouseEvent event(AlcCanvas c, int id, long when, int mods, Point2D.Float p) {
        return new MouseEvent(c, id, when, mods, Math.round(p.x), Math.round(p.y), 1, false, MouseEvent.BUTTON1);
    }
}
