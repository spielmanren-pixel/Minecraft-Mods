package dev.matchpoint.client;

import dev.matchpoint.Recap;
import dev.matchpoint.RecapInfo;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ScrollableLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * How the round went, or the match, or the whole evening. It opens by itself when one is over, closes by itself too,
 * and stays open for whoever touches it. What's on it is up to the settings.
 */
final class SummaryScreen extends Screen {
	private static final int HEAD = 42, TABS = 19, BAR = 32, GAP = 6;

	private final Screen parent;
	private RecapInfo info;
	private SummaryParts parts;
	private long since = System.currentTimeMillis();
	/** Still there because nobody touched it yet. */
	private boolean leaving;
	private long opened = since;
	private ScrollableLayout scroll;
	private double scrolled;
	private Flat close;
	/** Said good game or ready, so the button says so until the server knows. */
	private boolean saidGg, saidReady;
	private int x0, y0, wide, high;

	SummaryScreen(Screen parent, RecapInfo info) {
		super(Component.literal("Summary"));
		this.parent = parent;
		take(info);
	}

	private void take(RecapInfo info) {
		this.info = info;
		leaving = info.byItself && info.seconds > 0;
		parts = new SummaryParts(info, since, true);
		parts.onPlayer = MatchpointClient.state.allowed || MatchpointClient.friendMode() ? id -> {
			StatsTab.tab = StatsTab.YOU;
			StatsTab.who = id;
			StatsTab.ask();
			minecraft.gui.setScreen(MatchpointScreen.onStats(this));
		} : null;
		parts.onRound = id -> MatchpointClient.send("recap", "round:" + id);
	}

	/** One that came while something else was open, and until when it's still worth showing. */
	private static RecapInfo waiting;
	private static long waitsUntil;

	/** Whatever was open is closed, so now there's room for it. */
	static void tickWaiting() {
		if (waiting == null || Minecraft.getInstance().gui.screen() != null) return;
		RecapInfo info = waiting;
		waiting = null;
		if (System.currentTimeMillis() < waitsUntil) show(info);
	}

	/** The server sent one, because it's time or because someone asked. */
	static void show(RecapInfo info) {
		Minecraft client = Minecraft.getInstance();
		Screen open = client.gui.screen();
		if (open instanceof SummaryScreen summary) {
			summary.other(info);
			return;
		}
		// Whoever is typing or has something else open isn't interrupted. There's a button in chat as well.
		if (info.byItself && open != null) {
			waiting = info;
			waitsUntil = System.currentTimeMillis() + 12_000;
			return;
		}
		waiting = null;
		client.gui.setScreen(new SummaryScreen(open instanceof MatchpointScreen ? open : null, info));
	}

	/** Off to another world. */
	static void forget() {
		waiting = null;
	}

	/** Something else begins. */
	static void over() {
		waiting = null;
		Minecraft client = Minecraft.getInstance();
		if (client.gui.screen() instanceof SummaryScreen) client.gui.setScreen(null);
	}

	/** Another one, in the same window. */
	private void other(RecapInfo now) {
		boolean same = now.recap.id == info.recap.id && now.tab.equals(info.tab);
		if (!same) {
			since = System.currentTimeMillis();
			scrolled = 0;
		} else if (scroll != null) scrolled = scroll.getScrollAmount();
		saidGg = saidReady = false;
		take(now);
		rebuildWidgets();
	}

	private Recap recap() {
		return info.recap;
	}

