package dev.matchpoint.client;

import dev.matchpoint.Icons;
import dev.matchpoint.Loadout;
import dev.matchpoint.Settings;
import dev.matchpoint.State;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * All of the owner's powers in one place: who it's for on the left, everything that can be done to them on the right.
 * What there is comes from the game, so it's always the same as in the menu without the mod.
 */
final class PowersScreen extends Stage {
	static final String ALL = "all", WORLD = "world";
	private static final int BAR = 36, GAP = 5;

	/** Groups that belong together, on one page. */
	private enum Tab {
		POWERS("Powers", Glyph.ZAP, "Move", "Help and boosts", "Just for fun", "This round", "Everyone but you", "Everyone, you too", "The world"),
		FIGHT("The fight", Glyph.SWORDS, "During the fight", "Make something happen"),
		PRANKS("Pranks", Glyph.GHOST, "Surprise pranks", "Slow burn", "Scares", "Mess with them", "Silly"),
		STOP("Stop", Glyph.BAN, "Stop them from", "Stop all friends from", "Their menu"),
		SAY("Say and give", Glyph.MESSAGE_CIRCLE, "On the big screen", "Message", "Give them");

		final String label, icon;
		final List<String> groups;

		Tab(String label, String icon, String... groups) {
			this.label = label;
			this.icon = icon;
			this.groups = List.of(groups);
		}

		static Tab of(String group) {
			for (Tab tab : values()) if (tab.groups.contains(group)) return tab;
			return POWERS;
		}
	}

	private String target;
	/** Kept between openings and between players, so the same prank on the next one is one click. */
	private static Tab tab = Tab.POWERS;
	private static String typed = "", find = "";
	private String shown = "";
	private int ticks;
	private int x0, y0, wide, high, side;
	private Scroller scroll;
	private Field box;
	private Still.Words name, about;
	/** Everything that's made again when something changes. The rest stays, so nobody loses what they're typing. */
	private final List<AbstractWidget> changing = new ArrayList<>();
	private final Map<String, Double> scrolled = new LinkedHashMap<>();

	PowersScreen(MatchpointScreen parent, String target) {
		super(parent, Component.literal("Owner powers"));
		this.target = target;
	}

	private State.PlayerInfo info() {
		return MatchpointClient.state.players.stream().filter(p -> p.id().equals(target)).findFirst().orElse(null);
	}

	private static Settings s() {
		return MatchpointClient.settings();
	}

	private boolean known() {
		return target.equals(MatchpointClient.state.target);
	}

	private String showing() {
		State state = MatchpointClient.state;
		StringBuilder now = new StringBuilder(target).append(tab).append(find).append(state.players).append(state.again).append(known());
		if (known()) for (State.PowerGroup group : state.powers) for (State.Power power : group.powers) now.append(power.label);
		return now.append(s().friendsMenu).append(s().mayChange(target)).append(s().mayStart(target)).append(Loadouts.MINE.all().size()).toString();
	}

	@Override
	void build() {
		MatchpointClient.send("target", target);
		changing.clear();
		wide = Math.min(width - 24, 720);
		high = Math.min(height - 24, 430);
		x0 = (width - wide) / 2;
		y0 = (height - high) / 2;
		side = wide >= 420 ? 106 : 30;
		int x = x0 + side + 13, right = x0 + wide - 12, search = Math.min(140, (right - x) / 3);
		addRenderableWidget(Flat.builder("Back", b -> onClose()).bounds(right - 20, y0 + 10, 20, 20).icon(Glyph.X).alone().quiet().tip("Back (Esc)").build());
		name = addRenderableWidget(new Still.Words(x, y0 + 10, right - x - search - 30, 18, Component.empty(), Look.TEXT).type(Type.HEAD));
		about = addRenderableWidget(new Still.Words(x, y0 + 28, right - x - search - 30, 10, Component.empty(), Look.QUIET).type(Type.SMALL));
		box = addRenderableWidget(new Field(right - search - 26, y0 + 10, search, 20, "Find a power", "Find a power", Glyph.SEARCH));
		box.setMaxLength(30);
		box.setValue(find);
		box.setResponder(text -> {
			find = text;
			fill();
		});
		scroll = null;
		fill();
	}

