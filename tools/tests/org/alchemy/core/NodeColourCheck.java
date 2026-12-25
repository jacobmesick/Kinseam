// needs module: brushLab
package org.alchemy.core;

/** Convert to Nodes: made-up brushes with every part, and every colour rule on every kind of layer, drawn both ways */
public class NodeColourCheck {

    /** every part none of the built-in brushes has, or has only one way */
    static void parts(AlcModule lab) throws Exception {
        String marks = "layer = ribbon\nL1.width = 14\n", smooth = "name = P\npath.smooth = 40\n";
        String[] tries = {
            // signals of every kind, two on one setting, a pin at 0 and one that is wired
            smooth + "layer = stamps\nL1.shape = star\nL1.size = 14\nL1.spacing = 20\nL1.scatter = 8\nL1.spin = 60\nL1.rough = 30\nwire = L1.size <- Random, smooth, 0.4 .. 1.6, ink\nwire = L1.size <- Kick random, straight, 0.6 .. 1.4, live\n"
                    + "wire = L1.turn <- Noise, straight, -1 .. 2, live\nwire = L1.scatter <- Bass, step, 0 .. 2, live, decay 500\npins = L1.size, L1.spin\n",
            smooth + "path.taper = 50\npath.jitter = 4\npath.wave = 9\n" + marks + "wire = L1.width <- Pressure, ease out, 0.2 .. 1.5, ink\nwire = path.wave <- Highs, straight, 0 .. 2, live, decay 200\nwire = L1.width <- Random, straight, 0.5 .. 1, live\n",
            smooth + "layer = lines\nL1.count = 5\nL1.gap = 9\nL1.width = 3\nL1.fray = 20\nL1.colour = along\nL1.gradstart = 30\nL1.movex = 12\nL1.opacity = 150\nwire = L1.opacity <- Level, straight, 0.4 .. 1, live\n",
            // two layers, one of them off; and copies over a layer that glows
            smooth + "path.copies = 3\npath.copykind = spin\npath.turn = 40\npath.kickturn = 30\n" + marks + "L1.colour = along\nlayer = dots\nL2.on = off\nL2.size = 9\nlayer = dots\nL3.size = 6\nL3.spacing = 14\nL3.colour = random\nL3.pulse = 50\n",
            smooth + "path.crawl = 40\npath.crawlmode = comet\npath.inch = 60\npath.scope = 12\npath.taper = 30\n" + marks + "layer = dots\nL2.size = 5\nL2.spacing = 12\n",
            smooth + "path.crawl = 30\npath.crawlmode = bounce\npath.inch = 40\npath.glitch = 30\npath.slice = 20\nlayer = dots\nL1.size = 6\nL1.spacing = 9\nL1.colour = tint\nL1.tint = 60\nwire = L1.tint <- Along, straight, 0 .. 1.6, ink\n",
        };
        for (int i = 0; i < tries.length; i++) {
            AlcRecipe r = AlcRecipe.parse(tries[i]);
            String kept = r.write(), lost = "";
            for (String line : tries[i].split("\\n")) {
                lost += kept.contains(line + "\n") ? "" : line + "; ";
            }
            NodeConvertCheck.need(lost.length() == 0, "parts " + i + " is read as it is meant. " + lost);
            String d = NodeConvertCheck.differ(lab, r, AlcRecipe.parse(AlcGraphConvert.convert(r, "x").recipe.write()));
            NodeConvertCheck.need(d.length() == 0, "parts " + i + " draws the same as nodes. " + d);
        }
        // every colour rule on every kind of layer, over a made-up gradient of two and of four colours
        StringBuilder odd = new StringBuilder();
        java.util.prefs.Preferences pals = java.util.prefs.Preferences.userRoot().node("org/alchemy/palettes");
        pals.put("Pair", "#10a020,#e0c040");
        pals.put("Sunset", "#301040,#c03050,#f08030,#f0e0a0");
        for (int i = 0; i < 11; i++) {
            NodeGrowthCheck.strip.add(java.awt.Color.getHSBColor(i / 11f, 0.8f, 0.9f));
        }
        int same = 0;
        for (String type : new String[]{"ribbon", "lines", "dots", "stamps", "shape", "grow", "cells", "contours", "emit"}) {
            for (String c : new String[]{"mine", "second", "alt1", "alt2", "along", "inward", "across", "spectrum", "tint", "random", "palette"}) {
                String[] some = "palette".equals(c) ? new String[]{"", "random", ":Pair", ":Sunset", ":Sunset random"} : null;
                for (String g : some != null ? some : new String[]{"", "two:#ff0000,#0000ff", "Sunset"}) {
                    if (g.length() > 0 && AlcRecipe.indexOf(new String[]{"mine", "second"}, c) >= 0 || some == null && (type.hashCode() + c.hashCode() + g.length() & 1) == 1 && g.equals("Sunset")) {
                        continue;
                    }
                    AlcRecipe r = AlcRecipe.parse("name = C\nlayer = " + type + "\nL1.colour = " + c + (some != null ? g.replace(" ", "").replace("random", "") + (g.endsWith("random") ? "\nL1.pick = random" : "")
                            : g.length() > 0 ? "\nL1.gradient = " + g : "") + "\nL1.gradstart = 25\nL1.tint = 70\n");
                    if (AlcGraphConvert.why(r).length() > 0) {
                        NodeConvertCheck.need(c.equals("palette") && (type.equals("emit") || type.equals("contours") && g.endsWith("random")), type + " " + c + " can't be converted: " + AlcGraphConvert.why(r));
                        continue;
                    }
                    String d = NodeConvertCheck.differ(lab, r, AlcRecipe.parse(AlcGraphConvert.convert(r, "x").recipe.write()));
                    same += d.length() == 0 ? 1 : 0;
                    odd.append(d.length() == 0 ? "" : "\n     " + type + " " + c + " " + g + ": " + (d.length() > 330 ? d.substring(0, 330) : d));
                }
            }
        }
        NodeConvertCheck.need(odd.length() == 0, same + " mixes of layer and colour draw the same as nodes" + odd);
    }

    public static void main(String[] args) throws Exception {
        final AlcModule lab = ListShapesCheck.lab();
        javax.swing.SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                AlcRecipes.sandboxSeed = 42L;
                try {
                    parts(lab);
                } catch (Exception ex) {
                    ex.printStackTrace(System.out);
                    NodeConvertCheck.fails++;
                }
            }
        });
        System.out.println(NodeConvertCheck.fails == 0 ? "OK" : NodeConvertCheck.fails + " FAILED");
        System.exit(NodeConvertCheck.fails == 0 ? 0 : 1);
    }
}
