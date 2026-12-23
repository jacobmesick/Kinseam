# Fluid Pulse Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Brush Lab strokes with a Pulse setting act as beat-driven sources or sinks in the canvas fluid.

**Architecture:** `AlcFluid` gains a per-cell source term added to the pressure solve's divergence. A new `AlcPulse` builds a stroke's zero-sum source map (source round its shapes, sink at Reach or everywhere). BrushLab sums the maps of its pulsing strokes each frame, scaled by each stroke's live Pulse value, and hands the sum to the fluid.

**Tech Stack:** Java 25 (sources ISO-8859-1, ASCII only), Kinseam build.sh / build-module.sh, Java check programs in tools/tests, Python MCP scripts.

**Spec:** `docs/superpowers/specs/2026-12-23-fluid-pulse-design.md`

## Global Constraints

- Java sources stay ASCII; check changed files with the ASCII grep (rc 123 = clean).
- Keys: `Ln.pulse` (-100..100, default 0, label "Pulse"), `Ln.reach` (0..800 px, default 0, label "Reach"); both left out of saved recipes at default.
- Pulse 100 = about 400 px/s outflow at the stroke's edge.
- Pulse 0 on every stroke: no extra work, fluid untouched.
- Built-ins: Kick Speaker, Black Hole, Drift Ink.
- After changing modules-2.0/brushLab, run `./build-module.sh modules-2.0/brushLab $S/run/modules`.
- Branch `claude/fluid-pulse` from `claude/bevel-oil`. No merge without the user's OK.

## Review Focus

1. A pulsing stroke that is also a wall (Walls: Shapes, Push > 0): source must sit in the open cells round it, not vanish. Test: FluidPulseCheck "a walled source still pushes".
2. A closed canvas (edge wall) with a source only, Reach 0: total fluid can't grow; solve stays stable (no blow-up over 600 steps). Test: FluidPulseCheck "closed canvas stays balanced".
3. Reach smaller than a cell or larger than the canvas: clamps (ring of at least 2 cells; past the canvas acts as 0). Test in AlcPulseCheck.
4. Strokes deleted / canvas cleared while pulsing: their source leaves the fluid at once. Test: pulse.sh "clearing the canvas stops the pulse".
5. Canvas resized / fluid quality changed: source maps rebuilt at the new size, no index errors. Test: AlcPulseCheck "map at another size is ignored" (AlcFluid.setSource rejects a wrong-size map).

---

### Task 1: The source term in AlcFluid

**Files:**
- Modify: `src/org/alchemy/core/AlcFluid.java`
- Create: `tools/tests/org/alchemy/core/FluidPulseCheck.java`

**Interfaces:**
- Produces: `public void setSource(float[] perCell)` on AlcFluid: `perCell` is length `nx*ny` (index `(i-1) + nx*(j-1)`), target divergence in 1/s; null clears. A wrong length is ignored (clears). `public boolean hasSource()`.

- [ ] Step 1: FluidPulseCheck (headless, W 960 x H 600, 96 across, curl 0, thickness 0):
  - "a source pushes outwards": a source of +q over a 3x3 block at the centre and -q spread evenly over the rest; after 30 steps the horizontal velocity 5 cells right of the block is > 0 and 5 cells left is < 0.
  - "a sink pulls inwards": same with the sign flipped; right < 0, left > 0.
  - "closer is faster": speed at 4 cells from the block > 1.5x speed at 12 cells.
  - "the speed is to scale": with q set so the block's outflow is 400 px/s by flux (q = 400 * perimeter / area of the block), speed at the block's edge is within 250..550 px/s.
  - "closed canvas stays balanced": edge on, source only via setSource with sum != 0 (the fluid must balance it itself); 600 steps; max speed stays < 5000 and finite.
  - "a walled source still pushes": a filled rock wall (AlcWalls) at the centre, source in the ring of open cells round it; outward velocity either side.
  - "a wrong-size map is ignored": setSource(new float[5]) leaves hasSource() false.
