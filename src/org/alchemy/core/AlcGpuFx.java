/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.prefs.Preferences;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;

/**
 * Kinseam GPU effects: Feedback (trails that zoom, spin, drift and shift colour), Glow and Blur,
 * pumped by the music. They work on the picture the graphics card draws, so they need
 * Draw with: Graphics card (Performance). Every control can be learned by MIDI (right-click).
 */
public final class AlcGpuFx {

    private static final Preferences PREFS = Preferences.userRoot().node("org/alchemy/gpufx");
    static final String MODULE = "Effects";

    // settings, 0..100 (or -50..50 for directions)
    static volatile boolean on = PREFS.getBoolean("on", false);
    static volatile int trails = PREFS.getInt("trails", 70);
    static volatile int zoom = PREFS.getInt("zoom", 6);
    static volatile int spin = PREFS.getInt("spin", 0);
    static volatile int driftX = PREFS.getInt("driftX", 0);
    static volatile int driftY = PREFS.getInt("driftY", 0);
    static volatile int hue = PREFS.getInt("hue", 0);
    static volatile int glow = PREFS.getInt("glow", 40);
    static volatile int glowSize = PREFS.getInt("glowSize", 50);
    static volatile int blur = PREFS.getInt("blur", 0);
    static volatile int pump = PREFS.getInt("pump", 50);
    static volatile int kaleido = PREFS.getInt("kaleido", 0);
    static volatile int kaleidoSpin = PREFS.getInt("kaleidoSpin", 0);
    static volatile int split = PREFS.getInt("split", 0);
    static volatile int pixel = PREFS.getInt("pixel", 0);
    static volatile int edges = PREFS.getInt("edges", 0);
    static volatile int strobe = PREFS.getInt("strobe", 0);
    // Stroke light: how Metal, Glass and Travel strokes are lit (work whether or not the effects are on)
    static volatile int light = PREFS.getInt("light", 315);
    static volatile int lightMove = PREFS.getInt("lightMove", 40);
    static volatile int shine = PREFS.getInt("shine", 60);
    static volatile int bend = PREFS.getInt("bend", 40);
    static volatile int ripple = PREFS.getInt("ripple", 30);
    static volatile int travelSpeed = PREFS.getInt("travelSpeed", 100);
    static volatile int travelWidth = PREFS.getInt("travelWidth", 15);
    static volatile int film = PREFS.getInt("film", 40);
    static volatile int filmSwirl = PREFS.getInt("filmSwirl", 50);
    /** Stroke light keys: min, max, default (a preset or starter that leaves one out keeps / gets its default) */
    static final String[] SHADE_KEYS = {"light", "lightMove", "shine", "bend", "ripple", "travelSpeed", "travelWidth", "film", "filmSwirl"};
    private static final int[][] SHADE_RANGE = {{0, 359, 315}, {0, 100, 40}, {0, 100, 60}, {0, 100, 40}, {0, 100, 30}, {25, 400, 100}, {2, 100, 15},
        {0, 100, 40}, {0, 100, 50}};

    /** Strokes being drawn went through the effects in the last frame (the screen must not add them again) */
    static volatile boolean liveDrawnByGpu;
    /** Kinseam: which version of the strokes being drawn the picture on screen holds (see AlcCanvas.liveSignature) */
    static volatile long liveSig = Long.MIN_VALUE;
    /** When the card last handed over a picture */
    static volatile long liveFrameAt;

    private static float pumpNow, flashNow, kAngle, splitAngle;

    // ------------------------------------------------------------ crisp brushes

    private static final java.util.Set<String> CRISP = new java.util.concurrent.CopyOnWriteArraySet<String>(
            java.util.Arrays.asList(PREFS.get("crisp", "").split("\\|")));

    /** Strokes of this brush are drawn on top of the effects, untouched */
    static boolean isCrisp(String brush) {
        return brush != null && CRISP.contains(brush);
    }

    static boolean anyCrisp() {
        for (String c : CRISP) {
            if (c.length() > 0) {
                return true;
            }
        }
        return false;
    }

    static String currentBrush() {
        AlcPlugins pl = Alchemy.plugins;
        return pl != null && pl.creates != null && pl.currentCreate >= 0 && pl.currentCreate < pl.creates.length
                ? pl.creates[pl.currentCreate].getName() : null;
    }

