# Matchpoint: design

**What it is.** A Fabric mod (Minecraft Java 26.4.1) for playing quick rounds with friends: everyone
gathers items, gets spaced out evenly, is counted down 3-2-1, and fights in survival. One button puts
the world back. Only the host needs the mod.

**Goals**
- Small button beside Options in the pause menu, visible only to the person who runs the game.
- One tabbed panel: Round, Items, Fight, Rules, Mobs, Players. Go / Stop / Reset always visible.
- Lots of options, but settings that don't apply right now are hidden.
- Reset restores blocks, container contents, animals, rules, time, weather and players.

**Non-goals.** Bedrock, custom blocks or items, anything a vanilla friend would need to install.

**Approaches considered**
1. *Remember every change from Go and undo it* (picked): instant, works live, only touches what changed.
2. Copy the world folder and swap it back: exact, but everyone must leave the world.
3. Separate arena dimension: clean, but people want to play in their own world.

**Gather modes.** Timer; Item limit (N slots each, starts when everyone is ready, optional time cap);
Copy my kit (everyone gets the host's inventory); Random loot. `/ready` works for vanilla players.
The item list can mean "ban these" or "only allow these", with one-click groups.

**Fight.** Spacing, time limit, lives, teams, grace period, hearts, shrinking border, glow.
Last one standing wins; on time-up, most lives then most health wins.

**Safety**
- Inventories, positions and game modes are saved at the first Go and handed back on Reset.
- Undo data is saved with the world, so quitting mid-round doesn't lose the ability to reset.
- "Keep changes" is offered next to Reset.

**Limits.** On a dedicated server the mod must be on the server. Changes made before pressing Go are
not tracked.

## Added after the first design

- **Other ways to get items:** item limit, copy of the host's kit, and random loot, beside the timer. Only the settings for the chosen one are shown.
- **Maps:** seven round maps with borders, each in three sizes, built in the sky and removed by Reset. Each has its own play style: open melee, slippery, knock-off, narrow paths, hiding, corridors, high ground.
- **Quick setups** and a one-line summary above Go, so a round can be started without opening other tabs.
- **Extra rules:** lives, teams, shrinking border, grace period, hearts, same-item limit, enchantments on or off.
- Respawned players are moved one tick after respawning, because the game attaches their connection to the new player only after the respawn event.

## Version 1.1

- **Renamed** from Scramble to Matchpoint, with a new logo (`matchpoint/art/icon.svg`). Old settings and undo data are picked up.
- **Matches:** first to N wins. The world resets and the next round starts by itself 10 seconds after a win.
- **Scoreboard and results** use the vanilla sidebar and chat, so friends without the mod see them. Whatever the world showed there before comes back on Reset.
- **Own setups:** three slots on the Round tab. They leave out who plays and team picks, which depend on who is online.
- **Fight extras, all off by default:** supply drops, healing per kill, outlining the last two players.
- **Teams** can be picked per player in the Players tab; everyone else evens out the sizes.
- **Random loot:** always a bow with arrows when allowed, never two pieces for the same armor slot, potions with effects, mostly useful items. No spectral or tipped arrows.
- **Glowing arrows** are off by default: spectral arrows become normal ones during a round.
- **Copy my kit** reuses the first kit when playing again, not what the host had left.

## Version 1.2

- **Panel** rearranged into Play, Winning, Items, Players, Rules and World, most used first. Settings that don't apply are hidden. Go turns into +1 minute while gathering and Pause while fighting.
- **Goals:** last one standing, most kills, king of the hill. **Matches:** one round, a number of rounds, or first to a score; won by round wins, kills, points, survival or damage. Ties get extra rounds, three at most.
- **Loadouts** live on the host's computer in `config/matchpoint/loadouts.json` and are sent along with Go. For everyone, per player, random, or chosen in chat with `/loadout`. The item list doesn't apply to them.
- **Item groups** no longer overlap, except Everything netherite. Unmarking a group leaves items that another fully marked group covers. Tipped arrows and creeper eggs that old group buttons banned unasked are allowed again once, when old settings are read.
- **Random loot** picks evenly from all allowed items. This replaces the 1.1 behaviour of favouring useful items.
- **Spectral arrows** are left alone. They have their own group with tipped arrows for anyone who wants to ban them.
- **Outline players** can flash three times every minute, or show only the leader.
- **Also new:** twists, sudden death, starter gear, what you keep after dying, rewards per kill, an extra heart for whoever is behind, no hit cooldown, health under names, lightning, no building.
- Everything uses vanilla effects, attributes, chat and scoreboards, so friends still need nothing installed.

## Version 1.3

- **Goals:** juggernaut, arms race and infection, all in Winning. An arms race hands out its own items, so the item settings disappear. Infection makes its own two sides, so teams don't apply.
- **Lists:** goal, map and twist open a list that explains every choice, since there are too many to click through.
- **Play:** four more ready-made games, one of them random. Maps can be voted on in chat while gathering, or for 20 seconds when there is no gathering. Setups can be copied and pasted as text, without who plays, teams, handicaps or loadouts.
- **Maps:** Town, Mushrooms and Volcano.
- **Rules:** five more twists, a tracker compass, how small the border gets and where supplies land. The last two only show when they apply.
- **Players:** handicaps, bounties, dropped heads, and records kept in the world's folder. Reset leaves the records alone.
- **World:** monster waves that count towards the mob limit.
- A wait before coming back, for every goal where you do.
- Still vanilla only for friends: compasses, heads, boss bar, chat and scoreboard teams.

## Version 1.4

- **One list of options** (`Options.java`) says for every setting what it's called, its range, and when it shows. The host's panel and the friends' menu are both drawn from it, so they can't drift apart. A test checks that every setting is in it.
- **No more ready-made games.** Own setups take their place: named, up to 50, first six on the Play tab. Setups and copied text hold every setting, loadouts included; the 1.3 slots are imported.
- **Details show only when they matter.** Sliders have fine steps at the low end and bigger ones further on, and a right-click types any number.
- **Several twists at once**, each with its own strength. Moon jumps and lead boots, and tiny and giant, replace each other.
- **Goals:** capture the flag, protect the king, emerald rush, assassins, hot potato, monster siege.
- **Kill rewards, bounties, starter gear and supply drops** can be any items.
- **The friends' menu** uses the game's own dialogs, so it needs no mod. Clicks come back as custom click packets, not commands: many commands in a row get a player kicked for spam. The server checks every click again, and only listed fields can be changed.
- **Shared or own settings:** the owner's panel sends its settings to the server while the menu is on, and takes over what friends change. Friends' own settings are kept in the world's folder.
- **Owner tab:** rights per person, power over players and the round, and own gear. The gear is in `config/matchpoint/owner-gear.json`, separate from loadouts, so it never ends up in a setup, in copied text, or with friends. Item bans leave it alone until the round ends.
- Everything the owner does goes through the same check as starting a game: the host of the world, or an operator on a dedicated server.
