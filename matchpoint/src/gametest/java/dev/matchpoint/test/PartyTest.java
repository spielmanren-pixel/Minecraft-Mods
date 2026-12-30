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

/** What a group of friends does to each other: the crowd's surprises, and the cards between rounds. */
public class PartyTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (List.of("surprises", "cards", "heroes", "night", "highlight").stream().noneMatch(TestWorld::wanted)) return;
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
				crowd(context, server);
				everything(context, server);
				for (ArenaMap map : Peek.maps()) onMap(context, server, map);
			}
			if (wanted("cards")) cards(context, server);
			if (wanted("heroes")) heroes(context, server);
			if (wanted("night")) {
				server.runOnServer(s -> check(Peek.partyMapProblems().isEmpty(), "Every block in the arenas exists: " + Peek.partyMapProblems()));
				night(context, server);
			}
			if (wanted("highlight")) highlight(context, server);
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
		settings.highlights = false;
		return settings;
	}

	private static void start(ClientGameTestContext context, TestServerContext server, Settings settings) {
		action(server, "start", settings);
		waitFor(server, Phase.FIGHT, 2400);
		context.waitTicks(4);
	}

	/** Whoever is out votes, and what they chose happens. */
	private static void crowd(ClientGameTestContext context, TestServerContext server) {
		Settings settings = fight();
		settings.lives = 1;
		settings.chaos = Settings.Chaos.CROWD;
		settings.chaosSeconds = 20;
		start(context, server, settings);
		context.waitTicks(420);
		server.runOnServer(s -> check(Peek.ballot().isEmpty() && Peek.happened() == 0, "With nobody watching, nothing happens"));
		slay(server, "Friend3", "Friend1");
		server.waitFor(s -> !Peek.ballot().isEmpty(), 200);
		server.runOnServer(s -> {
			check(Peek.ballot().size() == 3, "Three things to choose from: " + Peek.ballot());
			check(!Peek.typed(friend(s, "Friend1"), "2"), "Someone who fights has no say in it");
			check(!Peek.typed(friend(s, "Friend3"), "hello"), "Chat is still chat");
			check(!Peek.typed(friend(s, "Friend3"), "7"), "And there is no seventh choice");
			check(Peek.typed(friend(s, "Friend3"), "2"), "Whoever is out votes by typing a number");
		});
		context.takeScreenshot("crowd-decides");
		server.waitFor(s -> Peek.happened() == 1, 300);
		context.waitTicks(10);
		context.takeScreenshot("crowd-decided");
		context.waitTicks(60);
		action(server, "stop", null);
		reset(server);

		settings = fight();
		settings.chaos = Settings.Chaos.RANDOM;
		settings.chaosSeconds = 20;
		start(context, server, settings);
		server.waitFor(s -> Peek.happened() == 1, 500);
		check(true, "By chance, something happens by itself");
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
		check(all.size() > 30, "There are a lot of them: " + all.size());
		for (String key : all) {
			run(context, server, key, 80);
			if (List.of("meteors", "chickens", "wanted", "moon").contains(key)) context.takeScreenshot("surprise-" + key);
		}
		server.runOnServer(s -> check(Peek.event("nothing like this") != null, "Something that doesn't exist is refused"));
		// The longest lasts 45 seconds. After that, everyone is who they were.
		for (int i = 0; i < 50; i++) {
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

	/** The best moment of a round, for everyone, and then back to where they were. */
	private static void highlight(ClientGameTestContext context, TestServerContext server) {
		for (int turn = 0; turn < 2; turn++) {
			boolean skip = turn == 1;
			Settings settings = fight();
			settings.highlights = true;
			settings.lives = 1;
			settings.map = ArenaMap.COLOSSEUM;
			settings.mapSize = Settings.MapSize.SMALL;
			start(context, server, settings);
			context.waitTicks(110);
			if (skip) server.runOnServer(s -> {
				ServerPlayer p = friend(s, "Friend3");
				check(Peek.clip(p) == null && Peek.clip(p) != null, "Anyone can clip what just happened, but not twice at once");
			});
			slay(server, "Friend2", "Friend1");
			context.waitTicks(30);
			slay(server, "Friend3", "Friend1");
			context.waitTicks(20);
			server.runOnServer(s -> {
				ServerPlayer p = host(s);
				p.setInvulnerableTime(0);
				p.damageCooldownTime = 0;
				p.hurtServer(p.level(), p.damageSources().playerAttack(friend(s, "Friend1")), 500);
			});
			waitFor(server, Phase.ENDED, 60);
			Map<String, BlockPos> was = server.computeOnServer(s -> s.getPlayerList().getPlayers().stream().collect(java.util.stream.Collectors.toMap(ServerPlayer::getPlainTextName, ServerPlayer::blockPosition)));
			server.waitFor(s -> Peek.highlighting(), 100);
			int kept = server.computeOnServer(s -> Peek.recorded()[0]);
			context.waitTicks(60);
			context.takeScreenshot("highlight-" + turn);
			server.runOnServer(s -> {
				check(s.getPlayerList().getPlayers().stream().allMatch(ServerPlayer::isSpectator), "Everyone watches the play of the game");
				check(Peek.recorded()[0] == kept, "Nothing is recorded meanwhile");
			});
			if (skip) server.runOnServer(s -> s.getPlayerList().getPlayers().stream().limit(2).forEach(p -> p.setShiftKeyDown(true)));
			else {
				context.waitTicks(70);
				context.takeScreenshot("highlight-hit");
			}
			server.waitFor(s -> !Peek.highlighting(), skip ? 30 : 500);
			context.waitTicks(3);
			server.runOnServer(s -> {
				ServerPlayer winner = friend(s, "Friend1");
				check(!winner.isSpectator() && winner.blockPosition().closerThan(was.get("Friend1"), 3), "The winner is back where they stood");
				for (ServerPlayer p : s.getPlayerList().getPlayers()) p.setShiftKeyDown(false);
				if (skip) check(Peek.saveLast(host(s)).startsWith("Saved"), "The round can be kept");
			});
			action(server, "reset", null);
			waitFor(server, Phase.IDLE, 1200);
		}
		List<String> reel = server.computeOnServer(s -> Peek.reel());
		check(reel.size() == 2 && reel.getFirst().equals("Clip by Friend3: Friend3"), "The best moments begin with what people clipped: " + reel);
		server.runOnServer(s -> s.getCommands().performPrefixedCommand(host(s).createCommandSourceStack(), "replay best"));
		server.waitFor(s -> Peek.highlighting(), 200);
		context.waitTicks(80);
		context.takeScreenshot("clip");
		server.waitFor(s -> !Peek.highlighting(), 1200);
		context.waitTicks(20);
	}

	private static long iceNear(net.minecraft.server.MinecraftServer s) {
		return BlockPos.betweenClosedStream(Peek.center().offset(-8, -4, -8), Peek.center().offset(8, 8, 8)).filter(at -> s.overworld().getBlockState(at).is(net.minecraft.world.level.block.Blocks.PACKED_ICE)).count();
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
		settings.gravestones = false;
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
			for (String name : List.of("Player0", "Friend1", "Friend2", "Friend3")) Peek.click(name.equals("Player0") ? host(s) : friend(s, name), "hero:" + (name.equals("Friend1") ? "TITAN" : "ANGEL"));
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
					BlockPos middle = Peek.center();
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
						case "TRICKSTER small" -> check(p.position().distanceTo(was) > 4, "They trade places");
						case "ANGEL big" -> check(p.getAbilities().flying, "Wings are for flying");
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

	/** A short night, from the first arrival to the crown. */
	private static void night(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> Matchpoint.game().onAction(host(s), "night", "2"));
		waitFor(server, Phase.LOBBY, 1200);
		context.waitTicks(60);
		context.takeScreenshot("night-island");
		server.runOnServer(s -> {
			check(Peek.offered().size() == 3, "Three games to choose from: " + Peek.offered());
			for (ServerPlayer p : s.getPlayerList().getPlayers()) {
				check(p.gameMode() == GameType.ADVENTURE && p.blockPosition().closerThan(Peek.island(), 20), p.getPlainTextName() + " is on the island");
				check(!p.hurtServer(p.level(), p.damageSources().generic(), 5), "Nothing hurts here");
			}
			ServerPlayer climber = friend(s, "Friend2");
			BlockPos bell = Peek.bell();
			climber.teleportTo(bell.getX() + 0.5, bell.getY(), bell.getZ() + 0.5);
			friend(s, "Friend3").teleportTo(Peek.island().getX(), Peek.island().getY() - 12, Peek.island().getZ());
		});
		context.waitTicks(3);
		server.runOnServer(s -> {
			check(Peek.stars("Friend2") == 1, "The first one at the bell gets a star");
			check(friend(s, "Friend3").getY() > Peek.island().getY() - 2, "Whoever falls off is put back");
		});
		context.takeScreenshot("night-bell");
		// Everyone wants the same one, so it starts early.
		String wanted = server.computeOnServer(s -> {
			for (ServerPlayer p : s.getPlayerList().getPlayers()) p.teleportTo(Peek.pad(1).getX() + 0.5, Peek.pad(1).getY(), Peek.pad(1).getZ() + 0.5);
			return Peek.offered().get(1);
		});
		context.waitTicks(20);
		context.takeScreenshot("night-choice");
		waitFor(server, Phase.FIGHT, 2400);
		server.runOnServer(s -> check(Peek.settings().summary() != null, wanted + " is being played"));
		context.waitTicks(20);
		server.runOnServer(s -> Peek.finishNow());
		waitFor(server, Phase.LOBBY, 400);
		context.waitTicks(20);
		context.takeScreenshot("night-second");
		server.runOnServer(s -> {
			for (ServerPlayer p : s.getPlayerList().getPlayers()) check(p.isAlive() && !p.isSpectator() && p.blockPosition().closerThan(Peek.island(), 20), p.getPlainTextName() + " is back on the island");
			check(!Peek.offered().contains(wanted), "The same game doesn't come up again");
			Peek.playIdea("Sumo");
		});
		waitFor(server, Phase.FIGHT, 2400);
		drop(server, "Friend2");
		context.waitTicks(80);
		drop(server, "Friend2");
		drop(server, "Friend3");
		context.waitTicks(80);
		drop(server, "Friend3");
		server.runOnServer(s -> Peek.finishNow());
		waitFor(server, Phase.LOBBY, 400);
		context.waitTicks(30);
		context.takeScreenshot("night-crown");
		server.runOnServer(s -> {
			check(Peek.offered().isEmpty() || Matchpoint.game().phase() == Phase.LOBBY, "The last visit is for the crown");
			check(s.getPlayerList().getPlayers().stream().anyMatch(p -> p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).is(net.minecraft.world.item.Items.GOLDEN_HELMET)), "Someone wears it");
		});
		waitFor(server, Phase.IDLE, 2400);
		check(true, "The night ends by itself, with everything put back");

		// The owner can end it any time.
		server.runOnServer(s -> Matchpoint.game().onAction(host(s), "night", "5"));
		waitFor(server, Phase.LOBBY, 1200);
		context.waitTicks(10);
		action(server, "stop", null);
		waitFor(server, Phase.IDLE, 1200);
	}

	/** Far below, where nobody comes back from by themselves. */
	private static void drop(TestServerContext server, String name) {
		server.runOnServer(s -> {
			ServerPlayer p = friend(s, name);
			if (p.isSpectator() || Matchpoint.game().phase() != Phase.FIGHT) return;
			p.teleportTo(p.getX(), p.getY() - 60, p.getZ());
		});
		server.waitFor(s -> Matchpoint.game().phase() != Phase.FIGHT || friend(s, name).isSpectator() || friend(s, name).isDeadOrDying(), 60);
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
