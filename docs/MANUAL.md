# The Kinseam Manual

## Before you begin

A Kinseam drawing is never quite finished.

When you save one, you save how it was made: the path of your hand, how hard you pressed, the brush
you chose. You don't save the song. Open it tomorrow with different music and it will dance
differently. Give it to a friend and it will dance to theirs.

There is an old Japanese idea called wabi-sabi, which finds beauty in things that are imperfect,
impermanent and incomplete. That is how a drawing lives here. Lines wander. Moments pass. No two
playings are the same.

The name comes from another idea, kintsugi, the art of mending broken pottery with gold so the seam
shows. In Kinseam, the seam is where the artist, the music and the performer meet.

So don't wait until it's perfect. Put on a song and draw a line.

---

*For people who have never used Kinseam (or Alchemy) before.*

Kinseam is a drawing instrument for live visuals. You draw with a pen or mouse, and the strokes
come alive with the music: they pulse on the kick, shimmer with the hi-hats, swell with the bass.
The picture goes out live to Resolume, OBS or a projector. You can also save shows, play back
what you drew in time with a song, and let Claude help.

There is a [printable PDF](Kinseam-Manual.pdf) of this manual, a [picture of every brush](BRUSHES.md),
and a guide to [every node](NODES.md) in the Brush Lab.

This manual starts with your first stroke and ends with a full show. Read the first four chapters
in order; after that, jump to whatever you need.

