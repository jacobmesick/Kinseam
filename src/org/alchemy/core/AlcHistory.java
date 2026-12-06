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
        final Object key;
        long time = System.currentTimeMillis();

        Entry(String name, Runnable undo, Object key) {
            this.name = name;
            this.undo = undo;
            this.key = key;
        }
    }
    private static final ArrayList<Entry> list = new ArrayList<Entry>();
    private static boolean applying, ready;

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
        add(new Entry("Stroke", null, null));
    }

    /** Something that is not a stroke changed; undo puts it back */
    static void record(String name, Object mergeKey, Runnable undo) {
        if (!ready || applying || Alchemy.canvas == null || AlcSongs.get().isPlaying()) {
            return;
        }
        if (mergeKey != null && !list.isEmpty()) {
            Entry last = list.get(list.size() - 1);
            if (last.key == mergeKey && System.currentTimeMillis() - last.time < MERGE_MS) {
                last.time = System.currentTimeMillis();   // keep the oldest "before"
                return;
            }
        }
        add(new Entry(name, undo, mergeKey));
    }

    private static void add(Entry e) {
        list.add(e);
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
    }

    static boolean canUndo() {
        return !list.isEmpty();
    }

    /** Ctrl+Z: step back once */
    static void undo() {
        AlcCanvas c = Alchemy.canvas;
        while (!list.isEmpty()) {
            Entry e = list.remove(list.size() - 1);
            if (e.undo == null) {
                if (!c.shapes.isEmpty() && !c.shapeGroups.isEmpty() && !c.shapeGroupsSize.isEmpty()) {
                    c.removeShapeGroup();
                    break;
                }
                continue;   // that stroke is already gone (cleared, trimmed by its brush)
            }
            applying = true;
            try {
                e.undo.run();
            } catch (RuntimeException ex) {
                ex.printStackTrace();
            } finally {
                applying = false;
            }
            AlcMidiMap.toast(Alchemy.window.getContentPane(), "Undo: " + e.name);
            break;
        }
        if (list.isEmpty() && Alchemy.toolBar != null) {
            Alchemy.toolBar.disableUndo();
        }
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
        record("Colour", COLOUR, new Runnable() {

            public void run() {
                lastColour = bc;
                lastSecond = bs;
                lastAlpha = ba;
                AlcCanvas c = Alchemy.canvas;
                c.setAlpha(ba);
                c.setColor(bc);
                c.setSecondColor(bs);
                Alchemy.toolBar.refreshColorButton();
                Alchemy.toolBar.refreshTransparencySlider();
            }
        });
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
        record("Swatches", null, new Runnable() {

            public void run() {
                AlcCanvas c = Alchemy.canvas;
                lastSwatch = new ArrayList<Color>(before);
                lastActive = beforeActive;
                c.swatch.clear();
                c.swatch.addAll(before);
                c.activeSwatchIndex = Math.min(beforeActive, before.size() - 1);
                Alchemy.toolBar.refreshSwatch();
            }
        });
    }

    // ------------------------------------------------------------ background, clear, flip

    static void backgroundChanging(final Color before) {
        record("Background colour", BACKGROUND, new Runnable() {

            public void run() {
                Alchemy.canvas.setBackgroundColor(before);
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
        record("Clear", null, new Runnable() {

            public void run() {
                AlcCanvas c = Alchemy.canvas;
                // anything drawn since the clear was undone first; brush-made leftovers stay on top
                c.shapes.addAll(0, shapes);
                c.shapeGroups.clear();
                c.shapeGroups.addAll(groups);
                c.shapeGroupsSize.clear();
                c.shapeGroupsSize.addAll(sizes);
                c.redraw(true);
            }
        });
    }

    static void flipped(final boolean horizontal) {
        record(horizontal ? "Flip horizontal" : "Flip vertical", null, new Runnable() {

            public void run() {
                if (horizontal) {
                    Alchemy.canvas.flipHorizontal();
                } else {
                    Alchemy.canvas.flipVertical();
                }
            }
        });
    }
}
