# Cells and tiles: cells and contours as Brush Lab layers

Third of the six families rebuilt as Brush Lab options (after Over time and Grow). Jacob asked for
every family in one installer and for the work to run without him, so these calls are mine,
written down for him to read and change.

## Which brushes, and how they map

- **Voronoi Shatter**, **Voronoi Weave**, **Tessellation**: each cuts the stroke's band (or the
  loop it closes) into polygons and moves them with the music. One layer type, **cells**.
- **Harmonic Lattice**: points joined by strings along a tiling's edges, the strings vibrating.
  The same layer type, with the style *strings*.
- **Moire** and **Topography**: lines traced from a field over the band. A second layer type,
  **contours**, built after cells (its own design notes go at the end of this doc when it is).
- **Texture Fill**: already a Brush Lab option (a layer's Texture can be a Texture Fill picture),
  so nothing new; its hit bounce goes to the Emitters family's look at hits.

## cells: what the artist sees

A layer type **Cells**. The stroke's region is a band **Band** px wide along it, or, with the
brush's own Fill (or the toolbar's) on a loop, the region the loop closes.

- **Pattern** (choice): *voronoi* (random cells, like shards or a microscope) or one of the
  regular tilings: *triangles, squares, hexagons, diamonds, bricks, basketweave, herringbone,
  octagons, trihex, snub, cairo, kites*.
- **Style** (choice): *fill* (solid cells), *mesh* (only their edges, Width wide), *strings*
  (the edges as strings that vibrate in standing waves, with a dot at each point).
- **Size**: cell size, px (6..150). **Band**: band width for a line, px (10..500). **Gap**: space
  between cells, px (0..20). **Angle**: turns the tiling (0..180). **Focus** (voronoi): smaller
  cells towards the middle (0..100). **Vary**: shade variation between cells (0..100).
- **Width**: the mesh's and strings' line width.
- Motion with the music (each 0..100, 0 off):
  - **Burst**: a kick throws the cells out from the middle, spinning; **Return**: how fast they
    spring back (1..100). (No separate Spin: the burst turns them, the outer ones most.)
  - **Flip**: a kick sends a wave along the stroke that turns cells over like cards.
  - **Swell**: the bass grows the cells into the gaps.
  - **Sparkle**: hi-hats flash a few cells bright.
  - **Wobble**: the cells' points drift with the music (voronoi seeds move and the cells are cut
    again; tilings' corners sway). Strings: how far the strings swing; the note picks the
    harmonic, as Harmonic Lattice does.
- The colour rules as on every layer: *along* runs the gradient along the stroke by each cell's
  place, *across* alternates cells, *random* gives each cell a place on the gradient, a palette
  gives each a palette colour (Pick order or random), *spectrum*, *tint*, the solid ones.

## How it is built

- Core: `AlcTessMath` (Tessellation's tiling maths moved into core, as Erode's was, the
  Tessellation brush using it from there) and `AlcCells`, which plans the cells for a region
  (polygons with a centre, a place along the stroke, a direction from the middle, a weight and a
  random shade), and moves them for a frame (burst, flip, swell, wobble). Voronoi uses
  `AlcVoronoi`, already in core. Strings use the standing-wave maths reimplemented in AlcCells.
- Brush Lab: the plan is made when the pen lifts and while drawing (only the drawn part); it is
  made again only if Size, Band, Gap, Angle, Focus, Pattern or the region change. The shapes:
  one filled shape per colour step (each cell a closed polygon in it), one for the sparkle, so the
  SVG is a few clean paths; with movement they are rebuilt each frame from the plan, cheaply.
- Burst, flip, sparkle and wobble keep the stroke moving while the music plays; Brush Cost says so.
- At most 3000 cells a stroke; Brush Cost says when the band is cut that fine.

## Calls made while building

- Keys: Size is the layers' shared `size`; Band is `band`; Gap is `seam` (the lines' `gap` can't
  go below 1, cells want 0); Style is `cellstyle`, shown as **Cells as** (Style is the shape
  layer's); Return is `back`. Focus shows only for voronoi, Angle only for tilings, Width only for
  mesh and strings.
- Tilings keep whole tiles whose middle is in the region (crisp edges like real tiles); voronoi
  cells over the edge are cut to it (shards). Gap pulls each tile's corners towards its middle.
- Wobble sways each cell's corners (voronoi too: cutting the cells again every frame costs too
  much for what it shows). Strings: each shared edge is one string, its swing set by where it is,
  so neighbours agree; harmonic 1 to 3 from the note (or the brightness), smaller swings for more
  humps.
- Return: the burst eases back at 1 + 6 x Return a second (Return 40 is about a fifth of a second
  to half way, so it shows between kicks at 128 BPM).
- Flip: the wave runs the stroke's length in about 0.7 s; a cell turns while the head is within
  0.15 of the stroke past it. Sparkle: a sixth of the cells at most, 0.3 s, three quarters to white.
- Like grow layers, cells don't follow Flow (Follow isn't offered); with a loop Fill the fill's set
  draws them.
- Mesh is drawn as lines Width wide (stroked shapes), so the SVG has strokes, not fills.
- Every grow and cells layer now keeps its extra shape (the glow, the sparkle) from the stroke's
  first layout, empty until it lights, so it is in the stroke's undo step (it used to be made at
  the first kick after the pen lifted, outside it). And a grow layer with a loop Fill grows from
  the loop: it fell through to the dots and stamps code before.

## Examples (made only from these options)

Shatter Pane (voronoi, Burst, a loop fill), Cell Weave (voronoi mesh, Wobble), Mosaic Ribbon
(hexagons, palette random, Flip), Tile Run (cairo, along, Swell and Sparkle), String Lattice
(triangles, strings, Gap 0). The contours layer (Moire, Topography) is the next part of this
family.

## Tests

CellsCheck: each pattern fills a band (cells inside it, about Band wide, sizes about Size), gap
shrinks cells, Focus makes middle cells smaller, a plan is the same for a seed, burst moves cells
outward and returns, flip turns cells and returns, the recipe keys round-trip, the cap.
cells_lab.sh in the app: a cells stroke makes cells in the SVG, undo takes them in one step, a
Burst stroke moves on a kick and comes back, a loop fills with cells.
