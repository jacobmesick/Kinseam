/*
 * Kinseam test: which animation timers Hush's Still holds.
 * Run from the repo root after ./build.sh:
 *   javac -cp dist/Kinseam.jar -d /tmp/sc tools/tests/org/alchemy/core/StillCheck.java
 *   java -Djava.awt.headless=true -cp /tmp/sc:dist/Kinseam.jar org.alchemy.core.StillCheck
 */
package org.alchemy.core;

public class StillCheck {

    static int fails;

    static void check(boolean ok, String what) {
        if (!ok) {
            fails++;
            System.out.println("FAIL: " + what);
        }
    }

    public static void main(String[] a) {
        // what a timer is, from its listener's class
        check(AlcStill.kind("org.alchemy.create.FrequencyBloom$1") == AlcStill.BRUSH, "a brush's timer");
        check(AlcStill.kind("org.alchemy.create.SilkRibbon") == AlcStill.BRUSH, "a brush that listens itself");
        check(AlcStill.kind("org.alchemy.core.AlcMusic$2") == AlcStill.BRUSH, "the music's swell moves strokes like a brush");
        check(AlcStill.kind("org.alchemy.core.AlcMotion$1") == AlcStill.MOTION, "Motion");
        check(AlcStill.kind("org.alchemy.affect.Hush$1") == AlcStill.NONE, "affects keep running (Hush itself must)");
        check(AlcStill.kind("org.alchemy.core.AlcCanvas$3") == AlcStill.NONE, "the canvas keeps running");
        check(AlcStill.kind(null) == AlcStill.NONE, "no listener");

        // what is held at each level
        check(!AlcStill.held(AlcStill.BRUSH, AlcStill.OFF, false), "off holds nothing");
        check(AlcStill.held(AlcStill.BRUSH, AlcStill.BRUSHES, false), "Brushes holds brushes");
        check(!AlcStill.held(AlcStill.MOTION, AlcStill.BRUSHES, false), "Brushes leaves Motion");
        check(AlcStill.held(AlcStill.MOTION, AlcStill.ALL, false) && AlcStill.held(AlcStill.BRUSH, AlcStill.ALL, false), "Brushes and Motion holds both");
        check(!AlcStill.held(AlcStill.NONE, AlcStill.ALL, false), "never the rest");
        check(!AlcStill.held(AlcStill.BRUSH, AlcStill.ALL, true), "nothing is held while the pen is down");

        // the switch
        AlcStill.set(AlcStill.BRUSHES);
        check(AlcStill.level() == AlcStill.BRUSHES, "set and read");
        AlcStill.set(7);
        check(AlcStill.level() == AlcStill.ALL, "clamped");
        AlcStill.set(AlcStill.OFF);

        System.out.println(fails == 0 ? "StillCheck OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
