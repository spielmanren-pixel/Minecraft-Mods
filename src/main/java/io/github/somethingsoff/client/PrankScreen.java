package io.github.somethingsoff.client;

import io.github.somethingsoff.Director;
import io.github.somethingsoff.Kind;
import io.github.somethingsoff.Library;
import io.github.somethingsoff.Panel;
import io.github.somethingsoff.Prank;
import io.github.somethingsoff.Themes;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.Function;

/** Everything the commands do, with buttons. Changes are asked of the world, which answers with a line of text and a fresh copy of the settings. */
public final class PrankScreen extends Screen {
	enum Tab {
		QUICK("Quick", "Quick"), PRANKS("Pranks", "Pranks"), PEOPLE("People", "People"), AUTO("Auto", "Auto"), HISTORY("History", "Log"), OPTIONS("Options", "Setup");

		private final String title;
		/** For narrow windows. */
		private final String brief;

		Tab(String title, String brief) {
			this.title = title;
			this.brief = brief;
		}
	}

	private static final Random RANDOM = new Random();
	private static final int[] SECONDS = {10, 20, 30, 60, 120};
	/** Minutes between automatic pranks. */
	private static final double[] GAPS = {0.5, 1, 2, 3, 4, 5, 6, 8, 10, 12, 15, 20, 25, 30, 45, 60, 90, 120};
	private static final int[] MINUTES = {1, 5, 10, 15, 30, 60};
	private static final Panel.State EMPTY = new Panel.State(false, 0, 5, 0, "", true, false, true, true, "", java.util.Set.of(), java.util.Set.of(), java.util.Set.of(),
			List.of(0, 0, 0, 0, 0, 0), List.of(0, 0, 0, 0, 0, 0), List.of(), List.of(), 0, 0, 0);

	// Kept between visits, so the menu opens where it was left.
	private static Tab tab = Tab.QUICK;
	private static String who = "random";
	private static String search = "";
	private static int onlyLevel;
	private static Kind onlyKind;
	private static boolean onlyStars;
	private static int stormLevel = 2;
	private static int stormLength = 2;
	private static int laterLevel = 2;
	private static int laterWhen = 2;
	private static int spinLevel = 2;
	static Prank picked;

	private final Screen parent;
	Panel.State state = EMPTY;
	private boolean known;
	private String shape = "";
	private String said = "";
	private long saidUntil;
	private boolean choosingKind;
	private int firstWho;
	private int ticks;
	private Rows rows;
	private PrankList list;
	private EditBox box;
	private List<Prank> found = List.of();

	PrankScreen(Screen parent) {
		super(Component.literal("Prank Menu"));
		this.parent = parent;
		ask(server -> {
			Panel.shown();
			return null;
		});
	}

	// Talking to the world.

	private void ask(Function<IntegratedServer, String> what) {
		IntegratedServer server = minecraft.getSingleplayerServer();
		if (server == null) {
			return;
		}
		server.execute(() -> {
			String answer = what.apply(server);
			Panel.State now = Panel.look(server);
			minecraft.execute(() -> {
				if (answer != null) {
					said = answer.isEmpty() ? "Done" : answer;
					saidUntil = System.currentTimeMillis() + 8000;
				}
				state = now;
				known = true;
				String shapeNow = shape();
				if (!shapeNow.equals(shape) && minecraft.gui.screen() == this) {
					shape = shapeNow;
					redo();
				}
			});
		});
	}

	private void refresh() {
		ask(server -> null);
	}

	private void command(String command) {
		ask(server -> Panel.run(server, command));
	}

	/** Changes when something appears or disappears. Everything else is read as it's drawn. */
	private String shape() {
		return known + "/" + state.people().stream().map(Panel.Person::id).toList()
				+ (tab == Tab.HISTORY ? "/" + state.log().hashCode() : "")
				+ (tab == Tab.OPTIONS ? "/" + new java.util.TreeSet<>(state.banned()) + state.blameName() : "");
	}

