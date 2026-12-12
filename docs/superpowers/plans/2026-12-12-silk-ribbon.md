# Silk Ribbon Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A new Create brush, Silk Ribbon: one stroke becomes a ribbon of fine strands whose colours flow down each strand through a chosen palette with the music, with Phase and Weave sliders. Plus the core support it needs: palettes readable by brushes, list choices saved by name, palettes in sets.

**Architecture:** Core gets a small public `AlcPalettes` reader (the Colour Palette window notifies it). Songs and Presets store list choices by item text. The brush lives in `modules-2.0/silkRibbon`: pure maths in `SilkMath` (tested headless), the module in `SilkRibbon`. Each strand is split into pieces, and each piece is an `AlcShape` with a two-colour `GradientPaint`. Shapes are reused and updated in place on the frame clock.

**Tech Stack:** Java (ISO-8859-1, ASCII only), Swing/Java2D, Alchemy module system (JPF plugin.xml), `./build.sh`, `./build-module.sh`. Tests are standalone `main` checks like `tools/tests/org/alchemy/core/DropCheck.java`, plus in-app checks through the MCP server (`-Dkinseam.mcp=true`).

**Spec:** `docs/superpowers/specs/2026-12-12-silk-ribbon-design.md`

## Global Constraints

- Java sources stay ASCII (built as ISO-8859-1).
- Pure vector: every ribbon piece is an ordinary `AlcShape` (SVG/PDF export, Freeze, Songs, Scenes, Undo, echo brushes, draw-under all keep working).
- Module id `org.alchemy.create.silkRibbon`, display name `Silk Ribbon`, class `org.alchemy.create.SilkRibbon`.
- Controls and defaults: Strands 10-80 (40), Width 10-200 (60), Phase 0-100 (30), Weave 0-100 (0), Colours (list), Flow 0-100 (40), Kick 0-100 (60), Bass 0-100 (50), Sparkle 0-100 (40).
- Colours list: `Your two colours`, `Spectrum`, then every palette name from the Colour Palette window (sorted as the window sorts them). A deleted palette falls back to `Your two colours`.
- Silence: motion continues at 6% speed; nothing fades or leaves the screen.
- Frame budget: about 9 ms a frame with 8 default ribbons on screen at render scale 1.
- Old songs (list values stored as an index) must still play.

## Review Focus

1. **Opening an older `.kset` with no palettes node** must leave the user's palettes alone, in both Replace and Add mode (Task 3 test).
2. **A palette renamed or deleted while a ribbon uses it**: live ribbons fall back to `Your two colours` without an exception, and the list keeps the choice by name when other palettes are added (Task 1 and Task 5 tests).
3. **A palette with one colour, or an empty or garbled one** (Preferences can hold anything): `SilkMath.paletteAt` returns that colour, or falls back to two colours, never throwing (Task 4 test).
4. **A tap (a stroke with zero or one sample) and a very long stroke** (more than 3000 px): no exception; pieces per strand are capped at 48 (Task 5 test).
5. **Undo, Redo and Clear while ribbons animate**: removed ribbons stop being updated and redo brings them back moving (Task 5 test).

---

### Task 1: AlcPalettes - palettes readable by brushes

**Files:**
- Create: `src/org/alchemy/core/AlcPalettes.java`
- Modify: `src/org/alchemy/core/AlcPaletteWindow.java` (`names()`, the colour parsing in `load()`, `flush()`)
- Test: `tools/tests/org/alchemy/core/PaletteCheck.java`

**Interfaces:**
- Produces (all `public static`, Swing thread):
  - `List<String> AlcPalettes.names()`: palette names, case-insensitive sorted, `~` keys skipped.
  - `List<Color> AlcPalettes.colours(String name)`: opaque colours of that palette, or `null` if there's no such palette. Bad entries are skipped.
  - `List<Color> AlcPalettes.parse(String data)`: "#rrggbb,#rrggbb" to colours, skipping bad entries.
  - `void AlcPalettes.addListener(Runnable r)` / `void AlcPalettes.changed()`: listeners run after any palette change.

