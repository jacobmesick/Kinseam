/*
 * Kinseam test: the React late delay line in front of the audio analysis.
 * Run from the repo root after ./build.sh:
 *   javac -cp dist/Kinseam.jar -d /tmp/ad tools/tests/org/alchemy/core/AudioDelayCheck.java
 *   java -Djava.awt.headless=true -cp /tmp/ad:dist/Kinseam.jar org.alchemy.core.AudioDelayCheck
 */
package org.alchemy.core;

public class AudioDelayCheck {

    static int fails;

    static void check(boolean ok, String what) {
        if (!ok) {
            fails++;
            System.out.println("FAIL: " + what);
        }
    }

    /** Feeds 0, 1, 2, ... through the delay in blocks; returns everything that came out */
    static float[] run(AlcAudioDelay d, int total, int block) {
        float[] out = new float[total];
        float[] in = new float[block];
        int n = 0;
        while (n < total) {
            int c = Math.min(block, total - n);
            for (int i = 0; i < c; i++) {
                in[i] = n + i + 1;   // 1-based, so silence (0) is easy to spot
            }
            float[] o = d.apply(in, c);
            System.arraycopy(o, 0, out, n, c);
            n += c;
        }
        return out;
    }

    public static void main(String[] a) {
        AlcAudioDelay d = new AlcAudioDelay(1000);
        float[] o = run(d, 50, 7);
        boolean same = true;
        for (int i = 0; i < 50; i++) {
            same &= o[i] == i + 1;
        }
        check(same, "delay 0: what goes in comes straight out");

        d = new AlcAudioDelay(1000);
        d.setDelay(100);
        o = run(d, 600, 64);
        boolean silent = true, late = true;
        for (int i = 0; i < 100; i++) {
            silent &= o[i] == 0;
        }
        for (int i = 100; i < 600; i++) {
            late &= o[i] == i - 100 + 1;
        }
        check(silent, "the first 100 samples out are silence");
        check(late, "then everything comes out 100 samples late");

        d = new AlcAudioDelay(1000);
        d.setDelay(5000);
        check(d.getDelay() == 1000, "never more than the buffer: " + d.getDelay());
        d.setDelay(-5);
        check(d.getDelay() == 0, "never less than 0");

        // changing the delay starts again from silence (no old sound replayed)
        d = new AlcAudioDelay(1000);
        d.setDelay(50);
        run(d, 300, 32);
        d.setDelay(20);
        o = run(d, 100, 32);
        boolean fresh = true;
        for (int i = 0; i < 20; i++) {
            fresh &= o[i] == 0;
        }
        check(fresh && o[20] == 1, "a new delay starts from silence");

        // blocks bigger than the delay
        d = new AlcAudioDelay(1000);
        d.setDelay(3);
        o = run(d, 40, 16);
        check(o[0] == 0 && o[2] == 0 && o[3] == 1 && o[39] == 37, "short delay, long blocks");

        // milliseconds to samples at 44.1 kHz
        check(AlcAudioDelay.samples(500, 44100) == 22050 && AlcAudioDelay.samples(0, 44100) == 0, "500 ms is 22050 samples");

        System.out.println(fails == 0 ? "AudioDelayCheck: all passed" : "AudioDelayCheck: " + fails + " failed");
        System.exit(fails == 0 ? 0 : 1);
    }
}
