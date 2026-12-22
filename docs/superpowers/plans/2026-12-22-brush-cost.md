# Brush Cost Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Score every brush's cost on this computer, explain it per layer with fixes, and split the live frame by brush.

**Architecture:** A pure cost model (AlcCost) prices shapes; a probe (AlcCostProbe) draws a standard stroke in the preview sandbox and watches whether it settles; a machine factor learnt from live frames turns units into ms. UI: Brush Lab Weight strip, brush-list dots, Performance "What is costing now"; MCP `brush_cost`; CSV export.

**Tech Stack:** Java 8 API level (no readAllBytes), Swing, existing sandbox (AlcPreviewSandbox), checks in tools/tests/org/alchemy/core run by checks.sh.

**Spec:** docs/superpowers/specs/2026-12-22-brush-cost-design.md

## Global Constraints
- Java sources ASCII only; branch `claude/brush-cost`; no merge without Jacob's OK.
- Levels: Light (>= 60 strokes or settles within 1 s), Medium (20-59), Heavy (8-19), Very heavy (< 8, or a blend mode that leaves the card).
- Strokes line: "about N strokes fill a 60 FPS frame on this computer" (16.7 ms budget).
- Weight strip recomputes 0.5 s after the last change; list dots compute only when AlcIdle.quiet.
- A settled shape is one unchanged for 12 frames (AlcCanvas.STABLE_FRAMES).

## Review Focus
- A brush that draws nothing in the probe (MIDI Brush, empty recipe): reported as "can't measure", never a crash or "Light".
- A brush that animates forever: "never settles" and its cost counted every frame.
- The probe must never touch the live canvas or the real brush's settings (sandbox only), and never run while drawing.
- Live split with zero shapes or no frames yet: shows "nothing drawn", no divide by zero.
- Multiply fallback flagged only in the conditions AlcGpu uses (effects on or see-through background).

---

### Task 1: AlcCost model
**Files:** Create `src/org/alchemy/core/AlcCost.java`; Test `tools/tests/org/alchemy/core/CostCheck.java`
**Produces:** `static float units(AlcShape s)`; `static boolean leavesCard(int blend, boolean transparentOrFx)`; `static String level(float strokesPerFrame, float settleSeconds, boolean leavesCard)`; `static int strokesPerFrame(float msPerMovingStroke)`; `static float msPerUnit()` / `static void learn(float frameMs, float units)` (smoothed, prefs `org/alchemy/cost`).
- [ ] CostCheck: a 100-segment path costs more than 10; a 200x200 see-through fill more than an opaque one of the same size; texture/gradient paint more than flat; outline adds; level boundaries 60/20/8 and settle<=1 s -> Light; leavesCard for Lighten always, Multiply only with fx/transparent; strokesPerFrame(0) safe. Run: FAIL (no class). Implement. Run: ok.

### Task 2: AlcCostProbe
**Files:** Create `src/org/alchemy/core/AlcCostProbe.java`; Test `tools/tests/org/alchemy/core/CostProbeCheck.java` (needs the built modules: run via app MCP in Task 5 too)
**Produces:** `static Result probe(AlcModule m, AlcRecipe r)` with `float unitsMoving, settleSeconds (Float.POSITIVE_INFINITY = never); int shapes; boolean leavesCard; List<Part> parts` and `Part{String what, fix; float share}`; `boolean measured`.
- Standard stroke = the brush-picture stroke scaled to 1280x720 at 60% width; after release advance sandbox timers 4 s at 30 fps, recording per shape the last frame it changed (path bounds+segment hash, colour, alpha).
- Brush Lab: per layer probe with other layers off; reasons: marks per stroke (Spacing/Count), texture, Live grain, Live wires by name, see-through stacking, Style both, blend.
- [ ] Check with a fake module (a tiny AlcModule that adds N shapes and optionally keeps moving one via an AlcClockTimer): N=50 static -> settles, shapes 50; moving -> never. Empty module -> measured=false.

### Task 3: Learn the machine factor
**Files:** Modify `AlcCanvas` (after AlcPerf.render) to call `AlcCost.learn(ms, units of shapes drawn directly this frame)`.
- [ ] CostCheck: learn() converges toward frameMs/units; ignores frames with < 1 unit.

### Task 4: Brush Lab Weight strip
**Files:** Modify `AlcBrushLabWindow.java`; Test extend `LabWindowCheck` (strip exists, shows a level after a change, reasons listed).

### Task 5: Brush list dots + Performance "What is costing now" + MCP + export
**Files:** `AlcBrushList.java` (dot, idle queue, cache `Brushes/Costs.properties` keyed by class+settings hash), `AlcLayersPanel.java` (live split by AlcShape.brush), `AlcControl.java` + `McpTools.java` (`brush_cost`: name -> score; all -> table; live -> split), `AlcMenuBar.java` (File > Export Brush Costs...). Test `tools/tests/brushcost.sh` via MCP: scores for Shapes (Light), a Live-wired Brush Lab brush (never settles), MIDI Brush (can't measure); live split lists brushes on the canvas.

### Task 6: Manual + full suite + installer
- [ ] docs/MANUAL.md chapter 13 and MCP.md; final3 with the new checks; installer 2026.12.21.17.