    static void setCrisp(String brush, boolean crisp) {
        if (brush == null) {
            return;
        }
        if (crisp) {
            CRISP.add(brush);
        } else {
            CRISP.remove(brush);
        }
        StringBuilder b = new StringBuilder();
        for (String c : CRISP) {
            if (c.length() > 0) {
                if (b.length() > 0) {
                    b.append('|');
                }
                b.append(c);
            }
        }
        PREFS.put("crisp", b.toString());
        if (Alchemy.canvas != null) {
            Alchemy.canvas.requestRedraw();
        }
    }

    /** Every setting a preset holds */
    static final String[] KEYS = {"trails", "zoom", "spin", "driftX", "driftY", "hue", "glow", "glowSize", "blur",
        "kaleido", "kaleidoSpin", "split", "pixel", "edges", "strobe", "pump",
        "light", "lightMove", "shine", "bend", "ripple", "travelSpeed", "travelWidth", "film", "filmSwirl"};
    private static final java.util.Map<String, AlcSubSlider> SLIDERS = new java.util.HashMap<String, AlcSubSlider>();
    private static final Preferences PRESETS = PREFS.node("presets");
    static volatile int morph = PREFS.getInt("morph", 25);
    private static javax.swing.Timer saveSoon, morphTimer;

    static int get(String key) {
        try {
            return AlcGpuFx.class.getDeclaredField(key).getInt(null);
        } catch (Exception e) {
            return 0;
        }
    }

    /** A Stroke light key's range {min, max, default}, or null for the other settings */
    static int[] shadeRange(String key) {
        for (int i = 0; i < SHADE_KEYS.length; i++) {
            if (SHADE_KEYS[i].equals(key)) {
                return SHADE_RANGE[i];
            }
        }
        return null;
    }

    static void put(String key, int v) {
        int[] r = shadeRange(key);
        if (r != null) {
            v = Math.max(r[0], Math.min(r[1], v));
        }
        try {
            AlcGpuFx.class.getDeclaredField(key).setInt(null, v);
        } catch (Exception e) {
            // unknown setting in an older preset
        }
        AlcSubSlider sl = SLIDERS.get(key);
        if (sl != null && sl.getValue() != v) {
            sl.setValue(v);
        }
    }

    // ------------------------------------------------------------ Songs

    /** True while a preset or a song is setting the controls (those aren't recorded one by one) */
    private static boolean applying;

    /** Every Effects setting as song entries */
    static java.util.List<String> songState() {
        java.util.List<String> out = new java.util.ArrayList<String>();
        out.add(MODULE + "/T:Effects On=" + (on ? 1 : 0));
        for (java.util.Map.Entry<String, String> e : KEY_OF.entrySet()) {
            out.add(MODULE + "/S:" + e.getKey() + "=" + get(e.getValue()));
        }
        return out;
    }

    /** A song plays an Effects entry back */
    static void songSet(char kind, String name, String value) {
        applying = true;
        try {
            if (kind == 'P') {
                loadPreset(value.trim());
            } else if (kind == 'T') {
                boolean v = value.trim().equals("1");
                if (on != v) {
                    on = v;
                    if (onButton != null) {
                        onButton.setSelected(v);
                    }
                    changed();
                }
            } else {
                String key = KEY_OF.get(name);
                if (key != null) {
                    put(key, Integer.parseInt(value.trim()));
                    changed();
                }
            }
        } catch (NumberFormatException e) {
            // a damaged entry: skip it
        } finally {
            applying = false;
        }
    }

    /** A control was moved by hand (or by MIDI): Songs record it */
    private static void record(String spec) {
        if (!applying && (morphTimer == null || !morphTimer.isRunning())) {
            AlcSongs.get().effects(spec);
        }
    }

    // ------------------------------------------------------------ presets

    /** Preset names in their order */
    static java.util.List<String> presetNames() {
        ensureStarters();
        java.util.List<String> out = new java.util.ArrayList<String>();
        for (String n : PRESETS.get("_order", "").split("\\|")) {
            if (n.length() > 0 && PRESETS.get("p_" + n, null) != null) {
                out.add(n);
            }
        }
        return out;
    }

    static void savePreset(String name) {
        StringBuilder b = new StringBuilder();
        for (String k : KEYS) {
            b.append(k).append('=').append(get(k)).append(';');
        }
        PRESETS.put("p_" + name, b.toString());
        java.util.List<String> names = presetNames();
        if (!names.contains(name)) {
            names.add(name);
        }
        PRESETS.put("_order", join(names));
    }

    static void deletePreset(String name) {
        PRESETS.remove("p_" + name);
        java.util.List<String> names = presetNames();
        names.remove(name);
        PRESETS.put("_order", join(names));
    }

    private static String join(java.util.List<String> names) {
        StringBuilder b = new StringBuilder();
        for (String n : names) {
            if (b.length() > 0) {
                b.append('|');
            }
            b.append(n.replace('|', '/'));
        }
        return b.toString();
    }

