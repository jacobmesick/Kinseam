# Wide fill brushes (Brush Lab) - design

## Intent

Jacob plays Kinseam live as a painting instrument, not a clip launcher: he needs brushes that
cover an area quickly with colour and form, and whose edges stay still once painted. He showed
four Black Ink brushes as examples (one stroke each): Hay (long thin bars, random turn, colours
picked at random from a green gradient, ~70% opacity), Follow Bubbles (small ovals, colour dark
to pale along the stroke, scattering wider as the stroke goes on), Crepe curve (a thick band
built of square segments, colour through a four-colour gradient along the stroke, stepped
edges), Wet ink (soft blobs with noisy edges, pressure sets size and strength).

He chose painting wide first (big sizes, a few sweeps cover the screen). He also draws outlines
and fills them; that comes later and will reuse these marks.

## Goals

- Brush Lab can make all four kinds of mark, as vector shapes.
- Five new built-in recipes, all still once drawn (no Live wires): Straw, Shoal, Crepe, Wet Ink,
  Broad Fill (a plain wide band, the "fill without movement at the edges").
- Saved recipes from before read and write exactly as before.

## Non-goals

- Raster painting, soft airbrush blur (Kinseam stays vector/SVG).
- Outline-then-fill (next piece of work).
- Copying Black Ink's brushes, names or look: these are Brush Lab recipes in the same spirit.

## Approaches

1. **Extend Brush Lab (chosen).** Add the missing pieces as recipe settings; ship recipes.
   Everything is then editable live in the Lab, works with MIDI, presets, Songs.
2. One new brush module per example: quicker to tune each, but four more brushes to maintain,
   not editable in the Lab, and the pieces (gradients, stretch) can't be mixed.
3. A single "Fill" module with its own controls: same problem as 2, smaller.

## Design

New per-layer settings (written to a recipe file only when not at their default, so older
recipes are unchanged):

- **Gradient** (`Ln.gradient = <palette name>`): the colours the colour rule runs through. Empty
  (default): your first and second colour, as now. A palette name: that palette's colours from
  the Colour Palette window, in order (missing palette: your two colours). Used by the rules
  along, across, tint and the new **random**.
- **random** colour rule: each mark a random place on the gradient (a ribbon or lines: one random
  place per stroke).
- Ribbon/lines with rule along and a gradient of 3+ colours: drawn as 8 bands along the stroke
  (two colours keep today's smooth fade).
- **Stretch** (dots and stamps, 0.2..6, default 1): a mark's length along the stroke is
  size x stretch; its width stays size. Dots become ovals.
- **Rough** (dots and stamps, 0..100, default 0): a ragged outline, different for every mark
  (sum of three sine wobbles round the mark, random phases: seamless).
- **Scatter** range up to 300 px (was 60). Scatter growing along the stroke is a wire
  (Along) that already exists.

Built-ins (your two colours, so the colour pickers stay in charge live; pick a palette in the
Lab for more):

- Straw: bar stamps, stretch 0.4, spin 360, random colour, scatter, opacity ~185.
- Shoal: circle stamps, stretch 1.8, spin 360, colour along, scatter wired to Along (grows).
- Crepe: square stamps along the path (no spin), close spacing, colour along, size jitter
  (Random) for stepped edges.
- Wet Ink: rough circle stamps, size and opacity wired to pressure, plus a faint scattered dot
  halo layer.
- Broad Fill: ribbon width 70, smoothed, light taper, width wired to pressure.

## Left to the builder

Exact numbers in the recipes (tuned by eye); how Rough flattens stamp outlines; the Lab's
Gradient list ("your two colours" + palette names).
