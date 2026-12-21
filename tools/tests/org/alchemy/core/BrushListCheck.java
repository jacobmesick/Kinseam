package org.alchemy.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;

/** The left brush list: kinds, chips, search, which brushes open, the My Brush Lab brushes group. */
public class BrushListCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static AlcBrushList.Brush b(String name, boolean mine, String... presets) {
        return new AlcBrushList.Brush(name, mine ? "Mine" : AlcBrushList.kind(name), mine, presets);
    }

    static String show(List<AlcBrushList.Item> items) {
        StringBuilder s = new StringBuilder();
        for (AlcBrushList.Item i : items) {
            s.append(i).append(" | ");
        }
        return s.toString();
    }

    public static void main(String[] args) {
        need("Line".equals(AlcBrushList.kind("Silk Ribbon")) && "Shape".equals(AlcBrushList.kind("Tessellation"))
                && "Particles".equals(AlcBrushList.kind("Glitter")) && "Growth".equals(AlcBrushList.kind("Vine"))
                && "Music".equals(AlcBrushList.kind("Frequency Bloom")), "brushes have kinds");
        need("Line".equals(AlcBrushList.kind("Some New Brush")), "an unknown brush is a Line");
        need(Arrays.asList(AlcBrushList.CHIPS).equals(Arrays.asList("All", "Line", "Shape", "Particles", "Growth", "Music", "Mine")),
                "chips: All Line Shape Particles Growth Music Mine");

        List<AlcBrushList.Brush> all = new ArrayList<AlcBrushList.Brush>();
        all.add(b("Silk Ribbon", false, "Soft Silk", "Drop Storm"));
        all.add(b("Glitter", false));
        all.add(b("Vine", false, "Wild"));
        all.add(b("Charcoal Shape", true, "Smudge"));
        all.add(b("Kick Confetti", true));

        List<AlcBrushList.Item> items = AlcBrushList.build(all, "", "All", "Silk Ribbon", new HashSet<String>());
        need(show(items).equals("brush Silk Ribbon (2) open current | preset Silk Ribbon/Soft Silk | preset Silk Ribbon/Drop Storm | save Silk Ribbon | "
                + "brush Glitter (0) | brush Vine (1) | header MY BRUSH LAB BRUSHES | brush Charcoal Shape (1) | brush Kick Confetti (0) | "),
                "the current brush is open with its presets and Save as preset; yours come last under a heading: " + show(items));

        HashSet<String> open = new HashSet<String>(Arrays.asList("Vine"));
        items = AlcBrushList.build(all, "", "All", "Glitter", open);
        need(show(items).startsWith("brush Silk Ribbon (2) | brush Glitter (0) open current | save Glitter | brush Vine (1) open | preset Vine/Wild | save Vine | "),
                "an opened brush shows its presets too; a brush without presets still offers Save: " + show(items));

        items = AlcBrushList.build(all, "", "Growth", "Silk Ribbon", new HashSet<String>());
        need(show(items).equals("brush Vine (1) | "), "a chip keeps that kind: " + show(items));
        items = AlcBrushList.build(all, "", "Mine", "Silk Ribbon", new HashSet<String>());
        need(show(items).equals("header MY BRUSH LAB BRUSHES | brush Charcoal Shape (1) | brush Kick Confetti (0) | "), "Mine keeps your brushes: "
                + show(items));

        items = AlcBrushList.build(all, "sil", "All", "Glitter", new HashSet<String>());
        need(show(items).equals("brush Silk Ribbon (2) | "), "search finds a brush by name: " + show(items));
        items = AlcBrushList.build(all, "STORM", "All", "Glitter", new HashSet<String>());
        need(show(items).equals("brush Silk Ribbon (2) open | preset Silk Ribbon/Drop Storm | "),
                "search finds a preset and opens its brush to it (any case): " + show(items));
        items = AlcBrushList.build(all, "zzz", "All", "Glitter", new HashSet<String>());
        need(items.isEmpty(), "nothing matches: an empty list");

        System.out.println(fails == 0 ? "BrushListCheck OK" : "BrushListCheck FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
