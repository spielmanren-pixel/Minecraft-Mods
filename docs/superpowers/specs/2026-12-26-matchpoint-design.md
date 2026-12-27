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
