# Swath brush and blend modes - design

Status: approved by Jacob 2026-12-18. Branch `claude/swath-blend` (from `claude/brush-lab`).

## 1. Intent

Jacob draws big translucent swaths of colour in Black Ink: overlapping rectangles that
change size and colour with pen pressure, and that wrap, warp and twist. He wants that in
Kinseam, driven by the song instead of the pen, and he wants each stroke to have a blend mode
the way it already has an opacity.

His words, decided in conversation:

- Quiet music = colour 1 and smaller; loud music = colour 2 and bigger.
- "Both, drawn in with a little breathing": the stroke records the song as it was while he
  drew (a frozen record of the loud and quiet parts), then breathes a little with whatever is
  playing now.
- Build it by extending the Brush Lab, not as a separate brush.
- Blend modes for every brush, chosen for each stroke, next to the opacity control.

Who it is for: Jacob on stage, projecting live (Spout/NDI into Resolume), and anyone using
the Brush Lab.

## 2. Goals

1. A **Tint** setting on every Brush Lab layer: where between colour 1 (0) and colour 2 (100)
   the layer's colour sits. It can be wired to the music like any other setting, so Ink wires
   draw loudness into colour and Live wires make it breathe.
2. Two new **stamp shapes**: `bar` (a rectangle three times as long across the stroke as it
   is along it, lined up with the stroke) and `square`. Overlapping bars build a solid swath.
3. A built-in recipe **"Swath"** that does the Black Ink look out of the box.
4. A **Blend** choice on the toolbar next to the transparency slider, for every brush:
   Normal, Add, Screen, Multiply, Lighten, Darken, Difference. Every stroke keeps the blend it
   was drawn with, exactly like it keeps its opacity.
5. Blending looks the same everywhere a stroke is drawn: the canvas (graphics card and
   processor), Spout/NDI/Syphon output, recordings and still images, PDF and SVG export.

## 3. Non-goals

- Colour flowing along a ribbon's curve point by point (the "true along" gradient). Tint
  for ribbon and lines layers is one value for the whole layer in v1; for dots and stamps it
  is per mark. A per-point ribbon gradient is a later step.
- Twist (a ribbon turning over) is not in this round. Jacob's Black Ink look comes from
  overlapping rectangles, which bars plus jitter/wave already give.
- Overlay, Soft light, Hue, Colour and other non-separable or contrast modes.
- Changing the blend of strokes already drawn (no "re-blend selection").
- Blend modes inside a stroke (one stroke = one blend).

## 4. Anti-goals (would be a failure even if it works)

- Normal strokes get slower or look different. With every stroke on Normal, frames are
  pixel-identical to today and cost the same.
- A blended stroke looks one way on the canvas and another in Resolume or a recording.
- Blend on a see-through background (Spout with transparency) makes black boxes or halos.
- Old recipes or sessions stop loading, or change their look.
- Non-ASCII bytes in Java sources.

## 5. Approaches considered

Swath:
- **A. Extend the Brush Lab (chosen).** Add Tint, the bar/square stamps and a "Swath" recipe.
  Reuses the Ink/Live recording, the Reaction knob and the Lab window; the recipe can be
  remixed. Cost: reached through Brush Lab > Recipe rather than its own toolbar entry.
- B. A separate Swath brush with Quiet colour / Loud colour / Min / Max / Breathe controls.
  Faster on stage, but repeats the Brush Lab machinery and cannot be remixed. Not chosen.

Blend:
- **1. Every brush, per stroke (chosen).** Toolbar control, stored on each stroke, honoured
  by every drawing path. Touches the core drawing code: the bigger, riskier half.
- 2. Brush Lab layers only. Smaller, but misses the other 36 brushes. Not chosen.

Jacob picked A + 1.

## 6. Design: Swath (Brush Lab)

### 6.1 Tint

- New layer key `Ln.tint`, range 0-100, default 0, label "Tint", help "Where the colour sits
  between your first colour (0) and second colour (100)". It is on every layer type, so it
  appears in the Lab window's slider list and can take wires (max 2, as every key).
