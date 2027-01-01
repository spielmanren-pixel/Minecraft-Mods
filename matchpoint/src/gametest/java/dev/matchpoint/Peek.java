package dev.matchpoint;

import java.lang.reflect.Field;
import java.lang.reflect.ParameterizedType;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

/** Lets the tests look at things only the game itself knows. */
public final class Peek {
	private Peek() {
	}

	private static Contestant of(String name) {
		return Matchpoint.game().contestants.values().stream().filter(c -> c.name.equals(name)).findFirst().orElseThrow();
	}

	/** Every block any map asks for that the game doesn't have, with the reason. */
	public static java.util.Set<String> mapProblems() {
		java.util.Set<String> wrong = new java.util.TreeSet<>();
		for (ArenaMap map : ArenaMap.BUILT) for (int radius : new int[] {24, 40, 64}) {
			Sketch sketch = new Sketch(radius, 4, MapBuilder.startRadius(map, radius), radius * 31L + map.ordinal());
			Maps.draw(map.name(), sketch);
			for (String words : new java.util.HashSet<>(sketch.finish().values())) {
				String problem = MapBuilder.problem(words);
				if (problem != null) wrong.add(words + ": " + problem);
			}
		}
		return wrong;
	}

	/** Blocks on the Bed Wars islands that don't exist, for every look and number of teams. */
	public static java.util.Set<String> bedMapProblems() {
		java.util.Set<String> wrong = new java.util.TreeSet<>();
		for (BedPlan.Theme theme : BedPlan.BUILT) for (int teams : new int[] {2, 3, 5, 10}) {
			BedPlan plan = new BedPlan(teams, theme, teams == 3);
			Sketch sketch = new Sketch(plan.radius(), teams, plan.ring, 77L * teams + theme.ordinal());
			BedMaps.draw(sketch, plan);
			for (String words : new java.util.HashSet<>(sketch.finish().values())) {
				String problem = MapBuilder.problem(words);
				if (problem != null) wrong.add(words + ": " + problem);
			}
		}
		return wrong;
	}

	/** The same for the arenas of the party games, small and big. */
	/** Blocks that belong to no piece of a map's plan, and gaps nobody fits through. Maps without a plan have none. */
	public static java.util.Set<String> planProblems() {
		java.util.Set<String> wrong = new java.util.TreeSet<>();
		for (ArenaMap map : ArenaMap.BUILT) for (int[] c : new int[][] {{16, 2}, {24, 3}, {40, 4}, {40, 8}, {50, 9}, {64, 12}, {100, 16}}) {
			Sketch sketch = new Sketch(c[0], c[1], c[0] * 0.7, 7);
			Maps.draw(map.name(), sketch);
			if (!sketch.pieces.isEmpty()) for (String problem : Plan.wrong(sketch, c[0] < 32 ? c[0] - 2.5 : c[0] - 4)) wrong.add(map.label + " " + c[0] + ": " + problem);
		}
		return wrong;
	}

	public static java.util.Set<String> partyMapProblems() {
		java.util.Set<String> wrong = new java.util.TreeSet<>();
		for (ArenaMap map : ArenaMap.values()) if (map.special() && map != ArenaMap.BED_ISLANDS) for (int people : new int[] {1, 6, 16}) {
			Sketch sketch = new Sketch(12 + people, people, 9 + people * 0.5, 31L * people + map.ordinal());
			sketch.ownStarts = PartyMaps.starts(map.name(), people);
			PartyMaps.draw(map.name(), sketch, people == 6 ? 4 : 1);
			for (String words : new java.util.HashSet<>(sketch.finish().values())) {
				String problem = MapBuilder.problem(words);
				if (problem != null) wrong.add(words + ": " + problem);
			}
		}
		return wrong;
	}

	public static boolean isBot(ServerPlayer p) {
		return Bots.is(p);
	}

	/** How often a bot had its shield up, ate and waited for a better moment. */
	public static List<Integer> botManners(ServerPlayer p) {
		Brain b = Matchpoint.game().bots.brain(p.getUUID());
		return List.of(b.guards, b.bites, b.waited);
	}

	/** How good a bot is now, from 0 to 4. */
	public static int grade(ServerPlayer p) {
		return Matchpoint.game().bots.brain(p.getUUID()).grade;
	}

	/** Makes a bot this good, whatever the settings say. */
	public static void grade(ServerPlayer p, int grade) {
		Brain b = Matchpoint.game().bots.brain(p.getUUID());
		b.asked = Settings.BotSkill.values()[grade];
		b.good(grade);
	}

	/** Whether they're asked how good the bot in the pit should be. */
	public static boolean pitAsks(ServerPlayer p) {
		return Matchpoint.game().lobby.ring.asks(p.getUUID()) != null;
	}

	/** A place in one of the three houses: to the right from its door, how high, and how far in. */
	public static net.minecraft.core.BlockPos home(int i, int u, int h, int v) {
		int[] at = LobbyMap.HOMES[i];
		int way = at[2] == 0 ? 1 : -1;
		return Matchpoint.game().lobby.block(at[0] + u * way, h, at[1] - v * way);
	}

	/** Whether there's a way to walk from one place to the other. */
	public static boolean walks(net.minecraft.core.BlockPos from, net.minecraft.core.BlockPos to) {
		Walk walk = new Walk(Matchpoint.game().arenaLevel());
		walk.find(net.minecraft.world.phys.Vec3.atBottomCenterOf(from), net.minecraft.world.phys.Vec3.atBottomCenterOf(to), 0.8, 4000);
		return walk.whole();
	}

	/** The map somebody looks at now, or null. */
	public static String visiting() {
		return Matchpoint.game().lobby.visit.at();
	}

	/** How many names hang in front of the plots with the ideas, and how many plots there are. */
	public static int[] ideas() {
		return new int[] {Matchpoint.game().lobby.visit.details.count(), DetailMap.spots().size()};
	}

	/** The walk through everything: what it's at, whether that has begun, and how many there are. Empty when it's over. */
	public static String walk() {
		return Matchpoint.game().testing.walk.now();
	}

	public static boolean walks() {
		return Matchpoint.game().testing.walk.moving();
	}

	/** What a step of it should look like: the game and the map, the place to look at, or the spot in the lobby. */
	public static String walkWants() {
		return Matchpoint.game().testing.walk.wants();
	}

	/** What someone reads above their hotbar all the time. */
	public static String above(net.minecraft.server.level.ServerPlayer p) {
		return Matchpoint.game().hud.reads(p.getUUID());
	}

	public static boolean stopReplay() {
		boolean on = Matchpoint.game().replays.playing();
		Matchpoint.game().replays.stop();
		return on;
	}

	public static boolean isNext(net.minecraft.world.item.ItemStack stack) {
		return Walkthrough.is(stack);
	}

	/** How long this part of the game has been going on, in ticks. */
	public static int clock() {
		return Matchpoint.game().clock;
	}

	/** Whether every block of the island is there. */
	public static boolean whole() {
		return Matchpoint.game().lobby.mend.whole(Matchpoint.game().arenaLevel());
	}

	/** Whether every block of the lobby counts as a part of it, so clearing up after a game never takes one away. */
	public static boolean lobbyIsOne() {
		return Matchpoint.game().lobby.mend.within(Matchpoint.game().lobby::isIsland);
	}

	/** Everything about where the game is right now, for when a test waits for something that never comes. */
	public static String where() {
		Game g = Matchpoint.game();
		return g.phase() + ", lobby " + (g.lobby == null ? "none" : g.lobby.middle == null ? "on its way" : g.lobby.starting() ? "starting something" : "there") + ", between rounds " + g.isBetweenRounds() + ", paused " + g.isPaused() + ", replay " + g.replays.playing()
			+ ", remembers " + Matchpoint.JOURNAL.isActive() + ", putting back " + Matchpoint.JOURNAL.isRestoring() + " " + Matchpoint.JOURNAL.changedBlocks() + ", clearing " + Matchpoint.JOURNAL.tidying() + ", " + g.settings.goal + " on " + g.settings.map + ", tick " + g.clock;
	}

	/** How many blocks a map has at its very edge, further out than this from its middle. */
	public static int edge(net.minecraft.core.BlockPos middle, int from) {
		int n = 0;
		var level = Matchpoint.game().arenaLevel();
		var at = new net.minecraft.core.BlockPos.MutableBlockPos();
		for (int x = -127; x <= 127; x++) for (int z = -127; z <= 127; z++) {
			if (Math.max(Math.abs(x), Math.abs(z)) <= from) continue;
			for (int y = -4; y < 30; y++) if (!level.getBlockState(at.setWithOffset(middle, x, y, z)).isAir()) n++;
		}
		return n;
	}

	/** How many blocks of the island were put back because they were gone. */
	public static int mended() {
		return Matchpoint.game().lobby.mend.mended;
	}

