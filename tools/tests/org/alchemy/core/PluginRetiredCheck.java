package org.alchemy.core;

/** Which module files AlcPlugins leaves out: Alchemy's own brushes and affects, and nothing of Kinseam's. */
public class PluginRetiredCheck {

    static int bad;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            bad++;
        }
    }

    public static void main(String[] args) {
        for (String f : new String[]{"create.shapes-1.0.11", "create.typeShapes-1.0.9", "create.xShapes-1.0.5", "affect.gradient-1.0.1",
            "affect.shapeSwap-1.0.0", "affect.smooth-1.0.0"}) {
            need(AlcPlugins.isRetired("org.alchemy." + f + ".zip"), f + " is left out");
        }
        for (String f : new String[]{"org.alchemy.core-1.0.5.zip", "org.alchemy.create.line-1.0.0.zip", "org.alchemy.affect.mirror-2.0.0.zip",
            "org.alchemy.create.spinShapes-1.0.0.zip", "org.alchemy.create.gradientTrail-1.0.0.zip", "mine.zip"}) {
            need(!AlcPlugins.isRetired(f), f + " is loaded");
        }
        need(AlcPlugins.isRetiredClass("org.alchemy.create.SpeedShapes") && AlcPlugins.isRetiredClass("org.alchemy.create.Shapes"),
                "a saved canvas's Speed Shapes and Shapes are known");
        need(!AlcPlugins.isRetiredClass("org.alchemy.create.Line") && !AlcPlugins.isRetiredClass("org.alchemy.create.SpinShapes")
                && !AlcPlugins.isRetiredClass("org.alchemy.affect.Mirror") && !AlcPlugins.isRetiredClass("Mine"), "and nothing else is taken for one");
        System.exit(bad == 0 ? 0 : 1);
    }
}
