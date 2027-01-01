package dev.matchpoint;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * A look around on any map, without a game. It stands on a place of its own next to the ones for the games, the way it
 * would be in the next round. The owner goes there, and whoever they bring along.
 */
final class Visit extends Lobby.Fun {
	/** For how long nobody has to be there before it's cleared away. */
	private static final int LEFT = 100;

	/** A place to go to: what it's called, and what a game there needs. */
	record Stop(String key, String label, String icon, java.util.function.Consumer<Settings> with) {
	}

	private final Set<UUID> in = new HashSet<>();
	/** Everyone who goes there as soon as it's done. */
	private final Set<UUID> coming = new HashSet<>();
	/** Where they are or go, and the map itself once it's going up. */
	private Stop stop;
	private MapBuilder builder;
	private boolean built;
	/** What stood there before still has to be cleared away. */
	private boolean dirty;
	private int spot, empty;
	final Details details;

	Visit(Lobby lobby) {
		super(lobby);
		details = new Details(lobby);
	}

	/** Every map there is, from the ones for fights to the ones that belong to one game. */
	static List<Stop> stops(Game game) {
		List<Stop> all = new ArrayList<>(maps());
		all.addAll(own(game));
		all.addAll(beds());
		all.addAll(arenas());
		all.add(details());
		return all;
	}

	/** Small things for the maps, each on a plot with a number. */
	static Stop details() {
		return new Stop(Details.KEY, ArenaMap.DETAILS.label, Icons.map(ArenaMap.DETAILS), s -> {
		});
	}

	static List<Stop> maps() {
		return ArenaMap.BUILT.stream().map(m -> new Stop(m.name(), m.label, Icons.map(m), s -> s.place(Place.of(m)))).toList();
	}

	static List<Stop> own(Game game) {
		return game.ownMaps.all().stream().map(m -> new Stop("OWN_" + m.name, m.name, "filled_map", s -> s.place(Place.of(m)))).toList();
	}

	static List<Stop> beds() {
		return java.util.Arrays.stream(BedPlan.Theme.values()).filter(t -> t != BedPlan.Theme.RANDOM && t != BedPlan.Theme.OWN).map(t -> new Stop("BED_" + t.name(), t.label, Icons.value(t), s -> {
			s.goal = Settings.Goal.BEDWARS;
			s.bedTheme = t;
		})).toList();
	}

	/** One game for every place that only belongs to games. */
	static List<Stop> arenas() {
		List<Stop> all = new ArrayList<>();
		Set<ArenaMap> had = new HashSet<>(List.of(ArenaMap.BED_ISLANDS));
		for (Settings.Goal goal : Settings.Goal.values()) if (goal.arena != null && had.add(goal.arena)) all.add(new Stop("GAME_" + goal.name(), goal.label, Icons.value(goal), s -> {
			s.goal = goal;
			s.skyTheme = SkyTheme.ISLANDS;
		}));
		return all;
	}

	@Override
	boolean has(UUID id) {
		return in.contains(id);
	}

	/** Whether what's there has to stay, also when everything else is cleared away. */
	boolean stays(BlockPos at) {
		return stop != null && !dirty && lobby.onVisit(at);
	}

	/** Somebody's there or on their way. */
	boolean wants() {
		return stop != null;
	}

	/** Off to one of them. Gives back what's wrong, or null. */
	String go(ServerPlayer p, String key) {
		Stop to = stops(game).stream().filter(s -> s.key().equals(key)).findFirst().orElse(null);
		if (to == null) return "There's no such map any more";
		if (stop != null && stop.key().equals(key)) {
			if (built) arrive(p, 0);
			else coming.add(p.getUUID());
			return null;
		}
		coming.addAll(in);
		coming.add(p.getUUID());
		next(to);
		return null;
	}

	/** Whoever is there already watches from above while the next one goes up. */
	private void hover(ServerPlayer p) {
		Vec3 to = Vec3.atBottomCenterOf(lobby.visiting().atY(lobby.middle.getY() + 32)).add(0, 0, 58);
		if (p.position().distanceToSqr(to) > 900) {
			lobby.put(p, to, to.add(0, 0, -1));
			p.setXRot(30);
		}
		if (!p.getAbilities().flying) flies(p, true);
	}

	/** Where they are, once it stands there, or null. */
	String at() {
		return built && stop != null ? stop.key() : null;
	}

	/** Takes down what stands there, and puts this one there instead, or nothing. */
	private void next(Stop to) {
		dirty |= builder != null;
		builder = null;
		built = false;
		spot = empty = 0;
		details.close();
		stop = to;
	}

	@Override
	void open() {
		close();
	}

	@Override
	void close() {
		in.clear();
		coming.clear();
		next(null);
	}

