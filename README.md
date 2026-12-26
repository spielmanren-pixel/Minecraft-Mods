# Gravity Gauntlet

A Minecraft mod about one thing: a glove that lets you pick up blocks, mobs and your friends, and throw them.

![Slamming the ground with a hammer made of stone bricks](docs/hammer.jpg)
![A black hole tearing up the ground](docs/black_hole.jpg)

## Install

Needs Minecraft **26.4.1** (Java Edition), [Fabric Loader](https://fabricmc.net/use/installer/) 0.20.1 or newer and [Fabric API](https://modrinth.com/mod/fabric-api). Put the mod's jar and the Fabric API jar in your `mods` folder. To play together, the server and every player need both.

You start with a gauntlet. To make another: iron ingots left and right on the top row, iron, ender pearl, iron in the middle, and leather along the bottom.

## Play

| Button | What it does |
| --- | --- |
| Hold right click | Pick up whatever you look at. Sweep around to grab several things. |
| Left click | Throw one thing. Hold it to keep firing. With empty hands it pushes everything away, including you. |
| Crouch + left click | Throw everything at once |
| Crouch + right click | Put everything down |
| V | Change stance: orbit, hammer, wall |
| B | Surf on a block. Look where you want to fly, jump to leap off. |
| H | Open a black hole, once the orange bar is full |

- **Orbit** circles you and catches arrows. Throw them back.
- **Hammer** packs everything into one heavy lump. Swing it by moving your view, and smash it into the ground. Crouch for more reach.
- **Wall** sends arrows back to whoever fired them.

Every hit teaches you something. Mastery goes from level 1 to 10: more things at once, heavier blocks, the hammer at 2, the wall at 3, surfing at 4 and the black hole at 5.

### Blocks have powers

TNT explodes, slime bounces from mob to mob, ice freezes, magma burns, cactus hurts twice, sand blinds, glass shatters, copper sparks lightning, honey glues, heavy metal lands with a shockwave, and a pumpkin belongs on somebody's head.

### With friends

- **Play catch.** Grab a block somebody threw and it heats up. Each catch makes it faster and stronger.
- **Throw each other.** Thrown friends knock mobs over and take no fall damage. Crouch to wriggle free.
- **Surf together.** Friends can ride along.

## Your own sounds

Record a clip for any of these moves and put it in a folder called `voice`, named after the move: `grab`, `catch`, `throw`, `hit`, `slam`, `push`, `surf`, `level_up`, `black_hole`. For several takes, add a number: `throw_2.m4a`. Any common format works. Then run this (it needs Python with Pillow, and ffmpeg) and build again:

```bash
python3 tools/make_assets.py
```

Silence is trimmed and the volume evened out for you. Moves without a recording use Minecraft's own sounds.

## Build

Needs Java 25. The jar ends up in `build/libs`.

```bash
./gradlew build
```

That also runs the server tests. This one plays the mod in a real client and takes screenshots:

```bash
./gradlew runClientGameTest
```
