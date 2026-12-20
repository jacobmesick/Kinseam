# Shape layer and grain Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Brush Lab gets a `shape` layer (Shapes-brush solid shapes with styles), recipe-saved Fill, and canvas-pinned greyscale grain on any layer.

**Architecture:** Model in AlcRecipe; grain loading/tinting/caching in a new core class AlcGrain; drawing in the brushLab module; editing in AlcBrushLabWindow.

**Tech Stack:** Java (ASCII), java.awt.TexturePaint, Python (numpy, Pillow) for starter grains, MCP tests.

**Spec:** `docs/superpowers/specs/2026-12-20-shape-texture-design.md`

## Global Constraints

- Java sources ASCII only. Older recipes read and write byte-for-byte as before (new keys omitted at defaults: style only on shape layers, texture only when set, grain 100 / strength 100 omitted, fill only when set).
- A layer without texture draws exactly as before; one gesture = one Undo step.

## Review Focus

- A recipe naming a texture file that is missing or not an image: draws plain colour, no exception.
- A textured layer with Live wires on opacity or tint: the tile cache stays bounded (no tile per frame).
- Shape layer from a single tap or a straight line (no area): no exception, draws nothing or an outline.
- Recipe fill = tap with nothing enclosing the tap: nothing drawn.
- SVG export of a textured stroke: the file is valid SVG with the tile embedded once per tile.

---

### Task 1: Recipe model

**Files:** Modify `src/org/alchemy/core/AlcRecipe.java`; Test `tools/tests/org/alchemy/core/RecipeCheck.java`

**Interfaces (produces):** `TYPES` gains "shape"; `STYLES = {"fill","outline","both","sketch"}`; `FILLS = {"off","loop","tap"}`; `Layer.style` (default "fill"), `Layer.texture` (default ""); ranges `grain` 10..400 def 100, `strength` 0..100 def 100; `keysFor("shape") = width, tint, opacity` and every type's keys end with grain, strength; recipe field `fill` (default ""); `setType` keeps style and texture.

- [ ] Step 1: RecipeCheck: shape layer round trip (`layer = shape`, `L1.style = both`); unknown style -> fill; style not written for ribbons; texture written only when set and read back (with a '#' in the name kept); grain/strength omitted at 100, kept otherwise; `fill = loop` round trip, unknown fill -> ""; setType keeps style and texture; an older recipe text writes exactly as before.
- [ ] Step 2: run, Expected FAIL. Step 3: implement. Step 4: `RecipeCheck OK`. Step 5: commit.

### Task 2: AlcGrain and starter grains

**Files:** Create `src/org/alchemy/core/AlcGrain.java`, `tools/make-grains.py`, `textures/grain/*.png`; Test `tools/tests/org/alchemy/core/GrainCheck.java`

**Interfaces (produces):** `static File folder()` (textures/grain); `static List<String> names()` (grain files, then `fill/<file>`); `static float[] grey(String name)` (256x256, 0..1, cached, null if missing); `static TexturePaint paint(String name, Color c, int alpha, float strength, float grainPct)` (null if missing; same instance for the same rounded inputs; anchor 256 x grainPct/100 at 0,0); `static int cached()`; `static File[] add(Component parent)`.

- [ ] Step 1: GrainCheck (run with -Dkinseam.grainDir pointing at the repo's textures/grain): six starter names; grey() is 256x256 within 0..1 and not flat; paint() tile: a white grain pixel has alpha = alpha, a black one alpha*(1-strength); same args -> same instance; 300 different colours -> cached() stays <= 100; missing file -> null; a non-image file -> null; anchor size at grain 50 = 128.
- [ ] Step 2: FAIL. Step 3: implement + generate grains (seamless: periodic noise). Step 4: `GrainCheck OK`. Step 5: commit.

### Task 3: Brush Lab draws shapes, grain and recipe fill

**Files:** Modify `modules-2.0/brushLab/src/org/alchemy/create/BrushLab.java`, `src/org/alchemy/core/AlcRecipes.java` (built-ins Solid Shape, Charcoal Shape); Test `tools/tests/shapetex.sh` (new)

- [ ] Step 1: shapetex.sh (MCP, Fill Off on the toolbar): Solid Shape over a square loop fills inside (centre inked) and nothing beyond box + 4 px; a saved recipe with style outline leaves the centre empty and inks the edge; style sketch fills after release; a single tap with Solid Shape adds no exception (log clean); Charcoal Shape inside shows grain (pixel spread in the centre region) and its SVG holds a pattern with an embedded image; a recipe with `fill = loop` fills a loop with the toolbar Fill Off; a recipe with `fill = tap` tapped in open space adds nothing; Live opacity wire on a textured layer runs 3 s with no error.
- [ ] Step 2: FAIL. Step 3: implement. Step 4: shapetex.sh, areafill.sh, fillwide.sh, brushlab.sh OK. Step 5: commit.

### Task 4: Lab window, docs

**Files:** Modify `src/org/alchemy/core/AlcBrushLabWindow.java`, README.md, docs/PROJECT-NOTES.md; Test `tools/tests/org/alchemy/core/LabWindowCheck.java`

- [ ] Step 1: LabWindowCheck: Marks list offers shape; a shape layer shows Style and Width; every layer shows Texture; Grain size/Strength sliders appear only with a texture; Path page shows Fill; choosing Fill Loop sets the working recipe's fill.
- [ ] Step 2: FAIL. Step 3: implement. Step 4: `LabWindowCheck OK`. Step 5: docs, final3.sh entries (GrainCheck, shapetex), commit.
