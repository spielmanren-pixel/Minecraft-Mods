# One Brain: design

Status: waiting for approval. Nothing is built yet.

## What it is and why

2, 3 or 4 friends control **one** Minecraft character together. Each person has
part of the controls, and the parts swap on a timer. It is for a group of three
friends, so three players is the main mode. The fun is the shouting: nobody can
do anything useful alone.

## Goals

- Works really well when **only the host** has the mod.
- Friends who also install it get a better version automatically, in any mix.
- 2, 3 and 4 player versions in one mod, chosen in a menu.
- Minecraft Java 26.4.1, on Fabric.

## Not included

- Bedrock Edition, or more than 4 players.
- Finding or connecting friends over the internet. They join the host's world
  the way they normally would.
- Brain Freeze (rejected).

It has failed if anyone feels like they are just watching, or if a friend
without the mod feels like a second-class player.

## Roles

**2 players**

| Role | Controls |
|---|---|
| Body | Walk, sprint, swim, jump, sneak, hotbar, place, use, eat, shield |
| Brain | Look, attack, mine, inventory, crafting, dropping |

**3 players**

| Role | Controls |
|---|---|
| Legs | Walk, sprint, swim, jump, sneak |
| Head | Look, attack, mine |
| Hands | Hotbar, place, use, eat, shield, inventory, crafting, dropping |

**4 players**

| Role | Controls |
|---|---|
| Legs | Walk, sprint, swim |
| Head | Look, jump, sneak |
| Right Arm | Attack, mine, hotbar |
| Left Arm | Place, use, eat, shield, inventory, crafting, dropping |

Chests, furnaces and other screens belong to whoever has the inventory. The
world does not pause while they are open.

## Menu

The host opens it with a key (default `O`). It has three tabs.

**Main**

| Setting | Choices | Default |
|---|---|---|
| Players | 2, 3, 4 | 3 |
| Switch every | 30 sec to 30 min, or never | 5 min |
| Random timing | on/off (switch comes at 50% to 150% of the set time) | off |
| Countdown | 0 to 30 sec | 5 sec |
| Switch order | take turns, random | take turns |
| Swap on death | on/off | on |
| Preset | Chill, Normal, Chaos, Surprise Me | Normal |

Buttons: Start/Stop, Swap Now, Reset.

**Fun stuff** (each on/off; all off in Normal)

| Option | What happens |
|---|---|
| Swap when hurt | Losing 3 or more hearts at once shuffles roles |
| Mystery roles | You are not told your new role |
| Hiccups | Random little jumps |
| Butterfingers | Sometimes drops the held item |
| Dizzy switch | Screen wobbles after a swap |
| Sneeze | A sneeze knocks the body backward |
| Sleepwalking | The body wanders by itself for 3 seconds |
| Opposite day | Walking controls reverse for 15 seconds |
| Mutiny | If everyone but one player votes, roles swap now (two players: both) |
| Lucky swap | Each swap gives a random gift or curse for 60 seconds |
| Growth spurt | The body changes size on every swap |
| Sugar rush | Sweet food gives super speed, then a crash |
| Double agent | One player secretly gets a sabotage mission each round |

Shared slider: how often random events happen (rare, normal, constant).

**Report card**: shown when the game stops or the dragon dies. Gives awards such
as Most Deaths Caused, Worst Driver, Best Aim and Biggest Butterfingers.

Presets: Chill turns off swap on death and uses 10 minutes. Chaos uses 1 minute,
random timing and most fun options. Surprise Me picks at random.

## Approaches considered

1. **Host's mod does everything, with optional extras for friends (picked).**
   Friends need nothing installed. More work, and unmodded friends have a few
   rough edges (below).
2. **Everyone must install it.** Smoothest and simplest, but fails the main goal.
3. **Friends spectate the body using Minecraft's own spectator camera.** Easy to
   build, but the game stops sending mouse movement while the camera is on
   something else, so an unmodded friend could never be Head. Rejected.

## How it works

- The shared body is the **host's own character**, using the host's inventory.
- Each unmodded friend is an invisible, invulnerable rider on an invisible seat
  at the body's eyes. They see from the body's position, and their game keeps
  sending what it normally sends: movement keys, look, clicks, hotbar, inventory.
- The host's game keeps only the inputs that match each friend's current role
  and applies them to the body. Everything else is ignored.
- Friends' screens mirror the body's health, hunger, hotbar and inventory.
- Friends' own items, position and game mode are saved to disk before the game
  starts and restored when it stops, when they leave, or after a crash.
- Role, timer and countdown appear in the action bar, titles and sounds, which
  need no mod.
- Friends with the mod are detected on joining. They get properly locked
  controls, smoother camera and mining, a real role display, and a read-only
  view of the menu.
- Host performance: send only what changed, no work while the mode is off, and
  no scanning of the world.

Checked in the 26.4.1 game code: held movement keys are sent as seven on/off
values, and look is not sent while the camera is on another entity. The riding
seat method itself still needs proving in a running game.

## Known rough edges without the mod

- A friend who is not Head can nudge their own view briefly before it is pulled
  back. It never moves the body.
- Head's aim and Legs' walking reach the body after normal internet delay.
- The settings menu is on the host's screen only.

## If something goes wrong

- Player leaves: timer pauses and the body is frozen and safe. The host can wait
  or continue with fewer players. One player left ends the game.
- Fewer players than the chosen mode: Start is disabled and says why.
- Extra people in the world play normally.
- Death: everyone respawns with the body, with normal item rules.
- Portals: everyone travels with the body.

## Build order

1. Prove the riding seat with one unmodded player: look, walk, mine, place,
   inventory. If a part fails, stop and bring the options back.
2. Roles and swapping for 2, 3 and 4 players.
3. Menu and saved settings.
4. Fun stuff and report card.
5. Extras for friends with the mod.

Tests cover role tables, timing, voting, and saving/restoring items, plus an
in-game run with unmodded players. The final feel needs a real session with the
three friends.

## Left to the builder

Code structure, art, sounds, exact event odds, mission list, and camera
smoothing. Defaults above are proposals and can change.
