# Bellbreaker: design

**Why:** creating a world should feel like launching a different, big-budget game. It is a short, replayable
experience, not a full game. It has to run acceptably on a thin 2-in-1 with integrated graphics, and it has to
work with several people in the same world.

**Success:** a screenshot does not give away that it is Minecraft.
**Failure:** blocks, hotbar, hearts or the vanilla hand showing up; a slideshow on integrated graphics; players seeing different events.

## Approaches considered
1. **Own renderer in a separate world (chosen).** The mod replaces the whole world view. Existing worlds are untouched. One crafted region.
2. Smooth every world: infinite, but builds turn to mush and Minecraft shows through.
3. Shaders and textures over blocks: quick, but still obviously Minecraft.

## What happens
- "Bellbreaker" is the default world type for new worlds; the vanilla types stay selectable.
- Shared opening cutscene, then free roam as a cloaked figure in a storm-lit canyon under a black hole.
- Powers: rip up and throw rock, black hole, dash, glide, slam, slow time.
- Light arc: wake three monoliths with thrown rock; the gate opens; finale.
- A colossal strider walks the horizon.

## How
- Minecraft 26.4, Fabric, Java 25. Drawn through Blaze3D so both the OpenGL and Vulkan backends work.
- `GameRenderer.renderLevel` is replaced while in the canyon. Own HDR target at a dynamic resolution scale, then post-processing.
- Terrain is a density field meshed once with surface nets. Sun shadow and ambient occlusion are baked per vertex, which keeps per-frame cost low.
- The server owns the clock (cutscene start, slow time), rock ownership and monolith state. Poses are relayed. Everything else is a deterministic function of synced time.
- Art is CC0 (Poly Haven), audio is synthesised by `tools/make_audio.py`.

## Version 2
- Renamed from Singularity. Old worlds are read through an alias for the dimension type and a one-time copy of the saved progress.
- Short scenes for each bell, the walker's arrival and fall, and the gate. They are timed from the stage's start on the server clock, so everyone sees the same frame; the server holds the fight back until they are over, and skipping one only affects whoever skips.
- Every scene has a cue sheet in `Director`: a list of times, sounds, volumes and pitches played on top of the music.
- Weather follows stage and place, and is worked out from the shared clock instead of being sent.
- Three more creatures, hard throws, close dodges, helping friends up, passing stones, and nine lost pieces that decide what the ending shows.
