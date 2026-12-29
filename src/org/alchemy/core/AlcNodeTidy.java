/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Lays nodes out for the Brush Lab and the Puppet Layers: columns from left to right in the order things happen, a signal
 * just before what it feeds, and no wire behind a node if there is a way round. It starts from the order the wires give and then tries
 * small moves, keeping each one that makes the picture calmer, so the same nodes always end up the same way.
 */
final class AlcNodeTidy {

    /** a node, a folded group: anything that stands on the canvas */
    static final class Box {

        final Object key;
        /** above: room it needs over its title line (a preview) */
        final double w, h, above;
        /** where its title line starts: the answer */
        double x, y;
        private int col, order, part;

        Box(Object key, double w, double h, double above) {
            this.key = key;
            this.w = w;
            this.h = h;
            this.above = above;
        }
    }

    static final class Wire {

        final Box a, b;
        /** its sockets, down from the title line's top */
        final double out, in;
        /** what the drawing (or the puppet) hangs together by, not a signal or a colour */
        final boolean road;

        Wire(Box a, double out, Box b, double in, boolean road) {
            this.a = a;
            this.out = out;
            this.b = b;
            this.in = in;
            this.road = road;
        }
    }

    private static final int GRID = AlcNodeSkin.GRID, GAP = 24, BETWEEN = 80, STEPS = 20;
    /** how often the way of a wire is worked out at most: two seconds, for a brush bigger than any so far */
    private static final int TRIES = 1200000;

    private final List<Box> all;
    private final List<Wire> wires;
    /** true: from the first part outwards (a puppet). false: back from the end (a brush) */
    private final boolean outwards;
    // the island being laid
    private List<Box> now;
    private List<Wire> has;
    private List<List<Box>> cols;
    private int tries;

    private AlcNodeTidy(List<Box> all, List<Wire> wires, boolean outwards) {
        this.all = all;
        this.wires = new ArrayList<Wire>();
        for (Wire w : wires) {
            if (w.a != w.b) {
                this.wires.add(w);
            }
        }
        this.outwards = outwards;
    }

    /** Give every box its place, the first at the top left */
    static void lay(List<Box> boxes, List<Wire> wires, boolean outwards, double left, double top) {
        new AlcNodeTidy(boxes, wires, outwards).lay(left, top);
    }

    private static double up(double v) {
        return Math.ceil(v / GRID - 1e-6) * GRID;
    }

    private static double near(double v) {
        return Math.round(v / GRID) * GRID;
    }

    private void lay(double left, double top) {
        double y = near(top);
        left = near(left);
        List<Box> alone = new ArrayList<Box>();
        for (List<Box> l : islands()) {
            if (l.size() == 1) {
                alone.addAll(l);
                continue;
            }
            island(l);
            double high = Double.MAX_VALUE, low = -high, first = high;
            for (Box b : l) {
                high = Math.min(high, b.y - b.above);
                low = Math.max(low, b.y + b.h);
                first = Math.min(first, b.x);
            }
            double dy = up(y - high);
            for (Box b : l) {
                b.x += left - first;
                b.y += dy;
            }
            y = up(low + dy + 60);
        }
        // the ones without a wire: in rows under it all
        double x = left, low = y;
        for (Box b : alone) {
            if (x > left && x + b.w > left + 1100) {
                x = left;
                y = up(low + GAP);
            }
            b.x = x;
            b.y = up(y + b.above);
            low = Math.max(low, b.y + b.h);
            x = up(x + b.w + 40);
        }
    }

    /** the boxes that hang together, in their order */
    private List<List<Box>> islands() {
        for (int i = 0; i < all.size(); i++) {
            all.get(i).part = i;
        }
        for (boolean more = true; more;) {
            more = false;
            for (Wire w : wires) {
                int p = Math.min(w.a.part, w.b.part);
                more |= w.a.part != w.b.part;
                w.a.part = w.b.part = p;
            }
        }
        List<List<Box>> l = new ArrayList<List<Box>>();
        for (int i = 0; i < all.size(); i++) {
            List<Box> one = new ArrayList<Box>();
            for (Box b : all) {
                if (b.part == i) {
                    one.add(b);
                }
            }
            if (!one.isEmpty()) {
                l.add(one);
            }
        }
        java.util.Collections.sort(l, new java.util.Comparator<List<Box>>() {

            public int compare(List<Box> a, List<Box> b) {
                return b.size() - a.size();
            }
        });
        return l;
    }

    private void island(List<Box> l) {
        now = l;
        has = new ArrayList<Wire>();
        for (Wire w : wires) {
            if (l.contains(w.a)) {
                has.add(w);
            }
        }
        columns();
        start();
        settle();
        better();
    }

