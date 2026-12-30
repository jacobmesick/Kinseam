package org.alchemy.core;

import java.io.File;
import java.nio.file.Files;
import java.util.List;

/** Brush Lab recipes: the file format, clamping, junk tolerance and the Brushes folder. */
public class RecipeCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    public static void main(String[] args) throws Exception {
        File dir = Files.createTempDirectory("brushes").toFile();
        System.setProperty("kinseam.brushesDir", dir.getPath());

        List<String> names = AlcRecipes.names();
        need(names.size() >= 6, "six built-ins listed: " + names);
        for (String n : new String[]{"Ribbon", "Neon Lines", "Dot Trail", "Confetti", "Ink Brush", "Garland",
            "Chrome Ribbon", "Glass Ink", "Pulse Lines", "Oil Ribbon", "Kick Speaker", "Black Hole", "Drift Ink", "Log", "Pebble", "Banner", "Streamer"}) {
            need(names.contains(n) && AlcRecipes.isBuiltIn(n), "built-in " + n);
            AlcRecipe r = AlcRecipes.get(n);
            need(r != null && r.write().equals(AlcRecipe.parse(r.write()).write()), n + " round-trips");
        }
        for (String n : names) {
            if (!AlcRecipes.isBuiltIn(n)) {
                continue;
            }
            AlcRecipe r = AlcRecipes.get(n);
            if (r.graph != null) {   // made of nodes: its pins are nodes
                int pins = 0;
                for (AlcGraph.Node p : r.graph.nodes) {
                    pins += AlcNodes.isPin(p.type) ? 1 : 0;
                }
                need(pins <= AlcRecipe.MAX_PINS && r.graph.problems().isEmpty(), n + " comes with at most 8 pin nodes, as many as the dashboard shows, and nothing wrong: " + pins + " " + r.graph.problems());
                continue;
            }
            boolean all = r.pins.size() >= 2 && r.pins.size() <= 4;
            for (String k : r.pins) {
                all &= r.isSetting(k);
            }
            need(all, n + " comes with 2-4 pins it has: " + r.pins);
        }
        // the shading examples: made only from the Lab's own options
        AlcRecipe chrome = AlcRecipes.get("Chrome Ribbon"), glassInk = AlcRecipes.get("Glass Ink"), pulse = AlcRecipes.get("Pulse Lines");
        need(chrome != null && "metal".equals(chrome.layers[0].shading) && chrome.get("L1.depth") == 60 && chrome.wires.size() == 1
                && chrome.pins.contains("L1.depth"), "Chrome Ribbon: Metal, Depth 60, wired to the bass");
        need(glassInk != null && "glass".equals(glassInk.layers[0].shading) && glassInk.get("L1.depth") == 70
                && "fluid".equals(glassInk.flowSource), "Glass Ink: Glass, Depth 70, in the canvas fluid");
        need(pulse != null && "lines".equals(pulse.layers[0].type) && pulse.get("L1.travel") == 80 && pulse.wires.size() == 1
                && "flat".equals(pulse.layers[0].shading), "Pulse Lines: flat lines with Travel 80, wired to the kick");
        // Pulse and Reach: on every layer type, saved only when set
        for (String t : new String[]{"ribbon", "shape", "lines", "dots", "stamps"}) {
            java.util.List<String> ks = java.util.Arrays.asList(AlcRecipe.keysFor(t));
            need(ks.contains("pulse") && ks.contains("reach"), t + " layers have Pulse and Reach");
        }
        AlcRecipe pr = AlcRecipe.parse("name = P\nlayer = ribbon\nL1.pulse = -40\nL1.reach = 250\n");
        need(pr.get("L1.pulse") == -40 && pr.get("L1.reach") == 250, "pulse and reach read: " + pr.get("L1.pulse") + ", " + pr.get("L1.reach"));
        AlcRecipe pr2 = AlcRecipe.parse(pr.write());
        need(pr2.get("L1.pulse") == -40 && pr2.get("L1.reach") == 250, "and round-trip");
        String plainQ = AlcRecipe.parse("name = Q\nlayer = ribbon\n").write();
        need(!plainQ.contains("pulse") && !plainQ.contains("reach"), "left out at 0");
        need(AlcRecipe.parse("name = R\nlayer = ribbon\nL1.pulse = -500\n").get("L1.pulse") == -100, "Pulse clamps to -100..100");
        // the Pulse examples: made only from the Lab's own options
        AlcRecipe kSp = AlcRecipes.get("Kick Speaker"), bh = AlcRecipes.get("Black Hole"), di = AlcRecipes.get("Drift Ink");
        need(kSp != null && kSp.get("L1.pulse") == 70 && kSp.wires.size() == 1 && kSp.wires.get(0).target.equals("L1.pulse")
                && kSp.wires.get(0).source.equals("Kick") && kSp.wires.get(0).live && kSp.wires.get(0).decay == 250,
                "Kick Speaker: Pulse 70, wired Live to the Kick, decay 250");
        need(bh != null && bh.get("L1.pulse") == -60 && bh.wires.size() == 1 && bh.wires.get(0).source.equals("Bass")
                && bh.wires.get(0).target.equals("L1.pulse") && bh.wires.get(0).live, "Black Hole: Pulse -60, wired Live to the Bass");
        need(di != null && "fluid".equals(di.flowSource) && di.get("flow.time") == AlcFlow.NEVER && "both".equals(di.walls),
                "Drift Ink: Canvas fluid ink that never stops flowing, Walls: both");
        need(kSp.pins.contains("L1.pulse") && kSp.pins.contains("L1.reach") && bh.pins.contains("L1.pulse"), "the speakers pin Pulse and Reach");
        // the Driftwood examples: made only from the Lab's own options
        AlcRecipe logR = AlcRecipes.get("Log"), peb = AlcRecipes.get("Pebble");
        need(logR != null && "driftwood".equals(logR.flowSource) && logR.get("flow.weight") == 70 && logR.get("flow.spin") == 40
                && logR.get("flow.time") == AlcFlow.NEVER && "ribbon".equals(logR.layers[0].type), "Log: a heavy Driftwood ribbon that floats for ever");
        need(peb != null && "driftwood".equals(peb.flowSource) && peb.get("flow.weight") == 20 && peb.get("flow.spin") == 80
                && peb.get("flow.bounce") == 70 && "shape".equals(peb.layers[0].type), "Pebble: a light, bouncy filled Driftwood shape");
        need(logR.pins.contains("flow.weight") && peb.pins.contains("flow.bounce"), "they pin Weight and Bounce");
        // the Flag examples
        AlcRecipe ban = AlcRecipes.get("Banner"), stm = AlcRecipes.get("Streamer");
        need(ban != null && "flag".equals(ban.flowSource) && "start".equals(ban.pin) && ban.get("flow.stiffness") >= 60
                && ban.layers[0].type.equals("ribbon") && ban.get("L1.width") >= 16 && ban.wires.size() == 1, "Banner: a wide, stiff flag, Wind wired to Bass");
        need(stm != null && "flag".equals(stm.flowSource) && stm.get("flow.stiffness") <= 10 && stm.get("flow.flutter") >= 80
                && stm.get("L1.width") <= 4, "Streamer: a thin, silky flag with lots of flutter");
        need(ban.get("flow.time") == AlcFlow.NEVER && stm.get("flow.time") == AlcFlow.NEVER, "both wave all set");
        AlcRecipe oilR = AlcRecipes.get("Oil Ribbon");
        need(oilR != null && "oil".equals(oilR.layers[0].shading) && oilR.get("L1.depth") == 50 && oilR.wires.size() == 1
                && oilR.wires.get(0).target.equals("L1.depth") && oilR.pins.contains("L1.width") && oilR.pins.contains("L1.depth"),
                "Oil Ribbon: Oil slick, Depth 50, wired to the bass");

