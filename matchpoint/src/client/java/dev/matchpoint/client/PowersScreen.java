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
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ScrollableLayout;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * All of the owner's powers in one place: who it's for on the left, everything that can be done to them on the right.
 * What there is comes from the game, so it's always the same as in the menu without the mod.
 */
final class PowersScreen extends Screen {
	static final String ALL = "all", WORLD = "world";
	private static final int BAR = 32, GAP = 4;

	/** Groups that belong together, on one page. */
	private enum Tab {
		POWERS("Powers", "nether_star", "Move", "Help and boosts", "Just for fun", "This round", "Everyone but you", "Everyone, you too", "The world"),
		FIGHT("The fight", "iron_sword", "During the fight", "Make something happen"),
		PRANKS("Pranks", "creeper_head", "Surprise pranks", "Slow burn", "Scares", "Mess with them", "Silly"),
		STOP("Stop", "barrier", "Stop them from", "Stop all friends from", "Their menu"),
		SAY("Say and give", "oak_sign", "On the big screen", "Message", "Give them");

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

	private final MatchpointScreen parent;
	private String target;
	/** Kept between openings and between players, so the same prank on the next one is one click. */
	private static Tab tab = Tab.POWERS;
	private static String typed = "", find = "";
	private String shown = "";
	private int ticks;
	private int x0, y0, wide, high, side;
	private ScrollableLayout scroll;
	private EditBox box;
	private Still.Words name, about;
	/** Everything that's made again when something changes. The rest stays, so nobody loses what they're typing. */
	private final List<AbstractWidget> changing = new ArrayList<>();
	private final Map<String, Double> scrolled = new LinkedHashMap<>();

	PowersScreen(MatchpointScreen parent, String target) {
		super(Component.literal("Owner powers"));
		this.parent = parent;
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
	protected void init() {
		MatchpointClient.send("target", target);
		changing.clear();
		wide = Math.min(width - 12, 760);
		high = Math.min(height - 12, 500);
		x0 = (width - wide) / 2;
		y0 = (height - high) / 2;
		side = wide >= 420 ? 104 : 26;
		addRenderableWidget(new Look.Window(x0, y0, wide, high, side, BAR));
		int x = x0 + side + 10, right = x0 + wide - 10, find_ = Math.min(130, (right - x) / 3);
		name = addRenderableWidget(new Still.Words(x, y0 + 8, right - x - find_ - 8, 9, Component.empty(), Look.TEXT));
		about = addRenderableWidget(new Still.Words(x, y0 + 20, right - x - find_ - 8, 9, Component.empty(), Look.QUIET));
		box = new EditBox(font, right - find_, y0 + 9, find_, 18, Component.literal("Find a power"));
		box.setMaxLength(30);
		box.setHint(Component.literal("Find a power").withStyle(EditBox.SEARCH_HINT_STYLE));
		box.setValue(find);
		box.setResponder(text -> {
			find = text;
			fill();
		});
		addRenderableWidget(box);
		int y = y0 + high - BAR + 6;
		addRenderableWidget(Flat.builder(Component.literal("Back"), b -> onClose()).bounds(right - 72, y, 72, 20).build());
		fill();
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
		name.setMessage(Component.literal(target.equals(ALL) ? "Everyone" : target.equals(WORLD) ? "The world" : p == null ? "Not here any more" : p.name() + (p.owner ? " (you)" : "")).withStyle(ChatFormatting.BOLD));
		about.setMessage(Component.literal(target.equals(ALL) ? "Everyone at once." : target.equals(WORLD) ? "Time, weather and how fast everything goes." : p == null ? "" : about(p)));
		again();
		List<State.PowerGroup> groups = known() ? new ArrayList<>(MatchpointClient.state.powers) : List.of();
		if (p != null && !p.owner && s().friendsMenu && known()) {
			State.PowerGroup menu = new State.PowerGroup();
			menu.name = "Their menu";
			menu.help = "What they may do in the menu for friends.";
			groups.add(menu);
		}
		int x = x0 + side + 10, room = wide - side - 20, y = y0 + 34;
		List<Tab> tabs = List.of(Tab.values()).stream().filter(t -> groups.stream().anyMatch(g -> Tab.of(g.name) == t)).toList();
		if (!tabs.isEmpty() && !tabs.contains(tab)) tab = tabs.getFirst();
		if (tabs.size() > 1) {
			int each = (room - GAP * (tabs.size() - 1)) / tabs.size();
			for (int i = 0; i < tabs.size(); i++) {
				Tab to = tabs.get(i);
				Flat chip = put(Flat.builder(Component.literal(to.label), b -> {
					tab = to;
					find = "";
					box.setValue("");
					fill();
				}).bounds(x + i * (each + GAP), y, each, 20).icon(each >= 74 ? to.icon : null).build());
				chip.chosen = find.isBlank() && to == tab;
			}
			y += 26;
		}
		int columns = Math.clamp((room - 8) / 128, 2, 4), column = (room - 8 - GAP * (columns - 1)) / columns, full = room - 8;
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
				rows.addChild(may("Change settings", s().mayChange(target), column, " can change the settings.", v -> s().mayChange.put(target, v)));
				rows.addChild(may("Start games", s().mayStart(target), column, " can start games.", v -> s().mayStart.put(target, v)));
				used += 2;
			}
			if (group.name.equals("Give them")) for (Loadout gear : Loadouts.MINE.all().subList(0, Math.min(6, Loadouts.MINE.all().size()))) {
				State.Power give = new State.Power();
				give.label = gear.name;
				give.help = "Gives them your gear " + gear.name + ":\n" + GearScreen.contents(gear);
				give.what = "givegear";
				give.text = Settings.GSON.toJson(gear);
				rows.addChild(new Tile(column, give, this));
				used++;
			}
			// The next group starts on a line of its own.
			while (used++ % columns != 0) rows.addChild(new Still.Gap(column, 28));
		}
		if (!any) put(new Still.Words(x + 2, y + 6, room, 20, Component.literal(!known() ? "" : groups.isEmpty() ? "They left. Pick someone else on the left." : "Nothing found for \"" + find.strip() + "\"."), Look.QUIET));
		scroll = new ScrollableLayout(minecraft, content, Math.max(40, y0 + high - BAR - 5 - y));
		scroll.arrangeElements();
		scroll.setPosition(x, y);
		scroll.arrangeElements();
		scroll.visitWidgets(this::put);
		scroll.setScrollAmount(scrolled.getOrDefault(target + tab + find, 0.0));
	}

