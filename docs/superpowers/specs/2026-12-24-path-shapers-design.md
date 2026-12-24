# Path shapers: Brush Lab path options (Kinseam)

## Intent

The path-shaping brushes (Circuit Trace, Scrawl, Oscilloscope, Waveform Calligraphy, Frequency
Comb, Vector Glitch, Displace, Random, Smooth, X Shapes, Splatter) become **path** options in Brush
Lab, so an artist can put any of their shaping under any layers and tune it, wire it and see its
cost. Made in one run without the user (the user said "Every family" and "Keep going"); these are
my calls, written down for review.

## The mapping

| Old brush | Lab option |
|---|---|
| Smooth, Random, Displace | Smooth, Jitter, Wave (already path options) |
| Circuit Trace | **Route** 90 or 45, with **Grid** |
| Scrawl | **Scrawl** (loops along the path) |
| Oscilloscope, Waveform Calligraphy | **Scope** (the live waveform across the path) |
| Frequency Comb | **Comb** (the spectrum as teeth, low notes at the start) |
| Vector Glitch | **Glitch** and **Slice** (slices shifted across, new ones on each kick) |
| X Shapes, Splatter | already covered: stamps (Shape layer, Emit stamps) and Emit sparks |

## Settings (brush-wide, on the Path row)

- **Route**: free / 45 / 90. Runs go between points at least Grid apart (16 px with no grid). If a
  stroke has fewer points than the route has corners, the runs get longer until each corner has a
  point (corners never cut).
- **Grid** 0..100 px: snaps every point. **Scrawl** 0..80 px loop radius; the ends stay put.
- **Scope** 0..100 px, **Comb** 0..100 px, **Glitch** 0..100 px, **Slice** 3..200 px (40).
- Order: Smooth, Jitter, Wave, then Grid, Route, Scrawl, then Scope + Comb + Glitch pushed across
  the path's normal. All in canvas pixels times the stroke's size scale; all can be wired.

## Calls I made

- Shapers keep the stroke's **n points**, so per-point wires, Taper, colours and every layer work
  unchanged on the shaped path.
- Each routed corner is two points a hair apart (one on each run), so a width keeps each run's own
  side and the corner is a clean bevel, not a tilted run.
- Scope and Comb only move the stroke while there is music (level above 0.02); Glitch changes on
  each kick and is the same between kicks (a hash of slice and kick count).
- Older brushes write as before: the shaper lines are written only when one is set.
- Brush Cost: Scope, Comb or Glitch mark the brush as moving with the music (relaid every frame).

## Examples (only Lab options)

Circuit Run, Diagonal Trace, Scrawl Pen, Oscilloscope Line, Comb Edge, Glitch Line.

## Tests

PathShapeCheck (the maths, recipe keys, examples, cost) and path_lab.sh (live: Route 90 runs,
one undo, Scope moves while a plain stroke stays still, Glitch jumps on the kicks).

## Not in this round

The old brushes stay as they are; nothing is removed.
