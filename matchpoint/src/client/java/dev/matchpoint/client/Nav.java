package dev.matchpoint.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** One of the pages in the strip on the left. */
final class Nav extends Piece {
	/** The light behind the page that's open. It slides along when another one is. */
	private static final Motion.Glide AT = new Motion.Glide(0.17);

	private final String icon;
	private final boolean open;
	private final Runnable onPress;
	private final Motion.Glide lit = new Motion.Glide(0.17);

	Nav(int x, int y, int width, int height, String label, String icon, boolean open, Runnable onPress) {
		super(width, height, Component.literal(label));
		setX(x);
		setY(y);
		this.icon = icon;
		this.open = open;
		this.onPress = onPress;
	}

	@Override
	void press(int button) {
		onPress.run();
	}

	@Override
	void paint(GuiGraphicsExtractor g, float over) {
		int accent = Look.accent();
		float on = lit.to(open ? 1 : 0), middle = getY() + height / 2f;
		if (open) {
			float y = AT.to(getY());
			Draw.round(g, getX(), y, width, height, Look.ROUND, Look.mix(Look.SIDE, accent, 0.20f));
			Draw.round(g, getX(), y + height / 2f - 5, 2, 10, 1, accent);
		} else if (over > 0) Draw.round(g, getX(), getY(), width, height, Look.ROUND, Look.fade(0xFFFFFF, 0.06f * over));
		boolean words = width > 40;
		int shade = Look.mix(Look.mix(Look.QUIET, Look.TEXT, over), Look.mix(accent, 0xFFFFFFFF, 0.35f), on);
		Type.icon(g, icon, words ? getX() + 15 : getX() + width / 2f, middle, shade);
		if (words) Type.STRONG.left(g, getMessage(), getX() + 29, middle, width - 34, Look.mix(shade, Look.TEXT, on * 0.7f));
	}
}
