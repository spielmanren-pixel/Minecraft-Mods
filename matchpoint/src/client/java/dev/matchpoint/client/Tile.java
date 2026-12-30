package dev.matchpoint.client;

import dev.matchpoint.Mode;
import dev.matchpoint.Presets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** A game or a preset to click. */
final class Tile extends Piece {
	static final int HEIGHT = 32;
	/** How wide the pencil's part is, on one that can be changed. */
	private static final int PENCIL = 24;

	private final ItemStack icon;
	private final boolean now;
	private final Runnable onPress, onMore;
	private final Motion.Glide lit = new Motion.Glide(0.2);
	/** It's the preset that's chosen, but something about the game is different by now. */
	private boolean changed;

	/** @param about what it says under the mouse, @param onMore what its pencil does, or null */
	Tile(int width, String label, String about, String icon, boolean now, Runnable onPress, Runnable onMore) {
		super(width, HEIGHT, Component.literal(label));
		this.icon = Look.picture(icon);
		this.now = now;
		this.onPress = onPress;
		this.onMore = onMore;
		tip(about);
	}

	static Tile of(Mode mode, int width, boolean now, Runnable onPress) {
		return new Tile(width, mode.label(), mode.line(), mode.icon(), now, onPress, null);
	}

	static Tile of(Presets.Shown preset, int width, boolean now, boolean changed, Runnable onPress, Runnable onMore) {
		Tile tile = new Tile(width, preset.name, preset.line, preset.icon, now, onPress, onMore);
		tile.changed = now && changed;
		return tile;
	}

	@Override
	boolean takes(int button) {
		return button == LEFT || button == RIGHT && onMore != null;
	}

	private boolean onPencil(double x, double y) {
		return onMore != null && active && x >= getRight() - PENCIL && x < getRight() && y >= getY() && y < getBottom();
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (!visible || event.button() != LEFT || !onPencil(event.x(), event.y()) || !isMouseOver(event.x(), event.y())) return super.mouseClicked(event, doubleClick);
		playDownSound(Minecraft.getInstance().getSoundManager());
		pushed();
		Stage.safely(onMore);
		return true;
	}

	@Override
	void press(int button) {
		if (button == RIGHT) onMore.run();
		else onPress.run();
	}

	@Override
	float round() {
		return Look.ROUND;
	}

	@Override
	void paint(GuiGraphicsExtractor g, float over) {
		int x = getX(), y = getY();
		float on = lit.to(now ? 1 : 0), most = Math.max(on, over), r = round();
		if (!active) Draw.round(g, x, y, width, height, r, Look.fade(Look.CARD, 0x80));
		else Draw.round(g, x, y, width, height, r, Look.mix(Look.mix(Look.CARD, Look.CARD_OVER, over), Look.mix(Look.CARD, Look.accent(), 0.22f), on));
		if (most > 0 && active) Draw.ring(g, x, y, width, height, r, Look.fade(on > 0 ? Look.accent() : Look.EDGE_OVER, Math.max(on, 0.8f * over)));
		Look.item(g, icon, x + 9, y + 8, 1);
		float end = getRight() - (onMore != null ? PENCIL - 2 : now ? 18 : 7), at = x + 33;
		Type name = Type.STRONG.fit(getMessage(), end - at);
		name.left(g, getMessage(), at, y + height / 2f, end - at, active ? Look.mix(Look.TEXT, Look.mix(Look.accent(), 0xFFFFFFFF, 0.55f), on) : Look.QUIET);
		if (onMore != null && active) Type.icon(g, Glyph.PENCIL, getRight() - PENCIL / 2f, y + height / 2f, Look.fade(onPencil(g.mouseX(), g.mouseY()) ? Look.TEXT : Look.QUIET, over));
		if (changed) Draw.circle(g, getRight() - 5, y + 5, 1.8f, Look.accent());
		else if (on > 0 && onMore == null) Type.icon(g, Glyph.CHECK, getRight() - 11, y + height / 2f, Look.fade(Look.accent(), on));
	}
}
