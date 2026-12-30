/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Kinseam: the little picture above a node: what the brush has made up to there, on the test stroke.
 * The stroke has worked it all out already; this only draws it, and keeps it until it changes.
 */
class AlcNodePreview {

    /** the widest a picture is made, in pixels; how many levels of a signal it keeps: 4 seconds */
    static final int WIDEST = 640, PAST = 60;
    private static final double STEP_MS = 4000.0 / PAST;
    private static final int SAMPLES = 120, STRIPS = 32;

    final String id;
    private final float[] past = new float[PAST];
    private int pasts;
    private boolean moved;
    private double ticked;
    private BufferedImage image;
    private String words = "";
    // what the picture was drawn from
    private AlcGraphRun of;
    private long stamp;
    private Rectangle2D view;
    private Color canvas;
    // for All
    private long last;
    private boolean drawn;

    AlcNodePreview(String id) {
        this.id = id;
    }

    /** the picture as it is, or null */
    BufferedImage image() {
        return image;
    }

    /** What to write over the picture when there is nothing to see in it, or "" */
    String words() {
        return words;
    }

    // ---------------------------------------------------------------- what there is

    /** the Brush has no Op of its own */
    private boolean whole(AlcGraphRun run) {
        return run != null && id.equals(run.brush);
    }

    private long stamp(AlcGraphRun run) {
        AlcGraphNodes.Op o = run == null ? null : run.op(id);
        return whole(run) ? run.brushStamp() : o == null ? -1 : o.stamp;
    }

    /** a level that is the same all over the stroke is shown as it was lately */
    private static boolean level(AlcGraphNodes.Op o) {
        return o instanceof AlcGraphNodes.Sig && ((AlcGraphNodes.Sig) o).uniform;
    }

    /** is it drawn on the canvas's own colour? */
    private boolean onCanvas(AlcGraphRun run) {
        return whole(run) || run != null && run.op(id) instanceof AlcGraphNodes.Layer;
    }

    /** A frame: a signal's level is noted */
    void tick(AlcGraphRun run, long now) {
        AlcGraphNodes.Op o = run == null ? null : run.op(id);
        if (!level(o) || run.ink.n < 1) {
            return;
        }
        float v = number(((AlcGraphNodes.Sig) o).at(run.mid));
        boolean same = pasts == PAST;
        for (int i = 0; i < pasts && same; i++) {
            same = past[i] == v;
        }
        moved |= !same;
        // ticks don't come evenly: each stands for the time it took, and what is over goes to the next
        double due = pasts == 0 ? 1 : (now - ticked) / STEP_MS;
        int steps = (int) Math.max(0, Math.min(PAST, Math.round(due)));
        ticked = due < 0 || due > PAST ? now : ticked + (pasts == 0 ? now - ticked : steps * STEP_MS);
        if (steps == 0) {   // too soon for another: a hit isn't lost
            past[pasts - 1] = Math.max(past[pasts - 1], v);
        }
        for (int i = 0; i < steps; i++) {
            if (pasts == PAST) {
                System.arraycopy(past, 1, past, 0, PAST - 1);
                pasts--;
            }
            past[pasts++] = v;
        }
    }

    private static float number(float v) {
        return Float.isNaN(v) || Float.isInfinite(v) ? 0 : v;
    }

    /** Would the picture be another one now? */
    boolean stale(AlcGraphRun run, Rectangle2D view, Color canvas, int wide, int high) {
        return changed(run, view, canvas) || image.getWidth() != wide(wide) || image.getHeight() != high(high);
    }

    private boolean changed(AlcGraphRun run, Rectangle2D view, Color canvas) {
        return image == null || run != of || stamp(run) != stamp || !view.equals(this.view) || onCanvas(run) && !canvas.equals(this.canvas)
                || moved && level(run == null ? null : run.op(id));
    }

    private static int wide(int w) {
        return Math.max(8, Math.min(WIDEST, w));
    }

