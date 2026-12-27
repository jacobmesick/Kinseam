package org.alchemy.core;

/** The input log's line says where the presses stopped, and the brush list reads the Brushes folder no more than it must. */
public class InputLogCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    public static void main(String[] a) {
        AlcInputLog.Counts c = new AlcInputLog.Counts();
        need(!c.any(), "nothing came: no line");
        c.winPenDown = 3;
        c.winPenUp = 3;
        String l = AlcInputLog.line(c, "", "in front: main window");
        need(l.contains("pen down 3 up 3") && l.contains("NOT COMING THROUGH"), "Windows gave presses and Kinseam got none: " + l);
        c.press = c.release = 3;
        c.took = 3;
        l = AlcInputLog.line(c, "", "in front: main window");
        need(!l.contains("NOT COMING") && !l.contains("REFUSED") && l.contains("canvas took 3"), "all is well: " + l);
        c.took = 1;
        c.refused = 2;
        l = AlcInputLog.line(c, "the toolbar is open", "x");
        need(l.contains("took 1, REFUSED 2 (the toolbar is open)"), "the canvas was asked and said no, and why: " + l);
        c = new AlcInputLog.Counts();
        c.clears = 1;
        need(c.any() && AlcInputLog.line(c, "", "x").contains("cleared 1"), "a Clear is counted, wherever it came from");
        AlcModule[] none = new AlcModule[0];
        AlcRecipes.looks = 0;
        java.util.List<AlcBrushEntries.Entry> all = AlcBrushEntries.list(none, null);
        AlcRecipes.looks = 0;
        for (String n : AlcRecipes.exampleNames()) {
            AlcBrushEntries.find(all, n);
        }
        need(AlcRecipes.looks == 0, "names are looked up in the list already read, not in the folder again: " + AlcRecipes.looks);
        System.out.println(fails == 0 ? "INPUT LOG OK" : "INPUT LOG FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
