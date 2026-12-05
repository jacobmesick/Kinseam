/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.util.HashMap;
import java.util.Map;

/**
 * Kinseam: which of a brush's own controls are about the music. The Audio panel's
 * "This brush" section shows these (in sync with the Brushes panel) for brushes that
 * have their own audio settings instead of the shared Music controls (AlcMusic).
 *
 * Names are the control labels. A name may start with "S:" (slider), "T:" (toggle) or
 * "C:" (list) when a brush has two controls with the same label.
 */
final class AlcAudioMap {

    static final class Entry {

        final String[] main, more;

        Entry(String[] main, String[] more) {
            this.main = main;
            this.more = more;
        }
    }
    private static final Map<String, Entry> MAP = new HashMap<String, Entry>();

    private static void put(String brushClass, String[] main, String... more) {
        MAP.put(brushClass, new Entry(main, more));
    }

    private static String[] m(String... names) {
        return names;
    }

    static {
        put("ChristmasLights", m("C:Pattern", "Speed"));
        put("CircuitTrace", m("Pulse", "Shake"), "T:Spectrum");
        put("FrequencyComb", m("Low", "High", "Tilt", "Release"), "Height");
        put("Glitter", m("Flash", "Twinkle"));
        put("GradientTrail", m("React", "Pulse", "Shift", "Swell", "Ripple"), "T:Beat", "T:Live", "BPM");
        put("HarmonicSmoke", m("Amount", "T:Bursts", "T:Harmonic"));
        put("HarmonicStipple", m("Grain", "T:Instant"));
        put("InkBleed", m("Wetness", "Dry"));
        put("Kintsugi", m("T:Hits", "Shine", "T:Grow", "Speed"));
        put("Lightning", m("T:Kick", "T:Snare", "T:Hat"), "Fade", "T:Flicker", "T:Cycle");
        put("MicShapes", m("Volume", "Smooth", "Punch"), "T:Draw Mode");
        put("OscilloscopeRibbon", m("Height", "Window", "Smooth", "T:Sync"), "T:Feedback", "Echoes", "Drift");
        put("ParticleBurst", m("T:On Kick", "Force"), "Life");
        put("PerlinFlow", m("Drift", "Turn"));
        put("PulseDots", m("T:Flow", "T:Beat", "Speed", "Swell"));
        put("SmokeDrift", m("Gust"), "Drift", "Rise");
        put("StormClouds", m("Storm", "Flash", "Bolts", "Boil"));
        put("TransientStamp", m("T:Kick", "T:Snare", "T:Hat", "Punch"), "T:Drum Colours", "T:Walk", "Fade");
        put("VoronoiShatter", m("T:Kick", "T:Snare", "Burst"), "Spin", "Return");
        put("VoronoiWeave", m("Wobble", "Pulse"));
    }

    private AlcAudioMap() {
    }

    static Entry of(AlcModule m) {
        return m == null ? null : MAP.get(m.getClass().getSimpleName());
    }

    /** Does this control match the name ("S:", "T:", "C:" pick the kind)? */
    static boolean matches(java.awt.Component c, String name) {
        char kind = 0;
        if (name.length() > 2 && name.charAt(1) == ':') {
            kind = name.charAt(0);
            name = name.substring(2);
        }
        if (c instanceof AlcSubSlider) {
            return (kind == 0 || kind == 'S') && name.equals(((AlcSubSlider) c).getTitle());
        }
        if (c instanceof AlcSubToggleButton) {
            return (kind == 0 || kind == 'T') && name.equals(((AlcSubToggleButton) c).getText());
        }
        if (c instanceof AlcSubComboBox) {
            return (kind == 0 || kind == 'C') && name.equals(((AlcSubComboBox) c).getTitle());
        }
        return false;
    }
}
