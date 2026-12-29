## Kinseam 2026.12.21.57

### New: Puppets (Show > Puppets...)
- SVG parts that carry your strokes. What you paint on a wing stays on that wing and moves with it. The audience sees only the strokes, unless you switch a part on.
- Draw parts on the canvas or import your own SVG, and choose each part's pivot. Start from the Moth, the Dancer or the Eel.
- Parts, the joints between them and the music are nodes, as in the Brush Lab.
- **Flutter with the music**: wings beat faster as the music gets more intense.
- **Symmetry**: paint one wing and the other gets its own reversed strokes. **Copy across** does it for strokes already there, and **Make other side** builds the matching part.
- **Paint on** one layer alone, large and still, while the audience keeps seeing everything.
- **Layers**: drag them into the order you want. **Clear** takes only the layer you are painting on.
- Every puppet control can learn a MIDI knob or pad.
- Saved canvases and living SVGs keep the puppet.

### Faster: shaded brushes on the new engine (this was 2026.12.21.56, which never went out on its own)
- Metal, Glass, Oil and Travel are now drawn by the new engine too. In tests on an RTX 5090 with Spout on, Pulse Lines went from 47 FPS at 100 strokes to 60 FPS at 1,000. Chrome Ribbon, Glass Ink and Oil Ribbon held 60 FPS at 1,600.
- The Travel pulse stays inside the stroke, so it no longer leaves smudges at sharp corners.
- The new engine is still off until you choose it: **Performance window > Draw with > Graphics card, new engine**.
- Rough edges, grain, Copies, Breathe, node brushes and brushes outside the Brush Lab are still drawn the way they were.

### Changed
- The Performance window's "about how many fit" is more careful, so it matches what was measured better.

### Fixed
- With the new engine on, a shaded stroke's light could vanish when solid strokes covered it.

### Good to know
- A canvas saved with a puppet opens only in this version or a newer one.
- Without a puppet, Kinseam draws as it did in 2026.12.21.56.
- Puppets haven't been tried yet with a tablet, a real MIDI controller, live music or Resolume.
