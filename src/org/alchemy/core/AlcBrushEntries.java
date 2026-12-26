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

/**
 * Kinseam: the brushes as the artist sees them - every brush module, then each recipe they made
 * in the Brush Lab as a brush of its own. A recipe brush is the Brush Lab module drawing that
 * recipe; picking it picks Brush Lab and the recipe.
 */
public final class AlcBrushEntries {

    static final String LAB = "Brush Lab";

    private AlcBrushEntries() {
    }

    /** One brush in the list: a module, or Brush Lab with one of the artist's recipes */
    public static final class Entry {

        public final AlcModule module;
        /** The recipe, or null for the module itself */
        public final String recipe;

        public Entry(AlcModule module, String recipe) {
            this.module = module;
            this.recipe = recipe;
        }

        public String name() {
            return recipe != null ? recipe : module.getName();
        }

        public boolean isRecipe() {
            return recipe != null;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof Entry)) {
                return false;
            }
            Entry e = (Entry) o;
            return e.module == module && (recipe == null ? e.recipe == null : recipe.equals(e.recipe));
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(module) * 31 + (recipe == null ? 0 : recipe.hashCode());
        }

        @Override
        public String toString() {
            return name();
        }
    }

    /** Brush Lab itself in the running Kinseam, or null */
    static Entry labEntry() {
        AlcPlugins p = Alchemy.plugins;
        AlcModule lab = p == null ? null : lab(p.creates);
        return lab == null ? null : new Entry(lab, null);
    }

    /** The Brush Lab module among these, or null */
    static AlcModule lab(AlcModule[] creates) {
        if (creates != null) {
            for (AlcModule m : creates) {
                if (m != null && LAB.equals(m.getName())) {
                    return m;
                }
            }
        }
        return null;
    }

    /** Every module in order, then one entry per recipe of the artist's (none without Brush Lab) */
    static List<Entry> list(AlcModule[] creates, AlcModule lab) {
        List<Entry> out = new ArrayList<Entry>();
        if (creates != null) {
            for (AlcModule m : creates) {
                out.add(new Entry(m, null));
            }
        }
        if (lab != null) {
            for (String r : AlcRecipes.userNames()) {
                if (!moduleNamed(creates, r)) {   // a brush that comes with Kinseam keeps its name
                    out.add(new Entry(lab, r));
                }
            }
        }
        return out;
    }

    private static boolean moduleNamed(AlcModule[] creates, String name) {
        if (creates != null) {
            for (AlcModule m : creates) {
                if (m != null && m.getName().equalsIgnoreCase(name.trim())) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * The recipe to switch Brush Lab to when this brush is picked, or null to leave it: a recipe
     * brush its recipe; the Brush Lab brush itself, picked while one of the artist's recipes is
     * in use, the first built-in (so picking it always changes what is drawn and selected)
     */
    static String recipeFor(Entry e, String current) {
        if (e == null) {
            return null;
        }
        if (e.recipe != null) {
            return e.recipe;
        }
        if (LAB.equals(e.module.getName()) && current != null && !AlcRecipes.isBuiltIn(current)
                && !AlcRecipes.hasBuiltIn(current)) {
            return AlcRecipes.firstBuiltIn();
        }
        return null;
    }

    /** The brushes of the running Kinseam */
    public static List<Entry> list() {
        AlcModule[] c = Alchemy.plugins == null ? null : Alchemy.plugins.creates;
        return list(c, lab(c));
    }

    /** A brush by name (any case): a module first, then a recipe brush; null if none */
    static Entry find(AlcModule[] creates, String name) {
        if (name == null) {
            return null;
        }
        return find(list(creates, lab(creates)), name);   // (one look in the Brushes folder)
    }

    /** ... in a list already made */
    static Entry find(List<Entry> all, String name) {
        String n = name.trim();
        for (Entry e : all) {
            if (!e.isRecipe() && e.name().equalsIgnoreCase(n)) {
                return e;
            }
        }
        for (Entry e : all) {
            if (e.isRecipe() && e.name().equalsIgnoreCase(n)) {
                return e;
            }
        }
        return null;
    }

    public static Entry find(String name) {
        return find(Alchemy.plugins == null ? null : Alchemy.plugins.creates, name);
    }

    /**
     * A brush by name, or else a built-in Brush Lab brush (Wisp, Ribbon...), which isn't a brush of its
     * own in the list but can still be measured by name (brush_cost)
     */
    static Entry findOrBuiltIn(AlcModule[] creates, String name) {
        Entry e = find(creates, name);
        AlcModule lab = lab(creates);
        if (e != null || lab == null || name == null) {
            return e;
        }
        for (String r : AlcRecipes.names()) {
            if (r.equalsIgnoreCase(name.trim())) {
                return new Entry(lab, r);
            }
        }
        return null;
    }

    static Entry findOrBuiltIn(String name) {
        return findOrBuiltIn(Alchemy.plugins == null ? null : Alchemy.plugins.creates, name);
    }

    /** The brush in use: a recipe brush when Brush Lab draws one of the artist's recipes */
    public static Entry current() {
        AlcPlugins p = Alchemy.plugins;
        if (p == null || p.creates == null || p.currentCreate >= p.creates.length) {
            return null;
        }
        AlcModule m = p.creates[p.currentCreate];
        if (LAB.equals(m.getName())) {
            String r = AlcRecipes.current();
            if (r != null && AlcRecipes.userNames().contains(r) && !moduleNamed(p.creates, r)) {
                return new Entry(m, r);
            }
        }
        return new Entry(m, null);
    }

    /** Pick a brush, as if chosen in the Brushes panel (Swing thread) */
    public static void select(Entry e) {
        AlcPlugins p = Alchemy.plugins;
        if (e == null || p == null || p.creates == null) {
            return;
        }
        for (int i = 0; i < p.creates.length; i++) {
            if (p.creates[i] == e.module) {
                Alchemy.toolBar.selectCreate(i);
                break;
            }
        }
        String r = recipeFor(e, AlcRecipes.current());
        if (r != null) {
            AlcRecipes.setCurrent(r);
        }
    }
}
