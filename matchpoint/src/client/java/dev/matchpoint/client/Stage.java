package dev.matchpoint.client;

import com.mojang.blaze3d.platform.Window;
import dev.matchpoint.Guard;
import dev.matchpoint.Matchpoint;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * What every screen of the mod stands on. It has a size of its own that always fits the window, whatever the game's
 * interface is set to. Screens come in softly, lie on top of the one they were opened from, and fade away again.
 */
abstract class Stage extends Screen {
	private static final double COMES = 0.2, GOES = 0.14;
	/** The one that was just closed. It's still seen for a moment. */
	private static Stage leaving;
	private static double left;

	/** Where closing it goes, or null for back to the game. */
	final Screen parent;
	private double opened = -1;
	private boolean done;

	Stage(Screen parent, Component title) {
		super(Minecraft.getInstance(), Type.BODY.font, title);
		this.parent = parent;
	}

	/** Puts everything on it. */
	abstract void build();

	/** What lies under everything else on it. */
	abstract void ground(GuiGraphicsExtractor g);

	/** What lies over everything else on it. */
	void above(GuiGraphicsExtractor g) {
	}

	/** Whether the screen it was opened from can still be seen behind it. */
	boolean onTop() {
		return parent instanceof Stage;
	}

	// Size

	/** How many pixels of the screen one of the interface's is. About 640 by 360 of them always fit. */
	static int fitting(int wide, int high) {
		int fits = (int) Math.round(Math.min(wide / 600.0, high / 350.0) + Taste.size() * 0.75 - 0.1);
		return Math.clamp(fits, high >= 420 && wide >= 640 ? 2 : 1, 8);
	}

	@Override
	protected final void init() {
		Window window = minecraft.getWindow();
		int scale = fitting(window.getWidth(), window.getHeight());
		if (window.getGuiScale() != scale) window.setGuiScale(scale);
		width = window.getGuiScaledWidth();
		height = window.getGuiScaledHeight();
		Type.scale = scale;
		if (opened < 0) opened = Motion.now();
		done = false;
		safely(this::build);
	}

	/** The game's own size again. */
	private void giveBack() {
		Window window = minecraft.getWindow();
		int own = window.calculateScale(minecraft.options.guiScale().get(), minecraft.options.forceUnicodeFont().get());
		if (window.getGuiScale() != own) window.setGuiScale(own);
	}

	@Override
	public void removed() {
		super.removed();
		giveBack();
		if (done) {
			leaving = this;
			left = Motion.now();
		}
	}

	@Override
	public void onClose() {
		done = true;
		minecraft.gui.setScreen(parent);
	}

	/** Back to where it was opened from, without anything a screen does when it's closed by hand. */
	final void back() {
		done = true;
		minecraft.gui.setScreen(parent);
	}

