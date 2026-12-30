package dev.matchpoint.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** One of the pages in the strip on the left. */
final class Nav extends Piece {
	/** The light behind the page that's open. It slides along when another one is. */
	private static final Motion.Glide AT = new Motion.Glide(0.17);

	private final String icon;
	private final boolean open;
	private final int color;
	private final Runnable onPress;
	private final Motion.Glide lit = new Motion.Glide(0.17);
	/** Something on that page isn't how it starts. */
	boolean dot;

	/** @param color its own, or 0 for that of the game */
	Nav(int x, int y, int width, int height, String label, String icon, boolean open, int color, Runnable onPress) {
		super(width, height, Component.literal(label));
		setX(x);
		setY(y);
		this.icon = icon;
		this.open = open;
		this.color = color;
		this.onPress = onPress;
	}

	@Override
	void press(int button) {
		onPress.run();
	}

	@Override
	void paint(GuiGraphicsExtractor g, float over) {
		int accent = color == 0 ? Look.accent() : color;
		float on = lit.to(open ? 1 : 0), middle = getY() + height / 2f;
		if (open) {
			float y = AT.to(getY());
			Draw.round(g, getX(), y, width, height, 5, Look.mix(Look.SIDE, accent, 0.20f));
			Draw.round(g, getX(), y + height / 2f - 5, 2, 10, 1, accent);
		} else if (over > 0) Draw.round(g, getX(), getY(), width, height, 5, Look.fade(0xFFFFFF, 0.06f * over));
		boolean words = width > 40;
		Type size = height >= 17 ? Type.TITLE : Type.STRONG;
		int shade = Look.mix(Look.mix(color == 0 ? Look.QUIET : Look.mix(Look.QUIET, color, 0.6f), Look.TEXT, over), Look.mix(accent, 0xFFFFFFFF, 0.35f), on);
		size.icon(g, icon, words ? getX() + 14 : getX() + width / 2f, middle, shade);
		if (words) Type.STRONG.left(g, getMessage(), getX() + 26, middle, width - 34, Look.mix(shade, Look.TEXT, on * 0.7f));
		if (dot) Draw.circle(g, getRight() - 7, middle, 1.5f, Look.fade(accent, 0.9f));
	}
}
