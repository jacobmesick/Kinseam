# Fluid Flow, Part 4: Brush Cost for Flow, five example brushes

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Brush Cost explains what each Flow control costs, with the cheapest fix, measured on this
computer; five example brushes made only from Lab options; docs.

**Architecture:** A new pure class, `AlcFlowCost`, times the flow maths itself (AlcFlow, AlcFluid,
AlcWalls) on a test stroke, once per setting, cached. `AlcCostProbe.combine` adds its causes to a
Brush Lab brush's result. The probe's rendering units stay as they are; flow is CPU work per frame,
so it is reported in ms, not as a share of the drawing.

**Spec:** `docs/superpowers/specs/2026-12-22-fluid-flow-design.md` (Brush Cost, Example brushes, Tests).

## Global Constraints

- Java sources ISO-8859-1 and ASCII only.
- Output stays vector.
- No Swing in AlcFlowCost.
- Every technique is a Lab option: the examples use only recipe settings and wires.

## Rulings

1. **Wisp and Bottled Storm both use Flow time Never.** The spec makes both Never, but its test
   says "names Flow time for Wisp and not for the others". So the check is that the cause
   "Flow time: Never" appears for Wisp and Bottled Storm, and not for the three that stop. The
   finite cause is worded without the words "Flow time". Cost if wrong: one test line.
2. **Levels aren't forced.** Brush Cost reports what it measures; the examples are tuned to look
   good, then I report the levels they get.
3. **No test tone.** The test machine has no sound device and no fake input, so the box test runs
   Bottled Storm without music (Strength at its quiet value). Cost if wrong: the test doesn't
   prove the box holds under loud music. WallsCheck covers strong flows in a box directly.
4. **Settle time.** For a flow brush, settle time comes from the recipe (Flow time + Ease out,
   or never), not from watching. The probe watches only 3 s, and flow is deterministic. Its own
   ms per frame is added to the per-stroke cost, so the level counts it. The shared canvas fluid
   isn't any one stroke's cost, so it is reported on its own line.
5. **The private test copy stays private.** Brush Lab sets the shared fluid and wall readings
   (`AlcFluid.current/awake`, `AlcWalls.current/inUse`) only from the real brush, not from Brush
   Cost's private copy. Found while reading: a probe that stops mid-flow left "stepping" in the
   performance report.

## Tasks

1. **AlcFlowCost and FlowCostCheck.**
   - `msPerFrame(AlcRecipe, points)`: the stroke's flow work per frame. Turbulence costs more
     than Whirlpool, and more with Detail.
   - `fluidMs(across)`: Coarse costs less than Fine.
   - `wallsMs(across)`.
   - `causes(AlcRecipe, points)`: only for flow brushes:
     - "Flow time: Never" when it never stops, otherwise "It flows for N s after you let go";
     - Detail N -> 1 with the saving;
     - the flow line, naming the cheaper sources;
     - Walls: Shapes;
     - Canvas fluid -> Coarse.
   - Cached.
2. **The probe** adds the causes; JSON `ms_per_frame`; the Lab strip shows "(X ms)"; settle comes
   from the recipe; the private copy keeps its fluid to itself (flow.sh RED first);
   `brush_cost live` gets `canvas_fluid` and `walls` lines.
3. **Five example brushes** built in: Ink in Water, Smoke Ribbon, Whirl Dots, Wisp, Bottled Storm.
   flow.sh:
   - each draws and stays vector;
   - finite ones differ while flowing and are identical once settled;
   - brush_cost names "Flow time: Never" for Wisp and Bottled Storm only;
   - a box, then Bottled Storm inside it: still inside after a while.
4. **Docs, suite, installer.** MANUAL Brush Cost for Flow and the example brushes; MCP text;
   FlowCostCheck in final3.sh; full suite; push; installer 2026.12.21.26; ask before merging.
