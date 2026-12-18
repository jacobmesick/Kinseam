# Kinseam on the Mac (Syphon) + NDI output - design

Date: 2026-12-12. Status: approved in conversation, written up for planning.

## Why

Jacob's VJ friend wants to run Kinseam himself, on his own Mac, and feed its
picture into Resolume on that same Mac. On Windows that link is Spout; on the
Mac it is Syphon. He has no pen tablet: he draws with a mouse or trackpad and
plays recordings with the Player (phase 19). NDI is added "just in case":
a second, network-capable output on both Mac and Windows.

## Goals

1. A Mac download of Kinseam that he can open and play like the Windows
   version: same brushes, affects, Songs, Scenes, Sets, Player, MIDI, music input.
2. **Syphon out** on the Mac, named like the Spout sender ("Kinseam").
   On the Mac the existing Spout switch, Spout options, the Player's Spout pad,
   MIDI and the MCP `spout` tool drive Syphon. Labels say "Syphon" on the Mac.
3. **NDI out** on Mac and Windows: an "Also send NDI" switch in the output
   options, off by default, same name and same frames as Spout/Syphon.
4. Two Mac builds: **Apple Silicon** and **Intel**, each with its own Java 25
   runtime inside, so nothing else needs installing.
5. A **first-run self-test report** he can send back: Mac model and chip, macOS
   version, Java, whether OpenGL started (renderer name), whether Syphon and NDI
   started, and any errors.

## Non-goals (for now)

- Pen pressure on the Mac (no tablet; the old JPen Mac library predates
  Apple Silicon). Mouse/trackpad drawing must work; pressure is fixed at full.
- Syphon *input* (the Mac twin of AlcSpoutIn): later.
- Code signing / notarisation (needs a paid Apple Developer account): later.
- Claude MCP setup on the Mac: the code already knows the Mac config path;
  verified only after the app runs. Not a goal of this phase.
- Help > Install update on the Mac is kept working (see Layout) but is not
  a goal to polish; new versions normally come as a new download.

## Anti-goals (would make this a failure even if it "works")

- Anything that changes how the Windows version behaves, apart from gaining
  the NDI switch. The Windows installer, Spout and launcher stay as they are.
- A Mac build that silently draws nothing or shows a black Syphon feed with no
  explanation: every output failure must show a plain-English status, as Spout does.
- NDI costing CPU when it is off.

## Constraints

- Core compiles with `--release 8`; sources ISO-8859-1, ASCII only.
- Kinseam runs on JDK 25 (bundled). Java 22+ APIs may be used only in a
  separately compiled source folder, loaded by reflection, so the `--release 8`
  core still builds.
- Claude has no Mac. Mac native code is compiled on GitHub's macOS build
  machines (GitHub Actions); everything else is built and tested on Linux here.
  Runtime checks on a real Mac are done by the friend (or Jacob) using the
  self-test report.
- NDI SDK terms: the NDI runtime may be shipped inside an app if the app's
  licence carries the SDK EULA's requirements; otherwise the user is pointed at
  NDI's own download. Wherever attribution appears (About box, README, the
  release notes) it must say: "NDI(R) is a registered trademark of Vizrt NDI AB",
  with the NDI third-party licence file shipped next to any bundled NDI library.

## Approaches considered

- **A. Our own Syphon bridge (chosen).** A small Objective-C JNI library,
  `libsyphonbridge.dylib`, with the same four calls as `SpoutBridge`
  (create, send pixels, rename, release). It publishes the CPU frame Kinseam
  already prepares for Spout through Syphon's Metal server. Built universal
  (arm64 + x86_64) on GitHub Actions from the official Syphon framework source.
  Keeps every Spout control working unchanged.
- B. Processing's Syphon library (JSyphon). Rejected: tied to Processing's
  OpenGL/JOGL context, which Kinseam does not use; unclear upkeep.
- C. NDI only. Rejected as the main path: adds compression, a little lag and
  CPU on one machine; the friend asked for Syphon. Kept as the extra output.

Jacob chose A, plus NDI as a second output.

## Design

### 1. Output layer (core)

