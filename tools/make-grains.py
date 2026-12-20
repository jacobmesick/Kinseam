#!/usr/bin/env python3
"""Generate Kinseam's starter grain textures for Brush Lab into ../textures/grain.

    python3 tools/make-grains.py

Needs numpy and Pillow. Each grain is a 256 x 256 greyscale PNG that repeats without seams
(made in frequency space, so it wraps round exactly). Procedural, free to ship under the GPL.
Light parts show the colour, dark parts let the background through.
"""
import os
import numpy as np
from PIL import Image

N = 256
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "textures", "grain")
rng = np.random.default_rng(2026)
fy = np.fft.fftfreq(N)[:, None]
fx = np.fft.fftfreq(N)[None, :]


def noise(power=1.0, sx=1.0, sy=1.0, lo=0.0):
    """Seamless noise: white noise shaped by 1/f^power (a bigger sx: smoother across, streaks run left to right)"""
    f = np.sqrt((fx * sx) ** 2 + (fy * sy) ** 2)
    f[0, 0] = 1
    amp = 1 / f ** power
    amp[f < lo] = 0
    amp[0, 0] = 0
    w = np.fft.fft2(rng.standard_normal((N, N)))
    out = np.real(np.fft.ifft2(w * amp))
    return norm(out)


def norm(a):
    a = a - a.min()
    return a / max(1e-9, a.max())


def save(name, a):
    os.makedirs(OUT, exist_ok=True)
    Image.fromarray(np.clip(a * 255 + 0.5, 0, 255).astype(np.uint8), mode="L").save(os.path.join(OUT, name), optimize=True)


# paper: mostly light, fine fibres and a soft cloud
paper = 0.55 * noise(0.9) + 0.45 * noise(0.4, sx=1, sy=3)
save("paper.png", 0.55 + 0.45 * norm(paper))

# canvas: a weave (16 threads across) with a little noise
yy, xx = np.mgrid[0:N, 0:N] / N * 2 * np.pi * 16
weave = 0.5 + 0.25 * (np.sin(xx) * np.sign(np.sin(yy / 2 + 0.3)) + np.sin(yy) * np.sign(np.sin(xx / 2 + 0.3)))
save("canvas.png", norm(0.75 * weave + 0.25 * noise(0.6)))

# charcoal: dragged, broken; strong contrast with a horizontal grain
ch = norm(0.6 * noise(1.1, sx=3.0, sy=0.6) + 0.4 * noise(0.5))
save("charcoal.png", norm(np.clip((ch - 0.35) * 2.2, 0, 1) ** 0.8))

# bristle: long streaks along the stroke direction (left to right)
br = noise(0.9, sx=12.0, sy=1.0)
save("bristle.png", norm(np.clip((br - 0.25) * 1.8, 0, 1)))

# sponge: blobs with holes
sp = noise(1.4)
save("sponge.png", norm(np.clip((sp - 0.38) * 5, 0, 1) * (0.75 + 0.25 * noise(0.3))))

# speckle: light ground with dark specks
spk = noise(0.7)
save("speckle.png", np.where(spk < 0.3, 0.1 + spk, 0.85 + 0.15 * noise(0.8)))
print("grains written to", os.path.normpath(OUT))
