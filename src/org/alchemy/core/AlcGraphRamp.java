/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.geom.Area;
import java.awt.geom.GeneralPath;
import java.awt.geom.PathIterator;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.alchemy.core.AlcGraphParts.At;
import org.alchemy.core.AlcGraphParts.Marks;
import org.alchemy.core.AlcGraphParts.Path;

/**
 * Kinseam: the Ramp node: two to eight colours, or the rainbow, laid over a layer's marks: along them, across,
 * inward, by chance, in turn, or by a signal. It has every colour rule a slider brush has, and works them out
 * as BrushLab does, so a converted brush keeps its colours.
 */
final class AlcGraphRamp extends AlcGraphNodes.Col {

    static final String[] FROM = {"my two", "own", "strip", "rainbow"}, BY = {"along", "across", "inward", "by chance", "one by chance", "in turn", "by place", "one a stroke"};
    private static final int ALONG = 0, ACROSS = 1, INWARD = 2, CHANCE = 3, ONE = 4, TURN = 5, PLACE = 6, STROKE = 7;
    /** an outline that keeps moving is cut into rings again at most this often, ms */
    private static final long RINGS_MS = 150;

    /** which of its colours calc() gave last, so a layer can draw them in order */
    int last;
    private float hue;
    private AlcGraphNodes.Swap swap;
    private AlcLab.Slide slide;
    private float slid;

    @Override
    void begin(AlcGraph g, AlcGraph.Node n) {
        plain = false;   // never one colour all over, as far as a layer knows
        swap = new AlcGraphNodes.Swap("rainbow".equals(g.choice(n, "from")) ? "off" : g.choice(n, "swap"));
        slide = new AlcLab.Slide(g.choice(n, "slide"), g.choice(n, "slideway"), g.choice(n, "slidesync"), g.num(n, "slidespeed"),
                g.into(n.id, "slidespeed") == null ? "" : n.id + g.write("").hashCode());
        live = swap.on() || slide.on() && !"off".equals(g.choice(n, "pingpong"));
        hue = new java.util.Random(run.ink.seed).nextFloat();   // each stroke starts the rainbow somewhere else
        if (slide.on() && slide.inStep() && !"off".equals(g.choice(n, "pingpong"))) {
            hue = 0;   // but not those that slide in step
        }
    }

    private int by() {
        return set("by").index(run.mid);
    }

    @Override
    void advance() {
        if (swap.moved(run, set("fade").at(run.mid))) {
            own = run.change();
        }
        if (slide.on() && pongs() > 0) {
            slide.step(run.music, run.now, run.dt, set("slidespeed").at(run.mid));
            if (slide.moved()) {
                slid = slide.shift(true);
                own = run.change();
            }
        }
        super.advance();
        if (by() == INWARD && (run.ink.down != down || late && run.now - ringAt >= RINGS_MS)) {
            own = stamp = run.change();   // the rings come when the pen is up
        }
        down = run.ink.down;
    }

    private boolean rainbow() {
        return set("from").index(run.mid) == 3;
    }

    private boolean strip() {
        return set("from").index(run.mid) == 2;
    }

    /** how many times the colours run there and back */
    private int pongs() {
        return by() <= INWARD ? set("pingpong").index(run.mid) : 0;
    }

    private List<Color> colours() {
        return AlcLab.slid(AlcLab.pingPong(AlcLab.swapped(few(), swap.at), pongs()), pongs(), slid, steps());
    }

    private List<Color> few() {
        int from = set("from").index(run.mid);
        if (from == 1) {
            Color[] c = new Color[Math.max(2, Math.min(8, Math.round(set("colours").at(run.mid))))];
            for (int i = 0; i < c.length; i++) {
                c[i] = set("c" + (i + 1)).colour(run.mid);
            }
            return Arrays.asList(c);
        }
        return from == 2 ? run.ink.strip.isEmpty() ? Arrays.asList(run.ink.c1) : run.ink.strip : Arrays.asList(run.ink.c1, run.ink.c2);
    }

