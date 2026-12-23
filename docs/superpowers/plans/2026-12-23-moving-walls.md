# Moving Walls Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Shapes moved by Motion, Live wires or music brushes are walls that push the canvas fluid
and flowing strokes, with a Push setting, a Brush Cost reading and a Kick Bottle example brush.

**Architecture:**
- AlcWalls keeps the previous signed distance and turns its change into a wall velocity at cells
  next to walls (sub-cell accurate from an antialiased coverage image).
- AlcFluid's wall cells carry that velocity, so the pressure solve pushes the water.
- AlcFlow kicks held points by it, and asks walls and fluid at a carried stroke's drawn place.
- BrushLab rebuilds the map when any wall's place changes.

**Tech Stack:** Java (ISO-8859-1, ASCII), java.awt.geom, BufferedImage; Python MCP tests (flow.sh).

**Spec:** `docs/superpowers/specs/2026-12-23-moving-walls-design.md`

## Global Constraints

- Java sources ASCII; output stays vector; no Swing in AlcWalls, AlcFluid, AlcFlow.
- The canvas fluid keeps its fixed step on Kinseam's clock.
- Brush Cost's private copy keeps its walls to itself.
- Push: 0..200 %, default 100; 0 = moving shapes aren't walls (old behaviour).

## Rulings (made writing the plan)

1. **The map is shared, so Push decides it the way the fluid's settings are decided:** by the
   stroke being drawn, or else the newest flowing one. With Push > 0 there, moving shapes are in the
   map. A Push 0 stroke then meets them as walls but gets no push from them. Cost if wrong:
   mixing a Push 0 and a Push 100 brush at once behaves like Push 100 for blocking.
2. **Motion's carry for a stroke:** the carry of its first shape (all of a stroke's shapes are
   carried alike in Together; in other styles each piece differs slightly). Cost if wrong: pieces
   of one stroke in Scatter or Whirlpool are tested against walls a little off.
3. **The kick is the wall's velocity × Push, added once** when a point is put back out of a wall.
   It then fades like a Bounce kick.

## Added after approval: Gap (the user asked for it, 2026-12-23)

- Recipe key `flow.gap`: -20..100 px, default 0, label "Gap", wireable, shown when Walls is not off.
- How far the ink stays from any wall (canvas edge and shapes), measured from the ink's outer edge:
  the stroke's points keep `gap + inkHalf` from walls, where `inkHalf` is half the widest layer's
  line width (ribbon width, Lines gap and width, Dots size), set by BrushLab in `Params.inkHalf`.
  0: the ink just touches; negative: it overlaps.
- AlcFlow: `Params.gap`, `Params.inkHalf`; the edge clamp and the wall push-out use the margin.
- Tests (MovingWallsCheck part 2): with gap 20 and inkHalf 5 a Rise point stops 25 px under a bar
  (±cell/2) and 25 px inside the canvas edge; gap -5 inkHalf 5 lets it sit on the line.
- flow.sh: a Rise ribbon with Gap 30 stops further from the bar than with Gap 0.

## Review Focus

1. An undo, or a new stroke appearing on top: a big jump counts as a new wall, not a blast of push.
   Pinned in Task 1 (the 200 px jump reads 0).
2. Motion paused, or a still drawing: no rebuilds and no motion. Pinned in Task 1 (still rebuild
   reads 0) and Task 3 (built count steady with nothing moving).
3. A fast pulse (width 1 to 4 on a kick) must not punch points through a thin wall line. Pinned in
   Task 2 (a point ahead of an advancing wall never ends inside it).
4. The canvas resized or Settings > Canvas Fluid changed mid-motion: a map of the wrong size gives
   no speed. Pinned in Task 1 (`end(dt)` after a size change is a fresh map).
5. Brush Cost's private copy pulsing: shared readings untouched. Already pinned by part 4's flow.sh
   check; Task 3 re-runs it.

---

### Task 1: Wall speed in AlcWalls (MovingWallsCheck)

**Files:**
- Modify: `src/org/alchemy/core/AlcWalls.java`
- Test: `tools/tests/org/alchemy/core/MovingWallsCheck.java`

