package dev.matchpoint.client;

import dev.matchpoint.ArenaMap;
import dev.matchpoint.Icons;
import dev.matchpoint.Loadout;
import dev.matchpoint.Mode;
import dev.matchpoint.Options;
import dev.matchpoint.Presets;
import dev.matchpoint.Settings;
import dev.matchpoint.State;
import dev.matchpoint.Twist;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Finds anything by a word: games, presets, maps, twists, loadouts, settings, players. Typing "volcano" and pressing
 * Enter picks the map, so nobody has to remember where something lives. Ctrl+F in the panel opens it.
 */
final class FindScreen extends Sheet {
	private static final int ROW = 21;
	private static String typed = "";
	/** What was picked last, for when nothing is typed. */
	private static final List<String> RECENT = new ArrayList<>();

	/** Words people use for things that are called something else here. */
	private static final Map<String, String> ALSO = Map.ofEntries(Map.entry("combat", "pvp 1.8 1.8.9 cooldown cps fighting old new modern"), Map.entry("noCooldown", "cps spam click attack speed"), Map.entry("hearts", "hp health life"),
		Map.entry("knockback", "kb velocity"), Map.entry("reachMore", "range distance"), Map.entry("naturalRegen", "heal regeneration saturation"), Map.entry("fightMinutes", "timer time limit length"),
		Map.entry("graceSeconds", "peace protection invincible"), Map.entry("borderMinutes", "zone storm shrink"), Map.entry("gatherMode", "gear kit equipment items"), Map.entry("hostileMobs", "monsters zombies creepers spawn"),
		Map.entry("scoreboard", "sidebar hud"), Map.entry("friendlyFire", "team damage"), Map.entry("teams", "2v2 3v3 sides"), Map.entry("matchMode", "best of series rounds tournament cup bracket"), Map.entry("lives", "respawn deaths"),
		Map.entry("roundSummary", "results stats recap"), Map.entry("matchSummary", "results stats recap"), Map.entry("locatorBar", "compass tracker"), Map.entry("supplyMinutes", "airdrop chest loot"), Map.entry("showWatchers", "spectators ghost heads"));

	/** @param stays the page stays open after a click, to click more of them */
	private record Entry(String name, String kind, String icon, String value, String words, String help, boolean stays, Runnable does) {
		String key() {
			return kind + ":" + name;
		}
	}

	private final MatchpointScreen panel;
	private final List<Row> rows = new ArrayList<>();
	private List<Entry> found = List.of();
	private int chosen, first, fit;
	private Still.Words note;

	FindScreen(MatchpointScreen panel) {
		super(panel, "Find anything");
		this.panel = panel;
	}

	@Override
	int most() {
		return 400;
	}

	@Override
	void build() {
		EditBox box = addRenderableWidget(new EditBox(font, left, top, room, 20, Component.literal("What to find")));
		box.setMaxLength(40);
		box.setHint(Component.literal("A map, a game, a twist, a setting, a friend...").withStyle(EditBox.SEARCH_HINT_STYLE));
		box.setValue(typed);
		box.setResponder(text -> {
			typed = text;
			chosen = first = 0;
			search();
		});
		setInitialFocus(box);
		rows.clear();
		fit = Math.max(1, (tall - 24) / ROW);
		for (int i = 0; i < fit; i++) rows.add(addRenderableWidget(new Row(left, top + 24 + i * ROW, room, i)));
		note = addRenderableWidget(new Still.Words(left, y0 + high - BAR + 11, room - 90, 9, Component.empty(), Look.QUIET));
		bar("Done", 0, 72, null, b -> onClose());
		search();
	}

	private static Settings s() {
		return MatchpointClient.settings();
	}

	private void back(Runnable then) {
		minecraft.gui.setScreen(panel);
		then.run();
	}

