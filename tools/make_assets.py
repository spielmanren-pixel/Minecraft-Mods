#!/usr/bin/env python3
"""Regenerates every texture, sound and JSON file in src/main/resources (except fabric.mod.json).

Needs Pillow and ffmpeg.
"""
import json
import math
import pathlib
import random
import re
import shutil
import subprocess

from PIL import Image, ImageDraw

MOD = "gravitygauntlet"
ROOT = pathlib.Path(__file__).resolve().parent.parent / "src/main/resources"
ASSETS = ROOT / f"assets/{MOD}"
DATA = ROOT / f"data/{MOD}"
PALETTE = {
    ".": None, "k": "#1b1622", "K": "#3a3344", "w": "#ffffff", "W": "#d7dbe6", "s": "#a3a9bd", "S": "#6d7389",
    "y": "#ffe15a", "Y": "#f2a922", "c": "#4de3ff", "v": "#9a5cff", "V": "#5a2fb0", "P": "#6b3fc4",
}
random.seed(7)


def rgba(value):
    return tuple(int(value[i:i + 2], 16) for i in (1, 3, 5)) + (255,)


def save(image, path):
    path = ASSETS / "textures" / path
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path)


def write(path, content):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(content, indent="\t", ensure_ascii=False) + "\n", encoding="utf-8")


# ---------------------------------------------------------------- inventory icon

GAUNTLET = """
................
...kk.kk.kk.....
..kWskWskWsk....
..kssksskssk.kk.
..kSskSskSskkWsk
..kSSkSSkSSkkssk
..kWWWWWWWWkkSsk
..ksskkkkssskSk.
..kskvccvksssk..
..kskcwwckssk...
..kskvccvkssk...
..kSskkkkssSk...
...kSSSSSSSk....
...kYyYyYyYk....
...kPPPPPPPk....
....kkkkkkk.....
"""
rows = GAUNTLET.strip("\n").split("\n")
icon = Image.new("RGBA", (16, 16))
for y, row in enumerate(rows):
    for x, char in enumerate(row):
        if PALETTE[char]:
            icon.putpixel((x, y), rgba(PALETTE[char]))
save(icon, "item/gravity_gauntlet.png")


def mod_icon():
    size = 128
    image = Image.new("RGBA", (size, size), rgba("#0d0a16"))
    for y in range(size):
        for x in range(size):
            dx, dy = (x - 63.5) / 63.5, (y - 63.5) / 63.5
            r = math.hypot(dx, dy)
            swirl = 0.5 + 0.5 * math.sin(math.atan2(dy, dx) * 2 + r * 9)
            glow = max(0.0, 1.0 - r) ** 1.4 * (0.45 + 0.55 * swirl)
            image.putpixel((x, y), (int(13 + 150 * glow), int(10 + 80 * glow), int(22 + 230 * glow), 255))
    image.alpha_composite(icon.resize((112, 112), Image.NEAREST), (8, 8))
    return image


mod_icon().save(ASSETS / "icon.png")

# ---------------------------------------------------------------- the glove in hand

# One 32x32 sheet of four 16x16 materials; every box face samples a piece its own size, so pixels stay square.
TILES = {"steel": (0, 0, "#a9b0c6", 9), "dark": (16, 0, "#3b3448", 5), "gold": (0, 16, "#eeb02c", 12), "glow": (16, 16, "#7fe9ff", 0)}
sheet = Image.new("RGBA", (32, 32))
for name, (ox, oy, base, noise) in TILES.items():
    r, g, b, _ = rgba(base)
    for y in range(16):
        for x in range(16):
            n = random.randint(-noise, noise)
            if name == "steel":
                n += 14 if (x + y) % 7 == 0 else 0
                n -= y * 2
            if name == "dark":
                n += 8 if y % 4 == 0 else 0
            if name == "glow":
                d = max(abs(x - 1.5), abs(y - 1.5))
                n = 60 - int(d * 34)
            sheet.putpixel((ox + x, oy + y), tuple(max(0, min(255, c + n)) for c in (r, g, b)) + (255,))
save(sheet, "item/gauntlet_3d.png")


