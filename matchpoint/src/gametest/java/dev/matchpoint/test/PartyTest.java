package dev.matchpoint.test;

import static dev.matchpoint.test.ModesTest.reset;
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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;

/** What a group of friends does to each other: surprises, and the cards between rounds. */
public class PartyTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (List.of("surprises", "cards", "heroes").stream().noneMatch(TestWorld::wanted)) return;
		surprises = true;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			BlockPos middle = server.computeOnServer(s -> {
				for (int i = 1; i <= 3; i++) join(s, "Friend" + i);
				return host(s).blockPosition();
			});
			context.waitTicks(20);
			Map<String, String> before = server.computeOnServer(s -> snapshot(s.overworld(), middle, 40));
			if (wanted("surprises")) {
				chance(context, server);
				everything(context, server);
				for (ArenaMap map : Peek.maps()) if (dev.matchpoint.Events.ALL.stream().anyMatch(e -> e.map() == map)) onMap(context, server, map);
			}
			if (wanted("cards")) cards(context, server);
			if (wanted("heroes")) heroes(context, server);
			reset(server);
			server.runOnServer(s -> {
				same(before, snapshot(s.overworld(), middle, 40), "Everything is put back after all of that");
				for (ServerPlayer p : s.getPlayerList().getPlayers()) {
					for (var a : List.of(Attributes.SCALE, Attributes.GRAVITY, Attributes.MOVEMENT_SPEED, Attributes.MAX_HEALTH, Attributes.ATTACK_DAMAGE)) {
						if (p.getAttribute(a).getModifiers().stream().anyMatch(m -> m.id().getNamespace().equals("matchpoint"))) throw new AssertionError(p.getPlainTextName() + " still has a changed " + a);
					}
					check(p.getActiveEffects().isEmpty(), p.getPlainTextName() + " is back to normal");
				}
			});
		} finally {
			surprises = false;
		}
	}

	private static Settings fight() {
		Settings settings = new Settings();
		settings.gatherMode = Settings.GatherMode.KIT;
		settings.spacing = 12;
		settings.countdown = 1;
		settings.graceSeconds = 0;
		settings.lives = 20;
		settings.chaos = Settings.Chaos.OFF;
		return settings;
	}

	private static void start(ClientGameTestContext context, TestServerContext server, Settings settings) {
		action(server, "start", settings);
		waitFor(server, Phase.FIGHT, 2400);
		context.waitTicks(4);
	}

	/** Something happens now and then, but only for whoever turned it on. */
	private static void chance(ClientGameTestContext context, TestServerContext server) {
		check(new Settings().chaos == Settings.Chaos.OFF, "Random events are off until someone wants them");
		Settings settings = fight();
		settings.chaos = Settings.Chaos.RANDOM;
		settings.chaosSeconds = 20;
		start(context, server, settings);
		until(server, s -> Peek.happened() == 1, 700);
		context.waitTicks(10);
		context.takeScreenshot("event-random");
		context.waitTicks(60);
		action(server, "stop", null);
		reset(server);
	}

	/** Heals everyone, so a shower of meteors doesn't end the round before the next one. */
	private static void allFine(TestServerContext server) {
		server.runOnServer(s -> {
			for (ServerPlayer p : s.getPlayerList().getPlayers()) if (p.isAlive()) p.setHealth(p.getMaxHealth());
		});
	}

	private static void run(ClientGameTestContext context, TestServerContext server, String key, int ticks) {
		server.runOnServer(s -> {
			String problem = Peek.event(key);
			check(problem == null, "The owner can make this happen: " + key + " " + problem);
		});
		for (int i = 0; i < ticks; i += 20) {
			allFine(server);
			context.waitTicks(20);
		}
		server.runOnServer(s -> {
			check(Matchpoint.game().phase() == Phase.FIGHT, "The fight goes on after " + key);
			for (int i = 1; i <= 3; i++) if (friend(s, "Friend" + i).isDeadOrDying()) friend(s, "Friend" + i).connection.handleClientCommand(new net.minecraft.network.protocol.game.ServerboundClientCommandPacket(net.minecraft.network.protocol.game.ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
		});
	}

	/** Every surprise once, right after each other. */
	private static void everything(ClientGameTestContext context, TestServerContext server) {
		start(context, server, fight());
		List<String> all = server.computeOnServer(s -> Peek.events());
		check(all.size() >= 9, "There are enough of them: " + all);
		for (String key : all) {
			run(context, server, key, 80);
			if (List.of("meteors", "chickens", "wanted", "moon").contains(key)) context.takeScreenshot("surprise-" + key);
		}
		server.runOnServer(s -> check(Peek.event("nothing like this") != null, "Something that doesn't exist is refused"));
		// The longest lasts 30 seconds. After that, everyone is who they were.
		for (int i = 0; i < 34; i++) {
			allFine(server);
			context.waitTicks(20);
		}
		server.runOnServer(s -> {
			check(Peek.twists().isEmpty(), "Borrowed twists are given back: " + Peek.twists());
			for (int i = 1; i <= 3; i++) check(Math.abs(friend(s, "Friend" + i).getScale() - 1) < 0.01, "Nobody stays small or big");
		});
		action(server, "stop", null);
		reset(server);
	}

	private static void onMap(ClientGameTestContext context, TestServerContext server, ArenaMap map) {
		Settings settings = fight();
		settings.map = map;
		settings.mapSize = Settings.MapSize.SMALL;
		start(context, server, settings);
		List<String> own = server.computeOnServer(s -> dev.matchpoint.Events.ALL.stream().filter(e -> e.map() == map).map(dev.matchpoint.Events.Event::key).toList());
		check(own.size() == 1, map.label + " has a surprise of its own");
		run(context, server, own.getFirst(), 120);
		context.takeScreenshot("surprise-on-" + map.name().toLowerCase());
		action(server, "stop", null);
		reset(server);
	}

	private static long iceNear(net.minecraft.server.MinecraftServer s) {
		BlockPos by = friend(s, "Friend1").blockPosition();
		return BlockPos.betweenClosedStream(by.offset(-8, -4, -8), by.offset(8, 8, 8)).filter(at -> s.overworld().getBlockState(at).is(net.minecraft.world.level.block.Blocks.PACKED_ICE)).count();
	}

	/** The spot closest to the middle with nothing but flat ground around it. */
	private static BlockPos open(net.minecraft.server.MinecraftServer s) {
		BlockPos middle = Peek.center();
		for (int far = 0; far <= 14; far++) for (int x = -far; x <= far; x++) for (int z = -far; z <= far; z++) {
			if (Math.max(Math.abs(x), Math.abs(z)) != far) continue;
			BlockPos at = middle.offset(x, 0, z);
			if (BlockPos.betweenClosedStream(at.offset(-3, 0, -1), at.offset(3, 0, 7)).allMatch(on -> s.overworld().getBlockState(on.below()).isSolidRender() && s.overworld().getBlockState(on).isAir() && s.overworld().getBlockState(on.above()).isAir() && s.overworld().getBlockState(on.above(2)).isAir())) return at;
		}
		return middle;
	}

	/** The key that swaps hands, the way a real game sends it. */
	private static void swapHands(ServerPlayer p, boolean sneak) {
		p.setShiftKeyDown(sneak);
		p.connection.handlePlayerAction(new net.minecraft.network.protocol.game.ServerboundPlayerActionPacket(net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND, BlockPos.ZERO, net.minecraft.core.Direction.DOWN));
		p.setShiftKeyDown(false);
	}

	private static void heroes(ClientGameTestContext context, TestServerContext server) {
		Settings settings = fight();
		settings.heroes = Settings.Heroes.CHOOSE;
		// Only what the heroes make is counted at the end.
		settings.map = ArenaMap.COLOSSEUM;
		settings.mapSize = Settings.MapSize.SMALL;
		settings.starterGear = Settings.StarterGear.NONE;
		action(server, "start", settings);
		waitFor(server, Phase.COUNTDOWN, 2400);
		context.waitTicks(10);
		context.takeScreenshot("hero-list");
		Friend friend = server.computeOnServer(s -> new Friend(s, "Friend1").look());
		server.runOnServer(s -> {
			check(friend.hasMenu(), "Someone without the mod gets the list too");
			for (String name : List.of("Player0", "Friend1", "Friend2", "Friend3")) Peek.click(name.equals("Player0") ? host(s) : friend(s, name), "hero:" + (name.equals("Friend1") ? "TITAN" : "KNIGHT"));
		});
		waitFor(server, Phase.FIGHT, 200);
		check(true, "Once everyone has chosen, nobody waits any longer");
		context.waitTicks(5);
		server.runOnServer(s -> {
			check(Peek.hero("Friend1").equals("TITAN") && friend(s, "Friend1").getMaxHealth() == 28, "Friend1 is a titan with four more hearts: " + friend(s, "Friend1").getMaxHealth());
			swapHands(friend(s, "Friend1"), true);
			check(friend(s, "Friend1").getScale() < 1.1, "The big one has to be earned");
		});
		for (String hero : server.computeOnServer(s -> Peek.heroes())) {
			for (boolean big : new boolean[] {false, true}) {
				allFine(server);
				server.runOnServer(s -> {
					ServerPlayer p = friend(s, "Friend1"), o = friend(s, "Friend2");
					for (ServerPlayer each : List.of(p, o)) if (each.isDeadOrDying()) each.connection.handleClientCommand(new net.minecraft.network.protocol.game.ServerboundClientCommandPacket(net.minecraft.network.protocol.game.ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
				});
				context.waitTicks(2);
				server.runOnServer(s -> {
					ServerPlayer p = friend(s, "Friend1"), o = friend(s, "Friend2");
					BlockPos middle = open(s);
					p.teleportTo(s.overworld(), middle.getX() + 0.5, middle.getY(), middle.getZ() + 0.5, java.util.Set.of(), 0, 0, true);
					o.teleportTo(s.overworld(), middle.getX() + 0.5, middle.getY(), middle.getZ() + 5.5, java.util.Set.of(), 180, 0, true);
					for (ServerPlayer each : List.of(p, o)) {
						each.setOnGround(true);
						each.setHealth(each.getMaxHealth());
						each.removeAllEffects();
						each.clearFire();
					}
					Peek.hero(p, hero);
				});
				context.waitTicks(3);
				server.runOnServer(s -> {
					friend(s, "Friend1").setHealth(10);
					net.minecraft.world.phys.Vec3 was = friend(s, "Friend1").position();
					swapHands(friend(s, "Friend1"), big);
					ServerPlayer p = friend(s, "Friend1");
					String what = hero + (big ? " big" : " small");
					switch (what) {
						case "SHADOW small" -> check(p.position().distanceTo(was) > 3, "A blink takes you somewhere else: " + p.position().distanceTo(was));
						case "SHADOW big" -> check(p.hasEffect(net.minecraft.world.effect.MobEffects.INVISIBILITY), "Nobody sees a shadow");
						case "TITAN big" -> check(p.getMaxHealth() == 48, "A colossus has 24 hearts: " + p.getMaxHealth());
						case "MEDIC small" -> check(p.getHealth() == 16, "A bandage is three hearts: " + p.getHealth());
						case "FROST small" -> check(iceNear(s) >= 9, "There's a wall of ice: " + iceNear(s));
						default -> {
						}
					}
				});
				context.waitTicks(16);
				context.takeScreenshot("hero-" + hero.toLowerCase() + (big ? "-big" : ""));
				for (int i = 0; i < (big ? 6 : 3); i++) {
					allFine(server);
					context.waitTicks(20);
				}
				server.runOnServer(s -> check(Matchpoint.game().phase() == Phase.FIGHT, "The fight goes on after " + hero));
			}
		}
		// The longest one takes 20 seconds. After that, everything they made is gone.
		for (int i = 0; i < 22; i++) {
			allFine(server);
			context.waitTicks(20);
		}
		server.runOnServer(s -> {
			check(iceNear(s) == 0, "Ice walls melt: " + iceNear(s) + " left");
			int left = 0;
			for (var e : s.overworld().getAllEntities()) if (List.of("minecraft:wolf", "minecraft:iron_golem", "minecraft:block_display", "minecraft:mannequin").contains(e.typeHolder().getRegisteredName())) left++;
			check(left == 0, "Wolves, golems, turrets and copies are gone: " + left);
			check(friend(s, "Friend1").getScale() == 1, "And nobody is a giant any more");
		});
		action(server, "stop", null);
		reset(server);
	}

	/** Everyone but the winner picks a card, keeps it, and loses it with the match. */
	private static void cards(ClientGameTestContext context, TestServerContext server) {
		Settings settings = fight();
		settings.lives = 1;
		settings.matchMode = Settings.MatchMode.ROUNDS;
		settings.matchTarget = 3;
		settings.breakSeconds = 15;
		start(context, server, settings);
		server.runOnServer(s -> check(Peek.cardsHeld("Friend1") == 0, "Everyone starts without cards"));
		for (String loser : List.of("Player0", "Friend2", "Friend3")) slay(server, loser, "Friend1");
		waitFor(server, Phase.ENDED, 100);
		server.runOnServer(s -> {
			check(Peek.cards("Friend1").isEmpty(), "The winner gets none");
			for (String loser : List.of("Player0", "Friend2", "Friend3")) check(Peek.cards(loser).size() == 3, loser + " chooses from three: " + Peek.cards(loser));
		});
		context.waitTicks(70);
		context.takeScreenshot("cards");
		Friend friend = server.computeOnServer(s -> new Friend(s, "Friend2").look());
		server.runOnServer(s -> {
			check(friend.hasMenu() && friend.chat.stream().anyMatch(l -> l.startsWith("Pick a card")), "Someone without the mod sees the cards too");
			String first = Peek.cards("Friend2").getFirst();
			Peek.click(friend(s, "Friend2"), "card:1");
			check(Peek.cardsHeld("Friend2") == 1 && Peek.cards("Friend2").isEmpty(), "One click takes " + first);
			Peek.click(friend(s, "Friend2"), "card:2");
			check(Peek.cardsHeld("Friend2") == 1, "But only one");
			Peek.giveCard("Friend2", "THICK");
			Peek.giveCard("Friend3", "PHOENIX");
			Peek.giveCard("Friend3", "FRESH");
		});
		waitFor(server, Phase.FIGHT, 1200);
		context.waitTicks(4);
		server.runOnServer(s -> {
			check(Peek.cardsHeld("Player0") == 1 && Peek.cardsHeld("Friend3") == 3, "Whoever doesn't choose gets one of theirs");
			check(friend(s, "Friend2").getMaxHealth() >= 24, "Thick skin is two more hearts: " + friend(s, "Friend2").getMaxHealth());
			ServerPlayer victim = friend(s, "Friend3");
			check(victim.getAbsorptionAmount() >= 4, "A fresh start is four golden hearts");
			victim.setInvulnerableTime(0);
			victim.damageCooldownTime = 0;
			victim.hurtServer(victim.level(), victim.damageSources().playerAttack(friend(s, "Friend1")), 500);
			check(victim.isAlive() && victim.getHealth() >= 5, "A phoenix gets back up");
		});
		context.waitTicks(40);
		slay(server, "Friend3", "Friend1");
		server.runOnServer(s -> check(friend(s, "Friend3").isDeadOrDying(), "But only once"));
		action(server, "stop", null);
		context.waitTicks(3);
		action(server, "stop", null);
		reset(server);
		server.runOnServer(s -> {
			for (ServerPlayer p : s.getPlayerList().getPlayers()) check(p.getMaxHealth() == 20 && p.gameMode() != GameType.SPECTATOR, "The cards are gone after the match");
		});
	}
}
