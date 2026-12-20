# Brush Lab: solid shapes and grain textures - design

## Intent

Jacob wants what the Shapes brush does (the stroke's own outline filled solid) inside Brush Lab
recipes, with its options, so solid shapes can be mixed with other layers, wired to music and
saved. And he wants marks to carry small repeating greyscale textures (like Texture Fill) to give
grain without heavy memory. Grain stays pinned to the canvas (chosen over following each mark:
cheaper, simpler in SVG, reads like ink on one sheet of paper).

## Approaches

Shapes: (1, chosen) a new layer type `shape` in the recipe model; (2) a separate Shapes-like brush
(no layers, no wires); (3) toolbar-only fill mode (already exists as Loop; not saved, no outline).
Textures: (1, chosen) one tinted repeating tile per layer colour, drawn as the shape's paint,
pinned to the canvas; (2) a texture per mark following the stroke (much more memory and frame time).

## Design

**Shape layer** (`layer = shape`): the stroke's path (after smooth/jitter/wave) closed straight
and filled (non-zero, like the Shapes brush). `L1.style`: fill / outline / both / sketch (outline
while drawing, fill when the pen lifts - the Shapes brush's Outline mode). Settings: Width (the
outline's width, scaled by Size), Tint, Opacity. Colours as a ribbon: flat rules flat; along /
across a gradient from the stroke's start to its end (across: at right angles); 3+ colours Steps
bands. Shape modes (Freehand, Click Polygon, Straighten, Curve, Circle, Ellipse, Arc) already
feed every brush, Brush Lab included. Music moves it through wires as any layer. In Fill Loop/Tap
the shape layer paints the region (like a ribbon) and its outline styles outline the region.

**Recipe Fill**: `fill = off | loop | tap` saved in a recipe overrides the toolbar Fill; absent =
the toolbar decides. Set in the Lab window's Path page.

**Grain** (any layer): `L1.texture = <file>` from `textures/grain` (six starter grains: paper,
canvas, charcoal, bristle, sponge, speckle, generated procedurally) or `textures/fill` (Texture
Fill's pictures, as `fill/<file>`). `L1.grain` (Grain size, 10-400 %, 256 px at 100) and
`L1.strength` (0-100: 0 none, 100 dark parts fully clear). Light parts show the colour, dark let
the background through. A layer with grain draws along/across as Steps bands (one tinted tile per
colour), lines with along take the first colour. Tiles are cached (colours and opacity rounded,
at most ~100 tiles), so Live wires don't make a tile per frame. Add texture... (Lab window) copies
pictures into `textures/grain`. SVG/PDF: the shape stays a vector outline filled with the tile as
a pattern (one embedded picture per tile used).

**Built-ins**: Solid Shape (a filled shape, your colour) and Charcoal Shape (a shape with
charcoal grain, colour along).

## Non-goals / limits

Grain following marks; grain in saved session files (the texture is not saved with a session:
reopened strokes draw plain colour); gradient under grain other than bands.

## Left to the builder

Tile size, cache size, grain generation, slider defaults, Lab window layout.
