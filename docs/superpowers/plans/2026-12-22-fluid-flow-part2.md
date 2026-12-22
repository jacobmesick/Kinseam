# Fluid Flow part 2: Canvas fluid. Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A new Flow source, *Canvas fluid*: one fluid shared by the whole canvas (Stam's stable
fluids plus Bridson's vorticity confinement), which the pen stirs while drawing with a
Canvas-fluid brush, which every Canvas-fluid stroke floats in, and which the music can gust.

**Architecture:** `AlcFluid` (core, no Swing) is the grid. The Brush Lab module owns one,
steps it on Kinseam's clock in fixed 1/60 s steps, and after each fluid step advances every
Canvas-fluid stroke (through `AlcFlow.advance`, source FLUID sampling the grid), so the result
does not depend on the frame rate. Settings > Canvas Fluid picks the grid (48/96/160 across).

**Tech Stack:** Java 8 source level, no new libraries.

**Spec:** `docs/superpowers/specs/2026-12-22-fluid-flow-design.md` (part 2 of "The build").

## Global Constraints

- Java sources ASCII only. Output stays vector. Fixed steps on `AlcTime`.
- No cost when nothing uses it: no Canvas-fluid stroke flowing and no pen stirring means the
  fluid doesn't step.
- Older brushes read and write unchanged.

## Rulings

1. The fluid steps at 1/60 s (strokes still step at 1/120 s, reading the fluid as it is). Stam's
   20 solver passes at 120 Hz on a Fine grid would cost several ms a frame for no visible gain.
2. Curl and Thickness belong to the shared fluid: it uses the newest flowing Canvas-fluid
   stroke's values.
3. For Canvas fluid, **Strength** is how hard the fluid keeps swirling round the stroke while it
   flows (a curl-noise force along the stroke, eased by Flow time and Ease out). Wired Live to
   the music it is the music gust. **Stir** is how hard the pen pushes the fluid while drawing.
4. The fluid is invisible on its own; when no Canvas-fluid stroke flows and the pen isn't
   stirring, it is cleared and stops stepping (it costs nothing, and the next stroke starts
   in calm water).
5. Walls in part 2: Canvas edge (Stam's boundary) or Off (open: the fluid flows out freely).
6. One pressure projection a step, warm-started from the last step, 12 passes: half the cost of
   Stam's two cold projections. The divergence left (about 2% of the speed per cell) is the floor
   of his collocated grid, the same with 30 passes.
7. Found by looking at the picture: the hard wander limit left straight runs and corners. It is
   now soft (motion outward slows to nothing near the limit, for every source), and off for the
   canvas fluid when the canvas edge holds it (the design's "walls are the limit").
8. Also found by looking: the fluid stretches strokes into long threads, so Canvas fluid strokes
   read the fluid at every point (sparse readings went straight when stretched).
9. MCP: Settings > Canvas Fluid is `set_pen canvas_fluid` (next to steady_hand); `performance`
   says `canvas_fluid`: asleep, or the grid and its steps.

## Tasks

### Task 1: AlcFluid
- Create `src/org/alchemy/core/AlcFluid.java`; test `tools/tests/org/alchemy/core/FluidCheck.java`.
- `AlcFluid(int w, int h, int across)`, `CELLS = {48, 96, 160}`, `STEP_MS = 1000.0 / 60`,
  `curl`, `thickness` (0..100), `edge`; `stir(x, y, vx, vy, radius, amount)`,
  `force(x, y, ax, ay, radius)`, `step()`, `sample(x, y, out)`, `clear()`, `still()`,
  `maxSpeed()`, `maxDivergence()`, `vorticity()`, `steps`.
- FluidCheck: a stir spreads and fades to still; projection cuts divergence; Curl keeps more
  swirl; Thickness slows it sooner; the edge holds (Off lets it out); grid sizes; a FLUID
  stroke floats with the fluid; sampling off the canvas is safe.

### Task 2: Recipe and AlcFlow
- `AlcFlow.SOURCES` gains `fluid` (FLUID = 4); `Params.fluid`; velocity samples it.
- `AlcRecipe.FLOW_KEYS` gains `curl` (0..100, 40), `thickness` (0..100, 20), `stir` (0..200, 100).
- FlowRecipeCheck: `flow.source = fluid` round-trips; the three keys clamp and save.

### Task 3: Brush Lab and the window
- BrushLab: one shared fluid; pen stir while drawing a Canvas-fluid stroke; fluid steps then
  strokes advance; Strength force; cleared when idle.
- Settings > Canvas Fluid: Coarse / Medium / Fine (pref `fluidCells`, default 96).
- Lab window: Source list gains *Canvas fluid*, which shows Strength, Swirl size, Curl,
  Thickness, Stir, Flow time, Ease out, Walls, Bounce.
- LabWindowCheck and flow.sh: a Canvas-fluid stroke drifts, later strokes stir the earlier
  ones, everything stops, it stays on the canvas, the setting changes the grid.

### Task 4: Docs, suite, installer
- MANUAL, MCP tool text; FluidCheck in the suite; full suite; installer 2026.12.21.24; ask to merge.
