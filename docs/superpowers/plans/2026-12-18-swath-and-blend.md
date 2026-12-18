# Swath and Blend Modes Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A loud/quiet "Swath" recipe in the Brush Lab (Tint setting, bar/square stamps) and a per-stroke Blend mode for every brush.

**Architecture:** Swath is data plus small additions to `AlcRecipe`/`AlcStamps`/`BrushLab`. Blend is a field on `AlcShape`, taken from the canvas when a shape is made, honoured by one custom Java2D `Composite` (`AlcBlend`) in `paintShapes`, by blend functions in `AlcGpu`, and by the PDF and SVG writers.

**Tech Stack:** Java 8 source level (JDK 25 build), Java2D, LWJGL OpenGL 3.3, iText (PDF), Batik (SVG), Python MCP test scripts.

**Spec:** `docs/superpowers/specs/2026-12-18-swath-and-blend-design.md`

## Global Constraints

- Java sources ISO-8859-1 and ASCII only: `LC_ALL=C grep -nP '[^\x00-\x7F]' <files>` prints nothing for touched files.
- Build: `export PATH=/tmp/claude-0/s/790428039647/scratchpad/jdk/jdk-25.0.5.1+2/bin:$PATH; ./build.sh`; module: `./build-module.sh modules-2.0/brushLab <outdir>` (build.sh also builds modules into `dist`).
- With every stroke on Normal, output is pixel-identical to before and no slower.
- Old recipes and sessions load and look the same.
- Blend modes, in this order, ids 0..6: Normal, Add, Screen, Multiply, Lighten, Darken, Difference.
- Blend maths (spec 7.3): `Cr = (1-ab)*Cs + ab*B(Cb,Cs)`, then source-over with the source alpha; Add B = min(1, Cb+Cs).
- Commits on `claude/swath-blend` with the session trailers; no merge to master.
- MCP-driven tests need Xvfb on `:99` and `DISPLAY=:99`; redirect long output to a file, `< /dev/null`.

## Review Focus

1. Blend over a see-through background (Spout transparency, `transparent` render path): no dark halos; an Add stroke on transparent shows its own colour at its own alpha. Test in Task 3 (`over transparent` cases).
2. Antialiased edges with a custom Composite: the edge pixels blend, not a hard rim. Test in Task 3 (edge pixel strictly between backdrop and full blend).
3. Undo/redo, Freeze and copies keep each stroke's blend. Tests in Task 3 (`cloneAttributes`) and Task 4 (blend.sh undo/redo).
4. Changing Blend in the middle of a Brush Lab stroke does not split the stroke. Test in Task 4.
5. Graphics card on, mixed blends in one frame: batches split at blend changes; Lighten/Darken/Difference frames fall back with the reason "a blend mode". Test in Task 5.

---

### Task 1: Recipe model - Tint, bar/square stamps, Swath built-in

**Files:**
- Modify: `src/org/alchemy/core/AlcRecipe.java`, `src/org/alchemy/core/AlcRecipes.java`, `src/org/alchemy/core/AlcStamps.java`
- Test: `tools/tests/org/alchemy/core/RecipeCheck.java`

**Interfaces:**
- Produces: `AlcRecipe.COLOURS` ends with `"tint"`; `AlcRecipe.STAMPS` ends with `"bar", "square"`; range key `tint` (0..100, def 0, label "Tint", tip "Where the colour sits between your first colour (0) and second colour (100)"); `keysFor` lists `"tint"` before `"opacity"` for every layer type; `AlcStamps.builtIn()` has 7 entries in `STAMPS` order; built-in "Swath".

- [ ] **Step 1: Write the failing tests** in RecipeCheck: 
  - `AlcRecipe.range("L1.tint")` is non-null with min 0, max 100, def 0.
  - `keysFor("stamps")`, `keysFor("ribbon")`, `keysFor("dots")`, `keysFor("lines")` each contain `"tint"`.
  - parse "layer = stamps\nL1.shape = bar\nL1.colour = tint\nL1.tint = 100\n" then write then parse: shape `bar`, colour `tint`, `get("L1.tint") == 100`.
  - `AlcStamps.builtIn().size() == AlcRecipe.STAMPS.length`; bar's bounds are 1/3 wide (x, along) by 1 tall (y, across), centred on 0; square 1 by 1, centred.
  - `range("size").max >= 300`.
  - `AlcRecipes.get("Swath")` is non-null, built-in, one stamps layer with shape `bar`, colour `tint`, and `wiresFor("L1.size")` and `wiresFor("L1.tint")` each hold one ink (`!live`) and one live wire, all with source `Level`.
  - Every old built-in still parses to the same `write()` text as before this task (capture the six strings in the test by running the old jar first).