	/** Whether this is where maps stand that somebody only looks at. */
	public static boolean onVisit(net.minecraft.core.BlockPos at) {
		return Matchpoint.game().lobby.onVisit(at);
	}

	/** How many blocks there are around the middle of that place now, counted in a grid. */
	public static int visitBlocks() {
		Game game = Matchpoint.game();
		net.minecraft.core.BlockPos at = game.lobby.visiting();
		int count = 0;
		for (int x = -60; x <= 60; x += 3) for (int z = -60; z <= 60; z += 3) for (int y = game.lobby.middle.getY() - 54; y < game.lobby.middle.getY() + 40; y += 3) if (!game.arenaLevel().getBlockState(at.offset(x, 0, z).atY(y)).isAir()) count++;
		return count;
	}

	/** Everything there is to know about how the bots are doing, for the log. */
	public static List<String> bots() {
		Game game = Matchpoint.game();
		List<String> all = new ArrayList<>();
		for (Brain b : game.bots.all()) {
			Contestant c = game.contestants.get(b.id);
			ServerPlayer p = game.server.getPlayerList().getPlayer(b.id);
			all.add(b.name + " (" + b.grade + "): " + (c == null ? "not in" : c.kills + " kills, " + c.deaths + " deaths, " + Math.round(c.dealt) + " dealt, " + Math.round(c.walked) + " blocks, " + c.beds + " beds, " + (c.lives > 0 ? "in" : "out at " + c.outAt) + (c.camp == null ? "" : ", " + c.camp))
				+ ", shield " + b.guards + ", ate " + b.bites + ", waited " + b.waited + ", stuck " + b.stucks + ", ways " + b.finds + (p == null ? ", gone" : ", at " + p.blockPosition().subtract(game.center).toShortString() + " with " + p.getMainHandItem()));
		}
		all.add("thinking " + Math.round(game.bots.thought / 1000.0 / Math.max(1, game.bots.ticks)) + " us a tick over " + game.bots.ticks + " ticks, clock " + game.clock + ", trouble " + game.bots.trouble);
		return all;
	}

	/** Where they got stuck since the last time, and where they wanted to go. */
	public static String snags() {
		Game game = Matchpoint.game();
		StringBuilder all = new StringBuilder();
		for (Brain b : game.bots.all()) {
			for (net.minecraft.core.BlockPos[] at : b.snags) {
				all.append(b.name, 0, 3).append(' ').append(at[0].subtract(game.center).toShortString().replace(" ", "")).append('>').append(at[1].subtract(game.center).toShortString().replace(" ", "")).append(' ').append(game.arenaLevel().getBlockState(at[0]).getBlock().getDescriptionId().replace("block.minecraft.", "")).append("; ");
			}
			b.snags.clear();
		}
		return all.toString();
	}

	public static List<String> botTrouble() {
		return Matchpoint.game().bots.trouble;
	}

	/** How far they all walked, and how often they hurt someone. */
	public static double[] botWork() {
		Game game = Matchpoint.game();
		double walked = 0, dealt = 0;
		for (Brain b : game.bots.all()) if (game.contestants.get(b.id) != null) {
			walked += game.contestants.get(b.id).walked;
			dealt += game.contestants.get(b.id).dealt;
		}
		return new double[] {walked, dealt};
	}

	private static BedWars beds() {
		return (BedWars) Matchpoint.game().play;
	}

	private static net.minecraft.server.level.ServerPlayer player(String name) {
		return Matchpoint.game().player(of(name));
	}

	public static int bedTeams() {
		return beds().teams.size();
	}

	public static int bedTeam(String name) {
		return of(name).team;
	}

	public static boolean hasBed(int team) {
		return beds().teams.get(team).bed;
	}

	public static net.minecraft.core.BlockPos bedAt(int team) {
		return beds().block(beds().teams.get(team), BedPlan.Spot.FOOT);
	}

	public static net.minecraft.core.BlockPos forgeAt(int team) {
		return beds().block(beds().teams.get(team), BedPlan.Spot.FORGE);
	}

	public static net.minecraft.core.BlockPos shopAt(int team) {
		return beds().block(beds().teams.get(team), BedPlan.Spot.SHOP);
	}

	/** Where everything of a team is, counted from the middle of the map. */
	public static String bedSpots(int team) {
		return java.util.stream.Stream.of(BedPlan.Spot.FORGE, BedPlan.Spot.SPAWN, BedPlan.Spot.SHOP, BedPlan.Spot.UPGRADES, BedPlan.Spot.CHEST).map(s -> {
			int[] at = beds().plan.at(team, s);
			return s + " " + at[0] + " " + at[1] + " " + at[2];
		}).collect(java.util.stream.Collectors.joining(", "));
	}

	/** How far away from their own bed the bot that's furthest is. */
	public static double farFromHome() {
		BedWars war = beds();
		return war.game.fighters().stream().filter(c -> war.game.player(c) != null && Bots.is(war.game.player(c))).mapToDouble(c -> war.game.player(c).position().distanceTo(war.spot(war.team(c), BedPlan.Spot.HEAD))).max().orElse(0);
	}

	public static int bedsOn(String map) {
		return BedOwn.beds(Matchpoint.game().ownMaps.find(map));
	}

	public static String chosenBedMap(ServerPlayer p) {
		return Matchpoint.game().menus.settingsOf(p).bedMap;
	}

	public static void chooseBeds(ServerPlayer p) {
		Matchpoint.game().menus.change(p, s -> s.goal = Settings.Goal.BEDWARS);
	}

	public static String mapMarks(ServerPlayer p) {
		String problem = Matchpoint.game().menus.map(p, "tools", "", "", 0);
		if (problem == null) Wand.marks().forEach(item -> Game.hand(p, item));
		return problem;
	}

	public static int generators(String coin) {
		return (int) beds().gens.stream().filter(g -> g.team == null && g.coin.name().equals(coin)).count();
	}

	/** Buys something the way a click does. @return why not, or null when it worked */
	public static String bedBuy(String name, String key) {
		return BedShop.buy(beds(), player(name), key);
	}

	/** Puts a block somewhere in Bed Wars, the way a player would. */
	public static boolean bedLay(net.minecraft.core.BlockPos pos) {
		return beds().lay(pos, net.minecraft.world.level.block.Blocks.OAK_PLANKS, false);
	}

	public static void bedSwap() {
		beds().rules.swap();
	}

	/** Which team an island's forge works for. */
	public static int bedForge(net.minecraft.core.BlockPos at) {
		return beds().gens.stream().filter(g -> g.team != null && g.at.distanceToSqr(net.minecraft.world.phys.Vec3.atBottomCenterOf(at)) < 4).findFirst().orElseThrow().team.index;
	}

	/** Whether the upgrades have this for sale. */
	public static boolean bedSells(String name, String key) {
		return BedShop.sells(beds(), Matchpoint.game().server.getPlayerList().getPlayerByName(name), key);
	}

	public static String bedUpgrade(String name, String key) {
		BedShop.open(beds(), player(name), false);
		String no = ((BedShop) player(name).containerMenu).upgrade(key);
		player(name).closeContainer();
		return no;
	}

	public static boolean isOut(String name) {
		return of(name).lives <= 0;
	}

	public static net.minecraft.server.level.ServerLevel arena() {
		return Matchpoint.game().arenaLevel();
	}

	public static int bedFinals(String name) {
		return beds().kits.get(of(name).id).finals;
	}

	public static void bedBlast(net.minecraft.world.phys.Vec3 at) {
		beds().blast(at, null, 4, 5, 2, 1);
	}

	/** Parts of the islands that are gone, though nobody can break them. */
	public static List<String> bedMapBroken() {
		List<String> gone = new ArrayList<>();
		var level = Matchpoint.game().arenaLevel();
		for (long at : beds().ours) {
			var pos = net.minecraft.core.BlockPos.of(at);
			if (level.getBlockState(pos).isAir() && beds().teams.stream().noneMatch(t -> pos.equals(beds().block(t, BedPlan.Spot.FOOT)) || pos.equals(beds().block(t, BedPlan.Spot.HEAD)))) gone.add(pos.toShortString());
		}
		return gone;
	}

	/** Jumps to just before something happens, counted in seconds from the start. */
	/** The biggest one there is. */
	public static void bedMega(net.minecraft.world.phys.Vec3 at) {
		beds().blast(at, null, 7, 1, 0, 0, BedWars.Blast.MEGA);
	}

	/** Everything on the last page of the shop. */
	public static List<String> bedExtras() {
		return java.util.Arrays.stream(BedExtras.Extra.values()).map(BedExtras.Extra::key).toList();
	}

	public static net.minecraft.world.item.ItemStack bedExtra(String key) {
		return java.util.Arrays.stream(BedExtras.Extra.values()).filter(e -> e.key().equals(key)).findFirst().orElseThrow().make().copyWithCount(1);
	}

	/** The next hit counts, however soon after the last one. */
	public static void bedOpen(ServerPlayer p) {
		Play.exposed(p);
	}

