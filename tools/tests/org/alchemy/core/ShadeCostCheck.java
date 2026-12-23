package org.alchemy.core;

import java.util.List;

/** Brush Cost for stroke shading: AlcShadeCost names Metal, Glass and Travel with their cheapest fix. Run headless. */
public class ShadeCostCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static String all(List<AlcCostProbe.Part> ps) {
        StringBuilder b = new StringBuilder();
        for (AlcCostProbe.Part p : ps) {
            b.append(p.what).append(" | ").append(p.fix).append('\n');
        }
        return b.toString();
    }

    public static void main(String[] a) {
        String chrome = all(AlcShadeCost.causes(AlcRecipes.get("Chrome Ribbon")));
        System.out.print(chrome);
        need(chrome.contains("Metal shading") && chrome.contains("graphics card"), "Chrome Ribbon names Metal shading, on the graphics card");
        need(chrome.contains("Flat (no shading)") && chrome.contains("a smaller Depth"), "with its fixes: Flat, or a smaller Depth (it is 60)");
        need(chrome.contains("measured once it's drawn on the graphics card"), "not timed yet: says when it will be");
        String pulse = all(AlcShadeCost.causes(AlcRecipes.get("Pulse Lines")));
        System.out.print(pulse);
        need(pulse.contains("Travel") && !pulse.contains("Metal") && !pulse.contains("Glass"), "Pulse Lines names Travel only");
        String glass = all(AlcShadeCost.causes(AlcRecipes.get("Glass Ink")));
        need(glass.contains("Glass") && !glass.contains("Metal"), "Glass Ink names Glass");
        need(AlcShadeCost.causes(AlcRecipes.get("Ink in Water")).isEmpty(), "Ink in Water names no shading");
        String oil = all(AlcShadeCost.causes(AlcRecipe.parse("name = O\nlayer = ribbon\nL1.shading = oil\nL1.depth = 70\n")));
        System.out.print(oil);
        need(oil.contains("Oil slick shading") && oil.contains("shared by every Metal, Glass and Oil slick stroke")
                && oil.contains("a smaller Depth (now 70)") && !oil.contains("Glass:"), "an Oil slick brush names its shared shading and fix");
        need(chrome.contains("shared by every Metal, Glass and Oil slick stroke"), "the Metal line says Oil slick shares it too");
        // once the card has timed it, the time is in the reading
        AlcGpuShade.record(1.25f, 0.5f, 0.25f, 4);
        AlcGpuShade.ran(4);
        String timed = all(AlcShadeCost.causes(AlcRecipes.get("Chrome Ribbon")));
        need(timed.contains("1.3 ms") || timed.contains("1.2 ms"), "after a shaded frame the reading has the card's time: " + timed);
        // and the Brush Cost list carries the same parts
        AlcCostProbe.Result whole = new AlcCostProbe.Result(), one = new AlcCostProbe.Result();
        whole.measured = one.measured = true;
        whole.units = one.units = 100;
        whole.shapes = one.shapes = 1;
        java.util.Map<String, AlcCostProbe.Result> got = new java.util.HashMap<String, AlcCostProbe.Result>();
        got.put("all", whole);
        got.put("L0", one);
        String probe = all(AlcCostProbe.combine(AlcRecipes.get("Chrome Ribbon"), got, java.util.Arrays.asList(0)).causes);
        need(probe.contains("Metal shading"), "Brush Cost lists Metal shading: " + probe);
        System.out.println(fails == 0 ? "SHADECOST OK" : "SHADECOST FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
