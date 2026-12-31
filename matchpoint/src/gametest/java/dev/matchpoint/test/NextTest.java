package dev.matchpoint.test;

import static dev.matchpoint.test.TestWorld.*;

import dev.matchpoint.Matchpoint;
import dev.matchpoint.Peek;
import dev.matchpoint.Phase;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

/**
 * The owner goes through everything there is with the item called Next. Each thing has to begin, and has to run for a
 * while without a mistake, so this looks at every game, map and twist in one go.
 */
public class NextTest implements FabricClientGameTest {
	/** Which parts are on which computer. */
	private static final Map<String, List<String>> PARTS = Map.of("nextgames", List.of("GAMES"), "nextmaps", List.of("LOBBY", "MAPS", "BEDS"), "nexttwists", List.of("TWISTS"), "nextrest", List.of("REST"));

	@Override
	public void runTest(ClientGameTestContext context) {
		List<String> parts = PARTS.keySet().stream().filter(TestWorld::wanted).sorted().toList();
		if (parts.isEmpty()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			dev.matchpoint.Flyover.off = false;
			server.runOnServer(s -> {
				join(s, "Friend1");
				host(s).getInventory().setItem(3, new ItemStack(Items.DIAMOND_PICKAXE));
				host(s).setGameMode(GameType.SURVIVAL);
			});
			BlockPos was = server.computeOnServer(s -> host(s).blockPosition());
			for (String part : parts) for (String of : PARTS.get(part)) walk(context, server, of);
			power(server, "walkoff", "");
			context.waitTicks(5);
			server.runOnServer(s -> check(Peek.walk().isEmpty() && item(host(s)) < 0, "Then the item is gone"));
			if (server.computeOnServer(s -> Matchpoint.game().phase()) != Phase.LOBBY) {
				server.runOnServer(s -> Matchpoint.game().ownerCommand(host(s), "stop", ""));
				waitFor(server, Phase.LOBBY, 2400);
			}
			server.runOnServer(s -> check(Peek.mended() == 0, "Nothing of the lobby went missing: " + Peek.mended()));
			action(server, "lobby", null);
			waitFor(server, Phase.IDLE, 2400);
			server.runOnServer(s -> {
				check(host(s).getInventory().getItem(3).is(Items.DIAMOND_PICKAXE) && item(host(s)) < 0, "Everyone has their own things again");
				check(host(s).gameMode() == GameType.SURVIVAL && host(s).blockPosition().closerThan(was, 4), "Where they were");
			});
		} finally {
			dev.matchpoint.Flyover.off = true;
		}
	}

	private static void power(TestServerContext server, String what, String text) {
		server.runOnServer(s -> Matchpoint.game().onAction(host(s), "owner", "{\"do\":\"" + what + "\",\"text\":\"" + text + "\"}"));
	}

	/** Where they have the item, or -1. */
	private static int item(ServerPlayer p) {
		for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (Peek.isNext(p.getInventory().getItem(i))) return i;
		return -1;
	}

	/** From the first thing of a part to the first one of the next. */
	private static void walk(ClientGameTestContext context, TestServerContext server, String part) {
		power(server, "walk", part);
		Set<String> had = new HashSet<>();
		String first = null;
		while (true) {
			String now = server.computeOnServer(s -> Peek.walk()), wants = server.computeOnServer(s -> Peek.walkWants());
			String kind = wants.isEmpty() ? "" : wants.substring(0, wants.indexOf(' '));
			if (first == null) first = kind;
			// The next part, or all of it is over.
			if (now.isEmpty() || !of(part, wants, had.size())) break;
			int from = server.computeOnServer(MinecraftServer::getTickCount);
			until(server, s -> !Peek.walks(), 2400);
			server.runOnServer(s -> check(now.equals(Peek.walk()), now + " is on"));
			if (kind.equals("round")) round(context, server, now, wants);
			else if (kind.equals("replay")) {
				until(server, s -> Matchpoint.game().replaying(), 100);
				context.waitTicks(40);
				server.runOnServer(s -> check(Peek.stopReplay(), "The last round can be watched again"));
			} else if (kind.equals("visit")) until(server, s -> wants.equals("visit " + Peek.visiting()) && Peek.doing(host(s)).equals("Visit"), 2400);
			int took = server.computeOnServer(s -> s.getTickCount() - from);
			Matchpoint.LOGGER.info("NEXT {} took {} ticks: {}", now, took, wants);
			context.waitTicks(kind.equals("spot") ? 6 : 12);
			check(had.add(now), "Every one comes once: " + now);
			on(context, server, now);
		}
		check(!had.isEmpty(), part + " has something to it: " + had.size());
	}

