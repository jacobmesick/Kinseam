# Brush Lab: design (draft for Jacob)

Status: **draft, nothing built.** Waiting on Jacob's answers at the end, and on the Ink Wire
notes from the earlier chat (the share link can't be read from here).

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

## 2. The idea in one line

A **Kinseam brush becomes a recipe**: up to four **layers** of marks, each with **settings**,
and any setting can have **wires** from the pen, the music, time or chance. You build it in a
**Brush Lab** window, try it on the canvas as you go, and save it; it shows up in the brush
list like any other brush, with its own sliders.

## 3. A recipe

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

## 4. The Brush Lab window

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

- **List, not a node graph, for v1.** Wires sit right next to the slider they move. It's
  quicker to read in a dark room mid-set, and nothing to untangle. A node view can come later
  over the same recipe if you want it.
- You try the brush **on the real canvas** with the music playing; every change shows on the
  next stroke (Live wires show at once on strokes already drawn).
- **Templates** to start from: Ribbon, Neon Lines, Dot Trail, Confetti, Ink Brush, Garland.

## 5. Inside Kinseam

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
- Speed: CPU drawing like today, with a cost guard (marks per frame) so a heavy recipe can't
  sink a show. GPU drawing is a later step.

## 6. Phases

1. **v1 (about 3 sessions):** the recipe format and engine; Ribbon, Lines, Dots, Stamps
   (built-in shapes); Smooth, Jitter, Wave, Taper; wires from pen, music, time and chance;
   colour rules; the Lab window; save/load/share; 6 templates; MCP tools; tests and manual.
2. **v2 (2-3 sessions):** Copies and Sparks; stamps from a shape you draw; formulas for those
   who want code (`size * (0.5 + bass)`); a node view; GPU drawing.

## 7. Questions for Jacob

1. **Ink Wire:** please paste the earlier chat (or its main points). If it's a wiring idea,
   it probably becomes the "wires" here, and its name could be the feature's name.
2. List with wires next to sliders (proposed), or do you want a node graph from the start?
3. Name: "Brush Lab"? "Ink Wire"? Something else?
4. Anything in the v1 list you'd swap for something from v2?
