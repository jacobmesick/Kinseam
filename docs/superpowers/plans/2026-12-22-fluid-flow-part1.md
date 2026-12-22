# Fluid Flow, part 1 (per-stroke flow) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Brush Lab strokes can flow after the pen lifts (Turbulence, Whirlpool, Rise), for a
Flow time then easing out over Ease out, kept on the canvas by the canvas edge, with per-layer Follow.

**Architecture:** `AlcFlow` (pure maths, no Swing) holds the velocity fields and a fixed-step
mover per stroke. `AlcRecipe` gains `flow.source`, `flow.walls` and wireable `flow.*` numbers
plus `Ln.follow`. `BrushLab` starts a flow when the pen lifts, advances it in `animate()`, and adds
each layer's share of the offset to the path before laying marks. The Lab window gets a Flow row.

**Tech Stack:** Java (ISO-8859-1, ASCII only), Swing, the existing check harness
(`tools/tests/org/alchemy/core/*Check.java`, `$S/checks.sh`), MCP shell tests.

**Spec:** `docs/superpowers/specs/2026-12-22-fluid-flow-design.md`

## Global Constraints

- Output stays vector: flow moves path points only.
- Flow advances in fixed steps of 1/120 s on `AlcTime`, the same however frames arrive.
- A stroke doesn't flow while it is being drawn; flow starts at pen lift.
- Strokes with a Fill region (Loop or Tap) don't flow in part 1 (see Ruling 3).
- Sources offered in part 1: off, turbulence, whirlpool, rise. Walls offered: off, edge.
- Java sources stay ASCII; branch `claude/fluid-flow`; no merge without Jacob's OK.

## Review Focus

1. A flowing stroke must stop costing after Flow time + Ease out (the "moves" flag drops).
2. Frame-rate independence: 1 big advance == many small advances (fixed steps).
3. Canvas edge: no point ends outside the canvas; a point drawn outside isn't yanked in.
4. Old recipes (no flow lines) read and write unchanged; variations can change flow settings.
5. Follow 0% leaves a layer exactly where it was drawn.

## Rulings

1. Per-stroke Thickness is dropped in part 1: per-stroke flow has no momentum, so "how quickly a
   gust dies away" has nothing to act on. Thickness arrives with the canvas fluid (part 2).
2. Flow time is 0..60 s with 60 meaning Never (a slider can't hold infinity); the tip says so.
3. Fill strokes (Loop, Tap) don't flow in part 1: a flowing outline would leave its fill behind.
5. Walls hold the stroke's middle line (its path points); a mark's own width can reach half
   its width past the wall. Holding every mark's outline would mean testing each mark's shape
   every step, many times the cost, for a few pixels.
4. Velocity is sampled every few points (spacing set by the finest swirl) and interpolated in
   between: points are 2 px apart, far finer than any swirl, and this keeps the cost down.

---

### Task 1: AlcFlow maths

**Files:** Create `src/org/alchemy/core/AlcFlow.java`; Test `tools/tests/org/alchemy/core/FlowCheck.java`

**Interfaces (produces):**
- `AlcFlow.SOURCES = {"off","turbulence","whirlpool","rise"}`, `AlcFlow.WALLS = {"off","edge"}`
- `static float ease(double tSec, float flowTime, float easeOut)`: 1 until flowTime, smooth to 0 by flowTime+easeOut; flowTime >= 60 is never.
- `static final class Params { int source; float strength, size, detail, change, flowTime, easeOut, bounce; boolean edge; float w, h; long seed; float cx, cy; }`
- `static void velocity(Params p, float x, float y, double tSec, float[] out)`
- `static final class State { State(float[] bx, float[] by, int n, Params p) ; float[] dx, dy; double ms; boolean done; }`
- `static boolean advance(State s, Params p, double toMs)`: fixed 1/120 s steps up to toMs; true if anything moved.

**Tests (FlowCheck):** turbulence divergence ~0; same end state from 1 advance vs 100; ease = 1
before T, falls monotonically and smoothly through T..T+E, 0 after, done set; Ease out 0 stops at T;
never (60) keeps going; whirlpool turns round its centre; rise goes up; edge: nothing ends outside,
a point starting outside isn't pulled in until it's inside; Bounce 0 vs 100 differ at the wall;
wander stays within 1.5 x size.

### Task 2: Recipe settings

**Files:** Modify `src/org/alchemy/core/AlcRecipe.java`; Test `tools/tests/org/alchemy/core/RecipeCheck.java` (add a flow section)

**Produces:** `public String flowSource = "off", walls = "edge"`; `FLOW_KEYS = {"strength","size","detail","change","time","easeout","bounce"}` as `flow.<k>` settings (ranges by full key); `follow` on every layer type (0..100, 100).
Read/write `flow.source = ...`, `flow.walls = ...`, `flow.<k> = ...` (written only when source isn't off, so old files round-trip unchanged); copy, canonical, variations, `has()`, wires on `flow.*`.

**Tests:** round trip; an old recipe text writes back identical; a variation changes flow.source and flow.strength; a wire on flow.strength is accepted; L1.follow exists and clamps.

### Task 3: BrushLab and the Lab window

**Files:** Modify `modules-2.0/brushLab/.../BrushLab.java`, `src/org/alchemy/core/AlcBrushLabWindow.java`; Test `tools/tests/flow.sh` (whole app via MCP), existing `LabWindowCheck`.

**Behaviour:** at pen lift (no fill region, source not off) a stroke gets an `AlcFlow.State`; `animate()` treats it as moving until `done`, advancing then laying out; per layer, points = path + follow% x offset. Lab window: a "Flow" row between Path and the layers with Source, Walls and the flow settings that apply.

**Tests (flow.sh):** a Turbulence recipe drawn by draw_stroke: SVG exports differ at two times while flowing and are identical after Flow time + Ease out; all output is vector paths; with Follow 0 on the only layer, nothing moves; nothing outside the canvas. LabWindowCheck still passes.

### Task 4: Docs, suite, installer

MANUAL (Flow section), MCP.md (brush_lab keys), `flow.sh` and FlowCheck added to the full suite; ASCII check; installer 2026.12.21.23.
