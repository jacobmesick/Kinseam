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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Kinseam brush cost for a brush made of nodes: which nodes take the time, and what keeps it moving */
final class AlcGraphCost {

    /** frames measured, after some to warm up; and the longest it may hold up the Lab, ms */
    static final int WARM = 6, FRAMES = 12;
    static final long MOST_MS = 60;
    static final float SHOWN = 0.1f;

    private AlcGraphCost() {
    }

    /** ms a frame to work a stroke out, and each node's share of that and of drawing it (0..1, all nodes together 1) */
    static final class Cost {

        float ms;
        boolean lives;
        final Map<String, Float> shares = new LinkedHashMap<String, Float>();
    }

    /** music that never rests, so everything Live is worked out each frame */
    private static final class Busy implements AlcGraphParts.Music {

        int frame;

        public float now(String source) {
            return 0.55f + 0.45f * (float) Math.sin(frame * 0.7 + source.length());
        }

        public long hits(String source) {
            return frame / 6;
        }

        public float[] wave() {
            return wavy(1);
        }

        public float[] bands() {
            return wavy(0.5f);
        }

        public float level() {
            return now("Level");
        }

        public float bass() {
            return now("Bass");
        }

        public float tempo() {
            return 120;
        }

        public float note() {
            return now("Note");
        }

        private float[] wavy(float size) {
            float[] f = new float[64];
            for (int i = 0; i < f.length; i++) {
                f[i] = size * (float) Math.sin(i * 0.4 + frame) + (1 - size) * 0.5f;
            }
            return f;
        }
    }

    /** a stroke made up to try a brush with: closed if its pen fills (a tap has nothing to tap in here) */
    static void fills(AlcGraph g, AlcGraphParts.Ink k) {
        k.region = g.fill() == null ? null : AlcAreaFill.loop(k.xs, k.ys, k.n, AlcGraphNodes.LEAST);
    }

    /** the stroke the cost probe draws */
    private static AlcGraphParts.Ink ink(AlcGraph g) {
        AlcGraphParts.Ink k = new AlcGraphParts.Ink();
        k.n = 91;
        k.xs = new float[k.n];
        k.ys = new float[k.n];
        k.ps = new float[k.n];
        k.sp = new float[k.n];
        k.tilt = new float[k.n];
        k.ts = new float[k.n];
        k.seed = 5;
        k.cx = AlcCostProbe.W / 2f;
        k.cy = AlcCostProbe.H / 2f;
        k.c1 = Color.WHITE;
        for (int i = 0; i < k.n; i++) {
            float t = i / (k.n - 1f);
            k.xs[i] = AlcCostProbe.W * (0.2f + 0.6f * t);
            k.ys[i] = AlcCostProbe.H * (0.5f - 0.2f * (float) Math.sin(t * Math.PI * 2));
            k.ps[i] = 0.8f;
            k.sp[i] = 0.3f;
            k.tilt[i] = 0.5f;
            k.ts[i] = i * 11;
        }
        fills(g, k);
        for (String s : AlcGraphRun.drawnSources(g)) {
            float[] v = new float[k.n];
            for (int i = 0; i < v.length; i++) {
                v[i] = 0.5f;
            }
            k.drawn.put(s, v);
        }
        return k;
    }

    /** Work a brush out for a few frames. drawMs: what drawing one frame of its stroke takes */
    static Cost measure(AlcGraph g, AlcGraphPins pins, float drawMs) {
        Weighing w = new Weighing(g, pins);
        while (w.step()) {
        }
        return w.cost(drawMs);
    }

    interface Weighed {

        void done(Cost c);
    }

    /** The same, a little at a time on the event thread, so that the window goes on. most: ms at a time */
    static void weigh(AlcGraph g, AlcGraphPins pins, final float drawMs, final int most, final Weighed done) {
        final Weighing w = new Weighing(g, pins);
        final javax.swing.Timer t = new javax.swing.Timer(10, null);
        t.addActionListener(new java.awt.event.ActionListener() {

            public void actionPerformed(java.awt.event.ActionEvent e) {
                long from = System.nanoTime();
                boolean more;
                do {
                    more = w.step();
                } while (more && System.nanoTime() - from < most * 1000000L);
                if (!more) {
                    t.stop();
                    done.done(w.cost(drawMs));
                }
            }
        });
        t.start();
    }