1. [Install and first start](#1-install-and-first-start)
2. [The window](#2-the-window)
3. [Your first drawing](#3-your-first-drawing)
4. [Colours](#4-colours)
5. [Brushes and Affects](#5-brushes-and-affects)
6. [Letting Kinseam hear the music](#6-letting-kinseam-hear-the-music)
7. [Making the picture move](#7-making-the-picture-move)
8. [Sending the picture out (Spout, Syphon, NDI)](#8-sending-the-picture-out)
9. [A MIDI controller](#9-a-midi-controller)
10. [Getting ready for a show](#10-getting-ready-for-a-show)
11. [Saving, exporting and the session tools](#11-saving-exporting-and-the-session-tools)
12. [Claude](#12-claude)
13. [Keeping it fast](#13-keeping-it-fast)
14. [When something goes wrong](#14-when-something-goes-wrong)
15. [Keyboard shortcuts](#15-keyboard-shortcuts)
16. [Words used in Kinseam](#16-words-used-in-kinseam)

---

## 1. Install and first start

- **Windows:** download `Kinseam-Setup-<version>.exe` from the
  [Releases page](https://github.com/jacobmesick/Kinseam/releases) and run it. It brings its own
  Java, so there is nothing else to install. Start Kinseam from the Start menu or the desktop icon.
- **Mac:** download the `.dmg` for your Mac (*apple-silicon* for M1 and later, *intel* for older
  Macs), open it and drag **Kinseam** onto **Applications**. The first time, right-click Kinseam
  and choose **Open** (it isn't signed by Apple yet).

Step-by-step pictures, updating and uninstalling are in [INSTALL.md](../INSTALL.md).

The first time Kinseam opens, **Check My Setup** looks at the six things a show needs and marks
each one passed (a tick), worth a look (a triangle) or needing a fix (a cross), with what to do:

- **Music**: clap or play something and watch its meter; the row turns to a tick once it hears you.
- **MIDI**: names your controller (you can draw without one).
- **Pen**: with a tablet, draw a line on the canvas, light then hard: it shows how hard the pen pressed and how far it leaned.
- **Picture out**: Spout (Windows), Syphon (Mac) or NDI, ready to send to OBS or Resolume.
- **Graphics card**: drawing on the card, or on the processor (which works, but slower).
- **Replay buffer**: room on the disk, and ffmpeg to save the clips.

Press **Run Again** after plugging something in. Open it any time from **Help > Check My Setup...**;
**Full Report...** shows the longer **Self-Test** to copy and send when asking for help. On the Mac
the Self-Test also runs by itself the first time a new version starts.

## 2. The window

![The Kinseam window](manual/main.png)

From left to right:

- **The Audio panel** (left). What Kinseam hears: the music input, the tempo and the five
  frequency bands (Bass, Kick, Snare, Hat, Highs). More in [chapter 6](#6-letting-kinseam-hear-the-music).
  Close it with the **Audio** button when you need the room.
- **The toolbar** (top). From left to right: **Audio**, **Freeze**, **Performance**, **Brush Lab**, **Effects**,
  **Shape**, **Auto**, **Motion**, **Songs**, **Spout** (or **Syphon** on the Mac) and **Clear**.
  Above it, a small read-out shows the BPM, frames per second, how long a frame takes, how many
  strokes there are and how much memory is in use. Press **Space** to hide or show the toolbars,
  and **Shift+Tab** to show or hide the colour bar. **Tab** hides everything at once (both
  toolbars, the menu bar and every open panel) for a clean canvas; press **Tab** again and
  exactly what was showing comes back.
- **The canvas** (middle). This is the picture that goes out to Resolume. Its size is under
  **Draw > Canvas Size**; *Fit Window* fills the window, or pick 1920 x 1080 to match a projector.
- **The colour bar** (bottom). Your colour, your second colour and the palette. More in
  [chapter 4](#4-colours).
- **The brush list** (left). Every brush in one list, like a layers panel: a picture of its
  stroke behind its name, a small icon for its kind, and a dot for its cost. Click one to draw with it. The brush you are on is highlighted
  and opens to its **presets** (more in [chapter 5](#5-brushes-and-affects)). Press **L** to show or hide it.
  It shares the left side with the **Audio** panel: click **BRUSHES** or **AUDIO** at the top.
- **The Brushes panel** (right). **Preview** plays the brush you are on, **Stroke** has Style,
  Over and Line Weight, and **Properties** holds the brush's own settings. Press **K** to open
  or close it.
- **Inside the window or on their own.** Both side panels start as windows of their own that snap
  to the main window's sides. To build one into the main window instead, tick **View > Brush List
  and Audio Inside the Window** or **View > Brushes Panel Inside the Window** (or right-click the
  BRUSHES / AUDIO tabs, or the PREVIEW title). Inside, a panel covers the edge of the drawing: the
  canvas and what you send to Resolume keep their size, and strokes behind the panel are still
  drawn and sent. Its inner edge is a **grip**: drag it to make the panel wider or narrower, click
  it to slide the panel shut to a thin strip, and click the strip to slide it open. Right-click the
  grip for *Separate window*. With **Keep Toolbars Open** on, the panels sit between the top toolbar
  and the colour bar.
- **Other panels in the sides.** Scenes, Echo Brushes, Colour Palette, Gesture Clips, Songs, Player,
  Spout, Visual Performance and Effects can sit in the left or right side too, as tabs: choose
  **View > Panels > (a panel) > Left Side** or **Right Side** (or **Own Window** to float it again).
  A side holding two or more panels shows a row of tabs along its top; the brush list's BRUSHES and
  AUDIO join that row. Click a tab to bring it to the front; right-click it to move it to the other
  side, give it its own window, or close it. A panel too big for a narrow side scrolls.
- **Layouts.** **View > Layouts** puts every panel where you want it for the work at hand, in one
  click: **Perform** (F5: the brush list on the left, Scenes on the right, nothing floating),
  **Build Brushes** (F6: the brush list, the Brushes panel and Brush Lab) and **Set Up** (F7: Audio
  on the left; Spout, Visual Performance and Effects on the right). Arrange things your way and choose
  **Save Current as** to make that a layout (it keeps which panels are open, where, the side widths
  and where floating windows sit). **Reset Layouts** brings back the three as Kinseam ships them.

On Windows and on the Mac it looks like this (the fourth button is **Spout** on Windows and
**Syphon** on the Mac):

| Windows | Mac |
|---|---|
| ![Kinseam on Windows](manual/main-windows.png) | ![Kinseam on the Mac](manual/main-mac.png) |

Almost every button has a tooltip: rest the mouse on it to see what it does. Many have options
on a **right-click**.

- **Find a command (Ctrl+K):** type part of any menu command or brush name, for example "spout",
  "scenes left" or "smoke", and press **Enter** to run it. You don't need to know which menu it is
  in. Each result shows its shortcut; a greyed-out command says why when you pick it.
- **Notes** appear near the bottom of the window for a few seconds instead of boxes you have to click
  away. Each says what kind it is with a symbol and a word as well as a colour: a circle with **i** is
  information, a triangle with **Warning:** needs your attention, a circled cross with **Problem:**
  means something failed (these stay up longer). A problem note says what failed, why in plain words,
  and what to do next. When saving or opening a canvas fails, the box offers **Choose Another...**.
- **LIVE and REC:** while your picture is going out over Spout, Syphon or NDI, a big red **LIVE**
  badge shows at the top right; while the replay buffer is keeping the last seconds, a red **REC**
  badge shows next to it (click it to save). They are big enough to read from across the room.
- **View > Interface Size** makes menus, panels and text larger (for a 4K screen across a
  dark booth) or smaller. It takes effect the next time Kinseam starts. On Linux it offers 100% and 200%.
- **View > Bring Windows Back** moves any window that hangs off the edge, or that sits on a screen
  that isn't there any more (a different venue's projector), back into view. Kinseam also does this
  by itself when a screen is plugged in or out.

## 3. Your first drawing

1. Click a brush in the brush list on the left (**L** shows it). *Silk Ribbon* or *Glitter* are
   good first choices.
2. Draw on the canvas: press, drag, let go. That is one **stroke**.
3. Draw a few more. Try drawing fast and slow: many brushes react to your speed.
4. Made a mistake? **Ctrl+Z** (Cmd+Z on the Mac) undoes it. **Ctrl+Shift+Z** or **Ctrl+Y**
   redoes it. Undo remembers strokes, colours, brush changes and every slider you moved.
5. Start again with **Clear** (or **Ctrl+Backspace**).

A few things to try straight away:

- **Line Weight** (in the Brushes panel, or **[** and **]**) makes lines thinner or thicker.
- **Style** (**S**) switches between outlines and filled shapes.
- **Over** (**D**) draws new strokes over the old ones, or under them.
- **Shape** (**G** cycles it): how your pen makes a stroke. Whatever you make is drawn with the
  brush you have, so an animated brush comes alive on a circle or a curve too.
  - *Freehand*: as you move, as always.
  - *Click Polygon*: click the corners.
  - *Straighten*: your stroke becomes straight edges.
  - *Curve*: click to place points. Press and drag to bend the curve through a point, like a pen
    tool. Click the first point to close it; double-click, right-click or **Enter** finishes it
    open. **Backspace** takes back a point and **Esc** throws it away.
  - *Circle*: press at the centre and drag out the radius.
  - *Ellipse*: drag a box from corner to corner. Hold **Shift** for a circle.
  - *Arc*: drag from one end to the other, then move the pen to bend it and click.
- With a pen tablet, press harder for thicker lines (Windows; pen tablets aren't supported on
  the Mac yet). Kinseam reads the pen through **Windows Ink**, so keep that turned on in the tablet's
  own settings, for every pen and app it lists. If Windows Ink never brings the pen, Kinseam asks the
  tablet's driver after a few strokes. **Draw > Pen Input** chooses one of the two yourself. If every
  line comes out at full width, look at the **Pen** row of **Help > Check My Setup...** while you draw:
  it says how hard Kinseam feels you press, how far the pen leans, and whether the driver refused.
  Holding the pen still doesn't right-click in Kinseam's window: use the button on the pen.
- **Draw > Steady Hand** steadies the pen before any brush sees it: *Off*, *Light* (the
  start: takes out tablet jitter, you won't feel it otherwise), *Medium* (steadies a shaky hand)
  or *Strong* (smooth, calm lines). It adapts to speed: moving slowly it smooths a lot, moving
  fast it hardly smooths at all, so quick gestures stay sharp. Pressure is steadied too, so the
  line's thickness doesn't flicker. On a fast stroke Strong trails the pen by a few pixels, and
  the moment you lift, the line catches up and ends exactly where you lifted. Holding **Shift**
  for a straight line, songs and replays are left as they are.
- Everything you can click, you can tap with the pen: double-taps (play a song, go to a scene,
  finish a shape), right-clicks (the barrel button, or press and hold) and Ctrl-taps on a slider
  all work even though a pen's tip moves a little between touching down and lifting.

## 4. Colours

![The colour bar](manual/colour-bar.png)

At the left of the colour bar:

- **The colour square** is the colour you draw with. **Click** it for the colour drop-down: click
  any colour to draw with it. The two small buttons at the top right of the drop-down are the
  **eye dropper** (pick a colour from anywhere on the screen, also the **I** key) and the full
  **colour selector**. **Right-click** the colour square for colours close to the one you have.
- **The second colour** is the small square next to it. Brushes that blend two colours
  (Gradient Trail, Silk Ribbon, Inchworm and others with *Start* and *End*) use the colour
  square as the start and the second colour as the end.
  - **Click it, or press W**, to swap the two colours.
  - **Right-click any colour in the colour drop-down** (control-click on the Mac) to make it
    the second colour, without changing the colour you draw with.
  - Right-click the second colour itself to choose it in a colour chooser.
- **+** adds your colour to the palette strip; **x** removes the selected one.
- **The palette strip** is your row of saved colours. Click one to draw with it; **right-click**
  one to make it your second colour. The arrows at
  each end scroll through it. On a number pad, **0-9** pick palette colours, **+** and **-** step
  through them, and **\*** and **/** make it less or more see-through.
- **The Colour Palette window** (**Brushes > Colour Palette...**) holds whole palettes you can name
  and save. Click a colour to draw with it, Shift-click to make it the background, drag to
  reorder. Right-click a colour for *Use as second colour*, *Change colour...*, *Replace with
  current colour*, *Set as background* and *Remove*.
- **X** sets your colour to the background colour: a quick eraser.
- **The transparency slider** (left of the colour square) makes what you draw more or less
  see-through. The **lock** beside it starts on: picking a colour from the palette, the swatches
  or the drop-down, swapping colours, or switching to the pen's eraser keeps your transparency.
  Turn the lock off if you want each palette colour to bring its own transparency. (The Brush Lab
  takes transparency from its recipe's **Opacity** instead.)
- **Blend** (the box next to the transparency slider; it shows *Normal* at first) is how your next strokes mix with what is under
  them. Each stroke keeps the blend it was drawn with, so you can change it between strokes.
  Changing colour never changes it. See *Blend modes* below.

### Blend modes

Blend works with every brush and is kept with each stroke: in undo and redo, in saved canvases,
in Songs, and in SVG and PDF exports.

| Blend | What it does | On black | On white |
|---|---|---|---|
| **Normal** | Lays the stroke over what is under it | As drawn | As drawn |
| **Add** | Adds light: overlaps glow brighter | Overlaps glow towards white | Disappears (white is already full) |
| **Screen** | Brightens like two projectors on one wall | Softer glow than Add | Disappears |
| **Multiply** | Darkens like inks on paper | Disappears | Overlaps darken like ink |
| **Lighten** | Keeps whichever is lighter | As drawn | Disappears |
| **Darken** | Keeps whichever is darker | Disappears | As drawn |
| **Difference** | Subtracts: overlaps turn to opposite colours | As drawn | Inverts the colour |

- For a DJ set on a black background, **Add** and **Screen** are the ones to reach for: crossing
  strokes and Swath recipes glow where they overlap.
- With the graphics card drawing (*Draw with: Graphics card* in the **Performance** window),
  Normal, Add, Screen and Multiply stay on the card. While any **Lighten**, **Darken** or
  **Difference** stroke is on the canvas, the processor draws instead: slower, and with no screen
  effects (Trails, Glow): **with effects on, a Lighten, Darken, Difference or Multiply stroke pauses
  the effects until it is cleared or frozen away.** A note under the Blend box says so when you pick
  one, and the Performance window says "a blend mode" while it happens.
- With screen effects on, Add and Screen strokes mix with each other but sit on the background
  colour as Normal would. On black this looks the same.
- On the processor (no graphics card), blended strokes are slower to draw than Normal ones. For big
  blended swaths in a show, use the graphics card.
- PDF has no Add, so an Add stroke is written to PDF as Screen. SVG writes Add as `plus-lighter`,
  which browsers show as Add.

## 5. Brushes and Affects

A **brush** decides what a stroke becomes. Kinseam comes with dozens. A few to start with:

| Brush | What it does |
|---|---|
| Silk Ribbon | A band of fine strands that sway like silk, colour flowing down them |
| Glitter | Trails of stars and specks that flash with the hi-hats |
| Line | A plain line that follows your pen. Kinseam starts with it. It stays still: to make it move with the music, click *Music settings...* and turn **Music** on |
| Pulse Dots | Dotted strokes whose dots march, jump on beats and swell with the bass |
| Gradient Trail | Strokes age along your two colours and fade away |
| Circuit Trace | Loose drawing becomes straight circuit-board runs with crisp corners |
| Frost | Ice crystals grow out of the stroke |
| Frequency Bloom | Flowers whose rings of petals open with the bass, mids and highs |
| Vine | A vine grows along the stroke; flowers open as the music builds, petals fall on the drop, it wilts in silence |
| Brush Lab | Draws with a recipe you make yourself (see *Making your own brushes* below) |
| Harmonic Lattice | A lattice of strings that vibrate in the harmonic of the note being played |
| Waveform Calligraphy | Broad-nib ink that records the music into its edges as you write |
| Light Painting | A long-exposure photo of a moving light |
| Smoke Drift | Charcoal strokes that turn to smoke and curl apart |
| Particle Burst | Particles that explode on every kick and pull back together |

The [README](../README.md#what-kinseam-adds-to-alchemy) describes every one, and [BRUSHES.md](BRUSHES.md) shows a picture of each.

- **The brush list** (left, **L**): one row per brush, A to Z in a folder for each kind (**Line**,
  **Shape**, **Particles**, **Growth**, **Music**), then **Brush Lab examples** and **My Brush Lab
  brushes**. Click a folder's heading to roll it up (its number is how many brushes it holds) and
  again to open it; Kinseam remembers which you rolled up. A rolled-up folder still shows the
  brush you are on, and a search opens every folder to what it finds. A picture of its stroke fills the row
  from the left, behind its name; then the icon for its kind (line, shape, particles, growth,
  music; a Brush Lab brush shows the kind of mark its first layer makes), the number of presets
  or variations it has and, on the right, its **weight mark**: a green circle for light, an amber diamond for medium, a copper triangle for heavy, a bright orange square for very heavy (the shape says it without the colour; red is kept for LIVE, REC and things that cannot be undone),
  measured on your computer once you have drawn with it (hover a row to read it). A Brush Lab
  brush is measured on its own; an empty ring means you haven't drawn with it long enough yet.
  Each variation of a Brush Lab brush has its own small picture behind its name. **Find a brush...** searches
  brush and preset names; the chips **All**, **Line**, **Shape**, **Particles**, **Growth**,
  **Music**, **Examples** and **Mine** narrow the list. The Brush Lab's examples (Smoke Trail,
  Inchworm Line, Silk Strands and the rest) are brushes of their own under **Brush Lab examples**:
  click one to draw with it, or open it in the Brush Lab to see how it's made. Your own Brush Lab
  brushes come last, under **My Brush Lab brushes**. The brush you are on is highlighted however you chose it (a key, MIDI, a Scene,
  a Song) and opens to its presets: click one to load it (the loaded one has a gold dot),
  right-click it to **Rename**, **Delete**, save over it or learn a MIDI pad, and **+ Save as
  preset...** keeps the brush's settings now. Right-click a brush itself (any of them: Kinseam's,
  an example or yours) to **Edit in the Brush Lab...** or **Learn MIDI pad...**: press a pad on
  your controller and from then on that pad picks the brush, in its Base (a variation's own menu
  has both too). The small arrow opens another brush's presets
  without changing brush. Typing in the search box never sets off a shortcut; **Escape** clears
  it, as does the **X** right of the box, and **Enter** keeps it, and both give the keys back to the canvas. Your Brush Lab brushes
  also list their **variations** (a small diamond; gold on the one drawing) and offer **+ Save as
  variation...** instead of Save as preset (see *Pins and variations* below).
- **Groups in the brush list:** brushes that draw the same kind of thing stand together under one of them. **Vine**, for
  example, holds Vine nodes, Night Vine and Meadow. Click the small arrow on the brush to see the others; while you draw with one of
  them, its group is open. The number on the right says how many others it holds. There are 43 groups. They only tidy the list: every brush keeps its name, presets and MIDI pads. A search shows each brush on its
  own, and so does a chip such as **Particles** when the group stands in another folder.

![The brush list with the Vine group open](manual/brush-groups.png)

- **Hold** (the **Hold** button at the top of the brush list, or **Shift+H**): while it is on,
  brush and variation changes from Scenes and Songs wait. The rest of a Scene (colours, Motion,
  affects) still changes. A gold ring on the button means a change is waiting; let go of Hold and
  it happens. Even without Hold, a brush change from a Scene or Song never cuts a stroke: it waits
  until you lift the pen. Right-click Hold to learn a MIDI pad for it.
- **Choosing:** click a brush in the brush list, press its number key (**1** to **0**, then
  **Alt+1** and so on; see **Settings > Keyboard Shortcuts...**), or right-click the **Create**
  button for a list.
- **Settings:** each brush's sliders, lists and switches are under **Properties**. Change them
  while you draw. Right-click any slider to *Learn MIDI* or *Modulate* it (chapters 6 and 9).
- **Size with the Brush Puck:** on a Brush Lab brush the puck and **[** / **]** change the brush's
  own **Size** (the whole brush grows or shrinks), not Line Weight.
- **Presets** (in the brush list, or **Presets** in the Brushes panel) save a brush's settings under a name, so you can get back to
  a look you like. A preset also keeps the brush's music wires (see *Editing a brush* below);
  presets saved before wires were kept leave the wires as they are.

### Editing a brush

Every brush has an **Edit...** button next to its name under **Properties**, and the **Brush Lab**
button in the top toolbar (the flask, after Performance) does the same for the brush in use.

- On a brush that comes with Kinseam, Edit opens the Brush Lab window on that brush's own
  settings. Each slider has **+ wire**: pick a music source, a **depth** (how far the music pushes
  it; negative pushes it down) and **smooth** (0 follows at once). This is the same wire as
  *Modulate* on the slider's right-click menu. Move a wired slider and the music moves it around
  the new place. **x** takes the wire off and the slider goes back to where you left it.
- **Save as preset...** keeps the settings and the wires as a preset of that brush.
- **New brush...** starts a brush of your own in the Brush Lab (below).
- On the Brush Lab brush, or one of your own brushes, Edit opens it in the Brush Lab.
- Every slider in the Brush Lab window has a **number box**: type a value and press **Enter**
  (it is kept between the slider's ends). **Right-click** a slider to put it back to its
  default.

### Making your own brushes: the Brush Lab

Pick the **Brush Lab** brush and choose a **Brush** from its list (a dozen come built in), or press **Edit...** (also
**Brushes > Brush Lab...** or the toolbar's **Brush Lab** button) to open the Brush Lab window and make
your own. Keep the window open and draw on the canvas: every change is used by your next stroke.

Every brush you save is a brush of its own: it shows up under **My Brush Lab brushes** in the
brush list and at the end of the Create menu with a small **LAB** mark, and you can pick it like
any other brush (MIDI pads, Scenes and Claude can too). Delete or rename it and the list follows.
If one has the same name as a brush that comes with Kinseam, the built-in brush keeps the name.

- **Path** shapes the line before anything goes on it: **Smooth**, **Jitter** (a shake), **Wave**
  and **Wave length**, **Taper** (thin ends).
- **Flow** (the row under Path) makes the stroke drift after you lift the pen, as if it were drawn
  on water, then slow to a stop. Pick a **Source**: *Turbulence* (swirls that never bunch up or
  pull apart), *Whirlpool* (a spinning eddy round the stroke's middle), *Rise* (lifts up and
  wavers, like smoke), *Canvas fluid*, *Driftwood* or *Flag* (all below). Then:
  - **Strength**: how fast it moves, in pixels a second. Wire it **Live** to *Bass* and the flow
    surges with the music while the stroke drifts.
  - **Swirl size**: how big the swirls are. A stroke never wanders more than one and a half
    swirls from where you drew it. **Detail** (Turbulence and Rise): smaller swirls inside the big
    ones, so smoke curls as it rises.
    **Change**: how fast the swirls themselves shift.
  - **Flow time**: seconds it flows at full strength after the pen lifts; **Ease out**: seconds it
    takes to slow to a stop after that, smoothly. A stroke that has stopped costs nothing more.
    Flow time **60** means *never stop* (and it keeps costing every frame).
  - **Walls**: *Canvas edge* keeps it on the canvas: it slides along the edge or, with more
    **Bounce**, bounces back off it. *Off* lets it drift away off the canvas. *Shapes* turns
    what's already drawn into walls (see **Walls from shapes** below); *Edge and shapes* is both.
  - **Gap**: how close the stroke comes to a wall or the canvas edge. At 0 the edge of the ink
    stops at the wall (the stroke knows how wide its widest flowing layer is); raise it to keep a
    margin of empty space, in px; below 0 the ink reaches past the wall, as much as you like.
    Drawn walls are only as fine as the canvas fluid's grid (Draw > Canvas Fluid: *Fine* is
    the tightest), so against a drawn wall the gap can be off by up to a cell (about 10 px at
    Medium, 6 at Fine); at the canvas edge it's exact.
  - Each layer has **Follow**: how much that layer flows (0 stays where you drew it, 100 flows
    fully), so a ribbon can stay put while its dots drift away from it.

  **Canvas fluid** is one fluid shared by the whole canvas, like a tray of water. Drawing with a
  Canvas fluid brush stirs it, and every Canvas fluid stroke already on the canvas floats in it,
  so strokes swirl and stretch into marbled threads in the wake of the next one you draw. Its
  own settings:
  - **Stir**: how hard your pen pushes the fluid (0 draws without stirring; 200 is a big swish).
  - **Strength**: how hard the fluid keeps swirling round the stroke while it flows. Wire it
    **Live** to *Bass* and the whole fluid gusts on the beat.
  - **Curl**: how much small swirling is kept (0 smooth and lazy, 100 full of little curls).
  - **Thickness**: thin like smoke (coasts a long time) to thick like honey (stops quickly).
  - **Swirl size**: the size of the gusts; with Walls off, also how far a stroke can wander.
  - **Draw > Canvas Fluid**: *Coarse*, *Medium* or *Fine* (48, 96 or 160 cells across the
    canvas). Finer shows smaller swirls and costs more; Coarse is the cheapest.

  The fluid costs nothing while no Canvas fluid stroke is flowing: once they've all eased to a
  stop it goes still and the next stroke starts in calm water.

  Flowing strokes are moved side by side on the processor's cores (**Performance > CPU cores**,
  normally half of them, at most 8): more cores keep more strokes flowing smoothly. If the frame
  rate still falls below about 15 frames a second, the water slows down rather than dragging the
  frame rate further down with it.

  **Walls from shapes**: with Walls set to *Shapes* (or *Edge and shapes*), everything already on
  the canvas is a wall. A **filled** shape is a solid rock: strokes slide round it or bounce off
  it, and the fluid flows round it. An **outline** (a ribbon, a line) is a wall line and its
  inside stays open, so **a drawn box is a container**: draw a box, then draw a flowing brush
  inside it and it swirls and bounces inside the box, as hard as the music pushes it. Leave a
  gap in the box and it leaks out through the gap. A few more things:
  - A stroke drawn right on top of a wall isn't stuck in it: it flows out first, then the walls
    hold it.
  - Inside a container the box is the limit, so strokes can roam the whole box however small
    the swirl size.
  - Strokes that are still flowing aren't walls, so a storm can't wall itself in.
  - **Moving walls**: shapes that move are walls too, and they push. A box carried by **Motion**,
    or one whose width is wired Live to the kick, sweeps the water and the strokes in its way
    along with it; a box that swells on the beat sloshes what's inside it. **Push** says how
    hard: 100 the water moves with the wall, 200 is twice as hard, 0 turns it off (then a shape
    moving with Live wires isn't a wall at all, as before). A wall that jumps rather than moves,
    a shape drawn or deleted, doesn't push: it's just there. The pulse has to be wider than
    about one cell of the grid to move a wall, so a thin line that pulses by a pixel or two
    doesn't push (wire a wider one).
  - A flowing stroke stretches like a thread, so it curls and bends but never jumps across a
    wall in one straight line.
  - The walls are worked out on the canvas fluid's grid (Draw > Canvas Fluid), only when the
    shapes on the canvas change, so a canvas full of still walls costs almost nothing while you
    draw. While shapes move, the map is built again every frame (a millisecond or two).
    A line thinner than a grid cell is still a whole wall; a gap narrower than about one cell
    may close up.
- **Pulse: strokes that breathe the canvas fluid.** Every layer has **Pulse** (-100 to 100) and
  **Reach**. A stroke with Pulse above 0 breathes the fluid out: the ink floating round it is
  pushed away, fastest close by. Below 0 it breathes in and pulls the ink towards it, faster the
  closer the ink is. The stroke itself never changes: only the fluid, and the ink in it, moves.
  - **The beat**: wire Pulse **Live** to the *Kick* (or the *Snare*, *Bass*, anything) with a
    **decay**. Each hit thumps the ink, and the decay is how long the push takes to ease off.
    The fluid's **Thickness** says how far the wave coasts after that.
  - **Throw out and draw back**: a wire range that dips below 0, like *-0.6 .. 1*, breathes
    gently back in between the hits, so the ink is thrown out and then drawn back. With *0 .. 1*
    every hit only pushes, and the speaker slowly clears the space round it.
  - **Reach** (pixels): how far the wave goes. What a stroke breathes out is taken back that far
    away, so its push stays round it and two speakers each keep their own space. 0 is the whole
    canvas.
  - It moves only ink in the **Canvas fluid** that is still flowing (Flow time *Never* keeps it
    going: Drift Ink, below). Ink that has settled, or isn't in the fluid, stays put.
  - A speaker can be a wall too (Walls: Shapes): the ink is pushed off it and bounces round it.
- **Ripple: push the ink, and it flows back.** Pulse shoves ink away for good. Ripple is a skin on the
  water: the ink swells away, swings back past its place, rings a little and settles, and the flow
  goes on underneath the whole time. When it is still again the ink is where the current would have
  taken it anyway. It's under **Life > Ripple** in the Brush Lab, and under **Over time** on the
  **Brush** node.
  - **Ripple bass** (-100 to 100): the stroke pushes with the bass line. **Ripple kick**: each kick
    knocks the ink away. Below 0 they pull it in. Nothing needs wiring; a wire works too.
    The water feels the music *change*, so a bass that never stops doesn't hold the ink out: it
    moves on every swell and every hit, and comes back in between.
  - **Ripple pen**: your pen ripples the ink that is already floating as you draw with this brush,
    harder when you press harder. 0, where it starts, is off.
  - **Ripple return**: low drifts home slowly, high snaps back. **Ripple rings**: 0 oozes back like
    honey, high rings on like water. **Ripple spread**: how far the rings run.
  - **Ripple stir**: how much of the music's push stays in the fluid as real currents. At 0 the ink
    comes back completely; a little (5, where it starts) lets the flow remember the song.
  - It moves ink drawn with Flow Source *Fluid*, *Driftwood* or *Flag*, also once it has come to
    rest. There is one skin for the whole canvas, so its return, rings and spread are those of the
    newest stroke that pushes.
  - However hard the push, a point never moves more than 70 pixels, and a wave steep enough to fold
    lines over each other is held back.
- **Driftwood: solid strokes that float.** Pick Flow Source *Driftwood* and the stroke floats in
  the canvas fluid as one solid piece, like driftwood on the sea: the current carries it and the
  swirls turn it, but it never bends or changes shape. It is a wall the water and the ink flow
  round, and it shoves the water as it goes (**Push**). Pieces bump into each other where they
  really touch, so a curvy or hollow piece meets others on its own outline (a pebble can sit in
  the mouth of a C), and with Walls they bounce off the shapes that don't float and the canvas edge.
  - **Weight**: light pieces (0) follow the current at once; heavy logs (100) are slow to get
    going and coast on after the water slows.
  - **Spin**: how much the swirls turn the piece. 0 keeps it the way you drew it.
  - **Bounce**: how hard pieces spring off each other and the walls (0 they just stop).
  - The current comes from the fluid: draw Drift Ink (or any Canvas fluid brush) round the pieces,
    or give them a Kick Speaker. **Stir** is how hard your pen throws the water while you draw the
    piece itself. When the water stills, the pieces coast to a stop.
  - **Flow time**: *Never* floats for ever. Otherwise, after Flow time and Ease out the piece comes
    to rest and from then on is a still wall where it stopped.
  - Weight, Spin and Bounce can be wired Live, so a piece can get lighter on the bass and surge.
    A wire that changes its shape (a width, say) still changes it: only the fluid can't.
  - Motion carries pieces as it carries anything; saved pictures and SVG show them where they are.
  - After a saved canvas is reopened its pieces are plain shapes and stay put.
  - A piece of several layers (a leaf with a halo, a fill and a rim) bumps, and is a wall in the
    water, with its outer silhouette: everything solid together. Hundreds of pieces stay smooth:
    their bumping is shared out over the processor's cores (**Performance > CPU cores**, the same
    result on any number), and a piece going fast bumps with every other point of its outline,
    back to all of them once it slows (**Performance > Quick bumps for moving Driftwood**, on;
    nobody can see the difference while it moves).
- **Flag: strokes held at one end that wave.** Pick Flow Source *Flag* and the stroke stays
  pinned where you started it while the rest streams out and waves, like a flag in the wind. It
  bends along its length but never stretches and never drifts away.
  - **Pinned at**: *Start* (where the pen went down), *End* (where it lifted), or *Both ends*: held
    at both, it bows and swings between them like a rope or a banner on two poles.
  - **Wind**: its own wind, in pixels a second. Wire it **Live** to *Bass* and it snaps out on
    every kick and sags between. **Wind angle**: 0 blows along the line, away from the pin;
    90 turns the wind clockwise, -90 the other way.
  - **Flutter**: the quick ripple that runs down it from the pin. **Stiffness**: 0 silk (bends
    anywhere, small fast ripples) up to 100 a sail (keeps the bend you drew, long slow waves).
    **Droop**: how much it hangs down when the wind drops. **Weight**: light flags follow every
    gust at once; heavy ones are slow to swing.
  - It sits in the canvas fluid too: stir near it with Drift Ink, or let a Kick Speaker beat
    beside it, and the water slaps it on top of its own wind.
  - **Flow time**: *Never* waves for the whole set. Otherwise the wind eases out after Flow time
    and Ease out, and it hangs and settles where it is.
  - Walls: the canvas edge keeps it on the canvas. It doesn't bounce off drawn shapes yet.

- **Life** (the row under Flow) says what happens to this brush's strokes over time. It's where
  the classic over-time affects live as brush options, so each brush can have its own.
  - **Keep**: how many strokes of this brush stay on the canvas, 3 to 24 (0, the default, keeps
    them all). Draw one more and the oldest dissolves. Only this brush's strokes count, and only
    those drawn while Keep was on: a background drawn with another brush, or with this one before
    you turned Keep on, is never touched. Its variations share the count.
  - Past 12 the Lab warns you: every kept stroke is drawn each frame, and moving ones (Live
    wires, Flow) are worked out each frame too, so 20 kept cost up to 20 times one. That's fine
    when it's the only brush on the canvas. Brush Cost shows it as a cause.
  - **Dissolve**: how long the oldest takes to fade away, in ms. **Start**: *At once*, or on the
    next *beat* or *bar*, so the canvas lets go in time with the music.
  - Keep and Dissolve can be wired; they're read when the pen lifts (wire Keep to Pressure, and a
    light stroke keeps fewer). While the pen is down a dissolved stroke waits, so Undo stays in step.
  - **Hush**: this brush's strokes lose their colour (**Hush grey**, %) and fade (**Hush dim**, %)
    when the music thins, and come back with it. Both 0: no hush. **Listen**: *Quiet parts* (quieter
    than it has been lately), *Breakdowns* (the drop detector's), or *Both*. **Hush when**: higher
    hushes sooner. **Hush ease**: how slowly it goes and comes back, in tenths of a second. It's the
    Hush affect's own detector, but each brush has its own: one layer can hush in every quiet bar
    while another waits for the breakdown, and a brush without Hush keeps its colour.
  - **Hold still while hushed**: this brush's strokes stop moving (Live wires and Flow) while it's
    hushed, and pick up again when the music comes back. Only this brush: unlike the affect's
    Still, the rest of the canvas keeps moving. Wire Hush dim Live to the Treble and a hushed brush
    still flickers with the hats.
  - **Breathe**: this brush's strokes pulse with the music, each round its own centre (its layers
    together). **Swell**: how much they grow with the bass. **Kick**: how far they jump on each kick
    and settle back. **Wobble**: how far they turn to and fro with the level, in degrees. **Flicker**:
    how much they dim, at random, with the hi-hats. **Stagger**: how out of step the strokes are with
    each other; 0 breathes them all together. It's the Living Pulse affect's maths, per brush.
  - Breathe moves the stroke without working it out again, so it's cheaper than a Live wire, and in
    a quiet part the strokes settle back to the size you drew them and rest. With Hush's **Hold**,
    they hold still while hushed. Brush Cost lists it as keeping the stroke moving with the music.
  - **Age colour**: each new stroke of this brush moves its older strokes a step towards their end
    colour, the Secondary colour each was drawn with. **Age trail**: after how many newer strokes a
    stroke has got there (0 is off; 3 to 60). **Age fade**: how much it fades by then.
    **Age path**: straight across, or forward round the colour wheel (red, yellow, green, blue).
    **Age clock**: with a beat or a bar, strokes also age a step on every beat or bar, so the colours
    drift with the music while you aren't drawing. Strokes of other brushes are left alone. With
    Keep, a stroke can reach its end colour and then dissolve.
  - **Ghosts**: two coloured copies of each of this brush's shapes, just under it, pull apart with
    the music. **Ghost split**: how far, in pixels (0 is off). **Ghost snap**: how much further they
    jump on each snare. **Ghost turn**: how fast the direction they pull apart in turns (0: always
    side to side). **Ghost fringe**: how strong the copies are. **Colours follow the pitch**: the
    copies take the hue of the music's pitch and its opposite; off, they are red and cyan. It's the
    Chromatic Aberration affect's maths, for this brush only. The copies go with their stroke on Undo
    and come back on Redo, fade with Hush, Age fade and Keep's dissolve, and are never walls.
  - **Wear**: this brush's strokes wear away by the bar and then leave the canvas. **Wear life**:
    how many bars a stroke lasts, from drawn to gone (0 is off). **Wear crumble**: how big the
    bites get, from a smooth wearing to crumbs. **Wear thin**: how much edges wear in and lines get
    thinner. **Wear chip**: how much each kick takes off. It's the Erode affect's maths, for this
    brush only. A whole stroke wears together and leaves at once, between strokes, so Undo stays in
    step. A stroke that breathes only fades (Breathe reshapes it every move). Hush's Hold stops the
    clock. Brush Cost lists it: each stroke is cut 16 times on its way out.

- **Grow: branches that grow out of the stroke.** A **grow** layer plans a tree of branches out of
  the stroke and lets the music grow it. **Form** picks how they grow:
  - *needles*: straight, tapering needles on a 60-degree lattice, in pairs, like frost on glass;
  - *roots*: they wander and branch, pulled towards **Toward**, thick to fine;
  - *threads*: fine, wandering and branching more, like mycelium. With **Seek** a tip that comes
    within that many pixels of another Brush Lab stroke bends to it and joins it with a node, so
    strokes knit together;
  - *bolts*: jagged zigzags that fork, like lightning;
  - *traces*: runs at 0, 45 and 90 degrees with doglegs and a pad at each end, like a circuit;
  - *cracks*: a jagged seam along the stroke itself, with side cracks (Kintsugi with a gold colour).

  **Toward**: out to either side of the stroke, down, up, along it, or anywhere. **Seeds**: how many
  branches start, per 100 px of stroke. **Length**: how far the longest goes. **Branches**: levels of
  side branches (each level costs more). **Spread**: the angle they leave at. **Wander**: how much
  they meander (for cracks, how jagged the seam is). **Width** and **Tips** (how fine the tips get).
  **Speed**: pixels a second it grows (0: it appears at once). **Spurts**: how much faster the bass
  makes it grow. **Still**: how fast it keeps growing in silence, as a percent of Speed (0 waits for
  the music). **Glow**: on each kick a bright band runs out along the branches, like sap or a pulse.
  The colour rules work as on any layer; *along* and *spectrum* colour it from the stroke out to the
  tips, *across* alternates branches, *random* and a palette give each branch its own. Every
  setting can be wired; a Live wire on Length, Seeds or Spread regrows it the same way each time (a
  stroke keeps its own seed). The branches belong to their stroke, so one Undo takes them all, and
  they stay where you drew them when the stroke flows. The SVG has each colour's branches as one
  clean filled path. Brush Cost lists each grow layer: it costs while it grows, and with Glow on
  every kick. A stroke plans at most 2,000 branches.

  **Six grow examples**, one for each Form: **Hoarfrost** (needles, cold from the stroke out, a glint
  on the kicks), **Root System** (roots feeling their way down under a stem, sap on the kicks),
  **Mycelium Net** (threads with Seek 150 that knit your strokes together), **Strike** (bolts all at
  once, a flash on each kick, worn away in a bar with only the last three kept), **Circuit** (traces
  with pads off a two-line bus) and **Gold Seam** (a gold crack through a broad band of glaze).

- **Cells: the stroke cut into cells.** A **cells** layer cuts a band **Band** pixels wide along the
  stroke into cells; with Fill on (the brush's own or the toolbar's) a loop fills with them instead.
  **Pattern**: *voronoi* (random cells, like glass shards or cells under a microscope) or a regular
  tiling: *triangles, squares, hexagons, diamonds, bricks, basketweave, herringbone, octagons* (with
  squares), *trihex* (hexagons with triangles), *snub* (squares with triangles), *cairo* or *kites*.
  **Cells as**: *fill* (solid), *mesh* (only their edges, **Width** wide) or *strings* (the edges as
  strings that vibrate in standing waves, a low note bowing each once and a high one making up to
  three humps, with a point at each corner; use Gap 0 so neighbours share their strings).
  **Size**: how big the cells are. **Gap**: the space between them. **Angle**: turns a tiling.
  **Focus** (voronoi): smaller cells towards the middle. **Vary**: how much a solid colour's cells
  differ in shade. With the music: **Burst** (a kick throws the cells out from the middle, spinning;
  **Return**: how fast they spring back), **Flip** (a kick sends a wave along the stroke that turns
  cells over like cards), **Swell** (the bass grows them into the gaps), **Sparkle** (the hi-hats
  flash a few) and **Wobble** (their corners sway; strings swing). The colour rules work as on any
  layer: *along* runs the gradient along the stroke cell by cell, *across* alternates cells,
  *random* and a palette give each its own. The cells undo with their stroke, stay where you drew
  them when it flows, and are a few clean filled paths (or lines, for mesh) in the SVG. Brush Cost
  lists a cells layer that moves (it is laid out again every frame the music moves it) and one cut
  very fine. A stroke has at most 3,000 cells.

  **Five cells examples**: **Shatter Pane** (draw round an area: a pane of glass in shards that
  burst on the kicks), **Cell Weave** (a swaying voronoi mesh, like veins under a microscope),
  **Mosaic Ribbon** (hexagon tiles in the palette strip's colours that turn over on the kicks),
  **Tile Run** (Cairo tiles from your first colour to your second, swelling on the bass and glinting
  on the hats) and **String Lattice** (a lattice of strings that vibrate with the notes).

- **Contours: lines traced over the stroke.** A **contours** layer draws fine lines over a band
  **Band** pixels wide along the stroke (or, with Fill on, inside the loop). **Field** says what the
  lines trace: *lines* (straight lines across the band, turned by **Angle**), *rings* (round the
  stroke's middle), *follow* (lines that follow the stroke, like echoes of it) or *ridge* (a hill
  along the stroke, or inside a loop, drawn like a survey map). **Spacing**: the space between the
  lines; **Width**: how thick they are; **Rough**: rough ground under them; **Index**: every this
  many lines a heavier one. **Moire** lays a second set of lines on top, turned and stretched this
  much: where the two sets cross, big interference waves appear, and the smallest movement of the
  top set sweeps them through the band. **Sway** (the bass turns the top set), **Snap** (a kick
  stretches it) and **Drift** (it turns on its own) move it. For all fields: **Push** (a kick steps
  the lines out: rings outward, follow and ridge lines away from the stroke), **Roll** (they roll
  out steadily, faster when the music is loud) and **Swell** (the bass draws them in). The colour
  rules: *along* changes colour along the stroke, *inward* from the stroke out, *across* and the
  others line by line. The lines are whole joined lines in the SVG, undo with their stroke, and
  Brush Cost lists a contours layer that moves (it is traced again every frame the music moves it)
  and one with very many lines.

  **Four contours examples**: **Interference** (fine lines with a turned set on top, sweeping with
  the bass), **Ripple Rings** (draw round an area: rings that step outward on the kicks and
  ripple), **Survey Map** (a ridge with index lines, rough ground and the bass swelling the hill)
  and **Echo Lines** (lines following the stroke out, rolling away with the music).

- **Path shapers.** On the **Path** row, past Smooth, Jitter, Wave and Taper: **Route** (*free*
  as drawn, or straight runs at *45* or *90* degrees like circuit traces), **Grid** (snaps the
  path to a grid this many pixels), **Scrawl** (loops scribbled along it), **Scope** (the live
  waveform in the path, like an oscilloscope), **Comb** (the spectrum as teeth along it, low notes
  at the start), **Glitch** (the path cut into slices that jump sideways on each kick) and
  **Slice** (how long they are). They shape the path every layer is laid along, so a ribbon, lines
  or cells all follow the route or the waveform. Scope, Comb and Glitch move the stroke with the
  music, so Brush Cost lists them.

  **Six path examples**: **Circuit Run** (two traces in 90 degree runs on a grid), **Diagonal
  Trace** (straight and 45 degree runs), **Scrawl Pen** (a pen that scribbles loops),
  **Oscilloscope Line** (the waveform in the line), **Comb Edge** (the spectrum as teeth) and
  **Glitch Line** (slices that jump on the kicks).

- **Strands and copies.** Also on the **Path** row: **Copy kind** and **Copies** draw the whole
  stroke again: *mirror* (across the canvas middle: 1 left-right, 2 up-down, 3 both), *kaleido*
  (turned round the canvas centre), *spin* (round the stroke's own centre, turning by **Turn**
  degrees a second and **Kick turn** on each kick) or *row* (stepping on by **Row step** at **Row
  angle**, each **Row scale** bigger or smaller). Copies are part of the stroke: one undo takes
  them all, and Brush Cost counts them. **Crawl** makes an inchworm: only that much of the stroke
  shows, and it inches along it on the kicks (**Inch** how far). **Crawl as** picks how it moves:
  **inch** on the kicks, **glide** on steadily in time with the tempo (Inch a beat), **bounce** to
  the end of the stroke and back, or **comet**, a glide that is thin at the tail and full at the
  head. The examples Glide Line, Bounce Line and Comet Trail show each. On a lines layer, **Fray** lets
  the strands drift apart and sway with the music, like silk.

  **Seven examples**: **Mirror Ink**, **Kaleidoscope**, **Spin Petals** (petals spinning round the
  stroke, kicked on by the beat), **Echo Row** (the stroke repeated, each smaller), **Inchworm
  Line**, **Silk Strands** and **Pulse Beads** (beads that swell on the kicks).

- **Emit: particles thrown off the stroke.** An **emit** layer throws marks off the stroke and lets
  them fly. **Emit on**: *kick*, *snare*, *hats*, *beat* (any of them), *drawing* (from the pen
  while you draw) or *steady* (all the time, more when the music is loud). **Particles**: *dots*,
  *sparks* (streaks along their flight, **Stretch** long), *stamps* (the layer's **Shape**, turned
  by **Spin**) or *puffs* (faint soft clouds that build up into smoke where they overlap). **Aim**:
  *out* from the stroke, *up*, *down*, *along* the way you drew, or *any*. **Amount** (a hit) or
  **Rate** (a second, for drawing and steady), **Speed**, **Fan** (how wide around the aim),
  **Gravity** (below 0 they float up), **Drag**, **Swirl** (a drift like smoke), **Life**,
  **Size**, **Size vary**, **Grow** (bigger, or below 0 smaller, over their life), **Fade** (they
  fade out over their life; at 0 they shrink away instead), **Settle** (how many stay where they
  stop, as marks of the stroke: ink, stipple, glitter that lands) and **Twinkle** (the hi-hats
  flash some of them). Colours: *along* by where on the stroke a particle was born, *inward* young
  to old, *random* and the palettes each its own; with Fade on, the colour runs over each
  particle's life (a spark from your first colour to your second). The particles are the stroke's
  own: one undo takes them all, and they are plain shapes in the SVG. A stroke keeps at most 1,500
  flying and 4,000 settled a layer. Brush Cost says about how many fly at once.

  **Seven emit examples**: **Spark Burst** (sparks off a line on every kick, falling and fading),
  **Glitter Fall** (glitter shaken off on the hats that glints and settles), **Smoke Trail** (smoke
  rising off the stroke), **Ink Bleed** (ink blotting from the pen as you draw), **Fairy Lights**
  (bulbs along a wire, twinkling on the hats), **Star Stamp** (stars spun off on the kicks) and
  **Stipple** (fine stipple gathering round the stroke while the music plays).

  **Six flow examples** come with Brush Lab, each made only from the options above, so open
  one in the Lab to see how it's done, then make it yours:
  - **Ink in Water**: Canvas fluid. The pen stirs the water and the ink swirls in it, tapering,
    with a gradient along the stroke. It settles after 7 s.
  - **Smoke Ribbon**: Rise with Detail 2. Two thin see-through lines rise and curl like smoke,
    then settle after 9 s.
  - **Whirl Dots**: Whirlpool. The dots whirl round the stroke's middle, while a still line (Follow
    0) stays where you drew it.
  - **Wisp**: Turbulence, Detail 3, Strength wired **Live** to *Bass*, Flow time *Never*. It
    drifts for ever and surges on the bass. It's the dear one on purpose: Brush Cost shows why,
    and how to make it cheaper.
  - **Bottled Storm**: Canvas fluid, Walls: Edge and shapes, Bounce 60, Strength wired Live to
    *Bass*, Flow time *Never*. Draw a box first (an outline with any brush), then draw this inside
    it: a storm in a bottle that churns with the music.
  - **Kick Bottle**: a wide ribbon whose width is wired Live to the *Kick* (x3 on a kick, back
    in 180 ms). Draw a box with it, then Bottled Storm (or any Canvas fluid brush with Walls:
    Shapes) inside: each kick the walls swell and slosh the storm.

  **Three Pulse examples**:
  - **Kick Speaker**: a filled shape with Pulse 70, wired Live to the *Kick* (-0.6 .. 1, decay
    250 ms): it thumps the ink away on every kick and breathes it back in between.
  - **Black Hole**: a filled shape in your second colour with Pulse -60, wired Live to the
    *Bass*: it swallows the ink as the bass swells.
  - **Drift Ink**: Canvas fluid ink that never stops flowing (Walls: Edge and shapes), so there
    is always ink for the speakers to move. Draw a few lines of it, then a speaker in the middle.

  **Three Ripple examples**:
  - **Tide Lines**: how hard you press decides what a stroke is. Draw long lines lightly and they are
    water; press hard and draw a small circle, and it is a stone that beats with the music and rocks
    the lines round it. Your pen ripples them as you draw. With a mouse, use Ripple Speaker instead.
  - **Ripple Speaker**: a filled shape with Ripple bass and Ripple kick at 50. Draw a few lines of
    Drift Ink, then this in the middle.
  - **Water Pen**: ink that floats, with Ripple pen at 50: each line you draw rocks the ones before.

  **Two Driftwood examples**:
  - **Log**: a heavy ribbon (Weight 70, Spin 40) that floats for ever and turns slowly.
  - **Pebble**: a light, bouncy filled shape (Weight 20, Spin 80, Bounce 70). Draw a handful
    round a Log, then stir Drift Ink round them and watch them jostle.

  **Two Flag examples**:
  - **Banner**: a wide (22 px), stiff ribbon held at its start, its Wind wired Live to *Bass*
    (x0.6 to x2.5): it streams out in long slow waves and snaps out on the kick.
  - **Streamer**: a thin (3 px), silky ribbon with lots of Flutter: draw a handful side by side
    and they ripple like ribbons on a fan.

  **Four shading examples** (Shading, below; they need *Draw with: Graphics card*):
  - **Chrome Ribbon**: a Metal ribbon, Depth 60, its Depth wired Live to *Bass* (x0.6 to x1.4):
    the chrome swells with the bass.
  - **Glass Ink**: Ink in Water's canvas fluid with a wide Glass ribbon: glass that swirls in the
    water and bends the strokes under it.
  - **Pulse Lines**: three thin Flat lines with Travel 80, Travel wired Live to the *Kick*: a light
    runs along them on the beat and flashes on every kick.
  - **Oil Ribbon**: an Oil slick ribbon, Depth 50 wired Live to *Bass* (x0.6 to x1.4): the film's
    bands widen with the bass while they swirl.

  Fills (Loop and Tap) don't flow yet. The output stays vector: a flowed stroke is the same
  strokes and shapes, moved.
- **The key options first:** the Path and each layer show the options most brushes of that kind
  use (a dots layer: Spacing, Size, Scatter, Opacity). **More Options (12)** at the bottom shows
  the rest, and **Fewer Options** hides them again; the Lab remembers which you like. An option you
  have changed, wired or pinned always shows, so nothing that matters is ever hidden. Every family
  lists its options in one order: its own first, then Width, Tint, Gradient start, Opacity, Move,
  Grain, Follow, Depth, Travel, Pulse and Reach. A slider's name carries its unit:
  *Spacing (px)*, *Spread (°)*, *Gradient start (%)*, *Life (ms)*.
- **Layers** (up to four) are what the stroke lays down. The list reads like a layers panel: the
  top row is drawn last, over the others, and Layer 1 is the bottom row. Each row shows its marks
  and its colour (for example *Layer 2: ribbon, Secondary*). **Add layer** (on top), **Duplicate
  layer** (a copy just above, with its own copies of the wires), **Move up** (drawn later, over the
  layers below it) / **Move down** (drawn earlier, under) and **Remove layer** sit under the list;
  settings and wires go with the layer. Two layers along the same line: the one higher in the list
  is the colour you see. Strokes already drawn keep their order. The **light bulb** on each
  layer's row switches it off (the bulb goes dark, the row says *(off)*) and on again; a layer
  that is off draws nothing in the strokes you draw next. It is saved with the brush, and a
  variation can switch a layer on or off (keep a spare layer in the brush, and let *Up tempo*
  bring it in). A layer is a **ribbon**, **lines** (1-8 side by
  side), **dots**, or **stamps** (a star, circle, triangle, diamond, spark, or any SVG or PDF you
  added with *Add Shapes*, plus a **bar** and a **square** that make blocky swaths), or **grow**
  (branches that grow out of the stroke, below), **cells** (the stroke cut into cells, below), **contours** (lines traced over the stroke, below) or
**emit** (particles thrown off the stroke, below). Each layer has
  a **Colour** rule: *Primary* (your colour), *Secondary* (your second colour), *across* (centre
  to edge, or the two in turn), *along* (start to end), *spectrum*, a *palette*, *tint*, or
  **Colour alternate 1** / **Colour alternate 2**: the layer's own two colours (the same two squares
  as *Two colours*), drawn solid, so layers can use four colours between them.
  **palette strip** takes the colours in the bottom colour bar's palette strip, as they are when
  you draw, so loading another palette (the Colour Palette window's *Use*) recolours the strokes
  you draw next; *palette Name* takes a saved palette from the Colour Palette window. With either,
  a **Pick** box appears: *order* takes the colours in turn (a shape or ribbon is one mark, so it
  takes the first), *random* gives each stroke (or each dot or stamp) one of the palette's colours
  at random, exactly, with no blends between them. The built-in example **Leaf** uses it: every
  leaf is a different colour from your palette.
  **Follow shape** cuts a shape, ribbon or fill into rings that follow its outline, from the edge
  (the first colour) to the middle (the last), each the same depth, so a C stays a C all the way in
  and a shape that pinches splits into two middles. **Steps** on the toolbar sets how many rings (32
  looks almost smooth). The rings are worked out when you lift the pen. On lines, dots and stamps it
  works like *across*.
- **Nib** (dots): dots are round until you draw their shape. **Draw nib...** opens the nib
  editor. The box is one dot's **Size**, and the stroke runs left to right through its middle, so
  the shape turns with the stroke (*Stretch* still stretches it, *Rough* still roughs each one up
  differently, and both can be wired to the music).
  - Click to add a point after the selected one; drag as you click to pull out a curve. Drag a
    point or its handles to move them (hold **Alt** to move one handle alone). Double-click a point
    to make it smooth or a corner; right-click it or press **Delete** to remove it.
  - **Start from** a **Circle**, or a **Polygon** of 3-12 sides (**Star** pulls every other corner
    in).
  - Up to **five shapes** (the buttons along the top; **+ Shape**, **Remove**). **Randomize** adds a
    copy of the shape shown with its points moved by **Amount**: build a family of slightly
    different nibs in a few clicks. With two or more shapes, the layer's **Pick** sets how the dots
    use them: in **order** or at **random**.
  - **Import SVG...** brings in shapes from an SVG (curves stay curves); **Export SVG...** saves the
    nib as an SVG, one path per shape.
  - Every change shows in your next stroke at once. The nib is saved inside the brush file, so a
    brush you send to a friend brings its nib, and a variation can have its own nib. **Round dots**
    goes back to round.
- **Gradient** is the colours *across*, *along*, *tint* and *random* run through: **Primary +
  Secondary** (your two colours, as they are when you draw), **Two colours** (two of the brush's
  own, saved with it), or a palette from the Colour Palette window. With **Two colours**, two
  squares appear: click one for Kinseam's colour drop-down (the colours, the eye dropper and the
  full selector), or right-click it to copy in your Primary or Secondary colour.
- **Gradient start** (0-100, shown for *across*, *along* and *Follow shape*) holds the first colour until that far
  along, then blends to the last colour by the end: at 60 the first 60% is solid and the blend
  happens in the last 40%. Wire it (say Bass, Live) and the blend slides with the music.
- **Shading: Metal, Glass, Oil slick and Travel.** Each layer has a **Shading** box:
  - **Flat**: plain colour, as always.
  - **Metal**: a chrome bevel. The light glints along the edges that face it, and swings with
    the music. **Depth** (0-100) is how wide the rounded rim is: from 2 pixels (a sharp edge) to 32
    (a deep, rounded one). Inside the rim the stroke is flat on top. A stroke narrower than two
    rims becomes a round tube, so thin and wide strokes are lit the same way.
  - **Glass**: see-through. Strokes under it show through, tinted with the layer's colour, bent
    at the edges, and they ripple on the kick. Glass bends everything under it, strokes drawn
    later included. **Depth** works as for Metal.
  - **Oil slick**: the bevel with the rainbow of oil on a wet street over the stroke's colour.
    The colours run in bands along the rim and swirl across the top; **Depth** sets how wide the
    bands are. The Effects window's **Film** and **Film Swirl** (below) change the palette and how
    the bands drift, and the bass pushes them.
  - **Travel** (0-100, any shading, Flat too): a light runs along the stroke on the beat, start to
    end. Wire it to the *Kick* and it flashes brighter on every kick.

  The Effects window's **Stroke light** settings light them all (below). Shading is drawn by the
  graphics card: it shows on screen and in Spout/Syphon with *Draw with: Graphics card*, and the
  Lab says so when the card is off. On the processor, in saved pictures and in SVG/PDF, shaded
  strokes are Flat: the output stays vector. One shaded stroke or three hundred cost the card
  nearly the same.
- **Tint** places the colour between your first colour (0) and your second colour (100). Wire
  Tint to the music and the colour follows it: quiet parts in your first colour, loud parts in
  your second.
- **+ wire** ties a setting to something that moves it: the pen (**Pressure**, **Speed**, **Tilt**,
  **Along** the stroke), the music (**Bass**, **Kick**, **Hat**, **Level**, the tempo **Waves**,
  **Build**, **Drop**, **Breakdown**...), **Age**, chance (**Random**, **Noise**), or a random
  that jumps on the music (**Kick random**, **Beat random**, **Snare random**, **Hat random**,
  **Bar random**: every mark gets a new random amount on each hit; Live keeps rolling, Ink keeps
  the roll each part was drawn on). The wire
  multiplies the setting by a number between **x** (input at 0) and **to** (input at 1). Up to
  four wires per setting.
- A wire that is **Live** keeps moving the stroke with the music after you draw; one that isn't
  (**Ink**) is decided as you draw and then stays. **fall ms** makes a hit (a kick) fall away
  smoothly.
- **Save** keeps the brush as a small text file in the **Brushes** folder, next to Songs and
  Scenes. Send the file to a friend and it shows up in their brush list. Saving a built-in keeps
  your version; **More > Delete** brings the original back.
- **More > Update picture** draws the brush's picture in the brush list again, and one for each of its
  variations, from the brush as saved, in your colours and palette strip as they are now: choose the
  colours you want it to have first. (A colour too dark to see there is drawn light, and what the
  music does doesn't show in a still picture.) A new brush gets its picture the first time you save it;
  after that, saving leaves the picture alone, so quick tweaks in a show never stop to draw one.
  Update the pictures when you have a moment. They are kept in **Brushes/Pictures** (the
  built-in brushes' are drawn once, the first time Kinseam opens, in **Brushes/Pictures/Built-in**).
- On the brush itself, **Size** scales the whole brush and **Reaction** turns all its Live wires
  up or down (0 holds every stroke still). Both work with MIDI, Modulation, presets and Scenes.
- Strokes with Live wires cost nothing while what they show stays put: a stroke is worked out
  again only when one of its Live wires has moved (more than a fifth of a percent) since it was
  last drawn, so in a quiet break the canvas rests. Random and Noise wires keep their strokes
  moving all the time. The strokes that do move are worked out side by side on the processor's
  cores (**Performance > CPU cores**), then put on the canvas in order, so they look exactly as
  they would on one core. The frame report (**kinseam-perf.txt** in the Kinseam folder) says how
  many strokes were worked out again each second and how many rested.
- Moving strokes share each frame by time, so heavy brushes can't stall the canvas. Kinseam times
  how long each stroke takes to work out. A heavy one (a big Cells or Contours stroke can take
  a tenth of a second) moves a few times a second, not every frame, and while you draw one its
  stroke catches up a few times a second and fully when the pen lifts. Each frame gives the
  moving strokes only part of its time: when frames run late that part shrinks, and it grows
  back when they're on time. Strokes that wait keep their shape and go first next frame. So a
  canvas full of heavy live strokes moves a little more coarsely, but the pen and everything
  else stay smooth.
- If Kinseam ever stops taking your pen, mouse or keys, **kinseam-input.txt** in the Kinseam folder
  says where the presses stopped: whether Windows sent them, whether Kinseam took them, and what was
  in the way. It counts presses; it never notes which keys, or where you drew.
- If the drawing ever stops for a moment, **kinseam-stalls.txt** in the Kinseam folder notes it:
  any moment the drawing was held up for more than about a tenth of a second, what held it up,
  and the brush in use.

#### Pins and variations

**Pins** put the settings you reach for on the toolbar. In the Brush Lab window, right-click a
setting's name and choose **Pin to the toolbar** (up to 8). They show on the Brush Lab brush's
toolbar as sliders named after the setting (*Width*, *L2 Size* when the brush has more than one
layer): pins 1 to 4 always, 5 to 8 behind **More pins**. With the Properties panel open (on the
right), the pins and the **Variation** list sit at its top in a gold-edged **Dashboard**, with
larger sliders and all eight pins, above **All settings** (the rest of the brush's controls); a
Brush Lab brush with no pins shows how to add one there. The pinned settings also show in a row
under the Lab's top bar, where **<** and **>** reorder them and **x** unpins. Moving a pin changes
the strokes you draw **next**; strokes already on the canvas keep their look (Reaction still moves
every Live stroke). Pins are ordinary toolbar sliders, so MIDI learn, Modulation, presets, Scenes
and Songs all work on them. Every brush that comes with Kinseam has two to four pins already.

**Fill in the Brush Lab.** The **Path** page has the brush's own Fill (off, loop or tap) and, under
it, **Fill angle**, **Rows**, **Gap**, **Outline** and **Steps**. Tick **own** to give this brush a
value of its own, saved with it; without the tick it uses whatever the toolbar says. Picking the
brush puts its values on the toolbar, and picking another one puts yours back.

**Variations** are named versions of one brush: an *Up tempo* and a *Smooth jazz* of the same
ribbon, say. A variation keeps only what it changes from the brush (its **Base**): settings,
colours, gradients, alternates, textures, shapes, styles, wires, pins, Fill and toolbar values. It
never adds, removes or changes layers; do that in Base and every variation follows.

- **In the Brush Lab window**, the **Variation** list in the top bar picks Base or a variation to
  edit, and offers **New variation...** (starts from what the Lab shows), **Rename variation...**
  and **Delete variation**. A setting the variation changes has a **gold dot**; right-click its
  name and choose **Use the base value** to drop the change. Layer buttons are greyed out in a
  variation.
- **On the toolbar**, the Brush Lab brush gets a **Variation** list (once the brush has one).
  Switching resets any pin you moved to the variation's value.
- **In the brush list**, click a variation to draw it (click the brush's own name to go back to
  its Base), right-click it to **Rename**, **Save current
  settings here**, **Learn MIDI pad...** or **Delete**. **+ Save as variation...** keeps how the
  brush draws now (its toolbar values and any pin you moved) as a new variation. A brush that has
  presets offers **Turn presets into variations** (right-click the brush): after you say yes, each
  preset becomes a variation of the same name with its toolbar values, and its MIDI pad moves to
  the variation. The presets stay.
- Scenes and Songs remember the variation like any other toolbar setting, and Claude can pick one
  with *select_brush*.
- The brush file keeps its variations as extra lines (`[Up tempo] L1.width = 20`); a Kinseam
  without variations opens the file as its base.

#### Brushes made of nodes

![The node view, with Night Vine](manual/node-view.png)

A Brush Lab brush can also be made of **nodes**: boxes joined by wires, where almost anything can
drive anything. In the Brush Lab press **New...** and choose **Nodes**.

**New to nodes?** [Your first node brush](NODES.md#your-first-node-brush) makes one in ten small steps, with pictures. The same
page says what [every node](NODES.md#what-plugs-into-what) does, what plugs into it, and what each of its settings is for.

To see how one works, pick
one of the 68 that come with Kinseam (they have a small icon of three joined dots in the list). Ten to start with:

- **Night Vine**: a stem whose branches carry stars at their tips; the kick opens the stars.
- **Kick Mirror**: your line repeated round the canvas, with dots that the kick throws out.
- **Colour Play**: a ribbon that changes colour as you press and brightens on the kick, under stamps in
  palette colours. The ribbon's colour is pinned.
- **Pressure Drives Everything**: one signal, the pen's pressure, in many settings at once.
- **Ladybugs**: an SVG drawing walking along a stem, growing a little on the kick.
- **Stained Glass**: a mosaic of Cells along your line. Press harder for a wider band; the hats make it
  sparkle and the kick shakes it apart. It is heavy: one stroke can already slow Kinseam down, so leave it out of a show.
- **Contour Map**: draw a loop and it becomes an island, with Contours from the coast to the top. The bass
  pushes the lines out.
- **Fireflies**: Particles drifting off a thin line, and sparks that fly on each kick.
- **Rose Window**: a ribbon and diamonds turned round the middle of the canvas by Repeat marks.
- **Meadow**: made from two groups, Stem and Flowers. Double-click one to see what is in it.

Another 21 are under **Happy accidents**, further down, and 37 are [the old brushes as nodes](#the-old-brushes-as-nodes).

How a brush is put together, from left to right:

- **Signals** (yellow) are numbers from the pen or the music. Plug one into any setting and it
  turns that setting up and down: Pressure into Taper, Kick into Size.
- **Paths** (teal) start at **Pen path**, the line you draw, and bend, copy or branch it.
  **Points** are places along a path, and **Marks** (orange) are what is drawn: ribbons, lines, dots,
  stamps and shapes.
- **Colours** (purple) go into a Layer. A signal works there too: it blends between the two swatches.
- A **Layer** gives marks their colour, and plugs only into the **Brush**, the last node. Layers
  number themselves in the order you connect them; **Order** on the Brush says whether the first is
  at the back or in front, or lets you arrange them by hand.

Working with them:

- **Add node**, the gold button at the top left, has every node, by kind, and a search. **Drag** one out of the list,
  onto the canvas or right onto a wire, or click it. Or **double-click** the canvas and type its name.

![The Add node list, open](manual/node-add.png)

- **Drag from socket to socket** to connect. While you drag, the sockets it can go to stay bright.
  If two can't be joined, Kinseam says why and nothing changes. Let go on empty canvas to choose
  from the nodes that would fit.
- **Right-click** a node to delete, copy, duplicate or disconnect it, a wire to pin or disconnect it, a
  setting to put it back. The Pen path and the Brush always stay.
- **Pin to properties** (on a wire, a setting or a colour) puts a small pink tag in the wire. The signal goes
  straight through it, and its slider or swatch shows in the panel on the right and on the toolbar, where MIDI,
  Modulation and Scenes can move it. Pins move every stroke of this brush, the ones already drawn
  too; set the pin's **Affects** to *New strokes* to leave those alone. With *As drawn* you can turn the slider, or its MIDI
  knob, **while you draw**, and the line changes from there on: thin at the start, wide at the end. Canvases and living SVGs keep those
  turns; Songs and Clips don't. A brush has at most eight sliders.
- **Move around** by dragging with **Space** or the **middle mouse button** held, and zoom with the wheel.
  **F** shows the whole brush. (Dragging the empty canvas on its own now selects, see below.)
- The **test stroke** on the right shows the brush with the music that is playing. Draw on it to try
  your own line. The nodes that cost the most say so underneath.

**The panel on the right** follows what you do.

![One node clicked: the panel says what Grow does, what it is wired to, and what the setting under the pointer is for](manual/node-one.png)

- **Click a node** and it says what the node does and what it is wired to, with all its settings. **Up to this node** shows the
  test stroke as it is at that point; **Whole brush** the finished one.
- **Point at a setting**, on a node or in the panel, and the box at the bottom says what it is for.
- With **nothing selected**, or the **Brush** node, it shows the whole brush: the picture the brush list has (**Update picture**
  draws it again) and everything you pinned.

**Keeping it readable.**

- A node shows the settings you need most. The rest are under one line, such as **3 more settings**: click it to open or fold
  them. What you changed or wired is always in sight. A wire held over the line opens it.
- **Tidy** lines the nodes up from left to right, with room for their wires. It only happens when you press it, and one
  **Undo** puts everything back. With a group open, it tidies that group. The brushes that come with Kinseam are tidied already.
- Nodes **snap to the grid** behind them. Hold **Alt** to place one freely, or right-click the empty canvas and untick **Snap to grid**.

**What the pen can do.** Under **Signals > Pen**, besides Pressure, Speed, Tilt and Along:

- **Pressure curve** is pressure fitted to your hand. **Feel** *soft* lets a light touch go far, *firm* wants a real
  press. **Full at** is how hard a press counts as all of it. It hears light touches that plain Pressure doesn't.
- **Press attack** is how suddenly you press, like hitting a drum pad: a stab is full, a soft landing hardly
  anything. It counts around the spot where you pressed, or, with **Counts for** *the whole stroke*, the way the
  pen landed sets all of it. Lower **Full at** if you have to hit too hard.
- **Dwell** is how long the pen rests in one place. It grows while you hold still and stays afterwards. **Full
  after** is how long a rest it takes, **Spread** how far along the line it reaches.
- **Stroke direction** is which way the line is heading. As it comes, down is full and up is nothing: thick
  downstrokes, thin upstrokes. **Toward** picks another way (0 up, 90 right, 180 down, 270 left), **Within** how far
  off it still counts, and **Counts** *both ways* makes a flat nib.
- **Lean direction** is the same for the way the pen leans, on tablets that report tilt.

With a mouse, Stroke direction and Dwell work as they do with a pen. Pressure curve counts as full, every stroke
lands hard, and Lean direction gives the middle. A setting wired to one of these goes down to nothing when the
signal does: put a **Curve** in between to keep some, for example from 0.3 to 1.

**Changing a signal.** Under **Signals**, after the music and the pen, are the nodes that go between a signal and a setting.
The same ones are in [Puppet Layers](#puppet-layers-strokes-that-live-on-moving-parts), and do the same there.

| Node | What it does |
|---|---|
| **Remap** | Takes a signal from one range to another. As it comes, 0 to 1 becomes 1 to 5. **Past the ends** says what happens outside: stop, go on, start over or turn back |
| **Stairs**, **Glide** | Even steps instead of a smooth signal, and a smooth signal instead of a jumpy one |
| **Sine**, **Cosine** | Waves. With nothing plugged in they swing by themselves, **Waves a minute** fast |
| **Step** | Nothing below **Edge**, all of it from there up |
| **Min**, **Max**, **Clamp** | The smaller of two, the bigger of two, and never outside two limits |
| **Absolute**, **Divide**, **Power**, **Remainder** | The rest of the sums. Math has multiply, add and subtract |
| **Compare** | On while A is above B, below it, or close to it |
| **Logic** | On with both, either, only one, neither and so on |
| **Switch** | Lets one of two signals through; a third says which |
| **Toggle**, **Count**, **Hold** | They wait for hits. Over on one and back on the next; up a step with each; keep what there was at the last |

Where a node has an **A** and a **B**, **B by hand** is its slider for B, for as long as nothing is plugged in there.

**Several nodes at once.** Select a group of nodes and they move, copy and go together.

![Night Vine with a box drawn around part of it: the nodes it touches light up](manual/node-select.png)

- **Drag a box** on the empty canvas: every node it touches is selected. **Ctrl+click** a node to add it,
  or to take it out again (Cmd on the Mac). **Ctrl** with a box switches every node it touches.
- **Drag** any of them and all of them move. The **arrow keys** move them too, and one **Ctrl+Z** puts
  them back.
- **Ctrl+C** copies, **Ctrl+X** cuts and **Ctrl+V** pastes at the mouse, **into another brush too**: copy the
  nodes, pick the other brush, paste. **Ctrl+D** duplicates them in place.
- The wires between copied nodes come along. If the **Pen path** was in the selection, the copies follow
  this brush's Pen path; if the **Brush** was, their layers plug in on top of the ones already there.
- A brush can have 8 pins and 200 nodes. When a paste would go over, nothing is pasted and Kinseam says
  why. Layers past the 16th are pasted but not plugged in.
- **Right-click** the group for the same things, or to show and hide its previews (**P**). **Delete** removes
  them, **Ctrl+A** selects everything and **Esc** nothing.

**Groups.** Fold a part of a brush into one box, and keep it for other brushes.

![A group folded into one box, and the same group open on its tray](manual/node-group.png)

- Select some nodes and press **Ctrl+G**, then type a name. The wires that crossed the edge plug into the
  box. The brush draws exactly the same.
- **Double-click** the box (or press **Enter**) to open it on a tray, right where it is. Everything works as
  usual in there, and a node you drop on the tray joins the group. Double-click the tray's title, or press
  **Esc**, to fold it.
- **Right-click > Show on the front** picks which settings show on the folded box. With the group open you
  can also right-click a setting and tick it.
- **Right-click > Save group** puts it in the **Add node** list under **My groups**. Drag it from there into any
  brush. Each one is a **copy**: change one and no other brush changes. If My groups already has
  another one of that name, you choose: **Replace** it, or **Keep both**, and this one gets a number.
- **Ctrl+Shift+G** takes a group apart; its nodes stay where they are. A group can't hold another group,
  the Pen path or the Brush.

**Previews.** A preview is a tiny picture above a node: what the brush has made up to there, drawn on
the test stroke. They are off until you want one.

![Ladybugs with every preview open: the kick, the wave, the points, each layer and the whole brush](manual/node-previews.png)

- **Right-click a node > Show preview**, or select it and press **P**. **Hide preview**, or **P** again,
  closes it. Right-click the empty canvas to **show or hide all previews**.
- Paths are lines, points are dots, a **Layer** is shown on its own and the **Brush** shows everything.
  Pressure and other signals of the pen are a line along the stroke; Kick and other live ones are their last
  4 seconds. Colours are a strip along the stroke.
- **Draw on the test stroke** and every preview follows. A node that isn't connected to the Brush yet has
  one too, so you can see what it does before you wire it in.
- A preview needs room, so the nodes below it move down. That is only on the screen: close it and they
  are back where you put them.
- Which ones are open is saved with the brush. They are never on the canvas or in what you send out.
- Previews wait for your drawing: on a heavy brush they move more slowly, and with the Lab closed they
  do nothing at all.

**Your own SVG.** The **My SVG** node (under Marks) puts your own drawing on every point, so plug
**Points along**, **Scatter** or **Grow**'s Tips into it, and its Marks into a Layer.

![Ladybugs in the node view, and a stroke drawn with it](manual/node-svg.png)

- Click its **Choose SVG file...** row, or **drop an SVG** on the node. Dropped on the empty canvas,
  a file becomes a new My SVG node. Files from Illustrator, Inkscape, Figma and Affinity all work.
- **Colours: File** draws it in the colours it was made in. Shapes with no colour in the file, and
  gradients, take the Layer's colour. **Layer** draws all of it as one shape in the Layer's colour, so
  a Palette or a Gradient can give each drawing its own.
- **Angle** turns it with your line (its right side leads) or keeps it **Upright**. **Size** and
  **Turn** take signals like any other setting: try Kick into Size, or Random into Turn.
- Outlines are drawn as shapes. Text, pictures, dashes, filters and masks are left out, and Kinseam says so:
  turn text into outlines before you save the file (*Convert to curves* or *Object to Path*).
- A drawing can have up to 600 shapes and 20,000 points, in a file up to 2 MB. More than 64 colours
  are joined to the nearest. The simpler the drawing, the more of them a stroke can hold.
- The brush **keeps its drawing**: you can move or delete the file, and the brush still works on
  another computer.

**Fill.** The **Pen path** node says what your pen does:

- **Draw** is a line, as always. **Close the loop** joins its ends when the pen lifts. **Tap to fill** takes
  the area enclosed by lines already on the canvas: tap inside it. **Gap** is how wide an opening still counts
  as closed.
- Then choose what goes inside: **Shape** paints it, **Fill lines** hatches it, **Points in an area** puts dots,
  stamps or your own SVG in rows, and **Cells** and **Contours** (with **Fills** on *Inside*) fill it with tiles
  or map lines.
- **Fill lines** has **Rows**, **Angle** and **Wave**, and all three take wires. Plug **Bass** into Wave and the
  hatching bends with it.
- **Shape** can lay a Ramp across itself: turn **Blend** to *Across it*, and set its **Angle** and **Steps**.
  **While drawing** on *A line* shows a line until you let go, then fills it.
- **Points in an area** has its own **Rows**, and **At the edge** cuts marks off cleanly where the area ends.
- Two Pen paths in one brush, one that closes and one that draws, give you a fill with its outline on top.
  Fills don't flow, so Flow does nothing to them.

**Colours that swap on the beat.** The **Alternate** node (under Colours) gives marks two colours in turn. Set its
**Swap on** to *Beat*, *Bar*, *Kick* or *Snare* and the two change places every time, on the strokes you have
already drawn too, all of them together. Turn **Every** down to 0 and the whole layer has one
colour at a time, so a Ribbon flips from the first to the second. Plug other colour nodes
into **First** and **Second** to swap those instead.

The **Ramp** node has **Swap on** too, and so does every layer of a slider brush, under its Colour. *Primary* and
*Secondary* change places, and so do *Colour alternate 1* and *2*; a gradient runs from its other end. Palettes and
the rainbow have no two ends, so they don't have it. **Convert to Nodes** keeps it.

**Swap fade**, just under it, is how long the colours take to fade into each other, up to 1000 ms. At 0 they swap
at once. Safety guidance for people with photosensitive epilepsy is to stay under three flashes a second.
Swapping on *Beat* or *Bar* stays under that at normal tempos, but a roll of kicks or snares may not, so give *Kick*
and *Snare* a fade when an audience is watching. A new hit in the middle of a fade turns it round, so it never jumps.

**Ping pong.** The **Ramp** node, and **Gradient** in a slider brush, can run there and back: first colour, last
colour, first again, up to four times. It works along, across and inward. It is made of flat steps, so it
exports cleanly to SVG and PDF; turn **Steps** up to make it smoother. Marks that take the colours in turn, and a
Shape's outline, don't change.

**Slide** makes a ping pong travel, on finished strokes too. It is just under **Ping pong**, and shows once that
is on.

- *Time* moves it steadily, *Beat* a step on every beat, and *Bass* or *Kick* push it: the louder, the faster.
- **Slide way** is *one way*, like light running along the line, or *back and forth*. A ping pong ends where it
  began, so there is never a seam.
- **Slide sync** is *each its own*, where a stroke starts to slide when you draw it, or *in step*, where all
  strokes with the same Slide, way and speed show the same place at the same time. They can be from different
  brushes. With a wire on Slide speed, only strokes of that same brush keep step.
- **Slide speed** is how much of one there-and-back it travels each second, or on each beat, in percent. 25 on
  *Beat* comes round once a bar in 4/4. Below 0 it runs towards the start. It has wires like any slider.
- It never does more than two there-and-backs a second, which keeps it under the three flashes a second that
  safety guidance asks for.

A stroke with Slide is redrawn as it moves. On a full canvas *Beat* is the lightest: it rests between steps.

**Living parts.** Four nodes keep moving with the music after you let go. They are under **Paths** and
**Marks**, and plug into a Layer like anything else:

- **Grow** branches out of your line: needles, roots, threads, lightning bolts, circuit traces or cracks. Turn its **Speed** up and it
  grows while you watch, faster on the beat. Its **Marks** output is the finished branches, with a glow on
  the kick; its **Path** and **Tips** outputs still take other nodes, as in Night Vine.
- **Cells** cuts the stroke into a mosaic: triangles, hexagons, bricks and more. They breathe, turn and sparkle.
- **Contours** traces lines over it, like a map. They roll outward and step on the kick.
- **Particles** are thrown from your line, on the beat or steadily, and fade, fly on or settle.

Click a heading on one of these nodes (**Music**, say) to open the settings under it.

**Happy accidents.** Ten nodes for playing around, and 21 brushes that show them:

![21 brushes, one stroke each: folded ribbons, sprays, string art, shells, wings, drips, gears, tunnels and mandalas](manual/node-accidents.png)

- **Nib** (Marks) is a flat pen tip, as in calligraphy. Where the line turns past the tip's angle the ribbon turns
  over: plug in **Alternate** and its back has another colour. **Held** on *With the pen* turns the tip as you roll the pen,
  on tablets that report tilt.
- **Rays** (Marks) are straight strokes at every step: needles, bars, hatching. Make them very long and
  *Along* the line, and they become string art.
- **Weave** (Marks) sews threads: between two paths, from a path to itself (*Times*), or wherever the line comes
  close to itself (*Near*).
- **Feedback** (Marks) draws what was there a moment ago again, smaller, turned and fainter: tunnels and trails.
- **Spray** (Points) is a can of paint. Hold the pen still and it builds up. **Pattern** makes flowers or rings of it.
- **Overshoot** (Paths) flings copies of the line off itself, further where you drew faster. A slow line hardly throws.
- **Orbit** (Paths) is a point on a gear that rides along the line. Plug a **Wave** into **Start** and the gear rolls.
- **Drips** (Paths) is paint that runs down where the pen was slow or waited. Draw slowly, or stop for a moment,
  for more of them. They run for a moment and are dry; a quick line has only a few. **Tips** are their ends.
- **Travel** (Signals) sends the music along the line: a kick starts at one end and runs to the other.
- **Spectrum along** (Signals) lays the whole sound out along the line, bass at one end and hats at the other.

**Scatter** has a new **Throw** as well: any way, *along* the line or *across* it.

The brushes, with what to try:

- **Folded Nib**, **Paper Flower**: a two-sided paper ribbon, and the same one turned round the canvas. Start the flower
  near the middle.
- **Kick Spray**, **Sunflowers**, **Graffiti**: the kick bursts the spray, each flower opens to its own notes, and the paint
  runs where you wait.
- **Thrown Paint**, **Shell**, **Wings**: draw fast. The faster, the further they fly.
- **Spun Hatching**, **String Art**, **Moon Loop**, **Spider Silk**: only straight threads. Draw a loop with Moon Loop, and cross
  your own line with Spider Silk.
- **Beat Beads**, **Bass Wiggle**, **Gear Vine**: beads that swap colours on the beat, a wiggle the bass swells, and gears that roll
  along a stem.
- **Shockwave**, **Breathing Shell**: a kick, or the bass, travels down the line.
- **Sound Skyline**, **Feather Wings**, **Paper Mandala**: the whole sound along one stroke, as bars, feathers or petals.
- **Echo Tunnel**: a line that falls into the middle, with the kick running down it.

Each of these nodes has a limit, so a very long stroke thins out evenly instead of slowing Kinseam down.
**Rays**, **Weave**, **Spray** and **Overshoot** also have **Detail**: 50 draws half as many, each wider (or bigger), so the
stroke looks as full and moves more lightly. Plug a signal into it and the brush fills up with the music.

**Look.** A **Layer** has the shading and textures of the slider brushes (**Metal**, **Glass**, **Oil slick**),
moves, and **Pulse**. The **Brush** node has **Flow** and **Over time** for the whole stroke: water, wind, a flag,
ripples, fading and wear. **Ramp** (under Colours) runs two to eight colours along the marks, across them, inward in
rings, by chance, in turn or wherever a signal says. **Repeat marks** mirrors or spins finished marks, and
**Crawl** shows a piece of the line that travels along it.

**Variations** work here too. Choose **New variation...** in the list at the top, turn some settings and press
**Save**. A variation can change every setting, but not which nodes there are or how they are wired; do that
in **Base** and every variation follows.

**Convert to Nodes.** Open a brush made with sliders and press **Convert to Nodes** at the top of the Brush Lab.
You get a copy called *Name nodes*, which draws the same, with its pins and music wires in place, ready to
take apart. The first brush stays as it was. There is no way back from nodes to sliders, so keep both.

- A few parts have no node: a **nib** you drew, a Fill that keeps its **Outline**, stamps from your own file, a **Shape** that
  is not simply filled, and a palette on particles. The button is grey then, and says which it is. Of the 69
  slider brushes that come with Kinseam, 67 convert. A brush's own **Fill** comes along with
  its angle and rows. If it left those to the toolbar, the copy starts at the toolbar's usual 0 and 12.
- Variations come along when they only turn settings. One that switches a layer or changes its colour rule stays
  with the first brush, and Kinseam tells you its name.

**Save** keeps it like any other brush of yours (as a *.nodebrush* file in the **Brushes** folder).

**Swath** (built in) draws the music as you draw: a band of bars that is small and in your first
colour where the music is quiet, and big and in your second colour where it is loud, with a
little breathing after it is drawn. Try it with **Blend > Add** on black.

Everything the Brush Lab draws is vector shapes, so it exports cleanly to SVG and PDF.

#### The old brushes as nodes

Each of Kinseam's 37 older brushes, from Line to Storm Clouds, also comes as a node brush: **Vine nodes**, **Lightning
nodes**, **Frost nodes** and so on. The old brushes are still there and work as before. [The gallery](BRUSHES.md#the-same-brushes-made-of-nodes)
has a picture of each.

- **Where they are:** each stands in the same group as its old brush. Click the small arrow on **Lightning**, for example, and **Lightning nodes** is
  under it. Or type *nodes* in the search to see all of them.
- **What you gain:** open one in the Brush Lab and every part of it is yours to change. Give Frost's glints a colour of
  their own, put **Mirror copies** before the smoke, or let the pen's pressure drive a setting that only had a slider.
- **Their parts fit any brush.** The 35 nodes made for them are in the **Add node** list with the rest: **Lightning**, **Tiles**, **Turntable**,
  **Smoke wisps**, **Glow**, **Sound wave**, **Drum hits**, **Cutter** and more. [The node guide](NODES.md) has a page on each.
- **Two textures** (under Colours) paints a whole layer with two pictures at once: one says where the paint is solid, the other blends two
  colours. Any marks can wear it, and your own pictures are in its lists.

What is different from the old ones:

- They draw in the same way, not line for line.
- A brush has at most eight sliders, so some settings of the bigger ones are on the nodes instead.
- Presets, MIDI pads and MIDI knobs you made for an old brush stay with the old brush. Learn them again for the new one.
- Smoke, stipple, the sound brushes and Inchworm show while you draw. The old ones wait until you lift the pen.
- **Smoke Drift nodes** fades away, as Smoke Drift does. Set **Life** on its Smoke wisps node to 0 and it stays.
- The weight shown for **Line nodes** and **Gradient Trail nodes** is 0.0 ms, which is too low.

#### Affects

An **Affect** changes the strokes of every brush. Turn them on with Ctrl and their number key
(listed in **Settings > Keyboard Shortcuts...**) or from the old brush list (right-click the
**Create** button):

- **Mirror** draws every stroke again, mirrored. Its centre is the middle of the canvas and stays
  there when the canvas changes size (fullscreen, a side bay); one you put somewhere with **Move** keeps
  its place in the picture. **Reset** puts it back in the middle.
- **Vector Glitch** tears and slices strokes on a hit.
- **Travel** sends a bright light running along each stroke on the beat.
- **Hush** greys and dims everything when the music goes quiet, and brings the colour back when it
  returns. Set its **Still** to *Brushes* (or *Brushes and Motion*) and the picture also stops
  moving in the quiet, then comes back to life with the music. You can still draw while it holds.
- **Stroke Budget** keeps only your last few gestures; older ones dissolve.
- **Erode** wears strokes away over a number of bars (**Life**): bites grow from the edges, lines
  break up, each kick chips some off, then they fade and go. Set **Erode** to *Everything* to wear
  away what is already drawn too. Brushes that keep moving their strokes only fade under Erode; press
  **Freeze** and those strokes crumble as well.

## 6. Letting Kinseam hear the music

![The Audio panel](manual/audio-panel.png)

Kinseam listens to one music input, and every brush hears it.

1. Open the **Audio** panel (toolbar > **Audio**).
2. Under **Input**, pick the device that carries the music:
   - **At a DJ show on Windows:** a line-in from the mixer, or a virtual cable such as a
     Voicemeeter bus carrying the DJ's mix.
   - **On a laptop playing music:** a loopback / "Stereo Mix" input (Windows). On the Mac, a
     loopback app such as BlackHole.
3. Play music. The **Level** meter should move. If it stays flat, the input is wrong or silent.
   **Gain** makes a quiet input louder; leave **Auto-gain** on so quiet and loud tracks both fill
   the meter.

**Tempo.** Kinseam guesses the BPM from the kicks. To be exact:

- **Tap** along with the beat (two or more taps set and lock the tempo).
- **Lock** keeps the tempo where it is.
- **Resync** says "this is the 1": the bar starts now.
- **Tempo from OSC** takes the tempo from Resolume (or another app) over OSC, port 7001.

**Spectrum and bands.** The spectrum shows the sound from low (left) to high (right). The five
coloured bars are the bands that brushes listen to. Pick a **Preset** for the kind of music
(dubstep, techno, rock, R&B, rap...), or click a band and drag its ends to move it.

**How brushes use the music.** Each brush has its own **Music settings...** (in Properties): which
band moves which part of the brush and how strongly. Two more sources you'll see: **Bright** (how
crisp or muffled the sound is) and **Change** (how fast the sound is changing).

**Modulate** any slider: right-click it > **Modulate...** and pick a source (Bass, Kick,
Bright, Change, or a tempo wave). The music then moves that slider around your own setting,
which is shown as a gold tick.

## 7. Making the picture move

![Motion options](manual/motion-options.png)

- **Freeze** (**Enter**) bakes live strokes into still shapes. Frozen strokes are cheap to
  draw, so freeze often during a long set.
- **Auto** redraws your last stroke every few kicks, a little different each time. Right-click it
  for how often and how much it varies.
- **Motion** slowly moves everything already drawn. Right-click it for the options above:
  - **Style:** *Together* (the whole picture turns and zooms as one: zoom in for a tunnel, out
    for a vortex), *Each stroke* (every stroke turns and grows where it is), *Scatter* (strokes
    fly out from the centre), *Whirlpool* (strokes near the centre spin faster, like water down
    a drain) or *Tunnel* (see below).
  - **Tunnel:** strokes fly out of the centre and speed up as they come at you, like flying
    through a tunnel. A stroke is deleted as soon as it is completely off the page. With **Zoom**
    below zero they shrink back into the centre and are deleted when they reach nothing.
    **Fog** (0-100) dims strokes near the centre so they seem to come out of the distance (Fog
    only acts in Tunnel). With Breathe on, a stroke that leaves the page is gone for good: it
    won't come back when the zoom swings back.
  - **Breathe:** the zoom eases in, then back out, every 1, 2, 4 or 8 bars, in time with the tempo.
  - **Centre:** what it all moves around: the middle, your newest stroke, or the pen.
  - **Spin**, **Zoom**, **Drift X/Y:** how fast. **Music** and **Kick push:** how much the music
    and each kick speed it up. **Fog:** Tunnel's fog (above).
  - **Pads:** one per style. Click one to switch to that style and start Motion.
  - Right-click any of these to **Learn MIDI** (a knob for Zoom, a pad per style) or to
    **Modulate...** it, so the music moves it (Zoom pumping on the beat, say).
  - Strokes a brush is still animating (Pulse Shapes, Glitter and the like) keep animating
    and move with Motion at the same time. Freeze stops Motion too (you can turn that off).
  - **Delete strokes that move far off the canvas or shrink to nothing** (in the options, on to
    start with) also controls Tunnel's deleting. Turn it off to keep every stroke.
- **Effects** run on the graphics card, over the whole picture:

  ![Effects](manual/effects.png)

  Feedback **Trails**, **Zoom**, **Spin**, **Drift** and **Hue Shift**; **Glow** and **Blur**;
  **Kaleidoscope**, **RGB Split**, **Pixelate**, **Edge Glow** and **Strobe**; and **Pump**, which
  pushes it all with the music. **Look 1-8** are quick presets; **Morph** glides between them.
  Effects need *Draw with: Graphics card* in the Performance window.

  **Only on My Screen** keeps the effects for you: your canvas has them, while Spout, Syphon, NDI, the
  replay buffer and recordings get the drawing without them (a clean feed, for a VJ who adds their own). The
  Spout window's status then says *without the Effects*. The stroke you are drawing gets its effects when
  you lift the pen, as it does with Spout's *Transparent*, and *Brush Skips Effects* waits while this is on.

  **Stroke light** (in the same window) lights Metal, Glass, Oil slick and Travel strokes, and works whether
  the effects are on or off: **Light** (where the light comes from: 0 from the right, 90 from
  below, 180 from the left, 270 from above; 315, top right, to start), **Light Moves** (how far
  the music swings it: round with the bar, a nudge on each kick), **Shine** (a broad sheen to a
  sharp glint), **Bend** (how far glass bends what's under it), **Ripple** (glass on the kick),
  **Travel Speed** (100: one pulse along each stroke every beat) and **Travel Width** (how long
  the pulse is), and for Oil slick **Film** (how thick the film is: it shifts the whole palette) and
  **Film Swirl** (how far its colour bands drift; the bass pushes them). They go in the Looks like
  the other settings, and MIDI-learn the same way.
- **Echo Brushes** (**Brushes > Echo Brushes...**): one gesture draws with your brush plus up to
  two more, live or a beat-synced delay behind (1/16 to 1/2 beat), shifted by an offset.

### Puppet Layers: strokes that live on moving parts

![The Puppet Layers window with the Moth: its nodes, the panel and the list of layers](manual/puppet-layers.png)

The **Puppet Layers** button in the bar at the top, or **Show > Puppet Layers...**, opens the window. A puppet is made of **parts**: SVG shapes that carry whatever you
paint on them. Your strokes stay on their part and move with it, and still react to the music themselves. The audience
sees only your strokes, unless you switch a part on.

**Make one.** **Puppet...** has three to start from (Moth, Dancer, Eel), the ones you saved, and the last one you worked on.
**Import SVG...** brings in your own drawing: each named group or shape as a part (big pieces carry the small ones), or the
whole file as one. You can also drop SVG files on the window. **Draw a part** draws one on the canvas: a loop is a shape, an
open line is a limb. Start on another part to hang it there.

![The Moth with vines painted on its wings: both sides at once, and **Audience sees it** on for every part](manual/puppet-painted.png)

**The pen** does one of four things:

- **Brush**: paint. The stroke goes on the part under the pen; beside the puppet it is an ordinary stroke.
- **Puppeteer**: drag a part by hand. What hangs on it swings along.
- **Draw a part**: see above.
- **Pivot**: tap a part, then the spot it should turn round. Or drag its round mark.

**Paint on** picks one layer. You see it alone, large and still, while the audience keeps seeing the whole moving picture;
the small picture in the corner shows what they see. **Background** is everything that is on no part.

![Painting on the left upper wing alone, with the audience's picture in the corner](manual/puppet-one-layer.png)

**Layers, front to back.** The list on the right of the window is the order things lie in: the top one covers the others. A layer
is a part with everything painted on it; **Background** is a layer too. Drag a layer to another place, or use **To front**,
**Forward**, **Back** and **To back**. What hangs on what stays as it is. Double-click a layer to paint on it alone.

**Clearing one layer.** While you paint on one layer, the ordinary **Clear** button clears only that one. **Clear strokes** under the
list clears the layer chosen there. With **Paint on: Whole puppet**, **Clear** takes everything, as before.

**Both sides at once.** With **Symmetry** on, what you paint on one wing appears in reverse on the other, and moves with that
wing from then on. Clear one wing and the other keeps its paint; one Undo takes both. Kinseam finds the other side by name
(Left / Right) or by shape; a part in the middle, such as the body, gets its reverse on itself, across its pivot. To choose another,
right-click the part's node > **Its other side**. **Copy across** does the same for strokes that are already there.
**Make other side** makes a mirror image of a part with its strokes: paint one wing, and get the second.

**Flip across** turns a part over like a page, across its pivot, with its strokes and whatever hangs on it; **Flip up and
down** does it top to bottom.

**Flutter with the music.** Choose a wing and press this, under the list. It beats to and fro with whatever is on the same joint, left
against right, and beats faster as the music gets more intense: slowly in a breakdown, quicker in a build, quickest in the full part.
Press it again to stop. On the wing's **Joint** node, **Flutter** is how far it beats and **Flutter speed** how fast it gets. The
**Flutter speed** curve that comes with it has **At rest** for the quiet parts. The Moth has it from the start.

**Hide layers** takes the outlines out of your own view, so only strokes are left. **Hold still** stops the puppet
while the pen is down. **Movement** turns all of its movement up or down. **Surprise wiring** gives the same parts another dance.

**The nodes.** Every part, joint and signal is a node, and the window works as the Brush Lab does. The gold **Add node** button has
them all: drag one out, or click it. Pull a wire from the round socket on the right of a node to a socket on the left of another.
Settings used less are under a line such as **9 more settings**. Click a node and the panel on the right has all of them, with what
the one under the pointer does. **Tidy** lines the nodes up, wings in one column; one Undo puts them back. They snap to the grid; **Alt** places one freely.

| Node | What it does |
|---|---|
| Signal | What the music is doing (kick, bass, a wave of one bar, ...). **Intensity** is how busy and loud it is, over a second or so: it follows a build or a drop, not every beat |
| Curve, Fall, Delay, Math, Number | Change a signal on its way |
| Maths, Remap and Logic | Sine, Cosine, Step, Min, Max, Remap, Compare, Logic, Switch and more: the same nodes as in the Brush Lab, see **Changing a signal** there |
| Part | Turn, Across, Up, Grow, Stroke size, Strokes show. **Audience sees it**: its picture goes out too. **Strokes stay on it**: off, they go to the part it hangs on |
| Joint | How parts hang on their parent. **Follow**: how much of its turn they take over. **Reach**: pushes them out or pulls them in. **Swing**: how loosely they hang. **Flutter** and **Flutter speed**: see above. Plug music in and the relationship itself moves |

A setting with a wire is its slider times the signal; the thin bright bar is where it is now. Pull a wire from one part onto another
to hang that part there. Double-click an empty spot to add a node, a name to change it, a slider to set it back.
Click a wire or node and press Delete to take it out.

Moving about is as in the Brush Lab. Drag with **Space** or the **middle mouse button** held to move the view. The wheel, or **-** and **+** in the corner,
zoom; **Fit** or **F** shows all of it. On a slider of the selected node, the wheel turns that slider.

Drag over an empty spot to draw a box: every node it touches is selected. **Ctrl** and a click adds one or takes it out. Drag one of them and they all
move; the arrow keys move them too, with **Shift** a little at a time.

| Keys | |
|---|---|
| Ctrl A | Select all |
| Ctrl C, X, V, D | Copy, cut, paste, duplicate, with the wires between them. A copied part is a new part: strokes stay on the one they were drawn on |
| Delete | Take them out |
| Ctrl Z, Ctrl Y | Undo, redo |
| Tab | The next node |
| Esc | Select nothing, or give up a drag |

**MIDI.** Right-click any slider, switch or **Paint on** button in the nodes, any control in the bar, or any layer
or button beside the list, and choose **Learn MIDI**. A button there works on the layer chosen at that moment; the pads of a node belong to that part. A knob takes a puppet setting over only when it reaches the value the setting has, so nothing jumps when you
first touch it. A pad for **Paint on** goes to that layer, and back to the whole puppet when pressed again. **Modulate** is in the same menu.

**Keeping it.** **Save as...** writes an SVG into the Puppets folder that any drawing app opens. A saved canvas and a living SVG keep the
puppet and which part every stroke is on. The puppet you worked on last is kept by itself (**Last puppet**).
Everything can be undone. Taking the puppet away leaves its strokes where they were drawn.

## 8. Sending the picture out

- **Windows - Spout:** click **Spout** in the toolbar. In Resolume, TouchDesigner or OBS (with
  its Spout plugin), choose the source **Kinseam**. Right-click **Spout** for options:
  transparent background, premultiplied alpha, a fixed 1920 x 1080 size and the frame rate.
  **Input** shows another app's Spout output behind your drawing.
- **Mac - Syphon:** click **Syphon**. In Resolume, **Sources > Syphon > Kinseam**. If an app shows
  it upside down, tick **Flip vertically** in the Syphon options. **Input** shows another app's
  Syphon output (Resolume, VDMX, a camera app...) behind your drawing: pick it under **Sender**
  and tick **Show this sender behind the canvas**.
- **NDI (Windows and Mac):** for another computer on the network, install the free NDI Tools from
  [ndi.video](https://ndi.video), then tick **Also send NDI** in the Spout / Syphon options. The
  source is called "*your computer* (Kinseam)".

| Spout options (Windows) | Syphon options (Mac) |
|---|---|
| ![Spout options](manual/output-windows.png) | ![Syphon options](manual/output-mac.png) |

Toolbars, guides and the recording light are never sent, only the canvas.

**Seeing where strokes land:** **Draw > Stroke Outline** (or the **O** key) draws a thin cyan
outline around your strokes, **on your screen only**. It is never sent to Spout, Syphon or NDI,
and never saved or rendered. That helps with dark strokes on a dark background, or with a
transparent output where the screen shows black. **Recent** outlines the stroke you are drawing
and fades out a few seconds after you lift the pen (4 by default; set 1 to 60 seconds with
**Recent stroke outline lasts** in Preferences, General). **All** outlines every stroke on the canvas.

**Transparent output:** with a transparent background, only your strokes reach Resolume, so you
can lay them over other video.

**Streaming a set (Twitch, YouTube Live):** bring Kinseam into **OBS** with Spout (Windows, OBS's
Spout2 plugin), Syphon (Mac) or NDI, next to the DJ's audio. If the picture runs ahead of or
behind the sound, there are two fixes:

- **The picture reacts too early** (the beat hits on screen before it is heard on the stream):
  in Kinseam's Audio panel, raise **React late**. Kinseam holds the music back that long before
  reacting, up to 2 seconds. Your own drawing still appears at once; only the music's effects
  come later. Changing it gives a moment of silence while the delay fills.
- **The picture reacts too late:** delay the sound instead, with **OBS > Audio Mixer > Advanced
  Audio Properties > Sync Offset** on the audio source (a positive number delays the sound).

To find the number, watch the stream (not OBS's preview) on a phone and line a kick up with a
flash, changing it in steps of 50 ms.

## 9. A MIDI controller

1. Plug the controller in **before** starting Kinseam.
2. Right-click any slider, switch or button > **Learn MIDI**, then move a knob or press a pad.
   That's it: the knob now moves the slider.
3. **Audio > MIDI Controls...** (and the MIDI tab of **Settings > Keyboard Shortcuts...**)
   show your mappings.

Pads can also pick brushes and presets, recall Scenes, play Player songs, Freeze, swap colours
and more. Learn them the same way, from a right-click.

## 10. Getting ready for a show

![Scenes](manual/scenes.png)

- **Scenes** (**Show > Scenes...**) save a whole look: brush, affects, colours, settings,
  modulation, echo brushes and Motion. Recall one from the list, a MIDI pad or Claude.
  - **Morph** glides sliders and colours over 1-16 bars, starting on the next bar.
  - **Switch brush at** the start, middle or end of the morph.
  - **On the next drop:** **Arm** a scene, and Kinseam switches to it the moment the music drops
    (once, then it disarms). *Fast drop* fires on the first hard kick; the default waits for kick
    and bass together.
- **Songs** (toolbar): **record** what you draw while a song plays, then **play it back** in
  time with the song later. A song can start on the first sound it hears, or from OSC.
- **Gesture Clips** (**Brushes > Gesture Clips...**): draw a logo, an eye, a signature once and fire it again
  whenever you like, as a small copy right where your pen or mouse is.
  - **Record**, draw it with any brushes, then **Stop** and give it a name.
  - **Learn MIDI** on a clip gives it a pad. Press the pad and the clip draws itself at the
    pointer, stroke by stroke, with each brush still doing its own animation. Keep drawing while
    it does: the clip uses copies of its brushes, so the brush in your hand stays as it is.
  - **Clip size** (10-100% of how you drew it) and **Clip speed** (1x to 16x, or *Instant* at the
    top) are sliders you can put on MIDI knobs too. There is also a pad to start and stop recording.
  - Up to 8 clips animate at once; the oldest one freezes when a 9th is fired. **Undo** takes a
    whole clip away, and Clear clears clips like any strokes.
  - Fire a clip while recording a **Song** and it is part of the song: it fires again at the same
    spot when the song plays.
- **Player** (**Audio > Player...**): your set list. Put songs in order, learn a MIDI pad for
  each, and press it to play. *Auto-play* runs the next one; *Clear between songs* cuts on the
  beat or fades over 1, 2 or 4 bars.
- **Sets** (**File > Save Set...** / **Open Set...**): the whole show in one `.kset` file: every
  song, scene and clip, the MIDI map, modulation, presets, Reactions, each brush's music settings, the
  echo brushes, the Player, Motion, the Show List and the Brush Lab brushes you made, with the stamps and
  textures they use. Take it to another computer (Windows or Mac). Opening a set
  backs up what you had first, in `Sets/Backups`.

A good routine before a gig: make a scene for each part of the night, learn a pad for each, then
**Save Set**.

### The Show List: your brushes, in order

Choose the brushes for the night ahead of time, then step through them without hunting through the
whole list.

- **Put a brush on it:** right-click any brush, variation or preset in the brush list and choose
  **Add to the Show List**. The same brush can be on it more than once.
- **See it:** the **Show** tab above the brush list, or **Show > Show List**. It shows those brushes and
  no others, numbered. If you leave it on that tab, Kinseam opens there next time.
- **Change the order:** drag a row, or right-click it for **Move up**, **Move down** and **Take off the
  Show List**.
- **Step through it:** **Page Down** takes the next brush and **Page Up** the one before; its number and
  name flash over the canvas. After the last one comes the first again. Bluetooth page turner pedals and
  presentation clickers usually send these same keys, so they work too. For a MIDI pad, right-click in the
  Show tab: **Learn MIDI pad for Next...** and **Previous...**
- **Pick another brush** whenever you like: the next step goes on from where the list was.
- **Ready or not:** each time Kinseam starts, and when you add a brush, it draws a test stroke with each one
  where nobody sees it, while your hands are still. The heading says **ready** when all of them drew. One
  you deleted says **missing** and is passed over; one that failed says **can't draw**. Brushes you rename
  keep their place.

A built-in brush keeps the settings it had last. If you want it a certain way at that point in the show,
save those settings as a preset and put the preset on the list.

The list is saved as you go, and **Save Set** takes it along.

### The Show Log: what happened, and when

Kinseam keeps a diary of each show by itself. It starts when your picture first goes out (Spout, Syphon
or NDI) and ends when you close Kinseam. Each show gets its own folder in **Videos/Kinseam/Shows**,
named after the day and time:

- **show.txt** says what happened and when: the sound going silent and coming back, the tempo and
  where it comes from (OSC, your lock or the music), pictures that stop going out, brushes and
  variations, modifiers, effects, **Clear**, scenes, MIDI pads, the canvas's size, and any moment the
  drawing was held up. While all is well it only adds a line a minute.
- **A small picture of the canvas every minute**, so you can look back through the night.

**Mark This** is for the moments you want to find again, good or bad. Press **M**, choose
**Show > Mark This**, or press a MIDI pad (in **Audio > MIDI Controls...** add the mapping
**Mark this**). The log gets a numbered line with how everything stood, and a bigger picture. With
the **Replay Buffer** on, it saves the last seconds as a video too. Marks within five seconds of a
replay share that replay.

A mark also keeps **the drawing itself**, as a living SVG beside its picture (*Mark 3  22.14.05.svg*), with the
puppet if there is one. Open it later with **File > Open Living SVG...** and it dances again, to whatever is
playing then. It is saved the moment you press, so a **Clear** right after it does no harm. The music isn't in
it, and neither are moves you made on a puppet by hand.

**Show > Open the Show's Folder** opens the newest one. Untick **Show > Show Log** to stop keeping it;
ticking it starts a new show. Mark This still works then, and only your marks are kept. The log stays on your computer. Kinseam
never deletes a show, so throw away the folders you don't want.

## 11. Saving, exporting and the session tools

- **File > Save Canvas (editable strokes)...** / **Open Canvas...** keep the strokes so you can
  carry on later. **Keep Canvas Between Restarts** reopens your last picture by itself.
  The picture is there at once; over the next seconds its strokes start moving to the music again. MIDI Brush
  and Mycelium strokes, taps that fill, strokes drawn with an affect on, and Driftwood pieces that floated away stay still, and so do canvases saved before version 2026.12.21.62.
- **File > Export...** (**Ctrl+E**) saves the picture as an image, PDF or SVG. If a sleeping or network
  drive keeps Windows waiting, a small window says so while the drawing and your outputs keep running; if the
  drive stays slow, the file window opens without the list of drives.
- **Living SVG.** An SVG saved with **File > Export...** is an ordinary picture in any other app, and also
  carries how it was drawn: every stroke's pen path, pressure, tilt and timing, its brush with all its
  settings, and its colours. It never holds any sound. **File > Open Living SVG...** adds it to the canvas:
  - **Watch it draw** draws it again stroke by stroke. Pauses longer than two seconds are shortened.
  - **Show it finished** puts the whole drawing up at once.
  - Either way the strokes are alive: they react to the music playing now, not to what played when it was
    drawn. Undo takes the whole drawing off in one step.
  - The person who opens it doesn't need your Brush Lab brushes: they travel in the file. A brush module
    their Kinseam doesn't have stands still as it was saved.
  - Strokes the stroke limit had taken off the canvas are in the file too. Watching it draw shows them, and
    they leave again; showing it finished leaves them out. Strokes you undid or cleared aren't kept.
  - Affects (Mirror's copies aside) aren't played again. The older brushes that draw by chance, such as
    Lightning, come out a little different each time. MIDI Brush and tap fills come back as still shapes.
- **File > Save Page** (**Ctrl+S**) adds the canvas to the session PDF; **Save Page & Clear**
  (**Ctrl+D**) does that and starts fresh. **Auto Record** saves a page every 30 seconds (or the
  interval you pick); **Auto Clear Canvas** clears after each one.
- **Open In > Open in Vector App / Open in Bitmap App** opens the picture in another drawing app
  (choose it in **Open In > Choose ... App**).
- **Edit > Copy** copies the canvas; **Flip Horizontal / Vertical** flip it.
- **Output > Fullscreen** (**Ctrl+F**) for drawing on a second screen, and **Transparent
  Fullscreen** (**Ctrl+T**) to draw over your desktop.

### A video of your set

Record your drawing as **Songs** during the gig (chapter 10) and ask the DJ for the recording of
the mix. Afterwards, **Output > Render Video...** makes an MP4 of the set with the mix as its sound:

![Render Video](manual/render-video.png)

1. Select the **Songs** in the order you played them (they follow one after another).
2. **Mix**: the DJ's recording (WAV, MP3, FLAC, AAC...).
3. **First song starts at**: where in the mix your first Song began, as minutes:seconds. Play
   the mix and note the moment you started drawing.
4. Pick the **Size** (1920 x 1080 for YouTube, 1080 x 1080 for Instagram, 1080 x 1920 for
   stories) and **frames per second**, then **Render Video**.

Kinseam draws the video frame by frame with the brushes hearing the mix, so it is smooth even on
a slow laptop, and it looks like the night: the kicks land where they should. It takes longer
than the set on a slow computer and less on a fast one. Kinseam is not live while it renders.
The brushes draw at the canvas's size, so make the window big (or set **Draw > Canvas Size**)
for a sharp video. Rendering uses **ffmpeg**, a free program that comes with Kinseam on Windows;
on the Mac install it with Homebrew (`brew install ffmpeg`).

### A live wallpaper that moves to your music

**File > Add to Wallpaper Engine...** turns a drawing into a wallpaper for
[Wallpaper Engine](https://www.wallpaperengine.io). It dances to whatever the person at home plays. They can watch it,
not open it: none of your brushes or settings are inside.

1. Choose **What is on the canvas now**, or **Saved drawings**: the SVGs that **Mark This** keeps in a show's folder.
   You can choose several, for a "best of" from the night.
2. Give it a **Title**, and your **signature** if you like: a PNG with a clear background. They go at the bottom with
   Kinseam's mark. Several drawings at once are named after their files.
3. Press **Add to Wallpaper Engine** and keep drawing. It takes a few minutes, and the File menu counts along. Choose
   the menu item again to stop it. A note says when it is ready.

While it works, Kinseam dances to a song of its own, unseen and unheard, and the wallpaper learns how each stroke moves:
ribbons flow as fast as the music drives them, flowers open on the kick, and glass, glitter, lightning and sparks burst
with it. With nothing playing, it rests. Wallpapers made with 2026.12.21.64 or older keep their old way of moving: make them again
to get this.

Look for "Kinseam - your title" in Wallpaper Engine's **Installed** list. Each time you get a new one; the old ones stay.
Without Wallpaper Engine on the computer, you choose where the folder goes.

To share it on Steam, open it in Wallpaper Engine's editor and use **Workshop > Share Wallpaper on Workshop**. Only that
app may upload: Kinseam can't do it for you.

Textures, grain, Metal, Glass and screen effects aren't carried over yet; **a soft glow** stands in for the canvas's glow.

### Replay: save the last seconds as a clip

Something great just happened on the canvas? The **replay buffer** keeps the last minute of what
Kinseam sends out (the canvas, without the panels) together with the music, so you can save it
*after* the moment, ready to post.

1. Turn on **Output > Replay Buffer** before the set. A red **REC** appears at the top right; it
   counts up to the length you save.
2. When something happens worth keeping, press **Ctrl+Shift+R** (or **Output > Save Replay**,
   or click **REC**, or a MIDI pad: Learn **Save replay** in the MIDI panel). Kinseam saves the
   last seconds in the background and says when the file is ready. Keep drawing: the show never
   waits for it.
3. **Output > Save Replay As...** (or right-click **REC**) chooses how replays are saved; the
   choices are kept for Ctrl+Shift+R:
   - **The last** 15 s, 30 s, 45 s or 1 min.
   - **Shape**: *Vertical 9:16* (TikTok, Reels, Shorts, Stories), *Portrait 4:5* (Instagram and
     Facebook feeds), *Square 1:1*, *Wide 16:9* (YouTube, Facebook, X) or *As on screen*.
   - **Fit** keeps the whole canvas and fills the rest of the frame with your background colour,
     so the drawing floats in a taller space. **Crop** fills the frame and cuts the sides.
   - **Quality**: *High* (1080) or *Smaller file* (720, for messages and slow uploads).
   - **Sound**: the music the Audio panel hears. Turn it off to post without it (platforms may
     mute or flag clips with someone else's music).
   - **Loud enough for social** (on at first): brings the sound to -14 LUFS, the loudness
     TikTok, Instagram and YouTube play at, so a clip doesn't come out quieter than everything
     around it in the feed. It measures the whole clip the way the platforms do and changes it by
     one steady amount, so there is no pumping on the beat; the loudest peaks are held smoothly
     just under full scale. A clip that is silence, or close to it, is left as it was (its hiss
     would only get louder) and the save says so. Turn it off for the sound exactly as heard.

Clips are MP4 (H.264 and AAC, 30 frames a second) in your **Videos/Kinseam** folder (**Open
folder** in Save Replay As...), named with the date, time, length and shape. The buffer only
keeps the minute in a temporary folder and deletes it when you turn it off or quit. It keeps a
CPU core busy while it is on (less with a graphics card that encodes video), so turn it on for
the sets you want clips of. If the computer falls behind, the recording repeats a frame; your
drawing and Spout never slow down for it.

## 12. Claude

Kinseam has a built-in MCP server, so Claude (in Claude Desktop) can pick brushes, draw, change
settings, run effects and Motion, record and play songs, read the music, and look at the result.
Ask things like *"set up a slow whirlpool that breathes every 4 bars"* or *"make three scenes for
a techno set and learn pads 1-3 for them"*. Claude can also write Brush Lab recipes: *"make me a
Brush Lab brush of three neon lines that spread apart on the hats"*.

- The Windows installer sets it up. On the Mac, see [MCP.md](../MCP.md).
- Only programs on your own computer can connect.
- Turn it off with **Help > Let Claude Control Kinseam (MCP)**.

## 13. Keeping it fast

A stroke that is still moving (growing, reacting to the music, fading) is redrawn every frame;
once it has been still for a moment it is cached and costs almost nothing. So the frame rate drops
with the number of *moving* strokes, and with how heavy each one is. The read-out above the toolbar
shows it: **FPS** and **ms** per frame.

### Stage Lock

Turn on **File > Stage Lock** (Ctrl+Shift+L) when the show starts. While it is on, the things that
would end or replace the show are refused: **New**, **Exit** (and closing the window),
**Restart Kinseam**, **Install update and restart**, **Unload Session** and **Open Set**. Their
menu items are greyed out; hover one and it says Stage Lock is on. Everything you perform with
keeps working: drawing, **Clear**, Undo, brushes, colours, Scenes, Songs, MIDI and Claude.

A gold **LOCKED** sits at the left of the status readout (top right) while it is on. Click it,
or choose **File > Stage Lock** again, to turn it off. Kinseam always starts unlocked.

### A brush's weight, before the show

Kinseam measures what each brush costs on *your* computer, so you can find out in the studio, not
on stage:

- **Brush list dots.** The dot at the right of each brush is its weight: green *Light*, gold
  *Medium*, orange *Heavy*, red *Very heavy*. While you are not drawing, Kinseam draws a test stroke
  of each brush in a private copy (never on your canvas), watches whether it keeps moving, and
  scores it. Hover a brush to read the score and its biggest cause. Change a brush and it is
  measured again.
- **The score** says how many moving strokes like it fill one 60 FPS frame on this computer:
  *Light* is 60 or more, *Medium* 20 or more, *Heavy* 8 or more, *Very heavy* fewer. A brush that
  stops moving within a second is one level lighter, because it is cached almost at once. A brush
  whose blend mode sends the frame to the processor is always *Very heavy*. Gradients are scored by
  where they are drawn: on the graphics card they cost about nothing more than a flat colour; on
  the processor a gradient fill costs about 3x a flat one, and about 6x when it is see-through.
- **Brush Lab: Weight.** Under the settings, the Weight box measures the brush you are editing
  half a second after you stop changing it. It lists what costs most, with the share and the
  cheapest fix: each layer (*"Layer 1 Dots: about 4464 points to draw per stroke (58%) - raise
  Spacing or lower Size"*), a texture, outline and fill drawn together, see-through layers
  stacked on each other, a blend mode, and **Live** wires, which keep a stroke moving with the
  music for as long as it is on the canvas. Turn Live off on a wire that needn't move after you
  let go, and the stroke becomes nearly free once drawn.
- **Flow** is work for the processor every frame while a stroke flows (not drawing), so the Weight
  box times each Flow control on this computer, in ms a frame, with its cheapest fix:
  - **Flow time: Never**: every stroke keeps flowing, worked out every frame, forever. Fix: a Flow
    time (3 s), and it stops costing after Flow time + Ease out. A brush that stops says how long
    it flows (*"It flows for 7.0 s after you let go"*), and when Ease out is most of it, suggests a
    shorter one.
  - **The source**: Whirlpool is the cheapest, then Rise, then Turbulence. Brush Cost says what
    the others would cost.
  - **Detail**: each level is another layer of swirls for every point; it shows the saving of
    Detail 1.
  - **Canvas fluid**: one shared grid for the whole canvas, while any Canvas fluid stroke flows,
    the same however many strokes float in it. Fix: Draw > Canvas Fluid: Coarse.
  - **Walls: Shapes**: the wall map is built again whenever the canvas changes (a few ms), not
    every frame.
  - **Moving walls**: while shapes move (Motion, Live wires) and Push is above 0, the wall map is
    built again every frame (shared, a millisecond or two). Fix: Push 0, or Draw > Canvas
    Fluid: Coarse.
  - **Pulse**: *"Pulse: breathes the canvas fluid, about 0.05 ms a frame for each stroke while ink
    floats in it"*. Fix: Pulse 0 on the layers that needn't move the ink. A Reach wired Live makes
    its map again every frame, and says so. A Live wire on Pulse doesn't count as the stroke
    moving: it moves the fluid, not the stroke.
  - **Driftwood**: *"Driftwood: about 0.05 ms a frame for each floating piece"* (a long piece
    has more particles on its outline and costs more), plus *"Floating pieces are moving walls"*:
    the wall map is built again every frame while one floats (shared). Fix: Flow time 3 s (a
    piece at rest costs nothing), or Draw > Canvas Fluid: Coarse.
  - **Flag**: *"Flag: about 0.2 ms a frame for each waving flag"* (for a long one: a chain
    of points a few pixels apart along it, so a longer flag costs more), plus the canvas fluid it sits in. Fix:
    Flow time 3 s (a flag that has settled costs nothing), or shorter flags.

  A Flow brush's score counts its own flow work per stroke; how long it moves comes from its Flow
  time and Ease out. In *What is costing now* (and `brush_cost live`) the canvas fluid and the
  wall map have their own lines, because they're shared, not any one brush's.
- **Shading** (Metal, Glass, Oil slick, Travel) is the graphics card's work, timed there: *"Metal
  shading: about 0.4 ms a frame on the graphics card, shared by every Metal, Glass and Oil slick
  stroke"*. It is
  shared, so it doesn't grow with the number of strokes. Fix: Flat, or a smaller Depth. Until a
  shaded stroke has been drawn on the card it says *measured once it's drawn on the graphics card*.
- **Performance: What is costing now** splits the frame by the brush that drew each stroke, while
  you draw: *"Ink Bleed: 90% (about 38 ms a frame to draw), 75 moving"*. This is the troubleshooting view:
  when the show slows down, it names the brush.
- **Screen effects** are timed by the graphics card itself, stage by stage: Trails, Glow, Blur,
  putting the picture together, and one stage for Kaleido, Split, Pixel, Edges and Strobe. They
  cost about the same every frame however many strokes there are, so they are not part of any
  brush's score. *What is costing now* and the Effects panel show them, e.g. *"Effects: 2.4 ms a
  frame (Glow 1.6, Blur 0.8)"*. The card works alongside the processor, so its time and the
  processor's overlap: the slower of the two sets the frame rate. Effects need *Draw with:
  Graphics card*; with them on, a Multiply stroke sends the whole frame to the processor.
- **Measure every brush...** (Performance window) scores every brush, about a minute, and saves a
  table (CSV) you can open in a spreadsheet: level, strokes per frame, how long each takes to
  settle, the biggest cause and its fix. Kept from show to show, it shows what to rebuild with
  lighter tools.
- The speed of *this* computer is learnt as you draw: Kinseam compares each frame's time with
  what was on it. On a new computer the first scores are a fair guess; they settle after a few
  minutes of drawing. Music brushes measured in silence are marked: on stage they may keep moving.

### Keeping it smooth

- **Freeze** (**Enter**) often: frozen strokes are cached and cost almost nothing.
- **Performance** (toolbar) shows where the time goes and sets the stroke limit (*Keep only the newest strokes*, 35 to 1,000: drag in steps of 50, or type any number), the render scale
  and the mode (*Laptop*, *Standard* or *Beast*). On Windows with a graphics card, choose
  *Draw with: Graphics card*.
- **The new engine** (*Draw with: Graphics card, new engine*; off until you choose it) lets many more
  Brush Lab strokes move at full speed: the graphics card shapes lines, ribbons, dots, stamps and
  sparks itself, with their Metal, Glass, Oil slick and Travel shading. Everything else is drawn as with *Graphics card*, in the same order, and pictures,
  SVG, PDF, Undo, Freeze and recordings work as before. Under the box the window shows how many
  strokes are drawn now and about how many like them fit at the frame rate cap. The number is worked
  out from what each frame really takes, so it changes with the brush, the canvas size, effects and Spout.
  - **When it is full** (*let the oldest strokes fade out*, on): strokes that solid ones cover completely
    stop being drawn first, and come back if they are uncovered. If that isn't enough, the oldest fade
    out and leave the canvas. See-through, glowing, blended and shaded strokes never count as covering.
    Shaded strokes are always drawn: their light shows even through strokes on top of them.
    Recordings and living SVGs keep every stroke.
- **Longest Brush Lab stroke** (in the Performance window, 1x to 8x, default 2x) is how far one
  Brush Lab stroke draws before it stops: raise it for long, unbroken lines. Very long strokes
  that move with the music can make the motion choppier.
- **Stroke Budget** (an Affect) keeps only your last strokes.
- **Heavy brushes: use them sparingly.** What counts is not how many strokes there are but how
  many see-through layers are stacked on top of each other. One **Ink Bleed** stroke is 24 faint
  glazes, so 10 strokes are already about 240 layers; **Harmonic Smoke**, **Storm Clouds**,
  **Voronoi** and **Flow Field** are heavy too. A few of these on top of each other can take a
  frame from 3 ms to 30 ms. Freeze them once they look right, keep fewer layers (Ink Bleed's
  **Layers** slider), or let lighter brushes carry the busy parts.
- **Blend modes can move drawing off the graphics card.** Normal, Add and Screen always stay on
  the card. **Multiply** stays there only over a solid background: with effects on, or with a
  see-through background, a single Multiply stroke makes the *processor* draw the whole frame.
  The Performance window then says *"processor used for a blend mode"*, and **ms** jumps. Switch
  the blend box (bottom left) back to **Normal** when you don't need it. Multiply also mixes your
  colour with what is underneath, so a teal stroke over orange comes out darker and redder.
- If frames still get slow, **Live resolution** draws live strokes at 75% or 50% until there is
  room again, which can make soft edges look a little blocky. Set it to *Off (always full)* to
  keep them sharp and accept a lower frame rate instead.
- With the same setting on, **node brushes with Detail** lend a hand: when frames come late, the oldest moving
  strokes draw fewer, wider lines, and get them back when there is room. The newest stroke, and everything you
  save, export, print or freeze, always has all of them.
- Kinseam runs on its own Java with a low-pause memory collector, so garbage collection never
  freezes a frame (it stops for well under a millisecond).

## 14. When something goes wrong

- **Help > Check My Setup...** says in plain words what works and what to do about what doesn't.
- **Help > Kinseam Self-Test...** checks the graphics card, Spout or Syphon, NDI, the music
  input and MIDI, and lists recent errors. Click **Copy** and paste the report in a message.
- **No sound reaction:** the Audio panel's Level meter must move. Pick another input, raise the
  gain, and check that the music actually reaches that input.
- **Resolume doesn't see Kinseam:** is the Spout / Syphon button on? Restart Resolume if the
  source is still missing.
- **Slow:** see [chapter 13](#13-keeping-it-fast).
- **Kinseam won't start (Windows):** run `Start Kinseam.bat` in the Kinseam folder, then look at
  `kinseam-err.txt` next to it.
- **Help > Check for updates...** shows what's new in the latest Kinseam and installs it with one
  click (download, close, update, open again). Your brushes and settings are kept, and the files it
  replaced are kept in `update\backups` (the last three updates). It uses your computer's proxy
  settings, if you have one. **Help > Install update and restart...** does the same
  when nothing is waiting in the update folder.
- **Help > Restart Kinseam** restarts it; with **File > Keep Canvas Between Restarts** on, your
  picture comes back.
- **Help > Kinseam Manual** opens this manual (the PDF that comes with Kinseam, so it works
  without the internet). **Help > Report a Problem...** opens a new issue on GitHub: paste the
  Self-Test report in it.
- **Kinseam crashed:** with **File > Keep Canvas Between Restarts** on, the canvas comes back
  by itself and a note says from when. With it off, Kinseam still keeps a safety copy once a minute
  while it runs, and after a crash it offers **"Restore the canvas from 21:42?"** with **Restore**
  and **No Thanks** (the offer goes by itself after 30 seconds). A normal close drops the copy.
- **Menus by task:** **File** (new, open and save the canvas, sets, export, wallpapers, Stage Lock), **Edit**,
  **Draw** (Steady Hand, smoothing, Stroke Outline, Canvas Fluid, canvas size, background image),
  **Brushes** (Brush Lab, Echo Brushes, Gesture Clips, the palette and pucks), **Audio** (Player,
  MIDI Controls), **Output** (fullscreen, Spout, the replay buffer, Render Video, Auto Record),
  **Show** (Scenes, Restart Session, session PDFs), **View** (panels, layouts, Interface Size,
  Theme), **Settings**, **Open In** and **Help**. Can't find something? **Ctrl+K** finds any command.
- **Settings > All Settings... (Ctrl+,)** puts every setting in one window: sections down the side
  (Drawing, Canvas, Output, Interface, Updates and Control, More Settings) and a **Search** box that
  reads names, choices and what each setting does (type *steady*, *next time* or *theme*). It and the
  menus are the same switches, so they always agree.
- **Every key and MIDI press answers at once:** a short flash near the top of the canvas says what
  it did ("Brush: Smoke Trail", "Line weight 4", "Hold: on"), so a glance is enough while your eyes
  are on the controller. It is never in the output picture.
- **Busy sign:** long jobs (saving the replay, rendering against the mix, downloading an update) show
  in the status at the top right with how far they are and about how long is left; you can keep
  drawing. If the drawing ever stops for a moment you could notice (a quarter of a second or more),
  the status says **Paused 0.4 s** for a few seconds, so a hitch is never a mystery.
- **Edit > History...** lists every undo step by name and time. Click a step to go straight back to
  just after it, instead of pressing Ctrl+Z many times; the steps after it stay listed, dimmed, so a
  click on one brings the drawing forward again.
- **A window has gone missing** (on a screen you unplugged, or off an edge): **View > Bring
  Windows Back**.
- **A greyed-out menu item or button?** Hold the mouse over it: it says why ("Load a session PDF
  first", "A brush has at most 4 layers").
- **File > New** doesn't ask first: clearing goes into the undo history, and a note says
  **Ctrl+Z** brings the drawing back (**Ctrl+Backspace** clears the same way, without the note). Quitting asks only when **Keep Canvas Between
  Restarts** is off, because otherwise the picture comes back next time.
- More in [INSTALL.md](../INSTALL.md).

## 15. Keyboard shortcuts

On the Mac, read **Cmd** for **Ctrl**. You can change any of them in **Settings > Keyboard
Shortcuts...** (the **MIDI** tab there lists your MIDI mappings). **Help > Keyboard Shortcuts
(Printable)** opens every shortcut, as you have set them, on one page to print and keep by the
controller.

| Key | Does |
|---|---|
| Ctrl+Z / Ctrl+Shift+Z or Ctrl+Y | Undo / Redo |
| Ctrl+Backspace | Clear the canvas |
| Enter | Freeze |
| Space | Hide or show the toolbars |
| Tab | Hide everything but the canvas (toolbars, menu bar, panels; the status stays at the top right); again to bring it back |
| F5 / F6 / F7 | Layout: Perform / Build Brushes / Set Up |
| Shift+Tab | Show or hide the colour bar |
| K | Open or close the Brushes panel (Preview, Stroke, Properties) |
| L | Show or hide the brush list |
| Shift+H | Hold: brush and variation changes from Scenes and Songs wait |
| 1 ... 0, Alt+1 ... | Pick a brush |
| Ctrl+1 ... | Turn an Affect on or off |
| S | Style: outline or filled |
| D | Over or under |
| [ and ] | Line weight down / up |
| G | Shape mode: Freehand, Click Polygon, Straighten, Curve, Circle, Ellipse, Arc |
| O | Stroke Outline (only on your screen): Off, Recent, All |
| W | Swap the two colours |
| I | Eye dropper |
| X | Colour = background colour (erase) |
| H | Show or hide the cursor |
| Z | Zoom |
| Number pad 0-9 | Pick a palette colour |
| Number pad + / - | Next / previous palette colour |
| Number pad * and / | Less / more see-through |
| Ctrl+K | Find a command or brush by typing part of its name |
| Ctrl+N | New |
| Ctrl+Shift+L | Stage Lock on or off |
| Ctrl+E | Export |
| Ctrl+S / Ctrl+D | Save page / Save page and clear |
| Ctrl+R | Auto Record on or off |
| Ctrl+F / Ctrl+T | Fullscreen / Transparent fullscreen |
| Ctrl+L | Load a background image |
| Ctrl+C | Copy the canvas |
| Ctrl+; and Ctrl+' | Flip horizontal / vertical |
| Ctrl+O | Options |

## 16. Words used in Kinseam

- **Stroke:** one press-drag-release of the pen. A brush may turn one stroke into many shapes.
- **Brush:** decides what a stroke becomes. (The original Alchemy called these *Create* modules.)
- **Affect:** changes the strokes of every brush (Mirror, Travel, Hush...).
- **Live stroke:** a stroke its brush is still animating. **Freeze** makes it still.
- **Band:** a slice of the sound (Bass, Kick, Snare, Hat, Highs) that brushes listen to.
- **Modulate:** let the music move a slider around your setting.
- **Scene:** a saved look. **Morph:** gliding from one scene to the next.
- **Song:** a recording of your drawing, played back in time with the music.
- **Set:** your whole show in one file.
- **Spout / Syphon / NDI:** ways to send the live picture to other apps (Windows / Mac / network).
- **MCP:** how Claude talks to Kinseam.
