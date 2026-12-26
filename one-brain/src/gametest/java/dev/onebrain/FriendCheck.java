package dev.onebrain;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * The real thing: this window hosts with the mod, and a second, completely unmodified Minecraft joins and presses real keys.
 * Only runs from tools/friend-check.sh, which opens that second window.
 */
@SuppressWarnings("UnstableApiUsage")
public class FriendCheck implements FabricClientGameTest {
	private static final String SCREEN = System.getenv("FRIEND_DISPLAY");
	private static final String SCREEN_2 = System.getenv("FRIEND_2_DISPLAY");
	private static final boolean MOD = "1".equals(System.getenv("FRIEND_MOD"));
	private String screen = SCREEN;
	private final List<String> problems = new ArrayList<>();
	private ClientGameTestContext context;
	private TestServerContext server;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SCREEN == null) {
			return;
		}
		this.context = context;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			server = world.getServer();
			world.getConnection().waitForChunksRender();
			for (String c : List.of("gamerule spawn_mobs false", "gamerule advance_time false", "time set noon", "tp @a 0 100 0 0 0", "fill -20 99 -20 20 99 20 stone", "fill -20 100 -20 20 110 20 air")) {
				server.runCommand(c);
			}
			server.runOnServer(s -> {
				s.setUsesAuthentication(false);
				s.publishServer(MinecraftServer.MultiplayerScope.LAN, false, Integer.parseInt(System.getenv("HOST_PORT")));
				s.getPlayerList().getPlayers().getFirst().setGameMode(GameType.SURVIVAL);
			});
			System.out.println("[check] waiting for the friend");
			until("everyone joins", 2400, s -> s.getPlayerList().getPlayers().size() == (SCREEN_2 == null ? 2 : 3) && s.getPlayerList().getPlayers().stream().allMatch(p -> p.connection.hasClientLoaded()));
			expect("the friend " + (MOD ? "has" : "doesn't have") + " the mod", s -> Net.has(friend(s), Net.State.TYPE) == MOD);
			context.waitTicks(40);
			server.runOnServer(s -> {
				friend(s).getInventory().add(Items.DIAMOND.getDefaultInstance());
				friend(s).teleportTo(5.5, 100, 5.5);
			});
			context.waitTicks(10);
			// Started the way a person would.
			context.getInput().pressKey(new net.minecraft.client.KeyMapping("test", com.mojang.blaze3d.platform.InputConstants.KEY_B, net.minecraft.client.KeyMapping.Category.MISC));
			context.waitTicks(10);
			context.clickScreenButton("Reset");
			context.waitTicks(10);
			context.clickScreenButton("2 players");
			context.waitTicks(10);
			context.takeScreenshot("before-start");
			context.clickScreenButton("Start");
			until("the Start button starts it", 40, s -> Game.current() != null && Game.current().players().size() == 2);
			server.runOnServer(s -> {
				Settings settings = new Settings();
				settings.switchSeconds = Settings.NEVER;
				Game.current().settings(settings);
			});
			if ("1".equals(System.getenv("SMOOTH"))) {
				smooth();
				chaos();
			} else if (SCREEN_2 == null) {
				friendIsBrain();
				chestsAndFights();
				friendIsBody();
				ending();
			} else {
				server.runOnServer(s -> Game.current().stop(null));
				trio();
			}
		}
		System.out.println("[check] " + (problems.isEmpty() ? "ALL GOOD" : "PROBLEMS: " + problems));
		if (!problems.isEmpty()) {
			throw new AssertionError(problems.toString());
		}
	}

	private static ServerPlayer host(MinecraftServer s) {
		return s.getPlayerList().getPlayers().stream().filter(p -> s.isSingleplayerOwner(p.nameAndId())).findFirst().orElseThrow();
	}

	private static ServerPlayer friend(MinecraftServer s) {
		return s.getPlayerList().getPlayers().stream().filter(p -> p.getPlainTextName().equals("Friend")).findFirst().orElseThrow();
	}

	private void number(String what, String value) {
		System.out.println("[check] measured: " + what + ": " + value);
	}

	/** Changes between neighbours. */
	private static double[] steps(double[] values) {
		double[] out = new double[values.length - 1];
		for (int i = 0; i < out.length; i++) {
			out[i] = values[i + 1] - values[i];
			if (Math.abs(out[i]) > 180) {
				out[i] = net.minecraft.util.Mth.wrapDegrees(out[i]);
			}
		}
		return out;
	}

	private double[] sample(int ticks, Function<MinecraftServer, Double> value, Runnable each) {
		double[] out = new double[ticks];
		for (int i = 0; i < ticks; i++) {
			each.run();
			context.waitTick();
			out[i] = server.computeOnServer(value::apply);
		}
		return out;
	}

	private static String about(double[] v) {
		var s = java.util.Arrays.stream(v).summaryStatistics();
		return String.format("lowest %.2f, average %.2f, highest %.2f", s.getMin(), s.getAverage(), s.getMax());
	}

	private void smooth() {
		number("friend's ping", server.computeOnServer(s -> friend(s).connection.latency()) + " ms");
		server.runOnServer(s -> {
			Game.current().deal(1, 0);
			host(s).teleportTo(s.overworld(), 0.5, 100, -18.5, java.util.Set.of(), 0, 0, true);
		});
		context.waitTicks(40);
		// Walking.
		press("keydown", "w");
		context.waitTicks(20);
		double[] bodyAt = new double[100];
		int[] n = {0};
		double[] walk = steps(sample(100, s -> {
			bodyAt[n[0]++] = host(s).getZ();
			return friend(s).getVehicle().getZ();
		}, () -> { }));
		press("keyup", "w");
		double[] raw = steps(bodyAt);
		number("body's reports, blocks per tick", about(raw) + ", uneven " + java.util.Arrays.stream(raw).filter(d -> d < 0.18 || d > 0.25).count() + " of " + raw.length);
		number("friend's camera, blocks per tick", about(walk) + ", uneven " + java.util.Arrays.stream(walk).filter(d -> d < 0.18 || d > 0.25).count() + " of " + walk.length);
		// A normal step is 0.216. Half a step out now and then can't be avoided without adding delay. A freeze or a double step can.
		expect("the friend's camera never freezes or jumps", s -> java.util.Arrays.stream(walk).allMatch(d -> d > 0.1 && d < 0.33));
		long[] took = new long[6];
		for (int i = 0; i < took.length; i++) {
			context.waitTicks(40);
			double still = server.computeOnServer(s -> host(s).getZ());
			long start = System.nanoTime();
			press("keydown", i % 2 == 0 ? "s" : "w");
			while (System.nanoTime() - start < 2_000_000_000L && Math.abs(server.computeOnServer(s -> host(s).getZ()) - still) < 0.001) {
				context.waitTick();
			}
			took[i] = (System.nanoTime() - start) / 1_000_000;
			press("keyup", i % 2 == 0 ? "s" : "w");
		}
		number("milliseconds from a friend's key to the body moving", java.util.Arrays.toString(took));
		long before = System.nanoTime();
		context.waitTicks(40);
		number("milliseconds per tick", String.valueOf((System.nanoTime() - before) / 40_000_000));
		// The host turns, the friend watches.
		context.waitTicks(20);
		double[] seen = steps(sample(60, s -> (double) friend(s).getYRot(), () -> context.getInput().moveCursor(30, 0)));
		double[] settled = java.util.Arrays.copyOfRange(seen, 15, seen.length);
		number("friend's view turning, degrees per tick", about(settled));
		expect("the friend's view never jerks back", s -> java.util.Arrays.stream(settled).allMatch(d -> d > -0.5));
		context.waitTicks(20);
		expect("both end up looking the same way", s -> Math.abs(net.minecraft.util.Mth.wrapDegrees(friend(s).getYRot() - host(s).getYRot())) < 1);
		// The friend turns, the body follows.
		server.runOnServer(s -> Game.current().deal(0, 1));
		context.waitTicks(30);
		press("mousemove_relative", "5", "0");
		double[] body = steps(sample(40, s -> (double) host(s).getYRot(), () -> press("mousemove_relative", "20", "0")));
		double[] turning = java.util.Arrays.copyOfRange(body, 12, body.length);
		number("body turning, degrees per tick", about(turning));
		expect("the body's head never jerks back", s -> java.util.Arrays.stream(turning).allMatch(d -> d > -0.5));
		// Mining a whole stack of blocks without letting go.
		server.runCommand("fill -2 95 -2 2 99 2 dirt");
		server.runOnServer(s -> host(s).teleportTo(s.overworld(), 0.5, 100, 0.5, java.util.Set.of(), 0, 0, true));
		press("mousemove_relative", "0", "3000");
		context.waitTicks(20);
		press("mousedown", "1");
		until("four blocks mined in one hold", 160, s -> s.overworld().getBlockState(new BlockPos(0, 96, 0)).isAir());
		press("mouseup", "1");
		context.waitTicks(20);
		double tick = server.computeOnServer(s -> s.getAverageTickTimeNanos() / 1.0E6);
		number("server work per tick", String.format("%.1f ms of 50", tick));
		expect("the world keeps full speed", s -> tick < 40);
	}

	/** Every extra on, quick swaps, and keys mashed the whole time. */
	private void chaos() {
		server.runCommand("fill -20 95 -20 20 99 20 stone");
		server.runCommand("fill -20 100 -20 20 103 20 glass outline");
		server.runCommand("clear @a");
		server.runCommand("effect give @a[limit=2] resistance infinite 4 true");
		java.util.concurrent.atomic.AtomicInteger rounds = new java.util.concurrent.atomic.AtomicInteger();
		server.runOnServer(s -> {
			host(s).teleportTo(s.overworld(), 0.5, 100, 0.5, java.util.Set.of(), 0, 0, true);
			host(s).getInventory().setItem(8, Items.GOLD_INGOT.getDefaultInstance().copyWithCount(5));
			Settings all = new Settings();
			all.extras.addAll(List.of(Extra.values()));
			all.often = Settings.Often.CONSTANT;
			all.switchSeconds = 30;
			all.randomTiming = true;
			Game.current().settings(all);
		});
		String[] keys = {"w", "space", "a", "e", "Escape", "d", "3", "s", "q", "5"};
		for (int i = 0; i < 40; i++) {
			String key = keys[i % keys.length];
			press("keydown", key);
			press("click", i % 2 == 0 ? "1" : "3");
			context.waitTicks(8);
			press("keyup", key);
			if (i % 13 == 12) {
				server.runOnServer(s -> Game.current().swap("Everyone swap!"));
				rounds.incrementAndGet();
			}
		}
		expect("the game is still going after " + rounds + " swaps", s -> Game.current() != null && !Game.current().frozen());
		expect("the friend is still aboard", s -> friend(s).getVehicle() instanceof Seat && friend(s).getEyePosition().distanceTo(host(s).getEyePosition()) < 1.5);
		shot("chaos");
		context.takeScreenshot("chaos");
		server.runOnServer(s -> Game.current().stop("Done"));
		context.waitTicks(20);
		expect("the friend still has exactly their diamond", s -> friend(s).getInventory().getItem(0).is(Items.DIAMOND) && friend(s).getInventory().countItem(Items.GOLD_INGOT) == 0);
		number("friend's things afterwards", server.computeOnServer(s -> friend(s).getInventory().getItem(0).toString()));
		expect("nobody is left behind or resized", s -> !friend(s).isPassenger() && host(s).getScale() == 1);
	}

	private static ServerPlayer second(MinecraftServer s) {
		return s.getPlayerList().getPlayers().stream().filter(p -> p.getPlainTextName().equals("Friend2")).findFirst().orElseThrow();
	}

	private void hostChats() {
		context.setScreen(() -> new net.minecraft.client.gui.screens.PauseScreen(true));
		context.waitTicks(5);
	}

	/** Three real games at once: the host walks, one friend looks, and the other places blocks. */
	private void trio() {
		server.runOnServer(s -> {
			Settings settings = new Settings();
			settings.switchSeconds = Settings.NEVER;
			String wrong = Game.start(host(s), List.of(friend(s), second(s)), settings);
			if (wrong != null) {
				throw new AssertionError(wrong);
			}
			Game.current().deal(0, 1, 2);
			host(s).teleportTo(s.overworld(), 0.5, 100, -10.5, java.util.Set.of(), 0, 0, true);
			host(s).getInventory().setItem(2, Items.COBBLESTONE.getDefaultInstance().copyWithCount(10));
		});
		context.waitTicks(30);
		expect("both friends ride", s -> friend(s).getVehicle() instanceof Seat && second(s).getVehicle() instanceof Seat);
		context.getInput().holdKey(o -> o.keyUp);
		press("mousemove_relative", "5", "0");
		context.waitTicks(5);
		press("mousemove_relative", "0", "250");
		screen = SCREEN_2;
		press("key", "3");
		context.waitTicks(20);
		context.getInput().releaseKey(o -> o.keyUp);
		context.waitTicks(10);
		expect("the host walks", s -> host(s).getZ() > -8);
		expect("one friend looks down", s -> host(s).getXRot() > 20);
		expect("the other picks a slot", s -> host(s).getInventory().getSelectedSlot() == 2);
		press("click", "3");
		until("and places a block", 40, s -> host(s).getInventory().getItem(2).getCount() == 9);
		expect("the second friend sees where the first looks", s -> Math.abs(second(s).getXRot() - host(s).getXRot()) < 1);
		context.waitTicks(10);
		shot("trio-hands");
		screen = SCREEN;
		shot("trio-head");
		context.takeScreenshot("trio-host");
		server.runOnServer(s -> {
			Settings quick = new Settings();
			quick.switchSeconds = 30;
			quick.countdown = 5;
			Game.current().settings(quick);
			Game.current().swap(null);
		});
		java.util.UUID walker = server.computeOnServer(s -> Game.current().owner(Part.WALK));
		context.waitTicks(27 * 20);
		shot("countdown");
		until("roles switch on time", 5 * 20, s -> !Game.current().owner(Part.WALK).equals(walker));
		server.runOnServer(s -> friend(s).connection.disconnect(net.minecraft.network.chat.Component.literal("bye")));
		until("a friend leaving pauses the body", 40, s -> Game.current().frozen());
		context.waitTicks(20);
		context.takeScreenshot("someone-left");
		server.runOnServer(s -> Game.current().stop("Done"));
		context.waitTicks(10);
		expect("the one who stayed is back to normal", s -> !second(s).isPassenger() && second(s).getInventory().isEmpty());
	}

	/** The host has the hands and the friend has the rest. */
	private void chestsAndFights() {
		server.runCommand("setblock 0 100 2 chest");
		server.runOnServer(s -> host(s).teleportTo(s.overworld(), 0.5, 100, 0.5, java.util.Set.of(), 0, 45, true));
		// The friend has the head, so only their mouse can aim: straight down, then up and across to the chest.
		press("mousemove_relative", "0", "3000");
		context.waitTicks(5);
		press("mousemove_relative", "--", "-305", "-367");
		context.waitTicks(20);
		expect("the friend aims at the chest", s -> host(s).pick(4, 1, false) instanceof net.minecraft.world.phys.BlockHitResult hit && hit.getBlockPos().equals(new BlockPos(0, 100, 2)));
		context.getInput().pressKey(o -> o.keyUse);
		until("a chest the host opens shows up for the friend", 40, s -> friend(s).containerMenu instanceof net.minecraft.world.inventory.ChestMenu);
		context.waitTicks(10);
		shot("friend-chest");
		press("key", "Escape");
		until("the friend closes it", 40, s -> friend(s).containerMenu == friend(s).inventoryMenu);
		server.runCommand("setblock 0 100 2 air");
		server.runCommand("summon pig 0.5 100 2.3 {NoAI:1b}");
		server.runOnServer(s -> host(s).teleportTo(s.overworld(), 0.5, 100, 0.5, java.util.Set.of(), 0, 35, true));
		context.waitTicks(20);
		press("click", "1");
		until("the friend hits a pig", 40, s -> s.overworld().getEntitiesOfClass(net.minecraft.world.entity.animal.pig.Pig.class, host(s).getBoundingBox().inflate(5)).stream().anyMatch(p -> p.getHealth() < p.getMaxHealth()));
		server.runCommand("kill @e[type=pig]");
		hostChats();
		server.runCommand("setblock 0 99 0 dirt");
		press("mousemove_relative", "5", "0");
		context.waitTicks(5);
		press("mousemove_relative", "0", "3000");
		context.waitTicks(10);
		press("mousedown", "1");
		until("the friend digs while the host is in a menu", 100, s -> s.overworld().getBlockState(new BlockPos(0, 99, 0)).isAir());
		press("mouseup", "1");
		context.setScreen(() -> null);
		if (MOD) {
			press("key", "b");
			context.waitTicks(20);
			shot("friend-menu");
			press("key", "Escape");
			context.waitTicks(5);
		}
		server.runCommand("fill -2 99 -2 2 99 2 dirt");
		server.runCommand("clear @a");
		server.runCommand("kill @e[type=item]");
	}

	/** The friend looks, mines, fights and has the inventory. */
	private void friendIsBrain() {
		server.runOnServer(s -> Game.current().deal(0, 1));
		context.waitTicks(30);
		expect("the friend is on the seat", s -> friend(s).getVehicle() instanceof Seat);
		expect("the friend's eyes are the body's eyes", s -> friend(s).getEyePosition().distanceTo(host(s).getEyePosition()) < 0.1);
		expect("the inventory is shared", s -> friend(s).getInventory().getItem(0).isEmpty());
		// Minecraft ignores the first movement in a new window.
		press("mousemove_relative", "5", "0");
		context.waitTicks(5);
		float yaw = server.computeOnServer(s -> host(s).getYRot());
		press("mousemove_relative", "300", "0");
		context.waitTicks(20);
		float turned = server.computeOnServer(s -> host(s).getYRot());
		expect("the friend turns the body's head (" + yaw + " to " + turned + ")", s -> Math.abs(turned - yaw) > 5);
		// Straight down, onto dirt.
		server.runCommand("fill -2 99 -2 2 99 2 dirt");
		server.runCommand("fill -2 98 -2 2 98 2 stone");
		press("mousemove_relative", "0", "3000");
		context.waitTicks(20);
		expect("looking down", s -> host(s).getXRot() > 80);
		press("mousedown", "1");
		until("the friend digs a block", 100, s -> s.overworld().getBlockState(new BlockPos(0, 99, 0)).isAir());
		press("mouseup", "1");
		context.waitTicks(30);
		expect("letting go stops the digging", s -> !s.overworld().getBlockState(new BlockPos(0, 98, 0)).isAir());
		server.runCommand("setblock 0 99 0 dirt");
		server.runCommand("clear @a");
		server.runCommand("tp @a[limit=1] 0.5 100 0.5");
		server.runOnServer(s -> {
			host(s).getInventory().setItem(0, Items.OAK_LOG.getDefaultInstance());
			host(s).teleportTo(0.5, 100, 0.5);
		});
		context.waitTicks(10);
		press("key", "e");
		context.waitTicks(20);
		shot("brain-inventory");
		press("key", "Escape");
		context.waitTicks(10);
		press("key", "q");
		context.waitTicks(10);
		expect("the friend can throw things away", s -> host(s).getInventory().getItem(0).isEmpty());
		press("mousemove_relative", "--", "0", "-900");
		// The friend's game keeps walking keys to itself here, since the host has the legs.
		double z = server.computeOnServer(s -> host(s).getZ());
		press("keydown", "w");
		context.waitTicks(20);
		press("keyup", "w");
		expect("someone else's keys do nothing", s -> Math.abs(host(s).getZ() - z) < 0.01);
		server.runCommand("clear @a");
		server.runCommand("kill @e[type=item]");
	}

	/** The friend walks, jumps, picks a slot, places and eats. */
	private void friendIsBody() {
		server.runOnServer(s -> {
			Game.current().deal(1, 0);
			host(s).teleportTo(s.overworld(), 0.5, 100, 0.5, java.util.Set.of(), 0, 30, true);
		});
		context.waitTicks(30);
		double z = server.computeOnServer(s -> host(s).getZ());
		press("keydown", "w");
		context.waitTicks(20);
		press("keyup", "w");
		context.waitTicks(10);
		double after = server.computeOnServer(s -> host(s).getZ());
		expect("the friend walks the body (" + z + " to " + after + ")", s -> after - z > 1.5);
		hostChats();
		press("keydown", "w");
		context.waitTicks(15);
		press("keyup", "w");
		expect("the friend walks while the host is in a menu", s -> host(s).getZ() - after > 1);
		context.setScreen(() -> null);
		press("keydown", "space");
		until("the friend jumps", 40, s -> host(s).getY() > 100.5);
		press("keyup", "space");
		press("keydown", "shift");
		until("the friend sneaks", 40, s -> host(s).isShiftKeyDown() && host(s).isCrouching());
		expect("sneaking doesn't throw the friend out", s -> friend(s).getVehicle() instanceof Seat);
		press("keyup", "shift");
		context.waitTicks(10);
		server.runOnServer(s -> {
			host(s).getInventory().setItem(3, Items.COBBLESTONE.getDefaultInstance().copyWithCount(10));
			host(s).getInventory().setItem(4, Items.BREAD.getDefaultInstance().copyWithCount(5));
			host(s).getFoodData().setFoodLevel(10);
		});
		press("key", "4");
		until("the friend picks a slot", 40, s -> host(s).getInventory().getSelectedSlot() == 3);
		press("click", "3");
		until("the friend places a block", 40, s -> host(s).getInventory().getItem(3).getCount() == 9);
		context.waitTicks(20);
		shot("body-placed");
		context.takeScreenshot("host-placed");
		expect("only one block", s -> host(s).getInventory().getItem(3).getCount() == 9);
		press("key", "5");
		context.waitTicks(10);
		press("mousedown", "3");
		until("the friend eats", 80, s -> host(s).getFoodData().getFoodLevel() > 10);
		press("mouseup", "3");
		expect("the friend sees the same food", s -> friend(s).getFoodData().getFoodLevel() == host(s).getFoodData().getFoodLevel());
		// The host turns the head. The friend's view has to come along.
		context.getInput().moveCursor(200, 0);
		context.waitTicks(20);
		float yaw = server.computeOnServer(s -> host(s).getYRot());
		expect("the friend's view follows the host's head", s -> Math.abs(net.minecraft.util.Mth.wrapDegrees(friend(s).getYRot() - yaw)) < 1);
	}

	private void ending() {
		server.runOnServer(s -> Game.current().stop("Done"));
		context.waitTicks(20);
		expect("the friend gets their diamond back", s -> friend(s).getInventory().getItem(0).is(Items.DIAMOND));
		expect("the friend is back where they were", s -> friend(s).position().distanceTo(new net.minecraft.world.phys.Vec3(5.5, 100, 5.5)) < 0.5);
		expect("the friend is on their feet", s -> !friend(s).isPassenger());
		context.waitTicks(20);
		shot("after");
	}

	private void press(String... keys) {
		run(java.util.stream.Stream.concat(java.util.stream.Stream.of("xdotool"), java.util.Arrays.stream(keys)).toArray(String[]::new));
	}

	private void shot(String name) {
		run("import", "-window", "root", System.getenv("SHOTS") + "/" + name + ".png");
	}

	private void run(String... command) {
		try {
			ProcessBuilder builder = new ProcessBuilder(command).redirectErrorStream(true);
			builder.environment().put("DISPLAY", screen);
			builder.start().waitFor();
		} catch (Exception e) {
			throw new AssertionError(e);
		}
	}

	private void wrong(String what) {
		System.out.println("[check] WRONG: " + what);
		problems.add(what);
		shot("wrong-" + problems.size());
		context.takeScreenshot("wrong-" + problems.size());
		server.runOnServer(s -> System.out.println("[check] body " + host(s).position() + " looking " + host(s).getYRot() + " " + host(s).getXRot() + ", friend pressing " + friend(s).getLastClientInput()));
	}

	private void expect(String what, Function<MinecraftServer, Boolean> check) {
		boolean ok = server.computeOnServer(check::apply);
		if (ok) {
			System.out.println("[check] ok: " + what);
		} else {
			wrong(what);
		}
	}

	private void until(String what, int ticks, Function<MinecraftServer, Boolean> check) {
		for (int i = 0; i < ticks; i++) {
			if (server.computeOnServer(check::apply)) {
				System.out.println("[check] ok: " + what + " (" + i + " ticks)");
				return;
			}
			context.waitTick();
		}
		wrong(what);
	}
}
