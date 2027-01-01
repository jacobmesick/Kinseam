/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.geom.Area;
import java.awt.geom.GeneralPath;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.alchemy.core.AlcGraphParts.At;
import org.alchemy.core.AlcGraphParts.Extra;
import org.alchemy.core.AlcGraphParts.Marks;
import org.alchemy.core.AlcGraphParts.Path;

/**
 * Kinseam: the nodes with a life of their own: cells that burst and flip, contour lines that roll,
 * particles that fly, branches that grow. The slider brushes' own engines (AlcCells, AlcContours,
 * AlcEmit, AlcGrow) make the shapes; here is what each stroke keeps between frames.
 */
final class AlcGraphLife {

    private AlcGraphLife() {
    }

    /** how long a cell and a particle stay lit after a hi-hat, ms */
    private static final long SPARKLE_MS = 300, TWINKLE_MS = 150;
    /** a flip wave's speed along the stroke (its lengths a second) */
    private static final float FLIP_SPEED = 1.4f;
    /** the glow's band, px of the growth clock, and how fast its head runs out (at least, px a second) */
    private static final float GLOW_BAND = 40, GLOW_SPEED = 600;
    /** the longest frame it moves on by, seconds: after a hold it goes on from where it was */
    private static final float LONGEST = 0.1f;

    /** Moves on by itself with the music */
    abstract static class Living extends AlcGraphNodes.Op {

        /** new since the last frame */
        boolean kick, snare, hat;
        /** the music now, 0..1 */
        float level, bass;
        /** is there any? */
        boolean playing;
        private long kicks = Long.MIN_VALUE, snares = Long.MIN_VALUE;
        long hats = Long.MIN_VALUE;
        private boolean down;

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            live = lives();
        }

        /** can it move by itself, as it is set? */
        abstract boolean lives();

        /** is any of these settings on, or wired? */
        final boolean on(String... keys) {
            for (String k : keys) {
                AlcGraphNodes.Val v = set(k);
                if (v.op != null || v.base > 0) {
                    return true;
                }
            }
            return false;
        }

        /** a Flow's walls don't know how wide it is */
        @Override
        float half() {
            return 0;
        }

        @Override
        final void advance() {
            super.advance();
            long k = run.music.hits("Kick random"), s = run.music.hits("Snare random"), h = run.music.hits("Hat random");
            kick = kicks != Long.MIN_VALUE && k != kicks;
            snare = snares != Long.MIN_VALUE && s != snares;
            hat = hats != Long.MIN_VALUE && h != hats;
            kicks = k;
            snares = s;
            hats = h;
            level = run.music.level();
            bass = Math.min(1, run.music.bass());
            playing = level > 0.02f;
            boolean lifted = down && !run.ink.down;   // it was planned every few points: now for good
            down = run.ink.down;
            if (step(Math.min(LONGEST, (float) run.dt / 1000)) | lifted) {
                own = stamp = run.change();
                run.grew = true;
            }
        }

        /** a slider brush scales some of its lengths by Size twice */
        final float twice() {
            return like ? run.ink.scale : 1;
        }

        /** a frame, so many seconds: does it look different now? */
        abstract boolean step(float dt);

        /** a setting now, the stroke's middle's */
        final float now(String key) {
            return set(key).at(run.mid);
        }

        final float share(String key) {
            return now(key) / 100;
        }

        /** how many colours its marks come in, as a slider brush's */
        final int shades() {
            int s = run.ink.steps;
            return Math.max(1, Math.min(s, Math.max(8, s) - 1));
        }

        /** the line to work from: while it is drawn, made again every few points, not every one */
        private Path[] from = AlcGraphParts.NO_PATHS;
        private int fromN = -1;
        private Area region;

        /** has the line changed enough to plan it again? */
        final boolean fresh() {
            Path[] now = pathsIn();
            boolean same = now.length == from.length && run.ink.region == region;
            region = run.ink.region;
            for (int i = 0; same && i < now.length; i++) {
                same = now[i] == from[i];
            }
            if (same || run.ink.down && now.length == from.length && fromN / 4 == run.ink.n / 4) {
                return false;
            }
            from = now;
            fromN = run.ink.n;
            return true;
        }

        final Path[] from() {
            return from;
        }

        /** its settings as they were when it was last planned */
        private float[] planned = new float[0];

        final boolean settled(float... now) {
            if (Arrays.equals(now, planned)) {
                return true;
            }
            planned = now;
            return false;
        }

        /** the band along a line, or what the line goes round (null: nothing) */
        final Area region(Path a, float band) {
            return !inside() ? AlcCells.band(a.xs, a.ys, a.n, band) : like ? run.ink.region : AlcGraphNodes.area(a);
        }

