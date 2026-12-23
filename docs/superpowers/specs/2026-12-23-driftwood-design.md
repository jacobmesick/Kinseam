# Driftwood: solid strokes that float on the canvas fluid

Approved in chat 2026-12-23 ("yes go with real outlines, run with it"). Part 2 of 2 after Fluid Pulse.

## Intent

A stroke that floats like driftwood: the canvas fluid's current carries it and turns it, it never
bends or changes shape, ink and fluid flow round it and bounce off it, and pieces bump into each
other on their real outlines. It can pulse too (Pulse from part 1 works on it).

## Goals

- **Flow source: Driftwood** (beside Turbulence, Whirlpool, Rise, Canvas fluid). The stroke floats
  in the shared canvas fluid as one rigid piece: position and angle only.
- Settings (Flow section, shown for Driftwood): **Weight** 0..100 (default 40: light follows the
  current at once, heavy lags and coasts), **Spin** 0..100 (default 50: how much the swirls turn it).
  Reused: **Bounce** (off other pieces, walls, the edge), **Walls** (Canvas edge / Shapes / both: what
  else it bounces off; other driftwood always), **Flow time / Ease out** (Never floats forever; when
  it stops it is a still wall), **Push** (how hard it shoves the water), Curl, Thickness, Stir.
- Bumping on **real outlines**: each piece's outline is lined with small circles (particles);
  pieces collide where they touch, curvy and hollow ones included.
- Every floating piece is a moving wall in the fluid: water flows round it and is shoved by it.
- Motion: driftwood is carried like any flowing stroke (worked out where it is drawn).
- No current (the fluid asleep): it coasts to a stop.
- It drifts for good: saved pictures and SVG show it where it is.
- Brush Cost names it; built-in examples; manual; tests.

## Non-goals

Bending or breaking pieces; buoyancy/gravity; pieces bumping ink strokes as bodies (ink meets them
through the fluid and the walls).

## Approaches

A. Particles along the outline (picked by Jacob): real contact shapes, concave included.
B. Convex hull: cheaper, wrong-looking contacts on curvy strokes.

## Decisions

- Driftwood is a Flow source, so the whole stroke floats; a layer's Follow still says how much of it
  goes along (as for any flow). (The chat said "a Float box on each layer"; one stroke = one solid
  piece is simpler and is what a solid means.)
- Particle radius r = clamp(0.4 cell, 3, 6) px, spaced r along the outline; mass = particle count,
  inertia = sum of r^2 about the centre.
- Coupling: the fluid is sampled just outside the outline (a piece is a wall, so the water inside it
  moves with it); target velocity = mean of the samples, target turn = Spin x mean swirl round the
  centre; the piece eases towards them with time constant tau = 0.08 + 2 (Weight/100)^1.5 s.
- Contacts: per pair of pieces (and piece vs walls / edge) the deepest overlapping particle pair gives
  one impulse (restitution Bounce/100) plus a split positional correction, 3 passes a step.
- A separate still-wall map (shapes that aren't floating) is what pieces bounce off; the fluid's map
  has the floating pieces in it too, and while any piece floats the fluid always has walls.
- Speed cap 1500 px/s.

## Left to the builder

Class layout, test names, the spatial hash, exact Brush Cost wording within the rules above.
