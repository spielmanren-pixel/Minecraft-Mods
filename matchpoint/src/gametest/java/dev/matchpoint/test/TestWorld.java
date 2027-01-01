package dev.matchpoint.test;

import com.mojang.authlib.GameProfile;
import dev.matchpoint.Phase;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Settings;
import com.mojang.blaze3d.platform.InputConstants;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Helpers shared by the tests. */
public final class TestWorld {
	/** What the server sends to the simulated friends. */
	static final Map<String, EmbeddedChannel> CHANNELS = new java.util.HashMap<>();

	static {
		// Nobody is shown around in the tests, except in the one about that.
		dev.matchpoint.Tours.off = true;
		// And nobody flies around a map first.
		dev.matchpoint.Flyover.off = true;
		// The lobby only opens where a test asks for it.
		dev.matchpoint.Peek.lobbyWaits(true);
		// Every mistake counts.
		dev.matchpoint.Guard.strict = true;
		// These look at the picture, or measure how long it takes. The others only need one now and then.
		boolean looks = false;
		for (String group : List.of("quick", "display", "panel", "newmenus", "tour", "fly", "speed", "swaps", "summary", "feel", "heads", "icons")) looks |= wanted(group);
		if (!looks) {
			Frames.each = 4;
			// The game does twenty steps a second, however quick the computer is. With a clock that runs faster it does more.
			long from = System.nanoTime();
			net.minecraft.util.Util.setTimeSource(() -> from + (System.nanoTime() - from) * 8);
		}
	}

	private TestWorld() {
	}

	/** MATCHPOINT_TESTS can name a few tests ("round" or a map), so they can be split over several processes. */
	static boolean wanted(String name) {
		String only = System.getenv("MATCHPOINT_TESTS");
		return only == null || List.of(only.toUpperCase().split(",")).contains(name.toUpperCase());
	}

	public static void check(boolean ok, String what) {
		if (!ok) throw new AssertionError(what);
		Matchpoint.LOGGER.info("PASS: {}", what);
	}

	static ServerPlayer host(MinecraftServer server) {
		return server.getPlayerList().getPlayers().stream().filter(p -> !p.getPlainTextName().startsWith("Friend") && !dev.matchpoint.Peek.isBot(p)).findFirst().orElseThrow();
	}

	private static boolean answering;

