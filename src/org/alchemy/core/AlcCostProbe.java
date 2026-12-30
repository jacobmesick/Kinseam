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
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.PathIterator;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Kinseam brush cost: draws a standard stroke of a brush in a private copy (the sandbox the
 * previews use, never the real canvas), then watches it on the real frame clock to see
 * whether, and when, it stops changing. A stroke that has stopped is cached by the canvas and
 * costs almost nothing; one that keeps moving is drawn every frame.
 */
final class AlcCostProbe {

    /** the test canvas: a show-sized frame */
    static final int W = 1280, H = 720;
    /** quiet this long and the stroke has settled */
    static final long QUIET_MS = 1500;
    /** watch at most this long; still moving then counts as never settling */
    static final long WATCH_MS = 8000;
    static final long SAMPLE_MS = 100;

    private AlcCostProbe() {
    }

    /** One cause of the cost, with the cheapest fix */
    static final class Part {

        final String what, fix;
        /** share of the cost, 0..1 (moving: keeps the stroke moving, share not counted) */
        final float share;
        final boolean moving;

        /** Flow: processor time a frame, ms (0 for the others); flow: one of Flow's causes, timed not shared */
        final float ms;
        final boolean flow;

        Part(String what, String fix, float share, boolean moving) {
            this.what = what;
            this.fix = fix;
            this.share = share;
            this.moving = moving;
            this.ms = 0;
            this.flow = false;
        }

        /** one of Flow's causes: ms a frame on this computer (0: not every frame) */
        Part(String what, String fix, float ms) {
            this.what = what;
            this.fix = fix;
            this.share = 0;
            this.moving = false;
            this.ms = ms;
            this.flow = true;
        }
    }

    static final class Result {

        boolean measured;
        String why = "";
        int shapes;
        /** work units per frame while the stroke moves (the dearest frame seen) */
        float units;
        /** the most units in one frame of shapes the new engine gets as outlines, not as the pen's points */
        float outlined;
        /** units by AlcCost.PARTS */
        float[] parts = new float[AlcCost.PARTS.length];
        /** seconds after letting go until it stops changing; infinite: it never does */
        float settle;
        boolean leavesCard;
        /** a music brush measured while nothing played: on stage it may keep moving */
        boolean silentMusic;
        String blendName = "";
        final List<Part> causes = new ArrayList<Part>();

        /** Flow: the stroke's own flow work a frame while it flows, ms (on top of drawing it); a node brush: working its nodes out */
        float flowMs;
        /** a node brush: each node's share of the cost, 0..1 */
        final Map<String, Float> nodes = new java.util.LinkedHashMap<String, Float>();

        /** the new engine: the brush's own work for one stroke, ms a frame, timed with several (below 0: not on the new engine) */
        float work = -1;

        /** drawing one stroke, ms a frame */
        float drawMs() {
            return work >= 0 ? AlcCost.inkMs(outlined, shapes) : units * AlcCost.msPerUnit();
        }

        float msPerStroke() {
            return drawMs() + (work >= 0 ? work : flowMs);   // (Flow and nodes are part of the brush's own work)
        }

        int strokes() {
            return AlcCost.strokesPerFrame(work >= 0 ? msPerStroke() / AlcStrokeRoom.FULL : msPerStroke());
        }

        boolean never() {
            return Float.isInfinite(settle);
        }

        String level() {
            return measured ? AlcCost.level(strokes(), settle, leavesCard) : "Not measured";
        }

        /** one line for people */
        String summary() {
            if (!measured) {
                return "Can't measure: " + why;
            }
            int n = strokes();
            String moving = never() ? "keeps moving" : settle < 0.15f ? "still once drawn, costs only while drawn" : String.format("settles after %.1f s", settle);
            String count = n >= 1000 ? "1000+" : String.valueOf(n);
            return level() + ": about " + count + " moving strokes fill a 60 FPS frame on this computer (" + moving + ")";
        }
    }

    interface Done {

        void done(Result r);
    }

    // ------------------------------------------------------------ watching

    /** A fingerprint of how a shape looks now */
    static long print(AlcShape s) {
        long h = 17;
        if (s.getPath() != null) {
            Rectangle2D b = s.getPath().getBounds2D();
            h = h * 31 + Math.round(b.getX() * 2);
            h = h * 31 + Math.round(b.getY() * 2);
            h = h * 31 + Math.round(b.getWidth() * 2);
            h = h * 31 + Math.round(b.getHeight() * 2);
            float[] c = new float[6];
            int n = 0;
            for (PathIterator it = s.getPath().getPathIterator(null); !it.isDone() && n < 4000; it.next(), n++) {
                int t = it.currentSegment(c);
                h = h * 31 + t;
                h = h * 31 + Math.round(c[0] * 4);
                h = h * 31 + Math.round(c[1] * 4);
            }
            h = h * 31 + n;
        }
        Color col = s.getColor();
        h = h * 31 + (col == null ? 0 : col.getRGB());
        h = h * 31 + s.getAlpha();
        return h;
    }

