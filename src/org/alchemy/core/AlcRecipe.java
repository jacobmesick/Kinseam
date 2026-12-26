/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Brush Lab
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A Brush Lab recipe: up to four layers of vector marks along the stroke, path settings, and
 * wires that tie any setting to the pen, the music, time or chance.
 * <p>
 * Saved as a small text file, one setting per line:
 * <pre>
 * name = Neon Rain
 * path.wave = 12
 * layer = lines
 * L1.count = 5
 * wire = L1.width &lt;- Pressure, ease in, 0.2 .. 1.5, ink
 * wire = path.wave &lt;- Bass, straight, 0 .. 2, live, decay 200
 * </pre>
 * Reading never fails: unknown lines are skipped, numbers are clamped, extra layers and wires
 * are dropped.
 */
public final class AlcRecipe {

    public static final int MAX_LAYERS = 4, MAX_WIRES = 4;
    public static final String[] TYPES = {"ribbon", "lines", "dots", "stamps", "shape", "grow", "cells", "contours", "emit"};
    /** how a shape layer draws: filled, its outline, both, or the outline while drawing then filled */
    public static final String[] STYLES = {"fill", "outline", "both", "sketch"};
    /** A layer's shading on the graphics card (flat: as drawn; the processor and SVG are always flat) */
    public static final String[] SHADINGS = {"flat", "metal", "glass", "oil"};
    /** a recipe's own Fill (overrides the toolbar); "" leaves it to the toolbar */
    /** Ping pong: how many times a gradient runs there and back */
    public static final String[] PONGS = {"off", "once", "twice", "three times", "four times"};
    public static final String[] FILLS = {"off", "loop", "tap"};
    public static final String[] COLOURS = {"mine", "second", "alt1", "alt2", "across", "along", "inward", "spectrum", "tint", "random", "palette"};
    public static final String[] STAMPS = {"star", "circle", "triangle", "diamond", "spark", "bar", "square"};
    public static final String[] SHAPES = {"straight", "ease in", "ease out", "smooth", "step", "invert"};
    static final String[] PATH_KEYS = {"smooth", "jitter", "wave", "wavelength", "taper"};
    /** the path shapers (AlcPathShape): path settings written only when one is set, so older brushes write as before */
    static final String[] SHAPER_KEYS = {"grid", "scrawl", "scope", "comb", "glitch", "slice",
        "copies", "turn", "kickturn", "rowstep", "rowangle", "rowscale", "crawl", "inch"};
    /** Flow (after the pen lifts the stroke drifts, see AlcFlow): its numbers, as flow.strength and so on */
    /** Life (Over time): what happens to the brush's strokes as they age and as more are drawn */
    public static final String[] LIFE_KEYS = {"keep", "dissolve", "grey", "dim", "ease", "when", "swell", "kick", "wobble", "flicker", "stagger", "trail", "agefade", "split", "snap", "turn", "fringe", "wear", "crumble", "thin", "chip",
        "ripbass", "ripkick", "rippen", "ripback", "riprings", "ripspread", "ripstir"};
    /** Age colour: whether strokes also age on the beat or bar, and which way round the colours they go */
    public static final String[] AGE_CLOCKS = {"off", "beat", "bar"}, AGE_PATHS = {"straight", "wheel"};
    public static final int TRAIL_MIN = 3, TRAIL_MAX = 60;
    /** Hush: what it listens for (AlcHushMeter.QUIET, BREAKDOWNS, BOTH) */
    public static final String[] LIFE_LISTENS = {"quiet", "breakdowns", "both"};
    /** Keep: when a stroke over Keep starts to dissolve */
    public static final String[] LIFE_STARTS = {"now", "beat", "bar"};
    /** Keep: 1 and 2 read as 3 (Keep is 0, off, or 3 to 24) */
    public static final int KEEP_MIN = 3, KEEP_MAX = 24, KEEP_HEAVY = 12;
    public static final String[] FLOW_KEYS = {"strength", "size", "detail", "change", "time", "easeout", "bounce", "curl", "thickness", "stir", "push", "gap", "weight", "spin", "wind", "angle", "flutter", "stiffness", "droop"};

    /** A setting's limits and words */
    public static final class Range {

        public final float min, max, def;
        public final String label, tip;

        Range(float min, float max, float def, String label, String tip) {
            this.min = min;
            this.max = max;
            this.def = def;
            this.label = label;
            this.tip = tip;
        }

        float clamp(float v) {
            return Float.isNaN(v) ? def : Math.max(min, Math.min(max, v));
        }
    }

    private static final Map<String, Range> RANGES = new LinkedHashMap<String, Range>();

