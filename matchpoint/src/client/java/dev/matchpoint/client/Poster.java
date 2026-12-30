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
	private List<Fact> facts = List.of();

	Poster(int x, int y, int width, int height, String name, Settings settings, Runnable onPress) {
		super(width, height, Component.literal("Chosen: " + name));
		tip(Mode.of(settings.goal).line());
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
		return Look.ROUND;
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
	private int tall(int facts) {
		return Math.clamp(end - getY() - 34 - facts * 17 - 21 - 22, 56, Math.max(56, width * 5 / 6));
	}

	/** What there is to know about these settings, in as few words as possible. */
	private static List<Fact> facts(Settings s, State state) {
		List<Fact> facts = new ArrayList<>();
		long playing = state.players.stream().filter(p -> !s.spectators.contains(p.id())).count();
		facts.add(new Fact("player_head", playing + (playing == 1 ? " player" : " players")));
		facts.add(new Fact("filled_map", s.goal.arena != null ? s.goal.arena.label : s.map.label));
		if (s.teamCount() > 0) facts.add(new Fact("white_banner", s.teamCount() + " teams"));
		if (s.usesItems()) facts.add(new Fact("chest", switch (s.gatherMode) {
			case TIMER -> Settings.duration(s.gatherSeconds) + " to gather items";
			case ITEM_LIMIT -> s.itemSlots + (s.itemSlots == 1 ? " item each" : " items each");
			case LOADOUT -> "Loadouts";
			case KIT -> "Everyone's own kit";
			case RANDOM -> "Random items";
			case NOTHING -> "Starter gear";
		}));
		if (!s.goal.together() && s.matchMode != Settings.MatchMode.SINGLE) facts.add(new Fact("nether_star", switch (s.matchMode) {
			case ROUNDS -> s.matchTarget + " rounds";
			case KNOCKOUT -> "Tournament";
			default -> "First to " + (s.winBy == Settings.WinBy.SURVIVAL ? Settings.duration(s.matchTarget * 10) : s.matchTarget);
		}));
		int odd = s.twists.size() + s.randomTwists;
		if (odd > 0) facts.add(new Fact("blaze_powder", s.twists.size() == 1 && odd == 1 ? s.twists.iterator().next().label : odd + (odd == 1 ? " twist" : " twists")));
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
		facts = facts(settings, state);
		int x = getX(), y = getY();
		float tall = high.to(tall(facts.size()));
		Draw.round(g, x, y, width, height, Look.ROUND, Look.CARD);
		Scenery.show(g, settings, x, y, width, tall + 14);
		Draw.down(g, x, y + tall - 46, width, 60.5f, Look.CARD & 0xFFFFFF, Look.CARD);
		Draw.cut(g, x, y, width, tall, Look.ROUND, Look.WINDOW, Draw.TOP);
		Draw.ring(g, x, y, width, height, Look.ROUND, Look.mix(0xFF333539, Look.EDGE_OVER, over));

		Type big = Type.HEAD.width(name) <= width - 22 ? Type.HEAD : Type.TITLE;
		big.at(g, big.cut(name, width - 22), x + 11, y + tall + 6, Look.TEXT);
		float at = y + tall + 18.5f;
		at += 7;
		for (Fact fact : facts) {
			if (at + 6 > end) break;
			Type.icon(g, fact.icon, x + 17, at, Look.BAD);
			Type.BODY.left(g, fact.text, x + 30, at, width - 38, fact.careful ? Look.BAD : 0xFFDADCDE);
			at += 17;
		}
		botsAt = 0;
		if (!live && at + 8 <= end) {
			// The bots have buttons next to them, so nobody has to look for how to play alone.
			botsAt = Math.round(at) - 5;
			Type.icon(g, "armor_stand", x + 17, at + 4, 0);
			Type.BODY.left(g, bots(settings, state), x + 30, at + 4, width - 84, settings.bots == 0 ? Look.QUIET : 0xFFDADCDE);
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
			if (settings.spectators.contains(p.id())) Draw.rect(g, x + i * 19, y, 16, 16, 0xA01F2023);
		}
		if (shown < n) Type.STRONG.left(g, "+" + (n - shown), x + shown * 19 + 2, y + 8, 30, Look.QUIET);
	}

	/** Places without a picture of their own get those of all maps, one after another. */
	static boolean any(ArenaMap map) {
		return map == ArenaMap.RANDOM || map == ArenaMap.VOTE || map == ArenaMap.MY_WORLD;
	}
}
