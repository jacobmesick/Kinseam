/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.geom.GeneralPath;
import java.awt.geom.PathIterator;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import javax.swing.Timer;

/**
 * Kinseam: music for brushes that draw as you move the pen.
 *
 * A brush keeps one of these and asks it, while drawing, how much the sound should
 * swell the stroke (bass and the last kick), how far to push the line sideways (the live
 * waveform) and whether a new kick has just landed. It also adds the brush's two controls:
 * Music (on / off) and React (how strongly). All of it listens to the shared Audio input.
 */
public final class AlcMusic {

    private final AlcAudio audio = AlcAudio.get();
    private boolean on = true;
    private int react = 50;
    private int lastKick;
    private float[] wave;

    /** The brush this belongs to - only its strokes are moved */
    private final AlcModule owner;
    /** Shapes already on the canvas that are not to be adopted again */
    private final IdentityHashMap<AlcShape, Boolean> known = new IdentityHashMap<AlcShape, Boolean>();
    private boolean wasActive;
    private IdentityHashMap<AlcShape, Boolean> seen;
    /** Finished strokes that dance, with their original outline */
    private final ArrayList<Live> live = new ArrayList<Live>();
    /** undone or cleared strokes: an Undo or a Redo brings every one back moving */
    private final AlcUndone<Live> undone = new AlcUndone<Live>() {

        @Override
        protected AlcShape anchor(Live l) {
            return l.shape;
        }
    };
    private Timer timer;
    private boolean restored = true;
    private float phase;
    private static final int MAX_LIVE = 100000;   // every stroke stays alive to the music; this only stops a runaway

    private static final class Live {

        final AlcShape shape;
        final GeneralPath base;
        final float cx, cy;
        final float seed;

        Live(AlcShape s, GeneralPath original, float seed) {
            shape = s;
            base = original;
            Rectangle b = base.getBounds();
            cx = (float) b.getCenterX();
            cy = (float) b.getCenterY();
            this.seed = seed;
        }

        Live(AlcShape s, float seed) {
            shape = s;
            base = new GeneralPath(s.getPath());
            Rectangle b = base.getBounds();
            cx = (float) b.getCenterX();
            cy = (float) b.getCenterY();
            this.seed = seed;
        }
    }

    public AlcMusic(AlcModule owner) {
        this.owner = owner;
        lastKick = audio.getKickCount();
        synchronized (KEEP_ALL) {
            KEEP_ALL.add(new java.lang.ref.WeakReference<AlcMusic>(this));
        }
    }

    // ------------------------------------------------------------ Kinseam: keep the canvas

    private static final ArrayList<java.lang.ref.WeakReference<AlcMusic>> KEEP_ALL = new ArrayList<java.lang.ref.WeakReference<AlcMusic>>();

    /** Every music mover belonging to a brush on the brush list (not live previews) */
    static ArrayList<AlcMusic> all() {
        ArrayList<AlcMusic> out = new ArrayList<AlcMusic>();
        AlcPlugins pl = Alchemy.plugins;
        synchronized (KEEP_ALL) {
            for (java.util.Iterator<java.lang.ref.WeakReference<AlcMusic>> it = KEEP_ALL.iterator(); it.hasNext();) {
                AlcMusic m = it.next().get();
                if (m == null) {
                    it.remove();
                } else if (m == retired || pl != null && pl.creates != null && java.util.Arrays.asList(pl.creates).contains(m.owner)) {
                    out.add(m);
                }
            }
        }
        return out;
    }

    AlcModule owner() {
        return owner;
    }

    /**
     * Kinseam: another mover (Living Pulse) takes this stroke over. The music lets it go,
     * gives it back its own outline and won't take it again.
     * @return the stroke's outline without the music's swell and ripple, or null if no music was moving it
     */
    public static GeneralPath release(AlcShape s) {
        GeneralPath base = null;
        synchronized (KEEP_ALL) {
            for (java.lang.ref.WeakReference<AlcMusic> r : KEEP_ALL) {
                AlcMusic m = r.get();
                if (m == null) {
                    continue;
                }
                m.known.put(s, Boolean.TRUE);
                for (java.util.Iterator<Live> it = m.live.iterator(); it.hasNext();) {
                    Live l = it.next();
                    if (l.shape == s) {
                        it.remove();
                        base = l.base;
                    }
                }
            }
        }
        if (base != null) {
            s.setPath(new GeneralPath(base));
        }
        return base;
    }

