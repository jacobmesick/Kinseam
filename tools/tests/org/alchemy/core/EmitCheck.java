package org.alchemy.core;

import java.awt.geom.GeneralPath;

/** Emit (Brush Lab's emit layer): particles thrown off a stroke, flying, fading and settling. */
public class EmitCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static float[] xs = new float[41], ys = new float[41];

    static {
        for (int i = 0; i < 41; i++) {
            xs[i] = 100 + i * 10;   // a 400 px stroke along y = 300
            ys[i] = 300;
        }
    }

    static AlcEmit.Params params(String aim) {
        AlcEmit.Params p = new AlcEmit.Params();
        p.aim = aim;
        p.speed = 200;
        p.fan = 20;
        p.drag = 0;
        p.life = 1000;
        return p;
    }

    static float meanY(AlcEmit.Swarm sw) {
        float m = 0;
        for (AlcEmit.P q : sw.live) {
            m += q.y / sw.live.size();
        }
        return m;
    }

    public static void main(String[] args) {
        // a burst: Amount particles, born on the stroke, flying out either side at about Speed
        AlcEmit.Swarm sw = new AlcEmit.Swarm(5);
        AlcEmit.Params out = params("out");
        AlcEmit.emit(sw, xs, ys, 41, 40, false, out);
        need(sw.live.size() == 40, "a burst of 40 throws 40 particles");
        boolean onStroke = true;
        for (AlcEmit.P q : sw.live) {
            onStroke &= q.y == 300 && q.x >= 100 && q.x <= 500;
        }
        need(onStroke, "they are born on the stroke");
        AlcEmit.step(sw, 0.25f, out);
        int above = 0, below = 0;
        float minD = 1e9f, maxD = 0;
        for (AlcEmit.P q : sw.live) {
            above += q.y < 300 ? 1 : 0;
            below += q.y > 300 ? 1 : 0;
            float d = Math.abs(q.y - 300);
            minD = Math.min(minD, d);
            maxD = Math.max(maxD, d);
        }
        need(above > 8 && below > 8 && above + below == 40, "Aim out: both sides of the stroke (" + above + " above, " + below + " below)");
        need(minD > 20 && maxD < 80, "at about Speed: 0.25 s at 100 .. 300 px/s, fanned (" + minD + " .. " + maxD + " px out)");
        // up
        AlcEmit.Swarm up = new AlcEmit.Swarm(5);
        AlcEmit.Params pu = params("up");
        AlcEmit.emit(up, xs, ys, 41, 30, false, pu);
        AlcEmit.step(up, 0.25f, pu);
        need(meanY(up) < 260, "Aim up: they rise (" + meanY(up) + ")");
        // gravity bends them down
        AlcEmit.Swarm fall = new AlcEmit.Swarm(5);
        AlcEmit.Params pg = params("up");
        pg.gravity = 100;
        AlcEmit.emit(fall, xs, ys, 41, 30, false, pg);
        for (int i = 0; i < 6; i++) {
            AlcEmit.step(fall, 0.1f, pg);
        }
        need(meanY(fall) > 300, "Gravity 100: thrown up, they come down (" + meanY(fall) + ")");
        // drag slows them
        AlcEmit.Swarm slow = new AlcEmit.Swarm(5);
        AlcEmit.Params pd = params("up");
        pd.drag = 100;
        AlcEmit.emit(slow, xs, ys, 41, 30, false, pd);
        AlcEmit.Swarm fast = new AlcEmit.Swarm(5);
        AlcEmit.emit(fast, xs, ys, 41, 30, false, pu);
        for (int i = 0; i < 5; i++) {
            AlcEmit.step(slow, 0.1f, pd);
            AlcEmit.step(fast, 0.1f, pu);
        }
        need(300 - meanY(slow) < (300 - meanY(fast)) * 0.5f, "Drag: they don't get as far (" + (300 - meanY(slow)) + " vs " + (300 - meanY(fast)) + " px)");
        // life ends them, settle keeps some
        AlcEmit.Swarm gone = new AlcEmit.Swarm(5);
        AlcEmit.emit(gone, xs, ys, 41, 50, false, out);
        for (int i = 0; i < 20; i++) {
            AlcEmit.step(gone, 0.1f, out);
        }
        need(gone.live.isEmpty() && gone.keptN == 0, "after their Life (1 s, at most 1.3) they are gone, none settled");
        AlcEmit.Params half = params("out");
        half.settle = 50;
        AlcEmit.Swarm some = new AlcEmit.Swarm(5);
        AlcEmit.emit(some, xs, ys, 41, 200, false, half);
        for (int i = 0; i < 20; i++) {
            AlcEmit.step(some, 0.1f, half);
        }
        need(some.live.isEmpty() && some.keptN > 70 && some.keptN < 130, "Settle 50: about half stay (" + some.keptN + " of 200)");
        AlcEmit.Params all = params("out");
        all.settle = 100;
        AlcEmit.Swarm every = new AlcEmit.Swarm(5);
        AlcEmit.emit(every, xs, ys, 41, 60, false, all);
        for (int i = 0; i < 20; i++) {
            AlcEmit.step(every, 0.1f, all);
        }
        need(every.keptN == 60, "Settle 100: all stay (" + every.keptN + ")");
        // the pen
        AlcEmit.Swarm pen = new AlcEmit.Swarm(5);
        AlcEmit.emit(pen, xs, ys, 41, 10, true, out);
        boolean atEnd = true;
        for (AlcEmit.P q : pen.live) {
            atEnd &= Math.abs(q.x - 500) < 0.01f;
        }
        need(atEnd, "Emit on drawing: from the pen (the stroke's last point)");
        // rate: 25 a second over 2 s in 0.03 s frames: 50
        AlcEmit.Swarm rate = new AlcEmit.Swarm(5);
        int got = 0;
        for (int i = 0; i < 66; i++) {
            got += AlcEmit.owed(rate, 25, 0.0303f);
        }
        need(Math.abs(got - 50) <= 1, "Rate 25 a second: 50 in 2 s (" + got + ")");
        // the caps
        AlcEmit.Swarm big = new AlcEmit.Swarm(5);
        for (int i = 0; i < 20; i++) {
            AlcEmit.emit(big, xs, ys, 41, 200, false, all);
        }
        need(big.live.size() == AlcEmit.LIVE_CAP, "at most " + AlcEmit.LIVE_CAP + " flying (" + big.live.size() + ")");
        for (int i = 0; i < 4; i++) {
            for (int k = 0; k < 20; k++) {
                AlcEmit.step(big, 0.1f, all);
            }
            AlcEmit.emit(big, xs, ys, 41, 1500, false, all);
        }
        need(big.keptN == AlcEmit.KEPT_CAP, "at most " + AlcEmit.KEPT_CAP + " settled (" + big.keptN + ")");
        // the same seed, the same flight
        AlcEmit.Swarm a = new AlcEmit.Swarm(11), b = new AlcEmit.Swarm(11);
        AlcEmit.Params sw2 = params("any");
        sw2.swirl = 60;
        AlcEmit.emit(a, xs, ys, 41, 30, false, sw2);
        AlcEmit.emit(b, xs, ys, 41, 30, false, sw2);
        for (int i = 0; i < 8; i++) {
            AlcEmit.step(a, 0.05f, sw2);
            AlcEmit.step(b, 0.05f, sw2);
        }
        boolean same = true;
        for (int i = 0; i < 30; i++) {
            same &= a.live.get(i).x == b.live.get(i).x && a.live.get(i).y == b.live.get(i).y;
        }
        need(same, "the same seed, the same flight");
        // marks
        GeneralPath g = new GeneralPath();
        AlcEmit.mark(g, "dots", null, 50, 50, 10, 0, 0, 0, 1);
        need(Math.abs(g.getBounds2D().getWidth() - 10) < 0.5, "a dot Size across");
        GeneralPath sp = new GeneralPath();
        AlcEmit.mark(sp, "sparks", null, 50, 50, 4, 0, 300, 0, 2);
        need(sp.getBounds2D().getWidth() > 20 && sp.getBounds2D().getHeight() < 4, "a spark streaks along its flight ("
                + sp.getBounds2D().getWidth() + " x " + sp.getBounds2D().getHeight() + ")");
        GeneralPath st = new GeneralPath();
        AlcEmit.mark(st, "stamps", AlcLab.circleUnit(), 50, 50, 12, 30, 0, 0, 1);
        need(Math.abs(st.getBounds2D().getWidth() - 12) < 0.5, "a stamp Size across");
        AlcEmit.P q = new AlcEmit.P();
        q.size = 10;
        AlcEmit.Params gr = params("out");
        gr.growth = 200;
        need(Math.abs(AlcEmit.size(q, gr, 1) - 30) < 0.01f, "Grow 200: three times the size at the end of its life");

        // the recipe keys
        AlcRecipe r = AlcRecipe.parse("name = T\nlayer = emit\nL1.emiton = hats\nL1.particle = sparks\nL1.aim = up\nL1.amount = 30\n"
                + "L1.gravity = -40\nL1.settle = 20\nL1.lifetime = 3000\n");
        AlcRecipe.Layer l = r.layers[0];
        need("emit".equals(l.type) && "hats".equals(l.emitOn) && "sparks".equals(l.particle) && "up".equals(l.aim)
                && r.get("L1.amount") == 30 && r.get("L1.gravity") == -40 && r.get("L1.settle") == 20 && r.get("L1.lifetime") == 3000,
                "the recipe reads an emit layer");
        need(AlcRecipe.parse(r.write()).write().equals(r.write()), "and writes it back the same");
        AlcRecipe odd = AlcRecipe.parse("name = T\nlayer = emit\nL1.emiton = moon\nL1.particle = fog\nL1.aim = left\n");
        need("kick".equals(odd.layers[0].emitOn) && "dots".equals(odd.layers[0].particle) && "out".equals(odd.layers[0].aim),
                "unknown choices read as kick, dots and out");
        need(AlcRecipe.emits(r), "emits() sees it");
        String[][] ex = {{"Spark Burst", "sparks"}, {"Glitter Fall", "dots"}, {"Smoke Trail", "puffs"}, {"Ink Bleed", "puffs"},
            {"Fairy Lights", "dots"}, {"Star Stamp", "stamps"}, {"Stipple", "dots"}};
        for (String[] e : ex) {
            AlcRecipe x = AlcRecipes.get(e[0]);
            boolean has = false;
            if (x != null) {
                for (AlcRecipe.Layer y : x.layers) {
                    has |= "emit".equals(y.type) && e[1].equals(y.particle);
                }
            }
            need(has && AlcRecipe.parse(x.write()).write().equals(x.write()), "the " + e[0] + " example emits " + e[1]);
        }
        need(!AlcCostProbe.emitCauses(AlcRecipes.get("Spark Burst")).isEmpty(), "Brush Cost lists an emit layer");
        System.out.println(fails == 0 ? "EMIT OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
