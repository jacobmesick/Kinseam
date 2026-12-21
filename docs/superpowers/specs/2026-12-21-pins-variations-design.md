# Brush Lab: pins and variations

Status: draft for Jacob's review (2026-12-21). Nothing built yet.

## Intent

The Brush Lab is where a brush is designed; the toolbar is where it is played. Today the toolbar
shows the same handful of controls for every Lab brush (Size, Reaction, Fill, Fill angle, Rows, Gap,
Outline, Steps), and presets save only those. Both miss what makes each brush itself.

- **Pins** let each brush choose which of its own settings to put on the toolbar, so the knobs you
  play are the ones that matter for that brush (Gradient start for a Follow shape brush, Grain X
  for a textured fill).
- **Variations** are named versions of one brush: "Up tempo" and "Smooth jazz" (less jaggy) of
  the same base look. A variation stores only what differs from the base, so improving the base
  improves every variation.

Jacob's words: "here is a brush that makes this base style but here are variations for an up tempo
song and a variation for smooth jazz that is not so jaggy."

## Goals

- Up to 8 pins per brush. The first 4 sit on the toolbar after Size and Reaction; the rest open
  from a small **More** arrow at the end of the toolbar. Every pin can be learned to a MIDI knob and
  modulated, like any toolbar slider.
- Variations of any setting, colour, wire, pin or toolbar value, saved inside the brush's own
  file, so sending one file to a friend sends the variations too.
- Switching variations by hand (brush list, MIDI pad) and, opt-in, from Scenes and Songs.
- Automatic switches never touch the stroke being drawn, and a **Hold** toggle stops them altogether
  while you are in the zone.

## Non-goals

- The built-in classic brushes (not made in the Lab) keep their presets exactly as they are.
- No song recognition: automatic switches come from Songs and Scenes you set up, not from
  guessing what is playing.
- The sketchbook (saving each try on Clear, starring and tagging) is a separate design; this one
  only leaves room for "a starred try becomes a variation".

## Anti-goals (a failure even if it works)

- A switch that changes a stroke halfway through, or changes the brush while Hold is on.
- Old Songs, Scenes, MIDI pads or presets that stop working.
- A brush file that a Kinseam without this feature can no longer open as the base brush.

## Approaches

| | How | Trade-off |
|---|---|---|
| **A. Overrides in the brush file** (picked) | The brush file gets one section per variation listing only the settings it changes. | One file to share; base improvements flow through; needs a small "changed from base" marker in the Lab. |
| B. Variations as separate brush files linked to a parent | Each variation is a full copy with `parent = Silk Ribbon`. | Simple to build, but copies drift apart from the base, and sharing needs several files. |
| C. Grow presets to hold Lab settings | Keep presets in preferences, add recipe values to them. | Reuses the preset menus, but presets live in the computer's preferences, not the brush file, so they don't travel; two places to look for one brush's looks. |

A keeps one brush in one file, and it is the only one where improving the base carries into
every variation.

## The design

### Pins

- In the Brush Lab, **right-click any setting > Pin to the toolbar** (or a small pin icon beside
  it). Right-click again to unpin. The pinned settings show in pin order in a **Pins** row at the
  top of the Lab, where they can be dragged into a new order.
- On the toolbar each pin shows its setting's name, with the layer when the brush has more than one
  ("L2 Gradient start"). Size and Reaction stay first.
- A pin sets the setting for **strokes you draw next** (like Steps and Fill today); wires on it
  still multiply it. Live strokes already on the canvas keep their own values, so a knob turn
  never jumps finished work. (Reaction keeps its current meaning: it scales Live wires on all
  strokes.)
- A pin's toolbar value is the brush's value until you move it; moving it is a live change, not an
  edit to the brush. **Save** in the Lab (or "Save to the variation" from the pin's right-click)
  keeps it.
- Brushes with no pins show only Size and Reaction plus the existing fill controls, and a faint
  "Pin settings in the Brush Lab" hint. Built-in Lab brushes ship with 2-4 sensible pins each.
- Saved in the brush file as `pins = L1.gradstart, path.rough, L2.grainx`.

### Variations

- The brush file keeps the base as today. Each variation follows as a section:

  ```
  [variation Smooth jazz]
  path.rough = 0
  path.jitter = 2
  L1.colour = inward
  toolbar.steps = 32
  ```

  Any key the base can hold (settings, colours, gradients, alternates, wires, pins) plus
  `toolbar.*` for the brush's toolbar values (Size, Reaction, Steps, Fill and its angle, rows and
  gap, Outline). A key not listed comes from the base. An older Kinseam reads the file as the base
  and ignores the sections.
- **In the Brush Lab** a **Variation** drop-down at the top: *Base*, each variation, *New
  variation...*, *Rename...*, *Delete*. With a variation chosen, every change goes into that
  variation; changed settings show a small gold dot, and right-click > **Use the base value**
  clears one.
- **In the brush list** variations show under their brush, where presets show today, with the
  gold dot on the one in use. *Save as variation...* replaces *Save as preset...* for Lab brushes;
  it takes the toolbar's current values (including moved pins) into a new variation.
- **Selecting** is brush + variation. Switching variation resets moved pins to the new variation's
  values; until then a knob you moved wins.

### Switching from pads, Scenes and Songs

- **MIDI pads** learn a variation like they learn a preset today.
- **Scenes** can name one: `brush = Silk Ribbon` plus `variation = Smooth jazz`. **Songs** record and
  play variation changes like brush changes.
- **Never mid-stroke:** a switch that arrives while the pen is down waits for pen-up. Strokes
  already take their settings at pen-down, so nothing already drawn changes.
- **Hold** (a toolbar toggle, a key, and learnable to a pad): while on, brush and variation changes
  from Scenes and Songs wait; the toolbar button glows softly when one is waiting, and the last
  one waiting is applied when Hold is turned off. Hold covers the brush and variation only:
  colours, Motion and the rest of a Scene still apply.

### Presets, and what happens to existing ones

- Classic brushes: no change.
- Lab brushes: existing presets keep loading (menus, pads, Songs that call them). The brush list
  offers **Turn presets into variations** once per brush, which copies each preset's toolbar values
  into a variation of the same name and repoints pads, Scenes and Songs. Nothing is turned
  into a variation without asking.

## Testing

- Recipe: pins and variation sections read, round-trip, ignore unknown keys; a file with sections
  still opens as the base in the older reader path; overrides apply over the base and fall back.
- Lab window: pin and unpin, pin order, the Variation drop-down, gold dots, Use the base value.
- Toolbar: pins appear in order (4 + More), labels, MIDI learn and modulation on a pin.
- App: a pin change affects the next stroke only; a Scene switch while the pen is down waits for
  pen-up; Hold queues and applies the last waiting switch; Turn presets into variations keeps pads
  working.

## Open for Jacob

1. When you move a pinned knob, should **live strokes** follow it (like Reaction does), or only the
   next strokes? The design says next strokes only.
2. Should **Hold** also hold a Scene's colours, or only the brush and variation (as written)?

## Left to the builder

Exact toolbar layout of the More pop-out, the pin icon's look, and the default pins for each
built-in Lab brush.