    /** Notes when the shapes last changed */
    static final class Watch {

        final long released;
        long lastChange;
        private final IdentityHashMap<AlcShape, Long> prints = new IdentityHashMap<AlcShape, Long>();
        private int count = -1;

        Watch(long released) {
            this.released = released;
            this.lastChange = released;
        }

        void sample(long now, List<AlcShape> shapes) {
            boolean changed = shapes.size() != count;
            IdentityHashMap<AlcShape, Long> next = new IdentityHashMap<AlcShape, Long>();
            for (AlcShape s : shapes) {
                long p = print(s);
                Long before = prints.get(s);
                if (before == null || before.longValue() != p) {
                    changed = true;
                }
                next.put(s, p);
            }
            if (changed && count >= 0) {
                lastChange = now;
            }
            count = shapes.size();
            prints.clear();
            prints.putAll(next);
        }

        float settleSeconds() {
            return (lastChange - released) / 1000f;
        }

        boolean settled(long now) {
            return now - lastChange >= QUIET_MS;
        }
    }

    // ------------------------------------------------------------ probing

    private static List<AlcShape> shapesOf(AlcCanvas c) {
        List<AlcShape> all = new ArrayList<AlcShape>(c.shapes.size() + c.createShapes.size() + c.affectShapes.size());
        all.addAll(c.shapes);
        all.addAll(c.createShapes);
        all.addAll(c.affectShapes);
        return all;
    }

    /** Probe a brush (r: a Brush Lab recipe to draw, or null for the brush as set); done on the Swing thread */
    static void probe(AlcModule m, final AlcRecipe r, final Done done) {
        probe(m, r, r == null ? WATCH_MS : RECIPE_WATCH_MS, true, done);
    }

    /** Brush Lab strokes stop at once unless a Live wire moves them: watch them less long */
    static final long RECIPE_WATCH_MS = 3000;

    /** the new engine: so many strokes are timed together (they share the cores, as on the canvas) */
    static final int TOGETHER = 8;
    /** they get so long to start moving, then so long is timed */
    static final long WARM_MS = 500, TIME_MS = 1000;

    /** the test stroke, dy lower */
    private static void stroke(AlcPreviewSandbox box, AlcRecipe r, float dy) {
        AlcRecipe before = AlcRecipes.sandboxRecipe;
        AlcRecipes.sandboxRecipe = r;
        try {
            int steps = 90;
            for (int k = 0; k <= steps; k++) {
                float t = k / (float) steps;
                float x = W * (0.2f + 0.6f * t), y = H * (0.5f - 0.2f * (float) Math.sin(t * Math.PI * 2)) + dy;
                box.pen(k == 0 ? MouseEvent.MOUSE_PRESSED : MouseEvent.MOUSE_DRAGGED, x, y, 0.8f);
            }
            box.pen(MouseEvent.MOUSE_RELEASED, W * 0.8f, H * 0.5f + dy, 0.8f);
        } finally {
            AlcRecipes.sandboxRecipe = before;
        }
    }

