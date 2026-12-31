package dev.matchpoint;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Everything there is, one thing after the other: each corner of the lobby, each game, each map, each twist, and
 * whatever else a round can have. The owner has an item called Next all that time, and it leads on from anywhere.
 */
final class Walkthrough {
	/** What the item is marked as. */
	static final String NEXT = "nexttest";
	/** For how long it waits for something to begin, in ticks. */
	private static final int PATIENCE = 1800;

	enum Part {
		LOBBY("Lobby", "oak_sapling"), GAMES("Games", "iron_sword"), MAPS("Maps", "map"), BEDS("Bed Wars maps", "red_bed"), TWISTS("Twists", "blaze_powder"), REST("Everything else", "chest");

		final String label, icon;

		Part(String label, String icon) {
			this.label = label;
			this.icon = icon;
		}
	}

	/** One thing to look at: a round with these settings, or a place to go to. Without any of that it's a replay of the last round. */
	record Step(Part part, String label, Consumer<Settings> round, String visit, String spot) {
		static Step round(Part part, String label, Consumer<Settings> with) {
			return new Step(part, label, with, null, null);
		}
	}

	private final Game game;
	private List<Step> steps = List.of();
	private UUID who;
	private int at, since;
	/** On the way there. */
	private boolean moving;

	Walkthrough(Game game) {
		this.game = game;
	}

	boolean on() {
		return who != null;
	}

	boolean leads(UUID id) {
		return id.equals(who);
	}

	/** What they look at now, and how far that is. */
	String now() {
		return on() ? steps.get(at).label + "   " + (at + 1) + " of " + steps.size() : "";
	}

	int at() {
		return at;
	}

	/** For the tests: whether it's still on the way there, and what there should be then. */
	boolean moving() {
		return moving;
	}

	String wants() {
		if (!on()) return "";
		Step step = steps.get(at);
		if (step.round == null) return step.visit != null ? "visit " + step.visit : step.spot != null ? "spot " + step.spot : "replay last";
		Settings s = settings(step);
		return "round " + s.goal + " " + (s.goal.arena == null ? s.map : s.goal.arena);
	}

	/** Every single thing, in order. */
	List<Step> steps() {
		List<Step> all = new ArrayList<>();
		for (Spot spot : Spot.all()) if (!spot.key().equals("treenext")) all.add(new Step(Part.LOBBY, spot.label(), null, null, spot.key()));
		// Every game that has no place of its own is on another map.
		int map = 0;
		for (Settings.Goal goal : Settings.Goal.values()) {
			if (goal == Settings.Goal.RANDOM) continue;
			ArenaMap on = goal.arena == null ? ArenaMap.BUILT.get(map++ % ArenaMap.BUILT.size()) : null;
			all.add(Step.round(Part.GAMES, goal.label, s -> {
				s.goal = goal;
				if (on != null) s.place(Place.of(on));
			}));
		}
		for (Visit.Stop stop : Visit.maps()) all.add(new Step(Part.MAPS, stop.label(), null, stop.key(), null));
		for (Visit.Stop stop : Visit.own(game)) all.add(new Step(Part.MAPS, stop.label(), null, stop.key(), null));
		for (Visit.Stop stop : Visit.beds()) all.add(new Step(Part.BEDS, stop.label(), null, stop.key(), null));
		for (Twist twist : Twist.values()) all.add(Step.round(Part.TWISTS, twist.label, s -> s.twists.add(twist)));
		rest(all);
		return all;
	}

