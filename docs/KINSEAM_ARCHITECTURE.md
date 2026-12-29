# Kinseam Architecture (Task 001 audit)

*Audited against `master` @ `2e31b2b` (2026-12-11). Every claim below points at a file.
Anything marked **PROPOSED** does not exist yet; everything else was read in the source.*

Companion document: [KINSEAM_DEVELOPMENT_ROADMAP.md](KINSEAM_DEVELOPMENT_ROADMAP.md).
Day-to-day notes stay in [PROJECT-NOTES.md](PROJECT-NOTES.md).

---

## 1. The short version

Kinseam is much further along than an "audio-reactive drawing app". Several of the systems
that the brainstorm proposed as new already exist in some form:

| Proposed system (brainstorm) | Already in Kinseam | Where |
|---|---|---|
| Audio Intelligence Engine | FFT, 8 EQ bands, 5 detection bands, kick/snare/hat transients, pitch, waveform, BPM, beat clock, OSC tempo | `AlcAudio`, `AlcAudioSpectrum`, `AlcAudioBands`, `AlcAudioClock`, `AlcOscSync` |
| Parameter Modulation Engine | A registry of every brush control by name, driven by MIDI, presets, Songs and MCP | `AlcMidiMap`, `AlcControl.allControls()` |
| Reusable Behavior Engine | 12 per-stroke audio Reactions usable by any brush; Affect modules; canvas Motion; GPU Feedback/Glow/Blur | `AlcReactions`, `AlcModule.affect()`, `AlcMotion`, `AlcGpuFx` |
| Brush Stack System | Create + any number of Affects + Reactions; Auto-draw replays a stroke through a brush | `AlcPlugins`, `AlcAutoDraw` |
| Scene and Transition System | Per-brush presets (incl. affects) on MIDI pads | `AlcPresets` |
| Recording and Project System | Songs (performance recorded as timed actions, `.kinseam`), song editor, `.kcanvas` canvas files, animation-state keeping, PDF/SVG/PNG export | `AlcSongs`, `AlcSongEditor`, `AlcCanvasStore`, `AlcKeep`, `AlcSession` |
| "Future GPU adapter" | OpenGL 3.3 renderer + GPU effects already ship | `AlcGpu`, `AlcGpuFx` |

So the job is mostly **extending and connecting** these, not building six new engines.

---

## 2. Current architecture

```mermaid
flowchart TB
    subgraph Inputs
        PEN[Pen / mouse<br/>JPen pressure]
        MIC[Audio input<br/>javax.sound, mono 16-bit]
        MIDI[MIDI controllers<br/>AlcMidi]
        OSC[OSC UDP<br/>AlcOscSync]
        MCP[Claude via MCP<br/>AlcControl / org.alchemy.mcp]
        SPIN[Spout in<br/>AlcSpoutIn]
    end

    subgraph Audio["Audio (audio thread)"]
        AUD[AlcAudio<br/>level, bass, high, beats, BPM]
        SPEC[AlcAudioSpectrum<br/>FFT, 8 EQ bands, waveform,<br/>kick/snare/hat, pitch]
        BANDS[AlcAudioBands<br/>detection ranges + presets]
        CLOCK[AlcAudioClock<br/>beat grid 1/1..1/16]
    end

    subgraph Control["Control layer (Swing thread)"]
        TB[AlcToolBar + AlcToolBarSubSection<br/>per-brush sliders/toggles/lists]
        MAP[AlcMidiMap<br/>control registry 'Brush/Label']
        PRE[AlcPresets]
        SONGS[AlcSongs<br/>record / play actions]
        HIST[AlcHistory undo]
    end

    subgraph Modules["Modules (JPF plugins)"]
        PLUG["AlcPlugins<br/>creates, affects arrays<br/>ONE currentCreate"]
        CREATE[Create modules x34<br/>e.g. PulseDots, StormClouds]
        AFFECT[Affect modules x14<br/>e.g. LivingPulse, Mirror]
        MUSIC[AlcMusic<br/>per-brush Music/React]
    end

    subgraph Frame["AlcFrameClock tick (Swing thread, invokeAndWait)"]
        T1["Step 1: AlcClockTimer steps<br/>brush animation"]
        T1b["Step 1b: AlcReactions.frame"]
        T2["Step 2: AlcCanvas.frameTick<br/>render"]
        T3["Step 3: AlcSpout.clockTick"]
    end

    subgraph Render
        CANVAS[AlcCanvas<br/>shapes / createShapes / affectShapes]
        CACHE[Base layer + run-layer cache<br/>AlcShape.changes]
        PAR[AlcParallel<br/>multi-core Java2D]
        GPU[AlcGpu OpenGL thread<br/>+ AlcGpuFx]
        GUARD[AlcPerfGuard<br/>live resolution]
    end

    subgraph Out[Outputs]
        SPOUT[AlcSpout -> Resolume/TD/OBS]
        EXP[AlcSession PDF iText / SVG Batik<br/>AlcCanvas.saveBitmap PNG]
        STORE[AlcCanvasStore .kcanvas<br/>AlcKeep anim state]
    end

    PEN --> CANVAS --> PLUG
    MIC --> AUD --> SPEC
    BANDS --> SPEC
    AUD --> CLOCK
    OSC --> CLOCK
    MIDI --> MAP --> TB
    MCP --> MAP
    PRE --> TB
    SONGS --> TB
    TB --> CREATE
    PLUG --> CREATE & AFFECT
    AUD --> MUSIC --> CREATE
    AUD --> T1b
    T1 --> T1b --> T2 --> T3
    CREATE --> CANVAS
    AFFECT --> CANVAS
    T2 --> CANVAS --> CACHE --> PAR & GPU
    GUARD --> T2
    SPIN --> CANVAS
    T3 --> SPOUT
    CANVAS --> EXP & STORE
```

