/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.swing.SwingUtilities;

/**
 * Kinseam: the Show List - the brushes, variations and presets of a show, in the order they come. They have a tab
 * of their own in the brush list, and a key, a MIDI pad or a foot pedal steps through them. Each one gets a test
 * stroke in a private copy ahead of the show, so one that is missing or broken is found in time.
 * <p>
 * An entry is the key a MIDI pad for it would have: "brush:Ribbon", "variation:Tide/Up tempo", "preset:Vine/Soft".
 * Swing thread, except the ...Soon methods.
 */
final class AlcShowList {

    static final String NEXT_KEY = "shownext", BACK_KEY = "showback";

    enum State {
        /** its test stroke is still to come */
        WAITING,
        READY,
        /** renamed or deleted since it was put on the list */
        MISSING,
        /** its test stroke failed */
        BROKEN
    }

    private static AlcShowList instance;

    static AlcShowList get() {
        if (instance == null) {
            instance = new AlcShowList(new File("show-list.txt"));
        }
        return instance;
    }

    private final File file;
    private final List<String> keys = new ArrayList<String>();
    private final List<State> states = new ArrayList<State>();
    /** the place in the list, -1 before the first step */
    private int at = -1;
    private final List<Runnable> listeners = new CopyOnWriteArrayList<Runnable>();

    AlcShowList(File file) {
        this.file = file;
        for (String k : read(file)) {
            keys.add(k);
            states.add(State.WAITING);
        }
    }

    // ---------------------------------------------------------------- the list

    int size() {
        return keys.size();
    }

    List<String> keys() {
        return new ArrayList<String>(keys);
    }

    State state(int i) {
        return states.get(i);
    }

    void set(int i, State s) {
        states.set(i, s);
    }

    int now() {
        return at;
    }

    void at(int i) {
        at = i >= 0 && i < keys.size() ? i : -1;
    }

    static boolean isKey(String k) {
        if (k == null) {
            return false;
        }
        int two = k.indexOf(':'), slash = k.indexOf('/', two + 1);
        if (k.startsWith(AlcBrushList.BRUSH_PREFIX)) {
            return k.length() > two + 1;
        }
        return (k.startsWith(AlcBrushList.VARIATION_PREFIX) || k.startsWith(AlcPresets.MIDI_PREFIX))
                && slash > two + 1 && slash < k.length() - 1;
    }

    /** an entry's name for people */
    static String label(String key) {
        String s = key.substring(key.indexOf(':') + 1);
        return key.startsWith(AlcBrushList.BRUSH_PREFIX) ? s : s.replaceFirst("/", ": ");
    }

    boolean add(String key) {
        if (!isKey(key)) {
            return false;
        }
        keys.add(key);
        states.add(State.WAITING);
        changed();
        return true;
    }

    void remove(int i) {
        if (i < 0 || i >= keys.size()) {
            return;
        }
        keys.remove(i);
        states.remove(i);
        if (i <= at) {
            at--;   // (the one in use taken off: the next step takes the one that moved into its place)
        }
        changed();
    }

    void move(int from, int to) {
        if (from < 0 || to < 0 || from >= keys.size() || to >= keys.size() || from == to) {
            return;
        }
        keys.add(to, keys.remove(from));
        states.add(to, states.remove(from));
        if (at == from) {
            at = to;
        } else if (from < at && to >= at) {
            at--;
        } else if (from > at && to <= at && at >= 0) {
            at++;
        }
        changed();
    }

    /** another list in its place (a set was opened) */
    void replace(List<String> with) {
        keys.clear();
        states.clear();
        at = -1;
        for (String k : with) {
            if (isKey(k)) {
                keys.add(k);
                states.add(State.WAITING);
            }
        }
        changed();
    }

    void clear() {
        keys.clear();
        states.clear();
        at = -1;
        changed();
    }

    /** a variation or preset has a new name: it keeps its place */
    void renamed(String from, String to) {
        boolean any = false;
        for (int i = 0; i < keys.size(); i++) {
            if (keys.get(i).equals(from)) {
                keys.set(i, to);
                any = true;
            }
        }
        if (any) {
            changed();
        }
    }