- New colour rule `tint` (shown in the Lab as "Tint: first to second"). Only this rule reads
  the Tint key; the other rules ignore it, so old recipes are unchanged.
- Colour = mix(colour 1, colour 2, tint / 100), clamped.
- Wires multiply as they do everywhere (`base * mult`), so a recipe that wants "tint follows
  loudness" sets Tint to 100 and wires Level from 0 to 1.
- Dots and stamps: the tint is worked out per mark (like size is), then the mark goes into
  one of the layer's 8 colour slots: slot = round(tint/100 * 7), slot colour = mix at
  slot/7. Eight steps between the two colours; under translucent overlap this reads as a
  smooth blend. (Builder may raise the slot count for tint layers if banding shows; the
  1500-marks-per-layer and frame budget caps stay.)
- Ribbon and lines: one tint, read at the middle of the stroke (as count and gap are).

### 6.2 Stamps

- `STAMPS` gains `bar` and `square`. Both are unit shapes centred on the mark, rotated to the
  stroke direction like the others (spin 0 = lined up).
- `bar`: 1/3 unit along the stroke, 1 unit across. `square`: 1 x 1 (side = size).
- Lab window and the `brush_lab` MCP tool list them automatically from `STAMPS`.

### 6.3 The "Swath" built-in

One layer, stamps, shape `bar`, colour rule `tint`:

| Setting | Value | Wires |
|---|---|---|
| size | 120 | Ink: Level, 0.35 to 1.6, ease out. Live: Level, 0.9 to 1.1, fall 300 ms |
| tint | 100 | Ink: Level, 0 to 1, smooth. Live: Level, 0.9 to 1.1, fall 400 ms |
| spacing | 6 | |
| opacity | 70 | |
| path.smooth | 40 | |
| path.wave | small (about 8) | for the warp |

Ink wires draw in the song (quiet = small and colour 1, loud = big and colour 2); the Live
wires are the "little breathing", scaled by the Reaction knob. Exact numbers are tuned by eye
on demo audio; the shape of the recipe is what is fixed here.

### 6.4 Format and compatibility

- The recipe text format gains the `tint` key, the `tint` colour rule and the two stamp
  names. Old files parse unchanged. A file that uses them in an older Kinseam falls back the
  way unknown values already fall back.
- Built-ins become seven (Ribbon, Neon Lines, Dot Trail, Confetti, Ink Brush, Garland,
  Swath).

## 7. Design: blend modes (every brush)

### 7.1 What the person sees

- A **Blend** drop-down on the main toolbar beside the transparency slider: Normal, Add,
  Screen, Multiply, Lighten, Darken, Difference. Tooltip: "How the strokes you draw next mix
  with what is under them".
- Changing it affects strokes drawn from then on. Every stroke keeps its own blend.
- It is a control like transparency: `set_control` can set it ("blend"), it shows in the
  controls list the MCP tool reports, and changing it records an undo step the way other
  controls do.
- It is remembered between runs like transparency is (builder: copy whatever transparency
  does). A new run never silently starts in a non-Normal mode that is not shown on the
  toolbar.

### 7.2 Stored on each stroke

- `AlcShape` gains a blend field (an int, constants in `AlcConstants`, `BLEND_NORMAL = 0`).
  Shapes take the canvas blend when they are made, the same way they take its alpha; the
  copy method copies it. Shapes made with no canvas present (tests) get Normal.
- A stroke whose shapes are made over time (Brush Lab, Vine) captures the blend at pen-down,
  so changing the drop-down mid-stroke does not split a stroke.
- Affects that copy or rebuild shapes keep the blend of the shape they came from.

### 7.3 The maths

Standard separable blending (W3C Compositing and Blending Level 1), with the source's alpha
and the backdrop's alpha, so it behaves on a see-through background:
`result = (1 - ab) * Cs + ab * B(Cb, Cs)`, then composited source-over with the stroke's
alpha. B is: Normal Cs; Add min(1, Cb+Cs); Screen Cb+Cs-Cb*Cs; Multiply Cb*Cs;
Lighten max; Darken min; Difference |Cb-Cs|. (Add is not in the W3C list; it is
"plus-lighter" and is defined as clamped addition with alpha.)

