# Motion Tunnel and Carry Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a fifth Motion style, Tunnel, with a Fog slider, and let strokes that a brush is still animating travel with Motion in every style.

**Architecture:** AlcMotionMath gains the pure Tunnel maths and fog. AlcShape gains a draw-time `carry` transform and a `fade`. Every renderer draws `drawPath()` and `getPaint()` / `drawAlpha()`. AlcMotion's per-frame work moves into a testable `stepShapes(...)`: live strokes accumulate carry, quiet carried strokes are baked, and Tunnel sets fade and deletes strokes that are off the page or have shrunk to nothing.

**Tech Stack:** Java 8 source level (Swing, Java2D, LWJGL path in AlcGpu). Tests are plain `main()` check classes in tools/tests/org/alchemy/core, run with `$S/checks.sh`.

**Spec:** docs/superpowers/specs/2026-12-19-motion-tunnel-design.md

## Global Constraints

- Java sources stay ASCII (`LC_ALL=C grep -nP '[^\x00-\x7F]'` prints nothing for the files touched).
- Build: `S=/tmp/claude-0/s/790428039647/scratchpad; export PATH=$S/jdk/jdk-25.0.5.1+2/bin:$PATH; ./build.sh`.
- Run checks with `$S/checks.sh <CheckClass...>` (DISPLAY=:99 must be up).
- Settings line: `on;style;spin;zoom;driftX;driftY;music;kick;breathe;centre;fog`. Ten-field lines parse with fog 40.
- Fog: 0-100, default 40, Tunnel only. Tunnel per-stroke scale `k = factor ^ (1 + 2 * d / R)`.
- Bake a carry after 15 quiet frames.
- Commits: `git -c user.name=Claude -c user.email=noreply@anthropic.com commit` with the session trailers.

## Review Focus

