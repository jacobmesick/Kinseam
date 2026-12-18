/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.prefs.Preferences;
import javax.swing.Timer;

/**
 * Auto-draw for Kinseam (toolbar > Auto): remembers the last stroke you
 * drew and draws it again on the beat - every N kicks - through whichever brush
 * is selected, each time a little different (moved, turned, scaled, drifting
 * across the canvas). Your hands stay free for the mixer while the canvas keeps
 * evolving. It pauses while you draw yourself; your next stroke becomes the
 * new one it repeats.
 */
public final class AlcAutoDraw {

    private static final AlcAutoDraw INSTANCE = new AlcAutoDraw();

    public static AlcAutoDraw get() {
        return INSTANCE;
    }

    private final Preferences prefs = Preferences.userRoot().node("org/alchemy/autodraw");
    private boolean enabled = false;
    int every, jitter, rotate, scale, drift, speed;
    boolean evolve;

    // the stroke to repeat: x, y, ms since start
    private float[] sx = new float[0], sy = new float[0];
    private long[] st = new long[0];
    private final List<float[]> recording = new ArrayList<float[]>();
    private long recordStart;
    private boolean userDown = false;

    private boolean replaying = false;
    private Timer player;
    private float driftX, driftY;
    private int lastKick, kicksSeen;
    private final Random random = new Random();
    private Timer watcher;
    private Runnable onChange;

    private AlcAutoDraw() {
        every = prefs.getInt("every", 4);
        jitter = prefs.getInt("jitter", 30);
        rotate = prefs.getInt("rotate", 20);
        scale = prefs.getInt("scale", 15);
        drift = prefs.getInt("drift", 25);
        speed = prefs.getInt("speed", 100);
        evolve = prefs.getBoolean("evolve", false);
    }

