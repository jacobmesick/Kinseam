# Motion: Tunnel style, and animated strokes that move with Motion

Date: 2026-12-19. Approved in conversation ("yes, build it that way").

## Intent

Jacob plays Kinseam live in DJ sets. Two asks:

1. **Tunnel**: a simulated zoom with a "flying through a tunnel" feel. Strokes come
   out of a vanishing point, speed up as they near the edge, and are deleted once they
   leave the page. With Zoom below zero they shrink back into the vanishing point and
   are deleted when they reach nothing.
2. **No freeze-then-move**: today a stroke that a brush is still animating (Pulse
   Shapes, Glitter and the like) stays where it was drawn while everything else
   zooms. It only joins in once its animation ends. Animated strokes should travel
   with Motion while they keep animating, in every style.

## Goals

- A fifth Motion style, **Tunnel**, plus a **Fog** slider (0-100, default 40): strokes
  near the vanishing point are dim and brighten as they come out.
- Tunnel deletes a stroke as soon as it is fully off the canvas. Zoom below zero
  shrinks strokes into the vanishing point, fades them, and deletes them at nothing.
- Tunnel works with Spin, Drift, Music, Kick push, Breathe, Centre, MIDI/Modulation
  (sliders are already modulatable by name), Scenes and the MCP `motion` tool.
- Animated strokes move with Motion in all five styles while still animating.
- What is saved or exported (SVG, PDF, PNG, undo snapshots, .kcanvas) matches the screen.

## Non-goals

- No real 3D or depth per stroke. Depth is implied by distance from the vanishing point.
- Fog only acts in Tunnel. The other styles look as they do today.
- No change to how brushes animate.

## Anti-goals

- Animated strokes must not jump back to where they were drawn.
- No visible slowdown at the 100-150 strokes Jacob plays with now.
- Opening an old scene or set must not break.

## Constraints

- Java sources are ASCII and ISO-8859-1.
- Both renderers must agree: the CPU path (AlcCanvas, AlcParallel, AlcDotSprites,
  AlcOutline) and the GPU path (AlcGpu).
- Brushes rebuild an animated stroke's path every frame from their own stored points
  (for example PulseDots `updateStroke` calls `setPath(new GeneralPath(...))` and `setDots`).
  Anything Motion writes into that path is lost on the brush's next frame.
- Brushes already drop strokes that leave the canvas (AlcStrokeRecorder's identity set,
  used to notice Undo and Clear). Deleting a stroke therefore stops its animation.

## Approaches considered

1. **Draw-time carry, like Mirror (chosen).** Each stroke can hold a `carry` transform:
   how far Motion has moved it while a brush animated it. The brush keeps writing in
   its own coordinates, and every renderer draws `carry(path)`. Mirror copies are drawn
   already in the same places, so the plumbing is known. Once a stroke has stopped
   animating for a short while, the carry is baked into its path and the stroke is an
   ordinary moved stroke again (erasers and hit tests see the real place).
   Cost: touches every renderer, plus bounds and snapshots.
2. **Rewrite brush output in `setPath`.** Motion's carry is applied to the new path the
   moment a brush hands it over. One place to change, but brushes that read their path
   back, change it in place, or hand over shared dot arrays would be corrupted, and dot
   arrays belong to the brush. Rejected as fragile across 38 brushes.
3. **Leave live strokes alone (today).** Nothing to build. It is the behaviour Jacob asked to fix.

## Design

### Tunnel motion (AlcMotionMath, pure and testable)

- `TUNNEL = 4`, added to `STYLES` with the tip "Strokes fly out of the centre and speed
  up as they come at you; off the page they are gone. Zoom below zero pulls them back in".
- Per-stroke move: scale about the centre by `k = factor ^ (1 + 2 * d / R)` with Spin
  around the centre and Drift added. `d` is the distance from the stroke's middle to
  the centre, and `R` is half the canvas diagonal. Strokes near the centre creep;
  strokes near the edge move three times as fast (in log terms), which reads as
  perspective. Below zero, the same rule shrinks them towards the centre.
- `fog(int fog, Point2D c, Rectangle2D b, Rectangle2D view)` gives a fade in 0..1:
  `near = max(d, half the stroke's diagonal) / R`, then
  `fade = 1 - fog/100 * (1 - smoothstep(0, 0.6, near))`.
- The settings line gains an eleventh field, fog:
  `on;style;spin;zoom;driftX;driftY;music;kick;breathe;centre;fog`. A ten-field line
  still parses, with fog 40.

### Carry (AlcShape)

- `transient AffineTransform carry` (null = none) and `transient float fade = 1`.
- `setCarry(AffineTransform)` and `setFade(float)` bump `changes`.
- `drawPath()`: the path when there is no carry, otherwise `carry(path)`, cached
  against the path and `changes`.
- `drawAlpha()`: `round(alpha * fade)`. `getPaint()` returns the colour or gradient
  with its alpha scaled by fade (cached). Texture paints are left as they are.
- `drawBounds()` uses `drawPath()`.
- `bakeCarry()` moves the path, spine and gradient by the carry, then clears it.

### Renderers

Every place that draws `path` or a Mirror copy draws `drawPath()` instead: AlcCanvas
(the main shape loop, PDF gradients, the live-layer draw), AlcParallel, AlcOutline and
the AlcGpu geometry cache (keyed on the draw path). AlcDotSprites stamps through
`carry` (composed with the device transform and each mirror transform) and uses
`drawAlpha()`; if a stamp is refused it falls back to filling the draw path, as now.

### AlcMotion.step()

- Live stroke (a brush replaced its path since the last frame): the move for this
  frame is worked out from the carried bounds, then `carry = move * carry`. The stroke
  keeps animating, and it travels.
- Static stroke: the path is moved in place, as today. A stroke whose carry has been
  quiet (no new path from a brush) for 15 frames (about half a second) is baked first.
  Waiting avoids a jump back when a brush skips a frame.
- Tunnel: fade is set from `fog()`. Deletion (when "Delete strokes far off the canvas" is on,
  as by default) happens once the draw bounds are fully off the canvas, or when the
  stroke is under 0.4 px or faded below 0.02 while shrinking. Other styles keep today's
  far-off rule and reset any fade to 1.

### Saving and export

- Undo and .kcanvas snapshots store the carried path, the way AlcReactions'
  resting path is stored now.
- SVG, PDF and PNG export go through the same CPU draw, so they match the screen.

### Controls, MCP, docs

- AlcMotionControls: a Tunnel pad and a Fog slider (modulatable, saved, in Scenes and sets).
- MCP `motion`: style "Tunnel" and a `fog` number (0-100) reported back.
- MANUAL, PROJECT-NOTES and the PDF manual are updated.

## Known limits

- With Breathe on, a stroke that leaves the page during the "in" half is deleted and
  will not come back on the "out" half.
- While a stroke is carried, the eraser and canvas flips see the brush's coordinates,
  not the carried place. Once the stroke stops animating, the carry is baked in.
  If Motion is switched off while strokes are still carried, they keep their carry
  (drawn in place) until Motion runs again.

## Left to the builder

The control layout, test structure, and the cache details in `drawPath()` and `getPaint()`.
