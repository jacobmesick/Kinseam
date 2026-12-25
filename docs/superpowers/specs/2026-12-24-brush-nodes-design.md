# Brush nodes: build a brush by connecting pieces

The mockup beside this file (`2026-12-24-brush-nodes-mockup.html`, open it in a browser) is the
reference for how the editor looks and behaves. Its drawing code is throwaway. Where this text and
the mockup differ, this text wins.

## Why

Brush Lab today is one path, up to four layers and single wires, shown as lists. Jacob wants to build
brushes the way Resolume Wire and Blender's geometry nodes work: every piece of Brush Lab is a node,
signals are shared and combined, and marks can grow out of other marks. The aim is new kinds of
brush, not a prettier view of the old ones. The starting point for the editor's checklist was the
write-up at github.com/storytold/photocraft/issues/2296.

It works if:

- Night Vine (stars on the tips of grown branches, one kick driving two settings) can be built from
  an empty canvas without a manual.
- A node brush plays a show as smoothly as a list brush that draws the same thing.
- No existing brush draws differently.

## Decided with Jacob

- **Layers cannot loop.** Marks can feed marks inside a branch; a Layer plugs only into the Brush,
  the one end node, and nothing comes out of the Brush.
- **Open by default.** A connection is refused only if it would break something. Every setting has a
  socket. A refused connection says why, beside the pointer, while dragging and after letting go.
- **Node browser on the left**, grouped by connection type and then by what a node does, with search
  and drag and drop. Dropping on a wire slots the node into it.
- **Pin to properties** is a node a signal or a colour passes through. Its wires are pink. The first
  four pins show; the rest are under More pins.
- **Colour is a connection type** with its own nodes, and a colour can be pinned.
- **My SVG** is a node.
- **Previews** are off by default; right-click a node to show a tiny one above it.
- **Right-click menu** for Delete, not an x on the node. The Brush and the last Pen path stay.
- **Layer order** on the Brush: First at back, First in front (both in the order connected), By hand.
  The end node is right as mocked up; do not redesign it.
- **Music comes from Kinseam's own input, hit detection and tempo.** The editor has no player.
- Vector only. Every mark is a shape, so SVG export stays true.

## Approaches considered

- **A. A node picture of today's brushes.** Quick, but makes no new brushes.
- **B. Shared signals and a separate path per layer.** Most of the gain; layers still can't build on
  each other.
- **C. Full geometry: paths, points and marks flow between nodes** (chosen, with the one-end-node rule
  that keeps it free of loops).

For building C:

1. **A graph inside today's brush engine** (chosen). `AlcRecipe` gains an optional graph. The Brush
   Lab module keeps owning strokes, frame budget, Undo, Keep, Hush and export; only the step that
   turns points into shapes is new for a graph brush. List brushes never enter the new code.
2. A second brush module. Cleaner to read, but it would need its own copy of the stroke lifetime,
   pacing, ghosts, walls and pins, and they would drift apart.
3. Turn every list brush into a graph and delete the old engine. One engine in the end, but every
   brush Jacob performs with would change engine at once. Not worth the risk.

## The two kinds of brush

- **List brushes** keep the sliders and today's engine, untouched.
- **Node brushes** open in the node canvas. Their quick controls are the pins.
- **Convert to Nodes** on a list brush makes a node *copy*; the original stays. There is no way back
  to a list, and the button says so. A brush with a part that has no node yet can't be converted, and
  the message names the part.
- A new brush asks: Sliders or Nodes. Both kinds sit in the same brush list; node brushes have a
  small mark.

## Connections

| Type | Carries | Socket |
|---|---|---|
| Signal | one number, usually 0 to 1 | gold circle |
| Path | lines: points with pressure, speed, tilt and place along | blue square |
| Points | places: position, angle, pressure, place along, own id | green diamond |
| Marks | vector shapes, each remembering the point it came from | orange triangle |
| Colour | a colour that can differ per mark | violet drop |
| Layer | painted marks | white hexagon |

Shape as well as colour tells them apart.

**Settings.** Setting = slider x signal, the rule today's wires use. A list setting steps through its
choices. A colour swatch is replaced by the wire. Results are kept within the setting's limits.

**Joining two types.** If one or two nodes can stand between, they are added in one undo step:
path to points: Points along; path to marks: Ribbon; points to marks: Stamps; marks to layer: Layer;
signal to colour: Gradient; colour to signal: Read colour. A Layer's Colour also takes a signal
directly, blending its two swatches.

