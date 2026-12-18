package org.alchemy.core;

import java.io.File;
import java.util.List;

/** Checks AlcRender's frame and sample bookkeeping and the Render window's time field. Prints RENDER MATH OK. */
public class RenderMathCheck {
    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    public static void main(String[] a) {
        for (int fps : new int[]{24, 25, 30, 60}) {
            long sum = 0;
            for (int f = 0; f < fps * 60; f++) {
                sum += AlcRender.samplesFor(f, fps);
            }
            need(sum == 60L * AlcRender.RATE, "a minute at " + fps + " fps uses exactly a minute of samples (" + sum + ")");
        }
        need(AlcRender.framesFor(10000, 2000, 30) == 360, "10 s of songs + 2 s tail at 30 fps = 360 frames");
        need(AlcRender.framesFor(1001, 0, 25) == 26, "a part frame counts as a frame");
        need(AlcRenderWindow.parseOffset("1:30") == 90000, "1:30 is 90 s");
        need(AlcRenderWindow.parseOffset("90") == 90000, "90 is 90 s");
        need(AlcRenderWindow.parseOffset("1:02:03.5") == 3723500, "1:02:03.5");
        need(AlcRenderWindow.parseOffset("abc") == -1 && AlcRenderWindow.parseOffset("-5") == -1, "nonsense and negatives are refused");
        List<String> enc = AlcRender.encodeCommand("ffmpeg", 640, 360, 25, 300, new File("mix.wav"), 2000, new File("o.mp4"));
        int t = enc.indexOf("-t");
        need(t > 0 && enc.get(t + 1).equals("12.000"), "the video is cut to its frames (300 at 25 fps = 12 s), not to the mix");
        need(enc.contains("-ss") && enc.get(enc.indexOf("-ss") + 1).equals("2.000"), "the mix's sound starts at the offset");
        List<String> dec = AlcRender.decodeCommand("ffmpeg", new File("mix.wav"), 1500);
        need(dec.get(dec.indexOf("-ss") + 1).equals("1.500") && dec.contains("s16le"), "the analysis reads the mix from the offset, as 16-bit samples");
        need(!AlcTime.isVirtual() && Math.abs(AlcTime.ms() - System.currentTimeMillis()) < 50, "AlcTime is the computer's clock normally");
        AlcTime.setVirtual(1234);
        need(AlcTime.isVirtual() && AlcTime.ms() == 1234, "and the render's clock while rendering");
        AlcTime.setVirtual(-1);
        need(!AlcTime.isVirtual(), "and back");
        System.out.println(fails == 0 ? "RENDER MATH OK" : "RENDER MATH FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
