package org.alchemy.core;

import java.awt.geom.GeneralPath;
import java.util.List;

/** Grow (Brush Lab's grow layer): branches planned out of a stroke, revealed by a growth clock. */
public class GrowCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static float[][] line(int n) {
        float[] xs = new float[n], ys = new float[n];
        for (int i = 0; i < n; i++) {
            xs[i] = 100 + i * 10;
            ys[i] = 300;
        }
        return new float[][]{xs, ys};
    }

    static AlcGrow.Params params(String form, String toward) {
        AlcGrow.Params p = new AlcGrow.Params();
        p.form = form;
        p.toward = toward;
        p.seed = 42;
        return p;
    }

    static List<AlcGrow.Branch> plan(AlcGrow.Params p) {
        float[][] l = line(41);   // a 400 px stroke
        return AlcGrow.plan(l[0], l[1], 41, p);
    }

    static String sig(List<AlcGrow.Branch> bs) {
        StringBuilder b = new StringBuilder();
        for (AlcGrow.Branch x : bs) {
            b.append(x.n).append(',').append(Math.round(x.xs[x.n - 1])).append(',').append(Math.round(x.ys[x.n - 1])).append(';');
        }
        return b.toString();
    }

    public static void main(String[] args) {
        for (String f : AlcGrow.FORMS) {
            List<AlcGrow.Branch> a = plan(params(f, "out")), b = plan(params(f, "out"));
            need(!a.isEmpty() && sig(a).equals(sig(b)), f + ": a plan, the same every time for a seed (" + a.size() + " branches)");
            AlcGrow.Params q = params(f, "out");
            q.seed = 43;
            need(!sig(plan(q)).equals(sig(a)), f + ": another seed, another plan");
        }
        // seeds: more per 100 px, more branches from the stroke
        AlcGrow.Params few = params("roots", "out"), many = params("roots", "out");
        few.seeds = 1;
        many.seeds = 10;
        few.branches = many.branches = 0;
        need(plan(few).size() == 4 && plan(many).size() == 40, "Seeds per 100 px: 1 gives 4 on a 400 px stroke, 10 gives 40 ("
                + plan(few).size() + ", " + plan(many).size() + ")");
        // branches: levels
        AlcGrow.Params b0 = params("roots", "out"), b3 = params("roots", "out");
        b0.branches = 0;
        b3.branches = 3;
        int maxDepth = 0;
        for (AlcGrow.Branch x : plan(b3)) {
            maxDepth = Math.max(maxDepth, x.depth);
        }
        need(plan(b3).size() > plan(b0).size() && maxDepth >= 2 && maxDepth <= 3, "Branches 3 grows branches of branches (depth " + maxDepth + ")");
        // needles keep to the lattice
        AlcGrow.Params nd = params("needles", "out");
        nd.wander = 0;
        boolean lattice = true;
        for (AlcGrow.Branch x : plan(nd)) {
            if (x.depth == 0) {
                double a = Math.atan2(x.ys[x.n - 1] - x.ys[0], x.xs[x.n - 1] - x.xs[0]);
                double k = a / (Math.PI / 3);
                lattice &= Math.abs(k - Math.round(k)) < 0.02;
            }
        }
        need(lattice, "needles (Wander 0) point along the 60-degree lattice");
        // roots pulled down end lower than they start
        AlcGrow.Params down = params("roots", "down");
        down.branches = 0;
        boolean lower = true;
        for (AlcGrow.Branch x : plan(down)) {
            lower &= x.ys[x.n - 1] > x.ys[0] + 40;
        }
        need(lower, "roots with Toward down end well below where they start");
        // traces run only at multiples of 45 degrees
        boolean square = true;
        for (AlcGrow.Branch x : plan(params("traces", "out"))) {
            for (int i = 1; i < x.n; i++) {
                double a = Math.atan2(x.ys[i] - x.ys[i - 1], x.xs[i] - x.xs[i - 1]);
                double k = a / (Math.PI / 4);
                square &= Math.abs(k - Math.round(k)) < 0.01;
            }
            square &= x.node;
        }
        need(square, "traces run at 0, 45 and 90 degrees and end in a pad");
        // cracks: the seam stays near the stroke
        AlcGrow.Params cr = params("cracks", "out");
        cr.wander = 50;
        AlcGrow.Branch seam = plan(cr).get(0);
        boolean near = seam.len > 380;
        for (int i = 0; i < seam.n; i++) {
            near &= Math.abs(seam.ys[i] - 300) <= 1 + 0.5 * 14 + 0.01;
        }
        need(near, "cracks: the seam runs the stroke's length, jagged but close to it");
        // the cap
        AlcGrow.Params big = params("threads", "out");
        big.seeds = 20;
        big.branches = 4;
        big.length = 400;
        need(plan(big).size() <= AlcGrow.CAP, "a huge plan is capped at " + AlcGrow.CAP + " (" + plan(big).size() + ")");
        // threads seek another stroke and join it
        AlcGrow.Params th = params("threads", "down");
        th.branches = 0;
        th.wander = 10;
        th.length = 300;
        th.seek = 120;
        th.targets = 60;
        th.targetX = new float[60];
        th.targetY = new float[60];
        for (int i = 0; i < 60; i++) {
            th.targetX[i] = 50 + i * 10;
            th.targetY[i] = 420;
        }
        int joined = 0;
        List<AlcGrow.Branch> tp = plan(th);
        for (AlcGrow.Branch x : tp) {
            if (x.node && Math.abs(x.ys[x.n - 1] - 420) < 0.5f) {
                joined++;
            }
        }
        need(joined >= tp.size() * 3 / 4, "threads with Seek 120 reach a stroke 120 px below and join it with a node (" + joined + " of " + tp.size() + ")");
        // the clock reveals
        AlcGrow.Branch one = plan(params("roots", "out")).get(0);
        need(AlcGrow.grown(one, one.start) == 0 && AlcGrow.grown(one, one.start + 30) == 30 && AlcGrow.grown(one, 1e6f) == one.len,
                "the growth clock reveals a branch from its start, px for px, up to its length");
        GeneralPath g = new GeneralPath();
        need(!AlcGrow.outline(one, one.start, 85, g) && AlcGrow.outline(one, one.start + 40, 85, g), "nothing to draw before its start; an outline after");
        need(AlcGrow.half(one, 0, 85) == one.width / 2 && AlcGrow.half(one, one.len, 100) < one.width / 2 * 0.11f
                && AlcGrow.half(one, one.len, 0) == one.width / 2, "Fine 100 ends in a point, Fine 0 keeps its width");
        List<AlcGrow.Branch> all = plan(params("roots", "out"));
        float tot = AlcGrow.total(all);
        boolean done = true;
        for (AlcGrow.Branch x : all) {
            done &= AlcGrow.grown(x, tot) >= x.len - 0.01f;
        }
        need(done, "at total() everything is full grown");
        GeneralPath band = new GeneralPath();
        need(AlcGrow.band(one, 10, 30, 85, 1.6f, band) && !AlcGrow.band(one, 30, 10, 85, 1, new GeneralPath()), "the glow band: a stretch of a branch");
        // the recipe: a grow layer, its two choices and its settings, round-trip
        AlcRecipe r = AlcRecipe.parse("name = Hoarfrost\nlayer = grow\nL1.form = needles\nL1.toward = down\nL1.seeds = 7\nL1.length = 90\n"
                + "L1.branches = 3\nL1.glow = 60\nL1.speed = 0\n");
        AlcRecipe.Layer l1 = r.layers[0];
        need("grow".equals(l1.type) && "needles".equals(l1.form) && "down".equals(l1.toward) && r.get("L1.seeds") == 7
                && r.get("L1.length") == 90 && r.get("L1.glow") == 60 && r.get("L1.speed") == 0 && r.get("L1.width") == 3,
                "a grow layer reads its Form, Toward and settings (Width 3 by default)");
        need(AlcRecipe.parse(r.write()).write().equals(r.write()) && r.copy().write().equals(r.write()) && AlcRecipe.grows(r),
                "a grow brush round-trips and copies whole");
        AlcRecipe bad = AlcRecipe.parse("layer = grow\nL1.form = vines\nL1.toward = sideways\nL1.seeds = 99\n");
        need("roots".equals(bad.layers[0].form) && "out".equals(bad.layers[0].toward) && bad.get("L1.seeds") == 20,
                "an unknown Form or Toward reads as Roots, Out; numbers are clamped");
        need(!AlcRecipe.grows(AlcRecipe.parse("layer = ribbon\n")), "a brush with no grow layer doesn't grow");
        // the examples: one per Form, made only from Lab options
        String[][] ex = {{"Hoarfrost", "needles"}, {"Root System", "roots"}, {"Mycelium Net", "threads"}, {"Strike", "bolts"},
            {"Circuit", "traces"}, {"Gold Seam", "cracks"}};
        for (String[] e : ex) {
            AlcRecipe b = AlcRecipes.get(e[0]);
            boolean has = false;
            if (b != null) {
                for (AlcRecipe.Layer l : b.layers) {
                    has |= "grow".equals(l.type) && e[1].equals(l.form);
                }
            }
            need(has && AlcRecipe.parse(b.write()).write().equals(b.write()), "the " + e[0] + " example grows " + e[1]);
        }
        System.out.println(fails == 0 ? "GROW OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
