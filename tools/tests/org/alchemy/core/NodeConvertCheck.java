// needs module: brushLab
package org.alchemy.core;

import java.util.ArrayList;
import java.util.List;

/** Convert to Nodes: every slider brush that comes with Kinseam, drawn as it was and as nodes, under the same music */
public class NodeConvertCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    /** the first line that differs */
    static String line(String a, String b) {
        String[] x = a.split("\n"), y = b.split("\n");
        for (int i = 0; i < Math.min(x.length, y.length); i++) {
            if (!x[i].equals(y[i])) {
                return " " + x[i] + " / " + y[i];
            }
        }
        return "";
    }

    static final String[] WHEN = {"halfway", "as the pen lifts", "3 frames on", "8 frames on", "12 frames on", "25 frames on", "in the quiet"};

    /** where two brushes' drawings part ("": nowhere) */
    static String differ(AlcModule lab, AlcRecipe a, AlcRecipe b) throws Exception {
        List<List<NodeGrowthCheck.Shape>> x = NodeGrowthCheck.draw(lab, a), y = NodeGrowthCheck.draw(lab, b);
        StringBuilder all = new StringBuilder();
        for (int i = 0; i < x.size(); i++) {
            String d = NodeGrowthCheck.differ(x.get(i), y.get(i));
            if (i == 0 && a.write().contains("<- Wave")) {
                continue;   // under the pen a slider brush has the last frame's music and nodes have now's: a wave never waits, so it is 16 ms on
            }
            if (d.length() > 0) {
                all.append(WHEN[i]).append(": ").append(d.length() > 260 ? d.substring(0, 260) : d).append("  ");
            }
        }
        return all.toString();
    }

    public static void main(final String[] args) throws Exception {
        javax.swing.SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                AlcRecipes.sandboxSeed = 42L;
                try {
                    check(args);
                } catch (Exception ex) {
                    ex.printStackTrace(System.out);
                    fails++;
                }
            }
        });
        System.out.println(fails == 0 ? "OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }

    private static final String NIB = AlcNib.write(java.util.Collections.singletonList(AlcNib.polygon(3, 0)));

    /** variations, names that are taken, brushes that can't be, the button */
    static void more(AlcModule lab) throws Exception {
        AlcRecipe r = AlcRecipe.parse("name = V\npath.smooth = 30\nlayer = ribbon\nL1.width = 12\nlayer = dots\nL2.size = 5\nwire = L2.size <- Kick, straight, 0.5 .. 2, live\npins = L1.width\n"
                + "variation = Fat\n[Fat] L1.width = 40\n[Fat] L1.colour = along\nvariation = Wavy\n[Wavy] path.wave = 20\n[Wavy] L2.size = 9\nvariation = Bare\n[Bare] L2.on = off\n");
        need(r.variations.size() == 3, "the test brush has its variations");
        AlcGraphConvert.Result got = AlcGraphConvert.convert(r, "V nodes");
        AlcRecipe n = AlcRecipe.parse(got.recipe.write());
        need(got.left.toString().equals("[Fat, Bare]"), "variations that change which nodes there are stay behind, by name: " + got.left);
        need(n.variation("Wavy") != null, "one that changes settings comes along, even into a part only it uses");
        for (String v : new String[]{null, "Wavy"}) {
            String d = differ(lab, r.resolve(v), n.resolve(v));
            need(d.length() == 0, (v == null ? "Base" : v) + " draws the same as nodes. " + d);
        }
        need(AlcGraphConvert.nameFor("A", java.util.Arrays.asList("A", "b")).equals("A nodes")
                && AlcGraphConvert.nameFor("A", java.util.Arrays.asList("A", "a NODES")).equals("A nodes 2")
                && AlcGraphConvert.nameFor("A", java.util.Arrays.asList("A", "A nodes", "A nodes 2")).equals("A nodes 3"), "a taken name gets the next number");
        String[][] no = {{"layer = dots\nL1.nib = " + NIB + "\n", "nib"}, {"layer = stamps\nL1.shape = file:mine.svg\n", "file of yours"}, {"layer = shape\nL1.style = outline\n", "outline"}};
        for (String[] x : no) {
            String why = AlcGraphConvert.why(AlcRecipe.parse("name = N\n" + x[0]));
            need(why.contains(x[1]), "refused by the part's name: " + why);
        }
        need(AlcGraphConvert.why(n).length() > 0, "a node brush isn't converted again");
        // odd numbers in the new nodes, straight and down a wire
        AlcRecipe odd = AlcGraphConvert.convert(AlcRecipe.parse("name = O\npath.crawl = 40\npath.copies = 3\npath.scope = 5\nlayer = lines\nL1.count = 4\nL1.fray = 10\nL1.colour = along\n"), "O").recipe;
        String text = odd.write();
        for (String[] k : new String[][]{{"crawl1", "crawl", "inch"}, {"repeat1", "copies", "speed", "rowstep", "rowscale", "kickturn"}, {"ramp1", "colours", "hold", "place"}, {"lines1", "fray", "count"}}) {
            for (int i = 1; i < k.length; i++) {
                for (String v : new String[]{"NaN", "-1e9", "1e30", "0"}) {
                    for (String kind : new String[]{"mirror", "spin", "row"}) {
                        AlcRecipe q = AlcRecipe.parse(text.replaceAll("(?m)^set " + k[0] + "\\." + k[i] + " = .*\n", "").replace("set repeat1.kind = kaleido", "set repeat1.kind = " + kind)
                                + "set " + k[0] + "." + k[i] + " = " + v + "\nnode c9 curve 0 0\nset c9.lo = " + v + "\nset c9.hi = " + v + "\nnode k9 src-kick 0 0\nwire k9.o -> c9.a\nwire c9.o -> " + k[0] + "." + k[i] + "\n");
                        if (i > 1 && !kind.equals("spin")) {
                            continue;
                        }
                        for (List<NodeGrowthCheck.Shape> l : NodeGrowthCheck.draw(lab, q)) {
                            for (NodeGrowthCheck.Shape s : l) {
                                for (float f : s.pts) {
                                    if (Float.isNaN(f) || Float.isInfinite(f)) {
                                        need(false, k[0] + "." + k[i] + " = " + v + " draws a number that isn't one");
                                        return;
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        need(true, "odd numbers draw nothing odd");
        // the button
        AlcRecipes.save(r);
        AlcBrushLabWindow w = AlcBrushLabWindow.forTest();
        w.load("V");
        need(w.convertWhy() == null, "Convert to Nodes is on for a slider brush: " + w.convertWhy());
        w.chooseVariation("Wavy");
        need(String.valueOf(w.convertWhy()).contains("Base"), "a variation asks for Base first: " + w.convertWhy());
        w.chooseVariation("Base");
        String before = AlcRecipes.get("V").write();
        w.convertToNodes();
        need(w.working().graph != null && w.working().name.equals("V nodes") && "hidden".equals(w.convertWhy()), "it opens the copy: " + w.working().name);
        w.load("V");
        w.convertToNodes();
        need(w.working().name.equals("V nodes 2") && AlcRecipes.names().contains("V nodes"), "twice makes two: " + w.working().name);
        need(AlcRecipes.get("V").write().equals(before), "the slider brush is as it was");
        w.load("Glitter Fall");
        need(String.valueOf(w.convertWhy()).contains("palette"), "off, with the reason: " + w.convertWhy());
        w.dispose();
        for (String x : new String[]{"V", "V nodes", "V nodes 2"}) {
            AlcRecipes.delete(x);
        }
    }

    static void check(String[] args) throws Exception {
        AlcModule lab = ListShapesCheck.lab();
        List<String> names = new ArrayList<String>(), refused = new ArrayList<String>();
        for (String n : AlcRecipes.exampleNames()) {
            if (AlcRecipes.get(n).graph == null && (args.length == 0 || n.matches(args[0]))) {
                names.add(n);
            }
        }
        if (args.length == 0) {
            more(lab);
        }
        for (int i = 0; i < names.size(); i++) {
            AlcRecipe r = AlcRecipes.get(names.get(i));
            String why = AlcGraphConvert.why(r);
            if (why.length() > 0) {
                refused.add(r.name + ": " + why);
                continue;
            }
            AlcRecipe n = AlcGraphConvert.convert(r, r.name + " nodes").recipe;
            String text = n.write();
            AlcRecipe again = AlcRecipe.parse(text);
            need(again.graph != null && again.graph.problems().isEmpty() && again.write().equals(text), r.name + " is written and read the same" + (again.graph == null ? "" : " " + again.graph.problems() + line(text, again.write())));
            NodeGrowthCheck.size = i % 2 == 0 ? 100 : 150;   // (Size scales lengths, some of them twice)
            String d = differ(lab, r, again);
            need(d.length() == 0, r.name + " draws the same as nodes. " + d);
            if (d.length() > 0) {
                System.out.println("  (twice as it was: " + differ(lab, r, r) + ")");
            }
        }
        System.out.println("refused: " + refused);
        need(args.length > 0 || refused.size() == 2, "two of the " + names.size() + " are refused, by the part no node has: " + refused.size());
    }
}