    void save() {
        prefs.putInt("every", every);
        prefs.putInt("jitter", jitter);
        prefs.putInt("rotate", rotate);
        prefs.putInt("scale", scale);
        prefs.putInt("drift", drift);
        prefs.putInt("speed", speed);
        prefs.putBoolean("evolve", evolve);
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean on) {
        enabled = on;
        if (on) {
            AlcAudio.get().use();
            lastKick = AlcAudio.get().getKickCount();
            kicksSeen = 0;
            if (watcher == null) {
                watcher = new Timer(15, new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        tick();
                    }
                });
            }
            watcher.start();
        } else {
            if (watcher != null) {
                watcher.stop();
            }
        }
        if (onChange != null) {
            onChange.run();
        }
    }

    void setOnChange(Runnable r) {
        onChange = r;
    }

    /** True while a replayed (not real) mouse event is being handled */
    public boolean isReplaying() {
        return replaying;
    }

    public boolean hasStroke() {
        return sx.length > 1;
    }

    // ------------------------------------------------- watching the pen

    /** Called by the canvas for every real mouse event (before the brushes). */
    void observe(MouseEvent e) {
        if (replaying) {
            return;
        }
        switch (e.getID()) {
            case MouseEvent.MOUSE_PRESSED:
                if ((e.getModifiersEx() & InputEvent.BUTTON1_DOWN_MASK) == 0 && e.getButton() != MouseEvent.BUTTON1) {
                    return;
                }
                userDown = true;
                if (player != null && player.isRunning()) {
                    // the user takes over: finish the auto stroke right away
                    finishReplay();
                }
                recording.clear();
                recordStart = e.getWhen();
                recording.add(new float[]{e.getX(), e.getY(), 0});
                break;
            case MouseEvent.MOUSE_DRAGGED:
                if (userDown) {
                    recording.add(new float[]{e.getX(), e.getY(), e.getWhen() - recordStart});
                }
                break;
            case MouseEvent.MOUSE_RELEASED:
                if (userDown) {
                    userDown = false;
                    recording.add(new float[]{e.getX(), e.getY(), e.getWhen() - recordStart});
                    keep(recording);
                    driftX = driftY = 0;
                }
                break;
            default:
        }
    }

    private void keep(List<float[]> pts) {
        int n = pts.size();
        sx = new float[n];
        sy = new float[n];
        st = new long[n];
        for (int i = 0; i < n; i++) {
            sx[i] = pts.get(i)[0];
            sy[i] = pts.get(i)[1];
            st[i] = (long) pts.get(i)[2];
        }
    }

    // ------------------------------------------------- the beat

    private void tick() {
        int k = AlcAudio.get().getKickCount();
        if (k != lastKick) {
            kicksSeen += Math.max(1, k - lastKick);
            lastKick = k;
            if (kicksSeen >= Math.max(1, every)) {
                kicksSeen = 0;
                replay();
            }
        }
    }

    /** Draw the remembered stroke again, varied. */
    public void replay() {
        if (!hasStroke() || userDown || replaying || Alchemy.canvas == null) {
            return;
        }
        if (Alchemy.canvas.isPenDownNow()) {
            return;
        }
        int n = sx.length;
        // centre of the stroke
        float cx = 0, cy = 0;
        for (int i = 0; i < n; i++) {
            cx += sx[i];
            cy += sy[i];
        }
        cx /= n;
        cy /= n;
        java.awt.Dimension size = Alchemy.canvas.getSize();
        // drift wanders across the canvas and wraps around
        driftX += (random.nextFloat() * 2 - 1) * drift * 2;
        driftY += (random.nextFloat() * 2 - 1) * drift * 2;
        driftX = wrap(cx + driftX, size.width) - cx;
        driftY = wrap(cy + driftY, size.height) - cy;
        float ox = driftX + (random.nextFloat() * 2 - 1) * jitter * 2;
        float oy = driftY + (random.nextFloat() * 2 - 1) * jitter * 2;
        double rot = Math.toRadians((random.nextFloat() * 2 - 1) * rotate * 1.8);
        float sc = 1f + (random.nextFloat() * 2 - 1) * scale / 100f;
        float cos = (float) Math.cos(rot) * sc, sin = (float) Math.sin(rot) * sc;
        final int[] px = new int[n], py = new int[n];
        final long[] pt = new long[n];
        // fit the stroke into the time until the next repeat
        long interval = (long) (60000.0 / Math.max(60, AlcAudio.get().getBpm() > 0 ? AlcAudio.get().getBpm() : 120)) * Math.max(1, every);
        long dur = st[n - 1];
        float timeScale = 100f / Math.max(10, speed);
        if (dur * timeScale > interval * 0.9f) {
            timeScale = interval * 0.9f / Math.max(1, dur);
        }
        for (int i = 0; i < n; i++) {
            float dx = sx[i] - cx, dy = sy[i] - cy;
            px[i] = Math.round(cx + ox + dx * cos - dy * sin);
            py[i] = Math.round(cy + oy + dx * sin + dy * cos);
            pt[i] = (long) (st[i] * timeScale);
        }
        if (evolve) {
            for (int i = 0; i < n; i++) {
                sx[i] = px[i];
                sy[i] = py[i];
            }
            driftX = driftY = 0;
        }
        final long start = AlcTime.ms();
        final int[] next = {1};
        dispatch(MouseEvent.MOUSE_PRESSED, px[0], py[0]);
        player = new Timer(8, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                long now = AlcTime.ms() - start;
                while (next[0] < px.length && pt[next[0]] <= now) {
                    dispatch(MouseEvent.MOUSE_DRAGGED, px[next[0]], py[next[0]]);
                    next[0]++;
                }
                if (next[0] >= px.length) {
                    finishReplay();
                }
            }
        });
        lastX = px[n - 1];
        lastY = py[n - 1];
        player.start();
    }
    private int lastX, lastY;

    private void finishReplay() {
        if (player != null) {
            player.stop();
            player = null;
            dispatch(MouseEvent.MOUSE_RELEASED, lastX, lastY);
        }
    }

    private static float wrap(float v, int max) {
        if (max <= 0) {
            return v;
        }
        while (v < 0) {
            v += max;
        }
        while (v > max) {
            v -= max;
        }
        return v;
    }

    private void dispatch(int id, int x, int y) {
        AlcCanvas c = Alchemy.canvas;
        int mods = id == MouseEvent.MOUSE_RELEASED ? 0 : InputEvent.BUTTON1_DOWN_MASK;
        MouseEvent e = new MouseEvent(c, id, AlcTime.ms(), mods, x, y, 1, false, MouseEvent.BUTTON1);
        replaying = true;
        try {
            c.dispatchEvent(e);
        } finally {
            replaying = false;
        }
    }
}