	/** Whatever else a round can have. */
	private void rest(List<Step> all) {
		all.add(Step.round(Part.REST, "Two teams", s -> s.teams = 2));
		all.add(Step.round(Part.REST, "Map vote", s -> s.map = ArenaMap.VOTE));
		all.add(Step.round(Part.REST, "Your own world", s -> s.map = ArenaMap.MY_WORLD));
		all.add(Step.round(Part.REST, "Gathering", s -> {
			s.map = ArenaMap.MY_WORLD;
			s.gatherMode = Settings.GatherMode.TIMER;
			s.gatherSeconds = 60;
		}));
		all.add(Step.round(Part.REST, "Random loot", s -> s.gatherMode = Settings.GatherMode.RANDOM));
		if (!game.menus.startSettings().loadouts.isEmpty()) all.add(Step.round(Part.REST, "Loadouts", s -> s.gatherMode = Settings.GatherMode.LOADOUT));
		all.add(Step.round(Part.REST, "Heroes", s -> s.heroes = Settings.Heroes.CHOOSE));
		all.add(Step.round(Part.REST, "Cards", s -> {
			s.goal = Settings.Goal.LAST_STANDING;
			s.matchMode = Settings.MatchMode.FIRST_TO;
			s.matchTarget = 2;
			s.cards = Settings.Cards.EVERYONE;
			s.lives = 1;
		}));
		all.add(Step.round(Part.REST, "Tournament", s -> {
			s.goal = Settings.Goal.LAST_STANDING;
			s.matchMode = Settings.MatchMode.KNOCKOUT;
			s.lives = 1;
		}));
		all.add(Step.round(Part.REST, "Random events", s -> {
			s.chaos = Settings.Chaos.RANDOM;
			s.chaosSeconds = 15;
		}));
		all.add(Step.round(Part.REST, "Supply drops", s -> s.supplyMinutes = 1));
		all.add(Step.round(Part.REST, "1.8.9 fighting", s -> s.combat = Settings.Pvp.OLD));
		all.add(Step.round(Part.REST, "Bed Wars 4v4", s -> {
			s.goal = Settings.Goal.BEDWARS;
			s.bedLineup = Settings.BedLineup.Q2;
		}));
		all.add(new Step(Part.REST, "Replay", null, null, null));
	}

	/** What a round of it is like: like a fresh one, with enough bots, and nobody is out for good. */
	private Settings settings(Step step) {
		Settings s = Mode.fresh(game.menus.startSettings());
		s.goal = Settings.Goal.MOST_KILLS;
		s.place(Place.of(ArenaMap.COLOSSEUM));
		s.gatherMode = Settings.GatherMode.NOTHING;
		s.starterGear = Settings.StarterGear.IRON;
		s.lives = 5;
		s.respawnSeconds = 1;
		s.fightMinutes = 5;
		s.spectators.clear();
		step.round.accept(s);
		s.bots = s.goal == Settings.Goal.BEDWARS || s.goal == Settings.Goal.SKYWARS ? 7 : Math.max(5, Mode.of(s.goal).least() - 1);
		s.preset = "";
		return s.clamp();
	}

	/** The settings of the round that comes next, so its map can go up already. Null when it's something else. */
	Settings ahead() {
		if (!on()) return null;
		Step next = moving ? steps.get(at) : at + 1 < steps.size() ? steps.get(at + 1) : null;
		return next == null || next.round == null ? null : settings(next);
	}

	// Going on

	/** From the first thing of a part, or from the very first one. */
	String start(ServerPlayer p, String part) {
		steps = steps();
		int from = 0;
		while (!part.equals("ALL") && from < steps.size() - 1 && !steps.get(from).part.name().equals(part)) from++;
		who = p.getUUID();
		go(p, from);
		return null;
	}

	/** On to the next one. After the last one it's over. */
	String next(ServerPlayer p) {
		if (!leads(p.getUUID())) return start(p, "ALL");
		if (at + 1 >= steps.size()) {
			stop();
			game.flash(p, Component.literal("That was everything").withStyle(ChatFormatting.GREEN));
			return null;
		}
		go(p, at + 1);
		return null;
	}

	void go(ServerPlayer p, int to) {
		at = to;
		moving = true;
		since = game.server.getTickCount();
		game.flash(p, Component.literal(now()).withStyle(ChatFormatting.GREEN));
		Game.soundFor(p, net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 1);
		if (carries()) give(p);
		game.sendState(p);
	}

	/** Nothing of this ends up between someone's own things. */
	private boolean carries() {
		return game.phase() != Phase.IDLE && game.phase() != Phase.RESTORING;
	}

	void stop() {
		if (!on()) return;
		ServerPlayer p = game.server.getPlayerList().getPlayer(who);
		who = null;
		moving = false;
		steps = List.of();
		if (p == null) return;
		take(p);
		game.sendState(p);
	}

