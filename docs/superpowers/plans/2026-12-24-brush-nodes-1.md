# Brush Nodes, Installer 1: Engine and Editor - Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a Brush Lab brush by connecting nodes, draw with it live, and pin its signals and
colours to Properties.

**Architecture:** `AlcRecipe` gains an optional `AlcGraph`. The Brush Lab module keeps owning
strokes, pacing, Undo and export; for a graph brush only the step that turns points into shapes is
new (`AlcGraphRun`). Everything about the graph except drawing the editor lives in window-free
classes in `org.alchemy.core`, so the editor, the file reader and `brush_lab` share one set of rules.

**Tech Stack:** Core and modules compile as Java 8 and run on Java 25. Swing, Java2D paths. No new libraries.

**Spec:** `docs/superpowers/specs/2026-12-24-brush-nodes-design.md` (stage 1 of "Building it").
Look and behaviour: `docs/superpowers/specs/2026-12-24-brush-nodes-mockup.html`.

## Global Constraints

- Release: installer 2026.12.21.45. Ask Jacob before merging. Branch `claude/brush-nodes`.
- Java sources ISO-8859-1 and ASCII only (`\u` escapes for anything else).
- List brushes never enter the new code and draw exactly as before.
- Vector only: every mark is an `AlcShape` path. No textures, gradients-as-paint or pictures.
- Limits: 200 nodes, 16 layers, 400 lines out of a node (Grow 2,000 pieces), 1,500 points or marks
  out of a node, 8 pins (4 on the toolbar), 80 undo steps. A limit that is hit is shown, never silent.
- Frame budget, `AlcLabPace` and `AlcParallel` apply to node brushes unchanged.
- With the Lab closed the editor does no work. Open, it repaints live parts at most 15 times a second.
- A node brush may cost at most 1.3 times a list brush with the same shapes (gate in Task 4).
- Not in this installer: previews, My SVG, multi-select, copy/paste, variations, Convert to Nodes,
  Flow, Over time, shading, Cells, Contours, Particles. The browser does not list them.

**Commands** (`S` is the session scratchpad; run from the worktree):
- Build: `./build.sh > $S/wbuild.log 2>&1; grep -i error -A3 $S/wbuild.log` (expected: no output)
- Brush module, for live tests: `./build-module.sh modules-2.0/brushLab $S/run/modules`
- A check that draws with the real Brush Lab starts with the line `// needs module: brushLab`.
- Unit checks: `bash $S/wtchecks.sh ACheck BCheck` (expected: `ok   ACheck` for each)
- Each check class follows `SetupCheckCheck.java`: `need(boolean, String)`, exit 1 on a failure.
- Commit by path, with the session's trailers.

## Review Focus

1. A pin is moved while old strokes of a brush that was since edited, renamed or deleted are on the
   canvas: they keep drawing, using the pin if their own copy still has it. Task 6.
2. A node brush file is cut short, edited by hand or full of nonsense: it opens with what can be
   read, the rest is red or grey, and saving keeps the unread lines. Task 2.
3. A single tap (one point) or a stroke with every point in one place: something sensible draws, or
   nothing, with no error and no bad numbers. Task 5.
4. The stroke's layer count changes in the Lab while a stroke is being drawn: that stroke keeps the
   brush it started with. Task 6.
5. Dragging a node or wire when the mouse button is let go outside the window, or the Lab closes
   mid-drag: the drag ends, nothing is half connected. Task 9.

## Files

| File (under `src/org/alchemy/core/` unless noted) | Holds |
|---|---|
| `AlcGraph.java` | the model: nodes, wires, layer order, copy, read, write |
| `AlcNodes.java` | the catalogue: one `Type` per node |
| `AlcGraphRules.java` | what may connect, the words for why not, in-between nodes |
| `AlcGraphRun.java` | one stroke's evaluation: caches, versions, limits, output pieces |
| `AlcGraphParts.java` | the values that flow: `Ink`, `At`, `Path`, `Points`, `Marks`, `Signal`, `Colour` |
| `AlcGraphNodes.java` | what each node type does (`Maker` per type id) |
| `AlcGraphPins.java` | live pin values shared by a brush's strokes |
| `AlcGraphEdit.java` | edits with undo, no Swing |
| `AlcNodeSkin.java` | sizes, places and painting of one node |
| `AlcNodeCanvas.java` | pan, zoom, drag, menus, keys |
| `AlcNodeBrowser.java` | the list on the left and the search pop-up |
| `AlcNodeView.java` | browser + canvas + test stroke + properties, as one panel |
| `AlcSubSwatch.java` | a colour swatch for the toolbar and Dashboard |
| Modify `AlcRecipe`, `AlcRecipes`, `AlcBrushLabWindow`, `AlcBrushList`, `AlcCostProbe`, `AlcControl`, `mcp/McpTools`, `modules-2.0/brushLab/.../BrushLab.java` | the joins |

---

### Task 1: A baseline for every list brush

Taken before anything else changes, so "draws exactly as before" can be checked.

**Files:** Modify `AlcRecipes.java`, `BrushLab.java`. Test
`tools/tests/org/alchemy/core/ListShapesCheck.java`, data `list-shapes-v1.txt` beside it.

