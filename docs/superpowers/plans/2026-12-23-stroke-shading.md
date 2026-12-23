# Stroke Shading Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Brush Lab layers can be shaded Metal or Glass and carry a Travel pulse, drawn on the
graphics card, with shared Stroke light controls on the Effects tab.

**Architecture:** Shading is a stroke attribute, like Blend (`AlcShape`), set per layer by the
Brush Lab from the recipe. A new card-side class `AlcGpuShade` runs after the main picture: it
draws the shaded shapes into a mask target, blurs it into a height, and composites Metal light,
Glass refraction and the Travel pulse onto the picture. Glass shapes are left out of the main
picture. The processor, SVG and export never see shading.

**Tech Stack:** Java 25 (sources ASCII), OpenGL 3.3 via LWJGL on `AlcGpu`'s thread, Swing.

**Spec:** `docs/superpowers/specs/2026-12-23-stroke-shading-design.md`

## Global Constraints

- Release: installer 2026.12.21.28; ask the user before merging.
- Java sources ISO-8859-1 and ASCII only (the changed-files grep must return rc 123).
- Recipe keys: `Ln.shading = flat|metal|glass`, `Ln.depth = 0..100` (default 50),
  `Ln.travel = 0..100` (default 0). Written only when used: shading when not flat, depth when
  shading is not flat, travel when above 0.
- Stroke light (Effects tab, AlcGpuFx keys, 0..100 unless stated):
  - `light` 0..359, default 315;
  - `lightMove` default 40;
  - `shine` default 60;
  - `bend` default 40;
  - `ripple` default 30;
  - `travelSpeed` 25..400, default 100 (% of one pulse per beat);
  - `travelWidth` 2..100, default 15 (% of the stroke).
- Shading never reaches SVG, saved canvases' vector data, PNG export or the processor picture.
- With no shaded stroke on the canvas, the card's picture is pixel-identical to before, and no
  extra pass runs.
