#!/usr/bin/env python3
"""Regenerates every texture, sound and JSON file in src/main/resources (except fabric.mod.json).

Needs Pillow, and ffmpeg if there are recordings in the voice folder.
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


def box(start, end, tile, glow=0):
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
    return element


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
    x = 4.3 + i * 1.9
    elements += [
        box([x, 7.6, 1.6], [x + 1.6, 10.6, 4.6], "steel"),
        box([x + 0.1, 4.6, 1.2], [x + 1.5, 7.8, 3.2], "dark"),
        box([x + 0.3, 10.6, 3.2], [x + 1.3, 11.1, 4.4], "gold"),
    ]
elements += [box([2.6, 5.4, 4.4], [4.5, 7.6, 9], "steel"), box([2.8, 5.2, 2], [4.4, 7.2, 4.6], "dark")]
write(ASSETS / "models/item/gravity_gauntlet_in_hand.json", {
    "texture_size": [32, 32],
    "textures": {"sheet": f"{MOD}:item/gauntlet_3d", "particle": f"{MOD}:item/gauntlet_3d"},
    "elements": elements,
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
        "model": {"type": "minecraft:model", "model": f"{MOD}:item/gravity_gauntlet_in_hand"},
    }],
    "fallback": flat,
}})

core = Image.new("RGBA", (128, 128))
ImageDraw.Draw(core).ellipse((0, 0, 127, 127), fill=(0, 0, 0, 255))
save(core, "entity/singularity.png")

# ---------------------------------------------------------------- sounds

# Drop recordings into voice/ named after a slot, in any format: throw.m4a, throw_2.wav, black_hole.mp3.
# Slots without a recording use these vanilla sounds instead: (event, volume, pitch).
SOUNDS = {
    "grab": ("block.amethyst_block.resonate", 1.0, 1.0),
    "catch": ("block.note_block.bell", 1.0, 1.2),
    "throw": ("entity.wind_charge.throw", 1.0, 0.8),
    "hit": ("item.mace.smash_air", 1.0, 1.0),
    "slam": ("item.mace.smash_ground_heavy", 1.0, 0.85),
    "push": ("entity.breeze.wind_burst", 1.0, 0.8),
    "surf": ("item.trident.riptide_1", 0.9, 1.1),
    "level_up": ("entity.player.levelup", 1.0, 1.1),
    "black_hole": ("entity.warden.sonic_charge", 1.0, 0.7),
}
SUBTITLES = {
    "grab": "Something is plucked up", "catch": "Something is caught", "throw": "Something is hurled", "hit": "Something connects",
    "slam": "Ground smashes", "push": "Gravity pulses", "surf": "Block takes off", "level_up": "Mastery grows", "black_hole": "Singularity opens",
}
VOICE = pathlib.Path(__file__).resolve().parent.parent / "voice"
shutil.rmtree(ASSETS / "sounds", ignore_errors=True)
sounds = {}
for name, (event, volume, pitch) in SOUNDS.items():
    takes = sorted(p for p in VOICE.glob("*.*") if re.sub(r"[ _-]*\(?\d*\)?$", "", p.stem.lower()).replace(" ", "_").replace("-", "_") == name)
    entries = [{"name": f"minecraft:{event}", "type": "event", "volume": volume, "pitch": pitch}]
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
    ("master", "singularity", "minecraft:nether_star", "challenge", "Defying Gravity", "Reach mastery level 10"),
]
LANG = {
    f"item.{MOD}.gravity_gauntlet": "Gravity Gauntlet",
    f"item.{MOD}.gravity_gauntlet.tip1": "Hold right click to rip up blocks, mobs and friends.",
    f"item.{MOD}.gravity_gauntlet.tip2": "Left click to throw. Crouch and left click to throw it all.",
    f"item.{MOD}.gravity_gauntlet.tip3": "Crouch and right click to put everything down.",
    f"entity.{MOD}.gravity_block": "Flying Block",
    f"entity.{MOD}.singularity": "Singularity",
    f"key.category.{MOD}.gauntlet": "Gravity Gauntlet",
    f"key.{MOD}.stance": "Change Stance",
    f"key.{MOD}.surf": "Surf a Block",
    f"key.{MOD}.singularity": "Open Singularity",
    f"stance.{MOD}.orbit": "ORBIT",
    f"stance.{MOD}.hammer": "HAMMER",
    f"stance.{MOD}.wall": "WALL",
    f"hud.{MOD}.level": "Lv %s",
    f"hud.{MOD}.stance": "Stance",
    f"hud.{MOD}.surf": "Surf",
    f"hud.{MOD}.singularity": "Void",
    f"trick.{MOD}.volley": "VOLLEY x%s!",
    f"trick.{MOD}.long_shot": "LONG SHOT!",
    f"trick.{MOD}.airmail": "AIRMAIL!",
    f"trick.{MOD}.bowling": "BOWLING!",
    f"trick.{MOD}.fastball": "FASTBALL SPECIAL!",
    f"trick.{MOD}.special_delivery": "SPECIAL DELIVERY!",
    f"trick.{MOD}.caught": "CAUGHT!",
    f"trick.{MOD}.return": "RETURN TO SENDER!",
    f"trick.{MOD}.yoink": "YOINK!",
    f"trick.{MOD}.roadkill": "RAMMED!",
    f"trick.{MOD}.headshot": "PUMPKIN'D!",
    f"material.{MOD}.explosive": "TNT: explodes on impact",
    f"material.{MOD}.bouncy": "Slime: bounces from mob to mob",
    f"material.{MOD}.freezing": "Ice: freezes what it hits",
    f"material.{MOD}.burning": "Hot: sets things on fire",
    f"material.{MOD}.spiky": "Cactus: hurts twice",
    f"material.{MOD}.blinding": "Sand: blinds a whole group",
    f"material.{MOD}.shattering": "Glass: bursts into shards",
    f"material.{MOD}.shocking": "Copper: lightning jumps to nearby mobs",
    f"material.{MOD}.sticky": "Honey: glues them to the spot",
    f"material.{MOD}.silly": "Pumpkin: aim for the head",
    f"material.{MOD}.heavy": "Heavy: lands with a shockwave",
    f"message.{MOD}.welcome": "You found a Gravity Gauntlet. Hold right click on a block to rip it up, then left click to throw it at something.",
    f"message.{MOD}.level": "Mastery %s!",
    f"message.{MOD}.locked": "Unlocks at mastery %s",
    f"message.{MOD}.energy": "Recharging...",
    f"message.{MOD}.charge": "Singularity %s%% charged. Hit things to fill it.",
    f"message.{MOD}.too_heavy": "Too heavy for now. Mastery makes you stronger.",
    f"message.{MOD}.no_board": "Grab a block or stand on one you can lift",
    f"message.{MOD}.unlock.2": "HAMMER stance: press %s, then swing your view to smash things",
    f"message.{MOD}.unlock.3": "WALL stance: press %s to turn arrows around",
    f"message.{MOD}.unlock.4": "SURF: press %s to ride a block. Look where you want to go",
    f"message.{MOD}.unlock.5": "SINGULARITY: charge it by hitting things, then press %s",
    f"message.{MOD}.unlock.6": "You can hold 8 things at once",
    f"message.{MOD}.unlock.7": "You can lift obsidian",
    f"message.{MOD}.unlock.8": "Everything hits harder",
    f"message.{MOD}.unlock.9": "Everything hits harder still",
    f"message.{MOD}.unlock.10": "You are a master of gravity",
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
    }
    if parent is None:
        display |= {"background": "minecraft:gui/advancements/backgrounds/end", "show_toast": False, "announce_to_chat": False}
    advancement = {"display": display, "criteria": {"done": {"trigger": "minecraft:impossible"}}}
    if parent:
        advancement = {"parent": f"{MOD}:{parent}"} | advancement
    write(DATA / f"advancement/{name}.json", advancement)
write(ASSETS / "lang/en_us.json", LANG)
write(DATA / "recipe/gravity_gauntlet.json", {
    "type": "minecraft:crafting_shaped",
    "category": "equipment",
    "key": {"I": "minecraft:iron_ingot", "P": "minecraft:ender_pearl", "L": "minecraft:leather"},
    "pattern": ["I I", "IPI", "LLL"],
    "result": {"id": f"{MOD}:gravity_gauntlet"},
})
