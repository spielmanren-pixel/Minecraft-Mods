package dev.matchpoint;

import com.mojang.datafixers.util.Pair;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.Rotations;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.phys.Vec3;

/**
 * Whoever watches shows up as their own floating head, solid and with their own face. Everyone sees them: the players,
 * and whoever else is watching. (The game itself would show watchers to each other as see-through heads.)
 *
 * <p>The heads are only packets. The server world never has them, so they can't be hit, pushed or touched, and
 * nothing can get stuck on them.
 */
final class Heads {
	private static final double RANGE = 96;

	private final Game game;
	/** Watcher to their head, which only exists to make packets from. */
	private final Map<UUID, ArmorStand> heads = new HashMap<>();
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
			if (!on || watcher == null || !watching(watcher)) clear(id);
		}
		if (!on) return;
		for (ServerPlayer watcher : players) {
			if (!watching(watcher)) continue;
			ArmorStand head = heads.computeIfAbsent(watcher.getUUID(), id -> make(watcher));
			if (head == null) continue;
			head.snapTo(watcher.getX(), watcher.getY(), watcher.getZ(), watcher.getYHeadRot(), 0);
			head.setHeadPose(new Rotations(watcher.getXRot(), 0, 0));
			List<SynchedEntityData.DataValue<?>> changed = head.getEntityData().packDirty();
			Set<UUID> seen = seenBy.computeIfAbsent(watcher.getUUID(), id -> new HashSet<>());
			for (ServerPlayer viewer : players) {
				boolean sees = viewer != watcher && viewer.getCamera() != watcher && viewer.level() == watcher.level() && viewer.distanceToSqr(watcher) < RANGE * RANGE;
				if (sees && seen.add(viewer.getUUID())) {
					show(viewer, head);
				} else if (sees) {
					viewer.connection.send(ClientboundEntityPositionSyncPacket.of(head));
					if (changed != null) viewer.connection.send(new ClientboundSetEntityDataPacket(head.getId(), changed));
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

	private ArmorStand make(ServerPlayer watcher) {
		CompoundTag tag = new CompoundTag();
		tag.putString("id", "minecraft:armor_stand");
		tag.putBoolean("Invisible", true);
		tag.putBoolean("Marker", true);
		tag.putBoolean("NoGravity", true);
		tag.putBoolean("Silent", true);
		if (!(EntityType.loadEntityRecursive(tag, watcher.level(), new EntitySpawnRequest(EntitySpawnReason.LOAD, false), e -> e) instanceof ArmorStand stand)) return null;
		ItemStack skull = new ItemStack(Items.PLAYER_HEAD);
		skull.set(DataComponents.PROFILE, ResolvableProfile.createResolved(watcher.getGameProfile()));
		stand.setItemSlot(EquipmentSlot.HEAD, skull);
		stand.getEntityData().packDirty();
		return stand;
	}

	private static void show(ServerPlayer viewer, ArmorStand head) {
		viewer.connection.send(new ClientboundAddEntityPacket(head.getId(), head.getUUID(), head.getX(), head.getY(), head.getZ(), head.getXRot(), head.getYRot(), head.getType(), 0, Vec3.ZERO, head.getYRot()));
		List<SynchedEntityData.DataValue<?>> data = head.getEntityData().getNonDefaultValues();
		if (data != null) viewer.connection.send(new ClientboundSetEntityDataPacket(head.getId(), data));
		viewer.connection.send(new ClientboundSetEquipmentPacket(head.getId(), List.of(Pair.of(EquipmentSlot.HEAD, head.getItemBySlot(EquipmentSlot.HEAD)))));
	}

	/** Takes one head away from everyone who sees it. */
	private void clear(UUID watcher) {
		ArmorStand head = heads.remove(watcher);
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