    static {
        r("smooth", 0, 100, 0, "Smooth", "Rounds off the wobbles in your hand");
        r("jitter", 0, 40, 0, "Jitter", "Shakes the path off its line, in pixels");
        r("wave", 0, 60, 0, "Wave", "A wave along the stroke: how far it swings, in pixels");
        r("wavelength", 10, 400, 80, "Wave length", "How long one wave is, in pixels");
        r("grid", 0, 100, 0, "Grid", "Snaps the path's points to a grid this many pixels (0: off)");
        r("scrawl", 0, 80, 0, "Scrawl", "Scribbles loops along the path, this many pixels round");
        r("scope", 0, 100, 0, "Scope", "The live waveform in the path, like an oscilloscope: how far it swings, in pixels");
        r("comb", 0, 100, 0, "Comb", "The spectrum as teeth along the path (low notes at the start): how tall at full, in pixels");
        r("glitch", 0, 100, 0, "Glitch", "Cuts the path into slices and shifts some sideways, new ones on each kick: how far, in pixels");
        r("slice", 3, 200, 40, "Slice", "Glitch: how long the slices are, in pixels");
        r("copies", 0, AlcCopies.MAX, 0, "Copies", "How many copies of the whole stroke: Copy kind says where they go");
        r("turn", -720, 720, 0, "Turn", "Copies spin: how fast they turn round the stroke, degrees a second (below 0 the other way)");
        r("kickturn", 0, 180, 0, "Kick turn", "Copies spin: how far each kick turns them, degrees");
        r("rowstep", 0, 400, 40, "Row step", "Copies in a row: how far each steps on from the one before, in pixels");
        r("rowangle", 0, 360, 0, "Row angle", "Copies in a row: which way they step, degrees (0 right, 90 down)");
        r("rowscale", -50, 50, 0, "Row scale", "Copies in a row: each this percent bigger (below 0 smaller) than the one before");
        r("crawl", 0, 100, 0, "Crawl", "An inchworm: only this much of the stroke shows (percent) and it inches along it on the kicks. 0 off");
        r("inch", 1, 100, 15, "Inch", "Crawl: how far it goes, percent of the stroke: on each kick (inch), or each beat (glide, bounce, comet)");
        r("fray", 0, 100, 0, "Fray", "Lines: the strands drift apart and sway with the music like silk, up to this many pixels at the outside");
        r("taper", 0, 100, 0, "Taper", "Thins the start and the end of the stroke");
        r("width", 0.5f, 80, 10, "Width", "How wide the ribbon or each line is, in pixels");
        r("count", 1, 8, 3, "Lines", "How many lines side by side");
        r("gap", 1, 40, 6, "Gap", "Space between the lines, in pixels");
        r("spacing", 2, 200, 14, "Spacing", "Space between marks along the stroke, in pixels. Contours: space between the lines");
        r("size", 0.5f, 300, 6, "Size", "How big each mark is, in pixels");
        r("stretch", 0.2f, 6, 1, "Stretch", "How long each mark is along the stroke, times its size (1: as long as wide)");
        r("rough", 0, 100, 0, "Rough", "A ragged edge on each mark, different every time. Contours: how rough the ground under the lines is");
        r("scatter", 0, 300, 0, "Scatter", "Throws marks off the line, in pixels");
        r("spin", 0, 360, 0, "Spin", "Turns each mark by up to this many degrees");
        // Grow layers (AlcGrow): branches planned out of the stroke, then grown by the music
        r("seeds", 1, 20, 4, "Seeds", "Grow: how many branches start from the stroke, per 100 px of it");
        r("length", 10, 400, 120, "Length", "Grow: how far the longest branch goes, in pixels");
        r("branches", 0, 4, 2, "Branches", "Grow: levels of branching. 0: no side branches; each level costs more");
        r("spread", 5, 90, 40, "Spread", "Grow: the angle side branches leave at, in degrees");
        r("wander", 0, 100, 30, "Wander", "Grow: how much a branch meanders. Cracks: how jagged the seam is");
        r("fine", 0, 100, 85, "Tips", "Grow: how fine the branches get towards their tips. 0 keeps the width, 100 ends in a point");
        r("seek", 0, 400, 0, "Seek", "Grow, Threads: how far a tip senses another stroke, in pixels; it bends to it and joins it with a node. 0: off");
        r("speed", 0, 2000, 300, "Speed", "Grow: how fast it grows, in pixels a second. 0: it appears all at once");
        r("spurts", 0, 100, 40, "Spurts", "Grow: how much faster it grows with the bass");
        r("still", 0, 100, 50, "Still", "Grow: how fast it keeps growing in silence, % of Speed. 0 waits for the music");
        r("glow", 0, 100, 0, "Glow", "Grow: on each kick a bright band runs out along the branches (sap, a pulse, a flash): how bright. 0 off");
        // Cells layers (AlcCells): the stroke's band, or the loop it closes, cut into cells that move with the music
        r("band", 10, 500, 80, "Band", "Cells, Contours: how wide the band along the stroke is, in pixels (a loop with Fill on fills the loop instead)");
        r("seam", 0, 20, 2, "Gap", "Cells: the space between the cells, in pixels");
        r("angle", 0, 180, 0, "Angle", "Cells: turns the tiling. Contours, lines: turns the lines. In degrees");
        r("focus", 0, 100, 0, "Focus", "Cells, voronoi: smaller cells towards the middle");
        r("vary", 0, 100, 30, "Vary", "Cells: how much the cells' shades differ (solid colours)");
        r("burst", 0, 100, 0, "Burst", "Cells: a kick throws the cells out from the middle, spinning, and they spring back");
        r("back", 1, 100, 40, "Return", "Cells: how fast the cells spring back after a burst");
        r("flip", 0, 100, 0, "Flip", "Cells: a kick sends a wave along the stroke that turns cells over like cards: how many turn");
        r("swell", 0, 100, 0, "Swell", "Cells: the bass swells the cells into the gaps. Contours: the bass swells the field, drawing the lines in");
        r("sparkle", 0, 100, 0, "Sparkle", "Cells: the hi-hats make a few cells flash");
        // Contours layers (AlcContours): lines traced from a field over the band or the loop
        r("moire", 0, 100, 0, "Moire", "Contours: a second set of lines on top, turned and stretched this much: where the sets cross, big interference waves");
        r("sway", 0, 100, 0, "Sway", "Contours, Moire: the bass turns the top set, so the waves sweep");
        r("snap", 0, 100, 0, "Snap", "Contours, Moire: a kick stretches the top set, and it eases back");
        r("drift", 0, 100, 0, "Drift", "Contours, Moire: the top set turns slowly on its own");
        r("index", 0, 10, 0, "Index", "Contours: every this many lines a heavier one, like a survey map (0: none)");
        r("push", 0, 100, 0, "Push", "Contours: a kick pushes the lines out a step (rings outward, follow and ridge lines away from the stroke)");
        r("roll", 0, 100, 0, "Roll", "Contours: the lines roll out steadily, faster when the music is loud");
        // Emit layers (AlcEmit): particles thrown off the stroke on the hits, while drawing or steadily
        r("amount", 1, 200, 12, "Amount", "Emit: particles thrown on each hit");
        r("rate", 0, 200, 20, "Rate", "Emit, drawing and steady: particles a second (steady: more when the music is loud)");
        r("fan", 0, 360, 40, "Fan", "Emit: how wide the particles spread around their aim, in degrees");
        r("gravity", -100, 100, 0, "Gravity", "Emit: pulls the particles down (below 0: they float up)");
        r("drag", 0, 100, 20, "Drag", "Emit: slows the particles down");
        r("lifetime", 100, 20000, 1200, "Life", "Emit: how long a particle flies, in milliseconds");
        r("sizevar", 0, 100, 50, "Size vary", "Emit: how much the particles' sizes differ");
        r("growth", -100, 400, 0, "Grow", "Emit: how much the particles grow (below 0: shrink) over their life");
        r("swirl", 0, 100, 0, "Swirl", "Emit: a turbulent drift, like smoke");
        r("fade", 0, 100, 60, "Fade", "Emit: how the particles fade out over their life (0: they shrink away instead)");
        r("settle", 0, 100, 0, "Settle", "Emit: how many of the particles stay where they stop, as marks of the stroke");
        r("twinkle", 0, 100, 0, "Twinkle", "Emit: the hi-hats flash some of the particles bright");
        r("wobble", 0, 100, 0, "Wobble", "Cells: the cells' corners sway with the music. Strings: how far the strings swing (the note picks the harmonic)");
        r("tint", 0, 100, 0, "Tint", "Where the colour sits between your first colour (0) and second colour (100)");
        r("gradstart", 0, 100, 0, "Gradient start", "Where the gradient starts along the stroke, in percent: before it the first colour "
                + "holds, after it the colour blends to the last by the end. Wire it Live and the blend sweeps with the music");
        r("swapfade", 0, 1000, 0, "Swap fade", "Swap on: how long the colours take to fade into each other, in milliseconds. 0: they swap at once, which a roll of kicks or snares can turn into a strobe");
        r("slidespeed", -200, 200, 25, "Slide speed", "Slide: how much of one there-and-back the gradient travels, in percent, each second or on each beat "
                + "(a full Bass or Kick pushes it four times as far). Below 0 it runs towards the start. It never does more than two a second");
        r("opacity", 0, 255, 255, "Opacity", "How solid the layer is");
        r("movex", -400, 400, 0, "Move X", "Moves the layer right (left if negative) of the stroke, in pixels. "
                + "Wire it Live (say Wave 1 bar, -1 .. 1) and it sways with the music");
        r("movey", -400, 400, 0, "Move Y", "Moves the layer down (up if negative) from the stroke, in pixels. "
                + "Wire it Live and it bounces with the music");
        r("grain", 10, 400, 100, "Grain size", "How big the texture's grain is, in percent (100: it repeats every 256 px)");
        r("grainx", -400, 400, 0, "Grain X", "Slides the texture right (left if negative) inside the layer, in pixels; "
                + "the layer stays put. Wire it Live to make the grain drift");
        r("grainy", -400, 400, 0, "Grain Y", "Slides the texture down (up if negative) inside the layer, in pixels; "
                + "the layer stays put. Wire it Live to make the grain drift");
        r("strength", 0, 100, 100, "Strength", "How much the grain shows: 0 none, 100 its dark parts fully clear");
        r("follow", 0, 100, 100, "Follow", "How much this layer flows with the stroke's Flow, in percent: 0 stays where you drew it, "
                + "100 flows fully. A ribbon that stays while its dots drift, or the other way round");
        r("depth", 0, 100, 50, "Depth", "Metal and Glass: how wide the rounded bevel is (0 a thin rim, 100 the whole stroke rounded)");
        r("travel", 0, 100, 0, "Travel", "A bright pulse runs along the strokes on the beat: how bright (0 off). "
                + "Shows with Draw with: Graphics card");
        r("pulse", -100, 100, 0, "Pulse", "The stroke breathes the canvas fluid: above 0 it pushes the fluid (and the ink floating in it) "
                + "away, below 0 it pulls it in, faster the closer the ink is. Wire it Live to the Kick with a decay to thump on the beat. "
                + "Moves only ink in the Canvas fluid (Drift Ink); the stroke itself never changes");
        r("reach", 0, 800, 0, "Reach", "How far the Pulse reaches, in pixels: the fluid it breathes out is taken back that far away, "
                + "so the wave stays round it. 0: the whole canvas");
        // Flow: kept by full key (flow.strength is not the grain's Strength)
        r("life.keep", 0, KEEP_MAX, 0, "Keep", "How many strokes of this brush stay on the canvas: drawing one more dissolves its oldest. "
                + "0 keeps them all; otherwise 3 to 24. Strokes of other brushes are never touched");
        r("life.dissolve", 100, 8000, 1500, "Dissolve", "How long a stroke over Keep takes to fade away, in ms");
        r("life.grey", 0, 100, 0, "Hush grey", "Hush: how much colour this brush's strokes lose when the music thins, %. "
                + "0 with Hush dim 0: they don't hush");
        r("life.dim", 0, 100, 0, "Hush dim", "Hush: how much this brush's strokes fade when the music thins, %");
        r("life.ease", 1, 80, 20, "Hush ease", "Hush: how slowly the strokes hush and come back, in tenths of a second");
        r("life.when", 0, 100, 50, "Hush when", "Hush: how quiet counts as quiet. Higher hushes sooner");
        r("life.swell", 0, 100, 0, "Swell", "Breathe: how much this brush's strokes grow with the bass, round their own centre, %");
        r("life.kick", 0, 100, 0, "Kick", "Breathe: how far they jump on each kick, and settle back, %");
        r("life.wobble", 0, 45, 0, "Wobble", "Breathe: how far they turn to and fro with the music's level, in degrees");
        r("life.flicker", 0, 100, 0, "Flicker", "Breathe: how much they dim, at random, with the hi-hats, %");
        r("life.stagger", 0, 100, 30, "Stagger", "Breathe: how out of step the strokes are with each other. 0: all breathe together");
        r("life.trail", 0, TRAIL_MAX, 0, "Age trail", "Age colour: after this many newer strokes of this brush, a stroke has gone all the way "
                + "to its end colour (the Secondary colour it was drawn with). 0: strokes keep their colour; otherwise 3 to 60");
        r("life.agefade", 0, 100, 0, "Age fade", "Age colour: how much a stroke fades as it ages, % at the end of the trail");
        r("life.split", 0, 150, 0, "Ghost split", "Ghosts: how far two coloured copies of each shape pull apart with the music, px. "
                + "0: no ghosts");
        r("life.snap", 0, 100, 50, "Ghost snap", "Ghosts: how much further they jump on each snare, and settle back");
        r("life.turn", 0, 100, 20, "Ghost turn", "Ghosts: how fast the direction they pull apart in turns. 0: always the same way");
        r("life.fringe", 5, 100, 60, "Ghost fringe", "Ghosts: how strong the copies are, % of their shape's own opacity");
        r("life.wear", 0, 32, 0, "Wear life", "Wear: how many bars this brush's strokes last, crumbling and thinning, "
                + "before they are gone. 0: they don't wear");
        r("life.crumble", 0, 100, 60, "Wear crumble", "Wear: how big the bites get. 0 wears a stroke smoothly, 100 breaks it into crumbs");
        r("life.thin", 0, 100, 50, "Wear thin", "Wear: how much the edges wear in and lines get thinner");
        r("life.chip", 0, 100, 30, "Wear chip", "Wear: how much each kick chips off");
        r("life.ripbass", -100, 100, 0, "Ripple bass", "Ripple: how hard this brush's strokes push the ink floating in the canvas fluid with the bass, %. "
                + "It swells away, swings back and rejoins the flow. Below 0 pulls it in");
        r("life.ripkick", -100, 100, 0, "Ripple kick", "Ripple: how hard each kick knocks the floating ink away before it swings back, %. Below 0 pulls it in");
        r("life.rippen", 0, 100, 0, "Ripple pen", "Ripple: your pen makes ripples in the ink already floating, as you draw with this brush, %. Press harder for bigger ones. 0: off");
        r("life.ripback", 0, 100, 50, "Ripple return", "Ripple: how the ink comes home. Low drifts back slowly, high snaps back");
        r("life.riprings", 0, 100, 75, "Ripple rings", "Ripple: 0 oozes back like honey, high rings on like water");
        r("life.ripspread", 0, 600, 300, "Ripple spread", "Ripple: how fast, and so how far, the rings run out, in pixels a second");
        r("life.ripstir", 0, 100, 5, "Ripple stir", "Ripple: how much of the music's push stays in the fluid and changes the flow for good, %. 0: the ink comes back completely");
        r("flow.strength", 0, 400, 60, "Strength", "How fast the flow moves the stroke, in pixels a second. Canvas fluid: how hard the fluid keeps swirling round "
                + "the stroke while it flows. Wire it Live to the bass and it surges (gusts) with the music");
        r("flow.size", 10, 600, 120, "Swirl size", "How big the swirls are, in pixels (a whirlpool's reach). A stroke never drifts more than 1.5 swirls from where you drew it");
        r("flow.detail", 1, 4, 2, "Detail", "Layers of smaller swirls inside the big ones (Turbulence). Each one adds cost: 1 is the cheapest");
        r("flow.change", 0, 100, 30, "Change", "How fast the swirls themselves change: 0 a steady current, 100 always shifting");
        r("flow.time", 0, AlcFlow.NEVER, 3, "Flow time", "Seconds the stroke flows at full strength after the pen lifts, then it eases out. "
                + "60: it never stops (and keeps costing every frame)");
        r("flow.easeout", 0, 30, 2, "Ease out", "Seconds it takes to slow to a stop after Flow time, smoothly. 0 stops dead. "
                + "A stopped stroke costs almost nothing");
        r("flow.curl", 0, 100, 40, "Curl", "Canvas fluid: how much of the fluid's small swirling is kept. 0 smooth and lazy, 100 full of little curls");
        r("flow.thickness", 0, 100, 20, "Thickness", "Canvas fluid: thin like smoke (0, coasts for a long time) .. thick like honey (100, slows and stops quickly)");
        r("flow.stir", 0, 200, 100, "Stir", "Canvas fluid: how hard your pen pushes the fluid while you draw, in percent. 0 draws without stirring");
        r("flow.bounce", 0, 100, 30, "Bounce", "At a wall (the canvas edge): 0 slides along it, 100 bounces straight back off it");
        r("flow.push", 0, 200, 100, "Push", "Walls: Shapes - how hard moving walls (shapes Motion carries, or Live wires pulse) push the "
                + "fluid and the stroke, in percent. 0: moving shapes aren't walls, as before");
        r("flow.weight", 0, 100, 40, "Weight", "Driftwood: light pieces (0) follow the current at once, heavy logs (100) are slow to get going and coast on");
        r("flow.spin", 0, 100, 50, "Spin", "Driftwood: how much the fluid's swirls turn the piece. 0 never turns, 100 turns with every eddy");
        r("flow.wind", 0, 400, 120, "Wind", "Flag: the flag's own wind, in pixels a second. Wire it to Bass and it snaps out on every kick");
        r("flow.angle", -180, 180, 0, "Wind angle", "Flag: which way the wind blows, in degrees: 0 along the line away from where it's pinned, 90 turned clockwise");
        r("flow.flutter", 0, 100, 40, "Flutter", "Flag: the quick ripple that runs down it from the pin to the free end. 0 none, 100 snapping in a gale");
        r("flow.stiffness", 0, 100, 30, "Stiffness", "Flag: 0 silk (bends anywhere, small ripples) .. 100 a sail (keeps the bend you drew, long slow waves)");
        r("flow.droop", 0, 100, 20, "Droop", "Flag: how much it hangs down when the wind drops. 0 floats where it is");
        r("flow.gap", -20, 100, 0, "Gap", "How far the ink keeps from walls and the canvas edge, px, from the ink's outer edge: "
                + "0 just touches, more keeps it further in, below 0 lets it overlap");
    }