- [ ] **Step 2: Run it, see it fail.** `javac -cp dist/Kinseam.jar -d $S/rc tools/tests/org/alchemy/core/RecipeCheck.java && java -Djava.awt.headless=true -cp $S/rc:dist/Kinseam.jar org.alchemy.core.RecipeCheck` - Expected: FAIL lines for tint/bar/Swath.
- [ ] **Step 3: Implement.** Add `"tint"` to COLOURS, `"bar", "square"` to STAMPS, `r("tint", 0, 100, 0, ...)`, raise size max 80 -> 300, add tint to `keysFor`. In `AlcStamps.builtIn()` append `new GeneralPath(new Rectangle2D.Double(-1/6.0, -0.5, 1/3.0, 1))` and `new GeneralPath(new Rectangle2D.Double(-0.5, -0.5, 1, 1))` (x is along the stroke, since `AlcLab.stamp` rotates by the stroke angle). Add the built-in:
  ```
  name = Swath
  path.smooth = 40
  path.wave = 8
  path.wavelength = 160
  layer = stamps
  L1.shape = bar
  L1.colour = tint
  L1.tint = 100
  L1.size = 120
  L1.spacing = 6
  L1.opacity = 180
  wire = L1.size <- Level, ease out, 0.35 .. 1.6, ink
  wire = L1.size <- Level, straight, 0.9 .. 1.1, live, decay 300
  wire = L1.tint <- Level, smooth, 0 .. 1, ink
  wire = L1.tint <- Level, straight, 0.9 .. 1.1, live, decay 400
  ```
- [ ] **Step 4: Rebuild, rerun RecipeCheck** - Expected: `RECIPE TESTS OK` (or the file's existing OK line).
- [ ] **Step 5: Commit** "Brush Lab: Tint setting, bar and square stamps, Swath recipe".

### Task 2: Brush Lab draws Tint

**Files:**
- Modify: `modules-2.0/brushLab/src/org/alchemy/create/BrushLab.java`, `src/org/alchemy/core/AlcLab.java`
- Test: `tools/tests/org/alchemy/core/LabMathCheck.java`, `tools/tests/brushlab.sh`

**Interfaces:**
- Consumes: Task 1 keys and names.
- Produces: `public static int AlcLab.tintSlot(float tint, int slots)` = `round(clamp(tint,0,100)/100 * (slots-1))`; `public static Color AlcLab.mix(Color a, Color b, float t)` (moved from BrushLab, same behaviour, t clamped).

- [ ] **Step 1: Failing tests.** LabMathCheck: `tintSlot(0,8)==0`, `tintSlot(100,8)==7`, `tintSlot(50,8)==4`, `tintSlot(-5,8)==0`, `tintSlot(250,8)==7`; `mix(BLACK, WHITE, 0.5f)` is (128,128,128). brushlab.sh: with colours `#F07AAE` / `#40C0FF` on black, select recipe Swath, draw a stroke; need > 2000 lit px; every lit pixel's hue lies between the two colours (allow blending with black: check the pixel's chroma direction, i.e. `r` and `b` ratios within the span of the two colours, tolerance 25); `list_controls` / Lab window lists Swath; LabWindowCheck: `hasItem("bar")`, `hasItem("tint")` after `load("Swath")`, and the Tint slider exists (`hasSlider("L1.tint")`).
- [ ] **Step 2: Run, see the unit checks fail** (`tintSlot` missing - compile error counts as RED) and the brushlab.sh Swath checks fail on the Task 1 jar (marks drawn in colour 1 only, as `tint` falls through to `mine`).
- [ ] **Step 3: Implement.** In `colour()`: `"tint"` returns `mix(c1, c2, t)` where for marks the caller passes the slot's fraction. In `layout()` for dots/stamps with colour `tint`: `steps = true`, slot colours `mix(c1, c2, k/7f)`, per mark `tint = s.value(pre + "tint", i, j, along, now)`, `slot = AlcLab.tintSlot(tint, SLOTS)`. For ribbon/lines with `tint`: one colour, `mix(c1, c2, s.value(pre+"tint", n/2, 0, 0.5f, now)/100)`.
- [ ] **Step 4: Rebuild, run LabMathCheck, LabWindowCheck, brushlab.sh** - Expected: their OK lines, including the earlier 25 Brush Lab checks.
- [ ] **Step 5: Commit** "Brush Lab: Tint colour per mark".

