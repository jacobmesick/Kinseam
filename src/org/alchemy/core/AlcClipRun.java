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
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Kinseam Clips: one firing of a clip. Each brush the clip used runs as a private copy (the
 * live preview's sandbox) fed the recorded pen events on schedule; the real canvas gets a
 * stand-in for every stroke the copies make, which follows it each frame (so the brush's own
 * animation shows) until the stroke is removed - by the brush, Clear or Undo.
 * Everything runs on the Swing thread.
 */
final class AlcClipRun {

    /** One recorded pen event and the stroke it belongs to */
    private static final class Ev {

        final AlcClip.Stroke stroke;
        final AlcClip.Pen pen;

        Ev(AlcClip.Stroke s, AlcClip.Pen p) {
            stroke = s;
            pen = p;
        }
    }

    final AlcClip clip;
    private final float scale;
    private final int speed;
    private final AffineTransform at;
    private final float cx, cy;
    private final int w, h;
    private final List<Ev> events = new ArrayList<Ev>();
    private final long[] times;
    private int next;
    private final long start;
    /** the brush copies by brush name; null value = that brush can't run as a copy */
    private final Map<String, AlcPreviewSandbox> boxes = new HashMap<String, AlcPreviewSandbox>();
    private final Map<String, Boolean> stillsPlayed = new HashMap<String, Boolean>();
    /** the copy's stroke -> its stand-in on the real canvas */
    private final IdentityHashMap<AlcShape, AlcShape> standIns = new IdentityHashMap<AlcShape, AlcShape>();
    /** stand-ins of brushes that couldn't run as copies (still) */
    private final List<AlcShape> stills = new ArrayList<AlcShape>();
    private boolean frozen;
    final long firedAt = AlcTime.ms();

    /** Fire clip with its centre at (px, py) on the real canvas */
    AlcClipRun(AlcClip clip, float px, float py, int sizePct, int speed) {
        this.clip = clip;
        this.scale = Math.max(0.01f, sizePct / 100f);
        this.speed = speed;
        AlcCanvas c = Alchemy.canvas;
        w = Math.max(64, c.getWidth());
        h = Math.max(64, c.getHeight());
        cx = w / 2f;
        cy = h / 2f;
        at = AlcClipStandIn.place(px, py, scale, cx, cy);
        for (AlcClip.Stroke s : clip.strokes) {
            for (AlcClip.Pen p : s.pens) {
                events.add(new Ev(s, p));
            }
        }
        java.util.Collections.sort(events, new java.util.Comparator<Ev>() {

            public int compare(Ev a, Ev b) {
                return a.pen.t < b.pen.t ? -1 : a.pen.t > b.pen.t ? 1 : 0;
            }
        });
        times = new long[events.size()];
        for (int i = 0; i < times.length; i++) {
            times[i] = events.get(i).pen.t;
        }
        start = AlcTime.ms();
    }

    boolean isFrozen() {
        return frozen;
    }

    /** Every stroke drawn and nothing of it left to follow */
    boolean done() {
        return frozen || (next >= events.size() && standIns.isEmpty());
    }

    /** All its stand-ins on the canvas (still or following) */
    List<AlcShape> shapes() {
        List<AlcShape> out = new ArrayList<AlcShape>(standIns.values());
        out.addAll(stills);
        return out;
    }

    /** One frame: feed what's due, then bring the stand-ins up to date */
    void tick() {
        if (frozen) {
            return;
        }
        int due = AlcClips.dueCount(times, AlcTime.ms() - start, speed);
        while (next < due) {
            feed(events.get(next++));
        }
        follow();
    }

    private void feed(Ev e) {
        String brush = AlcRenames.current(e.stroke.brush);
        AlcPreviewSandbox box = box(brush, e.stroke);
        if (box == null) {
            if (e.pen.kind == 'P' && !stillsPlayed.containsKey(brush)) {
                stillsPlayed.put(brush, Boolean.TRUE);
                playStills(brush, e.stroke.brush);
            }
            return;
        }
        int id;
        if (e.pen.kind == 'P') {
            // each stroke draws with its own settings and colours
            AlcPreviewSandbox.applySnapshot(box.module, e.stroke.fields);
            box.style(e.stroke.color, e.stroke.alpha, e.stroke.style, e.stroke.lineWidth, e.stroke.blend);
            id = MouseEvent.MOUSE_PRESSED;
        } else if (e.pen.kind == 'D') {
            id = MouseEvent.MOUSE_DRAGGED;
        } else {
            id = MouseEvent.MOUSE_RELEASED;
        }
        try {
            box.pen(id, cx + e.pen.x, cy + e.pen.y, e.pen.p);
        } catch (Throwable t) {
            // a copy must never disturb the show: this brush plays still from now on
            box.dispose();
            boxes.put(brush, null);
        }
    }

    /** The copy of this brush, made the first time it's needed; null if it can't run as one */
    private AlcPreviewSandbox box(String brush, AlcClip.Stroke first) {
        if (boxes.containsKey(brush)) {
            return boxes.get(brush);
        }
        AlcPreviewSandbox box = null;
        AlcModule real = find(brush);
        if (real != null && AlcPreviewSandbox.canPreview(real)) {
            try {
                box = AlcPreviewSandbox.createFrom(real, first.fields, w, h);
            } catch (Exception ex) {
                System.err.println("Kinseam Clips: " + brush + " plays still - " + ex.getMessage());
                box = null;
            }
        }
        boxes.put(brush, box);
        return box;
    }

    private static AlcModule find(String brush) {
        AlcPlugins p = Alchemy.plugins;
        if (p == null || p.creates == null) {
            return null;
        }
        for (AlcModule m : p.creates) {
            if (m.getName().equals(brush)) {
                return m;
            }
        }
        return null;
    }

    /** A brush that can't run as a copy: its recorded shapes, still */
    private void playStills(String brush, String recorded) {
        AlcCanvas c = Alchemy.canvas;
        for (AlcClip.Still s : clip.stills) {
            if (!AlcRenames.current(s.brush).equals(brush) && !s.brush.equals(recorded)) {
                continue;
            }
            GeneralPath p = new GeneralPath(s.path);
            AffineTransform t = new AffineTransform(at);
            t.translate(cx, cy);   // stills are kept from the clip's centre
            p.transform(t);
            AlcShape sh = new AlcShape(p, new Color(s.color, true), s.alpha, s.style, s.lineWidth * scale);
            sh.setBlend(s.blend);
            sh.brush = brush;
            stills.add(sh);
            c.shapes.add(sh);
        }
        c.requestRedraw();
    }

    /** Stand-ins follow the copies' strokes; strokes gone from either side go from both */
    private void follow() {
        AlcCanvas c = Alchemy.canvas;
        IdentityHashMap<AlcShape, Boolean> onReal = AlcStrokeRecorder.onCanvas();
        IdentityHashMap<AlcShape, Boolean> seen = new IdentityHashMap<AlcShape, Boolean>();
        boolean changed = false;
        for (AlcPreviewSandbox box : boxes.values()) {
            if (box == null || box.isDisposed()) {
                continue;
            }
            List<AlcShape> gone = null;
            for (List<AlcShape> list : lists(box.canvas)) {
                for (int i = 0; i < list.size(); i++) {
                    AlcShape src = list.get(i);
                    AlcShape s = standIns.get(src);
                    if (s == null) {
                        s = AlcClipStandIn.make(src, at, scale);
                        standIns.put(src, s);
                        c.shapes.add(s);
                        changed = true;
                    } else if (!onReal.containsKey(s)) {
                        // Clear or Undo took it off the canvas: the copy lets it go too
                        if (gone == null) {
                            gone = new ArrayList<AlcShape>();
                        }
                        gone.add(src);
                        continue;
                    } else if (AlcClipStandIn.follow(src, s, at, scale)) {
                        changed = true;
                    }
                    seen.put(src, Boolean.TRUE);
                }
            }
            if (gone != null) {
                IdentityHashMap<AlcShape, Boolean> g = new IdentityHashMap<AlcShape, Boolean>();
                for (AlcShape src : gone) {
                    g.put(src, Boolean.TRUE);
                    standIns.remove(src);
                }
                for (List<AlcShape> list : lists(box.canvas)) {
                    for (int i = list.size() - 1; i >= 0; i--) {
                        if (g.containsKey(list.get(i))) {
                            list.remove(i);
                        }
                    }
                }
            }
        }
        // the copies dropped these (a trail fading out): so does the canvas
        if (standIns.size() > seen.size()) {
            IdentityHashMap<AlcShape, Boolean> drop = new IdentityHashMap<AlcShape, Boolean>();
            java.util.Iterator<Map.Entry<AlcShape, AlcShape>> it = standIns.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<AlcShape, AlcShape> en = it.next();
                if (!seen.containsKey(en.getKey())) {
                    drop.put(en.getValue(), Boolean.TRUE);
                    it.remove();
                }
            }
            for (int i = c.shapes.size() - 1; i >= 0; i--) {
                if (drop.containsKey(c.shapes.get(i))) {
                    c.shapes.remove(i);
                }
            }
            changed = true;
        }
        if (changed) {
            c.requestRedraw();
        }
        if (next >= events.size() && standIns.isEmpty()) {
            freeze();
        }
    }

    @SuppressWarnings("unchecked")
    private static List<AlcShape>[] lists(AlcCanvas c) {
        return new List[]{c.shapes, c.createShapes, c.affectShapes};
    }

    /** Stop animating: the copies go, the stand-ins stay on the canvas as they are */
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
