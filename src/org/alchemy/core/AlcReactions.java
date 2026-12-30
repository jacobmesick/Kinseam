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
import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.awt.geom.PathIterator;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Random;
import java.util.prefs.Preferences;

/**
 * Kinseam: audio reactions every brush can use (Audio panel > This Brush > Reactions).
 *
 * Once a frame, after the brushes have moved their strokes, each stroke of a brush with
 * reactions turned on is moved and coloured on top of whatever its brush drew: it swells,
 * ripples, jumps, spins, shakes, bursts outward, wobbles, drifts, glows, shifts hue, fades
 * and twinkles with the music. Each reaction has an amount and a band it listens to.
 * A brush's strokes follow its current settings, or (Keep per stroke) keep the settings
 * they were drawn with.
 */
final class AlcReactions {

    static final String[] NAMES = {"Swell", "Ripple", "Jump", "Spin", "Shake", "Burst",
        "Wobble", "Drift", "Glow", "Hue Shift", "Fade", "Twinkle"};
    static final String[] TIPS = {
        "The strokes grow with the music",
        "The sound wave ripples along the strokes",
        "The strokes hop to a new place on each hit",
        "The strokes turn, faster when it's loud",
        "The strokes tremble with the music",
        "The strokes are pushed out from the middle of the canvas",
        "The strokes bend and wave like jelly",
        "The strokes float around, faster when it's loud",
        "The strokes brighten with the music",
        "The strokes travel round the colour wheel, faster when it's loud",
        "The strokes fade when it's quiet and come back with the music",
        "Some strokes flash on each hit"};
    static final int SWELL = 0, RIPPLE = 1, JUMP = 2, SPIN = 3, SHAKE = 4, BURST = 5,
            WOBBLE = 6, DRIFT = 7, GLOW = 8, HUE = 9, FADE = 10, TWINKLE = 11, N = 12;

    private static final Preferences ROOT = Preferences.userRoot().node("org/alchemy/reactions");
    private static final AlcReactions INSTANCE = new AlcReactions();

    static AlcReactions get() {
        return INSTANCE;
    }

    // ------------------------------------------------------------ settings, one set per brush

    static final class Settings {

        final int[] amount = new int[N];
        final int[] band = new int[N];
        boolean keep;

        boolean any() {
            for (int a : amount) {
                if (a > 0) {
                    return true;
                }
            }
            return false;
        }

        Settings copy() {
            Settings c = new Settings();
            System.arraycopy(amount, 0, c.amount, 0, N);
            System.arraycopy(band, 0, c.band, 0, N);
            c.keep = keep;
            return c;
        }
    }

    /** The controls for one brush's reactions: hidden in the Brushes panel, shown in the Audio panel */
    static final class Controls {

        final AlcSubSlider[] amount = new AlcSubSlider[N];
        final AlcSubComboBox[] band = new AlcSubComboBox[N];
        AlcSubToggleButton keep;
    }

    private final Map<String, Settings> settings = new HashMap<String, Settings>();
    private final Map<String, Controls> controls = new HashMap<String, Controls>();
    /** Something has reactions on - when nothing does, the frame step costs nothing */
    private volatile boolean anyOn;
    /** Keeps the frame clock ticking while reactions are on (the work is done in frame()) */
    private AlcClockTimer keepAwake;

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

    private static String nodeName(String brush) {
        String n = brush.replace('/', ' ');
        return n.length() > 60 ? n.substring(0, 60) : n;
    }

    synchronized Settings of(String brush) {
        if (brush == null) {
            return null;
        }
        Settings s = settings.get(brush);
        if (s == null) {
            s = new Settings();
            Preferences p = ROOT.node(nodeName(brush));
            for (int i = 0; i < N; i++) {
                s.amount[i] = Math.max(0, Math.min(100, p.getInt("a" + i, 0)));
                s.band[i] = Math.max(0, Math.min(AlcMusic.LISTEN.length - 1, p.getInt("b" + i, 0)));
            }
            s.keep = p.getBoolean("keep", false);
            settings.put(brush, s);
            if (s.any()) {
                anyOn = true;
                awake(true);
            }
        }
        return s;
    }

