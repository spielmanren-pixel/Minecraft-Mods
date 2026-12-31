"""Draws the shapes that the panel is made of: python3 make_look.py"""
import json
import os

import numpy as np
from PIL import Image, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, '../src/client/resources/assets/matchpoint')
os.makedirs(ASSETS + '/textures/look', exist_ok=True)

# Shapes: quarters of circles for every radius up to 48 pixels. In five squares next to each other: filled, rings of
# one, two and three pixels, and the corner that's left around a circle. Draw.java knows the same order.
N, CELL = 48, 256


def quarter(radius, inner=0.0, over=8):
    size = radius * over
    y, x = np.mgrid[0:size, 0:size]
    d = np.hypot(size - x - 0.5, size - y - 0.5) / over
    hit = (d <= radius) & (d >= inner)
    return hit.reshape(radius, over, radius, over).mean(axis=(1, 3))


places, x, y, row = {}, 0, 0, 0
for r in range(N, 0, -1):
    if x + r > CELL:
        x, y, row = 0, y + row + 1, 0
    places[r] = (x, y)
    x += r + 1
    row = max(row, r)
sheet = np.zeros((512, 1024))
for r, (px, py) in places.items():
    for i, picture in enumerate([quarter(r), quarter(r, r - 1), quarter(r, r - 2), quarter(r, r - 3), 1 - quarter(r)]):
        ox, oy = i % 4 * CELL, i // 4 * CELL
        sheet[oy + py:oy + py + r, ox + px:ox + px + r] = picture
# And one square that's all white, for everything that's just a color.
sheet[504:512, 1016:1024] = 1
image = np.dstack([np.full_like(sheet, 255)] * 3 + [np.round(sheet * 255)]).astype(np.uint8)
Image.fromarray(image, 'RGBA').save(f'{ASSETS}/textures/look/shapes.png', optimize=True)

# Soft things, stretched as needed: a glow, a shadow with round corners, light that fades to one side, and a shine.
soft = np.zeros((256, 256))
y, x = np.mgrid[0:126, 0:126]
d = np.clip(np.hypot(x - 62.5, y - 62.5) / 62.5, 0, 1)
soft[1:127, 1:127] = (1 - d) ** 2 * (1 + 2 * d) * 0.999
block = Image.new('L', (126, 126), 0)
block.paste(255, (32, 32, 94, 94))
soft[1:127, 129:255] = np.asarray(block.filter(ImageFilter.GaussianBlur(11))) / 255
ramp = np.linspace(0, 1, 126)
soft[129:159, 0:128] = np.concatenate([[0], ramp * ramp * (3 - 2 * ramp), [1]])[None, :]
shine = np.exp(-((np.arange(128) - 63.5) / 20) ** 2)
shine[[0, 1, -1, -2]] = 0
soft[161:191, 0:128] = shine[None, :]
# Across a line: soft at its edges, so it's smooth in any direction.
line = np.clip((32 - np.abs(np.arange(64) - 31.5)) / 16, 0, 1)
line[[0, -1]] = 0
soft[193:223, 0:64] = line[None, :]
image = np.dstack([np.full_like(soft, 255)] * 3 + [np.round(soft * 255)]).astype(np.uint8)
Image.fromarray(image, 'RGBA').save(f'{ASSETS}/textures/look/soft.png', optimize=True)
json.dump({'texture': {'blur': True, 'clamp': True}}, open(f'{ASSETS}/textures/look/soft.png.mcmeta', 'w'))
print('Made the letters, icons and shapes.')
