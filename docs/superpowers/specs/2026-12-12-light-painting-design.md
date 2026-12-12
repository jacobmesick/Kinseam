# Light Painting brush (phase 16)

Built without Jacob at hand ("do as many as you can"), so the calls are mine. Roadmap:
Light family, "Light Painting".

## What it is

A long-exposure photograph of a moving light. The stroke becomes a glowing trail: a thin,
nearly white core and three soft halos (wider, fainter) in the trail's colour. The colour
drifts along the trail, as if the light changed colour while it moved (Spectrum, your two
colours, or a Colour Palette palette; Flow moves it).

## Music

- **Hats: Sparks.** Steel wool: sparks fly from random points on the trail, streak, arc
  down under gravity and fade in about 0.6 s.
- **Kick: Strobe.** The trail breaks into dashes for a moment, like a strobed light.
- **Bass: Bloom.** The halos widen and brighten.
- **Change: Flicker.** The halos waver.
- **Silence:** the glow breathes slowly; no sparks; nothing disappears.

## Controls

Colours, Width (core and halos together), Glow (halo strength), Flow, Bloom, Sparks,
Strobe, Flicker.

## How

Like Silk Ribbon: the trail is pieces with a `GradientPaint` each, drawn as filled strips
(no stroked round caps). 4 layers x up to 24 pieces. Sparks are a pool of 40 thin filled
quads per stroke, reused; an idle spark has an empty path. Undo/redo (parked list),
freeze (sparks stay where they were, like a photo), clear. Each stroke keeps its palette;
the other sliders act live.

Budget: 8 strokes at about 9 ms a frame on the CPU path, render scale 1.

## Testing

`LightMathCheck` (headless): strip outline width, spark motion under gravity, resample.
In-app (demo drum loop): draws, tap, long stroke, undo/redo moving, freeze, SVG
gradients, echoes, sparks appear on hats (pixels outside the trail's band), strobe on
kicks, budget with 1/4/8/12 strokes; silence without the loop.