1. A brush that skips one frame (its timer slower than Motion's): the stroke must not jump back to where it was drawn. Covered by the quiet-frames test in Task 3.
2. A Mirror stroke that is also carried: the copies must follow the carried stroke (copy = mirror * carry). Covered in Task 2.
3. Undo, autosave and .kcanvas snapshots of a carried stroke store the carried place. Covered in Task 2.
4. Old scene and set lines (ten fields) still load, with fog 40. Covered in Task 1.
5. A gradient stroke in fog keeps its gradient, faded, and a texture stroke is untouched. Covered in Task 2.

---

### Task 1: Tunnel maths, fog and the settings line

**Files:**
- Modify: `src/org/alchemy/core/AlcMotionMath.java`
- Test: `tools/tests/org/alchemy/core/MotionCheck.java`

**Interfaces:**
- Produces: `AlcMotionMath.TUNNEL = 4`; `STYLES[4] = "Tunnel"` with a tip; `transform(TUNNEL, ...)`;
  `static float fog(int fog, Point2D.Float c, Rectangle2D b, Rectangle2D view)`;
  `Settings.fog` (int); `toString()` with 11 fields; `parse` accepting 10 or 11 fields.

- [ ] **Step 1: Add failing checks to MotionCheck**
  - The Tunnel stroke at c+(100,0), with factor 1.1 and view 1000x800 (R = 640.3), has its middle moved out along +x, with a scale of `1.1^(1+2*100/R)`. Its width is 20 times that scale.
  - The far stroke at c+(400,0) grows by more than the near one, and its middle moves out more.
  - Factor 1/1.1: the stroke shrinks and its middle moves towards c.
  - `fog(100, c, tiny rect at c, view) < 0.05`; `fog(100, c, rect at c+(400,0), view) == 1`; `fog(0, ...) == 1` everywhere; `fog(50, at c) ~ 0.5`.
  - Round trip: a Settings with style 4 and fog 70 survives `toString()` and `parse`. The ten-field `"on;1;5;5;0;0;50;30;0;0"` parses with fog 40. Fog 150 clamps to 100. `STYLES.length == 5`.
- [ ] **Step 2: Build and run.** `./build.sh && $S/checks.sh MotionCheck`. Expected: compile FAIL (no TUNNEL / fog).
- [ ] **Step 3: Implement** the TUNNEL case (translate to c plus drift, rotate by angle, scale k, translate back), `fog` with smoothstep, and the Settings field, toString and parse.
- [ ] **Step 4: Run.** Expected: `ok   MotionCheck`.
- [ ] **Step 5: Commit** "Motion: Tunnel maths, fog and the settings line".

### Task 2: Carry and fade on AlcShape, honoured by every renderer and snapshot

**Files:**
- Modify: `src/org/alchemy/core/AlcShape.java`, `AlcCanvas.java`, `AlcParallel.java`, `AlcOutline.java`, `AlcGpu.java`, `AlcDotSprites.java`, `AlcCanvasStore.java`
- Test: create `tools/tests/org/alchemy/core/CarryCheck.java`

**Interfaces:**
- Produces on AlcShape (package-private unless noted):
  - `AffineTransform getCarry()`, `void setCarry(AffineTransform t)` (null clears; bumps changes)
  - `GeneralPath drawPath()` (cached on path identity and `changes`)
  - `float getFade()`, `void setFade(float f)` (clamped 0..1; bumps changes only when it changes)
  - `int drawAlpha()`
  - `void bakeCarry()`
  - `getPaint()` faded
  - `drawBounds()` built from `drawPath()`

- [ ] **Step 1: Write CarryCheck (failing)**
  - A 10x10 square fill at (10,10) with carry translate(50,0): `drawPath().getBounds2D()` has x 60. `getPath()` is unchanged. `drawBounds()` contains (65,15).
  - Rendering through `AlcParallel.drawShape` into a 120x60 ARGB image: the pixel at (65,15) is painted and (15,15) is not.
  - The same shape with Mirror `[translate(0,30)]` and the carry: the pixel (65,45) is painted (the copy follows the carry), and (15,45) is not.
  - Dots: a shape with `setDots` (one ELLIPSE dot r=5 at (15,15), path from `AlcDotSprites.outline` if public, otherwise an Ellipse2D path) and carry translate(50,0) draws at (65,15) and not at (15,15).
  - `setFade(0.5f)` on an alpha-255 red fill: `getPaint()` is a Color with alpha 127 or 128, and `drawAlpha()` is 127 or 128. `getAlpha()` stays 255.
  - A gradient shape faded 0.5 gives a GradientPaint whose colours have half alpha. A texture paint is returned as is.
  - `bakeCarry()`: path bounds x 60, carry null, `drawPath() == getPath()`. Spine points and gradient points have moved by 50.
  - Snapshot: `AlcCanvasStore` stores the carried path. Test it through the package-private method the snapshot uses. If there is none, extract `static GeneralPath savedPath(AlcShape s)` in AlcCanvasStore and test that.
  - The GPU geometry: `AlcGpu$Engine` build of the carried shape (reflection, as GpuGeoCheck does) has vertex x values at 60 or more.
- [ ] **Step 2: Run.** `$S/checks.sh CarryCheck`. Expected: compile FAIL.
- [ ] **Step 3: Implement on AlcShape.** In `getPaint()`, cache the faded Color or GradientPaint against (colour, gradient, fade).
- [ ] **Step 4: Renderers draw `drawPath()`.**
  - AlcCanvas: the main loop at about lines 3034-3085 (including `drawTransparentGradient`) and the draw at about 429.
  - AlcParallel `drawPlain`.
  - AlcOutline.
  - AlcGpu `prepare`: the key and the tessellation both use `drawPath()`. Mirror and carry geometry are built carried, so `drawGeo` needs nothing new.
  - AlcDotSprites `draw0`: `m = dev o carry` for the main stamp and `dev o mt o carry` for each copy; use `drawAlpha()`; any fallback fills `drawPath()`.
  - AlcCanvasStore snapshot: `savedPath` = `restingPath` moved by the carry.
- [ ] **Step 5: Run** `./build.sh && $S/checks.sh CarryCheck BlendCheck GpuGeoCheck OutlineCheck`. Expected: all ok.
- [ ] **Step 6: Commit** "Strokes can carry a Motion move and a fade; every renderer and snapshot honours them".

### Task 3: AlcMotion moves animated strokes and runs Tunnel

**Files:**
- Modify: `src/org/alchemy/core/AlcMotion.java`
- Test: create `tools/tests/org/alchemy/core/MotionCarryCheck.java`

**Interfaces:**
- Consumes: Task 1 (`TUNNEL`, `fog`), Task 2 (`setCarry`, `getCarry`, `bakeCarry`, `drawPath`, `setFade`, `drawBounds`).
- Produces: `List<AlcShape> stepShapes(List<AlcShape> shapes, Rectangle2D view, Point2D.Float centre, double angle, double factor, float dx, float dy)`, package-private. It returns the strokes to delete and does not remove them. `step()` calls it and removes them. A package-private `fog` int field is loaded and saved as pref "fog" (default 40). `settings()` and `apply()` carry fog.

- [ ] **Step 1: Write MotionCarryCheck (failing).** Use a fresh `AlcMotion` state through `AlcMotion.get()`, setting `style`, `fog` and `cull` directly. Cases:
  - A static square, Together, factor 2 about (0,0), over two frames (the first frame only registers it): its path has moved, with no carry.
  - Live: before each frame, replace the shape's path with a fresh copy of the original (as a brush does). After 3 frames at factor 2 about (0,0), `getPath()` is the brush's copy (not moved), and `drawPath()` bounds are scaled by 2^k (k = the frames it was live after registration).
  - Skipped frame: live for 3 frames, then 1 frame without a new path, then live again. `drawPath()` keeps growing; it never drops back to the brush copy.
  - Quiet for 15 frames: carry baked (`getCarry() == null`), and the path holds the carried place.
  - Tunnel and cull: a stroke moved beyond the view (fully off) is in the returned list. A stroke still partly on the view is not.
  - Tunnel, factor < 1: a stroke shrunk below 0.4 px is returned. With fog 100, a stroke at the centre gets fade < 0.1.
  - Back to Together: fade is reset to 1.
  - Cull off: nothing is returned.
- [ ] **Step 2: Run.** Expected: compile FAIL (no stepShapes).
- [ ] **Step 3: Implement.** `seen` becomes an identity map from shape to a small `Track {GeneralPath path; int quiet;}`. Live: `move` comes from the carried bounds, then `carry = move.concatenate(old carry)`. Static with carry: count quiet frames; bake at 15, before moving in place (until then keep composing the carry instead of moving the path). Tunnel: fade from `fog(...)` of the draw bounds; delete when the draw bounds miss the view, are under 0.4 px while factor < 1, or fade < 0.02 while factor < 1. Other styles: today's keep-rect rule, and fade reset to 1.
- [ ] **Step 4: Run** `./build.sh && $S/checks.sh MotionCarryCheck MotionCheck CarryCheck`. Expected: all ok.
- [ ] **Step 5: Commit** "Motion: animated strokes travel with it (carry); Tunnel fades and deletes".

### Task 4: Controls, MCP, docs

**Files:**
- Modify: `src/org/alchemy/core/AlcMotionControls.java` (Fog slider, 0-100), `src/org/alchemy/core/AlcControl.java` (`motion`: `fog` in, `fog` out), `src/org/alchemy/mcp/McpTools.java` (schema: Tunnel in the style description, `fog` number), `docs/MANUAL.md`, `docs/PROJECT-NOTES.md`, `docs/Kinseam-Manual.pdf` (`tools/manual/make-pdf.sh`)
- Test: extend `tools/tests/org/alchemy/core/MotionCarryCheck.java`

- [ ] **Step 1: Failing checks.**
  - `AlcControl.motion({style:"Tunnel", fog:70})` returns JSON with `"style":"Tunnel"` and `"fog":70`, and `AlcMotion.get().settings().fog == 70`.
  - `AlcMotionControls.home("Fog", x)` names a real slider. Build the controls, as the existing Motion checks do; if that needs a display, run with DISPLAY=:99.
- [ ] **Step 2: Run.** Expected: FAIL.
- [ ] **Step 3: Implement** the slider (the Set writes `m.fog` and saves), MCP in and out, and the docs (the Tunnel style, Fog, the deletion rule, the animated-stroke behaviour, the Breathe limit).
- [ ] **Step 4: Run** `./build.sh && $S/checks.sh MotionCarryCheck MotionCheck CarryCheck`, then the full suite `$S/final3.sh`. Expected: all ok.
- [ ] **Step 5: In-app check.** Relaunch with MCP, draw Pulse Shapes and Glitter strokes, set Together zoom 80: the animated strokes travel (screenshot). Then Tunnel zoom 60 fog 60: strokes fly out and the stroke count drops as they leave (screenshot plus `kinseam_status`).
- [ ] **Step 6: Commit** "Motion Tunnel: controls, MCP and manual".
