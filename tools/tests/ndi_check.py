"""Kinseam NDI check (run by tools/tests/ndi.sh with the cyndilib Python).
Mode "send": NDI alone (Spout off) sends the live picture; turning it off stops the pump and the source.
Mode "missing": with no NDI library, the switch refuses with a plain reason."""
import sys, time, json, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import kmcp
ok = True

def need(c, msg):
    global ok
    print(("ok   " if c else "FAIL ") + msg); ok &= bool(c)

def near(px, rgb, tol=20):   # NDI compresses: colours come back close, not exact
    b, g, r, a = px
    return abs(r - rgb[0]) <= tol and abs(g - rgb[1]) <= tol and abs(b - rgb[2]) <= tol

mode = sys.argv[1]
if mode == "missing":
    r = kmcp.obj("spout", ndi=True)
    need(r.get("ndi") is False, "NDI stays off without the library")
    need("NDI is not installed" in r.get("ndi_status", ""), "reason given: " + r.get("ndi_status", ""))
    print("NDI MISSING " + ("OK" if ok else "FAIL")); sys.exit(0 if ok else 1)

import ndirecv
kmcp.call("spout", on=False, transparent=False, hd=False, fps=30)
kmcp.call("canvas_size", width=640, height=360)
kmcp.call("clear_canvas")
kmcp.call("set_colors", background="#FF0000")
time.sleep(1)
r = kmcp.obj("spout", ndi=True)
need(r.get("ndi") is True and r.get("on") is False and r.get("frames_flowing") is True,
     "NDI on while Spout stays off, frames flowing: " + json.dumps({k: r.get(k) for k in ("on", "ndi", "ndi_status", "frames_flowing")}))
time.sleep(2)
perf = kmcp.obj("performance")
need(perf.get("spout_sends_per_second", 0) > 0, "frames are being sent (%s/s)" % perf.get("spout_sends_per_second"))
g = ndirecv.grab("Kinseam", 10, [(320, 180), (5, 5)])
need("error" not in g, "a receiver finds the Kinseam source and gets a frame: " + json.dumps(g))
if "error" not in g:
    need((g["w"], g["h"]) == (640, 360), "frame size 640x360, got %sx%s" % (g["w"], g["h"]))
    need(near(g["px"]["320,180"], (255, 0, 0)), "middle is red: %s" % g["px"]["320,180"])
    need(g["px"]["320,180"][3] == 255, "opaque output")
kmcp.call("set_colors", background="#0000FF")
time.sleep(1.5)
g = ndirecv.grab("Kinseam", 10, [(320, 180)])
need("error" not in g and near(g["px"]["320,180"], (0, 0, 255)), "live: middle turns blue: %s" % g.get("px"))
r = kmcp.obj("spout", ndi=False)
need(r.get("ndi") is False, "NDI off")
need(r.get("frames_flowing") is False, "frame pump stopped with both outputs off")
gone = False
for i in range(10):
    if not ndirecv.present("Kinseam", 1.5):
        gone = True; break
need(gone, "the Kinseam source goes away")
print("NDI CHECK " + ("OK" if ok else "FAIL")); sys.exit(0 if ok else 1)