	@Override
	void ground(GuiGraphicsExtractor g) {
		Look.window(g, x0, y0, wide, high);
		Draw.round(g, x0 + 1, y0 + 1, side, high - 2, 8, Look.SIDE, Draw.LEFT);
		Draw.only(g, x0 + side + 1, y0 + 1, wide - side - 2, high - 2);
		Draw.glow(g, x0 + side + (wide - side) * 0.4f, y0 - 8, wide * 0.4f, 80, Look.fade(Look.GOLD, 0.09f));
		g.disableScissor();
		if (side > 40) Type.TITLE.at(g, "Who?", x0 + 13, y0 + 24, Look.GOLD);
	}

	private <T extends AbstractWidget> T put(T widget) {
		changing.add(addRenderableWidget(widget));
		return widget;
	}

	/** Everything that depends on how things are now. */
	private void fill() {
		if (scroll != null) scrolled.put(target + tab + find, scroll.getScrollAmount());
		changing.forEach(this::removeWidget);
		changing.clear();
		shown = showing();
		people();
		State.PlayerInfo p = info();
		name.setMessage(Component.literal(target.equals(ALL) ? "Everyone" : target.equals(WORLD) ? "The world" : p == null ? "Not here any more" : p.name() + (p.owner ? " (you)" : "")).copy());
		about.setMessage(Component.literal(target.equals(ALL) ? "Everyone at once." : target.equals(WORLD) ? "Time, weather and game speed." : p == null ? "" : about(p)));
		again();
		List<State.PowerGroup> groups = known() ? new ArrayList<>(MatchpointClient.state.powers) : List.of();
		if (p != null && !p.owner && s().friendsMenu && known()) {
			State.PowerGroup menu = new State.PowerGroup();
			menu.name = "Their menu";
			menu.help = "What they can do in the friends' menu.";
			groups.add(menu);
		}
		int x = x0 + side + 13, room = wide - side - 25, y = y0 + 46;
		List<Tab> tabs = List.of(Tab.values()).stream().filter(t -> groups.stream().anyMatch(g -> Tab.of(g.name) == t)).toList();
		if (!tabs.isEmpty() && !tabs.contains(tab)) tab = tabs.getFirst();
		if (tabs.size() > 1) {
			// Each as wide as its name needs, and what's left is shared. Without the pictures when it's tight.
			float words = 0;
			for (Tab one : tabs) words += Type.STRONG.width(one.label);
			float free = room - GAP * (tabs.size() - 1) - words;
			boolean pictures = free >= 27 * tabs.size();
			float from = x;
			for (int i = 0; i < tabs.size(); i++) {
				Tab to = tabs.get(i);
				float until = from + Type.STRONG.width(to.label) + free / tabs.size();
				int left = Math.round(from), each = Math.round(until) - left;
				from = until + GAP;
				Flat chip = put(Flat.builder(Component.literal(to.label), b -> {
					tab = to;
					find = "";
					box.setValue("");
					fill();
				}).bounds(left, y, each, 20).icon(pictures ? to.icon : null).build());
				chip.chosen = find.isBlank() && to == tab;
			}
			y += 26;
		}
		int columns = Math.clamp((room - 8) / 132, 2, 4), column = (room - 8 - GAP * (columns - 1)) / columns, full = room - 8;
		GridLayout content = new GridLayout().spacing(GAP);
		GridLayout.RowHelper rows = content.createRowHelper(columns);
		boolean any = false;
		for (State.PowerGroup group : groups) {
			String words = find.strip().toLowerCase(Locale.ROOT);
			if (words.isEmpty() && Tab.of(group.name) != tab) continue;
			List<State.Power> powers = words.isEmpty() ? group.powers : group.powers.stream().filter(o -> (o.label + " " + o.help + " " + group.name).toLowerCase(Locale.ROOT).contains(words)).toList();
			boolean menu = group.name.equals("Their menu");
			if (powers.isEmpty() && !(menu && words.isEmpty())) continue;
			any = true;
			rows.addChild(new Still.Heading(full, group.name), columns);
			boolean message = group.name.equals("Message");
			if (message) rows.addChild(message(full - column - GAP), columns - 1);
			int used = message ? columns - 1 : 0;
			for (State.Power power : powers) {
				rows.addChild(new Tile(column, power, this));
				used++;
			}
			if (menu) {
				rows.addChild(may("Change settings", s().mayChange(target), column, v -> s().mayChange.put(target, v)));
				rows.addChild(may("Start games", s().mayStart(target), column, v -> s().mayStart.put(target, v)));
				used += 2;
			}
			if (group.name.equals("Give them")) for (Loadout gear : Loadouts.MINE.all().subList(0, Math.min(6, Loadouts.MINE.all().size()))) {
				State.Power give = new State.Power();
				give.label = gear.name;
				give.help = "";
				give.what = "givegear";
				give.text = Settings.GSON.toJson(gear);
				rows.addChild(new Tile(column, give, this));
				used++;
			}
			// The next group starts on a line of its own.
			while (used++ % columns != 0) rows.addChild(new Still.Gap(column, 30));
		}
		if (!any) put(new Still.Words(x + 2, y + 6, room, 20, Component.literal(!known() ? "" : groups.isEmpty() ? "They left. Pick someone else." : "Nothing found for \"" + find.strip() + "\"."), Look.QUIET));
		int bottom = y0 + high - (recent().isEmpty() ? 2 : BAR);
		scroll = put(new Scroller(content, x, y, room, Math.max(40, bottom - y)));
		Double before = scrolled.get(target + tab + find);
		if (before != null) scroll.jump(before);
		// Another person or another page comes in from below. The same one with news just stays.
		if (!(target + tab).equals(came)) scroll.come(1);
		came = target + tab;
	}

