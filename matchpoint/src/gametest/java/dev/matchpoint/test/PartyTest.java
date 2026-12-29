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
		if (List.of("surprises", "cards").stream().noneMatch(TestWorld::wanted)) return;
		surprises = true;
		Probe.print();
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
