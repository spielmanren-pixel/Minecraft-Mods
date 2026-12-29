<img src="art/banner.png" alt="Matchpoint: Gather. Fight. Reset. Repeat." width="640">

# Matchpoint

A Fabric mod for Minecraft Java 26.4.1. Grab whatever you want from creative, get spread out, fight, then put the world back exactly how it was.

Only the host needs the mod. Friends can join with plain Minecraft.

## Install

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) 0.20.1 or newer for Minecraft 26.4.1.
2. Put [Fabric API](https://modrinth.com/mod/fabric-api) for 26.4.1 and the Matchpoint jar in your `mods` folder.
3. Open a world, press Esc, and click the small **M** button beside **Options**, or just press **K** (you can change the key at the bottom of the Play tab).

Updating from Scramble, the old name? Delete the old Scramble jar. Your settings and any round you haven't reset yet carry over.

On a dedicated server, put both jars on the server. The first operator who joins becomes the owner, and only they get the panel. To hand it to someone else, type `/matchpoint owner <name>` (the owner or the server console can).

## A round

1. **Go!** saves everyone's items, empties inventories and gives everyone time to gather.
2. Everyone is moved to evenly spaced spots. 3, 2, 1, GO! Everyone is now in survival.
3. Win the round: be the last one standing, get the most kills, survive the infected, or one of the other goals.
4. **Reset** puts back blocks, chests, mobs, rules, positions and inventories. **Play again** resets and starts over with the same settings.

**+1 minute** gives everyone more time while gathering. **Pause** freezes the whole fight, and **Resume** counts down 3, 2, 1 before it goes on, so nobody is caught off guard.

## The panel

| Tab | What's in it |
| --- | --- |
| Play | Quick start (Classic, Team battle, Chaos, Surprise me), how people get items, starter gear, the map, twists, your own setups to save or share as text, and the key that opens this menu |
| Winning | The goal and its details, lives, time limit, sudden death, and how to win the whole match |
| Items | **Banned items**: ban whole groups by name or single items. **Loadouts**: make kits for everyone to use |
| Players | Who plays or watches, teams, hearts, handicaps, rewards for kills, bounties, help for whoever is behind, all-time records |
| Rules | The start, outlines, shrinking border, supply drops, tracker compass, PvP, damage, what's on screen |
| World | Time, weather, mobs, monster waves, difficulty, fire and TNT, what Reset puts back |
| Owner | Only for you: what friends may do, your own gear, and a page for every player |

Details only show up once you turn on what they belong to. Hover over any setting for an explanation, and right-click a slider to type an exact number. Your settings are remembered.

**Find** (or Ctrl+F) finds any setting by a word and opens its tab with it picked out. **You** opens a page just for you: how to play the goal, your sounds, getting ready, watching the next player, a rematch and your records. Friends without the mod find the same page behind **You...** in their menu, or with `/mp me`. Ctrl+Z undoes your last change. In Controls you can give your own page, and watching the next player, a key of their own.

A saved setup or copied text holds every single choice in every tab, loadouts included. Your first three setups have a button on the Play tab. All of them, and copying or pasting a setup as text, are behind **Save, copy or paste setups...**.

## The Owner tab

Only the owner sees or uses this, and the server refuses anyone else who tries, even friends who have the mod or are operators. In a world you host, that's you. On a dedicated server it's the one operator who owns it.

- **Friends' menu**: friends get a menu that looks like your panel, with the same tabs and the same Go!, Stop and Reset buttons, whether they have the mod or not. They open it with `/matchpoint` or the Quick Actions key (G). Friends who have the mod get your very panel instead, with K or the button in the Esc menu: the same tabs and buttons, without the Owner tab, setups or making loadouts. **See their menu** shows you the menu without the mod, without your powers. One line says what new friends can do: just play, start games, change settings, or both. You also choose whether everyone shares your settings or has their own, and whether a friend's game waits for your OK.
- **My own gear**: save gear for yourself, as strong as you like, and get all of it with one click. **Make OP gear** fills it for you, and **Enchant all** goes up to level 255. It stays saved in every world until you delete it, and it's never part of a setup you share.
- **Players**: one line for each player. Click it for their own page:
  - **Move and hold**: bring them to you, go to them, swap places with them, freeze, let fly, and **Watch them**: see through their eyes in spectator mode, then click again to come back where you were
  - **Help**: heal, protect, an extra life
  - **Boosts**: speed, strength, jump boost or invisible. Each stays on until you turn it off, also after they die
  - **Just for fun**: launch them into the air, a harmless lightning bolt, make them glow, make them tiny or a giant
  - **Give them**: a copy of what you hold, or one of your own gears
  - **Troll them...**: harmless pranks. Scares: jumpscare, fake creeper, fake TNT, creeper hiss, cave noise, lights out. Mess with them: spin, dizzy, pumpkin head, shuffle hotbar, butterfingers, yeet, glass cage, cobweb. Silly: chicken rain, snail, moon jump, hungry, teleport nearby, demo screen. Nothing hurts anyone or breaks anything, fake creepers and TNT are only on their screen, and cages, cobwebs, pumpkins and chickens go away by themselves. **Troll everyone...** on the Everyone page does the same for everyone but you. **Slow burn** pranks stay on until you turn them off and do something small now and then, so they take a while to notice: item swap, hotbar drift, hand roulette, slowly shrinking or growing, sticky shoes, short arms, heavy pockets, always peckish, hiccups, sneezes, footsteps, bee in the ear, phantom ouch, own little cloud, phantom blocks, wobbly view, lag spikes, chilly, fake level up. Turning one off puts everything back, and **Undo all my powers** on the Everyone page turns everything off at once
  - **Stop them from**: building, opening chests, using items, fighting, or chatting. It lasts until you allow it again, also after they leave or the server restarts.
  - **Their menu**: whether they can change settings or start games
  - **This round**: take them out or put them in, empty their items, kick
- Every power you use shows a short green line above your hotbar, like "Froze Alex", so you know it worked.
- **Everyone at once**: the same for everyone but you (lightning and giving what you hold too), healing, flying and boosts for everyone with you, stopping all friends from something, allowing everything again, a message on everyone's screen, and during a fight a supply drop, monsters, swapping places, sudden death, or ending the round.
- **The whole world**: game speed (slow motion, normal or fast, for everything at once, back to normal after the round), day or night, and a clear sky, rain or a storm.
- **Without the mod**: the owner gets the same powers from **Owner powers...** in `/matchpoint`. Pick a player, everyone, or the world, then a short page of buttons. Kick, emptying items, sudden death and ending the round ask Sure? first.

## Replays

Every match is recorded while you play: every player's moves, where they look, how they stand, what they hold and wear, every swing and hit, and every block that changes in the arena. Nobody needs the mod for this.

In the **Owner tab > Replays**, or with `/replay` if you don't have the mod, you can watch the last match again once it's over:

- Everyone is put in spectator mode and can fly around freely. The players show up with their own skins and names, and the blocks look exactly as they did. Items and arrows lying around now are hidden until it's over, so nothing floats.
- Each round starts with its countdown, where the map is built. **Back** goes to the gathering before it.
- A match that's stopped before anyone fought doesn't replace the last real one.
- You get the controls: **Pause**, **Slower** and **Faster** (a quarter of the speed up to eight times), **Back** and **Forward** by 10 or 30 seconds, **To the fight** to skip gathering, **Next knock-out** to jump to a few seconds before someone goes down, and a button for every round of the match.
- **Save this round** or **Save the match** keeps it for good. **Saved replays...** lists them to watch or delete.
- **Stop replay** puts everyone back where they were, in the game mode they had. That also happens if someone leaves, or the server stops.

Only the owner can start or control a replay, and it can't start while a match is going on. Nothing in the world changes: the players and blocks you see are only shown on screen. Mobs, arrows and dropped items aren't part of a replay. If you fly far away from the arena, blocks there show as they are now.

## Fun with friends

In **Players > Fun with friends**:

- **Bets**: before the fight, everyone can guess who wins, also who's watching. Click a name in chat or type `/bet <name>`. Whoever guessed right gets a shout-out.
- **Shout-outs**: first blood, revenge when you take out whoever took you out, and after the round one Highlights line with the best streak, the most damage and who never gave up.
- **Rematch vote**: after a round, everyone gets a **[Play again]** button in chat (or `/again`). Once everyone who plays has clicked it, the same game starts again, without anyone opening a menu.

Whoever watches, or is out, floats around as their own head, solid and with their own face. Everyone sees them, also whoever else is watching. Nobody can hit, push or bump into them. **Players > Who's playing > Heads of whoever watches** turns it off.

Always on:

- **Who got you**: when someone takes you out, you see who, with what, and how many hearts they had left.
- **Team chat**: in a team round, `/t <message>` talks to just your team.
- **You took out...**: a takedown shows on your screen with a ding that climbs with your streak.
- **Your round**: after every round, each player gets one line with their kills, deaths, damage and best streak, and their place when everyone plays for themselves.
- **You're out**: whoever is knocked out hears how many are still in and that they can fly around and watch.

In **Players > Teams**, **Fair teams** spreads whoever wins most in this world over the teams, so the best players don't all end up together.

## The scoreboard

The list at the side of everyone's screen shows the round's goal as its title, and everyone in the order they're placed, best first. It shows lives, match stars, kills, the weapon level in an arms race, the crown of a king, and what the goal counts, like flags or seconds on the hill. Whoever is out says so, and while gathering it shows who's ready.

In a team or infection round each side gets a line with how many are still in and its total, with its players under it. With more players than fit, each side shows its best ones.

In **Rules > On screen** you can turn it off, and choose **Team lines**, **Number the places**, **Show streaks** (3 or more kills in a row) and **Show deaths**.

## Winning

| Goal | How to win the round |
| --- | --- |
| Last one standing | Run out of lives and you're out |
| Most kills | You keep coming back. Most kills when time is up, or first to a number |
| King of the hill | You keep coming back. Hold the ring long enough. It can move around |
| Capture the flag | Teams. Bring the other team's flag to your own base |
| Protect the king | Teams. You keep coming back for as long as your king lives |
| Emerald rush | Carry enough emeralds. Die and you drop them all |
| Assassins | Everyone has a secret target, and only that kill counts |
| Juggernaut | One player is huge and strong. Kill them to take over, and be it long enough |
| Hot potato | Hit someone to pass it on. Whoever holds it when time runs out is out |
| Arms race | Every kill gives you the next, worse weapon. Get a kill with the last one |
| Infection | Whoever dies joins the infected. Survive until time runs out, or be the last to turn |
| Monster siege | Everyone together against waves of monsters. Also good on your own |
| Surprise me | A different one every round |

A match can be one round, a set number of rounds, or first to a score. The winner is decided by round wins, kills, points, time survived or damage dealt. The next round starts by itself, and a tie means an extra round.

## Twists

Pick as many as you like in **Play > Twists**. There are 29: moon jumps, super speed, giants, bouncy ground, fire fists, mirror, anvils from the sky, thunderstorms, potion roulette and more. Most have a slider for how strong they are or how often they happen. **Surprise twists** adds random ones every round.

## Commands for friends

These work without the mod.

| Command | What it does |
| --- | --- |
| `/matchpoint` or `/mp` | Opens the menu, when the owner turned it on for you. With the mod, K does the same |
| `/mp me` | Your own page: how to play, sounds, getting ready, watching, your records |
| `/matchpoint how` | How the goal being played works |
| `/ready` | Done gathering |
| `/loadout` | Choose a loadout, when the host lets everyone pick |
| `/mapvote` | Vote for a map. Clicking one in chat does the same |
| `/records` | Wins, kills and best streaks in this world |
| `/bet <name>` | Guess who wins, until the fight is 15 seconds in |
| `/again` | Vote to play the same game again, after a round |
| `/t <message>` | Talk to just your team |
| `/watch <name>`, `/watch next`, `/watch best`, `/watch free` | Once you're out: watch a player, switch to the next one, follow the leader, or fly on your own again |
| `/quiet` | Turns Matchpoint's sounds off just for you |
| `/here` | Shows your team where you are, and how far that is from each of them |
| `/mp round` | Everyone's kills, damage and lives in this round so far |
| `/mp who` | Everyone here and how they're doing |
| `/mp stats <name>` | Someone's results in this world |
| `/mp sameitems` | While gathering: what you took last round, back in your inventory |
| `/mp sitout` | Watch the next games instead of playing, until you type it again |
| `/mp gg` | Say good game to everyone, once a round |
| `/mp twists` | This round's twists and what they do |
| `/mp join` | Asks the owner to let you play in the round that's going on |
| `/mp go`, `stop`, `pause`, `more`, `skip` | For the owner: the panel's buttons, typed |
| `/mp powers <name>` | For the owner: your powers, or straight to one player's page. `/mp who` has a **[Powers]** button beside each name for you |
| `/matchpoint owner` | Who owns Matchpoint on a dedicated server. With a name, hands it over |

## Loadouts

Make as many as you like in **Items > Loadouts**. Click items to add them, or **Copy mine** to use what you're carrying, enchantments included. They're saved on your computer until you delete them.

Everyone can get the same one, a random one each round, or choose for themselves in chat. To give one person something different, use the **Players** tab.

## Maps

Every map is round, has a border and comes in small (48 blocks across), medium (80) and large (128), or any size you set. Auto picks one that fits the number of players. They are built in the sky above you and removed by Reset.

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
| Cherry Grove | Rolling hills under cherry trees, a pond, and a shrine in the middle worth holding |
| Players vote | Everyone votes between a few random maps |
| Surprise me | A different one of these every round |

## Good to know

- The scoreboard, supply drops and results also show for friends without the mod.
- Health shows under names and in the list of players (Tab). Below 3 hearts you hear a soft heartbeat, and what someone drops when they die glows for 30 seconds. Both can be turned off in Rules > Hints and help.
- Whoever is out gets clickable names in chat to watch a player through their eyes, or types `/watch <name>`.
- Only the owner ever sees the Owner tab, with or without the mod.
- In the last 10 seconds of a timed fight, a tick and a countdown above the hotbar.
- After a hit, you see how much it did and how many hearts are left (Rules > Hints and help > Hit info).
- Watchers see in the dark, follow the next player when the one they watch is out, and are brought back if they fly more than 300 blocks off (Night vision for watchers).
- With loadouts, your hotbar comes in the order you used last round.
- `/quiet` turns Matchpoint's sounds off just for you. `/matchpoint help` lists what everyone can do, and new players hear it once when they join.
- In the panel, Ctrl+Z undoes your last change, and every tab has **Reset this tab**.
- The owner can send a message to one player from their page.
- Every hint below can be turned off in **Rules > Hints and help**: a one-line explanation of a new goal and a summary of the round at the countdown, a tip each round, a title for the final two, the safe timer after coming back, the kill feed and assists, a heads-up before the border closes, monsters come, supplies drop or time runs out, warnings for breaking gear, the last arrows and hunger, armor that goes on by itself, which way the nearest enemy is in a long standoff, and seeing through the eyes of whoever got you.
- Supply drops, the hill ring and the juggernaut show how far they are and which way.
- Capture the flag: whoever carries a flag sees the way home, and the team that lost it sees who has it and where.
- Emeralds: you see how many you carry and which way the nearest loose one is.
- Kings: everyone sees how their king is doing and where they are, and the king is reminded to stay alive.
- Assassins: your target line says which way they are, and warns you when your own hunter is close.
- Infection: the infected see the nearest survivor, and survivors see the nearest infected.
- Hot potato: everyone sees who has it and how close they are.
- Most kills and arms race: your kills or weapon, next to whoever leads. Siege: how many monsters of the wave are left.
- Holding Tab shows the goal, the map, the time, how many are still in and how you're doing (Rules > On screen > Round info in Tab).
- Between rounds of a match, `/ready` cuts the break short once everyone is. After a match the owner can start the rematch without waiting.
- `/t` on its own sends your chat to your team until you type it again. With **Team chat by default** (Players), that's how it starts, and a line starting with ! goes to everyone.
- The owner's last three powers are one click away, and player pages have buttons for the previous and next player.
- Everyone on a Matchpoint server gets the button in the pause menu: the panel, the menu, or their own page.
- Messages above the hotbar wait their turn: a hit, a warning or a heads-up stays readable before ongoing lines, like the ring or the item count, come back.
- During a fight, **Stop** asks Sure? first, in the panel and in the menu without the mod, so a round never ends by a slip.
- Hover over the kill feed to see what did it and how many hearts the winner of that fight had left. With **Hit sound** (Rules > Hints and help) a soft tick tells you your sword or fist landed.
- Under the winner's name, everyone sees how it went for them: "You won!", or which place they came.
- While gathering, the bar says who it's still waiting for once only one or two are left. The map vote says how many votes the map got.
- The panel opens on the tab and at the spot where you left it, and players with the mod get one line in chat per game with the key that opens it.
- Your own page shows how you're doing during a fight.
- With teams, everyone hears above the hotbar when a teammate goes down or is out.
- Kills within 5 seconds of each other count up: **Double kill!**, **Triple kill!** and so on (Players > Shout-outs).
- When more than one player hurt you, you see who did how much when you go down.
- Rivals: once two players have taken each other out 3 times or more in this world, going down shows how it stands between them.
- Sit out: `/mp sitout`, or **Sit out the next games** on your page, lets you watch instead of playing until you change it again, without asking the owner. A rematch doesn't wait for whoever sits out.
- `/mp who` shows everyone's connection speed (ping), red when it's slow.
- The kill feed's hover says how far away a long shot came from.
- The first number of the countdown shows the goal and the map under it.
- At the end of a round, winners hear a bright sound and everyone else who played a soft low note.
- The bar between rounds shows who leads the match so far.
- Stepped away? Someone who hasn't moved for a minute while everyone gathers gets a "Still there?" title and a bell, and the owner gets a **[Sit them out]** button (`/mp sitout <name>`), so one missing player doesn't hold the game up.
- The **Go!** button's hover says how many players it starts with, and the settings it uses.

### New in 3.5

- New map, **Cherry Grove**: soft hills under pink cherry trees, a pond, and a raised stone shrine in the middle that's worth holding.
- New twists:
  - **Heart steal**: every kill gives you more hearts (1 to 5 a kill, up to 20 extra), until you die.
  - **Last stand**: drop to your last heart and you get a burst of strength, speed and protection, once a life.
  - **Radar**: every so often (20 seconds unless you change it) everyone glows through walls for 3 seconds, with a ping.
- Winners get a shower of sparks and a firework bang at the end of a round, and a puff of soul flames marks where someone falls.
- **[Say gg]** after each round (or `/mp gg`) tells everyone good game, once a round.
- `/mp twists` lists this round's twists and what they do.
- Players nearby see "X makes a last stand!" when someone's last stand kicks in.
- The final score of a match has a **[Say gg]** button too.
- The panel's player list says who is sitting out, for friends with the mod as well as the owner.
- Leaving in the middle of a fight gives the kill to whoever hurt you last, in the 10 seconds before.
- `/watch best`, or **[Leader]** in chat and **Watch the leader** on your page, follows whoever has the most kills.
- The panel's status line, the menu without the mod and your own page show how the round stands: time left, how many are ready or still in, or when the next round starts.
- An owner without the mod gets **[+1 minute] [Fight now]** in chat when gathering starts, and **[Pause] [End the round]** when the fight does. End the round only puts the command in the chat box, so it takes an Enter to go through.
- `/matchpoint how` between games also says what the next game will be.
- In **Find**, Enter opens the first setting found.
- In the panel, the number keys switch tabs: 1 is Play, 2 Winning, and so on.
- Hovering over the Matchpoint button in the Esc menu shows how the round stands.
- The owner hears a soft bell when someone asks to join a round.
- When someone writes your name in chat, you hear a soft ding (not with `/quiet`).
- Your own page shows your record in this world when there's no fight on.
- Once the border is within 60 blocks of you, holding Tab says how far it is.
- After a game, an owner without the mod gets **[Play again]** in chat.
- When gathering starts, **[Same items as last round]** in chat, or on your page, puts back what you took into the last fight (`/mp sameitems`). Anything banned now stays out.
- When gathering ends, everyone gets one line with what they're taking into the fight. With an item limit, filling your last slot gives you an **[I'm ready]** button.
- During the countdown you see who you're up against, or how many are on your team. Anyone who starts with more or fewer hearts than the rest is told.
- While nobody can fight yet, a timer above the hotbar says for how long, with a tick in the last 3 seconds.
- Coming back shows **You're back!** with the lives you have left, and going down to your last life shows **Last life!**. Once you're out of a round where everyone plays for themselves, you see which place you came.
- Ending someone's streak of 3 or more is a shout-out.
- Watching someone shows their streak and lives too, and hovering over a name in the list of players to watch shows their health and kills. When the round ends, you get your own view back.
- With teams, the results add up each team's kills. Hovering over **[Play again]** shows what the game would be. The last 3 seconds before the next round of a match tick down above the hotbar.
- `/mp who` lists everyone here and how they're doing, and `/mp stats <name>` shows someone's results in this world. Both are on your page too, with **Who's here**.
- In a team round, your page has a button for where your chat goes: your team or everyone.
- Replays have **Last knock-out** next to Next knock-out.
- Someone who joins while everyone is still picking items is in that round, with a ready button (not with loadouts, which are chosen at the start).
- Hovering over a loadout or a map to vote for, in chat or on your page, shows what's in it or how the map plays. So does hovering over the map that won the vote.
- Joining during a fight says how the round stands: the time left and how many are still in.
- Team chat gives teammates a soft blip, so a call in the middle of a fight isn't missed.
- While Reset puts the world back, the bar at the top shows how far along it is.
- **Watchers talk among themselves** (Players): during a fight, what players who are out type only reaches others who are out or watching, and the owner, so nobody gives away where someone hides. Off unless you turn it on.
- Getting ready, or not, gives a small sound of its own. `/quiet` is remembered in the world, so it stays off after a restart.
- Gathering without a time limit: when some are still not ready after 30 seconds, the owner gets a button to start the fight without waiting.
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
