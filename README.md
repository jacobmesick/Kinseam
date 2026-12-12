# Kinseam for the Mac: test build 2026.12.12.2

A test build of Kinseam for the Mac, before the official release. It needs macOS 12 (Monterey) or newer, and Java is included.

## 1. Download the right file

Check **Apple menu > About This Mac**:

| If it says | Download |
|---|---|
| **Chip: Apple M1, M2, M3 or M4** | [Kinseam-2026.12.12.2-mac-apple-silicon.dmg](https://github.com/jacobmesick/Kinseam/raw/claude/mac-test-build/Kinseam-2026.12.12.2-mac-apple-silicon.dmg) (71 MB) |
| **Processor: ... Intel ...** | [Kinseam-2026.12.12.2-mac-intel.dmg](https://github.com/jacobmesick/Kinseam/raw/claude/mac-test-build/Kinseam-2026.12.12.2-mac-intel.dmg) (57 MB) |

If a `.dmg` won't open, use the zip with the same app inside: [Apple silicon zip](https://github.com/jacobmesick/Kinseam/raw/claude/mac-test-build/Kinseam-2026.12.12.2-mac-apple-silicon.zip) or [Intel zip](https://github.com/jacobmesick/Kinseam/raw/claude/mac-test-build/Kinseam-2026.12.12.2-mac-intel.zip).

## 2. Install

1. Open the `.dmg`. In the window that opens, drag **Kinseam** onto **Applications**.
2. Open Kinseam from Applications. The first time, macOS says it can't check the app, because the app isn't signed by Apple.
   - Click **Done**.
   - Go to **System Settings > Privacy & Security**, scroll down, click **Open Anyway** next to Kinseam, and confirm.
   - On macOS 12 to 14 you can instead right-click **Kinseam.app > Open > Open**.
   - If macOS says the app **"is damaged"**, open **Terminal**, type
     `xattr -dr com.apple.quarantine /Applications/Kinseam.app`
     and open Kinseam again.
3. When Kinseam asks for the **microphone**, click **Allow**. Kinseam listens to the music.

## 3. Things to test

- **Syphon into Resolume:** click **Syphon** on Kinseam's toolbar, then in Resolume choose **Sources > Syphon > Kinseam**. Draw, and check that the picture appears the right way up. If it's upside down, right-click **Syphon** and tick **Flip vertically**.
- **Drawing with music:** pick brushes and play music. Choose the input in the **Audio** panel.
- **MIDI controller,** if you have one: right-click a control and choose **Learn MIDI**.
- **NDI,** optional: install the free NDI Tools from ndi.video, then right-click **Syphon** and tick **Also send NDI**.

## 4. Send a report

Choose **Help > Kinseam Self-Test...**, click **Copy**, and paste the report into a message, together with what worked and what didn't. The logs are `kinseam-log.txt` and `kinseam-err.txt` in the **Kinseam** folder in your home folder (**Finder > Go > Home**).

Not on the Mac yet: pen-tablet pressure (the mouse and trackpad draw) and Syphon *input*.

NDI® is a registered trademark of Vizrt NDI AB.
