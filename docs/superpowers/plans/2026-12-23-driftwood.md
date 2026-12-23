# Driftwood Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task.

**Goal:** a Driftwood Flow source: rigid strokes floating in the canvas fluid, bumping on their outlines.

**Architecture:** `AlcDrift` (core, no Swing) holds rigid bodies built from a stroke's outline and steps them
against the fluid, a still-wall map, the canvas edge and each other. BrushLab builds a body at pen-up for a
Driftwood stroke, steps the bodies with the fluid, writes the rigid move into the stroke's flow displacement
(so layout draws it there) and puts floating pieces in the fluid's wall map.

**Spec:** `docs/superpowers/specs/2026-12-23-driftwood-design.md`

## Global Constraints

- Java ASCII only. Keys `flow.weight` (0..100, 40), `flow.spin` (0..100, 50); `flow.source = driftwood`.
- Rebuild the BrushLab module after changing it. Branch `claude/driftwood` from master. No merge without OK.

## Review Focus

1. Fast pieces tunnelling through each other or a thin wall: speed cap + substeps; test "a fast piece doesn't pass through a wall".
2. A piece drawn overlapping another or a wall: pushed apart without exploding; test "drawn overlapping, they part gently".
3. Motion carrying pieces: sampling and contacts where drawn; test in DriftCheck with a carry.
4. Clear/undo while floating: bodies dropped with their strokes; drift.sh "clearing stops it".
5. A piece with no outline (a single dot): still a body (one particle); DriftCheck "a dot is a body".

---

### Task 1: AlcDrift bodies
- Create `src/org/alchemy/core/AlcDrift.java`, `tools/tests/org/alchemy/core/DriftCheck.java`; make `AlcFlow.Carry` package-visible.
- Produces: `AlcDrift.Body AlcDrift.body(List<Shape> outline, float weight, float spin, float bounce)` (null if empty);
  `body.carry` (AffineTransform or null), `body.cx, cy, angle, vx, vy, w`, `body.place(float bx, float by, float[] out)`
  (where a point drawn at bx,by is now, own space); `static void step(List<Body>, AlcFluid f, AlcWalls still, boolean edge, float w, float h, float dt)`.
- Tests: follows a uniform current (reaches > 70% of it in 1 s at Weight 0; Weight 100 slower); a swirl turns it
  (Spin 100) and Spin 0 doesn't; shape kept (particle distances unchanged within 1e-3); two pieces pushed together
  never overlap (min distance >= 2r - 1) and bounce apart more with Bounce 100 than 0; a concave C hooks a small piece
  inside its mouth (contact at the outline, not the hull); stays out of a still wall and the canvas edge; fast piece
  doesn't pass a wall; drawn overlapping part gently (speed < 300); a dot is a body; with a carry it is sampled where drawn.

### Task 2: Driftwood in recipes and the Lab
- AlcFlow.SOURCES gains "driftwood" (index 5); AlcRecipe keys flow.weight, flow.spin (shown only for driftwood;
  Curl, Thickness, Stir, Push show for driftwood too); McpTools text. Tests: FlowRecipeCheck, LabWindowCheck.

### Task 3: BrushLab floats it
- startFlow builds the body; driftwood strokes count as Canvas fluid strokes (stir, keep the fluid awake);
  each fluid step: AlcDrift.step, then the rigid move written into s.flow.dx/dy; Flow time ends it (frozen = still wall).
- updateWalls: floating driftwood are walls in the fluid's map (moving, Push); a second map `still` without them for
  the bodies; while any piece floats the fluid takes the walls.
- `tools/tests/drift.sh`: a Driftwood stroke in a stirred fluid moves and turns while its shape stays the same
  (SVG path is a rigid transform of the first: pairwise distances kept within 1.5 px); two pieces never overlap;
  stays on the canvas; Drift Ink flows round it (none of its points inside the piece); clearing stops it; exports vector.

### Task 4: Brush Cost, examples, docs
- AlcFlowCost: Driftwood part (bodies' step timed, plus the moving walls line); Built-ins **Log** (a long ribbon,
  Weight 70, Spin 40, Never) and **Pebble** (a small filled shape, Weight 20, Spin 80, Bounce 70, Never: draw many);
  manual (Flow sources, the settings, examples, Brush Cost), project notes. Tests: FlowCostCheck, RecipeCheck, drift.sh examples.

### Task 5: Suite, installer .31, self-review, ask before merging.
