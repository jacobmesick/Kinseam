package org.alchemy.core;

import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.util.Arrays;

/** Brush Lab Ripple: the skin of the canvas fluid. Ink pushed by the bass, the kick or the pen swings back to where the flow has it. */
public class RippleCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static final float[] AT = new float[2];

    static float right(AlcRipple r, float x, float y) {
        r.move(x, y, AT);
        return AT[0];
    }

    static AlcRipple sheet(float back, float rings, float spread) {
        AlcRipple r = new AlcRipple(1200, 800);
        r.settings(back, rings, spread);
        return r;
    }

    static AlcRipple.Mask disc(AlcRipple r) {
        return r.mask(Arrays.<Shape>asList(new Ellipse2D.Float(566, 366, 68, 68)));
    }

    /** a kick as the Brush Lab hears one, then quiet */
    static float[] kick(AlcRipple r, float amount, float seconds, float x) {
        AlcRipple.Mask m = disc(r);
        float[] seen = new float[(int) (seconds * 120)];
        float bump = 1;
        for (int i = 0; i < seen.length; i++) {
            r.push(m, amount * bump);
            r.step();
            bump *= (float) Math.exp(-7 * AlcRipple.STEP);
            seen[i] = right(r, x, 400);
        }
        return seen;
    }

    static float most(float[] a) {
        float m = 0;
        for (float v : a) {
            m = Math.max(m, v);
        }
        return m;
    }

    static float least(float[] a) {
        float m = 0;
        for (float v : a) {
            m = Math.min(m, v);
        }
        return m;
    }

    public static void main(String[] args) {
        // ---- the brush
        AlcRecipe fresh = new AlcRecipe();
        need(!AlcRecipe.ripples(fresh) && fresh.get("life.ripbass") == 0 && fresh.get("life.ripkick") == 0 && fresh.get("life.rippen") == 0, "a new brush makes no ripples, by music or pen");
        need(fresh.get("life.ripback") == 50 && fresh.get("life.riprings") == 75 && fresh.get("life.ripspread") == 300 && fresh.get("life.ripstir") == 5, "Return 50, Rings 75, Spread 300 and Stir 5 are ready");
        AlcRecipe r = AlcRecipe.parse("name = R\nlife.ripbass = -30\nlife.ripkick = 60\nlife.rippen = 40\nlife.ripback = 20\nlayer = dots\nwire = life.ripkick <- Pressure, straight, 0.5 .. 1.5, ink\n");
        need(r.get("life.ripbass") == -30 && r.get("life.ripkick") == 60 && r.get("life.rippen") == 40 && r.get("life.ripback") == 20 && AlcRecipe.ripples(r), "they are read, and pull (below 0) as well as push");
        need(AlcRecipe.parse(r.write()).write().equals(r.write()) && r.write().contains("life.ripback = 20") && !r.write().contains("life.ripspread"), "written and read back the same; what is at its default is left out");
        need(!AlcRecipe.parse("name = B\nlife.swell = 40\nlayer = dots\n").write().contains("rip"), "a saved brush that only breathes is written as before");
        need(!AlcRecipe.ripples(AlcRecipe.parse("name = P\nlife.rippen = 40\nlayer = dots\n")), "Ripple pen alone doesn't answer the music");
        need(AlcBrushLabWindow.lifeLabel(r).equals("Life: Ripple"), "the Lab's row: Life: Ripple");

        // ---- it pushes, swings back and settles
        AlcRipple s = sheet(50, 75, 300);
        need(!s.awake(), "a still sheet sleeps");
        float[] k = kick(s, 0.5f, 14, 680);
        need(most(k) > 15 && most(k) < 70, "a kick pushes the ink beside it away (" + most(k) + " px)");
        need(least(k) < -1, "it swings back past where it was (" + least(k) + " px)");
        need(k[k.length - 1] == 0 && !s.awake(), "then it is exactly where the flow has it, and the sheet sleeps");
        need(least(kick(sheet(50, 75, 300), -0.5f, 0.4f, 680)) < -15, "below 0 it pulls the ink in");
        need(Math.abs(right(sheet(50, 75, 300), 680, 400)) == 0, "no kick, no move");

        // ---- the settings do what they say
        float[] honey = kick(sheet(50, 0, 300), 0.5f, 6, 680), water = kick(sheet(50, 100, 300), 0.5f, 6, 680);
        need(least(water) < least(honey) * 2 - 1, "Rings 0 oozes back, Rings 100 rings (" + least(honey) + ", " + least(water) + ")");
        int slow = last(kick(sheet(5, 40, 300), 0.5f, 8, 680)), quick = last(kick(sheet(95, 40, 300), 0.5f, 8, 680));
        need(slow > quick * 1.5, "a low Return drifts home, a high one snaps back (" + slow + ", " + quick + " steps)");
        need(most(kick(sheet(50, 75, 600), 0.5f, 3, 950)) > 2 * most(kick(sheet(50, 75, 100), 0.5f, 3, 950)), "Spread carries the wave further");

        // ---- never a fold: lines side by side stay side by side at the hardest push
        AlcRipple hard = sheet(5, 100, 300);
        AlcRipple.Mask m = disc(hard);
        float tightest = 99, far = 0;
        for (int i = 0; i < 600; i++) {
            hard.push(m, 1);
            hard.step();
            for (int x = 300; x < 900; x += 4) {
                float a = right(hard, x, 400), b = right(hard, x + 4, 400);
                tightest = Math.min(tightest, 4 + b - a);
                far = Math.max(far, Math.abs(a));
            }
        }
        need(tightest > 0, "at 100 and held, no point passes its neighbour (tightest " + tightest + " of 4 px)");
        need(far <= AlcRipple.MOST, "nothing moves more than " + AlcRipple.MOST + " px (" + far + ")");

        System.out.println("     the limiter at 25, 50, 100: " + beat(0.25f) + " " + beat(0.5f) + " " + beat(1));
        need(beat(0.25f) > 0.99f, "a gentle push isn't held back at all");

        // ---- real music: a bass that never stops must not hold the water up, and every beat must show
        float[] w = song(125, 0.5f, false);
        need(Math.abs(w[0]) < 5 && w[1] > 25, "steady bass at 125 bpm: the ink sits at " + w[0] + " px and swings " + w[1] + " px a beat");
        float[] full = song(125, 1, false);
        need(full[1] > 1.3f * w[1] && Math.abs(full[0]) < 8, "at 100 it swings further (" + full[1] + " px), and still comes home (" + full[0] + ")");
        float[] after = song(125, 0.5f, true);
        need(after[1] > 0.7f * w[1], "a scribble far away doesn't silence the rest: " + after[1] + " px a beat");

        // ---- the pen
        AlcRipple pen = sheet(50, 75, 300);
        for (int i = 0; i < 40; i++) {
            pen.drop(400 + i * 5, 400, 0.5f * 5);
            pen.step();
        }
        pen.move(500, 440, AT);
        need(AT[1] > 3 && AT[1] < AlcRipple.MOST, "a pen drawn past pushes the ink off to its side (" + AT[1] + " px)");
        for (int i = 0; i < 1200; i++) {
            pen.step();
        }
        need(!pen.awake(), "and it settles");
        for (int i = 0; i < 40; i++) {
            pen.drop(i * 30, 0, 20);
            pen.drop(0, i * 20, 20);
            pen.drop(1200, 800 - i * 20, 20);
            pen.step();
        }
        for (int i = 0; i < 2400; i++) {
            pen.step();
        }
        need(!pen.awake(), "drawing right along the canvas edge settles too");
        pen.drop(Float.NaN, 400, 1);
        pen.drop(-500, 9000, 1);
        pen.step();
        pen.move(Float.NaN, 10, AT);
        need(AT[0] == 0 && AT[1] == 0, "a place that isn't one, or off the canvas, is harmless");
        need(sheet(50, 75, 300).mask(Arrays.<Shape>asList(new Line2D.Float(-900, -900, -800, -900))) == null, "a stroke off the canvas pushes nothing");

        boolean safe = true;
        try {
            AlcRipple small = new AlcRipple(400, 300);
            small.push(disc(sheet(50, 75, 300)), 1);
            small.step();
            safe = !small.awake();
        } catch (RuntimeException e) {
            safe = false;
        }
        need(safe, "a push made for another canvas size is left out");

        // ---- a big canvas costs little
        AlcRipple big = new AlcRipple(3840, 2160);
        big.settings(50, 100, 600);
        AlcRipple.Mask bm = big.mask(Arrays.<Shape>asList(new Ellipse2D.Float(1800, 900, 300, 300)));
        long t = 0;
        for (int i = 0; i < 900; i++) {
            big.push(bm, 0.5f);
            if (i == 300) {
                t = System.nanoTime();
            }
            big.step();
        }
        double ms = (System.nanoTime() - t) / 600e6;
        need(ms < 1.5, String.format("a 4K canvas: %.3f ms a step", ms));
        need(Math.abs(right(big, 2150, 1050)) <= AlcRipple.MOST, "and it stays steady at the fastest Spread");

        // ---- as a node
        AlcNodes.Type b = AlcNodes.get("brush");
        int found = 0;
        for (AlcNodes.Setting x : b.settings) {
            found += x.key.startsWith("life.rip") ? 1 : 0;
        }
        need(found == 7, "the Brush node has all seven under Over time (" + found + ")");
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }

    /** ink beside a stone through 6 s of kicks over a bass that never stops: {where it sits, how far it swings a beat} (scribble: hard pen circles first, far away) */
    static float[] song(int bpm, float amount, boolean scribble) {
        AlcRipple r = sheet(50, 75, 300);
        AlcRipple.Mask m = disc(r);
        AlcRipple.Beat b = new AlcRipple.Beat();
        if (scribble) {
            for (int i = 0; i < 90; i++) {
                r.drop(1050 + 24 * (float) Math.cos(i / 3.0), 650 + 24 * (float) Math.sin(i / 3.0), 8);
                r.step();
            }
        }
        int beat = 7200 / bpm, from = scribble ? 60 : 240, n = 0, beats = 0;
        float bump = 0, bass = 0, lo = 999, hi = -999, sum = 0, swing = 0;
        for (int i = 0; i < from + 480; i++) {
            bump = i % beat == 0 ? 1 : bump * (float) Math.exp(-7 * AlcRipple.STEP);
            bass += (0.2f + 0.4f * (float) Math.exp(-(i % beat) / 14.0) - bass) * 0.14f;
            b.hear(AlcRipple.STEP, bass, bump);
            r.push(m, amount * (b.bass() + b.kick()));
            r.step();
            if (i >= from) {
                float at = right(r, 680, 400);
                sum += at;
                n++;
                lo = Math.min(lo, at);
                hi = Math.max(hi, at);
                if ((i - from) % beat == beat - 1) {
                    swing += hi - lo;
                    beats++;
                    lo = 999;
                    hi = -999;
                }
            }
        }
        return new float[]{sum / n, swing / beats};
    }

    /** the least the limiter let through, a kick each half second */
    static float beat(float amount) {
        AlcRipple r = sheet(50, 75, 300);
        AlcRipple.Mask m = disc(r);
        float bump = 0, least = 1;
        for (int i = 0; i < 960; i++) {
            bump = i % 60 == 0 ? 1 : bump * (float) Math.exp(-7 * AlcRipple.STEP);
            r.push(m, amount * bump);
            r.step();
            least = Math.min(least, r.held());
        }
        return least;
    }

    /** the last step it is still off its place by half a pixel */
    static int last(float[] a) {
        for (int i = a.length - 1; i >= 0; i--) {
            if (Math.abs(a[i]) > 0.5f) {
                return i;
            }
        }
        return 0;
    }
}
