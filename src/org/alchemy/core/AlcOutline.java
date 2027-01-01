/*
 *  This file is part of Kinseam, a fork of the Alchemy project.
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Stroke;
import java.awt.geom.AffineTransform;
import java.util.ArrayList;
import java.util.List;
import java.util.prefs.Preferences;

/**
 * Kinseam: a thin outline around the strokes that only the artist sees, so you can tell where
 * strokes land (dark strokes on a dark background, transparent output). It is drawn on the
 * canvas on screen only, like the guides: never in Spout, Syphon, NDI, saved pictures or
 * rendered video.
 * Off, Recent (the stroke being drawn and the last few seconds, fading) or All (every stroke,
 * up to the newest MAX). The O key cycles them; View > Stroke Outline picks one.
 */
public final class AlcOutline {

    public static final int OFF = 0, RECENT = 1, ALL = 2;
    /** how long a finished stroke stays outlined in Recent, by default, and its limits */
    public static final long DEFAULT_RECENT_MS = 4000, MIN_RECENT_MS = 1000, MAX_RECENT_MS = 60000;
    /** how long a finished stroke stays outlined in Recent (Preferences) */
    private static volatile long recentMs = loadRecentMs();
    /** the most of the Recent time it fades over (half of it, if that is shorter) */
    static final long FADE_MS = 1000;
    /** at most this many strokes are outlined in All (the newest) */
    public static final int MAX = 1500;
    private static final String[] NAMES = {"Off", "Recent", "All"};
    private static final Stroke DARK = new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    private static final Stroke LIGHT = new BasicStroke(1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);

    private static int mode = load();
    /** the menu and the canvas follow changes (set by the menu bar) */
    private static Runnable onChange;

    static void onChange(Runnable r) {
        onChange = r;
    }

    private AlcOutline() {
    }

    private static Preferences prefs() {
        return Preferences.userRoot().node("org/alchemy/kinseam");
    }

    private static int load() {
        try {
            int m = prefs().getInt("strokeOutline", OFF);
            return m >= OFF && m <= ALL ? m : OFF;
        } catch (Throwable t) {
            return OFF;
        }
    }

    /** how long a finished stroke stays outlined in Recent (ms) */
    public static long recentMs() {
        return recentMs;
    }

    /** Set how long Recent lasts (1 to 60 s), kept for next time */
    public static void setRecentMs(long ms) {
        recentMs = Math.max(MIN_RECENT_MS, Math.min(MAX_RECENT_MS, ms));
        try {
            prefs().putLong("strokeOutlineRecentMs", recentMs);
        } catch (Throwable t) {
            // not kept: fine
        }
    }

    /** The Recent time saved last (ms) */
    static long loadRecentMs() {
        try {
            long ms = prefs().getLong("strokeOutlineRecentMs", DEFAULT_RECENT_MS);
            return Math.max(MIN_RECENT_MS, Math.min(MAX_RECENT_MS, ms));
        } catch (Throwable t) {
            return DEFAULT_RECENT_MS;
        }
    }

    public static int mode() {
        return mode;
    }

    public static String name(int m) {
        return NAMES[Math.max(OFF, Math.min(ALL, m))];
    }

    public static void set(int m) {
        mode = Math.max(OFF, Math.min(ALL, m));
        try {
            prefs().putInt("strokeOutline", mode);
        } catch (Throwable t) {
            // not remembered, still works
        }
        Runnable r = onChange;
        if (r != null) {
            r.run();
        }
    }

    /** Off -> Recent -> All -> Off (the O key) */
    public static void cycle() {
        set((mode + 1) % 3);
    }

    /** True while something on screen is fading, so the canvas keeps repainting */
    static boolean animating(List<AlcShape> done, long now) {
        if (mode != RECENT) {
            return false;
        }
        for (int i = done.size() - 1; i >= 0 && i >= done.size() - 64; i--) {
            long age = now - done.get(i).born;
            if (done.get(i).born > 0 && age >= 0 && age <= recentMs) {
                return true;
            }
        }
        return false;
    }

