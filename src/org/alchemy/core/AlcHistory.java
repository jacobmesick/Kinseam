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
import java.util.ArrayList;

/**
 * Kinseam: one undo list for everything - strokes, the swatch strip, the drawing colour and the
 * second colour, transparency, the background colour, Clear and Flip. Ctrl+Z steps back through
 * them in the order they happened.
 */
final class AlcHistory {

    private static final int MAX = 300, MAX_CLEARS = 5;
    private static final long MERGE_MS = 1200;   // a colour drag becomes one undo step
    private static final Object COLOUR = new Object(), BACKGROUND = new Object();

    private static final class Entry {

        final String name;
        final Runnable undo;   // null: a stroke (the canvas's own shape groups)
        Runnable redo;
        final Object key;
        long time = AlcTime.ms();
        // a stroke that was undone: its shapes and where they were, for redo
        int start;
        ArrayList<AlcShape> removed;

        Entry(String name, Runnable undo, Runnable redo, Object key) {
            this.name = name;
            this.undo = undo;
            this.redo = redo;
            this.key = key;
        }
    }
    private static final ArrayList<Entry> list = new ArrayList<Entry>();
    private static final ArrayList<Entry> redoList = new ArrayList<Entry>();
    private static boolean applying, ready, quiet;
    private static final java.util.List<Runnable> listeners = new java.util.concurrent.CopyOnWriteArrayList<Runnable>();

    /** told after every change to the history (the History window follows it) */
    static void addListener(Runnable r) {
        listeners.add(r);
    }

    private static void changed() {
        for (Runnable r : listeners) {
            r.run();
        }
    }

    /** one line of the History window: a step's name and when it happened */
    static final class Step {

        final String name;
        final long time;
        final boolean undone;

        Step(String name, long time, boolean undone) {
            this.name = name;
            this.time = time;
            this.undone = undone;
        }
    }

    /** every step, oldest first: what can be undone, then what was undone and can come back */
    static java.util.List<Step> steps() {
        java.util.List<Step> out = new ArrayList<Step>();
        for (Entry e : list) {
            out.add(new Step(e.name, e.time, false));
        }
        for (int i = redoList.size() - 1; i >= 0; i--) {
            out.add(new Step(redoList.get(i).name, redoList.get(i).time, true));
        }
        return out;
    }

    /** how many steps are done now (the rest of steps() were undone) */
    static int done() {
        return list.size();
    }

    /**
     * jump straight to the moment after the first n steps: undo or redo as many as it takes, in one
     * go and without a note for each (the History window's click)
     */
    static void jumpTo(int n) {
        quiet = true;
        try {
            int guard = MAX * 2 + 10;
            while (list.size() > n && guard-- > 0) {
                undo();
            }
            while (list.size() < n && !redoList.isEmpty() && guard-- > 0) {
                redo();
            }
        } finally {
            quiet = false;
        }
        if (Alchemy.window != null) {
            AlcNote.say(n == 0 ? "Back to the start of the history" : "Back to step " + n + " of " + steps().size());
        }
        changed();
    }

    /** Kinseam has finished opening: from now on changes are undo steps */
    static void ready() {
        lastSwatch = null;
        swatchChanged();
        ready = true;
    }

    private AlcHistory() {
    }

    /** A stroke finished (its shapes are a group the canvas can remove) */
    static void stroke() {
        if (!ready) {
            return;
        }
        add(new Entry("Stroke", null, null, null));
    }

    /** Something that is not a stroke changed; undo puts it back */
    static void record(String name, Object mergeKey, Runnable undo, Runnable redo) {
        if (!ready || applying || Alchemy.canvas == null || AlcSongs.get().isPlaying()) {
            return;
        }
        if (mergeKey != null && !list.isEmpty()) {
            Entry last = list.get(list.size() - 1);
            if (last.key == mergeKey && AlcTime.ms() - last.time < MERGE_MS) {
                last.time = AlcTime.ms();   // keep the oldest "before"
                last.redo = redo;                          // and the newest "after"
                redoList.clear();
                return;
            }
        }
        add(new Entry(name, undo, redo, mergeKey));
    }

