# Bellbreaker

A Minecraft mod that replaces the Overworld of new worlds with something that does not look like Minecraft: a sunset canyon under a black hole, with its own renderer, movement, enemies, sound and a 44-second opening. Expect roughly 15 to 20 minutes for a first run.

## Install

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) for Minecraft **26.4.1**.
2. Put [Fabric API](https://modrinth.com/mod/fabric-api) for 26.4.1 and `bellbreaker-2.0.0.jar` in your `mods` folder.
3. Create a new world. The Bellbreaker world type is already selected; pick *Default* under the World tab for a normal world.

Normal worlds you already have are not changed. Before version 2 this mod was called Singularity: delete the old jar from `mods`, and worlds made with it open where you left them. Servers need the new `level-type` below only for new worlds.

**With friends:** everyone needs both mods. Open your world to them, or run a Fabric server with both mods and `level-type=bellbreaker\:bellbreaker` in `server.properties` before its first start. The opening waits up to 15 seconds for everybody, then plays for all at once. Anyone who joins later lands in the canyon.

## Controls

| | |
|---|---|
| WASD, mouse | Run and look (hold sprint to walk) |
| Space | Jump, again in the air to leap, hold to glide |
| Shift | Dash. In the air while looking down: slam |
| Right click | Pull a stone out of the ground, or catch one that was spat at you |
| Left click | Throw it. Hold to wind up a hard throw that goes through small creatures and staggers armoured ones. Without a stone: push everything near you away |
| Q | Open a pit in the air that drags things in (after the first bell) |
| F | Slow everything except you (after the second bell) |

These follow your Minecraft key bindings. Hold Space to skip the opening or any of the short scenes; that only skips it for you.

## The game

Three bells hang along the canyon. Throw a stone at one to ring it, then deal with what comes. Each bell teaches you something new; the third makes the slam much stronger. The weather turns as you go: clear, then a thunderstorm over the stacks, blown sand on the dry mile, and near the gate the light fails. Past the last bell something large is standing in the way.

What lives there:

- **Crawlers** jump at you. **Lobbers** spit stones.
- **Shellbacks** charge, and only their backs are soft. Let them hit a wall.
- **Fliers** dive. Dash out of the way and they stick in the ground.
- **Swollen ones** run up and burst, and do not care who is standing next to them.
- **The bull** comes with the third bell.

Worth knowing:

- Stones thrown at you can be caught. Sent back, they break shields, hurt everything around them, count double against the boss, and give you a mark of health back if they kill what they hit.
- Dash through a hit at the last moment and your next throw is a hard one straight away.
- You can take five hits, and get them back when nothing has touched you for a while. If you go down you return to the last bell.
- Nine pieces of the old world fell into the canyon before you did. They hum. Every third one lets you take one more hit, and what you find is what you see at the end.
- The fights ease off a little when people keep going down, and pick up after a clean one. After the end the journey starts over, harder each time.

Together:

- A friend who goes down stays down for nine seconds. Stand next to them for a moment and they get up on the spot.
- Throw a stone to a friend. If they catch it and throw it on, it hits as hard as one of the lobbers' own.
- Pieces, bells, scenes and progress are shared.

## Performance

The mod lowers its rendering resolution when frames take too long and raises it again when there is room. If it is still slow, make the window smaller or lower the Max Framerate setting.

## Development

Needs JDK 25.

- `gradle build` makes `build/libs/bellbreaker-2.0.0.jar`.
- `gradle runClientGameTest` runs the tests with real key presses and saves pictures in `build/run/clientGameTest/screenshots`. `-Ppart=` picks one: `opening` (`-Pshots=5,24,40.5` are the seconds to photograph), `skip`, `look` (`-Pshots=0,3` are the places to photograph) `powers`, `sounds` (plays the opening and ending through and checks every sound cue), `idle` (what the game tells someone who does nothing), `scenes` (`-Pshots=1,7` are the stages whose scene to play), `ending` (which also leaves the world and comes back) or `journey`, where a bot plays from start to end (`-Pshots=2,5` are the stages to start and stop at; add `,clumsy` for one that aims slowly and rarely dodges). `-PshotScale=0.6` lowers the resolution.
- `tools/make_audio.py` and `tools/make_textures.py` recreate the sounds and textures.

## Credits

Textures and sky are based on CC0 work from [Poly Haven](https://polyhaven.com): `belfast_sunset_puresky`, `cliff_side`, `rocky_trail`, `sparse_grass`. Fonts: Alegreya Sans and IM Fell English SC, under the SIL Open Font License (see `licenses`). The sounds are made by the script in `tools`.
