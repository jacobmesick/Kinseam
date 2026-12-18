KINSEAM FOR THE MAC
===================

Which download?
  Apple menu > About This Mac. If it says "Chip: Apple M1/M2/M3/M4..." use the
  "mac-apple-silicon" download. If it says "Processor: ... Intel" use "mac-intel".
  Needs macOS 12 (Monterey) or newer. Java is included - nothing else to install.

Install
  1. Open the .dmg and drag Kinseam onto the Applications folder in its window.
     (From the zip: double-click it, then drag Kinseam.app into Applications.)
  2. The first time, macOS says it cannot check the app for malicious software
     (it is not from the App Store). Click Done, then open
     System Settings > Privacy & Security, scroll down and click "Open Anyway"
     next to Kinseam, and confirm. (On macOS 12-14 you can also right-click
     Kinseam.app > Open > Open.) You only do this once.
     If macOS instead says the app "is damaged", open Terminal and type:
       xattr -dr com.apple.quarantine /Applications/Kinseam.app
     then open it again. (It only means the download is not signed by Apple.)
  3. When Kinseam asks for the microphone, click Allow - it listens to the music
     to move the drawing. (Changed your mind? System Settings > Privacy &
     Security > Microphone > Kinseam.)

Into Resolume (Syphon)
  1. In Kinseam, click the Syphon button on the toolbar (or the Player's Syphon pad).
  2. In Resolume: Sources > Syphon > "Kinseam". Drag it onto a clip.
  The Syphon options (Player > Syphon options...) have "Transparent background"
  and "Flip vertically" - if the picture arrives upside down in another app,
  tick Flip.

To another computer (NDI)
  Kinseam can also send NDI, for apps or computers that take NDI. Install the
  free NDI Tools from ndi.video first, then tick "Also send NDI" in the Syphon
  options. NDI(R) is a registered trademark of Vizrt NDI AB.

Your files
  Songs, Scenes, Sets, logs and your own modules, shapes and textures live in
  the "Kinseam" folder in your home folder (Finder > Go > Home). A new version
  of the app replaces Kinseam's own files there and leaves yours alone.
  From a Windows PC: copy its Songs, Scenes, Canvases and Sets folders (and any
  modules, shapes or textures you added) into that folder. For MIDI mappings,
  presets and Reactions, save a Set on the PC and open it on the Mac.

Something not working?
  Help > Kinseam Self-Test... checks the graphics card, Syphon, NDI, the music
  input and MIDI. Click Copy and send the report. It runs by itself the first
  time a new version starts.

Pen tablets are not supported on the Mac yet; the mouse and trackpad draw
(and MIDI controllers work as on Windows).
