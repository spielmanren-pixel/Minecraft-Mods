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
import net.minecraft.nbt.ListTag;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetCameraPacket;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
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
	private static final int LEAST = 30, BLIND = 56, MOST = 170;
	/** The whole flight takes at least this long, or it would only be a flash. */
	private static final int SHORTEST = 64;
	/** From the sky to right behind the player, the wait there, and the last bit into their eyes. */
	private static final int DOWN = 26, WAIT = 5, PATIENCE = 40, IN = 9;

	/**
	 * How high a player's eyes are. The game slides the camera up from the feet of whoever it belongs to, so a camera
	 * without a height ended with a jump. That's why something as tall as a player rides on it for the last part.
	 */
	static final double EYES = 1.62;
	/** When it changes over: in the middle of the way down, where everything moves too fast to notice. */
	private static final int CHANGE = 9;

	/** One player's camera. */
	private static final class View {
		/** Someone who came back to life is someone new, whose game forgot the camera. */
		final ServerPlayer player;
		final Entity camera;
		/** What rides on the camera, and is just as tall as a player up to the eyes. */
		final Entity rider;
		/** Where around the map the camera is, and how fast it goes on. */
		double angle, speed = 0.0098;
		/** Where the way down began, and where it ends: right behind the player. */
		Vec3 from, shoulder;
		float yaw, pitch;

		View(ServerPlayer player, Entity camera, double angle) {
			this.player = player;
			this.camera = camera;
			this.rider = camera.getFirstPassenger();
			this.angle = angle;
		}
	}

	private static final Set<Relative> STAY = Set.of(Relative.X, Relative.Y, Relative.Z, Relative.DELTA_X, Relative.DELTA_Y, Relative.DELTA_Z);

	private final ServerLevel level;
	private final Vec3 middle;
	private final double far;
	/** How high the camera has to be in every direction, so nothing is in the way. */
	private final double[] high = new double[SIDES];
	private final double start;
	private final Map<UUID, View> views = new HashMap<>();
	private final Set<UUID> drawn = new HashSet<>();
	private final Sketch map;
	/** Ticks since it began, since everyone is where they start, since the way down began, and since the last bit began. */
	private int age, here, down, in;
	/** For how long everyone waited for the map before this. That's as much less of a flight. */
	int waited;

	/** @param map what the place looks like, or null when that's not known */
	Flyover(ServerLevel level, Vec3 middle, int radius, Sketch map, double start) {
		this.level = level;
		this.middle = middle;
		this.start = start;
		this.map = map;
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

	private Vec3 eye(double angle) {
		double at = angle / Math.TAU * SIDES;
		int one = (int) Math.floor(at);
		double y = high[Math.floorMod(one, SIDES)] + (high[Math.floorMod(one + 1, SIDES)] - high[Math.floorMod(one, SIDES)]) * (at - one);
		return middle.add(Math.cos(angle) * far, y, Math.sin(angle) * far);
	}

	/** How far the camera still has to go around until it's behind the player. */
	private double off(View view) {
		return Math.IEEEremainder(Math.atan2(view.player.getZ() - middle.z, view.player.getX() - middle.x) - view.angle, Math.TAU);
	}

	/** Behind the player and a little above, as far as there's room. */
	private Vec3 shoulder(ServerPlayer p) {
		Vec3 eye = p.getEyePosition(), look = Vec3.directionFromRotation(0, p.getYRot()), back = look.scale(-4.5).add(0, 2.2, 0);
		double free = 1;
		for (double t = 0.1; t <= 1 && map != null; t += 0.1) {
			Vec3 at = eye.add(back.scale(t)).subtract(middle);
			// The drawing has its middle in the middle of a block.
			boolean room = true;
			for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) room &= !blocks(map, at.x + 0.5 + dx * 0.4, at.y + dy * 0.4, at.z + 0.5 + dz * 0.4);
			if (!room) {
				free = t - 0.1;
				break;
			}
		}
		return eye.add(back.scale(free));
	}

	private static double ease(double t) {
		t = Math.clamp(t, 0, 1);
		return t * t * t * (t * (t * 6 - 15) + 10);
	}

	private Entity camera() {
		CompoundTag tag = new CompoundTag();
		tag.putString("id", "minecraft:item_display");
		tag.putInt("teleport_duration", 3);
		CompoundTag rider = new CompoundTag();
		rider.putString("id", "minecraft:interaction");
		rider.putFloat("width", 0);
		rider.putFloat("height", (float) (EYES / 0.85));
		ListTag riders = new ListTag();
		riders.add(rider);
		tag.put("Passengers", riders);
		return EntityType.loadEntityRecursive(tag, level, new EntitySpawnRequest(EntitySpawnReason.LOAD, false), e -> e);
	}

	/** Once a tick. Whoever comes in later gets to look along. */
	void tick() {
		age++;
		for (ServerPlayer p : List.copyOf(level.getServer().getPlayerList().getPlayers())) {
			if (Bots.is(p)) continue;
			View view = views.get(p.getUUID());
			if (view != null && (view.player != p || p.level() != level)) {
				views.remove(p.getUUID());
				view = null;
			}
			boolean fresh = view == null;
			if (fresh) {
				if (down > 0 || p.level() != level || p.isDeadOrDying()) continue;
				view = new View(p, camera(), start + age * 0.0098);
				views.put(p.getUUID(), view);
			}
			if (down == 0) {
				// Once around slowly. As soon as it's known where the player starts, the camera goes there.
				double wanted = here == 0 ? 0.0098 : Math.clamp(off(view) * 0.07, -0.05, 0.05);
				view.speed += (wanted - view.speed) * 0.14;
				view.angle += view.speed;
				Vec3 eye = eye(view.angle), way = middle.add(0, 2, 0).subtract(eye);
				view.from = eye;
				view.yaw = (float) Math.toDegrees(Math.atan2(way.z, way.x)) - 90;
				view.pitch = (float) -Math.toDegrees(Math.atan2(way.y, Math.sqrt(way.x * way.x + way.z * way.z)));
				view.camera.snapTo(eye.x, eye.y, eye.z, view.yaw, view.pitch);
			} else {
				// Slowly at first, slowly at the end, and turning the short way around.
				if (view.shoulder == null) view.shoulder = shoulder(p);
				double s = ease(down / (double) DOWN);
				Vec3 at = view.from.lerp(view.shoulder, s).lerp(p.getEyePosition(), ease(in / (double) IN));
				float turn = net.minecraft.util.Mth.wrapDegrees(p.getYRot() - view.yaw);
				// The game raises its camera to the rider's eyes in a few ticks, half of the way each time.
				double risen = down < CHANGE ? 0 : EYES * (1 - Math.pow(0.5, down - CHANGE));
				view.camera.snapTo(at.x, at.y - risen, at.z, view.yaw + (float) (turn * s), view.pitch + (float) ((p.getXRot() - view.pitch) * s));
			}
			if (fresh) {
				Cast.introduce(p, view.camera, 0);
				if (view.rider != null) {
					// A game only moves what's on land it knows. Far away from here it would stay where it is forever, and so would whoever looks through it.
					view.rider.snapTo(view.camera.getX(), view.camera.getY(), view.camera.getZ(), view.yaw, view.pitch);
					Cast.introduce(p, view.rider, 0);
					p.connection.send(new ClientboundSetPassengersPacket(view.camera));
				}
				p.connection.send(new ClientboundSetCameraPacket(view.camera));
			} else p.connection.send(ClientboundEntityPositionSyncPacket.of(view.camera));
			if (view.rider == null || down < CHANGE - 3) continue;
			// It goes wherever the camera goes, but looks around by itself.
			p.connection.send(new ClientboundTeleportEntityPacket(view.rider.getId(), new PositionMoveRotation(Vec3.ZERO, Vec3.ZERO, view.camera.getYRot(), view.camera.getXRot()), STAY, false));
			if (down == CHANGE) p.connection.send(new ClientboundSetCameraPacket(view.rider));
		}
		if (down > 0) down++;
		if (in > 0) in++;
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
			boolean there = views.values().stream().allMatch(v -> Math.abs(off(v)) < 0.2);
			if (here < MOST && (here < LEAST || age < SHORTEST - waited || !there || !ready(here, BLIND))) return false;
			down = 1;
			return false;
		}
		if (down < DOWN) return false;
		if (in == 0) {
			// What they'll see from down there has to be drawn too. From right behind them it's the same.
			if (down == DOWN) drawn.clear();
			int wait = down - DOWN;
			if (wait < PATIENCE && (wait < WAIT || !ready(wait, WAIT + 7))) return false;
			in = 1;
			return false;
		}
		// The camera glides on for a moment after the last step.
		if (in < IN + 4) return false;
		stop();
		return true;
	}

	/** Every game has drawn all it can see. Without the mod nobody tells, so there it's simply a little longer. */
	private boolean ready(int waited, int blind) {
		return views.values().stream().allMatch(v -> drawn.contains(v.player.getUUID()) || waited > blind && !ServerPlayNetworking.canSend(v.player, Net.StateMessage.TYPE));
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
		view.player.connection.send(view.rider == null ? new ClientboundRemoveEntitiesPacket(view.camera.getId()) : new ClientboundRemoveEntitiesPacket(view.rider.getId(), view.camera.getId()));
	}

	/** How many look through a camera now, for the tests. */
	int flying() {
		return views.size();
	}
}