	@Override
	void tick(int now) {
		if (dirty && !game.journal().tidying()) {
			lobby.tidy(at -> !lobby.onVisit(at));
			dirty = false;
			return;
		}
		if (dirty || stop == null) return;
		if (!built) {
			for (UUID id : List.copyOf(coming)) {
				ServerPlayer p = game.server.getPlayerList().getPlayer(id);
				if (p == null) coming.remove(id);
				else if (now % 5 == 0) game.steady(p, Hud.Line.LOADING, Component.literal("Building " + stop.label() + (builder == null ? "" : "  " + Math.round(builder.progress() * 100) + "%")).withStyle(ChatFormatting.WHITE));
			}
			if (builder == null) {
				if (game.journal().tidying() || !lobby.ready(lobby.visiting())) return;
				builder = stop.key().equals(Details.KEY) ? new MapBuilder(game.arenaLevel(), lobby.visiting(), ArenaMap.DETAILS, DetailMap.RADIUS, 8, 1) : game.mapFor(settings(game, stop), lobby.visiting());
				if (builder == null) {
					close();
					return;
				}
				lobby.stands(builder.center, builder.lowest);
			}
			built = game.bots.people().size() == 1 ? builder.tick() : builder.quietly();
			if (!built) return;
			if (stop.key().equals(Details.KEY)) details.open(builder.center);
			for (UUID id : List.copyOf(coming)) {
				ServerPlayer p = game.server.getPlayerList().getPlayer(id);
				if (p != null) arrive(p, 0);
			}
			coming.clear();
		}
		empty = in.isEmpty() ? empty + 1 : 0;
		if (empty > LEFT) next(null);
	}

	/** As big as it is for eight, unless the next game has enough players. */
	private static Settings settings(Game game, Stop stop) {
		Settings s = game.menus.startSettings();
		s.goal = Settings.Goal.MOST_KILLS;
		s.gatherMode = Settings.GatherMode.NOTHING;
		stop.with().accept(s);
		if (game.expected(s) < 4) {
			s.bots = 7;
			s.botsMakeRoom = true;
		}
		return s;
	}

	/** That one is probably next, so it's drawn already. */
	static void draws(Game game, String key) {
		if (!key.equals(Details.KEY)) stops(game).stream().filter(s -> s.key().equals(key)).findFirst().ifPresent(s -> game.draws(settings(game, s)));
	}

	/** At one of the places where a game would begin. */
	private void arrive(ServerPlayer p, int at) {
		if (!in.contains(p.getUUID())) {
			lobby.stop(p);
			join(p);
		}
		if (p.getAbilities().flying) {
			p.getAbilities().flying = false;
			p.onUpdateAbilities();
		}
		List<Vec3> starts = builder.starts();
		spot = Math.floorMod(at, starts.size());
		// There every row faces the same way.
		lobby.put(p, starts.get(spot), details.open() ? starts.get(spot).add(0, 0, -10) : Vec3.atBottomCenterOf(builder.center));
		game.hud.gone(p, Hud.Line.LOADING);
		Game.soundFor(p, SoundEvents.PLAYER_TELEPORT, 1.2f);
	}

	private void join(ServerPlayer p) {
		in.add(p.getUUID());
		p.getInventory().clearContent();
		p.getInventory().setItem(0, Goals.mark(Play.tool(Items.NETHER_STAR, "Menu", ChatFormatting.WHITE), "menu"));
		Play.put(p, 1, Goals.mark(Play.tool(Items.COMPASS, "Next start", ChatFormatting.WHITE), "nextstart"));
		if (game.mayControl(p)) Play.put(p, 2, Goals.mark(Play.tool(Items.FILLED_MAP, "Next map", ChatFormatting.WHITE), "nextmap"));
		Play.put(p, 8, Lobby.door());
		p.inventoryMenu.broadcastChanges();
		flies(p, false);
	}

	/** They may fly there, and do already when there's nothing under them. */
	private static void flies(ServerPlayer p, boolean now) {
		p.getAbilities().mayfly = true;
		if (now) p.getAbilities().flying = true;
		p.onUpdateAbilities();
	}

	@Override
	void tick(ServerPlayer p, int now) {
		if (Bots.is(p)) return;
		if (!has(p.getUUID())) {
			// The owner brought them here.
			if (built && lobby.onVisit(p.blockPosition())) join(p);
			return;
		}
		if (!built) {
			hover(p);
			return;
		}
		if (p.getY() < builder.lowest || !lobby.onVisit(p.blockPosition())) arrive(p, spot);
		else if (now % 10 == 0 && !p.getAbilities().mayfly) flies(p, false);
	}

	@Override
	boolean uses(ServerPlayer p, ItemStack held) {
		if (Goals.marked(held, "nextstart")) {
			if (built) arrive(p, spot + 1);
			return true;
		}
		if (!Goals.marked(held, "nextmap")) return false;
		List<Stop> all = stops(game);
		if (stop == null || !built || !game.mayControl(p)) return true;
		int i = 0;
		while (i < all.size() - 1 && !all.get(i).key().equals(stop.key())) i++;
		go(p, all.get((i + 1) % all.size()).key());
		return true;
	}

	@Override
	void leave(ServerPlayer p) {
		coming.remove(p.getUUID());
		if (!in.remove(p.getUUID())) return;
		game.hud.gone(p, Hud.Line.LOADING);
		if (!game.owner().isFlying(p)) {
			p.getAbilities().mayfly = p.getAbilities().flying = false;
			p.onUpdateAbilities();
		}
		lobby.carry(p);
		if (!lobby.isIsland(p.blockPosition())) lobby.put(p, lobby.spot(0), Vec3.atBottomCenterOf(lobby.middle));
	}
}
