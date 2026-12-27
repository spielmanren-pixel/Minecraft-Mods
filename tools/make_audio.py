#!/usr/bin/env python3
"""Synthesises every sound in the mod. Needs numpy and ffmpeg. Usage: make_audio.py <output directory> [names]"""
import json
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


LOOPS = ("wind", "score", "score_storm", "score_dusk", "fight", "boss", "rain", "sand", "hum")


def save(name, x, peak=0.85, q=4, mono=False):
    x = np.broadcast_to(x, (len(x), 2)) if x.shape[1] == 1 else x
    x = x / (np.abs(x).max() + 1e-9) * peak
    fade = min(len(x), 400)
    if name not in LOOPS:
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
    L = 33
    y = np.zeros((L * SR, 2))
    add(y, space(boom(4), 4, .4), 0, .7)
    for i, (at, c) in enumerate([(0.3, [D2, A2, F3, A3]), (4.5, [BB1, F2, D3, A3, D4]), (8.7, [G2, D3, F3, A3, E4]), (12.4, [A1, A2, E3, A3, C4, E4])]):
        add(y, space(pad(5.5, c, bright=8) * env(5.5, [(0, 0), (1.2, 1), (4.3, 1), (5.5, 0)]), 3, .35), at, .6 + .1 * i)
    add(y, noise(16, 150, 6000, -.5) * env(16, [(0, 0), (8, .2), (15.9, 1), (16, 0)]), 0, .5)
    add(y, sweep(16, 45, 900, 3) * env(16, [(0, 0), (15.9, .4), (16, 0)]), 0, .3)
    add(y, space(pad(7, [D2, A2, D3, A3, D4, F4], bright=5) * env(7, [(0, 0), (.6, .8), (4, .5), (7, 0)]), 4, .5), 16.4, .6)
    add(y, space(pad(8, [BB1, F2, D3, A3, D4], bright=4) * env(8, [(0, 0), (2, .7), (5, .6), (8, 0)]), 4, .5), 20.8, .5)
    add(y, space(pad(7, [D2, A2, D3, D3 * 1.2599, A3], bright=4) * env(7, [(0, 0), (2, .8), (4, .6), (7, 0)]), 4, .5), 25.6, .5)
    for i, f in enumerate([D4, A3, F4, E4, C4, D4]):  # the notes from the island again
        t = t_(5)
        add(y, space(((np.sin(2 * np.pi * f * t) + .4 * np.sin(4 * np.pi * f * t) * np.exp(-t * 2)) * np.exp(-t * 1.1) * np.minimum(t / .01, 1))[:, None], 4, .6), 18.4 + 1.6 * i, .2)
    return np.tanh(y)


def farewell():
    """The end of the big one at home, to the tick: it staggers for seven and a half seconds, falls, breaks, and what is left of it rises into the morning."""
    L = 22
    fall, up, title_ = 7.5, 9.8, 11.8
    y = np.zeros((L * SR, 2))
    add(y, space(boom(4, 80, 24, .8), 4, .4), 0, .8)
    add(y, space(pad(7.4, [D1, D2, A2, D2 * 1.0595], bright=9) * env(7.4, [(0, 0), (1.2, .8), (6.2, 1), (7, .15), (7.4, 0)]), 3, .35), 0, .6)
    add(y, noise(7.2, 90, 4200, -.7) * env(7.2, [(0, 0), (4, .15), (6.4, 1), (6.9, 0), (7.2, 0)]), 0, .4)
    for i, at in enumerate((3.1, 4.3, 5.5)):  # the legs, two at a time
        add(y, space(boom(2.8, 90 + 8 * i, 27, .9), 3, .3), at, .6 + .1 * i)
        add(y, space(pad(1.6, [(D3, F3, A3)[i], (D4, F4, A4)[i]], bright=9) * decay(1.6, 2.4, .02), 3, .45), at, .35)
    k = 0
    at = 0.4
    while at < 6.3:  # a pulse that hurries
        add(y, boom(.7, 70, 38, .2), at, .22 + .05 * at)
        at += .62 - .055 * at
        k += 1
    # Nothing at all for half a breath, and then all of it.
    add(y, space(boom(6, 105, 21, 1), 6, .45), fall, 1.25)
    add(y, space(noise(4, 60, 6500, -.8) * decay(4, 1.5), 5, .4), fall, .7)
    add(y, space(pad(4.4, [D1, D2, A2, D3], bright=6) * env(4.4, [(0, 0), (.1, 1), (2.4, .35), (4.4, 0)]), 5, .5), fall, .6)
    third = D3 * 1.2599
    add(y, space(pad(4.2, [G2, D3, G2 * 2, G2 * 2.5198, D4], bright=6) * env(4.2, [(0, 0), (1.4, .9), (3.2, .9), (4.2, 0)]), 4, .5), up - .4, .5)
    add(y, space(pad(9.4, [D2, A2, D3, third, A3, D4, third * 2, A4], bright=7) * env(9.4, [(0, 0), (.25, 1), (3.5, .8), (6, .4), (9.4, 0)]), 5, .5), title_, .8)
    add(y, space(boom(4, 95, 27, .5), 4, .4), title_, .8)
    for at, f, g in ((fall + .1, D3, .5), (up, D4, .22), (up + .7, A4, .2), (up + 1.35, D4 * 1.2599, .2), (title_, D3, .45), (title_ + 1.6, A3, .3), (title_ + 3.2, D4, .3), (title_ + 4.8, third * 2, .22), (title_ + 6, D4, .2)):  # bells
        t = t_(5)
        b = sum(a * np.exp(-t * d) * np.sin(2 * np.pi * f * r * t) for r, a, d in ((1, 1, .8), (2, .6, 1.3), (2.4, .35, 1.9), (3.01, .3, 2.6), (4.2, .15, 4)))
        add(y, space((b * np.minimum(t / .003, 1))[:, None], 5, .5), at, g)
    return np.tanh(1.1 * y) * env(L, [(0, 1), (19.5, 1), (22, 0)])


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