	void star(Prank prank) {
		ask(server -> Panel.star(prank.id()));
	}

	void perform(Prank prank) {
		command("prank " + prank.id() + " " + who);
	}

	private void go(Tab to) {
		tab = to;
		choosingKind = false;
		shape = shape();
		rows = null;
		rebuildWidgets();
	}

	/** Builds the page again without losing the place in it. */
	private void redo() {
		double was = rows == null ? 0 : rows.scrollAmount();
		boolean typing = box != null && box.isFocused();
		rebuildWidgets();
		if (rows != null) {
			rows.setScrollAmount(was);
		}
		if (typing && tab == Tab.PRANKS && !choosingKind) {
			setFocused(box);
		}
	}

	// Building the page.

	@Override
	protected void init() {
		Rows before = rows;
		rows = null;
		list = null;
		box = null;
		int gap = 3;
		int stop = Math.min(64, width / 8);
		int each = (width - 12 - stop - gap * Tab.values().length) / Tab.values().length;
		int x = 6;
		for (Tab t : Tab.values()) {
			addRenderableWidget(new Press(each < 48 ? t.brief : t.title, () -> go(t)).chosen(() -> tab == t).at(x, 5, each, 18));
			x += each + gap;
		}
		addRenderableWidget(new Press("STOP", () -> command("0")).colour(Look.RED).tip("Stops every prank that's going on. Things already left behind stay until you tidy up").at(width - 6 - stop, 5, stop, 18));
		addRenderableWidget(new Press("Done", this::onClose).at(width - 6 - stop, height - 21, stop, 16));
		int top = 28;
		if (tab == Tab.QUICK || tab == Tab.PRANKS) {
			whoRow(top);
			top += 22;
		}
		if (tab == Tab.PRANKS) {
			pranks(top);
			return;
		}
		page(top, height - 26);
		switch (tab) {
			case QUICK -> quick();
			case PEOPLE -> people();
			case AUTO -> auto();
			case HISTORY -> history();
			default -> options();
		}
		if (before != null) {
			rows.setScrollAmount(before.scrollAmount());
		}
	}

	private void page(int top, int bottom) {
		rows = addRenderableWidget(new Rows(minecraft, width, bottom - top, top));
	}

	private record Target(String id, String label, UUID face) {
	}

	/** Who it happens to. Too many to fit turns into pages. */
	private void whoRow(int y) {
		List<Target> all = new ArrayList<>(List.of(new Target("random", "Random friend", null), new Target("friends", "All friends", null), new Target("all", "Everyone", null), new Target("me", "Me", null)));
		state.people().stream().filter(p -> !p.host()).forEach(p -> all.add(new Target(p.name(), p.name(), p.id())));
		if (known && all.stream().noneMatch(t -> t.id.equals(who))) {
			who = "random";
		}
		if (firstWho >= all.size()) {
			firstWho = 0;
		}
		int x = 6;
		int from = firstWho;
		boolean paged = false;
		for (int i = from; i < all.size(); i++) {
			Target t = all.get(i);
			int wide = Math.min(110, font.width(t.label) + (t.face == null ? 12 : 26));
			int room = width - 6 - (i == all.size() - 1 && from == 0 ? 0 : 23);
			if (x + wide > room && i > from) {
				int next = i;
				addRenderableWidget(new Press(">", () -> showFrom(next)).tip("More people").at(width - 26, y, 20, 18));
				paged = true;
				break;
			}
			Press chip = new Press(t.label, () -> who = t.id).chosen(() -> who.equals(t.id)).at(x, y, wide, 18);
			if (t.face != null) {
				chip.face(t.face);
			}
			addRenderableWidget(chip);
			x += wide + 3;
		}
		if (!paged && from > 0) {
			addRenderableWidget(new Press("<", () -> showFrom(0)).tip("Back to the start").at(width - 26, y, 20, 18));
		}
	}

	private void showFrom(int first) {
		firstWho = first;
		redo();
	}

