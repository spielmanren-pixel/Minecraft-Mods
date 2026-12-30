package dev.matchpoint.test;

import static dev.matchpoint.test.ModesTest.reset;
import static dev.matchpoint.test.TestWorld.*;

import com.mojang.blaze3d.platform.InputConstants;
import dev.matchpoint.ArenaMap;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Peek;
import dev.matchpoint.Phase;
import dev.matchpoint.Recap;
import dev.matchpoint.Settings;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** The summary after a round and after a match, with and without the mod, and choosing what's on them. */
public class SummaryTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!wanted("summary")) return;
		words();
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			server.runOnServer(s -> {
				for (int i = 1; i <= 2; i++) join(s, "Friend" + i);
				Peek.summaries(s, true);
			});
			context.waitTicks(20);
			match(context, server);
			arrange(context, server);
			quiet(context, server);
			teams(context, server);
		}
	}

	/** What doesn't need a world. */
	private static void words() {
		for (boolean whole : new boolean[] {false, true}) {
			Recap recap = Recap.example(whole);
			for (int most = 1; most <= 16; most++) {
				List<Recap.Award> awards = Recap.awards(recap, most);
				if (awards.size() > most) throw new AssertionError("More awards than asked for");
				Set<String> had = new HashSet<>();
				boolean second = false;
				for (Recap.Award a : awards) {
					if (!had.add(a.id)) second = true;
					else if (second) throw new AssertionError("Someone got a second award before " + a.who + " got one");
				}
			}
			String text = recap.copied(Recap.awards(recap, 6));
			check(text.contains("Alex") && text.contains("Zuri") && text.lines().count() > 6, "It can be copied as text");
		}
		Settings old = Settings.fromJson("{\"lives\":3}");
		check(old.roundParts.equals(Recap.ROUND) && old.matchParts.equals(Recap.MATCH) && old.summaryColumns.equals(Recap.COLUMNS) && old.roundSummary == Settings.Summary.OPEN, "Settings from before get the summaries as they start");
		Settings odd = Settings.fromJson("{\"roundParts\":[\"TABLE\",\"SOMETHING_NEW\",\"TABLE\",\"ROUNDS\"],\"summaryColumns\":[]}");
		check(odd.roundParts.equals(List.of(Recap.Part.TABLE)) && odd.summaryColumns.isEmpty(), "What a version doesn't know is left out, and nothing comes twice");
		check(Settings.fromJson(odd.toJson()).sameSummaries(odd), "What's on them is saved with everything else");
	}

	private static Settings settings() {
		Settings settings = new Settings();
		settings.gatherMode = Settings.GatherMode.NOTHING;
		settings.starterGear = Settings.StarterGear.IRON;
		settings.map = ArenaMap.COLOSSEUM;
		settings.mapSize = Settings.MapSize.SMALL;
		settings.countdown = 1;
		settings.graceSeconds = 0;
		settings.lives = 1;
		settings.tidySeconds = 0;
		return settings;
	}

	/** Friend1 takes out Friend2, and then the host takes out Friend1. */
	private static void fight(ClientGameTestContext context, TestServerContext server) {
		waitFor(server, Phase.FIGHT, 2400);
		context.waitTicks(20);
		slay(server, "Friend2", "Friend1");
		context.waitTicks(25);
		slay(server, "Friend1", "Player0");
		waitFor(server, Phase.ENDED, 60);
		if (respawns) respawn(server);
	}

	/** Everyone clicks Respawn right after the round. */
	private static boolean respawns;

	private static void look(ClientGameTestContext context, String name) {
		context.getInput().setCursorPos(5, 200);
		context.waitTicks(40);
		context.takeScreenshot("summary-" + name);
	}

	private static void type(TestServerContext server, String who, String command) {
		server.runOnServer(s -> {
			ServerPlayer p = who == null ? host(s) : friend(s, who);
			s.getCommands().performPrefixedCommand(p.createCommandSourceStack(), command);
		});
	}

	/** Nothing is at stake in the break, so whoever swings throws a snowball. */
	private static void snowball(ClientGameTestContext context, TestServerContext server) {
		Vec3 from = server.computeOnServer(s -> friend(s, "Friend1").position()), to = server.computeOnServer(s -> friend(s, "Friend2").position());
		server.runOnServer(s -> {
			ServerPlayer a = friend(s, "Friend1"), b = friend(s, "Friend2");
			check(!a.isSpectator() && !b.isSpectator(), "Whoever was out is back on the ground for the snowball fight");
			a.teleportTo(from.x, from.y + 25, from.z);
			b.teleportTo(from.x + 4, from.y + 25, from.z);
			a.setYRot(-90);
			a.setXRot(0);
			Matchpoint.game().onSwing(a);
			Matchpoint.game().onSwing(a);
		});
		context.waitTicks(5);
		server.runOnServer(s -> {
			ServerPlayer a = friend(s, "Friend1"), b = friend(s, "Friend2");
			check(Peek.snow(a) == 1 && b.getHealth() == b.getMaxHealth(), "A swing in the break throws one snowball that hits and doesn't hurt, but it was " + Peek.snow(a) + " with " + b.getHealth() + " health left");
			check(!a.getInventory().contains(new ItemStack(Items.SNOWBALL)) && !b.getInventory().contains(new ItemStack(Items.SNOWBALL)), "Nobody has a snowball from it");
			a.teleportTo(from.x, from.y, from.z);
			b.teleportTo(to.x, to.y, to.z);
			a.resetFallDistance();
			b.resetFallDistance();
		});
	}

	private static void match(ClientGameTestContext context, TestServerContext server) {
		Settings settings = settings();
		settings.matchMode = Settings.MatchMode.FIRST_TO;
		settings.matchTarget = 2;
		settings.breakSeconds = 30;
		settings.summarySeconds = 0;
		action(server, "start", settings);
		fight(context, server);
		check(!open(context, "SummaryScreen"), "The winner is shown first, without anything over it");
		context.waitTicks(80);
		check(server.computeOnServer(s -> Peek.pictures(friend(s, "Friend1")).isEmpty()), "It waits for whoever is still looking at the death screen");
		respawn(server);
		context.waitTicks(15);
		check(open(context, "SummaryScreen"), "Then the summary opens by itself");
		check(!shows(context, "Awards") && !shows(context, "How it went"), "With only who won and the scores: " + labels(context));
		look(context, "short");
		click(context, "Details");
		context.waitTicks(10);
		check(shows(context, "Podium: Player0, Friend1, Friend2") && shows(context, "Everyone") && shows(context, "Awards") && shows(context, "Your round") && shows(context, "How it went"), "Everything that's turned on is on it");
		check(!shows(context, "Every round") && !shows(context, "Teams"), "And nothing that isn't about this round");
		look(context, "round");
		server.runOnServer(s -> {
			Map<Integer, String> page = Peek.pictures(friend(s, "Friend1"));
			check(page.getOrDefault(4, "").startsWith("Player0") && page.getOrDefault(9, "").startsWith("1.  Player0") && page.getOrDefault(10, "").startsWith("2.  Friend1") && page.getOrDefault(11, "").startsWith("3.  Friend2"), "Without the mod it opens too, with everyone in the right order");
			check(page.get(10).contains("Kills: 1") && page.get(9).contains("Damage done: "), "With the numbers that are turned on");
			check(!page.containsKey(27) && page.getOrDefault(46, "").startsWith("Details"), "And nothing else");
			check(page.values().stream().noneMatch(p -> p.startsWith("What's on this page") || p.startsWith("Next round now")), "Friends don't get the owner's buttons");
			check(page.getOrDefault(53, "").startsWith("I'm ready"), "They can say they're ready right there");
			Peek.press(friend(s, "Friend1"), 46);
			check(Peek.pictures(friend(s, "Friend1")).getOrDefault(27, "").contains("\n"), "The details have the awards");
			Peek.press(friend(s, "Friend1"), 53);
		});
		click(context, "Copy");
		context.waitTicks(3);
		check(context.computeOnClient(c -> c.keyboardHandler.getClipboard()).startsWith("Matchpoint: Player0"), "It can be copied to paste to friends");
		snowball(context, server);
		click(context, "Next round now");
		waitFor(server, Phase.COUNTDOWN, 200);
		context.waitTicks(5);
		check(!open(context, "SummaryScreen") && server.computeOnServer(s -> Peek.pictures(friend(s, "Friend1")).isEmpty()), "It closes for everyone when the next round begins");
		respawns = true;

		fight(context, server);
		context.waitTicks(80);
		check(open(context, "SummaryScreen") && !shows(context, "Every round"), "The match ends with the scores as well");
		click(context, "Details");
		context.waitTicks(10);
		check(shows(context, "Every round") && shows(context, "Round by round") && shows(context, "Round 1: Last one standing, Player0"), "After the last round the whole match is summed up");
		look(context, "match");
		context.getInput().setCursorPos(300, 300);
		context.getInput().scroll(-20);
		context.waitTicks(5);
		context.takeScreenshot("summary-match-2");
		server.runOnServer(s -> Peek.press(friend(s, "Friend2"), 46));
		server.runOnServer(s -> check(Peek.pictures(friend(s, "Friend2")).values().stream().anyMatch(p -> p.startsWith("Round by round")), "Without the mod as well"));
		click(context, "Round");
		context.waitTicks(10);
		check(shows(context, "Your round"), "The last round alone is one click away");
		context.getInput().pressKey(InputConstants.KEY_LEFT);
		context.waitTicks(10);
		check(!context.computeOnClient(c -> find(c.gui.screen(), "<").active), "The arrow keys go to the rounds before");
		click(context, "All games");
		context.waitTicks(10);
		check(shows(context, "Every round"), "And all games of this evening add up");
		look(context, "evening");
	}

	private static void arrange(ClientGameTestContext context, TestServerContext server) {
		click(context, "Match");
		context.waitTicks(10);
		click(context, "What's on it");
		context.waitTicks(5);
		check(open(context, "SummaryEditor") && shows(context, "Awards: on"), "The owner can choose what's on it");
		look(context, "editor");
		click(context, "After a round");
		context.waitTicks(3);
		check(!shows(context, "Round by round: on"), "Each of the two has its own parts");
		click(context, "After a match");
		context.waitTicks(3);
		click(context, "Awards: on");
		context.waitTicks(3);
		click(context, "Hits: off");
		context.waitTicks(3);
		check(shows(context, "Awards: off") && shows(context, "Hits: on"), "A click turns something on or off");
		click(context, "Done");
		context.waitTicks(15);
		check(open(context, "SummaryScreen") && !shows(context, "Awards") && shows(context, "Every round"), "And the summary shows it right away");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(5);
		check(!open(context, "SummaryScreen"), "Escape closes it");
		type(server, "Friend1", "mp summary match");
		context.waitTicks(3);
		server.runOnServer(s -> {
			ServerPlayer p = friend(s, "Friend1");
			check(!Peek.pictures(p).containsKey(27) && Peek.pictures(p).get(9).contains("Hits: "), "Without the mod too");
			Peek.arrange(host(s), false);
			ServerPlayer owner = host(s);
			String first = Peek.pictures(owner).get(9);
			Peek.press(owner, 9);
			check(first.startsWith("Tournament tree") && Peek.pictures(owner).get(9).startsWith("Podium"), "The page of pictures for choosing works the same");
			Peek.press(owner, 8);
			check(Peek.pictures(owner).get(9).startsWith("Tournament tree"), "And it can all go back to how it was");
			owner.closeContainer();
			p.closeContainer();
		});
		reset(server);
	}

	private static void quiet(ClientGameTestContext context, TestServerContext server) {
		// Closing by itself, and only for whoever wants it.
		Settings settings = settings();
		settings.summarySeconds = 3;
		server.runOnServer(s -> Peek.summaries(friend(s, "Friend2"), false));
		action(server, "start", settings);
		fight(context, server);
		context.waitTicks(70);
		check(open(context, "SummaryScreen") && server.computeOnServer(s -> !Peek.pictures(friend(s, "Friend1")).isEmpty() && Peek.pictures(friend(s, "Friend2")).isEmpty()), "It stays closed for whoever turned it off");
		context.waitTicks(80);
		check(!open(context, "SummaryScreen") && server.computeOnServer(s -> Peek.pictures(friend(s, "Friend1")).isEmpty()), "It closes by itself when nobody touches it");
		type(server, "Friend2", "mp summary");
		context.waitTicks(3);
		check(server.computeOnServer(s -> Peek.pictures(friend(s, "Friend2")).getOrDefault(9, "").startsWith("1.  Player0")), "/mp summary opens it whenever you like");
		server.runOnServer(s -> friend(s, "Friend2").closeContainer());
		reset(server);

		settings.roundSummary = Settings.Summary.CHAT;
		action(server, "start", settings);
		fight(context, server);
		context.waitTicks(80);
		check(!open(context, "SummaryScreen") && server.computeOnServer(s -> Peek.pictures(friend(s, "Friend1")).isEmpty()), "Set to a button in chat, nothing opens by itself");
		type(server, null, "mp summary 2");
		context.waitTicks(10);
		check(open(context, "SummaryScreen"), "Rounds from before are kept too");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(3);
		reset(server);
	}

	private static void teams(ClientGameTestContext context, TestServerContext server) {
		Settings settings = settings();
		settings.teams = 2;
		settings.summarySeconds = 0;
		action(server, "start", settings);
		waitFor(server, Phase.FIGHT, 2400);
		context.waitTicks(20);
		String alone = server.computeOnServer(s -> Peek.alone());
		for (String name : List.of("Player0", "Friend1", "Friend2")) if (!name.equals(alone)) slay(server, name, alone);
		waitFor(server, Phase.ENDED, 60);
		context.waitTicks(80);
		click(context, "Details");
		context.waitTicks(3);
		check(open(context, "SummaryScreen") && shows(context, "Teams"), "With teams, each team has its own numbers");
		look(context, "teams");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(3);
		reset(server);
	}
}