    private static void r(String key, float min, float max, float def, String label, String tip) {
        RANGES.put(key, new Range(min, max, def, label, tip));
    }

    /** A setting's limits, by key (path.wave, L2.size) or bare name (wave, size) */
    public static Range range(String key) {
        if (key.startsWith("flow.")) {
            return indexOf(FLOW_KEYS, base(key)) >= 0 ? RANGES.get(key) : null;
        }
        if (key.startsWith("life.")) {
            return indexOf(LIFE_KEYS, base(key)) >= 0 ? RANGES.get(key) : null;
        }
        return RANGES.get(base(key));
    }

    /** where a path-group setting is kept: flow settings by their full key, path settings by bare name */
    private static String pathKey(String key) {
        return key.startsWith("flow.") || key.startsWith("life.") ? key : base(key);
    }

    static String base(String key) {
        int dot = key.indexOf('.');
        return dot < 0 ? key : key.substring(dot + 1);
    }

    /** The settings a path or a layer type has, as bare names ("path" for the path) */
    public static String[] keysFor(String type) {
        if ("path".equals(type)) {
            String[] k = java.util.Arrays.copyOf(PATH_KEYS, PATH_KEYS.length + SHAPER_KEYS.length);
            System.arraycopy(SHAPER_KEYS, 0, k, PATH_KEYS.length, SHAPER_KEYS.length);
            return k;
        } else if ("lines".equals(type)) {
            return new String[]{"count", "gap", "fray", "width", "tint", "gradstart", "swapfade", "slidespeed", "opacity", "movex", "movey", "grain", "strength", "grainx", "grainy", "follow", "depth", "travel", "pulse", "reach"};
        } else if ("dots".equals(type)) {
            return new String[]{"spacing", "size", "stretch", "rough", "scatter", "tint", "gradstart", "swapfade", "slidespeed", "opacity", "movex", "movey", "grain", "strength", "grainx", "grainy", "follow", "depth", "travel", "pulse", "reach"};
        } else if ("grow".equals(type)) {
            return new String[]{"seeds", "length", "branches", "spread", "wander", "width", "fine", "seek", "speed", "spurts", "still", "glow",
                "tint", "gradstart", "swapfade", "slidespeed", "opacity", "movex", "movey", "grain", "strength", "grainx", "grainy", "depth", "travel"};
        } else if ("cells".equals(type)) {
            return new String[]{"size", "band", "seam", "angle", "focus", "vary", "width", "burst", "back", "flip", "swell", "sparkle", "wobble",
                "tint", "gradstart", "swapfade", "slidespeed", "opacity", "movex", "movey", "grain", "strength", "grainx", "grainy", "depth", "travel"};
        } else if ("contours".equals(type)) {
            return new String[]{"band", "spacing", "angle", "rough", "width", "index", "moire", "sway", "snap", "drift", "push", "roll", "swell",
                "tint", "gradstart", "swapfade", "slidespeed", "opacity", "movex", "movey", "grain", "strength", "grainx", "grainy", "depth", "travel"};
        } else if ("emit".equals(type)) {
            return new String[]{"amount", "rate", "speed", "fan", "gravity", "drag", "swirl", "lifetime", "size", "sizevar", "growth", "stretch",
                "spin", "fade", "settle", "twinkle", "tint", "gradstart", "swapfade", "slidespeed", "opacity", "movex", "movey", "grain", "strength", "grainx", "grainy",
                "depth", "travel"};
        } else if ("stamps".equals(type)) {
            return new String[]{"spacing", "size", "stretch", "rough", "scatter", "spin", "tint", "gradstart", "swapfade", "slidespeed", "opacity", "movex", "movey", "grain", "strength", "grainx", "grainy", "follow", "depth", "travel", "pulse", "reach"};
        }
        // ribbon and shape (a shape's width is its outline's)
        return new String[]{"width", "tint", "gradstart", "swapfade", "slidespeed", "opacity", "movex", "movey", "grain", "strength", "grainx", "grainy", "follow", "depth", "travel", "pulse", "reach"};
    }

    // ---------------------------------------------------------------- how the Lab lays options out

    /** Kinseam: the options most families share, in the one order the Lab shows them in, after the family's own */
    static final String[] COMMON_ORDER = {"width", "tint", "gradstart", "swapfade", "slidespeed", "opacity", "movex", "movey", "grain", "strength", "grainx", "grainy",
        "follow", "depth", "travel", "pulse", "reach"};

    /** the options to hand for each family; the rest wait under More (unless changed, wired or pinned) */
    private static final Map<String, java.util.Set<String>> KEY_OPTIONS = new java.util.HashMap<String, java.util.Set<String>>();

    private static void keys(String type, String... k) {
        KEY_OPTIONS.put(type, new java.util.HashSet<String>(java.util.Arrays.asList(k)));
    }

    static {
        // the path: its shape, and the copies' own settings (they only show for the copy kind that uses them)
        keys("path", "smooth", "jitter", "wave", "taper", "copies", "turn", "kickturn", "rowstep", "rowangle", "rowscale", "inch");
        keys("ribbon", "width", "tint", "opacity");
        keys("shape", "width", "tint", "opacity");
        keys("lines", "count", "gap", "width", "opacity");
        keys("dots", "spacing", "size", "scatter", "opacity");
        keys("stamps", "spacing", "size", "scatter", "spin", "opacity");
        keys("grow", "seeds", "length", "branches", "spread", "width", "speed", "opacity");
        keys("cells", "size", "band", "seam", "width", "opacity");
        keys("contours", "band", "spacing", "angle", "width", "opacity");
        keys("emit", "amount", "rate", "speed", "fan", "gravity", "lifetime", "size", "opacity");
    }

    /** an option the Lab shows without More, for this family ("path" for the path) */
    static boolean isKeyOption(String type, String bare) {
        java.util.Set<String> k = KEY_OPTIONS.get(type);
        return k == null || k.contains(bare);
    }

    /** a family's options as the Lab lists them: its own first (in keysFor's order), then the shared ones in COMMON_ORDER */
    static String[] labOrder(String type) {
        List<String> all = java.util.Arrays.asList(keysFor(type));
        List<String> common = java.util.Arrays.asList(COMMON_ORDER);
        List<String> out = new ArrayList<String>();
        for (String k : all) {
            if (!common.contains(k)) {
                out.add(k);
            }
        }
        for (String k : COMMON_ORDER) {
            if (all.contains(k)) {
                out.add(k);
            }
        }
        return out.toArray(new String[0]);
    }

    /** the unit an option is in, read from its own tip so the two never disagree: px, px/s, deg, deg/s, %, ms, s or "" */
    static String unit(String key) {
        Range g = range(key);
        if (g == null || g.tip == null) {
            return "";
        }
        String t = g.tip.toLowerCase(java.util.Locale.ROOT);
        String[][] units = {{"degrees a second", "\u00b0/s"}, {"pixels a second", "px/s"}, {"in milliseconds", "ms"}, {"in ms", "ms"},
            {"in seconds", "s"}, {"pixels", "px"}, {"degrees", "\u00b0"}, {"percent", "%"}, {"%", "%"}};
        String best = "";
        int at = Integer.MAX_VALUE;
        for (String[] u : units) {
            int i = t.indexOf(u[0]);
            if (i >= 0 && i < at) {   // the first unit the tip names (a longer match at the same place was listed first)
                at = i;
                best = u[1];
            }
        }
        if (t.startsWith("seconds ") && at > 0) {
            best = "s";
        }
        return best;
    }

    /** "Jitter (px)": an option's name with its unit */
    static String labelWithUnit(String key) {
        Range g = range(key);
        String u = unit(key);
        return g == null ? key : u.length() == 0 ? g.label : g.label + " (" + u + ")";
    }

    /** One layer of marks */
    public static final class Layer {

        public String type = "ribbon", colour = "mine", shape = "star";
        /** the colours the colour rule runs through: "" = your two colours, else a palette's name */
        public String gradient = "";
        /** Colour alternate 1 and 2: the layer's own two colours, "#rrggbb,#rrggbb" ("" = your two) */
        public String alts = "";
        private String altsRead;
        private java.awt.Color[] altsCache;

        /** Colour alternate 1 (which 0) or 2 (which 1), or the fallback when the layer has none */
        public java.awt.Color alt(int which, java.awt.Color fallback) {
            String a = alts;
            if (!a.equals(altsRead)) {
                altsCache = altColours(a);
                altsRead = a;
            }
            java.awt.Color[] c = altsCache;
            return c == null ? fallback : c[which == 0 ? 0 : 1];
        }

        /** shape layers: one of STYLES */
        public String style = "fill";
        /** false: the layer draws nothing (the Lab's light bulb; "L2.on = off" in the file, a variation can change it) */
        public boolean on = true;
        /** a grain picture ("" none): a file in textures/grain, or fill/file from textures/fill */
        public String texture = "";
        /** one of SHADINGS: how the graphics card shades the layer's strokes */
        public String shading = "flat";
        /** dots: the drawn nib (AlcNib text, up to five shapes; "" = round dots) and how the dots pick its shapes */
        public String nib = "", pick = "order";
        /** the gradient runs there and back: how many times, one of PONGS */
        public String pingpong = "off";

        /** what moves that gradient along (one of AlcLab.SLIDES) and which way (one of AlcLab.SLIDE_WAYS) */
        public String slide = "off", slideWay = "one way", slideSync = "each its own";

        /** does its gradient travel? Only one that runs there and back: any other would show a seam */
        public boolean slides() {
            return pongs() > 0 && !"off".equals(slide);
        }

        /** its colours change places on every beat, bar, kick or snare: one of AlcLab.SWAPS */
        public String swap = "off";

        /** the hits that swap its colours (null: nothing does, or its colour rule has no two ends to swap) */
        public String swapSource() {
            return isPalette(colour) || "spectrum".equals(colour) ? null : AlcLab.swapSource(swap);
        }

        /** ...as a number, 0 when its colour rule has no run to turn round (marks that take the colours in turn) */
        public int pongs() {
            boolean points = "dots".equals(type) || "stamps".equals(type), line = "ribbon".equals(type) || "lines".equals(type) || "shape".equals(type);
            return "along".equals(colour) || "inward".equals(colour) && !points || "across".equals(colour) && line ? Math.max(0, indexOf(PONGS, pingpong)) : 0;
        }
        /** grow layers: the planning rule (AlcGrow.FORMS) and which way the branches head (AlcGrow.TOWARDS) */
        public String form = "roots", toward = "out";
        /** cells layers: the pattern (AlcCells.PATTERNS) and how the cells are drawn (AlcCells.STYLES) */
        public String pattern = "voronoi", cellStyle = "fill";
        /** contours layers: the field the lines are traced from (AlcContours.FIELDS) */
        public String field = "lines";
        /** emit layers: what throws the particles (AlcEmit.TRIGGERS), what they are (PARTICLES), where they head (AIMS) */
        public String emitOn = "kick", particle = "dots", aim = "out";
        final Map<String, Float> values = new LinkedHashMap<String, Float>();

        Layer(String type) {
            this.type = indexOf(TYPES, type) >= 0 ? type : "ribbon";
            if ("lines".equals(this.type)) {
                values.put("width", 2f);
            } else if ("stamps".equals(this.type)) {
                values.put("spacing", 24f);
                values.put("size", 12f);
            } else if ("shape".equals(this.type)) {
                values.put("width", 3f);
            } else if ("grow".equals(this.type)) {
                values.put("width", 3f);
            } else if ("cells".equals(this.type)) {
                values.put("size", 30f);
                values.put("width", 2f);
            } else if ("contours".equals(this.type)) {
                values.put("spacing", 8f);
                values.put("width", 1f);
            } else if ("emit".equals(this.type)) {
                values.put("speed", 200f);
            }
        }