def stereo(x):
    return np.broadcast_to(x, (len(x), 2)).copy()


def pan(x, a, b):
    """Moves a sound from one side (-1) to the other (1)."""
    p = np.linspace(a, b, len(x))[:, None] * .5 + .5
    x = x.mean(1, keepdims=True)
    return np.concatenate([x * np.sqrt(1 - p), x * np.sqrt(p)], 1) * 1.4


def gust(sec, peak, lo, hi, way=1):
    """Air parting round something big: the pitch falls as it goes by."""
    y = np.zeros((int(sec * SR), 2))
    for k, (a, b) in enumerate(((lo, hi), (lo * .5, hi * .35))):
        y += noise(sec, a, b, -.5) * env(sec, [(0, 0), (peak * .6, .25), (peak, 1), (peak + (sec - peak) * .35, .35), (sec, 0)]) * (1 if k == 0 else .9)
    return pan(y, -.8 * way, .8 * way)


def creak(sec=1.9):
    """Timber giving way: stick and slip, faster and faster, then the break."""
    y = np.zeros((int(sec * SR), 2))
    at, gap = .02, .06
    while at < sec * .72:
        f = 180 + 260 * at + 60 * rng.random()
        g = sum(a * np.sin(2 * np.pi * f * r * t_(.09))[:, None] for r, a in ((1, 1), (2.3, .6), (3.9, .4))) * decay(.09, 55, .001)
        add(y, g + .4 * noise(.09, 600, 5000) * decay(.09, 80), at, .25 + .5 * at / sec)
        at += gap * (.6 + .8 * rng.random())
        gap = max(.014, gap * .955)
    add(y, noise(.4, 200, 7000, -.4) * decay(.4, 14), sec * .74, 1.2)
    add(y, rattle(.4, 40) * decay(.4, 6), sec * .75, .7)
    return y


def rip():
    """Turf and stone pulled out by the roots."""
    y = noise(1.5, 60, 2600, -1) * env(1.5, [(0, 0), (.08, .8), (.35, 1), (.8, .3), (1.5, 0)]) * (1 + .8 * noise(1.5, 12, 60))
    for i in range(16):
        add(y, noise(.12, 200, 4500, -.6) * decay(.12, 40), .05 + rng.random() * .9, .5 * rng.random())
    return y + .5 * sweep(1.5, 90, 38) * decay(1.5, 4, .02)


def flap(sec=1.5):
    """Heavy cloth in a hard wind."""
    y = np.zeros((int(sec * SR), 2))
    at = .02
    while at < sec - .2:
        g = .4 + .6 * rng.random()
        add(y, pan(noise(.16, 90, 1500, -1) * decay(.16, 26, .012), rng.random() - .5, rng.random() - .5), at, g)
        add(y, noise(.05, 1200, 5000) * decay(.05, 90), at + .012, .18 * g)
        at += .07 + .1 * rng.random()
    return y * env(sec, [(0, .5), (sec * .4, 1), (sec, .1)])