    /** The (hidden) controls for a brush, made the first time they are needed */
    synchronized Controls controls(final String brush) {
        Controls c = controls.get(brush);
        if (c != null) {
            return c;
        }
        c = new Controls();
        final Settings s = of(brush);
        final Preferences p = ROOT.node(nodeName(brush));
        String module = "Reactions " + brush;
        for (int i = 0; i < N; i++) {
            final int idx = i;
            final AlcSubSlider sl = new AlcSubSlider(NAMES[i], 0, 100, s.amount[i]);
            sl.setToolTipText(TIPS[i]);
            sl.addChangeListener(new javax.swing.event.ChangeListener() {

                public void stateChanged(javax.swing.event.ChangeEvent e) {
                    s.amount[idx] = sl.getValue();
                    p.putInt("a" + idx, sl.getValue());
                    changed();
                }
            });
            c.amount[i] = sl;
            final AlcSubComboBox b = new AlcSubComboBox(NAMES[i] + " band");
            for (String l : AlcMusic.LISTEN) {
                b.addItem(l);
            }
            b.setSelectedIndex(s.band[i]);
            b.setToolTipText("What " + NAMES[i] + " listens to: Beat = bass and kicks together");
            b.addActionListener(new java.awt.event.ActionListener() {

                public void actionPerformed(java.awt.event.ActionEvent e) {
                    if (b.getSelectedIndex() >= 0) {
                        s.band[idx] = b.getSelectedIndex();
                        p.putInt("b" + idx, b.getSelectedIndex());
                        changed();
                    }
                }
            });
            c.band[i] = b;
            AlcMidiMap.get().register(module, sl);
        }
        final AlcSubToggleButton keep = new AlcSubToggleButton("Keep per stroke", null);
        keep.setSelected(s.keep);
        keep.setToolTipText("On: each stroke keeps the reactions it was drawn with. Off: all of this brush's strokes follow the settings now");
        keep.addActionListener(new java.awt.event.ActionListener() {

            public void actionPerformed(java.awt.event.ActionEvent e) {
                s.keep = keep.isSelected();
                p.putBoolean("keep", s.keep);
                if (s.keep) {
                    snapshotAll(brush, s);
                }
                changed();
            }
        });
        AlcMidiMap.get().register(module, keep);
        c.keep = keep;
        controls.put(brush, c);
        return c;
    }

    /** Kinseam sets: read every brush's reactions again after a set was opened */
    synchronized void reload() {
        for (Map.Entry<String, Settings> en : settings.entrySet()) {
            Preferences p = ROOT.node(nodeName(en.getKey()));
            Settings s = en.getValue();
            Controls c = controls.get(en.getKey());
            for (int i = 0; i < N; i++) {
                int a = Math.max(0, Math.min(100, p.getInt("a" + i, 0)));
                int b = Math.max(0, Math.min(AlcMusic.LISTEN.length - 1, p.getInt("b" + i, 0)));
                s.amount[i] = a;
                s.band[i] = b;
                if (c != null) {
                    c.amount[i].setValue(a);
                    c.band[i].setSelectedIndex(b);
                }
            }
            s.keep = p.getBoolean("keep", false);
            if (c != null && c.keep != null) {
                c.keep.setSelected(s.keep);
            }
        }
        changed();
    }

    private synchronized void changed() {
        boolean on = false;
        for (Settings s : settings.values()) {
            if (s.any()) {
                on = true;
                break;
            }
        }
        for (St st : states.values()) {
            if (st.snap != null && st.snap.any()) {
                on = true;
                break;
            }
        }
        anyOn = on;
        awake(true);   // runs at least until the strokes are put back at rest
        AlcWindowMemory.flushSoon();
    }

    // ------------------------------------------------------------ the strokes

    private static final class St {

        GeneralPath base, lastPath;
        Color baseColor;
        int baseAlpha;
        Color lastColor;
        int lastAlpha;
        int lastChanges;        // the shape's change count after our last touch
        float cx, cy;
        final float seed;
        Settings snap;          // Keep per stroke: the reactions it was drawn with
        float jx, jy, tx, ty;   // jump
        float spin, drift, hue, twinkle;
        boolean modified;
        GeneralPath next;       // worked out this frame
        Pose pose;
        Color nextColor;
        int nextAlpha;

        St(float seed) {
            this.seed = seed;
        }
    }
    private final IdentityHashMap<AlcShape, St> states = new IdentityHashMap<AlcShape, St>();
    private final IdentityHashMap<AlcShape, Boolean> known = new IdentityHashMap<AlcShape, Boolean>();
    /** the canvas's set at the last look: the same one again means nothing new */
    private IdentityHashMap<AlcShape, Boolean> seen;
    private final IdentityHashMap<AlcShape, Boolean> frozen = new IdentityHashMap<AlcShape, Boolean>();
    /** Strokes that appeared while the pen is down: still being drawn, left alone until it lifts */
    private final IdentityHashMap<AlcShape, Boolean> drawing = new IdentityHashMap<AlcShape, Boolean>();
    private final Random random = new Random();
    private String lastBrush;
    private long lastFrame;
    private int lastKick = -1, lastSnare = -1, lastHat = -1;
    private float[] wave;
    private float wavePeak = 1f, phase;
    private boolean listening;

