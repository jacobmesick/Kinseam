/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.Map;

/**
 * Kinseam: what the Brush Lab and the node guide say about a node beside its own short words: something to try, and
 * a fuller line about a setting. From data/node-words.txt.
 */
final class AlcNodeWords {

    static final Map<String, String> TRY = new HashMap<String, String>(), SAYS = new HashMap<String, String>();

    static {
        java.io.InputStream in = AlcNodeWords.class.getResourceAsStream("/org/alchemy/data/node-words.txt");
        if (in != null) {
            try {
                BufferedReader r = new BufferedReader(new InputStreamReader(in, "US-ASCII"));
                try {
                    String id = null;
                    for (String s = r.readLine(); s != null; s = r.readLine()) {
                        if (s.startsWith("% ")) {
                            int at = s.indexOf(' ', 2);
                            SAYS.put(s.substring(2, at), s.substring(at + 1));
                        } else if (s.startsWith("@ ")) {
                            id = s.substring(2);
                        } else if (id != null && s.length() > 0 && !s.startsWith("#")) {
                            TRY.put(id, s);
                            id = null;
                        }
                    }
                } finally {
                    r.close();
                }
            } catch (IOException e) {
                System.err.println("Kinseam: couldn't read the words about nodes - " + e);
            }
        }
    }

    private AlcNodeWords() {
    }

    /** Something to try with a node of this type, or "" */
    static String tryIt(String type) {
        String s = TRY.get(type);
        return s == null ? "" : s.replace("*", "");
    }

    /** What a node does */
    static String about(AlcNodes.Type t) {
        String s = SAYS.get(t.id);
        return stop(s == null ? t.tip : s.replace("*", ""));
    }

    /** What a setting does */
    static String about(AlcNodes.Type t, AlcNodes.Setting s) {
        String k = SAYS.get(t.id + "." + s.key);
        return stop(k == null ? s.tip : k.replace("*", ""));
    }

    static String stop(String s) {
        return s.length() == 0 || ".!?".indexOf(s.charAt(s.length() - 1)) >= 0 ? s : s + ".";
    }
}