	private static boolean of(String part, String wants, int had) {
		return switch (part) {
			case "LOBBY" -> wants.startsWith("spot");
			case "MAPS" -> wants.startsWith("visit") && !wants.contains("BED_");
			case "BEDS" -> wants.startsWith("visit") && wants.contains("BED_");
			// As many as there are.
			case "GAMES" -> had < dev.matchpoint.Settings.Goal.values().length - 1;
			case "TWISTS" -> had < dev.matchpoint.Twist.values().length;
			default -> true;
		};
	}

	/** It begins as what it should be, and then everyone plays for a few seconds. */
	private static void round(ClientGameTestContext context, TestServerContext server, String now, String wants) {
		boolean gathers = now.startsWith("Gathering") || now.startsWith("Loadouts");
		boolean votes = now.startsWith("Map vote"), picks = now.startsWith("Heroes") || now.startsWith("Cards");
		if (gathers || votes) {
			until(server, s -> Matchpoint.game().phase() == Phase.GATHER, 2400);
			context.waitTicks(20);
			return;
		}
		until(server, s -> Matchpoint.game().phase() == Phase.FIGHT, 3600);
		server.runOnServer(s -> check(wants.startsWith("round " + Peek.settings().goal + " "), now + " is that game: " + Peek.settings().goal));
		int from = server.computeOnServer(MinecraftServer::getTickCount);
		until(server, s -> s.getTickCount() > from + 60 || Matchpoint.game().phase() != Phase.FIGHT, 400);
		server.runOnServer(s -> {
			String above = Peek.above(host(s));
			check(above.isEmpty() || Matchpoint.game().phase() != Phase.FIGHT || above.matches("(Respawn in|They're hiding\\.|Right-click a block|Waiting for|Your knife comes in) .*"), now + ": nothing is always there above the hotbar: " + above);
		});
		server.runOnServer(s -> {
			ServerPlayer friend = friend(s, "Friend1");
			if (Matchpoint.game().phase() == Phase.FIGHT && !friend.isSpectator() && !friend.isDeadOrDying()) friend.hurtServer(friend.level(), friend.damageSources().genericKill(), 10_000);
		});
		until(server, s -> {
			TestWorld.respawn(s);
			return s.getTickCount() > from + 200 || Matchpoint.game().phase() != Phase.FIGHT;
		}, 800);
		server.runOnServer(s -> check(picks || host(s).isSpectator() || host(s).isDeadOrDying() || Matchpoint.game().phase() != Phase.FIGHT || item(host(s)) >= 0, now + ": they have the item: " + host(s).getInventory()));
		if (now.contains(" of ") && now.hashCode() % 6 == 0) context.takeScreenshot("next-" + now.replaceAll("[^A-Za-z0-9]+", "-").toLowerCase());
	}

	/** On to the next one with the item, and with the command when they can't hold anything. */
	private static void on(ClientGameTestContext context, TestServerContext server, String now) {
		context.waitTicks(8);
		server.runOnServer(s -> {
			ServerPlayer p = host(s);
			int at = item(p);
			if (at < 0 || p.isSpectator() || p.isDeadOrDying()) {
				p.level().getServer().getCommands().performPrefixedCommand(p.createCommandSourceStack(), "mp next");
				return;
			}
			if (at < 9) p.getInventory().setSelectedSlot(at);
			else {
				p.getInventory().setItem(p.getInventory().getSelectedSlot(), p.getInventory().getItem(at));
				p.getInventory().setItem(at, ItemStack.EMPTY);
			}
			p.gameMode.useItem(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND);
		});
		until(server, s -> !now.equals(Peek.walk()), 40);
	}
}