	@Override
	protected void init() {
		wide = Math.min(width - 12, 640);
		high = Math.min(height - 12, 420);
		x0 = (width - wide) / 2;
		y0 = (height - high) / 2;
		boolean tabs = info.match || info.all || info.count > 1;
		int head = HEAD + (tabs ? TABS : 0);
		addRenderableWidget(new Look.Window(x0, y0, wide, high, 0, BAR));
		addRenderableWidget(new Top(wide - 2, HEAD - 2)).setPosition(x0 + 1, y0 + 1);
		if (tabs) addTabs();
		int room = wide - 26, top = y0 + head + 1;
		LinearLayout body = LinearLayout.horizontal().spacing(GAP + 2);
		boolean two = room >= 400;
		int narrow = two ? Math.clamp(room * 2 / 5, 160, 230) : room, broad = two ? room - narrow - GAP - 2 : room;
		LinearLayout left = LinearLayout.vertical().spacing(2), right = LinearLayout.vertical().spacing(2);
		boolean any = false, beside = false;
		for (Recap.Part part : info.parts) {
			if (part == null) continue;
			boolean aside = two && !part.wide;
			List<Piece> pieces = parts.build(part, aside ? narrow : broad);
			for (Piece piece : pieces) (aside ? right : left).addChild(piece);
			any |= !pieces.isEmpty();
			beside |= aside && !pieces.isEmpty();
			if (!pieces.isEmpty()) (aside ? right : left).addChild(new Still.Gap(10, 3));
		}
		if (!any) left.addChild(new Still.Words(0, 0, room, 20, Component.literal("Nothing is turned on for this page. What's on it? is at the bottom."), Look.QUIET));
		body.addChild(left);
		if (beside) body.addChild(right);
		scroll = new ScrollableLayout(minecraft, body, Math.max(40, high - head - BAR - 4));
		scroll.arrangeElements();
		scroll.setPosition(x0 + 10, top);
		scroll.arrangeElements();
		scroll.visitWidgets(this::addRenderableWidget);
		scroll.setScrollAmount(scrolled);
		addButtons();
	}

	private void addTabs() {
		int x = x0 + 9, y = y0 + HEAD, each = Math.min(92, (wide - 70) / 3);
		record Tab(String key, String name, String icon, boolean shown) {
		}
		for (Tab tab : List.of(new Tab("round", "Round", "paper", true), new Tab("match", "Match", "golden_helmet", info.match), new Tab("all", "This evening", "clock", info.all))) {
			if (!tab.shown) continue;
			Flat button = addRenderableWidget(Flat.builder(Component.literal(tab.name), b -> ask(tab.key)).bounds(x, y, each, 17).build());
			button.chosen = info.tab.equals(tab.key);
			x += each + 3;
		}
		if (!info.tab.equals("round") || info.count < 2) return;
		Flat before = addRenderableWidget(Flat.builder(Component.literal("<"), b -> step(-1)).bounds(x0 + wide - 50, y, 19, 17).tooltip(MatchpointScreen.tooltip("The round before. The left arrow key does it too.")).build());
		Flat after = addRenderableWidget(Flat.builder(Component.literal(">"), b -> step(1)).bounds(x0 + wide - 28, y, 19, 17).tooltip(MatchpointScreen.tooltip("The round after. The right arrow key does it too.")).build());
		before.active = info.index > 0;
		after.active = info.index >= 0 && info.index < info.count - 1;
	}

	private void ask(String which) {
		touched();
		MatchpointClient.send("recap", which);
	}

	private void step(int by) {
		int to = info.index + by;
		if (info.tab.equals("round") && to >= 0 && to < info.ids.size()) ask("round:" + info.ids.get(to));
	}

	private void addButtons() {
		record Button(String label, String help, int tone, Consumer<Flat> press) {
		}
		List<Button> all = new ArrayList<>();
		if (info.next > 0 && info.ready && !saidReady) all.add(new Button("I'm ready", "The next round starts sooner once everyone is ready.", Look.GOOD, b -> {
			saidReady = true;
			minecraft.player.connection.sendCommand("ready");
			onClose();
		}));
		else if (info.again) all.add(new Button("Play again", "The same game once more, as soon as everyone wants it.", Look.GOOD, b -> {
			minecraft.player.connection.sendCommand("mp again");
			onClose();
		}));
		if (info.gg && !saidGg) all.add(new Button("Say gg", "Tells everyone: good game.", 0, b -> {
			saidGg = true;
			b.setMessage(Component.literal("Good game!"));
			b.active = false;
			MatchpointClient.send("recap", "gg");
		}));
		if (info.now) all.add(new Button("Next round now", "Starts it right away, for everyone. Only you have this.", Look.GOLD, b -> MatchpointClient.send("skip", "")));
		if (info.watch) all.add(new Button("Watch it again", "The best moment once more, for everyone. Only you have this.", Look.GOLD, b -> {
			onClose();
			minecraft.player.connection.sendCommand("replay best");
		}));
		all.add(new Button("Copy", "Puts everyone's numbers and awards on your clipboard as text, to paste to your friends.", 0, b -> {
			minecraft.keyboardHandler.setClipboard(recap().copied(info.awards));
			b.setMessage(Component.literal("Copied!"));
		}));
		if (MatchpointClient.state.allowed || MatchpointClient.friendMode() && MatchpointClient.state.mayChange) all.add(new Button("What's on it", "Choose what a summary shows, and in which order.", 0, b -> minecraft.gui.setScreen(new SummaryEditor(this, recap().whole, info, () -> ask(info.tab.equals("round") ? "round:" + recap().id : info.tab)))));
		all.add(new Button("Close", null, 0, b -> onClose()));
		int each = Math.min(112, (wide - 16 - (all.size() - 1) * 4) / all.size()), x = x0 + wide - 8 - all.size() * each - (all.size() - 1) * 4;
		for (Button button : all) {
			Flat flat = addRenderableWidget(Flat.builder(Component.literal(button.label), b -> {
				touched();
				button.press.accept(b);
			}).bounds(x, y0 + high - BAR + 6, each, 20).tooltip(button.help == null ? null : MatchpointScreen.tooltip(button.help)).tone(button.tone).build());
			x += each + 4;
			close = flat;
		}
	}

