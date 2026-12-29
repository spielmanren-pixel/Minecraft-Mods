package dev.matchpoint;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Floating words, blocks and statues. They're the game's own, so everyone sees them without the mod. Nothing can hit them. */
final class Displays {
	private Displays() {
	}

	/** Words in the air that always face whoever looks. Null when the game won't make them. */
	static Entity text(ServerLevel level, Vec3 at, Component text, float size) {
		return add(level, words(at, text, size));
	}

	/** The same, not in the world yet. */
	static CompoundTag words(Vec3 at, Component text, float size) {
		CompoundTag tag = tag("text_display", at);
		tag.store("text", ComponentSerialization.CODEC, text);
		tag.putString("billboard", "center");
		tag.putInt("background", 0x50000000);
		tag.putInt("line_width", 260);
		tag.putFloat("view_range", 2);
		tag.put("transformation", shape(0, 0, 0, size, size, size));
		return tag;
	}

	/** Other words on something that already hangs there. A new one would blink every time. */
	static void say(Entity words, Component text) {
		var values = words.getEntityData().getNonDefaultValues();
		if (values != null) for (var value : values) if (value.value() instanceof Component) put(words, value, text);
	}

	@SuppressWarnings("unchecked")
	private static <T> void put(Entity on, net.minecraft.network.syncher.SynchedEntityData.DataValue<T> value, Object now) {
		on.getEntityData().set(new net.minecraft.network.syncher.EntityDataAccessor<T>(value.id(), value.serializer()), (T) now);
	}

	/** A block that isn't really there. The middle of its bottom is at this spot. */
	static Entity block(ServerLevel level, Vec3 at, BlockState state, float size) {
		CompoundTag tag = tag("block_display", at);
		tag.store("block_state", BlockState.CODEC, state);
		tag.putInt("teleport_duration", 2);
		tag.put("transformation", shape(-size / 2, 0, -size / 2, size, size, size));
		return add(level, tag);
	}

	/** Something someone threw, always seen from the front. */
	static Entity item(ServerLevel level, Vec3 at, net.minecraft.world.item.ItemStack stack, float size) {
		CompoundTag tag = tag("item_display", at);
		tag.store("item", net.minecraft.world.item.ItemStack.CODEC, level.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE), stack);
		tag.putInt("teleport_duration", 1);
		tag.putString("billboard", "center");
		tag.put("transformation", shape(0, 0, 0, size, size, size));
		return add(level, tag);
	}

	/** Someone's statue, with their own skin. */
	static Entity statue(ServerLevel level, Vec3 at, float yaw, ServerPlayer who, float size) {
		Entity made = add(level, figure(at, yaw, who));
		if (made == null) return null;
		made.setCustomName(Component.literal(who.getPlainTextName()));
		made.setYHeadRot(yaw);
		if (size != 1 && made instanceof net.minecraft.world.entity.LivingEntity living && living.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE) != null)
			living.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE).setBaseValue(size);
		return made;
	}

	private static CompoundTag figure(Vec3 at, float yaw, ServerPlayer who) {
		CompoundTag tag = tag("mannequin", at);
		tag.put("profile", Replays.profile(who));
		tag.putBoolean("hide_description", true);
		tag.putBoolean("NoGravity", true);
		tag.putBoolean("Silent", true);
		tag.putBoolean("Invulnerable", true);
		tag.putBoolean("immovable", true);
		tag.put("Rotation", floats(yaw, 0));
		return tag;
	}

	/** Someone lying on the ground. */
	static Entity body(ServerLevel level, Vec3 at, float yaw, ServerPlayer who) {
		CompoundTag tag = figure(at, yaw, who);
		tag.putString("pose", "sleeping");
		return add(level, tag);
	}

	private static CompoundTag tag(String id, Vec3 at) {
		CompoundTag tag = new CompoundTag();
		tag.putString("id", "minecraft:" + id);
		tag.store("Pos", Vec3.CODEC, at);
		return tag;
	}

	private static ListTag floats(float... values) {
		ListTag list = new ListTag();
		for (float value : values) list.add(FloatTag.valueOf(value));
		return list;
	}

	private static CompoundTag shape(float x, float y, float z, float sx, float sy, float sz) {
		CompoundTag shape = new CompoundTag();
		shape.put("translation", floats(x, y, z));
		shape.put("scale", floats(sx, sy, sz));
		shape.put("left_rotation", floats(0, 0, 0, 1));
		shape.put("right_rotation", floats(0, 0, 0, 1));
		return shape;
	}

	/** Belongs to the round, so putting the world back takes it away. */
	private static Entity add(ServerLevel level, CompoundTag tag) {
		Entity made = EntityType.loadEntityRecursive(tag, level, new EntitySpawnRequest(EntitySpawnReason.TRIGGERED, false), e -> e);
		if (made == null || !level.addFreshEntity(made)) return null;
		return made;
	}

	static void remove(Entity made) {
		if (made != null && !made.isRemoved()) made.discard();
	}
}
