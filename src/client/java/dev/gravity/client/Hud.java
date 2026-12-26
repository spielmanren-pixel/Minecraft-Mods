package dev.gravity.client;

import dev.gravity.GauntletItem;
import dev.gravity.Mastery;
import dev.gravity.Moves;
import dev.gravity.Net;
import dev.gravity.Stance;
import dev.gravity.Style;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

/** Slots and a style bar under the crosshair, and a small panel in the corner. Nothing ever pops up in your face. */
final class Hud {
	private static final int VIOLET = 0xB58CFF;
	private static final int[] HEAT_COLORS = {VIOLET, 0xFFE15A, 0xFFA02E, 0xFF5A2E, 0xFF3BD0};
	private static final float UNLOCK_SECONDS = 8.0F;
	private static final int PANEL_WIDTH = 96;
	private static final float[] slots = new float[8];
	private static Net.Hud state = new Net.Hud(0, 0, 3, 100, 0, 1, 0, 0, 0, 0);
	private static float energy = 1.0F;
	private static float charge;
	private static float progress;
	private static float visible;
	private static float hitMarker;
	private static boolean killed;
	private static float denied;
	private static float style;
	private static float rankUp;
	private static float unlocked;
	private static int unlockedFrom;
	private static long lastFrame;

	private Hud() {
	}

	static Net.Hud state() {
		return state;
	}

	static void update(final Net.Hud next) {
		if (next.level() > state.level() && next.level() > 1 && lastFrame != 0L) {
			unlockedFrom = state.level();
			unlocked = UNLOCK_SECONDS;
		}

		if (next.held() > state.held()) {
			GloveMotion.yank();
		}

		if (next.rank() > state.rank()) {
			rankUp = 1.0F;
		}

		state = next;
	}

	/** Something was not possible: the slots blink red. */
	static void deny() {
		denied = 1.0F;
	}

	static void hit(final boolean kill) {
		hitMarker = 1.0F;
		killed = kill;
	}

	/** From 0 to 1, how far the zip is wound up. */
	static float wound() {
		int ticks = GravityClient.zipHeldFor();
		return ticks < 0 || Moves.isTap(ticks) ? 0.0F : (float)Math.clamp(Math.log(Moves.reach(ticks) / 48.0) / Math.log(30000.0 / 48.0), 0.0, 1.0);
	}

	/** A ring closing around the crosshair, and how many blocks that is. */
	private static void windUp(final GuiGraphicsExtractor graphics, final Font font, final int middle, final int center) {
		int ticks = GravityClient.zipHeldFor();
		if (ticks < 0 || Moves.isTap(ticks)) {
			return;
		}

		float full = wound();
		int color = ARGB.srgbLerp(full, 0xFFB58CFF, 0xFFFFB45A) & 0xFFFFFF;
		int dots = 40;
		for (int i = 0; i < dots; i++) {
			double angle = Math.PI * 2.0 * i / dots - Math.PI / 2.0;
			int x = middle + (int)Math.round(Math.cos(angle) * 11.0);
			int y = center + (int)Math.round(Math.sin(angle) * 11.0);
			graphics.fill(x, y, x + 1, y + 1, i < full * dots ? fade(color, 1.0F) : fade(0x000000, 0.35F));
		}

		double reach = Moves.reach(ticks);
		String blocks = reach < 1000.0 ? Integer.toString((int)reach) : String.format(Locale.ROOT, "%.1fk", reach / 1000.0);
		graphics.text(font, blocks, middle + 16, center - 4, fade(color, 1.0F));
	}