	/** They can throw the next thing right away. */
	public static void bedReady(ServerPlayer p) {
		beds().kit(p).lastThrow = -100;
	}

	public static net.minecraft.core.BlockPos enderAt(int team) {
		return beds().block(beds().teams.get(team), BedPlan.Spot.ENDER);
	}

	public static String bedStats(String name) {
		Stats.Bed b = Matchpoint.game().stats.named(name).bed;
		return b.rounds + " played, " + b.broken + " broken, " + b.lost + " lost, " + b.finals + " final, " + b.finalDeaths + " final deaths";
	}

	/** How many ticks it takes until the next round. */
	public static int untilNext() {
		return Matchpoint.game().nextRoundIn;
	}

	/** What stands in the list of players for someone, or null for just their name. */
	public static String tab(ServerPlayer p) {
		net.minecraft.network.chat.Component name = Matchpoint.game().tabNames.of(p);
		return name == null ? null : name.getString();
	}

	/** What goes where in someone's hotbar. */
	public static void slots(ServerPlayer p, String... kinds) {
		Matchpoint.game().prefs.bar(p.getUUID(), List.of(kinds));
	}

	public static void bedClock(int seconds) {
		Matchpoint.game().clock = seconds * 20;
	}

	/** Whether someone is in this round at all, also while everyone is still gathering. */
	public static boolean listed(String name) {
		return Matchpoint.game().contestants.values().stream().anyMatch(c -> c.name.equals(name));
	}

	public static net.minecraft.world.phys.Vec3 spot(String name) {
		return of(name).spot;
	}

	public static boolean redLight() {
		return Matchpoint.game().twists.redLight();
	}

	public static List<String> prefs() {
		return java.util.Arrays.stream(Prefs.Pref.values()).map(Enum::name).toList();
	}

	public static String pref(ServerPlayer player, String name) {
		return Matchpoint.game().prefs.shown(player.getUUID(), Prefs.Pref.valueOf(name));
	}

	// The ways to play that came with 4.0

	private static <T extends Play> T play(Class<T> kind) {
		return kind.cast(Matchpoint.game().play);
	}

	/** How many maps are drawn before they're needed, or on their way. */
	public static int plans() {
		return Matchpoint.game().plans.size();
	}

	/** Whether all of those are finished. */
	public static boolean drawn() {
		return Matchpoint.game().plans.finished();
	}

	/** The surprise map that comes next. */
	public static ArenaMap ahead() {
		return Matchpoint.game().ahead == null ? null : Matchpoint.game().ahead.map();
	}

	public static ArenaMap map() {
		return Matchpoint.game().settings.map;
	}

	/** How much of the map stands, from 0 to 1. */
	public static float built() {
		return Matchpoint.game().builder == null ? Matchpoint.game().phase() == Phase.COUNTDOWN || Matchpoint.game().phase() == Phase.FIGHT ? 1 : 0 : Matchpoint.game().builder.progress();
	}

	public static net.minecraft.core.BlockPos center() {
		return Matchpoint.game().center;
	}

	/** From the middle of the map to its wall. */
	public static int radius() {
		return (int) Matchpoint.game().reach() - 4;
	}

	public static int kills(String name) {
		return of(name).kills;
	}

	public static String camp(String name) {
		return of(name).camp == null ? "" : of(name).camp.name();
	}

	public static int percent(String name) {
		return play(Shoves.Smash.class).percent(of(name).id);
	}

	public static int lava() {
		return play(Rising.class).height();
	}

	public static String theme() {
		return play(Build.class).theme();
	}

	/** Someone suggests something, votes or skips. Gives back what's wrong with it, or null. */
	public static String idea(ServerPlayer p, String what, String text) {
		return Matchpoint.game().menus.idea(p, what, text);
	}

	/** Whether everyone is looking at what this player built. */
	public static boolean building(String name) {
		return play(Build.class).shows(of(name));
	}

	/** What the bar at the top says about the goal. */
	public static String phaseText() {
		return Matchpoint.game().play.barText();
	}

	public static String disguise(String name) {
		var state = play(Disguise.class).disguise(of(name).id);
		return state == null ? "" : state.toString();
	}

	public static net.minecraft.world.entity.Mob boss() {
		return play(Boss.class).mob();
	}

	public static void finishNow() {
		Matchpoint.game().finishNow();
	}

	public static List<ArenaMap> maps() {
		return ArenaMap.BUILT;
	}

	/** A free spot in the middle of the map. */
	public static net.minecraft.core.BlockPos middle() {
		return Matchpoint.game().middle(Matchpoint.game().arenaLevel());
	}

	public static net.minecraft.world.level.block.Block block(String name) {
		return Play.block(name);
	}

	/** The middle of the lobby. */
	public static net.minecraft.core.BlockPos island() {
		return Matchpoint.game().lobby.middle;
	}

	public static boolean lobby() {
		return Matchpoint.game().lobby != null;
	}

	/** Whether the lobby may open by itself, which it doesn't in the other tests. */
	public static void lobbyWaits(boolean waits) {
		Game.lobbyWaits = waits;
	}

	/** Where someone stands on this step of the parkour. */
	public static net.minecraft.world.phys.Vec3 step(int i) {
		Course.Step s = Course.TREE.steps.get(i);
		return Matchpoint.game().lobby.at(s.midX(), s.y(), s.midZ());
	}

	/** The checkpoints, the start and the end among them. */
	public static List<Integer> rests() {
		return java.util.stream.IntStream.range(0, Course.TREE.steps.size()).filter(i -> Course.TREE.steps.get(i).rest()).boxed().toList();
	}

	/** The same for the hard one, over the void. */
	public static net.minecraft.world.phys.Vec3 sky(int i) {
		Course.Step s = Course.SKY.steps.get(i);
		return Matchpoint.game().lobby.at(s.midX(), s.y(), s.midZ());
	}

	public static List<Integer> skyRests() {
		return java.util.stream.IntStream.range(0, Course.SKY.steps.size()).filter(i -> Course.SKY.steps.get(i).rest()).boxed().toList();
	}

	/** Where the slime ball in the lobby is, or null when it's about to come back. */
	public static net.minecraft.world.phys.Vec3 lobbyBall() {
		Slimeball ball = Matchpoint.game().lobby.soccer.ball;
		return ball == null ? null : ball.at;
	}

	public static net.minecraft.world.phys.Vec3 pitch() {
		return Matchpoint.game().lobby.at(LobbyMap.PITCH_X, 0, LobbyMap.PITCH_Z);
	}

	public static net.minecraft.world.phys.Vec3 ring() {
		return Matchpoint.game().lobby.at(LobbyMap.RING_X, -LobbyMap.DOWN, LobbyMap.RING_Z);
	}

	/** What someone's doing in the lobby, such as "Climb", or nothing. */
	public static String doing(net.minecraft.server.level.ServerPlayer p) {
		Lobby.Fun f = Matchpoint.game().lobby.at(p);
		return f == null ? "" : f.getClass().getSimpleName();
	}

	/** Everyone who fights in the ring now. */
	public static List<String> fighters() {
		return Matchpoint.game().server.getPlayerList().getPlayers().stream().filter(Matchpoint.game().lobby.ring::fights).map(p -> p.getPlainTextName()).toList();
	}

	public static net.minecraft.world.phys.Vec3 dock(String lane, boolean goal) {
		int[] at = goal ? Lane.valueOf(lane).goal() : Lane.valueOf(lane).start();
		return Matchpoint.game().lobby.at(at[0], at[1], at[2]);
	}

	public static List<net.minecraft.core.BlockPos> targets() {
		return java.util.Arrays.stream(Lane.TARGETS).map(t -> Matchpoint.game().lobby.block(t[0], t[1], t[2])).toList();
	}

	/** Somewhere on the big tree that isn't one of the steps, but that someone could stand on. */
	public static net.minecraft.world.phys.Vec3 wood() {
		Lobby lobby = Matchpoint.game().lobby;
		for (int y = 6; y < 40; y++) for (int x = -16; x <= 16; x++) for (int z = -16; z <= 16; z++) {
			net.minecraft.core.BlockPos at = lobby.block(Course.TREE_X + x, y, Course.TREE_Z + z);
			var level = Matchpoint.game().arenaLevel();
			if (!level.getBlockState(at.below()).is(net.minecraft.tags.BlockTags.LOGS) || !level.getBlockState(at).isAir() || !level.getBlockState(at.above()).isAir()) continue;
			int px = Course.TREE_X + x, pz = Course.TREE_Z + z, py = y;
			if (Course.TREE.steps.stream().anyMatch(s -> Math.abs(s.y() - py) < 2 && Math.abs(s.midX() - px) < s.wide() / 2.0 + 3 && Math.abs(s.midZ() - pz) < s.wide() / 2.0 + 3)) continue;
			if (Math.hypot(px - Course.TREE.end().midX(), pz - Course.TREE.end().midZ()) < Course.TREE.top + 2) continue;
			return net.minecraft.world.phys.Vec3.atBottomCenterOf(at);
		}
		return null;
	}

