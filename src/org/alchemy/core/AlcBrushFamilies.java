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
        family("Vine", "Vine nodes", "Night Vine", "Meadow");
    }

    private AlcBrushFamilies() {
    }

    private static void family(String lead, String... others) {
        for (String o : others) {
            LEAD.put(o.toLowerCase(Locale.ROOT), lead);
        }
    }

    /** the lead a brush that comes with Kinseam stands under, or null */
    static String leadOf(String brush) {
        return brush == null ? null : LEAD.get(brush.toLowerCase(Locale.ROOT));
    }
}