    /** time the brush's own work with one stroke on its canvas and with several: what each more adds */
    private static void timeWork(final AlcPreviewSandbox box, final AlcRecipe r, final Result res, final Runnable then) {
        final int[] drawn = {1};
        final long[] from = {System.currentTimeMillis(), box.workNanos};   // when timing began, and the work done until then
        final float[] one = {-1};   // a frame's work with the one stroke, ms
        final javax.swing.Timer t = new javax.swing.Timer((int) SAMPLE_MS, null);
        t.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                long now = System.currentTimeMillis();
                boolean over = box.isDisposed();
                try {
                    if (over) {
                        res.work = 0;
                    } else if (one[0] < 0) {
                        if (now - from[0] >= TIME_MS / 2) {
                            one[0] = (box.workNanos - from[1]) / 1e6f / ((now - from[0]) * 60 / 1000f);
                        }
                    } else if (drawn[0] < TOGETHER) {
                        stroke(box, r, (drawn[0] - TOGETHER / 2) * 25);
                        drawn[0]++;
                        from[0] = now + WARM_MS;
                        from[1] = -1;
                    } else if (now >= from[0] && from[1] < 0) {
                        from[0] = now;
                        from[1] = box.workNanos;
                    } else if (from[1] >= 0 && now - from[0] >= TIME_MS) {
                        float frames = (now - from[0]) * 60 / 1000f;
                        res.work = Math.max(0, (box.workNanos - from[1]) / 1e6f / frames - one[0]) / (TOGETHER - 1);
                        over = true;
                    }
                } catch (Throwable ex) {
                    over = true;   // it couldn't take more strokes: the old way of reckoning stays
                }
                if (over) {
                    t.stop();
                    then.run();
                }
            }
        });
        t.start();
    }

    /** whole: the brush as it is drawn (not one layer of it, for the causes) */
    static void probe(AlcModule m, final AlcRecipe r, final long watchMs, final boolean whole, final Done done) {
        final Result res = new Result();
        if (m == null) {
            res.why = "no brush";
            done.done(res);
            return;
        }
        if (AlcTime.isVirtual()) {
            res.why = "a video is being rendered";
            done.done(res);
            return;
        }
        if (!AlcPreviewSandbox.canPreview(m)) {
            res.why = "this brush can't be drawn in a private copy (it owns hardware or the whole app)";
            done.done(res);
            return;
        }
        final AlcPreviewSandbox box;
        try {
            box = AlcPreviewSandbox.create(m, W, H);
            if (r != null) {
                AlcBrushPictures.plain(box.module);
            }
            box.canvas.setColor(AlcBrushPictures.INK);
            box.canvas.setSecondColor(AlcBrushPictures.INK2);
            box.canvas.setAlpha(255);
            if (Alchemy.canvas != null) {
                box.canvas.setBlend(Alchemy.canvas.getBlend());   // the blend you draw with now
            }
            stroke(box, r, 0);
        } catch (Throwable t) {
            res.why = "the brush failed in its private copy (" + t + ")";
            done.done(res);
            return;
        }
        final long start = System.currentTimeMillis();
        final Watch w = new Watch(start);
        final boolean fxOrClear = AlcCost.effectsOrSeeThrough();
        final boolean music = "Music".equals(AlcBrushList.kindOf(m.getName())) || AlcAudioMap.of(m) != null;
        final float[] loudest = {0};
        w.sample(start, shapesOf(box.canvas));
        measure(res, shapesOf(box.canvas), fxOrClear);
        final javax.swing.Timer timer = new javax.swing.Timer((int) SAMPLE_MS, null);
        timer.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                long now = System.currentTimeMillis();
                loudest[0] = Math.max(loudest[0], AlcAudio.get().getLevel());
                List<AlcShape> shapes = shapesOf(box.canvas);
                w.sample(now, shapes);
                measure(res, shapes, fxOrClear);
                boolean timeUp = now - start >= watchMs;
                if (w.settled(now) || timeUp || box.isDisposed()) {
                    timer.stop();
                    res.settle = w.settled(now) ? Math.max(0, w.settleSeconds()) : Float.POSITIVE_INFINITY;
                    if (res.shapes == 0) {
                        res.measured = false;
                        res.why = "it drew nothing in a test stroke (it may need music, MIDI or a click)";
                    } else {
                        res.measured = true;
                        res.silentMusic = music && r == null && loudest[0] < 0.02f && !res.never();
                        explain(res);
                    }
                    if (whole && res.measured && AlcInk.wanted() && !box.isDisposed()) {
                        timeWork(box, r, res, new Runnable() {

                            public void run() {
                                box.dispose();
                                done.done(res);
                            }
                        });
                        return;
                    }
                    box.dispose();
                    done.done(res);
                }
            }
        });
        timer.start();
    }

    /** keep the dearest frame seen */
    private static void measure(Result res, List<AlcShape> shapes, boolean fxOrClear) {
        float u = 0, lined = 0;
        float[] parts = new float[AlcCost.PARTS.length];
        for (AlcShape s : shapes) {
            float[] b = AlcCost.breakdown(s);
            float was = u;
            for (int i = 0; i < b.length; i++) {
                parts[i] += b[i];
                u += b[i];
            }
            lined += s.getInk() == null ? u - was : 0;
            if (AlcCost.leavesCard(s.blend, fxOrClear)) {
                res.leavesCard = true;
                res.blendName = blendName(s.blend);
            }
        }
        if (u >= res.units) {
            res.units = u;
            res.parts = parts;
            res.outlined = lined;
            res.shapes = shapes.size();
        }
    }

    static String blendName(int b) {
        String[] names = {"Normal", "Add", "Screen", "Multiply", "Lighten", "Darken", "Difference"};
        return b >= 0 && b < names.length ? names[b] : "this blend mode";
    }

    /** Breathe: the strokes swell and turn with the music, so they are drawn again every frame it plays */
    static Part breatheCause(AlcRecipe r) {
        if (!AlcRecipe.breathes(r)) {
            return null;
        }
        return new Part("Breathe: the strokes swell, jump or turn with the music, moved every frame it plays "
                + "(their shapes aren't worked out again, so it costs less than a Live wire)",
                "Swell, Kick, Wobble and Flicker 0 on a brush that needn't breathe", 0, true);
    }

    /** Ghosts: two more copies of every shape, moved every frame */
    static Part ghostCause(AlcRecipe r) {
        if (!AlcRecipe.ghosts(r)) {
            return null;
        }
        return new Part("Ghosts: two more copies of every shape are drawn, moved every frame the music plays "
                + "(and while Ghost turn turns them)", "Ghost split 0 on a brush that needn't ghost", 0, true);
    }

    /** Wear: each stroke is cut again, bites and all, 16 times on its way out */
    static Part wearCause(AlcRecipe r) {
        if (!AlcRecipe.wears(r)) {
            return null;
        }
        return new Part("Wear: each stroke is cut again 16 times on its way out (its bites worked out with Areas, "
                + "the costliest shapes), and fades every frame", "Wear life 0 on a brush that needn't wear, "
                + "or Wear crumble lower (fewer, smaller bites)", 0, true);
    }

    /** Grow: each grow layer is laid out again every frame while it grows, and on every kick with Glow (empty: none) */
    static List<Part> growCauses(AlcRecipe r) {
        List<Part> out = new ArrayList<Part>();
        for (int i = 0; i < r.layers.length; i++) {
            AlcRecipe.Layer l = r.layers[i];
            if (!l.on || !"grow".equals(l.type)) {
                continue;
            }
            String pre = "L" + (i + 1) + ".";
            float speed = r.get(pre + "speed"), glow = r.get(pre + "glow");
            float reach = r.get(pre + "length") * (1 + 0.5f * Math.round(r.get(pre + "branches")));
            String grows = speed <= 0 ? "it appears at once" : "it grows for about " + Math.max(1, Math.round(reach / speed)) + " s at Speed";
            boolean heavy = r.get(pre + "seeds") * Math.pow(2.5, Math.round(r.get(pre + "branches"))) > 200;
            out.add(new Part("Grow (Layer " + (i + 1) + ", " + l.form + "): " + grows + ", laid out again every frame while it grows"
                    + (glow > 0 ? "; Glow runs out along it on every kick, so it never settles" : "")
                    + (heavy ? "; many Seeds with deep Branches make thousands of branches (at most " + AlcGrow.CAP + " a stroke)" : ""),
                    heavy ? "fewer Seeds or Branches" : glow > 0 ? "Glow 0 on a brush that needn't flash" : "Speed 0 if it needn't grow",
                    0, glow > 0 || speed > 0));
        }
        return out;
    }

    /** Cells: each cells layer that moves with the music is laid out again every frame it moves (empty: none) */
    static List<Part> cellsCauses(AlcRecipe r) {
        List<Part> out = new ArrayList<Part>();
        for (int i = 0; i < r.layers.length; i++) {
            AlcRecipe.Layer l = r.layers[i];
            if (!l.on || !"cells".equals(l.type)) {
                continue;
            }
            String pre = "L" + (i + 1) + ".";
            List<String> moves = new ArrayList<String>();
            for (String k : new String[]{"burst", "flip", "swell", "sparkle", "wobble"}) {
                if (r.get(pre + k) > 0) {
                    moves.add(AlcRecipe.range(pre + k).label);
                }
            }
            float size = Math.max(3, r.get(pre + "size"));
            boolean fine = r.get(pre + "band") * 400 / (size * size) > AlcCells.CAP / 2;
            if (moves.isEmpty() && !fine) {
                continue;
            }
            String what = "Cells (Layer " + (i + 1) + ", " + l.pattern + ")"
                    + (moves.isEmpty() ? "" : ": " + String.join(", ", moves) + " move every cell, laid out again each frame the music moves it")
                    + (fine ? (moves.isEmpty() ? ": " : "; ") + "small cells in a wide band make thousands (at most " + AlcCells.CAP + " a stroke)" : "");
            out.add(new Part(what, fine ? "a bigger Size or a narrower Band" : "set the motions it needn't have to 0", 0, !moves.isEmpty()));
        }
        return out;
    }

    /** Contours: each contours layer that moves with the music is traced again every frame it moves; fine lines in a wide band */
    static List<Part> contoursCauses(AlcRecipe r) {
        List<Part> out = new ArrayList<Part>();
        for (int i = 0; i < r.layers.length; i++) {
            AlcRecipe.Layer l = r.layers[i];
            if (!l.on || !"contours".equals(l.type)) {
                continue;
            }
            String pre = "L" + (i + 1) + ".";
            List<String> moves = new ArrayList<String>();
            boolean moire = r.get(pre + "moire") > 0;
            for (String k : new String[]{"push", "roll", "swell", "sway", "snap", "drift"}) {
                boolean top = "sway".equals(k) || "snap".equals(k) || "drift".equals(k);
                if (r.get(pre + k) > 0 && (moire || !top)) {
                    moves.add(AlcRecipe.range(pre + k).label);
                }
            }
            float spacing = Math.max(1.5f, r.get(pre + "spacing"));
            boolean fine = r.get(pre + "band") / spacing * (moire ? 2 : 1) > 60;
            if (moves.isEmpty() && !fine) {
                continue;
            }
            String what = "Contours (Layer " + (i + 1) + ", " + l.field + (moire ? " with Moire" : "") + ")"
                    + (moves.isEmpty() ? "" : ": " + String.join(", ", moves) + " move the lines, traced again each frame the music moves them")
                    + (fine ? (moves.isEmpty() ? ": " : "; ") + "lines this close in a band this wide are many (at most "
                    + AlcContours.MAX_PIECES + " pieces a stroke)" : "");
            out.add(new Part(what, fine ? "a bigger Spacing or a narrower Band" : "set the motions it needn't have to 0", 0, !moves.isEmpty()));
        }
        return out;
    }

    /** Emit: each emit layer moves its particles every frame they fly; settled marks pile up */
    static List<Part> emitCauses(AlcRecipe r) {
        List<Part> out = new ArrayList<Part>();
        for (int i = 0; i < r.layers.length; i++) {
            AlcRecipe.Layer l = r.layers[i];
            if (!l.on || !"emit".equals(l.type)) {
                continue;
            }
            String pre = "L" + (i + 1) + ".";
            boolean flow = "drawing".equals(l.emitOn) || "steady".equals(l.emitOn);
            float life = r.get(pre + "lifetime") / 1000f;
            // about how many fly at once: a flow's rate times their life, or a hit's amount times the hits in a life (2 a second)
            float flying = flow ? r.get(pre + "rate") * life : r.get(pre + "amount") * Math.max(1, 2 * life);
            boolean settles = r.get(pre + "settle") > 0;
            String what = "Emit (Layer " + (i + 1) + ", " + l.particle + " on " + l.emitOn + "): about " + Math.round(Math.min(AlcEmit.LIVE_CAP, flying))
                    + " particles flying, moved and drawn every frame while they fly"
                    + (settles ? "; settled ones stay and are drawn with the stroke (at most " + AlcEmit.KEPT_CAP + ")" : "");
            out.add(new Part(what, flying > 300 ? "a lower " + (flow ? "Rate" : "Amount") + " or a shorter Life" : "fine as it is", 0,
                    !"drawing".equals(l.emitOn)));
        }
        return out;
    }

    /** Copies draw everything again; spinning copies, a crawl and fray strands are laid out again every frame they move */
    static List<Part> copiesCauses(AlcRecipe r) {
        List<Part> out = new ArrayList<Part>();
        int c = AlcRecipe.copies(r);
        if (c > 0) {
            boolean spins = "spin".equals(r.copyKind) && (r.get("path.turn") != 0 || r.get("path.kickturn") > 0);
            out.add(new Part("Copies " + c + " (" + r.copyKind + "): the whole stroke is drawn " + (c + 1) + " times"
                    + (spins ? ", turning every frame" : ""), "fewer copies", 0, spins));
        }
        if (r.get("path.crawl") > 0) {
            out.add(new Part("Crawl: the inchworm is laid out again while it inches", "Crawl 0 on strokes that needn't move", 0, true));
        }
        for (int li = 0; li < r.layers.length; li++) {
            if (r.layers[li].on && "lines".equals(r.layers[li].type) && r.get("L" + (li + 1) + ".fray") > 0) {
                out.add(new Part("Layer " + (li + 1) + " Fray: the strands sway with the music, laid out again every frame it plays",
                        "Fray 0 on strokes that needn't move", 0, true));
            }
        }
        return out;
    }

    /** Path shapers: Scope, Comb and Glitch move the whole stroke with the music, laid out again every frame it plays */
    static List<Part> pathCauses(AlcRecipe r) {
        List<Part> out = new ArrayList<Part>();
        if (!AlcRecipe.livePath(r)) {
            return out;
        }
        List<String> on = new ArrayList<String>();
        for (String k : new String[]{"scope", "comb", "glitch"}) {
            if (r.get("path." + k) > 0 || !r.wiresFor("path." + k).isEmpty()) {
                on.add(AlcRecipe.range("path." + k).label);
            }
        }
        out.add(new Part("Path " + String.join(", ", on) + ": the whole stroke moves with the music, laid out again every frame it plays",
                "set them to 0 on strokes that needn't move", 0, true));
        return out;
    }

    /** Keep past KEEP_HEAVY: more of this brush's strokes stay on the canvas at once (null: not worth a line) */
    static Part keepCause(AlcRecipe r, boolean moving) {
        int k = AlcRecipe.keepCount(r.get("life.keep"));
        if (k <= AlcRecipe.KEEP_HEAVY) {
            return null;
        }
        return new Part("Keep " + k + ": up to " + k + " strokes of this brush stay at once, each drawn every frame"
                + (moving ? " and worked out every frame" : ""),
                "Keep " + AlcRecipe.KEEP_HEAVY + " or fewer, unless this is the only brush on the canvas", 0, true);
    }

    /** the causes any brush shows: what its shapes are made of, and whether it keeps moving */
    static void explain(Result res) {
        if (res.leavesCard) {
            res.causes.add(new Part("Blend mode " + res.blendName + " sends the whole frame to the processor",
                    "use Normal, Add or Screen (Multiply only over a solid background with effects off)", 1, false));
        }
        if (res.never()) {
            res.causes.add(new Part("It keeps moving: every stroke is redrawn every frame, forever",
                    "freeze strokes (Enter) once they look right, or use fewer of them", 0, true));
        } else if (res.settle > AlcCost.QUICK_SETTLE) {
            res.causes.add(new Part(String.format("It moves for %.1f s after you let go, drawn every frame until then", res.settle),
                    "only a few strokes at once while they move", 0, true));
        }
        if (res.silentMusic) {
            res.causes.add(new Part("Measured without music: this brush reacts to the music, so on stage it may keep moving",
                    "measure again with music playing for the stage number", 0, true));
        }
        String[] fixes = {"fewer points: smoother or shorter strokes, or fewer pieces",
            "a smaller size", "fewer see-through layers on top of each other, or more opacity",
            "drop the texture or gradient, or keep it on one layer", "fill or outline alone, or a thinner line"};
        float total = res.units <= 0 ? 1 : res.units;
        List<Part> parts = new ArrayList<Part>();
        for (int i = 0; i < res.parts.length; i++) {
            float share = res.parts[i] / total;
            if (share >= 0.05f) {
                String what = i == AlcCost.EDGES ? res.shapes + (res.shapes == 1 ? " piece" : " pieces") + " with their edges"
                        : i == AlcCost.AREA ? "Filled area" : "The " + AlcCost.PARTS[i];
                parts.add(new Part(what, fixes[i], share, false));
            }
        }
        sort(parts);
        res.causes.addAll(parts);
    }

    static void sort(List<Part> parts) {
        java.util.Collections.sort(parts, new java.util.Comparator<Part>() {

            public int compare(Part a, Part b) {
                return Float.compare(b.share, a.share);
            }
        });
    }

    /** Score a brush from the brush list: a Brush Lab brush layer by layer, any other as it is set */
    static void score(AlcBrushEntries.Entry e, Done done) {
        if (e != null && e.isRecipe()) {
            AlcRecipe r = AlcRecipes.get(e.recipe);
            if (r != null) {
                probeRecipe(e.module, r, done);
                return;
            }
        }
        probe(e == null ? null : e.module, null, done);
    }

    /** a result as plain values (MCP, export) */
    static java.util.Map<String, Object> json(String name, Result r) {
        java.util.Map<String, Object> o = new java.util.LinkedHashMap<String, Object>();
        o.put("brush", name);
        o.put("level", r.level());
        o.put("summary", r.summary());
        if (r.measured) {
            o.put("strokes_per_frame", r.strokes() >= 1000 ? 1000 : r.strokes());
            o.put("ms_per_moving_stroke", Math.round(r.msPerStroke() * 1000) / 1000.0);
            o.put("settles_after_s", r.never() ? "never" : (Object) (Math.round(r.settle * 10) / 10.0));
            o.put("pieces", r.shapes);
            o.put("units", Math.round(r.units));
            o.put("leaves_graphics_card", r.leavesCard);
            List<Object> causes = new ArrayList<Object>();
            for (Part p : r.causes) {
                java.util.Map<String, Object> c = new java.util.LinkedHashMap<String, Object>();
                c.put("what", p.what);
                c.put("fix", p.fix);
                if (p.moving) {
                    c.put("keeps_it_moving", true);
                } else if (p.flow) {
                    if (p.ms > 0) {
                        c.put("ms_per_frame", Math.round(p.ms * 1000) / 1000.0);
                    }
                } else {
                    c.put("share_pct", Math.round(p.share * 100));
                }
                causes.add(c);
            }
            o.put("causes", causes);
        }
        return o;
    }

    // ------------------------------------------------------------ Brush Lab: per layer

    /** a copy of the recipe with only layer i on (texture dropped if noTexture) */
    static AlcRecipe only(AlcRecipe r, int i, boolean noTexture) {
        AlcRecipe c = r.copy();
        for (int k = 0; k < c.layers.length; k++) {
            c.layers[k].on = k == i && r.layers[k].on;
        }
        if (noTexture) {
            c.layers[i].texture = "";
        }
        return c;
    }

    /** Probe a Brush Lab recipe as a whole and layer by layer; the causes name the layers */
    static void probeRecipe(final AlcModule lab, final AlcRecipe r, final Done done) {
        final List<Integer> layers = new ArrayList<Integer>();
        for (int i = 0; i < r.layers.length; i++) {
            if (r.layers[i].on) {
                layers.add(i);
            }
        }
        final Map<String, Result> got = new java.util.HashMap<String, Result>();
        final List<String> wanted = new ArrayList<String>();
        wanted.add("all");
        for (int i : layers) {
            wanted.add("L" + i);
            if (r.layers[i].texture.length() > 0) {
                wanted.add("T" + i);
            }
        }
        for (final String key : wanted) {
            AlcRecipe what = key.equals("all") ? r : only(r, key.charAt(1) - '0', key.charAt(0) == 'T');
            probe(lab, what, RECIPE_WATCH_MS, key.equals("all"), new Done() {

                public void done(Result res) {
                    got.put(key, res);
                    if (got.size() == wanted.size() && r.graph != null && got.get("all").measured) {
                        final Result all = got.get("all");
                        AlcGraphCost.weigh(r.graph, r.pinsNow(), all.drawMs(), 4, new AlcGraphCost.Weighed() {

                            public void done(AlcGraphCost.Cost c) {
                                done.done(combineNodes(r, all, c));
                            }
                        });
                    } else if (got.size() == wanted.size()) {
                        done.done(combine(r, got, layers));
                    }
                }
            });
        }
    }

    /** A brush made of nodes: the dearest nodes, and what keeps it moving */
    private static Result combineNodes(AlcRecipe r, Result all, AlcGraphCost.Cost c) {
        List<Part> blend = new ArrayList<Part>();
        for (Part p : all.causes) {
            if (p.share >= 1 && all.leavesCard) {
                blend.add(p);
            }
        }
        all.causes.clear();
        if (!blend.isEmpty()) {
            all.causes.add(blend.get(0));
        }
        all.causes.addAll(AlcGraphCost.causes(r.graph, c));
        all.causes.addAll(AlcShadeCost.causes(r));
        all.nodes.putAll(c.shares);
        if (c.lives) {
            all.settle = Float.POSITIVE_INFINITY;
            all.flowMs = c.ms;
        }
        return all;
    }

    static Result combine(AlcRecipe r, Map<String, Result> got, List<Integer> layers) {
        Result all = got.get("all");
        if (!all.measured) {
            return all;
        }
        if (r.graph != null) {
            return combineNodes(r, all, AlcGraphCost.measure(r.graph, r.pinsNow(), all.drawMs()));
        }
        List<Part> moving = new ArrayList<Part>();
        for (Part p : all.causes) {
            if (p.moving || p.share >= 1) {
                moving.add(p);
            }
        }
        all.causes.clear();
        all.causes.addAll(moving);
        // the Live wires keep a stroke moving with the music, playing or not right now: name them
        for (AlcRecipe.Wire wi : r.wires) {
            if (wi.live && !AlcLab.isPen(wi.source) && !AlcFlowCost.fluidOnly(wi.target)   // (Pulse moves the fluid, not the stroke)
                    && !wi.target.startsWith("life.")) {   // (Keep is read once, when the pen lifts)
                all.settle = Float.POSITIVE_INFINITY;
                AlcRecipe.Range g = AlcRecipe.range(wi.target);
                String target = g != null ? g.label : wi.target;
                int l = AlcRecipe.layerOf(wi.target);
                all.causes.add(new Part("Live wire " + wi.source + " -> " + (l >= 0 ? "Layer " + (l + 1) + " " : "") + target
                        + ": the stroke never stops moving", "turn Live off on this wire if it needn't move after you let go", 0, true));
            }
        }
        for (int i = 0; r.graph == null && i < r.layers.length; i++) {
            if (r.layers[i].on && r.layers[i].slides()) {
                all.settle = Float.POSITIVE_INFINITY;
                all.causes.add(new Part("Layer " + (i + 1) + " Slide: every finished stroke's gradient keeps travelling with " + r.layers[i].slide,
                        "turn Slide off, or on beat, where it rests between steps", 0, true));
            }
            if (r.layers[i].on && r.layers[i].swapSource() != null) {
                all.settle = Float.POSITIVE_INFINITY;
                all.causes.add(new Part("Layer " + (i + 1) + " Swap on " + r.layers[i].swap + ": every finished stroke changes colour with it",
                        "turn Swap on off if they needn't change after you let go", 0, true));
            }
        }
        all.causes.addAll(AlcFlowCost.pulseCauses(r));
        Part br = breatheCause(r);
        if (br != null) {
            all.settle = Float.POSITIVE_INFINITY;
            all.causes.add(br);
        }
        Part gh = ghostCause(r);
        if (gh != null) {
            all.settle = Float.POSITIVE_INFINITY;
            all.causes.add(gh);
        }
        Part wr = wearCause(r);
        if (wr != null) {
            all.causes.add(wr);
        }
        for (int i = 0; i < r.layers.length; i++) {
            if (r.layers[i].on && "grow".equals(r.layers[i].type) && r.get("L" + (i + 1) + ".glow") > 0) {
                all.settle = Float.POSITIVE_INFINITY;   // Glow: on every kick
            }
        }
        all.causes.addAll(growCauses(r));
        List<Part> cellsAndContours = cellsCauses(r);
        cellsAndContours.addAll(contoursCauses(r));
        cellsAndContours.addAll(emitCauses(r));
        cellsAndContours.addAll(pathCauses(r));
        cellsAndContours.addAll(copiesCauses(r));
        for (Part cp : cellsAndContours) {
            if (cp.moving) {
                all.settle = Float.POSITIVE_INFINITY;   // it moves with the music, as long as it plays
            }
            all.causes.add(cp);
        }
        Part keep = keepCause(r, all.never());
        if (keep != null) {
            all.causes.add(keep);
        }
        // Flow: how long it flows is set by the brush, not watched (the watch is short and flow is exact),
        // and each control's cost is timed on this computer
        List<Part> flow = AlcFlowCost.causes(r, AlcFlowCost.PROBE_POINTS);
        if (!flow.isEmpty()) {
            for (java.util.Iterator<Part> it = all.causes.iterator(); it.hasNext();) {
                Part p = it.next();
                if (p.moving && !p.what.startsWith("Live wire")) {
                    it.remove();   // the Flow causes say how long it moves, and why
                }
            }
            boolean lively = false;
            for (Part p : all.causes) {
                lively |= p.what.startsWith("Live wire");
            }
            float time = r.get("flow.time");
            if (!lively) {
                all.settle = time >= AlcFlow.NEVER ? Float.POSITIVE_INFINITY : time + r.get("flow.easeout");
            }
            all.flowMs = (float) AlcFlowCost.strokeMs(r, AlcFlowCost.PROBE_POINTS);
        }
        boolean named = false;
        for (Part p : all.causes) {
            named |= p.what.startsWith("Live wire");
        }
        if (named) {   // the wires say why it keeps moving: no need to say it twice
            for (java.util.Iterator<Part> it = all.causes.iterator(); it.hasNext();) {
                Part p = it.next();
                if (p.moving && !p.what.startsWith("Live wire")) {
                    it.remove();
                }
            }
        }
        for (Part p : flow) {
            if (p.moving) {
                all.causes.add(p);
            }
        }
        List<Part> timed = new ArrayList<Part>();
        for (Part p : flow) {
            if (!p.moving) {
                timed.add(p);
            }
        }
        java.util.Collections.sort(timed, new java.util.Comparator<Part>() {

            public int compare(Part a, Part b) {
                return Float.compare(b.ms, a.ms);
            }
        });
        all.causes.addAll(timed);
        all.causes.addAll(AlcShadeCost.causes(r));   // Metal, Glass and Travel: timed on the graphics card
        float sum = 0;
        for (int i : layers) {
            Result lr = got.get("L" + i);
            sum += lr != null && lr.measured ? lr.units : 0;
        }
        List<Part> parts = new ArrayList<Part>();
        int seeThrough = 0;
        for (int i : layers) {
            Result lr = got.get("L" + i);
            if (lr == null || !lr.measured || sum <= 0) {
                continue;
            }
            AlcRecipe.Layer l = r.layers[i];
            String name = "Layer " + (i + 1) + " " + cap(l.type);
            float share = lr.units / sum;
            Result nt = got.get("T" + i);
            if (nt != null && nt.measured && lr.units > nt.units) {
                float ts = (lr.units - nt.units) / sum;
                parts.add(new Part(name + " texture (" + l.texture + ")", "drop the texture or keep it on one layer", ts, false));
                share -= ts;
            }
            parts.add(new Part(name + ": about " + Math.round(lr.parts[AlcCost.EDGES]) + " points to draw per stroke", fixFor(l), share, false));
            if ("both".equals(l.style) && lr.parts[AlcCost.OUTLINE] / sum >= 0.03f) {
                parts.add(new Part(name + " draws fill and outline", "Fill or Outline alone", lr.parts[AlcCost.OUTLINE] / sum, false));
            }
            if (lr.parts[AlcCost.SEE_THROUGH] > 0) {
                seeThrough++;
            }
        }
        if (seeThrough >= 2) {
            parts.add(new Part(seeThrough + " see-through layers on top of each other", "more opacity, or fewer stacked layers",
                    all.parts[AlcCost.SEE_THROUGH] / Math.max(1, all.units), false));
        }
        sort(parts);
        all.causes.addAll(parts);
        return all;
    }

    private static String fixFor(AlcRecipe.Layer l) {
        if ("dots".equals(l.type) || "stamps".equals(l.type)) {
            return "raise Spacing (fewer marks) or lower Size";
        }
        if ("lines".equals(l.type)) {
            return "lower Count";
        }
        if ("ribbon".equals(l.type)) {
            return "lower Width, or more path smoothing";
        }
        return "a smaller size";
    }

    private static String cap(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