	/** Where the target is that moves, or null once it's hit. */
	public static net.minecraft.world.phys.Vec3 swinging() {
		return Matchpoint.game().lobby.docks.swinging();
	}

	/** The bed on one of the three islands, and what's over all of them. */
	public static net.minecraft.core.BlockPos bed(int island) {
		return Matchpoint.game().lobby.block(Lane.ISLES[island], 0, Lane.BEDS.z);
	}

	public static String covers() {
		return Matchpoint.game().lobby.docks.covers();
	}

	/** The middle of one of the fireball platforms, and how far it is from the edge of the one before to its own. */
	public static net.minecraft.world.phys.Vec3 platform(int i) {
		return Matchpoint.game().lobby.at(Lane.PLATFORMS[i][0], Lane.PLATFORMS[i][1], Lane.FIREBALLS.z);
	}

	/** Where the ground ends before the way to that platform, as high as someone stands there. */
	public static net.minecraft.world.phys.Vec3 edge(int i) {
		return platform(i).add(-Lane.PLATFORMS[i][2] / 10.0 - gap(i), i == 0 ? -Lane.PLATFORMS[0][1] : Lane.PLATFORMS[i - 1][1] - Lane.PLATFORMS[i][1], 0);
	}

	public static double gap(int i) {
		return Lane.PLATFORMS[i][0] - Lane.PLATFORMS[i][2] / 10.0 - (i == 0 ? Lane.END + 1 : Lane.PLATFORMS[i - 1][0] + Lane.PLATFORMS[i - 1][2] / 10.0);
	}

	public static String practice(net.minecraft.server.level.ServerPlayer p) {
		return Matchpoint.game().lobby.docks.state(p.getUUID());
	}

	/** The best at something in the lobby, or -1. */
	/** Whether the owner is only trying things out. */
	public static boolean testing() {
		return Matchpoint.game().testing.on();
	}

	/** Writes it down like the lobby does. */
	public static boolean keeps(net.minecraft.server.level.ServerPlayer p, String what, int value) {
		return Matchpoint.game().lobby.keeps(p, what, value);
	}

	public static int best(String what, net.minecraft.server.level.ServerPlayer p) {
		return Matchpoint.game().records.best(what, p.getStringUUID());
	}

	/** The field of a team on the square. */
	public static net.minecraft.world.phys.Vec3 field(int team, int teams) {
		double a = Math.PI + Math.PI * (team + 0.5) / teams;
		return Matchpoint.game().lobby.at(Math.cos(a) * 7.2, 0, LobbyMap.SQUARE_Z + Math.sin(a) * 7.2);
	}

	public static int fieldTeams() {
		return new Fields(Matchpoint.game().lobby).wanted();
	}

	public static int wish(net.minecraft.server.level.ServerPlayer p) {
		return Matchpoint.game().teamWish(p.getUUID());
	}

	/** What's drawn on the menu that a game would start with. */
	public static void choose(java.util.function.Consumer<Settings> how) {
		// Whoever came back to life is the last one in the list.
		ServerPlayer owner = Matchpoint.game().bots.people().stream().filter(Matchpoint.game()::mayControl).findFirst().orElseThrow();
		// As if they had opened the menu before.
		Matchpoint.game().menus.begin(owner);
		Matchpoint.game().menus.change(owner, how);
	}

	/** The map that stands there before anyone started a game on it, or nothing. */
	public static String earlyState() {
		return Matchpoint.game().earlyState();
	}

	public static String early() {
		MapBuilder early = Matchpoint.game().builtEarly();
		return early == null ? "" : early.map.name();
	}

	/** And where. */
	public static BlockPos earlyAt() {
		return Matchpoint.game().builtEarly().center;
	}

	/** What a game would start with right now, and the map of the one being played. */
	public static String chosen() {
		return Matchpoint.game().menus.startSettings().toJson();
	}

	public static boolean tidying() {
		return Matchpoint.game().journal().tidying();
	}

	public static List<String> heroes() {
		return java.util.Arrays.stream(Heroes.Hero.values()).map(Enum::name).toList();
	}

	public static String hero(String name) {
		Heroes.Hero hero = Matchpoint.game().heroes.of(of(name).id);
		return hero == null ? "" : hero.name();
	}

	/** Makes someone this hero right away, with everything ready. */
	public static void hero(ServerPlayer player, String hero) {
		Contestant c = of(player.getPlainTextName());
		Matchpoint.game().heroes.become(c, player, Heroes.Hero.valueOf(hero));
		Matchpoint.game().heroes.full(c.id);
	}

	public static int happened() {
		return Matchpoint.game().events.happened();
	}

	/** Everything that can happen in this fight. */
	public static List<String> events() {
		return Events.ALL.stream().filter(Matchpoint.game().events::can).map(Events.Event::key).toList();
	}

	public static String event(String key) {
		return Matchpoint.game().events.now(key);
	}

	public static List<String> cards(String name) {
		return Matchpoint.game().perks.cards(of(name).id);
	}

	public static int cardsHeld(String name) {
		return Matchpoint.game().perks.total(of(name).id) - Matchpoint.game().perks.gained.getOrDefault(of(name).id, 0);
	}

	public static void giveCard(String name, String card) {
		Matchpoint.game().perks.give(of(name).id, card);
	}

	public static java.util.Set<String> sneaky(String name) {
		var p = Matchpoint.game().server.getPlayerList().getPlayerByName(name);
		return p == null ? java.util.Set.of() : Matchpoint.game().owner().sneaky.of(p.getUUID());
	}

	/** How many floating heads everyone together can see now. */
	public static int heads() {
		return Matchpoint.game().heads.shown();
	}

	/** How many look at the map from above now. */
	public static int flying() {
		Flyover flyover = Matchpoint.game().flyover;
		return flyover == null ? 0 : flyover.flying();
	}

	/** Whether one player is told where another one is, the way the game itself decides it. */
	public static boolean sees(ServerPlayer viewer, ServerPlayer other) {
		return other.broadcastToPlayer(viewer);
	}

	/** Ticks, block changes and rounds of the last recorded match. */
	public static int[] recorded() {
		return Matchpoint.game().replays.size();
	}

	/** Players shown in the replay that plays now. */
	public static int puppets() {
		return Matchpoint.game().replays.puppets();
	}

	/** Whether the replay is on everyone's screen, with everyone on it. */
	public static boolean replayStarted() {
		Playback now = Matchpoint.game().replays.now();
		return now != null && now.started && now.cast.count() > 0;
	}

	/** Whether it stands still until everyone's game has drawn it, or the next round is made ready. */
	public static boolean replayWaits() {
		Playback now = Matchpoint.game().replays.now();
		return now == null || !now.started || now.waits();
	}

	public static int replayRound() {
		return Matchpoint.game().replays.now().roundIndex;
	}

	public static boolean replayPaused() {
		return Matchpoint.game().replays.now().paused;
	}

	/** Chunks that are copies, how many of them go as a whole, and blocks that are different. */
	public static int[] stage() {
		return Matchpoint.game().replays.now().stage.size();
	}

	private static List<net.minecraft.core.BlockPos> lastStage = List.of();

	/** Some places that were ever different in the replay, with what should be there now. */
	public static Map<net.minecraft.core.BlockPos, net.minecraft.world.level.block.state.BlockState> replayBlocks(int count) {
		Stage stage = Matchpoint.game().replays.now().stage;
		Map<net.minecraft.core.BlockPos, net.minecraft.world.level.block.state.BlockState> all = new java.util.HashMap<>();
		for (net.minecraft.core.BlockPos at : stage.some(count)) all.put(at, stage.at(at));
		lastStage = List.copyOf(all.keySet());
		return all;
	}

	/** Whether there's nothing at a place in the replay. */
	public static boolean replayAir(BlockPos at) {
		net.minecraft.world.level.block.state.BlockState state = Matchpoint.game().replays.now().stage.at(at);
		return state.isAir() || state.is(net.minecraft.world.level.block.Blocks.LIGHT);
	}

	public static List<net.minecraft.core.BlockPos> lastStage() {
		return lastStage;
	}

	/** Everyone who can be seen in the replay, by their id in the game, and where they are. */
	public static Map<Integer, net.minecraft.world.phys.Vec3> dolls() {
		Playback now = Matchpoint.game().replays.now();
		Map<Integer, net.minecraft.world.phys.Vec3> all = new java.util.HashMap<>();
		for (java.util.UUID id : now.cast.here()) all.put(now.cast.doll(id).getId(), now.cast.doll(id).position());
		return all;
	}

	public static int doll(String name) {
		Playback now = Matchpoint.game().replays.now();
		for (java.util.UUID id : now.round().tracks.keySet()) if (now.rec.nameOf(id).equals(name)) return now.cast.doll(id).getId();
		throw new AssertionError("No " + name);
	}

