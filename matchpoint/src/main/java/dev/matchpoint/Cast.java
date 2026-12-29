package dev.matchpoint;

import com.mojang.datafixers.util.Pair;
import dev.matchpoint.Recording.Actor;
import dev.matchpoint.Recording.Round;
import dev.matchpoint.Recording.Thing;
import dev.matchpoint.Recording.Track;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.protocol.game.ClientboundSwingAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.Vec3;

/**
 * Everyone and everything that moves in a replay. Players are mannequins with their own skins. Each one is made once,
 * before anything is shown, and waits high up in the sky whenever it isn't on: a new one would show a stranger's face
 * for a moment. All of it is messages to the watchers, so none of it is really in the world.
 */
final class Cast {
	private final class Doll {
		final UUID id;
		LivingEntity entity;
		/** Where they can be seen, rather than up in the sky. */
		boolean on;
		Vec3 at = Vec3.ZERO;
		final int[] wears = new int[Recording.SLOTS.length];
		int nextGear, size = 1000, health = -1;
		/** Ticks until someone who went down is gone, or 0. */
		int falling;

		Doll(UUID id) {
			this.id = id;
		}
	}

	private final class Prop {
		final Thing thing;
		final Entity entity;
		int move = -1;

		Prop(Thing thing, Entity entity) {
			this.thing = thing;
			this.entity = entity;
		}
	}

	private final Recording rec;
	private final ServerLevel level;
	private final Supplier<Collection<ServerPlayer>> watchers;
	private final Map<UUID, Doll> dolls = new LinkedHashMap<>();
	private final Map<Thing, Prop> props = new HashMap<>();
	private Round round;
	private int nextThing;
	/** Shows hearts next to the names. */
	boolean hearts = true;

	Cast(Recording rec, ServerLevel level, Supplier<Collection<ServerPlayer>> watchers) {
		this.rec = rec;
		this.level = level;
		this.watchers = watchers;
	}

	private void send(Packet<? super ClientGamePacketListener> packet) {
		for (ServerPlayer p : watchers.get()) if (p.level() == level) p.connection.send(packet);
	}

	private Vec3 wings() {
		return Vec3.atCenterOf(round.center).add(0, 480 - round.center.getY(), 0);
	}

	// Who's in it

	/** Another round. Everyone in it is made ready, out of sight. */
	void round(Round round) {
		clearProps();
		this.round = round;
		nextThing = 0;
		for (UUID id : round.tracks.keySet()) {
			if (dolls.containsKey(id)) continue;
			Doll doll = new Doll(id);
			doll.entity = make(rec.actors.get(id));
			dolls.put(id, doll);
			Vec3 up = wings();
			doll.entity.snapTo(up.x, up.y, up.z, 0, 0);
			for (ServerPlayer p : watchers.get()) if (p.level() == level) introduce(p, doll.entity, 0);
		}
		for (Doll doll : dolls.values()) away(doll);
	}

	private LivingEntity make(Actor actor) {
		CompoundTag tag = new CompoundTag();
		tag.putString("id", "minecraft:mannequin");
		if (actor != null) tag.put("profile", actor.profile().copy());
		tag.putBoolean("hide_description", true);
		tag.putBoolean("NoGravity", true);
		tag.putBoolean("Silent", true);
		Entity made = load(tag);
		if (!(made instanceof LivingEntity)) {
			// Should a skin ever not load, an armor stand with arms still shows where they were and what they held.
			CompoundTag stand = new CompoundTag();
			stand.putString("id", "minecraft:armor_stand");
			stand.putBoolean("ShowArms", true);
			stand.putBoolean("NoGravity", true);
			stand.putBoolean("Silent", true);
			made = load(stand);
		}
		LivingEntity doll = (LivingEntity) made;
		doll.setCustomNameVisible(true);
		doll.setCustomName(Component.literal(actor == null ? "?" : actor.name()));
		doll.getEntityData().packDirty();
		return doll;
	}

	private Entity load(CompoundTag tag) {
		return EntityType.loadEntityRecursive(tag, level, new EntitySpawnRequest(EntitySpawnReason.LOAD, false), e -> e);
	}

	/** Everything there is, for someone who just came. */
	void greet(ServerPlayer p) {
		for (Doll doll : dolls.values()) introduce(p, doll.entity, 0);
		for (Prop prop : props.values()) introduce(p, prop.entity, prop.thing.data);
	}

