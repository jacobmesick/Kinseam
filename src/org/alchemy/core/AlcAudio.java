/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.prefs.Preferences;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.TargetDataLine;

/**
 * Shared audio analysis for every module (Kinseam).
 *
 * One input is analysed once for the whole application. Modules read it with
 * {@code audio.getLevel()}, {@code audio.getBass()}, {@code audio.getHigh()},
 * {@code audio.getBeatCount()} and {@code audio.getBpm()}, or register a
 * {@link BeatListener}. The engine starts the first time a module calls
 * {@link #use()} or the Audio panel is opened, and its settings are remembered.
 */
public final class AlcAudio {

    /** Called on the audio thread when a beat is detected - keep it quick. */
    public interface BeatListener {

        void beat(int beatCount, float strength);
    }

    /** Drum-hit types for {@link TransientListener} */
    public static final int KICK = AlcAudioSpectrum.KICK, SNARE = AlcAudioSpectrum.SNARE, HAT = AlcAudioSpectrum.HAT;

    /** Called on the audio thread for each kick, snare or hi-hat hit - keep it quick. */
    public interface TransientListener {

        void hit(int type, float strength);
    }

    private static final AlcAudio INSTANCE = new AlcAudio();
    private static final float RATE = 44100f;

    public static AlcAudio get() {
        return INSTANCE;
    }

    private final Preferences prefs = Preferences.userRoot().node("org/alchemy/audio");

    // ---- Settings (persisted)
    private volatile String inputName;
    private volatile int sensitivity;   // 0..100  higher = more beats
    private volatile int beatGapMs;     // minimum time between beats
    private volatile int gain;          // percent, 25..400
    private volatile boolean autoGain;
    private volatile int bassHz;        // low-pass cutoff for "bass"
    private volatile int smoothing;     // 0..100

    // ---- Live values
    private volatile float level, bass, high;
    /** Kinseam Songs: loudness before auto-gain (0..1 RMS) */
    private volatile float rawLevel;
    private volatile int beatCount;
    private volatile long lastBeatTime;
    private volatile float bpm;
    private volatile String status = "Off";

    private final List<BeatListener> beatListeners = new CopyOnWriteArrayList<BeatListener>();
    private final List<TransientListener> transientListeners = new CopyOnWriteArrayList<TransientListener>();
    private final AlcAudioSpectrum spectrum = new AlcAudioSpectrum(RATE);
    /** Kinseam: band ranges, drum sensitivity and gaps, smoothing (the Audio panel) */
    private static final AlcAudioBands BANDS = AlcAudioBands.get();
    private Thread thread;
    private volatile boolean running;
    /** Kinseam: React late - the sound is held back this long before Kinseam listens to it */
    public static final int MAX_REACT_LATE_MS = 2000;
    private final AlcAudioDelay delayLine = new AlcAudioDelay(AlcAudioDelay.samples(MAX_REACT_LATE_MS, RATE));
    private int reactLateMs;

    private AlcAudio() {
        inputName = prefs.get("input", null);
        sensitivity = prefs.getInt("sensitivity", 50);
        beatGapMs = prefs.getInt("beatGap", 180);
        gain = prefs.getInt("gain", 100);
        autoGain = prefs.getBoolean("autoGain", true);
        bassHz = prefs.getInt("bassHz", 140);
        smoothing = prefs.getInt("smoothing", 40);
        reactLateMs = clamp(prefs.getInt("reactLate", 0), 0, MAX_REACT_LATE_MS);
        delayLine.setDelay(AlcAudioDelay.samples(reactLateMs, RATE));
    }

    // ================================================================ API

    /** Make sure the engine is running (call from a module's setup). */
    public synchronized void use() {
        if (!running) {
            start();
        }
    }

    /** Loudness before auto-gain - for telling silence from sound */
    public float getRawLevel() {
        return rawLevel;
    }

    /** Overall loudness, 0..1 */
    public float getLevel() {
        return level;
    }

    /** Low-frequency energy (kick, bassline), 0..1 */
    public float getBass() {
        return bass;
    }

    /** High-frequency energy (hats, snares, vocals' air), 0..1 */
    public float getHigh() {
        return high;
    }

