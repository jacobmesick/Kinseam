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
import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Kinseam puppets: making them - from an SVG file, from an outline drawn with the pen, the ready-made ones, and new dances */
final class AlcPuppetMaker {

    private AlcPuppetMaker() {
    }

    /** more pieces than this in a file: the rest come in as one */
    static final int MOST = 30;
    static final String[] SAMPLES = {"Moth", "Dancer", "Eel"};

    // ---------------------------------------------------------------- from an SVG

    /**
     * The drawing in the middle of a canvas this big. split: each of the file's pieces is a part, and hangs on the
     * bigger piece it lies on most; the biggest is the root.
     */
    static AlcPuppet fromSvg(AlcSvg.Doc d, boolean split, String name, double w, double h) {
        Map<Integer, List<AlcPuppet.Art>> by = new java.util.TreeMap<Integer, List<AlcPuppet.Art>>();
        Map<Integer, Boolean> pieces = new HashMap<Integer, Boolean>();
        Rectangle2D all = null;
        for (AlcSvg.Item it : d.items) {
            Rectangle2D r = it.path.getBounds2D();
            all = all == null ? r : all.createUnion(r);
            pieces.put(Integer.valueOf(it.piece), Boolean.TRUE);
        }
        List<Integer> order = new ArrayList<Integer>(new java.util.TreeSet<Integer>(pieces.keySet()));
        double k = Math.min(w * 0.72 / Math.max(1e-3, all.getWidth()), h * 0.78 / Math.max(1e-3, all.getHeight()));
        AffineTransform a = AffineTransform.getTranslateInstance(w / 2, h / 2);
        a.scale(k, k);
        a.translate(-all.getCenterX(), -all.getCenterY());
        for (AlcSvg.Item it : d.items) {
            int at = split ? Math.min(MOST - 1, order.indexOf(Integer.valueOf(it.piece))) : 0;
            if (!by.containsKey(Integer.valueOf(at))) {
                by.put(Integer.valueOf(at), new ArrayList<AlcPuppet.Art>());
            }
            GeneralPath g = new GeneralPath(it.path);
            g.transform(a);
            by.get(Integer.valueOf(at)).add(new AlcPuppet.Art(g, it.colour == null ? AlcTheme.MUTED : it.colour, it.alpha));
        }
        AlcPuppet p = new AlcPuppet();
        for (Map.Entry<Integer, List<AlcPuppet.Art>> e : by.entrySet()) {
            int i = e.getKey().intValue();
            String n = !split || order.size() == 1 ? name : i == MOST - 1 && order.size() > MOST ? "The rest" : d.names.get(order.get(i).intValue());
            p.addPart(n.length() == 0 ? "Piece " + (i + 1) : n, e.getValue(), 0, 0);
        }
        List<AlcPuppet.Node> l = p.parts();
        for (AlcPuppet.Node n : l) {
            n.px = (float) n.box().getCenterX();
            n.py = (float) n.box().getCenterY();
        }
        Collections.sort(l, new Comparator<AlcPuppet.Node>() {

            public int compare(AlcPuppet.Node x, AlcPuppet.Node y) {
                return Double.compare(area(y), area(x));
            }
        });
        Map<Integer, AlcPuppet.Node> joints = new HashMap<Integer, AlcPuppet.Node>();
        for (int i = 1; i < l.size(); i++) {
            AlcPuppet.Node n = l.get(i), best = l.get(0);
            double most = 0;
            Rectangle2D touch = null;
            for (int j = 0; j < i; j++) {
                Rectangle2D x = n.box().createIntersection(l.get(j).box());
                double s = x.getWidth() > 0 && x.getHeight() > 0 ? x.getWidth() * x.getHeight() : 0;
                if (s > most * 1.02) {
                    most = s;
                    best = l.get(j);
                    touch = x;
                }
            }
            Rectangle2D b = n.box(), o = best.box();
            n.px = (float) (touch != null ? touch.getCenterX() : Math.max(b.getX(), Math.min(b.getMaxX(), o.getCenterX())));
            n.py = (float) (touch != null ? touch.getCenterY() : Math.max(b.getY(), Math.min(b.getMaxY(), o.getCenterY())));
            n.hold = area(n) > area(l.get(0)) * 0.06;   // strokes over a small piece (an eye) go to what it sits on
            AlcPuppet.Node jt = joints.get(Integer.valueOf(best.id));
            if (jt == null) {
                jt = p.add(AlcPuppet.JOINT, "On " + best.name, 0, 0);
                jt.set("swing", 40);
                p.wire(best, jt, "parent");
                joints.put(Integer.valueOf(best.id), jt);
            }
            p.wire(jt, n, AlcPuppet.JOINT);
        }
        p.tidy();
        return p;
    }

