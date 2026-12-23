/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Copyright (c) 2007-2010 Karl D.D. Willis
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 *
 *  Alchemy is distributed in the hope that it will be useful,
 *  but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  GNU General Public License for more details.
 *
 *  You should have received a copy of the GNU General Public License
 *  along with Alchemy.  If not, see <http://www.gnu.org/licenses/>.
 */
package org.alchemy.core;

import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Brush Cost for Flow: what each Flow control costs on this computer, and its cheapest fix. Flow
 * is work for the processor every frame while a stroke flows (not drawing), so it is timed here,
 * on the same maths the brush runs (AlcFlow, AlcFluid, AlcWalls), on a test stroke, once for each
 * setting, and remembered. No Swing.
 */
public final class AlcFlowCost {

    /** points in the test stroke (the probe draws one of about this many) */
    public static final int PROBE_POINTS = 91;
    private static final int W = AlcCostProbe.W, H = AlcCostProbe.H;
    private static final int FRAMES = 60, BATCHES = 5;
    private static final Map<String, Double> TIMES = new HashMap<String, Double>();
    private static boolean warm;

    private AlcFlowCost() {
    }

    static boolean flows(AlcRecipe r) {
        return r != null && AlcRecipe.indexOf(AlcFlow.SOURCES, r.flowSource) > 0;
    }

    private static boolean shapeWalls(AlcRecipe r) {
        return "shapes".equals(r.walls) || "both".equals(r.walls);
    }

    /** the recipe's flow, at its settings (wires at rest) */
    static AlcFlow.Params params(AlcRecipe r, int source) {
        AlcFlow.Params p = new AlcFlow.Params();
        p.source = source;
        p.strength = r.get("flow.strength");
        p.size = r.get("flow.size");
        p.detail = r.get("flow.detail");
        p.change = r.get("flow.change");
        p.bounce = r.get("flow.bounce");
        p.curl = r.get("flow.curl");
        p.thickness = r.get("flow.thickness");
        p.stir = r.get("flow.stir");
        p.flowTime = AlcFlow.NEVER;   // timed at full flow
        p.edge = "edge".equals(r.walls) || "both".equals(r.walls);
        p.w = W;
        p.h = H;
        p.seed = 7;
        p.cx = W / 2f;
        p.cy = H / 2f;
        return p;
    }

    /** a flowing stroke's own work a frame, ms (not the shared canvas fluid) */
    public static double strokeMs(AlcRecipe r, int points) {
        if (!flows(r)) {
            return 0;
        }
        int src = AlcRecipe.indexOf(AlcFlow.SOURCES, r.flowSource);
        if (src == AlcFlow.DRIFT) {
            return driftMs(points);   // a solid piece: its outline's particles, not its points
        }
        if (src == AlcFlow.FLAG) {
            return flagMs(points);   // a chain along the stroke: its length, not its points
        }
        return strokeMs(r, src, r.get("flow.detail"), points);
    }

    /** everything the stroke's flow costs a frame, ms: its own work, and the canvas fluid's grid if it floats in it */
    public static double msPerFrame(AlcRecipe r, int points) {
        if (!flows(r)) {
            return 0;
        }
        double ms = strokeMs(r, points);
        if (AlcFlow.fluid(AlcRecipe.indexOf(AlcFlow.SOURCES, r.flowSource))) {
            ms += fluidMs(AlcFluid.across());
        }
        return ms;
    }

