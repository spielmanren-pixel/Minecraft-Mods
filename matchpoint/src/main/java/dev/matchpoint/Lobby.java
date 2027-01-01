package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The island in the sky where everyone meets: before the first game, between two of them, and whoever joins later.
 * There's a tree to climb, a ring to fight in and docks to practice on, but nobody has to do any of it.
 */
final class Lobby {
	/** The size of the island, and how far the things around it reach. */
	static final int RADIUS = 34, AROUND = 40;
	/** How far the island and the two places for maps are from each other, and how much room each of those takes. */
	static final int AWAY = 256, ROOM = 127;
	/** How many pieces of the world around the middle of each are kept ready. */
	private static final int READY = 7;
	/** This far below the island nobody finds their way back alone. */
	private static final int DEEP = 16;
	private static final int BLOCKS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE;

	/** Something there is to do here, and who's at it. */
	abstract static class Fun {
		final Lobby lobby;
		final Game game;

		Fun(Lobby lobby) {
			this.lobby = lobby;
			game = lobby.game;
		}

		abstract boolean has(UUID id);

		/** Everyone's on the island now. */
		abstract void open();

		/** Its board changed. */
		void show() {
		}

		abstract void tick(ServerPlayer p, int now);

		void tick(int now) {
		}

		/** They stop, wherever they are. */
		abstract void leave(ServerPlayer p);

		/** They use what they hold. True when that was all there is to it. */
		boolean uses(ServerPlayer p, ItemStack held) {
			return false;
		}

		/** Whether they may put a block there. */
		boolean builds(ServerPlayer p, BlockPos at) {
			return false;
		}

		boolean breaks(ServerPlayer p, BlockPos at, BlockState state) {
			return false;
		}

		void lands(ServerPlayer by, Projectile what, HitResult hit) {
		}

		void swings(ServerPlayer p) {
		}

		/** Everyone leaves the island. */
		void close() {
		}
	}

	final Game game;
	/** Who opened it. */
	final UUID host;
	final ResourceKey<Level> where;
	/** Where they stood then. Maps are built above it, and next to that. */
	private final BlockPos anchor;
	/** The middle of the island, once it's there. */
	BlockPos middle;
	private List<Vec3> spots = List.of();
	final Climb climb, high;
	final Ring ring;
	final Docks docks;
	final Kickabout soccer;
	final Dropper dropper;
	final Visit visit;
	private final List<Fun> fun;
	private final Fields fields;
	final Mend mend = new Mend();
	/** Words and other things on the island that aren't blocks. */
	private final List<Entity> made = new ArrayList<>();

	Lobby(Game game, ServerPlayer host) {
		this.game = game;
		this.host = host.getUUID();
		where = host.level().dimension();
		anchor = host.blockPosition();
		climb = new Climb(this, Course.TREE);
		high = new Climb(this, Course.SKY);
		ring = new Ring(this);
		docks = new Docks(this);
		soccer = new Kickabout(this);
		dropper = new Dropper(this);
		visit = new Visit(this);
		fun = List.of(climb, high, ring, docks, soccer, dropper, visit);
		fields = new Fields(this);
	}

	/** Peace on the island, and fights that feel like they do in the game. */
	Settings quiet() {
		Settings s = new Settings(), chosen = game.menus.startSettings();
		s.tasteFrom(chosen);
		s.spectators.addAll(chosen.spectators);
		s.map = ArenaMap.LOBBY;
		s.showWatchers = false;
		s.mapSize = Settings.MapSize.CUSTOM;
		s.mapRadius = RADIUS;
		s.hunger = false;
		s.fallDamage = false;
		s.hostileMobs = false;
		s.passiveMobs = false;
		s.time = Settings.Time.DAY;
		s.weather = Settings.Weather.CLEAR;
		s.chaos = Settings.Chaos.OFF;
		return s;
	}

	/** The place the island and the maps are counted from, and how high the island is. */
	int[] corner() {
		return new int[] {anchor.getX(), anchor.getZ(), (middle != null ? middle : anchor).getY()};
	}

	// Where everything is

	BlockPos beside() {
		return anchor.offset(AWAY, 0, 0);
	}

	static boolean near(BlockPos a, BlockPos b, int far) {
		return Math.abs(a.getX() - b.getX()) <= far && Math.abs(a.getZ() - b.getZ()) <= far;
	}