	private AbstractWidget message(int width) {
		EditBox message = new EditBox(font, 0, 0, width, 28, Component.literal("Message"));
		message.setMaxLength(100);
		message.setHint(Component.literal(target.equals(ALL) ? "Pizza is here!" : "Nice shot!").withStyle(EditBox.SEARCH_HINT_STYLE));
		message.setValue(typed);
		message.setResponder(text -> typed = text);
		return message;
	}

	private AbstractWidget may(String label, boolean on, int width, String help, java.util.function.Consumer<Boolean> change) {
		State.PlayerInfo p = info();
		return new Cell.Switch(label, null, width, on, on, v -> {
			change.accept(v);
			MatchpointClient.saveSettings();
		}).tip((p == null ? "They" : p.name()) + help);
	}

	/** Who it's for. */
	private void people() {
		List<State.PlayerInfo> players = MatchpointClient.state.players;
		int n = players.size() + 2, each = Math.clamp((high - 26 - BAR - 8) / n, 13, 22), y = y0 + 22;
		if (side > 40) put(new Still.Words(x0 + 7, y0 + 8, side - 10, 9, Component.literal("Who?").withStyle(ChatFormatting.BOLD), Look.ACCENT));
		put(new Who(side - 1, each, "Everyone", Look.picture("nether_star"), "Everyone at once.", target.equals(ALL), () -> to(ALL))).setPosition(x0 + 1, y);
		put(new Who(side - 1, each, "The world", Look.picture("grass_block"), "Time, weather and speed.", target.equals(WORLD), () -> to(WORLD))).setPosition(x0 + 1, y += each);
		y += 4;
		for (State.PlayerInfo p : players) {
			y += each;
			if (y + each > y0 + high - BAR) break;
			put(new Who(side - 1, each, p.name(), Look.head(p.id()), line(p), p.id().equals(target), () -> to(p.id()))).setPosition(x0 + 1, y);
		}
	}

	private void to(String who) {
		if (scroll != null) scrolled.put(target + tab + find, scroll.getScrollAmount());
		scroll = null;
		target = who;
		MatchpointClient.send("target", target);
		fill();
	}

