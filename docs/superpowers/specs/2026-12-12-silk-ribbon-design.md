# Silk Ribbon brush - design

Phase 14. Status: draft for Jacob's approval.

## Intent

Kinseam's heart is audio-reactive vector brushes: the brush is the design, the music is the
content, and any music can drive any brush. Jacob wants the feeling of the 1990s Winamp art
generators - wild colour, ornate motion, something people could watch for hours - made by
drawing. The Silk Ribbon is a brush in that spirit: one gesture becomes a ribbon of many
fine strands whose colours flow down each strand with the music. It's an original Kinseam
brush. It takes its silky, many-stranded mood from painting apps like Black Ink, but it
copies nobody's brush.

Sketches agreed in conversation: style "A, Silk band" (many fine translucent strands with a
sheen where they bunch), plus colour travelling along each strand, and per-strand phase.

## Goals

- One stroke makes a ribbon of many fine strands following the gesture, tapered at both ends.
- **Colour flows down each strand** through a chosen palette and moves with the music.
- **Weave** (0-100) sets how colour is shared across strands: 0 = Flowing (neighbouring
  strands have nearly the same colour, so colour moves down the ribbon in waves);
  100 = Woven (every strand has its own colour offset, like woven threads).
- **Phase** (0-100) sets how strands move together: 0 = they sway in step as one smooth
  band; 100 = each strand has its own timing and wavelength, so strands drift apart, cross
  and gather (loose silk threads / hair in a current).
- **Colours come from the Colour Palette window**: the brush's *Colours* list offers
  *Your two colours* (main + second), *Spectrum*, then every named palette. Colour flows
  through all of a palette's colours in order and wraps around.
- **Silence is a moment to reflect**: with no music the ribbons keep moving slowly (gentle
  sway, slow colour drift). They never fade out or leave the screen.
- Pure vector: SVG/PDF export, Freeze, Songs, Scenes, Undo, echo brushes and drawing
  under all work like every other brush.
- Smooth at show frame rates with a canvas full of ribbons.

## Non-goals

