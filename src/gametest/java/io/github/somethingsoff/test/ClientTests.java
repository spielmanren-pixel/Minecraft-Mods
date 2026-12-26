package io.github.somethingsoff.test;

import io.github.somethingsoff.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

import java.util.List;

/** Plays every prank in a real game window, and types the commands as the host. */
@SuppressWarnings("UnstableApiUsage")
public class ClientTests implements FabricClientGameTest {
	static void type(TestServerContext server, String command) {
		server.runOnServer(s -> {
			ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
			s.getCommands().performPrefixedCommand(p.createCommandSourceStack(), command);
		});
	}

	static void check(boolean ok, String problem) {
		if (!ok) {
			throw new AssertionError(problem);
		}
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		// The parts can run side by side, in windows of their own.
		String part = System.getenv("TEST_PART");
		boolean menu = part == null || part.equals("menu");
		if (menu) {
			MenuTest.title(context);
		} else {
			// It would open by itself in the middle of things.
			context.runOnClient(mc -> Settings.get().shownIn = SomethingsOff.version());
		}
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			var server = world.getServer();
			world.getConnection().waitForChunksRender();
			server.runCommand("gamerule spawn_mobs false");
			server.runCommand("time set noon");
			server.runCommand("give @a stone_pickaxe");
			server.runCommand("give @a bread 20");
			server.runOnServer(s -> s.getPlayerList().getPlayers().getFirst().setGameMode(GameType.SURVIVAL));
			if (menu) {
				MenuTest.opensByItself(context);
			}
			server.runCommand("execute as @a at @s run summon sheep ^2 ^ ^6");
			server.runCommand("execute as @a at @s run summon cow ^-2 ^ ^6");
			for (String at : List.of("^-6 ^ ^10", "^7 ^ ^12", "^9 ^ ^-7", "^-9 ^ ^-4")) {
				server.runCommand("execute as @a at @s rotated 0 0 run place feature oak " + at);
			}
			context.waitTicks(20);
			if (menu) {
				MenuTest.run(context, server);
			}
			if (part == null || part.equals("quiet")) {
				shots(context, server, QUIET);
				commands(context, server);
			}
			if (part == null || part.equals("loud")) {
				shots(context, server, LOUD);
			}
			if (part == null || part.equals("louder")) {
				shots(context, server, LOUDER);
			}
			if (part == null || part.startsWith("everything")) {
				everything(context, server, part == null ? "" : part.substring(10));
			}
		}
	}

	/** Prank, then how many ticks in to take pictures. */
	private static final String QUIET = """
			thing_fence_post 5
			thing_stepping_stones 5
			thing_door_to_nowhere 5
			thing_picnic 5
			thing_still_warm 5
			thing_the_corner_man 5
			thing_tiny_front_door 5
			thing_warm_snowman 5
			thing_washing_line 5
			thing_reading_corner 5
			thing_chair_with_a_view 5
			gerald_a_nest 5
			animal_pig_in_charge 5
			animal_stacked 5
			animal_the_captain 5
			build_bus_stop 5
			build_tiny_house 5
			build_abandoned_camp 5
			story_letterbox 5
			thing_scarecrow 5
			thing_wet_floor 5
			thing_a_plaque 5
			thing_lost_cow_poster 5
			game_odd_one_out 5
			build_flat_pack 5
			build_road_works 5
			build_the_lift 5
			build_the_statue 5
			build_tiny_neighbour 5
			build_toll_booth 5
			build_vending_machine 5
			build_wishing_well 5
			thing_phone_box 5
			thing_wanted_poster 5
			thing_the_rake 5
			""";

	private static final String LOUD = """
			chaos_the_foot 45 90 200
			chaos_the_abduction 70 160
			chaos_the_anvil 50 140
			chaos_the_meteor 50 160
			chaos_cow_rain 70
			chaos_air_drop 80 260
			chaos_banner_plane 60 120
			chaos_the_tornado 60 110
			chaos_the_trial 60 200
			chaos_the_wedding 60 200
			chaos_house_party 60 260
			chaos_the_musical 50 160
			chaos_breaking_news 60 160
			chaos_extended_warranty 80
			chaos_mariachi 60
			chaos_the_coronation 70 160
			chaos_paparazzi 50
			chaos_evil_twin 80
			chaos_food_fight 70
			chaos_floor_is_lava 60 130
			chaos_red_light_green_light 50 120
			chaos_simon_says 60
			chaos_wheel_of_misfortune 50 140
			""";

	private static final String LOUDER = """
			chaos_judges 60
			chaos_pi_ata 50
			chaos_steve_the_ordinary_cow 60 200
			chaos_gerald_rises 80 160 300
			chaos_chicken_bomb 50 120
			chaos_boxing_match 70
			chaos_vote_gerald 60 160
			chaos_chicken_shop 60 200
			chaos_the_train 60 100 120
			chaos_shark 60 130
			chaos_the_cursor 50 120
			chaos_error_messages 60 140
			chaos_ground_wave 50
			chaos_action_movie 50 90
			chaos_tiny_in_a_big_world 60 140
			chaos_runaway_chest 60
			chaos_human_cannonball 60 110
			chaos_lawn_rocket 60 160
			chaos_the_lot 100 200 300
			build_luxury_toilet 40
			build_statue_of_gerald 40
			visitor_pizza 70
			gerald_bees_in_hats 40
			screen_adverts 60
			body_balloon 80
			gerald_chicken_hat 30
			animal_sheep_traffic_lights 50
			""";

	private static void stand(net.minecraft.server.level.ServerPlayer p, net.minecraft.world.phys.Vec3 at, float yaw, float pitch) {
		p.teleportTo((net.minecraft.server.level.ServerLevel) p.level(), at.x, at.y, at.z, java.util.Set.of(), yaw, pitch, true);
	}

	/** Plays them one at a time, at the speed people would see them, with pictures on the way. */
	private static void shots(ClientGameTestContext context, TestServerContext server, String usual) {
		String list = System.getenv("TEST_SHOTS") == null ? usual : System.getenv("TEST_SHOTS").replace(';', '\n');
		List<String> wrong = new java.util.ArrayList<>();
		server.runCommand("execute as @a at @s run spawnpoint @s ~ ~ ~");
		if (usual.contains("thing_tiny_front_door")) {
			// Some of these need a tree close by, and the world's own ones could be anywhere.
			server.runCommand("execute as @a at @s run fill ~5 ~ ~7 ~5 ~4 ~7 oak_log");
			server.runCommand("execute as @a at @s run fill ~4 ~5 ~6 ~6 ~5 ~8 oak_leaves[distance=1]");
		}
		var home = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().position());
		for (String line : list.strip().split("\\s*\n\\s*")) {
			String[] a = line.strip().split(" ");
			SomethingsOff.failures = 0;
			server.runOnServer(s -> {
				var p = s.getPlayerList().getPlayers().getFirst();
				stand(p, home, 0, 4);
				p.setHealth(20);
				Ctx.hurry = !a[0].startsWith("chaos");
			});
			if (server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().level().getEntities((net.minecraft.world.entity.Entity) null, new net.minecraft.world.phys.AABB(home, home).inflate(16), e -> e instanceof net.minecraft.world.entity.animal.Animal).size()) < 4) {
				server.runCommand("execute as @a at @s rotated 0 0 run summon sheep ^3 ^ ^9");
				server.runCommand("execute as @a at @s rotated 0 0 run summon cow ^-4 ^ ^8");
			}
			context.waitTicks(4);
			boolean ran = server.computeOnServer(s -> {
				Prank prank = Library.get(a[0]);
				check(prank != null, "No prank called " + a[0]);
				boolean ok = false;
				for (int i = 0; i < 5 && !ok; i++) {
					ok = Director.run(prank, s.getPlayerList().getPlayers().getFirst());
				}
				return ok;
			});
			int at = 0;
			for (int i = 1; i < a.length; i++) {
				int to = Integer.parseInt(a[i]);
				context.waitTicks(to - at);
				at = to;
				if (!a[0].startsWith("chaos")) {
					// It's wherever there was room, so go and stand in front of it.
					server.runOnServer(s -> {
						var p = s.getPlayerList().getPlayers().getFirst();
						Real.nearest(p, 24).ifPresent(it -> {
							var way = p.position().subtract(it).multiply(1, 0, 1).normalize();
							stand(p, new net.minecraft.world.phys.Vec3(it.x + way.x * 5, p.getY(), it.z + way.z * 5), (float) Math.toDegrees(Math.atan2(way.x, -way.z)), 12);
						});
					});
					context.waitTicks(4);
				}
				context.takeScreenshot(a[0] + "_" + a[i]);
				System.out.println("LOAD " + a[0] + " at " + a[i] + ": " + context.computeOnClient(mc -> mc.particleEngine.countParticles() + " particles, " + mc.level.getEntityCount() + " entities"));
			}
			check(context.computeOnClient(mc -> mc.player != null && mc.player.isAlive() && mc.getConnection() != null), "We died, or the game kicked us, during " + a[0]);
			if (!ran || SomethingsOff.failures > 0) {
				wrong.add(a[0] + (ran ? " had an error" : " couldn't run"));
			}
			server.runOnServer(s -> {
				Sched.cleanUp(null);
				Triggers.clear(null);
				TempMobs.removeAll();
				Real.tidy(s);
			});
			server.runCommand("kill @e[type=item]");
			context.waitTicks(3);
		}
		server.runOnServer(s -> Ctx.hurry = false);
		System.out.println("SHOTS WRONG " + wrong);
		check(wrong.isEmpty(), "Wrong: " + wrong);
	}

	/** The host's commands do what they say. */
	private static void commands(ClientGameTestContext context, TestServerContext server) {
		int start = server.computeOnServer(s -> Director.log().size());
		for (int level = 1; level <= 4; level++) {
			type(server, level + " me");
			context.waitTicks(8);
		}
		check(server.computeOnServer(s -> Director.log().size()) == start + 4, "The host's /1 to /4 should each do one prank");
		type(server, "0");
		type(server, "level 4");
		type(server, "auto");
		check(server.computeOnServer(s -> Settings.get().auto && Director.autoLevel(s.getPlayerList().getPlayers().getFirst()) == 1), "/auto should turn on at level 1");
		type(server, "auto off");
		type(server, "auto for 5");
		type(server, "theme farmyard");
		type(server, "roulette 2");
		type(server, "status");
		check(server.computeOnServer(s -> Settings.get().theme).equals("farmyard"), "/theme did nothing");
		type(server, "theme off");
		check(server.computeOnServer(s -> Settings.get().theme).isEmpty(), "/theme off did nothing");
		type(server, "never last");
		check(server.computeOnServer(s -> Settings.get().banned.size()) == 1, "/never last did nothing");
		type(server, "allow all");
		check(server.computeOnServer(s -> Settings.get().banned.isEmpty()), "/allow all did nothing");
		int before = server.computeOnServer(s -> Director.log().size());
		type(server, "gerald me");
		check(server.computeOnServer(s -> Director.log().size()) == before + 1, "/gerald did nothing");
		type(server, "tidy");
		check(server.computeOnServer(s -> Real.blocks() + Real.creatures()) == 0, "/tidy left something");
		type(server, "noticed me");
		type(server, "report");
		context.waitTicks(3);
		type(server, "panic");
		context.waitTicks(3);
		check(server.computeOnServer(s -> Sched.size()) == 0, "/panic left something running");
	}

	/** Every single one, a few at a time, in a real game that's drawing them. */
	private static void everything(ClientGameTestContext context, TestServerContext server, String half) {
		// Scenery doesn't matter here, and drawing it is what takes the time.
		context.runOnClient(mc -> mc.options.renderDistance().set(3));
		SomethingsOff.failures = 0;
		List<Prank> all = Library.all().stream().filter(p -> !p.id().equals("chaos_the_lot")).toList();
		// Two windows can take half each.
		all = half.isEmpty() ? all : half.equals("1") ? all.subList(0, all.size() / 2) : all.subList(all.size() / 2, all.size());
		List<Prank> todo = all;
		int ran = 0;
		for (int i = 0; i < all.size(); i += 3) {
			int from = i;
			ran += server.computeOnServer(s -> {
				int ok = 0;
				var p = s.getPlayerList().getPlayers().getFirst();
				p.setHealth(20);
				for (Prank prank : todo.subList(from, Math.min(from + 3, todo.size()))) {
					ok += Director.run(prank, p) ? 1 : 0;
				}
				return ok;
			});
			for (int k = 0; k < 4; k++) {
				context.waitTicks(10);
				server.runOnServer(s -> {
					for (var on : Triggers.On.values()) {
						Triggers.fire(s.getPlayerList().getPlayers().getFirst(), on);
					}
				});
			}
			check(context.computeOnClient(mc -> mc.player != null && mc.player.isAlive() && mc.getConnection() != null), "The game kicked us or we died near " + all.get(i).id());
			type(server, "0");
			type(server, "tidy");
			server.runCommand("kill @e[type=item]");
			// Everything that messes with time puts it right again.
			boolean normal = false;
			for (int wait = 0; wait < 20 && !normal; wait++) {
				normal = context.computeOnClient(mc -> mc.level.tickRateManager().runsNormally() && mc.level.tickRateManager().tickrate() == 20);
				context.waitTicks(1);
			}
			check(normal, "Time didn't go back to normal near " + all.get(i).id());
		}
		context.waitTicks(20);
		System.out.println("EVERYTHING " + ran + " of " + all.size() + " ran in a real game");
		check(SomethingsOff.failures == 0, SomethingsOff.failures + " pranks had errors");
		check(server.computeOnServer(s -> TempMobs.count()) == 0, "Mobs left behind");
		context.takeScreenshot("after_everything");
	}
}
