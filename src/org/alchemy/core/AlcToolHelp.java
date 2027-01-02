/*
 *  Kinseam - a fork of Alchemy (c) 2007-2010 Karl D.D. Willis, GPL v3 or later
 */
package org.alchemy.core;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The long explanations of the tools that have a lot to explain (the Brush Lab, Puppets), a topic at a time and only when asked
 * for: Claude is sent every tool's description whatever the person wants, so those stay short (org.alchemy.mcp.McpTools).
 */
public final class AlcToolHelp {

    /** topic: {what it covers, the text} */
    private static final Map<String, String[]> LAB = new LinkedHashMap<String, String[]>(), PUPPET = new LinkedHashMap<String, String[]>();

    static {
        LAB.put("actions", new String[]{"what each action does", "list: every recipe. get: a recipe's text. save: write a recipe from text (name overrides the text's name). delete: a saved recipe (built-ins can't be "
                + "deleted). convert: save a copy of a slider recipe made of nodes, that draws the same (the original stays; there is no way back). picture: redraw the "
                + "brush-list pictures of a recipe and each of its variations. use: select the Brush Lab brush with that recipe. open: show the Brush Lab window. edit: "
                + "open the window for the brush in use and return {view: recipe|brush, brush, sliders}. wire: tie a slider of the edited brush (key = slider name) to a "
                + "music source (depth -100..100, smooth 0..100), as Modulation does. unwire: take it off. save_preset: save the edited brush's settings and wires as a "
                + "preset (name)."});
        LAB.put("brush", new String[]{"the text of a brush: name, fill, path, pins, toolbar, variations, and wires to the pen and the music", "Recipe text, one setting per line: name = X; fill = off|loop|tap (the recipe's own Fill; left out: the toolbar's); "
                + "path.smooth|jitter|wave|wavelength|taper = n; pins = <setting>, <setting>... (up to 8 settings shown on the toolbar as Pin 1..8; they change the "
                + "strokes drawn next); toolbar.size|reaction|steps|angle|rows|gap|outline = n (toolbar values the brush brings); variation = <Name> then [<Name>] <key> "
                + "= <value> lines (a named variation: only what it changes from the base; switch with select_brush variation or the toolbar's Variation list); "
                + "Ln.width|count|gap|spacing|size|scatter|spin|opacity = n; wire = <setting> <- <source>, <straight|ease in|ease out|smooth|step|invert>, <from> .. "
                + "<to>, <ink|live>[, decay <ms>] (four wires per setting; the wire multiplies the setting by from..to as the source goes 0..1). Sources: Pressure, "
                + "Speed, Tilt, Along, Beat, Level, Bass, Kick, Snare, Hat, Highs, Bright, Change, Wave 1 beat, Wave 1 bar, Wave 4 bars, Wave 16 bars, Build, Drop, "
                + "Breakdown, Age, Random, Noise, Kick random, Beat random, Snare random, Hat random, Bar random (a new random amount per mark on each hit)."});
        LAB.put("layers", new String[]{"lines, dots, stamps, shape, cells, contours, emit and grow, with their settings", "layer = ribbon|lines|dots|stamps|shape|grow|cells|contours|emit (starts L1, L2... up to 4; shape: the stroke's outline closed and filled; grow: "
                + "branches planned out of the stroke and grown by the music; cells: the stroke's band, or a loop with Fill, cut into cells); Ln.pattern = "
                + "voronoi|triangles|squares|hexagons|diamonds|bricks|basketweave|herringbone|octagons|trihex|snub|cairo|kites and Ln.cellstyle = fill|mesh|strings "
                + "(cells); cells settings: Ln.size, Ln.band (px), Ln.seam (Gap px), Ln.angle, Ln.focus (voronoi), Ln.vary (shades), Ln.width (mesh, strings), Ln.burst "
                + "and Ln.back (Return; kicks), Ln.flip (kicks), Ln.swell (bass), Ln.sparkle (hats), Ln.wobble (level; strings swing); contours: lines traced over the "
                + "band or a filled loop, Ln.field = lines|rings|follow|ridge, Ln.band, Ln.spacing, Ln.angle (lines), Ln.rough, Ln.width, Ln.index (every Nth line "
                + "heavier), Ln.moire (a second, turned set on top), Ln.sway (bass turns it), Ln.snap (kicks stretch it), Ln.drift, Ln.push (kicks step the lines out), "
                + "Ln.roll, Ln.swell (bass); emit: particles thrown off the stroke, Ln.emiton = kick|snare|hats|beat|drawing|steady, Ln.particle = "
                + "dots|sparks|stamps|puffs (stamps use Ln.shape), Ln.aim = out|up|down|along|any, Ln.amount (a hit), Ln.rate (a second), Ln.speed, Ln.fan, Ln.gravity "
                + "(-100..100), Ln.drag, Ln.swirl, Ln.lifetime (ms), Ln.size, Ln.sizevar, Ln.growth, Ln.stretch (sparks), Ln.spin (stamps), Ln.fade, Ln.settle (how many "
                + "stay as marks), Ln.twinkle (hats); Ln.form = needles|roots|threads|bolts|traces|cracks and Ln.toward = out|down|up|along|any (grow); grow settings: "
                + "Ln.seeds (per 100 px), Ln.length (px), Ln.branches (0..4 levels), Ln.spread (deg), Ln.wander, Ln.width, Ln.fine (Tips), Ln.seek (threads join strokes "
                + "this near, px), Ln.speed (px/s, 0 at once), Ln.spurts (bass), Ln.still (% in silence), Ln.glow (a band on each kick);"});
        LAB.put("path", new String[]{"bends, copies and loops of the whole path", "path shapers (brush-wide): path.route = free|45|90 (straight runs, like circuit traces), path.grid (snap px), path.scrawl (loops px), path.scope (the "
                + "live waveform in the path, px), path.comb (the spectrum as teeth, px), path.glitch (slices shifted on the kicks, px) and path.slice (their length); "
                + "copies (brush-wide): path.copykind = off|mirror|kaleido|spin|row with path.copies (0..12), path.turn and path.kickturn (spin), path.rowstep, "
                + "path.rowangle and path.rowscale (row); path.crawl (an inchworm window, %) and path.inch (% per kick, or per beat), path.crawlmode = "
                + "inch|glide|bounce|comet; lines: L1.fray (strands sway like silk, px);"});
        LAB.put("look", new String[]{"shading, texture, colours, gradients, nibs", "Ln.shading = flat|metal|glass|oil (drawn by the graphics card, lit by the Effects' Stroke light; metal: a chrome bevel, glass: see-through, bending "
                + "what's under it, oil: a bevel with an oil slick's swirling rainbow; Flat on the processor, in saved pictures and SVG); Ln.depth = 0..100 (metal, "
                + "glass and oil: how wide the rounded rim is, 2-32 px); Ln.travel = 0..100 (a light running along the stroke on the beat, any shading); Ln.pulse = "
                + "-100..100 (the stroke breathes the canvas fluid: + pushes the ink floating in it away, - pulls it in; wire it Live to the Kick); Ln.reach = 0..800 px "
                + "(how far the pulse reaches, 0 the whole canvas); Ln.style = fill|outline|both|sketch (shape); Ln.texture = <file in textures/grain, or fill/<Texture "
                + "Fill picture>> (a greyscale grain pinned to the canvas); Ln.grain = 10..400 (grain size %); Ln.strength = 0..100; Ln.movex|movey = -400..400 (px the "
                + "layer is moved; wire it Live to sway with the music); Ln.grainx|grainy = -400..400 (px the texture slides inside the layer, which stays put); "
                + "Ln.colour = mine|second|across|along|spectrum|palette:<name> (mine = Primary, second = Secondary; primary/secondary also read); Ln.gradient = (empty: "
                + "Primary + Secondary)|two:#rrggbb,#rrggbb (two colours of the brush's own)|<palette name>; Ln.pingpong = off|once|twice|three times|four times (the "
                + "gradient runs there and back; along, across and inward); Ln.slide = off|time|beat|bass|kick (that ping pong travels along finished strokes), "
                + "Ln.slideway = one way|back and forth, Ln.slidesync = each its own|in step (strokes with the same slide show the same place together), Ln.slidespeed = "
                + "-200..200 (percent of a there-and-back a second or a beat; below 0 backwards); Ln.swap = off|beat|bar|kick|snare (its two colours, or its gradient's "
                + "ends, change places on each, on finished strokes too); Ln.swapfade = 0..1000 ms (they fade into each other; 0 = at once, which fast kick or snare "
                + "rolls can turn into a strobe); Ln.shape = star|circle|triangle|diamond|spark|file:<shapes file> (stamps); Ln.nib = <SVG path text: M x y, L x y, C x1 "
                + "y1 x2 y2 x y, Z; points in -0.5..0.5, the stroke running left to right; up to 5 closed shapes separated by |> (dots: their drawn shape; left out: "
                + "round); Ln.pick = order|random (dots with several nib shapes);"});
        LAB.put("flow", new String[]{"strokes that drift: turbulence, fluid, driftwood, flags, walls", "flow.source = off|turbulence|whirlpool|rise|fluid|driftwood|flag (after the pen lifts the stroke drifts, then eases to a stop; fluid: one canvas "
                + "fluid shared by every fluid stroke, which drawing stirs, so strokes swirl in the wake of new ones; driftwood: the stroke floats in that fluid as one "
                + "solid piece, carried and turned but never bent, a moving wall the ink flows round, bumping other pieces, walls and the edge on its real outline); "
                + "driftwood only: flow.weight = 0..100 (light follows the current at once, heavy coasts), flow.spin = 0..100 (how much swirls turn it); flag: the "
                + "stroke is held at one end and bends and waves in its own wind plus the canvas fluid, keeping its length; flag only: flow.pin = start|end|both (which "
                + "end is held; both: it bows between them), flow.wind = 0..400 (px/s; wire it to bass to snap out on kicks), flow.angle = -180..180 (degrees from along "
                + "the line away from the pin, clockwise), flow.flutter = 0..100 (the ripple down it), flow.stiffness = 0..100 (silk .. sail), flow.droop = 0..100 "
                + "(hangs when the wind drops), flow.weight as driftwood; flow.walls = edge|off|shapes|both (shapes: what's already drawn is a wall: a filled shape "
                + "solid, an outline a wall line, so a drawn box is a container; strokes that flow aren't walls; moving shapes (Motion, Live wires) push); flow.push = "
                + "0..200 (% how hard moving walls push; 0: they don't, and Live-moving shapes aren't walls); flow.gap = -20..100 (px between the ink's edge and a wall "
                + "or the canvas edge); flow.strength = 0..400 (px/s; wire it Live to the music to surge); flow.size = 10..600 (swirl size, px); flow.detail = 1..4; "
                + "flow.change = 0..100; flow.time = 0..60 (s at full strength, 60 = never stops); flow.easeout = 0..30 (s to slow to a stop); flow.bounce = 0..100; "
                + "fluid only: flow.stir = 0..200 (% the pen pushes the fluid), flow.curl = 0..100 (small swirls kept), flow.thickness = 0..100 (smoke .. honey); "
                + "Ln.follow = 0..100 (% a layer flows);"});
        LAB.put("life", new String[]{"what finished strokes do: Life, Hush, Breathe, Ripple, Age, Ghosts, Wear", "life.keep = 0|3..24 (Life: this brush keeps its last N strokes, one more dissolves its oldest; 0 keeps them all; other brushes' strokes never count; "
                + "1 and 2 keep 3; past 12 it's costly); life.dissolve = 100..8000 (ms a stroke over Keep takes to fade away); life.start = now|beat|bar (when it starts "
                + "to dissolve); life.grey = 0..100, life.dim = 0..100 (Hush: % of colour and of brightness this brush's strokes lose when the music thins; both 0: no "
                + "hush), life.listen = quiet|breakdowns|both, life.when = 0..100 (higher hushes sooner), life.ease = 1..80 (tenths of a second), life.hold = on|off "
                + "(while hushed this brush's strokes stop moving; only this brush); life.swell = 0..100 (Breathe: % the strokes grow with the bass, round their own "
                + "centre), life.kick = 0..100 (% they jump on each kick), life.wobble = 0..45 (degrees they turn with the level), life.flicker = 0..100 (% they dim "
                + "with the hats), life.stagger = 0..100 (how out of step); life.ripbass = -100..100, life.ripkick = -100..100 (Ripple: how hard the strokes push the "
                + "ink floating in the canvas fluid with the bass and each kick; it swings back into the flow; below 0 pulls), life.rippen = 0..100 (the pen ripples "
                + "floating ink as it draws; 0 off), life.ripback = 0..100 (low drifts home, high snaps), life.riprings = 0..100 (0 honey, high water), life.ripspread = "
                + "0..600 (px a second), life.ripstir = 0..100 (% of the push that stays in the fluid); life.trail = 0|3..60 (Age colour: after this many newer strokes "
                + "of this brush a stroke has reached its end colour, the Secondary it was drawn with), life.agefade = 0..100 (% it fades by then), life.agepath = "
                + "straight|wheel, life.ageclock = off|beat|bar (also ages a step each beat or bar); life.split = 0..150 (Ghosts: px two coloured copies of each shape "
                + "pull apart with the music; 0 off), life.snap = 0..100 (more on each snare), life.turn = 0..100 (how fast their direction turns), life.fringe = 5..100 "
                + "(% opacity), life.ghostpitch = on|off (colours follow the pitch; off: red and cyan); life.wear = 0..32 (Wear: bars this brush's strokes last, "
                + "crumbling and thinning, before they are gone; 0 off), life.crumble = 0..100 (bite size), life.thin = 0..100 (edges wear in, lines thin), life.chip = "
                + "0..100 (more off on each kick);"});
        LAB.put("nodes", new String[]{"the text of a node brush", "Node brushes (marked (nodes) in list) are a graph instead of layers; get, save, use, picture and delete work the same. nodes: every node with its "
                + "sockets, settings, limits and [default]. Their text: nodebrush = 1; name = X; order = back|front|hand (left out: back, the first layer connected is "
                + "at the back); node <id> <type> <x> <y>; set <id>.<setting> = <value>; set <pin id>.name = X (what its slider is called) and .pin = 1..8 (its place); "
                + "wire <id>.<out> -> <id>.<in or setting>; layers go to <brush id>.1, .2 and so on. One pen and one brush node are always there. A signal goes into any "
                + "number setting (its 0..1 multiplies the slider), a layer only into the brush, nothing may loop. A mysvg node holds a drawing in svg lines (nodes "
                + "explains them): keep them when you save a brush you changed. get answers a long drawing as one line, svg <id> kept N lines from <brush>: leave that "
                + "line in and save puts the drawing back (full = true answers all of it). set <id>.preview = on opens a tiny picture above that node in the Lab (it "
                + "draws nothing on the canvas). group g1 = Name with group g1.nodes = <id> <id>... folds nodes into one box in the Lab (it draws the same); group "
                + "g1.front = >id.o id.width lists the outputs (>), sockets and settings on that box. Nodes are about 185 wide: place them about 235 apart, left to "
                + "right. save answers with a line for each wire that can't be used and why; the rest still draws."});
        PUPPET.put("start", new String[]{"ready-made puppets, drawing and importing parts, files", "status (default): the parts and where they are. nodes: every node with its settings and wires. sample: name Moth, Dancer or Eel (add true: beside the "
                + "one there). clear: take the puppet away. draw_part: points [[x,y],...] as fractions of the canvas - a loop is a shape, an open line a limb - with an "
                + "optional parent and name. import: path of an SVG, added as parts (split false: all of it one part). open / save: a puppet file by path, or by name in "
                + "the Puppets folder (open with neither: the last puppet). list: the saved ones."});
        PUPPET.put("nodes", new String[]{"nodes, wires and pivots", "add: type (signal, number, curve, fall, delay, math, sine, cosine, step, min, max, clamp, absolute, divide, power, remainder, remap, stairs, glide, compare, logic, switch, toggle, count, hold, joint), name. remove, rename (name): node. set: node, setting, value (a number, or a choice's name). wire: from, to, input (a "
                + "setting, or In, A, B, Parent, Joint). unwire: to, input. pivot: node, x, y (fractions)."});
        PUPPET.put("painting", new String[]{"the pen, painting on a part, what the audience sees, how much it moves", "audience: node, on - the audience sees its picture. strokes_stay: node, on - off: strokes on it go to its parent. pen: mode brush, puppeteer (drag "
                + "parts), draw (draw parts) or pivot. paint_on: node (a part alone, lying still in the artist's view), whole or background. hide_layers, hold_still "
                + "(while the pen is down): on. movement: value 0-200 %. surprise: a new dance for the same parts."});
        PUPPET.put("layers", new String[]{"order, clearing one layer, flips, flutter, symmetry, playing a signal by hand", "clear_part: node (or background) - only the strokes on that layer go. order: node (or background), to: front, forward, backward, back, or a place "
                + "counted from the back (0) - what lies over what; joints stay. flip: node, axis across or up, on - mirrored across its pivot, with what hangs on it. "
                + "flutter: node, on - it and what shares its joint beat like wings, faster as the music gets more intense (the joint's Flutter and Flutter speed). "
                + "symmetry: on - painting a part puts the reverse on the part on its other side. other_side: node, to: auto, itself, none or a part. copy_across: node "
                + "- its strokes get their reverse on the other side. make_other_side: node - a mirror image of it, strokes included. press: name of a puppet button. "
                + "play: name of a signal, value - hold it there by hand (no value: back to the music)."});
    }

    private AlcToolHelp() {
    }

    /** topic: null for the list of them, or all */
    public static String of(String tool, String topic) {
        Map<String, String[]> m = tool.equals("puppet") ? PUPPET : LAB;
        StringBuilder b = new StringBuilder();
        if (topic != null && m.containsKey(topic)) {
            return m.get(topic)[1];
        }
        boolean all = "all".equals(topic);
        if (!all) {
            b.append(topic == null ? "" : "No topic \"" + topic + "\". ").append("Ask for help with a topic (or all):");
        }
        for (Map.Entry<String, String[]> e : m.entrySet()) {
            b.append(b.length() == 0 ? "" : "\n").append(all ? "## " : "- ").append(e.getKey()).append(all ? "\n" : ": ").append(e.getValue()[all ? 1 : 0]);
        }
        return b.toString();
    }
}
