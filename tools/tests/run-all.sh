#!/bin/bash
# Kinseam's full suite: builds Kinseam and every module, runs every unit check (found by name, so
# none is left out), then the live tests in order. Prints PASS/FAIL per step and, at the end,
# "FINAL CHECKS OK" or "FINAL CHECKS FAILED" (exit 0 or 1).
#
# Run from the repo root on Linux, with an X display (Xvfb is fine):
#   KINSEAM_DIR=<a working Kinseam folder> JDK=<JDK 22+ folder> DISPLAY=:99 tools/tests/run-all.sh
# Optional:
#   PY=<python 3>          (default python3)
#   FFMPEG=<ffmpeg>        render / replay tests (they look for ffmpeg on the PATH without it)
#   NDI_LIB=<libndi.so> NDI_PY=<python with cyndilib>   the NDI test (skipped without them)
#   PWSH=<pwsh 7>          the installer's close-Kinseam script test (skipped without it)
#   ONLY="brushlist keep"  run just these live tests (after the build and the unit checks)
#   NO_CHECKS=1            skip the unit checks
#   NO_BUILD=1             use dist/ and the folder's modules as they are: for a second lane of live tests, in a
#                          KINSEAM_DIR, HOME and DISPLAY of its own, beside another. Tests that measure speed go alone
#   JOBS=3                 unit checks at a time (default 1)
#
# Each live test starts its own Kinseam from KINSEAM_DIR. After every test, any Kinseam still
# running from KINSEAM_DIR is stopped (a Kinseam running from anywhere else is never touched), so
# one test can't leave an instance behind that breaks the next.
set -u
cd "$(dirname "$0")/../.."
: "${KINSEAM_DIR:?set KINSEAM_DIR to a working Kinseam folder}" "${JDK:?set JDK to a JDK 22+ folder}"
KINSEAM_DIR=$(cd "$KINSEAM_DIR" && pwd -P)
export KINSEAM_DIR JAVA="$JDK/bin/java" PY="${PY:-python3}" PATH="$JDK/bin:$PATH"
[ -n "${FFMPEG:-}" ] && export FFMPEG
OUT=$(mktemp -d); trap 'rm -rf "$OUT"' EXIT
fail=0
step() { echo "== $1"; shift; if "$@"; then echo "PASS"; else echo "FAIL"; fail=1; fi; }
skip() { echo "== $1"; echo "SKIP ($2)"; }

# ------------------------------------------------------------------ tidy up between tests

# stop every Kinseam whose working folder is KINSEAM_DIR (how the live tests start it)
stop_kinseam() {
    local p
    for p in $(pgrep -f "Kinseam.jar"); do
        [ "$(readlink "/proc/$p/cwd" 2>/dev/null)" = "$KINSEAM_DIR" ] && kill "$p" 2>/dev/null
    done
    sleep 1
    for p in $(pgrep -f "Kinseam.jar"); do
        [ "$(readlink "/proc/$p/cwd" 2>/dev/null)" = "$KINSEAM_DIR" ] && kill -9 "$p" 2>/dev/null
    done
    rm -f "$KINSEAM_DIR/mcp/port.txt"
}

# what earlier runs leave behind that later runs trip on: test brushes, a closed brush-list folder,
# the colour a test picked
reset_state() {
    stop_kinseam
    # a canvas (or puppet) an earlier run was stopped with would be under every test
    [ -f "$KINSEAM_DIR/canvas-last.kcanvas" ] && mv -f "$KINSEAM_DIR/canvas-last.kcanvas" "$KINSEAM_DIR/canvas-before-tests.kcanvas"
    local b
    for b in Pick Verify Speed Keep Hush Breathe Age Ghost Wear Dbg Grow Cells Contours Emit Path Copies List; do
        rm -f "$KINSEAM_DIR/Brushes/$b"*.brush
    done
    local P="$HOME/.java/.userPrefs/org/alchemy/core"
    [ -f "$P/prefs.xml" ] && sed -i 's/<entry key="Color" value="[^"]*"\/>/<entry key="Color" value="-1"\/>/' "$P/prefs.xml"
    [ -f "$P/brushlist/prefs.xml" ] && sed -i 's/<entry key="brushListShut" value="[^"]*"\/>/<entry key="brushListShut" value=""\/>/' "$P/brushlist/prefs.xml"
    return 0
}

live() {   # $1: test name, then extra environment (NAME=value ...)
    local t=$1; shift
    step "$t" env "$@" tools/tests/$t.sh
    stop_kinseam
}

# ------------------------------------------------------------------ build

reset_state
if [ -z "${NO_BUILD:-}" ]; then
step build ./build.sh
step modules bash -c 'for d in modules-2.0/*/; do [ -f "$d/plugin.xml" ] || continue; ./build-module.sh "$d" "$KINSEAM_DIR/modules" > /dev/null || { echo "module $d failed"; exit 1; }; done'
fi

# ------------------------------------------------------------------ unit checks