    // ---------------------------------------------------------------- columns, counted from the right

    private void columns() {
        int deep = 0;
        for (Box b : now) {
            b.col = -1;
        }
        if (outwards) {
            for (Box b : now) {
                boolean on = false;
                for (Wire w : has) {
                    on |= w.road && (w.a == b || w.b == b);
                }
                b.order = on ? depth(b, new HashSet<Box>()) : -1;
                deep = Math.max(deep, b.order);
            }
            for (Box b : now) {
                b.col = b.order < 0 ? -1 : deep - b.order;
            }
        }
        for (Box b : now) {
            back(b, new HashSet<Box>());
        }
        for (Box b : now) {   // it leads nowhere yet: right after what it comes from, not over at the end
            int from = Integer.MAX_VALUE;
            boolean ends = true;
            for (Wire w : has) {
                ends &= w.a != b;
                from = w.b == b ? Math.min(from, w.a.col) : from;
            }
            if (ends && !outwards && b.col == 0 && from < Integer.MAX_VALUE && from > 0) {
                b.col = from - 1;
            }
        }
        int most = 0, least = Integer.MAX_VALUE;
        for (Box b : now) {
            most = Math.max(most, b.col);
            least = Math.min(least, b.col);
        }
        cols = new ArrayList<List<Box>>();
        for (int c = 0; c <= most - least; c++) {
            cols.add(new ArrayList<Box>());
        }
        for (Box b : now) {
            b.col = most - b.col;   // from here on from the left
            cols.get(b.col).add(b);
        }
        double x = 0;
        for (List<Box> c : cols) {
            double w = 0;
            for (Box b : c) {
                b.x = x;
                w = Math.max(w, b.w);
            }
            x = c.isEmpty() ? x : up(x + w + BETWEEN);
        }
    }

    /** how many parts and joints it hangs from */
    private int depth(Box b, Set<Box> on) {
        int d = 0;
        if (on.add(b)) {
            for (Wire w : has) {
                if (w.b == b && w.road) {
                    d = Math.max(d, depth(w.a, on) + 1);
                }
            }
            on.remove(b);
        }
        return d;
    }

    /** one before the first of what it feeds */
    private int back(Box b, Set<Box> on) {
        if (b.col < 0 && on.add(b)) {
            int c = 0;
            for (Wire w : has) {
                if (w.a == b && !on.contains(w.b)) {
                    c = Math.max(c, back(w.b, on) + 1);
                }
            }
            b.col = c;
            on.remove(b);
        }
        return Math.max(0, b.col);
    }

    // ---------------------------------------------------------------- a first go

    private int count;

    private void start() {
        for (Box b : now) {
            b.order = -1;
        }
        count = 0;
        for (int c = cols.size() - 1; c >= 0; c--) {
            for (Box b : cols.get(c)) {
                number(b);
            }
        }
        for (List<Box> c : cols) {
            java.util.Collections.sort(c, new java.util.Comparator<Box>() {

                public int compare(Box a, Box b) {
                    return a.order - b.order;
                }
            });
            double y = 0;
            for (Box b : c) {
                b.y = up(y + b.above);
                y = b.y + b.h + GAP;
            }
        }
    }

    /** From the end back, the uppermost wire first */
    private void number(Box b) {
        if (b.order >= 0) {
            return;
        }
        b.order = count++;
        List<Wire> in = new ArrayList<Wire>();
        for (Wire w : has) {
            if (w.b == b) {
                in.add(w);
            }
        }
        java.util.Collections.sort(in, new java.util.Comparator<Wire>() {

            public int compare(Wire a, Wire b) {
                return Double.compare(a.in, b.in);
            }
        });
        for (Wire w : in) {
            number(w.a);
        }
    }

    /** Each where its wires would like it, without changing who is above whom */
    private void settle() {
        for (int turn = 0; turn < 8; turn++) {
            for (int i = 0; i < cols.size(); i++) {
                List<Box> c = cols.get(turn % 2 == 0 ? cols.size() - 1 - i : i);
                double[] want = new double[c.size()];
                for (int k = 0; k < want.length; k++) {
                    double sum = 0, n = 0;
                    for (Wire w : has) {
                        if (w.a == c.get(k) || w.b == c.get(k)) {
                            double by = w.road ? 4 : 1;
                            sum += by * (w.a == c.get(k) ? w.b.y + w.in - w.out : w.a.y + w.out - w.in);
                            n += by;
                        }
                    }
                    want[k] = n == 0 ? c.get(k).y : near(sum / n);
                }
                for (int k = 0; k < want.length; k++) {
                    c.get(k).y = want[k];
                }
                for (int turnBack = 0; turnBack < 30; turnBack++) {   // two too close share the way
                    boolean met = false;
                    for (int k = 1; k < want.length; k++) {
                        Box a = c.get(k - 1), b = c.get(k);
                        double over = a.y + a.h + GAP - (b.y - b.above);
                        if (over > 0) {
                            a.y -= Math.floor(over / 2 / GRID) * GRID;
                            b.y = up(a.y + a.h + GAP + b.above);
                            met = true;
                        }
                    }
                    if (!met) {
                        break;
                    }
                }
                down(c, 0);
            }
        }
    }

