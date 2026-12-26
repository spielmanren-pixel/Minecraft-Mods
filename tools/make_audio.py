#!/usr/bin/env python3
"""Synthesises every sound in the mod. Needs numpy and ffmpeg. Usage: make_audio.py <output directory> [names]"""
import subprocess
import sys
from pathlib import Path

import numpy as np

SR = 44100
rng = np.random.default_rng(7)
out = Path(sys.argv[1])
out.mkdir(parents=True, exist_ok=True)


def t_(sec):
    return np.arange(int(sec * SR)) / SR


def noise(sec, lo=20, hi=18000, tilt=0.0, stereo=True):
    """Band-limited noise made in the frequency domain; tilt -1 is pink-ish, -2 brown-ish. Loops seamlessly."""
    n = int(sec * SR)
    f = np.fft.rfftfreq(n, 1 / SR)
    mag = np.where((f > 0), np.maximum(f, 1) ** (tilt / 2), 0)
    mag = mag / (1 + (lo / np.maximum(f, 1e-3)) ** 6) / (1 + (f / hi) ** 6)
    ch = []
    for _ in range(2 if stereo else 1):
        x = np.fft.irfft(mag * np.exp(2j * np.pi * rng.random(len(f))), n)
        ch.append(x / (np.abs(x).max() + 1e-9))
    return np.stack(ch, 1)


def env(sec, points):
    p = np.array(points, float)
    return np.interp(t_(sec), p[:, 0], p[:, 1])[:, None]


def decay(sec, k, attack=0.003):
    t = t_(sec)
    return (np.minimum(t / attack, 1) * np.exp(-t * k))[:, None]


def sweep(sec, f0, f1, curve=1.0):
    t = t_(sec) / sec
    f = f0 * (f1 / f0) ** (t ** curve)
    return np.sin(2 * np.pi * np.cumsum(f) / SR)[:, None]


def pad(sec, freqs, detune=0.004, bright=5, voices=5):
    """Slow detuned harmonics, wide in stereo."""
    t = t_(sec)
    y = np.zeros((len(t), 2))
    for f in freqs:
        for v in range(voices):
            fv = f * (1 + detune * (v - (voices - 1) / 2) / voices)
            pan = 0.5 + 0.45 * np.cos(v * 2.4 + f)
            for h in range(1, bright + 1):
                if fv * h > 9000:
                    break
                a = 1 / h ** 1.7 * (0.75 + 0.25 * np.sin(2 * np.pi * t * (0.05 + 0.03 * h) + v + f))
                s = a * np.sin(2 * np.pi * fv * h * t + rng.random() * 6.28)
                y[:, 0] += s * (1 - pan)
                y[:, 1] += s * pan
    return y / (np.abs(y).max() + 1e-9)


def space(x, sec=3.0, mix=0.35, dark=4500):
    """Reverb by convolution with shaped noise."""
    ir = noise(sec, 120, dark) * np.exp(-t_(sec) * 6.9 / sec)[:, None]
    n = len(x) + len(ir)
    wet = np.fft.irfft(np.fft.rfft(x, n, axis=0) * np.fft.rfft(ir, n, axis=0), n, axis=0)
    wet *= np.sqrt((x ** 2).mean()) / (np.sqrt((wet[:len(x)] ** 2).mean()) + 1e-9)
    y = np.zeros((n, 2))
    y[:len(x)] = x * (1 - mix)
    return y + wet * mix


def add(track, x, at, gain=1.0):
    i = int(at * SR)
    n = min(len(x), len(track) - i)
    if n > 0:
        track[i:i + n] += np.broadcast_to(x, (len(x), 2))[:n] * gain


def boom(sec=3.5, f0=95, f1=27, grit=0.5):
    b = sweep(sec, f0, f1, 0.35) * decay(sec, 1.6)
    c = noise(sec, 40, 900, -1) * decay(sec, 3.2) * grit
    k = noise(sec, 500, 9000) * decay(sec, 24) * 0.5
    return np.tanh((b + c + k) * 1.7)


def loopable(x, fade=3.0):
    n = int(fade * SR)
    w = np.sin(np.linspace(0, np.pi / 2, n))[:, None]
    y = x[:-n].copy()
    y[:n] = x[:n] * w + x[-n:] * w[::-1]
    return y


