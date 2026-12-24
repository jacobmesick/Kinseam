# Over time: the Life section of the Brush Lab

## Intent

The artist asked to bring the classic Kinseam and Alchemy brushes into the Brush Lab as shared
options, one family at a time. Over time is the first family: the effects that change a stroke
as it ages or as the music moves, which today are canvas-wide Affects (Erode, Hush, Living Pulse,
Stroke Budget, Chromatic Aberration, Gradient Trail). As Brush Lab options they belong to one
brush, mix with every other Lab option, can be wired, and are measured by Brush Cost.

## Goals

- A new brush-wide **Life** section (keys `life.*`, like `path.*` and `flow.*`) with six options:
  - **Wear** (from Erode): Life (bars until gone, 0 off), Crumble, Thin, Chip (each kick).
  - **Hush** (from Hush): Hush (how far strokes grey and dim when the music thins, 0 off),
    Listen (quiet parts / breakdowns), Hold (they also stop moving while hushed).
  - **Breathe** (from Living Pulse): Swell, Kick, Wobble, Flicker, Stagger; each stroke round its
    own centre.
  - **Keep** (from Stroke Budget): Keep 3..24 strokes of **this brush only** (0 off; one more
    dissolves its oldest), Dissolve (ms), Start (at once / next beat / next bar). Above 12 the Lab
    warns that more kept strokes make the brush costlier, and Brush Cost counts the kept strokes.
  - **Ghosts** (from Chromatic Aberration): Split, Snap, Turn, Fringe, Pitch.
  - **Age colour** (from Gradient Trail): Age (strokes move along the layer's gradient as newer
    ones arrive), Fade (the oldest fade), Trail (how many strokes the trail spans).
- Every setting has a range, a tooltip, right-click default, typed numbers, wires (Live and Ink),
  pins, and a Brush Cost reading, like every other Lab setting.
- Example brushes made only from these options (e.g. Embers: Wear + Age colour; Breath: Breathe
  dots, Keep 12; Ghost Ink: Ghosts + Hush).
- The Affects stay in the Affect menu, unchanged in look; their maths moves into the core so the
  Affect and the Lab option run the same code.

## Non-goals

- The other families (Grow, Cells and tiles, Emitters, Path shapers, Strands and copies).
- Changing any existing brush or recipe: a recipe without `life.*` keys draws exactly as before.

## Anti-goals

- Keep dissolving strokes of other brushes.
- Over time options that make resting strokes (2026.12.21.39) recompute every frame when they
  could be applied at draw time.
- Raster output: everything stays vector, SVG export shows the stroke as it looks then.

## Constraints

- Java sources ASCII (ISO-8859-1), Java 8 language level for modules.
- No text or code from copyrighted books.
- Bit-identical output for recipes without `life.*`.

## Approaches

1. **Life as a brush-wide section, cheap ones at draw time** (chosen): Keep, Hush and Breathe
   change alpha, colour and a transform the canvas applies when it draws the shape, so the
   stroke's layout is untouched and resting strokes stay at rest. Age colour recolours at commit.
   Ghosts and Wear make new shapes (Wear cuts holes with Areas, the costliest, shown as such in
   Brush Cost).
2. Life per layer: more control, but six options times four layers is a wall of sliders and most
   of these effects read as the whole stroke ageing. Rejected for now; a layer can opt out later.
3. Keep calling the existing Affects from the Lab: no wires, no cost reading, canvas-wide. Rejected.

## Order

Keep, Hush, Breathe; then Age colour and Ghosts; then Wear. One release (.40) with the example
brushes, manual section, MCP schema and tests.

## Left to the builder

Exact ranges and defaults (taken from the Affects' own), the warning text, how the draw-time
transform reaches AlcShape, and the tests' numbers.
