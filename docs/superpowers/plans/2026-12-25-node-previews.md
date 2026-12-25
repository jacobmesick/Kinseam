# Previews Above Nodes - Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Right-click a node to open a tiny live picture above it of what the brush has made up to
that node.

**Architecture:** The Lab's test stroke already works out what every connected node makes and keeps
it (`AlcGraphNodes.Op`: paths, points, marks, pieces). A new `AlcNodePreview` draws that into a small
picture and keeps it until the node changes. Nothing is worked out twice. Open previews push nodes
down on screen only, through a shown place kept apart from the saved one.

**Tech Stack:** Java 8 source, run on Java 25. Java2D. No new libraries.

**Spec:** `docs/superpowers/specs/2026-12-24-brush-nodes-design.md`, section "The editor".

## Global Constraints

- Installer 2026.12.21.47. Branch `claude/node-previews`. Ask Jacob before merging or releasing.
- Java sources ISO-8859-1 and ASCII only (`\u` escapes for anything else).
- Off by default. Open and closed from the right-click menu. Which are open is saved with the brush.
- With the Lab closed, minimised or behind another tab, previews do no work at all. Open, they run at
  up to 15 a second and give way first when a frame runs long.
- Pushed nodes move on screen only: the places Jacob chose are saved, and come back when previews close.
- Previews never change what a brush draws, on the canvas or in the test stroke.
- Previews are pictures in the Lab window only. They are never on the canvas, in Undo's shapes, in the
  output or in an export.
- Not in this plan: multi-select, copy/paste, variations, Convert to Nodes.

**Commands** (`S` is the session scratchpad; run from the worktree):
- Build: `./build.sh > $S/wbuild.log 2>&1; grep -a "error:" -A3 $S/wbuild.log` (expected: no output)
- Checks: `bash $S/pchecks.sh ACheck BCheck | grep Check` (expected: `ok   ACheck` for each)
- Check classes follow `GraphFileCheck.java`: `need(boolean, String)`, exit 1 on a failure.

## Decided here (Jacob to confirm)

1. **What each kind of node shows**, all on the test stroke, so drawing your own there changes every
   preview:

   | Node | Its preview |
   |---|---|
   | Pen path and everything that gives paths | the lines, in the path colour |
   | Points | a dot at every point |
   | Ribbon, Dots, Stamps, Shape, Lines | the marks, in the marks colour, as they have none yet |
   | My SVG | the drawings in their own colours, or the marks colour when Colours is Layer |
   | Layer | that layer alone, in its real colours |
   | Brush | the whole brush |
   | Signals and pins | a line: along the stroke if it differs there (Pressure), else its last 4 seconds (Kick) |
   | Colours and colour pins | its colours along the stroke |

2. **A node that isn't connected to the Brush yet previews too.** That is when a preview helps most.
   The test stroke itself still shows only what the Brush draws.
3. **Opening or closing one is an undo step and counts as a change to the brush**, as moving a node
   does. That follows from saving it with the brush.
4. **A node you drag stays where you let go**, even if a preview had pushed it. Nothing shifts while
   you drag; the others settle when you let go.
5. **P** opens or closes the selected node's preview.

## Review Focus

1. All previews open on a heavy brush while performing: the canvas keeps its frame rate; the previews
   slow down instead. Task 1 and Closing.
2. Clicking, wiring or dropping on a node that a preview has pushed: it lands on what is seen, not on
   the saved place. Task 3.
3. A brush saved with open previews is opened by .46: it draws the same, and saving there loses
   nothing. Task 2.
4. An unconnected, failed, empty or trimmed node, one point of ink, or silence: a preview says so in
   words or stays empty, and never throws in the paint. Task 1.
5. Zoomed far out or in, on a scaled screen: previews stay sharp, and pictures don't grow without
   limit. Task 1.

## Files

| File (under `src/org/alchemy/core/`) | Change |
|---|---|
| `AlcNodePreview.java` (new) | draws one node's output into a picture; keeps it; paces itself |
| `AlcGraphRun.java`, `AlcNodeStroke.java` | the test stroke also works out previewed nodes that don't reach the Brush |
| `AlcGraph.java`, `AlcGraphEdit.java` | `Node.preview`, saved as `set <node>.preview = on`; opening and closing |
| `AlcNodeBox.java`, `AlcNodeCanvas.java` | shown places, pushing down, the picture above the node, menus, P |
| `AlcNodeView.java` | the timer moves the previews; live test places |
| `McpTools.java`, `docs/MANUAL.md`, `docs/PROJECT-NOTES.md` | Claude's help, manual, notes |
| `tools/tests/org/alchemy/core/PreviewCheck.java`, `PreviewCanvasCheck.java` | new checks |
| `tools/tests/nodes.sh`, `tools/bench/node-timing.py` | live part; timing with previews open |

---

### Task 1: Draw what a node makes

