/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Scenes
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Color;
import java.awt.Component;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.prefs.Preferences;
import javax.swing.JComboBox;
import javax.swing.JToggleButton;

/**
 * Scenes: a whole look - brush, affects, colours, the brush's and affects' settings,
 * its Reactions and modulation - saved as a small text file in the Scenes folder and
 * recalled live. A recall can morph over N bars: sliders and colours glide (quietly:
 * not recorded into Songs, like modulation), while the brush, affects, lists and toggles
 * switch at the start, middle or end of the transition. A transition can wait for the
 * next bar line so it lands on the music.
 */
public final class AlcScenes {

    public static final String EXT = ".kscene";
    static final String MIDI_PREFIX = "scene:";
    /** MIDI: arm this scene for the next drop */
    static final String DROP_PREFIX = "dropscene:";
    public static final String[] SWITCH_NAMES = {"Start", "Middle", "End"};
    public static final int[] BAR_CHOICES = {0, 1, 2, 4, 8, 16};
    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final Preferences PREFS = Preferences.userRoot().node("org/alchemy/scenes");

    private static final AlcScenes INSTANCE = new AlcScenes();

    public static AlcScenes get() {
        return INSTANCE;
    }

    /** One saved look */
    public static final class Scene {

        public String name = "Untitled";
        public String brush;
        public final List<String> affects = new ArrayList<String>();
        public Color color, second, background;
        public int alpha = 255;
        /** control key -> value (slider number, true/false, or list choice) */
        public final Map<String, String> values = new LinkedHashMap<String, String>();
        /** echo brushes: "on|off;brush,delay,dx,dy;brush,delay,dx,dy" (null in older files: echoes are left alone) */
        public String echoes;
        /** Motion: AlcMotionMath.Settings line (null in older files: Motion is left alone) */
        public String motion;
        /** slider key -> "source|depth|smooth" */
        public final Map<String, String> mods = new LinkedHashMap<String, String>();
    }

    // ------------------------------------------------------------------ files

    public static File folder() {
        File f = new File("Scenes");
        if (!f.isDirectory()) {
            f.mkdirs();
        }
        return f;
    }

    static String safe(String s) {
        String t = s.replaceAll("[\\\\/:*?\"<>|\\r\\n]", " ").trim();
        return t.length() == 0 ? "Untitled" : t;
    }

    public static File fileFor(String name) {
        return new File(folder(), safe(name) + EXT);
    }