def box(start, end, tile, glow=0, tilt=None):
    ox, oy, _, _ = TILES[tile]
    (x0, y0, z0), (x1, y1, z1) = start, end
    w, h, d = x1 - x0, y1 - y0, z1 - z0

    def face(fw, fh):
        # UVs run from 0 to 16 over the whole 32 pixel sheet.
        return {"uv": [ox / 2, oy / 2, ox / 2 + min(16, fw) / 2, oy / 2 + min(16, fh) / 2], "texture": "#sheet"}

    element = {
        "from": start, "to": end,
        "faces": {"north": face(w, h), "south": face(w, h), "east": face(d, h), "west": face(d, h), "up": face(w, d), "down": face(w, d)},
    }
    if glow:
        element |= {"light_emission": glow, "shade": False}
    if tilt:
        element["rotation"] = {"origin": tilt[0], "axis": "x", "angle": round(tilt[1], 2)}
    return element


POSES = 11


def finger(x, y, z, width, lengths, bend, curl):
    """Two boxes hinged at the knuckle and at the middle joint. Angles are degrees, negative curls inwards."""
    first, second = lengths
    r = math.radians(bend)
    joint = [round(x + width / 2, 3), round(y + math.sin(r) * first, 3), round(z - math.cos(r) * first, 3)]
    jx, jy, jz = joint
    knuckle = [x + width / 2, y, z]
    return [
        box([x, y - 1.3, z - first], [x + width, y + 1.3, z + 0.6], "steel", tilt=(knuckle, bend)),
        box([x + 0.3, y + 1.3, z - first + 0.8], [x + width - 0.3, y + 1.7, z - 0.4], "gold", tilt=(knuckle, bend)),
        box([x + 0.1, jy - 1.05, jz - second], [x + width - 0.1, jy + 1.05, jz + 0.5], "dark", tilt=(joint, bend + curl)),
        box([x + 0.35, jy - 0.7, jz - second - 0.25], [x + width - 0.35, jy + 0.7, jz - second + 0.4], "glow", 12, tilt=(joint, bend + curl)),
    ]


def glove(closed):
    """0 is an open palm, 1 is a fist."""
    elements = [
        box([4, 4, 11.1], [12, 12, 17.7], "dark"),
        box([3.5, 3.5, 11], [12.5, 12.5, 12.5], "gold"),
        box([3.5, 3.5, 16.5], [12.5, 12.5, 18], "gold"),
        box([4.5, 5, 4.5], [11.5, 11, 11], "steel"),
        box([5, 11, 5], [11, 11.6, 10.5], "dark"),
        box([6.5, 11.6, 6.2], [9.5, 12.4, 9.2], "glow", 15),
        box([6, 11.4, 5.7], [10, 11.9, 9.7], "gold"),
    ]
    for i in range(4):
        # The outer fingers lag behind a little, like a real hand.
        curl = min(1.0, max(0.0, closed * 1.12 - i * 0.04))
        length = (2.9, 2.8) if i in (1, 2) else (2.6, 2.4)
        elements += finger(4.35 + i * 1.88, 9.2, 4.4, 1.6, length, 16 - 42 * curl, -14 - 92 * curl)
    elements += finger(2.7, 6.4, 7.4, 1.7, (3.0, 2.4), 6 - 20 * closed, -4 - 62 * closed)
    return elements


for pose in range(POSES):
    write(ASSETS / f"models/item/gauntlet_{pose}.json", {
        "texture_size": [32, 32],
        "textures": {"sheet": f"{MOD}:item/gauntlet_3d", "particle": f"{MOD}:item/gauntlet_3d"},
        "elements": glove(pose / (POSES - 1)),
        "display": {
            "firstperson_righthand": {"rotation": [10, 8, 0], "translation": [1, 1.6, 0], "scale": [0.46, 0.46, 0.46]},
            "firstperson_lefthand": {"rotation": [10, -8, 0], "translation": [1, 1.6, 0], "scale": [0.46, 0.46, 0.46]},
            "thirdperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 0.5, 0.5], "scale": [0.62, 0.62, 0.62]},
            "thirdperson_lefthand": {"rotation": [0, 0, 0], "translation": [0, 0.5, 0.5], "scale": [0.62, 0.62, 0.62]},
        },
    })
