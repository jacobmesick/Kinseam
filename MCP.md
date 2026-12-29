# Kinseam MCP: let Claude use Kinseam

Kinseam includes an **MCP server**. MCP (Model Context Protocol) is how AI apps such as Claude
connect to other programs. Through it, Claude can see Kinseam and drive it. It can pick brushes,
set colours, draw strokes and shapes, change any brush setting, run the screen effects, Spout and
songs, read the music input, and take screenshots to check its work.

Use it to sketch ideas with Claude, set up looks before a show, build MIDI mappings, test brushes,
or ask Claude why the frame rate dipped.

## Turning it on

**With the installer:** leave **Claude MCP** ticked (it is ticked by default). It adds Kinseam to
Claude Desktop's settings. Restart Claude Desktop afterwards and Kinseam appears among its
connectors.

**On an existing Kinseam folder:** run this once from the Kinseam folder, then restart Claude Desktop:

```
runtime\bin\java.exe -cp Kinseam.jar org.alchemy.mcp.Setup install
```

If your Kinseam folder has no `runtime` folder, use the `java` that runs Kinseam.

**On a Mac:** open Kinseam once (so `~/Kinseam` exists), then run this once in Terminal and restart
Claude Desktop:

```
/Applications/Kinseam.app/Contents/runtime/Contents/Home/bin/java -cp ~/Kinseam/Kinseam.jar org.alchemy.mcp.Setup install
```

**In Kinseam:** **Help > Let Claude Control Kinseam (MCP)** turns the connection on or off at any
time. The installer's Claude MCP option turns it on. When Claude opens Kinseam itself (the
`start_kinseam` tool), the connection is always on.

**Claude Code and other MCP apps:** run the server with
`java -cp <Kinseam folder>\Kinseam.jar org.alchemy.mcp.KinseamMcp --dir <Kinseam folder>`.
For Claude Code, for example:

```
claude mcp add kinseam -- "C:\Users\you\Kinseam\runtime\bin\java.exe" -cp "C:\Users\you\Kinseam\Kinseam.jar" org.alchemy.mcp.KinseamMcp --dir "C:\Users\you\Kinseam"
```

## What Claude can do (48 tools)

| Area | Tools |
|---|---|
| Show | `show_list` (the show's brushes in order: add, remove, move, next, previous) |
| Status | `kinseam_status`, `start_kinseam`, `performance`, `read_log` (`which: "selftest"` runs the Kinseam Self-Test) |
| Brushes | `list_brushes`, `select_brush`, `set_affect`, `brush_presets`, `hold` (keep the brush while scenes and songs change), `brush_lab` (list, use, write, wire and delete Brush Lab brushes; `help` explains their settings a topic at a time) |
| Every setting | `list_controls`, `set_control`: every slider, toggle and list in every brush, the audio Reactions, the screen Effects, the toolbar and the Songs pads |
| Colour and pen | `set_colors` (colour, second colour, background, alpha, swap), `set_pen` (line weight, Fill/Stroke, Over/Under, shape mode, Steady Hand) |
| Drawing | `draw_stroke` (any points, with pressure and speed), `draw_shape` (line, circle, ellipse, rectangle, polygon, star, spiral, wave, zigzag, heart, infinity, scribble), `clear_canvas`, `undo`, `redo`, `history` (the undo steps, and going back to one), `freeze` |
| Seeing | `screenshot` in three views: `output` (what Spout sends), `canvas` (as on your screen) or `window` (with the toolbars) |
| Output | `spout` (Spout on Windows, Syphon on the Mac: on/off, transparent, 1920x1080, premultiply, fps, flip on the Mac, `ndi` on/off; reports `output`, `ndi_status`, `frames_flowing`), `effects` (on/off, presets, every setting), `canvas_size`, `background_image` |
| Music | `audio_status` (level, BPM, beats, bands, brightness, change, spectrum), `modulation` (let a music source or tempo wave move any brush slider), `scenes` (save whole looks, morph between them over bars, or arm one for the next drop), `echoes` (up to two extra brushes that draw with yours, live or a beat-synced delay behind), `motion` (move everything drawn: Together, Each stroke, Scatter, Whirlpool or Tunnel; Breathe with the bars), `puppet` (SVG parts that carry the strokes drawn on them: make, wire, pose, paint on one layer, clear one layer, order the layers, flip a part, flutter with the music, paint both sides at once), `audio_setup` (input, genre preset, band ranges and sensitivity, React late for streams), `tempo` (tap, lock, resync) |
| Songs and files | `songs` (list, record, save, play, go, stop), `clips` (record a drawing and fire it later), `render_video` (a video of a set), `player` (the Player: song order, play/next/stop/clear on the bar, auto-play, loop, skip, Fade or Cut on the beat), `sets` (save or open a whole show as one .kset file; opening backs up first), `canvas_file` (save/open .kcanvas, export PNG), `replay` (the replay buffer: start, stop, save the last 15-60 s as an MP4 in a social-media shape; `loud` brings its sound to -14 LUFS, on unless saved otherwise) |
| Brush cost | `brush_cost`: `brush` (one brush, by name), `all` (every brush) or `live` (the frame now, split by brush, plus the screen effects stage by stage as timed by the graphics card). Says how many moving strokes of a brush fill a 60 FPS frame here, its level, how long it takes to stop moving, and the causes ranked with fixes (Brush Lab brushes layer by layer). Ask Claude *"which of my brushes are heavy, and why?"* or *"what is slowing the show down right now?"* |
| Everything else | `list_menu` and `run_menu` (any menu command), `midi_mappings` (list, map a control to a CC or note, unmap), `show_panel` (open any panel or puck), `layout` (where each panel is; apply or save the Perform, Build Brushes and Set Up layouts; move a panel to the left or right side; what Tab does) |

Undo takes back what Claude does to the canvas, the colours and the settings, the same as a change made by hand. It
doesn't bring back files. A scene, a clip or a Brush Lab brush that is deleted (by Claude or by you) is kept in a
**Deleted** folder beside the others: move it back up to have it again. A deleted preset, or a file that was replaced,
is gone, so Claude is told to ask first.

## Safety

- Only programs on **this computer** can connect: Kinseam listens on 127.0.0.1, never on the
  network. Each request must also carry a key, which Kinseam keeps in the `mcp` folder inside the
  Kinseam folder.
- Claude is told that Kinseam may be in use for a live show, and to ask before clearing the canvas,
  taking away or swapping the puppet, turning Spout off, or making big changes while music is playing.
- To turn the connection off, untick **Help > Let Claude Control Kinseam**. Uninstalling also
  removes Kinseam from Claude Desktop's settings.

## Troubleshooting

- **Claude says Kinseam isn't reachable:** Kinseam is closed, or **Help > Let Claude Control
  Kinseam** is off. Ask Claude to start Kinseam, or turn the option on.
- **Kinseam doesn't appear in Claude Desktop:** restart Claude Desktop. To check where the entry
  went, run `java -cp Kinseam.jar org.alchemy.mcp.Setup show` from the Kinseam folder.
- **"Wrong key":** restart Claude Desktop so it reads the current key.