    private static String current = PREFS.get("preset", "");

    /** Kinseam MCP: the settings' names (Trails, Zoom...) */
    static java.util.List<String> settingNames() {
        return new java.util.ArrayList<String>(KEY_OF.keySet());
    }

    static String currentPreset() {
        return current;
    }

    /** Go to a preset, gliding there over the Morph time */
    static void loadPreset(String name) {
        String spec = PRESETS.get("p_" + name, null);
        if (spec == null) {
            return;
        }
        current = name;
        PREFS.put("preset", name);
        record(MODULE + "/P:Preset=" + name);
        boolean wasApplying = applying;
        applying = true;
        final java.util.Map<String, Integer> target = new java.util.HashMap<String, Integer>();
        for (String kv : spec.split(";")) {
            int eq = kv.indexOf('=');
            if (eq > 0) {
                try {
                    target.put(kv.substring(0, eq), Integer.parseInt(kv.substring(eq + 1)));
                } catch (NumberFormatException e) {
                    // skip
                }
            }
        }
        final java.util.Map<String, Integer> start = new java.util.HashMap<String, Integer>();
        for (String k : KEYS) {
            start.put(k, get(k));
        }
        if (!on) {
            on = true;
            if (onButton != null && !onButton.isSelected()) {
                onButton.setSelected(true);
            }
        }
        if (morphTimer != null) {
            morphTimer.stop();
        }
        final long t0 = AlcTime.ms();
        final float secs = morph / 100f * 4f;
        if (secs < 0.05f) {
            for (java.util.Map.Entry<String, Integer> e : target.entrySet()) {
                put(e.getKey(), e.getValue());
            }
            changed();
            refreshPresetBox();
            applying = wasApplying;
            return;
        }
        applying = wasApplying;
        morphTimer = new javax.swing.Timer(16, new ActionListener() {

            public void actionPerformed(ActionEvent ev) {
                float t = Math.min(1f, (AlcTime.ms() - t0) / 1000f / secs);
                float e = t * t * (3 - 2 * t);
                applying = true;
                for (java.util.Map.Entry<String, Integer> en : target.entrySet()) {
                    Integer a = start.get(en.getKey());
                    if (a == null) {
                        continue;
                    }
                    put(en.getKey(), Math.round(a + (en.getValue() - a) * e));
                }
                applying = false;
                changed();
                if (t >= 1f) {
                    ((javax.swing.Timer) ev.getSource()).stop();
                }
            }
        });
        morphTimer.start();
        refreshPresetBox();
    }

    /** Next (+1) or previous (-1) preset */
    static void step(int dir) {
        java.util.List<String> names = presetNames();
        if (names.isEmpty()) {
            return;
        }
        int i = names.indexOf(current);
        i = i < 0 ? 0 : (i + dir + names.size()) % names.size();
        loadPreset(names.get(i));
    }

    /** A first set of looks to start from (only when there are no presets yet) */
    private static void ensureStarters() {
        if (PRESETS.get("_order", null) != null) {
            return;
        }
        String[][] starters = {
            {"Clean", ""},
            {"Neon Trails", "trails=80;zoom=8;glow=60;glowSize=50;hue=20;pump=50"},
            {"Tunnel", "trails=90;zoom=30;spin=12;glow=40;glowSize=40;hue=15;pump=70"},
            {"Kaleido Bloom", "trails=60;zoom=6;kaleido=45;kaleidoSpin=10;glow=50;glowSize=60;pump=50"},
            {"Glitch", "split=50;pixel=18;strobe=35;edges=40;pump=80"},
            {"Dream", "trails=75;driftY=-10;hue=30;glow=70;glowSize=80;blur=40;pump=30"},
            {"Strobe Hit", "strobe=80;glow=50;edges=30;pump=100"},
            {"Mandala", "kaleido=70;kaleidoSpin=-8;edges=50;glow=40;trails=40;pump=40"}};
        java.util.List<String> names = new java.util.ArrayList<String>();
        for (String[] st : starters) {
            java.util.Map<String, String> m = new java.util.HashMap<String, String>();
            for (String kv : st[1].split(";")) {
                int eq = kv.indexOf('=');
                if (eq > 0) {
                    m.put(kv.substring(0, eq), kv.substring(eq + 1));
                }
            }
            StringBuilder b = new StringBuilder();
            for (String k : KEYS) {
                int[] r = shadeRange(k);
                b.append(k).append('=').append(m.containsKey(k) ? m.get(k) : r != null ? String.valueOf(r[2]) : "0").append(';');
            }
            PRESETS.put("p_" + st[0], b.toString());
            names.add(st[0]);
        }
        PRESETS.put("_order", join(names));
    }

