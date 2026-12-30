/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;


import java.util.HashMap;
import java.util.Map;

/** Kinseam: the music for node brushes: each source worked out once a moment, however many strokes ask */
public final class AlcGraphHeard implements AlcGraphParts.Music {

    private final Map<String, Float> values = new HashMap<String, Float>();
    private long at = Long.MIN_VALUE, waveAt = Long.MIN_VALUE, bandsAt = Long.MIN_VALUE;
    private float[] wave, bands;

    private final AlcGraphScript.Recorder written = new AlcGraphScript.Recorder();

    public float now(String source) {
        for (int i = 0; i < 2 && source.startsWith("Wave"); i++) {
            if (AlcGraphScript.EDGES[i].equals(source)) {
                return written.next(i, wave(), AlcTime.ms());
            }
        }
        long now = AlcTime.ms();
        if (now != at) {
            at = now;
            values.clear();
        }
        Float f = values.get(source);
        if (f == null) {
            values.put(source, f = AlcLab.music(source, now));
        }
        return f;
    }

    public long hits(String source) {
        return AlcLab.hits(source);
    }

    public float level() {
        return AlcAudio.get().getLevel();
    }

    public float bass() {
        return Math.min(1, AlcAudio.get().getBass());
    }

    public float tempo() {
        return AlcAudio.get().getBpm();
    }

    public float note() {
        AlcAudio a = AlcAudio.get();
        return a.getPitchConfidence() > 0.5f ? a.getPitchNormalized() : a.getBrightness();
    }

    private static boolean silent() {
        return !(AlcAudio.get().getLevel() > 0.02f);
    }

    public float[] wave() {
        if (AlcTime.ms() != waveAt) {
            waveAt = AlcTime.ms();
            wave = silent() ? null : AlcAudio.get().getWaveform(null);
        }
        return wave;
    }

    @Override
    public float range(float low, float high) {
        return silent() ? 0 : AlcAudio.get().getRange(low, high);
    }

    public float[] bands() {
        if (AlcTime.ms() != bandsAt) {
            bandsAt = AlcTime.ms();
            bands = silent() ? null : new float[Math.max(1, AlcAudio.get().getBandCount())];
            for (int i = 0; bands != null && i < AlcAudio.get().getBandCount(); i++) {
                bands[i] = AlcAudio.get().getBand(i);
            }
        }
        return bands;
    }
}