	/** Everything there is to find right now. */
	private List<Entry> all() {
		Settings s = s();
		List<Entry> all = new ArrayList<>();
		if (MatchpointScreen.mayChange()) {
			for (Presets.Shown p : MatchpointClient.presets) all.add(new Entry(p.name, "Preset", p.icon, p.id.equals(s.preset) ? "Chosen" : "", p.line, p.line, false, () -> back(() -> {
				MatchpointClient.preset("use", p.id, "", "", "");
				panel.openPage(MatchpointScreen.GAME);
			})));
			for (Mode m : Mode.ALL) all.add(new Entry(m.label(), "Game", m.icon(), s.goal == m.goal() ? "Chosen" : "", m.line(), m.goal().help, false, () -> back(() -> panel.choose(m))));
			for (ArenaMap m : ArenaMap.values()) {
				if (!ArenaMap.BUILT.contains(m) && m != ArenaMap.RANDOM && m != ArenaMap.VOTE && m != ArenaMap.MY_WORLD) continue;
				all.add(new Entry(m.label, "Map", Icons.map(m), s.map == m ? "Chosen" : "", m.style() + " " + m.description, m.description, true, () -> {
					s().map = m;
					panel.changedElsewhere();
				}));
			}
			for (Twist t : Twist.values()) all.add(new Entry(t.label, "Twist", Icons.twist(t), s.twists.contains(t) ? "ON" : "", t.group.label + " " + t.description, t.description, true, () -> {
				Twist.toggle(s().twists, t);
				panel.changedElsewhere();
			}));
			for (Loadout l : Loadouts.GAME.all()) all.add(new Entry(l.name, "Loadout", "armor_stand", s.gatherMode == Settings.GatherMode.LOADOUT && l.id.equals(s.loadout) ? "Chosen" : "", "", GearScreen.contents(l), true, () -> {
				s().gatherMode = Settings.GatherMode.LOADOUT;
				s().loadout = l.id;
				panel.changedElsewhere();
			}));
		}
		for (int i = 0; i < Options.PAGES.size(); i++) {
			if (i == MatchpointScreen.OWNER_TAB && !MatchpointClient.state.allowed) continue;
			Options.Page page = Options.PAGES.get(i);
			int tab = i;
			all.add(new Entry(page.title(), "Page", "book", "", "", null, false, () -> back(() -> panel.openPage(MatchpointScreen.FIRST + tab))));
			for (Options.Section section : page.sections()) for (Options.Option option : section.shown(s)) {
				if (option instanceof Options.Note) continue;
				String label = option.label(s), value;
				if (label == null || label.isBlank()) continue;
				try {
					value = option instanceof Options.Special ? "" : option.value(s);
				} catch (RuntimeException e) {
					value = "";
				}
				String words = page.title() + " " + section.title() + " " + ALSO.getOrDefault(option.key, "") + " " + (option.help() == null ? "" : option.help());
				// A switch is one click from here. Anything else has more to choose from than fits in a row.
				if (option instanceof Options.Toggle toggle && MatchpointScreen.mayChange()) all.add(new Entry(label, page.title(), Icons.option(option), toggle.on(s) ? "ON" : "OFF", words, option.help(), true, () -> {
					toggle.set(s(), !toggle.on(s()));
					panel.changedElsewhere();
				}));
				else all.add(new Entry(label, page.title(), Icons.option(option), value == null ? "" : value, words, option.help(), false, () -> back(() -> panel.jumpTo(tab, label))));
			}
		}
		all.add(new Entry("Stats and leaderboards", "Page", "golden_helmet", "", "records level badges wins kills challenges", null, false, () -> back(() -> panel.openPage(MatchpointScreen.STATS))));
		if (MatchpointClient.state.allowed) {
			all.add(new Entry("Loadouts", "Page", "armor_stand", "", "kits gear make", "Put together what everyone fights with.", false, () -> minecraft.gui.setScreen(new LoadoutsScreen(panel))));
			all.add(new Entry("My gear", "Page", "netherite_chestplate", "", "op items give", "Gear only you can get.", false, () -> minecraft.gui.setScreen(new GearScreen(panel))));
			for (State.PlayerInfo p : MatchpointClient.state.players) all.add(new Entry(p.name, "Player", "player_head", "", "powers friend freeze heal prank", "Everything you can do for them, or to them.", false, () -> minecraft.gui.setScreen(new PowersScreen(panel, p.id))));
		}
		return all;
	}

