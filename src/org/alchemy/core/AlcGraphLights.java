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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import org.alchemy.core.AlcGraphParts.At;
import org.alchemy.core.AlcGraphParts.Marks;
import org.alchemy.core.AlcGraphParts.Music;
import org.alchemy.core.AlcGraphParts.Path;

/**
 * Kinseam: what the Christmas Lights brush is made of, as a node: bulbs in sockets along a wire that blink in a pattern, so many
 * steps to the beat. The bulbs, the light round them and the sockets are outputs of their own.
 */
final class AlcGraphLights extends AlcGraphLife.Living {

    static final String[] PATTERNS = {"steady", "alternate", "chase", "sequence", "random", "strobe", "pulse"};
    private static final int STEADY = 0, ALTERNATE = 1, CHASE = 2, SEQUENCE = 3, RANDOM = 4, STROBE = 5;
    private static final int MOST = 2000, SIDES = 16;

    /** The beat, the same for every string of lights: how many there have been, and how far into this one it is. With no music, two a second */
    private static final class Clock {

        private long at = Long.MIN_VALUE, hits, begun, real;
        private double gap = 500;
        long beats;
        double into;
        float flash;

        void tick(AlcGraphRun run) {
            if (run.now == at) {
                return;
            }
            float dt = at == Long.MIN_VALUE ? 0 : Math.max(0, Math.min(100, run.now - at)) / 1000f;
            long h = run.music.hits("Beat random") + run.music.hits("Kick random");
            boolean beat = at != Long.MIN_VALUE && h != hits;
            hits = h;
            at = run.now;
            flash *= (float) Math.exp(-dt * 9);
            if (beat) {
                double since = at - real;
                gap = since > 180 && since < 1500 ? gap * 0.7 + since * 0.3 : gap;
                real = at;
            } else if (at - real > 2000 && at - begun >= 500 || at < begun) {
                beat = true;
                gap = 500;
            }
            if (beat) {
                begun = at;
                beats++;
                flash = 1;
            }
            into = Math.min(0.999, (at - begun) / Math.max(120, gap));
        }
    }

    private static final Map<Music, Clock> CLOCKS = new WeakHashMap<Music, Clock>();

    /** One bulb: where its socket is and which way it points */
    private static final class Bulb {

        final At at = new At();
        float ux, uy, size;
    }

    private List<Bulb> bulbs = new ArrayList<Bulb>();
    private Clock clock;
    private long turn = Long.MIN_VALUE;
    private float bright = 1;
    private boolean strung;
    private long hung;
    private Marks sockets, glow;

    @Override
    void begin(AlcGraph g, AlcGraph.Node n) {
        super.begin(g, n);
        clock = CLOCKS.get(run.music);
        if (clock == null) {
            CLOCKS.put(run.music, clock = new Clock());
        }
    }

    @Override
    boolean lives() {
        return true;
    }

    @Override
    Marks marks(String out) {
        return "sockets".equals(out) ? sockets : "glow".equals(out) ? glow : marks;
    }

    /** the sockets stay as they are */
    @Override
    long stamp(String out) {
        if (strung) {
            hung = stamp;
            strung = false;
        }
        return "sockets".equals(out) ? hung : stamp;
    }

    @Override
    boolean step(float dt) {
        strung |= stamp > own;
        clock.tick(run);
        long t = (long) Math.floor((clock.beats + clock.into) * Math.round(now("speed")));
        int p = set("pattern").index(run.mid);
        float b = p == STROBE ? 0.08f + 0.92f * clock.flash : p > STROBE ? 0.25f + 0.75f * Math.min(1, level * 1.4f + clock.flash * 0.5f) : 0.85f + 0.15f * Math.min(1, level * 2);
        b = Math.round(b * 25) / 25f;
        boolean moves = t != turn || b != bright;
        turn = t;
        bright = b;
        return moves;
    }

