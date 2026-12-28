/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - palettes for brushes
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.prefs.Preferences;

/**
 * The palettes made in the Colour Palette window, for brushes to read (Silk Ribbon's
 * Colours list). The window tells this class when anything changes, so a brush can
 * refresh its list. Swing thread.
 */
public final class AlcPalettes {

    private static final Preferences PREFS = Preferences.userRoot().node("org/alchemy/palettes");
    private static final List<Runnable> LISTENERS = new ArrayList<Runnable>();

    private AlcPalettes() {
    }

    /** Palette names, sorted as the window sorts them */
    public static List<String> names() {
        List<String> out = new ArrayList<String>();
        try {
            for (String k : PREFS.keys()) {
                if (!k.startsWith("~")) {
                    out.add(k);
                }
            }
        } catch (Exception e) {
            // no palettes readable: an empty list
        }
        Collections.sort(out, String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    /** The colours of a palette, or null if there is no such palette */
    public static List<Color> colours(String name) {
        if (name == null) {
            return null;
        }
        AlcPreviewSandbox p = AlcPreviewSandbox.current;
        if (p != null && p.palettes != null && p.palettes.containsKey(name)) {
            return parse(p.palettes.get(name));   // a living SVG brings the palettes it was drawn with
        }
        String data = PREFS.get(name, null);
        return data == null ? null : parse(data);
    }

    /** "#rrggbb,#rrggbb" to colours; anything else is skipped */
    public static List<Color> parse(String data) {
        List<Color> out = new ArrayList<Color>();
        if (data == null) {
            return out;
        }
        for (String hex : data.split(",")) {
            hex = hex.trim();
            if (hex.startsWith("#") && hex.length() == 7) {
                try {
                    out.add(new Color(Integer.parseInt(hex.substring(1), 16)));
                } catch (NumberFormatException e) {
                    // not a colour
                }
            }
        }
        return out;
    }

    public static void addListener(Runnable r) {
        LISTENERS.add(r);
        AlcPreviewSandbox.untilClosed(LISTENERS, r);
    }

    /** A palette was added, changed, renamed or deleted */
    public static void changed() {
        for (Runnable r : new ArrayList<Runnable>(LISTENERS)) {
            try {
                r.run();
            } catch (RuntimeException ex) {
                System.err.println("Kinseam palettes: " + ex);
            }
        }
    }
}
