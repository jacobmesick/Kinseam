#!/bin/bash
# Mac code paths on Linux: starts Kinseam with os.name "Mac OS X" and the graphics card wanted.
# The Mac-only natives (Quaqua, AlcNative, JPen's Mac library, CGL) are all missing here, so this
# proves Kinseam still starts, draws on the processor and says why - never crashes.
# Run from the repo root after ./build.sh:  KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/mac_fallback.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.macTest=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt" "$KINSEAM_DIR/mac-test.log"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dkinseam.macTest=true -Dos.name="Mac OS X" -Dkinseam.gpu=true -jar Kinseam.jar > mac-test.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
ok=1
[ $up = 1 ] && echo "ok   Kinseam starts as a Mac app" || { echo "FAIL Kinseam did not start as a Mac app"; tail -30 "$KINSEAM_DIR/mac-test.log"; ok=0; }
if [ $up = 1 ]; then
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" - <<'PYEOF' || ok=0
import sys, json, time, base64, io
sys.path.insert(0, 'tools/tests'); import kmcp
ok = True
def need(c, m):
    global ok; print(("ok   " if c else "FAIL ") + m); ok &= bool(c)
r = kmcp.obj("spout")
need(r.get("output") == "Syphon", "output is called Syphon: %s" % r.get("output"))
r = kmcp.obj("spout", on=True)
need(r.get("on") is False and "libsyphonbridge" in r.get("status", ""), "Syphon refuses with a reason on Linux: %s" % r.get("status"))
kmcp.call("set_colors", color="#FFFFFF", background="#000000")
kmcp.call("draw_shape", shape="circle", size=0.3)
time.sleep(2)
p = kmcp.obj("performance")
need("drawing on the processor" in p.get("gpu", "") and "not available" in p.get("gpu", ""), "graphics card falls back with a reason: %s" % p.get("gpu"))
shot = kmcp.call("screenshot", view="canvas")
img = [c for c in shot["content"] if c["type"] == "image"]
lit = 0
if img:
    from PIL import Image
    im = Image.open(io.BytesIO(base64.b64decode(img[0]["data"]))).convert("L")
    lit = sum(1 for v in im.getdata() if v > 128)
need(lit > 500, "the circle is drawn (%d bright pixels)" % lit)
sys.exit(0 if ok else 1)
PYEOF
fi
pkill -f -- "-Dkinseam.macTest=true"
# LWJGL cannot load on a pretend Mac (Linux libraries, Mac name): that is the GPU fallback this test checks above.
bad=$(grep -E "UnsatisfiedLinkError|Quaqua|Exception in thread|NoClassDefFoundError" "$KINSEAM_DIR/mac-test.log" | grep -v "liblwjgl" | head -5)
[ -z "$bad" ] && echo "ok   no link errors or uncaught exceptions" || { echo "FAIL errors in the log:"; echo "$bad"; ok=0; }
[ $ok = 1 ] && echo "MAC FALLBACK OK" || echo "MAC FALLBACK FAILED"
[ $ok = 1 ]
