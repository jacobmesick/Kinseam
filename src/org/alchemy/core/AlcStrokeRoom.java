/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Paint;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.prefs.Preferences;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * Kinseam's new engine: how many strokes this computer can move at full speed, and which go when there are more.
 *
 * The room is worked out from the frames as they are: what the strokes take of each, what everything else takes, and so
 * how many more like them would fit. When it runs short, strokes that solid ones cover completely stop being drawn
 * first (nobody can see the difference; they come back if what covers them moves away). If that is not enough the
 * oldest fade out softly and leave the canvas, a few at a time. A recording or living drawing keeps every one of them.
 * Swing thread, but for the covering itself, which is worked out beside it.
 */
public final class AlcStrokeRoom {

    public static AlcStrokeRoom get() {
        return INSTANCE;
    }

    private static final Preferences PREFS = Preferences.userRoot().node("org/alchemy/layers");
    private static final AlcStrokeRoom INSTANCE = new AlcStrokeRoom();   // (after the settings it reads)
    /** never fewer strokes than this, however slow the computer */
    static final int LEAST = 35;
    /** more than this is as good as endless */
    static final int MOST = 5000;
    /** the part of a frame's time that may be used: the rest is for what comes now and then */
    static final float FULL = 0.82f;
    /** each stroke costs a little more the more there are (timed on four brushes): n times as many take n to the power of this */
    private static final double GROWS = 1.1;
    /** covering is worked out from this part of the room on */
    private static final float COVER_FROM = 0.6f;
    private static final int CHECK_MS = 500, FADE_MS = 1500, GO_AT_ONCE = 6;

    /** tests: this much room, whatever the frames say */
    private static final int PRETEND = Integer.getInteger("kinseam.strokeRoom", 0);

    private boolean letGo = PREFS.getBoolean("letGo", true);
    private volatile long strokeNanos, otherNanos;
    private long drawNanos;
    private volatile int frames, late;
    /** strokes that would fit, eased; 0: not known yet */
    private float room;
    private int shown, hidden, over;
    private long lastCheck;