    private static Runnable crispRefresh;
    private static javax.swing.JComboBox presetBox;
    private static boolean fillingBox;
    private static javax.swing.AbstractButton onButton;

    private static void refreshPresetBox() {
        if (presetBox == null) {
            return;
        }
        fillingBox = true;
        presetBox.removeAllItems();
        for (String n : presetNames()) {
            presetBox.addItem(n);
        }
        presetBox.setSelectedItem(current);
        fillingBox = false;
    }
    private static int lastKick = -1;
    private static long lastTime;
    private static AlcClockTimer timer;
    private static AlcPanelDialog panel;

    private AlcGpuFx() {
    }

    /** Only on my screen: Spout, Syphon, NDI, the replay buffer and recordings go out without the effects */
    static volatile boolean onlyScreen = PREFS.getBoolean("onlyScreen", false);
    private static AlcSubToggleButton screenButton;

    static void setOnlyScreen(boolean v) {
        onlyScreen = v;
        PREFS.putBoolean("onlyScreen", v);
        if (screenButton != null) {
            screenButton.setSelected(v);
        }
        if (Alchemy.canvas != null) {
            Alchemy.canvas.redraw(true);
        }
    }

    /** the picture that goes out is a different one from the screen's now */
    static boolean cleanFeed() {
        return onlyScreen && active() && AlcGpu.isHoped();
    }

    /** The effects are on and something would show */
    static boolean active() {
        return on && (trails > 0 || glow > 0 || blur > 0 || kaleido > 0 || split > 0 || pixel > 0 || edges > 0 || strobe > 0);
    }

    /** Values for one frame, worked out on the Swing thread */
    static final class FxFrame {

        float keep, zoom, spin, dx, dy, hue, glow, glowSpread, blur;
        float segments, kAngle, split, splitAngle, pixel, edges, flash;
        boolean trails;

        boolean post() {
            return segments >= 2 || split > 0 || pixel > 1 || edges > 0 || flash > 0;
        }
    }

    static FxFrame frame() {
        long now = System.nanoTime();
        float dt = lastTime == 0 ? 1 / 60f : Math.min(0.1f, (now - lastTime) / 1e9f);
        lastTime = now;
        // a kick swells the zoom and the glow for a moment
        AlcAudio a = AlcAudio.get();
        int k = a.getKickCount();
        if (lastKick >= 0 && k != lastKick) {
            pumpNow = 1;
            flashNow = 1;
        }
        lastKick = k;
        pumpNow *= (float) Math.exp(-dt * 8);
        float p = pumpNow * pump / 100f;
        float f60 = dt * 60;   // the same look at any frame rate
        FxFrame fr = new FxFrame();
        fr.trails = trails > 0;
        // trails 1..100: how much of the last frame stays, per 60th of a second
        float keep60 = trails <= 0 ? 0 : 0.80f + 0.195f * (trails / 100f);
        fr.keep = (float) Math.pow(keep60, f60);
        fr.zoom = (float) Math.pow(1 + zoom / 50f * 0.03f + p * 0.03f, f60);
        fr.spin = (float) Math.toRadians(spin / 50f * 2f * f60);
        fr.dx = driftX / 50f * 8f * f60;
        fr.dy = driftY / 50f * 8f * f60;
        fr.hue = (float) Math.toRadians(hue / 100f * 8f * f60);
        fr.glow = glow / 100f * 1.6f * (1 + p * 1.5f);
        fr.glowSpread = 0.6f + glowSize / 100f * 3.4f;
        fr.blur = blur / 100f;
        flashNow *= (float) Math.exp(-dt * 22);
        fr.flash = strobe / 100f * flashNow;
        fr.segments = kaleido < 5 ? 0 : 2 + Math.round(kaleido / 100f * 14);
        kAngle += kaleidoSpin / 50f * 1.2f * dt;
        fr.kAngle = kAngle;
        splitAngle += dt * 0.7f;
        fr.splitAngle = splitAngle;
        fr.split = split / 100f * 24f * (1 + p * 1.5f);
        fr.pixel = pixel < 3 ? 0 : 2 + pixel / 100f * 38f;
        fr.edges = edges / 100f * 2.5f;
        return fr;
    }

    /** What the card needs to light Metal, Glass and Travel strokes this frame */
    static final class ShadeFrame {

