# Happy Accidents Implementation Plan (Kinseam .52)

> **For agentic workers:** REQUIRED SUB-SKILL: superpowers:executing-plans (native, inline, as the last node features were built). Steps use checkbox (`- [ ]`) syntax.

**Goal:** Ten new nodes and one new option, so every brush on the two sketch sheets can be built, and changed, in the node Brush Lab.

**Architecture:** Each node is a `Type` in `AlcNodes` and an `Op` registered in `AlcGraphNodes.MAKERS`. The new Ops live in one new file, `AlcGraphPlay.java`, because `AlcGraphNodes.java` is already 2,500 lines. Files, undo, pins, previews, cost and Claude's node list all read the catalogue, so they pick the nodes up from there.

**Tech Stack:** Java 8 source, Swing, the existing check classes in `tools/tests/org/alchemy/core`.

**Spec:** the Design section below, and the sheets `../specs/2026-12-26-brush-sketches.svg` (1-9) and `-2.svg` (10-18).

## Design

### The rule
No brush is special. Each ready-made brush is ordinary nodes the artist can open, rewire and learn from.

### The nodes

| Node | Group | In > out | What it does | Settings (default) |
|---|---|---|---|---|
| **Nib** | Marks, Along a path | Path > Marks | A flat pen tip swept along the line | Width 24, Thickness 10 % (0 a blade, 100 round), Angle 0-360 (45), Sides: one / two (two), Follow |
| **Spray** | Points, Place | Path > Points | Points thrown in a circle round the line | Radius 24, Density 40, Pattern: loose / sunflower / rings (loose), Soft edge 30, Builds up 50, Follow |
| **Rays** | Marks, Along a path | Path > Marks | A straight stroke at every step of the line | Spacing 8, Length 60, Width 1.5, Way: along / across / mirrored (across), Follow |
| **Weave** | Marks, Along a path | Path, With (optional path) > Marks | Threads sewn between places on lines | Join: in step / times / near (in step), Spacing 8, Times 2 (0-9), Reach 48, Bow 0, Width 1, Follow |
| **Overshoot** | Paths, Copy and grow | Path > Path | Flings the line off itself, further where you drew faster | Throw 60, Sideways 0 (-100..100), Copies 8 (0-24) |
| **Orbit** | Paths, Bend | Path > Path | A point on a gear that rides along the line | Radius 24, Turn every 40, Second arm 50 %, Gear 3 (1-9) |
| **Drips** | Paths, Copy and grow | Path > Drips (paths), Tips (points) | Paint that runs down where the pen was slow | Length 90, Amount 40, Runs for 1.5 s |

**Scatter** gains **Throw**: any way (default, as today) / along / across. Along throws forwards only; that is the splatter.

Every number takes a signal, as on every other node. Rays, Weave, Nib and Spray read theirs place by place.

| **Feedback** | Marks, Copy | Marks > Marks | Remembers what was drawn a moment ago and draws it again, moved, smaller and fainter, over and over | Echoes 12 (0-40), Every 0.07 s, Step: by the clock / on the beat, Zoom -6 % (0 no change, so a wire pumps it), Turn 3 deg, Drift x and y 0, Fade 10 %, Hue 0, Middle: canvas / stroke (canvas) |

**Feedback is a loop inside one node.** Wires still only run forwards, so a brush can't lock itself up. It keeps past *shapes*, not pixels: each is worked out once, and after that only moved. Because each echo is a moment of the past, the echoes hear the music later by themselves. On the trial (software drawing, busy machine) a pixel loop took 31 ms a frame at 2560x1440 and went soft and gappy; 25 echoes as shapes took 15 ms, 50 took 19 ms, and stayed sharp. The pixel loop on the graphics card already exists for the whole canvas, under Effects > Feedback, and stays as it is.

Two more are **signals**, and make every setting of every node react in space as well as in time:

| Node | Group | In > out | What it does | Settings (default) |
|---|---|---|---|---|
| **Travel** | Signals, Change a signal | Signal > Value | The sound runs along the line: further along hears it later | Takes 0.8 s (0-4, or in beats), From: start / end / middle (start), Fades 0 % |
| **Spectrum along** | Signals, Music | (none) > Value | Bass at one end of the line, hats at the other | From low 0 / To high 100 %, Way: up / down / there and back, Later 0 s |

