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
        boolean metal = false, glass = false, oil = false, travel = false;
        float depth = 0;
        for (int i = 0; i < r.layers.length; i++) {
            AlcRecipe.Layer l = r.layers[i];
            boolean m = "metal".equals(l.shading), g = "glass".equals(l.shading), o = "oil".equals(l.shading);
            metal |= m;
            glass |= g;
            oil |= o;
            if (m || g || o) {
                depth = Math.max(depth, r.get("L" + (i + 1) + ".depth"));
            }
            travel |= r.get("L" + (i + 1) + ".travel") > 0;
            for (AlcRecipe.Wire w : r.wires) {
                travel |= w.target.equals("L" + (i + 1) + ".travel");
            }
        }
        for (AlcGraph.Wire w : r.graph == null ? java.util.Collections.<AlcGraph.Wire>emptyList() : r.graph.layers()) {
            AlcGraph.Node n = r.graph.node(w.from);
            String s = r.graph.choice(n, "shading");
            metal |= "metal".equals(s);
            glass |= "glass".equals(s);
            oil |= "oil".equals(s);
            depth = "flat".equals(s) ? depth : Math.max(depth, r.graph.num(n, "depth"));
            travel |= r.graph.num(n, "travel") > 0 || r.graph.into(n.id, "travel") != null;
        }
        boolean timed = AlcGpuShade.ranLastFrame();
        float[] ms = AlcGpuShade.msLastFrame();
        String flatFix = "Flat (no shading)" + (depth > 50 ? ", or a smaller Depth (now " + Math.round(depth) + ")" : "");
        boolean shared = metal || oil;   // (the bevel's passes: Metal and Oil slick are the same work on the card)
        if (shared) {
            String name = metal && oil ? "Metal and Oil slick shading" : metal ? "Metal shading" : "Oil slick shading";
            out.add(new AlcCostProbe.Part(name + ": " + when(timed, ms[0]) + ", shared by every Metal, Glass and Oil slick stroke",
                    flatFix, timed ? ms[0] : 0));
        }
        if (glass) {
            out.add(new AlcCostProbe.Part("Glass: " + when(timed, shared ? ms[1] : ms[0] + ms[1]) + ", shared by every Glass stroke",
                    flatFix, timed ? (shared ? ms[1] : ms[0] + ms[1]) : 0));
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
