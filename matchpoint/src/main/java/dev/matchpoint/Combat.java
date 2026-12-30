package dev.matchpoint;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEgg;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BlocksAttacks;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.UseCooldown;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Fighting the way it was in 1.8.9, for rounds that ask for it: no waiting between hits, blocking with a sword, every
 * hit lifts whoever is in the air, and rods, snowballs and eggs push. All of it happens on the server and with the
 * game's own parts, so it works for everyone, with or without the mod.
 */
final class Combat {
	private static final Identifier SPEED = Matchpoint.id("old_speed"), TOUGH = Matchpoint.id("old_armor"), MELEE = Matchpoint.id("melee"), KNOCK = Matchpoint.id("knockback"), REACH = Matchpoint.id("reach_more");
	private static final Identifier BASE = Identifier.withDefaultNamespace("base_attack_damage");
	/** Half of every hit, from any side, for as long as they hold it up. */
	private static final BlocksAttacks BLOCK = new BlocksAttacks(0, 0, List.of(new BlocksAttacks.DamageReduction(180, Optional.empty(), -0.5f, 0.5f)), new BlocksAttacks.ItemDamageFunction(Float.MAX_VALUE, 0, 0), Optional.empty(), Optional.empty(), Optional.empty());

	private final Game game;
	/** Ticks since each of them last healed by themselves. */
	private final Map<UUID, Integer> healing = new HashMap<>();

	Combat(Game game) {
		this.game = game;
	}

	boolean on() {
		return (game.phase().running() || game.phase() == Phase.LOBBY) && game.settings.oldCombat();
	}

	/** Whether these two fight the old way now. */
	boolean between(Entity a, Entity b) {
		if (game.phase() == Phase.LOBBY) return game.settings.oldCombat() && game.lobby.ring.fights(a) && (b == null || game.lobby.ring.fights(b));
		return game.phase() == Phase.FIGHT && game.settings.oldCombat() && a instanceof ServerPlayer p && game.contestants.containsKey(p.getUUID()) && (b == null || !(b instanceof ServerPlayer q) || game.contestants.containsKey(q.getUUID()));
	}

