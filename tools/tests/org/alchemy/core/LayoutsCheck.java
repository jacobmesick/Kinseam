package org.alchemy.core;

import java.util.Map;
import java.util.prefs.Preferences;

/** Named layouts: what they hold, saving over one, and Reset (AlcLayouts; applying them is docking.sh) */
public class LayoutsCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    public static void main(String[] args) throws Exception {
        Preferences p = Preferences.userRoot().node("org/alchemy/test/layouts");
        p.clear();
        AlcLayouts.prefs = p;

        need(java.util.Arrays.asList("Perform", "Build Brushes", "Set Up").equals(java.util.Arrays.asList(AlcLayouts.NAMES)), "three layouts");

        Map<String, String> perform = AlcLayouts.parse(AlcLayouts.get(AlcLayouts.PERFORM));
        need("left".equals(AlcLayouts.whereOf(perform.get("dock"))) && AlcLayouts.isOpen(perform.get("dock"))
                && "brushes".equals(AlcLayouts.extraOf(perform.get("dock"))), "Perform: the brush list on the left");
        need("right".equals(AlcLayouts.whereOf(perform.get("scenes"))) && AlcLayouts.isOpen(perform.get("scenes")), "Perform: Scenes on the right");
        need(!AlcLayouts.isOpen(perform.get("brushpanel")) && !AlcLayouts.isOpen(perform.get("lab")), "Perform: nothing else open");

        Map<String, String> build = AlcLayouts.parse(AlcLayouts.get(AlcLayouts.BUILD));
        need(AlcLayouts.isOpen(build.get("dock")) && "right".equals(AlcLayouts.whereOf(build.get("brushpanel")))
                && AlcLayouts.isOpen(build.get("brushpanel")) && AlcLayouts.isOpen(build.get("lab")),
                "Build Brushes: brush list left, Brushes panel right, Brush Lab open");

        Map<String, String> setup = AlcLayouts.parse(AlcLayouts.get(AlcLayouts.SETUP));
        need("audio".equals(AlcLayouts.extraOf(setup.get("dock"))), "Set Up: Audio on the left");
        for (String k : new String[]{"spout", "layers", "effects"}) {
            need("right".equals(AlcLayouts.whereOf(setup.get(k))) && AlcLayouts.isOpen(setup.get(k)), "Set Up: " + k + " a tab on the right");
        }

        String mine = "dock=left:open:audio;palette=window:open@100,120,300,400;leftW=360";
        Map<String, String> m = AlcLayouts.parse(mine);
        need(AlcLayouts.format(m).equals(mine), "a layout reads back as it was written: " + AlcLayouts.format(m));
        java.awt.Rectangle r = AlcLayouts.boundsOf(m.get("palette"));
        need(r != null && r.x == 100 && r.y == 120 && r.width == 300 && r.height == 400, "a floating window keeps its place: " + r);
        need("window".equals(AlcLayouts.whereOf(m.get("palette"))) && AlcLayouts.isOpen(m.get("palette")), "and where it is, open");
        need(AlcLayouts.boundsOf(m.get("dock")) == null, "a tab has no place of its own");
        need(AlcLayouts.parse("garbage;=;x=").isEmpty() || !AlcLayouts.parse("garbage;=;x=").containsKey(""), "a broken line does not crash");

        AlcLayouts.save(AlcLayouts.PERFORM, mine);
        need(AlcLayouts.get(AlcLayouts.PERFORM).equals(mine), "Save Current as Perform replaces it");
        need(!AlcLayouts.get(AlcLayouts.BUILD).equals(mine), "the others are untouched");
        AlcLayouts.reset();
        need(AlcLayouts.get(AlcLayouts.PERFORM).equals(AlcLayouts.defaultOf(AlcLayouts.PERFORM)), "Reset Layouts brings back the default");

        p.removeNode();
        if (fails > 0) {
            System.out.println(fails + " FAILED");
            System.exit(1);
        }
        System.out.println("LAYOUTS OK");
        System.exit(0);
    }
}