        /** the light's direction (a unit vector, y down) */
        float lightX, lightY;
        /** 0..1 */
        float shine;
        /** how far glass bends at full height, px */
        float bend;
        /** 0..1, swelling on the kick */
        float ripple;
        /** where the Travel pulse is along the strokes, 0..1, and its length, 0.02..1 */
        float travelPhase, travelWidth;
        float timeSec;
        /** Oil slick: the film's thickness, 0..1; how far its bands drift, 0..1.5 (the bass pushes it); the drift's own clock, s */
        float film, swirl, swirlTime;
    }

    private static long shadeLast;
    private static int shadeKick = -1;
    private static float shadeKickEnv;
    private static double travelBeats, lastBeatPos = -1, swirlClock;

    /** The Stroke light for this frame (works whether or not the effects are on) */
    static synchronized ShadeFrame shadeFrame() {
        long now = System.nanoTime();
        float dt = shadeLast == 0 ? 1 / 60f : Math.min(0.1f, (now - shadeLast) / 1e9f);
        shadeLast = now;
        int k = AlcAudio.get().getKickCount();
        if (shadeKick >= 0 && k != shadeKick) {
            shadeKickEnv = 1;
        }
        shadeKick = k;
        shadeKickEnv *= (float) Math.exp(-dt * 6);
        AlcAudioClock c = AlcAudioClock.get();
        double beatPos = Math.max(0, Math.min(1, c.msSinceTick(3) / Math.max(1, c.periodMs(3))));
        double barPos = Math.max(0, Math.min(1, c.msSinceTick(1) / Math.max(1, c.periodMs(1))));
        if (lastBeatPos >= 0 && beatPos < lastBeatPos - 0.5) {
            travelBeats += 1;   // a new beat
        }
        lastBeatPos = beatPos;
        ShadeFrame f = new ShadeFrame();
        double swing = lightMove / 100.0 * (Math.toRadians(45) * Math.sin(2 * Math.PI * barPos) + Math.toRadians(30) * shadeKickEnv);
        double ang = Math.toRadians(light) + swing;
        f.lightX = (float) Math.cos(ang);
        f.lightY = (float) Math.sin(ang);
        f.shine = shine / 100f;
        f.bend = bend / 100f * 24f;
        f.ripple = ripple / 100f * shadeKickEnv;
        double ph = (travelBeats + beatPos) * travelSpeed / 100.0;
        f.travelPhase = (float) (ph - Math.floor(ph));
        f.travelWidth = Math.max(0.02f, Math.min(1f, travelWidth / 100f));
        f.timeSec = (float) (AlcTime.ms() / 1000.0 % 10000);
        f.film = film / 100f;
        float bass = 0;
        try {
            bass = Math.max(0, Math.min(1, AlcAudio.get().getBass()));
        } catch (Throwable t) {
            // no audio yet
        }
        f.swirl = filmSwirl / 100f * (1 + 0.5f * Math.max(bass, shadeKickEnv));
        swirlClock += dt * (0.15 + f.swirl);
        f.swirlTime = (float) (swirlClock % 10000);
        return f;
    }

