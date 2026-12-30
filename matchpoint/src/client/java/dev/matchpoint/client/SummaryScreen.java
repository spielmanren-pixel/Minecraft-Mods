package dev.matchpoint.client;

import dev.matchpoint.Recap;
import dev.matchpoint.RecapInfo;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * How the round went, or the match, or the whole evening. It opens by itself when one is over, closes by itself too,
 * and stays open for whoever touches it. First only who won and the scores. What's behind Details is up to the settings.
 */
final class SummaryScreen extends Stage {
	private static final int HEAD = 74, TABS = 28, BAR = 36, GAP = 10;

	private RecapInfo info;
	private SummaryParts parts;
	private double since = Motion.now();
	/** Still there because nobody touched it yet. */
	private boolean leaving;
	private final long opened = System.currentTimeMillis();
	private Confetti confetti;
	private Scroller scroll;
	private double scrolled;
	private Flat close;
	/** Said they're ready, so the button is gone until the server knows. */
	private boolean saidReady;
	private int x0, y0, wide, high;
	/** Everything there is to know about it, and not only who won. */
	private boolean everything;

	SummaryScreen(Screen parent, RecapInfo info) {
		super(parent, Component.literal("Summary"));
		take(info);
		celebrate();
	}

	private void take(RecapInfo info) {
		this.info = info;
		leaving = info.byItself && info.seconds > 0 && !everything;
		parts = new SummaryParts(info, since, true);
		parts.onPlayer = MatchpointClient.state.allowed || MatchpointClient.friendMode() ? id -> {
			StatsTab.tab = StatsTab.YOU;
			StatsTab.who = id;
			StatsTab.ask();
			minecraft.gui.setScreen(MatchpointScreen.onStats(this));
		} : null;
		parts.onRound = id -> MatchpointClient.send("recap", "round:" + id);
	}

	/** Paper flies for whoever won, and a bit of it for everyone when a whole match is over. */
	private void celebrate() {
		Recap.Person me = recap().of(info.me);
		boolean won = me != null && me.won, fresh = System.currentTimeMillis() - recap().when < 60_000;
		confetti = fresh && (won || recap().whole && info.byItself) ? new Confetti(Motion.now() + 0.25, won ? 120 : 60) : null;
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
		if (client.gui.screen() instanceof SummaryScreen summary) summary.leave();
	}

	/** Another one, in the same window. */
	private void other(RecapInfo now) {
		boolean same = now.recap.id == info.recap.id && now.tab.equals(info.tab);
		if (!same) {
			since = Motion.now();
			scrolled = 0;
		} else if (scroll != null) scrolled = scroll.getScrollAmount();
		saidReady = false;
		take(now);
		rebuildWidgets();
	}

	private Recap recap() {
		return info.recap;
	}

	@Override
	void build() {
		boolean small = height < 270;
		int around = small ? 8 : 24;
		// Someone who scrolls back to an earlier round, or to the whole evening, wants to know more anyway.
		boolean brief = !everything, tabs = everything && (info.match || info.all || info.count > 1);
		banner = small ? 52 : HEAD;
		wide = Math.min(width - around, brief ? 440 : 780);
		high = Math.min(height - around, brief ? banner + 6 + BAR + 6 + (tree() ? 210 : 16 + recap().people.size() * 24) : 500);
		x0 = (width - wide) / 2;
		y0 = (height - high) / 2;
		int head = banner + (tabs ? TABS : 6);
		addRenderableWidget(new Top(wide, banner)).setPosition(x0, y0);
		if (tabs) addTabs();
		int room = wide - 28 - Scroller.BAR - 4, top = y0 + head;
		LinearLayout body = LinearLayout.horizontal().spacing(GAP);
		boolean two = !brief && room >= 400;
		int narrow = two ? Math.clamp(room * 2 / 5, 170, 270) : room, broad = two ? room - narrow - GAP : room;
		LinearLayout left = LinearLayout.vertical().spacing(2), right = LinearLayout.vertical().spacing(2);
		boolean any = false, beside = false;
		if (brief) for (Piece piece : parts.brief(tree(), room)) {
			left.addChild(piece);
			any = true;
		}
		else for (Recap.Part part : info.parts) {
			if (part == null) continue;
			boolean aside = two && !part.wide;
			List<Piece> pieces = parts.build(part, aside ? narrow : broad);
			for (Piece piece : pieces) (aside ? right : left).addChild(piece);
			any |= !pieces.isEmpty();
			beside |= aside && !pieces.isEmpty();
			if (!pieces.isEmpty()) (aside ? right : left).addChild(new Still.Gap(10, 4));
		}
		if (!any) left.addChild(new Still.Words(0, 0, room, 30, Component.literal("Nothing on it"), Look.QUIET));
		body.addChild(left);
		if (beside) body.addChild(right);
		scroll = addRenderableWidget(new Scroller(body, x0 + 14, top, wide - 26, Math.max(40, high - head - BAR)));
		scroll.jump(scrolled);
		addButtons();
	}

