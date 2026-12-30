package dev.matchpoint;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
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
 * The first look at a map. While it's being built, everyone looks at it through a camera that flies around it, and then
 * swoops down into their own eyes, right where they start.
 *
 * <p>It's more than a nice view. A game only draws a part of the world once its camera is there, so whoever was simply
 * put on a new map stood in nothing for seconds. Now everything is drawn long before anyone stands on it. The camera is
 * a thing nobody can see, made of packets only, so it works without the mod.
 */
public final class Flyover {
	/** For the tests, which have better things to do than look around. */
	public static boolean off;
	/** How many directions the way around is worked out for. */
	private static final int SIDES = 48;
	/** At least this long in the air once the map is there, and at most, when someone's game is slow to draw it. */
	private static final int LEAST = 24, BLIND = 56, MOST = 160;
	/** The whole flight takes at least this long, or it would only be a flash. */
	private static final int SHORTEST = 64;
	private static final int DOWN = 24;

	/** One player's camera. */
	private static final class View {
		/** Someone who came back to life is someone new, whose game forgot the camera. */
		final ServerPlayer player;
		final Entity camera;
		/** Where the way down began. */
		Vec3 from;
		float yaw, pitch;

		View(ServerPlayer player, Entity camera) {
			this.player = player;
			this.camera = camera;
		}
	}

	private final ServerLevel level;
	private final Vec3 middle;
	private final double far;
	/** How high the camera has to be in every direction, so nothing is in the way. */
	private final double[] high = new double[SIDES];
	private final double start;
	private final Map<UUID, View> views = new HashMap<>();
	private final Set<UUID> drawn = new HashSet<>();
	private int age, here, down;

	/** @param map what the place looks like, or null when that's not known */
	Flyover(ServerLevel level, Vec3 middle, int radius, Sketch map, double start) {
		this.level = level;
		this.middle = middle;
		this.start = start;
		far = radius * 0.94 + 2;
		double usual = radius * 0.4 + 8;
		double[] free = new double[SIDES];
		for (int i = 0; i < SIDES; i++) {
			free[i] = usual;
			while (map != null && free[i] < Sketch.CEILING + 6 && !clear(map, Math.TAU * i / SIDES, free[i])) free[i] += 1;
		}
		// High enough for everything nearby too, and without jumps.
		double[] top = new double[SIDES];
		for (int i = 0; i < SIDES; i++) for (int k = -3; k <= 3; k++) top[i] = Math.max(top[i], free[Math.floorMod(i + k, SIDES)]);
		for (int i = 0; i < SIDES; i++) for (int k = -3; k <= 3; k++) high[i] += top[Math.floorMod(i + k, SIDES)] / 7;
	}

	/** Nothing around the camera there, and nothing right in front of it. */
	private boolean clear(Sketch map, double angle, double y) {
		double x = Math.cos(angle) * far, z = Math.sin(angle) * far;
		for (int dx = -2; dx <= 2; dx++) for (int dy = -2; dy <= 2; dy++) for (int dz = -2; dz <= 2; dz++) if (blocks(map, x + dx, y + dy, z + dz)) return false;
		for (double t = 0.04; t < 0.6; t += 0.02) if (blocks(map, x * (1 - t), y + (2 - y) * t, z * (1 - t))) return false;
		return true;
	}

