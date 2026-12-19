# Clips: recorded drawings you fire from a pad - design

Date: 2026-12-19. Status: written, awaiting Jacob's approval.

## Intent

Jacob performs Kinseam live with a DJ. He wants a vocabulary of his own drawings - a logo, an eye,
a wave - that he draws once, keeps, and fires during a set from a MIDI pad. Firing one draws it again
at the pen's (or mouse's) spot, smaller than the canvas, at a speed he sets on a slider or instantly,
with the same strokes **and the same brush animations** it had when he drew it. He keeps drawing
while it draws. A clip fired while recording a Song becomes part of the song.

Success: in a set, Jacob points at a spot, hits a pad, and his logo grows there, animating like the
original, while his other hand keeps drawing - and the same moment comes back when the song plays.

## Goals

- Record a clip: everything drawn between Record and Stop, with brushes, their settings, colours,
  style, line weight and timing.
- Fire a clip from a MIDI pad, the Clips window, a Song, or Claude (MCP).
- Placed at the pen's spot, scaled as a whole picture (lines thin out with it), at a size from a
  slider.
- Speed from a slider: as drawn up to 16x faster, plus Instant (lands at once).
- Brush animations keep running in the clip (Pulse Shapes' dots march, Glitter twinkles), and react
  to the music playing now.
- Draw live at the same time; several clips can run at once.
- Clips inside Songs: firing while recording a Song records "this clip, here, this size and speed";
  playback fires it again; jumping into a song lands earlier clips at once.

## Non-goals

- Editing a clip's strokes after recording (re-record instead).
- Clips that loop forever on their own (fire it again).
- A clip changing the canvas background, Motion, Effects or Scenes.

## Anti-goals (a failure even if it works)

- A clip changing the brush, colours or settings Jacob is holding.
- A clip stuttering or blocking his live stroke.
- A clip that can't be cleared or undone.

## Approaches considered

- **A. Replay the finished strokes as shapes.** Simple and safe, draws alongside anything, but the
  brush's own animation is frozen.
- **B. Replay the pen through the real brush, like Songs.** Full animations, but the real brush has
  one pen: the clip and Jacob take turns, one clip at a time, and it fights a Song's own pen.
- **C. Each clip runs private copies of its brushes.** Full animations and drawing together.

Jacob picked A with clips in songs, and asked to keep animations too. Kinseam's live brush preview
already runs a private copy of any brush (AlcPreviewSandbox: own canvas, own timers, same music,
shared static fields swapped in and out on the Swing thread), which makes C much cheaper than first
estimated. **Chosen: C, built on the preview sandbox, with A as the fallback** for any brush that
can't run as a copy (today only MidiBrush) or fails to start: those strokes replay as recorded
shapes, without their own animation.

## The design

### What a clip holds (a `.kclip` text file in a `Clips` folder next to Kinseam)

- A name and the recorded size (the clip's bounding box when recorded).
- Strokes in order. Each stroke: the brush name, a snapshot of the brush's settings (its plain
  fields, the same set the preview copies), affects on, colour, second colour, alpha, style, line
  weight, blend, and its pen events (press / drag / release, x, y relative to the clip's centre,
  pressure, pen type, ms since the clip started).
- The finished shapes, for the fallback.

### Recording

- **Record clip** (Clips window, a MIDI pad, MCP) starts; Stop ends and asks for a name.
- Only real pen strokes count. A Song or clip playing meanwhile is not recorded into it.
- Pauses longer than 2 s between strokes are shortened to 2 s.
- A clip with no strokes isn't saved.

### Firing

- Place: the pen's position over the canvas; if the pointer is outside the canvas, the last
  position it had over the canvas; failing that, the centre.
- Size slider: 10-100% of the recorded size (default 40%). Speed slider: 1x-16x, last notch Instant
  (default 2x). Both are ordinary controls, so MIDI knobs, Modulation, Scenes and Sets work with them.
- Each stroke runs on a private copy of its brush, set from the stroke's snapshot (never from the
  brush Jacob is holding). The copy draws at full recorded size; the clip's placement
  (translate + scale) is applied when drawing, composed with Motion's carry, so the picture scales
  as a whole.
- The clip's shapes live on the real canvas (as one undo step), so Clear, Undo, Motion, Reactions,
  Effects, Spout and saving see them like any stroke. The copies keep animating them until they are
  removed; a copy is let go once all its shapes are gone.
- At most 8 clips animate at once. Firing a ninth stops the oldest one's animation (its strokes stay,
  still). Instant clips count once they land.
- Instant: all pen events at once; brushes that care about drawing speed see a very fast stroke.

### In the Clips window (Session > Clips...)

- The list of clips with a small picture each, Record / Stop, Fire, Learn pad, Rename, Delete,
  and the Size and Speed sliders.

### Songs

- Firing a clip while recording a Song adds one action: clip name, where (as fractions of the
  canvas), size, speed.
- Playback fires it; seek / play-from lands clips before that point at once.
- A song whose clip file is missing skips it and says so once in the status.

### Sets, MIDI, MCP, docs

- Sets (`.kset`) carry the Clips folder like Songs and Scenes.
- MIDI map: a learnable "Clip: <name>" pad per clip, plus Record clip.
- MCP: a `clips` tool (list, record, stop, fire with name / x / y / size / speed, delete).
- MANUAL: a Clips section in "Getting ready for a show"; PROJECT-NOTES entry.

## Left to the builder

- Where exactly the placement transform lives on AlcShape and how it composes with carry.
- How copies' shapes move onto the real canvas and stay in step with Clear / Undo / trails.
- The file layout of `.kclip`, the Clips window layout, and picture thumbnails.
- How the cap of 8 is enforced.
