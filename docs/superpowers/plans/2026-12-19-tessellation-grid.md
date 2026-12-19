# Tessellation Grid + Tilings Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Tessellation strokes share one canvas grid and fill in each other's empty cells, with eight more tilings.

**Architecture:** `TessMath` gains the eight tilings (lattice basis + per-cell motif, Cairo computed once as the snub-square dual) and a shape kind per tile. `Tessellation` anchors a stroke's grid at the canvas middle when Grid is on and, when laying a tile, skips cells held by another live stroke on the same grid (settling that tile in instead).

**Tech Stack:** Java (ASCII), Kinseam module `modules-2.0/tessellation`.

**Spec:** `docs/superpowers/specs/2026-12-19-tessellation-grid-design.md`

## Global Constraints

- Tiles indices 0-3 (Triangles, Squares, Hexagons, Diamonds) unchanged; new ones appended in this order: Bricks, Basketweave, Herringbone, Octagons & Squares, Hexagons & Triangles, Squares & Triangles, Cairo, Kites.
- Convex tiles only. Java sources ASCII.
- Grid toggle default on; a plain boolean field so presets/Scenes/MIDI carry it like the others.

## Review Focus

1. A tiling with gaps or overlaps at some cell far from the origin (negative i/j, large i/j).
2. Tiles missing at the band's edge because `cellRange` doesn't reach far enough for a tiling whose tiles extend more than one cell.
3. Fill-in against a stroke that was undone, cleared or parked: its cells must be free.
4. Fill-in between strokes with different Size/Angle/Tiles, or Grid off: no merging.
5. A preset saved before this change (no grid field, tiles 0-3) loads unchanged.

---

### Task 1: The eight tilings in TessMath

**Files:** Modify `modules-2.0/tessellation/src/org/alchemy/create/TessMath.java`; Test `tools/tests/org/alchemy/create/TessMathCheck.java`

**Interfaces — Produces:** constants `BRICKS=4, BASKETWEAVE=5, HERRINGBONE=6, OCTAGONS=7, TRIHEX=8, SNUB=9, CAIRO=10, KITES=11`; `static final int COUNT = 12`; `subCount(type)` (Bricks 1, Basketweave 2, Herringbone 2, Octagons 2, Trihex 3, Snub 6, Cairo 4, Kites 6); `tile(type, s, i, j, k)`; `kind(type, k)` -> 0/1 (shape kind or orientation); `key(i, j, k)` with k up to 7; `cellRange` margin 2.

- [ ] Step 1: extend `TessMathCheck`: for every type 0-11 and cells (3,-2), (-7,5): tiles of one cell sum to `cellArea`; every tile is convex; coverage: sample a 40x40 grid of points in a box around (0,0) and around (500,-300) (s = 20): each point inside exactly one tile of the cells `cellRange` gives (points on edges skipped, tolerance 1e-7). `kind` in {0,1}. Keys distinct for k 0-5.
- [ ] Step 2: run - Expected: FAIL (types 4-11 missing).
- [ ] Step 3: implement. Proportions: Bricks s x s/2, rows offset s/2. Basketweave: s blocks split in two, horizontal when (i+j) even. Herringbone: unit u = s/2, bricks 2u x u, lattice (u,u),(2u,-2u). Octagons: octagon width s, edge s/(1+sqrt2), diamond squares at lattice points. Trihex: edge s/2, lattice (2e,0),(e,e*sqrt3), hexagon + up/down triangle at (e,0). Snub: cell s, edge s/sqrt(2+sqrt3), squares at (0,0) turned 15 deg and (s/2,s/2) turned -15 deg, four triangles. Cairo: the four pentagons around the snub cell's four vertices (centroids of the faces round each vertex). Kites: hexagon lattice, six kites centre-midpoint-corner-midpoint.
- [ ] Step 4: run - Expected: PASS.
- [ ] Step 5: commit "Tessellation: eight more tilings".

### Task 2: Grid, fill-in, colours by kind, toolbar

**Files:** Modify `modules-2.0/tessellation/src/org/alchemy/create/Tessellation.java`; Test `tools/tests/tessellation.sh` (new, MCP)

**Interfaces — Consumes:** Task 1. **Produces:** field `boolean grid = true`; toolbar toggle "Grid"; Tiles list of 12.

- [ ] Step 1: write `tessellation.sh` (launch with MCP like `vine.sh`): Grid on, Hexagons, two crossing strokes -> shape count less than the sum of each stroke drawn alone on a clear canvas (fill-in), and no two tile centres closer than 0.3 x Size; Grid off -> the sum; every one of the 12 tilings draws (shapes > 0); undo the first stroke then draw a third over its area -> it fills there; `list_controls` shows `Tessellation/Grid` and 12 Tiles choices.
- [ ] Step 2: run - Expected: FAIL.
- [ ] Step 3: implement: Band keeps `grid` flag; origin canvas middle when on; fill-in check over `live` bands with the same signature whose tile shape is on the canvas (`AlcStrokeRecorder.onCanvas()`), settling `edge`/`s` like the own-band case; colour offset `+ kind * 0.5 / pal.length` (mixed) or `* 0.15` (orientations); Tiles list from `TessMath` names.
- [ ] Step 4: run - Expected: PASS; full suite `FINAL CHECKS OK`.
- [ ] Step 5: docs: BRUSHES.md Tessellation entry, PROJECT-NOTES.md; commit "Tessellation: shared grid and fill-in".
