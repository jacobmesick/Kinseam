/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Brush Lab Keep (Life section)
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Keep, from the Brush Lab's Life section: a brush keeps its last N strokes on the canvas, and
 * drawing one more dissolves its oldest (it fades over Dissolve, then leaves the canvas). Only
 * strokes of the same brush count, and only those drawn while Keep was on: strokes of other
 * brushes, and what was drawn before, are never touched. The newest stroke's Keep, Dissolve and
 * Start are the brush's, so a change in the Lab reaches the strokes already kept.
 * Like the Stroke Budget affect, which this is the per-brush form of. Swing thread only.
 */
public final class AlcStrokeKeep {

    /** Start: at once, on the next beat, on the next bar */
    public static final int NOW = 0, BEAT = 1, BAR = 2;

    private static final class Entry {

        final String brush;
        final int keep, dissolve, start;
        /** the stroke's own shapes, read as they are now (a Live wire may add one later) */
        final AlcShape[] own;
        /** shapes made from it by others (Mirror and the like) */
        final List<AlcShape> extra = new ArrayList<AlcShape>();
        long fading = -1;

        Entry(String brush, int keep, int dissolve, int start, AlcShape[] own) {
            this.brush = brush;
            this.keep = keep;
            this.dissolve = Math.max(100, dissolve);
            this.start = start;
            this.own = own;
        }

        boolean onCanvas(Map<AlcShape, Boolean> on) {
            for (AlcShape s : own) {
                if (s != null && on.containsKey(s)) {
                    return true;
                }
            }
            for (AlcShape s : extra) {
                if (on.containsKey(s)) {
                    return true;
                }
            }
            return false;
        }

        void fade(float f) {
            for (AlcShape s : own) {
                if (s != null) {
                    AlcTint.fade(s, f);
                }
            }
            for (AlcShape s : extra) {
                AlcTint.fade(s, f);
            }
        }

        void into(Map<AlcShape, Boolean> gone) {
            for (AlcShape s : own) {
                if (s != null) {
                    gone.put(s, Boolean.TRUE);
                }
            }
            for (AlcShape s : extra) {
                gone.put(s, Boolean.TRUE);
            }
        }
    }

    /** oldest first */
    private final List<Entry> entries = new ArrayList<Entry>();
    private boolean changed;

    /** A stroke of a brush with Keep on was drawn. keep: 3..24 (others are read through AlcRecipe.keepCount; 0 is ignored) */
    public void add(String brush, int keep, int dissolveMs, int start, AlcShape[] own, Collection<AlcShape> extra) {
        int k = AlcRecipe.keepCount(keep);
        if (k == 0 || own == null) {
            return;
        }
        Entry e = new Entry(brush, k, dissolveMs, Math.max(NOW, Math.min(BAR, start)), own);
        if (extra != null) {
            e.extra.addAll(extra);
        }
        entries.add(e);
    }

    /** Shapes made from a kept stroke a moment after it (an affect's copies): they dissolve with it */
    public void addExtra(AlcShape[] own, Collection<AlcShape> extra) {
        for (int i = entries.size() - 1; i >= 0; i--) {
            Entry e = entries.get(i);
            if (e.own == own) {
                for (AlcShape s : extra) {
                    if (!e.extra.contains(s) && !contains(own, s)) {
                        e.extra.add(s);
                    }
                }
                return;
            }
        }
    }

    private static boolean contains(AlcShape[] a, AlcShape s) {
        for (AlcShape x : a) {
            if (x == s) {
                return true;
            }
        }
        return false;
    }

    /**
     * One frame. beat / bar: the music clock ticked since the last frame. While the pen is down a
     * dissolved stroke waits, so Undo stays in step. Returns the shapes to take off the canvas.
     */
    public Map<AlcShape, Boolean> step(long now, boolean beat, boolean bar, boolean penDown, Map<AlcShape, Boolean> on) {
        changed = false;
        Map<AlcShape, Boolean> gone = new IdentityHashMap<AlcShape, Boolean>();
        if (entries.isEmpty()) {
            return gone;
        }
        // undone or cleared elsewhere: forget it
        for (int i = entries.size() - 1; i >= 0; i--) {
            if (!entries.get(i).onCanvas(on)) {
                entries.remove(i);
            }
        }
        // per brush: its newest stroke's settings, and how many aren't dissolving yet
        Map<String, Entry> newest = new HashMap<String, Entry>();
        Map<String, Integer> alive = new HashMap<String, Integer>();
        for (Entry e : entries) {
            newest.put(e.brush, e);
            if (e.fading < 0) {
                Integer n = alive.get(e.brush);
                alive.put(e.brush, n == null ? 1 : n + 1);
            }
        }
        for (Entry e : entries) {
            Entry top = newest.get(e.brush);
            int n = alive.get(e.brush) == null ? 0 : alive.get(e.brush);
            if (e.fading >= 0 || n <= top.keep) {
                continue;
            }
            boolean go = top.start == NOW || top.start == BEAT && (beat || bar) || top.start == BAR && bar;
            if (go) {
                e.fading = now;
                alive.put(e.brush, n - 1);
            }
        }
        for (int i = entries.size() - 1; i >= 0; i--) {
            Entry e = entries.get(i);
            if (e.fading < 0) {
                continue;
            }
            int dissolve = newest.get(e.brush).dissolve;
            float t = (now - e.fading) / (float) dissolve;
            if (t >= 1f) {
                if (penDown) {
                    e.fade(0f);
                    changed = true;
                    continue;
                }
                e.into(gone);
                entries.remove(i);
                continue;
            }
            // ease out: it lingers, then goes
            float c = Math.max(0f, t);
            e.fade(1f - c * c * (3 - 2 * c));
            changed = true;
        }
        return gone;
    }

    /** the last step faded something (the canvas wants a redraw) */
    public boolean changed() {
        return changed;
    }

    /** strokes kept, dissolving ones included */
    public int size() {
        return entries.size();
    }

    /** strokes dissolving now */
    public int fading() {
        int n = 0;
        for (Entry e : entries) {
            if (e.fading >= 0) {
                n++;
            }
        }
        return n;
    }

    /** the most strokes any brush keeps now (for the cost reading) */
    public int mostKept() {
        Map<String, Integer> k = new HashMap<String, Integer>();
        for (Entry e : entries) {
            k.put(e.brush, e.keep);
        }
        int m = 0;
        for (int v : k.values()) {
            m = Math.max(m, v);
        }
        return m;
    }

    public void clear() {
        entries.clear();
    }
}
