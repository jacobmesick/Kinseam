# Area fill (Brush Lab) - design

## Intent

Jacob outlines and then fills when he paints live. He wants a loop to fill when the pen lifts (the
default), and, as an option, to tap inside lines already drawn (any brush) and have that area fill,
like a colouring book. Fills use Brush Lab recipes (so Straw, Shoal, Crepe, Wet Ink can fill an
area) and stay still once drawn. He also wants more colour steps in gradients: a slider, 6-32.

## Approaches

1. **A Fill setting on the Brush Lab brush (chosen).** Every recipe can fill; one place to learn.
2. A separate fill brush with its own simple marks: quicker, but the recipes wouldn't fill.
3. Extend Texture Fill: its edges move and it has no marks.

## Design

Brush Lab toolbar (taken at pen-down, like Size):

- **Fill**: Off (strokes as now) / Loop (default for fill work: the stroke's loop fills when the
  pen lifts; an open line is closed straight; almost no inside: drawn as a normal stroke) / Tap
  (a tap inside an area enclosed by lines on the canvas fills it).
- **Fill angle** (0-180): the direction of the rows marks are laid in, and of fill gradients.
- **Rows** (4-120 px): how far apart the rows are.
- **Gap** (0-20 px, Tap): gaps in your lines smaller than about twice this still count as closed.
- **Outline** (switch, Loop): also draws the recipe along the loop's edge (off: a clean edge).
- **Steps** (6-32, default 8): colour steps for gradients (marks' colours, banded ribbons, fills).

How a recipe fills a region:
- ribbon layers: the region itself, flat (mine, second, tint, random) or a gradient across it along
  the fill angle (along) or across it (across): two colours a smooth fade, three or more Steps bands.
- lines, dots, stamps: laid along rows across the region, trimmed exactly at its edge (marks wholly
  inside kept as they are; marks crossing the edge cut by the region). "Along" (colour and wires)
  means the place along the fill angle across the whole region.
- the pen: wires on Pressure read the stroke's middle (a tap: full).

Tap: the canvas's shapes are drawn into a half-size picture (walls), walls grown by Gap, flooded
from the tap; if the flood reaches the picture's edge there is no enclosed area and nothing
happens; else the flooded area is grown back by Gap and traced into a vector outline (islands
inside become holes). It sees the canvas as it is at that moment.

Fills are vector shapes (SVG/PDF export), one Undo step, still unless the recipe has Live wires.

## Non-goals

Pressure varying across a fill; fills following lines that later move; raster fills.

## Left to the builder

Mark caps for big areas, tracing/simplifying tolerances, slider defaults.
