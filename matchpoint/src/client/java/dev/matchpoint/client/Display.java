package dev.matchpoint.client;

import dev.matchpoint.Mark;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Phase;
import dev.matchpoint.client.mixin.BossAccess;
import dev.matchpoint.client.mixin.HudAccess;
import dev.matchpoint.client.mixin.TabAccess;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.BlankFormat;
import net.minecraft.resources.Identifier;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.ReadOnlyScoreInfo;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;

/**
 * What the mod shows during a game, in the same letters and colors as its menu. It takes the score, the bar, the titles
 * and the other lines that the game would show by itself, and draws them its own way. So friends without the mod see
 * all of the same, and everything that isn't the mod's still looks like the game.
 */
final class Display {
	private static final String BOARD = "matchpoint", PLAIN = "bedwars";
	/** Someone is moving things around, on a screen of its own. */
	static boolean moving;
	/** The words are read this often, in seconds. In between, things only move. */
	private static final double READS = 0.09;

	static final ScoreView SCORE = new ScoreView();
	static final BarView BARS = new BarView();
	static final TitleView TITLE = new TitleView();
	static final LineView LINE = new LineView();
	static final FeedView FEED = new FeedView();
	static final TabView TAB = new TabView();
	static final Cinema CINEMA = new Cinema();

	/** Something went wrong in here, so the game draws everything itself until it's started again. */
	private static boolean broken;

	private Display() {
	}

	/** One thing on the screen, and whether it has anything to show in the mod's way right now. */
	private interface View {
		boolean draw(GuiGraphicsExtractor g);
	}

