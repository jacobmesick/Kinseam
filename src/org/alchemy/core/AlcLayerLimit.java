/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.prefs.Preferences;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * Stroke limit for Kinseam: keeps only the newest N strokes on the canvas
 * and deletes the oldest (lowest) ones as new strokes are drawn - an endless
 * canvas for live shows that never bogs the computer down.
 *
 * A "stroke" is everything one pen-down to pen-up added, whichever brush drew
 * it (a Kintsugi crack with all its branches, a smoke vent with its puffs...).
 * Live brushes notice when their stroke is removed and stop animating it.
 */
public final class AlcLayerLimit {

    private static final AlcLayerLimit INSTANCE = new AlcLayerLimit();

    public static AlcLayerLimit get() {
        return INSTANCE;
    }

    public static final int MIN = 35, MAX = 1000;
    /** the slider and the box's arrows stop at every so many; any number can be typed */
    public static final int STEP = 50;

    static int step(int v) {
        return Math.max(STEP, Math.min(MAX, Math.round(v / (float) STEP) * STEP));
    }

    private final Preferences prefs = Preferences.userRoot().node("org/alchemy/layers");
    private int limit;
    private boolean enabled;
    private final List<List<AlcShape>> strokes = new ArrayList<List<AlcShape>>();   // oldest first
    private IdentityHashMap<AlcShape, Boolean> before;
    private Runnable onChange;

    private AlcLayerLimit() {
        limit = Math.max(MIN, Math.min(MAX, prefs.getInt("limit", 150)));
        enabled = prefs.getBoolean("enabled", false);
    }

    public int getLimit() {
        return limit;
    }

    public void setLimit(int v) {
        limit = Math.max(MIN, Math.min(MAX, v));
        prefs.putInt("limit", limit);
        enforce();
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean on) {
        enabled = on;
        prefs.putBoolean("enabled", on);
        enforce();
    }

    /** Number of strokes currently on the canvas (that were drawn since start or the last clear). */
    public int getStrokeCount() {
        prune();
        return strokes.size();
    }

    void setOnChange(Runnable r) {
        onChange = r;
    }

    // ------------------------------------------------- canvas hooks

    /** Pen down: remember what is already there (called before the brushes see the event). */
    void strokeStarted() {
        before = AlcStrokeRecorder.onCanvas();
        for (Object[] p : justDrawn) {
            if (p[0] == null) {
                p[0] = before;
            }
        }
    }

    /** strokes still waiting to be counted: {what was on the canvas when the next stroke began, or null} */
    private final List<Object[]> justDrawn = new ArrayList<Object[]>();

    /** Pen up: brushes (and affects) may still add shapes for a moment, so look a little later. */
    void strokeFinished() {
        final IdentityHashMap<AlcShape, Boolean> snap = before;
        before = null;
        if (snap == null) {
            return;
        }
        final Object[] next = {null};
        justDrawn.add(next);
        Timer t = new Timer(160, new java.awt.event.ActionListener() {

            public void actionPerformed(java.awt.event.ActionEvent e) {
                justDrawn.remove(next);
                List<AlcShape> added = new ArrayList<AlcShape>();
                IdentityHashMap<AlcShape, Boolean> taken = new IdentityHashMap<AlcShape, Boolean>();
                for (List<AlcShape> s : strokes) {
                    for (AlcShape sh : s) {
                        taken.put(sh, Boolean.TRUE);
                    }
                }
                for (AlcShape s : AlcStrokeRecorder.onCanvas().keySet()) {
                    // (what came after the next pen down is the next stroke's: quick strokes count one by one)
                    if (!snap.containsKey(s) && !taken.containsKey(s) && !late.containsKey(s) && (next[0] == null || ((java.util.Map<?, ?>) next[0]).containsKey(s))) {
                        added.add(s);
                    }
                }
                collectLate(added);
                if (!added.isEmpty()) {
                    strokes.add(added);
                }
                enforce();
            }
        });
        t.setRepeats(false);
        t.start();
    }

