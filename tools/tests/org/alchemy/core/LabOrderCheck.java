package org.alchemy.core;

import java.util.Arrays;
import java.util.List;

/** Brush Lab: each family's key options first (the rest under More), one shared order, units on sliders */
public class LabOrderCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    public static void main(String[] args) {
        String[] types = {"ribbon", "shape", "lines", "dots", "stamps", "grow", "cells", "contours", "emit"};
        for (String t : types) {
            List<String> all = Arrays.asList(AlcRecipe.keysFor(t));
            List<String> order = Arrays.asList(AlcRecipe.labOrder(t));
            need(order.size() == all.size() && order.containsAll(all), t + ": the Lab shows every option, once");
            // the shared tail keeps one order in every family
            int last = -1;
            boolean same = true;
            for (String k : AlcRecipe.COMMON_ORDER) {
                int i = order.indexOf(k);
                if (i >= 0) {
                    same &= i > last;
                    last = i;
                }
            }
            need(same, t + ": width, colour, opacity, move and grain come in the same order as every family");
            int firstCommon = order.size();
            for (String k : AlcRecipe.COMMON_ORDER) {
                if (order.contains(k)) {
                    firstCommon = Math.min(firstCommon, order.indexOf(k));
                }
            }
            boolean ownFirst = true;
            for (int i = 0; i < firstCommon; i++) {
                ownFirst &= !Arrays.asList(AlcRecipe.COMMON_ORDER).contains(order.get(i));
            }
            need(ownFirst, t + ": the family's own options come before the shared ones");
            int keys = 0;
            for (String k : all) {
                if (AlcRecipe.isKeyOption(t, k)) {
                    keys++;
                }
            }
            need(keys >= 2 && keys <= 8, t + ": a short list of key options shows first (" + keys + " of " + all.size() + ")");
            need(AlcRecipe.isKeyOption(t, "opacity"), t + ": Opacity is always to hand");
        }
        need(AlcRecipe.isKeyOption("path", "smooth") && !AlcRecipe.isKeyOption("path", "glitch"), "the path: Smooth to hand, Glitch under More");

        need("px".equals(AlcRecipe.unit("path.jitter")), "Jitter is in px: " + AlcRecipe.unit("path.jitter"));
        need("\u00b0".equals(AlcRecipe.unit("L1.spread")), "Spread is in degrees: " + AlcRecipe.unit("L1.spread"));
        need("\u00b0/s".equals(AlcRecipe.unit("path.turn")), "Turn is degrees a second: " + AlcRecipe.unit("path.turn"));
        need("px/s".equals(AlcRecipe.unit("flow.strength")), "Flow strength is pixels a second: " + AlcRecipe.unit("flow.strength"));
        need("%".equals(AlcRecipe.unit("L1.gradstart")), "Gradient start is a percent: " + AlcRecipe.unit("L1.gradstart"));
        need("ms".equals(AlcRecipe.unit("L1.lifetime")), "Lifetime is in ms: " + AlcRecipe.unit("L1.lifetime"));
        need("s".equals(AlcRecipe.unit("flow.easeout")), "Ease out is in seconds: " + AlcRecipe.unit("flow.easeout"));
        need("".equals(AlcRecipe.unit("path.smooth")), "Smooth has no unit");
        for (String k : new String[]{"L1.width", "L1.gap", "L1.spacing", "L1.size"}) {
            need("px".equals(AlcRecipe.unit(k)), k + " is in px: " + AlcRecipe.unit(k));
        }
        need("Jitter (px)".equals(AlcRecipe.labelWithUnit("path.jitter")), "the slider's name carries it: " + AlcRecipe.labelWithUnit("path.jitter"));

        if (fails > 0) {
            System.out.println(fails + " FAILED");
            System.exit(1);
        }
        System.out.println("LAB ORDER OK");
    }
}
