package org.alchemy.core;

import java.io.File;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What a node brush costs, node by node; and Claude's brush_lab on node brushes */
public class GraphCostCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static float sum(AlcGraphCost.Cost c) {
        float s = 0;
        for (float f : c.shares.values()) {
            s += f;
        }
        return s;
    }

    static String lab(String... kv) throws Exception {
        Map<String, Object> a = new LinkedHashMap<String, Object>();
        for (int i = 0; i < kv.length; i += 2) {
            a.put(kv[i], kv[i + 1]);
        }
        Method m = AlcControl.class.getDeclaredMethod("brushLab", Map.class);
        m.setAccessible(true);
        return String.valueOf(m.invoke(null, a));
    }

    public static void main(String[] args) throws Exception {
        try {
            File dir = Files.createTempDirectory("graphcost").toFile();
            System.setProperty("kinseam.brushesDir", dir.getPath());
            cost();
            claude();
        } catch (Throwable t) {
            t.printStackTrace();
            need(false, "no error: " + t);
        }
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }

    static void cost() {
        // the sums, on figures made up for them
        AlcGraph g = AlcGraph.read(AlcGraphBrushes.START);
        Map<String, long[]> was = new LinkedHashMap<String, long[]>(), now = new LinkedHashMap<String, long[]>();
        was.put("pen", new long[]{1000000, 0, 1});
        now.put("pen", new long[]{3000000, 0, 3});
        now.put("ribbon1", new long[]{6000000, 500, 2});
        now.put("layer1", new long[]{2000000, 500, 2});
        AlcGraphCost.Cost c = AlcGraphCost.share(g, true, was, now, 2, 5);
        need(Math.abs(c.ms - 5) < 0.001f, "5 ms a frame over two frames: " + c.ms);
        need(Math.abs(c.shares.get("ribbon1") - 0.8f) < 0.001f && Math.abs(c.shares.get("layer1") - 0.1f) < 0.001f,
                "the ribbon has its own time and the drawing; the layer isn't charged for it too: " + c.shares);

        for (Map.Entry<String, String> e : AlcGraphBrushes.BUILT_IN.entrySet()) {
            g = AlcGraph.read(e.getValue());
            c = AlcGraphCost.measure(g, new AlcGraphPins(), 1);
            need(Math.abs(sum(c) - 1) < 0.01f && c.ms > 0, e.getKey() + ": the shares add up to all of it (" + sum(c) + ", " + c.ms + " ms)");
        }
        c = AlcGraphCost.measure(AlcGraph.read(AlcGraphBrushes.BUILT_IN.get("Pressure Drives Everything")), new AlcGraphPins(), 1);
        need(!c.lives, "Pressure Drives Everything doesn't move by itself");

        g = AlcGraph.read("node pen pen 0 0\nnode ki src-kick 0 100\nnode al along 200 0\nset al.spacing = 4\nnode st stamps 400 0\nnode la layer 600 0\nnode out brush 800 0\n"
                + "wire pen.o -> al.a\nwire al.o -> st.a\nwire ki.o -> st.size\nwire st.o -> la.a\nwire la.o -> out.1\n");
        c = AlcGraphCost.measure(g, new AlcGraphPins(), 20);
        need(c.lives, "a live Kick keeps it moving");
        List<AlcCostProbe.Part> l = AlcGraphCost.causes(g, c);
        need(l.get(0).moving && l.get(0).what.startsWith("Kick is live"), "said first: " + l.get(0).what);
        need(l.size() == 4 && "Stamps".equals(l.get(1).what) && l.get(1).share > 0.3f, "then the dearest nodes, Stamps first: " + l.get(1).what + " " + l.get(1).share);
        Map<String, String> notes = AlcGraphCost.notes(c.shares);
        need(notes.containsKey("st") && !notes.containsKey("pen") && notes.get("st").matches("[0-9]+% of the weight"), "over a tenth is written under the node: " + notes);

        g = AlcGraph.read(AlcGraphBrushes.BUILT_IN.get("Night Vine"));
        need("Star size".equals(AlcGraphCost.title(g, "p2")) && "Ribbon (layer 2)".equals(AlcGraphCost.title(g, "r2")) && "Grow".equals(AlcGraphCost.title(g, "gr")),
                "names: " + AlcGraphCost.title(g, "p2") + ", " + AlcGraphCost.title(g, "r2"));
        AlcGraph empty = AlcGraph.read("");
        c = AlcGraphCost.measure(empty, new AlcGraphPins(), 1);
        need(AlcGraphCost.causes(empty, c) != null && !Float.isNaN(sum(c)), "a brush with nothing in it is no trouble");
    }

    static void claude() throws Exception {
        String nodes = lab("action", "nodes");
        String missing = "";
        for (AlcNodes.Type t : AlcNodes.all()) {
            missing += ("\n" + nodes).contains("\n" + t.id + " (" + t.name) ? "" : t.id + " ";
        }
        need(missing.length() == 0 && nodes.trim().split("\n").length == AlcNodes.all().size(), "nodes lists every node, a line each " + missing);
        need(nodes.contains("; seeds = ") && nodes.contains("in 1..16 layer"), "with settings and sockets");

        String text = AlcGraphBrushes.BUILT_IN.get("Night Vine").replace("name = Night Vine", "name = Bad Vine")
                + "wire cu.o -> gr.a\nwire cu.zip -> gr.a\nwire no.o -> gr.a\nwire l1.o -> r1.a\nnode zz zither 10 10\nhello\n";
        String said = lab("action", "save", "text", text);
        need(said.startsWith("Saved Bad Vine (") && said.contains(".nodebrush"), "saved: " + said.split("\n")[0]);
        need(said.contains("\ncu.o -> gr.a: A signal is a number, and that socket needs a path. Plug it into any setting instead."), "a wrong wire is named, and why");
        need(said.contains("\nl1.o -> r1.a: "), "and the other");
        need(said.contains("zither") && said.contains("hello") && said.contains("\ncu.zip -> gr.a: there is no socket cu.zip.") && said.contains("no.o -> gr.a"), "a node it doesn't know, and a line it can't read");
        AlcRecipe r = AlcRecipes.get("Bad Vine");
        need(r != null && r.graph != null && GraphRunCheck.frame(new AlcGraphRun(r.graph, GraphRunCheck.ink(60, 1), new AlcGraphPins()), new GraphRunCheck.Fake(), 100).size() >= 3, "the rest still draws, all three layers");
        need(lab("action", "list").contains("- Bad Vine (nodes)") && !lab("action", "list").contains("Ribbon (nodes)"), "list marks it");
        String back = lab("action", "get", "name", "Bad Vine");
        need(AlcGraph.isGraph(back) && back.contains("zither") && back.contains("wire cu.o -> gr.a") && back.contains("hello"), "get gives its text, all of it");
        need(!lab("action", "save", "text", AlcGraphBrushes.BUILT_IN.get("Night Vine"), "name", "Good Vine").contains("\n"), "a good one has nothing to add");
        String own = AlcGraph.read(AlcGraphBrushes.BUILT_IN.get("Ladybugs")).write("My Bugs");
        need(own.split("\nsvg ").length == 7 && !lab("action", "save", "text", own).contains("\n") && lab("action", "get", "name", "My Bugs").equals(own), "a brush with a drawing is saved and given back whole");
        said = lab("action", "save", "text", own + "svg s #zz0000 255 M0 0L5 5L0 9Z\nnode s2 mysvg 0 900\n");
        need(said.contains("svg s #zz0000 255 M0 0L5 5L0 9Z") && said.contains("\ns2: this My SVG has no drawing"), "an svg line it can't use is named, and a node without a drawing: " + said);
        lab("action", "delete", "name", "My Bugs");
        need(nodes.contains("svg <id> #rrggbb|layer") && nodes.contains("e.g. svg "), "nodes explains svg lines");
        lab("action", "delete", "name", "Bad Vine");
        need(AlcRecipes.get("Bad Vine") == null, "delete");
    }
}
