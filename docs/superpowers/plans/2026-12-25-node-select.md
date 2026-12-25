# Select Several Nodes - Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Select several nodes with Ctrl+click or a dragged box, then move, copy, paste, duplicate and
delete them together, between brushes too.

**Architecture:** `AlcNodeCanvas.selected` (one id) becomes an ordered set of ids; the last one picked is
the *main* one, which menus and single-node keys use. Group changes are single operations in
`AlcGraphEdit`, so each is one undo step. Copy writes part of the brush in the brush file's own text to
the system clipboard; paste reads it with `AlcGraph.read`.

**Tech Stack:** Java 8 source, run on Java 25. Swing, Java2D. No new libraries.

**Spec:** `docs/superpowers/specs/2026-12-24-brush-nodes-design.md`, section "The editor". Jacob changed
two things on 2026-12-25: Ctrl selects and deselects (the spec said Shift), and a plain drag on the empty
canvas draws the selection box (the spec said it pans).

## Global Constraints

- Installer 2026.12.21.48. Branch `claude/node-select`. Ask Jacob before merging or releasing.
- Java sources ISO-8859-1 and ASCII only (`\u` escapes for anything else).
- Ctrl is Cmd on a Mac (`Toolkit.getMenuShortcutKeyMask()`), where Ctrl+click is a right-click.
- With one node selected everything works as in .47, apart from panning.
- Selecting is not a change to the brush: no undo step, no `*`, nothing saved.
- The Pen path and the Brush always stay. No rule of `AlcGraphRules` can be got round by pasting.
- Pasted text is only read as a brush. It never throws, and never runs or opens anything.
- Not in this plan: variations, Convert to Nodes, living parts. Each has a plan of its own.

**Commands** (`S` is the session scratchpad): `bash $S/bt.sh ACheck BCheck` builds and runs checks
(expected: `ok   ACheck`). Check classes follow `GraphFileCheck.java`.

## Decided here (Jacob to confirm)

1. **Moving the view:** hold **Space** and drag, or drag with the **middle button** (that works already).
   The wheel still zooms and F still fits. Space is there for a pen, which has no middle button.
2. **The box takes every node it touches**, not only those wholly inside. A plain box starts a new
   selection. **Ctrl+box** switches each node it touches: in if it was out, out if it was in, as Ctrl+click.
   An open preview counts as part of its node.
3. **What a copy is wired to:** wires between the copied nodes come along. If the **Pen path** was in the
   selection, copies are fed by this brush's Pen path; if the **Brush** was, they plug in as new layers on
   top. Neither is ever copied itself as part of a group. Other wires from outside are left off.
4. **Too many pins** (8 a brush) **or nodes** (200): nothing is pasted, and the Lab says why. Never half
   of it. Layers past 16 are pasted but left unplugged, and it says so.
5. **Keys:** Ctrl+A all, Ctrl+C copy, Ctrl+X cut, Ctrl+V paste (at the mouse, or the middle of the view),
   Ctrl+D duplicate, Delete, arrows, Esc none. **P** opens every selected preview, or closes them if all
   are open.

## Review Focus

1. Ctrl+click on a slider, swatch or socket of a node: it selects and changes nothing. Task 2.
2. Press on one of several selected nodes without moving: only that one stays selected on letting go;
   with moving, all move and all stay selected. Task 2.
3. A group moved while previews are open: no node jumps, and the shape of the group is kept. Task 2.
4. Undo that takes away selected nodes, another brush opened, or Esc and a second button in the middle of
   a box: no stale selection, nothing changed. Task 2.
5. Pasting something that isn't a brush, a very long text, a brush file from a newer Kinseam, or a picture
   on the clipboard: said in words, nothing changed. Task 3.

## Files

| File (under `src/org/alchemy/core/`) | Change |
|---|---|
| `AlcGraphEdit.java` | group move, delete, duplicate, copy, paste, previews |
| `AlcNodeCanvas.java` | the set of selected nodes, the box, Space, group menu, keys, read aloud |
| `AlcNodeView.java` | `where()` gives `selected` for the live test |
| `docs/MANUAL.md`, `docs/PROJECT-NOTES.md` | how to select; notes |
| `tools/tests/org/alchemy/core/GraphGroupCheck.java`, `NodeSelectCheck.java` (new) | checks |
| `tools/tests/nodes.sh`, `RobotDrag.java` | live part with the real mouse and Ctrl |

---

### Task 1: Group changes, each one undo step

**Files:** Modify `AlcGraphEdit.java`; create `GraphGroupCheck.java`.

**Interfaces**
- `void move(Map<String, float[]> to)`; `boolean delete(Collection<String> ids)`;
  `void preview(Collection<String> ids, boolean on)`
- `String copy(Collection<String> ids)`: brush text, or null and `said()` when nothing can be copied
- `List<String> paste(String text, float x, float y)`: the new ids, their top left at x, y; empty and
  `said()` when refused
- `List<String> duplicate(Collection<String> ids)`: as copy and paste, 30 right and 40 down