    /** Increments once per detected beat - compare with a stored value to catch new beats */
    public int getBeatCount() {
        return beatCount;
    }

    /** Milliseconds since the last beat (large if none yet) */
    public long msSinceBeat() {
        return lastBeatTime == 0 ? Long.MAX_VALUE : AlcTime.ms() - lastBeatTime;
    }

    /** Estimated tempo from recent beats, or 0 if unknown */
    public float getBpm() {
        return bpm;
    }

    public boolean isRunning() {
        return running;
    }

    public String getStatus() {
        return status;
    }

    public void addBeatListener(BeatListener l) {
        if (AlcPreviewSandbox.current != null) {
            AlcPreviewSandbox.current.audioListeners.add(l);
        }
        beatListeners.add(l);
    }

    public void removeBeatListener(BeatListener l) {
        beatListeners.remove(l);
    }

    public void addTransientListener(TransientListener l) {
        if (AlcPreviewSandbox.current != null) {
            AlcPreviewSandbox.current.audioListeners.add(l);
        }
        transientListeners.add(l);
    }

    public void removeTransientListener(TransientListener l) {
        transientListeners.remove(l);
    }

    // ------------------------------------------------- Engine v2 readers

    /** Spectrum magnitudes 0..1 for {@link #getSpectrumSize()} linear-frequency bins (0 Hz to 22 kHz) */
    public float[] getSpectrum() {
        return spectrum.spectrum();
    }

    public int getSpectrumSize() {
        return AlcAudioSpectrum.LBINS;
    }

    /** Frequency in Hz at the centre of a spectrum bin */
    public float getSpectrumHz(int bin) {
        return spectrum.displayBinToHz(bin);
    }

    /** Eight EQ bands: 0 Sub, 1 Bass, 2 Low mid, 3 Mid, 4 Upper mid, 5 Presence, 6 Brilliance, 7 Air */
    public int getBandCount() {
        return AlcAudioSpectrum.BANDS;
    }

    /** Energy of an EQ band, 0..1 (auto-gained and smoothed) */
    public float getBand(int band) {
        return spectrum.band(band);
    }

    public String getBandName(int band) {
        return AlcAudioSpectrum.BAND_NAMES[band];
    }

    /** Lower and upper edge of a band in Hz */
    public float getBandLowHz(int band) {
        return AlcAudioSpectrum.BAND_EDGES[band];
    }

    public float getBandHighHz(int band) {
        return AlcAudioSpectrum.BAND_EDGES[band + 1];
    }

    /** Average spectrum level between two frequencies, 0..1 */
    public float getRange(float lowHz, float highHz) {
        return spectrum.range(lowHz, highHz);
    }

    /** The latest raw waveform, {@link #getWaveformSize()} samples from -1 to 1 (oldest first).
     *  Pass an array to reuse it, or null for a new one. */
    public float[] getWaveform(float[] reuse) {
        return spectrum.waveform(reuse);
    }

    public int getWaveformSize() {
        return AlcAudioSpectrum.N;
    }

    /** Kick drum hits (the same as beats) */
    public int getKickCount() {
        return beatCount;
    }

    /** Snare/clap hits detected so far - compare with a stored value to catch new ones */
    public int getSnareCount() {
        return spectrum.hits(SNARE);
    }

    /** Hi-hat/shaker hits detected so far */
    public int getHatCount() {
        return spectrum.hits(HAT);
    }

    public long msSinceSnare() {
        return spectrum.msSince(SNARE, AlcTime.ms());
    }

    public long msSinceHat() {
        return spectrum.msSince(HAT, AlcTime.ms());
    }

    /** Dominant pitch in Hz (70-1000 Hz), or 0 when there is no clear pitch */
    public float getPitch() {
        return spectrum.pitchHz();
    }

    /** How sure the pitch is, 0..1 */
    public float getPitchConfidence() {
        return spectrum.pitchConfidence();
    }

    /** Pitch on a musical (logarithmic) scale: 0 = 70 Hz, 1 = 1000 Hz */
    public float getPitchNormalized() {
        float p = spectrum.pitchHz();
        if (p <= 0) {
            return 0;
        }
        float v = (float) (Math.log(p / 70.0) / Math.log(1000.0 / 70.0));
        return Math.max(0f, Math.min(1f, v));
    }