    private static int high(int h) {
        return Math.max(5, Math.min(WIDEST * 10 / 16, h));
    }

    /** The picture, drawn again only if it would be another one. view: the part of the stroke's space to show */
    BufferedImage picture(AlcGraphRun run, Rectangle2D view, Color canvas, int wide, int high, long now) {
        if (stale(run, view, canvas, wide, high)) {
            words = words(run);
            image = draw(run, view, canvas, wide(wide), high(high));
            of = run;
            stamp = stamp(run);
            this.view = view;
            this.canvas = canvas;
            moved = false;
            last = now;
            drawn = true;
        }
        return image;
    }

    private String words(AlcGraphRun run) {
        AlcGraphNodes.Op o = run == null ? null : run.op(id);
        if (run == null || o == null && !whole(run)) {
            return "";
        } else if (run.ink.n < 1) {
            return "Draw a stroke";
        } else if (whole(run)) {
            return run.layers() == 0 ? "Nothing plugged in" : "";
        } else if (o.failed != null) {
            return "Stopped working";
        } else if (o instanceof AlcGraphNodes.Sig || o instanceof AlcGraphNodes.Col || o instanceof AlcGraphNodes.Pen) {
            return "";
        } else if (o instanceof AlcGraphNodes.Drawn && !((AlcGraphNodes.Drawn) o).has()) {
            return "No drawing yet";
        }
        return o.in.get("a") == null ? "Nothing plugged in" : "";
    }

    // ---------------------------------------------------------------- drawing it

    BufferedImage draw(AlcGraphRun run, Rectangle2D view, Color canvas, int wide, int high) {
        BufferedImage b = new BufferedImage(wide, high, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = b.createGraphics();
        try {
            g.setColor(onCanvas(run) ? canvas : AlcNodeSkin.WELL);
            g.fillRect(0, 0, wide, high);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            AlcGraphNodes.Op o = run == null ? null : run.op(id);
            if (run == null || run.ink.n < 1 || o != null && o.failed != null) {
                return b;
            } else if (o instanceof AlcGraphNodes.Sig) {
                line(g, run, (AlcGraphNodes.Sig) o, wide, high);
                return b;
            } else if (o instanceof AlcGraphFill) {   // its pictures, at half their size
                g.scale(0.5, 0.5);
                g.setPaint(((AlcGraphFill) o).paint(255, 0, 0));
                g.fillRect(0, 0, wide * 2, high * 2);
                return b;
            } else if (o instanceof AlcGraphNodes.Col) {
                strip(g, run, (AlcGraphNodes.Col) o, wide, high);
                return b;
            }
            double k = Math.min(wide / view.getWidth(), high / view.getHeight());
            g.translate(wide / 2.0, high / 2.0);
            g.scale(k, k);
            g.translate(-view.getCenterX(), -view.getCenterY());
            if (whole(run)) {
                pieces(g, run.shown());
            } else if (o != null) {
                pieces(g, o.pieces);
                boolean marks = o.paths.length == 0 || o instanceof AlcGraphCircuit;
                if (o.paths.length > 0 && !marks) {
                    paths(g, o.paths);
                }
                points(g, o.points);
                if (marks) {   // (Grow makes both: its branches show it best)
                    marks(g, o.marks, o instanceof AlcGraphLife.Repeat ? ((AlcGraphLife.Repeat) o).copies() : null);
                }
                extra(g, o.marks, o instanceof AlcGraphLife.Repeat ? ((AlcGraphLife.Repeat) o).copies() : null);
            }
        } finally {
            g.dispose();
        }
        return b;
    }

    private static void pieces(Graphics2D g, List<AlcGraphRun.Piece> l) {
        for (AlcGraphRun.Piece p : l) {
            p.paint(g);
        }
    }

    private static void paths(Graphics2D g, AlcGraphParts.Path[] l) {
        Path2D.Float d = new Path2D.Float();
        for (AlcGraphParts.Path a : l) {
            for (int i = 0; i < a.n; i++) {
                if (i == 0) {
                    d.moveTo(a.xs[0], a.ys[0]);
                }
                if (i > 0 || a.n == 1) {
                    d.lineTo(a.xs[i], a.ys[i]);
                }
            }
        }
        g.setColor(AlcNodeSkin.PATH);
        g.setStroke(new BasicStroke(6, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(d);
    }

    private static void points(Graphics2D g, AlcGraphParts.Points q) {
        g.setColor(AlcNodeSkin.POINTS);
        for (int i = 0; i < q.n; i++) {
            g.fill(new Ellipse2D.Float(q.xs[i] - 6, q.ys[i] - 6, 12, 12));
        }
    }

    private static void marks(Graphics2D g, AlcGraphParts.Marks m, AlcCopies.Set copies) {
        if (m == null) {
            return;
        }
        int n = m.count();
        g.setColor(AlcNodeSkin.MARKS);
        if (m.parts() == 0) {
            GeneralPath d = new GeneralPath(GeneralPath.WIND_NON_ZERO);
            for (int i = 0; i < n; i++) {
                m.draw(i, d);
            }
            d = copies == null ? d : AlcCopies.apply(d, copies);
            if (Float.isNaN(m.width())) {
                g.fill(d);
            } else {
                g.setStroke(new java.awt.BasicStroke(m.width()));
                g.draw(d);
            }
            return;
        }
        for (int s = 0; s < m.sets(); s++) {   // as a Layer puts them together
            for (int j = 0; j < m.parts(); j++) {
                GeneralPath d = new GeneralPath(GeneralPath.WIND_NON_ZERO);
                for (int i = 0; i < n; i++) {
                    if (m.set(i) == s) {
                        m.drawPart(i, j, d);
                    }
                }
                Color c = m.part(j).colour == null ? AlcNodeSkin.MARKS : m.part(j).colour;
                g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, Math.min(255, m.part(j).alpha))));
                g.fill(d);
            }
        }
    }