	void prepare(ServerPlayer p) {
		boolean old = game.settings.oldCombat();
		Game.setModifier(p, Attributes.ATTACK_SPEED, SPEED, old ? 1000 : 0, AttributeModifier.Operation.ADD_VALUE);
		// Armor back then took off the same share of every hit, however hard it was. This comes as close as the game lets it.
		Game.setModifier(p, Attributes.ARMOR_TOUGHNESS, TOUGH, old ? 20 : 0, AttributeModifier.Operation.ADD_VALUE);
		Settings s = game.settings;
		Game.setModifier(p, Attributes.ATTACK_DAMAGE, MELEE, s.meleePercent / 100.0 - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		Game.setModifier(p, Attributes.KNOCKBACK_RESISTANCE, KNOCK, s.knockback == Settings.Knockback.NONE ? 1 : s.knockback == Settings.Knockback.LESS ? 0.5 : 0, AttributeModifier.Operation.ADD_VALUE);
		Game.setModifier(p, Attributes.ATTACK_KNOCKBACK, KNOCK, s.knockback == Settings.Knockback.MORE ? 1 : s.knockback == Settings.Knockback.HUGE ? 3 : 0, AttributeModifier.Operation.ADD_VALUE);
		Game.setModifier(p, Attributes.ENTITY_INTERACTION_RANGE, REACH, s.reachMore / 10.0, AttributeModifier.Operation.ADD_VALUE);
		if (s.goldenHearts > 0) p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, -1, (s.goldenHearts + 1) / 2 - 1, false, false, false));
		if (changesItems()) outfit(p);
	}

	/** Whether anything about items is different from how the game has it. */
	private boolean changesItems() {
		Settings s = game.settings;
		return s.oldCombat() || !s.shields || !s.totems || s.pearlSeconds > 0 || s.appleSeconds > 0;
	}

	void clear(ServerPlayer p) {
		Game.setModifier(p, Attributes.ATTACK_DAMAGE, MELEE, 0, AttributeModifier.Operation.ADD_VALUE);
		Game.setModifier(p, Attributes.KNOCKBACK_RESISTANCE, KNOCK, 0, AttributeModifier.Operation.ADD_VALUE);
		Game.setModifier(p, Attributes.ATTACK_KNOCKBACK, KNOCK, 0, AttributeModifier.Operation.ADD_VALUE);
		Game.setModifier(p, Attributes.ENTITY_INTERACTION_RANGE, REACH, 0, AttributeModifier.Operation.ADD_VALUE);
		Game.setModifier(p, Attributes.ATTACK_SPEED, SPEED, 0, AttributeModifier.Operation.ADD_VALUE);
		Game.setModifier(p, Attributes.ARMOR_TOUGHNESS, TOUGH, 0, AttributeModifier.Operation.ADD_VALUE);
		healing.remove(p.getUUID());
		if (!changesItems() || !game.contestants.containsKey(p.getUUID())) return;
		for (int i = 0; i < p.getInventory().getContainerSize(); i++) today(p.getInventory().getItem(i));
	}

	void tick() {
		boolean old = game.settings.oldCombat(), items = changesItems() && game.clock % 5 == 0;
		if (!old && !items) return;
		game.eachFighter((c, p) -> {
			if (!p.isAlive()) return;
			if (items) outfit(p);
			if (old) heal(p);
		});
	}

	/** Half a heart every four seconds with a good meal in your stomach, and nothing faster. */
	private void heal(ServerPlayer p) {
		boolean may = game.settings.naturalRegen && !game.inSuddenDeath() && p.getHealth() < p.getMaxHealth() && p.getFoodData().getFoodLevel() >= 18;
		int waited = may ? healing.merge(p.getUUID(), 1, Integer::sum) : 0;
		if (!may) healing.remove(p.getUUID());
		if (waited < 80) return;
		healing.remove(p.getUUID());
		p.heal(1);
		if (game.settings.hunger) p.getFoodData().addExhaustion(3);
	}

	// Weapons

	private static final Map<String, Integer> MATERIAL = Map.of("wooden", 0, "golden", 0, "stone", 1, "copper", 1, "iron", 2, "diamond", 3, "netherite", 4);

	/** What a weapon did in 1.8.9 on top of a fist, or -1 for anything that isn't one. */
	static int damage(String id) {
		int cut = id.indexOf('_');
		if (cut < 0) return -1;
		Integer of = MATERIAL.get(id.substring(0, cut));
		if (of == null) return -1;
		return switch (id.substring(cut + 1)) {
			case "sword" -> 4 + of;
			case "axe" -> 3 + of;
			case "pickaxe" -> 2 + of;
			case "shovel" -> 1 + of;
			default -> -1;
		};
	}

	private void outfit(ServerPlayer p) {
		Inventory bag = p.getInventory();
		Settings s = game.settings;
		for (int i = 0; i < bag.getContainerSize(); i++) {
			ItemStack stack = bag.getItem(i);
			if (stack.isEmpty()) continue;
			if (s.oldCombat()) older(p, stack);
			if ((!s.shields || s.oldCombat()) && stack.is(Items.SHIELD)) without(stack, DataComponents.BLOCKS_ATTACKS);
			if (!s.totems) without(stack, DataComponents.DEATH_PROTECTION);
			if (s.pearlSeconds > 0 && stack.is(Items.ENDER_PEARL)) waits(stack, s.pearlSeconds, "pearl");
			if (s.appleSeconds > 0 && (stack.is(Items.GOLDEN_APPLE) || stack.is(Items.ENCHANTED_GOLDEN_APPLE))) waits(stack, s.appleSeconds, "apple");
		}
	}

	private static void without(ItemStack stack, net.minecraft.core.component.DataComponentType<?> what) {
		if (stack.has(what)) stack.remove(what);
	}

	private static void waits(ItemStack stack, int seconds, String group) {
		UseCooldown now = stack.get(DataComponents.USE_COOLDOWN);
		if (now == null || now.seconds() != seconds) stack.set(DataComponents.USE_COOLDOWN, new UseCooldown(seconds, Optional.of(Matchpoint.id(group))));
	}

	private static void older(ServerPlayer p, ItemStack stack) {
		String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		int damage = damage(id);
		if (damage < 0) return;
		if (id.endsWith("_sword") && !stack.has(DataComponents.BLOCKS_ATTACKS)) stack.set(DataComponents.BLOCKS_ATTACKS, BLOCK);
		int sharp = EnchantmentHelper.getItemEnchantmentLevel(p.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS), stack);
		// Sharpness was worth more: one and a quarter for every level.
		double wanted = damage + (sharp > 0 ? 1.25 * sharp - (0.5 * sharp + 0.5) : 0);
		ItemAttributeModifiers now = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
		List<ItemAttributeModifiers.Entry> all = new ArrayList<>();
		for (ItemAttributeModifiers.Entry e : now.modifiers()) {
			if (!e.modifier().id().equals(BASE)) all.add(e);
			else if (e.modifier().amount() == wanted) return;
		}
		all.add(new ItemAttributeModifiers.Entry(Attributes.ATTACK_DAMAGE, new AttributeModifier(BASE, wanted, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND));
		stack.set(DataComponents.ATTRIBUTE_MODIFIERS, new ItemAttributeModifiers(all));
	}

	private static <T> void usual(ItemStack stack, net.minecraft.core.component.DataComponentType<T> what) {
		T usual = stack.getItem().components().get(what);
		if (usual == null) stack.remove(what);
		else stack.set(what, usual);
	}

	/** Makes an item what it is today again, for whoever keeps it. */
	static void today(ItemStack stack) {
		if (stack.isEmpty()) return;
		String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		if (stack.is(Items.SHIELD) || id.endsWith("_sword")) usual(stack, DataComponents.BLOCKS_ATTACKS);
		if (stack.is(Items.TOTEM_OF_UNDYING)) usual(stack, DataComponents.DEATH_PROTECTION);
		if (stack.is(Items.ENDER_PEARL) || stack.is(Items.GOLDEN_APPLE) || stack.is(Items.ENCHANTED_GOLDEN_APPLE)) usual(stack, DataComponents.USE_COOLDOWN);
		ItemAttributeModifiers usual = damage(id) < 0 ? null : stack.getItem().components().get(DataComponents.ATTRIBUTE_MODIFIERS);
		if (usual != null) stack.set(DataComponents.ATTRIBUTE_MODIFIERS, usual);
	}

	// Hits

	/** Every hit lifts them, also when they're in the air already. That's what makes combos. */
	void onHurt(ServerPlayer victim, ServerPlayer attacker) {
		if (!between(victim, attacker) || victim.onGround()) return;
		Vec3 speed = victim.getDeltaMovement();
		victim.setDeltaMovement(speed.x, Math.min(0.4, speed.y / 2 + 0.4), speed.z);
		victim.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(victim));
	}

	/** Falling, and nothing else about it: running didn't matter. */
	boolean critical(ServerPlayer p, Entity target) {
		return target instanceof LivingEntity && p.fallDistance > 0 && !p.onGround() && !p.onClimbable() && !p.isInWater() && !p.hasEffect(MobEffects.BLINDNESS) && !p.isPassenger();
	}

	/** Rods, snowballs and eggs don't hurt, but they push like a hit does. */
	void onProjectile(Projectile what, HitResult hit) {
		if (game.phase() != Phase.FIGHT && game.phase() != Phase.LOBBY) return;
		if (what instanceof AbstractArrow arrow && what.getOwner() instanceof ServerPlayer by && game.contestants.containsKey(by.getUUID())) {
			// To the head: half more, and a sound for whoever shot it.
			boolean head = game.settings.headshots && hit instanceof EntityHitResult e && e.getEntity() instanceof ServerPlayer victim && victim != by && hit.getLocation().y > victim.getEyeY() - 0.3;
			if (game.settings.arrowPercent != 100 || head) arrow.setBaseDamage(2 * game.settings.arrowPercent / 100.0 * (head ? 1.5 : 1));
			if (head) {
				game.flash(by, net.minecraft.network.chat.Component.literal("Headshot!").withStyle(net.minecraft.ChatFormatting.GOLD, net.minecraft.ChatFormatting.BOLD));
				Game.soundFor(by, net.minecraft.sounds.SoundEvents.ANVIL_LAND, 1.9f);
			}
			return;
		}
		if (!(hit instanceof EntityHitResult e) || !(e.getEntity() instanceof ServerPlayer victim) || !(what.getOwner() instanceof ServerPlayer by) || by == victim) return;
		if (!(what instanceof FishingHook || what instanceof Snowball || what instanceof ThrownEgg) || !between(victim, by)) return;
		victim.hurtServer((ServerLevel) victim.level(), victim.damageSources().thrown(what, by), 0.01f);
		if (what instanceof Snowball) game.perks.pelted(game.contestants.get(by.getUUID()), game.contestants.get(victim.getUUID()), by, victim);
	}
}
