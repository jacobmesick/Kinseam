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
        for (String wl : new String[]{"shapes", "both"}) {
            AlcRecipe rw = AlcRecipe.parse("name = W\nflow.source = rise\nflow.walls = " + wl + "\n");
            need(wl.equals(rw.walls) && AlcRecipe.parse(rw.write()).walls.equals(wl), "flow.walls = " + wl + " reads and writes back");
        }
        // moving walls: Push and Gap
        AlcRecipe pg = AlcRecipe.parse("name = P\nflow.source = fluid\nflow.walls = both\nflow.push = 150\nflow.gap = -12\n");
        need(pg.get("flow.push") == 150 && pg.get("flow.gap") == -12, "flow.push and flow.gap read (Gap can be negative)");
        need(AlcRecipe.parse(pg.write()).write().equals(pg.write()), "and write back");
        need(fresh.get("flow.push") == 100 && fresh.get("flow.gap") == 0, "defaults: Push 100%, Gap 0");
        need(AlcRecipe.range("flow.push").max == 200 && AlcRecipe.range("flow.gap").min == -20 && AlcRecipe.range("flow.gap").max == 100,
                "Push 0..200, Gap -20..100");
        AlcRecipe nd = AlcRecipe.parse("name = N\n");
        need(nd.write().indexOf("flow.push") < 0 && nd.write().indexOf("flow.gap") < 0, "a brush without flow writes no Push or Gap");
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

        // part 2: Canvas fluid and its own settings
        AlcRecipe f = AlcRecipe.parse("name = Ink\nflow.source = fluid\nflow.curl = 70\nflow.thickness = 300\nflow.stir = 150\nlayer = ribbon\n");
        need("fluid".equals(f.flowSource), "flow.source = fluid reads: " + f.flowSource);
        need(f.get("flow.curl") == 70 && f.get("flow.stir") == 150, "Curl and Stir read");
        need(f.get("flow.thickness") == 100, "Thickness is clamped to 100: " + f.get("flow.thickness"));
        AlcRecipe f2 = AlcRecipe.parse(f.write());
        need(f2.write().equals(f.write()) && f.write().contains("flow.curl = 70") && f.write().contains("flow.stir = 150"),
                "Curl, Thickness and Stir round-trip");
        AlcRecipe fl0 = AlcRecipe.parse("name = X\nflow.source = fluid\nlayer = dots\n");
        need(fl0.get("flow.curl") == 40 && fl0.get("flow.thickness") == 20 && fl0.get("flow.stir") == 100,
                "defaults: Curl 40, Thickness 20, Stir 100");
        need(fl0.isSetting("flow.stir") && AlcRecipe.range("flow.curl") != null, "they are settings with ranges (so they can be wired)");

        // Driftwood (part of the canvas fluid): a solid piece that floats
        AlcRecipe dw = AlcRecipe.parse("name = Log\nflow.source = driftwood\nflow.weight = 70\nflow.spin = 140\nlayer = ribbon\n");
        need("driftwood".equals(dw.flowSource), "flow.source = driftwood reads: " + dw.flowSource);
        need(dw.get("flow.weight") == 70 && dw.get("flow.spin") == 100, "Weight reads, Spin is clamped to 100: " + dw.get("flow.spin"));
        need(AlcRecipe.parse(dw.write()).write().equals(dw.write()) && dw.write().contains("flow.weight = 70"), "Weight and Spin round-trip");
        AlcRecipe dw0 = AlcRecipe.parse("name = X\nflow.source = driftwood\nlayer = dots\n");
        need(dw0.get("flow.weight") == 40 && dw0.get("flow.spin") == 50 && dw0.isSetting("flow.weight"), "defaults: Weight 40, Spin 50, wireable");
        need(AlcFlow.fluid(AlcFlow.DRIFT) && AlcFlow.fluid(AlcFlow.FLUID) && !AlcFlow.fluid(AlcFlow.RISE), "Driftwood floats in the canvas fluid");
        // Flag: held at one end, waves in its own wind and the canvas fluid
        AlcRecipe fg = AlcRecipe.parse("name = Banner\nflow.source = flag\nflow.pin = both\nflow.wind = 500\nflow.angle = -30\nflow.flutter = 70\nlayer = ribbon\n");
        need("flag".equals(fg.flowSource) && "both".equals(fg.pin), "flow.source = flag and flow.pin = both read");
        need(fg.get("flow.wind") == 400 && fg.get("flow.angle") == -30 && fg.get("flow.flutter") == 70, "Wind is clamped to 400, Wind angle and Flutter read");
        need(AlcRecipe.parse(fg.write()).write().equals(fg.write()) && fg.write().contains("flow.pin = both"), "Pinned at and the flag's settings round-trip");
        AlcRecipe fg0 = AlcRecipe.parse("name = X\nflow.source = flag\nlayer = ribbon\n");
        need("start".equals(fg0.pin) && fg0.get("flow.wind") == 120 && fg0.get("flow.stiffness") == 30 && fg0.get("flow.droop") == 20
                && fg0.isSetting("flow.wind"), "defaults: Pinned at Start, Wind 120, Stiffness 30, Droop 20, wireable");
        need("start".equals(AlcRecipe.parse("name = X\nflow.source = flag\nflow.pin = middle\n").pin), "an unknown pin falls back to Start");
        need(!AlcRecipe.parse("name = X\nlayer = ribbon\n").write().contains("flow.pin"), "brushes without Flow still write no flow lines");
        AlcRecipe vr = AlcRecipe.parse("name = X\nflow.source = flag\nlayer = ribbon\n");
        vr.pin = "end";
        need("end".equals(vr.copy().pin), "copy() carries Pinned at");
        need(AlcFlow.fluid(AlcFlow.FLAG) && AlcFlow.SOURCES[AlcFlow.FLAG].equals("flag"), "a flag sits in the canvas fluid");
        System.out.println(fails == 0 ? "FLOWRECIPE OK" : "FLOWRECIPE FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
