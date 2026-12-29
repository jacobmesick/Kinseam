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
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * Kinseam puppets as the artist sees them, never the audience: the outlines of the parts, their pivots and joints, what
 * is being drawn - and one layer alone, lying still to be painted on while the show goes on moving.
 */
final class AlcPuppetView {

    private AlcPuppetView() {
    }

    private static BufferedImage layer;
    private static long layerSig, layerAt, layerCost;

    /** Another layer is painted on: its picture is made anew */
    static void forget() {
        layerSig = 0;
        layerAt = 0;
    }

    // ---------------------------------------------------------------- over the whole canvas

    static void over(Graphics2D g0, AlcCanvas c) {
        AlcPuppets u = AlcPuppets.get();
        if (!u.active() && u.mode() == AlcPuppets.BRUSH) {
            return;
        }
        Graphics2D g = (Graphics2D) g0.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            AlcPuppet p = u.puppet();
            boolean hands = u.mode() == AlcPuppets.PIVOT || u.mode() == AlcPuppets.MOVE;
            if (!u.isHidden()) {
                for (AlcPuppet.Node n : p.nodes) {
                    if (n.isPart()) {
                        outline(g, n, u.rig.state(n.id).m, n == u.chosen() ? 1f : n.seen ? 0.25f : 0.55f, n.seen);
                    }
                }
            }
            if (hands || !u.isHidden() && u.mode() == AlcPuppets.DRAW) {
                for (AlcPuppet.Node n : p.nodes) {
                    if (n.isPart()) {
                        AlcPuppet.Node q = p.parent(n);
                        Point2D a = at(u, n, n.px, n.py);
                        if (q != null) {
                            Point2D b = at(u, q, q.px, q.py);
                            g.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[]{2, 5}, 0));
                            g.setColor(tint(AlcTheme.GOLD, 0.7f));
                            g.draw(new Line2D.Double(a, b));
                        }
                        dot(g, a, n == u.chosen());
                    }
                }
            }
            drawing(g, u, c);
            word(g, u, c);
        } finally {
            g.dispose();
        }
    }

    private static Point2D at(AlcPuppets u, AlcPuppet.Node n, double x, double y) {
        return u.rig.state(n.id).m.transform(new Point2D.Double(x, y), null);
    }

    static Color tint(Color c, float a) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.round(255 * a));
    }

    private static void outline(Graphics2D g, AlcPuppet.Node n, AffineTransform m, float strong, boolean seen) {
        Shape s = m.createTransformedShape(n.mask().whole);
        if (!seen) {
            g.setColor(tint(AlcTheme.SEAFOAM, 0.05f));
            g.fill(s);
        }
        g.setStroke(new BasicStroke(3.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));   // dark under light: it shows on any background
        g.setColor(new Color(0, 0, 0, Math.round(70 * strong)));
        g.draw(s);
        g.setStroke(new BasicStroke(strong == 1 ? 1.7f : 1.1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(tint(strong == 1 ? AlcTheme.GOLD : AlcTheme.SEAFOAM, strong));
        g.draw(s);
    }

    private static void dot(Graphics2D g, Point2D a, boolean chosen) {
        double r = chosen ? 6 : 4;
        g.setStroke(new BasicStroke(1.4f));
        g.setColor(new Color(0, 0, 0, 150));
        g.fill(new Ellipse2D.Double(a.getX() - r - 1, a.getY() - r - 1, 2 * r + 2, 2 * r + 2));
        g.setColor(AlcTheme.GOLD);
        if (chosen) {
            g.draw(new Ellipse2D.Double(a.getX() - r, a.getY() - r, 2 * r, 2 * r));
            g.draw(new Line2D.Double(a.getX() - 11, a.getY(), a.getX() + 11, a.getY()));
            g.draw(new Line2D.Double(a.getX(), a.getY() - 11, a.getX(), a.getY() + 11));
        } else {
            g.fill(new Ellipse2D.Double(a.getX() - r + 1, a.getY() - r + 1, 2 * r - 2, 2 * r - 2));
        }
    }

    /** the outline the pen is drawing */
    private static void drawing(Graphics2D g, AlcPuppets u, AlcCanvas c) {
        AlcPuppets.Gesture q = u.gesture();
        if (q == null || q.line.size() < 2) {
            return;
        }
        Path2D.Float l = new Path2D.Float();
        l.moveTo(q.line.get(0).x, q.line.get(0).y);
        for (Point2D.Float a : q.line) {
            l.lineTo(a.x, a.y);
        }
        g.setStroke(new BasicStroke(4, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(0, 0, 0, 120));
        g.draw(l);
        g.setStroke(new BasicStroke(2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(c.getColor());
        g.draw(l);
    }

    /** where the reverse of what is painted on this layer goes */
    private static String reverse(AlcPuppets u) {
        AlcPuppet.Node n = u.symmetry() ? u.puppet().part(u.only()) : null, q = n == null ? null : u.puppet().mate(n);
        return q == null ? "" : q == n ? ", on both sides of its pivot" : ". The reverse goes on " + q.title();
    }

    /** what the pen does when it isn't painting, in a corner */
    private static void word(Graphics2D g, AlcPuppets u, AlcCanvas c) {
        String s = u.mode() == AlcPuppets.MOVE ? "Puppeteer: drag a part"
                : u.mode() == AlcPuppets.DRAW ? "Draw a part: a loop is a shape, a line is a limb. Start on the part it hangs on"
                : u.mode() == AlcPuppets.PIVOT ? "Pivot: put the point a part turns round" : u.layerView() ? "Painting on: " + u.onlyName() + reverse(u) : null;
        if (s == null) {
            return;
        }
        g.setFont(AlcTheme.font(java.awt.Font.PLAIN, 12f));
        int w = g.getFontMetrics().stringWidth(s), y = c.getVisibleRect().height - 34;
        g.setColor(new Color(10, 16, 14, 190));
        g.fillRoundRect(12, y, w + 22, 24, 12, 12);
        g.setColor(AlcTheme.GOLD);
        g.drawString(s, 23, y + 16);
    }

    // ---------------------------------------------------------------- one layer

    /** Strokes of the layer in front of the artist, and what is there in reverse. at: from where each was drawn to its place on the layer */
    private static void on(AlcShape s, String only, AlcPuppet p, List<AlcShape> to, List<AffineTransform> at) {
        AlcLivingDrawing.Stroke d = s.drawn;
        String part = d == null ? null : d.part;
        if (only.length() == 0 ? part == null || p.part(part) == null : only.equals(part)) {
            to.add(s);
            at.add(d == null || d.turn == null ? new AffineTransform() : d.turn);
        }
        if (d != null && d.twin != null && d.twin.equals(only)) {
            AffineTransform a = new AffineTransform(d.twinBy);
            if (d.turn != null) {
                a.concatenate(d.turn);
            }
            to.add(s.reverse());
            at.add(a);
        }
    }

    static void layer(Graphics2D g, AlcCanvas c, int w, int h) {
        AlcPuppets u = AlcPuppets.get();
        AlcPuppet p = u.puppet();
        String only = u.only();
        AlcPuppet.Node n = only.length() == 0 ? null : p.part(only);
        AffineTransform place = u.layerPlace(c);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        if (!u.isHidden()) {
            if (n != null) {
                if (n.seen) {
                    AffineTransform was = g.getTransform();
                    g.transform(place);
                    for (AlcPuppet.Art a : n.art) {
                        g.setColor(new Color(a.colour.getRed(), a.colour.getGreen(), a.colour.getBlue(), a.alpha));
                        g.fill(a.path);
                    }
                    g.setTransform(was);
                }
                for (AlcPuppet.Node q : p.nodes) {
                    if (q.isPart() && q != n && p.parent(q) == n) {
                        outline(g, q, place, 0.18f, true);   // what hangs on it, faintly: where things meet
                    }
                }
            } else {
                for (AlcPuppet.Node q : p.nodes) {
                    if (q.isPart()) {
                        outline(g, q, u.rig.state(q.id).m, 0.18f, true);
                    }
                }
            }
        }
        List<AlcShape> done = new ArrayList<AlcShape>(), now = new ArrayList<AlcShape>();
        List<AffineTransform> doneAt = new ArrayList<AffineTransform>(), nowAt = new ArrayList<AffineTransform>();
        long sig = 17 + w * 31L + h;
        for (AlcShape s : c.shapes) {
            int had = done.size();
            on(s, only, p, done, doneAt);
            for (; had < done.size(); had++) {
                sig = ((sig * 31 + System.identityHashCode(done.get(had))) * 31 + s.ownChanges()) * 31 + doneAt.get(had).hashCode();
            }
        }
        for (List<AlcShape> l : java.util.Arrays.asList(c.createShapes, c.affectShapes)) {
            for (AlcShape s : l) {
                on(s, only, p, now, nowAt);
            }
        }
        long t0 = System.nanoTime();
        // a heavy layer is drawn less often: the pen and the show come first
        if (layer == null || layer.getWidth() != w || layer.getHeight() != h || sig != layerSig && t0 - layerAt > layerCost * 3) {
            if (layer == null || layer.getWidth() != w || layer.getHeight() != h) {
                layer = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
            }
            Graphics2D q = layer.createGraphics();
            q.setComposite(java.awt.AlphaComposite.Clear);
            q.fillRect(0, 0, w, h);
            q.dispose();
            Object[][] was = look(done, doneAt, n == null ? null : place);
            try {
                AlcParallel.paint(layer, done, c.isSmoothing(), 0, 0);
            } finally {
                back(done, was);
            }
            layerSig = sig;
            layerAt = System.nanoTime();
            layerCost = layerAt - t0;
        } else if (sig != layerSig) {
            c.repaint(20);
        }
        g.drawImage(layer, 0, 0, null);
        Object[][] was = look(now, nowAt, n == null ? null : place);
        try {
            for (AlcShape s : now) {
                AlcParallel.drawShape(g, s);
            }
        } finally {
            back(now, was);
        }
        if (n != null && !u.isHidden()) {
            outline(g, n, place, 0.8f, true);
            dot(g, place.transform(new Point2D.Float(n.px, n.py), null), u.mode() == AlcPuppets.PIVOT);
        }
        drawing(g, u, c);
        audience(g, c, w, h);
        word(g, u, c);
    }

    private static Object[][] look(List<AlcShape> l, List<AffineTransform> at, AffineTransform from) {
        if (from == null) {
            return null;
        }
        Object[][] was = new Object[l.size()][];
        for (int i = 0; i < was.length; i++) {
            AffineTransform a = from;
            if (!at.get(i).isIdentity()) {
                a = new AffineTransform(from);
                a.concatenate(at.get(i));
            }
            was[i] = l.get(i).lookFrom(a);
        }
        return was;
    }

    private static void back(List<AlcShape> l, Object[][] was) {
        for (int i = 0; was != null && i < was.length; i++) {
            l.get(i).lookBack(was[i]);
        }
    }

    /** The whole show, small, in the corner */
    private static void audience(Graphics2D g0, AlcCanvas c, int w, int h) {
        int iw = Math.max(200, Math.round(w * 0.24f)), ih = Math.round(iw * h / (float) Math.max(1, w)), x = w - iw - 14, y = h - ih - 14;
        Graphics2D g = (Graphics2D) g0.create();
        try {
            g.setColor(new Color(0, 0, 0, 90));
            g.fillRoundRect(x - 4, y - 22, iw + 8, ih + 26, 10, 10);
            g.setFont(AlcTheme.font(java.awt.Font.PLAIN, 11f));
            g.setColor(AlcTheme.BONE);
            g.drawString("The audience sees", x + 3, y - 7);
            g.clipRect(x, y, iw, ih);
            g.setColor(c.getBackgroundColor());
            g.fillRect(x, y, iw, ih);
            Image pic = c.getCanvasImage();
            if (pic != null) {
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.drawImage(pic, x, y, iw, ih, null);
            }
            g.translate(x, y);
            g.scale(iw / (double) w, ih / (double) h);
            for (AlcShape s : c.liveOver()) {
                AlcParallel.drawShape(g, s);
            }
        } finally {
            g.dispose();
        }
    }
}
