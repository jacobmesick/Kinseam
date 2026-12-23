# Making a Kinseam release

Each installer gets one GitHub release. Kinseam's **Help > Check for updates** reads the latest
release, so a release must carry the update zip and its checksum, named after the version.

1. Build the installer (version `V`, e.g. `2026.12.21.32`) and the update zip from the same files:
   `tools/release/make-update-zip.sh <the installer's Kinseam folder> V dist`
   gives `dist/Kinseam-update-V.zip` and `dist/Kinseam-update-V.zip.sha256`.
2. Write the notes (`notes-V.md`): what's new, in a few lines. Kinseam shows this text in its
   update window, so keep it plain. To write it in PowerShell, save it without a byte order mark
   (Kinseam drops one anyway, but GitHub keeps it):

       [IO.File]::WriteAllText("$PWD\notes-V.md", @'
       ...the notes...
       '@)
3. Put the three files and the notes in one folder on Tron (`C:\Users\jacob\Kinseam-release`) and
   run there, in a terminal where `gh auth status` says you're logged in:

       gh release create vV --repo jacobmesick/Kinseam --target master --title "Kinseam V" --notes-file notes-V.md Kinseam-Setup-V-exe.zip Kinseam-update-V.zip Kinseam-update-V.zip.sha256

4. Check: in an older Kinseam, **Help > Check for updates...** offers V.

The names matter: the updater looks for `Kinseam-update-<tag without v>.zip` and the same name with
`.sha256`. A release without them is shown as "needs the full installer".
