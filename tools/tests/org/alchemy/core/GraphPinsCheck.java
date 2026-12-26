// needs module: brushLab
package org.alchemy.core;

import java.awt.Color;
import java.awt.Component;
import java.lang.reflect.Field;

/** Pins on the toolbar and in Properties for a node brush: a slider for a Pin, a swatch for Pin a colour */
public class GraphPinsCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static final String BASE = "nodebrush = 1\nnode pen pen 0 0\nnode r ribbon 0 0\nset r.width = 20\nwire pen.o -> r.a\nnode l layer 0 0\nwire r.o -> l.a\nnode out brush 0 0\nwire l.o -> out.1\n";
    /** places 1 (feeds the ribbon's width), 3 (a colour, nothing plugged in) and 4 (a colour with one) */
    static final String PINS = BASE + "node a pin 0 0\nset a.pin = 1\nset a.v = 1.2\nwire a.o -> r.width\nnode c cpin 0 0\nset c.pin = 3\nset c.name = Glow\nset c.c = #ff8800\nwire c.o -> l.c\n"
            + "node m mine 0 0\nnode d cpin 0 0\nset d.pin = 4\nset d.c = #00ff00\nwire m.o -> d.a\nnode l2 layer 0 0\nwire r.o -> l2.a\nwire d.o -> l2.c\nwire l2.o -> out.2\n";

    static Object get(Object o, String name) throws Exception {
        Field f = o.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
    }

    static AlcRecipe brush(String name, String text) {
        return AlcRecipe.ofGraph(name, AlcGraph.read(text));
    }

    static String shown(AlcSubSlider[] s, AlcSubSwatch[] w) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length; i++) {
            b.append(w[i].isVisible() ? "[" + w[i].getLabel() + "]" : "").append(s[i].isVisible() ? "(" + s[i].getLabel() + " " + s[i].getValue() + ")" : "");
        }
        return b.toString();
    }

    static void check(AlcModule lab) throws Exception {
        AlcRecipes.save(brush("Pinny", PINS));
        AlcRecipe list = AlcRecipe.parse("name = Listy\nlayer = ribbon\nL1.width = 40\npins = L1.width\n");
        AlcRecipes.save(list);
        AlcRecipes.setCurrent("Pinny");
        AlcPreviewSandbox box = AlcPreviewSandbox.create(lab, 640, 400);
        AlcSubSlider[] s = (AlcSubSlider[]) get(box.module, "pinSliders");
        AlcSubSwatch[] w = (AlcSubSwatch[]) get(box.module, "pinSwatches");
        AlcGraphPins pins = AlcGraphPins.of("Pinny");
        need("(Ribbon width 60)[Glow][Layer colour](Take over 0)".equals(shown(s, w)), "each pin in its own place, named for what it feeds: " + shown(s, w));
        need(s[0].getTitle().equals("Pin 1") && s[0].getToolTipText().contains("120%"), "it is still Pin 1 to MIDI and presets, and says its percent: " + s[0].getToolTipText());
        need(w[2].getColour().equals(new Color(0xff8800)) && w[2].getTitle().equals("Pin 3 colour"), "the swatch shows the pin's colour");
        AlcModulation.get();
        s[0].setValue(100);
        need(pins.value("a", -1) == 2 && s[0].getToolTipText().contains("200%"), "all the way up is 200%");
        s[0].setValue(50);
        need(pins.value("a", -1) == 1, "the middle is straight through");
        s[1].setValue(77);
        need(!s[1].isVisible() && pins.value("a", -1) == 1, "a place with no pin does nothing");
        w[2].pick(Color.BLUE);
        need(pins.colour("c", null).equals(Color.BLUE) && pins.value("c", -1) == 0, "picking a colour with nothing plugged in just sets it");
        w[3].pick(Color.RED);
        need(pins.colour("d", null).equals(Color.RED) && pins.value("d", -1) == 1 && s[3].getValue() == 100, "picking one at 0% takes over whole: " + s[3].getValue());
        s[3].setValue(30);
        w[3].pick(Color.PINK);
        need(Math.abs(pins.value("d", -1) - 0.3f) < 1e-6 && s[3].getValue() == 30, "picking one at 30% leaves the 30%");
        // from the Lab
        pins.set("a", 0.5f);
        pins.setColour("c", Color.GREEN);
        AlcRecipes.changed();
        need(s[0].getValue() == 25 && w[2].getColour().equals(Color.GREEN), "a pin moved in the Lab moves here");
        // another brush and back
        AlcRecipes.setCurrent("Listy");
        need("(Width 0)".equals(shown(s, w).replaceAll(" \\d+", " 0")) && s[0].getValue() == AlcLab.toPin(AlcRecipe.range("L1.width"), 40), "a list brush shows its own pins, no swatch left behind: " + shown(s, w));
        s[0].setValue(90);
        need(pins.value("a", -1) == 0.5f, "its pins leave the node brush's alone");
        AlcRecipes.setCurrent("Pinny");
        need(s[0].getValue() == 25 && s[3].getValue() == 30 && w[2].getColour().equals(Color.GREEN), "back again: pins are where you left them");
        // saved
        AlcRecipe r = AlcRecipes.get("Pinny");
        pins.keepIn(r.graph);
        AlcRecipes.save(r);
        String t = AlcRecipes.get("Pinny").write();
        need(t.contains("set a.v = 0.5") && t.toLowerCase().contains("set c.c = #00ff00") && t.contains("set d.v = 0.3"), "Save keeps where they stand");
        AlcRecipes.save(brush("Pinny", PINS));
        need(s[0].getValue() == 60 && pins.value("a", -1) == 1.2f, "a file saved from elsewhere sets them: " + s[0].getValue());
        // places
        AlcGraph g = AlcGraph.read(PINS);
        AlcGraph.Node n = new AlcGraph.Node("x", AlcNodes.PIN, 0, 0);
        n.pin = g.freePin();
        g.nodes.add(n);
        need(n.pin == 2, "a new pin takes the lowest free place (" + n.pin + ")");
        g.nodes.remove(g.node("a"));
        need(g.node("c").pin == 3 && g.freePin() == 1, "taking one away leaves the others where they are");
        StringBuilder many = new StringBuilder(BASE);
        for (int k = 1; k <= 7; k++) {
            many.append("node p" + k + " pin 0 0\nset p" + k + ".pin = " + (k + 1) + "\n");
        }
        AlcRecipes.save(brush("Many", many.toString()));
        AlcRecipes.setCurrent("Many");
        AlcSubToggleButton more = (AlcSubToggleButton) get(box.module, "morePins");
        need(more.isVisible() && !s[0].isVisible() && s[1].isVisible() && s[4].isVisible() && !s[5].isVisible(), "the toolbar shows the first four pins");
        more.doClick();
        need(s[7].isVisible(), "More pins shows the rest");
        // a preset keeps the pins that are put away too
        AlcRecipes.save(brush("Many", many.toString().replace("node p5 pin", "node p5 cpin") + "set p5.c = #ff8800\n"));
        AlcRecipes.setCurrent("Pinny");
        AlcRecipes.setCurrent("Many");
        more.doClick();
        AlcToolBarSubSection its = (AlcToolBarSubSection) get(box.module, "subToolBarSection");
        AlcToolBarSubSection.all().add(its);   // (a sandbox's isn't among them)
        need(AlcToolBarSubSection.forModule(box.module) == its && !w[5].isVisible() && !s[7].isVisible(), "More pins put away");
        AlcGraphPins mp = AlcGraphPins.of("Many");
        mp.setColour("p5", Color.MAGENTA);
        AlcRecipes.changed();
        s[7].setValue(80);
        String called = box.module.getName();
        box.module.setName("Pin test many");
        AlcPresets.save(box.module, "Far");
        w[5].pick(Color.CYAN);
        s[7].setValue(10);
        AlcPresets.load(box.module, "Far");
        need(Color.MAGENTA.equals(mp.colour("p5", null)) && s[7].getValue() == 80, "a preset brings back a colour pin while More pins is closed: " + mp.colour("p5", null) + " " + s[7].getValue());
        AlcRecipes.setCurrent("Pinny");
        Color glow = AlcGraphPins.of("Pinny").colour("c", null);
        AlcPresets.load(box.module, "Far");
        need(glow.equals(AlcGraphPins.of("Pinny").colour("c", null)), "and leaves another brush's colours alone");
        box.module.setName(called);
        AlcToolBarSubSection.all().remove(its);
        box.dispose();

        // presets keep a swatch as well as the sliders
        AlcRecipes.setCurrent("Pinny");
        AlcToolBarSubSection sec = new AlcToolBarSubSection(lab);
        AlcSubSwatch one = new AlcSubSwatch("Pin 1 colour", Color.RED);
        final int[] told = {0};
        one.onPick(new Runnable() {

            public void run() {
                told[0]++;
            }
        });
        sec.add(one);
        lab.setName("Pin test");
        AlcPresets.save(lab, "Reds");
        one.pick(Color.CYAN);
        AlcPresets.load(lab, "Reds");
        need(one.getColour().equals(Color.RED) && told[0] == 2, "a preset brings a swatch back (" + one.getColour() + ")");
        for (Component c : sec.getControls()) {
            need(c == one, "nothing else in that section");
        }
    }

    public static void main(String[] args) throws Exception {
        final AlcModule lab = ListShapesCheck.lab();
        javax.swing.SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                try {
                    check(lab);
                } catch (Throwable ex) {
                    ex.printStackTrace(System.out);
                    need(false, "it ran to the end");
                }
            }
        });
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
