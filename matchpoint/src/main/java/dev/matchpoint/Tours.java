package dev.matchpoint;

import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * Shows someone around the very first time, by doing instead of reading: whoever sets up the games clicks their first
 * one together, in {@link Hub} or in the panel. Once, ever, unless they ask for it again.
 */
public final class Tours {
	/** For the tests, which would run into it everywhere. */
	public static boolean off;

	private final Game game;
	private final Path file;
	private final Set<String> seen = new HashSet<>();
	/** Who just came in for the first time, and when to begin. */
	private final Map<UUID, Integer> soon = new HashMap<>();

	Tours(Game game, Path folder) {
		this.game = game;
		file = folder.resolve("matchpoint").resolve("shown-around.json");
		try {
			if (!Files.exists(file)) return;
			String[] ids = Settings.GSON.fromJson(Files.readString(file), String[].class);
			if (ids != null) seen.addAll(List.of(ids));
		} catch (IOException | JsonParseException | NullPointerException e) {
			Matchpoint.LOGGER.warn("Could not read {}", file, e);
		}
	}

	boolean needs(ServerPlayer p) {
		return !off && !seen.contains(p.getStringUUID());
	}

	void done(ServerPlayer p) {
		soon.remove(p.getUUID());
		if (seen.add(p.getStringUUID())) save();
	}

	/** They want to see it once more. */
	void again(ServerPlayer p) {
		if (seen.remove(p.getStringUUID())) save();
		begin(p);
	}

	private void save() {
		try {
			Files.createDirectories(file.getParent());
			Files.writeString(file, Settings.GSON.toJson(new ArrayList<>(seen)));
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Could not save {}", file, e);
		}
	}

	void onJoin(ServerPlayer p) {
		if (needs(p)) soon.put(p.getUUID(), game.server.getTickCount() + 60);
	}

	void forget(ServerPlayer p) {
		soon.remove(p.getUUID());
	}

	void tick() {
		if (soon.isEmpty() || game.server.getTickCount() % 10 != 0) return;
		for (UUID id : List.copyOf(soon.keySet())) {
			ServerPlayer p = game.server.getPlayerList().getPlayer(id);
			if (p == null) {
				soon.remove(id);
				continue;
			}
			// Never over a game, or over something they opened themselves.
			if (game.server.getTickCount() < soon.get(id) || game.phase() != Phase.IDLE || game.replaying() || p.containerMenu != p.inventoryMenu) continue;
			soon.remove(id);
			// They're shown around in the menu itself, so all they need is the way there.
			if (!needs(p) || !game.menus.mayChange(p) || !game.menus.mayStart(p)) continue;
			boolean panel = ServerPlayNetworking.canSend(p, Net.StateMessage.TYPE);
			game.titleFor(p, (panel ? Component.literal("Press ").append(Component.keybind("key.matchpoint.open")) : Component.literal("Type /mp")).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
				Component.empty(), 120);
		}
	}

	private void begin(ServerPlayer p) {
		if (game.menus.mayChange(p) && game.menus.mayStart(p)) game.menus.hub.around(p);
	}
}
