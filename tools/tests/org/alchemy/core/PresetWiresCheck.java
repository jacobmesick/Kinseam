/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 */
package org.alchemy.core;

import java.util.Arrays;
import java.util.List;
import java.util.prefs.Preferences;

/**
 * Presets keep a brush's music wires: saveWires writes them with a marker; loadWires puts back
 * exactly those (and takes off the brush's other wires); a preset without the marker leaves
 * wires alone.
 */
public class PresetWiresCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    public static void main(String[] args) throws Exception {
        String b = "WiresTestBrush";
        AlcModulation mod = AlcModulation.get();
        List<String> sliders = Arrays.asList("Size", "Rate");
        Preferences node = Preferences.userRoot().node("org/alchemy/presetwirescheck").node("p" + System.nanoTime());
        try {
            mod.set(b + "/Size", "Kick", 40, 20);
            AlcPresets.saveWires(b, sliders, node);
            need(node.get("wires", null) != null, "a saved preset is marked as keeping wires");
            mod.remove(b + "/Size");
            mod.set(b + "/Rate", "Bass", -30, 0);
            AlcPresets.loadWires(b, sliders, node);
            AlcModulation.Binding s = mod.get(b + "/Size");
            need(s != null && "Kick".equals(s.source) && s.depth == 40 && s.smooth == 20, "loading puts the saved wire back (Kick 40 20)");
            need(mod.get(b + "/Rate") == null, "loading takes off a wire the preset doesn't have");

            Preferences old = node.parent().node("old" + System.nanoTime());
            old.putInt("s:Size", 5);
            mod.set(b + "/Rate", "Bass", -30, 0);
            AlcPresets.loadWires(b, sliders, old);
            need(mod.get(b + "/Rate") != null && mod.get(b + "/Size") != null, "a preset from before leaves wires as they are");
            old.removeNode();
        } finally {
            mod.remove(b + "/Size");
            mod.remove(b + "/Rate");
            node.removeNode();
        }
        System.out.println(fails == 0 ? "PresetWiresCheck OK" : "PresetWiresCheck FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
