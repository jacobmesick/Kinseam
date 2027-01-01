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
import java.awt.geom.GeneralPath;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import org.alchemy.core.AlcGraphParts.At;
import org.alchemy.core.AlcGraphParts.Marks;
import org.alchemy.core.AlcGraphParts.Path;
import org.alchemy.core.AlcGraphParts.Points;

/**
 * Kinseam: what the Tessellation brush is made of, as a node: a band of tiles along the line. Strokes with the same tiles
 * share one grid and fill in each other's empty places; a kick runs along them and turns tiles over.
 */
final class AlcGraphTiles extends AlcGraphLife.Living {

    static final String[] NAMES = new String[AlcTessMath.COUNT];
    private static final int MOST = 4000;
    /** pixels of line to one round of the colours; how fast a kick runs along it; a tile turning over, seconds; the pace of the quiet */
    private static final float ROUND = 420, FRONT = 1800, TURN = 0.26f, QUIET = 0.06f;
    private static final int SHADES = 32, FLASHES = 4;

    static {
        for (int i = 0; i < NAMES.length; i++) {
            NAMES[i] = AlcTessMath.NAMES[i].toLowerCase(java.util.Locale.ENGLISH);
        }
    }

    private static final class Tile {

        /** its corners, from its middle */
        float[] x, y;
        float cx, cy;
        /** how far along the line, px; how far out, 0..1: by its own line, and with those of the other strokes */
        float far, own, edge;
        float chance, turns, spark;
        /** when it began to turn over (negative: it isn't turning), and which side is up */
        float turning = -1;
        boolean over, kind, hidden, passed = true;
        int ink;
        long id;
    }

    /** What the other strokes may know: which grid it lies on, and the places it takes */
    private static final class Held {

        int type;
        float size, angle, ox, oy;
        Map<Long, Tile> tiles = new HashMap<Long, Tile>();

        boolean same(Held o) {
            return type == o.type && size == o.size && angle == o.angle && ox == o.ox && oy == o.oy;
        }
    }

    private volatile Held held;
    /** its place among the strokes, counted from the first, and how often it has been planned */
    private long number, planned, known;
    private List<Tile> tiles = new ArrayList<Tile>();
    private Points middles = AlcGraphParts.NO_POINTS;
    private float sway, flowed, bassEnv, change, quiet = 1, silent, front = -1, midX = Float.NaN, midY;
    private boolean again;
    private int hatsDue;
    private long flashed;

    @Override
    void begin(AlcGraph g, AlcGraph.Node n) {
        super.begin(g, n);
        if (run.ink.ground != null) {
            number = run.ink.ground.tiled++;
            run.ink.ground.tilings.add(new WeakReference<AlcGraphTiles>(this));
        }
    }

    @Override
    boolean lives() {
        return true;
    }

    @Override
    Points pointsOn(String out) {
        return middles;
    }

    @Override
    boolean step(float dt) {
        bassEnv = Math.max(bass, bassEnv * (float) Math.exp(-dt * 5));
        change = Math.max(Math.min(1, run.music.now("Change")), change * (float) Math.exp(-dt * 4));
        silent = level >= 0.01f ? 0 : silent + dt;
        quiet += ((silent > 1 ? QUIET : 1) - quiet) * Math.min(1, dt * 2);
        sway += dt * quiet;
        flowed += dt * (share("flow") * 0.5f + 0.6f * change) * quiet;
        if (kick && now("flip") > 0) {
            front = 0;
            for (Tile t : tiles) {
                t.passed = false;
            }
        } else if (front >= 0) {
            front += dt * FRONT;
        }
        for (Tile t : tiles) {
            t.spark *= (float) Math.exp(-dt / 0.15);
            t.turning = t.turning < 0 ? -1 : t.turning + dt;
        }
        hatsDue += hat ? 1 : 0;
        long k = known(null);
        again |= k != known;
        known = k;
        return true;
    }

    /** a number that changes when the other strokes on its grid do. into: gather their places here */
    private long known(List<AlcGraphTiles> into) {
        Held h = held;
        if (h == null || run.ink.ground == null || set("grid").index(run.mid) != 0) {
            return 0;
        }
        long sum = 0;
        for (Iterator<WeakReference<AlcGraphTiles>> it = run.ink.ground.tilings.iterator(); it.hasNext();) {
            AlcGraphTiles o = it.next().get();
            if (o == null) {
                if (into == null) {   // (only between frames: strokes are made side by side)
                    it.remove();
                }
                continue;
            }
            Held t = o.held;
            if (o == this || t == null || !h.same(t) || o.run.ink.here == null || !o.run.ink.here.here()) {
                continue;
            }
            sum += AlcGraphParts.mix(o.number + 1, o.planned);
            if (into != null) {
                into.add(o);
            }
        }
        return sum;
    }

