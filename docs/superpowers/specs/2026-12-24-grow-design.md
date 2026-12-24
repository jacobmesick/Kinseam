# Grow: branching growth as a Brush Lab layer

Second of the six families rebuilt as Brush Lab options (Over time was the first). Jacob asked
for every family in one installer and for the work to run without him, so the calls below are
mine, written down so he can read them and change them.

## Intent

Frost, Roots, Mycelium, Lightning, Circuit Trace and Kintsugi all do one thing: when the
stroke is drawn they plan a tree of branches out of it (polylines with a width, a depth, a
parent and a start time on a growth clock), and the music reveals it. Only the planning rule
differs. Grow makes that one engine, so an artist can mix the rules and wire every setting,
and every brush gets Brush Cost readings like the rest of the Lab.

## What the artist sees

A new layer type, **Grow**, next to Ribbon, Lines, Dots, Stamps and Shape. A grow layer's
settings (all with ranges, tooltips, right-click default, typed numbers, wires and pins):

- **Form** (choice): the planning rule.
  - *Needles* (Frost): straight, tapering needles to either side, on a 60-degree lattice;
    branches in pairs at +-Spread.
  - *Roots* (Roots): they wander, pulled towards Toward; side branches; thick to fine.
  - *Threads* (Mycelium): thin, wandering, branching more; a tip that comes within Seek of
    another stroke bends to it and ends in a node, so strokes knit together.
  - *Bolts* (Lightning): jagged zigzags that fork; they grow fast.
  - *Traces* (Circuit Trace): runs at 0, 45 and 90 degrees with doglegs, a pad at each end.
  - *Cracks* (Kintsugi): a jagged seam along the stroke itself, with side cracks.
- **Seeds**: seeds per 100 px of stroke (1..20).
- **Length**: how far the longest branch goes, px (10..400). (Called Length, not Reach: a
  layer already has Pulse's Reach.)
- **Branches**: levels of branching (0..4).
- **Spread**: the angle branches leave at (5..90 degrees).
- **Wander**: how much a branch meanders (0..100).
- **Toward** (choice): out from the stroke, down, up, along it, or anywhere.
- **Width**: the base width, px (0.5..80, 3 to start). **Tips**: how fine the tips get (0..100).
  (Not Taper: that is the path's.)
- **Seek** (Threads): how far a tip senses another stroke, px (0..400).
- **Speed**: growth, px a second (0..2000; 0: all at once).
- **Spurts**: how much faster the bass makes it grow (0..100).
- **Still**: how fast it keeps growing in silence, % of Speed (0..100).
- **Glow**: on each kick a bright band runs out along the branches (sap, a pulse, a flash),
  0..100.

The layer's colour rules work as on every layer: Mine, Second, a gradient (along a branch,
from the stroke out), the palette, Alternate.

## How it is built

- Core: `AlcGrow` plans branches for a form from the stroke's points and a seed, outlines the
  grown part of each one, and gives the glow band. The six rules are reimplemented from the
  classic brushes' own maths (Kinseam code, so no outside copying); the classic brushes stay
  as they are.
- Brush Lab: a grow layer plans when the pen lifts (a Seek target needs the canvas) and while
  the pen moves for the part drawn so far; its shapes are made with the stroke, so it undoes
  as one step. One filled shape per layer per stroke (tapered outlines, so the SVG is clean),
  and one for the glow. A full-grown layer never changes again unless a Live wire moves it.
- Live wires on Length, Seeds, Branches, Spread, Wander or Width plan it again (a fixed seed,
  so it changes smoothly with the value, not at random); Brush Cost says so.
- Brush Cost: growing costs while it grows; a planned tree past 2000 branches is capped and
  the reading says so.

## Calls made while building

- Colour: *along*, *inward* and *spectrum* colour by the growth clock, so the branches run from the
  first colour at the stroke to the last at the tips (each branch cut into Steps bands); *across*
  alternates branches; *random* uses each branch's own shade; a palette gives each branch a colour
  (Pick order or random); the rest are one colour. The glow takes the first colour two-thirds of
  the way to white, in a band 1.6 times as wide, in its own shape over the branches.
- The glow's head runs out at 600 px a second (or twice Speed), 40 px long.
- Growth rate: Speed x (Still + (1 - Still) x the music's level) + Speed x Spurts x 3 x bass.
  Hush's Hold stops the clock.
- A grow layer plans from the path as drawn (smoothed, jittered, waved) and does not follow Flow:
  it stays where it was drawn, so Follow isn't offered on it. Move X/Y still move it.
- Seek senses the other Brush Lab strokes on the canvas (at most 4000 of their points); the plan
  is made again when the pen lifts, so a Threads stroke drawn near others joins them.
- Seek shows only for Threads.

## Not in this round

- Vine's leaves and flowers. They are stamps along a path, so they go with the Emitters or
  Strands family; a Roots or Threads layer with a Stamps layer comes close meanwhile.
- Lightning's halo and electric hues: Ghosts and a second layer do that already.

## Examples (made only from these options)

Hoarfrost (Needles, ice gradient, Glow on the hats), Root System (Roots down, earth palette,
Glow as sap), Mycelium Net (Threads, Seek 150), Strike (Bolts, Speed 0, Keep 3 and Wear 1),
Circuit (Traces with a Lines layer), Gold Seam (Cracks through a broad Ribbon of glaze, gold; over a Shape layer the crack only rimmed
the shape's edge, as the stroke is its outline).

## Tests

GrowCheck: each form's plan is deterministic for a seed, keeps to its rule (needles on the
lattice, roots end lower than they start with Toward down, traces only at 0/45/90, cracks
stay near the stroke), caps, reveal by the clock, glow band, the recipe keys round-trip.
grow_lab.sh in the app: a grow stroke grows (more ink later), undoes as one step, Speed 0
appears at once, Threads join a second stroke within Seek, and the SVG has the branches.