	private static Press levelPick(java.util.function.IntSupplier get, java.util.function.IntConsumer set) {
		return new Press(() -> "Level " + get.getAsInt(), () -> set.accept(get.getAsInt() % 5 + 1)).colour(() -> Look.level(get.getAsInt())).tip("Click to change the level");
	}

	private static Rows.Words words(String text) {
		return new Rows.Words(() -> text, Look.WHITE);
	}

	private static Press on(Press press, net.minecraft.world.item.Item item) {
		return press.icon(new ItemStack(item));
	}

	private Press levelButton(int level) {
		Press press = new Press(() -> level + "  " + (level < 5 ? Look.QUOTES[level] : Look.QUOTES[5] + " " + culprit()), () -> command(level + " " + who))
				.colour(Look.level(level)).tip("A surprise from level " + level + ". About " + Panel.AIM.get(level) + " in 100 people would notice");
		return level == 5 ? press.careful() : press;
	}

	private String culprit() {
		String name = state.blameName().isEmpty() ? state.people().stream().filter(Panel.Person::host).map(Panel.Person::name).findFirst().orElse("") : state.blameName();
		return name.toUpperCase(Locale.ROOT) + "!";
	}

	private void quick() {
		rows.title("Surprise them");
		rows.row().add(1, levelButton(1)).add(1, levelButton(2));
		rows.row().add(1, levelButton(3)).add(1, levelButton(4));
		rows.row().add(1, levelButton(5));
		rows.title("Specials");
		rows.row().add(1, on(new Press("Gerald", () -> command("gerald " + who)).tip("A visit from Gerald the chicken"), Items.EGG))
				.add(1, on(new Press("Same again", () -> command("again " + who)).tip("Repeats the last prank"), Items.CLOCK))
				.add(1, on(new Press("Random story", () -> command("story random " + who)).tip("A prank in several scenes"), Items.WRITABLE_BOOK));
		rows.row().add(1, on(new Press("Pick a story...", () -> only(Kind.STORY)).tip("Shows all the stories"), Items.BOOKSHELF))
				.add(1, on(new Press("Mini games...", () -> only(Kind.GAME)).tip("Shows all the mini games"), Items.TARGET))
				.add(1, on(new Press("Favourites...", () -> {
					onlyStars = true;
					onlyKind = null;
					onlyLevel = 0;
					search = "";
					go(Tab.PRANKS);
				}).tip("Shows the pranks you've starred"), Items.NETHER_STAR));
		rows.row().add(1, new Press("They noticed the last one", () -> command(who.equals("random") || who.equals("all") || who.equals("friends") ? "noticed" : "noticed " + who))
				.tip("Counts it, and goes easier on them for 20 minutes"));
		rows.title("Bigger plans");
		rows.row().add(2, words("Lots, quickly")).add(1.2F, levelPick(() -> stormLevel, l -> stormLevel = l))
				.add(1.2F, new Press(() -> SECONDS[stormLength] + " seconds", () -> stormLength = (stormLength + 1) % SECONDS.length).tip("Click to change how long"))
				.add(1.2F, new Press("Start", () -> command("storm " + stormLevel + " " + SECONDS[stormLength] + " " + who)).colour(Look.GREEN));
		rows.row().add(2, words("One for later")).add(1.2F, levelPick(() -> laterLevel, l -> laterLevel = l))
				.add(1.2F, new Press(() -> "in " + MINUTES[laterWhen] + " min", () -> laterWhen = (laterWhen + 1) % MINUTES.length).tip("Click to change when"))
				.add(1.2F, new Press("Set it", () -> command("later " + laterLevel + " " + MINUTES[laterWhen] + " " + who)).colour(Look.GREEN));
		rows.row().add(2, words("Roulette: might be you")).add(1.2F, levelPick(() -> spinLevel, l -> spinLevel = l))
				.add(2.4F, new Press("Spin", () -> command("roulette " + spinLevel)).colour(Look.GREEN).tip("One person gets it. It won't say who"));
		rows.title("Cleaning up");
		rows.row().add(1, new Press(() -> state.left() == 0 ? "Nothing left lying around" : "Tidy up everything left behind (" + state.left() + ")", () -> command("tidy"))
				.careful().tip("Takes away the signs, builds and animals pranks have left in your world. Your own things aren't touched"));
		rows.title("Emergency");
		rows.row().add(1, new Press("PANIC: stop it all, auto off, clear my chat", () -> command("panic")).colour(Look.RED));
	}

