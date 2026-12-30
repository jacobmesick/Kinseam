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

    private static final java.util.Map<String, Object[]> recent = new java.util.HashMap<String, Object[]>();

    /** what the brush's settings are now, as a short fingerprint (worked out at most every 2 s: the list asks on every paint) */
    static String settings(AlcBrushEntries.Entry e) {
        long now = System.currentTimeMillis();
        Object[] r = recent.get(e.name());
        if (r != null && now - (Long) r[1] < 2000) {
            return (String) r[0];
        }
        String s = fingerprint(e);
        recent.put(e.name(), new Object[]{s, now});
        return s;
    }

    /** the scoring's version: a score kept by another is measured again (2: gradients by where they are drawn) */
    static final String MODEL = "m2";

    /** tests: read the file again */
    static synchronized void forget() {
        kept = null;
        recent.clear();
    }

    private static String fingerprint(AlcBrushEntries.Entry e) {
        return MODEL + (AlcInk.wanted() ? "n" : "") + "-" + plainFingerprint(e);   // (the new engine has its own costs)
    }

    private static String plainFingerprint(AlcBrushEntries.Entry e) {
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
        recent.remove(k);
        p.setProperty(k + ".settings", settings(e));
        p.setProperty(k + ".summary", r.summary());
        String first = null;
        for (AlcCostProbe.Part c : r.causes) {
            if (!c.moving || first == null) {
                first = c.what + " (" + c.fix + ")";
                if (!c.moving) {
                    break;
                }
            }
        }
        if (first != null) {
            p.setProperty(k + ".why", first);
        } else {
            p.remove(k + ".why");
        }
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

    /** room to measure in the background: nothing moving on the canvas, and frames are quick (not mid-show) */
    static boolean roomToMeasure(AlcCanvas c, float frameMs) {
        return c != null && frameMs < 8f && c.movingUnits() == 0;
    }

    interface Progress {

        void step(int done, int of);
    }

    /** measure every brush, six at a time (Swing thread); then rows of the table, in brush list order */
    static void measureAll(final Progress progress, final AlcCostProbe.Done each, final Runnable finished) {
        final List<AlcBrushEntries.Entry> all = AlcBrushEntries.list();
        final AlcCostProbe.Result[] got = new AlcCostProbe.Result[all.size()];
        final int[] next = {0}, done = {0};
        final Runnable[] start = new Runnable[1];
        start[0] = new Runnable() {

            public void run() {
                if (next[0] >= all.size()) {
                    return;
                }
                final int i = next[0]++;
                AlcCostProbe.score(all.get(i), new AlcCostProbe.Done() {

                    public void done(AlcCostProbe.Result r) {
                        got[i] = r;
                        remember(all.get(i), r);
                        if (each != null) {
                            each.done(r);
                        }
                        done[0]++;
                        progress.step(done[0], all.size());
                        if (done[0] == all.size()) {
                            lastAll = all;
                            lastResults = got;
                            finished.run();
                        } else {
                            start[0].run();
                        }
                    }
                });
            }
        };
        for (int k = 0; k < 6; k++) {
            start[0].run();
        }
        if (all.isEmpty()) {
            finished.run();
        }
    }

    static List<AlcBrushEntries.Entry> lastAll;
    static AlcCostProbe.Result[] lastResults;

    /** the last measureAll as CSV (a spreadsheet opens it) */
    static String csv() {
        StringBuilder b = new StringBuilder("brush,level,moving strokes per 60 FPS frame,ms per moving stroke,settles after (s),pieces,"
                + "leaves graphics card,biggest cause,fix,ms per unit on this computer,measured for\n");
        for (int i = 0; lastAll != null && i < lastAll.size(); i++) {
            AlcCostProbe.Result r = lastResults[i];
            AlcCostProbe.Part top = null;
            for (AlcCostProbe.Part p : r.causes) {
                if (top == null || !p.moving && top.moving) {
                    top = p;
                }
                if (!p.moving) {
                    break;
                }
            }
            b.append(cell(lastAll.get(i).name())).append(',').append(cell(r.level())).append(',');
            if (r.measured) {
                b.append(Math.min(1000, r.strokes())).append(',').append(String.format(java.util.Locale.ROOT, "%.4f", r.msPerStroke())).append(',')
                        .append(r.never() ? "never" : String.format(java.util.Locale.ROOT, "%.1f", r.settle)).append(',').append(r.shapes).append(',')
                        .append(r.leavesCard ? "yes" : "no").append(',');
            } else {
                b.append(",,,,,");
            }
            b.append(cell(top == null ? (r.measured ? "" : r.why) : top.what)).append(',').append(cell(top == null ? "" : top.fix)).append(',')
                    .append(String.format(java.util.Locale.ROOT, "%.6f", r.work >= 0 ? AlcCost.INK_UNIT_MS : AlcCost.msPerUnit())).append(r.work >= 0 ? ",the new engine" : ",the usual engine").append('\n');
        }
        String fx = AlcFxCost.summary(System.currentTimeMillis());
        if (fx.length() > 0) {   // the effects as set now: the same every frame, whichever brush
            b.append(cell("(screen effects, as set now)")).append(",,,").append(String.format(java.util.Locale.ROOT, "%.4f", AlcFxCost.totalMs()))
                    .append(",,,,").append(cell(fx)).append(",,\n");
        }
        return b.toString();
    }

    private static String cell(String s) {
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    static synchronized String firstCause(AlcBrushEntries.Entry e) {
        return level(e) == null ? null : kept().getProperty(e.name() + ".why");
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
            return AlcTheme.JADE;
        }
        if (level.equals("Medium")) {
            return AlcTheme.GOLD;
        }
        if (level.equals("Heavy")) {
            return AlcTheme.COPPER;
        }
        if (level.equals("Very heavy")) {
            return AlcTheme.EMBER;   // not red: red means live, recording or danger
        }
        return null;
    }
}
