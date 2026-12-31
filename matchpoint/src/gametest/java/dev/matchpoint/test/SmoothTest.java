package dev.matchpoint.test;

import static dev.matchpoint.test.ModesTest.reset;
import static dev.matchpoint.test.TestWorld.*;

import dev.matchpoint.ArenaMap;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Peek;
import dev.matchpoint.Phase;
import dev.matchpoint.Settings;
import dev.matchpoint.client.Seen;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** What came with 5.1: maps that are ready before anyone waits for them, and what the mod draws over the game. */
public class SmoothTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!wanted("quick") && !wanted("display")) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			if (wanted("quick")) letIn(context, server);
			server.runOnServer(s -> {
				for (int i = 1; i <= 3; i++) join(s, "Friend" + i);
			});
			context.waitTicks(20);
			if (wanted("quick")) {
				keeps(context, server);
				ahead(context, server);
			}
			if (wanted("display")) {
				moving(server);
				display(context, server);
				watching(context, server);
			}
		}
	}

	/** One click opens the world, for whoever is alone in it. */
	private static void letIn(ClientGameTestContext context, TestServerContext server) {
		context.runOnClient(c -> c.gui.setScreen(new dev.matchpoint.client.MatchpointScreen(null)));
		context.waitTicks(30);
		page(context, "Players");
		context.waitTicks(10);
		check(!server.computeOnServer(MinecraftServer::isPublished), "The world is closed at first");
		click(context, "Let friends in");
		context.waitTicks(5);
		check(server.computeOnServer(MinecraftServer::isPublished), "One click opens it");
		context.takeScreenshot("let-friends-in");
		context.runOnClient(c -> {
			check(c.gui.screen() instanceof dev.matchpoint.client.MatchpointScreen, "And the panel is still there: " + c.gui.screen());
			c.getSingleplayerServer().unpublishServer();
			c.gui.setScreen(null);
		});
		context.waitTicks(5);
	}

	private static Settings fight(ArenaMap map) {
		Settings s = new Settings();
		s.gatherMode = Settings.GatherMode.NOTHING;
		s.map = map;
		s.mapSize = Settings.MapSize.SMALL;
		s.countdown = 1;
		s.graceSeconds = 0;
		s.tidySeconds = 0;
		s.breakSeconds = 3;
		return s;
	}

	/** Round two is on the same map, so it only has to be tidied up. */
	private static void keeps(ClientGameTestContext context, TestServerContext server) {
		BlockPos here = server.computeOnServer(s -> host(s).blockPosition());
		Map<String, String> before = server.computeOnServer(s -> snapshot(s.overworld(), here, 40));
		Settings settings = fight(ArenaMap.TOWN);
		settings.matchMode = Settings.MatchMode.FIRST_TO;
		settings.matchTarget = 5;
		server.runOnServer(s -> settings.spectators.add(host(s).getStringUUID()));
		action(server, "start", settings);
		waitFor(server, Phase.COUNTDOWN, 1200);
		BlockPos middle = server.computeOnServer(s -> Peek.center());
		waitFor(server, Phase.FIGHT, 600);
		Map<String, String> built = server.computeOnServer(s -> {
			ServerLevel level = s.overworld();
			return snapshot(level, middle, 40);
		});
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			level.setBlockAndUpdate(middle.below(), Blocks.AIR.defaultBlockState());
			level.setBlockAndUpdate(middle.above(5), Blocks.WATER.defaultBlockState());
			level.setBlockAndUpdate(middle.above(12), Blocks.SAND.defaultBlockState());
			level.addFreshEntity(new ItemEntity(level, middle.getX() + 2, middle.getY() + 2, middle.getZ(), new ItemStack(Items.DIAMOND)));
		});
		context.waitTicks(40);
		slay(server, "Friend1", "Friend3");
		context.waitTicks(3);
		slay(server, "Friend2", "Friend3");
		waitFor(server, Phase.ENDED, 200);
		int[] longest = {0};
		until(server, s -> {
			Phase phase = Matchpoint.game().phase();
			if (phase == Phase.RESTORING || phase == Phase.BUILDING) longest[0]++;
			return phase == Phase.COUNTDOWN || phase == Phase.FIGHT;
		}, 1200);
		check(longest[0] <= 2, "The next round on the same map begins right away, after " + longest[0] + " ticks of waiting");
		check(server.computeOnServer(s -> Peek.center()).equals(middle), "It's the same map");
		waitFor(server, Phase.FIGHT, 200);
		Map<String, String> again = server.computeOnServer(s -> snapshot(s.overworld(), middle, 40));
		int[] wrong = {0, 0};
		built.forEach((where, what) -> {
			if (where.contains(",") && !where.endsWith("data") && !what.contains("chest") && !what.equals(again.get(where))) wrong[0]++;
		});
		again.forEach((where, what) -> {
			if (where.contains(",") && !where.endsWith("data") && !what.contains("chest") && !built.containsKey(where)) wrong[1]++;
		});
		check(wrong[0] == 0 && wrong[1] == 0, "The map is as good as new: " + wrong[0] + " blocks differ, " + wrong[1] + " are extra");
		check(server.computeOnServer(s -> {
			for (var e : s.overworld().getAllEntities()) if (e instanceof ItemEntity item && item.getItem().is(Items.DIAMOND)) return false;
			return true;
		}), "Nothing of the last round lies around");
		action(server, "reset", null);
		waitFor(server, Phase.IDLE, 600);
		context.waitTicks(5);
		server.runOnServer(s -> same(before, snapshot(s.overworld(), here, 40), "After two rounds on the same map the world is as it was"));
	}

	/** While someone looks at the menu, the map in it is drawn already. */
	private static void ahead(ClientGameTestContext context, TestServerContext server) {
		reset(server);
		Settings settings = fight(ArenaMap.JUNGLE);
		settings.mapSize = Settings.MapSize.LARGE;
		action(server, "sync", settings);
		for (int i = 0; i < 6; i++) {
			action(server, "state", null);
			context.waitTicks(10);
		}
		until(server, s -> Peek.plans() > 0, 100);
		until(server, s -> Peek.drawn(), 400);
		check(server.computeOnServer(s -> Peek.plans()) > 0, "The map is drawn before anyone starts");
		long from = System.nanoTime();
		action(server, "start", settings);
		until(server, s -> Peek.built() > 0, 40);
		long took = (System.nanoTime() - from) / 1_000_000;
		check(took < 1500, "So building begins right away, after " + took + " ms");
		waitFor(server, Phase.COUNTDOWN, 1200);
		Matchpoint.LOGGER.info("QUICK: the jungle was ready after {} ms", (System.nanoTime() - from) / 1_000_000);
		reset(server);
		Settings surprise = fight(ArenaMap.RANDOM);
		action(server, "sync", surprise);
		action(server, "state", null);
		context.waitTicks(45);
		until(server, s -> Peek.drawn(), 400);
		ArenaMap promised = server.computeOnServer(s -> Peek.ahead());
		action(server, "start", surprise);
		waitFor(server, Phase.COUNTDOWN, 1200);
		check(promised != null && server.computeOnServer(s -> Peek.map()) == promised, "A surprise map is drawn ahead too: " + promised);
		reset(server);
	}

	/** What friends without the mod get: big words, the list's name and pages that move, and end as they should. */
	private static void moving(TestServerContext server) {
		for (String kind : new String[] {"count", "go", "win", "place", "over", "alarm"}) {
			List<String> all = Peek.moving("Friend1 wins!", kind);
			check(all.size() > 3 && all.size() < 40 && all.stream().allMatch(s -> s.contains("Friend1 wins!")) && all.getLast().equals("Friend1 wins!"), "Big words move without losing a letter: " + kind + ", " + all.size() + " pictures");
		}
		server.runOnServer(s -> {
			ServerPlayer p = friend(s, "Friend1");
			Peek.click(p, "me");
			check(!Peek.pictures(p).isEmpty() && Peek.grown(p) < Peek.pictures(p).size(), "A page grows: " + Peek.grown(p) + " of " + Peek.pictures(p).size());
		});
		until(server, s -> Peek.grown(friend(s, "Friend1")) == Peek.pictures(friend(s, "Friend1")).size(), 12);
		server.runOnServer(s -> {
			ServerPlayer p = friend(s, "Friend1");
			Peek.click(p, "me:prefs");
			Peek.pressNamed(p, "Moving menus");
			Peek.click(p, "me");
			Peek.click(p, "me:prefs");
			check(Peek.pref(p, "MOTION").equals("Off") && Peek.grown(p) == Peek.pictures(p).size(), "Who turns that off has every page at once");
			Peek.pressNamed(p, "Moving menus");
			p.closeContainer();
		});
	}

	private static String seen(ClientGameTestContext context) {
		return context.computeOnClient(c -> Seen.now());
	}

	/** Goes through a round and looks at what's drawn over it. */
	private static void display(ClientGameTestContext context, TestServerContext server) {
		reset(server);
		context.runOnClient(c -> {
			Seen.display(true);
			Seen.listen();
		});
		Settings settings = fight(ArenaMap.COLOSSEUM);
		settings.countdown = 5;
		settings.flyover = true;
		settings.lives = 3;
		dev.matchpoint.Flyover.off = false;
		action(server, "start", settings);
		String flight = "";
		for (int i = 0; i < 600 && !flight.contains("cinema true"); i++) {
			context.waitTicks(1);
			flight = seen(context);
		}
		context.waitTicks(12);
		Shots.take(context, "display-flight");
		Matchpoint.LOGGER.info("DISPLAY: flight: {}", flight);
		check(flight.contains("cinema true"), "While the camera flies there are bars like in a film: " + flight);
		dev.matchpoint.Flyover.off = true;
		boolean counted = false;
		for (int i = 0; i < 400 && !counted; i++) {
			context.waitTicks(1);
			counted = seen(context).contains("title count:");
		}
		check(counted, "The countdown comes in its own way: " + seen(context));
		context.waitTicks(3);
		BufferedImage count = Shots.take(context, "display-count");
		waitFor(server, Phase.FIGHT, 400);
		context.waitTicks(4);
		Shots.take(context, "display-go");
		check(seen(context).contains("title go:GO!"), "So does the start: " + seen(context));
		context.waitTicks(60);
		String quiet = seen(context);
		check(quiet.contains("score true") && quiet.contains("bars [") && !quiet.contains("bars []"), "The score and the bar are there: " + quiet);
		slay(server, "Friend1", "Friend2");
		context.waitTicks(3);
		String kill = seen(context);
		check(kill.contains("Friend2>Friend1"), "A kill is in the corner: " + kill);
		check(context.computeOnClient(c -> Seen.chat()).stream().noneMatch(line -> line.contains("Friend2 killed")), "And not in chat as well");
		server.runOnServer(s -> friend(s, "Friend3").hurtServer(s.overworld(), friend(s, "Friend3").damageSources().fall(), 1000));
		context.waitTicks(3);
		check(seen(context).contains("Friend3"), "So is a fall: " + seen(context));
		BufferedImage with = Shots.take(context, "display-fight");
		context.getInput().holdKey(o -> o.keyPlayerList);
		context.waitTicks(12);
		Shots.take(context, "display-tab");
		check(seen(context).contains("tab true"), "Tab shows everyone: " + seen(context));
		context.getInput().releaseKey(o -> o.keyPlayerList);
		context.waitTicks(10);
		check(seen(context).contains("tab false"), "And goes away again");
		// The same moment in the game's own look, for whoever likes that better.
		context.runOnClient(c -> Seen.display(false));
		context.waitTicks(2);
		BufferedImage without = Shots.take(context, "display-off");
		context.runOnClient(c -> Seen.display(true));
		double changed = Shots.changed(with, without, 24);
		check(changed > 0.01, "The two looks really are different: " + String.format(java.util.Locale.ROOT, "%.3f", changed) + " of the picture");
		// A dark pill at the top with something bright in it.
		check(dark(count) > 0.35, "The bar at the top is dark glass: " + dark(count));
		action(server, "stop", null);
		waitFor(server, Phase.ENDED, 200);
		context.waitTicks(10);
		Shots.take(context, "display-over");
		check(!context.computeOnClient(c -> Seen.broken()), "Nothing went wrong while drawing any of it");
		reset(server);
		context.waitTicks(30);
		check(seen(context).contains("score false") && seen(context).contains("bars []"), "After it nothing is left on the screen: " + seen(context));
	}

	/** Whoever is out has everyone who's still in at the bottom of their screen. */
	private static void watching(ClientGameTestContext context, TestServerContext server) {
		reset(server);
		Settings settings = fight(ArenaMap.COLOSSEUM);
		settings.countdown = 1;
		server.runOnServer(s -> settings.spectators.add(host(s).getStringUUID()));
		action(server, "start", settings);
		waitFor(server, Phase.FIGHT, 1200);
		context.waitTicks(20);
		List<String> names = context.computeOnClient(c -> Seen.watching());
		check(names.equals(List.of("Friend1", "Friend2", "Friend3")), "Everyone who's in: " + names);
		Shots.take(context, "watching");
		context.getInput().pressKey(o -> o.keyHotbarSlots[1]);
		context.waitTicks(10);
		check(context.computeOnClient(c -> c.getCameraEntity().getPlainTextName()).equals("Friend2"), "2 looks through the second one's eyes");
		Shots.take(context, "watching-someone");
		context.getInput().pressKey(o -> o.keyHotbarSlots[1]);
		context.waitTicks(10);
		check(context.computeOnClient(c -> c.getCameraEntity() == c.player), "And again lets go");
		float before = context.computeOnClient(c -> c.player.getAbilities().getFlyingSpeed());
		context.getInput().pressKey(o -> o.keyHotbarSlots[7]);
		context.waitTicks(3);
		check(context.computeOnClient(c -> c.player.getAbilities().getFlyingSpeed()) > before * 1.5f, "8 is for flying faster");
		context.getInput().pressKey(o -> o.keyHotbarSlots[8]);
		context.waitTicks(8);
		check(context.computeOnClient(c -> c.gui.screen() instanceof dev.matchpoint.client.MatchpointScreen), "9 is the menu");
		context.setScreen(() -> null);
		action(server, "stop", null);
		reset(server);
		context.waitTicks(20);
		check(context.computeOnClient(c -> Seen.watching()).isEmpty() && !context.computeOnClient(c -> Seen.broken()), "After it it's gone");
	}

	/** How much of the middle of the top edge is dark. */
	private static double dark(BufferedImage picture) {
		int n = 0, all = 0, w = picture.getWidth();
		int scale = Math.max(1, w / 480);
		for (int x = w / 2 - 50 * scale; x < w / 2 + 50 * scale; x++) for (int y = 9 * scale; y < 27 * scale; y++) {
			int c = picture.getRGB(x, y);
			all++;
			if ((c >> 16 & 255) < 90 && (c >> 8 & 255) < 90 && (c & 255) < 110) n++;
		}
		return n / (double) all;
	}
}
