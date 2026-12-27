/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.util.ArrayList;
import java.util.List;

/**
 * What is worth a line in the Show Log: looks at how the show stands once a second and says what changed (the sound,
 * the tempo and who gives it, the picture out, the brush), once each. While all is well it says nothing.
 */
final class AlcShowWatch {

    /** quieter than this (before auto-gain) is silence; shorter than this is part of the music */
    static final float SILENT = 0.002f;
    static final long SILENT_MS = 3000;
    /** outputs get a picture at least once a second, even of a still canvas */
    static final long STUCK_MS = 4000;
    /** a tempo this much away from the one last noted is news */
    static final float JUMP = 0.03f;

    /** how the show stands */
    static final class Now {

        /** the sound input runs; its loudness before auto-gain */
        boolean listening;
        float level;
        float bpm;
        /** who gives the tempo: "OSC", "the lock", "the music" or "nobody (120)" */
        String source = "";
        /** where the picture goes ("Spout", "NDI", "Spout and NDI"; "" for nowhere), and how old the last one is, ms */
        String picture = "";
        long pictureAge;
        String brush;
        /** "1920x1080"; the modifiers that are on ("Mirror, Blend"); the Effects window ("off", "Glow 40, Trails 70") */
        String canvas, modifiers = "", effects = "off";
    }

    /** something that is dragged about before it rests: noted when it has been the same for two looks */
    private static final class Resting {

        private String noted, last;

        Resting(String start) {
            noted = last = start;
        }

        /** Has it come to rest on something that isn't noted yet? */
        boolean moved(String now) {
            boolean rests = now != null && now.equals(last) && !now.equals(noted);
            last = now;
            return rests;
        }
    }

    private boolean started, listening, silent, stuck;
    private long quietSince = -1;
    private float bpm;
    private String source = "", picture = "", brush;
    private final Resting canvas = new Resting(null), modifiers = new Resting(""), effects = new Resting("off");

    /** What to note now; ms only ever grows */
    List<String> look(Now n, long ms) {
        List<String> say = new ArrayList<String>();
        sound(n, ms, say);
        tempo(n, say);
        picture(n, say);
        if (n.brush != null && !n.brush.equals(brush)) {
            brush = n.brush;
            say.add("Brush: " + brush);
        }
        if (canvas.moved(n.canvas)) {
            say.add("Canvas " + (canvas.noted == null ? "" : canvas.noted + " to ") + n.canvas);
            canvas.noted = n.canvas;
        }
        if (modifiers.moved(n.modifiers)) {
            say.add("Modifiers on: " + (n.modifiers.isEmpty() ? "none" : n.modifiers) + (modifiers.noted.isEmpty() ? "" : " (was " + modifiers.noted + ")"));
            modifiers.noted = n.modifiers;
        }
        if (effects.moved(n.effects)) {
            say.add("Effects: " + n.effects);
            effects.noted = n.effects;
        }
        started = true;
        return say;
    }

    private void sound(Now n, long ms, List<String> say) {
        if (!started || n.listening != listening) {
            listening = n.listening;
            silent = false;
            quietSince = -1;
            say.add(!started ? "Sound: " + (listening ? "listening" : "not listening")
                    : listening ? "The sound input is listening again" : "The sound input stopped listening");
        }
        if (!listening) {
            return;
        }
        if (n.level > SILENT) {
            if (silent) {
                say.add("Sound is back after " + (ms - quietSince) / 1000 + " s");
            }
            silent = false;
            quietSince = -1;
        } else {
            if (quietSince < 0) {
                quietSince = ms;
            }
            if (!silent && ms - quietSince >= SILENT_MS) {
                silent = true;
                say.add("Sound went silent");
            }
        }
    }

    private void tempo(Now n, List<String> say) {
        if (!(n.bpm > 0)) {
            return;
        }
        if (!n.source.equals(source)) {
            say.add("Tempo now from " + n.source + ": " + Math.round(n.bpm) + " BPM" + (source.isEmpty() ? "" : " (was from " + source + ", " + Math.round(bpm) + ")"));
            source = n.source;
            bpm = n.bpm;
        } else if (Math.abs(n.bpm - bpm) > JUMP * bpm) {
            say.add("Tempo " + Math.round(bpm) + " to " + Math.round(n.bpm) + " BPM (from " + source + ")");
            bpm = n.bpm;
        }
    }

    private void picture(Now n, List<String> say) {
        if (!started || !n.picture.equals(picture)) {
            picture = n.picture;
            stuck = false;
            say.add("Picture out: " + (picture.isEmpty() ? "off" : picture));
        }
        boolean s = !picture.isEmpty() && n.pictureAge > STUCK_MS;
        if (s != stuck) {
            stuck = s;
            say.add(s ? "No new picture has gone to " + picture + " for " + n.pictureAge / 1000 + " s" : "Pictures go to " + picture + " again");
        }
    }
}