    /** a place belongs to the first stroke there; the others passing over it only make its tile bigger */
    private void share() {
        List<AlcGraphTiles> others = new ArrayList<AlcGraphTiles>();
        known(others);
        for (Map.Entry<Long, Tile> e : held.tiles.entrySet()) {
            Tile t = e.getValue();
            t.edge = t.own;
            t.hidden = false;
            for (AlcGraphTiles o : others) {
                Tile q = o.held.tiles.get(e.getKey());
                if (q != null) {
                    t.hidden |= o.number < number;
                    t.edge = Math.min(t.edge, q.own);
                }
            }
        }
    }

    private void plan(Path[] in) {
        Held was = held, h = new Held();
        h.type = set("tiles").index(run.mid);
        h.size = Math.max(4, now("size"));
        h.angle = now("angle");
        if (Float.isNaN(midX)) {
            midX = run.ink.cx;
            midY = run.ink.cy;
        }
        boolean one = set("grid").index(run.mid) == 0;
        h.ox = one || in.length == 0 || in[0].n < 1 ? midX : in[0].xs[0];
        h.oy = one || in.length == 0 || in[0].n < 1 ? midY : in[0].ys[0];
        double a = Math.toRadians(h.angle), cos = Math.cos(a), sin = Math.sin(a);
        boolean keep = was != null && h.same(was), mixed = AlcTessMath.mixed(h.type);
        int subs = AlcTessMath.subCount(h.type);
        At p = new At();
        tiles = new ArrayList<Tile>();
        for (Path l : in) {
            float[] half = new float[l.n];
            float most = 0;
            for (int i = 0; i < l.n; i++) {
                l.at(i, p);
                half[i] = set("width").at(p) / 2;
                most = Math.max(most, half[i]);
            }
            // the places the line comes near, a stretch at a time
            java.util.LinkedHashSet<Long> seen = new java.util.LinkedHashSet<Long>();
            float reach = most + h.size;
            AlcStretches line = new AlcStretches(l.xs, l.ys, l.n);
            for (int f = 0; f < l.n; f += 8) {
                double x0 = Double.MAX_VALUE, y0 = x0, x1 = -x0, y1 = -x0;
                for (int i = f; i <= Math.min(l.n - 1, f + 8); i++) {
                    double gx = cos * (l.xs[i] - h.ox) + sin * (l.ys[i] - h.oy), gy = -sin * (l.xs[i] - h.ox) + cos * (l.ys[i] - h.oy);
                    x0 = Math.min(x0, gx - reach);
                    y0 = Math.min(y0, gy - reach);
                    x1 = Math.max(x1, gx + reach);
                    y1 = Math.max(y1, gy + reach);
                }
                int[] r = AlcTessMath.cellRange(h.type, h.size, x0, y0, x1, y1);
                for (int i = r[0]; i <= r[1]; i++) {
                    for (int j = r[2]; j <= r[3]; j++) {
                        for (int k = 0; k < subs; k++) {
                            long key = AlcTessMath.key(i, j, k);
                            if (tiles.size() >= MOST || !seen.add(key)) {
                                continue;
                            }
                            double[][] poly = AlcTessMath.tile(h.type, h.size, i, j, k);
                            double[] c = AlcTessMath.centroid(poly);
                            float cx = (float) (h.ox + cos * c[0] - sin * c[1]), cy = (float) (h.oy + sin * c[0] + cos * c[1]);
                            int at = 0;
                            float d = Float.MAX_VALUE, far = 0;
                            float within = line.pieces < 1 ? 0 : line.within(cx, cy, Math.min(f, line.pieces - 1));
                            for (int q = 0; q < Math.max(1, l.n - 1); q++) {
                                if (line.pieces > 0 && q % AlcStretches.LONG == 0 && line.beyond(q / AlcStretches.LONG, cx, cy, within)) {
                                    q += AlcStretches.LONG - 1;   // (the piece it is nearest to isn't in this stretch)
                                    continue;
                                }
                                int e = Math.min(l.n - 1, q + 1);
                                float dx = l.xs[e] - l.xs[q], dy = l.ys[e] - l.ys[q], sq = dx * dx + dy * dy;
                                float t = sq < 1e-9f ? 0 : Math.max(0, Math.min(1, ((cx - l.xs[q]) * dx + (cy - l.ys[q]) * dy) / sq));
                                float ax = cx - l.xs[q] - dx * t, ay = cy - l.ys[q] - dy * t, to = ax * ax + ay * ay;
                                if (to < d) {
                                    d = to;
                                    at = t > 0.5f ? e : q;
                                    far = (l.u[q] + (l.u[e] - l.u[q]) * t) * l.len;
                                }
                            }
                            d = (float) Math.sqrt(d);
                            if (!(d <= half[at]) || h.tiles.containsKey(key)) {
                                continue;
                            }
                            Tile t = keep ? was.tiles.get(key) : null;
                            if (t == null) {
                                t = new Tile();
                                t.id = AlcGraphParts.mix(seed(l.id), key);
                                t.chance = AlcGraphParts.chance(t.id, 1);
                                t.turns = AlcGraphParts.chance(t.id, 2);
                                t.kind = AlcTessMath.kind(h.type, i, j, k) != 0;
                                t.cx = cx;
                                t.cy = cy;
                                t.x = new float[poly.length];
                                t.y = new float[poly.length];
                                for (int q = 0; q < poly.length; q++) {
                                    t.x[q] = (float) (poly[q][0] - c[0]);
                                    t.y[q] = (float) (poly[q][1] - c[1]);
                                }
                            }
                            t.far = far;
                            t.own = half[at] > 0 ? d / half[at] : 0;
                            t.ink = l.ink[at];
                            h.tiles.put(key, t);
                            tiles.add(t);
                        }
                    }
                }
            }
        }
        held = h;
        planned++;
        int n = tiles.size();
        float[] x = new float[n], y = new float[n], u = new float[n], turn = new float[n];
        int[] ink = new int[n];
        long[] id = new long[n];
        float len = 1;
        for (Path l : in) {
            len = Math.max(len, l.len);
        }
        for (int i = 0; i < n; i++) {
            Tile t = tiles.get(i);
            x[i] = t.cx;
            y[i] = t.cy;
            u[i] = Math.min(1, t.far / len);
            turn[i] = (float) a;
            ink[i] = t.ink;
            id[i] = t.id;
        }
        middles = new Points(n, x, y, turn, u, null, ink, id);
        two = mixed;
    }

