# Brush Lab Pins and Variations Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Each Brush Lab brush can pin up to 8 of its settings to the toolbar and keep named
variations (overrides of its base) that you switch by hand, by pad, or from Scenes and Songs, with
switches waiting for pen-up and for Hold.

**Architecture:** Pins and variations live in the brush file (`AlcRecipe`), read and written by the
same line format, with variation lines prefixed `[Name]` so older readers ignore them. The Brush Lab
toolbar gets a **Variation** list and eight fixed **Pin 1..8** sliders whose labels follow the brush:
because they are ordinary toolbar controls, Songs, Scenes, presets, MIDI learn and modulation pick
them up with no new plumbing. A small core class `AlcHold` defers brush changes from Scenes and
Songs while the pen is down or Hold is on.

**Tech Stack:** Java 25 (sources ISO-8859-1, ASCII only), Swing, the existing check classes in
`tools/tests/org/alchemy/core` run by `$S/checks.sh`, app tests through the MCP (`tools/tests/kmcp.py`).

**Spec:** `docs/superpowers/specs/2026-12-21-pins-variations-design.md`

## Global Constraints

- Java sources stay ASCII (`LC_ALL=C grep -nP '[^\x00-\x7F]'` finds nothing).
- Up to 8 pins per brush; pins 1-4 on the toolbar, 5-8 behind a **More pins** toggle.
- A pin changes the **next strokes only**; strokes on the canvas keep their values. Reaction keeps
  its meaning (all Live strokes).
- **Hold** holds the brush and variation only; a Scene's colours, Motion, affects and the rest
  still apply.
- A brush file with pins and variations still opens as its base in a Kinseam without this feature.
- Classic (non-Lab) brushes and their presets are unchanged. Existing Lab presets keep loading.
- Variations change settings, colours, gradients, alternates, textures, shapes, styles, wires,
  pins, Fill and toolbar values; they never add, remove or retype layers.
- Variation names: trimmed, 1-40 characters, none of `[ ] = # ;`, and not "Base" (any case).

## Review Focus

1. A variation file opened by the old parser: no variation value may leak into the base (Task 1 test
   "old reader sees the base").
2. Renaming or deleting the brush's last variation while it is selected on the toolbar: falls back to
   Base, no exception (Task 3 test).
3. A Scene or Song switch arriving mid-stroke on a **classic** brush (module change): must wait for
   pen-up, not cut the stroke (Task 6 app test).
4. Pins pointing at a setting of a layer that no longer exists (layer removed in Base): dropped on
   read and on layer removal (Task 1, Task 4 tests).
5. Moving a pin, then switching variation, then back: the moved value is gone and the pin shows
   the variation's value (Task 3 test).

---

### Task 1: The brush file holds pins, toolbar values and variations

**Files:**
- Modify: `src/org/alchemy/core/AlcRecipe.java`
- Test: `tools/tests/org/alchemy/core/RecipeCheck.java`