**Interfaces - Produces:** `static Long AlcRecipes.sandboxSeed` (null normally). `BrushLab.Stroke`
uses it for `seed` and for `hue` (`new Random(seed).nextFloat()`) when set and
`AlcPreviewSandbox.current != null`.

- [ ] **Step 1:** Write `ListShapesCheck`: for each `AlcRecipes.exampleNames()`, with virtual time
  (`AlcTime.setVirtual(100000)`), seed 42 and silence, draw the 90-step S stroke of
  `AlcCostProbe.probe` in an `AlcPreviewSandbox`. Fingerprint every shape in order: path points
  rounded to 0.1 px, colour, alpha, style, line width; one line per brush, `name = count:sha1`.
  `-Dwrite=true` writes the file; otherwise compare:

```java
need(now.equals(kept.get(name)), name + " draws as it did: " + now);
need(kept.size() == AlcRecipes.exampleNames().size(), "every built-in has a baseline");
```
- [ ] **Step 2:** Run twice with `-Dwrite=true` before adding the seed hook. Expected: the files differ.
- [ ] **Step 3:** Add `sandboxSeed` and use it. Build, write the file, run the check three times.
  Expected: `ok   ListShapesCheck` each time.
- [ ] **Step 4:** Commit "Baseline of what every built-in brush draws".

---

### Task 2: The graph, the node list and the file

**Files:** Create `AlcGraph.java`, `AlcNodes.java`. Modify `AlcRecipe.java`, `AlcRecipes.java`.
Test `GraphFileCheck.java`; `RecipeCheck` must still pass.

**Interfaces - Produces:**

```java
public final class AlcGraph {
    public static final int MAX_NODES = 200, MAX_LAYERS = 16;
    public static final class Node { public final String id, type; public float x, y; public String name = "";
        public int pin;                          // 1..8 for pins, else 0
        public final Map<String, String> set;    // only what differs from the default
        boolean unknown; }                       // a type this version doesn't have
    public static final class Wire { public final String from, out, to, in; public String broken; }  // broken: why, or null
    public final List<Node> nodes; public final List<Wire> wires;   // wires in the order connected
    public String order = "back";                // back | front | hand
    final List<String> kept;                     // lines not understood, written back as they were
    public Node node(String id); public AlcGraph copy(); public String freshId(String type);
    public float num(Node n, String key); public String choice(Node n, String key); public Color colour(Node n, String key);
    public List<Wire> layers();                  // wires into the Brush, back to front, whatever the order
    public static boolean isGraph(String text); public static AlcGraph read(String text); public String write(String name);
}
public final class AlcNodes {
    public enum Kind { SIGNAL, PATH, POINTS, MARKS, COLOUR, LAYER }
    public static final class Socket { public final String id, label; public final Kind kind; }
    public static final class Setting { public final String key, label, tip; public final Kind takes;  // SIGNAL or COLOUR
        public final float min, max, def; public final String[] choices; public final Color colour;
        public final boolean length, whole, counts; }  // length: scaled by Size; whole: one value a path; counts: changes how many
    public static final class Type { public final String id, name, group, sub, tip;
        public final List<Socket> in, out; public final List<Setting> settings; }
    public static List<Type> all(); public static Type get(String id);
}
```
  `AlcRecipe.graph` (null for a list brush), copied by `copy()`. `static AlcRecipe
  AlcRecipe.ofGraph(String name, AlcGraph g)`: one switched-off ribbon layer, no wires, no pins.
  `AlcRecipe.parse(text)` returns `ofGraph` when `AlcGraph.isGraph(text)`; `write()` returns
  `graph.write(name)` when it has one. That is how costs, pictures and Claude's tools read node
  brushes without their own code.

**File text** (first line fixed, so `isGraph` tests only that):

```
nodebrush = 1
name = Night Vine
order = back
node ki src-kick 0 400
set ki.when = live
node p2 pin 490 420
set p2.name = Star size
set p2.pin = 2
wire ki.o -> cu.a
```

**The node list.** Ranges marked R come from `AlcRecipe.range(key)`: read them, do not retype them.

