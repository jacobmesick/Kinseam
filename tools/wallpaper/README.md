# Drawings as wallpapers

**File > Add to Wallpaper Engine** (`AlcWallpaper`) turns the canvas, or living SVGs, into web wallpapers (Wallpaper Engine,
Lively, or a browser) that dance to whatever the person at home plays. Viewer only: no brush, setting, pen point, seed or
sound is in them. `make.sh` does the same from a terminal, on Linux and Mac:

    KINSEAM_DIR=<a Kinseam folder> tools/wallpaper/make.sh drawing.svg out-folder "Title" [zoom] [glow, 0 to 1]

`SIGNATURE=<PNG>` puts the artist's signature over the title. `signature.py` makes one from a photo of it on paper.

## How it works

Like shape keys in Blender. Brushes aren't rebuilt for the web; what they do is recorded.

1. `AlcWallpaperBake` opens the drawing with the real brushes on a clock of its own and plays it five sounds, one run each:
   silence, steady bass, mids, highs, and kicks. It writes every shape's outline and colour 8 times a second, and how each
   puppet part stands 60 times a second. Two runs of one sound come out the same to the last point (`AlcTime.isVirtual`
   switches off everything that goes by how fast the computer is).
2. `AlcWallpaperPack` keeps the outlines at rest and how far each sound bends them. Three special cases: dots that walk
   along their stroke follow their own track; petals that spin are turned back first, so only their opening is kept; a
   puppet's parts are kept as a joint, an angle and a place, for each sound. It writes one `index.html` with everything in it.
3. `src/org/alchemy/data/wallpaper/` is the page: it adds it up to the music it hears, with Kinseam's kind of auto gain and a
   kick detector. Bends answer at once; a puppet's swing fades from one sound's dance into another's.

Each run is a helper: a second Kinseam without a window (`Alchemy.HELPER`, `-Dkinseam.helper=true`) whose settings are
forgotten (`AlcHelperPrefs`; on Windows they would be the artist's, in the registry). It takes no sound, MIDI, pen or
output, and writes nothing in Kinseam's folder. Up to three run at once, two cores each.

Every wallpaper gets a new folder: Wallpaper Engine keeps its own settings for a folder, and a stuck one stayed silent
after its files were replaced.

Test: `tools/tests/org/alchemy/core/WallpaperCheck.java`.

## Limits

- Metal, Glass, Oil, Travel, grain and blend modes: not carried over, or not tried.
- A shape whose outline changes its number of points with a sound doesn't bend to that sound. New shapes on each hit
  (sparks) aren't made.
- Movement in silence runs forward and gently back. Puppets go round without a seam.
- Mirror's copies are carried over. Glow is one soft glow over the whole picture (0 to 1; 0.45 is close to Kinseam's), not the show's own effects.
- Open Enso and the Moth run in Wallpaper Engine on Windows. A 426-stroke mirrored drawing makes a 12 MB page. Not tried: Dancer, Eel, long chains of joints. The menu item itself: tried on Linux, not yet on Windows.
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
