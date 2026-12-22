"""Tiny client for Kinseam's MCP socket (tests only). KINSEAM_DIR = the folder Kinseam runs in."""
import json, os, socket
D = os.path.join(os.environ.get("KINSEAM_DIR", "."), "mcp")
TIMEOUT = 30   # seconds a call may take (a test may raise it)

def call(tool, **args):
    port = int(open(os.path.join(D, "port.txt")).read().strip())
    tok = open(os.path.join(D, "token.txt")).read().strip()
    s = socket.create_connection(("127.0.0.1", port), timeout=TIMEOUT)
    f = s.makefile("rw")
    f.write(json.dumps({"token": tok, "tool": tool, "args": args}) + "\n"); f.flush()
    r = json.loads(f.readline()); s.close()
    return r

def text(tool, **args):
    r = call(tool, **args)
    return r["content"][0]["text"]

def obj(tool, **args):
    return json.loads(text(tool, **args))