	private String came = "";

	private AbstractWidget message(int width) {
		Field message = new Field(0, 0, width, 30, "Message", target.equals(ALL) ? "Pizza is here!" : "Nice shot!", Glyph.MESSAGE_CIRCLE);
		message.setMaxLength(100);
		message.setValue(typed);
		message.setResponder(text -> typed = text);
		return message;
	}

	private AbstractWidget may(String label, boolean on, int width, java.util.function.Consumer<Boolean> change) {
		return new Cell.Switch(label, null, width, on, on, v -> {
			change.accept(v);
			MatchpointClient.saveSettings();
		});
	}

	/** Who it's for. */
	private void people() {
		List<State.PlayerInfo> players = MatchpointClient.state.players;
		int n = players.size() + 2, each = Math.clamp((high - 48) / n, 14, 24), x = x0 + 6, y = y0 + 34, w = side - 11;
		put(new Who(w, each - 1, "Everyone", null, Glyph.USERS, target.equals(ALL), () -> to(ALL))).setPosition(x, y);
		put(new Who(w, each - 1, "The world", null, Glyph.GLOBE, target.equals(WORLD), () -> to(WORLD))).setPosition(x, y += each);
		y += 5;
		for (State.PlayerInfo p : players) {
			y += each;
			if (y + each > y0 + high - 6) break;
			put(new Who(w, each - 1, p.name(), p.id(), null, p.id().equals(target), () -> to(p.id()))).setPosition(x, y);
		}
	}

	private void to(String who) {
		if (scroll != null) scrolled.put(target + tab + find, scroll.getScrollAmount());
		scroll = null;
		target = who;
		MatchpointClient.send("target", target);
		fill();
	}

	private static List<String> recent() {
		return MatchpointClient.state.recent == null ? List.of() : MatchpointClient.state.recent;
	}

	/** The last powers, one click each. */
	private void again() {
		List<String> recent = recent();
		int x = x0 + side + 13, y = y0 + high - BAR + 8, end = x0 + wide - 12;
		for (int i = 0; i < recent.size(); i++) {
			String label = (i == 0 ? "Again: " : "") + recent.get(i);
			int each = Math.min(190, (int) Type.STRONG.width(label) + (i == 0 ? 36 : 22));
			if (x + each > end) break;
			String index = String.valueOf(i);
			put(Flat.builder(label, b -> MatchpointScreen.power("again", null, index)).bounds(x, y, each, 20).icon(i == 0 ? Glyph.REFRESH_CW : null).build()).tone(i == 0 ? Look.GOOD : 0);
			x += each + GAP;
		}
	}