    /** One brush being weighed: a frame with each step */
    static final class Weighing {

        private final AlcGraph g;
        private final AlcGraphRun run;
        private final Busy m = new Busy();
        private Map<String, long[]> before;
        private long spent;
        private int i, frames;

        Weighing(AlcGraph g, AlcGraphPins pins) {
            this.g = g;
            run = new AlcGraphRun(g, ink(g), pins);
        }

        /** false: that was enough */
        boolean step() {
            if (i >= WARM + FRAMES) {
                return false;
            }
            long from = System.nanoTime();
            if (i == WARM || before == null && spent > MOST_MS * 500000) {
                before = run.work();
                frames = 0;
            }
            m.frame = i;
            run.advance(16, m, i * 16, 100);
            run.layout(i * 16);
            frames++;
            i++;
            spent += System.nanoTime() - from;
            // (one that doesn't live is worked out once)
            return i < WARM + FRAMES && run.lives() && !(before != null && spent > MOST_MS * 1000000);
        }

        Cost cost(float drawMs) {
            Map<String, long[]> after = run.work();
            if (before != null && still(before, after)) {   // it could move, but its sliders have it stand still: worked out once
                return share(g, false, null, after, 1, drawMs);
            }
            return share(g, run.lives(), before, after, frames, drawMs);
        }
    }

    /** nothing was worked out between the two */
    private static boolean still(Map<String, long[]> before, Map<String, long[]> after) {
        for (Map.Entry<String, long[]> e : after.entrySet()) {
            long[] was = before.get(e.getKey());
            if (was == null || was[2] != e.getValue()[2]) {
                return false;
            }
        }
        return true;
    }

    /** Each node's time plus its part of the drawing, by the points its marks drew */
    static Cost share(AlcGraph g, boolean lives, Map<String, long[]> before, Map<String, long[]> after, int frames, float drawMs) {
        Cost c = new Cost();
        c.lives = lives;
        Map<String, Float> ms = new LinkedHashMap<String, Float>(), points = new LinkedHashMap<String, Float>();
        float drawn = 0, all = 0;
        for (Map.Entry<String, long[]> e : after.entrySet()) {
            long[] was = before == null ? null : before.get(e.getKey()), now = e.getValue();
            float t = (now[0] - (was == null ? 0 : was[0])) / 1e6f / Math.max(1, frames);
            ms.put(e.getKey(), t);
            c.ms += t;
            // a layer counts the points of its marks too: they are the marks' own
            if (!AlcNodes.LAYER.equals(g.node(e.getKey()).type)) {
                float p = now[1] - (was == null ? 0 : was[1]);
                points.put(e.getKey(), p);
                drawn += p;
            }
        }
        for (Map.Entry<String, Float> e : ms.entrySet()) {
            Float p = points.get(e.getKey());
            float t = e.getValue() + (p == null || drawn <= 0 ? 0 : drawMs * p / drawn);
            c.shares.put(e.getKey(), t);
            all += t;
        }
        for (Map.Entry<String, Float> e : c.shares.entrySet()) {
            e.setValue(all <= 0 ? 0 : e.getValue() / all);
        }
        return c;
    }

    /** what a node is called: a pin by its name, two of a kind by the layer they end in */
    static String title(AlcGraph g, String id) {
        AlcGraph.Node n = g.node(id);
        AlcNodes.Type t = AlcNodes.get(n.type);
        String name = AlcNodes.isPin(n.type) ? g.pinName(n) : t == null ? n.type : t.name;
        int same = 0;
        for (AlcGraph.Node o : g.nodes) {
            same += o.type.equals(n.type) ? 1 : 0;
        }
        List<Integer> into = same < 2 || AlcNodes.isPin(n.type) ? new ArrayList<Integer>() : layersFrom(g, id);
        return name + (into.size() == 1 ? " (layer " + into.get(0) + ")" : "");
    }

