# Build log: living SVG and the new engine

For anyone, person or Claude chat, who picks this work up. Newest entries are at the bottom.
Times are Central (Jacob's PC). Plan: https://claude.ai/artifact/Moqaij3m1A4fVL9iA8tzMb

## Read this first

- **Where the work is:** branch `claude/new-engine-55` on GitHub, on top of `v2026.12.21.54`. Not merged into
  master and not released. On Jacob's PC: `C:\Users\jacob\Kinseam-release\kinseam-src`.
- **`kinseam-dev` is not on GitHub.** It is a folder of Windows build, timing and picture tools on Jacob's PC
  only. Off that PC, use the repo's own `build.sh`, `build-module.sh` and `tools/tests/run-all.sh`. The checks
  added here (`LivingSvgCheck`, `StrokeRoomCheck`, `living.sh`) are in the repo.
- **Build and test folder:** `C:\Users\jacob\Kinseam-release\kinseam-dev`. `build.sh all` builds into `run/`.
  `tools/check.sh Name` runs one Java check, and `tools/check.sh ALL` runs them all.
- **Never test in `C:\Users\jacob\Kinseam`.** That is Jacob's installed copy and may be in a show.
- **Settings are shared.** Kinseam keeps settings in the Windows registry, which every copy on the PC uses.
  Start test copies with `-Djava.util.prefs.PreferencesFactory=kindev.MemPrefs` and
  `kinseam-dev/build/tools` on the classpath, or Jacob's real settings change.
- **After running all checks,** delete `Kinseam.jar`, `modules/m.zip` and `update/` from `kinseam-src`.
  They are dummies that `UpdateMinorsCheck` leaves, and they make `UpdateMenuCheck` fail next time.

## What Jacob decided

- A drawing is recorded separately from the audio and reacts to whatever the listener plays. This is
  Kinseam's founding idea, and nothing may break it.
- Living SVG: offer both ways to replay, redrawn stroke by stroke or finished and moving.
- The new engine goes in behind a switch that starts off.
- Everything else in Kinseam must keep working, with the engine off and on.
- Old strokes: fully covered ones stop being drawn first, then the oldest fade out softly, and everything
  stays in the recording.
- The Performance tab must show how many strokes the new engine can hold at 60 FPS.
- File formats may change now, because Jacob is the only user.

## Steps

### December 27, 2026: test engine
1. Built a separate test program in `C:\Users\jacob\Kinseam-release\engine-lab` (start with
   `Start engine test.bat`). It keeps every stroke's points on the graphics card and redraws them there.
2. Measured it against Kinseam with Neon Lines at 1,000 moving strokes: 36 pictures a second in Kinseam,
   about 2,100 possible in the test engine. Numbers are in `engine-lab/bench/today.csv` and `new.csv`.
3. Jacob tried it with their own music and many spark strokes and said it ran very well.
   Its Sparks brush is simpler than Kinseam's Spark Burst: no gravity and no new burst on each kick.

### December 27, 2026: living SVG
1. Cut `claude/living-svg` from the unfinished .54 branch.
2. Added `AlcLivingDrawing` (the format), `AlcLiving` (records, saves, opens) and `AlcLivingRun` (plays).
   File > Export writes the recording into the SVG, and File > Open Living SVG... opens it.
   Details are in `docs/PROJECT-NOTES.md` under "Living SVG".
3. Strokes removed by the stroke limit stay in the recording, with the time they left.
4. Fixed two bugs: the selected brush also moved the strokes of an opened drawing, and an exported SVG
   stayed open so Windows could not move or delete it.
5. Added `LivingSvgCheck` and `tools/tests/living.sh`.
6. Tested: 47 of 48 brushes and all 104 Brush Lab recipes come back alive (MIDI Brush comes back still).
   Kinseam's live tests gave the same results on the old and new builds. Not testable there: tablet,
   Resolume output, graphics card drawing, real music, and tests that need a visible screen.
7. Made a copy for Jacob to try: `kinseam-dev/try-living-svg/Try Kinseam.cmd`.

### December 27, 2026, evening: new engine started
1. Confirmed .54 is finished: tag `v2026.12.21.54` (ef63f9b0), released and installed on Jacob's PC.
2. Backed up the living SVG changes to `kinseam-dev/backup-living-svg-on-030661d`, then moved them onto
   that tag. No conflicts. It builds, and `LivingSvgCheck` passes.
3. **Engine design.** `AlcInk` holds a shape as points (a line with widths, or many small marks). The
   graphics card builds the triangles itself in `AlcGpuInk`. Its outline is only built when something asks
   for it (SVG, PDF, hit tests), and is the same outline as before. Anything that is not ink is drawn by
   the old path, in the same order, in the same frame.
4. **Switch.** Preference `org/alchemy/gpu` key `newEngine`, off by default. `-Dkinseam.newEngine=true`
   turns it on for a test copy.
5. Moved onto it in `BrushLab.java`: ribbons, lines, Fray, dots, stamps, one-shape nibs, stretched ovals,
   Emit particles and Twinkle. Still drawn the old way: rough edges, grain, shading, Copies, Breathe,
   node brushes, Ping pong lines, Follow shape, bands along a ribbon, several-shape nibs, stamps with
   holes, the shape/grow/cells/contours layers, loop fills, and all brushes outside Brush Lab.
6. **Picture check** (`kinseam-dev/tools/inkpics.sh`): 21 kinds of stroke drawn with the engine off and on
   on the real card. At most 0.194% of painted pixels clearly differ (dots); most kinds 0.000%.
7. **Timing tool** (`kinseam-dev/tools/bench.py`): a hidden copy on an invisible desktop, 1920x1080, made-up
   music, every stroke moving, Spout as a dry run (nothing sent). Never build or test while it runs.
8. First timings showed the card's work fell 3 to 4 times but the frame rate did not rise: the main
   (Swing) thread was full. Two causes, both fixed for the engine: painting the see-through stroke picture
   on the window with one core (now laid over the background on all cores, `AlcCanvas.flat`), and the cost
   meter building every stroke's outline (`AlcCost` now counts points).
9. Timings after that. "Busy" is the main thread.

   | Brush, strokes | Engine off | Engine on |
   |---|---|---|
   | Spark Burst 800 | 51.7 FPS, 100% busy | 60 FPS, 55% busy |
   | Spark Burst 1,200 | not measured | 60 FPS, 73% busy |
   | Spark Burst 1,600 | not measured | 60 FPS, 89% busy |
   | Neon Lines 1,000 | not measured here | 60 FPS, 58% busy |
   | Neon Lines 1,600 | not measured here | 60 FPS, 83% busy |

10. **Old strokes** (`AlcStrokeRoom`). Every half second it works out how many strokes like these fit, from
    what each frame really took. From 60% full it leaves out strokes that solid ones cover completely. When
    more are drawn than fit for two seconds, the oldest fade out over 1.5 s and leave the canvas; the living
    SVG keeps them. Preference `org/alchemy/layers` key `letGo`, on by default, used only with the engine on.
    `-Dkinseam.strokeRoom=40` pretends 40 fit, for tests.
11. Fixed on the way: strokes drawn less than 0.16 s apart were counted as one (`AlcLayerLimit`, engine off
    too, so the stroke limit now counts quick strokes one by one). Undo shows uncovered strokes at once.
    Clear then Undo brings covered strokes back visible.
12. Tests: `StrokeRoomCheck` (rules, and that ink gives the old outline) and `kinseam-dev/tools/room.py`
    (live: covering, fading, Undo, Clear, the recording, engine off and on). Both pass.
13. Performance window: *Draw with* has a third choice, *Graphics card, new engine*. Below it: strokes drawn,
    how many fit, room left, covered strokes, and *When it is full, let the oldest strokes fade out*. The MCP
    tool `performance` has `new_engine`, `strokes_drawn`, `strokes_covered` and `strokes_that_fit`.
14. **Final timings, Spout really sending** (`tools/fps60.sh`; the sender is called KinseamTest through
    `-Dkinseam.spoutName`, so nothing reaches a real show). 1920x1080, 2x smoothing, every stroke moving.

    | Brush | Engine off | Engine on |
    |---|---|---|
    | Spark Burst | 600 strokes: 60 FPS, 97% busy | 1,600 strokes: 60 FPS, 92% busy |
    | Neon Lines | 300 strokes: 58 FPS, 100% busy | 1,600 strokes: 60 FPS, 87% busy |
    | Pulse Lines (Travel shading) | about 85 at 60 FPS; 300 strokes: 19 FPS | the same: shaded strokes are not on the engine |
    | Ink Brush (rests once drawn) | no limit met: a resting stroke costs nothing | the same up to 2,200 strokes |

    Adding strokes to a test copy is slow, so runs above 1,600 to 1,900 strokes ran out of time.
15. Found by those timings and fixed: Travel counts as shading, but its strokes were still made as points and
    turned back into outlines on one core, so they were slower with the engine on (30 against 52 FPS at 100
    strokes). `BrushLab.inks` now leaves them alone.
16. Also fixed: the stroke-room estimate stopped updating below 6 FPS, just when it matters, and did not know
    that the canvas skips frames once drawing takes two thirds of one (`AlcStrokeRoom.paced`).
17. **All Java checks:** 168 pass with the engine off, 169 with it on, in a parallel run. Each failure was
    repeated alone, twice, on an untouched .54 (`build/src54`), on this build, and on this build with the
    engine on. NodeConvertCheck, PenLiftCheck, RecipeCheck, ReplayCheck, UpdaterScriptCheck and OnAirCheck fail
    on the untouched .54 on this PC too. DriftCoresCheck, WallsOverCheck, EdgeWatchCheck and NodeGrowthCheck
    fail by chance or when the PC is busy. Two checks had to learn about this work: BlendCheck read a field
    that is now private, and GraphSpeedCheck counted only outlines.
18. **Live tests** (`ENGINE=1 py tools/live.py 1 [test...]`): each runs on this build with the engine off and on,
    both on the graphics card. `V54=1` compares an untouched .54 with this build. The `replay` test times out here
    (no ffmpeg) and left its copies running, which blocked the tests after it: skip it.
19. **Live test results.** Engine off and on give the same result in every live test that runs here. Tests that
    still fail (grow_lab, strokelength) fail the same way on the untouched .54. Not testable here: nodes, shapes,
    mirror, render, replay, stagelock, feedback, showlist, sidebay, layerorder, labcolours, pinsvariations, palette_right,
    puck and parts of others. They need Pillow, ffmpeg or a visible screen, or the hidden desktop gets in the way.
20. `tools/features.py`: with the engine on, save, open, PNG, SVG, PDF, Freeze, Glow, Mirror, Motion, echoes, scenes and
    the output picture all work, and frozen drawings look the same with the engine off (0.52% of painted pixels or less).
21. Final build repeated: `inkpics.sh` (21 kinds OK) and `room.py` pass. Kinseam jar: `kinseam-dev/run/Kinseam.jar`.
22. Copy for Jacob to try: `kinseam-dev/try-new-engine/Try the new engine.cmd` (engine on, own settings that are
    forgotten on close, sends nothing to Resolume).

## Put together as 2026.12.21.55

Jacob, 2026-12-28 02:53Z: "All right let's put put it together." Read as: one version to install, on top of .54,
with the engine still off at first. Not read as leave to install it, push it or publish it.

1. Committed locally on top of .54. GitHub's master was still .54.
2. Built with `KINSEAM_VERSION=2026.12.21.55 bash kinseam-dev/build.sh all`. The update zip is the official .54 one with
   two files replaced: `Kinseam.jar` and the brushLab module. Nothing else that ships has changed.
3. In `C:\Users\jacob\Kinseam-release`: `Kinseam-update-2026.12.21.55.zip`, its `.sha256`, and
   `RELEASE-NOTES-2026.12.21.55.md`. No Setup installer: NSIS is not on this PC.
4. Tested from the unzipped package in a clean folder (`kinseam-dev/live/pkg55`): the engine is off at first start; the
   old-strokes and features tests, LivingSvgCheck, StrokeRoomCheck, UpdateFeedCheck and UpdateMenuCheck pass, and so do
   the living, clips and history live tests (run on the same build). The install step itself was not run.

5. Put in the update folder of Jacob's installed Kinseam at 9:02 PM on December 27, after Jacob said yes. At the time of
   the handoff the installed version was 2026.12.21.55.

## Handoff

Jacob, 2026-12-28 03:07Z: "Can we hand .55 to the other claude code ?" So the source went to the branch
`claude/new-engine-55`. Master and the releases were left alone.

**Left to do**
1. Merge into master and release, when Jacob says so. The Setup installer has to be built (NSIS), and
   `docs/Kinseam-Manual.pdf` is still .54's while `docs/MANUAL.md` has the new section.
   Release text: `docs/RELEASE-NOTES-2026.12.21.55.md`.
2. Run the whole test suite on Linux. On Jacob's PC many live tests could not run (steps 17 to 19).
3. Shaded strokes: done by the first chat, see "Shaded strokes on the engine" below. Still to move: the rest of
   the list in step 5 of "new engine started".
4. Songs and Clips still don't store the brush recipe, seed or tilt. The living SVG code could give them all three.

**Not tested by Claude:** tablet, real Resolume, real music, Mac.

## Shaded strokes on the engine

Jacob asked for this on December 28 (03:08Z: "once that is done then move on to two"). Branch
`claude/engine-shading`, on top of `claude/new-engine-55`. Not in .55.

1. **Where the time went.** Pulse Lines at 100 strokes took 10.9 ms a frame on "shapes" on the main thread: outlines
   and the pulse's strips were built on the processor. The card's own shading work was small.
2. **What changed.** Shaded strokes are kept as ink like the rest (`BrushLab.inks` no longer leaves them out). The card
   draws them again from the same points for the mask, the glass's own colour and the Travel pulse. How far along the
   stroke each point is travels with the points. Nothing else about the shading changed. Files: `AlcGpu.planShade` and
   `shade`, `AlcGpuInk` (`again`, `uPass`), `AlcInk` (`put` with `measure`).
3. **Fixed on the way:** the old-strokes rule could hide a shaded stroke under solid ones, although its light shows on
   top of them. Shaded strokes are now always drawn (`AlcStrokeRoom.cover`).
4. **Pictures** (`inkpics.sh`, now 40 kinds, light and pulse held still): lines in Metal, Glass and Oil match the outlines
   exactly. The pulse differs on up to about 5% of painted pixels, for the better: from outlines it spills past sharp
   corners and into the gaps of star stamps, from ink it stays inside the stroke. The test allows 6% there.
5. **Timings** (`tools/fps-shade.sh`), Spout really sending as KinseamTest, 1920x1080, 2x smoothing:

   | Brush | Engine off | Engine on |
   |---|---|---|
   | Pulse Lines | 60: 60 FPS, 80% busy; 100: 47 FPS; 300: 18 FPS | 300: 60 FPS, 41%; 1,000: 60 FPS, 72%; 1,400: 58 FPS, 100% |
   | Chrome Ribbon (Metal) | 600: 60 FPS, 60% busy | 800: 48%; 1,600: 60 FPS, 63% |
   | Glass Ink | 600: 60 FPS, 77% busy | 800: 50%; 1,600: 60 FPS, 56% |
   | Oil Ribbon | 600: 60 FPS, 68% busy | 800: 57%; 1,600: 60 FPS, 70% |

   Metal, Glass and Oil held 60 FPS everywhere measured, so their limits were not found.
6. **Mistake to avoid:** SvgEditCheck and EdgeWatchCheck move the real mouse, and those two, HideAllCheck, NodeViewCheck
   and PanelDockCheck can open real windows. They were run on Jacob's PC while Jacob was using it. `check.sh` now
   skips them unless `SCREEN=yes`. Ask Jacob first.
7. **Rechecked.** All Java checks: 171 pass with the engine off, 168 with it on. NodeConvert, PenLift, Replay, Recipe,
   UpdaterScript and OnAir fail as they do on the untouched .54. DriftCores, UpdateMenu, UpdateMinors and SvgEdit failed
   in the big run and passed when repeated (the update ones trip over leftovers of UpdateFeedCheck in the repo folder).
   `room.py` and `features.py` pass. Live tests, engine off against on: the same result, apart from brushlab and shapetex,
   which fail by chance with the engine off as well (repeated three times). `living` step "drawn again: stroke by stroke"
   waits only 6 s and sometimes fails, on .55 too.
8. **The estimate** ("about how many fit") was too hopeful with few strokes drawn. Timed on Pulse Lines, Neon Lines, Spark Burst
   and Chrome Ribbon, each stroke costs a little more the more there are, so `AlcStrokeRoom.fits` now counts that
   (`GROWS`) and keeps 18% of a frame free instead of 15%. Pulse Lines: 60 FPS ended anywhere from 1,200 to 1,900 strokes
   from run to run; the window now says 1,280 at 300 strokes and about 1,600 at 1,700.
9. **Not tested:** tablet, real Resolume, real music, Mac.

## Put together as 2026.12.21.56

Jacob said yes on December 28 (04:15Z) to .56 going in the update folder once built and checked. Nothing was pushed, merged or released.

1. Built with `KINSEAM_VERSION=2026.12.21.56 bash kinseam-dev/build.sh all`. The update zip is .55's with `Kinseam.jar` and the
   brushLab module replaced. It is in `C:\Users\jacob\Kinseam-release` with its `.sha256`; the text is `docs/RELEASE-NOTES-2026.12.21.56.md`.
2. Tested from the unzipped package in a clean folder (`kinseam-dev/release-56/all.sh`): engine off at first start, the old-strokes and
   features tests, StrokeRoomCheck, LivingSvgCheck, UpdateFeedCheck and UpdateMenuCheck pass. The full checks and live tests were
   run on the same code just before the estimate changed. The install step itself was not run.
3. The two files and `notes.txt` were put in the update folder of the installed Kinseam (.55) on December 27, local time.

## Puppets

Jacob asked for this on December 28, after a live show: SVG parts that brushes are drawn on, strokes that stay with their part, parts and
their parent-child links moved by the music, all of it as nodes like the Brush Lab. A web prototype came first; Jacob then said to build it.
Branch `claude/puppets`, on top of .56. Not merged, released or installed.

1. **The puppet:** `AlcPuppet` (parts, joints, signals, wires, as text), `AlcPuppetRig` (where each part is, once a frame),
   `AlcPuppetMaker` (from an SVG, from the pen, the ready-made ones, Surprise wiring).
2. **Strokes on parts.** `AlcLivingDrawing.Stroke.part` says which part a stroke is on. Its points are kept at rest: `AlcPuppets.toPart`
   takes the pen back through the part's place, and the stroke is drawn with Motion's carry (`AlcShape.carryOn`). So brushes and
   their reactions don't know about the puppet, and the new engine moves a stroke with one matrix. Motion leaves these strokes alone.
3. **Views.** The outlines and the one-layer view (`AlcPuppetView`) are only drawn on the artist's screen. Spout gets the strokes, and the parts switched on.
4. **MIDI and Modulate.** Every setting has a hidden slider under `Puppet/<node>: <setting>`; the window's own controls stand in for them.
   Renaming a node moves its mappings. `AlcMidiPickup`: a knob takes over only at the value (puppet sliders only).
5. **Files.** `AlcPuppetFiles` (puppet SVGs), a `puppet=` line and `part=` lines in the living SVG, version 7 of `.kcanvas`, written only
   when there is a puppet: other canvases still open in an older Kinseam.
6. **Songs, Clips and the MCP pen** draw on whichever part is under the pen when they play, not on the one-layer view.
7. **Tests:** `PuppetCheck` and `tools/tests/puppet.sh` (processor, then graphics card with the new engine). All 47 brushes were
   tried with strokes on two moving parts.
8. **The rest of the suite** was run on Linux from a clean run folder (`ndi` and `installer_close` were not). `selftest` (needs NDI_LIB), `puck` and
   `penlift` fail the same way on untouched .56 there; everything else passes. A run folder whose kept canvas has a puppet
   makes other tests fail (areafill, shapetex, outline): start from a clean one.
9. **Second round (December 29), asked for by Jacob after trying it:** clear one layer, choose the order, mirror from the pivot,
   paint the reverse on the other side.
   - *Order.* The parts' order in `AlcPuppet` is the order they lie in; `ground` says how many lie under the background's strokes.
     Before, strokes lay in the order they were painted, over every picture. `AlcPuppets.arranged` sorts the canvas's lists for
     drawing only: the undo history and the files keep the order of painting. A stroke in progress is lifted into the
     picture when something lies over it (`AlcCanvas.liveUnder`).
   - *Flip.* `AlcPuppetRig` mirrors the matrix across the pivot; what hangs on the part goes along.
   - *Symmetry.* One stroke, drawn twice: `AlcShape.reverse` follows the original's look every frame, and `Stroke.twin` says which
     part the reverse is on. So brushes run once. When one side is cleared the other stays. Files store a pair as two strokes.
   - *Suite on Linux:* passes, but for the three above and `drawrate`, which fails the same way alone in a clean folder without these changes.
   - *Tests:* `PuppetCheck`, `puppet.sh`, and all 47 brushes painted with symmetry on the processor and on the new engine.
10. **Third round (December 29): wings that beat faster as the music gets more intense.** `AlcIntensity` (hits a second and loudness,
    smoothed over a second) is a signal for puppets only. A joint has Flutter and Flutter speed; `AlcPuppetRig.flutter` moves the
    joint on in its beat by speed times time, so a new speed goes on from where the wing is, and it is added after the swing, which
    is too loose to follow it. `FlutterCheck` plays a made-up track (full, breakdown, build, drop) through the audio engine: about 340 beats
    a minute in the full part, 100 in the breakdown, 250 in the build. The puppet's first line has a second number, so
    puppets laid out before joints had more rows are moved apart when opened.
11. **Not tested:** tablet, real Resolume, real music, a real MIDI controller. Jacob ran the first two rounds on Windows (RTX 5090, 60 FPS with the first).

## Put together as 2026.12.21.57

On December 29 Jacob asked for the flutter and said the puppets are otherwise right, then said this goes on to the other Claude chat.
The update zip is .56's with `Kinseam.jar` replaced: the classes from this branch, the libraries as shipped in .56. It is in
`C:\Users\jacob\Kinseam-release` with its `.sha256`; the text is `docs/RELEASE-NOTES-2026.12.21.57.md`. Not merged, released or installed.
Left to do: `docs/Kinseam-Manual.pdf` with the Puppets chapter, screenshots of the Puppets window, the installer.

## Alchemy's leftovers out, Line in

Jacob, 2026-12-29: get rid of Alchemy's original brushes and abilities, "just leave mirror", with "a basic brush that makes a line" as the
first brush. Branch `claude/remove-alchemy-leftovers`, pull request 12, on top of master at .57. Not merged, released or installed.

1. **Gone:** ten brushes, ten affects, and the old downloads, API pages, module template and NetBeans files. The licence, credits and
   the `org.alchemy` names stay.
2. **Line** (`modules-2.0/line`): the brush at start and first in the list. A tap makes a dot.
3. **Updating:** an in-app update never deletes modules, so `AlcPlugins.RETIRED` skips the old zips.
4. **Mistake to avoid:** strokes of a removed brush first came back frozen in the middle of a swell. In a saved canvas the music's hold on
   a stroke is kept under its brush's class, so `AlcCanvasStore` hands those strokes to `AlcMusic.retired()`, which is always on: Line itself starts with Music off (Jacob, 2026-12-29).
   Jacob's Dragon canvas then came back the same as in .57, path for path.
5. **Building:** `tools/build-core-module.sh` replaces `build-classic-modules.sh`. The update zip and the installer need the
   new Line module. The manual's PDF and brush pictures have not been made again.
6. **Coming on the same master:** another Claude thread has changes to the stroke limit and heavy brushes that are not on GitHub yet.
7. **Not tested:** Windows, tablet, Resolume.

## Old brushes into nodes: Vine first

Jacob, 2026-12-29: everything goes in the node system, and the old menu goes once all brushes are in. Brushes that repeat a motif become
variations of one. Branch `claude/brushes-into-nodes`. Nothing is folded, removed, merged, released or installed yet.

1. **How a brush module becomes a node:** the same maths, each of its parts an output of its own, its settings as sockets, and a ready-made
   node brush with its sliders as pins. `AlcGraphVine` is the first; `AlcVine` is the module's `VineMath`, and `VineNodeCheck` fails if they differ.
2. **"Vine nodes"** is that brush. It can't be called Vine while the module is there: `AlcBrushEntries.list` hides a recipe with a module's name.
3. **Pen feel:** use the Pressure node (`src-pressure`), as the modules read the same squared pressure. Pressure curve reads the tablet itself, and
   takes strokes drawn by Claude or a test for a mouse. At 50, 75 and 100% pressure the painted area is within 3% of the module's.
4. **Speed**, 24 long strokes, software drawing on Linux: 10.2 to 10.9 ms a frame for the module, 11.1 to 11.5 for the nodes.
5. **Ramp** has "one a stroke": one of its colours for the whole stroke, by chance.
6. **Differs from the module:** flowers open by loudness until Kinseam knows the song's sections, where the module has them two fifths open.
   The Colours list (two colours, spectrum, a palette) is not in it: change the colours on its layers.
7. **Roots** came second: `AlcGraphRoots`, `AlcRoot` (the module's `RootMath`, held to it by `RootsNodeCheck`) and "Roots nodes". New in it: Direction,
   so 180 makes trees, and the tips are points for something to sit on. Its painted area is within 3% of the module's at 50, 75 and 100% pressure.
8. **A node can say when each output last changed** (`Op.stamp(output)`), so the layers of the others rest. Roots needed it: with sap running,
   grown roots were drawn again every frame. Measured after that, 24 long strokes, software drawing on Linux: 41 to 45 frames a second, against
   46 to 51 for the module. (`brush_cost`'s ms_per_frame is an estimate from the shapes' size: don't compare brushes by it.) What is left is
   in the drawing: a layer's marks of one colour are one outline as wide as the stroke, which doesn't share out over the cores. Not timed on the new engine.
9. **Flow Field** is two nodes: Field lines (the wandering lines) and Dance (what the old brushes' Music button does to finished strokes; other old
   brushes will need it). New: Stir sways the lines, off by default. `AlcFieldNoise` is `AlcMath.noise` without the cosine table made at every call, and
   its field is the same every time Kinseam starts. The module picks a new field each start and `AlcMusic` stops moving all but its newest 1500
   lines. 4 wide strokes, software drawing: 25 frames a second for both. `FieldNodeCheck`.
10. **Not tested:** Windows, tablet, Resolume, the new engine, saved canvases and living SVGs with the new brushes, the slower live tests.
