# In-app Updater Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Help > Check for updates downloads the latest GitHub release's update zip, verifies it and installs and restarts.
**Spec:** `docs/superpowers/specs/2026-12-23-in-app-updater-design.md`

## Global Constraints
- Java ASCII only. Feed and download over https only; tests override the feed with -Dkinseam.updateFeed (its host is then allowed).
- No merge without the user's OK.

## Review Focus
1. A bad zip entry ("../x", "/etc/x", "C:\x") is never written: test in UpdateFeedCheck.
2. A checksum mismatch or a cut-off download leaves update/ and the install untouched: test.
3. No network / GitHub down / rate limited: a plain message from the menu, silence at start-up: test with a dead feed URL.
4. A dev build (2026.12.23-abc123) or the same version: "up to date", never offered an older one: test.
5. Stale files from an earlier unpacked update are cleared before a new one is unpacked: test.

### Task 1: AlcUpdateFeed (core logic, no Swing)
- Create src/org/alchemy/core/AlcUpdateFeed.java, tools/tests/org/alchemy/core/UpdateFeedCheck.java.
- `static int compare(String a, String b)`; `static String current()`; `static Release parse(String json)` (tag, version,
  notes, page, updateUrl, shaUrl); `static boolean newer(Release r, String current)`; `static String sha256(File)`;
  `static List<String> unpack(File zip, File dir)` (only allowed paths; throws on a bad entry before writing anything;
  clears dir's Kinseam.jar, modules/, lib/ first); `static File fetch(String url, File to, String sha, Progress p)`.

### Task 2: Menu, start-up check, end to end
- AlcUpdater gains `offer(boolean auto)` used after unpacking; AlcMenuBar: "Check for updates...", "Check for updates at start-up".
- Alchemy start-up: `AlcUpdateFeed.checkAtStartup()`.
- tools/tests/update_feed.sh: a local http server with latest.json + update zip (+ sha) of a jar stamped 2099.1.1;
  Kinseam started with -Dkinseam.updateFeed and -Dkinseam.testAutoInstall comes back on the new jar; a bad sha leaves it alone.

### Task 3: Release tooling and docs
- Release build makes dist/Kinseam-update-<ver>.zip and .sha256; tools/release/notes template; MANUAL (Updating Kinseam), PROJECT-NOTES.

### Task 4: Suite, installer .32, release on GitHub (user runs gh on Tron), ask before merging.