    private static void add(Entry e) {
        list.add(e);
        redoList.clear();   // a new change: the steps that were undone can't come back
        while (list.size() > MAX) {
            list.remove(0);
        }
        if ("Clear".equals(e.name)) {
            int clears = 0;
            for (int i = list.size() - 1; i >= 0; i--) {
                if ("Clear".equals(list.get(i).name) && ++clears > MAX_CLEARS) {
                    list.remove(i);   // old canvases are let go so memory doesn't grow
                }
            }
        }
        if (Alchemy.toolBar != null) {
            Alchemy.toolBar.enableUndo();
        }
        changed();
    }

    static boolean canUndo() {
        return !list.isEmpty();
    }

    static boolean canRedo() {
        return !redoList.isEmpty();
    }

    /** Ctrl+Z: step back once */
    static void undo() {
        AlcStrokeRoom.get().uncover();   // (what a stroke covered shows at once when it goes)
        AlcCanvas c = Alchemy.canvas;
        while (!list.isEmpty()) {
            Entry e = list.remove(list.size() - 1);
            if (e.undo == null) {
                if (!c.shapes.isEmpty() && !c.shapeGroups.isEmpty() && !c.shapeGroupsSize.isEmpty()) {
                    int start = c.shapeGroups.get(c.shapeGroups.size() - 1);
                    int size = c.shapeGroupsSize.get(c.shapeGroupsSize.size() - 1);
                    int end = Math.min(c.shapes.size(), start + size);
                    e.start = start;
                    e.removed = start >= 0 && start < end ? new ArrayList<AlcShape>(c.shapes.subList(start, end)) : new ArrayList<AlcShape>();
                    c.removeShapeGroup();
                    redoList.add(e);
                    break;
                }
                continue;   // that stroke is already gone (cleared, trimmed by its brush)
            }
            run(e.undo);
            redoList.add(e);
            if (!quiet) {
                AlcMidiMap.toast(Alchemy.window.getContentPane(), "Undo: " + e.name);
            }
            break;
        }
        buttons();
    }

    /** Ctrl+Shift+Z / Ctrl+Y: put back what was undone */
    static void redo() {
        if (redoList.isEmpty()) {
            return;
        }
        AlcStrokeRoom.get().uncover();
        AlcCanvas c = Alchemy.canvas;
        Entry e = redoList.remove(redoList.size() - 1);
        if (e.undo == null) {
            if (e.removed != null && !e.removed.isEmpty()) {
                int start = Math.max(0, Math.min(e.start, c.shapes.size()));
                int size = e.removed.size();
                for (int i = 0; i < c.shapeGroups.size(); i++) {
                    if (c.shapeGroups.get(i) >= start) {
                        c.shapeGroups.set(i, c.shapeGroups.get(i) + size);
                    }
                }
                c.shapes.addAll(start, e.removed);
                c.shapeGroups.add(start);
                c.shapeGroupsSize.add(size);
                AlcLayerLimit.get().undone(java.util.Collections.<java.util.List<AlcShape>>singletonList(e.removed));
                c.redraw(true);
            }
            e.removed = null;
        } else {
            run(e.redo);
            if (!quiet) {
                AlcMidiMap.toast(Alchemy.window.getContentPane(), "Redo: " + e.name);
            }
        }
        list.add(e);
        buttons();
    }

    private static void run(Runnable r) {
        if (r == null) {
            return;
        }
        applying = true;
        try {
            r.run();
        } catch (RuntimeException ex) {
            ex.printStackTrace();
        } finally {
            applying = false;
        }
    }

