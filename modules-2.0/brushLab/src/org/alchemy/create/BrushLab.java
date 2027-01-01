/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Brush Lab brush
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Shape;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import javax.swing.SwingUtilities;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.alchemy.core.*;

/**
 * Brush Lab: draws with a recipe made in the Brush Lab window (or one of the six built in).
 * <p>
 * What you draw (the points, the pen, the colours and the Ink wires) is kept apart from how
 * it moves with the music (the Live wires): every frame each stroke is laid out again from
 * its points and a copy of the recipe taken when the pen went down. Everything is vector
 * shapes, one per layer and colour.
 * <p>
 * Fill (toolbar): Loop fills the inside of the stroke when the pen lifts; Tap fills the area
 * enclosed by the lines already on the canvas around the tap. Ribbon layers paint the region
 * itself; lines, dots and stamps are laid along rows across it and trimmed at its edge.
 */
public class BrushLab extends AlcModule implements AlcConstants {

    private static final double STEP = 2;           // px between points
    private static final int MAX_POINTS = 4000;     // per stroke
    private static final int MAX_MARKS = 1500;      // per layer per stroke
    private static final int BUDGET = 30000;        // marks laid out per frame, all strokes
    private static final int LINE_SLOTS = 8;        // most lines a lines layer draws
    private static final int FILL_MAX_MARKS = 6000; // per layer per fill
    private static final float MIN_LOOP = 400;      // px^2: less inside than this draws a stroke
    private static final int OFF = 0, LOOP = 1, TAP = 2;
    private static final String[] FILLS = {"Off", "Loop", "Tap"};
    /** Size, for the Brush Puck and the [ and ] keys */
    private AlcSubSlider sizeSlider;

    @Override
    public AlcSubSlider sizeSlider() {
        return sizeSlider;
    }

    private static final String[] LENGTHS = {"jitter", "wave", "wavelength", "width", "gap", "spacing", "size", "scatter", "movex", "movey", "length", "seek"};

    // ---- Settings
    private int sizePct = 100, reaction = 100;
    private int fillMode = OFF, fillAngle = 0, rowGap = 12, gapPx = 4, steps = 8;
    private AlcSubComboBox fillBox;
    /** the recipe Fill the toolbar shows (null: not shown yet) */
    private String shownFill;
    private boolean syncingFill;
    /** the toolbar's Variation list and pins (Pin 1..8: the title MIDI, presets and Songs use; the label shows the setting) */
    private AlcSubComboBox variationBox;
    private final AlcSubSlider[] pinSliders = new AlcSubSlider[AlcRecipe.MAX_PINS];
    /** a node brush's colour pins, one for each place */
    private final AlcSubSwatch[] pinSwatches = new AlcSubSwatch[AlcRecipe.MAX_PINS];
    /** the node brush whose pins show now (null: a list brush) */
    private AlcGraph pinGraph;
    private AlcGraphPins nodePins;
    private AlcSubToggleButton morePins;
    /** the Dashboard's hint for a brush with no pins */
    private javax.swing.JLabel noPins;
    private AlcSubSlider reactionSlider, angleSlider, rowsSlider, gapSlider, stepsSlider;
    private AlcSubToggleButton outlineButton;
    /** the settings the pins show now, and the ones moved by hand (they go to the next strokes) */
    private List<String> pinKeys = new ArrayList<String>();
    private final Map<String, Float> pinLive = new HashMap<String, Float>();
    /** the brush and variation the toolbar was last set for */
    private String syncedFor = "";
    private boolean syncing;
    private boolean outline;

    /** One stroke: what was drawn, and its shapes */
    private final class Stroke {

        final AlcRecipe recipe;
        final long seed = AlcRecipes.strokeSeed(), born = AlcTime.ms();
        final Color c1, c2;
        final float hue;
        final List<Color> palette;
        /** per layer: the colours its rule runs through (taken at pen-down, like your colours) */
        final List<List<Color>> stops = new ArrayList<List<Color>>();
        /** the same before they run there and back */
        final List<List<Color>> few = new ArrayList<List<Color>>();
        /** how far each layer's colours have swapped (0..1) now, and when it was last laid out */
        final float[] swapAt, swapShown;
        /** per layer: how far its gradient has slid (null: it stays) */
        final AlcLab.Slide[] slide;
        /** the frame swapAt and slide are of (0: none yet) */
        long swapMs;
        final float scale = sizePct / 100f;
        /** the blend mode at pen-down: the whole stroke keeps it, whatever the toolbar says later */
        final int blend = canvas.getBlend();
        /** the layer being laid down now: its shading (AlcShape.SHADE_*), depth and travel, 0..1 */
        int shadeKind;
        float shadeDepth = 0.5f, shadeTravel;
        /** a node brush: the pictures the layer is painted with (null: none) */
        java.awt.Paint shadeFill;
        /** colour steps for gradients, and shapes per layer (taken at pen-down) */
        final int steps, slots;
        /** fill settings at pen-down (a recipe's own Fill wins over the toolbar's) */
        final int fill;
        final float angle, rows;
        final boolean edge;
        /** the region a fill paints; null for a stroke */
        Area region;
        /** the region ready for laying marks (remade if memory runs short) */
        java.lang.ref.SoftReference<AlcAreaFill.Region> quick;

        AlcAreaFill.Region quick() {
            AlcAreaFill.Region q = quick == null ? null : quick.get();
            if (q == null) {
                q = new AlcAreaFill.Region(region);
                quick = new java.lang.ref.SoftReference<AlcAreaFill.Region>(q);
            }
            return q;
        }
        /** a tablet pen touched down and hasn't reported its pressure yet: the points so far hold -1 */
        boolean waiting;
        /** Flow (the recipe's flow.source): set when the pen lifts; null while drawing or with no flow */
        AlcFlow.State flow;
        AlcFlow.Params flowParams;
        long liftedAt;
        /** the flow moved it and it hasn't been laid out since (a frame over budget skips the layout) */
        boolean flowDirty;
        /** Driftwood: the solid piece it floats as (made from its outline once it is laid out) */
        AlcDrift.Body drift;
        /** Flag: the chain it waves as (made when the flow first steps) */
        AlcFlag flag;
        /** Ripple: how far each point is moved by the skin of the fluid (null: not at all) */
        float[] rx, ry;
        /** Ripple: where it pushes, what that was made from and when; the same for its Stir */
        AlcRipple.Mask ripMask;
        long ripSig, ripAt;
        float[] ripStir;
        float[] xs = new float[64], ys = new float[64], ps = new float[64], sp = new float[64], tilt = new float[64], ts = new float[64], raw = new float[64], hit = new float[64], lean = new float[64];
        int n;
        float speed;
        /** the layer being laid out: its Gradient start, 0..1 (hold then blend) */
        float gst;
        /** Follow shape rings per layer, the outline they were cut from, and when */
        GeneralPath[][] rings;
        long[] ringKey, ringAt;
        /** pins that change the line as it is drawn, and where the brush has them */
        private Map<String, Float> drawnPins = java.util.Collections.emptyMap();
        private AlcGraphPins pinned;
        /** Ink wires on music: the value as each point was drawn */
        final Map<AlcRecipe.Wire, float[]> inked = new IdentityHashMap<AlcRecipe.Wire, float[]>();
        /** Live wires on music: their decaying value now */
        final Map<AlcRecipe.Wire, Float> env = new IdentityHashMap<AlcRecipe.Wire, Float>();
        final AlcShape[] shapes;
        /** a node brush at work on this stroke, and the stroke as it reads it (null: a list brush) */
        final AlcGraphRun run;
        final AlcGraphParts.Ink ink;
        /** what each of its shapes was last given */
        final AlcGraphRun.Piece[] given;
        /** when its nodes last took in the music and the pen (ms; 0: never) */
        long stepped;
        int cost;
        /** how long its layout takes (smoothed, ns) and when it was last laid out (ms): see AlcLabPace */
        long layoutNs, laidAt;
        /** Breathe: each shape as the layout left it (null: the brush doesn't breathe), its line width,
         *  the stroke's centre, and what was last shown */
        GeneralPath[] rest;
        float[] restWidth;
        float bcx, bcy, bRadius, bScale = 1, bFlick = 1;
        double bRot;
        boolean bCentre, bFresh;
        /** Age colour: how many strokes of its brush came after it (and beats or bars, with a Clock),
         *  what was last shown, and whether the layout has put its own colours back since */
        float age;
        int ageKey = 255;
        boolean ageFresh;
        /** Ghosts: two coloured copies of each shape (null: the brush has none), the shape's path each was
         *  last moved from, and the direction they pull apart in */
        AlcShape[] ghostA, ghostB;
        GeneralPath[] ghostFrom;
        float gAngle, gAngleShown, gD = -1;
        int gKey;
        /** Wear: each shape wearing (null: the brush doesn't wear), and the stroke's age, 0 drawn .. 1 gone */
        AlcWear[] wear;
        double wearAge;
        /** Grow, per layer (null: no grow layer): its planned branches, what they were planned from, its growth
         *  clock and the clock where its plan is full grown (px), and the glow's head (px, NaN: none);
         *  growDirty: it grew or glowed this frame and wants laying out */
        List<AlcGrow.Branch>[] growPlan;
        long[] growSig;
        float[] growClock, growTotal, glowHead;
        boolean growDirty;
        /** Cells, per layer (null: no cells layer): its cells, what they were cut from, a kick's burst (1 .. 0),
         *  the flip wave's head along the stroke (NaN: none) and when a hat last lit some (ms) */
        List<AlcCells.Cell>[] cellPlan;
        long[] cellSig;
        float[] cellBurst, cellFlip;
        long[] cellLit;
        /** Contours, per layer (null: no contours layer): its field, what it was made from, the lines' phase and
         *  where the kicks push it (line steps), the top set's own turn (radians) and a kick's stretch (1 .. 0) */
        AlcContours.Grid[] contPlan;
        long[] contSig;
        float[] contPhase, contTarget, contTurn, contSnap;
        /** Emit, per layer (null: no emit layer): its particles, flying and settled */
        AlcEmit.Swarm[] swarms;
        // Strands and copies: the inchworm's window, the spin's turn (and where a kick turns it to), Fray's sway clock
        AlcCopies.Worm worm;
        float spin, spinTo, frayT;
        /** Pulse, per layer: its source map on the fluid's grid, and what it was made from */
        float[][] pulseMap;
        long[] pulseSig;

        Stroke(AlcRecipe r, int fill) {
            recipe = r;
            this.fill = fill;
            steps = Math.round(tool(r, "steps", BrushLab.this.steps));
            slots = Math.max(LINE_SLOTS, steps) + 1;
            angle = tool(r, "angle", fillAngle);
            rows = tool(r, "rows", rowGap);
            edge = tool(r, "outline", outline ? 1 : 0) != 0;
            c1 = canvas.getColor();
            c2 = canvas.getSecondColor();
            hue = new java.util.Random(seed).nextFloat();
            List<Color> pal = null;
            for (AlcRecipe.Layer l : r.layers) {
                if (l.colour.startsWith("palette:")) {
                    pal = AlcPalettes.colours(l.colour.substring(8));
                } else if ("palette".equals(l.colour) && canvas.swatch != null && !canvas.swatch.isEmpty()) {
                    pal = new ArrayList<Color>(canvas.swatch);   // the palette strip as it is now
                }
            }
            palette = pal;
            swapAt = new float[r.layers.length];
            swapShown = new float[r.layers.length];
            slide = new AlcLab.Slide[r.layers.length];
            for (AlcRecipe.Layer l : r.layers) {
                slide[few.size()] = l.slides() ? new AlcLab.Slide(l.slide, l.slideWay, l.slideSync, r.get("L" + (few.size() + 1) + ".slidespeed"),
                        r.wiresFor("L" + (few.size() + 1) + ".slidespeed").isEmpty() ? "" : r.name + few.size()) : null;
                few.add(AlcLab.stops(l.gradient, c1, c2));
                stops.add(AlcLab.pingPong(few.get(few.size() - 1), l.pongs()));
            }
            // a fill keeps two sets: the outline's and the fill's
            shapes = new AlcShape[r.graph != null ? Math.max(1, r.graph.layers().size()) * AlcGraphRun.SLOTS
                    : r.layers.length * slots * (fill == OFF ? 1 : 2)];
            if (r.graph != null) {
                ink = new AlcGraphParts.Ink();
                ink.seed = seed;
                ink.born = born;
                ink.c1 = c1;
                ink.c2 = c2;
                ink.steps = steps;
                ink.scale = scale;
                ink.cx = canvas.getWidth() / 2f;
                ink.cy = canvas.getHeight() / 2f;
                if (canvas.swatch != null) {
                    ink.strip = new ArrayList<Color>(canvas.swatch);
                }
                for (String src : AlcGraphRun.drawnSources(r.graph)) {
                    ink.drawn.put(src, new float[64]);
                }
                drawnPins = AlcGraphRun.drawnPins(r.graph);
                pinned = r.pinsNow();
                for (String pin : drawnPins.keySet()) {
                    ink.drawn.put(pin, new float[64]);
                }
                shareInk();
                final Stroke me = this;
                ink.others = new AlcGraphParts.Others() {

                    public float[][] points() {
                        return seekTargets(me);
                    }
                };
                ink.ground = ground;
                ink.row = row;
                ink.cuts = cuts;
                ink.weight = canvas.getLineWidth();
                ink.filled = canvas.getStyle() == STYLE_FILL;
                ink.here = new AlcGraphLand.Here() {

                    public boolean here() {
                        return me == drawing || me.first() != null && AlcStrokeRecorder.onCanvas().containsKey(me.first());
                    }
                };
                run = new AlcGraphRun(r.graph, ink, r.pinsNow());
                given = new AlcGraphRun.Piece[shapes.length];
            } else {
                given = null;
                ink = null;
                run = null;
            }
            if (AlcRecipe.wears(r)) {
                wear = new AlcWear[shapes.length];
            }
            if (AlcRecipe.grows(r)) {
                int k = r.layers.length;
                @SuppressWarnings("unchecked")
                List<AlcGrow.Branch>[] plans = new List[k];
                growPlan = plans;
                growSig = new long[k];
                growClock = new float[k];
                growTotal = new float[k];
                glowHead = new float[k];
                java.util.Arrays.fill(glowHead, Float.NaN);
            }
            if (AlcRecipe.celled(r)) {
                int k = r.layers.length;
                @SuppressWarnings("unchecked")
                List<AlcCells.Cell>[] plans = new List[k];
                cellPlan = plans;
                cellSig = new long[k];
                cellBurst = new float[k];
                cellFlip = new float[k];
                cellLit = new long[k];
                java.util.Arrays.fill(cellFlip, Float.NaN);
            }
            if (AlcRecipe.emits(r)) {
                swarms = new AlcEmit.Swarm[r.layers.length];
                for (int k = 0; k < swarms.length; k++) {
                    swarms[k] = new AlcEmit.Swarm(seed * 31 + k);
                }
            }
            if (AlcRecipe.contoured(r)) {
                int k = r.layers.length;
                contPlan = new AlcContours.Grid[k];
                contSig = new long[k];
                contPhase = new float[k];
                contTarget = new float[k];
                contTurn = new float[k];
                contSnap = new float[k];
            }
            if (AlcRecipe.ghosts(r)) {
                ghostA = new AlcShape[shapes.length];
                ghostB = new AlcShape[shapes.length];
                ghostFrom = new GeneralPath[shapes.length];
            }
            if (AlcRecipe.breathes(r)) {
                rest = new GeneralPath[shapes.length];
                restWidth = new float[shapes.length];
            }
            for (AlcRecipe.Wire w : r.wires) {
                if (!AlcLab.isPen(w.source) && (isMusic(w.source) || AlcLab.isHit(w.source)) && !w.live) {
                    inked.put(w, new float[64]);
                }
            }
        }

        /** the nodes read the stroke's own points */
        private void shareInk() {
            ink.xs = xs;
            ink.ys = ys;
            ink.ps = ps;
            ink.sp = sp;
            ink.tilt = tilt;
            ink.ts = ts;
            ink.raw = raw;
            ink.hit = hit;
            ink.lean = lean;
        }

        /** its shapes, laid out off the Swing thread and waiting to go on the canvas (null: put at once) */
        List<Put> pending;

        /** its Live wires' multipliers when it was last laid out (null: never) */
        float[] shown;

        /** A shape of this stroke on the canvas (null if none yet) */
        AlcShape first() {
            for (AlcShape a : shapes) {
                if (a != null) {
                    return a;
                }
            }
            return null;
        }

        /** how many times the built-in length this stroke may run (Performance: Longest Brush Lab stroke, at pen-down) */
        final int longest = AlcPerfGuard.get().getLongestStroke();

        void add(float x, float y, float p, float tl, long now) {
            if (n >= MAX_POINTS * longest) {
                return;
            }
            if (n == xs.length) {
                int m = n * 2;
                xs = java.util.Arrays.copyOf(xs, m);
                ys = java.util.Arrays.copyOf(ys, m);
                ps = java.util.Arrays.copyOf(ps, m);
                sp = java.util.Arrays.copyOf(sp, m);
                tilt = java.util.Arrays.copyOf(tilt, m);
                ts = java.util.Arrays.copyOf(ts, m);
                raw = java.util.Arrays.copyOf(raw, m);
                hit = java.util.Arrays.copyOf(hit, m);
                lean = java.util.Arrays.copyOf(lean, m);
                for (Map.Entry<AlcRecipe.Wire, float[]> e : inked.entrySet()) {
                    e.setValue(java.util.Arrays.copyOf(e.getValue(), m));
                }
                if (ink != null) {
                    shareInk();
                    for (Map.Entry<String, float[]> e : ink.drawn.entrySet()) {
                        e.setValue(java.util.Arrays.copyOf(e.getValue(), m));
                    }
                }
            }
            float t = now - born;
            if (n > 0) {
                float dt = Math.max(1, t - ts[n - 1]);
                float v = (float) Math.hypot(x - xs[n - 1], y - ys[n - 1]) / dt;   // px per ms
                speed += (v - speed) * 0.25f;
            }
            xs[n] = x;
            ys[n] = y;
            ps[n] = p;
            sp[n] = Math.min(1, speed / 3f);
            tilt[n] = tl;
            ts[n] = t;
            raw[n] = own(p);
            hit[n] = canvas.takePenAttack();
            lean[n] = canvas.getPenLean();
            for (Map.Entry<AlcRecipe.Wire, float[]> e : inked.entrySet()) {
                String src = e.getKey().source;
                // a hit random keeps the count it was drawn at (whole numbers stay exact in a float to 16M)
                e.getValue()[n] = AlcLab.isHit(src) ? AlcLab.hits(src) : AlcLab.music(src, now);
            }
            if (ink != null) {
                for (Map.Entry<String, float[]> e : ink.drawn.entrySet()) {
                    if (drawnPins.containsKey(e.getKey())) {
                        e.getValue()[n] = AlcGraphRun.drawnPin(pinned, drawnPins, e.getKey(), n > 0 ? e.getValue()[n - 1] : Float.NaN);
                        continue;
                    }
                    e.getValue()[n] = AlcLab.isHit(e.getKey()) ? heard.hits(e.getKey()) : heard.now(e.getKey());
                }
            }
            n++;
            if (ink != null) {
                ink.n = n;
            }
        }

        /** the pen's own pressure for one of ours (p: used when it hasn't said) */
        private float own(float p) {
            float q = canvas.getPenPressure();
            return canvas.getPenType() == AlcConstants.PEN_CURSOR ? 1 : q > 0 ? (float) Math.min(1, Math.sqrt(q)) : n > 0 ? raw[n - 1] : p < 0 ? 0 : (float) Math.sqrt(p);
        }

        /** the pen stays where it is: how hard it presses there still counts */
        void feel() {
            if (ink == null || n < 1 || canvas.getPenType() == AlcConstants.PEN_CURSOR) {
                return;   // a mouse feels nothing, and a pen can look like one between two reports
            }
            float a = canvas.takePenAttack(), p = own(-1);
            if (a > hit[n - 1] || p > raw[n - 1] + 0.01f) {
                hit[n - 1] = Math.max(hit[n - 1], a);
                raw[n - 1] = Math.max(raw[n - 1], p);
                ink.felt++;
            }
        }

        /** A setting's home value (Size already in it for lengths) and its wires, looked up once a stroke */
        private final class Slot {

            final float home;
            final AlcRecipe.Wire[] wires;

            Slot(String key) {
                float v = recipe.get(key);
                if (AlcRecipe.indexOf(LENGTHS, base(key)) >= 0) {
                    v *= scale;
                }
                home = v;
                List<AlcRecipe.Wire> ws = recipe.wiresFor(key);
                wires = ws.toArray(new AlcRecipe.Wire[ws.size()]);
                kind = new int[wires.length];
                curve = new int[wires.length];
                react = new boolean[wires.length];
                for (int j = 0; j < wires.length; j++) {
                    AlcRecipe.Wire w = wires[j];
                    kind[j] = kindOf(w.source);
                    curve[j] = Math.max(0, AlcRecipe.indexOf(CURVES, w.shape));
                    react[j] = w.live && !AlcLab.isPen(w.source);
                }
            }

            /** each wire's source (PRESSURE...MUSIC), curve (CURVES) and whether Reaction scales it */
            final int[] kind, curve;
            final boolean[] react;
        }

        /** the settings this stroke has read, by name (its brush is its own copy and never changes) */
        private final HashMap<String, Slot> settings = new HashMap<String, Slot>();

        private Slot slot(String key) {
            Slot sl = settings.get(key);
            if (sl == null) {
                sl = new Slot(key);
                settings.put(key, sl);
            }
            return sl;
        }

        /** the path's and flow's settings by the very name the code reads them by (a literal, so the same object) */
        private final IdentityHashMap<String, Slot> byName = new IdentityHashMap<String, Slot>();
        /** each layer's settings by the very name the code reads them by */
        @SuppressWarnings("unchecked")
        private final IdentityHashMap<String, Slot>[] byLayer = new IdentityHashMap[AlcRecipe.MAX_LAYERS];

        /** A layer's setting ("L1." and "size"): like value("L1.size", ...) but without making the name */
        float value(String pre, String name, int i, int m, float along, long now) {
            int li = pre.length() == 3 ? pre.charAt(1) - '1' : -1;
            if (li < 0 || li >= byLayer.length) {
                return value(pre + name, i, m, along, now);
            }
            IdentityHashMap<String, Slot> map = byLayer[li];
            if (map == null) {
                map = byLayer[li] = new IdentityHashMap<String, Slot>();
            }
            Slot sl = map.get(name);
            if (sl == null) {
                sl = slot(pre + name);
                if (map.size() < 256) {
                    map.put(name, sl);
                }
            }
            return value(sl, i, m, along, now);
        }

        /** A setting at point i (mark m, along 0..1), with its wires; Size scales lengths */
        float value(String key, int i, int m, float along, long now) {
            Slot sl = byName.get(key);
            if (sl == null) {
                sl = slot(key);
                if (byName.size() < 256) {
                    byName.put(key, sl);
                }
            }
            return value(sl, i, m, along, now);
        }

        private float value(Slot sl, int i, int m, float along, long now) {
            if (run != null && sl.wires.length > 0) {
                return run.value(sl.wires[0].target, i);
            }
            float v = sl.home;
            AlcRecipe.Wire[] ws = sl.wires;
            for (int j = 0; j < ws.length; j++) {
                AlcRecipe.Wire w = ws[j];
                float f = input(w, sl.kind[j], i, m, along, now);
                float k = w.from + (w.to - w.from) * curve(sl.curve[j], f);
                if (sl.react[j]) {
                    k = 1 + (k - 1) * reaction / 100f;
                }
                v *= k;
            }
            return v;
        }

        float input(AlcRecipe.Wire w, int kind, int i, int m, float along, long now) {
            String s = w.source;
            i = Math.max(0, Math.min(n - 1, i));
            if (kind == PRESSURE) {
                return ps[i];
            } else if (kind == SPEED) {
                return sp[i];
            } else if (kind == TILT) {
                return tilt[i];
            } else if (kind == ALONG) {
                return along;
            } else if (kind == RANDOM) {
                long k = seed * 31 + w.target.hashCode();
                return w.live ? 0.5f + 0.5f * AlcLab.noise(k + m * 7919L, now / 400.0)
                        : 0.5f + 0.5f * (float) hash(k, m);
            } else if (kind == NOISE) {
                return 0.5f + 0.5f * AlcLab.noise(seed + w.target.hashCode(), along * 6 + (w.live ? now / 1500.0 : 0));
            } else if (kind == AGE) {
                return Math.min(1, (w.live ? now - born : ts[i]) / 8000f);
            } else if (kind == HIT) {
                // a fixed random for each mark, rolled again on every hit (Ink: the hit it was drawn on)
                long count;
                if (w.live) {
                    count = AlcLab.hits(s);
                } else {
                    float[] a = inked.get(w);
                    count = a == null ? 0 : (long) a[i];
                }
                long k = seed * 31 + w.target.hashCode() + s.hashCode();
                return 0.5f + 0.5f * (float) hash(k + m * 7919L, count);
            }
            if (!w.live) {
                float[] a = inked.get(w);
                return a == null ? 0 : a[i];
            }
            Float e = env.get(w);
            return e == null ? 0 : e;
        }
    }

    // a wire's source, worked out once a stroke (Stroke.Slot)
    private static final int PRESSURE = 0, SPEED = 1, TILT = 2, ALONG = 3, RANDOM = 4, NOISE = 5, AGE = 6, HIT = 7, MUSIC = 8;
    /** a wire's curves, in the order curve() takes them (AlcLab.shape) */
    private static final String[] CURVES = {"straight", "ease in", "ease out", "smooth", "step", "invert"};

    private static int kindOf(String s) {
        if ("Pressure".equals(s)) {
            return PRESSURE;
        } else if ("Speed".equals(s)) {
            return SPEED;
        } else if ("Tilt".equals(s)) {
            return TILT;
        } else if ("Along".equals(s)) {
            return ALONG;
        } else if ("Random".equals(s)) {
            return RANDOM;
        } else if ("Noise".equals(s)) {
            return NOISE;
        } else if ("Age".equals(s)) {
            return AGE;
        } else if (AlcLab.isHit(s)) {
            return HIT;
        }
        return MUSIC;
    }

    /** AlcLab.shape for a curve's index in CURVES */
    private static float curve(int c, float f) {
        if (!(f > 0)) {
            f = 0;
        } else if (f > 1) {
            f = 1;
        }
        switch (c) {
            case 1:
                return f * f;
            case 2:
                return 1 - (1 - f) * (1 - f);
            case 3:
                return f * f * (3 - 2 * f);
            case 4:
                return f >= 0.5f ? 1 : 0;
            case 5:
                return 1 - f;
            default:
                return f;
        }
    }

    private static String base(String key) {
        int d = key.indexOf('.');
        return d < 0 ? key : key.substring(d + 1);
    }

    private static double hash(long seed, long k) {
        long h = seed * 0x9E3779B97F4A7C15L + k * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 31;
        h *= 0x94D049BB133111EBL;
        h ^= h >>> 29;
        return ((h >>> 11) / (double) (1L << 53)) * 2 - 1;
    }

    private static boolean isMusic(String s) {
        return AlcRecipe.indexOf(AlcLab.CHANCE, s) < 0 && AlcRecipe.indexOf(AlcLab.TIME, s) < 0 && !AlcLab.isPen(s)
                && !AlcLab.isHit(s);
    }

    private AlcGraphParts.Music heard = new AlcGraphHeard();
    private Stroke drawing;
    /** the land of the Topography strokes, and those of them that were frozen */
    private final IdentityHashMap<AlcShape, Boolean> landed = new IdentityHashMap<AlcShape, Boolean>();
    private final AlcGraphSpin.Table cuts = new AlcGraphSpin.Table();
    private final AlcGraphTrail.Row row = new AlcGraphTrail.Row();
    private final AlcGraphLand.Ground ground = new AlcGraphLand.Ground() {

        @Override
        protected java.util.Collection<AlcShape> others() {
            IdentityHashMap<AlcShape, Boolean> own = new IdentityHashMap<AlcShape, Boolean>(landed);
            own.putAll(ghostSet);
            for (Stroke s : live) {
                land(s, own);
            }
            List<AlcShape> l = new ArrayList<AlcShape>();
            for (AlcShape a : canvas.shapes) {
                if (!own.containsKey(a)) {
                    l.add(a);
                }
            }
            return l;
        }
    };

    private static void land(Stroke s, java.util.Map<AlcShape, Boolean> into) {
        if (s.run != null && s.run.lands()) {
            for (AlcShape a : s.shapes) {
                if (a != null) {
                    into.put(a, Boolean.TRUE);
                }
            }
        }
    }

