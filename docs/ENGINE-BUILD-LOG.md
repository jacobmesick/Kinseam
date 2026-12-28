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
3. Move shaded strokes onto the engine (Travel, Metal, Glass, Oil). They are the slowest left: Pulse Lines
   holds about 85 at 60 FPS. After that, the rest of the list in step 5 of "new engine started".
4. Songs and Clips still don't store the brush recipe, seed or tilt. The living SVG code could give them all three.

**Not tested by Claude:** tablet, real Resolume, real music, Mac.