        AlcRecipe r = AlcRecipe.parse("name = Test\n"
                + "path.wave = 12\n"
                + "this is junk\n"
                + "path.smooth = banana\n"
                + "layer = lines\n"
                + "L1.width = 999\n"
                + "L1.colour = across\n"
                + "layer = dots\nlayer = dots\nlayer = dots\nlayer = dots\n"
                + "wire = L1.width <- Pressure, ease in, 0.2 .. 1.5, ink\n"
                + "wire = L1.width <- Bass, straight, 0 .. 2, live, decay 200\n"
                + "wire = L1.width <- Kick, straight, 1 .. 3, live\n"
                + "wire = L1.width <- Hat, straight, 1 .. 2, live\n"
                + "wire = L1.width <- Snare, straight, 1 .. 2, live\n"
                + "wire = nonsense\n"
                + "wire = L9.width <- Bass, straight, 0 .. 1, live\n");
        need("Test".equals(r.name), "name");
        need(r.get("path.wave") == 12, "path.wave 12");
        need(r.get("path.smooth") == AlcRecipe.range("path.smooth").def, "bad number -> default");
        need(r.layers.length == 4, "layers capped at 4, got " + r.layers.length);
        need(r.get("L1.width") == 80, "L1.width clamped to 80, got " + r.get("L1.width"));
        need("lines".equals(r.layers[0].type) && "across".equals(r.layers[0].colour), "layer 1 lines, across");
        need(r.wiresFor("L1.width").size() == 4, "4 wires per setting (the fifth dropped), got " + r.wiresFor("L1.width").size());
        need(r.wires.size() == 4, "junk and unknown-target wires dropped, got " + r.wires.size());
        AlcRecipe.Wire w = r.wiresFor("L1.width").get(1);
        need("Bass".equals(w.source) && w.live && w.decay == 200 && w.from == 0 && w.to == 2, "wire fields");
        AlcRecipe back = AlcRecipe.parse(r.write());
        need(back.write().equals(r.write()), "parsed recipe round-trips");
        AlcRecipe c = r.copy();
        c.set("L1.width", 5);
        c.wires.clear();
        need(r.get("L1.width") == 80 && r.wires.size() == 4, "copy is deep");
        need(AlcRecipe.parse("").layers.length == 1, "empty text -> one ribbon layer");

