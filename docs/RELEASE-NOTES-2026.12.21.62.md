## Kinseam 2026.12.21.62

### New
- **Brush groups.** Brushes that share a motif stand together under one lead brush in the brush list, in 37 groups. Every brush keeps its name, presets and MIDI pads. The search still finds each one by itself.
- **Five node brushes:** Vine nodes, Roots nodes, Flow Field nodes, Topography nodes and Harmonic Lattice nodes. The old brushes are still there.
- **Saved canvases open moving.** Strokes react to the music again after Save Canvas and Open Canvas. A frozen canvas stays frozen.

### Fixed
- The tips, sap and flowers of a stroke count as part of that stroke, so they stay alive with it.
- "What is costing now" could show far more time than a frame takes.
- The brush cost list is timed for the new engine. It still says somewhat fewer strokes than really fit.
- After a zoom, a puppet's guide lines could show half drawn.
- Moving Brush Lab and node brushes no longer start new drawing threads every frame.

### Good to know
- Some strokes in a saved canvas still open standing still: those drawn with an affect on, taps that fill, MIDI Brush and Mycelium.
- The PDF manual is the one from .61, so it doesn't describe these changes yet.
- Not tried in testing: a tablet, real music, a MIDI controller, Resolume or a Mac.
