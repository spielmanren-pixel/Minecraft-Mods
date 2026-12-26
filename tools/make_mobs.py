"""Builds the block-world versions of the canyon's creatures: cuboid models and their pixel textures.

Coordinates are pixels, sixteen to a block: x to the side, y up from the ground, z to the back (they look toward -z).
Every pixel of texture covers one pixel of model, like the game's own. Usage: python make_mobs.py
"""
import json, os
import numpy as np
from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), "../src/client/resources/assets/bellbreaker")
PAINT = {  # from dark to light
    "chitin": ["17151c", "211e27", "2c2832", "38323c", "473f48"],
    "plate": ["2b2422", "3b302b", "4c3d35", "614d41", "78614f"],
    "bone": ["6b5a48", "85705a", "9d8669", "b59d7c", "cbb491"],
    "flesh": ["3d1a14", "57241a", "733021", "8f4029", "a85434"],
    "glow": ["8f2f0c", "c9500f", "ee7a18", "ffa42c", "ffd05e"],
    "wing": ["2a2026", "3a2a2e", "4d3633", "63453b", "7a5745"],
}


class Mob:
    def __init__(self, seed):
        self.parts, self.rng = [], np.random.default_rng(seed)

    def part(self, name, at, boxes, parent=None, rot=(0, 0, 0)):
        """boxes: (x, y, z, w, h, d, paint, details...), placed relative to the joint."""
        self.parts.append(dict(name=name, at=at, boxes=boxes, parent=parent, rot=rot))

    def face(self, w, h, paint, side, details):
        tone = self.rng.normal(0, 0.55, (h, w))
        big = self.rng.normal(0, 0.8, (h // 3 + 2, w // 3 + 2))
        tone += np.kron(big, np.ones((3, 3)))[:h, :w]  # blotches a few pixels across
        tone += {"top": 3.0, "bottom": 0.7, "front": 2.2, "back": 1.8, "left": 2.0, "right": 2.0}[side]
        if side not in ("top", "bottom") and h > 2:
            tone[0] += 0.9
            tone[-1] -= 0.9
        if w > 3:
            tone[:, 0] -= 0.4
            tone[:, -1] -= 0.4
        if "ribs" in details and side != "bottom":
            if side == "top": tone[::4] -= 1.6
            elif side in ("left", "right"): tone[:, ::4] -= 1.6
            else: tone[::4] -= 1.0
        if "tip" in details and side != "bottom": tone[-max(1, h // 4):] += 1.4
        colours = np.array([[int(c[i:i + 2], 16) for i in (0, 2, 4)] for c in PAINT[paint]])
        img = colours[np.clip(np.rint(tone), 0, 4).astype(int)]
        lit = np.zeros((h, w), bool)
        if paint == "glow": lit[:] = True
        fire = np.array([[int(c[i:i + 2], 16) for i in (0, 2, 4)] for c in PAINT["glow"]])
        if "cracks" in details:  # wandering seams with the light inside showing through
            for _ in range(max(1, w * h // 45)):
                x, y = self.rng.integers(w), self.rng.integers(h)
                for _ in range(self.rng.integers(3, 7)):
                    if 0 <= x < w and 0 <= y < h:
                        img[y, x] = fire[self.rng.integers(1, 4)]
                        lit[y, x] = True
                    x, y = x + self.rng.integers(-1, 2), y + self.rng.integers(0, 2)
        for d in details:
            if isinstance(d, tuple) and d[0] == side:  # (side, x, y, w, h): an eye
                img[d[2]:d[2] + d[4], d[1]:d[1] + d[3]] = fire[4]
                img[d[2] + d[4] - 1, d[1]:d[1] + d[3]] = fire[2]
                lit[d[2]:d[2] + d[4], d[1]:d[1] + d[3]] = True
        return img, lit

    def build(self, name):
        boxes = [(p, b) for p in self.parts for b in p["boxes"]]
        size = 32
        while True:  # shelves, tallest first
            spots, x, y, row, ok = {}, 0, 0, 0, True
            for i in sorted(range(len(boxes)), key=lambda i: -(boxes[i][1][4] + boxes[i][1][5])):
                _, _, _, w, h, d = boxes[i][1][:6]
                if x + 2 * (w + d) > size: x, y, row = 0, y + row, 0
                if 2 * (w + d) > size or y + h + d > size:
                    ok = False
                    break
                spots[i] = (x, y)
                x, row = x + 2 * (w + d), max(row, h + d)
            if ok: break
            size *= 2
        img, eyes = np.zeros((size, size, 4), np.uint8), np.zeros((size, size, 4), np.uint8)
        out = {}
        for i, (p, b) in enumerate(boxes):
            bx, by, bz, w, h, d, paint, *details = b
            u, v = spots[i]
            for side, sx, sy, sw, sh in (("top", d, 0, w, d), ("bottom", d + w, 0, w, d), ("right", 0, d, d, h), ("front", d, d, w, h), ("left", d + w, d, d, h), ("back", 2 * d + w, d, w, h)):
                c, lit = self.face(sw, sh, paint, side, details)
                img[v + sy:v + sy + sh, u + sx:u + sx + sw, :3], img[v + sy:v + sy + sh, u + sx:u + sx + sw, 3] = c, 255
                glow = eyes[v + sy:v + sy + sh, u + sx:u + sx + sw]
                glow[lit, :3], glow[lit, 3] = c[lit], 255
            q = out.setdefault(p["name"], dict(name=p["name"], parent=p["parent"], at=p["at"], rot=p["rot"], boxes=[]))
            q["boxes"].append([u, v, bx, by, bz, w, h, d])
        for p in self.parts: out.setdefault(p["name"], dict(name=p["name"], parent=p["parent"], at=p["at"], rot=p["rot"], boxes=[]))
        os.makedirs(f"{OUT}/textures/entity", exist_ok=True)
        os.makedirs(f"{OUT}/mobs", exist_ok=True)
        Image.fromarray(img).save(f"{OUT}/textures/entity/{name}.png")
        Image.fromarray(eyes).save(f"{OUT}/textures/entity/{name}_eyes.png")
        json.dump(dict(size=size, parts=[out[p["name"]] for p in self.parts]), open(f"{OUT}/mobs/{name}.json", "w"), separators=(",", ":"))
        print(f"{name}: {len(boxes)} boxes, {size} px")


def legs(m, rows, y, out, long, down, thick, paint="chitin", lift=0.55):
    """Jointed legs: up and out from the body, then down to the ground. Even ones on the +x side."""
    for i, z in enumerate(np.repeat(rows, 2)):
        s = 1 if i % 2 == 0 else -1
        turn = -s * 0.32 * (float(z) - float(np.mean(rows))) / (max(np.ptp(rows), 1) / 2)
        m.part(f"leg{i}", (s * out, y, float(z)), [(0 if s > 0 else -long, -thick // 2, -thick // 2, long, thick, thick, paint)], rot=(0, turn, s * lift))
        t = max(1, thick - 1)
        m.part(f"shin{i}", (s * (long - 1), 0, 0), [(-t // 2, -down, -t // 2, t, down, t, paint, "tip")], parent=f"leg{i}", rot=(0, 0, -s * (lift - 0.22)))


def crawler():
    m = Mob(1)
    m.part("body", (0, 8, 0), [(-4, -2, -5, 8, 5, 9, "chitin", "ribs"), (-3, 3, -3, 6, 1, 6, "plate")])
    m.part("tail", (0, 0, 4), [(-4, -3, 0, 8, 6, 8, "chitin", "ribs", "cracks"), (-2, 3, 1, 4, 1, 5, "plate")], parent="body", rot=(0.25, 0, 0))
    m.part("head", (0, 0, -5), [(-3, -2, -5, 6, 4, 5, "chitin", ("front", 0, 1, 2, 1), ("front", 4, 1, 2, 1)), (-3, -3, -7, 1, 2, 3, "bone"), (2, -3, -7, 1, 2, 3, "bone")], parent="body")
    legs(m, [-3, 0, 3], 8, 3, 8, 12, 2)
    return m


def burster():
    m = Mob(2)
    m.part("body", (0, 7, 0), [(-3, -2, -5, 6, 4, 8, "chitin", "ribs")])
    m.part("sac", (0, 1, 2), [(-6, 0, -5, 12, 10, 12, "flesh", "cracks"), (-4, 10, -3, 8, 1, 8, "flesh", "cracks")], parent="body")
    m.part("head", (0, 0, -5), [(-3, -2, -4, 6, 4, 4, "chitin", ("front", 0, 1, 2, 1), ("front", 4, 1, 2, 1))], parent="body")
    legs(m, [-3, 0, 3], 7, 2, 8, 11, 2)
    return m


def lobber():
    m = Mob(3)
    m.part("body", (0, 26, 0), [(-6, -5, -6, 12, 11, 12, "chitin", "ribs"), (-4, -8, -4, 8, 3, 8, "glow")])
    m.part("spout", (0, 6, -1), [(-4, 0, -4, 8, 4, 8, "plate"), (-3, 4, -3, 6, 3, 6, "plate"), (-2, 7, -2, 4, 1, 4, "glow")], parent="body", rot=(0.35, 0, 0))
    m.part("head", (0, 1, -6), [(-3, -3, -3, 6, 5, 3, "chitin", ("front", 1, 1, 1, 2), ("front", 4, 1, 1, 2))], parent="body")
    for i, (x, z, turn) in enumerate(((5, -3, 0.5), (-5, -3, -0.5), (0, 6, 0))):
        rot = (0, turn, 0.7) if i == 0 else (0, turn, -0.7) if i == 1 else (-0.7, 0, 0)
        box = (0, -1, -1, 13, 3, 3) if i == 0 else (-13, -1, -1, 13, 3, 3) if i == 1 else (-1, -1, 0, 3, 3, 13)
        m.part(f"leg{i}", (x, 24, z), [(*box, "chitin")], rot=rot)
        at, back = ((12, 0, 0), (0, 0, -0.5)) if i == 0 else ((-12, 0, 0), (0, 0, 0.5)) if i == 1 else ((0, 0, 12), (0.5, 0, 0))
        m.part(f"shin{i}", at, [(-1, -31, -1, 2, 31, 2, "chitin", "tip")], parent=f"leg{i}", rot=back)
    return m


def shellback(k=1.0, seed=4, horns=False):
    n = lambda v: int(round(v * k))
    m = Mob(seed)
    m.part("body", (0, n(13), 0), [(n(-7), n(-5), n(-7), 2 * n(7), n(10), n(17), "chitin", "ribs"), (n(-4), n(-3), n(10), 2 * n(4), n(6), max(1, n(1)), "glow")])
    shell = [(n(-10), n(-9), n(-4), 2 * n(10), n(17), n(3), "plate", "ribs"), (n(-8), n(8), n(-3), 2 * n(8), n(2), n(3), "bone"), (n(-3), n(-6), n(-5), 2 * n(3), n(12), max(1, n(1)), "bone")]
    m.part("shell", (0, 0, n(-7)), shell, parent="body", rot=(-0.18, 0, 0))
    m.part("back", (0, n(5), 0), [(n(-6), 0, n(-6), 2 * n(6), n(3), n(12), "plate", "ribs"), (n(-4), n(3), n(-4), 2 * n(4), n(1), n(8), "bone")], parent="body")
    eye = max(1, n(2))
    m.part("head", (0, n(-3), n(-8)), [(n(-3), n(-3), n(-6), 2 * n(3), n(5), n(6), "chitin", ("front", 0, 1, eye, eye), ("front", 2 * n(3) - eye, 1, eye, eye))], parent="body")
    if horns:
        for s in (1, -1):
            m.part(f"horn{s}", (s * n(6), n(5), n(-10)), [(-2, -2, -14, 4, 4, 14, "bone")], parent="body", rot=(-0.35, -s * 0.3, 0))
    legs(m, [n(-3), n(6)], n(11), n(5), n(7), n(14), n(3), "chitin", 0.4)
    return m


def kite():
    m = Mob(6)
    m.part("body", (0, 6, 0), [(-2, -2, -6, 4, 4, 11, "chitin", "ribs")])
    m.part("head", (0, 0, -6), [(-2, -2, -4, 4, 3, 4, "chitin", ("front", 0, 1, 1, 1), ("front", 3, 1, 1, 1)), (-1, -2, -8, 2, 2, 4, "bone")], parent="body")
    m.part("tail", (0, 0, 5), [(-1, -1, 0, 2, 2, 9, "chitin"), (-2, 0, 7, 4, 1, 5, "wing")], parent="body")
    for s, n in ((1, "right"), (-1, "left")):
        m.part(f"wing_{n}", (s * 2, 1, -3), [(0 if s > 0 else -12, 0, -4, 12, 1, 9, "wing", "ribs")], parent="body")
        m.part(f"tip_{n}", (s * 12, 0, 0), [(0 if s > 0 else -9, 0, -3, 9, 1, 6, "wing", "ribs")], parent=f"wing_{n}")
        m.part(f"hind_{n}", (s * 2, 0, 3), [(0 if s > 0 else -8, 0, -1, 8, 1, 6, "wing", "ribs")], parent="body")
    return m


def delver():
    m = Mob(7)
    m.part("body", (0, 0, 0), [(-6, 0, -6, 12, 8, 12, "plate", "ribs")])
    m.part("mid", (0, 8, 0), [(-5, 0, -5, 10, 7, 10, "chitin", "ribs", "cracks")], parent="body")
    m.part("head", (0, 7, 0), [(-4, 0, -4, 8, 6, 8, "plate", ("front", 1, 2, 2, 1), ("front", 5, 2, 2, 1)), (-3, 6, -3, 6, 4, 6, "bone", "ribs"), (-2, 10, -2, 4, 4, 4, "bone", "ribs"), (-1, 14, -1, 2, 3, 2, "bone")], parent="mid")
    for s, n in ((1, "right"), (-1, "left")):
        m.part(f"arm_{n}", (s * 5, 5, -1), [(0 if s > 0 else -4, -1, -1, 4, 3, 3, "chitin"), (3 if s > 0 else -5, -9, -2, 2, 11, 4, "bone", "tip")], parent="mid")
    return m


def bellwether():
    m = Mob(8)
    m.part("body", (0, 104, 0), [(-20, -12, -30, 40, 24, 58, "chitin", "ribs"), (-14, 12, -22, 28, 6, 42, "plate", "ribs"), (-8, 18, -14, 16, 4, 26, "bone", "ribs"), (-11, -18, -14, 22, 6, 28, "glow")])
    m.part("head", (0, -4, -30), [(-10, -9, -18, 20, 18, 18, "plate", ("front", 2, 5, 4, 3), ("front", 14, 5, 4, 3), ("front", 7, 11, 2, 2), ("front", 11, 11, 2, 2)), (-9, -14, -16, 4, 6, 12, "bone"), (5, -14, -16, 4, 6, 12, "bone")], parent="body")
    # What is left of a bell hangs under its chin.
    m.part("bell", (0, -12, -20), [(-1, -8, -1, 2, 8, 2, "bone"), (-5, -16, -5, 10, 8, 10, "bone"), (-6, -18, -6, 12, 2, 12, "bone")], parent="head")
    rows = [-22, 0, 22]
    for i, z in enumerate(np.repeat(rows, 2)):
        s = 1 if i % 2 == 0 else -1
        m.part(f"leg{i}", (s * 18, 104, int(z)), [(0 if s > 0 else -46, -5, -5, 46, 10, 10, "chitin", "ribs"), (24 if s > 0 else -36, -8, -8, 12, 16, 16, "flesh", "cracks")], rot=(0, -s * 0.5 * float(z) / 22, s * 0.55))
        m.part(f"shin{i}", (s * 44, 0, 0), [(-4, -80, -4, 8, 80, 8, "chitin"), (-3, -126, -3, 6, 46, 6, "bone", "tip")], parent=f"leg{i}", rot=(0, 0, -s * 0.42))
    return m


for name, m in dict(crawler=crawler(), burster=burster(), lobber=lobber(), shellback=shellback(), bull=shellback(1.9, 5, True), kite=kite(), delver=delver(), bellwether=bellwether()).items():
    m.build(name)
