package dev.matchpoint.test;

import static dev.matchpoint.test.TestWorld.*;

import dev.matchpoint.ArenaMap;
import dev.matchpoint.Phase;
import dev.matchpoint.Settings;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/** Builds every map in every size, checks the starts, and clears it away again. */
public class MapTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		List<ArenaMap> maps = Arrays.stream(ArenaMap.values()).filter(m -> m != ArenaMap.MY_WORLD && m != ArenaMap.RANDOM && m != ArenaMap.VOTE && wanted(m.name())).toList();
		if (maps.isEmpty()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			BlockPos middle = server.computeOnServer(s -> {
				for (int i = 1; i <= 3; i++) join(s, "Friend" + i);
				return host(s).blockPosition();
			});
			Map<String, String> before = server.computeOnServer(s -> snapshot(s.overworld(), middle, 70));
			server.runOnServer(s -> {
				java.util.Set<String> wrong = dev.matchpoint.Peek.mapProblems();
				for (String problem : wrong) dev.matchpoint.Matchpoint.LOGGER.error("MAP BLOCK {}", problem);
				check(wrong.isEmpty(), "Every block on every map exists");
			});
			for (ArenaMap map : maps) {
				for (Settings.MapSize size : Settings.MapSize.values()) {
					if (size == Settings.MapSize.AUTO) continue;
					Settings settings = new Settings();
					settings.gatherMode = Settings.GatherMode.RANDOM;
					settings.map = map;
					settings.mapSize = size;
					// The smallest odd one, and the biggest there is.
					settings.mapRadius = map == ArenaMap.SKY_ISLANDS ? 100 : 33;
					String name = map.label + " " + size.label;
					long started = System.nanoTime();
					action(server, "start", settings);
					waitFor(server, Phase.COUNTDOWN, 1200);
					dev.matchpoint.Matchpoint.LOGGER.info("{} built in {} ms", name, (System.nanoTime() - started) / 1_000_000);
					server.runOnServer(s -> checkStarts(s.getPlayerList().getPlayers(), name));
					waitFor(server, Phase.FIGHT, 200);
					server.waitFor(s -> true, 5);
					context.waitTicks(20);
					server.runOnServer(s -> {
						for (ServerPlayer p : s.getPlayerList().getPlayers()) check(p.isAlive() && p.getHealth() == p.getMaxHealth(), name + ": " + p.getPlainTextName() + " starts unharmed");
					});
					if (size == Settings.MapSize.MEDIUM) picture(context, world, map);
					server.runOnServer(s -> {
						if (map == ArenaMap.MOON) check(friend(s, "Friend1").getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.GRAVITY) < 0.04, "Everyone weighs less on the moon");
						if (map == ArenaMap.SUNKEN_CITY) check(friend(s, "Friend1").hasEffect(net.minecraft.world.effect.MobEffects.WATER_BREATHING), "Nobody drowns in the sunken city");
						BlockPos spot = dev.matchpoint.Peek.middle();
						check(s.overworld().getBlockState(spot).getCollisionShape(s.overworld(), spot).isEmpty() && s.overworld().getBlockState(spot.below()).isSolid(), name + ": there's a place to stand in the middle, at " + spot);
					});
					if (map == ArenaMap.SKY_ISLANDS && size == Settings.MapSize.SMALL) {
						server.runOnServer(s -> {
							ServerPlayer p = friend(s, "Friend1");
							p.teleportTo(p.getX(), p.getY() - 17, p.getZ());
						});
						server.waitFor(s -> friend(s, "Friend1").isDeadOrDying(), 20);
					}
					action(server, "reset", null);
					waitFor(server, Phase.IDLE, 1200);
				}
				server.runOnServer(s -> same(before, snapshot(s.overworld(), middle, 70), map.label + " is cleared away"));
			}
		}
	}

	private static void checkStarts(List<ServerPlayer> players, String name) {
		double min = Double.MAX_VALUE, max = 0;
		for (ServerPlayer p : players) {
			double nearest = players.stream().filter(o -> o != p).mapToDouble(o -> o.position().distanceTo(p.position())).min().orElse(0);
			min = Math.min(min, nearest);
			max = Math.max(max, nearest);
			check(p.level().getBlockState(p.blockPosition().below()).isSolid() && p.level().noCollision(p), name + ": " + p.getPlainTextName() + " stands on solid ground at " + p.position());
		}
		check(max - min < 2, name + ": evenly spaced, " + min + " to " + max);
	}

	private static void picture(ClientGameTestContext context, TestSingleplayerContext world, ArenaMap map) {
		world.getServer().runOnServer(s -> {
			ServerPlayer host = host(s);
			Vec3 center = Vec3.ZERO;
			for (ServerPlayer p : s.getPlayerList().getPlayers()) center = center.add(p.position().scale(0.25));
			host.setGameMode(GameType.SPECTATOR);
			host.teleportTo(host.level(), center.x, center.y + 42, center.z + 50, java.util.Set.of(), 180, 42, true);
		});
		context.waitTicks(10);
		world.getConnection().waitForChunksRender();
		context.takeScreenshot("map-" + map.name().toLowerCase());
	}
}
