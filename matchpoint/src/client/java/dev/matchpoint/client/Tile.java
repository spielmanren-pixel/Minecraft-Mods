package dev.matchpoint.client;

import dev.matchpoint.Mode;
import dev.matchpoint.Presets;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** A game or a preset to click. */
final class Tile extends Piece {
	static final int HEIGHT = 36;

	private final ItemStack icon;
	private final String line;
	private final boolean now;
	private final int tone;
	private final Runnable onPress, onMore;
	/** A small word in the corner, or null. */
	private String corner;
	private int cornerColor;

	/** @param onMore what a right-click does, or null */
	Tile(int width, String label, String line, String icon, int tone, boolean now, Runnable onPress, Runnable onMore) {
		super(width, HEIGHT, Component.literal(label));
		this.icon = Look.picture(icon);
		this.line = line;
		this.tone = tone;
		this.now = now;
		this.onPress = onPress;
		this.onMore = onMore;
	}

	static Tile of(Mode mode, int width, boolean now, List<String> wanted, Runnable onPress) {
		Tile tile = new Tile(width, mode.label(), mode.line(), mode.icon(), 0, now, onPress, null);
		if (wanted != null && !wanted.isEmpty()) tile.corner("\u2665 " + wanted.size(), Look.PINK);
		return wanted != null && !wanted.isEmpty() ? tile.tip(String.join(", ", wanted) + (wanted.size() == 1 ? " wants this" : " want this")) : tile.tip(tile.cutOff() ? mode.line() : null);
	}

	static Tile of(Presets.Shown preset, int width, boolean now, boolean changed, Runnable onPress, Runnable onMore) {
		Tile tile = new Tile(width, preset.name, preset.line, preset.icon, Look.GOLD, now, onPress, onMore);
		if (now && changed) tile.corner("changed", Look.GOLD);
		return tile.tip("Right-click to change it");
	}

	/** One of the last few games. */
	static Tile lately(Presets.Shown game, int width, Runnable onPress) {
		return new Tile(width, game.name, game.line, game.icon, 0, false, onPress, null);
	}

	/** The line under the name doesn't fit. */
	private boolean cutOff() {
		return Look.font().width(line) > width - 42;
	}

	private void corner(String word, int color) {
		corner = word;
		cornerColor = color;
	}

	@Override
	boolean takes(int button) {
		return button == LEFT || button == RIGHT && onMore != null;
	}

	@Override
	void press(int button) {
		if (button == RIGHT) onMore.run();
		else onPress.run();
	}

	@Override
	void paint(GuiGraphicsExtractor g, float over) {
		int own = now ? Look.GOOD : tone;
		int fill = own == 0 ? Look.CARD : Look.mix(Look.CARD, own, 0.16f);
		Look.box(g, getX(), getY(), width, height, active ? Look.mix(fill, Look.CARD_OVER, over * 0.8f) : Look.fade(fill, 0x90), own == 0 ? Look.mix(Look.EDGE, Look.EDGE_OVER, over) : Look.mix(Look.mix(Look.CARD, own, 0.55f), own, over));
		// The picture grows a little under the mouse.
		float size = 1.5f + over * 0.18f;
		Look.item(g, icon, getX() + 6 - Math.round(over * 1.4f), getY() + 6 - Math.round(over * 1.4f), size);
		int x = getX() + 36, room = getRight() - x - 6;
		Look.text(g, getMessage(), x, getY() + 9, room - (corner == null ? 0 : Look.font().width(corner) + 4), own != 0 ? Look.mix(own, 0xFFFFFFFF, 0.35f) : Look.TEXT);
		Look.text(g, line, x, getY() + 20, room, Look.QUIET);
		if (corner != null) g.text(Look.font(), corner, getRight() - 5 - Look.font().width(corner), getY() + 4, cornerColor, false);
	}
}