	private void only(Kind kind) {
		onlyKind = kind;
		onlyLevel = 0;
		onlyStars = false;
		search = "";
		go(Tab.PRANKS);
	}

	private void pranks(int top) {
		int wide = width - 12;
		int searchWide = Math.max(70, wide - 5 * 19 - 28 - 26 - 100 - 3 * 8);
		box = addRenderableWidget(new EditBox(font, 6, top, searchWide, 18, Component.literal("Search")));
		box.setMaxLength(60);
		box.setHint(Component.literal("Search...").withStyle(EditBox.SEARCH_HINT_STYLE));
		box.setValue(search);
		box.setResponder(text -> {
			search = text;
			if (choosingKind) {
				choosingKind = false;
				redo();
				setFocused(box);
			} else {
				filter();
			}
		});
		int x = 6 + searchWide + 3;
		addRenderableWidget(new Press("All", () -> pick(0)).chosen(() -> onlyLevel == 0).tip("Every level").at(x, top, 28, 18));
		x += 31;
		for (int i = 1; i <= 5; i++) {
			int level = i;
			addRenderableWidget(new Press("" + i, () -> pick(level)).colour(Look.level(i)).chosen(() -> onlyLevel == level).tip("Only level " + i).at(x, top, 19, 18));
			x += 22;
		}
		addRenderableWidget(new Press("\u2605", () -> {
			onlyStars = !onlyStars;
			choosingKind = false;
			redo();
		}).chosen(() -> onlyStars).tip("Only my favourites").at(x, top, 22, 18));
		x += 25;
		addRenderableWidget(new Press(() -> onlyKind == null ? "Any kind" : Look.name(onlyKind), () -> {
			choosingKind = !choosingKind;
			redo();
		}).chosen(() -> choosingKind || onlyKind != null).tip("Pick a sort of prank").at(x, top, width - 6 - x, 18));
		top += 22;
		if (choosingKind) {
			page(top, height - 26);
			kinds();
			return;
		}
		int bottom = height - 26 - 46;
		list = addRenderableWidget(new PrankList(this, minecraft, width, bottom - top, top));
		int y = height - 26 - 18;
		int each = (wide - 12) / 5;
		boolean small = each < 70;
		Press[] buttons = {
				new Press("Do it", () -> withPicked(this::perform)).colour(Look.GREEN).tip("Or double click one in the list"),
				new Press(small ? "Wait" : "Keep trying", () -> withPicked(p -> {
					String target = who;
					ask(server -> Panel.keepTrying(server, p.id(), target));
				})).tip("Does it as soon as it's possible, within 10 minutes. For ones that need, say, a sign or rain"),
				new Press(() -> picked != null && state.stars().contains(picked.id()) ? (small ? "\u2605 Keep" : "\u2605 Favourite") : small ? "\u2606 Keep" : "\u2606 Favourite", () -> withPicked(this::star)),
				new Press(() -> picked != null && state.banned().contains(picked.id()) ? "Allow again" : "Never pick",
						() -> withPicked(p -> command((state.banned().contains(p.id()) ? "allow " : "never ") + p.id()))).tip("Random pranks won't use it"),
				onlyStars ? new Press(small ? "Play all" : "Play them all", () -> {
					List<String> ids = found.stream().limit(30).map(Prank::id).toList();
					String target = who;
					ask(server -> Panel.playAll(server, ids, target, 15));
				}).colour(Look.level(4)).tip("The list, one after another, 15 seconds apart")
						: new Press(small ? "Any" : "Any of these", this::anyOfThese).colour(Look.level(2)).tip("Picks one from the list for you")};
		for (int i = 0; i < 5; i++) {
			addRenderableWidget(buttons[i].at(6 + i * (each + 3), y, each, 16));
		}
		filter();
	}

