/*
 * Kinseam test: AlcPalettes reads the Colour Palette window's palettes.
 * Run from the repo root after ./build.sh:
 *   javac -cp dist/Kinseam.jar -d /tmp/pc tools/tests/org/alchemy/core/PaletteCheck.java
 *   java -Djava.awt.headless=true -cp /tmp/pc:dist/Kinseam.jar org.alchemy.core.PaletteCheck
 */
package org.alchemy.core;

import java.awt.Color;
import java.util.List;
import java.util.prefs.Preferences;

public class PaletteCheck {

    static int fails;

    static void check(boolean ok, String what) {
        if (!ok) {
            fails++;
            System.out.println("FAIL: " + what);
        }
    }

    public static void main(String[] a) throws Exception {
        List<Color> p = AlcPalettes.parse("#ff0000, #00ff00,bad,#12");
        check(p.size() == 2, "parse keeps 2 good colours, got " + p.size());
        check(p.size() > 1 && p.get(0).equals(Color.RED) && p.get(1).equals(Color.GREEN), "parse colours red, green");
        check(AlcPalettes.parse("").isEmpty(), "parse empty");
        Preferences node = Preferences.userRoot().node("org/alchemy/palettes");
        node.put("ZZ test", "#010203");
        try {
            check(AlcPalettes.names().contains("ZZ test"), "names has ZZ test");
            List<Color> c = AlcPalettes.colours("ZZ test");
            check(c != null && c.size() == 1 && c.get(0).equals(new Color(1, 2, 3)), "colours of ZZ test");
            check(AlcPalettes.colours("nope") == null, "missing palette is null");
            for (String n : AlcPalettes.names()) {
                check(!n.startsWith("~"), "no ~ keys in names");
            }
            final int[] runs = {0};
            AlcPalettes.addListener(new Runnable() {

                public void run() {
                    runs[0]++;
                }
            });
            AlcPalettes.changed();
            check(runs[0] == 1, "listener ran once, ran " + runs[0]);
        } finally {
            node.remove("ZZ test");
        }
        if (fails > 0) {
            System.exit(1);
        }
        System.out.println("PaletteCheck OK");
    }
}
