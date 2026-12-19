#!/bin/bash
# The installer's kinseam-close.ps1: finds and stops only the Java running from <folder>\runtime
# (Kinseam, or Claude Desktop's connection to it); another Java, and a look-alike runtime2 folder,
# are left alone. Needs PowerShell 7 (pwsh) and a JDK:  PWSH=<pwsh> JDK=<jdk folder> tools/tests/installer_close.sh
set -u
PS1="$(cd "$(dirname "$0")/../installer" && pwd)/kinseam-close.ps1"
T=$(mktemp -d); fails=0
need() { if [ "$1" = 0 ]; then echo "ok   $2"; else echo "FAIL $2"; fails=$((fails+1)); fi; }
cp -al "$JDK" "$T/inst/runtime" 2>/dev/null || { mkdir -p "$T/inst"; cp -al "$JDK" "$T/inst/runtime"; }
cp -al "$JDK" "$T/inst/runtime2"
printf 'public class Sleep { public static void main(String[] a) throws Exception { Thread.sleep(120000); } }\n' > "$T/Sleep.java"
"$JDK/bin/javac" -d "$T" "$T/Sleep.java" 2>/dev/null
"$T/inst/runtime/bin/java" -cp "$T" Sleep 2>/dev/null & K=$!
"$JDK/bin/java" -cp "$T" Sleep 2>/dev/null & O1=$!
"$T/inst/runtime2/bin/java" -cp "$T" Sleep 2>/dev/null & O2=$!
sleep 2
"$PWSH" -NoProfile -File "$PS1" -Dir "$T/inst" -Mode list > "$T/list.txt"; n=$?
need $([ $n = 1 ] && echo 0 || echo 1) "list finds the one Java running from the Kinseam folder ($n): $(cat "$T/list.txt")"
"$PWSH" -NoProfile -File "$PS1" -Dir "$T/inst/" -Mode close -WaitSeconds 2 >/dev/null; n=$?
need $n "close stops it (exit $n)"
sleep 0.5
need $(kill -0 $K 2>/dev/null && echo 1 || echo 0) "Kinseam's Java is gone"
need $(kill -0 $O1 2>/dev/null && echo 0 || echo 1) "another Java program keeps running"
need $(kill -0 $O2 2>/dev/null && echo 0 || echo 1) "a Java in a look-alike runtime2 folder keeps running"
"$PWSH" -NoProfile -File "$PS1" -Dir "$T/missing" -Mode close -WaitSeconds 1 >/dev/null; n=$?
need $n "a folder with nothing running is fine (exit $n)"
kill $K $O1 $O2 2>/dev/null; wait 2>/dev/null; rm -rf "$T"
[ $fails = 0 ] && echo "INSTALLER CLOSE OK" || echo "INSTALLER CLOSE FAILED $fails"
exit $fails
