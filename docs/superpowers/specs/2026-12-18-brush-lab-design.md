# Brush Lab: design (draft for Jacob)

Status: **draft 2, nothing built.** Jacob's ruling (Dec 18): **strictly vector (SVG) as much as
we can, because vector keeps the content apart from the musical reactivity.** Inkwire (Jacob's
Black Ink node patcher) was reviewed: its ideas carry over, its pixel-shader output does not.
Jacob (Dec 18): **list for v1, name "Brush Lab"**. Design approved. **v1 built** (plan:
`docs/superpowers/plans/2026-12-18-brush-lab.md`); one brush with a Recipe list for now (see the plan's Ruling R1).

## 1. What we learned from Black Ink (public sources only)

Black Ink is a GPU painting app by Bleank (France), Windows only, still marked "under
development". From its public pages and press:

| Black Ink does | Notes |
|---|---|
| **Controllers**: a node system that ties any brush parameter to an input | Inputs like pressure, speed and randomness; math between them. "Plug a behaviour block into the output you want." |
| **Sliders on top, nodes underneath** | The usual colour/size/opacity sliders stay; you open the hood only if you want. |
| **Brush shading in code** (BSL, their own language) | "Some artists want to use sliders, others want to use code." |
| **Node layer editor** | Layers wired together like a material editor (masks reused without copying). |
| **GPU rendering** | Every brush runs on the graphics card. |
| **Stroke modifier** (research post) | Changes the stroke's path live, e.g. a sine wave whose length follows pressure or speed. |
| Lines interpolate pressure/speed between key points | Straight-line tool keeps the brush alive. |

Criticisms people raise: powerful but confusing at first, slow updates, not a full painting
app. **What it doesn't have, and Kinseam does:** music, live animated strokes, a show
workflow (Scenes, Sets, MIDI, Spout/Syphon/NDI).

**What we take:** the idea that any setting can be wired to any input; sliders first and depth
underneath; a live path modifier. **What we don't:** its code, art, look, node layout or its
shading language. Our version is built around music and live performance.

Sources: [Steam](https://store.steampowered.com/app/233680/Black_Ink/),
[CG Channel 2019](https://www.cgchannel.com/2019/12/bleank-ships-black-ink-2020/),
[CG Channel 2023](https://www.cgchannel.com/2023/12/bleank-releases-black-ink-2023),
[AWN on brush shading](https://www.awn.com/news/black-ink-becomes-first-digital-drawing-app-introduce-brush-shading),
[Creative Bloq](https://www.creativebloq.com/inspiration/create-highly-customised-brushes-with-powerful-drawing-app),
[Polycount: controllers](https://polycount.com/discussion/111853/the-drawing-software-black-ink-introduces-its-new-feature-the-controllers),
[Bleank forum: stroke modifier](http://forum.bleank.com/viewtopic.php?f=9&t=153),
[Black Ink Learn: Brush](https://blackink.bleank.com/Learn/Doc/Tools/Brush/).
(The article pages themselves are blocked from this machine; the facts above come from search
summaries of them.)

## 2. The rule: vector only, content apart from reaction

Every Lab brush makes **only vector shapes** (paths, fills, outlines), the same as every
Kinseam brush today. No pixel shaders, no image textures, no GPU dabs.

A stroke is stored as two separate things:

| Content (what you drew) | Reaction (how it moves with the music) |
|---|---|
| the path points, with pen pressure, speed and tilt at each point | the recipe's **Live** wires: bass -> wave, kick -> size, Drop -> burst... |
| the stroke's random seed and colour | applied each frame when the stroke is drawn, **never baked in** |
| the **Ink** wires, decided once as you draw | can be changed, swapped or switched off later |

What this gives us:
- **Clean SVG export**: File > Export writes the content (one still frame of the shapes), so
  the art opens in Illustrator or Inkscape as real paths.
- **Change the reaction afterwards**: edit a brush's Live wires and strokes already on the
  canvas follow (optional per brush), or "Freeze" bakes the current frame into plain shapes.
- **Songs and Scenes** replay the content and let the reaction play live against the music.
- **SVG in**: Kinseam already reads SVG files in the Stamps folder (`AlcSvg`, `AlcStamps`), so
  any shape drawn in Illustrator can be a Lab stamp with no new code.

What we give up, said plainly: true painterly brushes (grain, wet ink, smudge, image
textures). The vector way to get close is many small marks: stipple, hatching, stacked
see-through lines, jittered SVG stamps. That costs CPU, so the cost guard (section 6) matters.

## 3. What we take from Inkwire

| Carries over | Doesn't |
|---|---|
| plain-words names and help cards for every setting | the BSL/GLSL code output |
| the recipe idea (start from a working brush, change it) | the WebGL dab preview |
| a palette of inputs (pen, time, chance), now plus music | image texture slots |
| the patcher feel for wiring inputs to settings | per-pixel nodes (noise, voronoi, blend) |

Inkwire stays its own tool for Black Ink. The open "UV file" question goes away: with vector
only, "a file on the brush" means **an SVG file as the stamp shape**.

## 4. The idea in one line

A **Kinseam brush becomes a recipe**: up to four **layers** of marks, each with **settings**,
and any setting can have **wires** from the pen, the music, time or chance. You build it in a
**Brush Lab** window, try it on the canvas as you go, and save it; it shows up in the brush
list like any other brush, with its own sliders.

## 5. A recipe

```
Brush "Neon Rain"
  Layer 1  Lines      count 5, gap 6, colour: step centre -> edge (pink -> blue)
           path: Smooth 40, Wave 12 px  [wire: bass -> Wave amount]
           width 2      [wire: pressure -> width, curve ease-in]
  Layer 2  Dots       spacing 18, size 4  [wire: kick -> size, x3, decay 200 ms]
           scatter 10   [wire: random per dot]
  Live: yes (wires keep moving the stroke after the pen lifts)
```

### Layers: what the stroke makes ("marks")
| Mark | What it is |
|---|---|
| **Ribbon** | a filled band along the path (width can taper and pulse) |
| **Lines** | 1-8 parallel lines (covers idea 5: Lines with a colour step from centre to edges, direction across the stroke, a fixed angle or the pen's tilt) |
| **Dots** | marks spaced along the path |
| **Stamps** | a shape repeated along the path: circle, square, star, leaf, petal, or **one you draw** |
| **Copies** | echoes of the whole stroke, offset, turned or scaled |
| **Sparks** (v2) | bits that fly off and fall |

### Path modifiers (our take on the stroke modifier)
Smooth, Jitter, Wave (a sine along the stroke), Taper (start/end), Spiral, Snap to grid,
Mirror/Rotate copies.

### Wires
Every setting has a home value (its slider) and up to **two wires**. A wire is:

**source -> shape -> amount** (+ optional *decay* for hits like kicks)

| Sources | |
|---|---|
| Pen | pressure, speed, tilt, direction, distance along the stroke, time since pen down |
| Music | everything Modulation already listens to (bass, mids, highs, kick, snare, hat, level...) plus the song sections (build, drop, breakdown) |
| Time | the tempo waves (1 beat, 1 bar, 4 bars, 16 bars), the stroke's age |
| Chance | random per stroke, per mark, smooth noise |

Shapes: straight, ease in, ease out, step, invert, wobble. Amount can be negative.

Each wire is **Ink** (decided as you draw, then fixed) or **Live** (keeps moving with the
music after the pen lifts, like Kinseam's animated brushes).

### Colour rules
Your colour, your two colours (along or across the stroke), spectrum, a palette, step across
lines, or wired (e.g. highs -> brightness).

## 6. The Brush Lab window

```
+--------------------------------------------------------------------+
| Brush Lab: [Neon Rain v]  [New] [Duplicate] [Save] [Share file...] |
+---------------+----------------------------------------------------+
| Layers        |  Lines                                             |
|  [x] Lines    |  Count   [====|-----] 5                            |
|  [x] Dots     |  Gap     [==|-------] 6      + wire                |
|  [ ] +        |  Width   [=|--------] 2      pressure -> ease  x1.5|
|               |  Wave    [===|------] 12     bass -> straight  x2  |
| Path          |  Colour  Step centre->edge  pink | blue            |
|  Smooth 40    |                                                    |
|  Wave 12      |  [Try it: draw on the canvas, the Lab stays open]  |
+---------------+----------------------------------------------------+
```

- **Proposed: list for v1.** Wires sit right next to the slider they move. It's quicker to read
  in a dark room mid-set, and nothing to untangle. Because content and reaction are separate,
  a node view later only has to show the **reaction** half (inputs -> shapes -> settings), which
  keeps a patcher small. (Question 1.)
- You try the brush **on the real canvas** with the music playing; every change shows on the
  next stroke (Live wires show at once on strokes already drawn).
- **Templates** to start from: Ribbon, Neon Lines, Dot Trail, Confetti, Ink Brush, Garland.

## 7. Inside Kinseam

- A recipe is a small text file in a `Brushes/` folder next to Songs and Scenes, easy to share
  and to diff. Kinseam loads them all as brushes in the list (grouped under "Lab").
- One engine module (`modules-2.0/brushLab`) plays any recipe. It uses the same tools as the
  hand-made brushes (one shape per layer and colour, rebuilt in place each frame, undo, Clear,
  Freeze, Songs, Echoes, Motion, Mirror all work).
- The recipe's sliders show in the sub-toolbar like any brush, so **MIDI, Modulation, presets,
  Scenes and Sets work on Lab brushes with no extra work**.
- **MCP**: tools to list, read, create and change recipes, so you can ask Claude "make me a
  brush that..." and it appears in the list.
- The pen item (pressure, tilt and speed as sources) is built as part of the wires. Fixing
  pen tablets on the Mac is a separate small job.
- A stroke saves its content (points, pen data, seed, Ink values) and the recipe's name. Live
  wires are looked up from the recipe when it draws, so old strokes can follow an edited brush.
- Speed: CPU vector drawing like today, with a **cost guard** (marks per frame) so a heavy
  recipe can't sink a show. If needed later, the GPU can draw the same vector shapes faster;
  that changes speed only, never the look or the vector rule.

## 8. Phases

1. **v1 (about 3 sessions):** the recipe format and engine; Ribbon, Lines, Dots, Stamps
   (built-in shapes); Smooth, Jitter, Wave, Taper; wires from pen, music, time and chance;
   colour rules; the Lab window; save/load/share; 6 templates; MCP tools; tests and manual.
   Stamps include any SVG file in the Stamps folder (already supported).
2. **v2 (2-3 sessions):** Copies and Sparks; stamps from a shape you draw; formulas for those
   who want code (`size * (0.5 + bass)`); a node view of the reaction wires; "old strokes follow
   the edited brush" switch; faster vector drawing if shows need it.

## 9. Questions for Jacob

1. **List or patcher for v1?** Proposed: list, with wires next to each slider, and a patcher
   view of the reaction wires in v2. Or the patcher from day one (about one extra session).
2. **Name:** "Brush Lab"? "Inkwire" (the Kinseam side of it)? Something else?
