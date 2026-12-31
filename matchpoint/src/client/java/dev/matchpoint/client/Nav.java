package dev.matchpoint.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** One of the tabs at the top. */
final class Nav extends Piece {
	/** The line under the page that's open. It slides along when another one is. */
	private static final Motion.Glide AT = new Motion.Glide(0.17), WIDE = new Motion.Glide(0.17);

	/** An item, or null when there's only room for words. */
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

	/** How much room it takes. */
	static int width(String label, boolean picture) {
		return (int) Math.ceil(Type.STRONG.width(label)) + (picture ? 38 : 16);
	}

	@Override
	void press(int button) {
		onPress.run();
	}

	@Override
	void paint(GuiGraphicsExtractor g, float over) {
		float on = lit.to(open ? 1 : 0), middle = getY() + height / 2f, words = Type.STRONG.width(getMessage().getString()), all = words + (icon == null ? 0 : 21), x = getX() + (width - all) / 2;
		if (over > 0 && !open) Draw.round(g, getX() + 1, getY() + 4, width - 2, height - 8, Look.ROUND, Look.fade(0xFFFFFF, 0.06f * over));
		if (icon != null) Type.icon(g, icon, x + 8, middle, Look.TEXT);
		Type.STRONG.left(g, getMessage(), x + all - words, middle, words + 2, Look.mix(Look.mix(Look.QUIET, Look.TEXT, over), Look.TEXT, on));
		if (open) Draw.rect(g, AT.to(x - 3), getY() + height - 1.5f, WIDE.to(all + 6), 2, Look.accent());
	}
}