    /** The strokes this brush is moving: shape, original outline, centre and seed each */
    ArrayList<Object[]> liveState() {
        ArrayList<Object[]> out = new ArrayList<Object[]>();
        for (Live l : live) {
            out.add(new Object[]{l.shape, l.base, l.cx, l.cy, l.seed});
        }
        return out;
    }

    /** Shapes put back on the canvas are not this brush's new strokes */
    void keepOut(java.util.Collection<AlcShape> shapes) {
        for (AlcShape s : shapes) {
            known.put(s, Boolean.TRUE);
        }
    }

    /** Start moving a stroke put back from a saved canvas */
    void restoreLive(AlcShape s, GeneralPath base, float seed) {
        known.put(s, Boolean.TRUE);
        live.add(new Live(s, base, seed));
        restored = false;
        startLive();
    }

    /** For brushes that move their own strokes (Spin Shapes): music settings only, no swell or ripple loop */
    private boolean ownMotion;

    public AlcMusic ownMotion() {
        ownMotion = true;
        return this;
    }

    /** Is Music on until someone turns it off? (the plain Line: no) */
    private boolean firstOn = true;

    /** For a brush whose strokes stay still until Music is turned on */
    public AlcMusic offAtFirst() {
        firstOn = false;
        on = false;
        return this;
    }

    /**
     * Moves the strokes of Alchemy's old brushes in saved canvases: on, at the usual settings, whatever
     * the brushes on the list are set to. It takes no new strokes.
     */
    private static AlcMusic retired;
    /** the class its strokes are saved under: one of the old brushes', so they come back here */
    private static final String RETIRED = "org.alchemy.create.Shapes";

    static AlcMusic retired() {
        if (retired == null) {
            retired = new AlcMusic(null);
        }
        retired.audio.use();
        return retired;
    }

    /** The brush class its strokes are kept under in a canvas file */
    String savedAs() {
        return owner == null ? RETIRED : owner.getClass().getName();
    }