def save(name, x, peak=0.85, q=4, mono=False):
    x = np.broadcast_to(x, (len(x), 2)) if x.shape[1] == 1 else x
    x = x / (np.abs(x).max() + 1e-9) * peak
    fade = min(len(x), 400)
    if name not in ("wind", "score", "fight"):
        x = x.copy()
        x[-fade:] *= np.linspace(1, 0, fade)[:, None]
    pcm = (x * 32767).astype("<i2").tobytes()
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "s16le", "-ar", str(SR), "-ac", "2", "-i", "-", *(["-ac", "1"] if mono else []),
                    "-c:a", "libvorbis", "-q:a", str(q), str(out / f"{name}.ogg")], input=pcm, check=True)


# Notes (D minor, low and wide)
D1, A1, D2, F2, G2, A2, BB1, C2, D3, E3, F3, A3, C4, D4, E4, F4, A4, D5 = (
    36.71, 55.0, 73.42, 87.31, 98.0, 110.0, 58.27, 65.41, 146.83, 164.81, 174.61, 220.0, 261.63, 293.66, 329.63, 349.23, 440.0, 587.33)


def opening():
    """44 seconds cut to the picture: PULL 13, SKY 21, FLIGHT 28, LAND 37, impact 38.1."""
    L = 47
    y = np.zeros((L * SR, 2))
    # Rumble that grows until the fall ends.
    r = noise(L, 18, 120, -1) * env(L, [(0, 0), (2, .25), (9, .5), (13, .8), (20.6, 1.3), (21, .15), (28, .1), (36.8, .35), (38, 0), (47, 0)])
    add(y, r, 0, 0.9)
    add(y, pad(14, [D1 * 2, A1 * 2, D3], bright=4) * env(14, [(0, 0), (4, .6), (12, .8), (14, 0)]), 0.5, 0.35)
    # A lonely figure of notes on the island.
    for i, (f, at) in enumerate([(D4, 3.0), (A3, 4.6), (F4, 6.2), (E4, 7.8), (C4, 9.4), (D4, 11.0)]):
        t = t_(5)
        n = (np.sin(2 * np.pi * f * t) + .4 * np.sin(4 * np.pi * f * t) * np.exp(-t * 2) + .15 * np.sin(2 * np.pi * f * 5.4 * t) * np.exp(-t * 9)) * np.exp(-t * 1.1)
        add(y, space(n[:, None] * np.ones((1, 2)), 4, 0.6), at, 0.19)
    for at in np.arange(4.6, 13, 0.55):  # blocks tearing loose
        c = noise(0.5, 90, 2600, -1) * decay(0.5, 13 + 8 * rng.random())
        add(y, space(c, 1.6, 0.4), at + rng.random() * .3, 0.08 + 0.025 * (at - 4))
    # The fall: a riser and a scream of dissonance, cut dead.
    add(y, pad(8, [D2, D2 * 1.06, A2, A2 * 1.5, D4 * 1.02], detune=.03, bright=9) * env(8, [(0, 0), (3, .35), (7.9, 1), (8, 0)]), 13, 0.5)
    add(y, sweep(8, 60, 1500, 2.2) * env(8, [(0, 0), (5, .12), (7.9, .4), (8, 0)]), 13, 0.3)
    add(y, noise(8, 300, 7000) * env(8, [(0, 0), (4, .1), (7.9, .8), (8, 0)]), 13, 0.5)
    add(y, space(boom(3, 130, 30, .8), 3, .3), 13.0, 0.55)
    # Storm.
    add(y, space(boom(4, 80, 24, 1), 4, .35), 21.0, 0.7)
    w = noise(8, 250, 3800, -.6) * env(8, [(0, .9), (3, .7), (4.2, .35), (7, .25), (8, 0)])
    add(y, w, 21, 0.33)
    for at in (21.8, 22.7, 23.7):
        th = noise(3.2, 30, 1700, -1.2) * decay(3.2, 1.5, .01) * (1 + .6 * np.sin(2 * np.pi * 7 * t_(3.2) + 3 * rng.random()))[:, None]
        cr = noise(.4, 900, 12000) * decay(.4, 16)
        add(y, space(th, 4, .4), at + .12, .55)
        add(y, cr, at + .05, .3)
    # The reveal: the harmony opens and climbs.
    chords = [(24.2, 5.2, [D2, A2, D3, F3, A3, E4]), (28.6, 4.8, [BB1, F2, D3, F3, A3, D4]), (32.6, 5.6, [C2, G2, E3, C4, E4, D4])]
    for at, ln, c in chords:
        add(y, space(pad(ln, c, bright=8) * env(ln, [(0, 0), (1.3, .9), (ln - 1.2, 1), (ln, 0)]), 3, .35), at, 0.62)
    for i, f in enumerate([A3, D4, E4, F4, A4, D5]):
        t = t_(3)
        n = (np.sin(2 * np.pi * f * t + .8 * np.sin(2 * np.pi * f * t)) * np.minimum(t / .15, 1) * np.exp(-t * .9))[:, None]
        add(y, space(n * np.ones((1, 2)), 4, .55), 28.6 + i * 1.35, .16)
    for i in range(12):  # drums under the flight
        add(y, space(boom(1.4, 88, 38, .5), 2, .25), 28.6 + i * .68, .26 + .02 * i)
    # Something falling.
    add(y, noise(3.4, 200, 5200) * env(3.4, [(0, 0), (2.6, .5), (3.35, 1), (3.4, 0)]), 34.7, .6)
    add(y, sweep(3.4, 1900, 240, 1.4) * env(3.4, [(0, 0), (3.3, .25), (3.4, 0)]), 34.7, .3)
    add(y, space(boom(5, 120, 24, 1.1), 5, .4), 38.1, 1.5)
    add(y, space(noise(1.2, 700, 9000) * decay(1.2, 6), 3, .4), 38.12, .35)
    add(y, space(pad(8, [D1 * 2, A1 * 2, D3, A3, D4, E4], bright=7) * env(8, [(0, 0), (1, .5), (3, 1), (5.5, .7), (8, 0)]), 3, .4)[:int(8.6 * SR)], 38.6, .55)
    return np.tanh(y * 1.05)


