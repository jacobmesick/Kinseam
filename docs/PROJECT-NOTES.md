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

**Through GitHub Releases (from 2026.12.21.32):** each release carries the installer zip,
`Kinseam-update-<version>.zip` and its `.sha256` (from `tools/release/make-update-zip.sh`), and a
tag `v<version>`. Kinseam's **Help > Check for updates** reads
`api.github.com/repos/jacobmesick/Kinseam/releases/latest`, offers a newer version with the
release text as its notes, downloads the update zip, checks its SHA-256, unpacks only
`Kinseam.jar`, `modules/` and `lib/` into `update\` and runs the install-and-restart below. Steps:
`tools/release/RELEASING.md`. Code: `AlcUpdateFeed` (feed, versions, checksum, unpack; no Swing),
`AlcUpdateCheck` (menu, start-up note once a day, progress window). Tests: `UpdateFeedCheck`,
`tools/tests/update_feed.sh` (a local server stands in for GitHub). Releases are made on Tron with
`gh` (Jacob's login; Claude's commands can't use it, so Jacob pastes the `gh release create` line).

**By hand:**
1. Put `Kinseam.jar`, changed module zips (in `modules\`) and `notes.txt` in
   `C:\Users\jacob\Alchemy2\Kinseam\update\`.
2. In Kinseam: **Help > Install update and restart**. Backups go to `update\backups`. (With nothing in
   the folder this item runs Check for updates instead.)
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
  colour 2 as End. Right-click (control-click on the Mac, `AlcTwoColour.isSecondClick`) a colour in the
  colour drop-down sets colour 2; right-click its selector button picks colour 2 in a chooser. The
  background drop-down ignores this. Palette window: right-click > Use as second colour.
  Test: `TwoColourCheck` (in output.sh).
  - **Rule:** an animated brush must store Start/End on each stroke when it's drawn and never
    recolour old strokes from the live colours. Inchworm, Pulse Shapes and Gradient Trail
    were fixed for this on 2026-12-07.
- **Reactions (AlcReactions):** 12 music reactions available to every brush, each with a
  "follow live" or "keep per stroke" option.
- **Bright and Change (AlcAudioSpectrum, added 2026-12-11):** two more music sources.
  - **Bright** (`getBrightness()`, `getCentroidHz()`): the spectral centroid, on a log scale
    from 250 Hz (0) to 5 kHz (1). It holds its value in silence.
  - **Change** (`getFlux()`): spectral flux from 40 Hz to 16 kHz, auto-gained. It rises in
    about 20 ms and falls more slowly.
  - Both follow the shared Smoothing setting, and are offered in Listens to, the Reactions
    band lists and the MCP `audio_status` tool.
  - **Rule:** `AlcMusic.LISTEN` is stored and compared by index. Only add new sources at
    the end (use the `AlcMusic.BRIGHTNESS`-style constants, not bare numbers).
- **Modulation (AlcModulation, added 2026-12-11):** right-click any brush slider and choose
  *Modulate...*. A source (any Listens-to source or a tempo Wave of 1 beat, 1 bar, 4 or 16 bars)
  moves the slider around its **home** by up to Depth % of its range, with Smooth.
  - It runs as frame-clock step 0, before the brushes' step. It costs nothing when no slider is
    modulated, and about 0.05 ms per slider on the slow test box.
  - Brushes read their sliders, so the slider itself moves. A gold tick (`AlcSliderCustom`
    ghost) shows the home.
  - Anything that moves a slider from outside (a hand drag, MIDI, a preset, a song, undo,
    Claude) sets a new home. This is detected because the value differs from the last one
    written.
  - **Kept clean:** the moves are not recorded into Songs (`AlcToolBarSubSection.watchForSongs`
    checks `AlcModulation.isApplying()`) and don't restart the preview. Song snapshots,
    presets and undo all keep the home (`homeValue()`, the ghost).
  - Bindings are kept by source *name* in Preferences `org/alchemy/modulation`, so new sources
    never shift them. A binding to an unloaded brush waits until that brush is loaded.
  - The MCP tool `modulation` lists, sets or removes bindings; `list_controls` shows
    `modulated_by` and `home`.
  - **Limits:** only sliders can be modulated (not toggles or lists). Brushes that read a slider
    only for *new* strokes change only new strokes.
- **Shape modes (AlcGeometry):** Freehand, Click Polygon and Straighten, set from the toolbar Shape
  button or G. Round 3 added Curve, Circle, Ellipse and Arc (`AlcShapeGesture`: a pure gesture class
  - press/drag/release/keys in, a guide and the finished points out - tested headless by
  ShapeGestureCheck and with a real mouse by tools/tests/shapes.sh through java.awt.Robot). The
  points are traced for the brush like the other modes. Curve handles are a point's way out; the
  way in is the mirror, so dragging a middle point makes an S, as in a pen tool. MCP strokes are
  fed as a song and always draw freehand; the new modes are only for the person's own pen.
- **Texture Fill:**
  - Picture grids for choosing textures.
  - Fit Repeats and Blend Seams for custom patterns.
  - Opacity Strength, inverse options, separate scales, and a gradient between the two colours.
- **Background image:** "Only on My Screen" (on by default) keeps it out of the Spout output.
- **Brush preview sandbox:** code that draws during a preview must use the preview's canvas,
  not `Alchemy.canvas` (`AlcStrokeRecorder.canvasNow()`).

## Kinseam MCP (added 2026-12-11)

See [MCP.md](../MCP.md) for users.

- **`AlcControl` (core):** the in-app server. It listens on 127.0.0.1 (port 47821, or any free
  port) and writes `mcp/port.txt` and `mcp/token.txt`. The protocol is one JSON line per request:
  `{token, tool, args}` returns `{content, isError}`.
  - Tools run on the Swing thread with a 60 s limit. If a modal dialog blocks them, Claude gets a
    "busy" error instead of hanging.
  - Windows that may be modal (Spout, Layers, MIDI, Preferences, Shortcuts) and menu commands open
    *later*, so they never block the reply.
  - Drawing runs off the Swing thread and feeds pen events through `AlcSongs.feedExternal`
    (pressure included), paced in time like a hand.
  - Polygon shape mode is switched off quietly while drawing.
  - **Controls:** every control key comes from the MIDI map's registry plus each brush section's
    controls. Lists aren't MIDI-mappable, so they come from the sections. A brush's controls only
    exist once it has been loaded; `ensureLoaded` selects it and goes back.
  - **Screenshots:** drawn by Kinseam itself (`paintForOutput` for output, `paintComponent` for
    canvas, `printAll` for window), never copied off the screen, so they work when the screen is
    asleep or covered.
- **`org.alchemy.mcp.KinseamMcp`:** the stdio MCP server (JSON-RPC, protocol 2025-06-18,
  2025-03-26 and 2024-11-05). It forwards calls to the app. `start_kinseam` launches Kinseam with
  `-Dkinseam.mcp=true` and logs to `kinseam-log.txt` / `kinseam-err.txt`.
- **`McpTools`:** the 36 tool schemas and descriptions.
- **`Json`:** a small JSON reader and writer with no libraries.
- **`Setup`:** `install` / `uninstall` / `show`. It edits every Claude Desktop config it finds:
  - `%APPDATA%\Claude`
  - `%LOCALAPPDATA%\Claude-Data\*`, which is where Jacob's PC keeps it
  - MSIX Packages
  - macOS and Linux paths

  It keeps a `.kinseam-backup` copy beside each config and writes the `mcp/enabled` flag.
- **Turning it on:** the menu (Help > Let Claude Control Kinseam) sets the
  `org/alchemy/mcp enabled` preference. The default is on if the `mcp/enabled` flag exists.
- **Installer:** the "Claude MCP" component runs `Setup install`; the uninstaller runs
  `Setup uninstall`.
- **Sources:** keep them ASCII. They are compiled as ISO-8859-1, so a literal non-ASCII character
  breaks; use `(char) 0xFEFF`-style codes instead.

## Counts (2026-12-07)

33 brushes and 13 affects, plus Inchworm (added 2026-12-07 in a separate session) and Vector Glitch
(affect, 2026-12-11) and Mycelium (brush, 2026-12-11; keeps a spatial grid of its own hyphae plus
points sampled from other strokes at each release, so tips can seek them). Vector Glitch rebases onto a stroke whenever another brush changes its path
(Circuit Trace keeps rebuilding live traces), so it must not treat a foreign setPath as "let go".

## Topography (2026-12-11)

Each stroke is a `Map`: gaussian splats along the stroke (sigma = Spread, weights make a long
ridge about 1 high, a tap starts as a summit of 1) on a grid aligned to one shared lattice
(cell from Detail). Base height = own + the own heights of overlapping maps + terrain (other
brushes' strokes, sampled at each press, one fixed width for all maps so neighbours agree)
times the land under it. Each lattice point belongs to the map with the highest own height
(ties: older), so every cell is drawn once and lines meet across maps. Only the patch a new
sample reaches is worked out again (dirty rectangles); each map keeps a list of the cells it
draws and the points they need, so a frame costs about the land covered, not the stroke
count. Per frame: v = base x (1 + rough x noise) x bass scale, marching squares at levels
(q - phase) / (lines + 1); line q with q % 5 == 0 goes to the heavier shape. Phase (Flow,
kick) and scale are shared by all maps. Undone maps are kept (marked absent) so Redo gives
their land back. Freeze stops the motion; a frozen map still redraws when its land changes.
Measured: 10 overlapping strokes, Detail 10, Flow and Rough 100: 9.7 ms a frame (59 fps);
Detail 6: 6.2 ms.

Blend (2026-12-19): the owner-per-cell rule drew each cell wholly in its owner's colour, so
where two colours met the switch followed the lattice (a staircase). Now each grid point also
keeps a mixed colour: the own colours of every map with land there, weighted by own height to
the power p = 1 + 12 (1 - Blend/100)^2 (Blend 100: linear, a wide fade; low: quick; 0: off, the
old hard switch). At the seam both maps' weights are equal, so the hand-over is invisible. Each
map has STEPS = 8 colour steps (a minor and an index shape each, all made at the press so one
undo takes them); after each rebuild the drawn cells' colours (mean of their four corners) are
sorted into steps picked farthest-first from the stroke's own colour, and the steps' shapes are
recoloured. Steps closer than 6 (sum of RGBA differences) are not made. Test:
tools/tests/topography.sh.

## Moire (2026-12-11)

Each stroke is a `Band`: a distance-to-stroke grid (samples every 3 px) on a grid of 4-10 px
(spacing x 1.3: straight lines trace exactly on any grid, so coarse is fine). The bottom set
is the contour lines (at whole numbers + 0.5) of a field - Lines: distance across the
stroke's main direction; Rings: distance from its middle; Follow: distance to the stroke -
traced once per change. The top set is the same field seen through a small move, every frame
(Lines turn about the middle, Rings shift their centre, Follow stretches its spacing and rolls).
Pieces are clipped exactly at the band's edge using the distance grid, and drawn as filled
thin strips (one winding, so overlaps join): stroked pieces each got round caps and cost twice
as much. Follow starts one gap out from the spine, where the distance grid is too coarse.
Six bands move at once; older ones keep their last look. Measured: 3 big bands 8.7 ms a
frame (60 fps); 9 bands, 6 moving, 8.7 ms with the canvas at 75%.

## Mac and NDI (2026-12-12)

Kinseam runs on the Mac (Apple silicon and Intel, macOS 12+) and sends to Resolume over Syphon;
on both systems it can also send NDI. Design: `docs/superpowers/specs/2026-12-12-mac-port-design.md`.

- **One frame, many outputs:** `AlcSpout` still prepares each frame. Its send goes to NDI (if on)
  and then to the platform sender: Spout on Windows (`SpoutBridge`), Syphon on the Mac
  (`SyphonBridge`). The pump runs while either is on (`AlcSpout.shouldPump`). Labels come from
  `AlcSpout.outputName()` ("Syphon" or "Spout"); MIDI keys stay "Spout" so mappings carry over
  (`AlcMidiMap.NAME_PROPERTY`).
- **Syphon:** `native/syphonbridge/syphonbridge.m`, a JNI library around Syphon.framework. Metal
  server when there is a Metal device, else OpenGL (CGL core profile). Servers are made on the
  main thread. Both publish OpenGL-oriented frames; *Flip vertically* (pref `flip`, Mac only)
  turns them over. Ships as `lib/libsyphonbridge.dylib` (universal) + `lib/Syphon.framework`.
- **Rebuilding the dylib:** push a change under `native/syphonbridge/` to `claude/mac-port` (or
  run the `mac` workflow by hand). GitHub's `macos-15` and `macos-15-intel` runners build it, run
  six Metal/OpenGL round trips, and force-push the result to the `claude/mac-port-ci` branch.
  Copy `lib/` from there (`git archive FETCH_HEAD lib | tar -x`).
- **NDI:** `src-java22/org/alchemy/ndi/NdiFfm.java` calls the NDI library through Java 22's
  foreign-function API (compiled `--release 22`); `AlcNdi` (Java 8) reaches it by reflection. Not
  bundled: it finds the installed NDI Tools runtime (`NDI_RUNTIME_DIR_V6`/`V5` on Windows,
  `/usr/local/lib`, `/Library/NDI SDK for Apple`... on the Mac; `-Dkinseam.ndiLib` overrides).
  Sends asynchronously, straight alpha, BGRX when opaque. Off at every start.
  Builds now need JDK 22+.
- **Mac app:** `tools/mac/build-mac-app.sh <folder> <arm64|x64> <version>` makes the zip on any
  computer (Temurin 25 JRE inside, Info.plist, icon from `make-icns.py`, `README-mac.txt`). The
  launcher (`tools/mac/launcher.sh`) runs Kinseam from `~/Kinseam` and never writes in the app; a
  new VERSION replaces the shipped jar and modules and adds missing shapes/textures. The core
  module is built by `tools/build-core-module.sh`.
- **The original Alchemy brushes and affects are gone** (December 2026, Jacob's choice), except Mirror, which is
  Kinseam's own. An in-app update never deletes modules, so `AlcPlugins.RETIRED` skips the old zips. Strokes drawn
  with them open from a saved canvas and go on moving with the music, moved by `AlcMusic.retired()`, whatever Line is set to (`AlcCanvasStore.readBrushes`). The brush at start, and first in the list, is `modules-2.0/line`.
- **Mac start-up:** system look (no Quaqua), the old `AlcNative` menu-bar helper only if present,
  JPen guarded (mouse still draws), OpenGL through a bare CGL context (`AlcGpu.Engine.macContext`;
  GLFW would need the main thread). `-Dkinseam.gpu=true|false` overrides the switch for tests.
- **Self-test:** `AlcSelfTest` (Help > Kinseam Self-Test..., MCP `read_log which=selftest`,
  `-Dkinseam.selfTestExit=true` for CI). Runs once on each new version on the Mac. The version is
  stamped by `build.sh` into `org/alchemy/data/version.txt`.
- **CI on real Macs:** the `mac-app` workflow builds the zip on both runners, opens the app with
  the self-test and puts `selftest-<runner>.txt` and the logs on `claude/mac-port-ci`.
- **Tests (Linux):** `tools/tests/output.sh`, `ndi.sh`, `mac_fallback.sh` (pretend Mac),
  `selftest.sh`, `mac_launcher.sh`, `mac_bundle.py <zip>`.

## Player (2026-12-12)

Session > Player... plays recorded Songs for an audience; built for a VJ who runs a night from
one small window and a MIDI controller. `AlcPlayer` (core, Swing thread) is the engine;
`AlcPlayerWindow` only shows it; `AlcPlayerList` holds the order logic (headless check
`tools/tests/org/alchemy/core/PlayerListCheck.java`).

- **Order:** song file names (without `.kinseam`) in the Preferences node `org/alchemy/player`
  (`order`, `skipped`, one per line), brought up to date with the Songs folder whenever it is
  read: songs that are gone leave the order, new ones join at the bottom. The node is in
  `AlcSets.NODES`, so the order and switches (`autoPlay`, `clearBetween`, `style` fade/cut,
  `fadeBars` 1/2/4, `loop`) travel in Sets; `reloadEverything` calls `AlcPlayer.reload()`.
- **Pads:** `Player/Play <file>` for each song (hidden buttons, like the Songs window's own
  `Songs/Play <name>` pads, which still play without clearing) and `Player/Next`, `Stop`,
  `Clear`, `Auto-play`, `Spout` (the window's own buttons). All registered at startup from
  `AlcToolBar`, next to `AlcSongsPanel.get()`.
- **Playing:** `AlcSongs.cueNow(song, owner, onEnd)` plays at once whatever the Songs start mode,
  and refuses while Songs is recording (the Player can never end a take). At a song's end the
  owner's `onEnd` runs instead of the Songs window's auto-next; `cue()` and `stopPlaying()`
  clear the owner, so a song started from the Songs window never triggers the Player's
  auto-play and the other way round.
- **Clear between:** on an empty canvas, or with it off, a song starts at once. Otherwise the
  choice waits for the next bar line (`AlcAudioClock.ticked(1, ...)` polled every 4 ms; a newer
  press replaces it). Cut: `canvas.clear()` then play. Fade: the strokes on the canvas at that
  moment fade through `AlcTint.fade` over `fadeBars x periodMs(1)` while the next song draws,
  then go with `AlcLayerLimit.removeShapes` and one undo step ("Player clear", undo puts them
  back underneath). A new fade first removes what the last one left; strokes cleared or undone
  by hand drop out of the fade. The Clear pad stops the song and clears on the bar (a cut when
  Clear between is off).
- **Spout:** `AlcSpout.addListener` tells the toolbar button and the Player's switch when Spout
  starts or stops, so they stay in step; *Spout options...* opens the toolbar's options window.
- **Tests** (scratchpad `player1.py`, demo drum loop, three generated test songs, fresh start;
  `player2a/b.py` around a restart): 33 checks - order and arranging, pads before the window
  opens, the picture stays, Cut lands within ~15 ms of a bar line, Fade (35-46% one bar into
  two, gone after, one undo brings it back), auto-play with skip, loop, next/stop/clear,
  ownership with the Songs window, a new fade during a fade, toolbar Clear during a fade, a
  missing song, everything skipped, Spout in step both ways, menu and window; restart and a Set
  round trip keep the order and switches.

## Roots (2026-12-12)

The whole root system is planned while the pen moves (`RootMath.plan`, seeded per stroke): a
seed every 30-90 px (Density) drops a main root roughly straight down, 75-110% of Depth long
(times pen pressure). A root is a path of 5 px steps: each step turns by a gaussian (Wiggle)
and is pulled towards straight down (0.07 a step for main roots, half that for branches, so
they spread before they turn down). Main roots branch 1-3 times, deeper roots 0-2, at 15-80%
of their length, each branch thinner and shorter; a branch starts growing when its parent's
tip passes its base. Roots are tapered filled outlines, one colour by depth. All shapes are
made with the stroke (one undo step); a growth clock (px) reveals them and a full-grown root is
never touched again. A fine rhizome along the stroke is drawn with the pen, under the roots,
so the stroke reads as one plant. Growth runs at 8-68 px/s (Grow), up to about twice that with
the bass and Change, 0.3x in silence. Sap: one shape per main root and first branch, made on
release so it sits on top; a kick starts a pulse at the stroke that travels 260-600 px/s
(faster with Change) as a bright stretch of each root, up to 4 pulses a stroke; in silence a
slow 140 px/s pulse every 2.5 s. Sap 0 = none. 300 roots a stroke at most. Measured on the CPU
path at render scale 1 while growing, demo drum loop: 1 stroke 0.8 ms, 8 strokes 3.2 ms, 12
strokes (1300 shapes) 5.0 ms, 59-60 fps; one stroke under Kaleidoscope 6 1.2 ms. Silence: 6300
px still moving a second, bounds grew 8% over 4 s (roots keep reaching down slowly).
## Frost (2026-12-12)

The whole crystal is planned while the pen moves (`FrostMath.plan`, seeded per stroke): a seed
every 20-75 px (Density) sends a needle out to each side, snapped to a multiple of 60 degrees,
plus one along the stroke to the next seed, so the frost joins up. The main needle branches in
pairs at +-60 degrees at two points, every other needle at one (13 needles an arm at Branches
2). A tap grows six arms. All the needle shapes (thin triangles, one colour by depth) are made
with the stroke, empty, so the crystal undoes as one step; a growth clock (px) reveals them -
each needle starts when its parent reaches its base. A full-grown needle is never touched
again, so finished frost costs almost nothing. Growth runs at 2-18 px/s (Grow), up to about
twice that with the bass and Change, and a third in silence (frost forms in stillness).
Glints: a pool of 24 four-point stars per stroke, made on release so they sit on top. 800
needles a stroke at most (a very long stroke's end stays bare). Measured on the CPU path at
render scale 1 while growing, demo drum loop: 1 stroke 1.3 ms, 8 strokes 6.1 ms, 12 strokes
(7200 shapes) 7.5 ms, 58-60 fps; one stroke under Kaleidoscope 6 5.9 ms.
## Light Painting (2026-12-12)

Each stroke is a `Trail`: the spine (every 6 px) drawn as five layers of filled strips with a
`GradientPaint` per piece, as in Silk Ribbon: three outer halos (half widths 0.5, 0.33, 0.2 x
Width, alpha 0.06-0.18 x Glow), an inner halo and a near-white core. Every joint of
translucent pieces shows a faint seam, so the outer halos use a third as many pieces as the
core (up to 24); the inner halo and core strobe (every other piece dims on a kick) while the
outer glow lingers. Pieces are made as the pen moves, so on release the trail's shapes are put
back in layer order (sparks, outer glow ... core) where the first one was, leaving echo
brushes' shapes alone. Sparks: a pool of 40 thin filled quads per stroke, made with the stroke
(so they undo with it) and reused oldest first; a spark is a streak along its velocity under
gravity (520 px/s^2), fading over 0.45-1 s. Fill area is the cost (Width 10 is 30% cheaper
than 40), so with more than 8 live trails the faint outermost halo goes empty and the core uses
fewer, longer pieces (192 for all). Measured on the CPU path at render scale 1, demo drum loop:
1 trail 1.9 ms, 8 trails 8.2 ms, 12 trails 8.2-8.8 ms (56-57 fps); one trail under
Kaleidoscope 6 10.8 ms. Silence: the glow breathes (386 px changed in 1 s).
## Tessellation (2026-12-12)

Each stroke is a `Band` of tiles from one tiling, kept as a lattice of cells (i, j) split
into 1-3 tiles (`TessMath`: Triangles 2 per rhombic cell, Squares 1, Hexagons 1, Diamonds 3
rhombi per hexagon). The grid is anchored at the stroke's first point and turned by Angle.
As the pen moves, the cells around the new samples are tried; a tile is added when its
centre is within half the band width (times pressure) of the stroke. Tiles are first met at
the moving tip, near the band's edge, so existing tiles also settle further in as the stroke
passes (their edge value and arc length update): without that, tiles along the middle drew
at half size. Each tile is one filled convex polygon with one colour, rebuilt every frame
around its centre: scale = gap x edge falloff x bass swell x a slow ripple, and a turning
tile is squashed across the grid's x axis (|cos|) and changes face halfway. A kick starts a
wave on every band (1800 px/s from the stroke's start); Flip is the share of tiles it turns.
1500 tiles a stroke at most. Measured on the CPU path, render scale 1, demo drum loop: 1
stroke 1.5 ms, 8 strokes 5.3 ms, 12 strokes (3500 tiles) 7.2 ms, all 59-60 fps; one stroke
under Kaleidoscope 6 5.5 ms. Silence: still moving, bounds moved 0.1%.

### Tessellation: Grid, fill-in, eight more tilings (2026-12-19)

- `TessMath` has twelve tilings (indices 0-3 unchanged): Bricks (s x s/2, rows offset s/2),
  Basketweave (s blocks of two bricks, turned when i+j is odd), Herringbone (2u x u bricks, u =
  s/2, lattice (u,u),(2u,-2u)), Octagons & Squares (octagon width s), Hexagons & Triangles (edge
  s/2), Squares & Triangles (snub square, cell s, squares turned +-15 degrees), Cairo (the snub
  cell's dual: round each of its four corners, the centroids of the five tiles there) and Kites
  (each hexagon in six). Up to six tiles a cell: the key keeps 3 bits for k. `cellRange` reaches
  two cells out (herringbone and Cairo tiles lean beyond their cell). `kind(type, i, j, k)` is the
  shape kind (mixed tilings: the other kind is the next palette colour) or the way a tile lies
  (a 0.3-colour shift).
- Grid (toggle, default on): a band's grid origin is the one a live band of the same tiling, size
  and angle already uses (so a window resize doesn't move it), else the canvas middle; off: the pen. A new
  tile is skipped when another live band with the same grid (tiling, size, angle, origin) holds
  that cell and its shape is on the canvas; that tile's edge value drops if this band covers it
  more, so merged areas have no small tiles inside. Undone/cleared strokes free their cells.
- Limits: the Layer limit trimming an old stroke leaves holes where later strokes skipped its
  cells (they aren't refilled). Strokes beyond the 32 kept after a Clear, or frozen by Live, no
  longer hold cells after an undo. A stroke over cells that are all taken makes an empty Undo step.
- Tests: `TessMathCheck` (every tiling fills its cell, convex tiles, each point in exactly one
  tile near and far from the origin), `tools/tests/tessellation.sh`.

## Brush Lab (2026-12-18)

Design: `docs/superpowers/specs/2026-12-18-brush-lab-design.md` (vector only: a stroke keeps its
content - points with pressure, speed, tilt and time, a seed, colours, Ink samples and a copy of
the recipe from pen-down - and Live wires are applied each frame, never baked). Plan:
`docs/superpowers/plans/2026-12-18-brush-lab.md`. Core: `AlcRecipe` (model + text format; parse
never throws, clamps, drops a 5th layer and a 3rd wire per setting), `AlcRecipes` (seven built-ins
+ `Brushes/*.brush`, a file overrides the built-in of its name; current recipe; the Lab's unsaved
working copy, used by the next stroke), `AlcLab` (wire shapes, `mult = from + (to-from)*shape(f)`,
hit envelope, value noise, path smooth/jitter/wave, taper, ribbon/lines/marks/stamps geometry;
`music()` reads `AlcModulation.signal` + sections), `AlcBrushLabWindow` (Session > Brush Lab...),
MCP `brush_lab` (list/get/save/delete/use/open). Module `modules-2.0/brushLab`: points every
2 px (4000 a stroke), per layer 8 shape slots (lines, or colour steps for marks), 1500 marks a
layer, a frame budget of 30000 marks across strokes (strokes past it keep last frame's shapes,
the start rotates each frame); settings that vary along the stroke (width, size, scatter,
jitter, wave) take per-point wires, the others are read at the stroke's middle. Size scales
the length settings; Reaction scales Live music/time/chance wires (`1 + (mult-1)*Reaction`).
Undo/Clear/Freeze like Vine. One brush with a Recipe list rather than one brush per recipe:
brushes are plugins indexed by position across MIDI maps, presets, Songs and Scenes. Measured:
a dozen Neon Lines strokes 60 fps on the CPU path in Xvfb (tools/tests/brushlab.sh).

## Brush Lab: area fill and Steps (2026-12-20)

Design: `docs/superpowers/specs/2026-12-20-area-fill-design.md`; plan:
`docs/superpowers/plans/2026-12-20-area-fill.md`. Geometry in core `AlcAreaFill` (tested by
AreaFillCheck): `loop` (points simplified to 0.5 px, even-odd, null under 400 px^2 in the module),
`rows` (scanline across the region rotated by -angle; rows on a canvas-fixed grid, optional sideways
offset; at most 2000 rows), `extent`, `tap` (walls drawn at half size, lines at width+1 so thin ones
hold, grown by Gap, 4-connected flood, null if it reaches the picture's edge or starts on a wall;
grown back by Gap without crossing walls; traced by linking pixel-edge loops, edge midpoints,
Douglas-Peucker 0.6 px; even-odd so islands are holes) and `Region` (a summed-area picture of the
region at 2 px cells: a mark's box is inside / outside / across in O(1); across-the-edge marks are
cut against a 256 px piece of the region round their tile and keep their own winding, so they share
a shape with the inside marks without holes). Module: fill settings and Steps are taken at
pen-down; a fill stroke has two shape sets (outline, fill); Loop keeps the drawn line as the preview
and on release drops it (Outline off) or moves it above the fill. Pen wires read the stroke's middle;
"along" in a fill is the place along the fill angle across the region. Marks: canvas-fixed grid,
every other row shifted half a step, at most 6000 per layer (the spacing grows evenly past that).
Lines layers: each line its own rows. A whole-canvas fill lays out in about 12-60 ms. Tap sees the
canvas's shapes (and mirror copies) as drawn, not where Motion has carried them. Every click is an
Undo step in Kinseam (even one that draws nothing), so a missed tap still takes one Undo. Test:
tools/tests/areafill.sh.

## Brush Lab: solid shapes and grain textures (2026-12-20)

Design: `docs/superpowers/specs/2026-12-20-shape-texture-design.md`; plan:
`docs/superpowers/plans/2026-12-20-shape-texture.md`. Recipe: `fill` (off/loop/tap, "" = toolbar;
taken at pen-down over the toolbar's), layer type `shape` with `style` (fill/outline/both/sketch;
written only for shape layers), `texture` (file in textures/grain or `fill/<name>`; not saved in
session files), `grain` 10..400 and `strength` 0..100 (left out at 100). Module: slots per layer =
max(8, Steps) + 1, the last slot a shape layer's outline (STYLE_STROKE, Width wide). A shape layer
is the modified path closed straight, non-zero; along/across run from the first point to the point
farthest from it. In a fill a shape layer paints the region like a ribbon (outline style: only the
region's outline). Grain: the module sets `AlcShape.setGrain(name, strength, size)`; `getPaint()` asks
`AlcGrain.paint` for a TexturePaint at the alpha it is drawn with (the fog's fade included; copies
keep the grain). Pictures are cached by (grain, colour to 8, alpha to 17 levels with full kept full,
strength) - 96 of them - and paints by picture + grain size (anchored at the canvas origin), so a
Live opacity sweep makes at most 17 pictures. The GPU copies texture pixels out
(getDataElements) instead of taking the raster's array. Shape bands are cut from the points by
`AlcAreaFill.strip` (Sutherland-Hodgman against both sides; keeps non-zero winding; ~1.7 ms for 8
bands of a 1500-point scribble against 50-190 ms with Area); a grained layer draws along/across as Steps bands that butt edge to
edge (an overlap doubles the grain's alpha into a bright seam). Tiles are filled with setRGB, not the
raster's array (XRender throws "Surface not cacheable" on a stolen image). SVG: Batik's PNG codec is
not shipped, so `AlcSession` encodes pictures with ImageIO (one embedded tile per band). Tests:
RecipeCheck, GrainCheck, LabWindowCheck, tools/tests/shapetex.sh. Grains made by tools/make-grains.py.
Later: every layer has `movex` / `movey` (-400..400 px, scaled by Size, left out of the text at 0):
`BrushLab.move` translates the layer's paths, outline and gradient after layout (grain stays pinned;
a shape's fill and outline can be one path, moved once). The toolbar Fill follows the recipe
(`syncFill` on AlcRecipes' change listener): a recipe's own fill shows locked, with a tooltip;
`list_controls` reports `"enabled": false` for a disabled control.
Later still: a shape's outline takes the fill's random colour (seed 7 + layer) and an along/across
gradient of its own (`edgeGrad`, moved with Move X/Y); along/across bands only when the grain
picture exists (`hasGrain`), so a missing grain keeps the smooth gradient. AlcOutline's Recent
time is a preference (`strokeOutlineRecentMs`, 1-60 s, default 4; fades over min(1 s, half));
Preferences > General has the slider (`AlcPreferences.recentOutlineRow`, applies at once).

## Brush Lab: wide fills (2026-12-20)

Design: `docs/superpowers/specs/2026-12-20-fill-wide-design.md`; plan:
`docs/superpowers/plans/2026-12-20-fill-wide.md`. From Jacob's Black Ink examples (Hay, Follow
Bubbles, Crepe curve, Wet ink). Per layer: `gradient` (palette name; "" = your two colours;
`AlcLab.stops` falls back to the two for a missing or empty palette; taken at pen-down), colour rule
`random` (marks: slot from a per-mark hash; ribbon/lines: one place per stroke), `stretch` (0.2..6,
length along travel = size x stretch; dots become ovals via `AlcLab.circleUnit`), `rough` (0..100,
`AlcLab.mark`: flattened outline points moved radially by 1 + 0.5 k (0.5 sin 3t + 0.3 sin 5t + 0.2
sin 7t), random phases per mark: seamless, stays within 0.5..1.5 of the radius). Scatter max 60 ->
300. along/across/tint run through the gradient; a ribbon with along and 3+ stops is drawn as 8
bands (2 stops keep the GradientPaint; lines use first..last stop). `write()` leaves out stretch 1,
rough 0 and an empty gradient, so older recipes write byte-for-byte as before. Built-ins Straw,
Shoal, Crepe, Wet Ink, Broad Fill have Ink wires only (still once drawn). Tests: RecipeCheck,
LabMathCheck, tools/tests/fillwide.sh.

## Swath and blend modes (2026-12-18)

Design: `docs/superpowers/specs/2026-12-18-swath-and-blend-design.md`; plan:
`docs/superpowers/plans/2026-12-18-swath-and-blend.md`. **Swath**: recipe setting `tint` (0..100,
colour rule `tint`: marks use 8 slot colours `AlcLab.mix(c1, c2, k/7)`, slot `AlcLab.tintSlot`;
ribbon/lines take one colour at the middle value), stamps `bar` and `square` in
`AlcStamps.labShapes()` (not `builtIn()`, so the Stamps brush is unchanged), size max 300, built-in
recipe Swath (Ink wires on Level for size and tint, plus small Live ones). **Blend**:
`AlcConstants.BLEND_*` 0..6, `AlcShape.blend` (taken from the static `AlcShape.newBlend`, set by the
canvas at pen-down - reading `Alchemy.canvas` from AlcShape breaks headless use), `AlcBlend` (a Java2D
`Composite`, W3C maths with the backdrop alpha, fast path for int ARGB pictures). Honoured in
`paintShapes` / `AlcParallel.drawShape` only on pictures (`onImage`: a custom Composite on the XRender
screen surface throws "not implemented yet"); a blended stroke in progress is composed off screen
(`liveBlendFrame`); blended shapes never go into run sprites. `AlcGpu`: Add/Screen/Multiply via
`glBlendFunc` on premultiplied colour, batches split at blend changes; Lighten/Darken/Difference (and
Multiply on a transparent layer) fall back with "a blend mode". PDF: a `PdfGState` blend set and
reset to Normal (not save/restore: PdfGraphics2D caches the current colour); Add -> Screen. SVG: a
Batik extension handler marks blended elements, then `AlcSession.styleBlends` moves the mark into
`style` as `mix-blend-mode` after running `SVGCSSStyler` by hand (it rewrites style). Batik bug:
`SVGCustomComposite.toSVG` returns null the first time it meets a composite, so `saveSVG` meets each
blend once first. Saved as pref "Blend" (like "Alpha"); Songs record 'M'. Transparency lock
(`AlphaLocked`) now defaults on and is saved. Tests: `BlendCheck`, `tools/tests/blend.sh` (GPU=1 too).

## Vine (2026-12-18, round 3)

`modules-2.0/vine`. The stroke is resampled to a point every 3 px (4000 a stroke at most) with
its arc length; a node every Leaves px (160 at most), alternating sides, is a FLOWER with
chance Flowers %, else a leaf that may have a tendril (30 %). The stem grows along the path at
`VineMath.growSpeed` (40-1440 px/s by Grow, x0.6-1.4 by loudness; Grow 100 = at once), as a
ribbon tapering to 15 % at the tip; a node unfurls over 700 ms when the tip passes it, its
flower half a beat later. Music state is shared by all vines: `bloom` eases to
`bloomTarget` (AlcAudioSections: Breakdown 0.2, Build 0.35 + 0.15 a bar, Drop 1, Full by
loudness; before sections are ready, by loudness) and `vigor` to `vigorTarget` (1 with music,
0.6 in a breakdown, wilting to 0 over 3 s once it has been quiet - under 0.03 - for 1.5 s;
the demo's breaks sit at 0.01). Vigor droops the leaves towards straight down
(`leafAngle`, up to 80 %), browns stem and leaves (`tint`, by Wilt) and closes the flowers.
A new drop (`getDropCount` changes) drops `shedCount` petals of each flower and, with chance
Shed x 0.35, the leaf; they fall as `VineMath.Bit`s (gravity to 90 px/s, rocking, shrinking
away in 2.5-4.5 s, 240 a stroke at most). Petals grow back one every 1.2 s and leaves after
3-6 s while vigor > 0.5. Seven shapes a stroke (stem, tendrils as a thin line, leaves,
falling leaves, flowers, falling petals, hearts), rebuilt in place each frame; undo, Clear
and Freeze are handled like Frequency Bloom (parked strokes come back moving on redo).
Measured: a dozen vines 60 fps on the CPU path in Xvfb (tools/tests/vine.sh).

## Frequency Bloom (2026-12-18)

A stroke plants a `Bloom` every Spacing px of pen travel (80 a stroke at most), sized by Size
x pressure x 0.85-1.15. Each has 1-3 rings of Petals petals; ring 0 (outside) listens to the
bass and kicks, the inner ring to the highs and hats, a middle ring to the mids (EQ bands
2-4) and snares. A ring's openness (`BloomMath.openness`) is Open x 0.6 at rest plus React x
(0.7 x band level + 0.6 x hit), and a hit reaches flower i i x 30 ms late, so a kick ripples
down the stroke. Openness sets petal length (30-100%) and width; a new flower grows in over
450 ms with a small overshoot. Spin turns the flowers (alternate directions, pushed on by
kicks); Spiral moves petal k from its ring place towards k golden angles and makes inner
rings turn faster. A petal is two cubics (`BloomMath.petal`). All the flowers of a stroke
share one fill path per ring (a ring has one colour), one gold rim path per ring (a
slightly bigger petal filled underneath) and one path of hearts: 7 shapes a stroke at most,
so neighbouring flowers merge like a garland. Cost is Marlin's scanline work, which grows
with the petal edges crossing each row: stroked gold outlines were 3x the fills (12
strokes 30 ms), filled rims 2x, and one shape per flower was no cheaper than one per
stroke. So past 1200 moving petals only the outer ring keeps its rim and past 2400 only
the hearts stay gold. Measured on the CPU path at render scale 1 on a 640x360 canvas, no
music, 11 flowers of 21 petals a stroke: 1 stroke 2.2 ms, 4 strokes 5.7 ms, 8 strokes 8.6
ms, 12 strokes 7.6 ms, all 60 fps. Silence: still turning and swaying slowly. Audio
response checked with PreviewGen's fake 124 BPM beat only; tune with real music.

## Harmonic Lattice (2026-12-18)

Each stroke is a `Lattice` of points on a triangle or square grid anchored at the stroke's
first point (`LatticeMath.node`, `range` over the box around each new piece of stroke). A
point joins when it is within half the Width (x pressure) of a pen sample, takes that
sample's arc length, and is joined to the lattice neighbours already there (3 string
directions on triangles, 2 on squares; 900 points a stroke at most). A string is a thin
filled strip (`LatticeMath.string`; a still one is one quad) swung sideways by amplitude x
`mode(t, n)`, a standing wave pinned at both ends, blending two whole harmonics when n is
between them. n = 1 + note x (Harmonics - 1), where note is `getPitchNormalized` when the
pitch tracker is sure (confidence over 0.4) and `getBrightness` otherwise, eased over a
quarter second; the strings vibrate faster for higher n. Amplitude = 0.3 x Size x (0.08
idle + React x (0.45 x level + 0.9 x Pluck x pluck)), where a kick plucks direction 0
(along the grid) and a snare the others, starting at the stroke's start and travelling
1500 px/s, decaying over 380 ms. Strings share 8 shapes per stroke, one per colour band
along the stroke (480 px per palette cycle, drifting slowly); points one shape (swell with
the bass), hat sparkles one (4% of points per hat). Notes colours: your two colours mixed
75% towards the hue of the note's pitch class (C red round to B), easing back over 2 s
without a clear note. Measured on the CPU path at render scale 1, 640x360, no music, 12
overlapping 120 px bands: 1 stroke 1.4 ms, 4 strokes 4.2 ms, 8 strokes 7.4-8.2 ms (60 fps),
12 strokes 10.8-11.6 ms (44 fps). Pieces per string = 3 x ceil(n) + 3 (from 4 x + 4: 12
strokes went 11.1 to 8.7-11 ms; Marlin's scanline work is most of it). Silence: hums and
moves. Pitch and Notes colours untested with real music (PreviewGen's fake beat has no
pitch).

## Waveform Calligraphy (2026-12-18)

A stroke is pen samples every 3 px (4000 at most) drawn as one filled outline
(`CalligMath.outline`: left edge forward, right edge back, normals smoothed over 2 samples
each way) plus one shape of droplets. Half-width = Width/2 x `nib` (Hairline + (1 -
Hairline) x |sin(direction - nib angle)|) x pressure x `taper` (18 px each end) x swell x
the live wave, and each edge x (1 + Ink x 0.5 x its recorded value). Recording: on each pen
move the newest waveform slices of 24 samples are averaged (one per new sample; the right
edge's slices half a slice older), scaled to the waveform's recent peak (`norm`, never
blown up below 0.05) and eased on from the last sample (`follow`, 0.3 a sample). Point
samples aliased into steps, and fresh slices per pen move jumped at every move: both read
as a staircase, not ink. While wet: nib angle = Angle + Tilt x (note - 0.5) x 1.4 rad
(note = pitch when sure, else brightness, eased) + a 0.08 rad sway (so it breathes in
silence); the live waveform runs along the stroke at 2 px a sample and pulses the
thickness by Wave x 0.6; swell = 1 + Swell x (0.5 x kick + 0.25 x bass); hats flick 1-4
droplets off the edge (40 a stroke, 650 ms). Dry (seconds, new strokes; 0 = never): the
live parts fade over a second, then the stroke leaves the live list and is never touched
again. Measured on the CPU path at render scale 1, 640x360, no music: 12 strokes 1.2 ms
(60 fps). Pitch untested with real music.

## Silk Ribbon (2026-12-12)

Each stroke is a `Ribbon` of strands (default 30) laid across a spine resampled every 8 px.
Every frame each strand's centre line is offset by its place across the band plus a sway
(`SilkMath.sway`; Phase mixes a shared wave with each strand's own timing). An `AlcShape`
takes one linear `GradientPaint`, so colour flowing down a strand needs pieces: up to 12
per strand, each with a gradient between the palette colours at its two ends. Strands of
similar colour (sorted by colour offset) share one shape per piece, 8 groups, each strand
a filled thin strip (stroked pieces with round caps cost twice as much, as in Moire). SVG
and PDF exports keep the gradients. Colours: Spectrum, Your two colours, or any palette
(new `AlcPalettes` reads the Colour Palette window's palettes and tells listeners when they
change); each ribbon keeps the palette it was drawn with, a deleted palette falls back to
your two colours. Lists now save by name: Songs record `@name` (old index songs still
play), Presets save `c:<title>`, and sets carry the palettes. Music: a kick surges the flow
and swells the band, bass widens, Change stirs the phase, hats flare a few strands; after a
second of silence everything eases to 6% speed (never stops, never fades). Rendering is the
cost (update is under 10%), so a crowded canvas shares 480 shapes and 180 strands across
all live ribbons (at least 3 groups and 10 strands each). Measured on the CPU path at
render scale 1: 1 ribbon 2.7 ms, 4 ribbons 8.0 ms, 8 ribbons 9.2-9.5 ms (57 fps), 12
ribbons 9.7 ms (57 fps); one ribbon under Kaleidoscope 6 is 20 ms (mirrored copies are not
counted). Audio parts need real music to tune.

## Travel, Hush, Stroke Budget (2026-12-11)

`AlcTint` lets several things change a stroke's look at once: it keeps each stroke's own colour
and alpha (the base) and applies fade (alpha x f) and hush (mix toward its own grey, alpha x
(1 - dim)) on top, so Hush and Stroke Budget multiply instead of fighting. If something else
changes the colour (a live brush), that becomes the new base; with nothing applied the stroke
gets its base back exactly. `AlcLayerLimit.removeShapes(map)` removes shapes from all three
canvas lists with the undo groups fixed, and is what Layer Limit and Stroke Budget use.
Gotcha: Affects hear mousePressed/Released after the brush, so at an affect's press the new
stroke is already in `createShapes`; to tell old strokes from new, snapshot `canvas.shapes`
only. Travel and Stroke Budget adopt a gesture's shapes 200 ms after release (live brushes add
shapes late). Travel draws one light shape per stroke into `affectShapes` (it undoes with the
gesture) and rebuilds its sub-path each frame from the flattened stroke (re-flattened if the
stroke's path changes); with draw-under the light sits under its stroke. Hush follows the level
against a slow reference (20 s decay) plus `AlcAudioSections` breakdowns; it does nothing below a
reference of 0.03, so silence never greys the canvas. Stroke Budget only removes with the pen up.
Hush has only been checked with the demo loop, not real music.

Hush **Still** (2026-12-18): `AlcStill` holds animation timers in `AlcFrameClock.tick` (skipped,
`last` untouched, so they fire as soon as they are let go). A timer's kind comes from its first
listener's class (as `AlcFrameLog.nameOf` does): `org.alchemy.create.*` and `AlcMusic` are brushes,
`AlcMotion` is Motion, everything else (affects, canvas, output) keeps running; preview-sandbox
timers are never held. Nothing is held while the pen is down. Hush holds once its hush passes 0.5
and lets go below 0.35, and always on deselect. Brushes that step by real time jump to "now" when let
go. Not with `-Dkinseam.noFrameClock=true`. Tests: `StillCheck`, `tools/tests/still.sh` on the demo
loop with breaks (`-Dalchemy.audioDemoBreak=8,8`: 8 s of loop, 8 s at 2 %).

## Erode (2026-12-18)

`modules-2.0/erode`, maths in `ErodeMath` (test `ErodeMathCheck`, live test `tools/tests/erode.sh`).
Each adopted stroke has an age 0..1 that grows by dt / (Life x bar length from `AlcAudioClock`), so
tempo changes are followed; a kick adds Kick% x 0.08. The outline is only rebuilt when the age
crosses one of 16 steps, at most 3 rebuilds a frame. Fills: bites (seeds on the flattened outline
by length, plus a third as many pits inside, shuffled; each starts a little later than the last)
are circles unioned in one non-zero path and subtracted with `Area` in one go, after the edges
are worn in by a round `BasicStroke` outline (Thin). Lines (`STYLE_STROKE`): fixed cells along the
line whose gaps grow, and the line width falls to 40 % at Thin 100. Fade is `AlcTint.fade` over the
last quarter; at 1 the stroke goes through `AlcLayerLimit.removeShapes`, with the pen up. Outlines
over 3000 points only fade. A stroke whose path a brush changed in the last 300 ms only fades
(re-based each time): animated brushes crumble once frozen (Freeze keeps the same shapes). Off
restores the original outline, width and fade. Measured: 12 eroding circles, clock 60 fps.

## Scenes (2026-12-11)

`AlcScenes` saves a look (brush, affects on, colours, every control of the brush, its
Reactions, the affects and Effects, plus modulation bindings in that scope) as `Scenes/<name>.kscene`,
plain `key=value` lines. Recall: sliders and colours glide over N bars with smoothstep easing,
quietly (`AlcScenes.isApplying()` is checked next to `AlcModulation.isApplying()` in
`watchForSongs`), and the brush, affects, lists, toggles and modulation switch at the start,
middle or end. "Start on the next bar" waits for `AlcAudioClock.ticked(1)`. MIDI keys are
`scene:<name>`. Songs record a recall as one action, `N` (name, then bars / switch point / on-bar in
the x, y, p fields); `AlcScenes.isApplying()` now covers everything a recall changes (loading the
brush and affects, colour glides, the switch), and `AlcSongs.add` drops anything recorded while it is
true, so a recall never leaks brush, colour or affect actions into a song. Playback calls `go()` again;
seeking (Play from playhead, Insert) lands recalls at once. Older Kinseam versions skip `N` lines.

## Drop detection (2026-12-11)

`AlcAudioSections` is fed every audio block from `AlcAudio.process` with the raw (pre-auto-gain)
level, bass and highs, a kick flag and the bar position. Auto-gain is avoided on purpose: it
turns a long breakdown back up. "Full" = 75th percentile of the last 16 bars, learned only
outside breakdowns. Breakdown: a bar's bass under 0.38 of full. Build: level or highs climbing.
Drop (Sure): the bass over the last beat back to 0.86 of full with a kick in it. Fast adds a
40 ms path (bass envelope over the breakdown's hardest hit x1.3). Kick rolls are ignored using
its own bass-onset detector (the kick detector's 180 ms gap merges sixteenths); after a kick
build the drop must follow a sixteenth roll or a pause. A whole bar back to full straight after
a quiet bar is the late fallback. 4 s of silence resets it. `tools/tests/.../DropCheck.java`
runs six synthetic tracks (fake-out kicks, kick-roll build, 6x quieter...) through the real
engine; Sure lands 0.12-0.18 bar after the drop in all six, Fast 0.02 bar but fires early on the
kick-roll build. Tuned only on synthetic audio so far.

## Echo brushes (2026-12-11)

`AlcEchoes` sits between `AlcCanvas` and the brush: the canvas's three pen calls go through
`AlcEchoes.pen(PRESS/DRAG/RELEASE, e)`. The main brush runs first with echo-owned shapes hidden
from `createShapes`. Then each echo slot gets the same event (offset by dx/dy) with
`createShapes` narrowed to the shapes it owns (an `IdentityHashMap`) and `affectShapes` stashed,
so `getCurrentCreateShape()` always finds its own last shape; new shapes are claimed afterwards
and `canvas.echoBrush` tags them for `commitShapes`. Delays (1/16, 1/8, 1/4, 1/2 beat from
`AlcAudioClock.getBpm()`) queue the events for a 4 ms Swing timer. `finishUndoGroup` is held by
`afterStroke` until delayed echoes land, so a gesture is one undo step; a new press `flush()`es
anything pending. A slot that throws is switched off rather than breaking drawing. Limits:
affects that work while drawing (Mirror...) only follow the main brush; brushes that keep
static per-stroke state could clash if the same brush is main and echo, so `module()` skips
the current brush. Prefs `org/alchemy/echoes`; scenes store an `echoes=` line.

## Sets (2026-12-11)

`AlcSets` writes a `.kset` zip: `set.txt` (`Kinseam set 1`, name, date), `Songs/*.kinseam`,
`Scenes/*.kscene` and `settings.txt`, one line per Preferences value (`node \t sub node \t
key \t value`, backslash-escaped) for the nodes in `AlcSets.NODES` (midimap, midimap-source,
modulation, presets, reactions, music, echoes, sections, scenes). Not included: audio device,
bands, palettes, window places, Spout and GPU settings (machine or taste, not show).
Opening reads only those nodes and only plain file names inside Songs/ and Scenes/ (no `..`,
no sub folders), saves a backup set in `Sets/Backups` (the last 20 are kept), then writes.
Replace empties the nodes' keys but never removes nodes, since `AlcEchoes`, `AlcMusic` and
others keep `Preferences` objects. Then `reloadEverything()` calls `reload()` on the MIDI map,
modulation (old bindings go home first), Reactions, every brush's `AlcMusic`, echoes and drop
mode, and refreshes the Scenes and Echo windows. Songs and scenes are always added; a file
with the same name is replaced (it is in the backup).

## Motion v2 (2026-12-12)

Toolbar > Motion (right-click for options), `AlcMotion` + `AlcMotionMath` (the maths, testable
without a window). Styles: **Together** (the old behaviour, one transform for every stroke),
**Each stroke** (each turns and zooms around its own middle), **Scatter** (strokes pushed out along
their line from the centre by `factor - 1`, no growing; Spin turns them around it), **Whirlpool**
(the turn is weighted `r / (d + r/4)`, r = half the canvas diagonal, d = the stroke's distance from
the centre). Every style keeps each stroke rigid with one `AffineTransform`, so brushes that hold
on to their path still see it (the "a brush replaced it, so it's live" check is unchanged).
**Breathe** (0, 1, 2, 4, 8 bars) multiplies Zoom by `cos(pi * beats / (4 * bars))` with
`AlcAudioClock.beatsNow()`, so it eases in, rests, then eases out in time with the tempo.
**Centre**: Middle, Last stroke (the middle of the newest stroke when it appeared), or Pen.
Saved in Preferences `org/alchemy/motion` (also in Sets, node `motion`), in Scenes as
`motion=on;style;spin;zoom;driftX;driftY;music;kick;breathe;centre` (older scenes without it
leave Motion alone), and the MCP `motion` tool. Tests: `MotionCheck` (maths, Breathe, the line),
`tools/tests/motion.sh` (MCP, Scatter moves the picture, scenes keep it).

## Performance profiling and ZGC (2026-12-12)

Measured on the Linux test box (4 cores, no GPU, so "Drawing on the processor"): a show-like load
driven through MCP for 2 minutes (Gradient Trail, Silk Ribbon, Pulse Shapes, Inchworm in turn,
one spiral stroke at a time, Effects on with Trails/Glow/Spin), recorded with Java Flight Recorder.
Scripts: the scratchpad's `perf/bench.sh` + `load.py` (not in the repo; easy to rebuild from this).

| | longest pause | P99 pause | frame at ~4,600 shapes | memory |
|---|---|---|---|---|
| G1 (Java's default) | 26.8 ms | 11.8 ms | 45 ms | 60-200 MB |
| ZGC, `-XX:SoftMaxHeapSize=768m` | 0.15 ms | 0.1 ms | 44 ms | 300-700 MB |
| ZGC, no cap | 0.02 ms | 0.02 ms | 43 ms | up to 2.9 GB |

- **Decision: ZGC with a 768 MB soft cap** in every launcher that runs Kinseam's own Java 25
  (installer shortcuts and first start, `Start Kinseam.bat`, the Mac launcher, `start_kinseam` from
  MCP when it uses the bundled runtime or Java 21+). A fallback to an unknown system Java keeps the
  default collector, since old Javas refuse `-XX:+UseZGC`. Test: `tools/tests/launch_flags.sh`.
  Existing Windows shortcuts keep the old arguments until Kinseam is reinstalled (an in-app update
  doesn't rewrite shortcuts; `Start Kinseam.bat` is updated with it).
- **Where the time goes** (CPU, processor drawing): about 60% is Java2D's Marlin rasteriser filling
  and stroking shapes, so frame time grows with the number of shapes on the canvas (6 ms at 300,
  45 ms at 4,600). The collector doesn't change that. What helps: Freeze, Layers (fewer live
  strokes), Stroke Budget, a lower render scale, or the GPU renderer where there is one.
- **Allocation hot spots**: SilkRibbon.update and PulseDots.updateStroke build new paths every frame
  (27% of allocation), GradientPaint contexts (13%, Java2D), `AlcShape.drawBounds` (8%, bounds of
  every shape every frame). With ZGC these cost no pauses. Caching drawBounds was considered and
  left: brushes and Motion change paths in place, and stale bounds would hide strokes.
- 4% of CPU is Java2D looking up its fill routine (`MaskFill.locatePrim`) each time the paint
  changes between a colour and a gradient - not ours to fix.
- **Mac download size**: the Apple-silicon Temurin JRE carries four CDS archives
  (`lib/server/classes*.jsa`, 60 MB unpacked, ~14 MB zipped); the Intel one has none. With ZGC
  only `classes_nocoops.jsa` is used (ZGC has no compressed oops), so the other three could go.
  Not done: the runtime is a signed bundle, so deleting files means re-signing it (`codesign
  --force --sign -`) on a Mac, and it needs testing on an Apple-silicon Mac (GitHub's arm runners
  weren't picking up jobs).

## Decisions

- Performance: don't rewrite in Rust for now. Instead:
  1. Profile a show-like set (about 1 session).
  2. Try Java's low-pause memory collector, generational ZGC (about half a session). Done 2026-12-12: on.
  3. Only then move the heaviest brush maths or Spout to native code (2–4 sessions).
- A Rust and wgpu rebuild (25–40 sessions) only makes sense if the Mac and web versions
  become a priority.

## To-do list (with rough sizes)

- **Right-click to change the second colour:** done 2026-12-12 (see "Two colours" above).
- **Performance profiling and ZGC:** done 2026-12-12 (see "Performance profiling and ZGC" above).
  Left: the Mac CDS trim, profiling the GPU renderer on a Windows machine with a graphics card.
- **Full beginner manual:** first full draft 2026-12-12, `docs/MANUAL.md` (16 chapters) with
  screenshots in `docs/manual/` (taken on the Linux test box: no Spout button there). Left: Windows
  and Mac screenshots (Spout/Syphon buttons and options), a picture per brush, a printable PDF.
- **Motion button:** done 2026-12-12 (see "Motion v2" above). 2026-12-18: per-style MIDI pads and Motion
  as a modulation target done: `AlcMotionControls` registers hidden `Motion/...` controls at start-up
  (sliders, Style/Breathe/Centre lists, On, a pad per style), kept in step through `AlcMotion.save`,
  `setEnabled` and `reload`; the options window's copies learn MIDI and modulate the real ones
  (`AlcMidiMap.menuFor`). Prefs and a scene's `motion=` line take a modulated slider's home; scenes
  keep `Motion/...` values and modulation. Modulation runs on the frame clock, so it only moves
  Motion while Motion is on. Test: `tools/tests/motion_controls.sh`.
- **Mac port:** done 2026-12-12 (see "Mac and NDI" above). Still open: signing and notarising the app (needs an
  Apple Developer account), Claude Desktop setup from an installer on the Mac (by hand for now),
  pen tablets on the Mac.
  In-app updates on the Mac (2026-12-18): `AlcUpdater` writes `update/install-and-restart.sh` on the Mac
  and Linux (`posixScript`): wait for the pid (`kill -0`), `cp -f` each file (log each), then start
  again: `open <app>` when the launcher passed `-Dkinseam.app`, else this Java with the same JVM
  options minus `-Dkinseam.testAutoInstall`. On the Mac the jar and modules in ~/Kinseam are what
  runs; `lib/` files in an update do nothing there (natives load from the bundle). Tests:
  `UpdaterScriptCheck` (runs the script), `tools/tests/update_posix.sh` (end to end on Linux: quits,
  copies, backs up, comes back on the new jar). `open` itself only runs on a real Mac.
- **Web version:** a first demo 2026-12-12 in `web/` (one page, plain JavaScript and Canvas 2D:
  Silk Ribbon, Glitter and Pulse Dots look-alikes, two colours, Motion, Freeze, microphone or
  file input with the five bands and a kick detector; test `tools/tests/web_demo.js` in headless
  Chromium). Next steps if it grows: publish it on GitHub Pages, port more brushes, move drawing
  to WebGL/WebGPU, then MIDI (Web MIDI) and scenes. A full rebuild is still 15–25 sessions.
  2026-12-18: seven brushes (adds Frequency Bloom, Circuit Trace, Waveform Calligraphy, Gradient
  Trail; Calligraphy stores the music on each point as it is drawn) and GitHub Pages
  (`.github/workflows/pages.yml`, from master; Pages must be switched on with Source: GitHub Actions).
- **Kinseam Player:** done 2026-12-12 as Session > Player... (see "Player" above). Still open:
  playing a recording in sync with the DJ's recorded mix, and live stream sync. Design proposal
  (not started, needs Jacob's pick): `docs/superpowers/specs/2026-12-12-mix-sync-design.md` -
  render a video of the set against the mix file (recommended), live alignment by fingerprint,
  or OBS sync offset for streams (documented in the manual).
  2026-12-18: Jacob picked streaming (OBS offset), and React late is done: Audio panel slider
  0-2000 ms (remembered), MCP `audio_setup react_late_ms`. `AlcAudioDelay` holds the raw samples
  back in front of `process`, so beats, bands, waveform and pitch all shift together; a new
  delay starts from silence. Drawing is not delayed. Test: `tools/tests/react_late.sh` (demo
  drum loop: at 1500 ms the next kick came 1.51 s later) and `AudioDelayCheck`.
- **New brushes from Jacob's list (2026-12-18):** Frequency Bloom, Harmonic Lattice and
  Waveform Calligraphy done (see above). All three need a pass with real music. Vortex was folded into Bloom's Spiral.

Offered, not yet asked for:
- Limit how many strokes react at once.
- Pen timing diagnostics.
- Colour images in Texture Fill keeping their own colours.

## Syphon input on the Mac (2026-12-18)

`libsyphonbridge` has a client too (`sbr_*`, JNI `SyphonBridge.rxCreate/rxReceive/rxWidth/rxHeight/
rxSenderName/servers/rxRelease`), the same shape as Spout's receiver: `rxReceive` returns 0 no
server, 1 frame, 2 size changed (the frame is held back and handed over on the next call), 3 nothing
new. Metal only (every Mac on macOS 12 has Metal): `SyphonMetalClient.newFrameImage` is blitted to a
shared buffer and its rows reversed (Syphon surfaces are bottom row first). Servers are listed as
"App - Name"; a wanted name matches that, the name alone or the app alone; "" takes the first server
that is not this app's own (no feedback loop). Directory and client creation run on the main thread.
`AlcSpoutIn` picks Syphon or Spout by OS; the Spout/Syphon window shows the Input section everywhere.
CI (`mac.yml`, also on claude/round2): `SyphonReceiveTest` receives the Java sender for Metal, OpenGL
and flipped servers and checks size and the test pixel. The dylib in `lib/` comes from
claude/mac-port-ci after that run.

## Manual extras (2026-12-18)

- `tools/manual/brush_gallery.py` (with `start.sh`): every brush draws a wave, a circle and a spiral;
  pictures in `docs/manual/brushes/`, table in `docs/BRUSHES.md`.
- `tools/manual/shots.py <tag>`: the window and the Spout/Syphon options window, painted by Kinseam
  (MCP `screenshot` view `window`, and the new view `panel` with `title`). `manual-shots.yml` runs it
  on GitHub's Windows and Mac machines and puts `manual/*.png` on claude/mac-port-ci.
- `tools/manual/node-guide.sh`: the node by node part of `docs/NODES.md` and `docs/manual/nodes/*.png`, from `AlcNodes` and
  `tools/manual/nodes/examples.txt` (a small brush and a tip for each node). A new or changed node: add its example, run it.
  `NodeGuideCheck` in the suite fails until you do. `node_steps.sh`: the pictures of the ten steps, made with the real mouse.
- `tools/manual/make-pdf.sh`: `docs/Kinseam-Manual.pdf` from MANUAL.md + NODES.md + BRUSHES.md (pandoc, then
  Playwright's Chromium; style in `manual.css`). Re-run it after changing the manual.

## Render Video (2026-12-18)

The design's option A (`docs/superpowers/specs/2026-12-12-mix-sync-design.md`). `AlcTime.ms()` replaced
every `System.currentTimeMillis()` in src/ and modules-2.0/ (193 calls; the same value unless a render
runs). `AlcRender.render`: the music input rests (`AlcAudio.pauseForRender`), the frame clock's loop
rests (`setRendering`), and for each frame the virtual clock moves on 1/fps, the mix's samples for that
frame (ffmpeg decodes from the offset as mono s16le at 44.1 kHz; `samplesFor` loses none) go through
`AlcAudio.process`, `AlcFrameClock.renderTick` runs on the Swing thread, and `AlcControl.outputImage`
(what Spout sends) is fitted into the video size and piped to ffmpeg as BGRA. The output is cut with
`-t` to the frames (not `-shortest`: a long mix would freeze the last frame, a short one would close
the pipe). Songs play with `AlcSongs.cueForRender` (no tempo stretch), one after another, on one canvas.
Seeds from `nanoTime` stay random, so two renders differ in detail. ffmpeg is not bundled: found via
-Dkinseam.ffmpeg, Kinseam's folder, lib/, the PATH, /opt/homebrew/bin and /usr/local/bin.
MCP `render_video` (background, poll for progress). Tests: `RenderMathCheck`, `tools/tests/render.sh`
(writes a Song file, since the recorder takes only the real pen; checks size, length, sound, the
stroke on time, the brush reacting more in the kick half, live again after).
Seen while testing (not new): Kinseam sometimes fails to start with a Nimbus ClassCastException in
`AlcShortcuts.setupWindow` - the window is built on the main thread while Swing's thread touches
the same styles. Building the UI on the Swing thread would fix it.


## Graphics card overlap and a finer frame report (2026-12-19)

From a 93-stroke test on an RTX 5090: 40 fps with the Swing thread 100% busy and the processor at 4%
- every step ran in a line on one thread, and 10.6 ms of each frame was the Swing thread waiting for
the card. `AlcGpu.Engine.frame` is now two steps: `plan` (Swing thread, no OpenGL: the cached-base
bookkeeping, geometry, and a copy of what the card needs of each shape - flags, fan size, blend,
paint, mirror transforms - so the card never reads a shape a brush is changing) and `draw` (card
thread, reads only the plan). `AlcGpu.overlapped` plans frame N, collects frame N-1 from the card
into the canvas image, and hands N to the card without waiting; the card draws it while the brushes
step for N+1. Two vertex buffers in turn (at most one frame in flight). The picture is one frame
behind, as the pixel-buffer copy back already was. The first frame of a run is drawn and copied
straight away; when frames stop, the flush timer puts the frame in flight on the canvas (never
waiting for the card: it looks again 8 ms later) and bumps the frame serial so Spout sends it. A
processor frame drops what the card was drawing. -Dkinseam.gpuPipeline=false gives the old way.
The frame report gained: Swing tasks by what posted them (the runnable's class, from the event's
description), the time Swing spends repainting windows, repaint requests per window part (a
RepaintManager subclass), and pieces inside parts (the canvas picture onto the window; the card
wait and copy). Tests: the same fixed shapes drawn with the overlap on and off give identical
screenshots; blend.sh with GPU=1.

## Brush Lab: recipe brushes and Edit on every brush (2026-12-19)

- `AlcBrushEntries`: the brush list as entries (a module, or Brush Lab plus one of the artist's
  recipes, `AlcRecipes.userNames()`). `find` prefers modules, so a recipe named like a built-in
  brush never hides it. `select` picks the module then `AlcRecipes.setCurrent`. The Brushes panel
  (`AlcBrushPanel.fill`), the Create menu (`AlcToolBar.refreshRecipeItems`) and MCP
  `list_brushes`/`select_brush`/`kinseam_status` ("recipe") all use it and follow
  `AlcRecipes.addListener`.
- Edit: `AlcBrushLabWindow.openFor(module)`: Brush Lab shows the recipe card; any other brush
  shows `AlcBrushEditView` (a mirror of the section's visible sliders, switches and lists; "+ wire"
  is an `AlcModulation` binding keyed "Brush/Slider"; a drag on the mirror calls the real slider's
  setValue, so Modulation takes it as the new home). Toolbar button "Brush Lab" (lab.png) after
  Performance; an Edit... button in the Brushes panel's Properties.
- Presets keep wires: `AlcPresets.saveWires/loadWires` (`wires=true`, `w:<slider>=source|depth|smooth`).
  Old presets have no `wires` key and leave the current wires alone.
- MCP `brush_lab` actions edit / wire / unwire / save_preset. Tests: `PresetWiresCheck`,
  `BrushEntriesCheck`, `tools/tests/labedit.sh`.

## Tab hides everything; the installer closes Kinseam's Java (2026-12-19)

- Tab: `AlcHideAll` remembers the toolbar, colour bar, menu bar and every visible Dialog/Frame owned
  by the main window, hides them, and on the next Tab shows exactly those again (panels come back
  with `setAutoRequestFocus(false)` so the keys stay with the main window, which is not raised
  over them). Shift+Tab is the old colour-bar flip. Test: `HideAllCheck`.
- Installer: Claude Desktop runs the MCP bridge on `<Kinseam>\runtime\bin\java.exe`, so Kinseam's
  Java stays open with Kinseam closed and locks `runtime\lib\modules`. `tools/installer/kinseam-close.ps1`
  (packed into `$PLUGINSDIR`) lists or closes only Java whose path is under `<Kinseam>\runtime\`:
  windows get CloseMainWindow and up to 15 s, then Stop-Process. The installer asks on leaving the
  folder page and checks again before replacing the runtime (three tries, then asks the person to
  quit Claude Desktop); the uninstaller asks too. No PowerShell: the old behaviour. Test:
  `tools/tests/installer_close.sh` (pwsh 7 on Linux; the window close path needs Windows).

## Motion: Tunnel, Fog, and animated strokes that move with Motion (2026-12-19)

- `AlcMotionMath.TUNNEL`: scale about the centre by `factor^(1 + 2d/R)` (d the stroke's middle from
  the centre, R half the diagonal), plus Spin and Drift. `fog(fog, c, bounds, view)` gives the fade.
  The settings line has an eleventh field, fog; ten-field lines read with `FOG_DEFAULT` (40).
- Carry: `AlcShape.setCarry(t)` draws the stroke moved by t without touching its path (the brush
  keeps writing in its own coordinates). `drawPath()` (cached) is what every renderer draws:
  AlcCanvas, AlcParallel, AlcOutline, AlcGpu's geometry cache, AlcDotSprites (stamps through the
  carry). `drawBounds()` and the snapshot (`AlcCanvasStore.savedPath`) use it too. `setFade` scales
  the drawn alpha (`getPaint`, `drawAlpha`). Carry and fade bump `changes` for the draw caches but
  not `ownChanges()`, which the audio reactions use to notice a brush redrawing a stroke.
- `AlcMotion.stepShapes`: a stroke whose path a brush replaced since the last frame is live, and its
  carry grows by this frame's move. A carried stroke with no new path for `QUIET_FRAMES` (15) is
  baked (`bakeCarry`). Before that it keeps being carried, so a brush skipping a frame doesn't make
  it jump back. Tunnel sets the fade and, with "delete strokes" on, returns strokes whose draw
  bounds are fully off the view, or that have shrunk under 0.4 px or faded under 0.02 while zooming out.
- Controls: Motion/Fog (slider, MIDI, Modulation) in the Motion options; MCP `motion` takes
  style "Tunnel" and `fog`. Tests: `MotionCheck`, `CarryCheck`, `MotionCarryCheck`.
- Limits: a brush that pauses for more than 15 frames and then resumes from its own stored points
  jumps back (its carry was baked). While a stroke is carried, the eraser and canvas flips see the
  brush's coordinates.

## Clips: record a drawing, fire it from a pad (2026-12-19)

- `AlcClip`: the model and the `.kclip` text file (Clips folder, `-Dkinseam.clipsDir` for tests).
  A clip is the pen events of each stroke (time, x, y, pressure, pen type) relative to the
  clip's centre, with the brush's name and a snapshot of its fields (`AlcPreviewSandbox.snapshot`:
  `SimpleClassName.field`, colours as ARGB hex, enums by name) and the canvas styles. Pauses
  longer than 2 s are squeezed. Brushes that can't run as a copy (MidiBrush) are kept as "stills":
  the finished paths.
- Firing (`AlcClips.fire`): each brush in the clip runs as a private copy in an
  `AlcPreviewSandbox` (its own sandbox canvas; the live preview's mechanism), fed the recorded
  pen events at the chosen speed. `AlcClipRun.follow()` keeps a stand-in `AlcShape` on the real
  canvas for each of the copy's shapes, placed by translate+scale (`AlcClipStandIn`), and only
  re-copied when the source's `changes` moves. So Clear, Undo, Motion, saving and Spout treat a
  clip like ordinary strokes. A stand-in removed from the canvas (eraser, Undo, Motion delete)
  drops its source from the copy; nothing left freezes the run.
- At most 8 runs animate (`MAX_ANIMATING`); the oldest is frozen (boxes disposed, stand-ins kept)
  when a 9th fires. One shared `AlcClockTimer(16)` ticks all runs. Each fire is one Undo step.
- Songs: action `Q` ("speed|name", position as canvas fractions) recorded by `AlcSongs.clip`;
  playback fires through `AlcClips.fire` (Instant when seeking). A missing clip warns once.
- MIDI keys `clip:<name>` and `cliprecord`; sliders "Clip size" (10-100) and "Clip speed" (1-16,
  17 = Instant), MIDI-learnable, stored under `org/alchemy/clips`. Sets carry `Clips/*.kclip` and
  that node. MCP tool `clips` (list, record, stop, fire, delete).
- Not replayed: affects and the second colour. Strokes from a playing Song aren't recorded into a
  clip; strokes drawn over MCP are.
- Tests: `ClipFileCheck`, `ClipSnapshotCheck`, `ClipStandInCheck`, `ClipScheduleCheck`,
  `ClipKeysCheck`, `ClipSongCheck`, `tools/tests/clips.sh`.

## Living SVG

- `AlcLiving` records every stroke as it is drawn (always on, in memory), `AlcLivingDrawing` is the text it is
  kept as (one `key=value` a line, version 1), `AlcLivingRun` plays an opened one. File > Export's SVG carries it in
  `<metadata><kinseam:drawing xmlns:kinseam="urn:kinseam:living">`, gzip and base64. Never any sound.
- Playing: each brush runs as a private copy (`AlcPreviewSandbox`, as Clips do), with the recorded recipe, seed,
  colours, palettes and pen; the canvas gets a stand-in for each shape (`AlcShape.opened`, so the brush in use
  doesn't take it for its own: `AlcMusic` would swell it).
- `AlcShape.drawn` ties a shape to its stroke. `newDrawn` is the stroke being drawn or grown now.
- What the stroke limit removes goes through `AlcLayerLimit.removeShapes` to `AlcLiving.trimmed`: kept, with when it
  left (`gone`). Undo and Clear don't go there.
- Only Brush Lab strokes are fed at their recorded times (`AlcTime.pretend`): other brushes keep one clock for all
  their strokes, and going back in time upsets it.
- Reading an SVG never fetches anything outside it (no DTDs or external entities).
- Tests: `LivingSvgCheck`, `tools/tests/living.sh`.

### Grain X / Grain Y and hit randoms (claude/grain-move-random)
- `Ln.grainx` / `Ln.grainy` (-400..400 px, 0 = not written) slide a layer's grain inside it: BrushLab passes them
  through `Grain` to `AlcShape.setGrain(name, strength, size, ox, oy)`, and `AlcGrain.paint(..., ox, oy)` moves
  the TexturePaint's anchor (whole px, within one tile, so the paint cache stays small; the tinted picture is
  shared). The GPU path and SVG export both read the anchor. Shown in the Lab only with a texture.
- `AlcLab.HITS` = Kick / Beat / Snare / Hat / Bar random. `AlcLab.hits(source)` is a count that rises on each
  hit (kick/snare/hat from AlcAudio, beat/bar from the tempo clock's `beatsNow()`); the wire's input is
  `hash(seed + mark, count)`, so every mark rolls again on each hit. Live reads the count now; Ink stores it per
  point in `inked` as it is drawn. They are not music levels (`music()` gives 0, no envelope).

### Brush list, Brush Lab adjustments (claude/brush-list, 2026-12-21)
- `AlcBrushList` (BRUSHES tab of `AlcAudioDock`, key **L**; B stays Repeat): rows built by the static,
  testable `build(brushes, query, chip, current, opened)`; kind icons from `KINDS`, stills from
  `AlcBrushPanel.loadPreview` (frame `STILL_FRAME`). Brush Lab presets are grouped per recipe with
  `AlcPresets.listValue(m, p, "Recipe")`. `AlcPresets` gained listeners, `lastLoaded`, `rename` (moves the
  MIDI binding too). `AlcBrushPanel` now shows only Preview / Stroke / Properties (no tile list, no still
  loading or row timer). Search swallows plain keys in `processKeyBinding` so shortcuts don't fire.
- "Recipe" is shown as "Brush" (`AlcSubComboBox.setLabel`); the stored key stays `Recipe`, so old presets,
  scenes and songs load.
- `AlcRecipe.MAX_WIRES = 4`; `primary`/`secondary` parse as `mine`/`second`. `duplicateLayer`, `moveLayer`
  keep wire targets in step. Gradient `two:#rrggbb,#rrggbb` (`twoGradient`/`twoColours`), picked with
  `AlcColourSwatch` (an `AlcColorPicker` in target mode: it never touches the drawing colour).
- `AlcSliderBox.attach` gives Lab and Edit sliders a typed number box and right-click back to default.
- `AlcModule.sizeSlider()` lets the Puck and `[` / `]` drive Brush Lab's Size.
- Palette strip right-click sets Secondary; the strip's paint loop now advances `mCounter` (was `m`), so
  swatches are as wide as the click maths assumes.
- Tests: `BrushListCheck`, `SliderBoxCheck`, RecipeCheck/LabWindowCheck additions, `brushlist.sh`,
  `palette_right.sh`, `puck.sh`.

### Side panels inside the window (claude/side-bays, 2026-12-21)
- `AlcSideBay`: a JPanel per edge in the main window's JLayeredPane (layer 2, bottom of the layer: over
  the canvas, under the toolbar and colour bar). It holds a panel's content pane; the inner `Grip` drags
  the width (min 230, laid out no wider than half the window) and clicks to slide shut (12 px strip,
  150 ms). Prefs `org/alchemy/bay/left|right` (width, shut). Opaque with mouse listeners, so the canvas
  under it never gets the pen.
- `AlcSideBay.Host`: the dialog keeps all its state and code; `moveIn()` hands its content pane to the
  bay (the dialog gets an empty one and hides), `moveOut()` takes it back. `AlcAudioDock` /
  `AlcBrushPanel` gained `isInside()`, `setInside(boolean)` (pref `inside`, default false) and
  `isOpen()`, which replaces `isVisible()` everywhere it meant "open".
- `AlcWindow.layoutBays()` sets the bays' insets: with the toolbars pinned they sit between the top
  toolbar and the colour bar; otherwise the bars slide over them. Re-run on window, toolbar and colour
  bar component events.
- `AlcHideAll` (Tab) also closes and reopens open bays. View menu items track the choice
  (`AlcMenuBar.sidePanelsChanged`). MCP `show_panel` takes `inside` and returns `place`.
- Tests: `SideBayCheck`, `tools/tests/sidebay.sh` (robot drags on this display leave only the pen's
  guide line, so the "no stroke through a bay" check compares canvas pixels).
- Brush Lab layer list (same branch): rows are shown top = last layer (drawn over the others), like a
  layers panel; `rowOf`/`layerAt` map rows to layers. Move up = `moveLayer(i, +1)`. Rows read
  "Layer N: type, colour" and refresh on every change, so a move is visible. Rendering already
  followed the array order; `tools/tests/layerorder.sh` pins it (two ribbons, the later one's colour on top).

## Brush Lab: colour alternates and Gradient start (2026-12-21)

Colour rules `alt1` / `alt2` ("Colour alternate 1/2"): solid, from the layer's own pair `Ln.alts =
#rrggbb,#rrggbb` (`Layer.alt(which, fallback)`; empty or broken falls back to Primary/Secondary). The
Two colours squares edit `alts` (and the `two:` gradient when it is on); old recipes with a `two:`
gradient migrate their pair into `alts` on load. `gradstart` (0..100, default 0, wireable, saved only
when set): "hold then blend" via `AlcLab.hold(t, start)` = 0 up to start, then (t - start) / (1 - start).
Used for along and across: ribbon GradientPaint start point, Steps bands, mark slots, fill paints.
Tests: RecipeCheck, LabMathCheck, LabWindowCheck, `tools/tests/labcolours.sh`.

## Brush Lab: Follow shape (2026-12-21)

Colour rule `inward` ("Follow shape"): rings that follow the outline from the edge (first colour) to the
middle (last), each an even depth thick. `AlcAreaFill.Depths`: the region rasterised on a grid (cell =
longest side / 480, 0.5..4 px), an exact Euclidean distance transform (Felzenszwalb), and marching-squares
contours at each depth, traced into closed even-odd paths (near-collinear points dropped). Ring 0's outer
edge is the region's own outline; each ring reaches 0.5 px under the next (0 with grain). Fewer rings
than Steps where the shape is too thin (depth / cell). A pure Area inset (subtracting a round-capped
stroke) was tried first: 4.6 s for 32 rings of a 400-point loop, and wide strokes left wrong insides; the
distance map takes about 40 ms. Used by shape layers, ribbons (rings of the ribbon outline) and fills;
lines and marks treat it as across. While the pen is down a shape shows its first colour; the rings are
cut at pen-up and kept per layer in the Stroke, cut again when the outline changes (at most every
150 ms for a moving one). Gradient start holds the outer rings. Tests: FollowShapeCheck, RecipeCheck,
LabWindowCheck, `tools/tests/labcolours.sh`.

## Brush Lab: pins, variations and Hold (2026-12-21)

Spec `docs/superpowers/specs/2026-12-21-pins-variations-design.md`, plan `docs/superpowers/plans/2026-12-21-pins-variations.md`.
The brush file (`AlcRecipe`) keeps `pins = a, b` (up to 8 setting keys, dropped if the setting goes),
`toolbar.<size|reaction|steps|angle|rows|gap|outline> = n`, and variations: `variation = Name` then
`[Name] key = value` lines holding only what differs from the base (an old reader skips the bracketed
lines and sees the base). `resolve(name)` applies them; `diff(base, edited)` makes them; layer moves and
removals renumber pins and variation keys. Variations never change layers. `AlcRecipes.variation()` is the
one in use ("" = base; reset on a brush change); the Lab's unsaved copy draws only while the toolbar is
on the variation it edits. The Brush Lab toolbar has a **Variation** list and fixed sliders **Pin 1..8**
(0..100 along the setting's range; `AlcSubSlider.setLabel` shows the setting's name while the title stays
"Pin N" for MIDI, presets, Scenes and Songs). A moved pin lives in BrushLab's `pinLive` and goes into new
strokes only; a new brush or variation clears it. Brush list: VARIATION rows, Save as variation
(variation overrides + toolbar values + moved pins), MIDI key `variation:<brush>/<name>`, Turn presets into
variations (pads move; presets stay; only pads name presets). `AlcHold`: brush changes from Scenes
(the brush and its own values, as one change) and Songs (`B`, and brush-module `K` while Hold is on or a
change waits) queue while the pen is down (run at pen-up from `AlcCanvas.mouseReleased`) or while Hold
is on (run in order when let go). Hold button in the brush list header (MIDI "Toolbar/Hold"), Shift+H,
MCP `hold`. Built-ins come with 2-4 pins. Tests: RecipeCheck, LabMathCheck, LabWindowCheck,
BrushListCheck, HoldCheck, `tools/tests/pinsvariations.sh`.

## Brush Lab: node brushes (2026-12-24)

Spec `docs/superpowers/specs/2026-12-24-brush-nodes-design.md`, plan `docs/superpowers/plans/2026-12-24-brush-nodes-1.md`.
A Brush Lab brush may be a graph (`AlcRecipe.graph`, file `Brushes/<name>.nodebrush`) instead of layers.
The files, all in core:

- `AlcNodes`: the catalogue (sockets, settings, tips; `describe()` is Claude's list). `AlcGraph`: nodes and
  wires, and their text; unknown nodes and unread lines are kept. `AlcGraphRules`: what may join what,
  and the words that say why not.
- `AlcGraphRun`: works a stroke out, only the nodes whose input changed. `AlcGraphNodes` holds what each
  node does, `AlcGraphParts` the pen's points and the music it is given. `AlcGraphHeard` is the real music.
- `AlcGraphPins`: the pins' values by brush name, shared by every stroke. `AlcGraphBrushes`: the five built in.
- `AlcGraphEdit`: every change with undo. `AlcNodeCanvas` (with `AlcNodeBox`, `AlcNodeFinder`, `AlcNodeSkin`),
  `AlcNodeBrowser` (the Add node list), `AlcNodeSide` (the panel) and `AlcNodeStroke` (the test stroke) make up `AlcNodeView`, which
  the Lab window shows. `AlcNodeTidy` lays out nodes here and in Puppet Layers.
- `AlcGraphCost`: what each node costs.

The My SVG node (2026-12-25, plan `docs/superpowers/plans/2026-12-25-node-svg.md`): `AlcSvg.doc` reads a file
(colours by `AlcSvgStyle`, outlines turned into shapes, limits, nothing outside the file is fetched) and
`AlcDrawing` holds it, never changed: neighbours of one colour are one part, all paths non-zero with their
outsides one way round, the longer side 1. It is saved in the brush as `svg <node> <colour|layer> <opacity>
<path>` lines in thousandths; what is saved is what draws. `AlcGraphNodes.Drawn` makes the marks; with File
colours the Layer makes a piece for each part (`Marks.parts`, `drawPart`), in three sets (every third mark) when
there are at most 21 parts, so a drawing covers its neighbours whole. `AlcNodeCanvas` reads a file on a
thread of its own; only the latest counts. Tests: SvgCheck, DrawingCheck, SvgNodeCheck, SvgEditCheck.

Previews (2026-12-25, plan `docs/superpowers/plans/2026-12-25-node-previews.md`): `AlcNodePreview` draws what
the test stroke's run already holds for a node (`Op.paths`, `points`, `marks`, `pieces`), and keeps the picture until
that node's stamp moves. `AlcNodePreview.All` paces them: at most about 4 ms a tick (one picture at least), then a
rest of ten times what was spent. `AlcGraphRun`'s `also` works out nodes that don't reach the Brush; the module never
passes any. Open is `set <node>.preview = on` in the brush. `AlcNodeBox.y` is where a node is shown, `Node.y` where it
was put: `AlcNodeCanvas.place()` pushes, `put()` goes back from a shown place to a saved one. Tests: PreviewCheck,
PreviewCanvasCheck.

Several at once (2026-12-25, plan `docs/superpowers/plans/2026-12-25-node-select.md`): `AlcNodeCanvas.chosen` is
the selection in the order picked, `selected` its last. A drag on empty canvas is `BOX`; Space or the middle button
pans. `AlcGraphEdit`'s group calls are one undo step each; copied nodes are brush-file text on the ordinary clipboard,
so anything that isn't a brush is refused by `AlcGraph.isGraph`. A group is let go by `land()`: nothing may jump, and
the nodes keep their distances. A new node never takes the id of a pin that was moved (`AlcGraph.freshId(type, pins)`):
undo may bring that one back, and strokes may still follow it. Tests: GraphGroupCheck, NodeSelectCheck.

The module draws a node brush's strokes as one shape a layer (extra shapes join the stroke's undo
step). Tests: Graph*Check, Node*Check, `tools/tests/nodes.sh`.

## Stroke shading: Metal, Glass and Travel (2026-12-23)

Spec `docs/superpowers/specs/2026-12-23-stroke-shading-design.md`, plan `docs/superpowers/plans/2026-12-23-stroke-shading.md`.
Recipe keys `Ln.shading = flat|metal|glass`, `Ln.depth` (0..100, 50), `Ln.travel` (0..100, 0), written only
when used; `AlcShape.setShading(kind, depth, travel)` (copied by clone, Clips' stills as `stillshade=`).
Only a change of kind bumps `changes` (Glass leaves the main picture); Depth and Travel are read fresh each
card frame. The card (`AlcGpu.Engine.shade`, after the strokes, before effects): the shaded strokes are drawn
again (their outlines appended after the quad in the plan's vertex buffer) into an RGBA16F mask (R Metal, G
Glass, B depth, max-blended; alpha kept for Travel via `writeAlpha`), the glass strokes' paint into an RGBA8
target, and the Travel strips (`AlcGpuShade.travelTriangles`: x, y, along) into the mask's alpha. The mask's height
came from blurring it 4 px and 14 px (replaced by the distance-field bevel, below), and `COMPOSE_FS` relights the frame from a copy of it, straight into msFbo: the
normal comes from the depth-mixed height's gradient, Blinn-Phong (power 8 + 120 x Shine), glass refracts the
copy (which lacks the glass strokes: `F_GLASS` skips them in drawRange) and adds a rim. Radii and Bend scale
with the render scale. Along a ribbon: points 0..n/2-1 out, n/2..n-1 back (as `AlcLab.ribbon` builds them),
each side by its own length. The Stroke light keys live in `AlcGpuFx` (KEYS, presets, MIDI) and
`shadeFrame()` works with the effects off. `AlcGpuShade.startClock()` keeps frames coming while any stroke is
shaded (never created inside a brush preview: `AlcClockTimer` binds to `AlcPreviewSandbox.current` and stops
with it). Timings: 5 timestamp queries a frame, 3 frames in flight; `performance` reports them, and
`AlcShadeCost` puts them in Brush Cost. The processor, saved pictures and SVG draw Flat. The stroke being drawn
is drawn by the processor (as without effects), so it shows Flat until the pen lifts. Built-ins Chrome
Ribbon, Glass Ink, Pulse Lines. Tests: ShadingCheck, StrokeLightCheck, ShadeCheck, ShadeCostCheck,
LabWindowCheck, RecipeCheck, `tools/tests/shade.sh` (GPU=1 too).

## Distance-field bevel and Oil slick (2026-12-23)

Spec `docs/superpowers/specs/2026-12-23-bevel-oil-design.md`, plan `docs/superpowers/plans/2026-12-23-bevel-oil.md`.
Ideas from *OpenGL Insights* ch. 12 (Gustavson: distance fields, jump flooding) and *Graphics Shaders* ch. 16
(Bailey and Cunningham: oil slicks), read on the user's PC. The blur bevel made a thin stroke's height depend
on its width; now `AlcGpu.Engine.shade` builds the height from each pixel's distance to its stroke's edge:
`SEED_FS` (a mask pixel with a neighbour outside, or at the frame's edge, holds the point half a pixel
outwards; RGBA32F, as half floats aren't exact past 2048), `JUMP_FS` (nearest of itself and 8 neighbours
`step` away; steps from `firstStep(widest rim)` halving to 1, then 1 again), `HEIGHT_FS` (rim = (2 + 30 x
depth) x render scale px, quarter round, flat on top; where the stroke is narrower than two rims the rim is
its local half-width, found by walking inwards, doubling then bisecting, until the nearest seed is the far
edge's: no ridge down a thin stroke), a 0.8 px blur of the height, and the normal from its slope in pixels.
Mask R: 1 Metal, 2 Oil slick (max blend: Oil wins an overlap). Oil in `COMPOSE_FS`: thickness = 150 + 500 Film
+ 300 x (how far across the rim) + (200 + 200 swirl) x value noise drifting on `swirlTime`; interference
0.5 - 0.5 cos(4 pi 1.33 T / lambda) at 650/532/460 nm over the stroke's lit colour. Stroke light keys
`film`, `filmSwirl` (ShadeFrame film, swirl = Film Swirl x (1 + 0.5 max(bass, kick)), swirlTime).
`AlcShape.SHADE_OIL = 3`, recipe `oil` (Lab shows "oil slick"); `AlcShadeCost` names "Oil slick shading" with
the shared work. Built-in Oil Ribbon. Tests: ShadingCheck, StrokeLightCheck, LabWindowCheck, ShadeCheck,
ShadeCostCheck, RecipeCheck, `tools/tests/shade.sh` (Depth sets the rim width: 29 px at Depth 90, where the
blur gave 17; 40 and 100 px ribbons match; thin ribbons fully lit; no crease; oil hues, Film, Film Swirl,
oil across metal).

## Fluid Pulse (2026-12-23)

Spec `docs/superpowers/specs/2026-12-23-fluid-pulse-design.md`, plan `docs/superpowers/plans/2026-12-23-fluid-pulse.md`.
Part 1 of 2 (part 2, Driftwood: rigid floating shapes that bump into each other, is still to design).
Every Brush Lab layer has `pulse` (-100..100) and `reach` (0..800 px), saved only when set. `AlcFluid.setSource`
takes a target divergence per cell (1/s); `project()` adds h^2 x it to Stam's div (which is -h^2 x divergence),
after taking each container's (and, with the edge a wall, the open canvas's) mean back out, so a closed space
neither fills nor drains. `AlcPulse.map` is a stroke layer's zero-sum map on the fluid's grid: open cells in and one
cell round it breathe out with a total flux of its outline length per px/s; the same is taken back over a 2-cell
ring Reach px out (chamfer distance) or over all other open cells at Reach 0; wall cells carry nothing.
BrushLab `pulseSource` sums, each frame, map x Pulse now (wires included) / 100 x `AlcPulse.SPEED` (400 px/s) over
the strokes on the canvas, caching each map by its shapes' changeCount, the fluid size, Reach and the walls build.
A wire to Pulse or Reach (`AlcFlowCost.fluidOnly`) doesn't re-lay the stroke, doesn't stop it being a wall, and
doesn't make Brush Cost call it moving. Brush Cost: `AlcFlowCost.pulseCauses`. Built-ins Kick Speaker (Kick wire
-0.6 .. 1 so it breathes back in between kicks: a source alone only ever pushes), Black Hole, Drift Ink.
Tests: FluidPulseCheck, AlcPulseCheck, RecipeCheck, LabWindowCheck, FlowCostCheck, CostProbeCheck, `tools/tests/pulse.sh`.

## Driftwood (2026-12-23)

Flow source `driftwood` (`AlcFlow.DRIFT`, `AlcFlow.fluid(src)` is true for it and Canvas fluid). `AlcDrift`: a
rigid body from the stroke's outline (filled shapes as they are, lines stroked to their width) lined with
particles R = 4 px apart; centre = the middle of the outline's bounds. Each fluid step a body eases (time constant
0.08 + 2 (Weight/100)^1.5 s) to the mean current sampled 12 px outside its outline and to its swirl x Spin, then
moves in substeps of at most R; contacts: particles hashed on a 2R grid, one gathered contact per pair (mean point,
mean normal, deepest overlap, outlines crossing part along the centres), impulse with restitution Bounce, plus a
positional push of at most R a pass; still walls (`AlcWalls.distance/normal`) and the edge the same way. BrushLab
builds the body lazily once the stroke is laid out, steps the bodies with the canvas fluid, and lays the stroke out
with `Body.place` applied to its modified path (Follow scales it). Floating pieces are always in the fluid's wall
map (moving walls, Push; the map is rebuilt each frame while one floats); a second map `stillWalls` (shapes that
don't float) is what they bounce off with Walls: Shapes. At rest (eased out, slow) a piece's flow is done and it is
an ordinary still wall. Brush Cost: `AlcFlowCost.driftMs` (per piece) and the wall-map line. Built-ins Log, Pebble.
Not kept across a reopened session (strokes don't save their recipe). Tests: DriftCheck, FlowRecipeCheck,
LabWindowCheck, FlowCostCheck, RecipeCheck, `tools/tests/drift.sh`.

## Flag (2026-12-23)

Flow source `flag` (`AlcFlow.FLAG = 6`, a fluid source). `AlcFlag`: the stroke resampled to a chain of nodes about
6 px apart (at most 300), position-based dynamics: each node is pulled toward the air (its own wind along the line
away from the pin, turned by Wind angle, plus the canvas fluid at the node) with time constant 0.05 + 0.6 (Weight/100)^1.5 s;
flutter is a push across the wind, a wave running from the pin (wave length 140 (1 + 2 Stiffness) px) that grows
along the flag; Droop pulls down at up to 900 px/s^2. Then 24 passes (48 for Both) of length links swept from the
pin outward plus softer links to the node after next that keep the drawn bend (Stiffness), and the canvas edge.
Pinned nodes never move. Stroke points ride the chain by arc length; `offsets()` writes the flow state's dx/dy, so
BrushLab's ordinary Flow layout draws it (Follow per layer). BrushLab steps flags in the fluid loop (`stepFlag`,
settings read every step so Live wires work), lays out only when `moved()`, and stops a flag once its wind has eased
out and it is under 1 px/s. Recipe: `flow.pin` (start|end|both, Lab "Pinned at"), flow.wind/angle/flutter/
stiffness/droop (+ weight). Brush Cost `AlcFlowCost.flagMs`. Built-ins Banner, Streamer. Not in v1: shape walls,
the flag pushing the water. Length holds within about 1-2% in strong wind (plain passes, no exact length pass:
both exact forms tried gained energy or crept). Tests: FlagCheck, FlowRecipeCheck, LabWindowCheck, FlowCostCheck,
RecipeCheck, `tools/tests/flag.sh`.

## Updater tidy-ups (2026-12-23)

`AlcUpdater.tidy()` at start-up: when nothing in `update/` differs from the installed files (an update has
been applied), the copy (Kinseam.jar, modules/, lib/, notes.txt) is deleted; `update/backups` keeps the newest 3
(`KEEP_BACKUPS`). `AlcUpdateCheck` runs one check or download at a time (`busy`, Swing thread); another click
brings the progress window forward. `AlcUpdateFeed.useSystemProxies()` (first thing in Alchemy's static block)
sets `java.net.useSystemProxies=true` unless given. Tests: `UpdateMinorsCheck` (run from an empty folder).

## Palette Pick (2026-12-23)

- Brush Lab colour rule `palette` = the bottom colour bar's palette strip (`canvas.swatch`), copied
  when a stroke starts; `palette:<name>` (a saved palette) is unchanged.
  `AlcRecipe.isPalette()` covers both.
- `L<n>.pick` (order / random) is now kept for palette layers as well as dots with a drawn nib.
  Random: a shape or ribbon takes one palette colour per stroke (hash of the stroke seed, layer and
  slot), marks take one each (`BrushLab.paletteSlot`). Order keeps the old behaviour.
- The Lab shows a Pick box under Colour for a palette layer (a dots layer with a nib of two or more
  shapes shares the nib's Pick).
- MCP `set_colors` takes `palette` (a list of hex colours) to replace the strip and returns the
  strip as `palette`.
- Tests: `PalettePickCheck` (recipe) and `tools/tests/palette_pick.sh` (draws in the app).
  Remember `./build-module.sh modules-2.0/brushLab <run>/modules` after changing BrushLab.java:
  `./build.sh` does not rebuild modules.

## Flowing strokes on the cores (2026-12-23)

The live frame report on Tron (kinseam-perf-log.txt) had 989 two-second windows under 50 fps in a
day of fluid brushes, down to 5.5 fps; 96% had `brush: BrushLab` on top (~700 ms a second) with the
graphics card drawing (0.1 ms a frame) and the processor at 1% of 28 cores. A Skia (or Godot,
Blender) renderer would not have helped: drawing was not the cost.
Profile (JFR, 39 Tide Ink strokes, 68 ms a frame): 77% in `BrushLab.stepFluid`: `AlcFlow.advance`
47% (of which `thread` 27%), `AlcFlow.gust` -> `AlcFluid.force` 23%, the fluid grid itself 7%.
- **Catch-up spiral**: stepFluid worked through every missed fluid step (up to 500 ms = 30 steps), so
  a slow frame made the next slower. Now at most `CATCH_UP` = 4 fluid steps a frame (real time down
  to 15 fps, slower water below); other flows at most `LIVE_STEPS` = 8 of their 1/120 s steps
  (`AlcFlow.advance(s, p, toMs, maxSteps)`; the 3-argument advance keeps MAX_STEPS for tests).
- **AlcFluid.force**: the Gaussian is separable, so a row and a column of exp() replace one per cell
  (same pushes within 2e-6). 22% -> 6%.
- **AlcFlow.advanceAll** moves strokes with `AlcParallel.forEach` (Performance > CPU cores). Safe
  because advance only reads the fluid (`sample`), the walls (`distance/normal/velocity/enclosed`
  write only into the caller's arrays) and its own Params; each stroke ends bit-identical to moving
  it alone. BrushLab collects Canvas fluid ink after each `f.step()`, and the other flows in a
  pre-pass before the layout loop (Strength's Live wire is read there for all flowing strokes).
  Flag and Driftwood stay serial (they share the fluid's bodies).
- Results: 39-47 strokes on the 4-core test box: BrushLab 64 -> 34 ms a frame (Cores 2). On Tron,
  150 strokes a water step: 1 core 3.26 ms, 2: 1.64, 4: 0.81, 8 (default): 0.41, 16: 0.32.
- Tests: `FlowSpeedCheck` (same pushes, bit-identical strokes on many cores, capped catch-up);
  `FlowBench <strokes> [max cores]` prints the table (it puts the Cores setting back).

## Driftwood pieces bump with their silhouette (2026-12-23)

Found on Tron with .36: four or five of the example Leaf (halo outline 16, fill, rim outline 4,
Driftwood) froze Kinseam at ~1 fps; thread dumps all in `AlcDrift.collide`. `BrushLab.makeDrift`
hands every layer's outline to `AlcDrift.body`, which lined each edge with particles R apart: ~5
rings in a 16 px band (280 particles a leaf). Touching pieces then put dozens of particles in every
hash cell, and .36's uncapped catch-up (up to 30 fluid steps a frame) multiplied it.
`AlcDrift.body` now unions several shapes into one Area first, so only the outer edge of everything
solid is lined (64 particles for that leaf); one shape is lined exactly as before. Seven touching
leaves: 2.26 -> 0.47 ms a step; 12 crowded leaves in Tide Ink water: 57 fps, BrushLab 7 ms a frame
(4-core test box). Test: `DriftLayersCheck`.

## Driftwood at scale: bumps on the cores, quick bumps, wall-map silhouettes (2026-12-23)

The artist piled 216 three-layer Leafs (after the silhouette fix): 44 fps on Tron, frame thread
100% busy, 5% of the machine. Thread dumps: `AlcDrift.collide` and `AlcWalls.fill`/`line` from
`BrushLab.updateWalls`. Ideas from *Multithreading for Visual Effects* (Coumans: parallel
contacts; Lait: per-thread buffers merged in a fixed order; Henderson: work only where it changed);
nothing copied from the book.
- **Could-touch test** (was every pair with `Math.hypot`): pieces sorted by left edge, swept along x.
- **Particle grid**: a dense grid over the particles (cells 2R, doubled while it would be over
  max(65536, 8 x particles) cells), particles copied into row-sorted order, so a particle's
  neighbours are three contiguous runs (was 9 scattered hash buckets). One core 14.5 -> ~4.5 ms
  a step on the test box.
- **Cores**: from 24 pieces (`SHARE_FROM`) the gather runs in chunks (`cores x 4`), each chunk its own
  `Touch` pool and pair table; touches resolved serially in chunk then piece order, so results are
  bit-identical on any core count (`DriftCoresCheck`). `couple` and `hold` run per piece on the cores
  (both touch only their own piece; the fluid and still walls are read-only during the step).
- **Quick bumps**: a piece faster than `COARSE_SPEED` (100 px/s incl. spin at its far end) is hashed
  and held with every other particle. Pref `org/alchemy/perf quickBumps` (Performance window). A
  600 px/s leaf thrown at a still one never gets closer than 8 px (2R).
- **Wall map**: a floating piece goes in as `Body.outline()` (the union it bumps with, flattened at
  0.5 px, its half-thickness cached) transformed by carry * move, not each layer. The shapes that
  don't move are drawn once and kept (`AlcWalls.beginOver(sig)` / `keepBase()`, pixels copied in);
  only pieces are drawn on top: identical map (`WallsOverCheck`). Symmetry copies keep the layers.
  The distance/containers pass (`end()`) still covers the whole grid: now about half the map's cost.
- Tron, 216 leaves: water step 6.8 -> 1.4 ms on 8 cores (2.8 ms on 1); into the wall map 2.4 -> 1.1 ms.
  Test box (4 cores, software painting): the 216-leaf pile 15 -> 30 fps.

## Brush Lab live strokes: rest when unchanged, settings looked up once, laid out on the cores (2026-12-24)

Tron's frame logs (33,301 two-second readings): the slow ones were Brush Lab (5,987) and screen
paint (348); every other brush together once. Profiling 60 of the artist's live-wired strokes
(Swath, Shoal, Crepe, Everyday Sketch): `Stroke.value()` was 27% of the frame thread
(`recipe.get` parsing the key, `wiresFor` scanning every wire into a new list, `pre + "size"`
built per call), and every live stroke was laid out every frame even in silence.
- **Rest**: `liveKs()` is each Live wire's multiplier now (music: its envelope; Age; a hit
  random's count; Random and Noise NaN = always new). A stroke is laid out again only when one
  moved more than `SHOWN_TOLERANCE` (0.2%) since `layout()` recorded `shown`, a hit came, or its
  flow moved it. Quiet music: 30 strokes 1800 -> 0 layouts a second (`lab_speed.sh`).
- **Settings once**: `Stroke.Slot` per setting (home value with Size, wires, each wire's source
  kind and curve), found by layer and the literal name (`value(pre, "size", ...)`, identity maps).
  Checked against the old path on 220 million values: same bits (one live Kick random whose count
  moved between the two reads). `value()` 27% -> 5% of the frame thread.
- **Cores**: `animate()` picks the strokes (budget `BUDGET x cores/2`), `layoutAll()` lays them out
  with `AlcParallel.forEach`, each stroke's `put()`s queued in `pending` (with the layer's shading
  captured), then `commit()` in stroke order: the canvas is as if laid out on one core (checked:
  65,639 parallel layouts, each re-laid serially at the same `now`, all identical). `unit()` is
  synchronized (`AlcStamps`' cache isn't thread-safe). Follow-shape rings are timed by the frame's
  `now`, not the wall clock (repeatable, and right under a video render's clock).
- Next: the marks themselves (`AlcLab.mark`, 26% now): a rough mark does `atan2` and three `sin`s
  per outline point; the angles depend only on the unit and Stretch, so they could be kept per unit
  (changes the shapes by rounding only). Then the 3.3 ms "copy back" on Tron.

## Convert to Nodes (2026-12-25)

`AlcGraphConvert` writes a slider brush as a graph. Every node it makes carries `like`: `"2"` (made as slider layer 2)
or `"L2.size"` (decides that setting). A `like` node takes its chance from the slider brush's own numbers (stroke seed,
list index `At.m`, target name), rounds colours to the same slots, tapers at the exact place along, and draws one shape
per strand in slot order. Nodes without it are untouched. `AlcGraphRamp` holds the slider brush's colour rules;
`AlcGraphLife.Crawl` and `Repeat` its inchworm and copies (a Layer applies `Repeat` to finished shapes).
- **Proof**: `NodeConvertCheck` draws each built-in both ways at seven moments of the same tune and compares every shape
  (0.05 px, one colour level, gradients, grain, shading). `NodeColourCheck` does it for every colour rule on every kind
  of layer. 65 of 69 convert; the others are refused by the part's name (`why()`).
- **One known difference**: while the pen is down a slider brush uses the last frame's music and nodes use now's.
- Inside a `Marks` inner class, `set(...)` and `shades()` are the marks' own: say `Grow.this.shades()`. That mistake gave a
  Grow or Contours layer one colour where it should have had a run of them.

## Ripple: the skin of the canvas fluid (2026-12-26)

`AlcRipple` is a damped spring sheet (a height a cell, 1/120 s steps) over the canvas. Strokes push it by a soft mask
of their outline (`life.ripbass`, `life.ripkick`, heard through `AlcBreathe` and `AlcRipple.Beat`: only what changed, or steady bass
holds the water up and no beat shows), the pen drops into it (`life.rippen`).
Ink is drawn moved down its slope: `Stroke.rx/ry`, added after the flow's `dx/dy` in the layout and in the node
brushes' `Mover`. The flow never sees it, which is why ink returns to where the flow has it by then, not to an old
place. `life.ripstir` puts a share of the push into the fluid through `AlcPulse.map`. A limiter (`held`) scales the
whole sheet when a wave would fold neighbouring points over each other. Its outermost cells
must stay 0 (a push there never ends, and the limiter then hides everything else). Flat, it sleeps. Ink displaced now isn't a wall.
Pulse is unchanged. Tests: `RippleCheck`, `tools/tests/ripple.sh`.

## The new engine (2026-12-27)

- Off by default: Performance > Draw with > *Graphics card, new engine* (`AlcGpuInk.isWanted`).
- `AlcInk` is a shape as points; `AlcGpuInk` has the card build it. `AlcShape.getPath()` still gives the
  outline to anything that asks, but asking builds it: in code that runs every frame use `hasPath()`,
  `getInk()`, `AlcInk.bounds()` and `AlcInk.segments()` instead.
- Changing a shape's path drops its ink, so a brush or affect that knows nothing of ink stays correct.
- `AlcStrokeRoom` works out how many strokes fit, leaves out covered ones and fades out the oldest.
- What is on the engine, what isn't, timings and tests: `docs/ENGINE-BUILD-LOG.md`.
- Shading works from ink too: `AlcGpu.planShade` adds each shaded ink's draws again after the picture's (`AlcGpuInk.again`),
  one run for the mask, one for the Travel pulse, and the glass's own colour in stroke order. The same shader does all of it
  (`uPass`: PICTURE, MASK, TRAVEL). How far along a line each point is goes in its fourth number. Shaded ink in the cached
  base is put in the frame first, for its shading only. The pulse stays inside the stroke; from outlines it still spills a
  little past sharp corners and into the gaps of stamps. `AlcStrokeRoom.cover` never hides a shaded stroke.

## Add to Wallpaper Engine (2027-01-01)

File menu, after PulsePath's. How it works, the helper mode and its limits: `tools/wallpaper/README.md`. Asked for on the way
there: uploading to Steam by itself. Not possible: Wallpaper Engine allows uploads only from its own app.

**2027-01-02, they move like Kinseam.** Brushes are no longer recorded against five plain sounds: the real Kinseam dances to a
training song, and each shape's answer to it is learned. Hand-tuned reaction speeds didn't help. Glass, glitter, lightning and
sparks, which stood still before, are films that kicks move on. Same drawing cost as before; the lion-dragon's page grew from 12 to 21 MB.

## Art, music, performer: the plan agreed on 2026-12-29

Nothing here is built yet. Jacob wants to be on the newest version and to measure first.

**The founding rule.** The art is saved, the music is always live, and the VJ is free to play with all of it unless
the artist asks otherwise. For any new drawing technique: save the recipe and the seed, never the result of the
music. It isn't finished until a drawing that uses it can be saved as SVG, opened again and played to a different
song, looking like the same piece but moving to the new music. A question to ask of any feature: does it leave room
for the moment, or freeze it?

**Order of work**
1. **Measure** a show-like set with the new engine on: which brushes, how many strokes, what fills the Swing thread.
2. **Songs and Clips** store the Brush Lab recipe, seed and tilt, as the living SVG does (`AlcLivingDrawing.Stroke`).
3. **Grain as a plain mask on the new engine.** `AlcGrain.grey` already makes the 256 x 256 greyscale; `paint` then
   bakes it into a coloured tile per colour and opacity. Give the card the greyscale once and multiply by the
   stroke's colour and opacity in the shader. No more rounding of colour (steps of 8), opacity (17 levels) or strength
   (21). Textured layers can then be ink (`BrushLab.inks` turns them away now). Old files need no change: the SVG
   already carries the greyscale. Compare pictures before and after.
4. **Noise edges for Rough** (Jacob's idea). Draw a clean mark a little larger, and let a greyscale noise texture and the
   distance to the edge decide what is cut away. One shared noise picture; each mark's seed sets where, at what angle,
   how large and how deep it reads, so no two marks are alike. The seed stays with the mark, or the edge flickers.
   Edges: *Still*, *Crawl*, *On the beat* (a new edge on each hit, as `AlcLab.HITS` does). A second style beside today's
   Rough, so saved brushes keep their look. The SVG stores the noise picture once, the edge type, depth and size.
   The still picture in SVG and PDF needs real outlines: fall back to today's Rough there.
5. **The performer.** Every setting of an opened drawing within reach of MIDI. Knobs push away from the artist's look
   and one button brings it back. A VJ's version is saved as a separate take that credits both and never changes the
   original. Check first whether knobs reach opened strokes at all: they run on private copies of the brushes.
   Decide its controls before building 4, so the edge can be one of them.
   - *Open* (the default): anything can be changed. A file without the setting counts as Open.
   - *Suggested*: the same freedom, with the artist's favourite controls and ranges shown first.
   - *Limited*: only what the artist allows, for all of it or some strokes. It is a request, not protection: the
     drawing sits in an ordinary SVG. Word it "the artist asks that...". Build Open first.

**Later, if measuring points there**
- Brushes, reactions and frame timing on a show thread of their own, apart from the panels, behind a switch that is off
  at first. `AlcFrameClock` runs it all on the Swing thread now. A large change; size it from the measurements.
- Hand the finished frame from the card straight to Spout, without the copy through Java. The copy back already
  overlaps the next frame, so measure what is left to gain.
- Simple motion (pulse, sway, spin, colour) in the shader, from a few numbers a frame.
- Gradients as a 256 x 1 strip the card reads; stamps as distance maps, which also suit the noise edges.
- Glow, fog and blur at half size; slow or old strokes stepped every second frame.

**Considered and left:** rewriting Kinseam in Rive (scripts can't reach audio input or files, and its docs show no MIDI) or in
another language. The limit is how the work is spread over threads more than Java.