        // folder
        AlcRecipe mine = AlcRecipes.get("Ribbon");
        mine.name = "My Ribbon";
        AlcRecipes.save(mine);
        need(new File(dir, "My Ribbon.brush").isFile(), "saved as My Ribbon.brush");
        need(AlcRecipes.names().contains("My Ribbon") && !AlcRecipes.isBuiltIn("My Ribbon"), "listed, not built-in");
        AlcRecipe over = AlcRecipes.get("Confetti");
        over.set("path.wave", 33);
        AlcRecipes.save(over);
        need(AlcRecipes.get("Confetti").get("path.wave") == 33, "a file overrides the built-in of the same name");
        need(AlcRecipes.names().indexOf("Confetti") == AlcRecipes.names().lastIndexOf("Confetti"), "listed once");
        Files.write(new File(dir, "Broken.brush").toPath(), new byte[]{0, 1, 2, (byte) 0xff});
        need(AlcRecipes.names().contains("My Ribbon"), "a broken file doesn't stop the others");
        need(AlcRecipes.delete("My Ribbon") && !AlcRecipes.names().contains("My Ribbon"), "delete a file");
        need(!AlcRecipes.delete("Ribbon"), "a built-in can't be deleted");
        need(AlcRecipes.delete("Confetti") && AlcRecipes.get("Confetti").get("path.wave") != 33, "deleting the override brings back the built-in");

        // the Lab's unsaved copy never hides a newer save or a delete of the same recipe
        AlcRecipe a = AlcRecipes.get("Ribbon");
        a.name = "Stale";
        AlcRecipes.save(a);
        AlcRecipes.setCurrent("Stale");
        AlcRecipe open = AlcRecipes.get("Stale");
        open.set("L1.width", 3);
        AlcRecipes.setWorking(open);
        need(AlcRecipes.forDrawing().get("L1.width") == 3, "the Lab's unsaved copy draws");
        AlcRecipe newer = AlcRecipes.get("Stale");
        newer.set("L1.width", 44);
        AlcRecipes.save(newer);
        need(AlcRecipes.forDrawing().get("L1.width") == 44, "a newer save of the same recipe wins over the stale copy");
        AlcRecipes.setWorking(AlcRecipes.get("Stale"));
        AlcRecipes.delete("Stale");
        need(!"Stale".equals(AlcRecipes.current()) && AlcRecipes.forDrawing() != null && !"Stale".equals(AlcRecipes.forDrawing().name),
                "deleting the recipe in use falls back to another");

        AlcRecipe fv = AlcRecipe.parse("name = FV\nlayer = ribbon\nvariation = Filled\n[Filled] fill = loop\n");
        need("loop".equals(fv.resolve("Filled").fill) && "".equals(fv.resolve("").fill), "a variation's Fill is drawn: " + fv.resolve("Filled").fill);

        // the variation in use
        AlcRecipe vb = AlcRecipe.parse("name = Var Test\nlayer = ribbon\nL1.width = 30\nvariation = Thin\n[Thin] L1.width = 4\n");
        AlcRecipes.save(vb);
        AlcRecipes.setCurrent("Var Test");
        need("".equals(AlcRecipes.variation()) && AlcRecipes.forDrawing().get("L1.width") == 30, "a brush starts on its base");
        AlcRecipes.setVariation("Thin");
        need("Thin".equals(AlcRecipes.variation()) && AlcRecipes.forDrawing().get("L1.width") == 4, "the variation draws");
        need(AlcRecipes.variationNames("Var Test").equals(java.util.Arrays.asList("Thin")) && AlcRecipes.variationNames("Nope").isEmpty(), "variation names");
        AlcRecipes.setVariation("Nope");
        need("".equals(AlcRecipes.variation()), "an unknown variation is the base");
        AlcRecipes.setVariation("Thin");
        AlcRecipes.setCurrent("Ribbon");
        AlcRecipes.setCurrent("Var Test");
        need("".equals(AlcRecipes.variation()), "changing brush goes back to the base");
        AlcRecipes.setVariation("Thin");
        AlcRecipe gone = AlcRecipes.get("Var Test");
        gone.deleteVariation("Thin");
        AlcRecipes.save(gone);
        need("".equals(AlcRecipes.variation()) && AlcRecipes.forDrawing().get("L1.width") == 30, "a deleted variation in use falls back to the base");
        AlcRecipes.delete("Var Test");