	private void withPicked(java.util.function.Consumer<Prank> what) {
		if (picked == null) {
			said = "Click a prank in the list first";
			saidUntil = System.currentTimeMillis() + 4000;
		} else {
			what.accept(picked);
		}
	}

	/** Not everything can happen everywhere, so keeps trying until one does. */
	private void anyOfThese() {
		List<Prank> from = new ArrayList<>(found.stream().filter(p -> !state.banned().contains(p.id())).toList());
		java.util.Collections.shuffle(from, RANDOM);
		List<String> ids = from.stream().limit(60).map(Prank::id).toList();
		String target = who;
		ask(server -> Panel.runAny(server, ids, target));
	}

	private void pick(int level) {
		onlyLevel = level;
		if (choosingKind) {
			choosingKind = false;
			redo();
		} else {
			filter();
		}
	}

	private void filter() {
		String[] wanted = search.toLowerCase(Locale.ROOT).trim().split("\\s+");
		found = Library.all().stream()
				.filter(p -> (onlyLevel == 0 || p.level() == onlyLevel) && (onlyKind == null || p.kind() == onlyKind) && (!onlyStars || state.stars().contains(p.id())))
				.filter(p -> {
					String all = (p.text() + " " + p.id().replace('_', ' ') + " " + Look.name(p.kind())).toLowerCase(Locale.ROOT);
					// The name of a mood finds everything that suits it.
					return Arrays.stream(wanted).allMatch(w -> all.contains(w) || Themes.names().contains(w) && Themes.suits(w, p));
				})
				.sorted(Comparator.comparingInt(Prank::level).thenComparing(Prank::kind)).toList();
		if (picked != null && !found.contains(picked)) {
			picked = null;
		}
		list.show(found);
	}

	private void kinds() {
		Map<Kind, Integer> counts = new EnumMap<>(Kind.class);
		Library.all().forEach(p -> counts.merge(p.kind(), 1, Integer::sum));
		List<Press> buttons = new ArrayList<>();
		buttons.add(new Press("Any kind", () -> choose(null)).chosen(() -> onlyKind == null));
		Arrays.stream(Kind.values()).sorted(Comparator.comparing(Look::name))
				.forEach(k -> buttons.add(new Press(Look.name(k) + " (" + counts.getOrDefault(k, 0) + ")", () -> choose(k)).chosen(() -> onlyKind == k)));
		rows.grid(3, buttons);
	}

	private void choose(Kind kind) {
		onlyKind = kind;
		choosingKind = false;
		rows = null;
		redo();
	}

	/** The latest about someone. They might just have left. */
	private Panel.Person person(UUID id) {
		return state.people().stream().filter(p -> p.id().equals(id)).findFirst().orElse(new Panel.Person(id, "", false, true, 0, 1, -1));
	}