**Interfaces:**
- Produces:
  - `void end(double sinceLastSec)`: finish a build and work out wall speed against the last
    build, `sinceLastSec` ago. `end()` stays and reads as a fresh map (no speed).
  - `float speed(float x, float y)`: px/s that the nearest wall face moves into the water (negative
    when it retreats). 0 away from walls.
  - `void velocity(float x, float y, float[] out)` = `speed` × the way out of the wall.
  - `boolean moving()`.
  - `float[] cellU(), cellV()`: per cell wall velocity, nx×ny, package-private, for AlcFluid.
  - `static final float JUMP_CELLS = 3`.

- [ ] **Step 1: Write MovingWallsCheck (part 1, AlcWalls only).** W 960, H 600, across 96 (cell 10).
  Assertions:
  - A rect (400,250,100,80) built twice with `end(1/60.0)`: `moving()` false, `speed` 0 at
    (395,290).
  - Moved 4 px right, `end(1/60.0)`:
    - `speed(510,290)` (just ahead of the right face) is in 180..300;
    - `speed(395,290)` (behind the left face) is in -300..-180;
    - `speed(450,245)` (the top face) is within ±40;
    - `velocity(510,290)` x > 150.
  - Ten builds drifting 0.5 px a frame: every reading at the right face is in 15..45 (no zeros,
    no 2-cell steps).
  - Moved 200 px: `speed` 0 everywhere, `moving()` false.
  - A new AlcWalls of another size, then `end(1/60.0)`: no speed.
- [ ] **Step 2: Run** `timeout 120 $S/checks.sh MovingWallsCheck`. Expected: compile errors (no
  `end(double)`, `speed`, `velocity`, `moving`).
- [ ] **Step 3: Implement.**
  - Keep the previous signed distance.
  - In `begin()` also render an antialiased coverage image. Boundary cells (solid next to open)
    get φ = (0.5 − coverage)·cell; all other cells keep the chamfer value.
  - `end(dt)`: where the last map is the same size and has walls, at boundary cells,
    vn = −(φ − φprev)/dt; where |φ − φprev| > JUMP_CELLS·cell, vn = 0.
  - Spread vn two cells into the water (nearest boundary value).
  - Velocity = vn × the normal.
  - Clamp |vn| to 3000 px/s.
- [ ] **Step 4: Run.** Expected: `MOVINGWALLS OK`. `WallsCheck` still OK.
- [ ] **Step 5: Commit.**

### Task 2: Push in AlcFluid and AlcFlow, Motion's carry

**Files:**
- Modify: `src/org/alchemy/core/AlcFluid.java`, `src/org/alchemy/core/AlcFlow.java`,
  `src/org/alchemy/core/AlcRecipe.java`
- Test: `MovingWallsCheck` (part 2), `FlowRecipeCheck`

**Interfaces:**
- Consumes: Task 1.
- Produces:
  - `AlcFluid.setWalls(AlcWalls w, float push)`; `setWalls(w)` = push 1.
  - `AlcFlow.Params.push` (0..2, from flow.push / 100).
  - `AlcFlow.Params.carry` (AffineTransform or null).
  - Recipe key `flow.push`: 0..200, default 100, label "Push".