    private AlcReactions() {
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                // Freeze: every stroke stays as it looks now and stops reacting
                synchronized (AlcReactions.this) {
                    for (AlcShape s : states.keySet()) {
                        frozen.put(s, Boolean.TRUE);
                    }
                    states.clear();
                }
            }
        });
    }

    /** The stroke's outline without the reactions (for saving the canvas), or its outline */
    synchronized GeneralPath restingPath(AlcShape s) {
        St st = states.get(s);
        return st != null && st.modified && s.getPath() == st.lastPath ? st.base : s.getPath();
    }

    private void snapshotAll(String brush, Settings s) {
        for (Map.Entry<AlcShape, St> e : states.entrySet()) {
            if (brush.equals(e.getKey().brush)) {
                e.getValue().snap = s.copy();
            }
        }
    }

    /** Once a frame, after the brushes' own animation (AlcFrameClock) */
    synchronized void frame(long now) {
        AlcCanvas c = Alchemy.canvas;
        if (c == null || Alchemy.plugins == null) {
            return;
        }
        float dt = lastFrame == 0 ? 0.016f : Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        String brush = Alchemy.plugins.creates[Alchemy.plugins.currentCreate].getName();
        // 1. strokes a brush put straight onto the canvas have no name yet: they are the current brush's
        if (!brush.equals(lastBrush)) {
            for (AlcShape s : c.shapes) {
                known.put(s, Boolean.TRUE);
            }
            lastBrush = brush;
        }
        Settings current = of(brush);
        if (!anyOn && states.isEmpty() && !current.keep) {
            seen = null;
            if (known.size() > c.shapes.size() * 2 + 500) {
                known.clear();
            }
            for (AlcShape s : c.shapes) {
                if (known.put(s, Boolean.TRUE) == null && s.brush == null) {
                    s.brush = brush;
                }
            }
            awake(false);
            return;
        }
        if (!listening) {
            AlcAudio.get().use();
            listening = true;
        }
        IdentityHashMap<AlcShape, Boolean> onCanvas = AlcStrokeRecorder.settled(c);
        boolean penDown = c.isPenDown();
        if (!penDown) {
            drawing.clear();
        }
        for (AlcShape s : onCanvas == seen ? java.util.Collections.<AlcShape>emptyList() : c.shapes) {
            if (known.put(s, Boolean.TRUE) == null) {
                if (s.brush == null) {
                    s.brush = brush;
                }
                if (penDown) {
                    drawing.put(s, Boolean.TRUE);   // a brush still adding to it: hands off till the pen lifts
                }
            }
        }
        seen = onCanvas;
        if (known.size() > onCanvas.size() * 2 + 500) {
            known.keySet().retainAll(onCanvas.keySet());
            frozen.keySet().retainAll(onCanvas.keySet());
        }
        states.keySet().retainAll(onCanvas.keySet());

        // 2. the music this frame
        AlcAudio a = AlcAudio.get();
        float[] drive = new float[AlcMusic.LISTEN.length];
        boolean[] hit = new boolean[AlcMusic.LISTEN.length];
        float kickP = pulse(a.msSinceBeat(), 140), snareP = pulse(a.msSinceSnare(), 140), hatP = pulse(a.msSinceHat(), 90);
        drive[0] = Math.min(1f, (1.5f * a.getBass() + 1.2f * kickP) / 2.7f);
        drive[1] = a.getLevel();
        drive[2] = a.getBass();
        drive[3] = kickP;
        drive[4] = snareP;
        drive[5] = hatP;
        drive[6] = a.getHigh();
        drive[AlcMusic.BRIGHTNESS] = a.getBrightness();
        drive[AlcMusic.CHANGE] = a.getFlux();
        int k = a.getKickCount(), sn = a.getSnareCount(), h = a.getHatCount();
        boolean kHit = lastKick >= 0 && k != lastKick, sHit = lastSnare >= 0 && sn != lastSnare, hHit = lastHat >= 0 && h != lastHat;
        lastKick = k;
        lastSnare = sn;
        lastHat = h;
        hit[0] = hit[1] = hit[2] = hit[3] = hit[6] = hit[AlcMusic.BRIGHTNESS] = hit[AlcMusic.CHANGE] = kHit;
        hit[4] = sHit;
        hit[5] = hHit;
        wave = a.getWaveform(wave);
        if (wave == null) {
            wave = new float[0];
        }
        wavePeak = 0.0001f;
        for (float v : wave) {
            wavePeak = Math.max(wavePeak, Math.abs(v));
        }
        phase += (0.25f + 1.5f * a.getLevel()) * dt * 30f;
        float midX = c.getWidth() / 2f, midY = c.getHeight() / 2f;

        // 3. each stroke
        final ArrayList<St> work = new ArrayList<St>();
        final ArrayList<AlcShape> workShapes = new ArrayList<AlcShape>();
        boolean changedAny = false;
        for (AlcShape s : c.shapes) {
            if (s.brush == null || s.getPath() == null || frozen.containsKey(s) || drawing.containsKey(s)) {
                continue;
            }
            Settings live = of(s.brush);
            St st = states.get(s);
            if (st == null) {
                if (!live.any() && !live.keep) {
                    continue;
                }
                st = new St(random.nextFloat() * 6.283f);
                st.base = s.getPath();
                st.lastPath = s.getPath();
                st.baseColor = s.getColor();
                st.baseAlpha = s.getAlpha();
                st.lastColor = s.getColor();
                st.lastAlpha = s.getAlpha();
                st.lastChanges = s.ownChanges();
                centre(st);
                if (live.keep) {
                    st.snap = live.copy();
                }
                states.put(s, st);
            }
            Settings set = live.keep && st.snap != null ? st.snap : live;
            // the brush moved or recoloured it itself: that is the new resting look
            if (s.ownChanges() != st.lastChanges) {
                boolean colourMoved = s.getColor() != st.lastColor || s.getAlpha() != st.lastAlpha;
                if (s.getPath() != st.lastPath || !colourMoved) {
                    // a new outline, or points added to the same one in place
                    st.base = s.getPath();
                    st.lastPath = s.getPath();
                    centre(st);
                }
                if (colourMoved) {
                    st.baseColor = s.getColor();
                    st.baseAlpha = s.getAlpha();
                    st.lastColor = s.getColor();
                    st.lastAlpha = s.getAlpha();
                }
                st.lastChanges = s.ownChanges();
            }
            if (!set.any()) {
                if (st.modified) {
                    restore(s, st);
                    changedAny = true;
                }
                continue;
            }
            if (compute(s, st, set, drive, hit, dt, midX, midY)) {
                work.add(st);
                workShapes.add(s);
            } else if (st.modified) {
                restore(s, st);
                changedAny = true;
            }
        }
        // the outlines are worked out on several cores, then handed over here
        final St[] ws = work.toArray(new St[0]);
        AlcParallel.forEach(ws.length, new java.util.function.IntConsumer() {

            public void accept(int i) {
                ws[i].next = shape(ws[i]);
            }
        });
        for (int i = 0; i < ws.length; i++) {
            St st = ws[i];
            AlcShape s = workShapes.get(i);
            s.setPath(st.next);
            st.lastPath = st.next;
            if (st.nextColor != null) {
                s.setAlpha(st.nextAlpha);
                s.setColor(st.nextColor);
            }
            st.lastColor = s.getColor();
            st.lastAlpha = s.getAlpha();
            st.lastChanges = s.ownChanges();
            st.modified = true;
            st.next = null;
            changedAny = true;
        }
        if (changedAny) {
            c.requestRedraw();
        }
        if (!anyOn) {
            boolean resting = true;
            for (St st : states.values()) {
                if (st.modified) {
                    resting = false;
                    break;
                }
            }
            if (resting && !current.keep) {
                states.clear();
                awake(false);
            }
        }
    }

    private static float pulse(long ms, double decay) {
        return ms > 2000 ? 0 : (float) Math.exp(-ms / decay);
    }

    private static void centre(St st) {
        Rectangle2D b = st.base.getBounds2D();
        st.cx = (float) b.getCenterX();
        st.cy = (float) b.getCenterY();
    }

    private void restore(AlcShape s, St st) {
        s.setPath(st.base);
        st.lastPath = st.base;
        if (st.baseColor != null) {
            s.setAlpha(st.baseAlpha);
            s.setColor(st.baseColor);
        }
        st.lastColor = s.getColor();
        st.lastAlpha = s.getAlpha();
        st.lastChanges = s.ownChanges();
        st.modified = false;
    }

    // what each stroke does this frame (set in compute, used by shape)
    private static final class Pose {

        float scale = 1, rot, tx, ty, ripple, wobble, phase, peak;
        float[] wave;
    }

    /** @return false if the stroke rests this frame (nothing to do) */
    private boolean compute(AlcShape s, St st, Settings set, float[] drive, boolean[] hit, float dt, float midX, float midY) {
        Pose p = new Pose();
        boolean moved = false;
        float[] amt = new float[N];
        float[] d = new float[N];
        boolean[] h = new boolean[N];
        for (int i = 0; i < N; i++) {
            amt[i] = set.amount[i] / 100f;
            d[i] = drive[set.band[i]];
            h[i] = hit[set.band[i]];
        }
        if (amt[SWELL] > 0) {
            p.scale = 1f + amt[SWELL] * 0.8f * d[SWELL];
            moved |= p.scale != 1f;
        }
        if (amt[RIPPLE] > 0) {
            p.ripple = amt[RIPPLE] * 30f * d[RIPPLE];
            moved |= p.ripple > 0.05f;
        }
        if (amt[JUMP] > 0) {
            if (h[JUMP]) {
                float r = amt[JUMP] * 90f;
                st.tx = (random.nextFloat() * 2 - 1) * r;
                st.ty = (random.nextFloat() * 2 - 1) * r;
            }
        } else {
            st.tx = st.ty = 0;
        }
        float e = Math.min(1f, dt * 14f);
        st.jx += (st.tx - st.jx) * e;
        st.jy += (st.ty - st.jy) * e;
        p.tx += st.jx;
        p.ty += st.jy;
        moved |= Math.abs(st.jx) > 0.05f || Math.abs(st.jy) > 0.05f;
        if (amt[SPIN] > 0) {
            float dir = st.seed > 3.14f ? 1f : -1f;
            st.spin += dt * amt[SPIN] * 4f * (0.15f + d[SPIN]) * dir;
        } else {
            st.spin *= Math.max(0f, 1f - dt * 6f);   // settle back
        }
        p.rot = st.spin;
        moved |= Math.abs(st.spin) > 0.0005f;
        if (amt[SHAKE] > 0 && d[SHAKE] > 0.01f) {
            float r = amt[SHAKE] * 14f * d[SHAKE];
            p.tx += (random.nextFloat() * 2 - 1) * r;
            p.ty += (random.nextFloat() * 2 - 1) * r;
            moved = true;
        }
        if (amt[BURST] > 0 && d[BURST] > 0.01f) {
            float vx = st.cx - midX, vy = st.cy - midY;
            float len = (float) Math.hypot(vx, vy);
            if (len < 1) {
                vx = (float) Math.cos(st.seed);
                vy = (float) Math.sin(st.seed);
                len = 1;
            }
            float push = amt[BURST] * 90f * d[BURST];
            p.tx += vx / len * push;
            p.ty += vy / len * push;
            moved = true;
        }
        if (amt[WOBBLE] > 0) {
            p.wobble = amt[WOBBLE] * 18f * d[WOBBLE];
            moved |= p.wobble > 0.05f;
        }
        if (amt[DRIFT] > 0) {
            st.drift += dt * (0.3f + 1.5f * d[DRIFT]);
            float r = amt[DRIFT] * 60f;
            p.tx += r * (float) Math.sin(st.drift + st.seed);
            p.ty += r * (float) Math.cos(st.drift * 0.8f + st.seed * 1.3f);
            moved = true;
        }
        p.phase = phase + st.seed;
        p.wave = wave;
        p.peak = wavePeak;
        // colour
        boolean coloured = false;
        float lighten = 0, hueTurn = 0, alphaMul = 1;
        if (amt[GLOW] > 0) {
            lighten = Math.max(lighten, amt[GLOW] * d[GLOW]);
        }
        if (amt[HUE] > 0) {
            st.hue = (st.hue + dt * amt[HUE] * (0.05f + 0.6f * d[HUE])) % 1f;
            hueTurn = st.hue;
        } else {
            st.hue = 0;
        }
        if (amt[FADE] > 0) {
            alphaMul = 1f - amt[FADE] * 0.9f * (1f - d[FADE]);
        }
        if (amt[TWINKLE] > 0 && h[TWINKLE] && random.nextFloat() < amt[TWINKLE] * 0.6f) {
            st.twinkle = 1f;
        }
        st.twinkle *= (float) Math.exp(-dt / 0.15f);
        if (st.twinkle > 0.01f) {
            lighten = Math.max(lighten, st.twinkle);
        }
        st.nextColor = null;
        if (st.baseColor != null && (lighten > 0.003f || hueTurn != 0 || alphaMul < 0.999f)) {
            Color b = st.baseColor;
            int r = b.getRed(), g = b.getGreen(), bl = b.getBlue();
            if (hueTurn != 0) {
                float[] hsb = Color.RGBtoHSB(r, g, bl, null);
                int rgb = Color.HSBtoRGB((hsb[0] + hueTurn) % 1f, hsb[1], hsb[2]);
                r = rgb >> 16 & 0xFF;
                g = rgb >> 8 & 0xFF;
                bl = rgb & 0xFF;
            }
            if (lighten > 0) {
                float l = Math.min(1f, lighten);
                r += Math.round((255 - r) * l);
                g += Math.round((255 - g) * l);
                bl += Math.round((255 - bl) * l);
            }
            st.nextColor = new Color(r, g, bl);
            st.nextAlpha = Math.max(0, Math.min(255, Math.round(st.baseAlpha * alphaMul)));
            coloured = true;
        }
        st.pose = p;
        return moved || coloured;
    }

    private GeneralPath shape(St st) {
        Pose p = st.pose;
        st.pose = null;
        if (p == null) {
            return st.base;
        }
        AffineTransform at = new AffineTransform();
        at.translate(st.cx + p.tx, st.cy + p.ty);
        if (p.rot != 0) {
            at.rotate(p.rot);
        }
        if (p.scale != 1f) {
            at.scale(p.scale, p.scale);
        }
        at.translate(-st.cx, -st.cy);
        if (p.ripple <= 0.05f && p.wobble <= 0.05f) {
            if (at.isIdentity()) {
                return st.base;
            }
            GeneralPath out = new GeneralPath(st.base);
            out.transform(at);
            return out;
        }
        // ripple (across the line, shaped by the sound wave) and wobble (a soft wave field), then the rest
        GeneralPath out = new GeneralPath(st.base.getWindingRule());
        float[] pt = new float[6];
        float px = Float.NaN, py = 0;
        int i = 0;
        float[] w = p.wave;
        int n = w == null ? 0 : w.length;
        for (PathIterator it = st.base.getPathIterator(null); !it.isDone(); it.next()) {
            int type = it.currentSegment(pt);
            int count = type == PathIterator.SEG_CUBICTO ? 3 : type == PathIterator.SEG_QUADTO ? 2 : type == PathIterator.SEG_CLOSE ? 0 : 1;
            for (int k = 0; k < count; k++) {
                float x = pt[k * 2], y = pt[k * 2 + 1];
                float ox = 0, oy = 0;
                if (p.ripple > 0.05f) {
                    float nx = 0, ny = 0;
                    if (!Float.isNaN(px)) {
                        float dx = x - px, dy = y - py;
                        float len = (float) Math.hypot(dx, dy);
                        if (len > 0.001f) {
                            nx = -dy / len;
                            ny = dx / len;
                        }
                    }
                    float wv = n > 0 ? w[(i * 7) % n] / p.peak : 0;
                    float off = p.ripple * (0.6f * wv + 0.4f * (float) Math.sin(i * 0.35f + p.phase));
                    ox += nx * off;
                    oy += ny * off;
                }
                if (p.wobble > 0.05f) {
                    ox += p.wobble * (float) Math.sin(y * 0.021f + p.phase * 0.7f);
                    oy += p.wobble * (float) Math.cos(x * 0.019f + p.phase * 0.6f);
                }
                px = x;
                py = y;
                pt[k * 2] = x + ox;
                pt[k * 2 + 1] = y + oy;
                i++;
            }
            switch (type) {
                case PathIterator.SEG_MOVETO: out.moveTo(pt[0], pt[1]); break;
                case PathIterator.SEG_LINETO: out.lineTo(pt[0], pt[1]); break;
                case PathIterator.SEG_QUADTO: out.quadTo(pt[0], pt[1], pt[2], pt[3]); break;
                case PathIterator.SEG_CUBICTO: out.curveTo(pt[0], pt[1], pt[2], pt[3], pt[4], pt[5]); break;
                default: out.closePath();
            }
        }
        if (!at.isIdentity()) {
            out.transform(at);
        }
        return out;
    }
}
