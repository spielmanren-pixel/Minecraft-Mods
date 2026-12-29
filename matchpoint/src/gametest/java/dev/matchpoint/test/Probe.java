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
			members("net.minecraft.world.entity.LivingEntity", "swing|hurt|nvulnerab");
			members("net.minecraft.world.item.component.SwingAnimation", ".*");
			members("net.minecraft.network.protocol.game.ClientboundAnimatePacket", ".*");
			members("net.minecraft.world.entity.Mob", "setTarget|setBaby|doHurtTarget|setNoAi");
			members("net.minecraft.commands.arguments.StringArgument", ".*");
			java.net.URL jar = LivingEntity.class.getProtectionDomain().getCodeSource().getLocation();
			System.out.println("PROBE jar " + jar);
			try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(new java.io.File(jar.toURI()))) {
				List<String> found = zip.stream().map(java.util.zip.ZipEntry::getName).filter(n -> n.matches(".*(Swing|Suggestion|protocol/game/Clientbound.*Anim|Mannequin|SystemToast)[^$]*\\.class")).sorted().toList();
				for (String name : found) System.out.println("PROBE class " + name);
				for (String name : found) if (name.matches(".*(protocol/game/.*Swing|CustomSuggestion).*")) members(name.replace('/', '.').replace(".class", ""), ".*");
			}
		} catch (Throwable e) {
			System.out.println("PROBE failed " + e);
		}
	}

	private static void members(String name, String only) {
		try {
			Class<?> c = Class.forName(name, false, LivingEntity.class.getClassLoader());
			for (var k : c.getDeclaredConstructors()) System.out.println("PROBE " + c.getSimpleName() + " new(" + types(k.getParameterTypes()) + ")");
			for (var m : c.getDeclaredMethods()) if (m.getName().matches(".*(" + only + ").*") && !m.isSynthetic()) System.out.println("PROBE " + c.getSimpleName() + " " + Modifier.toString(m.getModifiers()) + " " + m.getReturnType().getSimpleName() + " " + m.getName() + "(" + types(m.getParameterTypes()) + ")");
			for (var f : c.getDeclaredFields()) if (f.getName().matches(".*(" + only + ").*")) System.out.println("PROBE " + c.getSimpleName() + " field " + Modifier.toString(f.getModifiers()) + " " + f.getType().getSimpleName() + " " + f.getName());
		} catch (Throwable e) {
			System.out.println("PROBE no " + name + " " + e);
		}
	}

	private static String types(Class<?>[] types) {
		return Arrays.stream(types).map(Class::getSimpleName).collect(Collectors.joining(","));
	}
}
