package dev.matchpoint.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Something to type in. It's the game's own, so everything works the way it does anywhere else, with a frame like the rest. */
final class Field extends EditBox {
	private final String icon;
	private final Motion.Glide over = new Motion.Glide(0.12, 0), on = new Motion.Glide(0.15, 0);

	/** @param icon one of those in {@link Glyph}, or null */
	Field(int x, int y, int width, int height, String name, String hint, String icon) {
		super(Type.BODY.font, x, y, width, height, Component.literal(name));
		this.icon = icon;
		setBordered(false);
		setTextShadow(false);
		setTextColor(Look.TEXT);
		if (hint != null) setHint(Component.literal(hint).withStyle(s -> s.withColor(Look.FAINT & 0xFFFFFF)));
	}

	private int in() {
		return icon == null ? 8 : 21;
	}

	@Override
	public int getInnerWidth() {
		return width - in() - 8;
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		super.onClick(new MouseButtonEvent(event.x() - in(), event.y(), event.buttonInfo()), doubleClick);
	}

	@Override
	protected void onDrag(MouseButtonEvent event, double x, double y) {
		super.onDrag(new MouseButtonEvent(event.x() - in(), event.y(), event.buttonInfo()), x, y);
	}

	@Override
	public void extractWidgetRenderState(GuiGraphicsExtractor g) {
		float lit = over.to(isHovered() ? 1 : 0), typing = on.to(isFocused() ? 1 : 0), r = Math.min(6, height / 3.4f);
		Draw.round(g, getX(), getY(), width, height, r, Look.mix(0xFF0B0E15, Look.DEEP, lit));
		Draw.ring(g, getX(), getY(), width, height, r, Look.mix(Look.mix(Look.EDGE, Look.EDGE_OVER, lit), Look.accent(), typing));
		if (icon != null) Type.BODY.icon(g, icon, getX() + 12, getY() + height / 2f, Look.mix(Look.FAINT, Look.accent(), typing));
		if (Draw.alpha < 0.5f) return;
		g.pose().pushMatrix();
		g.pose().translate(in(), Draw.snap(height / 2f + Type.BODY.caps() / 2 - 7));
		super.extractWidgetRenderState(g);
		g.pose().popMatrix();
	}
}