    /** Start the loop that keeps this brush's finished strokes moving with the music */
    private void startLive() {
        if (timer != null || ownMotion) {
            return;
        }
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                // Freeze: strokes keep their current look and stop moving
                live.clear();
                undone.clear();
                seen = null;
                known.clear();
                wasActive = false;
            }
        });
        timer = new AlcClockTimer(33, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                try {
                    tick();
                } catch (Throwable t) {
                    // never let the animation take the app down
                }
            }
        });
        timer.start();
    }

    private boolean ownerActive() {
        if (owner == null) {
            return false;
        }
        if (AlcPreviewSandbox.current != null) {
            return AlcPreviewSandbox.current.module == owner;   // the live preview's brush
        }
        AlcPlugins pl = Alchemy.plugins;
        return pl != null && pl.creates != null && pl.currentCreate < pl.creates.length
                && pl.creates[pl.currentCreate] == owner;
    }

    private void tick() {
        AlcCanvas c = AlcModule.canvas;   // the live preview's canvas while its brush runs
        if (c == null) {
            return;
        }
        // 1. Every shape that appears while this brush is in use is one of its strokes.
        //    Shapes still being drawn wait in createShapes; once committed they start moving.
        boolean active = ownerActive();
        if (undone.none(live) && !active) {
            wasActive = false;   // another brush is in use, and this one has nothing on the canvas
            return;
        }
        IdentityHashMap<AlcShape, Boolean> onCanvas = c.sandbox ? new AlcStrokeRecorder.Listed().of(c.shapes) : AlcStrokeRecorder.settled(c);
        if (active && !wasActive) {
            seen = null;
            known.clear();   // what was already there belongs to other brushes
            known.putAll(onCanvas);
        }
        wasActive = active;
        if (active && seen != onCanvas) {
            seen = onCanvas;   // (the same set: nothing new since the last look)
            for (AlcShape s : c.shapes) {
                if (known.put(s, Boolean.TRUE) == null && s.getPath() != null && !s.opened) {
                    live.add(new Live(s, (float) Math.random() * 6.283f));
                }
            }
            if (known.size() > onCanvas.size() * 2 + 500) {
                known.keySet().retainAll(onCanvas.keySet());
            }
        }
        while (live.size() > MAX_LIVE) {
            live.remove(0);   // the oldest settle where they are
        }
        if (live.isEmpty()) {
            return;
        }
        // 2. Forget strokes that were cleared or undone
        for (int i = live.size() - 1; i >= 0; i--) {
            if (!onCanvas.containsKey(live.get(i).shape)) {
                undone.keep(live.remove(i));
            }
        }
        float r = amount();
        // Kinseam: when the music is quiet nothing moves - leave the strokes still (and cacheable)
        float lvl0 = audio.getLevel(), kick0 = kickPulse(), drive0 = drive();
        boolean still = r <= 0 || (Math.abs(r * 0.8f * drive0 * (swellAmt / 50f)) < 0.0005f
                && Math.abs(r * (26f * lvl0 + 18f * kick0) * (rippleAmt / 50f)) < 0.01f);
        if (still) {
            if (!restored) {
                for (Live l : live) {
                    l.shape.setPath(new GeneralPath(l.base));
                }
                restored = true;
                c.requestRedraw();
            }
            return;
        }
        restored = false;
        // 3. Move them: the bass and each kick swell them, the sound wave ripples along them
        float lvl = audio.getLevel(), kick = kickPulse(), drive = drive();
        phase += 0.25f + 1.5f * lvl;
        float grow = 1f + r * 0.8f * drive * (swellAmt / 50f);
        float ripple = r * (26f * lvl + 18f * kick) * (rippleAmt / 50f);
        wave = audio.getWaveform(wave);
        float peak = 0.0001f;
        for (float v : wave) {
            peak = Math.max(peak, Math.abs(v));
        }
        if (wave == null) {
            wave = new float[0];
        }
        // Kinseam: the new outlines are worked out on several cores, then handed over here
        final float g = grow, rp = ripple, pk = peak;
        final Live[] ls = live.toArray(new Live[0]);
        final GeneralPath[] out = new GeneralPath[ls.length];
        AlcParallel.forEach(ls.length, new java.util.function.IntConsumer() {

            public void accept(int i) {
                out[i] = move(ls[i], g, rp, pk);
            }
        });
        for (int i = 0; i < ls.length; i++) {
            ls[i].shape.setPath(out[i]);
        }
        c.requestRedraw();
    }

    // ------------------------------------------------------------ for brushes with their own motion

    private float fGrow = 1f, fRipple = 0f, fPeak = 1f;

    /** Once per frame, before dance(): read the music for this frame's swell and ripple */
    public void frame() {
        float r = amount();
        if (r <= 0) {
            fGrow = 1f;
            fRipple = 0f;
            return;
        }
        float lvl = audio.getLevel(), kick = kickPulse(), drive = drive();
        phase += 0.25f + 1.5f * lvl;
        fGrow = 1f + r * 0.8f * drive * (swellAmt / 50f);
        fRipple = r * (26f * lvl + 18f * kick) * (rippleAmt / 50f);
        wave = audio.getWaveform(wave);
        fPeak = 0.0001f;
        for (float v : wave) {
            fPeak = Math.max(fPeak, Math.abs(v));
        }
    }

    /**
     * A stroke as the music moves it this frame (call frame() first): swollen about (cx, cy)
     * by the bass and hits, with the sound wave rippling along it - the same "jump and bump"
     * the other music brushes have. seed keeps each stroke's ripple its own.
     */
    public GeneralPath dance(GeneralPath base, float cx, float cy, float seed) {
        if (fGrow == 1f && fRipple == 0f) {
            return new GeneralPath(base);
        }
        return move(base, cx, cy, seed, fGrow, fRipple, fPeak);
    }

    private GeneralPath move(Live l, float grow, float ripple, float peak) {
        return move(l.base, l.cx, l.cy, l.seed, grow, ripple, peak);
    }

    private GeneralPath move(GeneralPath base, float cx, float cy, float seed, float grow, float ripple, float peak) {
        GeneralPath out = new GeneralPath();
        float[] pt = new float[6];
        float px = Float.NaN, py = 0;
        int i = 0, n;
        if (wave == null) {
            wave = new float[0];
        }
        n = wave.length;
        for (PathIterator it = base.getPathIterator(null); !it.isDone(); it.next()) {
            int type = it.currentSegment(pt);
            int count = type == PathIterator.SEG_CUBICTO ? 3 : type == PathIterator.SEG_QUADTO ? 2 : type == PathIterator.SEG_CLOSE ? 0 : 1;
            for (int k = 0; k < count; k++) {
                float x = pt[k * 2], y = pt[k * 2 + 1];
                float nx = 0, ny = 0;
                if (!Float.isNaN(px)) {
                    float dx = x - px, dy = y - py;
                    float len = (float) Math.hypot(dx, dy);
                    if (len > 0.001f) {
                        nx = -dy / len;
                        ny = dx / len;
                    }
                }
                px = x;
                py = y;
                // a travelling ripple shaped by the live sound wave
                float w = n > 0 ? wave[(i * 7) % n] / peak : 0;
                float off = ripple * (0.6f * w + 0.4f * (float) Math.sin(i * 0.35f + phase + seed));
                pt[k * 2] = cx + (x - cx) * grow + nx * off;
                pt[k * 2 + 1] = cy + (y - cy) * grow + ny * off;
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
        return out;
    }

    // ------------------------------------------------------------ settings (Audio panel > This brush)

    /**
     * What a brush can listen to: Beat = bass and kicks together (the default).
     * Kept by index in preferences and compared by number below and in AlcReactions:
     * only ever add new ones at the end.
     */
    public static final String[] LISTEN = {"Beat", "Level", "Bass", "Kick", "Snare", "Hat", "Highs", "Bright", "Change"};
    /** Index of each source in LISTEN */
    public static final int BEAT = 0, LEVEL = 1, BASS = 2, KICK = 3, SNARE = 4, HAT = 5, HIGHS = 6, BRIGHTNESS = 7, CHANGE = 8;

    /** One line about each source, for tooltips */
    public static String describe(int i) {
        switch (i) {
            case BEAT: return "Bass and kicks together";
            case BRIGHTNESS: return "How bright the sound is: low when dark and muffled, high when crisp and airy";
            case CHANGE: return "How fast the sound is changing: low on held notes, high when busy or glitchy";
            default: return i >= 0 && i < LISTEN.length ? "Move with the " + LISTEN[i] + " band" : "";
        }
    }
    private static final java.util.Map<AlcModule, AlcMusic> ALL = new java.util.WeakHashMap<AlcModule, AlcMusic>();
    private static final java.util.prefs.Preferences ROOT = java.util.prefs.Preferences.userRoot().node("org/alchemy/music");
    private java.util.prefs.Preferences prefs;
    private int listen = 0;
    private int swellAmt = 50, rippleAmt = 50;
    /** 0 = react to detected hits; else a bar division of the tempo clock (AlcAudioClock.DIVISIONS) */
    private int timing = 0;
    private final long[] lastTick = {Long.MAX_VALUE};

    /** The music settings of a brush, or null if it has none */
    public static synchronized AlcMusic of(AlcModule m) {
        return m == null ? null : ALL.get(m);
    }

    /** Kinseam sets: every brush reads its music settings again after a set was opened */
    static void reloadAll() {
        java.util.List<AlcMusic> all;
        synchronized (AlcMusic.class) {
            all = new java.util.ArrayList<AlcMusic>(ALL.values());
        }
        for (AlcMusic m : all) {
            m.reload();
        }
    }

    private void reload() {
        if (prefs == null) {
            return;
        }
        setOn(prefs.getBoolean("on", firstOn));
        setReact(prefs.getInt("react", 50));
        setListen(Math.max(0, Math.min(LISTEN.length - 1, prefs.getInt("listen", 0))));
        setSwell(prefs.getInt("swell", 50));
        setRipple(prefs.getInt("ripple", 50));
        setTiming(Math.max(0, Math.min(AlcAudioClock.DIVISIONS.length - 1, prefs.getInt("timing", 0))));
        if (musicBtn != null) {
            musicBtn.setSelected(on);
            listenBox.setSelectedIndex(listen);
            timingBox.setSelectedIndex(timing);
            reactSlider.setValue(react);
            swellSlider.setValue(swellAmt);
            rippleSlider.setValue(rippleAmt);
        }
    }

    /** Called by the brush when it builds its settings: registers it and starts listening */
    public void addTo(AlcToolBarSubSection section) {
        if (AlcPreviewSandbox.current == null) {
            synchronized (AlcMusic.class) {
                ALL.put(owner, this);
            }
        }
        if (prefs == null) {
            prefs = ROOT.node(owner.getClass().getSimpleName());
            on = prefs.getBoolean("on", firstOn);
            react = prefs.getInt("react", 50);
            listen = Math.max(0, Math.min(LISTEN.length - 1, prefs.getInt("listen", 0)));
            swellAmt = prefs.getInt("swell", 50);
            rippleAmt = prefs.getInt("ripple", 50);
            timing = Math.max(0, Math.min(AlcAudioClock.DIVISIONS.length - 1, prefs.getInt("timing", 0)));
        }
        audio.use();
        startLive();
        // Kinseam: the music settings sit with the brush's other settings (Brushes panel) and in
        // the Audio panel (This brush); both show the same values
        musicBtn = AlcSubControls.toggle("Music", "Let the Audio input move your strokes", on, new AlcSubControls.Setter() {

            public void set(int v) {
                setOn(v == 1);
            }
        });
        musicBtn.putClientProperty("kinAudio", Boolean.TRUE);
        section.add(musicBtn);
        listenBox = new AlcSubComboBox("Listen");
        for (String l : LISTEN) {
            listenBox.addItem(l);
        }
        listenBox.setSelectedIndex(listen);
        listenBox.setToolTipText("What the strokes move with: Beat = bass and kicks together");
        listenBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (listenBox.getSelectedIndex() >= 0) {
                    setListen(listenBox.getSelectedIndex());
                }
            }
        });
        listenBox.putClientProperty("kinAudio", Boolean.TRUE);
        section.add(listenBox);
        timingBox = new AlcSubComboBox("Timing");
        for (String d : AlcAudioClock.DIVISIONS) {
            timingBox.addItem(d);
        }
        timingBox.setSelectedIndex(timing);
        timingBox.setToolTipText("Hits: react to the hits it hears. 1/1 .. 1/16: pulse on the tempo clock (1/1 = once a bar, 1/4 = every beat)");
        timingBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (timingBox.getSelectedIndex() >= 0) {
                    setTiming(timingBox.getSelectedIndex());
                }
            }
        });
        timingBox.putClientProperty("kinAudio", Boolean.TRUE);
        section.add(timingBox);
        reactSlider = AlcSubControls.slider("React", "How strongly the strokes move with the music", 0, 100, react, new AlcSubControls.Setter() {

            public void set(int v) {
                setReact(v);
            }
        });
        reactSlider.putClientProperty("kinAudio", Boolean.TRUE);
        section.add(reactSlider);
        swellSlider = AlcSubControls.slider("Swell", "How much each hit makes the strokes grow", 0, 100, swellAmt, new AlcSubControls.Setter() {

            public void set(int v) {
                setSwell(v);
            }
        });
        swellSlider.putClientProperty("kinAudio", Boolean.TRUE);
        section.add(swellSlider);
        rippleSlider = AlcSubControls.slider("Ripple", "How much the sound wave ripples along the strokes", 0, 100, rippleAmt, new AlcSubControls.Setter() {

            public void set(int v) {
                setRipple(v);
            }
        });
        rippleSlider.putClientProperty("kinAudio", Boolean.TRUE);
        section.add(rippleSlider);
    }

    // Kinseam: the brush-panel controls, kept in step with the Audio panel
    AlcSubToggleButton musicControl() {
        return musicBtn;
    }

    AlcSubComboBox timingControl() {
        return timingBox;
    }

    AlcSubSlider reactControl() {
        return reactSlider;
    }

    AlcSubSlider swellControl() {
        return swellSlider;
    }

    AlcSubSlider rippleControl() {
        return rippleSlider;
    }

    private AlcSubToggleButton musicBtn;
    private AlcSubComboBox listenBox, timingBox;
    private AlcSubSlider reactSlider, swellSlider, rippleSlider;
    private boolean syncing;

    /** Told whenever a brush's music settings change (the Audio panel listens) */
    public interface Listener {

        void musicChanged(AlcMusic m);
    }
    private static volatile Listener listener;

    static void setListener(Listener l) {
        listener = l;
    }

    /** Bring the brush-panel controls in line with the values and tell the Audio panel */
    private void changed() {
        if (syncing) {
            return;
        }
        syncing = true;
        try {
            if (musicBtn != null && musicBtn.isSelected() != on) {
                musicBtn.setSelected(on);
            }
            if (listenBox != null && listenBox.getSelectedIndex() != listen) {
                listenBox.setSelectedIndex(listen);
            }
            if (timingBox != null && timingBox.getSelectedIndex() != timing) {
                timingBox.setSelectedIndex(timing);
            }
            if (reactSlider != null && reactSlider.getValue() != react) {
                reactSlider.setValue(react);
            }
            if (swellSlider != null && swellSlider.getValue() != swellAmt) {
                swellSlider.setValue(swellAmt);
            }
            if (rippleSlider != null && rippleSlider.getValue() != rippleAmt) {
                rippleSlider.setValue(rippleAmt);
            }
        } finally {
            syncing = false;
        }
        Listener l = listener;
        if (l != null) {
            l.musicChanged(this);
        }
    }

    public boolean isOn() {
        return on;
    }

    public void setOn(boolean v) {
        on = v;
        if (on) {
            audio.use();
        }
        put("on", v ? 1 : 0);
        changed();
    }

    public int getReact() {
        return react;
    }

    public void setReact(int v) {
        react = v;
        put("react", v);
        changed();
    }

    public int getListen() {
        return listen;
    }

    public void setListen(int v) {
        listen = v;
        put("listen", v);
        changed();
    }

    public int getSwell() {
        return swellAmt;
    }

    public void setSwell(int v) {
        swellAmt = v;
        put("swell", v);
        changed();
    }

    public int getTiming() {
        return timing;
    }

    public void setTiming(int v) {
        timing = v;
        lastTick[0] = Long.MAX_VALUE;
        put("timing", v);
        changed();
    }

    public int getRipple() {
        return rippleAmt;
    }

    public void setRipple(int v) {
        rippleAmt = v;
        put("ripple", v);
        changed();
    }

    private void put(String k, int v) {
        if (prefs != null) {
            if (k.equals("on")) {
                prefs.putBoolean(k, v == 1);
            } else {
                prefs.putInt(k, v);
            }
        }
    }

    // ------------------------------------------------------------ values

    /** 0..1, how much the music counts (0 when Music is off) */
    public float amount() {
        return on ? react / 100f : 0f;
    }

    /** Loudness now, 0..1 */
    public float level() {
        return on ? audio.getLevel() : 0f;
    }

    private static float pulse(long ms, double decay) {
        return ms > 2000 ? 0 : (float) Math.exp(-ms / decay);
    }

    /** A flash after each hit of the band this brush listens to (kicks for Beat, Level, Bass, Highs) */
    public float kickPulse() {
        if (!on) {
            return 0;
        }
        if (timing > 0) {
            // on the tempo clock: a flash on every tick of the chosen division
            AlcAudioClock c = AlcAudioClock.get();
            return pulse(c.msSinceTick(timing), Math.min(140, c.periodMs(timing) * 0.45));
        }
        switch (listen) {
            case 4: return pulse(audio.msSinceSnare(), 140);
            case 5: return pulse(audio.msSinceHat(), 90);
            default: return pulse(audio.msSinceBeat(), 140);
        }
    }

    /** How hard the listened band is driving now, 0..1 */
    public float drive() {
        if (!on) {
            return 0;
        }
        switch (listen) {
            case 1: return audio.getLevel();
            case 2: return audio.getBass();
            case 3: case 4: case 5: return kickPulse();
            case 6: return audio.getHigh();
            case BRIGHTNESS: return audio.getBrightness();
            case CHANGE: return audio.getFlux();
            default: return (1.5f * audio.getBass() + 1.2f * kickPulse()) / 2.7f;
        }
    }

    /** Multiply a size by this: 1 with no music, up to about 1 + 2.7 x React on a loud hit */
    public float swell() {
        float r = amount();
        if (r <= 0) {
            return 1f;
        }
        return 1f + r * 2.7f * drive() * (swellAmt / 50f);
    }

    /** true once for every new hit of the listened drum (kicks unless Snare or Hat) since the last call */
    public boolean kick() {
        if (timing > 0) {
            return AlcAudioClock.get().ticked(timing, lastTick) && on;
        }
        int k = listen == 4 ? audio.getSnareCount() + 1000000 : listen == 5 ? audio.getHatCount() + 2000000 : audio.getKickCount();
        boolean hit = k != lastKick;
        lastKick = k;
        return hit && on;
    }

    /** The sound wave right now, -1..1, louder music swinging further */
    public float wobble() {
        if (amount() <= 0) {
            return 0;
        }
        wave = audio.getWaveform(wave);
        float s = wave.length > 0 ? wave[wave.length - 1] : 0;
        return s * (0.4f + audio.getLevel());
    }

    /**
     * The pen point pushed sideways (across the direction of travel from prev) by the
     * sound wave - up to about 30 px at full React and full volume.
     */
    public Point2D.Float nudge(float x, float y, float prevX, float prevY) {
        float r = amount();
        if (r <= 0) {
            return new Point2D.Float(x, y);
        }
        float dx = x - prevX, dy = y - prevY;
        float len = (float) Math.hypot(dx, dy);
        if (len < 0.001f) {
            return new Point2D.Float(x, y);
        }
        float off = wobble() * 30f * r * (1f + kickPulse()) * (rippleAmt / 50f);
        return new Point2D.Float(x - dy / len * off, y + dx / len * off);
    }
}