    private AlcStrokeRoom() {
        new Timer(CHECK_MS, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                check();
            }
        }).start();
        new Timer(33, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                fade();
            }
        }).start();
    }

    /** The oldest may leave when there is no more room (the switch in Performance) */
    public boolean isLettingGo() {
        return letGo;
    }

    public void setLettingGo(boolean on) {
        letGo = on;
        PREFS.putBoolean("letGo", on);
    }

    /** Strokes drawn now */
    public int getShown() {
        return shown;
    }

    /** Strokes left out because solid ones cover them */
    public int getHidden() {
        return hidden;
    }

    /** Strokes like these that fit at full speed (0: not known yet, MOST: more than anyone draws) */
    public int getRoom() {
        return Math.round(room);
    }

    /** For the Performance window: what is used and what is left */
    String describe() {
        if (!AlcInk.wanted()) {
            return AlcGpuInk.failure != null ? "The new engine can't run on this graphics card (" + AlcGpuInk.failure + ")" : "The new engine is off";
        }
        int fps = Alchemy.canvas.getMaxFps(), r = getRoom();
        if (shown == 0 || r <= 0) {
            return "New engine: draw a few strokes to see how many fit at " + fps + " FPS";
        }
        StringBuilder b = new StringBuilder("New engine: " + shown + (shown == 1 ? " stroke" : " strokes") + " drawn now. ");
        if (r >= MOST) {
            b.append("Strokes like these fit at ").append(fps).append(" FPS: more than ").append(MOST);
        } else {
            int about = r < 100 ? r : r / 10 * 10, left = about - shown;
            b.append("About ").append(about).append(" like these fit at ").append(fps).append(" FPS: ")
                    .append(left > 0 ? "room for " + left + " more" : "full");
        }
        if (hidden > 0) {
            b.append("<br>").append(hidden).append(" more completely covered, so not drawn");
        }
        if (!leaving.isEmpty()) {
            b.append("<br>").append(leaving.size()).append(" of the oldest fading out");
        }
        return b.toString();
    }

    //////////////////////////////////////////////////////////////
    // WHAT A FRAME TAKES
    //////////////////////////////////////////////////////////////
    /** time that grows with the strokes: brushes moving them, planning their drawing */
    static void strokes(long nanos) {
        INSTANCE.strokeNanos += nanos;
    }

    /** a part of the frame on the Swing thread, by its name in the frame report */
    static void part(String name, long nanos) {
        if (name.startsWith("brush: ")) {
            INSTANCE.strokeNanos += nanos;
        } else {
            INSTANCE.otherNanos += nanos;
            if (name.equals("drawing the frame")) {
                INSTANCE.frames++;
                INSTANCE.drawNanos += nanos;
            }
        }
    }

    /** strokes that moved with the music but had to wait for a later frame (Brush Lab) */
    public static void late(int n) {
        INSTANCE.late += n;
    }

    /**
     * How many strokes fit: n strokes take strokeMs of a frame, all the rest otherMs, and the card cardMs for them;
     * frameMs is a whole frame. waiting: strokes a frame that found no time.
     */
    static float fits(int n, float strokeMs, float otherMs, float cardMs, float waiting, float frameMs) {
        if (n <= 0) {
            return MOST;
        }
        float free = Math.max(0, frameMs * FULL - otherMs);
        float swing = strokeMs < 0.01f ? MOST : n * (float) Math.pow(free / strokeMs, 1 / GROWS);
        float card = cardMs < 0.01f ? MOST : n * frameMs * FULL / cardMs;
        float all = Math.min(swing, card);
        if (waiting > n * 0.05f) {
            all = Math.min(all, n - waiting);   // some already wait their turn
        }
        return Math.max(LEAST, Math.min(MOST, all));
    }

    /** The canvas skips frames once drawing one takes two thirds of it (AlcCanvas.frameTick): how many strokes stay under that */
    static float paced(int n, float planMs, float drawnMs, float frameMs) {
        if (planMs < 0.01f) {
            return MOST;
        }
        return Math.max(LEAST, Math.min(MOST, n * Math.max(0, frameMs * 0.64f - (drawnMs - planMs)) / planMs));
    }

    private void check() {
        AlcCanvas c = Alchemy.canvas;
        int f = frames;
        long sn = strokeNanos, on = otherNanos;
        int w = late;
        long now = System.nanoTime();
        float secs = (now - lastCheck) / 1e9f;
        if (c != null && f > 0 && f < 3 && secs < 1.9f && AlcInk.wanted()) {
            return;   // slow frames: wait for a few, or the room would never be worked out just when it is needed
        }
        lastCheck = now;
        frames = late = 0;
        long drawn = drawNanos;
        strokeNanos = otherNanos = drawNanos = 0;
        if (c == null) {
            return;
        }
        if (!AlcInk.wanted()) {
            showAll();
            room = 0;
            return;
        }
        List<List<AlcShape>> strokes = AlcLayerLimit.get().snapshot();
        int n = 0, out = 0;
        for (List<AlcShape> s : strokes) {
            if (s.get(0).isHidden()) {
                out++;
            } else {
                n++;
            }
        }
        shown = n;
        hidden = out;
        float frameMs = 1000f / Math.max(10, c.getMaxFps());
        if (f >= 1 && secs < 4 && n > 0) {
            // (planning the shapes is inside "drawing the frame": it belongs to the strokes)
            float plan = Math.min(on / 1e6f, AlcGpu.planMs() * f);
            float fit = fits(n, (sn / 1e6f + plan) / f, (on / 1e6f - plan) / f, AlcGpu.drawMs(), w / (float) f, frameMs);
            fit = Math.min(fit, paced(n, plan / f, drawn / 1e6f / f, frameMs));
            room = room <= 0 ? fit : room + (fit - room) * (fit < room * 0.5f ? 0.7f : 0.3f);   // (far too full: quickly)
            if (PRETEND > 0) {
                room = PRETEND;
            }
        } else if (n == 0) {
            room = 0;
        }
        if (room <= 0) {
            over = 0;
            return;
        }
        if (n + out > room * COVER_FROM) {
            cover(strokes);
        } else if (out > 0) {
            showAll();
        }
        // for two seconds more than fits: the oldest go, a few at a time
        over = n - leaving.size() > room * 1.03f ? over + 1 : 0;
        if (letGo && over >= 2000 / CHECK_MS && !c.isPenDown()) {
            int go = Math.min(GO_AT_ONCE, n - leaving.size() - Math.round(room));
            for (List<AlcShape> s : strokes) {
                if (go <= 0 || n - leaving.size() <= LEAST) {
                    break;
                }
                if (!s.get(0).isHidden() && !isLeaving(s)) {
                    leave(s);
                    go--;
                }
            }
        }
    }

    //////////////////////////////////////////////////////////////
    // THE OLDEST FADE OUT
    //////////////////////////////////////////////////////////////
    private static final class Leaving {

        List<AlcShape> shapes;
        long since;
    }

    private final List<Leaving> leaving = new ArrayList<Leaving>();

    private boolean isLeaving(List<AlcShape> s) {
        for (Leaving l : leaving) {
            if (l.shapes.get(0) == s.get(0)) {
                return true;
            }
        }
        return false;
    }

    /** This stroke fades out, then leaves the canvas (it stays in the recording) */
    void leave(List<AlcShape> stroke) {
        if (!stroke.isEmpty() && !isLeaving(stroke)) {
            Leaving l = new Leaving();
            l.shapes = stroke;
            l.since = AlcTime.ms();
            leaving.add(l);
        }
    }

    /** strokes on their way out */
    int leavingNow() {
        return leaving.size();
    }

    private void fade() {
        if (leaving.isEmpty()) {
            return;
        }
        long now = AlcTime.ms();
        IdentityHashMap<AlcShape, Boolean> gone = new IdentityHashMap<AlcShape, Boolean>();
        for (int i = leaving.size() - 1; i >= 0; i--) {
            Leaving l = leaving.get(i);
            float t = Math.min(1, (now - l.since) / (float) FADE_MS);
            float left = 1 - t * t * (3 - 2 * t);
            for (AlcShape s : l.shapes) {
                s.setLeave(left);
            }
            if (t >= 1 && !Alchemy.canvas.isPenDown()) {
                for (AlcShape s : l.shapes) {
                    gone.put(s, Boolean.TRUE);
                }
                leaving.remove(i);
            }
        }
        if (!gone.isEmpty()) {
            AlcLayerLimit.removeShapes(gone);
            for (AlcShape s : gone.keySet()) {
                s.setLeave(1);   // (if Undo ever brings it back, it is whole)
            }
        }
        Alchemy.canvas.requestRedraw();
    }

    /** Draw every stroke again; the next look finds what is covered now */
    void uncover() {
        if (hidden > 0) {
            showAll();
        }
    }

    /** Clear: nothing is covered or on its way out any more (Undo brings the strokes back whole) */
    void cleared(List<List<AlcShape>> strokes) {
        generation++;
        for (List<AlcShape> s : strokes) {
            for (AlcShape a : s) {
                a.setHidden(false);
                a.setLeave(1);
            }
        }
        hidden = 0;
        leaving.clear();
        room = 0;
        over = 0;
    }

    //////////////////////////////////////////////////////////////
    // STROKES NOBODY CAN SEE
    //////////////////////////////////////////////////////////////
    /** one shape as the covering sees it: a copy, or something that never changes */
    static final class Seen {

        GeneralPath path;
        AlcInk ink;
        AffineTransform carry;
        AffineTransform[] mirror;
        /** line width; 0: filled */
        float line;
        boolean solid;
    }

    /** the pictures are this much smaller than the canvas */
    static final int SMALL = 4;
    private volatile boolean working;
    private int generation;
    /** outlines copied for the covering, and which change of the shape they are from */
    private final Map<AlcShape, Object[]> copies = new java.util.WeakHashMap<AlcShape, Object[]>();

    private void showAll() {
        generation++;
        if (hidden == 0 || Alchemy.canvas == null) {
            return;
        }
        for (List<AlcShape> s : AlcLayerLimit.get().snapshot()) {
            for (AlcShape a : s) {
                a.setHidden(false);
            }
        }
        hidden = 0;
        Alchemy.canvas.requestRedraw();
    }

    private void cover(final List<List<AlcShape>> strokes) {
        if (AlcGpuFx.anyCrisp()) {
            showAll();   // some brushes are drawn on top of the rest: their order is another
            return;
        }
        if (working) {
            return;
        }
        AlcCanvas c = Alchemy.canvas;
        // in the canvas's order; strokes that are not all on it yet are left alone
        final IdentityHashMap<AlcShape, Integer> at = new IdentityHashMap<AlcShape, Integer>();
        for (int i = 0; i < c.shapes.size(); i++) {
            at.put(c.shapes.get(i), Integer.valueOf(i));
        }
        final List<List<AlcShape>> of = new ArrayList<List<AlcShape>>();
        final IdentityHashMap<AlcShape, Integer> strokeOf = new IdentityHashMap<AlcShape, Integer>();
        for (List<AlcShape> s : strokes) {
            boolean all = !isLeaving(s);
            for (AlcShape a : s) {
                all &= at.containsKey(a) && (a.drawn == null || a.drawn.part == null);   // (a puppet's strokes come and go from under others)
            }
            if (all) {
                for (AlcShape a : s) {
                    strokeOf.put(a, Integer.valueOf(of.size()));
                }
                of.add(s);
            }
        }
        final Seen[] seen = new Seen[c.shapes.size()];
        final int[] owner = new int[seen.length];
        int copied = 0;
        for (int i = 0; i < seen.length; i++) {
            AlcShape a = c.shapes.get(i);
            Integer o = strokeOf.get(a);
            owner[i] = o == null ? -1 : o.intValue();
            Seen v = seen[i] = new Seen();
            boolean lit = a.isShaded();   // (its light shows on top of whatever covers it, so it is always drawn)
            v.ink = lit ? null : a.getInk();
            v.carry = a.getCarry();
            v.mirror = a.getMirror();
            v.line = a.getStyle() == AlcConstants.STYLE_STROKE ? Math.max(0.5f, a.getLineWidth()) : 0;
            v.solid = solid(a) && (a.drawn == null || a.drawn.part == null);
            if (v.ink == null && !lit) {
                Object[] had = copies.get(a);
                if (had == null || ((Integer) had[0]).intValue() != a.changes) {
                    if (copied < 60 && a.getPath() != null) {
                        copied++;
                        had = new Object[]{Integer.valueOf(a.changes), new GeneralPath(a.getPath())};
                        copies.put(a, had);
                    } else {
                        had = null;   // not known this time: it covers nothing, and its stroke is drawn
                    }
                }
                v.path = had == null ? null : (GeneralPath) had[1];
            }
        }
        final int w = c.getWidth(), h = c.getHeight(), gen = ++generation;
        working = true;
        Thread t = new Thread("Kinseam covered strokes") {

            public void run() {
                boolean[] cov = null;
                try {
                    cov = covered(seen, owner, of.size(), w, h);
                } catch (RuntimeException e) {
                    // a shape no picture can be made of: draw everything
                } finally {
                    working = false;
                }
                final boolean[] done = cov;
                SwingUtilities.invokeLater(new Runnable() {

                    public void run() {
                        if (done == null || gen != generation) {
                            return;
                        }
                        boolean any = false;
                        int n = 0;
                        for (int i = 0; i < of.size(); i++) {
                            n += done[i] ? 1 : 0;
                            for (AlcShape a : of.get(i)) {
                                any |= a.setHidden(done[i]);
                            }
                        }
                        hidden = n;
                        if (any) {
                            Alchemy.canvas.requestRedraw();
                        }
                    }
                });
            }
        };
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    /** Nothing under it shows through: see-through, glowing, blended, shaded and textured shapes never count */
    static boolean solid(AlcShape a) {
        if (a.getBlend() != AlcConstants.BLEND_NORMAL || a.isShaded() || a.drawAlpha() < 255 || a.isHidden()) {
            return false;
        }
        Paint p = a.getPaint();
        return p instanceof Color ? ((Color) p).getAlpha() == 255
                : p instanceof GradientPaint && ((GradientPaint) p).getColor1().getAlpha() == 255 && ((GradientPaint) p).getColor2().getAlpha() == 255;
    }

    /**
     * Which strokes are completely under solid ones. From the top down on a small picture: a stroke is covered when every
     * spot it touches, and a little round it, is painted all over by solid shapes above.
     * owner: each shape's stroke (-1: none, it only covers)
     */
    static boolean[] covered(Seen[] seen, int[] owner, int strokes, int w, int h) {
        int sw = Math.max(1, (w + SMALL - 1) / SMALL), sh = Math.max(1, (h + SMALL - 1) / SMALL);
        BufferedImage top = new BufferedImage(sw, sh, BufferedImage.TYPE_BYTE_GRAY), one = new BufferedImage(sw, sh, BufferedImage.TYPE_BYTE_GRAY);
        byte[] tp = ((DataBufferByte) top.getRaster().getDataBuffer()).getData(), op = ((DataBufferByte) one.getRaster().getDataBuffer()).getData();
        Graphics2D gt = graphics(top), go = graphics(one);
        boolean[] out = new boolean[strokes];
        boolean[] touched = new boolean[strokes];
        java.util.Arrays.fill(out, true);
        boolean anyCover = false;
        for (int i = seen.length - 1; i >= 0; i--) {
            Seen v = seen[i];
            int o = owner[i];
            GeneralPath p = v.ink != null ? v.ink.outline() : v.path;
            if (p == null) {
                if (o >= 0) {
                    out[o] = false;
                }
                continue;
            }
            int copies = 1 + (v.mirror == null ? 0 : v.mirror.length);
            for (int k = 0; k < copies; k++) {
                Shape s = p;
                if (v.carry != null) {
                    s = v.carry.createTransformedShape(s);
                }
                if (k > 0) {
                    s = v.mirror[k - 1].createTransformedShape(s);
                }
                Rectangle2D b = s.getBounds2D();
                double pad = v.line / 2 + 2 * SMALL;
                Rectangle r = new Rectangle((int) Math.floor((b.getX() - pad) / SMALL), (int) Math.floor((b.getY() - pad) / SMALL),
                        (int) Math.ceil((b.getWidth() + 2 * pad) / SMALL) + 2, (int) Math.ceil((b.getHeight() + 2 * pad) / SMALL) + 2)
                        .intersection(new Rectangle(0, 0, sw, sh));
                boolean empty = p.getCurrentPoint() == null;
                if (o >= 0 && out[o] && !empty && !r.isEmpty()) {
                    touched[o] = true;
                    if (!anyCover) {
                        out[o] = false;
                    } else {
                        go.setPaint(Color.WHITE);
                        go.setStroke(new BasicStroke(v.line + 2 * SMALL, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                        go.draw(s);
                        if (v.line == 0) {
                            go.fill(s);
                        }
                        for (int y = r.y; y < r.y + r.height; y++) {
                            for (int x = r.x, q = y * sw + x; x < r.x + r.width; x++, q++) {
                                if (op[q] != 0) {
                                    op[q] = 0;
                                    if (tp[q] != -1) {
                                        out[o] = false;
                                    }
                                }
                            }
                        }
                    }
                }
                if (v.solid && !empty && !r.isEmpty()) {
                    anyCover = true;
                    if (v.line > 0) {
                        gt.setStroke(new BasicStroke(v.line, BasicStroke.CAP_ROUND, BasicStroke.JOIN_BEVEL));
                        gt.draw(s);
                    } else {
                        gt.fill(s);
                    }
                }
            }
        }
        gt.dispose();
        go.dispose();
        for (int i = 0; i < strokes; i++) {
            out[i] &= touched[i];
        }
        return out;
    }

    private static Graphics2D graphics(BufferedImage im) {
        Graphics2D g = im.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.scale(1.0 / SMALL, 1.0 / SMALL);
        g.setPaint(Color.WHITE);
        return g;
    }
}
