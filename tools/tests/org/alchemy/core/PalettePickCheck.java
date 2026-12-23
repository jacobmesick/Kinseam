package org.alchemy.core;

/**
 * Kinseam test: a Brush Lab layer's colour can be "palette" (the palette strip in the bottom colour
 * bar) and its Pick (order or random) is kept for palette colours, not only for a dots nib.
 */
public class PalettePickCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    public static void main(String[] a) {
        need(AlcRecipe.indexOf(AlcRecipe.COLOURS, "palette") >= 0, "\"palette\" is one of the colour rules");
        need("palette strip".equals(AlcBrushLabWindow.colourLabel("palette")), "the Lab calls it \"palette strip\"");

        AlcRecipe r = AlcRecipe.parse("name = P\nlayer = shape\nL1.style = fill\nL1.colour = palette\nL1.pick = random\n");
        need("palette".equals(r.layers[0].colour), "a shape layer's colour reads as palette");
        need("random".equals(r.layers[0].pick), "and its Pick as random");
        String w = r.write();
        need(w.contains("L1.colour = palette\n") && w.contains("L1.pick = random\n"), "both are written back");
        need(AlcRecipe.parse(w).write().equals(w), "it round-trips");

        AlcRecipe named = AlcRecipe.parse("name = N\nlayer = ribbon\nL1.colour = palette:Sunset\nL1.pick = random\n");
        need(named.write().contains("L1.pick = random\n"), "Pick is kept for a named palette too");

        AlcRecipe plain = AlcRecipe.parse("name = Q\nlayer = shape\nL1.colour = second\nL1.pick = random\n");
        need(!plain.write().contains("pick"), "a solid colour with no nib writes no Pick");
        AlcRecipe order = AlcRecipe.parse("name = O\nlayer = shape\nL1.colour = palette\n");
        need("order".equals(order.layers[0].pick) && !order.write().contains("pick"), "Pick order is the default and isn't written");

        System.out.println(fails == 0 ? "PALETTE PICK CHECKS OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