    private void hang() {
        bulbs = new ArrayList<Bulb>();
        int aim = set("aim").index(run.mid);
        float press = share("press");
        for (Path a : pathsIn()) {
            float gap = Math.max(4, now("spacing"));
            AlcGraphSmoke.Spot q = new AlcGraphSmoke.Spot();
            Path[] one = {a};
            int k = 0;
            for (float d = gap / 2; d <= a.len && bulbs.size() < MOST; d += gap, k++) {
                q.find(one, d);
                Bulb b = new Bulb();
                b.at.x = q.x;
                b.at.y = q.y;
                b.at.u = d / a.len;
                b.at.ink = a.ink[q.i];
                b.at.k = b.at.m = k;
                b.at.id = AlcGraphParts.mix(a.id, k);
                b.size = Math.max(0.5f, set("size").at(b.at) * a.thin(q.i) * (1 + (pressed(b.at.ink) - 1) * press));
                float s = q.ny < 0 ? -1 : 1, hx = q.nx * s * 0.6f, hy = q.ny * s * 0.6f + 0.4f, tilt = (k % 2 == 0 ? 1 : -1) * 0.18f;
                float x = hx * (float) Math.cos(tilt) - hy * (float) Math.sin(tilt), y = hx * (float) Math.sin(tilt) + hy * (float) Math.cos(tilt), l = (float) Math.hypot(x, y);
                b.ux = x / l;
                b.uy = y / l;
                float lean = run.ink.lean == null || b.at.ink >= run.ink.lean.length ? Float.NaN : run.ink.lean[b.at.ink];
                if (aim > 0 && !Float.isNaN(lean)) {   // the pen points where it doesn't lean
                    b.ux = (float) Math.sin(lean) * (aim == 1 ? -1 : 1);
                    b.uy = -(float) Math.cos(lean) * (aim == 1 ? -1 : 1);
                }
                b.at.angle = (float) Math.atan2(b.uy, b.ux);
                bulbs.add(b);
            }
        }
    }

    /** how much bigger a bulb is for how hard the pen pressed there. A mouse doesn't press: 1 */
    private float pressed(int i) {
        float[] raw = run.ink.raw;
        boolean pen = false;
        for (int k = 0; raw != null && k < Math.min(run.ink.n, raw.length) && !pen; k++) {
            pen = raw[k] > 0 && raw[k] < 1;
        }
        return pen && i < raw.length ? 0.35f + 1.3f * raw[i] * raw[i] : 1;
    }

    private boolean lit(int k, int pattern, int colours, long id) {
        switch (pattern) {
            case ALTERNATE:
                return (k + turn & 1) == 0;
            case CHASE:
                return Math.floorMod(k - turn, 4) < 2;   // two on, two off, marching along
            case SEQUENCE:
                return Math.floorMod(turn, colours) == k % colours;
            case RANDOM:
                return AlcGraphParts.chance(id, turn) < 0.5f;
            case STEADY:
                return AlcGraphParts.chance(id, turn) > 0.06f;   // a gentle twinkle
            default:
                return true;
        }
    }