    /** a sparkle, a glow, the heavier lines of a map */
    private static void extra(Graphics2D g, AlcGraphParts.Marks m, AlcCopies.Set copies) {
        AlcGraphParts.Extra x = m == null ? null : m.extra();
        if (x == null) {
            return;
        }
        Color c = AlcLab.mix(AlcNodeSkin.MARKS, Color.WHITE, x.white);
        g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, Math.min(255, Math.round(255 * x.alpha)))));
        java.awt.Shape d = copies == null ? x.path : AlcCopies.apply(x.path, copies);
        if (Float.isNaN(x.width)) {
            g.fill(d);
        } else {
            g.setStroke(new BasicStroke(x.width));
            g.draw(d);
        }
    }

    /** a place u of the way along the stroke, the k-th of a row */
    static void along(AlcGraphParts.Ink ink, float u, int k, AlcGraphParts.At p) {
        p.u = u;
        p.ink = Math.round(u * (ink.n - 1));
        p.x = ink.xs[p.ink];
        p.y = ink.ys[p.ink];
        p.id = p.k = k;
    }

    private void line(Graphics2D g, AlcGraphRun run, AlcGraphNodes.Sig s, int wide, int high) {
        float[] v = new float[SAMPLES];
        int n = SAMPLES;
        if (level(s)) {
            v = past;
            n = pasts;
        } else {
            AlcGraphParts.At p = new AlcGraphParts.At();
            for (int i = 0; i < n; i++) {
                along(run.ink, i / (n - 1f), i, p);
                v[i] = number(s.at(p));
            }
        }
        float top = 1, low = 0;
        for (int i = 0; i < n; i++) {
            top = Math.max(top, v[i]);
            low = Math.min(low, v[i]);
        }
        double x0 = wide * 0.03, w = wide * 0.94, y0 = high * 0.92, h = high * 0.84;
        double zero = y0 + low / (top - low) * h;
        g.setColor(AlcTheme.line());
        g.setStroke(new BasicStroke(Math.max(1f, wide / 200f)));
        g.draw(new java.awt.geom.Line2D.Double(x0, zero, x0 + w, zero));
        Path2D.Double d = new Path2D.Double();
        int most = level(s) ? PAST : n;
        for (int i = 0; i < n; i++) {
            double x = x0 + w * (most - n + i) / (most - 1), y = y0 - (v[i] - low) / (top - low) * h;
            if (i == 0) {
                d.moveTo(x, y);
            }
            if (i > 0 || n == 1) {
                d.lineTo(x, y);
            }
        }
        g.setColor(AlcNodeSkin.SIGNAL);
        g.setStroke(new BasicStroke(Math.max(1.5f, wide / 100f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(d);
    }

    private static void strip(Graphics2D g, AlcGraphRun run, AlcGraphNodes.Col c, int wide, int high) {
        AlcGraphParts.At p = new AlcGraphParts.At();
        for (int i = 0; i < STRIPS; i++) {
            along(run.ink, i / (STRIPS - 1f), i, p);
            Color k = c.at(p);
            g.setColor(k == null ? AlcNodeSkin.WELL : k);
            int x = wide * i / STRIPS;
            g.fillRect(x, 0, wide * (i + 1) / STRIPS - x, high);
        }
    }

    // ---------------------------------------------------------------- all of them

    /** The open previews. They take turns, so a heavy brush slows the pictures down and not the drawing */
    static class All {

        /** the most a tick spends on pictures; then they all rest this many times as long as that took */
        static final double SHARE_MS = 4, REST = 10;
        private final Map<String, AlcNodePreview> open = new HashMap<String, AlcNodePreview>();
        private Map<String, Dimension> before = new HashMap<String, Dimension>();
        private long rested, began;

        AlcNodePreview make(String id) {
            return new AlcNodePreview(id);
        }

        /** null: it isn't open, or it is so new that nothing is drawn yet */
        AlcNodePreview get(String id) {
            return open.get(id);
        }

        /** A frame. want: each open one > the size it is shown at, in pixels. Gives the ones drawn again */
        Set<String> tick(AlcGraphRun run, Map<String, Dimension> want, Rectangle2D view, Color canvas, long now) {
            open.keySet().retainAll(want.keySet());
            boolean resting = now >= began && now < rested;   // unless the clock was set back
            List<AlcNodePreview> due = new ArrayList<AlcNodePreview>();
            for (Map.Entry<String, Dimension> e : want.entrySet()) {
                AlcNodePreview p = open.get(e.getKey());
                if (p == null) {
                    open.put(e.getKey(), p = make(e.getKey()));
                }
                p.tick(run, now);
                Dimension d = e.getValue();   // null: it is out of sight
                boolean still = d != null && d.equals(before.get(e.getKey()));   // not while the zoom turns
                if (!resting && d != null && (still || p.image == null || p.changed(run, view, canvas)) && p.stale(run, view, canvas, d.width, d.height)) {
                    due.add(p);
                }
            }
            before = new HashMap<String, Dimension>(want);
            Collections.sort(due, new Comparator<AlcNodePreview>() {

                public int compare(AlcNodePreview a, AlcNodePreview b) {
                    return a.drawn != b.drawn ? a.drawn ? 1 : -1 : Long.compare(a.last, b.last);   // the one that waited longest first
                }
            });
            Set<String> l = new TreeSet<String>();
            long t0 = System.nanoTime();
            for (AlcNodePreview p : due) {
                if (!l.isEmpty() && System.nanoTime() - t0 >= SHARE_MS * 1e6) {
                    break;
                }
                Dimension d = want.get(p.id);
                p.picture(run, view, canvas, d.width, d.height, now);
                l.add(p.id);
            }
            if (!l.isEmpty()) {
                began = now;
                rested = now + Math.round(REST * (System.nanoTime() - t0) / 1e6);
            }
            return l;
        }
    }
}
