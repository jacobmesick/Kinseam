#!/bin/bash
# In-app updates from a release feed, end to end. A local web server stands in for GitHub: it serves
# a latest-release JSON, an update zip (a Kinseam.jar stamped 2099.1.1 and a module file) and that
# zip's .sha256. Kinseam starts with -Dkinseam.updateFeed pointing at it and the test switch
# -Dkinseam.testAutoUpdate (no one to click "Download and restart"): it downloads, checks, unpacks
# into update/, quits and comes back on the new jar. A second run with a wrong checksum must leave
# everything alone.
# Run from the repo root after ./build.sh:
#   KINSEAM_DIR=<a working Kinseam folder to copy> WORK=<scratch dir> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/update_feed.sh
set -u
fails=0
need() { if [ "$1" = 0 ]; then echo "ok   $2"; else echo "FAIL $2"; fails=$((fails + 1)); fi; }
pkill -f -- "-Dkinseam.feedRun=true"; sleep 1
rm -rf "$WORK"; mkdir -p "$WORK/k" "$WORK/srv" "$WORK/z/modules" "$WORK/v/org/alchemy/data"
K="$WORK/k"
cp -r "$KINSEAM_DIR/lib" "$KINSEAM_DIR/modules" "$K/"
cp dist/Kinseam.jar "$K/Kinseam.jar"
ver() { unzip -p "$1" org/alchemy/data/version.txt; }
old=$(ver "$K/Kinseam.jar")
# the release: Kinseam.jar stamped 2099.1.1, a module file
printf '2099.1.1' > "$WORK/v/org/alchemy/data/version.txt"
cp dist/Kinseam.jar "$WORK/z/Kinseam.jar"
(cd "$WORK/v" && jar uf "$WORK/z/Kinseam.jar" org/alchemy/data/version.txt)
echo "feed test" > "$WORK/z/modules/zz-feed-test.txt"
tools/release/make-update-zip.sh "$WORK/z" 2099.1.1 "$WORK/srv" >/dev/null
PORT=$((20000 + RANDOM % 20000))
good=$(cat "$WORK/srv/Kinseam-update-2099.1.1.zip.sha256")
[ "$(unzip -Z1 "$WORK/srv/Kinseam-update-2099.1.1.zip" | grep -vcE '^(Kinseam.jar|modules/.*)$')" = 0 ]; need $? "the release tool's zip holds only Kinseam.jar and modules/"
feed() {  # $1: the .sha256 file's text
  printf '%s\n' "$1" > "$WORK/srv/Kinseam-update-2099.1.1.zip.sha256"
  cat > "$WORK/srv/latest.json" <<EOF
{"tag_name": "v2099.1.1", "name": "Kinseam 2099.1.1", "html_url": "http://127.0.0.1:$PORT/page",
 "body": "Feed test release", "assets": [
 {"name": "Kinseam-update-2099.1.1.zip", "browser_download_url": "http://127.0.0.1:$PORT/Kinseam-update-2099.1.1.zip"},
 {"name": "Kinseam-update-2099.1.1.zip.sha256", "browser_download_url": "http://127.0.0.1:$PORT/Kinseam-update-2099.1.1.zip.sha256"}]}
EOF
}
(cd "$WORK/srv" && nohup "$PY" -m http.server $PORT --bind 127.0.0.1 > "$WORK/srv.log" 2>&1 &)
sleep 1
start() {
  (cd "$K" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
     -Dkinseam.feedRun=true -Dkinseam.updateFeed="http://127.0.0.1:$PORT/latest.json" -Dkinseam.testAutoUpdate=true \
     -jar Kinseam.jar > run.log 2>&1 &)
}
alive() { KINSEAM_DIR="$K" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1; }

# 1. a wrong checksum: nothing changes, Kinseam keeps running
feed "0000000000000000000000000000000000000000000000000000000000000000  Kinseam-update-2099.1.1.zip"
start
for i in $(seq 40); do alive && break; sleep 1; done
sleep 8
[ "$(ver "$K/Kinseam.jar")" = "$old" ]; need $? "a wrong checksum: the installed jar is untouched"
[ ! -f "$K/update/Kinseam.jar" ] && [ ! -f "$K/modules/zz-feed-test.txt" ]; need $? "and nothing was unpacked"
alive; need $? "and Kinseam is still running"
grep -q "Kinseam-update-2099.1.1.zip" "$WORK/srv.log"; need $? "it did ask for the update zip"
pkill -f -- "-Dkinseam.feedRun=true"; sleep 2

# 2. the right checksum: download, install, restart on the new jar
feed "$good"
start
up=0
for i in $(seq 60); do
  if [ "$(ver "$K/Kinseam.jar" 2>/dev/null)" = "2099.1.1" ] && alive; then up=1; break; fi
  sleep 2
done
[ $up = 1 ]; need $? "Kinseam downloaded the release and came back on the new Kinseam.jar"
[ -f "$K/modules/zz-feed-test.txt" ]; need $? "the module file went into modules/"
b=$(find "$K/update/backups" -name Kinseam.jar 2>/dev/null | head -1)
[ -n "$b" ] && [ "$(ver "$b")" = "$old" ]; need $? "the old jar is kept in update/backups"
[ -z "$(find "$K/update" -name '*.zip.part' -o -path '*/downloads/*.zip' 2>/dev/null)" ]; need $? "the download is tidied away"
n=$(pgrep -f -- "-Dkinseam.feedRun=true" | wc -l)
[ "$n" = 1 ]; need $? "exactly one Kinseam is running ($n)"
pgrep -af -- "-Dkinseam.feedRun=true" | grep -q -- "testAutoUpdate"; [ $? != 0 ]; need $? "the test switch is not passed on"
sleep 6
[ "$(pgrep -f -- "-Dkinseam.feedRun=true" | wc -l)" = 1 ] && alive; need $? "the same version again is not offered (no restart loop)"
pkill -f -- "-Dkinseam.feedRun=true"
pkill -f -- "http.server $PORT"
if [ $fails = 0 ]; then echo "FEED UPDATE TESTS OK"; else echo "FEED UPDATE TESTS FAILED"; fi
exit $fails