**Refused**, with these reasons: a loop; a layer into anything but the Brush; two outputs or two
inputs; types nothing can join; a ninth pin. The drag shows it early: sockets that fit grow, others
fade. A refused move puts the wire back.

One input takes one wire and a new wire replaces it, except on the Brush, where nothing is replaced.
An output feeds any number.

All of this lives in one class with no window code, `AlcGraphRules`, used by the editor, the file
reader and Claude's `brush_lab` tool, so all three refuse the same things in the same words.

## Nodes

Stage is when it arrives (see Building it).

| Group | Nodes | Stage |
|---|---|---|
| Signals, pen | Pressure, Speed, Tilt, Along | 1 |
| Signals, music | Kick, Snare, Hats, Beat and every other source the wire list has today (`AlcLab.sources()`), Build, Drop, Breakdown | 1 |
| Signals, time and chance | Age, Random, Noise, Kick / Beat / Snare / Hat / Bar random | 1 |
| Signals, change | Curve, Math, Number, Fall (how slowly a hit fades: today's Decay) | 1 |
| Properties | Pin to properties (signal), Pin a colour | 1 |
| Paths, start and bend | Pen path; Smooth, Jitter, Wave, Taper; Grid, Scrawl, Scope, Comb, Glitch, Slice | 1 |
| Paths, copies | Mirror, Rows, Turn | 1 |
| Paths, grow | Grow (Branches and Tips) | 1 still; growing in 3 |
| Points | Points along, Points in an area, Scatter | 1 |
| Marks | Ribbon, Lines, Dots, Stamps (built-in stamps and nibs), Shape | 1 |
| Marks | My SVG | 2 |
| Marks | Cells, Contours, Particles | 3 |
| Colours | Colour, My colour, Palette, Alternate, Gradient, Spectrum, Mix colours, Adjust colour, Read colour | 1 |
| Layer | Layer (colour, opacity) | 1 |
| Layer | Metal, Glass, Oil and texture, as settings of Layer | 3 |
| Flow | Turbulence, Whirlpool, Rise, Canvas fluid, Driftwood, Flag | 3 |
| Whole brush | Over time (Keep, Dissolve, Trail, Swell, Wear and the rest) | 3 |
| End | Brush (layer order) | 1 |

- **Shapers become separate nodes**, so their order is the order you wire them.
- **Flow and Over time belong to the whole stroke** in the engine. In stage 3 they are sections on the
  Brush node, each setting with a socket, not nodes in a branch. This is the one place the graph is
  less free than it looks: two branches can't flow differently.
- **My colour** is the Primary or Secondary as the stroke starts, like today.
- **Browser entries** for later stages are left out until they work. No "planned" items in the app.

### Music sources: live or as drawn

Each music, time and chance source has a **When** setting: *Live* (moves with the music after the pen
lifts, the default) or *As drawn* (keeps the value from when that point was drawn). These are today's
Live and Ink. The node's header shows it.

### Pins

- **Signal pin:** the slider multiplies what passes, 0 to 200%; 100% is straight through. With no
  input it is a plain slider for the setting it feeds.
- **Colour pin:** a swatch and a Take over slider. 0% is straight through. Picking a swatch while at
  0% sets it to 100%, so a pick always shows. With no input, the swatch is the colour.
- Named after what it feeds until renamed. Eight in all, signal and colour together; four on the
  toolbar, More pins for the rest, all on the Dashboard.
- MIDI Learn, presets and Songs hold on to the pin's slider by its place (Pin 1 to 8), as now, so
  rewiring behind a pin keeps the controller mapping. Pins keep their place when another is deleted;
  a new pin takes the lowest free one.
- **Affects** (new, on each pin): *All strokes*, the default, moves strokes already on the canvas, as
  in the mockup; *New strokes* changes only what you draw next, which is how today's pins work. Pins
  made by Convert to Nodes are set to *New strokes*, so a converted brush behaves as before.

### My SVG

- Choose a file, or drop one on the node or the canvas.
- Reads paths and basic shapes with their fills, outlines, simple style rules and transforms.
  `AlcSvg` does the outlines today and ignores colour, so it is extended, not replaced. It must also
  read arcs whose flags are run together (`a5 5 0 0110 0`), which many exporters write.
- Text, pictures, linked shapes and clipping are left out, and the message says so. A gradient fill
  takes the Layer's colour. Scripts, links and outside files are never followed.
- Limits: 2 MB, 600 shapes, 20,000 path commands. A file with nothing usable is refused with a reason.
- Settings: Size, Turn, Angle (follow the line / upright), Colours (file / Layer).
- **The drawing is saved inside the brush file**, as cleaned-up shapes, so a shared brush is complete.

## Evaluation

New classes in `org.alchemy.core`, none of them touching Swing:

- `AlcGraph`: nodes, settings, wires, layer order; copy, equality, read and write.
- `AlcNodes`: the catalogue. One entry per node: id, name, group, tip, sockets, settings with limits.
  The browser, the editor, the checks and the MCP help are all made from it. Setting names, limits
  and tips come from `AlcRecipe.range(...)` where the setting already exists: no second registry.
- `AlcGraphRules`: the connection rules and messages above.
- `AlcGraphLayout`: turns a stroke and a graph into shapes. Uses the geometry already in `AlcLab`,
  `AlcPathShape`, `AlcCopies`, `AlcGrow` and friends.

**How often each node runs** is worked out from the graph, not chosen by the user:

| Changes with | Worked out |
|---|---|
| nothing (Number, a colour) | once |
| the stroke (pen path, As drawn sources) | when the stroke changes; kept after the pen lifts |
| the frame (Live sources, a moving pin) | each time the stroke is laid out |

A node's result is kept until something it depends on changes, so a kick that only drives star size
does not regrow the branches. A stroke whose live inputs did not change is not laid out at all, as
today (`liveKs`, `changed`).

**One value per stroke.** A setting that applies to a whole line, such as Copies, reads its signal at
the middle of the stroke. If a live signal drives a setting that changes how many things there are
(Copies, Apart, How many), the value moves only on a hit or in steps, never every frame, so shapes
don't flicker in and out.

**Same random every time.** Marks take their chance from the stroke's seed, the node's id and the
mark's place, so Undo, export and replay draw the same thing.

**Colour in steps.** Marks are gathered into one shape per colour step per layer, using the toolbar's
Steps, as list brushes do. Smooth colour along a ribbon is many small pieces, so Steps is the choice
between smooth and light. File-coloured SVG marks keep one shape per file shape and stay in front of
or behind each other as in the file.

**Limits.** These stop a graph from stalling a show:

| What | Limit |
|---|---|
| nodes / layers in a brush | 200 / 16 |
| lines out of one node | 400 (Grow: today's 2,000 pieces) |
| points or marks out of one node | 1,500 (today's `MAX_MARKS`) |
| SVG shapes per stroke | 3,000 |

A node that hits its limit shows a small "trimmed" sign with the number. It is never silent. The
frame budget and pacing that list brushes have apply unchanged.

**Cost.** The brush cost strip and list dots cover node brushes. Each node also shows its share when
it is over a tenth of the brush. A heavy brush warns; it is not refused.

**Bad numbers.** Any result that isn't a finite number is replaced by the setting's default before it
is used. A node that fails draws nothing, shows a red edge and its reason, and the rest of the brush
goes on drawing.

## Files

- Node brushes are text files in the Brushes folder ending **`.nodebrush`**. A separate ending,
  because today's Kinseam skips lines it doesn't know: it would open a node brush as a plain ribbon
  and could save over it. Older versions simply don't list the new files.
- One line each: `node <id> <type> <x> <y>`, `set <id>.<setting> = <value>`, `wire <id>.<out> ->
  <id>.<in>`, in the order connected; `svg <id> ...` for drawings; whole-brush settings use the
  names they have today.
- Reading never throws. A node type this version doesn't know is kept, shown grey as "From a newer
  Kinseam", draws nothing, and is written back unchanged. A wire that breaks a rule is kept, shown
  red with its reason, and not used.
- Names are shared with list brushes: saving asks before replacing either kind.
- Variations work as now: each stores only the settings it changes, as `<id>.<setting>`. Wiring is the
  same in every variation.

## The editor

In the Brush Lab window, replacing the sliders when the brush is a node brush. Browser left, canvas
middle, test stroke and Properties right, status line below. Kinseam's theme.

- **Canvas:** drag to pan, wheel to zoom, Fit. Drag from an output to an input or back. Letting go in
  empty space, or a double-click, opens a search of nodes that fit.
- **Select** one node, or several with Shift-click or a Shift-drag box; move, duplicate, delete and
  copy/paste them together, between brushes too.
- **Right-click:** a node: Show preview, Rename (pins), Choose SVG file, Duplicate, Delete. A wire:
  Pin to properties, Disconnect. The canvas: Add node, Fit, Show or hide all previews. Delete is
  greyed out with its reason on protected nodes.
- **Deleting a node** joins its wire back up when both ends match.
- **Undo and redo** in the editor, 80 steps, apart from the canvas's own Undo.
- **Sliders** as elsewhere in the Lab: type a number, right-click for default, MIDI Learn on pins.
- **Signals show their level**, and their wires brighten with it. Colour nodes show a strip.
- **Previews** show the brush up to that node. Open previews push nodes below them down on screen
  only; closing them puts everything back. Which are open is saved with the brush.
- **Test stroke:** the same evaluation as painting, never on the canvas or in Undo. Draw your own on
  it. A stroke you draw on the real canvas uses the brush as it is now, saved or not, like today.
- **Keyboard:** arrows move the selected node, Delete deletes, Tab goes through nodes, the menu key
  opens the menu. Every socket and setting has a spoken name.
- **During a show:** with the Lab closed, meters, strips and previews do no work at all. Open, they
  run at 15 a second and give way first when a frame runs long.
- **Stage Lock** treats the node editor as it treats the Lab today. Pins keep working while locked.

New classes: `AlcNodeCanvas` (drawing and dragging), `AlcNodeBrowser`, `AlcNodePreview`. The window
class only hosts them; it is large enough already.

**Claude's tools:** `brush_lab` list, get, save, use, picture and delete accept node brushes; `save`
returns every rule that was broken, by node and reason. A new `nodes` action lists the catalogue.

## Converting a list brush

Path settings and shapers become a chain shared by all layers; each layer becomes a marks node and a
Layer; each wire becomes its source, a Curve holding its shape and From/To, and a Fall if it has
decay; several wires on one setting are multiplied with Math; pins become pin nodes. The Random
nodes carry the seed name the old wire used, so chance falls the same way.

Convert is checked by drawing: for every built-in brush that can be converted, the copy's shapes must
match the original's to within 0.05 px and 1 colour level, at pen-up and at set moments in a recorded
piece of music.

## Building it

Each stage is a plan and an installer of its own, and is useful alone.

1. **Engine and editor.** Graph, rules, file, evaluation, the stage 1 nodes, canvas, browser,
   right-click menu, undo, pins, colour, layer order, test stroke, cost, `brush_lab` support. Four
   node brushes to start from: Night Vine, Kick Mirror, Colour Play, Pressure Drives Everything.
2. **Comfort and artwork.** Previews, My SVG, multi-select with copy/paste, variations, Convert to
   Nodes for brushes made of stage 1 parts, manual chapter.
3. **The living parts.** Growing Grow, Cells, Contours, Particles, Flow, Over time, shading and
   texture; Convert to Nodes for every brush.

Stage 1 is the largest. Its first step is an evaluation trial without a window: Night Vine from a
text file, timed against a list brush with the same number of shapes. If it is over 1.3 times the
cost, stop and rethink before building the editor.

## Checks

- Every signal into every setting, every pair of types, and every node on its own: draws, no bad
  numbers, or is refused with a reason (the mockup's tests do this and carry over).
- Loops, limits, unknown nodes, broken files and hostile SVGs.
- List brushes: shapes identical before and after this work, for every built-in brush.
- Export: a node brush's SVG has no embedded pictures.
- A live test in the suite that builds Night Vine by dragging, saves it, restarts and draws with it.
- Time per frame with 40 Night Vine strokes and music, Lab open and closed, on Tron.

## Not in this design

Groups (many nodes folded into one), a node that writes code or takes formulas, pixel effects such as
soft edges or picture brushes, different Flow per branch, turning a node brush back into sliders, an
SVG's lines as a path to follow. Groups are the likeliest next request; the file format leaves room.

## Calls made while writing, for Jacob to check

1. Pins affect all strokes by default, with a New strokes option. (Jacob, 2026-12-24: yes.)
2. Convert makes a copy and never changes the original.
3. Flow and Over time sit on the Brush node, for the whole brush.
4. Settings that change how many things there are step on hits instead of moving every frame.
5. Node brushes have their own file ending, so older Kinseam versions can't damage them.
6. Three installers, in the order above.
7. A node brush may cost up to 1.3 times a list brush drawing the same thing; past that, rethink
   before building the editor.

## Left to the builder

Class internals, how results are kept between frames, exact metrics and spacing, and menu wording not
quoted here.
