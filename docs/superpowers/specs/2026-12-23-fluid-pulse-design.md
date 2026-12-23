# Fluid Pulse: shapes that breathe the canvas fluid on the beat

Approved in chat 2026-12-23 ("yes that sounds right, run with it").

## Intent

Jacob loves the canvas fluid and wants more ways for objects to move ink with the music. A stroke
can be a **speaker in the fluid**: on the beat it breathes out and shoves the fluid (and the ink
floating in it) away, then the push eases off with friction; or it breathes in and draws the ink
towards itself, faster the closer the ink is. It is a new way to show audio reactivity.

This is part 1 of 2. Part 2, **Driftwood** (rigid shapes that float with the fluid, never bend,
are barriers the ink bounces off, and bump into each other), is a later, separate design.

## Goals

- Every Brush Lab layer type gets two settings:
  - **Pulse**, -100..100, default 0. Positive: the stroke is a source (fluid flows out of it).
    Negative: a sink (fluid flows in). 0: nothing (no cost).
  - **Reach**, 0..800 px, default 0. How far the wave travels: the fluid breathed out at the
    stroke is taken back in evenly over a ring at Reach px from it, so the wave stays local.
    0 means the whole canvas (taken back evenly everywhere open).
- The beat and the friction ease-off come from wires the artist already knows: Pulse wired Live
  to the Kick (or any source) with decay. The fluid's Thickness sets how far the wave coasts.
- Closer = faster comes from the physics: a source's outflow speed falls off with distance.
- It works through the pressure solve (a source/sink term), not by shoving ink directly, so the
  wave swirls and splashes around walls.
- Only ink floating in the canvas fluid moves (Flow source: Canvas fluid, still flowing). The
  pulsing stroke's own drawing never changes.
- Brush Cost names the pulse with its cost; Lab shows the settings with tooltips; MCP texts.
- Built-in examples made only from Lab options: **Kick Speaker** (Pulse +70 wired Live to the
  Kick, decay 250), **Black Hole** (Pulse -60 wired Live to the Bass), and **Drift Ink** (Canvas
  fluid ink that never stops flowing, Walls: Shapes and edge), so there is ink for them to move:
  ink in the fluid otherwise stops after its Flow time.
- Manual and project notes.

## Non-goals

- Driftwood / moving rigid bodies (part 2).
- Pushing ink that isn't in the canvas fluid.
- Any change to saved pictures or SVG export (the pulse only moves the fluid).

## Anti-goals

- A pulse that changes the drawn object.
- A closed canvas filling up or draining (net flow must balance, or the solve fails).
- Cost when nothing pulses.

## Approaches

1. **Source/sink in the pressure solve (picked).** Each pulsing stroke adds a target divergence
   in cells round its shape, balanced by an equal sink at Reach (or everywhere). True fluid motion,
   closer = faster for free, walls respected. Costs one small pass over the grid.
2. Push the floating ink strokes radially. Cheaper but nothing swirls; looks like a filter, not water.
3. Force field (add velocity outward). The solve removes the diverging part, so most of the push
   vanishes; what's left is weak and odd.

## Decisions

- **The object owns the pulse** (a layer setting on the stroke drawn), so any stroke can be a
  speaker, and Driftwood later is another object setting.
- Strength: Pulse 100 is an outflow of about 400 px/s at the stroke's edge (before Thickness).
- Source cells: open cells within one cell of the stroke's shapes (inside it too when it isn't a
  wall); a wall cell carries nothing. Each stroke's source map sums to zero with its sink, so
  every closed region stays balanced.
- A stroke with Pulse wired or non-zero stays animated (in Brush Lab's live set) so its pulse is
  read each frame; the fluid wakes when a pulse is non-zero and there is ink to move.
- The Pulse value is read per stroke per frame with its wires (s.value("Ln.pulse", ...)).

## Left to the builder

The source map's rasterising, the exact scaling into Stam's divergence units (pinned by a test:
outflow near a Pulse 100 stroke about 400 px/s), test names, where the code lives.
