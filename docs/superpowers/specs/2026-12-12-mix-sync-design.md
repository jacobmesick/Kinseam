# Playing Kinseam in sync with a DJ's recorded mix or live stream - design proposal

Status: **C done (React late, manual chapter 8); A built 2026-12-18 (Session > Render Video..., `AlcRender`); B not started.** Written 2026-12-12 while working through the to-do list on my own;
Jacob should pick a direction before any code is written.

## What exists today

- A **Song** (`AlcSongs`, `.kinseam` files) is a recording of what you drew, stroke by stroke,
  with times measured from the song's start.
- Playback starts **now**, on the **first sound** the music input hears, or on an **OSC** cue
  (Resolume). After the start nothing keeps it aligned: if the mix is played from a different
  point, has a gap, or the playback device runs slightly fast or slow, the drawing drifts.
- Brushes react to the **live** music input, not to what they heard while recording. So a song
  played back over a different track looks different - which is a feature live, but means a
  replay is not a faithful copy of the night.

## Three situations, three answers

### A. "Post the night online": a video of the set with the mix under it (recommended first)

The DJ records the mix; Kinseam recorded the Songs. Afterwards, Kinseam renders a video: it plays
the Songs against the **recorded mix file** frame by frame (not in real time), feeding the brushes
the analysis of that file, and writes an MP4 with the mix as its soundtrack.

- Result: a frame-exact, shareable video (YouTube, SoundCloud visualiser, Instagram) that looks
  like the night, at any resolution, even on a slow laptop.
- Work:
  1. A **virtual clock**. Brushes and Kinseam's timers read `System.currentTimeMillis()`; an offline
     render needs one clock that advances by exactly 1/fps per frame. `AlcFrameClock` and
     `AlcClockTimer` are the natural place; every `currentTimeMillis()` in modules and core has
     to go through it (176 call sites, mostly mechanical).
  2. **Audio from a file**: decode WAV/MP3/FLAC (Java Sound reads WAV; MP3/FLAC need a small
     decoder or ffmpeg) and push it through the same `AlcAudio` analysis block by block.
  3. **Frames out**: render each frame to an image and pipe it to **ffmpeg** (bundled or found on
     the PATH) with the mix as the audio track.
  4. A small **Render video...** window: pick songs (or the Player order), the mix file, an
     offset (where the first song starts in the mix), size and fps.
- Size: 4-6 sessions (the virtual clock is half of it).
- Risk: brushes with their own threads or timers that ignore the clock; found by rendering the
  same song twice and comparing frames (a good automated test).

### B. "The DJ replays the mix and Kinseam follows": live alignment

At a later gig or stream, the recorded mix is played again and Kinseam should replay the Songs
exactly where they belong, even if the mix is started from the middle.

- While recording a Song, store a **fingerprint** of the music: the times of the kicks and a coarse
  band-energy curve (a few KB per hour).
- During playback, listen for 10-20 s, **cross-correlate** what is heard with the stored
  fingerprint to find where in the mix we are, jump the Song there, then keep correcting small
  drift every few seconds (nudging the playback rate, never jumping while drawing).
- Size: 2-3 sessions. Works with any player (CDJs, a laptop, a stream) because it only listens.
- Limit: the brushes still react to the live input (which is the same mix, so they look the same).

### C. Live stream (Twitch, YouTube Live) with the DJ's audio

The picture and the sound travel separately into the streaming software, so the question is only
latency, and it's solved where the stream is mixed:

- Send Kinseam into **OBS** with Spout (Windows; OBS's Spout2 plugin), Syphon (Mac) or NDI.
- If the picture runs ahead of or behind the sound, set **OBS > Audio Mixer > Advanced Audio
  Properties > Sync Offset** on the audio source (positive = delay the sound).
- Kinseam can't know the stream's audio latency, so the number is set by hand. For a picture
  that reacts too early, **React late** (Audio panel, 0-2000 ms; built 2026-12-18 at Jacob's
  pick) holds the music back before Kinseam reacts.
- Size: the manual (chapter 8) plus the React late setting.

## Recommendation

1. **C now** (documented in `docs/MANUAL.md`, chapter 8).
2. **A next** - it gives something to share after every gig, and its virtual clock also makes
   brushes testable frame by frame, which helps everything else.
3. **B** if replaying a recorded mix live becomes a real need.

## Questions for Jacob

- Which one did you mean: a video of the set afterwards (A), following a replayed mix live (B), or
  streaming (C)?
- For A: is ffmpeg on the computer acceptable, or must Kinseam bundle it (about 80 MB on Windows)?
- Does the DJ's recording usually start before the first Song (so an offset is needed), or does
  the recording and the first Song start together?
