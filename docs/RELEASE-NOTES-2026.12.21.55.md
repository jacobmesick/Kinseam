## Kinseam 2026.12.21.55

### New: an engine for many moving strokes (off until you turn it on)
- **Performance window > Draw with > Graphics card, new engine.** Lines, ribbons, dots, stamps and sparks from the Brush Lab are drawn by the graphics card. In tests on an RTX 5090 with Spout on, 1,600 moving Spark Burst or Neon Lines strokes held 60 FPS.
- Everything else is still drawn the way it was: shading (Metal, Glass, Oil, Travel), rough edges, grain, node brushes and the older brushes. They work alongside it, but aren't faster yet.
- Choose **Graphics card** in the same list to go back at any time.

### New: room for strokes
- The Performance window shows how many strokes are drawn and about how many fit at 60 FPS.
- With the new engine on, strokes completely covered by solid ones stop being drawn. When the canvas is full, the oldest fade out softly. Everything stays in the recording. You can turn the fading off.

### New: living SVG
- **File > Export** as SVG now also keeps how you drew it: pen, pressure, timing and brushes, never the audio.
- **File > Open Living SVG** draws it again stroke by stroke, or shows it finished and moving, to whatever music is playing.

### Fixed
- Windows can move or delete an SVG after Kinseam exports it.
