# Kinseam Player (phase 19)

Designed with Jacob, 2026-12-12. Roadmap: "Kinseam Player" and "auto-recordings as a
watchable animation" (section 3.6 and the PROJECT-NOTES to-do list).

## Why

Recorded Songs are performances the audience can watch: playback draws them again through
the brushes, which react to whatever music is playing, like the Winamp generators people
watched for hours. Jacob's VJ friend wants to run them without learning Kinseam: push a
MIDI pad and let a song play, push another and the screen clears and the song he picked
plays. Everything at his fingertips, nothing to dig through during a show.

Success: the friend runs a night from one small window and a MIDI controller, sends it to
Resolume over Spout, and never opens the Songs window, the toolbar menus or the timeline
editor.

## Goals

- One **Player window** (Session > Player...): his songs in an order he arranges, a pad for
  each, and a few switches.
- **Play a song by pad.** It starts right away when it is the first one; when a song is
  already up, the clear happens first (below).
- **When a song ends, the picture stays** until he decides otherwise.
- **Auto-play** (switch): when a song ends, the next one in his order starts.
- **Clear between songs** (switch) with a **style**: *Fade* (the old picture dissolves over
  1, 2 or 4 bars while the next song starts drawing) or *Cut on the beat* (wait for the next
  bar line, cut there). Both start on the next bar line.
- **Loop** (switch): after the last song, auto-play goes back to the top. Off: the end of the
  list holds the picture.
- **Arrange:** drag rows to reorder (and Up/Down buttons for the keyboard).
- **Control pads**, each learnable by right-click like every Kinseam control: Next, Stop,
  Clear, Auto-play on/off, Spout on/off.
- **Spout** from the Player: an on/off switch (the same switch as the toolbar's Spout button,
  kept in step) and a *Spout options...* button that opens the existing Spout options window
  (transparent, premultiplied alpha, 1920x1080, FPS, receive). No second copy of the options.
- The order, the switches, the style and the fade length are **saved** and **travel in Sets**
  (`.kset`).

## Non-goals

- No new program, launcher or "Player mode" without the toolbar (possible later if even the
  window is too busy for him).
- No audio playback: Kinseam still listens to live sound. Starting a song together with a
  DJ recording stays the existing Resolume OSC trigger in the Songs window.
- No recording, editing or overdubbing from the Player; the Songs window keeps all of that,
  unchanged.
