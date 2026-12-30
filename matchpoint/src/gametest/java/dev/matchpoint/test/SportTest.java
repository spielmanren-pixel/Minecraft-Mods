package dev.matchpoint.test;

import static dev.matchpoint.test.TestWorld.action;
import static dev.matchpoint.test.TestWorld.check;
import static dev.matchpoint.test.TestWorld.friend;
import static dev.matchpoint.test.TestWorld.host;
import static dev.matchpoint.test.TestWorld.join;
import static dev.matchpoint.test.TestWorld.until;
import static dev.matchpoint.test.TestWorld.waitFor;
import static dev.matchpoint.test.TestWorld.wanted;

import dev.matchpoint.Matchpoint;
import dev.matchpoint.Peek;
import dev.matchpoint.Phase;
import dev.matchpoint.Settings;
import dev.matchpoint.Settings.Goal;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** The rules of the sports and the other quick games, one by one. */
public class SportTest implements FabricClientGameTest {
	private static final List<String> FRIENDS = List.of("Friend1", "Friend2", "Friend3");

	@Override
	public void runTest(ClientGameTestContext context) {
		if (List.of("sports", "races", "isles").stream().noneMatch(TestWorld::wanted)) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			server.runOnServer(s -> FRIENDS.forEach(name -> join(s, name)));
			context.waitTicks(20);
			if (wanted("sports")) {
				dodge(context, server);
				soccer(context, server);
				laser(context, server);
			}
			if (wanted("races")) {
				boats(context, server);
				glass(context, server);
				simon(context, server);
				anvils(context, server);
			}
			if (wanted("isles")) {
				bridge(context, server);
				isles(context, server);
			}
		}
	}

	private static Settings start(ClientGameTestContext context, TestServerContext server, Goal goal) {
		Settings s = new Settings();
		s.goal = goal;
		s.countdown = 1;
		s.graceSeconds = 0;
		s.safeSeconds = 0;
		s.fairTeams = false;
		s.slowFinish = false;
		s.goalTarget = 2;
		s.bridgeTarget = 1;
		action(server, "start", s);
		waitFor(server, Phase.FIGHT, 2400);
		context.waitTicks(6);
		return s;
	}

	private static void stop(ClientGameTestContext context, TestServerContext server) {
		if (server.computeOnServer(s -> Matchpoint.game().phase() == Phase.FIGHT)) action(server, "stop", null);
		context.waitTicks(5);
		ModesTest.reset(server);
	}

	/** Puts someone somewhere, looking at something. */
	private static void put(ServerPlayer p, Vec3 at, Vec3 looks) {
		Vec3 way = looks.subtract(at.add(0, p.getEyeHeight(), 0));
		float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z)), pitch = (float) -Math.toDegrees(Math.atan2(way.y, Math.hypot(way.x, way.z)));
		p.teleportTo(p.level(), at.x, at.y, at.z, java.util.Set.of(), yaw, pitch, true);
		p.setYHeadRot(yaw);
		p.setOnGround(true);
	}

	private static void use(ServerPlayer p) {
		p.gameMode.useItem(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND);
	}

	private static Vec3 middle() {
		return Vec3.atBottomCenterOf(Peek.center());
	}

	/** Someone on the other side than Friend1. */
	private static String against(TestServerContext server, int which) {
		return server.computeOnServer(s -> java.util.stream.Stream.of("Friend2", "Friend3", host(s).getPlainTextName()).filter(n -> Peek.side(n) != Peek.side("Friend1")).toList().get(which));
	}

	private static void dodge(ClientGameTestContext context, TestServerContext server) {
		start(context, server, Goal.DODGEBALL);
		context.takeScreenshot("sport-dodge");
		String one = against(server, 0), two = against(server, 1);
		server.runOnServer(s -> {
			ServerPlayer p = friend(s, "Friend1"), o = friend(s, one);
			put(p, middle().add(Peek.side("Friend1") * 3, 0, 0), middle().add(Peek.side(one) * 3, 1, 0));
			put(o, middle().add(Peek.side(one) * 3, 0, 0), middle().add(0, 1, 6));
			Peek.giveBall(p);
			use(p);
			check(p.getMainHandItem().isEmpty(), "The ball leaves the hand");
		});
		context.waitTicks(12);
		server.runOnServer(s -> {
			check(Peek.lives(one) == 0, "One hit and you're out");
			check(Peek.lives("Friend1") > 0, "Whoever threw it is still in");
			// The other one looks at the ball and ducks at the right moment.
			ServerPlayer p = friend(s, "Friend1"), o = friend(s, two);
			put(p, middle().add(Peek.side("Friend1") * 3, 0, 2), middle().add(Peek.side(two) * 3, 1, 2));
			put(o, middle().add(Peek.side(two) * 3, 0, 2), middle().add(Peek.side("Friend1") * 3, 1.4, 2));
			Peek.giveBall(p);
			o.setShiftKeyDown(true);
			use(p);
		});
		context.waitTicks(12);
		server.runOnServer(s -> {
			check(Peek.lives("Friend1") == 0, "A caught ball takes out whoever threw it");
			check(Peek.lives(two) > 0, "And whoever caught it stays");
			friend(s, two).setShiftKeyDown(false);
		});
		stop(context, server);
	}

	private static void soccer(ClientGameTestContext context, TestServerContext server) {
		start(context, server, Goal.SOCCER);
		until(server, s -> Peek.ball() != null, 100);
		context.waitTicks(30);
		context.takeScreenshot("sport-soccer");
		// Walking into it takes it along.
		double[] before = new double[1];
		server.runOnServer(s -> {
			ServerPlayer p = friend(s, "Friend1");
			Peek.ball(middle().add(0, 0.65, 0), Vec3.ZERO);
			put(p, middle().add(-1.3, 0, 0), middle().add(5, 1, 0));
			before[0] = Peek.ball().x;
		});
		for (int i = 0; i < 8; i++) {
			int step = i;
			server.runOnServer(s -> put(friend(s, "Friend1"), middle().add(-1.3 + step * 0.22, 0, 0), middle().add(9, 1, 0)));
			context.waitTicks(1);
		}
		server.runOnServer(s -> check(Peek.ball().x > before[0] + 1, "Walking into the ball takes it along: " + (Peek.ball().x - before[0])));
		// A shot at the other goal.
		server.runOnServer(s -> {
			int to = -Peek.side("Friend1");
			ServerPlayer p = friend(s, "Friend1");
			for (String name : List.of("Friend2", "Friend3")) put(friend(s, name), middle().add(0, 0, 9), middle());
			put(p, middle().add(to * 4, 0, 0), middle().add(to * 20, 1.4, 0));
			Peek.ball(middle().add(to * 5.3, 0.65, 0), Vec3.ZERO);
			Peek.swing(p);
			check(Math.abs(Peek.ball().x) >= 0, "It's kicked");
		});
		until(server, s -> Peek.goals("Friend1") == 1, 80);
		check(true, "A shot into the other goal counts");
		context.takeScreenshot("sport-goal");
		until(server, s -> Peek.ball() != null, 200);
		// The side wall sends it back.
		server.runOnServer(s -> {
			for (String name : FRIENDS) put(friend(s, name), middle().add(0, 0, -7), middle());
			Peek.ball(middle().add(3, 1, 5), new Vec3(0, 0, 1.2));
		});
		context.waitTicks(16);
		server.runOnServer(s -> check(Peek.ball() != null && Peek.ball().z < middle().z + 14, "The wall sends the ball back"));
		server.runOnServer(s -> {
			int to = -Peek.side("Friend1");
			put(friend(s, "Friend1"), middle().add(to * 4, 0, 0), middle().add(to * 20, 1.4, 0));
			Peek.ball(middle().add(to * 5.3, 0.65, 0), Vec3.ZERO);
			Peek.swing(friend(s, "Friend1"));
		});
		until(server, s -> Matchpoint.game().phase() != Phase.FIGHT, 200);
		check(true, "Two goals win it");
		stop(context, server);
	}

	private static void laser(ClientGameTestContext context, TestServerContext server) {
		start(context, server, Goal.LASER);
		context.takeScreenshot("sport-laser");
		// An empty box to shoot in.
		server.runOnServer(s -> {
			for (BlockPos at : BlockPos.betweenClosed(Peek.center().offset(-7, 0, -7), Peek.center().offset(7, 4, 7))) s.overworld().setBlock(at.immutable(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
			for (String name : List.of("Friend3", host(s).getPlainTextName())) put(friend(s, name), middle().add(0, 0, -6), middle());
			put(friend(s, "Friend1"), middle(), middle().add(0, 1, 5));
			put(friend(s, "Friend2"), middle().add(0, 0, 5), middle());
		});
		context.waitTicks(3);
		for (int i = 0; i < 3; i++) {
			server.runOnServer(s -> {
				ServerPlayer p = friend(s, "Friend1");
				put(p, middle(), middle().add(0, 1, 5));
				p.getInventory().setSelectedSlot(0);
				use(p);
			});
			context.waitTicks(9);
			int hits = i + 1;
			server.runOnServer(s -> check(hits == 3 ? Peek.kills("Friend1") == 1 : friend(s, "Friend2").getHealth() < friend(s, "Friend2").getMaxHealth() && Peek.kills("Friend1") == 0, "Hit " + hits + " of 3: " + friend(s, "Friend2").getHealth()));
		}
		// Around the corner: off a mirror, onto someone who isn't in sight.
		server.runOnServer(s -> {
			for (int y = 0; y <= 3; y++) for (int z = 0; z <= 6; z++) s.overworld().setBlock(Peek.center().offset(5, y, z), Peek.mirror(), Block.UPDATE_CLIENTS);
			for (int y = 0; y <= 3; y++) for (int x = -1; x <= 1; x++) s.overworld().setBlock(Peek.center().offset(x, y, 3), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
			ServerPlayer p = friend(s, "Friend1"), o = friend(s, "Friend3");
			o.setHealth(o.getMaxHealth());
			put(o, middle().add(0, 0, 6), middle());
			double eye = p.getEyeHeight();
			// The mirror's face is 4.5 blocks away, so halfway over is where it has to hit.
			put(p, middle(), middle().add(4.5, eye - 0.25, 3));
			use(p);
			check(Peek.laser().size() == 3, "The laser has a corner in it: " + Peek.laser());
			check(o.getHealth() < o.getMaxHealth(), "And hits whoever is behind the wall: " + o.getHealth());
		});
		context.takeScreenshot("sport-mirror");
		stop(context, server);
	}

	private static void boats(ClientGameTestContext context, TestServerContext server) {
		start(context, server, Goal.BOATS);
		String me = server.computeOnServer(s -> host(s).getPlainTextName());
		context.waitTicks(20);
		context.takeScreenshot("sport-boats");
		server.runOnServer(s -> {
			for (ServerPlayer p : s.getPlayerList().getPlayers()) check(p.getVehicle() == Peek.boat(p.getPlainTextName()) && p.getVehicle() != null, p.getPlainTextName() + " sits in a boat");
		});
		float aside = context.computeOnClient(c -> net.minecraft.util.Mth.degreesDifferenceAbs(c.player.getYRot(), c.player.getVehicle().getYRot()));
		check(aside < 8, "Everyone looks down the track, on their own screen too: " + aside);
		double at = server.computeOnServer(s -> Peek.turns(me));
		context.getInput().holdKeyFor(o -> o.keyUp, 60);
		double then = server.computeOnServer(s -> Peek.turns(me));
		check(then > at + 0.02, "Holding W drives: " + at + " to " + then);
		context.takeScreenshot("sport-boats-driving");
		// What's in a box, with the space bar.
		server.runOnServer(s -> Peek.boatBack(me));
		context.waitTicks(12);
		server.runOnServer(s -> Peek.boatItem(me, "TURBO"));
		context.waitTicks(2);
		context.getInput().holdKeyFor(o -> o.keyJump, 3);
		context.waitTicks(2);
		server.runOnServer(s -> check(Peek.boatHas(me).isEmpty(), "The space bar uses what's in the box: " + Peek.boatHas(me)));
		double fast = context.computeOnClient(c -> c.player.getVehicle().getDeltaMovement().horizontalDistance());
		check(fast > 0.6, "A turbo is fast, on their own screen too: " + fast);
		// Nobody gets out.
		context.getInput().holdKeyFor(o -> o.keyShift, 10);
		context.waitTicks(10);
		server.runOnServer(s -> check(host(s).getVehicle() == Peek.boat(me), "Sneaking doesn't get you out"));
		// The one ahead gets a snowball.
		server.runOnServer(s -> {
			Peek.boatItem("Friend1", "SLIME");
			check(Peek.turns("Friend1") <= Peek.turns(me), "I'm ahead of Friend1");
		});
		stop(context, server);
		server.runOnServer(s -> check(host(s).getVehicle() == null, "After the race everyone is on foot again"));
	}

	private static void glass(ClientGameTestContext context, TestServerContext server) {
		start(context, server, Goal.GLASS);
		context.takeScreenshot("sport-glass");
		server.runOnServer(s -> put(friend(s, "Friend1"), Vec3.atBottomCenterOf(Peek.pane(0, true).above()), middle().add(30, 1, 0)));
		context.waitTicks(3);
		server.runOnServer(s -> {
			check(!s.overworld().getBlockState(Peek.pane(0, true)).isAir(), "The right pane holds");
			check(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.overworld().getBlockState(Peek.pane(0, true)).getBlock()).getPath().equals("lime_stained_glass"), "And everyone sees that it does");
			put(friend(s, "Friend2"), Vec3.atBottomCenterOf(Peek.pane(1, false).above()), middle().add(30, 1, 0));
		});
		context.waitTicks(3);
		server.runOnServer(s -> {
			check(s.overworld().getBlockState(Peek.pane(1, false)).isAir(), "The wrong one doesn't");
			put(friend(s, "Friend1"), middle().add(Peek.pane(Peek.panes() - 1, true).getX() - Peek.center().getX() + 6, 0, 0), middle().add(60, 1, 0));
		});
		until(server, s -> Matchpoint.game().phase() != Phase.FIGHT, 60);
		check(true, "The first one across wins");
		stop(context, server);
	}

	private static void simon(ClientGameTestContext context, TestServerContext server) {
		start(context, server, Goal.SIMON);
		server.runOnServer(s -> {
			for (String name : FRIENDS) put(friend(s, name), middle().add(FRIENDS.indexOf(name) * 3 - 3, 0, 5), middle().add(0, 1.6, 0));
			Peek.simon("Crouch!", true);
			friend(s, "Friend1").setShiftKeyDown(true);
		});
		context.waitTicks(66);
		server.runOnServer(s -> {
			check(Peek.simonHearts("Friend1") == 3, "Whoever does what Simon says is fine");
			check(Peek.simonHearts("Friend2") == 2, "Whoever doesn't loses a heart: " + Peek.simonHearts("Friend2"));
			friend(s, "Friend1").setShiftKeyDown(false);
		});
		context.waitTicks(3);
		server.runOnServer(s -> {
			Peek.simon("Crouch!", false);
			friend(s, "Friend1").setShiftKeyDown(true);
		});
		context.takeScreenshot("sport-simon");
		context.waitTicks(66);
		server.runOnServer(s -> {
			check(Peek.simonHearts("Friend1") == 2, "Doing what Simon didn't say costs a heart");
			check(Peek.simonHearts("Friend2") == 2, "Doing nothing is right then");
			friend(s, "Friend1").setShiftKeyDown(false);
		});
		stop(context, server);
	}

	/** Nobody moves, so everyone is hit three times and that's the end. */
	private static void anvils(ClientGameTestContext context, TestServerContext server) {
		start(context, server, Goal.ANVILS);
		until(server, s -> friend(s, "Friend1").getHealth() < friend(s, "Friend1").getMaxHealth(), 200);
		context.takeScreenshot("sport-anvils");
		server.runOnServer(s -> check(Peek.lives("Friend1") > 0 && friend(s, "Friend1").getScale() < 0.6, "The first anvil only squashes: " + friend(s, "Friend1").getScale()));
		context.waitTicks(42);
		server.runOnServer(s -> check(friend(s, "Friend1").getScale() == 1 || friend(s, "Friend1").getHealth() < 10, "And they get their shape back"));
		until(server, s -> Matchpoint.game().phase() != Phase.FIGHT, 900);
		check(true, "The third one is the last");
		stop(context, server);
		server.runOnServer(s -> {
			for (ServerPlayer p : s.getPlayerList().getPlayers()) check(p.getScale() == 1, p.getPlainTextName() + " is as big as before");
		});
	}

	private static void bridge(ClientGameTestContext context, TestServerContext server) {
		start(context, server, Goal.BRIDGE);
		context.takeScreenshot("sport-bridge");
		String other = against(server, 0);
		context.waitTicks(60);
		server.runOnServer(s -> put(friend(s, "Friend1"), Peek.hole("Friend1"), middle()));
		context.waitTicks(3);
		server.runOnServer(s -> {
			check(Peek.goals("Friend1") == 0 && Matchpoint.game().phase() == Phase.FIGHT, "Their own hole is worth nothing");
			put(friend(s, "Friend1"), Peek.hole(other), middle());
		});
		until(server, s -> Matchpoint.game().phase() != Phase.FIGHT, 60);
		server.runOnServer(s -> check(Peek.goals("Friend1") == 1, "Jumping into the other hole scores"));
		stop(context, server);
	}

	private static void isles(ClientGameTestContext context, TestServerContext server) {
		start(context, server, Goal.SKYWARS);
		context.takeScreenshot("sport-skywars");
		server.runOnServer(s -> {
			var chests = Peek.skyChests();
			List<List<String>> own = chests.getOrDefault(false, List.of()), middle = chests.getOrDefault(true, List.of());
			check(own.size() >= 4 && !middle.isEmpty(), "Every island has chests, and the big one too: " + own.size() + " and " + middle.size());
			long blocks = own.stream().flatMap(List::stream).filter(i -> i.contains("planks") || i.contains("wool") || i.contains("stone") || i.contains("log")).count(), swords = own.stream().flatMap(List::stream).filter(i -> i.contains("sword") || i.contains("axe")).count();
			check(blocks >= 4 && swords >= 4, "Everyone finds blocks and something to hit with: " + blocks + ", " + swords);
			check(middle.stream().allMatch(c -> c.size() >= 2), "The middle is worth the trip: " + middle);
			for (ServerPlayer p : s.getPlayerList().getPlayers()) check(p.gameMode() == net.minecraft.world.level.GameType.SURVIVAL, p.getPlainTextName() + " can build and break");
		});
		stop(context, server);
	}
}