### Task 3: Blend on every shape, processor drawing

**Files:**
- Create: `src/org/alchemy/core/AlcBlend.java`
- Modify: `src/org/alchemy/core/AlcConstants.java`, `src/org/alchemy/core/AlcShape.java`, `src/org/alchemy/core/AlcCanvas.java`
- Test: `tools/tests/org/alchemy/core/BlendCheck.java` (new)

**Interfaces:**
- Produces:
  - `AlcConstants`: `BLEND_NORMAL=0, BLEND_ADD=1, BLEND_SCREEN=2, BLEND_MULTIPLY=3, BLEND_LIGHTEN=4, BLEND_DARKEN=5, BLEND_DIFFERENCE=6`.
  - `AlcBlend`: `public static final String[] NAMES` (the seven words), `public static final String[] KEYS` (`normal, add, screen, multiply, lighten, darken, difference`), `public static int byKey(String)` (-1 if unknown), `public static Composite composite(int blend)` (`AlphaComposite.SrcOver` for Normal, a cached `AlcBlend` instance otherwise), `public static int blendPixel(int blend, int src, int dst)` (ARGB non-premultiplied in and out; the spec 7.3 formula; the composite uses it), `public static boolean onCard(int blend)` (true for 0..3).
  - `AlcShape`: `int blend` field (package), `getBlend()/setBlend(int)`, constructors that do not take a blend read `Alchemy.canvas.getBlend()` when `Alchemy.canvas != null`, else Normal; `cloneAttributes` copies it.
  - `AlcCanvas`: `getBlend()`, `setBlend(int)` (clamped 0..6; refreshes the toolbar when present, like `setAlpha`, and also works in `sandbox`).

- [ ] **Step 1: Failing tests (BlendCheck, headless).**
  - `blendPixel` per mode, opaque red `0xFFFF0000` over opaque green `0xFF00FF00`: Normal red; Add `0xFFFFFF00`; Screen `0xFFFFFF00`; Multiply `0xFF000000`; Lighten `0xFFFFFF00`; Darken `0xFF000000`; Difference `0xFFFFFF00`. Over white: Multiply = red. Over black: Add/Screen/Lighten = red, Darken = black.
  - Over transparent `0x00000000`: every mode returns the source unchanged (`0xFFFF0000`); half-alpha red `0x80FF0000` over transparent gives alpha 0x80 and colour red (+-1).
  - Half-alpha red over opaque green, Add: `0xFF80FF00` +-1 (green stays, red half added).
  - Paint test: a 100x100 `TYPE_INT_ARGB` image filled green, an `AlcShape` red fill rect with `setBlend(BLEND_ADD)`, drawn through the canvas drawing code (`Alchemy.canvas` sandbox, as OutlineCheck sets up, calling `paintShapes`), centre pixel is yellow +-2; an antialiased circle's edge pixel has red strictly between 0 and 255 while green stays 255.
  - Normal unchanged: the same scene with all shapes Normal is pixel-identical to drawing with plain `g.setPaint/fill` (the old code path).
  - `cloneAttributes`: a copy of an Add shape is Add.
  - A shape made after `canvas.setBlend(BLEND_SCREEN)` is Screen; one made before stays Normal.
- [ ] **Step 2: Run, see it fail** (compile errors for the missing names are RED).
- [ ] **Step 3: Implement** `AlcBlend implements Composite` with a `CompositeContext` that reads src/dst rows via `getDataElements` when both colour models are `DirectColorModel` with 32-bit ARGB (premultiplied or not: un-premultiply in, re-premultiply out), else per-pixel via `ColorModel.getRGB(Object)` / `getDataElements(int, Object)`. In `paintShapes`: before each shape's fill/draw (and its Live Mirror copies), `if (shape.blend != 0) { saved = g2.getComposite(); g2.setComposite(AlcBlend.composite(shape.blend)); }`, restore after. PDF (`cb != null`) is left for Task 6.
- [ ] **Step 4: Rebuild, run BlendCheck, OutlineCheck, RenderMathCheck, StillCheck, and tools/tests/render.sh** - Expected: all OK; render.sh's pictures unchanged.
- [ ] **Step 5: Commit** "Blend modes: per-stroke blend drawn on the processor".