    /**
     * Kinseam: how bright the sound is, 0..1 - the spectral centroid on a log scale
     * (0 = 250 Hz or lower: dark, muffled; 1 = 5 kHz or higher: crisp, airy). Works on any
     * music, melody or not. Holds its last value in silence.
     */
    public float getBrightness() {
        return spectrum.brightness();
    }

    /** Kinseam: the spectral centroid in Hz (the spectrum's "centre of mass"), 0 before any sound */
    public float getCentroidHz() {
        return spectrum.centroidHz();
    }

    /**
     * Kinseam: how fast the sound is changing, 0..1 (spectral flux). Near 0 on a held chord or
     * pad, high on busy, glitchy or fast-moving sound. Rises quickly, settles slowly.
     */
    public float getFlux() {
        return spectrum.change();
    }

    // ---------------------------------------------------------- Inputs

    private static AudioFormat format() {
        return new AudioFormat(RATE, 16, 1, true, false);
    }

    /** Names of every input that can be recorded from */
    public List<String> getInputNames() {
        List<String> names = new ArrayList<String>();
        DataLine.Info want = new DataLine.Info(TargetDataLine.class, format());
        for (Mixer.Info mi : AudioSystem.getMixerInfo()) {
            try {
                if (AudioSystem.getMixer(mi).isLineSupported(want)) {
                    names.add(mi.getName());
                }
            } catch (Exception ex) {
            }
        }
        return names;
    }

    /** The input the user last chose (kept even while that device is unplugged) */
    public String getSavedInputName() {
        return prefs.get("input", null);
    }

    public String getInputName() {
        return inputName;
    }

    public synchronized void setInputName(String name) {
        inputName = name;
        prefs.put("input", name);
        if (running) {
            stop();
            start();
        }
    }

    // ---------------------------------------------------------- Settings

    public int getSensitivity() {
        return BANDS.bands[AlcAudioBands.KICK].sensitivity;
    }

    public void setSensitivity(int v) {
        BANDS.setSensitivity(AlcAudioBands.KICK, v);
    }

    public int getBeatGap() {
        return BANDS.bands[AlcAudioBands.KICK].gap;
    }

    public void setBeatGap(int ms) {
        BANDS.setGap(AlcAudioBands.KICK, ms);
    }

    public int getGain() {
        return gain;
    }

    public void setGain(int percent) {
        gain = clamp(percent, 25, 400);
        prefs.putInt("gain", gain);
    }

    public boolean isAutoGain() {
        return autoGain;
    }

    public void setAutoGain(boolean on) {
        autoGain = on;
        prefs.putBoolean("autoGain", on);
    }

    /** Kinseam: how late (ms) every reaction to the music comes, for a stream that lags the sound */
    public int getReactLate() {
        return reactLateMs;
    }

    public void setReactLate(int ms) {
        ms = clamp(ms, 0, MAX_REACT_LATE_MS);
        if (ms == reactLateMs) {
            return;
        }
        reactLateMs = ms;
        prefs.putInt("reactLate", ms);
        delayLine.setDelay(AlcAudioDelay.samples(ms, RATE));
    }

    public int getBassHz() {
        return Math.round(BANDS.bands[AlcAudioBands.BASS].hi);
    }

    public void setBassHz(int hz) {
        AlcAudioBands.Band b = BANDS.bands[AlcAudioBands.BASS];
        BANDS.setRange(AlcAudioBands.BASS, b.lo, clamp(hz, 40, 400));
    }

    public int getSmoothing() {
        return BANDS.getSmoothing();
    }