	/** All the way back to the game. */
	void leave() {
		done = true;
		minecraft.gui.setScreen(null);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** What's drawn last lies on top, so that's what gets the click. The game would ask what was added first. */
	@Override
	public Optional<GuiEventListener> getChildAt(double x, double y) {
		List<? extends GuiEventListener> all = children();
		for (int i = all.size() - 1; i >= 0; i--) if (all.get(i).isMouseOver(x, y)) return Optional.of(all.get(i));
		return Optional.empty();
	}

	// Drawing

	@Override
	public void extractBackground(GuiGraphicsExtractor g) {
		extractBlurredBackground(g);
		float in = bottom().in();
		g.fillGradient(0, 0, width, height, Look.fade(0x05070C, Math.round(0x9C * in)), Look.fade(0x05070C, Math.round(0xC8 * in)));
	}

	/** The first one of those that lie on top of each other. */
	private Stage bottom() {
		Stage at = this;
		while (at.onTop()) at = (Stage) at.parent;
		return at;
	}

	private float in() {
		return Motion.out(Motion.since(opened, COMES));
	}

	// When something goes wrong

	private static boolean broken;
	private static int mistakes;

	/** Whatever goes wrong in here closes the page, and never the game. */
	static void safely(Runnable part) {
		try {
			part.run();
		} catch (RuntimeException e) {
			if (Guard.strict) throw e;
			// The log says it often enough, but not twenty times a second.
			if (!broken && (Guard.loud || mistakes++ < 5)) Matchpoint.LOGGER.error("Something went wrong on a page of Matchpoint", e);
			broken = true;
			leaving = null;
			tip = null;
			Draw.alpha = 1;
		}
	}

	/** Closes a page that something went wrong on. */
	static void tidy(Minecraft client) {
		if (!broken) return;
		broken = false;
		if (!(client.gui.screen() instanceof Stage)) return;
		client.gui.setScreen(null);
		if (client.player != null) client.player.sendSystemMessage(Component.literal("Something went wrong on that page, so it closed. Just open it again.").withStyle(ChatFormatting.YELLOW));
	}

	@Override
	public final void tick() {
		safely(this::step);
	}

	/** Twenty times a second. */
	void step() {
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		if (!broken) safely(() -> draw(g));
	}

	private void draw(GuiGraphicsExtractor g) {
		Type.scale = minecraft.getWindow().getGuiScale();
		tip = null;
		if (onTop()) under(g, (Stage) parent);
		else leaving(g, false);
		whole(g, in(), true);
		if (leaving != null && leaving.parent == this) leaving(g, true);
		hint(g);
	}

	/** Those it lies on, darker and without anything reacting to the mouse. */
	private void under(GuiGraphicsExtractor g, Stage stage) {
		if (stage.width != width || stage.height != height) {
			stage.init(width, height);
		}
		g.extractWithoutMouse(() -> {
			if (stage.onTop()) under(g, (Stage) stage.parent);
			stage.whole(g, 1, false);
		});
		g.nextStratum();
		g.fill(0, 0, width, height, Look.fade(0x05070C, Math.round(0xA0 * in())));
		g.nextStratum();
	}

	/** It's a little smaller and lighter the first moments, and the same the other way round once it's closed. */
	private void whole(GuiGraphicsExtractor g, float there, boolean live) {
		if (there <= 0.01f) return;
		float before = Draw.alpha, size = 0.965f + 0.035f * there;
		Draw.alpha = before * there;
		g.pose().pushMatrix();
		if (there < 1) {
			g.pose().translate(width / 2f, height / 2f + (1 - there) * 6);
			g.pose().scale(size, size);
			g.pose().translate(-width / 2f, -height / 2f);
		}
		ground(g);
		super.extractRenderState(g);
		if (live) above(g);
		g.pose().popMatrix();
		Draw.alpha = before;
	}

	/** What was closed a moment ago, on its way out. */
	private static void leaving(GuiGraphicsExtractor g, boolean child) {
		Stage stage = leaving;
		if (stage == null) return;
		float gone = Motion.since(left, GOES);
		if (gone >= 1 || Minecraft.getInstance().level == null || !child && stage.parent instanceof Stage) {
			if (gone >= 1) leaving = null;
			return;
		}
		g.nextStratum();
		g.extractWithoutMouse(() -> stage.whole(g, 1 - gone * gone, false));
	}

	/** Over the game, for a screen that was closed. */
	static void overGame(GuiGraphicsExtractor g) {
		Minecraft client = Minecraft.getInstance();
		if (leaving == null || client.gui.screen() != null) return;
		int own = client.getWindow().getGuiScale(), was = fitting(client.getWindow().getWidth(), client.getWindow().getHeight());
		Type.scale = was;
		g.pose().pushMatrix();
		g.pose().scale(was / (float) own, was / (float) own);
		safely(() -> leaving(g, true));
		g.pose().popMatrix();
		Type.scale = own;
	}

	// A few words about whatever the mouse is on

	private static List<FormattedCharSequence> tip, shownTip;
	private static Object tipOf;
	private static double tipSince;
	private static int tipX, tipY, tipHigh;

	/** Shows this under the mouse, once it has been on it for a moment. Has to be said again every time it's drawn. */
	static void tip(Object of, List<FormattedCharSequence> lines) {
		tip = lines;
		if (tipOf != of) {
			tipOf = of;
			tipSince = Motion.now();
		}
	}

	static void tip(Object of, String text) {
		tip(of, Type.SMALL.lines(text, 190));
	}

	/** The same, at once: for things that have no other way to say what they are. */
	static void tipNow(Object of, List<FormattedCharSequence> lines) {
		tip(of, lines);
		tipSince = Math.min(tipSince, Motion.now() - 0.35);
	}

	private void hint(GuiGraphicsExtractor g) {
		if (tip == null || tip.isEmpty()) {
			tipOf = null;
			return;
		}
		float in = Motion.out(Motion.since(tipSince + 0.35, 0.12));
		if (in <= 0) return;
		float wide = 0;
		for (FormattedCharSequence line : tip) wide = Math.max(wide, Type.SMALL.width(line));
		float w = wide + 14, h = tip.size() * 11 + 9;
		float x = Math.clamp(g.mouseX() + 9, 4, Math.max(4, width - w - 4)), y = g.mouseY() + 14;
		if (y + h > height - 4) y = Math.max(4, g.mouseY() - h - 6);
		g.nextStratum();
		Draw.alpha = in;
		y += (1 - in) * 3;
		Draw.shadow(g, x, y + 2, w, h, 9, 0x90000000);
		Draw.round(g, x, y, w, h, Look.ROUND, 0xFF323438);
		Draw.ring(g, x, y, w, h, Look.ROUND, 0xFF4F5257);
		for (int i = 0; i < tip.size(); i++) Type.SMALL.at(g, tip.get(i), x + 7, y + 12.5f + i * 11, Look.TEXT);
		Draw.alpha = 1;
	}
}