    private static synchronized double strokeMs(AlcRecipe r, int source, float detail, int points) {
        final AlcFlow.Params p = params(r, source);
        p.detail = detail;
        final boolean walls = shapeWalls(r), fluid = source == AlcFlow.FLUID;
        String key = "s" + source + "/" + p.detail + "/" + p.size + "/" + p.strength + "/" + p.change + "/" + p.curl + "/" + p.edge + "/" + walls + "/" + points;
        Double got = TIMES.get(key);
        if (got != null) {
            return got;
        }
        if (walls) {
            p.walls = testWalls(AlcFluid.across());
        }
        if (fluid) {
            p.fluid = new AlcFluid(W, H, AlcFluid.across());
            p.fluid.stir(W / 2f, H / 2f, 400, 0, 120, 0.5f);
            p.fluid.step();
        }
        final float[] xs = new float[points], ys = new float[points];
        for (int i = 0; i < points; i++) {
            float t = i / (float) Math.max(1, points - 1);
            xs[i] = W * (0.2f + 0.6f * t);
            ys[i] = H * (0.5f - 0.2f * (float) Math.sin(t * Math.PI * 2));
        }
        if (!warm) {   // the first timing would measure the compiler, not the flow
            warm = true;
            for (int s = 1; s < AlcFlow.SOURCES.length; s++) {
                AlcFlow.Params wp = params(r, s);
                wp.fluid = AlcFlow.fluid(s) ? new AlcFluid(W, H, AlcFluid.CELLS[AlcFluid.COARSE]) : null;
                AlcFlow.State ws = new AlcFlow.State(xs, ys, points, wp);
                for (int k = 1; k <= 1200; k++) {
                    if (wp.fluid != null) {
                        AlcFlow.gust(ws, wp, wp.fluid, k * AlcFluid.STEP_MS);
                    }
                    AlcFlow.advance(ws, wp, k * AlcFluid.STEP_MS);
                }
            }
        }
        double best = Double.MAX_VALUE;
        AlcFlow.State s = new AlcFlow.State(xs, ys, points, p);
        double t = 0;
        for (int b = 0; b < BATCHES; b++) {
            long t0 = System.nanoTime();
            for (int k = 0; k < FRAMES; k++) {
                t += AlcFluid.STEP_MS;
                if (fluid) {
                    AlcFlow.gust(s, p, p.fluid, t);
                }
                AlcFlow.advance(s, p, t);
            }
            best = Math.min(best, (System.nanoTime() - t0) / 1e6 / FRAMES);
        }
        best = Math.max(best, 1e-4);
        TIMES.put(key, best);
        return best;
    }

    /**
     * Driftwood: one floating piece's step a frame, ms - a ribbon 6 px wide along the probe's path
     * of this many points (its outline lined with particles), feeling a current and bumping a
     * second piece beside it (the time is per piece)
     */
    public static synchronized double driftMs(int points) {
        String key = "d" + points;
        Double got = TIMES.get(key);
        if (got != null) {
            return got;
        }
        java.util.List<AlcDrift.Body> bs = new java.util.ArrayList<AlcDrift.Body>();
        for (int k = 0; k < 2; k++) {
            java.awt.geom.GeneralPath g = new java.awt.geom.GeneralPath();
            for (int i = 0; i < points; i++) {
                float t = i / (float) Math.max(1, points - 1);
                float x = W * (0.2f + 0.6f * t), y = H * (0.5f - 0.2f * (float) Math.sin(t * Math.PI * 2)) + k * 14;
                if (i == 0) {
                    g.moveTo(x, y);
                } else {
                    g.lineTo(x, y);
                }
            }
            bs.add(AlcDrift.body(java.util.Collections.<java.awt.Shape>singletonList(
                    new java.awt.BasicStroke(6, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND).createStrokedShape(g)), 40, 50, 30));
        }
        AlcDrift.Current cur = new AlcDrift.Current() {

            public void velocity(float x, float y, float[] out) {
                out[0] = 60 * (float) Math.sin(y / 90);
                out[1] = 60 * (float) Math.cos(x / 110);
            }
        };
        float dt = (float) (AlcFluid.STEP_MS / 1000);
        for (int k = 0; k < 60; k++) {
            AlcDrift.step(bs, cur, null, true, W, H, dt);
        }
        double best = Double.MAX_VALUE;
        for (int b = 0; b < BATCHES; b++) {
            long t0 = System.nanoTime();
            for (int k = 0; k < 20; k++) {
                AlcDrift.step(bs, cur, null, true, W, H, dt);
            }
            best = Math.min(best, (System.nanoTime() - t0) / 1e6 / 20 / bs.size());
        }
        best = Math.max(best, 1e-4);
        TIMES.put(key, best);
        return best;
    }