- Glass strokes are not drawn into the main picture. They refract the picture as it stands
  (strokes above them included). This is a simplification the spec allows ("the picture
  without glass strokes").
- Branch `claude/shader-effects`; commits carry the session trailers.

## Review Focus

1. Undo, redo, Freeze and copies of a shaded stroke keep its shading. Test in Task 1
   (`cloneAttributes`, Clips).
2. Spout with a see-through background and a Glass stroke: no black halo; the pixel is the
   tint, not darker. Test in Task 3.
3. Performance render scale below 1: the Metal highlight still sits inside its stroke. Test
   in Task 3 (rs 0.5).
4. Graphics card off or unavailable: shaded strokes draw Flat with no error. Test in Task 3
   (the same scene with `-Dkinseam.gpu=false` equals Flat).
5. Many shaded strokes: the passes are per frame, not per stroke. 300 Metal strokes cost
   under 3x one stroke's shade time. Test in Task 3.

---

### Task 1: Shading in the recipe and on the stroke

**Files:**
- Modify: `src/org/alchemy/core/AlcRecipe.java`: `Layer.shading` (one of `SHADINGS`, as
  `style` is done), `r("depth", ...)` and `r("travel", ...)` in the layer ranges and in every
  type's key list, reading, writing, copy, move.
- Modify: `src/org/alchemy/core/AlcShape.java`: fields and accessors, `cloneAttributes`.
- Modify: `src/org/alchemy/core/AlcClips.java`, `src/org/alchemy/core/AlcClipStandIn.java`:
  carry shading where blend is carried.
- Modify: `modules-2.0/brushLab/src/org/alchemy/create/BrushLab.java`: where
  `s.shapes[idx].setBlend(s.blend)` is set, also set the layer's shading, depth and travel
  (wired values read with `s.value(pre + "depth", ...)` as other layer settings are).
- Create: `tools/tests/org/alchemy/core/ShadingCheck.java`

**Interfaces:**
- Produces:
  - `AlcRecipe.SHADINGS = {"flat", "metal", "glass"}`
  - `AlcRecipe.Layer.shading` (String, default "flat")
  - `AlcShape.SHADE_FLAT = 0, SHADE_METAL = 1, SHADE_GLASS = 2`
  - `int AlcShape.getShading()` / `void setShading(int kind, float depth, float travel)`, with
    depth and travel 0..1
  - `float AlcShape.getShadeDepth()`, `float AlcShape.getTravel()`
  - `boolean AlcShape.isShaded()`: kind not flat, or travel > 0

- [ ] **Step 1: Write `ShadingCheck` (fails)** with these assertions:
  - `L1.shading = metal`, `L1.depth = 70`, `L1.travel = 40` read back. Writing and reading
    again gives the same text.
  - A layer with defaults writes no `shading`, `depth` or `travel` line. A Flat layer with
    travel 40 writes only `travel`.
  - `L1.shading = chrome` reads as flat. `depth` and `travel` ranges are 0..100 with
    defaults 50 and 0.
  - A wire `L1.travel <- Kick` is accepted.
  - Moving or copying a layer keeps its shading.
  - `AlcShape` `setShading(SHADE_GLASS, 0.7f, 0.4f)` survives `cloneAttributes` and a Clip
    round trip. A new shape is Flat and `isShaded()` is false.
  - Brush Lab: drawing a recipe with `L1.shading = metal` through the module (as
    `FlowRecipeCheck`'s module draws) gives shapes with `getShading() == SHADE_METAL` and depth
    0.5.
- [ ] **Step 2:** `./build.sh && $S/checks.sh ShadingCheck`. Expected: FAIL (compile).
- [ ] **Step 3:** Implement the recipe, shape and module parts above. Shading is never written
  to SVG: `AlcSession`'s SVG writer is untouched.
- [ ] **Step 4:** `$S/checks.sh ShadingCheck RecipeCheck BlendCheck FlowRecipeCheck
  LabWindowCheck`. Expected: all ok.
- [ ] **Step 5:** ASCII check; commit "Stroke shading 1: shading on the layer and the stroke".

### Task 2: Stroke light controls on the Effects tab

**Files:**
- Modify: `src/org/alchemy/core/AlcGpuFx.java`:
  - statics and prefs for the seven keys;
  - add them to `KEYS` so presets, morph and MIDI learn carry them;
  - a "Stroke light" group in the Effects window, shown and live whether or not the effects
    are on;
  - `ShadeFrame shadeFrame()`.
- Modify: `src/org/alchemy/core/AlcControl.java`: the keys are reachable by
  `set_control` / `get_control` as other Effects keys are (follow how `kaleido` is exposed).
- Create: `tools/tests/org/alchemy/core/StrokeLightCheck.java`

**Interfaces:**
- Produces `static final class AlcGpuFx.ShadeFrame` with these fields:
  - `float lightX, lightY` (unit vector; the angle plus a music swing of lightMove × the pump);
  - `float shine` (0..1);
  - `float bend` (px at full height, `bend/100 * 24`);
  - `float ripple` (0..1 times the kick envelope);
  - `float travelPhase` (0..1, `fract(beatPhase * travelSpeed / 100)`);
  - `float travelWidth` (0.02..1);
  - `float timeSec`.
- `static AlcGpuFx.ShadeFrame AlcGpuFx.shadeFrame()` works when `on` is false.

- [ ] **Step 1: Write `StrokeLightCheck` (fails)** with these assertions:
  - the defaults are 315/40/60/40/30/100/15;
  - values clamp to the ranges;
  - a preset with `shine=90;bend=10` applies, morphs and is saved;
  - `shadeFrame()` with Light 0 and Light moves 0 gives light (1, 0) ±0.01;
  - Light 90 gives (0, 1);
  - travelPhase advances with the beat clock;
  - `shadeFrame()` is not null with the effects off;
  - all seven keys are in `KEYS`.
- [ ] **Step 2:** Build and run it. Expected: FAIL.
- [ ] **Step 3:** Implement. Group order in the window: Light, Light moves, Shine, Bend,
  Ripple, Travel speed, Travel width. Tooltips are one line each in plain words.
- [ ] **Step 4:** `$S/checks.sh StrokeLightCheck` plus the existing Effects checks
  (`GpuFxCheck` or whichever `final3.sh` lists for Effects). Expected: ok.
- [ ] **Step 5:** ASCII check; commit "Stroke shading 2: Stroke light on the Effects tab".

### Task 3: The card draws the shading

**Files:**
- Create: `src/org/alchemy/core/AlcGpuShade.java`: shaders, the mask target, the passes and
  timings. It is called from `AlcGpu.Engine` on the card thread.
- Modify: `src/org/alchemy/core/AlcGpu.java`:
  - `plan` records the indices of shaded shapes;
  - `drawRange` skips Glass shapes;
  - after the main picture is complete (before the Effects tab's `effects` and before
    `readBack`), call `AlcGpuShade.apply(...)`;
  - `status()` adds ", shading N strokes" when it ran.
- Modify: `src/org/alchemy/core/AlcGpuFx.java` / `AlcCanvas.java`: keep the frame clock
  running while the card is active and any shaded stroke is on the canvas, so the screen keeps
  the card's picture at rest (as `startClock` does for the effects).
- Create: `tools/tests/shade.sh` (launches the app with `-Dkinseam.gpu=true`, as `blend.sh`
  with GPU=1 does, and reads the card's picture the way `blend.sh` does) and
  `tools/tests/org/alchemy/core/ShadeCheck.java` (pure maths: the along-the-stroke numbers).

**Interfaces:**
- Consumes `AlcShape.getShading()/getShadeDepth()/getTravel()/isShaded()` (Task 1) and
  `AlcGpuFx.shadeFrame()` (Task 2).
- Produces:
  - `static float[] AlcGpuShade.along(java.awt.Shape s, float flatness)`: one number 0..1 per
    flattened vertex. For a single closed subpath of 4 or more points: out along the first
    half and back along the second, by arc length. For several subpaths: subpath index /
    (count - 1), the same for all its vertices. For one point: 0.
  - `static boolean AlcGpuShade.ranLastFrame()`.
  - `static float[] AlcGpuShade.msLastFrame()`: Metal, Glass, Travel.
- Algorithm (pass order on the resolved main picture `mainTex`):
  1. Mask pass into a single-sample RGBA16F target, at the frame size times rs:
     R = Metal coverage, G = Glass coverage, B = depth × coverage, A = Travel pulse ×
     coverage. Stencil-then-cover per shape, as `drawGeo` does. Glass also writes its
     premultiplied colour into a second attachment. The Travel pulse is
     `smoothstep` bump of `|along - travelPhase|` (wrapping) under `travelWidth/2`, times
     travel, interpolated per vertex from `along` in a strip built from the outline halves.
     Shapes of several subpaths use the uniform per-subpath value.
  2. Height: `blur2` of R+G at two radii (2 px and 14 px, times rs). height =
     mix(small, large, B / max(R+G, eps)). normal = gradient of height.
  3. Composite into the picture:
     - Metal: colour × (0.35 + 0.65 × diffuse) + spec × shine, with Blinn-Phong spec at power
       `8 + 120 × shine`, inside R.
     - Glass: sample `mainTex` at uv + normal × bend + ripple × sin(20 × height + 6 × time),
       times (1 - tint alpha × 0.5) + tint.
     - Travel: add the stroke colour × A × 1.5, then clamp.

- [ ] **Step 1: Write `ShadeCheck` (fails):**
  - `along` of a 20-point closed ribbon outline gives 0 at both ends of the first half, 1 at
    the turn, and rises monotonically on the first half;
  - three subpaths give 0, 0.5, 1;
  - one point gives 0.
- [ ] **Step 2: Write `shade.sh` (fails)**, each check on the card's picture:
  - **Nothing shaded:** the frame equals the frame before this task's code (a stored
    checksum of a Flat scene made at Step 2, before the change).
  - **Metal:** a 40 px Metal ribbon differs from the same ribbon Flat inside the stroke. Its
    brightest pixel is inside the stroke, at least 25 levels above the Flat colour. Light 0
    vs Light 180 move the brightest pixel to opposite sides of the centre line.
  - **Glass:** vertical black and white stripes behind a Glass blob are offset under the
    blob (some pixel changes by over 100 levels) and identical more than 30 px outside it.
  - **Travel:** on a 600 px Travel line, the brightest x moves by over 40 px between two grabs
    250 ms apart at 120 bpm.
  - **At rest:** 2 s after the pen lifts with Motion off, a Metal stroke still differs from
    Flat.
  - **Processor and SVG:** with `-Dkinseam.gpu=false` the same scene equals the Flat scene.
    `canvas_file export_svg` of the shaded scene equals that of the Flat scene, byte for byte
    after the date line.
  - **Review Focus 2:** transparent Spout background (`set_control` as blend.sh does) with
    Glass: at the blob's centre, alpha > 0 and the RGB is no darker than the tint × alpha − 3.
  - **Review Focus 3:** render scale 0.5 (Performance), Metal: the brightest pixel is still
    inside the stroke.
  - **Review Focus 5:** 300 short Metal strokes: `msLastFrame()[0]` (via the `performance`
    tool's gpu line) is under 3x the single-stroke figure.
- [ ] **Step 3:** Run both. Expected: ShadeCheck FAIL (compile); shade.sh FAIL on Metal.
- [ ] **Step 4:** Implement `AlcGpuShade` and the `AlcGpu` hooks. With no shaded shape,
  `apply` returns before binding anything.
- [ ] **Step 5:** Run `ShadeCheck`, `shade.sh`, `blend.sh` (GPU=1) and `$S/checks.sh
  BlendCheck`. Expected: all ok.
- [ ] **Step 6:** ASCII check; commit "Stroke shading 3: Metal, Glass and Travel on the card".

### Task 4: Brush Lab window, Brush Cost, examples, MCP, manual

**Files:**
- Modify: `src/org/alchemy/core/AlcBrushLabWindow.java`:
  - per layer, a **Shading** box (Flat, Metal, Glass), labelled as Style is;
  - Depth shown only for Metal and Glass, Travel always;
  - the one-line note when the card is off: "Shading shows with Draw with: Graphics card".
- Create: `src/org/alchemy/core/AlcShadeCost.java`:
  - `static List<AlcCostProbe.Part> causes(AlcRecipe r)` gives one Part per used effect:
    "Metal shading: about X ms a frame on the graphics card, shared by every Metal stroke",
    "Glass: ...", "Travel: ...";
  - the fix is "Flat (no shading)" for Metal and Glass, or "a smaller Depth" when Depth > 50;
  - ms comes from `AlcGpuShade.msLastFrame()` when it ran in the last 2 s, else "measured
    once it's drawn on the graphics card" with ms 0;
  - called from `AlcCostProbe` where `AlcFlowCost.causes` is.
- Modify: `src/org/alchemy/core/AlcRecipes.java`: built-ins after Kick Bottle:
  - **Chrome Ribbon**: `layer = ribbon`, `L1.width = 18`, `L1.shading = metal`,
    `L1.depth = 60`, wire `L1.depth <- Bass, smooth, 0.6 .. 1.4, live`, pins
    `L1.width, L1.depth`;
  - **Glass Ink**: Ink in Water's flow settings, `layer = ribbon`, `L1.width = 24`,
    `L1.shading = glass`, `L1.depth = 70`, pins `L1.width, L1.depth`;
  - **Pulse Lines**: `layer = lines`, `L1.count = 3`, `L1.width = 2`, `L1.travel = 80`, wire
    `L1.travel <- Kick, straight, 0.3 .. 1, live, decay 200`, pins `L1.travel, L1.count`.
- Modify: `src/org/alchemy/mcp/McpTools.java`: the brush_lab recipe text lists the three keys.
  The Effects description lists the seven Stroke light keys.
- Modify: `docs/MANUAL.md`: a "Shading: Metal, Glass and Travel" section after the layer
  settings, the Stroke light group under Effects, the three examples, a Brush Cost bullet, and
  "Shading shows on screen and in Spout with the graphics card; saved pictures and SVG are
  Flat".
- Tests:
  - `LabWindowCheck`: Flat has no Depth; Metal has Depth; Travel is always there.
  - `RecipeCheck`: the new built-ins have 2–4 pins.
  - New `ShadeCostCheck`: Chrome Ribbon names Metal shading, Pulse Lines names Travel, Ink
    in Water names neither.
  - `shade.sh`: the three built-ins draw, are wired, and are all vector.

- [ ] **Step 1:** Add the test assertions above. Run them. Expected: FAIL.
- [ ] **Step 2:** Implement.
- [ ] **Step 3:** Run `$S/checks.sh LabWindowCheck RecipeCheck ShadeCostCheck ShadingCheck
  BrushPicturesCheck BrushListCheck CostProbeCheck BrushCostsCheck` and `shade.sh`. Expected:
  all ok.
- [ ] **Step 4:** ASCII check; commit "Stroke shading 4: Lab, Brush Cost, examples, MCP,
  manual".

### Task 5: Suite and installer

- [ ] Add `ShadingCheck StrokeLightCheck ShadeCheck ShadeCostCheck` to `final3.sh`'s core
  checks line, and `shade.sh` beside `blend.sh`.
- [ ] Full suite until FINAL CHECKS OK (`$S/final3.sh`, the usual reset first).
- [ ] Push. Build installer 2026.12.21.28 (rel28/chk28). Check that it holds `AlcGpuShade`,
  the brushLab module with the shading code, and `lib/ffmpeg.exe`. Send it zipped.
- [ ] Ask the user before merging. Note that the looks and speed were tested only on a
  software card.