- [ ] **Step 1: Write the failing test** `PaletteCheck.main`: a headless check like DropCheck (usage lines in its header comment). It asserts:
  - `parse("#ff0000, #00ff00,bad,#12")` gives exactly 2 colours: red, green.
  - `parse("")` gives size 0.
  - After `Preferences.userRoot().node("org/alchemy/palettes").put("ZZ test", "#010203")`:
    - `names().contains("ZZ test")`
    - `colours("ZZ test").get(0).equals(new Color(1, 2, 3))`
    - `colours("nope") == null`
  - A listener added with `addListener` runs once per `changed()`.
  - Remove the test key at the end. Print `PaletteCheck OK` or exit 1.
- [ ] **Step 2: Run it to verify it fails.** Run: `javac -cp dist/Kinseam.jar -d /tmp/pc tools/tests/org/alchemy/core/PaletteCheck.java`. Expected: compile error, `AlcPalettes` not found.
- [ ] **Step 3: Implement `AlcPalettes`.** Reads node `org/alchemy/palettes`. In `AlcPaletteWindow`, `names()` returns `AlcPalettes.names()`, `load()` uses `AlcPalettes.parse`, and `flush()` calls `AlcPalettes.changed()` after flushing. Every rename, delete, save and reset already goes through `flush()`.
- [ ] **Step 4: Run it to verify it passes.** Run: `./build.sh && javac -cp dist/Kinseam.jar -d /tmp/pc tools/tests/org/alchemy/core/PaletteCheck.java && java -Djava.awt.headless=true -cp /tmp/pc:dist/Kinseam.jar org.alchemy.core.PaletteCheck`. Expected: `PaletteCheck OK`.
- [ ] **Step 5: Commit** (`Core: AlcPalettes, palettes readable by brushes`).

### Task 2: List choices saved by name (Songs and Presets)

**Files:**
- Modify: `src/org/alchemy/core/AlcSongs.java` (`valueOf`, `setControl`)
- Modify: `src/org/alchemy/core/AlcPresets.java` (`save`, `load`)
- Test: `tools/tests/org/alchemy/core/ListValueCheck.java`

