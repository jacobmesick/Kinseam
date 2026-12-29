/*
 * Kinseam - a live drawing instrument, mended from Alchemy
 * Copyright (C) 2026 the Kinseam contributors. GPL v3 or later (see LICENSE.md).
 */
package org.alchemy.mcp;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The tools Kinseam offers over MCP: names, descriptions and input schemas. */
public final class McpTools {

    private McpTools() {
    }

    private static final List<Object> TOOLS = new ArrayList<Object>();

    private static void tool(String name, String title, boolean readOnly, boolean destructive, String description, String props, String... required) {
        Map<String, Object> schema = Json.obj("type", "object", "properties", Json.parse(props == null ? "{}" : props));
        if (required.length > 0) {
            schema.put("required", Json.arr((Object[]) required));
        }
        schema.put("additionalProperties", Boolean.FALSE);
        TOOLS.add(Json.obj("name", name, "title", title, "description", description, "inputSchema", schema,
                "annotations", Json.obj("title", title, "readOnlyHint", readOnly, "destructiveHint", destructive, "openWorldHint", Boolean.FALSE)));
    }

    private static final String HEX = "\"type\":\"string\",\"pattern\":\"^#?[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?$\"";

    static {
        tool("kinseam_status", "Kinseam status", true, false,
                "What Kinseam is doing right now: whether it is running, the current brush and affects, both colours, "
                + "background, line weight, Fill/Stroke style, Over/Under, shape mode, canvas size and stroke count, Spout output, "
                + "screen effects, music input (level, BPM, beats), frame rate, undo/redo, and song recording or playback. "
                + "Call this first; if Kinseam is not running, call start_kinseam.", null);
        tool("start_kinseam", "Start Kinseam", false, false,
                "Open Kinseam on this computer (with the Claude connection turned on) and wait until it is ready. "
                + "Does nothing if it is already running.", null);
        tool("list_brushes", "List brushes and affects", true, false,
                "Every brush (Create) and affect (modifier) Kinseam has, with which brush is selected and which affects are on.", null);
        tool("select_brush", "Select a brush", false, false,
                "Switch to a brush by name (case doesn't matter, partial names work, e.g. \"inch\" for Inchworm). "
                + "variation: for a Brush Lab brush, which of its variations to draw (Base or left out: its base).",
                "{\"name\":{\"type\":\"string\",\"description\":\"Brush name\"},"
                + "\"variation\":{\"type\":\"string\",\"description\":\"A Brush Lab brush's variation (Base: its base)\"}}", "name");
        tool("set_affect", "Turn an affect on or off", false, false,
                "Turn an affect (Mirror, Repeat, Displace, Gradient, Chromatic Aberration, Living Pulse...) on or off. Affects change the strokes of every brush.",
                "{\"name\":{\"type\":\"string\"},\"on\":{\"type\":\"boolean\"}}", "name", "on");
        tool("list_controls", "List controls", true, false,
                "Every setting Kinseam can change - brush sliders, toggles and lists, audio Reactions, screen Effects, toolbar and Songs pads - "
                + "with its key, type, current value, range or choices, and MIDI mapping. Keys look like \"Inchworm/Copies\". "
                + "Give brush to list one brush's controls (it is loaded if it hasn't been used yet), or filter to search keys.",
                "{\"brush\":{\"type\":\"string\",\"description\":\"Only this brush or affect (loads it if needed)\"},"
                + "\"filter\":{\"type\":\"string\",\"description\":\"Only keys containing this text\"}}");
        tool("set_control", "Change a control", false, false,
                "Set any control from list_controls by its key: a number for a slider, true/false for a toggle, "
                + "a choice's name or index for a list, or anything to press a button. Undo works on it like a hand change.",
                "{\"key\":{\"type\":\"string\"},\"value\":{\"description\":\"Number, true/false, or a choice name/index\"}}", "key", "value");
        tool("set_colors", "Set colours", false, false,
                "Set the drawing colour (also Start for two-colour brushes), the second colour (End), the background, the colour's alpha, or swap the two colours. Colours are hex like #FF3300. "
                + "palette: a list of hex colours that replaces the palette strip in the bottom colour bar (Brush Lab layers with the colour \"palette\" take theirs from it). "
                + "blend: how the strokes drawn next mix with what is under them (each stroke keeps its own): normal; add and screen glow brighter (best on black); "
                + "multiply darkens like ink (best on light colours); lighten, darken, difference.",
                "{\"color\":{" + HEX + "},\"second_color\":{" + HEX + "},\"background\":{" + HEX + "},"
                + "\"alpha\":{\"type\":\"integer\",\"minimum\":0,\"maximum\":255},\"swap\":{\"type\":\"boolean\"},"
                + "\"palette\":{\"type\":\"array\",\"maxItems\":64,\"items\":{" + HEX + "}},"
                + "\"blend\":{\"type\":\"string\",\"enum\":[\"normal\",\"add\",\"screen\",\"multiply\",\"lighten\",\"darken\",\"difference\"]}}");
        tool("set_pen", "Set pen options", false, false,
                "Line weight, Fill or Stroke style, draw Over or Under existing strokes, and the shape mode (freehand, polygon = click corners, straighten = freehand turned into straight edges, "
                + "curve = click points and drag to bend, circle = drag from the centre, ellipse = drag a box, arc = drag end to end then click the bend). "
                + "The shape modes apply to the person's pen; draw_stroke and draw_shape always draw freehand. "
                + "steady_hand steadies the person's pen before any brush sees it (off, light, medium, strong): slow shaky movement is smoothed, "
                + "fast gestures stay sharp, the line ends where the pen lifts. It doesn't change draw_stroke. "
                + "canvas_fluid is Settings > Canvas Fluid (coarse, medium, fine: 48, 96 or 160 cells across): the grid of the fluid that Brush Lab brushes with Flow: Canvas fluid share; finer swirls cost more.",
                "{\"line_width\":{\"type\":\"number\",\"minimum\":0.1,\"maximum\":200},"
                + "\"style\":{\"type\":\"string\",\"enum\":[\"fill\",\"stroke\"]},"
                + "\"draw\":{\"type\":\"string\",\"enum\":[\"over\",\"under\"]},"
                + "\"shape_mode\":{\"type\":\"string\",\"enum\":[\"freehand\",\"polygon\",\"straighten\",\"curve\",\"circle\",\"ellipse\",\"arc\"]},"
                + "\"steady_hand\":{\"type\":\"string\",\"enum\":[\"off\",\"light\",\"medium\",\"strong\"]},"
                + "\"canvas_fluid\":{\"type\":\"string\",\"enum\":[\"coarse\",\"medium\",\"fine\"]}}");
        tool("draw_stroke", "Draw a stroke", false, false,
                "Draw one pen stroke with the current brush through the given points, as if drawn by hand over duration_ms "
                + "(animated brushes react to the speed). Points are [x, y] or [x, y, pressure]; x and y are fractions of the canvas "
                + "(0,0 top-left to 1,1 bottom-right) unless units is \"pixels\". Pressure is 0..1. "
                + "pen \"stylus\" draws as a tablet pen would (it reports no pressure as it touches down and lifts off).",
                "{\"points\":{\"type\":\"array\",\"minItems\":1,\"items\":{\"type\":\"array\",\"items\":{\"type\":\"number\"},\"minItems\":2,\"maxItems\":3}},"
                + "\"units\":{\"type\":\"string\",\"enum\":[\"fraction\",\"pixels\"]},"
                + "\"duration_ms\":{\"type\":\"integer\",\"minimum\":0,\"maximum\":60000,\"description\":\"Default 800\"},"
                + "\"pressure\":{\"type\":\"number\",\"minimum\":0,\"maximum\":1,\"description\":\"For points without their own; default 0.8\"},"
                + "\"pen\":{\"type\":\"string\",\"enum\":[\"mouse\",\"stylus\"],\"description\":\"Default mouse\"}}", "points");
        tool("draw_shape", "Draw a shape", false, false,
                "Draw a ready-made shape as one stroke with the current brush: line, circle, ellipse, rectangle, polygon, star, spiral, wave, zigzag, heart, infinity or scribble. "
                + "x/y is the centre (fractions of the canvas, default 0.5), size is the radius as a fraction of the canvas height (default 0.3).",
                "{\"shape\":{\"type\":\"string\",\"enum\":[\"line\",\"circle\",\"ellipse\",\"rectangle\",\"polygon\",\"star\",\"spiral\",\"wave\",\"zigzag\",\"heart\",\"infinity\",\"scribble\"]},"
                + "\"x\":{\"type\":\"number\"},\"y\":{\"type\":\"number\"},\"size\":{\"type\":\"number\"},"
                + "\"width\":{\"type\":\"number\",\"description\":\"rectangle/ellipse/wave/zigzag/line width as a fraction of the canvas width\"},"
                + "\"height\":{\"type\":\"number\",\"description\":\"rectangle/ellipse height as a fraction of the canvas height\"},"
                + "\"sides\":{\"type\":\"integer\",\"minimum\":3,\"maximum\":64,\"description\":\"polygon sides or star points\"},"
                + "\"turns\":{\"type\":\"number\",\"description\":\"spiral turns or wave cycles\"},"
                + "\"rotation\":{\"type\":\"number\",\"description\":\"degrees\"},"
                + "\"seed\":{\"type\":\"integer\",\"description\":\"scribble randomness\"},"
                + "\"duration_ms\":{\"type\":\"integer\",\"minimum\":0,\"maximum\":60000},\"pressure\":{\"type\":\"number\",\"minimum\":0,\"maximum\":1}}", "shape");
        tool("clear_canvas", "Clear the canvas", false, true,
                "Clear every stroke (Undo brings them back).", null);
        tool("undo", "Undo", false, false, "Undo the last steps (strokes, colours, settings, brush changes...).",
                "{\"steps\":{\"type\":\"integer\",\"minimum\":1,\"maximum\":100}}");
        tool("redo", "Redo", false, false, "Redo steps that were undone.",
                "{\"steps\":{\"type\":\"integer\",\"minimum\":1,\"maximum\":100}}");
        tool("history", "Undo history (the History window)", false, false,
                "Every undo step, oldest first, with whether it was undone; done = how many are in effect now. "
                + "action: list, or jump with to = how many steps to keep (0 = the start; undoes or redoes as many as it takes).",
                "{\"action\":{\"type\":\"string\",\"enum\":[\"list\",\"jump\"]},\"to\":{\"type\":\"integer\"}}");
        tool("hold", "Hold the brush", false, false,
                "Hold (Shift+H): while on, brush and variation changes from Scenes and Songs wait; the last ones apply when it is let go. "
                + "Colours, Motion and the rest of a Scene still change. Changes also wait for the pen to lift. "
                + "Give on to set it; returns {held, waiting}.",
                "{\"on\":{\"type\":\"boolean\"}}");
        tool("freeze", "Freeze moving strokes", false, false,
                "Freeze: animated strokes keep their current look and stop moving (same as Enter / the Freeze MIDI pad).", null);
        tool("screenshot", "See Kinseam", true, false,
                "A picture of Kinseam. view: \"output\" = exactly what Spout sends to Resolume (default), \"canvas\" = the canvas as shown on screen, "
                + "\"window\" = the whole Kinseam window with toolbars and panels, \"panel\" = an open panel window (show_panel first; title picks one).",
                "{\"view\":{\"type\":\"string\",\"enum\":[\"output\",\"canvas\",\"window\",\"panel\"]},"
                + "\"title\":{\"type\":\"string\",\"description\":\"view panel: part of the panel window's title\"},"
                + "\"max_width\":{\"type\":\"integer\",\"minimum\":64,\"maximum\":3840,\"description\":\"Default 1280\"},"
                + "\"format\":{\"type\":\"string\",\"enum\":[\"jpeg\",\"png\"]}}");
        tool("spout", "Spout / Syphon output", false, false,
                "Turn the live output to Resolume on or off and set its options: Spout on Windows, Syphon on the Mac ('output' in the result says which). Returns the status. With no arguments, just reports.",
                "{\"on\":{\"type\":\"boolean\"},\"transparent\":{\"type\":\"boolean\"},\"hd\":{\"type\":\"boolean\",\"description\":\"fixed 1920x1080\"},"
                + "\"premultiply\":{\"type\":\"boolean\"},\"fps\":{\"type\":\"integer\",\"minimum\":1,\"maximum\":240},"
                + "\"flip\":{\"type\":\"boolean\",\"description\":\"Mac (Syphon) only: turn the picture over for a client that shows it upside down\"},"
                + "\"ndi\":{\"type\":\"boolean\",\"description\":\"Also send the picture over NDI (needs NDI Tools); ndi_status says how it went\"}}");
        tool("effects", "Screen effects", false, false,
                "The GPU screen Effects (trails, zoom, spin, drift, hue, glow, blur, pump, kaleidoscope, split, pixel, edges, strobe): "
                + "turn them on or off, load or save a preset, or change settings by name. Returns every setting and the preset names. "
                + "The Stroke light settings light Metal, Glass and Travel strokes whether the effects are on or off: Light (0-359, the direction it comes from: "
                + "0 right, 90 below, 315 top right), Light Moves (0-100, the music swings it), Shine (0-100), Bend (0-100, how far glass bends), "
                + "Ripple (0-100, glass on the kick), Travel Speed (25-400, % pulses per beat), Travel Width (2-100, % of the stroke), Film (0-100, oil slick film thickness: shifts its colours), Film Swirl (0-100, how far its bands drift; the bass pushes them).",
                "{\"on\":{\"type\":\"boolean\"},\"only_on_my_screen\":{\"type\":\"boolean\",\"description\":\"true: the artist sees the effects, but Spout, Syphon, NDI, replays and recordings go out without them\"},"
                + "\"preset\":{\"type\":\"string\",\"description\":\"Load this preset\"},"
                + "\"save_preset_as\":{\"type\":\"string\"},"
                + "\"settings\":{\"type\":\"object\",\"additionalProperties\":{\"type\":\"number\"},\"description\":\"e.g. {\\\"Trails\\\": 80, \\\"Glow\\\": 60}\"}}");
        tool("audio_status", "Music input", true, false,
                "The music Kinseam hears: input status, level, bass, highs, brightness (spectral centroid, 0 dark - 1 bright) and change (spectral flux, 0 steady - 1 busy), BPM (and whether it's locked or synced to Resolume), beat/kick/snare/hat counts, "
                + "band levels, and optionally the spectrum.",
                "{\"spectrum\":{\"type\":\"boolean\",\"description\":\"Include the frequency spectrum (32 bands)\"}}");
        tool("audio_setup", "Music input setup", false, false,
                "Choose the music input (sound card / loopback / Voicemeeter bus), the genre preset for the frequency bands "
                + "(e.g. dubstep, techno, rock, R&B, rap), smoothing, react_late_ms (hold the music back before reacting, for a stream "
                + "whose sound runs late; 0-2000), or one band's range, sensitivity and gap. Returns the inputs, presets and every band.",
                "{\"input\":{\"type\":\"string\"},\"genre_preset\":{\"type\":\"string\"},\"smoothing\":{\"type\":\"integer\",\"minimum\":0,\"maximum\":100},"
                + "\"react_late_ms\":{\"type\":\"integer\",\"minimum\":0,\"maximum\":2000},"
                + "\"band\":{\"type\":\"string\",\"enum\":[\"Bass\",\"Kick\",\"Snare\",\"Hat\",\"Highs\"]},"
                + "\"low_hz\":{\"type\":\"number\"},\"high_hz\":{\"type\":\"number\"},"
                + "\"sensitivity\":{\"type\":\"integer\",\"minimum\":0,\"maximum\":100},\"gap_ms\":{\"type\":\"integer\",\"minimum\":0,\"maximum\":2000}}");
        tool("tempo", "Tempo", false, false, "Tap the tempo, lock or unlock the BPM, or resync the bar to now.",
                "{\"tap\":{\"type\":\"boolean\"},\"lock\":{\"type\":\"boolean\"},\"resync\":{\"type\":\"boolean\"}}");
        tool("songs", "Songs (recorded performances)", false, false,
                "Recorded performances that play back in time with a song. action: list, record (start recording), "
                + "stop_recording (saves as title), play (cue a song by title; start = now / first_sound / osc), go, stop.",
                "{\"action\":{\"type\":\"string\",\"enum\":[\"list\",\"record\",\"stop_recording\",\"play\",\"go\",\"stop\"]},"
                + "\"title\":{\"type\":\"string\"},\"start\":{\"type\":\"string\",\"enum\":[\"now\",\"first_sound\",\"osc\"]}}", "action");
        tool("brush_cost", "What a brush costs to draw", true, false,
                "Measures brushes on this computer: draws a test stroke of a brush in a private copy, watches whether it keeps moving "
                + "(a stroke that stops is cached and costs almost nothing; one that moves is drawn every frame), and says how many moving "
                + "strokes like it fill a 60 FPS frame, its level (Light, Medium, Heavy, Very heavy) and the causes ranked by share with "
                + "the cheapest fix (Brush Lab brushes layer by layer: pieces, textures, Live wires, stacked see-through layers, blend). "
                + "Flow brushes also get each Flow control timed on this computer (ms_per_frame): Flow time Never, the source, Detail, "
                + "the shared canvas fluid, Walls: Shapes; how long a Flow brush moves comes from Flow time + Ease out. "
                + "action: brush (one, by name; built-in Brush Lab brushes such as Wisp too), all (every brush; takes a while), "
                + "live (the frame now, split by the brush that drew each stroke, plus canvas_fluid and walls: Flow's shared parts).",
                "{\"action\":{\"type\":\"string\",\"enum\":[\"brush\",\"all\",\"live\"]},\"brush\":{\"type\":\"string\"}}");
        tool("replay", "Replay buffer (save the last seconds as a video)", false, false,
                "While on, Kinseam keeps the last minute of its output picture and the music it hears. action: status, start, stop, "
                + "save (an MP4 of the last seconds in the Videos/Kinseam folder; waits and returns the file). seconds: 15, 30, 45 or 60. "
                + "format: vertical (9:16 TikTok/Reels/Shorts), portrait (4:5 feed), square, wide (16:9), screen (the canvas's shape). "
                + "fit true: the whole canvas, the rest filled with the background colour; false: crop to fill. quality high (1080) or small (720). "
                + "sound false: no sound track. loud true: the sound brought to -14 LUFS, what the apps play at (false: as heard). Left out, the choices saved in the app are used. Needs ffmpeg.",
                "{\"action\":{\"type\":\"string\",\"enum\":[\"status\",\"start\",\"stop\",\"save\"]},"
                + "\"seconds\":{\"type\":\"integer\",\"minimum\":3,\"maximum\":60},"
                + "\"format\":{\"type\":\"string\",\"enum\":[\"vertical\",\"portrait\",\"square\",\"wide\",\"screen\"]},"
                + "\"quality\":{\"type\":\"string\",\"enum\":[\"high\",\"small\"]},\"fit\":{\"type\":\"boolean\"},\"sound\":{\"type\":\"boolean\"},\"loud\":{\"type\":\"boolean\"}}", "action");
        tool("render_video", "Render a video of a set", false, false,
                "Make an MP4 of recorded Songs played against the DJ's recorded mix: frame by frame, with the brushes hearing the mix, "
                + "the mix as the sound. Needs ffmpeg. songs: titles, played one after another; mix: the audio file; offset_ms: where the first "
                + "song starts in the mix. Runs in the background: call again with no arguments for progress. Kinseam is not live while it renders.",
                "{\"songs\":{\"type\":\"array\",\"items\":{\"type\":\"string\"}},\"mix\":{\"type\":\"string\"},"
                + "\"offset_ms\":{\"type\":\"integer\",\"minimum\":0},\"width\":{\"type\":\"integer\",\"minimum\":64,\"maximum\":3840},"
                + "\"height\":{\"type\":\"integer\",\"minimum\":64,\"maximum\":2160},\"fps\":{\"type\":\"integer\",\"minimum\":10,\"maximum\":60},"
                + "\"out\":{\"type\":\"string\",\"description\":\"The .mp4 to write (default: Kinseam's Canvases folder)\"},"
                + "\"cancel\":{\"type\":\"boolean\"}}");
        tool("canvas_file", "Save, open or export", false, false,
                "save: write the canvas's strokes to a .kcanvas file. open: add a .kcanvas file's strokes to the canvas. "
                + "export_image: save a PNG of the output (or canvas). export_vector: save the strokes as SVG (or PDF with format pdf); an SVG also keeps how it was drawn, never the audio. "
                + "open_living: draw such an SVG again on the canvas, reacting to the music playing now (way redraw: stroke by stroke; "
                + "finished: all at once). living: the drawings playing now. "
                + "Paths without a folder go in Kinseam's Canvases folder. "
                + "list: the saved canvases.",
                "{\"action\":{\"type\":\"string\",\"enum\":[\"save\",\"open\",\"export_image\",\"export_vector\",\"open_living\",\"living\",\"list\"]},"
                + "\"path\":{\"type\":\"string\"},\"view\":{\"type\":\"string\",\"enum\":[\"output\",\"canvas\"]},"
                + "\"way\":{\"type\":\"string\",\"enum\":[\"redraw\",\"finished\"]},"
                + "\"format\":{\"type\":\"string\",\"enum\":[\"svg\",\"pdf\"]}}", "action");
        tool("brush_presets", "Brush presets", false, false,
                "A brush's saved presets: list, load, save (the brush's current settings), rename (name -> to) or delete. Defaults to the current brush.",
                "{\"action\":{\"type\":\"string\",\"enum\":[\"list\",\"load\",\"save\",\"rename\",\"delete\"]},\"brush\":{\"type\":\"string\"},\"name\":{\"type\":\"string\"},\"to\":{\"type\":\"string\",\"description\":\"New name (rename)\"}}", "action");
        tool("brush_lab", "Brush Lab recipes", false, false,
                "Recipes for the Brush Lab brush (vector layers: ribbon, lines, dots, stamps, shape; wires tie settings to the pen, the music, time or chance). "
                + "list: every recipe. get: a recipe's text. save: write a recipe from text (name overrides the text's name). delete: a saved recipe "
                + "(built-ins can't be deleted). convert: save a copy of a slider recipe made of nodes, that draws the same (the original stays; there is no way back). picture: redraw the brush-list pictures of a recipe and each of its variations. use: select the Brush Lab brush with that recipe. open: show the Brush Lab window. "
                + "edit: open the window for the brush in use and return {view: recipe|brush, brush, sliders}. wire: tie a slider of the edited "
                + "brush (key = slider name) to a music source (depth -100..100, smooth 0..100), as Modulation does. unwire: take it off. "
                + "save_preset: save the edited brush's settings and wires as a preset (name). "
                + "Recipe text, one setting per line: name = X; fill = off|loop|tap (the recipe's own Fill; left out: the toolbar's); path.smooth|jitter|wave|wavelength|taper = n; "
                + "flow.source = off|turbulence|whirlpool|rise|fluid|driftwood|flag (after the pen lifts the stroke drifts, then eases to a stop; fluid: one canvas fluid shared by every fluid stroke, "
                + "which drawing stirs, so strokes swirl in the wake of new ones; driftwood: the stroke floats in that fluid as one solid piece, carried and turned but never bent, "
                + "a moving wall the ink flows round, bumping other pieces, walls and the edge on its real outline); "
                + "driftwood only: flow.weight = 0..100 (light follows the current at once, heavy coasts), flow.spin = 0..100 (how much swirls turn it); "
                + "flag: the stroke is held at one end and bends and waves in its own wind plus the canvas fluid, keeping its length; "
                + "flag only: flow.pin = start|end|both (which end is held; both: it bows between them), flow.wind = 0..400 (px/s; wire it to bass to snap out on kicks), "
                + "flow.angle = -180..180 (degrees from along the line away from the pin, clockwise), flow.flutter = 0..100 (the ripple down it), "
                + "flow.stiffness = 0..100 (silk .. sail), flow.droop = 0..100 (hangs when the wind drops), flow.weight as driftwood; "
                + "flow.walls = edge|off|shapes|both (shapes: what's already drawn is a wall: a filled shape solid, an outline a wall line, so a drawn box is a container; "
                + "strokes that flow aren't walls; moving shapes (Motion, Live wires) push); "
                + "flow.push = 0..200 (% how hard moving walls push; 0: they don't, and Live-moving shapes aren't walls); "
                + "flow.gap = -20..100 (px between the ink's edge and a wall or the canvas edge); "
                + "flow.strength = 0..400 (px/s; wire it Live to the music to surge); flow.size = 10..600 (swirl size, px); flow.detail = 1..4; flow.change = 0..100; "
                + "flow.time = 0..60 (s at full strength, 60 = never stops); flow.easeout = 0..30 (s to slow to a stop); flow.bounce = 0..100; "
                + "fluid only: flow.stir = 0..200 (% the pen pushes the fluid), flow.curl = 0..100 (small swirls kept), flow.thickness = 0..100 (smoke .. honey); "
                + "Ln.follow = 0..100 (% a layer flows); "
                + "layer = ribbon|lines|dots|stamps|shape|grow|cells|contours|emit (starts L1, L2... up to 4; shape: the stroke's outline closed and filled; "
                + "grow: branches planned out of the stroke and grown by the music; cells: the stroke's band, or a loop with Fill, cut into cells); "
                + "Ln.pattern = voronoi|triangles|squares|hexagons|diamonds|bricks|basketweave|herringbone|octagons|trihex|snub|cairo|kites and "
                + "Ln.cellstyle = fill|mesh|strings (cells); cells settings: Ln.size, Ln.band (px), Ln.seam (Gap px), Ln.angle, Ln.focus (voronoi), "
                + "Ln.vary (shades), Ln.width (mesh, strings), Ln.burst and Ln.back (Return; kicks), Ln.flip (kicks), Ln.swell (bass), "
                + "Ln.sparkle (hats), Ln.wobble (level; strings swing); "
                + "contours: lines traced over the band or a filled loop, Ln.field = lines|rings|follow|ridge, Ln.band, Ln.spacing, Ln.angle (lines), "
                + "Ln.rough, Ln.width, Ln.index (every Nth line heavier), Ln.moire (a second, turned set on top), Ln.sway (bass turns it), "
                + "Ln.snap (kicks stretch it), Ln.drift, Ln.push (kicks step the lines out), Ln.roll, Ln.swell (bass); "
                + "path shapers (brush-wide): path.route = free|45|90 (straight runs, like circuit traces), path.grid (snap px), "
                + "path.scrawl (loops px), path.scope (the live waveform in the path, px), path.comb (the spectrum as teeth, px), "
                + "path.glitch (slices shifted on the kicks, px) and path.slice (their length); "
                + "copies (brush-wide): path.copykind = off|mirror|kaleido|spin|row with path.copies (0..12), path.turn and "
                + "path.kickturn (spin), path.rowstep, path.rowangle and path.rowscale (row); path.crawl (an inchworm window, %) "
                + "and path.inch (% per kick, or per beat), path.crawlmode = inch|glide|bounce|comet; lines: L1.fray (strands sway like silk, px); "
                + "emit: particles thrown off the stroke, Ln.emiton = kick|snare|hats|beat|drawing|steady, Ln.particle = dots|sparks|stamps|puffs "
                + "(stamps use Ln.shape), Ln.aim = out|up|down|along|any, Ln.amount (a hit), Ln.rate (a second), Ln.speed, Ln.fan, Ln.gravity "
                + "(-100..100), Ln.drag, Ln.swirl, Ln.lifetime (ms), Ln.size, Ln.sizevar, Ln.growth, Ln.stretch (sparks), Ln.spin (stamps), "
                + "Ln.fade, Ln.settle (how many stay as marks), Ln.twinkle (hats); "
                + "Ln.form = needles|roots|threads|bolts|traces|cracks and Ln.toward = out|down|up|along|any (grow); grow settings: "
                + "Ln.seeds (per 100 px), Ln.length (px), Ln.branches (0..4 levels), Ln.spread (deg), Ln.wander, Ln.width, Ln.fine (Tips), "
                + "Ln.seek (threads join strokes this near, px), Ln.speed (px/s, 0 at once), Ln.spurts (bass), Ln.still (% in silence), Ln.glow (a band on each kick); "
                + "Ln.shading = flat|metal|glass|oil (drawn by the graphics card, lit by the Effects' Stroke light; metal: a chrome bevel, glass: see-through, bending what's under it, oil: a bevel with an oil slick's swirling rainbow; Flat on the processor, in saved pictures and SVG); "
                + "Ln.depth = 0..100 (metal, glass and oil: how wide the rounded rim is, 2-32 px); Ln.travel = 0..100 (a light running along the stroke on the beat, any shading); Ln.pulse = -100..100 (the stroke breathes the canvas fluid: + pushes the ink floating in it away, - pulls it in; wire it Live to the Kick); Ln.reach = 0..800 px (how far the pulse reaches, 0 the whole canvas); "
                + "Ln.style = fill|outline|both|sketch (shape); Ln.texture = <file in textures/grain, or fill/<Texture Fill picture>> (a greyscale grain pinned to the canvas); "
                + "Ln.grain = 10..400 (grain size %); Ln.strength = 0..100; Ln.movex|movey = -400..400 (px the layer is moved; wire it Live to sway with the music); Ln.grainx|grainy = -400..400 (px the texture slides inside the layer, which stays put); "
                + "Ln.colour = mine|second|across|along|spectrum|palette:<name> (mine = Primary, second = Secondary; primary/secondary also read); Ln.gradient = (empty: Primary + Secondary)|two:#rrggbb,#rrggbb (two colours of the brush's own)|<palette name>; Ln.pingpong = off|once|twice|three times|four times (the gradient runs there and back; along, across and inward); Ln.slide = off|time|beat|bass|kick (that ping pong travels along finished strokes), Ln.slideway = one way|back and forth, Ln.slidesync = each its own|in step (strokes with the same slide show the same place together), Ln.slidespeed = -200..200 (percent of a there-and-back a second or a beat; below 0 backwards); Ln.swap = off|beat|bar|kick|snare (its two colours, or its gradient's ends, change places on each, on finished strokes too); Ln.swapfade = 0..1000 ms (they fade into each other; 0 = at once, which fast kick or snare rolls can turn into a strobe); Ln.shape = star|circle|triangle|diamond|spark|file:<shapes file> (stamps); "
                + "Ln.nib = <SVG path text: M x y, L x y, C x1 y1 x2 y2 x y, Z; points in -0.5..0.5, the stroke running left to right; up to 5 closed shapes separated by |> (dots: their drawn shape; left out: round); Ln.pick = order|random (dots with several nib shapes); "
                + "life.keep = 0|3..24 (Life: this brush keeps its last N strokes, one more dissolves its oldest; 0 keeps them all; other brushes' strokes never count; 1 and 2 keep 3; past 12 it's costly); "
                + "life.dissolve = 100..8000 (ms a stroke over Keep takes to fade away); life.start = now|beat|bar (when it starts to dissolve); "
                + "life.grey = 0..100, life.dim = 0..100 (Hush: % of colour and of brightness this brush's strokes lose when the music thins; both 0: no hush), "
                + "life.listen = quiet|breakdowns|both, life.when = 0..100 (higher hushes sooner), life.ease = 1..80 (tenths of a second), "
                + "life.hold = on|off (while hushed this brush's strokes stop moving; only this brush); "
                + "life.swell = 0..100 (Breathe: % the strokes grow with the bass, round their own centre), life.kick = 0..100 (% they jump on each kick), "
                + "life.wobble = 0..45 (degrees they turn with the level), life.flicker = 0..100 (% they dim with the hats), life.stagger = 0..100 (how out of step); "
                + "life.ripbass = -100..100, life.ripkick = -100..100 (Ripple: how hard the strokes push the ink floating in the canvas fluid with the bass and each kick; it swings back into the flow; below 0 pulls), "
                + "life.rippen = 0..100 (the pen ripples floating ink as it draws; 0 off), life.ripback = 0..100 (low drifts home, high snaps), life.riprings = 0..100 (0 honey, high water), "
                + "life.ripspread = 0..600 (px a second), life.ripstir = 0..100 (% of the push that stays in the fluid); "
                + "life.trail = 0|3..60 (Age colour: after this many newer strokes of this brush a stroke has reached its end colour, the Secondary it was drawn with), "
                + "life.agefade = 0..100 (% it fades by then), life.agepath = straight|wheel, life.ageclock = off|beat|bar (also ages a step each beat or bar); "
                + "life.split = 0..150 (Ghosts: px two coloured copies of each shape pull apart with the music; 0 off), life.snap = 0..100 (more on each snare), "
                + "life.turn = 0..100 (how fast their direction turns), life.fringe = 5..100 (% opacity), life.ghostpitch = on|off (colours follow the pitch; off: red and cyan); "
                + "life.wear = 0..32 (Wear: bars this brush's strokes last, crumbling and thinning, before they are gone; 0 off), "
                + "life.crumble = 0..100 (bite size), life.thin = 0..100 (edges wear in, lines thin), life.chip = 0..100 (more off on each kick); "
                + "pins = <setting>, <setting>... (up to 8 settings shown on the toolbar as Pin 1..8; they change the strokes drawn next); "
                + "toolbar.size|reaction|steps|angle|rows|gap|outline = n (toolbar values the brush brings); "
                + "variation = <Name> then [<Name>] <key> = <value> lines (a named variation: only what it changes from the base; switch with select_brush variation or the toolbar's Variation list); "
                + "Ln.width|count|gap|spacing|size|scatter|spin|opacity = n; wire = <setting> <- <source>, <straight|ease in|ease out|smooth|step|invert>, <from> .. <to>, <ink|live>[, decay <ms>] "
                + "(four wires per setting; the wire multiplies the setting by from..to as the source goes 0..1). Sources: Pressure, Speed, Tilt, Along, "
                + "Beat, Level, Bass, Kick, Snare, Hat, Highs, Bright, Change, Wave 1 beat, Wave 1 bar, Wave 4 bars, Wave 16 bars, Build, Drop, Breakdown, Age, Random, Noise, Kick random, Beat random, Snare random, Hat random, Bar random (a new random amount per mark on each hit). "
                + "Node brushes (marked (nodes) in list) are a graph instead of layers; get, save, use, picture and delete work the same. nodes: every node with its sockets, settings, limits and [default]. "
                + "Their text: nodebrush = 1; name = X; order = back|front|hand (left out: back, the first layer connected is at the back); node <id> <type> <x> <y>; set <id>.<setting> = <value>; "
                + "set <pin id>.name = X (what its slider is called) and .pin = 1..8 (its place); wire <id>.<out> -> <id>.<in or setting>; layers go to <brush id>.1, .2 and so on. "
                + "One pen and one brush node are always there. A signal goes into any number setting (its 0..1 multiplies the slider), a layer only into the brush, nothing may loop. "
                + "A mysvg node holds a drawing in svg lines (nodes explains them): keep them when you save a brush you changed. get answers a long drawing as one line, svg <id> kept N lines from <brush>: leave that line in and save puts the drawing back (full = true answers all of it). set <id>.preview = on opens a tiny picture above that node in the Lab (it draws nothing on the canvas). group g1 = Name with group g1.nodes = <id> <id>... folds nodes into one box in the Lab (it draws the same); group g1.front = >id.o id.width lists the outputs (>), sockets and settings on that box. Nodes are about 185 wide: place them about 235 apart, left to right. save answers with a line for each wire that can't be used and why; the rest still draws.",
                "{\"action\":{\"type\":\"string\",\"enum\":[\"list\",\"get\",\"save\",\"nodes\",\"convert\",\"delete\",\"picture\",\"use\",\"open\",\"edit\",\"wire\",\"unwire\",\"save_preset\"]},\"name\":{\"type\":\"string\"},"
                + "\"text\":{\"type\":\"string\",\"description\":\"Recipe text (save)\"},\"full\":{\"type\":\"boolean\",\"description\":\"get: long drawings whole too\"},\"key\":{\"type\":\"string\",\"description\":\"A slider of the edited brush (wire, unwire)\"},"
                + "\"source\":{\"type\":\"string\"},\"depth\":{\"type\":\"integer\",\"minimum\":-100,\"maximum\":100},"
                + "\"smooth\":{\"type\":\"integer\",\"minimum\":0,\"maximum\":100}}", "action");
        tool("list_menu", "List menu commands", true, false,
                "Every menu command in Kinseam's menu bar as a path like \"View/Background Image: Only on My Screen\", with whether it is on (for checkboxes) and enabled.",
                "{\"filter\":{\"type\":\"string\"}}");
        tool("run_menu", "Run a menu command", false, false,
                "Run a menu command by its path from list_menu (case doesn't matter). Commands that open a window or a file dialog "
                + "open it on screen for the person to finish.",
                "{\"path\":{\"type\":\"string\"}}", "path");
        tool("layout", "Panels and layouts", false, false,
                "Where Kinseam's panels are. list: each panel's place (left, right or window) and whether it is open, plus the layouts. "
                + "apply: put everything where a layout says (Perform, Build Brushes, Set Up). save: make a layout what is on screen now. "
                + "reset: the layouts as Kinseam ships them. move: put a panel (scenes, echoes, palette, clips, songs, player, spout, layers, effects) "
                + "in the left or right side of the window or its own window. hide_all: what the Tab key does (hide or bring back the "
                + "toolbars, menu bar and panels; the status stays).",
                "{\"action\":{\"type\":\"string\",\"enum\":[\"list\",\"apply\",\"save\",\"reset\",\"move\",\"hide_all\"]},"
                + "\"name\":{\"type\":\"string\",\"description\":\"A layout (apply, save)\"},\"panel\":{\"type\":\"string\"},"
                + "\"where\":{\"type\":\"string\",\"enum\":[\"left\",\"right\",\"window\"]}}", "action");
        tool("midi_mappings", "MIDI mappings", false, false,
                "list: every control mapped to a MIDI knob or pad. map: map a control key (from list_controls) to a CC or note; "
                + "brush:<name> is a pad that picks that brush of the brush list (one of Kinseam's, a Brush Lab example or the artist's), "
                + "variation:<brush>/<variation> one that picks a variation. unmap: remove a mapping.",
                "{\"action\":{\"type\":\"string\",\"enum\":[\"list\",\"map\",\"unmap\"]},\"key\":{\"type\":\"string\"},"
                + "\"cc\":{\"type\":\"integer\",\"minimum\":0,\"maximum\":127},\"note\":{\"type\":\"integer\",\"minimum\":0,\"maximum\":127},"
                + "\"channel\":{\"type\":\"integer\",\"minimum\":0,\"maximum\":16,\"description\":\"0 = any\"}}", "action");
        tool("modulation", "Modulation", false, false,
                "Let the music move a brush slider around its own setting (the slider's home). list: every modulated slider and the sources. "
                + "set: key (a slider from list_controls), source (Beat, Level, Bass, Kick, Snare, Hat, Highs, Bright, Change, or a tempo Wave), "
                + "depth -100..100 (% of the slider's range; negative pushes down), smooth 0..100 (0 instant, 100 about half a second). "
                + "remove: stop, the slider goes back to its home. Moves are not recorded into songs or presets.",
                "{\"action\":{\"type\":\"string\",\"enum\":[\"list\",\"set\",\"remove\"]},\"key\":{\"type\":\"string\"},"
                + "\"source\":{\"type\":\"string\"},\"depth\":{\"type\":\"integer\",\"minimum\":-100,\"maximum\":100},"
                + "\"smooth\":{\"type\":\"integer\",\"minimum\":0,\"maximum\":100}}", "action");
        tool("sets", "Sets", false, false,
                "A whole show in one .kset file in the Sets folder: every song, every scene, every clip, the Show List, the Brush Lab brushes with their stamps and textures, the MIDI map, modulation, brush presets, "
                + "Reactions, each brush's music settings, echo brushes and the scene/drop defaults. list: the sets. show: name - what a set "
                + "holds. save: name (overwrite true to replace). open: name (or a path), mode replace (default: the set's maps take the "
                + "place of the current ones) or add (keep the current ones, the set wins on clashes). Songs, scenes, clips and brushes are added either "
                + "way. Opening first saves the current setup in Sets/Backups, so it can be opened again to undo. Ask before opening a set "
                + "during a show.",
                "{\"action\":{\"type\":\"string\",\"enum\":[\"list\",\"show\",\"save\",\"open\"]},\"name\":{\"type\":\"string\"},"
                + "\"mode\":{\"type\":\"string\",\"enum\":[\"replace\",\"add\"]},\"overwrite\":{\"type\":\"boolean\"}}", "action");
        tool("echoes", "Echo brushes", false, false,
                "Up to two extra brushes draw every stroke too (one gesture: Circuit Trace + Glitter + Smoke Drift). "
                + "With no arguments, reports. on: true/false. slot 1 or 2 with brush (a brush name, or none), when (Live, 1/16, 1/8, "
                + "1/4 or 1/2 beat later, like a delay pedal), dx/dy (offset in pixels). An echo of the current brush is skipped.",
                "{\"on\":{\"type\":\"boolean\"},\"slot\":{\"type\":\"integer\",\"minimum\":1,\"maximum\":2},"
                + "\"brush\":{\"type\":\"string\"},\"when\":{\"type\":\"string\",\"enum\":[\"Live\",\"1/16\",\"1/8\",\"1/4\",\"1/2\"]},"
                + "\"dx\":{\"type\":\"integer\"},\"dy\":{\"type\":\"integer\"}}");
        tool("motion", "Motion", false, false,
                "Motion slowly moves everything already drawn. With no arguments, reports. on: true/false. "
                + "style: Together (the whole drawing turns and zooms - a tunnel or vortex), Each stroke (each turns and grows in place), "
                + "Scatter (strokes fly out from the centre), Whirlpool (strokes near the centre turn faster), "
                + "Tunnel (strokes fly out of the centre, speeding up as they come at you, and are deleted off the page; "
                + "zoom below zero pulls them back in until they vanish). Strokes a brush is still animating move too. "
                + "spin, zoom, drift_x, drift_y -100..100; music and kick 0..100 (how much the music and kicks speed it up); "
                + "breathe 0 (off), 1, 2, 4 or 8 bars (the zoom eases in and out with the tempo); centre: Middle, Last stroke or Pen; fog 0..100 (Tunnel: strokes near the centre are dim).",
                "{\"on\":{\"type\":\"boolean\"},\"style\":{\"type\":\"string\",\"enum\":[\"Together\",\"Each stroke\",\"Scatter\",\"Whirlpool\",\"Tunnel\"]},"
                + "\"spin\":{\"type\":\"integer\",\"minimum\":-100,\"maximum\":100},\"zoom\":{\"type\":\"integer\",\"minimum\":-100,\"maximum\":100},"
                + "\"drift_x\":{\"type\":\"integer\",\"minimum\":-100,\"maximum\":100},\"drift_y\":{\"type\":\"integer\",\"minimum\":-100,\"maximum\":100},"
                + "\"music\":{\"type\":\"integer\",\"minimum\":0,\"maximum\":100},\"kick\":{\"type\":\"integer\",\"minimum\":0,\"maximum\":100},"
                + "\"breathe\":{\"type\":\"integer\",\"enum\":[0,1,2,4,8]},"
                + "\"centre\":{\"type\":\"string\",\"enum\":[\"Middle\",\"Last stroke\",\"Pen\"]},"
                + "\"fog\":{\"type\":\"integer\",\"minimum\":0,\"maximum\":100}}");
        tool("puppet", "Puppet", false, false,
                "A puppet of SVG parts under the strokes: whatever is drawn on a part stays on it and moves with it, and the parts move to the music. "
                + "Parts hang on each other by Joints; signals run through nodes into the settings of Parts and Joints, as in the Brush Lab. "
                + "status (default): the parts and where they are. nodes: every node with its settings and wires. sample: name Moth, Dancer or Eel (add true: beside the one there). "
                + "clear: take the puppet away. draw_part: points [[x,y],...] as fractions of the canvas - a loop is a shape, an open line a limb - with an optional parent and name. "
                + "import: path of an SVG, added as parts (split false: all of it one part). open / save: a puppet file by path, or by name in the Puppets folder (open with neither: the last puppet). list: the saved ones. "
                + "add: type (signal, number, curve, fall, delay, math, joint), name. remove, rename (name): node. set: node, setting, value. "
                + "wire: from, to, input (a setting, or In, A, B, Parent, Joint). unwire: to, input. pivot: node, x, y (fractions). "
                + "audience: node, on - the audience sees its picture. strokes_stay: node, on - off: strokes on it go to its parent. "
                + "pen: mode brush, puppeteer (drag parts), draw (draw parts) or pivot. paint_on: node (a part alone, lying still in the artist's view), whole or background. "
                + "hide_layers, hold_still (while the pen is down): on. movement: value 0-200 %. surprise: a new dance for the same parts. "
                + "clear_part: node (or background) - only the strokes on that layer go. order: node (or background), to: front, forward, backward, back, or a place counted from the back (0) - what lies over what; joints stay. "
                + "flip: node, axis across or up, on - mirrored across its pivot, with what hangs on it. flutter: node, on - it and what shares its joint beat like wings, faster as the music gets more intense (the joint's Flutter and Flutter speed). symmetry: on - painting a part puts the reverse on the part on its other side. "
                + "other_side: node, to: auto, itself, none or a part. copy_across: node - its strokes get their reverse on the other side. make_other_side: node - a mirror image of it, strokes included. "
                + "press: name of a puppet button. play: name of a signal, value - hold it there by hand (no value: back to the music).",
                "{\"action\":{\"type\":\"string\",\"enum\":[\"status\",\"nodes\",\"sample\",\"clear\",\"draw_part\",\"import\",\"open\",\"save\",\"list\",\"add\","
                + "\"remove\",\"rename\",\"set\",\"wire\",\"unwire\",\"pivot\",\"audience\",\"strokes_stay\",\"pen\",\"paint_on\",\"hide_layers\",\"hold_still\","
                + "\"movement\",\"surprise\",\"press\",\"play\",\"clear_part\",\"order\",\"flip\",\"flutter\",\"symmetry\",\"other_side\",\"copy_across\",\"make_other_side\"]},\"name\":{\"type\":\"string\"},\"node\":{\"type\":\"string\"},\"type\":{\"type\":\"string\"},"
                + "\"setting\":{\"type\":\"string\"},\"value\":{\"type\":\"number\"},\"from\":{\"type\":\"string\"},\"to\":{\"type\":\"string\"},\"input\":{\"type\":\"string\"},"
                + "\"parent\":{\"type\":\"string\"},\"points\":{\"type\":\"array\",\"items\":{\"type\":\"array\",\"items\":{\"type\":\"number\"}}},"
                + "\"path\":{\"type\":\"string\"},\"split\":{\"type\":\"boolean\"},\"add\":{\"type\":\"boolean\"},\"overwrite\":{\"type\":\"boolean\"},"
                + "\"mode\":{\"type\":\"string\",\"enum\":[\"brush\",\"puppeteer\",\"draw\",\"pivot\"]},\"on\":{\"type\":\"boolean\"},\"axis\":{\"type\":\"string\",\"enum\":[\"across\",\"up\"]},"
                + "\"x\":{\"type\":\"number\"},\"y\":{\"type\":\"number\"}}");
        tool("scenes", "Scenes", false, false,
                "Whole looks (brush, affects, colours, their settings, Reactions, modulation, echoes and Motion) saved as files in the Scenes folder. "
                + "list: the scenes and what's happening. save: name - the look on screen now. go: name, optional bars (0 = at once; "
                + "otherwise sliders and colours glide over that many bars), switch_at (start, middle or end: when the brush, affects, "
                + "lists and toggles change), on_bar (wait for the next bar line, default true). stop: stop a morph. delete: name. "
                + "arm: name - go to that scene at once on the next drop the music makes (one shot; optional fast true = fire on the "
                + "first hard kick, about 40 ms, but a build that brings the kick back early can fool it; default sure = waits for "
                + "kick and bass, about a quarter of a bar). disarm. list also shows the song section (Full, Breakdown, Build, Drop).",
                "{\"action\":{\"type\":\"string\",\"enum\":[\"list\",\"save\",\"go\",\"stop\",\"delete\",\"arm\",\"disarm\"]},\"name\":{\"type\":\"string\"},"
                + "\"bars\":{\"type\":\"integer\",\"minimum\":0,\"maximum\":64},\"switch_at\":{\"type\":\"string\",\"enum\":[\"start\",\"middle\",\"end\"]},"
                + "\"on_bar\":{\"type\":\"boolean\"},\"fast\":{\"type\":\"boolean\"}}", "action");
        tool("clips", "Clips", false, false,
                "Clips are drawings recorded once and fired later: they draw again (smaller, faster or at once) with their brushes' own "
                + "animations, on top of the canvas, while drawing goes on. list: the clips and the ones playing. record: start "
                + "recording what is drawn. stop: name - stop and save (overwrite true to replace a clip of that name). fire: name, optional x and y (fractions of the canvas; "
                + "default the pen's spot), size (10-100 % of the recorded size), speed (1-16 times as drawn, or \"instant\"). "
                + "delete: name.",
                "{\"action\":{\"type\":\"string\",\"enum\":[\"list\",\"record\",\"stop\",\"fire\",\"delete\"]},\"name\":{\"type\":\"string\"},\"overwrite\":{\"type\":\"boolean\"},"
                + "\"x\":{\"type\":\"number\"},\"y\":{\"type\":\"number\"},\"size\":{\"type\":\"integer\",\"minimum\":10,\"maximum\":100},"
                + "\"speed\":{\"type\":[\"integer\",\"string\"],\"description\":\"1-16, or instant\"}}", "action");
        tool("player", "Player", false, false,
                "The Player plays recorded Songs for an audience, in an order the VJ arranges. list (default): the order (file, title, "
                + "length, skipped, MIDI pad), what is playing, what is next, the switches and the status. play: file - at once on an "
                + "empty canvas or with clear_between off, otherwise on the next bar line, cutting or fading the old picture out. next, "
                + "stop (the picture stays), clear (on the next bar). set: auto_play, clear_between, style (fade or cut), fade_bars "
                + "(1, 2 or 4), loop, skip with file (pass over it in auto-play). move: from, to (indexes in the order). show: open "
                + "(show true) or close the Player window.",
                "{\"action\":{\"type\":\"string\",\"enum\":[\"list\",\"play\",\"next\",\"stop\",\"clear\",\"set\",\"move\",\"show\"]},"
                + "\"file\":{\"type\":\"string\"},\"auto_play\":{\"type\":\"boolean\"},\"clear_between\":{\"type\":\"boolean\"},"
                + "\"style\":{\"type\":\"string\",\"enum\":[\"fade\",\"cut\"]},\"fade_bars\":{\"type\":\"integer\",\"enum\":[1,2,4]},"
                + "\"loop\":{\"type\":\"boolean\"},\"skip\":{\"type\":\"boolean\"},\"from\":{\"type\":\"integer\"},"
                + "\"to\":{\"type\":\"integer\"},\"show\":{\"type\":\"boolean\"}}");
        tool("performance", "Performance", false, false,
                "Frame rate, ms per frame, render scale, Spout sends, CPU cores, memory and garbage collection, the GPU renderer's state, "
                + "and the performance mode (Laptop / Standard / Beast). Give mode to change it. "
                + "longest_stroke (1-8, default 2) is how many times its built-in length a Brush Lab stroke may run before it stops drawing. "
                + "canvas_fluid and walls report the canvas fluid and the wall map (Flow, Walls: Shapes): built only when the shapes change. "
                + "shading: the graphics card's time for Metal, Glass and Travel strokes. "
                + "render_scale (0.4-1) sets the live frames' resolution until Auto resolution changes it again. "
                + "new_engine switches the new drawing engine on or off (it needs Draw with: Graphics card); with it on, strokes_drawn, "
                + "strokes_covered (hidden under solid ones, so left out) and strokes_that_fit at the frame rate cap are reported.",
                "{\"new_engine\":{\"type\":\"boolean\"},\"mode\":{\"type\":\"string\",\"enum\":[\"Laptop\",\"Standard\",\"Beast\"]},"
                + "\"longest_stroke\":{\"type\":\"integer\",\"minimum\":1,\"maximum\":8},"
                + "\"render_scale\":{\"type\":\"number\",\"minimum\":0.4,\"maximum\":1}}");
        tool("show_list", "Show List", false, false,
                "The show's brushes, variations and presets in order; the artist steps through them with Page Down / Page Up, MIDI pads or a pedal. "
                + "action: list (default), add (brush, with variation or preset), remove / go (number), move (number, to), clear, next, previous. "
                + "Returns the list with each one's state: waiting (its test stroke is still to come), ready, missing or broken.",
                "{\"action\":{\"type\":\"string\",\"enum\":[\"list\",\"add\",\"remove\",\"move\",\"clear\",\"go\",\"next\",\"previous\"]},"
                + "\"brush\":{\"type\":\"string\"},\"variation\":{\"type\":\"string\"},\"preset\":{\"type\":\"string\"},"
                + "\"number\":{\"type\":\"integer\",\"minimum\":1},\"to\":{\"type\":\"integer\",\"minimum\":1}}");
        tool("read_log", "Read Kinseam's logs", true, false,
                "The end of a Kinseam log file: log (kinseam-log.txt), errors (kinseam-err.txt), perf (kinseam-perf.txt, the frame report) or input (kinseam-input.txt: whether pen, mouse and key presses got through, when Kinseam stopped answering). "
                + "show is the newest show's Show Log: what happened when, the artist's marks, and the names of its pictures (in the same folder). "
                + "selftest runs the Kinseam Self-Test now and returns its report (graphics card, Spout/Syphon, NDI, music input, MIDI, recent errors).",
                "{\"which\":{\"type\":\"string\",\"enum\":[\"log\",\"errors\",\"perf\",\"input\",\"show\",\"selftest\"]},\"lines\":{\"type\":\"integer\",\"minimum\":1,\"maximum\":2000}}");
        tool("show_panel", "Show or hide a panel", false, false,
                "Open or close a Kinseam panel or puck: brushes (Preview, Stroke, Properties on the right), brush_list (the brush list on the left, with presets; returns its rows), audio, effects, songs, player, clips, spout, layers (Visual Performance), midi, preferences, shortcuts, brush_puck, color_puck.",
                "{\"panel\":{\"type\":\"string\",\"enum\":[\"brushes\",\"brush_list\",\"audio\",\"effects\",\"songs\",\"player\",\"clips\",\"spout\",\"layers\",\"midi\",\"preferences\",\"shortcuts\",\"brush_puck\",\"color_puck\"]},"
                + "\"show\":{\"type\":\"boolean\",\"description\":\"Default true\"},"
                + "\"inside\":{\"type\":\"boolean\",\"description\":\"brushes, brush_list, audio: true = sit inside the main window's edge (left for brush_list/audio, right for brushes), false = a window of its own. 'place' in the result says where it is.\"}}", "panel");
        tool("canvas_size", "Canvas size", false, false,
                "Set a fixed canvas size in pixels (e.g. 1920x1080), or fit = true to fill the window. With no arguments, reports the size.",
                "{\"width\":{\"type\":\"integer\",\"minimum\":64,\"maximum\":8192},\"height\":{\"type\":\"integer\",\"minimum\":64,\"maximum\":8192},\"fit\":{\"type\":\"boolean\"}}");
        tool("background_image", "Background image", false, false,
                "Load an image file as the background (for tracing), show or hide it, or keep it on this screen only (not sent to Spout).",
                "{\"path\":{\"type\":\"string\"},\"show\":{\"type\":\"boolean\"},\"only_on_my_screen\":{\"type\":\"boolean\"}}");
    }

    public static List<Object> all() {
        return TOOLS;
    }
}
