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

Jacob said yes on December 28 (04:15Z) to .56 going in the update folder once built and checked. Later that day (11:40Z)
Jacob said yes to backing .56 up on GitHub: branch `claude/new-engine-55` now holds it (21ef911c). Not merged, not released.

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

## The stroke limit up to 1,000, and what still slows it down

Jacob asked on December 29: what else slows Kinseam past 350 strokes, then "push the top end of the slider to 1000 and increment my
limit by 50" and retest. Branch `claude/stroke-limit`, on .57 (707be980). Not pushed, merged or released.

1. **The change:** `AlcLayerLimit.MAX` is 1000, the slider goes from 50 in steps of 50 (`AlcLayersPanel.limitSlider`). A limit saved
   between two steps (175, or the old least, 35) stays until the slider is moved. `LayerLimitCheck` tests it.
2. **Last night on Jacob's PC (.57, new engine on, limit 350):** at 3,900 to 5,400 shapes 25 to 50 FPS; single strokes added 96 to 112 shapes
   (the log doesn't name the brush).
3. **Retest** (hidden copy, 1920x1080, Spout dry run, made-up song, "let the oldest fade out" off, a step at a time until 60 FPS was lost):

   | Brush | Shapes a stroke | Shaped by | 60 FPS up to |
   |---|---|---|---|
   | Garland, Neon Lines | 9, 5 | the card | 1,000 (62 to 70% busy) |
   | Silk Strands | 7 | the card | 744, the most tried (92% busy) |
   | Spider Silk | 9 | outlines | about 600 (it draws 30 times a second by itself) |
   | Feather Wings | 17 | outlines | about 250 |
   | Contour Map | 9 | outlines | about 200 |
   | String Lattice | 8 | outlines | about 100 (55 at 150, 51 at 200) |
   | Echo Tunnel | 17 | outlines | about 50 (50 at 100) |
   | Interference, Survey Map | 2 | outlines | about 10 |

   Without the new engine: Neon Lines 300, Garland over 450, Echo Tunnel 100.
   So lines per stroke matter much less than whether the card can shape them: 9,000 shapes of Garland hold 60 FPS. Every node brush
   (`AlcGraphBrushes`) and some layer kinds still go as outlines.
4. **Puppets:** outlines of the butterfly's parts on the canvas take 280 ms of every second with no strokes at all (none: next to nothing
   when still). Painting on one part alone (`AlcPuppetView.layer`) draws all strokes on the processor and has every outline built again: 138 Neon Lines
   filled the thread (755 ms of painting a second, 204,880 outlines). Last night's log has the same figures.
5. **The estimate** goes by time, not strokes, so heavy brushes count for more: within about a quarter for most. It never says less than 35,
   which is too hopeful for Interference and Survey Map. With a limit of 1,000 it still lets the oldest fade when a frame is full.
6. **Checks:** 168 pass with the new engine on; the 9 that fail also failed in earlier runs. The five that open windows or move the mouse were not run.
   Not tested: tablet, real Resolume, real music. Built-in brushes outside the Brush Lab and Jacob's own weren't timed.
7. **Try-out copy:** `kinseam-dev/try-1000`, with a copy of Jacob's settings and brushes. The installed Kinseam wasn't touched.

## Faster puppets, and every brush's outlines on the engine

After the retest above, December 29. Same branch (`claude/stroke-limit`), not pushed, merged or released.

1. **Puppets** (3a5c104c, `AlcPuppetView`): the outlines of the parts are drawn beside the drawing thread and kept as a picture, and painting on one part alone
   has the card draw that layer. With 138 strokes of Neon Lines, screen painting per second: 320 ms before, 194 after (149 with no puppet).
   One part alone: 755 before, with the thread full; 302 after, at 60 FPS. `PuppetViewCheck` has the new cases; the pictures look the same.
2. **Why not one ink per node brush:** there are some twenty node kinds and more layer kinds, with copies, echoes and affects on top. The time went into copying each
   outline's triangles to the card every frame and one stencil draw per outline, not into making the outlines. So the engine now takes the outline itself.
3. **Packed outlines** (`AlcPack`): a band's outline goes up one side and back down the other, so pairing its first point with its last, and so on, makes a strip;
   that also holds for anything that bulges out all round, and stars go round their middle. Lines drawn as strokes are packed as their pieces.
   `AlcGpuInk` draws packed shapes in order with the inks, in one go. The outline stays what the brush made, so SVG, Undo, Motion and Affects see no change,
   and with the engine off nothing is packed.
4. **When it isn't used:** even-odd outlines, holes, parts turning opposite ways that touch, outlines that fold over more than a sliver
   (`TOLERANCE`, `MOST`), shaded and textured ones. Those go the old way. `-Dkinseam.pack=false` turns it off.
   String Lattice is one: its pins turn the other way from its strings, which leaves tiny gaps where they meet. Turning them the same way would let it be packed,
   and close those gaps. That changes how it looks, so it was left.
5. **Pictures:** all 103 Brush Lab brushes in the list, three strokes each, the same shapes drawn both ways on the card (`tools/packpics.py` in kinseam-dev). At most
   0.52% of the painted pixels differ clearly (Ripple Rings: single pixels at the ends of 1 px lines); nearly all are the same to the pixel.
   `PackCheck` compares packed shapes with filled outlines, 3,000 random ones among them.
6. **Also:** contour lines are joined through a table in place of a hash map (same lines, compared bit for bit over every kind of field); the frame's
   weight is taken from a sample when there are over 400 shapes; echoes keep only what they draw.
7. **Speeds**, tested as above:

   | Brush | 60 FPS up to, before | now |
   |---|---|---|
   | Feather Wings | about 250 | about 350 |
   | Contour Map | about 200 | about 450 |
   | Spider Silk | about 600 | about 700 |
   | Echo Tunnel | about 50 | about 100 |
   | Interference | about 10 | about 100 |
   | Survey Map | about 10 | about 80, the most tried |
   | String Lattice | about 100 | about 200 (not packed) |

   Interference and Survey Map stay on time partly because strokes take turns being worked out again, so with many each one moves less often.
   What is left is mostly the brushes working out their shapes on the processor.
8. **Echo Tunnel past 150:** each stroke remembers about 380 past moments. At 150 strokes that is 440 to 730 MB, near the 768 MB
   Kinseam is started with (`SoftMaxHeapSize`), and tidying memory then takes the time. A higher limit or fewer moments would help; neither is changed.