    /** a brush has a new name: it keeps its places, and so do its variations */
    void renamedBrush(String from, String to) {
        String was = AlcBrushList.VARIATION_PREFIX + from + "/";
        for (String k : keys()) {
            if (k.startsWith(was)) {
                renamed(k, AlcBrushList.variationKey(to, k.substring(was.length())));
            }
        }
        renamed(AlcBrushList.brushKey(from), AlcBrushList.brushKey(to));
    }

    /**
     * Where the list stands with these in use (a brush, and the preset loaded in it): the place it was left at if
     * that is one of them, else the first of them on the list, else -1 (a brush picked off the list).
     */
    int place(String... inUse) {
        List<String> use = inUse == null ? new ArrayList<String>() : Arrays.asList(inUse);
        if (at >= 0 && use.contains(keys.get(at))) {
            return at;
        }
        for (String k : use) {
            if (k != null && keys.contains(k)) {
                return keys.indexOf(k);
            }
        }
        return -1;
    }

    /** The one a step on (1) or back (-1) takes, round and round; missing ones are passed over; -1 if there is none */
    int next(int step, String... inUse) {
        int n = keys.size(), from = place(inUse);
        if (from < 0) {
            from = at >= 0 ? at : step > 0 ? -1 : n;
        }
        for (int k = 1; k <= n; k++) {
            int i = ((from + step * k) % n + n) % n;
            if (states.get(i) != State.MISSING) {
                return i;
            }
        }
        return -1;
    }

    /** how the list stands, in a few words */
    String standing() {
        int waiting = 0, bad = 0;
        for (State s : states) {
            waiting += s == State.WAITING ? 1 : 0;
            bad += s == State.MISSING || s == State.BROKEN ? 1 : 0;
        }
        String look = bad > 0 ? bad + " to look at" : "";
        return waiting > 0 ? "getting ready" + (bad > 0 ? ", " + look : "") : bad > 0 ? look : keys.isEmpty() ? "" : "ready";
    }

    // ---------------------------------------------------------------- the file

