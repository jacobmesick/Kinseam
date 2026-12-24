package org.alchemy.core;

import java.util.Arrays;
import java.util.List;

/** Ctrl+K: which commands and brushes a few typed letters find, and in what order */
public class CommandSearchCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static List<String> labels(List<AlcCommandSearch.Hit> hits) {
        String[] out = new String[hits.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = hits.get(i).label;
        }
        return Arrays.asList(out);
    }

    public static void main(String[] args) {
        List<String> commands = Arrays.asList("File/New", "File/Stage Lock", "View/Panels/Scenes/Left Side",
                "Session/Scenes...", "Settings/Spout Options...", "Help/Restart Kinseam", "View/Layouts/Perform");
        List<String> brushes = Arrays.asList("Smoke Trail", "Spout Swirl", "Vine");

        List<AlcCommandSearch.Hit> h = AlcCommandSearch.search("spout", commands, brushes);
        need(h.size() == 2, "\"spout\" finds the Spout command and the brush called Spout Swirl: " + labels(h));
        need(h.get(0).label.startsWith("Spout") || h.get(0).label.contains("Spout"), "both name Spout");

        h = AlcCommandSearch.search("scenes", commands, brushes);
        need(labels(h).get(0).equals("Session/Scenes..."), "a command whose own name starts with the words comes first: " + labels(h));

        h = AlcCommandSearch.search("scenes left", commands, brushes);
        need(labels(h).equals(Arrays.asList("View/Panels/Scenes/Left Side")), "every word must match: " + labels(h));

        h = AlcCommandSearch.search("smoke", commands, brushes);
        need(h.size() == 1 && h.get(0).brush && h.get(0).label.equals("Smoke Trail"), "brushes are found as brushes: " + labels(h));

        h = AlcCommandSearch.search("", commands, brushes);
        need(h.isEmpty(), "nothing typed: nothing listed");

        h = AlcCommandSearch.search("LOCK", commands, brushes);
        need(labels(h).equals(Arrays.asList("File/Stage Lock")), "case does not matter: " + labels(h));

        h = AlcCommandSearch.search("perf", commands, brushes);
        need(labels(h).equals(Arrays.asList("View/Layouts/Perform")), "the start of a word is enough: " + labels(h));

        if (fails > 0) {
            System.out.println(fails + " FAILED");
            System.exit(1);
        }
        System.out.println("COMMAND SEARCH OK");
    }
}
