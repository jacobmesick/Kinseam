# Tessellation brush (phase 15)

Jacob asked for the next phases to be built without him ("do as many as you can"), so the
calls below are mine; they follow the roadmap's brush families (Geometric: Tessellation)
and the habits of the last brushes (Silk Ribbon, Moire).

## What it is

The stroke lays down a band of tiles from a regular tiling - **Triangles, Squares,
Hexagons or Diamonds** (rhombille: each hexagon split into three rhombi, the "tumbling
blocks" illusion). Tiles appear as the pen passes, only where their centre is within half
the band width of the stroke; tiles near the band's edge are smaller, so the edge is soft
and crystalline rather than a hard line.

Every tile is its own filled convex polygon with one colour: cheap on the CPU path and the
kind of shape the GPU path batches.

## Colour

Colours list as in Silk Ribbon: Your two colours, Spectrum, or any palette from the
Colour Palette window (`AlcPalettes`). **Mix** sets how colour is laid out: 0 = bands
that flow along the stroke, 100 = a random mosaic. **Flow** moves the colours along.

## Music

- **Kick: Flip.** A wave runs along the stroke from its start; each tile it passes turns
  over like a card (250 ms) and shows its other face (the palette colour half a cycle on).
- **Bass: Swell.** Tiles grow into the gaps.
- **Hats: Sparkle.** A few tiles flash towards white.
- **Change** (flux) nudges the colour flow forward.
- **Silence** slows everything to a gentle ripple (6% speed, as Silk Ribbon); nothing
  disappears.

## Controls

Colours, Tiles (shape), Size (8-80 px), Width (20-300 px), Angle (0-180, grid rotation),
Gap, Mix, Flow, Flip, Swell, Sparkle.

## Behaviour

- Tiles live with the stroke: undo, redo (back moving), freeze (stays still), clear.
- Each stroke keeps the palette, shape, size and angle it was drawn with; Gap, Mix, Flow
  and the music act live on all strokes.
- A long stroke caps its tile count (1500) by skipping no tiles but refusing new ones
  past the cap.
- Budget: 8 typical strokes at about 9 ms a frame on the CPU path at render scale 1.

## Testing

`TessMathCheck` (headless): tilings cover the plane without gaps (areas add up),
distance to a polyline, tile keys unique. In-app MCP script: draw each tile shape,
controls, tap and long stroke, undo/redo/freeze/clear, SVG export, frame budget with 1, 4,
8 and 12 strokes, music reactions with the demo drum loop (`-Dalchemy.audioDemo=true`):
flips happen on kicks, and silence keeps it moving.
