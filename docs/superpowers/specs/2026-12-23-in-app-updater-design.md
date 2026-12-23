# In-app updates from GitHub Releases

Approved in chat 2026-12-23 ("yes that sounds right, build the in-app updater and lets do that from now on").

## Intent
Click Help > Check for updates in Kinseam, see what's new, click once: it downloads the new version from the
project's GitHub Releases and installs and restarts (the existing Help > Install update and restart).

## Decisions
- Feed: https://api.github.com/repos/jacobmesick/Kinseam/releases/latest (public repo, no login). Tags vYYYY.MM.DD.N.
- Each release carries: the installer zip (new users), Kinseam-update-<ver>.zip (Kinseam.jar, modules/, lib/:
  what Kinseam itself is made of) and Kinseam-update-<ver>.zip.sha256.
- Help > Check for updates...: newer than the running version (version.txt, numeric parts) -> notes (release body)
  -> "Download and restart" -> download with progress, verify SHA-256 (mismatch: refused, nothing touched), unpack
  only Kinseam.jar, modules/**, lib/** (no "..", no absolute paths) into update/, then the existing install flow.
- At start-up (setting "Check for updates at start-up", on): at most once a day, in the background; a newer
  release shows a toast "Kinseam X is ready: Help > Check for updates" once per version. No dialog mid-set.
- No update zip in the release: "This one needs the full installer" with the release page.
- Downloads only over HTTPS from github.com (redirects to GitHub's download hosts followed).
- The Java runtime is never updated this way.
- Releasing: the release build makes the update zip and checksum; the user runs one `gh release create` on Tron.

## Approaches
A. GitHub Releases + small update zip + checksum (picked). B. Download the full installer and run it silently
(68 MB, needs the installer to close Kinseam and admin rights questions). C. A self-hosted feed (needs hosting).

## Left to the builder
Class names, dialog wording, test layout.