def thunder():
    y = np.zeros((int(5.5 * SR), 2))
    for i in range(9):
        add(y, noise(.3, 500 + 900 * rng.random(), 11000) * decay(.3, 22), .22 * rng.random() ** 2 * 3, .9 * rng.random())
    for i in range(14):
        add(y, noise(1.8, 25, 380 + 300 * rng.random(), -1.4) * decay(1.8, 2.4, .03), .1 + 3 * rng.random() ** 1.5, 1.1 * rng.random())
    return space(np.tanh(y * 1.4), 4, .35, 2500)


def toll():
    """The bell heard from inside the canyon, with the ground joining in."""
    b = bell()
    y = np.zeros((int(9 * SR), 2))
    add(y, b, 0, 1)
    add(y, boom(4, 62, 24, .35), .01, .6 * np.abs(b).max())
    return y


def answer():
    """A great many small throats, near and far, starting at once."""
    y = np.zeros((int(4.2 * SR), 2))
    for i in range(46):
        n = .25 + .35 * rng.random()
        t = t_(n)
        f = 260 + 700 * rng.random()
        v = np.sin(2 * np.pi * f * t * (1 + .5 * t / n) + 2.4 * np.sin(2 * np.pi * (30 + 30 * rng.random()) * t))[:, None] * decay(n, 6, .03)
        far = rng.random()
        add(y, pan(v * (1 - .5 * far) + .4 * rattle(n, 45), 2 * rng.random() - 1, 2 * rng.random() - 1), .2 + 2.9 * rng.random() ** 1.6, .35 * (1.1 - far))
    add(y, noise(4.2, 40, 260, -1) * env(4.2, [(0, 0), (.8, 1), (3, .6), (4.2, 0)]), 0, .5)
    return space(y, 4, .5, 3000)


def stride():
    """One foot of something the size of a church."""
    y = np.zeros((int(2.6 * SR), 2))
    add(y, boom(2.4, 74, 22, .7), .0, 1)
    for i in range(18):
        add(y, noise(.2, 200, 2400, -.8) * decay(.2, 28), .05 + .9 * rng.random(), .3 * rng.random())
    return space(y, 2.5, .25, 1600)


def groan():
    t = t_(5.5)
    f = 74 * np.exp(-t * .28) + 4 * np.sin(2 * np.pi * 3.1 * t)
    ph = 2 * np.pi * np.cumsum(f) / SR
    v = sum(np.sin(ph * h + .9 * np.sin(ph * .5)) / h ** .9 for h in range(1, 12)) * (1 + .5 * np.sin(2 * np.pi * (19 - 2 * t) * t))
    y = np.tanh(v * .45)[:, None] * np.ones((1, 2)) + .5 * noise(5.5, 70, 1500, -1)
    return space(y * env(5.5, [(0, 0), (.3, 1), (2.6, .7), (5.5, 0)]), 5, .5, 1800)


def collapse():
    y = np.zeros((int(5.5 * SR), 2))
    for at, g in ((.0, .7), (.28, .8), (.6, 1.2), (.95, .7)):
        add(y, boom(3, 100 - 30 * at, 23, 1), at, g)
    for i in range(70):
        n = .15 + .35 * rng.random()
        add(y, pan(noise(n, 80, 900 + 2600 * rng.random(), -1) * decay(n, 14), 2 * rng.random() - 1, 0), .1 + 3.8 * rng.random() ** 1.8, .5 * rng.random())
    return space(np.tanh(y), 3.5, .28, 2600)


def lock():
    """Two very large stones meeting exactly."""
    n = 2.2
    y = .8 * boom(n, 88, 31, .3) + .5 * noise(n, 200, 3000, -.7) * decay(n, 22)
    for r, a, k in ((1, .5, 2.6), (1.51, .35, 3.4), (2.27, .22, 5), (3.6, .12, 8)):
        y = y + a * np.sin(2 * np.pi * 147 * r * t_(n))[:, None] * decay(n, k)
    return space(y, 3, .35)


def plunge():
    """Going under: everything is dragged down in pitch and shut off behind."""
    y = sweep(4, 420, 24, .45) * env(4, [(0, 0), (.05, 1), (1.2, .7), (4, 0)]) + .6 * noise(4, 60, 5000, -.8) * env(4, [(0, 0), (.1, 1), (.9, .3), (4, 0)])
    return space(stereo(y), 5, .5, 1600)


