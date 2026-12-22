/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * Kinseam brush cost: the last score of every brush, kept with a fingerprint of its settings
 * (a change makes it stale), in Brushes/Costs.properties. The brush list shows these as dots.
 */
final class AlcBrushCosts {

    private static Properties kept;
    private static final List<Runnable> listeners = new ArrayList<Runnable>();

    private AlcBrushCosts() {
    }

    static File file() {
        return new File(AlcRecipes.folder(), "Costs.properties");
    }

    /** what the brush's settings are now, as a short fingerprint */
    static String settings(AlcBrushEntries.Entry e) {
        try {
            if (e.isRecipe()) {
                AlcRecipe r = AlcRecipes.get(e.recipe);
                return r == null ? "?" : Integer.toHexString(r.write().hashCode());
            }
            return Integer.toHexString(new java.util.TreeMap<String, String>(AlcPreviewSandbox.snapshot(e.module)).toString().hashCode());
        } catch (Throwable t) {
            return "?";
        }
    }

    private static synchronized Properties kept() {
        if (kept == null) {
            kept = new Properties();
            File f = file();
            if (f.isFile()) {
                try {
                    InputStream in = new FileInputStream(f);
                    try {
                        kept.load(in);
                    } finally {
                        in.close();
                    }
                } catch (Exception ex) {
                    // a damaged file: measure again
                }
            }
        }
        return kept;
    }

    static synchronized void remember(AlcBrushEntries.Entry e, AlcCostProbe.Result r) {
        if (e == null) {
            return;
        }
        Properties p = kept();
        String k = e.name();
        p.setProperty(k + ".settings", settings(e));
        p.setProperty(k + ".level", r.level());
        p.setProperty(k + ".summary", r.summary());
        try {
            File f = file();
            f.getParentFile().mkdirs();
            OutputStream out = new FileOutputStream(f);
            try {
                p.store(out, "Kinseam brush costs (measured on this computer)");
            } finally {
                out.close();
            }
        } catch (Exception ex) {
            System.err.println("Kinseam: couldn't keep the brush costs - " + ex);
        }
        for (Runnable l : new ArrayList<Runnable>(listeners)) {
            l.run();
        }
    }

    /** the kept level if it still matches the brush's settings, else null (measure again) */
    static synchronized String level(AlcBrushEntries.Entry e) {
        Properties p = kept();
        String k = e.name();
        String s = p.getProperty(k + ".settings");
        return s != null && s.equals(settings(e)) ? p.getProperty(k + ".level") : null;
    }

    static synchronized String summary(AlcBrushEntries.Entry e) {
        return level(e) == null ? null : kept().getProperty(e.name() + ".summary");
    }

    static synchronized void addListener(Runnable r) {
        listeners.add(r);
    }

    /** the dot's colour for a level, or null for none */
    static java.awt.Color colour(String level) {
        if (level == null) {
            return null;
        }
        if (level.equals("Light")) {
            return new java.awt.Color(0x5C, 0xC8, 0x7A);
        }
        if (level.equals("Medium")) {
            return new java.awt.Color(0xE8, 0xC8, 0x4A);
        }
        if (level.equals("Heavy")) {
            return new java.awt.Color(0xF0, 0x8A, 0x3C);
        }
        if (level.equals("Very heavy")) {
            return new java.awt.Color(0xE8, 0x48, 0x48);
        }
        return null;
    }
}