9. **Checks** (new engine on): 170 pass, 5 that open windows or move the mouse were not run. Failing: NodeConvertCheck, PenLiftCheck, RecipeCheck, ReplayCheck,
   NodeColourCheck, UpdaterScriptCheck, OnAirCheck, as in earlier runs. UpdateMenuCheck and UpdateMinorsCheck failed while an `update` folder lay in the
   working folder and pass without it: UpdateMinorsCheck leaves one behind, so delete it before the next run. Not run with the engine off.
   Live tests: `living` passes. `puppet` (14 or 15 fail), `layerbulb` (1) and `brushlab` (1 to 4) fail the same tests on the build from before this
   work, on this Windows stand-in for the Linux harness; why was not looked into. Confetti there goes by chance (100 to 190 px, needs 150, both builds).
   `layerorder` can't run here (no `ImageGrab`). Not tested: tablet, real Resolume, real music.
10. **Try-out copy:** `kinseam-dev/try-1000` has this build. Its settings, brushes and canvases were kept.

## On top of .58

December 29. Master (a91469dd, 2026.12.21.58) is merged into `claude/stroke-limit` (0367387a). Local only: not pushed, merged to master or released.

1. **Stroke limit:** .58 had its own change to 1,000 with a box to type the number. That one is kept, 35 to 1,000. Added: the slider stops at every 50 when dragged,
   and the box's arrows go to the next 50. Any number can still be typed. `StrokeLimitCheck` tests it; `LayerLimitCheck` and `limitSlider` from the first version are gone.
2. **Checks:** 179 pass, the same 7 fail as before the merge, 8 that open windows or move the mouse were not run. All 103 pictures were compared again
   (at most 0.54% of painted pixels differ clearly). Five brushes timed again: about as before the merge (Interference and Survey Map 60 at 100 strokes, Feather Wings at 350,
   Contour Map at 450, Echo Tunnel at 100).
