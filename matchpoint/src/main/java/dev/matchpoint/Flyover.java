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
 * The first look at a map: from high above it, around it and down into everyone's own eyes, right where they start. It
 * takes exactly as long as the countdown, so whoever is back in their own eyes can go.
 *
 * <p>It's more than a nice view. A game only draws a part of the world once its camera is there, so whoever was simply
 * put on a new map stood in nothing for seconds. Now it only begins once everything is drawn. The camera is a thing
 * nobody can see, made of packets only, so it works without the mod. With it, the camera moves with every picture
 * instead of twenty times a second.
 */
public final class Flyover {
	/** For the tests, which have better things to do than look around. */
	public static boolean off;
	/** How long it hangs in the air at least, for whoever can't say that everything is drawn, and for anyone at most. */
	private static final int LEAST = 6, BLIND = 44, MOST = 150;
	/** While it waits, it only drifts: this much of the way, and how many ticks it takes for most of that. */
	private static final double DRIFT = 0.035, DRIFTS = 90;

	/**
	 * How high a player's eyes are. The game slides the camera up from the feet of whoever it belongs to, so a camera
	 * without a height ended with a jump. That's why something as tall as a player rides on it for the last part.
	 */
	static final double EYES = 1.62;
	/** When it changes over, as a part of the time: where everything moves too fast to notice. */
	private static final double CHANGE = 0.3;
	/** A game without the mod is this many ticks behind, because it slides the camera from one place to the next. */
	private static final double BEHIND = 2;

	/** One player's camera. */
	private static final class View {
		/** Someone who came back to life is someone new, whose game forgot the camera. */
		final ServerPlayer player;
		final Entity camera;
		/** What rides on the camera, and is just as tall as a player up to the eyes. */
		final Entity rider;
		final Flight flight;
		/** They have the mod, which flies by itself. */
		final boolean own;
		/** Ticks since they look through the rider, or -1. */
		int riding = -1;

		View(ServerPlayer player, Entity camera, Flight flight) {
			this.player = player;
			this.camera = camera;
			this.rider = camera.getFirstPassenger();
			this.flight = flight;
			own = ServerPlayNetworking.canSend(player, Net.FlightMessage.TYPE);
		}
	}

	/** What the mod gets told. Without a way it's only about the time. */
	public static final class Told {
		/** Where the middle of the map is, and the way. */
		public double[] middle;
		public Flight flight;
		/** In how many ticks it ends, or -1 while it still waits. */
		public int left = -1;
	}

	private static final Set<Relative> STAY = Set.of(Relative.X, Relative.Y, Relative.Z, Relative.DELTA_X, Relative.DELTA_Y, Relative.DELTA_Z);

	private final ServerLevel level;
	private final Vec3 middle;
	private final int radius;
	private final double seconds;
	private final Map<UUID, View> views = new HashMap<>();
	private final Set<UUID> drawn = new HashSet<>();
	private final Sketch map;
	/** Ticks since it began. */
	private int age;
	/** How much of the time is over, and how many ticks are left, or -1 while it waits. */
	private double time;
	private int left = -1;

	/** @param map what the place looks like, or null when that's not known @param seconds how long the countdown is */
	Flyover(ServerLevel level, Vec3 middle, int radius, Sketch map, double seconds) {
		this.level = level;
		this.middle = middle;
		this.radius = radius;
		this.map = map;
		this.seconds = seconds;
	}

	/** Whether there's anything right there, this far from the middle. */
	static boolean blocks(Sketch map, double[] at) {
		if (map == null) return false;
		// The drawing has its middle in the middle of a block.
		for (double dx = -0.4; dx < 1; dx += 0.8) for (double dy = -0.4; dy < 1; dy += 0.8) for (double dz = -0.4; dz < 1; dz += 0.8) {
			String block = map.get((int) Math.floor(at[0] + 0.5 + dx), (int) Math.floor(at[1] + dy), (int) Math.floor(at[2] + 0.5 + dz));
			if (block != null && !Sketch.name(block).equals("barrier") && !Sketch.name(block).equals("light")) return true;
		}
		return false;
	}