---

## 3. Audit by area

### 3.1 Module architecture and brush lifecycle

- **Loading:** `AlcPlugins` uses the Java Plugin Framework (`lib/jpf`). Each module is a zip
  with a `plugin.xml` declaring extension point `Create` or `Affect`, a class, name,
  description and icon (example: `modules-2.0/pulseDots/plugin.xml`). There are 34 Create
  and 14 Affect modules across `modules/` (original Alchemy) and `modules-2.0/` (Kinseam).
- **Base class:** `AlcModule` (`src/org/alchemy/core/AlcModule.java`). Shared **static**
  fields: `canvas`, `toolBar`, `math`, `colorSelector`, `window`, `bundle`, and
  `audio = AlcAudio.get()`.
- **Lifecycle hooks** (all on the Swing thread):
  `setup()` (first select, once) → `reselect()` → `deselect()`; `cleared()`; `commited()`;
  `affect()` (Affects only, called before redraw from `AlcCanvas.applyAffects()`);
  `requiredStyle()`; mouse and key handlers.
- **Selection:** `AlcPlugins.currentCreate` is a **single int**: one Create brush gets pen
  events at a time. `currentAffects` is a `boolean[]`, so any number of Affects run together.
  `setCurrentCreate()` notifies `AlcHistory`, the toolbar and `AlcSongs`.
- **Live brushes keep animating after deselect.** A typical Kinseam brush (`PulseDots`)
  makes an `AlcClockTimer` in `setup()` and registers with `AlcLive` for Freeze. Its strokes
  keep moving after you pick another brush, so the canvas already mixes many brushes' live
  strokes, just not on the *same* stroke.
- **Stroke ownership:** `AlcShape.brush` (transient String) records which brush drew a
  stroke (`AlcReactions.frame()` fills it in).
- **Preview sandbox:** `AlcPreviewSandbox` runs a *second copy* of a brush on a private
  canvas by temporarily swapping `AlcModule`'s static fields. This is the only existing
  mechanism that runs a brush in isolation. Relevant to Brush Stacks (section 5).

### 3.2 Shared audio engine

- `AlcAudio` (singleton) captures **mono** 16-bit (`new AudioFormat(RATE, 16, 1, ...)`), on
  its own thread. It exposes `getLevel/getRawLevel/getBass/getHigh`, `getBeatCount`,
  `msSinceBeat`, `getBpm`, `getSpectrum`, `getBand(0..7)` (Sub, Bass, Low mid, Mid,
  Upper mid, Presence, Brilliance, Air), `getRange(lo,hi)`, `getWaveform`,
  `getKick/Snare/HatCount`, `msSinceSnare/Hat`, `getPitch/Confidence/Normalized`.