- [ ] **Step 1: Add the assertions to MovingWallsCheck (part 2):**
  - **Still walls, still water:** after 60 steps with a still rect, `maxSpeed() < 0.01`.
  - **A rock moving right:**
    - a filled circle r 40 moving 4 px a frame, rebuilt every step with `end(STEP_MS/1000)`,
      push 1, for 30 steps;
    - water ahead (center x + 60) has u > 20;
    - `|vorticity|` somewhere behind is > 1;
    - same run at push 0: `maxSpeed() < 0.01`.
  - **A swelling box:** an outline box with width growing 2 → 12 over 20 steps pushes water inward:
    10 px inside the left wall, u > 5.
  - **A point ahead of an advancing wall:**
    - with Params.walls, push 1, flow source rise, strength 0;
    - a bar moving down 6 px a frame onto a point;
    - the point never ends a frame inside the wall (distance ≥ −cell/2);
    - after 20 frames it has moved down > 60 px.
  - **Push 0:** the point stays put (the moving wall doesn't count).
  - **Motion's carry:**
    - a stroke at (100,100) whose `carry` shifts by (+400,0), with a solid rect at (480..560) and
      Rise;
    - it is held below the rect (the wall is asked at the drawn place).
  - **FlowRecipeCheck:** flow.push reads and writes; the default is omitted.
- [ ] **Step 2: Run.** Expected: compile errors for `setWalls(w, push)`, `push`, `carry`.
- [ ] **Step 3: Implement.**
  - **AlcFluid:**
    - wall cells take the wall velocity × push (not 0);
    - an open cell's component into a wall neighbour is capped at that neighbour's;
    - the divergence and the pressure solve then push the water.
  - **AlcFlow:**
    - wall and fluid queries go through helpers that map a point by `carry`, and map vectors back
      by its inverse linear part;
    - on put-back-out, add the wall velocity × push to the kick.
  - **AlcRecipe:** FLOW_KEYS gets "push", with a tip.
- [ ] **Step 4: Run** MovingWallsCheck, WallsCheck, FluidCheck, FlowCheck, FlowRecipeCheck. Expected:
  all OK.
- [ ] **Step 5: Commit.**

### Task 3: Brush Lab upkeep, Lab, Brush Cost, Kick Bottle, flow.sh

**Files:**
- Modify: `modules-2.0/brushLab/src/org/alchemy/create/BrushLab.java`,
  `src/org/alchemy/core/AlcBrushLabWindow.java`, `AlcFlowCost.java`, `AlcRecipes.java`
- Test: `tools/tests/flow.sh`, `LabWindowCheck`, `FlowCostCheck`

**Interfaces:**
- Consumes: Tasks 1-2.
- Produces: the built-in "Kick Bottle"; the cause text starting "Moving walls:".

- [ ] **Step 1: Tests first.**
  - **flow.sh:**
    1. **Motion moves a filled bar:**
       - Motion on, Together, drift_x 60, others 0, for 2 s, then off;
       - a Rise stroke (Walls: Shapes) drawn under the bar's *new* place stops under it
         (top y within the bar's bottom −6..+30).
    2. **A pulsing box:**
       - "Pulse Box" = ribbon, width 4, wire `L1.width <- Wave 1 beat, straight, 1 .. 4, live`;
       - a box drawn with it;
       - `performance` walls built count rises over 1 s;
       - a Canvas fluid stroke with Stir 0 drawn inside moves (two SVGs 1 s apart differ).
    3. **Bottled Storm in a box under Motion** (Together, spin 30): still inside the box's moved
       bounds after 4 s.
    4. **Still drawing:** the built count is steady over 1 s.
    5. **Brush Cost:** a Push brush names "Moving walls".
  - **LabWindowCheck:** the Push slider shows only when Walls includes Shapes.
  - **FlowCostCheck:** "Moving walls" appears for Walls shapes with push > 0, and not for push 0.
- [ ] **Step 2: Run.** Expected: failures for each new check.
- [ ] **Step 3: Implement.**
  - **BrushLab:**
    - `wantPush` = drawing's or newest flowing stroke's flow.push > 0;
    - the moving set is drawing + flowing (+ Live strokes only when !wantPush);
    - the signature adds each wall shape's path bounds and carry;
    - `end(dt)` when the last build was < 100 ms ago (AlcTime), else `end()`;
    - the fluid gets `setWalls(walls, push)` after each rebuild;
    - each flowing stroke's params get `push` and `carry` (its first shape's) every frame.
  - **Lab:** `setting("flow.push")` when Walls is shapes or both.
  - **AlcFlowCost:** with push > 0 and shape walls, add a cause:
    - what: "Moving walls: while shapes move (Motion, Live wires), the wall map is rebuilt every
      frame (about X ms)";
    - fix: "Push 0 (moving shapes aren't walls), or Settings > Canvas Fluid: Coarse";
    - ms: wallsMs.
  - **Kick Bottle:** a ribbon, width 5, colour second, smooth 20, wire
    `L1.width <- Kick, straight, 1 .. 4, live, decay 180`, pins L1.width.
- [ ] **Step 4: Run** flow.sh, LabWindowCheck, FlowCostCheck, WallsCheck, MovingWallsCheck. Expected:
  all OK. Render a look (a pulsing box with ink; a rock under Motion) and tune by eye.
- [ ] **Step 5: Commit.**

### Task 4: Docs, suite, installer

- [ ] MANUAL: Moving walls and Push under Walls from shapes; Kick Bottle in the example list; the
  Brush Cost line.
- [ ] MCP: flow.push in the brush_lab text.
- [ ] Add MovingWallsCheck to final3.sh; ASCII check; full suite until FINAL CHECKS OK.
- [ ] Push; installer 2026.12.21.27 (zipped, verified); ask before merging.
