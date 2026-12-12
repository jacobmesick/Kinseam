# Frost brush (phase 17)

Built without Jacob at hand ("do as many as you can"); the calls are mine. Roadmap:
Organic family, "Frost".

## What it is

Ice crystals grow out of the stroke. Seeds sit along the stroke; from each, a needle grows
out to either side, snapped to a six-fold (60 degree) lattice like real frost, and needles
branch at +-60 degrees, up to three levels. A tap grows a six-armed snowflake.

The whole crystal is planned while the pen moves (seeded, so it is the same every time it is
replayed) and its shapes are made with the stroke, so it undoes as one step; growth then
reveals it over a few seconds. Once a needle is full grown it never changes again, so a
finished frost costs almost nothing to keep on screen.

## Music

- **Bass and Change: growth spurts.** The growth clock runs faster with the bass and busy
  music.
- **Hats: Glint.** Tiny four-point stars twinkle on needle tips.
- **Kick: Shimmer.** A burst of glints across the crystal.
- **Silence:** frost forms in stillness - it keeps growing slowly (a third of the speed)
  until it is complete. Nothing disappears.

## Controls

Colours (Ice, Your two colours, Spectrum, palettes), Reach (needle length), Density (seeds
along the stroke), Branches (levels), Grow (speed), Bass (spurts), Glint, Shimmer.

## How

Needles are thin triangles (one convex filled polygon each, one colour by depth); glints are
a pool of 24 small stars per stroke, made with it. At most 800 needles per stroke. Undo/redo
(parked list), freeze stops the growth where it is, clear.

## Testing

`FrostMathCheck` (headless): lattice snapping, needle triangle, planning (seeded, capped,
children at +-60 degrees starting after their parent), growth. In-app (demo drum loop):
frost grows (more ice later than at first), tap makes six arms, long stroke cap, undo/redo
moving, freeze stops growth, SVG, echoes, glints on hats, budget with 1/4/8/12 strokes;
silence keeps it growing.