def swallow():
    """All of it stops, and then the silence rings a little."""
    y = np.zeros((int(5 * SR), 2))
    add(y, noise(.5, 100, 8000) * env(.5, [(0, 0), (.46, 1), (.5, 0)]), 0, .7)
    add(y, sweep(.5, 60, 500, 2) * env(.5, [(0, 0), (.47, 1), (.5, 0)]), 0, .5)
    add(y, boom(4, 70, 21, .2), .5, 1)
    add(y, pad(4.4, [A4, D5, D5 * 1.5], bright=2) * env(4.4, [(0, 0), (.3, 1), (4.4, 0)]), .55, .12)
    return space(y, 5, .4, 2500)


def title():
    y = np.zeros((int(6 * SR), 2))
    add(y, boom(4, 78, 26, .25), 0, .8)
    add(y, bell()[:int(6 * SR)], 0, .5)
    add(y, pad(6, [D2, A2, D3], bright=6) * env(6, [(0, 0), (.8, 1), (3, .7), (6, 0)]), 0, .35)
    return space(y, 4, .3, 2600)


def lift():
    """Weight leaving the ground."""
    y = sweep(2.6, 38, 118, .8) * env(2.6, [(0, 0), (.7, 1), (2.6, 0)]) + .5 * noise(2.6, 60, 900, -1) * env(2.6, [(0, 0), (.5, 1), (2.6, 0)])
    y = stereo(y)
    for i in range(22):
        add(y, noise(.08, 700, 5000) * decay(.08, 60), rng.random() * 2, .14 * rng.random())
    return space(y, 3, .4)


def ember():
    y = .4 * noise(3.2, 1800, 9000) * decay(3.2, 1.6, .02)
    for i in range(60):
        add(y, noise(.02, 1500, 9000) * decay(.02, 260, .0004), 3 * rng.random() ** 1.7, .7 * rng.random())
    return y


def blast():
    y = np.zeros((int(1.8 * SR), 2))
    add(y, boom(1.7, 150, 34, 1), 0, 1)
    for i in range(20):  # wet pieces landing
        add(y, noise(.09, 300, 3200, -.8) * decay(.09, 50, .004), .12 + .8 * rng.random(), .4 * rng.random())
    return space(np.tanh(y * 1.5), 1.6, .2)


def fuse():
    """Rising bubbles in something about to split."""
    y = np.zeros((int(1.0 * SR), 2))
    at = .01
    while at < .92:
        f = 180 + 700 * at ** 1.5
        n = .05
        add(y, sweep(n, f, f * 1.9) * decay(n, 60, .003), at, .5 + .5 * at)
        at += .075 - .05 * at
    return y + .3 * noise(1, 900, 5000) * env(1, [(0, 0), (.9, 1), (1, 0)])


def screech():
    n = .75
    t = t_(n)
    f = 900 + 700 * np.sin(np.pi * t / n) - 250 * t / n
    v = np.sin(2 * np.pi * np.cumsum(f) / SR + 3.2 * np.sin(2 * np.pi * 71 * t)) + .5 * np.sin(4 * np.pi * np.cumsum(f) / SR)
    return space((v[:, None] * .6 + .5 * noise(n, 1500, 7000)) * env(n, [(0, 0), (.06, 1), (.5, .8), (n, 0)]), 2.2, .35, 5000)


def chime(notes, gap, sec=3, soft=.02):
    y = np.zeros((int(sec * SR), 2))
    for i, f in enumerate(notes):
        t = t_(sec)
        n = (np.sin(2 * np.pi * f * t) + .35 * np.sin(2 * np.pi * f * 2.76 * t) * np.exp(-t * 5) + .2 * np.sin(2 * np.pi * f * 2 * t)) * np.minimum(t / soft, 1) * np.exp(-t * 2)
        add(y, n[:, None], i * gap, .6)
    return space(y, 4, .45)


def musicbox():
    """A few notes everybody half remembers, a little out of tune."""
    y = np.zeros((int(4 * SR), 2))
    for f, at in ((G2 * 4, 0), (A3 * 2, .28), (D5, .56), (C4 * 2.004, .98), (A3 * 1.996, 1.4), (F4, 1.82)):
        t = t_(2)
        add(y, ((np.sin(2 * np.pi * f * t) + .5 * np.sin(2 * np.pi * f * 3.93 * t) * np.exp(-t * 14)) * np.exp(-t * 3.4))[:, None], at, .5)
    return space(y, 3.5, .45)


