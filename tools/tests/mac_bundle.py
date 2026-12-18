#!/usr/bin/env python3
"""Checks a Kinseam Mac zip (from tools/mac/build-mac-app.sh) without a Mac.

Usage: python3 tools/tests/mac_bundle.py dist/Kinseam-<version>-mac-apple-silicon.zip
Prints MAC BUNDLE OK <zip> when the layout, Info.plist, executables, Java runtime and natives are right.
"""
import plistlib
import stat
import sys
import zipfile

ok = True


def need(cond, msg):
    global ok
    print(("ok   " if cond else "FAIL ") + msg)
    ok &= bool(cond)


path = sys.argv[1]
arm = "apple-silicon" in path
z = zipfile.ZipFile(path)
names = set(z.namelist())
infos = {i.filename: i for i in z.infolist()}
A = "Kinseam.app/Contents/"
R = A + "Resources/Kinseam/"


def has(n):
    return n in names or (n + "/") in names or any(x.startswith(n + "/") for x in names)


def mode(n):
    return infos[n].external_attr >> 16 if n in infos else 0


def executable(n):
    return bool(mode(n) & stat.S_IXUSR)


need("README-mac.txt" in names, "README-mac.txt beside the app")
for n in ["Info.plist", "MacOS/Kinseam", "Resources/kinseam.icns", "runtime/Contents/Home/bin/java",
          "Resources/Kinseam/Kinseam.jar", "Resources/Kinseam/VERSION", "Resources/Kinseam/lib",
          "Resources/Kinseam/modules", "Resources/Kinseam/shapes", "Resources/Kinseam/textures"]:
    need(has(A + n), "has Contents/" + n)

plist = plistlib.loads(z.read(A + "Info.plist")) if A + "Info.plist" in names else {}
version = z.read(R + "VERSION").decode().strip() if R + "VERSION" in names else None
want = {"CFBundleName": "Kinseam", "CFBundleIdentifier": "org.kinseam.Kinseam", "CFBundleExecutable": "Kinseam",
        "CFBundleIconFile": "kinseam", "CFBundleShortVersionString": version, "LSMinimumSystemVersion": "12.0",
        "NSHighResolutionCapable": True,
        "NSMicrophoneUsageDescription": "Kinseam listens to the music to move the drawing."}
for k, v in want.items():
    need(plist.get(k) == v, "Info.plist %s = %r (got %r)" % (k, v, plist.get(k)))

need(executable(A + "MacOS/Kinseam"), "launcher is executable")
java = A + "runtime/Contents/Home/bin/java"
need(executable(java), "java is executable")
need(stat.S_ISLNK(mode(R + "lib/Syphon.framework/Syphon")), "Syphon.framework keeps its symlinks")
rel = z.read(A + "runtime/Contents/Home/release").decode() if A + "runtime/Contents/Home/release" in names else ""
need('JAVA_VERSION="25' in rel, "Java runtime is 25")
need(('OS_ARCH="aarch64"' if arm else 'OS_ARCH="x86_64"') in rel, "Java runtime is for " + ("Apple silicon" if arm else "Intel"))
need(R + "lib/libsyphonbridge.dylib" in names, "Syphon bridge present")
need(R + "lib/Syphon.framework/Versions/A/Syphon" in names, "Syphon framework present")
if R + "Kinseam.jar" in names:
    import io
    jar = zipfile.ZipFile(io.BytesIO(z.read(R + "Kinseam.jar")))
    jn = set(jar.namelist())
    sub = "macos/arm64/" if arm else "macos/x64/"
    need(any(n.startswith(sub) and n.endswith("liblwjgl.dylib") for n in jn), "LWJGL macOS natives in the jar (" + sub + ")")
    need("org/alchemy/core/AlcSelfTest.class" in jn, "jar has the self-test")
print(("MAC BUNDLE OK " if ok else "MAC BUNDLE FAILED ") + path)
sys.exit(0 if ok else 1)
