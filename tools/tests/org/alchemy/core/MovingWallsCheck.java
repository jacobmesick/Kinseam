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

        if (fails > 0) {
            System.out.println("MOVINGWALLS FAILED: " + fails);
            System.exit(1);
        }
        System.out.println("MOVINGWALLS OK");
    }
}