    private final List<Stroke> live = new ArrayList<Stroke>();
    /** undone or cleared strokes: an Undo or a Redo brings every one back moving */
    private final AlcUndone<Stroke> undone = new AlcUndone<Stroke>() {

        @Override
        protected AlcShape anchor(Stroke s) {
            return s.first();
        }

        @Override
        protected void back(Stroke s) {
            if (s.ghostA != null && !ghosted.contains(s)) {
                ghosted.add(s);
            }
        }
    };
    private final Map<String, GeneralPath> unitCache = new HashMap<String, GeneralPath>();
    private long lastFrame;
    private int rotate;
    /** the frame's time for laying out live strokes, following the frame rate */
    private final AlcLabPace.Budget timeBudget = new AlcLabPace.Budget();
    private long lastAnimate;
    /** late frames: how many of its lines each moving stroke keeps (always: for the check, on any clock) */
    private final AlcLabPace.Ease ease = new AlcLabPace.Ease();
    private boolean easeAlways, eases;
    private AlcToolBarSubSection subToolBarSection;
    private AlcSubComboBox recipeBox;
    private boolean fillingList;

    public BrushLab() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                bake();
            }
        });
        AlcRecipes.addListener(new Runnable() {

            public void run() {
                if (SwingUtilities.isEventDispatchThread()) {
                    fillRecipeList();
                } else {
                    SwingUtilities.invokeLater(new Runnable() {

                        public void run() {
                            fillRecipeList();
                        }
                    });
                }
            }
        });
        AlcClockTimer timer = new AlcClockTimer(16, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                animate();
            }
        });
        lastFrame = AlcTime.ms();
        timer.start();
    }

    @Override
    protected void reselect() {
        toolBar.addSubToolBarSection(subToolBarSection);
    }

    @Override
    protected void cleared() {
        park(live);
        live.clear();
        if (ripple != null) {
            ripple.clear();
        }
        keeper.clear();
        ghosted.clear();
        ghostSet.clear();
    }

    // ---------------------------------------------------------------- Keep (Life)

    /** Keep: each brush's last strokes; one more dissolves its oldest (AlcStrokeKeep) */
    private final AlcStrokeKeep keeper = new AlcStrokeKeep();
    private final long[] keepBeat = {Long.MAX_VALUE}, keepBar = {Long.MAX_VALUE};
    /** what was on the canvas when a Keep stroke began (to find what affects made from it) */
    private IdentityHashMap<AlcShape, Boolean> keepBefore;

    private static boolean keeps(AlcRecipe r) {
        return r.get("life.keep") > 0 || !r.wiresFor("life.keep").isEmpty();
    }

    /** the pen lifted on a stroke of a Keep brush: count it (Keep and Dissolve are read now, through any wires) */
    private void kept(final Stroke s, long now) {
        int k = AlcRecipe.keepCount(s.value("life.keep", s.n / 2, 0, 0.5f, now));
        final IdentityHashMap<AlcShape, Boolean> before = keepBefore;
        keepBefore = null;
        if (k == 0) {
            return;
        }
        int d = Math.round(s.value("life.dissolve", s.n / 2, 0, 0.5f, now));
        int st = Math.max(0, AlcRecipe.indexOf(AlcRecipe.LIFE_STARTS, s.recipe.lifeStart));
        keeper.add(s.recipe.name, k, d, st, s.shapes, null);
        if (before == null) {
            return;
        }
        // Mirror and the like may add their copies a moment later: they dissolve with it
        javax.swing.Timer t = new javax.swing.Timer(200, new ActionListener() {

            public void actionPerformed(ActionEvent ev) {
                List<AlcShape> extra = new ArrayList<AlcShape>();
                for (AlcShape a : AlcStrokeRecorder.onCanvas().keySet()) {
                    if (!before.containsKey(a)) {
                        extra.add(a);
                    }
                }
                keeper.addExtra(s.shapes, extra);
            }
        });
        t.setRepeats(false);
        t.start();
    }

    // ---------------------------------------------------------------- Hush (Life)

    /** one brush's hush: how hushed the music is for it, what its strokes were last tinted at, Hold */
    private static final class HushState {

        final AlcHushMeter meter = new AlcHushMeter();
        float applied = -1;
        boolean holding;
        int count = -1;
        boolean seen;
    }
    private final Map<String, HushState> hushes = new HashMap<String, HushState>();

    /** a frame: each Hush brush hears the music (its newest stroke's settings) and decides whether to Hold */
    private void stepHush(float dt) {
        if (live.isEmpty()) {
            return;
        }
        for (HushState h : hushes.values()) {
            h.seen = false;
        }
        float level = audio.getLevel();
        boolean br = AlcHushMeter.breakdown();
        for (int i = live.size() - 1; i >= 0; i--) {
            AlcRecipe r = live.get(i).recipe;
            if (!AlcRecipe.hushes(r)) {
                continue;
            }
            HushState h = hushes.get(r.name);
            if (h == null) {
                h = new HushState();
                hushes.put(r.name, h);
            } else if (h.seen) {
                continue;
            }
            h.seen = true;
            int listen = Math.max(0, AlcRecipe.indexOf(AlcRecipe.LIFE_LISTENS, r.lifeListen));
            Stroke s = live.get(i);
            boolean nodes = s.run != null;
            float v = h.meter.step(dt, level, br, listen, nodes ? hushValue(s, "life.when", AlcTime.ms()) : r.get("life.when"),
                    nodes ? hushValue(s, "life.ease", AlcTime.ms()) : r.get("life.ease"));
            h.holding = r.lifeHold && AlcHushMeter.held(h.holding, v);
        }
    }

    /** Hold: this stroke's brush is hushed and holds still */
    private boolean held(Stroke s) {
        if (s != drawing && s.first() != null && s.first().isHidden()) {
            return true;   // nobody can see it: solid strokes cover it
        }
        if (s == drawing || !s.recipe.lifeHold) {
            return false;
        }
        HushState h = hushes.get(s.recipe.name);
        return h != null && h.holding;
    }

    /** after the layouts: tint the Hush brushes' strokes (all of them when the hush moved, else those laid out again) */
    private void applyHush(List<Stroke> laid, long now) {
        if (hushes.isEmpty()) {
            return;
        }
        java.util.Set<Stroke> again = java.util.Collections.newSetFromMap(new IdentityHashMap<Stroke, Boolean>());
        again.addAll(laid);
        boolean redraw = false;
        for (Map.Entry<String, HushState> e : hushes.entrySet()) {
            HushState h = e.getValue();
            if (!h.seen) {
                continue;
            }
            float v = h.meter.get();
            boolean moved = Math.abs(v - h.applied) >= 0.015f || v == 0 && h.applied != 0;
            int count = 0;
            for (Stroke s : live) {
                if (s.recipe.name.equals(e.getKey())) {
                    count++;
                }
            }
            boolean all = moved || count != h.count;
            if (!all && v == 0) {
                continue;   // playing, and nothing new: as drawn
            }
            for (Stroke s : live) {
                if (!s.recipe.name.equals(e.getKey()) || !all && !again.contains(s)) {
                    continue;
                }
                float grey = v * hushValue(s, "life.grey", now) / 100f, dim = v * hushValue(s, "life.dim", now) / 100f;
                for (AlcShape a : s.shapes) {
                    if (a != null) {
                        AlcTint.hush(a, grey, dim);
                    }
                }
            }
            if (all) {
                h.applied = v;
                h.count = count;
                redraw = true;
            }
        }
        if (redraw) {
            canvas.requestRedraw();
        }
    }

    private static float hushValue(Stroke s, String key, long now) {
        return s.recipe.wiresFor(key).isEmpty() ? s.recipe.get(key) : s.value(key, s.n / 2, 0, 0.5f, now);
    }

    // ---------------------------------------------------------------- Breathe (Life)

    /** the music, smoothed, and the breathing maths (shared with the Living Pulse affect) */
    private final AlcBreathe breathe = new AlcBreathe();
    private final java.util.Random flickRandom = new java.util.Random();

    /** a frame: the Breathe brushes' strokes grow, jump, turn and flicker round their own centre */
    private void stepBreathe(float dt, long now) {
        breathe.hear(dt, audio.getBass(), audio.getLevel(), audio.getHigh(), audio.getKickCount());
        boolean redraw = false;
        for (Stroke s : live) {
            if (s.rest == null || s == drawing) {
                continue;
            }
            float scale = 1, flick = 1;
            double rot = 0;
            if (!held(s)) {
                float phase = (s.seed & 0xffff) / 65535f, stagger = hushValue(s, "life.stagger", now);
                scale = breathe.scale(hushValue(s, "life.swell", now), hushValue(s, "life.kick", now), stagger, phase);
                rot = breathe.rotation(hushValue(s, "life.wobble", now), phase);
                flick = breathe.flicker(hushValue(s, "life.flicker", now), flickRandom.nextFloat());
            } else {
                scale = s.bScale;   // Hold: it stays as it was when the hush came
                rot = s.bRot;
                flick = s.bFlick;
            }
            if (!s.bCentre) {
                Rectangle2D u = null;
                for (GeneralPath g : s.rest) {
                    if (g != null) {
                        Rectangle2D b = g.getBounds2D();
                        if (u == null) {
                            u = b;
                        } else {
                            u.add(b);
                        }
                    }
                }
                if (u == null) {
                    continue;
                }
                s.bcx = (float) u.getCenterX();
                s.bcy = (float) u.getCenterY();
                s.bRadius = (float) Math.hypot(u.getWidth(), u.getHeight()) / 2;
                s.bCentre = true;
            }
            // nothing a quarter of a pixel's move: it rests (a faint bass in a quiet part doesn't keep it busy)
            float near = 0.25f / Math.max(1f, s.bRadius);
            if (!s.bFresh && Math.abs(scale - s.bScale) < near && Math.abs(rot - s.bRot) < near && Math.abs(flick - s.bFlick) < 0.004f) {
                continue;
            }
            if (Math.abs(scale - 1f) < near && Math.abs(rot) < near) {
                scale = 1f;   // as drawn, exactly
                rot = 0;
            }
            boolean still = scale == 1f && rot == 0;
            AffineTransform t = still ? null : AlcBreathe.about(s.bcx, s.bcy, scale, rot);
            for (int i = 0; i < s.rest.length; i++) {
                AlcShape a = s.shapes[i];
                GeneralPath g = s.rest[i];
                if (a == null || g == null) {
                    continue;
                }
                if (still) {
                    a.setPath(g);
                } else {
                    GeneralPath gp = new GeneralPath(g);
                    gp.transform(t);
                    a.setPath(gp);
                }
                if (a.getStyle() == STYLE_STROKE && s.restWidth[i] > 0) {
                    a.setLineWidth(s.restWidth[i] * (float) Math.sqrt(scale));
                }
                if (flick != s.bFlick || s.bFresh) {
                    AlcTint.flicker(a, flick);
                }
            }
            s.bScale = scale;
            s.bRot = rot;
            s.bFlick = flick;
            s.bFresh = false;
            redraw = true;
        }
        if (redraw) {
            canvas.requestRedraw();
        }
    }

    // ---------------------------------------------------------------- Wear (Life)

    /** outline rebuilds a frame, so a crowd of wearing strokes doesn't stall one (as the Erode affect) */
    private static final int WEAR_REBUILDS = 3;
    private int wearKick = Integer.MIN_VALUE;

    /** a frame: the Wear brushes' strokes age by the bar, a kick chips them, and their shapes crumble, thin and fade */
    private void stepWear(double dtMs, long now) {
        int k = audio.getKickCount();
        boolean kick = wearKick != Integer.MIN_VALUE && k != wearKick;
        wearKick = k;
        double bar = AlcAudioClock.get().periodMs(1);
        IdentityHashMap<AlcShape, Boolean> on = null, gone = null;
        int rebuilds = 0;
        boolean redraw = false;
        for (Stroke s : live) {
            if (s.wear == null || s == drawing || held(s)) {
                continue;   // still being drawn, or Hush's Hold: it holds still
            }
            if (on == null) {
                on = AlcStrokeRecorder.onCanvas();
            }
            float life = hushValue(s, "life.wear", now);
            if (life <= 0) {
                continue;   // a wire took it to 0: it doesn't wear just now
            }
            s.wearAge = AlcErodeMath.step(s.wearAge, dtMs, bar, life);
            if (kick) {
                s.wearAge = AlcErodeMath.chip(s.wearAge, hushValue(s, "life.chip", now));
            }
            if (s.wearAge >= 1) {
                if (drawing != null) {
                    continue;   // it leaves between strokes, so Undo stays in step
                }
                if (gone == null) {
                    gone = new IdentityHashMap<AlcShape, Boolean>();
                }
                for (AlcShape a : s.shapes) {
                    if (a != null) {
                        gone.put(a, Boolean.TRUE);   // the whole stroke at once (its Ghosts follow)
                    }
                }
                continue;
            }
            float thin = hushValue(s, "life.thin", now), crumble = hushValue(s, "life.crumble", now);
            for (int i = 0; i < s.shapes.length; i++) {
                AlcShape a = s.shapes[i];
                if (a == null || !on.containsKey(a) || !a.hasPath()) {
                    s.wear[i] = null;
                    continue;
                }
                AlcWear w = s.wear[i];
                if (w == null || w.shape != a) {
                    w = s.wear[i] = new AlcWear(a, s.seed * 31 + i, now);
                }
                w.follow(now);   // the layout (a Live wire, Flow) reshaped it: wear that
                w.age = s.wearAge;
                float f = w.fade();
                AlcTint.wear(a, f);
                redraw |= f < 1f;
                // a breathing stroke is reshaped from its rest every move: it only fades
                if (s.rest == null && rebuilds < WEAR_REBUILDS && w.due(now)) {
                    rebuilds++;
                    w.build(thin, crumble);
                    redraw = true;
                }
            }
        }
        if (gone != null) {
            AlcLayerLimit.removeShapes(gone);
        } else if (redraw) {
            canvas.requestRedraw();
        }
    }

    // ---------------------------------------------------------------- Ghosts (Life)

    /** the music, smoothed, and the ghosts' maths (shared with the Chromatic Aberration affect) */
    private final AlcGhosts ghostMaths = new AlcGhosts();
    /** the strokes with ghosts, and every copy (not walls, not strokes of their own) */
    private final List<Stroke> ghosted = new ArrayList<Stroke>();
    private final IdentityHashMap<AlcShape, Boolean> ghostSet = new IdentityHashMap<AlcShape, Boolean>();

    /** a frame: each Ghosts stroke's copies follow its shapes, pulled apart with the music; a gone shape takes its copies */
    private void stepGhosts(float dt, long now) {
        if (ghosted.isEmpty()) {
            return;
        }
        ghostMaths.hear(dt, audio.getLevel(), audio.getSnareCount(), audio.getPitchConfidence(), audio.getPitchNormalized());
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        IdentityHashMap<AlcShape, Boolean> gone = new IdentityHashMap<AlcShape, Boolean>();
        boolean redraw = false;
        for (Iterator<Stroke> it = ghosted.iterator(); it.hasNext();) {
            Stroke s = it.next();
            boolean any = false;
            float d = 0, ox = 0, oy = 0, fringe = 0;
            Color[] cs = null;
            int key = 0;
            boolean hold = held(s), moved = false;
            if (!hold) {
                s.gAngle = AlcGhosts.turn(s.gAngle, dt, hushValue(s, "life.turn", now));
                d = ghostMaths.distance(Math.max(0, hushValue(s, "life.split", now)), Math.max(0, hushValue(s, "life.snap", now)));
                ox = (float) Math.cos(s.gAngle) * d;
                oy = (float) Math.sin(s.gAngle) * d;
                fringe = Math.max(5, hushValue(s, "life.fringe", now));
                cs = ghostMaths.colours(s.recipe.ghostPitch);
                key = cs[0].getRGB() * 31 + Math.round(fringe);
                // a quarter of a pixel's move or less, the same colours: the copies rest
                moved = s.gD < 0 || Math.abs(d - s.gD) > 0.25f || Math.abs(s.gAngle - s.gAngleShown) * d > 0.25f || key != s.gKey;
            }
            for (int i = 0; i < s.shapes.length; i++) {
                AlcShape src = s.shapes[i];
                boolean there = src != null && on.containsKey(src);
                AlcShape ga = s.ghostA[i], gb = s.ghostB[i];
                if (!there) {
                    // undone (the copies went with it, in its stroke), dissolved or cut: the copies go too.
                    // The copies are kept, so a Redo that brings the shape back brings them back
                    if (ga != null && on.containsKey(ga)) {
                        gone.put(ga, Boolean.TRUE);
                        any = true;
                    }
                    if (gb != null && on.containsKey(gb)) {
                        gone.put(gb, Boolean.TRUE);
                        any = true;
                    }
                    if (src == null && ga != null) {
                        ghostSet.remove(ga);
                        ghostSet.remove(gb);
                        s.ghostA[i] = s.ghostB[i] = null;
                    }
                    continue;
                }
                any = true;
                if (ga == null || !on.containsKey(ga) || !on.containsKey(gb)) {
                    if (s == drawing || hold) {
                        continue;
                    }
                    int idx = canvas.shapes.indexOf(src);
                    if (idx < 0) {
                        continue;   // not committed yet: next frame
                    }
                    if (ga != null) {
                        gone.put(ga, Boolean.TRUE);   // one of a pair left: start again
                        gone.put(gb, Boolean.TRUE);
                        ghostSet.remove(ga);
                        ghostSet.remove(gb);
                    }
                    ga = src.customClone(new GeneralPath(src.getPath()));
                    gb = src.customClone(new GeneralPath(src.getPath()));
                    ga.setAlpha(0);
                    gb.setAlpha(0);
                    canvas.addWithShape(idx, gb);
                    canvas.addWithShape(idx, ga);   // under their shape, in its stroke
                    s.ghostA[i] = ga;
                    s.ghostB[i] = gb;
                    ghostSet.put(ga, Boolean.TRUE);
                    ghostSet.put(gb, Boolean.TRUE);
                    s.ghostFrom[i] = null;
                }
                AlcShape a = s.ghostA[i], b = s.ghostB[i];
                int alpha = hold ? -1 : AlcGhosts.alpha(src.getAlpha(), fringe);
                if (hold || (!moved && s.ghostFrom[i] == src.getPath() && a.getAlpha() == alpha)) {
                    continue;
                }
                GeneralPath from = src.getPath();
                GeneralPath pa = new GeneralPath(from), pb = new GeneralPath(from);
                pa.transform(AffineTransform.getTranslateInstance(ox, oy));
                pb.transform(AffineTransform.getTranslateInstance(-ox, -oy));
                a.setPath(pa);
                b.setPath(pb);
                a.setColor(cs[0]);
                b.setColor(cs[1]);
                a.setAlpha(alpha);
                b.setAlpha(alpha);
                a.setLineWidth(src.getLineWidth());
                b.setLineWidth(src.getLineWidth());
                if (a.getStyle() != src.getStyle()) {
                    a.setStyle(src.getStyle());
                    b.setStyle(src.getStyle());
                }
                s.ghostFrom[i] = from;
                redraw = true;
            }
            if (!hold) {
                if (moved) {
                    s.gD = d;
                    s.gAngleShown = s.gAngle;
                    s.gKey = key;
                }
            }
            if (!any && s != drawing && !undone.has(s)) {
                it.remove();   // gone for good (a Redo can't bring it back): so are its copies
            }
        }
        if (!gone.isEmpty()) {
            AlcLayerLimit.removeShapes(gone);   // keeping Undo in step
        } else if (redraw) {
            canvas.requestRedraw();
        }
    }

    // ---------------------------------------------------------------- Age colour (Life)

    private final long[] ageBeat = {Long.MAX_VALUE}, ageBar = {Long.MAX_VALUE};

    /** a stroke of an Age brush was drawn: the brush's older strokes age a step */
    private void aged(Stroke s) {
        for (Stroke t : live) {
            if (t != s && t.recipe.name.equals(s.recipe.name) && AlcRecipe.ages(t.recipe)) {
                t.age += 1;
            }
        }
    }

    /** a frame: with a Clock the strokes also age on the beat or bar; then each shows its age */
    private void stepAge(long now) {
        AlcAudioClock clock = AlcAudioClock.get();
        boolean beat = clock.ticked(3, ageBeat), bar = clock.ticked(1, ageBar);
        boolean redraw = false;
        for (Stroke s : live) {
            AlcRecipe r = s.recipe;
            if (s == drawing || !AlcRecipe.ages(r)) {
                continue;
            }
            if ("beat".equals(r.ageClock) && beat || "bar".equals(r.ageClock) && bar) {
                s.age += 1;
            }
            float mix = AlcRecipe.ageMix(s.age, AlcRecipe.trailCount(hushValue(s, "life.trail", now)));
            if (AlcRecipe.trailCount(hushValue(s, "life.trail", now)) == 0) {
                mix = 0;
            }
            float alpha = 1f - hushValue(s, "life.agefade", now) / 100f * mix;
            int key = Math.round(mix * 255) * 256 + Math.round(alpha * 255);
            if (key == s.ageKey && !s.ageFresh) {
                continue;
            }
            boolean wheel = "wheel".equals(r.agePath);
            for (AlcShape a : s.shapes) {
                if (a != null) {
                    AlcTint.age(a, mix > 0 ? s.c2 : null, mix, wheel, alpha);
                }
            }
            s.ageKey = key;
            s.ageFresh = false;
            redraw = true;
        }
        if (redraw) {
            canvas.requestRedraw();
        }
    }

    /** a frame: strokes over their brush's Keep dissolve */
    private void stepKeep(long now) {
        AlcAudioClock clock = AlcAudioClock.get();
        boolean beat = clock.ticked(3, keepBeat), bar = clock.ticked(1, keepBar);
        Map<AlcShape, Boolean> spent = new IdentityHashMap<AlcShape, Boolean>();
        for (Stroke s : live) {
            if (s != drawing && s.run != null && s.run.spent()) {   // smoke that has blown away
                for (AlcShape a : s.shapes) {
                    if (a != null) {
                        spent.put(a, Boolean.TRUE);
                    }
                }
            }
        }
        if (!spent.isEmpty()) {
            AlcLayerLimit.removeShapes(spent);
        }
        if (keeper.size() == 0) {
            return;
        }
        Map<AlcShape, Boolean> gone = keeper.step(now, beat, bar, drawing != null, AlcStrokeRecorder.onCanvas());
        if (!gone.isEmpty()) {
            AlcLayerLimit.removeShapes(gone);
        } else if (keeper.changed()) {
            canvas.requestRedraw();
        }
    }

    private void park(List<Stroke> ss) {
        for (Stroke s : ss) {
            if (s.first() != null && s != drawing) {
                undone.keep(s);
            }
        }
    }

    // ---------------------------------------------------------------- UI

    private void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);
        // saved in presets, scenes and songs as "Recipe"; shown as "Brush"
        recipeBox = new AlcSubComboBox("Recipe");
        recipeBox.setLabel("Brush");
        recipeBox.setToolTipText("Which Brush Lab brush to draw with: a dozen come built in (Straw, Shoal, Crepe, Wet Ink and Broad Fill paint wide); make your own in the Brush Lab window (Edit...)");
        fillRecipeList();
        recipeBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (!fillingList) {
                    Object o = recipeBox.getComboBox().getSelectedItem();
                    if (o != null) {
                        AlcRecipes.setCurrent(o.toString());
                    }
                }
            }
        });
        subToolBarSection.add(recipeBox);
        variationBox = new AlcSubComboBox("Variation");
        variationBox.setToolTipText("Which version of this brush to draw with: Base, or one of the variations made in the Brush Lab "
                + "(Songs, Scenes, presets and MIDI pads can switch it too)");
        variationBox.addItem("Base");
        variationBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (!syncing && !fillingList) {
                    Object o = variationBox.getComboBox().getSelectedItem();
                    AlcRecipes.setVariation(o == null || "Base".equals(o) ? "" : o.toString());
                }
            }
        });
        variationBox.putClientProperty(AlcToolBarSubSection.DASHBOARD, Boolean.TRUE);
        subToolBarSection.add(variationBox);
        final AlcSubSlider si = new AlcSubSlider("Size", 10, 300, sizePct);
        sizeSlider = si;
        si.setToolTipText("Scales the whole brush: widths, sizes, gaps, spacing, waves (new strokes; percent)");
        subToolBarSection.add(si);
        final AlcSubSlider re = new AlcSubSlider("Reaction", 0, 200, reaction);
        re.setToolTipText("How strongly the Live wires move strokes with the music (all strokes). 0: still; 200: double");
        subToolBarSection.add(re);
        ChangeListener l = new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                sizePct = si.getValue();
                reaction = re.getValue();
            }
        };
        si.addChangeListener(l);
        re.addChangeListener(l);
        reactionSlider = re;
        for (int i = 0; i < pinSliders.length; i++) {
            if (i == 4) {
                morePins = new AlcSubToggleButton("More pins", null);
                morePins.setToolTipText("Show this brush's pins 5 to 8");
                morePins.addActionListener(new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        showPins();
                    }
                });
                subToolBarSection.add(morePins);
            }
            final int n = i;
            final AlcSubSwatch sw = new AlcSubSwatch("Pin " + (i + 1) + " colour", Color.WHITE);
            sw.onPick(new Runnable() {

                public void run() {
                    pickPin(n);
                }
            });
            pinSwatches[i] = sw;
            sw.putClientProperty(AlcToolBarSubSection.DASHBOARD, Boolean.TRUE);
            sw.setVisible(false);
            subToolBarSection.add(sw);
            final AlcSubSlider ps = new AlcSubSlider("Pin " + (i + 1), 0, 100, 0);
            ps.setToolTipText("A setting this brush pinned to the toolbar (pin settings in the Brush Lab: right-click > Pin to the toolbar). "
                    + "It changes the strokes you draw next");
            ps.addChangeListener(new ChangeListener() {

                public void stateChanged(ChangeEvent e) {
                    if (!syncing && pinGraph != null) {
                        AlcGraph.Node p = pinGraph.pin(n + 1);
                        if (p != null) {
                            nodePins.set(p.id, ps.getValue() / (AlcNodes.PIN.equals(p.type) ? 50f : 100f));
                            nodePinTip(n);
                        }
                        return;
                    }
                    if (syncing || n >= pinKeys.size()) {
                        return;
                    }
                    String k = pinKeys.get(n);
                    AlcRecipe.Range g = AlcRecipe.range(k);
                    if (g != null) {
                        pinLive.put(k, AlcLab.fromPin(g, ps.getValue()));
                        pinTip(n);
                    }
                }
            });
            pinSliders[i] = ps;
            ps.putClientProperty(AlcToolBarSubSection.DASHBOARD, Boolean.TRUE);
            subToolBarSection.add(ps);
        }
        // the Dashboard of a brush with no pins (shown only in the Properties panel)
        // (a set width so it wraps onto as many lines as it needs, never cut off)
        noPins = new javax.swing.JLabel(NO_PINS);
        noPins.setFont(FONT_SMALL);
        noPins.setForeground(AlcTheme.textDim());
        noPins.putClientProperty(AlcToolBarSubSection.DASHBOARD, Boolean.TRUE);
        noPins.setVisible(false);
        subToolBarSection.add(noPins);
        subToolBarSection.onPlacement(new Runnable() {

            public void run() {
                showPins();
            }
        });
        final AlcSubComboBox fi = new AlcSubComboBox("Fill");
        fillBox = fi;
        for (String f : FILLS) {
            fi.addItem(f);
        }
        fi.getComboBox().setSelectedIndex(fillMode);
        fi.setToolTipText(FILL_TIP);
        fi.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (!syncingFill) {
                    fillMode = Math.max(0, fi.getComboBox().getSelectedIndex());
                }
            }
        });
        subToolBarSection.add(fi);
        syncFill();
        final AlcSubSlider an = new AlcSubSlider("Fill angle", 0, 180, fillAngle);
        an.setToolTipText("Fills: the direction marks are laid in rows, and gradients run (degrees; 0 = left to right)");
        subToolBarSection.add(an);
        final AlcSubSlider ro = new AlcSubSlider("Rows", 4, 120, rowGap);
        ro.setToolTipText("Fills: how far apart the rows of lines, dots and stamps are (px)");
        subToolBarSection.add(ro);
        final AlcSubSlider ga = new AlcSubSlider("Gap", 0, 20, gapPx);
        ga.setToolTipText("Tap fills: openings in your lines up to about twice this wide still count as closed (px)");
        subToolBarSection.add(ga);
        final AlcSubToggleButton ou = new AlcSubToggleButton("Outline", null);
        ou.setSelected(outline);
        outlineButton = ou;
        ou.setToolTipText("Loop fills: also draw the brush along the loop's edge (off: a clean edge)");
        ou.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                outline = ou.isSelected();
            }
        });
        subToolBarSection.add(ou);
        final AlcSubSlider st = new AlcSubSlider("Steps", 6, 32, steps);
        st.setToolTipText("Colour steps in gradients: marks' colours, bands of three or more colours, fills (new strokes)");
        subToolBarSection.add(st);
        ChangeListener fl = new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                fillAngle = an.getValue();
                rowGap = ro.getValue();
                gapPx = ga.getValue();
                steps = st.getValue();
            }
        };
        angleSlider = an;
        rowsSlider = ro;
        gapSlider = ga;
        stepsSlider = st;
        an.addChangeListener(fl);
        ro.addChangeListener(fl);
        ga.addChangeListener(fl);
        st.addChangeListener(fl);
        AlcSubButton edit = new AlcSubButton("Edit...", null);
        edit.setToolTipText("Open the Brush Lab window: change this brush or make your own (also in the Session menu)");
        edit.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                AlcBrushLabWindow.open();
            }
        });
        subToolBarSection.add(edit);
        syncToolbar();
    }

    private static final String NO_PINS = "<html><body style='width:140px'>No pins yet. In the Brush Lab, right-click a setting's name &gt; Pin to the toolbar</body></html>";
    private static final String NO_NODE_PINS = "<html><body style='width:140px'>No pins yet. In the Brush Lab, put a Pin node on a wire</body></html>";

    /** a colour pin with something plugged in: its slider says how much the swatch takes over */
    private boolean takesOver(AlcGraph.Node p) {
        return AlcNodes.CPIN.equals(p.type) && pinGraph.into(p.id, "a") != null;
    }

    /** the swatch in place n (0 the first) was picked */
    private void pickPin(int n) {
        AlcGraph.Node p = syncing || pinGraph == null ? null : pinGraph.pin(n + 1);
        if (p != null) {
            nodePins.setColour(p.id, pinSwatches[n].getColour());
            if (takesOver(p) && pinSliders[n].getValue() == 0) {
                pinSliders[n].setValue(100);   // a colour was picked: show it
            }
        }
    }

    private void nodePinTip(int i) {
        AlcGraph.Node p = pinGraph.pin(i + 1);
        String how = pinGraph.choice(p, "affects");
        String who = "all".equals(how) ? "It moves every stroke of this brush" : "drawn".equals(how) ? "Turn it while you draw, and the line changes from there on" : "It changes the strokes you draw next";
        String name = pinGraph.pinName(p);
        pinSwatches[i].setToolTipText(name + ". " + who);
        pinSliders[i].setToolTipText(AlcNodes.PIN.equals(p.type) ? name + ": " + pinSliders[i].getValue() * 2 + "% (the middle, 100%, is straight through). " + who
                : "How much of the " + name + " swatch takes over from the brush's own colour: " + pinSliders[i].getValue() + "%. " + who);
    }

    /** the toolbar's pins for a node brush: each in its own place, 1 to 8 */
    private void syncNodePins(AlcRecipe r) {
        pinGraph = r.graph;
        pinKeys = new ArrayList<String>();
        pinLive.clear();
        AlcGraphPins pins = nodePins = r.pinsNow();
        for (int i = 0; i < pinSliders.length; i++) {
            AlcGraph.Node p = pinGraph.pin(i + 1);
            if (p == null) {
                pinSliders[i].setLabel("Pin " + (i + 1));
                continue;
            }
            boolean signal = AlcNodes.PIN.equals(p.type);
            pinSliders[i].setLabel(signal ? pinGraph.pinName(p) : "Take over");
            pinSliders[i].setValue(Math.max(0, Math.min(100, Math.round(pins.value(p.id, pinGraph.num(p, "v")) * (signal ? 50 : 100)))));
            if (!signal) {
                pinSwatches[i].setLabel(pinGraph.pinName(p));
                pinSwatches[i].show(pins.colour(p.id, pinGraph.colour(p, "c")));
            }
            nodePinTip(i);
        }
    }

    /** A new stroke's recipe with the pins moved by hand */
    private AlcRecipe withPins(AlcRecipe r) {
        if (r == null || r.graph != null) {
            return r;   // a node brush's strokes read its pins themselves
        }
        for (Map.Entry<String, Float> e : pinLive.entrySet()) {
            if (r.isSetting(e.getKey())) {
                r.set(e.getKey(), e.getValue());
            }
        }
        return r;
    }

    /** A pin's name on the toolbar: the setting's, with its layer when the brush has more than one */
    private static String pinLabel(AlcRecipe r, String key) {
        AlcRecipe.Range g = AlcRecipe.range(key);
        String n = g == null ? key : g.label;
        return key.startsWith("L") && r.layers.length > 1 ? key.substring(0, key.indexOf('.')) + " " + n : n;
    }

    private void pinTip(int i) {
        if (i < pinKeys.size()) {
            String k = pinKeys.get(i);
            AlcRecipe.Range g = AlcRecipe.range(k);
            if (g != null) {
                pinSliders[i].setToolTipText(pinSliders[i].getLabel() + ": " + num(AlcLab.fromPin(g, pinSliders[i].getValue()))
                        + " (pinned in the Brush Lab; changes the strokes you draw next)");
            }
        }
    }

    private static String num(float v) {
        return v == Math.rint(v) ? Integer.toString((int) v) : String.format(java.util.Locale.ROOT, "%.2f", v);
    }

    /** the toolbar values a brush or variation replaced, as they were before it (key: TOOLBAR_KEYS) */
    private final Map<String, Integer> toolbarBefore = new HashMap<String, Integer>();
    private Map<String, Float> shownToolbar = new HashMap<String, Float>();

    private AlcSubSlider toolbarSlider(String k) {
        return "size".equals(k) ? sizeSlider : "reaction".equals(k) ? reactionSlider : "steps".equals(k) ? stepsSlider
                : "angle".equals(k) ? angleSlider : "rows".equals(k) ? rowsSlider : "gap".equals(k) ? gapSlider : null;
    }

    private int toolbarValue(String k) {
        AlcSubSlider sl = toolbarSlider(k);
        return sl != null ? sl.getValue() : "outline".equals(k) && outline ? 1 : 0;
    }

    private void setToolbarValue(String k, int val) {
        AlcSubSlider sl = toolbarSlider(k);
        if (sl != null) {
            sl.setValue(val);
        } else if ("outline".equals(k)) {
            outline = val != 0;
            outlineButton.setSelected(outline);
        }
    }

    /** On the toolbar: pins 1-4 always (as many as the brush has), 5-8 while More pins is on. On the Dashboard: all */
    private void showPins() {
        int n = pinKeys.size();
        boolean panel = subToolBarSection.isInPanel();
        if (pinGraph != null) {
            n = 0;
            for (int i = 0; i < pinSliders.length; i++) {
                AlcGraph.Node p = pinGraph.pin(i + 1);
                boolean on = p != null && (n++ < 4 || panel || morePins.isSelected()), colour = p != null && AlcNodes.CPIN.equals(p.type);
                pinSwatches[i].setUsed(colour);
                pinSwatches[i].setVisible(on && colour);
                pinSliders[i].setVisible(on && (!colour || takesOver(p)));
            }
        } else {
            for (int i = 0; i < pinSliders.length; i++) {
                pinSwatches[i].setUsed(false);
                pinSwatches[i].setVisible(false);
                pinSliders[i].setVisible(i < n && (i < 4 || panel || morePins.isSelected()));
            }
        }
        noPins.setText(pinGraph != null ? NO_NODE_PINS : NO_PINS);
        morePins.setVisible(n > 4 && !panel);
        noPins.setVisible(n == 0 && panel);
        subToolBarSection.refit();
    }

    /**
     * The toolbar for the brush and variation in use: the Variation list, the pins' names and values,
     * and the toolbar values the brush keeps. A new brush or variation puts moved pins back; anything
     * else (an edit in the Lab, another brush saved) keeps them.
     */
    private void syncToolbar() {
        if (variationBox == null) {
            return;
        }
        syncing = true;
        try {
            String cur = AlcRecipes.current(), v = AlcRecipes.variation();
            AlcRecipe r = AlcRecipes.forDrawing();
            boolean fresh = !(cur + "\n" + v).equals(syncedFor);
            syncedFor = cur + "\n" + v;
            List<String> names = AlcRecipes.variationNames(cur);
            javax.swing.JComboBox box = variationBox.getComboBox();
            boolean same = box.getItemCount() == names.size() + 1;
            for (int i = 0; same && i < names.size(); i++) {
                same = names.get(i).equals(box.getItemAt(i + 1));
            }
            if (!same) {
                variationBox.removeAllItems();
                variationBox.addItem("Base");
                for (String n : names) {
                    variationBox.addItem(n);
                }
            }
            box.setSelectedItem(v.length() == 0 ? "Base" : v);
            variationBox.setVisible(!names.isEmpty());
            if (r.graph == null && pinGraph != null) {
                pinGraph = null;
                for (AlcSubSlider p : pinSliders) {
                    p.setToolTipText("A setting this brush pinned to the toolbar (pin settings in the Brush Lab: right-click > Pin to the toolbar)");
                }
            }
            if (fresh || !pinKeys.equals(r.pins)) {
                pinLive.keySet().retainAll(fresh ? java.util.Collections.<String>emptySet() : r.pins);
            }
            pinKeys = new ArrayList<String>(r.pins);
            for (int i = 0; i < pinSliders.length; i++) {
                if (i < pinKeys.size()) {
                    String k = pinKeys.get(i);
                    pinSliders[i].setLabel(pinLabel(r, k));
                    Float moved = pinLive.get(k);
                    pinSliders[i].setValue(AlcLab.toPin(AlcRecipe.range(k), moved != null ? moved : r.get(k)));
                    pinTip(i);
                } else {
                    pinSliders[i].setLabel("Pin " + (i + 1));
                }
            }
            if (r.graph != null) {
                syncNodePins(r);
            }
            if (fresh || !r.toolbar.equals(shownToolbar)) {   // (or they were changed in the Lab)
                shownToolbar = new HashMap<String, Float>(r.toolbar);
                // the brush's toolbar values go on; a value the last brush or variation set and this one
                // doesn't goes back to what it was before (so Base looks like Base)
                for (String k : AlcRecipe.TOOLBAR_KEYS) {
                    Float want = r.toolbar.get(k);
                    if (want != null) {
                        if (!toolbarBefore.containsKey(k)) {
                            toolbarBefore.put(k, toolbarValue(k));
                        }
                        setToolbarValue(k, Math.round(want));
                    } else if (toolbarBefore.containsKey(k)) {
                        setToolbarValue(k, toolbarBefore.remove(k));
                    }
                }
            }
        } finally {
            syncing = false;
        }
        showPins();
    }

    private void fillRecipeList() {
        if (recipeBox == null) {
            return;
        }
        fillingList = true;
        try {
            List<String> names = AlcRecipes.names();
            boolean same = recipeBox.getComboBox().getItemCount() == names.size();
            for (int i = 0; same && i < names.size(); i++) {
                same = names.get(i).equals(recipeBox.getComboBox().getItemAt(i));
            }
            if (!same) {
                recipeBox.removeAllItems();
                for (String n : names) {
                    recipeBox.addItem(n);
                }
            }
            recipeBox.getComboBox().setSelectedItem(AlcRecipes.current());
        } finally {
            fillingList = false;
        }
        syncFill();
        syncToolbar();
    }

    private static final String FILL_TIP = "Off: strokes. Loop: draw round an area and it fills when you lift the pen (an open line closes straight). "
            + "Tap: tap inside lines already on the canvas (any brush) to fill the area they enclose";

    /**
     * The toolbar's Fill shows what the next stroke does: a recipe with its own Fill shows that,
     * locked (change it on the Brush Lab window's Path page); otherwise your toolbar choice
     */
    private void syncFill() {
        if (fillBox == null) {
            return;
        }
        AlcRecipe r = withPins(AlcRecipes.forDrawing());
        boolean nodes = r != null && r.graph != null;
        String f = r == null ? "" : r.fill;
        if ((nodes ? "nodes" : f).equals(shownFill)) {
            return;
        }
        shownFill = nodes ? "nodes" : f;
        syncFillSliders(nodes);
        if (nodes) {
            fillBox.setEnabled(false);
            fillBox.getComboBox().setEnabled(false);
            fillBox.setToolTipText(NODES_FILL);
            return;
        }
        syncingFill = true;
        try {
            int own = f.length() > 0 ? Math.max(0, AlcRecipe.indexOf(AlcRecipe.FILLS, f)) : -1;
            fillBox.getComboBox().setSelectedIndex(own >= 0 ? own : fillMode);
            fillBox.setEnabled(own < 0);
            fillBox.getComboBox().setEnabled(own < 0);
            fillBox.setToolTipText(own >= 0 ? "This brush sets its own Fill (" + FILLS[own] + "): change it on the Brush Lab window's Path page, "
                    + "or set it to (toolbar) there to choose here. " + FILL_TIP : FILL_TIP);
        } finally {
            syncingFill = false;
        }
    }

    private static final String NODES_FILL = "Node brushes have their own: choose Close the loop or Tap to fill on the Pen path node, and fill it with Shape, Fill lines, Points in an area, Cells or Contours";
    /** the fill settings' own tips, while a node brush has them switched off */
    private final Map<javax.swing.JComponent, String> fillTips = new HashMap<javax.swing.JComponent, String>();

    /** Fill angle, Rows, Gap and Outline are for list brushes: greyed out for one made of nodes */
    private void syncFillSliders(boolean nodes) {
        for (javax.swing.JComponent c : new javax.swing.JComponent[]{angleSlider, rowsSlider, gapSlider, outlineButton}) {
            if (c == null || nodes == fillTips.containsKey(c)) {
                continue;
            }
            c.setEnabled(!nodes);
            if (nodes) {
                fillTips.put(c, c.getToolTipText());
                c.setToolTipText(NODES_FILL);
            } else {
                c.setToolTipText(fillTips.remove(c));
            }
        }
    }

    // ---------------------------------------------------------------- drawing

    /** 0.2-1 (a mouse: 1), or -1 while a pen that has just touched down hasn't reported its pressure yet */
    private float pressure() {
        return penPressure.next(canvas);
    }
    private final AlcStrokePressure penPressure = new AlcStrokePressure();

    /** The stroke's first points, laid before the pen reported, take its first real pressure */
    private static void fillWaiting(Stroke s, float p) {
        for (int i = 0; i < s.n; i++) {
            if (s.ps[i] < 0) {
                s.ps[i] = p;
                s.raw[i] = Math.max(s.raw[i], (float) Math.sqrt(p));
            }
        }
        s.waiting = false;
    }

    private float tilt() {
        Point2D.Float t = canvas.getPenTilt();
        return t == null ? 0 : (float) Math.min(1, Math.hypot(t.x, t.y));
    }

    @Override
    public void mousePressed(MouseEvent e) {
        AlcRecipe r = withPins(AlcRecipes.forDrawing());
        if (r == null) {
            return;
        }
        AlcRecipe asDrawn = r;
        r = r.withBrush();
        String pen = r.graph == null ? null : r.graph.fill();
        int fill = r.graph != null ? pen == null ? OFF : AlcNodes.TAP.equals(pen) ? TAP : LOOP : r.fill.length() > 0 ? Math.max(0, AlcRecipe.indexOf(AlcRecipe.FILLS, r.fill)) : fillMode;
        AlcLiving.recipe(asDrawn, fill == TAP);
        Area tapped = null;
        if (fill == TAP) {
            if (inPreview() && canvas.shapes.isEmpty()) {
                fill = LOOP;    // a picture of the brush has nothing to tap in: what it draws shows how it fills
            } else {
                tapped = tapRegion(e.getX(), e.getY(), r.graph != null ? r.graph.gap() : gapPx);
                if (tapped == null) {
                    return;     // on a line, or nothing encloses the tap
                }
            }
        }
        if (keeps(r)) {
            keepBefore = new IdentityHashMap<AlcShape, Boolean>();
            for (AlcShape a : canvas.shapes) {
                keepBefore.put(a, Boolean.TRUE);
            }
        }
        Stroke s = new Stroke(r, fill);
        s.region = tapped;
        if (s.ink != null) {
            s.ink.region = tapped;
            s.ink.tapped = tapped != null;
        }
        drawing = s;
        live.add(s);
        if (s.ghostA != null) {
            ghosted.add(s);
        }
        penPressure.start();
        float p = pressure();
        s.waiting = p < 0;
        s.add(e.getX(), e.getY(), p, tilt(), AlcTime.ms());
        stirT = -1;
        stir(s, e.getX(), e.getY(), AlcTime.ms());
        penRipple(s, e.getX(), e.getY(), 40, p, AlcTime.ms());   // the pen lands: a drop in the water
        if (s.waiting) {
            return;   // a tablet pen reports its pressure a moment after it touches down: draw then
        }
        layout(s, AlcTime.ms());
        canvas.redraw();
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        Stroke s = drawing;
        if (s == null || s.fill == TAP) {
            return;
        }
        float lx = s.xs[s.n - 1], ly = s.ys[s.n - 1], lp = s.ps[s.n - 1];
        double d = Math.hypot(e.getX() - lx, e.getY() - ly);
        if (d < STEP) {
            return;
        }
        long now = AlcTime.ms();
        float p = pressure(), tl = tilt();
        if (s.waiting && p >= 0) {
            fillWaiting(s, p);
            lp = p;
        }
        int k = (int) (d / STEP);
        for (int i = 1; i <= k; i++) {
            float f = (float) (i * STEP / d);
            s.add(lx + (e.getX() - lx) * f, ly + (e.getY() - ly) * f, s.waiting ? -1f : lp + (p - lp) * f, tl, now);
        }
        stir(s, e.getX(), e.getY(), now);
        penRipple(s, e.getX(), e.getY(), (float) d, p, now);
        if (s.waiting) {
            return;   // the pen still hasn't reported: these points are drawn once it does
        }
        if (!AlcLabPace.due(now, s.laidAt, s.layoutNs)) {
            return;   // a heavy brush: the stroke catches up a few times a second (and fully when the pen lifts)
        }
        layout(s, now);
        canvas.redraw();
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        Stroke s = drawing;
        if (s == null) {
            return;
        }
        drawing = null;
        if (s.waiting) {
            fillWaiting(s, penPressure.settle(-1f));   // a quick tap: the pen never reported
        }
        s.feel();
        if (s.fill == LOOP) {
            s.region = AlcAreaFill.loop(s.xs, s.ys, s.n, MIN_LOOP);
            if (s.ink != null) {
                s.ink.region = s.region;
            }
        }
        startFlow(s);
        layout(s, AlcTime.ms());
        if (s.fill == LOOP && s.region != null && s.run == null) {
            // the line drawn so far was the outline: gone (Outline off) or on top of the fill
            int base = s.recipe.layers.length * s.slots;
            for (int i = 0; i < base; i++) {
                AlcShape a = s.shapes[i];
                if (a != null) {
                    canvas.createShapes.remove(a);
                    if (s.edge) {
                        canvas.createShapes.add(a);
                    } else {
                        s.shapes[i] = null;
                    }
                }
            }
        }
        // the affects run on a redraw: let them see what the lift made (a fill, a sketch filled in) before it is
        // committed, as the other brushes do - committed first, Mirror and the rest never saw it
        canvas.redraw();
        canvas.commitShapes();
        canvas.redraw();
        if (keeps(s.recipe)) {
            kept(s, AlcTime.ms());
        }
        if (AlcRecipe.ages(s.recipe)) {
            aged(s);
        }
    }

    // ---------------------------------------------------------------- motion

    /**
     * The pen lifted: a stroke with a Flow starts drifting (AlcFlow). Its settings are read now, through
     * any pen wires; a Live wire on Strength keeps working as it flows. Fills don't flow (yet): a
     * flowing outline would leave its fill behind.
     */
    // ---------------------------------------------------------------- the canvas fluid

    /** the fluid shared by every Canvas fluid stroke (made when first wanted) */
    private AlcFluid fluid;
    /** the time of its last step; -1 while it sleeps */
    private double fluidMs = -1;
    /** the pen's last place and time, for the stir */
    private float stirX, stirY;
    private long stirT = -1;

    // ---------------------------------------------------------------- walls from shapes

    /** the wall map (Walls: Shapes), made when first wanted */
    private AlcWalls walls;
    /** what it was built from: the wall shapes (and where they are), the canvas, the quality */
    private long wallsSig = Long.MIN_VALUE;
    /** when it was last built (Kinseam's clock), for the walls' speed; -1: never */
    private long wallsBuiltAt = -1;
    /** Push, 0..2, for the shared map and fluid: the stroke being drawn's, else the newest flowing one's.
     *  Above 0, shapes moved by Live wires are walls too, and moving walls push */
    private float wallPush;

    /** the canvas edge is a wall */
    private static boolean edgeWalls(AlcRecipe r) {
        return "edge".equals(r.walls) || "both".equals(r.walls);
    }

    /** shapes already drawn are walls */
    private static boolean shapeWalls(AlcRecipe r) {
        return "shapes".equals(r.walls) || "both".equals(r.walls);
    }

    /** moved by Live wires (music, time, chance): not a wall. A wire to Pulse or Reach moves the fluid, not the stroke */
    private static boolean lively(Stroke s) {
        if (s.run != null) {
            return s.run.lives();
        }
        for (AlcRecipe.Wire w : s.recipe.wires) {
            if (w.live && !AlcLab.isPen(w.source) && !fluidOnly(w.target)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Keep the wall map up to date while any brush uses Walls: Shapes. The walls are every shape on
     * the canvas except Brush Lab strokes being drawn or flowing (and, at Push 0, those moved by
     * Live wires); the map is built again only when that set, or where any of them is (Motion
     * moving them, a Live wire pulsing them), or the canvas, or Settings > Canvas Fluid changes.
     * Built again a moment after the last build, it measures how fast the walls moved.
     */
    private void updateWalls() {
        long now = AlcTime.ms();
        boolean wanted = drawing != null && shapeWalls(drawing.recipe);
        float push = wanted ? drawing.value("flow.push", Math.max(0, drawing.n - 1), 0, 1, now) / 100f : 0;
        for (Stroke s : live) {
            if (s != drawing && s.flow != null && !s.flow.done && shapeWalls(s.recipe)) {
                if (!wanted || drawing == null || !shapeWalls(drawing.recipe)) {
                    push = s.flowParams.push;   // the newest flowing one (live is oldest first)
                }
                wanted = true;
            }
        }
        // Driftwood: floating pieces are walls in the fluid (moving ones, which shove the water)
        boolean shapesWanted = wanted, drifting = false, stillWanted = false;
        for (Stroke s : live) {
            if (floating(s)) {
                if (!drifting && !shapesWanted) {
                    push = s.flowParams.push;
                }
                drifting = true;
                stillWanted |= shapeWalls(s.recipe);
            }
        }
        wanted |= drifting;
        wallPush = Math.max(0, push);
        if (!inPreview()) {   // a private copy (Brush Cost) keeps its walls to itself
            AlcWalls.inUse = wanted;
        }
        if (!wanted) {
            return;
        }
        java.util.IdentityHashMap<AlcShape, Boolean> moving = new java.util.IdentityHashMap<AlcShape, Boolean>(ghostSet);   // ghosts are never walls
        for (Stroke s : live) {
            if (s == drawing || (s.flow != null && (!s.flow.done || s.rx != null)) || (wallPush <= 0 && lively(s))) {
                for (AlcShape a : s.shapes) {
                    if (a != null) {
                        moving.put(a, Boolean.TRUE);
                    }
                }
            }
        }
        java.util.IdentityHashMap<AlcShape, Boolean> pieces = new java.util.IdentityHashMap<AlcShape, Boolean>();
        // a floating piece is one wall: its outline (the one it bumps with), moved with it; one with
        // mirrored copies (Symmetry) keeps its layers
        List<Stroke> outlined = new ArrayList<Stroke>();
        java.util.IdentityHashMap<AlcShape, Boolean> byOutline = new java.util.IdentityHashMap<AlcShape, Boolean>();
        for (Stroke s : live) {
            if (floating(s)) {
                boolean one = s.drift != null && s.drift.outline() != null;
                for (AlcShape a : s.shapes) {
                    one &= a == null || a.wallPaths().size() <= 1;
                }
                if (one) {
                    outlined.add(s);
                }
                for (AlcShape a : s.shapes) {
                    if (a != null) {
                        pieces.put(a, Boolean.TRUE);
                        if (one) {
                            byOutline.put(a, Boolean.TRUE);
                        }
                    }
                }
            }
        }
        List<AlcShape> ws = new ArrayList<AlcShape>(), still = new ArrayList<AlcShape>(), base = new ArrayList<AlcShape>();
        long sig = 1469598103934665603L, stillSig = sig, baseSig = sig;
        for (List<AlcShape> list : java.util.Arrays.asList(canvas.shapes, canvas.createShapes)) {
            for (AlcShape a : list) {
                boolean piece = a != null && pieces.containsKey(a);
                if (a != null && (piece || (!moving.containsKey(a) && (shapesWanted || stillWanted)))) {
                    long one = 1469598103934665603L;
                    one = (one ^ System.identityHashCode(a)) * 1099511628211L;
                    // moved or reshaped (Motion, a Live wire): its count of changes, and Motion's carry
                    one = (one ^ a.changeCount()) * 1099511628211L;
                    one = (one ^ System.identityHashCode(a.getCarry())) * 1099511628211L;
                    if (piece || shapesWanted) {
                        if (!byOutline.containsKey(a)) {
                            ws.add(a);
                        }
                        if (!piece) {
                            base.add(a);   // the still part of the map: kept between builds
                            baseSig = (baseSig ^ one) * 1099511628211L;
                        }
                        sig = (sig ^ one) * 1099511628211L;
                    }
                    if (!piece && stillWanted) {
                        still.add(a);   // what floating pieces bounce off: the shapes that don't float
                        stillSig = (stillSig ^ one) * 1099511628211L;
                    }
                }
            }
        }
        int w = canvas.getWidth(), h = canvas.getHeight(), across = AlcFluid.across();
        updateStill(stillWanted ? still : null, (((stillSig * 31 + still.size()) * 31 + w) * 31 + h) * 31 + across, w, h, across);
        sig = ((((sig * 31 + ws.size()) * 31 + outlined.size()) * 31 + w) * 31 + h) * 31 + across;
        baseSig = baseSig * 31 + base.size();
        if (sig == wallsSig && walls != null) {
            if (walls.moving()) {
                walls.settle();   // nothing moved this frame: the walls are still again
                fluidWalls = -1;
            }
            return;
        }
        wallsSig = sig;
        boolean fresh = false;
        if (walls == null || walls.nx != across || walls.width() != Math.max(1, w) || walls.height() != Math.max(1, h)) {
            fresh = true;
            AlcWalls old = walls;
            walls = new AlcWalls(w, h, across);
            if (old != null) {
                walls.builds = old.builds;
            }
            if (!inPreview()) {
                AlcWalls.current = walls;
            }
        }
        // only what moves is drawn again: the still part is kept from the last build while it is unchanged
        java.util.IdentityHashMap<AlcShape, Boolean> inBase = new java.util.IdentityHashMap<AlcShape, Boolean>();
        for (AlcShape a : base) {
            inBase.put(a, Boolean.TRUE);
        }
        if (walls.beginOver(baseSig)) {
            for (AlcShape a : base) {
                wall(walls, a);
            }
            walls.keepBase();
        }
        for (AlcShape a : ws) {
            if (!inBase.containsKey(a)) {
                wall(walls, a);
            }
        }
        for (Stroke s : outlined) {
            AlcDrift.Body b = s.drift;
            java.awt.geom.AffineTransform t = b.move();
            float half = b.outlineHalf();
            if (b.carry != null && !b.carry.isIdentity()) {
                java.awt.geom.AffineTransform c = new java.awt.geom.AffineTransform(b.carry);
                c.concatenate(t);
                t = c;
                half *= (float) Math.sqrt(Math.abs(b.carry.getDeterminant()));
            }
            walls.fill(t.createTransformedShape(b.outline()), half);
        }
        // a build soon after the last: the walls moved since, and the map measures how fast
        long since = wallsBuiltAt < 0 ? -1 : now - wallsBuiltAt;
        if (!fresh && since > 0 && since < 100) {
            walls.end(since / 1000.0);
        } else {
            walls.end();
        }
        wallsBuiltAt = now;
        if (fluid != null) {
            fluidWalls = -1;   // the fluid takes the new map at its next step
        }
    }

    /** a shape into the wall map: filled, or as a wall line its width wide */
    private static void wall(AlcWalls w, AlcShape a) {
        for (java.awt.Shape p : a.wallPaths()) {
            if (a.isFilled()) {
                w.fill(p);
            } else {
                w.line(p, a.getLineWidth());
            }
        }
    }

    /** Driftwood: the walls floating pieces bounce off (the shapes that don't float); null: none */
    private AlcWalls stillWalls;
    private long stillSig = Long.MIN_VALUE;

    private void updateStill(List<AlcShape> ws, long sig, int w, int h, int across) {
        if (ws == null) {
            stillWalls = null;
            stillSig = Long.MIN_VALUE;
            return;
        }
        if (sig == stillSig && stillWalls != null) {
            return;
        }
        stillSig = sig;
        if (stillWalls == null || stillWalls.nx != across || stillWalls.width() != Math.max(1, w) || stillWalls.height() != Math.max(1, h)) {
            stillWalls = new AlcWalls(w, h, across);
        }
        stillWalls.begin();
        for (AlcShape a : ws) {
            for (java.awt.Shape p : a.wallPaths()) {
                if (a.isFilled()) {
                    stillWalls.fill(p);
                } else {
                    stillWalls.line(p, a.getLineWidth());
                }
            }
        }
        stillWalls.end();
    }

    /** a Driftwood stroke (floating or come to rest) */
    private static boolean drifts(Stroke s) {
        return s.flowParams != null && s.flowParams.source == AlcFlow.DRIFT;
    }

    /** a Flag stroke */
    private static boolean flags(Stroke s) {
        return s.flowParams != null && s.flowParams.source == AlcFlow.FLAG;
    }

    /** a Driftwood stroke still floating */
    private boolean floating(Stroke s) {
        return s != drawing && drifts(s) && s.flow != null && !s.flow.done;
    }

    /** Driftwood: the piece from the stroke's outline as it is drawn now (own place) */
    private static AlcDrift.Body makeDrift(Stroke s) {
        List<java.awt.Shape> out = new ArrayList<java.awt.Shape>();
        for (AlcShape a : s.shapes) {
            if (a == null || a.getPath() == null) {
                continue;
            }
            GeneralPath p = a.getPath();
            out.add(a.isFilled() ? p : new java.awt.BasicStroke(Math.max(1, a.getLineWidth()), java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND).createStrokedShape(p));
        }
        AlcFlow.Params p = s.flowParams;
        return AlcDrift.body(out, 40, 50, p.bounce);
    }

    /** a setting that moves only the canvas fluid (Pulse, Reach), never the stroke's own shape */
    /** a wire that doesn't move the stroke: Pulse and Reach move the fluid, Life's are read when the pen lifts */
    private static boolean fluidOnly(String key) {
        return AlcFlowCost.fluidOnly(key) || key != null && key.startsWith("life.");
    }

    /** some layer of it breathes the canvas fluid: Pulse set, or wired */
    private static boolean pulses(AlcRecipe r) {
        for (int li = 0; li < r.layers.length; li++) {
            String k = "L" + (li + 1) + ".pulse";
            if (r.get(k) != 0 || !r.wiresFor(k).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Pulse: every stroke on the canvas with Pulse breathes the fluid. Its layers' source maps
     * (AlcPulse), each times its Pulse now (with its wires) / 100 x AlcPulse.SPEED, add up to the
     * fluid's source; a map is made again only when the layer's shapes, the walls, the fluid or
     * Reach change. null when nothing pulses.
     */
    private float[] pulseSource(AlcFluid f, boolean withWalls, long now) {
        float[] sum = null;
        boolean[] solid = withWalls && walls != null && walls.nx == f.nx && walls.ny == f.ny ? walls.cells() : null;
        for (Stroke s : live) {
            if (s == drawing || !(s.run != null ? s.run.pulses() : pulses(s.recipe)) || s.first() == null) {
                continue;
            }
            int slots = s.run != null ? AlcGraphRun.SLOTS : s.slots, layers = s.run != null ? s.shapes.length / slots : s.recipe.layers.length;
            if (s.pulseMap == null || s.pulseMap.length != layers) {
                s.pulseMap = new float[layers][];
                s.pulseSig = new long[layers];
            }
            for (int li = 0; li < layers; li++) {
                String pre = "L" + (li + 1) + ".";
                float v = s.run != null ? s.run.pulse(li, false) : s.value(pre, "pulse", s.n / 2, 0, 0.5f, now);
                if (v == 0) {
                    continue;
                }
                float reach = s.run != null ? s.run.pulse(li, true) : s.value(pre, "reach", s.n / 2, 0, 0.5f, now);
                List<java.awt.Shape> parts = new ArrayList<java.awt.Shape>();
                long sig = 1469598103934665603L;
                int base = layers * slots;
                for (int k = 0; k < slots; k++) {
                    for (int idx : new int[]{li * slots + k, s.fill == OFF || s.run != null ? -1 : base + li * slots + k}) {
                        AlcShape a = idx < 0 || idx >= s.shapes.length ? null : s.shapes[idx];
                        if (a == null) {
                            continue;
                        }
                        sig = (sig ^ System.identityHashCode(a)) * 1099511628211L;
                        sig = (sig ^ a.changeCount()) * 1099511628211L;
                        for (java.awt.Shape p : a.wallPaths()) {
                            parts.add(a.isFilled() ? p : new java.awt.BasicStroke(Math.max(1, a.getLineWidth())).createStrokedShape(p));
                        }
                    }
                }
                sig = (((sig * 31 + f.nx) * 31 + f.ny) * 31 + Math.round(reach)) * 31 + (solid == null ? -1 : walls.builds);
                if (s.pulseMap[li] == null || s.pulseSig[li] != sig) {
                    s.pulseMap[li] = AlcPulse.map(parts, solid, f.nx, f.ny, f.cell, reach);
                    s.pulseSig[li] = sig;
                }
                float[] m = s.pulseMap[li];
                if (m == null) {
                    continue;
                }
                if (sum == null) {
                    sum = new float[m.length];
                }
                float k = v / 100f * AlcPulse.SPEED;
                for (int c = 0; c < m.length; c++) {
                    sum[c] += k * m[c];
                }
            }
        }
        return sum;
    }

    /** most canvas fluid steps a frame works through (a slower frame skips the rest) */
    private static final int CATCH_UP = 4;
    /** most steps of its own flow a stroke works through a frame (1/120 s each: as long as CATCH_UP) */
    private static final int LIVE_STEPS = 8;

    /**
     * Move flowing strokes on to toMs (Kinseam's clock; each to its own time since the pen lifted)
     * side by side on the drawing threads (Performance > Cores), each exactly as alone. Marks the
     * ones that moved to be laid out again.
     */
    private static void advanceAll(List<Stroke> ss, double toMs, int maxSteps) {
        if (ss.isEmpty()) {
            return;
        }
        int n = ss.size();
        AlcFlow.State[] st = new AlcFlow.State[n];
        AlcFlow.Params[] ps = new AlcFlow.Params[n];
        double[] to = new double[n];
        for (int k = 0; k < n; k++) {
            Stroke s = ss.get(k);
            st[k] = s.flow;
            ps[k] = s.flowParams;
            to[k] = toMs - s.liftedAt;
        }
        boolean[] moved = AlcFlow.advanceAll(st, ps, to, maxSteps);
        for (int k = 0; k < n; k++) {
            if (moved[k]) {
                ss.get(k).flowDirty = true;
            }
        }
    }

    /** which build of the map the fluid has (-1: none yet, or a new one waiting) */
    private int fluidWalls = -1;

    private static boolean isFluid(AlcRecipe r) {
        return r != null && AlcFlow.fluid(AlcRecipe.indexOf(AlcFlow.SOURCES, r.flowSource));
    }

    /** the shared fluid, at the chosen quality and the canvas's size (made again when either changes) */
    private AlcFluid fluid() {
        int w = canvas.getWidth(), h = canvas.getHeight(), across = AlcFluid.across();
        if (fluid == null || fluid.nx != across || fluid.width() != Math.max(1, w) || fluid.height() != Math.max(1, h)) {
            fluid = new AlcFluid(w, h, across);
            if (!inPreview()) {   // a private copy (Brush Cost) keeps its fluid to itself
                AlcFluid.current = fluid;
            }
        }
        return fluid;
    }

    /**
     * The pen stirs the canvas fluid while drawing a Canvas fluid stroke: the fluid round the pen
     * is drawn along with it, by Stir.
     */
    private void stir(Stroke s, float x, float y, long now) {
        if (!isFluid(s.recipe)) {
            return;
        }
        if (stirT >= 0 && now > stirT) {
            float dt = Math.max(0.008f, (now - stirT) / 1000f);
            float vx = (x - stirX) / dt, vy = (y - stirY) / dt;
            double sp = Math.hypot(vx, vy);
            if (sp > 3000) {
                vx *= 3000 / sp;
                vy *= 3000 / sp;
            }
            float amount = s.value("flow.stir", s.n - 1, 0, 1, now) / 100f;
            if (amount > 0) {
                AlcFluid f = fluid();
                if (fluidMs < 0) {
                    fluidMs = now;
                }
                AlcFluid.awake |= !inPreview();
                f.stir(x, y, vx, vy, Math.max(f.cell * 1.5f, s.value("flow.size", s.n - 1, 0, 1, now) * 0.25f), 0.5f * amount);
            }
        }
        stirX = x;
        stirY = y;
        stirT = now;
    }

    /**
     * Step the canvas fluid up to now, in fixed steps on Kinseam's clock, and after each step move
     * every Canvas fluid stroke to that moment: the same whatever the frame rate. When no Canvas
     * fluid stroke flows and no pen stirs it, it is cleared and sleeps (it costs nothing).
     */
    private void stepFluid(long now) {
        List<Stroke> fs = new ArrayList<Stroke>();
        for (Stroke s : live) {
            if (s != drawing && s.flow != null && !s.flow.done && AlcFlow.fluid(s.flowParams.source)) {
                fs.add(s);
            }
        }
        boolean stirring = drawing != null && isFluid(drawing.recipe);
        if (fs.isEmpty() && !stirring) {
            if (fluidMs >= 0) {
                fluid.clear();
                fluidMs = -1;
                if (!inPreview()) {
                    AlcFluid.awake = false;
                }
            }
            return;
        }
        AlcFluid f = fluid();
        AlcFluid.awake |= !inPreview();
        long t0 = System.nanoTime();
        if (fluidMs < 0) {
            fluidMs = now;
        }
        if (now - fluidMs > CATCH_UP * AlcFluid.STEP_MS) {
            // a long gap (a frozen canvas) or a slow frame: skip it rather than catch up, so a slow
            // frame never makes the next one slower still (the water slows below 15 frames a second)
            fluidMs = now - CATCH_UP * AlcFluid.STEP_MS;
        }
        // the shared fluid's own settings: the newest stroke's (the one being drawn, or the last lifted)
        AlcFlow.Params newest = fs.isEmpty() ? null : fs.get(fs.size() - 1).flowParams;
        if (stirring) {
            int m = drawing.n - 1;
            f.curl = drawing.value("flow.curl", m, 0, 1, now);
            f.thickness = drawing.value("flow.thickness", m, 0, 1, now);
            f.edge = edgeWalls(drawing.recipe);
        } else {
            f.curl = newest.curl;
            f.thickness = newest.thickness;
            f.edge = newest.edge;
        }
        // the shapes as walls in the fluid too, if the newest stroke wants them
        List<Stroke> pieces = new ArrayList<Stroke>();
        for (Stroke s : fs) {
            if (drifts(s)) {
                pieces.add(s);
            }
        }
        boolean wantWalls = (stirring ? shapeWalls(drawing.recipe) : newest.walls != null) || (!pieces.isEmpty() && walls != null);
        int want = wantWalls && walls != null ? walls.builds : -2;
        if (want != fluidWalls) {
            f.setWalls(wantWalls ? walls : null, wallPush);
            fluidWalls = want;
        }
        f.setSource(rippleStir(pulseSource(f, wantWalls, now), f, wantWalls, now));
        List<AlcDrift.Body> bodies = new ArrayList<AlcDrift.Body>();
        for (Stroke s : pieces) {
            if (s.drift == null) {
                s.drift = makeDrift(s);
            }
            if (s.drift == null) {
                s.flow.done = true;   // nothing to float (no outline)
                continue;
            }
            int m = s.n / 2;
            s.drift.weight = s.value("flow.weight", m, 0, 0.5f, now);
            s.drift.spin = s.value("flow.spin", m, 0, 0.5f, now);
            s.drift.bounce = s.value("flow.bounce", m, 0, 0.5f, now);
            s.drift.carry = s.flowParams.carry;
            s.drift.keepEdge = s.flowParams.edge;
            s.drift.keepWalls = shapeWalls(s.recipe);
            bodies.add(s.drift);
        }
        AlcDrift.Current cur = new AlcDrift.Current() {

            public void velocity(float x, float y, float[] out) {
                f.sample(x, y, out);
            }
        };
        while (fluidMs + AlcFluid.STEP_MS <= now) {
            fluidMs += AlcFluid.STEP_MS;
            for (Stroke s : fs) {
                if (s.drift == null && !drifts(s) && !flags(s)) {
                    AlcFlow.gust(s.flow, s.flowParams, f, fluidMs - s.liftedAt);
                }
            }
            f.step();
            List<Stroke> ink = new ArrayList<Stroke>();
            for (Stroke s : fs) {
                if (flags(s)) {
                    stepFlag(s, f, now);
                } else if (!drifts(s)) {
                    s.flowParams.fluid = f;
                    ink.add(s);
                }
            }
            advanceAll(ink, fluidMs, Integer.MAX_VALUE);   // the ink moves with the water, side by side on the cores
            if (!bodies.isEmpty()) {
                for (Stroke s : pieces) {
                    if (s.drift != null) {
                        s.drift.ease = AlcFlow.ease((fluidMs - s.liftedAt) / 1000, s.flowParams.flowTime, s.flowParams.easeOut);
                    }
                }
                AlcDrift.step(bodies, cur, stillWalls, true, f.width(), f.height(), (float) (AlcFluid.STEP_MS / 1000));
                for (Stroke s : pieces) {
                    if (s.drift == null) {
                        continue;
                    }
                    // laid out again (and so the wall map rebuilt) only when it moved: a piece
                    // sitting in calm water costs nothing
                    s.flowDirty |= s.drift.moved();
                    if (s.drift.ease <= 0 && s.drift.speed() < 1 && Math.abs(s.drift.w) < 0.02f) {
                        s.flow.done = true;   // come to rest: from now on a still wall where it stopped
                    }
                }
            }
        }
        if (!inPreview()) {   // the shared fluid's cost a frame, smoothed (brush_cost live)
            double ms = (System.nanoTime() - t0) / 1e6;
            AlcFluid.frameMs = AlcFluid.frameMs <= 0 ? ms : AlcFluid.frameMs * 0.9 + ms * 0.1;
        }
    }

    /**
     * Flag: one step of the chain in its own wind and the canvas fluid; its settings are read every
     * step (Live wires move it); the stroke's points take the chain's moves, so the Flow layout draws it.
     */
    private void stepFlag(Stroke s, final AlcFluid f, long now) {
        if (s.flow.done) {
            return;
        }
        if (s.flag == null) {
            s.flag = AlcFlag.make(s.xs, s.ys, s.n, Math.max(0, AlcRecipe.indexOf(AlcFlag.PINS, s.recipe.pin)), s.seed);
            if (s.flag == null) {
                s.flow.done = true;   // a dot: nothing to wave
                return;
            }
        }
        int m = s.n / 2;
        AlcFlag g = s.flag;
        g.wind = s.value("flow.wind", m, 0, 0.5f, now);
        g.angle = s.value("flow.angle", m, 0, 0.5f, now);
        g.flutter = s.value("flow.flutter", m, 0, 0.5f, now);
        g.stiffness = s.value("flow.stiffness", m, 0, 0.5f, now);
        g.droop = s.value("flow.droop", m, 0, 0.5f, now);
        g.weight = s.value("flow.weight", m, 0, 0.5f, now);
        g.keepEdge = s.flowParams.edge;
        g.ease = AlcFlow.ease((fluidMs - s.liftedAt) / 1000, s.flowParams.flowTime, s.flowParams.easeOut);
        g.step(flagAir(f), f.width(), f.height(), (float) (AlcFluid.STEP_MS / 1000));
        if (g.moved()) {
            g.offsets(s.flow.dx, s.flow.dy);
            s.flowDirty = true;
        }
        if (g.ease <= 0 && g.speed() < 1) {
            s.flow.done = true;   // the wind has eased out and it has settled
        }
    }

    private AlcFluid airOf;
    private AlcFlag.Air air;

    /** the canvas fluid as a flag's air (one object, made once per fluid) */
    private AlcFlag.Air flagAir(final AlcFluid f) {
        if (air == null || airOf != f) {
            airOf = f;
            air = new AlcFlag.Air() {

                public void velocity(float x, float y, float[] out) {
                    f.sample(x, y, out);
                }
            };
        }
        return air;
    }

    // ---------------------------------------------------------------- Ripple: the skin of the canvas fluid

    /** made when a stroke or the pen first ripples; flat, it sleeps */
    private AlcRipple ripple;
    /** the time of its last step; -1 while it sleeps */
    private double rippleMs = -1;
    /** the music as the water feels it, and when it last heard it */
    private final AlcRipple.Beat rippleBeat = new AlcRipple.Beat();
    private long rippleHeard;
    private static final double RIPPLE_STEP = 1000.0 * AlcRipple.STEP;
    /** a stroke just let go joins the ripples over this long, so it never jumps */
    private static final float RIPPLE_IN = 400;

    /** ink the water carries (or carried until it came to rest) */
    private boolean rides(Stroke s) {
        return s != drawing && s.flow != null && AlcFlow.fluid(s.flowParams.source);
    }

    private AlcRipple ripple(Stroke by, long now) {
        if (ripple == null || !ripple.fits(canvas.getWidth(), canvas.getHeight())) {
            ripple = new AlcRipple(canvas.getWidth(), canvas.getHeight());
        }
        ripple.settings(hushValue(by, "life.ripback", now), hushValue(by, "life.riprings", now), hushValue(by, "life.ripspread", now));
        return ripple;
    }

    /** Ripple pen: the pen, d px further on, pushes the ink floating round it */
    private void penRipple(Stroke s, float x, float y, float d, float p, long now) {
        if (!AlcRecipe.penRipples(s.recipe)) {
            return;
        }
        float amount = s.value("life.rippen", Math.max(0, s.n - 1), 0, 1, now) / 100f;
        boolean ink = false;
        for (Stroke o : live) {
            ink |= rides(o);
        }
        if (amount > 0 && ink) {
            ripple(s, now).drop(x, y, amount * Math.min(d, 200) * (p < 0 ? 0.5f : p));
        }
    }

    /** how hard a stroke pushes with the music now: what the bass and the kick have just done */
    private float rippleDrive(Stroke s, long now) {
        return hushValue(s, "life.ripbass", now) / 100f * rippleBeat.bass() + hushValue(s, "life.ripkick", now) / 100f * rippleBeat.kick();
    }

    /** all of a stroke's shapes, as they are drawn; what they are now, as a number */
    private static long outline(Stroke s, List<java.awt.Shape> parts) {
        long sig = 1469598103934665603L;
        for (AlcShape a : s.shapes) {
            if (a == null) {
                continue;
            }
            sig = (sig ^ System.identityHashCode(a)) * 1099511628211L;
            sig = (sig ^ a.changeCount()) * 1099511628211L;
            sig = (sig ^ (a.getCarry() == null ? 0 : a.getCarry().hashCode())) * 1099511628211L;
            if (parts != null) {
                for (java.awt.Shape p : a.wallPaths()) {
                    parts.add(a.isFilled() ? p : new java.awt.BasicStroke(Math.max(1, a.getLineWidth())).createStrokedShape(p));
                }
            }
        }
        return sig;
    }

    /** Ripple stir: the part of the push that stays in the fluid, added to what Pulse breathes into it */
    private float[] rippleStir(float[] sum, AlcFluid f, boolean withWalls, long now) {
        for (Stroke s : live) {
            if (s == drawing || !AlcRecipe.ripples(s.recipe) || s.first() == null || held(s)) {
                continue;
            }
            float k = rippleDrive(s, now) * hushValue(s, "life.ripstir", now) / 100f * AlcPulse.SPEED;
            if (Math.abs(k) < 0.01f) {
                continue;
            }
            if (s.ripStir == null || s.ripStir.length != f.nx * f.ny) {
                List<java.awt.Shape> parts = new ArrayList<java.awt.Shape>();
                outline(s, parts);
                boolean[] solid = withWalls && walls != null && walls.nx == f.nx && walls.ny == f.ny ? walls.cells() : null;
                s.ripStir = AlcPulse.map(parts, solid, f.nx, f.ny, f.cell, 0);
                if (s.ripStir == null) {
                    s.ripStir = new float[f.nx * f.ny];
                }
            }
            if (sum == null) {
                sum = new float[s.ripStir.length];
            }
            for (int c = 0; c < sum.length; c++) {
                sum[c] += k * s.ripStir[c];
            }
        }
        return sum;
    }

    /**
     * Ripple, a frame: strokes push the skin of the fluid with the music, it swings on to now, and the
     * ink floating in it is moved by it, on top of where the flow has it. Ink that has come to rest
     * ripples too. Nothing pushing and the sheet flat: it sleeps.
     */
    private void stepRipple(long now) {
        boolean ink = false;
        for (Stroke s : live) {
            ink |= rides(s);
        }
        List<Stroke> by = new ArrayList<Stroke>();
        List<Float> drive = new ArrayList<Float>();
        if (ink) {
            for (Stroke s : live) {
                if (s != drawing && AlcRecipe.ripples(s.recipe) && s.first() != null && !held(s)) {
                    float d = rippleDrive(s, now);
                    if (Math.abs(d) > 0.0005f) {
                        by.add(s);
                        drive.add(d);
                    }
                }
            }
        } else if (ripple != null) {
            ripple.clear();
        }
        boolean on = !by.isEmpty() || ripple != null && ripple.awake();
        if (on) {
            if (!by.isEmpty()) {
                ripple(by.get(by.size() - 1), now);
                int remake = 4;   // a stroke that moves is outlined again a few times a second, and only so many a frame
                List<Stroke> turn = new ArrayList<Stroke>(by);
                java.util.Collections.sort(turn, new java.util.Comparator<Stroke>() {   // the longest without one first: every stroke gets its turn, however many drift

                    public int compare(Stroke a, Stroke b) {
                        return Long.compare(a.ripAt, b.ripAt);
                    }
                });
                for (Stroke s : turn) {
                    if (s.ripAt > 0 && now - s.ripAt < 100 || remake <= 0) {
                        continue;
                    }
                    long sig = (outline(s, null) * 31 + ripple.nx) * 31 + ripple.ny;
                    if (s.ripMask == null || sig != s.ripSig) {
                        List<java.awt.Shape> parts = new ArrayList<java.awt.Shape>();
                        outline(s, parts);
                        s.ripMask = ripple.mask(parts);
                        s.ripStir = null;
                        s.ripSig = sig;
                        remake--;
                    }
                    s.ripAt = now;
                }
            }
            if (rippleMs < 0 || now - rippleMs > CATCH_UP * AlcFluid.STEP_MS) {
                rippleMs = now - (rippleMs < 0 ? RIPPLE_STEP : CATCH_UP * AlcFluid.STEP_MS);
            }
            while (rippleMs + RIPPLE_STEP <= now) {
                rippleMs += RIPPLE_STEP;
                for (int i = 0; i < by.size(); i++) {
                    ripple.push(by.get(i).ripMask, drive.get(i));
                }
                ripple.step();
            }
        } else {
            rippleMs = -1;
        }
        for (Stroke s : live) {
            if (rides(s) && (s.rx != null || on)) {
                rideRipple(s, on && ripple.awake(), now);
            }
        }
    }

    /** move a stroke's points by the ripples; laid out again only when it shows */
    private void rideRipple(Stroke s, boolean waves, long now) {
        if (!waves) {
            s.rx = null;
            s.ry = null;
            s.flowDirty = true;   // back exactly where the flow has it
            return;
        }
        float in = Math.min(1, (now - s.liftedAt) / RIPPLE_IN);
        AffineTransform carry = s.flowParams.carry, back = null;
        if (carry != null) {
            try {
                back = carry.createInverse();
            } catch (java.awt.geom.NoninvertibleTransformException ex) {
                carry = null;
            }
        }
        boolean solid = drifts(s);
        if (solid && s.drift == null) {
            return;
        }
        float[] x = new float[s.n], y = new float[s.n], at = new float[2];
        float most = 0;
        for (int i = 0; i < s.n; i++) {
            if (solid && i > 0) {
                x[i] = x[0];   // driftwood bobs as one piece
                y[i] = y[0];
                continue;
            }
            if (solid) {
                s.drift.place(s.flowParams.cx, s.flowParams.cy, at);
            } else {
                at[0] = s.xs[i] + s.flow.dx[i];
                at[1] = s.ys[i] + s.flow.dy[i];
            }
            if (carry != null) {
                carry.transform(at, 0, at, 0, 1);
            }
            ripple.move(at[0], at[1], at);
            if (carry != null) {
                double a = at[0], b = at[1];
                at[0] = (float) (a * back.getScaleX() + b * back.getShearX());
                at[1] = (float) (a * back.getShearY() + b * back.getScaleY());
            }
            x[i] = at[0] * in;
            y[i] = at[1] * in;
            most = Math.max(most, Math.max(Math.abs(x[i] - (s.rx == null ? 0 : s.rx[i])), Math.abs(y[i] - (s.ry == null ? 0 : s.ry[i]))));
        }
        if (most > 0.25f) {
            s.rx = x;
            s.ry = y;
            s.flowDirty = true;
        }
    }

    private void startFlow(Stroke s) {
        AlcRecipe r = s.recipe;
        int src = AlcRecipe.indexOf(AlcFlow.SOURCES, r.flowSource);
        if (src <= 0 || s.region != null || s.n < 2) {
            return;
        }
        long now = AlcTime.ms();
        int mid = s.n / 2;
        AlcFlow.Params p = new AlcFlow.Params();
        p.source = src;
        p.strength = s.value("flow.strength", mid, 0, 0.5f, now);
        p.size = s.value("flow.size", mid, 0, 0.5f, now);
        p.detail = s.value("flow.detail", mid, 0, 0.5f, now);
        p.change = s.value("flow.change", mid, 0, 0.5f, now);
        p.flowTime = s.value("flow.time", mid, 0, 0.5f, now);
        p.easeOut = s.value("flow.easeout", mid, 0, 0.5f, now);
        p.bounce = s.value("flow.bounce", mid, 0, 0.5f, now);
        p.curl = s.value("flow.curl", mid, 0, 0.5f, now);
        p.thickness = s.value("flow.thickness", mid, 0, 0.5f, now);
        p.stir = s.value("flow.stir", mid, 0, 0.5f, now);
        p.push = s.value("flow.push", mid, 0, 0.5f, now) / 100f;
        p.gap = s.value("flow.gap", mid, 0, 0.5f, now);
        p.inkHalf = inkHalf(s, mid, now);
        p.edge = edgeWalls(r);
        p.w = canvas.getWidth();
        p.h = canvas.getHeight();
        p.seed = s.seed;
        float cx = 0, cy = 0;
        for (int i = 0; i < s.n; i++) {
            cx += s.xs[i];
            cy += s.ys[i];
        }
        p.cx = cx / s.n;
        p.cy = cy / s.n;
        s.flowParams = p;
        s.flow = new AlcFlow.State(s.xs, s.ys, s.n, p);
        s.liftedAt = now;
        if (s.run != null) {
            s.ink.mover = mover(s);
        }
    }

    /** Where a stroke's flow has taken a place of it: with its point, or as one solid piece (Driftwood) */
    private static AlcGraphParts.Mover mover(final Stroke s) {
        final boolean solid = drifts(s);
        return new AlcGraphParts.Mover() {

            public void move(int i, float x, float y, float[] to) {
                to[0] = x;
                to[1] = y;
                if (!solid) {
                    to[0] += s.flow.dx[i];
                    to[1] += s.flow.dy[i];
                } else if (s.drift != null) {
                    s.drift.place(x, y, to);
                }
                if (s.rx != null) {
                    to[0] += s.rx[i];
                    to[1] += s.ry[i];
                }
            }
        };
    }

    /**
     * Half the widest flowing layer's ink, px, so Gap is from the ink's outer edge: a ribbon's
     * width, side-by-side lines across all of them, a mark's size. Layers that don't flow
     * (Follow 0) don't count.
     */
    private static float inkHalf(Stroke s, int mid, long now) {
        float half = 0;
        AlcRecipe r = s.recipe;
        if (s.run != null) {
            return s.run.inkHalf();
        }
        for (int li = 0; li < r.layers.length; li++) {
            String k = "L" + (li + 1) + ".";
            if (s.value(k, "follow", mid, 0, 0.5f, now) <= 0) {
                continue;
            }
            String type = r.layers[li].type;
            float h;
            if ("lines".equals(type)) {
                float n = Math.max(1, Math.round(s.value(k, "count", mid, 0, 0.5f, now)));
                h = ((n - 1) * s.value(k, "gap", mid, 0, 0.5f, now) + s.value(k, "width", mid, 0, 0.5f, now)) / 2;
            } else if ("dots".equals(type) || "stamps".equals(type)) {
                h = s.value(k, "size", mid, 0, 0.5f, now) / 2;
            } else {
                h = s.value(k, "width", mid, 0, 0.5f, now) / 2;
            }
            half = Math.max(half, h);
        }
        return half;
    }

    /** a Flow still moving this stroke (or moved it since its last layout) */
    private static boolean flowing(Stroke s) {
        return s.flow != null && (!s.flow.done || s.flowDirty);
    }

    /** a Live wire's multiplier may move this much (0.2%) since the last layout before the stroke is laid out again */
    static final float SHOWN_TOLERANCE = 0.002f;

    /**
     * What a stroke's Live wires (not the pen's, not the fluid's) multiply their settings by now, one per wire of
     * the brush: 1 for the others; a hit random's count; NaN for Random and Noise, which change all the time.
     */
    private float[] liveKs(Stroke s, long now) {
        List<AlcRecipe.Wire> ws = s.recipe.wires;
        float[] k = new float[ws.size()];
        for (int i = 0; i < k.length; i++) {
            AlcRecipe.Wire w = ws.get(i);
            String src = w.source;
            if (!w.live || AlcLab.isPen(src) || fluidOnly(w.target)) {
                k[i] = 1;
                continue;
            }
            float f;
            if (AlcLab.isHit(src)) {
                k[i] = AlcLab.hits(src);
                continue;
            } else if ("Age".equals(src)) {
                f = Math.min(1, (now - s.born) / 8000f);
            } else if (isMusic(src)) {
                Float e = s.env.get(w);
                f = e == null ? 0 : e;
            } else {
                k[i] = Float.NaN;   // Random, Noise
                continue;
            }
            k[i] = 1 + (AlcLab.mult(w, f) - 1) * reaction / 100f;
        }
        return k;
    }

    /** Whether something a stroke shows changed since it was last laid out: a Live wire moved, or a hit came */
    private boolean changed(Stroke s, long now) {
        if (s.run != null) {
            return s.run.changed();
        }
        float[] was = s.shown;
        if (was == null) {
            return true;
        }
        if (!java.util.Arrays.equals(s.swapAt, s.swapShown)) {
            return true;
        }
        for (AlcLab.Slide m : s.slide) {
            if (m != null && m.moved()) {
                return true;
            }
        }
        float[] k = liveKs(s, now);
        if (k.length != was.length) {
            return true;
        }
        List<AlcRecipe.Wire> ws = s.recipe.wires;
        for (int i = 0; i < k.length; i++) {
            if (Float.isNaN(k[i])) {
                return true;
            }
            float tol = AlcLab.isHit(ws.get(i).source) ? 0 : SHOWN_TOLERANCE;
            if (Math.abs(k[i] - was[i]) > tol) {
                return true;
            }
        }
        return false;
    }

    /** Slide: each layer's gradient a frame further along. Swap on: each layer's colours a frame further to the side its hits ask for (time goes by in frames, as for nodes) */
    private void stepSwaps(Stroke s, long now, boolean frame) {
        double dt = s.swapMs == 0 || !frame ? 0 : now - s.swapMs;
        for (int i = 0; i < s.swapAt.length; i++) {
            String on = s.recipe.layers[i].swapSource();
            if (on != null) {
                float fade = s.swapMs == 0 ? 0 : s.value("L" + (i + 1) + ".", "swapfade", Math.max(0, s.n / 2), 0, 0.5f, now);
                s.swapAt[i] = AlcLab.swap(s.swapAt[i], heard.hits(on), dt, fade);
            }
            if (s.slide[i] != null && s.recipe.layers[i].on) {
                s.slide[i].step(heard, now, dt, s.value("L" + (i + 1) + ".", "slidespeed", Math.max(0, s.n / 2), 0, 0.5f, now));
            }
        }
        if (frame || s.swapMs == 0) {
            s.swapMs = now;
        }
    }

    private static boolean swaps(Stroke s) {
        for (AlcRecipe.Layer l : s.recipe.layers) {
            if (l.on && (l.swapSource() != null || l.slides())) {
                return true;
            }
        }
        return false;
    }

    private boolean rested = true;

    private void animate() {
        long now = AlcTime.ms();
        double dt = Math.min(100, now - lastFrame);
        lastFrame = now;
        stepKeep(now);
        stepGhosts((float) dt / 1000f, now);
        boolean none = undone.none(live);
        if (none && rested) {
            return;
        }
        rested = none;   // the last stroke has gone: one frame more, for the fluid to be emptied and go to sleep
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        stepHush((float) dt / 1000f);
        stepGrow((float) dt / 1000f, now);
        stepCells((float) dt / 1000f, now);
        stepContours((float) dt / 1000f, now);
        stepEmit((float) dt / 1000f, now);
        stepPath((float) dt / 1000f, now);
        updateWalls();
        for (Stroke s : live) {
            if (s.flowParams != null) {
                s.flowParams.walls = shapeWalls(s.recipe) ? walls : null;
                // Motion carries it: the walls, the edge and the fluid are where it is drawn
                AlcShape f = s.first();
                s.flowParams.carry = f == null ? null : f.getCarry();
                if (s != drawing && s.flow != null && !s.flow.done) {
                    if (!s.recipe.wiresFor("flow.push").isEmpty()) {
                        s.flowParams.push = s.value("flow.push", s.n / 2, 0, 0.5f, now) / 100f;
                    }
                    if (!s.recipe.wiresFor("flow.gap").isEmpty()) {
                        s.flowParams.gap = s.value("flow.gap", s.n / 2, 0, 0.5f, now);
                    }
                }
            }
        }
        rippleBeat.hear((now - rippleHeard) / 1000f, breathe.bass(), breathe.bump());
        rippleHeard = now;
        stepFluid(now);
        stepRipple(now);
        // the other flows (Turbulence, Whirlpool...): every flowing stroke on the canvas moved on, side by side
        List<Stroke> flowing = new ArrayList<Stroke>();
        for (Stroke s : live) {
            AlcShape f = s.first();
            if (s.flow != null && s != drawing && !s.flow.done && f != null && on.containsKey(f) && !held(s)) {
                if (!s.recipe.wiresFor("flow.strength").isEmpty()) {
                    // a Live wire: it surges with the music (a Canvas fluid stroke gusts harder from the next frame)
                    s.flowParams.strength = s.value("flow.strength", s.n / 2, 0, 0.5f, now);
                }
                if (!AlcFlow.fluid(s.flowParams.source)) {
                    flowing.add(s);
                }
            }
        }
        advanceAll(flowing, now, LIVE_STEPS);
        easeOff(now, dt);
        Map<String, Float> music = new HashMap<String, Float>();
        // more cores, more strokes a frame (the drawing and the putting stay on one)
        int budget = BUDGET * Math.max(1, AlcParallel.getCores() / 2), count = live.size(), laidOut = 0, kept = 0;
        // ... and in time: strokes are laid out side by side, so their time is shared over the cores
        int share = Math.max(1, AlcParallel.getCores() / 2);
        long usedNs = 0;
        boolean overTime = false;
        int firstLeft = -1, waiting = 0;
        List<Stroke> todo = new ArrayList<Stroke>();
        boolean any = false;
        if (count > 0) {
            rotate = (rotate + 1) % count;
        }
        List<Stroke> order = new ArrayList<Stroke>(live);
        for (int j = 0; j < order.size(); j++) {
            Stroke s = order.get((j + rotate) % order.size());
            AlcShape f = s.first();
            if (s != drawing && (f == null || !on.containsKey(f))) {
                live.remove(s);
                if (f != null) {
                    park(java.util.Collections.singletonList(s));
                }
                continue;
            }
            boolean moves = false;
            if (s.run != null && held(s)) {
                s.stepped = now;   // Hush: Hold - what grows and flies in it waits too
                kept++;
                continue;
            }
            if (s.run != null) {
                if (s.flowDirty) {
                    s.ink.moved++;   // its nodes take the flow's new places
                }
                if (s == drawing) {
                    s.feel();
                }
                step(s, now, true);
                moves = s.run.lives() || s.run.changed();   // (a pin or Reaction moves the ones that rest)
            }
            if (s.run == null && swaps(s)) {
                if (held(s)) {
                    s.swapMs = now;   // Hush: Hold - a fade waits too
                } else {
                    stepSwaps(s, now, true);
                }
                moves = true;
            }
            for (AlcRecipe.Wire w : s.recipe.wires) {
                if (w.live && !AlcLab.isPen(w.source)) {
                    moves |= !fluidOnly(w.target);
                    if (isMusic(w.source)) {
                        Float m = music.get(w.source);
                        if (m == null) {
                            m = AlcLab.music(w.source, now);
                            music.put(w.source, m);
                        }
                        Float prev = s.env.get(w);
                        s.env.put(w, AlcLab.envelope(prev == null ? 0 : prev, m, dt, w.decay));
                    }
                }
            }
            if (s.flow != null && s != drawing) {
                moves |= s.flowDirty;   // moved on above (Canvas fluid strokes with the fluid)
            }
            boolean grows = s.growDirty;   // Grow: it grew or glowed (even while it is being drawn)
            if (!grows && (!moves || s == drawing)) {
                continue;
            }
            if (held(s)) {
                kept++;     // Hush: Hold - it holds still while the music is hushed
                continue;
            }
            if (!grows && !(s.flow != null && s.flowDirty) && !changed(s, now)) {
                kept++;     // nothing it shows changed: it keeps its shape
                continue;
            }
            if (budget <= 0) {
                waiting++;
                continue;   // too much this frame: it keeps last frame's shape
            }
            if (!AlcLabPace.due(now, s.laidAt, s.layoutNs)) {
                continue;   // a heavy stroke: it moves less often, so it can't hold the drawing up
            }
            long ns = s.layoutNs / share;
            if (!AlcLabPace.fits(todo.size(), usedNs, ns, timeBudget.ms())) {
                if (!overTime) {
                    firstLeft = (j + rotate) % order.size();
                }
                overTime = true;
                waiting++;
                continue;   // this frame's time is used: it keeps its shape, and is first in line next frame
            }
            usedNs += ns;
            s.flowDirty = false;
            s.growDirty = false;
            todo.add(s);
            budget -= s.cost;
        }
        if (firstLeft >= 0) {
            rotate = firstLeft - 1;   // next frame starts with the first stroke this one had no time for
        }
        if (lastAnimate > 0) {
            timeBudget.frame(now - lastAnimate, overTime || usedNs >= timeBudget.ms() * 1000000L);
        }
        lastAnimate = now;
        layoutAll(todo, now);
        stepBreathe((float) dt / 1000f, now);
        stepAge(now);
        applyHush(todo, now);
        stepWear(dt, now);
        laidOut = todo.size();
        any = laidOut > 0;
        AlcPerf.lab(laidOut, kept);
        AlcStrokeRoom.late(waiting);
        if (any) {
            canvas.requestRedraw();
        }
    }

    /** Frames come late: old strokes that move draw fewer, wider lines, a little at a time; back again when there is room */
    private void easeOff(long now, double dt) {
        boolean on = easeAlways || !inPreview() && !AlcTime.isVirtual() && AlcPerfGuard.get().getAuto() != 0;
        if (!on && !eases) {
            return;
        }
        List<Stroke> can = new ArrayList<Stroke>();
        for (Stroke s : live) {
            if (on && s.run != null && s.run.lives() && s.run.canEase()) {
                can.add(s);
            }
        }
        if (lastAnimate > 0) {
            ease.frame(now - lastAnimate, 1000.0 / Math.max(10, inPreview() ? 60 : canvas.getMaxFps()), can.size());
        }
        eases = false;
        for (Stroke s : live) {
            if (s.run == null) {
                continue;
            }
            int i = can.indexOf(s);
            float to = i < 0 || s == drawing ? 1 : ease.part(i, can.size()), was = s.run.ease(), step = (float) dt / EASE_MS;
            if (to != was) {
                s.run.ease(to > was ? Math.min(to, was + step) : Math.max(to, was - step));
            }
            eases |= s.run.ease() < 1;
        }
        if (eases) {
            AlcLabPace.onFull(whole);
        }
    }

    private static final float EASE_MS = 600;
    /** Freeze: they stay as they are now for good */
    private void bake() {
        whole.run();   // with all of their lines
        for (Stroke s : live) {
            land(s, landed);
            for (AlcShape a : s.shapes) {
                AlcGraphRun.keep(a);
            }
        }
        live.clear();
        undone.clear();
    }

    /** every stroke with all of its lines again, for what is about to be saved */
    private final Runnable whole = new Runnable() {

        public void run() {
            long now = AlcTime.ms();
            for (Stroke s : live) {
                if (s.run != null && s.run.ease() < 1) {
                    s.run.ease(1);
                    layout(s, now);
                }
            }
        }
    };

    /**
     * Lay out these strokes, side by side on the cores (the CPU cores setting) when there are several:
     * each works out its own shapes, then they go on the canvas one stroke after another in this order,
     * so the canvas ends up just as if they were laid out one at a time.
     */
    private void layoutAll(final List<Stroke> todo, final long now) {
        if (todo.size() < 2 || AlcParallel.getCores() <= 1) {
            for (Stroke s : todo) {
                layout(s, now);
            }
            return;
        }
        for (Stroke s : todo) {
            s.pending = new ArrayList<Put>();
        }
        try {
            AlcParallel.forEach(todo.size(), new java.util.function.IntConsumer() {

                public void accept(int i) {
                    layout(todo.get(i), now);
                }
            });
        } finally {
            for (Stroke s : todo) {
                commit(s);
            }
        }
    }

    private synchronized GeneralPath unit(String shape) {
        GeneralPath g = unitCache.get(shape);
        if (g != null) {
            return g;
        }
        List<GeneralPath> l;
        if (shape.startsWith("file:")) {
            l = AlcStamps.get(shape.substring(5));
        } else {
            l = AlcStamps.labShapes();
            int i = Math.max(0, AlcRecipe.indexOf(AlcRecipe.STAMPS, shape));
            l = l.subList(Math.min(i, l.size() - 1), Math.min(i, l.size() - 1) + 1);
        }
        g = l.isEmpty() ? AlcStamps.builtIn().get(1) : l.get(0);
        if (!shape.startsWith("file:")) {
            unitCache.put(shape, g);
        }
        return g;
    }

    /** the shape of a drawn nib mark j draws: the nib's shapes in turn, or one at random (Pick) */
    private static GeneralPath nibFor(List<GeneralPath> nib, AlcRecipe.Layer l, long seed, int j) {
        int k = nib.size();
        if (k == 1) {
            return nib.get(0);
        }
        int i = "random".equals(l.pick) ? Math.min(k - 1, (int) ((hash(seed, j * 3 + 7) + 1) / 2 * k)) : j % k;
        return nib.get(i);
    }

    private static Color mix(Color a, Color b, float t) {
        return AlcLab.mix(a, b, t);
    }

    /** a colour rule that is one colour (Primary, Secondary, Colour alternate 1 or 2) */
    private static boolean solid(String c) {
        return "mine".equals(c) || "second".equals(c) || "alt1".equals(c) || "alt2".equals(c);
    }

    /** Gradient start for a layer as 0..1 (hold then blend), read at point i / mark j */
    private static float gradStart(Stroke s, String pre, int i, int j, float along, long now) {
        return Math.max(0, Math.min(0.99f, s.value(pre, "gradstart", i, j, along, now) / 100f));
    }

    /** A palette layer's mark j: the palette's colours in turn, or (Pick random) one at random */
    private static int paletteSlot(Stroke s, AlcRecipe.Layer l, int j, int nsteps) {
        if (!"random".equals(l.pick)) {
            return j % nsteps;
        }
        int n = s.palette == null || s.palette.isEmpty() ? nsteps : Math.min(nsteps, s.palette.size());
        return Math.min(n - 1, (int) ((hash(s.seed, j * 3 + 5) + 1) / 2 * n));
    }

    private static int layerIndex(Stroke s, AlcRecipe.Layer l) {
        for (int i = 0; i < s.recipe.layers.length; i++) {
            if (s.recipe.layers[i] == l) {
                return i;
            }
        }
        return 0;
    }

    /** the colours layer li runs through now: from the other end after every second hit, and slid along */
    private static List<Color> stops(Stroke s, int li) {
        float at = s.swapAt[li];
        int times = s.recipe.layers[li].pongs();
        List<Color> l = at <= 0 ? s.stops.get(li) : AlcLab.pingPong(AlcLab.swapped(s.few.get(li), at), times);
        return s.slide[li] == null ? l : AlcLab.slid(l, times, s.slide[li].shift(true), s.steps);
    }

    /** The colour of slot k (of count) for a layer's colour rule */
    private Color colour(Stroke s, AlcRecipe.Layer l, List<Color> g, int k, int count) {
        float t = count <= 1 ? 0 : k / (float) (count - 1);
        String c = l.colour;
        if (solid(c)) {
            boolean alt = c.startsWith("alt"), second = "second".equals(c) || "alt2".equals(c);
            Color one = alt ? l.alt(0, s.c1) : s.c1, two = alt ? l.alt(1, s.c2) : s.c2, from = second ? two : one, to = second ? one : two;
            float at = s.swapAt[layerIndex(s, l)];
            return at <= 0 ? from : at >= 1 ? to : mix(from, to, at);
        } else if ("along".equals(c) || "random".equals(c)) {
            return AlcLab.gradient(g, t);
        } else if ("across".equals(c) || "inward".equals(c)) {
            return AlcLab.gradient(g, count <= 1 ? 0 : AlcLab.hold(Math.abs(2 * t - 1), s.gst));
        } else if ("spectrum".equals(c)) {
            return Color.getHSBColor(s.hue + t * 0.6f, 0.7f, 1f);
        } else if (AlcRecipe.isPalette(c) && s.palette != null && !s.palette.isEmpty()) {
            int n = s.palette.size();
            if ("random".equals(l.pick) && count < n) {
                // Pick random: slot k of this stroke takes a palette colour at random (a shape or ribbon: one);
                // with a slot for every colour, the slots are the palette and each mark picks a slot at random
                return s.palette.get(Math.min(n - 1, (int) ((hash(s.seed, 101 + 31 * layerIndex(s, l) + 7 * k) + 1) / 2 * n)));
            }
            return s.palette.get(k % n);
        }
        return s.c1;
    }

    /** Lay out the whole stroke (or fill) for now */
    private void layout(Stroke s, long now) {
        if (s.n < 1) {
            return;
        }
        long t0 = System.nanoTime();
        try {
            layoutTimed(s, now);
        } finally {
            s.layoutNs = AlcLabPace.smooth(s.layoutNs, System.nanoTime() - t0);
            s.laidAt = now;
        }
    }

    /** a node brush's frame: its nodes take in the music, the pen and the pins */
    private void step(Stroke s, long now, boolean frame) {
        s.ink.down = s == drawing;
        s.run.advance(s.stepped == 0 || !frame ? 0 : now - s.stepped, heard, now, reaction);
        if (frame || s.stepped == 0) {
            s.stepped = now;   // time goes by in frames; a new point under the pen only adds to the line
        }
        s.growDirty |= s.run.grew();
    }

    /** A node brush's shapes: each layer's pieces in its own places. A shape that stayed the same is left alone */
    private void layoutGraph(Stroke s, long now) {
        if (s.pending == null) {
            step(s, now, false);   // under the pen (side by side with others, animate has done it)
        }
        int[] used = new int[s.shapes.length / AlcGraphRun.SLOTS];
        boolean any = s.first() != null;
        for (AlcGraphRun.Piece p : s.run.layout(now)) {
            if (p.layer >= used.length || used[p.layer] >= AlcGraphRun.SLOTS) {
                continue;
            }
            int idx = p.layer * AlcGraphRun.SLOTS + used[p.layer]++;
            any = true;
            AlcGraphRun.Piece was = s.given[idx];
            if (!p.same(was)) {
                s.given[idx] = p;   // (its shape may be breathing or wearing: what it was given says whether it is new)
                s.shadeKind = p.look.shading;
                s.shadeDepth = p.look.depth;
                s.shadeTravel = p.look.travel;
                s.shadeFill = p.look.fill;
                put(s, idx, p.path, p.colour, p.alpha, p.paint(), p.look.texture == null || AlcGrain.grey(p.look.texture) == null ? NO_GRAIN
                        : new Grain(p.look.texture, p.look.strength, p.look.grain, p.look.grainX, p.look.grainY), p.width);
            }
        }
        for (int i = 0; i < s.shapes.length; i++) {
            if (s.given[i] != null && i % AlcGraphRun.SLOTS >= used[i / AlcGraphRun.SLOTS]) {
                s.given[i] = null;
                put(s, i, null, null, 0, null, NO_GRAIN);
            }
        }
        if (!any) {
            // nothing to show yet: an empty shape keeps the stroke on the canvas until the music brings it out
            put(s, 0, new GeneralPath(), s.c1, 255, null, NO_GRAIN);
        }
        s.cost = Math.max(1, s.run.cost());
    }

    /** A node brush's shape that wasn't there before goes in its own layer's place, whichever shapes came first */
    private void place(Stroke s, int idx, AlcShape a) {
        for (int i = idx + 1; i < s.shapes.length; i++) {
            if (s.shapes[i] != null && canvas.addBeside(s.shapes[i], a, false)) {
                return;
            }
        }
        for (int i = idx - 1; i >= 0; i--) {
            if (s.shapes[i] != null && canvas.addBeside(s.shapes[i], a, true)) {
                return;
            }
        }
        canvas.createShapes.add(a);
    }

    private void layoutTimed(Stroke s, long now) {
        if (s.run != null) {
            layoutGraph(s, now);
            return;
        }
        stepSwaps(s, now, false);
        System.arraycopy(s.swapAt, 0, s.swapShown, 0, s.swapAt.length);
        int cost = 0;
        if (s.region == null || (s.fill == LOOP && s.edge)) {
            cost += layoutStroke(s, now);
        }
        if (s.region != null) {
            cost += layoutFill(s, now);
        }
        s.cost = Math.max(1, cost) * (1 + AlcRecipe.copies(s.recipe));
        s.shown = liveKs(s, now);
    }

    /** Lay out the stroke along its points into the first set of shapes; its cost */
    private int layoutStroke(Stroke s, long now) {
        AlcRecipe r = s.recipe;
        int n = s.n;
        final int nsteps = s.steps;   // colour steps
        float[] jit = new float[n], wav = new float[n];
        boolean anyPathWire = !r.wiresFor("path.jitter").isEmpty() || !r.wiresFor("path.wave").isEmpty();
        float jh = s.value("path.jitter", n / 2, 0, 0.5f, now), wh = s.value("path.wave", n / 2, 0, 0.5f, now);
        for (int i = 0; i < n; i++) {
            float along = n < 2 ? 0.5f : i / (float) (n - 1);
            jit[i] = anyPathWire ? s.value("path.jitter", i, i, along, now) : jh;
            wav[i] = anyPathWire ? s.value("path.wave", i, i, along, now) : wh;
        }
        float smooth = s.value("path.smooth", n / 2, 0, 0.5f, now);
        float wl = s.value("path.wavelength", n / 2, 0, 0.5f, now);
        float taper = s.value("path.taper", n / 2, 0, 0.5f, now);
        float[][] p = AlcLab.modifyPath(s.xs, s.ys, n, smooth, jit, wav, wl, s.seed);
        p = shapePath(s, p[0], p[1], n, now);
        float[] px0 = p[0], py0 = p[1];
        float[] arc0 = AlcLab.arc(px0, py0, n);
        // Flow: the path moved by the flow (each layer takes its Follow share of it)
        AlcFlow.State fl = s.flow != null && s.flow.dx.length == n && !drifts(s) ? s.flow : null;
        float[] pxf = null, pyf = null, arcf = null;
        // Driftwood: the piece's move and turn, the same for every point (it never bends)
        AlcDrift.Body dw = drifts(s) ? s.drift : null;
        int cost = 0;
        for (int li = 0; li < r.layers.length; li++) {
            AlcRecipe.Layer l = r.layers[li];
            if (!l.on) {
                continue;   // switched off (the Lab's light bulb): draws nothing
            }
            String pre = "L" + (li + 1) + ".";
            if (s.region != null && ("grow".equals(l.type) || "cells".equals(l.type) || "contours".equals(l.type) || "emit".equals(l.type))) {
                // a fill: the fill's set draws it, from the loop (this set's shapes stay empty)
                for (int k = 0; k < s.slots; k++) {
                    put(s, li * s.slots + k, null, null, 0, null, null);
                }
                continue;
            }
            float follow = fl == null && dw == null ? 0 : Math.max(0, Math.min(1, s.value(pre, "follow", n / 2, 0, 0.5f, now) / 100f));
            final float[] px, py, arc;
            if (dw != null && follow > 0) {
                px = new float[n];
                py = new float[n];
                float[] q = new float[2];
                for (int i = 0; i < n; i++) {
                    dw.place(px0[i], py0[i], q);
                    px[i] = px0[i] + (q[0] - px0[i] + (s.rx == null ? 0 : s.rx[i])) * follow;
                    py[i] = py0[i] + (q[1] - py0[i] + (s.ry == null ? 0 : s.ry[i])) * follow;
                }
                arc = arc0;   // moved and turned: as long as it was
            } else if (follow <= 0) {
                px = px0;
                py = py0;
                arc = arc0;
            } else if (follow >= 1) {
                if (pxf == null) {
                    pxf = new float[n];
                    pyf = new float[n];
                    for (int i = 0; i < n; i++) {
                        pxf[i] = px0[i] + fl.dx[i] + (s.rx == null ? 0 : s.rx[i]);
                        pyf[i] = py0[i] + fl.dy[i] + (s.ry == null ? 0 : s.ry[i]);
                    }
                    arcf = AlcLab.arc(pxf, pyf, n);
                }
                px = pxf;
                py = pyf;
                arc = arcf;
            } else {
                px = new float[n];
                py = new float[n];
                for (int i = 0; i < n; i++) {
                    px[i] = px0[i] + (fl.dx[i] + (s.rx == null ? 0 : s.rx[i])) * follow;
                    py[i] = py0[i] + (fl.dy[i] + (s.ry == null ? 0 : s.ry[i])) * follow;
                }
                arc = AlcLab.arc(px, py, n);
            }
            float total = arc[n - 1];
            List<Color> gs = stops(s, li);
            float gst = gradStart(s, pre, s.n / 2, 0, 0.5f, now);   // Gradient start, hold then blend
            s.gst = gst;
            GeneralPath[] paths = new GeneralPath[s.slots];
            Color[] cols = new Color[s.slots];
            int used = 1;
            GradientPaint grad = null;
            boolean tex = hasGrain(l);
            boolean ink = inks(s, tex);   // the new engine: points and marks, not outlines, where it can
            AlcInk[] inks = new AlcInk[s.slots];
            GeneralPath edge = null;
            Extra glow = null;
            if ("shape".equals(l.type)) {
                // the stroke's own outline, closed straight and filled (like the Shapes brush)
                GeneralPath closed = path(px, py, n);
                String st = l.style;
                boolean sketching = "sketch".equals(st) && s == drawing;
                boolean fills = !"outline".equals(st) && !sketching;
                if ("outline".equals(st) || "both".equals(st) || sketching) {
                    edge = closed;
                }
                used = 0;
                if (fills) {
                    used = shapePaint(s, l, li, gs, closed, px, py, n, along(px, py, n), paths, cols, now);
                    if (used < 0) {
                        used = 1;
                        grad = gradient(px, py, n, l, gs, gst);
                    }
                }
                cost += n / 8 + n * used / 16;
            } else if ("ribbon".equals(l.type) || "lines".equals(l.type)) {
                boolean comet = "comet".equals(r.crawlMode) && s.worm != null && s != drawing && s.value("path.crawl", n / 2, 0, 0.5f, now) > 0;
                float[] half = new float[n];
                for (int i = 0; i < n; i++) {
                    float along = n < 2 ? 0.5f : arc[i] / Math.max(1e-3f, total);
                    half[i] = s.value(pre, "width", i, i, along, now) / 2 * AlcLab.taper(along, taper);
                    if (comet) {
                        half[i] *= AlcCopies.comet(along);   // Crawl as comet: thin at the tail, full at the head
                    }
                }
                Color tinted = "tint".equals(l.colour)
                        ? AlcLab.gradient(gs, s.value(pre, "tint", n / 2, 0, 0.5f, now) / 100f)
                        : "random".equals(l.colour) ? AlcLab.gradient(gs, (float) (hash(s.seed, 7 + li) + 1) / 2) : null;
                boolean bands = "along".equals(l.colour) && (gs.size() > 2 || tex) && "ribbon".equals(l.type) && n > 1;
                if (bands) {
                    // three or more colours along a ribbon: Steps bands, each a colour of the gradient
                    used = nsteps;
                    for (int k = 0; k < nsteps; k++) {
                        int a = Math.round(k * (n - 1) / (float) nsteps), b = Math.min(n - 1, Math.round((k + 1) * (n - 1) / (float) nsteps) + (tex ? 0 : 1));
                        int m = b - a + 1;
                        paths[k] = new GeneralPath(GeneralPath.WIND_NON_ZERO, m * 2 + 2);
                        AlcLab.ribbon(paths[k], java.util.Arrays.copyOfRange(px, a, b + 1), java.util.Arrays.copyOfRange(py, a, b + 1), m,
                                java.util.Arrays.copyOfRange(half, a, b + 1));
                        cols[k] = AlcLab.gradient(gs, AlcLab.hold(k / (float) (nsteps - 1), gst));
                    }
                } else if ("inward".equals(l.colour) && "ribbon".equals(l.type) && n > 2 && s != drawing) {
                    // Follow shape: rings of the ribbon's own outline, edge to middle
                    GeneralPath whole = new GeneralPath(GeneralPath.WIND_NON_ZERO, n * 2 + 2);
                    AlcLab.ribbon(whole, px, py, n, half);
                    used = ringPaint(s, li, whole, tex, gs, gst, paths, cols, now);
                } else if ("ribbon".equals(l.type)) {
                    if (ink) {
                        inks[0] = AlcInk.line(inkLine(s, px, py, half, n), 0);
                    } else {
                        paths[0] = new GeneralPath(GeneralPath.WIND_NON_ZERO, n * 2 + 2);
                        AlcLab.ribbon(paths[0], px, py, n, half);
                    }
                    cols[0] = tinted != null ? tinted : "along".equals(l.colour) ? gs.get(0) : colour(s, l, gs, 0, 1);
                } else {
                    used = Math.max(1, Math.min(LINE_SLOTS, Math.round(s.value(pre, "count", n / 2, 0, 0.5f, now))));
                    float gap = s.value(pre, "gap", n / 2, 0, 0.5f, now);
                    for (int k = 0; k < used; k++) {
                        paths[k] = new GeneralPath(GeneralPath.WIND_NON_ZERO, n * 2 + 2);
                        cols[k] = tinted != null ? tinted : "along".equals(l.colour) ? gs.get(0) : colour(s, l, gs, k, used);
                    }
                    float fray = s.value(pre, "fray", n / 2, 0, 0.5f, now) * s.scale;
                    ink &= !("along".equals(l.colour) && n > 1 && l.pongs() > 0);   // (Ping pong cuts them up below)
                    if (ink) {
                        java.util.Arrays.fill(paths, null);
                    }
                    if (ink && !(fray > 0 && used > 1)) {
                        AlcInk.Line line = inkLine(s, px, py, half, n);
                        for (int k = 0; k < used; k++) {
                            inks[k] = AlcInk.line(line, (k - (used - 1) / 2f) * gap);
                        }
                    } else if (fray > 0 && used > 1) {
                        // Fray: the strands drift apart and sway, the outer ones most (Silk)
                        for (int k = 0; k < used; k++) {
                            float c = k - (used - 1) / 2f;
                            float[][] q = AlcCopies.strand(px, py, n, c * gap, fray, Math.abs(c) / ((used - 1) / 2f), s.seed, k, s.frayT);
                            if (ink) {
                                inks[k] = AlcInk.line(new AlcInk.Line(q[0], q[1], half, n), 0);
                                continue;
                            }
                            AlcLab.ribbon(paths[k], q[0], q[1], n, half);
                        }
                    } else {
                        AlcLab.lines(paths, px, py, n, used, gap, half);
                    }
                }
                if ("lines".equals(l.type) && "along".equals(l.colour) && n > 1 && l.pongs() > 0) {
                    // Ping pong: Steps stretches of all the lines (a smooth blend only goes one way)
                    float gap = s.value(pre, "gap", n / 2, 0, 0.5f, now), fray = s.value(pre, "fray", n / 2, 0, 0.5f, now) * s.scale;
                    float[][][] all = new float[used][][];
                    for (int i = 0; i < used; i++) {
                        float c = i - (used - 1) / 2f;
                        all[i] = fray > 0 && used > 1 ? AlcCopies.strand(px, py, n, c * gap, fray, Math.abs(c) / ((used - 1) / 2f), s.seed, i, s.frayT) : AlcLab.offset(px, py, n, c * gap);
                    }
                    used = nsteps;
                    for (int k = 0; k < nsteps; k++) {
                        int a = Math.round(k * (n - 1) / (float) nsteps), b = Math.min(n - 1, Math.round((k + 1) * (n - 1) / (float) nsteps) + (tex ? 0 : 1)) + 1;
                        paths[k] = new GeneralPath(GeneralPath.WIND_NON_ZERO);
                        for (float[][] q : all) {
                            AlcLab.ribbon(paths[k], java.util.Arrays.copyOfRange(q[0], a, b), java.util.Arrays.copyOfRange(q[1], a, b), b - a, java.util.Arrays.copyOfRange(half, a, b));
                        }
                        cols[k] = AlcLab.gradient(gs, AlcLab.hold(k / (float) (nsteps - 1), gst));
                    }
                } else if ("along".equals(l.colour) && n > 1 && !bands) {
                    // Gradient start: the first colour holds up to the start, then blends to the end
                    grad = new GradientPaint(px[0] + (px[n - 1] - px[0]) * gst, py[0] + (py[n - 1] - py[0]) * gst, gs.get(0),
                            px[n - 1], py[n - 1], gs.get(gs.size() - 1));
                }
                cost += n * used / 8;
            } else if ("grow".equals(l.type)) {
                glow = new Extra();
                used = growPaint(s, l, li, pre, px0, py0, n, gs, gst, paths, cols, glow, now);
                cost += glow.cost;
            } else if ("cells".equals(l.type)) {
                glow = new Extra();
                used = cellsPaint(s, l, li, pre, null, px0, py0, n, gs, gst, paths, cols, glow, now);
                cost += glow.cost;
            } else if ("contours".equals(l.type)) {
                glow = new Extra();
                used = contoursPaint(s, l, li, pre, null, px0, py0, n, gs, gst, paths, cols, glow, now);
                cost += glow.cost;
            } else if ("emit".equals(l.type)) {
                glow = new Extra();
                used = emitPaint(s, l, li, pre, gs, gst, paths, cols, glow, now);
                cost += glow.cost;
            } else {
                float spacing = s.value(pre, "spacing", n / 2, 0, 0.5f, now);
                float[] where = new float[MAX_MARKS * s.longest];
                int m = AlcLab.marks(px, py, n, spacing, where, where.length);
                boolean stamps = "stamps".equals(l.type);
                GeneralPath u = stamps ? unit(l.shape) : null;
                List<GeneralPath> nib = !stamps && l.nib.length() > 0 ? AlcNib.units(l.nib) : null;
                if (nib != null && nib.isEmpty()) {
                    nib = null;
                }
                boolean steps = !solid(l.colour);
                used = steps ? nsteps : 1;
                boolean alternate = "across".equals(l.colour) || "inward".equals(l.colour);   // marks: your two colours in turn
                boolean tint = "tint".equals(l.colour);           // marks: each where its Tint says
                boolean random = "random".equals(l.colour);       // marks: each a random place on the gradient
                for (int k = 0; k < used; k++) {
                    paths[k] = new GeneralPath();
                    cols[k] = alternate ? AlcLab.gradient(gs, k % 2)
                            : tint ? AlcLab.gradient(gs, k / (float) (nsteps - 1)) : colour(s, l, gs, k, used);
                }
                AlcInk.Marks[] marks = ink ? markInks(stamps, u, nib, used, m, false) : null;
                boolean round = !stamps && nib == null, stretched = false;
                for (int j = 0; j < m; j++) {
                    float along = total <= 0 ? 0.5f : where[j] / total;
                    int i = Math.round(along * (n - 1));
                    float[] at = AlcLab.at(px, py, arc, n, where[j]);
                    float size = s.value(pre, "size", i, j, along, now) * AlcLab.taper(along, taper);
                    float sc = s.value(pre, "scatter", i, j, along, now);
                    float stretch = s.value(pre, "stretch", i, j, along, now);
                    float rough = s.value(pre, "rough", i, j, along, now);
                    long markSeed = s.seed * 31 + li * 1000003L + j;
                    float x = at[0], y = at[1];
                    if (sc > 0) {
                        x += (float) hash(s.seed, j * 3 + 1) * sc;
                        y += (float) hash(s.seed, j * 3 + 2) * sc;
                    }
                    int slot = 0;
                    if (steps) {
                        slot = alternate ? j % 2
                                : tint ? AlcLab.tintSlot(s.value(pre, "tint", i, j, along, now), nsteps)
                                : random ? Math.min(nsteps - 1, (int) ((hash(s.seed, j * 3 + 5) + 1) / 2 * nsteps))
                                : AlcRecipe.isPalette(l.colour) ? paletteSlot(s, l, j, nsteps)
                                : Math.min(nsteps - 1, (int) (AlcLab.hold(along, gradStart(s, pre, i, j, along, now)) * nsteps));
                    }
                    if (marks != null && rough > 0) {
                        marks = null;   // a ragged edge: outlines, from the first mark again
                        j = -1;
                        continue;
                    }
                    if (marks != null && round && stretch != 1 && !stretched) {
                        stretched = true;   // ovals: from the first mark again
                        marks = markInks(false, null, null, used, m, true);
                        j = -1;
                        continue;
                    }
                    if (marks != null) {
                        if (round && !stretched) {
                            marks[slot].dot(x, y, size / 2);
                        } else if (round && stretch == 1) {
                            marks[slot].place(x, y, Math.max(0.5f, size), 1, 0);
                        } else {
                            marks[slot].place(x, y, size, stretch, stamps
                                    ? at[2] + (float) Math.toRadians(s.value(pre, "spin", i, j, along, now) * hash(s.seed, j * 3 + 3)) : at[2]);
                        }
                    } else if (stamps) {
                        float spin = s.value(pre, "spin", i, j, along, now);
                        float a = at[2] + (float) Math.toRadians(spin * hash(s.seed, j * 3 + 3));
                        AlcLab.mark(paths[slot], u, x, y, size, stretch, a, rough, markSeed);
                    } else if (nib != null) {
                        AlcLab.mark(paths[slot], nibFor(nib, l, s.seed, j), x, y, size, stretch, at[2], rough, markSeed);
                    } else if (stretch != 1 || rough > 0) {
                        AlcLab.mark(paths[slot], AlcLab.circleUnit(), x, y, size, stretch, at[2], rough, markSeed);
                    } else {
                        AlcLab.dot(paths[slot], x, y, size / 2);
                    }
                }
                for (int k = 0; marks != null && k < used; k++) {
                    inks[k] = marks[k].ink();
                    paths[k] = null;
                }
                cost += m;
            }
            int alpha = Math.round(Math.max(0, Math.min(255, s.value(pre, "opacity", n / 2, 0, 0.5f, now))));
            Grain gr = grain(s, l, pre, n / 2, now);
            shade(s, l, pre, n / 2, now);
            // the outline follows along / across even when the fill is bands or not drawn
            GradientPaint edgeGrad = edge == null ? null : grad != null ? grad : gradient(px, py, n, l, gs, gst);
            float[] d = move(s, pre, n / 2, now, paths, used, edge);
            grad = shift(grad, d);
            edgeGrad = shift(edgeGrad, d);
            int last = s.slots - 1;
            putSlots(s, li * s.slots, used, paths, glow != null && glow.inks != null ? glow.inks : inks, cols, alpha, grad, gr, glow, d);
            outline(s, li * s.slots + last, li, edge, l, gs, pre, n / 2, alpha, edgeGrad, gr, now);
        }
        return cost;
    }

    // ---------------------------------------------------------------- Cells

    /** how fast a flip wave runs along the stroke (strokes a second), and how long a sparkle lasts (ms) */
    private static final float FLIP_SPEED = 1.4f;
    private static final long SPARKLE_MS = 300;
    private int cellKick = Integer.MIN_VALUE, cellHat = Integer.MIN_VALUE;

    /** a frame: a kick bursts the cells or sends a flip along them, hats light a few, the bass and the level move them */
    private void stepCells(float dt, long now) {
        int k = audio.getKickCount(), h = audio.getHatCount();
        boolean kick = cellKick != Integer.MIN_VALUE && k != cellKick, hat = cellHat != Integer.MIN_VALUE && h != cellHat;
        cellKick = k;
        cellHat = h;
        boolean music = audio.getLevel() > 0.02f;
        for (Stroke s : live) {
            if (s.cellPlan == null || held(s)) {
                continue;
            }
            AlcRecipe r = s.recipe;
            for (int li = 0; li < r.layers.length; li++) {
                AlcRecipe.Layer l = r.layers[li];
                if (!l.on || !"cells".equals(l.type) || s.cellPlan[li] == null) {
                    continue;
                }
                String pre = "L" + (li + 1) + ".";
                int mid = s.n / 2;
                if (s.value(pre, "burst", mid, 0, 0.5f, now) > 0) {
                    if (kick) {
                        s.cellBurst[li] = 1;
                    } else if (s.cellBurst[li] > 0) {
                        float back = s.value(pre, "back", mid, 0, 0.5f, now) / 100f;
                        s.cellBurst[li] *= (float) Math.exp(-dt * (1 + back * 6));
                        if (s.cellBurst[li] < 0.002f) {
                            s.cellBurst[li] = 0;
                        }
                    }
                    s.growDirty |= s.cellBurst[li] > 0 || kick;
                }
                if (s.value(pre, "flip", mid, 0, 0.5f, now) > 0) {
                    if (kick && Float.isNaN(s.cellFlip[li])) {
                        s.cellFlip[li] = 0;
                    } else if (!Float.isNaN(s.cellFlip[li])) {
                        s.cellFlip[li] += dt * FLIP_SPEED;
                        if (s.cellFlip[li] > 1 + AlcCells.FLIP_SPAN) {
                            s.cellFlip[li] = Float.NaN;
                        }
                    }
                    s.growDirty |= !Float.isNaN(s.cellFlip[li]);
                }
                if (hat && s.value(pre, "sparkle", mid, 0, 0.5f, now) > 0) {
                    s.cellLit[li] = now;
                }
                s.growDirty |= now - s.cellLit[li] < SPARKLE_MS + 40;
                // the bass and the level move it while the music plays
                s.growDirty |= music && (s.value(pre, "swell", mid, 0, 0.5f, now) > 0 || s.value(pre, "wobble", mid, 0, 0.5f, now) > 0);
            }
        }
    }

    /**
     * Cells: cut the region (the band along the stroke, or the loop's own region) into cells (again only
     * when what they are cut from changed), then lay them out moved by the music, in the layer's colours;
     * the sparkle into x. Its slots used.
     */
    private int cellsPaint(Stroke s, AlcRecipe.Layer l, int li, String pre, Area region, float[] px, float[] py, int n, List<Color> gs,
            float gst, GeneralPath[] paths, Color[] cols, Extra x, long now) {
        int mid = n / 2;
        AlcCells.Params p = new AlcCells.Params();
        p.pattern = l.pattern;
        p.size = s.value(pre, "size", mid, 0, 0.5f, now);
        p.gap = s.value(pre, "seam", mid, 0, 0.5f, now);
        p.angle = s.value(pre, "angle", mid, 0, 0.5f, now);
        p.focus = s.value(pre, "focus", mid, 0, 0.5f, now);
        p.seed = s.seed * 37 + li;
        float bandW = s.value(pre, "band", mid, 0, 0.5f, now);
        // while drawing it is cut again every few points, not every one
        long sig = region != null ? System.identityHashCode(region) : (s == drawing ? n - n % 4 : n);
        for (float v : new float[]{p.size, p.gap, p.angle, p.focus, region != null ? 0 : bandW}) {
            sig = sig * 1000003L + Float.floatToIntBits(v);
        }
        sig = sig * 31 + l.pattern.hashCode();
        List<AlcCells.Cell> plan = s.cellPlan[li];
        if (plan == null || s.cellSig[li] != sig) {
            Area reg = region != null ? region : AlcCells.band(px, py, n, bandW * s.scale);
            plan = AlcCells.plan(reg, px, py, n, p);
            s.cellPlan[li] = plan;
            s.cellSig[li] = sig;
        }
        AlcCells.Motion m = new AlcCells.Motion();
        m.burst = s.cellBurst[li] * s.value(pre, "burst", mid, 0, 0.5f, now) / 100f;
        m.flipHead = s.cellFlip[li];
        float flip = s.value(pre, "flip", mid, 0, 0.5f, now) / 100f;
        boolean music = audio.getLevel() > 0.02f;
        m.swell = music ? Math.min(1, audio.getBass()) * s.value(pre, "swell", mid, 0, 0.5f, now) / 100f : 0;
        m.gap = p.gap;
        float wobble = music ? s.value(pre, "wobble", mid, 0, 0.5f, now) / 100f * Math.min(1, audio.getLevel() * 2.5f) : 0;
        m.time = (now - s.born) / 1000f;
        String style = l.cellStyle;
        boolean strings = "strings".equals(style), mesh = "mesh".equals(style);
        m.wobble = strings ? 0 : wobble;
        String c = l.colour;
        boolean steps = !solid(c);
        float vary = s.value(pre, "vary", mid, 0, 0.5f, now) / 100f;
        int last = s.slots - 1;
        boolean shades = !steps && vary > 0;   // a solid colour, varied: shades of it
        int used = steps || shades ? Math.max(1, Math.min(s.steps, last - 1)) : 1;
        boolean byPlace = "along".equals(c) || "inward".equals(c) || "spectrum".equals(c);
        boolean alternate = "across".equals(c), tint = "tint".equals(c), random = "random".equals(c);
        Color solidC = steps ? null : colour(s, l, gs, 0, 1);
        float[] hsb = solidC == null ? null : Color.RGBtoHSB(solidC.getRed(), solidC.getGreen(), solidC.getBlue(), null);
        for (int k = 0; k < used; k++) {
            paths[k] = new GeneralPath(GeneralPath.WIND_NON_ZERO);
            float f = k / (float) Math.max(1, used - 1);
            cols[k] = shades ? Color.getHSBColor(hsb[0] + (f * 2 - 1) * vary * 0.04f,
                    Math.max(0, Math.min(1, hsb[1] - Math.abs(f * 2 - 1) * vary * 0.2f)),
                    Math.max(0, Math.min(1, hsb[2] + (f * 2 - 1) * vary * 0.35f)))
                    : !steps ? solidC
                    : alternate ? AlcLab.gradient(gs, k % 2)
                    : tint ? AlcLab.gradient(gs, f)
                    : byPlace ? AlcLab.gradient(gs, AlcLab.hold(f, gst))
                    : colour(s, l, gs, k, used);
        }
        float w = Math.max(0.25f, s.value(pre, "width", mid, 0, 0.5f, now));
        float amp = wobble * 8 * s.scale;
        int harmonic = 1;
        if (strings) {
            float conf = audio.getPitchConfidence();
            // a low note bows each string once, a high one makes up to three humps, each smaller
            harmonic = 1 + Math.round((conf > 0.5f ? audio.getPitchNormalized() : audio.getBrightness()) * 2);
            amp /= harmonic;
        }
        float sparkle = s.value(pre, "sparkle", mid, 0, 0.5f, now) / 100f;
        long since = now - s.cellLit[li];
        GeneralPath lit = sparkle > 0 && since < SPARKLE_MS ? new GeneralPath(GeneralPath.WIND_NON_ZERO) : null;
        java.util.Set<Long> seen = strings ? new java.util.HashSet<Long>() : null;
        for (int j = 0; j < plan.size(); j++) {
            AlcCells.Cell cell = plan.get(j);
            int slot = 0;
            if (used > 1) {
                slot = shades || random ? Math.min(used - 1, (int) (cell.shade * used))
                        : alternate ? j % 2
                        : tint ? AlcLab.tintSlot(s.value(pre, "tint", mid, j, cell.along, now), used)
                        : AlcRecipe.isPalette(c) ? paletteSlot(s, l, j, used)
                        : byPlace ? Math.min(used - 1, (int) (AlcLab.hold(cell.along, gst) * used))
                        : j % used;
            }
            boolean flips = flip > 0 && AlcCells.flips(cell, s.seed, flip);
            if (strings) {
                AlcCells.strings(cell, w / 2, amp, harmonic, m.time, seen, paths[slot]);
                AlcCells.points(cell, w * 1.2f, paths[slot]);
            } else {
                AlcCells.add(cell, m, flips, paths[slot]);
            }
            if (lit != null && AlcCells.sparkles(cell, s.cellLit[li] + s.seed, sparkle)) {
                AlcCells.add(cell, m, flips, lit);
            }
        }
        if (mesh) {
            x.width = w;
        }
        if (lit != null) {
            Color base = cols[0];
            x.path = lit;
            x.c = new Color((base.getRed() + 255 * 3) / 4, (base.getGreen() + 255 * 3) / 4, (base.getBlue() + 255 * 3) / 4);
            x.alpha = Math.round(255 * (1 - since / (float) SPARKLE_MS));
        }
        x.cost = plan.size() / 8 + 1;
        return used;
    }

    // ---------------------------------------------------------------- Path shapers

    private int pathKick = Integer.MIN_VALUE;
    private float[] pathWave;

    /**
     * a frame: a stroke whose path moves with the music (Scope, Comb; Glitch on a kick) is laid out again, and so is one
     * whose copies spin, whose inchworm crawls or whose strands sway (Fray)
     */
    private void stepPath(float dt, long now) {
        int k = audio.getKickCount();
        boolean kick = pathKick != Integer.MIN_VALUE && k != pathKick;
        pathKick = k;
        float level = audio.getLevel();
        boolean music = level > 0.02f;
        for (Stroke s : live) {
            AlcRecipe r = s.recipe;
            if (held(s)) {
                continue;
            }
            int mid = s.n / 2;
            if (AlcRecipe.livePath(r)) {
                boolean moves = music && (s.value("path.scope", mid, 0, 0.5f, now) > 0 || s.value("path.comb", mid, 0, 0.5f, now) > 0);
                s.growDirty |= moves || kick && s.value("path.glitch", mid, 0, 0.5f, now) > 0;
            }
            if ("spin".equals(r.copyKind) && AlcRecipe.copies(r) > 0) {
                float turn = s.value("path.turn", mid, 0, 0.5f, now), kt = s.value("path.kickturn", mid, 0, 0.5f, now);
                if (kick && kt > 0) {
                    s.spinTo += kt;
                }
                s.spin += turn * dt;
                s.spinTo += turn * dt;
                float was = s.spin;
                s.spin += (s.spinTo - s.spin) * (1 - (float) Math.exp(-dt * 8));
                s.growDirty |= turn != 0 || Math.abs(s.spin - was) > 0.01f;
            }
            float crawl = s.value("path.crawl", mid, 0, 0.5f, now);
            if (crawl > 0 && s != drawing) {
                float len = Math.min(1, crawl / 100f);
                if (s.worm == null) {
                    s.worm = new AlcCopies.Worm();
                    s.worm.reset(len);
                }
                float h = s.worm.head, t = s.worm.tail, inch = s.value("path.inch", mid, 0, 0.5f, now);
                if ("inch".equals(r.crawlMode)) {
                    s.worm.step(dt, kick, len, inch / 100f);
                } else if ("bounce".equals(r.crawlMode)) {
                    s.worm.bounce(dt, len, AlcCopies.travel(inch, audio.getBpm()));
                } else {
                    s.worm.glide(dt, len, AlcCopies.travel(inch, audio.getBpm()));   // glide and comet
                }
                s.growDirty |= Math.abs(s.worm.head - h) > 1e-4f || Math.abs(s.worm.tail - t) > 1e-4f;
            }
            if (music && frays(s)) {
                s.frayT += dt * (0.3f + 2 * level);
                s.growDirty = true;
            }
        }
    }

    /** a lines layer of the stroke has Fray */
    private boolean frays(Stroke s) {
        AlcRecipe r = s.recipe;
        for (int li = 0; li < r.layers.length; li++) {
            if (r.layers[li].on && "lines".equals(r.layers[li].type) && (r.get("L" + (li + 1) + ".fray") > 0 || !r.wiresFor("L" + (li + 1) + ".fray").isEmpty())) {
                return true;
            }
        }
        return false;
    }

    /** the stroke's copies this frame (null when it has none) */
    private AlcCopies.Set copySet(Stroke s) {
        AlcRecipe r = s.recipe;
        int c = AlcRecipe.copies(r);
        if (c <= 0) {
            return null;
        }
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (int i = 0; i < s.n; i++) {
            minX = Math.min(minX, s.xs[i]);
            maxX = Math.max(maxX, s.xs[i]);
            minY = Math.min(minY, s.ys[i]);
            maxY = Math.max(maxY, s.ys[i]);
        }
        if (s.n < 1) {
            return null;
        }
        long now = System.currentTimeMillis();
        int mid = s.n / 2;
        return new AlcCopies.Set(r.copyKind, c, canvas.getWidth() / 2.0, canvas.getHeight() / 2.0, (minX + maxX) / 2.0, (minY + maxY) / 2.0, s.spin,
                s.value("path.rowstep", mid, 0, 0.5f, now) * s.scale, s.value("path.rowangle", mid, 0, 0.5f, now), s.value("path.rowscale", mid, 0, 0.5f, now));
    }

    /** the path after the shapers: Grid, Route, Scrawl, then Scope, Comb and Glitch across it (n points in, n out) */
    private float[][] shapePath(Stroke s, float[] x, float[] y, int n, long now) {
        AlcRecipe r = s.recipe;
        int mid = n / 2;
        float grid = s.value("path.grid", mid, 0, 0.5f, now) * s.scale;
        float scrawl = s.value("path.scrawl", mid, 0, 0.5f, now) * s.scale;
        float scope = s.value("path.scope", mid, 0, 0.5f, now) * s.scale;
        float comb = s.value("path.comb", mid, 0, 0.5f, now) * s.scale;
        float glitch = s.value("path.glitch", mid, 0, 0.5f, now) * s.scale;
        boolean crawls = s.worm != null && s != drawing && s.value("path.crawl", mid, 0, 0.5f, now) > 0;
        if (grid <= 0 && "free".equals(r.route) && scrawl <= 0 && scope <= 0 && comb <= 0 && glitch <= 0 && !crawls) {
            return new float[][]{x, y};
        }
        AlcPathShape.snap(x, y, n, grid);
        if (!"free".equals(r.route)) {
            float[][] q = AlcPathShape.route(x, y, n, r.route, grid > 0 ? grid : 16 * s.scale);
            x = q[0];
            y = q[1];
        }
        AlcPathShape.scrawl(x, y, n, scrawl, s.seed);
        if (crawls) {
            // the inchworm: only its window of the stroke, the stroke's points spread over it
            float[][] q = AlcCopies.window(x, y, n, s.worm.tail, s.worm.head);
            x = q[0];
            y = q[1];
        }
        if (scope > 0 || comb > 0 || glitch > 0) {
            float[] off = new float[n];
            boolean music = audio.getLevel() > 0.02f;
            if (scope > 0 && music) {
                pathWave = audio.getWaveform(pathWave);
                float[] o = AlcPathShape.scope(n, pathWave, scope);
                for (int i = 0; i < n; i++) {
                    off[i] += o[i];
                }
            }
            if (comb > 0 && music) {
                int b = audio.getBandCount();
                float[] bands = new float[Math.max(1, b)];
                for (int i = 0; i < b; i++) {
                    bands[i] = audio.getBand(i);
                }
                float[] o = AlcPathShape.comb(x, y, n, bands, comb);
                for (int i = 0; i < n; i++) {
                    off[i] += o[i];
                }
            }
            if (glitch > 0) {
                float[] o = AlcPathShape.glitch(x, y, n, glitch, s.value("path.slice", mid, 0, 0.5f, now) * s.scale, s.seed, audio.getKickCount());
                for (int i = 0; i < n; i++) {
                    off[i] += o[i];
                }
            }
            AlcPathShape.across(x, y, n, off);
        }
        return new float[][]{x, y};
    }

    // ---------------------------------------------------------------- Emit

    /** how long a hat lights twinkling particles (ms) */
    private static final long TWINKLE_MS = 150;
    private int emitKick = Integer.MIN_VALUE, emitSnare = Integer.MIN_VALUE, emitHat = Integer.MIN_VALUE;
    private long emitHatAt;

    /** an emit layer's settings this frame */
    private static AlcEmit.Params emitParams(Stroke s, AlcRecipe.Layer l, String pre, long now) {
        int mid = s.n / 2;
        AlcEmit.Params p = new AlcEmit.Params();
        p.aim = l.aim;
        p.speed = s.value(pre, "speed", mid, 0, 0.5f, now) * s.scale;
        p.fan = s.value(pre, "fan", mid, 0, 0.5f, now);
        p.gravity = s.value(pre, "gravity", mid, 0, 0.5f, now);
        p.drag = s.value(pre, "drag", mid, 0, 0.5f, now);
        p.life = s.value(pre, "lifetime", mid, 0, 0.5f, now);
        p.size = s.value(pre, "size", mid, 0, 0.5f, now) * s.scale;
        p.sizeVary = s.value(pre, "sizevar", mid, 0, 0.5f, now);
        p.spin = s.value(pre, "spin", mid, 0, 0.5f, now);
        p.growth = s.value(pre, "growth", mid, 0, 0.5f, now);
        p.swirl = s.value(pre, "swirl", mid, 0, 0.5f, now);
        p.settle = s.value(pre, "settle", mid, 0, 0.5f, now);
        return p;
    }

    /** a frame: each emit layer throws particles on its hits, while drawn or steadily, and they fly on */
    private void stepEmit(float dt, long now) {
        int k = audio.getKickCount(), sn = audio.getSnareCount(), h = audio.getHatCount();
        boolean first = emitKick == Integer.MIN_VALUE;
        boolean kick = !first && k != emitKick, snare = !first && sn != emitSnare, hat = !first && h != emitHat;
        emitKick = k;
        emitSnare = sn;
        emitHat = h;
        if (hat) {
            emitHatAt = now;
        }
        float level = Math.min(1, audio.getLevel() * 2.5f);
        for (Stroke s : live) {
            if (s.swarms == null || held(s)) {
                continue;
            }
            AlcRecipe r = s.recipe;
            for (int li = 0; li < r.layers.length; li++) {
                AlcRecipe.Layer l = r.layers[li];
                if (!l.on || !"emit".equals(l.type)) {
                    continue;
                }
                String pre = "L" + (li + 1) + ".";
                AlcEmit.Swarm sw = s.swarms[li];
                AlcEmit.Params p = emitParams(s, l, pre, now);
                String on = l.emitOn;
                int count = 0;
                boolean atPen = false;
                if ("drawing".equals(on)) {
                    if (s == drawing) {
                        count = AlcEmit.owed(sw, s.value(pre, "rate", s.n / 2, 0, 0.5f, now), dt);
                        atPen = true;
                    }
                } else if ("steady".equals(on)) {
                    count = AlcEmit.owed(sw, s.value(pre, "rate", s.n / 2, 0, 0.5f, now) * (0.2f + 0.8f * level), dt);
                } else if ("kick".equals(on) && kick || "snare".equals(on) && snare || "hats".equals(on) && hat
                        || "beat".equals(on) && (kick || snare || hat)) {
                    count = Math.round(s.value(pre, "amount", s.n / 2, 0, 0.5f, now));
                }
                if (count > 0 && s.n > 0) {
                    AlcEmit.emit(sw, s.xs, s.ys, s.n, count, atPen, p);   // from the stroke (a filled loop: its outline)
                }
                boolean flying = !sw.live.isEmpty();
                if (flying) {
                    AlcEmit.step(sw, dt, p);
                }
                boolean twinkling = s.value(pre, "twinkle", s.n / 2, 0, 0.5f, now) > 0 && now - emitHatAt < TWINKLE_MS + 40;
                s.growDirty |= flying || count > 0 || twinkling;
            }
        }
    }

    /**
     * Emit: the layer's particles, flying and settled, as dots, sparks, stamps or puffs in the layer's
     * colours (with Fade, the slots are age bands, each fainter); those a hat lit into x. Its slots used.
     */
    private int emitPaint(Stroke s, AlcRecipe.Layer l, int li, String pre, List<Color> gs, float gst, GeneralPath[] paths, Color[] cols,
            Extra x, long now) {
        AlcEmit.Swarm sw = s.swarms[li];
        AlcEmit.Params p = emitParams(s, l, pre, now);
        int mid = s.n / 2;
        int last = s.slots - 1;
        // every slot is made with the stroke (and so is in its undo step), particles or not
        int used = Math.max(1, Math.min(s.steps, last - 1));
        String c = l.colour;
        boolean steps = !solid(c);
        float fade = s.value(pre, "fade", mid, 0, 0.5f, now) / 100f;
        boolean bands = fade > 0;
        boolean byPlace = "along".equals(c) || "spectrum".equals(c), inward = "inward".equals(c), alternate = "across".equals(c);
        boolean puffs = "puffs".equals(l.particle);
        x.slotAlpha = new float[used];
        for (int k = 0; k < used; k++) {
            paths[k] = new GeneralPath(GeneralPath.WIND_NON_ZERO);
            float f = k / (float) Math.max(1, used - 1);
            cols[k] = !steps ? colour(s, l, gs, 0, 1)
                    : alternate && !bands ? AlcLab.gradient(gs, k % 2)
                    : bands || byPlace || inward || "tint".equals(c) ? AlcLab.gradient(gs, AlcLab.hold(f, gst))
                    : colour(s, l, gs, k, used);
            float a = bands ? 1 - fade * (k + 0.5f) / used : 1;
            x.slotAlpha[k] = Math.max(0, a) * (puffs ? 0.3f : 1);   // puffs: faint, so they build up where they overlap
        }
        GeneralPath unit = "stamps".equals(l.particle) ? unit(l.shape) : null;
        float stretch = s.value(pre, "stretch", mid, 0, 0.5f, now);
        float twinkle = s.value(pre, "twinkle", mid, 0, 0.5f, now) / 100f;
        boolean lit = twinkle > 0 && now - emitHatAt < TWINKLE_MS;
        GeneralPath bright = new GeneralPath(GeneralPath.WIND_NON_ZERO);
        int hatKey = emitHat;
        AlcInk.Marks[] ms = null;
        AlcInk.Marks brightMs = null;
        if (inks(s, hasGrain(l))) {
            ms = new AlcInk.Marks[used];
            for (int k = 0; k < used && ms != null; k++) {
                ms[k] = AlcInk.particles(l.particle, unit, (sw.live.size() + sw.keptN) / used + 8);
                if (ms[k] == null) {
                    ms = null;   // a stamp only an outline can draw
                }
            }
            brightMs = ms != null && lit ? AlcInk.particles(l.particle, unit, 32) : null;
        }
        // the settled marks: where they stopped, at full strength
        for (int i = 0; i < sw.keptN; i++) {
            int o = i * 6;
            float along = sw.kept[o + 4], hash = sw.kept[o + 5];
            int slot = bands ? 0 : slotFor(c, byPlace, inward, alternate, along, 1, hash, i, used);
            if (ms != null) {
                ms[slot].particle(sw.kept[o], sw.kept[o + 1], sw.kept[o + 2], sw.kept[o + 3], 0, 0, stretch);
                if (lit && twinkles(hash, hatKey, twinkle)) {
                    brightMs.particle(sw.kept[o], sw.kept[o + 1], sw.kept[o + 2], sw.kept[o + 3], 0, 0, stretch);
                }
                continue;
            }
            AlcEmit.mark(paths[slot], l.particle, unit, sw.kept[o], sw.kept[o + 1], sw.kept[o + 2], sw.kept[o + 3], 0, 0, stretch);
            if (lit && twinkles(hash, hatKey, twinkle)) {
                AlcEmit.mark(bright, l.particle, unit, sw.kept[o], sw.kept[o + 1], sw.kept[o + 2], sw.kept[o + 3], 0, 0, stretch);
            }
        }
        for (int i = 0; i < sw.live.size(); i++) {
            AlcEmit.P q = sw.live.get(i);
            float f = Math.min(1, q.age / q.life);
            float size = AlcEmit.size(q, p, f) * (bands ? 1 : Math.min(1, (1 - f) * 4));
            int slot = bands ? Math.min(used - 1, (int) (f * used)) : slotFor(c, byPlace, inward, alternate, q.along, f, q.hash, i, used);
            if (ms != null) {
                ms[slot].particle(q.x, q.y, size, q.angle, q.vx, q.vy, stretch);
                if (lit && twinkles(q.hash, hatKey, twinkle)) {
                    brightMs.particle(q.x, q.y, size * 1.3f, q.angle, q.vx, q.vy, stretch);
                }
                continue;
            }
            AlcEmit.mark(paths[slot], l.particle, unit, q.x, q.y, size, q.angle, q.vx, q.vy, stretch);
            if (lit && twinkles(q.hash, hatKey, twinkle)) {
                AlcEmit.mark(bright, l.particle, unit, q.x, q.y, size * 1.3f, q.angle, q.vx, q.vy, stretch);
            }
        }
        if (ms != null) {
            x.inks = new AlcInk[used];
            for (int k = 0; k < used; k++) {
                x.inks[k] = ms[k].ink();
                paths[k] = null;
            }
            x.ink = brightMs == null ? null : brightMs.ink();
        }
        Color b = cols[0];
        x.path = bright;
        x.c = new Color((b.getRed() + 255 * 3) / 4, (b.getGreen() + 255 * 3) / 4, (b.getBlue() + 255 * 3) / 4);
        x.alpha = lit ? Math.round(255 * (1 - (now - emitHatAt) / (float) TWINKLE_MS)) : 0;
        x.cost = (sw.live.size() + sw.keptN / 4) / 40 + 1;
        return used;
    }

    /** an emit particle's colour slot, without Fade: by where it was born, its age, in turn, or its own */
    private static int slotFor(String c, boolean byPlace, boolean inward, boolean alternate, float along, float age, float hash, int i, int used) {
        if (used <= 1) {
            return 0;
        }
        int k = byPlace ? (int) (along * used) : inward ? (int) (age * used) : alternate ? i % 2 : (int) (hash * used);
        return Math.max(0, Math.min(used - 1, k));
    }

    /** a particle a hat lights (Twinkle: up to 40% of them, different ones each hat) */
    private static boolean twinkles(float hash, int hat, float twinkle) {
        float h = (hash * 7.13f + hat * 0.618f) % 1f;
        return h < twinkle * 0.4f;
    }

    // ---------------------------------------------------------------- Contours

    private int contKick = Integer.MIN_VALUE;

    /** a frame: the lines roll and step out on the kicks, the top set turns on its own and stretches on a kick */
    private void stepContours(float dt, long now) {
        int k = audio.getKickCount();
        boolean kick = contKick != Integer.MIN_VALUE && k != contKick;
        contKick = k;
        float level = audio.getLevel();
        boolean music = level > 0.02f;
        for (Stroke s : live) {
            if (s.contPlan == null || held(s)) {
                continue;
            }
            AlcRecipe r = s.recipe;
            for (int li = 0; li < r.layers.length; li++) {
                AlcRecipe.Layer l = r.layers[li];
                if (!l.on || !"contours".equals(l.type) || s.contPlan[li] == null) {
                    continue;
                }
                String pre = "L" + (li + 1) + ".";
                int mid = s.n / 2;
                float push = s.value(pre, "push", mid, 0, 0.5f, now) / 100f, roll = s.value(pre, "roll", mid, 0, 0.5f, now) / 100f;
                float moire = s.value(pre, "moire", mid, 0, 0.5f, now), drift = s.value(pre, "drift", mid, 0, 0.5f, now) / 100f;
                float snap = s.value(pre, "snap", mid, 0, 0.5f, now);
                boolean moved = false;
                if (kick && push > 0) {
                    s.contTarget[li] += push;
                }
                if (roll > 0 && music) {
                    s.contTarget[li] += dt * roll * 1.5f * (0.3f + 0.7f * Math.min(1, level * 2.5f));
                }
                float gap = s.contTarget[li] - s.contPhase[li];
                if (Math.abs(gap) > 1e-4f) {
                    // eases to where the kicks and the roll put it
                    s.contPhase[li] += gap * Math.min(1, dt * 10);
                    moved = true;
                }
                if (moire > 0) {
                    if (drift > 0) {
                        s.contTurn[li] += dt * drift * 0.12f;
                        moved = true;
                    }
                    if (kick && snap > 0) {
                        s.contSnap[li] = 1;
                    } else if (s.contSnap[li] > 0) {
                        s.contSnap[li] *= (float) Math.exp(-dt * 6);
                        if (s.contSnap[li] < 0.002f) {
                            s.contSnap[li] = 0;
                        }
                        moved = true;
                    }
                }
                moved |= music && (s.value(pre, "swell", mid, 0, 0.5f, now) > 0 || moire > 0 && s.value(pre, "sway", mid, 0, 0.5f, now) > 0);
                s.growDirty |= moved || kick && (push > 0 || moire > 0 && snap > 0);
            }
        }
    }

    /**
     * Contours: the field over the region (the band along the stroke, or the loop's own region; made
     * again only when what it is made from changed), its lines traced as the music moves them, in the
     * layer's colours, every Index-th heavier into x. Its slots used.
     */
    private int contoursPaint(Stroke s, AlcRecipe.Layer l, int li, String pre, Area region, float[] px, float[] py, int n, List<Color> gs,
            float gst, GeneralPath[] paths, Color[] cols, Extra x, long now) {
        int mid = n / 2;
        AlcContours.Params p = new AlcContours.Params();
        p.field = l.field;
        p.spacing = s.value(pre, "spacing", mid, 0, 0.5f, now) * s.scale;
        p.angle = s.value(pre, "angle", mid, 0, 0.5f, now);
        p.rough = s.value(pre, "rough", mid, 0, 0.5f, now);
        p.seed = s.seed * 41 + li;
        float bandW = s.value(pre, "band", mid, 0, 0.5f, now) * s.scale;
        long sig = region != null ? System.identityHashCode(region) : (s == drawing ? n - n % 4 : n);
        for (float v : new float[]{p.spacing, p.angle, p.rough, region != null ? 0 : bandW}) {
            sig = sig * 1000003L + Float.floatToIntBits(v);
        }
        sig = sig * 31 + l.field.hashCode();
        AlcContours.Grid g = s.contPlan[li];
        if (g == null || s.contSig[li] != sig) {
            g = AlcContours.plan(region, px, py, n, bandW, p);
            s.contPlan[li] = g;
            s.contSig[li] = sig;
        }
        boolean music = audio.getLevel() > 0.02f;
        float bass = music ? Math.min(1, audio.getBass()) : 0;
        AlcContours.Motion m = new AlcContours.Motion();
        m.phase = s.contPhase[li];
        m.swell = bass * s.value(pre, "swell", mid, 0, 0.5f, now) / 100f;
        float moire = s.value(pre, "moire", mid, 0, 0.5f, now) / 100f;
        if (moire > 0) {
            m.top = true;
            float sway = s.value(pre, "sway", mid, 0, 0.5f, now) / 100f, snap = s.value(pre, "snap", mid, 0, 0.5f, now) / 100f;
            m.turn = (float) Math.toRadians(moire * 6 + sway * bass * 4) + s.contTurn[li];
            m.scale = 1 + moire * 0.04f + snap * s.contSnap[li] * 0.06f;
        }
        String c = l.colour;
        boolean steps = !solid(c);
        int last = s.slots - 1;
        int used = steps ? Math.max(1, Math.min(s.steps, last - 1)) : 1;
        boolean byPlace = "along".equals(c) || "spectrum".equals(c);
        boolean inward = "inward".equals(c), alternate = "across".equals(c), tint = "tint".equals(c), random = "random".equals(c);
        for (int k = 0; k < used; k++) {
            paths[k] = new GeneralPath(GeneralPath.WIND_NON_ZERO);
            float f = k / (float) Math.max(1, used - 1);
            cols[k] = !steps ? colour(s, l, gs, 0, 1)
                    : alternate ? AlcLab.gradient(gs, k % 2)
                    : tint || byPlace || inward ? AlcLab.gradient(gs, AlcLab.hold(f, gst))
                    : colour(s, l, gs, k, used);
        }
        int by = byPlace ? AlcContours.BY_ALONG : inward ? AlcContours.BY_DEPTH : random ? AlcContours.BY_RANDOM : AlcContours.BY_LEVEL;
        int index = Math.round(s.value(pre, "index", mid, 0, 0.5f, now));
        GeneralPath heavy = new GeneralPath(GeneralPath.WIND_NON_ZERO);
        int pieces = AlcContours.trace(g, m, used, by, index, s.seed, paths, index > 0 ? heavy : null);
        float w = Math.max(0.25f, s.value(pre, "width", mid, 0, 0.5f, now));
        x.width = w;
        x.extraWidth = w * 2.2f;
        x.path = heavy;
        x.c = cols[0];
        x.alpha = 255;
        x.cost = pieces / 60 + 1;
        return used;
    }

    // ---------------------------------------------------------------- Grow

    /** a grow layer's glow or a cells layer's sparkle as last laid out: its shape, colour and strength; the
     *  layer's cost; and the line width its slots are drawn with (NaN: filled) */
    private static final class Extra {

        GeneralPath path;
        Color c;
        int alpha, cost;
        /** the slots' line width, and the extra's own (NaN: filled) */
        float width = Float.NaN, extraWidth = Float.NaN;
        /** each slot's share of the layer's opacity (null: all of it) */
        float[] slotAlpha;
        /** the slots, and the extra, as ink (null: outlines) */
        AlcInk[] inks;
        AlcInk ink;
    }

    /** The new engine is on and can take this layer's lines and marks as they are; if not, they are outlines as always */
    private static boolean inks(Stroke s, boolean tex) {
        return AlcInk.wanted() && !tex && s.rest == null && s.run == null && AlcRecipe.copies(s.recipe) == 0;
    }

    /** The points as ink keeps them (its own, where they could still change) */
    private static AlcInk.Line inkLine(Stroke s, float[] px, float[] py, float[] half, int n) {
        return new AlcInk.Line(px == s.xs ? java.util.Arrays.copyOf(px, n) : px, py == s.ys ? java.util.Arrays.copyOf(py, n) : py, half, n);
    }

    /** Somewhere to collect each slot's marks; null: this shape needs outlines */
    private static AlcInk.Marks[] markInks(boolean stamps, GeneralPath u, List<GeneralPath> nib, int used, int m, boolean ovals) {
        if (stamps && u == null || nib != null && nib.size() != 1) {
            return null;
        }
        AlcInk.Marks[] out = new AlcInk.Marks[used];
        for (int k = 0; k < used; k++) {
            int room = m / used + 4;
            out[k] = stamps ? AlcInk.units(u, room) : nib != null ? AlcInk.units(nib.get(0), room) : ovals ? AlcInk.rounds(room) : AlcInk.dots(room);
            if (out[k] == null) {
                return null;
            }
        }
        return out;
    }

    /**
     * Put a grow or cells layer's slots: the colours, then its extra (the glow or the sparkle) in the slot
     * after them - always a shape, empty when unlit, so it is made with the stroke and undoes with it.
     */
    private void putSlots(Stroke s, int base, int used, GeneralPath[] paths, AlcInk[] inks, Color[] cols, int alpha, GradientPaint grad, Grain gr,
            Extra x, float[] d) {
        int last = s.slots - 1;
        if (x != null && x.path != null && d != null) {
            x.path.transform(AffineTransform.getTranslateInstance(d[0], d[1]));
        }
        AffineTransform by = d == null ? null : AffineTransform.getTranslateInstance(d[0], d[1]);
        for (int k = 0; k < last; k++) {
            if (x != null && k == used && x.ink != null) {
                put(s, new Put(s, base + k, null, by == null ? x.ink : x.ink.moved(by, 1), x.c, Math.round(x.alpha * alpha / 255f), null, gr, Float.NaN), true);
                continue;
            }
            if (x != null && k == used) {
                put(s, base + k, x.path != null ? x.path : new GeneralPath(), x.c != null ? x.c : cols[0],
                        Math.round(x.alpha * alpha / 255f), null, gr, x.extraWidth);
                continue;
            }
            if (x != null && !Float.isNaN(x.width) && k < used) {
                put(s, base + k, paths[k], cols[k], alpha, grad, gr, x.width);
                continue;
            }
            int a = x != null && x.slotAlpha != null && k < x.slotAlpha.length ? Math.round(alpha * x.slotAlpha[k]) : alpha;
            AlcInk ink = inks == null || k >= used ? null : inks[k];
            if (ink != null) {
                put(s, new Put(s, base + k, null, by == null ? ink : ink.moved(by, 1), cols[k], a, grad, gr, Float.NaN), true);
                continue;
            }
            put(s, base + k, k < used ? paths[k] : null, cols[k], a, grad, gr);
        }
    }

    /** the glow's band, px of growth clock, and how fast its head runs out (at least, px a second) */
    private static final float GLOW_BAND = 40, GLOW_SPEED = 600;
    /** most points of other strokes a Threads plan senses */
    private static final int SEEK_POINTS = 4000;
    private int growKick = Integer.MIN_VALUE;

    /** a frame: each grow stroke's clock runs on with the music; a kick sends a glow out along it */
    private void stepGrow(float dt, long now) {
        int k = audio.getKickCount();
        boolean kick = growKick != Integer.MIN_VALUE && k != growKick;
        growKick = k;
        float level = Math.min(1, audio.getLevel() * 2.5f), bass = Math.min(1, audio.getBass());
        for (Stroke s : live) {
            if (s.growPlan == null || held(s)) {
                continue;   // no grow layer, or Hush's Hold: it holds still
            }
            AlcRecipe r = s.recipe;
            for (int li = 0; li < r.layers.length; li++) {
                AlcRecipe.Layer l = r.layers[li];
                if (!l.on || !"grow".equals(l.type)) {
                    continue;
                }
                String pre = "L" + (li + 1) + ".";
                float total = s.growTotal[li];
                float speed = s.value(pre, "speed", s.n / 2, 0, 0.5f, now);
                if (speed > 0 && s.growClock[li] < total) {
                    float still = s.value(pre, "still", s.n / 2, 0, 0.5f, now) / 100f;
                    float spurts = s.value(pre, "spurts", s.n / 2, 0, 0.5f, now) / 100f;
                    float rate = speed * (still + (1 - still) * level) + speed * spurts * 3 * bass;
                    if (rate > 0) {
                        s.growClock[li] = Math.min(total, s.growClock[li] + rate * dt);
                        s.growDirty = true;
                    }
                }
                float glow = s.value(pre, "glow", s.n / 2, 0, 0.5f, now);
                if (kick && glow > 0 && s.growPlan[li] != null) {
                    s.glowHead[li] = 0;
                    s.growDirty = true;
                } else if (!Float.isNaN(s.glowHead[li])) {
                    s.glowHead[li] += dt * Math.max(GLOW_SPEED, speed * 2);
                    if (s.glowHead[li] > total + GLOW_BAND) {
                        s.glowHead[li] = Float.NaN;
                    }
                    s.growDirty = true;
                }
            }
        }
    }

    /** the other Brush Lab strokes' points on the canvas, for Threads to seek (at most SEEK_POINTS) */
    private float[][] seekTargets(Stroke me) {
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        int count = 0;
        List<Stroke> others = new ArrayList<Stroke>();
        for (Stroke o : live) {
            AlcShape f = o.first();
            if (o != me && o.n > 0 && f != null && on.containsKey(f)) {
                others.add(o);
                count += o.n;
            }
        }
        int stride = Math.max(1, (count + SEEK_POINTS - 1) / SEEK_POINTS);
        float[] xs = new float[count / stride + others.size()], ys = new float[xs.length];
        int m = 0;
        for (Stroke o : others) {
            for (int i = 0; i < o.n && m < xs.length; i += stride) {
                xs[m] = o.xs[i];
                ys[m] = o.ys[i];
                m++;
            }
        }
        return new float[][]{java.util.Arrays.copyOf(xs, m), java.util.Arrays.copyOf(ys, m)};
    }

    /**
     * Grow: plan the layer's branches (again only when what they grow from changed), then lay out as
     * much of them as the growth clock has grown, in the layer's colours; the glow into g. Its slots used.
     */
    private int growPaint(Stroke s, AlcRecipe.Layer l, int li, String pre, float[] px, float[] py, int n, List<Color> gs, float gst,
            GeneralPath[] paths, Color[] cols, Extra g, long now) {
        int mid = n / 2;
        AlcGrow.Params p = new AlcGrow.Params();
        p.form = l.form;
        p.toward = l.toward;
        p.seeds = s.value(pre, "seeds", mid, 0, 0.5f, now);
        p.length = s.value(pre, "length", mid, 0, 0.5f, now);
        p.branches = Math.round(s.value(pre, "branches", mid, 0, 0.5f, now));
        p.spread = s.value(pre, "spread", mid, 0, 0.5f, now);
        p.wander = s.value(pre, "wander", mid, 0, 0.5f, now);
        p.width = s.value(pre, "width", mid, 0, 0.5f, now);
        p.seek = "threads".equals(l.form) ? s.value(pre, "seek", mid, 0, 0.5f, now) : 0;
        p.seed = s.seed * 31 + li;
        long sig = n;
        for (float v : new float[]{p.seeds, p.length, p.branches, p.spread, p.wander, p.width, p.seek}) {
            sig = sig * 1000003L + Float.floatToIntBits(v);
        }
        sig = sig * 31 + l.form.hashCode() * 17 + l.toward.hashCode() + (s == drawing ? 1 : 0);
        List<AlcGrow.Branch> plan = s.growPlan[li];
        if (plan == null || s.growSig[li] != sig) {
            if (p.seek > 0) {
                float[][] t = seekTargets(s);
                p.targetX = t[0];
                p.targetY = t[1];
                p.targets = t[0].length;
            }
            plan = AlcGrow.plan(px, py, n, p);
            s.growPlan[li] = plan;
            s.growSig[li] = sig;
            s.growTotal[li] = AlcGrow.total(plan);
        }
        float total = s.growTotal[li];
        float speed = s.value(pre, "speed", mid, 0, 0.5f, now);
        float clock = speed <= 0 ? Float.MAX_VALUE : s.growClock[li];
        float fine = s.value(pre, "fine", mid, 0, 0.5f, now);
        String c = l.colour;
        boolean steps = !solid(c);
        int last = s.slots - 1;
        // slots: the branches' colours, then the glow's (the outline's slot, the last, stays free)
        int used = steps ? Math.max(1, Math.min(s.steps, last - 1)) : 1;
        boolean byClock = "along".equals(c) || "inward".equals(c) || "spectrum".equals(c);
        boolean alternate = "across".equals(c);
        boolean tint = "tint".equals(c), random = "random".equals(c);
        for (int k = 0; k < used; k++) {
            paths[k] = new GeneralPath(GeneralPath.WIND_NON_ZERO);
            cols[k] = !steps ? colour(s, l, gs, 0, 1)
                    : alternate ? AlcLab.gradient(gs, k % 2)
                    : tint ? AlcLab.gradient(gs, k / (float) Math.max(1, used - 1))
                    : byClock ? AlcLab.gradient(gs, AlcLab.hold(k / (float) Math.max(1, used - 1), gst))
                    : colour(s, l, gs, k, used);
        }
        int segs = 0;
        for (int j = 0; j < plan.size(); j++) {
            AlcGrow.Branch b = plan.get(j);
            float grown = AlcGrow.grown(b, clock);
            if (grown <= 0) {
                continue;
            }
            segs += (int) Math.ceil(grown / AlcGrow.STEP);
            if (byClock && used > 1 && total > 0) {
                // from the stroke out: each stretch of the branch the colour of where it is on the clock
                for (int k = 0; k < used; k++) {
                    float c0 = total * k / used - b.start, c1 = total * (k + 1) / used - b.start + (k < used - 1 ? 1 : 0);
                    if (c1 > 0 && c0 < grown) {
                        AlcGrow.band(b, Math.max(0, c0), Math.min(grown, c1), fine, 1, paths[k]);
                    }
                }
                if (b.node && grown >= b.len - 0.01f) {
                    GeneralPath dot = new GeneralPath();
                    AlcGrow.outline(b, Float.MAX_VALUE, fine, dot);
                    paths[Math.min(used - 1, (int) ((b.start + b.len) / total * used))].append(dot, false);
                }
                continue;
            }
            int slot = 0;
            if (steps && used > 1) {
                slot = alternate ? j % 2
                        : tint ? AlcLab.tintSlot(s.value(pre, "tint", mid, j, 0.5f, now), used)
                        : random ? Math.min(used - 1, (int) (b.shade * used))
                        : AlcRecipe.isPalette(c) ? paletteSlot(s, l, j, used)
                        : Math.min(used - 1, b.depth);
            }
            AlcGrow.outline(b, clock, fine, paths[slot]);
        }
        g.cost = segs / 6 + plan.size() / 50 + 1;
        // the glow: a bright band of the growth clock, running out from the stroke after a kick
        float head = s.glowHead[li];
        float glow = s.value(pre, "glow", mid, 0, 0.5f, now);
        if (!Float.isNaN(head) && glow > 0) {
            GeneralPath gp = new GeneralPath(GeneralPath.WIND_NON_ZERO);
            boolean any = false;
            for (AlcGrow.Branch b : plan) {
                float grown = AlcGrow.grown(b, clock);
                any |= grown > 0 && AlcGrow.band(b, head - GLOW_BAND - b.start, Math.min(grown, head - b.start), fine, 1.6f, gp);
            }
            if (any) {
                Color base = cols[0];
                g.path = gp;
                g.c = new Color((base.getRed() + 255 * 2) / 3, (base.getGreen() + 255 * 2) / 3, (base.getBlue() + 255 * 2) / 3);
                g.alpha = Math.round(255 * Math.min(1, glow / 100f));
            }
        }
        return used;
    }

    /**
     * Lay out a fill into the second set of shapes; its cost. Ribbon layers paint the
     * region; lines, dots and stamps go along rows across it at the fill angle, trimmed at its
     * edge. "Along" is the place along the fill angle across the whole region; pen wires read
     * the stroke's middle.
     */
    private int layoutFill(Stroke s, long now) {
        AlcRecipe r = s.recipe;
        Area region = s.region;
        int mid = s.n / 2, nsteps = s.steps, base = r.layers.length * s.slots;
        double th = Math.toRadians(s.angle);
        float cos = (float) Math.cos(th), sin = (float) Math.sin(th);
        float[] ext = AlcAreaFill.extent(region, s.angle);
        float len = Math.max(1e-3f, ext[1] - ext[0]);
        int cost = 0;
        for (int li = 0; li < r.layers.length; li++) {
            AlcRecipe.Layer l = r.layers[li];
            if (!l.on) {
                continue;   // switched off (the Lab's light bulb): draws nothing
            }
            String pre = "L" + (li + 1) + ".";
            List<Color> gs = stops(s, li);
            float gst = gradStart(s, pre, s.n / 2, 0, 0.5f, now);   // Gradient start, hold then blend
            s.gst = gst;
            GeneralPath[] paths = new GeneralPath[s.slots];
            Color[] cols = new Color[s.slots];
            int used = 1;
            GradientPaint grad = null;
            boolean along = "along".equals(l.colour), across = "across".equals(l.colour);
            Color tinted = "tint".equals(l.colour)
                    ? AlcLab.gradient(gs, s.value(pre, "tint", mid, 0, 0.5f, now) / 100f)
                    : "random".equals(l.colour) ? AlcLab.gradient(gs, (float) (hash(s.seed, 7 + li) + 1) / 2) : null;
            boolean tex = hasGrain(l);
            GeneralPath edge = null;
            Extra extra = null;
            if ("grow".equals(l.type) || "cells".equals(l.type) || "contours".equals(l.type) || "emit".equals(l.type)) {
                // from the loop: branches out of its outline, cells or contour lines filling it, particles off its outline
                extra = new Extra();
                used = "grow".equals(l.type) ? growPaint(s, l, li, pre, s.xs, s.ys, s.n, gs, gst, paths, cols, extra, now)
                        : "emit".equals(l.type) ? emitPaint(s, l, li, pre, gs, gst, paths, cols, extra, now)
                        : "cells".equals(l.type) ? cellsPaint(s, l, li, pre, region, s.xs, s.ys, s.n, gs, gst, paths, cols, extra, now)
                        : contoursPaint(s, l, li, pre, region, s.xs, s.ys, s.n, gs, gst, paths, cols, extra, now);
                cost += extra.cost;
                int alpha = Math.round(Math.max(0, Math.min(255, s.value(pre, "opacity", mid, 0, 0.5f, now))));
                Grain gr = grain(s, l, pre, mid, now);
                shade(s, l, pre, mid, now);
                float[] d = move(s, pre, mid, now, paths, used, null);
                putSlots(s, base + li * s.slots, used, paths, extra.inks, cols, alpha, null, gr, extra, d);
                put(s, base + li * s.slots + s.slots - 1, null, null, 0, null, null);
                continue;
            }
            if ("shape".equals(l.type) && !"outline".equals(l.style) || "ribbon".equals(l.type)) {
                float ga = across ? s.angle + 90 : s.angle;
                if ("inward".equals(l.colour)) {
                    // Follow shape: rings of the region, edge to middle
                    used = ringPaint(s, li, region, tex, gs, gst, paths, cols, now);
                } else if ((along || across) && (gs.size() > 2 || tex)) {
                    // three or more colours: Steps bands across the region, each a colour of the gradient
                    used = nsteps;
                    float[] e = AlcAreaFill.extent(region, ga);
                    for (int k = 0; k < nsteps; k++) {
                        float a = e[0] + (e[1] - e[0]) * k / nsteps, b = e[0] + (e[1] - e[0]) * (k + 1) / nsteps;
                        Area band = band(region, ga, a - seam(k, 0, tex, 0.5f), b + seam(k, nsteps - 1, tex, 1));
                        paths[k] = new GeneralPath(band);
                        cols[k] = AlcLab.gradient(gs, AlcLab.hold(k / (float) (nsteps - 1), gst));
                    }
                } else {
                    paths[0] = new GeneralPath(region);
                    cols[0] = tinted != null ? tinted : (along || across) ? gs.get(0) : colour(s, l, gs, 0, 1);
                    if (along || across) {
                        grad = paint(region, ga, gs, gst);
                    }
                }
                cost += 4 * used;
            } else if ("shape".equals(l.type)) {
                used = 0;
            }
            if ("shape".equals(l.type) && ("outline".equals(l.style) || "both".equals(l.style))) {
                edge = new GeneralPath(region);
            }
            across |= "inward".equals(l.colour);   // lines and marks: like across
            if ("shape".equals(l.type) || "ribbon".equals(l.type)) {
                // painted above
            } else if ("lines".equals(l.type)) {
                used = Math.max(1, Math.min(LINE_SLOTS, Math.round(s.value(pre, "count", mid, 0, 0.5f, now))));
                float gap = s.value(pre, "gap", mid, 0, 0.5f, now);
                float hw = Math.max(0.25f, s.value(pre, "width", mid, 0, 0.5f, now) / 2);
                for (int k = 0; k < used; k++) {
                    paths[k] = new GeneralPath();
                    cols[k] = tinted != null ? tinted : along ? gs.get(0) : colour(s, l, gs, k, used);
                }
                float[] side = AlcAreaFill.extent(region, s.angle + 90);
                float rowSp = Math.max(s.rows, used * Math.abs(gap) + 1);
                for (int k = 0; k < used; k++) {
                    // each line its own rows, so every line runs right to the edge
                    paths[k] = AlcAreaFill.lines(region, s.angle, rowSp, (k - (used - 1) / 2f) * gap, hw);
                }
                // each band is cut against the region: weigh it like a few marks, so the frame budget sees big fills
                int rowCount = (int) ((side[1] - side[0]) / Math.max(1, rowSp)) + 1;
                if (along && l.pongs() > 0) {
                    int lines = used;
                    used = nsteps;
                    for (int k = 0; k < nsteps; k++) {
                        paths[k] = AlcAreaFill.stretch(region, s.angle, rowSp, lines, gap, hw, k, nsteps, tex);
                        cols[k] = AlcLab.gradient(gs, AlcLab.hold(k / (float) (nsteps - 1), gst));
                    }
                } else if (along) {
                    grad = paint(region, s.angle, gs, gst);
                }
                cost += rowCount * used * 4;
            } else {
                float spacing = Math.max(0.5f, s.value(pre, "spacing", mid, 0, 0.5f, now)), rowSp = s.rows;
                double estimate = AlcAreaFill.size(region) / (spacing * rowSp);
                if (estimate > FILL_MAX_MARKS) {
                    // too many marks: spread them out evenly rather than fill only part of the region
                    float k = (float) Math.sqrt(estimate / FILL_MAX_MARKS);
                    spacing *= k;
                    rowSp *= k;
                }
                boolean stamps = "stamps".equals(l.type);
                GeneralPath u = stamps ? unit(l.shape) : null;
                List<GeneralPath> nib = !stamps && l.nib.length() > 0 ? AlcNib.units(l.nib) : null;
                if (nib != null && nib.isEmpty()) {
                    nib = null;
                }
                boolean steps = !solid(l.colour);
                used = steps ? nsteps : 1;
                boolean tint = "tint".equals(l.colour), random = "random".equals(l.colour);
                AlcAreaFill.Region quick = s.quick();
                for (int k = 0; k < used; k++) {
                    paths[k] = new GeneralPath();
                    cols[k] = across ? AlcLab.gradient(gs, k % 2)
                            : tint ? AlcLab.gradient(gs, k / (float) (nsteps - 1)) : colour(s, l, gs, k, used);
                }
                int j = 0;
                GeneralPath one = new GeneralPath();
                for (float[][] row : AlcAreaFill.rows(region, s.angle, rowSp, 1e6f)) {
                    if (j >= FILL_MAX_MARKS) {
                        break;
                    }
                    float x0 = row[0][0], y0 = row[1][0], x1 = row[0][row[0].length - 1], y1 = row[1][row[1].length - 1];
                    float u0 = x0 * cos + y0 * sin, u1 = x1 * cos + y1 * sin, v = -x0 * sin + y0 * cos;
                    // marks sit on a grid fixed to the canvas, every other row shifted half a step
                    float stagger = (Math.floorMod(Math.round(v / rowSp), 2)) * spacing / 2;
                    for (float pu = (float) Math.ceil((u0 - stagger) / spacing) * spacing + stagger; pu <= u1 && j < FILL_MAX_MARKS; pu += spacing) {
                        float t = u1 > u0 ? (pu - u0) / (u1 - u0) : 0;
                        float x = x0 + (x1 - x0) * t, y = y0 + (y1 - y0) * t;
                        float al = Math.max(0, Math.min(1, (pu - ext[0]) / len));
                        float size = s.value(pre, "size", mid, j, al, now);
                        float sc = s.value(pre, "scatter", mid, j, al, now);
                        float stretch = s.value(pre, "stretch", mid, j, al, now);
                        float rough = s.value(pre, "rough", mid, j, al, now);
                        long markSeed = s.seed * 31 + li * 1000003L + j;
                        if (sc > 0) {
                            x += (float) hash(s.seed, j * 3 + 1) * sc;
                            y += (float) hash(s.seed, j * 3 + 2) * sc;
                        }
                        int slot = 0;
                        if (steps) {
                            slot = across ? j % 2
                                    : tint ? AlcLab.tintSlot(s.value(pre, "tint", mid, j, al, now), nsteps)
                                    : random ? Math.min(nsteps - 1, (int) ((hash(s.seed, j * 3 + 5) + 1) / 2 * nsteps))
                                    : AlcRecipe.isPalette(l.colour) ? paletteSlot(s, l, j, nsteps)
                                    : Math.min(nsteps - 1, (int) (AlcLab.hold(al, gst) * nsteps));
                        }
                        one.reset();
                        if (stamps) {
                            float spin = s.value(pre, "spin", mid, j, al, now);
                            float a = (float) th + (float) Math.toRadians(spin * hash(s.seed, j * 3 + 3));
                            AlcLab.mark(one, u, x, y, size, stretch, a, rough, markSeed);
                        } else if (nib != null) {
                            AlcLab.mark(one, nibFor(nib, l, s.seed, j), x, y, size, stretch, (float) th, rough, markSeed);
                        } else if (stretch != 1 || rough > 0) {
                            AlcLab.mark(one, AlcLab.circleUnit(), x, y, size, stretch, (float) th, rough, markSeed);
                        } else {
                            AlcLab.dot(one, x, y, size / 2);
                        }
                        int where = quick.classify(one.getBounds2D());
                        if (where == 1) {
                            paths[slot].append(one, false);
                        } else if (where == -1) {
                            quick.clipInto(paths[slot], one);   // across the edge: only the part inside
                        }
                        j++;
                    }
                }
                cost += j;
            }
            int alpha = Math.round(Math.max(0, Math.min(255, s.value(pre, "opacity", mid, 0, 0.5f, now))));
            Grain gr = grain(s, l, pre, mid, now);
            shade(s, l, pre, mid, now);
            GradientPaint edgeGrad = edge == null ? null : grad != null ? grad
                    : (along || across) ? paint(region, across ? s.angle + 90 : s.angle, gs, gst) : null;
            float[] d = move(s, pre, mid, now, paths, used, edge);
            grad = shift(grad, d);
            edgeGrad = shift(edgeGrad, d);
            int last = s.slots - 1;
            for (int k = 0; k < last; k++) {
                put(s, base + li * s.slots + k, k < used ? paths[k] : null, cols[k], alpha, grad, gr);
            }
            outline(s, base + li * s.slots + last, li, edge, l, gs, pre, mid, alpha, edgeGrad, gr, now);
        }
        return cost;
    }

    /**
     * How far band k reaches past its edge: the outer edges 1 px; inner edges overlap a little to
     * hide seams, except under grain, where the overlap would show as a brighter line
     */
    private static float seam(int k, int outer, boolean tex, float overlap) {
        return k == outer ? 1 : tex ? 0 : overlap;
    }

    /** The part of the region between a and b along the angle (degrees) */
    private static Area band(Area region, float angle, float a, float b) {
        float[] across = AlcAreaFill.extent(region, angle + 90);
        Rectangle2D strip = new Rectangle2D.Float(a, across[0] - 2, b - a, across[1] - across[0] + 4);
        Area band = new Area(AffineTransform.getRotateInstance(Math.toRadians(angle)).createTransformedShape(strip));
        band.intersect(region);
        return band;
    }

    /** A gradient from the first to the last colour across the region along the angle (degrees) */
    private static GradientPaint paint(Area region, float angle, List<Color> gs, float start) {
        float[] e = AlcAreaFill.extent(region, angle);
        if (e[1] - e[0] < 1) {
            return null;
        }
        e = new float[]{e[0] + (e[1] - e[0]) * start, e[1]};
        double th = Math.toRadians(angle), c = Math.cos(th), sn = Math.sin(th);
        Rectangle2D b = region.getBounds2D();
        double cx = b.getCenterX(), cy = b.getCenterY(), cp = cx * c + cy * sn;
        return new GradientPaint((float) (cx + c * (e[0] - cp)), (float) (cy + sn * (e[0] - cp)), gs.get(0),
                (float) (cx + c * (e[1] - cp)), (float) (cy + sn * (e[1] - cp)), gs.get(gs.size() - 1));
    }

    /** A fill setting of the toolbar's. A picture of a brush has no toolbar for the brush's own to go on: it takes them from the brush */
    private float tool(AlcRecipe r, String key, float now) {
        Float own = inPreview() ? r.toolbar.get(key) : null;
        return own == null ? now : own;
    }

    /** The area enclosed by the canvas's lines around a tap, or null */
    private Area tapRegion(float x, float y, float gap) {
        List<Shape> walls = new ArrayList<Shape>();
        List<Float> widths = new ArrayList<Float>();
        try {
            addWalls(notGhosts(canvas.shapes), walls, widths);
            addWalls(notGhosts(canvas.createShapes), walls, widths);
        } catch (RuntimeException e) {
            // the canvas changed while we looked: use what we have
        }
        return AlcAreaFill.tap(walls, widths, canvas.getWidth(), canvas.getHeight(), x, y, gap);
    }

    /** the shapes, less the Ghosts' copies (they aren't walls) */
    private List<AlcShape> notGhosts(List<AlcShape> list) {
        List<AlcShape> out = new ArrayList<AlcShape>(list.size());
        for (AlcShape a : list) {
            if (!ghostSet.containsKey(a)) {
                out.add(a);
            }
        }
        return out;
    }

    private static void addWalls(List<AlcShape> list, List<Shape> walls, List<Float> widths) {
        for (AlcShape a : list) {
            if (a == null || a.getPath() == null || a.getAlpha() <= 0 || a.getStyle() == STYLE_CLIP) {
                continue;
            }
            float w = a.getStyle() == STYLE_STROKE ? Math.max(1, a.getLineWidth()) : 0;
            walls.add(a.getPath());
            widths.add(w);
            AffineTransform[] mirror = a.getMirror();
            if (mirror != null) {
                for (AffineTransform t : mirror) {
                    if (t != null) {
                        walls.add(a.getPath().createTransformedShape(t));
                        widths.add(w);
                    }
                }
            }
        }
    }

    /**
     * Move X / Move Y: the layer's paths (and outline, and gradient) shifted by its offset now
     * (grain stays pinned to the canvas; Grain X / Grain Y slide it); the gradient to use
     */
    private float[] move(Stroke s, String pre, int i, long now, GeneralPath[] paths, int used, GeneralPath edge) {
        float dx = s.value(pre, "movex", i, 0, 0.5f, now), dy = s.value(pre, "movey", i, 0, 0.5f, now);
        if (dx == 0 && dy == 0) {
            return null;
        }
        AffineTransform t = AffineTransform.getTranslateInstance(dx, dy);
        boolean edgeMoved = edge == null;
        for (int k = 0; k < used; k++) {
            if (paths[k] != null) {
                paths[k].transform(t);
                edgeMoved |= paths[k] == edge;   // a shape's fill and outline can be one path
            }
        }
        if (!edgeMoved) {
            edge.transform(t);
        }
        return new float[]{dx, dy};
    }

    /** A gradient moved by d (null: as it is) */
    private static GradientPaint shift(GradientPaint grad, float[] d) {
        if (grad == null || d == null) {
            return grad;
        }
        java.awt.geom.Point2D p1 = grad.getPoint1(), p2 = grad.getPoint2();
        return new GradientPaint((float) (p1.getX() + d[0]), (float) (p1.getY() + d[1]), grad.getColor1(),
                (float) (p2.getX() + d[0]), (float) (p2.getY() + d[1]), grad.getColor2(), grad.isCyclic());
    }

    /** The layer's grain picture is there (a missing one draws plain colour, so no bands for it) */
    private static boolean hasGrain(AlcRecipe.Layer l) {
        return l.texture.length() > 0 && AlcGrain.grey(l.texture) != null;
    }

    /** A layer's grain settings now (texture null: none) */
    private static final class Grain {
        final String texture;
        final float strength, size, x, y;

        Grain(String texture, float strength, float size, float x, float y) {
            this.texture = texture;
            this.strength = strength;
            this.size = size;
            this.x = x;
            this.y = y;
        }
    }

    private static final Grain NO_GRAIN = new Grain(null, 0, 100, 0, 0);

    /** The layer's shading now (wired Depth and Travel read at point i), for the shapes put next */
    private static void shade(Stroke s, AlcRecipe.Layer l, String pre, int i, long now) {
        s.shadeKind = "metal".equals(l.shading) ? AlcShape.SHADE_METAL : "glass".equals(l.shading) ? AlcShape.SHADE_GLASS
                : "oil".equals(l.shading) ? AlcShape.SHADE_OIL : AlcShape.SHADE_FLAT;
        s.shadeDepth = s.shadeKind == AlcShape.SHADE_FLAT ? 0.5f : s.value(pre, "depth", i, 0, 0.5f, now) / 100f;
        s.shadeTravel = s.value(pre, "travel", i, 0, 0.5f, now) / 100f;
    }

    private Grain grain(Stroke s, AlcRecipe.Layer l, String pre, int i, long now) {
        if (l.texture.length() == 0) {
            return NO_GRAIN;
        }
        return new Grain(l.texture, s.value(pre, "strength", i, 0, 0.5f, now) / 100f, s.value(pre, "grain", i, 0, 0.5f, now),
                s.value(pre, "grainx", i, 0, 0.5f, now), s.value(pre, "grainy", i, 0, 0.5f, now));
    }

    /** The direction (degrees) a shape's colours run: from its first point to the point farthest from it */
    private static float along(float[] px, float[] py, int n) {
        int far = 0;
        double best = -1;
        for (int i = 0; i < n; i++) {
            double d = (px[i] - px[0]) * (px[i] - px[0]) + (py[i] - py[0]) * (py[i] - py[0]);
            if (d > best) {
                best = d;
                far = i;
            }
        }
        return far == 0 ? 0 : (float) Math.toDegrees(Math.atan2(py[far] - py[0], px[far] - px[0]));
    }

    private static GradientPaint gradient(float[] px, float[] py, int n, AlcRecipe.Layer l, List<Color> gs, float start) {
        if (!"along".equals(l.colour) && !"across".equals(l.colour)) {
            return null;
        }
        float ga = along(px, py, n) + ("across".equals(l.colour) ? 90 : 0);
        float[] e = AlcAreaFill.extent(px, py, n, ga);
        if (n < 3 || e[1] - e[0] < 1) {
            return null;
        }
        double th = Math.toRadians(ga), c = Math.cos(th), sn = Math.sin(th);
        // the gradient runs across the points' extent, through their middle
        float[] side = AlcAreaFill.extent(px, py, n, ga + 90);
        double mid = (side[0] + side[1]) / 2;
        double e0 = e[0] + (e[1] - e[0]) * start;
        return new GradientPaint((float) (c * e0 - sn * mid), (float) (sn * e0 + c * mid), gs.get(0),
                (float) (c * e[1] - sn * mid), (float) (sn * e[1] + c * mid), gs.get(gs.size() - 1));
    }

    private static GeneralPath path(float[] px, float[] py, int n) {
        GeneralPath g = new GeneralPath(GeneralPath.WIND_NON_ZERO, n + 2);
        g.moveTo(px[0], py[0]);
        for (int i = 1; i < n; i++) {
            g.lineTo(px[i], py[i]);
        }
        g.closePath();
        return g;
    }

    /**
     * A shape layer's fill into paths/cols: Steps bands for three or more colours along or across
     * (or any along / across with grain); the slots used, or -1 for one shape that takes a gradient.
     */
    private int shapePaint(Stroke s, AlcRecipe.Layer l, int li, List<Color> gs, GeneralPath closed, float[] px, float[] py, int n,
            float angle, GeneralPath[] paths, Color[] cols, long now) {
        boolean along = "along".equals(l.colour), across = "across".equals(l.colour);
        if ("inward".equals(l.colour) && n >= 3 && s != drawing) {
            return ringPaint(s, li, closed, hasGrain(l), gs, s.gst, paths, cols, now);
        }
        if ((along || across) && (gs.size() > 2 || hasGrain(l)) && n >= 3) {
            // bands cut straight from the points (no Area: it gets slow on long strokes that cross themselves)
            float ga = across ? angle + 90 : angle;
            float[] e = AlcAreaFill.extent(px, py, n, ga);
            if (e[1] - e[0] >= 1) {
                boolean tex = hasGrain(l);
                for (int k = 0; k < s.steps; k++) {
                    float a = e[0] + (e[1] - e[0]) * k / s.steps, b = e[0] + (e[1] - e[0]) * (k + 1) / s.steps;
                    paths[k] = AlcAreaFill.strip(px, py, n, ga, a - seam(k, 0, tex, 0.5f), b + seam(k, s.steps - 1, tex, 1));
                    cols[k] = AlcLab.gradient(gs, AlcLab.hold(k / (float) (s.steps - 1), s.gst));
                }
                return s.steps;
            }
        }
        paths[0] = closed;
        String pre = "L" + (li + 1) + ".";
        cols[0] = "tint".equals(l.colour) ? AlcLab.gradient(gs, s.value(pre, "tint", s.n / 2, 0, 0.5f, now) / 100f)
                : "random".equals(l.colour) ? AlcLab.gradient(gs, (float) (hash(s.seed, 7 + li) + 1) / 2)
                : (along || across) ? gs.get(0) : colour(s, l, gs, 0, 1);
        return along || across ? -1 : 1;
    }

    /**
     * Follow shape: the outline cut into Steps rings from the edge to the middle, each a colour of
     * the gradient (Gradient start holds the outer ones); the slots used. The rings are kept and
     * cut again only when the outline changes (at most every 150 ms while it keeps moving).
     */
    private int ringPaint(Stroke s, int li, Shape outline, boolean tex, List<Color> gs, float gst, GeneralPath[] paths, Color[] cols, long now) {
        int layers = s.recipe.layers.length;
        if (s.rings == null) {
            s.rings = new GeneralPath[layers][];
            s.ringKey = new long[layers];
            s.ringAt = new long[layers];
        }
        long key = shapeKey(outline), t = now;   // the frame's time: the same for every layout of this frame (and a video render's own clock)
        GeneralPath[] rg = s.rings[li];
        if (rg == null || key != s.ringKey[li] && t - s.ringAt[li] >= 150) {
            Area a = outline instanceof Area ? (Area) outline : new Area(outline);
            rg = AlcAreaFill.rings(a, s.steps, tex ? 0 : 0.5f);
            s.rings[li] = rg;
            s.ringKey[li] = key;
            s.ringAt[li] = t;
        }
        int m = Math.min(rg.length, paths.length);
        for (int k = 0; k < m; k++) {
            paths[k] = rg[k];
            cols[k] = AlcLab.gradient(gs, m < 2 ? 0 : AlcLab.hold(k / (float) (m - 1), gst));
        }
        return Math.max(1, m);
    }

    /** a cheap fingerprint of an outline's points */
    private static long shapeKey(Shape g) {
        long h = 1125899906842597L;
        double[] c = new double[6];
        for (java.awt.geom.PathIterator it = g.getPathIterator(null); !it.isDone(); it.next()) {
            int type = it.currentSegment(c);
            h = h * 31 + type;
            for (int i = 0; i < 6; i++) {
                h = h * 31 + Double.doubleToLongBits(c[i]);
            }
        }
        return h;
    }

    /** A shape layer's outline (Width wide) in its own slot, or nothing */
    private void outline(Stroke s, int idx, int li, GeneralPath edge, AlcRecipe.Layer l, List<Color> gs, String pre, int i,
            int alpha, GradientPaint grad, Grain gr, long now) {
        if (edge == null) {
            put(s, idx, null, null, alpha, null, NO_GRAIN);
            return;
        }
        Color c = "tint".equals(l.colour) ? AlcLab.gradient(gs, s.value(pre, "tint", i, 0, 0.5f, now) / 100f)
                : "random".equals(l.colour) ? AlcLab.gradient(gs, (float) (hash(s.seed, 7 + li) + 1) / 2)   // the fill's colour
                : "along".equals(l.colour) || "across".equals(l.colour) || "inward".equals(l.colour) ? gs.get(0) : colour(s, l, gs, 0, 1);
        float w = Math.max(0.5f, s.value(pre, "width", i, 0, 0.5f, now));
        put(s, idx, edge, c, alpha, grad, gr, w);
    }

    /** One shape of a stroke laid out off the Swing thread, put on the canvas after (Stroke.pending) */
    private static final class Put {

        final int idx, alpha, shadeKind;
        final GeneralPath g;
        /** in place of g (the new engine) */
        final AlcInk ink;
        final Color c;
        final GradientPaint grad;
        final Grain gr;
        final float shadeDepth, shadeTravel, width;
        final java.awt.Paint shadeFill;

        Put(Stroke s, int idx, GeneralPath g, AlcInk ink, Color c, int alpha, GradientPaint grad, Grain gr, float width) {
            this.idx = idx;
            this.g = g;
            this.ink = ink;
            this.c = c;
            this.alpha = alpha;
            this.grad = grad;
            this.gr = gr;
            this.width = width;
            // the layer's shading as it is now: the next layer sets its own
            shadeKind = s.shadeKind;
            shadeDepth = s.shadeDepth;
            shadeTravel = s.shadeTravel;
            shadeFill = s.shadeFill;
        }
    }

    /** Shape idx of the stroke: made the first time it has a path, emptied when it has none */
    private void put(Stroke s, int idx, GeneralPath g, Color c, int alpha, GradientPaint grad, Grain gr) {
        put(s, idx, g, c, alpha, grad, gr, Float.NaN);
    }

    /** ...an outline Width wide (NaN: filled); while the stroke is laid out off the Swing thread, it waits in pending */
    private void put(Stroke s, int idx, GeneralPath g, Color c, int alpha, GradientPaint grad, Grain gr, float width) {
        if (g != null && AlcRecipe.copies(s.recipe) > 0) {
            // Copies: every shape of the stroke drawn again where its copies go (one shape, so one undo and one SVG path)
            g = AlcCopies.apply(g, copySet(s));
        }
        put(s, new Put(s, idx, g, null, c, alpha, grad, gr, width), true);
    }

    /** now, or (later) once the stroke's layout is done, if it is laid out off the Swing thread */
    private void put(Stroke s, Put p, boolean later) {
        if (later && s.pending != null) {
            s.pending.add(p);
        } else {
            put(s, p);
        }
    }

    /** Put the stroke's waiting shapes on the canvas, in the order it laid them out */
    private void commit(Stroke s) {
        List<Put> ps = s.pending;
        s.pending = null;
        if (ps != null) {
            for (Put p : ps) {
                put(s, p);
            }
        }
    }

    private void put(Stroke s, Put p) {
        int idx = p.idx;
        GeneralPath g = p.g;
        if (p.ink != null && s.shapes[idx] == null) {
            g = new GeneralPath();
        }
        boolean fresh = s.shapes[idx] == null;
        if (fresh) {
            if (g == null) {
                return;
            }
            s.shapes[idx] = new AlcShape(g, p.c, p.alpha, STYLE_FILL, 1);
            s.shapes[idx].setBlend(s.blend);
            if (s.run != null) {
                place(s, idx, s.shapes[idx]);
            } else {
                canvas.createShapes.add(s.shapes[idx]);
            }
        } else if (p.ink == null) {
            s.shapes[idx].setPath(g == null ? new GeneralPath() : g);
        }
        if (p.ink != null) {
            s.shapes[idx].setInk(p.ink);
        }
        if (!fresh) {
            if (g != null || p.ink != null) {
                s.shapes[idx].setColor(p.c);
                s.shapes[idx].setAlpha(p.alpha);
            }
        }
        if (g != null || p.ink != null) {
            AlcShape a = s.shapes[idx];
            a.setGradientPaint(p.grad);
            a.setGrain(p.gr.texture, p.gr.strength, p.gr.size, p.gr.x, p.gr.y);   // the tile is made as it is drawn, with the fog's fade
            a.setShading(p.shadeKind, p.shadeDepth, p.shadeTravel);
            if (a.getTexturePaint() != p.shadeFill) {
                a.setTexturePaint(p.shadeFill);
            }
        }
        AlcShape a = s.shapes[idx];
        if (a != null && !Float.isNaN(p.width)) {
            if (a.getStyle() != STYLE_STROKE) {
                a.setStyle(STYLE_STROKE);
            }
            if (a.getLineWidth() != p.width) {
                a.setLineWidth(p.width);
            }
        } else if (a != null && s.run != null && a.getStyle() == STYLE_STROKE) {
            a.setStyle(STYLE_FILL);   // a line that closed: filled from now on
        }
        s.ageFresh = true;
        if (s.rest != null) {
            // Breathe: what the layout made is the stroke at rest; it breathes from there
            s.rest[idx] = a == null ? null : a.getPath();
            s.restWidth[idx] = a == null ? 0 : a.getLineWidth();
            s.bCentre = false;
            s.bFresh = true;
        }
    }
}
