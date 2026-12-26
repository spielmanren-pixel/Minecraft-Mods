# Singularity

A Minecraft mod that replaces the Overworld of new worlds with something that does not look like Minecraft: a sunset canyon under a black hole, with its own renderer, movement, enemies, sound and a 44-second opening. Expect roughly 15 to 20 minutes for a first run; the test bot, which never misses a dodge, needs about 8.

## Install

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) for Minecraft **26.4.1**.
2. Put [Fabric API](https://modrinth.com/mod/fabric-api) for 26.4.1 and `singularity-1.2.0.jar` in your `mods` folder.
3. Create a new world. The Singularity world type is already selected; pick *Default* under the World tab for a normal world.

Worlds you already have are not changed.

**With friends:** everyone needs both mods. Open your world to them, or run a Fabric server with both mods and `level-type=singularity\:singularity` in `server.properties` before its first start. The opening waits up to 15 seconds for everybody, then plays for all at once. Anyone who joins later lands in the canyon.

## Controls

| | |
|---|---|
| WASD, mouse | Run and look (hold sprint to walk) |
| Space | Jump, again in the air to leap, hold to glide |
| Shift | Dash. In the air while looking down: slam |
| Right click | Pull a stone out of the ground, or catch one that was spat at you |
| Left click | Throw it. Without a stone: push everything near you away |
| Q | Open a pit in the air that drags things in (after the first bell) |
| F | Slow everything except you (after the second bell) |

These follow your Minecraft key bindings. Hold Space during the opening to skip it.

## The game

Three bells hang along the canyon. Throw a stone at one to ring it, then deal with what comes. Each bell teaches you something new; the third makes the slam much stronger. Past the last one something large is standing in front of the gate.

Stones thrown at you are worth catching: sent back, they break shields, hurt everything around them, count double against the boss, and give you a mark of health back if they kill what they hit.

You can take five hits, and get them back when nothing has touched you for a while. If you go down you return to the last bell. The fights ease off a little when people keep going down, and pick up after a clean one. A red stroke round the crosshair points at anything about to jump at you from out of sight. Progress is saved with the world, and starts over after the end.

## Performance

The mod lowers its rendering resolution when frames take too long and raises it again when there is room. If it is still slow, make the window smaller or lower the Max Framerate setting.

## Development

Needs JDK 25.

- `gradle build` makes `build/libs/singularity-1.2.0.jar`.
- `gradle runClientGameTest` runs the tests with real key presses and saves pictures in `build/run/clientGameTest/screenshots`. `-Ppart=` picks one: `opening` (`-Pshots=5,24,40.5` are the seconds to photograph), `skip`, `look` (`-Pshots=0,3` are the places to photograph) `powers`, `ending` (which also leaves the world and comes back) or `journey`, where a bot plays from start to end (`-Pshots=2,5` are the stages to start and stop at; add `,clumsy` for one that aims slowly and rarely dodges). `-PshotScale=0.6` lowers the resolution.
- `tools/make_audio.py` and `tools/make_textures.py` recreate the sounds and textures.

## Credits

Textures and sky are based on CC0 work from [Poly Haven](https://polyhaven.com): `belfast_sunset_puresky`, `cliff_side`, `rocky_trail`, `sparse_grass`. Fonts: Alegreya Sans and IM Fell English SC, under the SIL Open Font License (see `licenses`). The sounds are made by the script in `tools`.