        Layer copy() {
            Layer l = new Layer(type);
            l.colour = colour;
            l.shape = shape;
            l.gradient = gradient;
            l.alts = alts;
            l.style = style;
            l.texture = texture;
            l.shading = shading;
            l.nib = nib;
            l.pick = pick;
            l.pingpong = pingpong;
            l.swap = swap;
            l.slide = slide;
            l.slideWay = slideWay;
            l.slideSync = slideSync;
            l.form = form;
            l.toward = toward;
            l.pattern = pattern;
            l.cellStyle = cellStyle;
            l.field = field;
            l.emitOn = emitOn;
            l.particle = particle;
            l.aim = aim;
            l.on = on;
            l.values.clear();
            l.values.putAll(values);
            return l;
        }
    }

    /** A wire: source -> shape -> from..to, multiplying the setting */
    public static final class Wire {

        public String target, source, shape = "straight";
        public float from = 0, to = 1;
        public int decay;
        public boolean live;

        public Wire(String target, String source) {
            this.target = target;
            this.source = source;
        }

        Wire copy() {
            Wire w = new Wire(target, source);
            w.shape = shape;
            w.from = from;
            w.to = to;
            w.decay = decay;
            w.live = live;
            return w;
        }

        String write() {
            return target + " <- " + source + ", " + shape + ", " + num(from) + " .. " + num(to) + ", "
                    + (live ? "live" : "ink") + (decay > 0 ? ", decay " + decay : "");
        }
    }

    public String name = "Untitled";
    /** the recipe's own Fill: one of FILLS, or "" for the toolbar's */
    public String fill = "";
    /** Flow: one of AlcFlow.SOURCES, and the walls it keeps to (one of AlcFlow.WALLS) */
    public String flowSource = "off", walls = "edge";
    /** Flag: which end is held (one of AlcFlag.PINS) */
    public String pin = "start";
    /** the path's routing (AlcPathShape.ROUTES): as drawn, or straight runs at 45 or 90 degrees */
    public String route = "free";
    /** where the stroke's copies go (AlcCopies.KINDS): off, mirror, kaleido, spin or row */
    public String copyKind = "off";
    /** how Crawl moves (AlcCopies.CRAWL_MODES) */
    public String crawlMode = "inch";
    /** Keep: when a stroke over Keep starts to dissolve (LIFE_STARTS) */
    public String lifeStart = "now";
    /** Hush: what it listens for (LIFE_LISTENS); Hold: the strokes stop moving while hushed */
    public String lifeListen = "both";
    public boolean lifeHold;
    /** Age colour: also ages a step each beat or bar (AGE_CLOCKS); straight or round the colour wheel (AGE_PATHS) */
    public String ageClock = "off", agePath = "straight";
    /** Ghosts: the copies' colours follow the pitch (off: red and cyan) */
    public boolean ghostPitch = true;
    public Layer[] layers = {new Layer("ribbon")};
    final Map<String, Float> path = new LinkedHashMap<String, Float>();
    public final List<Wire> wires = new ArrayList<Wire>();

    // ---------------------------------------------------------------- pins, toolbar values, variations

    /** Settings a brush can pin to the toolbar */
    public static final int MAX_PINS = 8;
    /** Toolbar values a brush (or a variation) can keep: Size, Reaction, Steps, Fill angle, Rows, Gap, Outline */
    public static final String[] TOOLBAR_KEYS = {"size", "reaction", "steps", "angle", "rows", "gap", "outline"};
    private static final float[][] TOOLBAR_RANGES = {{10, 300}, {0, 200}, {6, 32}, {0, 180}, {4, 120}, {0, 20}, {0, 1}};
    private static final float[] TOOLBAR_STARTS = {100, 100, 8, 0, 12, 4, 0};
    /** those that say how it fills, as the Brush Lab's Path page has them */
    static final String[] FILL_KEYS = {"angle", "rows", "gap", "outline", "steps"};

    /** the least and the most of a toolbar value, and what the toolbar starts with */
    static float[] toolbarRange(String key) {
        int i = indexOf(TOOLBAR_KEYS, key);
        return new float[]{TOOLBAR_RANGES[i][0], TOOLBAR_RANGES[i][1], TOOLBAR_STARTS[i]};
    }

    /** The settings on the toolbar, in order (each one this brush has) */
    public final List<String> pins = new ArrayList<String>();
    /** Toolbar values this brush keeps (only the ones set) */
    public final Map<String, Float> toolbar = new LinkedHashMap<String, Float>();
    /** Named versions of the brush: each only what it changes */
    public final List<Variation> variations = new ArrayList<Variation>();

    /** A named version of a brush: the keys it changes (as canonical() writes them) and their values */
    public static final class Variation {

        public final String name;
        public final LinkedHashMap<String, String> over = new LinkedHashMap<String, String>();

        Variation(String name) {
            this.name = name;
        }

        Variation copy(String as) {
            Variation v = new Variation(as);
            v.over.putAll(over);
            return v;
        }
    }

    /** A toolbar value clamped to its range; NaN for an unknown key */
    public static float toolbarClamp(String key, float v) {
        int i = indexOf(TOOLBAR_KEYS, key);
        if (i < 0) {
            return Float.NaN;
        }
        float c = Float.isNaN(v) ? TOOLBAR_RANGES[i][0] : Math.max(TOOLBAR_RANGES[i][0], Math.min(TOOLBAR_RANGES[i][1], v));
        return "outline".equals(key) ? Math.round(c) : c;
    }

    /** Is this a setting of the path or of its layer's type (what a pin can show)? */
    public boolean isSetting(String key) {
        if (!has(key)) {
            return false;
        }
        int l = layerOf(key);
        return l == -1 || indexOf(keysFor(layers[l].type), base(key)) >= 0;
    }

    /** Pins from a list: settings of this brush, no repeats, eight at most */
    public void setPins(List<String> keys) {
        List<String> keep = new ArrayList<String>();
        for (String k : keys) {
            String t = k.trim();
            if (keep.size() < MAX_PINS && isSetting(t) && !keep.contains(t)) {
                keep.add(t);
            }
        }
        pins.clear();
        pins.addAll(keep);
    }

    private static List<String> list(String csv) {
        List<String> out = new ArrayList<String>();
        for (String k : csv.split(",")) {
            if (k.trim().length() > 0) {
                out.add(k.trim());
            }
        }
        return out;
    }

    private static String join(List<String> l, String sep) {
        StringBuilder b = new StringBuilder();
        for (String k : l) {
            if (b.length() > 0) {
                b.append(sep);
            }
            b.append(k);
        }
        return b.toString();
    }

    /** A variation name as kept (trimmed), or null if it can't be one */
    public static String cleanVariationName(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        if (t.length() == 0 || t.length() > 40 || "base".equalsIgnoreCase(t)) {
            return null;
        }
        for (char c : t.toCharArray()) {
            if ("[]=#;".indexOf(c) >= 0 || c < ' ') {
                return null;
            }
        }
        return t;
    }

    /** The variation by name, or null */
    public Variation variation(String name) {
        for (Variation v : variations) {
            if (v.name.equals(name)) {
                return v;
            }
        }
        return null;
    }

    /** Add a variation, or replace what one changes; false for a name that can't be one */
    public boolean putVariation(String name, Map<String, String> over) {
        String n = cleanVariationName(name);
        if (n == null) {
            return false;
        }
        Variation v = variation(n);
        if (v == null) {
            v = new Variation(n);
            variations.add(v);
        }
        LinkedHashMap<String, String> keep = new LinkedHashMap<String, String>(over);
        for (Map.Entry<String, String> e : v.over.entrySet()) {
            if (graph != null && !e.getKey().startsWith("toolbar.") && !graph.takes(e.getKey()) && !keep.containsKey(e.getKey())) {
                keep.put(e.getKey(), e.getValue());   // a newer Kinseam's
            }
        }
        v.over.clear();
        v.over.putAll(keep);
        return true;
    }

    public boolean renameVariation(String from, String to) {
        String n = cleanVariationName(to);
        Variation v = variation(from);
        if (n == null || v == null || (variation(n) != null && !n.equals(from))) {
            return false;
        }
        variations.set(variations.indexOf(v), v.copy(n));
        return true;
    }

    public boolean deleteVariation(String name) {
        Variation v = variation(name);
        return v != null && variations.remove(v);
    }

    /** A copy with the variation's changes made (the base for Base, null, "" or a name it doesn't have); it has no variations of its own */
    public AlcRecipe resolve(String variation) {
        AlcRecipe r = copy();
        r.variations.clear();
        r.variant = "";
        Variation v = variation == null ? null : variation(variation);
        if (v != null) {
            r.variant = v.name;
            for (Map.Entry<String, String> e : v.over.entrySet()) {
                r.over(e.getKey(), e.getValue());
            }
        }
        return r;
    }

    /** One change as a variation keeps it (a canonical() key and its text; bad values are left out) */
    public void applyOver(String key, String value) {
        over(key, value);
    }

    /** One change of a variation (bad values are left out) */
    private void over(String key, String value) {
        if (graph != null && !key.startsWith("toolbar.")) {
            graph.over(key, value);
        } else if (key.equals("fill")) {
            String f = value.trim().toLowerCase(Locale.ROOT);
            fill = indexOf(FILLS, f) >= 0 ? f : "";
        } else if (key.equals("flow.source") || key.equals("flow.walls") || key.equals("flow.pin")) {
            flowChoice(key, value);
        } else if (key.equals("path.route")) {
            String v = value.trim().toLowerCase(Locale.ROOT);
            route = indexOf(AlcPathShape.ROUTES, v) >= 0 ? v : "free";
        } else if (key.equals("path.copykind")) {
            String v = value.trim().toLowerCase(Locale.ROOT);
            copyKind = indexOf(AlcCopies.KINDS, v) >= 0 ? v : "off";
        } else if (key.equals("path.crawlmode")) {
            String v = value.trim().toLowerCase(Locale.ROOT);
            crawlMode = indexOf(AlcCopies.CRAWL_MODES, v) >= 0 ? v : "inch";
        } else if (key.equals("life.start") || key.equals("life.listen") || key.equals("life.hold")
                || key.equals("life.ageclock") || key.equals("life.agepath") || key.equals("life.ghostpitch")) {
            lifeChoice(key, value);
        } else if (key.equals("pins")) {
            setPins(list(value));
        } else if (key.startsWith("toolbar.")) {
            String k = key.substring(8);
            if (value.trim().length() == 0) {
                toolbar.remove(k);
            } else {
                try {
                    float c = toolbarClamp(k, Float.parseFloat(value.trim()));
                    if (!Float.isNaN(c)) {
                        toolbar.put(k, c);
                    }
                } catch (NumberFormatException ex) {
                    // keep the base
                }
            }
        } else if (key.startsWith("wires ")) {
            String t = key.substring(6).trim();
            if (!has(t)) {
                return;
            }
            for (java.util.Iterator<Wire> it = wires.iterator(); it.hasNext();) {
                if (it.next().target.equals(t)) {
                    it.remove();
                }
            }
            for (String w : value.split(";")) {
                Wire wire = w.trim().length() == 0 ? null : parseWire(w.trim());
                if (wire != null && wire.target.equals(t) && wiresFor(t).size() < MAX_WIRES) {
                    wires.add(wire);
                }
            }
        } else {
            value(key, value);
        }
    }

