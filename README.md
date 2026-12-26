# Singularity

A Minecraft mod that replaces the Overworld of new worlds with something that does not look like Minecraft: a smooth, sunset canyon under a black hole, with its own renderer, movement, powers, sound and a 44-second opening.

## Install

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) for Minecraft **26.4.1**.
2. Put [Fabric API](https://modrinth.com/mod/fabric-api) for 26.4.1 and `singularity-1.0.0.jar` in your `mods` folder.
3. Create a new world. The Singularity world type is already selected; pick *Default* under the World tab for a normal world.

Worlds you already have are not changed.

**With friends:** everyone needs both mods. Open your world to them, or run a Fabric server with both mods and `level-type=singularity\:singularity` in `server.properties` before its first start. The opening waits up to 15 seconds for everybody, then plays for all at once. Anyone who joins later lands in the canyon.

## Controls

| | |
|---|---|
| WASD, mouse | Run and look (hold sprint to walk) |
| Space | Jump, again in the air to leap, hold to glide |
| Shift | Dash. In the air while looking down: slam |
| Right click | Pull a stone out of the ground |
| Left click | Throw it. Without a stone: shockwave |
| Q | Collapse: a small black hole |
| F | Still time, for everyone |

These follow your Minecraft key bindings. Hold Space during the opening to skip it.

Wake the three monoliths by throwing stone at them. Then go through the gate.

## Performance

The mod lowers its rendering resolution when frames take too long and raises it again when there is room. If it is still slow, make the window smaller or lower the Max Framerate setting.

## Development

Needs JDK 25.

- `gradle build` makes `build/libs/singularity-1.0.0.jar`.
- `gradle runClientGameTest` plays the whole experience with real key presses and saves pictures in `build/run/clientGameTest/screenshots`. Options: `-Pshots=5,24,40.5` picks moments of the opening, `-Ppart=opening` or `-Ppart=skip` runs one part, `-PshotScale=0.6` lowers the resolution.
- `tools/make_audio.py` and `tools/make_textures.py` recreate the sounds and textures.

## Credits

Textures and sky are based on CC0 work from [Poly Haven](https://polyhaven.com): `belfast_sunset_puresky`, `rock_face_03`, `coast_sand_rocks_02`. Fonts: Michroma and Rajdhani, under the SIL Open Font License (see `licenses`). All sounds are synthesised by the script in `tools`.
