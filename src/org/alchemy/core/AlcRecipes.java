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

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The Brush Lab's recipes: six built in, plus every .brush file in the Brushes folder (a file
 * with a built-in's name replaces it). Also which recipe the brush draws with, and the Lab
 * window's unsaved working copy.
 */
public final class AlcRecipes {

    private static final Map<String, String> BUILT_IN = new LinkedHashMap<String, String>();
    private static final List<Runnable> LISTENERS = new CopyOnWriteArrayList<Runnable>();
    private static String current = "Ribbon";
    private static AlcRecipe working;
    /** the variation the brush in use draws ("" for its base) */
    private static String variation = "";
    /** the variation the Lab's unsaved copy is of */
    private static String workingVariation = "";

    static {
        BUILT_IN.put("Ribbon", "name = Ribbon\npath.taper = 30\npath.smooth = 20\n"
                + "layer = ribbon\nL1.width = 12\n"
                + "wire = L1.width <- Pressure, ease out, 0.3 .. 1.2, ink\n"
                + "wire = L1.width <- Beat, straight, 1 .. 1.6, live, decay 250\n"
                + "pins = L1.width, path.taper\n");
        BUILT_IN.put("Neon Lines", "name = Neon Lines\npath.smooth = 40\npath.wave = 12\npath.wavelength = 120\n"
                + "layer = lines\nL1.count = 5\nL1.gap = 6\nL1.width = 2\nL1.colour = across\n"
                + "wire = path.wave <- Bass, straight, 0 .. 1.5, live, decay 200\n"
                + "wire = L1.gap <- Highs, smooth, 0.8 .. 1.6, live, decay 300\n"
                + "pins = L1.gap, path.wave, L1.count\n");
        BUILT_IN.put("Dot Trail", "name = Dot Trail\npath.smooth = 30\n"
                + "layer = dots\nL1.spacing = 14\nL1.size = 5\nL1.scatter = 4\nL1.colour = along\n"
                + "wire = L1.size <- Kick, straight, 1 .. 2.5, live, decay 200\n"
                + "wire = L1.scatter <- Random, straight, 0 .. 1.5, ink\n"
                + "pins = L1.size, L1.spacing, L1.scatter\n");
        BUILT_IN.put("Confetti", "name = Confetti\n"
                + "layer = stamps\nL1.shape = star\nL1.spacing = 20\nL1.size = 10\nL1.scatter = 24\nL1.spin = 360\nL1.colour = spectrum\n"
                + "wire = L1.size <- Hat, straight, 1 .. 1.8, live, decay 150\n"
                + "wire = L1.size <- Random, straight, 0.5 .. 1.3, ink\n"
                + "pins = L1.size, L1.spacing, L1.scatter\n");
        BUILT_IN.put("Ink Brush", "name = Ink Brush\npath.smooth = 30\npath.jitter = 1\npath.taper = 60\n"
                + "layer = ribbon\nL1.width = 12\n"
                + "wire = L1.width <- Speed, invert, 0.3 .. 1.4, ink\n"
                + "wire = L1.width <- Pressure, straight, 0.4 .. 1.2, ink\n"
                + "pins = L1.width, path.taper, path.jitter\n");
        BUILT_IN.put("Garland", "name = Garland\npath.smooth = 50\npath.wave = 10\npath.wavelength = 60\n"
                + "layer = ribbon\nL1.width = 2\nL1.colour = second\n"
                + "layer = stamps\nL2.shape = diamond\nL2.spacing = 26\nL2.size = 9\nL2.colour = across\n"
                + "wire = L2.size <- Wave 1 beat, smooth, 0.7 .. 1.3, live\n"
                + "wire = path.wave <- Level, straight, 0.5 .. 1.5, live, decay 400\n"
                + "pins = L2.size, L2.spacing, path.wave\n");
        // quiet: small bars in your first colour; loud: big bars in your second - drawn in, then breathing
        BUILT_IN.put("Swath", "name = Swath\npath.smooth = 60\npath.wave = 12\npath.wavelength = 220\n"
                + "layer = stamps\nL1.shape = bar\nL1.colour = tint\nL1.tint = 100\nL1.size = 100\nL1.spacing = 3\nL1.opacity = 110\n"
                + "wire = L1.size <- Level, smooth, 0.6 .. 1.4, ink\n"
                + "wire = L1.size <- Level, straight, 0.95 .. 1.05, live, decay 400\n"
                + "wire = L1.tint <- Level, smooth, 0 .. 1, ink\n"
                + "wire = L1.tint <- Level, straight, 0.9 .. 1.1, live, decay 400\n"
                + "pins = L1.size, L1.spacing, path.wave\n");
        // wide fills: still once drawn (no Live wires); colours from your two, or a palette (Gradient)
        BUILT_IN.put("Straw", "name = Straw\npath.smooth = 40\n"
                + "layer = stamps\nL1.shape = bar\nL1.colour = random\nL1.size = 42\nL1.stretch = 0.45\nL1.spacing = 5\n"
                + "L1.scatter = 34\nL1.spin = 360\nL1.opacity = 185\n"
                + "wire = L1.size <- Random, straight, 0.5 .. 1.3, ink\n"
                + "wire = L1.size <- Pressure, ease out, 0.5 .. 1.1, ink\n"
                + "pins = L1.size, L1.spacing, L1.scatter\n");
        BUILT_IN.put("Shoal", "name = Shoal\npath.smooth = 50\n"
                + "layer = stamps\nL1.shape = circle\nL1.colour = along\nL1.size = 9\nL1.stretch = 1.8\nL1.spin = 360\n"
                + "L1.spacing = 2\nL1.scatter = 40\nL1.opacity = 220\n"
                + "wire = L1.scatter <- Along, ease in, 0.15 .. 2.2, ink\n"
                + "wire = L1.size <- Random, straight, 0.6 .. 1.2, ink\n"
                + "pins = L1.size, L1.spacing, L1.scatter\n");
        BUILT_IN.put("Crepe", "name = Crepe\npath.smooth = 40\n"
                + "layer = stamps\nL1.shape = square\nL1.colour = along\nL1.size = 30\nL1.stretch = 0.3\nL1.spacing = 3\n"
                + "wire = L1.size <- Random, straight, 0.75 .. 1.25, ink\n"
                + "wire = L1.size <- Pressure, ease out, 0.5 .. 1.1, ink\n"
                + "pins = L1.size, L1.spacing, L1.stretch\n");
        BUILT_IN.put("Wet Ink", "name = Wet Ink\npath.smooth = 30\n"
                + "layer = stamps\nL1.shape = circle\nL1.size = 30\nL1.rough = 45\nL1.spacing = 4\nL1.opacity = 235\n"
                + "layer = dots\nL2.size = 3\nL2.spacing = 3\nL2.scatter = 20\nL2.opacity = 70\n"
                + "wire = L1.size <- Pressure, ease out, 0.3 .. 1.15, ink\n"
                + "wire = L1.opacity <- Pressure, ease out, 0.5 .. 1, ink\n"
                + "wire = L1.rough <- Random, straight, 0.6 .. 1.4, ink\n"
                + "wire = L2.scatter <- Random, straight, 0.4 .. 1.2, ink\n"
                + "pins = L1.size, L1.spacing, L1.rough\n");
        BUILT_IN.put("Broad Fill", "name = Broad Fill\npath.smooth = 60\npath.taper = 12\n"
                + "layer = ribbon\nL1.width = 70\n"
                + "wire = L1.width <- Pressure, ease out, 0.5 .. 1.1, ink\n"
                + "pins = L1.width, path.taper\n");
        BUILT_IN.put("Solid Shape", "name = Solid Shape\npath.smooth = 20\n"
                + "layer = shape\nL1.style = fill\n"
                + "pins = path.smooth, L1.opacity\n");
        // Grow: made only from grow layers and the other Lab options, one for each Form
        // frost on glass: short needle pairs on the lattice, cold from the stroke out, a glint on the kicks
        BUILT_IN.put("Hoarfrost", "name = Hoarfrost\npath.smooth = 30\n"
                + "layer = grow\nL1.form = needles\nL1.colour = along\nL1.seeds = 6\nL1.length = 60\nL1.branches = 2\nL1.spread = 60\n"
                + "L1.wander = 10\nL1.width = 2\nL1.fine = 90\nL1.speed = 120\nL1.spurts = 40\nL1.still = 30\nL1.glow = 40\nL1.opacity = 230\n"
                + "pins = L1.length, L1.seeds, L1.glow\n");
        // roots under a stem: they feel their way down on the bass, sap running out on the kicks
        BUILT_IN.put("Root System", "name = Root System\npath.smooth = 50\n"
                + "layer = grow\nL1.form = roots\nL1.toward = down\nL1.colour = along\nL1.seeds = 3\nL1.length = 220\nL1.branches = 3\n"
                + "L1.spread = 45\nL1.wander = 35\nL1.width = 6\nL1.fine = 90\nL1.speed = 60\nL1.spurts = 60\nL1.still = 40\nL1.glow = 30\n"
                + "layer = ribbon\nL2.width = 8\nL2.colour = mine\n"
                + "pins = L1.length, L1.branches, L1.speed\n");
        // fine threads that find the other strokes and knit them together
        BUILT_IN.put("Mycelium Net", "name = Mycelium Net\npath.smooth = 40\n"
                + "layer = grow\nL1.form = threads\nL1.colour = along\nL1.seeds = 5\nL1.length = 160\nL1.branches = 3\nL1.wander = 50\n"
                + "L1.width = 1.2\nL1.seek = 150\nL1.speed = 90\nL1.spurts = 30\nL1.still = 50\nL1.opacity = 210\n"
                + "pins = L1.seek, L1.length, L1.seeds\n");
        // lightning: all at once, a flash on every kick, and gone again in a bar (only the last three stay)
        BUILT_IN.put("Strike", "name = Strike\nlife.keep = 3\nlife.dissolve = 400\nlife.wear = 1\nlife.crumble = 20\n"
                + "layer = grow\nL1.form = bolts\nL1.toward = down\nL1.colour = mine\nL1.seeds = 1\nL1.length = 300\nL1.branches = 3\n"
                + "L1.wander = 70\nL1.width = 3\nL1.fine = 70\nL1.speed = 0\nL1.glow = 80\n"
                + "pins = L1.length, L1.wander, L1.branches\n");
        // a circuit board: traces with pads off a bus of two lines, pulses running out on the kicks
        BUILT_IN.put("Circuit", "name = Circuit\n"
                + "layer = lines\nL1.count = 2\nL1.gap = 6\nL1.width = 1.5\nL1.colour = second\n"
                + "layer = grow\nL2.form = traces\nL2.colour = mine\nL2.seeds = 4\nL2.length = 160\nL2.branches = 2\nL2.spread = 90\n"
                + "L2.wander = 40\nL2.width = 2\nL2.fine = 0\nL2.speed = 200\nL2.glow = 60\n"
                + "pins = L2.seeds, L2.length, L2.glow\n");
        // kintsugi: a gold seam cracks through a band of glaze, and shines on the kicks
        BUILT_IN.put("Gold Seam", "name = Gold Seam\npath.smooth = 40\npath.taper = 30\n"
                + "layer = ribbon\nL1.width = 46\nL1.colour = second\n"
                + "layer = grow\nL2.form = cracks\nL2.colour = alt1\nL2.alts = #e8b84a,#fff1b0\nL2.seeds = 3\nL2.branches = 1\n"
                + "L2.wander = 60\nL2.width = 3\nL2.fine = 60\nL2.speed = 400\nL2.glow = 50\n"
                + "pins = L2.width, L2.wander, L2.glow\n");
        // Cells: made only from cells layers and the other Lab options
        // draw round an area: a pane of glass in shards that burst on the kicks and spring back
        BUILT_IN.put("Shatter Pane", "name = Shatter Pane\nfill = loop\n"
                + "layer = cells\nL1.pattern = voronoi\nL1.colour = mine\nL1.size = 34\nL1.seam = 3\nL1.focus = 50\nL1.vary = 60\n"
                + "L1.burst = 80\nL1.back = 30\nL1.opacity = 235\n"
                + "pins = L1.size, L1.burst, L1.back\n");
        // a living mesh of cells, like a leaf's veins under a microscope, swaying with the music
        BUILT_IN.put("Cell Weave", "name = Cell Weave\npath.smooth = 50\n"
                + "layer = cells\nL1.pattern = voronoi\nL1.cellstyle = mesh\nL1.colour = along\nL1.size = 22\nL1.band = 120\n"
                + "L1.width = 1.5\nL1.seam = 0\nL1.wobble = 70\n"
                + "pins = L1.size, L1.band, L1.wobble\n");
        // a ribbon of hexagon tiles in the palette strip's colours that turn over on the kicks
        BUILT_IN.put("Mosaic Ribbon", "name = Mosaic Ribbon\npath.smooth = 60\n"
                + "layer = cells\nL1.pattern = hexagons\nL1.colour = palette\nL1.pick = random\nL1.size = 18\nL1.band = 70\nL1.seam = 2\n"
                + "L1.flip = 60\n"
                + "pins = L1.size, L1.band, L1.flip\n");
        // Cairo tiles from your first colour to your second, swelling on the bass, glinting on the hats
        BUILT_IN.put("Tile Run", "name = Tile Run\npath.smooth = 50\n"
                + "layer = cells\nL1.pattern = cairo\nL1.colour = along\nL1.size = 26\nL1.band = 90\nL1.seam = 3\nL1.swell = 60\nL1.sparkle = 50\n"
                + "pins = L1.size, L1.swell, L1.sparkle\n");
        // a lattice of strings that vibrate with the music, the note picking the harmonic
        BUILT_IN.put("String Lattice", "name = String Lattice\npath.smooth = 50\n"
                + "layer = cells\nL1.pattern = triangles\nL1.cellstyle = strings\nL1.colour = spectrum\nL1.size = 36\nL1.band = 110\n"
                + "L1.width = 1.5\nL1.seam = 0\nL1.wobble = 80\n"
                + "pins = L1.size, L1.band, L1.wobble\n");
        // Path shapers: made only from the path options and the other Lab options
        // two traces in 90 degree runs on a grid, like a circuit board
        BUILT_IN.put("Circuit Run", "name = Circuit Run\npath.route = 90\npath.grid = 16\n"
                + "layer = lines\nL1.count = 2\nL1.gap = 6\nL1.width = 2\nL1.colour = mine\n"
                + "pins = path.grid, L1.count, L1.gap\n");
        // straight and 45 degree runs, a lighter trace beside a bright one
        BUILT_IN.put("Diagonal Trace", "name = Diagonal Trace\npath.route = 45\n"
                + "layer = ribbon\nL1.width = 7\nL1.colour = mine\nL1.opacity = 60\n"
                + "layer = lines\nL2.count = 1\nL2.width = 2\nL2.colour = mine\n"
                + "pins = L1.width, L2.width\n");
        // a pen that scribbles loops as it goes
        BUILT_IN.put("Scrawl Pen", "name = Scrawl Pen\npath.smooth = 30\npath.scrawl = 14\n"
                + "layer = ribbon\nL1.width = 2\nL1.colour = along\n"
                + "pins = path.scrawl, L1.width\n");
        // the live waveform drawn into the line, like an oscilloscope trace
        BUILT_IN.put("Oscilloscope Line", "name = Oscilloscope Line\npath.smooth = 60\npath.scope = 40\n"
                + "layer = lines\nL1.count = 1\nL1.width = 2\nL1.colour = mine\n"
                + "pins = path.scope, L1.width\n");
        // the spectrum as teeth along the stroke, low notes at the start
        BUILT_IN.put("Comb Edge", "name = Comb Edge\npath.smooth = 70\npath.comb = 50\n"
                + "layer = ribbon\nL1.width = 3\nL1.colour = spectrum\n"
                + "pins = path.comb, L1.width\n");
        // a line cut into slices that jump sideways on every kick
        BUILT_IN.put("Glitch Line", "name = Glitch Line\npath.smooth = 50\npath.glitch = 30\npath.slice = 30\n"
                + "layer = ribbon\nL1.width = 8\nL1.colour = across\n"
                + "pins = path.glitch, path.slice\n");
        // Strands and copies: made only from Copies, Crawl, Fray and the other Lab options
        // a ribbon and its mirror across the canvas, like ink blotted in a fold
        BUILT_IN.put("Mirror Ink", "name = Mirror Ink\npath.copykind = mirror\npath.copies = 1\n"
                + "layer = ribbon\nL1.width = 10\nL1.colour = along\nL1.opacity = 200\n"
                + "pins = path.copies, L1.width\n");
        // six turns round the canvas centre, a kaleidoscope
        BUILT_IN.put("Kaleidoscope", "name = Kaleidoscope\npath.copykind = kaleido\npath.copies = 5\npath.smooth = 40\n"
                + "layer = lines\nL1.count = 2\nL1.gap = 5\nL1.width = 2\nL1.colour = across\n"
                + "pins = path.copies, L1.gap\n");
        // petals spinning round the stroke, kicked on by the beat
        BUILT_IN.put("Spin Petals", "name = Spin Petals\npath.copykind = spin\npath.copies = 4\npath.turn = 30\npath.kickturn = 20\n"
                + "layer = ribbon\nL1.width = 8\nL1.colour = along\nL1.opacity = 170\npath.taper = 80\n"
                + "pins = path.copies, path.turn, path.kickturn\n");
        // the stroke repeated in a row, each a little smaller
        BUILT_IN.put("Echo Row", "name = Echo Row\npath.copykind = row\npath.copies = 4\npath.rowstep = 30\npath.rowangle = 90\npath.rowscale = -12\n"
                + "layer = lines\nL1.count = 1\nL1.width = 3\nL1.colour = mine\n"
                + "pins = path.copies, path.rowstep, path.rowangle\n");
        // an inchworm crawling along the stroke on the kicks
        BUILT_IN.put("Inchworm Line", "name = Inchworm Line\npath.crawl = 40\npath.inch = 12\npath.taper = 40\n"
                + "layer = ribbon\nL1.width = 12\nL1.colour = along\n"
                + "pins = path.crawl, path.inch, L1.width\n");
        // the inchworm's cousins: a line that glides along its stroke in time, one that bounces to the end and back, and a comet
        BUILT_IN.put("Glide Line", "name = Glide Line\npath.crawl = 35\npath.crawlmode = glide\npath.inch = 10\npath.taper = 40\n"
                + "layer = ribbon\nL1.width = 8\nL1.colour = along\n"
                + "pins = path.crawl, path.inch, L1.width\n");
        BUILT_IN.put("Bounce Line", "name = Bounce Line\npath.crawl = 25\npath.crawlmode = bounce\npath.inch = 12\npath.taper = 50\n"
                + "layer = ribbon\nL1.width = 10\nL1.colour = along\n"
                + "pins = path.crawl, path.inch, L1.width\n");
        BUILT_IN.put("Comet Trail", "name = Comet Trail\npath.crawl = 45\npath.crawlmode = comet\npath.inch = 15\n"
                + "layer = ribbon\nL1.width = 14\nL1.colour = along\n"
                + "layer = lines\nL2.count = 1\nL2.width = 2\nL2.colour = mine\nL2.opacity = 120\n"
                + "pins = path.crawl, path.inch, L1.width\n");
        // fine strands that drift apart and sway like silk
        BUILT_IN.put("Silk Strands", "name = Silk Strands\npath.smooth = 60\n"
                + "layer = lines\nL1.count = 7\nL1.gap = 3\nL1.width = 1\nL1.fray = 24\nL1.colour = across\nL1.opacity = 170\n"
                + "pins = L1.fray, L1.count\n");
        // beads along the stroke that swell on the kicks
        BUILT_IN.put("Pulse Beads", "name = Pulse Beads\n"
                + "layer = dots\nL1.spacing = 18\nL1.size = 8\nL1.colour = across\n"
                + "wire = L1.size <- Kick, straight, 0.6 .. 1.8, live, decay 250\n"
                + "pins = L1.spacing, L1.size\n");
        // Emitters: made only from emit layers and the other Lab options
        // sparks thrown off the stroke on every kick, falling and fading from your first colour to your second
        BUILT_IN.put("Spark Burst", "name = Spark Burst\npath.smooth = 40\n"
                + "layer = lines\nL1.count = 1\nL1.width = 2\nL1.colour = mine\n"
                + "layer = emit\nL2.emiton = kick\nL2.particle = sparks\nL2.aim = out\nL2.colour = along\nL2.amount = 24\nL2.speed = 420\n"
                + "L2.fan = 70\nL2.gravity = 45\nL2.drag = 25\nL2.lifetime = 900\nL2.size = 4\nL2.stretch = 2\nL2.fade = 80\n"
                + "pins = L2.amount, L2.speed, L2.gravity\n");
        // small dots shaken off on the hats that drift down, glint and settle along the stroke
        BUILT_IN.put("Glitter Fall", "name = Glitter Fall\n"
                + "layer = emit\nL1.emiton = hats\nL1.particle = dots\nL1.aim = any\nL1.colour = palette\nL1.amount = 10\nL1.speed = 60\n"
                + "L1.fan = 360\nL1.gravity = 25\nL1.drag = 40\nL1.lifetime = 1600\nL1.size = 3\nL1.fade = 0\nL1.settle = 40\nL1.twinkle = 70\n"
                + "pins = L1.amount, L1.settle, L1.twinkle\n");
        // soft puffs that rise steadily off the stroke, swirling and spreading as they fade
        BUILT_IN.put("Smoke Trail", "name = Smoke Trail\n"
                + "layer = emit\nL1.emiton = steady\nL1.particle = puffs\nL1.aim = up\nL1.colour = mine\nL1.rate = 40\nL1.speed = 30\nL1.fan = 50\n"
                + "L1.gravity = -10\nL1.drag = 40\nL1.swirl = 60\nL1.lifetime = 2500\nL1.size = 8\nL1.growth = 300\nL1.fade = 95\nL1.opacity = 150\n"
                + "pins = L1.rate, L1.swirl, L1.growth\n");
        // ink that bleeds from the pen as you draw: soft blots that spread a little and stay
        BUILT_IN.put("Ink Bleed", "name = Ink Bleed\n"
                + "layer = ribbon\nL1.width = 3\nL1.colour = mine\n"
                + "layer = emit\nL2.emiton = drawing\nL2.particle = puffs\nL2.aim = any\nL2.colour = mine\nL2.rate = 40\nL2.speed = 12\nL2.fan = 360\n"
                + "L2.drag = 60\nL2.lifetime = 600\nL2.size = 8\nL2.sizevar = 70\nL2.growth = 120\nL2.fade = 0\nL2.settle = 100\n"
                + "pins = L2.rate, L2.size, L2.growth\n");
        // bulbs set along the stroke as you draw, in the palette strip's colours, twinkling on the hats
        BUILT_IN.put("Fairy Lights", "name = Fairy Lights\npath.smooth = 60\n"
                + "layer = lines\nL1.count = 1\nL1.width = 1.5\nL1.colour = second\n"
                + "layer = emit\nL2.emiton = drawing\nL2.particle = dots\nL2.aim = any\nL2.colour = palette\nL2.rate = 20\nL2.speed = 0\n"
                + "L2.lifetime = 100\nL2.size = 9\nL2.sizevar = 0\nL2.fade = 0\nL2.settle = 100\nL2.twinkle = 80\n"
                + "pins = L2.rate, L2.size, L2.twinkle\n");
        // stars stamped off the stroke on the kicks, spinning out and fading
        BUILT_IN.put("Star Stamp", "name = Star Stamp\n"
                + "layer = emit\nL1.emiton = kick\nL1.particle = stamps\nL1.shape = star\nL1.aim = out\nL1.colour = random\nL1.amount = 6\n"
                + "L1.speed = 160\nL1.fan = 90\nL1.drag = 50\nL1.lifetime = 1400\nL1.size = 22\nL1.spin = 180\nL1.growth = 60\nL1.fade = 70\n"
                + "pins = L1.amount, L1.size, L1.spin\n");
        // fine stipple that gathers steadily round the stroke while the music plays
        BUILT_IN.put("Stipple", "name = Stipple\n"
                + "layer = emit\nL1.emiton = steady\nL1.particle = dots\nL1.aim = out\nL1.colour = inward\nL1.rate = 60\nL1.speed = 30\n"
                + "L1.fan = 120\nL1.drag = 80\nL1.lifetime = 400\nL1.size = 2\nL1.sizevar = 60\nL1.fade = 0\nL1.settle = 100\n"
                + "pins = L1.rate, L1.speed, L1.size\n");
        // Contours: made only from contours layers and the other Lab options
        // fine lines with a second set on top: interference waves that sweep with the bass
        BUILT_IN.put("Interference", "name = Interference\npath.smooth = 60\n"
                + "layer = contours\nL1.field = lines\nL1.colour = mine\nL1.band = 140\nL1.spacing = 6\nL1.width = 1.2\nL1.angle = 90\n"
                + "L1.moire = 40\nL1.sway = 70\nL1.drift = 20\n"
                + "pins = L1.spacing, L1.moire, L1.sway\n");
        // rings round the stroke's middle that step outward on the kicks, a turned set making them ripple
        BUILT_IN.put("Ripple Rings", "name = Ripple Rings\nfill = loop\n"
                + "layer = contours\nL1.field = rings\nL1.colour = inward\nL1.spacing = 9\nL1.width = 1.5\nL1.moire = 25\nL1.snap = 70\nL1.push = 50\n"
                + "pins = L1.spacing, L1.push, L1.snap\n");
        // a ridge drawn like a survey map: index lines every fifth, rough ground, the bass swelling the hill
        BUILT_IN.put("Survey Map", "name = Survey Map\npath.smooth = 70\n"
                + "layer = contours\nL1.field = ridge\nL1.colour = mine\nL1.band = 220\nL1.spacing = 6\nL1.width = 0.8\nL1.index = 5\n"
                + "L1.rough = 45\nL1.swell = 40\nL1.push = 30\n"
                + "pins = L1.band, L1.rough, L1.swell\n");
        // lines that follow the stroke out from it, rolling away with the music, your two colours from the stroke out
        BUILT_IN.put("Echo Lines", "name = Echo Lines\npath.smooth = 60\n"
                + "layer = contours\nL1.field = follow\nL1.colour = inward\nL1.band = 120\nL1.spacing = 10\nL1.width = 2\nL1.roll = 35\n"
                + "pins = L1.spacing, L1.roll, L1.band\n");
        // Flow (Fluid Flow part 4): made only from Lab options, each showing one way to flow
        // ink dropped in water: the pen stirs one fluid shared by the canvas; a taper and a gradient along
        BUILT_IN.put("Ink in Water", "name = Ink in Water\npath.smooth = 30\npath.taper = 60\n"
                + "flow.source = fluid\nflow.walls = edge\nflow.strength = 140\nflow.size = 160\nflow.stir = 200\nflow.curl = 50\nflow.thickness = 30\n"
                + "flow.time = 4\nflow.easeout = 3\n"
                + "layer = ribbon\nL1.width = 7\nL1.colour = along\n"
                + "wire = L1.width <- Pressure, ease out, 0.4 .. 1.2, ink\n"
                + "pins = flow.stir, flow.curl, flow.thickness\n");
        // smoke: rises and curls (Detail: small swirls in the big ones), then settles; two thin see-through lines, a ribbon's outline
        BUILT_IN.put("Smoke Ribbon", "name = Smoke Ribbon\npath.smooth = 40\n"
                + "flow.source = rise\nflow.walls = edge\nflow.strength = 25\nflow.size = 140\nflow.detail = 2\nflow.change = 20\nflow.time = 5\nflow.easeout = 4\n"
                + "layer = lines\nL1.count = 2\nL1.gap = 10\nL1.width = 1.5\nL1.opacity = 180\n"
                + "pins = flow.strength, flow.detail, L1.gap\n");
        // dots whirl round the stroke's middle while a still line stays where you drew it (Follow 0)
        BUILT_IN.put("Whirl Dots", "name = Whirl Dots\npath.smooth = 30\n"
                + "flow.source = whirlpool\nflow.walls = edge\nflow.strength = 90\nflow.size = 90\nflow.time = 3\nflow.easeout = 2\n"
                + "layer = lines\nL1.count = 1\nL1.width = 1.5\nL1.colour = second\nL1.follow = 0\n"
                + "layer = dots\nL2.size = 5\nL2.spacing = 12\nL2.colour = along\n"
                + "pins = flow.size, flow.strength, L2.spacing\n");
        // the dear one: never stops, so every stroke is worked out every frame; the bass makes it surge
        BUILT_IN.put("Wisp", "name = Wisp\npath.smooth = 40\n"
                + "flow.source = turbulence\nflow.walls = edge\nflow.strength = 25\nflow.size = 220\nflow.detail = 3\nflow.change = 20\nflow.time = 60\n"
                + "layer = lines\nL1.count = 3\nL1.gap = 4\nL1.width = 1\nL1.opacity = 190\nL1.colour = along\n"
                + "wire = flow.strength <- Bass, straight, 0.5 .. 2.5, live, decay 250\n"
                + "pins = flow.strength, flow.detail, flow.time\n");
        // a storm in a bottle: draw a box (an outline, any brush), then draw this inside it
        BUILT_IN.put("Bottled Storm", "name = Bottled Storm\npath.smooth = 30\n"
                + "flow.source = fluid\nflow.walls = both\nflow.bounce = 60\nflow.strength = 160\nflow.stir = 180\nflow.curl = 70\nflow.thickness = 10\n"
                + "flow.time = 60\n"
                + "layer = ribbon\nL1.width = 1.5\nL1.colour = second\n"
                + "layer = dots\nL2.size = 4\nL2.spacing = 10\nL2.colour = along\n"
                + "wire = flow.strength <- Bass, straight, 0.6 .. 2.5, live, decay 200\n"
                + "pins = flow.strength, flow.bounce, flow.stir\n");
        // a bottle that breathes on the kick: draw it, then Bottled Storm inside (Walls: Shapes, Push 100):
        // each kick the walls swell and slosh the storm. Wide (14 px, x3 on a kick), as the wall map is
        // at least 1.5 cells thick: a thinner line's pulse wouldn't move its walls
        BUILT_IN.put("Kick Bottle", "name = Kick Bottle\npath.smooth = 20\n"
                + "layer = ribbon\nL1.width = 14\nL1.colour = second\n"
                + "wire = L1.width <- Kick, straight, 1 .. 3, live, decay 180\n"
                + "pins = L1.width, path.smooth\n");
        // stroke shading (drawn by the graphics card; Flat on the processor, in saved pictures and SVG):
        // a chrome ribbon whose bevel deepens with the bass
        BUILT_IN.put("Chrome Ribbon", "name = Chrome Ribbon\npath.smooth = 30\n"
                + "layer = ribbon\nL1.width = 18\nL1.shading = metal\nL1.depth = 60\n"
                + "wire = L1.depth <- Bass, smooth, 0.6 .. 1.4, live\n"
                + "pins = L1.width, L1.depth\n");
        // glass that drifts in the canvas fluid, bending the strokes under it
        BUILT_IN.put("Glass Ink", "name = Glass Ink\npath.smooth = 30\npath.taper = 60\n"
                + "flow.source = fluid\nflow.walls = edge\nflow.strength = 140\nflow.size = 160\nflow.stir = 200\nflow.curl = 50\nflow.thickness = 30\n"
                + "flow.time = 4\nflow.easeout = 3\n"
                + "layer = ribbon\nL1.width = 24\nL1.shading = glass\nL1.depth = 70\n"
                + "pins = L1.width, L1.depth\n");
        // three thin lines with a light running along them, brighter on every kick
        BUILT_IN.put("Pulse Lines", "name = Pulse Lines\n"
                + "layer = lines\nL1.count = 3\nL1.width = 2\nL1.travel = 80\n"
                + "wire = L1.travel <- Kick, straight, 0.3 .. 1, live, decay 200\n"
                + "pins = L1.travel, L1.count\n");
        // an oil slick ribbon: the film's rainbow swirls over it, its rim widening with the bass
        BUILT_IN.put("Oil Ribbon", "name = Oil Ribbon\npath.smooth = 30\n"
                + "layer = ribbon\nL1.width = 22\nL1.shading = oil\nL1.depth = 50\n"
                + "wire = L1.depth <- Bass, smooth, 0.6 .. 1.4, live\n"
                + "pins = L1.width, L1.depth\n");
        // Pulse: strokes that breathe the canvas fluid on the beat (the ink floating in it moves; they don't)
        // a filled shape that thumps the ink away on every kick, easing off over a quarter second, and breathes
        // gently back in between kicks (the wire runs -0.6 .. 1), so the ink is thrown out and drawn back
        BUILT_IN.put("Kick Speaker", "name = Kick Speaker\npath.smooth = 30\n"
                + "layer = shape\nL1.style = fill\nL1.pulse = 70\n"
                + "wire = L1.pulse <- Kick, straight, -0.6 .. 1, live, decay 250\n"
                + "pins = L1.pulse, L1.reach\n");
        // a filled shape that knocks the ink away on the bass and the kick; it swings back into the flow
        BUILT_IN.put("Ripple Speaker", "name = Ripple Speaker\npath.smooth = 30\n"
                + "life.ripbass = 50\nlife.ripkick = 50\n"
                + "layer = shape\nL1.style = fill\n"
                + "pins = life.ripkick, life.ripbass, life.ripback, life.riprings\n");
        // drawn lightly it is water, pressed hard it is a stone the bass and the kick beat on
        BUILT_IN.put("Tide Lines", "name = Tide Lines\npath.smooth = 60\npath.taper = 70\n"
                + "flow.source = fluid\nflow.walls = edge\nflow.strength = 8\nflow.size = 420\nflow.curl = 8\nflow.thickness = 65\nflow.stir = 0\nflow.time = 60\n"
                + "life.ripbass = 60\nlife.ripkick = 100\nlife.rippen = 70\nlife.riprings = 80\nlife.ripspread = 340\nlife.ripstir = 2\n"
                + "layer = ribbon\nL1.width = 6\nL1.colour = along\n"
                + "layer = dots\nL2.size = 9\nL2.spacing = 90\nL2.colour = second\n"
                + "wire = life.ripkick <- Pressure, ease in, 0 .. 1, ink\n"
                + "wire = life.ripbass <- Pressure, ease in, 0 .. 1, ink\n"
                + "wire = L1.width <- Pressure, straight, 0.5 .. 2.2, ink\n"
                + "pins = life.ripkick, life.rippen, life.ripback, life.riprings\n");
        // ink that floats, and whose pen ripples what already does
        BUILT_IN.put("Water Pen", "name = Water Pen\npath.smooth = 20\n"
                + "flow.source = fluid\nflow.walls = edge\nflow.strength = 20\nflow.size = 200\nflow.stir = 15\nflow.time = 60\n"
                + "life.rippen = 50\n"
                + "layer = ribbon\nL1.width = 4\n"
                + "pins = L1.width, life.rippen, life.ripback, life.riprings\n");
        // a filled shape that pulls the ink in as the bass swells
        BUILT_IN.put("Black Hole", "name = Black Hole\npath.smooth = 30\n"
                + "layer = shape\nL1.style = fill\nL1.colour = second\nL1.pulse = -60\n"
                + "wire = L1.pulse <- Bass, smooth, 0 .. 1.5, live\n"
                + "pins = L1.pulse, L1.reach\n");
        // ink that floats in the canvas fluid and never stops: something for the speakers to move
        BUILT_IN.put("Drift Ink", "name = Drift Ink\npath.smooth = 20\n"
                + "flow.source = fluid\nflow.walls = both\nflow.strength = 30\nflow.size = 200\nflow.stir = 100\nflow.time = 60\n"
                + "layer = ribbon\nL1.width = 4\n"
                + "pins = L1.width, flow.strength\n");
        // Driftwood: a heavy ribbon that floats and turns slowly, and light bouncy pebbles to jostle round it
        BUILT_IN.put("Log", "name = Log\npath.smooth = 40\n"
                + "flow.source = driftwood\nflow.walls = both\nflow.weight = 70\nflow.spin = 40\nflow.stir = 0\nflow.time = 60\n"
                + "layer = ribbon\nL1.width = 10\n"
                + "pins = flow.weight, L1.width\n");
        BUILT_IN.put("Pebble", "name = Pebble\npath.smooth = 30\n"
                + "flow.source = driftwood\nflow.walls = both\nflow.weight = 20\nflow.spin = 80\nflow.bounce = 70\nflow.stir = 0\nflow.time = 60\n"
                + "layer = shape\nL1.style = fill\n"
                + "pins = flow.weight, flow.bounce\n");
        // Flag: a wide stiff banner held where you start it, its wind snapping out on the bass; a thin silky streamer
        BUILT_IN.put("Banner", "name = Banner\npath.smooth = 40\n"
                + "flow.source = flag\nflow.walls = edge\nflow.pin = start\nflow.wind = 220\nflow.angle = 10\nflow.flutter = 55\n"
                + "flow.stiffness = 60\nflow.droop = 15\nflow.weight = 50\nflow.stir = 0\nflow.time = 60\n"
                + "layer = ribbon\nL1.width = 22\nL1.taper = 0\n"
                + "wire = flow.wind <- Bass, straight, 0.6 .. 2.5, live, decay 250\n"
                + "pins = flow.wind, flow.flutter\n");
        BUILT_IN.put("Streamer", "name = Streamer\npath.smooth = 20\n"
                + "flow.source = flag\nflow.walls = edge\nflow.pin = start\nflow.wind = 160\nflow.flutter = 90\n"
                + "flow.stiffness = 5\nflow.droop = 10\nflow.weight = 15\nflow.stir = 0\nflow.time = 60\n"
                + "layer = ribbon\nL1.width = 3\n"
                + "pins = flow.flutter, flow.wind\n");
        BUILT_IN.put("Charcoal Shape", "name = Charcoal Shape\npath.smooth = 20\n"
                + "layer = shape\nL1.style = fill\nL1.colour = along\nL1.texture = charcoal.png\nL1.grain = 80\n"
                + "pins = L1.grain, path.smooth\n");
        BUILT_IN.putAll(AlcGraphBrushes.BUILT_IN);   // the ones made of nodes
    }

