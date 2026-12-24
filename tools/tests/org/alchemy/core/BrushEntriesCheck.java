/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 */
package org.alchemy.core;

import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;

/**
 * Recipe brushes: the artist's saved recipes (not the built-ins, even changed ones) become
 * entries after the modules, each pointing at the Brush Lab module; no Brush Lab, no entries.
 */
public class BrushEntriesCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static AlcModule module(String name) {
        AlcModule m = new AlcModule() {
        };
        m.setName(name);
        return m;
    }

    public static void main(String[] args) throws Exception {
        File dir = Files.createTempDirectory("brushes").toFile();
        System.setProperty("kinseam.brushesDir", dir.getPath());
        AlcRecipe z = new AlcRecipe();
        z.name = "Zed";
        AlcRecipes.save(z);
        AlcRecipe a = new AlcRecipe();
        a.name = "Aurora";
        AlcRecipes.save(a);
        AlcRecipe sw = AlcRecipes.get("Swath");
        AlcRecipes.save(sw);   // a changed built-in
        need(AlcRecipes.userNames().equals(Arrays.asList("Aurora", "Zed")), "userNames: the artist's recipes A to Z, no built-ins: " + AlcRecipes.userNames());

        AlcModule glitter = module("Glitter"), lab = module("Brush Lab");
        AlcModule[] creates = {glitter, lab};
        List<AlcBrushEntries.Entry> l = AlcBrushEntries.list(creates, lab);
        need(l.size() == 4, "two modules and two recipe brushes: " + l.size());
        need(l.get(0).module == glitter && l.get(0).recipe == null && l.get(0).name().equals("Glitter"), "modules first, as they are");
        need(l.get(2).module == lab && "Aurora".equals(l.get(2).recipe) && l.get(2).name().equals("Aurora"), "then each recipe, drawn by Brush Lab");
        need(AlcBrushEntries.list(new AlcModule[]{glitter}, null).size() == 1, "without Brush Lab there are no recipe brushes");
        need(AlcBrushEntries.lab(creates) == lab, "Brush Lab is found by name");

        AlcRecipe g = new AlcRecipe();
        g.name = "Glitter";
        AlcRecipes.save(g);
        AlcBrushEntries.Entry f = AlcBrushEntries.find(creates, "Glitter");
        need(f != null && f.module == glitter && f.recipe == null, "a name used by a module and a recipe finds the module");
        f = AlcBrushEntries.find(creates, "zed");
        need(f != null && "Zed".equals(f.recipe), "a recipe brush is found by name, any case");
        need(AlcBrushEntries.find(creates, "Nothing") == null, "an unknown name finds nothing");
        need(AlcBrushEntries.find(creates, "Swath") == null, "a built-in recipe is not a brush of its own");
        AlcBrushEntries.Entry bw = AlcBrushEntries.findOrBuiltIn(creates, "wisp");
        need(bw != null && "Wisp".equals(bw.recipe) && bw.isRecipe(), "but a built-in can be named to measure it (brush_cost): Wisp");
        need(AlcBrushEntries.findOrBuiltIn(creates, "Glitter").module == glitter, "and a brush's own name still finds the brush first");
        AlcBrushEntries.Entry pt = AlcBrushList.padTarget(creates, "Smoke Trail");
        need(pt != null && pt.module == lab && "Smoke Trail".equals(pt.recipe), "a brush pad finds an example in the list: Smoke Trail in Brush Lab");
        need(AlcBrushList.padTarget(creates, "Glitter").module == glitter && "Zed".equals(AlcBrushList.padTarget(creates, "Zed").recipe),
                "and Kinseam's brushes and yours");

        // review #3: a recipe named like a module (any case) is not a brush of its own anywhere
        AlcRecipe g2 = new AlcRecipe();
        g2.name = "glitter";
        boolean listed = false;
        for (AlcBrushEntries.Entry e : AlcBrushEntries.list(creates, lab)) {
            if (e.isRecipe() && e.recipe.equalsIgnoreCase("Glitter")) {
                listed = true;
            }
        }
        need(!listed, "a recipe named like a module is not listed as a brush (the module keeps the name)");

        // review #4: picking the Brush Lab brush itself while a recipe brush is in use goes to a built-in recipe
        need("Ribbon".equals(AlcBrushEntries.recipeFor(new AlcBrushEntries.Entry(lab, null), "Zed")),
                "Brush Lab itself, from a recipe brush, draws a built-in recipe: " + AlcBrushEntries.recipeFor(new AlcBrushEntries.Entry(lab, null), "Zed"));
        need(AlcBrushEntries.recipeFor(new AlcBrushEntries.Entry(lab, null), "Swath") == null, "Brush Lab on a built-in recipe stays on it");
        need("Zed".equals(AlcBrushEntries.recipeFor(new AlcBrushEntries.Entry(lab, "Zed"), "Aurora")), "a recipe brush draws its recipe");
        need(AlcBrushEntries.recipeFor(new AlcBrushEntries.Entry(glitter, null), "Zed") == null, "another brush leaves the recipe alone");

        System.out.println(fails == 0 ? "BrushEntriesCheck OK" : "BrushEntriesCheck FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
