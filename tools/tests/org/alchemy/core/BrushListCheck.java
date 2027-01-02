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

    /** every brush in a family is one of Kinseam's, spelled right, and none leads and follows */
    static void families() throws Exception {
        java.util.Set<String> known = new HashSet<String>(AlcRecipes.names());
        for (java.io.File d : new java.io.File("modules-2.0").listFiles()) {
            java.io.File p = new java.io.File(d, "plugin.xml");
            if (p.exists()) {
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("id=\"name\" value=\"([^\"]*)\"")
                        .matcher(new String(java.nio.file.Files.readAllBytes(p.toPath()), "UTF-8"));
                while (m.find()) {
                    known.add(m.group(1));
                }
            }
        }
        java.util.Set<String> low = new HashSet<String>();
        for (String k : known) {
            low.add(k.toLowerCase(java.util.Locale.ROOT));
        }
        String wrong = "";
        for (java.util.Map.Entry<String, String> e : AlcBrushFamilies.all().entrySet()) {
            wrong += low.contains(e.getKey()) ? "" : e.getKey() + "? ";
            wrong += known.contains(e.getValue()) ? "" : e.getValue() + "? ";
            wrong += AlcBrushFamilies.leadOf(e.getValue()) == null ? "" : e.getValue() + " leads and follows ";
        }
        int leads = new HashSet<String>(AlcBrushFamilies.all().values()).size();
        need(wrong.length() == 0 && leads == 43, leads + " families, every name a brush of Kinseam's " + wrong);
        need(AlcBrushFamilies.leadOf("Diagonal Trace") == null, "Diagonal Trace stands on its own");
        // an old brush made of nodes stands with the old one: under it, or under the same lead
        String apart = "";
        int nodes = 0;
        for (String k : AlcRecipes.names()) {
            if (k.endsWith(" nodes")) {
                nodes++;
                String old = k.substring(0, k.length() - 6), lead = AlcBrushFamilies.leadOf(old);
                apart += known.contains(old) && (lead == null ? old : lead).equals(AlcBrushFamilies.leadOf(k)) ? "" : k + "; ";
            }
        }
        need(nodes == 37 && apart.length() == 0, nodes + " old brushes made of nodes, each with its old brush. Apart: " + apart);
    }

    public static void main(String[] args) throws Exception {
        need("Line".equals(AlcBrushList.kind("Silk Ribbon")) && "Shape".equals(AlcBrushList.kind("Tessellation"))
                && "Particles".equals(AlcBrushList.kind("Glitter")) && "Growth".equals(AlcBrushList.kind("Vine"))
                && "Music".equals(AlcBrushList.kind("Frequency Bloom")), "brushes have kinds");
        need("Line".equals(AlcBrushList.kind("Some New Brush")), "an unknown brush is a Line");
        need(Arrays.asList(AlcBrushList.CHIPS).equals(Arrays.asList("All", "Line", "Shape", "Particles", "Growth", "Music", "Examples", "Mine")),
                "chips: All Line Shape Particles Growth Music Examples Mine");

        List<AlcBrushList.Brush> all = new ArrayList<AlcBrushList.Brush>();
        all.add(b("Silk Ribbon", false, "Soft Silk", "Drop Storm"));
        all.add(b("Glitter", false));
        all.add(b("Vine", false, "Wild"));
        all.add(b("Charcoal Shape", true, "Smudge"));
        all.add(b("Kick Confetti", true));

        List<AlcBrushList.Item> items = AlcBrushList.build(all, "", "All", "Silk Ribbon", new HashSet<String>());
        need(show(items).equals("header LINE | brush Silk Ribbon (2) open current | preset Silk Ribbon/Soft Silk | preset Silk Ribbon/Drop Storm | save Silk Ribbon | "
                + "header PARTICLES | brush Glitter (0) | header GROWTH | brush Vine (1) | header MY BRUSH LAB BRUSHES | brush Charcoal Shape (1) | brush Kick Confetti (0) | "),
                "a folder for each kind; the current brush is open with its presets and Save as preset; yours come last: " + show(items));

        HashSet<String> open = new HashSet<String>(Arrays.asList("Vine"));
        items = AlcBrushList.build(all, "", "All", "Glitter", open);
        need(show(items).startsWith("header LINE | brush Silk Ribbon (2) | header PARTICLES | brush Glitter (0) open current | save Glitter | header GROWTH | brush Vine (1) open | preset Vine/Wild | save Vine | "),
                "an opened brush shows its presets too; a brush without presets still offers Save: " + show(items));

        items = AlcBrushList.build(all, "", "Growth", "Silk Ribbon", new HashSet<String>());
        need(show(items).equals("header GROWTH | brush Vine (1) | "), "a chip keeps that kind: " + show(items));
        items = AlcBrushList.build(all, "", "Mine", "Silk Ribbon", new HashSet<String>());
        need(show(items).equals("header MY BRUSH LAB BRUSHES | brush Charcoal Shape (1) | brush Kick Confetti (0) | "), "Mine keeps your brushes: "
                + show(items));

        // brushes that share a motif stand under their lead
        List<AlcBrushList.Brush> fam = new ArrayList<AlcBrushList.Brush>(all);
        fam.add(AlcBrushList.example("Night Vine", new String[0]));
        fam.add(AlcBrushList.example("Meadow", new String[]{"Dusk"}));
        fam.add(AlcBrushList.example("Wisp", new String[0]));
        items = AlcBrushList.build(fam, "", "Growth", "Glitter", new HashSet<String>());
        need(show(items).equals("header GROWTH | brush Vine (1) | ") && AlcBrushList.headerCount(items.get(0)) == 3 && items.get(1).count == 2,
                "a family shows as its lead, and is counted: " + show(items));
        items = AlcBrushList.build(fam, "", "Growth", "Glitter", open);
        need(show(items).equals("header GROWTH | brush Vine (1) open | preset Vine/Wild | save Vine | brush Meadow (1) under Vine | brush Night Vine (0) under Vine | "),
                "opened, the others stand under it: " + show(items));
        items = AlcBrushList.build(fam, "", "All", "Meadow", new HashSet<String>(), "", new HashSet<String>(Arrays.asList("Growth", "Line", "Particles", "Mine")));
        need(show(items).equals("header LINE closed | header PARTICLES closed | header GROWTH closed | brush Vine (1) open | brush Meadow (1) open current under Vine | "
                + "preset Meadow/Dusk | save Meadow | brush Night Vine (0) under Vine | header BRUSH LAB EXAMPLES | brush Wisp (0) | header MY BRUSH LAB BRUSHES closed | "),
                "one of them in use opens its family: " + show(items));
        items = AlcBrushList.build(fam, "meadow", "All", "Glitter", new HashSet<String>());
        need(show(items).equals("header BRUSH LAB EXAMPLES | brush Meadow (1) | "), "the search finds one by its own name: " + show(items));
        items = AlcBrushList.build(fam, "", "Examples", "Glitter", new HashSet<String>());
        need(show(items).equals("header BRUSH LAB EXAMPLES | brush Meadow (1) | brush Night Vine (0) | brush Wisp (0) | "), "the Examples chip has them all: " + show(items));
        List<AlcBrushList.Brush> led = Arrays.asList(b("Frost", false), AlcBrushList.example("Hoarfrost", new String[0]), AlcBrushList.example("Wisp", new String[0]));
        HashSet<String> hoar = new HashSet<String>(Arrays.asList("Hoarfrost"));
        String together = "brush Hoarfrost (0) open | save Hoarfrost | brush Frost (0) under Hoarfrost | ";
        need(show(AlcBrushList.build(led, "", "All", "Glitter", hoar)).equals("header PARTICLES | " + together + "header BRUSH LAB EXAMPLES | brush Wisp (0) | "),
                "an example that leads an old brush stands in that one's folder: " + show(AlcBrushList.build(led, "", "All", "Glitter", hoar)));
        need(show(AlcBrushList.build(led, "", "Particles", "Glitter", hoar)).equals("header PARTICLES | " + together), "and under its chip");
        need(show(AlcBrushList.build(led, "", "Examples", "Glitter", new HashSet<String>())).equals("header BRUSH LAB EXAMPLES | brush Hoarfrost (0) | brush Wisp (0) | "),
                "and is still an example: " + show(AlcBrushList.build(led, "", "Examples", "Glitter", new HashSet<String>())));
        families();
        need("brush:Meadow".equals(AlcBrushList.showKey(items.get(1))), "its MIDI pad and Show List key stay its own name");
        List<AlcBrushList.Brush> mineToo = new ArrayList<AlcBrushList.Brush>(all);
        mineToo.add(b("Meadow", true));
        need(show(AlcBrushList.build(mineToo, "", "Mine", "Glitter", new HashSet<String>())).contains("brush Meadow (0) | "), "your own brush of that name stays with yours");

        // the Brush Lab's examples: brushes of their own, under their own heading between Kinseam's brushes and yours
        List<AlcBrushList.Brush> withEx = new ArrayList<AlcBrushList.Brush>(all);
        withEx.add(3, AlcBrushList.example("Smoke Trail", new String[0]));
        withEx.add(4, AlcBrushList.example("Inchworm Line", new String[0]));
        items = AlcBrushList.build(withEx, "", "All", "Inchworm Line", new HashSet<String>());
        need(show(items).equals("header LINE | brush Silk Ribbon (2) | header PARTICLES | brush Glitter (0) | header GROWTH | brush Vine (1) | header BRUSH LAB EXAMPLES | "
                + "brush Inchworm Line (0) open current | save Inchworm Line | brush Smoke Trail (0) | header MY BRUSH LAB BRUSHES | brush Charcoal Shape (1) | brush Kick Confetti (0) | "),
                "the examples come between, A to Z in their folder, the one in use open: " + show(items));
        items = AlcBrushList.build(withEx, "", "Examples", "Silk Ribbon", new HashSet<String>());
        need(show(items).equals("header BRUSH LAB EXAMPLES | brush Inchworm Line (0) | brush Smoke Trail (0) | "), "the Examples chip keeps them: " + show(items));
        items = AlcBrushList.build(withEx, "smoke", "All", "Silk Ribbon", new HashSet<String>());
        need(show(items).equals("header BRUSH LAB EXAMPLES | brush Smoke Trail (0) | "), "the search finds them: " + show(items));
        need(!AlcBrushList.example("Smoke Trail", null).mine, "an example is not one of yours (no rename or delete)");
        boolean every = true;
        for (String n : AlcRecipes.exampleNames()) {
            every &= AlcRecipes.hasBuiltIn(n);
        }
        need(every && AlcRecipes.exampleNames().contains("Smoke Trail") && AlcRecipes.exampleNames().contains("Inchworm Line")
                && AlcRecipes.exampleNames().contains("Silk Strands"), "every Brush Lab example is listed (" + AlcRecipes.exampleNames().size() + ")");

        items = AlcBrushList.build(all, "sil", "All", "Glitter", new HashSet<String>());
        need(show(items).equals("header LINE | brush Silk Ribbon (2) | "), "search finds a brush by name: " + show(items));
        items = AlcBrushList.build(all, "STORM", "All", "Glitter", new HashSet<String>());
        need(show(items).equals("header LINE | brush Silk Ribbon (2) open | preset Silk Ribbon/Drop Storm | "),
                "search finds a preset and opens its brush to it (any case): " + show(items));
        items = AlcBrushList.build(all, "zzz", "All", "Glitter", new HashSet<String>());
        need(items.isEmpty(), "nothing matches: an empty list");

        // A to Z in each folder (any case), and folders that roll up
        List<AlcBrushList.Brush> az = new ArrayList<AlcBrushList.Brush>(all);
        az.add(b("ribbon lace", false));
        az.add(b("Aurora", false));
        items = AlcBrushList.build(az, "", "Line", "Glitter", new HashSet<String>());
        need(show(items).equals("header LINE | brush Aurora (0) | brush ribbon lace (0) | brush Silk Ribbon (2) | "), "A to Z in a folder, any case: " + show(items));
        List<AlcBrushList.Brush> first = new ArrayList<AlcBrushList.Brush>(az);
        first.add(b("Line", false));
        items = AlcBrushList.build(first, "", "Line", "Glitter", new HashSet<String>());
        need(show(items).startsWith("header LINE | brush Line (0) | brush Aurora (0) | "), "the plain Line leads the list: " + show(items));
        HashSet<String> shut = new HashSet<String>(Arrays.asList("Line", "Mine"));
        items = AlcBrushList.build(az, "", "All", "Glitter", new HashSet<String>(), "", shut);
        need(show(items).equals("header LINE closed | header PARTICLES | brush Glitter (0) open current | save Glitter | header GROWTH | brush Vine (1) | "
                + "header MY BRUSH LAB BRUSHES closed | "), "a rolled-up folder shows only its heading: " + show(items));
        items = AlcBrushList.build(az, "", "All", "Silk Ribbon", new HashSet<String>(), "", shut);
        need(show(items).startsWith("header LINE closed | brush Silk Ribbon (2) open current | preset Silk Ribbon/Soft Silk | preset Silk Ribbon/Drop Storm | save Silk Ribbon | header PARTICLES"),
                "but keeps the brush in use showing: " + show(items));
        items = AlcBrushList.build(az, "aur", "All", "Glitter", new HashSet<String>(), "", shut);
        need(show(items).equals("header LINE | brush Aurora (0) | "), "a search opens the folders to what it finds: " + show(items));
        need(AlcBrushList.headerCount(AlcBrushList.build(az, "", "All", "Glitter", new HashSet<String>(), "", shut).get(0)) == 3, "a heading counts its brushes");
        need("Line,Mine".equals(AlcBrushList.joinShut(new java.util.TreeSet<String>(shut))) && AlcBrushList.splitShut("Line,Mine").equals(shut)
                && AlcBrushList.splitShut("").isEmpty(), "which folders are rolled up is kept");

        // a MIDI pad for any brush of the list: Kinseam's, an example, or yours
        need("brush:Smoke Trail".equals(AlcBrushList.brushKey("Smoke Trail")), "a brush's pad key: " + AlcBrushList.brushKey("Smoke Trail"));
        need("Brush: Smoke Trail".equals(AlcMidiPanel.pretty("brush:Smoke Trail")), "the MIDI list names it: " + AlcMidiPanel.pretty("brush:Smoke Trail"));
        need("Variation: Two Tone  >  A".equals(AlcMidiPanel.pretty(AlcBrushList.variationKey("Two Tone", "A"))),
                "and a variation's: " + AlcMidiPanel.pretty(AlcBrushList.variationKey("Two Tone", "A")));
        need(AlcBrushList.padTarget(new AlcModule[0], "Nothing Here") == null, "a pad for a brush that's gone does nothing");

        // variations: rows under a Lab brush, after its presets, the one in use current
        AlcBrushList.Brush tt = b("Two Tone", true, "Old");
        tt.variations = new String[]{"A", "B"};
        List<AlcBrushList.Brush> vs = new ArrayList<AlcBrushList.Brush>(Arrays.asList(tt));
        items = AlcBrushList.build(vs, "", "All", "Two Tone", new HashSet<String>(), "B");
        need(show(items).equals("header MY BRUSH LAB BRUSHES | brush Two Tone (1) open current | preset Two Tone/Old | variation Two Tone/A | "
                + "variation Two Tone/B current | save Two Tone | "), "variations list under their brush after its presets: " + show(items));
        items = AlcBrushList.build(vs, "b", "All", "Glitter", new HashSet<String>(), "");
        need(show(items).equals("header MY BRUSH LAB BRUSHES | brush Two Tone (1) open | variation Two Tone/B | "),
                "search finds a variation: " + show(items));

        java.io.File dir = java.nio.file.Files.createTempDirectory("brushlist").toFile();
        System.setProperty("kinseam.brushesDir", dir.getPath());
        AlcRecipe r = AlcRecipe.parse("name = Two Tone\nlayer = ribbon\nL1.width = 40\npins = L1.width\nvariation = A\n[A] L1.width = 10\n"
                + "variation = B\n[B] L1.width = 20\n");
        r.name = "Two Tone";
        AlcRecipes.save(r);
        AlcRecipes.setCurrent("Two Tone");
        AlcBrushList.chooseVariation(tt, "B");
        need("B".equals(AlcRecipes.variation()), "clicking a variation draws it: " + AlcRecipes.variation());

        AlcRecipe.Range wr = AlcRecipe.range("L1.width");
        java.util.Map<String, String> ctl = new java.util.HashMap<String, String>();
        ctl.put("Size", "150");
        ctl.put("Pin 1", String.valueOf(AlcLab.toPin(wr, 20)));
        need("C".equals(AlcBrushList.saveVariation("Two Tone", "C", ctl)), "Save as variation names it");
        AlcRecipe.Variation c = AlcRecipes.get("Two Tone").variation("C");
        need(c != null && "150".equals(c.over.get("toolbar.size")) && "20".equals(c.over.get("L1.width")),
                "Save as variation keeps the toolbar and the variation it came from: " + (c == null ? null : c.over));
        need("C".equals(AlcRecipes.variation()), "the saved variation is the one in use");
        AlcBrushList.chooseBrush(tt);
        need("".equals(AlcRecipes.variation()), "clicking the brush's own name while on a variation goes back to Base: " + AlcRecipes.variation());
        AlcBrushList.chooseVariation(tt, "A");
        AlcBrushList.chooseBrush(tt);
        need("".equals(AlcRecipes.variation()) && "Two Tone".equals(AlcRecipes.current()), "and stays on the brush");
        ctl.put("Pin 1", String.valueOf(AlcLab.toPin(wr, 60)));
        AlcBrushList.saveVariation("Two Tone", "D", ctl);
        AlcRecipe.Variation d = AlcRecipes.get("Two Tone").variation("D");
        float dw = d == null || d.over.get("L1.width") == null ? -1 : Float.parseFloat(d.over.get("L1.width"));
        need(Math.abs(dw - 60) < 2, "a moved pin is kept: " + (d == null ? null : d.over));
        need(AlcBrushList.saveVariation("Two Tone", "Base", ctl) == null, "Base can't be a variation's name");

        // a preset turned into a variation, its pad moved
        java.util.prefs.Preferences pn = java.util.prefs.Preferences.userRoot().node("org/alchemy/presets/Check Lab/Loud");
        pn.putInt("s:Size", 200);
        pn.putBoolean("t:Outline", true);
        pn.put("c:Recipe", "Two Tone");
        pn.flush();
        need("200".equals(AlcPresets.values("Check Lab", "Loud").get("Size")), "a preset's values: " + AlcPresets.values("Check Lab", "Loud"));
        AlcMidiMap.get().bind("preset:Check Lab/Loud", 61);
        need(AlcBrushList.presetsToVariations("Two Tone", "Check Lab", Arrays.asList("Loud")) == 1, "one preset turned");
        AlcRecipe.Variation loud = AlcRecipes.get("Two Tone").variation("Loud");
        need(loud != null && "200".equals(loud.over.get("toolbar.size")) && "1".equals(loud.over.get("toolbar.outline")),
                "the preset's toolbar values are the variation's: " + (loud == null ? null : loud.over));
        need(Integer.valueOf(61).equals(AlcMidiMap.get().getBinding("variation:Two Tone/Loud"))
                && AlcMidiMap.get().getBinding("preset:Check Lab/Loud") == null, "the pad moves to the variation");
        need(java.util.prefs.Preferences.userRoot().nodeExists("org/alchemy/presets/Check Lab/Loud"), "the preset is kept");
        AlcRecipe tuned = AlcRecipes.get("Two Tone");
        tuned.variation("Loud").over.put("L1.width", "33");
        AlcRecipes.save(tuned);
        List<String> skipped = new ArrayList<String>();
        need(AlcBrushList.presetsToVariations("Two Tone", "Check Lab", Arrays.asList("Loud"), skipped) == 0 && skipped.equals(Arrays.asList("Loud"))
                && "33".equals(AlcRecipes.get("Two Tone").variation("Loud").over.get("L1.width")),
                "turning presets again keeps a variation already of that name: " + skipped);
        AlcRecipes.setVariation("Loud");
        need(AlcBrushList.renameVariation("Two Tone", "Loud", "Louder") && "Louder".equals(AlcRecipes.variation())
                && Integer.valueOf(61).equals(AlcMidiMap.get().getBinding("variation:Two Tone/Louder"))
                && AlcMidiMap.get().getBinding("variation:Two Tone/Loud") == null, "renaming the variation in use keeps it in use, its pad with it");
        need(!AlcBrushList.renameVariation("Two Tone", "Louder", "A"), "a taken name is refused");
        need(AlcBrushList.deleteVariation("Two Tone", "Louder") && "".equals(AlcRecipes.variation())
                && AlcMidiMap.get().getBinding("variation:Two Tone/Louder") == null, "deleting the variation in use: the base, and no pad");
        java.util.prefs.Preferences.userRoot().node("org/alchemy/presets/Check Lab").removeNode();

        System.out.println(fails == 0 ? "BrushListCheck OK" : "BrushListCheck FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
