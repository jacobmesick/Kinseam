/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

/**
 * Audio engine v2 analysis (Kinseam): FFT spectrum, eight EQ bands,
 * the raw waveform, kick/snare/hi-hat transients and pitch.
 * Fed by {@link AlcAudio} on the audio thread; read from any thread.
 */
final class AlcAudioSpectrum {

    static final int N = 1024;                 // FFT / waveform window (23 ms at 44.1 kHz)
    static final int BINS = N / 2;
    /** Kinseam: the picture of the spectrum uses a longer window (93 ms): bins 10.8 Hz apart
     *  instead of 43 Hz, so the bass (20-150 Hz) is drawn from real readings, not filled in.
     *  The bands and hit detection keep the short window, so they stay quick. */
    static final int LN = 4096, LBINS = LN / 2;
    static final float[] BAND_EDGES = {20, 60, 150, 400, 1000, 2500, 5000, 10000, 20000};
    static final String[] BAND_NAMES = {"Sub", "Bass", "Low mid", "Mid", "Upper mid", "Presence", "Brilliance", "Air"};
    static final int BANDS = BAND_NAMES.length;
    static final int KICK = 0, SNARE = 1, HAT = 2;

    private final float rate;
    private final float[] ring = new float[N];
    private int ringPos = 0;
    private final float[] hann = new float[N];
    private final float[] re = new float[N], im = new float[N];
    private final float[] mag = new float[BINS], prevMag = new float[BINS];
    private final int[] bandLo = new int[BANDS], bandHi = new int[BANDS];
    private final float[] bandPeak = new float[BANDS];
    private final float[] bandSmooth = new float[BANDS];
    private float specPeakDb = -40;

    // Published results (replaced as whole arrays, so readers never see half an update)
    private volatile float[] spectrumOut = new float[LBINS];
    private final float[] lring = new float[LN], lhann = new float[LN], lre = new float[LN], lim = new float[LN];
    private int lringPos = 0;
    private volatile float[] bandsOut = new float[BANDS];
    private volatile float[] waveOut = new float[N];
    private volatile float pitchHz = 0, pitchConfidence = 0;

    // Transients
    private final float[] fluxAvg = new float[3];
    private final float[] fluxPeak = new float[3];
    private final long[] lastHit = new long[3];
    private final int[] hitCount = new int[3];
    private final float[] lastStrength = new float[3];
    private int blocks = 0;

