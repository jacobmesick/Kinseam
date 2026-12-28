/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Kinseam living SVG: one opened drawing. Private copies of its brushes (as Clips use) are given the recorded
 * pen, each stroke with its own recipe, seed and colours, and hear the music playing now. The canvas gets a
 * stand-in for every shape they make, which follows it each frame until it is undone or cleared.
 * Swing thread only.
 */
final class AlcLivingRun {

    /** laying a big finished drawing is spread over frames: this much of each, ms */
    private static final long BUDGET_MS = 10;

    final String name;
    /** strokes drawn while affects were on: those aren't played again */
    int withAffects;
    private final boolean finished;
    /** from the drawing's canvas to this one: whole, centred, never stretched */
    private final AffineTransform fit;
    private final float fitScale;
    private final List<AlcLivingDrawing.Item> items;
    /** when each item starts, ms from the beginning (drawing it again) */
    private final long[] starts;
    /** when each stroke leaves the canvas again (Long.MAX_VALUE: never) */
    private final long[] leaves;
    private final int[] fed;
    private final boolean[] over;
    private final long began = AlcTime.ms();
    private int next, strokes, drawn;
    private boolean fedAll, frozen;
    private final Map<String, AlcPreviewSandbox> boxes = new HashMap<String, AlcPreviewSandbox>();
    private final IdentityHashMap<AlcShape, AlcShape> standIns = new IdentityHashMap<AlcShape, AlcShape>();
    private final List<AlcShape> stills = new ArrayList<AlcShape>();
    /** brushes this Kinseam doesn't have, or can't run as a copy: their strokes stand still */
    final java.util.TreeSet<String> still = new java.util.TreeSet<String>();