**Files:** Create `AlcNodePreview.java`, `PreviewCheck.java`; modify `AlcGraphRun.java`,
`AlcNodeStroke.java`.

**Interfaces**
- `AlcGraphRun(AlcGraph g, Ink ink, AlcGraphPins pins, Collection<String> also)`: works out these
  nodes too. The present constructor passes none. `changed()` and `layout()` count them; the pieces
  returned are still only the Brush's.
- `AlcNodeStroke.brush(AlcGraph g, AlcGraphPins p, Collection<String> also)`;
  `Rectangle2D AlcNodeStroke.view()`: the part of the stroke's space the test stroke shows.
- `final class AlcNodePreview`: `AlcNodePreview(String id)`;
  `void tick(AlcGraphRun run, long now)` (keeps a signal's last 4 seconds: 60 values);
  `boolean stale(AlcGraphRun run, int wide, int high)`;
  `BufferedImage picture(AlcGraphRun run, Rectangle2D view, Color canvas, int wide, int high, long now)`;
  `String words()` ("" when there is a picture to see).
- `Op.stamp` tells whether a node changed; `picture` returns the same image while it hasn't.

The view is fitted whole into the picture, 16 by 10. Layer and Brush are drawn on the canvas's
background colour, the rest on `AlcNodeSkin.WELL`. Words: "Nothing plugged in", "Stopped working", or
"Draw a stroke" when there is no ink. Pictures are at most 640 wide.

**Pace:** a preview that took `t` ms to draw isn't drawn again for `10 t` ms, and one tick spends at most 4 ms
on previews: those left over come first in the next tick. One heavy preview therefore costs a tenth
of the time at most.

- [ ] **Step 1: Write `PreviewCheck`** (use `GraphRunCheck.ink`, `Fake`, `frame`)
  - One case for each row of the table above, by pixels: the path colour on the line and nowhere far
    from it; a dot at each point; a Layer's own colour; the other layer's colour absent; file colours
    for My SVG; the Brush's picture equal to the test stroke's at the same size.
  - Pressure gives a line that follows the ink's pressure. Kick gives a line that jumps at the tick
    of a hit and scrolls; after 4 s the hit is gone. A Curve that goes to 2 stays inside the picture.
  - A node wired to nothing after it: no preview without `also`, a picture with it. `run.layout()`
    gives equal pieces with and without `also`, for all five built-in node brushes.
  - Nothing changed: the same image object. Kick moves only one branch: only its nodes' pictures change.
  - No ink, one point, no input, a node that throws, a trimmed node, an unknown node, a wanted size of
    0 and of 5,000: no exception; the words above; never more than 640 wide.
  - Pace: with a picture made to take 20 ms, it is drawn at most 5 times in a second of ticks, and
    eight previews of 2 ms each all get their turn within 4 ticks.
- [ ] **Step 2: Run it.** Expected: does not compile (`AlcNodePreview`).
- [ ] **Step 3: Implement.** Draw from `Op.paths`, `points`, `marks`, `pieces`, `Sig.at` and `Col.at`.
- [ ] **Step 4: Run `PreviewCheck GraphRunCheck GraphNodesCheck SvgNodeCheck GraphSpeedCheck`.**
  Expected: all ok, with the run's speed as before.
- [ ] **Step 5: Commit** "Previews: a picture of what a node makes".

### Task 2: Open, close, save and undo

**Files:** Modify `AlcGraph.java`, `AlcGraphEdit.java`; extend `GraphFileCheck.java`,
`GraphEditCheck.java`.

**Interfaces**
- `boolean AlcGraph.Node.preview`; `copy(as)` keeps it for the same id and leaves it closed for a
  duplicate.
- `AlcGraphEdit.preview(String id, boolean on)`; `AlcGraphEdit.previews(boolean on)` (all nodes of a
  known type). Each is one undo step. They raise `version()` but not `looks()`: the brush draws as it did.

- [ ] **Step 1: Write the cases**
  - `set r.preview = on` is written after the node's `pin` line, only when open; read back and
    written again it is the same text. `off` or anything else reads as closed.
  - On an unknown node the line is kept and written back.
  - What .46 does with it: a setting a node doesn't have (`set r.preview9 = on`) is in `kept` and
    written back whole, and the brush's pieces are the same.
  - Open, undo, redo. Open all and undo: one step. Opening an open one: no step.
  - Duplicate of a node with an open preview has it closed.
- [ ] **Step 2: Run them.** Expected: FAIL (`preview` is kept as an unreadable line).
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run `GraphFileCheck GraphEditCheck GraphChanceCheck RecipeCheck`.** Expected: all ok.
- [ ] **Step 5: Commit** "Previews: open and closed is saved with the brush".

### Task 3: On the canvas

**Files:** Modify `AlcNodeBox.java`, `AlcNodeCanvas.java`, `AlcNodeView.java`; create
`PreviewCanvasCheck.java`.

**Interfaces**
- `double AlcNodeBox.y`: where the node is shown. Every use of `b.n.y` for drawing, hitting, wires,
  Fit and free places becomes `b.y`. Only saving and moving use `n.y`.
- `static final int AlcNodeBox.above(double w)`: the room a preview takes: `w * 10 / 16 + 6`.
- `Rectangle AlcNodeCanvas.previewAt(String id)`: on screen, or null.

**Pushing down:** take the nodes from the top by saved `y` (then by their order in the brush). A node
is shown at its saved `y` plus the least push that clears every node `m` above it whose width overlaps
its own. With `gap = n.y - (m.y + m.h)` from the saved places:
- it has a preview: `shown(n) - above >= shown(m) + m.h + 10`
- no preview, `gap >= 0`: `shown(n) >= shown(m) + m.h + min(gap, 10)`
- no preview, `gap < 0` (Jacob put them overlapping): `shown(n) >= shown(m) + (n.y - m.y)`

With no preview open every push is 0.

What the artist sees:
- Right-click a node: **Show preview** or **Hide preview**, key P. On a node from a newer Kinseam it
  is grey with the reason. Right-click the empty canvas: **Show all previews** or **Hide all previews**.
- The picture sits above the node, as wide as it, with the node's own outline colour. Clicking it
  selects the node; dragging it moves the node; right-click gives the node's menu.
- Opening one brings it into sight. Fit takes previews in.

- [ ] **Step 1: Write `PreviewCanvasCheck`** (real mouse events, as `NodeCanvasCheck`)
  - The three rules above, one case each, and a chain of three. In all five built-in brushes with all
    previews open, no picture meets a node or another picture. Closed again: every place as before,
    and the saved text the same as at the start.
  - On a pushed node: its slider, its socket, its title, a wire to it and a drop on that wire all work
    where they are seen. `controlAt`, `socketAt`, `titleAt` and `fileAt` give the shown place.
  - Drag a pushed node 40 right: it follows the pointer with no jump, no other node moves until the
    button is let go, and it stays where it was let go if that place is free. Arrow keys move it from
    where it is shown. A click without a drag changes nothing.
  - The menu's words and P, both ways; P with nothing selected does nothing and says "Select a node
    first."; P while typing a number is only a letter. The selected node is read aloud with
    "preview open".
  - A new node, from a click, the browser or an SVG drop, doesn't land on a preview.
  - The window hidden, or its tab behind another: no picture is drawn in 10 ticks. Drawing slow
    (`AlcPerf` over `SLOW_MS`): at most one round of previews a second.
  - Zoom 0.25 to 2: pictures are made at the size shown on screen, once per size, not per wheel step
    while it turns.
- [ ] **Step 2: Run it.** Expected: does not compile (`previewAt`).
- [ ] **Step 3: Implement.** `tick()` draws the pictures; `paintComponent` only copies them. Repaint
  only a changed picture's rectangle. Rebuild the test stroke when an open preview's node isn't in it.
- [ ] **Step 4: Run `PreviewCanvasCheck NodeCanvasCheck NodeViewCheck SvgEditCheck LabWindowCheck`.**
  Expected: all ok.
- [ ] **Step 5: Commit** "Previews above nodes".

### Task 4: Claude, the live test and the manual

**Files:** Modify `McpTools.java`, `tools/tests/nodes.sh`, `tools/bench/node-timing.py`,
`docs/MANUAL.md`, `docs/PROJECT-NOTES.md`.

- [ ] **Step 1: Claude.** `brush_lab` action `nodes` explains `set <node>.preview = on` in one line.
- [ ] **Step 2: `nodes.sh`.** In the running program with the demo loop: open Night Vine, open a
  preview from the menu and one with P, see the picture change with the kick, draw a test stroke and
  see it change, use a pushed node's slider; save, restart, the same previews are open; canvas and
  output show no preview.
- [ ] **Step 3: Timing.** `node-timing.py` also times 40 strokes of Night Vine and of Ladybugs with
  every preview open.
- [ ] **Step 4: Manual.** "Previews" under "Brushes made of nodes", with a picture. PROJECT-NOTES.
- [ ] **Step 5: Run `nodes.sh` and all unit checks.** Expected: `NODES TESTS OK`, no FAIL.
- [ ] **Step 6: Commit** "Previews: live test, timing and manual".

## Closing

- Review the whole branch against this plan and its Review Focus; fix what matters, failing test first.
- Full suite. Expected: `FINAL CHECKS OK`. If only `FlowCostCheck`'s flag against Driftwood timing
  fails, run it five times alone and report the count.
- On Tron, in a private folder: 40 strokes with a test tone, Lab closed, Lab open, Lab open with every
  preview open. Expected: 60 fps in all three, and previews add under 3 ms a frame. If not, lower the
  4 ms share and record it.
- Build and send installer 2026.12.21.47, its update zip and release notes. Merge and release only when
  Jacob says so.