### Task 4: Blend on the toolbar, in MCP, and captured per Brush Lab stroke

**Files:**
- Modify: `src/org/alchemy/core/AlcToolBar.java`, `src/org/alchemy/core/AlcResourceBundle.properties`, `src/org/alchemy/core/AlcControl.java`, `src/org/alchemy/mcp/McpTools.java`, `modules-2.0/brushLab/src/org/alchemy/create/BrushLab.java`, and any brush that creates its shapes after pen-down (check `modules-2.0/vine`)
- Test: `tools/tests/blend.sh` (new)

**Interfaces:**
- Consumes: Task 3 names.
- Produces: toolbar combo (`refreshBlend()` on `AlcToolBar`, called by `AlcCanvas.setBlend`); `set_colors` takes `blend` (a key from `AlcBlend.KEYS`); `get_state`/`set_colors` results include `"blend": <key>`; unknown key -> error text listing the keys.

- [ ] **Step 1: Failing test, blend.sh** (pattern of brushlab.sh: launch with `-Dalchemy.audioDemo=true`, wait for `performance`):
  - `set_colors blend=add` returns blend `add`; `get_state` shows `add`; `set_colors blend=nope` returns an error naming the keys.
  - On a black background with Normal: draw two crossing strokes of `#FF0000` then `#00FF00` with the default brush; crossing pixel is green. Clear; same with `blend=add`: crossing pixel is yellow (r>200, g>200).
  - Per stroke: Normal stroke A, then `blend=add`, stroke B crossing A; `set_colors blend=normal`; screenshot: crossing still yellow. `undo` then `redo`: still yellow.
  - Brush Lab: select Brush Lab, recipe Swath, start a slow `draw_stroke` (duration 1500 ms) in a thread, call `set_colors blend=add` at 500 ms; after it finishes, its pixels are all drawn the same way: compare with a stroke drawn wholly Normal on the same path; the difference is < 2% of lit pixels.
- [ ] **Step 2: Run, see it fail** (`blend` ignored by `set_colors`).
- [ ] **Step 3: Implement.** Toolbar: a `JComboBox` (or `AlcSubComboBox` if it matches the look) with `AlcBlend.NAMES`, added to `transparencyBox` after the slider, tooltip from `blendDescription = How the strokes you draw next mix with what is under them`, title `blendTitle = Blend`. Selection -> `Alchemy.canvas.setBlend(i)`. Not saved between runs and no undo step (same as transparency - Ruling in ledger). `AlcControl.setColors` and the state map gain blend; `McpTools` `set_colors` schema gains `blend` with the keys as enum. BrushLab `Stroke` gains `final int blend = Alchemy.canvas.getBlend()` and `layout()` calls `s.shapes[idx].setBlend(s.blend)` when it makes a shape. Do the same in any brush found to create shapes after pen-down.
- [ ] **Step 4: Rebuild, run blend.sh and brushlab.sh** - Expected: `BLEND TESTS OK`, `BRUSH LAB TESTS OK`.
- [ ] **Step 5: Commit** "Blend modes: toolbar choice, MCP, kept per stroke".

### Task 5: Blend on the graphics card

**Files:**
- Modify: `src/org/alchemy/core/AlcGpu.java`
- Test: `tools/tests/blend.sh` (GPU section)

**Interfaces:**
- Consumes: `AlcShape.getBlend()`, `AlcBlend.onCard(int)`.

- [ ] **Step 1: Failing test.** In blend.sh, a second launch with `-Dkinseam.gpu=true` (the same switch mac_fallback.sh uses). If `performance`'s `gpu` text says the card is not available, print `GPU: skipped (no card)` and skip. Otherwise: draw the Normal/Add crossing scene; crossing pixel matches the processor run within 2/255 per channel; `performance` gpu text does not mention "processor used for a blend mode". Then a Lighten stroke: gpu text says "processor used for a blend mode" and the pixel matches the processor.
- [ ] **Step 2: Run, see it fail** (Add drawn as Normal on the card: crossing green).
- [ ] **Step 3: Implement.** In the frame's paint check loop (where `fallback("a custom paint")` is), `if (!AlcBlend.onCard(shape.getBlend())) return fallback("a blend mode");`. In the shape loop: keep `int cur = 0`; when `s.getBlend() != cur`, `batchFlush()` then set the blend function: Normal `GL_ONE, GL_ONE_MINUS_SRC_ALPHA`; Add `GL_ONE, GL_ONE`; Screen `GL_ONE, GL_ONE_MINUS_SRC_COLOR`; Multiply `GL_DST_COLOR, GL_ONE_MINUS_SRC_ALPHA`. Reset to Normal after the loop. Check every other `glBlendFunc` site still sets its own state.
- [ ] **Step 4: Rerun blend.sh** - Expected: `BLEND TESTS OK` with the GPU section run or skipped with its reason printed.
- [ ] **Step 5: Commit** "Blend modes: Add, Screen, Multiply on the graphics card".

