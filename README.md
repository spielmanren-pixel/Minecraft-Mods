# Gravity Gauntlet

A Minecraft mod about one thing: a glove that lets you pick up blocks, mobs and your friends, and throw them.

![Slamming the ground with a hammer made of stone bricks](docs/hammer.jpg)
![A black hole tearing up the ground](docs/black_hole.jpg)

## Install

Needs Minecraft **26.4.1** (Java Edition), [Fabric Loader](https://fabricmc.net/use/installer/) 0.20.1 or newer and [Fabric API](https://modrinth.com/mod/fabric-api). Put the mod's jar and the Fabric API jar in your `mods` folder. To play together, the server and every player need both.

You craft your own gauntlet from 4 iron ingots, 1 copper ingot and 1 wool. The recipe book shows it from the start:

```
iron  -     iron
iron  copper iron
-     wool  -
```

## Play

| Button | What it does |
| --- | --- |
| Hold right click | Pick up whatever you look at. Sweep around to grab several things. |
| Left click | Throw one thing. Hold it to keep firing. With empty hands it pushes everything away, including you, and a well-timed push parries. |
| Crouch + left click | Throw everything, one thing at each enemy in view |
| Hold left click while falling, looking down | Dive and slam. The further you fall, the harder and wider it hits. Let go to pull out, or crouch as you land to skip the slam and shoot forward instead. |
| Crouch + right click | Put everything down |
| Tap R | Swing off whatever you look at, or fly into a mob or player and smash them. The faster you are, the harder it hits, and anyone standing near them gets hurt too. Tap again in mid-air to swing from the next thing. |
| Hold R | Wind up. The longer you hold, the further you reach, up to 500 blocks. There has to be something there to grab. You smash whoever is in the way. |
| V | Change stance: orbit, hammer, wall |
| B | Surf on a block. It is heavy: build up speed, dive to go faster, and lean into wide turns. Jump to leap off. Needs three blocks of headroom. |
| H | Open a black hole, once the orange bar is full |

### Keep your speed

Speed is everything. It carries over from one move to the next, so swing, leap, dive and swing again without ever slowing down.

- Hold jump as you land to keep going. Standing still loses it.
- Blocks do not stop you. Clip a wall and you run along it, ledges up to two blocks high you hop over, and into a wall head-on you run straight up it and over the top. Crouch or hold back if you want to stop.
- Look where you want to go while walking forward, and you bend that way. Easy turns are free, sharp ones cost speed.
- Zip back the way you came and you leave faster than you arrived.
- Things thrown on the run fly faster.
- Finish somebody off with a smash and you go straight on through. Every kill gives energy back.
- Underwater, push with empty hands to shoot off the opposite way, bubbles rushing past. It costs half as much there and is ready again sooner.

### Stances

- **Orbit** circles you and catches arrows. Throw them back.
- **Hammer** packs everything into one heavy lump. Swing it by moving your view, and smash it into the ground. Crouch for more reach.
- **Wall** sends arrows back to whoever fired them.

### Levels

Every level gives you something, and every level hits mobs 6% harder.

| Level | What you get |
|---|---|
| 1 | Grab, throw, push, swing, slam. Four things at once, one more with every level up to eight. |
| 2 | The hammer |
| 3 | The wall |
| 4 | Surfing, and blocks as tough as iron |
| 5 | The black hole |
| 6 | Energy comes back 30% faster |
| 7 | Obsidian |
| 8 | Zips cost about a third less |
| 9 | The black hole fills up 50% faster |
| 10 | Every kill fills your energy all the way |

Mobs that fight back teach you the most, and big ones give extra. Every kind of block you hit something with for the first time gives a bonus, so try everything. Cows teach you almost nothing.

The glove and your levels stay with you when you die. Everything else drops as usual.

### Good to know

Energy comes in five cells, shown under the crosshair whenever they are not all full. A push or a zip costs one, swinging on before you land only a quarter. They come back by themselves, twice as fast once you stop spending for a moment, and every hit you land gives some back. Press a button a touch too early and the move goes off as soon as it can. The black hole charges from the damage you deal, and slowly by itself.

Throws curve into the target with the ring around it. The bar under the crosshair is your style: mix up your moves to fill it, and you throw harder and recharge faster.

The glove, the blocks and your whole character are animated: friends see you zip like a superhero, surf side-on and land meteors on one knee, and slams send a wave through the ground. The wave hurts whatever it rolls under, so jump over it. It leaves the ground as it was.

The black hole does not. Stand in the middle of your own and you float while the ground goes: jump to rise, crouch to sink, and the blast throws you clear the way you are looking. It eats a crater into the land for good, water and all, then blows up. Aimed at the sky it comes down to the nearest ground. Chests, other blocks that hold things, obsidian and anything tougher are safe.

### Everything has its own power

Every full block in the game has a power when you throw it, and so does nearly every mob: around 120 kinds of block and 77 kinds of mob, each with its own damage and effect, plus 16 colors for wool, concrete, terracotta and glass. Close relatives, like the different stone bricks, share one. A few to try:

| Throw this | What happens |
| --- | --- |
| Diamond block | Goes straight through a whole crowd |
| Bone or birch | Comes back to your hand |
| Copper | Lightning jumps between enemies |
| Purpur or warped wood | Teleports what it hits |
| End stone | Makes it float away |
| Glowstone, sand, tinted glass | Bursts into a cloud that blinds or weakens |
| Netherite, obsidian, anvil | Lands with a huge shockwave |
| Wool, concrete, terracotta, glass | Every color adds something different |
| Creeper | You know what happens |
| Goat | Sends them flying |
| Iron golem | An earthquake |
| Bee, parrot, bat | Comes back to you |

The full lists are in `BlockPowers.java` and `MobPowers.java`. Slabs and stairs take after their full block and hit a little softer. Other mods' blocks go by weight.

### Fighting other players

- **Parry.** Left click with empty hands just before a throw, smash, slam or punch lands. It does nothing to you, most of it goes back, the push is free and ready again at once, and for a third of a second everything bounces off from every side. Miss, and you wait for the next one. It works on mobs and arrows too.
- **Clash.** Smash into someone who is smashing into you, and the faster one wins: they go on through, and the slower one takes most of the damage.
- **Fake it.** A dive looks the same until it lands. Crouch at the last moment and they wasted their parry.
- Grabbed? Tap crouch three times, or left click with your own gauntlet to blast free. Nobody can hold you longer than three seconds, or grab you again for five.
- Throws hit players for half damage: at most 3.5 hearts per hit and 6 hearts in three seconds. Fire, poison and the like come on top, but wear off much sooner than on mobs. Being launched over and over wears off.
- Levels hardly matter here: a level 10 hits another player only about a tenth harder than a level 1. Beating somebody above your level teaches you a lot, beating the same friend over and over does not.
- Armor takes off half of a hit at most, before enchantments, so the glove still works against full diamond.
- When two throws meet in the air, the clearly faster one wins. Close ones knock each other down.

### With friends

- **Play catch.** Grab a block somebody threw and it heats up. Each catch makes it faster and stronger.
- **Throw each other.** Thrown friends knock mobs over and take no fall damage. A friend on your team can crouch to hop off at once.
- **Surf together.** Friends can ride along.

## Your own sounds

Record a clip for any of these moves and put it in a folder called `voice`, named after the move: `grab`, `catch`, `throw`, `hit`, `slam`, `push`, `surf`, `zip`, `level_up`, `black_hole`, `nova` (the black hole blowing up). For several takes, add a number: `throw_2.m4a`. Any common format works. Then run this (it needs Python with Pillow, and ffmpeg) and build again:

```bash
python3 tools/make_assets.py
```

Silence is trimmed and the volume evened out for you. Moves without a recording keep the sounds in `audio`, which are free to reuse: see `audio/CREDITS.md`.

## Build

Needs Java 25. The jar ends up in `build/libs`.

```bash
./gradlew build
```

That also runs the server tests. This one plays the mod in a real client and takes screenshots:

```bash
./gradlew runClientGameTest
```
