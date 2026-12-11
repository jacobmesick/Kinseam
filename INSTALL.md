# Installing Kinseam on Windows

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

- **Small updates:** in Kinseam, choose **Help > Install update and restart**. This installs the
  files placed in Kinseam's `update` folder.
- **New full version:** run the newer installer and install into the same folder. Your canvases,
  songs, recordings and settings are kept.

## Uninstalling

Open **Settings > Apps > Installed apps**, find **Kinseam** and choose **Uninstall**. You can also
run `Uninstall Kinseam.exe` in the Kinseam folder.

The uninstaller removes the program. It keeps your `Canvases`, `Songs` and other files you made,
so delete the folder yourself if you no longer want them.

## Using Kinseam with other apps (optional)

- **Spout (Resolume, TouchDesigner, OBS):** click the toolbar's **Spout** button. Kinseam
  appears as the Spout source **"Kinseam"**. Spout support is built in, so nothing else needs
  installing.
- **Pen tablet:** pressure works through your tablet driver (Wacom, XP-Pen, Huion and others).
  Install the tablet maker's driver, and in its settings turn on Windows Ink or WinTab.
- **MIDI controllers:** plug in the controller before starting Kinseam. Right-click a
  control and choose **Learn MIDI** to map it.
- **Music input:** in the **Audio** panel on the left, choose the input that carries the music,
  such as a line-in, loopback or Voicemeeter bus.

## Troubleshooting

- **Kinseam doesn't open:** run `Start Kinseam.bat` in the Kinseam folder. If it still fails,
  look at `kinseam-err.txt` in the same folder.
- **Graphics are slow or glitchy:** update your graphics driver from NVIDIA, AMD or Intel.
- **Resolume doesn't see the Spout source:** make sure Kinseam's **Spout** button is on. Then pick
  **Kinseam** from Resolume's Sources list. If it's missing, restart Resolume.
