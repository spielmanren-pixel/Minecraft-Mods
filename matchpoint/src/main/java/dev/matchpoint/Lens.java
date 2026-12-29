package dev.matchpoint;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetCameraPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;

/**
 * A camera that glides. It looks at one place from a few steps away, slowly going around, and walls push it closer. It's
 * a thing nobody can see, that a watcher's game looks through.
 */
final class Lens {
	private final ServerLevel level;
	/** What's in the way, in the replay and not in the world as it is now. */
	private final Stage stage;
	final Entity entity;
	Vec3 eye = Vec3.ZERO, focus = Vec3.ZERO;
	/** Which side it looks from. */
	double around;
	double far = 5.2, high = 2.0;
	private boolean set;

	Lens(ServerLevel level, Stage stage) {
		this.level = level;
		this.stage = stage;
		CompoundTag tag = new CompoundTag();
		tag.putString("id", "minecraft:item_display");
		tag.putInt("teleport_duration", 3);
		entity = EntityType.loadEntityRecursive(tag, level, new EntitySpawnRequest(EntitySpawnReason.LOAD, false), e -> e);
	}

	/** Goes on looking from wherever it is, a bit closer to where it should be every time. 1 is at once. */
	void look(Vec3 want, double quick) {
		boolean cut = !set || quick >= 1 || focus.distanceToSqr(want) > 40 * 40;
		if (cut) quick = 1;
		set = true;
		focus = focus.lerp(want, quick);
		Vec3 there = focus.add(Math.cos(around) * far, high, Math.sin(around) * far);
		there = focus.lerp(there, free(focus, there));
		eye = eye.lerp(there, quick);
		Vec3 way = focus.subtract(eye);
		float yaw = (float) Math.toDegrees(Math.atan2(way.z, way.x)) - 90, pitch = (float) -Math.toDegrees(Math.atan2(way.y, Math.sqrt(way.x * way.x + way.z * way.z)));
		entity.snapTo(eye.x, eye.y, eye.z, yaw, pitch);
	}

	/** How much of the way there is free, from 0.2 to 1. */
	private double free(Vec3 from, Vec3 to) {
		Vec3 way = to.subtract(from);
		int steps = Math.max(1, (int) (way.length() * 4));
		for (int i = 2; i <= steps + 1; i++) {
			BlockPos at = BlockPos.containing(from.add(way.scale(i / (double) steps)));
			if (stage.at(at).isSolidRender()) return Math.max(0.2, (i - 2.5) / steps);
		}
		return 1;
	}

	Packet<ClientGamePacketListener> moved() {
		return ClientboundEntityPositionSyncPacket.of(entity);
	}

	/** Lets someone look through it. */
	void give(ServerPlayer p) {
		p.connection.send(new ClientboundRemoveEntitiesPacket(entity.getId()));
		Cast.introduce(p, entity, 0);
		p.connection.send(new ClientboundSetCameraPacket(entity));
	}

	void take(ServerPlayer p) {
		p.connection.send(new ClientboundSetCameraPacket(p));
		p.connection.send(new ClientboundRemoveEntitiesPacket(entity.getId()));
	}

	/** What a watcher looks at, and how. */
	enum Kind {
		FREE("Fly around", "Look around freely, the way you normally watch."), DIRECTOR("Director", "Always looks at the best part, and knows what's coming."),
		FOLLOW("Follow", "Stays close behind one player."), EYES("Through their eyes", "See what one player saw.");

		final String label, about;

		Kind(String label, String about) {
			this.label = label;
			this.about = about;
		}
	}

	record View(Kind kind, UUID whom) {
		static final View FREE = new View(Kind.FREE, null);
	}

	static List<Kind> kinds() {
		return List.of(Kind.values());
	}
}