    private int steps() {
        return Math.max(2, run.ink.steps);
    }

    /** where the blending starts, 0..1 */
    private float start(At p) {
        return Math.max(0, Math.min(0.99f, set("hold").at(p) / 100f));
    }

    private Color blend(List<Color> gs, float t) {
        int back = rainbow() ? pongs() : 0;
        if (back > 0) {
            t = t * back - slid;
            t -= (float) Math.floor(t);
            t = 1 - Math.abs(2 * t - 1);
        }
        return rainbow() ? Color.getHSBColor(hue + t * 0.6f, 0.7f, 1f) : AlcLab.gradient(gs, t);
    }

    /** the colour of what lies on top of a layer's marks: its first */
    Color first() {
        List<Color> gs = colours();
        return rainbow() ? blend(gs, 0) : gs.get(0);
    }

    @Override
    Color calc(At p) {
        List<Color> gs = colours();
        int k = gs.size(), many = p.slot >= 0 ? p.slots : like && run.ink.region != null && Float.isNaN(p.shade) ? steps() : Float.isNaN(p.shade) || !like ? steps() : Math.max(1, Math.min(steps(), Math.max(8, steps()) - 1));
        float at;
        last = 0;
        switch (by()) {
            case TURN:
                last = p.of > 0 ? p.line : p.m;
                last = !like || p.of > 0 ? last : k == 2 && !strip() ? last % 2 : last % many;   // (its marks take turns at its few shapes)
                return rainbow() ? blend(gs, last % 6 / 6f) : gs.get(last % k);
            case STROKE:   // the same for all its marks
                at = AlcGraphParts.chance(seed(0), 211);
                return rainbow() ? blend(gs, 0) : gs.get(Math.min(k - 1, (int) (at * k)));
            case ONE:
                if (!rainbow()) {   // never a colour in between
                    boolean whole = p.of > 0;
                    at = AlcGraphParts.chance(seed(0), !like ? p.id : whole ? 101 + 31 * layer + 7 * p.line : p.m * 3 + 5);
                    int n = like && !whole ? Math.min(many, k) : k;
                    last = Math.min(n - 1, (int) (at * n));
                    return gs.get(n == k || like && whole ? last : Math.min(k - 1, (int) (AlcGraphParts.chance(seed(0), 101 + 31 * layer + 7 * last) * k)));
                }
            case CHANCE:
                if (p.of > 0) {
                    return blend(gs, AlcGraphParts.chance(seed(0), like ? 7 + layer : p.id));
                }
                at = !Float.isNaN(p.shade) ? p.shade : AlcGraphParts.chance(seed(0), like ? p.m * 3 + 5 : p.id);
                break;
            case PLACE:
                at = set("place").at(p) / 100;
                if (p.of > 0 && like) {
                    return blend(gs, at);
                }
                last = AlcLab.tintSlot(at * 100, many);
                return blend(gs, many < 2 ? 0 : last / (many - 1f));
            case ACROSS:
            case INWARD:
                if (p.of > 0) {   // side by side: from the middle out, or for the rainbow from one side to the other
                    float t = p.of < 2 ? 0 : p.line / (p.of - 1f);
                    return blend(gs, p.of < 2 ? 0 : rainbow() ? t : AlcLab.hold(Math.abs(2 * t - 1), start(p)));
                }
            default:
                if (p.slot >= 0) {
                    last = p.slot;
                    return blend(gs, p.slots < 2 ? 0 : AlcLab.hold(p.slot / (p.slots - 1f), start(p)));
                }
                if (like && p.of > 0) {
                    return blend(gs, 0);   // (whole() lays the gradient)
                }
                at = AlcLab.hold(p.u, start(p));
        }
        last = AlcGraphLife.slot(at, many);
        at = many < 2 ? 0 : last / (many - 1f);
        return blend(gs, Float.isNaN(p.shade) ? at : AlcLab.hold(at, start(p)));   // (a slider brush's cells hold twice)
    }