def score():
    """A minute of slow harmony that loops."""
    L = 66
    y = np.zeros((L * SR, 2))
    for i, c in enumerate([[D2, A2, D3, F3], [BB1, F2, D3, A3], [G2, D3, F3, A3], [A1, A2, E3, C4]]):
        add(y, pad(19, c, bright=5) * env(19, [(0, 0), (5, 1), (13, 1), (19, 0)]), i * 15.7, .5)
    y = y[:L * SR]
    for i in range(20):
        f = [D4, F4, A4, E4, C4, A3, D5][rng.integers(7)]
        t = t_(5)
        n = (np.sin(2 * np.pi * f * t) * np.exp(-t * 1.0) * np.minimum(t / .02, 1))[:, None]
        add(y, space(n * np.ones((1, 2)), 4, .7), 2 + i * 3 + rng.random(), .07)
    return loopable(y, 5)


def finale():
    L = 24
    y = np.zeros((L * SR, 2))
    add(y, space(boom(4), 4, .4), 0, .7)
    for i, (at, c) in enumerate([(0.3, [D2, A2, F3, A3]), (4.5, [BB1, F2, D3, A3, D4]), (8.7, [G2, D3, F3, A3, E4]), (12.4, [A1, A2, E3, A3, C4, E4])]):
        add(y, space(pad(5.5, c, bright=8) * env(5.5, [(0, 0), (1.2, 1), (4.3, 1), (5.5, 0)]), 3, .35), at, .6 + .1 * i)
    add(y, noise(16, 150, 6000, -.5) * env(16, [(0, 0), (8, .2), (15.9, 1), (16, 0)]), 0, .5)
    add(y, sweep(16, 45, 900, 3) * env(16, [(0, 0), (15.9, .4), (16, 0)]), 0, .3)
    add(y, space(pad(7, [D2, A2, D3, A3, D4, F4], bright=5) * env(7, [(0, 0), (.6, .8), (4, .5), (7, 0)]), 4, .5), 16.4, .6)
    return np.tanh(y)


def wind():
    x = noise(24, 90, 1500, -1.1)
    m = 0.65 + 0.35 * noise(24, .02, .35, 0)[:, :1]
    return loopable(x * m + 0.15 * noise(24, 1200, 6000) * m ** 3)