        // Swath round: Tint, bar and square stamps, the Swath built-in
        AlcRecipe.Range tr = AlcRecipe.range("L1.tint");
        need(tr != null && tr.min == 0 && tr.max == 100 && tr.def == 0, "Tint is a 0..100 setting, default 0");
        for (String t : AlcRecipe.TYPES) {
            need(java.util.Arrays.asList(AlcRecipe.keysFor(t)).contains("tint"), t + " layers have Tint");
        }
        need(AlcRecipe.range("size").max >= 300, "marks can be 300 big");
        AlcRecipe tb = AlcRecipe.parse("layer = stamps\nL1.shape = bar\nL1.colour = tint\nL1.tint = 100\n");
        tb = AlcRecipe.parse(tb.write());
        need("bar".equals(tb.layers[0].shape) && "tint".equals(tb.layers[0].colour) && tb.get("L1.tint") == 100,
                "bar, the tint rule and Tint survive write and read");
        need("square".equals(AlcRecipe.parse("layer = stamps\nL1.shape = square\n").layers[0].shape), "square is a stamp");
        java.util.List<java.awt.geom.GeneralPath> units = AlcStamps.labShapes();
        need(units.size() == AlcRecipe.STAMPS.length, "one built-in shape per stamp name");
        java.awt.geom.Rectangle2D bb = units.get(AlcRecipe.indexOf(AlcRecipe.STAMPS, "bar")).getBounds2D();
        need(Math.abs(bb.getWidth() - 1 / 3.0) < 1e-6 && Math.abs(bb.getHeight() - 1) < 1e-6
                && Math.abs(bb.getCenterX()) < 1e-6 && Math.abs(bb.getCenterY()) < 1e-6, "bar is 1/3 along by 1 across, centred: " + bb);
        bb = units.get(AlcRecipe.indexOf(AlcRecipe.STAMPS, "square")).getBounds2D();
        need(Math.abs(bb.getWidth() - 1) < 1e-6 && Math.abs(bb.getHeight() - 1) < 1e-6 && Math.abs(bb.getCenterX()) < 1e-6,
                "square is 1 by 1, centred");
        AlcRecipe sw = AlcRecipes.get("Swath");
        need(sw != null && AlcRecipes.isBuiltIn("Swath"), "Swath is a built-in");
        if (sw != null) {
            need(sw.layers.length == 1 && "stamps".equals(sw.layers[0].type) && "bar".equals(sw.layers[0].shape)
                    && "tint".equals(sw.layers[0].colour), "Swath: one layer of bars coloured by Tint");
            need(sw.get("L1.size") == 100 && sw.get("L1.tint") == 100, "Swath size 100, Tint 100");
            for (String k : new String[]{"L1.size", "L1.tint"}) {
                java.util.List<AlcRecipe.Wire> ws = sw.wiresFor(k);
                boolean ink = false, liv = false, level = ws.size() == 2;
                for (AlcRecipe.Wire ww : ws) {
                    ink |= !ww.live;
                    liv |= ww.live;
                    level &= "Level".equals(ww.source);
                }
                need(ink && liv && level, k + ": Level drawn in, and Level breathing");
            }
        }
        // the six built-ins from before read the same (only new Tint lines are added)
        String[] old = new String(Files.readAllBytes(new File("tools/tests/org/alchemy/core/recipe-builtins-v1.txt").toPath()),
                "ISO-8859-1").split("====\n");
        String[] six = {"Ribbon", "Neon Lines", "Dot Trail", "Confetti", "Ink Brush", "Garland"};
        for (int i = 0; i < six.length; i++) {
            String now = AlcRecipe.parse(old[i]).write().replaceAll("(?m)^L\\d\\.tint = 0\n", "");
            need(now.equals(old[i]), six[i] + " reads the same as before");
        }

        // Fill round: Gradient, random colours, Stretch, Rough, wide Scatter
        AlcRecipe f = AlcRecipe.parse("name = Fill\nlayer = stamps\nL1.shape = circle\nL1.colour = random\n"
                + "L1.gradient = Sunset\nL1.stretch = 2.5\nL1.rough = 40\nL1.scatter = 250\n");
        need("random".equals(f.layers[0].colour), "colour rule random");
        need("Sunset".equals(f.layers[0].gradient), "gradient names a palette");
        need(f.get("L1.stretch") == 2.5f && f.get("L1.rough") == 40 && f.get("L1.scatter") == 250, "stretch, rough, scatter 250");
        need(f.write().equals(AlcRecipe.parse(f.write()).write()) && f.write().contains("L1.gradient = Sunset"), "fill settings round-trip");
        f.set("L1.stretch", 99);
        f.set("L1.scatter", 999);
        need(f.get("L1.stretch") == 6 && f.get("L1.scatter") == 300, "stretch clamps to 6, scatter to 300");
        String plain = AlcRecipe.parse("name = Plain\nlayer = dots\n").write();
        need(!plain.contains("stretch") && !plain.contains("rough") && !plain.contains("gradient"), "defaults are not written");
        need(AlcRecipe.parse("name = Q\nlayer = ribbon\nL1.stretch = 3\n").write().indexOf("stretch") < 0, "a ribbon has no stretch");

        // the wide fill built-ins: listed, round-trip, still once drawn (no Live wires)
        for (String n : new String[]{"Straw", "Shoal", "Crepe", "Wet Ink", "Broad Fill"}) {
            AlcRecipe b = AlcRecipes.get(n);
            need(b != null && AlcRecipes.isBuiltIn(n) && AlcRecipes.names().contains(n), "built-in " + n);
            if (b == null) {
                continue;
            }
            need(b.write().equals(AlcRecipe.parse(b.write()).write()), n + " round-trips");
            boolean anyLive = false;
            for (AlcRecipe.Wire ww : b.wires) {
                anyLive |= ww.live;
            }
            need(!anyLive, n + " stays still once drawn (no Live wires)");
        }
        AlcRecipe straw = AlcRecipes.get("Straw"), shoal = AlcRecipes.get("Shoal");
        need(straw != null && "random".equals(straw.layers[0].colour) && straw.get("L1.stretch") != 1, "Straw: stretched marks in random colours");
        need(shoal != null && !shoal.wiresFor("L1.scatter").isEmpty() && "Along".equals(shoal.wiresFor("L1.scatter").get(0).source), "Shoal: scatter grows along the stroke");
        need(AlcRecipes.get("Wet Ink") != null && AlcRecipes.get("Wet Ink").get("L1.rough") > 0, "Wet Ink: rough edges");

