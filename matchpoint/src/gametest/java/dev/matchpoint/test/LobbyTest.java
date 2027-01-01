package dev.matchpoint.test;

import static dev.matchpoint.test.TestWorld.*;

import dev.matchpoint.ArenaMap;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Peek;
import dev.matchpoint.Phase;
import dev.matchpoint.Settings;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/** The lobby: arriving, everything there is to do in it, and going from there to a game and back. */
public class LobbyTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!wanted("lobby") && !wanted("lobbygames")) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			BlockPos middle = server.computeOnServer(s -> {
				Peek.lobbyWaits(true);
				for (int i = 1; i <= 2; i++) join(s, "Friend" + i);
				host(s).setGameMode(GameType.SURVIVAL);
				host(s).getInventory().setItem(3, new ItemStack(Items.DIAMOND_PICKAXE));
				friend(s, "Friend1").getInventory().setItem(0, new ItemStack(Items.EMERALD, 7));
				return host(s).blockPosition();
			});
			context.waitTicks(20);
			Map<String, String> before = server.computeOnServer(s -> snapshot(s.overworld(), middle, 40));
			server.runOnServer(s -> check(Peek.partyMapProblems().isEmpty(), "Every block in the arenas exists: " + Peek.partyMapProblems()));
			if (wanted("lobby")) {
				arrives(context, server);
				climbs(context, server);
				climbsHigh(context, server);
				water(context, server);
				kicks(context, server);
				drops(context, server);
				houses(context, server);
				fights(context, server);
				visits(context, server);
				practices(context, server);
				fields(context, server);
				close(server);
			}
			if (wanted("lobbygames")) games(context, server);
			server.runOnServer(s -> {
				same(before, snapshot(s.overworld(), middle, 40), "Everything is put back after all of that");
				check(host(s).getInventory().getItem(3).is(Items.DIAMOND_PICKAXE) && host(s).getInventory().getItem(0).isEmpty(), "And so are their things");
				check(friend(s, "Friend1").getInventory().getItem(0).getCount() == 7, "Everyone's");
				check(host(s).gameMode() == GameType.SURVIVAL && host(s).blockPosition().closerThan(middle, 3), "Where they were");
				check(host(s).getTeam() == null, "And they bump into each other again");
			});
			if (wanted("lobby")) byItself(context, server);
		} finally {
			Peek.lobbyWaits(true);
		}
	}

	private static void open(TestServerContext server) {
		long from = System.currentTimeMillis();
		int at = server.computeOnServer(MinecraftServer::getTickCount);
		action(server, "lobby", null);
		waitFor(server, Phase.LOBBY, 1200);
		int took = server.computeOnServer(s -> s.getTickCount() - at);
		Matchpoint.LOGGER.info("LOBBY open after {} ticks, {} ms", took, System.currentTimeMillis() - from);
	}

	private static void close(TestServerContext server) {
		action(server, "lobby", null);
		waitFor(server, Phase.IDLE, 1200);
	}

	/** Puts the host somewhere and gives their game a moment to notice. */
	private static void put(ClientGameTestContext context, TestServerContext server, java.util.function.Supplier<Vec3> to, int wait) {
		server.runOnServer(s -> host(s).teleportTo(to.get().x, to.get().y, to.get().z));
		context.waitTicks(wait);
	}

	private static void arrives(ClientGameTestContext context, TestServerContext server) {
		open(server);
		context.waitTicks(40);
		context.takeScreenshot("lobby-arrive");
		server.runOnServer(s -> {
			for (ServerPlayer p : s.getPlayerList().getPlayers()) {
				check(p.gameMode() == GameType.ADVENTURE && p.blockPosition().closerThan(Peek.island(), 30), p.getPlainTextName() + " is in the lobby");
				check(!p.hurtServer(p.level(), p.damageSources().generic(), 5), "Nothing hurts here");
				int things = 0;
				for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (!p.getInventory().getItem(i).isEmpty()) things++;
				check(things == 1 && p.getInventory().getItem(0).is(Items.NETHER_STAR), "They only carry the menu: " + things);
			}
			check(host(s).onGround(), "The host stands on it");
			ServerPlayer late = join(s, "Friend3");
			check(late.blockPosition().closerThan(Peek.island(), 30) && late.getInventory().getItem(0).is(Items.NETHER_STAR), "Whoever joins lands in the lobby");
			late.teleportTo(late.getX(), Peek.island().getY() - 20, late.getZ());
		});
		context.waitTicks(3);
		server.runOnServer(s -> check(friend(s, "Friend3").getY() > Peek.island().getY() - 2, "Whoever falls off is put back"));
		context.waitTicks(25);
		server.runOnServer(s -> check(pushes(host(s)) == net.minecraft.world.scores.Team.CollisionRule.NEVER && pushes(friend(s, "Friend1")) == net.minecraft.world.scores.Team.CollisionRule.NEVER, "And nobody pushes anyone around"));
	}

	private static void climbs(ClientGameTestContext context, TestServerContext server) {
		put(context, server, () -> Peek.step(0), 6);
		server.runOnServer(s -> check(Peek.doing(host(s)).equals("Climb") && host(s).getInventory().getItem(8).is(Items.OAK_DOOR), "Standing on the plate starts the parkour: " + Peek.doing(host(s)) + " " + host(s).onGround()));
		List<Integer> rests = server.computeOnServer(s -> Peek.rests());
		put(context, server, () -> Peek.step(rests.get(1)), 6);
		context.takeScreenshot("lobby-climb");
		// Down into the pond.
		put(context, server, () -> Peek.step(1).add(3, -1, 0), 8);
		server.runOnServer(s -> check(host(s).position().distanceTo(Peek.step(rests.get(1))) < 1.5, "Whoever falls is back on their checkpoint: " + host(s).position().subtract(Peek.step(rests.get(1)))));
		// Up there is a lot of wood that isn't part of the way.
		Vec3 wood = server.computeOnServer(s -> Peek.wood());
		Matchpoint.LOGGER.info("LOBBY: wood next to the way at {}", wood);
		check(wood != null, "There's wood to cheat on");
		put(context, server, () -> wood, 8);
		server.runOnServer(s -> check(host(s).position().distanceTo(Peek.step(rests.get(1))) < 1.5 && Peek.doing(host(s)).equals("Climb"), "Nobody walks on the wood: " + host(s).position().subtract(Peek.step(rests.get(1)))));
		for (int i = 2; i < rests.size(); i++) {
			int at = rests.get(i);
			put(context, server, () -> Peek.step(at), 6);
			if (i == rests.size() - 1) context.takeScreenshot("lobby-top");
		}
		server.runOnServer(s -> {
			check(Peek.best("parkour", host(s)) > 0, "The time counts: " + Peek.best("parkour", host(s)));
			check(Peek.doing(host(s)).isEmpty() && host(s).getInventory().getItem(0).is(Items.NETHER_STAR), "And then it's over");
		});
	}

	/** The hard one goes around the island, and falling there is falling into nothing. */
	private static void climbsHigh(ClientGameTestContext context, TestServerContext server) {
		put(context, server, () -> Peek.sky(0), 6);
		server.runOnServer(s -> check(Peek.doing(host(s)).equals("Climb"), "The hard parkour has a plate of its own"));
		List<Integer> rests = server.computeOnServer(s -> Peek.skyRests());
		// The first jump is the one most people miss.
		put(context, server, () -> Peek.sky(1).add(1.5, -1, -2.5), 30);
		server.runOnServer(s -> check(Peek.doing(host(s)).equals("Climb") && host(s).position().distanceTo(Peek.sky(0)) < 1.5, "Whoever misses the first jump tries it again: " + Peek.doing(host(s)) + " " + host(s).position().subtract(Peek.sky(0))));
		put(context, server, () -> Peek.sky(rests.get(1)), 6);
		context.takeScreenshot("lobby-sky");
		put(context, server, () -> Peek.sky(rests.get(1) + 1).add(1.5, 0, -1.5), 30);
		server.runOnServer(s -> check(host(s).position().distanceTo(Peek.sky(rests.get(1))) < 1.5, "Whoever falls there is back on their checkpoint, too: " + host(s).position().subtract(Peek.sky(rests.get(1)))));
		for (int i = 2; i < rests.size(); i++) {
			int at = rests.get(i);
			put(context, server, () -> Peek.sky(at), 6);
		}
		context.takeScreenshot("lobby-sky-top");
		server.runOnServer(s -> check(Peek.best("sky", host(s)) > 0 && Peek.doing(host(s)).isEmpty(), "It has times of its own: " + Peek.best("sky", host(s))));
	}

	/** The fountain's water is drawn, and it never stands still. */
	private static void water(ClientGameTestContext context, TestServerContext server) {
		put(context, server, () -> Vec3.atBottomCenterOf(Peek.island()).add(-5.5, 0, 12.5), 10);
		context.runOnClient(c -> {
			c.player.setYRot(-145);
			c.player.setXRot(-8);
		});
		context.waitTicks(4);
		java.awt.image.BufferedImage one = Shots.bare(context, "lobby-fountain-1");
		context.waitTicks(4);
		java.awt.image.BufferedImage two = Shots.bare(context, "lobby-fountain-2");
		int w = one.getWidth(), h = one.getHeight(), pale = 0;
		for (int x = w / 4; x < w * 3 / 4; x++) for (int y = h / 4; y < h * 3 / 4; y++) {
			int c = one.getRGB(x, y);
			if ((c & 255) > 225 && (c >> 8 & 255) > 205 && (c >> 16 & 255) > 165 && (c & 255) > (c >> 16 & 255) + 8) pale++;
		}
		double moves = Shots.changed(one.getSubimage(w / 4, h / 4, w / 2, h / 2), two.getSubimage(w / 4, h / 4, w / 2, h / 2), 30);
		Matchpoint.LOGGER.info("LOBBY the fountain: {} of the picture moves, {} dots of pale water", String.format(java.util.Locale.ROOT, "%.3f", moves), pale);
		check(moves > 0.04, "The water of the fountain moves: " + moves);
	}

	/** A run at the ball, and a shot at the goal. */
	private static void kicks(ClientGameTestContext context, TestServerContext server) {
		double before = Math.max(0, server.computeOnServer(s -> Peek.best("goals", host(s))));
		put(context, server, () -> Peek.pitch().add(-2, 0, 0), 6);
		server.runOnServer(s -> check(Peek.doing(host(s)).equals("Kickabout") && Peek.lobbyBall().distanceTo(Peek.pitch()) < 1.5, "The ball waits in the middle: " + Peek.lobbyBall()));
		context.runOnClient(c -> {
			c.player.setYRot(-90);
			c.player.setXRot(20);
		});
		context.waitTicks(3);
		context.takeScreenshot("lobby-soccer");
		server.runOnServer(s -> Matchpoint.game().onSwing(host(s)));
		context.waitTicks(4);
		server.runOnServer(s -> check(Peek.lobbyBall() == null || Peek.lobbyBall().x > Peek.pitch().x + 2, "A swing shoots it: " + Peek.lobbyBall()));
		until(server, s -> Peek.lobbyBall() == null, 100);
		until(server, s -> Peek.lobbyBall() != null, 60);
		server.runOnServer(s -> {
			check(Peek.lobbyBall().distanceTo(Peek.pitch()) < 1.5, "After a goal it's back in the middle");
			check(Peek.best("goals", host(s)) == before + 1, "And it counts for good: " + Peek.best("goals", host(s)));
		});
		put(context, server, () -> Peek.pitch().add(-1, 0, -9), 4);
		server.runOnServer(s -> check(Peek.doing(host(s)).isEmpty(), "Walking off is all it takes to stop"));
	}

	/** Down the shaft: through every hole, and then onto a floor. */
	private static void drops(ClientGameTestContext context, TestServerContext server) {
		put(context, server, () -> Peek.well().add(2.4, 0, -3.9), 5);
		context.runOnClient(c -> {
			c.player.setYRot(35);
			c.player.setXRot(60);
		});
		context.waitTicks(3);
		context.takeScreenshot("lobby-dropper");
		server.runOnServer(s -> {
			check(Peek.doing(host(s)).equals("Dropper"), "At the edge of the shaft: " + Peek.doing(host(s)));
			check(host(s).getGravity() < 0.03, "They fall slowly there: " + host(s).getGravity());
		});
		List<Vec3> holes = server.computeOnServer(s -> Peek.wellHoles());
		check(holes.size() == 6, "There's a hole in every floor: " + holes);
		put(context, server, () -> Peek.well().add(0, 0.5, 0), 0);
		// From one hole to the next, the way someone would who's good at it.
		for (Vec3 hole : holes) {
			server.runOnServer(s -> air(s, hole.x, hole.y + 2.2, hole.z));
			context.waitTicks(8);
			server.runOnServer(s -> check(Peek.doing(host(s)).equals("Dropper"), "Nobody brings them back on their way down"));
		}
		until(server, s -> Peek.best("dropper", host(s)) == 1, 100);
		context.waitTicks(3);
		server.runOnServer(s -> check(host(s).getY() > Peek.well().y - 1 && Peek.doing(host(s)).equals("Dropper"), "The water counts, and they're at the top again: " + host(s).position()));
		check(!server.computeOnServer(s -> Peek.wellHoles()).equals(holes), "And the holes are somewhere else");
		// The floor that's furthest from the hole.
		Vec3 hole = server.computeOnServer(s -> Peek.wellHoles()).getFirst();
		server.runOnServer(s -> air(s, Peek.well().x + (hole.x > Peek.well().x ? -2.4 : 2.4), hole.y + 2, Peek.well().z));
		until(server, s -> host(s).getY() > Peek.well().y - 1, 60);
		put(context, server, () -> Peek.well().add(8, 0, -6), 4);
		server.runOnServer(s -> check(Peek.doing(host(s)).isEmpty() && host(s).getGravity() > 0.07, "Away from it, everything is as heavy as ever: " + host(s).getGravity()));
	}

	/** Somewhere they don't stand on anything. */
	private static void air(MinecraftServer s, double x, double y, double z) {
		host(s).teleportTo(x, y, z);
		host(s).setOnGround(false);
	}

	private static void fights(ClientGameTestContext context, TestServerContext server) {
		put(context, server, Peek::ring, 6);
		int since = server.computeOnServer(MinecraftServer::getTickCount);
		server.runOnServer(s -> {
			check(Peek.doing(host(s)).equals("Ring") && host(s).getInventory().getItem(0).is(Items.IRON_SWORD), "Jumping in gives them a sword");
			check(host(s).getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE), "And armor");
		});
		until(server, s -> Peek.pitAsks(host(s)), 700);
		int waited = server.computeOnServer(MinecraftServer::getTickCount) - since;
		check(waited > 580, "With friends on the server, a bot only comes when nobody joined for half a minute: " + waited);
		context.waitTicks(10);
		server.runOnServer(s -> check(Peek.fighters().size() == 1, "And only once they said how good it should be: " + Peek.fighters()));
		context.takeScreenshot("lobby-difficulty");
		for (String skill : List.of("Very easy", "Easy", "Medium", "Hard")) check(shows(context, skill), "They can pick " + skill);
		click(context, "Ultra");
		until(server, s -> Peek.fighters().size() == 2, 200);
		context.waitTicks(20);
		context.takeScreenshot("lobby-ring");
		server.runOnServer(s -> {
			ServerPlayer bot = s.getPlayerList().getPlayers().stream().filter(Peek::isBot).findFirst().orElseThrow();
			check(Peek.fighters().contains(bot.getPlainTextName()), "A bot comes when nobody else does");
			check(Peek.grade(bot) == 4 && !Peek.pitAsks(host(s)), "And it's as good as they wanted: " + Peek.grade(bot));
			bot.hurtServer(bot.level(), bot.damageSources().playerAttack(host(s)), 1000);
			check(Peek.best("pit", host(s)) < 0, "A bot is no one to count");
			check(bot.entityInteractionRange() == host(s).entityInteractionRange() && bot.getMaxHealth() == host(s).getMaxHealth() && bot.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) <= host(s).getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) + 0.01, "But no stronger than they are, and it reaches no further");
			friend(s, "Friend1").teleportTo(Peek.ring().x, Peek.ring().y, Peek.ring().z);
		});
		context.waitTicks(40);
		server.runOnServer(s -> {
			check(Peek.fighters().contains("Friend1") && Peek.fighters().stream().noneMatch(n -> Peek.isBot(s.getPlayerList().getPlayer(n))), "And goes when a friend does: " + Peek.fighters());
			ServerPlayer friend = friend(s, "Friend1"), host = host(s);
			host.setHealth(4);
			friend.setInvulnerableTime(0);
			friend.damageCooldownTime = 0;
			friend.hurtServer(friend.level(), friend.damageSources().playerAttack(host), 1000);
			check(friend.isAlive() && friend.isSpectator(), "Nobody dies in the ring, they're only gone for a moment");
			check(host.getHealth() == host.getMaxHealth(), "Whoever got them has all their hearts again");
		});
		int now = server.computeOnServer(MinecraftServer::getTickCount);
		until(server, s -> s.getTickCount() > now + 25, 60);
		server.runOnServer(s -> {
			ServerPlayer friend = friend(s, "Friend1");
			check(!friend.isSpectator() && Peek.fighters().contains("Friend1") && friend.getInventory().getItem(0).is(Items.IRON_SWORD), "And back a second later");
			check(Peek.best("pit", host(s)) < 0, "One is no row yet");
		});
		// Nobody can be hit the moment they're back.
		int back = server.computeOnServer(MinecraftServer::getTickCount);
		until(server, s -> s.getTickCount() > back + 32, 80);
		server.runOnServer(s -> {
			ServerPlayer friend = friend(s, "Friend1");
			friend.setInvulnerableTime(0);
			friend.damageCooldownTime = 0;
			friend.hurtServer(friend.level(), friend.damageSources().playerAttack(host(s)), 1000);
			check(Peek.best("pit", host(s)) == 2, "Two people in a row are: " + Peek.best("pit", host(s)));
			ItemStack door = ItemStack.EMPTY;
			for (int i = 0; i < 9; i++) if (host(s).getInventory().getItem(i).is(Items.OAK_DOOR)) door = host(s).getInventory().getItem(i);
			check(Matchpoint.game().onUse(host(s), door), "The door is there");
			check(Peek.doing(host(s)).isEmpty() && host(s).getY() > Peek.island().getY() - 1, "And it leads out");
			check(host(s).getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).isEmpty(), "Without the armor");
			Matchpoint.game().onUse(friend, door);
		});
		context.waitTicks(5);
	}

	/** Doors open, there's a way up to the beds, and nobody eats the cake or goes through the chests. */
	private static void houses(ClientGameTestContext context, TestServerContext server) {
		for (int i = 0; i < 3; i++) {
			int home = i;
			server.runOnServer(s -> {
				BlockPos door = Peek.home(home, 0, 0, 0);
				host(s).teleportTo(door.getX() + 0.5, door.getY(), Peek.home(home, 0, 0, -2).getZ() + 0.5);
				host(s).getInventory().setSelectedSlot(0);
				use(s, door);
				check(s.overworld().getBlockState(door).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN), "The door of house " + home + " opens, also with the menu in hand");
				check(Peek.walks(Peek.home(home, 0, 0, -2), Peek.home(home, 0, 0, 1)), "And there's a way in");
				check(Peek.walks(Peek.home(home, 0, 0, 1), Peek.home(home, 1, 5, 5)), "And up the stairs");
			});
			put(context, server, () -> Vec3.atBottomCenterOf(Peek.home(home, 0, 0, 1)), 3);
			server.runOnServer(s -> host(s).teleportTo(s.overworld(), host(s).getX(), host(s).getY(), host(s).getZ(), java.util.Set.of(), home == 2 ? 20 : 200, 5, true));
			context.waitTicks(12);
			context.takeScreenshot("lobby-house-" + i);
			server.runOnServer(s -> {
				check(Peek.doing(host(s)).isEmpty(), "They're only looking around in there");
				use(s, Peek.home(home, 0, 0, 0));
			});
		}
		server.runOnServer(s -> {
			host(s).getInventory().setSelectedSlot(4);
			BlockPos chest = Peek.home(0, -3, 5, 7), cake = Peek.home(2, 1, 1, 4), bed = Peek.home(0, -3, 5, 2);
			check(s.overworld().getBlockState(chest).is(net.minecraft.world.level.block.Blocks.CHEST) && s.overworld().getBlockState(cake).is(net.minecraft.world.level.block.Blocks.CAKE), "There's a chest upstairs and a cake on the counter");
			var before = s.overworld().getBlockState(cake);
			for (BlockPos at : List.of(chest, cake, bed)) {
				host(s).teleportTo(at.getX() + 1.5, at.getY() + 0.2, at.getZ() + 0.5);
				use(s, at);
			}
			check(host(s).containerMenu == host(s).inventoryMenu && !host(s).isSleeping() && s.overworld().getBlockState(cake).equals(before), "Nobody eats, sleeps or goes through the chests");
			host(s).getInventory().setSelectedSlot(0);
			host(s).teleportTo(Peek.island().getX() + 0.5, Peek.island().getY(), Peek.island().getZ() + 8.5);
		});
		context.waitTicks(3);
	}

	/** Runs up to the edge, jumps, and throws a fireball at the ground behind them. Whether they come down on the platform. */
	private static boolean flies(ClientGameTestContext context, TestServerContext server, int to, int ticks, int down) {
		Vec3 edge = server.computeOnServer(s -> Peek.edge(to)), goal = server.computeOnServer(s -> Peek.platform(to));
		put(context, server, () -> edge.add(-4.5, 0, 0), 6);
		context.runOnClient(c -> {
			c.player.getInventory().setSelectedSlot(0);
			c.player.setYRot(-90);
			c.player.setXRot(20);
			c.options.keyUp.setDown(true);
			c.options.keySprint.setDown(true);
		});
		boolean jumped = false, there = false;
		int since = 0;
		for (int i = 0; i < 70 && !there; i++) {
			context.waitTicks(1);
			Vec3 at = context.computeOnClient(c -> c.player.position());
			if (!jumped && at.x > edge.x - 1.1) {
				jumped = true;
				context.runOnClient(c -> c.options.keyJump.setDown(true));
			} else if (jumped) {
				int now = ++since;
				context.runOnClient(c -> {
					c.options.keyJump.setDown(false);
					// Down and back, so it pushes them on.
					if (now == ticks - 1) {
						c.player.setYRot(90);
						c.player.setXRot(down);
					}
					if (now == ticks) c.gameMode.useItem(c.player, net.minecraft.world.InteractionHand.MAIN_HAND);
					if (now == ticks + 1) {
						c.player.setYRot(-90);
						c.player.setXRot(20);
					}
				});
				there = context.computeOnClient(c -> c.player.onGround()) && at.y > goal.y - 0.6 && Math.abs(at.x - goal.x) < 5;
			}
		}
		context.runOnClient(c -> {
			c.options.keyUp.setDown(false);
			c.options.keySprint.setDown(false);
		});
		return there;
	}

	private static net.minecraft.world.scores.Team.CollisionRule pushes(ServerPlayer p) {
		return p.getTeam() == null ? net.minecraft.world.scores.Team.CollisionRule.ALWAYS : p.getTeam().getCollisionRule();
	}

	private static void use(MinecraftServer s, BlockPos at) {
		host(s).gameMode.useItemOn(host(s), s.overworld(), host(s).getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(at), net.minecraft.core.Direction.NORTH, at, false));
	}

	static void power(TestServerContext server, String what, String text) {
		server.runOnServer(s -> Matchpoint.game().onAction(host(s), "owner", "{\"do\":\"" + what + "\",\"text\":\"" + text + "\"}"));
	}

	/** Ideas for the maps, each on a plot with a number. */
	private static void ideas(ClientGameTestContext context, TestServerContext server) {
		power(server, "visit", "DETAILS");
		until(server, s -> "DETAILS".equals(Peek.visiting()) && Peek.doing(host(s)).equals("Visit"), 1200);
		context.waitTicks(20);
		context.takeScreenshot("visit-details");
		server.runOnServer(s -> check(Peek.ideas()[0] == Peek.ideas()[1] && Peek.ideas()[1] > 40, "Every idea has its name: " + Peek.ideas()[0] + " of " + Peek.ideas()[1]));
		server.runOnServer(s -> check(host(s).onGround() && Matchpoint.game().onUse(host(s), host(s).getInventory().getItem(1)), "The compass leads to the next row"));
		context.waitTicks(5);
		server.runOnServer(s -> check(host(s).onGround() && Math.abs(net.minecraft.util.Mth.wrapDegrees(host(s).getYRot() - 180)) < 1, "They look at the row: " + host(s).getYRot()));
	}

	/** The owner looks at maps without a game, and gets around in the lobby. */
	private static void visits(ClientGameTestContext context, TestServerContext server) {
		int none = server.computeOnServer(s -> Peek.visitBlocks());
		for (String map : List.of("TOWN", "BED_OASIS", "GAME_SKYWARS")) {
			int from = server.computeOnServer(MinecraftServer::getTickCount);
			power(server, "visit", map);
			until(server, s -> map.equals(Peek.visiting()) && Peek.doing(host(s)).equals("Visit"), 1200);
			context.waitTicks(5);
			server.runOnServer(s -> check(host(s).onGround() && Peek.onVisit(host(s).blockPosition()) && Peek.visitBlocks() > none + 30, "They stand on " + map + ": " + host(s).position() + ", " + Peek.visitBlocks() + " blocks"));
			Matchpoint.LOGGER.info("VISIT {} took {} ticks, {} blocks", map, server.computeOnServer(s -> s.getTickCount() - from), server.computeOnServer(s -> Peek.visitBlocks()));
			context.waitTicks(20);
			context.takeScreenshot("visit-" + map.toLowerCase());
			server.runOnServer(s -> {
				check(host(s).getAbilities().mayfly && host(s).gameMode() == GameType.ADVENTURE, "They can fly around there");
				Vec3 was = host(s).position();
				check(Matchpoint.game().onUse(host(s), host(s).getInventory().getItem(1)) && host(s).position().distanceTo(was) > 5, "The compass goes from start to start");
				host(s).teleportTo(was.x, Peek.island().getY() - 90, was.z);
			});
			context.waitTicks(4);
			server.runOnServer(s -> check(host(s).getY() > Peek.island().getY() - 60, "Nobody falls out of it: " + host(s).getY()));
		}
		server.runOnServer(s -> {
			friend(s, "Friend1").teleportTo(host(s).getX(), host(s).getY(), host(s).getZ());
		});
		context.waitTicks(4);
		ideas(context, server);
		server.runOnServer(s -> {
			check(Peek.doing(friend(s, "Friend1")).equals("Visit") && friend(s, "Friend1").getInventory().getItem(2).isEmpty(), "Whoever is brought along looks around, too, but the owner says where");
			for (ServerPlayer p : List.of(host(s), friend(s, "Friend1"))) {
				Matchpoint.game().onUse(p, p.getInventory().getItem(8));
				check(Peek.doing(p).isEmpty() && !p.getAbilities().mayfly && p.blockPosition().closerThan(Peek.island(), 40) && p.getInventory().getItem(1).isEmpty(), "The door leads back to the lobby");
			}
		});
		until(server, s -> Peek.visitBlocks() <= none, 1200);
		server.runOnServer(s -> check(Peek.ideas()[0] == 0, "The names are gone with the plots"));
		power(server, "spot", "treenext");
		context.waitTicks(5);
		power(server, "spot", "treenext");
		context.waitTicks(5);
		server.runOnServer(s -> check(host(s).position().distanceTo(Peek.step(Peek.rests().get(1))) < 1.5, "Straight to the next checkpoint: " + host(s).position().subtract(Peek.step(0))));
		for (String[] spot : new String[][] {{"sky", "Climb"}, {"ring", "Ring"}, {"dropper", "Dropper"}, {"soccer", "Kickabout"}, {"home1", ""}}) {
			power(server, "spot", spot[0]);
			context.waitTicks(8);
			server.runOnServer(s -> check(Peek.doing(host(s)).equals(spot[1]), "To " + spot[0] + ": " + Peek.doing(host(s))));
		}
		power(server, "numbers", "");
		power(server, "ways", "");
		context.waitTicks(30);
		context.takeScreenshot("lobby-numbers");
		// Nothing of this counts, and everything does again after it.
		int goals = server.computeOnServer(s -> Peek.best("goals", host(s)));
		server.runOnServer(s -> {
			check(Peek.testing(), "Trying things out is test mode");
			check(!Peek.keeps(host(s), "goals", goals + 5) && Peek.best("goals", host(s)) == goals, "Nothing the owner does in it counts");
			check(Peek.keeps(friend(s, "Friend1"), "goals", 3) && Peek.best("goals", friend(s, "Friend1")) == 3, "But what a friend does still does");
		});
		power(server, "testing", "");
		server.runOnServer(s -> check(!Peek.testing(), "A click ends it"));
		power(server, "testing", "");
		server.runOnServer(s -> check(Peek.testing(), "And another one begins it"));
		power(server, "undoall", "");
		context.waitTicks(3);
		server.runOnServer(s -> check(!Peek.testing() && Peek.keeps(host(s), "goals", goals + 1), "Then everything counts again"));
	}

	private static void practices(ClientGameTestContext context, TestServerContext server) {
		// Bridging
		put(context, server, () -> Peek.dock("BRIDGING", false), 6);
		server.runOnServer(s -> check(Peek.doing(host(s)).equals("Docks") && host(s).gameMode() == GameType.SURVIVAL && host(s).getInventory().getItem(0).getCount() == 64, "A dock gives them blocks"));
		context.takeScreenshot("lobby-dock");
		put(context, server, () -> Peek.dock("BRIDGING", false).add(3, 0, 0), 2);
		server.runOnServer(s -> {
			BlockPos beside = BlockPos.containing(Peek.dock("BRIDGING", false)).offset(2, -1, 0);
			s.overworld().setBlockAndUpdate(beside, Peek.block("light_blue_wool").defaultBlockState());
		});
		put(context, server, () -> Peek.dock("BRIDGING", true), 6);
		server.runOnServer(s -> check(Peek.best("practice_bridging", host(s)) > 0, "Getting across counts: " + Peek.best("practice_bridging", host(s))));
		int now = server.computeOnServer(MinecraftServer::getTickCount);
		until(server, s -> s.getTickCount() > now + 45, 80);
		server.runOnServer(s -> {
			check(host(s).position().distanceTo(Peek.dock("BRIDGING", false)) < 2, "And it starts again");
			check(s.overworld().getBlockState(BlockPos.containing(Peek.dock("BRIDGING", false)).offset(2, -1, 0)).isAir(), "Without the old blocks");
		});
		put(context, server, () -> Peek.dock("BRIDGING", false).add(8, -10, 0), 4);
		server.runOnServer(s -> check(host(s).position().distanceTo(Peek.dock("BRIDGING", false)) < 2, "A fall is over soon"));
		// The door out
		server.runOnServer(s -> Matchpoint.game().onUse(host(s), host(s).getInventory().getItem(8)));
		context.waitTicks(4);
		server.runOnServer(s -> check(Peek.doing(host(s)).isEmpty() && host(s).gameMode() == GameType.ADVENTURE, "And out again"));

		// Fireballs, thrown for real
		put(context, server, () -> Peek.dock("FIREBALLS", false), 8);
		server.runOnServer(s -> {
			for (int i = 0; i < 3; i++) check(!s.overworld().getBlockState(BlockPos.containing(Peek.platform(i)).below()).isAir() && s.overworld().getBlockState(BlockPos.containing(Peek.platform(i))).isAir(), "There's a platform to stand on: " + i);
		});
		// Only the last of the three ends it
		put(context, server, () -> Peek.dock("FIREBALLS", false), 8);
		for (int i = 0; i < 3; i++) {
			int at = i;
			put(context, server, () -> Peek.platform(at), 8);
			server.runOnServer(s -> check(Peek.best("practice_platforms", host(s)) > 0 == (at == 2), "Platform " + (at + 1) + ": " + Peek.practice(host(s))));
		}
		for (int i = 0; i < 3; i++) {
			String how = null;
			for (int[] way : new int[][] {{3, 78}, {5, 74}, {4, 70}, {6, 80}, {2, 74}, {5, 66}, {7, 72}}) {
				if (how == null && flies(context, server, i, way[0], way[1])) how = way[0] + " ticks after the jump, looking " + way[1] + " down";
			}
			int at = i;
			Matchpoint.LOGGER.info("LOBBY fireball platform " + (i + 1) + " is " + server.computeOnServer(s -> Peek.gap(at)) + " blocks away: " + how);
			check(how != null, "One fireball is enough to get to platform " + (i + 1));
		}
		server.runOnServer(s -> Matchpoint.game().onUse(host(s), host(s).getInventory().getItem(8)));
		context.waitTicks(6);

		// The bow
		put(context, server, () -> Peek.dock("BOW", false), 6);
		server.runOnServer(s -> Matchpoint.game().onUse(host(s), host(s).getInventory().getItem(0)));
		context.waitTicks(4);
		server.runOnServer(s -> {
			for (BlockPos t : Peek.targets()) {
				var hit = s.overworld().clip(new net.minecraft.world.level.ClipContext(host(s).getEyePosition(), Vec3.atCenterOf(t), net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, host(s)));
				check(hit.getBlockPos().equals(t), "Nothing hides the target at " + t + ": " + hit.getBlockPos());
			}
		});
		for (int i = 0; i < 5; i++) {
			int target = i;
			server.runOnServer(s -> shoot(s, Vec3.atCenterOf(Peek.targets().get(target))));
			// The world can be a few ticks behind the game that shows it.
			until(server, s -> s.overworld().getBlockState(Peek.targets().get(target)).isAir(), 100);
		}
		// The one that moves is still there
		Vec3 first = server.computeOnServer(s -> Peek.swinging());
		context.waitTicks(20);
		server.runOnServer(s -> {
			check(Peek.best("practice_moving_bow", host(s)) < 0, "Five of them aren't all of them");
			check(Peek.swinging().distanceTo(first) > 1, "The last one moves: " + first + " " + Peek.swinging());
		});
		context.takeScreenshot("lobby-bow");
		server.runOnServer(s -> shoot(s, Peek.swinging().add(0, 0.5, 0)));
		until(server, s -> Peek.best("practice_moving_bow", host(s)) > 0, 60);
		server.runOnServer(s -> {
			Matchpoint.game().onUse(host(s), host(s).getInventory().getItem(8));
			check(Peek.targets().stream().noneMatch(t -> s.overworld().getBlockState(t).isAir()) && Peek.swinging() != null, "And they're all back");
		});
		context.waitTicks(4);

		// Three beds, with the same three covers in another order every time
		put(context, server, () -> Peek.dock("BEDS", false), 6);
		put(context, server, () -> Peek.dock("BEDS", false).add(5, 0, 0), 6);
		context.takeScreenshot("lobby-bed");
		server.runOnServer(s -> {
			ServerPlayer p = host(s);
			for (int i = 0; i < 3; i++) {
				BlockPos bed = Peek.bed(i);
				check(s.overworld().getBlockState(bed).getBlock() instanceof net.minecraft.world.level.block.BedBlock, "There's a bed under it: " + i);
				p.teleportTo(bed.getX() - 3, bed.getY(), bed.getZ() + 0.5);
				check(!p.gameMode.destroyBlock(bed.offset(-4, -1, 0)), "The ground stays");
				check(p.gameMode.destroyBlock(bed.offset(-2, 0, 0)) && p.gameMode.destroyBlock(bed.offset(-1, 0, 0)), "The cover doesn't");
				check(Peek.best("practice_three_beds", p) < 0, "It takes all three");
				p.gameMode.destroyBlock(bed);
			}
			check(Peek.best("practice_three_beds", p) > 0, "Breaking all the beds counts: " + Peek.practice(p));
			Matchpoint.game().onUse(p, p.getInventory().getItem(8));
			for (int i = 0; i < 3; i++) check(s.overworld().getBlockState(Peek.bed(i)).getBlock() instanceof net.minecraft.world.level.block.BedBlock, "And they're there again");
		});
		java.util.Set<String> orders = new java.util.HashSet<>(), kinds = new java.util.HashSet<>();
		for (int i = 0; i < 12; i++) {
			put(context, server, () -> Peek.dock("BEDS", false), 3);
			String covers = server.computeOnServer(s -> Peek.covers());
			orders.add(covers);
			kinds.add(java.util.Arrays.stream(covers.split(" ")).sorted().toList().toString());
			server.runOnServer(s -> Matchpoint.game().onUse(host(s), host(s).getInventory().getItem(8)));
			context.waitTicks(2);
		}
		check(orders.size() > 1 && kinds.size() == 1, "The same three in another order: " + orders);
		context.waitTicks(4);
		server.runOnServer(s -> check(Peek.doing(host(s)).isEmpty(), "And out again"));
	}

	private static void shoot(MinecraftServer s, Vec3 at) {
		Arrow arrow = new Arrow(s.overworld(), host(s), new ItemStack(Items.ARROW), new ItemStack(Items.BOW));
		arrow.setPos(at.add(-2.5, 0, 0));
		arrow.setDeltaMovement(1.5, 0, 0);
		s.overworld().addFreshEntity(arrow);
	}

	private static void fields(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			check(Matchpoint.game() != null && s.getPlayerList().getPlayers().size() > 1, "There's a friend to play against");
			Peek.choose(c -> {
				c.goal = Settings.Goal.FLAG;
				c.teams = 2;
			});
			check(Peek.fieldTeams() == 2, "The game has two teams to choose from: " + Peek.fieldTeams());
		});
		context.waitTicks(25);
		put(context, server, () -> Peek.field(1, 2), 25);
		context.takeScreenshot("lobby-fields");
		server.runOnServer(s -> check(Peek.wish(host(s)) == 1, "Standing on a team's field picks the team: " + Peek.wish(host(s))));
		server.runOnServer(s -> Peek.choose(c -> {
			c.goal = Settings.Goal.LAST_STANDING;
			c.teams = 0;
		}));
	}

	/** From the lobby to a game and back, on the same map, on others, and in the world itself. */
	private static void games(ClientGameTestContext context, TestServerContext server) {
		// A world made for tests has none, so this is what it would be like in a real one.
		server.runOnServer(s -> s.getGameRules().set(net.minecraft.world.level.gamerules.GameRules.SPAWN_MOBS, true, s));
		open(server);
		Settings s1 = new Settings();
		s1.map = ArenaMap.TOWN;
		s1.gatherMode = Settings.GatherMode.KIT;
		s1.countdown = 3;
		s1.graceSeconds = 0;
		s1.hostileMobs = false;
		kicks(context, server);
		play(context, server, s1, "a map");
		server.runOnServer(s -> check(host(s).getInventory().getItem(3).is(Items.DIAMOND_PICKAXE), "The kit is what they had before the lobby"));
		meanwhile(server);
		over(context, server);
		context.takeScreenshot("lobby-back");
		server.runOnServer(s -> check(Peek.whole(), "Nothing of the lobby is missing when they come back"));
		server.runOnServer(s -> check(Peek.lobbyIsOne(), "All of it counts as the lobby"));
		kicks(context, server);
		play(context, server, s1, "the same map again");
		over(context, server);
		Settings s2 = s1.copy();
		s2.map = ArenaMap.CASTLE;
		s2.gatherMode = Settings.GatherMode.RANDOM;
		s2.matchMode = Settings.MatchMode.ROUNDS;
		s2.matchTarget = 3;
		s2.breakSeconds = 2;
		play(context, server, s2, "another map");
		for (int i = 0; i < 2; i++) {
			BlockPos was = server.computeOnServer(s -> Peek.middle());
			win(server);
			until(server, s -> Matchpoint.game().phase() == Phase.ENDED, 100);
			waitFor(server, Phase.FIGHT, 1200);
			BlockPos now = server.computeOnServer(s -> Peek.middle());
			Matchpoint.LOGGER.info("LOBBY round {} at {} after {}", i + 2, now.toShortString(), was.toShortString());
		}
		over(context, server);
		votes(server, s1);
		over(context, server);
		server.runOnServer(s -> check(!s.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.SPAWN_MOBS), "Nothing spawns while they're in the lobby"));
		Settings s3 = s1.copy();
		s3.map = ArenaMap.MY_WORLD;
		play(context, server, s3, "their own world");
		server.runOnServer(s -> check(s.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.SPAWN_MOBS), "In their own world animals come as always"));
		server.runOnServer(s -> check(!host(s).blockPosition().closerThan(Peek.island(), 150), "Far from the lobby"));
		over(context, server);
		ahead(context, server);
		// Everything they left behind is gone.
		until(server, s -> !Peek.tidying(), 600);
		close(server);
	}

	/** Between two rounds they vote in the lobby, because the last map is on its way out. */
	private static void votes(TestServerContext server, Settings like) {
		Settings settings = like.copy();
		settings.map = ArenaMap.VOTE;
		settings.voteSeconds = 4;
		settings.matchMode = Settings.MatchMode.ROUNDS;
		settings.matchTarget = 2;
		settings.breakSeconds = 2;
		action(server, "start", settings);
		waitFor(server, Phase.FIGHT, 2400);
		win(server);
		until(server, s -> Matchpoint.game().phase() == Phase.ENDED, 100);
		waitFor(server, Phase.GATHER, 1200);
		for (int i = 0; i < 3; i++) {
			int now = server.computeOnServer(MinecraftServer::getTickCount);
			until(server, s -> s.getTickCount() > now + 18, 60);
			server.runOnServer(s -> {
				for (ServerPlayer p : s.getPlayerList().getPlayers()) check(Matchpoint.game().phase() != Phase.GATHER || p.blockPosition().closerThan(Peek.island(), 40), p.getPlainTextName() + " votes in the lobby: " + p.position());
			});
		}
		waitFor(server, Phase.FIGHT, 2400);
	}

	/** While a game is on, the next map goes up next to it, and the lobby looks after itself. */
	private static void meanwhile(TestServerContext server) {
		BlockPos middle = server.computeOnServer(s -> Peek.middle());
		server.runOnServer(s -> {
			for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) for (int y = -3; y < 0; y++) s.overworld().setBlockAndUpdate(Peek.island().offset(x, y, z), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
			check(!Peek.whole(), "There's a hole in the lobby");
		});
		choose(server, c -> {
			c.goal = Settings.Goal.LAST_STANDING;
			c.map = ArenaMap.JUNGLE;
			c.gatherMode = Settings.GatherMode.NOTHING;
		}, ArenaMap.JUNGLE);
		server.runOnServer(s -> {
			check(Matchpoint.game().phase() == Phase.FIGHT && Peek.middle().equals(middle) && Peek.map() == ArenaMap.TOWN, "They still fight on the first map");
			check(!Peek.earlyAt().closerThan(middle, 150), "And the next one is far enough away: " + Peek.earlyAt() + " and " + middle);
			Matchpoint.LOGGER.info("LOBBY the next map stood there {} ticks into the fight", Peek.clock());
		});
		until(server, s -> Peek.whole(), 400);
	}

	private static void choose(TestServerContext server, java.util.function.Consumer<Settings> how, ArenaMap map) {
		server.runOnServer(s -> Peek.choose(how));
		until(server, s -> Peek.early().equals(map.name()), 1200);
	}

	/** The next map goes up as soon as it's chosen, while everyone's still in the lobby. */
	private static void ahead(ClientGameTestContext context, TestServerContext server) {
		java.util.function.Consumer<Settings> plain = c -> {
			c.goal = Settings.Goal.LAST_STANDING;
			c.teams = 0;
			c.bots = 0;
			c.map = ArenaMap.JUNGLE;
			c.gatherMode = Settings.GatherMode.NOTHING;
			c.countdown = 1;
			c.graceSeconds = 0;
		};
		choose(server, plain, ArenaMap.JUNGLE);
		// Somebody changes their mind.
		choose(server, plain.andThen(c -> c.map = ArenaMap.CASTLE), ArenaMap.CASTLE);
		BlockPos castle = server.computeOnServer(s -> Peek.earlyAt());
		server.runOnServer(s -> check(s.getPlayerList().getPlayers().stream().allMatch(p -> p.blockPosition().closerThan(Peek.island(), 40)), "Everyone's still in the lobby"));
		int began = server.computeOnServer(MinecraftServer::getTickCount);
		server.runOnServer(s -> Matchpoint.game().onAction(host(s), "start", Peek.chosen()));
		until(server, s -> Matchpoint.game().phase() == Phase.COUNTDOWN, 200);
		int took = server.computeOnServer(MinecraftServer::getTickCount) - began;
		check(took < 12, "The map they chose is there right away: " + took);
		server.runOnServer(s -> check(Peek.map() == ArenaMap.CASTLE && castle.closerThan(Peek.middle(), 60), "On the one that was built: " + castle + " and " + Peek.middle()));
		waitFor(server, Phase.FIGHT, 1200);
		over(context, server);
		// A surprise, and Bed Wars with islands that are one.
		server.runOnServer(s -> Peek.choose(plain.andThen(c -> c.map = ArenaMap.RANDOM)));
		until(server, s -> !Peek.early().isEmpty() && !Peek.early().equals("CASTLE"), 1200);
		String surprise = server.computeOnServer(s -> Peek.early());
		BlockPos there = server.computeOnServer(s -> Peek.earlyAt());
		server.runOnServer(s -> Matchpoint.game().onAction(host(s), "start", Peek.chosen()));
		waitFor(server, Phase.FIGHT, 1200);
		server.runOnServer(s -> check(surprise.equals(Peek.map().name()) && there.closerThan(Peek.middle(), 60), "The surprise is the one that was built: " + surprise + " at " + there + " and " + Peek.map() + " at " + Peek.middle()));
		over(context, server);
		choose(server, plain.andThen(c -> c.goal = Settings.Goal.BEDWARS), Settings.Goal.BEDWARS.arena);
		BlockPos beds = server.computeOnServer(s -> Peek.earlyAt());
		server.runOnServer(s -> Matchpoint.game().onAction(host(s), "start", Peek.chosen()));
		waitFor(server, Phase.FIGHT, 1200);
		server.runOnServer(s -> check(beds.closerThan(Peek.middle(), 60), "Bed Wars too: " + beds + " and " + Peek.middle()));
		over(context, server);
		// The biggest map there can be keeps its edge when the last one is cleared away.
		choose(server, plain.andThen(c -> {
			c.map = ArenaMap.CASTLE;
			c.mapSize = Settings.MapSize.CUSTOM;
			c.mapRadius = 100;
		}), ArenaMap.CASTLE);
		BlockPos big = server.computeOnServer(s -> Peek.earlyAt());
		int edge = server.computeOnServer(s -> Peek.edge(big, 110));
		check(edge > 1000, "It's a big one: " + edge);
		server.runOnServer(s -> Matchpoint.game().onAction(host(s), "start", Peek.chosen()));
		waitFor(server, Phase.FIGHT, 1200);
		until(server, s -> !Peek.tidying(), 1200);
		server.runOnServer(s -> check(Peek.middle().closerThan(big, 60) && Peek.edge(big, 110) > edge * 0.98, "All of its edge is still there: " + Peek.edge(big, 110) + " of " + edge));
		over(context, server);
		server.runOnServer(s -> Peek.choose(c -> c.mapSize = new Settings().mapSize));
		// Someone joins in the very last moment, so there's one more to make room for.
		choose(server, plain, ArenaMap.JUNGLE);
		server.runOnServer(s -> {
			join(s, "Friend4");
			Matchpoint.game().onAction(host(s), "start", Peek.chosen());
		});
		waitFor(server, Phase.FIGHT, 1200);
		server.runOnServer(s -> check(Peek.plays("Friend4"), "Whoever came last plays too"));
		server.runOnServer(s -> {
			ServerPlayer late = join(s, "Friend5");
			check(late.isSpectator() && late.blockPosition().closerThan(Peek.middle(), 130), "Whoever comes in the middle of it watches it from above: " + late.position() + " and " + Peek.middle());
		});
		over(context, server);
		server.runOnServer(s -> {
			for (String name : List.of("Friend4", "Friend5")) s.getPlayerList().remove(friend(s, name));
		});
		// Everyone picks a loadout, and it's built meanwhile.
		Settings loadouts = ModesTest.withLoadouts(server);
		loadouts.graceSeconds = 0;
		loadouts.map = ArenaMap.CANYON;
		loadouts.gatherMode = Settings.GatherMode.LOADOUT;
		loadouts.loadout = Settings.PLAYERS_CHOOSE;
		action(server, "start", loadouts);
		waitFor(server, Phase.GATHER, 1200);
		until(server, s -> Peek.early().equals("CANYON"), 1200);
		action(server, "skip", null);
		until(server, s -> Matchpoint.game().phase() == Phase.COUNTDOWN, 100);
		waitFor(server, Phase.FIGHT, 1200);
		over(context, server);
		// One that nobody ever plays on goes away with everything else.
		choose(server, plain.andThen(c -> c.map = ArenaMap.CANYON), ArenaMap.CANYON);
	}

	private static void play(ClientGameTestContext context, TestServerContext server, Settings settings, String what) {
		int at = server.computeOnServer(MinecraftServer::getTickCount);
		action(server, "start", settings.copy());
		until(server, s -> Matchpoint.game().phase() == Phase.COUNTDOWN, 1200);
		int took = server.computeOnServer(MinecraftServer::getTickCount) - at;
		waitFor(server, Phase.FIGHT, 1200);
		int all = server.computeOnServer(MinecraftServer::getTickCount) - at;
		Matchpoint.LOGGER.info("LOBBY {}: there after {} ticks, fighting after {}", what, took, all);
		server.runOnServer(s -> check(s.getPlayerList().getPlayers().stream().noneMatch(p -> p.blockPosition().closerThan(Peek.island(), 60)), "Everyone left the lobby for " + what));
	}

	/** Friend1 has the most hearts left, so nobody has to play another round. */
	private static void win(TestServerContext server) {
		server.runOnServer(s -> {
			for (ServerPlayer p : s.getPlayerList().getPlayers()) p.setHealth(p.getPlainTextName().equals("Friend1") ? p.getMaxHealth() : 6);
			Peek.finishNow();
		});
	}

	private static void over(ClientGameTestContext context, TestServerContext server) {
		win(server);
		waitFor(server, Phase.LOBBY, 600);
		context.waitTicks(10);
		server.runOnServer(s -> {
			for (ServerPlayer p : s.getPlayerList().getPlayers()) check(p.isAlive() && !p.isSpectator() && p.blockPosition().closerThan(Peek.island(), 40) && p.getInventory().getItem(0).is(Items.NETHER_STAR), p.getPlainTextName() + " is back in the lobby");
		});
	}

	private static void byItself(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> Peek.lobbyWaits(false));
		context.runOnClient(c -> c.getSingleplayerServer().publishServer(net.minecraft.server.MinecraftServer.MultiplayerScope.LAN, net.minecraft.util.HttpUtil.getAvailablePort()));
		waitFor(server, Phase.LOBBY, 1200);
		check(true, "The lobby opens by itself when friends can join");
		context.runOnClient(c -> c.getSingleplayerServer().unpublishServer());
		server.runOnServer(s -> Peek.lobbyWaits(true));
		close(server);
		// All alone, so nobody else could ever join them in the ring.
		server.runOnServer(s -> {
			for (ServerPlayer p : List.copyOf(s.getPlayerList().getPlayers())) if (p != host(s)) s.getPlayerList().remove(p);
		});
		open(server);
		put(context, server, Peek::ring, 6);
		until(server, s -> Peek.pitAsks(host(s)), 60);
		context.waitTicks(5);
		context.runOnClient(c -> c.gui.screen().onClose());
		until(server, s -> Peek.fighters().size() == 2, 200);
		server.runOnServer(s -> check(s.getPlayerList().getPlayers().stream().filter(Peek::isBot).allMatch(b -> Peek.grade(b) == 2), "Whoever is alone on the server gets someone to fight right away, on medium when they don't care"));
		power(server, "spot", "soccer");
		context.waitTicks(10);
		server.runOnServer(s -> check(Peek.fighters().isEmpty(), "It leaves when they do: " + Peek.fighters()));
		put(context, server, Peek::ring, 6);
		until(server, s -> Peek.pitAsks(host(s)), 60);
		check(true, "And they're asked again the next time");
		close(server);
	}
}
