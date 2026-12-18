/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - React late: a delay line in front of the audio analysis
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

/**
 * Holds the incoming sound back by a number of samples before Kinseam listens to it, so every
 * reaction (beats, bands, waveform, pitch) comes that much later: for a stream whose sound
 * reaches viewers later than Kinseam hears it. Changing the delay starts again from silence.
 */
final class AlcAudioDelay {

    private final float[] ring;
    private float[] out = new float[0];
    private int write, delay;

    AlcAudioDelay(int maxSamples) {
        ring = new float[maxSamples + 1];
    }

    static int samples(int ms, float rate) {
        return Math.round(ms / 1000f * rate);
    }

    synchronized int getDelay() {
        return delay;
    }

    synchronized void setDelay(int samples) {
        delay = Math.max(0, Math.min(ring.length - 1, samples));
        java.util.Arrays.fill(ring, 0);
        write = 0;
    }

    /** The block, 'delay' samples late (the returned array is reused) */
    synchronized float[] apply(float[] in, int count) {
        if (delay == 0) {
            return in;
        }
        if (out.length < count) {
            out = new float[count];
        }
        int cap = ring.length;
        for (int i = 0; i < count; i++) {
            ring[write] = in[i];
            int r = write - delay;
            out[i] = ring[r < 0 ? r + cap : r];
            write = write + 1 == cap ? 0 : write + 1;
        }
        return out;
    }
}
