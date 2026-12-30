/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - brushes that share a motif
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Kinseam: brushes that repeat a motif stand under one of them, the lead, in the brush list. That is all it does: each
 * is still a brush with its own name, file, presets and MIDI pads, so nothing that names it has to change.
 */
final class AlcBrushFamilies {

    /** a brush, and the lead it stands under */
    private static final Map<String, String> LEAD = new LinkedHashMap<String, String>();

    static {
        // the groups as Jacob chose them, 2026-12-30
        family("Vine", "Vine nodes", "Night Vine", "Meadow");
        family("Circuit Trace", "Circuit", "Circuit Run");
        family("Hoarfrost", "Frost");
        family("Roots", "Roots nodes", "Root System", "Mycelium", "Mycelium Net");
        family("Lightning", "Strike");
        family("Kintsugi", "Gold Seam");
        family("Voronoi Cellular Weave", "Cell Weave", "Stained Glass");
        family("Voronoi Shatter", "Shatter Pane");
        family("Tessellation", "Tile Run", "Mosaic Ribbon");
        family("Harmonic Lattice", "Harmonic Lattice nodes", "String Lattice");
        family("Topography", "Topography nodes", "Survey Map", "Contour Map", "Ripple Rings");
        family("Moire", "Interference");
        family("Silk Ribbon", "Silk Strands");
        family("Flow Field", "Flow Field nodes", "Perlin Flow");
        family("Frequency Comb", "Comb Edge", "Sound Skyline");
        family("Oscilloscope Ribbon", "Oscilloscope Line");
        family("Christmas Lights", "Fairy Lights", "Beat Beads");
        family("Pulse Beads", "Pulse Shapes", "Dot Trail");
        family("Glitter", "Glitter Fall", "Confetti");
        family("Particle Burst", "Spark Burst", "Thrown Paint");
        family("Stipple and Grain", "Stipple", "Graffiti", "Kick Spray");
        family("Harmonic Smoke", "Smoke Trail");
        family("Smoke Drift", "Smoke Ribbon", "Wisp");
        family("Transient Stamp", "Star Stamp");
        family("Frequency Bloom", "Sunflowers");
        family("Spin Petals", "Spin Shapes");
        family("Ink Bleed", "Wet Ink");
        family("Bounce Line", "Inchworm", "Inchworm Line", "Glide Line", "Comet Trail");
        family("Neon Lines", "Echo Lines", "Pulse Lines");
        family("Solid Shape", "Texture Fill", "Pebble", "Charcoal Shape", "Kick Speaker", "Ripple Speaker", "Black Hole");
        family("Ribbon", "Chrome Ribbon", "Oil Ribbon", "Glass Ink", "Ink Brush", "Pressure Drives Everything", "Log", "Kick Bottle");
        family("Water Pen", "Drift Ink", "Ink in Water", "Bottled Storm");
        family("Shell", "Breathing Shell", "Moon Loop", "Wings", "Feather Wings");
        family("String Art", "Spider Silk", "Spun Hatching");
        family("Paper Mandala", "Paper Flower", "Rose Window", "Kaleidoscope", "Kick Mirror");
        family("Garland", "Bass Wiggle");
        family("Streamer", "Banner");
    }

    private AlcBrushFamilies() {
    }

    private static void family(String lead, String... others) {
        for (String o : others) {
            LEAD.put(o.toLowerCase(Locale.ROOT), lead);
        }
    }

    /** every brush in a family > its lead, in small letters and as written */
    static Map<String, String> all() {
        return java.util.Collections.unmodifiableMap(LEAD);
    }

    /** the lead a brush that comes with Kinseam stands under, or null */
    static String leadOf(String brush) {
        return brush == null ? null : LEAD.get(brush.toLowerCase(Locale.ROOT));
    }
}
