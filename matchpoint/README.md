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
3. Win the round: be the last one standing, get the most kills, survive the infected, or one of the other goals.
4. **Reset** puts back blocks, chests, mobs, rules, positions and inventories. **Play again** resets and starts over with the same settings.

**+1 minute** gives everyone more time while gathering. **Pause** freezes the whole fight.

## The panel

| Tab | What's in it |
| --- | --- |
| Play | Twelve ready-made games, how people get items, starter gear, the map, and your own setups to save or share as text |
| Winning | How to win a round, lives, time limit, sudden death, and how to win the whole match |
| Items | **Banned items**: ban whole groups by name or single items. **Loadouts**: make kits for everyone to use |
| Players | Who plays or watches, teams, a loadout per player, hearts, handicaps, rewards for kills, all-time records |
| Rules | Twists, outlines, shrinking border, supply drops, tracker compass, PvP, damage, what's on screen |
| World | Time, weather, mobs, monster waves, difficulty, fire and TNT, what Reset puts back |

Hover over any setting for an explanation. Your settings are remembered.

## Winning

| Goal | How to win the round |
| --- | --- |
| Last one standing | Run out of lives and you're out |
| Most kills | You keep coming back. Most kills when time is up |
| King of the hill | You keep coming back. Hold the ring in the middle long enough |
| Juggernaut | One player is huge and strong. Kill them to take over, and be it long enough |
| Arms race | Every kill gives you the next, worse weapon. Get a kill with the last one |
| Infection | Whoever dies joins the infected. Survive until time runs out, or be the last to turn |

A match can be one round, a set number of rounds, or first to a score. The winner is decided by round wins, kills, points, time survived or damage dealt. The next round starts by itself, and a tie means an extra round.

## Twists

Pick one in **Rules**, or let Surprise choose a new one every round: moon jumps, super speed, tiny players, giants, vampires, swapping places, glass hearts, ghosts, TNT rain, lucky dip, blackout and more. The list explains each one.

## Commands for friends

These work without the mod.

| Command | What it does |
| --- | --- |
| `/ready` | Done gathering |
| `/loadout` | Choose a loadout, when the host lets everyone pick |
| `/mapvote` | Vote for a map. Clicking one in chat does the same |
| `/records` | Wins, kills and best streaks in this world |

## Loadouts

Make as many as you like in **Items > Loadouts**. Click items to add them, or **Copy mine** to use what you're carrying, enchantments included. They're saved on your computer until you delete them.

Everyone can get the same one, a random one each round, or choose for themselves in chat. To give one person something different, use the **Players** tab.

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
| Town | Two-floor houses around a square. Room to room, or shoot from windows |
| Mushrooms | Climb giant mushrooms, jump down onto slime |
| Volcano | A steep climb to a crater full of lava |
| Players vote | Everyone votes between four random maps |
| Surprise me | A different one of these every round |

## Good to know

- The scoreboard, supply drops and results also show for friends without the mod.
- Random loot is completely random: every allowed item is just as likely.
- Bans and item limits don't apply to loadouts. You made them, so you get exactly what you put in.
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
