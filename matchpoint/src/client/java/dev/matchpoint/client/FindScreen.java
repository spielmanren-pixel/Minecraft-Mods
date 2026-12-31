package dev.matchpoint.client;

import dev.matchpoint.ArenaMap;
import dev.matchpoint.Finder;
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
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Finds anything by a word: games, presets, maps, twists, loadouts, settings, players. Typing "volcano" and pressing
 * Enter picks the map, so nobody has to remember where something lives. Ctrl+F in the panel opens it.
 */
final class FindScreen extends Sheet {
	private static final int ROW = 24;
	private static String typed = "";
	/** What was picked last, for when nothing is typed. */
	private static final List<String> RECENT = new ArrayList<>();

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
	/** For when there is nothing to show. */
	private Still.Words none;
	private final Motion.Glide light = new Motion.Glide(0.1);

	FindScreen(MatchpointScreen panel) {
		super(panel, "Find");
		this.panel = panel;
	}

	/** What it's for is clear from the box at the top. */
	@Override
	boolean named() {
		return false;
	}

	@Override
	int bar() {
		return 10;
	}

	@Override
	int most() {
		return 430;
	}

	@Override
	void fill() {
		Field box = addRenderableWidget(new Field(left - 4, top - 2, room - 20, 24, "Find", null, "spyglass"));
		box.setMaxLength(40);
		box.setValue(typed);
		box.setResponder(text -> {
			typed = text;
			chosen = first = 0;
			search();
		});
		setInitialFocus(box);
		rows.clear();
		fit = Math.max(1, (tall - 30) / ROW);
		for (int i = 0; i < fit; i++) rows.add(addRenderableWidget(new Row(left, top + 30 + i * ROW, room, i)));
		none = addRenderableWidget(new Still.Words(left + 8, top + 34, room - 16, 14, Component.empty(), Look.QUIET));
		search();
	}

	private static Settings s() {
		return MatchpointClient.settings();
	}

	private void back(Runnable then) {
		back();
		then.run();
	}