    /** Kinseam: the strokes now on the canvas, oldest first (for saving the canvas) */
    List<List<AlcShape>> snapshot() {
        prune();
        List<List<AlcShape>> copy = new ArrayList<List<AlcShape>>();
        for (List<AlcShape> st : strokes) {
            copy.add(new ArrayList<AlcShape>(st));
        }
        return copy;
    }

    /** Kinseam: strokes put back from a saved canvas count as strokes like any others */
    void restored(List<List<AlcShape>> added) {
        strokes.addAll(added);
        enforce();
        changed();
    }

    /** Kinseam: strokes an Undo or a Redo put back count again (they were left out, so the limit let too many stay) */
    void undone(List<List<AlcShape>> back) {
        IdentityHashMap<AlcShape, Boolean> have = new IdentityHashMap<AlcShape, Boolean>();
        for (List<AlcShape> st : strokes) {
            for (AlcShape s : st) {
                have.put(s, Boolean.TRUE);
            }
        }
        List<List<AlcShape>> add = new ArrayList<List<AlcShape>>();
        for (List<AlcShape> st : back) {
            if (!st.isEmpty() && !have.containsKey(st.get(0))) {
                add.add(new ArrayList<AlcShape>(st));
            }
        }
        if (!add.isEmpty()) {
            restored(add);
        }
    }

    /** shapes that joined a stroke before it was counted: the shape, and the one it was put beside */
    private final IdentityHashMap<AlcShape, AlcShape> late = new IdentityHashMap<AlcShape, AlcShape>();

    /** A shape a brush adds to a stroke later on (a layer that had nothing to show yet) belongs to that stroke and goes with it */
    void joined(AlcShape near, AlcShape s) {
        for (int i = strokes.size() - 1; i >= 0; i--) {
            for (AlcShape o : strokes.get(i)) {
                if (o == near) {
                    strokes.get(i).add(s);
                    return;
                }
            }
        }
        // its stroke isn't counted yet: without this, a quick next stroke would get the shape
        late.put(s, near);
    }

    /** the shapes that joined these while they weren't counted yet, and those that joined them in turn */
    private void collectLate(List<AlcShape> added) {
        if (late.isEmpty()) {
            return;
        }
        for (int i = 0; i < added.size(); i++) {
            for (java.util.Iterator<java.util.Map.Entry<AlcShape, AlcShape>> it = late.entrySet().iterator(); it.hasNext();) {
                java.util.Map.Entry<AlcShape, AlcShape> e = it.next();
                if (e.getValue() == added.get(i)) {
                    added.add(e.getKey());
                    it.remove();
                }
            }
        }
        late.keySet().retainAll(AlcStrokeRecorder.onCanvas().keySet());
    }

    void cleared() {
        late.clear();
        AlcStrokeRoom.get().cleared(strokes);
        strokes.clear();
        before = null;
        changed();
    }

    // ------------------------------------------------- trimming

    /** Forget strokes that undo (or a brush) already removed completely. */
    private void prune() {
        if (strokes.isEmpty()) {
            return;
        }
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        for (int i = strokes.size() - 1; i >= 0; i--) {
            boolean any = false;
            for (AlcShape s : strokes.get(i)) {
                if (on.containsKey(s)) {
                    any = true;
                    break;
                }
            }
            if (!any) {
                strokes.remove(i);
            }
        }
    }

