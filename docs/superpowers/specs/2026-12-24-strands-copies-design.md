# Strands and copies: Brush Lab options (Kinseam)

## Intent

The last brush family (Silk Ribbon, Inchworm, Spin Shapes, Pulse Dots, Repeat, Mirror) becomes
Brush Lab options an artist can put under any layers, tune, wire and see the cost of. Made in one
run without the user ("Every family", "Keep going"); these are my calls, written down for review.

## The mapping

| Old brush | Lab option |
|---|---|
| Mirror | **Copy kind** mirror (1 left-right, 2 up-down, 3 both) across the canvas middle |
| Repeat | **Copy kind** row: Row step, Row angle, Row scale |
| Spin Shapes | **Copy kind** spin: copies round the stroke's own centre, Turn (degrees/s) and Kick turn |
| (new) | **Copy kind** kaleido: copies turned round the canvas centre |
| Inchworm | **Crawl** (how much shows) and **Inch** (how far per kick) |
| Silk Ribbon | **Fray** on a lines layer: strands drift apart and sway, the outer ones most |
| Pulse Dots | already covered: dots with a Kick wire on Size (the Pulse Beads example) |

## Calls I made

- Copies are made where every shape is put on the canvas, so they work under every layer type
  (ribbon, lines, marks, grow, cells, contours, emit), stay **one shape per slot** (one undo, one SVG
  path each) and share the slot's colour and alpha. So copies cannot fade one by one; Row scale is
  the way to make an echo recede.
- Mirror and kaleido use the canvas centre; spin and row use the drawn stroke's own centre.
- Copies are 0..12; mirror uses at most 3. Brush Cost multiplies the stroke's cost by the copies.
- Crawl: on a kick the head eases forward an Inch (10/s), the tail follows slower (3/s), so the worm
  stretches then bunches up; off the end it comes in again from before the start. It waits with no
  kicks, and the whole stroke shows while you draw it.
- Fray sways on a clock that runs faster with the music (0.3 + 2 x level per s) and stops in
  silence; strands start together at the stroke's start.
- Older brushes write as before: copies and crawl lines only when set, Fray only when above 0.

## Examples (only Lab options)

Mirror Ink, Kaleidoscope, Spin Petals, Echo Row, Inchworm Line, Silk Strands, Pulse Beads.

## Tests

CopiesCheck (the maths, worm, strands, recipe keys, examples, cost) and copies_lab.sh (live: the
mirror and one undo, spinning copies, the inchworm, swaying strands).