	/** Where a map stands that somebody only looks at. */
	BlockPos visiting() {
		return anchor.offset(0, 0, -AWAY);
	}

	boolean onVisit(BlockPos at) {
		return near(at, visiting(), ROOM);
	}

	boolean isIsland(BlockPos at) {
		return near(at, beside(), reach);
	}

	/** How far everything that stands on the island goes from its middle. The tip of a tree can be further out than the rest. */
	private int reach = RADIUS + AROUND;

	void built(BlockPos middle, List<Vec3> spots, long[] where, BlockState[] what) {
		this.middle = middle;
		this.spots = spots;
		reach = RADIUS + AROUND;
		for (int i = 0; i < where.length; i++) {
			if (what[i].isAir()) continue;
			BlockPos at = BlockPos.of(where[i]);
			reach = Math.max(reach, Math.max(Math.abs(at.getX() - middle.getX()), Math.abs(at.getZ() - middle.getZ())));
		}
		mend.knows(where, what, this::fixed);
	}

	Vec3 spot(int i) {
		return spots.get(i % spots.size());
	}

	/** A place on the island, counted from its middle. */
	Vec3 at(double x, double y, double z) {
		return Vec3.atBottomCenterOf(middle).add(x, y, z);
	}

	BlockPos block(int x, int y, int z) {
		return middle.offset(x, y, z);
	}

	/** Where someone is, counted from the middle of the island. */
	Vec3 from(ServerPlayer p) {
		return p.position().subtract(Vec3.atBottomCenterOf(middle));
	}

	void set(BlockPos at, String block) {
		game.arenaLevel().setBlock(at, MapBuilder.state(block), BLOCKS);
	}

	// Places for maps

	/** Which of the two places a map is on now. */
	private int place = 1;
	/** What comes as soon as there's room for it. */
	private Runnable next;
	/** That one is in the world itself, and not on a map. */
	private boolean outside, turned;

	/** Where the next map goes. */
	BlockPos stage() {
		return anchor.offset(0, 0, outside ? 0 : place * AWAY);
	}

	/** The other one. That's where the next map is built while everyone's still here. */
	BlockPos spare() {
		return anchor.offset(0, 0, (1 - place) * AWAY);
	}

	/** The next map stands on the other place already. What's on the last one is cleared away while they play. */
	void turn() {
		place = 1 - place;
		outside = false;
		BlockPos to = stage();
		tidy(at -> near(at, to, ROOM));
	}

