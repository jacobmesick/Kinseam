"""NDI test receiver: find a source whose name ends with "(NAME)", receive one BGRA frame.
Usage: python ndirecv.py NAME [find_timeout_s]  -> prints JSON {"source","w","h","fourcc","px":{"x,y":[b,g,r,a]}} or {"error":...}"""
import sys, time, json
from cyndilib.finder import Finder
from cyndilib.receiver import Receiver, ReceiveFrameType
from cyndilib.wrapper.ndi_recv import RecvColorFormat, RecvBandwidth
from cyndilib.video_frame import VideoRecvFrame

def find(name, timeout):
    f = Finder(show_local_sources=True, extra_ips="127.0.0.1"); f.open()
    end = time.time() + timeout
    try:
        while time.time() < end:
            f.wait_for_sources(0.5); f.update_sources()
            for n in f.get_source_names():
                if n.endswith("(" + name + ")"):
                    return f, f.get_source(n), n
        return f, None, list(f.get_source_names())
    except Exception:
        f.close(); raise

def grab(name, timeout=8.0, points=()):
    f, src, n = find(name, timeout)
    if src is None:
        f.close(); return {"error": "not found", "sources": n}
    r = Receiver(color_format=RecvColorFormat.BGRX_BGRA, bandwidth=RecvBandwidth.highest)
    vf = VideoRecvFrame(); r.set_video_frame(vf); r.connect_to(src)
    out = {"error": "no frame", "source": n}
    end = time.time() + 6
    while time.time() < end:
        res = r.receive(ReceiveFrameType.recv_video, 500)
        if res & ReceiveFrameType.recv_video:
            w, h = vf.xres, vf.yres
            buf = bytearray(vf.get_data_size()); vf.fill_p_data(buf)
            stride = vf.get_line_stride()
            px = {}
            for (x, y) in points:
                o = y * stride + x * 4; px["%d,%d" % (x, y)] = list(buf[o:o + 4])
            out = {"source": n, "w": w, "h": h, "fourcc": str(vf.get_fourcc()), "px": px}
            break
    r.disconnect(); f.close()
    return out

def present(name, timeout):
    f, src, n = find(name, timeout); f.close(); return src is not None

if __name__ == "__main__":
    pts = [tuple(int(v) for v in p.split(",")) for p in sys.argv[3:]]
    print(json.dumps(grab(sys.argv[1], float(sys.argv[2]) if len(sys.argv) > 2 else 8.0, pts)))