- Live-stream sync (the old to-do's "+1 session") is not part of this.

## Anti-goals (a failure even if it works)

- Anything in the Player that can start a recording or change a song file.
- A clear the audience sees as a glitch: a flash, a frame of the old picture coming back, or
  the new song's first strokes being faded with the old picture.
- Pads that only work after the window has been opened once.
- Breaking the Songs window: its own pads, its *Play the next song when one ends*, start
  modes and editor behave as today.

## How it works today (what this builds on)

- `AlcSongs` plays a song by `cue(song)`; `tick()` applies actions on time; at the end it
  calls `stopPlaying()` and, if `autoNext`, a single `onFinished` hook, which the Songs
  window uses to step to the next song alphabetically.
- Each song already has a hidden MIDI pad (`Songs/Play <name>`, registered at startup by
  `AlcSongsPanel.get()`), which cues the song without clearing.
- `AlcTint.fade(shape, f)` fades a stroke on top of whatever the brush does to its colour
  (Stroke Budget uses it); `AlcAudioClock` gives the bar grid (`ticked(1, last)`), always
  with a tempo (OSC, locked/tapped, detected, else 120).
- `AlcSets` saves the Preferences nodes listed in `NODES` and reloads them on open.
- Spout: `AlcSpout` (start/stop/isOn) and `AlcSpoutPanel` (options), opened from the
  toolbar button's right-click.

## Approaches considered

1. **A new Player window built on Songs** (chosen). Small own window; starts songs through
   `AlcSongs`; the Songs window stays as it is.
2. *A Player tab in the Songs window.* Less new code, but he would work next to recording
   and overdub, which is the complexity he wants to avoid.
3. *A separate Player launch mode* (canvas + Player only). Simplest to look at, but a second
   way of starting Kinseam to maintain, and it hides the brushes he may want to draw with.

Jacob picked 1.

## Design

### The window

```
 Player                          [Auto-play] [Clear between: Fade v  2 bars v] [Loop]
 >  1  Opening drift      3:12   pad 36
    2  Frost build        2:40   pad 37      (up next)
    3  Silk drop          4:05   pad 38
 [Next] [Stop] [Clear]                  [Spout ON]  [Spout options...]
 Playing "Opening drift" - 1:05 left - next: "Frost build"
```

- Rows: number, title, length, the learned pad (or nothing). The playing row is marked; the
  next song auto-play will start is marked *up next*.
- Double-click or Enter on a row plays it (same as its pad). Right-click a row: *Play*,
  *Learn MIDI pad...*, *Skip in auto-play* (a tick; skipped rows are greyed and auto-play and
  Next pass over them, a pad still plays them).
- Every song in the Songs folder is listed. Songs new to the folder join at the bottom;
  songs whose file has gone disappear (their place in the order is forgotten).
- The status line says what is playing, time left, what is next, and when a clear is waiting
  for the bar ("Clearing on the next bar...").

### Playing, clearing and the bar

- **Play a song** (row pad, double-click, Next, auto-play):
  - The canvas is empty, or Clear between is off: the old song stops and the new one starts
    now (with Clear off, it draws over the picture: his choice).
  - Clear between is on and the canvas has a picture (from a song or drawn by hand): wait for the next bar line. Then
    - *Cut on the beat*: clear the canvas and start the new song at that moment.
    - *Fade*: start the new song at that moment and fade everything that was on the canvas
      at that moment out over 1, 2 or 4 bars (`AlcTint.fade`), then remove those strokes.
      Strokes the new song draws are never faded.
  - Pressing another song while one is waiting for the bar replaces the waiting choice.
- **Clear pad:** stops the song and clears with the chosen style (on the next bar; Fade
  fades over the chosen bars). With Clear between set to off, the Clear pad still clears: a
  cut on the next bar.
- **Stop pad:** stops the song; the picture stays.
- **Next pad:** plays the next song in the order (skipping skipped rows; with Loop on, after
  the last comes the first; with Loop off, Next on the last song does nothing).
- **Song ends:** the picture stays. With Auto-play on, the next song plays as above (so with
  Clear between on, the change lands on the next bar).
- Songs started from the Player always start right away (or on the bar, above), whatever the
  Songs window's start mode (Go / first sound / OSC) is set to.
- The Player and the Songs window share `AlcSongs`. Whichever started the song owns what
  happens at its end: a Player song's end goes to the Player (auto-play), a Songs-window
  song's end to the Songs window (its own auto-next), never both. Playing a song from either
  one stops the other's song.

### Pads and keys

- Each song: `Player/Play <file name>` (new keys, so the Player's pads use the clear; the
  Songs window's own `Songs/Play <name>` pads keep working as today).
- Controls: `Player/Next`, `Player/Stop`, `Player/Clear`, `Player/Auto-play`,
  `Player/Spout`. Registered at startup, so pads work before the window is opened.
- MIDI pads learned in the Player show in the MIDI window like the rest and are in Sets.

### Saved state

A Preferences node `player`: the order (file names), skipped files, Auto-play, Clear between
(on/off), style (Fade / Cut on the beat), fade bars (1/2/4), Loop. Added to `AlcSets.NODES`
so it travels in Sets; opening a Set refreshes an open Player window.

### MCP

A `player` tool (list, play, next, stop, clear, set switches, order) so Claude can drive
and test it, like `scenes` and `echoes`.

## Constraints

- Java, ASCII-only sources, Swing thread for all canvas and shape changes (`AlcTint` is
  Swing-thread only).
- No change to the `.kinseam` song format.
- Undo: a Player clear is one undo step like the toolbar Clear (a fade's removal included).
- Brushes with live motion keep working through a fade: `AlcTint` multiplies on top of what
  the brush sets.

## Left to the builder

- Window layout details, sizes and wording beyond the sketch.
- How the "owner" of a playing song is tracked in `AlcSongs` (e.g. a listener per owner
  instead of the single `onFinished`).
- How a fade's strokes are removed at the end (one quiet step, not an undo per stroke).
- What happens if the canvas is cleared by hand (toolbar Clear) during a fade: the fade simply
  ends.

## Testing

In-app MCP checks (demo drum loop) with three short test songs written to the Songs folder:
order and arrange; a pad plays; the picture stays at the end; auto-play goes to the next;
Cut lands on a bar line (time from press to clear < one bar, clear within ~50 ms of a bar);
Fade: the old picture's lit pixels fall over the bars while the new song's grow, and the old
strokes are gone after; skip and Loop; Stop holds; Clear; Spout switch in step with the
toolbar (dry run); pads registered before the window opens; state survives a restart and a
Set round trip; the Songs window's own auto-next still works.