    /** Everything a brush sets, as text by key: what a variation can change, and what diff() compares */
    public Map<String, String> canonical() {
        Map<String, String> m = new LinkedHashMap<String, String>();
        if (graph != null) {
            m.putAll(graph.settings());
            for (String k : TOOLBAR_KEYS) {
                if (toolbar.containsKey(k)) {
                    m.put("toolbar." + k, num(toolbar.get(k)));
                }
            }
            return m;
        }
        m.put("fill", fill);
        for (String k : PATH_KEYS) {
            m.put("path." + k, num(get("path." + k)));
        }
        m.put("path.route", route);
        m.put("path.copykind", copyKind);
        m.put("path.crawlmode", crawlMode);
        for (String k : SHAPER_KEYS) {
            m.put("path." + k, num(get("path." + k)));
        }
        m.put("flow.source", flowSource);
        m.put("flow.walls", walls);
        m.put("flow.pin", pin);
        for (String k : FLOW_KEYS) {
            m.put("flow." + k, num(get("flow." + k)));
        }
        m.put("life.start", lifeStart);
        m.put("life.listen", lifeListen);
        m.put("life.hold", lifeHold ? "on" : "off");
        m.put("life.ageclock", ageClock);
        m.put("life.agepath", agePath);
        m.put("life.ghostpitch", ghostPitch ? "on" : "off");
        for (String k : LIFE_KEYS) {
            m.put("life." + k, num(get("life." + k)));
        }
        for (int i = 0; i < layers.length; i++) {
            Layer l = layers[i];
            String p = "L" + (i + 1) + ".";
            m.put(p + "colour", l.colour);
            m.put(p + "gradient", l.gradient);
            m.put(p + "alts", l.alts);
            m.put(p + "texture", l.texture);
            m.put(p + "shape", l.shape);
            m.put(p + "style", l.style);
            m.put(p + "shading", l.shading);
            m.put(p + "on", l.on ? "on" : "off");
            m.put(p + "nib", l.nib);
            m.put(p + "pick", l.pick);
            m.put(p + "pingpong", l.pingpong);
            m.put(p + "swap", l.swap);
            m.put(p + "slide", l.slide);
            m.put(p + "slideway", l.slideWay);
            m.put(p + "slidesync", l.slideSync);
            if ("grow".equals(l.type)) {
                m.put(p + "form", l.form);
                m.put(p + "toward", l.toward);
            }
            if ("cells".equals(l.type)) {
                m.put(p + "pattern", l.pattern);
                m.put(p + "cellstyle", l.cellStyle);
            }
            if ("contours".equals(l.type)) {
                m.put(p + "field", l.field);
            }
            if ("emit".equals(l.type)) {
                m.put(p + "emiton", l.emitOn);
                m.put(p + "particle", l.particle);
                m.put(p + "aim", l.aim);
            }
            for (String k : keysFor(l.type)) {
                m.put(p + k, num(get(p + k)));
            }
        }
        m.put("pins", join(pins, ", "));
        for (String k : TOOLBAR_KEYS) {
            if (toolbar.containsKey(k)) {
                m.put("toolbar." + k, num(toolbar.get(k)));
            }
        }
        Map<String, List<String>> byTarget = new LinkedHashMap<String, List<String>>();
        for (Wire w : wires) {
            List<String> l = byTarget.get(w.target);
            if (l == null) {
                l = new ArrayList<String>();
                byTarget.put(w.target, l);
            }
            l.add(w.write());
        }
        for (Map.Entry<String, List<String>> e : byTarget.entrySet()) {
            m.put("wires " + e.getKey(), join(e.getValue(), " ; "));
        }
        return m;
    }

    /** Same number of layers, of the same types; the same nodes and wires */
    public static boolean sameLayers(AlcRecipe a, AlcRecipe b) {
        if (a.graph != null || b.graph != null) {
            return a.graph != null && b.graph != null && a.graph.sameNodes(b.graph);
        }
        if (a.layers.length != b.layers.length) {
            return false;
        }
        for (int i = 0; i < a.layers.length; i++) {
            if (!a.layers[i].type.equals(b.layers[i].type)) {
                return false;
            }
        }
        return true;
    }

    /** What the edited copy changes from the base, as a variation keeps it; the layers must be the same */
    public static Map<String, String> diff(AlcRecipe base, AlcRecipe edited) {
        if (!sameLayers(base, edited)) {
            throw new IllegalArgumentException("a variation keeps the base's layers");
        }
        Map<String, String> b = base.canonical(), e = edited.canonical(), out = new LinkedHashMap<String, String>();
        for (Map.Entry<String, String> x : e.entrySet()) {
            if (!x.getValue().equals(b.get(x.getKey()))) {
                out.put(x.getKey(), x.getValue());
            }
        }
        for (String k : b.keySet()) {
            if (!e.containsKey(k)) {
                out.put(k, "");   // gone in the edit: no toolbar value, no wires
            }
        }
        return out;
    }

    /** A key moved to another layer: map[old layer] = new layer, or -1 for gone; null if gone */
    private static String moveKey(String key, int[] map) {
        String k = key.startsWith("wires ") ? key.substring(6) : key;
        int l = layerOf(k);
        if (l < 0) {
            return key;
        }
        if (l >= map.length || map[l] < 0) {
            return null;
        }
        String moved = "L" + (map[l] + 1) + "." + base(k);
        return key.startsWith("wires ") ? "wires " + moved : moved;
    }

    /** Where each layer as read from the file is now (null: none moved since); map[read] = now, -1 removed */
    private int[] sinceRead;

    /** Variations read before another copy's layers moved, removed or were copied: follow them the same way */
    void relayerLike(AlcRecipe edited) {
        if (edited.sinceRead != null) {
            relayer(edited.sinceRead.clone());
        }
    }

    /** this copy now matches its file (saved): no layer moves pending */
    void savedNow() {
        sinceRead = null;
    }

    /** Pins and variations follow layers that moved (map[old] = new, -1 for removed) */
    private void relayer(int[] map) {
        int[] was = sinceRead;
        if (was == null) {
            was = new int[map.length];
            for (int i = 0; i < was.length; i++) {
                was[i] = i;
            }
        }
        sinceRead = new int[was.length];
        for (int i = 0; i < was.length; i++) {
            sinceRead[i] = was[i] < 0 ? -1 : was[i] < map.length ? map[was[i]] : was[i];
        }
        List<String> p = new ArrayList<String>();
        for (String k : pins) {
            String m = moveKey(k, map);
            if (m != null) {
                p.add(m);
            }
        }
        pins.clear();
        pins.addAll(p);
        for (Variation v : variations) {
            LinkedHashMap<String, String> o = new LinkedHashMap<String, String>();
            for (Map.Entry<String, String> e : v.over.entrySet()) {
                String m = moveKey(e.getKey(), map);
                if (m == null) {
                    continue;
                }
                String val = e.getValue();
                if (m.startsWith("wires ")) {
                    List<String> ws = new ArrayList<String>();
                    for (String w : val.split(";")) {
                        Wire wire = w.trim().length() == 0 ? null : parseWire(w.trim());
                        if (wire != null) {
                            wire.target = m.substring(6);
                            ws.add(wire.write());
                        }
                    }
                    val = join(ws, " ; ");
                } else if (e.getKey().equals("pins")) {
                    List<String> vp = new ArrayList<String>();
                    for (String k : list(val)) {
                        String mk = moveKey(k, map);
                        if (mk != null) {
                            vp.add(mk);
                        }
                    }
                    val = join(vp, ", ");
                }
                o.put(m, val);
            }
            v.over.clear();
            v.over.putAll(o);
        }
    }

    private int[] identity(int n) {
        int[] m = new int[n];
        for (int i = 0; i < n; i++) {
            m[i] = i;
        }
        return m;
    }

    /** flow.source or flow.walls from text (unknown words fall back to off / the canvas edge) */
    private void flowChoice(String key, String value) {
        String v = value.trim().toLowerCase(Locale.ROOT);
        if (key.equals("flow.source")) {
            flowSource = indexOf(AlcFlow.SOURCES, v) >= 0 ? v : "off";
        } else if (key.equals("flow.pin")) {
            pin = indexOf(AlcFlag.PINS, v) >= 0 ? v : "start";
        } else {
            walls = indexOf(AlcFlow.WALLS, v) >= 0 ? v : "edge";
        }
    }

    /** life.start, life.listen or life.hold from text (unknown words: at once, both, off) */
    private void lifeChoice(String key, String value) {
        String v = value.trim().toLowerCase(Locale.ROOT);
        if (key.equals("life.start")) {
            lifeStart = indexOf(LIFE_STARTS, v) >= 0 ? v : "now";
        } else if (key.equals("life.listen")) {
            lifeListen = indexOf(LIFE_LISTENS, v) >= 0 ? v : "both";
        } else if (key.equals("life.ageclock")) {
            ageClock = indexOf(AGE_CLOCKS, v) >= 0 ? v : "off";
        } else if (key.equals("life.agepath")) {
            agePath = indexOf(AGE_PATHS, v) >= 0 ? v : "straight";
        } else if (key.equals("life.ghostpitch")) {
            ghostPitch = !("off".equals(v) || "false".equals(v) || "0".equals(v));
        } else {
            lifeHold = "on".equals(v) || "true".equals(v) || "1".equals(v);
        }
    }

    /** a grow layer is on: branches are planned out of the strokes and grown */
    public static boolean grows(AlcRecipe r) {
        return hasLayer(r, "grow");
    }

    /** a cells layer is on: the strokes are cut into cells */
    public static boolean celled(AlcRecipe r) {
        return hasLayer(r, "cells");
    }

    /** a contours layer is on: lines are traced over the strokes */
    public static boolean contoured(AlcRecipe r) {
        return hasLayer(r, "contours");
    }

    /** an emit layer is on: particles are thrown off the strokes */
    public static boolean emits(AlcRecipe r) {
        return hasLayer(r, "emit");
    }

    /** a layer of this type is on */
    public static boolean hasLayer(AlcRecipe r, String type) {
        for (Layer l : r.layers) {
            if (l.on && type.equals(l.type)) {
                return true;
            }
        }
        return false;
    }

    /** Wear is on: the strokes crumble and fade away over Wear life bars */
    public static boolean wears(AlcRecipe r) {
        return r.get("life.wear") > 0 || !r.wiresFor("life.wear").isEmpty();
    }

    /** Ghosts are on: two coloured copies of each shape pull apart with the music */
    public static boolean ghosts(AlcRecipe r) {
        return r.get("life.split") > 0 || !r.wiresFor("life.split").isEmpty();
    }

    /** Age colour is on: strokes move to their end colour as newer ones arrive */
    public static boolean ages(AlcRecipe r) {
        return trailCount(r.get("life.trail")) > 0 || !r.wiresFor("life.trail").isEmpty();
    }

    /** Trail as it is used: 0 (off) or 3..60 */
    public static int trailCount(float v) {
        int k = Math.round(v);
        return k <= 0 ? 0 : Math.max(TRAIL_MIN, Math.min(TRAIL_MAX, k));
    }

    /** how far along to its end colour a stroke this old is, 0..1 */
    public static float ageMix(float age, int trail) {
        return trail <= 1 ? 1f : Math.max(0f, Math.min(1f, age / (trail - 1)));
    }

    /** Ripple answers the music: the strokes push the ink floating in the canvas fluid, which swings back */
    public static boolean ripples(AlcRecipe r) {
        return r.get("life.ripbass") != 0 || r.get("life.ripkick") != 0 || !r.wiresFor("life.ripbass").isEmpty() || !r.wiresFor("life.ripkick").isEmpty();
    }

    /** Ripple pen: the pen makes ripples as it draws */
    public static boolean penRipples(AlcRecipe r) {
        return r.get("life.rippen") > 0 || !r.wiresFor("life.rippen").isEmpty();
    }