    public void setSmoothing(int v) {
        BANDS.setSmoothing(v);
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    // ====================================================== Engine

    private synchronized void start() {
        if (Alchemy.HELPER) {
            return;   // it is given its sound
        }
        // Demo mode for testing without music: java -Dalchemy.audioDemo=true ...
        if (Boolean.getBoolean("alchemy.audioDemo")) {
            inputName = "Demo drum loop";
            running = true;
            status = "Demo drum loop (128 BPM)";
            thread = new Thread("Alchemy audio demo") {

                @Override
                public void run() {
                    demo();
                }
            };
            thread.setDaemon(true);
            thread.start();
            return;
        }
        List<String> names = getInputNames();
        String pick = null;
        String want = prefs.get("input", inputName);   // Kinseam: the saved choice comes first
        if (want != null && names.contains(want)) {
            pick = want;
        } else if (inputName != null && names.contains(inputName)) {
            pick = inputName;
        }
        if (pick == null) {
            // Prefer a Voicemeeter output bus (the mix) over a microphone
            for (String n : names) {
                if (n.toLowerCase().contains("voicemeeter out")) {
                    pick = n;
                    break;
                }
            }
        }
        if (pick == null && !names.isEmpty()) {
            pick = names.get(0);
        }
        if (pick == null) {
            status = "No audio inputs found";
            return;
        }
        inputName = pick;
        final String chosen = pick;
        running = true;
        status = "Listening";
        thread = new Thread("Alchemy audio") {

            @Override
            public void run() {
                listen(chosen);
            }
        };
        thread.setDaemon(true);
        thread.start();
    }

    private synchronized void stop() {
        running = false;
        if (thread != null) {
            try {
                thread.join(500);
            } catch (InterruptedException ex) {
            }
            thread = null;
        }
        level = bass = high = rawLevel = 0;
        status = "Off";
    }

    // Kinseam: a video render (AlcRender) feeds the mix through process() itself
    private boolean listeningBeforeRender;

    synchronized void pauseForRender() {
        listeningBeforeRender = running;
        stop();
        status = "Rendering a video";
    }

    synchronized void resumeAfterRender() {
        level = bass = high = rawLevel = 0;
        status = "Off";
        if (listeningBeforeRender) {
            start();
        }
    }

    private Mixer.Info find(String name) {
        for (Mixer.Info mi : AudioSystem.getMixerInfo()) {
            if (mi.getName().equals(name)) {
                return mi;
            }
        }
        return null;
    }

    /** Synthetic kick / snare / hi-hat loop with a melody, in real time */
    private void demo() {
        java.util.Random r = new java.util.Random();
        float[] buf = new float[512];
        double t = 0, beat = 60 / 128.0;
        double[] notes = {220, 330, 440, 262};
        double p1 = 0, p2 = 0;
        long start = AlcTime.ms();
        // -Dalchemy.audioDemoBreak=8,6 : 8 s of the loop, then 6 s almost silent, again and again (for testing Hush)
        double breakOn = 0, breakOff = 0;
        String br = System.getProperty("alchemy.audioDemoBreak");
        if (br != null && br.indexOf(',') > 0) {
            try {
                breakOn = Double.parseDouble(br.substring(0, br.indexOf(',')).trim());
                breakOff = Double.parseDouble(br.substring(br.indexOf(',') + 1).trim());
            } catch (NumberFormatException ex) {
                breakOn = 0;
            }
        }
        while (running) {
            for (int i = 0; i < 512; i++, t += 1 / RATE) {
                double pb = t % beat;
                int bi = (int) (t / beat);
                double kick = Math.exp(-pb * 18) * Math.sin(2 * Math.PI * (50 + 90 * Math.exp(-pb * 30)) * pb);
                double snare = (bi % 2 == 1) ? Math.exp(-pb * 25) * ((r.nextDouble() * 2 - 1) * 0.8 + 0.3 * Math.sin(2 * Math.PI * 190 * pb)) : 0;
                double nz = r.nextDouble() * 2 - 1, h1 = nz - p1, h2 = h1 - p2;
                p1 = nz;
                p2 = h1;
                double hat = Math.exp(-(t % (beat / 2)) * 120) * h2 * 0.5;
                double note = notes[(int) (t / (beat * 4)) % 4];
                buf[i] = (float) (0.55 * kick + 0.35 * snare + 0.12 * hat + 0.18 * Math.sin(2 * Math.PI * note * t));
                if (breakOn > 0 && t % (breakOn + breakOff) >= breakOn) {
                    buf[i] *= 0.02f;
                }
            }
            long due = start + (long) (t * 1000);
            long wait = due - AlcTime.ms();
            if (wait > 0) {
                try {
                    Thread.sleep(wait);
                } catch (InterruptedException ex) {
                }
            }
            process(delayLine.apply(buf, 512), 512, AlcTime.ms());
        }
    }

    private void listen(String name) {
        TargetDataLine line = null;
        try {
            Mixer.Info mi = find(name);
            AudioFormat fmt = format();
            line = (TargetDataLine) AudioSystem.getMixer(mi).getLine(new DataLine.Info(TargetDataLine.class, fmt));
            line.open(fmt, 4096);
            line.start();

            byte[] buf = new byte[1024];             // 512 samples = 11.6 ms
            float[] samples = new float[512];
            while (running) {
                int n = line.read(buf, 0, buf.length);
                int count = n / 2;
                for (int i = 0; i < count; i++) {
                    samples[i] = ((buf[2 * i + 1] << 8) | (buf[2 * i] & 0xff)) / 32768f;
                }
                process(delayLine.apply(samples, count), count, AlcTime.ms());
            }
        } catch (Exception ex) {
            status = "Input unavailable: " + name;
            running = false;
        } finally {
            if (line != null) {
                line.stop();
                line.close();
            }
        }
    }


    // ---- Analysis state
    private float lp, hpPrev, hpOut, bhPrev, bhOut, klp, khPrev, khOut, kickPeak = 0.05f, kickAvg;
    private float peak = 0.05f, bassPeak = 0.05f, highPeak = 0.05f;
    private float bassAvg;
    private final long[] beatTimes = new long[9];
    private int beatTimesCount;

    /** Analyse one block of mono samples (-1..1). Package-visible for testing. */
    void process(float[] samples, int count, long now) {
        if (count == 0) {
            return;
        }
        AlcReplay.sound(samples, count, now);   // Kinseam: the replay buffer keeps what the brushes hear
        AlcAudioBands.Band bb = BANDS.bands[AlcAudioBands.BASS], kb = BANDS.bands[AlcAudioBands.KICK];
        // Bass and Kick: each a band-pass (high-pass at lo, low-pass at hi); Highs: high-pass at lo
        float lpA = (float) (1 - Math.exp(-2 * Math.PI * bb.hi / RATE));
        float bhA = (float) Math.exp(-2 * Math.PI * bb.lo / RATE);
        float klA = (float) (1 - Math.exp(-2 * Math.PI * kb.hi / RATE));
        float khA = (float) Math.exp(-2 * Math.PI * kb.lo / RATE);
        float hpA = (float) Math.exp(-2 * Math.PI * BANDS.bands[AlcAudioBands.HIGHS].lo / RATE);
        float g = gain / 100f;
        int smoothing = BANDS.getSmoothing();
        double sum = 0, bsum = 0, hsum = 0, ksum = 0;
        for (int i = 0; i < count; i++) {
            float s = samples[i] * g;
            lp += lpA * (s - lp);
            bhOut = bhA * (bhOut + lp - bhPrev);
            bhPrev = lp;
            klp += klA * (s - klp);
            khOut = khA * (khOut + klp - khPrev);
            khPrev = klp;
            hpOut = hpA * (hpOut + s - hpPrev);
            hpPrev = s;
            sum += s * s;
            bsum += bhOut * bhOut;
            ksum += khOut * khOut;
            hsum += hpOut * hpOut;
        }
        float rms = (float) Math.sqrt(sum / count);
        rawLevel = rms;
        float brms = (float) Math.sqrt(bsum / count);
        float hrms = (float) Math.sqrt(hsum / count);
        float krms = (float) Math.sqrt(ksum / count);
        // Silence gate: below about -60 dB nothing is playing, so auto-gain must not
        // blow the hiss of an idle input up to full scale
        float gate = silenceGate(rms);
        float kv = autoGain ? krms / Math.max(kickPeak = Math.max(krms, kickPeak * 0.9995f), 0.02f) : krms * 4f;
        kv = Math.min(1f, kv) * gate;

        float l, b, h;
        if (autoGain) {
            // Peaks jump up instantly and relax slowly, so quiet and loud tracks both fill 0..1
            peak = Math.max(rms, peak * 0.9995f);
            bassPeak = Math.max(brms, bassPeak * 0.9995f);
            highPeak = Math.max(hrms, highPeak * 0.9995f);
            // the floors stop the gain climbing without end while it is quiet
            l = rms / Math.max(peak, 0.03f);
            b = brms / Math.max(bassPeak, 0.02f);
            h = hrms / Math.max(highPeak, 0.005f);
        } else {
            l = rms * 3f;
            b = brms * 4f;
            h = hrms * 8f;
        }
        l = Math.min(1f, l) * gate;
        b = Math.min(1f, b) * gate;
        h = Math.min(1f, h) * gate;

        // Smoothing: 0 = instant, 100 = very slow
        float k = 1f - smoothing / 105f;
        level += (l - level) * k;
        bass += (b - bass) * Math.min(1f, k * 1.5f);
        high += (h - high) * k;

        // Beat (kick): the kick band jumps well above its recent average
        int sensitivity = kb.sensitivity, beatGapMs = kb.gap;
        bassAvg += (b - bassAvg) * 0.05f;
        kickAvg += (kv - kickAvg) * 0.05f;
        if (now < lastBeatTime) {
            lastBeatTime = 0;   // clock jumped backwards
        }
        float ratio = 2.0f - sensitivity / 100f * 0.9f;     // 2.0 (strict) .. 1.1 (eager)
        float floor = 0.5f - sensitivity / 100f * 0.35f;    // 0.5 .. 0.15
        if (kv > floor && kv > kickAvg * ratio && now - lastBeatTime > beatGapMs) {
            float strength = Math.min(1f, kv / Math.max(kickAvg, 0.05f) / 3f);
            lastBeatTime = now;
            beatCount++;
            System.arraycopy(beatTimes, 0, beatTimes, 1, beatTimes.length - 1);
            beatTimes[0] = now;
            beatTimesCount = Math.min(beatTimesCount + 1, beatTimes.length);
            bpm = estimateBpm(beatTimes, beatTimesCount);
            for (BeatListener bl : beatListeners) {
                try {
                    bl.beat(beatCount, strength);
                } catch (Exception ex) {
                }
            }
            fireHit(KICK, strength);
        }

        // Kinseam: song sections (breakdown, build, drop) follow the raw bands, before auto-gain
        AlcAudioSections.get().feed(now, AlcAudioClock.get().msSinceTick(1), rms * gate, brms * gate, hrms * gate,
                lastBeatTime == now, count / RATE * 1000f);

        // Engine v2: spectrum, bands, waveform, snare/hat transients, pitch
        int hits = spectrum.process(samples, count, now, g, sensitivity, smoothing, autoGain, BANDS);
        if ((hits & (1 << SNARE)) != 0) {
            fireHit(SNARE, spectrum.strength(SNARE));
        }
        if ((hits & (1 << HAT)) != 0) {
            fireHit(HAT, spectrum.strength(HAT));
        }
    }

    private void fireHit(int type, float strength) {
        for (TransientListener tl : transientListeners) {
            try {
                tl.hit(type, strength);
            } catch (Exception ex) {
            }
        }
    }

    /** 0 below -60 dB (silence, input hiss), 1 above -52 dB, smooth in between */
    static float silenceGate(float rms) {
        float t = (rms - 0.001f) / 0.0015f;
        t = t < 0 ? 0 : t > 1 ? 1 : t;
        return t * t * (3 - 2 * t);
    }

    private static float estimateBpm(long[] times, int count) {
        if (count < 4) {
            return 0;
        }
        long[] gaps = new long[count - 1];
        for (int i = 0; i < count - 1; i++) {
            gaps[i] = times[i] - times[i + 1];
        }
        Arrays.sort(gaps);
        double median = gaps[gaps.length / 2];
        if (median <= 0) {
            return 0;
        }
        double b = 60000.0 / median;
        // Fold into the usual dance range
        while (b < 70) {
            b *= 2;
        }
        while (b > 190) {
            b /= 2;
        }
        return (float) b;
    }
}