    private static void buttons() {
        if (Alchemy.toolBar != null) {
            if (list.isEmpty()) {
                Alchemy.toolBar.disableUndo();
            } else {
                Alchemy.toolBar.enableUndo();
            }
        }
        if (!quiet) {
            changed();
        }
    }

    /** Run something without it adding its own undo step (the caller records one) */
    static void quietly(Runnable r) {
        boolean was = applying;
        applying = true;
        try {
            r.run();
        } finally {
            applying = was;
        }
    }

    /** True while undo or redo is putting something back - controls don't record that */
    static boolean isApplying() {
        return applying;
    }

    // ------------------------------------------------------------ colours

    private static Color lastColour, lastSecond;
    private static int lastAlpha = -1;

    /** The drawing colour, its transparency or the second colour may have changed */
    static void colourChanged() {
        AlcCanvas c = Alchemy.canvas;
        Color now = c.getColor(), second = c.getSecondColor();
        int alpha = c.getAlpha();
        if (lastColour == null) {
            lastColour = now;
            lastSecond = second;
            lastAlpha = alpha;
            return;
        }
        if (now.equals(lastColour) && second.equals(lastSecond) && alpha == lastAlpha) {
            return;
        }
        final Color bc = lastColour, bs = lastSecond;
        final int ba = lastAlpha;
        lastColour = now;
        lastSecond = second;
        lastAlpha = alpha;
        record("Colour", COLOUR, colours(bc, bs, ba), colours(now, second, alpha));
    }

    private static Runnable colours(final Color col, final Color sec, final int a) {
        return new Runnable() {

            public void run() {
                lastColour = col;
                lastSecond = sec;
                lastAlpha = a;
                AlcCanvas c = Alchemy.canvas;
                c.setAlpha(a);
                c.setColor(col);
                c.setSecondColor(sec);
                Alchemy.toolBar.refreshColorButton();
                Alchemy.toolBar.refreshTransparencySlider();
            }
        };
    }

    // ------------------------------------------------------------ swatch strip

    private static ArrayList<Color> lastSwatch;
    private static int lastActive;

    /** The swatch strip was redrawn - if its colours changed, that's an undo step */
    static void swatchChanged() {
        AlcCanvas c = Alchemy.canvas;
        if (c == null) {
            return;
        }
        if (lastSwatch == null) {
            lastSwatch = new ArrayList<Color>(c.swatch);
            lastActive = c.activeSwatchIndex;
            return;
        }
        if (lastSwatch.equals(c.swatch)) {
            lastActive = c.activeSwatchIndex;
            return;
        }
        final ArrayList<Color> before = lastSwatch;
        final int beforeActive = lastActive;
        lastSwatch = new ArrayList<Color>(c.swatch);
        lastActive = c.activeSwatchIndex;
        record("Swatches", null, swatch(before, beforeActive), swatch(lastSwatch, lastActive));
    }

    private static Runnable swatch(final ArrayList<Color> cols, final int active) {
        final ArrayList<Color> copy = new ArrayList<Color>(cols);
        return new Runnable() {

            public void run() {
                AlcCanvas c = Alchemy.canvas;
                lastSwatch = new ArrayList<Color>(copy);
                lastActive = active;
                c.swatch.clear();
                c.swatch.addAll(copy);
                c.activeSwatchIndex = Math.min(active, copy.size() - 1);
                Alchemy.toolBar.refreshSwatch();
            }
        };
    }

    // ------------------------------------------------------------ background, clear, flip

    static void backgroundChanging(final Color before, final Color after) {
        record("Background colour", BACKGROUND, new Runnable() {

            public void run() {
                Alchemy.canvas.setBackgroundColor(before);
            }
        }, new Runnable() {

            public void run() {
                Alchemy.canvas.setBackgroundColor(after);
            }
        });
    }