	private void search() {
		String words = typed.strip().toLowerCase(Locale.ROOT);
		List<Entry> all = all();
		if (words.isEmpty()) {
			found = RECENT.stream().flatMap(key -> all.stream().filter(e -> e.key().equals(key)).limit(1)).toList();
			note.setMessage(Component.literal(found.isEmpty() ? "Try volcano, pvp or tournament" : "What you picked last"));
		} else {
			found = all.stream().filter(e -> place(e, words) < 9).sorted(Comparator.comparingInt(e -> place(e, words))).toList();
			note.setMessage(Component.literal(found.isEmpty() ? "Nothing like that" : found.size() + " found. Arrows and Enter work too"));
		}
		chosen = Math.clamp(chosen, 0, Math.max(0, found.size() - 1));
		show();
	}

	/** Whatever starts with it comes first, then what has it in its name, then what only has to do with it. 9 for not at all. */
	private static int place(Entry e, String words) {
		String name = e.name.toLowerCase(Locale.ROOT);
		if (name.equals(words)) return 0;
		if (name.startsWith(words)) return 1;
		if (name.contains(" " + words)) return 2;
		if (name.contains(words)) return 3;
		String hay = " " + name + " " + e.kind.toLowerCase(Locale.ROOT) + " " + e.words.toLowerCase(Locale.ROOT);
		int worst = 4;
		for (String word : words.split("\\s+")) {
			if (!hay.contains(word)) return 9;
			if (!hay.contains(" " + word)) worst = 5;
		}
		return worst;
	}

	private void show() {
		first = Math.clamp(first, Math.max(0, chosen - fit + 1), Math.max(0, chosen));
		for (Row row : rows) row.fill();
	}

	private void run(int index) {
		if (index < 0 || index >= found.size()) return;
		Entry e = found.get(index);
		RECENT.remove(e.key());
		RECENT.addFirst(e.key());
		while (RECENT.size() > 8) RECENT.removeLast();
		chosen = index;
		e.does.run();
		if (e.stays) search();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.isConfirmation()) {
			run(chosen);
			return true;
		}
		if (event.isUp() || event.isDown()) {
			chosen = Math.clamp(chosen + (event.isUp() ? -1 : 1), 0, Math.max(0, found.size() - 1));
			show();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		if (scrollY == 0 || found.size() <= fit) return super.mouseScrolled(x, y, scrollX, scrollY);
		first = Math.clamp(first - (scrollY > 0 ? 2 : -2), 0, found.size() - fit);
		chosen = Math.clamp(chosen, first, first + fit - 1);
		show();
		return true;
	}

	/** One thing that was found: what it is on the left, what it's set to on the right. */
	private final class Row extends Piece {
		private final int index;
		private Entry entry;
		private ItemStack icon;

		Row(int x, int y, int width, int index) {
			super(width, ROW - 1, Component.empty());
			this.index = index;
			setX(x);
			setY(y);
		}

		void fill() {
			entry = first + index < found.size() ? found.get(first + index) : null;
			visible = active = entry != null;
			setMessage(Component.literal(entry == null ? "" : entry.name));
			if (entry == null) return;
			icon = Look.picture(entry.icon);
			tip(entry.help);
		}

		@Override
		void press(int button) {
			run(first + index);
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			if (entry == null) return;
			boolean on = first + index == chosen;
			Look.box(g, getX(), getY(), width, height, Look.mix(Look.CARD, Look.CARD_OVER, on ? 1 : over), on ? Look.ACCENT : Look.mix(Look.EDGE, Look.EDGE_OVER, over));
			g.fakeItem(icon, getX() + 4, getY() + 2);
			int kind = Look.font().width(entry.kind), value = Math.min(110, Look.font().width(entry.value)), right = getRight() - 7;
			Look.text(g, entry.kind, right - kind, getY() + 6, kind + 2, Look.FAINT);
			if (!entry.value.isEmpty()) Look.text(g, entry.value, right - kind - 8 - value, getY() + 6, value + 2, entry.value.equals("OFF") ? Look.QUIET : Look.GOOD);
			Look.text(g, entry.name, getX() + 25, getY() + 6, right - kind - 14 - value - getX() - 25, Look.TEXT);
		}
	}
}
