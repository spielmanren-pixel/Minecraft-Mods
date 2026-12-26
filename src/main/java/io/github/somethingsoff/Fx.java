package io.github.somethingsoff;

import com.mojang.datafixers.util.Pair;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.AdvancementRequirements;
import net.minecraft.advancements.AdvancementRewards;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.*;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.clock.ClockNetworkState;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PositionPath;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

/** The tricks themselves. Nearly all are messages to one player's game, so nobody else sees them and the world is untouched. */
public final class Fx {
	private Fx() {
	}

	public static void send(ServerPlayer p, Packet<?> packet) {
		p.connection.send(packet);
	}

	public static Block block(String id) {
		return Library.find(BuiltInRegistries.BLOCK.getOptional(Identifier.parse(id)), net.minecraft.world.level.block.Blocks.STONE, "block " + id);
	}

	public static Item item(String id) {
		return Library.find(BuiltInRegistries.ITEM.getOptional(Identifier.parse(id)), net.minecraft.world.item.Items.STICK, "item " + id);
	}

	public static Holder<SoundEvent> sound(String id) {
		return Library.find(BuiltInRegistries.SOUND_EVENT.get(Identifier.parse(id)), net.minecraft.core.Holder.direct(net.minecraft.sounds.SoundEvents.CHICKEN_EGG), "sound " + id);
	}

