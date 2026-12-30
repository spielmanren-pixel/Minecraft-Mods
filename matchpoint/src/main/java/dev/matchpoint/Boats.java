package dev.matchpoint;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Boats on ice, a few laps, and boxes with something nasty in them. */
final class Boats extends Arcade {
	/** Blocks from the middle to the wall around everything. */
	static final int RADIUS = 60;
	/** Half as wide as the track. */
	static final double WIDE = 5.5;
	private static final List<String> WOOD = List.of("oak", "spruce", "birch", "jungle", "acacia", "cherry", "dark_oak", "mangrove", "pale_oak");
	/** Where the boxes stand, as a part of a lap. */
	private static final double[] BOXES = {0.14, 0.33, 0.5, 0.68, 0.86};

	private enum Power {
		TURBO("Turbo", Items.FIREWORK_ROCKET, "A big push"), BALL("Snowball", Items.SNOWBALL, "Stops whoever is ahead of you"), FOG("Ink", Items.INK_SAC, "Everyone ahead sees nothing"),
		SLIME("Slime", Items.SLIME_BALL, "Leave it behind you"), STAR("Star", Items.NETHER_STAR, "Fast, and nothing stops you");

		final String label, about;
		final Item item;

		Power(String label, Item item, String about) {
			this.label = label;
			this.item = item;
			this.about = about;
		}
	}

	private static final class Racer {
		Entity boat;
		/** How far around, in full turns, since the start. */
		double turns, angle;
		int lap = 1, lapAt, bestLap;
		int place, doneAt;
		Power has;
		boolean pressed;
		int starUntil, stopUntil, pushUntil, wrongSince;
		double lane;
	}

	private static final class Box {
		Vec3 at;
		Entity shown, sign;
		int backAt;
	}

	private record Trap(Vec3 at, Entity shown, UUID by, int since) {
	}

	private final Map<UUID, Racer> racers = new HashMap<>();
	private final List<Box> boxes = new ArrayList<>();
	private final List<Trap> traps = new ArrayList<>();
	private final List<UUID> done = new ArrayList<>();
	private int closesAt, places;

	Boats(Game game) {
		super(game);
	}

	@Override
	void settle(Settings s) {
		super.settle(s);
		s.pvp = false;
		s.killFeed = false;
	}

	@Override
	int radius(int players) {
		return RADIUS;
	}

	@Override
	String subtitle() {
		return settings().raceLaps + (settings().raceLaps == 1 ? " lap" : " laps") + ". SPACE uses what's in your box";
	}

	// The track. It goes around the middle, so how far someone is, is simply which way they are from there.

	/** Blocks from the middle to the middle of the track, this way. */
	static double out(double angle) {
		return RADIUS * (0.655 + 0.135 * Math.cos(3 * angle + 0.6) + 0.055 * Math.cos(2 * angle - 0.9));
	}

	static double[] track(double angle, double aside) {
		// Aside is measured across the track, not towards the middle, so it's as wide in a bend.
		double[] way = way(angle);
		return new double[] {Math.cos(angle) * out(angle) + way[1] * aside, Math.sin(angle) * out(angle) - way[0] * aside};
	}

	/** Which way the track goes there, one block long. */
	static double[] way(double angle) {
		double e = 0.01, x = Math.cos(angle + e) * out(angle + e) - Math.cos(angle - e) * out(angle - e), z = Math.sin(angle + e) * out(angle + e) - Math.sin(angle - e) * out(angle - e), l = Math.hypot(x, z);
		return new double[] {x / l, z / l};
	}

	/** Everyone's spot behind the line, two by two. */
	static int[] grid(int i) {
		double back = 3.5 + (i / 3) * 3.6, angle = -back / out(0);
		double[] at = track(angle, (i % 3 - 1) * 3.2);
		return new int[] {(int) Math.round(at[0]), (int) Math.round(at[1])};
	}

	private Vec3 at(double angle, double aside, double up) {
		double[] at = track(angle, aside);
		return middle().add(at[0], up, at[1]);
	}

	private double angleOf(Vec3 at) {
		return Math.atan2(at.z - middle().z, at.x - middle().x);
	}

