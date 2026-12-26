package dev.gravity.client;

import dev.gravity.GauntletItem;
import dev.gravity.Mastery;
import dev.gravity.Net;
import dev.gravity.Stance;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

/** Slots under the crosshair, a small panel in the corner, and call-outs when something cool happens. */
final class Hud {
	private static final int VIOLET = 0xB58CFF;
	private static final int[] HEAT_COLORS = {VIOLET, 0xFFE15A, 0xFFA02E, 0xFF5A2E, 0xFF3BD0};
	private static final float POPUP_SECONDS = 1.5F;
	private static final int MAX_POPUPS = 4;
	private static final int PANEL_WIDTH = 96;
	private static final List<Popup> POPUPS = new ArrayList<>();
	private static final float[] slots = new float[8];
	private static Net.Hud state = new Net.Hud(0, 0, 3, 100, 0, 1, 0, 0);
	private static float energy = 1.0F;
	private static float charge;
	private static float progress;
	private static float visible;
	private static float hitMarker;
	private static boolean killed;
	private static long lastFrame;

	private Hud() {
	}

	private record Popup(Component text, int color, long start) {
	}

	static Net.Hud state() {
		return state;
	}

	static void update(final Net.Hud next) {
		state = next;
	}

	static void popup(final Net.Popup popup) {
		if (POPUPS.size() >= MAX_POPUPS) {
			POPUPS.removeLast();
		}

		Component text = popup.count() > 0 ? Component.translatable(popup.key(), popup.count()) : Component.translatable(popup.key());
		POPUPS.addFirst(new Popup(text, popup.color(), System.nanoTime()));
	}

	static void hit(final boolean kill) {
		hitMarker = 1.0F;
		killed = kill;
	}

	static void render(final GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		long now = System.nanoTime();
		double seconds = Math.clamp((now - lastFrame) / 1.0E9, 0.0, 0.1);
		lastFrame = now;
		boolean holding = client.player != null && !client.player.isSpectator() && GauntletItem.isHolding(client.player);
		visible += ((holding ? 1.0F : 0.0F) - visible) * (float)BlockVisual.ease(14.0, seconds);
		hitMarker = Math.max(0.0F, hitMarker - (float)seconds * 5.0F);
		popups(graphics, client.font, now);
		if (visible < 0.03F) {
			return;
		}

		float settle = (float)BlockVisual.ease(12.0, seconds);
		energy += (state.energy() / 100.0F - energy) * settle;
		charge += (state.charge() / 100.0F - charge) * settle;
		progress += (state.progress() / 100.0F - progress) * settle;
		int middle = graphics.guiWidth() / 2;
		int center = graphics.guiHeight() / 2;
		slots(graphics, middle, center + 13, settle);
		if (hitMarker > 0.0F) {
			marker(graphics, middle, center);
		}

		if (client.options.getCameraType().isFirstPerson() || holding) {
			panel(graphics, client.font);
		}
	}

	private static int fade(final int rgb, final float alpha) {
		return ARGB.color(Math.clamp((int)(alpha * visible * 255.0F), 0, 255), rgb);
	}

	private static void slots(final GuiGraphicsExtractor graphics, final int middle, final int y, final float settle) {
		int count = Math.min(slots.length, state.slots());
		int left = middle - (count * 7 - 2) / 2;
		int color = HEAT_COLORS[Math.clamp(state.heat(), 0, HEAT_COLORS.length - 1)];
		for (int i = 0; i < count; i++) {
			slots[i] += ((i < state.held() ? 1.0F : 0.0F) - slots[i]) * settle;
			int x = left + i * 7;
			int grow = slots[i] > 0.5F ? 1 : 0;
			graphics.fill(x, y, x + 5, y + 3, fade(0x000000, 0.45F));
			graphics.fill(x, y - grow, x + 5, y + 3, fade(color, slots[i]));
		}

		if (energy < 0.985F) {
			int width = count * 7 - 2;
			graphics.fill(left, y + 5, left + width, y + 6, fade(0x000000, 0.45F));
			graphics.fill(left, y + 5, left + Math.round(width * energy), y + 6, fade(energy < 0.2F ? 0xFF5A5A : 0x7FE3FF, 0.95F));
		}
	}

