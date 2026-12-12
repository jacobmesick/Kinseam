/*
 * Kinseam test: output naming and switching (Spout on Windows, Syphon on the Mac, NDI on any).
 * Run from the repo root after ./build.sh:  tools/tests/output.sh
 */
package org.alchemy.core;

import javax.swing.JToggleButton;
import org.alchemy.spout.SyphonBridge;

public class OutputCheck {

    static int fails;

    static void check(boolean ok, String what) {
        if (!ok) {
            fails++;
            System.out.println("FAIL: " + what);
        }
    }

    public static void main(String[] args) {
        int real = Alchemy.OS;
        Alchemy.OS = AlcConstants.OS_MAC;
        check("Syphon".equals(AlcSpout.outputName()), "Mac output is called Syphon, got " + AlcSpout.outputName());
        Alchemy.OS = AlcConstants.OS_WINDOWS;
        check("Spout".equals(AlcSpout.outputName()), "Windows output is called Spout, got " + AlcSpout.outputName());
        Alchemy.OS = AlcConstants.OS_LINUX;
        check("Spout".equals(AlcSpout.outputName()), "Linux output is called Spout, got " + AlcSpout.outputName());
        Alchemy.OS = real;

        // the Mac library is not there on Linux: a plain-English reason, no crash
        check(!SyphonBridge.load(), "Syphon does not load on Linux");
        check(SyphonBridge.getLoadError() != null && SyphonBridge.getLoadError().length() > 0, "Syphon load error is explained");

        // the frame pump runs while either output is on
        check(!AlcSpout.shouldPump(false, false), "pump off when both outputs are off");
        check(AlcSpout.shouldPump(true, false), "pump on for Spout/Syphon alone");
        check(AlcSpout.shouldPump(false, true), "pump on for NDI alone");
        check(AlcSpout.shouldPump(true, true), "pump on for both");

        // the Player's pad says Syphon on the Mac but keeps its MIDI key, so Sets move between machines
        JToggleButton pad = new JToggleButton("Syphon");
        AlcSpout.keepMidiName(pad);
        check("Spout".equals(AlcMidiMap.name(pad)), "MIDI name of the renamed pad stays Spout, got " + AlcMidiMap.name(pad));
        check("Syphon".equals(pad.getText()), "pad still shows Syphon");

        System.out.println(fails == 0 ? "OutputCheck OK" : "OutputCheck FAILED (" + fails + ")");
        System.exit(fails == 0 ? 0 : 1);
    }
}
