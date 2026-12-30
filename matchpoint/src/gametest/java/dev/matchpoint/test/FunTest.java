package dev.matchpoint.test;

import static dev.matchpoint.test.ModesTest.reset;
import static dev.matchpoint.test.TestWorld.*;

import dev.matchpoint.ArenaMap;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Peek;
import dev.matchpoint.Phase;
import dev.matchpoint.Settings;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The things around a fight: a second chance, gravestones, numbers, cheering, a new pile in your hand and somebody else's bag. */
public class FunTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!wanted("fun")) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			server.runOnServer(s -> {
				for (int i = 1; i <= 4; i++) join(s, "Friend" + i);
				Peek.dayWith("Play ");
			});
			context.waitTicks(20);
			chance(context, server);
			swapped(context, server);
			poll(context, server);
		}
	}

	/** Everyone decides what's next. */
	private static void poll(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			for (int i = 1; i <= 4; i++) s.getCommands().performPrefixedCommand(friend(s, "Friend" + i).createCommandSourceStack(), "mp wish");
			new Friend(s, "Friend1").look().click("Sumo");
			for (int i = 1; i <= 4; i++) friend(s, "Friend" + i).closeContainer();
			s.getCommands().performPrefixedCommand(friend(s, "Friend2").createCommandSourceStack(), "mp poll");
			check(Peek.poll().isEmpty(), "Someone who can't start games can't ask everyone either");
			s.getCommands().performPrefixedCommand(host(s).createCommandSourceStack(), "mp poll");
			check(Peek.poll().size() == 7 && Peek.poll().getFirst().equals("Sumo"), "What someone said they'd like is on it: " + Peek.poll());
		});
		context.waitTicks(10);
		context.takeScreenshot("poll");
		server.runOnServer(s -> {
			for (int i = 1; i <= 4; i++) {
				Friend one = new Friend(s, "Friend" + i).look();
				check(one.title().equals("What should we play?"), "The page opens for Friend" + i);
				one.click("Sumo");
			}
			Peek.vote(host(s), 1);
		});
		server.waitFor(s -> Matchpoint.game().phase().running(), 200);
		server.runOnServer(s -> check(Peek.menuSettings(host(s)).goal == Settings.Goal.SUMO, "Whatever has the most votes starts by itself: " + Peek.menuSettings(host(s)).goal));
		action(server, "stop", null);
		reset(server);
	}

	private static Settings settings() {
		Settings settings = new Settings();
		settings.gatherMode = Settings.GatherMode.NOTHING;
		settings.starterGear = Settings.StarterGear.IRON;
		settings.map = ArenaMap.COLOSSEUM;
		settings.countdown = 1;
		settings.graceSeconds = 0;
		settings.lives = 1;
		settings.tidySeconds = 0;
		settings.matchMode = Settings.MatchMode.values()[0];
		return settings;
	}

	private static void chance(ClientGameTestContext context, TestServerContext server) {
		String before = server.computeOnServer(s -> String.join(", ", Peek.daily("Friend1")));
		Settings settings = settings();
		settings.secondChance = true;
		action(server, "start", settings);
		waitFor(server, Phase.FIGHT, 2400);
		context.waitTicks(5);

		// A new pile takes the place of the last one.
		server.runOnServer(s -> {
			ServerPlayer p = friend(s, "Friend3");
			p.getInventory().setSelectedSlot(4);
			p.getInventory().setItem(4, new ItemStack(Items.COBBLESTONE));
			p.getInventory().setItem(20, new ItemStack(Items.COBBLESTONE, 12));
		});
		context.waitTicks(4);
		server.runOnServer(s -> friend(s, "Friend3").getInventory().setItem(4, ItemStack.EMPTY));
		context.waitTicks(4);
		server.runOnServer(s -> check(friend(s, "Friend3").getInventory().getItem(4).getCount() == 12 && friend(s, "Friend3").getInventory().getItem(20).isEmpty(), "Using up the last one brings the next pile into your hand"));

		// A number for whoever hits.
		server.runOnServer(s -> {
			ServerPlayer p = friend(s, "Friend3");
			p.setInvulnerableTime(0);
			p.damageCooldownTime = 0;
			p.hurtServer(p.level(), p.damageSources().playerAttack(host(s)), 4);
			check(Peek.numbers() == 1, "A hit shows what it did");
		});
		context.waitTicks(8);
		context.takeScreenshot("fun-number");
		context.waitTicks(16);
		server.runOnServer(s -> check(Peek.numbers() == 0, "For a moment"));

		slay(server, "Friend1", "Friend3");
		respawn(server);
		context.waitTicks(5);
		server.runOnServer(s -> {
			check(Peek.graves() == 1, "A gravestone stands where someone went down");
			check(Peek.pit().isEmpty() && Matchpoint.game().phase() == Phase.FIGHT, "The first one waits for the next");
			ServerPlayer from = friend(s, "Friend1");
			check(Peek.cheer(from, "Friend3", false) == null, "Whoever watches can cheer");
			check(Peek.cheer(from, "Friend3", true) != null, "Not without end");
		});
		context.waitTicks(55);
		server.runOnServer(s -> {
			float health = friend(s, "Friend3").getHealth();
			check(Peek.cheer(friend(s, "Friend1"), "Friend3", true) == null && friend(s, "Friend3").getHealth() == health, "And throw a tomato that does nothing");
			check(Peek.cheer(friend(s, "Friend3"), "Friend4", true) != null, "Nobody throws them while they fight");
		});
		slay(server, "Friend2", "Friend3");
		respawn(server);
		server.waitFor(s -> Peek.pit().size() == 2, 100);
		server.runOnServer(s -> check(Peek.pit().containsAll(List.of("Friend1", "Friend2")) && friend(s, "Friend1").getY() > friend(s, "Friend3").getY() + 20, "Two who are out fight for their way back, high above the rest"));
		context.runOnClient(c -> {
		});
		context.waitTicks(70);
		server.runOnServer(s -> {
			ServerPlayer p = friend(s, "Friend2"), o = friend(s, "Friend1");
			p.teleportTo(p.getX(), p.getY() - 9, p.getZ() + 14);
		});
		server.waitFor(s -> Peek.pit().isEmpty(), 60);
		context.waitTicks(5);
		server.runOnServer(s -> check(Peek.playing("Friend1") && !Peek.playing("Friend2") && Matchpoint.game().phase() == Phase.FIGHT && friend(s, "Friend1").getY() < friend(s, "Friend3").getY() + 20, "Whoever falls off is out for good, and the other one is back in"));
		// Whoever comes back is safe for a moment.
		context.waitTicks(70);
		slay(server, "Friend1", "Friend3");
		respawn(server);
		context.waitTicks(20);
		server.runOnServer(s -> check(Peek.pit().isEmpty() && !Peek.playing("Friend1"), "One second chance is all there is"));
		slay(server, "Friend4", "Friend3");
		respawn(server);
		server.runOnServer(s -> {
			ServerPlayer p = host(s);
			p.setInvulnerableTime(0);
			p.damageCooldownTime = 0;
			p.hurtServer(p.level(), p.damageSources().playerAttack(friend(s, "Friend3")), 10_000);
		});
		waitFor(server, Phase.ENDED, 400);
		server.runOnServer(s -> check(Peek.graves() == 0, "The gravestones go when the round is over"));
		String after = server.computeOnServer(s -> String.join(", ", Peek.daily("Friend1")));
		check(!before.equals(after), "The round counts for today's challenges: " + before + " became " + after);
		reset(server);
	}

	private static int count(ServerPlayer p, Item item) {
		int count = 0;
		for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(item)) count += p.getInventory().getItem(i).getCount();
		return count;
	}

	/** Everyone fights with what somebody else picked. */
	private static void swapped(ClientGameTestContext context, TestServerContext server) {
		Settings settings = settings();
		settings.gatherMode = Settings.GatherMode.TIMER;
		settings.gatherSeconds = 60;
		settings.starterGear = Settings.StarterGear.NONE;
		settings.passItOn = true;
		action(server, "start", settings);
		waitFor(server, Phase.GATHER, 2400);
		context.waitTicks(5);
		List<Item> picks = List.of(Items.DIAMOND_SWORD, Items.BOW, Items.TRIDENT, Items.MACE);
		server.runOnServer(s -> {
			for (int i = 0; i < 4; i++) friend(s, "Friend" + (i + 1)).getInventory().setItem(0, new ItemStack(picks.get(i)));
		});
		action(server, "skip", null);
		waitFor(server, Phase.FIGHT, 2400);
		server.runOnServer(s -> {
			int all = 0;
			for (int i = 0; i < 4; i++) {
				check(count(friend(s, "Friend" + (i + 1)), picks.get(i)) == 0, "Friend" + (i + 1) + " doesn't have what they picked themselves");
				for (Item item : picks) all += count(friend(s, "Friend" + (i + 1)), item);
			}
			for (Item item : picks) all += count(host(s), item);
			check(all == 4, "Everything somebody picked is with somebody else");
		});
		action(server, "stop", null);
		reset(server);
	}
}
