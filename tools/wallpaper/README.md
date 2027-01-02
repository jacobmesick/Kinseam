# Drawings as wallpapers

**File > Add to Wallpaper Engine** (`AlcWallpaper`) turns the canvas, or living SVGs, into web wallpapers (Wallpaper Engine,
Lively, or a browser) that dance to whatever the person at home plays. Viewer only: no brush, setting, pen point, seed or
sound is in them. `make.sh` does the same from a terminal, on Linux and Mac:

    KINSEAM_DIR=<a Kinseam folder> tools/wallpaper/make.sh drawing.svg out-folder "Title" [zoom] [glow, 0 to 1]

`SIGNATURE=<PNG>` puts the artist's signature over the title. `signature.py` makes one from a photo of it on paper.

## How it works

Like shape keys in Blender. Brushes aren't rebuilt for the web; what they do is recorded.

1. `AlcWallpaperBake` opens the drawing with the real brushes on a clock of its own and plays it 32 seconds twice: once in
   silence, once to a fixed training song (`AlcWallpaperSong`: every mix of kick, snare, hats, bass and chords, quiet and
   full). It writes every shape's outline and colour 10 times a second, and how each puppet part stands 60 times a second.
   Two runs of one sound come out the same to the last point (`AlcTime.isVirtual` switches off everything that goes by how
   fast the computer is; strokes of old drawings that saved no seed get a fixed one).
2. `ears.js` is how a wallpaper hears: Wallpaper Engine's 64 bands turned into 23 "feelings" (level, bass, mids, highs, each
   now, just now and lately; kick, snare and hat, each fading at three speeds; brightness), by Kinseam's own rules. What it
   hears in the training song is in `heard.json`. **Change the song or `ears.js` and make that file again**
   (`tools/wallpaper/heard.js`; `tools/tests/wallpaper.sh` checks it).
3. `AlcWallpaperPack` lays the two side by side and decides for every shape:
   - the music tells where it stands: up to three movements (ridge regression), and how much of each every feeling gives;
   - it moves, but where it stands can't be told (ribbons that flow, lines that crawl): a **ride**, its track from the song's
     full bars. Only the pace is learned, and in silence it goes home;
   - its outline is another one every moment (glass, glitter, bolts, sparks born on a hit): a **film** of the same bars. Each
     kick heard takes it on to the next kick of the film;
   - it never moves: one outline, kept ready drawn.

   A puppet's parts are kept as a joint, an angle and a place, in step with the beat. It writes one `index.html`.
4. `viewer.js` adds it up for the music of now. A shape that hasn't changed isn't built again, nothing changed means nothing
   drawn, and after 4 s without music it draws half as often.

How alike it is, on a song it never heard (the wallpaper against Kinseam itself): the picture's movement follows Kinseam's at
0.5 to 0.7 (before: 0.1 to 0.5), with 1.0 to 1.4 times as much of it. Where a single ribbon stands is only loosely the same.

Each run is a helper: a second Kinseam without a window (`Alchemy.HELPER`, `-Dkinseam.helper=true`) whose settings are
forgotten (`AlcHelperPrefs`; on Windows they would be the artist's, in the registry). It takes no sound, MIDI, pen or
output, and writes nothing in Kinseam's folder. Up to three run at once, two cores each.

Every wallpaper gets a new folder: Wallpaper Engine keeps its own settings for a folder, and a stuck one stayed silent
after its files were replaced.

Test: `tools/tests/org/alchemy/core/WallpaperCheck.java`.

## Limits

- Metal, Glass, Oil, Travel, grain and blend modes: not carried over, or not tried.
- A film goes at 10 pictures a second where the outline changes, and no two kicks look alike for 20 beats; then it starts again.
- The training song is at 124 BPM. What a brush does only at other speeds isn't seen.
- Movement in silence runs forward and gently back. Puppets go round without a seam.
- Mirror's copies are carried over. Glow is one soft glow over the whole picture (0 to 1; 0.45 is close to Kinseam's), not the show's own effects.
- Open Enso and the Moth run in Wallpaper Engine on Windows. A 426-stroke mirrored drawing makes a 21 MB page. Not tried: Dancer, Eel, long chains of joints. The menu item itself: tried on Linux, not yet on Windows.
- Hand and knob moves of a puppet aren't in a living SVG, so not here either: the music does it.

## Next

An after-show list of the night's marks with a *Make wallpapers* button.

## From Wallpaper Engine's own docs (read 2026-12-31)

Site: https://docs.wallpaperengine.io/en/ (web wallpapers: `/en/web/overview.html`; one-page version: `/web/ai-reference.md`)

- Sound arrives about 30 times a second and has no fixed top, so it needs its own automatic gain. Register the listener
  while the page loads, only once. It goes quiet when paused or when Audio recording is off.
- Frame rate is ours to limit. Draw at 30 until the user's setting arrives.
- Everything must work offline, from relative paths. Edit `project.json` only while the editor is closed.
- Test with File > Apply Wallpaper: the editor's preview always gets sound, so it can't show a sound problem.
- Publish only from the app's Workshop menu; no script may upload. The preview picture must be square.
- Web wallpapers can't go to the Android app; scene and video ones can.
- To try: media integration (song title, artist, cover colours) reaches web wallpapers.