        final boolean inside() {
            // (a slider brush runs along its line until the pen lifts, and stays there if it closed nothing)
            return "inside".equals(set("fills").choice(run.mid)) && !(like && run.ink.region == null);
        }
    }

    /** One of so many colours, evenly spread: which */
    static int slot(float f, int of) {
        return Math.max(0, Math.min(of - 1, (int) (f * of)));
    }

    /** A place 0..1, as the middle of its colour's share: so many colours, the first at 0 and the last at 1 */
    static float place(float f, int of) {
        return of < 2 ? 0 : slot(f, of) / (of - 1f);
    }

    // ---------------------------------------------------------------- cells

    /** most cells one Cells node keeps from earlier cuts, all together */
    private static final int MOST_KEPT = 20000;
    /** keep earlier cuts? (off: for the tests) */
    static boolean remember = true;
    /** cut behind the scenes when only a setting moved? (off: for the tests) */
    static volatile boolean background = true;

    /** a line being drawn is cut at once while that takes no longer than this, ns */
    private static final long QUICK = 3000000;

    /** the threads that cut behind the scenes (named as the drawing threads, so that AlcParallel doesn't share their work out) */
    private static final class Cutters {

        static final java.util.concurrent.ExecutorService POOL = java.util.concurrent.Executors.newFixedThreadPool(
                Math.max(1, Math.min(6, Runtime.getRuntime().availableProcessors() / 4)), new java.util.concurrent.ThreadFactory() {

            @Override
            public Thread newThread(Runnable r) {
                Thread t = new Thread(r, "Alchemy render cells");
                t.setDaemon(true);
                t.setPriority(Thread.NORM_PRIORITY - 1);
                return t;
            }
        });
    }
    /** times a line was cut into cells (for the tests) */
    static final java.util.concurrent.atomic.AtomicLong CUTS = new java.util.concurrent.atomic.AtomicLong();

    static final class Cells extends Living {

        private List<AlcCells.Cell> plan = new ArrayList<AlcCells.Cell>();
        /**
         * The line as it was cut before, by size, seam, angle, focus and band: music on one of them (a pin the bass
         * moves) comes by the same few values again and again, and cutting takes milliseconds. Let go when memory is short
         */
        private java.lang.ref.SoftReference<Map<List<Float>, List<AlcCells.Cell>>> cuts;
        private int cutCells;
        /** the settings the glass there now was cut with; a cut on its way, and its settings */
        private List<Float> shown, comingHow;
        private java.util.concurrent.Future<List<AlcCells.Cell>> coming;
        /** which line (it counts up as the line is drawn) the glass there now was cut from, and the cut on its way */
        private int line, shownLine = -1, comingLine;
        /** how long the last cut took, ns */
        private volatile long took;
        private float burst, flip = Float.NaN;
        private long lit = Long.MIN_VALUE / 2;
        private boolean was;

        @Override
        boolean lives() {
            return on("burst", "flip", "swell", "sparkle", "wobble");
        }

        @Override
        boolean step(float dt) {
            boolean moved = false;
            if (now("burst") > 0) {
                if (kick) {
                    burst = 1;
                } else if (burst > 0) {
                    burst *= (float) Math.exp(-dt * (1 + share("back") * 6));
                    burst = burst < 0.002f ? 0 : burst;
                    moved = true;
                }
                moved |= kick;
            }
            if (now("flip") > 0) {
                boolean on = !Float.isNaN(flip);
                if (kick && !on) {
                    flip = 0;
                } else if (on) {
                    flip += dt * FLIP_SPEED;
                    if (flip > 1 + AlcCells.FLIP_SPAN) {
                        flip = Float.NaN;
                    }
                }
                moved |= on || kick;
            }
            if (hat && now("sparkle") > 0) {
                lit = run.now;
            }
            boolean light = run.now - lit < SPARKLE_MS;
            moved |= light || was;
            was = light;
            return moved || coming != null && coming.isDone() || playing && (now("swell") > 0 || now("wobble") > 0);
        }

        /** the glass cut so: as it was before, or afresh. later: behind the scenes, if it takes a while, and what is there stays until then */
        private void cut(List<Float> how, final AlcCells.Params q, final float band, boolean later) {
            Map<List<Float>, List<AlcCells.Cell>> had = cuts == null || !remember ? null : cuts.get();
            List<AlcCells.Cell> l = had == null ? null : had.get(how);
            if (l == null && coming != null && coming.isDone()) {
                try {
                    List<AlcCells.Cell> done = coming.get();
                    if (comingLine == line) {
                        l = done;
                        how = comingHow;   // (the music may have moved on: then it is the newest there is)
                        keep(how, l);
                    } else if (later) {
                        plan = done;   // the line has grown since: shown until the next is ready, which is begun below
                        shown = comingHow;
                        shownLine = comingLine;
                    }
                } catch (Exception ex) {
                    later = false;
                }
                coming = null;
            }
            if (l == null) {
                if (later && coming != null) {
                    return;
                }
                final Path[] lines = from();
                final Area[] in = new Area[lines.length];
                final long[] seeds = new long[lines.length];
                boolean bands = !inside();
                for (int i = 0; i < lines.length; i++) {
                    in[i] = bands || lines[i].n < 1 ? null : region(lines[i], band);
                    seeds[i] = like ? run.ink.seed * 37 + layer : seed(lines[i].id);
                }
                final boolean along = bands;
                later &= bands;   // (the inside of a closed line is an Area others use too: not for another thread)
                java.util.concurrent.Callable<List<AlcCells.Cell>> job = new java.util.concurrent.Callable<List<AlcCells.Cell>>() {

                    @Override
                    public List<AlcCells.Cell> call() {
                        CUTS.incrementAndGet();
                        long began = System.nanoTime();
                        List<AlcCells.Cell> all = new ArrayList<AlcCells.Cell>();
                        for (int i = 0; i < lines.length; i++) {
                            Path a = lines[i];
                            Area r = a.n < 1 ? null : along ? AlcCells.band(a.xs, a.ys, a.n, band) : in[i];
                            if (r == null) {
                                continue;
                            }
                            q.seed = seeds[i];
                            List<AlcCells.Cell> l = AlcCells.plan(r, a.xs, a.ys, a.n, q);
                            int room = AlcCells.CAP - all.size();
                            all.addAll(l.size() > room ? l.subList(0, room) : l);
                        }
                        took = System.nanoTime() - began;
                        return all;
                    }
                };
                if (later) {
                    comingHow = how;
                    comingLine = line;
                    coming = Cutters.POOL.submit(job);
                    return;
                }
                coming = null;
                try {
                    l = job.call();
                } catch (RuntimeException ex) {
                    throw ex;
                } catch (Exception ex) {
                    throw new IllegalStateException(ex);
                }
                keep(how, l);
            }
            plan = l;
            shown = how;
            shownLine = line;
        }

        private void keep(List<Float> how, List<AlcCells.Cell> l) {
            Map<List<Float>, List<AlcCells.Cell>> had = cuts == null ? null : cuts.get();
            if (had == null || cutCells + l.size() > MOST_KEPT) {
                had = new LinkedHashMap<List<Float>, List<AlcCells.Cell>>();
                cuts = new java.lang.ref.SoftReference<Map<List<Float>, List<AlcCells.Cell>>>(had);
                cutCells = 0;
            }
            had.put(how, l);
            cutCells += l.size() + 1;
        }

        @Override
        void make() {
            final AlcCells.Params q = new AlcCells.Params();
            q.pattern = set("pattern").choice(run.mid);
            q.size = Math.max(2, now("size"));
            q.gap = now("seam");
            q.angle = now("angle");
            q.focus = now("focus");
            float band = now("band");
            boolean fresh = fresh();
            List<Float> how = Arrays.asList(q.size, q.gap, q.angle, q.focus, band);
            if (fresh) {
                cuts = null;
                line++;   // (a cut of the line as it was goes on: on a long line the glass would never catch up with the pen otherwise)
            }
            if (shownLine != line || !how.equals(shown)) {
                // while it is drawn, and as the pen lifts: at once if that is quick, so that the glass is under the pen
                boolean growing = fresh || run.ink.down || shownLine != line;
                cut(how, q, band, shown != null && background && remember && !AlcTime.isVirtual() && lives() && (!growing || coming != null || took > QUICK));
            }
            if (plan.size() >= AlcCells.CAP) {
                trimmed = AlcCells.CAP;
            }
            cost = plan.size() / 8;
            final AlcCells.Motion m = new AlcCells.Motion();
            m.burst = burst * share("burst");
            m.flipHead = flip;
            m.swell = playing ? bass * share("swell") : 0;
            m.gap = q.gap;
            m.time = (run.now - run.ink.born) / 1000f;
            float wobble = playing ? share("wobble") * Math.min(1, level * 2.5f) : 0;
            String style = set("style").choice(run.mid);
            final boolean strings = "strings".equals(style), mesh = "mesh".equals(style);
            m.wobble = strings ? 0 : wobble;
            final float width = Math.max(0.25f, now("width")), flips = share("flip"), vary = share("vary"), sparkle = share("sparkle");
            final int hum = strings ? 1 + Math.round(run.music.note() * 2) : 1;   // a low note bows each string once, a high one makes three humps
            final float amp = wobble * 8 * run.ink.scale / hum;
            final long since = run.now - lit;
            final List<AlcCells.Cell> cells = plan;
            final long seed = like ? run.ink.seed : salt;
            marks = new Marks() {

                private Set<Long> seen;

                @Override
                int count() {
                    return cells.size();
                }

                @Override
                void at(int i, At p) {
                    AlcCells.Cell c = cells.get(i);
                    p.x = c.cx;
                    p.y = c.cy;
                    p.angle = 0;
                    p.u = like ? c.along : place(c.along, shades());
                    p.ink = like ? run.mid.ink : Math.round(c.along * (run.ink.n - 1));
                    p.id = AlcGraphParts.mix(seed, i);
                    p.shade = c.shade;
                }

                @Override
                int draw(int i, GeneralPath out) {
                    AlcCells.Cell c = cells.get(i);
                    if (strings) {
                        if (i == 0 || seen == null) {
                            seen = new HashSet<Long>();   // two cells share a string: it is drawn once
                        }
                        AlcCells.strings(c, width / 2, amp, hum, m.time, seen, out);
                        AlcCells.points(c, width * 1.2f, out);
                    } else {
                        AlcCells.add(c, m, flips > 0 && AlcCells.flips(c, seed, flips), out);
                    }
                    return c.poly.length;
                }

                @Override
                float width() {
                    return mesh ? width : Float.NaN;
                }

                @Override
                float vary() {
                    return vary;
                }

                @Override
                int shades() {
                    return Cells.this.shades();
                }

                @Override
                Extra extra() {
                    if (!(sparkle > 0) || since >= SPARKLE_MS || since < 0) {
                        return null;
                    }
                    Extra x = new Extra();
                    x.white = 0.75f;
                    x.alpha = 1 - since / (float) SPARKLE_MS;
                    for (AlcCells.Cell c : cells) {
                        if (AlcCells.sparkles(c, lit + seed, sparkle)) {
                            AlcCells.add(c, m, flips > 0 && AlcCells.flips(c, seed, flips), x.path);
                        }
                    }
                    return x;
                }
            };
        }
    }

    // ---------------------------------------------------------------- contours

    static final class Contours extends Living {

        private List<AlcContours.Grid> grids = new ArrayList<AlcContours.Grid>();
        private float target, phase, turned, snap;

        @Override
        boolean lives() {
            return on("push", "roll", "swell") || on("moire") && on("sway", "snap", "drift");
        }

        @Override
        boolean step(float dt) {
            float push = share("push"), roll = share("roll"), moire = now("moire"), drift = share("drift"), kicked = now("snap");
            boolean moved = false;
            if (kick) {
                target += push;
            }
            if (playing) {
                target += dt * roll * 1.5f * (0.3f + 0.7f * Math.min(1, level * 2.5f));
            }
            float gap = target - phase;
            if (Math.abs(gap) > 1e-4f) {
                phase += gap * Math.min(1, dt * 10);
                moved = true;
            }
            if (moire > 0) {
                if (drift > 0) {
                    turned += dt * drift * 0.12f;
                    moved = true;
                }
                if (kick && kicked > 0) {
                    snap = 1;
                    moved = true;
                } else if (snap > 0) {
                    snap *= (float) Math.exp(-dt * 6);
                    snap = snap < 0.002f ? 0 : snap;
                    moved = true;
                }
            }
            return moved || playing && (now("swell") > 0 || moire > 0 && now("sway") > 0);
        }

        @Override
        void make() {
            AlcContours.Params q = new AlcContours.Params();
            q.field = set("field").choice(run.mid);
            q.spacing = Math.max(1, now("spacing")) * twice();
            q.angle = now("angle");
            q.rough = now("rough");
            float band = now("band");
            boolean settled = settled(q.spacing, q.angle, q.rough, band);
            if (fresh() || !settled) {
                grids = new ArrayList<AlcContours.Grid>();
                for (Path a : from()) {
                    if (a.n < 1 || grids.size() > 40) {
                        continue;
                    }
                    Area r = inside() ? region(a, band) : null;
                    if (r == null && inside()) {
                        continue;
                    }
                    q.seed = like ? run.ink.seed * 41 + layer : seed(a.id);
                    AlcContours.Grid g = AlcContours.plan(r, a.xs, a.ys, a.n, band, q);
                    if (g != null) {
                        grids.add(g);
                    }
                }
            }
            final AlcContours.Motion m = new AlcContours.Motion();
            m.phase = phase;
            float low = playing ? bass : 0;
            m.swell = low * share("swell");
            float moire = share("moire");
            if (moire > 0) {
                m.top = true;
                m.turn = (float) Math.toRadians(moire * 6 + share("sway") * low * 4) + turned;
                m.scale = 1 + moire * 0.04f + share("snap") * snap * 0.06f;
            }
            marks = new Lines(grids, m, 1);
        }

        /** The lines, in so many colours: a mark is all the lines of one colour */
        private final class Lines extends Marks {

            private final List<AlcContours.Grid> grids;
            private final AlcContours.Motion m;
            private final GeneralPath[] paths;
            private final Extra heavy = new Extra();
            private final float width = Math.max(0.25f, now("width"));

            Lines(List<AlcContours.Grid> grids, AlcContours.Motion m, int colours) {
                this.grids = grids;
                this.m = m;
                paths = new GeneralPath[colours];
                for (int i = 0; i < colours; i++) {
                    paths[i] = new GeneralPath(GeneralPath.WIND_NON_ZERO);
                }
                int by = AlcRecipe.indexOf(AlcNodes.LINES_BY, Contours.this.set("by").choice(run.mid)), index = Math.round(now("index")), pieces = 0;
                heavy.width = width * 2.2f;
                for (AlcContours.Grid g : grids) {
                    pieces += AlcContours.trace(g, m, colours, BY[Math.max(0, by)], index, like ? run.ink.seed : salt, paths, index > 0 ? heavy.path : null);
                }
                cost = pieces / 60;
                if (pieces >= AlcContours.MAX_PIECES) {
                    trimmed = AlcContours.MAX_PIECES;
                }
            }

            @Override
            int count() {
                return paths.length;
            }

            @Override
            void at(int i, At p) {
                AlcGraphParts.copy(run.mid, p);
                p.u = paths.length < 2 ? 0 : i / (paths.length - 1f);
                p.shade = (i + 0.5f) / paths.length;
                p.id = AlcGraphParts.mix(salt, i);
                p.m = p.slot = i;
                p.slots = paths.length;
            }

            @Override
            int draw(int i, GeneralPath out) {
                out.append(paths[i], false);
                return 1;
            }

            @Override
            Marks cut(int steps) {
                return paths.length > 1 ? this : new Lines(grids, m, Contours.this.shades());
            }

            @Override
            float width() {
                return width;
            }

            @Override
            Extra extra() {
                return heavy.path.getCurrentPoint() == null ? null : heavy;
            }
        }

        private static final int[] BY = {AlcContours.BY_ALONG, AlcContours.BY_DEPTH, AlcContours.BY_LEVEL, AlcContours.BY_RANDOM};
    }

    // ---------------------------------------------------------------- particles

    static final class Particles extends Living {

        private AlcEmit.Swarm swarm;
        private long lit = Long.MIN_VALUE / 2;
        private boolean was;

        private AlcEmit.Params params() {
            AlcEmit.Params p = new AlcEmit.Params();
            p.aim = set("aim").choice(run.mid);
            p.speed = now("speed") * run.ink.scale;
            p.fan = now("fan");
            p.gravity = now("gravity");
            p.drag = now("drag");
            p.life = now("lifetime");
            p.size = now("size") * twice();
            p.sizeVary = now("sizevar");
            p.spin = now("spin");
            p.growth = now("growth");
            p.swirl = now("swirl");
            p.settle = now("settle");
            return p;
        }

        @Override
        boolean lives() {
            return true;
        }

        @Override
        boolean step(float dt) {
            if (swarm == null) {
                swarm = new AlcEmit.Swarm(like ? run.ink.seed * 31 + layer : seed(0));
            }
            String on = set("on").choice(run.mid);
            int count = 0;
            boolean pen = "drawing".equals(on);
            if (pen) {
                count = run.ink.down ? AlcEmit.owed(swarm, now("rate"), dt) : 0;
            } else if ("steady".equals(on)) {
                count = AlcEmit.owed(swarm, now("rate") * (0.2f + 0.8f * Math.min(1, level * 2.5f)), dt);
            } else if ("kick".equals(on) && kick || "snare".equals(on) && snare || "hats".equals(on) && hat || "beat".equals(on) && (kick || snare || hat)) {
                count = Math.round(now("amount"));
            }
            AlcEmit.Params p = params();
            Path[] from = in.get("a") == null ? AlcGraphParts.NO_PATHS : in.get("a").op.paths;
            for (int i = 0; i < from.length && count > 0; i++) {
                if (from[i].n > 0) {
                    AlcEmit.emit(swarm, from[i].xs, from[i].ys, from[i].n, count, pen, p);
                }
            }
            boolean flying = !swarm.live.isEmpty();
            if (flying) {
                AlcEmit.step(swarm, dt, p);
            }
            if (hat) {
                lit = run.now;
            }
            boolean light = now("twinkle") > 0 && run.now - lit < TWINKLE_MS, moved = flying || count > 0 || light || was;
            was = light;
            return moved;
        }

        @Override
        void make() {
            final AlcEmit.Params p = params();
            final String kind = set("particle").choice(run.mid);
            final GeneralPath unit = "stamps".equals(kind) ? AlcStamps.labShapes().get(set("shape").index(run.mid)) : null;
            final float fade = share("fade"), stretch = now("stretch"), twinkle = share("twinkle");
            final boolean fades = fade > 0, puffs = "puffs".equals(kind), byAge = "age".equals(set("by").choice(run.mid));
            final int kept = swarm == null ? 0 : swarm.keptN, n = kept + (swarm == null ? 0 : swarm.live.size()), used = shades();
            // what they are now: they fly on before it is drawn again
            final AlcEmit.P[] all = new AlcEmit.P[n];
            for (int i = 0; i < n; i++) {
                AlcEmit.P q = new AlcEmit.P();
                if (i < kept) {
                    int o = i * 6;
                    q.x = swarm.kept[o];
                    q.y = swarm.kept[o + 1];
                    q.size = swarm.kept[o + 2];
                    q.angle = swarm.kept[o + 3];
                    q.along = swarm.kept[o + 4];
                    q.hash = swarm.kept[o + 5];
                    q.age = 1;
                } else {
                    AlcEmit.P a = swarm.live.get(i - kept);
                    q.x = a.x;
                    q.y = a.y;
                    q.vx = a.vx;
                    q.vy = a.vy;
                    q.angle = a.angle;
                    q.along = a.along;
                    q.hash = a.hash;
                    q.age = Math.min(1, a.age / a.life);
                    q.size = AlcEmit.size(a, p, q.age) * (fades ? 1 : Math.min(1, (1 - q.age) * 4));
                }
                all[i] = q;
            }
            if (kept >= AlcEmit.KEPT_CAP || n - kept >= AlcEmit.LIVE_CAP) {
                trimmed = n;
            }
            cost = n / 40;
            final float light = twinkle > 0 ? 1 - (run.now - lit) / (float) TWINKLE_MS : 0;
            final long hat = hats;
            marks = new Marks() {

                /** its age, as one of the colours (a settled one that fades is at full strength) */
                private int band(int i) {
                    return i < kept && fades ? 0 : slot(all[i].age, used);
                }

                @Override
                int count() {
                    return n;
                }

                @Override
                void at(int i, At to) {
                    AlcEmit.P q = all[i];
                    to.x = q.x;
                    to.y = q.y;
                    to.angle = q.angle;
                    to.u = byAge ? band(i) / Math.max(1f, used - 1) : place(q.along, used);
                    to.ink = Math.round(q.along * (run.ink.n - 1));
                    to.id = Float.floatToIntBits(q.hash);
                    to.shade = q.hash;
                    to.m = i < kept ? i : i - kept;
                    to.slot = byAge ? band(i) : slot(q.along, used);
                    to.slots = used;
                }

                @Override
                int draw(int i, GeneralPath out) {
                    AlcEmit.P q = all[i];
                    AlcEmit.mark(out, kind, unit, q.x, q.y, q.size, q.angle, q.vx, q.vy, stretch);
                    return 6;
                }

                @Override
                boolean fades() {
                    return fades || puffs;
                }

                @Override
                float alpha(int i) {
                    return Math.max(0, fades ? 1 - fade * (band(i) + 0.5f) / used : 1) * (puffs ? 0.3f : 1);   // puffs: faint, so they build up where they overlap
                }

                @Override
                Extra extra() {
                    if (!(light > 0) || light > 1) {
                        return null;
                    }
                    Extra x = new Extra();
                    x.white = 0.75f;
                    x.alpha = light;
                    for (int i = 0; i < n; i++) {
                        AlcEmit.P q = all[i];
                        if ((q.hash * 7.13f + hat * 0.618f) % 1f < twinkle * 0.4f) {
                            AlcEmit.mark(x.path, kind, unit, q.x, q.y, q.size * (i < kept ? 1 : 1.3f), q.angle, q.vx, q.vy, stretch);
                        }
                    }
                    return x;
                }
            };
        }
    }

    // ---------------------------------------------------------------- crawl

    /** Only a part of a line shows, and travels along it once the pen is up */
    static final class Crawl extends AlcGraphNodes.Bend {

        private AlcCopies.Worm worm;

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            live = music = true;
        }

        @Override
        void advance() {
            super.advance();
            float crawl = set("crawl").at(run.mid);
            if (!(crawl > 0) || run.ink.down) {
                return;
            }
            float len = Math.min(1, crawl / 100), inch = set("inch").at(run.mid), dt = Math.min(LONGEST, (float) run.dt / 1000);
            if (worm == null) {
                worm = new AlcCopies.Worm();
                worm.reset(len);
                if (!like) {   // (a slider brush waits for its first step)
                    own = stamp = run.change();
                }
            }
            float h = worm.head, t = worm.tail;
            String mode = set("mode").choice(run.mid);
            if ("inch".equals(mode)) {
                worm.step(dt, run.kicked, len, inch / 100);
            } else if ("bounce".equals(mode)) {
                worm.bounce(dt, len, AlcCopies.travel(inch, run.music.tempo()));
            } else {
                worm.glide(dt, len, AlcCopies.travel(inch, run.music.tempo()));
            }
            if (Math.abs(worm.head - h) > 1e-4f || Math.abs(worm.tail - t) > 1e-4f) {
                own = stamp = run.change();
                run.grew = true;
            }
        }

        @Override
        Path bend(Path a) {
            if (worm == null || run.ink.down || !(set("crawl").at(mid) > 0) || a.n < 2) {
                return a;
            }
            float[][] q = AlcCopies.window(a.xs, a.ys, a.n, worm.tail, worm.head);
            float from = Math.max(0, Math.min(1, worm.tail)), to = Math.max(0, Math.min(1, worm.head));
            float[] thin = a.thin == null ? null : new float[a.n];
            int[] ink = like ? a.ink : new int[a.n];
            for (int i = 0, k = 0; i < a.n && !like; i++) {   // what was drawn there comes along
                float u = from + (to - from) * i / (a.n - 1);
                while (k < a.n - 1 && a.u[k] < u) {
                    k++;
                }
                ink[i] = a.ink[k];
                if (thin != null) {
                    thin[i] = a.thin[k];
                }
            }
            Path p = new Path(a.n, q[0], q[1], thin, ink, a.id).as(a);
            p.comet = "comet".equals(set("mode").choice(mid));
            return p;
        }
    }

    // ---------------------------------------------------------------- repeat

    /** Finished marks, drawn again somewhere else: a Layer does it, when its shapes are made */
    static final class Repeat extends AlcGraphNodes.Op {

        /** how far it has turned, and where a kick turns it to, degrees */
        private float spin, to;

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            live = "spin".equals(g.choice(n, "kind")) || set("kind").op != null;
        }

        @Override
        void advance() {
            super.advance();
            if (!"spin".equals(set("kind").choice(run.mid)) || set("copies").at(run.mid) < 0.5f) {
                return;
            }
            float speed = set("speed").at(run.mid), kick = set("kickturn").at(run.mid), dt = Math.min(LONGEST, (float) run.dt / 1000);
            if (run.kicked && kick > 0) {
                to += kick;
            }
            spin += speed * dt;
            to += speed * dt;
            float was = spin;
            spin += (to - spin) * (1 - (float) Math.exp(-dt * 8));
            if (speed != 0 || Math.abs(spin - was) > 0.01f) {
                own = stamp = run.change();
                run.grew = true;
            }
        }

        @Override
        void make() {
            marks = in.get("a") == null ? null : in.get("a").op.marks(in.get("a").out);
        }

        /** where they go now (null: nowhere) */
        AlcCopies.Set copies() {
            At p = run.mid;
            int c = Math.round(set("copies").at(p));
            if (c < 1) {
                return null;
            }
            float x0 = Float.MAX_VALUE, y0 = x0, x1 = -x0, y1 = -x0;
            for (int i = 0; i < run.ink.n; i++) {
                x0 = Math.min(x0, run.ink.xs[i]);
                x1 = Math.max(x1, run.ink.xs[i]);
                y0 = Math.min(y0, run.ink.ys[i]);
                y1 = Math.max(y1, run.ink.ys[i]);
            }
            return new AlcCopies.Set(set("kind").choice(p), c, run.ink.cx, run.ink.cy, (x0 + x1) / 2.0, (y0 + y1) / 2.0, spin, set("rowstep").at(p), set("rowangle").at(p), set("rowscale").at(p));
        }
    }

    // ---------------------------------------------------------------- grow

    /** Branches out of a path, all at once or growing with the music: paths, tips and finished marks */
    static final class Grow extends Living {

        /** the branches of one of the lines coming in */
        private static final class Plan {

            Path a;
            List<AlcGrow.Branch> branches;
            /** the point of the line each grows from: its root's */
            int[] from;
            float width;
        }

        private final At mid = new At();
        private List<Plan> plans = new ArrayList<Plan>();
        private final AlcGrow.Params q = new AlcGrow.Params();
        private float clock, total, fine, head = Float.NaN;

        @Override
        boolean lives() {
            return on("speed", "glow");
        }

        @Override
        boolean step(float dt) {
            float speed = now("speed");
            boolean moved = false;
            if (speed > 0 && clock < total) {
                float still = share("still"), rate = speed * (still + (1 - still) * Math.min(1, level * 2.5f)) + speed * share("spurts") * 3 * bass;
                if (rate > 0) {
                    clock = Math.min(total, clock + rate * dt);
                    moved = true;
                }
            }
            if (kick && now("glow") > 0 && !plans.isEmpty()) {
                head = 0;
                moved = true;
            } else if (!Float.isNaN(head)) {
                head += dt * Math.max(GLOW_SPEED, speed * 2);
                head = head > total + GLOW_BAND ? Float.NaN : head;
                moved = true;
            }
            return moved;
        }

        /** read the settings at a line: each line can have its own, when a wire makes them differ */
        private void read(Path a) {
            a.middle(mid);
            q.form = set("form").choice(mid);
            q.toward = set("toward").choice(mid);
            q.seeds = set("seeds").at(mid);
            q.length = set("length").at(mid);
            q.branches = Math.round(set("branches").at(mid));
            q.spread = set("spread").at(mid);
            q.wander = set("wander").at(mid);
            q.width = Math.max(0.5f, set("width").at(mid));
            q.seek = "threads".equals(q.form) ? set("seek").at(mid) : 0;
            q.seed = like ? run.ink.seed * 31 + layer : seed(a.id);
        }

        private Path[] last;
        private int cut;

        /** Plan the branches again, if the lines they grow from or how they grow has changed */
        private void plan() {
            Path[] in = pathsIn();
            float[] how = new float[in.length * 9];
            for (int i = 0; i < in.length; i++) {
                read(in[i]);
                System.arraycopy(new float[]{AlcRecipe.indexOf(AlcGrow.FORMS, q.form), AlcRecipe.indexOf(AlcGrow.TOWARDS, q.toward), q.seeds, q.length, q.branches, q.spread, q.wander, q.width, q.seek},
                        0, how, i * 9, 9);
            }
            if (settled(how) && in == last) {
                return;
            }
            last = in;
            plans = new ArrayList<Plan>();
            total = 0;
            cut = 0;
            int points = 0, count = 0;
            float[][] others = null;
            for (Path a : in) {
                read(a);
                if (q.seek > 0 && others == null && run.ink.others != null) {
                    others = run.ink.others.points();
                }
                q.targetX = others == null ? null : others[0];
                q.targetY = others == null ? null : others[1];
                q.targets = others == null ? 0 : others[0].length;
                Plan p = new Plan();
                p.a = a;
                p.width = q.width;
                p.branches = AlcGrow.plan(a.xs, a.ys, a.n, q);
                p.from = new int[p.branches.size()];
                for (int k = 0; k < p.from.length && cut == 0; k++) {
                    AlcGrow.Branch b = p.branches.get(k);
                    p.from[k] = b.parent >= 0 && !"cracks".equals(q.form) ? p.from[b.parent] : nearest(a, b.xs[0], b.ys[0]);
                    points += b.n;
                    if (++count > AlcGraphRun.MAX_PATHS || points > AlcGraphRun.MAX_POINTS * run.longest) {
                        cut = Math.max(1, count - 1);
                        p.branches = p.branches.subList(0, k);
                        break;
                    }
                }
                plans.add(p);
                total = Math.max(total, AlcGrow.total(p.branches));
                if (cut > 0) {
                    break;
                }
            }
        }

        @Override
        void make() {
            plan();
            trimmed = cut;
            fine = now("fine");
            float grown = now("speed") > 0 ? clock : Float.MAX_VALUE;
            List<Path> out = new ArrayList<Path>();
            for (Plan p : plans) {
                for (int k = 0; k < p.branches.size(); k++) {
                    Path b = path(p, k, grown);
                    if (b != null) {
                        out.add(b);
                    }
                }
            }
            paths = out.toArray(new Path[0]);
            tips();
            marks = marks(grown);
        }

        /** a branch as far as it has grown, as a line (null: not yet) */
        private Path path(Plan p, int k, float clock) {
            AlcGrow.Branch b = p.branches.get(k);
            float grown = AlcGrow.grown(b, clock);
            if (b.n < 2 || grown <= 0 && b.len > 0) {
                return null;
            }
            int from = p.from[k];
            float thick = (p.a.thin == null ? 1 : p.a.thin[from]) * 2 / p.width, gone = 0;
            float[] x = b.xs, y = b.ys, thin = new float[b.n];
            int[] ink = new int[b.n];
            int n = b.n;
            for (int j = 0; j < n; j++) {
                float d = j == 0 ? 0 : (float) Math.hypot(b.xs[j] - b.xs[j - 1], b.ys[j] - b.ys[j - 1]);
                if (gone + d > grown && grown < b.len) {
                    float t = d > 0 ? (grown - gone) / d : 0;   // it ends in the middle of this stretch
                    x = Arrays.copyOf(b.xs, j + 1);
                    y = Arrays.copyOf(b.ys, j + 1);
                    x[j] = b.xs[j - 1] + (b.xs[j] - b.xs[j - 1]) * t;
                    y[j] = b.ys[j - 1] + (b.ys[j] - b.ys[j - 1]) * t;
                    d = grown - gone;
                    n = j + 1;
                }
                gone += d;
                thin[j] = AlcGrow.half(b, gone, fine) * thick;
                ink[j] = p.a.ink[from];
            }
            return new Path(n, x, y, thin, ink, AlcGraphParts.mix(p.a.id + salt, k));
        }

        /** every branch ends in a tip */
        private void tips() {
            int n = paths.length;
            float[] x = new float[n], y = new float[n], ang = new float[n], u = new float[n];
            int[] ink = new int[n];
            long[] ids = new long[n];
            for (int k = 0; k < n; k++) {
                Path b = paths[k];
                int e = b.n - 1;
                x[k] = b.xs[e];
                y[k] = b.ys[e];
                ang[k] = (float) Math.atan2(b.ys[e] - b.ys[e - 1], b.xs[e] - b.xs[e - 1]);
                ink[k] = b.ink[e];
                u[k] = run.ink.n < 2 ? 0.5f : ink[k] / (run.ink.n - 1f);
                ids[k] = AlcGraphParts.mix(b.id, -1);
            }
            points = new AlcGraphParts.Points(n, x, y, ang, u, null, ink, ids);
        }

        private static int nearest(Path a, float x, float y) {
            int best = 0;
            float d = Float.MAX_VALUE;
            for (int i = 0; i < a.n && d > 0; i++) {
                float dx = a.xs[i] - x, dy = a.ys[i] - y, e = dx * dx + dy * dy;
                if (e < d) {
                    d = e;
                    best = i;
                }
            }
            return best;
        }

        /** the branches as finished marks: tapered, with a node where a thread joins, and the glow */
        private Marks marks(float clock) {
            final List<AlcGrow.Branch> all = new ArrayList<AlcGrow.Branch>();
            final List<Float> scale = new ArrayList<Float>();
            for (Plan p : plans) {
                for (int k = 0; k < p.branches.size(); k++) {
                    all.add(p.branches.get(k));
                    scale.add(p.a.thin == null || like ? 1f : p.a.thin[p.from[k]]);
                }
            }
            return new Branches(all, scale, clock, 0);
        }

        private final class Branches extends Marks {

            private final List<AlcGrow.Branch> all;
            private final List<Float> scale;
            private final float clock, fine = Grow.this.fine, whole = total, head = Grow.this.head, glow = share("glow");
            /** cut across the clock into so many bands (0: branch by branch) */
            private final int bands;

            Branches(List<AlcGrow.Branch> all, List<Float> scale, float clock, int bands) {
                this.all = all;
                this.scale = scale;
                this.clock = clock;
                this.bands = bands;
            }

            @Override
            int count() {
                return bands > 0 ? bands : all.size();
            }

            @Override
            void at(int i, At p) {
                AlcGraphParts.copy(run.mid, p);
                if (bands > 0) {
                    p.u = i / Math.max(1f, bands - 1);
                    p.id = AlcGraphParts.mix(salt, i);
                    p.shade = Float.NaN;
                    p.m = p.slot = i;
                    p.slots = bands;
                    return;
                }
                AlcGrow.Branch b = all.get(i);
                p.x = b.xs[0];
                p.y = b.ys[0];
                p.u = like ? 0.5f : whole > 0 ? b.start / whole : 0;
                p.m = i;
                p.id = AlcGraphParts.mix(salt, i);
                p.shade = b.shade;
            }

            @Override
            int draw(int i, GeneralPath out) {
                if (bands == 0) {
                    AlcGrow.Branch b = all.get(i);
                    whole(b, scale.get(i), out);
                    return (int) (AlcGrow.grown(b, clock) / AlcGrow.STEP) * 2;
                }
                for (int j = 0; j < all.size(); j++) {   // from the stroke out: each stretch the colour of where it is on the clock
                    AlcGrow.Branch b = all.get(j);
                    float grown = AlcGrow.grown(b, clock), a = whole * i / bands - b.start, z = whole * (i + 1) / bands - b.start + (i < bands - 1 ? 1 : 0);
                    if (grown > 0 && z > 0 && a < grown) {
                        AlcGrow.band(b, Math.max(0, a), Math.min(grown, z), fine, scale.get(j), out);
                    }
                    if (b.node && grown > 0 && grown >= b.len - 0.01f && slot((b.start + b.len) / whole, bands) == i) {
                        AlcGrow.outline(b, Float.MAX_VALUE, fine, out);
                    }
                }
                return all.size() * 4;
            }

            private void whole(AlcGrow.Branch b, float s, GeneralPath out) {
                if (s == 1) {
                    AlcGrow.outline(b, clock, fine, out);
                } else {
                    AlcGrow.band(b, 0, AlcGrow.grown(b, clock), fine, s, out);
                }
            }

            @Override
            Marks cut(int steps) {
                return bands > 0 || !(whole > 0) || !"along".equals(Grow.this.set("by").choice(run.mid)) ? this : new Branches(all, scale, clock, Grow.this.shades());
            }

            @Override
            Extra extra() {
                if (Float.isNaN(head) || !(glow > 0)) {
                    return null;
                }
                Extra x = new Extra();
                x.white = 2 / 3f;
                x.alpha = Math.min(1, glow);
                boolean any = false;
                for (AlcGrow.Branch b : all) {
                    float grown = AlcGrow.grown(b, clock);
                    any |= grown > 0 && AlcGrow.band(b, head - GLOW_BAND - b.start, Math.min(grown, head - b.start), fine, 1.6f, x.path);
                }
                return any ? x : null;
            }
        }
    }
}
