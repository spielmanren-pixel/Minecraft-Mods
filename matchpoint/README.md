<img src="art/banner.png" alt="Matchpoint" width="640">

# Matchpoint 5.2

Bed Wars, Sky wars, Spleef, Murder mystery and 20 more games in your own Minecraft world, with friends or bots. When it's over, your world and everyone's items are back to exactly how they were.

For Minecraft Java 26.4.1 with Fabric. Only the host needs the mod. Friends can join with plain Minecraft and get the same menus as pictures in a chest.

- [Install](#install)
- [New in 5.2](#new-in-52)
- [Games](#games)
- [Bed Wars](#bed-wars)
- [Maps](#maps)
- [Build your own](#build-your-own)
- [Playing with friends](#playing-with-friends)
- [Stats and leaderboards](#stats-and-leaderboards)
- [For the owner](#for-the-owner)
- [Commands](#commands)

## Install

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) 0.20.1 or newer for Minecraft 26.4.1.
2. Put [Fabric API](https://modrinth.com/mod/fabric-api) for 26.4.1 and the Matchpoint jar in your `mods` folder.
3. Open a world and press **K**, or press Esc and click **Matchpoint**.

Updating? Replace the old jar with the new one. Your settings, presets, loadouts, maps, stats and replays stay.

On a dedicated server, put both jars on the server. The first operator who joins becomes the owner. `/mp owner <name>` hands it to someone else.

## New in 5.2

**New**

- A lobby in the sky with two parkours, a dropper, slime soccer, quick PvP and practice for bridging, clutches, bow, bed breaking and fireball jumps
- Your own maps: build one, save it, and change it later. Also for Bed Wars and Sky wars, with your friends
- Kill cam: your last seconds through the killer's eyes
- Two new Bed Wars maps, Pirate cove and Clockwork
- Six more Bed Wars settings. They're all off, so the normal game stays the way you know it
- In Build battle, players come up with what to build
- A bar with everyone who's still in while you watch
- Move the score and the timer wherever you like
- Bots look around, take cover, miss and run like people do

**Fixed**

- The X closes the menu, and Play again plays again
- Your own page opens in the menu instead of a chest
- Highlights sit right on their buttons

**Gone**

- Daily challenges, levels, the wardrobe, bets, awards, Game Night, and a lot of games, maps, twists, sounds and hints that only got in the way

The jar is about a third of the size it was.

## Games

| | |
| --- | --- |
| **Fights** | Last one standing, Most kills, Sky wars, One in the chamber, Arms race, Juggernaut |
| **Teams** | Bed Wars, Bridge battle, Capture the flag, King of the hill |
| **Party games** | Knock-off, Spleef, Sumo, Rising lava, Hot potato, Build battle, Anvil rain, Glass bridge, Slime soccer |
| **Hide and bluff** | Murder mystery, Prop hunt, Infection |
| **All together** | Boss battle, Monster siege |

Play one round, several, first to a score, or a tournament. Any game can have bots, 20 twists such as moon jumps and lucky blocks, 10 heroes with a power on F, cards between rounds, and 1.8.9 or modern PvP.

## Bed Wars

Every line-up from 1v1 to ten players on their own, and from 2v2 to 5v5. Shop, prices, forges, upgrades, traps, diamonds, emeralds, bed gone and sudden death all work the way you're used to. Eleven looks for the islands.

Everything can be changed too: speed, prices, starting gear, bed cover, extra lives after the bed, buying your bed back, fading blocks, swapping islands and more. All of it starts out off.

## Maps

| | | | |
| :---: | :---: | :---: | :---: |
| <img src="art/maps/colosseum.png" alt="Colosseum" width="190"><br>Colosseum | <img src="art/maps/frozen_lake.png" alt="Frozen Lake" width="190"><br>Frozen Lake | <img src="art/maps/sky_islands.png" alt="Sky Islands" width="190"><br>Sky Islands | <img src="art/maps/jungle.png" alt="Jungle" width="190"><br>Jungle |
| <img src="art/maps/maze.png" alt="Maze" width="190"><br>Maze | <img src="art/maps/canyon.png" alt="Canyon" width="190"><br>Canyon | <img src="art/maps/town.png" alt="Town" width="190"><br>Town | <img src="art/maps/volcano.png" alt="Volcano Island" width="190"><br>Volcano Island |
| <img src="art/maps/cherry_grove.png" alt="Cherry Grove" width="190"><br>Cherry Grove | <img src="art/maps/desert.png" alt="Desert" width="190"><br>Desert | <img src="art/maps/harbor.png" alt="Pirate Harbor" width="190"><br>Pirate Harbor | <img src="art/maps/castle.png" alt="Castle Siege" width="190"><br>Castle Siege |
| <img src="art/maps/rooftops.png" alt="Rooftops" width="190"><br>Rooftops | <img src="art/maps/giants_room.png" alt="Giant's Room" width="190"><br>Giant's Room | <img src="art/maps/winter_village.png" alt="Winter Village" width="190"><br>Winter Village | <img src="art/maps/haunted_manor.png" alt="Haunted Manor" width="190"><br>Haunted Manor |

Every map comes in small, medium, large or any size you set. You can also play in your own world, right where you're standing, or let everyone vote.

## Build your own

- **Maps**: `/mp map` saves what you built. Mark the starts, flags, beds and forges with the wand, then play on it or put it in the vote.
- **Presets**: every setting of a game under one name, one click away on the first page.
- **Loadouts**: a full set of items to fight with, so nobody has to gather.

## Playing with friends

- **Let friends in** on the Players page opens your world to everyone in the same network.
- Friends see the same menu as you, without the Owner page. You choose whether they can change settings or start games.
- Everyone can vote for the map, pick a team, or sit out.
- Lost your connection? Your place is kept, and you're back in when you rejoin.
- Every match is recorded. `/replay` plays the last one again from every angle.

## Stats and leaderboards

Your stats count over all your worlds. Bed Wars has a page of its own.

The worldwide leaderboard works by itself. It gets names, player ids and scores, and nothing else. Rounds with bots don't count. `/mp leaderboard hide` takes you off it, and `/mp leaderboard off` turns it off for your games.

To run your own on a free Cloudflare account, follow the steps in the [leaderboard folder](../leaderboard).

## For the owner

Only you see this page. The server refuses anyone else, even operators and friends with the mod.

- A page for every player: bring them to you, freeze, heal, protect, let fly, shrink, message, or watch through their eyes
- Pranks, from loud to so slow that they take a while to notice. All harmless, and one click undoes everything
- Events during a fight, slow motion, time and weather

## Commands

You can click everything, or type it. `/mp help` has the whole list.

| | |
| --- | --- |
| `/mp` | The menu |
| `/mp me` | Your own page |
| `/mp mode <game>` | Pick a game |
| `/mp map <name>` | Pick or save a map |
| `/mp preset <name>` | Load a preset |
| `/mp bots 5 hard` | Play with bots |
| `/mp find <word>` | Search for a map, game, twist or setting |
| `/mp stats <name>` | Stats |
| `/mp sitout` | Watch instead of play |
| `/ready` | Say you're ready |
| `/t <message>` | Talk to your team |
| `/ping`, or B with the mod | Mark a spot for your team |
| `/watch <name>` | Watch someone when you're out |
| `/idea <text>` | Suggest something for Build battle |
| `/again` | Play the last game again |
| `/mp go`, `stop`, `pause`, `skip`, `reset`, `lobby` | For the owner |

## Building

Needs Java 25.

```
./gradlew build
./gradlew runClientGameTest
```

The jar ends up in `build/libs`. The second command plays full games in a real game window.