3. `kinseam-dev/try-1000` has this build.
4. **After a full run of the checks on Windows** delete what they leave in the working folder: `Kinseam.jar`, `modules/m.zip` and `update/`. 2b35273f committed them by mistake; they are out again.
5. **Pull request 12** (Alchemy's old brushes out, Line in; master b9417360) was merged in afterwards (59b99196). Built from an empty modules folder:
   46 modules and the core. Checks: 180 pass, the same 7 fail, 8 not run. Pictures: 103 compared, at most 0.41% differ clearly. Feather Wings and Contour Map hold
   60 at 350 strokes, Interference at 100. `try-1000` has this build; it was closed when its files were replaced.

## Every stroke stays alive

December 29, evening. Jacob: at about 244 strokes the ones at the back stopped moving. Local branch `claude/stroke-limit`, not pushed,
merged to master or released. `kinseam-dev/try-1000` has this build, with Jacob's settings and last canvas.

1. **Cause:** 19 brushes and three effects each kept only their newest strokes alive (24 to 300). The caps are gone (100,000 stops a runaway), and the work per stroke
   is shared between the cores with `AlcParallel`. **No brush may stop or drop its oldest strokes.**
2. **Undo:** about 25 brushes forgot a stroke once it left the canvas, and ten kept only 32, so Clear then Undo, or Undo then Redo, brought strokes back still.
   Now `AlcUndone`: a stroke that leaves is held by its own anchor shape, so it lasts as long as the undo history holds the shape. A brush calls `keep`, `cleared`
   and `none`, and `clear` on Freeze. New brushes and effects that keep strokes should use it. Strokes that come back also count towards the stroke limit again.
3. **Engine:** a shape's place on the card is kept on the shape (`geo`), not in a map. Changed outlines are found on all cores and packed outlines copied in parallel.
   30,850 shapes: 6.7 ms a frame before, 3.0 after. `AlcStrokeRecorder.onCanvas()` makes its set again only when the canvas changes. `AlcPack` starts small.
4. **Storm Clouds:** each billow keeps the parts of its edge noise. 30 clouds: 24.3 ms before, 5.1 after, the same outlines within 0.01 px.
5. **Sliders:** Tessellation Size 28 to 80, Frost Density 0 to 50. `setSavedRange` keeps the old range for saved canvases, presets and living SVGs.
6. **Brush search:** an X on the right clears it.
7. **Merged in:** master .59, `claude/marks-and-wallpapers`, `claude/manual-opening-and-plan`.
8. **Checks:** 183 pass. Seven fail as before (DriftCores, NodeConvert, PenLift, Recipe, Replay, UpdaterScript, OnAir). NodeGrowthCheck fails now and then,
   2 of 12 runs before the undo change too. GraphStrokeCheck read a field that is gone; it is updated and passes. New: SavedRangeCheck, SearchClearCheck, UndoneCheck. Eight that open
   windows or move the mouse were not run.
9. **Moving, on the card, out of sight:** all 19 with 45 strokes. Clear then Undo, and Undo then Redo: 37 brushes with 5 strokes, 13 with 60 (Clear then Undo).
   Gradient Trail doesn't move at its usual settings, before or after. `kinseam-dev/tools/alive.py` does this (`BACK=clear` or `undo`, `AFFECT`, `CONTROL`, `PACE`).
10. **Speed, 1920x1080, nothing fading out, 200 strokes:** Frost 57 (68,722 shapes; 18 earlier that evening), Silk Ribbon 59, Moire 29. Storm Clouds about 35 with
    130 strokes; the test's time limit ended it there. Engine off, 40 strokes: 7 brushes at 50 to 60.
11. **Not tested:** Resolume, a tablet, real music, a Mac. The 103 pictures were not compared again on this build.
12. **Waiting for Jacob:** which other slider ranges to trim, and a yes to package it.
13. **Tried with pull request 13** (8fe34832, brushes into nodes) in a scratch build, not merged: only this log conflicts. Roots and Vine hold about 60 at 24 and 100 strokes,
    as sliders and as nodes. But with 45 strokes only 18 of Roots nodes and 23 of Vine nodes moved in 2.4 seconds, against 45 of 45 for the slider brushes. Cause not known yet.

## Put together as 2026.12.21.60

December 29, evening. Jacob said yes to packaging the 1,000-stroke copy as the next update, and to putting this branch on GitHub
(`claude/stroke-limit`, public). Not merged to master, not released.

1. **Package:** `C:\Users\jacob\Kinseam-release\Kinseam-update-2026.12.21.60.zip` with its `.sha256`; the text is `docs/RELEASE-NOTES-2026.12.21.60.md`.
   It is .59's package with this branch's classes and its 46 built modules. The libraries, the core module and `lib` are .59's, the PDF manual too:
   **the PDF still has to be made again** from `docs/MANUAL.md` (`tools/manual/make-pdf.sh`), and there is no installer.
2. **Tested** on a separate copy of .59 (`kinseam-dev/live/pkg60`, scripts in `release-60`): the updater sees 47 files to install, and none once they are copied in.
   The new engine is off at first start; the features test and eight checks pass; 45 strokes of five brushes come back moving after Clear and Undo.
   The install and restart step itself was not run.
3. **It is in the installed Kinseam's update folder.** Jacob installs it with Help > Install update and restart. To go back to .59, put the contents of
   `Kinseam-update-2026.12.21.59.zip` in that folder and install again. The installer also keeps the files it replaces in `update\backups`.
4. Pull requests 13 (nodes) and 14 (brush groups) are not in it. The next version number is .61.

## Put together as 2026.12.21.61

December 30. Branch `claude/ship-61`, from `claude/stroke-limit` (94c5ef8b). Not merged to master, not released.

1. **Fixed:** once the last stroke had left the canvas, the Brush Lab stopped before the step that empties the canvas fluid and lets it sleep, so its
   currents were kept and moved the next stroke. It runs one frame more now (`rested` in `BrushLab.animate`). The live tests `pulse` and `drift` found it.
   Anything else that must be put to rest when a brush has no strokes left has to come before `if (undone.none(live)) return`, or get that extra frame.
2. **Made:** the PDF manual, the installer and the update zip.
3. **Tests:** `showlog.sh` sets its own colours. When running tests by hand, don't run the same live test in two folders at once: each stops the other's Kinseam.
4. **Not in it:** pull requests 13 (nodes) and 14 (brush groups).

## After .60

1. **.60 is installed** on Jacob's PC (December 29, 21:43): 47 files updated, and it started again by itself.
2. **Late layers** (f147459d, not in .60): a layer that a node brush adds after the pen has lifted (tips, sap, flowers) was counted for no stroke, or for the
   next one when that began within 160 ms. So it stayed behind when its stroke was removed. `AlcLayerLimit.joined` gives it to its own stroke.
   First version from the nodes work; the quick-stroke case and `LateLayerCheck` were added here.
   With the first version, on nodes 8fe34832: 45 strokes drawn a third of a second apart all moved (Roots nodes and Vine nodes); drawn at once, 26 and 21 of 45.
   **Still to do:** the same test with the final version and without any fix, and all the checks. Stopped because Kinseam was in use.
3. **Jacob's first report on .60:** 500 Wisp strokes, limit 500, 58 to 60 FPS, all moving; the meter said about 920 fit.
4. **Jacob's new brush cost list** showed two brushes far dearer than the list from before .60. Neither got slower:
   Moire draws the same lines in .59 and .60 (36,200 units at Spacing 6, 5,060 at 20), and the old figure fits a Spacing near 20.
   Transient Stamp was measured in silence then (18 stamps, settled at once) and with music now (63, never settles). The list measures brushes as they are set, with what is playing.
5. **"What is costing now"** said 35 ms a frame for those Wisps while the picture took 1 ms: it used a cost per line learnt from slower drawing. It is now
   never more than the measured drawing time (`AlcCost.msPerUnitNow`). **Still open:** the brush cost list and Brush Lab's cost use the learnt figure too,
   so they say far too few strokes fit on the new engine.
6. **The brush cost list on the new engine (built, not calibrated yet):** the probe now times the brush's own work with 8 strokes in its private copy
   (`AlcCostProbe.timeWork`) and adds an estimate for drawing (`AlcCost.inkMs`) instead of the learnt cost per line. The learnt cost is no longer
   updated while the new engine draws, and costs kept for one engine aren't shown for the other. The two drawing constants are ESTIMATES: they fit one real
   canvas (500 Wisps, 1500 shapes, 0.95 ms measured, 1.02 worked out; the units were worked back from the old 35.2 ms figure).
   **To do with Kinseam closed:** time Frost (many shapes), Silk Ribbon, Moire (many lines) and Wisp, set the constants from that, and compare the list's
   "strokes per frame" with the Performance meter. The timing path itself has only run in checks without the new engine, so it is untested there.
7. **Agreed by Jacob for after .61:** simple motion on the graphics card first, then the show on its own thread, in steps, behind a switch that is off at first.
   Jacob's readings with 500 Wisps: graphics card 13% busy, processor 12 to 14%.
8. **Thread pool fix, from the nodes branch (PR 13, ffeb1097), not in this branch:** `AlcParallel.paint` asked for a pool of another size than `forEach`, so
   threads were started anew every frame while a Brush Lab or node brush moved. Don't fix it here again: it comes with PR 13. The timings of item 6 and the
   late-layers test must run on this branch combined with PR 13 (ffeb1097 or later), or they measure the old behaviour.
9. **`claude/next-61` (1b1f9e03) merged into this local branch:** 37 brush groups, five node brushes, saved canvases that reopen moving, the thread pool
   fix. It had been checked on Linux only. The one code conflict was in `AlcClockTimer` (both additions kept). The version number is still .60's.
   **Late-layers test passed on this merge** (Windows, new engine, all modules built): 45 strokes of Roots nodes and of Vine nodes, drawn with no pause and
   with .3 s between: 45 of 45 alive each time, 55 to 60 FPS. (The control without the fix was not run again.)
   Still to do, in this order: `tools/check.sh ALL`, the brush cost timings (item 6), the try-out copy with a copy of Jacob's settings. A try-out copy for Jacob comes after those; .61 is packaged only on Jacob's yes.

## Old brushes into nodes, for .63 (branch `claude/nodes-62`, on master since .62)

1. **Line and Gradient Trail** (`AlcGraphTrail`), "Line nodes" and "Gradient Trail nodes", from three new nodes. **Strokes back**: how many strokes ago this
   one was drawn, as a signal, so any setting can run through the strokes on the canvas; BrushLab gives them one `Row` to be counted in (`Ink.row`).
   **Speed stretch**: fast moves throw the line ahead. **Line or shape**: the path in the toolbar's line weight, or filled (`Ink.weight`, `Ink.filled`).
2. **Differs from the modules:** undoing the newest stroke moves the trail back, where the module left it as it was. A stroke past the end of the trail is
   invisible, not taken off the canvas, so a longer Trail brings it back. Speed goes by the pen's speed, as if a tablet reported every 8 ms: the module
   threw each reported place, so it looked different with another tablet or a slow frame. Shift swings the hue over 16 bars, where the module's went on round
   the wheel. Rainbow and Straight are not sliders: use a Ramp, and Corners on Line or shape.
3. A signal from Strokes back isn't rounded to the toolbar's Steps when it feeds a colour or the opacity: it is one value for the whole stroke.
4. **Checked:** `TrailNodeCheck`, colours, fading and undo beside the module. **Not tested:** a real tablet, which Speed stretch above all needs.
5. **Pulse Shapes** (`AlcGraphPulse`), "Pulse Shapes nodes", from two new nodes. **Marching points**: points along a path that glide with the loudness and
   jump on the beat. **Small shapes**: the module's seventeen shapes, filled or outlined by the toolbar's Style. Trail, Fade and the colours come from
   Strokes back. Glide and Jump (the module's Flow and Beat) and Fade are on the nodes, as a brush has eight sliders at most; Rainbow: use a Ramp.
6. **Checked:** `PulseNodeCheck`; 90 strokes drawn with no pause all move, at 57 frames a second beside the module's 29 (1920x1080, software drawing).
7. **Spin Shapes** (`AlcGraphSpin`), "Spin Shapes nodes", from three new nodes. **Turntable**: each stroke turns at a speed of its own, about a point of the
   canvas or its own middle. **Straight runs**: the module's Straighten. **Cutter**: a stroke that cuts holes in the ones drawn before it, whatever brush made
   them, as long as it has a Cutter; BrushLab gives them one `Table` to find each other in (`Ink.cuts`). It cuts with where the cutters were a frame ago, so
   it doesn't matter which stroke is worked out first.
8. **Differs from the module:** the point it turns about is set by Across and Down on the Turntable, not by a click, so it can be wired or learned, and the
   gold cross is not drawn. Moving Spin changes the strokes that are there already. Step and Rainbow are not sliders.
9. **Checked:** `SpinNodeCheck`; filled, line and cut strokes beside the module; 90 strokes with no pause at 57 frames a second, as the module.
10. **Fixed:** a brush has eight sliders at most, and Gradient Trail nodes had nine and Topography nodes ten, so the last ones did nothing. Fade, Width and
   Blend are on the nodes now. `PulseNodeCheck` counts the sliders of every brush that comes with Kinseam.
11. **Transient Stamp** (`AlcGraphStamp`), "Transient Stamp nodes", from two new nodes. **Drum hits**: points at the pen, one more on each hit as you draw,
   then more that step along the finished stroke; with outputs of their own for the kicks, the snares and the hats, so each can have its own colour (the
   module's Drum Colours). **Shapes from a file**: a shape from the shapes folder on each point. Points can now have a strength (`Points.alpha`), which Dots,
   Stamps, Small shapes and Shapes from a file draw as opacity.
12. **Differs from the module:** the hits you draw with belong to the stroke, so they come back the same when the canvas is opened again. After you let go
   a stroke keeps its newest 60 (Keeps), where the module went on adding shapes for as long as the music played. "Every stroke" lets them all go on. Shapes
   swell with the bass but don't ripple out of shape.
13. **Checked:** `StampNodeCheck`; filled and outlined beside the module; 90 strokes with no pause, 23 to 28 frames a second beside the module's 17 to 23
   (drawn without a graphics card, where big shapes cost most). Shapes from a file leave out what is too small to see at their size.
14. **Light Painting nodes.** One new node, **Glow** (`AlcGraphGlow`): a white-hot core in four halos, in stretches that each blend into the next one's colour (`Marks.blend`).
   Bloom, Strobe, Flicker and Breathe are on it. The colours are a Ramp that slides, the sparks are the Particles node.
   As the old brush does, it leaves out the faintest halo when there are more than eight strokes and draws each in fewer, longer stretches.
   On the canvas a gradient now is as solid as its layer's Opacity says; before, a Shape with a Ramp ignored it (slider brushes keep their look).
   Checked: `GlowNodeCheck`; both brushes side by side in Line and Fill; 90 strokes with no pause, all move, 51 frames a second beside the module's 55.
15. **Inchworm nodes.** One new node, **Rolling copies** (`AlcGraphInch`), with the copies outside, the stroke, the copies inside and the copies as paths each on their own output.
   A closed shape's copies go round it or shrink into it; a line's lie to its left or right. The old brush drew nothing but a thin guide until the pen lifted; this one draws as you go.
   The old brush's tempo choices from a sixteenth to four bars are kick, snare, beat and bar here.
   Checked: `InchNodeCheck`; both side by side in Line and Fill; 90 strokes with no pause, 58 frames a second beside the module's 30.
16. **Boxes laid out.** `TidyCheck` found nodes and wires behind others in every new brush as it opened. They are laid out now, by Tidy and then node by node until nothing is hidden, for .62 too.
   `RecipeCheck` allowed a built-in node brush four pins; it allows eight now, as many as a brush can have and the dashboard shows.
17. **Frequency Bloom nodes.** One new node, **Flowers** (`AlcGraphBloom`), on any points. New in it: Vary, an Edge as thick as you like in any colour, and a colour for each flower.
   `Marks.sheet` keeps the rings apart: gold edges in one colour would otherwise become one shape, under all the petals.
   Edges go when there are many petals on the canvas, as in the old brush. For that a node has to be counted (`AlcGraphTrail.count`, then `many` in `step`); Glow wasn't, and is now.
   Checked: `BloomNodeCheck`; both side by side; 90 strokes with no pause, 55 frames a second beside the module's 52 (Light Painting nodes now 54 beside 54).
18. **Waveform Calligraphy nodes.** One new node, **Calligraphy** (`AlcGraphScript`): the nib, the wet ink, and its droplets as an output of their own.
   The sound at both edges is kept for each point as it is written (`Wave left`, `Wave right` in `Ink.drawn`, from `AlcGraphScript.Recorder`), as "when drawn" signals are.
   Sway is a setting now. Dry is on the node: eight sliders is the most a brush has, and the old one had nine.
   Fixed on the way: a Layer asked Flowers with no points yet for the sheet of its last mark, and divided by zero (found by `GraphChanceCheck`).
   Checked: `ScriptNodeCheck`; both side by side; 90 strokes with no pause, 57 frames a second beside the module's 59.
19. **MIDI Brush nodes.** No new node, but three that can do more:
   **Pin to properties** has a third choice under Affects, **As drawn**: turn the slider (or its MIDI knob) while you draw, and the line changes from there on, over a few points rather than in a step. Where it stood is kept for each point (`AlcGraphRun.drawnPins`, `Ink.drawn`).
   Living SVGs and saved canvases keep those turns: a `turn=` line before the pen event it came with (`AlcLivingDrawing.Stroke.turns`). Older versions skip the line. Songs and Clips don't keep them.
   **Line or shape** has Size in pixels, which a signal can make swell along the way (round pen, `AlcGraphPaint.round`). **Jitter** has Bumps apart and Loops.
   The old brush had its own MIDI learn. This one's knobs are learned like any pin's, so an old mapping has to be learned again.
   Symmetry goes to 13 copies in all, not 16 (`AlcCopies.MAX`).
   Checked: `PinDrawnCheck`, `GraphStrokeCheck`, `LivingSvgCheck`; both side by side; 90 strokes with no pause, 57 frames a second beside the module's 29. Not with a real controller.
20. **Frequency Comb nodes** and **Oscilloscope Ribbon nodes.** Two new nodes on any path (`AlcGraphSound`): **Spectrum teeth**, and **Sound wave**, which gives the wave as a path too. Both show while the pen is down; the old ones waited for it to lift.
   `Music.range` gives how loud the tones between two pitches are; music that has only bands works it out from those.
   The old Feedback is the Feedback node. Its slider starts at 0 echoes, as the old button started off. The old buttons that change how it looks are sliders here (Side, Skyline, Ribbon: below a half is off), so MIDI reaches them. Flip is Side; Sync is Hold still, on the node.
   Checked: `SoundNodeCheck`; side by side; 90 strokes with no pause, 58 frames a second each, where the modules move 30 times a second.
21. **Perlin Flow nodes, Glitter nodes, Stipple and Grain nodes, Harmonic Smoke nodes, Smoke Drift nodes.** Four new nodes: **Glitter** (`AlcGraphGlitter`), **Music stipple**, **Smoke puffs** and **Smoke wisps** (`AlcGraphSmoke`).
   **Field lines** learnt what Perlin Flow does: a smooth field, a number of lines in all, a swing on the kick, a length that follows the bass. All off by default, so Flow Field nodes are as they were.
   Smoke wisps that have faded take their stroke off the canvas, as the old brush does (`Op.spent`, `AlcGraphRun.spent`). New: with Life at 0 they hang in the air for good.
   A mark's sheets can each have a line width of their own (`Marks.width(sheet)`).
   Different from the old ones: smoke and stipple start under the pen, not when it lifts. The Rise slider of Harmonic Smoke no longer goes below 0; Rise on the node does.
   Checked: `SmokeNodeCheck`; side by side; strokes with no pause. Frames a second, new beside old (90 strokes, Smoke Drift 36): Perlin Flow 11 / 11, Glitter 58 / 57, Stipple 57 / 30, Harmonic Smoke 9 / 8, Smoke Drift 55 / 57.
22. **Particle Burst, Ink Bleed, Voronoi Shatter, Voronoi Cellular Weave** (`AlcGraphShatter`, `AlcGraphWash`). New nodes: Burst apart (any points; once or on
    each kick), Shards (snap back or drift on), Living cells (its hearts are points for other nodes), Wash (its edge is an output of its own).
    90 strokes with no pause, frames a second, old and new: Particle Burst 56 and 57, Voronoi Shatter 51 and 50, Voronoi Cellular Weave 28 and 57; all 90 move.
    Ink Bleed 0.7 and 9: paint that has dried rests in both, so none move after that. A wash dries by the clock: counted in frames, many wet strokes
    slowed each other down and stayed wet. `ShatterNodeCheck`.
23. **Mycelium, Kintsugi, Christmas Lights, Moire, Frost** (`AlcGraphThreads`, `AlcGraphCrack`, `AlcGraphLights`, `AlcGraphMoire`, `AlcGraphFrost`), each with a node of
    its own: Mycelium, Crack, Fairy lights, Moire, Frost. Their pulse, shadow, light, sockets, second set of lines and glints are outputs, so each can have its own layer.
    Mycelium threads find each other through `Ground.webs`; without that they circle their own stroke, never join up, and there are half as many again.
    They find the lines of Brush Lab and node strokes, not those of the other old brushes, as the old one did.
    Moire's straight lines and rings are worked out whole and cut at the band, not square by square. Its turn starts at rest with each stroke, not when Kinseam started.
    90 strokes with no pause, frames a second, old and new: Mycelium 18 and 27 (after 18 s), Kintsugi 29 and 57, Christmas Lights 4 and 8, Moire 16 and 56, Frost 55 and 53.
    All move, but for Moire: in 22 of the 90 short strokes the picture changed enough to count within 2 seconds (58 for the old one). On the nodes, not the sliders: Kintsugi's Grow, Moire's Pattern.
    `FrostNodeCheck`.
24. **Tessellation, Lightning, Silk Ribbon, Storm Clouds, Circuit Trace, Texture Fill** (`AlcGraphTiles`, `AlcGraphBolt`, `AlcGraphSilk`, `AlcGraphCloud`, `AlcGraphCircuit`,
    `AlcGraphFill`): the last six, so all 37 old brushes have a node brush. Nodes: **Tiles**, **Lightning**, **Silk strands**, **Storm cloud**, **Circuit** and the colour node **Two textures**.
    Circuit also gives its straight path and its corners, Tiles the middles of its tiles.
    - *Two textures* paints a whole layer through `Look.fill`, a `TexturePaint`, so any marks can wear it. Strokes whose tile would be the same in a frame share one (`TILES`); a tile
      is only painted over once nobody has shown it for some frames, and Freeze gives a stroke a copy of its own (`AlcGraphRun.keep`). "clouds" and "seams" are made by Kinseam. The brush asks for
      Texture Fill's own `clouds.png` and `seams.png` first and takes those two if the files are missing, so it looks right on any computer.
    - *Line or shape* can draw **by its shape**: filled if the stroke goes round something, else a line. A shape that was a line and closed is now filled (`BrushLab.put` never went back).
    - A gradient's end may have its own colour change and opacity (`Marks.tintTo`), for the clouds and the silk.
    - The old brushes' own geometry moved into the core and both use it: `AlcCircuit` (was `CircuitGeometry`), `AlcFillTexture` (was `FillTexture`).
    - Different from the old ones: only eight sliders fit on a brush, so Tessellation's Gap, Angle, Grid and Colours, Lightning's Hold, Flicker and Cycle, Storm Clouds' Flat Base, Circuit Trace's Corners, Ends,
      Press Pads, Gap, Jog Size, Grid and Spectrum, and Texture Fill's textures, inverts and Music are on the nodes. Texture Fill's two Scales are one slider, Size. Lightning's three drum switches are one list.
      Silk's and Tessellation's colours run there and back instead of jumping from last to first. A tessellation stroke that is undone leaves its places to the later strokes.
    - Speed, new engine, no pause between strokes, old and new (frames a second, software drawing on Linux): 90 strokes of Tessellation 54.6 and 56.6, Lightning 44 to 49 and 57 to 60, Silk Ribbon 55.7 and 55.4,
      Storm Clouds 9.8 to 11.8 and 10.4 to 11.5, Circuit Trace 56 and 58; 60 circles of Texture Fill 28 and 55 (the old one's own clock runs at 30). All strokes kept moving; Storm Clouds churn slowly, 73 of 90 had changed within two seconds.
    - All 37 in the running program: drawn, saved as a canvas, opened, saved and opened again. Every one came back, and those that move went on moving. A Spin Shapes stroke can swing out of the picture for a while, as the old one does.
    - Checks: `TilesNodeCheck`, new. Not tried: a tablet, Windows, Resolume, Jacob's own two texture files.

## Saved canvases come back moving

Jacob, 2026-12-29: every stroke stays alive to the music. Until now only 21 old brushes did after Save Canvas and Open Canvas; Brush Lab and
node strokes, Roots, Vine and others came back still. Branch `claude/canvas-stays-alive`, on `claude/stroke-limit` (.60).

1. **The file.** After the end of the `.kcanvas` comes `KLIV`, the living SVG's recording (`AlcLivingDrawing`, strokes only) and each shape's stroke.
   Older Kinseams never read that far: .59 opens the new files as before. Files without it, or with a damaged one, open as they did.
2. **Opening** (`AlcCanvasStore.wake`, `AlcLiving.wake`, `AlcLivingRun.replace`). The saved shapes stand there at once. Strokes no brush keeps by itself
   (`AlcKeep`, `AlcMusic`) are drawn again out of sight, and take their shapes' place, at the same depth and in the stroke limit's own list, once they
   are as big as they were (12 s at most). They pass through `AlcLayerLimit.restored` as before.
3. **The same drawing, not another one.** Frost and Roots came back as other crystals and other roots. `AlcLiving.seed()` gives a stroke its seed and
   remembers it. Roots, Vine, Frost, Silk Ribbon, Tessellation, Frequency Bloom, Harmonic Lattice,
   Light Painting and Waveform Calligraphy ask it. A brush that leaves things to chance and doesn't ask comes back still, looking right.
4. **Clear, then Undo:** opened drawings and canvases (living SVGs too) hold still while they are off the canvas and go on when Undo brings them
   back; the last six Clears are kept (`AlcLivingRun.rest`).
5. **Stays still:** strokes drawn with an affect on, taps that fill, MIDI Brush, Mycelium (its growth depends on what was near), pieces that floated away.
6. **Measured** (4 cores, no graphics card): 150 strokes of five brushes: 11 fps before and after opening, all moving after about 8 s, saved in 0.3 s,
   file 2.7 MB, about 6% of it the recording. A small canvas: 50 KB, 57 KB with it.
7. **Tests:** `tools/tests/canvasalive.sh`, `living.sh`, `puppet.sh`. **Not tested:** Windows, tablet, Resolume.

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
10. **Topography** (`AlcGraphLand`): a node works on one stroke, but these strokes are one land. BrushLab gives them all one `Ground` (`Ink.ground`, and
   `Ink.here`: is this stroke on the canvas), which steps the shared clock once a frame and tells the neighbours when a hill comes, goes or grows. The land
   changes only under its lock, since strokes are laid out side by side. Neighbours' colours are mixed when a Layer asks for a colour (`Marks.tint`), so any
   colour node works, and "along" is the height. The lines are joined up (`Chains`); the module draws a piece for each cell. 10 overlapping strokes:
   55 to 60 frames a second for both, for about the same processor time (an earlier entry said half: it missed work, see 12). Ridges come out a little higher than the module's when the
   pen moves fast: it left gaps between its samples. `LandNodeCheck`; 45 and 90 strokes all move, 45 with the new engine too.
11. **Harmonic Lattice** (`AlcGraphLattice`): strings, points, sparkles and the places of the points are outputs of their own. New: squares as well as
   triangles, Drift, and a width that can change along the stroke. The module's Notes colours aren't in "Harmonic Lattice nodes": wire a signal into the
   layer's colour for them. 6 wide strokes: 60 frames a second for both. 10 strokes: 31 to 35 against 45 to 47 for the module, in the same drawing time a
   frame; that is about 13 ms, just past where `AlcCanvas.frameTick` starts to skip frames, which is probably why (not proven).
   `LatticeNodeCheck`; 90 short strokes drawn with no pause all move, with the new engine too.
12. **Drawing threads were started again every frame** whenever a Brush Lab or node brush moved: `AlcParallel.paint` asked for a pool of one thread fewer
   than `forEach` did, and each call threw the other's away. They share one now. It also hid that work from the processor times measured before this.
13. **Families** (branch `claude/brush-families`): `AlcBrushFamilies` names a lead and the brushes that stand under it in the brush list. Only the
    list changes: every brush keeps its name, file, presets, MIDI pads and place on the Show List. Jacob went over the 37 groups on 2026-12-30 and
    chose the leads. A family stands in its lead's folder, or its old brush's when an example leads it (Hoarfrost stands under Particles, with Frost
    under it). The search shows brushes on their own, and so does a chip whose folder the family isn't in. `BrushListCheck`, `brushlist.sh`.
14. **Not tested:** Windows, tablet, Resolume, living SVGs with the new brushes, the slower live tests.

## The next update (.62): put together and in a try-out copy, 2026-12-30

.61 is Jacob's other chat's version (`claude/ship-61`), so this one is .62. NOT packaged: Jacob tries it first and has to say yes.

1. **Merged into the local branch `claude/stroke-limit`:** `claude/next-61` up to 778fa310, `claude/ship-61` (47032eb5), and this thread's own work
   (late layers, "What is costing now", the brush costs). Not pushed.
2. **Fixed: Freeze and saved canvases.** The new code that wakes a saved canvas knew nothing of Freeze: a frozen canvas moved again once opened. Freeze now marks the
   strokes (`AlcLivingDrawing.Stroke.held`), they are saved without their recording, and an opened canvas stops when Freeze is used. `canvasalive.sh` has it.
3. **Fixed: half drawn puppet outlines** (since 3a5c104c, so in .60 too). After a zoom or a resize the outline picture that shows and the one being drawn were the
   same one. Guide lines on the artist's screen only. `PuppetOutlineCheck`: 140 of 420 before, 0 after.
4. **Tested on Windows, on the RTX 5090:** all checks (190 ok, before the outline fix; the puppet checks again after it); `canvasalive.sh`'s test with the new engine;
   the feature test with the engine on and off; late layers 45 of 45; twelve brushes, the five new node brushes among them, on a copy of Jacob's settings.
5. **Checks that fail:** the known ones (DriftCores now and then, NodeConvert, PenLift, Replay, UpdaterScript, OnAir) and, new, for the nodes thread:
   `RecipeCheck` (the new node brushes come with 6 to 8 pin nodes, it allows 4) and `TidyCheck` (nodes lie behind others when they are opened). 8 open windows: not run.
6. **Not tested:** the pen, Resolume, real music, Jacob's MIDI pads.
7. **Try-out copy:** `kinseam-dev/try-62`, "Try Kinseam .62.cmd", with a fresh copy of Jacob's settings, brushes, puppets, canvases and last drawing. Test scripts: `release-61/`.
8. **The brush cost list, set from real timings** (this replaces "ESTIMATES" and "not calibrated" in "After .60", item 6). 60 strokes each of six brushes at
   1920x1080 on the RTX 5090, new engine (`release-61/inkcost.py`). Lines drawn from the pen's points cost next to nothing for their length; shapes that come
   as outlines cost 0.000002 ms a unit; every shape 0.00016 ms. The brush's own work is what each further stroke adds, not a share of everything.
   ms a stroke, list / measured: Wisp 0.076 / 0.032, Frost 0.142 / 0.094, Silk Ribbon 0.105 / 0.045, Moire 0.185 / 0.116, Tessellation 0.043 / 0.014,
   Neon Lines 0.037 / 0.015. The list's test stroke is about 1.4 times as long as the ones timed; the rest of the difference is the list being careful, up to twice.
   Trust the Performance meter for what is on the canvas; the list compares brushes. Other graphics cards: not timed.
9. **`claude/next-61` 22af6b06 merged:** the five node brushes open with nothing hidden, and `RecipeCheck` allows 8 pins (see item 5).
10. **Final build of the try-out copy:** all checks run again on it: 190 ok. TidyCheck passes; RecipeCheck fails only its old line ("Ribbon reads the same").
   `NodeColourCheck` fails now and then, 4 of 10 here, and on .60 with .60's own test 8 of 12, at the same places: not new. NodeGrowth and DriftCores
   failed once in the full run and passed three times alone. `kinseam-dev/try-62` was refreshed with this build before it was ever opened.
11. **.61 is released** (master d495c16, tag v2026.12.21.61, the same files as `claude/ship-61`). Jacob, 2026-12-30: start from the current master, the next
   version is .62, don't merge or release until told. Master is merged into this branch; no file changed, so the try-out copy is still this code.

## Put together as 2026.12.21.62

December 30, morning. Jacob said yes to merging .62, making its install package and publishing it.

1. **Package:** `Kinseam-update-2026.12.21.62.zip` with its `.sha256` (`kinseam-dev/release-62/pack.py`): .61's package with this branch's classes and its 46 built
   modules. The libraries, the core module and the PDF manual are .61's: **the PDF still has to be made again**. The code is the same as in the try-out copy.
2. **Tested** on a separate copy of .61 (`kinseam-dev/live/pkg62`): the updater sees 47 files to install and none once they are copied in; the new engine is off at first
   start; the features test and the saved-canvas test pass. The install and restart step itself was not run.
3. The setup program needs NSIS, which is not on this PC.

## The full test suite on .62 (branch `claude/ship-64`)

December 30, on Linux, no graphics card. 99 of 101 live test runs and 204 of 207 unit checks passed. No bug in .62 was found.

1. **`motion`** compared two pictures while Auto resolution (`AlcPerfGuard`) made one softer. Mended: it compares at full resolution. .62 draws as fast as .61.
2. **AreaFillCheck, DrawingCheck, FileWindowCheck** have time limits this machine misses now and then. The last two failed with .61's code
   too. AreaFillCheck failed only on .62 (4 times), then passed 6 of 6 on both with the machine quiet: 9-18 ms each, the limit is 25. Not changed.
3. **`puppet`, not explained:** "living SVG, drawn again: the same picture" fails now and then in the graphics card pass, on .61's code as well. Not the
   resolution (36 of 1163 at 85%). It now prints how much differs and leaves `puppet-was.png` and `puppet-now.png` in the Kinseam folder. "The wings beat
   faster" failed once too (3, then 4 times).
4. **`canvasalive`** was missing from `run-all.sh`'s ORDER, so the suite never ran it. Added; it passes.

## The PDF manual for .63 (branch `claude/ship-64`)

Made again from the released .63 (its update zip, clean settings, Linux). New: brush groups, the old brushes as nodes, *As drawn* pins, pictures of all 37
node versions (`brush_gallery.py nodes`), and the main window (`window_shots.py`). The wallpapers merged after .63 are not in it. The small Windows and Mac pictures
in chapter 2 are still from December 18. 32 of the 37 node versions stand under Brush Lab examples, not with their old brush: `AlcBrushFamilies` names only five.

## Every node version beside its old brush (branch `claude/node-groups`)

Jacob asked for it on January 1. `AlcBrushFamilies` has all 37 "... nodes" brushes now, each under its old brush, or under the same lead when that one follows
(Frost nodes under Hoarfrost). Six brushes that stood alone lead a group: Line, Gradient Trail, Light Painting, MIDI Brush, Storm Clouds and Waveform
Calligraphy; 43 groups. Brush Lab examples went from 59 rows to 27. Names, files, presets and MIDI pads are as they were. `BrushListCheck` fails when a
node version is left out, so a new one has to be added there. The manual, its PDF and the window pictures say so too, for .64.

## Stained Glass made fast (after .63)

January 1, 2027. Local branch `claude/stained-glass`, from master 7bf9e2a3. Not pushed, merged or released: that needs Jacob's word.

1. **Cause:** Jacob's Modulate has Bass on Pin 1. On Stained Glass Pin 1 is Band, the width of the glass, so it moved with the bass and the Cells node cut all
   its glass again at each step. The same in .62 and .63. With plain settings the slowdown does not show.
2. **Each cut is kept** (`AlcGraphLife.Cells.cut`, `keep`): by size, seam, angle, focus and band, up to 20000 cells a stroke, in a SoftReference. Dropped when the
   line changes.
3. **Cutting is faster** (`AlcCells.Inside`): a place is looked up among the edges at its own height, side by side. 48.7 ms a cut before, 22.7 after; 30 of 30
   random cuts the same to the last bit. **Don't cut with one Area on two threads:** its curved edges keep what they last worked out. The first version did, and
   35 of 2232 repeated cuts came out different; now 0 of 2224 (`CutSteadyCheck`, new).
4. **New settings are cut behind the scenes** (`Cutters`), once the pen is up and not on the virtual clock: the glass there stays until the new cut is ready. So
   the width can follow the bass a moment late the first time it is asked for. First cuts, and cuts while drawing, are still made at once.
5. **Measured** with a copy of Jacob's settings on the RTX 5090, demo sound (`kinseam-dev/release-63/rel/glass.py`, `glass40.py`): one stroke 23 to 31 FPS before, 60 after;
   20 and 40 strokes 60 FPS after. The first reading after a new stroke is still low (28 to 32 FPS, about two seconds).
   The run of the old build stopped before its 20 strokes, so there is no before figure for 20 or 40 from these runs.
6. **Checks:** CellCuts (new: every frame the same as before with the cuts made at once), Cells, NodeGrowth, ShatterNode, GraphNodes, NodeLiving, GraphRun, LivingSvg pass.
   Full set on the fixed build: 203 ok, 12 fail, 8 that open a window not run. PenLift, PreviewCanvas, Replay, NodeConvert and UpdaterScript (needs /bin/sh) fail the same
   with master's two files; GraphFile, GraphCost, NodeFold, Recipe and NodeColour were known; OnAir passes but does not end in time; DriftCores passed 3 of 3 alone.
   NodeGrowth's "strings" and others fail now and then with master's files too. Not tested: the pen, real music, Resolume.
   **Try-out copy:** `kinseam-dev/try-glass`, "Try Kinseam Stained Glass.cmd", with a fresh copy of Jacob's settings. A duplicate started and drew without errors.
7. **Left:** with Walls on Shapes, moving glass rebuilds the wall map each frame (`AlcWalls.fill` from `BrushLab.updateWalls`). Contours, Shatter, Crack, Circuit,
   Tiles, Moire, Silk, Wash, Field and Lattice also work their shapes out again when a setting moves, and could keep them the same way.

## The same nodes in the Brush Lab and Puppet Layers, 2027-01-01

Jacob: more nodes for remapping, logic and maths in both, and from now on every node that makes sense in both is in both. Also Puppet Layers' node view
should move, zoom and select as the Brush Lab's does.

1. **One definition, one calculation.** A signal node for both is an entry in `AlcNodes.shared()` (marked `.shared()`) and a maker in `AlcNodeChange`. `AlcPuppet`
   builds its own type from the entry, `AlcPuppetRig` and `AlcGraphNodes.Changed` both ask `AlcNodeChange` what it gives. Nothing else to do but
   its example and words (`tools/manual/nodes/examples.txt`, `node-words.txt`).
2. **`NodeMatchCheck` holds the rule.** A signal node in one list and not in the other fails it, unless the check says why it can't be there. It also feeds both the
   same signal and compares what comes out.
3. **Not in Puppet Layers, and why:** the Pen signals, Along, Travel and Spectrum along (a part moves as a whole, there is no line), Age, Random and Strokes
   back (they differ from stroke to stroke), the two Pins (every puppet slider takes a MIDI knob as it is). Paths, points, marks, colours and layers are about drawing.
   Joint and Part are not in the Brush Lab.
4. **Also matched:** Intensity and Delay are new in the Brush Lab; Build, Drop, Breakdown, Noise and the five hit randoms are new in Puppet Layers, and so is the
   Curve's Shape. Number, Curve, Fall and Delay take wires in their settings there too.
5. **Puppet settings are whole numbers** because MIDI knobs work them: one with decimals is kept in hundredths (`Setting.per`), a list as its place (`Setting.choices`)
   and written by its name. An older Kinseam opens a puppet that uses the new nodes
   without them.
6. **Toggle, Count and Hold** keep step across all strokes of a brush, whenever they were drawn.
7. **Dragging an empty spot in Puppet Layers now draws a selection box.** It used to move the view: Space or the middle button do that now. `PuppetSelectCheck`.

## Long lines, and Stained Glass together with the new nodes (after .63, 2027-01-01)

Jacob: "both work. The staineed glass is doing better. When drawing a line it starts to lag the longer it gets."
Branch `claude/glass-and-nodes` (local) = `claude/stained-glass` with `claude/match-nodes` (draft pull request 17) merged in.

- Cause, from the try-out copy's own kinseam-stalls.txt: all 17 stalls while drawing (up to 436 ms) were in Area.intersect under
  AlcCells.voronoi. Each pane at the edge was trimmed against the whole line, so the work grew with its length squared, in the
  pen's own thread, every 4 points and at each change of Band.
- AlcCells.trim halves the cells again and again, each half with the piece of the region round it. 8000 px: 737 ms a cut to 86
  (idle priority, slow cores). Of 3566 panes 92% are the same to the last bit; the others differ in how a round corner is cut into
  straight pieces, by at most 0.35 px (`CellTrimCheck`).
- AlcGraphLife.Cells: while a line is drawn, and as the pen lifts, a cut that takes over 3 ms (QUICK) is made behind the scenes. A
  cut of the line as it was a moment ago is shown when it is ready, or the glass would never catch up (`LongLineCheck`).
- The same survey over all 68 built-in node brushes, a line growing to 6000 px: Contour Map 265 ms a frame to 9, Tessellation 32 to
  13, Ink Bleed 19 to 10 (AlcStretches leaves out far stretches of a line; AlcCells.Inside; glazes side by side). With
  AlcCells.nearby off, every brush draws the same as before to the last corner and colour.
- Second cause, for every brush: with View > Stroke Outline on (Jacob's settings), AlcOutline drew the whole line's guide with Java2D
  on one core each frame, 27 ms for a long Stained Glass line. From 1200 corners on it is now drawn in strips on the drawing
  threads and put on the canvas as one picture (`OutlineCheck`: at most 2 of 255 levels off).
- Cells: a cut that came back for an older Band was taken as final, and the glass stayed so until something else moved. Found by
  LongLineCheck under load. Now the next cut is begun until the glass is the one asked for.
- Small cuts (panes at the edge times edges up to 12000) are trimmed to the whole line as before, to the last bit. Cell Weave is over
  that in ListShapesCheck, so its fingerprint in list-shapes-v1.txt is new; trimmed to the whole line it gives the old one.
- In the app, hidden, with Jacob's settings and made-up sound, one 6 s line of about 7000 px: Stained Glass 0.5 FPS with stalls of up to 2011 ms
  before, 60 and none now. All 72 brushes in the list: none under 56 FPS.
- SliderSwapCheck fails now and then on the emit items, on the versions before this too.
- Ink Bleed nodes still fell to 15 FPS on such a line (7 before): twenty glazes, each with its own guide. A guide that takes over
  4 ms is now drawn behind the scenes, the last one staying up until it is ready, and the brush list's live preview draws at most a
  tenth of the time. 60 FPS. Left: one hitch of 0.1 to 0.2 s as the pen lifts on Ink Bleed and Storm Clouds (the picture of the canvas then).
- Try-out copy: kinseam-dev/try-both, "Try Kinseam both.cmd", Spout name KinseamTryBoth. Not pushed, merged or released.

## .64 with the wallpapers, and the full test suite (branch `claude/release-64`, 2027-01-01)

Jacob asked for `claude/match-nodes` and `claude/wallpaper-button` in .64. Master had the first and the speed work already; this branch adds the second.
The suite's first run (before the speed work was in): every live test passed, and five unit checks failed.

1. **GraphCostCheck** (the 0.0 ms of Line nodes and Gradient Trail nodes, known since .63): with their sliders at 0 they could move but don't, so nothing was worked
   out in the measured frames. Now they count as worked out once, as brushes that stand still do.
2. **PreviewCanvasCheck:** Fit couldn't zoom out far enough for Pulse Shapes nodes with every preview open. The smallest zoom is 15% now, not 25%.
3. **NodeFoldCheck:** one slider of Spin Shapes nodes stood 7 pixels too high. **GraphFileCheck** only looked at a node's first setting; Turntable and Burst apart do work
   the moment they are added.
4. **WallpaperCheck** needs a drawing and a pretend Steam. The live test `wallpaper` gives it both; alone it checks only how the folder is found.

The suite was run again with all of it in: every live test and all 228 unit checks passed.