    /** Paints the outline on the canvas on screen (the canvas never calls this for an output) */
    static void paintCanvas(Graphics2D g, AlcCanvas c) {
        int m = mode;
        if (m == OFF) {
            return;
        }
        long now = AlcTime.ms();
        try {
            List<AlcShape> live = c.createShapes;
            List<AlcShape> list = pick(m, c.shapes, live, now);
            paint(g, list, m, now, Math.max(0, list.size() - live.size()));
            if (animating(c.shapes, now)) {
                c.repaint(40);
            }
        } catch (RuntimeException e) {
            // the lists changed while we looked (another thread): the next paint draws it
        }
    }

    /** The strokes to outline: finished ones (oldest first) and the ones being drawn */
    static List<AlcShape> pick(int m, List<AlcShape> done, List<AlcShape> live, long now) {
        ArrayList<AlcShape> out = new ArrayList<AlcShape>();
        long recent = recentMs;
        if (m == OFF) {
            return out;
        }
        if (m == ALL) {
            int room = Math.max(0, MAX - live.size());
            for (int i = Math.max(0, done.size() - room); i < done.size(); i++) {
                out.add(done.get(i));
            }
        } else {
            for (int i = done.size() - 1; i >= 0; i--) {
                AlcShape s = done.get(i);
                if (s.born > 0 && now - s.born <= recent) {
                    out.add(0, s);
                } else if (s.born > 0 && now - s.born > recent + 60000) {
                    break; // strokes are in order: everything before is older still
                }
            }
        }
        for (int i = 0; i < live.size() && out.size() < MAX; i++) {
            out.add(live.get(i));
        }
        return out;
    }

    /** 1 = full outline, 0 = none */
    static float fade(int m, long born, long now) {
        if (m == ALL) {
            return 1f;
        }
        long age = now - born, recent = recentMs, fadeMs = Math.min(FADE_MS, recent / 2);
        if (age > recent) {
            return 0f;
        }
        long left = recent - age;
        return left >= fadeMs ? 1f : Math.max(0f, left / (float) fadeMs);
    }

    static void paint(Graphics2D g, List<AlcShape> list, int m, long now) {
        paint(g, list, m, now, list.size());
    }

