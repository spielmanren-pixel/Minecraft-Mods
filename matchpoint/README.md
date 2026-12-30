<img src="art/banner.png" alt="Matchpoint: Gather. Fight. Reset. Repeat." width="640">

# Matchpoint 4.0

A game night in your own Minecraft world. 27 ways to play, 20 maps, Bed Wars, heroes, tournaments and replays, and when it's over your world and everyone's items go back to exactly how they were.

For Minecraft Java 26.4.1 with Fabric. **Only the host needs the mod.** Friends join with plain Minecraft and get the same menus, made of chests and chat. With the mod on their side too, everything looks a little nicer. If someone has an older version, nothing breaks: they get the same pages as someone without it.

- [Install](#install)
- [Your first game](#your-first-game)
- [Ways to play](#ways-to-play)
- [Maps](#maps)
- [Presets](#presets)
- [Playing with friends](#playing-with-friends)
- [Stats and leaderboards](#stats-and-leaderboards)
- [Watching and replays](#watching-and-replays)
- [For the owner](#for-the-owner)
- [Commands](#commands)

## Install

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) 0.20.1 or newer for Minecraft 26.4.1.
2. Put [Fabric API](https://modrinth.com/mod/fabric-api) for 26.4.1 and the Matchpoint jar in your `mods` folder.
3. Open a world and press **K**, or press Esc and click the small **M** button beside **Options**.

Coming from an older version? Put the new jar in place of the old one. Your settings, saved setups, loadouts, records and replays all come along.

On a dedicated server, put both jars on the server. The first operator who joins becomes the owner. `/matchpoint owner <name>` hands it to someone else.

## Your first game

The first time you open the menu it lights up one thing at a time, and you click it. Four clicks later you have a game set up and saved. Friends who join for the first time pick what everyone sees when they win, and say what they'd like to play. It shows once. `/mp tour` brings it back.

What happens in a game:

1. **Go!** puts everyone's items away safely and builds the map, high above your world.
2. Everyone gathers items, picks a loadout or a hero, or starts right away. That's up to you.
3. 3, 2, 1, fight.
4. A summary shows how everyone did, and the world goes back to how it was: blocks, chests, animals, items, all of it. That also works if the game crashes halfway.

## Ways to play

**Fights**

- **Last one standing**: Run out of lives and you're out. The last player or team left wins.
- **Most kills**: You keep coming back. Most kills when time runs out wins, or be first to a number of kills.
- **One in the chamber**: You get one arrow, and it always kills. A kill gives you another. Miss, and all you have left is a sword. First to enough kills wins.
- **Arms race**: Everyone starts with the same weapon. Each kill gives you the next, worse one. Get a kill with the last one to win.
- **Juggernaut**: One player is huge, strong and always outlined. Kill them to take over. Be the juggernaut for long enough to win.
- **Assassins**: Everyone gets a secret target. Only killing your target counts, and then you get a new one.

**Take and hold**

- **King of the hill**: You keep coming back. Hold the ring, alone or with your team, for long enough.
- **Three zones**: Stand in a zone to make it yours. Every zone you own keeps scoring, also while you're somewhere else. First to enough points wins.
- **Capture the flag**: Teams. Walk into the other team's flag to grab it, then run it back to your own base. A flag lies where its carrier fell for a while, and its own team brings it back by touching it.
- **Protect the king**: Teams. Everyone keeps coming back for as long as their king lives. Kill the other king, then finish the team.
- **Bed Wars**: Your team has an island, a forge and a bed. You keep coming back while the bed stands. Buy gear at the shop, cross the void, and break everyone else's bed.
- **Emerald rush**: Emeralds keep appearing. Carry enough of them to win. Die and you drop them all.

**Party games**

- **Hot potato**: Hit someone to pass on the potato. Whoever holds it when time runs out explodes. Last one left wins.
- **Knock-off**: Nobody loses hearts. Every hit you take makes the next one throw you further, until someone sends you off the edge.
- **Sumo**: Push everyone off the ring. It keeps getting smaller. Last one on it wins.
- **Spleef**: Dig the snow out from under each other. Fall through the last floor and you're out.
- **Crumbling floor**: The floor falls away behind you, so never stop running. Drop off the last floor and you're out.
- **Color call**: A color is called. Get onto it before the rest of the floor vanishes. It gets faster every time.
- **Paint war**: Every block you walk on turns your color. Whoever has painted most of the floor when time runs out wins.
- **Rising lava**: The lava keeps rising. Climb, build and knock others in. The last one out of it wins.
- **Build battle**: Everyone builds the same thing on a plot of their own. Then you visit them all together and give stars.

**Hide and bluff**

- **Infection**: Someone starts infected. Whoever dies joins them. Survive until time runs out, or be the last to turn.
- **Freeze tag**: Taggers freeze whoever they hit. Stand next to a frozen friend to thaw them. Freeze everyone, or hold out until time runs out.
- **Prop hunt**: Hiders turn into blocks and seekers have to find them. Whoever is found starts seeking too.
- **Murder mystery**: One of you is the murderer and only they know it. Collect gold for a bow and work out who. Shoot the wrong one and you're out too.

**All together**

- **Monster siege**: Everyone together against waves of monsters. Survive them all to win. Also good on your own.
- **Boss battle**: All of you against one giant boss that slams, charges and calls for help. It gets angrier the less health it has.

A match can be one round, a number of rounds, first to a score, or a **tournament**: two sides at a time while the others watch and bet, with a tree that everyone can look at.

### Bed Wars

One to ten teams: every line-up from 1v1 to 1v1v1 and up to ten players alone, and 2v2 to 5v5. Each island has a forge, a shop and team upgrades. Diamonds and emeralds are further out, beds break in the end, and dragons finish what's left. There are seven kinds of islands, and settings for speed, prices, starting gear, how beds are covered, building height and more. Everyone can put their own favorites on the first page of the shop.

### Game Night

Party games in a row. Everyone meets on an island in the sky, runs to the game they want next, and wins stars. At the end, someone gets the crown. `/mp night 7` starts one with seven games.

### On top of any game

- **1.8.9 or modern fighting** (Rules > Fighting): click fast, block with your sword and keep the combo, or wait for your swing. It works in every game, with sliders for damage, knockback and arrows.
- **47 twists**, as many at once as you like: moon jumps, giants, vampires, red light green light, hot feet, ghosts, magnets, musical chairs and more. Most have a slider.
- **14 heroes**, each with a power on the swap-hands key (F), and a much bigger one that fills up while you fight.
- **Cards between rounds**: pick one of three small powers that stay with you for the match. Whoever is behind gets more to choose from.
- **Surprises in the fight**: meteor showers, creeper deliveries, chicken rain, whirlwinds and more, by chance or because whoever is out voted for it.
- **Second chance**: the first time you're out, you fight the next one who's out on a small platform above the map. Whoever wins comes back in.
- **Swap what everyone picked**: you gather it, somebody else gets it.
- Loot chests, supply drops, bounties, monster waves, a shrinking border, rewards for kills, help for whoever is behind.

## Maps

| | | | |
| :---: | :---: | :---: | :---: |
| <img src="src/main/resources/assets/matchpoint/textures/maps/colosseum.png" alt="Colosseum" width="190"><br>**Colosseum** | <img src="src/main/resources/assets/matchpoint/textures/maps/frozen_lake.png" alt="Frozen Lake" width="190"><br>**Frozen Lake** | <img src="src/main/resources/assets/matchpoint/textures/maps/sky_islands.png" alt="Sky Islands" width="190"><br>**Sky Islands** | <img src="src/main/resources/assets/matchpoint/textures/maps/lava_bridges.png" alt="Lava Fortress" width="190"><br>**Lava Fortress** |
| <img src="src/main/resources/assets/matchpoint/textures/maps/jungle.png" alt="Jungle" width="190"><br>**Jungle** | <img src="src/main/resources/assets/matchpoint/textures/maps/maze.png" alt="Maze" width="190"><br>**Maze** | <img src="src/main/resources/assets/matchpoint/textures/maps/canyon.png" alt="Canyon" width="190"><br>**Canyon** | <img src="src/main/resources/assets/matchpoint/textures/maps/town.png" alt="Town" width="190"><br>**Town** |
| <img src="src/main/resources/assets/matchpoint/textures/maps/mushrooms.png" alt="Mushrooms" width="190"><br>**Mushrooms** | <img src="src/main/resources/assets/matchpoint/textures/maps/volcano.png" alt="Volcano Island" width="190"><br>**Volcano Island** | <img src="src/main/resources/assets/matchpoint/textures/maps/cherry_grove.png" alt="Cherry Grove" width="190"><br>**Cherry Grove** | <img src="src/main/resources/assets/matchpoint/textures/maps/desert.png" alt="Desert Battleground" width="190"><br>**Desert Battleground** |
| <img src="src/main/resources/assets/matchpoint/textures/maps/harbor.png" alt="Pirate Harbor" width="190"><br>**Pirate Harbor** | <img src="src/main/resources/assets/matchpoint/textures/maps/castle.png" alt="Castle Siege" width="190"><br>**Castle Siege** | <img src="src/main/resources/assets/matchpoint/textures/maps/swamp.png" alt="Misty Swamp" width="190"><br>**Misty Swamp** | <img src="src/main/resources/assets/matchpoint/textures/maps/crystal_cavern.png" alt="Crystal Cavern" width="190"><br>**Crystal Cavern** |
| <img src="src/main/resources/assets/matchpoint/textures/maps/sunken_city.png" alt="Sunken City" width="190"><br>**Sunken City** | <img src="src/main/resources/assets/matchpoint/textures/maps/rooftops.png" alt="Rooftops" width="190"><br>**Rooftops** | <img src="src/main/resources/assets/matchpoint/textures/maps/moon.png" alt="The Moon" width="190"><br>**The Moon** | <img src="src/main/resources/assets/matchpoint/textures/maps/giants_room.png" alt="Giant's Room" width="190"><br>**Giant's Room** |

Every map comes in small, medium and large, or any size you set, and brings its own time of day, light and sounds. Auto picks a size that fits how many you are. You can also fight in your own world, right where you're standing.

Let everyone vote, or let it surprise you. Right-click a map in the list to leave it out of both.

## Presets

Matchpoint comes with no presets of its own. You make them: set a game up the way you like it, click **Save as a preset...**, and give it a name and a picture. From then on it's one click on the first page. A preset holds every single choice on every page, loadouts included.

- When you change something after picking one, it says so, and you can save the changes or go back.
- Right-click a preset for its name, picture and place, or to copy it as text for a friend. They click **Paste one...**.
- Threw one away by mistake? **Bring back** is right there.
- Friends who may change settings see the same presets, and can make their own.
- `/mp preset <name>` picks one, `/mp go <name>` starts it.

Setups that you saved in an older version are presets now.

## Loadouts

A loadout is a full set of items to fight with, so nobody has to gather. Give everyone the same, let everyone pick their own from a page of pictures, or make it a surprise every round.

- **Items > Loadouts** has all of them in a row. Click items to add them, click two places to swap them, and press a number to put something on the hotbar.
- Start from what you carry, or click **Surprise me** for one that's made up on the spot: a knight, an archer, a trickster, an alchemist and more, hardly ever the same twice.
- Double-click an item to enchant it, name it, or make it never break.
- **Undo** takes back anything, also throwing one away. Ctrl+C and Ctrl+V send a loadout to a friend as text.
- Without the mod: `/mp loadout` shows them, and `/mp saveloadout <name>` makes one from what you wear and carry.

## The menu

| Page | What's on it |
| --- | --- |
| Home | Game Night, your presets, and every way to play |
| This game | What matters most about the game you picked |
| Stats | Everyone's stats, today's challenges, and the leaderboards |
| Goal | What you play for, the map, lives, what happens when you die, and how to win the match |
| Items | How everyone gets items, banned items, loadouts, starter gear |
| Extras | Twists, heroes, cards, surprises, supply drops, rewards and bounties |
| Players | Who plays, teams, hearts and handicaps |
| Rules | Fighting, building, healing, the start, the border, tracking |
| World | Time, weather, mobs, waves, fire and TNT, what goes back afterwards |
| Display | What's on everyone's screen, the summaries, and the fun around it |
| Owner | Only for you |

Hover over anything for an explanation, and right-click a slider to type a number. **Find** (Ctrl+F) finds anything by a word: type "volcano" and press Enter to play there, or "pvp" for everything about fighting. Ctrl+Z undoes, the number keys switch pages, and Ctrl+Enter is the green button.

**You**, or `/mp me`, is everyone's own page: getting ready, watching, voting, betting, what they'd like to play, today's challenges, and their own settings for sounds, titles, hints, damage numbers, and what their wins and kills look like.

## Playing with friends

- **What does everyone want?** Everyone can say what they'd like to play, and it shows as a heart on that game in your menu. Or click **Let everyone vote**: everybody gets a page with a few games, and whatever wins starts by itself.
- **Bets** on who wins. `/bet` shows how likely everyone is to win, and being right about someone unlikely is worth the most points. They never cost anything.
- **Round and match summaries**: the podium, everyone's numbers, awards (also silly ones), how the fight went over time, and rivalries. You choose what's on them, in which order. `/mp summary copy` puts it on your clipboard for the group chat.
- **Play of the game**: the best moment of the round plays again for everyone, and one click saves it.
- **Cheers and tomatoes**: whoever watches can cheer for someone, or throw a tomato that does nothing at all.
- **Snowballs in the break**: between two rounds of a match, everyone is back on the ground and every swing throws a snowball. They only push a little.
- **Gravestones** with last words where someone went down.
- **Rematch**: once everyone clicks **[Play again]**, the same game starts again.
- **Teams** have names like the Red Rascals and the Blue Biscuits, and `/mp teamname` lets them choose their own. There's team chat with `/t`, fair teams, `/here` to show your team where you are, and `/ping` to mark what you see for them, through walls and with how far it is.
- **The scoreboard** counts down to what's next: a supply drop, full chests, monsters, the border or sudden death. Tab shows it too, with how you're doing.
- Someone's connection drops? Their place is kept, and they're back in where they left.

## Stats and leaderboards

Everything you do is kept for good, over all your worlds: wins, kills, streaks, your best game, map and weapon, rivals, badges in bronze, silver and gold, and a level. Every day there are three **challenges**, the same three for everyone, for extra points.

There's a **worldwide leaderboard** too, and nobody has to set anything up for it. Every round counts on it by itself, also those that friends host. It gets names, player ids and scores, and nothing else. It never slows down the game, and rounds played without internet are sent later.

`/mp leaderboard hide` takes you off it. Whoever hosts can turn it off for all their games with `/mp leaderboard off`. To use one of your own, on your own free Cloudflare account, follow the steps in the [leaderboard folder](../leaderboard).

## Watching and replays

Whoever watches, or is out, floats around as their own head, solid and with their own face. Everyone sees them, also whoever else is watching. Nobody can hit, push or bump into them. **Players > Heads of whoever watches** turns it off.

Watch through someone's eyes, follow the leader, or let the camera find the action by itself with `/watch auto`.

Every match is recorded while you play, whether anyone has the mod or not: every move, swing, hit, arrow, item and block. `/replay` or **Owner > Replays** plays the last match again:

- Everyone flies around freely, or looks through a player's eyes, or follows them from behind.
- Pause, a quarter of the speed up to eight times, back and forward, straight to the next knock-out or the best moments, and a timeline to drag.
- Save a round or a whole match for good.

Nothing in your world changes. The players and blocks you see are only on the screen.

## For the owner

Only you see this page, and the server refuses anyone else who tries, also friends with the mod or operators.

- **Friends' menu**: let friends change settings, start games or both, and decide whether their games wait for your yes. They get your menu without this page, with the mod or without it.
- **Every player has a page**: bring them, freeze, heal, protect, boost, let fly, shrink, launch, message, watch through their eyes, stop them from building or chatting, put them in or take them out.
- **35 pranks and 30 slow ones** that take a while to notice. None of them hurt anyone or break anything, and **Undo all** takes back everything.
- **During a fight**: supply drops, meteor showers, swapping places, sudden death and more, one click each.
- **The whole world**: slow motion, day and night, weather.
- **My own gear**: as strong as you like, one click away in every world.

Without the mod you have all of this in `/mp powers`.

## Commands

Everything works by clicking, and can be typed too. `/mp help` lists all of it, and Tab fills in names.

| Command | What it does |
| --- | --- |
| `/mp` | The menu |
| `/mp me` | Your own page |
| `/ready` | Done gathering, or ready for the next round |
| `/t <message>` | Talk to your team. On its own, all your chat goes there |
| `/watch <name>`, `next`, `best`, `auto`, `free` | Watch someone once you're out |
| `/bet`, `/bet <name>` | Everyone's chances, and guess who wins |
| `/cheer`, `/tomato` | For whoever you're watching |
| `/mapvote` | The page to vote for a map |
| `/again` | Vote for a rematch |
| `/here` | Show your team where you are |
| `/ping`, or B with the mod | Mark what you're looking at, just for your team |
| `/quiet` | No sounds from Matchpoint, just for you |
| `/loadout` | The page to pick a loadout |
| `/mp wish` | Say what you'd like to play |
| `/mp poll` | Let everyone vote on what to play next |
| `/mp find <word>` | Find a map, a game, a twist or a setting |
| `/mp mode <game>`, `/mp preset <name>`, `/mp savepreset <name>` | Set up a game by typing |
| `/mp stats <name>`, `/mp top` | Stats and leaderboards |
| `/mp summary` | The last round again. Also `match`, `all` and `copy` |
| `/mp how`, `round`, `who`, `twists` | Look something up |
| `/mp sitout` | Watch the next games instead of playing |
| `/mp tour` | Be shown around again |
| `/mp go`, `stop`, `pause`, `more`, `skip`, `reset`, `night` | For the owner: the buttons, typed |

## Good to know

- Reset undoes what changed since Go!, also after quitting and coming back. **Keep changes** leaves the world as it is and still gives everyone their items back.
- Bans and item limits don't apply to loadouts. You made them, so everyone gets exactly what you put in.
- Advancements and statistics earned during a round stay.

## Building

Needs Java 25.

```
./gradlew build
./gradlew runClientGameTest
```

The jar ends up in `build/libs`. The second command plays full games in a real game window. The maps' pictures come from `tools/dev/matchpoint/Pictures.java`, which draws them from above without starting the game.
