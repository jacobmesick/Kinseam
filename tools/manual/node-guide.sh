#!/bin/bash
# The node by node part of docs/NODES.md, and its pictures in docs/manual/nodes, from the program's own list of nodes and
# tools/manual/nodes/examples.txt. Needs dist/Kinseam.jar, java and javac, and a display. Run from the repo root.
#   tools/manual/node-guide.sh              the words and every picture
#   tools/manual/node-guide.sh "nib rays"   the words and those pictures
# The pictures of the steps at the top of the page: tools/manual/node_steps.sh.
set -eu
T=$(mktemp -d)
javac -nowarn -d "$T" -cp dist/Kinseam.jar tools/tests/org/alchemy/core/NodeGuide.java
java -Djava.util.prefs.userRoot="$T" -cp "$T:dist/Kinseam.jar" org.alchemy.core.NodeGuide pictures "$@"