    /** Keep frames coming while trails or the music pump move the picture */
    static void startClock() {
        if (timer != null) {
            return;
        }
        timer = new AlcClockTimer(16, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (active() && AlcGpu.isActive() && Alchemy.canvas != null) {
                    Alchemy.canvas.requestRedraw();
                }
            }
        });
        timer.start();
    }

    private static void save() {
        PREFS.putBoolean("on", on);
        PREFS.putInt("trails", trails);
        PREFS.putInt("zoom", zoom);
        PREFS.putInt("spin", spin);
        PREFS.putInt("driftX", driftX);
        PREFS.putInt("driftY", driftY);
        PREFS.putInt("hue", hue);
        PREFS.putInt("glow", glow);
        PREFS.putInt("glowSize", glowSize);
        PREFS.putInt("blur", blur);
        PREFS.putInt("pump", pump);
        PREFS.putInt("morph", morph);
        PREFS.putInt("kaleido", kaleido);
        PREFS.putInt("kaleidoSpin", kaleidoSpin);
        PREFS.putInt("split", split);
        PREFS.putInt("pixel", pixel);
        PREFS.putInt("edges", edges);
        PREFS.putInt("strobe", strobe);
        for (String k : SHADE_KEYS) {
            PREFS.putInt(k, get(k));
        }
    }

    private static void changed() {
        if (saveSoon == null) {
            saveSoon = new javax.swing.Timer(800, new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    save();
                }
            });
            saveSoon.setRepeats(false);
        }
        saveSoon.restart();
        startClock();
        if (Alchemy.canvas != null) {
            Alchemy.canvas.requestRedraw();
        }
    }

    //////////////////////////////////////////////////////////////
    // PANEL
    //////////////////////////////////////////////////////////////
    static boolean isPanelVisible() {
        return panel != null && panel.isUp();
    }

    static void togglePanel(Frame owner) {
        if (panel == null) {
            panel = build(owner);
        }
        if (panel.isUp()) {
            panel.setVisible(false);
        } else {
            AlcWindowMemory.place(panel, "effects", false);
            panel.setVisible(true);
        }
    }

    private interface Set {

        void set(int v);
    }

    private static AlcPanelDialog build(Frame owner) {
        final AlcPanelDialog d = new AlcPanelDialog(owner, "Effects", "effects");
        AlcWindowMemory.remember(d, "effects");
        JPanel col = new JPanel();
        col.setLayout(new BoxLayout(col, BoxLayout.PAGE_AXIS));
        col.setBorder(BorderFactory.createEmptyBorder(10, 12, 8, 12));

        final JLabel note = new JLabel();
        AlcSubToggleButton onB = AlcSubControls.toggle("Effects On", "Run the effects (needs Draw with: Graphics card in Performance)", on,
                new AlcSubControls.Setter() {

                    public void set(int v) {
                        on = v == 1;
                        record(MODULE + "/T:Effects On=" + v);
                        changed();
                    }
                });
        onButton = onB;
        screenButton = AlcSubControls.toggle("Only on My Screen",
                "You see the effects; Spout, Syphon, NDI, the replay buffer and recordings get the drawing without them", onlyScreen,
                new AlcSubControls.Setter() {

                    public void set(int v) {
                        setOnlyScreen(v == 1);
                    }
                });
        col.add(row(onB, screenButton));
        col.add(note);
        // presets
        col.add(title("Presets"));
        presetBox = new javax.swing.JComboBox();
        presetBox.setToolTipText("Pick a look - it glides there over the Morph time");
        refreshPresetBox();
        presetBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (!fillingBox && presetBox.getSelectedItem() != null) {
                    loadPreset((String) presetBox.getSelectedItem());
                }
            }
        });
        JButton saveB = new JButton("Save As...");
        saveB.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                String n = javax.swing.JOptionPane.showInputDialog(d, "Name for this look:", current.length() > 0 ? current : "My Look");
                if (n != null && n.trim().length() > 0) {
                    n = n.trim().replace('|', '/');
                    savePreset(n);
                    current = n;
                    PREFS.put("preset", n);
                    refreshPresetBox();
                }
            }
        });
        JButton delB = new JButton("Delete");
        delB.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                Object sel = presetBox.getSelectedItem();
                if (sel != null && javax.swing.JOptionPane.showConfirmDialog(d, "Delete the preset \"" + sel + "\"?", "Delete preset",
                        javax.swing.JOptionPane.OK_CANCEL_OPTION) == javax.swing.JOptionPane.OK_OPTION) {
                    deletePreset((String) sel);
                    refreshPresetBox();
                }
            }
        });
        JPanel pr = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        pr.add(presetBox);
        pr.add(saveB);
        pr.add(delB);
        col.add(pr);
        // quick buttons for MIDI pads: Look 1..8 are the first eight presets
        JPanel pads = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
        for (int i = 0; i < 8; i++) {
            final int slot = i;
            AlcSubButton b = new AlcSubButton("Look " + (i + 1), null);
            b.setToolTipText("Go to preset " + (i + 1) + " in the list");
            b.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    java.util.List<String> names = presetNames();
                    if (slot < names.size()) {
                        loadPreset(names.get(slot));
                    }
                }
            });
            pads.add(b);
            AlcMidiMap.get().register(MODULE, b);
        }
        col.add(pads);
        AlcSubButton prevB = new AlcSubButton("Previous Look", null);
        prevB.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                step(-1);
            }
        });
        AlcSubButton nextB = new AlcSubButton("Next Look", null);
        nextB.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                step(1);
            }
        });
        col.add(row(prevB, nextB, sliderRaw("Morph", "How long a preset takes to glide in (0 = jump)", 0, 100, morph, new Set() {

            public void set(int v) {
                morph = v;
            }
        })));
        col.add(title("Feedback"));
        col.add(row(slider("Trails", "How long the picture lingers - 0 is off", 0, 100, trails, new Set() {

            public void set(int v) {
                trails = v;
            }
        }), slider("Zoom", "Trails grow outwards (right) or shrink inwards (left)", -50, 50, zoom, new Set() {

            public void set(int v) {
                zoom = v;
            }
        }), slider("Spin", "Trails turn clockwise (right) or anticlockwise (left)", -50, 50, spin, new Set() {

            public void set(int v) {
                spin = v;
            }
        })));
        col.add(row(slider("Drift X", "Trails slide sideways", -50, 50, driftX, new Set() {

            public void set(int v) {
                driftX = v;
            }
        }), slider("Drift Y", "Trails slide up (left) or down (right)", -50, 50, driftY, new Set() {

            public void set(int v) {
                driftY = v;
            }
        }), slider("Hue Shift", "Trails change colour as they fade", 0, 100, hue, new Set() {

            public void set(int v) {
                hue = v;
            }
        })));
        col.add(title("Glow and blur"));
        col.add(row(slider("Glow", "Light bleeding round bright strokes", 0, 100, glow, new Set() {

            public void set(int v) {
                glow = v;
            }
        }), slider("Glow Size", "How far the glow spreads", 0, 100, glowSize, new Set() {

            public void set(int v) {
                glowSize = v;
            }
        }), slider("Blur", "Soften the whole picture", 0, 100, blur, new Set() {

            public void set(int v) {
                blur = v;
            }
        })));
        col.add(title("Shape and colour"));
        col.add(row(slider("Kaleidoscope", "Mirror the picture into slices round the centre (more = more slices)", 0, 100, kaleido, new Set() {

            public void set(int v) {
                kaleido = v;
            }
        }), slider("Kaleido Spin", "Turn the kaleidoscope either way", -50, 50, kaleidoSpin, new Set() {

            public void set(int v) {
                kaleidoSpin = v;
            }
        }), slider("RGB Split", "Red and blue pulled apart (kicks pull further)", 0, 100, split, new Set() {

            public void set(int v) {
                split = v;
            }
        })));
        col.add(row(slider("Pixelate", "Big square pixels", 0, 100, pixel, new Set() {

            public void set(int v) {
                pixel = v;
            }
        }), slider("Edge Glow", "Bright outlines round every stroke", 0, 100, edges, new Set() {

            public void set(int v) {
                edges = v;
            }
        }), slider("Strobe", "A white flash on every kick", 0, 100, strobe, new Set() {

            public void set(int v) {
                strobe = v;
            }
        })));
        col.add(title("Stroke light (Metal, Glass and Travel strokes; on even with the effects off)"));
        col.add(row(slider("Light", "Where the light comes from, in degrees (0 from the right, 90 from below, 315 top right)", 0, 359, light, new Set() {

            public void set(int v) {
                light = v;
            }
        }), slider("Light Moves", "How much the music swings the light round", 0, 100, lightMove, new Set() {

            public void set(int v) {
                lightMove = v;
            }
        }), slider("Shine", "How sharp and bright the chrome highlight is", 0, 100, shine, new Set() {

            public void set(int v) {
                shine = v;
            }
        })));
        col.add(row(slider("Bend", "How strongly glass bends what's behind it", 0, 100, bend, new Set() {

            public void set(int v) {
                bend = v;
            }
        }), slider("Ripple", "How much glass ripples on the kick", 0, 100, ripple, new Set() {

            public void set(int v) {
                ripple = v;
            }
        })));
        col.add(row(slider("Travel Speed", "Pulses per beat, in percent (100: one pulse runs along each stroke every beat)", 25, 400, travelSpeed, new Set() {

            public void set(int v) {
                travelSpeed = v;
            }
        }), slider("Travel Width", "How long the pulse is, in percent of the stroke", 2, 100, travelWidth, new Set() {

            public void set(int v) {
                travelWidth = v;
            }
        })));
        col.add(row(slider("Film", "Oil slick: how thick the film is, which shifts its colours", 0, 100, film, new Set() {

            public void set(int v) {
                film = v;
            }
        }), slider("Film Swirl", "Oil slick: how far its colour bands drift (the bass pushes them)", 0, 100, filmSwirl, new Set() {

            public void set(int v) {
                filmSwirl = v;
            }
        })));
        col.add(title("Brushes"));
        final AlcSubToggleButton crispB = AlcSubControls.toggle("Brush Skips Effects",
                "Strokes of the brush in use are drawn on top of the effects, sharp and untouched", isCrisp(currentBrush()),
                new AlcSubControls.Setter() {

                    public void set(int v) {
                        setCrisp(currentBrush(), v == 1);
                    }
                });
        final JLabel crispL = new JLabel();
        col.add(row(crispB));
        col.add(crispL);
        crispRefresh = new Runnable() {

            public void run() {
                String b = currentBrush();
                crispB.setSelected(isCrisp(b));
                java.util.List<String> all = new java.util.ArrayList<String>();
                for (String c : CRISP) {
                    if (c.length() > 0) {
                        all.add(c);
                    }
                }
                crispL.setText("<html><small>Brush in use: " + (b == null ? "-" : b)
                        + (all.isEmpty() ? "" : "<br>Skipping effects: " + join(all).replace("|", ", ")) + "</small></html>");
            }
        };
        crispRefresh.run();
        col.add(title("Music"));
        col.add(row(slider("Pump", "Kicks swell the zoom and the glow", 0, 100, pump, new Set() {

            public void set(int v) {
                pump = v;
            }
        })));
        col.add(Box.createVerticalStrut(6));
        col.add(new JLabel("<html><small>Right-click any control to learn a MIDI knob or button for it.</small></html>"));
        for (Component c : col.getComponents()) {
            if (c instanceof javax.swing.JComponent) {
                ((javax.swing.JComponent) c).setAlignmentX(Component.LEFT_ALIGNMENT);
            }
        }
        JButton close = new JButton("Close");
        close.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                d.setVisible(false);
            }
        });
        JPanel buttons = new JPanel();
        buttons.add(close);
        JPanel root = new JPanel(new BorderLayout());
        root.add(col, BorderLayout.CENTER);
        root.add(buttons, BorderLayout.SOUTH);
        d.setContentPane(root);
        javax.swing.Timer t = new javax.swing.Timer(500, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (!d.isUp()) {
                    return;
                }
                if (crispRefresh != null) {
                    crispRefresh.run();
                }
                note.setText(!AlcGpu.isWanted()
                        ? "<html><small><font color='#e0a050'>Effects need Draw with: Graphics card (Performance window).</font></small></html>"
                        : !AlcGpu.isActive() && AlcGpu.status().contains("not available")
                        ? "<html><small><font color='#e0a050'>The graphics card is not available - effects are off.</font></small></html>"
                        : "<html><small>Effects run on the graphics card." + (AlcFxCost.measured(System.currentTimeMillis())
                        ? "<br>" + AlcFxCost.summary(System.currentTimeMillis()) : "") + "</small></html>");
            }
        });
        t.start();
        d.pack();
        return d;
    }

    private static JLabel title(String s) {
        JLabel l = new JLabel(s);
        l.setFont(l.getFont().deriveFont(java.awt.Font.BOLD));
        l.setBorder(BorderFactory.createEmptyBorder(10, 0, 2, 0));
        return l;
    }

    private static JPanel row(Component... cs) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        for (Component c : cs) {
            p.add(c);
            AlcMidiMap.get().register(MODULE, c);
        }
        return p;
    }

    private static AlcSubSlider slider(String name, String tip, int min, int max, int v, final Set s) {
        AlcSubSlider sl = sliderRaw(name, tip, min, max, v, s);
        String key = KEY_OF.get(name);
        if (key != null) {
            SLIDERS.put(key, sl);
        }
        return sl;
    }

    private static final java.util.Map<String, String> KEY_OF = new java.util.HashMap<String, String>();

    static {
        String[][] k = {{"Trails", "trails"}, {"Zoom", "zoom"}, {"Spin", "spin"}, {"Drift X", "driftX"}, {"Drift Y", "driftY"},
            {"Hue Shift", "hue"}, {"Glow", "glow"}, {"Glow Size", "glowSize"}, {"Blur", "blur"}, {"Kaleidoscope", "kaleido"},
            {"Kaleido Spin", "kaleidoSpin"}, {"RGB Split", "split"}, {"Pixelate", "pixel"}, {"Edge Glow", "edges"},
            {"Strobe", "strobe"}, {"Pump", "pump"},
            {"Light", "light"}, {"Light Moves", "lightMove"}, {"Shine", "shine"}, {"Bend", "bend"}, {"Ripple", "ripple"},
            {"Travel Speed", "travelSpeed"}, {"Travel Width", "travelWidth"}, {"Film", "film"}, {"Film Swirl", "filmSwirl"}};
        for (String[] e : k) {
            KEY_OF.put(e[0], e[1]);
        }
    }

    private static AlcSubSlider sliderRaw(String name, String tip, int min, int max, int v, final Set s) {
        final String songName = name;
        return AlcSubControls.slider(name, tip, min, max, v, new AlcSubControls.Setter() {

            public void set(int val) {
                s.set(val);
                if (KEY_OF.containsKey(songName)) {
                    record(MODULE + "/S:" + songName + "=" + val);
                }
                changed();
            }
        });
    }
}
