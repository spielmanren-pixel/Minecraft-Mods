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
			members("net.minecraft.world.entity.LivingEntity", "amage|ooldown|mmun|lastHurt|Hurt");
			members("net.minecraft.world.entity.Entity", "nvulnerab|amage|ooldown");
			members("net.minecraft.world.entity.player.Player", "nvulnerab|hurt|amage|ooldown");
			members("net.minecraft.server.level.ServerPlayer", "nvulnerab|hurt|amage|ooldown");
			members("net.minecraft.commands.SharedSuggestionProvider", "suggest");
			members("net.minecraft.commands.suggestions.CustomSuggestion", ".*");
			members("net.minecraft.commands.suggestions.ServerOnlyCustomSuggestion", ".*");
			members("net.minecraft.commands.Commands", "argument|literal");
			members("net.minecraft.world.entity.Display$TextDisplay", ".*");
			java.net.URL jar = LivingEntity.class.getProtectionDomain().getCodeSource().getLocation();
			System.out.println("PROBE jar " + jar);
			try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(new java.io.File(jar.toURI()))) {
				List<String> found = zip.stream().map(java.util.zip.ZipEntry::getName).filter(n -> n.matches(".*(nvulnerab|DamageCooldown|HurtCooldown|SuggestionProviders|Toast)[^$]*\\.class")).sorted().toList();
				for (String name : found) System.out.println("PROBE class " + name);
				for (String name : found) if (name.matches(".*(nvulnerab|DamageCooldown|HurtCooldown|SuggestionProviders).*")) members(name.replace('/', '.').replace(".class", ""), ".*");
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
