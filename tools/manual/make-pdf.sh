#!/bin/bash
# docs/Kinseam-Manual.pdf from docs/MANUAL.md and docs/BRUSHES.md (pictures included), with pandoc
# and the Chromium that Playwright uses. Run from the repo root.
set -euo pipefail
OUT=${1:-docs/Kinseam-Manual.pdf}
TMP=$(mktemp -d)
VERSION=${KINSEAM_VERSION:-}
# links between the two files become links inside the one document
sed -e 's#(BRUSHES.md)#(\#kinseam-brushes)#g' docs/MANUAL.md > "$TMP/manual.md"
cp docs/BRUSHES.md "$TMP/brushes.md"
pandoc "$TMP/manual.md" "$TMP/brushes.md" --from gfm --to html5 --standalone --embed-resources \
  --resource-path=docs --css tools/manual/manual.css \
  --variable pagetitle="Kinseam Manual${VERSION:+ $VERSION}" -o "$TMP/manual.html" 2> >(grep -v "Could not fetch resource" >&2 || true)
node -e '
const { chromium } = require("playwright");
(async () => {
  const b = await chromium.launch();
  const p = await b.newPage();
  await p.goto("file://" + process.argv[1], { waitUntil: "load" });
  await p.pdf({ path: process.argv[2], format: "A4", printBackground: true, displayHeaderFooter: true,
    headerTemplate: "<span></span>",
    footerTemplate: "<div style=\"font-size:8px;width:100%;text-align:center;color:#888\">Kinseam Manual - <span class=\"pageNumber\"></span> / <span class=\"totalPages\"></span></div>",
    margin: { top: "16mm", bottom: "18mm", left: "15mm", right: "15mm" } });
  await b.close();
})();' "$TMP/manual.html" "$OUT"
rm -rf "$TMP"
ls -la "$OUT"