- [ ] **Step 1: Write `GraphGroupCheck`**
  - Move three, delete three, duplicate three, paste three: one undo each brings back the same text.
  - Deleting a chain of two in the middle of a path joins the wire back up across both. Deleting with the
    Pen path and Brush in the group deletes the rest and says "The Pen path and the Brush stay."; those
    two alone: refused.
  - Copy of Night Vine's Grow, Taper and Ribbon: wires among them only. With the Pen path in: fed by the
    Pen path of the brush pasted into. With the Brush in: new layers, in the same order, after those there.
  - Settings, pin names, colours and a My SVG drawing come across; ids are new; previews are closed; a
    pin takes a free place. Random nodes keep the seed name rules `duplicate` has today.
  - 7 pins there and 2 pasted: nothing pasted, the pins' reason said. 199 nodes and 2: the same. 15 layers
    and 2: both pasted, one plugged in, said.
  - Not a brush, empty, 5 MB of text, a node type this version doesn't have, a wire that loops: no
    exception; what can't be used is left out and said, or nothing changes.
- [ ] **Step 2: Run it.** Expected: does not compile.
- [ ] **Step 3: Implement.** Paste goes through `make`, `cannotAdd` and `layer`; a text over 4 MB is refused.
- [ ] **Step 4: Run `GraphGroupCheck GraphEditCheck GraphFileCheck GraphChanceCheck`.** Expected: ok.
- [ ] **Step 5: Commit** "Nodes: change several at once".

### Task 2: Select with Ctrl and with a box

**Files:** Modify `AlcNodeCanvas.java`, `AlcNodeView.java`; create `NodeSelectCheck.java`; update the
panning case of `NodeCanvasCheck.java`.

**Interfaces**
- `Set<String> chosen()` in the order picked; `String selected()` stays: the last picked, or null
- `void choose(Collection<String> ids)`; new drag kind `BOX`; `where()` has `selected`: a list of ids

The box is drawn in the accent colour with a light fill. Nodes it would take light up while it is drawn.
Every selected node has the outline a selected node has now. The status line says "3 nodes selected."

- [ ] **Step 1: Write `NodeSelectCheck`** with real mouse events, as `NodeCanvasCheck` does
  - Box over two: those two. One that only touches a corner, or only the preview: taken. Dragged up and
    left: the same. Plain click on empty: none. Double-click on empty still opens the search.
  - Ctrl+click adds, again takes away. Ctrl+box switches each. Ctrl+click on a slider, a swatch and a
    socket selects and leaves the brush's text as it was.
  - Drag one of three: all move by the same amount, one undo step, still selected, also with previews open.
    Drag one that isn't selected: only it moves. Click one of three: only it is selected on letting go.
  - Space+drag and middle drag move the view and leave the selection alone. Space let go in the middle of
    a drag, or the window losing the keys: no stuck hand.
  - Esc or another button during a box: the selection is as it was before.
  - Undo that removes selected nodes, and opening another brush: only nodes that exist are selected.
  - Zoomed to the least and the most: the box takes what it is seen to touch.
- [ ] **Step 2: Run it.** Expected: does not compile.
- [ ] **Step 3: Implement.** A press on a node in the group only narrows the selection on release without
  a move. The wheel changes a slider only when its node is the only one selected.
- [ ] **Step 4: Run `NodeSelectCheck NodeCanvasCheck PreviewCanvasCheck NodeViewCheck SvgEditCheck`.**
  Expected: ok.
- [ ] **Step 5: Commit** "Nodes: select several with Ctrl or a box".

### Task 3: Copy, paste, menu and keys

**Files:** Modify `AlcNodeCanvas.java`; extend `NodeSelectCheck.java`.

**Interfaces:** Consumes Task 1's operations and `chosen()`. The clipboard is reached through one field
that a check can replace, so checks never touch the real one.

- [ ] **Step 1: Write the cases**
  - Each key of decision 5. Copy in one brush, open another, paste: there, and selected.
  - Right-click on one of several gives the group menu: Duplicate, Copy, Cut, Show or Hide previews,
    Delete, with "3 nodes" as its title. Right-click on a node outside the group selects that one and
    gives its own menu, which gains Copy. The empty canvas's menu gains Select all and Paste (grey, with
    its reason, when the clipboard holds no nodes).
  - Clipboard busy, empty, a picture, or plain words: said, nothing changed.
  - Ctrl+C in a text field of the Lab still copies text.
  - Read aloud: "3 nodes selected: Grow, Taper, Ribbon."
- [ ] **Step 2: Run it.** Expected: FAIL on the first key.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run Task 2's checks and `LabWindowCheck`.** Expected: ok.
- [ ] **Step 5: Commit** "Nodes: copy and paste, between brushes too".

### Task 4: Live test and manual

**Files:** Modify `nodes.sh` (a part of its own, `PARTS=select`), `RobotDrag.java` (a drag and a click
with Ctrl held), `docs/MANUAL.md`, `docs/PROJECT-NOTES.md`; picture `docs/manual/node-select.png`.

- [ ] **Step 1: Write the live part:** box over part of Night Vine, Ctrl+click one out, drag the group,
  Ctrl+C, open another brush, Ctrl+V, Save, draw; Space+drag moves the view.
- [ ] **Step 2: Run it.** Expected: `NODES TESTS OK`.
- [ ] **Step 3: Manual and notes.** The line "Drag the empty canvas to move around" changes.
- [ ] **Step 4: Commit** "Select several: live test and manual".

## Closing

- Review the whole branch against this plan and its Review Focus; fix what matters, failing test first.
- Full suite. Expected: `FINAL CHECKS OK`.
- Build and send installer 2026.12.21.48, its update zip and release notes, which say first that dragging
  the empty canvas now selects. Merge and release only when Jacob says so.