    private boolean two;

    @Override
    void make() {
        boolean settled = settled(set("tiles").index(run.mid), set("grid").index(run.mid), now("size"), now("angle"), now("width"));
        if (fresh() || !settled) {
            plan(from());
            again = true;
        }
        if (again) {
            share();
            again = false;
        }
        float flip = share("flip");
        for (Tile t : tiles) {
            if (!t.passed && t.far <= front && t.turning < 0) {
                t.passed = true;
                if (t.turns < flip) {
                    t.turning = 0;
                }
            }
            if (t.turning >= TURN) {
                t.over = !t.over;
                t.turning = -1;
            }
        }
        final float sparkle = share("sparkle");
        if (hatsDue > 0 && sparkle > 0 && !tiles.isEmpty()) {
            for (int i = Math.max(1, Math.round(tiles.size() * sparkle * 0.03f)); i > 0; i--) {
                tiles.get((int) (AlcGraphParts.chance(seed(0), flashed++) * 0.9999f * tiles.size())).spark = sparkle;
            }
        }
        hatsDue = 0;
        final List<Tile> show = new ArrayList<Tile>();
        for (Tile t : tiles) {
            if (!t.hidden) {
                show.add(t);
            }
        }
        cost = show.size() / 2 + 1;
        double a = Math.toRadians(held.angle);
        final float cos = (float) Math.cos(a), sin = (float) Math.sin(a), mix = share("mix"), scale = (1 - share("gap") * 0.6f) * (1 + 0.3f * share("swell") * bassEnv);
        final float swayed = sway * 2.5f, flow = flowed, other = two ? 0.5f : 0.15f, line = Math.max(0.1f, run.ink.weight);
        final boolean outline = set("draw").index(run.mid) == 1;
        marks = new Marks() {

            @Override
            int count() {
                return show.size();
            }

            private float over(Tile t) {
                return t.turning < 0 ? 0 : Math.min(1, t.turning / TURN);
            }

            /** the colours run there and back along the band, or are dealt out; a tile's other side is half a round away */
            @Override
            void at(int i, At p) {
                Tile t = show.get(i);
                p.x = t.cx;
                p.y = t.cy;
                p.ink = t.ink;
                p.k = p.m = i;
                p.id = t.id;
                float f = (1 - mix) * t.far / ROUND + mix * t.chance + (t.over != over(t) >= 0.5f ? 0.5f : 0) - flow + (t.kind ? other : 0);
                f -= (float) Math.floor(f);
                f = 1 - Math.abs(2 * f - 1);
                f = f * f * (3 - 2 * f);
                p.slot = Math.round(f * (SHADES - 1));
                p.slots = SHADES;
                p.u = p.slot / (SHADES - 1f);
            }

            @Override
            Color tint(int i, Color c) {
                int k = Math.round(Math.min(1, show.get(i).spark) * FLASHES);
                return k < 1 || c == null ? c : AlcLab.mix(c, Color.WHITE, k / (float) FLASHES);
            }

            @Override
            float width() {
                return outline ? line : Float.NaN;
            }

            @Override
            int draw(int i, GeneralPath out) {
                Tile t = show.get(i);
                float s = scale * (1 - 0.55f * t.edge * t.edge) * (0.94f + 0.06f * (float) Math.sin(t.far * 0.03f - swayed));
                float thin = t.turning < 0 ? s : s * Math.max(0.04f, Math.abs((float) Math.cos(over(t) * Math.PI)));
                for (int q = 0; q < t.x.length; q++) {
                    float gx = t.x[q] * thin, gy = t.y[q] * s, x = t.cx + cos * gx - sin * gy, y = t.cy + sin * gx + cos * gy;
                    if (q == 0) {
                        out.moveTo(x, y);
                    } else {
                        out.lineTo(x, y);
                    }
                }
                out.closePath();
                return t.x.length;
            }
        };
    }
}