**Interfaces:**
- Produces:
  - `public static final int MAX_PINS = 8;`
  - `public final List<String> pins` (setting keys, in order; each `has(key)`; no duplicates)
  - `public static final String[] TOOLBAR_KEYS = {"size","reaction","steps","angle","rows","gap","outline"}` with ranges size 10..300, reaction 0..200, steps 6..32, angle 0..180, rows 4..120, gap 0..20, outline 0..1
  - `public final Map<String, Float> toolbar` (only keys that are set)
  - `public static final class Variation { public final String name; public final LinkedHashMap<String, String> over; }`
  - `public final List<Variation> variations`
  - `public static String cleanVariationName(String s)` (null if not allowed)
  - `public Variation variation(String name)` (null if none)
  - `public boolean putVariation(String name, Map<String, String> over)` (add or replace; false for a bad name)
  - `public boolean renameVariation(String from, String to)`, `public boolean deleteVariation(String name)`
  - `public AlcRecipe resolve(String variation)` (a copy with that variation's overrides applied; Base, null, "" or unknown give a copy of the base; the copy's `variations` is empty)
  - `public Map<String, String> canonical()` (every key the brush has, as text: settings `path.x`, `Ln.x` with `num()`; `Ln.colour|gradient|alts|texture|shape|style`; `fill`; `pins` as `a, b`; `toolbar.x` for set ones; `wires Ln.x` as the wires' `write()` joined by ` ; `, "" for none)
  - `public static Map<String, String> diff(AlcRecipe base, AlcRecipe edited)` (keys whose canonical text differs; a key the edited copy lacks gives its default text; throws `IllegalArgumentException` when `!sameLayers(base, edited)`)
  - `public static boolean sameLayers(AlcRecipe a, AlcRecipe b)` (same count and types)
  - File lines: `pins = L1.gradstart, path.rough`; `toolbar.steps = 32`; `variation = Smooth jazz`; `[Smooth jazz] path.rough = 0`; `[Smooth jazz] wires L1.width = L1.width <- Bass, straight, 1 .. 2, live`.

- [ ] **Step 1: Write the failing tests** in `RecipeCheck.main`, before the final summary:

```java
AlcRecipe pv = AlcRecipe.parse("name = PV\nlayer = ribbon\nL1.width = 30\npins = L1.width, path.jitter, L9.size, L1.width\n"
        + "toolbar.steps = 20\nvariation = Thin\n[Thin] L1.width = 4\n[Thin] toolbar.steps = 32\n[Thin] L1.colour = alt1\n"
        + "[Thin] wires L1.width = L1.width <- Bass, straight, 1 .. 2, live\nvariation = Bad[name\n");
need(pv.pins.equals(java.util.Arrays.asList("L1.width", "path.jitter")), "pins read, unknown and repeated dropped: " + pv.pins);
need(pv.toolbar.get("steps") == 20f && pv.variations.size() == 1 && "Thin".equals(pv.variations.get(0).name), "toolbar value and one good variation");
AlcRecipe thin = pv.resolve("Thin");
need(thin.get("L1.width") == 4 && thin.toolbar.get("steps") == 32f && "alt1".equals(thin.layers[0].colour) && thin.wiresFor("L1.width").size() == 1,
        "resolve applies the overrides");
need(pv.get("L1.width") == 30 && pv.resolve("Base").get("L1.width") == 30 && pv.resolve("Nope").get("L1.width") == 30, "base untouched; Base and unknown give the base");
need(AlcRecipe.parse(pv.write()).write().equals(pv.write()), "pins, toolbar and variations round-trip");
// old reader sees the base: strip what this feature added and nothing of Thin leaks in
StringBuilder old = new StringBuilder();
for (String line : pv.write().split("\n")) {
    if (!line.startsWith("[") && !line.startsWith("pins") && !line.startsWith("toolbar.") && !line.startsWith("variation")) {
        old.append(line).append('\n');
    }
}
need(AlcRecipe.parse(pv.write()).get("L1.width") == 30 && AlcRecipe.parse(old.toString()).get("L1.width") == 30, "old reader sees the base");
AlcRecipe ed = pv.resolve("Thin");
ed.set("path.jitter", 5);
java.util.Map<String, String> d = AlcRecipe.diff(pv, ed);
need(d.keySet().equals(new java.util.HashSet<String>(java.util.Arrays.asList("L1.width", "toolbar.steps", "L1.colour", "wires L1.width", "path.jitter"))),
        "diff lists only what differs: " + d.keySet());
need(pv.putVariation("Thin", d) && pv.resolve("Thin").get("path.jitter") == 5, "a diff saved as the variation");
need(!pv.putVariation("base", d) && !pv.putVariation("a=b", d) && AlcRecipe.cleanVariationName("  Up tempo ") .equals("Up tempo"), "names checked");
need(pv.renameVariation("Thin", "Hair") && pv.variation("Hair") != null && pv.deleteVariation("Hair") && pv.variations.isEmpty(), "rename and delete");
AlcRecipe two = AlcRecipe.parse("name = T\nlayer = ribbon\nlayer = dots\n");
boolean threw = false;
try {
    AlcRecipe.diff(pv, two);
} catch (IllegalArgumentException ex) {
    threw = true;
}
need(threw, "diff refuses different layers");
AlcRecipe nine = AlcRecipe.parse("name = N\nlayer = ribbon\npins = L1.width, L1.width, path.jitter, path.wave, path.smooth, path.taper, L1.opacity, path.wavelength, L1.movex, L1.movey\n");
need(nine.pins.size() == AlcRecipe.MAX_PINS, "at most 8 pins: " + nine.pins.size());
need(pv.copy().write().equals(pv.write()), "copy keeps pins, toolbar and variations");
```

- [ ] **Step 2: Run and see it fail**

Run: `JAVA_TOOL_OPTIONS=-Djava.awt.headless=true $S/checks.sh RecipeCheck`
Expected: `FAIL compile RecipeCheck` (the new members do not exist).

- [ ] **Step 3: Implement** the Interfaces above in `AlcRecipe`. `write()` appends, after the wire lines: `pins` (if any), `toolbar.*` (if any), then for each variation `variation = name` followed by its `[name] key = value` lines in insertion order. `parse()` collects lines whose key starts with `[` into the named variation (a `[Name]` with no `variation = Name` line first is ignored), checks `#` only after the `]`, and keeps the comment exception for `.colour/.gradient/.alts/.texture` keys. `resolve()` applies keys in order: numeric settings through `set()`; layer string fields with the same validation as `parse()`; `fill`; `pins` (re-validated); `toolbar.x` clamped to its range; `wires T` removes T's wires then adds each parsed wire (up to `MAX_WIRES`). `copy()` also copies `pins`, `toolbar` and `variations` (deep). `removeLayer` (and layer moves) also drop pins of the removed layer and renumber the rest, as wires already are.

- [ ] **Step 4: Run and see it pass**

Run: `JAVA_TOOL_OPTIONS=-Djava.awt.headless=true $S/checks.sh RecipeCheck`
Expected: `ok   RecipeCheck`

- [ ] **Step 5: Commit** `git commit -m "Brush file: pins, toolbar values and variations"` (files above).

---

### Task 2: The brush in use has a variation

**Files:**
- Modify: `src/org/alchemy/core/AlcRecipes.java`
- Test: `tools/tests/org/alchemy/core/RecipeCheck.java`

**Interfaces:**
- Consumes: Task 1 `resolve`, `variation`.
- Produces: `public static String variation()` ("" for Base); `public static void setVariation(String name)` (unknown or "Base" gives ""; fires listeners only when it changes); `setCurrent` resets the variation to "" when the brush changes; `forDrawing()` returns the Lab's working copy if there is one for this brush, else `get(current).resolve(variation())`; `public static List<String> variationNames(String brush)`.

- [ ] **Step 1: Failing test** (RecipeCheck, using the folder the test already points at): save a brush with variation "Thin" (L1.width 4, base 30); `setCurrent` it; `forDrawing().get("L1.width") == 30`; `setVariation("Thin")` then `== 4`; `variationNames(name)` is `["Thin"]`; `setVariation("Nope")` gives `variation()` `""`; `setCurrent(other)` then back gives `""`.
- [ ] **Step 2:** `$S/checks.sh RecipeCheck` -> compile failure.
- [ ] **Step 3:** Implement in `AlcRecipes`.
- [ ] **Step 4:** `$S/checks.sh RecipeCheck` -> `ok`.
- [ ] **Step 5: Commit** "Recipes: the variation in use".

---

### Task 3: Toolbar: Variation list and Pin 1..8

**Files:**
- Modify: `modules-2.0/brushLab/src/org/alchemy/create/BrushLab.java`, `src/org/alchemy/core/AlcSubSlider.java` (and `AlcSliderCustom.java` for the drawn label), `src/org/alchemy/core/AlcLab.java`
- Test: `tools/tests/org/alchemy/core/LabMathCheck.java`, new `tools/tests/pinsvariations.sh`

**Interfaces:**
- Consumes: Task 2 `AlcRecipes.variation/setVariation/variationNames/forDrawing`; Task 1 `pins`, `toolbar`, `range`.
- Produces:
  - `AlcSubSlider.setLabel(String)`: the text drawn on the slider; `getTitle()` stays the name it was made with (MIDI, presets, Songs, Scenes use the title).
  - `AlcLab.toPin(AlcRecipe.Range g, float v)` -> int 0..100 (position along the range, rounded, clamped); `AlcLab.fromPin(AlcRecipe.Range g, int p)` -> float.
  - Toolbar order: Brush, **Variation** (hidden when the brush has none), Size, Reaction, **Pin 1..4**, **More pins** (toggle; hidden with 4 or fewer pins), **Pin 5..8** (shown while More pins is on), then the fill controls, Steps, Edit.
  - Pin sliders: `new AlcSubSlider("Pin N", 0, 100, 0)`, label = the setting's Lab name, prefixed `L2 ` when the brush has more than one layer; hidden when the brush has fewer than N pins; tooltip `"<label>: <real value>"`.

- [ ] **Step 1: Failing tests.** LabMathCheck: for range 0.2..6, `toPin(g, 0.2f) == 0`, `toPin(g, 6) == 100`, `toPin(g, 3.1f) == 50`, `fromPin(g, 50)` within 0.01 of 3.1, `toPin(g, 99) == 100`, `toPin(g, Float.NaN) == 0`. App test `tools/tests/pinsvariations.sh` (copy the launch and teardown of `labcolours.sh`, property `-Dkinseam.pinsRun=true`), first part:
  - save `name = PV Test`, ribbon `L1.width = 40`, `pins = L1.width`, `variation = Thin`, `[Thin] L1.width = 6`; `select_brush PV Test`.
  - draw a stroke at y 0.3; `set_control` `Brush Lab/C:Variation` = `Thin`; draw at y 0.6. Ribbon at y 0.3 is about 40 px tall, at y 0.6 about 6 (count coloured pixels in a column).
  - `set_control` `Brush Lab/S:Pin 1` = 100; draw at y 0.8: taller than 40; the stroke at y 0.6 is still about 6 (**next strokes only**).
  - `set_control` Variation `Base` then `Thin` again: `list_controls` shows Pin 1 at `toPin(width range, 6)` (moved value gone).
  - save the brush with no variations while Thin is chosen: Variation falls back to Base, the control is hidden, log has no exception.
- [ ] **Step 2:** `$S/checks.sh LabMathCheck` -> compile failure; the app test fails (no Variation control).
- [ ] **Step 3: Implement.** In `BrushLab`: on `AlcRecipes` change (existing listener) and on start, `syncToolbar()` refills the Variation list ("Base" + names, selecting `AlcRecipes.variation()`), relabels and shows/hides pins, sets each pin to `toPin` of the resolved value, applies the resolved recipe's `toolbar` values to Size, Reaction, Steps, Fill angle, Rows, Gap, Outline, and clears `pinLive`; a `syncing` flag stops these `setValue` calls from counting as moves. A pin slider's change (not syncing) puts `fromPin(...)` into `Map<String, Float> pinLive`. Both `AlcRecipes.forDrawing()` call sites (pen-down and fill start) apply `pinLive` with `set()` to their copy before making the `Stroke`. The Variation list's action calls `AlcRecipes.setVariation`.
- [ ] **Step 4:** `$S/checks.sh LabMathCheck` ok; rebuild core and module, copy `dist/Kinseam.jar` into `$S/run`, run `pinsvariations.sh` -> its first part ok.
- [ ] **Step 5: Commit** "Brush Lab toolbar: Variation and pins".

---

### Task 4: Lab window: pins row, Variation drop-down, gold dots

**Files:**
- Modify: `src/org/alchemy/core/AlcBrushLabWindow.java`
- Test: `tools/tests/org/alchemy/core/LabWindowCheck.java`

**Interfaces:**
- Consumes: Task 1 `diff`, `resolve`, `putVariation`, `renameVariation`, `deleteVariation`, `pins`, `MAX_PINS`; Task 2 `setVariation`.
- Produces (test helpers, package-private): `List<String> pinRow()`, `void pin(String key)`, `void unpin(String key)`, `void movePin(String key, int dir)`, `List<String> variationItems()`, `void chooseVariation(String name)`, `boolean hasDot(String key)`, `void useBase(String key)`, `boolean layerButtonsEnabled()`.
- Behaviour: a **Variation** drop-down at the top next to the name: `Base`, each variation, `New variation...`, `Rename variation...`, `Delete variation`. The working copy is `base.resolve(v)`. Save with Base chosen saves as today (keeping the file's variations, pins, toolbar); with a variation chosen it saves `base` with `putVariation(v, diff(base, working))`. While a variation is chosen, Add/Duplicate/Remove/Move layer and the layer Type list are disabled (tooltip: "Layers are the same in every variation: change them in Base"). A setting, colour list or wire whose key is in `diff(base, working)` shows a small gold dot; right-click > **Use the base value** puts the base's value back. Right-click a setting > **Pin to the toolbar** / **Unpin**; a **Pins** row under the name lists pins with `<` `>` buttons to reorder and `x` to unpin; a 9th pin shows "8 pins at most".

- [ ] **Step 1: Failing tests** in LabWindowCheck: on a one-ribbon brush, `pin("L1.width")`, `pin("path.jitter")`, `movePin("path.jitter", -1)` gives `pinRow()` `[path.jitter, L1.width]`; `unpin` removes. `chooseVariation("New variation...")` with name "Thin" (use the existing dialog stub the check uses for names) makes `variationItems()` contain "Thin" and chooses it; set L1.width 6 -> `hasDot("L1.width")` and not `hasDot("path.jitter")`; `layerButtonsEnabled()` false; save; `AlcRecipes.get(name).variation("Thin").over` is `{L1.width=6}`; `useBase("L1.width")` -> no dot; `chooseVariation("Base")` -> `layerButtonsEnabled()` true, L1.width shows the base value.
- [ ] **Step 2:** `$S/checks.sh LabWindowCheck` -> compile failure.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** `$S/checks.sh LabWindowCheck` -> ok (restart Xvfb first if it died).
- [ ] **Step 5: Commit** "Brush Lab window: pins and variations".

---

### Task 5: Brush list: variations, Save as variation, pads, presets into variations

**Files:**
- Modify: `src/org/alchemy/core/AlcBrushList.java`, `src/org/alchemy/core/AlcMidiMap.java`, `src/org/alchemy/core/AlcPresets.java`
- Test: `tools/tests/org/alchemy/core/BrushListCheck.java`

**Interfaces:**
- Consumes: Task 1, Task 2, Task 3 (`Pin N` titles; toolbar sliders).
- Produces: item type `VARIATION` under a Lab recipe brush, after its presets, gold dot on `AlcRecipes.variation()`; clicking selects the brush then `setVariation`. Right-click: Load, Rename..., Save current settings here, Learn MIDI pad..., Delete. For Lab recipe brushes the footer row reads **Save as variation...** (classic brushes keep Save as preset...): it stores the current variation's overrides plus `toolbar.*` from the toolbar and every moved pin. MIDI key `variation:<brush>/<name>` (`AlcMidiMap` handles it next to `preset:`). `AlcPresets.values(AlcModule m, String preset)` -> `Map<String, String>` of the saved slider and toggle values. Right-click a Lab recipe brush that has presets > **Turn presets into variations**: after a confirm, each preset becomes a variation of the same name holding its toolbar values; MIDI pads on `preset:Brush Lab/<p>` move to `variation:<brush>/<p>`; the presets are kept.
- Ruling to record: only MIDI pads name presets (Scenes and Songs store control values, not preset names), so "repoint pads, Scenes and Songs" is pads only.

- [ ] **Step 1: Failing tests** in BrushListCheck: a brush with variations "A" and "B" lists two VARIATION rows under it; clicking "B" makes `AlcRecipes.variation()` "B" and its row current; Save as variation "C" with Size moved to 150 gives `variation("C").over.get("toolbar.size")` "150"; a Lab preset "Loud" (Size 200) turned into a variation gives `variation("Loud").over.get("toolbar.size")` "200" and the pad key moves.
- [ ] **Step 2:** `$S/checks.sh BrushListCheck` -> compile failure.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** `$S/checks.sh BrushListCheck` -> ok.
- [ ] **Step 5: Commit** "Brush list: variations".

---

### Task 6: Hold, and switches that wait for pen-up

**Files:**
- Create: `src/org/alchemy/core/AlcHold.java`
- Modify: `src/org/alchemy/core/AlcScenes.java` (`switchNow` and the brush-scope values and glides), `src/org/alchemy/core/AlcSongs.java` (playback `case 'B'` and `case 'K'` for brush-module keys), `src/org/alchemy/core/AlcCanvas.java` (pen-up), `src/org/alchemy/core/AlcBrushList.java` (the Hold button), `src/org/alchemy/core/AlcToolBar.java` (Shift+H), `src/org/alchemy/mcp/McpTools.java` (`hold` tool)
- Test: new `tools/tests/org/alchemy/core/HoldCheck.java`, `tools/tests/pinsvariations.sh` (second part)

**Interfaces:**
- Produces:
  - `AlcHold.held()`, `AlcHold.setHeld(boolean)`, `AlcHold.waiting()`, `AlcHold.addListener(Runnable)`
  - `AlcHold.brushChange(Runnable r)`: runs now unless held or the pen is down; otherwise queues it (order kept). Queued changes run on `setHeld(false)` (or, if the pen is down then, at pen-up) and at pen-up when not held.
  - `AlcHold.penUp()`, called from `AlcCanvas` after a stroke ends.
  - `static boolean penDownForTest` hook (package-private) so HoldCheck can fake the pen.
  - MCP `hold` tool: `{on?: boolean}` -> `{held, waiting}`.
- Scope: a Scene's brush selection and every value, toggle, list and glide in the scene brush's module scope (`inScope` with `m.equals(brush)` or `"Reactions " + brush`) go through `brushChange` as one Runnable that sets them directly (no glide when deferred); colours, affects, Motion, modulation, Effects run as now. Songs: `'B'` events and `'K'` events whose module is a brush module go through `brushChange`; everything else as now.
- The Hold button sits in the brush list's header next to the `L` button, registered for MIDI learn with `putClientProperty(AlcMidiMap.NAME_PROPERTY, "Hold")` as `AlcSpout.java:55` does, gold outline while `waiting()`. Shift+H toggles it (check Shift+H is free in `AlcToolBar` shortcuts and the MANUAL table first; if not, pick a free Shift+letter and record a ruling).

- [ ] **Step 1: Failing tests.** HoldCheck (headless): not held, pen up -> runs now; pen down -> queued, `waiting()`, `penUp()` runs it; held -> queued through pen-up; three queued run in order on `setHeld(false)`; released while pen down -> runs at pen-up. App test second part: brush A selected; `hold` on; recall a Scene whose brush is B -> brush still A, `waiting` true, the Scene's colour applied; `hold` off -> brush B. Then, not held, start a slow `draw_stroke` (2 s) with a classic brush and recall the Scene mid-stroke -> the stroke finishes (its points all drawn) and the brush changes after.
- [ ] **Step 2:** `$S/checks.sh HoldCheck` -> compile failure.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** `$S/checks.sh HoldCheck` ok; `pinsvariations.sh` all ok.
- [ ] **Step 5: Commit** "Hold: brush and variation switches wait".

---

### Task 7: Default pins, docs, suite, installer

**Files:**
- Modify: `src/org/alchemy/core/AlcRecipes.java` (built-ins), `src/org/alchemy/mcp/McpTools.java` (brush_lab and select_brush descriptions: pins, variations, `variation` argument on `select_brush`), `docs/MANUAL.md`, `README.md`, `docs/PROJECT-NOTES.md`, `$S/final3.sh`
- Test: `RecipeCheck`, full suite

- [ ] **Step 1: Failing test** in RecipeCheck: every built-in has 2-4 pins and each `has()`.
- [ ] **Step 2:** run -> FAIL.
- [ ] **Step 3:** Give each built-in 2-4 pins: its main layer's width or size, its spacing for marks, and the setting its look depends on most (a wired one, Rough, Jitter, Wave, Gradient start or Grain X); `select_brush` takes an optional `variation`. Docs: MANUAL Brush Lab section (pins, variations, gold dots, Hold, Shift+H in the shortcuts table), README one line, PROJECT-NOTES section. Add `HoldCheck` to the core-checks list and a `pinsvariations` step after `labcolours` in `$S/final3.sh`.
- [ ] **Step 4:** ASCII check; `$S/final3.sh` ends `FINAL CHECKS OK`.
- [ ] **Step 5: Commit**, push `claude/pins-variations`, build installer 2026.12.21.6, send it zipped, and ask Jacob before merging.
