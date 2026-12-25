/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - song sections: breakdown, build, drop
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.util.Arrays;

/**
 * Follows the shape of a dance track: Full, Breakdown (the bass falls away), Build (energy
 * and highs climb back) and the Drop (the bass slams back in with a kick).
 * <p>
 * It works on the raw band levels, before auto-gain, because auto-gain slowly turns a
 * quiet breakdown back up. Every bar is compared with the track's own full sections (a high
 * percentile of the last 16 bars), so loud and quiet tracks behave the same. The drop is
 * caught on the block it happens (about 12 ms), not at the end of the bar.
 * <p>
 * Fed from the audio thread ({@link #feed}); readers on other threads poll the counters.
 * Armed with a scene, the next drop recalls it at once and disarms (one shot).
 */
public final class AlcAudioSections {

    public static final int FULL = 0, BREAKDOWN = 1, BUILD = 2, DROP = 3;
    public static final String[] NAMES = {"Full", "Breakdown", "Build", "Drop"};

    private static final AlcAudioSections INSTANCE = new AlcAudioSections();

    public static AlcAudioSections get() {
        return INSTANCE;
    }

    // ---- tuning
    static final int HISTORY = 16;           // bars that define "full"
    static final int WARMUP = 4;             // bars before anything is called
    static final float LOW = 0.38f;          // a bar's bass under this share of full = breakdown
    static final float BACK = 0.62f;         // bass back over this share of full = drop
    static final long HOLD_MS = 35;          // the bass must stay back this long
    static final long KICK_WINDOW_MS = 160;  // ...and a kick must land within this of it
    static final int DROP_BARS = 4;          // after a drop, no new section for this many bars

    // ---- per-block state
    private float bassFast, levelFast;
    /** the last blocks' bass, for the mean over the last beat (kick and bassline together) */
    private final float[] recent = new float[128];
    private int recentPos;
    private float blockMsLast = 11.6f;
    private long lastKickMs = -100000, prevKickMs = -100000, backSince = -1;
    private float beatMs = 500, silentMs;
    private long lastRollMs = -100000, lastOnsetMs = -100000, prevOnsetMs = -100000;
    private boolean kickBuild;   // the last bar of the breakdown already had kicks and bass (a kick build)
    // ---- this bar
    private double barBass, barLevel, barHigh;
    private int barBlocks;
    private long lastBarPos = -1;
    // ---- history, newest last
    private final float[] histBass = new float[HISTORY], histLevel = new float[HISTORY], histHigh = new float[HISTORY];
    private int bars;
    // ---- section
    private volatile int section = FULL;
    private volatile int sectionBars;
    private float lowBassMean, lowPeak, barPeak;
    private int lowBars, holdBars;
    private volatile int dropCount, breakdownCount, buildCount;
    private volatile long lastDropMs;
    private volatile float fullBass;
    private float fullLevel;

    /**
     * Fast: fire on the first hard kick after a breakdown (about 40 ms), but a build that brings the
     * kick back before the bass looks the same. Sure (default): wait for kick and bass to hold
     * (about a quarter second).
     */
    private volatile boolean fast = java.util.prefs.Preferences.userRoot().node("org/alchemy/sections").getBoolean("fast", false);

    public boolean isFast() {
        return fast;
    }

    public void setFast(boolean on) {
        fast = on;
        java.util.prefs.Preferences.userRoot().node("org/alchemy/sections").putBoolean("fast", on);
    }

    /** Tests only: bar length in ms, so synthetic audio can run faster than real time */
    static long testBarMs = 0;

    // ---- the armed action
    private volatile String armedScene;

    private AlcAudioSections() {
    }

    // ------------------------------------------------------------------ input