	public static String look(ServerPlayer p, String how) {
		return Matchpoint.game().replays.look(p, how);
	}

	/** Whose eyes they look through in the replay, or nothing. */
	public static String eyes(String name) {
		Playback now = Matchpoint.game().replays.now();
		UUID whom = now.eyesOf(Matchpoint.game().server.getPlayerList().getPlayer(name));
		return whom == null ? "" : now.rec.nameOf(whom);
	}

	/** Goes to when the fight of this round began. */
	public static void replayFight(ServerPlayer owner) {
		Recording.Round r = Matchpoint.game().replays.now().round();
		replay(owner, "to:" + (r.fightOrStart() - r.start));
	}


	public static void openReplay(ServerPlayer p) {
		Matchpoint.game().replays.open(p, null);
	}

	public static List<String> savedReplays() {
		return Matchpoint.game().replays.saved();
	}

	/** A click on the replay controls, as the owner. */
	public static void replay(net.minecraft.server.level.ServerPlayer owner, String what) {
		Matchpoint.game().replays.click(owner, ("replay:" + what).split(":"));
	}

	public static int lives(String name) {
		return of(name).lives;
	}

	public static int team(String name) {
		return of(name).team;
	}

	public static boolean plays(String name) {
		return Matchpoint.game().contestants.values().stream().anyMatch(c -> c.name.equals(name) && c.lives > 0);
	}

	/** Where a team's flag stands. */
	public static net.minecraft.world.phys.Vec3 home(int team) {
		return Matchpoint.game().contestants.values().stream().filter(c -> c.team == team && c.spot != null).findFirst().orElseThrow().spot;
	}

	public static List<Twist> twists() {
		return java.util.Arrays.stream(Twist.values()).filter(Matchpoint.game().twists::on).toList();
	}

	public static com.google.gson.JsonElement item(String id, int count) {
		return Stacks.of(id, count);
	}

	public static Settings settings() {
		return Matchpoint.game().settings;
	}

	public static List<String> mapBallot() {
		return Matchpoint.game().ballot().stream().map(Place::label).toList();
	}

	/** Who voted for the first, second or later map of a vote. */
	public static List<String> voters(int index) {
		return Matchpoint.game().voters(Matchpoint.game().ballot().get(index));
	}

	public static int held(String name) {
		return Matchpoint.game().held.getOrDefault(of(name).side(), 0);
	}

	public static void click(ServerPlayer player, String to) {
		net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
		tag.putString("to", to);
		Matchpoint.game().menus.onClick(player, tag);
	}

	/** The names of the presets there are, in their order. */
	public static List<String> presets() {
		return Matchpoint.game().presets.all().stream().map(p -> p.name).toList();
	}

	/** One of them, the way it was saved. */
	public static Settings preset(String name) {
		return Matchpoint.game().presets.named(name).read();
	}

	/** Which preset the settings in the menu are, and whether they were changed since. */
	public static String presetNow(ServerPlayer p) {
		Settings now = Matchpoint.game().menus.settingsOf(p);
		Presets.Preset preset = Matchpoint.game().presets.of(now);
		return preset == null ? "" : preset.name + (Matchpoint.game().presets.changed(now) ? ", changed" : "");
	}

	public static Settings menuSettings(ServerPlayer p) {
		return Matchpoint.game().menus.settingsOf(p);
	}

	/** Throws away every preset, for a test that starts with none. */
	public static void noPresets() {
		for (Presets.Preset p : List.copyOf(Matchpoint.game().presets.all())) Matchpoint.game().presets.remove(p);
	}

	/** Whether typing /mp opens the page for people without the mod, also here. */
	public static void plain(boolean on) {
		Game.plain = on;
	}

	public static int numbers() {
		return Matchpoint.game().numbers.count();
	}

	/** Whether someone still has to be shown around. */
	public static boolean newcomer(ServerPlayer p) {
		return Matchpoint.game().tours.needs(p);
	}

	/** Still in the round. */
	public static boolean playing(String name) {
		return of(name).lives > 0;
	}

	/** How many snowballs someone hit with in this break. */
	public static int snow(ServerPlayer p) {
		return Matchpoint.game().snow.hits(p.getUUID());
	}

	/** The marks of their team that someone sees. */
	public static List<String> pings(ServerPlayer p) {
		return Matchpoint.game().pings.seenBy(p.getUUID());
	}

	/** What the scoreboard says happens next. */
	public static String next() {
		Game.Coming next = Matchpoint.game().next();
		return next == null ? "" : next.what();
	}

	public static String teamName(int team) {
		return Matchpoint.game().teamNames.of(team);
	}

	public static List<net.minecraft.core.BlockPos> treasure() {
		return List.copyOf(Matchpoint.game().treasure.chests());
	}

	/** Later in the round, all at once. */
	public static void clock(int at) {
		Matchpoint.game().clock = at;
	}

	/** Blocks a map asked for that don't exist. */
	public static java.util.Set<String> wrongBlocks() {
		return MapBuilder.WRONG;
	}

	/** Clicks a picture on the page someone has open. */
	public static void press(ServerPlayer p, int slot) {
		((Chest) p.containerMenu).clicked(slot, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, p);
	}

	/** Clicks anywhere on a page, in any way there is. */
	public static void poke(ServerPlayer p, int slot, int how) {
		if (!(p.containerMenu instanceof Chest page)) return;
		if (slot >= page.slots.size()) return;
		page.clicked(slot, how == 1 ? 1 : 0, how == 2 ? net.minecraft.world.inventory.ContainerInput.QUICK_MOVE : net.minecraft.world.inventory.ContainerInput.PICKUP, p);
	}

	/** Every word that can come after /mp. */
	public static List<String> commands() {
		return Typed.WORDS.stream().map(w -> w.name()).distinct().sorted().toList();
	}

	/** The menu for people without the mod, also for whoever has it. */
	public static void hub(ServerPlayer p) {
		Matchpoint.game().menus.hub.open(p);
	}

	public static boolean replaying() {
		return Matchpoint.game().replays.playing();
	}

	/** From here on only what comes now counts. */
	public static void clearPace() {
		Matchpoint.game().pace.clear();
	}

	/** Milliseconds for each step: the world on average and at most, then this mod on average and at most. */
	public static double[] pace() {
		Pace pace = Matchpoint.game().pace;
		return new double[] {pace.worldAverage(), pace.worldMost(), pace.ownAverage(), pace.ownMost()};
	}

	public static String paceParts() {
		StringBuilder text = new StringBuilder();
		Matchpoint.game().pace.parts().forEach((name, ms) -> text.append(text.isEmpty() ? "" : ", ").append(name).append(String.format(java.util.Locale.ROOT, " %.3f (%.1f)", ms[0], ms[1])));
		return text.toString();
	}

	public static net.minecraft.network.chat.Component paceWords() {
		return Matchpoint.game().pace.words();
	}

	/** Plays a whole tournament by itself, and says what's wrong with it, or null. */
	public static String tournament(int players, int each, int needed, boolean third, java.util.Random random) {
		List<java.util.UUID> ids = new ArrayList<>();
		for (int i = 0; i < players; i++) ids.add(new java.util.UUID(0, i));
		List<Bracket.Side> sides = Bracket.pair(ids, id -> "P" + id.getLeastSignificantBits(), each);
		if (sides.stream().mapToInt(s -> s.who.size()).sum() != players) return "someone was left out";
		if (sides.stream().mapToInt(s -> s.who.size()).max().orElse(0) - sides.stream().mapToInt(s -> s.who.size()).min().orElse(0) > Math.max(1, each - 1)) return "the sides aren't even";
		Bracket bracket = new Bracket(sides, needed, third);
		Set<Bracket.Side> out = new java.util.HashSet<>();
		int fights = 0;
		List<String> given = new ArrayList<>();
		for (Bracket.Tie tie; (tie = bracket.ready(id -> true, given)) != null; fights++) {
			if (tie.a == tie.b || tie.a == null || tie.b == null) return "a fight with nobody in it";
			if (tie != bracket.third && (out.contains(tie.a) || out.contains(tie.b))) return "someone who was out came back";
			if (tie == bracket.decider() && bracket.third != null && bracket.third.winner == null) return "the final came before the fight for third place";
			if (tie != bracket.decider() && tie != bracket.third && sides.size() > 2 && tie.a == sides.get(0) && tie.b == sides.get(1)) return "the best two met too early";
			if (bracket.label().isBlank() || bracket.upNext().size() != tie.a.who.size() + tie.b.who.size()) return "it doesn't know who's up";
			for (int n = 0; !bracket.won(random.nextBoolean() ? tie.a : tie.b); n++) if (n > needed * 2) return "a fight never ended";
			if (Math.max(tie.winsA, tie.winsB) != needed) return "a fight ended too early";
			out.add(tie.loser());
		}
		if (!given.isEmpty()) return "a place was given away: " + given;
		if (bracket.champion() == null) return "nobody won";
		int expected = sides.size() - 1 + (bracket.third != null ? 1 : 0);
		if (fights != expected) return fights + " fights instead of " + expected;
		if (ids.stream().filter(id -> bracket.place(id) == 1).count() != bracket.champion().who.size()) return "the winner isn't first";
		if (sides.size() > 1 && ids.stream().noneMatch(id -> bracket.place(id) == 2)) return "nobody is second";
		for (java.util.UUID id : ids) if (bracket.place(id) < 1 || bracket.place(id) > players) return "someone's place is " + bracket.place(id);
		if (bracket.told().stream().anyMatch(t -> !t.free && t.winner == 0)) return "the tree isn't finished";
		return null;
	}