    @Override
    void make() {
        boolean again = stamp("sockets") == stamp;
        if (again || bulbs.isEmpty()) {
            hang();
        }
        final List<Bulb> all = bulbs;
        final int n = all.size(), pattern = set("pattern").index(run.mid), colours = Math.max(2, Math.round(now("colours")));
        final boolean[] on = new boolean[n];
        final int[] lit = new int[n];
        int m = 0;
        for (int i = 0; i < n; i++) {
            on[i] = run.ink.down || lit(all.get(i).at.k, pattern, colours, all.get(i).at.id);
            if (on[i]) {
                lit[m++] = i;
            }
        }
        cost = n + 1;
        final float shine = Math.max(0.15f, bright), halo = share("glow") * bright;
        final int many = halo > 0 ? m : 0;
        marks = new Row(all) {

            @Override
            Color tint(int i, Color c) {
                return on[i] || c == null ? c : new Color(c.getRed() / 4 + 10, c.getGreen() / 4 + 10, c.getBlue() / 4 + 10);
            }

            @Override
            boolean fades() {
                return true;
            }

            @Override
            float alpha(int i) {
                return on[i] ? shine : 1;
            }

            @Override
            int draw(int i, GeneralPath out) {
                return bulb(all.get(i), out);
            }
        };
        glow = new Row(all) {

            @Override
            int count() {
                return many * 2;
            }

            @Override
            void at(int i, At p) {
                AlcGraphParts.copy(all.get(lit[i % many]).at, p);
            }

            @Override
            int row(int i) {
                return all.get(lit[i % many]).at.k;
            }

            @Override
            int sheet(int i) {
                return i / many;
            }

            @Override
            boolean fades() {
                return true;
            }

            @Override
            float alpha(int i) {
                return Math.min(1, halo * (i < many ? 0.14f : 0.3f));
            }

            @Override
            int draw(int i, GeneralPath out) {
                Bulb b = all.get(lit[i % many]);
                float r = b.size * (i < many ? 2.6f : 1.5f), x = b.at.x + b.ux * b.size * 1.3f, y = b.at.y + b.uy * b.size * 1.3f;
                for (int k = 0; k < SIDES; k++) {
                    float px = x + r * COS[k], py = y + r * SIN[k];
                    if (k == 0) {
                        out.moveTo(px, py);
                    } else {
                        out.lineTo(px, py);
                    }
                }
                out.closePath();
                return SIDES;
            }
        };
        if (again || sockets == null) {
            sockets = new Row(all) {

                @Override
                int draw(int i, GeneralPath out) {
                    Bulb b = all.get(i);
                    float px = -b.uy * b.size * 0.32f, py = b.ux * b.size * 0.32f, lx = b.ux * b.size * 0.55f, ly = b.uy * b.size * 0.55f;
                    out.moveTo(b.at.x + px, b.at.y + py);
                    out.lineTo(b.at.x + px + lx, b.at.y + py + ly);
                    out.lineTo(b.at.x - px + lx, b.at.y - py + ly);
                    out.lineTo(b.at.x - px, b.at.y - py);
                    out.closePath();
                    return 4;
                }
            };
        }
    }

    private static final float[] COS = new float[SIDES], SIN = new float[SIDES];
    /** a bulb's half width at each of so many places from its neck to its tip */
    private static final float[] ROUND = new float[13];

    static {
        for (int k = 0; k < SIDES; k++) {
            COS[k] = (float) Math.cos(k * Math.PI * 2 / SIDES);
            SIN[k] = (float) Math.sin(k * Math.PI * 2 / SIDES);
        }
        for (int k = 0; k < ROUND.length; k++) {
            float u = k / (ROUND.length - 1f);
            ROUND[k] = 0.5f * (float) Math.pow(Math.max(0, Math.sin(Math.PI * (0.12 + 0.88 * u))), 0.8) * (1.1f - 0.5f * u);
        }
    }

    /** a narrow neck at the socket, a round body, a soft point at the tip */
    private static int bulb(Bulb b, GeneralPath out) {
        int n = ROUND.length - 1;
        float s = b.size, x = b.at.x + b.ux * s * 0.5f, y = b.at.y + b.uy * s * 0.5f;
        for (int k = 0; k <= 2 * n + 1; k++) {
            int i = k <= n ? k : 2 * n + 1 - k;
            float a = i / (float) n * s * 1.6f, w = ROUND[i] * s * (k <= n ? 1 : -1), px = x + b.ux * a - b.uy * w, py = y + b.uy * a + b.ux * w;
            if (k == 0) {
                out.moveTo(px, py);
            } else {
                out.lineTo(px, py);
            }
        }
        out.closePath();
        return 2 * n + 2;
    }

    private abstract static class Row extends Marks {

        private final List<Bulb> all;

        Row(List<Bulb> all) {
            this.all = all;
        }

        @Override
        int count() {
            return all.size();
        }

        @Override
        void at(int i, At p) {
            AlcGraphParts.copy(all.get(i).at, p);
        }

        @Override
        int row(int i) {
            return all.get(i).at.k;
        }
    }
}