	private void people() {
		rows.row().add(1, new Press("Pranks on for everyone", () -> command("on all")).colour(Look.GREEN))
				.add(1, new Press("Off for everyone", () -> command("off all")).colour(Look.RED));
		rows.row(14).add(3, words("")).add(1.1F, new Rows.Words(() -> "Pranks", Look.DIM)).add(1.6F, new Rows.Words(() -> "Level", Look.DIM)).add(4.1F, words(""));
		for (Panel.Person p : state.people()) {
			UUID id = p.id();
			rows.row(28).add(3, new Rows.Words(() -> p.name() + (p.host() ? " (you)" : ""), Look.WHITE).face(id).under(() -> about(person(id))))
					.add(1.1F, new Press(() -> person(id).off() ? "Off" : "On", () -> command((person(id).off() ? "on " : "off ") + p.name()))
							.colour(() -> person(id).off() ? Look.RED : Look.GREEN).tip("Whether they get pranked at all"))
					.add(1.6F, new Press(() -> person(id).own() == 0 ? "Usual" : "Level " + person(id).own(), () -> {
						int next = (person(id).own() + 1) % 6;
						command(next == 0 ? "level climb " + p.name() : "level " + next + " " + p.name());
					}).colour(() -> Look.level(person(id).own())).tip("Their own level for auto. Usual means the same as everyone"))
					.add(1.5F, new Press("Noticed", () -> command("noticed " + p.name())).tip("They spotted the last one. Goes easier on them for 20 minutes"))
					.add(1.1F, new Press("Stop", () -> command("0 " + p.name())).tip("Stops just theirs"))
					.add(1.5F, new Press("Prank...", () -> {
						who = p.host() ? "me" : p.name();
						go(Tab.PRANKS);
					}).colour(Look.level(2)).tip("Choose one for them"));
		}
		if (state.people().size() < 2) {
			rows.note("Friends show up here when they join.");
		}
	}

	private static String about(Panel.Person p) {
		if (p.off()) {
			return "Left alone";
		}
		return p.next() < 0 ? "Auto is off" : "Level " + p.level() + ", next " + (p.next() < 60 ? "very soon" : "in about " + (p.next() + 30) / 60 + " min");
	}

	private boolean running() {
		return state.auto() || state.autoLeft() > 0;
	}

	private void auto() {
		rows.row(26).add(1, new Press(() -> state.auto() ? "Auto is ON" : state.autoLeft() > 0 ? "Auto is ON for " + state.autoLeft() + " more min" : "Auto is OFF",
				() -> command(running() ? "auto off" : "auto")).colour(() -> running() ? Look.GREEN : Look.BUTTON).tip("Pranks by themselves. Always starts at level 1"));
		rows.row().add(1.4F, words("For a while")).add(1, awhile(15, "15 min")).add(1, awhile(30, "30 min")).add(1, awhile(60, "1 hour")).add(1, awhile(120, "2 hours"));
		rows.row().add(1.4F, words("How often")).add(4, new Often());
		rows.title("Level");
		Rows.Row levels = rows.row().add(2, new Press("Climb 1 to 3", () -> command("level climb")).chosen(() -> state.level() == 0).tip("Gets stranger the longer you play"));
		for (int i = 1; i <= 5; i++) {
			int level = i;
			Press press = new Press("" + i, () -> command("level " + level)).colour(Look.level(i)).chosen(() -> state.level() == level).tip("Everyone stays on level " + i);
			levels.add(1, i == 5 ? press.careful() : press);
		}
		rows.title("Mood");
		List<Press> moods = new ArrayList<>();
		moods.add(new Press("Anything", () -> command("theme off")).chosen(() -> state.theme().isEmpty()));
		Themes.names().forEach(n -> moods.add(new Press(Look.sentence(n), () -> command("theme " + n)).chosen(() -> state.theme().equals(n)).tip("Only pranks that suit this mood")));
		rows.grid(4, moods);
	}

	private Press awhile(int minutes, String label) {
		return new Press(label, () -> command("auto for " + minutes)).tip("Turns itself off afterwards");
	}

	/** Asks for the change once the handle is let go. */
	private final class Often extends AbstractSliderButton {
		private boolean held;

		private Often() {
			super(0, 0, 100, 18, Component.empty(), nearest(state.minutes()) / (double) (GAPS.length - 1));
			updateMessage();
		}

		private static int nearest(double minutes) {
			int best = 0;
			for (int i = 0; i < GAPS.length; i++) {
				best = Math.abs(GAPS[i] - minutes) < Math.abs(GAPS[best] - minutes) ? i : best;
			}
			return best;
		}