- [ ] Step 2: run `$S/checks.sh FluidPulseCheck`; expect FAIL (setSource missing: compile error counts as red).
- [ ] Step 3: Implement. In `project()`, after `div[c]` is computed: `div[c] += h * h * src[c]` for open cells (Stam's div is -h^2 x divergence, so this makes the projected field's divergence equal src). Before the solve, if the canvas is closed (edge on) remove the mean of src over open cells of each region the way `balance` does (reuse balance's region sums; with no walls, region 0 is the whole canvas). The fluid counts as awake-worthy while a source is set.
- [ ] Step 4: run FluidPulseCheck, FluidCheck, MovingWallsCheck, WallsCheck; all ok.
- [ ] Step 5: commit "Fluid pulse 1: a source term in the canvas fluid".

### Task 2: AlcPulse, a stroke's source map

**Files:**
- Create: `src/org/alchemy/core/AlcPulse.java`
- Create: `tools/tests/org/alchemy/core/AlcPulseCheck.java`

**Interfaces:**
- Consumes: AlcFluid's cell layout (nx, ny, cell).
- Produces: `public static float[] map(java.util.List<java.awt.Shape> shapes, boolean[] solidOrNull, int nx, int ny, float cell, float reachPx)`: zero-sum map, normalised so the source part's total flux equals the shapes' perimeter in px (so `pulse/100 * 400 * map` gives px/s at the edge when added as divergence). `public static final float SPEED = 400`.

- [ ] Step 1: AlcPulseCheck:
  - "sums to zero" (|sum| < 1e-3 x source total) for reach 0 and reach 200.
  - "source round the shape": cells within one cell of a 60 px circle are > 0; a cell 300 px away is <= 0.
  - "the sink is at Reach": reach 200: cells at 200 +- 1.5 cells are < 0, cells at 100 px are 0.
  - "reach 0 takes it back everywhere": every open cell outside the source band is equal and < 0.
  - "no source in a wall": with solid cells under the circle, those cells are 0 and the band outside is > 0.
  - "reach clamps": reach 1 px makes a ring at least 2 cells out; reach 5000 behaves as 0.
- [ ] Step 2: run, expect FAIL.
- [ ] Step 3: Implement: rasterise the shapes into an nx x ny coverage grid (BufferedImage like AlcWalls), dilate by one cell for the source band, drop solid cells; sink = cells whose distance from the shape band is within the Reach ring (or all other open cells); scale both to the flux rule.
- [ ] Step 4: run AlcPulseCheck; ok.
- [ ] Step 5: commit "Fluid pulse 2: a stroke's source map".

### Task 3: Pulse and Reach in recipes, the Lab and BrushLab

**Files:**
- Modify: `src/org/alchemy/core/AlcRecipe.java` (keys, keysFor for every type, saved only when non-default)
- Modify: `src/org/alchemy/core/AlcBrushLabWindow.java` (sliders come from keysFor; tooltips from the r(...) text)
- Modify: `src/org/alchemy/core/McpTools.java` (key texts)
- Modify: `modules-2.0/brushLab/src/org/alchemy/create/BrushLab.java`
- Modify: `tools/tests/org/alchemy/core/RecipeCheck.java`, `LabWindowCheck.java`
- Create: `tools/tests/pulse.sh`

**Interfaces:**
- Consumes: `AlcPulse.map`, `AlcFluid.setSource`.
- Produces: recipe keys `Ln.pulse`, `Ln.reach`.

- [ ] Step 1: tests first:
  - RecipeCheck "pulse and reach round-trip, left out at 0", "every layer type has pulse and reach".
  - LabWindowCheck "a layer shows Pulse and Reach sliders".
  - pulse.sh (MCP, processor; follows flow.sh): draw Drift Ink dots across the canvas (recipe saved inline in the script until Task 4), then a "Pulse Try" stroke (filled ribbon, `L1.pulse = 100`) in the middle; after 1.5 s the ink strokes near it have moved away from it on average (mean distance grows > 15 px); "Pulse Try Pull" (`L1.pulse = -100`): mean distance shrinks > 10 px; with `L1.pulse = 0` the ink moves < 3 px more than with no speaker at all; "clearing the canvas stops the pulse": after clear_canvas, perf's canvas_fluid goes back to asleep.
  - pulse.sh "a Kick wire pulses it": Pulse wired Live to Kick (audio demo running): ink displacement over 4 s > 0 and the speaker stroke's geometry (its SVG path) is unchanged.
- [ ] Step 2: run them; expect FAIL.
- [ ] Step 3: Implement:
  - AlcRecipe: `r("pulse", -100, 100, 0, "Pulse", ...)`, `r("reach", 0, 800, 0, "Reach", ...)` with texts from the spec; add both to every keysFor list; skip at 0 when saving.
  - BrushLab: a stroke whose recipe has any layer with pulse != 0 or a wire to `Ln.pulse` stays in `live` (treated as moving). Each frame in `stepFluid`, for each such stroke and layer: cache its `AlcPulse.map` (rebuilt when its shapes' changeCount, the walls build or the fluid size changes), add `value("Ln.pulse") / 100 * AlcPulse.SPEED * map` into one sum, `fluid.setSource(sum)` (null when all zero). A non-zero pulse keeps the fluid awake only while ink floats in it.
- [ ] Step 4: run RecipeCheck, LabWindowCheck, FluidPulseCheck, AlcPulseCheck, FlowCheck, FlowRecipeCheck, and pulse.sh, flow.sh (processor); all ok. Rebuild the module first.
- [ ] Step 5: commit "Fluid pulse 3: Pulse and Reach on every layer".

### Task 4: Brush Cost, examples, docs

**Files:**
- Modify: `src/org/alchemy/core/AlcFlowCost.java` (a "Pulse" part)
- Modify: `src/org/alchemy/core/AlcRecipes.java` (Kick Speaker, Black Hole, Drift Ink)
- Modify: `docs/MANUAL.md`, `docs/PROJECT-NOTES.md`
- Modify: `tools/tests/org/alchemy/core/FlowCostCheck.java`, `RecipeCheck.java`, `tools/tests/pulse.sh`

- [ ] Step 1: tests:
  - FlowCostCheck "a pulsing brush names Pulse with its fix" (text contains "Pulse" and fix "Pulse 0, or a smaller Reach"); "a brush without a pulse names none".
  - RecipeCheck: the three built-ins parse; Kick Speaker `L1.pulse = 70` with one wire `L1.pulse <- Kick, straight, 0 .. 1, live, decay 250`; Black Hole `L1.pulse = -60`, wire from Bass; Drift Ink flow.source fluid, flow.time = NEVER (60), walls both.
  - pulse.sh uses the built-ins; examples loop: each draws, is wired as stated, exports as vector paths.
- [ ] Step 2: run; expect FAIL.
- [ ] Step 3: Implement. Kick Speaker: filled shape layer, path.smooth 30, `L1.style = fill`, width 6. Black Hole: same, colour dark. Drift Ink: dots or ribbon, flow.source fluid, walls both, strength 40, stir 100, flow.time 60. Pins: L1.pulse, L1.reach for the speakers. Manual: a "Pulse" section under Flow (what it does, Reach, wiring to the Kick with decay, needs ink in the canvas fluid such as Drift Ink, the examples, Brush Cost wording). Project notes entry.
- [ ] Step 4: run FlowCostCheck, RecipeCheck, BrushCostsCheck, CostProbeCheck, BrushPicturesCheck, BrushListCheck, pulse.sh; ASCII check.
- [ ] Step 5: commit "Fluid pulse 4: Brush Cost, examples, manual".

### Task 5: Suite, installer, review

- [ ] Add `FluidPulseCheck AlcPulseCheck` to final3.sh's core line and a `step pulse` line.
- [ ] Full suite to FINAL CHECKS OK; push.
- [ ] Installer 2026.12.21.30 (rel30/chk30), verify, send zipped.
- [ ] Self-review (no subagent); report rulings; ask before merging.