        // review fixes: a '#' in a palette name survives saving; Wet Ink's strength follows pressure
        AlcRecipe hash = AlcRecipe.parse("name = H\nlayer = stamps\nL1.gradient = Greens #2\nL1.colour = palette:Blues #3\n");
        need("Greens #2".equals(hash.layers[0].gradient), "a gradient name with # survives: " + hash.layers[0].gradient);
        need("palette:Blues #3".equals(hash.layers[0].colour), "a palette colour rule with # survives: " + hash.layers[0].colour);
        need("Greens #2".equals(AlcRecipe.parse(hash.write()).layers[0].gradient), "and round-trips");
        AlcRecipe wet = AlcRecipes.get("Wet Ink");
        need(wet != null && !wet.wiresFor("L1.opacity").isEmpty() && "Pressure".equals(wet.wiresFor("L1.opacity").get(0).source), "Wet Ink: pressure sets its strength");

        // shape layers, grain, recipe fill
        AlcRecipe olden = AlcRecipe.parse("name = Old\nlayer = ribbon\nL1.width = 12\nlayer = stamps\nL2.size = 9\n");
        String oldText = olden.write();
        need(!oldText.contains("style") && !oldText.contains("texture") && !oldText.contains("grain")
                && !oldText.contains("strength") && !oldText.contains("fill ="), "an older recipe writes no new settings:\n" + oldText);
        AlcRecipe sh = AlcRecipe.parse("name = S\nlayer = shape\nL1.style = both\nL1.width = 4\n");
        need("shape".equals(sh.layers[0].type) && "both".equals(sh.layers[0].style), "shape layer with style both");
        AlcRecipe sh2 = AlcRecipe.parse(sh.write());
        need("shape".equals(sh2.layers[0].type) && "both".equals(sh2.layers[0].style) && sh2.get("L1.width") == 4, "shape layer round-trips");
        need("fill".equals(AlcRecipe.parse("layer = shape\nL1.style = wobbly\n").layers[0].style), "unknown style -> fill");
        need(java.util.Arrays.asList(AlcRecipe.keysFor("shape")).containsAll(java.util.Arrays.asList("width", "tint", "opacity")),
                "a shape layer has width, tint, opacity");
        for (String t : AlcRecipe.TYPES) {
            java.util.List<String> ks = java.util.Arrays.asList(AlcRecipe.keysFor(t));
            need(ks.contains("grain") && ks.contains("strength"), t + " has grain and strength");
        }
        AlcRecipe tx = AlcRecipe.parse("name = T\nlayer = dots\nL1.texture = fill/my #1.png\nL1.grain = 50\n");
        need("fill/my #1.png".equals(tx.layers[0].texture), "texture name with # kept: " + tx.layers[0].texture);
        String txt = tx.write();
        need(txt.contains("L1.texture = fill/my #1.png") && txt.contains("L1.grain = 50") && !txt.contains("strength"),
                "texture and a changed grain written, default strength left out:\n" + txt);
        need(AlcRecipe.parse(txt).get("L1.grain") == 50 && AlcRecipe.parse(txt).layers[0].texture.equals("fill/my #1.png"), "grain round-trips");
        need(AlcRecipe.range("grain").min == 10 && AlcRecipe.range("grain").max == 400 && AlcRecipe.range("grain").def == 100, "grain 10..400, 100");
        need(AlcRecipe.range("strength").min == 0 && AlcRecipe.range("strength").max == 100 && AlcRecipe.range("strength").def == 100, "strength 0..100, 100");
        for (String t : AlcRecipe.TYPES) {
            java.util.List<String> ks = java.util.Arrays.asList(AlcRecipe.keysFor(t));
            need(ks.contains("grainx") && ks.contains("grainy"), t + " has Grain X and Grain Y");
        }
        need(AlcRecipe.range("grainx").min == -400 && AlcRecipe.range("grainx").max == 400 && AlcRecipe.range("grainx").def == 0, "grainx -400..400, 0");
        need("Grain X".equals(AlcRecipe.range("grainx").label) && "Grain Y".equals(AlcRecipe.range("grainy").label), "Grain X / Grain Y labels");
        AlcRecipe gx = AlcRecipe.parse("name = G\nlayer = shape\nL1.texture = paper.png\nL1.grainx = 30\n");
        need(gx.get("L1.grainx") == 30 && gx.write().contains("L1.grainx = 30") && !gx.write().contains("grainy"), "grainx saved, grainy at 0 left out");
        AlcRecipe pc = AlcRecipe.parse("name = P\nlayer = ribbon\nlayer = dots\nL1.colour = primary\nL2.colour = Secondary\n");
        need("mine".equals(pc.layers[0].colour) && "second".equals(pc.layers[1].colour), "primary / secondary read as the two colours: "
                + pc.layers[0].colour + ", " + pc.layers[1].colour);
        AlcRecipe fl = AlcRecipe.parse("name = F\nfill = loop\nlayer = ribbon\n");
        need("loop".equals(fl.fill) && AlcRecipe.parse(fl.write()).fill.equals("loop"), "recipe fill round-trips");
        need("".equals(AlcRecipe.parse("fill = sideways\n").fill), "unknown fill -> none");
        need("".equals(fl.copy().fill) == false && "loop".equals(fl.copy().fill), "copy keeps fill");
        sh.layers[0].texture = "paper.png";
        sh.setType(0, "ribbon");
        need("both".equals(sh.layers[0].style) && "paper.png".equals(sh.layers[0].texture), "setType keeps style and texture");
        need(!sh.write().contains("style"), "style is written only for shape layers");
        need("paper.png".equals(sh.copy().layers[0].texture), "copy keeps texture");

