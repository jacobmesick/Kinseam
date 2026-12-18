# Kinseam Development Roadmap

*Built on the Task 001 audit ([KINSEAM_ARCHITECTURE.md](KINSEAM_ARCHITECTURE.md)), which
lists the class and file behind every "exists" below.
Sizes are in working sessions, like the to-do list in [PROJECT-NOTES.md](PROJECT-NOTES.md).*

**Direction (Jacob's answers):** purpose: *all* (live VJ sets, a tool for others, art);
aesthetics: *organic, abstract, geometric, glitch, minimal*; priority: *new creative
capability and a stronger engine, both*; architecture: *experimental*.

**Ground rules for this whole roadmap**

- Extend, don't rewrite. Existing brushes are not modified; new work comes as new
  modules or as core additions that every brush gets for free.
- Every per-frame system needs a free "off" path (the `AlcReactions.anyOn` pattern), so
  nobody pays for features they aren't using.
- Append-only for anything stored by index (`AlcMusic.LISTEN`, `AlcReactions.NAMES`).
- Anything that moves a path calls `AlcShape.touch()`.
- Each phase ends with a check on the show PC: `kinseam-perf.txt` and the brush cost meter
  before and after.

---

## 1. Creative principles

From the brainstorm, kept as written:

- **A. Every brush is useful without audio.** Music enhances; it is never required.
- **B. Every brush has an expressive range**, from delicate to chaotic.
- **C. Randomness is controllable:** an amount and, for new brushes, a seed.
- **D. Brushes interact.** The best results come from combinations.
- **E. Performance is never an afterthought.** Each feature gets a frame budget.
- **F. Keep Alchemy's spirit.** Exploration over configuration; no Photoshop-style UI.

Added from the audit:

- **G. Glitch the geometry, not the pixels.** Pixel glitches (datamosh, pixel sort) are
  everywhere, and Resolume already does them on the GPU after Spout. Tearing, slicing and
  stuttering the *vector strokes* is something only Kinseam can do.
- **H. Minimal is a behavior, not a lack of features.** Restraint (few strokes, stillness
  in quiet passages, negative space) gets real tools.

---

## 2. Future architecture

Green = new, grey = exists today (verified). Nothing existing is removed.

```mermaid
flowchart TB
    subgraph AI["Audio Intelligence"]
        A1[AlcAudio / AlcAudioSpectrum<br/>bands, transients, pitch, waveform]:::exists
        A2[AlcAudioClock + AlcOscSync<br/>beat grid, BPM]:::exists
        A3[+ centroid, flux<br/>in AlcAudioSpectrum]:::new
        A4[AlcAudioSections<br/>energy trend: build / drop / breakdown]:::new
        A5[AlcSignals<br/>one named list of every source<br/>incl. clock LFOs]:::new
    end

    subgraph MOD["Modulation"]
        M0[AlcMidiMap registry<br/>every control by key]:::exists
        M1[AlcModulation<br/>source -> control, depth, curve,<br/>smooth, attack/release, base value]:::new
    end

    subgraph BEH["Behaviors"]
        B1[AlcReactions x12]:::exists
        B2[Affects: LivingPulse, Mirror,<br/>ChromaticAberration...]:::exists
        B3[AlcMotion, AlcGpuFx]:::exists
        B4[New Affects: Vector Glitch, Travel,<br/>Hush, Budget, Erode done]:::new
    end

    subgraph COMP["Composition"]
        C1[AlcPresets]:::exists
        C2[AlcScenes<br/>capture/recall + bar-synced transitions]:::new
        C3[Echo brushes<br/>stack v1: replay stroke through more brushes]:::new
    end

    subgraph BR["Brushes (modules)"]
        R1[34 Create / 14 Affect]:::exists
        R2[Mycelium, Topography,<br/>Moire, ...]:::new
    end

    subgraph REC["Recording / output"]
        O1[AlcSongs .kinseam, AlcSongEditor,<br/>.kcanvas, AlcKeep, SVG/PDF/PNG, Spout]:::exists
        O2[Set bundle: songs + scenes + maps]:::new
    end

    A1 --> A3 --> A5
    A2 --> A4 --> A5
    A1 --> A5
    A5 --> M1 --> M0 --> BR
    A5 --> B1
    A4 --> C2
    C2 --> M0
    C3 --> BR
    BEH --> BR
    BR --> REC
    C2 --> O1

    classDef exists fill:#3a3f3a,stroke:#9aa,color:#eee
    classDef new fill:#2f6b4f,stroke:#d4af37,color:#fff
```

---

## 3. The six systems: what exists, what to build

### 3.1 Audio Intelligence

**Exists:** level, bass, high, 8 EQ bands (incl. Sub and Mid), 5 detection bands with genre
presets, kick/snare/hat transients, pitch, waveform, BPM, beat grid 1/1–1/16, OSC tempo
(`AlcAudio`, `AlcAudioSpectrum`, `AlcAudioBands`, `AlcAudioClock`, `AlcOscSync`).
Continuous signals and discrete events are already separate.

**Build:**

| Item | Where | Size | Why |
|---|---|---|---|
| Spectral **centroid** (brightness) | `AlcAudioSpectrum` (where the FFT lives) + getter on `AlcAudio` | small | Colour that follows timbre, works on non-melodic music (pitch doesn't) |
| Spectral **flux** (rate of change) | same | small | Restlessness → jitter/turbulence; input to section detection |
| **`AlcAudioSections`**: per-bar energy and flux history → *build*, *drop*, *breakdown* events | new core class, fed once per bar by `AlcAudioClock` | 1–2 sessions, then tuning at shows | Lets visuals change *with the song's structure*. The most "instrument-like" leap |
| **`AlcSignals`**: one named, append-only list of every source (existing + new + clock LFOs: sine/saw/square at any division) | new core class; `AlcMusic.LISTEN` and Reactions keep their indexes and get new entries appended | 1 session | One menu of sources for Modulation, Reactions and Scenes |

Skip: **stereo width**. Capture is mono; DJ mixes are narrow and club systems often mono.

Risk: section detection will misfire. Make it **armed** (a toolbar/MIDI toggle), quantize
its events to the bar, and show what it thinks is happening in `AlcStatus`.

### 3.2 Parameter Modulation

**Exists:** every brush control has a stable key in `AlcMidiMap`, and MIDI already drives
any slider generically via `apply()` → `AlcSubSlider.setValue()`.

**Build `AlcModulation`** (core, ~2 sessions):

- **Binding:** control key → source (from `AlcSignals`), depth (±), curve
  (linear/exp/log/step), smoothing, attack/release, invert. Toggles use a threshold (gate);
  lists aren't modulated.
- **Base value:** the user's own setting is kept separately; modulation moves the slider
  *around* it. Hand drags and MIDI move the base; MIDI and modulation coexist.
- **Quiet apply.** This is the critical part (audit risk 2):
  - `AlcToolBarSubSection.watchForSongs()` skips recording while
    `AlcModulation.isApplying()`.
  - The preview refresh is skipped too.
  - `AlcPresets.save()` stores the **base** value, not the modulated one.
- **Tick:** a new step before brush animation in `AlcFrameClock.tick()`, with nothing to do
  when there are no bindings.
- **UI:** the right-click menu that already says *Learn MIDI* (`AlcMidiMap.showMenu`) gets
  *Modulate by ▸*. `AlcMidiPanel` gets a Modulation tab. No brush changes; all 34 Create
  and 14 Affect modules get it on day one.
- **Songs:** record binding changes (one action), not the per-frame values.

### 3.3 Behaviors

**Exists:** `AlcReactions` (Swell, Ripple, Jump, Spin, Shake, Burst, Wobble, Drift, Glow,
Hue Shift, Fade, Twinkle, each with an amount and a band, per brush, follow-live or
keep-per-stroke); Affects (`LivingPulse`, `Mirror` with Kaleidoscope,
`ChromaticAberration`, the originals); `AlcMotion`; `AlcGpuFx` (Feedback, Glow, Blur).
This *is* the brainstorm's "behavior engine": behaviors written once, applied to any brush.

**Build** as new Affect modules first (no core change; promote to Reactions later if they
earn it, appending to `NAMES`):

| Behavior | Aesthetic | Notes |
|---|---|---|
| **Vector Glitch**: Tear (split a path and offset the pieces), Slice (horizontal bands of a stroke slide sideways), Stutter (hold the last pose on hats), Crunch (snap points to a coarse grid) | glitch | Principle G. Triggers: snare, flux spikes, *drop*. Follow `LivingPulse`'s pattern for touching every live stroke |
| ✅ **Erode / Decay**: strokes thin, fragment and dissolve over N bars (done 2026-12-18 as *Erode*) | minimal, organic | Clock-timed |
| **Travel**: a bright pulse runs along every stroke on the beat | light, geometric | Needs a short spike: drawn as extra shapes vs. a GPU pass |
| **Stroke budget**: N strokes alive; the oldest dissolves (not pops) | minimal | Extends `AlcLayerLimit` (which already deletes the oldest) with a fade-out |
| **Hush**: strokes still and desaturate when the music thins | minimal | Partly exists as the *Fade* reaction; Hush adds stillness and desaturation |

### 3.4 Brush Stacks

**Exists:** a stroke is drawn by one Create brush, with any Affects and Reactions on top.
Presets save a brush plus its affects. `AlcAutoDraw` already replays a stroke through a
brush by dispatching mouse events.

**Constraint:** one `currentCreate`, plus static shared `canvas`/`toolBar` fields (audit
risk 1). Two Create brushes can't share live pen events directly.

**Build in two tiers:**

1. **Echo brushes (v1, ✅ done, built live: see PROJECT-NOTES).** Mark up to two extra brushes as *echoes*. On pen
   release, the stroke is replayed through each echo brush using the `AlcAutoDraw`
   dispatch path, with the brush switches done quietly (`AlcHistory.quietly` exists). The
   result is Circuit Trace + Glitter + Smoke from one gesture, and no brush changes.
   Risk: brushes that depend on drawing *speed* see replay timing. Replay at the recorded
   pace (Songs already stores timing).
2. **Live stacks (v2, experimental).** Feed pen events to several brushes at once, each
   isolated with the `AlcPreviewSandbox` static-field swap. Only attempt this if v1 proves
   the creative value.

A **stack preset** = brush + echoes + affects + reactions + modulation bindings, which is
`AlcPresets` extended.

### 3.5 Scenes and Transitions

**Exists:** per-brush presets on MIDI pads (`AlcPresets`, `preset:` keys); every control
(brushes, GPU effects, Songs, toolbar) addressable by key (`AlcControl.allControls()`).

**Build `AlcScenes`** (~2–3 sessions):

- **Scene** = current brush + echoes + affects on + reactions + modulation bindings + any
  set of control values across brushes + audio band preset + Motion + GPU-effect controls.
  It is saved as a small text file in a `scenes/` folder, shareable like Songs. Loading
  touches unloaded brushes through the `ensureLoaded` pattern.
- **Transition over N bars** (`AlcAudioClock`): sliders interpolate through the same quiet
  apply as Modulation. Toggles and lists switch at a chosen point (start, middle or end).
  Example: geometric → organic over 8 bars means branching rises, Mirror segments fall and
  the palette drifts.
- **Triggers:** MIDI pad (`scene:` prefix, like presets), the Songs timeline (one action),
  and **section events** (*on the next drop, go to scene B*).

### 3.6 Recording and Project

**Exists:** Songs (every pen move, pressure, brush, colour, setting, affect, Clear and
Freeze with timing; OSC or sound-start triggers; timeline editor), `.kcanvas` with animation
state (`AlcKeep`), PDF/SVG/PNG export, and Spout to Resolume/OBS for video.

**Build:**

- ✅ **Set bundle** (done 2026-12-11, `.kset`, see PROJECT-NOTES): one folder or zip holding songs + scenes + MIDI map +
  modulation map, so a whole show (or a shared toolkit for other VJs) travels as one item.
  It must not be called `.kinseam`, which is already Songs (audit risk 8). Suggestion:
  `.kset`.
- **Seeds** are opt-in per brush (new brushes from day one; old ones only when touched for
  other reasons). Songs replays a *performance*, not identical pixels, and that's fine:
  it's a feature.
- ✅ **Kinseam Player** (done 2026-12-12, phase 19): recorded songs played for the audience from
  MIDI pads, in an arranged order, with auto-play, loop and a clear between songs (Fade over bars or
  Cut on the beat). Still open: syncing a recording with a DJ's recorded mix or a live stream.

---

## 4. Brush families

New brushes are listed against the families they join, so the gaps show. ✅ = exists.

| Family | Already have | New (priority order) |
|---|---|---|
| **Organic** | ✅ Kintsugi, Inchworm, Voronoi Weave, Storm Clouds, Mycelium, Frost, Roots, Frequency Bloom, Vine | |
| **Fluid / abstract** | ✅ Ink Bleed, Smoke Drift, Harmonic Smoke, Perlin Flow, Flow Field, Topography, Silk Ribbon, Waveform Calligraphy | |
| **Geometric / minimal** | ✅ Circuit Trace, Voronoi Shatter, Spin Shapes, Frequency Comb, Mirror/Kaleidoscope, Texture Fill, Moiré, Tessellation, Harmonic Lattice | |
| **Light** | ✅ Lightning, Glitter, Christmas Lights, Oscilloscope Ribbon, Gradient Trail, Harmonic Stipple, Light Painting | |
| **Glitch** | ✅ Chromatic Aberration (affect), Transient Stamp, GPU Feedback, Vector Glitch (affect) | |
| **Make your own** | ✅ Brush Lab v1 (recipes: layers of ribbons, lines, dots, stamps; wires from pen, music, time, chance) | Brush Lab v2: Copies and Sparks layers, stamps you draw, formulas, a node view of the wires, recipes as their own brushes in the list |

Already built, so dropped from the brainstorm's list: Oscilloscope Ribbon, Kaleidoscope,
Watercolor (Ink Bleed), Chromatic Shift (Chromatic Aberration), branching lightning.
Deferred: Liquid Lens and Liquid Metal. They are refraction and shading effects that suit
a GPU shader pass in `AlcGpuFx` better than vector brushes.

**Mycelium**, the next signature brush (`modules-2.0/mycelium`, ~2 sessions):

- Branches grow from the stroke and **seek nearby strokes on the canvas** (`canvas.shapes`
  with a spatial grid), so strokes start to connect. This is principle D, and the first
  brush where strokes interact.
- Bass makes growth spurts, mids add branching, hats release spores, and a kick sends a
  pulse along the network.
- Seeded `Random` (principle C), Freeze support via `AlcLive`, fields that `AlcKeep` can
  save, and a cost budget checked against `AlcBrushCost`.

---

## 5. Implementation sequence

| # | Phase | Main files | Size | Proves |
|---|---|---|---|---|
| 0 | ✅ Audit (this document + architecture) | docs only | done | |
| 1 | **Performance baseline**: profile a show-like set, try generational ZGC (already planned) | `AlcFrameLog`, launcher flags | 1.5 | Headroom for everything after |
| 2 | ✅ **Centroid + flux** as *Bright* and *Change* (appended to LISTEN). `AlcSignals` not built yet: modulation reads the LISTEN names plus 4 clock waves directly | `AlcAudioSpectrum`, `AlcAudio`, `AlcMusic` | done 2026-12-11 | New sources appear in Reactions immediately |
| 3 | ✅ **Modulation** with quiet apply and base values (right-click a slider: *Modulate...*; gold tick = your setting; MCP tool `modulation`) | new `AlcModulation`, `AlcFrameClock`, `AlcToolBarSubSection`, `AlcPresets`, `AlcMidiMap`, `AlcSettingsWindow` | done 2026-12-11 | Any audio source on any slider, all brushes |
| 4 | ✅ **Vector Glitch** (Tear, Slice, Crunch, Stutter, Mix). Stroke budget/Hush done in phase 12 | `modules-2.0/vectorGlitch` | Vector Glitch done 2026-12-11 | Glitch and minimal families, no core risk |
| 5 | ✅ **Mycelium** v1: growth, branching, seeking and joining tested; spores and the kick pulse need real audio | `modules-2.0/mycelium` | v1 done 2026-12-11 | Strokes that interact |
| 6 | ✅ v1 **Scenes + bar-synced transitions** (Session > Scenes..., MIDI `scene:` pads, MCP `scenes`; Songs action in phase 13, drop trigger in phase 7) | new `AlcScenes`, reuses modulation's quiet apply, `AlcMidiMap` prefix | 2–3 | Performance arcs |
| 7 | ✅ v1 **`AlcAudioSections`** (build/drop) → scene triggers (arm a scene for the next drop; tuned on synthetic tracks, needs real-music tuning) | new class, `AlcAudioClock`, `AlcScenes`, `AlcStatus` | 1–2 + show tuning | Visuals that follow song structure |
| 8 | ✅ v1 **Echo brushes**: built live instead of replay-on-release (up to 2 echoes, live or 1/16–1/2 beat behind, offsets; Session > Echo Brushes..., MCP `echoes`, saved in scenes) | new `AlcEchoes`, `AlcCanvas` pen calls | done 2026-12-11 | Combinations from one gesture |
| 9 | ✅ v1 **Set bundle** (`.kset`): songs + scenes + MIDI map + modulation + presets + Reactions + music settings + echoes in one file; Session > Save Set... / Open Set..., MCP `sets`; opening backs up first | new `AlcSets`, reload hooks in `AlcMidiMap`, `AlcModulation`, `AlcReactions`, `AlcMusic`, `AlcEchoes` | done 2026-12-11 | A show travels as one item |
| 10 | ✅ v1 **Topography** (contour map; strokes merge into one range, other strokes lift the land; bass Rise, kick Pulse, Flow, Rough; audio parts need real music) | `modules-2.0/topography` | done 2026-12-11 | Fluid family, strokes that interact |
| 11 | ✅ v1 **Moiré** (Lines, Rings, Follow; top set moved by Drift, bass, kick, Change; audio parts need real music) | `modules-2.0/moire` | done 2026-12-11 | Geometric family |
| 12 | ✅ v1 **Travel**, **Hush**, **Stroke budget** affects (shared `AlcTint` so fades and greys stack; Hush needs real-music tuning; stillness not done) | `modules-2.0/travel`, `hush`, `strokeBudget`, new `AlcTint`, `AlcLayerLimit.removeShapes` | done 2026-12-11 | Light and minimal behaviours |
| 13 | ✅ v1 **Songs record a scene recall as one action** (plays back as the same morph; song editor *Scene here...*, copper marks). Live stacks (v2) **deferred**: decide after echo brushes have been played at a show | `AlcSongs`, `AlcScenes`, `AlcSongEditor` | done 2026-12-11 | Performance arcs in songs |
| 14 | ✅ v1 **Silk Ribbon** (strands in pieces with flowing gradients; Phase, Weave, palettes from the Colour Palette window; kick, bass, Change, hats; slow drift in silence). Lists saved by name in Songs and Presets, palettes travel in sets | `modules-2.0/silkRibbon`, new `AlcPalettes`, `AlcSongs`, `AlcPresets`, `AlcSets` | done 2026-12-12 | Fluid family, audio ribbons |
| 15 | ✅ v1 **Tessellation** (Triangles, Squares, Hexagons, Diamonds; kick wave turns tiles over, bass Swell, hat Sparkle, Mix, Flow; ripple in silence) | `modules-2.0/tessellation` | done 2026-12-12 | Geometric family |
| 16 | ✅ v1 **Light Painting** (glowing trail: core + halos; hat Sparks, kick Strobe, bass Bloom, Change Flicker; breathes in silence) | `modules-2.0/lightPainting` | done 2026-12-12 | Light family |
| 17 | ✅ v1 **Frost** (six-fold needles grow from the stroke, tap = snowflake; bass/Change growth spurts, hat Glint, kick Shimmer; grows slowly in silence) | `modules-2.0/frost` | done 2026-12-12 | Organic family |
| 18 | ✅ v1 **Roots** (roots drop from a rhizome along the stroke, wander and branch, tap = tuft; kick Sap pulse, bass/Change growth spurts, Change brightens the sap; slow growth and sap heartbeat in silence) | `modules-2.0/roots` | done 2026-12-12 | Organic family |
| 19 | ✅ v1 **Player** (Session > Player...: songs in an arranged order on MIDI pads; picture stays at the end; Auto-play, Loop, skip; Clear between on the bar: Fade 1/2/4 bars or Cut on the beat; Next/Stop/Clear/Spout pads; in Sets; MCP `player`) | new `AlcPlayer`, `AlcPlayerWindow`, `AlcPlayerList`; `AlcSongs.cueNow`, `AlcSpout` listeners | done 2026-12-12 | Watchable recordings for a VJ |
| 20 | ✅ v1 **Mac version + NDI** (Kinseam.app for Apple silicon and Intel with its own Java; Syphon output to Resolume, Metal or OpenGL, Flip switch; "Also send NDI" on Mac and Windows; Help > Kinseam Self-Test) | `native/syphonbridge`, `SyphonBridge`, `src-java22/.../NdiFfm`, `AlcNdi`, `AlcSelfTest`, `tools/mac/*`, CI `mac.yml` / `mac-app.yml` | done 2026-12-12 | For the VJ friend on a Mac |
| 21 | ✅ v1 **Frequency Bloom** (flowers along the stroke; outer ring bass/kick, middle mids/snare, inner highs/hat; buds in the quiet, kick ripples down the stroke; gold rims and hearts; Spiral = golden-angle vortex) | `modules-2.0/frequencyBloom` | done 2026-12-18 | Organic family, from Jacob's brush list |
| 22 | ✅ v1 **Harmonic Lattice** (lattice of strings in standing waves; pitch picks the harmonic, brightness without a clear note; kick plucks along, snare across, ripple down the stroke; hat sparkles, bass swells points; Notes colours) | `modules-2.0/harmonicLattice` | done 2026-12-18 | Geometric family, from Jacob's brush list |
| 23 | ✅ v1 **Waveform Calligraphy** (broad nib; the waveform while writing recorded into the edges; note turns the nib; live wave pulses thickness; kick/bass swell; hat droplets; Dry) | `modules-2.0/waveformCalligraphy` | done 2026-12-18 | Fluid family, from Jacob's brush list |

Why this order: 2 → 3 → 6 → 7 each reuse the previous step (signals feed modulation;
modulation's quiet apply is what transitions use; transitions are what drops trigger).
4 and 5 are independent new modules, so they can be pulled forward whenever you want
something new to *play* with.

---

## 6. Decisions (settled 2026-12-11)

Jacob agreed with the recommendations. As built: 1 became the reverse - the slider moves
(brushes read the slider) and the gold tick marks the base; 2 armed; 3 files; 4 `.kset`.
Still unverified with real audio: Bright, Change, modulation and Vector Glitch's drum
triggers need a check on the show PC (iTunes through a Voicemeeter bus).

The original questions:


1. **Modulated sliders visibly move?** Moving sliders show what's happening, but they're
   busy on screen. Alternative: a thin gold "ghost" marker shows the modulated value while
   the knob stays at the base.
2. **Section detection: automatic or armed?** The recommendation is armed (toggle/MIDI),
   at least until it has been tuned at a few shows.
3. **Scene files: per-user Preferences (like presets) or files in a folder (like Songs)?**
   The recommendation is files, so scenes can be shared with other VJs.
4. **Set bundle name:** `.kset`, or something else that isn't `.kinseam`.