    private static double area(AlcPuppet.Node n) {
        return n.box().getWidth() * n.box().getHeight();
    }

    // ---------------------------------------------------------------- drawn with the pen

    /**
     * A part from an outline drawn at rest: a closed loop is a shape, an open line a limb as thick as that. It hangs on
     * parent (null: it stands alone) by the end that lies on it. Null: too small to be one.
     */
    static AlcPuppet.Node drawn(AlcPuppet p, List<Point2D.Float> raw, AlcPuppet.Node parent, Color colour, float thick) {
        List<Point2D.Float> l = new ArrayList<Point2D.Float>();
        double len = 0;
        for (Point2D.Float q : raw) {
            if (l.isEmpty() || l.get(l.size() - 1).distance(q) >= 5) {
                len += l.isEmpty() ? 0 : l.get(l.size() - 1).distance(q);
                l.add(q);
            }
        }
        int n = l.size();
        if (n < 4 || len < 40) {
            return null;
        }
        Point2D.Float a = l.get(0), z = l.get(n - 1);
        boolean closed = a.distance(z) < len * 0.3;
        GeneralPath g = new GeneralPath(GeneralPath.WIND_NON_ZERO);
        g.moveTo(a.x, a.y);
        for (int i = 1; i < (closed ? n + 1 : n - 1); i++) {
            Point2D.Float c = l.get(i % n), d = l.get((i + 1) % n);
            g.quadTo(c.x, c.y, (c.x + d.x) / 2, (c.y + d.y) / 2);
        }
        if (closed) {
            g.closePath();
        } else {
            g.lineTo(z.x, z.y);
            GeneralPath o = new GeneralPath(GeneralPath.WIND_NON_ZERO);
            o.append(new BasicStroke(thick, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND).createStrokedShape(g), false);
            g = o;
        }
        Rectangle2D b = g.getBounds2D();
        double px = b.getCenterX(), py = b.getCenterY();
        if (parent != null) {
            AlcPuppet.Mask m = parent.mask();
            double sx = 0, sy = 0;
            int on = 0;
            Point2D.Float near = a;
            for (Point2D.Float q : l) {
                if (m.near(q.x, q.y, 8)) {
                    sx += q.x;
                    sy += q.y;
                    on++;
                }
                near = far(q, parent) < far(near, parent) ? q : near;
            }
            px = on > 0 ? sx / on : near.x;
            py = on > 0 ? sy / on : near.y;
            if (!closed) {
                Point2D.Float e = a.distance(px, py) <= z.distance(px, py) ? a : z;
                px = e.x;
                py = e.y;
            }
        }
        List<AlcPuppet.Art> art = new ArrayList<AlcPuppet.Art>();
        art.add(new AlcPuppet.Art(g, colour, 255));
        AlcPuppet.Node part = p.addPart((closed ? "Shape " : "Limb ") + (p.parts().size() + 1), art, (float) px, (float) py);
        if (parent != null) {
            AlcPuppet.Node j = p.join(part, parent, 45);
            j.x = parent.x + AlcPuppet.WIDE + 70;
            j.y = parent.y;
            p.free(j);
            part.x = j.x + AlcPuppet.WIDE + 70;
            part.y = j.y;
        } else {
            part.x = 300;
            part.y = 40;
        }
        p.free(part);
        return part;
    }

    private static double far(Point2D.Float q, AlcPuppet.Node part) {
        return q.distance(part.box().getCenterX(), part.box().getCenterY());
    }

    // ---------------------------------------------------------------- the ready-made ones

    /** Puts parts together the short way */
    private static final class Make {

        final AlcPuppet p = new AlcPuppet();

        AlcPuppet.Node part(String name, int rgb, double px, double py, String... paths) {
            List<AlcPuppet.Art> l = new ArrayList<AlcPuppet.Art>();
            for (String d : paths) {
                l.add(new AlcPuppet.Art(AlcSvg.parsePath(d), new Color(rgb), 255));
            }
            return p.addPart(name, l, (float) px, (float) py);
        }

        /** the same, seen in a mirror */
        AlcPuppet.Node flip(String name, AlcPuppet.Node of) {
            List<AlcPuppet.Art> l = new ArrayList<AlcPuppet.Art>();
            for (AlcPuppet.Art a : of.art) {
                GeneralPath g = new GeneralPath(a.path);
                g.transform(AffineTransform.getScaleInstance(-1, 1));
                l.add(new AlcPuppet.Art(g, a.colour, a.alpha));
            }
            return p.addPart(name, l, -of.px, of.py);
        }

