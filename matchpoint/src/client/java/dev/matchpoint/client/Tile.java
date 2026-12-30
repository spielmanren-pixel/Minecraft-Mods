package dev.matchpoint.client;

import dev.matchpoint.Mode;
import dev.matchpoint.Presets;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/** A game or a preset to click. */
final class Tile extends Piece {
	static final int HEIGHT = 40;

	private final ItemStack icon;
	private final List<FormattedCharSequence> lines;
	private final boolean now;
	private final int tone;
	private final Runnable onPress, onMore;
	private final Motion.Glide lit = new Motion.Glide(0.2);
	/** A small word in the corner, or null. */
	private String corner;
	private int cornerColor;

	/** @param onMore what a right-click does, or null */
	Tile(int width, String label, String line, String icon, int tone, boolean now, Runnable onPress, Runnable onMore) {
		super(width, HEIGHT, Component.literal(label));
		this.icon = Look.picture(icon);
		List<FormattedCharSequence> all = Type.SMALL.lines(line == null ? "" : line, width - 46);
		lines = all.size() <= 2 ? all : List.of(all.getFirst(), Type.sharp(Component.literal(Type.SMALL.cut(rest(line, width - 46), width - 48))));
		this.tone = tone;
		this.now = now;
		this.onPress = onPress;
		this.onMore = onMore;
	}

	/** What's left of a line after what fits on the first one. */
	private static String rest(String line, float room) {
		String first = Type.SMALL.font.plainSubstrByWidth(line, (int) room);
		int space = first.lastIndexOf(' ');
		return line.substring(space > 0 ? space + 1 : first.length());
	}

	static Tile of(Mode mode, int width, boolean now, List<String> wanted, Runnable onPress) {
		Tile tile = new Tile(width, mode.label(), mode.line(), mode.icon(), Mode.tint(mode.goal()), now, onPress, null);
		if (wanted == null || wanted.isEmpty()) return tile;
		tile.corner(Glyph.HEART + " " + wanted.size(), Look.PINK);
		return tile.tip(String.join(", ", wanted) + (wanted.size() == 1 ? " wants this" : " want this"));
	}

	static Tile of(Presets.Shown preset, int width, boolean now, boolean changed, Runnable onPress, Runnable onMore) {
		Tile tile = new Tile(width, preset.name, preset.line, preset.icon, Look.GOLD, now, onPress, onMore);
		if (now && changed) tile.corner("changed", Look.GOLD);
		return tile.tip("Right-click to change it");
	}

	/** One of the last few games. */
	static Tile lately(Presets.Shown game, int width, Runnable onPress) {
		return new Tile(width, game.name, game.line, game.icon, Look.SKY, false, onPress, null);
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
	float round() {
		return 6;
	}

	@Override
	void paint(GuiGraphicsExtractor g, float over) {
		int x = getX(), y = getY();
		float on = lit.to(now ? 1 : 0), most = Math.max(on, over);
		if (!active) Draw.round(g, x, y, width, height, 6, Look.fade(Look.CARD, 0x80));
		else Draw.round(g, x, y, width, height, 6, Look.mix(Look.mix(Look.CARD, Look.CARD_OVER, over), Look.mix(Look.CARD, tone, 0.22f), on));
		// Its own color comes up from the picture under the mouse.
		if (most > 0 && active) {
			Draw.only(g, x + 1, y + 1, width - 2, height - 2);
			Draw.glow(g, x + 20, y + 20, 58, 34, Look.fade(tone, 0.26f * most));
			g.disableScissor();
			Draw.ring(g, x, y, width, height, 6, Look.fade(tone, 0.75f * most));
		}
		Draw.round(g, x + 7, y + 7, 26, 26, 7, Look.mix(Look.DEEP, Look.mix(Look.DEEP, tone, 0.30f), most));
		float up = over * 1.5f, size = 1 + 0.12f * over;
		Look.item(g, icon, x + 12 - 8 * (size - 1), y + 12 - 8 * (size - 1) - up, size);
		float at = x + 40, room = width - 46 - (corner == null ? now ? 12 : 0 : Type.SMALL.width(corner) + 5);
		boolean two = lines.size() > 1;
		Type name = Type.STRONG.fit(getMessage(), room);
		name.at(g, name.cut(getMessage(), room), at, y + (two ? 12.5f : 18), active ? Look.mix(Look.TEXT, Look.mix(tone, 0xFFFFFFFF, 0.55f), on) : Look.QUIET);
		for (int i = 0; i < Math.min(2, lines.size()); i++) Type.SMALL.at(g, lines.get(i), at, y + (two ? 23 : 29) + i * 9.5f, active ? Look.mix(Look.QUIET, 0xFFC4CEDD, over) : Look.FAINT);
		if (corner != null) Type.SMALL.at(g, corner, getRight() - 7 - Type.SMALL.width(corner), y + 12.5f, cornerColor);
		else if (on > 0) Type.STRONG.icon(g, Glyph.CHECK, getRight() - 12, y + 10, Look.fade(tone, on));
	}
}
