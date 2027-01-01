/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Kinseam puppets: where every part is this frame. The signals run through the nodes; each part turns round its
 * pivot on its parent, passed on as much as its Joint says, and swings after it like something hung on a string.
 */
final class AlcPuppetRig {

    /** The music and the tempo waves, as Modulation names them */
    static final String[] SIGNALS = signals();
    static final String INTENSITY = AlcLab.INTENSITY;

    private static String[] signals() {
        List<String> l = new ArrayList<String>(Arrays.asList(AlcModulation.sources()));
        l.add(0, INTENSITY);
        l.addAll(Arrays.asList(AlcLab.SECTIONS));
        l.add("Noise");
        l.addAll(Arrays.asList(AlcLab.HITS));
        return l.toArray(new String[0]);
    }

    static String describe(String signal) {
        return AlcLab.isHit(signal) ? "A new random amount on each " + signal.substring(0, signal.indexOf(' ')).toLowerCase(java.util.Locale.ROOT) + ", kept until the next"
                : signal.equals("Noise") ? "Drifts smoothly up and down by itself, never the same twice" : AlcLab.describe(signal);
    }

    /** What one of them is now, 0 to 1 */
    static float hear(String signal, long ms) {
        return AlcLab.isHit(signal) ? AlcGraphParts.chance(signal.hashCode(), AlcLab.hits(signal))
                : signal.equals("Noise") ? 0.5f + 0.5f * AlcLab.noise(4711, ms / 1500.0) : AlcLab.music(signal, ms);
    }

    /** Where the signals come from */
    interface Source {

        float signal(String name);
    }

    /** What a node remembers from frame to frame */
    static final class State {

        private static final float NONE = Float.NaN;
        float turn = NONE, across = NONE, up = NONE, grow = NONE, follow = NONE, reach = NONE;
        /** where it is: its pivot, turn and size, and all of it as one */
        double x, y, r = Double.NaN, scale = 1;
        /** -1: seen in a mirror, left and right or up and down (its own flips and those of what it hangs on) */
        int fx = 1, fy = 1;
        AffineTransform m = new AffineTransform();
        float ink = 1, show = 1;
        /** how fast it swings and its pivot moves */
        double spin, vx, vy;
        /** how far a hand has moved it: it springs back once let go */
        double handR, handX, handY;
        /** its turn without the flutter */
        double bend;
        /** a joint's flutter: how far, where in its beat (0 to 1), and the frame it was moved on */
        float flutter = NONE;
        double beat;
        long beatOn = -1;
        /** Fall and Delay */
        float held = NONE;
        /** a node the Brush Lab has too */
        AlcNodeChange change;
        final ArrayDeque<double[]> past = new ArrayDeque<double[]>();
    }

    private final Map<Integer, State> states = new HashMap<Integer, State>();
    private final Map<Integer, Float> values = new HashMap<Integer, Float>();
    private AlcPuppet p;
    private Source source;
    private double now;
    private float dt;
    private long frame;
    /** the part a hand holds (0: none) */
    int grabbed;

    State state(int id) {
        State s = states.get(Integer.valueOf(id));
        if (s == null) {
            states.put(Integer.valueOf(id), s = new State());
        }
        return s;
    }

    /** What this node gives now */
    float value(int id) {
        Float v = values.get(Integer.valueOf(id));
        return v == null ? 0 : v.floatValue();
    }

    /** A frame, dt seconds after the last; now: seconds on any steady clock */
    void step(AlcPuppet puppet, Source src, double now, float dt) {
        p = puppet;
        source = src;
        this.now = now;
        this.dt = Math.max(0.001f, Math.min(0.05f, dt));
        frame++;
        values.clear();
        for (AlcPuppet.Node n : p.nodes) {
            if (n.t.out.equals(AlcPuppet.SIGNAL)) {
                give(n);
            }
        }
        Map<Integer, Boolean> done = new HashMap<Integer, Boolean>();
        for (AlcPuppet.Node n : p.nodes) {
            if (n.isPart()) {
                place(n, done);
            }
        }
        for (Iterator<Integer> it = states.keySet().iterator(); it.hasNext();) {
            if (p.node(it.next().intValue()) == null) {
                it.remove();
            }
        }
    }

    /** Every part where it was drawn, at rest */
    void rest() {
        states.clear();
        values.clear();
    }

    private float in(AlcPuppet.Node n, String key) {
        AlcPuppet.Node f = p.source(n, key);
        return f == null ? 0 : give(f);
    }