    /** Delete the oldest strokes until no more than the limit remain. */
    public void enforce() {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(new Runnable() {

                public void run() {
                    enforce();
                }
            });
            return;
        }
        prune();
        if (!enabled || strokes.size() <= limit || Alchemy.canvas == null) {
            changed();
            return;
        }
        IdentityHashMap<AlcShape, Boolean> gone = new IdentityHashMap<AlcShape, Boolean>();
        int drop = strokes.size() - limit;
        if (AlcInk.wanted()) {
            // the new engine: they fade out softly, then go
            for (int i = 0; i < drop; i++) {
                AlcStrokeRoom.get().leave(strokes.get(i));
            }
            changed();
            return;
        }
        for (int i = 0; i < drop; i++) {
            for (AlcShape s : strokes.get(0)) {
                gone.put(s, Boolean.TRUE);
            }
            strokes.remove(0);
        }
        removeShapes(gone);
        changed();
    }

    /**
     * Kinseam: take shapes off the canvas for good (Stroke Budget, the stroke limit), keeping
     * Undo's bookkeeping right. Swing thread, pen up.
     */
    public static void removeShapes(java.util.Map<AlcShape, Boolean> gone) {
        AlcCanvas c = Alchemy.canvas;
        if (c == null || gone.isEmpty()) {
            return;
        }
        // indexes being removed from the committed list, for the undo bookkeeping
        List<Integer> removedIdx = new ArrayList<Integer>();
        for (int i = 0; i < c.shapes.size(); i++) {
            if (gone.containsKey(c.shapes.get(i))) {
                removedIdx.add(i);
            }
        }
        AlcLiving.get().trimmed(gone.keySet());
        takeOff(c, gone, removedIdx);
    }

    /** One layer of the puppet is cleared: its shapes go, and the drawing doesn't have them any more */
    static void clear(java.util.Map<AlcShape, Boolean> gone) {
        AlcCanvas c = Alchemy.canvas;
        List<Integer> removedIdx = new ArrayList<Integer>();
        for (int i = 0; i < c.shapes.size(); i++) {
            if (gone.containsKey(c.shapes.get(i))) {
                removedIdx.add(i);
            }
        }
        takeOff(c, gone, removedIdx);
    }

    private static void takeOff(AlcCanvas c, java.util.Map<AlcShape, Boolean> gone, List<Integer> removedIdx) {
        removeFrom(c.shapes, gone);
        removeFrom(c.createShapes, gone);
        removeFrom(c.affectShapes, gone);
        fixUndo(c, removedIdx);
        for (AlcShape s : gone.keySet()) {
            AlcTint.release(s);
        }
        c.redraw(true);
    }

    private static void removeFrom(List<AlcShape> list, java.util.Map<AlcShape, Boolean> gone) {
        for (int i = list.size() - 1; i >= 0; i--) {
            if (gone.containsKey(list.get(i))) {
                list.remove(i);
            }
        }
    }

    /** Undo keeps the start index and size of each stroke: shift them past the removed shapes. */
    private static void fixUndo(AlcCanvas c, List<Integer> removed) {
        if (removed.isEmpty() || c.shapeGroups == null) {
            return;
        }
        int n = Math.min(c.shapeGroups.size(), c.shapeGroupsSize.size());
        List<Integer> starts = new ArrayList<Integer>(), sizes = new ArrayList<Integer>();
        for (int g = 0; g < n; g++) {
            int start = c.shapeGroups.get(g), size = c.shapeGroupsSize.get(g);
            int below = 0, inside = 0;
            for (int idx : removed) {
                if (idx < start) {
                    below++;
                } else if (idx < start + size) {
                    inside++;
                }
            }
            int newSize = size - inside;
            if (newSize > 0) {
                starts.add(Math.max(0, start - below));
                sizes.add(newSize);
            }
        }
        // a stroke still being drawn has a start but no size yet: keep it, shifted
        for (int g = n; g < c.shapeGroups.size(); g++) {
            int start = c.shapeGroups.get(g), below = 0;
            for (int idx : removed) {
                if (idx < start) {
                    below++;
                }
            }
            starts.add(Math.max(0, start - below));
        }
        c.shapeGroups.clear();
        c.shapeGroups.addAll(starts);
        c.shapeGroupsSize.clear();
        c.shapeGroupsSize.addAll(sizes);
    }

    private void changed() {
        if (onChange != null) {
            onChange.run();
        }
    }
}
