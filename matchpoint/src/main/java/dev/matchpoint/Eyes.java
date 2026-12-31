package dev.matchpoint;

import dev.matchpoint.Cast.View;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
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
 * What someone in a replay saw, for one watcher. The game turns heads in steps of more than a degree. On someone else
 * nobody notices, but looking through their eyes everything shook. So this is a camera nobody can see, which goes along
 * right where their eyes are and turns as finely as they did.
 */
final class Eyes {
	final UUID whom;
	private final Entity camera;
	/** How high the eyes are right now. Someone who crouches doesn't do that at once. */
	private double high;
	/** How much of the way the game's own camera still has to come down, because this one has no height. */
	private double above = Flyover.EYES;
	private boolean on;

	Eyes(ServerLevel level, UUID whom) {
		this.whom = whom;
		CompoundTag tag = new CompoundTag();
		tag.putString("id", "minecraft:item_display");
		tag.putInt("teleport_duration", 2);
		camera = EntityType.loadEntityRecursive(tag, level, new EntitySpawnRequest(EntitySpawnReason.LOAD, false), e -> e);
	}

	/** Once a tick. The first time, this becomes their camera. */
	void at(ServerPlayer p, View view) {
		high = on ? high + (view.eyes() - high) * 0.5 : view.eyes();
		Vec3 to = view.feet().add(0, high - above, 0);
		above *= 0.5;
		if (on && camera.position().distanceToSqr(to) > 64) {
			// Somewhere else at once. It would glide there, unless it comes from far away.
			camera.snapTo(to.x, to.y + 700, to.z, view.yaw(), view.pitch());
			p.connection.send(ClientboundEntityPositionSyncPacket.of(camera));
		}
		camera.snapTo(to.x, to.y, to.z, view.yaw(), view.pitch());
		if (on) p.connection.send(ClientboundEntityPositionSyncPacket.of(camera));
		else {
			Cast.introduce(p, camera, 0);
			p.connection.send(new ClientboundSetCameraPacket(camera));
		}
		on = true;
		// The part of the world around them has to come along.
		p.absSnapTo(view.feet().x, view.feet().y + high, view.feet().z, view.yaw(), view.pitch());
		p.level().getChunkSource().move(p);
	}

	/** They look through their own again, or through whoever the game says. */
	void close(ServerPlayer p) {
		if (!on) return;
		on = false;
		p.connection.send(new ClientboundSetCameraPacket(p.getCamera()));
		p.connection.send(new ClientboundRemoveEntitiesPacket(camera.getId()));
	}
}