	/** The last powers, one click each. */
	private void again() {
		List<String> recent = MatchpointClient.state.recent == null ? List.of() : MatchpointClient.state.recent;
		int x = x0 + 8, y = y0 + high - BAR + 6, end = x0 + wide - 10 - 72 - GAP;
		for (int i = 0; i < recent.size(); i++) {
			int each = Math.min(170, font.width((i == 0 ? "Again: " : "") + recent.get(i)) + 14);
			if (x + each > end) break;
			String index = String.valueOf(i);
			put(Flat.builder(Component.literal((i == 0 ? "Again: " : "") + recent.get(i)), b -> MatchpointScreen.power("again", null, index)).bounds(x, y, each, 20).tooltip(MatchpointScreen.tooltip("Once more, the same way: " + recent.get(i))).build()).tone(i == 0 ? Look.GOOD : 0);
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
		if (power.what.equals("watch")) minecraft.gui.setScreen(null);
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
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void removed() {
		MatchpointClient.send("target", "");
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	/** Someone, or everyone, to use powers on. */
	private static final class Who extends Piece {
		private final ItemStack icon;
		private final boolean chosen;
		private final Runnable onPress;

		Who(int width, int height, String name, ItemStack icon, String help, boolean chosen, Runnable onPress) {
			super(width, height, Component.literal(name));
			this.icon = icon;
			this.chosen = chosen;
			this.onPress = onPress;
			tip(width < 40 ? name + "\n" + help : help);
		}

		@Override
		void press(int button) {
			onPress.run();
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			if (chosen) g.fill(getX(), getY(), getRight(), getBottom(), 0xFF1D2A40);
			else if (over > 0) g.fill(getX(), getY(), getRight(), getBottom(), Look.fade(0xFF1D2A40, Math.round(over * 150)));
			if (chosen) g.fill(getX(), getY(), getX() + 2, getBottom(), Look.ACCENT);
			Look.item(g, icon, getX() + 6, getY() + (height - 14) / 2, 0.875f);
			if (width > 40) Look.text(g, getMessage(), getX() + 25, getY() + (height - 8) / 2, width - 30, chosen ? Look.TEXT : Look.mix(Look.QUIET, Look.TEXT, over));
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
			super(width, 28, Component.literal(power.label));
			this.power = power;
			this.screen = screen;
			icon = Look.picture(Icons.power(power.what, power.text));
			int colon = power.label.indexOf(": ");
			label = colon < 0 ? power.label : power.label.substring(0, colon);
			value = colon < 0 ? null : power.label.substring(colon + 2);
			boolean undo = List.of("Unfreeze", "Unprotect", "Stop flying", "Stop glowing", "Stop watching", "Unfreeze all", "Stop all glowing").contains(power.label);
			tone = "Stopped".equals(value) ? Look.BAD : "On".equals(value) || undo ? Look.GOOD : 0;
			tip(power.help);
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
			int own = sure ? Look.BAD : tone, fill = own == 0 ? Look.CARD : Look.mix(Look.CARD, own, 0.18f);
			Look.box(g, getX(), getY(), width, height, Look.mix(fill, Look.CARD_OVER, over * 0.8f), own == 0 ? Look.mix(Look.EDGE, Look.EDGE_OVER, over) : Look.mix(Look.CARD, own, 0.6f + over * 0.4f));
			g.fakeItem(icon, getX() + 6, getY() + 6);
			int x = getX() + 27, room = width - 32;
			if (sure) {
				Look.text(g, "Sure?", x, getY() + 10, room, Look.BAD);
			} else if (value != null) {
				Look.text(g, label, x, getY() + 5, room, Look.QUIET);
				Look.text(g, value, x, getY() + 15, room, own == 0 ? value.equals("Off") || value.equals("Allowed") ? Look.FAINT : Look.TEXT : own);
			} else {
				List<net.minecraft.util.FormattedCharSequence> lines = Look.font().split(Component.literal(label), room);
				for (int i = 0; i < Math.min(2, lines.size()); i++) g.text(Look.font(), lines.get(i), x, getY() + (lines.size() == 1 ? 10 : 5 + i * 10), own == 0 ? Look.TEXT : own, false);
			}
		}
	}
}
