"""Cuts, layers and levels the recorded sound effects. Usage: python make_effects.py <folder with <freesound id>.mp3 files>

Every source is a public domain (CC0) recording from freesound.org; licenses/sounds.txt lists them. Music and the few sounds
that belong to nothing real (the pit, the slow, the hum of a lost piece) come from make_audio.py instead.
"""
import json, os, subprocess, sys
import numpy as np

RATE = 44100
RAW = sys.argv[1]
OUT = os.path.join(os.path.dirname(__file__), "../src/client/resources/assets/bellbreaker/sounds")
rng = np.random.default_rng(4)
cache = {}


def load(i):
    if i not in cache:
        p = subprocess.run(["ffmpeg", "-v", "error", "-i", f"{RAW}/{i}.mp3", "-ac", "2", "-ar", str(RATE), "-f", "f32le", "-"], capture_output=True, check=True)
        x = np.frombuffer(p.stdout, np.float32).reshape(-1, 2).astype(np.float64)
        cache[i] = x / np.abs(x).max()
    return cache[i]


def fades(x, a, b):
    a, b = int(a * RATE), int(b * RATE)
    a, b = max(1, min(a, len(x) // 2)), max(1, min(b, len(x)))
    x = x.copy()
    x[:a] *= np.linspace(0, 1, a)[:, None]
    x[-b:] *= (np.cos(np.linspace(0, np.pi, b)) * 0.5 + 0.5)[:, None]
    return x


def tilt(x, low=None, high=None):
    f = np.fft.rfft(x, axis=0)
    w = np.fft.rfftfreq(len(x), 1 / RATE)
    g = np.ones(len(w))
    if low: g /= np.sqrt(1 + (w / low) ** 4)
    if high: g *= (w / high) ** 2 / np.sqrt(1 + (w / high) ** 4)
    return np.fft.irfft(f * g[:, None], len(x), axis=0)


def cut(i, start=0, end=None, db=0, speed=1, fin=0.003, fout=0.08, at=0, low=None, high=None):
    """One layer: part of a recording, slowed or sped up, placed somewhere in the result."""
    x = load(i)[int(start * RATE):None if end is None else int(end * RATE)]
    x = x / max(1e-6, np.abs(x).max())
    n = int(len(x) / speed)
    t = np.arange(n) * speed
    x = np.stack([np.interp(t, np.arange(len(x)), x[:, c]) for c in (0, 1)], 1)
    if low or high: x = tilt(np.concatenate([x, np.zeros((2000, 2))]), low, high)[:n]
    x = fades(x, fin, fout) * 10 ** (db / 20)
    return np.concatenate([np.zeros((int(at * RATE), 2)), x])


def mix(*layers):
    out = np.zeros((max(map(len, layers)), 2))
    for l in layers: out[:len(l)] += l
    return out


def canyon(x, wet=0.16, tail=1.1):
    """The same stone walls around everything: a few early slaps, then a dark wash."""
    n = int(tail * RATE)
    t = np.arange(n) / RATE
    ir = rng.standard_normal((n, 2)) * np.exp(-t * 6.9 / tail)[:, None] * np.minimum(1, t / 0.03)[:, None]
    ir = tilt(ir, low=2600, high=140)
    for d, g in ((0.031, 9), (0.047, 7), (0.083, 6)): ir[int(d * RATE), rng.integers(2)] += g
    m = len(x) + n
    y = np.fft.irfft(np.fft.rfft(x, m, axis=0) * np.fft.rfft(ir, m, axis=0), m, axis=0)
    y *= wet * np.sqrt(np.mean(x ** 2)) / (np.sqrt(np.mean(y[:len(x)] ** 2)) + 1e-9) * 2
    y[:len(x)] += x
    return fades(y, 0.001, min(0.4, tail / 2))


def level(x, loud, peak=-1.5):
    """Up to the wanted loudness (measured where it is loudest), rounding off whatever sticks out."""
    w = int(0.12 * RATE)
    e = np.convolve((x ** 2).mean(1), np.ones(w) / w, "same") if len(x) > w else np.array([np.mean(x ** 2)])
    x = x * 10 ** (loud / 20) / np.sqrt(e.max() + 1e-12)
    top = 10 ** (peak / 20)
    return top * np.tanh(x / top)


def loop(x, over):
    """Folds the end back into the beginning so that it goes round without a seam."""
    n = int(over * RATE)
    k = np.linspace(0, np.pi / 2, n)[:, None]
    head = x[:n] * np.sin(k) + x[-n:] * np.cos(k)
    return np.concatenate([head, x[n:-n]])


def strokes(i, count, before=0.015, after=0.27, gap=0.3):
    """The clearest single hits in a longer recording, such as steps in a walk."""
    x = load(i)
    w = int(0.01 * RATE)
    e = np.sqrt((x ** 2).mean(1)[:len(x) // w * w].reshape(-1, w).mean(1))
    rise = e - np.concatenate([np.full(4, e.mean()), e[:-4]])
    got = []
    for k in np.argsort(-rise):
        if all(abs(k - o) * 0.01 > gap for o in got) and 0.05 < k * 0.01 < len(x) / RATE - after: got.append(k)
        if len(got) == count: break
    return [cut(i, max(0, k * 0.01 - 0.03 - before), k * 0.01 + after, fout=0.12) for k in sorted(got)]


STROKE = cut(479985, 21.65, 23.45, fout=0.9)
THUD = cut(504626, 0.33, 1.4)

# name: (loudness in dB, [variations])
EFFECTS = {
    "bell": (-13, [canyon(mix(STROKE, cut(266397, db=-9, speed=1.3, fout=3)), 0.3, 3.6), canyon(mix(cut(582630, 0.08, db=-4, fout=1.5), STROKE * 0.6, cut(266397, db=-10, speed=1.12, fout=3)), 0.3, 3.6)]),
    "toll": (-12, [canyon(mix(cut(479985, 21.65, 23.45, speed=0.5, fout=2.2), cut(266397, db=-5, speed=0.62, fout=6)), 0.4, 4.5)]),
    "answer": (-13, [canyon(mix(cut(684188, 0, 7, speed=0.85, fin=0.4, fout=2.5), cut(240311, 1, 7, db=-9, speed=0.8, fin=1, fout=3)), 0.45, 3.5)]),
    "roar": (-10, [canyon(mix(cut(527844, 4.1, 9.7, speed=0.72, fout=1.5), cut(240311, 0, 6, db=-8, speed=0.8, fout=2)), 0.25, 2.4), canyon(mix(cut(675512, 1, 4.4, speed=0.62, fout=1.2), cut(222523, 0.3, 3.4, db=-6, speed=0.75, fout=1)), 0.25, 2.4)]),
    "groan": (-12, [canyon(mix(cut(684188, 1, 7.5, speed=0.68, fin=0.2, fout=3), cut(556714, 0.3, 4.8, db=-8, speed=0.62, fout=2)), 0.4, 3)]),
    "horn": (-12, [canyon(cut(827111, 0.7, 2.6, speed=0.72, fout=0.6), 0.16, 1), canyon(cut(675512, 1.7, 3.4, speed=0.9, fout=0.5), 0.16, 1), canyon(cut(527844, 6.4, 8.2, speed=0.95, fout=0.6), 0.16, 1)]),
    "hiss": (-16, [canyon(cut(447636, 0.05, 1.25, fout=0.4), 0.1, 0.6), canyon(cut(553374, 0.4, 1.7, fin=0.06, fout=0.4), 0.1, 0.6), canyon(cut(343928, speed=0.85, fout=0.25), 0.1, 0.6), canyon(cut(846337, 0.05, speed=0.8, fout=0.3), 0.1, 0.6)]),
    "screech": (-13, [canyon(cut(436572, 0.1, 0.95, speed=0.8, fout=0.25), 0.3, 1.8), canyon(cut(436572, 1.5, 2.35, speed=0.72, fout=0.25), 0.3, 1.8), canyon(cut(542010, 0.12, 1.1, speed=0.9, fout=0.4), 0.3, 1.8)]),
    "fuse": (-17, [cut(675769, 0.5, 2.5, fin=0.9, fout=0.1, db=0), cut(45650, 2, 4, fin=0.9, fout=0.1)]),
    "spit": (-14, [canyon(cut(840618, 0, 0.9, speed=0.85), 0.12, 0.7), canyon(cut(383334, 0, 0.9, speed=0.8), 0.12, 0.7), canyon(cut(500733, 0.35, 1.2, speed=0.85), 0.12, 0.7)]),
    "crack": (-13, [canyon(mix(cut(881358, a, b, speed=0.9), cut(641046, 0, 0.8, db=-5, speed=s)), 0.12, 0.8) for a, b, s in ((0, 0.65, 0.95), (0.8, 1.45, 0.85), (1.62, 2.2, 1.05))]),
    "rock": (-14, [canyon(x, 0.16, 0.9) for x in (cut(702860, 0, 0.5), cut(711657, 0, 1.2, fout=0.5), cut(319222, 0.17, 0.9), cut(504389, 0, 0.6), cut(321478, 0.3, 0.8))]),
    "impact": (-9, [canyon(mix(cut(522098, speed=0.8), THUD, cut(841831, 0.05, 2.6, db=-3, speed=0.85, fout=1.2)), 0.2, 1.8), canyon(mix(cut(711657, 0, 1.6, speed=0.8, fout=0.6), THUD, cut(674899, 0, 2.2, db=-3, speed=0.9, fout=1.2)), 0.2, 1.8)]),
    "blast": (-9, [canyon(cut(841831, 0, 3.2, speed=1.05, fout=1.2), 0.2, 1.6), canyon(cut(132929, 0, 3, fout=1.2), 0.2, 1.6), canyon(cut(674899, 0, 2.8, speed=1.1, fout=1.3), 0.2, 1.6)]),
    "grab": (-15, [canyon(mix(cut(807186, fout=0.3), cut(319222, 0.2, 0.7, db=-6)), 0.12, 0.6), canyon(mix(cut(508578, 0, 0.7, fout=0.3), cut(504389, 0, 0.4, db=-9)), 0.12, 0.6), canyon(cut(513236, 0.6, 1.5, fin=0.03, fout=0.4, speed=1.1), 0.12, 0.6)]),
    "throw": (-15, [canyon(cut(485279, 0, 0.35, speed=0.62, fout=0.2), 0.1, 0.5), canyon(mix(cut(563484, speed=0.62), cut(391945, 0.05, 0.5, db=-10)), 0.1, 0.5), canyon(mix(cut(830856, speed=0.9), cut(485279, 0, 0.3, db=-6, speed=0.8)), 0.1, 0.5)]),
    "whoosh": (-14, [canyon(cut(475135, speed=0.9, fout=0.4), 0.15, 0.9), canyon(cut(830856, speed=0.6, fout=0.2), 0.15, 0.9)]),
    "dash": (-15, [canyon(mix(cut(391945, 0.03, 0.6, speed=1.05), cut(830856, db=-5)), 0.1, 0.5), canyon(mix(cut(844390, 2.36, 2.75, speed=1.1), cut(475135, 0.1, 0.8, db=-5, speed=1.3)), 0.1, 0.5), canyon(mix(cut(844390, 4.8, 5.2), cut(563484, db=-5, speed=0.7)), 0.1, 0.5)]),
    "flap": (-18, [canyon(cut(844390, a, b, speed=s, fin=0.01, fout=0.15), 0.1, 0.5) for a, b, s in ((0.02, 0.42, 0.9), (1.33, 1.75, 0.9), (2.36, 2.8, 0.85), (2.85, 3.3, 0.9), (4.78, 5.2, 0.85))]),
    "creak": (-17, [canyon(cut(556714, 0.3, 3, speed=0.8, fin=0.05, fout=0.8), 0.2, 1.2), canyon(cut(481787, speed=0.55, fin=0.03, fout=0.7), 0.2, 1.2)]),
    "hurt": (-14, [canyon(mix(cut(547209, speed=0.9), cut(504626, 0.33, 0.9, db=-9)), 0.08, 0.4), canyon(mix(cut(667697, 0.17, 0.85, speed=0.95, fout=0.2), cut(504626, 0.33, 0.9, db=-9)), 0.08, 0.4)]),
    "step": (-20, strokes(571959, 6) + strokes(509253, 4)),
    "splash": (-20, strokes(531566, 5, after=0.4, gap=0.5) + [cut(672205, fout=0.2)]),
    "stride": (-10, [canyon(mix(cut(721601, 0.65, speed=0.55, fout=0.6), cut(841831, 0.05, 2.4, db=-4, speed=0.7, fout=1.4)), 0.25, 2.2), canyon(mix(cut(522098, speed=0.5, fout=0.6, low=1800), cut(674899, 0, 2.4, db=-3, speed=0.75, fout=1.6, low=1500)), 0.25, 2.2)]),
    "strider": (-17, [canyon(mix(cut(684188, 0.5, 5.5, speed=0.5, fin=1.5, fout=4), cut(483287, 1, 9, db=-12, fin=2, fout=3)), 0.5, 3.5)]),
    "thunder": (-10, [canyon(cut(840628, 0.35, 9, fout=4), 0.12, 2), canyon(cut(534023, 0.35, 9, fout=4), 0.12, 2)]),
    "collapse": (-10, [canyon(mix(cut(162674, 0.3, fout=1.5), cut(488660, 1.4, 5.8, at=1.6, db=-4, speed=0.8, fout=1), cut(483287, 2, 8.5, db=-4, fout=3)), 0.2, 2)]),
    "rip": (-12, [canyon(cut(222521, 0.5, 3.6, fin=0.05, fout=1.4), 0.15, 1), canyon(cut(222521, 4, 7.2, speed=1.05, fin=0.05, fout=1.4), 0.15, 1), canyon(mix(cut(222521, 7, 9.6, speed=0.9, fin=0.05, fout=1.2), cut(711657, 0, 1.4, db=-5)), 0.15, 1)]),
    "lift": (-13, [canyon(mix(cut(483287, 3, 8.4, fin=0.6, fout=2), cut(513236, db=-5, speed=0.6, fin=0.2, fout=1.5)), 0.2, 1.5)]),
    "lock": (-11, [canyon(mix(cut(530987, 0, 1.6, speed=0.7, fout=0.6), cut(841831, 0.05, 3, db=-5, speed=0.8, fout=1.5)), 0.3, 2.6)]),
    "meteor": (-10, [canyon(mix(cut(675710, 4, 6.4, fin=1.6, fout=0.4, speed=1.4), cut(674899, 0, 4.6, at=1.45, speed=0.85, fout=2)), 0.2, 2)]),
    "gate": (-12, [canyon(mix(cut(578491, 0, 9, speed=0.85, fin=0.3, fout=2), cut(222521, 0.3, 8, db=-5, speed=0.8, fin=1, fout=3), cut(483287, 1, 11, db=-5, fin=1, fout=3)), 0.25, 2.5)]),
}
LOOPS = {
    "rain": (-19, loop(load(671409)[:int(20.5 * RATE)], 2.5)),
    "wind": (-20, loop(load(645305)[int(6 * RATE):int(32 * RATE)], 4)),
    "sand": (-18, loop(mix(load(675710)[:int(21 * RATE)], tilt(load(697217)[:int(21 * RATE)], high=900) * 0.5), 3)),
}


def write(name, x):
    p = subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(RATE), "-ac", "2", "-i", "-", "-c:a", "libvorbis", "-q:a", "3", "-map_metadata", "-1", f"{OUT}/{name}.ogg"], input=x.astype(np.float32).tobytes())
    if p.returncode: sys.exit(f"could not write {name}")


book = json.load(open(f"{OUT}.json"))
book.pop("tear", None)
for name, (loud, takes) in EFFECTS.items():
    for n, x in enumerate(takes): write(f"{name}_{n + 1}", level(x, loud))
    book[name] = {"sounds": [{"name": f"bellbreaker:{name}_{n + 1}", "stream": False} for n in range(len(takes))]}
    if os.path.exists(f"{OUT}/{name}.ogg"): os.remove(f"{OUT}/{name}.ogg")
for name, (loud, x) in LOOPS.items(): write(name, level(x, loud, -3))
if os.path.exists(f"{OUT}/tear.ogg"): os.remove(f"{OUT}/tear.ogg")
json.dump(dict(sorted(book.items())), open(f"{OUT}.json", "w"), indent=1)
print(sum(len(t) for _, t in EFFECTS.values()), "effects")
