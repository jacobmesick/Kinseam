# Kinseam web demo

A small taste of Kinseam in a browser: open `index.html` (double-click it, or serve the folder).
No install, no build.

- Three brushes in Kinseam's style: **Silk Ribbon** (strands that sway with the bass),
  **Glitter** (stars that flash with the hi-hats) and **Pulse Dots** (dots that march, swell with
  the bass and jump on the kick).
- Two colours (**W** swaps them), **Motion** (Together, Whirlpool, Scatter), **Freeze** (Enter),
  **Undo** (Ctrl+Z), **Clear** (Backspace).
- Music from the **microphone** or an audio file (button, or drop it on the page). Five bands and a
  kick detector, like the Audio panel. Without music the strokes breathe at 120 BPM.

![The web demo](../docs/manual/web-demo.png)

This is a demo, not the web version: no Spout/Syphon, MIDI, scenes, songs or saving. The full
Kinseam is Java (Java2D); a real web version means rebuilding the brushes in JavaScript or
WebGPU (see `docs/PROJECT-NOTES.md`). Test: `node tools/tests/web_demo.js`.
