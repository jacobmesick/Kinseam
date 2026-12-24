/*
 * Kinseam - Wear: one shape wearing away (the Erode affect's, shared with Brush Lab's Wear).
 * It keeps the shape as drawn and rebuilds it worn, in STAGES steps: fills lose bites and their
 * edges wear in, lines break into dashes and thin. The maths is AlcErodeMath.
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.geom.GeneralPath;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public final class AlcWear implements AlcConstants {

    /** how many looks a shape has on its way out */
    public static final int STAGES = 16;
    /** past this many points a fill only fades (cutting it would cost too much) */
    public static final int MAX_POINTS = 3000;

    public final AlcShape shape;
    private GeneralPath original, lastSet;
    private final boolean line;
    private final float width;
    private final long seed;
    private float[] seeds;          // fills: the bites
    private boolean heavy;
    /** 0 as drawn .. 1 gone */
    public double age;
    private int stage;
    private long moved;

    public AlcWear(AlcShape s, long seed, long now) {
        shape = s;
        line = s.getStyle() == STYLE_STROKE;
        width = s.getLineWidth();
        this.seed = seed;
        rebase(s.getPath(), now);
    }

    /** the shape was reshaped by someone else (a brush still moving it): wear that from now on */
    public void follow(long now) {
        if (shape.getPath() != lastSet) {
            rebase(shape.getPath(), now);
        }
    }

    private void rebase(GeneralPath p, long now) {
        original = new GeneralPath(p);
        lastSet = p;
        moved = now;
        seeds = null;
        List<float[]> lines = AlcErodeMath.flatten(original);
        int pts = 0;
        for (float[] l : lines) {
            pts += l.length / 2;
        }
        heavy = pts > MAX_POINTS;
        if (!line && !heavy) {
            java.awt.Rectangle b = original.getBounds();
            float size = (float) Math.max(3, Math.min(40, Math.sqrt(b.getWidth() * b.getHeight()) / 6));
            Random r = new Random(seed);
            int n = 18 + Math.min(30, pts / 40);
            seeds = AlcErodeMath.mix(r, AlcErodeMath.seeds(r, lines, n, size), AlcErodeMath.pits(r, original, n / 3, size));
        }
        stage = -1;
    }

    /** age it dtMs further, for a life of lifeBars bars of barMs; a kick chips Chip % off */
    public void step(double dtMs, double barMs, double lifeBars, boolean kick, double chip) {
        age = AlcErodeMath.step(age, dtMs, barMs, lifeBars);
        if (kick) {
            age = AlcErodeMath.chip(age, chip);
        }
    }

    /** its opacity now, 0..1 (it fades over the last quarter) */
    public float fade() {
        return (float) AlcErodeMath.fade(age);
    }

    /** a new look is due (and it has been still a moment): true if it should be rebuilt now */
    public boolean due(long now) {
        return now - moved > 300 && AlcErodeMath.stage(age, STAGES) != stage;
    }

    /** rebuild its look for its age: Thin and Crumble 0..100 */
    public void build(double thin, double crumble) {
        stage = AlcErodeMath.stage(age, STAGES);
        double a = stage / (double) STAGES;
        GeneralPath p;
        if (line) {
            shape.setLineWidth((float) AlcErodeMath.width(width, a, thin));
            List<float[]> out = new ArrayList<float[]>();
            Random r = new Random(seed);
            for (float[] l : AlcErodeMath.flatten(original)) {
                out.addAll(AlcErodeMath.dash(l, r, a, crumble));
            }
            p = AlcErodeMath.toPath(out);
        } else if (heavy || seeds == null) {
            return;
        } else {
            p = AlcErodeMath.erode(original, seeds, a, crumble, AlcErodeMath.wear(a, thin));
        }
        shape.setPath(p);
        lastSet = shape.getPath();
    }

    /** back as drawn (the affect turned off) */
    public void restore() {
        if (shape.getPath() == lastSet) {
            shape.setPath(new GeneralPath(original));
        }
        if (line) {
            shape.setLineWidth(width);
        }
    }
}
