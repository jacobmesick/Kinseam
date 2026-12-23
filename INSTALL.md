# Installing Kinseam on Windows

(On a Mac? See [Installing Kinseam on a Mac](#installing-kinseam-on-a-mac) below.)

Kinseam runs on 64-bit Windows 10 or 11. The installer includes everything Kinseam needs,
including its own copy of Java, so there is nothing else to download.

## Install

1. Go to the [Releases page](https://github.com/jacobmesick/Kinseam/releases) and download
   **Kinseam-Setup-*version*.exe** from the newest release.
2. Double-click the file to run it.
   - Windows SmartScreen may say *"Windows protected your PC"* because the installer isn't
     signed with a paid certificate. Click **More info**, then **Run anyway**.
3. Click **Next** through the pages, then **Install**.
   - The default folder is `C:\Users\<you>\Kinseam`. Kinseam saves your canvases, recordings
     and updates in its own folder, so choose a folder you can write to. Avoid
     `C:\Program Files`.
   - Administrator rights aren't needed.
4. On the **Components** page, leave **Claude MCP** ticked if you use the Claude desktop app. It
   lets Claude see and drive Kinseam (see [MCP.md](MCP.md)); restart Claude Desktop afterwards.
5. Leave **Start Kinseam** ticked and click **Finish**.

The installer adds a **Kinseam** shortcut to the Start menu and, optionally, the desktop.

## Updating

- **From inside Kinseam:** choose **Help > Check for updates...**. Kinseam asks GitHub for the
  latest release and shows what's new. Click **Download and restart**: it downloads the small update
  (Kinseam itself and its brushes, not the Java runtime), checks it, keeps a copy of what it
  replaces in `update\backups`, closes, puts the new files in and opens again. Your canvases, brushes
  and settings are kept. With **Help > Check for updates at start-up** ticked (it is at first),
  Kinseam looks once a day and shows a small note when there's a new version; it never interrupts.
  A release that needs more than that says so and opens the release page for the full installer.
- **By hand:** put the new files in Kinseam's `update` folder and choose **Help > Install update
  and restart**.
- **New full version:** run the newer installer and install into the same folder. Your canvases,
  songs, recordings and settings are kept. If Kinseam is still running, the installer says so and
  offers to close it. This includes Claude Desktop's connection to Kinseam, which keeps Kinseam's
  Java open while Claude Desktop runs. Press **OK** and it closes them and carries on. Restart Claude
  Desktop afterwards so Claude connects to the new version.

## Uninstalling

Open **Settings > Apps > Installed apps**, find **Kinseam** and choose **Uninstall**. You can also
run `Uninstall Kinseam.exe` in the Kinseam folder.

The uninstaller removes the program. It keeps your `Canvases`, `Songs` and other files you made,
so delete the folder yourself if you no longer want them.

## Using Kinseam with other apps (optional)

- **Spout (Resolume, TouchDesigner, OBS):** click the toolbar's **Spout** button. Kinseam
  appears as the Spout source **"Kinseam"**. Spout support is built in, so nothing else needs
  installing.
- **NDI (other computers, or apps that take NDI):** install the free **NDI Tools** from
  [ndi.video](https://ndi.video). Then open the Spout options (right-click **Spout**, or the
  Player's **Spout options...**) and tick **Also send NDI**. Kinseam appears as the NDI source
  **"<computer name> (Kinseam)"**. NDI can run with or without Spout. NDI® is a registered
  trademark of Vizrt NDI AB.
- **Pen tablet:** pressure works through your tablet driver (Wacom, XP-Pen, Huion and others).
  Install the tablet maker's driver, and in its settings turn on Windows Ink or WinTab.
- **MIDI controllers:** plug in the controller before starting Kinseam. Right-click a
  control and choose **Learn MIDI** to map it.
- **Music input:** in the **Audio** panel on the left, choose the input that carries the music,
  such as a line-in, loopback or Voicemeeter bus.

## Troubleshooting

- **Kinseam doesn't open:** run `Start Kinseam.bat` in the Kinseam folder. If it still fails,
  look at `kinseam-err.txt` in the same folder.
- **"Error opening file for writing ... runtime\lib\modules" while installing:** Kinseam's Java
  is still running. Installers from 2026.12.19.3 close it for you. With an older installer, quit
  Kinseam and Claude Desktop, then press **Retry**.
- **Graphics are slow or glitchy:** update your graphics driver from NVIDIA, AMD or Intel.
- **Resolume doesn't see the Spout source:** make sure Kinseam's **Spout** button is on. Then pick
  **Kinseam** from Resolume's Sources list. If it's missing, restart Resolume.
- **Something else isn't working:** choose **Help > Kinseam Self-Test...**. It checks the graphics
  card, Spout, NDI, the music input and MIDI. Click **Copy** and paste the report in a message.

# Installing Kinseam on a Mac

Kinseam runs on macOS 12 (Monterey) or newer. Each download includes its own copy of Java, so
there is nothing else to install.

## Which download?

Open the **Apple menu > About This Mac**.

- **Chip: Apple M1, M2, M3, M4...** → download **Kinseam-*version*-mac-apple-silicon.dmg**.
- **Processor: ... Intel ...** → download **Kinseam-*version*-mac-intel.dmg**.

Both are on the [Releases page](https://github.com/jacobmesick/Kinseam/releases). (There are
also `.zip` versions of each, with the same app inside, if a `.dmg` won't open.)

## Install

1. Double-click the `.dmg`. In the window that opens, drag **Kinseam** onto the **Applications**
   folder. Then eject the "Kinseam" disk in Finder's sidebar. (With the zip instead: double-click it
   and drag **Kinseam.app** into **Applications**.)
2. Open Kinseam. The first time, macOS says it can't check the app, because it isn't from the
   App Store or signed by Apple. Click **Done**. Then open **System Settings > Privacy &
   Security**, scroll down, click **Open Anyway** next to Kinseam, and confirm. On macOS 12 to 14
   you can instead right-click **Kinseam.app > Open > Open**. You only do this once.
   - If macOS says the app **"is damaged"**, open **Terminal** and type
     `xattr -dr com.apple.quarantine /Applications/Kinseam.app`, then open Kinseam again.
3. When Kinseam asks to use the **microphone**, click **Allow**. Kinseam listens to the music to
   move the drawing. To change this later: **System Settings > Privacy & Security > Microphone**.

Kinseam keeps your songs, scenes, sets, logs and your own modules, shapes and textures in the
**Kinseam** folder in your home folder (**Finder > Go > Home**). A new version of the app
replaces Kinseam's own files there and leaves yours alone. To update, download the new `.dmg`
and drag Kinseam onto Applications again (choose **Replace**).

**Small updates** (a new `Kinseam.jar` or brushes, from an update zip): put the zip's `update`
folder into the **Kinseam** folder in your home folder, then choose **Help > Install update and
restart**. Kinseam closes, puts the new files in (keeping the old ones in `update/backups`) and
opens again. A newer `.dmg` always brings its own Kinseam.jar, so it replaces such an update.

**Bringing your work from Windows:** copy the `Songs`, `Scenes`, `Canvases` and `Sets` folders,
and any modules, shapes or textures you added yourself, from the Kinseam folder on the PC into
the Kinseam folder in your Mac's home folder (quit Kinseam first). To bring your MIDI mappings,
presets and Reactions too, save a Set on the PC (**Session > Save Set...**) and open it on the Mac.

## Into Resolume (Syphon)

1. In Kinseam, click the toolbar's **Syphon** button (or the Player's **Syphon** pad).
2. In Resolume, open the **Sources** panel > **Syphon** and drag **Kinseam** onto a clip.

Right-click **Syphon** (or the Player's **Syphon options...**) for the options: transparent
background, premultiplied alpha, fixed 1920x1080, frame rate, and **Flip vertically** if another
app shows Kinseam upside down.

## NDI

For other computers, or apps that take NDI: install the free **NDI Tools** from
[ndi.video](https://ndi.video), then tick **Also send NDI** in the Syphon options. Kinseam
appears as **"<computer name> (Kinseam)"**. NDI® is a registered trademark of Vizrt NDI AB.

## On the Mac, for now

- Pen tablets aren't supported yet. The mouse and trackpad draw. MIDI works as on Windows.
- The MCP server works, but the installer step that sets up Claude Desktop is Windows only.
  See [MCP.md](MCP.md) to set it up by hand.

## Something not working?

Choose **Help > Kinseam Self-Test...** (it also runs by itself the first time a new version
starts). It checks the graphics card, Syphon, NDI, the music input and MIDI. Click **Copy** and
paste the report in a message. The logs are `kinseam-log.txt` and `kinseam-err.txt` in the
Kinseam folder in your home folder.
