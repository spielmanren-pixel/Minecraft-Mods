"""Builds the mod's textures from CC0 Poly Haven sources. Usage: make_textures.py <download dir> <output dir>"""
import json, sys, os, subprocess, math
import numpy as np
from PIL import Image
src, out = sys.argv[1], sys.argv[2]
os.makedirs(src, exist_ok=True); os.makedirs(out, exist_ok=True)

def get(url, name):
    p = os.path.join(src, name)
    if not os.path.exists(p): subprocess.check_call(["curl", "-sfL", "-o", p, url])
    return p

def tex(asset, kind, res="1k"):
    short = {"diff": "diff", "nor": "nor_gl", "arm": "arm", "disp": "disp"}[kind]
    ext = "png" if kind == "disp" else "jpg"
    return get(f"https://dl.polyhaven.org/file/ph-assets/Textures/{ext}/{res}/{asset}/{asset}_{short}_{res}.{ext}", f"{asset}_{kind}.{ext}")

def read_hdr(p):
    d = open(p, "rb").read()
    i = d.index(b"\n\n") + 2; j = d.index(b"\n", i)
    t = d[i:j].split(); h, w = int(t[1]), int(t[3]); i = j + 1
    b = np.frombuffer(d, np.uint8); img = np.zeros((h, w, 4), np.uint8)
    for y in range(h):
        i += 4
        for c in range(4):
            x = 0
            while x < w:
                n = int(b[i]); i += 1
                if n > 128: img[y, x:x+n-128, c] = b[i]; i += 1; x += n - 128
                else: img[y, x:x+n, c] = b[i:i+n]; i += n; x += n
    e = np.ldexp(1.0, img[..., 3].astype(int) - 136)
    return (img[..., :3] * e[..., None]).astype(np.float32)

# --- Sky -------------------------------------------------------------------
sky = read_hdr(get("https://dl.polyhaven.org/file/ph-assets/HDRIs/hdr/4k/belfast_sunset_puresky_4k.hdr", "sky.hdr"))
h, w, _ = sky.shape
lum = sky @ np.array([.2126, .7152, .0722])
sy, sx = np.unravel_index(np.argmax(lum), lum.shape)
print("size", w, h, "sun u,v", sx / w, sy / h, "max", lum.max(), "mean", lum.mean())
sky = np.roll(sky, w // 2 - sx, axis=1)            # sun is centred at u = 0.5
sky = sky / np.percentile(lum[:h // 2], 50) * 0.35
# Irradiance SH (L2), with u = 0.5 facing +X, y up. Computed before the sun is clipped to a soft value.
s = np.minimum(sky, 14)[::8, ::8]
hh, ww, _ = s.shape
th = (np.arange(hh) + .5) / hh * math.pi; ph = ((np.arange(ww) + .5) / ww - .5) * 2 * math.pi
T, P = np.meshgrid(th, ph, indexing="ij")
X, Y, Z = np.sin(T) * np.cos(P), np.cos(T), np.sin(T) * np.sin(P)
s = s * np.where(Y > 0, 1, .35)[..., None]
dw = np.sin(T) * (math.pi / hh) * (2 * math.pi / ww)
B = [0.282095 + 0 * X, .488603 * Y, .488603 * Z, .488603 * X, 1.092548 * X * Y, 1.092548 * Y * Z, .315392 * (3 * Z * Z - 1), 1.092548 * X * Z, .546274 * (X * X - Y * Y)]
A = [1, 2/3, 2/3, 2/3, .25, .25, .25, .25, .25]
print("SH:")
for b, a in zip(B, A): print("vec3(%.4f, %.4f, %.4f)," % tuple((s * (b * dw)[..., None]).sum((0, 1)) * a))
top = sky[: int(h * 0.56)]                          # upper half plus a sliver under the horizon
enc = np.clip(top / 12.0, 0, 1) ** (1 / 3.0) * 255 + np.random.default_rng(1).uniform(-.5, .5, top.shape)
Image.fromarray(np.clip(enc, 0, 255).astype(np.uint8)).save(f"{out}/sky.jpg", quality=92, subsampling=0)

# --- Materials ---------------------------------------------------------------
def material(name, asset, tint, sat, gain):
    d = np.asarray(Image.open(tex(asset, "diff")).convert("RGB"), np.float32) / 255
    n = np.asarray(Image.open(tex(asset, "nor")).convert("RGB"), np.float32) / 255
    a = np.asarray(Image.open(tex(asset, "arm")).convert("RGB"), np.float32) / 255
    lin = d ** 2.2; g = lin.mean(-1, keepdims=True)
    lin = (g + (lin - g) * sat) * np.array(tint) * gain
    Image.fromarray((np.clip(lin, 0, 1) ** (1 / 2.2) * 255).astype(np.uint8)).save(f"{out}/{name}_albedo.jpg", quality=88)
    # normal.xy in RG, roughness in B, occlusion multiplied into albedo-independent slot via PNG alpha is too big: pack ao*rough
    Image.fromarray((np.dstack([n[..., 0], n[..., 1], a[..., 1] * 0.5 + a[..., 0] * 0.5]) * 255).astype(np.uint8)).save(f"{out}/{name}_normal.jpg", quality=90, subsampling=0)
    print(name, "mean albedo", lin.mean((0, 1)))
material("cliff", "cliff_side", (1.0, 1.0, 1.04), 0.62, 0.92)
material("gravel", "rocky_trail", (1.05, 0.98, 0.88), 0.9, 0.95)
material("turf", "sparse_grass", (1.15, 1.0, 0.8), 0.8, 1.5)

# --- Tiling noise: R/G/B = fbm at three scales -----------------------------------
N = 256; rng = np.random.default_rng(7)
def fbm(power):
    f = np.fft.fftfreq(N) * N; r = np.hypot(*np.meshgrid(f, f)); r[0, 0] = 1
    a = np.fft.ifft2(np.fft.fft2(rng.normal(size=(N, N))) * r ** -power * (r > 1)).real
    a = np.argsort(np.argsort(a.ravel())).reshape(N, N) / (N * N)
    return a
Image.fromarray((np.dstack([fbm(1.6), fbm(1.2), fbm(0.0)]) * 255).astype(np.uint8)).save(f"{out}/noise.png")