        // layers: duplicate and move, settings and wires going with the layer
        AlcRecipe dm = AlcRecipe.parse("name = D\nlayer = ribbon\nlayer = dots\nL1.width = 9\nL2.colour = second\n"
                + "wire = L1.width <- Bass, straight, 1 .. 2, live\nwire = L2.tint <- Kick, straight, 0 .. 1, ink\n");
        AlcRecipe.Layer dup = dm.duplicateLayer(0);
        need(dup != null && dm.layers.length == 3 && "ribbon".equals(dm.layers[1].type) && dm.get("L2.width") == 9,
                "duplicate puts a copy just below: " + dm.write());
        need(dm.wiresFor("L1.width").size() == 1 && dm.wiresFor("L2.width").size() == 1 && dm.wiresFor("L3.tint").size() == 1,
                "the copy gets its own wires and the layer below shifts down");
        dm.wiresFor("L2.width").get(0).to = 5;
        need(dm.wiresFor("L1.width").get(0).to == 2, "the copy's wires are its own");
        dm.duplicateLayer(2);
        need(dm.layers.length == 4 && dm.duplicateLayer(0) == null && dm.layers.length == 4, "no duplicate past four layers");
        AlcRecipe mv = AlcRecipe.parse("name = M\nlayer = ribbon\nlayer = dots\nlayer = lines\nL1.width = 9\nL2.colour = second\n"
                + "wire = L1.width <- Bass, straight, 1 .. 2, live\nwire = L2.tint <- Kick, straight, 0 .. 1, ink\n");
        need(mv.moveLayer(0, 1) && "dots".equals(mv.layers[0].type) && "ribbon".equals(mv.layers[1].type)
                && "second".equals(mv.layers[0].colour) && mv.get("L2.width") == 9, "move down swaps with the layer below");
        need(mv.wiresFor("L2.width").size() == 1 && mv.wiresFor("L1.tint").size() == 1 && mv.wiresFor("L1.width").isEmpty(),
                "wires move with their layer");
        need(mv.moveLayer(2, -1) && "lines".equals(mv.layers[1].type) && "ribbon".equals(mv.layers[2].type)
                && mv.wiresFor("L3.width").size() == 1, "move up swaps with the layer above");
        need(!mv.moveLayer(0, -1) && !mv.moveLayer(2, 1) && !mv.moveLayer(5, 1), "no move past the ends");
        need(AlcRecipe.parse(mv.write()).wiresFor("L3.width").size() == 1, "moved layers save and load");

        // Gradient: Two colours of the brush's own
        String tg = AlcRecipe.twoGradient(new java.awt.Color(255, 136, 0), new java.awt.Color(32, 64, 255));
        need("two:#ff8800,#2040ff".equals(tg), "two colours are written as two:#rrggbb,#rrggbb: " + tg);
        java.awt.Color[] tc = AlcRecipe.twoColours(tg);
        need(tc != null && tc[0].getRGB() == new java.awt.Color(255, 136, 0).getRGB() && tc[1].getRGB() == new java.awt.Color(32, 64, 255).getRGB(),
                "two colours read back");
        need(AlcRecipe.twoColours("Sunset") == null && AlcRecipe.twoColours("two:#zz,#00") == null && AlcRecipe.twoColours("") == null,
                "a palette name or a broken value is not two colours");
        AlcRecipe tw = AlcRecipe.parse("name = T\nlayer = ribbon\nL1.colour = along\nL1.gradient = two:#ff8800,#2040ff\n");
        need(tg.equals(tw.layers[0].gradient) && AlcRecipe.parse(tw.write()).layers[0].gradient.equals(tg), "two colours save and load: "
                + tw.layers[0].gradient);
        java.util.List<java.awt.Color> st = AlcLab.stops(tg, java.awt.Color.BLACK, java.awt.Color.WHITE);
        need(st.size() == 2 && st.get(0).getRGB() == tc[0].getRGB() && st.get(1).getRGB() == tc[1].getRGB(),
                "the brush draws through its own two colours, not yours");
        java.util.List<java.awt.Color> bad = AlcLab.stops("two:#nothex,#000000", java.awt.Color.BLACK, java.awt.Color.WHITE);
        need(bad.get(0).equals(java.awt.Color.BLACK) && bad.get(1).equals(java.awt.Color.WHITE), "a broken two-colour value uses your two colours");