    private AlcRecipes() {
    }

    public static File folder() {
        return new File(System.getProperty("kinseam.brushesDir", "Brushes"));
    }

    /** A list brush's file ends in .brush, a node brush's in .nodebrush: an older Kinseam, which would read one as a plain ribbon, doesn't see it */
    private static final String LIST = ".brush", NODES = ".nodebrush";

    private static File fileFor(String name, String ending) {
        return new File(folder(), safe(name) + ending);
    }

    /** The brush's file: the newer one, should there be one of each kind */
    private static File fileFor(String name) {
        File l = fileFor(name, LIST), n = fileFor(name, NODES);
        return n.isFile() && (!l.isFile() || n.lastModified() >= l.lastModified()) ? n : l;
    }

    private static String ending(File f) {
        String n = f.getName().toLowerCase(java.util.Locale.ROOT);
        return n.endsWith(NODES) ? NODES : n.endsWith(LIST) ? LIST : null;
    }

    static String safe(String name) {
        String s = name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "-").trim();
        if (s.length() > 60) {
            s = s.substring(0, 60);
        }
        return s.length() == 0 ? "Untitled" : s;
    }

    /** how often the Brushes folder was read (for the checks) */
    static volatile int looks;
    /** how often a brush file was read (for the checks) */
    static volatile int reads;

    /** a time this close to when it was looked at could hide a second change: look again */
    private static final long SETTLED = 2000;

    /** The folder's brush files as last read, and the folder it was, its time then and when that was */
    private static List<File> listed;
    private static File listedIn;
    private static long listedTime, listedAt;

    /** A brush as read from its file (never changed or handed out: copies are), and the file's state then */
    private static final class Read {

        final AlcRecipe recipe;
        final File file;
        final long time, length, at;

        Read(AlcRecipe recipe, File file, long time, long length, long at) {
            this.recipe = recipe;
            this.file = file;
            this.time = time;
            this.length = length;
            this.at = at;
        }

        boolean holds(File f, long t, long l) {
            return file.equals(f) && time == t && length == l && at - t > SETTLED;
        }
    }

    private static final Map<String, Read> READ = new java.util.concurrent.ConcurrentHashMap<String, Read>();
    private static final Map<String, AlcRecipe> BUILT = new java.util.concurrent.ConcurrentHashMap<String, AlcRecipe>();

    /** The folder's brush files; the folder is read again only when something was added, renamed or taken away */
    private static synchronized List<File> files() {
        File dir = folder();
        long t = dir.lastModified();
        if (listed == null || !dir.equals(listedIn) || t != listedTime || listedAt - t <= SETTLED) {
            listedAt = System.currentTimeMillis();
            listed = list(dir);
            listedIn = dir;
            listedTime = t;
        }
        return listed;
    }

    private static List<File> list(File dir) {
        looks++;
        File[] fs = dir.listFiles();
        List<File> out = new ArrayList<File>();
        if (fs != null) {
            for (File f : fs) {
                if (f.isFile() && ending(f) != null) {
                    out.add(f);
                }
            }
        }
        return out;
    }

    private static String stem(File f) {
        String n = f.getName();
        return n.substring(0, n.length() - ending(f).length());
    }

    /** Built-ins first (in order), then the files, A to Z */
    public static List<String> names() {
        List<String> out = new ArrayList<String>(BUILT_IN.keySet());
        List<String> mine = new ArrayList<String>();
        for (File f : files()) {
            String n = stem(f);
            if (!out.contains(n) && !mine.contains(n)) {
                mine.add(n);
            }
        }
        Collections.sort(mine, String.CASE_INSENSITIVE_ORDER);
        out.addAll(mine);
        return out;
    }

    /** The Brush Lab's own examples (the built-ins), in order: brushes of their own in the brush list */
    public static List<String> exampleNames() {
        return new ArrayList<String>(BUILT_IN.keySet());
    }

    /** Kinseam: the artist's own recipes (not the built-ins, even changed ones), A to Z - each is a brush of its own */
    public static List<String> userNames() {
        List<String> out = new ArrayList<String>();
        for (String n : names()) {
            if (!BUILT_IN.containsKey(n)) {
                out.add(n);
            }
        }
        return out;
    }

    public static boolean isBuiltIn(String name) {
        return BUILT_IN.containsKey(name) && !fileFor(name).isFile();
    }

    /** Is there a built-in of this name (even if a file replaces it)? */
    public static boolean hasBuiltIn(String name) {
        return BUILT_IN.containsKey(name);
    }

    /** A copy of the recipe (safe to change), or null if there's none of that name */
    public static AlcRecipe get(String name) {
        AlcRecipe r = kept(name);
        return r == null ? null : r.copy();
    }

    /** The brush as it was read, to look at only: it is read again when its file has changed */
    private static AlcRecipe kept(String name) {
        if (name == null) {
            return null;
        }
        File f = fileFor(name);
        if (f.isFile()) {
            long at = System.currentTimeMillis(), time = f.lastModified(), length = f.length();
            Read k = READ.get(name);
            if (k != null && k.holds(f, time, length)) {
                return k.recipe;
            }
            try {
                reads++;
                AlcRecipe r = AlcRecipe.parse(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
                r.name = name;
                READ.put(name, new Read(r, f, time, length, at));
                return r;
            } catch (Exception ex) {
                System.err.println("Brush Lab: couldn't read " + f + " - " + ex);
            }
        }
        String t = BUILT_IN.get(name);
        if (t == null) {
            return null;
        }
        AlcRecipe b = BUILT.get(name);
        if (b == null) {
            b = AlcRecipe.parse(t);
            BUILT.put(name, b);
        }
        return b;
    }

    /** Base ("") and the variations */
    private static List<String> versions(AlcRecipe r) {
        List<String> l = new ArrayList<String>();
        l.add("");
        for (AlcRecipe.Variation v : r.variations) {
            l.add(v.name);
        }
        return l;
    }

    /** what the pins of one version are saved at */
    private static String pinValues(AlcRecipe r, String version) {
        AlcGraph g = r.resolve(version).graph;
        StringBuilder b = new StringBuilder();
        for (AlcGraph.Node n : g.nodes) {
            if (AlcNodes.isPin(n.type)) {
                b.append(n.id).append(n.set).append('\n');
            }
        }
        return b.toString();
    }

    public static void save(AlcRecipe r) throws java.io.IOException {
        r.name = safe(r.name);
        AlcRecipe was = r.graph == null ? null : get(r.name);
        r.dropGone();
        File dir = folder();
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new java.io.IOException("Couldn't make the folder " + dir);
        }
        // written beside it first, so a save that can't finish leaves the brush as it was
        File to = fileFor(r.name, r.graph != null ? NODES : LIST), other = fileFor(r.name, r.graph != null ? LIST : NODES);
        File tmp = new File(dir, to.getName() + ".tmp");
        Files.write(tmp.toPath(), r.write().getBytes(StandardCharsets.UTF_8));
        Files.move(tmp.toPath(), to.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        AlcDeleted.away(other);   // a brush has one file: this one replaces a brush of the other kind
        if (r.graph != null) {
            // a version whose saved pins changed stands as saved, and its strokes follow; the rest are left as they stand
            for (String v : versions(r)) {
                if (was == null || was.graph == null || v.length() > 0 && was.variation(v) == null || !pinValues(r, v).equals(pinValues(was, v))) {
                    AlcRecipe now = r.resolve(v);
                    now.pinsNow().takeFrom(now.graph);
                }
            }
        }
        AlcBrushPictures.firstSave(r.name);   // a picture the first time only; later ones when asked
        if (working != null && working != r && working.name.equals(r.name)) {
            working = null;   // saved from somewhere else (Claude): the newer file wins
        }
        changed();
    }

    /** The artist's brush files, for a set */
    static List<File> brushFiles() {
        return new ArrayList<File>(files());
    }

    static boolean isBrushFile(String name) {
        return ending(new File(name)) != null && name.length() > ending(new File(name)).length();
    }

    /** A brush file from a set: saved as any brush is, over one of the same name; nothing to do if it is the same */
    static void bring(String fileName, byte[] data) throws java.io.IOException {
        File f = new File(folder(), fileName);
        if (f.isFile() && java.util.Arrays.equals(Files.readAllBytes(f.toPath()), data)) {
            return;
        }
        AlcRecipe r = AlcRecipe.parse(new String(data, StandardCharsets.UTF_8));
        r.name = stem(f);
        save(r);
    }

    /** Delete a saved recipe (a built-in comes back if the file replaced one) */
    public static boolean delete(String name) {
        boolean ok = false;
        for (String e : new String[]{LIST, NODES}) {
            File f = fileFor(name, e);
            ok |= AlcDeleted.away(f);
        }
        if (ok) {
            AlcBrushPictures.deleted(name, null);
            if (!BUILT_IN.containsKey(name)) {
                AlcMidiMap.get().unbind(AlcBrushList.brushKey(name));   // its pad goes with it
            }
            if (working != null && working.name.equals(name)) {
                working = null;
            }
            if (name.equals(current) && !BUILT_IN.containsKey(name)) {
                current = names().get(0);
            }
            changed();
        }
        return ok;
    }

    /** The recipe the brush draws with */
    public static String current() {
        return current;
    }

    public static void setCurrent(String name) {
        if (name != null && !name.equals(current) && names().contains(name)) {
            current = name;
            variation = "";
            if (working != null && !working.name.equals(name)) {
                working = null;
            }
            changed();
        }
    }

    /** The Lab window's unsaved copy of the current recipe (null when there is none) */
    public static void setWorking(AlcRecipe r) {
        working = r;
        workingVariation = variation;
        changed();
    }

    /** What a new stroke draws with: the Lab's unsaved copy if it has one, else the saved recipe in its variation */
    /** a recipe for a private copy of the Brush Lab to draw (brush pictures), while it runs */
    static AlcRecipe sandboxRecipe;

    /** checks: the seed a private copy's strokes take, so they draw the same every time (null: a new one each stroke) */
    static Long sandboxSeed;

    /** A new stroke's seed: everything it does by chance follows from it */
    public static long strokeSeed() {
        AlcPreviewSandbox p = AlcPreviewSandbox.current;
        if (p != null) {
            return p.seed != null ? p.seed : sandboxSeed != null ? sandboxSeed : System.nanoTime();
        }
        long seed = System.nanoTime();
        AlcLiving.seeded(seed);
        return seed;
    }

    public static AlcRecipe forDrawing() {
        AlcPreviewSandbox p = AlcPreviewSandbox.current;
        if (p != null && p.recipe != null) {
            return p.recipe.copy();
        }
        if (sandboxRecipe != null && AlcPreviewSandbox.current != null) {
            return sandboxRecipe.copy();
        }
        if (working != null && working.name.equals(current) && workingVariation.equals(variation())) {
            return working.copy();   // (an unsaved copy of another variation waits in the Lab)
        }
        AlcRecipe r = get(current);
        if (r == null) {
            current = names().get(0);
            variation = "";
            r = get(current);
        }
        return r.resolve(variation());
    }

    /** The variation the brush in use draws ("" for its base; a variation since deleted is the base) */
    public static String variation() {
        if (variation.length() > 0) {
            AlcRecipe r = kept(current);
            if (r == null || r.variation(variation) == null) {
                variation = "";
            }
        }
        return variation;
    }

    /** Draw the brush in use in this variation (Base, "", null or one it doesn't have: its base) */
    public static void setVariation(String name) {
        AlcRecipe r = get(current);
        String v = name == null || r == null || r.variation(name) == null ? "" : name;
        if (!v.equals(variation)) {
            variation = v;
            changed();
        }
    }

    /** A brush's variations by name, in order */
    public static List<String> variationNames(String brush) {
        List<String> out = new ArrayList<String>();
        AlcRecipe r = kept(brush);
        if (r != null) {
            for (AlcRecipe.Variation v : r.variations) {
                out.add(v.name);
            }
        }
        return out;
    }

    /** The first recipe that comes with Kinseam */
    static String firstBuiltIn() {
        return BUILT_IN.keySet().iterator().next();
    }

    public static void addListener(Runnable r) {
        LISTENERS.add(r);
        AlcPreviewSandbox.untilClosed(LISTENERS, r);
    }

    static void changed() {
        for (Runnable r : LISTENERS) {
            try {
                r.run();
            } catch (RuntimeException ex) {
                ex.printStackTrace();
            }
        }
    }
}