    // ---------------------------------------------------------------- a whole ribbon or shape

    /**
     * A ribbon, lines or a filled shape coloured in one go: a gradient, bands or rings; false: mark by mark.
     * like: just as a slider brush does it; if not, only rings are made here. grain: bands don't overlap
     */
    boolean whole(Marks m, boolean like, boolean grain, int alpha, List<AlcGraphRun.Piece> out) {
        int by = by();
        boolean ring = by == INWARD;
        if (m instanceof AlcGraphNodes.Areas) {
            return by <= INWARD && areas((AlcGraphNodes.Areas) m, like, by, grain, alpha, out);
        }
        if (m instanceof AlcGraphNodes.Hatch) {
            AlcGraphNodes.Hatch h = (AlcGraphNodes.Hatch) m;
            if (by != ALONG || rainbow() || strip()) {
                return false;
            }
            List<Color> gs = colours();
            if (pongs() > 0) {   // there and back, in steps: a smooth blend only goes one way
                int steps = steps();
                for (int k = 0; k < steps; k++) {
                    add(out, h.stretch(k, steps, grain), AlcLab.gradient(gs, AlcLab.hold(k / (steps - 1f), start(run.mid))), alpha, null);
                }
                return true;
            }
            GradientPaint p = paint(h.region, h.angle, gs, start(run.mid));
            for (int i = 0; i < h.count(); i++) {
                GeneralPath g = new GeneralPath(GeneralPath.WIND_NON_ZERO);
                h.draw(i, g);
                add(out, g, gs.get(0), alpha, p);
            }
            return true;
        }
        if (rainbow() || strip() || by > INWARD || !ring && !like) {
            return false;
        }
        List<Color> gs = colours();
        float start = start(run.mid);
        if (m instanceof AlcGraphNodes.Bands) {
            AlcGraphNodes.Bands b = (AlcGraphNodes.Bands) m;
            Path a = b.spine;
            if (a == null || a.n < 2 || by == ACROSS || ring && (!b.ribbon || a.n < 3 || run.ink.down)) {
                return false;
            }
            if (ring) {
                GeneralPath g = new GeneralPath(GeneralPath.WIND_NON_ZERO);
                b.draw(0, g);
                return rings(g, steps(), grain, gs, start, alpha, out);
            }
            int n = a.n, steps = steps();
            if (b.ribbon && (gs.size() > 2 || grain) || pongs() > 0) {
                for (int k = 0; k < steps; k++) {
                    int f = Math.round(k * (n - 1) / (float) steps), t = Math.min(n - 1, Math.round((k + 1) * (n - 1) / (float) steps) + (grain ? 0 : 1)) + 1;
                    GeneralPath g = new GeneralPath(GeneralPath.WIND_NON_ZERO);
                    for (int i = 0; i < b.lines.length; i++) {
                        AlcLab.ribbon(g, Arrays.copyOfRange(b.lines[i].xs, f, t), Arrays.copyOfRange(b.lines[i].ys, f, t), t - f, Arrays.copyOfRange(b.half[i], f, t));
                    }
                    add(out, g, AlcLab.gradient(gs, AlcLab.hold(k / (steps - 1f), start)), alpha, null);
                }
                return true;
            }
            GradientPaint p = new GradientPaint(a.xs[0] + (a.xs[n - 1] - a.xs[0]) * start, a.ys[0] + (a.ys[n - 1] - a.ys[0]) * start, gs.get(0), a.xs[n - 1], a.ys[n - 1], gs.get(gs.size() - 1));
            for (int i = 0; i < b.count(); i++) {
                GeneralPath g = new GeneralPath(GeneralPath.WIND_NON_ZERO);
                b.draw(i, g);
                add(out, g, gs.get(0), alpha, p);
            }
            return true;
        }
        if (!(m instanceof AlcGraphNodes.Filled) || ((AlcGraphNodes.Filled) m).fill.size() != 1 || ((AlcGraphNodes.Filled) m).edge.count() > 0) {
            return false;
        }
        Path a = ((AlcGraphNodes.Filled) m).fill.get(0);
        GeneralPath g = new GeneralPath(GeneralPath.WIND_NON_ZERO);
        m.draw(0, g);
        if (ring) {
            return !run.ink.down && rings(g, steps(), grain, gs, start, alpha, out);
        }
        float angle = angle(a) + (by == ACROSS ? 90 : 0);
        float[] e = AlcAreaFill.extent(a.xs, a.ys, a.n, angle);
        if (e[1] - e[0] < 1) {
            add(out, g, gs.get(0), alpha, null);
        } else if (gs.size() > 2 || grain) {
            int steps = steps();
            for (int k = 0; k < steps; k++) {
                float f = e[0] + (e[1] - e[0]) * k / steps, t = e[0] + (e[1] - e[0]) * (k + 1) / steps;
                add(out, AlcAreaFill.strip(a.xs, a.ys, a.n, angle, f - (k == 0 ? 1 : grain ? 0 : 0.5f), t + (k == steps - 1 ? 1 : grain ? 0 : 1)),
                        AlcLab.gradient(gs, AlcLab.hold(k / (steps - 1f), start)), alpha, null);
            }
        } else {   // across the points' extent, through their middle
            double th = Math.toRadians(angle), c = Math.cos(th), s = Math.sin(th);
            float[] side = AlcAreaFill.extent(a.xs, a.ys, a.n, angle + 90);
            double mid = (side[0] + side[1]) / 2, f = e[0] + (e[1] - e[0]) * start;
            add(out, g, gs.get(0), alpha, new GradientPaint((float) (c * f - s * mid), (float) (s * f + c * mid), gs.get(0), (float) (c * e[1] - s * mid), (float) (s * e[1] + c * mid), gs.get(gs.size() - 1)));
        }
        return true;
    }

