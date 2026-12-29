# The node editor: clearer and better looking

Drawings: [nothing selected](node-look/nothing-selected.png), [one node selected](node-look/one-selected.png). They show the
idea; sizes and words may move a little.

Ships as .58, after the other work now going into .56 and .57. It stays on its own branch until then.

## Why

A brush is its wires, and today the wires are the weakest thing on the screen: blur a picture of the editor and only title bars and
toolbar buttons are left. Every node shows every setting, wires run behind nodes, and what a setting does is only in a tooltip.
The aim: see at a glance how a brush runs, and learn what a node does without leaving the window.

## What was chosen

The artist chose all ten changes, in three steps to try one after another, over "the look only" (a big brush stays crowded) and "a simple view and
a full view" (two editors to learn and to look after). Added by the artist: colour stays on the titles; the right side describes the one
selected node; the bottom of it describes the setting under the pointer.

## Step 1: the look

- **Main road.** Path, points, marks and layer wires are thick, signal and colour wires thin. Colours and socket shapes stay as they are.
- **Titles keep their colour**, a shade deeper than today so the wires stand in front. The selected node's title has the full colour.
- **Main in and out on the title line**, so a chain runs straight. Nodes with several inputs keep the others as rows.
- **A wired setting says so in words**: "40 x Pressure" in place of its slider. Double-click still types the number; the panel has the slider.
- **Unwired sockets** are small and hollow until the pointer is near or a wire is being pulled. The place to hit stays as big as today.
- **Top bar**: name, variation, New, Undo, Redo, Tidy (step 2), More (Duplicate, Rename, Delete, Update picture, Node browser), and Save as the one bright button.

## Step 2: the right side, and room

- **One node selected**: its name and colour, what it does, something to try, what it is fed by and feeds, and all of its settings as full-width sliders.
  Folded sections stay folded. Settings that don't matter now are left out, as on the node.
- **The box at the bottom** describes the setting under the pointer: what it does, from what to what, and what is plugged in. It works for a slider in the panel and
  one on the node. It keeps the last one when the pointer leaves, and has a fixed height so nothing jumps. The keyboard's focus counts as the pointer.
- **Nothing, several, or the Brush node selected**: the whole brush. The finished stroke, its picture as it stands in the brush list (Kinseam has no
  list called favourites; the brush list at the left and the toolbar are where a brush is picked), the pinned settings that go with it to the toolbar,
  and later "What this brush does" (step 3). Added by the artist: clicking empty space or the last node always brings the finished brush back.
- **The test stroke stays at the top always**, to see what a slider does while it moves. With one node selected it can show the *whole brush* or *up to this node*.
- **Settings fold.** A node shows its main settings and those wired or changed; the rest are behind "4 more settings". What has been changed is never hidden.
- **A pin is a tag on its wire.** Selected, it has the same panel as any node.
- **Tidy** puts the nodes in columns from left to right, signals under what they feed, no wire behind a node. Only when pressed, one Undo.

## Step 3: help

- **Pictures in the node browser**, from the node guide. Signals keep names only.
- **What this brush does**, in plain words in the kinds' colours, from the wires. Long brushes: each layer one line. A node it has no words for goes in by its name.
- **Spotlight.** Selecting one node fades what neither feeds it nor is fed by it. A switch under More turns it off.

## The Puppets window too

Asked for by the artist on December 29. The Brush Lab and Show > Puppets stay two systems with one look: learn one and the other reads the same.
Agreed order: .57 ships the puppets as they are, .58 has the new look in both, and the manual (pictures and PDF) waits until both are done.

