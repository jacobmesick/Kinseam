# Brush cost: know what a brush costs before the show finds out

## Why
Jacob wants to know, while designing, how heavy a brush will be on stage, and which part of
it is to blame ("these two layers plus a texture make this heavy"), so nothing is learned
the hard way mid-set. The same numbers should show what is pushing the whole program over
the edge during a show, and give us metrics for rebuilding heavy brushes with lighter tools.

## What decides the cost (from the code)
- Kinseam caches every stroke that has not changed for 12 frames (AlcCanvas base layer and
  cached runs). A settled stroke costs almost nothing. **The cost is in strokes that keep
  moving**, plus settled strokes stacked above a moving one (they are redrawn as a run).
- While a stroke moves, each of its shapes is drawn every frame: the path's segments, the
  filled area (see-through fills overlap), the paint (gradient and texture tiles cost more),
  the outline, and the blend mode (Lighten, Darken, Difference, or Multiply with effects or a
  see-through background, sends the **whole frame** to the processor; AlcGpu.fallback).
- Brush Lab: Live wires keep a stroke moving forever; Dots and Stamps make a shape per mark;
  Lines make Count shapes; Fill style "both" draws twice; textures (and drifting grain) add
  a tile; up to 4 layers stack.

## Approaches considered
1. Hand-set weights per Brush Lab setting: fast, but guesses, and blind to built-in brushes.
2. **Measure (chosen):** draw a standard stroke of the brush offscreen (the sandbox the
   previews use), count what it makes, run its clock forward to see whether and when it
   settles, and turn the work into milliseconds with a factor learnt from this computer's own
   live frames. Works for every brush, Brush Lab or built-in, and is honest per machine.
3. Time the offscreen drawing directly: the sandbox draws with the processor, the show with
   the graphics card, so raw timings would mislead; used only as the starting factor.

## The design
- **AlcCost (core, pure):** the work units of one shape (segments, area x see-through,
  paint, outline, blend) and the blend-fallback flag; grouped results per layer or brush.
- **AlcCostProbe:** draws the standard stroke (the picture stroke, at canvas size) in a
  sandbox, then advances the brush's clock 4 s in frames and records which shapes still
  change: settles after N s, or never. For Brush Lab, probes each layer alone (others off)
  to split the cost per layer, and names the reasons with their cheapest fix: pieces per
  stroke (Spacing / Count), texture (and Live grain), Live wires (by name), see-through
  stacking, Style "both", a blend mode that leaves the card.
- **Machine factor:** ms per unit learnt from live frames (frame ms / units drawn that frame,
  smoothed); before any show, a factor from timing the sandbox drawing. Stored in prefs.
- **The score:** ms per frame while the stroke moves, how long it moves, and "about N strokes
  fill a 60 FPS frame on this computer" (16.7 ms / ms per moving stroke). Levels: Light
  (N >= 60, or it settles within 1 s), Medium (20-59), Heavy (8-19), Very heavy (< 8 or a
  blend mode that leaves the card).
- **Brush Lab window:** a Weight strip under the preview: level, the strokes line, and the
  reasons ranked by share, each with its fix. Recomputed 0.5 s after the last change.
- **Brush list:** a small weight dot (green / yellow / orange / red) on every brush, Brush Lab
  and built-in, computed when the person is idle (AlcIdle) and kept per brush + settings.
- **Troubleshooting (Performance window, "What is costing now"):** the live frame split by
  brush from the canvas (each shape knows its brush): ms per frame, moving vs settled
  strokes, and blend-mode fallbacks, worst first.
- **MCP:** `brush_cost` scores a brush (or every brush) and reports the live split, so Claude
  and Jacob can read the metrics; **File > Export Brush Costs...** writes the table (CSV) for
  deciding which brushes to rewrite.
- **Manual:** chapter 13 explains the score and the strip.

## Non-goals
Changing how brushes draw (that is the rewrite this informs); a GPU-side profiler.

## Left to the builder
Exact unit weights, calibrated so the model's ms track measured frame ms within about 30%
on the demo canvases; colours of the dots from the theme.