    /** whole areas: rings, steps across them at their angle, or a smooth blend; then their outlines, in the first colour */
    private boolean areas(AlcGraphNodes.Areas m, boolean like, int by, boolean grain, int alpha, List<AlcGraphRun.Piece> out) {
        if (like && (rainbow() || strip()) || m.areas.isEmpty()) {
            return false;
        }
        List<Color> gs = colours();
        float start = start(run.mid), angle = m.angle + (by == ACROSS ? 90 : 0);
        int steps = Math.min(m.steps > 0 ? Math.max(2, m.steps) : steps(), AlcGraphRun.SLOTS - 1);
        if (by == INWARD) {
            if (run.ink.down) {
                return false;   // the rings come when the pen is up
            }
            Area all = m.areas.get(0);
            for (int i = 1; i < m.areas.size(); i++) {
                all = i == 1 ? new Area(all) : all;
                all.add(m.areas.get(i));
            }
            if (!rings(all, steps, grain, gs, start, alpha, out)) {
                return false;
            }
        } else if (m.areas.size() == 1 && m.steps == 0 && gs.size() == 2 && !grain && !rainbow()) {
            add(out, new GeneralPath(m.areas.get(0)), gs.get(0), alpha, paint(m.areas.get(0), angle, gs, start));
        } else {
            for (int k = 0; k < steps; k++) {
                GeneralPath g = null;
                for (Area a : m.areas) {
                    float[] e = AlcAreaFill.extent(a, angle);
                    float f = e[0] + (e[1] - e[0]) * k / steps - (k == 0 ? 1 : grain ? 0 : 0.5f), t = e[0] + (e[1] - e[0]) * (k + 1) / steps + (k == steps - 1 ? 1 : grain ? 0 : 1);
                    Area band = AlcAreaFill.band(a, angle, f, t);
                    if (g == null) {
                        g = new GeneralPath(band);
                    } else {
                        g.append(band, false);
                    }
                }
                add(out, g, blend(gs, AlcLab.hold(k / (steps - 1f), start)), alpha, null);
            }
        }
        if (m.edge != null && m.edge.count() > 0) {
            GeneralPath g = new GeneralPath(GeneralPath.WIND_NON_ZERO);
            for (int i = 0; i < m.edge.count(); i++) {
                m.edge.draw(i, g);
            }
            add(out, g, blend(gs, 0), alpha, null);
        }
        return true;
    }

