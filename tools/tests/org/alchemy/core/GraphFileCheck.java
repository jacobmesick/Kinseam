package org.alchemy.core;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Node brushes: the node list, the graph, its file, and the Brushes folder */
public class GraphFileCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static final String VINE = "nodebrush = 1\nname = Night Vine\n"
            + "node pen pen 0 120\nnode ki src-kick 0 400\nnode cu curve 245 370\nset cu.shape = ease out\nset cu.lo = 0.35\nset cu.hi = 1.5\n"
            + "node p2 pin 490 420\nset p2.name = Star size\nset p2.pin = 2\nnode gr grow 490 170\nnode st stamps 735 335\nset st.size = 17\n"
            + "node r2 ribbon 735 165\nset r2.width = 4\nnode l2 layer 980 165\nset l2.c1 = #3f8f74\nnode l3 layer 980 335\nset l3.c1 = #f7c65c\n"
            + "node out brush 1225 165\n"
            + "wire pen.o -> gr.a\nwire gr.o -> r2.a\nwire gr.t -> st.a\nwire ki.o -> cu.a\nwire cu.o -> p2.a\nwire p2.o -> st.size\n"
            + "wire r2.o -> l2.a\nwire st.o -> l3.a\nwire l2.o -> out.1\nwire l3.o -> out.2\n";

    static String offDefault(AlcNodes.Setting s) {
        if (s.colour != null) {
            return "#123456";
        } else if (s.names) {
            return "leaf.png";
        } else if (s.choices != null) {
            return s.choices[(s.first + 1) % s.choices.length];
        }
        float v = s.def == s.max ? s.min : s.max;
        return AlcRecipe.num(v);
    }

    public static void main(String[] args) throws Exception {
        AlcGraph g = AlcGraph.read(VINE);
        need(AlcGraph.isGraph(VINE) && !AlcGraph.isGraph("name = X\nlayer = ribbon\n"), "a node brush is told from a list brush");
        need(g.write("Night Vine").equals(VINE), "Night Vine reads and writes back the same");
        if (!g.write("Night Vine").equals(VINE)) {
            System.out.println(g.write("Night Vine"));
        }
        need(g.copy().write("Night Vine").equals(VINE), "...and so does a copy");
        need(g.num(g.node("cu"), "hi") == 1.5f && "ease out".equals(g.choice(g.node("cu"), "shape"))
                && g.colour(g.node("l3"), "c1").getRGB() == 0xfff7c65c, "numbers, choices and colours read");
        need(g.num(g.node("gr"), "length") == 120, "a setting not in the file is at its default");

        // previews
        String seen1 = VINE.replaceFirst("(node cu [^\n]*\n)", "$1set cu.preview = on\n").replaceFirst("(set p2.pin = 2\n)", "$1set p2.preview = on\n");
        g = AlcGraph.read(seen1);
        need(!seen1.equals(VINE) && g.node("cu").preview && g.node("p2").preview && !g.node("l3").preview && g.kept.isEmpty() && g.problems().isEmpty(), "open previews are read");
        need(g.write("Night Vine").equals(seen1) && g.copy().write("Night Vine").equals(seen1), "and written back the same");
        for (String v : new String[]{"off", "maybe", ""}) {
            g = AlcGraph.read(VINE + "set cu.preview = " + v + "\n");
            need(!g.node("cu").preview && g.write("Night Vine").equals(VINE), "preview = '" + v + "' is closed");
        }
        String newer = "node zz sparkle 0 0\nset zz.preview = on\n";
        need(AlcGraph.read("nodebrush = 1\n" + newer).write("x").contains(newer), "a node from a newer Kinseam keeps its own");
        // what .46 made of the line: a setting the node doesn't have
        g = AlcGraph.read(VINE + "set cu.preview9 = on\n");
        need(g.kept.size() == 1 && g.write("Night Vine").equals(VINE + "set cu.preview9 = on\n"), "a setting it doesn't know is kept whole");
        g = AlcGraph.read(VINE);

        // every node, every setting
        Set<String> seen = new HashSet<String>();
        int sources = 0;
        for (AlcNodes.Type t : AlcNodes.all()) {
            need(seen.add(t.id) && t.tip.length() > 10 && t.name.length() > 0, t.id + " is listed once, with a name and a tip");
            sources += t.id.startsWith("src-") ? 1 : 0;
            StringBuilder b = new StringBuilder("nodebrush = 1\nname = T\n");
            if (!t.id.equals("pen")) {
                b.append("node p0 pen 0 0\n");
            }
            if (!t.id.equals("brush")) {
                b.append("node b0 brush 9 9\n");
            }
            String bare = b + "node n1 " + t.id + " 5 -6\n" + (t.id.endsWith("pin") ? "set n1.pin = 1\n" : "");
            StringBuilder full = new StringBuilder(bare);
            Set<String> keys = new HashSet<String>();
            for (AlcNodes.Setting s : t.settings) {
                full.append("set n1.").append(s.key).append(" = ").append(offDefault(s)).append('\n');
                need(keys.add(s.key), t.id + "." + s.key + " is listed once");
                need(s.colour != null || s.choices != null || s.min < s.max && s.def >= s.min && s.def <= s.max, t.id + "." + s.key + " has limits its default is inside");
            }
            need(AlcGraph.read(full.toString()).write("T").equals(full.toString()), t.id + " keeps every setting");
            AlcGraph a = AlcGraph.read(bare);
            for (AlcNodes.Setting s : t.settings) {
                a.put(a.node("n1"), s.key, s.colour != null ? AlcGraph.hex(s.colour) : s.choices != null ? s.choices[s.first] : AlcRecipe.num(s.def));
            }
            need(a.write("T").equals(bare), t.id + ": defaults are not written");
            if (t.settings.size() > 0 && ("Bend".equals(t.sub) || "Move".equals(t.sub))) {
                boolean does = false;   // (the first may be a list, or a lowest of 0)
                for (AlcNodes.Setting s : t.settings) {
                    does |= s.colour == null && s.choices == null && s.min >= 0 && s.def > s.min;
                    does |= s == t.settings.get(0) && s.def != 0;
                }
                need(does, t.id + " does something the moment it is added");
            }
        }
        need(sources == AlcLab.sources().length, "every source of the Lab's wires has a node (" + sources + ")");

        // what this version doesn't know, and nonsense
        String odd = VINE.replace("wire pen.o", "node q sparkle-3000 1 2\nset q.fizz = 12 of them\nwire pen.o") + "wire st.o -> q.a\nshimmer = 4 # keep me\n";
        AlcGraph o = AlcGraph.read(odd);
        AlcGraph early = AlcGraph.read("set z.width = 33\nnode z ribbon 0 0\n");
        need(early.num(early.node("z"), "width") == 33 && early.kept.isEmpty(), "a setting may come before its node");
        need(o.node("q") != null && o.node("q").unknown, "a node from a newer Kinseam is kept, and marked");
        need(o.write("Night Vine").equals(odd), "...with its settings, its wires and lines it doesn't know");
        boolean ok = true;
        for (int i = 0; i <= VINE.length(); i += 7) {
            try {
                AlcGraph c = AlcGraph.read(VINE.substring(0, i));
                ok &= c.brush() != null && c.has("pen");
                AlcGraph.read(c.write("X"));
            } catch (RuntimeException ex) {
                ex.printStackTrace(System.out);
                ok = false;
            }
        }
        need(ok, "a file cut short anywhere opens, with a Pen path and a Brush");
        AlcGraph n = AlcGraph.read(VINE.replace("r2.width = 4", "r2.width = 1e9").replace("st.size = 17", "st.size = NaN"));
        need(n.num(n.node("r2"), "width") == 80 && n.num(n.node("st"), "size") == 16, "numbers are kept inside their limits; NaN is the default");
        StringBuilder many = new StringBuilder(VINE);
        for (int i = 0; i < 250; i++) {
            many.append("node z").append(i).append(" number 0 0\n");
        }
        need(AlcGraph.read(many.toString()).nodes.size() == AlcGraph.MAX_NODES, "no more than " + AlcGraph.MAX_NODES + " nodes");
        need(AlcGraph.read(null).brush() != null && AlcGraph.read("\u0000=\n->\nwire\nnode\nset\nset x\nnode a pen x y\n").has("pen"), "nonsense is no trouble");
        String two = VINE + "wire r2.o -> l3.a\n";
        AlcGraph w = AlcGraph.read(two);
        int in = 0;
        for (AlcGraph.Wire x : w.wires) {
            in += x.to.equals("l3") && x.in.equals("a") ? 1 : 0;
        }
        need(in == 1, "a socket has one wire");

        // the order of the layers
        need(order(g).equals("l2 l3"), "first at back: " + order(g));
        g.order = "front";
        need(order(g).equals("l3 l2"), "first in front: " + order(g));
        need(order(AlcGraph.read(g.write("X"))).equals("l3 l2"), "the order is saved");
        g.order = "hand";
        need(order(g).equals("l2 l3"), "by hand: as numbered");
        AlcGraph gap = AlcGraph.read(VINE.replace("out.1", "out.4").replace("out.2", "out.9"));
        need(gap.write("Night Vine").equals(VINE), "gaps in the layer numbers close");

        // as a recipe
        AlcRecipe r = AlcRecipe.parse(VINE);
        need(r.graph != null && r.name.equals("Night Vine") && r.write().equals(VINE) && r.copy().write().equals(VINE), "a recipe carries the graph");
        need(!r.layers[0].on && r.wires.isEmpty() && r.pins.isEmpty() && AlcRecipe.parse("layer = dots\n").graph == null, "its list part is switched off; a list brush has no graph");
        AlcGraph c = r.copy().graph;
        c.put(c.node("r2"), "width", "9");
        need(r.graph.num(r.graph.node("r2"), "width") == 4, "a copy's graph is its own");

        // the folder
        File dir = Files.createTempDirectory("brushes").toFile();
        System.setProperty("kinseam.brushesDir", dir.getPath());
        r.name = "My Vine";
        AlcRecipes.save(r);
        File nodes = new File(dir, "My Vine.nodebrush"), list = new File(dir, "My Vine.brush");
        need(nodes.isFile() && !list.exists(), "a node brush is saved as .nodebrush");
        need(AlcRecipes.names().contains("My Vine") && AlcRecipes.get("My Vine").graph != null && AlcRecipes.userNames().contains("My Vine"), "it is listed and read");
        AlcRecipe l = AlcRecipe.parse("name = My Vine\nlayer = dots\n");
        AlcRecipes.save(l);
        need(!nodes.exists() && list.isFile() && AlcRecipes.get("My Vine").graph == null, "a list brush of the same name replaces it");
        AlcRecipes.save(r);
        need(nodes.isFile() && !list.exists() && AlcRecipes.get("My Vine").graph != null, "...and the other way round");
        Files.write(list.toPath(), l.write().getBytes(StandardCharsets.UTF_8));
        list.setLastModified(nodes.lastModified() + 5000);
        int times = 0;
        for (String s : AlcRecipes.names()) {
            times += s.equals("My Vine") ? 1 : 0;
        }
        need(times == 1 && AlcRecipes.get("My Vine").graph == null, "two files of one name: listed once, the newer one read");
        list.setLastModified(nodes.lastModified() - 5000);
        need(AlcRecipes.get("My Vine").graph != null, "...whichever kind that is");
        need(AlcRecipes.delete("My Vine") && !nodes.exists() && !list.exists(), "Delete takes both");
        // a save that can't finish leaves the old brush whole
        AlcRecipes.save(l);
        new File(dir, "My Vine.nodebrush.tmp").mkdir();
        new File(dir, "My Vine.nodebrush.tmp/x").createNewFile();
        boolean threw = false;
        try {
            AlcRecipes.save(r);
        } catch (java.io.IOException ex) {
            threw = true;
        }
        need(threw && list.isFile() && AlcRecipes.get("My Vine").graph == null, "a save that fails says so and leaves the old brush whole");
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }

    static String order(AlcGraph g) {
        StringBuilder b = new StringBuilder();
        List<AlcGraph.Wire> l = g.layers();
        for (AlcGraph.Wire w : l) {
            b.append(b.length() > 0 ? " " : "").append(w.from);
        }
        return b.toString();
    }
}
