package org.alchemy.core;

/** Path shapers (Brush Lab's path options): grid, route, scrawl, scope, comb and glitch, each n points in, n out. */
public class PathShapeCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static float[] xs(int n) {
        float[] x = new float[n];
        for (int i = 0; i < n; i++) {
            x[i] = 100 + i * 4;
        }
        return x;
    }

    static float[] ys(int n) {
        float[] y = new float[n];
        for (int i = 0; i < n; i++) {
            y[i] = 300 + 60 * (float) Math.sin(i / 20.0);   // a 400 px wave
        }
        return y;
    }

    /** the angles (degrees, 0..180) of the path's runs longer than 1.5 px (a corner's bevel is under 1) */
    static java.util.Set<Integer> angles(float[] x, float[] y, int n) {
        java.util.Set<Integer> out = new java.util.TreeSet<Integer>();
        for (int i = 1; i < n; i++) {
            double dx = x[i] - x[i - 1], dy = y[i] - y[i - 1];
            if (Math.hypot(dx, dy) > 1.5) {
                int a = (int) Math.round(Math.toDegrees(Math.atan2(dy, dx)));
                out.add(((a % 180) + 180) % 180);
            }
        }
        return out;
    }

    public static void main(String[] args) {
        int n = 101;
        // grid
        float[] x = xs(n), y = ys(n);
        AlcPathShape.snap(x, y, n, 20);
        boolean on = true;
        for (int i = 0; i < n; i++) {
            on &= Math.abs(x[i] / 20 - Math.round(x[i] / 20)) < 1e-4 && Math.abs(y[i] / 20 - Math.round(y[i] / 20)) < 1e-4;
        }
        need(on, "Grid 20: every point on the grid");
        // route 90 and 45
        float[][] r = AlcPathShape.route(xs(n), ys(n), n, "90", 24);
        need(r[0].length == n, "Route keeps n points");
        java.util.Set<Integer> a90 = angles(r[0], r[1], n);
        need(a90.size() <= 2 && a90.contains(0) && a90.contains(90), "Route 90: only across and up and down runs " + a90);
        need(Math.abs(r[0][0] - 100) < 0.01 && Math.abs(r[0][n - 1] - 500) < 0.01 && Math.abs(r[1][n - 1] - ys(n)[n - 1]) < 0.01,
                "and the ends stay where you put them");
        float[][] r45 = AlcPathShape.route(xs(n), ys(n), n, "45", 24);
        boolean only45 = true;
        for (int g : angles(r45[0], r45[1], n)) {
            only45 &= g % 45 <= 1 || g % 45 >= 44;
        }
        need(only45 && angles(r45[0], r45[1], n).size() >= 2, "Route 45: runs at 0, 45, 90 or 135 degrees " + angles(r45[0], r45[1], n));
        float[][] free = AlcPathShape.route(xs(n), ys(n), n, "free", 24);
        need(free[0][37] == xs(n)[37] && free[1][37] == ys(n)[37], "Route free: the path as drawn");
        // scrawl: loops, the ends still
        x = xs(n);
        y = ys(n);
        AlcPathShape.scrawl(x, y, n, 15, 3);
        int back = 0;
        for (int i = 1; i < n; i++) {
            back += x[i] < x[i - 1] ? 1 : 0;
        }
        need(back > 10, "Scrawl: loops (the path runs back " + back + " times)");
        need(x[0] == 100 && x[n - 1] == 500, "and the ends stay put");
        // scope: the waveform across the path
        float[] wave = new float[512];
        for (int i = 0; i < 512; i++) {
            wave[i] = (float) Math.sin(i / 512.0 * Math.PI * 8);
        }
        float[] off = AlcPathShape.scope(n, wave, 30);
        float max = 0;
        for (float o : off) {
            max = Math.max(max, Math.abs(o));
        }
        need(max > 25 && max <= 30 && off[0] == 0 && off[n - 1] == 0, "Scope 30: the waveform up to 30 px across, the ends still (" + max + ")");
        need(AlcPathShape.scope(n, new float[512], 30)[50] == 0, "silence: no push");
        // comb: teeth, high where the band is loud
        float[] bands = new float[10];
        bands[2] = 1;
        float[] co = AlcPathShape.comb(xs(n), new float[n], n, bands, 40);
        float lowTeeth = 0, rest = 0;
        for (int i = 0; i < n; i++) {
            float f = i / (float) (n - 1);
            if (f >= 0.2f && f < 0.3f) {
                lowTeeth = Math.max(lowTeeth, Math.abs(co[i]));
            } else {
                rest = Math.max(rest, Math.abs(co[i]));
            }
        }
        need(lowTeeth > 30 && rest == 0, "Comb: teeth where the band is loud (" + lowTeeth + ", elsewhere " + rest + ")");
        // glitch: some slices shifted, new ones on each kick, the same for the same kick
        float[] g1 = AlcPathShape.glitch(xs(n), ys(n), n, 40, 30, 9, 1), g1b = AlcPathShape.glitch(xs(n), ys(n), n, 40, 30, 9, 1);
        float[] g2 = AlcPathShape.glitch(xs(n), ys(n), n, 40, 30, 9, 2);
        int moved = 0, differ = 0;
        boolean same = true;
        for (int i = 0; i < n; i++) {
            moved += g1[i] != 0 ? 1 : 0;
            differ += g1[i] != g2[i] ? 1 : 0;
            same &= g1[i] == g1b[i];
        }
        need(moved > 5 && moved < n * 0.8, "Glitch 40: some slices shifted (" + moved + " of " + n + " points)");
        need(same && differ > 5, "new slices on the next kick, the same for the same kick");
        // across: pushes along the normal
        x = xs(n);
        y = new float[n];
        java.util.Arrays.fill(y, 300);
        float[] push = new float[n];
        java.util.Arrays.fill(push, 10);
        AlcPathShape.across(x, y, n, push);
        need(Math.abs(y[50] - 310) < 0.01, "a push across a straight stroke moves it sideways (" + y[50] + ")");

        // the recipe keys: only written when set
        AlcRecipe plain = AlcRecipe.parse("name = T\nlayer = ribbon\n");
        need(!plain.write().contains("path.route") && !plain.write().contains("path.grid"), "a brush without path shapers writes as before");
        AlcRecipe rr = AlcRecipe.parse("name = T\npath.route = 45\npath.grid = 12\npath.scope = 30\npath.glitch = 20\npath.slice = 50\nlayer = ribbon\n");
        need("45".equals(rr.route) && rr.get("path.grid") == 12 && rr.get("path.scope") == 30 && rr.get("path.glitch") == 20 && rr.get("path.slice") == 50,
                "the recipe reads the path shapers");
        need(AlcRecipe.parse(rr.write()).write().equals(rr.write()), "and writes them back the same");
        need("free".equals(AlcRecipe.parse("name = T\npath.route = 30\n").route), "an unknown route reads as free");
        String[][] ex = {{"Circuit Run", "90"}, {"Scrawl Pen", "free"}, {"Oscilloscope Line", "free"}, {"Comb Edge", "free"}, {"Glitch Line", "free"},
            {"Diagonal Trace", "45"}};
        for (String[] e : ex) {
            AlcRecipe b = AlcRecipes.get(e[0]);
            need(b != null && e[1].equals(b.route) && AlcRecipe.parse(b.write()).write().equals(b.write()), "the " + e[0] + " example (route " + e[1] + ")");
        }
        need(!AlcCostProbe.pathCauses(AlcRecipes.get("Oscilloscope Line")).isEmpty(), "Brush Cost lists a path that moves with the music");
        need(AlcCostProbe.pathCauses(AlcRecipes.get("Circuit Run")).isEmpty(), "and not a still one");
        System.out.println(fails == 0 ? "PATH SHAPE OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