	static void introduce(ServerPlayer p, Entity e, int data) {
		p.connection.send(new ClientboundAddEntityPacket(e.getId(), e.getUUID(), e.getX(), e.getY(), e.getZ(), e.getXRot(), e.getYRot(), e.getType(), data, Vec3.ZERO, e.getYHeadRot()));
		List<SynchedEntityData.DataValue<?>> values = e.getEntityData().getNonDefaultValues();
		if (values != null) p.connection.send(new ClientboundSetEntityDataPacket(e.getId(), values));
		if (e instanceof LivingEntity living) {
			p.connection.send(dressed(living));
			AttributeInstance scale = living.getAttribute(Attributes.SCALE);
			if (scale != null && scale.getBaseValue() != 1) p.connection.send(new ClientboundUpdateAttributesPacket(e.getId(), List.of(scale)));
		}
	}

	void dismiss(ServerPlayer p) {
		IntArrayList ids = new IntArrayList();
		for (Doll doll : dolls.values()) ids.add(doll.entity.getId());
		for (Prop prop : props.values()) ids.add(prop.entity.getId());
		if (!ids.isEmpty()) p.connection.send(new ClientboundRemoveEntitiesPacket(ids.toIntArray()));
	}

	// Where everyone is

	private static int frame(Track track, int t) {
		int frame = track.at(t);
		return frame >= 0 && (track.frames.getInt(frame + 6) & Recording.PRESENT) != 0 ? frame : -1;
	}

	private Vec3 place(IntArrayList f, int at) {
		return new Vec3(f.getInt(at) / rec.grain, f.getInt(at + 1) / rec.grain, f.getInt(at + 2) / rec.grain);
	}

	/** Where someone was, with everything in between two ticks filled in. Null when they weren't there. */
	Vec3 where(UUID id, double cursor) {
		Track track = round.tracks.get(id);
		if (track == null) return null;
		int now = frame(track, (int) cursor);
		if (now < 0) return null;
		Vec3 a = place(track.frames, now);
		int next = frame(track, (int) cursor + 1);
		if (next < 0) return a;
		Vec3 b = place(track.frames, next);
		return a.distanceToSqr(b) > 64 ? a : a.lerp(b, cursor - Math.floor(cursor));
	}

	/** The same, or where they were last seen in the three seconds before. */
	Vec3 lastPlace(UUID id, double cursor) {
		Track track = round.tracks.get(id);
		if (track == null) return null;
		for (int t = (int) cursor; t >= Math.max(track.first, (int) cursor - 60); t--) {
			int f = frame(track, t);
			if (f >= 0) return t == (int) cursor ? where(id, cursor) : place(track.frames, f);
		}
		return null;
	}

	/** Which way someone looked, in degrees. */
	float yaw(UUID id, int t) {
		Track track = round.tracks.get(id);
		int f = track == null ? -1 : frame(track, t);
		return f < 0 ? 0 : track.frames.getInt(f + 5) / 100f;
	}

	LivingEntity doll(UUID id) {
		Doll doll = dolls.get(id);
		return doll == null ? null : doll.entity;
	}

	boolean on(UUID id) {
		Doll doll = dolls.get(id);
		return doll != null && doll.on;
	}

	List<UUID> here() {
		return dolls.values().stream().filter(d -> d.on && d.falling == 0).map(d -> d.id).toList();
	}

	int count() {
		return (int) dolls.values().stream().filter(d -> d.on).count();
	}

	int things() {
		return props.size();
	}

	// Showing it

	/** Everything exactly as it was, whatever was shown before. */
	void jump(double cursor) {
		int t = (int) cursor;
		for (Map.Entry<UUID, Track> e : round.tracks.entrySet()) {
			Doll doll = dolls.get(e.getKey());
			Track track = e.getValue();
			if (doll.falling > 0) again(doll);
			java.util.Arrays.fill(doll.wears, -1);
			doll.nextGear = 0;
			while (doll.nextGear < track.gearTicks.size() && track.gearTicks.getInt(doll.nextGear) <= t) {
				doll.wears[track.gearSlots.getInt(doll.nextGear)] = doll.nextGear;
				doll.nextGear++;
			}
			if (frame(track, t) < 0) {
				away(doll);
				continue;
			}
			size(doll, track.size(t));
			pose(doll, track, cursor, true);
			dress(doll, track);
		}
		clearProps();
		nextThing = 0;
		while (nextThing < round.things.size() && round.things.get(nextThing).first <= t) {
			Thing thing = round.things.get(nextThing++);
			if (thing.end < 0 || thing.end > t) enter(thing, t);
		}
		move(cursor);
	}

