package org.alchemy.core;

import java.awt.Color;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.swing.SwingUtilities;

/** Variations of a brush made of nodes: in the file, in the editor, in the Lab, on the toolbar and in the brush list */
public class NodeVariationCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static final String BASE = "nodebrush = 1\nname = Vary\nnode pen pen 0 0\nnode w wave 200 0\nset w.wave = 20\nnode r ribbon 400 0\nset r.width = 12\nnode p pin 200 200\nset p.pin = 1\nset p.v = 1.5\n"
            + "node l layer 600 0\nset l.c1 = #ff0000\nnode m ribbon 400 300\nnode l2 layer 600 300\nnode out brush 900 0\nwire pen.o -> w.a\nwire w.o -> r.a\nwire p.o -> r.width\nwire r.o -> l.a\nwire pen.o -> m.a\nwire m.o -> l2.a\nwire l.o -> out.1\nwire l2.o -> out.2\n";
    static final String VARS = "toolbar.size = 120\nvariation = Up tempo\n[Up tempo] w.wave = 60\n[Up tempo] l.c1 = #00ff00\n[Up tempo] p.v = 0.5\n[Up tempo] order = front\n[Up tempo] toolbar.size = 200\nvariation = Calm\n[Calm] w.wave = 2\n";

    static AlcGraph.Node node(AlcRecipe r, String id) {
        return r.graph.node(id);
    }

    static void file() {
        AlcRecipe r = AlcRecipe.parse(BASE + VARS);
        need(r.graph != null && r.graph.kept.isEmpty() && r.graph.problems().isEmpty(), "the new lines are understood: " + r.graph.problems());
        need(r.variations.size() == 2 && r.toolbar.get("size") == 120, "two variations and a toolbar value");
        need(r.write().equals(BASE + VARS), "written back as it was:\n" + r.write());
        AlcRecipe u = r.resolve("Up tempo");
        need(u.graph.num(node(u, "w"), "wave") == 60 && u.graph.colour(node(u, "l"), "c1").equals(Color.GREEN) && u.graph.num(node(u, "p"), "v") == 0.5f
                && "front".equals(u.graph.order) && u.toolbar.get("size") == 200 && u.graph.num(node(u, "r"), "width") == 12, "a variation changes what it says, the rest is Base's");
        need(r.graph.num(node(r, "w"), "wave") == 20 && r.resolve("").graph.num(node(r, "w"), "wave") == 20, "Base is as it was");
        need(AlcRecipe.diff(r, u).equals(r.variation("Up tempo").over), "what it changes is found again: " + AlcRecipe.diff(r, u));
        need(AlcRecipe.diff(r, r.resolve("")).isEmpty(), "Base changes nothing");
        // back to a setting's default is a change too
        AlcRecipe d = r.resolve("");
        d.graph.put(node(d, "w"), "wave", "16");
        r.putVariation("Plain", AlcRecipe.diff(r, d));
        AlcRecipe again = AlcRecipe.parse(r.write()).resolve("Plain");
        need(again.graph.num(node(again, "w"), "wave") == 16, "a variation can go back to a default");
        // strange lines
        AlcRecipe s = AlcRecipe.parse(BASE + VARS + "[Up tempo] gone.wave = 3\n[Up tempo] w.nonsense = 3\n[Up tempo] w.wavelength = NaN\n[Nobody] w.wave = 4\n[Calm] pen = \n[Calm]\n[Calm] order = sideways\nrubbish\n");
        AlcRecipe q = s.resolve("Up tempo"), c = s.resolve("Calm");
        need(q.graph.num(node(q, "w"), "wave") == 60 && q.graph.num(node(q, "w"), "wavelength") == r.graph.num(node(r, "w"), "wavelength") && c.graph.order.equals("back"), "lines that make no sense are passed over");
        need(s.graph.kept.contains("rubbish"), "and a line that isn't a variation's is still kept");
        AlcRecipe moved = s.resolve("");
        moved.graph.nodes.remove(node(moved, "w"));
        need(!AlcRecipe.sameLayers(s, moved) && AlcRecipe.sameLayers(s, q) && AlcRecipe.sameLayers(s, c), "the same nodes and wires, or not");
        AlcRecipe x = s.resolve("");
        node(x, "w").x += 300;
        node(x, "w").preview = true;
        need(AlcRecipe.sameLayers(s, x) && AlcRecipe.diff(s, x).isEmpty(), "where nodes stand and open previews are no change");
        need(AlcRecipe.diff(AlcRecipe.parse("name = L\nlayer = ribbon\n"), AlcRecipe.parse("name = L\nlayer = ribbon\nL1.width = 30\n")).size() == 1, "slider brushes' as before");
        boolean thrown = false;
        try {
            AlcRecipe.diff(s, AlcRecipe.parse("name = L\nlayer = ribbon\n"));
        } catch (IllegalArgumentException ex) {
            thrown = true;
        }
        need(thrown, "a node brush can't be a variation of a slider brush");
    }

    static void editor() {
        AlcRecipe r = AlcRecipe.parse(BASE);
        AlcGraphEdit e = new AlcGraphEdit(r.graph, new Runnable() {

            public void run() {
            }
        });
        e.fixed("Every variation has the same nodes.");
        String was = r.graph.write("x");
        AlcDrawing none = null;
        Object[] refused = {e.add("wave", 0, 0), e.addOnWire("smooth", 0, 0, 0), e.addFrom("ribbon", "pen", "o", true, 0, 0), e.duplicate("w"), e.delete("w"), e.delete(Arrays.asList("w", "r")),
            e.duplicate(Arrays.asList("w", "r")).isEmpty() ? null : "", e.paste(BASE, 0, 0).isEmpty() ? null : "", e.connect("pen", "o", "r", "a"), e.disconnect(0)};
        for (int i = 0; i < refused.length; i++) {
            need(refused[i] == null || Boolean.FALSE.equals(refused[i]), "refused in a variation (" + i + ")");
        }
        e.rename("p", "Other");
        e.order("hand");
        e.moveLayer(0, 1);
        need(r.graph.write("x").equals(was) && !e.canUndo() && e.refused() && e.said().equals("Every variation has the same nodes."), "nothing changed, and why: " + e.said());
        need(e.copy(Arrays.asList("w", "r")) != null, "copying is allowed");
        e.set("w", "wave", "44");
        e.order("front");
        e.move("w", 10, 10);
        e.preview("w", true);
        need(r.graph.num(r.graph.node("w"), "wave") == 44 && r.graph.order.equals("front") && r.graph.node("w").x == 10 && r.graph.node("w").preview, "settings, order, places and previews can change");
    }

    static void lab(File dir) throws Exception {
        Files.write(new File(dir, "Vary.nodebrush").toPath(), BASE.getBytes(StandardCharsets.UTF_8));
        AlcBrushLabWindow w = AlcBrushLabWindow.forTest();
        w.load("Vary");
        need(w.variationItems().get(0).equals("Base") && w.variationItems().size() == 4, "a node brush has a Variation list: " + w.variationItems());
        AlcNodeView v = w.nodes();
        // a change to the nodes that isn't saved in Base yet
        v.canvas.edit().add("dots", 0, 700);
        w.newVariation("Too soon");
        need(AlcRecipes.variationNames("Vary").isEmpty(), "new nodes must be saved in Base first");
        w.load("Vary");
        w.nodes().canvas.edit().set("w", "wave", "50");
        w.newVariation("Big");
        need(w.variation().equals("Big") && AlcRecipes.variation().equals("Big") && AlcRecipes.variationNames("Vary").equals(Arrays.asList("Big")), "a variation from what the Lab shows");
        need(AlcRecipes.get("Vary").graph.num(AlcRecipes.get("Vary").graph.node("w"), "wave") == 20, "Base isn't changed by it");
        AlcNodeCanvas c = w.nodes().canvas;
        need(c.edit().graph().num(c.edit().graph().node("w"), "wave") == 50 && c.differs("w", "wave") && !c.differs("w", "wavelength") && !c.differs("r", "width"), "the setting it changes has a dot, the others none");
        need(c.edit().add("dots", 0, 0) == null && c.edit().refused(), "no new nodes in a variation: " + c.edit().said());
        c.edit().move("w", 222, 33);
        c.edit().set("l", "c1", "#123456");
        c.edit().set("p", "v", "0.25");
        AlcRecipe f = AlcRecipes.forDrawing();
        need(f.graph.num(f.graph.node("w"), "wave") == 50 && AlcGraphPins.of("Vary", "Big").value("p", 9) == 0.25f && AlcGraphPins.of("Vary", "").value("p", 9) != 0.25f, "the next stroke draws it, unsaved too, and its pins are its own");
        w.save();
        AlcRecipe saved = AlcRecipe.parse(new String(Files.readAllBytes(new File(dir, "Vary.nodebrush").toPath()), StandardCharsets.UTF_8));
        need(saved.variation("Big") != null && saved.variation("Big").over.size() == 3 && "#123456".equals(saved.variation("Big").over.get("l.c1")) && saved.graph.num(saved.graph.node("w"), "wave") == 20,
                "saved: only what it changes: " + (saved.variation("Big") == null ? null : saved.variation("Big").over));
        need(saved.graph.node("w").x == 222, "where the nodes stand is kept for all");
        c.useBase("w", "wave");
        need(c.edit().graph().num(c.edit().graph().node("w"), "wave") == 20 && !c.differs("w", "wave"), "Use the base value puts Base's back");
        c.edit().undo();
        need(c.differs("w", "wave"), "and undo undoes it");
        w.save();
        w.renameVariation("Bigger");
        need(AlcRecipes.variationNames("Vary").equals(Arrays.asList("Bigger")) && w.variation().equals("Bigger"), "renamed");
        // Base changes reach it, and its own settings stay; a node gone from Base goes from it
        w.chooseVariation("Base");
        c = w.nodes().canvas;
        need(c.edit().graph().num(c.edit().graph().node("w"), "wave") == 20 && !c.differs("w", "wave"), "back in Base");
        c.edit().set("r", "width", "33");
        c.edit().add("dots", 0, 900);
        w.save();
        need(AlcRecipes.variationNames("Vary").size() == 1, "saving Base keeps its variations");
        w.chooseVariation("Bigger");
        c = w.nodes().canvas;
        need(c.edit().graph().num(c.edit().graph().node("r"), "width") == 33 && c.edit().graph().num(c.edit().graph().node("w"), "wave") == 50 && c.edit().graph().has("dots"), "Base's changes reach the variation");
        w.chooseVariation("Base");
        w.nodes().canvas.edit().delete("w");
        w.save();
        need(!AlcRecipes.get("Vary").variation("Bigger").over.containsKey("w.wave") && AlcRecipes.get("Vary").variation("Bigger").over.containsKey("l.c1"), "a node deleted in Base goes from its variations");
        // the toolbar or a Scene switches
        AlcRecipes.setVariation("Bigger");
        need(w.variation().equals("Bigger") && w.nodes().canvas.edit().graph().colour(w.nodes().canvas.edit().graph().node("l"), "c1").equals(new Color(0x123456)), "the Lab follows a switch made elsewhere");
        w.deleteVariation();
        need(w.variation().equals("") && AlcRecipes.variationNames("Vary").isEmpty() && w.nodes().canvas.edit().add("dots", 0, 0) != null, "deleted: back in Base, where nodes can be added");
        w.dispose();
    }

    static void list() throws Exception {
        AlcRecipe r = AlcRecipe.parse(BASE + VARS);
        r.name = "Listed";
        AlcRecipes.save(r);
        AlcRecipes.setCurrent("Listed");
        AlcRecipes.setVariation("Calm");
        Map<String, String> on = new LinkedHashMap<String, String>();
        on.put("Size", "150");
        on.put("Pin 1", "100");   // 200%
        need("Now".equals(AlcBrushList.saveVariation("Listed", "Now", on)), "Save as variation from the brush list");
        AlcRecipe.Variation v = AlcRecipes.get("Listed").variation("Now");
        need(v != null && "150".equals(v.over.get("toolbar.size")) && "2".equals(v.over.get("p.v")) && "2".equals(v.over.get("w.wave")), "keeps the toolbar, the pin where it stands and what the variation in use changed: " + (v == null ? null : v.over));
        // pins: each variation its own
        AlcGraphPins calm = AlcGraphPins.of("Listed", "Calm"), base = AlcGraphPins.of("Listed", "");
        need(calm != base && base == AlcGraphPins.of("Listed") && AlcRecipes.get("Listed").resolve("Calm").pinsNow() == calm && AlcRecipes.get("Listed").pinsNow() == base && AlcRecipes.get("Listed").resolve("Calm").copy().pinsNow() == calm, "each variation has pins of its own");
        calm.set("p", 1.9f);
        base.set("p", 0.1f);
        r = AlcRecipes.get("Listed");
        r.graph.put(r.graph.node("r"), "width", "50");
        AlcRecipes.setVariation("Calm");
        AlcRecipes.save(r);
        need(base.value("p", 0) == 0.1f, "saving in Calm leaves Base's moved pin alone");
        r = AlcRecipes.get("Listed");
        r.graph.put(r.graph.node("p"), "v", "1.2");
        AlcRecipes.setVariation("");
        AlcRecipes.save(r);
        need(base.value("p", 0) == 1.2f && calm.value("p", 1.2f) == 1.2f, "a new pin value in Base reaches a variation that doesn't change it");
        // a preset becomes a variation
        need(AlcBrushList.liveOver(r.resolve("Up tempo"), on).get("p.v").equals("2") && !AlcBrushList.liveOver(r.resolve("Up tempo"), new LinkedHashMap<String, String>()).containsKey("p.v"), "a preset's pin is kept by its node");
    }

    public static void main(String[] a) throws Exception {
        final File dir = Files.createTempDirectory("brushes").toFile();
        System.setProperty("kinseam.brushesDir", dir.getPath());
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                try {
                    file();
                    editor();
                    lab(dir);
                    list();
                } catch (Throwable t) {
                    t.printStackTrace(System.out);
                    fails++;
                }
            }
        });
        System.exit(fails == 0 ? 0 : 1);
    }
}