	/** Such as "Semifinal 1: Alex against Steve", or empty. */
	public static String tie() {
		Bracket bracket = Matchpoint.game().bracket();
		return bracket == null || bracket.current == null ? "" : bracket.line(bracket.current);
	}

	public static List<String> upNext() {
		Bracket bracket = Matchpoint.game().bracket();
		return bracket == null ? List.of() : bracket.upNext().stream().map(id -> Matchpoint.game().server.getPlayerList().getPlayer(id)).filter(java.util.Objects::nonNull).map(ServerPlayer::getPlainTextName).toList();
	}

	/** Whether the summary opens by itself after a round, for everyone who's here. */
	public static void summaries(net.minecraft.server.MinecraftServer server, boolean on) {
		for (ServerPlayer p : server.getPlayerList().getPlayers()) summaries(p, on);
	}

	public static void summaries(ServerPlayer p, boolean on) {
		Matchpoint.game().prefs.set(p.getUUID(), Prefs.Pref.SUMMARY, on ? "On" : "Off");
	}

	public static void arrange(ServerPlayer p, boolean whole) {
		Matchpoint.game().recaps.arrange(p, whole);
	}

	/** Who's on a team without anyone else. */
	public static String alone() {
		var all = Matchpoint.game().contestants.values();
		return all.stream().filter(c -> all.stream().filter(o -> o.team == c.team).count() == 1).findFirst().orElseThrow().name;
	}

	public static Stats.Line stats(String name) {
		return Matchpoint.game().stats.named(name);
	}

	public static void stats(ServerPlayer p, String tab) {
		Matchpoint.game().menus.stats.open(p, tab, "");
	}

	/** What a world opened next would find. */
	public static Stats.Line statsOnDisk(String name) {
		return Stats.load(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir()).named(name);
	}

	public static Stats.Line statsBackup(String name) {
		try {
			java.nio.file.Path folder = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir(), other = java.nio.file.Files.createTempDirectory("matchpoint");
			java.nio.file.Files.writeString(other.resolve("matchpoint-stats.json"), "{ broken");
			java.nio.file.Files.copy(folder.resolve("matchpoint-stats.json.bak"), other.resolve("matchpoint-stats.json.bak"));
			return Stats.load(other).named(name);
		} catch (java.io.IOException e) {
			throw new AssertionError("The copy isn't there", e);
		}
	}

	/** How many messages for the worldwide leaderboard are still waiting. */
	public static int waiting() {
		return Matchpoint.game().online.waiting();
	}

	public static void tryAgain() {
		Matchpoint.game().online.tryAgain();
	}

	public static String leaderboard() {
		return Matchpoint.game().online.address();
	}

	/** The address inside the jar, only to look at: nothing here ever goes there. */
	public static String shipped() {
		return Online.builtIn();
	}

	/** Pretends the mod comes with this leaderboard, which is none in the tests. */
	public static void included(String address) {
		Online.included = address;
	}

	/** The one a world opened next would use. */
	public static String leaderboardNext() {
		return new Online(Matchpoint.game(), net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir()).address();
	}

	/** Someone who has the mod for the first time and opens a world. */
	public static String newcomer() {
		try {
			Online online = new Online(Matchpoint.game(), java.nio.file.Files.createTempDirectory("matchpoint"));
			online.start();
			return online.address();
		} catch (java.io.IOException e) {
			throw new AssertionError("There's no place for the newcomer's files", e);
		}
	}

	/** The pictures that big words of some kind go through for whoever plays without the mod. */
	public static List<String> moving(String words, String kind) {
		var title = Mark.on(net.minecraft.network.chat.Component.literal(words).withStyle(net.minecraft.ChatFormatting.GOLD), kind);
		return Moves.pictures(title, kind).stream().map(net.minecraft.network.chat.Component::getString).toList();
	}

	/** What everything on one tab for friends is called, with these settings. */
	public static List<String> labels(int tab, Settings s) {
		return Options.SHARED.get(tab).sections().stream().flatMap(section -> Menus.options(section, s).stream()).filter(o -> !(o instanceof Options.Note)).map(o -> o.label(s)).toList();
	}

	public static int tabs() {
		return Options.SHARED.size();
	}

	public static Settings menuSettings(ServerPlayer p, java.util.function.Consumer<Settings> how) {
		Matchpoint.game().menus.change(p, how);
		return menuSettings(p);
	}

	/** Every tab and screen friends can open. */
	public static List<String> forms() {
		List<String> forms = new ArrayList<>(List.of("main"));
		for (int p = 0; p < Options.SHARED.size(); p++) forms.addAll(List.of("tab:" + p, "help:" + p, "twists:" + p, "pick:" + p + ":goal", "pick:" + p + ":map", "save:" + p + ":tab:" + p));
		return forms;
	}

	/** How many of the pictures on a page can be seen already. */
	public static int grown(ServerPlayer p) {
		int n = 0;
		if (p.containerMenu instanceof Chest chest) for (int slot : pictures(p).keySet()) if (net.minecraft.world.item.ItemStack.matches(chest.getSlot(slot).getItem(), chest.at(slot))) n++;
		return n;
	}

	/** Clicks the picture that starts with these words. */
	public static void pressNamed(ServerPlayer p, String name) {
		press(p, pictures(p).entrySet().stream().filter(e -> e.getValue().startsWith(name)).map(Map.Entry::getKey).findFirst().orElseThrow(() -> new AssertionError("No " + name + " in " + pictures(p).values())));
	}

	/** Every picture on the page someone has open, by its place: its name, and what it says under that. */
	public static Map<Integer, String> pictures(net.minecraft.server.level.ServerPlayer p) {
		Map<Integer, String> all = new java.util.TreeMap<>();
		if (!(p.containerMenu instanceof Chest chest)) return all;
		for (int i = 0; i < Chest.SLOTS; i++) {
			net.minecraft.world.item.ItemStack stack = chest.at(i);
			if (stack.isEmpty() || stack.getHoverName().getString().isBlank()) continue;
			StringBuilder text = new StringBuilder(stack.getHoverName().getString());
			var lore = stack.get(net.minecraft.core.component.DataComponents.LORE);
			if (lore != null) lore.lines().forEach(l -> text.append('\n').append(l.getString()));
			all.put(i, text.toString());
		}
		return all;
	}

	/** Goes through every way to play and says what's wrong with any of them. */
	/** Hints that are too long, belong to nothing, or say what the name already says. */
	public static List<String> hintProblems() {
		List<String> problems = new ArrayList<>();
		Set<String> known = new java.util.HashSet<>();
		for (Options.Page page : Options.PAGES) for (Options.Section section : page.sections()) for (Options.Option option : section.options()) known.add("setting " + option.key);
		for (Mode mode : Mode.ALL) for (Options.Option option : mode.options(new Settings())) known.add("setting " + option.key);
		Hints.all().forEach((what, hint) -> {
			if (hint.length() > Hints.LONGEST) problems.add(what + " is too long: " + hint);
			if (hint.isBlank() || hint.endsWith(".") || hint.contains("\n")) problems.add(what + " isn't a few plain words: " + hint);
			if (what.startsWith("setting ") && !known.contains(what)) problems.add("There's no " + what);
		});
		return problems;
	}

