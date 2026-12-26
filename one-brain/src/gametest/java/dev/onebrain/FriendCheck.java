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
				s.publishServer(MinecraftServer.MultiplayerScope.LAN, false, 25599);
				s.getPlayerList().getPlayers().getFirst().setGameMode(GameType.SURVIVAL);
			});
			System.out.println("[check] waiting for the friend");
			until("the friend joins", 1800, s -> s.getPlayerList().getPlayers().size() == 2 && friend(s).connection.hasClientLoaded());
			context.waitTicks(40);
			server.runOnServer(s -> {
				friend(s).getInventory().add(Items.DIAMOND.getDefaultInstance());
				friend(s).teleportTo(5.5, 100, 5.5);
			});
			context.waitTicks(10);
			server.runOnServer(s -> {
				Settings settings = new Settings();
				settings.players = 2;
				settings.switchSeconds = Settings.NEVER;
				String wrong = Game.start(host(s), List.of(friend(s)), settings);
				if (wrong != null) {
					throw new AssertionError(wrong);
				}
			});
			friendIsBrain();
			friendIsBody();
			ending();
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
		return s.getPlayerList().getPlayers().stream().filter(p -> !s.isSingleplayerOwner(p.nameAndId())).findFirst().orElseThrow();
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
		press("mousemove_relative", "0", "-900");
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

	private static void run(String... command) {
		try {
			ProcessBuilder builder = new ProcessBuilder(command).redirectErrorStream(true);
			builder.environment().put("DISPLAY", SCREEN);
			builder.start().waitFor();
		} catch (Exception e) {
			throw new AssertionError(e);
		}
	}

	private void expect(String what, Function<MinecraftServer, Boolean> check) {
		boolean ok = server.computeOnServer(check::apply);
		System.out.println("[check] " + (ok ? "ok: " : "WRONG: ") + what);
		if (!ok) {
			problems.add(what);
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
		System.out.println("[check] WRONG: " + what);
		problems.add(what);
	}
}