	void tick() {
		if (!on()) return;
		int now = game.server.getTickCount();
		ServerPlayer p = game.server.getPlayerList().getPlayer(who);
		if (p == null) return;
		// Every game hands out its own things, so this looks all the time.
		if (carries()) give(p);
		else if (now % 5 == 0) take(p);
		if (!moving) {
			// They closed the lobby.
			if (game.phase() == Phase.IDLE && !game.opens()) stop();
			else if (now % 20 == 3 && at + 1 < steps.size() && steps.get(at + 1).visit != null) Visit.draws(game, steps.get(at + 1).visit);
			return;
		}
		if (now - since > PATIENCE) {
			moving = false;
			game.flash(p, Component.literal(steps.get(at).label + " didn't start").withStyle(ChatFormatting.YELLOW));
			return;
		}
		if (!arrives(p, steps.get(at))) return;
		moving = false;
		game.sendState(p);
	}

	/** One step closer to it. Whatever is on ends, the lobby opens if there is none, and then it begins. */
	private boolean arrives(ServerPlayer p, Step step) {
		if (game.replays.playing()) game.replays.stop();
		if (game.phase() == Phase.RESTORING || game.opens()) return false;
		if (game.lobby == null) {
			if (game.phase() == Phase.IDLE || game.phase() == Phase.ENDED) {
				String problem = game.toggleLobby(p);
				if (problem == null || game.opens()) return false;
				game.flash(p, Component.literal(problem).withStyle(ChatFormatting.YELLOW));
				stop();
			} else game.control(p, "stop");
			return false;
		}
		// The lobby itself is being built.
		if (game.lobby.middle == null) return false;
		game.cut();
		if (game.phase() == Phase.ENDED && step.round == null) game.straightBack();
		if (game.phase() != Phase.LOBBY && game.phase() != Phase.ENDED) return false;
		if (step.round != null) game.start(p, settings(step), p);
		else if (step.visit != null) game.lobby.visit.go(p, step.visit);
		else if (step.spot != null) game.testing.go(p, step.spot);
		else {
			// The last match has to be over first, and that's written down in the next tick.
			if (game.replays.closes()) return false;
			String problem = game.replays.watchLast();
			if (problem != null) game.flash(p, Component.literal(problem).withStyle(ChatFormatting.YELLOW));
		}
		return true;
	}

	// The item

	static boolean is(ItemStack stack) {
		return stack.is(Play.item("lime_dye")) && Goals.marked(stack, NEXT);
	}

	/** One of them, in the last free place of the hotbar, or anywhere else when that's full. */
	private static void give(ServerPlayer p) {
		Inventory all = p.getInventory();
		int has = -1;
		for (int i = 0; i < all.getContainerSize(); i++) {
			if (!is(all.getItem(i))) continue;
			if (has < 0 && all.getItem(i).getCount() == 1) has = i;
			else all.setItem(i, ItemStack.EMPTY);
		}
		if (is(p.containerMenu.getCarried()) || has >= 0 && has < 9) return;
		int free = -1;
		for (int i : new int[] {7, 6, 5, 4, 3, 2, 1, 8}) if (free < 0 && all.getItem(i).isEmpty()) free = i;
		if (free < 0 && has >= 0) return;
		for (int i = 9; i < 36 && free < 0; i++) if (all.getItem(i).isEmpty()) free = i;
		if (free < 0) return;
		if (has >= 0) all.setItem(has, ItemStack.EMPTY);
		all.setItem(free, Goals.mark(Play.tool(Play.item("lime_dye"), "Next", ChatFormatting.GREEN), NEXT));
		p.inventoryMenu.broadcastChanges();
	}

	private static void take(ServerPlayer p) {
		Inventory all = p.getInventory();
		for (int i = 0; i < all.getContainerSize(); i++) if (is(all.getItem(i))) all.setItem(i, ItemStack.EMPTY);
		if (is(p.containerMenu.getCarried())) p.containerMenu.setCarried(ItemStack.EMPTY);
		p.inventoryMenu.broadcastChanges();
	}

	/** Which parts there are something of, for the menu. */
	static List<Part> parts() {
		return List.copyOf(EnumSet.allOf(Part.class));
	}
}
