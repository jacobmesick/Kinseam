# Brush Lab button, recipe brushes, Edit for every brush - Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** One-click Brush Lab from the toolbar, saved recipes as brushes in the list, and an Edit button on every brush (recipe view for Lab brushes, a sliders-and-wires view with Save as preset for the rest).

**Architecture:** A recipe brush is an entry (Brush Lab module + recipe name), not a module. A small `AlcBrushEntries` class lists entries and selects them; the Brushes panel, Create menu and MCP use it. The Lab window gains a second view (a CardLayout) for a built-in brush's controls; its wires are `AlcModulation` bindings; `AlcPresets` gains wires.

**Tech Stack:** Java 8 source level, Swing, Java Preferences; tests are `tools/tests/org/alchemy/core/*Check.java` (run with `/tmp/claude-0/s/790428039647/scratchpad/checks.sh`) and MCP shell tests in `tools/tests/*.sh`.

**Spec:** `docs/superpowers/specs/2026-12-19-brush-lab-edit-design.md`

## Global Constraints

- Java sources ISO-8859-1 and ASCII only (`LC_ALL=C grep -nP '[^\x00-\x7F]'` finds nothing new).
- No change to what existing presets, Scenes, Songs or saved canvases do when loaded.
- Brush view wires are `AlcModulation` bindings (key `"<Brush>/<Control>"`), not a new system.
- Built-in recipes (`AlcRecipes.hasBuiltIn`) never become separate brushes, even when changed.

## Review Focus

1. A preset saved before this change (no `wires` marker) leaves the brush's wires untouched on load.
2. A recipe renamed or deleted while it is the current brush: the list updates and Brush Lab stays selected on a recipe that exists.
3. Two recipes whose names match a module name (e.g. "Glitter"): `select_brush` picks the module first, the list shows both.
4. The brush view of a brush with no sliders (only switches or nothing) opens without error.
5. Moving a slider in the brush view while it is modulated moves its home (as the toolbar slider does), not a value the music then overwrites.

---

### Task 1: Presets keep music wires

**Files:**
- Modify: `src/org/alchemy/core/AlcPresets.java`
- Test: `tools/tests/org/alchemy/core/PresetWiresCheck.java`

**Interfaces:**
- Produces: `static void saveWires(String brush, List<String> sliders, Preferences node)` writes `wires=1` and one `w:<slider>` = `"<source>|<depth>|<smooth>"` per modulated slider; `static void loadWires(String brush, List<String> sliders, Preferences node)` does nothing without `wires`, else sets each listed slider's binding from `w:` or removes it. `save`/`load` call them with the section's slider names.

- [ ] Step 1: PresetWiresCheck: with a temp Preferences node, bind "Glitter/Size" (Kick, 40, 20); saveWires(["Size","Rate"]); remove the binding; bind "Glitter/Rate"; loadWires -> Size bound to Kick 40 20, Rate unbound. A node without `wires` -> loadWires leaves a binding on Rate in place.
- [ ] Step 2: run, expect compile FAIL (no saveWires).
- [ ] Step 3: implement; wire into save/load.
- [ ] Step 4: run, expect `PresetWiresCheck OK`.
- [ ] Step 5: commit.

### Task 2: Recipe brushes as entries

**Files:**
- Create: `src/org/alchemy/core/AlcBrushEntries.java`
- Modify: `src/org/alchemy/core/AlcRecipes.java` (add `userNames()`)
- Test: `tools/tests/org/alchemy/core/BrushEntriesCheck.java`

**Interfaces:**
- Produces: `AlcRecipes.userNames()` = saved recipe names that are not `hasBuiltIn`, A to Z.
  `AlcBrushEntries.Entry { final AlcModule module; final String recipe; String name(); }` (recipe null for a module).
  `static List<Entry> list(AlcModule[] creates, AlcModule lab)`: every module in order, then one entry per `userNames()` (none when `lab` is null).
  `static Entry current()`; `static void select(Entry e)` (selects the module through `AlcToolBar.selectCreate`, then `AlcRecipes.setCurrent(recipe)`);
  `static AlcModule lab()` (the module named "Brush Lab", or null); `static Entry find(String name)` (module by exact name first, then recipe brush by exact name, else null).

