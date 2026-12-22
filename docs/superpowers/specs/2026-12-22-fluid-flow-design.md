# Fluid Flow for the Brush Lab: design

Date: 2026-12-22. Status: awaiting Jacob's approval.

## Intent

Jacob draws live, audio-reactive vector art for DJ streams. He wants brushes whose marks move
like ink in water or smoke in air, and, more broadly, a standing rule: **every brush technique
we learn becomes a Brush Lab option**, so artists build their own brushes from a list of
options instead of waiting for a hand-made brush.

He also wants to know which fluid controls are cheap and which are dear over a whole show.
Brush Cost already measures brushes, so it has to measure each Flow control and suggest the
cheapest fix.

## The standing rule (applies to every future technique)

Each technique arrives in the Brush Lab as:

1. options an artist can pick and settings they can tweak, each with a "+ wire" to the pen,
   the music, time or chance, like every other Lab setting;
2. a Brush Cost reading per control, with the cheapest fix in plain words;
3. a few example brushes made **only** from those options (no hidden code), so artists can
   open them and learn from them;
4. MCP access through the existing `brush_lab` tool, and a line in the manual.

## Goals

- A **Flow** section in the Brush Lab that moves the points of a stroke over time.
- Two kinds of flow, as agreed:
  - **per stroke**: each stroke carries its own flow (Turbulence, Whirlpool, Rise);
  - **canvas fluid**: one fluid shared by the whole canvas, which your pen stirs and every
    Canvas-fluid stroke floats in, so strokes already drawn swirl in the wake of new ones.
