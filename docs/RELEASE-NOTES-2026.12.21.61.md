## Kinseam 2026.12.21.61

This has everything that was made for .60, which was not released on its own.

### New
- **Every stroke stays alive.** Brushes no longer stop their oldest strokes when the canvas gets full: they all keep moving with the music.
- **Clear then Undo, and Undo then Redo,** bring your strokes back moving.
- **Stroke limit up to 1,000.** The slider stops at every 50. You can still type any number.
- **An X in the brush search** clears it.
- **Mark This keeps the drawing:** a living SVG is saved beside each mark's picture.

### Faster
- Every brush's outlines are drawn on the new engine, so full canvases hold their frame rate much better. Puppets are faster too.
- Storm Clouds, Silk Ribbon and Frost do much less work per frame. The shapes are the same.

### Changed
- Tessellation **Size** starts at 28, and Frost **Density** stops at 50. Presets and canvases you saved keep their look.

### Fixed
- After a Clear, the Brush Lab's canvas fluid is still again. In .60, old currents could stay in it and move the next stroke.

### Good to know
- The heaviest brushes still slow down with very many strokes. At 1920x1080 with 200 large strokes, Moire runs at about 29 frames a second. Storm Clouds runs at about 35 with 130.
- The new engine is a switch in the Performance window, as before.
- Not tried in testing: a tablet, real music, a MIDI controller, Resolume or a Mac.