    /** Draws the outline: a faint dark halo with a thin cyan line on top, so it shows on any colour.
     *  list[liveFrom..] are strokes still being drawn: always full, however long they take. */
    static void paint(Graphics2D g, List<AlcShape> list, int m, long now, int liveFrom) {
        if (list.isEmpty()) {
            return;
        }
        List<Line> lines = new ArrayList<Line>();
        int corners = 0;
        for (int i = 0; i < list.size(); i++) {
            AlcShape s = list.get(i);
            if (s == null || s.path() == null) {
                continue;
            }
            float f = i >= liveFrom || s.born <= 0 ? 1f : fade(m, Math.min(s.born, now), now);
            // brushes made of many thin lines: fainter and no halo, so they add up to a
            // soft band instead of hiding the picture
            boolean thin = s.style == AlcConstants.STYLE_STROKE && s.lineWidth < 3f;
            f *= thin ? 0.35f : 1;
            if (f <= 0f) {
                continue;
            }
            Line l = new Line();
            l.path = s.drawPath();   // Kinseam Motion: where any carry puts it
            l.mirror = s.mirror;
            l.halo = !thin;
            l.fade = f;
            lines.add(l);
            int times = l.mirror == null ? 1 : 1 + l.mirror.length;
            for (java.awt.geom.PathIterator it = l.path.getPathIterator(null); !it.isDone() && corners < MANY; it.next()) {
                corners += times;
            }
        }
        if (corners < MANY || !shared || !strips(g, lines)) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                draw(g2, lines);
            } finally {
                g2.dispose();
            }
        }
    }

    /** one stroke's outline, as it is this frame */
    private static final class Line {

        java.awt.geom.GeneralPath path;
        AffineTransform[] mirror;
        boolean halo;
        float fade;
    }

    /** from so many corners on, the outline is drawn in strips, side by side: one long line of glass has thousands */
    private static final int MANY = 1200;
    /** (off: for the tests) */
    static boolean shared = true;
    /** what the strips are drawn in, kept from frame to frame */
    private static java.awt.image.BufferedImage sheet;

    /** Draw it in strips on the drawing threads, then put them on the canvas. false: it can't be done here */
    private static synchronized boolean strips(Graphics2D g, final List<Line> lines) {
        final AffineTransform to = g.getTransform();
        java.awt.Rectangle clip = g.getClipBounds();
        if (clip == null) {
            return false;
        }
        // the pixels it covers
        java.awt.geom.Rectangle2D all = null;
        for (Line l : lines) {
            java.awt.geom.Rectangle2D b = l.path.getBounds2D();
            b = new java.awt.geom.Rectangle2D.Double(b.getX() - 3, b.getY() - 3, b.getWidth() + 6, b.getHeight() + 6);
            java.awt.geom.Rectangle2D whole = b;
            for (int i = 0; l.mirror != null && i < l.mirror.length; i++) {
                whole = whole.createUnion(l.mirror[i].createTransformedShape(b).getBounds2D());
            }
            all = all == null ? whole : all.createUnion(whole);
        }
        if (all == null) {
            return true;
        }
        final java.awt.Rectangle on = to.createTransformedShape(all.createIntersection(clip)).getBounds();
        on.grow(1, 1);
        if (!all.intersects(clip)) {
            return true;
        }
        if ((long) on.width * on.height > 40000000L) {
            return false;
        }
        if (sheet == null || sheet.getWidth() < on.width || sheet.getHeight() < on.height) {
            sheet = new java.awt.image.BufferedImage(Math.max(on.width, sheet == null ? 0 : sheet.getWidth()), Math.max(on.height, sheet == null ? 0 : sheet.getHeight()),
                    java.awt.image.BufferedImage.TYPE_INT_ARGB_PRE);
        }
        final java.awt.image.BufferedImage im = sheet;
        final int count = Math.max(1, Math.min(24, on.height / 32));
        AlcParallel.forEach(count, new java.util.function.IntConsumer() {

            @Override
            public void accept(int k) {
                int top = on.height * k / count, high = on.height * (k + 1) / count - top;
                Graphics2D g2 = im.getSubimage(0, top, on.width, high).createGraphics();
                try {
                    g2.setComposite(java.awt.AlphaComposite.Clear);
                    g2.fillRect(0, 0, on.width, high);
                    g2.setComposite(java.awt.AlphaComposite.SrcOver);
                    g2.translate(-on.x, -on.y - top);
                    g2.transform(to);
                    draw(g2, lines);
                } finally {
                    g2.dispose();
                }
            }
        });
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setTransform(new AffineTransform());
            g2.drawImage(im, on.x, on.y, on.x + on.width, on.y + on.height, 0, 0, on.width, on.height, null);
        } finally {
            g2.dispose();
        }
        return true;
    }

    private static void draw(Graphics2D g2, List<Line> lines) {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        for (int pass = 0; pass < 2; pass++) {
            g2.setStroke(pass == 0 ? DARK : LIGHT);
            for (Line l : lines) {
                if (pass == 0 && !l.halo) {
                    continue;
                }
                // a faint dark halo, then a thin cyan line: reads as a guide, not as part of the picture
                int alpha = Math.round((pass == 0 ? 90 : 190) * l.fade);
                g2.setColor(pass == 0 ? new Color(0, 0, 0, alpha) : new Color(80, 230, 255, alpha));
                g2.draw(l.path);
                if (l.mirror != null) {
                    AffineTransform saved = g2.getTransform();
                    for (AffineTransform t : l.mirror) {
                        g2.transform(t);
                        g2.draw(l.path);
                        g2.setTransform(saved);
                    }
                }
            }
        }
    }
}