def bell():
    """A big cast bell: hum, prime, tierce, quint and nominal, each splitting into a slow beat, plus the knock of the stone."""
    n = 9
    t = t_(n)
    y = np.zeros((len(t), 2))
    f0 = 98.0
    for r, a, k in ((.5, .7, .28), (1, .9, .5), (1.19, .8, .62), (1.5, .35, .9), (2, .8, .95), (2.52, .3, 1.7), (2.66, .28, 1.9), (3.01, .3, 2.3), (4.1, .22, 3.4), (5.43, .14, 5), (6.8, .1, 7)):
        for c, d in ((0, -.0011), (1, .0013)):
            y[:, c] += a * np.exp(-t * k) * (np.sin(2 * np.pi * f0 * r * (1 + d) * t + r) + .8 * np.sin(2 * np.pi * f0 * r * (1 - d * 1.7) * t))
    y *= np.minimum(t / .002, 1)[:, None]
    add(y, noise(.25, 400, 6000) * decay(.25, 40), 0, 1.6)
    return space(y, 5, .3, 3000)


def rattle(sec, rate):
    """Dry clicks, like shell on stone."""
    y = np.zeros((int(sec * SR), 2))
    at = 0.0
    while at < sec - .03:
        add(y, noise(.03, 900 + 1500 * rng.random(), 7000) * decay(.03, 160, .0005), at, .4 + .6 * rng.random())
        at += (.4 + 1.2 * rng.random()) / rate
    return y


def roar():
    t = t_(3.6)
    f = 58 + 34 * np.sin(np.pi * np.minimum(t / 2.6, 1)) ** 2 + 3 * np.sin(2 * np.pi * 5.3 * t)
    ph = 2 * np.pi * np.cumsum(f) / SR
    v = sum(np.sin(ph * h + .7 * np.sin(ph * .5)) / h ** .8 for h in range(1, 14)) * (1 + .6 * np.sin(2 * np.pi * 23 * t))
    y = np.tanh(v * .5)[:, None] * np.ones((1, 2)) + .8 * noise(3.6, 80, 2400, -1)
    return y * env(3.6, [(0, 0), (.25, 1), (2.3, .8), (3.6, 0)])