	static void render(final GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		long now = System.nanoTime();
		double seconds = Math.clamp((now - lastFrame) / 1.0E9, 0.0, 0.1);
		lastFrame = now;
		boolean holding = client.player != null && !client.player.isSpectator() && GauntletItem.isHolding(client.player);
		visible += ((holding ? 1.0F : 0.0F) - visible) * (float)BlockVisual.ease(14.0, seconds);
		hitMarker = Math.max(0.0F, hitMarker - (float)seconds * 5.0F);
		denied = Math.max(0.0F, denied - (float)seconds * 3.5F);
		rankUp = Math.max(0.0F, rankUp - (float)seconds * 1.6F);
		unlocked = Math.max(0.0F, unlocked - (float)seconds);
		if (visible < 0.03F) {
			return;
		}

		float settle = (float)BlockVisual.ease(12.0, seconds);
		energy += (state.energy() / 100.0F - energy) * settle;
		charge += (state.charge() / 100.0F - charge) * settle;
		progress += (state.progress() / 100.0F - progress) * settle;
		style += (state.style() / 100.0F - style) * settle;
		edges(graphics);
		int middle = graphics.guiWidth() / 2;
		int center = graphics.guiHeight() / 2;
		slots(graphics, middle, center + 13, settle);
		windUp(graphics, client.font, middle, center);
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

		int width = count * 7 - 2;
		if (denied > 0.0F) {
			graphics.fill(left - 2, y - 2, left + width + 2, y + 5, fade(0xFF3A3A, denied * 0.6F));
		}

		if (style > 0.01F) {
			int half = Math.round((width / 2.0F + 6.0F) * style);
			int thick = rankUp > 0.4F ? 3 : 2;
			graphics.fill(middle - half, y + 8, middle + half, y + 8 + thick, fade(rankUp > 0.6F ? 0xFFFFFF : Style.COLORS[state.rank()], 0.95F));
		}

		if (energy < 0.985F) {
			graphics.fill(left, y + 5, left + width, y + 6, fade(0x000000, 0.45F));
			graphics.fill(left, y + 5, left + Math.round(width * energy), y + 6, fade(energy < 0.2F ? 0xFF5A5A : 0x7FE3FF, 0.95F));
		}
	}

	/** The edges of the screen light up in the colour of the rank, brightest right after climbing one. */
	private static void edges(final GuiGraphicsExtractor graphics) {
		float strength = Math.max(0, state.rank() - 2) * 0.07F + rankUp * 0.28F;
		if (strength < 0.01F) {
			return;
		}

		int color = Style.COLORS[state.rank()];
		int width = graphics.guiWidth();
		int height = graphics.guiHeight();
		int depth = height / 6;
		graphics.fillGradient(0, 0, width, depth, fade(color, strength), fade(color, 0.0F));
		graphics.fillGradient(0, height - depth, width, height, fade(color, 0.0F), fade(color, strength));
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
		int top = bottom - 44;
		int level = state.level();
		Stance stance = Stance.byId(state.stance());
		graphics.text(font, Component.translatable("stance.gravitygauntlet." + stance.name().toLowerCase(Locale.ROOT)), x, top, fade(0xFFFFFF, 1.0F));
		String mastery = Component.translatable("hud.gravitygauntlet.level", level).getString();
		graphics.text(font, mastery, x + PANEL_WIDTH - font.width(mastery), top, fade(VIOLET, 1.0F));
		bar(graphics, x, top + 10, progress, VIOLET);
		boolean ready = charge > 0.99F && level >= Mastery.SINGULARITY;
		float glow = ready ? 0.75F + 0.25F * (float)Math.sin(System.nanoTime() / 1.5E8) : 0.95F;
		hint(graphics, font, x, top + 15, "stance", Stance.HAMMER.unlockLevel, level, 1.0F, 0xFFFFFF);
		hint(graphics, font, x, top + 25, "zip", 1, level, state.energy() >= Moves.ZIP_COST ? 1.0F : 0.45F, 0xFFFFFF);
		hint(graphics, font, x, top + 35, "surf", Mastery.SURF, level, 1.0F, 0xFFFFFF);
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
		boolean open = level >= unlock;
		// Freshly unlocked moves glow for a while instead of being announced.
		boolean fresh = unlocked > 0.0F && open && unlock > unlockedFrom;
		float shine = fresh ? 0.6F + 0.4F * (float)Math.sin(unlocked * 7.0F) : alpha;
		String label = open ? Component.translatable("hud.gravitygauntlet." + name).getString() : Component.translatable("hud.gravitygauntlet.level", unlock).getString();
		graphics.text(font, key, x, y, fade(fresh ? 0xFFE15A : open ? VIOLET : 0x777777, shine));
		graphics.text(font, label, x + font.width(key) + 3, y, fade(fresh ? 0xFFE15A : open ? color : 0x777777, shine * 0.9F));
	}

	private static void bar(final GuiGraphicsExtractor graphics, final int x, final int y, final float filled, final int color) {
		graphics.fill(x, y, x + PANEL_WIDTH, y + 2, fade(0x000000, 0.45F));
		graphics.fill(x, y, x + Math.round(PANEL_WIDTH * filled), y + 2, fade(color, 0.95F));
	}
}