	@Override
	void start() {
		int i = 0;
		for (Contestant c : game.contestants.values()) if (game.player(c) != null) {
			Racer r = racers.computeIfAbsent(c.id, id -> new Racer());
			r.angle = angleOf(game.player(c).position());
			// Everyone starts behind the line, so the first time over it isn't a lap yet.
			r.turns = r.angle / Math.TAU;
			r.lane = (i++ % 3 - 1) * 2.2;
			seat(c, game.player(c), r);
		}
		for (double part : BOXES) for (int aside = -1; aside <= 1; aside++) {
			Box box = new Box();
			box.at = at(part * Math.TAU, aside * 3.2, 0);
			boxes.add(box);
			show(box);
		}
		game.sound(SoundEvents.NOTE_BLOCK_PLING.value(), 2);
	}

	private void show(Box box) {
		box.shown = Displays.block(game.arenaLevel(), box.at.add(0, 0.55, 0), block("yellow_stained_glass").defaultBlockState(), 1.1f);
		box.sign = Displays.text(game.arenaLevel(), box.at.add(0, 0.8, 0), Component.literal("?").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), 2.4f);
		box.backAt = 0;
	}

	private void seat(Contestant c, ServerPlayer p, Racer r) {
		if (r.boat != null && r.boat.isAlive()) {
			p.startRiding(r.boat, true, true);
			return;
		}
		int wood = Math.floorMod(new ArrayList<>(game.contestants.keySet()).indexOf(c.id), WOOD.size());
		r.boat = Displays.boat(game.arenaLevel(), new Vec3(p.getX(), middle().y + 0.1, p.getZ()), looks(p.position()), WOOD.get(wood));
		if (r.boat == null) return;
		// They may have looked around while they waited. Now it's eyes on the road.
		game.moveTo(p, p.position(), r.boat.getYRot());
		p.startRiding(r.boat, true, true);
	}

	/** Along the track, not at the hill in the middle of it. */
	@Override
	Float looks(Vec3 from) {
		double[] way = way(angleOf(from));
		return (float) Math.toDegrees(Math.atan2(-way[0], way[1]));
	}

	@Override
	Vec3 startAt(Contestant c) {
		int[] spot = grid(new ArrayList<>(game.contestants.keySet()).indexOf(c.id));
		return middle().add(spot[0], 0, spot[1]);
	}

	@Override
	void equip(Contestant c, ServerPlayer p) {
		empty(p);
	}

	@Override
	void joined(Contestant c, ServerPlayer p) {
		if (racers.containsKey(c.id)) return;
		Racer r = new Racer();
		racers.put(c.id, r);
		Vec3 at = at(-0.1, 0, 0);
		game.moveTo(p, at, 0);
		r.angle = angleOf(at);
		r.turns = r.angle / Math.TAU;
		seat(c, p, r);
	}

	@Override
	Vec3 backAt(Contestant c) {
		Racer r = racers.get(c.id);
		return r == null ? at(-0.1, 0, 0) : at(r.angle, 0, 0.2);
	}

	@Override
	boolean decides() {
		return true;
	}

	@Override
	Boolean comesBack(Contestant c) {
		return true;
	}

	@Override
	void tick() {
		super.tick();
		ServerLevel level = game.arenaLevel();
		for (Contestant c : game.fighters()) {
			Racer r = racers.get(c.id);
			if (r != null) drives(level, c, game.player(c), r);
		}
		if (every(5)) order();
		for (Box box : boxes) if (box.backAt > 0 && game.clock >= box.backAt) show(box);
		if (every(2)) for (Box box : boxes) if (box.shown != null) box.shown.setYRot(game.clock * 6 % 360);
		if (closesAt > 0 && game.clock >= closesAt || !done.isEmpty() && done.size() >= game.fighters().size()) game.champion(game.contestants.get(done.getFirst()).side());
		else if (closesAt > 0 && (closesAt - game.clock) % 100 == 0 && closesAt - game.clock <= 200) game.headsUp((closesAt - game.clock) / 20 + " seconds to finish");
	}

	private void drives(ServerLevel level, Contestant c, ServerPlayer p, Racer r) {
		// Getting out isn't an option.
		if (p.getVehicle() != r.boat || r.boat == null || !r.boat.isAlive()) {
			seat(c, p, r);
			return;
		}
		Vec3 at = r.boat.position();
		double now = angleOf(at), step = Mth.wrapDegrees(Math.toDegrees(now - r.angle)) / 360;
		r.angle = now;
		r.turns += step;
		// Slipped through somewhere: back on the track.
		double off = Math.hypot(at.x - middle().x, at.z - middle().z) - out(now);
		if (Math.abs(off) > WIDE * 2 + 3 || at.y < middle().y - 2) {
			place(c, p, r, at(now, 0, 0.2));
			return;
		}
		if (r.place > 0) return;
		int lap = Math.max(1, (int) Math.floor(r.turns) + 1);
		if (lap > r.lap) {
			int took = game.clock - r.lapAt;
			if (r.lapAt > 0 || r.lap == 1) r.bestLap = r.bestLap == 0 ? took : Math.min(r.bestLap, took);
			r.lapAt = game.clock;
			r.lap = lap;
			if (lap > settings().raceLaps) {
				finishes(c, p, r);
				return;
			}
			game.titleFor(p, Component.literal(lap == settings().raceLaps ? "Last lap!" : "Lap " + lap + " of " + settings().raceLaps).withStyle(lap == settings().raceLaps ? ChatFormatting.GOLD : ChatFormatting.AQUA, ChatFormatting.BOLD), Component.literal(time(took)).withStyle(ChatFormatting.GRAY), 25);
			Game.soundFor(p, SoundEvents.NOTE_BLOCK_PLING.value(), lap == settings().raceLaps ? 2 : 1.4f);
		}
		if (step < -0.0004) {
			if (++r.wrongSince == 25) game.titleFor(p, Component.empty(), Component.literal("Wrong way!").withStyle(ChatFormatting.RED), 25);
		} else if (step > 0.0004) r.wrongSince = 0;
		if (r.starUntil > game.clock) level.sendParticles(ParticleTypes.END_ROD, at.x, at.y + 0.4, at.z, 2, 0.4, 0.2, 0.4, 0.02);
		if (r.stopUntil > game.clock) {
			drive(p, r, Vec3.ZERO);
			return;
		}
		boxes(c, p, r, at);
		traps(c, p, r, at);
		boolean press = p.getLastClientInput().jump();
		if (press && !r.pressed && r.has != null) use(c, p, r);
		r.pressed = press;
		if (every(10)) tell(c, p, r);
	}

	/** Whoever sits in a boat steers it, so their game has to hear about a push. */
	private void drive(ServerPlayer p, Racer r, Vec3 goes) {
		r.boat.setDeltaMovement(goes);
		p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(r.boat));
	}

	private void place(Contestant c, ServerPlayer p, Racer r, Vec3 at) {
		Displays.remove(r.boat);
		r.boat = null;
		game.moveTo(p, at, p.getYRot());
		seat(c, p, r);
	}

	private void tell(Contestant c, ServerPlayer p, Racer r) {
		int place = 1 + (int) racers.entrySet().stream().filter(e -> e.getValue() != r && (e.getValue().place > 0 || e.getValue().turns > r.turns)).count();
		game.steady(p, Component.literal(nth(place)).withStyle(place == 1 ? ChatFormatting.GOLD : ChatFormatting.WHITE, ChatFormatting.BOLD).append(Component.literal("  -  lap " + Math.min(r.lap, settings().raceLaps) + " of " + settings().raceLaps).withStyle(ChatFormatting.GRAY))
			.append(r.has == null ? Component.empty() : Component.literal("  -  SPACE: " + r.has.label).withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD)));
	}

	static String nth(int n) {
		return n + (n % 100 / 10 == 1 ? "th" : n % 10 == 1 ? "st" : n % 10 == 2 ? "nd" : n % 10 == 3 ? "rd" : "th");
	}

	static String time(int ticks) {
		return ticks / 20 / 60 > 0 ? ticks / 20 / 60 + ":" + String.format(java.util.Locale.ROOT, "%05.2f", ticks % 1200 / 20.0) : String.format(java.util.Locale.ROOT, "%.2f seconds", ticks / 20.0);
	}

	private void order() {
		if (every(20)) game.showBoard();
	}

	private void boxes(Contestant c, ServerPlayer p, Racer r, Vec3 at) {
		for (Box box : boxes) {
			if (box.backAt > 0 || at.distanceToSqr(box.at) > 2.9) continue;
			Displays.remove(box.shown);
			Displays.remove(box.sign);
			box.backAt = game.clock + 80;
			p.level().sendParticles(ParticleTypes.FIREWORK, box.at.x, box.at.y + 1, box.at.z, 12, 0.3, 0.3, 0.3, 0.1);
			noise(box.at, "entity.item.pickup", 1, 0.7f);
			if (r.has != null) return;
			// The further back, the better.
			int ahead = (int) racers.values().stream().filter(o -> o != r && (o.place > 0 || o.turns > r.turns)).count(), all = Math.max(1, racers.size() - 1), roll = game.random().nextInt(100) + (int) (45.0 * ahead / all);
			r.has = ahead == 0 ? roll < 55 ? Power.SLIME : Power.TURBO : roll < 35 ? Power.SLIME : roll < 70 ? Power.TURBO : roll < 95 ? Power.BALL : roll < 115 ? Power.FOG : Power.STAR;
			for (int i = 0; i < 9; i++) put(p, i, tool(r.has.item, r.has.label + ": press SPACE", ChatFormatting.LIGHT_PURPLE));
			Game.soundFor(p, SoundEvents.NOTE_BLOCK_BELL.value(), 1.6f);
			tell(c, p, r);
			return;
		}
	}

	private void traps(Contestant c, ServerPlayer p, Racer r, Vec3 at) {
		for (Trap t : List.copyOf(traps)) {
			if (game.clock - t.since < (t.by.equals(c.id) ? 30 : 4) || at.distanceToSqr(t.at) > 2.4) continue;
			traps.remove(t);
			Displays.remove(t.shown);
			Contestant by = game.contestants.get(t.by);
			stop(c, p, r, by == null || by == c ? "Your own slime" : by.name + "'s slime");
			return;
		}
	}

	private void stop(Contestant c, ServerPlayer p, Racer r, String what) {
		if (r.starUntil > game.clock) return;
		r.stopUntil = game.clock + 22;
		drive(p, r, Vec3.ZERO);
		noise(r.boat.position(), "entity.slime.squish", 1, 0.8f);
		p.level().sendParticles(ParticleTypes.ITEM_SLIME, r.boat.getX(), r.boat.getY() + 0.5, r.boat.getZ(), 20, 0.6, 0.4, 0.6, 0.1);
		game.titleFor(p, Component.empty(), Component.literal(what + "!").withStyle(ChatFormatting.RED), 20);
	}

	private void use(Contestant c, ServerPlayer p, Racer r) {
		Power power = r.has;
		r.has = null;
		empty(p);
		double[] way = way(r.angle);
		Vec3 along = new Vec3(way[0], 0, way[1]);
		switch (power) {
			case TURBO -> push(p, r, along, 2.1, "entity.firework_rocket.launch");
			case STAR -> {
				r.starUntil = game.clock + 90;
				push(p, r, along, 2.4, "entity.player.levelup");
				later(30, () -> push(p, r, null, 2.2, "entity.player.levelup"));
				later(60, () -> push(p, r, null, 2.2, "entity.player.levelup"));
			}
			case SLIME -> {
				Vec3 at = r.boat.position().subtract(along.scale(2.4));
				Entity shown = Displays.block(game.arenaLevel(), new Vec3(at.x, middle().y, at.z), Blocks.SLIME_BLOCK.defaultBlockState(), 0.9f);
				traps.add(new Trap(new Vec3(at.x, middle().y, at.z), shown, c.id, game.clock));
				if (traps.size() > 24) Displays.remove(traps.removeFirst().shown);
				noise(at, "entity.slime.jump", 1, 0.9f);
			}
			case FOG -> {
				noise(p.position(), "entity.squid.squirt", 1, 1);
				for (Contestant o : game.fighters()) {
					Racer other = racers.get(o.id);
					if (other == null || o == c || other.turns < r.turns || other.starUntil > game.clock || other.place > 0) continue;
					ServerPlayer q = game.player(o);
					q.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60, 0, false, false));
					game.titleFor(q, Component.empty(), Component.literal(c.name + " threw ink!").withStyle(ChatFormatting.DARK_PURPLE), 30);
				}
			}
			case BALL -> {
				Contestant next = game.fighters().stream().filter(o -> o != c && racers.get(o.id) != null && racers.get(o.id).place == 0 && racers.get(o.id).turns > r.turns).min(java.util.Comparator.comparingDouble(o -> racers.get(o.id).turns)).orElse(null);
				if (next == null) {
					push(p, r, along, 1.7, "entity.snowball.throw");
					return;
				}
				ServerPlayer q = game.player(next);
				noise(p.position(), "entity.snowball.throw", 1, 0.6f);
				game.titleFor(q, Component.empty(), Component.literal("Snowball behind you!").withStyle(ChatFormatting.AQUA), 20);
				Game.soundFor(q, SoundEvents.NOTE_BLOCK_HAT.value(), 2);
				flies(next, p.position().add(0, 1, 0), c, 0);
			}
		}
	}

	/** After the one ahead, faster than any boat. */
	private void flies(Contestant to, Vec3 at, Contestant by, int steps) {
		ServerPlayer q = game.player(to);
		Racer r = racers.get(to.id);
		if (q == null || r == null || r.boat == null || steps > 90) return;
		Vec3 way = q.position().add(0, 0.6, 0).subtract(at);
		game.arenaLevel().sendParticles(ParticleTypes.SNOWFLAKE, at.x, at.y, at.z, 6, 0.15, 0.15, 0.15, 0);
		if (way.length() < 3) {
			stop(to, q, r, by.name + "'s snowball");
			ServerPlayer p = game.player(by);
			if (p != null) Game.soundFor(p, SoundEvents.ARROW_HIT_PLAYER, 1);
			return;
		}
		later(1, () -> flies(to, at.add(way.normalize().scale(2.8)), by, steps + 1));
	}

	private void push(ServerPlayer p, Racer r, Vec3 along, double speed, String sound) {
		if (r.boat == null || r.place > 0) return;
		Vec3 now = along;
		if (now == null) {
			double[] way = way(r.angle);
			now = new Vec3(way[0], 0, way[1]);
		}
		// The way the boat looks, unless it looks backwards.
		float yaw = r.boat.getYRot() * Mth.DEG_TO_RAD;
		Vec3 looks = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
		r.pushUntil = game.clock + 25;
		double straight = looks.dot(now);
		// Someone who's stuck against the wall goes along it instead of into it.
		drive(p, r, (straight > 0.85 ? looks : straight > 0 ? looks.add(now.scale(1.6)).normalize() : now).scale(speed));
		noise(p.position(), sound, 1, 1);
		p.level().sendParticles(ParticleTypes.CLOUD, r.boat.getX(), r.boat.getY() + 0.3, r.boat.getZ(), 14, 0.4, 0.1, 0.4, 0.05);
	}

	private void finishes(Contestant c, ServerPlayer p, Racer r) {
		r.place = ++places;
		r.doneAt = game.clock;
		r.has = null;
		empty(p);
		done.add(c.id);
		game.titleFor(p, Component.literal(nth(r.place) + (r.place == 1 ? "!" : " place")).withStyle(r.place == 1 ? ChatFormatting.GOLD : ChatFormatting.WHITE, ChatFormatting.BOLD), Component.literal(time(game.clock)).withStyle(ChatFormatting.GRAY), 60);
		game.broadcast(Component.empty().append(named(c)).append(Component.literal(r.place == 1 ? " wins the race in " : " is " + nth(r.place) + " in ").withStyle(ChatFormatting.GRAY)).append(Component.literal(time(game.clock)).withStyle(ChatFormatting.WHITE)));
		game.fireworks(p.level(), p.position(), r.place == 1 ? 3 : 1);
		game.sound(SoundEvents.PLAYER_LEVELUP, r.place == 1 ? 1 : 1.4f);
		if (r.place == 1) {
			closesAt = game.clock + 500;
			if (game.fighters().size() > 1) game.headsUp("25 seconds for everyone else");
		}
	}

	/** Follows the track, a bit to its own side, slower in the bends. Those who are far ahead take it easy. */
	@Override
	boolean bot(Brain b) {
		Racer r = racers.get(b.id);
		if (r == null || r.boat == null || r.stopUntil > game.clock) return true;
		if (r.has != null && b.random.nextInt(50) == 0) use(b.c, b.me, r);
		// Straight for a box when it has nothing yet.
		double lane = r.lane + Math.sin(b.now * 0.013 + b.id.hashCode()) * 1.3;
		double ahead = r.angle + 7.5 / out(r.angle);
		for (Trap t : traps) if (t.at.distanceTo(b.me.position()) < 14 && b.level > 0 && Math.abs(Mth.wrapDegrees(Math.toDegrees(angleOf(t.at) - r.angle))) < 25 && t.at.distanceTo(at(angleOf(t.at), lane, 0)) < 1.8) lane += lane > 0 ? -2.6 : 2.6;
		Vec3 to = at(ahead, lane, 0), way = to.subtract(r.boat.position()).multiply(1, 0, 1).normalize(), goes = r.boat.getDeltaMovement();
		double best = racers.entrySet().stream().filter(e -> !Bots.is(e.getKey())).mapToDouble(e -> e.getValue().turns).max().orElse(r.turns);
		double[] here = way(r.angle), later = way(r.angle + 12 / out(r.angle));
		double bend = 1 - Math.clamp(here[0] * later[0] + here[1] * later[1], 0, 1);
		double top = (0.98 + b.level * 0.14) * (1 - bend * 0.55) * (1 + Math.clamp((best - r.turns) * 0.5, -0.14, 0.16));
		if (r.place > 0) top = 0.6;
		if (game.clock < r.pushUntil) top = 1.9;
		double speed = Math.min(top, Math.hypot(goes.x, goes.z) + 0.055);
		Vec3 now = goes.multiply(1, 0, 1).scale(0.55).add(way.scale(speed * 0.5));
		now = now.lengthSqr() < 1e-4 ? way.scale(speed) : now.normalize().scale(speed);
		r.boat.setDeltaMovement(now.x, goes.y, now.z);
		float yaw = (float) Math.toDegrees(Math.atan2(-now.x, now.z));
		r.boat.setYRot(Mth.approachDegrees(r.boat.getYRot(), yaw, 14));
		b.me.setYRot(r.boat.getYRot());
		b.me.setYHeadRot(r.boat.getYRot());
		return true;
	}

	@Override
	Optional<Object> timeUp() {
		if (!done.isEmpty()) return Optional.of(game.contestants.get(done.getFirst()).side());
		return racers.entrySet().stream().filter(e -> game.contestants.get(e.getKey()) != null).max(java.util.Comparator.comparingDouble(e -> e.getValue().turns)).map(e -> game.contestants.get(e.getKey()).side());
	}

	@Override
	Long rank(Contestant c) {
		Racer r = racers.get(c.id);
		return r == null ? 0L : r.place > 0 ? 1_000_000_000L - r.place : (long) (Math.max(0, r.turns) * 1000);
	}

	@Override
	String barText() {
		Contestant first = racers.entrySet().stream().filter(e -> game.contestants.get(e.getKey()) != null).max(java.util.Comparator.comparingDouble(e -> e.getValue().place > 0 ? 1000 - e.getValue().place : e.getValue().turns)).map(e -> game.contestants.get(e.getKey())).orElse(null);
		return first == null ? "Go!" : closesAt > 0 ? game.contestants.get(done.getFirst()).name + " won. " + Math.max(0, (closesAt - game.clock) / 20) + " seconds left" : first.name + " leads, lap " + Math.min(settings().raceLaps, racers.get(first.id).lap) + " of " + settings().raceLaps;
	}

	@Override
	String score(Contestant c) {
		Racer r = racers.get(c.id);
		return r == null ? "" : r.place > 0 ? nth(r.place) + " in " + time(r.doneAt) : "lap " + r.lap;
	}

	@Override
	String mark(Contestant c) {
		Racer r = racers.get(c.id);
		return r == null ? "" : r.place > 0 ? nth(r.place) : "lap " + r.lap;
	}

	/** For the tests: how many times around, and what they hold. */
	double turns(UUID id) {
		return racers.get(id).turns;
	}

	Entity boat(UUID id) {
		return racers.get(id).boat;
	}

	/** For the tests: what they have, and back onto the middle of the track. */
	String has(UUID id) {
		Racer r = racers.get(id);
		return r == null || r.has == null ? "" : r.has.name();
	}

	void back(UUID id) {
		Contestant c = game.contestants.get(id);
		Racer r = racers.get(id);
		place(c, game.player(c), r, at(r.angle, 0, 0.2));
	}

	void give(UUID id, String power) {
		racers.get(id).has = Power.valueOf(power);
	}

	@Override
	void end() {
		for (Racer r : racers.values()) Displays.remove(r.boat);
		for (Box box : boxes) {
			Displays.remove(box.shown);
			Displays.remove(box.sign);
		}
		for (Trap t : traps) Displays.remove(t.shown);
	}
}
