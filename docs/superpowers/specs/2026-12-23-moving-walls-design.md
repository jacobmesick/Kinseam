# Moving walls that push the fluid: design

Approved in conversation, 2026-12-23. This follows Fluid Flow parts 1-4.

## Intent

Containers and rocks that are alive with the music:
- a box that pulses on the kick and sloshes the ink inside it;
- a rock that Motion sweeps through the water, leaving a swirling wake.

In Part 3, walls had to sit still; anything moving was left out, so a storm couldn't wall itself
in. Now walls can move, and moving walls push the canvas fluid and the strokes floating in it.

The standing rule holds: the technique becomes Brush Lab options, with artist-tweakable settings,
wires, a Brush Cost reading, and an example brush made only from those options.

## Goals

- Shapes moved by **Motion** (all styles) or by **Live wires** (Brush Lab strokes that pulse or
  wiggle with the music), or redrawn by other music brushes, are walls when Walls includes Shapes.
- A moving wall **pushes**, harder the faster it moves:
  - **the canvas fluid**: its water moves with the wall's face, which makes a wake behind a
    moving rock;
  - **strokes flowing by themselves** (Turbulence, Whirlpool, Rise): points are shoved ahead of
    an advancing wall and never left inside it.
- **Push**: a new Flow setting, 0..200 %, default 100, wireable, shown when Walls includes Shapes.
  - 0 is exactly the old behaviour: moving shapes aren't walls.
  - 100 pushes with the wall's own speed; 200 twice as hard.
- **Brush Cost** names it: "Moving walls: the wall map is rebuilt every frame while they move
  (about X ms)", with the fix: Push 0, or Settings > Canvas Fluid: Coarse.
- **One example brush, Kick Bottle**, made only from Lab options: a wall brush (an outline ribbon
  whose width is wired Live to Kick), so the bottle you draw with it pulses on the kick. Draw it,
  then draw Ink in Water or Bottled Storm inside. The manual says so.
- **Motion and flow agree on where things are** (this also fixes walls and the canvas fluid under
  Motion today):
  - the wall map follows shapes that Motion moves in place;
  - a flowing stroke that Motion carries asks the walls and the fluid about the place it is drawn,
    not where it was first laid down.

## Non-goals

- Flowing strokes are still not walls: a storm can't wall itself in, as before.
- No wall drag along its surface (a spinning disc doesn't spin the water round it). Only the push
  of a wall's face moving into or away from the water counts. That's what makes sloshing and wakes.
- No new way to move shapes. Motion and Live wires are the movers.

## Anti-goals

- Walls that jitter or "pop" the fluid when nothing moves: still walls must cause no motion at all.
- Strokes punched through a wall by a fast push.
- A canvas that slows to a crawl because the map is rebuilt for still drawings: rebuild only when
  a wall's shape or place actually changed.

## Approaches

1. **Wall velocity from the wall map's change (chosen).** Each rebuild keeps the previous signed
   distance. Where a wall's face moved, its speed into the water is the drop in distance over the
   time between builds (the level-set rule, Bridson ch. 4/15). Coverage from an antialiased
   rasterisation gives sub-cell accuracy, so slow motion is smooth rather than stepping a cell at a
   time. It works for any mover, rigid or not (Motion, a pulsing width, a music brush), with no
   bookkeeping per shape. Cost: one rebuild per frame while walls move (0.4-2.4 ms measured).
2. **Velocity per shape from its transform.** Exact for Motion's rigid moves, but blind to a
   pulsing width or a music brush redrawing its shape, and it needs bookkeeping per shape. Dropped.
3. **Push only the strokes, not the fluid.** Cheaper, but no wake and no slosh, which are the point
   for the canvas fluid. Dropped.

## How (decided)

- **Which shapes are walls:** every shape on the canvas except the stroke being drawn and strokes
  still flowing. At Push 0, as before, moving shapes (carried or Live) aren't walls either.
- **When the map is rebuilt:** when the set of wall shapes changes, or any wall's place or shape
  changes: a cheap fingerprint per shape (its drawn bounds and carry) joins the existing signature.
  A still drawing is never rebuilt.
- **Wall speed:** the normal speed into the water at each cell next to a wall, from the change in
  signed distance since the last build, using real elapsed time. It is clamped to a sane maximum,
  so a shape that jumps (undo, a new stroke) doesn't explode the fluid: a change bigger than a few
  cells in one frame counts as a new wall, not a moving one. It is zero after a rebuild with
  nothing moved.
- **Canvas fluid:**
  - wall cells carry the wall's velocity (instead of zero);
  - fluid next to a wall can't move into it faster than the wall retreats;
  - the pressure solve then pushes the water: the wall's displacement of water becomes flow;
  - the push is scaled by Push.
- **Flowing strokes:**
  - a held point that ends up inside a wall is put back out along the way out, as now;
  - its velocity then gets the wall's normal speed (by Push) as a kick, so it is swept along;
  - motion is still capped at half a cell a step, so points can't tunnel through.
- **Motion's carry:** for a stroke Motion carries, flow asks the walls and the fluid at the carried
  (drawn) place, and turns pushes back into the stroke's own frame by the inverse carry.

## Constraints

- Java sources ASCII; output stays vector; no Swing in AlcWalls, AlcFluid, AlcFlow.
- The canvas fluid keeps its fixed step on Kinseam's clock (video renders stay exact).
- Brush Cost's private copy keeps its walls to itself (as fixed in part 4).

## Tests

**Pure maths (MovingWallsCheck)**
- A still rebuild gives zero wall speed everywhere.
- A filled rect moved 4 px right between builds 1/60 s apart:
  - its leading face reads about 240 px/s into the water, its trailing face about -240;
  - its top and bottom read about 0.
- A slow drift of 0.5 px a frame reads a steady speed (not 0, 0, 0, then a jump).
- A jump of 200 px counts as a new wall: no speed.
- **Canvas fluid:**
  - still water stays still with still walls;
  - a rock moving right sets the water ahead moving right and leaves a swirl behind;
  - with Push 0, nothing is pushed;
  - a box swelling pushes its inside water inward from the walls.
- **Flowing strokes:**
  - a point in front of an advancing wall is pushed ahead and never ends inside it;
  - at Push 0 the moving wall doesn't count.

**Whole app (flow.sh)**
- With Motion on, a still bar that Motion moves: the wall map follows it (a Rise stroke stops
  under the bar's new place).
- A Bottled Storm stroke in a box that Motion turns stays inside the box.
- A Kick Bottle-style box wired to a beat source that needs no sound (Wave 1 beat): the map
  rebuilds while it pulses, and the fluid inside moves with nothing else stirring.
- Brush Cost names Moving walls for a Push brush.
- Still drawings aren't rebuilt.

## Left to the builder

- The exact clamp values, the antialiased distance details, and the Push slider tip.
- Whether wall speed needs light smoothing between frames to look calm.
- Kick Bottle's exact width and decay, tuned by eye.

## Build and release

One branch (`claude/moving-walls`), full suite, installer 2026.12.21.27, then ask before merging.