	/** Everything there is to find right now. */
	private List<Entry> all() {
		Settings s = s();
		List<Entry> all = new ArrayList<>();
		if (MatchpointScreen.mayChange()) {
			for (Presets.Shown p : MatchpointClient.presets) all.add(new Entry(p.name, "Preset", p.icon, p.id.equals(s.preset) ? "Chosen" : "", p.line, null, false, () -> back(() -> {
				MatchpointClient.preset("use", p.id, "", "", "");
				panel.openPage(MatchpointScreen.GAME);
			})));
			for (Mode m : Mode.ALL) all.add(new Entry(m.label(), "Game", m.icon(), s.goal == m.goal() ? "Chosen" : "", m.line(), m.line(), false, () -> back(() -> panel.choose(m))));
			for (dev.matchpoint.OwnMaps.Shown m : MatchpointClient.maps) all.add(new Entry(m.name, "Map", "filled_map", s.goal == dev.matchpoint.Settings.Goal.BEDWARS ? s.bedMap.equals(m.name) ? "Chosen" : "" : s.goal == dev.matchpoint.Settings.Goal.SKYWARS ? s.skyMap.equals(m.name) ? "Chosen" : "" : s.map == ArenaMap.OWN && s.ownMap.equals(m.name) ? "Chosen" : "", m.by, null, true, () -> {
				if (s().goal == dev.matchpoint.Settings.Goal.BEDWARS && m.beds > 1) {
					s().bedTheme = dev.matchpoint.BedPlan.Theme.OWN;
					s().bedMap = m.name;
				} else if (s().goal == dev.matchpoint.Settings.Goal.SKYWARS && m.sky) {
					s().skyTheme = dev.matchpoint.SkyTheme.OWN;
					s().skyMap = m.name;
				} else s().place(new dev.matchpoint.Place(ArenaMap.OWN, m.name));
				panel.changedElsewhere();
			}));
			for (ArenaMap m : ArenaMap.values()) {
				if (!ArenaMap.BUILT.contains(m) && m != ArenaMap.RANDOM && m != ArenaMap.VOTE && m != ArenaMap.MY_WORLD) continue;
				all.add(new Entry(m.label, "Map", Icons.map(m), s.map == m ? "Chosen" : "", m.style() + " " + m.description, dev.matchpoint.Hints.value(m), true, () -> {
					s().place(new dev.matchpoint.Place(m, ""));
					panel.changedElsewhere();
				}));
			}
			for (Twist t : Twist.values()) all.add(new Entry(t.label, "Twist", Icons.twist(t), s.twists.contains(t) ? "ON" : "", t.group.label + " " + t.description, dev.matchpoint.Hints.value(t), true, () -> {
				Twist.toggle(s().twists, t);
				panel.changedElsewhere();
			}));
			for (Loadout l : Loadouts.GAME.all()) all.add(new Entry(l.name, "Loadout", "armor_stand", s.gatherMode == Settings.GatherMode.LOADOUT && l.id.equals(s.loadout) ? "Chosen" : "", "", null, true, () -> {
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
				String words = page.title() + " " + section.title() + " " + Finder.also(option);
				// A switch is one click from here. Anything else has more to choose from than fits in a row.
				if (option instanceof Options.Toggle toggle && MatchpointScreen.mayChange()) all.add(new Entry(label, page.title(), Icons.option(option), toggle.on(s) ? "ON" : "OFF", words, dev.matchpoint.Hints.of(option, s), true, () -> {
					toggle.set(s(), !toggle.on(s()));
					panel.changedElsewhere();
				}));
				else all.add(new Entry(label, page.title(), Icons.option(option), value == null ? "" : value, words, dev.matchpoint.Hints.of(option, s), false, () -> back(() -> panel.jumpTo(tab, label, section.title()))));
			}
		}
		all.add(new Entry("Stats and leaderboards", "Page", "golden_helmet", "", "records level wins kills", null, false, () -> back(() -> panel.openPage(MatchpointScreen.STATS))));
		if (MatchpointClient.state.allowed) {
			all.add(new Entry("Loadouts", "Page", "armor_stand", "", "kits gear make", null, false, () -> minecraft.gui.setScreen(new LoadoutsScreen(panel))));
			all.add(new Entry("My gear", "Page", "netherite_chestplate", "", "op items give", null, false, () -> minecraft.gui.setScreen(new GearScreen(panel))));
			for (State.PlayerInfo p : MatchpointClient.state.players) all.add(new Entry(p.name, "Player", "player_head", "", "powers friend freeze heal prank", null, false, () -> minecraft.gui.setScreen(new PowersScreen(panel, p.id))));
		}
		return all;
	}

	private void search() {
		List<Entry> all = all();
		if (typed.isBlank()) {
			found = RECENT.stream().flatMap(key -> all.stream().filter(e -> e.key().equals(key)).limit(1)).toList();
			// Below what they looked for last, a few of everything there is.
			List<Entry> ideas = new ArrayList<>(found);
			for (String kind : List.of("Game", "Map", "Twist")) all.stream().filter(e -> e.kind().equals(kind) && e.value().isEmpty() && !ideas.contains(e)).skip(day(kind)).limit(3).forEach(ideas::add);
			found = ideas;
		} else {
			found = all.stream().filter(e -> place(e) < 9).sorted(Comparator.comparingInt(FindScreen::place)).toList();
		}
		none.setMessage(Component.literal(found.isEmpty() ? "Nothing found" : ""));
		chosen = Math.clamp(chosen, 0, Math.max(0, found.size() - 1));
		show();
	}

	/** Other ideas every day. */
	private static int day(String kind) {
		return (int) (System.currentTimeMillis() / 86_400_000 * 5 % (kind.equals("Game") ? 20 : 12));
	}

	private static int place(Entry e) {
		return Finder.place(e.name, e.kind + " " + e.words, typed);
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
			super(width, ROW - 2, Component.empty());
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
			// The light behind the chosen one glides from row to row.
			if (first + index == chosen) {
				float at = light.to(getY());
				Draw.round(g, getX(), at, width, height, Look.ROUND, Look.mix(Look.CARD, Look.accent(), 0.24f));
				Draw.round(g, getX(), at + height / 2f - 6, 2, 12, 1, Look.accent());
			} else if (over > 0) Draw.round(g, getX(), getY(), width, height, Look.ROUND, Look.fade(Look.CARD_OVER, over));
			Look.item(g, icon, getX() + 7, getY() + 3, 1);
			float middle = getY() + height / 2f, right = getRight() - 9, kind = Type.SMALL.width(entry.kind), value = Math.min(120, Type.STRONG.width(entry.value));
			Type.SMALL.at(g, entry.kind, right - kind, middle + 3, Look.FAINT);
			if (!entry.value.isEmpty()) Type.STRONG.left(g, entry.value, right - kind - 9 - value, middle, value + 2, entry.value.equals("OFF") ? Look.QUIET : Look.GOOD);
			Type.STRONG.left(g, entry.name, getX() + 29, middle, right - kind - 18 - value - getX() - 29, Look.TEXT);
		}
	}
}
