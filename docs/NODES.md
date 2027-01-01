# Kinseam nodes

What every node in the Brush Lab does, what plugs into it and what it plugs into, and how to make a brush out of them.
The [manual](MANUAL.md#brushes-made-of-nodes) has the rest about node brushes: groups, previews, variations, Convert to Nodes.

- [Your first node brush](#your-first-node-brush): ten steps, with a picture of each
- [How nodes connect](#how-nodes-connect): what fits where, and why some wires are refused
- [What plugs into what](#what-plugs-into-what): all of it in one table
- Every node: [Signals](#signals), [Paths](#paths), [Points](#points), [Marks](#marks), [Colours](#colours), [Layers](#layers)

## Your first node brush

This makes a ribbon that swells as you press, with stars along it that open on the kick. You need nothing but the mouse, and
some music playing for the last part.

![The finished brush on the canvas: tapering ribbons with coloured stars along them](manual/nodes/step-11-canvas.png)

### Step 1: start a brush

Open the **Brush Lab** and press **New...**. Type a name, choose **Nodes** and press **Create brush**.

![The New window with Nodes chosen](manual/nodes/step-1-new.png)

### Step 2: look at what you have

A new brush is already a brush. Read it from left to right: the line you draw (**Pen path**) becomes a band (**Ribbon**), gets a colour
(**Layer**) and ends in the **Brush**. The gold **Add node** button at the top left has every node. On the right is the test stroke: draw on
it to try your own line. The panel under it tells you about the node you click, and at the bottom what the setting under the pointer does.

![Four nodes in a row: Pen path, Ribbon, Layer and Brush](manual/nodes/step-2-start.png)

### Step 3: let the pen drive the width

1. Press **Add node**, type *pressure* and drag **Pressure** out of the list onto the canvas.
2. Drag from the yellow dot on its right to the yellow dot beside the Ribbon's **Width**. While you drag, the places it fits stay bright.
3. Double-click the slider of **Width**, type *40* and press Enter.

Now 40 is how wide the ribbon gets when you press as hard as you can. Press lightly and it is thinner. With a mouse, which
counts as full pressure, look at the sample stroke instead: it was drawn with a light start and end.

![Pressure wired into the Ribbon's Width](manual/nodes/step-3-pressure.png)

### Step 4: drop a node on a wire

Drag **Taper** out of the **Add node** list and let go **right on the wire** between Pen path and Ribbon. It slots itself in, and the ends
of the line come to a point. Any node that gives out the same kind as it takes in can be dropped on a wire like this.

![Taper sitting in the wire between Pen path and Ribbon](manual/nodes/step-4-taper.png)

### Step 5: add a second layer

A brush can have up to 16 layers, each with its own marks and colour. This one puts stars along the same line.

1. Drag in **Points along**, **Stamps** and another **Layer**.
2. Wire **Pen path** to **Points along**. One output can feed as many nodes as you like, so the ribbon keeps its wire.
3. Wire **Points along** to **Stamps**, and **Stamps** to the new **Layer**'s Marks.
4. Wire that Layer to **Next layer** on the Brush. It becomes layer 2, in front of the ribbon.
5. Set **Spacing** to *44* and the Stamps' **Size** to *34*.

![A second row of nodes: Points along, Stamps, Layer](manual/nodes/step-5-stamps.png)

### Step 6: bring in the music

1. Drag in **Kick** and wire it to the Stamps' **Size**. The stars jump on every kick, but in between they vanish: a kick that is
   silent is 0, and 0 times 34 is nothing.
2. Drop a **Curve** on that wire. Set **Lowest** to *0.4* and **Highest** to *1.4*. Now the stars rest at 0.4 of their size
   and leap to 1.4.

A Curve after a music signal is the most useful habit in node brushes.

![Kick into Curve into the Stamps' Size](manual/nodes/step-6-kick.png)

### Step 7: give the stars colours

Drag in **Palette** and wire it to the second Layer's **Colour**. Each star takes one of its five colours. Click a swatch on the
Palette to change it.

The canvas is getting full. Press **Tidy** at the top: every node lines up on the grid, from left to right, with room for its wires. If you
liked it better before, press **Undo**.

![Palette wired into the second Layer's Colour](manual/nodes/step-7-colour.png)

### Step 8: try something that doesn't fit

Pull a wire from a **Layer** to the Ribbon's **Path**. Kinseam says why not, and nothing changes. You can't break a brush by trying,
and **Undo** takes back anything you did.

![A red note: Can't connect. A layer plugs only into the Brush](manual/nodes/step-8-refused.png)

### Step 9: pin what you want to reach on stage

Right-click the wire between **Curve** and **Stamps** and choose **Pin to properties**.

![The menu on a wire: Pin to properties, Disconnect](manual/nodes/step-9-menu.png)

A small pink tag sits in the wire. Its slider is in the panel on the right, under **Pinned**, and on the toolbar. That one slider now sets how
far the stars jump, on the strokes you have drawn already too. MIDI, Modulation and Scenes can move it.

![The pink tag of the pin in its wire, and its slider in the panel on the right](manual/nodes/step-9-pin.png)

### Step 10: look inside, then save

Click a node and press **P** for a tiny picture above it of what the brush has made up to there. When something looks wrong,
previews show you which node it starts at.

![Previews above Points along, Stamps and the second Layer](manual/nodes/step-10-previews.png)

Press **Save**, and draw on the canvas.

### Where to go from here

Small changes that make it another brush:

- Change the Stamps' **Shape**, or swap **Stamps** for **My SVG** and choose your own drawing.
- Drop **Scatter** on the wire between Points along and Stamps, and plug **Snare** into the setting called Scatter: the stars burst off the line on the snare.
- Drop **Mirror copies** on the wire between Pen path and Points along: the stars go round the canvas, the ribbon stays one.
- Drop **Travel** on the wire after **Kick**: the kick runs down the line from star to star.
- Drop **Feedback** on the wire between Stamps and its Layer: every star leaves a trail that spirals inwards.

## How nodes connect

**Drag from a socket on the right of one node to a socket on the left of another.** Dragging the other way round works too. The colour
and the shape of a socket say what kind of thing goes through it, and a wire joins two of the same kind.

| Kind | Socket | What goes through it |
|---|---|---|
| **Signal** | yellow, round | a number that changes: how hard you press, how loud the kick is |
| **Path** | teal, square | a line, or several |
| **Points** | green, diamond | places, each with a direction |
| **Marks** | orange, arrow | shapes, not coloured yet |
| **Colour** | purple, drop | a colour for each mark |
| **Layer** | white, six-sided | coloured marks, ready for the Brush |

Nearly every brush runs the same way:

> **Pen path** → *Paths, as many as you like* → **Marks** → **Layer** → **Brush**

or, with points in between:

> **Pen path** → *Paths* → **Points** → *Scatter* → **Marks that sit on points** → **Layer** → **Brush**

Signals and colours come in from the side.

**Settings are sockets too.** A yellow socket beside a setting takes any signal. A setting used less often is folded away under a line such as
**3 more settings**: click the line, or hold your wire over it, and it opens.

- **The slider is how much at full.** The signal multiplies it: Width 40 with a signal at 0.5 is 20. A Curve or Math can go above 1,
  up to the setting's own limit.
- **At 0 the setting is 0.** Put a **Curve** in between to keep some.
- **On a list**, such as the Stamps' Shape, the signal picks: 0 is the first choice, 1 the last.
- **A swatch** has a purple socket, and takes any colour node.
- A setting with no socket is set by hand.

**One output can feed many.** A socket on the left takes one wire. Drop another there and it takes the first one's place. To put two signals
into one setting, join them with **Math**.

**A Layer's Colour takes a signal as well.** It then blends between the Layer's two swatches: Pressure there goes from the first to the second as you press.

**When a kind is missing, Kinseam puts it in.** These wires add the nodes between by themselves:

| You pull | to | and get in between |
|---|---|---|
| a path | points | Points along |
| a path | marks | Ribbon |
| a path | the Brush | Ribbon and Layer |
| points | marks | Stamps |
| points | the Brush | Stamps and Layer |
| marks | the Brush | Layer |
| a signal | a swatch | Gradient |
| a colour | a setting | Read colour |

Let go on the **empty canvas** and you can choose from the nodes that fit there.

**What is refused, and why.** Only what would break the brush:

- *A layer plugs only into the Brush.* That is also why layers can never loop.
- *That would make a loop: this node already feeds the other one.* For the look of a loop, use **Feedback**.
- *A signal is a number, and that socket needs a path.* The same for points and marks. Plug it into one of that node's settings instead.
- *A setting needs a number, and this is a path.* The same for points, marks and colours in the wrong place.
- The last **Pen path** and the **Brush** can't be deleted. A brush has room for 200 nodes, 16 layers and 8 pins.

**Reading the tables below.** *Starts at* is the value on a new node. *Wire* says what a wire can do there: **all along** means the
setting can be different at every place on the line, **one value** that a signal moves it for the whole stroke at once, **colour** that it takes a colour
node, and **by hand** that it has no socket. A setting marked ° shows on the node only when it matters: *Swap fade* appears
once *Swap on* is on, *Follow* once the Brush has a **Flow**.

The pictures show each node with its preview open and what plugs into it, then what the brush makes. The line in them is pressed lightly at both ends
and hard in the middle.

<!-- From here on this page is written by tools/manual/node-guide.sh. Change tools/manual/nodes/examples.txt, not this. -->

## What plugs into what

Every node, by what comes out of it and what goes into it.

| | Comes out of | Goes into |
|---|---|---|
| **Signal** | every node under Pen, Music, Waves on the tempo, Song sections, and Time and chance, Pressure curve, Press attack, Dwell, Stroke direction, Lean direction, Strokes back, Curve, Math, Number, Fall, Delay, Remap, Stairs, Glide, Sine, Cosine, Step, Min, Max, Clamp, Absolute, Divide, Power, Remainder, Compare, Logic, Switch, Toggle, Count, Hold, Travel, Spectrum along, Pin to properties, Read colour | Curve, Math, Fall, Delay, Remap, Stairs, Glide, Sine, Cosine, Step, Min, Max, Clamp, Absolute, Divide, Power, Remainder, Compare, Logic, Switch, Toggle, Count, Hold, Travel, Pin to properties, Palette, Gradient, Spectrum, the Layer's **Colour**, and **any setting** that takes a wire |
| **Path** | Pen path, Smooth, Jitter, Wave, Speed stretch, Taper, Snap to grid, Straight runs, Scrawl, Scope, Comb, Glitch, Slice, Mirror copies, Rows, Turn, Overshoot, Orbit, Drips, Turntable, Dance, Field lines, Crawl, Grow, Rolling copies, Sound wave, Circuit | Smooth, Jitter, Wave, Speed stretch, Taper, Snap to grid, Straight runs, Scrawl, Scope, Comb, Glitch, Slice, Mirror copies, Rows, Turn, Overshoot, Orbit, Drips, Turntable, Dance, Field lines, Crawl, Grow, Points along, Marching points, Drum hits, Spray, Points in an area, Line or shape, Ribbon, Glow, Rolling copies, Nib, Calligraphy, Lines, Glitter, Music stipple, Smoke puffs, Smoke wisps, Wash, Spectrum teeth, Sound wave, Rays, Weave, Shape, Fill lines, Cells, Shards, Living cells, Contours, Particles, Vine, Roots, Mycelium, Crack, Lightning, Silk strands, Storm cloud, Circuit, Fairy lights, Tiles, Moire, Frost, Topography, Harmonic lattice |
| **Points** | Drips, Grow, Points along, Marching points, Drum hits, Spray, Points in an area, Scatter, Burst apart, Living cells, Vine, Roots, Mycelium, Circuit, Tiles, Harmonic lattice | Scatter, Burst apart, Dots, Small shapes, Flowers, Stamps, Shapes from a file, My SVG |
| **Marks** | Grow, Line or shape, Ribbon, Glow, Rolling copies, Nib, Calligraphy, Lines, Glitter, Music stipple, Smoke puffs, Smoke wisps, Wash, Spectrum teeth, Sound wave, Rays, Weave, Dots, Small shapes, Flowers, Stamps, Shapes from a file, My SVG, Shape, Fill lines, Cells, Shards, Living cells, Contours, Particles, Vine, Roots, Mycelium, Crack, Lightning, Silk strands, Storm cloud, Circuit, Fairy lights, Tiles, Moire, Frost, Topography, Harmonic lattice, Cutter, Repeat marks, Feedback | Cutter, Repeat marks, Feedback, Layer |
| **Colour** | Pin a colour, Colour, My colour, Palette, Alternate, Gradient, Ramp, Spectrum, Two textures, Mix colours, Adjust colour | Pin a colour, Adjust colour, Read colour, Layer, and **any swatch** |
| **Layer** | Layer | Brush, and nothing else |

## Signals

Numbers that change, from the pen or the music. Plug one into a setting and it turns that setting up and down.

### Signals: Pen

| Node | What it gives |
|---|---|
| **Pressure** | How hard you press, 0 to 1. A mouse counts as full. For thick and thin lines. |
| **Speed** | How fast you drew that part of the line. For lines that thin out when you flick. |
| **Tilt** | How far the pen leans, on tablets that report it. For shading with the side of the pen. |
| **Along** | 0 where the line starts, 1 where it ends. For anything that should change from one end to the other: into a Gradient's Position, for instance. |

These have no inputs. **Value** comes out, from 0 to 1, and belongs to the place on the line where the pen did it.

**Pressure at work.** Plug it into a **Ribbon**'s Width for a line that swells as you press. Put a **Curve** in between to keep some width at the lightest touch.

![Pressure at work](manual/nodes/src-pressure.png)

*Wiring:* Pen path → Ribbon → Layer → Brush; Pressure → Ribbon (Width)

#### Pressure curve

Pressure, fitted to your hand. It hears the whole range of the pen, light touches too. A mouse counts as full.

![Pressure curve at work](manual/nodes/pencurve.png)

- **Goes in:** nothing
- **Comes out:** **Value** (a signal)
- **In the picture:** Pen path → Ribbon → Layer → Brush; Pressure curve → Ribbon (Width)
- **Try:** Use it in place of Pressure when plain Pressure feels too hard or too light for your hand.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Feel | soft, normal, firm | normal | by hand | Soft: a light touch goes far. Normal: half a press is half. Firm: it takes a real press |
| Full at | 20 to 100 | 100 | by hand | How hard a press counts as all of it, in percent of what the pen can feel |

#### Press attack

How suddenly you press, like hitting a drum pad: a stab is full, a soft landing hardly anything. A mouse lands hard.

![Press attack at work](manual/nodes/penattack.png)

- **Goes in:** nothing
- **Comes out:** **Value** (a signal)
- **In the picture:** Pen path → Points along → Stamps → Layer → Brush; Press attack → Stamps (Size)
- **Try:** Plug it into **Stamps** Size: stab the pen for a splash, or land softly for hardly any.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Counts for | each press, the whole stroke | each press | by hand | Each press: around the spot where you pressed. The whole stroke: how the pen landed sets all of it |
| Full at | 10 to 100 | 50 | by hand | How much sudden pressure counts as all of it, in percent. Lower: it takes less |
| Fall time | 20 to 4000 | 300 | by hand | How long it takes to fall away along the stroke, in milliseconds |

#### Dwell

How long the pen rests in one place, like ink that spreads while you wait. It grows as you hold still, and stays.

![Dwell at work](manual/nodes/dwell.png)

- **Goes in:** nothing
- **Comes out:** **Value** (a signal)
- **In the picture:** Pen path → Ribbon → Layer → Brush; Dwell → Curve → Ribbon (Width)
- **Try:** Plug it into a **Ribbon**'s Width and the line pools like ink wherever you stop.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Full after | 100 to 8000 | 1000 | by hand | How long a rest counts as all of it, in milliseconds |
| Spread | 1 to 300 | 24 | by hand | How far it reaches along the line, either side of the place, in pixels |

#### Stroke direction

Which way the line is heading: thick downstrokes and thin upstrokes. Works with a mouse too.

![Stroke direction at work](manual/nodes/strokedirection.png)

- **Goes in:** nothing, but its settings take wires
- **Comes out:** **Value** (a signal)
- **In the picture:** Pen path → Ribbon → Layer → Brush; Stroke direction → Curve → Ribbon (Width)
- **Try:** Plug it into a **Ribbon**'s Width for thick downstrokes and thin upstrokes, as in calligraphy.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Toward | 0 to 360 | 180 | one value | The way that counts as full, like a compass, in degrees: 0 up, 90 right, 180 down, 270 left |
| Within | 10 to 180 | 180 | one value | How far off that way it still counts, in degrees. 180: it fades all the way round to the opposite. Less: only near it |
| Counts | one way, both ways | one way | by hand | One way: the opposite way is the least. Both ways: the opposite counts the same, like a flat nib |

#### Lean direction

Which way the pen leans, on tablets that report tilt. A mouse, or a pen standing straight up, gives the middle.

![Lean direction at work](manual/nodes/leandirection.png)

- **Goes in:** nothing, but its settings take wires
- **Comes out:** **Value** (a signal)
- **In the picture:** Pen path → Ribbon → Layer → Brush; Lean direction → Gradient → Layer (Colour)
- **Try:** Plug it into a **Gradient**'s Position, and rolling the pen round changes the colour.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Toward | 0 to 360 | 90 | one value | The way that counts as full, like a compass, in degrees: 0 up, 90 right, 180 down, 270 left |
| Within | 10 to 180 | 180 | one value | How far off that way it still counts, in degrees. 180: it fades all the way round to the opposite. Less: only near it |
| Counts | one way, both ways | one way | by hand | One way: the opposite way is the least. Both ways: the opposite counts the same, like a flat nib |

### Signals: Music

| Node | What it gives |
|---|---|
| **Beat** | Bass and kicks together. The best first choice when you only want it to move with the music. |
| **Level** | How loud the music is over all. Smooth: for swelling and breathing. |
| **Bass** | The low notes, bass lines included. Rounder and longer than Kick. |
| **Kick** | The kick drum: jumps on each hit and falls away fast. For anything that should punch. |
| **Snare** | The snare and claps. Usually beats two and four, so it answers the kick. |
| **Hat** | The hi-hats: small and quick. For shivers and sparkle. |
| **Highs** | The top of the sound: cymbals, air and hiss. |
| **Bright** | How bright the sound is: low when dark and muffled, high when crisp and airy |
| **Change** | How fast the sound is changing: low on held notes, high when busy or glitchy |
| **Intensity** | How intense the music is: how many hits, and how loud. It follows a build or a drop, not every beat |

These have no inputs. **Value** comes out, from 0 to 1. **When** is *live* (it goes on moving after the pen lifts) or *drawn* (each part of the line keeps the value it had when you drew it).

**Kick at work.** Plug it into **Size** and every stamp jumps on the kick. A **Curve** from 0.4 to 1.4 keeps them from vanishing in between.

![Kick at work](manual/nodes/src-kick.png)

*Wiring:* Pen path → Points along → Stamps → Layer → Brush; Kick → Curve → Stamps (Size)

#### Spectrum along

The whole sound laid out along the line: bass at one end, hats at the other, each place moving to its own notes.

![Spectrum along at work](manual/nodes/spectrumalong.png)

- **Goes in:** nothing, but its settings take wires
- **Comes out:** **Value** (a signal)
- **In the picture:** Pen path → Rays → Layer → Brush; Spectrum along → Rays (Length)
- **Try:** Plug it into the **Length** of Rays and the stroke becomes a spectrum analyser.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| From | 0 to 100 | 0 | one value | The lowest notes it hears, in percent of the way up: 0 the deepest bass |
| To | 0 to 100 | 100 | one value | The highest notes it hears, in percent of the way up: 100 the brightest hiss |
| Way | up, down, there and back | up | all along | Up: from low to high along the line. Down: from high to low. There and back: low at both ends, high in the middle |
| Later | 0 to 4 | 0 | all along | How much later the far end hears it, in seconds |

### Signals: Waves on the tempo

| Node | What it gives |
|---|---|
| **Wave 1 beat** | Rises and falls once every beat, on the tempo clock |
| **Wave 1 bar** | Rises and falls once every bar, on the tempo clock |
| **Wave 4 bars** | Rises and falls once every 4 bars, on the tempo clock |
| **Wave 16 bars** | Rises and falls once every 16 bars, on the tempo clock |

These have no inputs. **Value** comes out, from 0 to 1. **When** is *live* (it goes on moving after the pen lifts) or *drawn* (each part of the line keeps the value it had when you drew it).

### Signals: Song sections

| Node | What it gives |
|---|---|
| **Build** | Rises through a build-up in the song |
| **Drop** | 1 while the song is in a drop |
| **Breakdown** | 1 while the song is in a breakdown |

These have no inputs. **Value** comes out, from 0 to 1. **When** is *live* (it goes on moving after the pen lifts) or *drawn* (each part of the line keeps the value it had when you drew it).

### Signals: Time and chance

| Node | What it gives |
|---|---|
| **Age** | Rises from 0 to 1 over the stroke's first 8 seconds |
| **Random** | A different amount for every mark (Live: changes all the time) |
| **Noise** | Drifts smoothly along the stroke (Live: and in time) |
| **Kick random** | A new random amount for every mark on each kick drum |
| **Beat random** | A new random amount for every mark on each beat of the tempo |
| **Snare random** | A new random amount for every mark on each snare or clap |
| **Hat random** | A new random amount for every mark on each hi-hat |
| **Bar random** | A new random amount for every mark at the start of each bar |

These have no inputs. **Value** comes out, from 0 to 1. **When** is *live* (it goes on moving after the pen lifts) or *drawn* (each part of the line keeps the value it had when you drew it).

**Random at work.** Plug it into the **Size** of Dots or Stamps and no two are alike.

![Random at work](manual/nodes/src-random.png)

*Wiring:* Pen path → Points along → Dots → Layer → Brush; Random → Dots (Size)

#### Strokes back

How many strokes ago this one was drawn, so a colour or a size can run through your strokes from the newest to the oldest.

![Strokes back at work](manual/nodes/strokesback.png)

- **Goes in:** nothing, but its settings take wires
- **Comes out:** **Value** (a signal)
- **In the picture:** Pen path → Lines → Layer → Brush; Strokes back → Layer (Colour); Strokes back → Lines (Gap)
- **Try:** Plug it into **Colour** and your strokes run from the first swatch to the second as you go on drawing. Plugged into **Opacity**, **What is left** lets the oldest fade away.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Gives | how far back, what is left | how far back | by hand | How far back: 0 for the newest stroke, 1 for the last of the trail. What is left: 1, falling to 0 over the last strokes of the trail |
| Trail | 3 to 60 | 25 | one value | How many strokes the trail is long |
| Fade | 0 to 30 | 5 | one value | For what is left: how many of the oldest strokes fade out |
| Steps a minute | 0 to 300 | 0 | one value | They also grow older by themselves, so many strokes a minute. 0: only as you draw |
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| On each beat | 0 to 4 | 0 | all along | They also grow older with the music: so many strokes on each beat |

### Signals: Change a signal

#### Curve

Reshapes a signal and sets the range it covers. One Curve can feed as many settings as you like.

![Curve at work](manual/nodes/curve.png)

- **Goes in:** **Signal**
- **Comes out:** **Value** (a signal)
- **In the picture:** Pen path → Ribbon → Layer → Brush; Pressure → Curve → Ribbon (Width)
- **Try:** Put one after any signal that goes all the way down to nothing. **Lowest** is what is left when the signal is silent.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Shape | straight, ease in, ease out, smooth, step, invert | straight | all along | How it gets from the lowest to the highest |
| Lowest | -4 to 8 | 0 | all along | What it gives when the signal is at 0 |
| Highest | -4 to 8 | 1 | all along | What it gives when the signal is at 1 |

#### Math

Combines two signals: a kick that only counts when you press hard, for example.

![Math at work](manual/nodes/math.png)

- **Goes in:** **A** (a signal), **B** (a signal)
- **Comes out:** **Value** (a signal)
- **In the picture:** Pen path → Points along → Dots → Layer → Brush; Kick → Math → Dots (Size); Pressure → Math (B)
- **Try:** *Multiply* Kick and Pressure, and the kick only shows where you pressed hard.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Does | multiply, add, subtract, biggest, smallest | multiply | all along | What it does with the two |

#### Number

One number you set by hand. Plug it into several settings to move them together.

![Number at work](manual/nodes/number.png)

- **Goes in:** nothing, but its settings take wires
- **Comes out:** **Value** (a signal)
- **In the picture:** Pen path → Lines → Layer → Brush; Number → Lines (Width); Number → Lines (Gap)
- **Try:** Feed one Number to several settings and turn them all together. Add a **Pin** and that one slider sits in Properties.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Amount | 0 to 2 | 1 | all along | The number |

#### Fall

Jumps up with a signal and falls away slowly: a kick that rings on. One value for the whole stroke.

![Fall at work](manual/nodes/fall.png)

- **Goes in:** **Signal**
- **Comes out:** **Value** (a signal)
- **In the picture:** Pen path → Points along → Dots → Layer → Brush; Kick → Fall → Dots (Size)
- **Try:** Put it after **Kick** when the kick feels too short: it jumps up, then rings on.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Fall time | 0 to 4000 | 300 | one value | How long it takes to fall away, in milliseconds |

#### Delay

The same signal, later: one layer answers the kick after the other. What the pen did goes straight through.

![Delay at work](manual/nodes/delay.png)

- **Goes in:** **Signal**
- **Comes out:** **Value** (a signal)
- **In the picture:** Pen path → Points along → Dots → Layer → Brush; Kick → Delay → Curve → Dots (Size)
- **Try:** Kick straight into one layer's **Size**, and Kick through a Delay into another's: the second answers the first.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Later | 0 to 2000 | 120 | one value | How much later, in milliseconds |

#### Travel

Sends the music along the line: a kick starts at one end and runs to the other. What the pen did is in its place already, so Pressure and the like go straight through.

![Travel at work](manual/nodes/travel.png)

- **Goes in:** **Signal**
- **Comes out:** **Value** (a signal)
- **In the picture:** Pen path → Ribbon → Layer → Brush; Kick → Travel → Curve → Ribbon (Width)
- **Try:** Kick into Travel into a **Ribbon**'s Width: the kick runs down the line like a pulse.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Takes | 0 to 4 | 0.8 | all along | How long it takes from one end to the other, in seconds. 0: everywhere at once |
| Step | by the clock, on the beat | by the clock | by hand | By the clock: just as long as Takes. On the beat: the nearest part of a beat to it, from a sixteenth to eight |
| From | start, end, middle | start | all along | Where it sets out |
| Fades | 0 to 100 | 0 | all along | How much weaker it is at the far end, in percent |

### Signals: Remap

#### Remap

Takes a signal from one range to another: 0 to 1 becomes 1 to 5.

![Remap at work](manual/nodes/remap.png)

- **Goes in:** **Signal**
- **Comes out:** **Value** (a signal)
- **In the picture:** Pen path → Points along → Stamps → Layer → Brush; Kick → Remap → Stamps (Size)
- **Try:** Put it between **Kick** and **Size**: 1 at rest and 5 on the hit, and the marks jump to five times their size.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| From low | -10 to 10 | 0 | all along | The lowest the signal gets |
| From high | -10 to 10 | 1 | all along | The highest the signal gets |
| To low | -10 to 10 | 1 | all along | What the lowest becomes |
| To high | -10 to 10 | 5 | all along | What the highest becomes. Less than To low turns it upside down |
| Past the ends | stop there, go on, start over, turn back | stop there | all along | Stop there: never further than To low and To high. Go on: it may. Start over: round again from the other end. Turn back: there and back |

#### Stairs

Cuts a smooth signal into even steps.

![Stairs at work](manual/nodes/stairs.png)

- **Goes in:** **Signal**
- **Comes out:** **Value** (a signal)
- **In the picture:** Pen path → Ribbon → Layer → Brush; Along → Stairs → Ribbon (Width)
- **Try:** Put it after **Along** or a wave: the size climbs in steps instead of gliding.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Steps | 2 to 32 | 4 | one value | How many levels there are from 0 to 1 |

#### Glide

Smooths a jumpy signal: it slides to where the signal is. What the pen did goes straight through.

![Glide at work](manual/nodes/glide.png)

- **Goes in:** **Signal**
- **Comes out:** **Value** (a signal)
- **In the picture:** Pen path → Points along → Dots → Layer → Brush; Kick → Glide → Dots (Size)
- **Try:** Put it after **Kick** for a swell instead of a jump, or after **Bass** when a setting shivers.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Rise time | 0 to 4000 | 200 | one value | How long it takes to get up there, in milliseconds |
| Fall time | 0 to 4000 | 600 | one value | How long it takes to come down, in milliseconds |

### Signals: Maths

#### Sine

A smooth wave. Plug a signal in to bend it into waves, or nothing and it swings by itself.

![Sine at work](manual/nodes/sine.png)

- **Goes in:** **Signal**
- **Comes out:** **Value** (a signal)
- **In the picture:** Pen path → Ribbon → Layer → Brush; Along → Sine → Ribbon (Width)
- **Try:** Plug nothing in and plug it into **Turn**: the marks rock to and fro. Or plug **Along** in, and waves run down the line.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Waves | -16 to 16 | 1 | all along | How many waves while the signal goes from 0 to 1 |
| Starts at | 0 to 1 | 0 | all along | Where in the wave it starts: 0.5 is half a wave on |
| Gives | -1 to 1, 0 to 1 | -1 to 1 | all along | -1 to 1: as in maths, to and fro. 0 to 1: never below nothing, for a size or a width |
| Runs | by itself, always | by itself | by hand | By itself: it swings on its own only with nothing plugged in. Always: it swings on top of the signal too, so a wave runs along the line with Along plugged in |
| Waves a minute | 0 to 600 | 30 | all along | How fast it swings on its own |

#### Cosine

The same wave as Sine, a quarter ahead: with one on each side of a movement, it goes round in a circle.

![Cosine at work](manual/nodes/cosine.png)

- **Goes in:** **Signal**
- **Comes out:** **Value** (a signal)
- **In the picture:** Pen path → Rays → Layer → Brush; Along → Cosine → Rays (Length)
- **Try:** Give Across a **Sine** and Up a **Cosine** at the same speed, and what they move goes round in a circle.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Waves | -16 to 16 | 1 | all along | How many waves while the signal goes from 0 to 1 |
| Starts at | 0 to 1 | 0 | all along | Where in the wave it starts: 0.5 is half a wave on |
| Gives | -1 to 1, 0 to 1 | -1 to 1 | all along | -1 to 1: as in maths, to and fro. 0 to 1: never below nothing, for a size or a width |
| Runs | by itself, always | by itself | by hand | By itself: it swings on its own only with nothing plugged in. Always: it swings on top of the signal too, so a wave runs along the line with Along plugged in |
| Waves a minute | 0 to 600 | 30 | all along | How fast it swings on its own |

#### Step

Nothing below the edge, all of it from there up.

![Step at work](manual/nodes/step.png)

- **Goes in:** **Signal**
- **Comes out:** **Value** (a signal)
- **In the picture:** Pen path → Ribbon → Layer → Brush; Pressure → Step → Ribbon (Width)
- **Try:** Put it after **Pressure**: a light touch draws nothing, and a press all of it.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Edge | -10 to 10 | 0.5 | all along | Where it goes from 0 to 1 |
| Soft edge | 0 to 1 | 0 | all along | How gradually it goes over. 0: at once |

#### Min

The smaller of the two: B is a ceiling for A.

![Min at work](manual/nodes/min.png)

- **Goes in:** **A** (a signal), **B** (a signal)
- **Comes out:** **Value** (a signal)
- **In the picture:** Pen path → Ribbon → Layer → Brush; Pressure → Min → Ribbon (Width)
- **Try:** Put it after **Kick** with *B by hand* at 0.6, and the loudest kick is no bigger than the others.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| B by hand | -10 to 10 | 0.5 | all along | What B is while nothing is plugged into it |

#### Max

The bigger of the two: B is a floor for A.

![Max at work](manual/nodes/max.png)

- **Goes in:** **A** (a signal), **B** (a signal)
- **Comes out:** **Value** (a signal)
- **In the picture:** Pen path → Ribbon → Layer → Brush; Pressure → Max → Ribbon (Width)
- **Try:** Put it after **Pressure** with *B by hand* at 0.3, and the lightest touch still shows.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| B by hand | -10 to 10 | 0.5 | all along | What B is while nothing is plugged into it |

#### Clamp

Keeps a signal between two limits.

![Clamp at work](manual/nodes/clamp.png)

- **Goes in:** **Signal**
- **Comes out:** **Value** (a signal)
- **In the picture:** Pen path → Ribbon → Layer → Brush; Pressure → Clamp → Ribbon (Width)
- **Try:** Use it where Min and Max would both be needed.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Lowest | -10 to 10 | 0 | all along | It never gives less |
| Highest | -10 to 10 | 1 | all along | It never gives more |

#### Absolute

Drops the minus: what goes below 0 comes up again.

![Absolute at work](manual/nodes/absolute.png)

- **Goes in:** **Signal**
- **Comes out:** **Value** (a signal)
- **In the picture:** Pen path → Ribbon → Layer → Brush; Along → Sine → Absolute → Ribbon (Width)
- **Try:** Put it after a **Sine**: a bouncing ball instead of a swing.

#### Divide

A divided by B. By nothing gives 0.

![Divide at work](manual/nodes/divide.png)

- **Goes in:** **A** (a signal), **B** (a signal)
- **Comes out:** **Value** (a signal)
- **In the picture:** Pen path → Rays → Layer → Brush; Number → Divide → Rays (Length); Pressure → Divide (B)
- **Try:** Divide 1 by **Bass**, from a **Number**, and a setting shrinks as the bass grows.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| B by hand | -10 to 10 | 2 | all along | What B is while nothing is plugged into it |

#### Power

A to the power of B: above 1 only the loud parts are left, below 1 the quiet ones come up.

![Power at work](manual/nodes/power.png)

- **Goes in:** **A** (a signal), **B** (a signal)
- **Comes out:** **Value** (a signal)
- **In the picture:** Pen path → Ribbon → Layer → Brush; Pressure → Power → Ribbon (Width)
- **Try:** Put it after **Level** with *B by hand* at 3: only the loudest moments come through.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| B by hand | -10 to 10 | 2 | all along | What B is while nothing is plugged into it |

#### Remainder

What is left of A after taking B off as often as it goes: one long rise becomes many short ones.

![Remainder at work](manual/nodes/remainder.png)

- **Goes in:** **A** (a signal), **B** (a signal)
- **Comes out:** **Value** (a signal)
- **In the picture:** Pen path → Ribbon → Layer → Brush; Along → Remainder → Remap → Ribbon (Width)
- **Try:** Put it after **Along** with *B by hand* at 0.25: what would happen once along the line happens four times.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| B by hand | -10 to 10 | 0.25 | all along | What B is while nothing is plugged into it |

### Signals: Logic

#### Compare

On while A is above B, or below it, or close to it.

![Compare at work](manual/nodes/compare.png)

- **Goes in:** **A** (a signal), **B** (a signal)
- **Comes out:** **Value** (a signal)
- **In the picture:** Pen path → Ribbon → Layer → Brush; Pressure → Compare → Curve → Ribbon (Width)
- **Try:** **Kick** in A, **Snare** in B: on while the kick is the louder of the two.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| On while A is | above B, below B, close to B | above B | all along | Which way it compares |
| B by hand | -10 to 10 | 0.5 | all along | What B is while nothing is plugged into it |
| Soft edge | 0 to 1 | 0 | all along | How gradually it goes over. 0: at once |

#### Logic

On or off by two signals: only when the kick and the snare hit together, for example.

![Logic at work](manual/nodes/logic.png)

- **Goes in:** **A** (a signal), **B** (a signal)
- **Comes out:** **Value** (a signal)
- **In the picture:** Pen path → Points along → Stamps → Layer → Brush; Kick → Logic → Curve → Stamps (Size); Pressure → Logic (B)
- **Try:** **Kick** in A and **Breakdown** in B, with *A without B*: the kick counts, but not in the breakdown.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| On with | both, either, only one, neither, not both, A without B, not A | both | all along | Both: A and B. Either: one of them will do. Only one: not when both are on. Neither, Not both, A without B and Not A turn it round |
| Counts above | 0 to 2 | 0.5 | all along | How high a signal must be to count as on |

#### Switch

Lets one of two signals through, and a third says which.

![Switch at work](manual/nodes/switch.png)

- **Goes in:** **Which** (a signal), **While off** (a signal), **While on** (a signal)
- **Comes out:** **Value** (a signal)
- **In the picture:** Pen path → Ribbon → Layer → Brush; Pressure → Switch (Which); Along → Sine → Switch (While on); Switch → Ribbon (Width)
- **Try:** Plug **Drop** into *Which*: one movement all through the song, and another one from the drop on.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Off by hand | -10 to 10 | 0 | all along | What it gives while off, with nothing plugged into While off |
| On by hand | -10 to 10 | 1 | all along | What it gives while on, with nothing plugged into While on |
| Changes | at once, blend | at once | all along | At once: over at Counts above. Blend: as far over as Which is high |
| Counts above | 0 to 2 | 0.5 | all along | How high a signal must be to count as on |

#### Toggle

One hit turns it on, the next turns it off. One value for the whole stroke.

![Toggle at work](manual/nodes/toggle.png)

- **Goes in:** **Hit** (a signal)
- **Comes out:** **Value** (a signal)
- **In the picture:** Pen path → Points along → Stamps → Layer → Brush; Kick → Toggle → Curve → Stamps (Size)
- **Try:** Plug **Kick** in: big on one kick, small on the next.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Starts | off, on | off | all along | How it stands before the first hit |
| Counts above | 0 to 2 | 0.5 | all along | How high a signal must be to count as on |

#### Count

Counts hits: climbs a step on each, or lets only every fourth through. One value for the whole stroke.

![Count at work](manual/nodes/count.png)

- **Goes in:** **Hit** (a signal)
- **Comes out:** **Value** (a signal)
- **In the picture:** Pen path → Points along → Stamps → Layer → Brush; Kick → Count → Curve → Stamps (Size)
- **Try:** Count **Kick** to 4, *only the last*: something that happens on every fourth kick.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Counts to | 2 to 32 | 4 | one value | How many hits before it starts over |
| Gives | climbs, only the last | climbs | all along | Climbs: from 0 up to 1, a step a hit. Only the last: that hit goes through, the others are left out |
| Counts above | 0 to 2 | 0.5 | all along | How high a signal must be to count as on |

#### Hold

Takes the signal at each hit and keeps it until the next. With nothing plugged into Signal it takes a new number by chance. One value for the whole stroke.

![Hold at work](manual/nodes/hold.png)

- **Goes in:** **Signal**, **Hit** (a signal)
- **Comes out:** **Value** (a signal)
- **In the picture:** Pen path → Points along → Stamps → Layer → Brush; Bass → Hold → Stamps (Size); Kick → Hold (Hit)
- **Try:** **Bass** in Signal and **Snare** in Hit: the size jumps on the snare to what the bass was just then, and stays.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Counts above | 0 to 2 | 0.5 | all along | How high a signal must be to count as on |

### Signals: Properties

#### Pin to properties

Puts a slider in Properties. The signal goes straight through at 100%, and the slider turns it down or up. With nothing plugged in, it is a plain slider for the setting it feeds.

![Pin to properties at work](manual/nodes/pin.png)

- **Goes in:** **In** (a signal)
- **Comes out:** **Out** (a signal)
- **In the picture:** Pen path → Ribbon → Layer → Brush; Pressure → Pin to properties → Ribbon (Width)
- **Try:** Put one on the wires you will want to reach during a show. MIDI, Modulation and Scenes can all move it.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Slider | 0 to 2 | 1 | all along | 1 lets the signal straight through |
| Affects | all, new, drawn | all | all along | All strokes: moving it changes the strokes on the canvas too. New strokes: only the ones you draw next. As drawn: turn it while you draw, and the line changes from there on |

#### Pin a colour

Puts a swatch in Properties. The incoming colour goes straight through until you pick a swatch; the slider sets how much of the swatch takes over. With nothing plugged in, the swatch is the colour.

![Pin a colour at work](manual/nodes/cpin.png)

- **Goes in:** **In** (a colour)
- **Comes out:** **Out** (a colour)
- **In the picture:** Pen path → Ribbon → Layer → Brush; Colour → Pin a colour → Layer (Colour)
- **Try:** Pin the colour you change most, and it sits in Properties as a swatch.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Swatch | a colour |  | colour | The colour that takes over |
| Take over | 0 to 1 | 0 | all along | 0: the incoming colour goes straight through. 1: all swatch |
| Affects | all, new | all | all along | All strokes: moving it changes the strokes on the canvas too. New strokes: only the ones you draw next |

## Paths

The line you draw, and the nodes that bend it, cut it, copy it and grow from it.

### Paths: Start here

#### Pen path

The line you draw. Every branch of the brush starts here.

![Pen path at work](manual/nodes/pen.png)

- **Goes in:** nothing
- **Comes out:** **Path**
- **In the picture:** Pen path → Ribbon → Layer → Brush
- **Try:** It is always there. Wire it to as many nodes as you like: every wire is another branch of the brush.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Pen | draw, close the loop, tap to fill | draw | by hand | Draw: the line you draw. Close the loop: it joins its ends when the pen lifts, for the nodes that fill an area. Tap to fill: tap inside lines already on the canvas, and the path is the edge of the area they enclose |
| Gap ° | 0 to 20 | 4 | by hand | Tap to fill: gaps in the lines up to this many pixels wide count as closed |

### Paths: Bend

#### Smooth

Irons out bumps in the path.

![Smooth at work](manual/nodes/smooth.png)

- **Goes in:** **Path**
- **Comes out:** **Path**
- **In the picture:** Pen path → Smooth → Ribbon → Layer → Brush
- **Try:** Put it straight after **Pen path** to calm a shaky hand. Everything after it follows the smoother line.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Smooth | 0 to 100 | 40 | one value | Rounds off the wobbles in your hand |

#### Jitter

Shakes the path so it looks hand drawn.

![Jitter at work](manual/nodes/jitter.png)

- **Goes in:** **Path**
- **Comes out:** **Path**
- **In the picture:** Pen path → Jitter → Ribbon → Layer → Brush
- **Try:** A little makes clean lines look drawn by hand. Plug **Snare** in and the line shivers on the snare.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Jitter | 0 to 40 | 8 | all along | Shakes the path off its line, in pixels |
| Bumps apart | 4 to 100 | 24 | all along | How far apart the shakes are, in pixels: near each other it trembles, far apart it wanders |
| Loops | 0 to 100 | 0 | all along | Shakes it back and forth along the path too, so it loops over itself like a scribble |

#### Wave

Swings the path from side to side.

![Wave at work](manual/nodes/wave.png)

- **Goes in:** **Path**
- **Comes out:** **Path**
- **In the picture:** Pen path → Wave → Ribbon → Layer → Brush
- **Try:** Plug **Bass** into the setting called Wave and the line swings wider with the bass.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Wave | 0 to 60 | 16 | all along | A wave along the stroke: how far it swings, in pixels |
| Wave length | 10 to 400 | 80 | one value | How long one wave is, in pixels |

#### Speed stretch

Fast moves throw the line ahead of the pen, so it swings wide and loops.

![Speed stretch at work](manual/nodes/stretch.png)

- **Goes in:** **Path**
- **Comes out:** **Path**
- **In the picture:** Pen path → Speed stretch → Line or shape → Layer → Brush
- **Try:** Put it straight after the **Pen path**: it goes by how fast the pen itself moved.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Amount | 0 to 35 | 15 | all along | How far fast moves throw it. Plug a signal in and the music throws it |

#### Taper

Thins whatever is drawn along the path towards its ends.

![Taper at work](manual/nodes/taper.png)

- **Goes in:** **Path**
- **Comes out:** **Path**
- **In the picture:** Pen path → Taper → Ribbon → Layer → Brush
- **Try:** Put it just before a **Ribbon** or **Lines** for brush-like ends.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Taper | 0 to 100 | 70 | one value | Thins the start and the end of the stroke |

#### Snap to grid

Pulls the path onto a grid, and can run it in straight steps.

![Snap to grid at work](manual/nodes/grid.png)

- **Goes in:** **Path**
- **Comes out:** **Path**
- **In the picture:** Pen path → Snap to grid → Ribbon → Layer → Brush
- **Try:** Set **Runs** to *45* or *90* for circuit boards and city maps.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Grid | 0 to 100 | 40 | one value | Snaps the path's points to a grid this many pixels (0: off) |
| Runs | free, 45, 90 | free | all along | Free: as drawn. 45 or 90: straight runs that turn by that many degrees |

#### Straight runs

Turns the line into straight runs along, across and slantwise, with sharp corners, like a circuit or a letter.

![Straight runs at work](manual/nodes/runs.png)

- **Goes in:** **Path**
- **Comes out:** **Path**
- **In the picture:** Pen path → Straight runs → Line or shape → Layer → Brush
- **Try:** A low **Corner** keeps small letters readable; a high one makes long, clean lines. Give it to **Line or shape** with **Corners** on straight.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Amount | 0 to 100 | 100 | one value | 0: your line as drawn. 100: all straight. In between: a blend |
| Corner | 6 to 100 | 24 | one value | How far your hand strays before a run turns. Low: many short runs. High: long clean ones |

#### Scrawl

Scribbles loops along the path.

![Scrawl at work](manual/nodes/scrawl.png)

- **Goes in:** **Path**
- **Comes out:** **Path**
- **In the picture:** Pen path → Scrawl → Ribbon → Layer → Brush
- **Try:** Keep the marks after it thin: this node draws a lot of line.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Scrawl | 0 to 80 | 20 | one value | Scribbles loops along the path, this many pixels round |

#### Scope

Puts the music's waveform in the path, like an oscilloscope.

![Scope at work](manual/nodes/scope.png)

- **Goes in:** **Path**
- **Comes out:** **Path**
- **In the picture:** Pen path → Scope → Ribbon → Layer → Brush
- **Try:** Draw a long, slow line and let the music shake it.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Scope | 0 to 100 | 40 | one value | The live waveform in the path, like an oscilloscope: how far it swings, in pixels |

#### Comb

Stands the music's spectrum up along the path like the teeth of a comb.

![Comb at work](manual/nodes/comb.png)

- **Goes in:** **Path**
- **Comes out:** **Path**
- **In the picture:** Pen path → Comb → Ribbon → Layer → Brush
- **Try:** Follow it with a thin **Ribbon** or **Lines** for a comb of sound.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Comb | 0 to 100 | 40 | one value | The spectrum as teeth along the path (low notes at the start): how tall at full, in pixels |

#### Glitch

Cuts the path into slices and shifts some sideways, new ones on each kick.

![Glitch at work](manual/nodes/glitch.png)

- **Goes in:** **Path**
- **Comes out:** **Path**
- **In the picture:** Pen path → Glitch → Ribbon → Layer → Brush
- **Try:** Put it last among the Paths, so it cuts up everything before it.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Glitch | 0 to 100 | 30 | one value | Cuts the path into slices and shifts some sideways, new ones on each kick: how far, in pixels |
| Slice | 3 to 200 | 40 | one value | How long the slices are, in pixels |

#### Orbit

A point on a gear that rides along the path: loops, petals and lace. Plug Wave 1 bar into Start and the gear rolls.

![Orbit at work](manual/nodes/orbit.png)

- **Goes in:** **Path**
- **Comes out:** **Path**
- **In the picture:** Pen path → Orbit → Ribbon → Layer → Brush
- **Try:** Plug **Wave 1 bar** into **Start** and the gear rolls along your line in time.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Radius | 0 to 300 | 24 | all along | How far the point is from the path, in pixels |
| Turn every | 4 to 400 | 40 | all along | How far the gear rides for each time round, in pixels |
| Second arm | 0 to 100 | 50 | all along | A small arm at the end of the first, turning the other way, in percent of Radius. 0: plain loops |
| Gear | 1 to 9 | 3 | one value | How many times the second arm turns while the first goes round once: more makes more petals |
| Start | 0 to 360 | 0 | one value | Where on the gear the point starts, in degrees. With a signal it rolls |

#### Turntable

The path turns about the middle of the canvas, or about its own, each stroke at a speed of its own. It waits for the pen to lift.

![Turntable at work](manual/nodes/turntable.png)

- **Goes in:** **Path**
- **Comes out:** **Path**
- **In the picture:** Pen path → Turntable → Line or shape → Layer → Brush
- **Try:** Set **Slowest** and **Fastest** the same and all your strokes turn together, like one drawing on a record player.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| About | a point of the canvas, its own middle | a point of the canvas | by hand | What it turns about. A point of the canvas: where Across and Down put it |
| Slowest | 0 to 720 | 0 | one value | The slowest a stroke turns, in degrees a second |
| Fastest | 0 to 720 | 120 | one value | The fastest a stroke turns, in degrees a second |
| Ways | both ways, clockwise | both ways | by hand | Both: each stroke goes one way or the other, by chance |
| Across | -50 to 150 | 50 | all along | The point it turns about, in percent of the canvas's width. 50: the middle |
| Down | -50 to 150 | 50 | all along | The point it turns about, in percent of the canvas's height. 50: the middle |
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| React | 0 to 100 | 50 | one value | 0: it turns steadily. 100: only the music turns it, in bursts, and it stops when it is quiet |

#### Dance

The path swells with the beat and the sound wave ripples along it, each line about its own middle. It waits for the pen to lift.

![Dance at work](manual/nodes/dance.png)

- **Goes in:** **Path**
- **Comes out:** **Path**
- **In the picture:** Pen path → Dance → Ribbon → Layer → Brush
- **Try:** Put it after any path, a **Scrawl** or **Field lines**, to make it dance.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| Swell | 0 to 200 | 50 | one value | How much the bass and the kicks swell it, in percent |
| Ripple | 0 to 200 | 50 | one value | How far the sound wave pushes it from side to side, in percent |

#### Crawl

Shows only part of the path, which travels along it after you let go.

![Crawl at work](manual/nodes/crawl.png)

- **Goes in:** **Path**
- **Comes out:** **Path**
- **In the picture:** Pen path → Crawl → Ribbon → Layer → Brush
- **Try:** Set **Moves** to *Inch* and the line steps forward on each kick.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Crawl | 0 to 100 | 40 | one value | How much of the line shows, in percent. 0: all of it, standing still |
| Moves | inch, glide, bounce, comet | inch | all along | Inch: a step on each kick. Glide: steadily, round and round. Bounce: there and back. Comet: a glide with a thin tail |
| Inch | 1 to 100 | 15 | one value | How far it goes, in percent of the line: on each kick (inch), or on each beat (glide, bounce, comet) |

### Paths: Copy and grow

#### Slice

Cuts the path into separate pieces with gaps between them.

![Slice at work](manual/nodes/slice.png)

- **Goes in:** **Path**
- **Comes out:** **Path**
- **In the picture:** Pen path → Slice → Ribbon → Layer → Brush
- **Try:** Follow it with a wide **Ribbon** for dashes, or a **Taper** for grains of rice.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Slice | 3 to 200 | 40 | one value | How long the slices are, in pixels |
| Gap | 0 to 100 | 10 | one value | Space between the pieces, in pixels |

#### Mirror copies

Repeats the path around the middle of the canvas.

![Mirror copies at work](manual/nodes/mirror.png)

- **Goes in:** **Path**
- **Comes out:** **Path**
- **In the picture:** Pen path → Mirror copies → Ribbon → Layer → Brush
- **Try:** Draw away from the middle of the canvas and five more hands draw with you.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Kind | mirror, kaleido | kaleido | all along | Mirror: left to right, then up and down (3 at most). Kaleido: turned round the middle |
| Copies | 0 to 12 | 3 | one value | How many more besides the one you draw. One value for the whole stroke |

#### Rows

Repeats the path in a row.

![Rows at work](manual/nodes/rows.png)

- **Goes in:** **Path**
- **Comes out:** **Path**
- **In the picture:** Pen path → Rows → Ribbon → Layer → Brush
- **Try:** A big **Copies** and a small step fills the canvas with echoes of your line.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Copies | 0 to 12 | 3 | one value | How many more besides the one you draw. One value for the whole stroke |
| Row step | 0 to 400 | 40 | one value | How far each steps on from the one before, in pixels |
| Row angle | 0 to 360 | 0 | one value | Which way they step, degrees (0 right, 90 down) |
| Row scale | -50 to 50 | 0 | one value | Each this percent bigger (below 0 smaller) than the one before |

#### Turn

Turns the path round its own middle, with copies spread evenly. Plug Beat into By and it spins.

![Turn at work](manual/nodes/turn.png)

- **Goes in:** **Path**
- **Comes out:** **Path**
- **In the picture:** Pen path → Turn → Ribbon → Layer → Brush
- **Try:** Plug **Wave 1 bar** into **By** and the copies fan open and closed once a bar.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Copies | 0 to 12 | 3 | one value | How many more besides the one you draw. One value for the whole stroke |
| Turn | 0 to 360 | 360 | one value | How far it turns, in degrees |
| By | 0 to 1 | 1 | one value | How much of the turn: 0 none, 1 all of it |

#### Overshoot

Flings copies of the path off itself, the way you were going and further where you drew faster: shells, wings, folded paper. Plug Bass into Throw and it breathes.

![Overshoot at work](manual/nodes/overshoot.png)

- **Goes in:** **Path**
- **Comes out:** **Path**
- **In the picture:** Pen path → Overshoot → Ribbon → Layer → Brush
- **Try:** Draw fast. The faster you go, the further the copies fly.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Throw | 0 to 300 | 60 | all along | How far the last copy flies where you drew at full speed, in pixels |
| Sideways | -100 to 100 | 0 | all along | 0: straight on, the way you were going. 100: square off to one side, -100 to the other |
| Copies | 0 to 24 | 8 | one value | How many copies, evenly spread from the line out to the furthest. 0: just the line |
| Detail | 10 to 100 | 100 | all along | Fewer of them, each wider, so it looks as full and moves more lightly: 50 is half as many. Plug a signal in and it fills up with the music |

#### Drips

Paint that runs down: a little anywhere, and most where the pen was slow or waited. It runs for a moment after you draw, then it is dry. Tips are the ends, for a drop on each.

![Drips at work](manual/nodes/drips.png)

- **Goes in:** **Path**
- **Comes out:** **Drips** (a path), **Tips** (points)
- **In the picture:** Pen path → Ribbon → Layer → Brush; Pen path → Drips → Ribbon → Layer → Brush; Drips (Tips) → Dots → Layer → Brush
- **Try:** Draw slowly, or stop for a moment, to get more of them. Put **Dots** on the **Tips** for a drop at each end.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Length | 0 to 600 | 90 | all along | How far the longest run, in pixels |
| Amount | 0 to 100 | 40 | all along | How many there are: 0 none |
| Runs for | 0 to 10 | 1.5 | one value | How long each takes to run down, in seconds. 0: at once |

#### Field lines

Many lines that start round the path and wander side by side through an unseen field, like combed hair or iron filings.

![Field lines at work](manual/nodes/fieldlines.png)

- **Goes in:** **Path**
- **Comes out:** **Path**
- **In the picture:** Pen path → Field lines → Lines → Layer → Brush; Along → Layer (Colour)
- **Try:** Turn up **Stir** and the lines sway with the music like grass.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Density | 1 to 30 | 6 | one value | How many lines start at each place |
| Length | 10 to 600 | 120 | one value | How long each line is, in pixels |
| Turbulence | 1 to 10 | 3 | all along | How twisty the field is |
| Swirls | 1 to 100 | 25 | one value | How big the swirls in the field are |
| Spread | 0 to 150 | 20 | one value | How far from the path they start, in pixels |
| Spacing | 1 to 80 | 12 | one value | How far apart the places are where they start, in pixels |
| Field | 0 to 100 | 20 | all along | Another number is another field |
| Drift | 0 to 100 | 20 | one value | How much the field changes along the path |
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| Longer on the beat | 0 to 200 | 50 | one value | Lines you draw on a beat come out longer, in percent |
| Stir | 0 to 100 | 0 | one value | The music stirs the field, and the lines sway like grass in the wind. It costs more: every line is worked out again |
| The field is | rough, smooth | rough | by hand | Rough: lines like hair. Smooth: long clean currents, as of water |
| Lines in all | 0 to 400 | 0 | one value | So many lines, however long the path is. 0: Density and Spacing say how many |
| Swing on the kick | 0 to 100 | 0 | one value | Each kick swings the whole field round, and it swings back |
| Length with the bass | 0 to 100 | 0 | one value | The lines reach further as the bass gets louder. At 50: from about half as long to nearly half as long again |

#### Grow

Grows branches out of a path. The branches are paths themselves, every tip is a point you can put a mark on, and Marks are the branches ready to colour. Give it a Speed and it grows with the music.

![Grow at work](manual/nodes/grow.png)

- **Goes in:** **Path**
- **Comes out:** **Branches** (a path), **Tips** (points), **Marks**
- **In the picture:** Pen path → Ribbon → Layer → Brush; Pen path → Grow → Ribbon → Layer → Brush; Grow (Tips) → Stamps → Layer → Brush
- **Try:** Three outputs: **Branches** is a path for a Ribbon, **Tips** are points for Stamps, and **Marks** go straight into a Layer.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Form | needles, roots, threads, bolts, traces, cracks | roots | all along | What it grows like |
| Towards | out, down, up, along, any | out | all along | Which way it grows |
| Seeds | 1 to 20 | 4 | one value | How many branches start from the stroke, per 100 px of it |
| Length | 10 to 400 | 120 | one value | How long the longest branch is, in pixels |
| Branches | 0 to 4 | 2 | one value | Levels of branching. 0: no side branches; each level costs more |
| Spread | 5 to 90 | 40 | one value | The angle side branches leave at, in degrees |
| Wander | 0 to 100 | 30 | one value | How much a branch meanders |
| Tips | 0 to 100 | 85 | one value | How fine the branches get towards their tips. 0 keeps the width, 100 ends in a point |
| Seek ° | 0 to 400 | 0 | one value | How far a tip senses another stroke, in pixels; it bends to it and joins it with a node. 0: off |
| Width ° | 0.5 to 80 | 3 | all along | On the Marks output: how wide the branches are, in pixels |
| Colours run ° | along, branch | along | all along | On the Marks output. Along: the colours change as it grows out. Branch: each branch has one colour |
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| Speed | 0 to 2000 | 0 | one value | How fast it grows, in pixels a second. 0: it appears all at once |
| Spurts ° | 0 to 100 | 40 | one value | How much faster it grows with the bass |
| Still ° | 0 to 100 | 50 | one value | How fast it keeps growing in silence, % of Speed. 0 waits for the music |
| Glow | 0 to 100 | 0 | one value | On each kick a bright band runs out along the branches (sap, a pulse, a flash): how bright. 0 off |

## Points

Places along a path, or inside it. Nothing shows until you put a mark on them.

### Points: Place

#### Points along

Places points along a path.

![Points along at work](manual/nodes/along.png)

- **Goes in:** **Path**
- **Comes out:** **Points**
- **In the picture:** Pen path → Points along → Dots → Layer → Brush
- **Try:** The usual step between a path and **Dots**, **Stamps** or **My SVG**. **Spacing** is how close together they sit.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Spacing | 2 to 200 | 14 | all along | Space between marks along the stroke, in pixels |
| Follow ° | 0 to 100 | 100 | one value | How much this layer flows with the stroke's Flow, in percent: 0 stays where you drew it, 100 flows fully. A ribbon that stays while its dots drift, or the other way round |

#### Marching points

Points spread along a path that march on with the music: gliding when it is loud, jumping on every beat. What runs off the end comes in at the start.

![Marching points at work](manual/nodes/march.png)

- **Goes in:** **Path**
- **Comes out:** **Points**
- **In the picture:** Pen path → Marching points → Small shapes → Layer → Brush; Random → Layer (Colour)
- **Try:** For anything that should run along a stroke: put **Small shapes**, **Dots**, **Stamps** or your own SVG on the points. The points keep their colour and shape as they go.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Spacing | 4 to 80 | 18 | one value | How far apart they are, in pixels |
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| Speed | 0 to 100 | 40 | one value | How fast they glide, and how far they jump |
| Glide | 0 to 100 | 100 | one value | They glide faster the louder it is. 0: not at all |
| Jump | 0 to 100 | 100 | one value | They jump on every beat. 0: not at all |
| Follow ° | 0 to 100 | 100 | one value | How much this layer flows with the stroke's Flow, in percent: 0 stays where you drew it, 100 flows fully. A ribbon that stays while its dots drift, or the other way round |

#### Drum hits

Points that the drums throw down: at the pen while you draw, and stepping along the stroke once you let go. Harder hits make bigger marks.

![Drum hits at work](manual/nodes/drumhits.png)

- **Goes in:** **Path**
- **Comes out:** **All of them** (points), **Kicks and pen** (points), **Snares** (points), **Hats** (points)
- **In the picture:** Pen path → Drum hits → Stamps → Layer → Brush
- **Try:** Put **Stamps**, **My SVG** or **Shapes from a file** on the points. To colour the drums apart, give **Kicks**, **Snares** and **Hats** a layer each.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Spacing | 0 to 300 | 50 | one value | Points along the pen as well, so far apart. 0: only where you touch down, and the hits |
| Step | 8 to 200 | 36 | one value | How far along the stroke the next hit lands, after you let go |
| Goes on | the newest stroke, every stroke, not at all | the newest stroke | by hand | After you let go, the hits go on along: the newest stroke, every stroke, or none |
| Keeps | 1 to 300 | 60 | one value | How many hits after you let go stay. A new one then takes the oldest one's place |
| Fade | 0 to 10 | 0 | all along | Seconds until a point has faded away. 0: they stay |
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| Kick | 0 to 200 | 100 | one value | How big a kick's mark is, in percent. 0: none |
| Snare | 0 to 200 | 100 | one value | How big a snare's mark is, in percent. 0: none |
| Hat | 0 to 200 | 0 | one value | How big a hi-hat's mark is, in percent. 0: none |
| Punch | 0 to 100 | 60 | one value | How much bigger a hard hit's mark is than a soft one's |
| Follow ° | 0 to 100 | 100 | one value | How much this layer flows with the stroke's Flow, in percent: 0 stays where you drew it, 100 flows fully. A ribbon that stays while its dots drift, or the other way round |

#### Spray

Paint from a can: points thrown all round the path, more of them where the pen waits. Give them Dots, Stamps or your own SVG.

![Spray at work](manual/nodes/spray.png)

- **Goes in:** **Path**
- **Comes out:** **Points**
- **In the picture:** Pen path → Spray → Dots → Layer → Brush
- **Try:** Hold the pen still and paint builds up in one place. **Pattern** makes flowers or rings of it.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Radius | 1 to 300 | 24 | all along | How far from the line they land, in pixels |
| Density | 0 to 400 | 40 | all along | How many there are to every 100 pixels of line |
| Pattern | loose, sunflower, rings | loose | by hand | Loose: anywhere, like paint. Sunflower: one flower of seeds after another. Rings: circles in circles |
| Soft edge | 0 to 100 | 30 | all along | How much they thin out towards the edge, in percent |
| Builds up | 0 to 200 | 50 | all along | How fast more comes while you hold the pen still, in percent, for up to 4 seconds |
| Detail | 10 to 100 | 100 | all along | Fewer of them, each bigger, so it looks as full and moves more lightly: 50 is half as many. Plug a signal in and it fills up with the music |
| Follow ° | 0 to 100 | 100 | one value | How much this layer flows with the stroke's Flow, in percent: 0 stays where you drew it, 100 flows fully. A ribbon that stays while its dots drift, or the other way round |

#### Points in an area

Fills the area a path goes round with points, in rows.

![Points in an area at work](manual/nodes/area.png)

- **Goes in:** **Path**
- **Comes out:** **Points**
- **In the picture:** Pen path → Points in an area → Stamps → Layer → Brush
- **Try:** Set **Pen path** to *close the loop*, then draw a shape: it fills with rows of whatever you plug in after.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Spacing | 2 to 200 | 14 | one value | Space between the points along a row, in pixels |
| Angle | 0 to 180 | 0 | one value | Which way the rows run, in degrees |
| Scatter | 0 to 300 | 0 | all along | Throws the points off their places, in pixels |
| Follow ° | 0 to 100 | 100 | one value | How much this layer flows with the stroke's Flow, in percent: 0 stays where you drew it, 100 flows fully. A ribbon that stays while its dots drift, or the other way round |
| Rows | 0 to 120 | 0 | one value | How far apart the rows are, in pixels. 0: as far as the points in them |
| At the edge | whole, trimmed | whole | by hand | Whole: marks may reach over the edge. Trimmed: they are cut off at it |

### Points: Move

#### Scatter

Throws points off their places.

![Scatter at work](manual/nodes/scatter.png)

- **Goes in:** **Points**
- **Comes out:** **Points**
- **In the picture:** Pen path → Points along → Scatter → Dots → Layer → Brush
- **Try:** Plug **Kick** into the setting called Scatter and the marks burst off the line.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Scatter | 0 to 300 | 24 | all along | Throws marks off the line, in pixels |
| Throw | any way, along, across | any way | by hand | Any way: all round. Along: forwards, the way you draw, like flicked paint. Across: off to both sides |

#### Burst apart

A kick throws the points off in all directions, and springs pull them back to their places. Or they burst once, as the pen lifts, and fade away.

![Burst apart at work](manual/nodes/burstapart.png)

- **Goes in:** **Points**
- **Comes out:** **Points**
- **In the picture:** Pen path → Points along → Burst apart → Dots → Layer → Brush
- **Try:** Put it between any points and what is drawn on them: **Points along**, then this, then **Small shapes** or **Flowers**. Set **Bursts** to once for fireworks.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Bursts | once, each kick | each kick | all along | Once: as the pen lifts; then the stroke fades and leaves the canvas. Each kick: it stays, and bursts again and again |
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| Force | 0 to 100 | 50 | all along | How hard they are thrown |
| Return | 1 to 100 | 30 | all along | Each kick: how fast they spring back |
| Life | 0.5 to 10 | 3 | all along | Once: seconds until they have faded away |

## Marks

What is really drawn: bands, lines, dots, stamps and fills.

### Marks: Along a path

#### Line or shape

The path as Kinseam's toolbar draws a stroke: a line of its weight, or a filled shape.

![Line or shape at work](manual/nodes/drawnline.png)

- **Goes in:** **Path**
- **Comes out:** **Marks**
- **In the picture:** Pen path → Line or shape → Layer → Brush; Along → Layer (Colour)
- **Try:** For a plain line that follows the toolbar. Use **Ribbon** when the pressure should shape it.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Draw | as the toolbar says, a line, filled, by its shape | as the toolbar says | by hand | Toolbar: Line or Fill, as it was set when you drew the stroke. Or always the one. By its shape: filled if it goes round something, else a line |
| Weight | 10 to 500 | 100 | one value | In percent of the toolbar's line weight |
| Size | 0 to 80 | 0 | all along | How thick the line is in pixels, whatever the toolbar says. A signal can make it swell and thin along the way. 0: the toolbar's weight |
| Corners | smooth, straight | smooth | by hand | Smooth: curves through the pen's points. Straight: from point to point |

#### Ribbon

A filled band along a path.

![Ribbon at work](manual/nodes/ribbon.png)

- **Goes in:** **Path**
- **Comes out:** **Marks**
- **In the picture:** Pen path → Ribbon → Layer → Brush
- **Try:** The plainest way to draw a line, and the best place to start.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Width | 0.5 to 80 | 10 | all along | How wide the ribbon is, in pixels |
| Follow ° | 0 to 100 | 100 | one value | How much this layer flows with the stroke's Flow, in percent: 0 stays where you drew it, 100 flows fully. A ribbon that stays while its dots drift, or the other way round |

#### Glow

A line of light, as a lamp leaves it on a long exposure: a thin white-hot core in halos that get wider and fainter. Give it a Ramp whose colours slide.

![Glow at work](manual/nodes/glow.png)

- **Goes in:** **Path**
- **Comes out:** **Marks**
- **In the picture:** Pen path → Glow → Layer → Brush; Ramp → Layer (Colour)
- **Try:** Give its layer a **Ramp** with **Ping pong** once and **Slide** on time, and the colours run along the light. A second layer of **Particles** thrown on hats makes sparks.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Width | 0 to 160 | 40 | all along | How wide the whole glow is, core and halos together, in pixels |
| Glow | 0 to 100 | 60 | all along | How strong the halos are, in percent |
| White core | 0 to 100 | 80 | all along | How white-hot the core is, in percent. 0: it has the layer's colour |
| Breathe | 0 to 50 | 15 | all along | How much the halos come and go by themselves, slowly, in percent. In silence they nearly hold still |
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| Bloom | 0 to 100 | 0 | all along | The bass makes the halos wider and stronger, in percent |
| Strobe | 0 to 100 | 0 | all along | A kick breaks the line into dashes for a moment, in percent. 100: every other piece goes dark |
| Flicker | 0 to 100 | 0 | all along | Busy music makes the halos flicker, in percent |

#### Rolling copies

Copies of the line beside it, or of a closed shape around it or inside it. Each beat rolls them out from the stroke and lets them back in. The copies outside go behind the stroke, those inside in front of it.

![Rolling copies at work](manual/nodes/rolling.png)

- **Goes in:** **Path**
- **Comes out:** **Copies outside** (marks), **The stroke** (marks), **Copies inside** (marks), **The copies, as paths** (a path)
- **In the picture:** Pen path → Rolling copies → Layer → Brush; Rolling copies (The stroke) → Layer (Marks); Layer → Brush; Ramp → Layer (Colour); Ramp → Layer (Colour)
- **Try:** Give all three outputs a layer of their own and the same **Ramp**. **The copies, as paths** lets you put anything on the copies: stamps, dashes, a glow.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Copies | 1 to 24 | 3 | one value | How many on a side |
| Gap | 3 to 80 | 16 | all along | Space between them, in pixels |
| Side | outside, inside, both | outside | by hand | Outside: around a shape, on the left of a line. Inside: into a shape, on the right of a line |
| Draw | as the toolbar says, a line, filled | as the toolbar says | by hand | Toolbar: Line or Fill, as it was set when you drew the stroke. Or always the one |
| Thin | 10 to 100 | 50 | all along | Copies drawn as lines: how thick, in percent of the stroke's line |
| Rest | 0 to 100 | 100 | all along | Copies drawn as lines: how far apart they sit between beats, in percent of the Gap. 0: tucked into the stroke. Filled ones always go back in |
| Fade | 0 to 100 | 40 | all along | How much fainter the furthest copies are, in percent |
| Colours run | copy by copy, along each, both | copy by copy | by hand | Copy by copy: the stroke has the first colour, the last copy the last. Along each: every line and shape blends from the first into the last. Both: along each, a step further on every copy. Give the layers a Ramp |
| Colour angle ° | 0 to 360 | 90 | all along | Along each: which way the colours cross a closed shape, in degrees. 90: from top to bottom |
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| Reach | 0 to 100 | 60 | all along | How far a beat pushes them out |
| Rolls on | kick, snare, beat, bar | kick | by hand | What sends a wave through them |
| Motion | roll, inchworm, breathe | roll | by hand | Roll: a wave rolls out from the stroke. Inchworm: the far copy reaches out first and the rest catch up. Breathe: all at once |
| Stagger | 0 to 100 | 50 | all along | How far behind each other they move. 0: all at once |
| Swell | 0 to 100 | 20 | all along | How far apart loud music pushes them |

#### Nib

A flat pen tip, as in calligraphy: thick one way, thin the other. Where the line turns past the tip's own angle the ribbon turns over: give it Alternate for a back in another colour.

![Nib at work](manual/nodes/nib.png)

- **Goes in:** **Path**
- **Comes out:** **Marks**
- **In the picture:** Pen path → Nib → Layer → Brush; Alternate → Layer (Colour)
- **Try:** Plug **Alternate** into the Layer's Colour and the back of the ribbon gets a colour of its own.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Width | 0.5 to 80 | 24 | all along | How wide the tip is, in pixels |
| Thickness | 0 to 100 | 10 | all along | How thick the tip is, in percent of its width. 0: a blade. 100: round |
| Angle | 0 to 360 | 45 | all along | How the tip is held, in degrees: 0 flat, 45 the slant of a right-handed pen, 90 upright |
| Held | still, with the pen | still | by hand | Still: always at Angle. With the pen: it turns as the pen leans round, on tablets that report tilt |
| Sides | two, one | two | by hand | Two: front and back can have different colours, with Alternate. One: the same all over |
| Follow ° | 0 to 100 | 100 | one value | How much this layer flows with the stroke's Flow, in percent: 0 stays where you drew it, 100 flows fully. A ribbon that stays while its dots drift, or the other way round |

#### Calligraphy

A broad nib and wet ink. What you hear while you write goes into the ink's edges for good; the ink stays wet and the music goes on moving it. Droplets are flicked off it on the hats.

![Calligraphy at work](manual/nodes/calligraphy.png)

- **Goes in:** **Path**
- **Comes out:** **Ink** (marks), **Droplets** (marks)
- **In the picture:** Pen path → Calligraphy → Layer → Brush; Calligraphy (Droplets) → Layer (Marks); Layer → Brush; Colour → Layer (Colour)
- **Try:** Write with the music on: the sound goes into the edges as you go. A **Ramp** in the layer's Colour runs along the ink. Give **Droplets** a layer and a colour of their own, or leave them out.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Width | 0.5 to 80 | 18 | all along | How wide the ribbon or each line is, in pixels |
| Hairline | 2 to 100 | 12 | all along | How thin the thinnest part is, in percent of the width. 100: an even line |
| Angle | 0 to 180 | 35 | all along | How the nib is held, in degrees: strokes across it are thick, along it thin |
| Ink | 0 to 100 | 50 | all along | How much the sound playing while you write roughens the ink's edges |
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| Wave | 0 to 100 | 40 | all along | How much the sound pulses along the wet ink |
| Swell | 0 to 100 | 50 | all along | How much kicks and the bass swell the wet ink |
| Tilt | 0 to 100 | 40 | all along | How far the note turns the nib, which moves the thick and the thin parts |
| Sway | 0 to 100 | 40 | all along | How far the nib sways by itself, so that the ink breathes in silence too |
| Splash | 0 to 100 | 40 | all along | Hats flick droplets off the wet ink |
| Dry | 0 to 60 | 0 | all along | Seconds from pen down until the ink dries and holds still. 0: it stays wet |

#### Lines

Several thin lines running side by side along a path.

![Lines at work](manual/nodes/lines.png)

- **Goes in:** **Path**
- **Comes out:** **Marks**
- **In the picture:** Pen path → Lines → Layer → Brush
- **Try:** Turn **Fray** up for bristles, or **Lines** up for a wide band of threads.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Lines | 1 to 8 | 3 | one value | How many lines there are, side by side |
| Gap | 1 to 40 | 6 | all along | Space between the lines, in pixels |
| Width | 0.5 to 80 | 2 | all along | How wide each line is, in pixels |
| Fray | 0 to 100 | 0 | one value | The strands drift apart and sway with the music like silk, up to this many pixels at the outside |
| Follow ° | 0 to 100 | 100 | one value | How much this layer flows with the stroke's Flow, in percent: 0 stays where you drew it, 100 flows fully. A ribbon that stays while its dots drift, or the other way round |

#### Glitter

Sparkles strewn along a path: four-point stars and specks that twinkle, each at its own pace, and flash with the hi-hats.

![Glitter at work](manual/nodes/glitter.png)

- **Goes in:** **Path**
- **Comes out:** **Marks**
- **In the picture:** Pen path → Glitter → Layer → Brush; Colour → Layer (Colour)
- **Try:** Raise **Pale** for frost, or bring it to 0 so that every sparkle has your colour. A **Ramp** in the layer's Colour runs along the trail.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Density | 1 to 40 | 10 | one value | Sparkles for every 20 pixels of path |
| Size | 2 to 40 | 10 | all along | The biggest sparkle, in pixels |
| Width | 0 to 100 | 14 | all along | How far they scatter round the path, in pixels |
| Stars | 0 to 100 | 55 | all along | How many are four-point stars, in percent. The rest are specks |
| Pale | 0 to 100 | 55 | all along | How many are white or a pale tint of the colour, in percent |
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| Twinkle | 0 to 100 | 50 | all along | How fast they twinkle. 0: still |
| Flash | 0 to 100 | 50 | all along | How hard the hi-hats and the high notes make them flash |

#### Music stipple

Shading in dots that the music puts down one by one: bass brings big dots, high notes fine grain. Some of the grain goes on twinkling with the hi-hats; give it the same Colour or its own.

![Music stipple at work](manual/nodes/stipple.png)

- **Goes in:** **Path**
- **Comes out:** **Dots** (marks), **Grain** (marks)
- **In the picture:** Pen path → Music stipple → Layer → Brush; Music stipple (Grain) → Layer (Marks); Layer → Brush; Colour → Layer (Colour)
- **Try:** Give **Grain** a layer and a colour of its own and it glints like mica. A **Shape** under it at low Opacity makes the shading denser.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Width | 4 to 400 | 80 | all along | How wide the shading is, in pixels |
| Density | 1 to 100 | 50 | all along | How dark it gets |
| Dot | 1 to 100 | 30 | all along | How big the dots are |
| Grain | 0 to 100 | 30 | all along | How much of the fine grain twinkles, in percent |
| Fills | with the music, at once | with the music | all along | With the music: it builds up, in about eight seconds when it is loud. At once: it is all there as you draw |

#### Smoke puffs

Smoke that pours off a path with the music, curls and thins out. Its colours follow the notes.

![Smoke puffs at work](manual/nodes/puffs.png)

- **Goes in:** **Path**
- **Comes out:** **Marks**
- **In the picture:** Pen path → Smoke puffs → Layer → Brush
- **Try:** Keep the layer's Opacity low, about 60, so the puffs build up where they overlap. Turn **Colour by note** down to 0 for plain smoke, and give the layer a **Ramp** to choose each note's colour yourself.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| Amount | 0 to 100 | 50 | all along | How much smoke pours out |
| Puff size | 2 to 80 | 14 | all along | How big a puff starts, in pixels. It grows to about five times that |
| Life | 0.5 to 15 | 4 | all along | How long a puff lasts, in seconds |
| Rise | -100 to 100 | 40 | all along | How fast it drifts up. Below 0: it sinks |
| Swirl | 0 to 100 | 50 | all along | How much it curls |
| Colour by note | 0 to 100 | 100 | all along | How far low and high notes move the colour to either side, in percent. 0: one colour. A Ramp gives each note its own |
| Bursts | 0 to 100 | 50 | all along | How much smoke each kick throws out |

#### Smoke wisps

A bundle of fine smoky lines that curls apart, rises and fades away. A stroke that has faded leaves the canvas; with Life at 0 it never does.

![Smoke wisps at work](manual/nodes/wisps.png)

- **Goes in:** **Path**
- **Comes out:** **Marks**
- **In the picture:** Pen path → Smoke wisps → Layer → Brush
- **Try:** With **Life** at 0 the smoke hangs in the air and goes on curling for good. Put **Mirror copies** before it and every copy turns to smoke.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Width | 2 to 120 | 18 | all along | How wide the bundle is, in pixels |
| Wisps | 1 to 40 | 14 | one value | Fine lines in a stroke |
| Drift | 0 to 100 | 30 | all along | How fast the smoke curls apart |
| Rise | -100 to 100 | 35 | all along | How fast it rises. Below 0: it sinks |
| Life | 0 to 30 | 8 | all along | Seconds until a stroke has faded away. 0: it hangs in the air for good |
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| Gust | 0 to 100 | 50 | all along | How hard the kicks and the bass push it |

#### Wash

Watercolour or ink on wet paper: many see-through glazes with ragged edges that creep outwards with the bass until they dry. Give its layer a low Opacity, about 8.

![Wash at work](manual/nodes/wash.png)

- **Goes in:** **Path**
- **Comes out:** **Glazes** (marks), **Edge** (marks)
- **In the picture:** Pen path → Wash → Layer → Brush; Wash (Edge) → Layer (Marks); Layer → Brush; Colour → Layer (Colour)
- **Try:** Give **Edge** a layer of its own under the glazes, in a darker colour, for the rim that watercolour leaves. Several strokes in different colours mix where they overlap.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Width | 4 to 300 | 40 | all along | How wide the brush is, in pixels |
| Wetness | 0 to 200 | 40 | all along | How far the paint bleeds, in pixels |
| Dry | 1 to 100 | 40 | all along | How quickly it dries. A dry stroke is still |
| Glazes | 1 to 60 | 24 | one value | Layers of paint on top of each other |
| Paint | watercolour, ink | watercolour | all along | Watercolour bleeds evenly. Ink shoots out in fine spikes |

#### Spectrum teeth

The whole sound laid out along the path, low notes at its start and high ones at its end. Each place stands up as loud as its tone is.

![Spectrum teeth at work](manual/nodes/teeth.png)

- **Goes in:** **Path**
- **Comes out:** **Marks**
- **In the picture:** Pen path → Spectrum teeth → Layer → Brush; Along → Layer (Colour)
- **Try:** A **Ramp** in the layer's Colour gives bass one colour and hats another. Two layers with the same teeth, one a **Skyline** at low Opacity, make a glow behind the comb.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Height | 10 to 500 | 120 | all along | How tall the tallest gets, in pixels |
| Spacing | 3 to 60 | 8 | all along | Space between teeth, in pixels |
| Draw | teeth, skyline | teeth | all along | Teeth: a line for each tone. Skyline: one filled shape |
| Side | one side, the other, both | one side | all along | Which side of the path they stand on |
| Low | 20 to 1000 | 30 | one value | The tone at the start of the path, in hertz |
| High | 1000 to 20000 | 16000 | one value | The tone at its end, in hertz |
| Tilt | 0 to 100 | 40 | all along | Lifts the high notes, which are quieter by nature |
| Release | 0 to 100 | 50 | all along | How slowly they fall back |
| Width | 0 to 20 | 0 | all along | How thick the teeth are, in pixels. 0: the toolbar's line weight |

#### Sound wave

The sound itself along the path, as an oscilloscope shows it: a line, or a filled band.

![Sound wave at work](manual/nodes/soundwave.png)

- **Goes in:** **Path**
- **Comes out:** **Marks**, **The wave, as a path** (a path)
- **In the picture:** Pen path → Sound wave → Layer → Brush
- **Try:** Send **The wave, as a path** into a **Glow** for a lamp on a scope, or into **Mirror copies**. **Feedback** after it leaves waves that drift off.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Height | 5 to 400 | 80 | all along | How far a full wave swings, in pixels |
| Window | 64 to 1024 | 512 | one value | How much sound fits along the path. Little: a smooth wave. Much: a busy one |
| Smooth | 0 to 95 | 20 | all along | Calms the wave from one moment to the next |
| Draw | a line, a band | a line | all along | A line, or a band as wide as the wave is high |
| Hold still | on, off | on | by hand | On: each picture starts where the wave rises, so that it stands. Off: it runs |
| Width | 0 to 20 | 0 | all along | How thick the line is, in pixels. 0: the toolbar's line weight |

#### Rays

A straight stroke at every step along a path: needles, hatching, bars. Plug Speed or Bass into Length.

![Rays at work](manual/nodes/rays.png)

- **Goes in:** **Path**
- **Comes out:** **Marks**
- **In the picture:** Pen path → Rays → Layer → Brush
- **Try:** Make them very long, set **Way** to *along*, and they become string art.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Spacing | 2 to 200 | 8 | all along | How far apart they are, in pixels |
| Length | 0 to 600 | 60 | all along | How long each one is, in pixels |
| Width | 0.5 to 80 | 1.5 | all along | How wide each ray is, in pixels |
| Way | along, across, mirrored | across | all along | Along: the way the line goes. Across: square to it. Mirrored: tipped over, so they cross as the line turns |
| Detail | 10 to 100 | 100 | all along | Fewer of them, each wider, so it looks as full and moves more lightly: 50 is half as many. Plug a signal in and it fills up with the music |
| Follow ° | 0 to 100 | 100 | one value | How much this layer flows with the stroke's Flow, in percent: 0 stays where you drew it, 100 flows fully. A ribbon that stays while its dots drift, or the other way round |

#### Weave

Threads sewn from place to place: string art, spider silk, wings. With nothing in With a path is sewn to itself, or several paths each to the next.

![Weave at work](manual/nodes/weave.png)

- **Goes in:** **Path**, **With** (a path)
- **Comes out:** **Marks**
- **In the picture:** Pen path → Wave → Weave → Layer → Brush; Pen path → Weave (With)
- **Try:** Plug two different paths into **Path** and **With** to sew them together, or leave With empty and sew the line to itself.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Join | in step, times, near | in step | all along | In step: the same place on both. Times: each place to the one so many times further along. Near: places close to each other, wherever the line crosses or comes back |
| Spacing | 2 to 200 | 8 | all along | How far apart the threads start, in pixels |
| Times ° | 0 to 9 | 2 | all along | For times: how many times further along. Between whole numbers the pattern turns into the next one |
| Reach ° | 5 to 300 | 48 | all along | For near: how long a thread may be, in pixels |
| Bow | -100 to 100 | 0 | all along | Bends every thread, in percent of its length. Below 0 the other way |
| Width | 0.5 to 80 | 1 | all along | How wide each thread is, in pixels |
| Detail | 10 to 100 | 100 | all along | Fewer of them, each wider, so it looks as full and moves more lightly: 50 is half as many. Plug a signal in and it fills up with the music |
| Follow ° | 0 to 100 | 100 | one value | How much this layer flows with the stroke's Flow, in percent: 0 stays where you drew it, 100 flows fully. A ribbon that stays while its dots drift, or the other way round |

#### Particles

Throws dots, sparks, stamps or puffs off the path: on a hit, while you draw, or all the time. They fly, fade and can settle.

![Particles at work](manual/nodes/particles.png)

- **Goes in:** **Path**
- **Comes out:** **Marks**
- **In the picture:** Pen path → Ribbon → Layer → Brush; Pen path → Particles → Layer → Brush
- **Try:** Set **Thrown on** to *kick* for a burst on every kick, or *steady* for smoke and fireflies.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Thrown on | kick, snare, hats, beat, drawing, steady | steady | all along | What throws them |
| Particle | dots, sparks, stamps, puffs | dots | all along | What they are |
| Shape ° | star, circle, triangle, diamond, spark, bar, square | star | all along | What is stamped |
| Aim | out, up, down, along, any | out | all along | Which way they head |
| Rate | 0 to 200 | 60 | one value | Drawing and steady: how many a second (steady: more when the music is loud) |
| Amount ° | 1 to 200 | 12 | one value | Particles thrown on each hit |
| Speed | 0 to 2000 | 200 | one value | How fast they are thrown, in pixels a second |
| Fan | 0 to 360 | 40 | one value | How wide the particles spread around their aim, in degrees |
| Gravity | -100 to 100 | 0 | one value | Pulls the particles down (below 0: they float up) |
| Drag | 0 to 100 | 20 | one value | Slows the particles down |
| Swirl | 0 to 100 | 0 | one value | A turbulent drift, like smoke |
| Life | 100 to 20000 | 1200 | one value | How long a particle flies, in milliseconds |
| Size | 0.5 to 300 | 6 | all along | How big each mark is, in pixels |
| Size vary | 0 to 100 | 50 | one value | How much the particles' sizes differ |
| Grow | -100 to 400 | 0 | one value | How much the particles grow (below 0: shrink) over their life |
| Stretch ° | 0.2 to 6 | 1 | all along | How long each spark is, times its size (1: as long as wide) |
| Spin ° | 0 to 360 | 0 | one value | Turns each mark by up to this many degrees |
| Fade | 0 to 100 | 60 | one value | How the particles fade out over their life (0: they shrink away instead) |
| Colours run | place, age | place | all along | Place: by where on the path each was thrown. Age: as they get older |
| Settle | 0 to 100 | 0 | one value | How many of the particles stay where they stop, as marks of the stroke |
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| Twinkle | 0 to 100 | 0 | one value | The hi-hats flash some of the particles bright |

#### Vine

A vine that grows along the path. Leaves unfurl as it passes, buds open as the music builds, a drop shakes petals off, and it wilts in silence. Its parts come out one by one: give each its own Layer.

![Vine at work](manual/nodes/vine.png)

- **Goes in:** **Path**
- **Comes out:** **Stem** (marks), **Tendrils** (marks), **Leaves** (marks), **Flowers** (marks), **Hearts** (marks), **Flower places** (points)
- **In the picture:** Pen path → Vine → Layer → Brush; Vine (Leaves) → Layer → Brush; Vine (Flowers) → Layer → Brush
- **Try:** Put **Stamps** or **My SVG** on the **Flower places** for flowers of your own.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Size | 4 to 40 | 14 | one value | How big the stem, leaves and flowers are. A signal is read where the stroke starts |
| Leaves apart | 12 to 120 | 34 | one value | How far apart the leaves are along the vine |
| Flowers | 0 to 100 | 35 | one value | How many leaves have a flower. 0: just leaves and tendrils |
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| Grow | 0 to 100 | 55 | one value | How fast it grows along the path; loud music speeds it up. 100: at once |
| Shed | 0 to 100 | 60 | one value | How much falls on a drop: petals first, then leaves. They grow back. 0: nothing falls |
| Wilt | 0 to 100 | 70 | one value | How far it wilts in silence: leaves hang and turn brown, flowers close. 0: never |
| Follow ° | 0 to 100 | 100 | one value | How much this layer flows with the stroke's Flow, in percent: 0 stays where you drew it, 100 flows fully. A ribbon that stays while its dots drift, or the other way round |

#### Roots

Roots that start along the path, wander off and branch. Bass makes them grow in spurts, and a kick sends sap along them. Turn Direction up and they are trees. Something can sit on their tips.

![Roots at work](manual/nodes/roots.png)

- **Goes in:** **Path**
- **Comes out:** **Roots** (marks), **Line along the path** (marks), **Sap** (marks), **Tips** (points)
- **In the picture:** Roots (Line along the path) → Layer → Brush; Pen path → Roots → Layer → Brush; Roots (Tips) → Stamps → Layer → Brush
- **Try:** Set **Direction** to 180 and they are trees; put **Stamps** on the **Tips** for blossom.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Depth | 40 to 400 | 160 | one value | How far they reach. A signal is read where each one starts |
| Density | 0 to 100 | 50 | one value | How many start along the path |
| Branches | 0 to 3 | 2 | one value | How many times they branch |
| Thickness | 1 to 20 | 6 | one value | How thick they are where they start |
| Line | 1 to 20 | 3.6 | all along | How thick the line they start from is. It is an output of its own |
| Wiggle | 0 to 100 | 50 | one value | How much they wander |
| Direction | -180 to 180 | 0 | one value | Which way they are pulled, in degrees. 0: down. 180: up, like trees. Wire a slow signal in and they sway |
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| Grow | 0 to 100 | 50 | one value | How fast they grow |
| Bass | 0 to 100 | 50 | one value | The bass and busy music make them grow in spurts |
| Sap | 0 to 100 | 60 | one value | Kicks send glowing sap along them. In silence it beats slowly. 0: none |
| Follow ° | 0 to 100 | 100 | one value | How much this layer flows with the stroke's Flow, in percent: 0 stays where you drew it, 100 flows fully. A ribbon that stays while its dots drift, or the other way round |

#### Mycelium

Fine threads that grow off the line once you let go, fork, and turn towards your other strokes near them. The bass drives them on, hats loosen spores and a kick sends a pulse out along them.

![Mycelium at work](manual/nodes/mycelium.png)

- **Goes in:** **Path**
- **Comes out:** **Threads** (marks), **Pulse** (marks), **Spores and knots** (points)
- **In the picture:** Pen path → Mycelium → Layer → Brush; Mycelium (Spores and knots) → Dots (Points); Dots → Layer → Brush; Colour → Layer (Colour)
- **Try:** Draw several strokes near each other and they join up. Give **Spores and knots** to **Dots** or **Flowers**, and **Pulse** a layer in a brighter colour.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| Growth | 0 to 100 | 50 | one value | How fast they grow |
| Branching | 0 to 100 | 40 | one value | How often a thread forks. Busy music forks more |
| Seek | 0 to 300 | 120 | one value | How far a tip can sense another stroke and turn towards it, in pixels. Where it gets there it ties a knot |
| Spread | 1 to 100 | 40 | one value | How much one stroke can grow before it rests |
| Width | 0.5 to 12 | 1 | all along | How thick the threads are |
| Spores | 0 to 100 | 40 | one value | Specks that hats loosen from the newest growth. 0: none |
| Pulse | 0 to 100 | 60 | one value | A kick sends a pulse out along the threads: how fast and how long it is. 0: none |

#### Crack

A jagged crack with side cracks, filled as a kintsugi bowl is with gold. It spreads once you let go, and light runs over it. Shadow is a wider copy, a little lower, to go underneath.

![Crack at work](manual/nodes/crack.png)

- **Goes in:** **Path**
- **Comes out:** **Seams** (marks), **Shadow** (marks)
- **In the picture:** Pen path → Crack → Layer; Crack (Shadow) → Layer (Marks); Layer → Brush; Layer → Brush; Colour → Layer (Colour); Colour → Layer (Colour)
- **Try:** Give **Shadow** a dark layer underneath. A **Palette** in gold colours makes each seam its own gold; any other colour works too.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Width | 1 to 60 | 6 | all along | The widest part of the seam, in pixels |
| Jagged | 0 to 100 | 14 | all along | How sharply it zigzags, in pixels |
| Side cracks | 0 to 100 | 50 | one value | How many smaller cracks split off |
| Appears | bit by bit, at once | bit by bit | by hand | Bit by bit: it spreads out from where you began. At once: it is there when you let go |
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| Speed | 0 to 100 | 30 | one value | Bit by bit: how fast it spreads |
| Jumps | 0 to 100 | 100 | one value | Bit by bit: how far it leaps on every kick and snare |
| Shine | 0 to 100 | 50 | one value | Light running over the seams; high notes brighten them all. 0: none |

#### Lightning

A bolt of lightning along the path: a new one strikes on every hit, flickers and fades. Tap to have it strike there from above.

![Lightning at work](manual/nodes/lightning.png)

- **Goes in:** **Path**
- **Comes out:** **Bolt** (marks), **Light round it** (marks)
- **In the picture:** Pen path → Lightning → Layer; Lightning (Light round it) → Layer (Marks); Layer → Brush; Layer → Brush; Colour → Layer (Colour); Colour → Layer (Colour)
- **Try:** Put **Light round it** on a layer underneath, a little bluer than the bolt. For a storm, tap here and there and set **Strikes on** to snares.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Strikes on | kicks, snares, hats, kicks and snares, every drum | kicks and snares | all along | Which drums bring a new bolt |
| Chaos | 0 to 100 | 45 | one value | How far it strays from the path |
| Forks | 0 to 100 | 40 | one value | How often it splits |
| Width | 0.5 to 30 | 3 | one value | How thick the main bolt is, in pixels |
| Fades in | 0.05 to 4 | 0.35 | one value | How long a bolt lasts, in seconds |
| Then | fade, stay | fade | all along | Fade: it is gone before the next one. Stay: it stays until the next one strikes |
| Flicker | off, on | on | all along | Whether it flickers as it fades |
| Colour turns | 0 to 180 | 0 | one value | How far round the colour wheel it goes with every kick and snare, in degrees |

#### Silk strands

A ribbon of fine strands that sway along the path, with colour flowing down them. Kicks and the bass open it, hats make strands flare.

![Silk strands at work](manual/nodes/silk.png)

- **Goes in:** **Path**
- **Comes out:** **Strands** (marks)
- **In the picture:** Pen path → Silk strands → Layer → Brush; Ramp → Layer (Colour)
- **Try:** Give the layer a **Ramp**: its colours flow down the strands. With **Weave** up every strand goes its own way through them.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Strands | 2 to 80 | 30 | one value | How many there are. With many strokes on the canvas each draws fewer, ten at least |
| Width | 4 to 400 | 60 | all along | How wide the ribbon is, in pixels |
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| Phase | 0 to 100 | 30 | one value | 0: they sway together. 100: each in its own time, so they drift apart and cross |
| Weave | 0 to 100 | 0 | one value | 0: the colour flows down in waves. 100: every strand has its own |
| Flow | 0 to 100 | 40 | one value | How fast the colour flows |
| Kick | 0 to 100 | 60 | one value | How much a kick hurries the colour and opens the ribbon |
| Bass | 0 to 100 | 50 | one value | How much wider the bass makes it |
| Sparkle | 0 to 100 | 40 | one value | Hats make a few strands flare |

#### Storm cloud

Clouds heaped up along the path that churn slowly. Lightning lights them from inside on the drums, and now and then a bolt drops out. All their shades come from the layer's one colour.

![Storm cloud at work](manual/nodes/cloud.png)

- **Goes in:** **Path**
- **Comes out:** **Cloud** (marks), **Lightning inside** (marks), **Bolt** (marks)
- **In the picture:** Pen path → Storm cloud → Layer → Brush; Storm cloud (Bolt) → Layer (Marks); Layer → Brush; Colour → Layer (Colour); Colour → Layer (Colour)
- **Try:** **Lightning inside** and **Bolt** want layers of their own above the cloud, nearly white. Turn **Storm** down to 0 for a quiet sky.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Size | 8 to 300 | 55 | all along | How big a puff is, in pixels |
| Puffy | 0 to 100 | 60 | one value | Small round billows on the tops |
| Rough | 0 to 100 | 35 | one value | How ragged their edges are |
| Underneath | flat, round | flat | all along | Flat, as on a summer's day, or round |
| Depth | 0 to 100 | 60 | one value | How far the near billows stand out from those behind |
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| Boil | 0 to 100 | 30 | one value | How much they roll and breathe: slowly by themselves, faster with the music. 0: they stay still |
| Storm | 0 to 100 | 50 | one value | How often a kick or snare lights them up |
| Flash | 0 to 100 | 70 | one value | How bright it is |
| Bolts | 0 to 100 | 25 | one value | How often a flash drops a bolt |

#### Circuit

Lays the path down as straight traces, across, up and slantwise, with pads and tiny parts on them. They pump with the bass and shake on the drums.

![Circuit at work](manual/nodes/circuit.png)

- **Goes in:** **Path**
- **Comes out:** **Traces** (marks), **Straight path** (a path), **Corners** (points)
- **In the picture:** Pen path → Circuit → Layer → Brush; Circuit (Corners) → Dots (Points); Dots → Layer → Brush; Ramp → Layer (Colour); Colour → Layer (Colour)
- **Try:** **Straight path** goes into anything that draws along a line: a **Glow** makes neon tubes, **Fairy lights** blink along it like a control panel. Put **Flowers** or **Small shapes** on **Corners**. With several **Lines**, a **Ramp** set to in turn gives each its own colour, like a subway map.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Width | 1 to 60 | 8 | all along | How thick the traces are, in pixels |
| Pressure | 0 to 100 | 100 | one value | How much pressing harder thickens them, or with a mouse drawing slower |
| Hard press | leaves nothing, leaves a pad | leaves a pad | all along | Whether pressing the pen hard at a corner leaves a pad there |
| Snap | 4 to 120 | 24 | one value | How far the line must stray before the trace turns, in pixels. Low: many short runs. High: long clean ones |
| Grid | 0 to 80 | 0 | one value | Corners land on an invisible grid of squares this big, so that traces line up. 0: anywhere |
| Corners | sharp, cut, round | cut | all along | How the corners are cut |
| Ends | plain, dot, square, ring | dot | all along | What is at both ends |
| Lines | 1 to 8 | 1 | one value | Parallel traces that turn together |
| Gap | 0 to 60 | 10 | one value | The space between parallel traces, in pixels |
| Doglegs | 0 to 100 | 35 | one value | How often a straight run steps aside and back |
| Dogleg size | 1 to 100 | 30 | one value | How far it steps aside |
| Cuts | 0 to 100 | 30 | one value | How many empty cuts there are in the traces |
| Parts | 0 to 100 | 25 | one value | How many tiny parts sit on them |
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| Pulse | 0 to 100 | 40 | one value | How much thicker the bass and kicks make them |
| Shake | 0 to 100 | 25 | one value | How far kicks and hats shake them |

#### Fairy lights

Bulbs in sockets along a wire, blinking in time with the beat. Ramp, in turn, gives them their colours. Those that are off are dark in the same colour.

![Fairy lights at work](manual/nodes/fairylights.png)

- **Goes in:** **Path**
- **Comes out:** **Bulbs** (marks), **Light round them** (marks), **Sockets** (marks)
- **In the picture:** Pen path → Fairy lights → Layer; Fairy lights (Light round them) → Layer (Marks); Layer → Brush; Layer → Brush; Ramp → Layer (Colour); Ramp → Layer (Colour)
- **Try:** A thin **Ribbon** makes the wire. Put **Light round them** underneath the bulbs, with the same **Ramp** set to in turn. For sequence, give both as many **Colours**.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Pattern | steady, alternate, chase, sequence, random, strobe, pulse | chase | all along | How they blink. Steady twinkles a little; strobe flashes on every beat; pulse follows how loud it is |
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| Speed | 1 to 8 | 2 | one value | Steps to the beat |
| Spacing | 6 to 200 | 34 | all along | How far apart they are, in pixels |
| Size | 1 to 60 | 9 | all along | How big a bulb is, in pixels |
| Light | 0 to 100 | 60 | one value | How strong the light round a lit bulb is. It is an output of its own |
| Press | 0 to 100 | 100 | one value | Press harder for bigger bulbs, with a pen: how much. 0: all the same size |
| Aim | hang, pen, lean | pen | all along | Hang: they hang down. Pen: each points the way your pen points as you draw it. Lean: the way the pen leans |
| Colours | 2 to 8 | 5 | one value | Sequence: how many colours take turns. As many as the Ramp has |

#### Frost

Ice needles that grow off the line and branch at sixty degrees, like frost on a window. The quiet slows them, the bass drives them on, and hats and kicks make their tips glint. Tap for a snowflake.

![Frost at work](manual/nodes/frost.png)

- **Goes in:** **Path**
- **Comes out:** **Needles** (marks), **Glints** (marks)
- **In the picture:** Pen path → Frost → Layer → Brush; Ramp → Layer (Colour)
- **Try:** Give **Glints** a white layer. A **Ramp** in ice colours runs from the big needles to the finest ones.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Reach | 10 to 400 | 70 | all along | How long the longest needles are, in pixels. Read where each one starts |
| Density | 0 to 100 | 50 | one value | How many crystals start along the line |
| Branches | 0 to 3 | 2 | one value | How many times they branch |
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| Growth | 0 to 100 | 50 | one value | How fast they grow |
| Bass | 0 to 100 | 50 | one value | The bass and busy music make them grow in spurts |
| Glint | 0 to 100 | 50 | one value | Hats twinkle on the tips. 0: none |
| Shimmer | 0 to 100 | 50 | one value | A kick flashes many glints at once. 0: none |

#### Topography

Contour lines, as on a map: the path is a ridge. All its strokes make one land. Where they cross, the hills add up and their colours fade into each other, and what other brushes drew lifts it. A Ramp colours it by height.

![Topography at work](manual/nodes/topography.png)

- **Goes in:** **Path**
- **Comes out:** **Lines** (marks), **Every fifth line** (marks)
- **In the picture:** Pen path → Topography → Layer → Brush; Along → Layer (Colour); Topography (Every fifth line) → Layer → Brush
- **Try:** Give its **Layer** a **Ramp** with **Along** in it, and the map is coloured by height: green valleys, brown slopes, snow on top. Plug **Pressure** into **Height** and pressing hard raises a mountain.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Lines | 3 to 20 | 8 | one value | How many lines one ridge has |
| Spread | 12 to 150 | 45 | one value | How wide the slopes are, in pixels |
| Width | 0.5 to 6 | 1 | all along | How thick the lines are. Every fifth is one thicker |
| Height | 0 to 200 | 100 | one value | How high the ridge is, in percent. Plug the pen's pressure in, and pressing hard makes a mountain |
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| Rough | 0 to 100 | 30 | one value | Rough ground: the lines wander. Busy music adds more |
| Rise | 0 to 100 | 50 | one value | The bass swells the hills, and the rings spread out |
| Roll | 0 to 100 | 20 | one value | New rings rise at the ridge and roll downhill |
| Push | 0 to 100 | 50 | one value | A kick pushes the rings out a step |
| Terrain | 0 to 100 | 50 | one value | How much other brushes' strokes lift the land they cross |
| Blend | 0 to 100 | 60 | one value | Where strokes of different colours meet, how wide the fade is. 0: a hard edge |
| Detail | 1 to 10 | 6 | one value | How finely the lines are traced. Fine costs more |
| Follow ° | 0 to 100 | 100 | one value | How much this layer flows with the stroke's Flow, in percent: 0 stays where you drew it, 100 flows fully. A ribbon that stays while its dots drift, or the other way round |

#### Harmonic lattice

A band of lattice points along the path, joined by strings that swing like a guitar's. High notes make more waves on each string. A kick plucks the strings along the grid, a snare the ones across, and the hats make the points sparkle.

![Harmonic lattice at work](manual/nodes/lattice.png)

- **Goes in:** **Path**
- **Comes out:** **Strings** (marks), **Points** (marks), **Sparkles** (marks), **Where the points are** (points)
- **In the picture:** Pen path → Harmonic lattice → Layer → Brush; Along → Layer (Colour); Harmonic lattice (Points) → Layer → Brush; Harmonic lattice (Sparkles) → Layer → Brush
- **Try:** Put **Stamps** where the points are for a net of stars, or plug **Pressure** into **Width** for a band that swells as you press.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Grid | triangles, squares | triangles | all along | Triangles: strings run three ways. Squares: two ways |
| Size | 12 to 80 | 28 | one value | How far apart the points are, in pixels |
| Width | 20 to 300 | 120 | one value | How wide the band is, in pixels. Plug Pressure in and it swells as you press |
| Thickness | 0.5 to 8 | 2 | all along | How thick the strings are |
| Points | 0 to 100 | 50 | one value | How big the points are. They swell with the bass. 0: none |
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| Harmonics | 1 to 8 | 5 | one value | How many waves the highest note makes on each string. 1: always one bow |
| React | 0 to 100 | 70 | one value | How far the music swings the strings |
| Pluck | 0 to 100 | 70 | one value | How hard kicks and snares pluck them |
| Hum | 0 to 100 | 40 | one value | How fast the strings vibrate |
| Drift | 0 to 100 | 20 | one value | How fast the colours drift along it, when they run along |
| Follow ° | 0 to 100 | 100 | one value | How much this layer flows with the stroke's Flow, in percent: 0 stays where you drew it, 100 flows fully. A ribbon that stays while its dots drift, or the other way round |

### Marks: On points

#### Dots

A dot on every point.

![Dots at work](manual/nodes/dots.png)

- **Goes in:** **Points**
- **Comes out:** **Marks**
- **In the picture:** Pen path → Points along → Dots → Layer → Brush
- **Try:** Give it points from **Points along**, **Spray**, **Scatter** or the Tips of Grow.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Size | 0.5 to 300 | 16 | all along | How big each mark is, in pixels |
| Stretch | 0.2 to 6 | 1 | all along | How long each mark is along the stroke, times its size (1: as long as wide) |
| Rough | 0 to 100 | 0 | all along | A ragged edge on each mark, different every time |

#### Small shapes

One of seventeen shapes on every point, from dots and dashes to hearts and stars, or a mix. Filled or outlined, as the toolbar says.

![Small shapes at work](manual/nodes/smallshapes.png)

- **Goes in:** **Points**
- **Comes out:** **Marks**
- **In the picture:** Pen path → Points along → Small shapes → Layer → Brush; Random → Layer (Colour)
- **Try:** **Mixed** gives every point its own shape. For shapes that swell with the bass, plug **Bass** into **Size**.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Shape | dot, dash, triangle, square, rectangle, rhombus, pentagon, hexagon, octagon, star 2, star 3, star 4, star 5, star 6, vesica, heart, cross, mixed | dot | all along | What is put there. Mixed: each its own |
| Size | 2 to 200 | 8 | all along | How big they are, in pixels |
| Angle | follow the line, upright | follow the line | by hand | Follow the line: they point along it. Upright: they point up |
| Turn | 0 to 360 | 0 | all along | Turns every one, in degrees |
| Draw | as the toolbar says, filled, outline | as the toolbar says | by hand | Toolbar: outlined or filled, as it was set when you drew the stroke. Or always the one |
| Weight | 10 to 500 | 100 | one value | Of an outline, in percent of the toolbar's line weight |
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| Spin | 0 to 100 | 0 | one value | They turn round, faster when it is loud |

#### Flowers

A flower on every point, with up to three rings of petals. The outer ring opens to the bass and the kick, the middle one to the mids and the snare, the inner one to the highs and the hats. In the quiet they close to buds.

![Flowers at work](manual/nodes/flowers.png)

- **Goes in:** **Points**
- **Comes out:** **Marks**
- **In the picture:** Pen path → Points along → Flowers → Layer → Brush; Ramp → Layer (Colour)
- **Try:** A **Palette** in the layer's Colour gives each ring its own colour, or each flower with **Colours run** on flower by flower. Put them on **Drum hits** and they come up where the drums hit.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Size | 5 to 200 | 46 | all along | How long the petals of the outer ring are when it is wide open, in pixels |
| Vary | 0 to 80 | 15 | all along | How much the flowers differ in size, in percent |
| Petals | 3 to 16 | 7 | one value | In each ring |
| Rings | 1 to 3 | 3 | one value | Of petals. With two, the inner one opens to the highs |
| Open | 0 to 100 | 25 | all along | How far open they stay in the quiet. 0: tight buds |
| Spiral | 0 to 100 | 0 | all along | 0: even rings. 100: the golden spiral of a sunflower, its inner rings turning faster |
| Edge | 0 to 300 | 100 | all along | How thick the petals' edges are, in percent. 0: none. With thousands of petals on the canvas the inner rings lose theirs, then all |
| Edge colour | a colour |  | colour | Of the edges and the hearts |
| Colours run | ring by ring, flower by flower | ring by ring | by hand | Ring by ring: from the outer ring in. Flower by flower: each has one colour |
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| React | 0 to 100 | 70 | all along | How far the music opens them |
| Spin | 0 to 100 | 20 | all along | How fast they turn. Kicks push them on |

#### Stamps

Puts a shape on every point. Plug Random into Shape for a mix.

![Stamps at work](manual/nodes/stamps.png)

- **Goes in:** **Points**
- **Comes out:** **Marks**
- **In the picture:** Pen path → Points along → Stamps → Layer → Brush
- **Try:** Plug **Random** into **Shape** for a mix of shapes, or into **Turn** so they face every way.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Shape | star, circle, triangle, diamond, spark, bar, square | star | all along | What is stamped |
| Size | 0.5 to 300 | 16 | all along | How big each mark is, in pixels |
| Turn | 0 to 360 | 0 | all along | Turns every mark, in degrees |
| Spin | 0 to 360 | 0 | all along | Turns each mark by up to this many degrees |
| Stretch | 0.2 to 6 | 1 | all along | How long each mark is along the stroke, times its size (1: as long as wide) |
| Rough | 0 to 100 | 0 | all along | A ragged edge on each mark, different every time |

#### Shapes from a file

Puts a shape from your shapes folder on every point: bones, tangrams, machine parts, or a PDF or SVG of your own, full of shapes.

![Shapes from a file at work](manual/nodes/filestamps.png)

- **Goes in:** **Points**
- **Comes out:** **Marks**
- **In the picture:** Pen path → Points along → Shapes from a file → Layer → Brush
- **Try:** Fill one PDF or SVG with small drawings of your own, add it with **Add shapes...**, and every point takes one of them.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Shapes | all | all | by hand | One file in the shapes folder, or all of them. Add shapes... copies yours there |
| Pick | by chance, in order | by chance | by hand | By chance, or one after another |
| Size | 2 to 400 | 60 | all along | How big they are, in pixels |
| Any way up | 0 to 180 | 30 | one value | Turns each one by chance, up to so many degrees either way |
| Turn | 0 to 360 | 0 | one value | Turns every one, in degrees |
| Draw | as the toolbar says, filled, outline | as the toolbar says | by hand | Toolbar: outlined or filled, as it was set when you drew the stroke. Or always the one |
| Weight | 10 to 500 | 100 | one value | Of an outline, in percent of the toolbar's line weight |
| Angle | follow the line, upright | follow the line | by hand | Follow the line: turned the way you draw. Upright: as in the file |

#### My SVG

Puts your own drawing on every point. Choose an SVG file, or drop one on it.

![My SVG at work](manual/nodes/mysvg.png)

- **Goes in:** **Points**
- **Comes out:** **Marks**
- **In the picture:** Pen path → Points along → My SVG → Layer → Brush
- **Try:** Click *Choose SVG file...* on the node, or drop an SVG on it. Your logo can walk along the line.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Size | 0.5 to 300 | 40 | all along | How big each mark is, in pixels |
| Turn | 0 to 360 | 0 | all along | Turns every drawing, in degrees |
| Angle | follow the line, upright | follow the line | all along | Follow the line: turned the way you draw. Upright: as it is in the file |
| Colours | file, layer | file | all along | File: the colours it was made in. Layer: one shape, in the Layer's colour |

### Marks: Fill an area

#### Shape

The shape a path goes round, closed straight and filled or outlined.

![Shape at work](manual/nodes/shape.png)

- **Goes in:** **Path**
- **Comes out:** **Marks**
- **In the picture:** Pen path → Shape → Layer → Brush
- **Try:** Set **Pen path** to *close the loop* and draw round the area you want painted.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Style | fill, outline, both | fill | all along | Filled, outlined, or both |
| Width | 0.5 to 80 | 3 | all along | How wide the outline is, in pixels |
| Follow ° | 0 to 100 | 100 | one value | How much this layer flows with the stroke's Flow, in percent: 0 stays where you drew it, 100 flows fully. A ribbon that stays while its dots drift, or the other way round |
| Blend | one colour, across it | one colour | by hand | One colour: a Ramp gives the shape one of its colours. Across it: the Ramp's colours run across the shape, in steps |
| Angle ° | 0 to 180 | 0 | one value | Which way the colours run, in degrees (0: left to right) |
| Steps ° | 0 to 32 | 0 | one value | How many steps the colours take. 0: as many as the toolbar's Steps, or a smooth blend of two colours |
| While drawing | the shape, a line | the shape | by hand | What shows until the pen lifts: the shape so far, or a line as wide as Width that fills when you let go |

#### Fill lines

Fills the area a path goes round with lines from edge to edge. Plug Bass into Wave and they bend with it.

![Fill lines at work](manual/nodes/hatch.png)

- **Goes in:** **Path**
- **Comes out:** **Marks**
- **In the picture:** Pen path → Fill lines → Layer → Brush
- **Try:** Plug **Bass** into the setting called Wave and the hatching bends with it.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Rows | 4 to 120 | 12 | one value | How far apart the lines are, in pixels |
| Angle | 0 to 180 | 0 | one value | Which way they run, in degrees (0: left to right) |
| Width | 0.5 to 80 | 2 | all along | How wide each line is, in pixels |
| Wave | 0 to 60 | 0 | one value | How far the lines swing from side to side, in pixels |
| Wave length ° | 10 to 400 | 80 | one value | How long one wave is, in pixels |
| Lines | 1 to 8 | 1 | one value | How many lines side by side in each row |
| Gap ° | 1 to 40 | 6 | one value | Space between the lines, in pixels |
| Follow ° | 0 to 100 | 100 | one value | How much this layer flows with the stroke's Flow, in percent: 0 stays where you drew it, 100 flows fully. A ribbon that stays while its dots drift, or the other way round |

#### Cells

Cuts a band along the path, or the area it goes round, into a mosaic. The music can burst it, flip it and make it sparkle.

![Cells at work](manual/nodes/cells.png)

- **Goes in:** **Path**
- **Comes out:** **Marks**
- **In the picture:** Pen path → Cells → Layer → Brush; Ramp → Layer (Colour)
- **Try:** Open **With the music** on the node and turn up Burst: the kick shakes the mosaic apart.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Pattern | voronoi, triangles, squares, hexagons, diamonds, bricks, basketweave, herringbone, octagons, trihex, snub, cairo, kites | voronoi | all along | What the cells are |
| Style | fill, mesh, strings | fill | all along | Filled, a mesh of outlines, or strings that swing |
| Fills | along the path, inside | along the path | all along | A band along the path, or the area the path goes round |
| Band | 10 to 500 | 80 | one value | How wide the band along the path is, in pixels |
| Size | 0.5 to 300 | 30 | all along | How big the cells are, in pixels |
| Gap | 0 to 20 | 2 | all along | The space between the cells, in pixels |
| Angle ° | 0 to 180 | 0 | one value | Turns the pattern, in degrees |
| Focus | 0 to 100 | 0 | one value | Smaller cells towards the middle |
| Vary | 0 to 100 | 30 | one value | How much the cells' shades differ (solid colours) |
| Width ° | 0.5 to 80 | 2 | all along | How wide the lines are, in pixels |
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| Burst | 0 to 100 | 0 | one value | A kick throws the cells out from the middle, spinning, and they spring back |
| Return ° | 1 to 100 | 40 | one value | How fast the cells spring back after a burst |
| Flip | 0 to 100 | 0 | one value | A kick sends a wave along the stroke that turns cells over like cards: how many turn |
| Swell | 0 to 100 | 0 | one value | The bass swells the cells into the gaps |
| Sparkle | 0 to 100 | 0 | one value | The hi-hats make a few cells flash |
| Wobble | 0 to 100 | 0 | one value | The cells' corners sway with the music. Strings: how far the strings swing (the note picks the harmonic) |

#### Shards

Breaks an area into shards. A hit throws them out, spinning, and they snap back, or drift on for good.

![Shards at work](manual/nodes/shards.png)

- **Goes in:** **Path**
- **Comes out:** **Marks**
- **In the picture:** Pen path → Shards → Layer → Brush
- **Try:** Draw round something and it breaks. A **Ramp** in the layer's Colour runs across the shards. With **Then** on drift on, every kick takes it further apart.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Shards | 4 to 300 | 40 | all along | How many there are |
| Focus | 0 to 100 | 40 | all along | Smaller shards towards the middle |
| Gap | 0 to 20 | 2 | all along | Between the shards, in pixels |
| Vary | 0 to 100 | 25 | all along | How much their shades differ |
| Draw | filled, outlines | filled | all along | Filled, or outlines in the toolbar's line weight |
| Fills | by itself, along the path, inside | by itself | all along | By itself: what the path goes round, or a band along it if it goes round next to nothing |
| Band | 4 to 300 | 60 | all along | Along the path: how wide, in pixels |
| Shatters on | kicks, snares, both | kicks | by hand | Which drum breaks it |
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| Burst | 0 to 100 | 50 | all along | How hard a hit throws them |
| Spin | 0 to 100 | 30 | all along | How much they turn as they fly |
| Return | 1 to 100 | 50 | all along | How quickly they snap back |
| Then | drift on, snap back | snap back | all along | Snap back: to their places. Drift on: every hit sends them further |

#### Living cells

A band of cells, as under a microscope, whose walls wander with the bass and jolt on every kick. There is a point in the heart of each.

![Living cells at work](manual/nodes/livingcells.png)

- **Goes in:** **Path**
- **Comes out:** **Cells** (marks), **Hearts** (points)
- **In the picture:** Pen path → Living cells → Layer → Brush; Living cells (Hearts) → Dots (Points); Dots → Layer → Brush; Colour → Layer (Colour)
- **Try:** Put **Dots**, **Flowers** or a **Glow** of its own on **Hearts**. Filled cells under a web in another colour look like stained glass.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Width | 10 to 500 | 120 | all along | How wide the band is, in pixels |
| Cell size | 8 to 150 | 28 | all along | How big a cell is, in pixels. A long stroke has bigger ones, 260 at most |
| Draw | filled, web | web | all along | Web: only the walls, in the toolbar's line weight. Filled: cells with gaps between |
| Gap | 0 to 30 | 3 | all along | Filled: between the cells, in pixels |
| Vary | 0 to 100 | 30 | all along | Filled: how much their shades differ |
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| Wobble | 0 to 100 | 40 | all along | How far they drift with the music |
| Pulse | 0 to 100 | 40 | all along | How hard a kick jolts them |

#### Contours

Lines like a map's, in a band along the path or the area it goes round. The music can push them out, roll them and make them shimmer.

![Contours at work](manual/nodes/contours.png)

- **Goes in:** **Path**
- **Comes out:** **Marks**
- **In the picture:** Pen path → Contours → Layer → Brush
- **Try:** Set **Fills** to *inside* and draw a loop: it becomes an island on a map.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Lines | lines, rings, follow, ridge | lines | all along | Straight lines, rings round the middle, lines that follow the path, or a ridge along it |
| Fills | along the path, inside | along the path | all along | A band along the path, or the area the path goes round |
| Band | 10 to 500 | 80 | one value | How wide the band along the path is, in pixels |
| Spacing | 2 to 200 | 8 | all along | Space between the lines, in pixels |
| Angle | 0 to 180 | 0 | one value | Turns the lines, in degrees |
| Rough | 0 to 100 | 0 | one value | How uneven the lines are, like real ground |
| Width | 0.5 to 80 | 1 | all along | How wide each line is, in pixels |
| Index | 0 to 10 | 0 | one value | Every this many lines a heavier one, like a survey map (0: none) |
| Colours run | along, inward, line by line, by chance | along | all along | How the layer's colours are shared out: along the path, inwards, line by line, or by chance |
| Moire | 0 to 100 | 0 | one value | A second set of lines on top, turned and stretched this much: where the sets cross, big interference waves |
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| Sway ° | 0 to 100 | 0 | one value | The bass turns the top set, so the waves sweep |
| Snap ° | 0 to 100 | 0 | one value | A kick stretches the top set, and it eases back |
| Drift ° | 0 to 100 | 0 | one value | The top set turns slowly on its own |
| Push | 0 to 100 | 0 | one value | A kick pushes the lines out a step (rings outward, follow and ridge lines away from the stroke) |
| Roll | 0 to 100 | 0 | one value | The lines roll out steadily, faster when the music is loud |
| Swell | 0 to 100 | 0 | one value | The bass swells the lines |

#### Tiles

A band of tiles along the path, in one of twelve patterns. Strokes with the same tiles, size and angle fill in each other's empty places. A kick runs along them and turns tiles over.

![Tiles at work](manual/nodes/tiles.png)

- **Goes in:** **Path**
- **Comes out:** **Tiles** (marks), **Middles** (points)
- **In the picture:** Pen path → Tiles → Layer → Brush; Ramp → Layer (Colour)
- **Try:** A **Ramp** in the layer's Colour runs along the band, or makes a mosaic with **Mix** up. Put **Dots** or **Flowers** on **Middles**. Strokes that share a grid fit together like one floor.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Tiles | triangles, squares, hexagons, diamonds, bricks, basketweave, herringbone, octagons & squares, hexagons & triangles, squares & triangles, cairo, kites | hexagons | all along | Which pattern. In the mixed ones each kind of shape takes a colour of its own |
| Size | 8 to 200 | 28 | all along | How big a tile is, in pixels |
| Width | 4 to 600 | 120 | all along | How wide the band is, in pixels |
| Angle | 0 to 180 | 0 | one value | Turns the grid, in degrees |
| Gap | 0 to 100 | 20 | one value | Room between the tiles |
| Draw | filled, outlines | filled | all along | Filled, or outlines in the toolbar's line weight |
| Grid | shared, its own | shared | all along | Shared: one grid for all the strokes. Its own: it starts where you began the stroke |
| Mix | 0 to 100 | 30 | one value | 0: the colours run along the band. 100: a mosaic, by chance |
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| Flow | 0 to 100 | 30 | one value | How fast the colours move along the band |
| Flip | 0 to 100 | 70 | one value | How many tiles turn over as a kick runs by |
| Swell | 0 to 100 | 50 | one value | The bass swells the tiles into the gaps |
| Sparkle | 0 to 100 | 40 | one value | Hats make a few tiles flash |

#### Moire

Two sets of fine lines on top of each other in a band along the path. One moves with the music, and wide waves sweep through them both. Give each a layer.

![Moire at work](manual/nodes/moire.png)

- **Goes in:** **Path**
- **Comes out:** **Lines that stay** (marks), **Lines that move** (marks)
- **In the picture:** Pen path → Moire → Layer → Brush; Moire (Lines that move) → Layer (Marks); Layer → Brush; Colour → Layer (Colour)
- **Try:** Put both outputs on layers of their own, and try two colours. Keep **Angle** small: the wider the turn, the finer the waves.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Pattern | lines, rings, follow | lines | all along | Lines: straight ones, the way you drew. Rings: round the middle of the stroke. Follow: lines that trace it |
| Size | 8 to 600 | 140 | all along | How wide the band is, in pixels |
| Spacing | 3 to 40 | 6 | all along | How far apart the lines are, in pixels. Finer ones make bigger waves |
| Weight | 10 to 80 | 40 | all along | How thick the lines are, in percent of the spacing. About half gives the strongest waves |
| Angle | 0 to 100 | 25 | all along | How far the moving set is turned at rest: a little makes wide slow waves |
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| Drift | 0 to 100 | 20 | all along | The moving set turns by itself, so the waves sweep |
| Bass | 0 to 100 | 50 | all along | The bass turns it |
| Kick | 0 to 100 | 50 | all along | A kick snaps it bigger, and the waves jump |
| Shimmer | 0 to 100 | 30 | all along | Busy music shakes it |

### Marks: Copy

#### Cutter

A stroke that cuts its shape out of the strokes drawn before it, like a biscuit cutter, and the holes move as it moves. Every stroke with a Cutter in it can be cut.

![Cutter at work](manual/nodes/cutter.png)

- **Goes in:** **Marks**
- **Comes out:** **What is left** (marks), **A line round it** (marks)
- **In the picture:** Pen path → Line or shape → Cutter → Layer → Brush; Cutter (A line round it) → Layer (Marks); Layer → Brush
- **Try:** Put a pin on **Cuts** that only changes new strokes: at 0 you paint, at 100 you cut. Draw a few filled shapes, then cut into them.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Cuts | 0 to 100 | 0 | one value | 50 or more: this stroke is a hole in the ones before it. Less: it is paint, and later strokes can cut it |
| Edge | 0 to 40 | 3 | all along | How thick the line round it is, in pixels. 0: none |

#### Repeat marks

Draws finished marks again: mirrored, round the canvas, spinning round the stroke, or in a row. Mirror copies and Rows repeat the path instead, so each copy can look different.

![Repeat marks at work](manual/nodes/repeat.png)

- **Goes in:** **Marks**
- **Comes out:** **Marks**
- **In the picture:** Pen path → Ribbon → Repeat marks → Layer → Brush
- **Try:** It copies finished marks, so every copy is the same. To give each copy its own look, use **Mirror copies** instead.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Kind | mirror, kaleido, spin, row | kaleido | all along | Mirror: left to right, then up and down (3 at most). Kaleido: turned round the middle of the canvas. Spin: round the stroke, turning. Row: one after another |
| Copies | 0 to 12 | 3 | one value | How many more besides the one you draw. One value for the whole stroke |
| Turning ° | -720 to 720 | 30 | one value | How fast they turn, in degrees a second. Below 0 the other way |
| Kick turn ° | 0 to 180 | 0 | one value | Copies spin: how far each kick turns them, degrees |
| Row step ° | 0 to 400 | 40 | one value | How far each steps on from the one before, in pixels |
| Row angle ° | 0 to 360 | 0 | one value | Which way they step, degrees (0 right, 90 down) |
| Row scale ° | -50 to 50 | 0 | one value | Each this percent bigger (below 0 smaller) than the one before |

#### Feedback

Draws what was there a moment ago again, a little smaller, turned and fainter, over and over: tunnels, trails and spirals. A kick runs down the echoes one after another.

![Feedback at work](manual/nodes/feedback.png)

- **Goes in:** **Marks**
- **Comes out:** **Marks**
- **In the picture:** Pen path → Ribbon → Feedback → Layer → Brush
- **Try:** Set **Zoom** below 0 and draw a loop: it falls away into a tunnel.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Echoes | 0 to 40 | 12 | one value | How many times it comes round again |
| Every | 0.02 to 2 | 0.07 | all along | How much later each echo is, in seconds |
| Step | by the clock, on the beat | by the clock | by hand | By the clock: just as long as Every. On the beat: the nearest part of a beat to it, from a sixteenth to four |
| Zoom | -50 to 50 | -6 | all along | How much bigger each echo is, in percent. Below 0 smaller, into the middle |
| Turn | -180 to 180 | 3 | all along | How far each echo turns, in degrees. Below 0 the other way |
| Drift across | -100 to 100 | 0 | all along | How far right each echo moves, in pixels. Below 0 left |
| Drift down | -100 to 100 | 0 | all along | How far down each echo moves, in pixels. Below 0 up |
| Fade | 0 to 90 | 10 | all along | How much fainter each echo is, in percent |
| Hue | -180 to 180 | 0 | all along | Moves each echo's colour round the rainbow, in degrees |
| Middle | canvas, stroke | canvas | all along | What they shrink into and turn round: the middle of the canvas, or of the stroke |

## Colours

What marks are painted with. They go into a Layer's **Colour**, or into any swatch.

### Colours: Pick

#### Colour

One colour you choose. Feed it to several layers and change them all in one place.

![Colour at work](manual/nodes/colour.png)

- **Goes in:** nothing, but its settings take wires
- **Comes out:** **Colour**
- **In the picture:** Pen path → Ribbon → Layer → Brush; Colour → Layer (Colour)
- **Try:** Wire one Colour to several Layers and change them all in one place.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Colour | a colour |  | colour | A colour you choose. Plug in a colour node to replace it |

#### My colour

The Primary or Secondary colour picked in Kinseam when the stroke starts, so the brush follows you.

![My colour at work](manual/nodes/mine.png)

- **Goes in:** nothing, but its settings take wires
- **Comes out:** **Colour**
- **In the picture:** Pen path → Ribbon → Layer → Brush; My colour → Layer (Colour)
- **Try:** Use it when the brush should follow the colours you pick in the main window.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Which | Primary, Secondary | Primary | all along | Primary: left click on a colour. Secondary: right click |

#### Palette

Five colours, or the palette strip. With nothing in Pick, each mark takes one by chance. Plug in Along, Beat or Kick random to choose another way.

![Palette at work](manual/nodes/palette.png)

- **Goes in:** **Pick** (a signal)
- **Comes out:** **Colour**
- **In the picture:** Pen path → Points along → Stamps → Layer → Brush; Palette → Layer (Colour)
- **Try:** With nothing in **Pick**, every mark takes a colour by chance. Plug in **Kick random** and they all change on the kick.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| From | own, strip | own | all along | Own: the five here. Strip: Kinseam's palette strip as the stroke starts |
| First | a colour |  | colour | A colour you choose. Plug in a colour node to replace it |
| Second | a colour |  | colour | A colour you choose. Plug in a colour node to replace it |
| Third | a colour |  | colour | A colour you choose. Plug in a colour node to replace it |
| Fourth | a colour |  | colour | A colour you choose. Plug in a colour node to replace it |
| Fifth | a colour |  | colour | A colour you choose. Plug in a colour node to replace it |

#### Alternate

Two colours in turn, mark by mark. Swap on makes them change places with the music.

![Alternate at work](manual/nodes/alternate.png)

- **Goes in:** nothing, but its settings take wires
- **Comes out:** **Colour**
- **In the picture:** Pen path → Points along → Dots → Layer → Brush; Alternate → Layer (Colour)
- **Try:** Set **Swap on** to *beat* and the two colours change places with the music.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| First | a colour |  | colour | A colour you choose. Plug in a colour node to replace it |
| Second | a colour |  | colour | A colour you choose. Plug in a colour node to replace it |
| Every | 0 to 20 | 1 | all along | How many marks before it changes. 0: all of them have the same colour, for a Swap that changes the whole layer |
| Swap on | off, beat, bar, kick, snare | off | by hand | The two colours change places on every beat, bar, kick or snare, on finished strokes too |
| Swap fade ° | 0 to 1000 | 0 | one value | How long the colours take to fade into each other when they swap, in milliseconds. 0: at once, which a roll of kicks or snares can turn into a strobe |

### Colours: Blend

#### Gradient

Runs through three colours. Position says where: Pressure, Kick or any signal. With nothing plugged in, it runs along the line.

![Gradient at work](manual/nodes/gradient.png)

- **Goes in:** **Position** (a signal)
- **Comes out:** **Colour**
- **In the picture:** Pen path → Ribbon → Layer → Brush; Pressure → Gradient → Layer (Colour)
- **Try:** Plug **Pressure** into **Position**: a light touch is the first colour, a hard press the last.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Start | a colour |  | colour | A colour you choose. Plug in a colour node to replace it |
| Middle | a colour |  | colour | A colour you choose. Plug in a colour node to replace it |
| End | a colour |  | colour | A colour you choose. Plug in a colour node to replace it |

#### Ramp

Two to eight colours, or the rainbow, laid over the marks: along them, inward in rings, by chance, in turn, or wherever a signal says.

![Ramp at work](manual/nodes/ramp.png)

- **Goes in:** nothing, but its settings take wires
- **Comes out:** **Colour**
- **In the picture:** Pen path → Ribbon → Layer → Brush; Ramp → Layer (Colour)
- **Try:** **Colours run** lays the colours along, across, inward, by chance or in turn. **Ping pong** runs them there and back.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| From | my two, own, strip, rainbow | own | all along | My two: Primary and Secondary. Own: the colours here. Strip: Kinseam's palette strip. Rainbow: starting somewhere else each stroke |
| Colours run | along, across, inward, by chance, one by chance, in turn, by place, one a stroke | along | all along | Along or across the marks, inward from the edge, by chance, one after another, where Place says, or one of them for the whole stroke, by chance |
| Ping pong | off, once, twice, three times, four times | off | all along | The colours run there and back: first, last, first again, as many times as you say. More Steps make it smoother |
| Slide ° | off, time, beat, bass, kick | off | by hand | The ping pong travels along the marks, on finished strokes too: steadily with time, a step on every beat, or pushed by the bass or the kick |
| Slide way ° | one way, back and forth | one way | by hand | One way: like light running along the line. Back and forth: it turns round after each there-and-back |
| Slide sync ° | each its own, in step | each its own | by hand | In step: every stroke that slides this way at this speed shows the same place at the same time. Each its own: it starts when you draw it |
| Slide speed ° | -200 to 200 | 25 | all along | How much of one there-and-back it travels, in percent, each second or on each beat (a full Bass or Kick pushes it four times as far). Below 0 it runs towards the start. It never does more than two a second |
| Swap on | off, beat, bar, kick, snare | off | by hand | The colours run from the other end, and back, on every beat, bar, kick or snare, on finished strokes too |
| Swap fade ° | 0 to 1000 | 0 | one value | How long the colours take to fade into each other when they swap, in milliseconds. 0: at once, which a roll of kicks or snares can turn into a strobe |
| Place ° | 0 to 100 | 50 | all along | Where in the colours each mark sits: 0 the first, 100 the last. Plug a signal in |
| Start | 0 to 100 | 0 | all along | How far along the first colour holds before the blending starts, in percent |
| Colours | 2 to 8 | 3 | one value | How many of the colours below it uses |
| First | a colour |  | colour | A colour you choose. Plug in a colour node to replace it |
| Second | a colour |  | colour | A colour you choose. Plug in a colour node to replace it |
| Third | a colour |  | colour | A colour you choose. Plug in a colour node to replace it |
| Fourth ° | a colour |  | colour | A colour you choose. Plug in a colour node to replace it |
| Fifth ° | a colour |  | colour | A colour you choose. Plug in a colour node to replace it |
| Sixth ° | a colour |  | colour | A colour you choose. Plug in a colour node to replace it |
| Seventh ° | a colour |  | colour | A colour you choose. Plug in a colour node to replace it |
| Eighth ° | a colour |  | colour | A colour you choose. Plug in a colour node to replace it |

#### Spectrum

The rainbow. Position moves through it; Start and Spread pick which part.

![Spectrum at work](manual/nodes/spectrum.png)

- **Goes in:** **Position** (a signal)
- **Comes out:** **Colour**
- **In the picture:** Pen path → Ribbon → Layer → Brush; Along → Spectrum → Layer (Colour)
- **Try:** Plug **Along** into **Position** for a rainbow line, or **Kick** to jump through the rainbow.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Start | 0 to 360 | 0 | all along | Where in the rainbow it starts, in degrees |
| Spread | 0 to 360 | 300 | all along | How much of the rainbow it covers, in degrees |
| Strength | 0 to 100 | 75 | all along | 0 is grey, 100 the purest colour |
| Lightness | 0 to 100 | 62 | all along | 0 is black, 100 white |

#### Two textures

Paints a layer's shapes with two pictures at once: one says how solid the paint is, the other blends two colours. On kicks they grow, jump and flash. Plug it into a layer's Colour.

![Two textures at work](manual/nodes/twotextures.png)

- **Goes in:** nothing, but its settings take wires
- **Comes out:** **Colour**
- **In the picture:** Pen path → Line or shape → Layer → Brush; Two textures → Layer (Colour)
- **Try:** Plug it into the Colour of any layer: tiles, clouds or a **Ribbon** can all wear it. Your own pictures are in both lists; add more with **Add texture...** there.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Solid by | none, clouds, seams | clouds | by hand | The picture that says how solid the paint is: light parts are solid, dark parts let through what is below |
| Solid where | it is light, it is dark | it is light | all along | Turn the picture round: solid where it is dark |
| Size | 10 to 400 | 100 | one value | How big that picture is on the canvas. 100: 512 pixels |
| Strength | 0 to 100 | 100 | one value | How much of that picture shows. 0: solid paint |
| Colours by | none, clouds, seams | seams | by hand | The picture that blends the colours: dark parts are the first colour, light parts the second |
| Second where | it is light, it is dark | it is light | all along | Turn the picture round: the second colour where it is dark |
| Colours size | 10 to 400 | 100 | one value | How big that picture is on the canvas. 100: 512 pixels |
| From | my two, my first, own | my two | all along | My two: Primary and Secondary. My first: one colour, lightened by the picture. Own: the colours here |
| First ° | a colour |  | colour | A colour you choose. Plug in a colour node to replace it |
| Second ° | a colour |  | colour | A colour you choose. Plug in a colour node to replace it |
| Highlight | 0 to 100 | 25 | one value | How much lighter the light parts of the colours are all the time |
| ***With the music*** | | | | *What the beat, the bass and the hi-hats do to it* |
| Darken | 0 to 100 | 50 | one value | How far the paint sinks between hits |
| Glow | 0 to 100 | 70 | one value | How brightly the light parts flash on a kick |
| Drift | 0 to 100 | 20 | one value | How fast the colours slide across |
| Bounce | 0 to 100 | 50 | one value | How much the pictures grow on a kick |
| Jump | 0 to 100 | 40 | one value | How far the pictures hop on a kick |
| Shiver | 0 to 100 | 50 | one value | How far the sound itself shakes the colours |
| React | 0 to 100 | 50 | one value | How strongly it answers the music in all |

#### Mix colours

Blends two colours. Plug Kick into Amount to flash from one to the other.

![Mix colours at work](manual/nodes/mix.png)

- **Goes in:** nothing, but its settings take wires
- **Comes out:** **Colour**
- **In the picture:** Pen path → Ribbon → Layer → Brush; Mix colours → Layer (Colour); Kick → Mix colours (Amount)
- **Try:** Plug **Kick** into **Amount** to flash from one colour to the other.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| A | a colour |  | colour | A colour you choose. Plug in a colour node to replace it |
| B | a colour |  | colour | A colour you choose. Plug in a colour node to replace it |
| Amount | 0 to 100 | 50 | all along | 0 is all A, 100 all B |

### Colours: Change

#### Adjust colour

Shifts the hue, strength or brightness of any colour on its way through. In the middle, nothing changes.

![Adjust colour at work](manual/nodes/adjust.png)

- **Goes in:** **Colour**
- **Comes out:** **Colour**
- **In the picture:** Pen path → Ribbon → Layer → Brush; Gradient → Adjust colour → Layer (Colour)
- **Try:** Put it between a colour and the Layer, and plug **Bass** into **Hue shift** to slide the colour round the rainbow.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Hue shift | -180 to 180 | 0 | all along | Turns the colour round the rainbow, in degrees |
| Strength | 0 to 200 | 100 | all along | Below 100 greyer, above it purer |
| Brightness | 0 to 200 | 100 | all along | Below 100 darker, above it lighter |

#### Read colour

Turns a colour back into a number: how bright it is, how strong, or its place in the rainbow.

![Read colour at work](manual/nodes/readcolour.png)

- **Goes in:** **Colour**
- **Comes out:** **Value** (a signal)
- **In the picture:** Pen path → Ribbon → Layer → Brush; Gradient → Read colour → Curve → Ribbon (Width); Gradient → Layer (Colour)
- **Try:** A light colour gives a big number and a dark one a small number: here the bright end of the gradient draws wider.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Read | brightness, strength, hue | brightness | all along | What it measures |

## Layers

The last two steps of every brush.

### Layers: Finish

#### Layer

Gives marks their colour and turns them into a layer. Colour takes a colour node, or a signal that blends from the first swatch to the second. A layer plugs only into the Brush, so layers can never loop.

![Layer at work](manual/nodes/layer.png)

- **Goes in:** **Marks**, **Colour**
- **Comes out:** **Layer**
- **In the picture:** Pen path → Ribbon → Layer → Brush; Along → Layer (Colour)
- **Try:** Give every kind of mark its own Layer, so each can have its own colour, opacity and look.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| Swatch | a colour |  | colour | The layer's colour, when nothing is plugged into Colour |
| Blends to | a colour |  | colour | A signal in Colour blends from the swatch to this |
| Opacity | 0 to 255 | 255 | all along | How solid the layer is |
| ***Look*** | | | | *Metal, glass or oil slick, and a texture* |
| Shading | flat, metal, glass, oil | flat | by hand | Metal, glass or an oil slick. Shows with Draw with: Graphics card |
| Depth ° | 0 to 100 | 50 | one value | Metal and Glass: how wide the rounded bevel is (0 a thin rim, 100 the whole stroke rounded) |
| Travel | 0 to 100 | 0 | one value | A bright pulse runs along the strokes on the beat: how bright (0 off). Shows with Draw with: Graphics card |
| Texture | none | none | by hand | A greyscale grain the layer is painted through, pinned to the canvas |
| Strength ° | 0 to 100 | 100 | one value | How much the grain shows: 0 none, 100 its dark parts fully clear |
| Grain size ° | 10 to 400 | 100 | one value | How big the texture's grain is, in percent (100: it repeats every 256 px) |
| Grain X ° | -400 to 400 | 0 | one value | Slides the texture right (left if negative) inside the layer, in pixels; the layer stays put. Wire it Live to make the grain drift |
| Grain Y ° | -400 to 400 | 0 | one value | Slides the texture down (up if negative) inside the layer, in pixels; the layer stays put. Wire it Live to make the grain drift |
| ***Move*** | | | | *Moves the layer off the stroke, and Pulse, which breathes the canvas fluid* |
| Move X | -400 to 400 | 0 | one value | Moves the layer right (left if negative) of the stroke, in pixels. Wire it Live (say Wave 1 bar, -1 .. 1) and it sways with the music |
| Move Y | -400 to 400 | 0 | one value | Moves the layer down (up if negative) from the stroke, in pixels. Wire it Live and it bounces with the music |
| Pulse | -100 to 100 | 0 | one value | The stroke breathes the canvas fluid: above 0 it pushes the fluid (and the ink floating in it) away, below 0 it pulls it in, faster the closer the ink is. Wire it Live to the Kick with a decay to thump on the beat. Moves only ink in the Canvas fluid (Drift Ink); the stroke itself never changes |
| Reach ° | 0 to 800 | 0 | one value | How far the Pulse reaches, in pixels: the fluid it breathes out is taken back that far away, so the wave stays round it. 0: the whole canvas |

### Layers: The end

#### Brush

The finished brush, where every layer ends. Layers number themselves in the order you connect them. Order says whether the first sits at the back or in front, or lets you arrange them by hand. Flow and Over time are what the whole stroke does after you let go.

![Brush at work](manual/nodes/brush.png)

- **Goes in:** **1**, **2**, **3** and so on, one for each Layer
- **Comes out:** nothing: this is the end
- **In the picture:** Pen path → Ribbon → Layer → Brush; Pen path → Points along → Stamps → Layer → Brush
- **Try:** There is one, and it always stays. Plug in the last Layer and a free socket appears for the next.

| Setting | From, to | Starts at | Wire | What it does |
|---|---|---|---|---|
| ***Flow*** | | | | *What moves the stroke after you let go* |
| Source | off, turbulence, whirlpool, rise, fluid, driftwood, flag | off | by hand | After the pen lifts the stroke drifts, then eases to a stop. Turbulence: swirls. Whirlpool: one spinning eddy. Rise: lifts like smoke. Fluid: a fluid the whole canvas shares, which your pen stirs. Driftwood: floats as one solid piece. Flag: held at one end, it waves |
| Walls ° | off, edge, shapes, both | edge | by hand | Edge: it can't leave the canvas. Shapes: what is already drawn is a wall |
| Pinned at ° | start, end, both | start | by hand | Which end the flag is held at |
| Weight ° | 0 to 100 | 40 | one value | Driftwood: light pieces (0) follow the current at once, heavy logs (100) are slow to get going and coast on |
| Spin ° | 0 to 100 | 50 | one value | Driftwood: how much the fluid's swirls turn the piece. 0 never turns, 100 turns with every eddy |
| Wind ° | 0 to 400 | 120 | one value | Flag: the flag's own wind, in pixels a second. Wire it to Bass and it snaps out on every kick |
| Wind angle ° | -180 to 180 | 0 | one value | Flag: which way the wind blows, in degrees: 0 along the line away from where it's pinned, 90 turned clockwise |
| Flutter ° | 0 to 100 | 40 | one value | Flag: the quick ripple that runs down it from the pin to the free end. 0 none, 100 snapping in a gale |
| Stiffness ° | 0 to 100 | 30 | one value | Flag: 0 silk (bends anywhere, small ripples) .. 100 a sail (keeps the bend you drew, long slow waves) |
| Droop ° | 0 to 100 | 20 | one value | Flag: how much it hangs down when the wind drops. 0 floats where it is |
| Strength ° | 0 to 400 | 60 | one value | How fast the flow moves the stroke, in pixels a second. Canvas fluid: how hard the fluid keeps swirling round the stroke while it flows. Wire it Live to the bass and it surges (gusts) with the music |
| Swirl size ° | 10 to 600 | 120 | one value | How big the swirls are, in pixels (a whirlpool's reach). A stroke never drifts more than 1.5 swirls from where you drew it |
| Detail ° | 1 to 4 | 2 | one value | Layers of smaller swirls inside the big ones (Turbulence). Each one adds cost: 1 is the cheapest |
| Change ° | 0 to 100 | 30 | one value | How fast the swirls themselves change: 0 a steady current, 100 always shifting |
| Curl ° | 0 to 100 | 40 | one value | Canvas fluid: how much of the fluid's small swirling is kept. 0 smooth and lazy, 100 full of little curls |
| Thickness ° | 0 to 100 | 20 | one value | Canvas fluid: thin like smoke (0, coasts for a long time) .. thick like honey (100, slows and stops quickly) |
| Stir ° | 0 to 200 | 100 | one value | Canvas fluid: how hard your pen pushes the fluid while you draw, in percent. 0 draws without stirring |
| Flow time ° | 0 to 60 | 3 | one value | Seconds the stroke flows at full strength after the pen lifts, then it eases out. 60: it never stops (and keeps costing every frame) |
| Ease out ° | 0 to 30 | 2 | one value | Seconds it takes to slow to a stop after Flow time, smoothly. 0 stops dead. A stopped stroke costs almost nothing |
| Bounce ° | 0 to 100 | 30 | one value | At a wall (the canvas edge): 0 slides along it, 100 bounces straight back off it |
| Gap ° | -20 to 100 | 0 | one value | How far the ink keeps from walls and the canvas edge, px, from the ink's outer edge: 0 just touches, more keeps it further in, below 0 lets it overlap |
| Push ° | 0 to 200 | 100 | one value | Walls: Shapes - how hard moving walls (shapes Motion carries, or Live wires pulse) push the fluid and the stroke, in percent. 0: moving shapes aren't walls, as before |
| ***Over time*** | | | | *How strokes breathe, ripple the ink round them, age, wear, hush and dissolve* |
| Keep | 0 to 24 | 0 | one value | How many strokes of this brush stay on the canvas: drawing one more dissolves its oldest. 0 keeps them all; otherwise 3 to 24. Strokes of other brushes are never touched |
| Dissolve ° | 100 to 8000 | 1500 | one value | How long a stroke over Keep takes to fade away, in ms |
| Dissolves ° | now, beat, bar | now | by hand | When a stroke over Keep starts to dissolve: now, or on the next beat or bar |
| Hush grey | 0 to 100 | 0 | one value | Hush: how much colour this brush's strokes lose when the music thins, %. 0 with Hush dim 0: they don't hush |
| Hush dim | 0 to 100 | 0 | one value | Hush: how much this brush's strokes fade when the music thins, % |
| Hush hold | off, on | off | by hand | On: while the music is hushed its strokes hold still |
| Hush hears ° | quiet, breakdowns, both | both | by hand | Quiet: quieter parts. Breakdowns: when the drop detector finds one. Both: either |
| Hush when ° | 0 to 100 | 50 | one value | Hush: how quiet counts as quiet. Higher hushes sooner |
| Hush ease ° | 1 to 80 | 20 | one value | Hush: how slowly the strokes hush and come back, in tenths of a second |
| Swell | 0 to 100 | 0 | one value | Breathe: how much this brush's strokes grow with the bass, round their own centre, % |
| Kick | 0 to 100 | 0 | one value | Breathe: how far they jump on each kick, and settle back, % |
| Wobble | 0 to 45 | 0 | one value | Breathe: how far they turn to and fro with the music's level, in degrees |
| Flicker | 0 to 100 | 0 | one value | Breathe: how much they dim, at random, with the hi-hats, % |
| Stagger ° | 0 to 100 | 30 | one value | Breathe: how out of step the strokes are with each other. 0: all breathe together |
| Ripple bass | -100 to 100 | 0 | one value | Ripple: how hard this brush's strokes push the ink floating in the canvas fluid with the bass, %. It swells away, swings back and rejoins the flow. Below 0 pulls it in |
| Ripple kick | -100 to 100 | 0 | one value | Ripple: how hard each kick knocks the floating ink away before it swings back, %. Below 0 pulls it in |
| Ripple pen | 0 to 100 | 0 | one value | Ripple: your pen makes ripples in the ink already floating, as you draw with this brush, %. Press harder for bigger ones. 0: off |
| Ripple return ° | 0 to 100 | 50 | one value | Ripple: how the ink comes home. Low drifts back slowly, high snaps back |
| Ripple rings ° | 0 to 100 | 75 | one value | Ripple: 0 oozes back like honey, high rings on like water |
| Ripple spread ° | 0 to 600 | 300 | one value | Ripple: how fast, and so how far, the rings run out, in pixels a second |
| Ripple stir ° | 0 to 100 | 5 | one value | Ripple: how much of the music's push stays in the fluid and changes the flow for good, %. 0: the ink comes back completely |
| Age trail | 0 to 60 | 0 | one value | Age colour: after this many newer strokes of this brush, a stroke has gone all the way to its end colour (the Secondary colour it was drawn with). 0: strokes keep their colour; otherwise 3 to 60 |
| Age fade ° | 0 to 100 | 0 | one value | Age colour: how much a stroke fades as it ages, % at the end of the trail |
| Age clock ° | off, beat, bar | off | by hand | Off: strokes age as you draw more. Beat or bar: they also age on every one |
| Age path ° | straight, wheel | straight | by hand | How the colour gets to the end colour: straight across, or round the colour wheel |
| Ghost split | 0 to 150 | 0 | one value | Ghosts: how far two coloured copies of each shape pull apart with the music, px. 0: no ghosts |
| Ghost snap ° | 0 to 100 | 50 | one value | Ghosts: how much further they jump on each snare, and settle back |
| Ghost turn ° | 0 to 100 | 20 | one value | Ghosts: how fast the direction they pull apart in turns. 0: always the same way |
| Ghost fringe ° | 5 to 100 | 60 | one value | Ghosts: how strong the copies are, % of their shape's own opacity |
| Ghost pitch ° | on, off | on | by hand | On: the ghosts take their colours from the music's pitch. Off: red and cyan |
| Wear life | 0 to 32 | 0 | one value | Wear: how many bars this brush's strokes last, crumbling and thinning, before they are gone. 0: they don't wear |
| Wear crumble ° | 0 to 100 | 60 | one value | Wear: how big the bites get. 0 wears a stroke smoothly, 100 breaks it into crumbs |
| Wear thin ° | 0 to 100 | 50 | one value | Wear: how much the edges wear in and lines get thinner |
| Wear chip ° | 0 to 100 | 30 | one value | Wear: how much each kick chips off |