Today a live music signal has one value for the whole stroke at a time (`uniform` in `Source.begin`). Travel keeps the last 4 seconds of what is plugged in and reads it back by place.

### Decisions, and why
- **Travel and Spectrum along cost more than other signals:** a setting they reach is worked out for every place, on every frame with sound. They rest when the sound (and what is still travelling) is over, and Task 9 times a brush using them on a wall of live strokes.
- **Rays is new instead of a change to Stamps.** Stamps stretch 6 times at most, so they can't make long needles. A new stamp shape would also move every old brush that has Random wired into Shape.
- **"Mirrored" is the article's swapped x and y**: a line heading at angle a gets a ray at 90 - a.
- **Two-sided Nib colours:** each side carries its number, so Alternate gives the two colours, and its Swap on turns the paper over on the beat. Marks of one colour are drawn together, so where a stroke crosses itself one side is always on top. The sheet drew them in stroke order; the finished look differs there.
- **Overshoot uses speed smoothed over 8 points.** On a test stroke with 0.4 px of hand wobble, raw speed made the thrown line ragged by up to 7.7 px, smoothed by 1.7 px.
- **Weave with nothing in With** sews the line to itself, or, when several lines come in (Overshoot's copies), each to the next. In step sews matching places; Times sews place n to n x Times round the line; Near sews places within Reach.
- **Drips run after the pen lifts, then rest.** Once run, they cost nothing more.
- **Left out:** the candy twist (16; it didn't read well), and Bristles (later).

### The limits
| Node | Most per stroke | When it is reached |
|---|---|---|
| Spray | 2,500 points | Thins evenly over the whole stroke |
| Rays | 1,500 | Spacing opens up evenly |
| Weave | 1,500 threads | Spacing opens up; Near drops threads evenly |
| Overshoot, Orbit | the existing 2,000 lines and 60,000 points | Fewer copies; coarser curve |
| Drips | 200 | Fewer drips, evenly |

The first three grow with the user's own Longest stroke setting, as marks do now. The Lab's existing "trimmed" note says when a node is at its limit. Task 9 times them, and lowers a number that is too slow.

### More with less
What a brush costs is mostly how much line is drawn and how many points it is made of. In this order, because the first three should not show:
1. **Curves, not short straight pieces.** Overshoot, Orbit and Weave's bowed threads are fitted with curves, never more than 0.5 px from the exact line. The trial shell went from 5,000 points to 750 and looked the same.
2. **Plain dots when tiny.** Spray's dots under 1.6 px in radius have four corners, those up to 3 px six; larger ones are round. An SVG export always gets round ones.
3. **Nothing drawn for nothing.** A stroke is worked out again only when something in it would move by 0.5 px or more; lines that would lie closer than 1.5 px to the last are left out.
4. **Detail**, one setting on Overshoot, Weave, Rays and Spray (100 %): fewer lines or dots, each wider, so the stroke keeps its weight. It takes signals like any other, so a drop can fill a brush out.
5. **Old strokes first.** When frames run late, the existing performance guard lowers Detail on the oldest strokes, never on the one being drawn, and never in an export.

### The ready-made brushes ("Happy Accidents", 15, and "Sound Bodies", 6)
Folded Nib (1), Kick Spray (2), Splatter (3), Spun Hatching (4), Beat Beads (5), Bass Wiggle (6), String Art (7), Shell (8 and 18), Moon Loop (10), Spider Silk (11), Wings (9 and 12), Sunflowers (13), Graffiti (14), Gear Vine (15), Paper Flower (17). Beat Beads and Bass Wiggle need no new node.

**Sound Bodies**, from the live page: Shockwave (Kick > Travel > Nib width), Skyline (Spectrum along > Rays length), Breathing Shell (Bass > Travel > Overshoot), Feather Wings (Spectrum along > Weave), Echo Tunnel (Kick > Ribbon width > Feedback), Paper Mandala (Spectrum along > Nib > Repeat). Moon Loop, Spider Silk, Gear Vine and Sunflowers above are wired the same way instead of twice.

## Global Constraints
- Java 8, ISO-8859-1 sources, ASCII only.
- Old brushes draw exactly as before.
- Everything is vector paths; no pixels.
- Chance comes from the stroke's seed: the same stroke always draws the same, and a mark already drawn never jumps.
- No sample code from the article is copied.
- Words on screen are plain, with a tip on every node and setting.
- Branch `claude/happy-accidents-52`, made from master after .51 is merged. No merge without the user's word.

## Review Focus
1. A tap (one point) or a stroke standing still: something small and sane, never an exception or NaN.
2. A mouse (no pressure, tilt or lean): every ready-made brush still looks good.
3. A very long stroke: at its limit, evenly thinned, and the pen doesn't lag.
4. A filled pen (closed loop, or an area with holes) into each path node.
5. Several lines coming in (Mirror copies, Slice, Grow) into Weave and Overshoot: no blow-up in count.

## Tasks

Run a check with `bash $S/bt.sh <Check>`. Each check class prints `ok`/`FAIL` lines and exits non-zero on a failure. Each new Op is `static final class X extends AlcGraphNodes.Op` in `AlcGraphPlay.java`; path nodes set `paths`, Spray sets `points`, and the rest set `marks`.

### Task 1: Frame, and Rays
**Files:** Create `src/org/alchemy/core/AlcGraphPlay.java`, `tools/tests/org/alchemy/core/PlayNodesCheck.java`. Modify `AlcNodes.java` (catalogue), `AlcGraphNodes.java` (MAKERS).
**Interfaces:** Produces `AlcGraphPlay.Rays`; helper `static float way(String way, float a)` (radians); `static final int MAX_POINTS_SPRAY = 2500, MAX_THREADS = 1500, MAX_DRIPS = 200`.
- [x] Test `rays()`: on a level 400 px line, Spacing 10, Length 60: 41 rays; *across* are 60 tall and *along* 60 wide (within 1 px).
- [x] Test `mirrored()`: `way("mirrored", a)` = PI/2 - a, for a = 0, 0.5, 2.
- [x] Test `raysSpeed()`: Speed wired into Length makes the fast half's rays longer than the slow half's.
- [x] Test `raysLimit()`: a 40,000 px line at Spacing 2 gives at most 1500 x longest, `trimmed` > 0, and the last ray is within 1 % of the line's end.
- [x] Run: fails, no node "rays". Build it as thin four-point shapes. Run: passes. Commit.

### Task 2: Scatter's Throw
**Files:** Modify `AlcNodes.java`, `AlcGraphNodes.java` (Scatter). Test in `PlayNodesCheck`.
- [x] Test `throwDefault()`: a brush text with no Throw gives the same points, float for float, as a copy recorded from .51.
- [x] Test `throwAlong()`: on a level line heading right, *along* gives y unchanged and x never less than before; *across* gives x unchanged.
- [x] Run: fails. Build as a `list("throw", ...)`, default "any way", `.fixed().late()`. Run: passes, with GraphNodesCheck, NodeConvertCheck and GraphFileCheck. Commit.

### Task 3: Nib
**Interfaces:** Produces `AlcGraphPaint.Nib`; a mark's row is its side (0 or 1).
- [x] Test `nibAngle()`: Width 40, Thickness 0, Angle 0 on a level line is under 1 px tall; Angle 90 is 40 tall.
- [x] Test `nibSides()`: a full circle gives both sides; Alternate gives exactly two colours; Sides one gives one mark a line.
- [x] Test `nibWhole()`: with Thickness 0, every edge point is within Width / 2 + 0.5 of the line; the pieces meet with no gap where the side changes.
- [x] Test `nibTap()`: one point draws the tip itself, finite numbers only.
- [x] Nib has Held: still / with the pen. (Lean direction gives how near the lean is to one way, not an angle, so a wire can't turn the tip all the way round.) Test `nibLean()`: with the pen, a lean that passes north doesn't spin the tip (no jump over 20 degrees between neighbours that lean under 5 apart). Unwrap the angle along the line if it fails.
- [x] Run: fails. Build: the swept tip, cut where the heading crosses the tip's angle; the round part by offsetting. Run: passes. Commit.

### Task 4: Spray
As built: Soft edge draws points towards the middle, none ever lands outside Radius; a held sunflower keeps growing; Density never moves a point, it only adds or takes away.
**Interfaces:** Produces `AlcGraphPaint.Spray` (Points; `angle` points outwards from the line).
- [x] Test `sprayInside()`: with Soft edge 0, every point is within Radius of the line.
- [x] Test `sprayStays()`: the points of a stroke's first 100 ink points are all still there, in the same places, when it has 200 (under the limit).
- [x] Test `sprayHold()`: `held` 2,000 ms on the last point gives more points than 0 ms, all round it; Builds up 0 gives the same count; more than 4 s adds nothing more.
- [x] Test `sprayLimit()`: wanting 20,000 keeps at most 2500 x longest, and each tenth of the stroke has 7-13 % of them.
- [x] Test `sprayPatterns()`: *sunflower* has no two points of one head closer than half its mean spacing; *rings* fall on whole rings.
- [x] Run: fails. Build: each point has a rank from its hash and is kept while rank < limit / wanted, so thinning never moves one. It is woken as Dwell is while the pen rests. Run: passes. Commit.

### Task 5: Overshoot
- [x] Test `overStill()`: an even-speed straight line with Sideways 0 is only shifted along itself; Copies 0 gives one line, Copies 8 gives nine, the drawn one first.
- [x] Test `overFast()`: the fast half is thrown further than the slow half.
- [x] Test `overWobble()`: with 0.4 px of noise added, no thrown point is over 3 px from the clean stroke's.
- [x] Test: points close together on whole pixels, with a jumping speed, add under 1.5 px of raggedness at a 95 px throw. (8 points weren't enough: it smooths over 22 px either side.)
- [x] Test `overMany()`: 200 lines in with Copies 24 stays within MAX_PATHS and MAX_POINTS.
- [x] Run: fails. Build on `Many`. Run: passes. Commit.

### Task 6: Weave
**Interfaces:** Consumes Overshoot's order of lines (Task 5). Socket "b" (With) may be empty.
- [x] Test `weaveStep()`: two level lines 100 apart, Spacing 10: upright threads 100 long.
- [x] Test `weaveTimes()`: on a circle, Times 2, thread n runs from place n to 2n (mod count).
- [x] Test `shows()`: only the settings its Join uses are shown (Reach is also a Layer's).
- [x] Test `weaveNear()`: every thread is no longer than Reach and none joins next-door places; the same input gives the same threads.
- [x] Test `weaveLimit()`: a 40,000 px scribble in Near finishes within 30 ms, with at most 1500 x longest threads.
- [x] Test `weaveAlone()`: nothing in With works, and so does With plugged in and then deleted.
- [x] Run: fails. Build: Near uses a grid of Reach-sized squares, not every pair. Run: passes. Commit.

### Task 7: Orbit and Drips
As built: Orbit also has Start (a Wave there rolls the gear). Any wet line drips a little, so the node always shows something; most come where the pen was slow. The app's own draw_stroke moves at one even speed, so judge speed brushes with a hand-like stroke.
- [x] Test `orbit()`: every point is within Radius x (1 + Second arm) of the line; Radius 0 returns the line; a long line stays within MAX_POINTS.
- [x] Test `dripsSlow()`: a stroke with one slow place drips there, straight down, Length or shorter; an even stroke at full speed hardly drips.
- [x] Test `dripsRun()`: half way through Runs for, drips are part grown; afterwards `moves` work stops (no new layout over 60 frames).
- [x] Test `dripTips()`: one Tip at the end of each drip.
- [x] Run: fails. Build. Run: passes. Commit.

### Task 7b: Travel and Spectrum along
**Interfaces:** `Sig` nodes that are not `uniform`; Travel reads its input at `run.mid` once a frame into a ring of (time, value).
- [x] Test `travelLate()`: a kick at 0 ms with Takes 1 s is at the start at once, at the middle at 500 ms and at the end at 1,000 ms (within a frame); From end and From middle likewise.
- [x] Test `travelZero()`: Takes 0 gives what goes in, everywhere.
- [x] Test `travelFrames()`: at 30 and at 120 frames a second the pulse is in the same place at the same time.
- [x] Test `travelRests()`: silence, then no layout work after Takes has passed; the pen's own signals (Pressure) pass through unchanged and are never delayed.
- [x] Test `spectrumAlong()`: sound only in the lowest band moves the start and not the end; down is the reverse.
- [x] Test `reaction()`: Reaction 0 stills both, as it stills Bass.
- [x] Run: fails. Build. Run: passes, with GraphRunCheck and GraphPinsCheck. Commit.
- [x] Seen in the real app: Rays zigzagged on a real pen's whole-pixel points. `Steps` now takes its angle over 8 px either side (off by 15 degrees before, 2 after; square corners still turn at once).
- Note for Task 9: NodeGrowthCheck's "drawn again just the same" (Particles) fails now and then when the machine is busy, on .51 too (5 of 16 runs). Probably the brush's own pacing, which goes by measured time.

### Task 7c: Feedback
**Interfaces:** `AlcGraphPlay.Feedback`; Marks > Marks, with `fades()` and `alpha(i)` for the fade; a mark's place in the row moves on by one each echo, and **Hue** colours them.
- [x] Test `echoPlace()`: echo k is the shape from k x Every ago, zoomed Zoom^k, turned k x Turn and faded (1 - Fade)^k, within 0.5 px.
- [x] Test `echoLater()`: a kick that swells the line is seen in echo 5 five steps later.
- [x] Test `echoFrames()`: at 30 and at 120 frames a second the picture at 2 s is the same, and echoes glide between steps instead of jumping.
- [x] Test `echoOnce()`: the marks coming in are worked out once a step however many echoes there are.
- [x] Test `echoRests()`: with no sound and the pen up, it settles and then costs nothing more.
- [x] Test `echoLimit()`: 40 echoes of a 60,000 point brush stay within MAX_POINTS by dropping the oldest; Repeat into Feedback and Feedback into Repeat both work.
- [x] Test `echoExport()`: an SVG has every echo as a path, no picture.
- [x] Run: fails. Build. Run: passes. Commit.

### Task 8: The 21 brushes, and how it reads
As built: Splatter is called Thrown Paint and Skyline is Sound Skyline (both names were taken). The SVG export was tried in the real app: paths only, no pictures.
**Files:** Modify `AlcGraphBrushes.java`, `docs/MANUAL.md`; add `docs/manual/node-accidents.png`. Test `PlayBrushesCheck.java`.
- [x] Test: each of the 21 loads with nothing dropped, uses at most four layers, draws something with a pen, a mouse and a tap, in silence and with music, and exports as SVG paths only.
- [x] Draw all 21 on one stroke and compare them by eye with the sketch sheets. Fix the ones that lose the idea.
- [x] Every node and setting has a tip; the manual gets a "Happy accidents" section, one line a node.
- [x] Run NodeViewCheck, GraphEditCheck, SvgNodeCheck: pass. Send the user the sheet of real brushes. Commit.

### Task 9: Speed, then the lot
- [x] In `GraphSpeedCheck`: each new node at its limit is timed. Decision: the test is time a stroke (at most 7 times Stamps), not time a point: plain Dots already cost 1.5 times Stamps a point. At the limit, on a slow machine: Weave near 5.4 ms, Spray 3.5, Overshoot 3.2, Orbit 3.1, Feedback 3.0, the rest about 1 or less. No limit had to come down.
- [x] Test `fewer()` (was `curves()`): thrown copies keep only the points they need, within 0.3 px, about a quarter of what a pen gives. Points left out instead of curves fitted: just as few, and Weave can still sew place to place. Orbit was already drawn as coarsely as it can be (0.35 px).
- [x] Test `detail()`: Detail 50 gives half as many, with as much ink within 15 %; what is left stands where it stood.
- [x] `smallMoves()` left out: on the brushes that cost most, 0 to 1 % of the frames move everything by less than half a pixel. It would only spare brushes that are light already.
- [x] Dots with fewer corners left out: they would change how existing brushes with Dots look, and Detail saves more.
- [x] Test `guard()`: old strokes give up lines before new ones, the newest never, they come back without flickering, and what is saved or frozen has all of them. 12 moving Kick Sprays: 27 frames a second without it, 45 with it (no graphics card, four cores). Off when Live resolution is *Off (always full)*, and while a video is rendered.
- [x] The NodeGrowthCheck flake: the check let the brush skip points on a busy machine (its pacing goes by measured time). The check now turns pacing off under the pen too.
- [x] Play it live in the app with all 21, watching frame times: 21 moving strokes, one of each, 45 frames a second with no graphics card on four cores.
- [x] A review of the whole branch as a separate pass, against Review Focus (by the author, not a second reader). Found and fixed, each with a test: Overshoot changed the pen's own line for every other node, lost the holes of a filled area, left too few points for a Wave after it, and Weave matched two thinned lines wrongly.
- [x] All brush checks, the full suite, the .52 installer and update, and a test of the finished update. Send both files.
