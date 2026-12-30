/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Component;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.prefs.Preferences;

/**
 * Kinseam modulation: any brush slider can be moved by the music (right-click it,
 * Modulate...). A source (Bass, Bright, a tempo wave...) pushes the slider away from your
 * own setting - its home - by up to Depth of its range, smoothed. Drag the slider, turn a
 * MIDI knob, load a preset or play a song and you move the home; the music keeps moving
 * around it.
 * <p>
 * Brushes read their sliders, so the slider itself moves (that is how every brush gets
 * modulation without changes). A gold tick on the slider shows the home. The moves are
 * not recorded into Songs and not saved into presets (presets keep the home).
 * <p>
 * Runs once a frame on the Swing thread, before the brushes take their step
 * ({@link AlcFrameClock}); with nothing modulated it costs nothing.
 */
public final class AlcModulation {

    /** Tempo waves, after the music sources: smooth rises and falls locked to the beat grid */
    static final String[] WAVES = {"Wave 1 beat", "Wave 1 bar", "Wave 4 bars", "Wave 16 bars"};
    private static final int[] WAVE_BARS = {0, 1, 4, 16};

    /** Made after the constants above: the constructor reads saved bindings, which needs them */
    private static final AlcModulation INSTANCE = new AlcModulation();

    public static AlcModulation get() {
        return INSTANCE;
    }

    /** Every source, by name: the music sources (AlcMusic.LISTEN), then the waves */
    static String[] sources() {
        String[] s = new String[AlcMusic.LISTEN.length + WAVES.length];
        System.arraycopy(AlcMusic.LISTEN, 0, s, 0, AlcMusic.LISTEN.length);
        System.arraycopy(WAVES, 0, s, AlcMusic.LISTEN.length, WAVES.length);
        return s;
    }

    static String describe(String source) {
        int i = indexOf(source);
        if (i < 0) {
            return "";
        }
        if (i < AlcMusic.LISTEN.length) {
            return AlcMusic.describe(i);
        }
        int w = i - AlcMusic.LISTEN.length;
        return w == 0 ? "Rises and falls once every beat, on the tempo clock"
                : "Rises and falls once every " + (WAVE_BARS[w] == 1 ? "bar" : WAVE_BARS[w] + " bars") + ", on the tempo clock";
    }

    private static int indexOf(String source) {
        String[] s = sources();
        for (int i = 0; i < s.length; i++) {
            if (s[i].equals(source)) {
                return i;
            }
        }
        return -1;
    }

    /** One modulated slider */
    static final class Binding {

        /** Source name (kept by name, so new sources never shift old bindings) */
        String source;
        /** -100..100: how far the music pushes, as a share of the slider's range (negative = down) */
        int depth;
        /** 0..100: 0 follows instantly, 100 takes about half a second */
        int smooth;
        // live state
        float env;
        int home;
        boolean haveHome;
        int written = Integer.MIN_VALUE;

        Binding(String source, int depth, int smooth) {
            this.source = source;
            this.depth = depth;
            this.smooth = smooth;
        }
    }

    private final Preferences prefs = Preferences.userRoot().node("org/alchemy/modulation");
    private final Map<String, Binding> bindings = new ConcurrentHashMap<String, Binding>();
    private boolean applying = false;
    private long lastFrame = 0;
    // tempo waves: bars counted on the clock
    private long barCount = 0, lastBarMs = -1;
    /** Keeps the frame clock ticking while something is modulated */
    private AlcClockTimer keepAwake;

    private AlcModulation() {
        try {
            for (String key : prefs.keys()) {
                Binding b = parse(prefs.get(key, ""));
                if (b != null) {
                    bindings.put(key, b);
                }
            }
        } catch (Exception ex) {
        }
    }

    // ------------------------------------------------------------ bindings

    /** The binding of a control key ("Brush/Label"), or null */
    Binding get(String key) {
        return bindings.get(key);
    }

    boolean isModulated(String key) {
        return bindings.containsKey(key);
    }