### Task 6: Blend in PDF and SVG export

**Files:**
- Modify: `src/org/alchemy/core/AlcCanvas.java` (`paintShapes`, PDF branch), `src/org/alchemy/core/AlcSession.java` (`saveSVG`), maybe `src/org/alchemy/core/AlcBlend.java`
- Test: `tools/tests/org/alchemy/core/BlendCheck.java` (export section)

- [ ] **Step 1: Failing tests.** Export a canvas holding one Add rect and one Screen rect to SVG via `saveSVG` into a temp file; the text contains `mix-blend-mode` with `plus-lighter` and `screen`. Export to PDF via the session's PDF save; the file's bytes contain `/BM /Screen` (both modes map to Screen in PDF). A Normal-only canvas's SVG has no `mix-blend-mode`.
- [ ] **Step 2: Run, see it fail.**
- [ ] **Step 3: Implement.** PDF: when `cb != null` and blend != Normal, `cb.saveState(); PdfGState gs = new PdfGState(); gs.setBlendMode(<PdfName for the mode>); cb.setGState(gs);` draw, `cb.restoreState()`. Map Add -> Screen, Lighten/Darken/Difference/Multiply/Screen to their PDF names (check the iText jar has `PdfGState.BM_*`; else `new PdfName("Screen")`). Do not set the custom Composite on the PDF graphics. SVG: give the `SVGGeneratorContext` an extension handler whose `handleComposite` returns a descriptor writing `mix-blend-mode: <key>` (Add -> `plus-lighter`) into the element's style. If Batik will not carry it, the fallback is a post-pass over the DOM that sets the style on the elements drawn while a blended composite was current - record which path was taken as a ledger Ruling.
- [ ] **Step 4: Rebuild, rerun BlendCheck** - Expected: OK, including the export cases.
- [ ] **Step 5: Commit** "Blend modes: kept in PDF and SVG export".

### Task 7: Docs, gallery, full suite, test build

**Files:**
- Modify: `README.md`, `docs/MANUAL.md` (Brush Lab section: Tint, bar/square, Swath; new "Blend modes" section with a table of the seven and what each does on black and on white; note that Lighten/Darken/Difference draw on the processor), `PROJECT-NOTES.md`, `docs/BRUSHES.md`, `docs/Kinseam-Manual.pdf` (regenerate as before), gallery image `docs/manual/brushes/swath.jpg`.

- [ ] **Step 1:** Write the docs; make the gallery picture with the Swath recipe on demo audio through MCP `screenshot`.
- [ ] **Step 2:** Run the whole suite (all `tools/tests/*.sh` that ran last round and all `*Check.java`), log to `$S/suite.log` - Expected: every step OK (rerun known flakes `render`/`outline` once before calling a failure real).
- [ ] **Step 3:** Commit "Swath and blend modes: docs"; push `claude/swath-blend`.
- [ ] **Step 4:** Test build `KINSEAM_VERSION=2026.12.18.4`: Windows installer + zip, Mac Apple silicon + Intel zips (checked with `mac_bundle.py`), add `claude/swath-blend` to `.github/workflows/mac-app.yml` with that version for the DMGs.

## Self-review notes

- Spec coverage: 6.1 Task 1/2; 6.2 Task 1; 6.3 Task 1; 6.4 Task 1; 7.1-7.2 Task 3/4; 7.3-7.4 Task 3; 7.5 Task 5; 7.6 Task 6 (Spout/recording follow the drawn frame; see-through checked in Task 3); 8 spread across tasks; 9 order kept.
- Rulings already taken in this plan (ledger them at the task): size max raised to 300 so Swath can use 120 (spec 6.3); Swath opacity 180 of 255 is the spec's "70"; blend lives in `set_colors` next to `alpha` and follows transparency (not saved, no undo step) rather than `set_control`, because transparency, which the spec says to copy, works that way.
