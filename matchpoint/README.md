<img src="art/banner.png" alt="Matchpoint: Gather. Fight. Reset. Repeat." width="640">

# Matchpoint

A Fabric mod for Minecraft Java 26.4.1. Grab whatever you want from creative, get spread out, fight, then put the world back exactly how it was.

Only the host needs the mod. Friends can join with plain Minecraft.

## Install

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) 0.20.1 or newer for Minecraft 26.4.1.
2. Put [Fabric API](https://modrinth.com/mod/fabric-api) for 26.4.1 and the Matchpoint jar in your `mods` folder.
3. Open a world, press Esc, and click the small **M** button beside **Options**, or just press **K** (you can change the key in Controls).

Updating from Scramble, the old name? Delete the old Scramble jar. Your settings and any round you haven't reset yet carry over.

On a dedicated server, put both jars on the server. Operators who also have the mod get the button.

## A round

1. **Go!** saves everyone's items, empties inventories and gives everyone time to gather.
2. Everyone is moved to evenly spaced spots. 3, 2, 1, GO! Everyone is now in survival.
3. Last player or team standing wins.
4. **Reset** puts back blocks, chests, mobs, rules, positions and inventories. **Play again** resets and starts over with the same settings.

Set **Match** to "First to 3 wins", for example, and the next round starts by itself until someone gets there.

## The panel

| Tab | What's in it |
| --- | --- |
| Round | Quick setups, three slots for your own, how people get items (timer, item limit, copy of your kit, random loot), match length, clean-up |
| Items | Click items to ban them, or switch to "only allow these". Search, or mark whole groups at once |
| Fight | Map and size, spacing, shrinking border, supply drops, lives, time limit, teams, hearts, healing per kill, outlining the last two, grace period |
| Rules | Keep inventory, PvP, healing, hunger, damage types, enchantments, glowing arrows, scoreboard, difficulty, time, weather |
| Mobs | Mob limit, hostile and peaceful mobs, block breaking |
| Players | Who plays, who watches, and who is on which team |

Hover over any setting for an explanation. Your settings are remembered.

## Maps

Every map is round, has a border and comes in small (48 blocks across), medium (80) and large (128). Auto picks one that fits the number of players. They are built in the sky above you and removed by Reset.

| Map | How it plays |
| --- | --- |
| My world | Fight right where you're standing |
| Colosseum | Open sand and a few pillars. Straight-up melee |
| Frozen Lake | Slippery ice and spikes. Fast, slidy fights |
| Sky Islands | Thin bridges. Knock people off |
| Lava Bridges | Narrow paths over lava. Hold the middle |
| Jungle | Trees and bushes. Sneak and ambush |
| Maze | Tight corridors and blind corners |
| Canyon | Tall mesas with ramps. High ground and bows |
| Surprise me | A different one of these every round |

## Good to know

- The scoreboard, supply drops and results also show for friends without the mod.
- Spectral arrows turn into normal arrows during a round unless you switch on **Glowing arrows** in Rules.
- Reset undoes changes made since Go. It still works after quitting and coming back.
- **Keep changes** (behind Reset) returns items and rules but leaves the damage.
- Advancements and statistics earned during a round are not undone.

## Building

Needs Java 25.

```
./gradlew build
./gradlew runClientGameTest
```

The jar ends up in `build/libs`. The second command plays full rounds in a real game window.