    /**
     * Flag: one flag's step a frame, ms - a chain along the probe's path of this many points, in a
     * wind with flutter and a current
     */
    public static synchronized double flagMs(int points) {
        String key = "g" + points;
        Double got = TIMES.get(key);
        if (got != null) {
            return got;
        }
        int n = Math.max(2, points);
        float[] xs = new float[n], ys = new float[n];
        for (int i = 0; i < n; i++) {
            float t = i / (float) (n - 1);
            xs[i] = W * (0.2f + 0.6f * t);
            ys[i] = H * (0.5f - 0.2f * (float) Math.sin(t * Math.PI * 2));
        }
        AlcFlag g = AlcFlag.make(xs, ys, n, AlcFlag.PIN_START, 1);
        g.wind = 200;
        g.angle = 40;
        g.flutter = 60;
        AlcFlag.Air air = new AlcFlag.Air() {

            public void velocity(float x, float y, float[] out) {
                out[0] = 60 * (float) Math.sin(y / 90);
                out[1] = 60 * (float) Math.cos(x / 110);
            }
        };
        float dt = (float) (AlcFluid.STEP_MS / 1000);
        for (int k = 0; k < 60; k++) {
            g.step(air, W, H, dt);
        }
        double best = Double.MAX_VALUE;
        float[] dx = new float[n], dy = new float[n];
        for (int b = 0; b < BATCHES; b++) {
            long t0 = System.nanoTime();
            for (int k = 0; k < 20; k++) {
                g.step(air, W, H, dt);
                g.offsets(dx, dy);
            }
            best = Math.min(best, (System.nanoTime() - t0) / 1e6 / 20);
        }
        best = Math.max(best, 1e-4);
        TIMES.put(key, best);
        return best;
    }

    /** one step of the shared canvas fluid at this many cells across, ms */
    public static synchronized double fluidMs(int across) {
        String key = "f" + across;
        Double got = TIMES.get(key);
        if (got != null) {
            return got;
        }
        AlcFluid f = new AlcFluid(W, H, across);
        for (int k = 0; k < 30; k++) {
            f.stir(W / 2f, H / 2f, 600, 200, 150, 0.5f);
            f.step();
        }
        double best = Double.MAX_VALUE;
        for (int b = 0; b < BATCHES; b++) {
            long t0 = System.nanoTime();
            for (int k = 0; k < 20; k++) {
                f.step();
            }
            best = Math.min(best, (System.nanoTime() - t0) / 1e6 / 20);
        }
        TIMES.put(key, best);
        return best;
    }

    /** one build of the wall map from a busy canvas (40 shapes), ms */
    public static synchronized double wallsMs(int across) {
        String key = "w" + across;
        Double got = TIMES.get(key);
        if (got != null) {
            return got;
        }
        testWalls(across);
        double best = Double.MAX_VALUE;
        for (int b = 0; b < BATCHES; b++) {
            long t0 = System.nanoTime();
            testWalls(across);
            best = Math.min(best, (System.nanoTime() - t0) / 1e6);
        }
        TIMES.put(key, best);
        return best;
    }

    private static AlcWalls testWalls(int across) {
        AlcWalls w = new AlcWalls(W, H, across);
        w.begin();
        for (int i = 0; i < 40; i++) {
            float x = (i * 137) % (W - 120), y = (i * 71) % (H - 90);
            if (i % 2 == 0) {
                w.fill(new Ellipse2D.Float(x, y, 60, 40));
            } else {
                w.line(new Rectangle2D.Float(x, y, 110, 80), 3);
            }
        }
        w.end();
        return w;
    }

    private static String num(float v) {
        return v == Math.round(v) ? String.valueOf(Math.round(v)) : String.format(Locale.ROOT, "%.1f", v);
    }

    private static String ms(double v) {
        return String.format(Locale.ROOT, v < 0.1 ? "%.3f" : "%.2f", v);
    }

    private static String sourceName(int s) {
        return s == AlcFlow.FLUID ? "Canvas fluid" : Character.toUpperCase(AlcFlow.SOURCES[s].charAt(0)) + AlcFlow.SOURCES[s].substring(1);
    }

    /** a wire on this moves only the canvas fluid (Pulse, Reach), never the stroke */
    public static boolean fluidOnly(String key) {
        return key != null && (key.endsWith(".pulse") || key.endsWith(".reach"));
    }

