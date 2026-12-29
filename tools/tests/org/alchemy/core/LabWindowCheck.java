package org.alchemy.core;

import java.io.File;
import java.nio.file.Files;
import javax.swing.SwingUtilities;

/** The Brush Lab window (runs on a display, e.g. Xvfb): edits reach the brush, wires cap, save. */
public class LabWindowCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    public static void main(String[] args) throws Exception {
        final File dir = Files.createTempDirectory("brushes").toFile();
        System.setProperty("kinseam.brushesDir", dir.getPath());
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                try {
                    test(dir);
                } catch (Exception ex) {
                    ex.printStackTrace();
                    fails++;
                }
            }
        });
        System.out.println(fails == 0 ? "LabWindowCheck OK" : "LabWindowCheck FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }

    static void test(File dir) throws Exception {
        pinsAndVariations();
        // review #2: a window opened on a built-in brush has no recipe yet; the recipe view loads one first
        AlcBrushLabWindow fresh = AlcBrushLabWindow.forTest();
        need(fresh.working() == null, "a window opened on a brush has no recipe loaded");
        fresh.title();
        need(!fresh.canConvert(), "and it opens without one: there is nothing to convert");
        fresh.showRecipeView();
        need(fresh.working() != null && fresh.working().name.equals(AlcRecipes.current()),
                "switching to the recipe view loads the brush's recipe: " + (fresh.working() == null ? null : fresh.working().name));
        fresh.dispose();
        AlcBrushLabWindow w = AlcBrushLabWindow.forTest();
        w.setMore(true);   // these checks are about which options a layer has: show them all (LabMoreCheck covers More)
        w.load("Ribbon");
        need("Ribbon".equals(AlcRecipes.current()), "loading a recipe makes it the brush's recipe");
        w.selectItem("Layer 1");
        need(w.hasSlider("L1.width") && !w.hasSlider("L1.count"), "a ribbon layer shows Width, not Lines");
        w.setValue("L1.width", 33);
        need(w.working().get("L1.width") == 33, "the slider sets the working recipe: " + w.working().get("L1.width"));
        need(AlcRecipes.forDrawing().get("L1.width") == 33, "the next stroke draws with the change before saving");
        need(w.getTitle().endsWith("*"), "unsaved changes show a star: " + w.getTitle());
        // type a number beside any slider; right-click the slider for its default
        w.typeValue("L1.width", "37");
        need(w.working().get("L1.width") == 37 && w.sliderValueText("L1.width").equals("37"), "typing 37 sets Width to 37: "
                + w.working().get("L1.width"));
        w.typeValue("L1.width", "99999");
        need(w.working().get("L1.width") == AlcRecipe.range("width").max, "a number past the top stops at the top: " + w.working().get("L1.width"));
        w.typeValue("L1.width", "abc");
        need(w.working().get("L1.width") == AlcRecipe.range("width").max && w.sliderValueText("L1.width").equals(AlcRecipe.num(AlcRecipe.range("width").max)),
                "nonsense is ignored and the box shows the value again");
        w.rightClickSlider("L1.width");
        need(w.working().get("L1.width") == AlcRecipe.range("width").def, "right-click puts Width back to its default: " + w.working().get("L1.width"));
        w.setValue("L1.width", 33);
        int before = w.working().wiresFor("L1.width").size();
        for (int k = 0; k < 4; k++) {
            w.addWire("L1.width");
        }
        need(before == 2 && w.working().wiresFor("L1.width").size() == 4, "four wires at most per setting: "
                + w.working().wiresFor("L1.width").size());
        w.setType(0, "lines");
        need(w.hasSlider("L1.count"), "changing the type to Lines shows Lines");
        w.addLayer();
        need(w.working().layers.length == 2 && w.hasItem("Layer 2"), "add a layer");
        // Gradient: Primary + Secondary, palettes, or Two colours of the brush's own
        w.selectItem("Layer 1");
        need(w.comboItems("Gradient").contains("Primary + Secondary") && w.comboItems("Gradient").contains("Two colours")
                && !w.comboItems("Gradient").contains("(your two colours)"), "Gradient offers Primary + Secondary and Two colours: "
                + w.comboItems("Gradient"));
        need(!w.hasSwatches(), "no colour squares until Two colours is chosen");
        w.choose("Gradient", "Two colours");
        need(w.working().layers[0].gradient.startsWith("two:") && w.hasSwatches(), "Two colours shows two colour squares: "
                + w.working().layers[0].gradient);
        w.setSwatch(1, new java.awt.Color(0x12, 0x34, 0x56));
        need(w.working().layers[0].gradient.endsWith(",#123456") && w.hasSwatches(), "picking the second square's colour: "
                + w.working().layers[0].gradient);
        w.setSwatch(0, new java.awt.Color(0xff, 0x00, 0x80));
        need("two:#ff0080,#123456".equals(w.working().layers[0].gradient), "picking the first: " + w.working().layers[0].gradient);
        w.choose("Gradient", "Primary + Secondary");
        need("".equals(w.working().layers[0].gradient) && !w.hasSwatches(), "Primary + Secondary goes back to your colours");
        // Colour alternate 1 and 2: the layer's own two colours (the same squares as Two colours)
        need(w.comboItems("Colour").contains("alt1") && w.comboItems("Colour").contains("alt2"), "Colour offers the alternates");
        need("Colour alternate 1".equals(AlcBrushLabWindow.colourLabel("alt1")) && "Colour alternate 2".equals(AlcBrushLabWindow.colourLabel("alt2")),
                "shown as Colour alternate 1 and 2");
        need(w.working().layers[0].alts.equals("#ff0080,#123456"), "the squares picked for Two colours are the alternates: " + w.working().layers[0].alts);
        w.choose("Colour", "alt2");
        need("alt2".equals(w.working().layers[0].colour) && w.hasSwatches(), "choosing Colour alternate 2 shows the two squares");
        need(w.selectedItem().endsWith("Colour alternate 2"), "the layer's row says so: " + w.selectedItem());
        w.setSwatch(1, new java.awt.Color(0x00, 0xaa, 0x00));
        need("#ff0080,#00aa00".equals(w.working().layers[0].alts) && "".equals(w.working().layers[0].gradient),
                "picking a square sets the alternate (the gradient stays your two): " + w.working().layers[0].alts);
        need(w.sliderValueText("L1.gradstart") == null, "no Gradient start for a single colour");
        // Gradient start: shown for along / across, takes a typed number
        w.choose("Colour", "along");
        need(!w.hasSwatches() && "0".equals(w.sliderValueText("L1.gradstart")), "along shows Gradient start at 0: " + w.sliderValueText("L1.gradstart"));
        w.typeValue("L1.gradstart", "40");
        need(w.working().get("L1.gradstart") == 40, "typing 40 sets it: " + w.working().get("L1.gradstart"));
        w.choose("Gradient", "Two colours");
        need("two:#ff0080,#00aa00".equals(w.working().layers[0].gradient), "Two colours starts from the alternates: " + w.working().layers[0].gradient);
        w.choose("Gradient", "Primary + Secondary");
        w.choose("Colour", "inward");
        need("40".equals(w.sliderValueText("L1.gradstart")) && "Follow shape".equals(AlcBrushLabWindow.colourLabel("inward")),
                "Follow shape keeps Gradient start: " + w.sliderValueText("L1.gradstart"));
        need(w.selectedItem().endsWith("Follow shape"), "and its row says Follow shape: " + w.selectedItem());
        w.choose("Gradient", "Primary + Secondary");
        w.choose("Colour", "mine");
        need(w.sliderValueText("L1.gradstart") == null && !w.hasSwatches(), "Primary: no squares, no Gradient start");
        // duplicate and move layers (the buttons under the list)
        w.selectItem("Path");
        need(!w.layerButtonEnabled("Duplicate layer") && !w.layerButtonEnabled("Move up") && !w.layerButtonEnabled("Move down"),
                "Duplicate layer and Move are off on the Path");
        // like a layers panel: the top row is drawn last, over the others; Layer 1 is the bottom row
        need(w.rows().get(1).startsWith("Flow: ") && w.rows().get(2).equals("Life: Off"), "Flow and Life have their own rows, under Path: " + w.rows());
        need(w.rows().get(3).startsWith("Layer 2: ") && w.rows().get(4).startsWith("Layer 1: lines, "),
                "the top row is the layer drawn on top, rows say marks and colour: " + w.rows());
        w.selectItem("Layer 1");
        need(w.layerButtonEnabled("Duplicate layer") && w.layerButtonEnabled("Move up") && !w.layerButtonEnabled("Move down"),
                "on the bottom layer: Duplicate and Move up, not Move down");
        w.clickLayerButton("Duplicate layer");
        need(w.working().layers.length == 3 && w.hasItem("Layer 2: lines") && w.selectedItem().startsWith("Layer 2"),
                "Duplicate copies the layer just above and selects the copy: " + w.selectedItem());
        w.clickLayerButton("Move up");
        need(w.hasItem("Layer 3: lines") && w.hasItem("Layer 2: dots") && w.selectedItem().startsWith("Layer 3")
                && w.rows().get(3).startsWith("Layer 3: lines"),
                "Move up brings it to the top (drawn last) and keeps it selected: " + w.rows());
        need(w.working().layers[2].type.equals("lines"), "the layer really moved in the stack");
        need(!w.layerButtonEnabled("Move up") && w.layerButtonEnabled("Move down"), "on the top layer: Move down, not Move up");
        w.clickLayerButton("Move down");
        need(w.selectedItem().startsWith("Layer 2: lines"), "Move down sends it back: " + w.selectedItem());
        w.addLayer();
        need(w.working().layers.length == 4 && !w.layerButtonEnabled("Duplicate layer"), "no Duplicate with four layers");
        w.clickLayerButton("Remove layer");
        w.selectItem("Layer 2");
        w.clickLayerButton("Remove layer");
        need(w.working().layers.length == 2 && w.hasItem("Layer 2: dots"), "back to two layers");
        // the light bulb: a layer off draws nothing, is saved, and its row says so
        need(w.layerOn(1), "layers start on");
        w.clickBulb(1);
        need(!w.working().layers[1].on && w.getTitle().endsWith("*"), "clicking the bulb switches the layer off (unsaved)");
        need(w.rows().get(3).contains("(off)"), "its row says it is off: " + w.rows());
        w.clickBulb(1);
        need(w.working().layers[1].on && !w.rows().get(1).contains("(off)"), "clicking again switches it back on");
        w.clickBulb(1);
        w.working().name = "Test Lab";
        w.save();
        need(!AlcRecipes.get("Test Lab").layers[1].on, "an off layer saves with the brush");
        File f = new File(dir, "Test Lab.brush");
        need(f.isFile(), "saved to the Brushes folder");
        AlcRecipe back = AlcRecipes.get("Test Lab");
        need(back != null && back.write().equals(w.working().write()), "the file reads back the same");
        need(!w.getTitle().endsWith("*"), "the star goes after saving");
        need(AlcRecipes.names().contains("Test Lab") && "Test Lab".equals(AlcRecipes.current()), "listed and in use");
        AlcRecipes.setCurrent("Dot Trail");
        need("Dot Trail".equals(w.working().name), "the window follows the brush's Recipe list when nothing is unsaved");
        // every top button is reachable in a narrow window (Update picture was cut off past the right edge)
        w.setSize(900, 640);
        w.validate();
        need(w.topButtonFits("More") && w.topButtonFits("Save") && w.topButtonFits("New..."), "the top buttons all fit a 900 px window");
        need(w.moreHas("Duplicate...") && w.moreHas("Rename...") && w.moreHas("Delete") && w.moreHas("Update picture"), "More has the rest");
        // dot nibs: the nib editor on a Dots layer
        w.load("Dot Trail");
        w.selectItem("Layer 1");
        need(w.hasButton("Draw nib..."), "a Dots layer has Draw nib...");
        need(!w.hasCombo("Pick"), "no Pick for round dots");
        AlcNibEditor ne = w.openNib(0);
        need(ne != null && ne.isShowing() && ne.slots() == 1, "Draw nib opens the editor with one shape");
        ne.makePolygon(5, 0.5f);
        String nib = w.working().layers[0].nib;
        need(AlcNib.parse(nib).size() == 1 && AlcNib.parse(nib).get(0).pts.size() == 10 && w.getTitle().endsWith("*"),
                "Polygon puts a star in the layer at once (unsaved): " + nib);
        int pts = ne.points();
        ne.click(0.42f, 0.42f, 1);
        need(ne.points() == pts + 1 && ne.selected() >= 0, "clicking empty space adds a point (" + ne.points() + ")");
        int sel = ne.selected();
        ne.click(ne.shape().pts.get(sel).x, ne.shape().pts.get(sel).y, 2);
        need(ne.points() == pts + 1 && ne.shape().pts.get(sel).smooth(), "double-clicking a point makes it smooth");
        float x0 = ne.shape().pts.get(sel).x;
        ne.drag(x0, ne.shape().pts.get(sel).y, x0 - 0.1f, ne.shape().pts.get(sel).y);
        need(Math.abs(ne.shape().pts.get(sel).x - (x0 - 0.1f)) < 0.02f, "dragging a point moves it");
        ne.deleteSelected();
        need(ne.points() == pts, "Delete takes the point away");
        ne.randomize(0.5f);
        need(ne.slots() == 2 && AlcNib.parse(w.working().layers[0].nib).size() == 2, "Randomize adds a varied copy as shape 2");
        need(w.hasCombo("Pick"), "with two shapes the layer shows Pick");
        w.choose("Pick", "random");
        need("random".equals(w.working().layers[0].pick), "Pick sets the layer's pick");
        for (int i = 0; i < 6; i++) {
            ne.addSlot();
        }
        need(ne.slots() == AlcNib.MAX_SLOTS, "five shapes at most (" + ne.slots() + ")");
        ne.removeSlot();
        need(ne.slots() == 4, "Remove takes the shape shown away");
        ne.roundDots();
        need(w.working().layers[0].nib.isEmpty() && !ne.isShowing() && !w.hasCombo("Pick"), "Round dots goes back to round and closes");
        w.load("Confetti");
        w.selectItem("Path");
        need(w.hasSlider("path.wave"), "the Path item shows the path settings");
        w.load("Swath");
        w.selectItem("Layer 1");
        need(w.hasSlider("L1.tint") && w.hasSlider("L1.size"), "Swath's layer shows Tint and Size");
        // shape layers, grain and the recipe's own Fill
        w.load("Ribbon");
        w.selectItem("Layer 1");
        need(w.hasCombo("Texture"), "every layer shows Texture");
        need(!w.hasSlider("L1.grain") && !w.hasSlider("L1.strength") && !w.hasSlider("L1.grainx") && !w.hasSlider("L1.grainy"), "no Grain size, Strength or Grain X/Y without a texture");
        need(w.comboItems("Marks").contains("shape"), "the Marks list offers shape");
        need(!w.hasCombo("Style"), "a ribbon layer has no Style");
        // shading: Flat has no Depth, Metal and Glass do, Travel is always there
        need(w.hasCombo("Shading") && "flat".equals(w.comboValue("Shading")), "every layer shows Shading, Flat to start");
        need(!w.hasSlider("L1.depth") && w.hasSlider("L1.travel"), "Flat: no Depth, but Travel");
        need(w.hasSlider("L1.pulse") && w.hasSlider("L1.reach"), "every layer shows Pulse and Reach");
        w.choose("Shading", "metal");
        need("metal".equals(w.working().layers[0].shading) && w.hasSlider("L1.depth") && w.hasSlider("L1.travel"),
                "Metal shows Depth and Travel");
        need(w.working().write().contains("L1.shading = metal"), "and is saved");
        w.choose("Shading", "glass");
        need("glass".equals(w.working().layers[0].shading) && w.hasSlider("L1.depth"), "Glass shows Depth");
        need(w.comboItems("Shading").contains("oil"), "the Shading box offers Oil slick");
        w.choose("Shading", "oil");
        need("oil".equals(w.working().layers[0].shading) && w.hasSlider("L1.depth") && w.working().write().contains("L1.shading = oil"),
                "Oil slick shows Depth and is saved");
        w.choose("Shading", "flat");
        need(!w.hasSlider("L1.depth") && !w.working().write().contains("shading"), "back to Flat: no Depth, nothing saved");
        need("Primary".equals(AlcBrushLabWindow.colourLabel("mine")) && "Secondary".equals(AlcBrushLabWindow.colourLabel("second"))
                && "along".equals(AlcBrushLabWindow.colourLabel("along")), "the colour rules read Primary and Secondary");
        need(w.hasSlider("L1.movex") && w.hasSlider("L1.movey"), "every layer shows Move X and Move Y");
        w.setValue("L1.movex", -120);
        need(w.working().get("L1.movex") == -120 && w.working().write().contains("L1.movex = -120"), "Move X goes left and is saved");
        w.setType(0, "shape");
        need(w.hasCombo("Style") && w.hasSlider("L1.width"), "a shape layer shows Style and Width");
        w.choose("Style", "outline");
        need("outline".equals(w.working().layers[0].style), "Style sets the layer's style: " + w.working().layers[0].style);
        need(w.comboItems("Texture").contains("charcoal.png"), "the starter grains are offered: " + w.comboItems("Texture"));
        w.choose("Texture", "charcoal.png");
        need("charcoal.png".equals(w.working().layers[0].texture), "Texture sets the layer's texture");
        need(w.hasSlider("L1.grain") && w.hasSlider("L1.strength"), "Grain size and Strength appear with a texture");
        need(w.hasSlider("L1.grainx") && w.hasSlider("L1.grainy"), "Grain X and Grain Y appear with a texture");
        w.choose("Texture", "(none)");
        need("".equals(w.working().layers[0].texture) && !w.hasSlider("L1.grain"), "(none) takes the texture away");
        w.selectItem("Path");
        need(w.hasCombo("Fill"), "the Path page shows Fill");
        w.choose("Fill", "loop");
        need("loop".equals(w.working().fill), "choosing Fill Loop sets the recipe's fill: " + w.working().fill);
        need(w.working().write().contains("fill = loop"), "and it is saved with the recipe");
        w.choose("Fill", "(toolbar)");
        need("".equals(w.working().fill), "(toolbar) leaves Fill to the toolbar");
        // Flow: its own row; Off shows just the Source; picking one shows its settings and names the row
        w.selectItem("Flow");
        need(w.hasCombo("Source") && !w.hasSlider("flow.strength"), "Flow Off shows the Source and no sliders");
        w.choose("Source", "Turbulence");
        need("turbulence".equals(w.working().flowSource), "choosing Turbulence sets the brush's flow: " + w.working().flowSource);
        need(w.hasCombo("Walls") && w.hasSlider("flow.strength") && w.hasSlider("flow.detail") && w.hasSlider("flow.time")
                && w.hasSlider("flow.easeout") && w.hasSlider("flow.bounce"), "and shows Walls, Strength, Detail, Flow time, Ease out, Bounce");
        need(w.rows().contains("Flow: Turbulence"), "the row says Flow: Turbulence: " + w.rows());
        w.choose("Source", "Whirlpool");
        need(!w.hasSlider("flow.detail") && w.hasSlider("flow.size"), "Whirlpool has no Detail, keeps Swirl size");
        w.choose("Walls", "Off");
        need("off".equals(w.working().walls) && !w.hasSlider("flow.bounce") && !w.hasSlider("flow.gap") && !w.hasSlider("flow.push"),
                "Walls Off: no Bounce, Gap or Push");
        w.choose("Walls", "Canvas edge");
        need(w.hasSlider("flow.gap") && !w.hasSlider("flow.push"), "Walls: Canvas edge has Gap but no Push (the edge doesn't move)");
        w.choose("Walls", "Shapes");
        need("shapes".equals(w.working().walls) && w.hasSlider("flow.bounce") && w.working().write().contains("flow.walls = shapes"),
                "Walls: Shapes is saved with the brush and has Bounce");
        need(w.hasSlider("flow.push") && w.hasSlider("flow.gap"), "and Push and Gap");
        w.choose("Walls", "Edge and shapes");
        need("both".equals(w.working().walls), "Walls: Edge and shapes is both: " + w.working().walls);
        w.choose("Walls", "Off");
        w.setValue("flow.strength", 120);
        need(w.working().write().contains("flow.strength = 120") && w.working().write().contains("flow.source = whirlpool"),
                "flow settings are saved with the brush");
        need(!w.hasSlider("flow.curl"), "Curl, Thickness and Stir only show for Canvas fluid");
        w.choose("Source", "Canvas fluid");
        need("fluid".equals(w.working().flowSource) && w.hasSlider("flow.curl") && w.hasSlider("flow.thickness") && w.hasSlider("flow.stir")
                && w.hasSlider("flow.strength") && !w.hasSlider("flow.detail"), "Canvas fluid shows Curl, Thickness, Stir (and no Detail)");
        need(w.rows().contains("Flow: Canvas fluid"), "its row says Flow: Canvas fluid");
        need(!w.hasSlider("flow.weight") && !w.hasSlider("flow.spin"), "Weight and Spin only show for Driftwood");
        w.choose("Source", "Driftwood");
        need("driftwood".equals(w.working().flowSource) && w.hasSlider("flow.weight") && w.hasSlider("flow.spin") && w.hasSlider("flow.stir")
                && w.hasSlider("flow.curl") && !w.hasSlider("flow.size") && !w.hasSlider("flow.detail"),
                "Driftwood shows Weight, Spin and the fluid's settings (no Swirl size, no Detail)");
        need(w.rows().contains("Flow: Driftwood"), "its row says Flow: Driftwood");
        need(!w.hasSlider("flow.wind"), "Wind only shows for Flag");
        w.choose("Source", "Flag");
        need("flag".equals(w.working().flowSource) && w.hasSlider("flow.wind") && w.hasSlider("flow.angle") && w.hasSlider("flow.flutter")
                && w.hasSlider("flow.stiffness") && w.hasSlider("flow.droop") && w.hasSlider("flow.weight") && w.hasSlider("flow.stir")
                && w.hasSlider("flow.time") && !w.hasSlider("flow.strength") && !w.hasSlider("flow.spin") && !w.hasSlider("flow.gap"),
                "Flag shows Wind, Wind angle, Flutter, Stiffness, Droop, Weight and the fluid's settings (no Strength, Spin, Gap)");
        w.choose("Pinned at", "Both ends");
        need("both".equals(w.working().pin), "Pinned at: Both ends sets the pin");
        need(w.rows().contains("Flow: Flag"), "its row says Flow: Flag");
        w.choose("Source", "Canvas fluid");
        w.selectItem("Layer 1");
        need(w.hasSlider("L1.follow"), "each layer has Follow");
        w.dispose();
    }

    /** pins row, Variation drop-down, gold dots, layer lock */
    static void pinsAndVariations() throws Exception {
        AlcRecipe b = AlcRecipe.parse("name = PV Lab\nlayer = ribbon\nL1.width = 30\n");
        AlcRecipes.save(b);
        AlcBrushLabWindow w = AlcBrushLabWindow.forTest();
        w.setMore(true);   // these checks are about which options a layer has: show them all (LabMoreCheck covers More)
        w.load("PV Lab");
        w.pin("L1.width");
        w.pin("path.jitter");
        w.movePin("path.jitter", -1);
        need(w.pinRow().equals(java.util.Arrays.asList("path.jitter", "L1.width")), "pins in order, moved: " + w.pinRow());
        w.unpin("path.jitter");
        need(w.pinRow().equals(java.util.Arrays.asList("L1.width")), "unpin: " + w.pinRow());
        w.save();
        need(AlcRecipes.get("PV Lab").pins.equals(java.util.Arrays.asList("L1.width")), "pins saved with the brush");
        need(w.variationItems().get(0).equals("Base") && w.variationItems().contains("New variation..."), "Variation list: " + w.variationItems());
        w.newVariation("Thin");
        need(w.variationItems().contains("Thin") && "Thin".equals(w.variation()) && "Thin".equals(AlcRecipes.variation()), "a new variation is chosen: " + w.variationItems());
        w.selectItem("Layer 1");
        w.setValue("L1.width", 6);
        need(w.hasDot("L1.width") && !w.hasDot("path.jitter"), "a changed setting has a gold dot");
        need(!w.layerButtonsEnabled(), "layers are locked in a variation");
        need(AlcRecipes.forDrawing().get("L1.width") == 6, "the variation's unsaved change draws");
        w.save();
        AlcRecipe saved = AlcRecipes.get("PV Lab");
        need(saved.get("L1.width") == 30 && saved.variation("Thin") != null && "6".equals(saved.variation("Thin").over.get("L1.width"))
                && saved.variation("Thin").over.size() == 1, "saving keeps the base and stores only the change: " + (saved.variation("Thin") == null ? null : saved.variation("Thin").over));
        w.useBase("L1.width");
        need(!w.hasDot("L1.width") && w.working().get("L1.width") == 30, "Use the base value");
        w.chooseVariation("Base");
        need(w.layerButtonsEnabled() && w.working().get("L1.width") == 30 && "".equals(AlcRecipes.variation()), "Base unlocks layers and shows the base");
        w.chooseVariation("Thin");
        need(w.working().get("L1.width") == 6, "back on Thin (the unsaved Use the base value was dropped)");
        w.renameVariation("Hair");
        need(AlcRecipes.get("PV Lab").variation("Hair") != null && "Hair".equals(w.variation()), "rename");
        w.deleteVariation();
        need(AlcRecipes.get("PV Lab").variations.isEmpty() && "".equals(w.variation()), "delete goes back to Base");
        // removing a layer in Base, then saving: the variations follow the layers (final review #1)
        AlcRecipe two = AlcRecipe.parse("name = PV Lab\nlayer = ribbon\nL1.width = 30\nlayer = dots\nL2.size = 5\n"
                + "variation = Big\n[Big] L2.size = 20\n[Big] L1.width = 4\n");
        AlcRecipes.save(two);
        w.load("PV Lab");
        w.working().removeLayer(0);
        w.save();
        AlcRecipe.Variation big = AlcRecipes.get("PV Lab").variation("Big");
        need(big != null && "20".equals(big.over.get("L1.size")) && !big.over.containsKey("L2.size") && !big.over.containsKey("L1.width"),
                "saving Base after removing a layer moves the variation's keys with it: " + (big == null ? null : big.over));
        w.dispose();
        AlcRecipes.delete("PV Lab");
    }
}