- **Continuous vs events is already separated:** continuous getters on one side;
  `BeatListener` / `TransientListener` on the other.
  ⚠ Listeners fire **on the audio thread** (`AlcAudio.java` ~line 594). In practice the
  Kinseam brushes *poll* counters (`getKickCount()` etc.) from their frame timers; none in
  `modules-2.0` call `addBeatListener`.
- `AlcAudioSpectrum`: FFT, EQ bands, waveform, transients, pitch.
- `AlcAudioBands`: Bass/Kick/Snare/Hat/Highs ranges, sensitivity and gap, genre presets.
- `AlcAudioClock`: beat grid that follows detected / tapped / locked / OSC BPM, divisions
  1/1–1/16, nudged onto kicks. `AlcOscSync` takes Resolume's tempo and resync over UDP.
- **How audio reaches brushes:** directly (`audio.getX()` via the static field), through
  `AlcMusic` (per-brush Music on/off, React, Listen, Swell, Ripple, Timing; `dance()` moves
  a path), through `AlcReactions`, and `AlcAudioMap` marks a brush's own audio controls
  for the Audio panel.
- `AlcMusic.LISTEN = {Beat, Level, Bass, Kick, Snare, Hat, Highs}`; code compares
  **hard-coded indexes** (`listen == 4` means snare), and `AlcReactions` stores band indexes
  in preferences.
- **Not present (verified):** spectral centroid, spectral flux, stereo, long-term energy
  trend / song-section detection.

### 3.3 MIDI input and MIDI Learn

- `AlcMidi` opens every device once and calls listeners **on the MIDI thread**. Ids are notes
  0–127 and CCs offset by `AlcMidi.CC`.
- `AlcMidiMap` is the **control registry**: `AlcToolBarSubSection` calls
  `register(module, component)` for every control. Keys are `"<Brush name>/<label>"`.
  Bindings are kept in Preferences (`org/alchemy/midimap`, `.../midimap-source`). `handle()`
  maps 0–127 onto `AlcSubSlider.setValue()`, flips toggles or clicks buttons. Keys with
  prefix `preset:` load presets (`AlcPresets.MIDI_PREFIX`).
- `AlcMidiPanel` lists every mapping. `AlcFreezeLearn` maps Freeze. GPU-effect, Songs and
  toolbar controls are learnable too.
- `AlcControl.allControls()` (MCP) = MIDI registry + list controls from the sections.
  A brush's controls exist only after it is loaded (`AlcControl.ensureLoaded`).

### 3.4 Rendering pipeline

- `AlcFrameClock` is the single clock: its thread calls `SwingUtilities.invokeAndWait(tick)`
  at the Max FPS. Each tick runs: (1) `AlcClockTimer`s, the brush animation;
  (1b) `AlcReactions.frame()`; (2) `AlcCanvas.frameTick()`, the render; (3)
  `AlcSpout.clockTick()`. It sleeps when nothing moves. `-Dkinseam.noFrameClock=true`
  restores the old separate timers.
- `AlcCanvas` holds `shapes`, `createShapes`, `affectShapes` and `guideShapes`
  (`ArrayList<AlcShape>`). Settled strokes are cached in a **base image** plus up to 6
  cropped **run layers**. A stroke counts as settled after 12 frames without its
  `AlcShape.changes` counter moving.
- **Rule:** anything that edits a path in place must call `AlcShape.touch()` (bumps
  `changes`), or the caches show a stale stroke (see PROJECT-NOTES).
- CPU path: Java2D, split into horizontal strips across cores by `AlcParallel`.
  `AlcDotSprites` stamps pre-drawn dot sprites for dot-heavy brushes.
- GPU path: `AlcGpu`, OpenGL 3.3 via LWJGL on its own thread (stencil-then-cover fills,
  MSAA). It caches stable shapes and falls back to the CPU per frame for anything it can't
  draw. `AlcGpuFx` adds Feedback, Glow and Blur driven by the music; it needs
  "Draw with: Graphics card".
- `AlcPerfGuard`: Laptop/Standard/Beast modes; lowers the live resolution when frames run
  long. `AlcFrameLog` writes `kinseam-perf.txt`; `AlcBrushCost` measures each brush;
  `AlcStatus` shows tempo, FPS and memory.

