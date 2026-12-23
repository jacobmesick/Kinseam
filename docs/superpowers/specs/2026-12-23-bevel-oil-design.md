# Distance-field bevel and Oil slick: design

Date: 2026-12-23. Follows `2026-12-23-stroke-shading-design.md` (Metal, Glass, Travel).
Source of the idea: *OpenGL Insights* ch. 12 (Gustavson, "2D Shape Rendering by Distance Fields":
signed distance, jump flooding on the GPU) and *Graphics Shaders* (Bailey and Cunningham, ch. 16 "Oil
Slicks": thin-film interference). Read on the user's PC; nothing from the books is copied here.

## Why

Metal and Glass get their height from blurring the stroke mask. A thin stroke never fills the blur,
so it comes out lower and dimmer than a wide one, and the highlight's look depends on the stroke's
width, not on Depth. The fix is the true distance from each pixel to the stroke's edge: the bevel
becomes a shape (a rounded rim of a set width) that is the same on every stroke. On top of that
surface, an Oil slick shading paints the thin-film rainbow of oil on a wet street, which moves with
the music: a strong look for DJ streams.

## Goals

- One bevel profile on every Metal, Glass and Oil slick stroke, whatever its width: a quarter-round
  rim, **Depth** wide (0..100 -> 2..32 px at full render size), flat on top past it. A stroke
  narrower than twice the rim becomes a round tube.
- Overlapping shaded strokes still merge into one surface (the mask is shared, as now).
- A fourth Shading, **Oil slick** (`Ln.shading = oil`): the bevel, the stroke's colour darkened, and
  thin-film interference colours whose film thickness is the bevel height plus a slow swirl. Depth
  sets how wide the bands are (they follow the rim); the light's shine sits on top.
- Two new Stroke light settings in the Effects window: **Film** (0..100, default 40: the film's
  thickness, which shifts the whole palette) and **Film Swirl** (0..100, default 50: how far the
  bands drift; the bass pushes it). In Looks, MIDI learn, presets, `effects` MCP, like the others.
- Brush Lab rule: Oil slick is a Shading choice with Depth (wirable), timed in Brush Cost with the
  shared shading work, and an example brush **Oil Ribbon** (an oil-slick ribbon, Depth wired Live to
  Bass, 0.6..1.4) made only from Lab options.

## Non-goals

- Edge effects the distance field allows (pulse, squiggle, glow at the edge): later Lab options.
- Antialiased fractional distances (Gustavson and Strand's AA distance transform): the strokes are
  already antialiased in the picture; the shading only relights inside them.
- Any change to the processor, saved pictures, SVG or PDF: shaded strokes stay Flat vectors there.

## Anti-goals

- A crease or dotted line along the middle of thin strokes (where the nearest edge flips side).
- Banding or stair steps on the rim at any render scale.
- Thin strokes still looking lower or dimmer than wide ones (the reason for the work).
- An oil slick that looks like a static rainbow gradient, or that hides the stroke's own colour
  entirely.

## Approaches

1. **Jump flooding on the card (chosen).** Seed the mask's edge pixels with their own position, then
   about seven passes (steps 32, 16, 8, 4, 2, 1, 1 px at full size; fewer when every stroke's rim is
   narrower) carry each pixel's nearest seed. The distance is exact to a fraction of a pixel, the cost
   is a few cheap full-screen passes, and strokes that overlap merge for free because the mask does.
2. **A sharper or two-radius blur (rejected).** Cheaper, but a blur's height still depends on how much
   of the kernel the stroke fills, so thin strokes stay low: it cannot meet the goal.
3. **Distances from the stroke outlines on the processor (rejected).** Exact, but every frame for every
   shaded stroke on the processor, and overlapping strokes would not merge.

## How it works (decided)

- Mask (RGBA16F, max-blended as now): R = 1 Metal, **2 Oil slick** (a value, so no new target; where
  Oil and Metal overlap the higher wins), G = 1 Glass, B = depth 0..1, A = Travel.
- Seed pass: a pixel inside the mask (R or G > 0) with any of its 4 neighbours outside writes its own
  pixel position; every other pixel writes "none". Seeds and the jump passes use RGBA32F targets
  (positions need more than half floats at 4K) and `texelFetch`.
- Jump passes: each pixel looks at itself and its 8 neighbours `step` px away and keeps the nearest
  seed. The first step is the power of two at or above the widest rim in the frame (the largest Depth,
  times the render scale), then halves to 1, then one more pass at 1.
- Height pass: inside pixels get `d` = distance to their seed + 0.5 px; rim width `W = (2 + 30 * depth)
  * renderScale`; `t = min(d / W, 1)`; height in pixels `H = W * sqrt(1 - (1 - t)^2)` (quarter round).
  One light blur of the height (the existing separable blur, about 1.5 px) rounds the crest of thin
  strokes so it shows no crease.
- Compose: normal from the blurred height's central differences, in pixels:
  `n = normalize(vec3(-dHdx, -dHdy, 1))`. The light, Shine, Metal, Glass and Travel maths stay as they
  are (Glass bends by `n.xy * Bend * H / W`, so Bend means what it meant). The soft and wide blur
  targets and their uniforms go.
- Oil slick in compose: film thickness in nm `T = 150 + 500 * Film + 250 * (H / W) + swirl`, where
  swirl is a smooth noise of the pixel position drifting with time, scaled by Film Swirl and pushed by
  the bass (in `shadeFrame()`). Interference per channel at 650, 532, 460 nm:
  `I = 0.5 - 0.5 * cos(4 * pi * 1.33 * T / lambda)`. Colour = the stroke's colour * 0.35 * light +
  film * (0.5 + 0.5 * diffuse) * 0.85 + specular.
- Brush Cost: Oil slick is part of the shared shading work, like Metal ("...shared by every Metal,
  Glass and Oil slick stroke"); its line names Oil slick when the brush uses it, and the fix is Flat or
  a smaller Depth.
- `performance` and the card's status are unchanged in shape (metal_ms covers the shared passes).

## Left to the builder

- The noise function for the swirl (any smooth 2D value or gradient noise in GLSL).
- Where the seed, jump and height passes' programs and uniforms live (`AlcGpuShade` shader strings and
  `AlcGpu.Engine` passes, following the existing pattern).
- Exact tolerances in the tests, within the stated intent.

## Tests

- `ShadingCheck`: `oil` round-trips through the brush file, the shape keeps kind 3, an unknown kind
  becomes Flat.
- `StrokeLightCheck`: Film and Film Swirl exist, clamp, save, sit in the starter Looks, and reach
  `shadeFrame()`.
- `LabWindowCheck`: the Shading box offers Oil slick and writes `oil`.
- `shade.sh` (GPU=1): a 10 px and a 60 px Metal ribbon have the same brightness a few pixels inside
  their lit edge (fails with the blur, passes with the distance field); no dark or bright line along a
  thin ribbon's middle; an Oil slick ribbon shows at least three hues across it and changes within a
  second; on the processor it is Flat; Oil Ribbon draws, is wired to Bass and exports as vector paths.
- `RecipeCheck`, `ShadeCostCheck`: Oil Ribbon, and the Oil slick cost line.