    /** Pulse: adding one layer's source map into the fluid, and making the map (a 60 px disc), ms */
    public static synchronized double[] pulseMs(int across) {
        String key = "p" + across;
        Double add = TIMES.get(key), make = TIMES.get(key + "m");
        if (add != null && make != null) {
            return new double[]{add, make};
        }
        AlcFluid f = new AlcFluid(W, H, across);
        List<java.awt.Shape> disc = java.util.Collections.<java.awt.Shape>singletonList(new Ellipse2D.Float(W / 2f - 30, H / 2f - 30, 60, 60));
        float[] m = AlcPulse.map(disc, null, f.nx, f.ny, f.cell, 0), sum = new float[m.length];
        double bestAdd = Double.MAX_VALUE, bestMake = Double.MAX_VALUE;
        for (int b = 0; b < BATCHES; b++) {
            long t0 = System.nanoTime();
            for (int k = 0; k < 20; k++) {
                for (int c = 0; c < m.length; c++) {
                    sum[c] += 0.7f * AlcPulse.SPEED * m[c];
                }
                f.setSource(sum);
            }
            bestAdd = Math.min(bestAdd, (System.nanoTime() - t0) / 1e6 / 20);
            t0 = System.nanoTime();
            AlcPulse.map(disc, null, f.nx, f.ny, f.cell, 200);
            bestMake = Math.min(bestMake, (System.nanoTime() - t0) / 1e6);
        }
        TIMES.put(key, bestAdd);
        TIMES.put(key + "m", bestMake);
        return new double[]{bestAdd, bestMake};
    }

    /** the causes Pulse adds to a brush's Brush Cost (none when no layer pulses) */
    public static List<AlcCostProbe.Part> pulseCauses(AlcRecipe r) {
        List<AlcCostProbe.Part> out = new ArrayList<AlcCostProbe.Part>();
        int layers = 0;
        boolean reachLive = false;
        for (int li = 0; r != null && li < r.layers.length; li++) {
            String k = "L" + (li + 1) + ".";
            if (r.get(k + "pulse") != 0 || !r.wiresFor(k + "pulse").isEmpty()) {
                layers++;
                for (AlcRecipe.Wire w : r.wiresFor(k + "reach")) {
                    reachLive |= w.live;
                }
            }
        }
        if (layers == 0) {
            return out;
        }
        double[] t = pulseMs(AlcFluid.across());
        double each = t[0] * layers;
        out.add(new AlcCostProbe.Part("Pulse: breathes the canvas fluid, about " + ms(each) + " ms a frame for each stroke while ink floats in it"
                + (layers > 1 ? " (" + layers + " layers)" : ""), "Pulse 0 on the layers that needn't move the ink", (float) Math.max(1e-4, each)));
        if (reachLive) {
            out.add(new AlcCostProbe.Part("Reach wired Live: its map is made again every frame (about " + ms(t[1]) + " ms a stroke)",
                    "a set Reach (no Live wire): its map is made once", (float) Math.max(1e-4, t[1])));
        }
        return out;
    }