def fight():
    """Skins and low strings, 24 bars at 104 that loop."""
    beat = 60 / 104
    L = beat * 4 * 16
    y = np.zeros((int(L * SR), 2))
    low = [space(boom(.9, 92, 41, .35), .8, .12), space(boom(.7, 120, 60, .5), .8, .12)]
    tick = [noise(.12, 1500, 7000) * decay(.12, 45), rattle(.12, 40)]
    for bar in range(16):
        for step, which, g in ((0, 0, 1), (1.5, 1, .45), (2, 0, .7), (2.75, 1, .4), (3.25, 1, .55)):
            if bar % 4 == 3 and step == 2.75:
                add(y, low[1], (bar * 4 + 3.0) * beat, .5)
            add(y, low[which], (bar * 4 + step) * beat + rng.normal() * .006 + .007, g * (.9 + .2 * rng.random()) * .62)
        for k in range(8):
            if rng.random() < .8:
                add(y, tick[k % 2], (bar * 4 + k * .5) * beat + abs(rng.normal()) * .008, .07 + .05 * (k % 2))
        root = [D2, D2, BB1, C2][bar // 2 % 4]
        for k in range(8):
            n = pad(beat * .48, [root, root * 2.0], bright=9, voices=3) * decay(beat * .48, 6, .012)
            add(y, n, (bar * 4 + k * .5) * beat, .17 if k % 3 else .26)
    return y


sounds = {
    "opening": lambda: (opening(), .95, 5), "score": lambda: (score(), .7, 4), "finale": lambda: (finale(), .95, 5), "wind": lambda: (wind(), .8, 3),
    "impact": lambda: (space(boom(2.6, 110, 28, .9), 2.5, .25), .95, 4),
    "rock": lambda: (space(noise(.9, 60, 3000, -1) * decay(.9, 9) + .8 * sweep(.9, 120, 45) * decay(.9, 12) + .4 * noise(.9, 800, 7000) * decay(.9, 30), 1.4, .2), .9, 3),
    "tear": lambda: (space(noise(1.6, 45, 2200, -1) * env(1.6, [(0, 0), (.25, 1), (.6, .6), (1.6, 0)]) * (1 + .5 * noise(1.6, 8, 40)) + .6 * sweep(1.6, 38, 75) * env(1.6, [(0, 0), (.3, 1), (1.6, 0)]), 2, .25), .9, 3),
    "grab": lambda: (space(sweep(.7, 70, 240, .5) * env(.7, [(0, 0), (.1, 1), (.7, 0)]) + .25 * pad(.7, [A3, A3 * 1.5, D5], bright=3) * decay(.7, 5, .05), 1.8, .35), .75, 3),
    "throw": lambda: (space(sweep(.9, 260, 42, .4) * decay(.9, 5) + .7 * noise(.9, 200, 4500) * decay(.9, 9, .02), 2, .3), .9, 3),
    "hole": lambda: (np.tanh(1.6 * (sweep(5.2, 30, 62, 1.6) * env(5.2, [(0, 0), (.4, 1), (4.4, 1), (4.9, 0), (5.2, 0)]) + .5 * noise(5.2, 40, 700, -1) * env(5.2, [(0, 0), (1, .5), (4.5, 1), (4.9, 0), (5.2, 0)]) + .25 * sweep(5.2, 180, 1300, 3) * env(5.2, [(0, 0), (4.6, .7), (4.8, 0), (5.2, 0)]))), .9, 4),
    "slow": lambda: (space(sweep(2.2, 520, 32, .5) * decay(2.2, 1.3) + .3 * noise(2.2, 100, 1600) * decay(2.2, 2), 3, .45), .85, 3),
    "dash": lambda: (space(noise(.5, 350, 6500) * env(.5, [(0, 0), (.06, 1), (.5, 0)]) + .5 * sweep(.5, 150, 60) * decay(.5, 9), 1.2, .25), .7, 3),
    "step": lambda: (noise(.22, 120, 3200, -.8) * decay(.22, 26) + .5 * noise(.22, 2500, 9000) * decay(.22, 40, .01), .7, 3),
    "splash": lambda: (noise(.45, 400, 6000, -.6) * decay(.45, 11, .012), .6, 3),
    "bell": lambda: (bell(), .95, 5),
    "fight": lambda: (fight(), .8, 4),
    "hiss": lambda: (space(noise(.6, 1800, 8500) * env(.6, [(0, 0), (.42, 1), (.6, 0)]) * (1 + .7 * np.sin(2 * np.pi * 38 * t_(.6)))[:, None] + .5 * rattle(.6, 30), 1, .2), .6, 3),
    "crack": lambda: (space(rattle(.5, 26) * decay(.5, 7) + .8 * noise(.5, 90, 1500, -1) * decay(.5, 12) + .5 * sweep(.5, 420, 90, .5) * decay(.5, 14), 1.2, .2), .8, 3),
    "spit": lambda: (space(sweep(.5, 95, 210, .6) * env(.5, [(0, 0), (.05, 1), (.5, 0)]) * (1 + .6 * np.sin(2 * np.pi * 27 * t_(.5)))[:, None] + .5 * noise(.5, 300, 2500) * decay(.5, 12, .03), 1.4, .25), .75, 3),
    "horn": lambda: (space(noise(.4, 700, 5200) * decay(.4, 28) + sum(a * np.sin(2 * np.pi * f * t_(.4))[:, None] * decay(.4, k) for f, a, k in ((410, .8, 18), (977, .5, 24), (1630, .3, 34))), 1.2, .2), .7, 3),
    "hurt": lambda: (space(sweep(.45, 130, 44, .5) * decay(.45, 9) + .5 * noise(.45, 100, 1300, -1) * decay(.45, 13), .8, .12), .85, 3),
    "roar": lambda: (space(roar(), 5, .5, 2200), .95, 4),
    "gate": lambda: (space(pad(7, [D1, A1, D2, A2], bright=12) * env(7, [(0, 0), (2, 1), (4.6, 1), (7, 0)]) + .5 * noise(7, 35, 500, -1) * env(7, [(0, 0), (1, .8), (4.8, .6), (5, 0), (7, 0)]), 5, .4), .95, 4),
    "strider": lambda: (space((lambda t: (np.sin(2 * np.pi * np.cumsum(62 + 26 * np.sin(np.pi * np.minimum(t / 4, 1)) + 2 * np.sin(2 * np.pi * 4 * t)) / SR) * (1 + .5 * np.sin(2 * np.pi * 31 * t)))[:, None] * np.ones((1, 2)))(t_(4)) * env(4, [(0, 0), (.8, 1), (2.8, .8), (4, 0)]), 7, .8, 1200), .7, 3),
}
for name, make in sounds.items():
    if len(sys.argv) > 2 and name not in sys.argv[2:]:
        continue
    x, peak, q = make()
    save(name, x, peak, q)
    print(name, f"{len(x) / SR:.1f}s")