### 3.5 SVG and other export

- **SVG:** `AlcSession.saveSVG()` uses Batik's `SVGGraphics2D` to paint
  `Alchemy.canvas.vectorCanvas`, a **static snapshot** of the paths.
- **PDF:** `AlcSession.saveSinglePdf()` / `savePage()` (iText), plus the original Alchemy
  session mode that auto-saves PDF pages.
- **PNG/bitmap:** `AlcCanvas.saveBitmap()` / `renderCanvas()`, sized by `AlcExportDialog`.
- **Not representable in SVG:** GPU effects, live animation, texture paints, and anything
  only drawn in the frame. *No video export exists in the source* (none found); the current
  route is Spout → Resolume/OBS recording.

### 3.6 Motion, Auto, Freeze, Layers, caching, saving

- `AlcMotion`: turns, zooms and drifts the whole canvas; the movement accumulates; music
  speeds it up and kicks push it. It leaves alone any stroke a live brush has just changed.
- `AlcAutoDraw`: replays your last stroke every N kicks through the **current brush** by
  dispatching synthetic `MouseEvent`s to the canvas, varied each time.
- `AlcLive`: Freeze bakes live strokes into permanent shapes (Enter, toolbar or MIDI).
- `AlcLayerLimit`: keeps only the newest N strokes (35–1000); live brushes notice when
  their stroke is removed.
- `AlcCanvasStore`: `.kcanvas` save/load, auto-saved to `canvas-last.kcanvas`.
  `AlcKeep` saves a brush's animation state by reflection over its fields.
- `AlcHistory`: one undo list (strokes, colours, brush, affects, every hand-changed
  setting; changes within 1.2 s merge into one step).

### 3.7 Spout and native integration

- `AlcSpout` publishes the "Kinseam" sender each frame from frame-clock step 3, using
  `SpoutBridge` (`src/org/alchemy/spout`) and `lib/spoutbridge.dll`. It sends the output
  render (`AlcCanvas.paintForOutput`), never toolbars or guides, with transparent-background
  and fixed-size options. Unchanged frames are not resent.
- `AlcSpoutIn` receives a sender on its own thread and shows it behind the canvas
  (double-buffered).
- Other natives: JPen (`lib/jpen`), LWJGL (`lib/lwjgl`). Spout is Windows-only.

### 3.8 Brush parameter and UI systems

- Controls: `AlcSubSlider`, `AlcSubToggleButton`, `AlcSubComboBox`, `AlcSubButton`, grouped
  per module in an `AlcToolBarSubSection`, shown in the Brushes panel (`AlcBrushPanel`).
  The Audio panel is `AlcAudioDock`. Floating pucks live in `AlcPuck`.
- **Brushes build their own controls in code.** There is no declarative parameter schema,
  but the registry in `AlcMidiMap` gives every control a stable key and a min/max/value.
- **Side effects of `AlcSubSlider.setValue()`** (`AlcSubSlider.java` ~line 132): it fires
  the change listeners, so the brush updates. `AlcToolBarSubSection.watchForSongs()` then
  **records a `K` action into a Song** if recording, and calls
  `AlcPreviewSandbox.settingsChanged()`. `AlcHistory` records only *hand* drags
  (on mouse release).
- `AlcPresets` saves slider and toggle values per brush (not lists) under
  Preferences `org/alchemy/presets`, reading each slider's *current* value.

### 3.9 Threading and performance

| Thread | Work |
|---|---|
| Swing EDT | Everything per frame (via `invokeAndWait`): brush steps, reactions, render orchestration, Spout send, UI, pen events |
| Frame clock | Pacing only (`AlcFrameClock`) |
| Audio | Capture + analysis (`AlcAudio`, `AlcAudioSpectrum`), beat/transient listeners |
| MIDI | `AlcMidi` callbacks → `AlcMidiMap` |
| GPU | All OpenGL (`AlcGpu`); callers wait for the frame |
| Parallel pool | `AlcParallel` strip rendering |
| Others | OSC (`AlcOscSync`), Spout in, MCP server (`AlcControl`), canvas autosave, updater, `AlcFrameLog` |

