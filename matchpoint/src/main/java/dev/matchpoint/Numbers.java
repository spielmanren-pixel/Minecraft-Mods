package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;

/**
 * What a hit did, as a number that floats up from whoever was hit. Only the one who landed it sees it. It's never in
 * the world, only on their screen.
 */
final class Numbers {
	/** How long one is there, and how long it takes to float up. */
	private static final int STAYS = 16, RISES = 12;

	private static final class Shown {
		final ServerPlayer to;
		final Entity words;
		int age;

		Shown(ServerPlayer to, Entity words) {
			this.to = to;
			this.words = words;
		}
	}

	private final List<Shown> shown = new ArrayList<>();

	void show(ServerPlayer to, Entity hit, float amount, boolean last) {
		RandomSource random = to.getRandom();
		// Beside them rather than in front of their face, on the side that whoever hits them can see.
		Vec3 at = hit.position().add((random.nextDouble() - 0.5) * 0.9, hit.getBbHeight() * (0.65 + random.nextDouble() * 0.3), (random.nextDouble() - 0.5) * 0.9);
		ChatFormatting color = last ? ChatFormatting.RED : amount >= 10 ? ChatFormatting.GOLD : amount >= 5 ? ChatFormatting.YELLOW : ChatFormatting.WHITE;
		CompoundTag tag = Displays.words(at, Component.literal(Game.halves(amount)).withStyle(color, ChatFormatting.BOLD), last || amount >= 10 ? 1.1f : 0.8f);
		tag.putInt("background", 0);
		tag.putBoolean("shadow", true);
		tag.putInt("teleport_duration", RISES);
		Entity words = send(to, tag);
		if (words != null) shown.add(new Shown(to, words));
	}

	/** Shows something to one player that isn't in the world. */
	static Entity send(ServerPlayer to, CompoundTag tag) {
		if (!(EntityType.loadEntityRecursive(tag, to.level(), new EntitySpawnRequest(EntitySpawnReason.LOAD, false), e -> e) instanceof Entity it)) return null;
		to.connection.send(new ClientboundAddEntityPacket(it.getId(), it.getUUID(), it.getX(), it.getY(), it.getZ(), 0, 0, it.getType(), 0, Vec3.ZERO, 0));
		var data = it.getEntityData().getNonDefaultValues();
		if (data != null) to.connection.send(new ClientboundSetEntityDataPacket(it.getId(), data));
		it.getEntityData().packDirty();
		return it;
	}

	/** Shows what's different about it since. */
	static void changed(ServerPlayer to, Entity it) {
		var data = it.getEntityData().packDirty();
		if (data != null) to.connection.send(new ClientboundSetEntityDataPacket(it.getId(), data));
	}

	static void take(ServerPlayer from, Entity it) {
		from.connection.send(new ClientboundRemoveEntitiesPacket(it.getId()));
	}

	void tick() {
		shown.removeIf(s -> {
			s.age++;
			if (s.age == 1) {
				s.words.setPos(s.words.position().add(0, 0.9, 0));
				s.to.connection.send(ClientboundEntityPositionSyncPacket.of(s.words));
			}
			if (s.age < STAYS) return false;
			take(s.to, s.words);
			return true;
		});
	}

	int count() {
		return shown.size();
	}
}
