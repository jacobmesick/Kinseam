/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.GradientPaint;
import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;

/**
 * Kinseam Clips: a clip's brush copy draws on its own private canvas, at the size it was
 * recorded. The real canvas holds a stand-in for each of the copy's strokes - moved to where
 * the clip was fired and scaled - that follows it every frame, so it animates like the copy
 * while everything else (Clear, Undo, Motion, saving, Spout) sees an ordinary stroke.
 */
final class AlcClipStandIn {

    private AlcClipStandIn() {
    }

    /** The clip's centre (cx, cy on the copy's canvas) onto (px, py) on the real one, scaled */
    static AffineTransform place(float px, float py, float scale, float cx, float cy) {
        AffineTransform t = AffineTransform.getTranslateInstance(px, py);
        t.scale(scale, scale);
        t.translate(-cx, -cy);
        return t;
    }

    /** A new stand-in for the copy's stroke src */
    static AlcShape make(AlcShape src, AffineTransform at, float scale) {
        AlcShape s = new AlcShape(new GeneralPath(), src.getColor(), src.getAlpha(), src.getStyle(), src.getLineWidth() * scale);
        follow(src, s, at, scale);
        return s;
    }

    /** Bring the stand-in up to date with src; false if src hasn't changed since last time */
    static boolean follow(AlcShape src, AlcShape s, AffineTransform at, float scale) {
        int ch = src.changes;
        AlcShape.Dots d = src.dots;
        AlcInk ink = src.getInk();
        GeneralPath sp = ink != null ? null : src.getPath();
        if (s.clipSeen == ch && (d == null) == (s.dots == null)) {
            return false;
        }
        s.clipSeen = ch;
        if (ink != null) {
            s.setInk(ink.moved(at, scale));
        } else {
            GeneralPath p = sp == null ? new GeneralPath() : new GeneralPath(sp);
            p.transform(at);
            s.setPath(p);
        }
        if (src.getColor() != null && !src.getColor().equals(s.getColor())) {
            s.setColor(src.getColor());
        }
        if (s.getAlpha() != src.getAlpha()) {
            s.setAlpha(src.getAlpha());
        }
        if (s.getBlend() != src.getBlend()) {
            s.setBlend(src.getBlend());
        }
        s.setShading(src.getShading(), src.getShadeDepth(), src.getTravel());
        if (s.getStyle() != src.getStyle()) {
            s.setStyle(src.getStyle());
        }
        float lw = src.getLineWidth() * scale;
        if (s.getLineWidth() != lw) {
            s.setLineWidth(lw);
        }
        GradientPaint g = src.getGradientPaint();
        if (g != null) {
            Point2D a = at.transform(g.getPoint1(), null), b = at.transform(g.getPoint2(), null);
            s.setGradientPaint(new GradientPaint(a, g.getColor1(), b, g.getColor2(), g.isCyclic()));
        } else if (s.getGradientPaint() != null) {
            s.setGradientPaint(null);
        }
        if (src.brush != null) {
            s.brush = src.brush;
        }
        if (d != null && d.n > 0 && d.path == sp) {
            float[] x = new float[d.n], y = new float[d.n], r = new float[d.n];
            float[] pt = new float[2];
            for (int i = 0; i < d.n; i++) {
                pt[0] = d.x[i];
                pt[1] = d.y[i];
                at.transform(pt, 0, pt, 0, 1);
                x[i] = pt[0];
                y[i] = pt[1];
                r[i] = d.r[i] * scale;
            }
            s.setDots(x, y, r, d.kind.clone(), d.n, d.mayOverlap);
        }
        return true;
    }
}
