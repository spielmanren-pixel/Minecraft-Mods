package dev.matchpoint.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractContainerWidget;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.layouts.Layout;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

/**
 * A page that scrolls when it doesn't fit. Where it is changes at once, for clicks, and what's seen glides after it.
 * The first time, its rows come in one after another.
 */
final class Scroller extends AbstractContainerWidget {
	static final int BAR = 5;
	private final Layout content;
	private final List<AbstractWidget> children = new ArrayList<>();
	private final Motion.Glide shown = new Motion.Glide(0.13);
	private final Line line = new Line();
	private double came;
	/** From where its rows come in: 1 from below, -1 from above, 0 when they're just there. */
	private int from;
	/** What's behind it, for where it fades out at the top and the bottom. */
	private int behind = Look.WINDOW;

	Scroller(Layout content, int x, int y, int width, int height) {
		super(x, y, width, height, Component.empty(), defaultSettings(34));
		this.content = content;
		content.arrangeElements();
		content.visitWidgets(children::add);
		place();
	}

	Scroller come(int from) {
		this.from = from;
		came = Motion.now();
		return this;
	}

	Scroller on(int color) {
		behind = color;
		return this;
	}

	/** Goes there without gliding. */
	void jump(double to) {
		setScrollAmount(to);
		shown.jump((float) scrollAmount());
	}

	private void place() {
		content.setPosition(getX(), getY() - (int) scrollAmount());
	}

	@Override
	public void setX(int x) {
		super.setX(x);
		if (content != null) place();
	}

	@Override
	public void setY(int y) {
		super.setY(y);
		if (content != null) place();
	}

	@Override
	public void setScrollAmount(double to) {
		double before = scrollAmount();
		super.setScrollAmount(to);
		if (content == null) return;
		if (before != scrollAmount()) line.moved();
		place();
	}

	@Override
	protected int contentHeight() {
		return content == null ? 0 : content.getHeight() + 4;
	}

	double getScrollAmount() {
		return scrollAmount();
	}

	boolean scrolls() {
		return contentHeight() > height;
	}

	@Override
	public List<? extends GuiEventListener> children() {
		return children;
	}

	List<AbstractWidget> widgets() {
		return children;
	}

	/** With the keyboard, whatever is chosen has to be in view. */
	@Override
	public void setFocused(GuiEventListener focused) {
		super.setFocused(focused);
		if (!(focused instanceof AbstractWidget w) || !Minecraft.getInstance().getLastInputType().isKeyboard()) return;
		if (w.getY() < getY() + 6) setScrollAmount(scrollAmount() - (getY() + 6 - w.getY()));
		else if (w.getBottom() > getBottom() - 6) setScrollAmount(scrollAmount() + w.getBottom() - getBottom() + 6);
	}

	@Override
	protected int scrollBarX() {
		return getRight() - BAR - 1;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
		float at = shown.to((float) scrollAmount()), off = Draw.snap((float) scrollAmount() - at);
		g.enableScissor(getX() - 4, getY(), getRight() + 2, getBottom());
		g.pose().pushMatrix();
		g.pose().translate(0, off);
		float whole = Draw.alpha;
		for (AbstractWidget child : children) {
			if (child.getBottom() + off < getY() - 8 || child.getY() + off > getBottom() + 8) continue;
			float in = from == 0 ? 1 : Motion.out(Motion.since(came + Math.clamp((child.getY() - getY()) * 0.0007, 0, 0.22), 0.24));
			if (in >= 1) {
				child.extractRenderState(g);
				continue;
			}
			if (in <= 0) continue;
			Draw.alpha = whole * in;
			g.pose().pushMatrix();
			g.pose().translate(0, (1 - in) * 12 * from);
			child.extractRenderState(g);
			g.pose().popMatrix();
			Draw.alpha = whole;
		}
		g.pose().popMatrix();
		int most = maxScrollAmount();
		if (most > 0) {
			if (at > 1) Draw.down(g, getX() - 4, getY(), width, Math.min(14, at), behind, behind & 0xFFFFFF);
			if (at < most - 1) Draw.down(g, getX() - 4, getBottom() - Math.min(18, most - at), width, Math.min(18, most - at), behind & 0xFFFFFF, behind);
			line.draw(g, this, isHovered(), at, most, contentHeight());
		}
		g.disableScissor();
	}

	/** The thin line on the right that shows where something that scrolls is. It gets thicker under the mouse. */
	static final class Line {
		private final Motion.Glide seen = new Motion.Glide(0.2, 0);
		private double moved = -10;

		void moved() {
			moved = Motion.now();
		}

		void draw(GuiGraphicsExtractor g, AbstractWidget of, boolean hovered, float at, int most, int content) {
			boolean near = hovered && g.mouseX() >= of.getRight() - BAR - 5;
			float lit = seen.to(near ? 1 : hovered || Motion.now() - moved < 1 ? 0.55f : 0.3f), thick = 2 + 2 * Math.max(0, lit - 0.55f) / 0.45f;
			float room = of.getHeight() - 8, tall = Math.max(18, room * of.getHeight() / Math.max(1, content)), y = of.getY() + 4 + (room - tall) * at / Math.max(1, most);
			Draw.round(g, of.getRight() - 1 - thick, y, thick, tall, thick / 2, Look.fade(0xFFFFFF, Math.round(0x90 * lit)));
		}
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
	}
}