        AlcPuppet.Node joint(String name, AlcPuppet.Node parent, int follow, int reach, int swing, AlcPuppet.Node... kids) {
            AlcPuppet.Node j = p.add(AlcPuppet.JOINT, name, 0, 0);
            j.set("follow", follow);
            j.set("reach", reach);
            j.set("swing", swing);
            p.wire(parent, j, "parent");
            for (AlcPuppet.Node k : kids) {
                p.wire(j, k, AlcPuppet.JOINT);
            }
            return j;
        }

        AlcPuppet.Node sig(String name) {
            for (AlcPuppet.Node n : p.nodes) {
                if (n.t.id.equals("signal") && n.name.equals(name)) {
                    return n;
                }
            }
            return p.add("signal", name, 0, 0);
        }

        AlcPuppet.Node curve(AlcPuppet.Node from, int lo, int hi) {
            AlcPuppet.Node c = p.add("curve", "Curve", 0, 0);
            c.set("lo", lo);
            c.set("hi", hi);
            p.wire(from, c, "a");
            return c;
        }

        AlcPuppet.Node later(AlcPuppet.Node from, int ms) {
            AlcPuppet.Node c = p.add("delay", "Delay", 0, 0);
            c.set("ms", ms);
            p.wire(from, c, "a");
            return c;
        }

        void to(AlcPuppet.Node from, AlcPuppet.Node n, String key, int v) {
            n.set(key, v);
            p.wire(from, n, key);
        }
    }

    /** A ready-made puppet in the middle of a canvas this big, or null */
    static AlcPuppet sample(String name, double w, double h) {
        AlcPuppet p = name.equalsIgnoreCase("Moth") ? moth() : name.equalsIgnoreCase("Dancer") ? dancer() : name.equalsIgnoreCase("Eel") ? eel() : null;
        if (p != null) {
            double k = Math.min(w / 960, h / 860);
            AffineTransform a = AffineTransform.getTranslateInstance(w / 2, h / 2);
            a.scale(k, k);
            p.fit(a);
            p.tidy();
        }
        return p;
    }

    private static AlcPuppet moth() {
        Make m = new Make();
        AlcPuppet.Node ll = m.part("Left lower wing", 0x7a5230, -14, 30, "M-14 12C-120 40-250 70-286 150C-300 250-220 330-140 296C-70 240-24 130-14 60Z");
        AlcPuppet.Node lr = m.flip("Right lower wing", ll);
        AlcPuppet.Node ul = m.part("Left upper wing", 0xa8763f, -14, -28, "M-14-52C-90-190-250-300-392-262C-430-190-372-40-250 24C-160 60-60 30-14 4Z");
        AlcPuppet.Node ur = m.flip("Right upper wing", ul);
        AlcPuppet.Node al = m.part("Left feeler", 0xc9844f, -12, -128, "M-10-128C-30-220-70-290-138-318C-90-260-50-200-20-126Z");
        AlcPuppet.Node ar = m.flip("Right feeler", al);
        AlcPuppet.Node body = m.part("Body", 0x6d5a45, 0, 0, "M0-140C34-140 38-96 26-70C48-30 40 60 0 180C-40 60-48-30-26-70C-38-96-34-140 0-140Z");
        AlcPuppet.Node ju = m.joint("Upper joint", body, 100, 0, 28, ul, ur), jl = m.joint("Lower joint", body, 100, 0, 55, ll, lr);
        m.joint("Feeler joint", body, 100, 0, 80, al, ar);
        AlcPuppet.Node kick = m.sig("Kick"), bass = m.sig("Bass"), bar = m.sig("Wave 1 bar"), snare = m.sig("Snare");
        m.to(bar, body, "up", 38);
        m.to(m.curve(m.sig("Wave 4 bars"), -100, 100), body, "turn", 9);
        AlcPuppet.Node beat = m.curve(bar, -35, 100);
        m.to(beat, ul, "turn", 17);
        m.to(beat, ur, "turn", -17);
        m.to(kick, ju, "reach", 26);
        m.to(bass, ll, "turn", -22);
        m.to(bass, lr, "turn", 22);
        m.to(kick, jl, "reach", 46);
        m.p.flutter(ju, 12);
        m.to(snare, al, "turn", -24);
        m.to(snare, ar, "turn", 24);
        return m.p;
    }