def hum():
    y = pad(9, [D4, A4, D5 * 1.003], bright=3, detune=.008)
    return loopable(y * (.7 + .3 * np.sin(2 * np.pi * t_(9) / 3))[:, None], 3)


def rain():
    y = .5 * noise(17, 500, 9000, -.5) + .35 * noise(17, 120, 900, -1)
    for i in range(1500):
        add(y, pan(noise(.02, 900 + 2500 * rng.random(), 8000) * decay(.02, 260, .0005), 2 * rng.random() - 1, 0), rng.random() * 16.9, .25 * rng.random() ** 2)
    return loopable(y)


def sand():
    x = noise(21, 1400, 9000, -.4) * (.35 + .65 * noise(21, .05, .8, 0)[:, :1] ** 2) + .6 * noise(21, 110, 700, -1)
    return loopable(x)


def score_storm():
    """The same harmony with the floor taken out, for the stacks in the rain."""
    L = 58
    y = np.zeros(((L + 6) * SR, 2))
    for i, c in enumerate([[D2, F3, A3], [C2, E3, G2 * 2], [BB1, D3, F3], [BB1, D3, G2 * 2, A3]]):
        add(y, pad(18, c, bright=4, detune=.007) * env(18, [(0, 0), (5, 1), (12, 1), (18, 0)]), i * 14.5, .5)
    for i in range(29):
        f = [D3, A3, F3, D3, C4, A3, E3, F3][i % 8]
        t = t_(2.4)
        add(y, space(((np.sin(2 * np.pi * f * t) + .4 * np.sin(4 * np.pi * f * t)) * np.exp(-t * 3) * np.minimum(t / .008, 1))[:, None], 3, .5), 1 + i * 2 + .05 * rng.random(), .16)
    return loopable(y[:(L + 5) * SR], 5)


def score_dusk():
    """What is left of it once the sun goes: two notes that do not agree, and a bell under water."""
    L = 52
    y = np.zeros(((L + 6) * SR, 2))
    for i, c in enumerate([[D1 * 2, A2, D3 * 1.0595], [D1 * 2, F2, C4 * .5, E3], [BB1, F2, E3], [A1, E3, F3]]):
        add(y, pad(17, c, bright=6, detune=.01) * env(17, [(0, 0), (6, 1), (11, 1), (17, 0)]), i * 13, .5)
    low = bell()
    for i in range(5):
        x = np.interp(np.arange(0, len(low), .5), np.arange(len(low)), low[:, 0])[:, None]
        add(y, x[:int(12 * SR)] * decay(12, .25), 3 + i * 10.4, .22 / np.abs(low).max())
    return loopable(y[:(L + 5) * SR], 5)