### 7.4 Drawing on the processor (Java2D)

- Normal stays `AlphaComposite.SrcOver`, untouched.
- The other modes use one custom `java.awt.Composite` (new class, e.g. `AlcBlend`) that does
  7.3 per pixel inside the shape's bounds. It is set before the shape is filled and reset
  after, in `paintShapes` and in the Live Mirror copies.
- Speed is measured on a full-canvas swath; if it drops below the live frame rate the
  status line says blended strokes are costly on the processor and suggests the graphics card.

### 7.5 Drawing on the graphics card

- Normal, Add, Screen and Multiply are done natively with the blend function on
  premultiplied colour, so they cost the same as Normal:
  Normal `ONE, ONE_MINUS_SRC_ALPHA`; Add `ONE, ONE`; Screen `ONE, ONE_MINUS_SRC_COLOR`;
  Multiply `DST_COLOR, ONE_MINUS_SRC_ALPHA`.
- Batches (runs of shapes in one draw call) split where the blend changes.
- Lighten, Darken and Difference cannot be done exactly by the fixed blend unit with alpha.
  v1: a frame that holds any of them falls back to the processor through the existing
  fallback (`fallback("a blend mode")`), so it is always right, just slower. Doing them on the
  card (copy what is below to a texture, blend in a shader) is a later step.
- The card's result must match the processor within 2/255 per channel on the test pictures.

### 7.6 Outputs and export

- Spout, NDI, Syphon, recordings, PNG/JPG: these use the same drawn frame, so they follow
  automatically; the see-through case is checked explicitly (7.3).
- PDF: iText's graphics state carries a blend mode (`PdfGState.setBlendMode`); Add maps to
  Screen in PDF (PDF has no additive mode). Builder confirms how `paintShapes` reaches the
  PDF graphics.
- SVG: Batik takes an extension handler (`SVGGeneratorContext.setExtensionHandler`) that
  describes a custom Composite; it writes `style="mix-blend-mode: screen"` etc. Add maps to
  `plus-lighter`.

## 8. Tests (what proves it)

- Recipe: tint key and rule and the new stamps parse, write and round-trip; old recipes give
  identical output; the Swath built-in exists and loads.
- Brush Lab: a stroke drawn with Swath under loud demo audio has bigger marks and more
  colour-2 pixels than one drawn under silence (Ink); a stroke held still keeps changing
  slightly while music plays (Live); Reaction 0 freezes it.
- Blend maths: per mode, a red square over green, over white, over black and over
  transparent gives the 7.3 values (processor), within 1/255.
- Card vs processor: the same test picture through both paths within 2/255 (skipped when no
  card is present, as the existing GPU tests do).
- Per stroke: draw Normal, switch to Add, draw again; the first stroke stays Normal after
  undo/redo and after the drop-down changes again.
- Normal unchanged: an existing render test picture is pixel-identical to before.
- Export: an SVG of an Add stroke contains `mix-blend-mode`; a PDF carries a blend mode.
- MCP: `set_control blend screen` changes the toolbar and the next stroke.

## 8a. Jacob's answers at approval

- All seven blend modes ship, with the processor fallback for Lighten/Darken/Difference on
  the graphics card. Jacob will test them on stage and decide later whether to keep, drop or
  move those three to the card.
- Twist is left for a later round.

## 9. Order of work

Part 1, Swath (Brush Lab: tint, stamps, recipe, Lab window, MCP, docs) so Jacob can play
with it first. Part 2, blend modes (shape field, toolbar, processor composite, card, outputs,
export, docs). Then a test build for Mac and Windows.

## 10. Left to the builder

- Exact Swath numbers (tuned on demo audio).
- Where exactly the Blend drop-down sits and its width; icon or text.
- Whether tint layers get more than 8 colour slots.
- How the processor composite is optimised (raster type, bounds clipping).
- Manual, README, PROJECT-NOTES, gallery picture for Swath and a section on blending.