- **One place for the look.** `AlcPuppetNodes` draws its own nodes today. Colours, title shades, wire widths and sockets come from `AlcNodeSkin` for both.
- **Main road:** what a part hangs on (body, joint, wings) is thick; signals are thin. A colour each for signals, joints and parts, full when selected.
- **Wired settings in words** ("17 x Bass"), small empty sockets, the main in and out on the title line.
- **Right side** (step 2): the selected node and the box describing the setting under the pointer. The list of layers stays. Nothing or several selected: the whole puppet.
- **From Puppets to the Brush Lab:** a signal's wire gets brighter with the music in it. Only if it costs no more to draw.
- Built December 29: `AlcPuppetNodes` draws with `AlcNodeSkin` (parts as Points, joints as Path, signals as Signal), `PuppetLookCheck`.
- Still to do with step 2: parts side by side look wired to each other, since the road from a joint passes behind the nearer ones. With unused
  settings folded away the nodes are short enough to stand in one column each step along the road; Tidy lays them out so.
- Right side built December 29, one panel for both windows (`AlcNodeSide`; what it says: `AlcNodeBrushSide`, `AlcPuppetSide`). Checks: `NodeSideCheck`, `PuppetSideCheck`.
  The words are in `src/org/alchemy/data/node-words.txt`, for the program and the guide. In the Brush Lab the test stroke shows the whole brush or what it is
  "Up to this node". The brush-list picture is drawn again a moment after a change; one that takes over 80 ms waits for a click.
- Add node built December 29: the list on the left is gone. A gold button at the left end of both bars (`AlcNodeAdd`) drops the same searchable list
  (`AlcNodeBrowser`, filled by a `Stock`: `Lab` or `Puppet`) over the canvas; it goes when a node is picked or dragged out, with Esc, or a press elsewhere.
  Save is gold only while there is something to save, so two golds don't compete.
- Grid: a faint one behind the nodes of both windows (`AlcNodeSkin.grid`, 20 units, every fifth line stronger). Moved, dropped and new nodes snap to it;
  Alt places freely; "Snap to grid" in the canvas's right-click menu turns it off in both. Saved places are left as they are.
- The window is called Puppet Layers and has an icon in the main bar. Its keys (`puppets`), folder and file format keep their names; the old menu path still works.
- Must not change: puppet files, saved places, MIDI on every control, how a puppet moves.

## Words

What a node does, something to try and what each setting does come from one place for the program and the guide: the extra words now in
`tools/manual/nodes/examples.txt` move into the program.

## What must not change

- Brush files, how brushes draw, their saved places, shortcuts, right-click menus, pins, MIDI, variations.
- The engine and the shaded brushes (another branch). None of the node editor's files are touched there today.
- Drawing speed: measured before and after with the Brush Lab open; no more redrawing than now while the brush is not touched.

## Tests

Each step: its own checks, the live node tests, the picture of the star brush looked at sharp and blurred, and a normal and a small window (1366 wide).
The guide's words and pictures are made again after step 3. Full suite before anything is merged. Its own version number, after .56.

## Left to the builder

Exact shades and widths, which settings are a node's main ones (at most three, chosen by how often the built-in brushes change them), Tidy's method.

## Built: folding, pin tags, Tidy

- **Folding.** Each node shows its main settings (`AlcNodes.main`, `AlcPuppet.always`). The rest are behind one line, "N more settings".
  A setting that was changed, has a wire, or has a MIDI knob or modulation stays in sight. While it is worked on it doesn't jump.
  Open nodes are saved as open; nodes below make way and come back.
- **Pin tags.** A pin is only a title line on its wire, with its name and value (or its colour). The panel at the side has its settings.
- **Tidy** (`AlcNodeTidy`, used by both windows). Columns from the wires, then small moves that lower a cost: wires behind nodes first, then
  crossings, bends and height. The same nodes always end up the same way. One Undo. An open group tidies its own nodes.
  The built-in brushes are shipped tidied: 29 wires ran behind a node before, none do now (`TidyCheck`).
- An opened group's tray is brought into view, so its title can always be reached.
- Not taken over: wires that brighten with the music in the Brush Lab. Its canvas repaints only the meters that moved; the wires would need
  much more of it painted each frame.