	/** Everything that happened in one tick: swings, hits, gear, who came and who went. */
	void happened(int t, boolean busy) {
		for (Map.Entry<UUID, Track> e : round.tracks.entrySet()) {
			Doll doll = dolls.get(e.getKey());
			Track track = e.getValue();
			int frame = frame(track, t);
			if (frame < 0) {
				if (doll.on && doll.falling == 0) fall(doll);
				continue;
			}
			if (doll.falling > 0) again(doll);
			boolean changed = !doll.on;
			while (doll.nextGear < track.gearTicks.size() && track.gearTicks.getInt(doll.nextGear) <= t) {
				doll.wears[track.gearSlots.getInt(doll.nextGear)] = doll.nextGear;
				doll.nextGear++;
				changed = true;
			}
			size(doll, track.size(t));
			if (changed) {
				if (!doll.on) pose(doll, track, t, true);
				dress(doll, track);
			}
			int flags = track.frames.getInt(frame + 6);
			// At high speed there are too many swings to show.
			if ((flags & Recording.SWING) != 0 && !busy) send(new ClientboundSwingAnimationPacket(doll.entity, InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT));
			if ((flags & Recording.HURT) != 0) send(new ClientboundHurtAnimationPacket(doll.entity));
		}
		while (nextThing < round.things.size() && round.things.get(nextThing).first <= t) {
			Thing thing = round.things.get(nextThing++);
			if (thing.end < 0 || thing.end > t) enter(thing, t);
		}
		for (Iterator<Prop> it = props.values().iterator(); it.hasNext();) {
			Prop prop = it.next();
			if (prop.thing.end < 0 || prop.thing.end > t) {
				int at = prop.thing.at(t) * Thing.MOVE;
				if (prop.thing.moves.getInt(at) != t || !(prop.entity instanceof LivingEntity living)) continue;
				int flags = prop.thing.moves.getInt(at + 6);
				if ((flags & Recording.SWING) != 0 && !busy) send(new ClientboundSwingAnimationPacket(living, InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT));
				if ((flags & Recording.HURT) != 0) send(new ClientboundHurtAnimationPacket(living));
				continue;
			}
			it.remove();
			send(new ClientboundRemoveEntitiesPacket(prop.entity.getId()));
		}
	}

	/** Everyone where they are now, also in between two ticks. */
	void move(double cursor) {
		for (Map.Entry<UUID, Track> e : round.tracks.entrySet()) {
			Doll doll = dolls.get(e.getKey());
			if (doll.on && doll.falling == 0 && frame(e.getValue(), (int) cursor) >= 0) pose(doll, e.getValue(), cursor, false);
		}
		for (Prop prop : props.values()) move(prop, cursor);
	}

	private static float turn(float a, float b, double part) {
		return a + (float) (Mth.wrapDegrees(b - a) * part);
	}

	private void pose(Doll doll, Track track, double cursor, boolean cut) {
		IntArrayList f = track.frames;
		int now = frame(track, (int) cursor), next = frame(track, (int) cursor + 1);
		if (now < 0) return;
		double part = cursor - Math.floor(cursor);
		Vec3 a = place(f, now), at = a;
		int to = now;
		if (next >= 0 && part > 0) {
			Vec3 b = place(f, next);
			// A respawn or a teleport is a jump, not a walk.
			if (a.distanceToSqr(b) <= 64) {
				at = a.lerp(b, part);
				to = next;
			}
		}
		LivingEntity entity = doll.entity;
		float yaw = turn(f.getInt(now + 3) / 100f, f.getInt(to + 3) / 100f, part), pitch = turn(f.getInt(now + 4) / 100f, f.getInt(to + 4) / 100f, part), head = turn(f.getInt(now + 5) / 100f, f.getInt(to + 5) / 100f, part);
		int how = f.getInt(now + 6);
		boolean far = cut || !doll.on || doll.at.distanceToSqr(at) > 64;
		boolean still = !far && doll.at.distanceToSqr(at) < 1.0E-7 && Math.abs(entity.getYRot() - yaw) < 0.05 && Math.abs(entity.getXRot() - pitch) < 0.05 && Math.abs(entity.getYHeadRot() - head) < 0.05;
		doll.at = at;
		entity.snapTo(at.x, at.y, at.z, yaw, pitch);
		entity.setYHeadRot(head);
		entity.setYBodyRot(yaw);
		entity.setOnGround((how & Recording.GROUND) != 0);
		entity.setShiftKeyDown((how & Recording.CROUCH) != 0);
		entity.setInvisible((how & Recording.UNSEEN) != 0);
		entity.setGlowingTag((how & Recording.GLOW) != 0);
		entity.setSharedFlagOnFire((how & Recording.BURN) != 0);
		entity.setPose((how & Recording.SLEEP) != 0 ? Pose.SLEEPING : (how & Recording.SPIN) != 0 ? Pose.SPIN_ATTACK : (how & Recording.GLIDE) != 0 ? Pose.FALL_FLYING : (how & Recording.SWIM) != 0 ? Pose.SWIMMING : (how & Recording.CROUCH) != 0 ? Pose.CROUCHING : Pose.STANDING);
		use(entity, how);
		name(doll, track, how >>> 16);
		if (far) cut(entity);
		else if (!still) send(ClientboundEntityPositionSyncPacket.of(entity));
		if (!still) send(new ClientboundRotateHeadPacket(entity, (byte) Math.floor(head * 256f / 360f)));
		data(entity);
		doll.on = true;
	}