`AlcSpout` stays the one place frames are prepared (fps limit, HD, transparency,
premultiply). Its single native call `nativeSend(sender, px, w, h)` becomes a
fan-out to the active outputs:

- **Platform sender**: Spout on Windows (`SpoutBridge`, unchanged), Syphon on
  the Mac (`SyphonBridge`, new, same method shapes, loads
  `libsyphonbridge.dylib`). Chosen by `Alchemy.OS`. Linux keeps dry-run/none.
- **NDI sender** (new `AlcNdi`), only while "Also send NDI" is on.

The Spout switch keeps its preference key so existing Sets and MIDI maps work.
User-facing words come from one helper (`AlcSpout.outputName()` -> "Spout" or
"Syphon") used by the toolbar button tooltip, the Spout options window, the
Player's pad label, the menu and status text.

NDI can be on while the Spout/Syphon switch is off; the frame pump runs while
either is on. The NDI switch is saved in the same preferences node as the
other output options (`org/alchemy/spout`, key `ndi`). Like them, it does not
travel in Sets (output settings belong to the machine, not the show).

### 2. NDI through Java's foreign-function API

- New source folder `src-java22/` (compiled with `--release 22` into the same
  jar), class `org.alchemy.ndi.NdiFfm`: loads the NDI library and calls
  `NDIlib_initialize`, `NDIlib_send_create` (name "Kinseam", clock_video false),
  `NDIlib_send_send_video_v2` (BGRA/BGRX frame from the same int[] pixels,
  frame rate = Spout fps setting), `NDIlib_send_destroy`.
- Core class `AlcNdi` (Java 8 source) reaches it by reflection, so a missing
  class or library becomes a status message, never a crash.
- Library search order: `NDI_RUNTIME_DIR_V6`/`V5` env vars (Windows), the
  bundled copy in `lib/` if we ship one, the standard install locations
  (Windows NDI Runtime folder; `/usr/local/lib/libndi.dylib` and
  `/Library/NDI SDK for Apple/lib/macOS/libndi_advanced.dylib`-style paths on
  the Mac; `libndi.so.6/.5` on Linux). If none: status "NDI is not installed:
  get the free NDI Tools from ndi.video" and the switch turns itself off.
- Bundling the library: decided during the build after reading the SDK
  licence file. Default if in doubt: do not bundle; point to NDI Tools.
- Tested on Linux here with the Linux NDI library: a receiver script finds the
  "Kinseam" source and checks a received frame's size and colours against
  what Kinseam drew.

### 3. Syphon bridge (native, Mac)

- `native/syphonbridge/`: `syphonbridge.m` + `build.sh` (like
  `native/spoutbridge`). Builds Syphon.framework from the official Syphon
  source (BSD), links it statically or embeds it next to the dylib, compiles a
  universal `lib/libsyphonbridge.dylib`.
- JNI calls: `create(name)` -> SyphonMetalServer on the system default Metal
  device; `send(handle, int[] argb, w, h)` -> copy into a reusable
  BGRA8 MTLTexture (`replaceRegion`), `publishFrameTexture`; `rename`;
  `release`. Errors come back as a status string, as Spout's do.
- `.github/workflows/mac.yml` on a macOS runner builds the dylib and uploads it
  as a workflow artifact. The built dylib is committed to `lib/` like
  `spoutbridge.dll`, so the Mac app can be assembled on Linux.
- Risk: pushing a workflow file may be refused for this GitHub connection. If
  so, Jacob adds the workflow file through the GitHub website (copy/paste),
  or the friend runs `native/syphonbridge/build.sh` once with Xcode's
  command-line tools. The plan's first task proves which route works.

### 4. Graphics card drawing on the Mac

