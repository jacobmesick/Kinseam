# Roots brush (phase 18)

Built without Jacob at hand ("do as many as you can"); the calls are mine. Roadmap:
Organic family, "Roots" - the last brush on the families list.

## What it is

Roots grow down from the stroke. Seeds along the stroke each send a root downwards; it
wanders (Wiggle) while gravity pulls it down, and branches off to the sides, up to three
levels. Roots are tapered filled outlines, thick near the stroke and fine at the tips. Unlike
Mycelium (which seeks other strokes and joins them), roots only go down, like a plant's.

As with Frost, the whole root system is planned while the pen moves (seeded) and its shapes
are made with the stroke, so it undoes as one step; growth reveals it, and a grown root is
never touched again.

## Music

- **Kick: Sap.** A glowing pulse runs from the stroke down every root to its tips.
- **Bass: growth spurts.**
- **Change:** the sap runs brighter and faster.
- **Silence:** roots keep growing slowly; a slow sap heartbeat (every 2.5 s) keeps a little
  movement. Nothing disappears.

## Controls

Colours (Earth, Your two colours, Spectrum, palettes), Depth (how far roots reach),
Density, Branches, Thickness, Wiggle, Grow, Bass, Sap.

## How

A fine rhizome along the stroke, drawn with the pen and under the roots, so the stroke reads as
one plant (added after the first look: without it the roots read as separate tufts). One body
shape per root (tapered outline, one colour by depth) and one sap shape per main
root and first branch (a bright stretch of the root, moved along it). 300 roots a stroke at
most. Undo/redo (parked list), freeze stops growth and sap, clear.

## Testing

`RootMathCheck` (headless): roots go down, steps, branches start on their parent while it
grows, seeded, capped, outline width and taper. In-app (demo drum loop): roots grow (more
later), they hang below the stroke, sap pulses on kicks, finished roots without music
still pulse slowly, tap, cap, undo/redo growing on, freeze, SVG, echoes, budget; silence.
