package org.alchemy.core;

import java.awt.Color;

/** Brush Lab Ghosts (life.split...): two coloured copies of each shape pull apart with the music. */
public class GhostCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    public static void main(String[] args) {
        // ---- the recipe
        AlcRecipe fresh = new AlcRecipe();
        need(!AlcRecipe.ghosts(fresh) && fresh.ghostPitch, "a new brush has no ghosts; Pitch is on");
        need(fresh.write().indexOf("life.") < 0, "and writes no Life lines");
        AlcRecipe r = AlcRecipe.parse("name = Ghost Ink\nlife.split = 40\nlife.snap = 70\nlife.turn = 0\nlife.fringe = 80\nlife.ghostpitch = off\nlayer = shape\n");
        need(r.get("life.split") == 40 && r.get("life.snap") == 70 && r.get("life.turn") == 0 && r.get("life.fringe") == 80 && !r.ghostPitch
                && AlcRecipe.ghosts(r), "Split, Snap, Turn, Fringe and Pitch read; it has ghosts");
        need(AlcRecipe.parse(r.write()).write().equals(r.write()) && r.copy().write().equals(r.write()), "a Ghosts brush round-trips and copies whole");
        need(new AlcRecipe().get("life.snap") == 50 && new AlcRecipe().get("life.turn") == 20 && new AlcRecipe().get("life.fringe") == 60,
                "defaults as the Chromatic Aberration affect's: Snap 50, Turn 20, Fringe 60");
        need(AlcBrushLabWindow.lifeLabel(r).equals("Life: Ghosts"), "the Lab's row: Life: Ghosts");

        // ---- the maths (the affect's)
        AlcGhosts g = new AlcGhosts();
        g.hear(0, 0, 5, 0, 0);
        for (int i = 0; i < 60; i++) {
            g.hear(1 / 30f, 0, 5, 0, 0);
        }
        need(Math.abs(g.distance(40, 50) - 40 * 0.15f) < 0.01f, "in silence the copies sit Split x 0.15 apart: " + g.distance(40, 50));
        for (int i = 0; i < 60; i++) {
            g.hear(1 / 30f, 1, 5, 0, 0);
        }
        need(Math.abs(g.distance(40, 0) - 40 * 1.15f) < 0.5f, "at full level, Split x 1.15: " + g.distance(40, 0));
        float before = g.distance(0, 100);
        g.hear(1 / 30f, 1, 6, 0, 0);
        float hit = g.distance(0, 100);
        for (int i = 0; i < 30; i++) {
            g.hear(1 / 30f, 1, 6, 0, 0);
        }
        need(before < 0.01f && Math.abs(hit - 60 * (float) Math.exp(-8 / 30f)) < 1f && g.distance(0, 100) < 1f,
                "a snare kicks them Snap x 0.6 further, and it settles: " + hit + " then " + g.distance(0, 100));
        need(Math.abs(AlcGhosts.turn(0, 1, 100) - 1.5f) < 1e-5 && AlcGhosts.turn(2, 1, 0) == 2, "Turn 100 turns 1.5 radians a second; Turn 0 doesn't");
        Color[] off = g.colours(false);
        need(off[0].equals(new Color(255, 30, 40)) && off[1].equals(new Color(0, 230, 255)), "Pitch off: red and cyan");
        for (int i = 0; i < 120; i++) {
            g.hear(1 / 30f, 1, 6, 0.9f, 0.25f);
        }
        Color[] on = g.colours(true);
        float h0 = Color.RGBtoHSB(on[0].getRed(), on[0].getGreen(), on[0].getBlue(), null)[0];
        float h1 = Color.RGBtoHSB(on[1].getRed(), on[1].getGreen(), on[1].getBlue(), null)[0];
        need(Math.abs(h0 - 0.25f) < 0.03f && Math.abs(h1 - 0.75f) < 0.03f, "Pitch on: the hue follows the pitch, the other copy opposite (" + h0 + ", " + h1 + ")");
        need(AlcGhosts.alpha(200, 60) == 120 && AlcGhosts.alpha(1, 5) == 1 && AlcGhosts.alpha(0, 60) == 0, "a copy is Fringe % of its shape's own alpha now (gone with it)");
        need(AlcCostProbe.ghostCause(r) != null && AlcCostProbe.ghostCause(fresh) == null, "Brush Cost names Ghosts");
        System.out.println(fails == 0 ? "GHOST OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