write(ASSETS / "models/item/gravity_gauntlet.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"{MOD}:item/gravity_gauntlet"}})
flat = {"type": "minecraft:model", "model": f"{MOD}:item/gravity_gauntlet"}
write(ASSETS / "items/gravity_gauntlet.json", {"model": {
    "type": "minecraft:select",
    "property": "minecraft:display_context",
    "cases": [{
        "when": ["firstperson_righthand", "firstperson_lefthand", "thirdperson_righthand", "thirdperson_lefthand"],
        "model": {
            "type": "minecraft:range_dispatch",
            "property": f"{MOD}:grip",
            "entries": [
                {"threshold": round((pose - 0.5) / (POSES - 1), 3), "model": {"type": "minecraft:model", "model": f"{MOD}:item/gauntlet_{pose}"}}
                for pose in range(1, POSES)
            ],
            "fallback": {"type": "minecraft:model", "model": f"{MOD}:item/gauntlet_0"},
        },
    }],
    "fallback": flat,
}})

core = Image.new("RGBA", (128, 128))
ImageDraw.Draw(core).ellipse((0, 0, 127, 127), fill=(0, 0, 0, 255))
save(core, "entity/singularity.png")

# ---------------------------------------------------------------- sounds

# Drop recordings into voice/ named after a slot, in any format: throw.m4a, throw_2.wav, black_hole.mp3.
# Slots without a recording use the clip in audio/, or these vanilla sounds if there is none: (event, volume, pitch).
SOUNDS = {
    "grab": ("block.amethyst_block.resonate", 1.0, 1.0),
    "catch": ("block.note_block.bell", 1.0, 1.2),
    "throw": ("entity.wind_charge.throw", 1.0, 0.8),
    "hit": ("item.mace.smash_air", 1.0, 1.0),
    "slam": ("item.mace.smash_ground_heavy", 1.0, 0.85),
    "push": ("entity.breeze.wind_burst", 1.0, 0.8),
    "surf": ("item.trident.riptide_1", 0.9, 1.1),
    "level_up": ("entity.player.levelup", 1.0, 1.1),
    "zip": ("item.trident.riptide_2", 0.8, 1.35),
    "black_hole": ("entity.warden.sonic_charge", 1.0, 0.7),
    "nova": ("entity.warden.sonic_boom", 1.0, 0.6),
}
SUBTITLES = {
    "grab": "Something is plucked up", "catch": "Something is caught", "throw": "Something is hurled", "hit": "Something connects",
    "slam": "Ground smashes", "push": "Gravity pulses", "surf": "Block takes off", "level_up": "Mastery grows", "zip": "Someone zips past", "black_hole": "Singularity opens", "nova": "Singularity collapses",
}
ROOT = pathlib.Path(__file__).resolve().parent.parent


def takes_of(folder, name):
    return sorted(p for p in (ROOT / folder).glob("*.*") if re.sub(r"[ _-]*\(?\d*\)?$", "", p.stem.lower()).replace(" ", "_").replace("-", "_") == name)


shutil.rmtree(ASSETS / "sounds", ignore_errors=True)
sounds = {}
for name, (event, volume, pitch) in SOUNDS.items():
    takes = takes_of("voice", name) or takes_of("audio", name)
    entries = [{"name": f"minecraft:{event}", "type": "event", "volume": volume, "pitch": pitch}]
    takes = [p for p in takes if p.suffix != ".md"]
    if takes:
        entries = []
        (ASSETS / "sounds").mkdir(parents=True, exist_ok=True)
        for number, take in enumerate(takes, 1):
            # Trim the silence at both ends, even out the loudness, and go mono so the game can place it in the world.
            trim = "silenceremove=start_periods=1:start_threshold=-42dB,areverse"
            subprocess.run(
                ["ffmpeg", "-y", "-loglevel", "error", "-i", str(take), "-map_metadata", "-1", "-vn", "-ac", "1", "-ar", "44100",
                 "-af", f"{trim},{trim},loudnorm=I=-14:TP=-1.5", "-c:a", "libvorbis", "-q:a", "5", str(ASSETS / f"sounds/{name}_{number}.ogg")],
                check=True,
            )
            entries.append(f"{MOD}:{name}_{number}")
    sounds[name] = {"subtitle": f"subtitles.{MOD}.{name}", "sounds": entries}
write(ASSETS / "sounds.json", sounds)

# ---------------------------------------------------------------- words

ADVANCEMENTS = [
    # id, parent, icon, frame, title, description
    ("root", None, f"{MOD}:gravity_gauntlet", "task", "Gravity Gauntlet", "Right click to grab something. Left click to throw it."),
    ("throw", "root", "minecraft:stone", "task", "Special Delivery", "Hit a mob with something you threw"),
    ("caught", "throw", "minecraft:arrow", "task", "Nice Catch", "Catch a projectile that was meant for you"),
    ("bowling", "throw", "minecraft:slime_block", "task", "Bowling Night", "Hit three mobs with one throw"),
    ("slam", "throw", "minecraft:anvil", "task", "Hammer Time", "Smash the ground in Hammer stance"),
    ("volley", "root", "minecraft:snowball", "goal", "Hot Potato", "Catch a block that a friend threw"),
    ("fastball", "volley", "minecraft:player_head", "goal", "Fastball Special", "Hit a mob with a thrown friend"),
    ("surf", "slam", "minecraft:grass_block", "goal", "Surf's Up", "Ride a block"),
    ("tandem", "surf", "minecraft:saddle", "goal", "Room for Two", "Share a flying block with a friend"),
    ("singularity", "surf", "minecraft:ender_eye", "goal", "Point of No Return", "Open a singularity"),
    ("zip", "root", "minecraft:lead", "task", "Get Over Here", "Tap to swing, hold to go further"),
    ("meteor", "zip", "minecraft:fire_charge", "goal", "Meteor", "Hold left click while looking down as you fall"),
    ("style", "meteor", "minecraft:firework_rocket", "challenge", "Showtime", "Reach the highest style rank by mixing up your moves"),
    ("master", "singularity", "minecraft:nether_star", "challenge", "Defying Gravity", "Reach mastery level 10"),
]
LANG = {
    f"item.{MOD}.gravity_gauntlet": "Gravity Gauntlet",
    f"item.{MOD}.gravity_gauntlet.tip1": "Hold right click to rip up blocks, mobs and friends.",
    f"item.{MOD}.gravity_gauntlet.tip2": "Left click to throw. Crouch and left click to throw it all.",
    f"item.{MOD}.gravity_gauntlet.tip3": "Crouch and right click to put everything down.",
    f"item.{MOD}.gravity_gauntlet.tip4": "Tap R to swing, hold R to fly further. Hold left click and look down as you fall to slam.",
    f"entity.{MOD}.gravity_block": "Flying Block",
    f"entity.{MOD}.singularity": "Singularity",
    f"key.category.{MOD}.gauntlet": "Gravity Gauntlet",
    f"key.{MOD}.stance": "Change Stance",
    f"key.{MOD}.zip": "Zip",
    f"key.{MOD}.surf": "Surf a Block",
    f"key.{MOD}.singularity": "Open Singularity",
    f"stance.{MOD}.orbit": "ORBIT",
    f"stance.{MOD}.hammer": "HAMMER",
    f"stance.{MOD}.wall": "WALL",
    f"hud.{MOD}.level": "Lv %s",
    f"hud.{MOD}.stance": "Stance",
    f"hud.{MOD}.zip": "Zip",
    f"hud.{MOD}.surf": "Surf",
    f"hud.{MOD}.singularity": "Void",
}
LANG |= {f"subtitles.{MOD}.{name}": text for name, text in SUBTITLES.items()}
for name, parent, item, frame, title, description in ADVANCEMENTS:
    LANG[f"advancements.{MOD}.{name}.title"] = title
    LANG[f"advancements.{MOD}.{name}.description"] = description
    display = {
        "icon": {"id": item},
        "title": {"translate": f"advancements.{MOD}.{name}.title"},
        "description": {"translate": f"advancements.{MOD}.{name}.description"},
        "frame": frame,
        "show_toast": False,
        "announce_to_chat": False,
    }
    if parent is None:
        display |= {"background": "minecraft:gui/advancements/backgrounds/end"}
    advancement = {"display": display, "criteria": {"done": {"trigger": "minecraft:impossible"}}}
    if parent:
        advancement = {"parent": f"{MOD}:{parent}"} | advancement
    write(DATA / f"advancement/{name}.json", advancement)
write(ASSETS / "lang/en_us.json", LANG)
write(DATA / "recipe/gravity_gauntlet.json", {
    "type": "minecraft:crafting_shaped",
    "category": "equipment",
    "key": {"I": "minecraft:iron_ingot", "C": "minecraft:copper_ingot", "W": "#minecraft:wool"},
    "pattern": ["I I", "ICI", " W "],
    "result": {"id": f"{MOD}:gravity_gauntlet"},
})
