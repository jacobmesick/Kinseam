# Kinseam modules

New brushes for Kinseam. Build one with:

    ./build-module.sh modules-2.0/<name> <output-folder>

| Module | Type | What it does |
|---|---|---|
| line | Create | A plain line that follows the pen, as thick as the line weight; the brush Kinseam starts with |
| midiBrush | Create | Size, jitter, hue, opacity and radial symmetry on MIDI knobs/faders (MIDI learn) |
| flowField | Create | Particles trace a drifting noise field |
| gradientTrail | Create | Strokes age along a two-colour gradient; oldest fade out; optional live/BPM ageing |
| oscilloscopeRibbon | Create | The live waveform rides along your stroke (Sync like a scope trigger); Ribbon fill; Feedback leaves drifting, fading echoes; baked by Freeze |
| pulseDots | Create | Dotted strokes whose dots march, jump and swell with the music (uses the shared audio engine) |
| kintsugi | Create | Cracks mended with gold: jagged tapered seams with branches and a shadow; Grow (jumps on kick/snare), Shine with the hats; baked by Freeze |
| lightPainting | Create | A long-exposure light trail: white-hot core in soft coloured halos; hats throw steel-wool sparks, kicks strobe it into dashes, bass blooms, Change flickers; breathes in silence |
| lightning | Create | Forking lightning strikes along your stroke (or down from the top on a click) on kick/snare/hat; Chaos, Forks, Fade, Flicker re-strikes, Hold, Electric colours + Halo; baked by Freeze |
| voronoiShatter | Create | Draw a loop: it becomes Voronoi shards that burst outward on kicks and spring back (or Scatter); Cells, Focus, Gap, Spin, Outline; baked by Freeze |
| voronoiWeave | Create | A living Voronoi cell mesh along your stroke that wobbles with the music and jolts on kicks; Web or filled cells, Nuclei; baked by Freeze |
| inkBleed | Create | Watercolour / ink washes from many faint layers that bleed outward with the bass and pulse on kicks, then dry; Ink (capillary), Edge rim |
| harmonicSmoke | Create | A smoke vent (line or click): puffs pour out with the level, burst on kicks, curl through Perlin turbulence; Harmonic colours follow pitch |
| perlinFlow | Create | Streamlines through drifting Perlin currents; Drift with the music, kicks swing the field, bass lengthens lines |
| harmonicStipple | Create | Stippled shading that builds with the music: bass big dots, mids medium, hats fine grain that twinkles |
| chromaticAberration | Affect | Strokes from any brush split into two coloured ghosts with the level and snares; colours follow pitch (or red/cyan) |
| frost | Create | Ice crystals grow out of the stroke on a six-fold lattice (a tap grows a snowflake); bass and Change grow it in spurts, hats and kicks glint on the tips; keeps forming slowly in silence |
| frequencyComb | Create | A live spectrum analyser bent along your stroke (bass to treble); Teeth or filled Skyline, Mirror, Tilt; baked by Freeze |
| mirror | Affect | Original Mirror (Horizontal, Vertical, both = four-way) plus Kaleidoscope: 2-12 segments around the centre, Reflect inside each; Move sets the centre |
| livingPulse | Affect | Every stroke drawn while it is on (any brush) breathes with the music: Swell, Kick, Wobble, Flicker, Stagger; baked by Freeze |
| moire | Create | A band of fine lines with a second set on top, turned (Lines), offset (Rings) or stretched (Follow); interference waves sweep with Drift, bass, kick and Change |
| silkRibbon | Create | A band of swaying strands with colour flowing down each one; Phase lets them drift apart, Weave gives each its own colour; colours from Spectrum, your two colours or a Colour Palette palette; kick surges, bass breathes, Change stirs, hats sparkle; slows to a drift in silence |
| tessellation | Create | A band of tiles along the stroke (Triangles, Squares, Hexagons, Diamonds); kicks send a wave that turns tiles over like cards, bass swells them, hats flash, colours flow through Spectrum, your two colours or a palette; ripples gently in silence |
| roots | Create | Roots grow down from the stroke, wander and branch; a kick sends glowing sap down every root, the bass grows them in spurts, Change brightens the sap; slow growth and a sap heartbeat in silence |
| topography | Create | Contour lines around the stroke's ridge; overlapping strokes merge into one range with no seams, other strokes lift the land; bass swells, kick pushes rings out, Flow rolls rings downhill, Change roughens |
| mycelium | Create | Hyphae grow from the stroke, fork and seek nearby strokes (any brush), joining them into one network; bass spurts, Change forks, hat spores, kick pulse |
| vectorGlitch | Affect | Strokes drawn while it is on (any brush) glitch on a hit: Tear (vertical rips), Slice (sheared bands), Crunch (snapped to a pixel grid), Stutter (jumps), Mix; triggered by snare, kick, hat, Change or the clock; stacks with live brushes like Circuit Trace |
| travel | Affect | A light runs along every stroke drawn while it is on (any brush) on kick, snare, hat, beat, 1/8 or bar; Forward/Back/Both, White/stroke/second colour, Amount, Speed, Tail, Size |
| hush | Affect | When the music thins (quiet parts, breakdowns or both) every stroke greys and dims, and comes back with the music; Grey, Dim, Ease, When |
| strokeBudget | Affect | Keeps the last N gestures (1-60); older ones dissolve over Dissolve ms, at once, on the beat or on the bar |
| transientStamp | Create | Stamps shapes from the `shapes` folder (PDF paths, whole SVG files) on kick / snare / hat; Walk steps along the last stroke with the pen up; Fade for live use |
| inchworm | Create | Evenly spaced copies of your line or shape (parallel lines / rings) roll out from its edge on the beat and pull back like an inchworm; Out/In/Both, Roll/Inchworm/Breathe, Hits or clock 1/1-1/16, Reach, Stagger, Level, Rest (up to 12 copies per side); Colours Solid / Steps / Along (two-colour gradient across every line and shape, Angle) / Both; fills roll out and contract back; baked by Freeze |

## Live -> Bake (Freeze)

Brushes with moving strokes register with `org.alchemy.core.AlcLive`. Press
**Freeze** in the toolbar, the **Enter** key, or a MIDI button learned by
right-clicking Freeze, and every live stroke is baked in place as an ordinary
shape. New strokes start live again.

## Shared helpers for brushes

- `audio` (AlcAudio) - level, bass, 8 bands, spectrum, waveform, kick/snare/hat
  counts and listeners, pitch
- `AlcMidi` - one shared MIDI input (notes and CCs, learn)
- `AlcStamps.get()` - unit-size stamp outlines from the `shapes` folder
- `AlcSvg.read(file)` - outlines from an SVG file
- `AlcVoronoi.cells(...)` - fast Voronoi cells (a few hundred per frame), inset, to path
- `AlcNoise` - Perlin noise and fractal noise
- `AlcSubControls` - one-line sliders and toggles for the sub-toolbar
- `AlcStrokeRecorder` - stroke recording with a guide line, resampling, canvas helpers
- `textures` folder - background images listed in View > Textures
