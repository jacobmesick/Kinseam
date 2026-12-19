package org.alchemy.core;

import java.io.File;
import java.util.Arrays;

/** Clips: a MIDI pad key for recording, and one per clip */
public class ClipKeysCheck {

    static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
        System.out.println("ok   " + what);
    }

    public static void main(String[] args) throws Exception {
        File dir = new File(System.getProperty("java.io.tmpdir"), "clipkeys-" + System.nanoTime());
        System.setProperty("kinseam.clipsDir", dir.getPath());
        for (String n : new String[]{"Logo", "Eye"}) {
            AlcClip c = new AlcClip();
            c.name = n;
            AlcClip.save(c);
        }
        check(AlcClips.midiKeys().equals(Arrays.asList("cliprecord", "clip:Eye", "clip:Logo")),
                "a pad for Record clip, then one per clip: " + AlcClips.midiKeys());
        AlcClip.delete("Eye");
        check(AlcClips.midiKeys().equals(Arrays.asList("cliprecord", "clip:Logo")), "a deleted clip loses its pad");
        System.out.println("ClipKeysCheck OK");
    }
}