	public static List<String> modeProblems() {
		List<String> wrong = new ArrayList<>();
		Settings s = new Settings();
		s.hearts = 13;
		s.preset = "something";
		for (Settings.Goal goal : Settings.Goal.values()) {
			if (Mode.ALL.stream().filter(m -> m.goal() == goal).count() != 1) wrong.add(goal + " isn't there exactly once");
			Mode mode = Mode.of(goal);
			if (goal != Settings.Goal.RANDOM && !Mode.in(goal.kind).contains(mode)) wrong.add(goal + " is in no group");
			if (goal != Settings.Goal.RANDOM && !Mode.GROUPS.contains(goal.kind)) wrong.add(goal.kind + " has no heading");
			Settings before = s;
			s = Mode.pick(s, goal);
			if (s.goal != goal) wrong.add(goal + " can't be picked");
			if (s.hearts != 13) wrong.add(goal + " changes more than what you play for");
			if (before.goal != goal && !s.preset.isEmpty()) wrong.add(goal + " still counts as the preset from before");
			if (mode.options(s).size() < 3) wrong.add(goal + " has hardly anything to change");
			for (String key : mode.tune()) if (Options.all().stream().noneMatch(o -> o.key.equals(key))) wrong.add(goal + " wants " + key);
		}
		s = Mode.fresh(s);
		if (s.hearts != 10 || s.goal != Settings.Goal.LAST_STANDING) wrong.add("Starting over doesn't work");
		for (String icon : Presets.ICONS) if (net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(net.minecraft.resources.Identifier.withDefaultNamespace(icon)).isEmpty()) wrong.add("No picture called " + icon);
		for (Object o : new Object[] {ArenaMap.values(), Twist.values(), Settings.Goal.values()}) for (Object value : (Object[]) o) {
			String icon = Icons.value(value);
			if (icon == null || net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(net.minecraft.resources.Identifier.withDefaultNamespace(icon)).isEmpty()) wrong.add("No picture for " + value + ": " + icon);
		}
		for (Options.Option option : Options.all()) if (net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(net.minecraft.resources.Identifier.withDefaultNamespace(Icons.option(option))).isEmpty()) wrong.add("No picture for " + option.key + ": " + Icons.option(option));
		for (Options.Page page : Options.PAGES) if (net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(net.minecraft.resources.Identifier.withDefaultNamespace(page.icon())).isEmpty()) wrong.add("No picture for " + page.title() + ": " + page.icon());
		return wrong;
	}

	// The sports

	/** Which side someone is on: -1 or 1. */
	public static int side(String name) {
		return Arcade.side(of(name));
	}

	public static int goals(String name) {
		return of(name).goals;
	}

	public static int combo(String name) {
		return of(name).combo;
	}

	public static int streak(String name, int is) {
		return of(name).streak = is;
	}

	public static net.minecraft.world.phys.Vec3 ball() {
		return play(Soccer.class).ball();
	}

	public static void ball(net.minecraft.world.phys.Vec3 at, net.minecraft.world.phys.Vec3 goes) {
		play(Soccer.class).place(at, goes);
	}

	public static void swing(ServerPlayer p) {
		Matchpoint.game().play.swings(of(p.getPlainTextName()), p);
	}

	/** The middle of a pane, and whether it holds. */
	public static BlockPos pane(int row, boolean good) {
		return play(Glass.class).rightPane(row, good);
	}

	public static int panes() {
		return play(Glass.class).many();
	}

	/** What's in every chest of a sky wars map, by whether it's on the big island. */
	public static Map<Boolean, List<List<String>>> skyChests() {
		return play(SkyWars.class).inside();
	}

	/** Where their hole is in the bridge game. */
	public static net.minecraft.world.phys.Vec3 hole(String ofWhom) {
		return play(Bridges.class).middle().add(side(ofWhom) * Bridges.HOLE, -2, 0);
	}

	public static List<String> looks(String page) {
		return Prefs.Pref.valueOf(page).choices;
	}

	public static void look(ServerPlayer p, String page, String choice) {
		Matchpoint.game().prefs.set(p.getUUID(), Prefs.Pref.valueOf(page), choice);
	}

	/** Every card, however they got it. */
	public static int allHeld(String name) {
		return Matchpoint.game().perks.total(of(name).id);
	}

	/** Two cards that go together. */
	public static List<List<String>> pairs() {
		return java.util.Arrays.stream(Perks.Pair.values()).map(p -> List.of(p.label, p.a.name(), p.b.name())).toList();
	}

	public static List<String> allCards() {
		return java.util.Arrays.stream(Perks.Card.values()).map(Enum::name).toList();
	}

	public static void prepare(ServerPlayer p) {
		Matchpoint.game().perks.prepare(of(p.getPlainTextName()), p);
	}

	/** Which tab of the menu for friends: "3". */
	public static String tab(String page) {
		for (int p = 0; p < Options.SHARED.size(); p++) if (Options.SHARED.get(p).title().equals(page)) return "" + p;
		throw new AssertionError("No tab called " + page);
	}

	public static List<Field> fields() {
		return Settings.fields();
	}

	/** Settings nobody can reach would be a mistake. These have a place of their own in the panel. */
	public static Set<String> unreachable() {
		Set<String> missing = new HashSet<>(fields().stream().map(Field::getName).toList());
		Options.all().forEach(o -> missing.remove(o.key));
		missing.removeAll(Set.of("version", "loadoutPicks", "loadouts", "listMode", "items", "twistPower", "damageHandicaps", "teamPicks", "spectators", "allMayChange", "allMayStart", "mayChange", "mayStart", "preset",
			// These have a page of their own.
			"roundParts", "matchParts", "summaryColumns", "mapsOut", "ownMap", "ownOut", "bedMap", "skyMap"));
		return missing;
	}

	/** Settings in which every single thing is different from normal. */

	/** Settings nobody would think of: some of them anywhere they can be, the rest as they are. */
	@SuppressWarnings({"unchecked", "rawtypes"})
	public static Settings anything(java.util.random.RandomGenerator random) {
		Settings s = new Settings();
		// How long things take is set by the test, and what the menu is like has nothing to do with playing.
		Set<String> not = Set.of("goal", "map", "gatherMode", "matchMode", "mapRadius", "winBy", "matchTarget", "friendsMenu", "menuKind", "flyover", "returnItems");
		double much = random.nextInt(4) * 0.15;
		for (Options.Page page : Options.SHARED) for (Options.Section section : page.sections()) for (Options.Option option : section.options()) {
			if (not.contains(option.key) || random.nextDouble() >= much) continue;
			switch (option) {
				case Options.TwistPower power -> {
				}
				case Options.Toggle toggle -> toggle.set(s, random.nextBoolean());
				case Options.Number number -> {
					List<Integer> stops = number.stops(s);
					if (!stops.isEmpty()) number.set(s, stops.get(random.nextInt(stops.size())));
				}
				case Options.Choice choice -> choice.set(s, choice.values.get(random.nextInt(choice.values.size())));
				default -> {
				}
			}
		}
		for (int i = random.nextInt(4); i > 0; i--) {
			Twist twist = Twist.values()[random.nextInt(Twist.values().length)];
			if (!s.twists.contains(twist)) Twist.toggle(s.twists, twist);
			if (twist.power != null && random.nextBoolean()) s.twistPower.put(twist, random.nextInt(twist.power.min(), twist.power.max() + 1));
		}
		return s;
	}

	public static boolean between() {
		return Matchpoint.game().isBetweenRounds();
	}

	public static boolean paused() {
		return Matchpoint.game().isPaused();
	}