    private static List<Integer> layersFrom(AlcGraph g, String id) {
        List<Integer> l = new ArrayList<Integer>();
        List<AlcGraph.Wire> layers = g.connected();
        for (int i = 0; i < layers.size(); i++) {
            if (reaches(g, id, layers.get(i).from, new java.util.HashSet<String>())) {
                l.add(i + 1);
            }
        }
        return l;
    }

    private static boolean reaches(AlcGraph g, String from, String to, java.util.Set<String> seen) {
        if (from.equals(to)) {
            return true;
        }
        for (AlcGraph.Wire w : g.wires) {
            if (w.broken == null && w.to.equals(to) && seen.add(w.from) && reaches(g, from, w.from, seen)) {
                return true;
            }
        }
        return false;
    }

    private static String fix(AlcGraph g, String id) {
        AlcGraph.Node n = g.node(id);
        String group = AlcNodes.get(n.type).group;
        if ("grow".equals(n.type)) {
            return "fewer Seeds or Branches";
        } else if ("cells".equals(n.type)) {
            return "bigger cells, or a narrower Band";
        } else if ("contours".equals(n.type)) {
            return "a wider Spacing, or a narrower Band";
        } else if ("lattice".equals(n.type)) {
            return "a bigger Size, or a narrower Width";
        } else if ("topography".equals(n.type)) {
            return "a lower Detail, or a narrower Spread";
        } else if ("particles".equals(n.type)) {
            return "fewer particles, or a shorter Life";
        } else if ("mirror".equals(n.type) || "rows".equals(n.type) || "repeat".equals(n.type) || "turn".equals(n.type)) {
            return "fewer copies";
        } else if (AlcNodes.SVG.equals(n.type)) {
            return "fewer points into it, or a simpler drawing";
        } else if ("Marks".equals(group)) {
            return AlcNodes.get(n.type).takes("a") == AlcNodes.Kind.POINTS ? "fewer points into it, or a smaller Size" : "a smoother or shorter path into it";
        } else if ("Points".equals(group)) {
            return "a wider Spacing, or fewer points";
        } else if (AlcNodes.LAYER.equals(n.type)) {
            return "fewer Steps on the toolbar, or one colour for the layer";
        } else if ("Paths".equals(group)) {
            return "fewer or shorter paths into it";
        }
        return "fine as it is";
    }

    /** The causes the Weight strip shows: what keeps it moving, then the three dearest nodes */
    static List<AlcCostProbe.Part> causes(AlcGraph g, Cost c) {
        List<AlcCostProbe.Part> out = new ArrayList<AlcCostProbe.Part>();
        if (c.lives) {
            List<String> live = new ArrayList<String>();
            for (String id : c.shares.keySet()) {
                AlcGraph.Node n = g.node(id);
                String name = AlcNodes.get(n.type).name;
                if (AlcNodes.source(n.type) != null && !AlcLab.isPen(AlcNodes.source(n.type)) && !"drawn".equals(g.choice(n, "when")) && !live.contains(name)) {
                    live.add(name);
                }
            }
            out.add(new AlcCostProbe.Part((live.isEmpty() ? "The music" : String.join(", ", live)) + (live.size() > 1 ? " are" : " is")
                    + " live: the stroke never stops moving", "set When to As drawn where it needn't move after you let go", 0, true));
        }
        List<AlcCostProbe.Part> nodes = new ArrayList<AlcCostProbe.Part>();
        for (Map.Entry<String, Float> e : c.shares.entrySet()) {
            nodes.add(new AlcCostProbe.Part(title(g, e.getKey()), fix(g, e.getKey()), e.getValue(), false));
        }
        AlcCostProbe.sort(nodes);
        out.addAll(nodes.subList(0, Math.min(3, nodes.size())));
        return out;
    }

    /** What the canvas writes under the dear nodes: "41%" */
    static Map<String, String> notes(Map<String, Float> shares) {
        Map<String, String> m = new LinkedHashMap<String, String>();
        for (Map.Entry<String, Float> e : shares.entrySet()) {
            if (e.getValue() > SHOWN) {
                m.put(e.getKey(), Math.round(e.getValue() * 100) + "% of the weight");
            }
        }
        return m;
    }
}
