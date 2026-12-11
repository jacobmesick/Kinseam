# Kinseam project notes

Working notes for building and maintaining Kinseam: how it's put together, how to build and
ship it, recent decisions, and the to-do list. Kept up to date as work happens.

## The setup

- Kinseam is a fork of Alchemy (karldd/Alchemy), used for live visuals at DJ shows.
  Output goes to Resolume Arena over Spout; it's played with a pen tablet and MIDI.
- Main PC: Windows, RTX 5090. Install folder: `C:\Users\jacob\Alchemy2\Kinseam`.
- GitHub: https://github.com/jacobmesick/Kinseam (branch `master`). The repo used to be
  `Alchemy-2.0`; GitHub redirects the old address.
- First live show with Kinseam: 2026-12-05. It went well, with a few FPS dips.

## Building

- Java Swing app, compiled with `--release 8`, run on JDK 25.
- Source files are ISO-8859-1 (latin-1). Scripted edits must read and write latin-1.
- `./build.sh` builds `dist/Kinseam.jar`.
- `./build-module.sh modules-2.0/<name> <outdir>` builds one brush/affect zip.
- The launcher (`Start Kinseam.bat`) runs:
  `javaw --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -jar Kinseam.jar`
  from the install folder, so it finds `lib`, `modules`, `shapes` and `textures`.
- Native libraries in `lib`: `spoutbridge.dll` (Spout), `jpen-2-2-64.dll` (pen pressure) and `lwjgl` (GPU).

## Shipping an update

1. Put `Kinseam.jar`, changed module zips (in `modules\`) and `notes.txt` in
   `C:\Users\jacob\Alchemy2\Kinseam\update\`.
2. In Kinseam: **Help > Install update and restart**. Backups go to `update\backups`.
3. Commit and push to `master`.

**Full install:** `tools/installer/` builds `Kinseam-Setup-<version>.exe` with NSIS. It bundles a
Windows Java runtime, so nothing else needs installing. Releases are on the GitHub Releases page.

## Testing (Claude's test harness)

- Runs headless on Xvfb `:99` with software OpenGL (about 9 FPS), so speed and Spout can't be
  tested there.
- The harness is driven by sending commands such as `create N`, `color RRGGBB`, `color2`, `clear`,
  `list`, `shapecols`, `outshot`, `penstate` and `bgimg`, plus scripted pen strokes.
- `-Dkinseam.gpuDebug=true` logs GPU cache activity.

## How key pieces work (for future fixes)

- **AlcFrameClock** drives all timers. After the timers, step 1b runs `AlcReactions.frame(now)`.
- **GPU renderer (AlcGpu):** shapes that haven't changed for 12 frames are cached, keyed on
  `AlcShape.changes`. Anything that edits a shape's path must bump `changes`. Missing this
  caused the "stroke freezes after Clear with Effects on" bug.
- **Undo (AlcHistory):** one undo/redo for strokes, colours, swatches, background, clear (5 kept),
  flips, brush choice, affects, Style, Over, Line Weight and every slider, toggle or list
  changed by hand. Changes within 1.2 s merge into one step.
- **Two colours (AlcTwoColour):** W swaps them. Brushes with Start/End use colour 1 as Start and
  colour 2 as End.
  - **Rule:** an animated brush must store Start/End on each stroke when it's drawn and never
    recolour old strokes from the live colours. Inchworm, Pulse Shapes and Gradient Trail
    were fixed for this on 2026-12-07.
- **Reactions (AlcReactions):** 12 music reactions available to every brush, each with a
  "follow live" or "keep per stroke" option.
- **Shape modes (AlcGeometry):** Freehand, Click Polygon and Straighten, set from the toolbar Shape
  button or G.
- **Texture Fill:**
  - Picture grids for choosing textures.
  - Fit Repeats and Blend Seams for custom patterns.
  - Opacity Strength, inverse options, separate scales, and a gradient between the two colours.
- **Background image:** "Only on My Screen" (on by default) keeps it out of the Spout output.
- **Brush preview sandbox:** code that draws during a preview must use the preview's canvas,
  not `Alchemy.canvas` (`AlcStrokeRecorder.canvasNow()`).

## Counts (2026-12-07)

33 brushes and 13 affects, plus Inchworm (added 2026-12-07 in a separate session).

## Decisions

- Performance: don't rewrite in Rust for now. Instead:
  1. Profile a show-like set (about 1 session).
  2. Try Java's low-pause memory collector, generational ZGC (about half a session).
  3. Only then move the heaviest brush maths or Spout to native code (2–4 sessions).
- A Rust and wgpu rebuild (25–40 sessions) only makes sense if the Mac and web versions
  become a priority.

## To-do list (with rough sizes)

- **Kinseam MCP inside Kinseam:** local only and off by default. Would let Claude draw, change
  brushes and settings, take screenshots, read logs, and check Spout and MIDI on the real PC.
  About 1 session, plus half a session for the Spout/MIDI checks.
- **Right-click to change the second colour:** about half a session.
- **Performance profiling and ZGC:** about 1.5 sessions.
- **Auto-recordings as a watchable animation:** 1–2 sessions.
- **Full beginner manual:** 3–4 sessions.
- **Motion button:** make it do more.
- **Mac port:** 3–5 sessions, using Syphon instead of Spout.
- **Web version:** a demo is 2–4 sessions; a full rebuild is 15–25.
- **Kinseam Player:** a self-playing mini Kinseam that plays recorded sessions in sync with
  the DJ's recording. 2–3 sessions, plus 1 for live stream sync.

Offered, not yet asked for:
- Limit how many strokes react at once.
- Pen timing diagnostics.
- Colour images in Texture Fill keeping their own colours.