	private static void marker(final GuiGraphicsExtractor graphics, final int middle, final int center) {
		int color = ARGB.color((int)(hitMarker * 255.0F), killed ? 0xFF5A5A : 0xFFFFFF);
		int gap = 4 + Math.round((1.0F - hitMarker) * 3.0F);
		for (int i = 0; i < 4; i++) {
			int d = gap + i;
			graphics.fill(middle - d - 1, center - d - 1, middle - d, center - d, color);
			graphics.fill(middle + d, center - d - 1, middle + d + 1, center - d, color);
			graphics.fill(middle - d - 1, center + d, middle - d, center + d + 1, color);
			graphics.fill(middle + d, center + d, middle + d + 1, center + d + 1, color);
		}
	}

	private static void panel(final GuiGraphicsExtractor graphics, final Font font) {
		int x = 6;
		int bottom = graphics.guiHeight() - 2;
		int top = bottom - 34;
		int level = state.level();
		Stance stance = Stance.byId(state.stance());
		graphics.text(font, Component.translatable("stance.gravitygauntlet." + stance.name().toLowerCase(Locale.ROOT)), x, top, fade(0xFFFFFF, 1.0F));
		String mastery = Component.translatable("hud.gravitygauntlet.level", level).getString();
		graphics.text(font, mastery, x + PANEL_WIDTH - font.width(mastery), top, fade(VIOLET, 1.0F));
		bar(graphics, x, top + 10, progress, VIOLET);
		boolean ready = charge > 0.99F && level >= Mastery.SINGULARITY;
		float glow = ready ? 0.75F + 0.25F * (float)Math.sin(System.nanoTime() / 1.5E8) : 0.95F;
		hint(graphics, font, x, top + 15, "stance", Stance.HAMMER.unlockLevel, level, 1.0F, 0xFFFFFF);
		hint(graphics, font, x, top + 25, "surf", Mastery.SURF, level, 1.0F, 0xFFFFFF);
		hint(graphics, font, x + PANEL_WIDTH / 2, top + 15, "singularity", Mastery.SINGULARITY, level, glow, ready ? 0xFFB04A : 0xFFFFFF);
		if (level >= Mastery.SINGULARITY) {
			graphics.fill(x + PANEL_WIDTH / 2, top + 28, x + PANEL_WIDTH, top + 30, fade(0x000000, 0.45F));
			graphics.fill(x + PANEL_WIDTH / 2, top + 28, x + PANEL_WIDTH / 2 + Math.round(PANEL_WIDTH / 2.0F * charge), top + 30, fade(0xFFB04A, glow));
		}
	}

	private static void hint(
		final GuiGraphicsExtractor graphics, final Font font, final int x, final int y, final String name, final int unlock, final int level, final float alpha, final int color
	) {
		String key = Component.keybind("key.gravitygauntlet." + name).getString();
		boolean unlocked = level >= unlock;
		String label = unlocked ? Component.translatable("hud.gravitygauntlet." + name).getString() : Component.translatable("hud.gravitygauntlet.level", unlock).getString();
		graphics.text(font, key, x, y, fade(unlocked ? VIOLET : 0x777777, alpha));
		graphics.text(font, label, x + font.width(key) + 3, y, fade(unlocked ? color : 0x777777, alpha * 0.9F));
	}

	private static void bar(final GuiGraphicsExtractor graphics, final int x, final int y, final float filled, final int color) {
		graphics.fill(x, y, x + PANEL_WIDTH, y + 2, fade(0x000000, 0.45F));
		graphics.fill(x, y, x + Math.round(PANEL_WIDTH * filled), y + 2, fade(color, 0.95F));
	}

	private static void popups(final GuiGraphicsExtractor graphics, final Font font, final long now) {
		POPUPS.removeIf(popup -> (now - popup.start) / 1.0E9F > POPUP_SECONDS);
		for (int i = 0; i < POPUPS.size(); i++) {
			Popup popup = POPUPS.get(i);
			float age = (now - popup.start) / 1.0E9F;
			// Lands with a bounce, then drifts up and fades.
			float pop = age < 0.16F ? 1.9F - age / 0.16F * 0.5F : 1.4F;
			float alpha = Math.clamp((POPUP_SECONDS - age) / 0.4F, 0.0F, 1.0F) * (i == 0 ? 1.0F : 0.55F);
			graphics.pose().pushMatrix();
			graphics.pose().translate(graphics.guiWidth() / 2.0F, graphics.guiHeight() / 2.0F - 44.0F - i * 13.0F - age * 5.0F);
			graphics.pose().scale(i == 0 ? pop : 1.0F, i == 0 ? pop : 1.0F);
			graphics.text(font, popup.text, -font.width(popup.text) / 2, -4, ARGB.color((int)(alpha * 255.0F), popup.color));
			graphics.pose().popMatrix();
		}
	}
}
