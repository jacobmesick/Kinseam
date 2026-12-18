# Kinseam web demo

A small taste of Kinseam in a browser: open `index.html` (double-click it, or serve the folder).
No install, no build.

Online: **https://jacobmesick.github.io/Kinseam/** (published from master by
`.github/workflows/pages.yml`; Pages must be on, with Source: GitHub Actions).

- Seven brushes in Kinseam's style: **Silk Ribbon** (strands that sway with the bass),
  **Glitter** (stars that flash with the hi-hats), **Pulse Dots** (dots that march, swell with
  the bass and jump on the kick), **Frequency Bloom** (flowers whose three rings of petals open
  with the bass, mids and highs), **Circuit Trace** (straight runs at 0/45/90 degrees with pads and
  a spark running along), **Waveform Calligraphy** (broad-nib ink whose width records the music as
  you write) and **Gradient Trail** (ages from the first colour to the second and fades away).
- Two colours (**W** swaps them), **Motion** (Together, Whirlpool, Scatter), **Freeze** (Enter),
  **Undo** (Ctrl+Z), **Clear** (Backspace).
- Music from the **microphone** or an audio file (button, or drop it on the page). Five bands and a
  kick detector, like the Audio panel. Without music the strokes breathe at 120 BPM.

![The web demo](../docs/manual/web-demo.png)

This is a demo, not the web version: no Spout/Syphon, MIDI, scenes, songs or saving. The full
Kinseam is Java (Java2D); a real web version means rebuilding the brushes in JavaScript or
WebGPU (see `docs/PROJECT-NOTES.md`). Test: `node tools/tests/web_demo.js`.
