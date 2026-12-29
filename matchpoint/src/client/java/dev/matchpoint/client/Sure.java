package dev.matchpoint.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/**
 * Buttons that ask "Sure?" once before something that can't be taken back. The question goes away by itself after a
 * few seconds, so a click much later never does something nobody meant.
 */
final class Sure {
	private static final long WAIT = 4000;

	private record Asking(Button button, Component label, long until) {
	}

	private static final List<Asking> ASKING = new ArrayList<>();

	private Sure() {
	}

	static Button button(String label, String help, int width, Runnable action) {
		Component name = Component.literal(label);
		return Button.builder(name, b -> {
			boolean asked = ASKING.removeIf(a -> a.button == b && System.currentTimeMillis() < a.until);
			b.setMessage(name);
			if (asked) {
				action.run();
				return;
			}
			b.setMessage(Component.literal("Sure?").withStyle(ChatFormatting.RED));
			ASKING.add(new Asking(b, name, System.currentTimeMillis() + WAIT));
		}).width(width).tooltip(help == null ? null : Tooltip.create(Component.literal(help))).build();
	}

	/** Whether one is waiting for its second click. Redrawing the screen would take it away. */
	static boolean asking() {
		return !ASKING.isEmpty();
	}

	/** Every tick of the game. */
	static void tick() {
		long now = System.currentTimeMillis();
		for (Iterator<Asking> it = ASKING.iterator(); it.hasNext();) {
			Asking a = it.next();
			if (now < a.until) continue;
			it.remove();
			a.button.setMessage(a.label);
		}
	}

	/** Another screen opened, so whatever was asked is off. */
	static void forget() {
		ASKING.clear();
	}
}
