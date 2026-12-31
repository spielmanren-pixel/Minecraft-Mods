package dev.matchpoint;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;

/**
 * Whoever watches shows up as their own floating head, solid and with their own face. Everyone sees them: the players,
 * and whoever else is watching. (The game itself would show watchers to each other as see-through heads.)
 *
 * <p>Each head is an item that hangs in the air. An invisible armor stand can't wear it, because whoever watches would
 * see that stand as a ghost right under the head. It's lit by itself too, so it's as clear at night as during the day.
 *
 * <p>The heads are only packets. The server world never has them, so they can't be hit, pushed or touched, and
 * nothing can get stuck on them.
 */
final class Heads {
	private static final double RANGE = 96;
	/** As large as a head someone wears, so a little larger than the one under it. */
	static final float SIZE = 1.1875f;

	private final Game game;
	/** Watcher to their head, which only exists to make packets from. */
	private final Map<UUID, Entity> heads = new HashMap<>();
	/** Watcher to who can see their head now. */
	private final Map<UUID, Set<UUID>> seenBy = new HashMap<>();

	Heads(Game game) {
		this.game = game;
	}

	void tick() {
		if (game.server.getTickCount() % 2 != 0) return;
		boolean on = game.settings.showWatchers && (game.phase() != Phase.IDLE || game.replaying());
		List<ServerPlayer> players = game.server.getPlayerList().getPlayers();
		for (UUID id : Set.copyOf(heads.keySet())) {
			ServerPlayer watcher = game.server.getPlayerList().getPlayer(id);
			if (!on || watcher == null || !watching(watcher) || game.replays.through(watcher)) clear(id);
		}
		if (!on) return;
		for (ServerPlayer watcher : players) {
			if (!watching(watcher) || game.replays.through(watcher)) continue;
			Entity head = heads.computeIfAbsent(watcher.getUUID(), id -> make(watcher));
			if (head == null) continue;
			// Where they look from is where their eyes are.
			head.snapTo(watcher.getX(), watcher.getEyeY(), watcher.getZ(), watcher.getYHeadRot(), watcher.getXRot());
			Set<UUID> seen = seenBy.computeIfAbsent(watcher.getUUID(), id -> new HashSet<>());
			for (ServerPlayer viewer : players) {
				boolean sees = viewer != watcher && viewer.getCamera() != watcher && viewer.level() == watcher.level() && viewer.distanceToSqr(watcher) < RANGE * RANGE;
				if (sees && seen.add(viewer.getUUID())) {
					Cast.introduce(viewer, head, 0);
				} else if (sees) {
					viewer.connection.send(ClientboundEntityPositionSyncPacket.of(head));
				} else if (seen.remove(viewer.getUUID())) {
					viewer.connection.send(new ClientboundRemoveEntitiesPacket(head.getId()));
				}
			}
		}
	}

	/** Spectators and whoever is out. */
	private static boolean watching(ServerPlayer player) {
		// Someone seeing through another player's eyes would float right in that player's face.
		return player.isSpectator() && player.getCamera() == player;
	}

	private static Entity make(ServerPlayer watcher) {
		ItemStack skull = new ItemStack(Items.PLAYER_HEAD);
		skull.set(DataComponents.PROFILE, ResolvableProfile.createResolved(watcher.getGameProfile()));
		CompoundTag tag = new CompoundTag();
		tag.putString("id", "minecraft:item_display");
		tag.store("item", ItemStack.CODEC, watcher.registryAccess().createSerializationContext(NbtOps.INSTANCE), skull);
		tag.putString("item_display", "head");
		tag.putInt("teleport_duration", 3);
		tag.putFloat("view_range", 2);
		CompoundTag bright = new CompoundTag();
		bright.putInt("sky", 15);
		bright.putInt("block", 15);
		tag.put("brightness", bright);
		// The item hangs under its place. Half a head up, it turns around its own middle. By itself it looks backwards.
		CompoundTag shape = Displays.shape(0, SIZE / 4, 0, SIZE, SIZE, SIZE);
		shape.put("right_rotation", Displays.floats(0, 1, 0, 0));
		tag.put("transformation", shape);
		return EntityType.loadEntityRecursive(tag, watcher.level(), new EntitySpawnRequest(EntitySpawnReason.LOAD, false), e -> e);
	}

	/** Takes one head away from everyone who sees it. */
	private void clear(UUID watcher) {
		Entity head = heads.remove(watcher);
		Set<UUID> seen = seenBy.remove(watcher);
		if (head == null || seen == null) return;
		for (UUID id : seen) {
			ServerPlayer viewer = game.server.getPlayerList().getPlayer(id);
			if (viewer != null) viewer.connection.send(new ClientboundRemoveEntitiesPacket(head.getId()));
		}
	}

	/** Someone left: their head goes, and they no longer see anyone's. */
	void forget(ServerPlayer player) {
		clear(player.getUUID());
		seenBy.values().forEach(seen -> seen.remove(player.getUUID()));
	}

	/** Who can see whom right now, for the tests. */
	int shown() {
		return seenBy.values().stream().mapToInt(Set::size).sum();
	}
}