    /** Called just before the canvas is cleared: undo brings the drawing back */
    static void clearing(AlcCanvas c) {
        if (c.shapes.isEmpty()) {
            return;
        }
        final ArrayList<AlcShape> shapes = new ArrayList<AlcShape>(c.shapes);
        final ArrayList<Integer> groups = new ArrayList<Integer>(c.shapeGroups);
        final ArrayList<Integer> sizes = new ArrayList<Integer>(c.shapeGroupsSize);
        final java.util.List<java.util.List<AlcShape>> strokes = AlcLayerLimit.get().snapshot();
        record("Clear", null, new Runnable() {

            public void run() {
                AlcCanvas c = Alchemy.canvas;
                // anything drawn since the clear was undone first; brush-made leftovers stay on top
                c.shapes.addAll(0, shapes);
                c.shapeGroups.clear();
                c.shapeGroups.addAll(groups);
                c.shapeGroupsSize.clear();
                c.shapeGroupsSize.addAll(sizes);
                AlcLayerLimit.get().undone(strokes);
                c.redraw(true);
            }
        }, new Runnable() {

            public void run() {
                Alchemy.canvas.clear();
            }
        });
    }

    static void flipped(final boolean horizontal) {
        Runnable flip = new Runnable() {

            public void run() {
                if (horizontal) {
                    Alchemy.canvas.flipHorizontal();
                } else {
                    Alchemy.canvas.flipVertical();
                }
            }
        };
        record(horizontal ? "Flip horizontal" : "Flip vertical", null, flip, flip);
    }

    // ------------------------------------------------------------ brush, affects, stroke options

    private static final Object LINE = new Object();

    static void brushChanged(final int before, final int after) {
        if (before == after || Alchemy.plugins == null) {
            return;
        }
        record("Brush: " + Alchemy.plugins.creates[after].getName(), null, new Runnable() {

            public void run() {
                Alchemy.toolBar.selectCreate(before);
            }
        }, new Runnable() {

            public void run() {
                Alchemy.toolBar.selectCreate(after);
            }
        });
    }

    static void affectChanged(final int index, final boolean on) {
        record((on ? "Affect on: " : "Affect off: ") + Alchemy.plugins.affects[index].getName(), null, new Runnable() {

            public void run() {
                Alchemy.toolBar.setAffect(index, !on);
            }
        }, new Runnable() {

            public void run() {
                Alchemy.toolBar.setAffect(index, on);
            }
        });
    }

    static void styleToggled() {
        Runnable flip = new Runnable() {

            public void run() {
                Alchemy.canvas.toggleStyle();
                Alchemy.toolBar.refreshStroke();
            }
        };
        record("Style", null, flip, flip);
    }

    static void overChanged(final boolean before, final boolean after) {
        record(after ? "Draw Under" : "Draw Over", null, new Runnable() {

            public void run() {
                Alchemy.canvas.setDrawUnder(before);
                Alchemy.toolBar.refreshStroke();
            }
        }, new Runnable() {

            public void run() {
                Alchemy.canvas.setDrawUnder(after);
                Alchemy.toolBar.refreshStroke();
            }
        });
    }

    private static float lineBefore = -1;

    static void lineWidthChanged(final float before, final float after) {
        if (!list.isEmpty() && list.get(list.size() - 1).key == LINE
                && AlcTime.ms() - list.get(list.size() - 1).time < MERGE_MS) {
            // still the same adjustment: keep the first "before"
        } else {
            lineBefore = before;
        }
        final float b = lineBefore;
        record("Line Weight", LINE, new Runnable() {

            public void run() {
                Alchemy.canvas.setLineWidth(b);
                Alchemy.toolBar.refreshStroke();
            }
        }, new Runnable() {

            public void run() {
                Alchemy.canvas.setLineWidth(after);
                Alchemy.toolBar.refreshStroke();
            }
        });
    }

    // ------------------------------------------------------------ brush and effect settings

    /** A slider or list in a brush's or the Effects panel's settings was changed by hand */
    static void setting(String name, Runnable undo, Runnable redo) {
        record(name, null, undo, redo);
    }
}