**Interfaces:**
- Produces (package-private static in `AlcSongs`):
  - `String listValue(AlcSubComboBox c)`: returns `"@" + selected item text`.
  - `boolean applyListValue(JComboBox box, String v)`: `"@text"` selects the item with that exact text (returns false if it's missing, and the selection is unchanged). A plain integer selects by index if it's in range (old songs). Returns true if it applied.
- Song line format for lists becomes `Module/C:Title=@Item text`. `setControl` splits at the first `"=@"` if present, else at the last `'='` as today.
- Presets: list controls are saved as key `"c:" + title` with the item text, and loaded by text. Unknown text is ignored.

- [ ] **Step 1: Write the failing test** `ListValueCheck.main`. Build a `JComboBox` with items `A`, `B c`, `D=e`. Assert:
  - `applyListValue(box, "@B c")` selects index 1 and returns true.
  - `applyListValue(box, "2")` selects index 2 (old index form).
  - `applyListValue(box, "@missing")` returns false and the selection is unchanged.
  - `applyListValue(box, "9")` returns false.
  - The text containing `=` (`"@D=e"`) selects index 2.
  - For an `AlcSubComboBox` titled `T` with the same items, after selecting `B c`, `listValue(c)` equals `"@B c"`.
  - Print `ListValueCheck OK`.
- [ ] **Step 2: Run it to verify it fails.** Run: `javac -cp dist/Kinseam.jar -d /tmp/lv tools/tests/org/alchemy/core/ListValueCheck.java`. Expected: compile error, `listValue` / `applyListValue` not found.
- [ ] **Step 3: Implement** `listValue` and `applyListValue`; use them in `valueOf` / `setControl`, and add the `c:` list save/load to `AlcPresets`.
- [ ] **Step 4: Run it to verify it passes.** Run: `./build.sh && javac -cp dist/Kinseam.jar -d /tmp/lv tools/tests/org/alchemy/core/ListValueCheck.java && java -Djava.awt.headless=true -cp /tmp/lv:dist/Kinseam.jar org.alchemy.core.ListValueCheck`. Expected: `ListValueCheck OK`.
- [ ] **Step 5: Check in the app** that an old song still plays. Launch the test app and play `Songs/Scene test.kinseam` (recorded with index values) through MCP `songs action=play`. Expected: plays, and `app.log` has 0 exceptions.
- [ ] **Step 6: Commit** (`Songs and presets keep list choices by name`).

### Task 3: Palettes travel in sets

**Files:**
- Modify: `src/org/alchemy/core/AlcSets.java` (`NODES`, `reloadEverything()`)
- Test: in-app, with an MCP script (`sets` tool)

**Interfaces:**
- Consumes: `AlcPalettes.changed()` (Task 1).
- `NODES` gains `"palettes"`. `reloadEverything()` calls `AlcPalettes.changed()`.

- [ ] **Step 1: Write the in-app check** (script `palset.py`, MCP):
  1. Create palette `Set pal` (via Preferences put, through `run_java`, or by hand in the window), then save a set `pal.kset`.
  2. Delete `Set pal` and open `pal.kset` (Replace). Expected: `Set pal` is back.
  3. Create palette `Mine`, then open an **older** set file with no `palettes` node (for example `Sets/` from phase 9 testing, or a set written before this change). Expected: `Mine` is still there in both Replace and Add mode.
- [ ] **Step 2: Run it to verify it fails.** Expected: step 2 fails (palette not restored).
- [ ] **Step 3: Implement.** Add the node. Make sure Replace mode only wipes nodes the set actually contains: check `AlcSets` around line 373. If it wipes every node in `NODES`, limit it to nodes present in the set.
- [ ] **Step 4: Run it to verify it passes.** Expected: all three checks pass, and 0 exceptions.
- [ ] **Step 5: Commit** (`Sets carry palettes`).

### Task 4: SilkMath - the ribbon's maths

**Files:**
- Create: `modules-2.0/silkRibbon/src/org/alchemy/create/SilkMath.java`
- Test: `tools/tests/org/alchemy/create/SilkMathCheck.java`

**Interfaces (all `static`, no Swing):**
- `Color paletteAt(Color[] pal, double x)`: x wraps into 0..1 and is smoothstep-blended between neighbouring colours. One colour gives that colour. A null or empty palette gives `Color.WHITE`.
- `Color[] spectrum()`: 6 hues at full saturation, red to magenta.
- `double colourOffset(double u, double weave, double rnd, double jitter)` = `u*0.35*(1-weave) + weave*rnd + (1-weave)*0.04*jitter`, where u is in -1..1, rnd in 0..1, and jitter is gaussian.
- `double taper(double s)` = `pow(sin(PI*s), 0.55)`, for s in 0..1.
- `double sheenAlpha(double u)` = `0.3 + 0.6*h*h` with `h = 0.5+0.5*cos(u*PI*1.3-0.6)`.
- `double sway(double s, double t, double u, double phase, double rPh, double rFq, double halfWidth)`: the offset in pixels along the normal, added to `u*halfWidth`. It's the sketch's formula:

```
pk  = u*4*(1-phase) + phase*rPh*3
fk  = 23*(1-phase) + phase*rFq*4.5
amp = 3.5 + phase*6
off = amp*sin(s*fk + pk + t*2.2*(1 + phase*(rFq-4)*0.15))
    + phase*0.25*halfWidth*sin(s*2.3 + rPh*2 + t*0.9)
```

  Here rPh is in 0..2*PI and rFq in 2..6, seeded per strand.
- `float[][] resample(List<float[]> pts, float step)`: points evenly spaced by arc length along the polyline. One input point gives one point.

- [ ] **Step 1: Write the failing test** `SilkMathCheck.main`. It asserts:
  - `paletteAt({red,blue}, 0)` is red, `paletteAt(..., 0.5)` is blue, and `paletteAt(..., 1.0)` is red (wrap).
  - `paletteAt({green}, 0.3)` is green, and `paletteAt(new Color[0], 0)` is white.
  - `taper(0) < 0.01`, `taper(0.5) == 1`, `taper(1) < 0.01`.
  - With weave 0, `colourOffset(-1,0,r,0) < colourOffset(1,0,r,0)`; with weave 1, `colourOffset(u,1,r,j) == r` for any u and j.
  - With phase 0, the two strands u=-0.5 and u=0.5 have equal maximum amplitude over s (both 3.5 within 1e-6), whatever their rPh and rFq.
  - `resample` of a 100 px straight line with step 10 has 11 points, all 10 apart within 0.01. `resample` of one point gives 1 point.
  - Print `SilkMathCheck OK`.
- [ ] **Step 2: Run it to verify it fails.** Run: `javac -cp dist/Kinseam.jar -d /tmp/sm modules-2.0/silkRibbon/src/org/alchemy/create/SilkMath.java tools/tests/org/alchemy/create/SilkMathCheck.java`. Expected: errors (SilkMath missing).
- [ ] **Step 3: Implement `SilkMath`.**
- [ ] **Step 4: Run it to verify it passes.** Run: the same javac, then `java -Djava.awt.headless=true -cp /tmp/sm:dist/Kinseam.jar org.alchemy.create.SilkMathCheck`. Expected: `SilkMathCheck OK`.
- [ ] **Step 5: Commit** (`Silk Ribbon: maths`).

### Task 5: The Silk Ribbon brush (drawing, colours, controls, palettes, undo, freeze)

**Files:**
- Create: `modules-2.0/silkRibbon/plugin.xml` (copy Moire's, with the ids above and the description "One stroke becomes a ribbon of fine silk strands; colour flows down every strand through your palette with the music (Phase, Weave)")
- Create: `modules-2.0/silkRibbon/data/icon.png` (24x24, made like the phase 12 icons)
- Create: `modules-2.0/silkRibbon/src/org/alchemy/create/SilkRibbon.java`
- Test: in-app script `silk1.py` (MCP)

**Interfaces:**
- Consumes: `SilkMath` (Task 4), and `AlcPalettes.names()/colours()/addListener()` (Task 1).
- The module follows `Moire`'s lifecycle:
  - `setup()`: section, `audio.use()`, an `AlcLive` freeze listener that clears the live list, and an `AlcClockTimer(16, ...)` calling `animate()`.
  - `reselect()` and `cleared()`.
  - `mousePressed`, `mouseDragged` (3 px samples), and `mouseReleased` (`canvas.commitShapes()`).
  - Undo detection is like Moire's: if a ribbon's first piece isn't in `AlcStrokeRecorder.onCanvas()`, it's dropped from `live`.
- Ribbon state, per stroke:
  - samples and pressure;
  - per strand: `rnd`, `jitter`, `rPh`, `rFq`, all from a `Random` seeded per stroke with the seed stored on the ribbon;
  - `AlcShape[][] pieces[strand][piece]`.
- Pieces are `STYLE_STROKE`, line width 1.3, with a `GradientPaint` from the piece's start colour to its end colour (alpha inside the colours = `SilkMath.sheenAlpha(u)` x 255).
- Piece length is 32 px of spine, at most 48 pieces per strand (longer strokes get longer pieces).
- New pieces go into `canvas.createShapes` while drawing.
- Colours list:
  - It's built from `"Your two colours"`, `"Spectrum"` and `AlcPalettes.names()`.
  - An `AlcPalettes` listener rebuilds it, keeping the selection by text and falling back to index 0 if the text is gone.
  - The current palette is read once per frame as a `Color[]`: two colours means `{canvas.getColor(), canvas.getSecondColor()}`.

- [ ] **Step 1: Write the in-app check** `silk1.py`:
  1. `select_brush Silk Ribbon`.
  2. Draw 3 strokes, take a screenshot.
  3. `set_control Silk Ribbon/Phase 100` and `Weave 100`, screenshot.
  4. `set_control Silk Ribbon/Colours` to `Spectrum`, screenshot.
  5. A tap (a single-point stroke).
  6. A 3500 px zigzag stroke.
  7. `undo` (strokes count drops by one ribbon's pieces), `redo` (back, and the redone ribbon still moves: two screenshots 0.5 s apart differ), `freeze`, then `clear`.
  8. Create palette `Sunset` (4 colours), select it, then delete it in Preferences and call `AlcPalettes.changed()` (or use the window). Expected: the list falls back to `Your two colours` with no exception.
  9. Export SVG (`canvas_file action=export_image` / svg) and check the file has `linearGradient`.
  10. With echo brushes on (Silk Ribbon + Circuit Trace), one gesture undoes as one step; with draw-under on, ribbons go under existing strokes.

  Expected: 0 exceptions in `app.log`, and the screenshots show silk strands with colour bands.
- [ ] **Step 2: Run it to verify it fails.** Expected: `select_brush` fails (no such brush).
- [ ] **Step 3: Implement the drawing, colours, controls and palette list,** with music fixed at zero for now (Task 6 adds it). Motion uses `SilkMath.sway` with t from the frame clock, so ribbons sway and colour flows at the Flow speed.
- [ ] **Step 4: Build and run it to verify it passes.** Run: `./build.sh && ./build-module.sh modules-2.0/silkRibbon <run>/modules`, launch, `python3 silk1.py`. Expected: all checks pass. Look at the screenshots.
- [ ] **Step 5: Commit** (`Silk Ribbon brush: strands, palettes, Phase, Weave`).

### Task 6: Music, silence, throttling, and the frame budget

**Files:**
- Modify: `modules-2.0/silkRibbon/src/org/alchemy/create/SilkRibbon.java`
- Test: in-app script `silk2.py` (MCP `performance`)

**Interfaces:** all internal to `SilkRibbon.animate()`.
- Envelopes per frame, as in Moire:
  - `kickEnv`: set to 1 on a new `audio.getKickCount()`, decaying `exp(-dt*5)`.
  - `bassEnv = max(audio.getBass(), bassEnv*exp(-dt*5))`.
  - `changeEnv = max(audio.getFlux(), changeEnv*exp(-dt*4))`.
  - On a new `audio.getHatCount()`, a hat trigger.
- Flow speed (palette cycles per second) = `flow/100*0.6*(1 + kick/100*2*kickEnv)*quiet`.
- Swell: half width x `(1 + 0.18*kick/100*kickEnv)` x `(1 + 0.25*bass/100*bassEnv)`.
- Phase used = `min(1, phase/100 + 0.4*changeEnv)`.
- Sparkle: on a hat, pick `sparkle/100*12%` of the strands at random. Their alpha rises by up to +0.6, decaying over 150 ms.
- Silence: `quiet` eases toward 0.06 when `audio.getLevel() < 0.01` for more than 1 s, and back toward 1 when the music returns (ease time 1.5 s). Sway time advances at the `quiet` rate too.
- Throttling: the newest 8 ribbons update every frame. Older ribbons update in turn, a quarter of them each frame (staggered by index). Adjust the numbers after measuring.

- [ ] **Step 1: Write the check** `silk2.py`. Draw 1, 4, 8 and 12 default ribbons; after each, read `performance` (ms a frame and fps). Then 1 ribbon under Mirror Kaleidoscope 6. Expected: 8 ribbons at about 9 ms a frame or less (60 fps), and 12 ribbons still at or above 55 fps.
- [ ] **Step 2: Run it** on the Task 5 build to get the baseline numbers. Record them.
- [ ] **Step 3: Implement** the music, silence and throttling above. If 8 ribbons go over budget, try filled thin strips instead of stroked pieces (Moire's lesson), then longer pieces, before touching the strand count.
- [ ] **Step 4: Run `silk2.py` again** and record the numbers. Also check silence without audio input: two screenshots 1 s apart differ (still moving slowly), and the ribbons stay inside their first bounds plus 10%.
- [ ] **Step 5: Commit** (`Silk Ribbon: music, silence, throttling`), with the measured numbers in the message.

### Task 7: Docs and roadmap

**Files:**
- Modify: `README.md` (brush bullet after Moire), `modules-2.0/README.md` (table row), `docs/PROJECT-NOTES.md` (a "Silk Ribbon" section: pieces with gradients, `AlcPalettes`, lists by name in Songs/Presets, palettes in sets, the measured numbers), `docs/KINSEAM_DEVELOPMENT_ROADMAP.md` (phase 14 row, and Fluid family: Silk Ribbon done).
- Optional: `data/preview-thumb.png` / `preview-anim.jpg` via `tools/PreviewGen.java`.

- [ ] **Step 1: Write the docs.** Use plain wording, as in the other brush bullets, and list the sliders.
- [ ] **Step 2: Run** `LC_ALL=C grep -nP '[^\x00-\x7F]'` over the new and changed Java files. Expected: no output.
- [ ] **Step 3: Commit and push** branch `claude/phase14-silk-ribbon`.