    /** a smooth blend across an area at an angle, degrees (null: there is no room for one) */
    private static GradientPaint paint(Area region, float angle, List<Color> gs, float start) {
        float[] e = AlcAreaFill.extent(region, angle);
        if (e[1] - e[0] < 1) {
            return null;
        }
        float from = e[0] + (e[1] - e[0]) * start;
        double th = Math.toRadians(angle), c = Math.cos(th), s = Math.sin(th);
        java.awt.geom.Rectangle2D b = region.getBounds2D();
        double cx = b.getCenterX(), cy = b.getCenterY(), at = cx * c + cy * s;
        return new GradientPaint((float) (cx + c * (from - at)), (float) (cy + s * (from - at)), gs.get(0), (float) (cx + c * (e[1] - at)), (float) (cy + s * (e[1] - at)), gs.get(gs.size() - 1));
    }

    private static void add(List<AlcGraphRun.Piece> out, GeneralPath g, Color c, int alpha, GradientPaint paint) {
        AlcGraphRun.Piece q = new AlcGraphRun.Piece();
        q.path = g;
        q.colour = c;
        q.alpha = alpha;
        q.gradient = paint;
        out.add(q);
    }

    static GradientPaint moved(GradientPaint g, float dx, float dy) {
        if (g == null) {
            return null;
        }
        Point2D a = g.getPoint1(), b = g.getPoint2();
        return new GradientPaint((float) (a.getX() + dx), (float) (a.getY() + dy), g.getColor1(), (float) (b.getX() + dx), (float) (b.getY() + dy), g.getColor2());
    }

    /** the way a line heads: from its start to the point furthest from it, degrees */
    private static float angle(Path a) {
        int far = 0;
        double best = -1;
        for (int i = 0; i < a.n; i++) {
            double dx = a.xs[i] - a.xs[0], dy = a.ys[i] - a.ys[0], d = dx * dx + dy * dy;
            if (d > best) {
                best = d;
                far = i;
            }
        }
        return far == 0 ? 0 : (float) Math.toDegrees(Math.atan2(a.ys[far] - a.ys[0], a.xs[far] - a.xs[0]));
    }

    private GeneralPath[] rings;
    private long ringKey, ringAt;
    /** has the outline changed since they were cut? */
    private boolean late, down;

    private boolean rings(java.awt.Shape outline, int steps, boolean grain, List<Color> gs, float start, int alpha, List<AlcGraphRun.Piece> out) {
        long key = 7 + steps;
        double[] c = new double[6];
        for (PathIterator it = outline.getPathIterator(null); !it.isDone(); it.next()) {
            key = key * 31 + it.currentSegment(c);
            for (double v : c) {
                key = key * 31 + Double.doubleToLongBits(v);
            }
        }
        if (rings == null || key != ringKey && run.now - ringAt >= RINGS_MS) {
            rings = AlcAreaFill.rings(outline instanceof Area ? (Area) outline : new Area(outline), steps, grain ? 0 : 0.5f);
            ringKey = key;
            ringAt = run.now;
        }
        late = key != ringKey;
        for (int k = 0; k < rings.length; k++) {
            add(out, new GeneralPath(rings[k]), blend(gs, rings.length < 2 ? 0 : AlcLab.hold(k / (rings.length - 1f), start)), alpha, null);
        }
        return rings.length > 0;
    }
}