	private void run(State.Power power) {
		boolean say = power.what.equals("say") || power.what.equals("tell");
		if (say && typed.isBlank()) return;
		MatchpointScreen.power(power.what, target.equals(ALL) || target.equals(WORLD) ? null : target, say ? typed : power.text.isEmpty() ? null : power.text);
		if (say) {
			typed = "";
			fill();
		}
		// Seeing through someone's eyes doesn't work with a window in the way.
		if (power.what.equals("watch")) leave();
	}

	/** Whatever has no page or no picture of its own yet. */
	static List<String> forgotten(List<State.PowerGroup> groups) {
		List<String> all = new ArrayList<>();
		for (State.PowerGroup group : groups) {
			if (List.of(Tab.values()).stream().noneMatch(t -> t.groups.contains(group.name))) all.add(group.name);
			for (State.Power power : group.powers) if (Icons.power(power.what, power.text).equals("command_block")) all.add(power.label);
		}
		return all;
	}

	/** One line about someone: health, how the round goes, and what the owner did to them. */
	static String about(State.PlayerInfo p) {
		List<String> parts = new ArrayList<>();
		if (!p.about.isEmpty()) parts.add(p.about);
		if (p.frozen) parts.add("frozen");
		if (p.safe) parts.add("protected");
		if (p.flying) parts.add("flying");
		if (p.glowing) parts.add("glowing");
		if (p.size != 0) parts.add(p.size < 0 ? "tiny" : "giant");
		if (!p.limits.isEmpty()) parts.add(p.limits.size() == 1 ? "1 thing stopped" : p.limits.size() + " things stopped");
		if (!p.boosts.isEmpty()) parts.add(p.boosts.size() == 1 ? "1 boost" : p.boosts.size() + " boosts");
		if (!p.sneaky.isEmpty()) parts.add(p.sneaky.size() == 1 ? "1 slow prank" : p.sneaky.size() + " slow pranks");
		if (p.watched) parts.add("you're watching");
		return String.join(", ", parts);
	}

	static String line(State.PlayerInfo p) {
		return p.name() + (p.owner ? " (you)" : "") + "\n" + about(p);
	}

	@Override
	public void tick() {
		if (!MatchpointClient.state.allowed) {
			onClose();
			return;
		}
		if (++ticks % 20 == 0) MatchpointClient.send("state", "");
		if (!showing().equals(shown) && !writing() && !Tile.asking()) fill();
	}

	/** Whether keys go into the message now, which would be lost when it's made again. */
	private boolean writing() {
		GuiEventListener focused = getFocused();
		while (focused instanceof ContainerEventHandler container && container.getFocused() != null) focused = container.getFocused();
		return focused instanceof EditBox e && e != box;
	}

	@Override
	public void removed() {
		super.removed();
		MatchpointClient.send("target", "");
	}

	/** Someone, or everyone, to use powers on. */
	private static final class Who extends Piece {
		/** The light behind the one that's chosen slides along. */
		private static final Motion.Glide AT = new Motion.Glide(0.17);
		private final String face, icon;
		private final boolean chosen;
		private final Runnable onPress;

		Who(int width, int height, String name, String face, String icon, boolean chosen, Runnable onPress) {
			super(width, height, Component.literal(name));
			this.face = face;
			this.icon = icon;
			this.chosen = chosen;
			this.onPress = onPress;
			// On a small window there's only room for the pictures.
			if (width < 40) tip(name);
		}

