# One Brain

You and your friends share one body. One of you walks, one looks around, one
has the hands, and every few minutes everybody swaps.

Works with 2, 3 or 4 players on Minecraft Java Edition 26.4.1. **Only the
person hosting the world needs the mod.** Friends can join with normal
Minecraft.

## Set it up (host only)

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) for Minecraft
   26.4.1.
2. Put the One Brain file and [Fabric API](https://modrinth.com/mod/fabric-api)
   for 26.4.1 in your `mods` folder.
3. Open a world and let your friends join it the way they normally would.
4. Press **B** to open the menu, tick your friends, and press **Start**.

You can change the key in Options > Controls. The menu is also on the pause
screen.

## Who does what

| Players | Roles |
|---|---|
| 2 | **Body:** walk, sprint, swim, jump, sneak, hotbar, place, use, eat<br>**Brain:** look, attack, mine, inventory, crafting |
| 3 | **Legs:** walk, sprint, swim, jump, sneak<br>**Head:** look, attack, mine<br>**Hands:** hotbar, place, use, eat, inventory, crafting |
| 4 | **Legs:** walk, sprint, swim<br>**Head:** look, jump, sneak<br>**Right Arm:** attack, mine, hotbar<br>**Left Arm:** place, use, eat, inventory, crafting |

Chests and other screens open for whoever has the inventory.

## Good to know

- The shared body is the host's character, with the host's items.
- Friends' own items, position and game mode are kept safe and come back when
  the game stops, even if someone leaves or the game crashes.
- If someone leaves, the body freezes and can't be hurt until they're back. The
  host can also choose to go on without them.
- For a mutiny, type `/onebrain mutiny`. Turn it on in the Fun Stuff tab first.
- Friends who also install the mod get steadier controls, a list of who has
  what on screen, and a look at the menu.
- Without the mod, a friend who isn't the head can wiggle their own view for a
  moment before it snaps back. The body doesn't move.

## For developers

`./gradlew build` runs the rule tests and the server tests.
`./gradlew runClientGameTest` checks the menu. `tools/friend-check.sh` hosts a
world and joins it with unmodified copies of Minecraft that press real keys.