# one check: compile it (with its module's sources, for a brush's maths) and run it
check() {   # $1: the check's .java file
    local f=$1 c pkg d src=() run
    c=$(basename "$f" .java)
    pkg=$(sed -n 's/^package \([a-z.]*\);.*/\1/p' "$f" | head -1)
    d="$OUT/$c"; mkdir -p "$d"
    if [ "$pkg" = org.alchemy.create ]; then
        local cls=${c%Check} m
        m=$(ls modules-2.0/*/src/org/alchemy/create/"$cls".java 2>/dev/null | head -1)
        [ -n "$m" ] && src=($(dirname "$m")/*.java)
    fi
    # a core check that draws with a real brush says so on its first line: // needs module: brushLab
    local needs=$(sed -n '1s/^\/\/ needs module: *//p' "$f")
    [ -n "$needs" ] && src=($(find "modules-2.0/$needs/src" -name '*.java'))
    if ! javac -nowarn -sourcepath tools/tests -cp dist/Kinseam.jar -d "$d" "${src[@]}" "$f" > "$d.log" 2>&1; then
        echo "FAIL compile $c"; tail -5 "$d.log"; return 1
    fi
    run="$d.run"; mkdir -p "$run"
    if [[ $c == Update* ]]; then   # the updater checks make folders where they run
        (cd "$run" && timeout 300 java -cp "$d:$OLDPWD/dist/Kinseam.jar" "$pkg.$c") >> "$d.log" 2>&1
    else
        timeout 300 java -cp "$d:dist/Kinseam.jar" "$pkg.$c" >> "$d.log" 2>&1
    fi
    if [ $? = 0 ]; then echo "ok   $c"; else echo "FAIL $c"; grep -v "Picked up" "$d.log" | tail -8; return 1; fi
}

if [ -z "${NO_CHECKS:-}" ]; then
    echo "== unit checks"
    bad=0
    for f in $(find tools/tests/org -name '*Check.java' | sort); do
        while [ "$(jobs -rp | wc -l)" -ge "${JOBS:-1}" ]; do wait -n; done
        { check "$f" || touch "$OUT/bad"; } &
    done
    wait; [ -e "$OUT/bad" ] && bad=1
    [ $bad = 0 ] && echo "PASS" || { echo "FAIL"; fail=1; }
fi

# ------------------------------------------------------------------ live tests

# In this order (some leave a canvas or settings the next expects to replace, not to share).
ORDER="erode still react_late motion motion_controls update_posix update_feed output ndi mac_fallback selftest
mac_launcher launch_flags render outline vine shapes brushlab labedit nodes lab_speed keep hush_lab breathe_lab
age_lab ghost_lab wear_lab grow_lab cells_lab contours_lab emit_lab path_lab copies_lab fillwide areafill
shapetex tessellation topography clips living puppet brushlist sidebay dockrestart pressurestart dashboard strokelength drawrate
layerbulb brushpictures nibdots replay layerorder labcolours pinsvariations palette_right puck blend shade
fxcost steady windowleak flow pulse ripple mirror drift flag palette_pick uiwords stagelock docking history feedback menus showlog penlift cleanfeed showlist installer_close"

# every live test is in ORDER: a new one fails the suite until it is added
missing=""
for f in tools/tests/*.sh; do
    t=$(basename "$f" .sh)
    case " run-all " in *" $t "*) continue ;; esac
    echo " $ORDER " | tr '\n' ' ' | grep -q " $t " || missing="$missing $t"
done
if [ -n "$missing" ]; then echo "== suite list"; echo "FAIL: live tests not in run-all.sh's ORDER:$missing"; fail=1; fi

for t in $ORDER; do
    if [ -n "${ONLY:-}" ] && ! echo " $ONLY " | grep -q " $t "; then
        continue
    fi
    case $t in
        update_posix|update_feed|mac_launcher)
            w=$(mktemp -d); live $t WORK="$w"; rm -rf "$w" ;;
        ndi)
            if [ -n "${NDI_LIB:-}" ] && [ -n "${NDI_PY:-}" ]; then live ndi NDI_LIB="$NDI_LIB" NDI_PY="$NDI_PY"
            else skip ndi "set NDI_LIB and NDI_PY"; fi ;;
        selftest)
            live selftest ${NDI_LIB:+NDI_LIB="$NDI_LIB"} ;;
        output)
            step output sh tools/tests/output.sh ;;
        blend|shade)
            live $t; live $t GPU=1 ;;
        installer_close)
            if [ -n "${PWSH:-}" ]; then live installer_close PWSH="$PWSH" JDK="$JDK"
            else skip installer_close "set PWSH to PowerShell 7"; fi ;;
        *)
            live $t ;;
    esac
done

step web_demo node tools/tests/web_demo.js
step mac_syphon_lib bash -c 'strings lib/libsyphonbridge.dylib | grep -q SyphonBridge_rxReceive'
# Java sources are ISO-8859-1 and Kinseam's stay ASCII; these three came from the original Alchemy as they are
OLD_LATIN1="src/org/alchemy/core/AlcColorSelector.java src/org/alchemy/core/OSXAdapter.java src/org/alchemy/create/SplatterShapes.java"
step ascii bash -c 'bad=$(git ls-files "*.java" | grep -vxF -f <(tr " " "\n" <<< "'"$OLD_LATIN1"'") | xargs env LC_ALL=C grep -lP "[^\x00-\x7F]"); [ -z "$bad" ] || { echo "not ASCII: $bad"; exit 1; }'

stop_kinseam
[ $fail = 0 ] && echo "FINAL CHECKS OK" || echo "FINAL CHECKS FAILED"
[ $fail = 0 ]