    /** Every modulated key -> "Source depth smooth" (for the MIDI panel and MCP) */
    Map<String, String> describeAll() {
        Map<String, String> m = new java.util.TreeMap<String, String>();
        for (Map.Entry<String, Binding> e : bindings.entrySet()) {
            Binding b = e.getValue();
            m.put(e.getKey(), b.source + ", depth " + b.depth + ", smooth " + b.smooth);
        }
        return m;
    }

    /** Modulate a control (or change how) */
    void set(String key, String source, int depth, int smooth) {
        if (indexOf(source) < 0) {
            throw new IllegalArgumentException("Unknown source " + source);
        }
        Binding b = bindings.get(key);
        if (b == null) {
            b = new Binding(source, depth, smooth);
            bindings.put(key, b);
        } else {
            b.source = source;
        }
        b.depth = clamp(depth, -100, 100);
        b.smooth = clamp(smooth, 0, 100);
        try {
            prefs.put(key, b.source + "|" + b.depth + "|" + b.smooth);
            flush();
        } catch (IllegalArgumentException ex) {
            // a key over 80 characters: modulated now, not remembered
        }
        awake(true);
        ghosts(key, b);
    }

    /** Kinseam sets: the saved bindings were replaced - put the old ones home, start the new ones */
    void reload() {
        Map<String, Binding> fresh = new java.util.LinkedHashMap<String, Binding>();
        try {
            for (String key : prefs.keys()) {
                Binding b = parse(prefs.get(key, ""));
                if (b != null) {
                    fresh.put(key, b);
                }
            }
        } catch (Exception ex) {
        }
        for (String key : new ArrayList<String>(bindings.keySet())) {
            remove(key);
        }
        for (Map.Entry<String, Binding> en : fresh.entrySet()) {
            Binding b = en.getValue();
            set(en.getKey(), b.source, b.depth, b.smooth);
        }
    }

    /** Stop modulating a control: it goes back to its home */
    void remove(String key) {
        Binding b = bindings.remove(key);
        try {
            prefs.remove(key);
        } catch (IllegalArgumentException ex) {
        }
        flush();
        if (b != null && b.haveHome) {
            for (AlcSubSlider s : sliders(key)) {
                write(s, b.home);
                s.setGhost(Integer.MIN_VALUE);
            }
        }
        if (bindings.isEmpty()) {
            awake(false);
        }
    }

    /**
     * The value to keep for a control (presets): its home while it is modulated, otherwise
     * what it shows.
     */
    int homeValue(String key, AlcSubSlider s) {
        Binding b = key == null ? null : bindings.get(key);
        return b != null && b.haveHome && b.written == s.getValue() ? b.home : s.getValue();
    }

    /** true while the music is moving a slider (the change is not the user's) */
    static boolean isApplying() {
        return INSTANCE.applying;
    }

    // ------------------------------------------------------------ the frame step

    /** Once a frame, before the brushes take their step */
    void frame(long now) {
        if (bindings.isEmpty()) {
            return;
        }
        float dt = lastFrame == 0 ? 0.016f : Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        AlcAudio a = AlcAudio.get();
        a.use();
        countBars();
        for (Map.Entry<String, Binding> e : bindings.entrySet()) {
            List<AlcSubSlider> ss = sliders(e.getKey());
            if (ss.isEmpty()) {
                continue;   // brush not loaded yet: its binding waits
            }
            Binding b = e.getValue();
            AlcSubSlider s = ss.get(0);
            int now0 = s.getValue();
            // anything that moved the slider that wasn't us (a drag, MIDI, preset, song,
            // undo, Claude) sets a new home
            if (!b.haveHome || now0 != b.written || s.getValueIsAdjusting()) {
                b.home = now0;
                b.haveHome = true;
                s.setGhost(b.home);
            }
            if (s.getValueIsAdjusting()) {
                b.written = now0;
                continue;   // your hand on it: leave it be
            }
            float target = signal(b.source, a, now);
            float tau = b.smooth * 0.005f;   // 0..0.5 s
            b.env += (target - b.env) * (tau <= 0 ? 1f : (float) (1 - Math.exp(-dt / tau)));
            int range = s.span();
            int v = clamp(Math.round(b.home + b.depth / 100f * range * b.env), Math.min(b.home, s.getMin()), Math.max(b.home, s.getMax()));
            for (AlcSubSlider each : ss) {
                write(each, v);
            }
            b.written = v;
        }
    }

