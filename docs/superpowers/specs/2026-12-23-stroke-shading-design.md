# Stroke Shading: Metal, Glass and Travel (design)

Date: 2026-12-23. Approved in conversation ("yes that sounds right, run with it").
Release: installer 2026.12.21.28 for the user to try on a real graphics card; ask before merging.

## Intent

New shader effects for Kinseam that **belong to the strokes**, not to the whole picture.
The Effects tab already has the picture-wide looks (Feedback trails, Glow, Blur, Kaleido,
Split, Pixel, Edges, Strobe), and Resolume does picture-wide pixel effects after Spout anyway
(roadmap principle G). What only Kinseam can do is shade each stroke by what it knows about it:
its shape, its brush, its place along the stroke, and the music. These effects started as the
roadmap's deferred **Liquid Metal** and **Liquid Lens** and its **Travel** idea, and the
*Graphics Shaders* book.

## Goals

- **Metal**: a layer's strokes look like molten chrome. Depth comes from how far a pixel is
  inside the stroke from its edge (a rounded bevel), lit by one light whose angle moves with
  the music.
- **Glass**: a layer's strokes are clear glass. They bend whatever is behind them: other
  strokes, the background colour or image, and a live video background. They ripple on the
  kick and are tinted by the stroke's colour.
- **Travel**: a bright pulse runs along every stroke of a layer on the beat.
- Each is a **Brush Lab layer option**: "every brush technique becomes Brush Lab options".
  They have artist-tweakable settings, can be wired like any other setting, carry a Brush Cost
  reading per control, and come with example brushes made only from these options.
- Shared light and pulse controls go on the **Effects tab**, with MIDI learn and room in the
  presets.

## Non-goals

- No changes to the existing Effects tab looks.
- No shading on the processor: there, strokes draw **Flat**, exactly as today.
- No new picture-wide pixel effects.

## Anti-goals (a failure even if it works)

- **SVG changes.** The strokes stay vector, and SVG export and saved canvases draw them
  exactly as before. Shading is a screen and Spout look only.
- **Shading that vanishes when the canvas goes still.** Today, with the graphics card on, the
  screen shows the processor's picture once nothing moves. A canvas holding shaded strokes
  must keep the card's picture at rest.
- **A frame-rate hit when no stroke is shaded.** The extra passes run only while a shaded
  stroke is on the canvas.
- **Slowing down an ordinary show.** Each effect gets a frame budget, and Brush Cost names it.

## Constraints

- **OpenGL 3.3** on `AlcGpu`'s own thread. The effects are new passes in `AlcGpu.Engine`, next
  to the existing post-processing (`effects`, `blur2`).
- Shading is a stroke attribute, like Blend. It travels with copies, undo, Clips and Songs
  wherever blend does (`AlcShape.blend` is the pattern to follow). It is never written to SVG.
- Crisp brushes (`AlcGpuFx.isCrisp`) are unaffected: crisp means "not through the Effects
  tab's picture effects", and shading belongs to the stroke.
- Java sources stay ASCII. Recipe keys follow the `Ln.` convention.
- The test machine has only a software graphics card (llvmpipe, 4x smoothing). The user's
  RTX 5090 has the final say on looks and speed.

## Approaches

1. **Picture-wide passes on the Effects tab** (chrome, lens and pulse over the whole frame).
   Simple, but it is exactly what Resolume already does, and it can't tell one brush from
   another. Rejected: it goes against principle G and the user's choice.
2. **Shading drawn as extra vector shapes** (highlight ribbons, offset copies). This would
   stay in SVG, but real refraction and smooth bevel light can't be faked well with shapes,
   and it multiplies the stroke count. Rejected.
3. **Stroke-aware shader passes on the card, chosen per layer** (chosen). The card draws the
   strokes itself, so it can draw shaded strokes into masks of their own and shade from
   those. Each brush layer picks its look, and the light is shared.

## The design as decided

### What the artist sees

**Brush Lab, per layer:**
- **Shading**: *Flat* (the default, as today), *Metal* or *Glass*.
- **Depth** (shown for Metal and Glass): how wide the rounded bevel is. 0 is a thin rim and
  100 rounds the whole stroke.
- **Travel** (0–100): how bright the pulse running along the strokes is (0 = off). It works
  with any Shading, including Flat.