def boss():
    """Slow and enormous: 84 to the minute, sixteen bars that loop."""
    beat = 60 / 84
    L = beat * 64
    y = np.zeros((int(L * SR), 2))
    big, mid = space(boom(1.4, 84, 30, .5), 1.4, .18), space(boom(.7, 128, 62, .6), .7, .12)
    tick = [noise(.1, 1800, 8000) * decay(.1, 55), rattle(.15, 45)]
    roots = [D2, D2, BB1, BB1, C2, C2, A1, A1]
    for bar in range(16):
        b0 = bar * 4
        for step, g in ((0, 1), (.75, .5), (2, .85), (2.75, .45), (3.5, .6)):
            add(y, big if step in (0, 2) else mid, (b0 + step) * beat + .006 * rng.random(), .75 * g)
        if bar % 4 == 3:
            for k in range(6):
                add(y, mid, (b0 + 2.5 + k * .25) * beat, .3 + .07 * k)
        for k in range(16):
            add(y, tick[k % 2], (b0 + k * .25) * beat + .004 * rng.random(), .05 + .07 * (k % 4 == 2))
        r = roots[bar // 2]
        for k in range(8):
            n = pad(beat * .46, [r, r * 2, r * 3.0], bright=11, voices=3) * decay(beat * .46, 5, .01)
            add(y, n, (b0 + k * .5) * beat, .3 if k % 2 == 0 else .2)
        if bar % 2 == 0:  # horns
            ln = min(beat * 7.6, L - b0 * beat)
            c = [r * 2, r * 3, r * 4, r * (4.757 if bar % 8 < 4 else 5.04)]
            add(y, np.tanh(1.6 * pad(ln, c, bright=10, detune=.006)) * env(ln, [(0, 0), (.5, .7), (ln * .7, 1), (ln, 0)]), b0 * beat, .3)
    b = bell()[:int(5 * SR)]
    for bar in (0, 8):
        add(y, b, bar * 4 * beat, .4 / np.abs(b).max())
    return np.tanh(y * .9)


sounds = {
    "opening": lambda: (opening(), .95, 5), "score": lambda: (score(), .7, 4), "finale": lambda: (finale(), .95, 5), "farewell": lambda: (farewell(), .95, 5), "wind": lambda: (wind(), .8, 3),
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
    "creak": lambda: (space(creak(), 2, .3), .85, 3), "rip": lambda: (space(rip(), 2.2, .3), .9, 3), "flap": lambda: (flap(), .7, 3),
    "whoosh": lambda: (gust(1.7, .75, 160, 3600), .85, 3), "meteor": lambda: (space(gust(3.6, 2.6, 90, 5200) + .4 * stereo(sweep(3.6, 1100, 130, 1.3) * env(3.6, [(0, 0), (2.6, 1), (3.6, 0)])), 2.5, .25), .9, 3),
    "thunder": lambda: (thunder(), .95, 4), "plunge": lambda: (plunge(), .95, 4), "swallow": lambda: (swallow(), .95, 4), "title": lambda: (title(), .9, 4),
    "rise": lambda: (space(flap(1.1) * .8 + .5 * noise(1.1, 300, 2600, -.6) * env(1.1, [(0, 0), (.35, 1), (.6, .2), (1.1, 0)]), 1.2, .2), .7, 3), "ember": lambda: (space(ember(), 1.5, .15), .6, 3),
    "lift": lambda: (lift(), .9, 3), "toll": lambda: (toll(), .97, 5), "answer": lambda: (answer(), .85, 3), "stride": lambda: (stride(), .95, 4), "groan": lambda: (groan(), .95, 4),
    "collapse": lambda: (collapse(), .97, 4), "lock": lambda: (lock(), .9, 4), "blast": lambda: (blast(), .95, 3), "fuse": lambda: (space(fuse(), 1, .15), .7, 3), "screech": lambda: (screech(), .7, 3),
    "charge": lambda: (space(sweep(.35, 120, 620, 1.4) * env(.35, [(0, 0), (.28, 1), (.35, 0)]) + .3 * noise(.35, 1500, 7000) * env(.35, [(0, 0), (.3, 1), (.35, 0)]), 1, .25), .6, 3),
    "dodge": lambda: (space(gust(.8, .22, 300, 6000) + .3 * chime([D5 * 1.5], 0, .8)[:int(.8 * SR)], 2.2, .4), .8, 3),
    "earn": lambda: (chime([D3, A3, D4, F4, A4], .11, 4), .8, 4), "find": lambda: (musicbox(), .75, 4), "help": lambda: (chime([A3, D4, A4], .09, 2.5), .75, 3),
    "hum": lambda: (hum(), .5, 3), "rain": lambda: (rain(), .7, 3), "sand": lambda: (sand(), .7, 3), "score_storm": lambda: (score_storm(), .7, 4), "score_dusk": lambda: (score_dusk(), .75, 4),
    "boss": lambda: (boss(), .85, 4),
}
RECORDED = {n for n, e in json.loads((out.parent / "sounds.json").read_text()).items() if e["sounds"][0]["name"].endswith("_1")} | {"rain", "wind", "sand"}
for name, make in sounds.items():
    if name in RECORDED:
        continue
    if len(sys.argv) > 2 and name not in sys.argv[2:]:
        continue
    x, peak, q = make()
    save(name, x, peak, q)
    print(name, f"{len(x) / SR:.1f}s")

# The list the game reads. Anything long is streamed instead of being unpacked into memory. What make_effects.py has recorded stays.
book = json.loads((out.parent / "sounds.json").read_text())
book.update({n: {"sounds": [{"name": f"bellbreaker:{n}", "stream": n in LOOPS or n in ("opening", "finale", "farewell")}]} for n in sounds if n not in RECORDED})
(out.parent / "sounds.json").write_text(json.dumps(dict(sorted(book.items())), indent=1) + "\n")
