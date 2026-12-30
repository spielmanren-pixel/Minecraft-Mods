package dev.matchpoint.client;

import java.util.HashMap;
import java.util.List;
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

/** How everything of the mod looks: its colors, and a few ways to draw that all of its screens share. */
final class Look {
	static final int WINDOW = 0xFF18191B, SIDE = 0xFF121314;
	static final int CARD = 0xFF242528, CARD_OVER = 0xFF313338, DEEP = 0xFF1C1D1F, EDGE = 0xFF36383C, EDGE_OVER = 0xFF62656B;
	static final int TEXT = 0xFFF2F2F2, QUIET = 0xFFA9ABAE, FAINT = 0xFF707276;
	static final int GOOD = 0xFF5BB858, GOLD = 0xFFEDB73E, BAD = 0xFFE5554D;
	/** How round the corners of everything on a page are, and those of the window itself. */
	static final float ROUND = 3, WINDOW_ROUND = 5;

	private Look() {
	}

	static Font font() {
		return Type.BODY.font;
	}

	/** The one color of everything that's chosen, on, or good to press. */
	static int accent() {
		return GOOD;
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

	static int fade(int color, float alpha) {
		return fade(color, Math.round(255 * Math.clamp(alpha, 0, 1)));
	}

	/** A card with round corners and a thin edge. */
	static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, int fill, int edge) {
		Draw.round(g, x, y, w, h, Look.ROUND, fill);
		Draw.ring(g, x, y, w, h, Look.ROUND, edge);
	}

	/** Cut off with dots when it doesn't fit, in its own color. */
	static Component cut(Component text, int room) {
		return Type.BODY.cut(text, room);
	}

	/** On one line, with the top of its letters at y. */
	static void text(GuiGraphicsExtractor g, Component text, int x, int y, int room, int color) {
		Type.BODY.at(g, cut(text, room), x, y + 7, color);
	}

	static void text(GuiGraphicsExtractor g, String text, int x, int y, int room, int color) {
		Type.BODY.at(g, Type.BODY.cut(text, room), x, y + 7, color);
	}

	static void centered(GuiGraphicsExtractor g, Component text, int x, int y, int room, int color) {
		Type.BODY.mid(g, text, x, y + 4, room, color);
	}

	private static final Map<String, ItemStack> PICTURES = new HashMap<>();

	/** What to say about an item: its name, and what's special about it. Not what every sword or helmet does. */
	static java.util.List<Component> about(ItemStack stack) {
		ItemStack shown = stack.copy();
		shown.set(net.minecraft.core.component.DataComponents.TOOLTIP_DISPLAY, net.minecraft.world.item.component.TooltipDisplay.DEFAULT.withHidden(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS, true).withHidden(net.minecraft.core.component.DataComponents.UNBREAKABLE, true));
		return net.minecraft.client.gui.screens.Screen.getTooltipFromItem(Minecraft.getInstance(), shown);
	}

	/** Of any item, with or without the part before the colon. */
	static ItemStack picture(String item) {
		return PICTURES.computeIfAbsent(item, id -> {
			Identifier from = Identifier.tryParse(id);
			return from == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.getValue(from));
		});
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

	/** An item. They can't be seen through, so while a page comes or goes they grow or shrink instead. */
	static void item(GuiGraphicsExtractor g, ItemStack stack, float x, float y, float size) {
		if (Draw.alpha < 0.25f) return;
		float there = Draw.alpha >= 1 ? 1 : 0.6f + 0.4f * Motion.smooth((Draw.alpha - 0.25f) / 0.75f);
		if (size == 1 && there >= 1 && x == (int) x && y == (int) y) {
			g.fakeItem(stack, (int) x, (int) y);
			return;
		}
		g.pose().pushMatrix();
		g.pose().translate(Draw.snap(x) + 8 * size, Draw.snap(y) + 8 * size);
		g.pose().scale(size * there, size * there);
		g.fakeItem(stack, -8, -8);
		g.pose().popMatrix();
	}

	static void big(GuiGraphicsExtractor g, String text, int x, int y, float size, int color) {
		Type type = size < 1.2f ? Type.STRONG : size < 1.7f ? Type.TITLE : size < 2.6f ? Type.HEAD : Type.HERO;
		type.at(g, text, x, y + 7 * size, color);
	}

