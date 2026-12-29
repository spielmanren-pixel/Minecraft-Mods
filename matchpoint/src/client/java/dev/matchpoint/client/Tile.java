package dev.matchpoint.client;

import dev.matchpoint.Ready;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** A ready-made game to click. */
final class Tile extends Piece {
	static final int HEIGHT = 36;

	private final ItemStack icon;
	private final String line;
	private final boolean now, star;
	private final int tone;
	private final Runnable onPress, onStar;

	Tile(int width, String label, String line, String icon, int tone, boolean now, boolean star, Runnable onPress, Runnable onStar) {
		super(width, HEIGHT, Component.literal(label));
		this.icon = Look.picture(icon);
		this.line = line;
		this.tone = tone;
		this.now = now;
		this.star = star;
		this.onPress = onPress;
		this.onStar = onStar;
	}

	static Tile of(Ready ready, int width, boolean now, boolean star, Runnable onPress, Runnable onStar) {
		Tile tile = new Tile(width, ready.label(), ready.line(), ready.icon(), 0, now, star, onPress, onStar);
		return tile.tip(ready.line() + ".\n\n" + ready.goal().help + "\n\n" + ready.players() + ".\nRight-click: " + (star ? "not a favorite any more" : "keep it with your favorites"));
	}

	@Override
	boolean takes(int button) {
		return button == LEFT || button == RIGHT && onStar != null;
	}

	@Override
	void press(int button) {
		if (button == RIGHT) onStar.run();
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
		Look.text(g, getMessage(), x, getY() + 9, room - (star ? 9 : 0), own != 0 ? Look.mix(own, 0xFFFFFFFF, 0.35f) : Look.TEXT);
		Look.text(g, line, x, getY() + 20, room, Look.QUIET);
		if (star) g.text(Look.font(), "\u2605", getRight() - 11, getY() + 4, Look.GOLD, false);
	}
}