    /** Every scene in the folder, by name */
    public static List<String> names() {
        List<String> out = new ArrayList<String>();
        File[] fs = folder().listFiles();
        if (fs != null) {
            for (File f : fs) {
                if (f.getName().toLowerCase().endsWith(EXT)) {
                    out.add(f.getName().substring(0, f.getName().length() - EXT.length()));
                }
            }
        }
        java.util.Collections.sort(out, String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    public static void save(Scene s) throws Exception {
        Writer w = new OutputStreamWriter(new FileOutputStream(fileFor(s.name)), UTF8);
        try {
            w.write("# Kinseam scene\n");
            w.write("name=" + s.name + "\n");
            w.write("brush=" + s.brush + "\n");
            for (String a : s.affects) {
                w.write("affect=" + a + "\n");
            }
            w.write("color=" + AlcControl.hex(s.color) + "\n");
            w.write("second_color=" + AlcControl.hex(s.second) + "\n");
            w.write("background=" + AlcControl.hex(s.background) + "\n");
            w.write("alpha=" + s.alpha + "\n");
            if (s.echoes != null) {
                w.write("echoes=" + s.echoes + "\n");
            }
            if (s.motion != null) {
                w.write("motion=" + s.motion + "\n");
            }
            for (Map.Entry<String, String> e : s.values.entrySet()) {
                w.write("set " + e.getKey() + "=" + e.getValue() + "\n");
            }
            for (Map.Entry<String, String> e : s.mods.entrySet()) {
                w.write("mod " + e.getKey() + "=" + e.getValue() + "\n");
            }
        } finally {
            w.close();
        }
    }

    public static Scene load(String name) throws Exception {
        File f = fileFor(name);
        if (!f.isFile()) {
            throw new IllegalArgumentException("No scene called \"" + name + "\"");
        }
        Scene s = new Scene();
        s.name = name;
        BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), UTF8));
        try {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                int eq = line.lastIndexOf('=');
                if (line.startsWith("#") || eq < 0) {
                    continue;
                }
                String k = line.substring(0, eq).trim(), v = line.substring(eq + 1).trim();
                if (k.startsWith("set ")) {
                    s.values.put(k.substring(4).trim(), v);
                } else if (k.startsWith("mod ")) {
                    s.mods.put(k.substring(4).trim(), v);
                } else if (k.equals("name")) {
                    s.name = v;
                } else if (k.equals("brush")) {
                    s.brush = v;
                } else if (k.equals("affect")) {
                    s.affects.add(v);
                } else if (k.equals("color")) {
                    s.color = AlcControl.color(v);
                } else if (k.equals("second_color")) {
                    s.second = AlcControl.color(v);
                } else if (k.equals("background")) {
                    s.background = AlcControl.color(v);
                } else if (k.equals("echoes")) {
                    s.echoes = v;
                } else if (k.equals("motion")) {
                    s.motion = v;
                } else if (k.equals("alpha")) {
                    try {
                        s.alpha = Integer.parseInt(v);
                    } catch (NumberFormatException ignore) {
                    }
                }
            }
        } finally {
            r.close();
        }
        return s;
    }

    public static boolean delete(String name) {
        AlcMidiMap.get().unbind(MIDI_PREFIX + safe(name));
        AlcMidiMap.get().unbind(DROP_PREFIX + safe(name));
        return AlcDeleted.away(fileFor(name));
    }

    // ---------------------------------------------------------------- capture

    /** Which control keys belong to the brush itself (its toolbar and its Reactions): Hold holds these */
    static boolean brushScope(String key, String brush) {
        int slash = key.indexOf('/');
        if (slash < 0 || brush == null) {
            return false;
        }
        String m = key.substring(0, slash);
        return m.equals(brush) || m.equals("Reactions " + brush);
    }

    /** Which control keys belong to a look with this brush and these affects */
    private static boolean inScope(String key, String brush, List<String> affects) {
        int slash = key.indexOf('/');
        if (slash < 0) {
            return false;
        }
        String m = key.substring(0, slash);
        return m.equals(brush) || m.equals("Reactions " + brush) || affects.contains(m) || m.equals("Effects")
                || m.equals(AlcMotionControls.MODULE);
    }

    /** The look on screen now */
    public static Scene capture(String name) {
        AlcPlugins p = Alchemy.plugins;
        AlcCanvas c = Alchemy.canvas;
        Scene s = new Scene();
        s.name = safe(name);
        s.brush = p.creates[p.currentCreate].getName();
        for (int i = 0; i < p.affects.length; i++) {
            if (p.currentAffects[i]) {
                s.affects.add(p.affects[i].getName());
            }
        }
        s.color = c.getColor();
        s.alpha = c.getAlpha();
        s.second = c.getSecondColor();
        s.background = c.getBackgroundColor();
        AlcEchoes ec = AlcEchoes.get();
        StringBuilder echo = new StringBuilder(ec.isOn() ? "on" : "off");
        for (int i = 0; i < AlcEchoes.SLOTS; i++) {
            AlcEchoes.Slot sl = ec.slot(i);
            echo.append(';').append(sl.brush.replace(",", " ").replace(";", " ")).append(',').append(sl.delay)
                    .append(',').append(sl.dx).append(',').append(sl.dy);
        }
        s.echoes = echo.toString();
        s.motion = AlcMotion.get().settings().toString();
        for (Map.Entry<String, List<Component>> e : AlcControl.allControls().entrySet()) {
            String key = e.getKey();
            if (!inScope(key, s.brush, s.affects)) {
                continue;
            }
            Component comp = AlcControl.control(key);
            String v = valueOf(key, comp);
            if (v != null) {
                s.values.put(key, v);
            }
            AlcModulation.Binding b = AlcModulation.get().get(key);
            if (b != null) {
                s.mods.put(key, b.source + "|" + b.depth + "|" + b.smooth);
            }
        }
        return s;
    }

    private static String valueOf(String key, Component comp) {
        if (comp instanceof AlcSubSlider) {
            return String.valueOf(AlcModulation.get().homeValue(key, (AlcSubSlider) comp));
        } else if (comp instanceof JToggleButton) {
            return String.valueOf(((JToggleButton) comp).isSelected());
        } else if (comp instanceof AlcSubComboBox) {
            return String.valueOf(((AlcSubComboBox) comp).getComboBox().getSelectedItem());
        }
        return null;   // buttons and anything else aren't part of a look
    }

    // ---------------------------------------------------------------- recall

    private static final class Glide {

        final String key;
        final AlcSubSlider slider;
        final int from, to;

        Glide(String key, AlcSubSlider s, int from, int to) {
            this.key = key;
            slider = s;
            this.from = from;
            this.to = to;
        }
    }

    private Scene target;
    /** this recall's brush sliders don't glide (it began while a brush change had to wait): set them when it switches */
    private boolean brushValuesSkipped;
    private final List<Glide> glides = new ArrayList<Glide>();
    private Color fromColor, fromSecond, fromBack;
    private int fromAlpha;
    private long startMs = -1, lengthMs;
    private int bars, switchAt;
    private boolean switched, waitForBar;
    private final long[] lastBar = {Long.MAX_VALUE};
    private AlcClockTimer timer;
    private boolean applying;
    private String current;

    private AlcScenes() {
    }

    /** true while a recall changes things, so Songs doesn't record each change (it records the recall) */
    static boolean isApplying() {
        return INSTANCE.applying;
    }

    public String getCurrent() {
        return current;
    }

    public boolean isMoving() {
        return target != null;
    }

    public int getDefaultBars() {
        return PREFS.getInt("bars", 4);
    }

    public void setDefaultBars(int b) {
        PREFS.putInt("bars", Math.max(0, b));
    }

    public int getDefaultSwitch() {
        return PREFS.getInt("switch", 1);
    }

    public void setDefaultSwitch(int s) {
        PREFS.putInt("switch", Math.max(0, Math.min(2, s)));
    }

    public boolean getDefaultOnBar() {
        return PREFS.getBoolean("onBar", true);
    }

    public void setDefaultOnBar(boolean on) {
        PREFS.putBoolean("onBar", on);
    }

    /** Recall with the default transition (MIDI pads, the Scenes window's Go) */
    public void go(String name) throws Exception {
        go(name, getDefaultBars(), getDefaultSwitch(), getDefaultOnBar());
    }

    /**
     * Recall a scene. bars 0 = at once; otherwise sliders and colours glide over that many
     * bars and everything else switches at switchAt (0 start, 1 middle, 2 end).
     */
    public void go(String name, int bars, int switchAt, boolean onBar) throws Exception {
        Scene s = load(name);
        // Songs: the recall goes in as one action (what it changes on the way is not recorded)
        AlcSongs.get().scene(s.name, bars, switchAt, onBar);
        AlcShowLog.note("Scene: " + s.name + (bars > 0 ? " over " + bars + " bars" : ""));
        finish(false);   // a new recall takes over from one still moving
        target = s;
        this.bars = Math.max(0, bars);
        this.switchAt = Math.max(0, Math.min(2, switchAt));
        switched = false;
        current = s.name;
        // load the scene's brush and affects first, so their sliders exist to glide
        // (loading switches to them and back: not something for Songs to record)
        applying = true;
        boolean holding = AlcHold.wouldWait();   // the brush's own values wait with the brush: no glide
        brushValuesSkipped = holding;
        try {
            if (!holding) {
                AlcControl.ensureLoaded(s.brush);   // (waiting: picking it later loads it; no switch mid-stroke)
            }
            for (String a : s.affects) {
                AlcControl.ensureLoaded(a);
            }
        } finally {
            applying = false;
        }
        AlcCanvas c = Alchemy.canvas;
        fromColor = c.getColor();
        fromSecond = c.getSecondColor();
        fromBack = c.getBackgroundColor();
        fromAlpha = c.getAlpha();
        glides.clear();
        for (Map.Entry<String, String> e : s.values.entrySet()) {
            Component comp = AlcControl.control(e.getKey());
            if (holding && brushScope(e.getKey(), s.brush)) {
                continue;
            }
            if (comp instanceof AlcSubSlider) {
                AlcSubSlider sl = (AlcSubSlider) comp;
                try {
                    int to = Math.max(sl.getMin(), Math.min(sl.getMax(), (int) Math.round(Double.parseDouble(e.getValue()))));
                    glides.add(new Glide(e.getKey(), sl, AlcModulation.get().homeValue(e.getKey(), sl), to));
                } catch (NumberFormatException ignore) {
                }
            }
        }
        if (this.bars == 0) {
            doSwitch();
            apply(1);
            finish(true);
            return;
        }
        lengthMs = (long) (this.bars * AlcAudioClock.get().periodMs(1));
        waitForBar = onBar;
        lastBar[0] = Long.MAX_VALUE;
        AlcAudioClock.get().ticked(1, lastBar);
        startMs = onBar ? -1 : AlcTime.ms();
        if (this.switchAt == 0 && !onBar) {
            doSwitch();
        }
        if (timer == null) {
            timer = new AlcClockTimer(16, new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    tick();
                }
            });
        }
        timer.start();
    }

    private void tick() {
        if (target == null) {
            timer.stop();
            return;
        }
        long now = AlcTime.ms();
        if (startMs < 0) {
            if (!AlcAudioClock.get().ticked(1, lastBar)) {
                return;   // waiting for the next bar line
            }
            startMs = now;
        }
        float t = Math.min(1f, (now - startMs) / (float) Math.max(1, lengthMs));
        float point = switchAt == 0 ? 0 : switchAt == 1 ? 0.5f : 1f;
        if (!switched && t >= point) {
            doSwitch();
        }
        // ease in and out, so the morph starts and lands gently
        apply(t * t * (3 - 2 * t));
        if (t >= 1) {
            finish(true);
        }
    }

    /** Sliders and colours, part way there */
    private void apply(float k) {
        applying = true;
        try {
            applyNow(k);
        } finally {
            applying = false;
        }
    }

    private void applyNow(float k) {
        for (Glide g : glides) {
            int v = Math.round(g.from + (g.to - g.from) * k);
            if (g.slider.getValue() != v) {
                g.slider.setValue(v);
            }
        }
        Scene s = target;
        AlcCanvas c = Alchemy.canvas;
        boolean changed = false;
        if (s.color != null) {
            Color col = mix(fromColor, s.color, k);
            int a = Math.round(fromAlpha + (s.alpha - fromAlpha) * k);
            c.setColor(new Color(col.getRed(), col.getGreen(), col.getBlue(), a));
            c.setAlpha(a);
            changed = true;
        }
        if (s.second != null) {
            c.setSecondColor(mix(fromSecond, s.second, k));
        }
        if (s.background != null && !s.background.equals(c.getBackgroundColor())) {
            c.setBackgroundColor(mix(fromBack, s.background, k));
            changed = true;
        }
        if (changed) {
            Alchemy.toolBar.refreshColorButton();
        }
    }

    private static Color mix(Color a, Color b, float k) {
        if (a == null) {
            return b;
        }
        return new Color(Math.round(a.getRed() + (b.getRed() - a.getRed()) * k),
                Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * k),
                Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * k));
    }

    /** Brush, affects, toggles, lists and modulation: the parts that can't glide */
    private void doSwitch() {
        switched = true;
        boolean was = applying;
        applying = true;
        try {
            switchNow();
        } finally {
            applying = was;
        }
    }

    private void switchNow() {
        final Scene s = target;
        final AlcPlugins p = Alchemy.plugins;
        // Kinseam: the brush and its own values go together, and wait for pen-up and for Hold;
        // waiting, its sliders stop gliding and are set when it happens
        final boolean waits = AlcHold.wouldWait() || brushValuesSkipped;
        if (waits) {
            for (java.util.Iterator<Glide> it = glides.iterator(); it.hasNext();) {
                if (brushScope(it.next().key, s.brush)) {
                    it.remove();
                }
            }
        }
        AlcHold.brushChange("brush", new Runnable() {

            public void run() {
                boolean was = applying;
                applying = true;
                try {
                    AlcHistory.quietly(new Runnable() {

                        public void run() {
                            switchBrush(s, waits);
                        }
                    });
                } finally {
                    applying = was;
                }
            }
        });
        AlcHistory.quietly(new Runnable() {

            public void run() {
                for (int i = 0; i < p.affects.length; i++) {
                    boolean want = s.affects.contains(p.affects[i].getName());
                    if (p.currentAffects[i] != want) {
                        Alchemy.toolBar.setAffect(i, want);
                    }
                }
                for (Map.Entry<String, String> e : s.values.entrySet()) {
                    Component comp = AlcControl.control(e.getKey());
                    if (comp instanceof AlcSubSlider || comp == null || brushScope(e.getKey(), s.brush)) {
                        continue;
                    }
                    try {
                        if (comp instanceof JToggleButton) {
                            if (((JToggleButton) comp).isSelected() != Boolean.parseBoolean(e.getValue())) {
                                ((JToggleButton) comp).doClick(0);
                            }
                        } else if (comp instanceof AlcSubComboBox) {
                            JComboBox box = ((AlcSubComboBox) comp).getComboBox();
                            if (!String.valueOf(box.getSelectedItem()).equals(e.getValue())) {
                                AlcControl.setControl(e.getKey(), e.getValue());
                            }
                        }
                    } catch (RuntimeException ex) {
                        // a choice the brush no longer has: keep what's there
                    }
                }
                // echo brushes
                if (s.echoes != null) {
                    String[] parts = s.echoes.split(";", -1);
                    AlcEchoes ec = AlcEchoes.get();
                    for (int i = 0; i < AlcEchoes.SLOTS && i + 1 < parts.length; i++) {
                        String[] f = parts[i + 1].split(",", -1);
                        if (f.length == 4) {
                            try {
                                ec.set(i, f[0], Integer.parseInt(f[2].trim()), Integer.parseInt(f[3].trim()), Integer.parseInt(f[1].trim()));   // brush, dx, dy, delay
                            } catch (NumberFormatException ignore) {
                            }
                        }
                    }
                    ec.setOn(parts[0].equals("on"));
                }
                // motion
                AlcMotionMath.Settings ms = AlcMotionMath.Settings.parse(s.motion);
                if (ms != null) {
                    AlcMotion.get().apply(ms);
                }
                // modulation: the scene's bindings on, others in its scope off
                AlcModulation m = AlcModulation.get();
                for (String key : new ArrayList<String>(m.describeAll().keySet())) {
                    if (inScope(key, s.brush, s.affects) && !s.mods.containsKey(key)) {
                        m.remove(key);
                    }
                }
                for (Map.Entry<String, String> e : s.mods.entrySet()) {
                    String[] f = e.getValue().split("\\|");
                    if (f.length == 3) {
                        try {
                            m.set(e.getKey(), f[0], Integer.parseInt(f[1]), Integer.parseInt(f[2]));
                        } catch (RuntimeException ignore) {
                        }
                    }
                }
            }
        });
    }

    /** The scene's brush and its own values (sliders too when they didn't glide) */
    private static void switchBrush(Scene s, boolean slidersToo) {
        AlcPlugins p = Alchemy.plugins;
        for (int i = 0; i < p.creates.length; i++) {
            if (p.creates[i].getName().equals(s.brush) && p.currentCreate != i) {
                Alchemy.toolBar.selectCreate(i);
            }
        }
        for (Map.Entry<String, String> e : s.values.entrySet()) {
            if (!brushScope(e.getKey(), s.brush)) {
                continue;
            }
            Component comp = AlcControl.control(e.getKey());
            try {
                if (comp instanceof AlcSubSlider) {
                    if (slidersToo) {
                        AlcSubSlider sl = (AlcSubSlider) comp;
                        sl.setValue(Math.max(sl.getMin(), Math.min(sl.getMax(), (int) Math.round(Double.parseDouble(e.getValue())))));
                    }
                } else if (comp instanceof JToggleButton) {
                    if (((JToggleButton) comp).isSelected() != Boolean.parseBoolean(e.getValue())) {
                        ((JToggleButton) comp).doClick(0);
                    }
                } else if (comp instanceof AlcSubComboBox) {
                    JComboBox box = ((AlcSubComboBox) comp).getComboBox();
                    if (!String.valueOf(box.getSelectedItem()).equals(e.getValue())) {
                        AlcControl.setControl(e.getKey(), e.getValue());
                    }
                }
            } catch (RuntimeException ex) {
                // a choice the brush no longer has: keep what's there
            }
        }
    }

    private void finish(boolean landed) {
        if (target != null && landed && !switched) {
            doSwitch();
        }
        target = null;
        glides.clear();
        if (timer != null) {
            timer.stop();
        }
    }

    /** Stop a transition where it is */
    public void stop() {
        finish(false);
    }

    /** MIDI pad: recall by key ("scene:Name") */
    static void goFromMidi(final String name) {
        javax.swing.SwingUtilities.invokeLater(new Runnable() {

            public void run() {
                try {
                    INSTANCE.go(name);
                } catch (Exception ex) {
                    System.err.println("Scene " + name + ": " + ex.getMessage());
                }
            }
        });
    }

    /** The drop detector fired with this scene armed: go there at once */
    static void goOnDrop(final String name) {
        javax.swing.SwingUtilities.invokeLater(new Runnable() {

            public void run() {
                try {
                    INSTANCE.go(name, 0, 0, false);
                } catch (Exception ex) {
                    System.err.println("Scene " + name + ": " + ex.getMessage());
                }
            }
        });
    }

    public String status() {
        if (target == null) {
            return current == null ? "No scene recalled yet" : "Scene: " + current;
        }
        if (startMs < 0) {
            return "Going to " + target.name + " on the next bar";
        }
        int pct = (int) Math.min(100, (AlcTime.ms() - startMs) * 100 / Math.max(1, lengthMs));
        return "Going to " + target.name + ": " + pct + "% of " + bars + (bars == 1 ? " bar" : " bars");
    }

    static List<String> midiKeys() {
        List<String> out = new ArrayList<String>();
        for (String n : names()) {
            out.add(MIDI_PREFIX + n);
            out.add(DROP_PREFIX + n);
        }
        return out;
    }

    static String describe(Scene s) {
        return s.name + ": " + s.brush + (s.affects.isEmpty() ? "" : " + " + Arrays.toString(s.affects.toArray()))
                + ", " + s.values.size() + " settings, " + s.mods.size() + " modulated";
    }
}