	/** What an item says about itself, in our letters. */
	static List<net.minecraft.util.FormattedCharSequence> words(List<Component> lines) {
		return lines.stream().flatMap(line -> Type.SMALL.lines(line, 210).stream()).toList();
	}

	/** The outline of what belongs in an empty place for armor, as in the game's own inventory. */
	static void empty(GuiGraphicsExtractor g, String what, int x, int y) {
		g.blitSprite(net.minecraft.client.gui.GuiPipeline.TEXTURED, Identifier.withDefaultNamespace("container/slot/" + what), x, y, 16, 16, Draw.faded(0x90FFFFFF));
	}

	/** An item in its place, with how many there are. It gets a little bigger under the mouse. */
	static void slot(GuiGraphicsExtractor g, ItemStack stack, int x, int y, int cell, float over, int mark) {
		if (mark != 0) {
			Draw.round(g, x + 0.5f, y + 0.5f, cell - 1, cell - 1, ROUND, mix(DEEP, mark, 0.28f + 0.1f * over));
			Draw.ring(g, x + 0.5f, y + 0.5f, cell - 1, cell - 1, ROUND, fade(mark, 0.8f));
		} else if (over > 0) Draw.round(g, x + 0.5f, y + 0.5f, cell - 1, cell - 1, ROUND, fade(EDGE_OVER, 0.75f * over));
		if (stack.isEmpty()) return;
		float size = 1 + 0.14f * over;
		item(g, stack, x + cell / 2f - 8 * size, y + cell / 2f - 8 * size, size);
	}

	/** Someone's face, flat and with round corners. Always sharp, however big it is. */
	static void face(GuiGraphicsExtractor g, String id, float x, float y, float size) {
		int shown = Draw.faded(0xFFFFFFFF);
		if (shown >>> 24 < 6) return;
		net.minecraft.world.entity.player.PlayerSkin skin = skin(id);
		g.pose().pushMatrix();
		g.pose().translate(Draw.snap(x), Draw.snap(y));
		// Every dot of it is a whole number of pixels.
		float dot = Math.max(1, Math.round(size / 8 * Type.scale)) / (float) Type.scale;
		g.pose().translate((size - dot * 8) / 2, (size - dot * 8) / 2);
		g.pose().scale(dot, dot);
		net.minecraft.client.gui.components.PlayerFaceExtractor.extractRenderState(g, skin, 0, 0, 8, shown);
		g.pose().popMatrix();
	}

	private static net.minecraft.world.entity.player.PlayerSkin skin(String id) {
		Minecraft client = Minecraft.getInstance();
		java.util.UUID uuid;
		try {
			uuid = java.util.UUID.fromString(id);
		} catch (IllegalArgumentException e) {
			uuid = new java.util.UUID(0, 0);
		}
		net.minecraft.client.multiplayer.PlayerInfo here = client.getConnection() == null ? null : client.getConnection().getPlayerInfo(uuid);
		if (here != null) return here.getSkin();
		net.minecraft.world.item.component.ResolvableProfile profile = head(id).get(net.minecraft.core.component.DataComponents.PROFILE);
		return profile == null ? net.minecraft.client.resources.DefaultPlayerSkin.get(uuid) : client.playerSkinRenderCache().getOrDefault(profile).playerSkin();
	}

	/** The window everything lies on: a shadow around it, and a thin light along its edge. */
	static void window(GuiGraphicsExtractor g, float x, float y, float w, float h) {
		window(g, x, y, w, h, 1);
	}

	/** @param solid below 1 for one that whatever is behind it shines through */
	static void window(GuiGraphicsExtractor g, float x, float y, float w, float h, float solid) {
		Draw.shadow(g, x, y + 5, w, h, 24, 0xC0000000);
		Draw.round(g, x, y, w, h, WINDOW_ROUND, fade(WINDOW, solid));
		Draw.ring(g, x, y, w, h, Look.WINDOW_ROUND, 0xFF333539);
	}

	/** The same as something on a screen. It only draws, so clicks go right through it. */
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
			window(g, getX(), getY(), width, height);
			if (side > 0) Draw.round(g, getX() + 1, getY() + 1, side, height - 2, WINDOW_ROUND, SIDE, Draw.LEFT);
			if (bar > 0) Draw.rect(g, getX() + 1, getBottom() - bar, width - 2, 0.5f, EDGE);
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
		}
	}
}
