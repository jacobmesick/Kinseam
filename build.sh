#!/bin/bash
# Builds Kinseam (core only) into dist/Kinseam.jar - a single runnable jar
# that bundles the libraries Alchemy needs on Windows. Modules are built separately.
set -e
cd "$(dirname "$0")"
OUT=build
rm -rf "$OUT" && mkdir -p "$OUT/classes" "$OUT/fat" dist

LIBS="lib/foxtrot.jar lib/jpf/jpf.jar lib/jpf/commons-logging.jar lib/PDFRenderer.jar lib/itext.jar
      lib/mime-util.jar lib/jpen/jpen-2.jar lib/miglayout.jar lib/beads.jar
      lib/batik/batik-awt-util.jar lib/batik/batik-dom.jar lib/batik/batik-ext.jar
      lib/batik/batik-svggen.jar lib/batik/batik-util.jar lib/batik/batik-xml.jar lib/batik/xml-apis.jar"
# Kinseam GPU renderer: LWJGL (OpenGL + GLFW) with Windows and Linux natives, bundled in the jar
LWJGL=$(ls lib/lwjgl/*.jar 2>/dev/null | tr '\n' ' ')
CP=$(for j in $LIBS $LWJGL lib/quaqua/quaqua.jar; do [ -f "$j" ] && printf '%s:' "$j"; done)

# 1. Compile the core (modules live in their own zips)
if ! javac --release 8 -nowarn -encoding ISO-8859-1 -cp "$CP" -d "$OUT/classes" \
    $(find src/org/alchemy/core src/org/alchemy/spout src/org/alchemy/mcp -name '*.java') > "$OUT/javac.log" 2>&1; then
    grep -v 'Picked up' "$OUT/javac.log"; echo "BUILD FAILED"; exit 1
fi

# 1b. NDI output: Java 22+ code (foreign-function API), compiled on its own so the core stays Java 8
if ! javac --release 22 -nowarn -encoding ISO-8859-1 -cp "$OUT/classes" -d "$OUT/classes" \
    $(find src-java22 -name '*.java') > "$OUT/javac22.log" 2>&1; then
    grep -v 'Picked up' "$OUT/javac22.log"; echo "BUILD FAILED (src-java22 needs a JDK 22 or newer)"; exit 1
fi

# 2. Resources: translations and images
cp src/org/alchemy/core/*.properties "$OUT/classes/org/alchemy/core/"
mkdir -p "$OUT/classes/org/alchemy/data" && cp -r src/org/alchemy/data/. "$OUT/classes/org/alchemy/data/"
# Version shown by the self-test (and used to run it once per new version on the Mac)
printf '%s\n' "${KINSEAM_VERSION:-$(date -u +%Y.%m.%d)-$(git rev-parse --short HEAD 2>/dev/null || echo dev)}" \
    > "$OUT/classes/org/alchemy/data/version.txt"

# 3. Fat jar: libraries first, then our classes on top
for j in $LIBS; do [ -f "$j" ] && (cd "$OUT/fat" && unzip -qo "../../$j" -x 'META-INF/*'); done
# LWJGL keeps its native libraries' checksums under META-INF/<os>, so keep those
for j in $LWJGL; do (cd "$OUT/fat" && unzip -qo "../../$j" -x 'META-INF/MANIFEST.MF' 'META-INF/versions/*'); done
cp -r "$OUT/classes/." "$OUT/fat/"
printf 'Main-Class: org.alchemy.core.Alchemy\n' > "$OUT/manifest.mf"
(cd "$OUT/fat" && jar cfm ../../dist/Kinseam.jar ../manifest.mf .)
ls -la dist/Kinseam.jar