	/** From here on it stays until they close it. */
	private void touched() {
		if (!leaving) return;
		leaving = false;
		if (close != null) close.setMessage(Component.literal("Close"));
	}

	@Override
	public void tick() {
		super.tick();
		if (!leaving) return;
		long left = opened + info.seconds * 1000L - System.currentTimeMillis();
		if (left <= 0) onClose();
		else if (close != null) close.setMessage(Component.literal("Close (" + (left + 999) / 1000 + ")"));
	}

	/** It just popped up under someone's mouse, so a click that was meant for the game does nothing here. */
	private boolean fresh() {
		return info.byItself && System.currentTimeMillis() - opened < 450;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (fresh()) return true;
		touched();
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double sideways, double up) {
		touched();
		return super.mouseScrolled(x, y, sideways, up);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_LEFT || event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT) {
			step(event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_LEFT ? -1 : 1);
			return true;
		}
		if (!fresh() && (minecraft.options.keyInventory.matches(event) || MatchpointClient.OPEN.matches(event))) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	/** Who won, what it was, and how long it took. */
	private final class Top extends Still {
		Top(int width, int height) {
			super(width, height, Component.literal(recap().title + ". " + recap().line));
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
			Recap r = recap();
			int tone = r.color == 0 ? Look.GOLD : r.color | 0xFF000000, x = getX(), y = getY();
			// Its color fades out to the right.
			for (int i = 0; i < 24; i++) g.fill(x + width * i / 24, y, x + width * (i + 1) / 24, getBottom(), Look.fade(tone, Math.max(0, 70 - i * 3)));
			g.fill(x, getBottom(), getRight(), getBottom() + 1, Look.EDGE);
			Look.item(g, Look.picture(r.icon == null || r.icon.isEmpty() ? "compass" : r.icon), x + 7, y + 4, 2);
			String time = Recap.time(r.seconds);
			int side = Math.max(Look.font().width(r.label), Look.font().width(time)) + 14, room = width - 48 - side;
			float size = Look.font().width(r.title) * 1.6f <= room ? 1.6f : Look.font().width(r.title) * 1.25f <= room ? 1.25f : 1;
			if (size > 1) Look.big(g, r.title, x + 45, y + (size > 1.5f ? 7 : 9), size, tone);
			else Look.text(g, r.title, x + 45, y + 11, room, tone);
			Look.text(g, r.line, x + 45, y + 25, room, Look.QUIET);
			g.text(Look.font(), r.label, getRight() - 9 - Look.font().width(r.label), y + 11, Look.TEXT, false);
			g.text(Look.font(), time, getRight() - 9 - Look.font().width(time), y + 25, Look.QUIET, false);
			// How long it still stays by itself.
			if (leaving) {
				double left = Math.clamp((opened + info.seconds * 1000L - System.currentTimeMillis()) / (info.seconds * 1000.0), 0, 1);
				g.fill(x, getBottom(), x + (int) Math.round(width * left), getBottom() + 1, tone);
			}
		}
	}
}