    /**
     * One audio block.
     * @param now     ms
     * @param barPos  ms since the last bar line (from the tempo clock), or -1 if unknown
     * @param level   raw RMS of the block
     * @param bass    raw RMS of the bass band
     * @param high    raw RMS of the highs
     * @param kick    a kick was detected in this block
     * @param blockMs length of the block
     */
    void feed(long now, long barPos, float level, float bass, float high, boolean kick, float blockMs) {
        if (testBarMs > 0) {
            barPos = now % testBarMs;   // offline tests run faster than the clock
        }
        // four seconds of silence (a stop, a new track): start learning again
        if (level < 1e-4f) {
            silentMs += blockMs;
            if (silentMs > 4000 && bars > 0) {
                reset();
            }
            return;
        }
        silentMs = 0;
        float k = 1f - (float) Math.exp(-blockMs / 70f);
        bassFast += (bass - bassFast) * k;
        barPeak = Math.max(barPeak, bassFast);
        // bass onsets of our own: the kick detector merges hits closer than its gap (180 ms), so it can't see a sixteenth roll
        // (a bass tone wobbles block to block, so an onset must double the quietest of the last four blocks)
        float floor = Float.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            floor = Math.min(floor, recent[(recentPos - i + recent.length) % recent.length]);
        }
        if (bass > 2f * floor && bass > 0.25f * fullBass && now - lastOnsetMs > 60) {
            prevOnsetMs = lastOnsetMs;
            lastOnsetMs = now;
        }
        recent[recentPos = (recentPos + 1) % recent.length] = bass;
        blockMsLast = blockMs;
        levelFast += (level - levelFast) * k;
        if (kick) {
            prevKickMs = lastKickMs;
            lastKickMs = now;
        }
        beatMs = testBarMs > 0 ? testBarMs / 4f : (float) (AlcAudioClock.get().periodMs(1) / 4);
        barBass += bass;
        barLevel += level;
        barHigh += high;
        barBlocks++;
        if (barPos >= 0 && lastBarPos >= 0 && barPos < lastBarPos && barBlocks > 4) {
            if (barBlocks * blockMs < 3 * beatMs) {   // cut short (just started, or the clock moved): mostly a kick, it would pass for a very full bar
                barBass = barLevel = barHigh = barPeak = barBlocks = 0;
            } else {
                endOfBar(now);
            }
        }
        lastBarPos = barPos;
        checkDrop(now);
    }

    private void endOfBar(long now) {
        float b = (float) (barBass / barBlocks), l = (float) (barLevel / barBlocks), h = (float) (barHigh / barBlocks);
        barBass = barLevel = barHigh = 0;
        barBlocks = 0;
        float peak = barPeak;
        barPeak = 0;
        // "full" is learned only outside breakdowns, so a long breakdown can't pull it down
        if (section == FULL || section == DROP) {
            fullBass = full(histBass);
            fullLevel = full(histLevel);
        }
        boolean ready = bars >= WARMUP && fullBass > 1e-4f;
        sectionBars++;
        if (holdBars > 0) {
            holdBars--;
            if (holdBars == 0) {
                section = FULL;
                sectionBars = 0;
            }
        } else if (ready && (section == FULL) && b < LOW * fullBass) {
            section = BREAKDOWN;
            sectionBars = 1;
            lowBars = 1;
            lowBassMean = b;
            lowPeak = peak;
            kickBuild = false;
            breakdownCount++;
        } else if (section == BREAKDOWN || section == BUILD) {
            boolean wasKickBuild = kickBuild;
            kickBuild = b >= 0.6f * fullBass;
            // a whole bar back to full straight after a quiet one, and nothing fired: call it at the bar line
            if (b >= 0.8f * fullBass && !rolling(now) && !wasKickBuild) {
                drop(now);
            } else {
                lowBars++;
                lowBassMean += (b - lowBassMean) / lowBars;
                lowPeak = Math.max(lowPeak, peak);   // the hardest hit of the breakdown so far (lone kicks, rolls)
                // build: level or highs climbing bar on bar (risers, snare rolls)
                float prevL = histLevel[HISTORY - 1], prevH = histHigh[HISTORY - 1];
                if (section == BREAKDOWN && lowBars >= 2 && (l > prevL * 1.12f || h > prevH * 1.2f) && l > 0.45f * fullLevel) {
                    section = BUILD;
                    sectionBars = 1;
                    buildCount++;
                }
            }
        }
        // the history keeps every bar, so a long breakdown can't redefine "full" (the percentile ignores it)
        push(histBass, b);
        push(histLevel, l);
        push(histHigh, h);
        bars++;
    }

    private void checkDrop(long now) {
        if ((section != BREAKDOWN && section != BUILD) || fullBass <= 0) {
            backSince = -1;
            return;
        }
        // well above the breakdown, but never more than nearly full (lone kicks lift the breakdown's average)
        float need = Math.max(BACK * fullBass, Math.min(3f * lowBassMean, 0.85f * fullBass));
        // and harder than anything the breakdown has thrown so far, so its lone kicks and kick rolls don't count
        need = Math.max(need, 1.3f * lowPeak);
        // a kick roll (kicks faster than one a beat) is a build, however loud: wait until it stops
        if (rolling(now)) {
            lastRollMs = now;
            backSince = -1;
            return;
        }
        // after a kick build, the drop comes after a sixteenth roll or a pre-drop pause, not in the middle of it
        if (kickBuild) {
            boolean rolled = now - lastRollMs < 2 * beatMs;
            boolean paused = lastKickMs - prevKickMs >= 1.5f * beatMs && now - lastKickMs < 2 * beatMs;
            if (!rolled && !paused) {
                backSince = -1;
                return;
            }
        }
        // a sustained return (a quarter second of full bass) counts even if its first hit looked like the breakdown's
        int n = Math.max(4, Math.min(recent.length, Math.round(beatMs / blockMsLast)));
        float sum = 0;
        for (int i = 0; i < n; i++) {
            sum += recent[(recentPos - i + recent.length) % recent.length];
        }
        boolean sustained = sum / n >= 0.86f * fullBass && lastKickMs >= now - n * blockMsLast;
        if (sustained) {
            drop(now);
            return;
        }
        if (fast && bassFast >= need) {
            if (backSince < 0) {
                backSince = now;
            }
            // a kick since just before the bass came back: a slam, not a swell
            boolean kicked = lastKickMs >= backSince - KICK_WINDOW_MS;
            if (now - backSince >= HOLD_MS && kicked) {
                drop(now);
            }
        } else {
            backSince = -1;
        }
    }

    /**
     * Inside a kick roll: the last two bass onsets closer than 0.35 beat (sixteenths, triplets), and not yet
     * half a beat since the last one. Eighths don't count: a rolling bassline sets the kick detector
     * off on the off-beats of a normal full section too.
     */
    private boolean rolling(long now) {
        return lastOnsetMs - prevOnsetMs < 0.35f * beatMs && now - lastOnsetMs < 0.5f * beatMs;
    }

    private void drop(long now) {
        section = DROP;
        sectionBars = 0;
        holdBars = DROP_BARS;
        backSince = -1;
        lastDropMs = now;
        dropCount++;
        final String scene = armedScene;
        if (scene != null) {
            armedScene = null;
            AlcScenes.goOnDrop(scene);
        }
    }

    /** 75th percentile: what a full section of this track sounds like */
    private float full(float[] h) {
        int n = Math.min(bars, HISTORY);
        if (n == 0) {
            return 0;
        }
        float[] c = Arrays.copyOfRange(h, HISTORY - n, HISTORY);
        Arrays.sort(c);
        return c[Math.min(n - 1, (int) (n * 0.75f))];
    }

    private static void push(float[] h, float v) {
        System.arraycopy(h, 1, h, 0, h.length - 1);
        h[h.length - 1] = v;
    }

    /** Start over (new track, or by hand) */
    public synchronized void reset() {
        Arrays.fill(histBass, 0);
        Arrays.fill(histLevel, 0);
        Arrays.fill(histHigh, 0);
        bars = 0;
        section = FULL;
        sectionBars = 0;
        holdBars = 0;
        barBlocks = 0;
        barBass = barLevel = barHigh = 0;
        lastBarPos = -1;
        backSince = -1;
        lastKickMs = prevKickMs = lastOnsetMs = prevOnsetMs = lastRollMs = -100000;
        Arrays.fill(recent, 0);
        bassFast = levelFast = 0;
        barPeak = lowPeak = lowBassMean = 0;
        kickBuild = false;
        fullBass = fullLevel = 0;
    }

    // ------------------------------------------------------------------ readers

    public int getSection() {
        return section;
    }

    public String getSectionName() {
        return NAMES[section];
    }

    /** Bars spent in the current section */
    public int getSectionBars() {
        return sectionBars;
    }

    /** Increments on every drop: compare with a stored value to catch a new one */
    public int getDropCount() {
        return dropCount;
    }

    public int getBreakdownCount() {
        return breakdownCount;
    }

    public int getBuildCount() {
        return buildCount;
    }

    public long getLastDropMs() {
        return lastDropMs;
    }

    /** true once enough bars have been heard to tell sections apart */
    public boolean isReady() {
        return bars >= WARMUP;
    }

    /** How far the bass is from a full section: 0 = gone, 1 = full (for meters) */
    public float bassShare() {
        return fullBass <= 0 ? 0 : Math.min(1.5f, bassFast / fullBass);
    }

    // ------------------------------------------------------------------ arming

    /** On the next drop, go to this scene at once (one shot). null disarms. */
    public void arm(String scene) {
        armedScene = scene;
    }

    public String getArmed() {
        return armedScene;
    }

    public String status() {
        String s = !isReady() ? "Listening (" + bars + " of " + WARMUP + " bars)"
                : NAMES[section] + (section == FULL ? "" : " (" + sectionBars + (sectionBars == 1 ? " bar)" : " bars)"));
        if (armedScene != null) {
            s += " - armed: " + armedScene + " on the drop";
        }
        return s;
    }
}
