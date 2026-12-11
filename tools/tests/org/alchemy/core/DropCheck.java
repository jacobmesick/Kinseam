package org.alchemy.core;

import java.util.Random;

/**
 * A synthetic dance track through the real audio engine: does the drop land where it should?
 * Build Kinseam (./build.sh), then from the repo root:
 *   javac -cp dist/Kinseam.jar -d /tmp/dc tools/tests/org/alchemy/core/DropCheck.java
 *   java -Djava.awt.headless=true -cp /tmp/dc:dist/Kinseam.jar org.alchemy.core.DropCheck
 * Drop times are in bars of the music (the drop is at the whole number), for Sure and Fast.
 */
public class DropCheck {
    static final float R = 44100f;
    static final double BPM = 128, BEAT = 60.0 / BPM, BAR = 4 * BEAT;
    static Random rnd = new Random(7);
    static double gainAll = 1;

    /** sections: list of {startBar, kind} kind 0 full, 1 breakdown, 2 build (riser), 3 fake-out kick, 4 kick-roll build */
    static int[][] plan;
    static int kindAt(double t) {
        int bar = (int) (t / BAR), k = 0;
        for (int[] p : plan) if (bar >= p[0]) k = p[1];
        return k;
    }

    static float sample(double t) {
        int kind = kindAt(t);
        double inBeat = t % BEAT, inBar = t % BAR;
        double s = 0;
        boolean kick = kind == 0 || (kind == 3 && inBar < BEAT);   // fake-out: one kick per bar, no bass
        double kt = inBeat;
        if (kind == 4) {   // kick roll: quarters, eighths, then sixteenths over 4 bars, no bassline
            int barIn = (int) ((t / BAR) % 4);
            double step = barIn < 2 ? BEAT : barIn < 3 ? BEAT / 2 : BEAT / 4;
            kick = true; kt = t % step;
        }
        if (kick && kt < 0.18) {
            double f = 50 + 90 * Math.exp(-kt * 30);
            s += 0.55 * Math.exp(-kt * 14) * Math.sin(2 * Math.PI * f * kt);
        }
        if (kind == 0) {   // rolling bassline on the off-beats
            double off = (t + BEAT / 2) % BEAT;
            s += 0.30 * Math.exp(-off * 6) * Math.sin(2 * Math.PI * 55 * t);
        }
        // pad all the way through
        s += 0.06 * Math.sin(2 * Math.PI * 220 * t) + 0.05 * Math.sin(2 * Math.PI * 330 * t);
        // hats
        double h8 = t % (BEAT / 2);
        if (kind != 1 && h8 < 0.02) s += (rnd.nextDouble() * 2 - 1) * 0.12 * (1 - h8 / 0.02);
        if (kind == 2) {   // riser: noise sweeping up and getting louder over the section
            double x = ((t / BAR) % 4) / 4.0;
            s += (rnd.nextDouble() * 2 - 1) * 0.04 * (1 + 4 * x);
            if (t % (BEAT / 4) < 0.03) s += (rnd.nextDouble() * 2 - 1) * 0.15 * x;   // snare roll
        }
        if (kind == 1 || kind == 3) s *= 0.9;
        return (float) (s * gainAll);
    }

    static String run(String name, int[][] p, double gain, double secs) {
        plan = p; gainAll = gain;
        AlcAudio a = AlcAudio.get();
        AlcAudioSections sec = AlcAudioSections.get();
        sec.reset();
        AlcAudioSections.testBarMs = Math.round(BAR * 1000);
        float[] b = new float[512];
        long sampleNo = 0;
        int lastSection = -1, drops = sec.getDropCount();
        StringBuilder out = new StringBuilder(name + "\n");
        while (sampleNo / R < secs) {
            for (int i = 0; i < 512; i++) b[i] = sample((sampleNo + i) / R);
            long now = 1_000_000 + Math.round(sampleNo * 1000 / R);
            a.process(b, 512, now);
            double tb = (sampleNo / R) / BAR;
            if (sec.getSection() != lastSection) {
                lastSection = sec.getSection();
                out.append(String.format("  bar %6.2f  %s%n", tb, sec.getSectionName()));
            }
            sampleNo += 512;
        }
        out.append("  drops: " + (sec.getDropCount() - drops) + "\n");
        return out.toString();
    }

    public static void main(String[] x) {
        for (boolean fast : new boolean[]{false, true}) { AlcAudioSections.get().setFast(fast); System.out.println("===== " + (fast ? "FAST" : "SURE")); suite(); }
        AlcAudioSections.get().setFast(false);
    }
    static void suite() {
        // full 16, breakdown 8, build 4, drop at bar 28
        AlcAudioSections.get().arm("Test scene");
        System.out.print(run("A: 16 full, 8 breakdown, 4 build, drop at bar 28", new int[][]{{0,0},{16,1},{24,2},{28,0}}, 1, 36 * BAR));
        System.out.println("  armed after the drop: " + AlcAudioSections.get().getArmed() + " (expect null: one shot)");
        System.out.print(run("B: same track, 6x quieter (gain must not matter)", new int[][]{{0,0},{16,1},{24,2},{28,0}}, 1 / 6.0, 36 * BAR));
        System.out.print(run("C: breakdown with a lone kick each bar (fake-out), drop at bar 26", new int[][]{{0,0},{16,3},{26,0}}, 1, 34 * BAR));
        System.out.print(run("D: no breakdown at all, 40 bars (expect no drops)", new int[][]{{0,0}}, 1, 40 * BAR));
        System.out.print(run("F: breakdown 4 bars, kick-roll build 4 bars, drop at bar 24", new int[][]{{0,0},{16,1},{20,4},{24,0}}, 1, 32 * BAR));
        System.out.print(run("E: short 2-bar breakdown, drop at bar 18", new int[][]{{0,0},{16,1},{18,0}}, 1, 26 * BAR));
        // cost
        long t0 = System.nanoTime(); AlcAudioSections s = AlcAudioSections.get();
        for (int i = 0; i < 1_000_000; i++) s.feed(5_000_000L + i * 12, (i * 12) % 1875, 0.1f, 0.05f, 0.02f, i % 40 == 0, 11.6f);
        System.out.printf("cost: %.4f ms per block%n", (System.nanoTime() - t0) / 1e6 / 1_000_000);
    }
}