    AlcLivingRun(AlcLivingDrawing d, boolean finished, String name) {
        this.name = name;
        this.finished = finished;
        AlcCanvas c = Alchemy.canvas;
        float cw = Math.max(1, c.getWidth()), ch = Math.max(1, c.getHeight());
        fitScale = d.w == cw && d.h == ch ? 1 : Math.min(cw / d.w, ch / d.h);
        fit = AffineTransform.getTranslateInstance((cw - d.w * fitScale) / 2, (ch - d.h * fitScale) / 2);
        fit.scale(fitScale, fitScale);
        items = new ArrayList<AlcLivingDrawing.Item>();
        for (AlcLivingDrawing.Item it : d.items) {
            if (it instanceof AlcLivingDrawing.Stroke) {
                AlcLivingDrawing.Stroke s = AlcLiving.copy((AlcLivingDrawing.Stroke) it);
                if (finished && s.gone >= 0) {
                    continue;   // it had left the drawing by the end
                }
                s.place.preConcatenate(fit);
                s.mirror = fitted(s.mirror);
                s.stills.addAll(((AlcLivingDrawing.Stroke) it).stills);
                items.add(s);
                strokes++;
                withAffects += s.affects.length() > 0 ? 1 : 0;
            } else {
                items.add(it);
            }
        }
        starts = starts(items);
        leaves = leaves(items, starts);
        fed = new int[items.size()];
        over = new boolean[items.size()];
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i) instanceof AlcLivingDrawing.Stroke) {
                // saved again, it keeps the pauses it plays with
                ((AlcLivingDrawing.Stroke) items.get(i)).start = began + starts[i];
                ((AlcLivingDrawing.Stroke) items.get(i)).gone = -1;
            }
        }
    }

    /** When each item is drawn: the strokes as they were, with long waits cut short; a still shape as the stroke under it ends */
    static long[] starts(List<AlcLivingDrawing.Item> items) {
        final long[] out = new long[items.size()];
        final List<Integer> order = new ArrayList<Integer>();
        for (int i = 0; i < out.length; i++) {
            if (items.get(i) instanceof AlcLivingDrawing.Stroke) {
                order.add(i);
            }
        }
        final List<AlcLivingDrawing.Item> all = items;
        java.util.Collections.sort(order, new java.util.Comparator<Integer>() {

            public int compare(Integer a, Integer b) {
                return Long.compare(((AlcLivingDrawing.Stroke) all.get(a)).start, ((AlcLivingDrawing.Stroke) all.get(b)).start);
            }
        });
        long end = -1, cut = 0;   // the end of everything so far as it was drawn, and the waiting taken out
        for (int i : order) {
            AlcLivingDrawing.Stroke s = (AlcLivingDrawing.Stroke) items.get(i);
            long wait = end < 0 ? s.start : s.start - end;
            long most = end < 0 ? 0 : AlcLiving.MAX_PAUSE;
            if (wait > most) {
                cut += wait - most;
            }
            out[i] = s.start - cut;
            end = Math.max(end, s.start + s.length());
        }
        long at = 0;
        for (int i = 0; i < out.length; i++) {
            if (items.get(i) instanceof AlcLivingDrawing.Stroke) {
                at = out[i] + ((AlcLivingDrawing.Stroke) items.get(i)).length();
            } else {
                out[i] = at;
            }
        }
        return out;
    }

    /** When the limit took strokes off: as long after the latest stroke begun as it was */
    static long[] leaves(List<AlcLivingDrawing.Item> items, long[] starts) {
        long[] out = new long[items.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = Long.MAX_VALUE;
            long gone = items.get(i) instanceof AlcLivingDrawing.Stroke ? ((AlcLivingDrawing.Stroke) items.get(i)).gone : -1;
            if (gone < 0) {
                continue;
            }
            int after = i;
            for (int k = 0; k < out.length; k++) {
                if (items.get(k) instanceof AlcLivingDrawing.Stroke) {
                    long at = ((AlcLivingDrawing.Stroke) items.get(k)).start;
                    if (at <= gone && at >= ((AlcLivingDrawing.Stroke) items.get(after)).start) {
                        after = k;
                    }
                }
            }
            AlcLivingDrawing.Stroke a = (AlcLivingDrawing.Stroke) items.get(after);
            out[i] = starts[after] + Math.min(gone - a.start, a.length() + AlcLiving.MAX_PAUSE);
        }
        return out;
    }

    /** A stroke's time on the canvas is over */
    private void leave(AlcLivingDrawing.Stroke s) {
        List<AlcShape> gone = new ArrayList<AlcShape>();
        for (AlcShape a : shapes()) {
            if (a.drawn == s) {
                gone.add(a);
            }
        }
        AlcLiving.get().trimmed(gone);
        for (AlcShape a : gone) {
            Alchemy.canvas.removeOutsideStroke(a);
            stills.remove(a);
        }
        follow();   // and the brush copies let it go
    }

    private AffineTransform[] fitted(AffineTransform[] m) {
        if (m == null || fit.isIdentity()) {
            return m;
        }
        AffineTransform[] out = new AffineTransform[m.length];
        try {
            AffineTransform back = fit.createInverse();
            for (int i = 0; i < m.length; i++) {
                out[i] = new AffineTransform(fit);
                out[i].concatenate(m[i]);
                out[i].concatenate(back);
            }
        } catch (java.awt.geom.NoninvertibleTransformException e) {
            return null;
        }
        return out;
    }

    AffineTransform fit() {
        return fit;
    }

    int drawn() {
        return drawn;
    }

    int total() {
        return strokes;
    }

    boolean isFedAll() {
        return fedAll;
    }

    /** Everything drawn, and nothing left that could still react */
    boolean done() {
        return frozen || fedAll && standIns.isEmpty();
    }

    List<AlcShape> shapes() {
        List<AlcShape> out = new ArrayList<AlcShape>(standIns.values());
        out.addAll(stills);
        return out;
    }

    void tick() {
        if (frozen) {
            return;
        }
        if (!fedAll) {
            if (finished) {
                long t0 = System.nanoTime();
                do {
                    whole(next++);
                    follow();   // stroke by stroke, so they lie on each other as they did
                } while (next < items.size() && System.nanoTime() - t0 < BUDGET_MS * 1000000);
                fedAll = next >= items.size();
            } else {
                again(AlcTime.ms() - began);
            }
        }
        follow();
    }

    /** One item at once. Its brush sees the stroke's own times, ending now */
    private void whole(int i) {
        if (i >= items.size()) {
            return;
        }
        if (items.get(i) instanceof AlcLivingDrawing.Still) {
            put((AlcLivingDrawing.Still) items.get(i), null);
            return;
        }
        AlcLivingDrawing.Stroke s = (AlcLivingDrawing.Stroke) items.get(i);
        long from = AlcTime.ms() - s.length();
        for (int k = 0; k < s.n; k++) {
            feed(s, k, from + s.t[k]);
        }
        drawn++;
    }

    /** Every pen event due by now, in the order they happened */
    private void again(long now) {
        pens(now);
        boolean waiting = false;
        for (int i = 0; i < leaves.length; i++) {
            if (leaves[i] == Long.MAX_VALUE) {
                continue;
            }
            if (over[i] && leaves[i] <= now) {
                leaves[i] = Long.MAX_VALUE;
                leave((AlcLivingDrawing.Stroke) items.get(i));
            } else {
                waiting = true;
            }
        }
        fedAll &= !waiting;
    }

    private void pens(long now) {
        while (true) {
            int first = -1;
            long at = Long.MAX_VALUE;
            boolean left = false;
            for (int i = 0; i < over.length; i++) {
                if (over[i]) {
                    continue;
                }
                left = true;
                AlcLivingDrawing.Item it = items.get(i);
                long t = starts[i] + (it instanceof AlcLivingDrawing.Stroke ? ((AlcLivingDrawing.Stroke) it).t[fed[i]] : 0);
                if (t < at) {
                    at = t;
                    first = i;
                }
            }
            if (!left) {
                fedAll = true;
                return;
            }
            if (at > now) {
                return;
            }
            if (items.get(first) instanceof AlcLivingDrawing.Still) {
                put((AlcLivingDrawing.Still) items.get(first), null);
                over[first] = true;
                continue;
            }
            AlcLivingDrawing.Stroke s = (AlcLivingDrawing.Stroke) items.get(first);
            feed(s, fed[first]++, began + at);
            if (fed[first] >= s.n) {
                over[first] = true;
                drawn++;
                follow();
            }
        }
    }

    private void feed(AlcLivingDrawing.Stroke s, int k, long when) {
        String brush = AlcRenames.current(s.brush);
        AlcPreviewSandbox box = box(brush, s);
        if (box == null) {
            if (k == 0) {
                still.add(brush);
                for (AlcLivingDrawing.Still st : s.stills) {
                    put(st, s);
                }
            }
            return;
        }
        char kind = s.kind[k];
        if (s.recipe != null) {
            AlcTime.pretend(when);   // a Brush Lab stroke goes by the pen's speed; other brushes keep one clock for everything
        }
        try {
            if (kind == 'P') {
                box.applyStroke(s);
            }
            box.canvas.sandboxPen(s.type[k], s.at(k, 3), s.at(k, 4), s.at(k, 5));
            box.pen(kind == 'P' ? MouseEvent.MOUSE_PRESSED : kind == 'D' ? MouseEvent.MOUSE_DRAGGED : MouseEvent.MOUSE_RELEASED,
                    s.at(k, 0), s.at(k, 1), s.at(k, 2));
        } catch (Throwable t) {
            // a copy must never disturb the show: this brush stands still from now on
            System.err.println("Kinseam living SVG: " + brush + " stands still - " + t);
            box.dispose();
            boxes.put(key(brush, s), null);
            still.add(brush);
            for (AlcLivingDrawing.Still st : s.stills) {
                put(st, s);
            }
        } finally {
            AlcTime.pretend(-1);
        }
    }

    private static String key(String brush, AlcLivingDrawing.Stroke s) {
        return brush + "\n" + s.w + "x" + s.h;
    }

    private AlcPreviewSandbox box(String brush, AlcLivingDrawing.Stroke s) {
        String key = key(brush, s);
        if (boxes.containsKey(key)) {
            return boxes.get(key);
        }
        AlcPreviewSandbox box = null;
        AlcModule real = AlcClipRun.find(brush);
        if (real != null && AlcPreviewSandbox.canPreview(real)) {
            try {
                box = AlcPreviewSandbox.createFrom(real, s.fields, s.w, s.h);
            } catch (Exception ex) {
                System.err.println("Kinseam living SVG: " + brush + " stands still - " + ex.getMessage());
            }
        }
        boxes.put(key, box);
        return box;
    }

    /** A finished shape. from: the stroke it was saved for (it stays with it when saved again) */
    private void put(AlcLivingDrawing.Still s, AlcLivingDrawing.Stroke from) {
        GeneralPath p = new GeneralPath(s.path);
        p.transform(fit);
        AlcShape sh = new AlcShape(p, new Color(s.color, true), s.alpha, s.style, s.lineWidth * fitScale);
        sh.setBlend(s.blend);
        sh.setShading(s.shading, s.shadeDepth, s.travel);
        if (s.gradient != null) {
            Point2D a = fit.transform(new Point2D.Float(s.gradient[0], s.gradient[1]), null);
            Point2D b = fit.transform(new Point2D.Float(s.gradient[2], s.gradient[3]), null);
            sh.setGradientPaint(new GradientPaint(a, new Color(s.g1, true), b, new Color(s.g2, true), s.cyclic));
        }
        sh.setMirror(fitted(s.mirror));
        sh.brush = s.brush.length() == 0 ? null : s.brush;
        sh.drawn = from != null || s.part == null ? from : AlcPuppets.standing(s.part, p);
        sh.opened = true;
        stills.add(sh);
        Alchemy.canvas.addOutsideStroke(sh);
        Alchemy.canvas.requestRedraw();
    }

    /** Stand-ins follow the copies' shapes; a shape gone from either side goes from both */
    private void follow() {
        AlcCanvas c = Alchemy.canvas;
        IdentityHashMap<AlcShape, Boolean> onReal = AlcStrokeRecorder.onCanvas();
        IdentityHashMap<AlcShape, Boolean> seen = new IdentityHashMap<AlcShape, Boolean>();
        boolean changed = false;
        for (AlcPreviewSandbox box : boxes.values()) {
            if (box == null || box.isDisposed()) {
                continue;
            }
            AlcCanvas b = box.canvas;
            for (List<AlcShape> list : new List[]{b.shapes, b.createShapes, b.affectShapes}) {
                for (Iterator<AlcShape> it = list.iterator(); it.hasNext();) {
                    AlcShape src = it.next();
                    AlcLivingDrawing.Stroke from = src.drawn;
                    AffineTransform at = from == null ? fit : from.place;
                    float scale = (float) Math.sqrt(Math.abs(at.getDeterminant()));
                    AlcShape s = standIns.get(src);
                    if (s == null) {
                        s = new AlcShape(new GeneralPath(), src.getColor(), src.getAlpha(), src.getStyle(), src.getLineWidth() * scale);
                        s.drawn = from;
                        s.opened = true;
                        s.brush = from == null ? null : from.brush;
                        s.setMirror(from == null ? null : from.mirror);
                        AlcClipStandIn.follow(src, s, at, scale);
                        s.takePaint(src, scale);
                        standIns.put(src, s);
                        c.addOutsideStroke(s);
                        changed = true;
                    } else if (!onReal.containsKey(s)) {
                        it.remove();   // Undo or the stroke limit took it off the canvas: the copy lets it go too
                        standIns.remove(src);
                        continue;
                    } else if (AlcClipStandIn.follow(src, s, at, scale)) {
                        s.takePaint(src, scale);
                        changed = true;
                    }
                    seen.put(src, Boolean.TRUE);
                }
            }
        }
        if (standIns.size() > seen.size()) {   // the copies dropped these (a trail fading out)
            for (Iterator<Map.Entry<AlcShape, AlcShape>> it = standIns.entrySet().iterator(); it.hasNext();) {
                Map.Entry<AlcShape, AlcShape> e = it.next();
                if (!seen.containsKey(e.getKey())) {
                    c.removeOutsideStroke(e.getValue());
                    it.remove();
                    changed = true;
                }
            }
        }
        if (changed) {
            c.requestRedraw();
        }
    }

    /** Stop reacting: the copies go, the shapes stay on the canvas as they are */
    void freeze() {
        if (frozen) {
            return;
        }
        frozen = true;
        for (AlcPreviewSandbox box : boxes.values()) {
            if (box != null) {
                box.dispose();
            }
        }
        boxes.clear();
    }
}
