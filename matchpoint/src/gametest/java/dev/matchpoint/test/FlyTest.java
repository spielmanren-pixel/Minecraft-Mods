package dev.matchpoint.test;

import static dev.matchpoint.test.ModesTest.reset;
import static dev.matchpoint.test.TestWorld.*;

import dev.matchpoint.ArenaMap;
import dev.matchpoint.Flyover;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Peek;
import dev.matchpoint.Phase;
import dev.matchpoint.Settings;
import dev.matchpoint.client.Opening;
import dev.matchpoint.client.Seen;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/** The flight around a map before a round, and that nobody ever stands in a world that isn't drawn yet. */
public class FlyTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!wanted("fly")) return;
		Flyover.off = false;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			server.runOnServer(s -> {
				join(s, "Friend1");
				join(s, "Friend2");
			});
			context.waitTicks(100);
			// How it is without: only to know, in the log.
			fly(context, server, ArenaMap.CASTLE, false);
			for (ArenaMap map : List.of(ArenaMap.CASTLE, ArenaMap.JUNGLE, ArenaMap.CANYON)) fly(context, server, map, true);
			stopped(context, server);
		} finally {
			Flyover.off = true;
		}
	}

	private static Settings settings(ArenaMap map, boolean flyover) {
		Settings settings = new Settings();
		settings.map = map;
		settings.mapSize = Settings.MapSize.LARGE;
		settings.gatherMode = Settings.GatherMode.NOTHING;
		settings.countdown = 5;
		settings.tidySeconds = 0;
		settings.time = Settings.Time.DAY;
		settings.hostileMobs = false;
		settings.passiveMobs = false;
		settings.flyover = flyover;
		return settings;
	}

	private static boolean away(net.minecraft.client.Minecraft c) {
		return c.getCameraEntity() != c.player;
	}

	/** How far the hand is behind the head, which is what makes it move. */
	private static float hand(net.minecraft.client.Minecraft c) {
		return Math.max(Math.abs(net.minecraft.util.Mth.wrapDegrees(c.player.yBob - c.player.getYRot())), Math.abs(c.player.xBob - c.player.getXRot()));
	}

	/** Everything the camera knows about itself. */
	private static void camera(ClientGameTestContext context, String when) {
		String all = context.computeOnClient(c -> {
			StringBuilder b = new StringBuilder("sections " + c.levelRenderer.visibleSections().size());
			for (java.lang.reflect.Field f : net.minecraft.client.Camera.class.getDeclaredFields()) {
				if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || !(f.getType().isPrimitive() || f.getType() == net.minecraft.world.phys.Vec3.class)) continue;
				try {
					f.setAccessible(true);
					b.append(", ").append(f.getName()).append(' ').append(f.get(c.gameRenderer.mainCamera()));
				} catch (ReflectiveOperationException e) {
					b.append("?");
				}
			}
			return b.toString();
		});
		Matchpoint.LOGGER.info("FLY: camera {}: {}", when, all);
	}

	private static void fly(ClientGameTestContext context, TestServerContext server, ArenaMap map, boolean flyover) {
		long began = System.nanoTime();
		action(server, "start", settings(map, flyover));
		if (flyover) {
			context.waitFor(c -> away(c) && Opening.on(), 1200);
			check(server.computeOnServer(s -> Peek.flying()) == 3, "Everyone looks at the map from above, without the mod too");
			long up = System.nanoTime();
			Shots.bare(context, "fly-" + map.name().toLowerCase(Locale.ROOT));
			// Every tick of the way down: nothing may jump, and the numbers run all along.
			double[][] was = {null, null};
			double[] pull = {0}, off = {-1};
			float[] shakes = {0};
			int[] ticks = {0, 0};
			boolean[] numbers = {false};
			context.waitFor(c -> {
				double[] at = Opening.camera(1);
				if (!Opening.on() || at == null) return true;
				ticks[0]++;
				if (Seen.now().contains("title count")) {
					ticks[1]++;
					numbers[0] = true;
				}
				if (was[1] != null) pull[0] = Math.max(pull[0], Math.sqrt(Math.pow(at[0] - 2 * was[0][0] + was[1][0], 2) + Math.pow(at[1] - 2 * was[0][1] + was[1][1], 2) + Math.pow(at[2] - 2 * was[0][2] + was[1][2], 2)));
				was[1] = was[0];
				was[0] = at;
				off[0] = c.player.getEyePosition().distanceTo(new net.minecraft.world.phys.Vec3(at[0], at[1], at[2]));
				shakes[0] = Math.max(shakes[0], hand(c));
				return false;
			}, 2400);
			Matchpoint.LOGGER.info("FLY: {}: in the air after {} ms, for {} ms, {} ticks and {} of them with a number, pulled by {} at most, and {} away from the eyes in the end", map, (up - began) / 1_000_000, (System.nanoTime() - up) / 1_000_000, ticks[0], ticks[1], pull[0], off[0]);
			check(shakes[0] < 1, "The hand is where it belongs, all the way down: " + shakes[0] + " degrees off");
			check(pull[0] < 1.6, "The camera never jumps: " + pull[0]);
			check(off[0] < 0.1, "It lands exactly in their eyes: " + off[0]);
			check(numbers[0] && ticks[1] > 60, "And the countdown runs while it flies: " + ticks[1]);
			context.waitTicks(3);
			check(server.computeOnServer(s -> Peek.flying()) == 0 && !context.computeOnClient(FlyTest::away), "Then everyone has their own eyes back");
			check(server.computeOnServer(s -> Matchpoint.game().phase()) == Phase.FIGHT, "And can go right away");
		} else {
			context.waitFor(c -> Matchpoint.game().phase() == Phase.COUNTDOWN, 2400);
			context.waitTicks(3);
			Matchpoint.LOGGER.info("FLY: {} without a flight: on the map after {} ms", map, (System.nanoTime() - began) / 1_000_000);
		}
		BufferedImage first = Shots.bare(context, "landed-" + map.name().toLowerCase(Locale.ROOT) + (flyover ? "" : "-without"));
		java.util.List<BufferedImage> steps = new java.util.ArrayList<>(List.of(first));
		camera(context, "landed");
		float shakes = 0;
		for (int i = 0; i < 50; i++) {
			shakes = Math.max(shakes, context.computeOnClient(FlyTest::hand));
			context.waitTicks(1);
			if (i == 2 || i == 8 || i == 20 || i == 35) {
				steps.add(Shots.bare(context, "landed-" + i + "-" + map.name().toLowerCase(Locale.ROOT)));
				camera(context, "after " + i);
			}
		}
		check(shakes < 1, "And it holds still after that: " + shakes + " degrees off");
		BufferedImage later = Shots.bare(context, "landed-later-" + map.name().toLowerCase(Locale.ROOT) + (flyover ? "" : "-without"));
		double changed = Shots.changed(first, later, 45);
		Matchpoint.LOGGER.info("FLY: {}: {} of the picture still changed after landing", map, String.format(Locale.ROOT, "%.4f", changed));
		for (BufferedImage step : steps) {
			StringBuilder grid = new StringBuilder();
			for (int row = 0; row < 12; row++) {
				for (int column = 0; column < 32; column++) {
					int w = first.getWidth() / 32, h = first.getHeight() / 12;
					grid.append(" .:-=+*#%@".charAt(Math.min(9, (int) Math.ceil(9 * Shots.changed(step.getSubimage(column * w, row * h, w, h), later.getSubimage(column * w, row * h, w, h), 45)))));
				}
				grid.append("|");
			}
			Matchpoint.LOGGER.info("FLY: {}: a step, {}: {}", map, String.format(Locale.ROOT, "%.4f", Shots.changed(step, later, 45)), grid);
		}
		StringBuilder parts = new StringBuilder();
		for (int row = 0; row < 4; row++) {
			for (int column = 0; column < 6; column++) {
				int w = first.getWidth() / 6, h = first.getHeight() / 4;
				parts.append(String.format(Locale.ROOT, " %.2f", Shots.changed(first.getSubimage(column * w, row * h, w, h), later.getSubimage(column * w, row * h, w, h), 45)));
			}
			parts.append(" /");
		}
		Matchpoint.LOGGER.info("FLY: {}: where it changed:{}", map, parts);
		float zoom = context.computeOnClient(c -> c.player.getFieldOfViewModifier(true, 1));
		Matchpoint.LOGGER.info("FLY: {}: the view is {} times as wide as always", map, zoom);
		check(Math.abs(zoom - 1) < 0.01, "Nobody looks through a telescope before GO: " + zoom);
		if (flyover) check(changed < 0.05, "Everything is drawn the moment they stand on the map: " + changed);
		waitFor(server, Phase.FIGHT, 1200);
		reset(server);
	}

	/** Stopping in the middle of it gives everyone their eyes back. */
	private static void stopped(ClientGameTestContext context, TestServerContext server) {
		action(server, "start", settings(ArenaMap.VOLCANO, true));
		context.waitFor(FlyTest::away, 1200);
		action(server, "stop", null);
		context.waitFor(c -> !away(c), 100);
		check(server.computeOnServer(s -> Peek.flying()) == 0, "Stopping ends the flight for everyone");
		reset(server);
	}
}