- **Walls** (Jacob's idea): the canvas edge, and shapes already on the canvas, can be walls.
  A filled shape is a solid obstacle; an outline is a wall line, so a drawn box is a
  **container**: draw a box, pour fluid in, and watch it slosh and bounce off the walls with
  the music as the force. Fluid drawn next to a shape flows around it.
- Music can drive it: every Flow setting is wireable, and the canvas fluid can be gusted by
  the music.
- **Flow time and Ease out** (asked for by Jacob: "run for a specified time and then stop its
  flow smoothly"): a stroke flows at full strength for *Flow time* seconds, then slows to a
  stop over *Ease out* seconds. A stopped stroke is no longer laid out and is cached like any
  still stroke. This is the main cost control.
- Pure vector output: flow moves vector points. Saved SVG/PDF, Spout and video stay vector.
- Same result live, in Replay and in Render Video (runs on Kinseam's clock, fixed steps).

## Non-goals

- No raster smoke or density fields (the books' usual look). Output stays "strictly SVG".
- Walls are still shapes only in this version: a shape that is itself moving (flowing, or
  moved by Live wires) is not a wall, and walls don't push the fluid when they move (Bridson
  ch. 15, coupling, is a later idea).
- No 3D, no liquid surfaces (Bridson's water, level sets, oceans), no fire.
- Fills (Loop and Tap regions) don't flow in this version; their outline stroke does.
- A saved .kcanvas keeps where each stroke is at save time; flow does not resume on open.

## Anti-goals (would make it a failure even if it works)

- A canvas that gets slower and slower: flowing strokes that never settle by default.
- Strokes that drift off and vanish without the artist choosing it.
- A replay or rendered video that doesn't match what the audience saw.
- Controls that are physics words with no visible meaning ("viscosity", "divergence").

## Where the techniques come from

| Option | Source | What it does |
|---|---|---|
| Turbulence | Bridson, *Fluid Simulation for Computer Graphics*, 11.3 Procedural Turbulence | Swirling made from the curl of a noise field: no simulation, marks swirl without clumping (the field is divergence-free) |
| Whirlpool | Bridson, ch. 14 Vortex Methods (2D vortex blob, Biot-Savart) | A spinning eddy centred on the stroke |
| Rise | Bridson, ch. 6 Smoke (buoyancy) | Marks lift like smoke, with a little turbulence so they waver |
| Canvas fluid | Stam, *The Art of Fluid Animation*, ch. 8 A Simple Fluid Solver (stable fluids: add force, diffuse, advect, project) | A shared fluid on a coarse grid that the pen stirs |
| Curl | Bridson, 11.2 Vorticity Confinement | Puts back the small curls a coarse grid smooths away |
| Canvas edge as a wall | Stam, ch. 8, the solver's boundary step (`set_bnd`) | The fluid can't flow out of the canvas: it turns along the edge |
| Shapes as walls | Bridson, ch. 5 Making Fluids Incompressible (solid wall boundaries, 5.5 curved boundaries) and ch. 4 Level Set Geometry (signed distance) | No flow through a wall; a point that reaches a wall slides along it or bounces off it |

## Approaches considered

1. **Move the stroke's points (chosen).** Flow displaces the stroke's path points after the
   Path settings (smooth, jitter, wave) and before the layers lay their marks. Everything
   the Lab already does (marks, colours, gradients, textures, wires) keeps working on a
   moving path. Output stays vector. Cost grows with the stroke's points, which the Lab
   already caps (`MAX_POINTS` 4000 per stroke, 30,000 marks per frame).
2. **Move each mark separately.** Dots and stamps would drift independently, which looks
   lovelier for dots but breaks ribbons and lines (which are one path) and multiplies the
   cost by marks instead of points. Rejected for this version; per-layer **Follow** (below)
   gives most of the look.
3. **Raster density field like the books.** Rejected: not vector.

Kinds of fluid: Jacob chose **both** per-stroke flow and the shared canvas fluid.

## What the artist sees

### Brush Lab window

A **Flow** entry in the left list, under Path:

```
Path
Flow: Turbulence
Layer 1: ribbon, Primary
Layer 2: dots, Gradient
```

Selecting it shows:

```
Flow
  Source       [ Turbulence v ]     Off / Turbulence / Whirlpool / Rise / Canvas fluid
  Strength     ----o------   60    + wire
  Swirl size   ------o----  120    + wire      (Turbulence, Whirlpool, Rise)
  Detail       --o--------    2    + wire      (Turbulence, Rise)
  Change       ---o-------   30    + wire      (how fast the swirls themselves change)
  Curl         ----o------   40    + wire      (Canvas fluid)
  Thickness    --o--------   20    + wire      (Canvas fluid: thin like smoke .. thick like honey;
                                                per stroke: how quickly a gust dies away)
  Stir         -----o-----  100    + wire      (Canvas fluid: how hard your pen pushes the fluid)
  Flow time    -----o-----   3 s   + wire      (full strength for this long; right end: Never)
  Ease out     ---o-------   2 s   + wire      (then slows to a stop over this long; 0 = stops dead)
  Walls        [ Canvas edge v ]    Off / Canvas edge / Shapes / Edge and shapes
  Bounce       ---o-------   30    + wire      (0: slides along walls; 100: bounces straight back)
```

Only the settings that apply to the chosen Source are shown. Every one has a "+ wire".

Each layer gets one new setting, **Follow** (0-100%, default 100), so a ribbon can stay put
while its dots drift, or the reverse.

### Settings menu

**Settings > Canvas Fluid**: *Coarse / Medium / Fine* (cells across the canvas: 48 / 96 /
160; default Medium). One shared grid, so it's an app setting, not a brush setting.

### Music

- Every Flow setting is wireable (for example *Strength <- Bass, Live*).
- A Canvas-fluid brush with a Live wire on **Strength** gusts the whole fluid on the beat.

## Behaviour rules

- **Time.** Flow advances in fixed steps of 1/120 s on Kinseam's clock (`AlcTime`), however
  fast frames come, so the same stroke flows the same way live, in Replay and in Render
  Video.
- **Per-stroke flow** is worked out from the stroke's own seed, its points and the time since
  the pen lifted. The velocity at a point is:
  - Turbulence: the curl of fractal noise (`Detail` octaves), at `Swirl size` scale, the
    noise drifting at `Change`;
  - Whirlpool: a 2D vortex blob centred on the stroke's middle, radius `Swirl size`;
  - Rise: up at `Strength`, plus a low-detail turbulence wobble.
  Points are moved by that velocity (midpoint steps), scaled by the settle ease.
- **Canvas fluid** (`AlcFluid`, one per canvas): Stam's stable fluids on the grid, each step:
  add the pen's push and any music gust, add vorticity confinement (`Curl`), diffuse
  (`Thickness`), advect, project (make it divergence-free), with a small fixed number of
  solver passes. It only runs while something is in it: no Canvas-fluid strokes means no
  cost. Strokes read the velocity at each point (bilinear) and move with it.
- **The pen stirs** the canvas fluid while drawing with a Canvas-fluid brush; other brushes
  don't stir it.
- **Flow time T, Ease out E.** From the moment the pen lifts, a stroke flows at full strength
  for T seconds, then its speed eases from full to zero over E seconds (smooth step, so there's
  no jolt at either end), then it stops for good: the stroke is no longer laid out each frame
  and is cached. *Never* (Flow time at its right end) keeps it flowing for as long as it's on
  the canvas, and Ease out is then unused. Both are wireable: wired to a pen source they're
  set per stroke when it's drawn (a hard press could flow longer); a Live music wire on them
  is ignored (a stroke's timing is fixed when the pen lifts, so it always stops).
- **The canvas fluid calms too.** The shared fluid's own motion fades once nothing stirs it,
  over the longest Flow time + Ease out among the Canvas-fluid strokes still flowing (a
  smooth fade, as for strokes), and the solver stops stepping when it's still. Stirring or a
  music gust wakes it again.
- **While drawing**, the stroke being drawn doesn't flow (the line follows your pen); flow
  starts when the pen lifts.
- **Staying on the canvas.** A point can't flow further than 1.5 x `Swirl size` from where it
  was drawn (soft limit), so strokes swirl but don't wander away.
- Steady Hand, Shift lines, Fill, Undo and Clear all keep working as they do now.

### Walls

- **Which shapes are walls.** With *Shapes* (or *Edge and shapes*), every still shape on the
  canvas: any brush, any layer. A filled shape (solid fill, or a Fill region) is solid; a
  shape drawn as an outline is a wall line, so its inside is open: a container. A shape that
  is flowing or moved by Live wires is not a wall.
- **The wall map** (`AlcWalls`, one per canvas): the walls drawn into a coarse grid at the
  canvas-fluid resolution (Coarse / Medium / Fine), plus each cell's distance to the nearest
  wall and the direction out of it (Bridson ch. 4). Outlines are thickened to at least one
  cell so they can't leak. It is rebuilt only when shapes are added, removed or stop moving,
  never every frame.
- **Canvas fluid** treats wall cells as solid: no flow into or out of them (Bridson ch. 5),
  so it pools in a box, swirls round an obstacle, and a music gust inside a box sloshes back
  off the walls. With *Canvas edge*, the canvas border is a wall (Stam's boundary step).
- **Per-stroke flow** (Turbulence, Whirlpool, Rise) uses the same wall map: a point that
  would step into a wall is put back on the near side, and its motion is split into "along
  the wall" (kept) and "into the wall" (turned round by *Bounce*: 0 slides along the wall,
  100 bounces straight back).
- **Steps are small** near walls (a point never moves more than half a cell per step), so
  nothing tunnels through a thin wall.
- **A stroke drawn on top of a wall** isn't trapped by it: a point that starts inside a wall
  moves freely until it has left that wall, and only then does the wall hold it.
- **Gaps leak.** A hand-drawn box with a gap lets fluid out through the gap. That's
  deliberate (it's what a real box does) and fun; closing the box closes the leak.
- **With walls, the wander limit is off** inside a container (the walls are the limit); it
  still applies to open strokes so they don't drift away.

## Brush Cost

The probe already watches whether a stroke keeps moving and for how long. Flow adds these
causes to the Lab's Weight strip and `brush_cost`, each with its cheapest fix:

| Control | Cost behaviour | Fix suggested |
|---|---|---|
| Flow time: Never | every flowing stroke is laid out every frame for ever | "Flow time 3 s: stops costing after 3 s + Ease out" |
| Flow time T + Ease out E | costs only for T + E seconds, then cached | "Ease out 4 s -> 1 s" if the tail is most of the cost |
| Detail | per point, per frame, grows with octaves (1 to 4) | "Detail 3 -> 1" with the measured saving |
| Source: Turbulence / Rise / Whirlpool | per point, per frame | Whirlpool is cheapest, then Rise, then Turbulence |
| Walls: Shapes | a rebuild of the wall map when the canvas changes (not per frame), plus a cheap check per point | "Walls: Canvas edge" if rebuilds are dear on a very busy canvas |
| Canvas fluid (shared) | one grid cost per frame for the whole canvas, while any Canvas-fluid stroke flows, plus a cheap lookup per point | "Canvas Fluid: Coarse" if the grid is the dear part |
| Points | everything above scales with the stroke's points | (existing advice on long strokes) |

`brush_cost live` reports the canvas fluid as its own line ("canvas fluid: X ms a frame"),
and the wall map ("walls: X ms when the canvas changes"), because they're shared and not any
one brush's.

## Example brushes (made only from Lab options)

| Brush | Recipe in words |
|---|---|
| Ink in Water | Canvas fluid, Thickness 30, Curl 50, Flow time 4 s, Ease out 3 s; ribbon layer with taper, gradient along |
| Smoke Ribbon | Rise, Strength 40, Detail 2, Flow time 5 s, Ease out 4 s; thin outline ribbon, see-through, Follow 100% |
| Whirl Dots | Whirlpool, Swirl size 90, Flow time 3 s, Ease out 2 s; dots layer Follow 100% and a still line layer Follow 0% |
| Wisp | Turbulence, Detail 3, Strength wired to Bass (Live), Flow time Never; thin lines layer |

| Bottled Storm | Canvas fluid, Walls: Edge and shapes, Bounce 60, Strength wired to Bass (Live), Flow time Never; dots and a thin ribbon. Draw a box (an outline with any brush), then draw this inside it |

Wisp is deliberately the dear one (Flow time "Never"), so Brush Cost has a real example to explain.

## Files

- New `src/org/alchemy/core/AlcFlow.java`: per-stroke flow fields (curl noise, vortex blob,
  rise), the fixed-step mover, settle ease, wander limit. Pure maths, no Swing.
- New `src/org/alchemy/core/AlcWalls.java`: the wall map from the canvas's still shapes
  (solid fills, thickened outlines, canvas edge), distance and direction out, rebuilt on
  change. No Swing.
- New `src/org/alchemy/core/AlcFluid.java`: the shared stable-fluids grid (Stam), vorticity
  confinement (Bridson), pen push, music gust, quality setting, sampling. No Swing.
- `AlcRecipe.java`: `flow.source` and the `flow.*` setting ranges with labels and tips;
  `Ln.follow`.
- `modules-2.0/brushLab/.../BrushLab.java`: per stroke, flow state; displace the path after
  `AlcLab.modifyPath`; a stroke "moves" while it flows and hasn't settled; pen stirs the canvas
  fluid.
- `AlcBrushLabWindow.java` / `AlcBrushEditView.java`: the Flow entry and its settings.
- `AlcMenuBar.java`: Settings > Canvas Fluid.
- `AlcCostProbe.java` / `AlcCost.java`: the Flow causes and fixes; the canvas-fluid line in
  `live`.
- `AlcRecipes.java`: the five example brushes.
- `McpTools.java`, `MCP.md`, `docs/MANUAL.md`.

## Tests

- `FlowCheck` (unit):
  - Turbulence is divergence-free (numerical divergence near 0);
  - the same stroke at the same clock time lands in the same place whether stepped in 1
    frame or 100;
  - Flow time / Ease out: full speed until T, speed falls smoothly (no jump) through T..T+E,
    exactly still after T+E, and the "moves" flag drops; Ease out 0 stops dead at T;
  - wander stays within the limit;
  - Follow 0% doesn't move a layer.
- `FluidCheck` (unit):
  - a push spreads and fades;
  - projection leaves divergence small;
  - Curl keeps more swirl than without;
  - an empty fluid costs nothing (doesn't step);
  - an unstirred fluid fades smoothly to still and stops stepping; a stir wakes it;
  - nothing flows into a wall cell; fluid in a closed box stays in the box; a box with a gap
    leaks through the gap.
- `WallsCheck` (unit):
  - a filled shape is solid, an outline is a line with an open inside, a 1-pixel outline
    still makes an unbroken wall;
  - the map is rebuilt when a shape is added or removed, and not otherwise;
  - a flowing or Live-moving shape is not a wall;
  - per-stroke flow: a point never ends inside a wall; Bounce 0 slides, 100 reflects; a point
    drawn inside a wall gets out and is then held;
  - with Canvas edge nothing leaves the canvas.
- `flow.sh` (whole app through MCP):
  - draw with each example brush;
  - export SVG at two times: they differ while flowing and are identical after settling;
  - the export is all vector paths;
  - `brush_cost` names "Flow time" for Wisp and not for the others;
  - draw a box with Shapes (outline), then Bottled Storm inside it, with a test tone as the
    music: after a while every point is still inside the box.
- Added to the full suite; ASCII check; installer as usual.

## Left to the builder

- Exact defaults, noise function and step counts, tuned so the examples look good and Brush
  Cost reads Light/Medium for everything except Wisp.
- Whether stretched paths need points added back in (if gaps look bad).
- Solver passes per step for the canvas fluid (start at 20, as Stam does).

## The build, in four parts (each its own installer)

1. Per-stroke Flow (Turbulence, Whirlpool, Rise), Flow time and Ease out, Follow, Walls:
   Canvas edge, the Lab section, wires, tests.
2. Canvas fluid (Stam + Curl), pen stirring, music gust, Settings > Canvas Fluid, tests.
3. Walls from shapes: the wall map, containers, obstacles, Bounce, for both kinds of flow.
4. Brush Cost causes and fixes, the five example brushes, MCP, manual, full suite.
