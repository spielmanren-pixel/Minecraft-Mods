package dev.matchpoint;

import com.google.gson.JsonParseException;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

/** The owner's own recordings in place of the game's sounds, for a friend or for all of them. Only the mod can play them. */
public final class SoundSwaps {
	/** How many letters one of them can have, which is more than 20 seconds, and how many are kept. */
	private static final int LONGEST = 400_000, MOST = 32;

	/** What the owner sends: whose, which sounds, and what they hear instead. Nothing for that means the game's own. */
	static final class Order {
		/** One player, or null for everyone but the owner. */
		String player;
		List<String> sounds = List.of();
		String clip = "";
		/** The recording itself, when the game doesn't have it yet. */
		String data;
	}

	private final Game game;
	private final Map<String, String> clips = new LinkedHashMap<>();
	private final Map<UUID, Map<Noise, String>> on = new HashMap<>();
	/** Which recordings someone already has. */
	private final Map<UUID, Set<String>> has = new HashMap<>();

	SoundSwaps(Game game) {
		this.game = game;
	}

	static boolean hears(ServerPlayer p) {
		return ServerPlayNetworking.canSend(p, Net.SoundsMessage.TYPE);
	}

	/** Every recording the game has, so the owner doesn't send one twice. */
	List<String> known() {
		return List.copyOf(clips.keySet());
	}

	/** What someone hears instead, by the name of the sound. */
	Map<String, String> of(UUID id) {
		Map<String, String> all = new TreeMap<>();
		on.getOrDefault(id, Map.of()).forEach((noise, clip) -> all.put(noise.name(), clip));
		return all;
	}

	void act(ServerPlayer owner, String data) {
		Order order;
		try {
			order = Settings.GSON.fromJson(data, Order.class);
		} catch (JsonParseException e) {
			return;
		}
		if (order == null || order.clip == null || order.sounds == null) return;
		if (order.data != null && order.clip.matches("[0-9a-f]{16}") && order.data.length() <= LONGEST) {
			clips.put(order.clip, order.data);
			if (clips.size() > MOST) clips.keySet().stream().filter(c -> !c.equals(order.clip) && on.values().stream().noneMatch(m -> m.containsValue(c))).findFirst().ifPresent(clips::remove);
		}
		if (!order.clip.isEmpty() && !clips.containsKey(order.clip)) return;
		for (ServerPlayer p : List.copyOf(game.server.getPlayerList().getPlayers())) {
			if (order.player == null ? p == owner : !p.getStringUUID().equals(order.player)) continue;
			if (!hears(p)) continue;
			Map<Noise, String> now = on.computeIfAbsent(p.getUUID(), id -> new EnumMap<>(Noise.class));
			for (String key : order.sounds) {
				Noise noise = Noise.named(key);
				if (noise == null) continue;
				if (order.clip.isEmpty()) now.remove(noise);
				else now.put(noise, order.clip);
			}
			if (now.isEmpty()) on.remove(p.getUUID());
			tell(p);
		}
	}

	/** All of it, and the recordings that are new to them. */
	private void tell(ServerPlayer p) {
		if (!hears(p)) return;
		Map<String, String> swaps = of(p.getUUID());
		Set<String> had = has.computeIfAbsent(p.getUUID(), id -> new HashSet<>());
		// One message each, so none gets too long.
		for (String clip : new HashSet<>(swaps.values())) if (had.add(clip)) send(p, null, clip);
		send(p, swaps, null);
	}

	private void send(ServerPlayer p, Map<String, String> swaps, String clip) {
		Told told = new Told();
		told.swaps = swaps;
		told.clip = clip;
		told.data = clip == null ? null : clips.get(clip);
		ServerPlayNetworking.send(p, new Net.SoundsMessage(Settings.GSON.toJson(told)));
	}

	/** What someone's game hears: either a recording, or what's swapped for which one now. */
	public static final class Told {
		public Map<String, String> swaps;
		public String clip, data;
	}

	/** The game's own sounds again, for everyone. */
	void clear() {
		List<UUID> who = List.copyOf(on.keySet());
		on.clear();
		for (UUID id : who) {
			ServerPlayer p = game.server.getPlayerList().getPlayer(id);
			if (p != null) tell(p);
		}
	}

	void forget(ServerPlayer p) {
		on.remove(p.getUUID());
		has.remove(p.getUUID());
	}
}
