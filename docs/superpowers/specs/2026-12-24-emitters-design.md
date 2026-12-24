# Emitters: an emit layer in Brush Lab

Fourth of the six families rebuilt as Brush Lab options (after Over time, Grow, and Cells and
tiles). Jacob asked for every family in one installer and for the work to run without him, so
these calls are mine, written down for him to read and change.

## Which brushes, and how they map

Particle Burst, Glitter, Smoke, Storm Clouds, Ink Bleed, Light Painting, Christmas Lights,
Transient Stamp, Harmonic Stipple and Frequency Bloom all throw marks off the stroke - on the
hits, while you draw, or steadily over time - and move them by simple rules until they fade or
settle. One layer type, **emit**, covers them; the brushes' looks become its choices and settings.

## emit: what the artist sees

- **Emit on** (choice): *kick*, *snare*, *hats*, *beat* (any of the three), *drawing* (from the
  pen while you draw) or *steady* (all the time, more when the music is loud).
- **Particles** (choice): *dots*, *sparks* (streaks along their flight, **Stretch** long),
  *stamps* (the layer's Shape: star, circle, ... or a stamp file) or *puffs* (soft round clouds
  that overlap into smoke).
- **Aim** (choice): *out* (away from the stroke, both sides), *up*, *down*, *along* (the way the
  stroke was drawn) or *any*.
- **Amount**: particles per hit (1..200). **Rate**: particles a second for drawing and steady.
- **Speed** (px/s), **Fan** (how wide around the aim, degrees), **Gravity** (-100 floats up,
  100 falls), **Drag** (slows them), **Swirl** (a turbulent drift, like smoke).
- **Life** (ms), **Size**, **Size vary**, **Grow** (bigger, or smaller, over their life),
  **Spin** (stamps turn), **Fade** (how they fade over their life).
- **Settle**: how many stay where they stop when their life ends, as marks of the stroke (ink
  bleed, stipple, glitter that lands). **Twinkle**: the hi-hats flash some of them bright.
- Colours: *along* by where on the stroke a particle was born, *inward* from young to old,
  *across* alternating, *random*, *palette* and *tint* each particle its own. With Fade on, the
  colour runs over the particle's life (a spark from yellow to red).

## Calls

- A stroke's particles (at most 1,500 flying, 4,000 settled a layer) are its own: they undo with
  it, are drawn in its colour slots (every slot made with the stroke, so the undo step holds them),
  and are plain filled paths in the SVG.
- Fade uses the slots as age bands, each a little more transparent, so a particle fades without a
  shape of its own (and the SVG stays a few paths). Without Fade, particles shrink away at the end.
- Particles are born at a random place along the stroke (a loop's outline for a filled loop); for
  *drawing* at the pen. Sizes, aims and swirl come from the stroke's seed: the same stroke throws
  the same pattern for the same music.
- Twinkle lights particles for 0.15 s after a hat, in a bright slot over the rest.
- Brush Cost lists an emit layer: it moves while particles fly, every frame; and settled marks
  past 2,000.

## Not in this round

- Frequency Bloom's flowers grown petal by petal, and Storm Clouds' lightning: a stamps emit layer
  and a Grow bolts layer come close.

## Examples (made only from these options)

Spark Burst (sparks on the kick, out, gravity, fade), Glitter Fall (small dots on the hats,
twinkle, gravity, settle), Smoke Trail (puffs, steady, up, swirl, grow, fade), Ink Bleed (puffs
on drawing, speed low, grow, settle), Fairy Lights (dots on drawing, speed 0, settle 100,
twinkle), Star Stamp (stamps on the kick at the stroke, spin, fade), Stipple (tiny dots steady,
settle 100).

## Tests

EmitCheck: a burst throws Amount particles at Speed in the aim, gravity bends them down, drag
slows them, life ends them, settle keeps them, the caps, the same seed the same flight, the recipe
keys and examples. emit_lab.sh in the app: a kick brush throws particles that fly and fade; one
undo takes the stroke and all of them; settled marks stay; drawing emits along the pen.
