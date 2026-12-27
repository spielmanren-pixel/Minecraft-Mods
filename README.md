# Bellbreaker

A Minecraft mod whose new worlds begin somewhere that does not look like Minecraft: a sunset canyon under a black hole, with its own renderer, movement, enemies, sound and a 44-second opening. The canyon takes roughly 15 to 20 minutes the first time. At its end you are back in an ordinary block world, in survival, with nothing in your pockets, and what lived in the canyon has come along.

## Install

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) for Minecraft **26.4.1**.
2. Put [Fabric API](https://modrinth.com/mod/fabric-api) for 26.4.1 and `bellbreaker-2.2.0.jar` in your `mods` folder.
3. Create a new world. The Bellbreaker world type is already selected; pick *Default* under the World tab for a normal world.

Normal worlds you already have are not changed. Worlds made with an older version of the mod still open, but only new ones have the block world behind the gate. Before version 2 this mod was called Singularity: delete the old jar from `mods`, and worlds made with it open where you left them. Servers need the new `level-type` below only for new worlds.

**With friends:** everyone needs both mods. Open your world to them, or run a Fabric server with both mods and `level-type=bellbreaker\:bellbreaker` in `server.properties` before its first start. The opening waits up to 15 seconds for everybody, then plays for all at once. Anyone who joins later lands in the canyon, or in the block world once somebody has been through the gate.

## Controls

| | |
|---|---|
| WASD, mouse | Run and look (hold sprint to walk) |
| Space | Jump, again in the air to leap, hold to glide for a few seconds |
| Shift | Dash. In the air while looking down: slam (after the first bell) |
| Right click | Pick up a loose stone, or catch one that was spat at you |
| Left click | Throw it. A quick click is a weak, short throw. Hold to wind up a full one: three times the damage, straight through small creatures |
| E | Hold while standing still: spend souls on one mark of health |
| Q | Spend souls on a pit that tears apart what it drags in (after the first fight) |
| F | Spend souls to slow everything except you and your friends (after the second fight) |

These follow your Minecraft key bindings. Hold Space to skip the opening or any of the short scenes; that only skips it for you.

## The game

Three bells hang along the canyon. Throw a stone at one to ring it, then deal with what comes. Each fight comes in four waves; the strokes at the top of the screen show how many are left. The bells teach you the slam, the pit and the slow, and none of them works before the game has told you about it. The weather turns as you go: clear, then a thunderstorm over the stacks, blown sand on the dry mile, and near the gate the light fails. Past the last bell something large is standing in the way, and when it roars, a mixed pack comes to help it. It has to be beaten in one go: when nobody is left standing it is whole again.

What lives there:

- **Crawlers** jump at you. **Lobbers** spit stones.
- **Shellbacks** charge, and only their backs are soft. Let them hit a wall, or slam next to them and they end up on their backs.
- **Fliers** dive. Dash out of the way and they stick in the ground.
- **Swollen ones** run up and burst, and do not care who is standing next to them.
- **Delvers** tunnel after you and come up under your feet. A slam shakes them out early.
- **The bull** comes with the third bell.

Worth knowing:

- Stones thrown at you can be caught. Sent back, they break shields, hurt everything around them and are worth twice the souls.
- Dash through a hit at the last moment and your next throw is a hard one straight away.
- Kills fill the soul meter. Half of it buys a pit, a slow or one mark of health, so choose. Health does not come back by itself, but each bell fills it up. If you go down you return to the last bell.
- Only loose stones can be picked up: those lying around, and those the lobbers spit. In a long fight more fall from the rim.
- A slam hits wider and harder the further you fall, pays half again as many souls, and hurts the boss next to a leg or under its belly.
- Nine pieces of the old world fell into the canyon before you did. They hum. Every third one lets you take one more hit, and what you find is what you see at the end.
- The fights ease off a little when people keep going down, and pick up after a clean one. The last one has to be won in one go, but every time it beats you, you come back with one more mark of health (up to three) and it has a little less in it.

Together:

- A friend who goes down stays down for nine seconds. Stand next to them for a moment and they get up on the spot.
- Throw a stone to a friend. If they catch it and throw it on, it hits as hard as one of the lobbers' own.
- Pieces, bells, scenes and progress are shared.

## Home

Through the gate is normal Minecraft: mine, craft, build, sleep, go to the Nether. The canyon's creatures are there too, in blocks, and they turn up in small packs.

- Everybody gets a Bell Compass. It points to the first of three bells, each hanging on a piece of canyon that came through, with smoke rising from it. Lose it and you get it back with your next life.
- Ringing a bell, or trying to break it, brings a siege in three or four waves. Win it and the bell is yours to take, with a chest next to it. If everybody in it dies, it can be rung again.
- Nobody walks out of a siege. Some 44 blocks from the bell your legs get heavy, and heavier with every step after that, until you turn back. It lets go when the fight is won, or when you die. What came for the bell follows you as far as you get, and faster the further you are ahead.
- The creatures keep their habits. Shellbacks and bulls block hits from the front until they run into something. Hit a lobber's stone to send it back. Delvers can't be hurt while they are under the ground. They drop things you can use.
- With all three bells won, any bell you hang and ring calls the Bellwether, so choose where, and build something first. It stamps where you stand, leaps after anyone who keeps away, calls for help, breaks through trees, and goes down on its knees each time it has lost a third of its health. That is when to hit it.
- Stay and watch when it falls. (Hold Space if you have seen it.) Its bell is yours afterwards, and from then on ringing any bell turns whatever is left of the canyon nearby to dust.
- More players bring bigger waves. The Bellbreaker page of your advancements shows how far you are.

## Performance

The mod lowers its rendering resolution when frames take too long and raises it again when there is room. If it is still slow, make the window smaller or lower the Max Framerate setting.

## Development

Needs JDK 25.

- `gradle build` makes `build/libs/bellbreaker-2.2.0.jar`.
- `gradle runClientGameTest` runs the tests with real key presses and saves pictures in `build/run/clientGameTest/screenshots`. `-Ppart=` picks one: `opening` (`-Pshots=5,24,40.5` are the seconds to photograph), `skip`, `look` (`-Pshots=0,3` are the places to photograph) `powers`, `sounds` (plays the opening and ending through and checks every sound cue), `idle` (what the game tells someone who does nothing), `scenes` (`-Pshots=1,7` are the stages whose scene to play), `ending` (which also leaves the world and comes back), `home` (the block world: `-Pshots=line` for the creatures side by side, `each` for what every one of them does, `0`, `1-3` for the bells to fight at, `leash` for what happens to somebody who runs from a fight, `end` for the end of the Bellwether) or `journey`, where a bot plays from start to end (`-Pshots=2,5` are the stages to start and stop at; add `,clumsy` for one that aims slowly and rarely dodges). `-PshotScale=0.6` lowers the resolution.
- `tools/make_mobs.py` builds the models and textures of the block world's creatures.
- `tools/make_audio.py` and `tools/make_textures.py` recreate the music and textures. `tools/make_effects.py` cuts the recorded sounds; it needs the recordings listed in `licenses/sounds.txt`.

## Credits

Textures and sky are based on CC0 work from [Poly Haven](https://polyhaven.com): `belfast_sunset_puresky`, `cliff_side`, `rocky_trail`, `sparse_grass`. Fonts: Alegreya Sans and IM Fell English SC, under the SIL Open Font License (see `licenses`). The sound effects are cut from public domain recordings on freesound.org, listed in `licenses/sounds.txt`; the music and a few unearthly sounds are made by the script in `tools`. The lost pieces are drawn with your own game's models and textures.
