package org.alchemy.core;

import java.awt.geom.Rectangle2D;

/**
 * Moving walls: the wall map measures how fast its walls move (AlcWalls.end(dt), speed, velocity),
 * and moving walls push the canvas fluid and flowing strokes.
 */
public class MovingWallsCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static final int W = 960, H = 600;
    static final double DT = 1 / 60.0;

    static void rect(AlcWalls w, float x, float y, float rw, float rh, boolean fresh) {
        w.begin();
        w.fill(new Rectangle2D.Float(x, y, rw, rh));
        if (fresh) {
            w.end();
        } else {
            w.end(DT);
        }
    }

    static final double STEP = AlcFluid.STEP_MS / 1000;

    /** a rock (a filled circle r 40) at x, built as a moving wall */
    static void rock(AlcWalls w, float x, boolean fresh) {
        w.begin();
        w.fill(new java.awt.geom.Ellipse2D.Float(x - 40, 260, 80, 80));
        if (fresh) {
            w.end();
        } else {
            w.end(STEP);
        }
    }

    static AlcFluid water() {
        AlcFluid f = new AlcFluid(W, H, 96);
        f.curl = 0;
        f.thickness = 0;
        return f;
    }

    static void fluid() {
        // still walls, still water
        AlcFluid f = water();
        AlcWalls w = new AlcWalls(W, H, 96);
        rock(w, 300, true);
        for (int k = 0; k < 60; k++) {
            rock(w, 300, false);
            f.setWalls(w, 1);
            f.step();
        }
        need(f.maxSpeed() < 0.01f, "still walls leave still water still: " + f.maxSpeed());

        // a rock moving right pushes the water ahead and swirls it behind
        float[] push = new float[2];
        float[] got = new float[2];
        for (int run = 0; run < 2; run++) {
            AlcFluid g = water();
            AlcWalls r = new AlcWalls(W, H, 96);
            float x = 300;
            rock(r, x, true);
            for (int k = 0; k < 30; k++) {
                x += 4;
                rock(r, x, false);
                g.setWalls(r, run == 0 ? 1 : 0);
                g.step();
            }
            float[] v = new float[2];
            g.sample(x + 60, 300, v);
            got[run] = v[0];
            push[run] = g.vorticity();
            if (run == 1) {
                need(g.maxSpeed() < 0.01f, "Push 0: a moving rock pushes nothing: " + g.maxSpeed());
            }
        }
        need(got[0] > 20, "a rock moving right sets the water ahead moving right: " + got[0] + " px/s");
        need(push[0] > 1, "and leaves a swirl: " + push[0]);

        // a swelling box pushes its water inward
        AlcFluid b = water();
        AlcWalls bw = new AlcWalls(W, H, 96);
        for (int k = 0; k <= 20; k++) {
            bw.begin();
            bw.line(new Rectangle2D.Float(300, 200, 360, 240), 2 + k * 1.5f);
            if (k == 0) {
                bw.end();
            } else {
                bw.end(STEP);
            }
            b.setWalls(bw, 1);
            b.step();
        }
        float[] in = new float[2];
        b.sample(300 + 16 + 10, 320, in);
        need(in[0] > 5, "a box whose walls swell pushes its water inward from the left wall: " + in[0] + " px/s");

        // a box pulsing in and out sloshes its water, it doesn't squeeze it into the middle (push
        // and pull alike, each side of a thin line its own face), whichever way round the box is
        breathe(new Rectangle2D.Float(384, 160, 512, 520), new float[]{500, 780, 640, 640}, new float[]{400, 400, 300, 500});
        breathe(new Rectangle2D.Float(384, 140, 520, 512), new float[]{504, 784, 644, 644}, new float[]{396, 396, 256, 536});
    }

    static void breathe(Rectangle2D.Float box, float[] px, float[] py) {
        int w = 1280, h = 800;
        AlcFluid f = new AlcFluid(w, h, 96);
        f.curl = 60;
        f.thickness = 5;
        AlcWalls walls = new AlcWalls(w, h, 96);
        float[] x0 = px.clone(), y0 = py.clone(), v = new float[2];
        for (int k = 0; k < 360; k++) {   // 6 s, 12 beats at 120 bpm
            double ph = (k * STEP * 2) % 1.0;
            float width = (float) (20 * (1 + 2 * (0.5 - 0.5 * Math.cos(2 * Math.PI * ph))));
            walls.begin();
            walls.line(box, width);
            if (k == 0) {
                walls.end();
            } else {
                walls.end(STEP);
            }
            f.setWalls(walls, 1);
            f.step();
            for (int i = 0; i < px.length; i++) {
                f.sample(px[i], py[i], v);
                px[i] += v[0] * STEP;
                py[i] += v[1] * STEP;
            }
        }
        float worst = 0;
        for (int i = 0; i < px.length; i++) {
            worst = Math.max(worst, (float) Math.hypot(px[i] - x0[i], py[i] - y0[i]));
        }
        need(worst < 25, "a box " + (int) box.width + "x" + (int) box.height + " pulsing 12 beats leaves its water about where it was: "
                + "drifted at most " + worst + " px");
    }

    static AlcFlow.Params rise(AlcWalls w, float push) {
        AlcFlow.Params p = new AlcFlow.Params();
        p.source = AlcFlow.RISE;
        p.strength = 0;
        p.size = 400;   // far to wander (1.5 sizes), so the walls are what stop it
        p.detail = 1;
        p.flowTime = AlcFlow.NEVER;
        p.w = W;
        p.h = H;
        p.edge = true;
        p.walls = w;
        p.push = push;
        p.seed = 3;
        return p;
    }

    static void bar(AlcWalls w, float top, boolean fresh) {
        w.begin();
        w.fill(new Rectangle2D.Float(300, top, 360, 30));
        if (fresh) {
            w.end();
        } else {
            w.end(STEP);
        }
    }

    static void strokes() {
        // a bar moving down 6 px a frame onto points: pushed ahead, never inside it
        float[] far = new float[2];
        for (int run = 0; run < 2; run++) {
            AlcWalls w = new AlcWalls(W, H, 96);
            float top = 100;
            bar(w, top, true);
            float[] xs = {470, 480, 490}, ys = {200, 200, 200};
            AlcFlow.Params p = rise(w, run == 0 ? 1 : 0);
            AlcFlow.State s = new AlcFlow.State(xs, ys, 3, p);
            boolean inside = false;
            for (int k = 1; k <= 40; k++) {
                if (k <= 20) {
                    top += 6;   // 360 px/s for 20 frames, then it stops
                }
                bar(w, top, false);
                AlcFlow.advance(s, p, k * AlcFluid.STEP_MS);
                float y = s.by[1] + s.dy[1];
                inside |= y < top + 30 - w.cell / 2;
            }
            far[run] = s.by[1] + s.dy[1] - (top + 30);
            need(!inside, "push " + run + ": a point ahead of an advancing wall never ends inside it");
            if (run == 0) {
                need(s.dy[1] > 60, "push 1: it is swept down ahead of the wall: " + s.dy[1] + " px");
            }
        }
        need(far[0] > far[1] + 30, "push 1 throws it on after the wall stops; push 0 only keeps it out: "
                + far[0] + " vs " + far[1] + " px ahead");

        // Motion's carry: the walls are asked at the place the stroke is drawn
        AlcWalls w = new AlcWalls(W, H, 96);
        w.begin();
        w.fill(new Rectangle2D.Float(100, 100, 800, 40));
        w.end();
        AlcFlow.Params p = rise(w, 1);
        p.strength = 100;
        p.carry = java.awt.geom.AffineTransform.getTranslateInstance(450, 0);
        float[] xs = {110, 120, 130}, ys = {300, 300, 300};
        AlcFlow.State s = new AlcFlow.State(xs, ys, 3, p);
        // (measured once it has stopped, before its waver slides it along the wall and round the end)
        AlcFlow.advance(s, p, 2600);
        float y = s.by[1] + s.dy[1];
        need(y > 140 - 2 && y < 140 + 15, "a carried stroke rises to the wall at its drawn place and stops under it: y " + y);
    }

    static void gap() {
        AlcWalls w = new AlcWalls(W, H, 96);
        w.begin();
        w.fill(new Rectangle2D.Float(300, 100, 360, 40));
        w.end();
        float[] stop = new float[3];
        float[][] gi = {{20, 5}, {0, 0}, {-5, 5}};
        for (int k = 0; k < 3; k++) {
            AlcFlow.Params p = rise(w, 1);
            p.strength = 100;
            p.gap = gi[k][0];
            p.inkHalf = gi[k][1];
            float[] xs = {470, 480, 490}, ys = {300, 300, 300};
            AlcFlow.State s = new AlcFlow.State(xs, ys, 3, p);
            AlcFlow.advance(s, p, 1800);
            stop[k] = s.by[1] + s.dy[1] - 140;
        }
        need(Math.abs(stop[0] - 25) <= w.cell / 2, "gap 20 + ink 5: it stops 25 px from the wall: " + stop[0]);
        need(Math.abs(stop[1]) <= w.cell / 2, "gap 0, no ink: it stops at the wall: " + stop[1]);
        need(Math.abs(stop[2]) <= w.cell / 2, "gap -5 + ink 5: the ink's edge overlaps by its half width, the line sits on the wall: " + stop[2]);

        // the canvas edge too
        AlcFlow.Params p = rise(null, 1);
        p.strength = 100;
        p.gap = 20;
        p.inkHalf = 5;
        float[] xs = {470, 480, 490}, ys = {300, 300, 300};
        AlcFlow.State s = new AlcFlow.State(xs, ys, 3, p);
        AlcFlow.advance(s, p, 6000);
        float y = s.by[1] + s.dy[1];
        need(Math.abs(y - 25) < 1, "gap 20 + ink 5 keeps it 25 px inside the canvas edge: y " + y);
    }

    public static void main(String[] a) {
        // ---- still walls read no speed
        AlcWalls w = new AlcWalls(W, H, 96);
        rect(w, 400, 250, 100, 80, true);
        rect(w, 400, 250, 100, 80, false);
        need(!w.moving(), "a still rebuild is not moving");
        need(w.speed(395, 290) == 0 && w.speed(505, 290) == 0, "a still rebuild reads no speed");

        // ---- moved 4 px right in 1/60 s: 240 px/s
        rect(w, 404, 250, 100, 80, false);
        float ahead = w.speed(510, 290), behind = w.speed(395, 290), top = w.speed(450, 245);
        System.out.println("     ahead " + ahead + " behind " + behind + " top " + top);
        need(w.moving(), "a moved rect is moving");
        need(ahead >= 180 && ahead <= 300, "the leading face pushes into the water at about 240 px/s");
        need(behind <= -180 && behind >= -300, "the trailing face retreats at about 240 px/s");
        need(Math.abs(top) <= 40, "the top face, moving along itself, reads about 0");
        float[] v = new float[2];
        w.velocity(510, 290, v);
        need(v[0] > 150 && Math.abs(v[1]) < 60, "the velocity ahead points right");
        need(w.speed(200, 100) == 0, "far from any wall there's no speed");
        AlcWalls st = new AlcWalls(W, H, 96);
        rect(st, 400, 250, 100, 80, true);
        rect(st, 404, 250, 100, 80, false);
        st.settle();
        need(!st.moving() && st.speed(510, 290) == 0, "settle(): walls that stopped moving read no speed");
        need(st.distance(504 + 6, 290) > 0 && st.distance(404 + 50, 290) < 0, "and keep their place");

        // ---- a slow drift reads steadily (sub-cell), not 0, 0, 0 then a jump
        AlcWalls d = new AlcWalls(W, H, 96);
        rect(d, 400, 250, 100, 80, true);
        boolean steady = true;
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i <= 24; i++) {
            float x = 400 + i * 0.5f;
            rect(d, x, 250, 100, 80, false);
            float s = d.speed(x + 100 + 3, 290);
            sb.append(Math.round(s)).append(' ');
            steady &= s >= 15 && s <= 45;
        }
        System.out.println("     drift " + sb);
        need(steady, "a drift of 0.5 px a frame reads about 30 px/s every frame");

        // ---- a jump is a new wall, not a moving one
        AlcWalls j = new AlcWalls(W, H, 96);
        rect(j, 400, 250, 100, 80, true);
        rect(j, 600, 250, 100, 80, false);
        need(!j.moving(), "a 200 px jump is not moving");
        need(j.speed(705, 290) == 0 && j.speed(395, 290) == 0 && j.speed(505, 290) == 0,
                "a 200 px jump reads no speed");

        // ---- a fresh map (another size) has nothing to compare with
        AlcWalls f = new AlcWalls(W / 2, H / 2, 48);
        rect(f, 100, 100, 50, 50, false);
        need(!f.moving() && f.speed(152, 125) == 0, "a fresh map reads no speed");

        // ---- end() after a moving build: fresh, no speed
        rect(w, 408, 250, 100, 80, true);
        need(!w.moving() && w.speed(515, 290) == 0, "end() reads as a fresh map");

        fluid();
        strokes();
        gap();

        if (fails > 0) {
            System.out.println("MOVINGWALLS FAILED: " + fails);
            System.exit(1);
        }
        System.out.println("MOVINGWALLS OK");
    }
}