	/** Everything the game keeps while it's played that has to be gone after it. Empty when it is. */
	public static List<String> leftovers() {
		Game game = Matchpoint.game();
		List<String> wrong = new ArrayList<>();
		if (!game.contestants.isEmpty() && game.phase() == Phase.IDLE && game.contestants.values().stream().anyMatch(c -> c.lives < 0)) wrong.add("someone with less than no lives");
		if (game.builder != null) wrong.add("a map that's still being built");
		if (game.isPaused()) wrong.add("a pause");
		if (!game.bots.all().isEmpty()) wrong.add("bots: " + game.bots.all().size());
		if (!game.bots.trouble.isEmpty()) wrong.add("trouble in a bot's head: " + game.bots.trouble);
		return wrong;
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	public static Settings allDifferent() {
		Settings s = new Settings();
		try {
			for (Field field : fields()) {
				Object value = field.get(s);
				String name = field.getName();
				if (name.equals("version")) continue;
				if (value instanceof Boolean on) field.set(s, !on);
				else if (value instanceof Integer number) {
					Options.Number option = (Options.Number) Options.all().stream().filter(o -> o.key.equals(name) && o instanceof Options.Number).findFirst().orElse(null);
					field.set(s, option == null ? number + 2 : number == option.max() ? number - 1 : number + 1);
				} else if (value instanceof Enum<?> choice) {
					Object[] all = field.getType().getEnumConstants();
					field.set(s, all[(choice.ordinal() + 1) % all.length]);
				} else if (value instanceof Map map) {
					ParameterizedType type = (ParameterizedType) field.getGenericType();
					Object key = type.getActualTypeArguments()[0] == Twist.class ? Twist.GIANT : "00000000-0000-0000-0000-000000000001";
					map.put(key, type.getActualTypeArguments()[1] == Boolean.class ? false : type.getActualTypeArguments()[1] == String.class ? "kit" : key == Twist.GIANT ? (Object) 210 : (Object) 3);
				} else if (name.endsWith("Parts") || name.equals("summaryColumns")) {
					((List<?>) value).removeFirst();
					java.util.Collections.reverse((List<?>) value);
				} else if (name.equals("twists")) s.twists.addAll(List.of(Twist.GIANT, Twist.VAMPIRE));
				else if (name.equals("mapsOut")) s.mapsOut.add(ArenaMap.VOLCANO);
				else if (value instanceof Set set) set.add("minecraft:mace");
				else if (name.equals("loadouts")) {
					Loadout loadout = new Loadout();
					loadout.id = "kit";
					loadout.name = "Kit";
					loadout.slots.add(new Loadout.Slot(0, Stacks.of("bow", 1)));
					s.loadouts.add(loadout);
				} else if (value instanceof List list) list.add(Stacks.of("stick", 3));
				else if (value instanceof String) field.set(s, "kit");
				else throw new AssertionError("No idea how to change " + name);
			}
		} catch (IllegalAccessException e) {
			throw new AssertionError(e);
		}
		s.map = ArenaMap.OWN;
		s.bedTheme = BedPlan.Theme.OWN;
		return s.clamp();
	}

	/** What a copy lost or changed. */
	public static List<String> lost(Settings original, Settings copy) {
		List<String> lost = new ArrayList<>();
		var a = Settings.GSON.fromJson(original.toJson(), com.google.gson.JsonObject.class);
		var b = Settings.GSON.fromJson(copy.toJson(), com.google.gson.JsonObject.class);
		a.entrySet().forEach(e -> {
			if (!e.getValue().equals(b.get(e.getKey()))) lost.add(e.getKey() + ": " + e.getValue() + " became " + b.get(e.getKey()));
		});
		return lost;
	}

	/** Fields that a changed copy still has at their normal value, so the test above would miss them. */
	public static List<String> unchanged(Settings s) {
		var a = Settings.GSON.fromJson(new Settings().toJson(), com.google.gson.JsonObject.class);
		var b = Settings.GSON.fromJson(s.toJson(), com.google.gson.JsonObject.class);
		return a.keySet().stream().filter(k -> !k.equals("version") && a.get(k).equals(b.get(k))).toList();
	}

	/** Everything about these settings that isn't as it starts out. */
	public static String unusual(Settings s) {
		var a = Settings.GSON.fromJson(new Settings().toJson(), com.google.gson.JsonObject.class);
		var b = Settings.GSON.fromJson(s.toJson(), com.google.gson.JsonObject.class);
		return b.entrySet().stream().filter(e -> !e.getValue().equals(a.get(e.getKey()))).map(e -> e.getKey() + "=" + e.getValue()).toList().toString();
	}

	/** How many bots have this player in mind. */
	public static int after(String name) {
		return Matchpoint.game().bots.after(Matchpoint.game().server.getPlayerList().getPlayerByName(name).getUUID(), null);
	}

	public static int luckyBlocks(ServerPlayer p) {
		return Lucky.count(p);
	}

	/** Right-clicks the first lucky block they have. */
	public static boolean openLucky(ServerPlayer p) {
		for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (Lucky.is(p.getInventory().getItem(i))) return Matchpoint.game().onUse(p, p.getInventory().getItem(i));
		return false;
	}

	public static List<String> lucks() {
		return Lucky.all();
	}

	public static boolean luck(ServerPlayer p, String says) {
		return Matchpoint.game().lucky.use(p, says);
	}

	/** How many blocks someone goes in a tick. */
	public static double speed(ServerPlayer p) {
		return Matchpoint.game().speed(p).horizontalDistance();
	}

	public static String lostMonsters() {
		return Matchpoint.game().goals.lost();
	}

	/** What the bots on someone's team do: how far each of them is from their own bed. */
	public static List<Double> botsFromBed(ServerPlayer p) {
		BedWars war = beds();
		return war.game.fighters().stream().filter(c -> c.team == war.team(p).index).map(war.game::player).filter(b -> b != null && Bots.is(b)).mapToDouble(b -> b.position().distanceTo(war.spot(war.team(p), BedPlan.Spot.HEAD))).boxed().toList();
	}

	/** Which team their compass looks for, or -1. */
	public static int tracks(ServerPlayer p) {
		return beds().kit(p).tracks;
	}

	/** Something goes wrong once, or in every step from now on. */
	public static void mistake(boolean always) {
		if (always) Matchpoint.game().contestants.put(java.util.UUID.randomUUID(), null);
		else Guard.run("only a test", () -> {
			throw new IllegalStateException("Only a test");
		});
	}

	/** An anvil lands on someone. Says how many hearts are left. */
	public static String squash(String name) {
		Contestant c = of(name);
		c.safeUntil = 0;
		play(Anvils.class).flat(c, player(name));
		return marks(name);
	}

	public static String marks(String name) {
		return Matchpoint.game().play.mark(of(name));
	}

	/** What there is of a map somebody built: its size, how many starts it has, how many blocks and how big its picture is. Empty when there's no such map. */
	public static int[] own(String name) {
		OwnMaps.Own map = Matchpoint.game().ownMaps.find(name);
		return map == null ? new int[0] : new int[] {map.size, map.starts.length, map.keys.length, map.picture.length};
	}

	public static List<String> owns() {
		return Matchpoint.game().ownMaps.all().stream().map(m -> m.name).toList();
	}

	/** The same as after the game was closed: read from the disk again. */
	public static int[] fromDisk(String name) {
		Matchpoint.game().ownMaps.settle();
		OwnMaps again = new OwnMaps(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir());
		OwnMaps.Own map = again.find(name);
		return map == null ? new int[0] : new int[] {map.size, map.starts.length, map.keys.length, map.picture.length};
	}

	public static List<net.minecraft.world.phys.Vec3> starts() {
		return Matchpoint.game().starts;
	}

	public static String place() {
		return Matchpoint.game().settings.place().label();
	}

	public static BlockPos hill() {
		return Matchpoint.game().hill();
	}

	public static List<String> offeredMaps() {
		return Matchpoint.game().ballot().stream().map(Place::label).toList();
	}

	public static void voteMap(ServerPlayer p, int number) {
		Matchpoint.game().vote(p, number);
	}

	/** Saves what's around someone. Null when it worked. */
	public static String saveMap(ServerPlayer p, String name, int size) {
		return Matchpoint.game().menus.map(p, "save", name, "", size);
	}

	public static void deleteMap(ServerPlayer p, String name) {
		Matchpoint.game().menus.map(p, "delete", name, "", 0);
	}

	// Changing a map, and the building tools

	public static String changeMap(ServerPlayer p, String name) {
		return Matchpoint.game().menus.map(p, "change", name, "", 0);
	}

	public static void closeWorkshop(ServerPlayer p, boolean keep) {
		Matchpoint.game().workshop.close(p, keep);
	}

	/** As if the game had stopped in the middle of it. */
	public static void crashWorkshop() {
		Game game = Matchpoint.game();
		net.minecraft.nbt.CompoundTag tag = game.workshop.write();
		game.workshop.thrown = true;
		Workshop.rescue(game, tag);
	}

	public static net.minecraft.world.item.ItemStack wand() {
		return Wand.item();
	}

	public static List<net.minecraft.world.item.ItemStack> marks() {
		return Wand.marks();
	}

	public static void wandFill(ServerPlayer p, net.minecraft.world.level.block.state.BlockState with) {
		Matchpoint.game().wand.fill(p, with);
	}

	public static boolean wandCopy(ServerPlayer p) {
		return Matchpoint.game().wand.copy(p);
	}

	public static void wandTurn(ServerPlayer p, boolean mirror) {
		Matchpoint.game().wand.turn(p, mirror);
	}

	public static void wandUndo(ServerPlayer p) {
		Matchpoint.game().wand.undo(p);
	}

	public static net.minecraft.world.phys.Vec3 well() {
		return Matchpoint.game().lobby.at(Well.X, 0, Well.Z);
	}

	/** The middle of the hole in every floor of the shaft, on top of that floor. */
	public static List<net.minecraft.world.phys.Vec3> wellHoles() {
		Game game = Matchpoint.game();
		List<net.minecraft.world.phys.Vec3> holes = new ArrayList<>();
		for (int floor : Well.FLOORS) {
			double x = 0, z = 0;
			int n = 0;
			for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
				if (Math.hypot(dx, dz) > Well.WIDE || !game.arenaLevel().getBlockState(game.lobby.middle.offset(Well.X + dx, -floor, Well.Z + dz)).isAir()) continue;
				x += dx;
				z += dz;
				n++;
			}
			if (n > 0) holes.add(well().add(x / n, 1 - floor, z / n));
		}
		return holes;
	}

	/** Where the ring is on a map, and then the team and place of every flag. */
	public static String ownMarks(String name) {
		OwnMaps.Own map = Matchpoint.game().ownMaps.find(name);
		StringBuilder all = new StringBuilder(java.util.Arrays.toString(map.ring));
		map.flags.forEach((team, at) -> all.append(' ').append(team).append(java.util.Arrays.toString(at)));
		return all.toString();
	}

	public static List<net.minecraft.world.phys.Vec3> teamSpots(int team) {
		return Matchpoint.game().contestants.values().stream().filter(c -> c.team == team).map(c -> c.spot).toList();
	}

	public static net.minecraft.world.level.block.Block flagBlock(int team) {
		return Goals.flag(team);
	}
}