	private int banner;

	/** A tournament that's over says more with its tree than with a list. */
	private boolean tree() {
		return recap().whole && !recap().ties.isEmpty();
	}

	@Override
	void ground(GuiGraphicsExtractor g) {
		Look.window(g, x0, y0, wide, high);
	}

	@Override
	void above(GuiGraphicsExtractor g) {
		if (confetti == null) return;
		g.nextStratum();
		confetti.draw(g, width, height, tone());
		if (confetti.over()) confetti = null;
	}

	private int tone() {
		return recap().color == 0 ? Look.GOLD : recap().color | 0xFF000000;
	}

	private void addTabs() {
		int x = x0 + 14, y = y0 + banner + 6, each = Math.min(104, (wide - 84) / 3);
		record Tab(String key, String name, boolean shown) {
		}
		for (Tab tab : List.of(new Tab("round", "Round", true), new Tab("match", "Match", info.match), new Tab("all", "All games", info.all))) {
			if (!tab.shown) continue;
			Flat button = addRenderableWidget(Flat.builder(Component.literal(tab.name), b -> ask(tab.key)).bounds(x, y, each, 18).build());
			button.chosen = info.tab.equals(tab.key);
			x += each + 4;
		}
		if (!info.tab.equals("round") || info.count < 2) return;
		Flat before = addRenderableWidget(Flat.builder(Component.literal("<"), b -> step(-1)).bounds(x0 + wide - 58, y, 21, 18).icon(Glyph.CHEVRON_LEFT).alone().tip("Previous round").build());
		Flat after = addRenderableWidget(Flat.builder(Component.literal(">"), b -> step(1)).bounds(x0 + wide - 34, y, 21, 18).icon(Glyph.CHEVRON_RIGHT).alone().tip("Next round").build());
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

	private static int need(String label) {
		return (int) Type.STRONG.width(label) + 14;
	}

	private void addButtons() {
		record Button(String label, String help, int tone, String small, Consumer<Flat> press) {
			Button(String label, String help, int tone, Consumer<Flat> press) {
				this(label, help, tone, null, press);
			}
		}
		List<Button> all = new ArrayList<>();
		if (info.next > 0 && info.ready && !saidReady) all.add(new Button("I'm ready", null, Look.GOOD, b -> {
			saidReady = true;
			minecraft.player.connection.sendCommand("ready");
			onClose();
		}));
		else if (info.again) all.add(new Button("Play again", null, Look.GOOD, b -> {
			minecraft.player.connection.sendCommand("mp again");
			onClose();
		}));
		// On the smallest window only the ones that matter most keep their words.
		boolean tiny = wide < 330;
		if (!everything) all.add(new Button("Details", null, 0, b -> {
			everything = true;
			since = Motion.now() - 10;
			take(info);
			rebuildWidgets();
		}));
		if (everything && info.now) all.add(new Button("Next round now", tiny ? "Next round now" : null, 0, tiny ? Glyph.SKIP_FORWARD : null, b -> MatchpointClient.send("skip", "")));
		if (everything && info.watch) all.add(new Button("Watch it again", tiny ? "Watch it again" : null, 0, tiny ? "clock" : null, b -> {
			onClose();
			minecraft.player.connection.sendCommand("replay best");
		}));
		if (everything) all.add(new Button("Copy", "Copy", 0, "paper", b -> {
			minecraft.keyboardHandler.setClipboard(recap().copied(info.awards));
			b.icon(Glyph.CHECK);
			b.setMessage(Component.literal("Copied!"));
		}));
		if (everything && (MatchpointClient.state.allowed || MatchpointClient.friendMode() && MatchpointClient.state.mayChange)) all.add(new Button("What's on it", "What's on it", 0, "comparator", b -> minecraft.gui.setScreen(new SummaryEditor(this, recap().whole, info, () -> ask(info.tab.equals("round") ? "round:" + recap().id : info.tab)))));
		all.add(new Button("Close", null, 0, b -> onClose()));
		// The ones that matter less are only a picture, which leaves the others room for their words.
		long small = all.stream().filter(b -> b.small != null).count(), big = all.size() - small;
		int room = (int) (wide - 24 - (all.size() - 1) * 5 - small * 26), needs = 0;
		for (Button button : all) if (button.small == null) needs += need(button.label);
		// Longer words get more of the room when there isn't enough for all of them to be as wide.
		int even = (int) Math.min(120, room / big), spare = (int) ((room - needs) / big);
		boolean same = all.stream().allMatch(b -> b.small != null || need(b.label) <= even);
		int whole = 0;
		for (Button button : all) whole += (button.small != null ? 26 : same ? even : need(button.label) + spare) + 5;
		int x = x0 + wide - 12 - whole + 5;
		for (Button button : all) {
			int each = button.small != null ? 26 : same ? even : need(button.label) + spare;
			Flat.Builder made = Flat.builder(button.label, b -> {
				touched();
				button.press.accept(b);
			}).bounds(x, y0 + high - BAR + 7, each, 22).tip(button.help).tone(button.tone);
			Flat flat = addRenderableWidget(button.small != null ? made.icon(button.small).alone().build() : made.build());
			x += each + 5;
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
	void step() {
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
		if (everything && event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_LEFT || everything && event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT) {
			step(event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_LEFT ? -1 : 1);
			return true;
		}
		if (!fresh() && (minecraft.options.keyInventory.matches(event) || MatchpointClient.OPEN.matches(event))) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	/** Who won, what it was, and how long it took. */
	private final class Top extends Still {
		Top(int width, int height) {
			super(width, height, Component.literal(recap().title + ". " + recap().line));
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
			Recap r = recap();
			int tone = tone(), x = getX(), y = getY();
			float in = Motion.out(Motion.since(since, 0.45)), whole = Draw.alpha;
			boolean small = height < 60;
			// Where it was, dark enough on the left to read what's on it.
			Object place = Scenery.place(r.map, r.goal);
			Draw.round(g, x, y, width, height, Look.WINDOW_ROUND, Look.mix(Look.WINDOW, tone, 0.12f), Draw.TOP);
			if (place != null) {
				Scenery.round(g, place, x, y, width, height, Look.WINDOW_ROUND, Draw.TOP, 1, r.id * 3);
				Draw.side(g, x, y, width * 0.85f, height, 0xFF0F1012, true, (int) Look.WINDOW_ROUND);
				Draw.side(g, x, y, width * 0.6f, height, Look.fade(0x0C1018, 0.75f), true, (int) Look.WINDOW_ROUND);
				Draw.side(g, getRight() - 190, y, 190, height, 0xE00F1012, false, (int) Look.WINDOW_ROUND);
			}
			Draw.down(g, x, getBottom() - 14, width, 14, Look.WINDOW & 0xFFFFFF, Look.WINDOW);
			float size = (small ? 1.7f : 2.6f) * Motion.back(Motion.since(since + 0.05, 0.4)), mid = x + (small ? 28 : 38), middle = y + height / 2f - (small ? 1 : 3);
			Recap.Person star = r.people.stream().filter(p -> p.won && !r.sides).findFirst().orElse(null);
			ItemStack picture = star != null ? Look.head(star.id) : Look.picture(r.icon == null || r.icon.isEmpty() ? "compass" : r.icon);
			Look.item(g, picture, mid - 8 * size, middle - 8 * size, size);
			String time = Recap.time(r.seconds);
			float side = Math.max(Type.STRONG.width(r.label), Type.BODY.width(time)) + 20, from = x + (small ? 54 : 74), room = width - (from - x) - side;
			Type big = !small && Type.HERO.width(r.title) <= room ? Type.HERO : Type.HEAD;
			Draw.alpha = whole * in;
			float off = (1 - in) * 14;
			big.at(g, big.cut(r.title, room), from + off, middle + (big == Type.HERO ? 6 : 1), Look.mix(tone, 0xFFFFFFFF, 0.25f));
			Type.STRONG.at(g, Type.STRONG.cut(r.line, room), from + off * 1.6f, middle + (big == Type.HERO ? 21 : 15), 0xFFDBDDE0);
			Type.STRONG.right(g, r.label, getRight() - 14, middle - 5, side, Look.TEXT);
			if (r.seconds > 0) Type.BODY.right(g, time, getRight() - 14, middle + 9, side, 0xFFDBDDE0);
			Draw.alpha = whole;
			// How long it still stays by itself.
			if (leaving) {
				float left = (float) Math.clamp((opened + info.seconds * 1000L - System.currentTimeMillis()) / (info.seconds * 1000.0), 0, 1);
				Draw.rect(g, x, getBottom() - 1.5f, width * left, 1.5f, tone);
			}
		}
	}
}
