## Kinseam 2026.12.21.56

### Faster: shaded brushes on the new engine
- Metal, Glass, Oil and Travel are now drawn by the new engine too. In tests on an RTX 5090 with Spout on, Pulse Lines went from 47 FPS at 100 strokes to 60 FPS at 1,000. Chrome Ribbon, Glass Ink and Oil Ribbon held 60 FPS at 1,600.
- The Travel pulse stays inside the stroke, so it no longer leaves smudges at sharp corners.
- The new engine is still off until you choose it: **Performance window > Draw with > Graphics card, new engine**.

### Changed
- The Performance window's "about how many fit" is more careful, so it matches what was measured better.

### Fixed
- With the new engine on, a shaded stroke's light could vanish when solid strokes covered it.

### Still drawn the way it was
- Rough edges, grain, Copies, Breathe, node brushes and brushes outside the Brush Lab. They work alongside the new engine, but aren't faster yet.
