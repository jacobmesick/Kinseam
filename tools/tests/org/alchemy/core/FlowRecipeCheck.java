package org.alchemy.core;

import java.util.LinkedHashMap;
import java.util.Map;

/** Brush Lab Flow settings in a recipe: read, write, copy, variations, wires, Follow. */
public class FlowRecipeCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    public static void main(String[] a) {
        String old = AlcRecipe.parse("name = Old\npath.wave = 12\nlayer = lines\nL1.count = 5\n").write();
        AlcRecipe o = AlcRecipe.parse(old);
        need("off".equals(o.flowSource), "an old brush has no flow");
        need(o.write().equals(old) && old.indexOf("flow.") < 0, "and writes back unchanged, with no flow lines");

        AlcRecipe r = AlcRecipe.parse("name = Wisp\nflow.source = turbulence\nflow.walls = off\nflow.strength = 80\nflow.size = 90\n"
                + "flow.detail = 3\nflow.time = 60\nflow.easeout = 1.5\nflow.bounce = 70\nlayer = ribbon\nL1.follow = 40\n"
                + "wire = flow.strength <- Bass, straight, 0 .. 2, live\n");
        need("turbulence".equals(r.flowSource) && "off".equals(r.walls), "flow.source and flow.walls read");
        need(r.get("flow.strength") == 80 && r.get("flow.size") == 90 && r.get("flow.detail") == 3, "flow numbers read");
        need(r.get("flow.time") == 60 && r.get("flow.easeout") == 1.5f && r.get("flow.bounce") == 70, "Flow time, Ease out and Bounce read");
        need(r.get("L1.follow") == 40, "a layer's Follow reads");
        need(r.wiresFor("flow.strength").size() == 1, "a wire on flow.strength is kept");
        AlcRecipe back = AlcRecipe.parse(r.write());
        need(back.write().equals(r.write()), "a flow brush round-trips");
        need(r.copy().write().equals(r.write()), "and copies whole");

        AlcRecipe fresh = new AlcRecipe();
        need("off".equals(fresh.flowSource) && "edge".equals(fresh.walls), "a new brush: no flow, Walls on the canvas edge");
        need(fresh.get("flow.strength") == AlcRecipe.range("flow.strength").def && fresh.get("L1.follow") == 100, "defaults: Follow 100%");
        need(AlcRecipe.range("flow.strength") != AlcRecipe.range("L1.strength"), "flow Strength isn't the grain's Strength");
        fresh.set("flow.detail", 99);
        need(fresh.get("flow.detail") == AlcRecipe.range("flow.detail").max, "flow numbers are clamped");
        fresh.set("L1.follow", -5);
        need(fresh.get("L1.follow") == 0, "Follow is clamped");
        need(fresh.has("flow.time") && fresh.isSetting("flow.time") && fresh.isSetting("L1.follow"), "flow settings can be pinned");
        AlcRecipe bad = AlcRecipe.parse("name = B\nflow.source = lava\nflow.walls = moat\n");
        need("off".equals(bad.flowSource) && "edge".equals(bad.walls), "unknown sources and walls fall back");

        Map<String, String> over = new LinkedHashMap<String, String>();
        over.put("flow.source", "rise");
        over.put("flow.strength", "20");
        r.putVariation("Calm", over);
        AlcRecipe calm = AlcRecipe.parse(r.write()).resolve("Calm");
        need("rise".equals(calm.flowSource) && calm.get("flow.strength") == 20, "a variation changes the flow");
        need("turbulence".equals(r.resolve("Base").flowSource), "and the base keeps its own");
        Map<String, String> c = r.canonical();
        need("turbulence".equals(c.get("flow.source")) && "80".equals(c.get("flow.strength")), "flow settings are in canonical()");

        System.out.println(fails == 0 ? "FLOWRECIPE OK" : "FLOWRECIPE FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
