/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Kinseam Brush Cost for stroke shading: what Metal, Glass and Travel cost on the graphics card,
 * timed there (AlcGpuShade), with each one's cheapest fix. The card's passes are shared: one
 * Metal stroke or three hundred cost nearly the same.
 */
public final class AlcShadeCost {

    private AlcShadeCost() {
    }

    /** One part per shading the brush uses (none for a Flat brush without Travel) */
    public static List<AlcCostProbe.Part> causes(AlcRecipe r) {
        List<AlcCostProbe.Part> out = new ArrayList<AlcCostProbe.Part>();
        if (r == null) {
            return out;
        }
        boolean metal = false, glass = false, travel = false;
        float depth = 0;
        for (int i = 0; i < r.layers.length; i++) {
            AlcRecipe.Layer l = r.layers[i];
            boolean m = "metal".equals(l.shading), g = "glass".equals(l.shading);
            metal |= m;
            glass |= g;
            if (m || g) {
                depth = Math.max(depth, r.get("L" + (i + 1) + ".depth"));
            }
            travel |= r.get("L" + (i + 1) + ".travel") > 0;
            for (AlcRecipe.Wire w : r.wires) {
                travel |= w.target.equals("L" + (i + 1) + ".travel");
            }
        }
        boolean timed = AlcGpuShade.ranLastFrame();
        float[] ms = AlcGpuShade.msLastFrame();
        String flatFix = "Flat (no shading)" + (depth > 50 ? ", or a smaller Depth (now " + Math.round(depth) + ")" : "");
        if (metal) {
            out.add(new AlcCostProbe.Part("Metal shading: " + when(timed, ms[0]) + ", shared by every Metal and Glass stroke",
                    flatFix, timed ? ms[0] : 0));
        }
        if (glass) {
            out.add(new AlcCostProbe.Part("Glass: " + when(timed, metal ? ms[1] : ms[0] + ms[1]) + ", shared by every Glass stroke",
                    flatFix, timed ? (metal ? ms[1] : ms[0] + ms[1]) : 0));
        }
        if (travel) {
            out.add(new AlcCostProbe.Part("Travel: " + when(timed, ms[2]) + ", shared by every Travel stroke",
                    "Travel 0 on the layers that needn't pulse", timed ? ms[2] : 0));
        }
        return out;
    }

    private static String when(boolean timed, float ms) {
        return timed ? String.format(Locale.ROOT, "about %.1f ms a frame on the graphics card", ms)
                : "measured once it's drawn on the graphics card";
    }
}