    private void write(AlcSubSlider s, int v) {
        if (s.getValue() == v) {
            return;
        }
        applying = true;
        try {
            s.setValue(v);
        } finally {
            applying = false;
        }
    }

    private static float pulse(long ms, double decay) {
        return ms > 2000 ? 0 : (float) Math.exp(-ms / decay);
    }

    /** A source's value now, 0..1 (the same as Reactions hear it) */
    float signal(String source, AlcAudio a, long now) {
        int i = indexOf(source);
        switch (i) {
            case AlcMusic.BEAT: return Math.min(1f, (1.5f * a.getBass() + 1.2f * pulse(a.msSinceBeat(), 140)) / 2.7f);
            case AlcMusic.LEVEL: return a.getLevel();
            case AlcMusic.BASS: return a.getBass();
            case AlcMusic.KICK: return pulse(a.msSinceBeat(), 140);
            case AlcMusic.SNARE: return pulse(a.msSinceSnare(), 140);
            case AlcMusic.HAT: return pulse(a.msSinceHat(), 90);
            case AlcMusic.HIGHS: return a.getHigh();
            case AlcMusic.BRIGHTNESS: return a.getBrightness();
            case AlcMusic.CHANGE: return a.getFlux();
            default:
                if (i >= AlcMusic.LISTEN.length) {
                    return wave(i - AlcMusic.LISTEN.length);
                }
                return 0;
        }
    }

    /** 0 on the downbeat, 1 halfway through the cycle, back to 0 */
    private float wave(int w) {
        AlcAudioClock c = AlcAudioClock.get();
        double phase;
        if (w == 0) {
            phase = c.msSinceTick(3) / c.periodMs(3);      // a beat (1/4)
        } else {
            double bar = c.msSinceTick(1) / c.periodMs(1);  // within the bar
            int n = WAVE_BARS[w];
            phase = ((barCount % n) + Math.min(1, bar)) / n;
        }
        return (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * phase));
    }

    void countBars() {
        long ms = AlcAudioClock.get().msSinceTick(1);
        if (lastBarMs >= 0 && ms < lastBarMs) {
            barCount++;
        }
        lastBarMs = ms;
    }

    // ------------------------------------------------------------ helpers

    private static List<AlcSubSlider> sliders(String key) {
        List<AlcSubSlider> out = new ArrayList<AlcSubSlider>(1);
        List<Component> l = AlcMidiMap.get().components().get(key);
        if (l != null) {
            for (Component c : l) {
                if (c instanceof AlcSubSlider) {
                    out.add((AlcSubSlider) c);
                }
            }
        }
        return out;
    }

    private void ghosts(String key, Binding b) {
        for (AlcSubSlider s : sliders(key)) {
            if (!b.haveHome) {
                b.home = s.getValue();
                b.haveHome = true;
                b.written = s.getValue();
            }
            s.setGhost(b.home);
        }
    }

    private void awake(boolean on) {
        if (on) {
            if (keepAwake == null) {
                keepAwake = new AlcClockTimer(16, new java.awt.event.ActionListener() {

                    public void actionPerformed(java.awt.event.ActionEvent e) {
                    }
                });
            }
            if (!keepAwake.isRunning()) {
                keepAwake.start();
            }
        } else if (keepAwake != null && keepAwake.isRunning()) {
            keepAwake.stop();
        }
    }

    /** Called once the app is up: start the clock if anything was modulated last time */
    void start() {
        if (!bindings.isEmpty()) {
            awake(true);
        }
    }

    private static Binding parse(String s) {
        String[] p = s.split("\\|");
        if (p.length != 3 || indexOf(p[0]) < 0) {
            return null;
        }
        try {
            return new Binding(p[0], clamp(Integer.parseInt(p[1]), -100, 100), clamp(Integer.parseInt(p[2]), 0, 100));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private void flush() {
        try {
            prefs.flush();
        } catch (Exception ex) {
        }
    }

    private static int clamp(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
}