	/** A player without this mod, joined through the normal path. */
	static ServerPlayer join(MinecraftServer server, String name) {
		// A real game says when each part of the map arrived, and the server waits for that before sending more.
		if (!answering) {
			answering = true;
			net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(s -> {
				for (String friend : CHANNELS.keySet()) {
					ServerPlayer p = s.getPlayerList().getPlayer(friend);
					if (p != null) p.connection.chunkSender.onChunkBatchReceivedByClient(64);
				}
			});
		}
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.nameUUIDFromBytes(name.getBytes()), name), false);
		ServerPlayer player = new ServerPlayer(server, server.overworld(), cookie.gameProfile(), cookie.clientInformation());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		CHANNELS.put(name, new EmbeddedChannel(connection));
		server.getPlayerList().placeNewPlayer(connection, player, cookie);
		// A summary that opens after a round would lie over what the other tests look at.
		dev.matchpoint.Peek.summaries(server, false);
		return player;
	}

	static ServerPlayer friend(MinecraftServer server, String name) {
		return server.getPlayerList().getPlayer(name);
	}

	/** Kills a player and, unless they stay on the death screen, clicks Respawn for them. */
	static void kill(TestServerContext server, String name, boolean respawn) {
		server.runOnServer(s -> {
			ServerPlayer player = friend(s, name);
			player.hurtServer(player.level(), player.damageSources().genericKill(), 10_000);
			check(player.isDeadOrDying(), name + " died");
			if (respawn) player.connection.handleClientCommand(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
			// A real client says this once it has loaded in. Until then the player can't be hurt.
			if (respawn) player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
		});
		int now = server.computeOnServer(MinecraftServer::getTickCount);
		until(server, s -> s.getTickCount() > now + 2, 20);
	}

	static void slay(TestServerContext server, String name, String killer) {
		server.runOnServer(s -> {
			ServerPlayer victim = friend(s, name);
			ServerPlayer by = friend(s, killer);
			by.setHealth(5);
			victim.setInvulnerableTime(0);
			victim.damageCooldownTime = 0;
			victim.hurtServer(victim.level(), victim.damageSources().playerAttack(by), 10_000);
			check(victim.isDeadOrDying(), killer + " killed " + name);
		});
	}

	/** Clicks Respawn for everyone who's on the death screen. */
	static void respawn(TestServerContext server) {
		server.runOnServer(TestWorld::respawn);
	}

	static void respawn(MinecraftServer s) {
		for (ServerPlayer p : List.copyOf(s.getPlayerList().getPlayers())) {
			if (!p.isDeadOrDying() || !p.getPlainTextName().startsWith("Friend")) continue;
			p.connection.handleClientCommand(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
			p.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
		}
	}

	static boolean shows(ClientGameTestContext context, String label) {
		return context.computeOnClient(c -> c.gui.screen() != null && find(c.gui.screen(), label) != null);
	}

	/** Whether a page of the mod is open, by the name of its class. */
	static boolean open(ClientGameTestContext context, String screen) {
		return context.computeOnClient(c -> c.gui.screen() != null && c.gui.screen().getClass().getSimpleName().equals(screen));
	}

	/** Clicks a button inside the scrolling page. */
	static void click(ClientGameTestContext context, String label) {
		click(context, label, com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
	}

	static void click(ClientGameTestContext context, String label, int button) {
		double[] at = context.computeOnClient(c -> {
			AbstractWidget widget = find(c.gui.screen(), label);
			check(widget != null, "There is a button called " + label + (widget != null ? "" : ", but only " + labels(c.gui.screen())));
			tidy(c.gui.screen());
			scrollTo(c.gui.screen(), widget);
			double scale = c.getWindow().getGuiScale();
			return new double[] {(widget.getX() + widget.getWidth() / 2.0) * scale, (widget.getY() + widget.getHeight() / 2.0) * scale};
		});
		context.getInput().setCursorPos(at[0], at[1]);
		context.getInput().pressMouse(button);
	}

	/** Goes to a page of the panel. The ones with settings are behind Settings. */
	/** Opens a page of the panel, with everything on it. */
	static void page(ClientGameTestContext context, String name) {
		open(context, name, true);
	}

	/** The same, as it is before someone clicks More. */
	static void open(ClientGameTestContext context, String name, boolean everything) {
		if (!List.of("Home", "This game", "Stats", "Settings", "Owner").contains(name)) {
			click(context, "Settings");
			context.waitTicks(3);
		}
		click(context, name);
		context.waitTicks(3);
		if (!everything || !shows(context, "More")) return;
		click(context, "More");
		context.waitTicks(3);
	}

	/** Every screen a test comes by has to be laid out well: nothing sticks out, and nothing lies on something else. */
	private static void tidy(net.minecraft.client.gui.screens.Screen screen) {
		if (!screen.getClass().getName().startsWith("dev.matchpoint")) return;
		List<String> wrong = dev.matchpoint.client.Neat.problems(screen);
		if (!wrong.isEmpty()) throw new AssertionError(screen.getClass().getSimpleName() + " isn't tidy: " + wrong.stream().limit(6).toList());
	}

	static void reach(ContainerEventHandler parent, AbstractWidget widget) {
		scrollTo(parent, widget);
	}

	/** Scrolls until a button can really be clicked, the way a person would. */
	private static void scrollTo(ContainerEventHandler parent, AbstractWidget widget) {
		for (GuiEventListener child : parent.children()) {
			if (!(child instanceof ContainerEventHandler inner)) continue;
			if (child instanceof AbstractScrollArea area && holds(inner, widget)) {
				if (widget.getY() >= area.getY() && widget.getBottom() <= area.getBottom()) return;
				area.setScrollAmount(0);
				area.setScrollAmount(widget.getY() - area.getY() - 40);
			} else scrollTo(inner, widget);
		}
	}

	private static boolean holds(ContainerEventHandler parent, AbstractWidget widget) {
		for (GuiEventListener child : parent.children()) if (child == widget || child instanceof ContainerEventHandler inner && holds(inner, widget)) return true;
		return false;
	}

	/** Everything on the screen that has words, for when something isn't there. */
	static String labels(ClientGameTestContext context) {
		return context.computeOnClient(c -> {
			if (c.gui.screen() == null) return "no screen";
			List<String> all = new java.util.ArrayList<>();
			all.add(c.gui.screen().getClass().getSimpleName());
			gather(c.gui.screen(), all);
			return String.join(" | ", all);
		});
	}

	private static void gather(ContainerEventHandler parent, List<String> all) {
		for (GuiEventListener child : parent.children()) {
			if (child instanceof AbstractWidget widget && !widget.getMessage().getString().isBlank()) all.add(widget.getMessage().getString());
			if (child instanceof ContainerEventHandler inner) gather(inner, all);
		}
	}

	private static List<String> labels(ContainerEventHandler parent) {
		List<String> all = new ArrayList<>();
		if (parent != null) for (GuiEventListener child : parent.children()) {
			if (child instanceof AbstractWidget widget && !widget.getMessage().getString().isBlank()) all.add(widget.getMessage().getString());
			if (child instanceof ContainerEventHandler inner) all.addAll(labels(inner));
		}
		return all;
	}

	static AbstractWidget find(ContainerEventHandler parent, String label) {
		for (GuiEventListener child : parent.children()) {
			if (child instanceof AbstractWidget widget && widget.getMessage().getString().equals(label)) return widget;
			if (child instanceof ContainerEventHandler inner && find(inner, label) instanceof AbstractWidget found) return found;
		}
		return null;
	}

	/** Off for tests about something else, so nothing sudden gets in their way. */
	static boolean surprises;

	static void action(TestServerContext server, String action, Settings settings) {
		if (settings != null && !surprises) {
			settings.chaos = Settings.Chaos.OFF;
			settings.cards = Settings.Cards.OFF;
		}
		server.runOnServer(s -> Matchpoint.game().onAction(host(s), action, settings == null ? "" : settings.toJson()));
	}

	static void waitFor(TestServerContext server, Phase phase, int ticks) {
		until(server, s -> Matchpoint.game().phase() == phase, ticks);
	}

	/**
	 * Waits for something on the server, for so many ticks at most. Maps are drawn next to the game and that takes real
	 * time, so it also waits at least as long as those ticks would take at the game's own speed.
	 */
	static void until(TestServerContext server, java.util.function.Predicate<MinecraftServer> what, int ticks) {
		long end = System.nanoTime() + ticks * 50_000_000L;
		while (true) {
			try {
				server.waitFor(what, ticks);
				return;
			} catch (AssertionError e) {
				if (System.nanoTime() > end) throw e;
			}
		}
	}

	/** Every block, container and entity near a spot, so before and after can be compared. */
	static Map<String, String> snapshot(ServerLevel level, BlockPos middle, int reach) {
		Map<String, String> result = new TreeMap<>();
		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-reach, -12, -reach), middle.offset(reach, 40, reach))) {
			if (level.getBlockState(pos).isAir()) continue;
			result.put(pos.toShortString(), level.getBlockState(pos).toString());
			BlockEntity container = level.getBlockEntity(pos);
			if (container != null) result.put(pos.toShortString() + " data", container.saveWithFullMetadata(level.registryAccess()).toString());
		}
		for (Entity entity : level.getAllEntities()) {
			if (!(entity instanceof ServerPlayer)) result.put(entity.getStringUUID(), entity.getType().toString());
		}
		return result;
	}

	static void same(Map<String, String> before, Map<String, String> after, String what) {
		Map<String, String> wrong = new TreeMap<>();
		before.forEach((k, v) -> {
			if (!v.equals(after.get(k))) wrong.put(k, v + " became " + after.get(k));
		});
		after.forEach((k, v) -> {
			if (!before.containsKey(k)) wrong.put(k, "extra " + v);
		});
		check(wrong.isEmpty(), what + " (" + before.size() + " things compared)" + (wrong.isEmpty() ? "" : " " + wrong.size() + " wrong, e.g. " + wrong.entrySet().stream().limit(8).toList()));
	}
}