    /** the list as text, one a line: its file, and in a set */
    static byte[] text(List<String> keys) {
        StringBuilder b = new StringBuilder("# Kinseam Show List: one brush, variation or preset a line, in order\n");
        for (String k : keys) {
            b.append(k).append('\n');
        }
        return b.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    static List<String> parse(byte[] text) {
        List<String> out = new ArrayList<String>();
        for (String l : new String(text, java.nio.charset.StandardCharsets.UTF_8).split("\n")) {
            if (isKey(l.trim())) {
                out.add(l.trim());
            }
        }
        return out;
    }

    static List<String> read(File f) {
        List<String> out = new ArrayList<String>();
        if (f.isFile()) {
            try {
                return parse(java.nio.file.Files.readAllBytes(f.toPath()));
            } catch (java.io.IOException ex) {
                System.err.println("Kinseam: the Show List could not be read - " + ex);
            }
        }
        return out;
    }

    /** beside it first, then over it: a crash half way leaves the old list */
    static void write(File f, List<String> keys) throws java.io.IOException {
        File part = new File(f.getPath() + ".part");
        java.nio.file.Files.write(part.toPath(), text(keys));
        java.nio.file.Files.move(part.toPath(), f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    void onChange(Runnable r) {
        listeners.add(r);
    }

    private void tell() {
        for (Runnable r : listeners) {
            r.run();
        }
    }

    private void changed() {
        try {
            write(file, keys);
        } catch (java.io.IOException ex) {
            AlcNote.warn("The Show List could not be saved: " + ex.getMessage());
        }
        tell();
        if (this == instance) {
            getReady();
        }
    }

    // ---------------------------------------------------------------- in the running Kinseam

    /** the brush in use, as the list would hold it: its variation, else the preset loaded in it, else itself */
    static String[] inUse() {
        AlcBrushEntries.Entry e = AlcBrushEntries.current();
        if (e == null) {
            return new String[0];
        }
        String name = AlcBrushList.currentName(e);
        if (AlcBrushEntries.LAB.equals(e.module.getName()) && AlcRecipes.variation().length() > 0) {
            return new String[]{AlcBrushList.variationKey(AlcRecipes.current(), AlcRecipes.variation())};
        }
        String preset = AlcPresets.lastLoaded(e.module);
        return preset == null ? new String[]{AlcBrushList.brushKey(name)}
                : new String[]{presetKey(e.module, preset), AlcBrushList.brushKey(name)};
    }

    static String presetKey(AlcModule m, String preset) {
        return AlcPresets.MIDI_PREFIX + AlcPresets.safe(m.getName()) + "/" + AlcPresets.safe(preset);
    }

    /** the brush an entry draws with, or null if it (or its variation or preset) is gone */
    static AlcBrushEntries.Entry target(String key) {
        String s = key.substring(key.indexOf(':') + 1);
        if (key.startsWith(AlcBrushList.BRUSH_PREFIX)) {
            return AlcBrushEntries.findOrBuiltIn(s);
        }
        int slash = s.indexOf('/');
        String brush = s.substring(0, slash), part = s.substring(slash + 1);
        if (key.startsWith(AlcBrushList.VARIATION_PREFIX)) {
            AlcBrushEntries.Entry e = AlcBrushEntries.findOrBuiltIn(brush);
            return e != null && e.isRecipe() && AlcRecipes.variationNames(e.recipe).contains(part) ? e : null;
        }
        if (Alchemy.plugins != null && Alchemy.plugins.creates != null) {
            for (AlcModule m : Alchemy.plugins.creates) {
                if (m != null && AlcPresets.safe(m.getName()).equals(brush)) {
                    return Arrays.asList(AlcPresets.names(m)).contains(part) ? new AlcBrushEntries.Entry(m, null) : null;
                }
            }
        }
        return null;
    }

    static void nextSoon() {
        stepSoon(1);
    }

    static void backSoon() {
        stepSoon(-1);
    }

    /** checks: where the pads have stepped to */
    static int steps;

    private static void stepSoon(final int by) {
        SwingUtilities.invokeLater(new Runnable() {

            public void run() {
                steps += by;
                get().step(by);
            }
        });
    }

    /** the next (1) or the one before (-1); its name flashes over the canvas */
    void step(int by) {
        if (keys.isEmpty()) {
            AlcFlash.show("The Show List is empty: right-click a brush to add it");
            return;
        }
        String[] use = inUse();
        for (int i = next(by, use); i >= 0; i = next(by, use)) {
            if (go(i)) {
                return;
            }   // (it was deleted since: marked missing, so the next one is another)
        }
        AlcFlash.show("Nothing on the Show List can be found");
    }

    /** draw with this one; false if it is gone */
    boolean go(int i) {
        if (i < 0 || i >= keys.size()) {
            return false;
        }
        String key = keys.get(i);
        AlcBrushEntries.Entry e = target(key);
        if (e == null) {
            set(i, State.MISSING);
            tell();
            return false;
        }
        at = i;
        String part = key.substring(key.indexOf('/') + 1);
        if (key.startsWith(AlcPresets.MIDI_PREFIX)) {
            AlcBrushEntries.select(e);
            AlcPresets.load(e.module, part);
        } else {
            AlcBrushList.Brush b = new AlcBrushList.Brush(e.name(), "Mine", e.isRecipe(), null);
            b.entry = e;
            if (key.startsWith(AlcBrushList.VARIATION_PREFIX)) {
                AlcBrushList.chooseVariation(b, part);
            } else {
                AlcBrushList.chooseBrush(b);
            }
        }
        AlcFlash.show((i + 1) + " / " + keys.size() + "   " + label(key));
        tell();
        return true;
    }

    // ---------------------------------------------------------------- ready ahead

    private javax.swing.Timer readier;
    /** at the start of the evening the news is worth a note; while the list is being made its tab says it */
    private boolean announce;

    /** Kinseam has started */
    static void start() {
        AlcShowList l = get();
        l.announce = l.size() > 0;
        AlcRecipes.addListener(new Runnable() {

            public void run() {
                SwingUtilities.invokeLater(new Runnable() {

                    public void run() {
                        get().lookAgain();
                    }
                });
            }
        });
        l.getReady();
    }

    /** a brush was saved, renamed or deleted: which ones are there now? */
    private void lookAgain() {
        boolean any = false;
        for (int i = 0; i < keys.size(); i++) {
            boolean there = target(keys.get(i)) != null;
            if (there == (states.get(i) == State.MISSING)) {
                states.set(i, there ? State.WAITING : State.MISSING);
                any = true;
            }
        }
        if (any) {
            tell();
            getReady();
        }
    }

    /** a test stroke for each one waiting, one at a time, while nobody is drawing or choosing */
    private void getReady() {
        if (!states.contains(State.WAITING) || readier != null && readier.isRunning() || java.awt.GraphicsEnvironment.isHeadless()) {
            return;
        }
        AlcIdle.watch();
        readier = new javax.swing.Timer(150, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                int i = states.indexOf(State.WAITING);
                if (i < 0) {
                    readier.stop();
                    settled();
                    return;
                }
                if (Alchemy.window == null || !Alchemy.window.isShowing() || AlcTime.isVirtual()
                        || !AlcIdle.quiet(System.currentTimeMillis())) {
                    return;
                }
                states.set(i, test(keys.get(i)));
                tell();
            }
        });
        readier.start();
    }

    /** try a broken one again (it was mended) */
    void again(int i) {
        states.set(i, State.WAITING);
        tell();
        getReady();
    }

    private void settled() {
        if (!announce) {
            return;
        }
        announce = false;
        StringBuilder bad = new StringBuilder();
        for (int i = 0; i < keys.size(); i++) {
            if (states.get(i) != State.READY) {
                bad.append(bad.length() > 0 ? ", " : "").append(label(keys.get(i))).append(states.get(i) == State.MISSING ? " is missing" : " can't draw");
            }
        }
        if (bad.length() > 0) {
            AlcNote.warn("Show List: " + bad);
            AlcShowLog.note("Show List: " + bad);
        } else {
            AlcNote.say("Show List ready: " + keys.size() + (keys.size() == 1 ? " brush" : " brushes"));
        }
    }

    /** a short stroke in a private copy, drawn into a small picture: its code and pictures are loaded, and it works */
    static State test(String key) {
        AlcBrushEntries.Entry e = target(key);
        if (e == null) {
            return State.MISSING;
        }
        if (!AlcPreviewSandbox.canPreview(e.module)) {
            return State.READY;   // (it owns hardware or the whole app: it can't have a copy)
        }
        AlcRecipe before = AlcRecipes.sandboxRecipe;
        AlcPreviewSandbox box = null;
        try {
            if (e.recipe != null) {
                String part = key.startsWith(AlcBrushList.VARIATION_PREFIX) ? key.substring(key.indexOf('/') + 1) : "";
                AlcRecipes.sandboxRecipe = AlcRecipes.get(e.recipe).resolve(part);
            }
            box = AlcPreviewSandbox.create(e.module, 640, 360);
            int steps = 30;
            for (int k = 0; k <= steps; k++) {
                box.pen(k == 0 ? MouseEvent.MOUSE_PRESSED : MouseEvent.MOUSE_DRAGGED, 120 + 400f * k / steps,
                        180 - 60 * (float) Math.sin(k * Math.PI * 2 / steps), 0.7f);
            }
            box.pen(MouseEvent.MOUSE_RELEASED, 520, 180, 0.7f);
            List<AlcShape> shapes = new ArrayList<AlcShape>(box.canvas.shapes);
            shapes.addAll(box.canvas.createShapes);
            shapes.addAll(box.canvas.affectShapes);
            AlcParallel.paint(new java.awt.image.BufferedImage(640, 360, java.awt.image.BufferedImage.TYPE_INT_ARGB_PRE), shapes, true, 0, 0);
            return State.READY;   // (drawing nothing is fine: some need music or a click)
        } catch (Throwable t) {
            System.err.println("Kinseam: the Show List's " + label(key) + " failed its test stroke - " + t);
            return State.BROKEN;
        } finally {
            AlcRecipes.sandboxRecipe = before;
            if (box != null) {
                box.dispose();
            }
        }
    }
}