	/**
	 * Puts something somewhere else at once. Close by, everyone's game would let it slide there. So it goes far away
	 * first, in the same moment, and nobody sees that.
	 */
	private void cut(Entity entity) {
		Vec3 at = entity.position();
		entity.setPos(at.x, at.y + 700, at.z);
		send(ClientboundEntityPositionSyncPacket.of(entity));
		entity.setPos(at.x, at.y, at.z);
		send(ClientboundEntityPositionSyncPacket.of(entity));
	}

	private void data(Entity entity) {
		List<SynchedEntityData.DataValue<?>> changed = entity.getEntityData().packDirty();
		if (changed != null) send(new ClientboundSetEntityDataPacket(entity.getId(), changed));
	}

	/** Drawing a bow, raising a shield, eating. */
	private static void use(LivingEntity entity, int how) {
		boolean uses = (how & Recording.USE) != 0;
		if (uses == entity.isUsingItem()) return;
		if (!uses) {
			entity.stopUsingItem();
			return;
		}
		InteractionHand hand = (how & Recording.USE_OFF) != 0 ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
		if (!entity.getItemInHand(hand).isEmpty()) entity.startUsingItem(hand);
	}

	private void name(Doll doll, Track track, int health) {
		int shown = hearts ? health : 0;
		if (shown == doll.health) return;
		doll.health = shown;
		MutableComponent name = Component.literal(rec.nameOf(doll.id));
		if (track.color >= 0) name.withColor(track.color);
		// One more than they had, so nothing at all means that nobody wrote it down.
		if (shown > 0) {
			int half = shown - 1;
			name = Component.empty().append(name).append(Component.literal("  " + (half + 1) / 2 + "\u2764").withStyle(half > 12 ? ChatFormatting.GREEN : half > 6 ? ChatFormatting.YELLOW : ChatFormatting.RED));
		}
		doll.entity.setCustomName(name);
	}

	private void size(Doll doll, int size) {
		if (doll.size == size) return;
		doll.size = size;
		AttributeInstance scale = doll.entity.getAttribute(Attributes.SCALE);
		if (scale == null) return;
		scale.setBaseValue(size / 1000.0);
		send(new ClientboundUpdateAttributesPacket(doll.entity.getId(), List.of(scale)));
	}

	/** Puts on what they had at this moment. */
	private void dress(Doll doll, Track track) {
		for (int s = 0; s < Recording.SLOTS.length; s++) doll.entity.setItemSlot(Recording.SLOTS[s], doll.wears[s] < 0 ? ItemStack.EMPTY : track.gearItems.get(doll.wears[s]));
		send(dressed(doll.entity));
		data(doll.entity);
	}

	private static ClientboundSetEquipmentPacket dressed(LivingEntity entity) {
		List<Pair<EquipmentSlot, ItemStack>> slots = new ArrayList<>();
		for (EquipmentSlot slot : Recording.SLOTS) slots.add(Pair.of(slot, entity.getItemBySlot(slot).copy()));
		return new ClientboundSetEquipmentPacket(entity.getId(), slots);
	}

	/** Out of sight, but still there. */
	private void away(Doll doll) {
		if (!doll.on) return;
		doll.on = false;
		doll.falling = 0;
		Vec3 up = wings();
		doll.at = up;
		doll.entity.snapTo(up.x, up.y, up.z, 0, 0);
		send(ClientboundEntityPositionSyncPacket.of(doll.entity));
	}

