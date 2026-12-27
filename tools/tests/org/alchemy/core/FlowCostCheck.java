package org.alchemy.core;

import java.util.List;

/**
 * Brush Cost for Flow (Fluid Flow part 4): AlcFlowCost times the flow maths on this computer and
 * names each control's cost with its cheapest fix. Run headless.
 */
public class FlowCostCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static AlcRecipe r(String text) {
        return AlcRecipe.parse("name = T\nlayer = ribbon\n" + text);
    }

    static String all(List<AlcCostProbe.Part> ps) {
        StringBuilder b = new StringBuilder();
        for (AlcCostProbe.Part p : ps) {
            b.append(p.what).append(" | ").append(p.fix).append('\n');
        }
        return b.toString();
    }

    static AlcCostProbe.Part find(List<AlcCostProbe.Part> ps, String start) {
        for (AlcCostProbe.Part p : ps) {
            if (p.what.startsWith(start)) {
                return p;
            }
        }
        return null;
    }

    /**
     * Times are compared, and another program can hold one of them up. So a run that failed is measured again, up to
     * three times: what is really wrong fails every time.
     */
    public static void main(String[] a) throws Exception {
        for (int go = 1; go <= 3; go++) {
            fails = 0;
            java.lang.reflect.Field f = AlcFlowCost.class.getDeclaredField("TIMES");
            f.setAccessible(true);
            ((java.util.Map) f.get(null)).clear();
            all();
            if (fails == 0) {
                break;
            }
            System.out.println("     run " + go + ": " + fails + " failed");
        }
        System.out.println(fails == 0 ? "FLOWCOST OK" : "FLOWCOST FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }

    static void all() {
        int n = AlcFlowCost.PROBE_POINTS;
        // no flow: no flow causes, no flow cost
        need(AlcFlowCost.causes(r(""), n).isEmpty() && AlcFlowCost.msPerFrame(r(""), n) == 0, "a brush without Flow has no flow causes and costs no flow time");
        // turbulence costs more than whirlpool, and more with Detail
        double whirl = AlcFlowCost.msPerFrame(r("flow.source = whirlpool\n"), n);
        double turb1 = AlcFlowCost.msPerFrame(r("flow.source = turbulence\nflow.detail = 1\n"), n);
        double turb4 = AlcFlowCost.msPerFrame(r("flow.source = turbulence\nflow.detail = 4\n"), n);
        double turb2 = AlcFlowCost.msPerFrame(r("flow.source = turbulence\nflow.detail = 2\n"), n);
        System.out.println("     whirlpool " + whirl + " ms, turbulence detail 1 " + turb1 + ", 2 " + turb2 + ", 4 " + turb4);
        need(whirl > 0 && turb2 > whirl, "Turbulence (Detail 2, as it comes) costs more a frame than Whirlpool");
        need(turb4 > turb1 * 1.3, "Detail 4 costs more than Detail 1");
        need(AlcFlowCost.msPerFrame(r("flow.source = whirlpool\n"), n) == whirl, "measured once, then remembered");
        // the shared fluid: Coarse cheaper than Fine; the wall map has a build time
        double coarse = AlcFlowCost.fluidMs(AlcFluid.CELLS[AlcFluid.COARSE]), fine = AlcFlowCost.fluidMs(AlcFluid.CELLS[AlcFluid.FINE]);
        System.out.println("     fluid coarse " + coarse + " ms, fine " + fine + "; walls " + AlcFlowCost.wallsMs(96) + " ms");
        need(coarse > 0 && fine > coarse * 2, "the canvas fluid: Fine costs more than Coarse");
        need(AlcFlowCost.wallsMs(96) > 0, "the wall map takes time to build");
        // Flow time Never names itself, with the fix; a flow that stops says how long, without "Flow time: Never"
        List<AlcCostProbe.Part> wisp = AlcFlowCost.causes(r("flow.source = turbulence\nflow.detail = 3\nflow.time = 60\n"), n);
        System.out.print(all(wisp));
        AlcCostProbe.Part never = find(wisp, "Flow time: Never");
        need(never != null && never.moving && never.fix.contains("Flow time 3 s"), "Flow time Never is a cause, with the fix Flow time 3 s");
        List<AlcCostProbe.Part> ink = AlcFlowCost.causes(r("flow.source = turbulence\nflow.time = 4\nflow.easeout = 3\n"), n);
        System.out.print(all(ink));
        need(find(ink, "Flow time: Never") == null && find(ink, "It flows for 7.0 s") != null, "a flow that stops: it flows for 7.0 s after you let go");
        need(find(ink, "It flows for 7.0 s").moving, "and it counts as moving, not as a share of the drawing");
        List<AlcCostProbe.Part> tail = AlcFlowCost.causes(r("flow.source = rise\nflow.time = 1\nflow.easeout = 6\n"), n);
        need(find(tail, "It flows for").fix.contains("Ease out 6 s -> 1 s"), "when the ease out is most of it, the fix is a shorter Ease out: " + find(tail, "It flows for").fix);
        // Detail: N -> 1 with the saving
        AlcCostProbe.Part det = find(wisp, "Detail 3");
        need(det != null && det.fix.contains("Detail 3 -> 1") && det.fix.contains("%") && det.ms > 0, "Detail 3 names Detail 3 -> 1 and its saving, in ms");
        need(find(ink, "Detail") == null || find(ink, "Detail 2") != null, "Detail is named only above 1");
        need(find(AlcFlowCost.causes(r("flow.source = whirlpool\nflow.detail = 4\n"), n), "Detail") == null, "Detail doesn't matter for Whirlpool");
        need(find(AlcFlowCost.causes(r("flow.source = rise\nflow.detail = 3\n"), n), "Detail 3") != null, "and does for Rise (small swirls in the smoke)");
        // the flow line names the cheaper sources
        AlcCostProbe.Part line = find(wisp, "Flow (Turbulence)");
        need(line != null && line.fix.contains("Whirlpool") && line.ms > 0, "the flow line: Turbulence's ms a frame, Whirlpool named as cheaper");
        AlcCostProbe.Part wl = find(AlcFlowCost.causes(r("flow.source = whirlpool\n"), n), "Flow (Whirlpool)");
        need(wl != null && wl.fix.contains("cheapest"), "Whirlpool is already the cheapest");
        // walls from shapes and the canvas fluid
        List<AlcCostProbe.Part> storm = AlcFlowCost.causes(r("flow.source = fluid\nflow.walls = both\nflow.time = 60\n"), n);
        System.out.print(all(storm));
        AlcCostProbe.Part ws = find(storm, "Walls: Shapes");
        need(ws != null && ws.fix.contains("Canvas edge"), "Walls: Shapes names the wall map, fix Walls: Canvas edge");
        need(find(AlcFlowCost.causes(r("flow.source = rise\nflow.walls = edge\n"), n), "Walls") == null, "Walls: Canvas edge costs nothing to name");
        AlcCostProbe.Part mw = find(storm, "Moving walls");
        need(mw != null && mw.ms > 0 && mw.fix.contains("Push 0") && mw.fix.contains("Coarse"),
                "Moving walls: the map built every frame while shapes move, in ms; fix Push 0 or Coarse");
        need(find(AlcFlowCost.causes(r("flow.source = fluid\nflow.walls = both\nflow.push = 0\n"), n), "Moving walls") == null,
                "Push 0: no Moving walls");
        need(find(AlcFlowCost.causes(r("flow.source = rise\nflow.walls = edge\n"), n), "Moving walls") == null,
                "Walls: Canvas edge: no Moving walls");
        AlcCostProbe.Part fl = find(storm, "Canvas fluid");
        need(fl != null && fl.ms > 0 && (AlcFluid.quality() == AlcFluid.COARSE ? fl.fix.contains("already") : fl.fix.contains("Coarse")),
                "the canvas fluid: its shared grid's ms, fix Settings > Canvas Fluid: Coarse");
        need(find(storm, "Flow time: Never") != null, "Bottled Storm's Never is named too");
        // the per-stroke cost Brush Cost adds to the stroke (the shared fluid isn't one stroke's)
        need(AlcFlowCost.strokeMs(r("flow.source = turbulence\nflow.time = 4\n"), n) > 0, "a flowing stroke's own ms a frame");
        // Pulse: breathing the canvas fluid, timed, with its fix
        List<AlcCostProbe.Part> pl = AlcFlowCost.pulseCauses(AlcRecipe.parse("name = P\nlayer = shape\nL1.pulse = 70\n"));
        System.out.print(all(pl));
        AlcCostProbe.Part pp = find(pl, "Pulse");
        need(pp != null && pp.ms > 0 && pp.what.contains("canvas fluid") && pp.fix.contains("Pulse 0"),
                "a pulsing brush names Pulse, in ms, with its fix Pulse 0");
        need(AlcFlowCost.pulseCauses(r("")).isEmpty(), "a brush without a pulse names none");
        need(find(AlcFlowCost.pulseCauses(AlcRecipe.parse("name = P\nlayer = shape\nwire = L1.pulse <- Kick, straight, 0 .. 1, live\n")), "Pulse") != null,
                "a Pulse wired (at 0 itself) still pulses");
        AlcCostProbe.Part rw = find(AlcFlowCost.pulseCauses(AlcRecipe.parse("name = P\nlayer = shape\nL1.pulse = 50\n"
                + "wire = L1.reach <- Bass, straight, 0 .. 2, live\n")), "Reach wired Live");
        need(rw != null && rw.fix.contains("Reach"), "Reach wired Live: its map made again every frame, named");
        // Driftwood: the piece's own work, the shared fluid, and the wall map built every frame while it floats
        AlcRecipe log = r("flow.source = driftwood\nflow.walls = edge\nflow.time = 60\n");
        List<AlcCostProbe.Part> dw = AlcFlowCost.causes(log, n);
        AlcCostProbe.Part piece = find(dw, "Driftwood:");
        need(piece != null && piece.ms > 0 && piece.fix.contains("Flow time"), "Driftwood names its piece's ms a frame, fix Flow time: " + (piece == null ? null : piece.fix));
        need(find(dw, "Flow (") == null, "and not a point flow (a piece doesn't flow point by point)");
        need(find(dw, "Canvas fluid") != null, "Driftwood floats in the canvas fluid: its grid is named");
        AlcCostProbe.Part fw = find(dw, "Floating pieces");
        need(fw != null && fw.ms > 0 && fw.fix.contains("Coarse"), "floating pieces rebuild the wall map every frame, named with Walls: Canvas edge too");
        need(AlcFlowCost.msPerFrame(log, n) > AlcFlowCost.fluidMs(AlcFluid.across()), "its ms a frame counts the fluid and the piece");
        need(AlcFlowCost.driftMs(400) > AlcFlowCost.driftMs(100), "a longer piece (more particles) costs more");
        // Flag: its chain's work, and the shared fluid it sits in
        AlcRecipe fgR = r("flow.source = flag\nflow.walls = edge\nflow.time = 60\n");
        List<AlcCostProbe.Part> fgc = AlcFlowCost.causes(fgR, n);
        AlcCostProbe.Part chain = find(fgc, "Flag:");
        need(chain != null && chain.ms > 0 && chain.fix.contains("Flow time"), "Flag names its chain's ms a frame, fix Flow time: " + (chain == null ? null : chain.fix));
        need(find(fgc, "Flow (") == null && find(fgc, "Canvas fluid") != null, "a flag isn't a point flow, and sits in the canvas fluid");
        need(AlcFlowCost.strokeMs(fgR, n) == AlcFlowCost.flagMs(n) && AlcFlowCost.msPerFrame(fgR, n) > AlcFlowCost.fluidMs(AlcFluid.across()),
                "its ms a frame counts the fluid and the chain");
        // (warm, the two come out about the same for a sample stroke, so which is ahead is chance)
        need(AlcFlowCost.flagMs(n) < 3 * AlcFlowCost.driftMs(n), "a flag costs about what a Driftwood piece of the same stroke does: "
                + AlcFlowCost.flagMs(n) + " and " + AlcFlowCost.driftMs(n));
    }
}