	static void register() {
		HudElementRegistry.addFirst(id("curtain"), g -> Stage.safely(() -> Curtain.draw(g)));
		HudElementRegistry.attachElementBefore(VanillaHudElements.BOSS_BAR, id("cinema"), g -> only(g, Display::cinema));
		replace(VanillaHudElements.BOSS_BAR, Display::bars);
		replace(VanillaHudElements.SCOREBOARD, Display::score);
		HudElementRegistry.attachElementAfter(VanillaHudElements.SCOREBOARD, id("feed"), g -> only(g, Display::feed));
		replace(VanillaHudElements.OVERLAY_MESSAGE, Display::line);
		HudElementRegistry.attachElementBefore(VanillaHudElements.OVERLAY_MESSAGE, id("watching"), g -> only(g, WatchBar::draw));
		replace(VanillaHudElements.TITLE_AND_SUBTITLE, Display::title);
		replace(VanillaHudElements.PLAYER_LIST, Display::tab);
		for (Identifier what : new Identifier[] {VanillaHudElements.HOTBAR, VanillaHudElements.ARMOR_BAR, VanillaHudElements.HEALTH_BAR, VanillaHudElements.FOOD_BAR, VanillaHudElements.INFO_BAR, VanillaHudElements.EXPERIENCE_LEVEL}) rises(what);
		HudElementRegistry.addLast(id("leaving"), Stage::overGame);
		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> overlay || !told(message));
	}

	private static Identifier id(String name) {
		return Identifier.fromNamespaceAndPath("matchpoint", name);
	}

	private static void replace(Identifier what, View view) {
		HudElementRegistry.replaceElement(what, theirs -> new HudElement() {
			@Override
			public void update(DeltaTracker delta) {
				theirs.update(delta);
			}

			@Override
			public void extractRenderState(GuiGraphicsExtractor g) {
				if (!only(g, view)) theirs.extractRenderState(g);
			}
		});
	}

	/** What belongs to the bottom comes up from there once a flight is over. */
	private static void rises(Identifier what) {
		HudElementRegistry.replaceElement(what, theirs -> new HudElement() {
			@Override
			public void update(DeltaTracker delta) {
				theirs.update(delta);
			}

			@Override
			public void extractRenderState(GuiGraphicsExtractor g) {
				float below = Opening.below() * 52;
				if (below < 0.05f) {
					theirs.extractRenderState(g);
					return;
				}
				g.pose().pushMatrix();
				g.pose().translate(0, below);
				theirs.extractRenderState(g);
				g.pose().popMatrix();
			}
		});
	}

	static boolean on() {
		return !broken && Taste.get().display;
	}

	/** Draws it, unless someone likes the game's own look better. A mistake in here must never end anyone's game. */
	private static boolean only(GuiGraphicsExtractor g, View view) {
		if (!on()) return false;
		try {
			return view.draw(g);
		} catch (RuntimeException e) {
			broken = true;
			Draw.alpha = 1;
			Matchpoint.LOGGER.error("The display stopped, so the game shows everything itself", e);
			return false;
		}
	}

	/** For the tests, which want to know. */
	static boolean broken() {
		return broken;
	}

	static void forget() {
		Curtain.forget();
		Opening.forget();
		SCORE.forget();
		BARS.forget();
		TITLE.forget();
		LINE.forget();
		FEED.forget();
		CINEMA.forget();
		seen = null;
		seenUnder = null;
		seenTime = 0;
	}

	private static Minecraft client() {
		return Minecraft.getInstance();
	}

	// The score

	private static double scoreRead = -1;

	private static boolean score(GuiGraphicsExtractor g) {
		if (client().level == null) return false;
		Scoreboard all = client().level.getScoreboard();
		Objective shown = all.getDisplayObjective(DisplaySlot.SIDEBAR);
		if (moving) return true;
		if (shown != null && !shown.getName().equals(BOARD) && !shown.getName().equals(PLAIN)) {
			SCORE.forget();
			return false;
		}
		if (Motion.now() - scoreRead > READS || Motion.now() < scoreRead) {
			scoreRead = Motion.now();
			SCORE.show(shown == null ? null : shown.getDisplayName(), shown == null ? List.of() : lines(all, shown));
		}
		if (SCORE.visible()) Overlay.own(g, (wide, high) -> SCORE.draw(g, wide, high));
		return true;
	}

	private static List<ScoreView.Line> lines(Scoreboard all, Objective shown) {
		String you = client().player == null ? "" : client().player.getPlainTextName();
		return all.listPlayerScores(shown).stream().filter(e -> !e.isHidden()).sorted(Comparator.comparingInt(PlayerScoreEntry::value).reversed().thenComparing(PlayerScoreEntry::owner)).limit(15).map(e -> {
			PlayerInfo info = e.owner().startsWith("~") || client().getConnection() == null ? null : client().getConnection().getPlayerInfo(e.owner());
			return new ScoreView.Line(e.owner(), e.ownerName(), e.formatValue(BlankFormat.INSTANCE), info == null ? null : info.getProfile().id().toString(), e.owner().equals(you));
		}).toList();
	}

	// The bars at the top

	private static boolean bars(GuiGraphicsExtractor g) {
		var bars = ((BossAccess) client().gui.hud.getBossOverlay()).matchpoint$bars().values();
		if (moving) return true;
		boolean ours = false;
		for (LerpingBossEvent bar : bars) ours |= Mark.of(bar.getName()) != null;
		if (!ours && !(bars.isEmpty() && BARS.visible())) {
			BARS.forget();
			return false;
		}
		List<BarView.Bar> shown = new ArrayList<>();
		for (LerpingBossEvent bar : bars) {
			Component name = bar.getName(), side = Mark.part(name, Mark.SIDE, false);
			boolean red = bar.getColor() == BossEvent.BossBarColor.RED;
			shown.add(new BarView.Bar(bar.getId(), Mark.part(name, Mark.SIDE, true), side.getString(), bar.getProgress(), tone(bar.getColor()), red && side.getString().matches("0:0[0-9]|0:10")));
		}
		BARS.show(shown);
		Overlay.smaller(g, (wide, high) -> BARS.draw(g, wide, high));
		return true;
	}

	private static int tone(BossEvent.BossBarColor color) {
		return switch (color) {
			case PINK -> 0xFFD07FD6;
			case BLUE -> 0xFF55A5DF;
			// A fight is always red for the game. Here it has the color of what's being played.
			case RED -> MatchpointClient.state.phase == Phase.FIGHT ? Look.accent() : Look.BAD;
			case GREEN -> Look.GOOD;
			case YELLOW -> Look.GOLD;
			case PURPLE -> 0xFFB48CFF;
			default -> 0xFFE2E4E6;
		};
	}

	// Big words

	private static Component seen, seenUnder;
	private static int seenTime;

	private static boolean title(GuiGraphicsExtractor g) {
		HudAccess hud = (HudAccess) client().gui.hud;
		Component title = hud.matchpoint$title(), under = hud.matchpoint$subtitle();
		int time = hud.matchpoint$titleTime(), all = hud.matchpoint$titleIn() + hud.matchpoint$titleStay() + hud.matchpoint$titleOut();
		if (title != null && time > 0 && Mark.of(title) == null && (under == null || Mark.of(under) == null)) {
			// Someone else's words.
			TITLE.forget();
			return false;
		}
		if (title == null || time <= 0) {
			if (seen != null) TITLE.gone();
			seen = null;
		} else if (title != seen || time > seenTime) {
			Component small = under == null ? Component.empty() : under;
			if (Mark.PLACE.equals(Mark.of(title)) && flying()) {
				CINEMA.place(title, small);
				TITLE.forget();
			} else TITLE.show(title, small, all / 20.0);
			seen = title;
			seenUnder = under;
		} else if (under != seenUnder) {
			seenUnder = under;
			if (under != null) TITLE.under(under);
		}
		seenTime = time;
		if (TITLE.visible()) Overlay.scaled(g, (wide, high) -> TITLE.draw(g, wide, high, SCORE.visible() ? SCORE.wide() : 0));
		return true;
	}

	// The line above the hotbar

	private static boolean line(GuiGraphicsExtractor g) {
		HudAccess hud = (HudAccess) client().gui.hud;
		Component text = hud.matchpoint$lineTime() > 0 ? hud.matchpoint$line() : null;
		if (text != null && !text.getString().isEmpty() && Mark.of(text) == null) {
			LINE.forget();
			return false;
		}
		LINE.show(text);
		if (LINE.visible()) Overlay.scaled(g, (wide, high) -> {
			// Right where the game has it, above the hearts.
			float size = client().getWindow().getGuiScale() / (float) Type.scale;
			LINE.draw(g, wide / 2, high - 68 * size, wide - 20);
		});
		return true;
	}

	// Who knocked out whom

	/** Takes a line of chat that's about a kill. */
	private static boolean told(Component message) {
		if (!on() || client().player == null) return false;
		String said = Mark.of(message);
		return said != null && FEED.add(said, client().player.getStringUUID());
	}

	private static boolean feed(GuiGraphicsExtractor g) {
		if (!FEED.visible()) return true;
		// The game shows effects up there as well.
		boolean effects = client().player != null && client().player.getActiveEffects().stream().anyMatch(e -> e.showIcon());
		Overlay.scaled(g, (wide, high) -> FEED.draw(g, wide, high, effects ? 8 + 27 * client().getWindow().getGuiScale() / (float) Type.scale : 8, SCORE.visible() && SCORE.aside() ? SCORE.top() - 6 : high * 0.6f, BARS));
		return true;
	}

	// Everyone who's here

	private static double tabRead = -1;

	private static boolean tab(GuiGraphicsExtractor g) {
		if (client().level == null || client().getConnection() == null || !playing()) return false;
		Objective hearts = client().level.getScoreboard().getDisplayObjective(DisplaySlot.LIST);
		TabAccess tab = (TabAccess) client().gui.hud.getTabList();
		boolean held = client().options.keyPlayerList.isDown() && (hearts != null || client().getConnection().getListedOnlinePlayers().size() > 1 || !client().isLocalServer());
		if (!held) TAB.close();
		else if (Motion.now() - tabRead > READS || Motion.now() < tabRead) {
			tabRead = Motion.now();
			TAB.show(tab.matchpoint$players().stream().map(p -> person(p, hearts)).toList(), tab.matchpoint$header(), tab.matchpoint$footer());
		}
		if (TAB.visible()) Overlay.scaled(g, (wide, high) -> TAB.draw(g, wide, high));
		return true;
	}

	private static TabView.Person person(PlayerInfo p, Objective hearts) {
		ReadOnlyScoreInfo score = hearts == null ? null : client().level.getScoreboard().getPlayerScoreInfo(ScoreHolder.fromGameProfile(p.getProfile()), hearts);
		return new TabView.Person(p.getProfile().id().toString(), client().gui.hud.getTabList().getNameForDisplay(p), score == null ? -1 : score.value(), p.getLatency(), p.getGameMode() == GameType.SPECTATOR,
			client().player != null && p.getProfile().id().equals(client().player.getUUID()));
	}

	private static boolean playing() {
		return MatchpointClient.state.phase != Phase.IDLE;
	}

	// While a camera flies

	/** Whether everyone looks through a camera instead of anyone's eyes. */
	private static boolean flying() {
		return client().player != null && client().getCameraEntity() != null && !(client().getCameraEntity() instanceof Player) && playing() && ReplayHud.info == null;
	}

	private static boolean cinema(GuiGraphicsExtractor g) {
		CINEMA.show(flying(), MatchpointClient.state.phase);
		if (CINEMA.visible()) Overlay.scaled(g, (wide, high) -> CINEMA.draw(g, wide, high));
		return true;
	}
}