		@Override
		void press(int button) {
			onPress.run();
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			float middle = getY() + height / 2f;
			if (chosen) {
				float y = AT.to(getY());
				Draw.round(g, getX(), y, width, height, 5, Look.mix(Look.SIDE, Look.GOLD, 0.18f));
				Draw.round(g, getX(), y + height / 2f - 5, 2, 10, 1, Look.GOLD);
			} else if (over > 0) Draw.round(g, getX(), getY(), width, height, 5, Look.fade(0xFFFFFF, 0.06f * over));
			int shade = chosen ? Look.TEXT : Look.mix(Look.QUIET, Look.TEXT, over);
			boolean words = width > 40;
			float at = words ? getX() + 14 : getX() + width / 2f;
			if (face != null) Look.face(g, face, at - 8, middle - 8, 16);
			else Type.TITLE.icon(g, icon, at, middle, chosen ? Look.GOLD : shade);
			if (words) Type.STRONG.left(g, getMessage(), getX() + 28, middle, width - 32, shade);
		}
	}

	/** One power. Green or red while it's on, and it asks once more before something that can't be undone. */
	private static final class Tile extends Piece {
		private static Tile asks;
		private static long asksUntil;

		private final State.Power power;
		private final PowersScreen screen;
		private final ItemStack icon;
		private final String label, value;
		private final int tone;

		Tile(int width, State.Power power, PowersScreen screen) {
			super(width, 30, Component.literal(power.label));
			this.power = power;
			this.screen = screen;
			icon = Look.picture(Icons.power(power.what, power.text));
			int colon = power.label.indexOf(": ");
			label = colon < 0 ? power.label : power.label.substring(0, colon);
			value = colon < 0 ? null : power.label.substring(colon + 2);
			boolean undo = List.of("Unfreeze", "Unprotect", "Stop flying", "Stop glowing", "Stop watching", "Unfreeze all", "Stop all glowing").contains(power.label);
			tone = "Stopped".equals(value) ? Look.BAD : "On".equals(value) || undo ? Look.GOOD : 0;
			tip(dev.matchpoint.Hints.power(power.what, power.text));
		}

		static boolean asking() {
			return asks != null && System.currentTimeMillis() < asksUntil;
		}

		@Override
		void press(int button) {
			if (power.sure && !(asks == this && asking())) {
				asks = this;
				asksUntil = System.currentTimeMillis() + 4000;
				return;
			}
			asks = null;
			screen.run(power);
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			boolean sure = asks == this && asking();
			int own = sure ? Look.BAD : tone;
			Draw.round(g, getX(), getY(), width, height, 5, Look.mix(Look.mix(Look.CARD, Look.CARD_OVER, over), own == 0 ? Look.CARD : own, own == 0 ? 0 : 0.18f + 0.08f * over));
			if (own != 0 || over > 0) Draw.ring(g, getX(), getY(), width, height, 5, own == 0 ? Look.fade(Look.EDGE_OVER, over * 0.8f) : Look.fade(own, 0.45f + 0.4f * over));
			Draw.round(g, getX() + 5, getY() + 5, 20, 20, 5, own == 0 ? Look.DEEP : Look.mix(Look.DEEP, own, 0.2f));
			Look.item(g, icon, getX() + 7, getY() + 7, 1);
			float x = getX() + 31, room = width - 36, middle = getY() + height / 2f;
			if (sure) {
				Type.STRONG.left(g, "Sure?", x, middle, room, Look.BAD);
			} else if (value != null) {
				Type.SMALL.at(g, Type.SMALL.cut(label, room), x, getY() + 12, Look.QUIET);
				Type.STRONG.at(g, Type.STRONG.cut(value, room), x, getY() + 23, own == 0 ? value.equals("Off") || value.equals("Allowed") ? Look.FAINT : Look.TEXT : own);
			} else {
				List<net.minecraft.util.FormattedCharSequence> lines = Type.STRONG.lines(label, room);
				int shade = own == 0 ? Look.mix(0xFFD8DFEA, Look.TEXT, over) : own;
				if (lines.size() == 1) Type.STRONG.at(g, lines.getFirst(), x, middle + Type.STRONG.caps() / 2, shade);
				else for (int i = 0; i < 2; i++) Type.STRONG.at(g, lines.get(i), x, getY() + 13 + i * 10, shade);
			}
		}
	}
}