| id | in | settings | out |
|---|---|---|---|
| `src-<name>` for each `AlcLab.sources()`, lower case, spaces to `-` | | `when`: live, drawn (not on Pressure, Speed, Tilt, Along) | o SIGNAL |
| `curve` | a | `shape` (AlcRecipe.SHAPES), `lo` 0..3 (0), `hi` 0..3 (1) | o SIGNAL |
| `math` | a, b | `op`: multiply, add, subtract, biggest, smallest | o SIGNAL |
| `number` | | `v` 0..2 (1) | o SIGNAL |
| `fall` | a | `ms` 0..4000 (300) | o SIGNAL |
| `pin` | a | `v` 0..2 (1), `affects`: all, new | o SIGNAL |
| `cpin` | a COLOUR | `c` colour (white), `v` 0..1 (0), `affects`: all, new | o COLOUR |
| `pen` | | | o PATH |
| `smooth` `jitter` `scrawl` `scope` `comb` | a PATH | the R setting of that name | o PATH |
| `wave` | a PATH | R `wave`, `wavelength` | o PATH |
| `taper` | a PATH | R `taper` (kept on the path; Ribbon, Lines, Dots and Stamps thin by it) | o PATH |
| `grid` | a PATH | R `grid`; `route`: free, 45, 90 | o PATH |
| `glitch` | a PATH | R `glitch` (its slices: R `slice`) | o PATH |
| `slice` | a PATH | R `slice`, `gap` 0..100 (10): cuts the path into separate pieces | o PATH |
| `mirror` | a PATH | `kind`: mirror, kaleido; `copies` 0..12 (3) whole counts | o PATH |
| `rows` | a PATH | `copies` 0..12 (3) whole counts, R `rowstep`, `rowangle`, `rowscale` | o PATH |
| `turn` | a PATH | `copies` 0..12 (3) whole counts, `turn` 0..360 (0), `by` 0..1 (1) | o PATH |
| `grow` | a PATH | `form` (AlcGrow.FORMS), `toward` (AlcGrow.TOWARDS), R `seeds` counts, `length`, `branches` counts, `spread`, `wander`, `width`, `fine`; all whole | o PATH, t POINTS |
| `along` | a PATH | R `spacing` | o POINTS |
| `area` | a PATH | R `spacing`, `angle`, `scatter` (0) | o POINTS |
| `scatter` | a POINTS | R `scatter` | o POINTS |
| `ribbon` | a PATH | R `width` | o MARKS |
| `lines` | a PATH | R `count` whole counts, `gap`, `width` | o MARKS |
| `dots` | a POINTS | R `size`, `stretch`, `rough` | o MARKS |
| `stamps` | a POINTS | `shape` (AlcRecipe.STAMPS), R `size`, `stretch`, `rough`, `spin`; `turn` 0..360 (0) | o MARKS |
| `shape` | a PATH | `style`: fill, outline, both; R `width` | o MARKS |
| `colour` | | `c` | o COLOUR |
| `mine` | | `which`: Primary, Secondary | o COLOUR |
| `palette` | a SIGNAL "Pick" | `from`: own, strip; `c1`..`c5` | o COLOUR |
| `alternate` | | `c1`, `c2`, `every` 1..20 (1) | o COLOUR |
| `gradient` | a SIGNAL "Position" | `c1`, `c2`, `c3` | o COLOUR |
| `spectrum` | a SIGNAL "Position" | `start` 0..360 (0), `spread` 0..360 (300), `strength` 0..100 (75), `light` 0..100 (62) | o COLOUR |
| `mix` | | `c1`, `c2`, `m` 0..100 (50) | o COLOUR |
| `adjust` | a COLOUR | `hue` -180..180 (0), `strength` 0..200 (100), `light` 0..200 (100) | o COLOUR |
| `readcolour` | a COLOUR | `read`: brightness, strength, hue | o SIGNAL |
| `layer` | a MARKS | `c1`, `c2` colour, R `opacity` | o LAYER |
| `brush` | grows: `1`, `2`, ... LAYER | (order is the graph's) | |

  Limits come from R, but a node must do something the moment it is added, so these start at their own
  value where R starts at 0 or 1: smooth 40, jitter 8, wave 16, taper 70, grid 40, scrawl 20, scope 40,
  comb 40, glitch 30, scatter 24, Stamps and Dots size 16. `mirror` of kind mirror stops at 3 copies.

  Socket `c` on a Layer takes COLOUR or SIGNAL (blends `c1` to `c2`); all other settings take their
  own kind. `length` settings: scrawl, scope, comb, grid, glitch, slice, jitter, wave, wavelength,
  spacing, scatter, width, gap (Lines), size, length (Grow), rowstep. Names, tips, groups and default
  colours follow the mockup's `T` and `CAT` tables where it has the node.

- [ ] **Step 1:** Write `GraphFileCheck`:
  `vineRoundTrips` (`AlcGraph.read(t).write("Night Vine").equals(t)`);
  `everyTypeRoundTrips` (one node of each type, every setting off its default);
  `defaultsAreNotWritten`; `addedNodesDoSomething` (no bending node's main setting defaults to 0); `sourcesAllHaveNodes` (count equals `AlcLab.sources().length`);
  `unknownNodeKept` (`node q sparkle-3000 1 2` and its `set` and `wire` lines are written back
  exactly, `unknown` true); `cutShort` (the vine text cut at every 7th character never throws and
  always has a Brush and a Pen path); `numbersClamped` (`set r1.width = 1e9` reads as 80, `NaN` as
  the default); `tooMany` (250 nodes read as 200 plus kept lines); `layersOrder` (back, front and
  hand give the orders in the mockup's end node; closing a gap renumbers);
  `parseWriteThroughRecipe` (`AlcRecipe.parse(t).write().equals(t)`).
- [ ] **Step 2:** Run. Expected: `FAIL compile GraphFileCheck`.
- [ ] **Step 3:** Implement the two classes and the `AlcRecipe` joins.
- [ ] **Step 4:** Add to the check, for `AlcRecipes` with `-Dkinseam.brushesDir=<temp>`:
  a graph brush saves as `Name.nodebrush`; `names()`, `userNames()`, `get`, `delete`, `isBuiltIn`
  see it; saving a list brush called the same removes the `.nodebrush` only after the new file is
  written, and the reverse; a stray pair of the same name lists once, the newer file winning; a
  failed write (folder made read-only) leaves the old file whole. Watch these fail.
- [ ] **Step 5:** Teach `fileFor`, `files`, `stem`, `save` and `delete` both endings; write through a
  `.tmp` and move. Run `GraphFileCheck RecipeCheck BrushEntriesCheck ListShapesCheck`. Expected: all ok.
- [ ] **Step 6:** Commit "Node brushes: the graph, its nodes and its file".

---

### Task 3: What may connect

**Files:** Create `AlcGraphRules.java`. Modify `AlcGraph.read` (marks bad wires). Test `GraphRulesCheck.java`.

**Interfaces - Produces:**

```java
final class AlcGraphRules {
    static final class Answer { final boolean ok; final String why; final List<String> between; }  // between: node types to add
    static Answer connect(AlcGraph g, String from, String out, String to, String in);
    static boolean direct(AlcNodes.Kind out, String toType, String in);
    static String cannotDelete(AlcGraph g, String id);   // null: it may go
    static String cannotAdd(AlcGraph g, String type);    // null: it may be added
    static void check(AlcGraph g);                       // sets Wire.broken on every wire
}
```

  Exact words (the mockup's, one place only):
  - `A layer plugs only into the Brush.`
  - `That would make a loop: this node already feeds the other one.`
  - `A signal is a number, and that socket needs a path. Plug it into any setting instead.` (the kind varies)
  - `A setting needs a number, and this is a path.` (the kind varies)
  - `That socket takes a colour, and this is a path.` (both vary)
  - `Those are both outputs. Drag to a socket on the left of a node.` / `Those are both inputs. Drag from a socket on the right of a node.`
  - `A brush can have 8 pins. Take one away first.` / `A brush can have 200 nodes.` / `A brush can have 16 layers.`
  - `The Brush is where every layer ends, so it stays.` / `A brush needs a line to draw, so the last Pen path stays.`

  Between: PATH>POINTS `along`; PATH>MARKS `ribbon`; POINTS>MARKS `stamps`; MARKS>LAYER `layer`;
  SIGNAL>COLOUR `gradient`; COLOUR>SIGNAL `readcolour`; and pairs of those (PATH>LAYER is
  `ribbon, layer`; POINTS>LAYER is `stamps, layer`). Never more than two.

- [ ] **Step 1:** Write the check: every output kind into every socket kind gives the answer in the
  table above; every SIGNAL into every setting of every type is `ok`; a loop through 1, 2 and 5 nodes
  is refused; a layer into each non-Brush type is refused; a wire replacing one that made the loop is
  allowed; the pin, node and layer limits; both delete refusals; a file with a loop and a
  layer-to-ribbon wire opens with exactly those wires `broken` and the right words (of a loop, the
  wire connected last is the broken one).
- [ ] **Step 2:** Run, expected FAIL. **Step 3:** Implement. **Step 4:** Run, expected ok.
- [ ] **Step 5:** Commit "Node brushes: one set of connection rules".

---

### Task 4: Evaluation, and the speed gate

Enough nodes for Night Vine: Pressure, Bass, Kick, Curve, Pin, Pen path, Wave, Grow, Ribbon, Stamps,
Layer, Brush.

**Files:** Create `AlcGraphParts.java`, `AlcGraphRun.java`, `AlcGraphNodes.java`, `AlcGraphPins.java`.
Test `GraphRunCheck.java`, `GraphSpeedCheck.java`.

**Interfaces - Produces:**

```java
final class AlcGraphParts {
    static final class Ink { int n; float[] xs, ys, ps, sp, tilt, ts; long seed, born; Color c1, c2;
        List<Color> strip; int steps; float scale; float cx, cy;       // canvas centre, for mirror
        final Map<String, float[]> drawn; }                            // source name > value as each point was drawn
    interface Music { float now(String source); long hits(String source); float[] wave(); float[] bands(); }
    static final class At { float x, y, angle, u; int ink, i; long id; }   // ink: which pen point it came from
    static final class Path { int n; float[] xs, ys, u, half; int[] ink; long id; boolean closed; }
    static final class Points { int n; float[] xs, ys, angle, u, thin; int[] ink; long[] id; }
    interface Signal { float at(At p); }
    interface Colour { Color at(At p); }
    interface Marks { int count(); void at(int i, At into); void draw(int i, GeneralPath out); }
}
final class AlcGraphRun {
    AlcGraphRun(AlcGraph g, AlcGraphParts.Ink ink, AlcGraphPins pins);
    static final class Piece { int layer; GeneralPath path; Color colour; int alpha; }
    void advance(double dtMs, AlcGraphParts.Music m, long now, int reaction);  // live values, falls, hit counts
    boolean changed();                     // would layout() differ from last time?
    boolean lives();                       // does anything in it move after the pen lifts?
    List<Piece> layout(long now);          // back to front
    int cost();                            // marks made, for BUDGET
    Map<String, Integer> trimmed();        // node id > the limit it hit
    Map<String, long[]> work();            // node id > {nanoseconds, path segments drawn}
    String failed(String nodeId);          // why a node drew nothing, or null
    static final int SLOTS = 64;           // pieces per layer
}
final class AlcGraphPins {
    static AlcGraphPins of(String brush);  // one per brush name, for the session
    float value(String nodeId, float own); Color colour(String nodeId, Color own); float take(String nodeId, float own);
    void set(String nodeId, float v); void setColour(String nodeId, Color c); void setTake(String nodeId, float v);
    int version();
}
```

**How it works** (the parts the signatures don't settle):

- The graph is turned into an ordered list once, in the constructor, from the wires that aren't
  broken, starting at the Brush. Nodes that don't reach the Brush are left out.
- Every node keeps its result and a version. A geometry node is worked out again only when the
  version of something it uses changed. A live scalar's version moves when its value moved by more
  than 0.002 (`SHOWN_TOLERANCE`); live Random and Noise move every frame; hit randoms when the count
  moves; pen data when `ink.n` changes; pins when their value changes.
- `advance` works out each music source once a frame. `fall` keeps one value for the stroke, read at
  the stroke's middle, eased with `AlcLab.envelope`.
- Setting value = `slider x (1 + (signal - 1) x reaction / 100)` when the signal depends on live
  music, else `slider x signal`; then clamped to the setting's limits, a non-finite number becoming
  the default; then x `ink.scale` for `length` settings. Choices: `floor(clamp(signal) x count)`.
- `whole` settings are read at the middle of the path. A `counts` setting is rounded, and with a live
  signal takes a new value only when a kick arrives, or when it has moved by a whole step for 120 ms.
- Ids: a point's id is `mix(node seed, parent id, index)`; chance is
  `hash(ink.seed * 31 + node id hash + salt, id)`. Never the order of evaluation.
- Colour: signals entering a colour node's settings, a Layer's Colour and Opacity are rounded to
  `ink.steps` levels, so a layer needs few pieces. A layer gathers marks into one path per
  colour and alpha, first come first. Past 64 pieces a mark joins the nearest colour.
- `ribbon` is one mark when its Layer's colour and opacity are the same all along, else cut into
  `steps` marks that overlap by one point.
- An exception in a node is caught there: the node gives nothing, `failed` holds
  `This node stopped working: <message>`, and the rest draws.

- [ ] **Step 1:** Write `GraphRunCheck` with a fake `Music` and a 90-point S stroke:
  `pressureDrivesWidth` (a ribbon's half-width at u 0.5 is `width x pressure / 2`, within 0.1);
  `vineDraws` (3 layers in order, as many stars as Grow's tips); `sameTwice` (two runs with one seed
  give equal paths; another seed doesn't); `kickOnlyMovesStars` (a kick wired to stamp size:
  `work()` shows Grow not run again); `stillWhenStill` (`changed()` false when music holds still);
  `drawnKeepsValue`; `reactionZero` (live music has no effect at Reaction 0);
  `countsStepOnHits`; `noBadNumbers` (a source giving NaN, 1e30 and -5);
  `trimmed` (spacing 2 on a long stroke stops at 1,500 and is reported);
  `oneNodeFails` (a Maker made to throw: the other layers still draw);
  `pinAll` and `pinNew` (moving a pin changes a finished run only with `affects = all`);
  `pinGone` (a run whose graph has a pin the live brush no longer has keeps drawing).
- [ ] **Step 2:** Run, expected FAIL. **Step 3:** Implement. **Step 4:** Run, expected ok.
- [ ] **Step 5:** Write `GraphSpeedCheck`: the same picture as a list brush (`grow` layer plus two
  ribbon layers) and as nodes, equal segment counts within 5%, one thread, 40 strokes, live kick,
  2 s warm-up then 5 s each, alternating. Print ms per stroke for both and
  `need(nodes <= list * 1.3, ...)`.
- [ ] **Step 6: the gate.** Run three times. Expected: ok each time. If it fails, profile and fix once;
  if it still fails, **stop and bring the numbers to Jacob** before any editor work.
- [ ] **Step 7:** Commit "Node brushes: evaluation, checked for speed".

---

### Task 5: The rest of the nodes

**Files:** Modify `AlcGraphNodes.java`. Test `GraphNodesCheck.java`.

**Interfaces - Consumes:** Task 4's parts. Reuse `AlcLab.modifyPath/at/marks/dot/stamp/mark/arc`,
`AlcPathShape.snap/route/scrawl/across/scope/comb/glitch`, `AlcCopies.Set.transforms()`,
`AlcGrow.plan`, `AlcAreaFill.loop/rows`. Copies move paths, not finished shapes, so later nodes can
build on them. `turn` rotates by `turn x by`, so Beat or a fall into `by` spins it.

- [ ] **Step 1:** Write the check: `everyNodeDraws` (each type wired the shortest way from pen to
  Brush gives at least one piece, or for signals and colours changes one); `everySignalEverySetting`
  (each signal type into each setting: no exception, no non-finite point);
  `everyColourEverySocket`; `tinyStrokes` (0, 1 and 2 points, and 50 points in one place, for every
  type); `pathNodesMatchTheList` (Smooth, Jitter, Wave, Grid, Scrawl, Glitch give the same points as
  `BrushLab`'s own helpers for the same seed value); `areaNeedsALoop` (Points in an area on a path
  that encloses nothing gives no points and no error); `sliceMakesPieces`; `takeOver` (colour pin at
  0, 0.5 and 1); `readBack` (Read colour of Spectrum's hue is its position within 0.01).
- [ ] **Step 2:** Run, expected FAIL. **Step 3:** Implement. **Step 4:** Run with `GraphRunCheck`, expected ok.
- [ ] **Step 5:** Commit "Node brushes: every node of the first set".

---

### Task 6: Drawing with one

**Files:** Modify `BrushLab.java`. Test `GraphStrokeCheck.java` (sandbox, as `KeepCheck` does).

**Interfaces - Consumes:** `AlcGraphRun`, `AlcGraphPins.of(recipe.name)`. **Produces:** in `Stroke`,
`final AlcGraphRun run` (null for a list brush) and an `Ink` whose arrays are the stroke's own.

Joins, each guarded by `s.run != null`:
- `Stroke` constructor: `shapes` has `16 * AlcGraphRun.SLOTS` places. `add`: record `ink.drawn` for
  sources set to As drawn, growing with the other arrays.
- `animate`: call `run.advance`; `moves = run.lives()`; `changed` asks the run. Budget, pacing,
  rotation, `layoutAll` and the parked list are shared.
- `layoutTimed`: `layoutGraph` puts each piece at `layer * SLOTS + k` and clears places not used.
  Shapes go on the canvas in layer order even when a lower layer first draws late: when a new shape
  belongs under ones already there, insert it before the first higher one.
- `mousePressed`: Fill is off for node brushes; the toolbar's Fill, Fill angle, Rows, Gap and Outline
  are greyed out with the tip `Node brushes fill with the Shape and Points in an area nodes`.
- Keep, Hush, Breathe, Wear, ghosts and Flow read their defaults (off) and do nothing.

- [ ] **Step 1:** Write the check: draws while the pen is down and after; Undo removes the whole
  stroke and Redo brings it back moving; Clear leaves nothing running; the brush edited mid-stroke
  (a layer added) leaves that stroke as it was; late lower layer sits underneath; a pin set to All
  strokes redraws finished strokes and one set to New strokes does not; brush renamed, then its pin
  moved: old strokes unchanged and no exception; a quiet room with no live node lays out nothing
  (`AlcPerf` counts); SVG export has paths, no `<image`; a pen that reports pressure late.
- [ ] **Step 2:** Run, expected FAIL. **Step 3:** Implement. **Step 4:** Run with `ListShapesCheck KeepCheck
  HushCheck StrokePressureCheck LabPaceCheck`, expected ok.
- [ ] **Step 5:** Commit "Draw with a node brush".

---

### Task 7: Pins in Properties

**Files:** Create `AlcSubSwatch.java` (an `AlcSubSlider`-sized toolbar piece: label, swatch, opens
Kinseam's colour picker; right-click takes the Primary colour). Modify `BrushLab.java`
(`syncToolbar`, `showPins`, `withPins`). Test `GraphPinsCheck.java`.

- `Pin n` is the pin node whose `pin` is n. Titles stay `Pin 1`..`Pin 8`, so MIDI, presets, Songs and
  Modulation work as they do; the label is the node's name, or what it feeds (`Star size`).
- Signal pin: slider 0..100 is 0..200%; 50 is straight through; the tip says the percent.
- Colour pin: the swatch, and the slider as Take over 0..100% only while something is plugged in.
  Picking a swatch at 0% moves it to 100%.
- Moving one writes to `AlcGraphPins`. For `affects = new` the value is copied into the stroke's
  graph at pen-down instead.
- Choosing another brush and coming back keeps the pins where you left them, so the canvas doesn't
  jump. Pin values set in the Lab and on the toolbar follow each other. Save writes the values.
- Slots: a new pin takes the lowest free number; removing one leaves the others where they are;
  the toolbar shows the first four pins, More pins the rest.

- [ ] **Step 1:** Write the check: each line above, plus a MIDI-style `setValue` on Pin 2 reaching the
  node, a list brush after a node brush showing its own pins again, no swatch left behind.
- [ ] **Step 2:** Run, expected FAIL. **Step 3:** Implement. **Step 4:** Run with `LabWindowCheck
  PresetWiresCheck`, expected ok.
- [ ] **Step 5:** Commit "Pins and colour pins for node brushes".

---

### Task 8: Editing, without a window

**Files:** Create `AlcGraphEdit.java`. Test `GraphEditCheck.java`.

**Interfaces - Produces:**

```java
final class AlcGraphEdit {
    AlcGraphEdit(AlcGraph g, Runnable changed);
    AlcGraph graph(); String said();                      // the last message, for the status line
    AlcGraph.Node add(String type, float x, float y);     // null and said() when refused
    AlcGraph.Node addOnWire(String type, int wire);       // slots in; a pin on a colour wire becomes cpin
    AlcGraph.Node addFrom(String type, String id, String port, boolean fromOutput, float x, float y);
    boolean connect(String from, String out, String to, String in);   // adds in-between nodes, one undo step
    boolean disconnect(int wire); boolean delete(String id);           // delete joins matching ends
    AlcGraph.Node duplicate(String id); void move(String id, float x, float y);
    void set(String id, String key, String value); void rename(String id, String name);
    void order(String mode); void moveLayer(int wire, int by);
    List<AlcNodes.Type> fits(String id, String port, boolean fromOutput);
    void begin(); void end();                              // one undo step around a drag
    boolean undo(); boolean redo();
}
```

- [ ] **Step 1:** Write the check from the mockup's behaviour: slot into a wire; heal on delete and no
  heal when kinds differ; refused connect leaves the old wire; in-between nodes placed halfway and
  undone together; replacing a wire; layer numbering (new layers never knock one out, gaps close,
  replugging moves to the end except By hand); a slider drag is one undo step; 80 steps then the
  oldest goes; redo is lost on a new edit; protected nodes; pins renumber as in Task 7; `fits`
  offers only what `connect` would accept.
- [ ] **Step 2:** Run, expected FAIL. **Step 3:** Implement, every refusal through `AlcGraphRules`.
  **Step 4:** Run, expected ok.
- [ ] **Step 5:** Commit "Node brushes: edits and undo".

---

### Task 9: The canvas

**Files:** Create `AlcNodeSkin.java`, `AlcNodeCanvas.java`. Test `NodeCanvasCheck.java` (mouse and key
events sent to an off-screen canvas, as `BayTabsCheck` does).

**Interfaces - Produces:** `AlcNodeCanvas(AlcGraphEdit e)`; `void fit()`; `Point socketAt(String id,
String port)`; `String hit(Point p)`; `void live(AlcGraphRun r)` (levels, trimmed, failed, cost
shares); `void setSelected(String id)`; `Runnable onSelect`.

- Colours, in `AlcNodeSkin` only, both themes: signal `#E3B341` circle, colour `#A98BE0` drop, path
  `#7FC9C2` square, points `#58B98A` diamond, marks `#D98A5B` triangle, layer white hexagon, pins
  `#F08CB4`. Sockets are 11 px with a 22 px target; text is `AlcTheme` fonts, 11 px or more at 100%.
- Everything the mockup does by mouse: pan, wheel zoom 25% to 200% round the pointer, Fit, move,
  connect either way, sockets that fit grow and others fade, red socket and the reason beside the
  pointer for 5 seconds, let go in space for the search pop-up, double-click for the same.
- Sliders inside nodes work like the Lab's: drag, wheel, double-click to type, right-click a slider
  for its default. Choices open a menu; colours open Kinseam's picker.
- The end node exactly as the mockup: numbered rows, live swatch, what it draws, back and front
  labels, Next layer, order choice, arrows in By hand.
- Right-click menus as the mockup, without Preview and Choose SVG file. MIDI Learn on a pin's slider.
  Protected Delete is greyed with its reason as the tip.
- A trimmed node shows `trimmed at 1,500`; a failed one a red edge and its reason; an unknown one is
  grey, `From a newer Kinseam`; a broken wire is red with its reason as the tip.
- Tab goes through nodes, arrows move by 10 px (Shift 1), Delete, Ctrl+Z, Ctrl+Y or Ctrl+Shift+Z,
  menu key or Shift+F10, F to fit. Keys go to a text box first when one is open, and never reach
  Kinseam's canvas shortcuts while the node canvas has the focus. The accessible name reads the
  selected node, its settings and what feeds them.

- [ ] **Step 1:** Write the check: drag-connect with a refused and an accepted wire; connect at 50%
  and 200% zoom; drop in space opens the pop-up; every node type measures without overlapping text
  (labels inside the node at the largest interface scale); right-click items per target; mouse
  released outside, focus lost and window hidden mid-drag leave the graph as it was; Ctrl+Z on the
  node canvas does not undo a stroke; keyboard-only: add, connect by menu (`Connect to...`), delete.
- [ ] **Step 2:** Run, expected FAIL. **Step 3:** Implement. **Step 4:** Run, expected ok.
- [ ] **Step 5:** Take a screenshot of Night Vine beside the mockup and compare; fix what differs.
- [ ] **Step 6:** Commit "The node canvas".

---

### Task 10: The browser, and the Lab's node view

**Files:** Create `AlcNodeBrowser.java`, `AlcNodeView.java`. Modify `AlcBrushLabWindow.java`,
`AlcBrushList.java`. Test `NodeViewCheck.java`; `LabWindowCheck` and `LabOrderCheck` must still pass.

- Browser: groups in the order Signals, Paths, Points, Marks, Colours, Layer, with the socket shape
  and colour on each heading, then subgroups; roll-ups remembered; search over names and tips; drag
  onto the canvas or a wire; click or Enter adds in the middle. The same list, filtered by
  `AlcGraphEdit.fits`, is the search pop-up.
- View: browser left (200 px), canvas, and at the right the test stroke over Properties (the pins).
  A splitter each side, places remembered. The status line shows `said()`.
- Test stroke: a 320 x 200 panel with its own `AlcGraphRun` on a sample stroke with rising and falling
  pressure; draw on it to replace the stroke; `Sample stroke` brings it back. Not on the canvas, not
  in Undo. It listens to Kinseam's input.
- One Swing timer, 15 a second, running only while the view is showing and the window isn't
  minimised; it skips a tick when `AlcPerf.getMsPerRender()` is over 25.
- Lab window: the list and settings area becomes a card pair, sliders or nodes, chosen by
  `w.graph != null`. The top bar, Save, Duplicate, Rename, Delete, picture and the Weight strip are
  shared. The Variation box is hidden for node brushes. An edit marks the brush changed and calls
  `AlcRecipes.setWorking`, so the next stroke uses it.
- `New...` asks `Sliders` or `Nodes`; Nodes starts with Pen path, Ribbon, Layer, Brush, connected.
- Saving over a brush of the other kind asks: `There is a slider brush called X. Replace it?` (and
  the reverse).
- Brush list: a small three-dot node mark after the name; its family is `Nodes`.

- [ ] **Step 1:** Write the check: each bullet that has a state (card shown for each kind, new brush of
  each kind draws, replace question both ways, dirty and Save, working copy used by the next stroke,
  timer stopped when hidden, search finds `star` under Stamps, drag from the browser to a wire).
- [ ] **Step 2:** Run, expected FAIL. **Step 3:** Implement. **Step 4:** Run with `LabWindowCheck
  LabOrderCheck BrushListCheck AllSettingsCheck WindowLeakCheck`, expected ok.
- [ ] **Step 5:** Commit "Brush Lab: the node view".

---

### Task 11: Cost, and Claude's tools

**Files:** Modify `AlcCostProbe.java`, `AlcControl.java`, `mcp/McpTools.java`. Test `GraphCostCheck.java`.

- Cost: the probe already draws whatever recipe it is given. Add `static List<Part>
  graphCauses(AlcGraphRun run, float drawMs)`: a node's share is its working time plus `drawMs` split
  by the segments its marks drew. The three dearest are named in the Weight strip (`Star size: 41%`);
  every node over 10% shows its share. A heavy brush warns and is never refused.
- `brush_lab`: `get`, `save`, `use`, `picture`, `delete` take node brushes through `AlcRecipe.parse`
  and `write`. `save` answers with one line per broken wire and unknown node:
  `cu.o -> gr.a: A signal is a number, and that socket needs a path. Plug it into any setting instead.`
  `list` adds `(nodes)`. New action `nodes`: the catalogue, one line per node with sockets, settings
  and limits, made from `AlcNodes`. The tool's description gains the file format.
- The wire and unwire actions keep to other brushes' sliders, as now.

- [ ] **Step 1:** Write the check: shares add to 100 within 1; the heaviest node of a stamp-heavy brush
  is Stamps; `nodes` lists every type; `save` with two bad wires names both and still saves.
- [ ] **Step 2:** Run, expected FAIL. **Step 3:** Implement. **Step 4:** Run with `CostProbeCheck
  LabWeightCheck BrushCostsCheck`, expected ok.
- [ ] **Step 5:** Commit "Node brushes: cost and Claude's tools".

---

### Task 12: Four brushes, the live test, and the installer

**Files:** Modify `AlcRecipes.java` (four built-ins). Create `tools/tests/nodes.sh`. Modify
`tools/tests/run-all.sh` (ORDER, after `labedit`), `docs/MANUAL.md` or the manual's Brush Lab page
(a half page: what nodes are, the four brushes, right-click, pins; the full chapter is installer 2),
`docs/KINSEAM_ARCHITECTURE.md` (the new files, one line each).

- Built-ins: `Night Vine`, `Kick Mirror`, `Colour Play`, `Pressure Drives Everything`: the mockup's
  `EX` graphs with this plan's ids. They join the Brush Lab examples in the brush list.
- `list-shapes-v1.txt` covers list brushes only; the check skips graph brushes.

- [ ] **Step 1:** Write `nodes.sh` in the style of `labedit.sh`: start Kinseam, `New... > Nodes` by
  the real mouse, drag in Grow, Stamps and Kick from the browser and connect them, try to plug the
  Layer into the Ribbon and read the reason, save, draw on the canvas and find the colours in a
  screenshot, move Pin 1 and see the finished stroke change, again with Stage Lock on, restart, draw again with the saved
  brush, `brush_lab nodes` and `get`, no `Exception` in the log.
- [ ] **Step 2:** Run it before the built-ins exist where it uses them. Expected: FAIL there.
- [ ] **Step 3:** Add the built-ins and manual text. Run `nodes.sh`, `uiwords`, `brushlab`, `labedit`,
  `pinsvariations`, `brushlist`. Expected: no FAIL lines.
- [ ] **Step 4:** Run every `*Check` and the full suite. Expected: `FINAL CHECKS OK`.
- [ ] **Step 5:** On Tron, from a private folder, not the installed app: 40 Night Vine strokes with a
  test tone, Lab open and closed. Record ms per frame for both and for a list brush. Expected: 60
  frames a second with the Lab closed; the Lab open costs under 2 ms more a frame.
- [ ] **Step 6:** Review the whole branch against the spec's stage 1 and this plan's Review Focus. Fix
  what matters, each with a failing test first.
- [ ] **Step 7:** Commit, push, build installer 2026.12.21.45 and its update zip. Send them. Merge and
  release only when Jacob says so.

## Calls made in this plan, beyond the spec

1. Grow's settings take one value for the whole line, not one per branch: the branch planner works
   that way today.
2. Pins stay where you left them when you switch brushes and come back, so finished strokes don't jump.
3. A Pin slider's middle is 100%, so a MIDI knob at noon means "no change".
4. The toolbar's Fill settings are greyed out for node brushes; filling is done with nodes.
5. Signals going into colours are rounded to the toolbar's Steps.
6. A short manual section ships now; the full chapter comes with previews and My SVG.