	private Flight plan(ServerPlayer p) {
		Vec3 eye = p.getEyePosition().subtract(middle);
		return Flight.to(at -> blocks(map, at), radius, new double[] {eye.x, eye.y, eye.z}, p.getYRot(), p.getXRot(), seconds, (p.getUUID().hashCode() & 1) * 2 - 1);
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

	/** How much of the way it's in the air before the countdown begins. */
	public static double drift(double ticks) {
		return DRIFT * (1 - Math.exp(-ticks / DRIFTS));
	}

	/** Once a tick. Whoever comes in later gets to look along. */
	void tick() {
		age++;
		if (left > 0) time += (1 - time) / left--;
		for (ServerPlayer p : List.copyOf(level.getServer().getPlayerList().getPlayers())) {
			if (Bots.is(p)) continue;
			View view = views.get(p.getUUID());
			if (view != null && (view.player != p || p.level() != level)) {
				views.remove(p.getUUID());
				view = null;
			}
			boolean fresh = view == null;
			if (fresh) {
				if (left >= 0 || p.level() != level || p.isDeadOrDying()) continue;
				view = new View(p, camera(), plan(p));
				views.put(p.getUUID(), view);
			}
			if (fresh || !view.own) place(view);
			if (fresh) {
				Cast.introduce(p, view.camera, 0);
				if (view.rider != null) {
					// A game only moves what's on land it knows. Far away from here it would stay where it is forever, and so would whoever looks through it.
					view.rider.snapTo(view.camera.getX(), view.camera.getY(), view.camera.getZ(), view.camera.getYRot(), view.camera.getXRot());
					Cast.introduce(p, view.rider, 0);
					p.connection.send(new ClientboundSetPassengersPacket(view.camera));
				}
				if (view.own) {
					Told told = new Told();
					told.middle = new double[] {middle.x, middle.y, middle.z};
					told.flight = view.flight;
					tell(view, told);
				}
				p.connection.send(new ClientboundSetCameraPacket(view.camera));
			} else if (!view.own) p.connection.send(ClientboundEntityPositionSyncPacket.of(view.camera));
			if (view.own || view.rider == null || time < CHANGE - 0.05) continue;
			// It goes wherever the camera goes, but looks around by itself.
			p.connection.send(new ClientboundTeleportEntityPacket(view.rider.getId(), new PositionMoveRotation(Vec3.ZERO, Vec3.ZERO, view.camera.getYRot(), view.camera.getXRot()), STAY, false));
			if (view.riding < 0 && time >= CHANGE) p.connection.send(new ClientboundSetCameraPacket(view.rider));
			if (time >= CHANGE) view.riding++;
		}
	}

	/** Puts a camera where it has to be a moment from now. */
	private void place(View view) {
		double soon = left <= 0 ? time : Math.min(1, time + (1 - time) / left * BEHIND), wait = drift(age);
		double[] at = view.flight.on(wait + (1 - wait) * Flight.way(soon));
		double own = left < 0 ? 0 : Flight.own(soon);
		Vec3 eye = view.player.getEyePosition().subtract(middle);
		double[] end = view.flight.at[view.flight.at.length - 1];
		// The game raises its camera to the rider's eyes in a few ticks, half of the way each time.
		double risen = view.riding < 0 ? 0 : EYES * (1 - Math.pow(0.5, view.riding + 1));
		view.camera.snapTo(middle.x + at[0] + (eye.x - end[0]) * own, middle.y + at[1] + (eye.y - end[1]) * own - risen, middle.z + at[2] + (eye.z - end[2]) * own,
			(float) (at[3] + Math.IEEEremainder(view.player.getYRot() - end[3], 360) * own), (float) (at[4] + (view.player.getXRot() - end[4]) * own));
	}

	private static void tell(View view, Told told) {
		ServerPlayNetworking.send(view.player, new Net.FlightMessage(Settings.GSON.toJson(told)));
	}

	/** Someone's game says that everything it can see is drawn. */
	void drawn(ServerPlayer p) {
		drawn.add(p.getUUID());
	}

	/** Whether everyone's game has the map and drew it. @param arrived whether every game has the parts of the world around its player */
	boolean ready(boolean arrived) {
		if (!arrived) drawn.clear();
		// Nobody may be there to look, and then the round still has to begin.
		if (!arrived || views.isEmpty()) return arrived && age >= MOST;
		// Without the mod nobody tells, so there it's simply a little longer.
		return age >= MOST || age >= LEAST && views.values().stream().allMatch(v -> v.own ? drawn.contains(v.player.getUUID()) : age > BLIND);
	}

	/** In this many ticks everyone is back in their own eyes. It can be said again when that changes. */
	void go(int ticks) {
		if (left == ticks) return;
		left = Math.max(1, ticks);
		Told told = new Told();
		told.left = left;
		for (View view : views.values()) if (view.own) tell(view, told);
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
		if (view.own) ServerPlayNetworking.send(view.player, new Net.FlightMessage(""));
		view.player.connection.send(new ClientboundSetCameraPacket(view.player));
		view.player.connection.send(view.rider == null ? new ClientboundRemoveEntitiesPacket(view.camera.getId()) : new ClientboundRemoveEntitiesPacket(view.rider.getId(), view.camera.getId()));
	}

	/** How many look through a camera now, for the tests. */
	int flying() {
		return views.size();
	}
}