        // Colour alternate 1 and 2, and Gradient start
        need(java.util.Arrays.asList(AlcRecipe.COLOURS).indexOf("alt1") == 2 && java.util.Arrays.asList(AlcRecipe.COLOURS).indexOf("alt2") == 3,
                "alt1 and alt2 come after mine and second");
        AlcRecipe fs = AlcRecipe.parse("name = F\nlayer = shape\nL1.colour = inward\nL1.gradstart = 25\n");
        need("inward".equals(fs.layers[0].colour) && fs.get("L1.gradstart") == 25 && AlcRecipe.parse(fs.write()).layers[0].colour.equals("inward"),
                "Follow shape (inward) reads, keeps Gradient start, and saves");
        AlcRecipe al = AlcRecipe.parse("name = A\nlayer = ribbon\nL1.colour = alt2\nL1.alts = #FF0000, #00ff00\nL1.gradstart = 40\n");
        need("alt2".equals(al.layers[0].colour) && "#ff0000,#00ff00".equals(al.layers[0].alts), "alternates read (case and spaces tidied): " + al.layers[0].alts);
        need(al.layers[0].alt(0, java.awt.Color.BLACK).getRGB() == 0xffff0000 && al.layers[0].alt(1, java.awt.Color.BLACK).getRGB() == 0xff00ff00,
                "alt(0) and alt(1) are the two colours");
        need(al.get("L1.gradstart") == 40, "gradstart reads: " + al.get("L1.gradstart"));
        AlcRecipe al2 = AlcRecipe.parse(al.write());
        need(al2.write().equals(al.write()) && "#ff0000,#00ff00".equals(al2.layers[0].alts) && al2.get("L1.gradstart") == 40,
                "alternates and gradstart save and load");
        AlcRecipe none = AlcRecipe.parse("name = N\nlayer = ribbon\n");
        need(none.layers[0].alt(0, java.awt.Color.BLUE).equals(java.awt.Color.BLUE) && !none.write().contains("alts") && !none.write().contains("gradstart"),
                "no alternates: the fallback colour, and nothing new written (older brushes read the same)");
        need(AlcRecipe.parse("name = B\nlayer = ribbon\nL1.alts = #12345\n").layers[0].alts.length() == 0, "a broken alternates value is dropped");
        AlcRecipe old2 = AlcRecipe.parse("name = O\nlayer = ribbon\nL1.colour = along\nL1.gradient = two:#ff8800,#2040ff\n");
        need("#ff8800,#2040ff".equals(old2.layers[0].alts), "an older Two colours brush: its squares are the alternates: " + old2.layers[0].alts);
        need(AlcRecipe.range("L1.gradstart") != null && AlcRecipe.range("L1.gradstart").def == 0, "Gradient start has a range, default 0");
        AlcRecipe wg = AlcRecipe.parse("name = W\nlayer = ribbon\nL1.colour = along\nwire = L1.gradstart <- Bass, straight, 0 .. 1, live\n");
        need(wg.wires.size() == 1, "Gradient start takes wires");
        AlcRecipe dupA = AlcRecipe.parse(al.write());
        dupA.duplicateLayer(0);
        need("#ff0000,#00ff00".equals(dupA.layers[1].alts), "a duplicated layer keeps its alternates");
        dupA.setType(0, "dots");
        need("#ff0000,#00ff00".equals(dupA.layers[0].alts), "changing the marks keeps the alternates");