- No pixel shading or GPU shader for the sheen (that's a possible later Effects pass).
- Not a self-running visualizer: nothing draws itself; ribbons only move where you drew them.
- No new colour picker inside the brush: palettes are made in the existing Colour Palette window.

## Anti-goals (failure even if it "works")

- Ribbons that wander off, shrink away or fade during silence.
- A full canvas that drops the frame rate during a set.
- A song or scene that comes back with the wrong palette.
- Looking like a flat stripe pattern instead of silk: the sheen across the width and the
  fine translucency must survive at all slider settings.

## Constraints (from the codebase)

- An `AlcShape` has one colour, or one straight-line two-colour `GradientPaint`. It cannot
  carry colour that bends along a curved path.
- Songs record list settings by **index** (`AlcSongs.valueOf` / `setControl`); Scenes
  record them by item **text** (`AlcScenes`). The Colours list changes as palettes are
  added or removed, so an index can point at the wrong palette later.
- Palettes live in Preferences node `org/alchemy/palettes` (name -> "#rrggbb,..." plus
  `~current`). `.kset` sets (`AlcSets.NODES`) don't include palettes yet.
- Moving brushes register with `AlcLive` (Freeze bakes them) and run on the frame clock.
  Moire and Topography show the cost patterns: reuse shapes, update in place, filled thin
  strips are cheaper than stroked lines with round caps.
- Java sources must stay ASCII (ISO-8859-1 build).
- Export: SVG goes through Batik's `SVGGraphics2D` and PDF through iText, and both write a
  shape's `GradientPaint` as a vector gradient. A ribbon becomes hundreds of small gradients,
  so SVG files will be large (expected, not a bug).
- Affects multiply the cost: Mirror/Kaleidoscope copy every piece. Measure a ribbon under
  Kaleidoscope 6 as part of the performance check.

## Approaches considered

1. **Each strand split into short pieces (chosen).** Each piece is a normal shape with a
   small gradient from its start colour to its end colour, so colour flows smoothly along
   the strand and can change every frame. Pure vector. Cost: many shapes (about 40
   strands x 16 pieces = ~640 per ribbon), kept down by reusing shapes and updating them in
   place.
2. One shape per strand with a custom per-pixel Paint: fewer shapes, but slow in Java and
   export loses the colour. Rejected (breaks pure vector).
3. Painting ribbons into an image layer / GPU shader: closest to Black Ink, cheap to draw,
   but no clean export, and Undo/Freeze change meaning. Rejected (against why Kinseam exists).

Jacob chose 1. Colour source options considered: main + second colour only (too limited),
palettes from the Colour Palette window (chosen), colour buttons inside the brush (not saved
by scenes/songs today).

## The brush

Module `modules-2.0/silkRibbon` (Create), display name **Silk Ribbon** *(my call)*.

### Geometry

- The gesture is smoothed and resampled by arc length. Each strand k (u in -1..1 across the
  width) is the spine offset along the normal by `u * halfWidth(s) + sway_k(s, t)`.
- halfWidth: Width slider x pen pressure x taper at both ends (sin^0.55, as sketched) x a
  slow breathing term (bass).
- **Phase** blends each strand's sway from shared (phase offset follows u, one wavelength) to
  individual (own random phase, own wavelength, slightly larger amplitude, plus a slow wide
  drift so strands cross). Random values are seeded per stroke, so a song replay looks the same.
- Strands are thin (about 1-1.5 px, no thickness slider *(my call)*) and translucent. Strand
  brightness follows a sheen across the width (bright band slightly off centre, as sketched).

### Colour

- Palette = list of colours. Colour at (strand k, position s, time t) =
  `palette(offset_k + s * bandsAlong - flow(t))`, smoothstep-blended between neighbours,
  wrapping around.
- **Weave** blends offset_k from `u * 0.35` (+ tiny jitter) to a per-strand random value.
- *Your two colours* = palette [main, second]; *Spectrum* = hue wheel.
- If the selected palette is deleted, fall back to *Your two colours*.

### Music (my proposal; Jacob agreed in principle)

| Source | Effect | Slider |
|---|---|---|
| Kick | colour flow surges then eases back; ribbon swells slightly | Kick |
| Bass | slow width breathing | Bass |
| Hats | sparkle: a few strands flare brighter for a moment | Sparkle |
| Change (busy music) | strands loosen (adds to Phase), settle when it calms | (fixed amount, my call) |
| Silence | sway and colour drift continue at about 6% speed; nothing fades | - |

Flow slider sets the base colour speed.

### Controls *(my call on names and ranges)*

Strands (10-80, default 40), Width (10-200, 60), Phase (0-100, 30), Weave (0-100, 0),
Colours (list), Flow (0-100, 40), Kick (0-100, 60), Bass (0-100, 50), Sparkle (0-100, 40).

### Saving and recall

- Sliders save everywhere already (presets, scenes, songs, MIDI, modulation).
- **Colours list by name** *(my call)*: Songs will record list settings by item text and
  read both the old index form and the new text form, so old songs still play and new songs
  keep the right palette. This touches every brush's lists, so it must stay backwards
  compatible.
- The Colours list rebuilds when palettes change (the Palette window notifies), keeping the
  current choice by name.
- **Palettes join `.kset` sets** *(my call)*: add the `palettes` node to `AlcSets.NODES`,
  so a set carries the palettes its scenes and songs use.

## Performance

- Budget: about 9 ms a frame with 8 default ribbons on screen (Moire's level), measured
  with `performance` at render scale 1.
- Shapes are created once per ribbon and updated in place; piece count per strand is set
  by arc length (about one piece per 25-40 px, capped).
- The newest 6-8 ribbons are fully alive. Older ribbons keep moving with fewer strands
  updated per frame (or at a lower rate). Exact numbers after measuring, left to the builder.
- Freeze bakes ribbons to static shapes (no further cost).

## Left to the builder

- Exact smoothing, resampling and piece lengths; whether pieces are stroked lines with butt
  caps or filled thin strips (measure both).
- How older ribbons are throttled.
- The preview thumbnail/animation (`tools/PreviewGen.java`) and the brush icon.
- How the Palette window notifies the brush (listener or polling the Preferences node).

## Testing

- Draw 1, 4, 8, 12 ribbons; check frame times and screenshots at Phase 0/100, Weave 0/100.
- Palette: create, select, rename/delete while selected (fallback), recall via scene,
  record in a song and play back after adding another palette (still the right one).
- Old songs with list settings still play (index form).
- Freeze, Undo/Redo, SVG export shows gradients, echo brush gesture undoes as one step.
- Audio parts (kick surge, bass breathing, sparkle, Change) need real music on the show PC.
