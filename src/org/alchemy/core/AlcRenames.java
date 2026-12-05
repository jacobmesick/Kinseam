/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.util.prefs.Preferences;

/**
 * Kinseam: brushes that were renamed. Presets, MIDI mappings and songs are kept under a
 * brush's name, so when a brush gets a new name they are moved across once, and songs
 * recorded with the old name still find the brush.
 */
final class AlcRenames {

    /** old name, new name */
    static final String[][] RENAMED = {
        {"Pulse Dots", "Pulse Shapes"}
    };
    private static boolean done;

    private AlcRenames() {
    }

    /** The current name for a brush name (as it was when something was saved) */
    static String current(String name) {
        for (String[] r : RENAMED) {
            if (r[0].equals(name)) {
                return r[1];
            }
        }
        return name;
    }

    /** Move presets and MIDI mappings saved under old names (once; harmless to call again) */
    static synchronized void migrate() {
        if (done) {
            return;
        }
        done = true;
        try {
            Preferences flags = Preferences.userRoot().node("org/alchemy/renames");
            for (String[] r : RENAMED) {
                String key = r[0] + ">" + r[1];
                if (flags.getBoolean(key, false)) {
                    continue;
                }
                // presets: a node per brush
                Preferences presets = Preferences.userRoot().node("org/alchemy/presets");
                if (presets.nodeExists(r[0])) {
                    copy(presets.node(r[0]), presets.node(r[1]));
                }
                // MIDI: keys "Brush/Control" and "preset:Brush/Name"
                Preferences midi = Preferences.userRoot().node("org/alchemy/midimap");
                for (String k : midi.keys()) {
                    String nk = null;
                    if (k.startsWith(r[0] + "/")) {
                        nk = r[1] + k.substring(r[0].length());
                    } else if (k.startsWith("preset:" + r[0] + "/")) {
                        nk = "preset:" + r[1] + k.substring(("preset:" + r[0]).length());
                    }
                    if (nk != null && midi.get(nk, null) == null) {
                        midi.put(nk, midi.get(k, ""));
                    }
                }
                flags.putBoolean(key, true);
            }
        } catch (Exception ex) {
            System.err.println("Kinseam: could not move settings of a renamed brush - " + ex);
        }
    }

    private static void copy(Preferences from, Preferences to) throws Exception {
        for (String k : from.keys()) {
            if (to.get(k, null) == null) {
                to.put(k, from.get(k, ""));
            }
        }
        for (String c : from.childrenNames()) {
            copy(from.node(c), to.node(c));
        }
    }
}
