package dev.matchpoint.client;

import dev.matchpoint.ArenaMap;
import dev.matchpoint.Mode;
import dev.matchpoint.Phase;
import dev.matchpoint.Settings;
import dev.matchpoint.State;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * What's about to be played, always in view: the place, slowly passing by, and under it everything that matters about
 * the game that's chosen. A click opens the page about it.
 */
final class Poster extends Piece {
	private record Fact(String icon, String text, boolean careful) {
		Fact(String icon, String text) {
			this(icon, text, false);
		}
	}

	private final Settings settings;
	private final String name;
	private final Runnable onPress;
	/** Where the buttons under it begin. */
	private int end;
	/** Where the line about bots is, for its buttons. */
	private int botsAt;
	private String line = "";
	private List<Fact> facts = List.of();

	Poster(int x, int y, int width, int height, String name, Settings settings, Runnable onPress) {
		super(width, height, Component.literal("Chosen: " + name));
		setX(x);
		setY(y);
		this.name = name;
		this.settings = settings;
		this.onPress = onPress;
	}

	@Override
	void press(int button) {
		onPress.run();
	}

	@Override
	float round() {
		return 8;
	}

	@Override
	float give() {
		return 0.008f;
	}

	/** Everything on it has to fit above there. */
	void until(int y) {
		end = y;
	}

	int botsAt() {
		return botsAt;
	}

	/** How high the picture on it is. Whatever isn't needed for words goes to it. */
	private int tall(int lines, int facts) {
		return Math.clamp(end - getY() - 34 - lines * 10 - facts * 14 - 21 - 22, 56, Math.max(56, width * 5 / 6));
	}

	/** What there is to know about these settings, in as few words as possible. */
	private static List<Fact> facts(Settings s, State state) {
		List<Fact> facts = new ArrayList<>();
		long playing = state.players.stream().filter(p -> !s.spectators.contains(p.id())).count();
		facts.add(new Fact(Glyph.USERS, playing + (playing == 1 ? " player" : " players")));
		facts.add(new Fact(Glyph.MAP_PIN, s.goal.arena != null ? s.goal.arena.label : s.map.label));
		if (s.teamCount() > 0) facts.add(new Fact(Glyph.FLAG, s.teamCount() + " teams"));
		if (s.usesItems()) facts.add(new Fact(Glyph.BACKPACK, switch (s.gatherMode) {
			case TIMER -> Settings.duration(s.gatherSeconds) + " to gather items";
			case ITEM_LIMIT -> s.itemSlots + (s.itemSlots == 1 ? " item each" : " items each");
			case LOADOUT -> "Loadouts";
			case KIT -> "Everyone's own kit";
			case RANDOM -> "Random items";
			case NOTHING -> "Starter gear";
		}));
		if (!s.goal.together() && s.matchMode != Settings.MatchMode.SINGLE) facts.add(new Fact(Glyph.TROPHY, switch (s.matchMode) {
			case ROUNDS -> s.matchTarget + " rounds";
			case KNOCKOUT -> "Tournament";
			default -> "First to " + (s.winBy == Settings.WinBy.SURVIVAL ? Settings.duration(s.matchTarget * 10) : s.matchTarget);
		}));
		int odd = s.twists.size() + s.randomTwists;
		if (odd > 0) facts.add(new Fact(Glyph.SPARKLES, s.twists.size() == 1 && odd == 1 ? s.twists.iterator().next().label : odd + (odd == 1 ? " twist" : " twists")));
		// Nobody should find out about this one afterwards.
		if (!s.returnItems) facts.add(new Fact(Glyph.TRIANGLE_ALERT, "Nobody gets their items back", true));
		return facts;
	}

	private static String bots(Settings s, State state) {
		long playing = state.players.stream().filter(p -> !s.spectators.contains(p.id())).count();
		int bots = s.botsMakeRoom ? (int) Math.max(0, s.bots - Math.max(0, playing - 1)) : s.bots;
		return bots == 0 ? "No bots" : bots + (bots == 1 ? " bot" : " bots");
	}

	private final Motion.Glide high = Motion.kept("poster", 0.2);

	@Override
	void paint(GuiGraphicsExtractor g, float over) {
		State state = MatchpointClient.state;
		boolean live = state.phase != Phase.IDLE;
		line = Mode.of(settings.goal).line();
		facts = facts(settings, state);
		List<FormattedCharSequence> lines = Type.SMALL.lines(line, width - 22);
		int n = Math.min(2, lines.size()), x = getX(), y = getY();
		float tall = high.to(tall(n, facts.size()));
		Draw.round(g, x, y, width, height, 8, Look.CARD);
		Scenery.show(g, settings, x, y, width, tall + 14);
		Draw.down(g, x, y + tall - 46, width, 60.5f, Look.CARD & 0xFFFFFF, Look.CARD);
		Draw.cut(g, x, y, width, tall, 8, Look.WINDOW, Draw.TOP);
		Draw.ring(g, x, y, width, height, 8, Look.mix(0xFF2B3548, Look.accent(), 0.25f + 0.35f * over));

		Type big = Type.HEAD.width(name) <= width - 22 ? Type.HEAD : Type.TITLE;
		big.at(g, big.cut(name, width - 22), x + 11, y + tall + 6, Look.TEXT);
		float at = y + tall + 18.5f;
		for (int i = 0; i < n; i++) Type.SMALL.at(g, lines.get(i), x + 11, at + i * 10, Look.QUIET);
		at += n * 10 + 7;
		for (Fact fact : facts) {
			if (at + 6 > end) break;
			Type.BODY.icon(g, fact.icon, x + 16, at, fact.careful ? Look.BAD : Look.accent());
			Type.BODY.left(g, fact.text, x + 26, at, width - 34, fact.careful ? Look.BAD : 0xFFD5DCE8);
			at += 14;
		}
		botsAt = 0;
		if (!live && at + 8 <= end) {
			// The bots have buttons next to them, so nobody has to look for how to play alone.
			botsAt = Math.round(at) - 5;
			Type.BODY.icon(g, Glyph.BOT, x + 16, at + 4, Look.accent());
			Type.BODY.left(g, bots(settings, state), x + 26, at + 4, width - 80, settings.bots == 0 ? Look.QUIET : 0xFFD5DCE8);
			at += 20;
		}
		if (at + 16 <= end) faces(g, state, x + 9, Math.min(end - 20, at + 2));
	}

	/** Everyone who's here. Whoever only watches is darker. */
	private void faces(GuiGraphicsExtractor g, State state, float x, float y) {
		int n = state.players.size(), most = (width - 18) / 19, shown = n <= most ? n : most - 1;
		for (int i = 0; i < shown; i++) {
			State.PlayerInfo p = state.players.get(i);
			Look.face(g, p.id(), x + i * 19, y, 16);
			if (settings.spectators.contains(p.id())) Draw.rect(g, x + i * 19, y, 16, 16, 0xA01A202D);
		}
		if (shown < n) Type.STRONG.left(g, "+" + (n - shown), x + shown * 19 + 2, y + 8, 30, Look.QUIET);
	}

	/** Places without a picture of their own get those of all maps, one after another. */
	static boolean any(ArenaMap map) {
		return map == ArenaMap.RANDOM || map == ArenaMap.VOTE || map == ArenaMap.MY_WORLD;
	}
}
