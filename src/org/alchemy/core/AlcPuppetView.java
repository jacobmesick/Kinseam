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
    /** the card draws the next picture of the layer into the spare one, while this one shows */
    private static BufferedImage spare;
    private static java.util.concurrent.Future<Boolean> coming;
    private static long comingSig;
    /** the strokes in the picture that shows, and in the one that is coming */
    private static java.util.Set<AlcShape> has = none(), willHave = none();
    private static boolean cardCant;
    /** another layer: the picture that shows is not of this one */
    private static boolean fresh = true;

    private static java.util.Set<AlcShape> none() {
        return java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<AlcShape, Boolean>());
    }

    /** Another layer is painted on: its picture is made anew */
    static void forget() {
        layerSig = 0;
        layerAt = 0;
        has = none();
        cardCant = false;
        fresh = true;
    }

    /** The picture the card was drawing is ready: show it */
    private static void collect(boolean wait) {
        if (coming == null || !wait && !coming.isDone()) {
            return;
        }
        boolean ok = false;
        try {
            ok = coming.get();
        } catch (Exception e) {
            System.err.println("Kinseam GPU: the layer view is drawn on the processor - " + e);
        }
        coming = null;
        if (!ok) {
            cardCant = true;
            layerSig = 0;
            return;
        }
        BufferedImage b = layer;
        layer = spare;
        spare = b;
        layerSig = comingSig;
        layerCost = 0;
        has = willHave;
    }

    /** The layer's picture from the card, a frame behind at most. False: the processor should draw it */
    private static boolean fromCard(final AlcCanvas c, List<AlcShape> done, List<AffineTransform> at, AffineTransform from, long sig, int w, int h) {
        collect(fresh);
        if (fresh) {
            layerSig = 0;
            has = none();
        }
        if (cardCant || !AlcGpu.isActive()) {
            collect(true);
            has = none();
            return false;
        }
        boolean fits = layer != null && layer.getWidth() == w && layer.getHeight() == h;
        if (sig != layerSig && coming == null) {
            if (spare == null || spare.getWidth() != w || spare.getHeight() != h) {
                spare = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
            }
            Object[][] was = look(done, at, from);
            try {
                coming = AlcGpu.beside(c, done, spare);
            } finally {
                back(done, was);
            }
            if (coming == null) {
                has = none();
                return false;
            }
            comingSig = sig;
            willHave = none();
            willHave.addAll(done);
        }
        int missing = 0;
        for (AlcShape s : done) {
            missing += has.contains(s) ? 0 : 1;
        }
        if (coming != null && (!fits || fresh || missing > 40)) {
            collect(true);   // nothing to show yet
            if (cardCant) {
                has = none();
                return false;
            }
        }
        fresh = false;
        if (sig != layerSig) {
            lookAgain(c);
        }
        return true;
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
                List<Outline> l = new ArrayList<Outline>();
                for (AlcPuppet.Node n : p.nodes) {
                    if (n.isPart()) {
                        l.add(ready(g, n, u.rig.state(n.id).m, n == u.chosen() ? 1f : n.seen ? 0.25f : 0.55f, n.seen));
                    }
                }
                if (draw(g, l)) {
                    lookAgain(c);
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

    /** A part's outline as a small picture, drawn beside the Swing thread and only when the part has moved */
    private static final class Outline implements Runnable {

        // what is wanted
        private Shape whole;
        private AffineTransform m, to;
        private float strong;
        private boolean seen;
        private java.awt.Rectangle clip;
        // the picture that shows, and what it is of
        private BufferedImage im;
        private int x, y, w, h;
        private AffineTransform imAt;

        /** the next picture, while a drawing thread is at it */
        private Outline next;
        private java.util.concurrent.Future<?> job;

        private static Outline of(Shape whole, AffineTransform m, AffineTransform to, float strong, boolean seen, java.awt.Rectangle clip) {
            Outline o = new Outline();
            o.whole = whole;
            o.m = m;
            o.to = to;
            o.strong = strong;
            o.seen = seen;
            o.clip = clip;
            return o;
        }

        /** the same outline, if somewhere else */
        private boolean like(Outline o) {
            return whole == o.whole && strong == o.strong && seen == o.seen && to.equals(o.to) && clip.equals(o.clip);
        }

        /** Bring in the picture that was being drawn. False: it isn't ready */
        private boolean take(boolean wait) {
            if (job == null || !wait && !job.isDone()) {
                return false;
            }
            try {
                job.get();
                BufferedImage was = im;
                im = next.im;
                x = next.x;
                y = next.y;
                w = next.w;
                h = next.h;
                imAt = next.m;
                next.im = was == im ? null : was;   // drawn over next time (never the one that shows: after a zoom the two were one)
            } catch (Exception e) {
                System.err.println("Kinseam puppets: an outline could not be drawn - " + e);
                imAt = m;
            }
            job = null;
            return true;
        }

        public void run() {
            w = h = 0;
            Shape s = m.createTransformedShape(whole);
            double k = Math.sqrt(Math.abs(to.getDeterminant()));
            java.awt.Rectangle b = to.createTransformedShape(s).getBounds();
            int more = (int) Math.ceil(3 * k) + 2;
            b.grow(more, more);
            b = b.intersection(clip);
            if (b.isEmpty()) {
                return;
            }
            x = b.x;
            y = b.y;
            w = b.width;
            h = b.height;
            if (im == null || im.getWidth() < w || im.getHeight() < h) {
                im = new BufferedImage(w + 32, h + 32, BufferedImage.TYPE_INT_ARGB_PRE);   // (room to turn)
            }
            Graphics2D g = im.createGraphics();
            try {
                g.clipRect(0, 0, w, h);
                g.setComposite(java.awt.AlphaComposite.Clear);
                g.fillRect(0, 0, w, h);
                g.setComposite(java.awt.AlphaComposite.SrcOver);
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.translate(-x, -y);
                g.transform(to);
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
            } finally {
                g.dispose();
            }
        }
    }

    private static final java.util.Map<AlcPuppet.Node, Outline> OUTLINES = new java.util.WeakHashMap<AlcPuppet.Node, Outline>();

    private static Outline ready(Graphics2D g, AlcPuppet.Node n, AffineTransform m, float strong, boolean seen) {
        AffineTransform to = g.getTransform();
        java.awt.Rectangle screen = g.getDeviceConfiguration().getBounds();
        double k = Math.max(1, Math.abs(to.getScaleX()));
        java.awt.Rectangle clip = new java.awt.Rectangle(-64, -64, (int) Math.min(16384, screen.width * k) + 128,
                (int) Math.min(16384, screen.height * k) + 128);   // (a picture says its screen has no end)
        Outline want = Outline.of(n.mask().whole, new AffineTransform(m), to, strong, seen, clip), o = OUTLINES.get(n);
        if (o == null || !o.like(want)) {
            if (o != null) {
                o.take(true);
                want.im = o.im;
            }
            o = want;
            OUTLINES.put(n, o);
        }
        o.m = want.m;
        return o;
    }

    /**
     * The outlines as they are ready: a moving part's is a frame behind, just as the card's picture of the strokes is.
     * True: something newer is still to come.
     */
    private static boolean draw(Graphics2D g, List<Outline> l) {
        for (Outline o : l) {
            o.take(false);
            if (o.job == null && !o.m.equals(o.imAt)) {
                BufferedImage old = o.next == null ? null : o.next.im;
                o.next = Outline.of(o.whole, o.m, o.to, o.strong, o.seen, o.clip);
                o.next.im = o.imAt == null ? o.im : old;
                o.job = AlcParallel.workers().submit(o.next, null);
            }
        }
        boolean more = false;
        AffineTransform was = g.getTransform();
        g.setTransform(new AffineTransform());
        for (Outline o : l) {
            if (o.imAt == null) {
                o.take(true);   // nothing to show yet
            }
            if (o.w > 0) {
                g.drawImage(o.im, o.x, o.y, o.x + o.w, o.y + o.h, 0, 0, o.w, o.h, null);
            }
            more |= !o.m.equals(o.imAt);
        }
        g.setTransform(was);
        return more;
    }

    private static javax.swing.Timer look;

    /** If no frame follows, look again: the newest picture must show */
    private static void lookAgain(final AlcCanvas c) {
        if (look == null) {
            look = new javax.swing.Timer(40, new java.awt.event.ActionListener() {

                public void actionPerformed(java.awt.event.ActionEvent e) {
                    c.repaint();
                }
            });
            look.setRepeats(false);
        }
        look.restart();
    }

    private static void outline(Graphics2D g, AlcPuppet.Node n, AffineTransform m, float strong, boolean seen) {
        Outline o = ready(g, n, m, strong, seen);
        if (!o.m.equals(o.imAt)) {
            o.take(true);
            o.imAt = null;   // (these lie still: a new place shows at once)
        }
        draw(g, java.util.Collections.singletonList(o));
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
        boolean card = fromCard(c, done, doneAt, n == null ? null : place, sig, w, h);
        if (card) {
            // strokes finished since that picture was planned: drawn here, else they would blink out for a frame
            for (int i = done.size() - 1; i >= 0; i--) {
                if (!has.contains(done.get(i))) {
                    now.add(0, done.get(i));
                    nowAt.add(0, doneAt.get(i));
                }
            }
        }
        // a heavy layer is drawn less often: the pen and the show come first
        if (card) {
            AlcFrameLog.detail("puppet: one layer, asked of the card", System.nanoTime() - t0);
        } else if (layer == null || layer.getWidth() != w || layer.getHeight() != h || sig != layerSig && t0 - layerAt > layerCost * 3) {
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
