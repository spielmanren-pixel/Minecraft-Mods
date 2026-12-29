package dev.matchpoint.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** One of the pages in the strip on the left. */
final class Nav extends Piece {
	private final ItemStack icon;
	private final boolean open, gold;
	private final Runnable onPress;
	/** Something on that page isn't how it starts. */
	boolean dot;

	Nav(int x, int y, int width, int height, String label, String icon, boolean open, boolean gold, Runnable onPress) {
		super(width, height, Component.literal(label));
		setX(x);
		setY(y);
		this.icon = Look.picture(icon);
		this.open = open;
		this.gold = gold;
		this.onPress = onPress;
	}

	@Override
	void press(int button) {
		onPress.run();
	}

	@Override
	void paint(GuiGraphicsExtractor g, float over) {
		int accent = gold ? Look.GOLD : Look.ACCENT;
		if (open || over > 0) g.fill(getX(), getY(), getRight(), getBottom(), open ? Look.fade(accent, 0x30) : Look.fade(0xFFFFFF, Math.round(over * 0x18)));
		if (open) g.fill(getX(), getY(), getX() + 2, getBottom(), accent);
		boolean words = width > 40;
		// Small windows get small pictures, so all pages still fit.
		float size = height >= 18 ? 1 : (height - 2) / 16f;
		int wide = Math.round(16 * size);
		int x = words ? getX() + 6 : getX() + (width - wide) / 2;
		Look.item(g, icon, x, getY() + (height - wide) / 2, size);
		if (words) Look.text(g, getMessage(), x + wide + 5, getY() + (height - 8) / 2, getRight() - x - wide - 12, open ? Look.mix(accent, 0xFFFFFFFF, 0.55f) : Look.mix(gold ? 0xFFC9A24A : 0xFFB4C0D4, 0xFFFFFFFF, over));
		if (dot) g.fill(getRight() - 6, getY() + height / 2 - 1, getRight() - 4, getY() + height / 2 + 1, Look.ACCENT);
	}
}
