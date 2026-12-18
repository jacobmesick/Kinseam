/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.util.prefs.Preferences;

/**
 * Kinseam: a tempo clock, like Resolume's BPM sync. Follows the detected BPM (or a tapped /
 * locked one) and lines its beat grid up with the kicks, so brushes can pulse on bar
 * divisions: 1/1 (a bar), 1/2, 1/4 (a beat), 1/6, 1/8, 1/12, 1/16. 4/4 time.
 */
public final class AlcAudioClock {

    /** Names and lengths in beats of the divisions (index 0, Hits, is no clock) */
    public static final String[] DIVISIONS = {"Hits", "1/1", "1/2", "1/4", "1/6", "1/8", "1/12", "1/16"};
    private static final double[] BEATS = {0, 4, 2, 1, 4 / 6.0, 0.5, 4 / 12.0, 0.25};

    private static final Preferences PREFS = Preferences.userRoot().node("org/alchemy/audio/clock");
    private static AlcAudioClock instance;

    private volatile boolean locked = PREFS.getBoolean("locked", false);
    private volatile float lockedBpm = PREFS.getFloat("bpm", 120);
    /** A time on the beat grid, and which beat of the bar (0..3) it is */
    private volatile long anchor;
    private volatile int anchorBeat;
    private final long[] taps = new long[8];
    private int tapCount;

    public static synchronized AlcAudioClock get() {
        if (instance == null) {
            instance = new AlcAudioClock();
        }
        return instance;
    }

    private AlcAudioClock() {
        AlcAudio.get().addBeatListener(new AlcAudio.BeatListener() {

            public void beat(int beatCount, float strength) {
                onKick(System.currentTimeMillis());
            }
        });
    }

    // ------------------------------------------------------------------ tempo

    /** The BPM the clock runs at: from OSC if it is coming in, else locked or tapped, else detected, else 120 */
    public float getBpm() {
        float osc = AlcOscSync.get().getBpm();
        if (osc > 0) {
            return osc;   // Resolume (or another app) is sending the tempo over OSC
        }
        if (locked) {
            return lockedBpm;
        }
        float b = AlcAudio.get().getBpm();
        return b >= 40 && b <= 240 ? b : 120;
    }

    public boolean isLocked() {
        return locked;
    }

    /** Lock the tempo where it is now (or unlock and follow the music again) */
    public void setLocked(boolean on) {
        if (on) {
            lockedBpm = getBpm();
            PREFS.putFloat("bpm", lockedBpm);
        }
        locked = on;
        PREFS.putBoolean("locked", on);
    }

    /** Tap along: two or more taps set and lock the tempo; each tap is a beat */
    public synchronized void tap() {
        long now = System.currentTimeMillis();
        if (tapCount > 0 && now - taps[0] > 2000) {
            tapCount = 0;   // a pause starts a new count
        }
        System.arraycopy(taps, 0, taps, 1, taps.length - 1);
        taps[0] = now;
        tapCount = Math.min(tapCount + 1, taps.length);
        if (tapCount >= 2) {
            double ms = (taps[0] - taps[tapCount - 1]) / (double) (tapCount - 1);
            lockedBpm = (float) Math.max(40, Math.min(240, 60000 / ms));
            locked = true;
            PREFS.putFloat("bpm", lockedBpm);
            PREFS.putBoolean("locked", true);
        }
        anchor = now;
        anchorBeat = (tapCount - 1) % 4;
    }

    /** "This is the 1": the bar starts now */
    public void resync() {
        anchor = System.currentTimeMillis();
        anchorBeat = 0;
    }

    /** A kick that lands near the grid pulls the grid onto it (off-beat kicks are ignored) */
    private void onKick(long now) {
        double beat = 60000.0 / getBpm();
        if (anchor == 0) {
            anchor = now;
            anchorBeat = 0;
            return;
        }
        double n = (now - anchor) / beat;
        long whole = Math.round(n);
        if (Math.abs(n - whole) < 0.3) {
            // move the grid a third of the way onto the kick: steady, but follows the music
            anchorBeat = (int) (((anchorBeat + whole) % 4 + 4) % 4);
            double err = (n - whole) * beat;
            anchor = (long) (anchor + whole * beat + err * 0.33);
        }
    }

    // ------------------------------------------------------------------ grid

    /** Milliseconds since the last tick of a division (index into DIVISIONS, not 0) */
    public long msSinceTick(int division) {
        double beat = 60000.0 / getBpm();
        double period = BEATS[Math.max(1, Math.min(BEATS.length - 1, division))] * beat;
        long a = anchor == 0 ? 0 : anchor;
        double t = (System.currentTimeMillis() - a) + anchorBeat * beat;
        double m = t % period;
        if (m < 0) {
            m += period;
        }
        return (long) m;
    }

    /** true when a new tick of the division has started since the last call (pass the previous ms, get it back in out[0]) */
    public boolean ticked(int division, long[] last) {
        long ms = msSinceTick(division);
        boolean t = last[0] != Long.MAX_VALUE && ms < last[0] - periodMs(division) / 2;
        last[0] = ms;
        return t;
    }

    /** Length of one tick of a division, ms */
    public double periodMs(int division) {
        return BEATS[Math.max(1, Math.min(BEATS.length - 1, division))] * 60000.0 / getBpm();
    }

    /** Beats since the grid's first bar line, with the fraction (Motion's Breathe eases over it) */
    public double beatsNow() {
        double beat = 60000.0 / getBpm();
        return ((System.currentTimeMillis() - anchor) + anchorBeat * beat) / beat;
    }

    /** Which beat of the bar it is now, 1..4 */
    public int beatOfBar() {
        double beat = 60000.0 / getBpm();
        double t = (System.currentTimeMillis() - anchor) + anchorBeat * beat;
        int b = (int) Math.floor(t / beat) % 4;
        return (b + 4) % 4 + 1;
    }
}