    /** From this one on, down until none meets the one above it */
    private static void down(List<Box> c, int from) {
        for (int k = Math.max(1, from); k < c.size(); k++) {
            Box a = c.get(k - 1), b = c.get(k);
            b.y = Math.max(b.y, up(a.y + a.h + GAP + b.above));
        }
    }

    private static void upward(List<Box> c, int from) {
        for (int k = from; k > 0; k--) {
            Box a = c.get(k - 1), b = c.get(k);
            a.y = Math.min(a.y, Math.floor((b.y - b.above - GAP - a.h) / GRID) * GRID);
        }
    }

    // ---------------------------------------------------------------- small moves

    private void better() {
        double best = cost();
        tries = 0;
        for (int round = 0; round < 40; round++) {
            double was = best;
            for (Box b : new ArrayList<Box>(now)) {
                for (double y : places(b)) {
                    for (int how = 0; how < 3 && tries < TRIES; how++) {
                        double[] ys = keep();
                        List<List<Box>> order = new ArrayList<List<Box>>();
                        for (List<Box> c : cols) {
                            order.add(new ArrayList<Box>(c));
                        }
                        if (how == 0) {
                            put(b, y);
                        } else if (how == 1) {
                            chain(b, y - b.y);
                        } else {
                            below(b, y - b.y);
                        }
                        tries += has.size();
                        double c = cost();
                        if (c < best - 0.01) {
                            best = c;
                        } else {
                            for (int i = 0; i < ys.length; i++) {
                                now.get(i).y = ys[i];
                            }
                            cols = order;
                        }
                    }
                }
            }
            if (best > was - 0.5 || tries >= TRIES) {
                break;
            }
        }
    }

    private double[] keep() {
        double[] l = new double[now.size()];
        for (int i = 0; i < l.length; i++) {
            l[i] = now.get(i).y;
        }
        return l;
    }

    /** where it might stand better: level with what it is wired to, between two others, or a little higher or lower */
    private double[] places(Box b) {
        Set<Double> l = new java.util.TreeSet<Double>();
        for (Wire w : has) {
            if (w.a == b || w.b == b) {
                double y = w.a == b ? w.b.y + w.in - w.out : w.a.y + w.out - w.in;
                l.add(Math.floor(y / GRID) * GRID);
                l.add(up(y));
            }
        }
        for (Box q : cols.get(b.col)) {
            if (q != b) {
                l.add(up(q.y + q.h + GAP + b.above));
                l.add(Math.floor((q.y - q.above - GAP - b.h) / GRID) * GRID);
            }
        }
        for (int d : new int[]{-60, -40, -20, 20, 40, 60}) {
            l.add(b.y + d);
        }
        l.remove(b.y);
        double[] a = new double[l.size()];
        int i = 0;
        for (Double y : l) {
            a[i++] = y;
        }
        return a;
    }

    /** To y in its column; the others there make way */
    private void put(Box b, double y) {
        List<Box> c = cols.get(b.col);
        c.remove(b);
        b.y = y;
        int k = 0;
        while (k < c.size() && c.get(k).y + c.get(k).h / 2 < b.y + b.h / 2) {
            k++;
        }
        c.add(k, b);
        upward(c, k);
        down(c, k + 1);
    }

    /** With all it stands level with along the road */
    private void chain(Box b, double by) {
        List<Box> l = new ArrayList<Box>();
        l.add(b);
        for (int i = 0; i < l.size(); i++) {
            for (Wire w : has) {
                if (w.road && Math.abs(w.a.y + w.out - w.b.y - w.in) < 1) {
                    Box q = w.a == l.get(i) ? w.b : w.b == l.get(i) ? w.a : null;
                    if (q != null && !l.contains(q)) {
                        l.add(q);
                    }
                }
            }
        }
        for (Box q : l) {
            put(q, q.y + by);
        }
    }

    /** With all below it in its column (up: with all above it) */
    private void below(Box b, double by) {
        List<Box> c = cols.get(b.col);
        int k = c.indexOf(b);
        if (by > 0) {
            for (int i = k; i < c.size(); i++) {
                c.get(i).y += by;
            }
        } else {
            for (int i = 0; i <= k; i++) {
                c.get(i).y += by;
            }
        }
    }

