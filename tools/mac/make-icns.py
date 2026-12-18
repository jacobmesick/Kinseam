#!/usr/bin/env python3
"""Makes kinseam.icns from Kinseam's PNG icons (PNG-in-ICNS, which macOS 10.7 and later read).

Usage: python3 tools/mac/make-icns.py <folder with kinseam-icon-N.png> <out.icns>
Sizes above the largest PNG are left out rather than blown up.
"""
import io
import os
import struct
import sys

from PIL import Image

# ICNS type -> pixel size
TYPES = [("icp4", 16), ("icp5", 32), ("icp6", 64), ("ic07", 128), ("ic08", 256),
         ("ic11", 32), ("ic12", 64), ("ic13", 256)]

src, out = sys.argv[1], sys.argv[2]
have = {}
for n in os.listdir(src):
    if n.startswith("kinseam-icon-") and n.endswith(".png"):
        have[int(n[len("kinseam-icon-"):-4])] = os.path.join(src, n)
biggest = max(have)
chunks = b""
for t, size in TYPES:
    if size > biggest:
        continue
    im = Image.open(have[size] if size in have else have[biggest]).convert("RGBA")
    if im.size != (size, size):
        im = im.resize((size, size), Image.LANCZOS)
    buf = io.BytesIO()
    im.save(buf, "PNG")
    data = buf.getvalue()
    chunks += t.encode("ascii") + struct.pack(">I", 8 + len(data)) + data
with open(out, "wb") as f:
    f.write(b"icns" + struct.pack(">I", 8 + len(chunks)) + chunks)
print("wrote", out)