	/** Falls over the way anyone does who's knocked out, and is gone a second later. */
	private void fall(Doll doll) {
		doll.falling = 20;
		send(new ClientboundEntityEventPacket(doll.entity, (byte) 3));
	}

	/** Someone who fell over can't get up again. So a new one takes their place, up in the sky. */
	private void again(Doll doll) {
		send(new ClientboundRemoveEntitiesPacket(doll.entity.getId()));
		doll.falling = 0;
		doll.on = false;
		Vec3 up = wings();
		doll.at = up;
		doll.entity.snapTo(up.x, up.y, up.z, 0, 0);
		for (ServerPlayer p : watchers.get()) if (p.level() == level) introduce(p, doll.entity, 0);
	}

	/** Called every tick, also when it's paused. */
	void tick() {
		for (Doll doll : dolls.values()) if (doll.falling > 0 && --doll.falling == 0) again(doll);
	}

	// Things

	private void enter(Thing thing, int t) {
		if (thing.moves.isEmpty() || props.containsKey(thing)) return;
		Entity entity;
		try {
			entity = load(thing.tag.copy());
		} catch (RuntimeException e) {
			return;
		}
		if (entity == null) return;
		Prop prop = new Prop(thing, entity);
		int at = thing.at(t) * Thing.MOVE;
		Vec3 pos = place(thing.moves, at + 1);
		entity.snapTo(pos.x, pos.y, pos.z, thing.moves.getInt(at + 4) / 100f, thing.moves.getInt(at + 5) / 100f);
		entity.setYHeadRot(entity.getYRot());
		entity.getEntityData().packDirty();
		props.put(thing, prop);
		for (ServerPlayer p : watchers.get()) if (p.level() == level) introduce(p, entity, thing.data);
	}

	private void move(Prop prop, double cursor) {
		IntArrayList m = prop.thing.moves;
		int t = (int) cursor, index = prop.thing.at(t), at = index * Thing.MOVE;
		if (prop.entity instanceof PrimedTnt tnt) {
			// It counts down by itself in everyone's game, also while the replay stands still.
			int fuse = Math.max(3, prop.thing.data - (t - prop.thing.first));
			tnt.setFuse(fuse);
			tnt.getEntityData().packDirty();
			List<SynchedEntityData.DataValue<?>> values = tnt.getEntityData().getNonDefaultValues();
			if (values != null) send(new ClientboundSetEntityDataPacket(tnt.getId(), values));
		}
		boolean goes = index + 1 < prop.thing.count() && m.getInt(at + Thing.MOVE) == t + 1;
		if (!goes && prop.move == index) return;
		prop.move = goes ? -1 : index;
		Vec3 pos = place(m, at + 1);
		float yaw = m.getInt(at + 4) / 100f, pitch = m.getInt(at + 5) / 100f;
		double part = cursor - Math.floor(cursor);
		if (goes && part > 0) {
			Vec3 to = place(m, at + Thing.MOVE + 1);
			if (pos.distanceToSqr(to) <= 256) {
				pos = pos.lerp(to, part);
				yaw = turn(yaw, m.getInt(at + Thing.MOVE + 4) / 100f, part);
				pitch = turn(pitch, m.getInt(at + Thing.MOVE + 5) / 100f, part);
			}
		}
		prop.entity.snapTo(pos.x, pos.y, pos.z, yaw, pitch);
		prop.entity.setSharedFlagOnFire((m.getInt(at + 6) & Recording.BURN) != 0);
		send(ClientboundEntityPositionSyncPacket.of(prop.entity));
		if (prop.entity instanceof LivingEntity) send(new ClientboundRotateHeadPacket(prop.entity, (byte) Math.floor(yaw * 256f / 360f)));
		data(prop.entity);
	}

	private void clearProps() {
		if (props.isEmpty()) return;
		IntArrayList ids = new IntArrayList();
		for (Prop prop : props.values()) ids.add(prop.entity.getId());
		props.clear();
		send(new ClientboundRemoveEntitiesPacket(ids.toIntArray()));
	}

	/** Anything close to here that isn't a player, such as the boss. For the camera. */
	Vec3 biggestThing(double cursor) {
		Prop best = null;
		for (Prop prop : props.values()) if (prop.entity instanceof LivingEntity living && (best == null || living.getBbHeight() > best.entity.getBbHeight())) best = prop;
		return best == null || best.entity.getBbHeight() < 2.5 ? null : best.entity.position();
	}

	BlockPos center() {
		return round.center;
	}
}
