package dev.matchpoint.test;

import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import net.minecraft.world.entity.LivingEntity;

/** Writes how a few of the game's own methods look to the log, for when they changed with a new version. */
final class Probe {
	private Probe() {
	}

	static void print() {
		try {
			members("net.minecraft.world.entity.LivingEntity", "lock|nockback|SwingAnim|UsingItem|ItemBlocking|weep|EquipmentChange");
			members("net.minecraft.world.entity.player.Player", "weep|ttackStrength|rit|isable|nockback|attack|EnderChest|FoodData|openMenu|drop|ossession");
			members("net.minecraft.server.level.ServerPlayer", "openMenu|containerMenu|closeContainer|attack|drop|refresh|initMenu");
			members("net.minecraft.world.inventory.AbstractContainerMenu", ".*");
			members("net.minecraft.world.inventory.ChestMenu", ".*");
			members("net.minecraft.world.inventory.Slot", ".*");
			members("net.minecraft.world.SimpleMenuProvider", ".*");
			members("net.minecraft.world.MenuProvider", ".*");
			members("net.minecraft.world.SimpleContainer", ".*");
			members("net.minecraft.world.item.component.BlocksAttacks", ".*");
			members("net.minecraft.world.item.component.BlocksAttacks$DamageReduction", ".*");
			members("net.minecraft.world.item.component.BlocksAttacks$ItemDamageFunction", ".*");
			members("net.minecraft.world.item.component.ItemAttributeModifiers", ".*");
			members("net.minecraft.world.item.component.ItemAttributeModifiers$Entry", ".*");
			members("net.minecraft.world.item.component.Weapon", ".*");
			members("net.minecraft.world.food.FoodData", ".*");
			members("net.minecraft.world.entity.boss.enderdragon.EnderDragon", "ight|hase|heckWalls|hurt|aiStep|isNo|Path");
			members("net.minecraft.world.entity.projectile.Projectile", ".*");
			members("net.minecraft.world.entity.projectile.FishingHook", "it|new|wner");
			members("net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEgg", ".*");
			members("net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball", ".*");
			members("net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball", ".*");
			members("net.minecraft.world.entity.item.PrimedTnt", ".*");
			members("net.minecraft.world.entity.item.ItemEntity", ".*");
			members("net.minecraft.world.level.Level", "explode|clip");
			members("net.minecraft.server.level.ServerLevel", "explode|sendParticles|destroyBlockProgress|levelEvent");
			members("net.minecraft.world.level.block.BedBlock", ".*");
			members("net.minecraft.world.entity.Mob", "arget|goalSelector|NoAi|ersistence");
			members("net.minecraft.world.entity.animal.golem.IronGolem", "layerCreated|arget");
			members("net.minecraft.core.component.DataComponents", "BLOCKS|ATTR|WEAPON|TOOLTIP|LORE|GLINT|MAX_STACK|CONSUM|USE_|ATTACK|CAN_");
			members("net.minecraft.world.item.component.TooltipDisplay", ".*");
			members("net.minecraft.world.item.component.ItemLore", ".*");
			members("net.minecraft.world.entity.ai.attributes.Attributes", "ATTACK|KNOCK|SWEEP|TOUGH|ARMOR|BLOCK|RANGE");
			java.net.URL jar = LivingEntity.class.getProtectionDomain().getCodeSource().getLocation();
			System.out.println("PROBE jar " + jar);
			try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(new java.io.File(jar.toURI()))) {
				List<String> found = zip.stream().map(java.util.zip.ZipEntry::getName).filter(n -> n.matches(".*(inventory/(ClickType|ContainerInput)|projectile/.*(Fireball|Egg|Snowball|Hook)|BedPart|AttackRange|enderdragon/phases/EnderDragonPhase)[^$]*\\.class")).sorted().toList();
				for (String name : found) System.out.println("PROBE class " + name);
				for (String name : found) if (name.matches(".*(ClickType|ContainerInput|EnderDragonPhase|AttackRange).*")) members(name.replace('/', '.').replace(".class", ""), ".*");
			}
		} catch (Throwable e) {
			System.out.println("PROBE failed " + e);
		}
	}

	private static void members(String name, String only) {
		try {
			Class<?> c = Class.forName(name, false, LivingEntity.class.getClassLoader());
			for (var k : c.getDeclaredConstructors()) System.out.println("PROBE " + c.getSimpleName() + " new(" + types(k.getParameterTypes()) + ")");
			for (var m : c.getDeclaredMethods()) if (m.getName().matches(".*(" + only + ").*") && !m.isSynthetic()) System.out.println("PROBE " + c.getSimpleName() + " " + m.toGenericString());
			for (var f : c.getDeclaredFields()) if (f.getName().matches(".*(" + only + ").*")) System.out.println("PROBE " + c.getSimpleName() + " field " + Modifier.toString(f.getModifiers()) + " " + f.getType().getSimpleName() + " " + f.getName());
		} catch (Throwable e) {
			System.out.println("PROBE no " + name + " " + e);
		}
	}

	private static String types(Class<?>[] types) {
		return Arrays.stream(types).map(Class::getSimpleName).collect(Collectors.joining(","));
	}
}
