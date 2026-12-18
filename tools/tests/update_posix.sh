#!/bin/bash
# Help > Install update and restart on the Mac and Linux, end to end: a Kinseam folder with a
# newer Kinseam.jar (and a module file) waiting in update/; Kinseam starts, installs it (the
# test switch -Dkinseam.testAutoInstall skips the question), quits, the script copies the files
# in and starts Kinseam again with the same options.
# Run from the repo root after ./build.sh:
#   KINSEAM_DIR=<a working Kinseam folder to copy> WORK=<scratch dir> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/update_posix.sh
set -u
fails=0
need() { if [ "$1" = 0 ]; then echo "ok   $2"; else echo "FAIL $2"; fails=$((fails + 1)); fi; }
pkill -f -- "-Dkinseam.updateRun=true"; sleep 1
rm -rf "$WORK"; mkdir -p "$WORK/k/update/modules"
K="$WORK/k"
cp -r "$KINSEAM_DIR/lib" "$KINSEAM_DIR/modules" "$K/"
cp dist/Kinseam.jar "$K/Kinseam.jar"
# the "new version": the same build stamped 2099.1.1
mkdir -p "$WORK/v/org/alchemy/data"; printf '2099.1.1' > "$WORK/v/org/alchemy/data/version.txt"
cp dist/Kinseam.jar "$K/update/Kinseam.jar"
(cd "$WORK/v" && jar uf "$K/update/Kinseam.jar" org/alchemy/data/version.txt)
echo "update test" > "$K/update/modules/zz-update-test.txt"
ver() { unzip -p "$1" org/alchemy/data/version.txt; }
[ "$(ver "$K/Kinseam.jar")" != "2099.1.1" ]; need $? "the installed jar is the old one to start with"
(cd "$K" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dkinseam.updateRun=true -Dkinseam.testAutoInstall=true -jar Kinseam.jar > first-run.log 2>&1 &)
# Kinseam quits by itself and comes back on the new jar
up=0
for i in $(seq 60); do
  if [ "$(ver "$K/Kinseam.jar" 2>/dev/null)" = "2099.1.1" ] && \
     KINSEAM_DIR="$K" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1; then
    up=1; break
  fi
  sleep 2
done
[ $up = 1 ]; need $? "Kinseam came back with the new Kinseam.jar"
grep -q "updated Kinseam.jar" "$K/update/install-log.txt" 2>/dev/null; need $? "the log says Kinseam.jar was updated"
[ -f "$K/modules/zz-update-test.txt" ]; need $? "the module file went into modules/"
b=$(find "$K/update/backups" -name Kinseam.jar 2>/dev/null | head -1)
[ -n "$b" ] && [ "$(ver "$b")" != "2099.1.1" ]; need $? "the old jar is kept in update/backups"
n=$(pgrep -f -- "-Dkinseam.updateRun=true" | wc -l)
[ "$n" = 1 ]; need $? "exactly one Kinseam is running ($n)"
pgrep -af -- "-Dkinseam.updateRun=true" | grep -q -- "-Dkinseam.mcp=true"; need $? "it kept its Java options"
pgrep -af -- "-Dkinseam.updateRun=true" | grep -q -- "testAutoInstall"; [ $? != 0 ]; need $? "but not the test switch"
pkill -f -- "-Dkinseam.updateRun=true"
if [ $fails = 0 ]; then echo "UPDATE TESTS OK"; else echo "UPDATE TESTS FAILED"; fi
exit $fails