GLFW cannot create its hidden window from Kinseam's GPU thread on the Mac
(Cocoa wants the process's main thread, which AWT owns). On the Mac,
`AlcGpu.Engine` instead creates a windowless OpenGL **3.2 core** context with
CGL (LWJGL's `org.lwjgl.opengl.CGL`: choose pixel format with the core
profile, create context, make current on the GPU thread). Everything after
`GL.createCapabilities()` is unchanged (Kinseam already renders into its own
framebuffers). Shaders are `#version 330 core`, which macOS's 4.1 core
profile accepts. LWJGL's macOS and macOS-arm64 natives jars are added to the
build. If the context fails, the existing processor fallback takes over and
the status/self-test says why.

### 5. Mac app compatibility fixes (core)

- Look and feel: skip Quaqua on the Mac (its native library predates current
  macOS); use the system Aqua look with the screen menu bar.
- `AlcNative` (old Mac menu-bar hider): load lazily and guard with
  try/catch; on failure fullscreen still works, the menu bar just stays.
- JPen: if its native library fails to load, drawing continues with mouse
  input at full pressure; no error dialog.
- Any other hard crash on the Mac found by the self-test is fixed in this phase.

### 6. App layout and launcher (built on Linux)

- `tools/mac/build-mac-app.sh <arch>` assembles `Kinseam.app`:
  `Contents/Info.plist` (name, icon `kinseam.icns`, version,
  `NSMicrophoneUsageDescription` so music input can ask for the microphone),
  `Contents/MacOS/Kinseam` (shell launcher), `Contents/runtime/` (Temurin 25
  JRE for that arch, from Adoptium's GitHub releases), `Contents/Resources/`
  (Kinseam.jar, modules, shapes, textures, lib with the dylib).
- Kinseam keeps its data next to where it runs (Songs, Scenes, Sets, update,
  logs). So the launcher works in a writable folder `~/Kinseam`, like the
  Windows default `C:\Users\<you>\Kinseam`: on each launch it copies the
  bundle's jar and shipped modules there when the bundle is newer (user-added
  modules, shapes and textures are kept), then runs
  `java --enable-native-access=ALL-UNNAMED -Djava.library.path=<bundle lib>
  -jar Kinseam.jar` from `~/Kinseam`, sending output to
  `kinseam-log.txt` / `kinseam-err.txt` as on Windows.
- Shipped as `Kinseam-<version>-mac-apple-silicon.zip` and
  `Kinseam-<version>-mac-intel.zip` (zip keeps the app bundle intact and can be
  made on Linux). Unsigned: first open by right-click > Open, or the one-line
  Terminal command in the instructions.

### 7. Self-test report

On the first start of a new version on the Mac (and via Help > Kinseam
Self-Test on every platform), Kinseam writes `~/Kinseam/kinseam-selftest.txt`
and shows it with a "Copy" button: hardware model (`sysctl hw.model`), chip
(`machdep.cpu.brand_string`), macOS version, Java version and arch, GPU result,
Syphon start result (creates and releases a test server), NDI result, the
last errors from `kinseam-err.txt`. MCP gets the same text through the
existing `status`/`logs` tools.

### 8. Docs and release

INSTALL.md gains a Mac section (which download, how to open the first time,
where `~/Kinseam` is, how to add Kinseam in Resolume as a Syphon source,
how to send the self-test). README, MCP.md (spout tool says "Spout or Syphon";
NDI field), PROJECT-NOTES and the roadmap get updated. The NDI trademark line
goes in Help > About and the README.

## How it is tested

- Linux here: core builds; Windows behaviour unchanged (existing checks plus a
  Spout dry run); NDI send/receive round trip with the Linux NDI library;
  the output fan-out with both outputs on/off; the Mac code paths that can run
  headless (launcher script logic, self-test text, layout of the zip, Info.plist
  validity with `plistutil` or Python's plistlib).
- GitHub macOS machine: compile the Syphon bridge; a small Objective-C or Java
  test publishes one frame and a Syphon client in the same test reads it back
  (checks colour of one pixel). If a GitHub macOS machine can also run the
  assembled app headless far enough to start the GPU context and Syphon server,
  do it there.
- Friend's Mac: open the app, draw, add Kinseam as a Syphon source in Resolume,
  send the self-test report.

## Left to the builder

Exact class and method names beyond those above, the layout of the NDI
switch inside the options window, how the launcher decides "newer" (a version
stamp file is fine), the icon conversion to .icns, and the receiver script.
