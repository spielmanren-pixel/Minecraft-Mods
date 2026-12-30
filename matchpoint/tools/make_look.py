#!/usr/bin/env python3
"""Makes everything the mod's screens are drawn with: its letters, its icons, and the round corners, rings, shadows and
glows. Run it only to change how those look; what it makes is part of the mod already.

python3 make_look.py <folder with the @fontsource/rubik, @fontsource/noto-sans-symbols-2 and lucide-static packages>
"""
import glob, json, math, os, sys
from fontTools import subset
from fontTools.merge import Merger
from fontTools.pens.transformPen import TransformPen
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.ttLib import TTFont
from PIL import Image, ImageFilter
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, '../src/client/resources/assets/matchpoint')
JAVA = os.path.join(HERE, '../src/client/java/dev/matchpoint/client/Glyph.java')
SRC = sys.argv[1]
os.makedirs(ASSETS + '/font', exist_ok=True)
os.makedirs(ASSETS + '/textures/look', exist_ok=True)

LETTERS = list(range(0x20, 0x7F)) + list(range(0xA0, 0x180)) + [0x2013, 0x2014, 0x2018, 0x2019, 0x201C, 0x201D, 0x2022, 0x2026, 0x20AC, 0x2122]
SYMBOLS = [0x2605, 0x2606, 0x2764, 0x2665, 0x2714, 0x2718, 0x2620, 0x25BC, 0x25B2, 0x25B6, 0x25A0, 0x25CE, 0x25C6, 0x25CF, 0x2744, 0x2726, 0x26A1, 0x265A]
ICONS = """house swords sparkles trophy users map settings-2 sliders-horizontal crown search x check chevron-right chevron-left chevron-down
chevron-up play pause square rotate-ccw undo-2 plus minus pencil trash-2 copy clipboard-paste heart star clock timer eye eye-off shield zap
flame gift dice-5 vote party-popper bot bed package shirt volume-2 volume-x palette keyboard bell info lock medal target skull flag map-pin
refresh-cw skip-forward skip-back fast-forward rewind camera video bookmark save share-2 sun moon cloud wand-sparkles user message-circle
chart-no-axes-column shuffle wind circle-question-mark arrow-right arrow-left hand footprints coins gem list globe ban backpack hourglass film
chevrons-left user-plus door-open log-out crosshair sword scroll-text badge-check calendar rocket gamepad-2 paw-print layers mouse-pointer-click circle
gauge activity tag ghost hard-hat image repeat trending-up trending-down thumbs-up thumbs-down compass monitor mouse-pointer-2 circle-dot triangle-alert""".split()
# Signs that the game's messages use, drawn as icons.
AS_ICONS = {0x2694: 'swords', 0x2691: 'flag'}


def find(pattern):
    return glob.glob(os.path.join(SRC, '**', pattern), recursive=True)[0]


def small(font, codes, out):
    options = subset.Options()
    options.layout_features = []
    options.name_IDs = [0, 1, 2, 3, 4, 5, 6, 13, 14]
    options.notdef_outline = True
    s = subset.Subsetter(options)
    s.populate(unicodes=codes)
    s.subset(font)
    font.flavor = None
    font.save(out)


def rubik(weight, name):
    parts = []
    for part in ('latin', 'latin-ext'):
        font = TTFont(find(f'rubik-{part}-{weight}-normal.woff2'))
        for table in ('GPOS', 'GSUB', 'GDEF', 'STAT', 'DSIG'):
            if table in font:
                del font[table]
        font.flavor = None
        path = f'/tmp/{name}-{part}.ttf'
        font.save(path)
        parts.append(path)
    small(Merger().merge(parts), LETTERS, f'{ASSETS}/font/{name}.ttf')


for weight, name in ((400, 'rubik_regular'), (500, 'rubik_medium'), (700, 'rubik_bold'), (800, 'rubik_black')):
    rubik(weight, name)
small(TTFont(find('noto-sans-symbols-2-symbols-400-normal.woff2')), SYMBOLS, f'{ASSETS}/font/signs.ttf')
points = json.load(open(find('codepoints.json')))
icons = TTFont(find('lucide.ttf'))
for table in ('GPOS', 'GSUB', 'GDEF'):
    if table in icons:
        del icons[table]
cmap = icons.getBestCmap()
# An icon stands on the line. As a sign between letters it has to have its middle where theirs is.
glyphs, em = icons.getGlyphSet(), icons['head'].unitsPerEm
order = list(icons.getGlyphOrder())
for sign, icon in AS_ICONS.items():
    old, pen = cmap[points[icon]], TTGlyphPen(None)
    glyphs[old].draw(TransformPen(pen, (0.94, 0, 0, 0.94, em * 0.03, em * (0.35 - 0.5 * 0.94))))
    icons['glyf'][f'sign{sign:x}'] = pen.glyph()
    icons['hmtx'][f'sign{sign:x}'] = (icons['hmtx'][old][0], 0)
    order.append(f'sign{sign:x}')
icons.setGlyphOrder(order)
for table in icons['cmap'].tables:
    for sign in AS_ICONS:
        table.cmap[sign] = f'sign{sign:x}'
# Where each picture begins has to be what the file says, or it's drawn too far to the left.
for glyph in icons.getGlyphOrder():
    wide, _ = icons['hmtx'][glyph]
    icons['hmtx'][glyph] = (wide, getattr(icons['glyf'][glyph], 'xMin', 0) or 0)
small(icons, [points[i] for i in ICONS] + list(AS_ICONS), f'{ASSETS}/font/icons.ttf')

# One file for every size of letter at every size of the interface, so each letter is made exactly as big as it's shown.
FACES = {'small': ('regular', 8), 'label': ('medium', 8), 'body': ('regular', 9), 'strong': ('medium', 9), 'title': ('bold', 12), 'head': ('bold', 18), 'hero': ('black', 30), 'huge': ('black', 48)}
for face, (weight, size) in FACES.items():
    for scale in range(1, 9):
        providers = [{'type': 'ttf', 'file': f'matchpoint:{file}.ttf', 'shift': [0.0, 0.0], 'size': float(size), 'oversample': float(scale)} for file in (f'rubik_{weight}', 'signs', 'icons')]
        json.dump({'providers': providers}, open(f'{ASSETS}/font/{face}_{scale}.json', 'w'))

with open(JAVA, 'w') as f:
    f.write('package dev.matchpoint.client;\n\n/** The icons in the mod\'s own letters. Made by tools/make_look.py. */\nfinal class Glyph {\n\tstatic final String ')
    f.write(',\n\t\t'.join(f"{i.upper().replace('-', '_')} = \"\\u{points[i]:04x}\"" for i in ICONS))
    f.write(';\n\n\tprivate Glyph() {\n\t}\n}\n')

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