- All three can be wired like any other setting (e.g. Depth Live to the Bass, Travel to the
  Kick).

**Effects tab, a new "Stroke light" group** (MIDI-learnable, saved in presets):
- **Light**: the light's angle.
- **Light moves**: how much the music swings the light.
- **Shine**: how sharp and bright the chrome highlight is.
- **Bend**: how strongly glass bends what's behind it.
- **Ripple**: how much glass ripples on the kick.
- **Travel speed**: pulses per beat.
- **Travel width**: the length of the pulse along the stroke.

The group is shown whether or not the rest of the Effects tab is on. Shading needs
Performance > Engine: Graphics card. Without it the Lab shows a one-line note ("Shading shows
with Draw with: Graphics card") and strokes draw Flat.

**Example brushes** (built in, made only from these options):
- **Chrome Ribbon**: a ribbon, Metal, Depth wired Live to the Bass.
- **Glass Ink**: a Canvas fluid ribbon, Glass. It bends what's under it as it swirls.
- **Pulse Lines**: lines layer, Flat, Travel 80 wired to the Kick.

### How it works (the builder's starting point)

- **Masks.** While planning a frame, shaded shapes are drawn as usual. Metal and Travel
  shapes also go into a "stroke light" target. Glass shapes go only into a glass target with
  their colour, not into the main picture. The channels hold the coverage mask per kind, the
  Depth, and the place along the stroke.
- **Depth and bevel.** Blur the mask (reusing `blur2`, with a radius from Depth) to get a
  height. The normal is the height's gradient.
  - **Metal**: the main picture's colour is shaded with a moving specular light inside the
    mask.
  - **Glass**: composite by sampling the picture *without* glass strokes, offset by the
    normal times Bend, plus a kick-driven ripple, and tinted by the glass colour.
- **Place along the stroke (Travel).** Each vertex carries a number from 0 to 1 for how far
  along its stroke it is. For outlined ribbons it comes from the outline's two halves (out
  along one side, back along the other). For dots and stamps it comes from their order within
  the stroke. The pulse brightness is a smooth bump at `fract(beatPhase * speed)` with
  Travel width. The exact attribute is the builder's call.
- **At rest.** While any shaded stroke is on the canvas and the card is active, the screen
  and Spout show the card's picture at rest too, not the processor's. The frame clock keeps
  running while the light or pulse moves with the music.
- **Processor, export, SVG.** These draw the shape as Flat, unchanged. A PNG export is the
  processor's picture, so it is Flat. This is stated in the manual.
- **Brush Cost.** Lines for "Metal shading", "Glass" and "Travel": the extra passes, shared,
  measured on the card. The fix says Flat, or a smaller Depth.
- **MCP.** `brush_lab` text gains `Ln.shading = flat|metal|glass`, `Ln.depth = 0..100` and
  `Ln.travel = 0..100`. The Stroke light controls are reachable as other Effects controls
  are.

### Tests

- **Recipe:** the keys read and round-trip, defaults are written only for layers that use
  them, and wires work.
- **Shape attribute:** copies, undo, Clips and Songs keep shading, as BlendCheck does for
  blend.
- **Card pixels** (llvmpipe, as blend.sh with GPU=1):
  - a Metal stroke differs from the same stroke Flat, with a highlight inside;
  - the highlight moves when the light angle changes;
  - Glass bends background stripes behind it, and stripes far from it don't move;
  - Travel's brightest point moves along a line over time;
  - with no shaded strokes the picture is pixel-identical to before.
- **At rest:** after the pen lifts and Motion stops, the screen still shows the shading.
- **Processor and SVG:** a canvas with shaded strokes exports SVG identical to the same
  strokes Flat, and the processor's picture is identical too.
- **Lab and docs:** the Lab window shows Depth only for Metal and Glass. Brush Cost names
  each effect. The example brushes are built in, wired, and draw as vector. MANUAL.md has a
  section, and the MCP text is updated.

## Left to the builder

The exact mask layout and pass order; how wide the blur goes per Depth; the specular model
(Blinn-Phong is fine); how Glass treats Spout with a transparent background (it bends what's
there and is tinted, nothing more); and the frame budget numbers for Brush Cost, from
measurements.
