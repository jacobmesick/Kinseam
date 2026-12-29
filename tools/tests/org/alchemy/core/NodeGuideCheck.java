package org.alchemy.core;

import java.io.File;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** docs/NODES.md says what the nodes are now: every node and setting in it, its examples whole, its pictures there, and its links */
public final class NodeGuideCheck {

    static int bad;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        bad += ok ? 0 : 1;
    }

    public static void main(String[] a) throws Exception {
        String now = NodeGuide.now(), words = NodeGuide.words();
        need(now.endsWith(words), "docs/NODES.md is up to date with the nodes (if not: tools/manual/node-guide.sh)");
        for (Map.Entry<String, NodeGuide.Example> e : NodeGuide.examples().entrySet()) {
            need(AlcNodes.get(e.getKey()) != null, "the example of " + e.getKey() + " is of a node there is");
        }
        for (String k : NodeGuide.SAYS.keySet()) {
            int i = k.indexOf('.');
            AlcNodes.Type t = AlcNodes.get(i < 0 ? k : k.substring(0, i));
            need(t != null && (i < 0 || t.setting(k.substring(i + 1)) != null), "node-words.txt says more about something there is: " + k);
        }
        int pictures = 0;
        for (Matcher m = Pattern.compile("\\]\\((manual/[^)]+)\\)").matcher(now); m.find(); pictures++) {
            need(new File("docs", m.group(1)).isFile(), "there is a picture " + m.group(1));
        }
        need(pictures > 60, pictures + " pictures");
        for (Matcher m = Pattern.compile("\\]\\(#([^)]+)\\)").matcher(now); m.find();) {
            boolean there = false;
            for (Matcher h = Pattern.compile("(?m)^#+ (.*)$").matcher(now); h.find();) {
                there |= h.group(1).toLowerCase().replaceAll("[^a-z0-9 -]", "").replace(' ', '-').equals(m.group(1));
            }
            need(there, "the link to #" + m.group(1) + " goes somewhere");
        }
        System.exit(bad == 0 ? 0 : 1);
    }
}
