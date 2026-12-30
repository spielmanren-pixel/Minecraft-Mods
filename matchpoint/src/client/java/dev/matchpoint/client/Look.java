package dev.matchpoint.client;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** How the whole panel looks: its colors, and a few ways to draw that everything on it shares. */
final class Look {
	static final int WINDOW = 0xF0131926, SIDE = 0xFF0D121C, BAR = 0xFF0D121C;
	static final int CARD = 0xFF1C2536, CARD_OVER = 0xFF2A3750, EDGE = 0xFF2B374D, EDGE_OVER = 0xFF4A6086;
	static final int TEXT = 0xFFEAF0FA, QUIET = 0xFF8E9BB3, FAINT = 0xFF56637B;
	static final int ACCENT = 0xFF4CC2FF, GOOD = 0xFF4FD67B, GOLD = 0xFFFFC94D, BAD = 0xFFFF6B6B, PINK = 0xFFE68CFF;

	private Look() {
	}

	static Font font() {
		return Minecraft.getInstance().font;
	}

	/** Something between two colors. */
	static int mix(int a, int b, float t) {
		int mixed = 0;
		for (int shift = 0; shift < 32; shift += 8) {
			int x = a >>> shift & 255, y = b >>> shift & 255;
			mixed |= Math.round(x + (y - x) * t) << shift;
		}
		return mixed;
	}

	static int fade(int color, int alpha) {
		return color & 0xFFFFFF | alpha << 24;
	}

	/** A box with its corners taken off, and an edge around it. */
	static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, int fill, int edge) {
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
		g.fill(x + 1, y, x + w - 1, y + 1, edge);
		g.fill(x + 1, y + h - 1, x + w - 1, y + h, edge);
		g.fill(x, y + 1, x + 1, y + h - 1, edge);
		g.fill(x + w - 1, y + 1, x + w, y + h - 1, edge);
	}

	/** Cut off with dots when it doesn't fit, in its own color. */
	static Component cut(Component text, int room) {
		Font font = font();
		if (font.width(text) <= room) return text;
		return Component.literal(font.plainSubstrByWidth(text.getString(), Math.max(0, room - font.width("..."))).stripTrailing() + "...").withStyle(text.getStyle());
	}

	static void text(GuiGraphicsExtractor g, Component text, int x, int y, int room, int color) {
		g.text(font(), cut(text, room).getVisualOrderText(), x, y, color, false);
	}

	static void text(GuiGraphicsExtractor g, String text, int x, int y, int room, int color) {
		text(g, Component.literal(text), x, y, room, color);
	}

	static void centered(GuiGraphicsExtractor g, Component text, int x, int y, int room, int color) {
		Component shown = cut(text, room);
		g.text(font(), shown.getVisualOrderText(), x - font().width(shown) / 2, y, color, false);
	}

	private static final Map<String, ItemStack> PICTURES = new HashMap<>();

	/** What to say about an item: its name, and what's special about it. Not what every sword or helmet does. */
	static java.util.List<Component> about(ItemStack stack) {
		ItemStack shown = stack.copy();
		shown.set(net.minecraft.core.component.DataComponents.TOOLTIP_DISPLAY, net.minecraft.world.item.component.TooltipDisplay.DEFAULT.withHidden(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS, true).withHidden(net.minecraft.core.component.DataComponents.UNBREAKABLE, true));
		return net.minecraft.client.gui.screens.Screen.getTooltipFromItem(Minecraft.getInstance(), shown);
	}

	static ItemStack picture(String item) {
		return PICTURES.computeIfAbsent(item, id -> new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(id))));
	}

	private static final Map<String, ItemStack> HEADS = new HashMap<>();

	/** Someone's own head. Whoever isn't here gets theirs a moment later, once the game looked it up. */
	static ItemStack head(String id) {
		return HEADS.computeIfAbsent(id, i -> {
			ItemStack head = new ItemStack(net.minecraft.world.item.Items.PLAYER_HEAD);
			try {
				java.util.UUID uuid = java.util.UUID.fromString(i);
				net.minecraft.client.multiplayer.PlayerInfo here = Minecraft.getInstance().getConnection() == null ? null : Minecraft.getInstance().getConnection().getPlayerInfo(uuid);
				head.set(net.minecraft.core.component.DataComponents.PROFILE, here != null ? net.minecraft.world.item.component.ResolvableProfile.createResolved(here.getProfile()) : net.minecraft.world.item.component.ResolvableProfile.createUnresolved(uuid));
			} catch (IllegalArgumentException ignored) {
				// A plain head will do.
			}
			return head;
		});
	}

	static void item(GuiGraphicsExtractor g, ItemStack stack, int x, int y, float size) {
		if (size == 1) {
			g.fakeItem(stack, x, y);
			return;
		}
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(size, size);
		g.fakeItem(stack, 0, 0);
		g.pose().popMatrix();
	}

	static void big(GuiGraphicsExtractor g, String text, int x, int y, float size, int color) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(size, size);
		g.text(font(), text, 0, 0, color, false);
		g.pose().popMatrix();
	}

	/** The window everything lies on. It only draws, so clicks go right through it. */
	static final class Window extends AbstractWidget {
		private final int side, bar;

		/** @param side how wide the strip on the left is, @param bar how high the one at the bottom */
		Window(int x, int y, int width, int height, int side, int bar) {
			super(x, y, width, height, Component.empty());
			this.side = side;
			this.bar = bar;
			active = false;
		}

		@Override
		public boolean isMouseOver(double x, double y) {
			return false;
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
			int x = getX(), y = getY();
			g.fill(x + 3, y + 3, getRight() + 3, getBottom() + 3, 0x50000000);
			box(g, x, y, width, height, WINDOW, EDGE);
			if (side > 0) g.fill(x + 1, y + 1, x + side, getBottom() - 1, SIDE);
			if (side > 0) g.fill(x + side, y + 1, x + side + 1, getBottom() - bar, EDGE);
			if (bar > 0) g.fill(x + 1, getBottom() - bar, getRight() - 1, getBottom() - 1, BAR);
			if (bar > 0) g.fill(x + 1, getBottom() - bar, getRight() - 1, getBottom() - bar + 1, EDGE);
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
		}
	}
}