    // ---------------------------------------------------------------- how calm it is

    private double[][] px = new double[0][], py = px;

    private double cost() {
        double high = Double.MAX_VALUE, low = -high, sum = 0;
        for (Box b : now) {
            high = Math.min(high, b.y - b.above);
            low = Math.max(low, b.y + b.h);
        }
        sum += (low - high) * 1.5;
        int n = has.size();
        if (px.length < n) {
            px = new double[n][STEPS + 1];
            py = new double[n][STEPS + 1];
        }
        for (int i = 0; i < n; i++) {
            Wire w = has.get(i);
            sum += Math.abs(w.a.y + w.out - w.b.y - w.in) * (w.road ? 2 : 0.7);
            trace(w, px[i], py[i]);
            for (int c = w.a.col; c <= w.b.col; c++) {
                for (Box b : cols.get(c)) {
                    int in = b == w.a || b == w.b ? 0 : behind(b, px[i], py[i]);
                    sum += in == 0 ? 0 : 3000 + 40 * in;
                }
            }
        }
        for (int i = 0; i < n; i++) {
            for (int k = 0; k < i; k++) {
                Wire a = has.get(i), b = has.get(k);
                if (a.a != b.a && a.b != b.b && cross(i, k)) {
                    sum += a.road && b.road ? 400 : a.road || b.road ? 150 : 80;
                }
            }
        }
        return sum;
    }

    /** the way the wire is drawn */
    private static void trace(Wire w, double[] x, double[] y) {
        double x1 = w.a.x + w.a.w, y1 = w.a.y + w.out, x2 = w.b.x, y2 = w.b.y + w.in, h = Math.max(36, Math.abs(x2 - x1) * 0.5);
        for (int i = 0; i <= STEPS; i++) {
            double t = i / (double) STEPS, u = 1 - t, a = u * u * u, b = 3 * u * u * t, c = 3 * u * t * t, d = t * t * t;
            x[i] = a * x1 + b * (x1 + h) + c * (x2 - h) + d * x2;
            y[i] = (a + b) * y1 + (c + d) * y2;
        }
    }

    /** how much of the wire runs behind it */
    private static int behind(Box b, double[] x, double[] y) {
        int n = 0;
        double top = b.y - b.above - 3, end = b.y + b.h + 3;
        for (int i = 0; i < STEPS; i++) {
            if (x[i + 1] > b.x - 3 && x[i] < b.x + b.w + 3 && Math.max(y[i], y[i + 1]) > top && Math.min(y[i], y[i + 1]) < end) {
                n++;
            }
        }
        return n;
    }

    private boolean cross(int i, int k) {
        double[] ax = px[i], ay = py[i], bx = px[k], by = py[k];
        if (ax[STEPS] <= bx[0] || bx[STEPS] <= ax[0] || Math.max(ay[0], ay[STEPS]) < Math.min(by[0], by[STEPS]) || Math.max(by[0], by[STEPS]) < Math.min(ay[0], ay[STEPS])) {
            return false;
        }
        int side = 0;
        for (int s = 0, q = 0; s <= STEPS; s++) {   // both run to the right: which is lower, along the way they share
            if (ax[s] < bx[0] || ax[s] > bx[STEPS]) {
                continue;
            }
            while (q < STEPS - 1 && bx[q + 1] < ax[s]) {
                q++;
            }
            double wide = bx[q + 1] - bx[q], at = wide < 1e-9 ? by[q] : by[q] + (by[q + 1] - by[q]) * (ax[s] - bx[q]) / wide, d = ay[s] - at;
            int now = Math.abs(d) < 0.5 ? 0 : d > 0 ? 1 : -1;
            if (now != 0 && side != 0 && now != side) {
                return true;
            }
            side = now == 0 ? side : now;
        }
        return false;
    }

    /** How many times a wire runs behind a node, or back to the left, as they stand now (for checks) */
    static int hidden(List<Box> boxes, List<Wire> wires) {
        int n = 0;
        double[] x = new double[STEPS + 1], y = new double[STEPS + 1];
        for (Wire w : wires) {
            trace(w, x, y);
            n += w.b.x < w.a.x + w.a.w ? 1 : 0;
            for (Box b : boxes) {
                n += b != w.a && b != w.b && behind(b, x, y) > 0 ? 1 : 0;
            }
        }
        return n;
    }

    /** How many boxes lie on another (for checks) */
    static int meeting(List<Box> boxes) {
        int n = 0;
        for (Box a : boxes) {
            for (Box b : boxes) {
                n += a != b && a.x < b.x + b.w && b.x < a.x + a.w && a.y - a.above < b.y + b.h && b.y - b.above < a.y + a.h ? 1 : 0;
            }
        }
        return n / 2;
    }
}
