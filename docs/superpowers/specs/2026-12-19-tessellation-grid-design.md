# Tessellation: a shared grid, strokes that fill in, and eight more tilings

## Why

Jacob loves the Tessellation brush but each stroke starts its own grid where the pen lands, so
two strokes meet out of line and the pattern breaks. He wants strokes of the same size to land
in the same places and merge into one mosaic, and more tile shapes to play with.

## What the person gets

- **Grid** (toggle on the Tessellation toolbar, on by default, MIDI-learnable, kept in presets
  and Scenes like the other controls). On: every stroke uses one grid fixed to the canvas middle,
  so strokes with the same Tiles, Size and Angle land on the same cells. Off: today's behaviour,
  each stroke's grid starts at the pen.
- **Fill in** (with Grid on): a cell that already holds a tile from an earlier stroke still on
  the canvas keeps it; the new stroke only lays tiles in empty cells. Where the new band covers
  an old tile that sat near the old band's edge (drawn smaller), the old tile settles in to the
  size the new band would give it, so a merged area has no small tiles in its middle. A stroke
  that is undone or cleared frees its cells for later strokes (not refilled by itself).
- **Eight new tilings** in the Tiles list, after the four there today (old presets keep theirs):
  Bricks, Basketweave, Herringbone, Octagons & Squares, Hexagons & Triangles, Squares &
  Triangles, Cairo, Kites. Size sets the repeat (about one cell across).
- In the mixed tilings (Octagons & Squares, Hexagons & Triangles, Squares & Triangles) each shape
  kind takes its own place in the palette, so the two kinds read as different colours; the
  single-shape tilings with several orientations (Basketweave, Herringbone, Cairo, Kites) shift
  slightly by orientation. Mix, Flow, Flip, Swell and Sparkle work on every tiling as today.

## Approaches

1. **Shared origin + fill-in across live strokes (chosen).** Each stroke still owns its tiles
   (Undo, Clear, animation unchanged); only the grid origin and a check against other live
   strokes' cells change. Small, keeps every existing behaviour.
2. One canvas-wide tile map owned by the brush. Cleaner merging, but tiles would no longer
   belong to a stroke, which breaks per-stroke Undo and the per-stroke kick waves.
3. Stack (new tile on top of old). Rejected by Jacob in favour of fill-in: flicker under
   animation and doubled shapes.

## Constraints

- Only straight-sided convex tiles (the brush's maths assumes convex); stars, crosses and fish
  scales are out.
- Java sources ASCII. Tiles list indices 0-3 unchanged.
- Grid signature for merging: same tiling, size, angle and origin.

## Left to the builder

The exact proportions of each tiling (brick 2:1; octagon width = Size; snub-square and Cairo
cells = Size; Cairo as the dual of the snub-square tiling), the palette offset per shape kind,
and widening the tile key for up to six tiles per cell.
