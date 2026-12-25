/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Color;
import java.util.HashMap;
import java.util.Map;

/** Kinseam: where a node brush's pins stand now. Its strokes share this, so moving a pin moves them all. A pin nobody moved stands where the brush saved it */
public final class AlcGraphPins {

    private static final Map<String, AlcGraphPins> ALL = new HashMap<String, AlcGraphPins>();
    private final Map<String, Float> values = new HashMap<String, Float>();
    private final Map<String, Color> colours = new HashMap<String, Color>();
    private volatile int version;

    /** A brush's pins, by its name, until Kinseam closes */
    public static AlcGraphPins of(String brush) {
        return of(brush, "");
    }

    /** ...and those of one of its variations ("": its base) */
    public static synchronized AlcGraphPins of(String brush, String variation) {
        if (variation.length() > 0) {
            brush += "\n" + variation;
        }
        AlcGraphPins p = ALL.get(brush);
        if (p == null) {
            ALL.put(brush, p = new AlcGraphPins());
        }
        return p;
    }

    /** A Pin's slider, or a colour pin's Take over */
    public synchronized float value(String node, float own) {
        Float f = values.get(node);
        return f == null ? own : f;
    }

    public synchronized Color colour(String node, Color own) {
        Color c = colours.get(node);
        return c == null ? own : c;
    }

    /** Has a pin of this id been moved, even one since deleted? Undo may bring it back, and strokes may still follow it */
    synchronized boolean knows(String node) {
        return values.containsKey(node) || colours.containsKey(node);
    }

    public synchronized void set(String node, float v) {
        if (!Float.isNaN(v) && !Float.valueOf(v).equals(values.put(node, v))) {
            version++;
        }
    }

    public synchronized void setColour(String node, Color c) {
        if (c != null && !c.equals(colours.put(node, c))) {
            version++;
        }
    }

    /** Back to where the brush has them (it was saved, or put back) */
    public synchronized void clear() {
        if (!values.isEmpty() || !colours.isEmpty()) {
            values.clear();
            colours.clear();
            version++;
        }
    }

    /** Write where the pins stand into a brush (it is about to be saved) */
    public void keepIn(AlcGraph g) {
        for (AlcGraph.Node n : g.nodes) {
            if (AlcNodes.isPin(n.type)) {
                g.put(n, "v", AlcRecipe.num(value(n.id, g.num(n, "v"))));
                if (AlcNodes.CPIN.equals(n.type)) {
                    g.put(n, "c", AlcGraph.hex(colour(n.id, g.colour(n, "c"))));
                }
            }
        }
    }

    /** Stand where a brush has them: it was just saved. Its strokes follow */
    public void takeFrom(AlcGraph g) {
        for (AlcGraph.Node n : g.nodes) {
            if (AlcNodes.isPin(n.type)) {
                set(n.id, g.num(n, "v"));
                if (AlcNodes.CPIN.equals(n.type)) {
                    setColour(n.id, g.colour(n, "c"));
                }
            }
        }
    }

    public int version() {
        return version;
    }
}