    /** the causes a Flow brush adds to its Brush Cost, each with its cheapest fix (none without Flow) */
    public static List<AlcCostProbe.Part> causes(AlcRecipe r, int points) {
        List<AlcCostProbe.Part> out = new ArrayList<AlcCostProbe.Part>();
        if (!flows(r)) {
            return out;
        }
        int src = AlcRecipe.indexOf(AlcFlow.SOURCES, r.flowSource);
        float time = r.get("flow.time"), ease = r.get("flow.easeout");
        if (time >= AlcFlow.NEVER) {
            out.add(new AlcCostProbe.Part("Flow time: Never: every stroke keeps flowing, worked out every frame, forever",
                    "Flow time 3 s: it stops costing 3 s + Ease out after you let go", 0, true));
        } else if (time + ease > 0) {
            String fix = ease > time && ease > 1 ? "Ease out " + num(ease) + " s -> 1 s: it stops sooner, still smoothly"
                    : "only a few strokes at once while they flow";
            out.add(new AlcCostProbe.Part(String.format(Locale.ROOT, "It flows for %.1f s after you let go, then stops costing", time + ease), fix, 0, true));
        }
        if (AlcFlow.fluid(src)) {
            int q = AlcFluid.quality(), across = AlcFluid.across();
            double f = fluidMs(across);
            String fix = q == AlcFluid.COARSE ? "already Coarse, the cheapest grid"
                    : "Settings > Canvas Fluid: Coarse (about " + ms(fluidMs(AlcFluid.CELLS[AlcFluid.COARSE])) + " ms)";
            out.add(new AlcCostProbe.Part("Canvas fluid: one shared grid, about " + ms(f) + " ms a frame while any Canvas fluid stroke flows ("
                    + AlcFluid.QUALITY[q] + ", " + across + " cells across)", fix, (float) f));
        }
        if (src == AlcFlow.DRIFT) {
            double piece = driftMs(points), mw = wallsMs(AlcFluid.across());
            out.add(new AlcCostProbe.Part("Driftwood: about " + ms(piece) + " ms a frame for each floating piece (its outline's particles "
                    + "feel the current and bump the others)", "Flow time 3 s: a piece at rest is a still wall and costs nothing", (float) piece));
            out.add(new AlcCostProbe.Part("Floating pieces are moving walls: the wall map is built again every frame while one floats (about "
                    + ms(mw) + " ms a frame, shared)", "Settings > Canvas Fluid: Coarse (about " + ms(wallsMs(AlcFluid.CELLS[AlcFluid.COARSE]))
                    + " ms), or Walls: Canvas edge (only the pieces in the map)", (float) Math.max(1e-4, mw)));
            if (shapeWalls(r)) {
                out.add(new AlcCostProbe.Part("Walls: Shapes: the pieces bounce off the shapes that don't float (a second map, built when they change)",
                        "Walls: Canvas edge if the pieces needn't bounce off your drawing", 0f));
            }
            return out;
        }
        if (src == AlcFlow.FLAG) {
            double chain = flagMs(points);
            out.add(new AlcCostProbe.Part("Flag: about " + ms(chain) + " ms a frame for each waving flag (a chain of points a few pixels apart "
                    + "along it, pulled by the wind and the fluid and kept to its length)",
                    "Flow time 3 s: a flag that has settled costs nothing; shorter flags have fewer links", (float) chain));
            return out;
        }
        double mine = strokeMs(r, points);
        String fix;
        if (src == AlcFlow.WHIRLPOOL) {
            fix = "already the cheapest flow";
        } else if (src == AlcFlow.RISE) {
            fix = "Whirlpool is cheaper (about " + ms(strokeMs(r, AlcFlow.WHIRLPOOL, r.get("flow.detail"), points)) + " ms)";
        } else if (src == AlcFlow.TURBULENCE) {
            fix = "Whirlpool (about " + ms(strokeMs(r, AlcFlow.WHIRLPOOL, 1, points)) + " ms) or Rise (about "
                    + ms(strokeMs(r, AlcFlow.RISE, 1, points)) + " ms) are cheaper";
        } else {
            fix = "fewer points: smoother or shorter strokes (each point reads the fluid)";
        }
        out.add(new AlcCostProbe.Part("Flow (" + sourceName(src) + "): about " + ms(mine) + " ms a frame for each flowing stroke ("
                + points + " points)", fix, (float) mine));
        int d = Math.round(r.get("flow.detail"));
        if ((src == AlcFlow.TURBULENCE || src == AlcFlow.RISE) && d >= 2) {
            double one = strokeMs(r, src, 1, points);
            int saving = (int) Math.max(0, Math.round((mine - one) / mine * 100));
            out.add(new AlcCostProbe.Part("Detail " + d + ": " + d + " layers of swirls worked out for every point, every frame",
                    "Detail " + d + " -> 1 saves about " + saving + "%", (float) Math.max(1e-4, mine - one)));
        }
        if (shapeWalls(r)) {
            out.add(new AlcCostProbe.Part("Walls: Shapes: the wall map is built again whenever the canvas changes (about "
                    + ms(wallsMs(AlcFluid.across())) + " ms each time), plus a check for every point",
                    "Walls: Canvas edge if strokes flow while the canvas keeps changing", 0f));
            if (r.get("flow.push") > 0) {
                double mw = wallsMs(AlcFluid.across());
                out.add(new AlcCostProbe.Part("Moving walls: while shapes move (Motion, Live wires) the wall map is built again "
                        + "every frame (about " + ms(mw) + " ms a frame, shared)",
                        "Push 0 (moving shapes aren't walls), or Settings > Canvas Fluid: Coarse", (float) Math.max(1e-4, mw)));
            }
        }
        return out;
    }
}