    /** Breathe is on: the strokes swell, jump, turn or flicker with the music */
    public static boolean breathes(AlcRecipe r) {
        for (String k : new String[]{"life.swell", "life.kick", "life.wobble", "life.flicker"}) {
            if (r.get(k) > 0 || !r.wiresFor(k).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** Hush is on: the strokes grey, dim or hold when the music thins */
    public static boolean hushes(AlcRecipe r) {
        if (r.lifeHold || r.get("life.grey") > 0 || r.get("life.dim") > 0) {
            return true;
        }
        return !r.wiresFor("life.grey").isEmpty() || !r.wiresFor("life.dim").isEmpty();
    }

    /** the file says nothing of Life unless something about it is set */
    private boolean hasLifeLines() {
        if (!"now".equals(lifeStart) || !"both".equals(lifeListen) || lifeHold || !"off".equals(ageClock) || !"straight".equals(agePath) || !ghostPitch) {
            return true;
        }
        for (String k : LIFE_KEYS) {
            if (path.containsKey("life." + k)) {
                return true;
            }
        }
        for (Wire w : wires) {
            if (w.target.startsWith("life.")) {
                return true;
            }
        }
        return false;
    }

    /** Keep as it is used: 0 (off) or 3..24 */
    public static int keepCount(float v) {
        int k = Math.round(v);
        return k <= 0 ? 0 : Math.max(KEEP_MIN, Math.min(KEEP_MAX, k));
    }

    /** the file says nothing of the path shapers unless one is set */
    private boolean hasShaperLines() {
        if (!"free".equals(route) || !"off".equals(copyKind) || !"inch".equals(crawlMode)) {
            return true;
        }
        for (String k : SHAPER_KEYS) {
            if (path.containsKey(k)) {
                return true;
            }
        }
        return false;
    }

    /** how many copies of the stroke the brush draws besides it (0 with no copy kind) */
    public static int copies(AlcRecipe r) {
        return "off".equals(r.copyKind) ? 0 : Math.round(Math.max(0, Math.min(AlcCopies.MAX, r.get("path.copies"))));
    }

    /** a path shaper moves with the music: the stroke is laid out again every frame it plays */
    public static boolean livePath(AlcRecipe r) {
        return r.get("path.scope") > 0 || r.get("path.comb") > 0 || r.get("path.glitch") > 0
                || !r.wiresFor("path.scope").isEmpty() || !r.wiresFor("path.comb").isEmpty() || !r.wiresFor("path.glitch").isEmpty();
    }

    /** the file says nothing of Flow unless something about it is set (older brushes read and write as before) */
    private boolean hasFlowLines() {
        if (!"off".equals(flowSource) || !"edge".equals(walls) || !"start".equals(pin)) {
            return true;
        }
        for (String k : FLOW_KEYS) {
            if (path.containsKey("flow." + k)) {
                return true;
            }
        }
        return false;
    }

    /** Kinseam: a brush made of nodes (null: a list brush). Its list part is one layer, switched off */
    public AlcGraph graph;

    /** the variation this was resolved to ("": its base) */
    private String variant = "";

    /** Where a node brush's pins stand now: each variation has its own, so switching moves no stroke already drawn */
    public AlcGraphPins pinsNow() {
        return AlcGraphPins.of(name, variant);
    }

    static AlcRecipe ofGraph(String name, AlcGraph g) {
        AlcRecipe r = new AlcRecipe();
        if (name.length() > 0) {
            r.name = name;
        }
        r.layers[0].on = false;
        r.graph = g;
        return r;
    }

    /** This brush (a copy, to draw with) with the Flow and Over time of a node brush's Brush node where a list brush has
     *  them, so a stroke has one way to flow and age. A wire into one is NODES here: the stroke asks its nodes */
    public AlcRecipe withBrush() {
        AlcGraph.Node b = graph == null ? null : graph.brush();
        if (b == null) {
            return this;
        }
        wires.clear();
        for (AlcNodes.Setting s : AlcNodes.get(b.type).settings) {
            AlcGraph.Wire w = graph.into(b.id, s.key);
            if (s.choices == null) {
                set(s.key, graph.num(b, s.key));
            } else if (AlcNodes.FLOW.equals(s.section)) {
                flowChoice(s.key, graph.choice(b, s.key));
            } else {
                lifeChoice(s.key, graph.choice(b, s.key));
            }
            if (w != null && w.broken == null) {
                wires.add(new Wire(s.key, NODES));
            }
        }
        return this;
    }

    public static final String NODES = "Nodes";

    public AlcRecipe copy() {
        AlcRecipe r = new AlcRecipe();
        r.name = name;
        r.graph = graph == null ? null : graph.copy();
        r.variant = variant;
        r.fill = fill;
        r.flowSource = flowSource;
        r.walls = walls;
        r.pin = pin;
        r.route = route;
        r.copyKind = copyKind;
        r.crawlMode = crawlMode;
        r.lifeStart = lifeStart;
        r.lifeListen = lifeListen;
        r.lifeHold = lifeHold;
        r.ageClock = ageClock;
        r.agePath = agePath;
        r.ghostPitch = ghostPitch;
        r.layers = new Layer[layers.length];
        for (int i = 0; i < layers.length; i++) {
            r.layers[i] = layers[i].copy();
        }
        r.path.putAll(path);
        for (Wire w : wires) {
            r.wires.add(w.copy());
        }
        r.pins.addAll(pins);
        r.toolbar.putAll(toolbar);
        for (Variation v : variations) {
            r.variations.add(v.copy(v.name));
        }
        r.sinceRead = sinceRead == null ? null : sinceRead.clone();
        return r;
    }

    /** The layer a key belongs to (L1 = 0), -1 for the path, -2 if neither */
    static int layerOf(String key) {
        if (key.startsWith("path.") || key.startsWith("flow.") || key.startsWith("life.")) {
            return -1;
        }
        if (key.length() > 3 && key.charAt(0) == 'L' && key.charAt(2) == '.' && Character.isDigit(key.charAt(1))) {
            return key.charAt(1) - '1';
        }
        return -2;
    }

    /** Is this a setting of this recipe (path.x, or Ln.x with an existing layer)? */
    public boolean has(String key) {
        int l = layerOf(key);
        return range(key) != null && (l == -1 ? (key.startsWith("flow.") ? indexOf(FLOW_KEYS, base(key)) >= 0 : key.startsWith("life.") ? indexOf(LIFE_KEYS, base(key)) >= 0
                : indexOf(PATH_KEYS, base(key)) >= 0 || indexOf(SHAPER_KEYS, base(key)) >= 0)
                : l >= 0 && l < layers.length);
    }

    /** A setting's home value (its default when not set) */
    public float get(String key) {
        Range g = range(key);
        if (g == null) {
            return 0;
        }
        int l = layerOf(key);
        Float v = l == -1 ? path.get(pathKey(key)) : l >= 0 && l < layers.length ? layers[l].values.get(base(key)) : null;
        return v == null ? g.def : v;
    }

    /** Set a home value, clamped to its range; unknown keys are ignored */
    public void set(String key, float v) {
        if (!has(key)) {
            return;
        }
        float c = range(key).clamp(v);
        int l = layerOf(key);
        if (l == -1) {
            path.put(pathKey(key), c);
        } else {
            layers[l].values.put(base(key), c);
        }
    }

    public List<Wire> wiresFor(String key) {
        List<Wire> out = new ArrayList<Wire>(2);
        for (Wire w : wires) {
            if (w.target.equals(key)) {
                out.add(w);
            }
        }
        return out;
    }

    /** Add a wire if the setting has room (two at most); null if not */
    public Wire addWire(String key, String source) {
        if (!has(key) || wiresFor(key).size() >= MAX_WIRES) {
            return null;
        }
        Wire w = new Wire(key, source);
        wires.add(w);
        return w;
    }

    /** Add a layer (four at most); null if full */
    public Layer addLayer(String type) {
        if (layers.length >= MAX_LAYERS) {
            return null;
        }
        Layer[] l = java.util.Arrays.copyOf(layers, layers.length + 1);
        l[layers.length] = new Layer(type);
        layers = l;
        return l[layers.length - 1];
    }

    /** Remove a layer (never the last one); its wires go, later layers' wires shift down */
    public void removeLayer(int i) {
        if (layers.length <= 1 || i < 0 || i >= layers.length) {
            return;
        }
        int[] map = identity(layers.length);
        map[i] = -1;
        for (int k = i + 1; k < map.length; k++) {
            map[k] = k - 1;
        }
        relayer(map);
        List<Layer> l = new ArrayList<Layer>(java.util.Arrays.asList(layers));
        l.remove(i);
        layers = l.toArray(new Layer[0]);
        for (java.util.Iterator<Wire> it = wires.iterator(); it.hasNext();) {
            Wire w = it.next();
            int k = layerOf(w.target);
            if (k == i) {
                it.remove();
            } else if (k > i) {
                w.target = "L" + k + "." + base(w.target);
            }
        }
    }

    /** Colour alternate 1 and 2 as saved: #rrggbb,#rrggbb */
    public static String altsOf(java.awt.Color a, java.awt.Color b) {
        return String.format(Locale.ROOT, "#%06x,#%06x", a.getRGB() & 0xffffff, b.getRGB() & 0xffffff);
    }

    /** The two colours of "#rrggbb,#rrggbb", or null */
    public static java.awt.Color[] altColours(String alts) {
        return alts == null ? null : twoColours("two:" + alts.trim());
    }

    /** A gradient of two colours of the brush's own, as saved: two:#rrggbb,#rrggbb */
    public static String twoGradient(java.awt.Color a, java.awt.Color b) {
        return String.format(Locale.ROOT, "two:#%06x,#%06x", a.getRGB() & 0xffffff, b.getRGB() & 0xffffff);
    }

    /** The two colours of a two:#rrggbb,#rrggbb gradient, or null if it is anything else */
    public static java.awt.Color[] twoColours(String gradient) {
        if (gradient == null || !gradient.startsWith("two:")) {
            return null;
        }
        String[] p = gradient.substring(4).split(",");
        if (p.length != 2) {
            return null;
        }
        java.awt.Color[] out = new java.awt.Color[2];
        for (int i = 0; i < 2; i++) {
            String h = p[i].trim();
            if (!h.matches("#[0-9a-fA-F]{6}")) {
                return null;
            }
            out[i] = new java.awt.Color(Integer.parseInt(h.substring(1), 16));
        }
        return out;
    }

    /** Copy a layer just below itself, with its own copies of its wires (four layers at most); null if full */
    public Layer duplicateLayer(int i) {
        if (layers.length >= MAX_LAYERS || i < 0 || i >= layers.length) {
            return null;
        }
        int[] map = identity(layers.length);
        for (int k = i + 1; k < map.length; k++) {
            map[k] = k + 1;
        }
        relayer(map);
        List<Layer> l = new ArrayList<Layer>(java.util.Arrays.asList(layers));
        Layer copy = layers[i].copy();
        l.add(i + 1, copy);
        layers = l.toArray(new Layer[0]);
        List<Wire> copies = new ArrayList<Wire>();
        for (Wire w : wires) {
            int k = layerOf(w.target);
            if (k == i) {
                Wire c = w.copy();
                c.target = "L" + (i + 2) + "." + base(w.target);
                copies.add(c);
            } else if (k > i) {
                w.target = "L" + (k + 2) + "." + base(w.target);
            }
        }
        wires.addAll(copies);
        return copy;
    }

    /** Move a layer one place up (by -1) or down (by +1), its wires going with it; false at the ends */
    public boolean moveLayer(int i, int by) {
        int j = i + by;
        if ((by != 1 && by != -1) || i < 0 || i >= layers.length || j < 0 || j >= layers.length) {
            return false;
        }
        int[] map = identity(layers.length);
        map[i] = j;
        map[j] = i;
        relayer(map);
        Layer t = layers[i];
        layers[i] = layers[j];
        layers[j] = t;
        for (Wire w : wires) {
            int k = layerOf(w.target);
            if (k == i) {
                w.target = "L" + (j + 1) + "." + base(w.target);
            } else if (k == j) {
                w.target = "L" + (i + 1) + "." + base(w.target);
            }
        }
        return true;
    }

    /** Change a layer's type, keeping the values the new type shares */
    public void setType(int i, String type) {
        if (i < 0 || i >= layers.length || indexOf(TYPES, type) < 0) {
            return;
        }
        Layer old = layers[i], l = new Layer(type);
        l.colour = old.colour;
        l.shape = old.shape;
        l.gradient = old.gradient;
        l.alts = old.alts;
        l.style = old.style;
        l.texture = old.texture;
        l.shading = old.shading;
        l.nib = old.nib;
        l.pick = old.pick;
        l.pingpong = old.pingpong;
        l.swap = old.swap;
        l.slide = old.slide;
        l.slideWay = old.slideWay;
        l.slideSync = old.slideSync;
        l.form = old.form;
        l.toward = old.toward;
        l.pattern = old.pattern;
        l.cellStyle = old.cellStyle;
        l.field = old.field;
        l.emitOn = old.emitOn;
        l.particle = old.particle;
        l.aim = old.aim;
        l.on = old.on;
        for (Map.Entry<String, Float> e : old.values.entrySet()) {
            if (indexOf(keysFor(type), e.getKey()) >= 0) {
                l.values.put(e.getKey(), e.getValue());
            }
        }
        layers[i] = l;
        setPins(new ArrayList<String>(pins));   // pins the new type doesn't have go
    }

    // ---------------------------------------------------------------- text

    public String write() {
        if (graph != null) {
            StringBuilder b = new StringBuilder(graph.write(name));
            writeVersions(b);
            return b.toString();
        }
        StringBuilder b = new StringBuilder();
        b.append("# Kinseam Brush Lab recipe\n");
        b.append("name = ").append(name).append('\n');
        if (fill.length() > 0) {
            b.append("fill = ").append(fill).append('\n');
        }
        for (String k : PATH_KEYS) {
            b.append("path.").append(k).append(" = ").append(num(get("path." + k))).append('\n');
        }
        if (hasShaperLines()) {
            b.append("path.route = ").append(route).append('\n');
            b.append("path.copykind = ").append(copyKind).append('\n');
            b.append("path.crawlmode = ").append(crawlMode).append('\n');
            for (String k : SHAPER_KEYS) {
                b.append("path.").append(k).append(" = ").append(num(get("path." + k))).append('\n');
            }
        }
        if (hasFlowLines()) {
            b.append("flow.source = ").append(flowSource).append('\n');
            b.append("flow.walls = ").append(walls).append('\n');
            b.append("flow.pin = ").append(pin).append('\n');
            for (String k : FLOW_KEYS) {
                b.append("flow.").append(k).append(" = ").append(num(get("flow." + k))).append('\n');
            }
        }
        if (hasLifeLines()) {
            b.append("life.start = ").append(lifeStart).append('\n');
            b.append("life.listen = ").append(lifeListen).append('\n');
            b.append("life.hold = ").append(lifeHold ? "on" : "off").append('\n');
            b.append("life.ageclock = ").append(ageClock).append('\n');
            b.append("life.agepath = ").append(agePath).append('\n');
            b.append("life.ghostpitch = ").append(ghostPitch ? "on" : "off").append('\n');
            for (String k : LIFE_KEYS) {
                if (k.startsWith("rip") && get("life." + k) == range("life." + k).def) {
                    continue;   // newer: a brush that doesn't ripple is written as before
                }
                b.append("life.").append(k).append(" = ").append(num(get("life." + k))).append('\n');
            }
        }
        for (int i = 0; i < layers.length; i++) {
            Layer l = layers[i];
            String p = "L" + (i + 1) + ".";
            b.append("layer = ").append(l.type).append('\n');
            if (!l.on) {
                b.append(p).append("on = off\n");
            }
            b.append(p).append("colour = ").append(l.colour).append('\n');
            if ("stamps".equals(l.type) || "emit".equals(l.type) && "stamps".equals(l.particle)) {
                b.append(p).append("shape = ").append(l.shape).append('\n');
            }
            if ("shape".equals(l.type)) {
                b.append(p).append("style = ").append(l.style).append('\n');
            }
            if ("grow".equals(l.type)) {
                b.append(p).append("form = ").append(l.form).append('\n');
                b.append(p).append("toward = ").append(l.toward).append('\n');
            }
            if ("cells".equals(l.type)) {
                b.append(p).append("pattern = ").append(l.pattern).append('\n');
                b.append(p).append("cellstyle = ").append(l.cellStyle).append('\n');
            }
            if ("contours".equals(l.type)) {
                b.append(p).append("field = ").append(l.field).append('\n');
            }
            if ("emit".equals(l.type)) {
                b.append(p).append("emiton = ").append(l.emitOn).append('\n');
                b.append(p).append("particle = ").append(l.particle).append('\n');
                b.append(p).append("aim = ").append(l.aim).append('\n');
            }
            if ("dots".equals(l.type) && l.nib.length() > 0) {
                b.append(p).append("nib = ").append(l.nib).append('\n');
            }
            if (("dots".equals(l.type) || isPalette(l.colour)) && !"order".equals(l.pick)) {
                b.append(p).append("pick = ").append(l.pick).append('\n');
            }
            if (l.gradient.length() > 0) {
                b.append(p).append("gradient = ").append(l.gradient).append('\n');
            }
            if (!"off".equals(l.pingpong)) {
                b.append(p).append("pingpong = ").append(l.pingpong).append('\n');
            }
            if (!"off".equals(l.slide)) {
                b.append(p).append("slide = ").append(l.slide).append('\n');
            }
            if (!"one way".equals(l.slideWay)) {
                b.append(p).append("slideway = ").append(l.slideWay).append('\n');
            }
            if (!"each its own".equals(l.slideSync)) {
                b.append(p).append("slidesync = ").append(l.slideSync).append('\n');
            }
            if (!"off".equals(l.swap)) {
                b.append(p).append("swap = ").append(l.swap).append('\n');
            }
            if (l.alts.length() > 0) {
                b.append(p).append("alts = ").append(l.alts).append('\n');
            }
            if (l.texture.length() > 0) {
                b.append(p).append("texture = ").append(l.texture).append('\n');
            }
            if (!"flat".equals(l.shading)) {
                b.append(p).append("shading = ").append(l.shading).append('\n');
            }
            for (String k : keysFor(l.type)) {
                float v = get(p + k);
                // newer settings at their default are left out, so older recipes read the same
                if (("stretch".equals(k) && v == 1) || ("slidespeed".equals(k) && v == 25) || (("rough".equals(k) || "movex".equals(k) || "movey".equals(k) || "grainx".equals(k) || "grainy".equals(k) || "gradstart".equals(k) || "swapfade".equals(k)) && v == 0)
                        || (("grain".equals(k) || "strength".equals(k) || "follow".equals(k)) && v == 100)
                        || (("travel".equals(k) || "pulse".equals(k) || "reach".equals(k) || "fray".equals(k)) && v == 0) || ("depth".equals(k) && "flat".equals(l.shading))) {
                    continue;
                }
                b.append(p).append(k).append(" = ").append(num(v)).append('\n');
            }
        }
        for (Wire w : wires) {
            b.append("wire = ").append(w.write()).append('\n');
        }
        // newer lines an older Kinseam passes over: it reads the base brush
        if (!pins.isEmpty()) {
            b.append("pins = ").append(join(pins, ", ")).append('\n');
        }
        writeVersions(b);
        return b.toString();
    }

    /** the toolbar values it keeps, and its variations */
    private void writeVersions(StringBuilder b) {
        for (String k : TOOLBAR_KEYS) {
            if (toolbar.containsKey(k)) {
                b.append("toolbar.").append(k).append(" = ").append(num(toolbar.get(k))).append('\n');
            }
        }
        for (Variation v : variations) {
            b.append("variation = ").append(v.name).append('\n');
            for (Map.Entry<String, String> e : v.over.entrySet()) {
                b.append('[').append(v.name).append("] ").append(e.getKey()).append(" = ").append(e.getValue()).append('\n');
            }
        }
    }

    /** Take the toolbar's and the variations' lines out of those a graph passed over */
    private void readVersions(List<String> lines) {
        List<String> left = new ArrayList<String>(), later = new ArrayList<String>();
        for (String line : lines) {
            int eq = line.indexOf('=');
            String key = eq < 0 ? "" : line.substring(0, eq).trim(), value = eq < 0 ? "" : line.substring(eq + 1).trim();
            if (key.equals("variation")) {
                String n = cleanVariationName(value);
                if (n != null && variation(n) == null) {
                    variations.add(new Variation(n));
                }
            } else if (key.startsWith("toolbar.") && indexOf(TOOLBAR_KEYS, key.substring(8)) >= 0) {
                over(key, value);
            } else if (line.trim().startsWith("[") && line.indexOf(']') > 0) {
                later.add(line);
            } else {
                left.add(line);
            }
        }
        for (String line : later) {
            String l = line.trim();
            int end = l.indexOf(']'), eq = l.indexOf('=', end);
            Variation v = variation(l.substring(1, end).trim());
            if (v != null && eq > 0 && l.substring(end + 1, eq).trim().length() > 0) {
                v.over.put(l.substring(end + 1, eq).trim(), l.substring(eq + 1).trim());
            }
        }
        lines.clear();
        lines.addAll(left);
    }

    /** Base lost some nodes: what the variations changed on them goes too */
    void dropGone() {
        for (Variation v : graph == null ? new ArrayList<Variation>() : variations) {
            for (java.util.Iterator<String> i = v.over.keySet().iterator(); i.hasNext();) {
                String k = i.next();
                if (!k.startsWith("toolbar.") && !graph.about(k)) {
                    i.remove();
                }
            }
        }
    }

    /** One setting from text: a colour rule, gradient, alternates, style, texture, shape or number (bad values are left out) */
    private void value(String key, String value) {
        AlcRecipe r = this;
        int l = layerOf(key);
        if (l >= 0 && l < r.layers.length && key.endsWith(".colour")) {
            // the Lab shows mine / second as Primary / Secondary: either word reads (files keep mine / second)
            String lc = value.toLowerCase(Locale.ROOT);
            if ("primary".equals(lc)) {
                value = "mine";
            } else if ("secondary".equals(lc)) {
                value = "second";
            }
            if (indexOf(COLOURS, value) >= 0 || value.startsWith("palette:")) {
                r.layers[l].colour = value;
            }
        } else if (l >= 0 && l < r.layers.length && key.endsWith(".gradient")) {
            r.layers[l].gradient = value;
        } else if (l >= 0 && l < r.layers.length && key.endsWith(".alts")) {
            r.layers[l].alts = altColours(value) != null ? value.toLowerCase(Locale.ROOT).replace(" ", "") : "";
        } else if (l >= 0 && l < r.layers.length && key.endsWith(".style")) {
            String st = value.toLowerCase(Locale.ROOT);
            r.layers[l].style = indexOf(STYLES, st) >= 0 ? st : "fill";
        } else if (l >= 0 && l < r.layers.length && key.endsWith(".shading")) {
            String sh = value.trim().toLowerCase(Locale.ROOT);
            r.layers[l].shading = indexOf(SHADINGS, sh) >= 0 ? sh : "flat";
        } else if (l >= 0 && l < r.layers.length && key.endsWith(".on")) {
            String o = value.trim().toLowerCase(Locale.ROOT);
            r.layers[l].on = !("off".equals(o) || "0".equals(o) || "false".equals(o));
        } else if (l >= 0 && l < r.layers.length && key.endsWith(".nib")) {
            String t = value.trim();
            r.layers[l].nib = AlcNib.valid(t) ? t : "";
        } else if (l >= 0 && l < r.layers.length && key.endsWith(".pattern")) {
            String f = value.trim().toLowerCase(Locale.ROOT);
            r.layers[l].pattern = indexOf(AlcCells.PATTERNS, f) >= 0 ? f : "voronoi";
        } else if (l >= 0 && l < r.layers.length && key.endsWith(".emiton")) {
            String f = value.trim().toLowerCase(Locale.ROOT);
            r.layers[l].emitOn = indexOf(AlcEmit.TRIGGERS, f) >= 0 ? f : "kick";
        } else if (l >= 0 && l < r.layers.length && key.endsWith(".particle")) {
            String f = value.trim().toLowerCase(Locale.ROOT);
            r.layers[l].particle = indexOf(AlcEmit.PARTICLES, f) >= 0 ? f : "dots";
        } else if (l >= 0 && l < r.layers.length && key.endsWith(".aim")) {
            String f = value.trim().toLowerCase(Locale.ROOT);
            r.layers[l].aim = indexOf(AlcEmit.AIMS, f) >= 0 ? f : "out";
        } else if (l >= 0 && l < r.layers.length && key.endsWith(".field")) {
            String f = value.trim().toLowerCase(Locale.ROOT);
            r.layers[l].field = indexOf(AlcContours.FIELDS, f) >= 0 ? f : "lines";
        } else if (l >= 0 && l < r.layers.length && key.endsWith(".cellstyle")) {
            String f = value.trim().toLowerCase(Locale.ROOT);
            r.layers[l].cellStyle = indexOf(AlcCells.STYLES, f) >= 0 ? f : "fill";
        } else if (l >= 0 && l < r.layers.length && key.endsWith(".form")) {
            String f = value.trim().toLowerCase(Locale.ROOT);
            r.layers[l].form = indexOf(AlcGrow.FORMS, f) >= 0 ? f : "roots";
        } else if (l >= 0 && l < r.layers.length && key.endsWith(".toward")) {
            String t = value.trim().toLowerCase(Locale.ROOT);
            r.layers[l].toward = indexOf(AlcGrow.TOWARDS, t) >= 0 ? t : "out";
        } else if (l >= 0 && l < r.layers.length && key.endsWith(".pingpong")) {
            String pp = value.trim().toLowerCase(Locale.ROOT);
            r.layers[l].pingpong = indexOf(PONGS, pp) >= 0 ? pp : "off";
        } else if (l >= 0 && l < r.layers.length && key.endsWith(".slide")) {
            String by = value.trim().toLowerCase(Locale.ROOT);
            r.layers[l].slide = indexOf(AlcLab.SLIDES, by) >= 0 ? by : "off";
        } else if (l >= 0 && l < r.layers.length && key.endsWith(".slideway")) {
            String way = value.trim().toLowerCase(Locale.ROOT);
            r.layers[l].slideWay = indexOf(AlcLab.SLIDE_WAYS, way) >= 0 ? way : "one way";
        } else if (l >= 0 && l < r.layers.length && key.endsWith(".slidesync")) {
            String sync = value.trim().toLowerCase(Locale.ROOT);
            r.layers[l].slideSync = indexOf(AlcLab.SLIDE_SYNCS, sync) >= 0 ? sync : "each its own";
        } else if (l >= 0 && l < r.layers.length && key.endsWith(".swap")) {
            String on = value.trim().toLowerCase(Locale.ROOT);
            r.layers[l].swap = indexOf(AlcLab.SWAPS, on) >= 0 ? on : "off";
        } else if (l >= 0 && l < r.layers.length && key.endsWith(".pick")) {
            String pk = value.trim().toLowerCase(Locale.ROOT);
            r.layers[l].pick = indexOf(AlcNib.PICKS, pk) >= 0 ? pk : "order";
        } else if (l >= 0 && l < r.layers.length && key.endsWith(".texture")) {
            r.layers[l].texture = value.length() > 200 || value.indexOf('\0') >= 0 ? "" : value;
        } else if (l >= 0 && l < r.layers.length && key.endsWith(".shape")) {
            if (indexOf(STAMPS, value) >= 0 || value.startsWith("file:")) {
                r.layers[l].shape = value;
            }
        } else if (r.has(key)) {
            try {
                r.set(key, Float.parseFloat(value));
            } catch (NumberFormatException ex) {
                // keep the default
            }
        }
    }

    public static AlcRecipe parse(String text) {
        if (AlcGraph.isGraph(text)) {
            AlcRecipe g = ofGraph(AlcGraph.nameIn(text), AlcGraph.read(text));
            g.readVersions(g.graph.kept);
            return g;
        }
        AlcRecipe r = new AlcRecipe();
        List<Layer> layers = new ArrayList<Layer>();
        List<String> wireLines = new ArrayList<String>();
        List<String[]> values = new ArrayList<String[]>();
        List<String> varNames = new ArrayList<String>();
        List<String[]> varLines = new ArrayList<String[]>();
        String pinLine = null;
        for (String line : (text == null ? "" : text).split("\r?\n")) {
            int hash = line.indexOf('#');
            String head = line.indexOf('=') >= 0 ? line.substring(0, line.indexOf('=')).trim() : "";
            // a name, a gradient or a palette colour rule may hold '#' (palette names can)
            if (hash >= 0 && !line.trim().startsWith("name") && !head.endsWith(".gradient") && !head.endsWith(".colour") && !head.endsWith(".alts")
                    && !head.endsWith(".texture")) {
                line = line.substring(0, hash);
            }
            int eq = line.indexOf('=');
            if (eq < 0) {
                continue;
            }
            String key = line.substring(0, eq).trim(), value = line.substring(eq + 1).trim();
            if (key.equals("name")) {
                if (value.length() > 0) {
                    r.name = value;
                }
            } else if (key.equals("fill")) {
                String f = value.toLowerCase(Locale.ROOT);
                r.fill = indexOf(FILLS, f) >= 0 ? f : "";
            } else if (key.equals("flow.source") || key.equals("flow.walls") || key.equals("flow.pin")) {
                r.flowChoice(key, value);
            } else if (key.equals("path.route")) {
                String v = value.trim().toLowerCase(Locale.ROOT);
                r.route = indexOf(AlcPathShape.ROUTES, v) >= 0 ? v : "free";
            } else if (key.equals("path.copykind")) {
                String v = value.trim().toLowerCase(Locale.ROOT);
                r.copyKind = indexOf(AlcCopies.KINDS, v) >= 0 ? v : "off";
            } else if (key.equals("path.crawlmode")) {
                String v = value.trim().toLowerCase(Locale.ROOT);
                r.crawlMode = indexOf(AlcCopies.CRAWL_MODES, v) >= 0 ? v : "inch";
            } else if (key.equals("life.start") || key.equals("life.listen") || key.equals("life.hold")
                    || key.equals("life.ageclock") || key.equals("life.agepath") || key.equals("life.ghostpitch")) {
                r.lifeChoice(key, value);
            } else if (key.equals("layer")) {
                if (layers.size() < MAX_LAYERS) {
                    layers.add(new Layer(value.toLowerCase(Locale.ROOT)));
                }
            } else if (key.equals("wire")) {
                wireLines.add(value);
            } else if (key.startsWith("[") && key.indexOf(']') > 1) {
                // a variation's change: "[Smooth jazz] path.rough = 0"
                varLines.add(new String[]{key.substring(1, key.indexOf(']')).trim(), key.substring(key.indexOf(']') + 1).trim(), value});
            } else if (key.equals("variation")) {
                String n = cleanVariationName(value);
                if (n != null && !varNames.contains(n)) {
                    varNames.add(n);
                }
            } else if (key.equals("pins")) {
                pinLine = value;
            } else if (key.startsWith("toolbar.")) {
                try {
                    float c = toolbarClamp(key.substring(8), Float.parseFloat(value));
                    if (!Float.isNaN(c)) {
                        r.toolbar.put(key.substring(8), c);
                    }
                } catch (NumberFormatException ex) {
                    // leave it out
                }
            } else {
                values.add(new String[]{key, value});
            }
        }
        if (!layers.isEmpty()) {
            r.layers = layers.toArray(new Layer[0]);
        }
        for (String[] kv : values) {
            r.value(kv[0], kv[1]);
        }
        for (String w : wireLines) {
            Wire wire = parseWire(w);
            if (wire != null && r.has(wire.target) && r.wiresFor(wire.target).size() < MAX_WIRES) {
                r.wires.add(wire);
            }
        }
        if (pinLine != null) {
            r.setPins(list(pinLine));
        }
        for (String n : varNames) {
            r.variations.add(new Variation(n));
        }
        for (String[] v : varLines) {
            Variation var = r.variation(v[0]);
            if (var != null && v[1].length() > 0) {
                var.over.put(v[1], v[2]);
            }
        }
        // brushes saved before the alternates: a Two colours gradient's squares are the alternates
        for (Layer l : r.layers) {
            if (l.alts.length() == 0 && twoColours(l.gradient) != null) {
                l.alts = l.gradient.substring(4).toLowerCase(Locale.ROOT);
            }
        }
        return r;
    }

    /** "L1.width <- Pressure, ease in, 0.2 .. 1.5, ink[, decay 200]" */
    static Wire parseWire(String s) {
        int arrow = s.indexOf("<-");
        if (arrow < 0) {
            return null;
        }
        String[] parts = s.substring(arrow + 2).split(",");
        if (parts.length < 1 || parts[0].trim().length() == 0) {
            return null;
        }
        Wire w = new Wire(s.substring(0, arrow).trim(), parts[0].trim());
        for (int i = 1; i < parts.length; i++) {
            String p = parts[i].trim().toLowerCase(Locale.ROOT);
            try {
                if (indexOf(SHAPES, p) >= 0) {
                    w.shape = p;
                } else if (p.equals("live")) {
                    w.live = true;
                } else if (p.equals("ink")) {
                    w.live = false;
                } else if (p.startsWith("decay")) {
                    w.decay = Math.max(0, Math.min(2000, Integer.parseInt(p.substring(5).trim())));
                } else if (p.contains("..")) {
                    String[] ft = p.split("\\.\\.");
                    w.from = clampMult(Float.parseFloat(ft[0].trim()));
                    w.to = clampMult(Float.parseFloat(ft[1].trim()));
                }
            } catch (RuntimeException ex) {
                // skip that part
            }
        }
        return w;
    }

    static float clampMult(float v) {
        return Float.isNaN(v) ? 1 : Math.max(-4, Math.min(8, v));
    }

    static String num(float v) {
        if (v == Math.rint(v) && Math.abs(v) < 1e7) {
            return Integer.toString((int) v);
        }
        String s = String.format(Locale.ROOT, "%.3f", v);
        while (s.endsWith("0")) {
            s = s.substring(0, s.length() - 1);
        }
        return s.endsWith(".") ? s.substring(0, s.length() - 1) : s;   // 249.9999 is 250
    }

    /** A colour rule that takes a palette's colours: "palette" (the palette strip) or "palette:<name>" */
    public static boolean isPalette(String colour) {
        return colour != null && (colour.equals("palette") || colour.startsWith("palette:"));
    }

    public static int indexOf(String[] a, String s) {
        for (int i = 0; i < a.length; i++) {
            if (a[i].equals(s)) {
                return i;
            }
        }
        return -1;
    }
}