    AlcAudioSpectrum(float rate) {
        this.rate = rate;
        for (int i = 0; i < N; i++) {
            hann[i] = (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * i / (N - 1)));
        }
        for (int i = 0; i < LN; i++) {
            lhann[i] = (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * i / (LN - 1)));
        }
        for (int b = 0; b < BANDS; b++) {
            bandLo[b] = Math.max(1, hzToBin(BAND_EDGES[b]));
            bandHi[b] = Math.max(bandLo[b] + 1, Math.min(BINS, hzToBin(BAND_EDGES[b + 1])));
            bandPeak[b] = 1e-6f;
        }
    }

    int hzToBin(float hz) {
        return Math.round(hz * N / rate);
    }

    float binToHz(int bin) {
        return bin * rate / N;
    }

    /** Frequency of a bin of the spectrum picture (spectrum()) */
    float displayBinToHz(int bin) {
        return bin * rate / LN;
    }

    /**
     * Analyse a new block of samples.
     * @param sensitivity 0..100 (shared with beat detection)
     * @param smoothing   0..100
     * @return bitmask of transients detected in this block (1 << KICK etc. - kick is reported by AlcAudio)
     */
    int process(float[] samples, int count, long now, float gain, int sensitivity, int smoothing, boolean autoGain, AlcAudioBands bandSet) {
        // 1. Ring buffer (the raw waveform)
        for (int i = 0; i < count; i++) {
            ring[ringPos] = samples[i] * gain;
            ringPos = (ringPos + 1) % N;
        }
        float[] wave = new float[N];
        for (int i = 0; i < N; i++) {
            wave[i] = ring[(ringPos + i) % N];
        }
        waveOut = wave;
        double ss = 0;
        for (int i = 0; i < count; i++) {
            float v = samples[i] * gain;
            ss += v * v;
        }
        float gate = AlcAudio.silenceGate((float) Math.sqrt(ss / Math.max(1, count)));

        // 2. FFT of the windowed waveform
        for (int i = 0; i < N; i++) {
            re[i] = wave[i] * hann[i];
            im[i] = 0;
        }
        fft(re, im);
        System.arraycopy(mag, 0, prevMag, 0, BINS);
        float maxDb = -200;
        for (int k = 0; k < BINS; k++) {
            mag[k] = (float) Math.sqrt(re[k] * re[k] + im[k] * im[k]) * (4f / N);
            float db = (float) (20 * Math.log10(mag[k] + 1e-9));
            if (db > maxDb) {
                maxDb = db;
            }
        }

        // 3. Display spectrum 0..1 across a 70 dB range under the running peak
        // never below -24 dB: in silence the window would sink to the hiss and show it as loud
        //    - from the long window (fine bass detail)
        for (int i = 0; i < count; i++) {
            lring[lringPos] = samples[i] * gain;
            lringPos = (lringPos + 1) % LN;
        }
        for (int i = 0; i < LN; i++) {
            lre[i] = lring[(lringPos + i) % LN] * lhann[i];
            lim[i] = 0;
        }
        fft(lre, lim);
        float[] lmag = new float[LBINS];
        float lmax = -200;
        for (int b = 0; b < LBINS; b++) {
            lmag[b] = (float) Math.sqrt(lre[b] * lre[b] + lim[b] * lim[b]) * (4f / LN);
            float db = (float) (20 * Math.log10(lmag[b] + 1e-9));
            if (db > lmax) {
                lmax = db;
            }
        }
        specPeakDb = Math.max(Math.max(lmax, specPeakDb - 0.05f), -24f);
        float[] spec = new float[LBINS];
        for (int b = 0; b < LBINS; b++) {
            float db = (float) (20 * Math.log10(lmag[b] + 1e-9));
            spec[b] = clamp01((db - (specPeakDb - 70)) / 70f);
        }
        spectrumOut = spec;

        // 4. Bands: mean power per band, auto-gained to 0..1 and smoothed
        float k = 1f - smoothing / 105f;
        float[] bands = new float[BANDS];
        for (int b = 0; b < BANDS; b++) {
            double p = 0;
            for (int i = bandLo[b]; i < bandHi[b]; i++) {
                p += mag[i] * mag[i];
            }
            float rms = (float) Math.sqrt(p / (bandHi[b] - bandLo[b]));
            float v;
            if (autoGain) {
                bandPeak[b] = Math.max(rms, bandPeak[b] * 0.9995f);
                v = rms / Math.max(bandPeak[b], 3e-4f);
            } else {
                v = rms * 12f;
            }
            bandSmooth[b] += (clamp01(v) * gate - bandSmooth[b]) * Math.min(1f, k * 1.3f);
            bands[b] = bandSmooth[b];
        }
        bandsOut = bands;

        // 4b. Kinseam: brightness (spectral centroid) and change (spectral flux)
        timbre(count, smoothing, autoGain, gate);

        // 5. Transients: spectral flux (rising energy) in the snare and hi-hat regions
        int hits = 0;
        // A snare/clap has a body (150-1500 Hz) as well as noise; a hi-hat is almost all top end.
        AlcAudioBands.Band kb = bandSet.bands[AlcAudioBands.KICK], sb = bandSet.bands[AlcAudioBands.SNARE], tb = bandSet.bands[AlcAudioBands.HAT];
        float fLow = flux(kb.lo, Math.max(kb.hi, 150)), fBody = flux(180, 1500), fMid = flux(sb.lo, sb.hi), fTop = flux(tb.lo, tb.hi);
        // Kinseam: the Snare band sets where the snare is heard. A high band (noise only) gets a
        // little help from the body; a wide one that reaches down already includes it.
        float snareFlux = sb.lo >= 1000 ? fMid * 0.75f + fBody * 0.25f : fMid;
        // Suppress the snare when the rise is mostly sub/bass (that's a kick)
        if (fLow > 0 && fMid < fLow * 0.6f) {
            snareFlux *= 0.25f;
        }
        // Suppress the snare when the rise is mostly top end (that's a hat)
        if (fTop > 0 && fBody < fTop * 0.35f && sb.hi < tb.lo * 1.5f) {
            snareFlux *= 0.25f;
        }
        hits |= detect(SNARE, snareFlux, now, sb.gap, sb.sensitivity);
        hits |= detect(HAT, fTop, now, tb.gap, tb.sensitivity);

        // 6. Pitch (every other block keeps the cost low)
        if ((++blocks & 1) == 0) {
            pitch(wave);
        }
        return hits;
    }

    // ------------------------------------------------------------ brightness and change

    /** Centroid and flux look at 40 Hz - 16 kHz (below is rumble, above is mostly hiss) */
    static final float TIMBRE_LO_HZ = 40, TIMBRE_HI_HZ = 16000;
    /** Brightness 0..1 is the centroid on a log scale from here (0) to here (1) */
    static final float BRIGHT_LO_HZ = 250, BRIGHT_HI_HZ = 5000;

    private volatile float centroidHz = 0, brightness = 0, change = 0;
    private float centroidSmooth = 0, brightSmooth = 0, changeSmooth = 0, changePeak = 1e-4f;
    private boolean centroidStarted = false;

    /**
     * Brightness: the spectral centroid, the "centre of mass" of the spectrum. Dark, muffled
     * sound (a kick, a filtered pad) has it low; crisp, bright sound (hats, noise, an open
     * filter) has it high. In silence it holds its last value - silence is not "dark".
     * <p>
     * Change: spectral flux over the whole range, how much the spectrum differs from the last
     * block (rises only, log-compressed). A held chord is near 0; busy, glitchy or fast-moving
     * sound is high. It jumps up quickly and settles back more slowly.
     */
    private void timbre(int count, int smoothing, boolean autoGain, float gate) {
        int lo = Math.max(1, hzToBin(TIMBRE_LO_HZ)), hi = Math.min(BINS, hzToBin(TIMBRE_HI_HZ));
        double num = 0, den = 0;
        for (int i = lo; i < hi; i++) {
            num += binToHz(i) * mag[i];
            den += mag[i];
        }
        // seconds this block covers, for time constants that don't depend on the block size
        float dt = Math.max(1, count) / rate;
        if (gate > 0.5f && den > 1e-7) {
            float c = (float) (num / den);
            // smoothing 0..100 -> 60..460 ms: a setting of 50 follows changes in about a quarter second
            float tau = 0.06f + smoothing * 0.004f;
            // smoothed on the log (brightness) scale, the way we hear it: 250 -> 500 Hz is as
            // big a step as 2.5 -> 5 kHz
            float target = brightnessOf(c), logHz = (float) Math.log(Math.max(c, 1f));
            if (!centroidStarted) {
                brightSmooth = target;
                centroidSmooth = logHz;
                centroidStarted = true;
            } else {
                float k = alpha(dt, tau);
                brightSmooth += (target - brightSmooth) * k;
                centroidSmooth += (logHz - centroidSmooth) * k;
            }
            centroidHz = (float) Math.exp(centroidSmooth);
            brightness = brightSmooth;
        }

        float f = flux(TIMBRE_LO_HZ, TIMBRE_HI_HZ) * gate;
        float v;
        if (autoGain) {
            changePeak = Math.max(f, changePeak * 0.9995f);
            v = f / Math.max(changePeak, 0.004f);
        } else {
            v = f * 8f;
        }
        v = clamp01(v);
        // up in ~20 ms, down in 150..450 ms (with Smoothing)
        float tau = v > changeSmooth ? 0.02f : 0.15f + smoothing * 0.003f;
        changeSmooth += (v - changeSmooth) * alpha(dt, tau);
        change = changeSmooth;
    }

    private static float alpha(float dt, float tau) {
        return (float) (1 - Math.exp(-dt / tau));
    }

    /** 0..1 on a log scale between BRIGHT_LO_HZ and BRIGHT_HI_HZ */
    static float brightnessOf(float hz) {
        if (hz <= 0) {
            return 0;
        }
        return clamp01((float) (Math.log(hz / BRIGHT_LO_HZ) / Math.log(BRIGHT_HI_HZ / BRIGHT_LO_HZ)));
    }

    private float flux(float loHz, float hiHz) {
        int lo = hzToBin(loHz), hi = Math.min(BINS, hzToBin(hiHz));
        double f = 0;
        for (int i = lo; i < hi; i++) {
            // Log-compressed magnitudes so quiet and loud material behave alike
            double d = Math.log1p(100 * mag[i]) - Math.log1p(100 * prevMag[i]);
            if (d > 0) {
                f += d;
            }
        }
        return (float) (f / Math.max(1, hi - lo));
    }

    private int detect(int type, float f, long now, int gapMs, int sensitivity) {
        float avg = fluxAvg[type];
        fluxAvg[type] += (f - avg) * 0.08f;
        // Recent peak, relaxing over a few seconds: hits must reach a share of it
        fluxPeak[type] = Math.max(f, fluxPeak[type] * 0.999f);
        if (now < lastHit[type]) {
            lastHit[type] = 0;
        }
        float ratio = 3.2f - sensitivity / 100f * 1.8f;          // 3.2 (strict) .. 1.4 (eager)
        float share = 0.55f - sensitivity / 100f * 0.35f;        // 0.55 (strict) .. 0.20 (eager)
        if (type == HAT) {
            share *= 0.45f;     // hats vary a lot in level (open/closed, accents under snares)
        }
        if (f > 0.01f && f > avg * ratio && f > fluxPeak[type] * share && now - lastHit[type] > gapMs) {
            lastHit[type] = now;
            hitCount[type]++;
            lastStrength[type] = clamp01(f / Math.max(fluxPeak[type], 1e-4f));
            return 1 << type;
        }
        return 0;
    }

    /** YIN-style pitch on the current window, 70-1000 Hz */
    private void pitch(float[] x) {
        double energy = 0;
        for (int i = 0; i < N; i++) {
            energy += x[i] * x[i];
        }
        if (energy / N < 1e-6) {
            pitchConfidence *= 0.8f;
            if (pitchConfidence < 0.1f) {
                pitchHz = 0;
            }
            return;
        }
        int tauMin = (int) (rate / 1000), tauMax = Math.min(N / 2, (int) (rate / 70));
        int w = N - tauMax;
        float[] d = new float[tauMax + 1];
        for (int tau = 1; tau <= tauMax; tau++) {
            double s = 0;
            for (int i = 0; i < w; i++) {
                double diff = x[i] - x[i + tau];
                s += diff * diff;
            }
            d[tau] = (float) s;
        }
        // Cumulative mean normalised difference
        double run = 0;
        float best = 1f;
        int bestTau = -1;
        float[] cm = new float[tauMax + 1];
        cm[0] = 1;
        for (int tau = 1; tau <= tauMax; tau++) {
            run += d[tau];
            cm[tau] = (float) (d[tau] * tau / Math.max(run, 1e-12));
        }
        for (int tau = tauMin; tau < tauMax; tau++) {
            if (cm[tau] < 0.15f) {
                // walk to the local minimum
                while (tau + 1 < tauMax && cm[tau + 1] < cm[tau]) {
                    tau++;
                }
                best = cm[tau];
                bestTau = tau;
                break;
            }
            if (cm[tau] < best) {
                best = cm[tau];
                bestTau = tau;
            }
        }
        if (bestTau <= 0) {
            return;
        }
        // Parabolic interpolation for sub-sample accuracy
        float t = bestTau;
        if (bestTau > 1 && bestTau < tauMax - 1) {
            float a = cm[bestTau - 1], b = cm[bestTau], c = cm[bestTau + 1];
            float den = a - 2 * b + c;
            if (Math.abs(den) > 1e-9) {
                t = bestTau + 0.5f * (a - c) / den;
            }
        }
        float conf = clamp01(1f - best);
        if (conf > 0.6f) {
            pitchHz = rate / t;
        }
        pitchConfidence += (conf - pitchConfidence) * 0.5f;
    }

    // ------------------------------------------------------------ Readers

    float[] spectrum() {
        return spectrumOut.clone();
    }

    float band(int b) {
        float[] bs = bandsOut;
        return b >= 0 && b < bs.length ? bs[b] : 0;
    }

    float range(float loHz, float hiHz) {
        float[] s = spectrumOut;
        int lo = Math.max(0, hzToBin(loHz)), hi = Math.min(BINS, Math.max(lo + 1, hzToBin(hiHz)));
        float sum = 0;
        for (int i = lo; i < hi; i++) {
            sum += s[i];
        }
        return sum / (hi - lo);
    }

    float[] waveform(float[] dst) {
        float[] w = waveOut;
        if (dst == null || dst.length != w.length) {
            return w.clone();
        }
        System.arraycopy(w, 0, dst, 0, w.length);
        return dst;
    }

    int hits(int type) {
        return hitCount[type];
    }

    long msSince(int type, long now) {
        return lastHit[type] == 0 ? Long.MAX_VALUE : now - lastHit[type];
    }

    float strength(int type) {
        return lastStrength[type];
    }

    float pitchHz() {
        return pitchHz;
    }

    float pitchConfidence() {
        return pitchConfidence;
    }

    float centroidHz() {
        return centroidHz;
    }

    float brightness() {
        return brightness;
    }

    float change() {
        return change;
    }

    // ------------------------------------------------------------- Helpers

    private static float clamp01(float v) {
        return v < 0 ? 0 : (v > 1 ? 1 : v);
    }

    /** In-place radix-2 FFT */
    private static void fft(float[] re, float[] im) {
        int n = re.length;
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1;
            for (; (j & bit) != 0; bit >>= 1) {
                j ^= bit;
            }
            j ^= bit;
            if (i < j) {
                float t = re[i];
                re[i] = re[j];
                re[j] = t;
                t = im[i];
                im[i] = im[j];
                im[j] = t;
            }
        }
        for (int len = 2; len <= n; len <<= 1) {
            double ang = -2 * Math.PI / len;
            float wr = (float) Math.cos(ang), wi = (float) Math.sin(ang);
            for (int i = 0; i < n; i += len) {
                float cr = 1, ci = 0;
                for (int j = 0; j < len / 2; j++) {
                    int a = i + j, b = a + len / 2;
                    float xr = re[b] * cr - im[b] * ci;
                    float xi = re[b] * ci + im[b] * cr;
                    re[b] = re[a] - xr;
                    im[b] = im[a] - xi;
                    re[a] += xr;
                    im[a] += xi;
                    float ncr = cr * wr - ci * wi;
                    ci = cr * wi + ci * wr;
                    cr = ncr;
                }
            }
        }
    }
}