	private static boolean blocks(Sketch map, double x, double y, double z) {
		String block = map.get((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
		return block != null && !Sketch.name(block).equals("barrier") && !Sketch.name(block).equals("light");
	}

	private Vec3 eye(double age) {
		double angle = start + age * 0.0098, at = angle / Math.TAU * SIDES;
		int one = (int) Math.floor(at);
		double y = high[Math.floorMod(one, SIDES)] + (high[Math.floorMod(one + 1, SIDES)] - high[Math.floorMod(one, SIDES)]) * (at - one);
		return middle.add(Math.cos(angle) * far, y, Math.sin(angle) * far);
	}

	private Entity camera() {
		CompoundTag tag = new CompoundTag();
		tag.putString("id", "minecraft:item_display");
		tag.putInt("teleport_duration", 3);
		return EntityType.loadEntityRecursive(tag, level, new EntitySpawnRequest(EntitySpawnReason.LOAD, false), e -> e);
	}

	/** Once a tick. Whoever comes in later gets to look along. */
	void tick() {
		age++;
		Vec3 eye = eye(age), way = middle.add(0, 2, 0).subtract(eye);
		float yaw = (float) Math.toDegrees(Math.atan2(way.z, way.x)) - 90, pitch = (float) -Math.toDegrees(Math.atan2(way.y, Math.sqrt(way.x * way.x + way.z * way.z)));
		for (ServerPlayer p : List.copyOf(level.getServer().getPlayerList().getPlayers())) {
			View view = views.get(p.getUUID());
			if (view != null && (view.player != p || p.level() != level)) {
				views.remove(p.getUUID());
				view = null;
			}
			if (view == null) {
				if (down > 0 || p.level() != level || p.isDeadOrDying()) continue;
				view = new View(p, camera());
				view.camera.snapTo(eye.x, eye.y, eye.z, yaw, pitch);
				views.put(p.getUUID(), view);
				Cast.introduce(p, view.camera, 0);
				p.connection.send(new ClientboundSetCameraPacket(view.camera));
				continue;
			}
			if (down == 0) {
				view.camera.snapTo(eye.x, eye.y, eye.z, yaw, pitch);
				view.from = eye;
				view.yaw = yaw;
				view.pitch = pitch;
			} else if (view.from != null) {
				// Slowly at first, slowly at the end, and turning the short way around.
				double t = Math.clamp(down / (double) DOWN, 0, 1), s = t * t * t * (t * (t * 6 - 15) + 10);
				Vec3 at = view.from.lerp(p.getEyePosition(), s);
				float turn = net.minecraft.util.Mth.wrapDegrees(p.getYRot() - view.yaw);
				view.camera.snapTo(at.x, at.y, at.z, view.yaw + (float) (turn * s), view.pitch + (float) ((p.getXRot() - view.pitch) * s));
			}
			p.connection.send(ClientboundEntityPositionSyncPacket.of(view.camera));
		}
		if (down > 0) down++;
	}

	/** Someone's game says that everything it can see is drawn. */
	void drawn(ServerPlayer p) {
		drawn.add(p.getUUID());
	}

	/**
	 * Everyone stands where they start. Lands once everyone's game has the map and drew it.
	 *
	 * @param arrived whether every game has the parts of the world around its player
	 * @return whether everyone is back in their own eyes
	 */
	boolean over(boolean arrived) {
		if (down == 0) {
			if (!arrived) return false;
			if (here++ == 0) drawn.clear();
			// Without the mod nobody tells, so there it's simply a little longer.
			boolean all = views.values().stream().allMatch(v -> drawn.contains(v.player.getUUID()) || here > BLIND && !ServerPlayNetworking.canSend(v.player, Net.StateMessage.TYPE));
			if (here < MOST && (here < LEAST || age < SHORTEST || !all)) return false;
			down = 1;
			return false;
		}
		// The camera glides on for a moment after the last step.
		if (down < DOWN + 4) return false;
		stop();
		return true;
	}

	/** Gives everyone their own eyes back. */
	void stop() {
		for (View view : new ArrayList<>(views.values())) take(view);
		views.clear();
	}

	void forget(ServerPlayer p) {
		views.remove(p.getUUID());
	}

	private static void take(View view) {
		view.player.connection.send(new ClientboundSetCameraPacket(view.player));
		view.player.connection.send(new ClientboundRemoveEntitiesPacket(view.camera.getId()));
	}

	/** How many look through a camera now, for the tests. */
	int flying() {
		return views.size();
	}
}
