![Kinseam](docs/logo/kinseam-banner.png)

# Kinseam

*A live drawing instrument, mended from Alchemy.*

Kinseam is a continuation of **Alchemy**, the experimental open drawing project created by
**Karl D.D. Willis** and **Jacob Hina** ([al.chemy.org](http://al.chemy.org),
[original repository](https://github.com/karldd/Alchemy)). The original project is no longer
maintained; Kinseam picks it up with a focus on **live visuals and performance**: music-reactive
brushes, MIDI control and Spout output to Resolume and friends. It is not an official release
from the original authors.

**The name:** in *kintsugi*, broken pottery is mended with gold, so the repairs become the most
beautiful part. Alchemy chased gold too. Kinseam is an old instrument rebuilt plank by plank,
its new seams left showing in gold. The logo is a K picked out in gold from the seams of a
crackle-glazed celadon tile ([logo files](docs/logo)). (Earlier builds of this fork were called "Alchemy 2.0".)

## Install (Windows)

Download **Kinseam-Setup-*version*.exe** from the [Releases page](https://github.com/jacobmesick/Kinseam/releases)
and run it. It includes Java and everything else Kinseam needs. Step-by-step instructions,
updating, uninstalling and troubleshooting are in [INSTALL.md](INSTALL.md).

## Install (Mac)

Download **Kinseam-*version*-mac-apple-silicon** (M1 and later) or **-mac-intel** (a `.dmg`, or a
`.zip` with the same app inside) from the [Releases page](https://github.com/jacobmesick/Kinseam/releases),
open it and drag **Kinseam** onto Applications. It includes Java. It sends to Resolume over **Syphon**. Needs macOS 12 or newer.
First-open steps are in [INSTALL.md](INSTALL.md#installing-kinseam-on-a-mac).

## New to Kinseam?

Read **[the Kinseam Manual](docs/MANUAL.md)**: from your first stroke to a full show, with pictures. Also as a [printable PDF](docs/Kinseam-Manual.pdf), [every brush in pictures](docs/BRUSHES.md), and [every node of the Brush Lab](docs/NODES.md) with a first brush to make.
Or try the little [web demo](https://jacobmesick.github.io/Kinseam/) in a browser first (seven brushes, your microphone as the music; source in [web/](web/)).

## Claude can use Kinseam (MCP)

Kinseam has a built-in MCP server. With it, Claude can pick brushes, draw, change any setting, run
the effects, Spout and songs, read the music, and look at the result. Only programs on this
computer can connect. The installer sets it up for Claude Desktop. See [MCP.md](MCP.md).

## What Kinseam adds to Alchemy

- **Spout output** built in: the toolbar's *Spout* button sends the canvas live (as the source "Kinseam") to Resolume,
  TouchDesigner, OBS (Spout plugin) and other Spout apps on Windows. Right-click for options:
  transparent background, premultiplied alpha, fixed 1920x1080 and frame rate. Toolbars, guides
  and the recording indicator are never sent.
- **Shared audio engine** (*Audio* button): one input for every brush (e.g. a Voicemeeter bus
  carrying the DJ mix) with live meters, beat detection, sensitivity, beat gap, gain/auto-gain,
  bass range, smoothing and a BPM estimate. Modules read it through the `audio` field.
  Besides the bands and drums, brushes and Reactions can listen to **Bright** (how bright
  the sound is: dark and muffled to crisp and airy) and **Change** (how fast the sound is
  changing: held notes to busy, glitchy passages).
- **New brushes** in [`modules-2.0/`](modules-2.0):
  - **Pulse Dots**: dotted strokes whose dots march, jump on beats and swell with the bass
  - **Gradient Trail**: strokes age along a two-colour gradient and fade away, optionally in time with the BPM
  - **MIDI Brush**: brush size, jitter, hue, opacity and radial symmetry on MIDI knobs and faders (with MIDI learn)
  - **Flow Field**: particles trace a drifting noise field
  - **Christmas Lights**: a string of C9-style bulbs along the stroke that blinks to the beat - Classic
    (red, green, orange, blue, yellow), Warm White, Cool White or White & Gold; patterns Steady, Alternate,
    Chase, Sequence, Random, Strobe and Pulse, with Speed in steps per beat
  - **Storm Clouds**: billowing storm clouds traced along the stroke, lit from inside by lightning on
    kicks and snares with a real double flicker; now and then a forked bolt drops from a cloud's belly; cumulus shapes
    with near and far billows, sunlit tops and grey bases that slowly roll and breathe (Puffy, Rough, Depth, Boil)
  - **Smoke Drift**: charcoal strokes that turn to smoke - the wisps fray, curl apart on a turning
    breeze, rise and fade; kicks send a gust through them
  - **Particle Burst**: strokes made of particles that explode on every kick and pull back together
    (or burst once and scatter away)
  - **Glitter**: twinkling trails of four-point stars and specks that flash with the hi-hats
  - **Inchworm**: evenly spaced copies of your line (parallel lines) or shape (rings around it) that roll out from
    its edge on the beat and pull back, stretching and bunching like an inchworm; Out, In or Both sides; Roll, Inchworm
    or Breathe motion on kicks or the tempo clock (1/1 to 1/16); solid fills roll out in fainter layers and contract back;
    up to 12 copies per side; Colours: Solid, Steps, Along (each line and shape blends your two colours) or Both
  - **Circuit Trace**: loose drawing becomes straight horizontal, vertical and 45° runs with crisp corners,
    like circuit boards and subway maps; pressure sets thickness, parallel "bus" lines, end pads, an optional grid,
    random 45° doglegs and tiny part-like rectangles, and traces that pulse with the bass and shake on the beat
  - **Mycelium**: strokes grow fine hyphae that wander, fork and seek the other strokes nearby, joining them
    with a node, so separate strokes knit into one network; bass makes growth spurts, busy music forks more,
    hats release spores and a kick sends a pulse out along the network (Growth, Branching, Seek, Spread, Width,
    Spores, Pulse)
  - **Topography**: the stroke becomes a ridge on a contour map, with a heavier index line every fifth line;
    strokes that overlap join into one mountain range, other brushes' strokes lift the land they cross, and a
    tap makes a summit. The bass swells the hills, a kick pushes the rings out a step, Flow lets new rings rise
    at the ridge and roll downhill, and busy music roughens the ground. Where strokes of different colours
    meet, the lines fade from one colour to the other (Blend sets how wide; 0 is a hard switch) (Lines,
    Spread, Rise, Flow, Pulse, Rough, Terrain, Detail, Width, Blend)
  - **Moire**: the stroke is a band of fine lines with a second, nearly identical set laid on top; where they
    cross, big interference waves appear, and a tiny move of the top set sweeps them through the band, so even
    quiet music moves it a lot. Patterns: Lines, Rings (offset ring sets: the classic fringes) and Follow (lines
    that trace the stroke, with beat bands rolling outward). The bass turns or shifts the top set, a kick snaps
    its scale, busy music makes it shimmer and Drift moves it on its own (Pattern, Size, Spacing, Angle, Drift,
    Bass, Kick, Shimmer, Weight)
  - **Silk Ribbon**: the stroke becomes a band of fine strands that sway like silk, with colour flowing down
    every strand. Phase lets the strands drift apart and cross; Weave gives each strand its own colour, like
    woven threads. Colours come from Spectrum, Your two colours, or any palette in the Colour Palette window.
    A kick surges the flow and swells the band, the bass makes it breathe, busy music stirs the phase and hats
    make a few strands flare. When the music stops it slows to a gentle drift and stays where it is (Colours,
    Strands, Width, Phase, Weave, Flow, Kick, Bass, Sparkle)
  - **Tessellation**: the stroke lays down a band of tiles - Triangles, Squares, Hexagons, Diamonds (each
    hexagon split in three, like tumbling blocks), Bricks, Basketweave, Herringbone, Octagons & Squares,
    Hexagons & Triangles, Squares & Triangles, Cairo pentagons or Kites; in the mixed ones each kind of shape
    takes its own colour. Tiles near the band's edge are smaller, so the edge is soft. With **Grid** on (the
    default) every stroke uses one grid fixed to the canvas, so strokes with the same Tiles, Size and Angle land
    in the same places and fill in each other's empty cells into one mosaic.
    A kick sends a wave along the stroke that turns the tiles over like cards to show their other colour, the
    bass swells them into the gaps, hats make a few flash and the colours flow along through your palette. In
    silence it slows to a gentle ripple (Colours, Tiles, Grid, Size, Width, Angle, Gap, Mix, Flow, Flip, Swell, Sparkle)
  - **Frequency Bloom**: the stroke plants flowers. Each ring of petals listens to its own part of the
    music - the outer ring to the bass and kicks, the middle to the mids and snares, the inner to the highs
    and hats - so the flowers close to buds in the quiet and throw wide open on a drop, a kick rippling down
    the stroke from flower to flower. Gold rims and a gold heart give a kintsugi look; Spiral moves the
    petals onto a sunflower's golden spiral, the inner rings turning faster like a vortex (Colours, Size,
    Spacing, Petals, Rings, Open, React, Spin, Spiral, Gold)
  - **Vine**: a vine grows along the stroke, from where you started to where you lifted the pen. Leaves
    unfurl as it passes and tendrils curl; buds open into flowers as the music builds and wide on the drop.
    On a drop, petals (and with a high Shed, some leaves) come off and drift down, then grow back. In a
    breakdown it droops a little; in silence it wilts, leaves hanging and turning brown, and comes back to
    life with the music (Colours, Size, Leaves, Flowers, Grow, Shed, Wilt)
  - **Brush Lab**: draws with a brush you make yourself in the Brush Lab window (**Brushes > Brush
    Lab...**, the toolbar's **Brush Lab** button or the brush's **Edit...**). Each saved brush becomes
    a brush of its own in the list; **Edit...** on any other brush opens its settings with music wires
    and Save as preset (presets keep the wires). A Lab brush is up to four layers of vector marks along the stroke
    (a ribbon, 1-8 lines, dots, or stamps of any shape, including SVGs from the shapes folder), a path
    that can be smoothed, shaken, waved and tapered, and colour rules. Any setting can have up to four **wires**
    from the pen (pressure, speed, tilt, along the stroke), the music (bass, kick, hats, the tempo waves,
    build, drop, breakdown...), time or chance. **Ink** wires are decided as you draw; **Live** wires
    keep moving the stroke with the music. Lab brushes are small text files in the `Brushes` folder, easy
    to share. Seven come built in: Ribbon, Neon Lines, Dot Trail, Confetti, Ink Brush, Garland, and
    **Swath** - a band of bars drawn by the music as you draw, small and in your first colour where it is
    quiet, big and in your second colour where it is loud (the **Tint** colour rule). Five more paint wide
    and stay still once drawn: **Straw** (long thin bars in random colours), **Shoal** (ovals that spread
    wider as the stroke goes on), **Crepe** (a stepped band of squares, colour along the stroke), **Wet Ink**
    (ragged-edged blobs with a faint halo; pressure sets size) and **Broad Fill** (a plain wide band). A
    **shape** layer fills the stroke's own outline solid, like the Shapes brush, with a **Style** (fill,
    outline, both, or sketch: the outline while you draw, filled when you lift the pen); **Solid Shape** and
    **Charcoal Shape** come built in. Any layer can be painted through a **Texture**: a small greyscale grain
    (paper, canvas, charcoal, bristle, sponge, speckle, Texture Fill's pictures, or your own with **Add
    texture...**) tinted with the layer's colour and pinned to the canvas, with **Grain size** and
    **Strength**; **Grain X** and **Grain Y** slide the texture inside the layer while it stays put (wire
    them Live and the grain drifts). SVG and PDF keep the vector outline and fill it with the grain picture. A recipe can save
    its own **Fill** (off, loop or tap; otherwise the toolbar's is used); the toolbar's Fill then shows it,
    locked. **Move X** and **Move Y** shift a layer away from the stroke (a drop shadow, an offset outline);
    wire them Live (say Wave 1 bar, -1 .. 1) and the layer sways or bounces with the music.
    **Kick random**, **Beat random**, **Snare random**, **Hat random** and **Bar random** give every mark a
    new random amount on each hit: wire Hue, Size or Grain X to Kick random, Live, for a new look every kick. Each
    layer can run through a **Gradient** (Primary + Secondary, **Two colours** of its own picked
    with the colour picker, or a palette from the Colour Palette window;
    colour rule **random** picks a place on it for every mark); **Gradient start** holds the first colour, then blends (wireable), and **Colour alternate 1 / 2**
    draw a layer solid in its own two colours, and **Follow shape** fills a shape with rings that follow its outline into the middle, and marks can be **Stretched** into bars
    or ovals and given a **Rough** edge; Scatter reaches 300 px. **Fill** turns any Lab brush into a fill:
    **Loop** fills the inside of the loop you draw when you lift the pen (an open line closes straight;
    **Outline** also draws the recipe along the edge), **Tap** fills the area enclosed by lines already on
    the canvas, drawn with any brush (**Gap**: openings up to about twice this wide still count as
    closed; a tap in open space or on a line does nothing). Ribbons paint the area itself, with a
    gradient across it for the along and across colour rules; lines, dots and stamps are laid in rows
    (**Rows** apart, at the **Fill angle**) and trimmed exactly at the edge. Fills are vector shapes and
    one Undo step. **Steps** (6-32) sets how many colour steps gradients get. **Pins** put up to 8 of a
    brush's settings on the toolbar and at the top of the Properties panel, the **Dashboard** (they change the next strokes), and **variations** keep named versions
    of one brush (an *Up tempo* and a *Smooth jazz*) that you switch from the toolbar, the brush list, a
    MIDI pad, a Scene or a Song; **Hold** (Shift+H) keeps the brush while Scenes and Songs play, and a
    brush change never cuts a stroke (Recipe, Variation, Size, Reaction, Pin 1-8, Fill, Fill angle, Rows,
    Gap, Outline, Steps)
  - **Harmonic Lattice**: the stroke lays down a lattice of points (Triangles or Squares) joined by
    strings, and every string vibrates in a standing wave pinned at its ends. The note being played picks
    the harmonic - a low note bows each string once, a high note makes several humps (with no clear note
    the brightness of the sound stands in). A kick plucks the strings along the grid and a snare the
    cross strings, each pluck rippling down the stroke; hats make points sparkle and the bass swells them.
    The Notes colours tint it with the colour of the note. In silence the strings hum slowly (Colours,
    Grid, Size, Width, Thickness, Harmonics, React, Pluck, Hum, Points)
  - **Waveform Calligraphy**: a broad-nib pen - thick across the nib, a hairline along it. The music
    playing while you write is recorded into the ink's two edges, so every stroke keeps the texture of its
    moment. While the ink is wet the note turns the nib (moving the thick and thin parts; brightness
    stands in with no clear note), the live waveform pulses the thickness, kicks and the bass swell it and
    hats flick droplets off it in your second colour; in silence the nib sways a little. Dry lets the
    ink dry still after a few seconds (Width, Angle, Hairline, Ink, Wave, Swell, Tilt, Splash, Dry)
  - **Light Painting**: a long-exposure photo of a moving light. The stroke becomes a glowing trail - a thin,
    nearly white core inside soft coloured halos - whose colour drifts along it. Hats throw steel-wool sparks
    that streak, arc down and fade; a kick strobes the trail into dashes while the outer glow lingers; the
    bass blooms the glow and busy music makes it flicker. In silence the glow breathes slowly (Colours, Width,
    Glow, Flow, Bloom, Sparks, Strobe, Flicker)
  - **Frost**: ice crystals grow out of the stroke - needles on a six-fold lattice, branching at 60 degrees,
    joined along the stroke like frost along a crack; a tap grows a snowflake. The bass and busy music make it
    grow in spurts, hats twinkle glints on the needle tips and a kick flashes a burst of them. Frost forms in
    stillness: in silence it keeps growing slowly until it is complete, then holds still (Colours - Ice by
    default -, Reach, Density, Branches, Grow, Bass, Glint, Shimmer)
  - **Roots**: roots grow down from the stroke - a fine rhizome follows the pen and roots drop from it,
    wandering as gravity pulls them and branching to the sides; a tap grows a tuft. A kick sends a glow of sap
    from the stroke down every root to its tips, the bass makes them grow in spurts and busy music makes the
    sap brighter and faster. In silence they keep growing slowly and the sap beats like a slow heart (Colours -
    Earth by default -, Depth, Density, Branches, Thickness, Wiggle, Grow, Bass, Sap)
  - **Vector Glitch** (Affect): strokes drawn while it is on glitch on a hit - Tear (vertical rips), Slice
    (sheared bands), Crunch (snapped to a pixel grid), Stutter (jumps) or Mix - on the snare, kick, hats, Change
    or the clock; Amount, Size, Pieces and Hold. It glitches the vector lines, not pixels, so SVG export stays clean
  - **Travel** (Affect): strokes drawn while it is on (any brush) get a bright light that runs along them on
    the kick, snare, hats, every beat, every 1/8 or every bar; Forward, Back or Both ways; White, stroke colour
    or second colour; Amount, Speed, Tail and Size. Drawn as one extra shape per stroke, so it exports and undoes
  - **Hush** (Affect): when the music thins out (quiet parts, breakdowns or both), every stroke on the canvas
    turns grey and dims, and the colour comes back when the music does; Grey, Dim, Ease and When (how quiet
    counts). **Still** also holds the live brushes (or the brushes and Motion) where they are while it is hushed,
    and lets them move again with the music; you can still draw. Turning it off gives every stroke its colour back exactly
  - **Stroke Budget** (Affect): only the last N gestures stay (1-60); older ones dissolve over a set time
    instead of popping out, at once, on the beat or on the bar. Strokes drawn before it was switched on are kept
  - **Erode** (Affect): strokes wear away over 1-32 bars in time with the tempo. Bites grow from a filled
    stroke's edges and inside it, its edges wear in, lines break into dashes and thin, and each kick chips a
    little more off (Life, Crumble, Thin, Kick). Over the last quarter a stroke fades, then leaves the canvas.
    *Everything* erodes what is already drawn too: a slow way to clear the canvas. Turning it off gives back
    every stroke that hasn't gone, whole. Strokes a brush still animates only fade until frozen
- **Blend modes** for every brush (*Blend*, next to the transparency slider): Normal, Add, Screen, Multiply,
  Lighten, Darken, Difference. Each stroke keeps the blend it was drawn with, through undo, saved canvases,
  Songs and SVG / PDF export. Add and Screen make crossing strokes glow on black. The transparency lock now
  starts on, so picking a colour keeps your transparency.
- **Two colours**: the small square next to the colour square is your second colour (the End colour for brushes
  with Start/End). Click it or press **W** to swap the two. Right-click any colour in the colour drop-down (or
  control-click on the Mac), or any colour on the palette strip, to make it the second colour; in the Colour Palette window, right-click a colour >
  *Use as second colour*.
- **Celadon theme**: the interface uses the logo's colours (dark lacquer, celadon green, gold for anything
  switched on). View > Theme switches back to Alchemy's classic grey (applies on restart).
- **Mac version** with **Syphon output** (toolbar *Syphon* button, source "Kinseam" in Resolume's
  Sources > Syphon), Metal or OpenGL, with a *Flip vertically* switch for apps that read it upside down.
- **NDI output** on Windows and the Mac: *Also send NDI* in the Spout / Syphon options sends the same
  picture to other computers or NDI apps, as "<computer> (Kinseam)". Needs the free NDI Tools from
  [ndi.video](https://ndi.video). NDI® is a registered trademark of Vizrt NDI AB.
- **Help > Kinseam Self-Test...**: one report of what works on this computer (graphics card, Spout or
  Syphon, NDI, music input, MIDI, recent errors) to copy and send.
- **Brush list** (**L**, the BRUSHES tab of the left dock): every brush in a list like a layers panel,
  with a kind icon (line, shape, particles, growth, music) and a still of what it draws. Its presets sit
  under each brush (click the arrow to open them); click a preset to load it, right-click to rename,
  overwrite, learn a MIDI pad or delete. A search box and chips narrow the list, and the brush you are on
  is highlighted. Your Brush Lab brushes have their own group.
- **Brushes panel** (*Create* button or **K**): a side window that snaps to the right of the main window,
  now just the chosen brush - *Preview* (the brush on a loop, recorded with
  [`tools/PreviewGen.java`](tools/PreviewGen.java)), *Stroke* and *Properties*. Right-click *Create* for
  the old brush list.
- **Side panels inside the window** (*View* menu, or right-click the panel's tabs or PREVIEW title): the
  brush list / Audio dock and the Brushes panel can each sit inside the main window's left or right edge
  instead of a window of their own. They cover the edge of the canvas, so the canvas and the Spout / NDI
  output keep their size. Drag the inner grip to set the width; click it to slide the panel shut to a strip.
- Toolbar rework: *Clear* moved to the right edge, away from the other tools.
- Fix: startup no longer fails when no Affect modules are installed.

## Building

Requires a JDK 22 or newer (Kinseam runs on Java 25).

    ./build.sh                                  # -> dist/Kinseam.jar (runnable, libraries bundled)
    ./build-module.sh modules-2.0/pulseDots out # -> out/org.alchemy.create.pulseDots-1.0.0.zip

Run from a folder that contains `modules/` (module zips) and `lib/` (native DLLs: the jpen
tablet libraries and `spoutbridge.dll` for Spout):

    javaw -Djava.library.path=lib -jar Kinseam.jar

A JDK 22 or newer is needed for the NDI part (`src-java22`, Java's foreign-function API); the rest
is still compiled for Java 8.

The Mac downloads are built on any computer with
`tools/mac/build-mac-app.sh <folder with modules, shapes, textures> <arm64|x64> <version>`.
The Syphon bridge (`native/syphonbridge`, a JNI wrapper around the
[Syphon framework](https://github.com/Syphon/Syphon-Framework)) is compiled on GitHub's Mac
runners (`.github/workflows/mac.yml`); the built `lib/libsyphonbridge.dylib` and
`lib/Syphon.framework` are in the repo. Syphon's licence is in `lib/Syphon-License.txt`.

The Spout bridge is a small JNI wrapper around the official
[Spout SDK](https://github.com/leadedge/Spout2) (SpoutDX sender); Java side in
`src/org/alchemy/spout/SpoutBridge.java`.

## Credits and licence

Alchemy was initiated by Karl D.D. Willis and Jacob Hina, with many contributors (see below).
Copyright 2007-2010 Karl D.D. Willis. Released under the GNU General Public License v3; see
[LICENSE.md](LICENSE.md). Kinseam's changes are released under the same licence.

----

## The original Alchemy README

# Alchemy
Alchemy is an open drawing project aimed at exploring how we can sketch, draw, and create on computers in new ways. Alchemy isn’t software for creating finished artwork, but rather a sketching environment that focuses on the absolute initial stage of the creation process. Experimental in nature, Alchemy lets you brainstorm visually to explore an expanded range of ideas and possibilities in a serendipitous way.

![Alchemy Interface](https://i.gyazo.com/6a582f15e12f58e49c684957323accc0.gif)

## Installation

*Kept for history. To install **Kinseam**, use the
[newest release](https://github.com/jacobmesick/Kinseam/releases/latest) and the steps at the top of
this README (or [INSTALL.md](INSTALL.md)). The [releases folder](releases) holds the original Alchemy
downloads (Alchemy 001-007) from before Kinseam, not Kinseam itself.*

### Documentation
Alchemy is now documented exclusively using the [Floss Manuals](http://en.flossmanuals.net/Alchemy). For a detailed and visual look at how to use Alchemy, including screenshots, example drawings, and full installation instructions:

[Alchemy Manual](http://en.flossmanuals.net/Alchemy/), also available in [Farsi](http://fa.flossmanuals.net/alchemy) and [Finnish](http://fi.flossmanuals.net/Alchemy/Introduction).

## Features

### Interaction
The Alchemy drawing canvas has an intentionally reduced level of functionality. No undo, no selecting, and no editing. Interaction focuses instead on the output of a great number of good, bad, strange and beautiful shapes. 

To take a good look at what Alchemy can (and can not) do, check out our [videos](https://www.youtube.com/user/AlchemyOrg).

### Modules
Alchemy consists of a growing number of ‘modules’ that can be added or removed at will. Using a given module you can do things like:

- Shout at the computer. Use your voice to control the width of a line or the form of a shape.
- Draw ‘blind’. Turn off the canvas display and explore what shapes emerge from the ‘darkness’.
- Create random shapes. Generate shapes that can be used as a starting point for characters, spaceships, or whatever shape you see in the ‘clouds’.
- Mirror draw. Draw mirrored symmetrical forms in realtime.
- Randomise. Mess up and distort shapes.

## Global Features
Other global features place focus on the ‘process’ of drawing, letting you do things like:

- Record a drawing ’session’. Automatically save the contents of the canvas to a page in a PDF file at set intervals.
- Auto-clear the canvas. Start drawing on a clean slate at set intervals. Force yourself to start over fresh.
- Switch the canvas. Automatically open your sketch in a more ‘conventional’ drawing application, either as a bitmap or vector file.
- Avoid distraction. Alchemy has a very minimal interface, just a simple toolbar that dissapears magically, and a fullscreen mode to block everything else out.

## About

### Who, Where, Why
Alchemy was intiated by [Karl D.D. Willis](http://www.darcy.co.nz/) and Jacob Hina as a way to explore and experiment with alternative ways of drawing. Karl has developed other experimental drawing systems such Light Tracer and TwelvePixels, while Jacob created the original ‘Symmskribbl’ mirror drawing application and is constantly making marks on paper. Alchemy is currently being developed in Tokyo, Japan, with the generous support of the [Exploratory Software Project](https://www.ipa.go.jp/english/humandev/third.html).

### Technical
Alchemy is built in Java and primarily uses the Java 2D API. It also uses a number of other open source libraries such as the Java Plugin Framework for loading modules, JPen for communicating with pen tablets, iText for PDF export, PDF Renderer for viewing PDF files, and Batik for SVG Export. Individual modules may have other requirements such as an internet connection or a microphone installed.

### License and Contributing
Alchemy is released under the GNU General Public License, making it free for everyone to use and contribute too. We are actively seeking people to develop Java modules for Alchemy and will post documentation about this online for the full public release.

### Code
We use the NetBeans IDE and include the Netbeans project files in the repository. Using the build.xml file supplied and NetBeans, everything should compile straight away on all platforms. The only dependency is Lauch4j to create .exe files for distribution on Windows.

### Modules
Information on how to write a module to extend Alchemy can be found in the [modules folder](modules).

### Javadocs
The Alchemy API documentation can be found in the [javadocs folder](javadocs).

## Performing live

- **MIDI learn** - right-click any brush slider, toggle or button > Learn MIDI, then move a knob or press a pad
- **Modulate** - right-click any brush slider > Modulate...: the music (Bass, Kick, Bright, Change...) or a tempo wave
  moves the slider around your own setting, shown as a gold tick. Your setting still follows drags, MIDI and presets
- **Scenes** - Show > Scenes...: save the whole look (brush, affects, colours, settings, modulation) and recall it
  live from the list, a MIDI pad or Claude. A recall can morph over 1-16 bars, starting on the next bar line:
  sliders and colours glide, and the brush and switches change at the start, middle or end.
  **On the next drop**: arm a scene (in the Scenes window, on a MIDI pad or by asking Claude) and Kinseam
  goes there the moment the music drops - it follows the track's breakdowns and builds and catches the bass
  slamming back in. One shot: it disarms itself. *Sure* (default) waits for kick and bass together, about a
  quarter of a bar; *Fast drop* fires on the first hard kick (~40 ms) but a build that brings the kick back early can fool it.
  **In songs**: a recall made while a song records goes in as one action, and plays back as the same morph (in time
  with the tempo playing then). In the song editor, *Scene here...* puts a recall at the playhead; the timeline
  shows it as a copper line, and Delete selection removes it like a Clear
- **Gesture Clips** - Brushes > Gesture Clips...: record a drawing once (a logo, an eye) and fire it from a MIDI pad as a small
  copy at the pen or mouse, drawn stroke by stroke at the Clip speed (or Instant) and Clip size you set, with each
  brush still animating it. Keep drawing while it plays; up to 8 animate at once, Undo takes a clip away in one
  step, and a clip fired while a song records plays back with the song. Sets carry your clips.
- **Brush cost** - every brush is scored on your computer (a test stroke in a private copy): the brush list shows a weight dot (Light, Medium, Heavy, Very heavy), the Brush Lab's Weight box ranks what costs most in the brush you are editing (layers, textures, Live wires, stacked see-through layers, blend) with the cheapest fix, Performance > What is costing now splits the live frame by brush, and Measure every brush... saves a CSV. Also the MCP tool `brush_cost`.
- **Replay Buffer** - Output > Replay Buffer keeps the last minute of the output and the music; Save Replay (Ctrl+Shift+R, the red REC at the top, or a MIDI pad) saves the last 15 s, 30 s, 45 s or 1 min as an MP4 shaped for posting: Vertical 9:16, Portrait 4:5, Square, Wide 16:9 or as on screen, with Fit (the rest of the frame in the background colour) or Crop, High (1080) or Smaller (720), with or without sound. Save Replay As... picks these. Recording runs off the drawing thread and repeats a frame rather than slow the show. ffmpeg comes with the Windows installer (a small build: tools/ffmpeg). Also the MCP tool `replay`.
- **Render Video** - Output > Render Video...: a video of the set. Your recorded Songs play against the DJ's recording of the mix, frame by frame with the brushes hearing that mix, saved as an MP4 with the mix as its sound (uses ffmpeg). Also the MCP tool `render_video`.
- **Player** - Audio > Player...: play recorded songs for the audience, from MIDI pads. Arrange the songs in
  the order you want (drag, or Up/Down) and right-click a song to learn a pad for it; pressing it plays the song.
  When a song ends the picture stays, unless *Auto-play* starts the next one (*Loop* goes back to the top;
  right-click a song to skip it). With *Clear between songs* on, a change waits for the next bar line, then
  either cuts there (*Cut on the beat*) or fades the old picture out over 1, 2 or 4 bars while the next song
  draws (*Fade*). Next, Stop (the picture stays), Clear, Auto-play and Spout each take a MIDI pad too, and
  *Spout options...* opens the same options as the toolbar. The order and switches travel in Sets
- **Echo brushes** - Brushes > Echo Brushes...: one gesture draws with your brush plus up to two more. Each
  echo can draw live with you or follow 1/16, 1/8, 1/4 or 1/2 beat behind (at the current BPM), shifted by an
  offset. Each brush only ever touches its own strokes, the whole gesture is one Undo, and scenes save the
  echo setup. Claude can set them too
- **Sets** - File > Save Set... / Open Set...: the whole show in one `.kset` file - every song and scene, the MIDI
  map, modulation, brush presets, Reactions, each brush's music settings, the echo brushes and Motion. Take it to another
  computer or share it. Opening a set saves what you have first (Sets\Backups), so you can always go back.
  *Replace mine* swaps your maps for the set's; *Add to mine* keeps yours and adds the set's
- **Presets** - toolbar > Presets: save / load brush settings, learn a MIDI pad per preset
- **Auto** - redraws your last stroke every N kicks through the current brush, varied (right-click for options)
- **Motion** - everything drawn slowly turns, zooms and drifts: a feedback tunnel (right-click for options).
  Styles: *Together* (the whole drawing as one), *Each stroke* (each turns and grows in place), *Scatter* (strokes
  fly out from the centre), *Whirlpool* (strokes near the centre spin faster) and *Tunnel* (strokes fly out of the
  centre, speeding up as they come at you, and are deleted off the page; *Fog* dims them near the centre; zoom below
  zero pulls them back in until they vanish). Strokes a brush is still animating move too. *Breathe* eases the zoom in and
  back out every 1-8 bars with the tempo; *Centre* is the middle, your newest stroke or the pen. Scenes and Sets
  keep the Motion settings, and Claude can set them (`motion` tool). Every Motion setting is a control
  (`Motion/Spin`, `Motion/Style`...): right-click it in the options to learn MIDI or let the music move it
  (Modulate...). A pad per style (*Motion/Together*, *Motion/Scatter*...) picks the style and starts Motion
- **Spout / Syphon input** - right-click Spout (Syphon on the Mac) > Input: show another app's Spout or Syphon output (Resolume, Blender, VDMX...) behind the canvas
- **Freeze** (Enter / MIDI) bakes live strokes; **Layers** keeps only the newest 35-1000 strokes

The Spout bridge (`lib/spoutbridge.dll`) is built from `native/spoutbridge` with MinGW and the Spout2 SDK.

## Performance notes

- Live brushes ask for a redraw; the canvas renders at most once per frame (cap in Layers > Performance)
- Strokes that have stopped changing are cached; each frame only redraws what is still moving
- Freeze helps: frozen strokes go into the cache
- Spout transparent output reuses the canvas's stroke layer, and unchanged frames are not resent
- Kinseam runs on its own Java 25 with the low-pause ZGC collector (pauses under 1 ms instead of up to
  ~25 ms with the default), capped softly at 768 MB
