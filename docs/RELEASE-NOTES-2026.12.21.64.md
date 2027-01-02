## Kinseam 2026.12.21.64

### Faster
- **Stained Glass** runs at full speed. One stroke could bring .63 down to about 35 frames a second; in testing, 40 strokes settle at 60.
- **Long lines stay smooth while you draw them.** Stained Glass could freeze for up to 2 seconds on a very long line. Contour Map, Tessellation and Ink Bleed had the same kind of problem and are faster too.
- **The Stroke Outline guide** (the O key) no longer slows drawing down on long or detailed lines.

### New
- **Add to Wallpaper Engine** (File menu): your drawing, or saved ones, as live wallpapers that move to whatever is playing. They are made in the background while you draw.
- **The same nodes in the Brush Lab and in Puppet Layers:** maths (Sine, Min, Max, Clamp and more), Remap, Stairs, Glide, Compare, Logic, Switch, Toggle, Count and Hold. Each has a page in `docs/NODES.md`.
- **Puppet Layers' node view:** select, move, copy, paste, duplicate and delete several nodes at once, zoom and Fit buttons, and the Brush Lab's shortcuts.
- **Brush list:** each "... nodes" brush now stands in the same group as the old brush it was made from.

### Fixed
- The brush cost list no longer shows 0.0 ms for Line nodes and Gradient Trail nodes.
- **Fit** in the Brush Lab shows even the tallest brush with every preview open.
- A mirrored living SVG opens whole, and its sliders end where you left them.

### Good to know
- **Wallpapers** don't carry over textures, grain, Metal, Glass or screen effects. Making one uses several processor cores for a few minutes, so do it after the show.
- **Puppets saved with the new nodes lose those nodes in .63 or older.** Keep a copy of any puppet you still need in an older version.
- In Puppet Layers, dragging an empty spot now draws a selection box. Hold Space or the middle button to move the view.
- On a very long line, the glass and the outline guide can trail the pen slightly. Ink Bleed nodes and Storm Clouds nodes can still hitch for a moment when the pen lifts.
- The PDF manual covers all of this.
- Not tried in testing: Resolume, MIDI or a Mac, and the wallpaper menu item on Windows.