        // ---- pins, toolbar values and variations
        AlcRecipe pv = AlcRecipe.parse("name = PV\nlayer = ribbon\nL1.width = 30\npins = L1.width, path.jitter, L9.size, L1.width, L1.size\n"
                + "toolbar.steps = 20\nvariation = Thin\n[Thin] L1.width = 4\n[Thin] toolbar.steps = 32\n[Thin] L1.colour = alt1\n"
                + "[Thin] wires L1.width = L1.width <- Bass, straight, 1 .. 2, live\nvariation = Bad[name\n[Ghost] L1.width = 9\n");
        need(pv.pins.equals(java.util.Arrays.asList("L1.width", "path.jitter")), "pins read; unknown, repeated and other-type keys dropped: " + pv.pins);
        need(pv.toolbar.get("steps") == 20f && pv.variations.size() == 1 && "Thin".equals(pv.variations.get(0).name), "toolbar value and one good variation");
        AlcRecipe thin = pv.resolve("Thin");
        need(thin.get("L1.width") == 4 && thin.toolbar.get("steps") == 32f && "alt1".equals(thin.layers[0].colour) && thin.wiresFor("L1.width").size() == 1
                && thin.variations.isEmpty(), "resolve applies the overrides");
        need(pv.get("L1.width") == 30 && pv.resolve("Base").get("L1.width") == 30 && pv.resolve("Nope").get("L1.width") == 30 && pv.resolve(null).get("L1.width") == 30,
                "base untouched; Base, unknown and null give the base");
        need(AlcRecipe.parse(pv.write()).write().equals(pv.write()), "pins, toolbar and variations round-trip");
        boolean leak = false;
        for (String line : pv.write().split("\n")) {
            if (line.startsWith("[") || line.startsWith("variation") || line.startsWith("toolbar.") || line.startsWith("pins")) {
                String k = line.substring(0, line.indexOf('=')).trim();
                leak |= pv.has(k) || "wire".equals(k) || "layer".equals(k) || "name".equals(k) || "fill".equals(k);
            }
        }
        need(!leak, "old reader sees the base: no added line has a key it knows");
        AlcRecipe ed = pv.resolve("Thin");
        ed.set("path.jitter", 5);
        java.util.Map<String, String> d = AlcRecipe.diff(pv, ed);
        need(d.keySet().equals(new java.util.HashSet<String>(java.util.Arrays.asList("L1.width", "toolbar.steps", "L1.colour", "wires L1.width", "path.jitter"))),
                "diff lists only what differs: " + d.keySet());
        need(pv.putVariation("Thin", d) && pv.resolve("Thin").get("path.jitter") == 5 && pv.resolve("Thin").get("L1.width") == 4, "a diff saved as the variation");
        need(!pv.putVariation("base", d) && !pv.putVariation("a=b", d) && !pv.putVariation("", d) && "Up tempo".equals(AlcRecipe.cleanVariationName("  Up tempo ")),
                "names checked");
        need(pv.renameVariation("Thin", "Hair") && pv.variation("Hair") != null && pv.variation("Thin") == null && pv.deleteVariation("Hair") && pv.variations.isEmpty(),
                "rename and delete");
        AlcRecipe twoL = AlcRecipe.parse("name = T\nlayer = ribbon\nlayer = dots\n");
        boolean threw = false;
        try {
            AlcRecipe.diff(pv, twoL);
        } catch (IllegalArgumentException ex) {
            threw = true;
        }
        need(threw && !AlcRecipe.sameLayers(pv, twoL), "diff refuses different layers");
        AlcRecipe nine = AlcRecipe.parse("name = N\nlayer = ribbon\npins = L1.width, L1.width, path.jitter, path.wave, path.smooth, path.taper, L1.opacity, path.wavelength, L1.movex, L1.movey\n");
        need(nine.pins.size() == AlcRecipe.MAX_PINS, "at most 8 pins: " + nine.pins.size());
        AlcRecipe cp = AlcRecipe.parse(pv.write());
        cp.putVariation("V", java.util.Collections.singletonMap("L1.width", "7"));
        need(cp.copy().write().equals(cp.write()) && cp.copy().variation("V") != cp.variation("V"), "copy keeps pins, toolbar and variations (its own)");
        AlcRecipe rl = AlcRecipe.parse("name = R\nlayer = ribbon\nlayer = dots\npins = L1.width, L2.size, path.wave\n");
        rl.removeLayer(0);
        need(rl.pins.equals(java.util.Arrays.asList("L1.size", "path.wave")), "removing a layer drops its pins and renumbers: " + rl.pins);
        rl.addLayer("ribbon");
        rl.moveLayer(0, 1);
        need(rl.pins.contains("L2.size"), "moving a layer moves its pins: " + rl.pins);
        rl.duplicateLayer(1);
        need(rl.pins.contains("L2.size") && !rl.pins.contains("L3.size"), "a duplicate layer does not copy pins: " + rl.pins);
        AlcRecipe tbv = AlcRecipe.parse("name = TB\nlayer = ribbon\ntoolbar.size = 999\ntoolbar.bogus = 3\n");
        need(tbv.toolbar.get("size") == 300f && !tbv.toolbar.containsKey("bogus"), "toolbar values clamped, unknown ignored");
        // layers switched off (the Lab's light bulb)
        AlcRecipe lo = AlcRecipe.parse("name = LO\nlayer = ribbon\nlayer = dots\nL2.on = off\n");
        need(lo.layers[0].on && !lo.layers[1].on, "a layer reads on unless it says L2.on = off");
        need(lo.write().contains("L2.on = off") && !lo.write().contains("L1.on"), "an off layer is written, an on one is left out: " + lo.write());
        need(!AlcRecipe.parse(lo.write()).layers[1].on && !lo.copy().layers[1].on, "it reads back and copies");
        lo.setType(1, "stamps");
        need(!lo.layers[1].on, "changing the layer's marks keeps it off");
        lo.moveLayer(1, -1);
        need(!lo.layers[0].on && lo.layers[1].on, "moving a layer takes its switch with it");
        AlcRecipe lv = AlcRecipe.parse("name = LV\nlayer = ribbon\nlayer = dots\nL2.on = off\nvariation = Up\n[Up] L2.on = on\n");
        need(!lv.layers[1].on && lv.resolve("Up").layers[1].on, "a variation can switch a layer on (or off)");
        AlcRecipe both = AlcRecipe.parse(lv.write());
        need("on".equals(both.variation("Up").over.get("L2.on")), "the variation keeps it: " + both.variation("Up").over);
        System.out.println(fails == 0 ? "RecipeCheck OK" : "RecipeCheck FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
