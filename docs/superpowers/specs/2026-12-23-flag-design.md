# Flag: a stroke pinned at one end, waving in the flow

Approved in chat 2026-12-23 (option C: its own wind and the canvas fluid together).

## Intent
"Pin a brush stroke on one end and the remaining follows the flow, like a flag waving in the wind."
For stream visuals: marks that stay put on the canvas but keep moving with the music.

## What the artist gets
- Brush Lab Source "Flag". The stroke keeps its length and bends along it; the pinned end never moves.
- Pin: Start (default), End, Both (held at both ends: swings between them like a rope or banner).
- Wind (px/s, wireable: Bass -> Wind snaps it out on every kick), Wind angle (0 = along the drawn
  line away from the pin; +-180), Flutter (the quick ripple running down it), Stiffness (silk 0 ..
  sail 100), Droop (how much it hangs when the wind drops), Weight (reused from Driftwood).
- The canvas fluid adds on top: a stir with the pen, a Pulse beat or a passing Driftwood log slaps it.
- Flow time / Ease out as now: the wind eases out, then it hangs and settles. Never: it waves all set.
- Ink as now (width, colours, gradient, shading, all layer types) laid along the moving line; Follow per layer.
- Canvas edge keeps it on the canvas. Brush Cost readings for the flag.
- Examples made only from these settings: Banner (wide, stiff, Start) and Streamer (thin, silky, lots of flutter).

## Decisions
- Physics: a chain of nodes about 6 px apart along the stroke (position-based: Verlet with fixed
  segment lengths, and a bending link to the node after next whose pull is Stiffness). Each node is
  dragged toward the air's velocity (wind + flutter + the canvas fluid at the node); Weight slows
  that pull; Droop is a downward pull. Pinned nodes stay where they were drawn.
- Stroke points follow the chain by where they sit along it; the flow's per-point offsets carry it
  to the ink layout (the path Turbulence and Fluid already use), so drawing code is unchanged.
- Flutter: a wave travelling from the pin to the free end, across the wind, plus a little noise, so
  no two flags flutter in step (stroke seed).
- One way: the fluid moves the flag; the flag doesn't push the water (v1).
- Wires: Wind, Wind angle, Flutter, Stiffness, Droop and Weight are read every step, so Live wires work.
- A flag is a fluid source (the canvas fluid runs while flags wave).

## Non-goals / anti-goals
- Not cloth (2D sheets); not tearing; it never stretches into a thread and never drifts away.
- Shape walls: not in v1 (canvas edge only) - the chain would need wall contact along its length.

## Approaches
A: only the canvas fluid (hangs still in calm water). B: its own wind only. C: both (picked).
Physics: per-point advection like Fluid (stretches: wrong); rigid like Driftwood (doesn't bend:
wrong); a pinned chain (picked).

## Left to the builder
Exact constants, node spacing, iteration count, test layout.