	/** How far down the maps on the two places ever went, and the ones somebody looked at. */
	private final int[] lowest = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE};

	/** The two places for games, and the one for looking around. */
	private BlockPos place(int i) {
		return i == 2 ? visiting() : anchor.offset(0, 0, i * AWAY);
	}

	/** Whether a game was played in the world itself since everything was cleared away the last time, and whether that's being cleared away. */
	private boolean wild, clearsAll;

	/** A map is going up here, and that's the lowest it goes. */
	void stands(BlockPos center, int low) {
		for (int i = 0; i < 3; i++) if (near(center, place(i), 8)) lowest[i] = Math.min(lowest[i], low);
	}

	/**
	 * Clears away what the games left behind, except where this says to keep it. The land far below a map isn't a part of
	 * that: water flows there, sand falls and leaves wither all by themselves, and putting that back would never end.
	 */
	void tidy(java.util.function.Predicate<BlockPos> keep) {
		clearsAll = wild || clearsAll && game.journal().tidying();
		wild = false;
		boolean all = clearsAll;
		int[] low = lowest.clone();
		game.journal().startTidying(game.server.getLevel(where), at -> isIsland(at) || visit.stays(at) || keep.test(at) || !all && isLand(at, low));
	}

	private boolean isLand(BlockPos at, int[] low) {
		for (int i = 0; i < 3; i++) if (near(at, place(i), ROOM)) return at.getY() < low[i];
		return at.getY() < Math.min(low[0], Math.min(low[1], low[2]));
	}

	boolean onSpare(BlockPos at) {
		return near(at, spare(), ROOM);
	}

	/** Runs this as soon as there's a clean place for it. The last map is cleared away meanwhile, also while they play already. */
	void onto(boolean outside, Runnable then) {
		this.outside = outside;
		next = then;
		turned = false;
	}

	/** Nothing starts any more. */
	void callOff() {
		next = null;
		outside = false;
	}

	/** Something is about to start. */
	boolean starting() {
		return next != null;
	}

	void hold() {
		ServerLevel level = game.server.getLevel(where);
		if (level == null) return;
		// So nobody waits for them when they get there.
		keep(level, beside());
		if (middle != null && (game.phase() == Phase.LOBBY || game.phase() == Phase.ENDED || game.buildsNext() || game.journal().tidying())) for (int i = 0; i < 2; i++) keep(level, anchor.offset(0, 0, i * AWAY));
		if (visit.wants()) keep(level, visiting());
		if (middle != null && game.phase() != Phase.BUILDING) mend.tick(level);
		if (next == null) return;
		if (!turned) {
			if (game.journal().tidying()) return;
			turned = true;
			place = outside ? 0 : 1 - place;
			BlockPos to = stage();
			tidy(at -> !outside && near(at, to, ROOM));
		}
		if (outside && game.journal().tidying()) return;
		if (outside) wild = true;
		Runnable go = next;
		next = null;
		go.run();
	}

	/** Everyone is away for a while. All of it stays, so it's there at once when they come back. */
	void stay() {
		ServerLevel level = game.server.getLevel(where);
		if (level == null || middle == null) return;
		keep(level, beside());
		for (int i = 0; i < 2; i++) keep(level, anchor.offset(0, 0, i * AWAY));
	}

	private static void keep(ServerLevel level, BlockPos at) {
		level.getChunkSource().addTicketWithRadius(TicketType.UNKNOWN, new ChunkPos(at.getX() >> 4, at.getZ() >> 4), READY);
	}

	/** Whether the piece of the world it goes on is there already, so it can appear at once. */
	boolean arrives() {
		return ready(beside());
	}

	boolean ready(BlockPos to) {
		ServerLevel level = game.server.getLevel(where);
		for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) if (level.getChunkSource().getChunkNow((to.getX() >> 4) + x, (to.getZ() >> 4) + z) == null) return false;
		return true;
	}

	/** Whether that part of the island always stays the way it is. The dropper's floors, and what people hit or break at the docks, don't. */
	boolean fixed(BlockPos at) {
		int x = at.getX() - middle.getX(), y = at.getY() - middle.getY(), z = at.getZ() - middle.getZ();
		for (int[] target : Lane.TARGETS) if (target[0] == x && target[1] == y && target[2] == z) return false;
		return !(y < 0 && Math.hypot(x - Well.X, z - Well.Z) <= Well.WIDE) && !(y >= 0 && y <= 2 && Math.abs(z - Lane.BEDS.z) <= 2 && java.util.Arrays.stream(Lane.ISLES).anyMatch(isle -> Math.abs(x - isle) <= 3));
	}

	// On the island

	/** Everyone just arrived. */
	void open() {
		clean();
		fun.forEach(Fun::open);
	}

	/** They all leave for a game. */
	void leave() {
		for (ServerPlayer p : List.copyOf(game.server.getPlayerList().getPlayers())) stop(p);
		clean();
	}

	private static final String CROWD = "matchpoint_lobby";

	/** Nobody pushes anyone off a branch here, or over the edge of a dock. The pit is for pushing. */
	private void apart(List<ServerPlayer> all) {
		var board = game.server.getScoreboard();
		var crowd = board.getPlayerTeam(CROWD);
		if (crowd == null) {
			crowd = board.addPlayerTeam(CROWD);
			crowd.setCollisionRule(net.minecraft.world.scores.Team.CollisionRule.NEVER);
			crowd.setSeeFriendlyInvisibles(false);
		}
		for (ServerPlayer p : all) {
			boolean fights = at(p) == ring, in = board.getPlayersTeam(p.getScoreboardName()) == crowd;
			if (fights && in) board.removePlayerFromTeam(p.getScoreboardName(), crowd);
			else if (!fights && !in) board.addPlayerToTeam(p.getScoreboardName(), crowd);
		}
	}

	private void clean() {
		var crowd = game.server.getScoreboard().getPlayerTeam(CROWD);
		if (crowd != null) game.server.getScoreboard().removePlayerTeam(crowd);
		fun.forEach(Fun::close);
		made.forEach(Displays::remove);
		made.clear();
		fields.clean();
	}

	Entity keep(Entity thing) {
		made.add(thing);
		return thing;
	}

	/** Words in the air, instead of the ones that were there. */
	Entity words(Entity old, Vec3 at, Component text, float size) {
		if (old != null && !old.isRemoved()) {
			Displays.say(old, text);
			return old;
		}
		return keep(Displays.text(game.arenaLevel(), at, text, size));
	}

	/** A name, and the best there are under it. */
	Component board(String title, String what, int most) {
		boolean time = Records.low(what);
		MutableComponent text = Component.literal(title).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD);
		int i = 0;
		for (Records.Best best : game.online.best(what, most)) text.append(Component.literal("\n" + (most > 1 ? ++i + ". " : "") + best.name + "  ").withStyle(s -> s.withColor(ChatFormatting.GRAY).withBold(false)))
			.append(Component.literal(time ? time(best.value) : "" + best.value).withStyle(s -> s.withColor(ChatFormatting.GOLD).withBold(false)));
		return text;
	}

	/** Such as "0:43.25". */
	static String time(int ticks) {
		return ticks / 1200 + ":" + String.format(java.util.Locale.ROOT, "%02d.%02d", ticks / 20 % 60, ticks % 20 * 5);
	}

	/** Writes it down when it's the best they ever did. What the owner does to try things out isn't. */
	boolean keeps(ServerPlayer p, String what, int value) {
		return !Bots.is(p) && !game.testing.tries(p) && game.records.best(what, p.getStringUUID(), p.getPlainTextName(), value);
	}

	/** Someone did well. Says so to them, and to everyone when nobody here did better. */
	void done(ServerPlayer p, String what, String title, int value, boolean time) {
		String id = p.getStringUUID(), says = time ? time(value) : "" + value;
		List<Records.Best> before = Bots.is(p) ? List.of() : game.records.top(what, 1);
		boolean mine = keeps(p, what, value);
		boolean first = mine && !before.isEmpty() && (time ? value < before.getFirst().value : value > before.getFirst().value);
		game.flash(p, Component.literal(says).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD).append(Component.literal(game.testing.tries(p) ? "  Test mode" : mine && time ? "  Your best time" : "").withStyle(s -> s.withColor(game.testing.tries(p) ? ChatFormatting.GRAY : ChatFormatting.GREEN).withBold(false))));
		Game.soundFor(p, mine ? SoundEvents.PLAYER_LEVELUP : SoundEvents.EXPERIENCE_ORB_PICKUP, 1);
		if (first) game.broadcast(Component.literal(p.getPlainTextName() + " has the best " + (time ? "time" : "streak") + " in " + title + ": " + says).withStyle(ChatFormatting.GRAY));
	}

	/** The boards say what's true now. */
	void boards() {
		for (Fun f : fun) f.show();
	}

	/** What they're doing here, or null. */
	Fun at(ServerPlayer p) {
		for (Fun f : fun) if (f.has(p.getUUID())) return f;
		return null;
	}

	/** Whatever they were doing, they're just walking around now. */
	void stop(ServerPlayer p) {
		Fun f = at(p);
		if (f != null) f.leave(p);
	}

	/** Nothing in their hands but the menu. */
	void carry(ServerPlayer p) {
		if (Bots.is(p)) return;
		p.getInventory().clearContent();
		p.getInventory().setItem(0, Goals.mark(Play.tool(Items.NETHER_STAR, "Menu", ChatFormatting.WHITE), "menu"));
		p.inventoryMenu.broadcastChanges();
	}

	/** Out of whatever it is they're in. */
	static ItemStack door() {
		return Goals.mark(Play.tool(Items.OAK_DOOR, "Leave", ChatFormatting.RED), "leave");
	}

	/** Back at the start of the island, or wherever this says. */
	void put(ServerPlayer p, Vec3 to, Vec3 looksAt) {
		game.moveTo(p, to, Game.yawTowards(to, looksAt));
		p.resetFallDistance();
	}

	/** Nobody has to climb back up. */
	void catchFallers() {
		List<ServerPlayer> all = game.server.getPlayerList().getPlayers();
		for (int i = 0; i < all.size(); i++) {
			ServerPlayer p = all.get(i);
			if (p.isSpectator() || p.getY() > middle.getY() - DEEP || !isIsland(p.blockPosition()) || game.phase() == Phase.LOBBY && dropper.falls(p)) continue;
			stop(p);
			put(p, spot(i), Vec3.atBottomCenterOf(middle));
			Game.soundFor(p, SoundEvents.PLAYER_TELEPORT, 1.2f);
		}
	}

	void tick() {
		int now = game.clock;
		List<ServerPlayer> all = List.copyOf(game.server.getPlayerList().getPlayers());
		for (int i = 0; i < all.size(); i++) {
			ServerPlayer p = all.get(i);
			if (ring.down(p)) continue;
			if (p.isDeadOrDying() || p.isSpectator() && (game.owner().watched() == null || !game.mayControl(p))) game.enterIsland(p, i);
		}
		fun.forEach(f -> f.tick(now));
		for (ServerPlayer p : all) {
			if (p.isRemoved() || p.isSpectator()) continue;
			Fun busy = at(p);
			if (busy != null) busy.tick(p, now);
			else for (Fun f : fun) {
				f.tick(p, now);
				if (f.has(p.getUUID())) break;
			}
			if (now % 10 == 0) p.getFoodData().setFoodLevel(20);
			if (now % 10 == 0 && at(p) == null && (p.getInventory().getItem(0).isEmpty() || !Goals.marked(p.getInventory().getItem(0), "menu"))) carry(p);
		}
		catchFallers();
		fountain(all, now);
		if (now % 20 == 5) apart(all);
		if (now % 10 == 4) fields.tick();
		if (now % 40 == 20 && next == null) game.bots.fill(game.menus.startSettings());
	}

	/** What the fountain sounds like from close by. Whoever has the mod sees their own water in it, and the others get splashes. */
	private void fountain(List<ServerPlayer> all, int now) {
		Vec3 top = at(0, 4.1, LobbyMap.SQUARE_Z);
		for (ServerPlayer p : all) {
			double far = p.position().distanceTo(top);
			if (now % 50 == 0 && far < 15 && !Game.QUIET.contains(p.getUUID())) p.connection.send(new ClientboundSoundPacket(Holder.direct(SoundEvents.WATER_AMBIENT), SoundSource.AMBIENT, top.x, top.y - 2, top.z, 0.35f, 1.1f, game.random().nextLong()));
			if (now % 2 != 0 || far > 40 || ServerPlayNetworking.canSend(p, Net.StateMessage.TYPE)) continue;
			game.arenaLevel().sendParticles(p, ParticleTypes.SPLASH, false, false, top.x, top.y, top.z, 14, 0.25, 0.1, 0.25, 0.4);
			double a = now * 0.13;
			for (int i = 0; i < 4; i++) game.arenaLevel().sendParticles(p, ParticleTypes.FALLING_WATER, false, false, top.x + Math.cos(a + i * Math.PI / 2) * 2.7, top.y - 1.6, top.z + Math.sin(a + i * Math.PI / 2) * 2.7, 3, 0.35, 0.05, 0.35, 0);
		}
	}

	// What they do

	boolean uses(ServerPlayer p, ItemStack held) {
		if (Goals.marked(held, "menu")) {
			if (!game.openPanel(p, "home")) game.menus.open(p);
			return true;
		}
		Fun f = at(p);
		if (f == null) return false;
		if (!Goals.marked(held, "leave")) return f.uses(p, held);
		f.leave(p);
		return true;
	}

	/** They use what they hold on a block, or put it down at a spot. */
	Boolean usesOn(ServerPlayer p, ItemStack held, BlockPos on, BlockPos at) {
		// Doors open for everyone. Nobody eats the cakes, sleeps in the beds or goes through the chests.
		if (p.level().getBlockState(on).is(net.minecraft.tags.BlockTags.DOORS)) return null;
		if (Goals.marked(held, "menu") || Goals.marked(held, "leave")) return uses(p, held);
		Fun f = at(p);
		if (f == null) return Boolean.FALSE;
		if (!(held.getItem() instanceof net.minecraft.world.item.BlockItem)) return null;
		return f.builds(p, at) ? null : Boolean.FALSE;
	}

	boolean breaks(ServerPlayer p, BlockPos at, BlockState state) {
		Fun f = at(p);
		return f != null && f.breaks(p, at, state);
	}

	void lands(Projectile what, HitResult hit) {
		if (what.getOwner() instanceof ServerPlayer by && at(by) != null) at(by).lands(by, what, hit);
	}

	void swings(ServerPlayer p) {
		if (at(p) != null) at(p).swings(p);
	}

	/** Nothing hurts here, except in the ring. */
	boolean hurts(ServerPlayer victim, DamageSource source) {
		return source.is(DamageTypes.GENERIC_KILL) || source.getEntity() instanceof ServerPlayer by && ring.hurts(victim, by);
	}
}