		private double minutes() {
			return GAPS[(int) Math.round(value * (GAPS.length - 1))];
		}

		@Override
		protected void updateMessage() {
			setMessage(Component.literal(minutes() < 1 ? "about every 30 seconds" : minutes() == 1 ? "about every minute" : "about every " + (int) minutes() + " minutes"));
		}

		@Override
		protected void applyValue() {
			if (!held) {
				command("auto every " + minutes());
			}
		}

		@Override
		public void onClick(MouseButtonEvent event, boolean twice) {
			held = true;
			super.onClick(event, twice);
		}

		@Override
		public void onRelease(MouseButtonEvent event) {
			super.onRelease(event);
			held = false;
			command("auto every " + minutes());
		}
	}

	private void history() {
		rows.title("How often friends notice (aiming for 10, 20, 30, 50, 100%)");
		Rows.Row report = rows.row(26);
		for (int i = 1; i <= 5; i++) {
			int level = i;
			report.add(1, new Rows.Words(() -> "Level " + level, Look.WHITE).under(() -> state.done().get(level) == 0 ? "none yet"
					: Math.round(100.0 * state.noticed().get(level) / state.done().get(level)) + "% of " + state.done().get(level)));
		}
		rows.title("What's happened");
		if (state.log().isEmpty()) {
			rows.note("Nothing yet. Go on, have a click around.");
		}
		for (Director.Done done : state.log().stream().limit(60).toList()) {
			Prank p = done.prank();
			rows.row(26).add(0.3F, new Press("" + p.level(), () -> {
						picked = p;
						only(p.kind());
					}).colour(Look.level(p.level())).tip("Find it in the list"))
					.add(4.5F, new Rows.Words(() -> Look.sentence(p.text()), Look.WHITE).under(() -> done.who() + ", " + ago(state.now() - done.minute())))
					.add(0.9F, new Press("Again", () -> command("prank " + p.id() + " " + done.who())))
					.add(0.35F, new Press(() -> state.stars().contains(p.id()) ? "\u2605" : "\u2606", () -> star(p)).tip("Favourite"))
					.add(0.9F, new Press(() -> state.banned().contains(p.id()) ? "Allow" : "Never", () -> command((state.banned().contains(p.id()) ? "allow " : "never ") + p.id())).tip("Whether random pranks can use it"));
		}
	}

	private static String ago(int minutes) {
		return minutes < 1 ? "just now" : minutes + " min ago";
	}