    private static String limb(double x, double y, double l, double w) {
        double r = w / 2, k = r * 0.55;
        return "M" + (x - r) + " " + y + "C" + (x - r) + " " + (y - k) + " " + (x - k) + " " + (y - r) + " " + x + " " + (y - r)
                + "C" + (x + k) + " " + (y - r) + " " + (x + r) + " " + (y - k) + " " + (x + r) + " " + y + "V" + (y + l)
                + "C" + (x + r) + " " + (y + l + k) + " " + (x + k) + " " + (y + l + r) + " " + x + " " + (y + l + r)
                + "C" + (x - k) + " " + (y + l + r) + " " + (x - r) + " " + (y + l + k) + " " + (x - r) + " " + (y + l) + "Z";
    }

    private static AlcPuppet dancer() {
        Make m = new Make();
        AlcPuppet.Node tl = m.part("Left thigh", 0xa85a45, -30, 92, limb(-30, 92, 130, 40)), tr = m.part("Right thigh", 0xa85a45, 30, 92, limb(30, 92, 130, 40));
        AlcPuppet.Node sl = m.part("Left shin", 0xc9844f, -30, 232, limb(-30, 232, 130, 32)), sr = m.part("Right shin", 0xc9844f, 30, 232, limb(30, 232, 130, 32));
        AlcPuppet.Node hip = m.part("Hips", 0x8b4a3a, 0, 70, "M-52 34C-20 24 20 24 52 34C60 70 40 104 0 106C-40 104-60 70-52 34Z");
        AlcPuppet.Node ch = m.part("Chest", 0xa85a45, 0, 34, "M-66-150C-30-164 30-164 66-150C72-90 40-20 34 34C10 42-10 42-34 34C-40-20-72-90-66-150Z");
        AlcPuppet.Node al = m.part("Left arm", 0xc9844f, -66, -138, limb(-66, -138, 112, 32)), ar = m.part("Right arm", 0xc9844f, 66, -138, limb(66, -138, 112, 32));
        AlcPuppet.Node fl = m.part("Left forearm", 0xddb65c, -66, -18, limb(-66, -18, 112, 26)), fr = m.part("Right forearm", 0xddb65c, 66, -18, limb(66, -18, 112, 26));
        AlcPuppet.Node hd = m.part("Head", 0xddb65c, 0, -164, "M0-290C36-290 46-256 40-226C34-192 16-172 0-168C-16-172-34-192-40-226C-46-256-36-290 0-290Z");
        m.joint("Hip joint", hip, 100, 0, 25, tl, tr);
        m.joint("Left knee", tl, 100, 0, 60, sl);
        m.joint("Right knee", tr, 100, 0, 60, sr);
        m.joint("Waist", hip, -60, 0, 15, ch);
        AlcPuppet.Node nk = m.joint("Neck", ch, 100, 0, 70, hd);
        m.joint("Shoulders", ch, 100, 0, 35, al, ar);
        m.joint("Left elbow", al, 100, 0, 75, fl);
        m.joint("Right elbow", ar, 100, 0, 75, fr);
        AlcPuppet.Node kick = m.sig("Kick"), sn = m.sig("Snare"), beat = m.sig("Wave 1 beat"), sway = m.curve(m.sig("Wave 1 bar"), -100, 100);
        m.to(sway, hip, "turn", 13);
        m.to(beat, hip, "up", -26);
        m.to(beat, tl, "turn", 28);
        m.to(beat, tr, "turn", -20);
        m.to(sway, ch, "turn", 9);
        m.to(m.curve(sn, 35, 100), al, "turn", 118);
        m.to(m.curve(kick, 30, 100), ar, "turn", -112);
        m.to(kick, fl, "turn", 58);
        m.to(sn, fr, "turn", -62);
        m.to(sn, nk, "reach", 34);
        m.to(beat, sl, "turn", -34);
        return m.p;
    }

    private static AlcPuppet eel() {
        Make m = new Make();
        AlcPuppet.Node before = null;
        AlcPuppet.Node sway = m.curve(m.sig("Wave 1 bar"), -100, 100), slow = m.curve(m.sig("Wave 4 bars"), -100, 100);
        int n = 9;
        for (int i = 0; i < n; i++) {
            double w = i > 0 ? 86 * (1 - i / (double) n * 0.78) : 84, x = 330 - i * 84;
            AlcPuppet.Node q;
            if (i == 0) {
                q = m.part("Head", 0x6fb894, x, 0, "M" + (x - 54) + "-34C" + (x - 20) + "-50 " + (x + 40) + "-34 " + (x + 58) + " 0C" + (x + 40) + " 34 " + (x - 20) + " 50 " + (x - 54) + " 34Z");
                m.to(slow, q, "turn", 14);
                m.to(slow, q, "up", 60);
            } else {
                double r = w / 2, k = r * 0.55;
                q = m.part("Link " + i, i % 2 == 1 ? 0x2f7a78 : 0x3f9a84, x + 44, 0, "M" + (x - 54) + " 0C" + (x - 54) + " " + -k + " " + (x - 30) + " " + -r + " " + x + " " + -r
                        + "C" + (x + 30) + " " + -r + " " + (x + 54) + " " + -k + " " + (x + 54) + " 0C" + (x + 54) + " " + k + " " + (x + 30) + " " + r + " " + x + " " + r
                        + "C" + (x - 30) + " " + r + " " + (x - 54) + " " + k + " " + (x - 54) + " 0Z");
                m.joint(i > 1 ? "Link joint " + i : "Neck", before, 62, 0, 18, q);
                m.to(i == 1 ? sway : m.later(sway, i * 170), q, "turn", 26);
            }
            before = q;
        }
        return m.p;
    }