	@SuppressWarnings("unchecked")
	public static <T extends Entity> EntityType<T> mob(String id) {
		return (EntityType<T>) Library.<EntityType<?>>find(BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.parse(id)), Fx.fallbackMob(), "mob " + id);
	}

	private static EntityType<?> fallbackMob() {
		return BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("pig"));
	}

	/** Only the simple kind, which don't need a colour or a block. */
	public static ParticleOptions particle(String id) {
		return Library.find(BuiltInRegistries.PARTICLE_TYPE.getOptional(Identifier.parse(id)).filter(t -> t instanceof ParticleOptions).map(t -> (ParticleOptions) t),
				net.minecraft.core.particles.ParticleTypes.POOF, "simple particle " + id);
	}

	// ---- sound and particles

	public static void play(ServerPlayer p, String id, Vec3 at, float volume, float pitch) {
		send(p, new ClientboundSoundPacket(sound(id), SoundSource.NEUTRAL, at.x, at.y, at.z, volume, pitch, p.getRandom().nextLong()));
	}

	public static void puff(ServerPlayer p, ParticleOptions what, Vec3 at, double spread, int count) {
		send(p, new ClientboundLevelParticlesPacket(what, false, true, at.x, at.y, at.z, (float) spread, (float) spread, (float) spread, 0, count));
	}

	// ---- blocks only they can see

	/** Shows a different block until they come close or time runs out. */
	public static void fakeBlock(Ctx c, BlockPos pos, BlockState fake, int ticks, boolean untilClose) {
		send(c.p, new ClientboundBlockUpdatePacket(pos, fake));
		var level = c.level;
		c.undo(ticks, n -> {
			if (n.level == level) {
				send(n.p, new ClientboundBlockUpdatePacket(n.level, pos));
			}
		});
		if (untilClose) {
			c.repeat(5, ticks, n -> {
				if (n.level != level) {
					return false;
				}
				if (n.p.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) < 9) {
					send(n.p, new ClientboundBlockUpdatePacket(n.level, pos));
					return false;
				}
				return true;
			});
		}
	}

	// ---- items that aren't what they say

	/** Makes a hotbar item look different for a while. The real item is never touched. */
	public static boolean fakeItem(Ctx c, int slot, int ticks, UnaryOperator<ItemStack> change) {
		// In creative the game sends slots back to us, which would make the fake real.
		if (c.p.hasInfiniteMaterials()) {
			return false;
		}
		ItemStack fake = change.apply(c.p.getInventory().getItem(slot).copy());
		if (fake == null || ItemStack.matches(fake, c.p.getInventory().getItem(slot))) {
			return false;
		}
		send(c.p, new ClientboundSetPlayerInventoryPacket(slot, fake));
		c.undo(ticks, n -> realItem(n.p, slot));
		return true;
	}

	public static void realItem(ServerPlayer p, int slot) {
		send(p, new ClientboundSetPlayerInventoryPacket(slot, p.getInventory().getItem(slot).copy()));
	}

	// ---- mobs

	/** Something that isn't there. Only {@code c.p} sees it. */
	public static Entity ghost(Ctx c, EntityType<?> type, Vec3 at, int ticks, double vanishWithin, boolean stares, Consumer<Entity> setup) {
		Entity e = type.create(c.level, EntitySpawnReason.COMMAND);
		if (e == null) {
			return null;
		}
		e.setPos(at);
		if (stares) {
			face(e, c.p.getEyePosition());
		} else {
			e.setYRot(c.rnd.nextFloat() * 360);
			e.setYHeadRot(e.getYRot());
		}
		setup.accept(e);
		appear(c, e);
		c.undo(ticks, n -> send(n.p, new ClientboundRemoveEntitiesPacket(e.getId())));
		c.repeat(3, ticks, n -> {
			double away = n.p.position().distanceTo(e.position());
			// Goes when their back is turned if possible, or when they get really close.
			if (away < vanishWithin * 0.6 || away < vanishWithin && !n.looking(e.position())) {
				send(n.p, new ClientboundRemoveEntitiesPacket(e.getId()));
				return false;
			}
			if (e instanceof LivingEntity && stares) {
				face(e, n.p.getEyePosition());
				turn(n.p, e);
			}
			return true;
		});
		return e;
	}

	/** Shows them something that only exists for them. */
	private static void appear(Ctx c, Entity e) {
		Vec3 at = e.position();
		send(c.p, new ClientboundAddEntityPacket(e.getId(), e.getUUID(), at.x, at.y, at.z, e.getXRot(), e.getYRot(), e.getType(), 0, Vec3.ZERO, e.getYHeadRot()));
		var data = e.getEntityData().getNonDefaultValues();
		if (data != null) {
			send(c.p, new ClientboundSetEntityDataPacket(e.getId(), data));
		}
		if (e instanceof LivingEntity living) {
			send(c.p, new ClientboundUpdateAttributesPacket(e.getId(), living.getAttributes().getSyncableAttributes()));
			List<Pair<EquipmentSlot, ItemStack>> worn = new ArrayList<>();
			for (EquipmentSlot slot : EquipmentSlot.VALUES) {
				if (!living.getItemBySlot(slot).isEmpty()) {
					worn.add(Pair.of(slot, living.getItemBySlot(slot)));
				}
			}
			if (!worn.isEmpty()) {
				send(c.p, new ClientboundSetEquipmentPacket(e.getId(), worn));
			}
		}
	}

	/** Takes a ghost away early. */
	public static void gone(ServerPlayer p, Entity e) {
		send(p, new ClientboundRemoveEntitiesPacket(e.getId()));
	}

	/** Hides a real mob from one person. It carries on as normal for everybody else. */
	public static void hide(Ctx c, Entity real, int ticks) {
		gone(c.p, real);
		c.undo(ticks, n -> unhide(n.p, real));
	}

	public static void unhide(ServerPlayer p, Entity real) {
		if (!real.isRemoved() && real.level() == p.level()) {
			var tracked = p.level().getChunkSource().chunkMap.entityMap.get(real.getId());
			if (tracked != null) {
				gone(p, real);
				tracked.serverEntity.sendPairingData(p, packet -> send(p, packet));
			}
		}
	}

	/** Tells them about whatever has changed on a ghost since last time. */
	public static void update(ServerPlayer p, Entity e) {
		var changed = e.getEntityData().packDirty();
		if (changed != null) {
			send(p, new ClientboundSetEntityDataPacket(e.getId(), changed));
		}
	}

	/** Turns a real mob's head for one person. The next time it really moves its head it's right again. */
	public static void headTo(ServerPlayer p, Entity real, Vec3 at) {
		Vec3 d = at.subtract(real.getEyePosition());
		send(p, new ClientboundRotateHeadPacket(real, (byte) (Math.toDegrees(Math.atan2(-d.x, d.z)) * 256 / 360)));
	}

	// ---- time

	/** How fast the game runs on their computer. 20 is normal. Frozen stops everything but people. */
	public static void pace(ServerPlayer p, float rate, boolean frozen) {
		send(p, new ClientboundTickingStatePacket(rate, frozen));
	}

	public static void realPace(ServerPlayer p) {
		send(p, ClientboundTickingStatePacket.from(p.level().getServer().tickRateManager()));
	}

	/** Something right behind them, keeping up if they walk on, until they turn round and catch a glimpse of it. */
	public static boolean lurk(Ctx c, EntityType<?> type, int linger, Consumer<Entity> setup) {
		Vec3 at = c.standing(180, 25, 4, 7);
		Entity e = at == null ? null : ghost(c, type, at, 1200, 0, true, setup);
		if (e == null) {
			return false;
		}
		int[] time = {0};
		c.repeat(1, 1200, n -> {
			if (n.inView(e.position().add(0, e.getBbHeight() / 2, 0))) {
				n.later(linger, m -> send(m.p, new ClientboundRemoveEntitiesPacket(e.getId())));
				return false;
			}
			if (++time[0] % 20 == 0 && n.p.position().distanceTo(e.position()) > 9) {
				Vec3 next = n.standing(180, 25, 4, 7);
				if (next != null) {
					moveTo(n.p, e, next);
				}
			}
			return true;
		});
		return true;
	}

	/** Moves a ghost along a path, one spot every {@code period} ticks. {@code backwards} makes it moonwalk. */
	public static void walk(Ctx c, Entity e, List<Vec3> path, int period, boolean backwards) {
		for (int i = 0; i < path.size(); i++) {
			Vec3 at = path.get(i);
			Vec3 way = i + 1 < path.size() ? path.get(i + 1).subtract(at) : Vec3.ZERO;
			c.later(1 + i * period, n -> {
				if (way.horizontalDistanceSqr() > 0.0001) {
					float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z)) + (backwards ? 180 : 0);
					e.setYRot(yaw);
					e.setYHeadRot(yaw);
					e.setXRot(0);
				}
				moveTo(n.p, e, at);
			});
		}
	}

	public static void moveTo(ServerPlayer p, Entity e, Vec3 at) {
		e.setPos(at);
		e.setOnGround(true);
		send(p, ClientboundEntityPositionSyncPacket.of(e, PositionPath.of(at)));
		send(p, new ClientboundRotateHeadPacket(e, (byte) (e.getYHeadRot() * 256 / 360)));
	}

	public static void turn(ServerPlayer p, Entity e) {
		send(p, new ClientboundRotateHeadPacket(e, (byte) (e.getYHeadRot() * 256 / 360)));
		send(p, new ClientboundMoveEntityPacket.Rot(e.getId(), (byte) (e.getYRot() * 256 / 360), (byte) (e.getXRot() * 256 / 360), true));
	}

	public static void face(Entity e, Vec3 at) {
		Vec3 d = at.subtract(e.getEyePosition());
		float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
		e.setYRot(yaw);
		e.setYHeadRot(yaw);
		e.setXRot((float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
	}

	/** A lookalike of a player, wearing and holding what they have now. */
	public static void lookLike(Entity e, ServerPlayer who) {
		if (e instanceof Mannequin m) {
			m.setProfile(ResolvableProfile.createResolved(who.getGameProfile()));
			m.setHideDescription(true);
			m.setCustomName(who.getName());
			for (EquipmentSlot slot : EquipmentSlot.VALUES) {
				m.setItemSlot(slot, who.getItemBySlot(slot).copy());
			}
		}
	}

	/** Changes how a real mob or player looks to one person. */
	public static boolean disguise(Ctx c, Entity real, int ticks, Consumer<Entity> change) {
		Entity base = real.getType().create(c.level, EntitySpawnReason.COMMAND);
		Entity made = real.getType().create(c.level, EntitySpawnReason.COMMAND);
		if (base == null || made == null) {
			return false;
		}
		// Sheep start out white, so without this a blue one could never be made to look white.
		for (Entity copy : new Entity[]{base, made}) {
			if (real instanceof Sheep sheep && copy instanceof Sheep same) {
				same.setColor(sheep.getColor());
				same.setSheared(sheep.isSheared());
			}
		}
		change.accept(made);
		List<SynchedEntityData.DataValue<?>> show = new ArrayList<>();
		List<Integer> ids = new ArrayList<>();
		var before = base.getEntityData().itemsById;
		var after = made.getEntityData().itemsById;
		for (int i = 0; i < after.length; i++) {
			if (!after[i].getValue().equals(before[i].getValue())) {
				show.add(after[i].value());
				ids.add(i);
			}
		}
		// It already looks like that.
		if (ids.stream().allMatch(i -> real.getEntityData().itemsById[i].getValue().equals(after[i].getValue()))) {
			return false;
		}
		send(c.p, new ClientboundSetEntityDataPacket(real.getId(), show));
		c.undo(ticks, n -> {
			if (!real.isRemoved()) {
				List<SynchedEntityData.DataValue<?>> truth = new ArrayList<>();
				ids.forEach(i -> truth.add(real.getEntityData().itemsById[i].value()));
				send(n.p, new ClientboundSetEntityDataPacket(real.getId(), truth));
			}
		});
		return true;
	}

	/** Makes something look bigger or smaller to one person. */
	public static void fakeScale(Ctx c, LivingEntity real, double scale, int ticks) {
		AttributeInstance size = new AttributeInstance(Attributes.SCALE, a -> {
		});
		size.setBaseValue(scale);
		send(c.p, new ClientboundUpdateAttributesPacket(real.getId(), List.of(size)));
		c.undo(ticks, n -> {
			AttributeInstance truth = real.getAttribute(Attributes.SCALE);
			if (truth != null) {
				send(n.p, new ClientboundUpdateAttributesPacket(real.getId(), List.of(truth)));
			}
		});
	}

	public static void fakeWear(Ctx c, LivingEntity real, EquipmentSlot slot, ItemStack stack, int ticks) {
		send(c.p, new ClientboundSetEquipmentPacket(real.getId(), List.of(Pair.of(slot, stack))));
		c.undo(ticks, n -> send(n.p, new ClientboundSetEquipmentPacket(real.getId(), List.of(Pair.of(slot, real.getItemBySlot(slot).copy())))));
	}

	// ---- their body

	/** A temporary nudge to a stat. It isn't saved, so leaving or dying clears it too. */
	public static boolean stat(Ctx c, Holder<Attribute> what, double amount, AttributeModifier.Operation how, int ticks) {
		AttributeInstance stat = c.p.getAttribute(what);
		if (stat == null) {
			return false;
		}
		Safe.fall(c.p, ticks + 200);
		Identifier id = SomethingsOff.id("nudge");
		stat.addOrUpdateTransientModifier(new AttributeModifier(id, amount, how));
		c.undo(ticks, n -> {
			AttributeInstance now = n.p.getAttribute(what);
			if (now != null) {
				now.removeModifier(id);
			}
		});
		return true;
	}

	/** A push. Skipped near ledges, lava and the like. */
	public static void shove(ServerPlayer p, double x, double y, double z) {
		if (!Safe.footing(new Ctx(p))) {
			return;
		}
		Safe.fall(p, 200);
		p.setDeltaMovement(p.getDeltaMovement().add(x, y, z));
		send(p, new ClientboundSetEntityMotionPacket(p));
	}

	/** Points their view exactly this way. */
	public static void look(ServerPlayer p, float yaw, float pitch) {
		send(p, new ClientboundPlayerRotationPacket(yaw, false, Math.clamp(pitch, -90, 90), false));
	}

	/** Moves their view by this much, on top of what their mouse is doing. */
	public static void nudge(ServerPlayer p, float yaw, float pitch) {
		send(p, new ClientboundPlayerRotationPacket(yaw, true, pitch, true));
	}

	public static void health(ServerPlayer p, float health, int food) {
		send(p, new ClientboundSetHealthPacket(health, food, p.getFoodData().getSaturationLevel()));
	}

	public static void realHealth(ServerPlayer p) {
		health(p, p.getHealth(), p.getFoodData().getFoodLevel());
	}

	public static void realXp(ServerPlayer p) {
		send(p, new ClientboundSetExperiencePacket(p.experienceProgress, p.totalExperience, p.experienceLevel));
	}

	// ---- words

	public static void chat(ServerPlayer p, Component text) {
		send(p, new ClientboundSystemChatPacket(text, false));
	}

	public static void hint(ServerPlayer p, Component text) {
		send(p, new ClientboundSystemChatPacket(text, true));
	}

	public static void title(ServerPlayer p, Component big, Component small, int stay) {
		send(p, new ClientboundSetTitlesAnimationPacket(5, stay, 15));
		send(p, new ClientboundSetSubtitleTextPacket(small));
		send(p, new ClientboundSetTitleTextPacket(big));
	}

	/** Pops up an advancement that doesn't exist, then forgets it. */
	public static void toast(Ctx c, Item icon, String title, AdvancementType type) {
		Identifier id = SomethingsOff.id("toast");
		var needs = new AdvancementRequirements(List.of(List.of("x")));
		var display = new DisplayInfo(ItemStackTemplate.fromNonEmptyStack(new ItemStack(icon)), Component.literal(title), Component.empty(),
				Optional.empty(), type, true, false, true);
		var made = new AdvancementHolder(id, new Advancement(Optional.empty(), Optional.of(display), AdvancementRewards.EMPTY, Map.of(), needs, false));
		var progress = new AdvancementProgress();
		progress.update(needs);
		progress.grantProgress("x");
		send(c.p, new ClientboundUpdateAdvancementsPacket(false, List.of(new ClientboundUpdateAdvancementsPacket.PositionedAdvancement(made, 0, 0)),
				Set.of(), Map.of(id, progress), true));
		c.undo(100, n -> send(n.p, new ClientboundUpdateAdvancementsPacket(false, List.of(), Set.of(id), Map.of(), false)));
	}

	// ---- sky

	public static void sky(ServerPlayer p, long offset) {
		var server = p.level().getServer();
		var clock = server.registryAccess().getOrThrow(WorldClocks.OVERWORLD);
		long real = server.clockManager().getInstance(clock).totalTicks();
		send(p, new ClientboundSetTimePacket(server.overworld().getGameTime(), Map.of(clock, new ClockNetworkState(Math.max(0, real + offset), 0, 1))));
	}

	public static void realSky(ServerPlayer p) {
		send(p, p.level().getServer().clockManager().createFullSyncPacket());
	}

	public static void rain(ServerPlayer p, float rain, float thunder) {
		send(p, new ClientboundGameEventPacket(rain > 0 ? ClientboundGameEventPacket.START_RAINING : ClientboundGameEventPacket.STOP_RAINING, 0));
		send(p, new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, rain));
		send(p, new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, thunder));
	}

	public static void realRain(ServerPlayer p) {
		rain(p, p.level().isRaining() ? p.level().getRainLevel(1) : 0, p.level().getThunderLevel(1));
	}

	public static ItemStack named(ItemStack stack, String name) {
		stack.set(DataComponents.ITEM_NAME, Component.literal(name));
		return stack;
	}
}
