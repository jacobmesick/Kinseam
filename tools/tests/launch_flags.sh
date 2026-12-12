#!/bin/bash
# Every way Kinseam starts uses the low-pause collector (ZGC) with a soft memory cap.
# Measured 2026-12-12: same frame rate as G1, longest pause 0.15 ms instead of 27 ms (docs/PROJECT-NOTES.md).
# Only where Kinseam's own Java 25 runs: a fallback to an unknown system Java keeps the default collector.
# Run from the repo root: tools/tests/launch_flags.sh
ok=1
need() { if grep -q -- "$2" "$1"; then echo "ok   $1 has $2"; else echo "FAIL $1 lacks $2"; ok=0; fi; }
for f in tools/installer/kinseam.nsi "tools/installer/Start Kinseam.bat" tools/mac/launcher.sh \
         src/org/alchemy/mcp/KinseamMcp.java; do
  need "$f" "-XX:+UseZGC"
  need "$f" "-XX:SoftMaxHeapSize=768m"
done
[ $ok = 1 ] && echo "LAUNCH FLAGS OK" || { echo "LAUNCH FLAGS FAILED"; exit 1; }
