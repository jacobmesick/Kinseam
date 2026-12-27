package org.alchemy.core;

/**
 * The shared canvas fluid (AlcFluid): stable fluids (Stam, ch. 8) with vorticity confinement
 * (Bridson 11.2). No Swing.
 */
public class FluidCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static float speed(AlcFluid f, float x, float y) {
        float[] o = new float[2];
        f.sample(x, y, o);
        return (float) Math.hypot(o[0], o[1]);
    }

    /** how many of the fluid's numbers are so small that the processor is slow with them */
    static int tiny(AlcFluid f) {
        int n = 0;
        try {
            for (String field : new String[]{"u", "v", "p", "div", "w"}) {
                java.lang.reflect.Field x = AlcFluid.class.getDeclaredField(field);
                x.setAccessible(true);
                for (float g : (float[]) x.get(f)) {
                    n += g != 0 && Math.abs(g) < Float.MIN_NORMAL ? 1 : 0;
                }
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        return n;
    }

    static AlcFluid swirled(float curl) {
        AlcFluid f = new AlcFluid(960, 600, 96);
        f.curl = curl;
        f.thickness = 0;
        java.util.Random r = new java.util.Random(7);
        for (int k = 0; k < 40; k++) {
            f.stir(100 + r.nextFloat() * 760, 100 + r.nextFloat() * 400, (r.nextFloat() - 0.5f) * 600, (r.nextFloat() - 0.5f) * 600, 40, 0.8f);
        }
        for (int k = 0; k < 120; k++) {
            f.step();
        }
        return f;
    }

    public static void main(String[] a) {
        // grid sizes
        AlcFluid g = new AlcFluid(1000, 500, 96);
        need(g.nx == 96 && g.ny == 48 && Math.abs(g.cell - 1000f / 96) < 1e-3, "96 cells across a 1000x500 canvas: " + g.nx + "x" + g.ny);
        need(AlcFluid.CELLS.length == 3 && AlcFluid.CELLS[0] == 48 && AlcFluid.CELLS[1] == 96 && AlcFluid.CELLS[2] == 160, "Coarse / Medium / Fine: 48 / 96 / 160");
        need(new AlcFluid(1000, 40, 48).ny >= 8, "a very flat canvas still gets a few rows");

        // a stir spreads and fades to still
        AlcFluid f = new AlcFluid(960, 600, 96);
        need(f.still() && f.maxSpeed() == 0, "a new fluid is still");
        f.stir(480, 300, 300, 0, 40, 1);
        float s0 = f.maxSpeed();
        need(s0 > 200, "a stir sets the fluid moving: " + s0 + " px/s");
        need(speed(f, 480, 400) < 5, "only near the pen at first: " + speed(f, 480, 400));
        for (int k = 0; k < 30; k++) {
            f.step();
        }
        need(speed(f, 600, 300) > 3, "it spreads: " + speed(f, 600, 300) + " px/s 120 px downstream after half a second");
        need(f.steps == 30, "steps counted: " + f.steps);
        for (int k = 0; k < 600; k++) {
            f.step();
        }
        need(f.maxSpeed() < 0.01f * s0 && f.still(), "left alone it fades to still: " + f.maxSpeed());

        // projection leaves divergence small
        AlcFluid d = new AlcFluid(960, 600, 96);
        d.thickness = 0;
        d.curl = 0;
        d.stir(480, 300, 300, 0, 40, 1);
        d.stir(300, 200, 0, -250, 30, 1);
        float before = d.maxDivergence();
        d.step();
        float after = d.maxDivergence();
        need(after < before / 2, "a step takes out most of the divergence: " + before + " -> " + after + " /s");
        for (int k = 0; k < 30; k++) {
            d.stir(480, 300, 300, 0, 40, 0.3f);
            d.step();
        }
        float rel = d.maxDivergence() * d.cell / d.maxSpeed();
        need(rel < 0.05f, "while stirred it stays nearly divergence-free (strokes don't bunch up): " + rel + " of the speed per cell");

        // Curl puts back swirl
        float w0 = swirled(0).vorticity(), w1 = swirled(100).vorticity();
        need(w1 > w0 * 1.2f, "Curl keeps more swirl: " + w0 + " without, " + w1 + " with");

        // Thickness: thick as honey slows sooner than thin as smoke
        AlcFluid thin = new AlcFluid(960, 600, 96), thick = new AlcFluid(960, 600, 96);
        thin.thickness = 0;
        thick.thickness = 80;
        thin.stir(480, 300, 300, 0, 40, 1);
        thick.stir(480, 300, 300, 0, 40, 1);
        for (int k = 0; k < 60; k++) {
            thin.step();
            thick.step();
        }
        need(thick.maxSpeed() < thin.maxSpeed() * 0.6f, "thick slows sooner: " + thin.maxSpeed() + " thin, " + thick.maxSpeed() + " thick");

        // the canvas edge is a wall; Off lets the fluid out
        AlcFluid e = new AlcFluid(960, 600, 96), o = new AlcFluid(960, 600, 96);
        e.edge = true;
        o.edge = false;
        float[] ve = new float[2], vo = new float[2];
        for (int k = 0; k < 20; k++) {
            e.stir(900, 300, 400, 0, 40, 0.5f);
            o.stir(900, 300, 400, 0, 40, 0.5f);
            e.step();
            o.step();
        }
        e.sample(959.5f, 300, ve);
        o.sample(959.5f, 300, vo);
        need(Math.abs(ve[0]) < 0.25f * Math.abs(vo[0]) && Math.abs(vo[0]) > 20,
                "at the canvas edge it turns along the wall (" + ve[0] + " px/s out), with Walls off it flows out (" + vo[0] + ")");

        // sampling off the canvas is safe and takes the nearest edge
        float[] q = new float[2];
        o.sample(-500, 9999, q);
        need(!Float.isNaN(q[0]) && !Float.isNaN(q[1]), "sampling off the canvas is safe");

        // a Canvas fluid stroke floats with it
        AlcFluid c = new AlcFluid(960, 600, 96);
        float[] xs = new float[40], ys = new float[40];
        for (int i = 0; i < 40; i++) {
            xs[i] = 400 + i * 4;
            ys[i] = 300;
        }
        AlcFlow.Params p = new AlcFlow.Params();
        p.source = AlcFlow.FLUID;
        p.fluid = c;
        p.flowTime = AlcFlow.NEVER;
        p.size = 400;
        p.w = 960;
        p.h = 600;
        p.edge = true;
        AlcFlow.State st = new AlcFlow.State(xs, ys, 40, p);
        double ms = 0;
        for (int k = 0; k < 30; k++) {
            c.stir(480, 300, 0, -200, 120, 0.5f);
            c.step();
            ms += AlcFluid.STEP_MS;
            AlcFlow.advance(st, p, ms);
        }
        need(st.dy[20] < -20 && Math.abs(st.dx[20]) < Math.abs(st.dy[20]), "a Canvas fluid stroke floats with the fluid: moved " + st.dx[20] + ", " + st.dy[20]);
        AlcFlow.Params none = new AlcFlow.Params();
        none.source = AlcFlow.FLUID;
        float[] v = new float[2];
        AlcFlow.velocity(none, 10, 10, 0, v);
        need(v[0] == 0 && v[1] == 0, "with no fluid yet, nothing moves");

        // Strength: a flowing stroke keeps the fluid swirling round it, until Flow time + Ease out
        AlcFluid gf = new AlcFluid(960, 600, 96);
        AlcFlow.Params gp = new AlcFlow.Params();
        gp.source = AlcFlow.FLUID;
        gp.strength = 100;
        gp.size = 120;
        gp.change = 30;
        gp.flowTime = 1;
        gp.easeOut = 1;
        gp.w = 960;
        gp.h = 600;
        gp.seed = 99;
        AlcFlow.State gs = new AlcFlow.State(xs, ys, 40, gp);
        double gt = 0;
        for (int k = 0; k < 60; k++) {
            gt += AlcFluid.STEP_MS;
            AlcFlow.gust(gs, gp, gf, gt);
            gf.step();
        }
        float gsp = gf.maxSpeed();
        need(gsp > 20 && gsp < 400, "Strength 100 keeps the fluid swirling round the stroke: " + gsp + " px/s after a second");
        for (int k = 0; k < 600; k++) {
            gt += AlcFluid.STEP_MS;
            AlcFlow.gust(gs, gp, gf, gt);
            gf.step();
        }
        need(gf.still(), "after Flow time + Ease out it pushes no more, and the fluid calms: " + gf.maxSpeed());
        AlcFluid g0 = new AlcFluid(960, 600, 96);
        gp.strength = 0;
        AlcFlow.gust(gs, gp, g0, 100);
        g0.step();
        need(g0.still() && g0.maxSpeed() == 0, "Strength 0 pushes nothing");

        // settled water is truly still: speeds fading for ever towards nothing become numbers so small that the
        // processor works on them many times slower, and every frame with fluid ink in it pays for that
        AlcFluid honey = new AlcFluid(960, 600, 96);
        honey.thickness = 100;
        honey.stir(480, 300, 300, 50, 60, 1f);
        for (int k = 0; k < 2400; k++) {
            honey.step();
        }
        need(tiny(honey) == 0 && honey.maxSpeed() == 0, "forty seconds on, thick water has settled: " + honey.maxSpeed() + " px/s, " + tiny(honey) + " numbers too small to be quick");
        honey.stir(480, 300, 300, 50, 60, 1f);
        honey.step();
        need(honey.maxSpeed() > 50, "and a stir sets it moving again: " + honey.maxSpeed() + " px/s");

        // Settings > Canvas Fluid
        int was = AlcFluid.quality();
        AlcFluid.setQuality(AlcFluid.FINE);
        need(AlcFluid.quality() == AlcFluid.FINE && AlcFluid.across() == 160, "Fine: 160 cells across");
        AlcFluid.setQuality(7);
        need(AlcFluid.quality() == AlcFluid.FINE, "an unknown quality is clamped");
        AlcFluid.setQuality(was);
        need(AlcFluid.byName("coarse") == AlcFluid.COARSE && AlcFluid.byName("Medium") == AlcFluid.MEDIUM && AlcFluid.byName("x") == -1, "qualities by name");

        System.out.println(fails == 0 ? "FLUID OK" : "FLUID FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