- [ ] Step 1: BrushEntriesCheck (temp `kinseam.brushesDir`): save recipes "Zed" and "Swath" (a changed built-in) -> userNames == ["Zed"]; list(two fake modules, lab) ends with one entry "Zed" pointing at lab; list(.., null) has no recipe entries.
- [ ] Step 2: run, expect FAIL.
- [ ] Step 3: implement (fake modules via a tiny AlcModule subclass with setName if AlcModule allows; else test `list` through an `entriesFor(List<String> moduleNames, ...)` helper).
- [ ] Step 4: run, expect OK.
- [ ] Step 5: commit.

### Task 3: The list, the Create menu and MCP show recipe brushes

**Files:**
- Modify: `src/org/alchemy/core/AlcBrushPanel.java` (Tile/Row hold an Entry; rebuild on `AlcRecipes` change; selection follows `AlcBrushEntries.current()`; recipe rows use Brush Lab's picture and a "Lab" mark)
- Modify: `src/org/alchemy/core/AlcToolBar.java` (Create menu lists recipe brushes after the modules)
- Modify: `src/org/alchemy/core/AlcControl.java` (`select_brush` and `list_brushes` use `AlcBrushEntries`)
- Test: `tools/tests/labedit.sh`

- [ ] Step 1: labedit.sh: through MCP `brush_lab` save recipe "Test Glow"; `list_brushes` contains "Test Glow"; `select_brush name="Test Glow"` -> `kinseam_status` brush Brush Lab, recipe Test Glow; a stroke draws; deleting the recipe removes it from `list_brushes` and Brush Lab stays selected on an existing recipe; `select_brush Glitter` still picks the module.
- [ ] Step 2: run, expect FAIL at list_brushes.
- [ ] Step 3: implement.
- [ ] Step 4: run, expect `LABEDIT TESTS OK`; screenshot the Brushes panel (`show_panel`) and look at it.
- [ ] Step 5: commit.

### Task 4: Edit button, toolbar Lab button, brush view

**Files:**
- Modify: `src/org/alchemy/core/AlcBrushLabWindow.java` (CardLayout "recipe" / "brush"; `public static void openFor(AlcModule m)`; brush view built from `AlcToolBarSubSection.forModule(m).getControls()`: sliders mirrored both ways, toggles, lists; per slider "+ wire" -> source list (`AlcModulation.sources()`), depth -100..100, smooth 0..100, x to remove, all via `AlcModulation.get().set/remove`; "Save as preset..." -> `AlcPresets.save`; "New brush..." switches to the recipe view and starts a new recipe)
- Modify: `src/org/alchemy/core/AlcBrushPanel.java` (Edit... button in Properties -> `openFor(current module)`)
- Modify: `src/org/alchemy/core/AlcToolBar.java` (Lab button after Performance, icon `lab.png` in the toolbar icon folder)
- Modify: `src/org/alchemy/core/AlcControl.java` (`brush_lab` action `edit`: opens the window for the current brush and returns its view and control names)
- Test: extend `tools/tests/labedit.sh`; `tools/tests/org/alchemy/core/LabWindowCheck.java` still passes

- [ ] Step 1: labedit.sh: select Glitter; `brush_lab action=edit` -> view "brush", controls include Glitter's sliders; wire one slider through the window's code path (MCP `brush_lab action=wire key=.. source=Kick depth=50`) -> `modulation` lists it; save preset "Lab test" through `brush_lab action=save_preset`; clear the wire; `brush_presets load "Lab test"` -> wire back. Select Brush Lab -> `edit` gives view "recipe".
- [ ] Step 2: run, expect FAIL.
- [ ] Step 3: implement.
- [ ] Step 4: run, expect OK; screenshot the Lab window in both views and look at them; LabWindowCheck OK.
- [ ] Step 5: commit.

### Task 5: Docs

**Files:** `docs/MANUAL.md` (Brush Lab section: toolbar button, recipe brushes, Edit on every brush, presets keep wires), `README.md` (one line), `docs/PROJECT-NOTES.md`, `docs/Kinseam-Manual.pdf` (`tools/manual/make-pdf.sh`).

- [ ] Step 1: write; regenerate the PDF; ASCII check; commit.

## Final checks

Run `/tmp/claude-0/s/790428039647/scratchpad/final3.sh` plus labedit.sh and PresetWiresCheck/BrushEntriesCheck: all PASS.