    private float give(AlcPuppet.Node n) {
        Float had = values.get(Integer.valueOf(n.id));
        if (had != null) {
            return had.floatValue();
        }
        values.put(Integer.valueOf(n.id), Float.valueOf(0));
        String t = n.t.id;
        float v = 0;
        if (t.equals("signal")) {
            v = source.signal(n.name);
        } else if (t.equals("number")) {
            v = num(n, "v") / 100;
        } else if (t.equals("curve")) {
            float f = in(n, "a");
            int shape = pick(n, "shape");
            v = lerp(num(n, "lo"), num(n, "hi"), shape == 0 ? f : AlcLab.shape(AlcRecipe.SHAPES[shape], f)) / 100;
        } else if (t.equals("fall")) {
            State s = state(n.id);
            float a = in(n, "a");
            s.held = Float.isNaN(s.held) || a > s.held ? a : Math.max(a, s.held * (float) Math.exp(-dt * 3000 / Math.max(1, num(n, "ms"))));
            v = s.held;
        } else if (t.equals("delay")) {
            State s = state(n.id);
            s.past.addLast(new double[]{now, in(n, "a")});
            double want = now - Math.max(0, num(n, "ms")) / 1000.0;
            double[] first = s.past.getFirst();
            while (s.past.size() > 1) {
                double[] was = s.past.removeFirst();
                if (s.past.getFirst()[0] > want) {
                    s.past.addFirst(was);
                    first = was;
                    break;
                }
                first = s.past.getFirst();
            }
            v = first[0] <= want ? (float) first[1] : 0;
        } else if (t.equals("math")) {
            float a = in(n, "a"), b = in(n, "b");
            v = n.op.equals("add") ? a + b : n.op.equals("subtract") ? a - b : n.op.equals("biggest") ? Math.max(a, b)
                    : n.op.equals("smallest") ? Math.min(a, b) : a * b;
        } else if (n.t.shared) {
            State s = state(n.id);
            if (s.change == null) {
                s.change = AlcNodeChange.make(t);
            }
            Hands r = new Hands(n);
            s.change.step(r, dt * 1000, Math.round(now * 1000));
            v = s.change.give(r);
        }
        v = v != v ? 0 : Math.max(-20, Math.min(20, v));
        values.put(Integer.valueOf(n.id), Float.valueOf(v));
        return v;
    }

    /** What is in the hands of a node the Brush Lab has too */
    private final class Hands implements AlcNodeChange.Reads {

        private final AlcPuppet.Node n;

        Hands(AlcPuppet.Node n) {
            this.n = n;
        }

        public boolean has(String socket) {
            return p.source(n, socket) != null;
        }

        public float in(String socket, float none) {
            return has(socket) ? AlcPuppetRig.this.in(n, socket) : none;
        }

        public float num(String setting) {
            return AlcPuppetRig.this.num(n, setting);
        }

        public int pick(String setting) {
            return AlcPuppetRig.this.pick(n, setting);
        }

        public long salt() {
            return n.id * 1000003L;
        }
    }

    /** A setting of a signal node as it is now: its slider times what is plugged in, never past its ends */
    private float num(AlcPuppet.Node n, String key) {
        AlcPuppet.Setting s = n.t.setting(key);
        float v = n.get(key);
        return (p.into(n.id, key) == null ? v : Math.max(s.lo, Math.min(s.hi, v * in(n, key)))) / s.per;
    }

    /** ...and of a list: which one. A signal picks, from the first at 0 to the last at 1 */
    private int pick(AlcPuppet.Node n, String key) {
        int most = n.t.setting(key).hi;
        return p.into(n.id, key) == null ? n.get(key) : Math.max(0, Math.min(most, (int) (in(n, key) * (most + 1))));
    }

    /** A setting as it is now: its slider, times what is plugged in; Movement takes it from its rest */
    float live(AlcPuppet.Node n, String key) {
        if (n.t.out.equals(AlcPuppet.SIGNAL)) {   // Movement is for what moves: the sums stay right
            return p == null ? n.get(key) : n.t.setting(key).choices != null ? pick(n, key) : num(n, key) * n.t.setting(key).per;
        }
        float v = n.get(key), rest = n.t.setting(key).def;
        if (p != null && p.into(n.id, key) != null) {
            v *= in(n, key);
        }
        return key.equals("swing") || key.equals("speed") || p == null ? v : rest + (v - rest) * p.movement / 100f;
    }

    /** easing over about two frames, so a kick isn't a jerk */
    private float ease(float was, float to) {
        return Float.isNaN(was) ? to : was + (to - was) * (float) (1 - Math.exp(-dt / 0.028));
    }