    // ---------------------------------------------------------------- a new dance

    /** Wire the same parts and joints up to the music in a new way */
    static void surprise(AlcPuppet p, Random rnd) {
        for (AlcPuppet.Node n : new ArrayList<AlcPuppet.Node>(p.nodes)) {
            if (n.t.out.equals(AlcPuppet.SIGNAL)) {
                p.remove(n);
            }
        }
        Map<String, AlcPuppet.Node> made = new HashMap<String, AlcPuppet.Node>();
        List<String> hits = Arrays.asList("Kick", "Snare", "Bass", "Beat", "Hat", "Wave 1 bar"), slow = Arrays.asList("Wave 1 bar", "Wave 4 bars", "Wave 16 bars");
        for (AlcPuppet.Node n : p.parts()) {
            boolean root = p.parent(n) == null;
            double side = n.box().getCenterX() - n.px;
            int flip = side < -5 ? 1 : side > 5 ? -1 : rnd.nextBoolean() ? 1 : -1;
            for (AlcPuppet.Setting s : n.t.set) {
                n.set(s.key, s.def);
            }
            if (root) {
                drive(p, made, rnd, slow.get(rnd.nextInt(3)), "both", n, "turn", 6 + rnd.nextInt(12));
                drive(p, made, rnd, "Wave 1 beat", "", n, "up", 10 + rnd.nextInt(40));
                continue;
            }
            String m = hits.get(rnd.nextInt(6));
            String how = m.startsWith("Wave") ? "both" : new String[]{"", "fall", "late"}[rnd.nextInt(3)];
            drive(p, made, rnd, m, how, n, "turn", flip * (14 + rnd.nextInt(46)));
            if (rnd.nextFloat() < 0.35f) {
                drive(p, made, rnd, hits.get(rnd.nextInt(5)), rnd.nextBoolean() ? "" : "fall", n, "grow", 15 + rnd.nextInt(45));
            }
        }
        for (AlcPuppet.Node n : p.nodes.toArray(new AlcPuppet.Node[0])) {
            if (n.t.id.equals(AlcPuppet.JOINT)) {
                n.set("swing", 15 + rnd.nextInt(70));
                n.set("follow", rnd.nextFloat() < 0.2f ? -rnd.nextInt(100) : 100);
                n.set("reach", 0);
                n.set("flutter", 0);
                n.set("speed", n.t.setting("speed").def);
                if (rnd.nextFloat() < 0.35f) {
                    p.flutter(n, 8 + rnd.nextInt(18));
                }
                if (rnd.nextFloat() < 0.6f) {
                    drive(p, made, rnd, hits.get(rnd.nextInt(3)), "", n, "reach", 20 + rnd.nextInt(70));
                }
            }
        }
        p.tidy();
    }

    private static void drive(AlcPuppet p, Map<String, AlcPuppet.Node> made, Random rnd, String signal, String how, AlcPuppet.Node to, String key, int v) {
        AlcPuppet.Node q = made.get(signal);
        if (q == null) {
            made.put(signal, q = p.add("signal", signal, 0, 0));
        }
        if (how.length() > 0) {
            AlcPuppet.Node c = made.get(signal + how);
            if (c == null) {
                boolean late = how.equals("late"), fall = how.equals("fall");
                c = p.add(late ? "delay" : fall ? "fall" : "curve", late ? "Delay" : fall ? "Fall" : "Curve", 0, 0);
                if (late || fall) {
                    c.set("ms", late ? 60 + rnd.nextInt(240) : 300 + rnd.nextInt(900));
                } else {
                    c.set("lo", -100);
                }
                p.wire(q, c, "a");
                made.put(signal + how, c);
            }
            q = c;
        }
        to.set(key, v);
        p.wire(q, to, key);
    }
}
