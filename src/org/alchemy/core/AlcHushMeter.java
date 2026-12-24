/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - how hushed the music is (Hush affect, Brush Lab Hush)
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

/**
 * How hushed the music is, 0 (playing) .. 1 (hushed), eased: quiet parts are a level well under
 * what it has been lately (the reference forgets over about 20 s), breakdowns come from the drop
 * detector. The Hush affect keeps one for the canvas; the Brush Lab's Hush one per brush.
 */
public final class AlcHushMeter {

    /** Listen: quiet parts, breakdowns, both */
    public static final int QUIET = 0, BREAKDOWNS = 1, BOTH = 2;

    private float hush, lvl, ref;

    /**
     * One frame. dt: seconds; level: the audio level now; when: 0..100, higher hushes sooner;
     * ease: tenths of a second it takes to hush and come back.
     */
    public float step(float dt, float level, boolean breakdown, int listen, float when, float ease) {
        dt = Math.max(0f, Math.min(0.2f, dt));
        lvl += (level - lvl) * Math.min(1f, dt * (level > lvl ? 12f : 2.5f));
        ref = Math.max(lvl, ref * (float) Math.exp(-dt / 20f));
        float quiet = 0;
        if (ref > 0.03f) {
            float thr = 0.2f + when / 100f * 0.5f;   // the share of "loud" below which it hushes
            quiet = Math.max(0f, Math.min(1f, (thr - lvl / ref) / (thr * 0.6f)));
        }
        float b = breakdown ? 1f : 0f;
        float target = listen == QUIET ? quiet : listen == BREAKDOWNS ? b : Math.max(quiet, b);
        hush += (target - hush) * Math.min(1f, dt / Math.max(0.1f, ease / 10f) * 2.5f);
        if (hush < 0.003f && target == 0) {
            hush = 0;
        }
        return hush;
    }

    /** back to playing at once (the level it has heard is kept) */
    public void reset() {
        hush = 0;
    }

    public float get() {
        return hush;
    }

    /** Hold: on past half way, off again below 0.35, so it doesn't flicker at the edge */
    public static boolean held(boolean holding, float hush) {
        return holding ? hush >= 0.35f : hush > 0.5f;
    }

    /** a breakdown, from the drop detector */
    public static boolean breakdown() {
        return AlcAudioSections.get().getSection() == AlcAudioSections.BREAKDOWN;
    }
}