The EDT is the bottleneck: a slow brush step delays the whole frame (that's by design, to
avoid frame pile-ups). The first live show (2026-12-05) had "a few FPS dips"
(PROJECT-NOTES). The plan there is to profile first, then try generational ZGC, then move
hot maths to native code. A rewrite was rejected.

---

## 4. Reusable classes and interfaces (for the roadmap)

| Reuse | For |
|---|---|
| `AlcMidiMap` registry + `apply()` | Modulation targets, Scenes (every control already has a key) |
| `AlcControl.allControls()` / `ensureLoaded()` | Scene capture/recall across brushes, including list controls |
| `AlcAudio`, `AlcAudioSpectrum`, `AlcAudioClock` | New signals; bar-synced timing for transitions |
| `AlcMusic.LISTEN`, `AlcReactions` band menus | Where new audio sources appear to users |
| `AlcReactions` (12 behaviors, per stroke, keep/follow) | Behavior Engine v1 |
| `AlcModule.affect()` + `canvas.affectShapes` | New global behaviors (vector glitch, travel) as Affect modules, no core change |
| `AlcFrameClock` tick | Place for a modulation step (new step "0" or "1a") |
| `AlcAutoDraw.dispatch()` / `AlcSongs.feedExternal` | Replaying one stroke through more brushes (Brush Stack v1) |
| `AlcPreviewSandbox` static-field swap | Running a brush in isolation (Brush Stack v2, experimental) |
| `AlcPresets` + `preset:` MIDI prefix | Model for Scene storage and pad triggering |
| `AlcSongs`, `AlcSongEditor` | Recording; replaying scene and modulation changes |
| `AlcLayerLimit` | "Stroke budget" minimal mode |
| `AlcShape.touch()`, `AlcShape.brush` | Any new path-moving behavior; per-brush targeting |
| `AlcBrushCost`, `AlcFrameLog`, `AlcPerf` | Performance budget for every new feature |
| `AlcNoise`, `AlcVoronoi`, `AlcStamps`, `AlcDotSprites` | Building blocks for new brushes |

---

## 5. Limitations and risks

1. **One Create brush per stroke.** `AlcPlugins.currentCreate` is a single index, and
   modules share **static** `canvas`/`toolBar` fields and the canvas's `createShapes`
   list. Two Create brushes cannot both receive the same pen events at once without
   isolation.
2. **Programmatic slider changes have side effects.** Driving `AlcSubSlider.setValue()`
   every frame (modulation, transitions) would record a Song action every frame, refresh
   the preview every frame, and overwrite the user's "home" value. Presets would then save
   the *modulated* value.
3. **Index-based preferences.** `AlcMusic.LISTEN` and `AlcReactions.NAMES` indexes are
   stored as ints and compared by number (`listen == 4`). New sources or reactions must be
   **appended, never inserted or reordered**.
4. **Audio-thread listeners.** Beat and transient listeners fire off the EDT. New consumers
   should poll counters or hop to the EDT.
5. **Cache correctness.** Any behavior that moves paths without `AlcShape.touch()` shows
   stale strokes on both renderers.
6. **EDT frame budget.** Every new per-frame system (modulation, scenes, behaviors) shares
   the EDT with all brushes. Each needs a no-op fast path when unused, the way
   `AlcReactions` has `anyOn`.
7. **Non-deterministic randomness.** 20 module folders use unseeded `new Random()` /
   `Math.random()`. Songs replays *actions*, not pixels, so playback is a re-performance.
   Exact replay would need per-brush seeding.
8. **Name collision.** `.kinseam` is already the **Songs** file format. A future project
   format must use another name.
9. **SVG export is a snapshot** of vector paths only (GPU effects, sprites-only visuals and
   textures are lost or flattened).
10. **Mono audio.** Stereo analysis would mean reworking capture. Low value for DJ input.
11. **Source encoding.** Java sources are ISO-8859-1 and must stay ASCII (PROJECT-NOTES).
12. **No automated tests.** There are none in the repo. The headless harness runs at about
    9 FPS on software GL, so performance and Spout can only be judged on the show PC.
13. **Controls exist only after a brush loads.** Scenes that touch unloaded brushes must use
    the `ensureLoaded` pattern.