	private void options() {
		rows.title("The name on the big level 5 title");
		box = new EditBox(font, 100, 18, Component.literal("Name"));
		box.setMaxLength(40);
		box.setValue(state.blameName());
		box.setHint(Component.literal("Your Minecraft name").withStyle(EditBox.SEARCH_HINT_STYLE));
		EditBox name = box;
		rows.row().add(4, box).add(1, new Press("Save", () -> {
			String now = name.getValue().trim();
			ask(server -> Panel.blame(now));
		}).colour(Look.GREEN));
		rows.title("Keeping it secret");
		rows.row().add(3, words("Say what commands did, above my hotbar")).add(1, new Press(() -> state.tell() ? "Yes" : "No", () -> command("quiet")).colour(() -> state.tell() ? Look.GREEN : Look.BUTTON));
		rows.row().add(3, words("Tell me when auto pranks a friend, so I can watch")).add(1, new Press(() -> state.watch() ? "Yes" : "No", () -> ask(server -> Panel.watch()))
				.colour(() -> state.watch() ? Look.GREEN : Look.BUTTON).tip("Only you see it. Pranks on you still come as a surprise"));
		rows.row().add(3, words("Say how to open this menu when a world opens")).add(1, new Press(() -> state.sayWhere() ? "Yes" : "No", () -> ask(server -> Panel.sayWhere()))
				.colour(() -> state.sayWhere() ? Look.GREEN : Look.BUTTON).tip("In your chat only"));
		rows.row().add(3, words("Disguise the button in the Escape menu")).add(1, new Press(() -> state.disguised() ? "Yes" : "No", () -> ask(server -> Panel.disguise()))
				.colour(() -> state.disguised() ? Look.GREEN : Look.BUTTON).tip("It'll say \"More Options...\" instead, and the title screen won't mention the mod"));
		rows.title("Sorts of prank it can pick (click to ban)");
		List<Press> kinds = new ArrayList<>();
		Arrays.stream(Kind.values()).sorted(Comparator.comparing(Look::name)).forEach(k -> kinds.add(new Press(() -> (state.muted().contains(k) ? "\u2718 " : "") + Look.name(k),
				() -> command((state.muted().contains(k) ? "unmute " : "mute ") + k.key())).colour(() -> state.muted().contains(k) ? Look.RED : Look.BUTTON)));
		rows.grid(3, kinds);
		rows.row().add(1, new Press("Allow every sort", () -> ask(server -> Panel.muteAll(false))).colour(Look.GREEN)).add(1, new Press("Ban every sort", () -> ask(server -> Panel.muteAll(true))).colour(Look.RED).tip("Then click just the ones you want"));
		rows.title("Pranks it never picks: " + state.banned().size());
		if (!state.banned().isEmpty()) {
			rows.row().add(1, new Press("Allow them all again", () -> command("allow all")).careful());
			state.banned().stream().sorted().map(Library::get).filter(java.util.Objects::nonNull)
					.forEach(p -> rows.row().add(5, words(Look.sentence(p.text()))).add(1, new Press("Allow", () -> command("allow " + p.id()))));
		}
		rows.title("Starting over");
		rows.row().add(1, new Press("Start the noticed percentages from zero", () -> command("report reset")).careful());
		rows.row().add(1, new Press("Put every setting back to normal", () -> ask(server -> Panel.resetSettings())).careful().tip("Turns auto off, un-bans everything. Keeps your favourites"));
		rows.note(Library.all().size() + " pranks, version " + io.github.somethingsoff.SomethingsOff.version() + ". Press " + MenuButton.keyName() + " in the game to open this menu. Change the key in Options, Controls.");
	}

	// Drawing and keys.

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		g.fill(0, 0, width, tab == Tab.PRANKS ? 71 : tab == Tab.QUICK ? 49 : 27, Look.PANEL);
		g.fill(0, height - 25, width, height, Look.PANEL);
		if (list != null) {
			int top = list.getBottom() + 2;
			g.fill(0, top, width, height - 25, Look.PANEL);
			String text = found.isEmpty() ? onlyStars && state.stars().isEmpty() ? "No favourites yet. Click the star beside a prank to keep it here." : "Nothing matches. Try fewer words."
					: picked == null ? found.size() + (found.size() == 1 ? " prank" : " pranks") + ". Click one to see all of it, double click to do it." : Look.sentence(picked.text());
			int y = top + 3;
			for (var line : font.split(Component.literal(text), width - 14).stream().limit(2).toList()) {
				g.text(font, line, 7, y, picked == null ? Look.DIM : Look.WHITE);
				y += 10;
			}
		}
		super.extractRenderState(g);
		boolean fresh = System.currentTimeMillis() < saidUntil;
		String line = fresh ? said : (running() ? "Auto is on" : "Auto is off") + "  |  " + Math.max(0, state.people().size() - 1) + (state.people().size() == 2 ? " friend here" : " friends here")
				+ (state.running() > 0 ? "  |  something is going on" : "");
		g.text(font, Look.cut(font, Look.sentence(line), width - 90), 7, height - 17, fresh ? Look.YOLK : Look.DIM);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.isConfirmation() && list != null && picked != null && (getFocused() == list || getFocused() == box)) {
			perform(picked);
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void tick() {
		if (minecraft.getSingleplayerServer() == null) {
			onClose();
		} else if (++ticks % 10 == 0) {
			refresh();
		}
	}

	/** The world has to keep going, or nothing would happen. */
	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}
}