    private void place(AlcPuppet.Node n, Map<Integer, Boolean> done) {
        if (done.put(Integer.valueOf(n.id), Boolean.TRUE) != null) {
            return;
        }
        AlcPuppet.Node parent = p.parent(n), j = parent == null ? null : p.joint(n);
        if (parent != null) {
            place(parent, done);
        }
        State s = state(n.id);
        s.turn = ease(s.turn, live(n, "turn"));
        s.across = ease(s.across, live(n, "across"));
        s.up = ease(s.up, live(n, "up"));
        s.grow = ease(s.grow, live(n, "grow"));
        s.ink = ease(s.ink, Math.max(0.05f, live(n, "ink") / 100));
        s.show = Math.max(0, Math.min(1, live(n, "show") / 100));
        if (grabbed != n.id) {
            double k = Math.exp(-dt / 0.14);
            s.handR *= k;
            s.handX *= k;
            s.handY *= k;
        }
        double flap = parent == null || grabbed == n.id ? 0 : flutter(n, j, parent);
        double turn = Math.toRadians(s.turn), size = Math.max(0.05, 1 + s.grow / 100), x, y, target, swing = 0;
        Rectangle2D box = n.box();
        State up = parent == null ? null : state(parent.id);
        int ux = up == null ? 1 : up.fx, uy = up == null ? 1 : up.fy;
        s.fx = n.flipX ? -ux : ux;
        s.fy = n.flipY ? -uy : uy;
        turn *= s.fx * s.fy;   // in a mirror it turns the other way
        flap *= s.fx * s.fy;
        if (parent != null) {
            State q = up;
            s.follow = ease(s.follow, live(j, "follow") / 100);
            s.reach = ease(s.reach, live(j, "reach"));
            swing = Math.max(0, Math.min(1, live(j, "swing") / 100));
            Point2D at = q.m.transform(new Point2D.Float(n.px, n.py), null);
            Rectangle2D pb = parent.box();
            double ox = box.getCenterX() - pb.getCenterX(), oy = box.getCenterY() - pb.getCenterY(), l = Math.max(1e-3, Math.hypot(ox, oy));
            double lx = ux * ox / l * s.reach + s.fx * s.across, ly = uy * oy / l * s.reach - s.fy * s.up;
            double c = Math.cos(q.r) * q.scale, d = Math.sin(q.r) * q.scale;
            x = at.getX() + c * lx - d * ly + s.handX;
            y = at.getY() + d * lx + c * ly + s.handY;
            size *= q.scale;
            target = q.r * s.follow + turn + s.handR;
        } else {
            x = n.px + s.fx * s.across + s.handX;
            y = n.py - s.fy * s.up + s.handY;
            target = turn + s.handR;
        }
        if (Double.isNaN(s.r) || swing < 0.02 || grabbed == n.id) {
            s.bend = target;
            s.spin = 0;
            s.vx = s.vy = 0;
        } else {
            double z = Math.sqrt(swing), k = 1000 + (26 - 1000) * z, damp = 2 * Math.sqrt(k) * (1 + (0.13 - 1) * z);
            double vx = (x - s.x) / dt, vy = (y - s.y) / dt;
            double ax = Math.max(-9000, Math.min(9000, (vx - s.vx) / dt)), ay = Math.max(-9000, Math.min(9000, (vy - s.vy) / dt));
            s.vx = vx;
            s.vy = vy;
            // its middle lags behind as its pivot is pulled along
            double mx = s.fx * (box.getCenterX() - n.px), my = s.fy * (box.getCenterY() - n.py), l = Math.max(60, Math.hypot(mx, my));
            double c = Math.cos(s.bend), d = Math.sin(s.bend), dx = (mx * c - my * d) / l, dy = (mx * d + my * c) / l;
            double push = -(dx * ay - dy * ax) / l * swing * 0.6;
            int steps = 3;
            for (int i = 0; i < steps; i++) {
                s.spin = Math.max(-26, Math.min(26, s.spin + (k * (target - s.bend) - damp * s.spin + push) * dt / steps));
                s.bend = Math.max(target - 2.4, Math.min(target + 2.4, s.bend + s.spin * dt / steps));
            }
        }
        s.r = s.bend + flap;   // on top of the swing: something loose can't follow a quick flutter
        s.x = x;
        s.y = y;
        s.scale = Math.min(20, size);
        double c = Math.cos(s.r) * s.scale, d = Math.sin(s.r) * s.scale;
        // the same transform again if it stands still: nothing has to be drawn anew for it
        double a = c * s.fx, b = d * s.fx, e = -d * s.fy, f = c * s.fy;
        double[] v = {a, b, e, f, x - a * n.px - e * n.py, y - b * n.px - f * n.py}, w = new double[6];
        s.m.getMatrix(w);
        for (int i = 0; i < 6; i++) {
            if (Math.abs(v[i] - w[i]) > (i < 4 ? 2e-5 : 0.02)) {
                s.m = new AffineTransform(v);
                break;
            }
        }
    }

    /**
     * How far this part is out by its joint's flutter now. The joint goes on from where it is in its beat, however its
     * speed changes, and all its parts share that beat; those on the left and on the right turn against each other.
     */
    private double flutter(AlcPuppet.Node n, AlcPuppet.Node j, AlcPuppet.Node parent) {
        State q = state(j.id);
        if (q.beatOn != frame) {
            q.beatOn = frame;
            q.flutter = ease(q.flutter, live(j, "flutter"));
            if (q.flutter > 0.05f) {
                q.beat += Math.max(0, Math.min(900, live(j, "speed"))) / 60 * dt;
                q.beat -= Math.floor(q.beat);
            } else {
                q.beat = 0;
            }
        }
        if (q.flutter <= 0.05f) {
            return 0;
        }
        double mx = n.box().getCenterX() - n.px, my = n.box().getCenterY() - n.py;
        double side = Math.abs(mx) > 0.15 * Math.abs(my) ? mx : n.px - parent.box().getCenterX();
        return Math.toRadians(q.flutter) * Math.sin(2 * Math.PI * q.beat) * (side > 0 ? -1 : 1);
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }
}
