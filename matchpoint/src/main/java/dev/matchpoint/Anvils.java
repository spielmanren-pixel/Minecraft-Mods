package dev.matchpoint;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Anvils fall where the floor turns red. They come in patterns, and faster and faster. */
final class Anvils extends Arcade {
	/** Blocks they fall. */
	private static final int HIGH = 15;

	/** One is about to fall here, or just did. */
	private static final class Drop {
		final BlockPos at;
		int falls, lands, gone;
		FallingBlockEntity anvil;

		Drop(BlockPos at) {
			this.at = at;
		}
	}

	private final Map<BlockPos, Drop> drops = new HashMap<>();
	private int next, wave;
	/** How often someone was squashed. The third time is the last. */
	private final Map<java.util.UUID, Integer> squashed = new HashMap<>();
	private static final int MOST = 3;

	Anvils(Game game) {
		super(game);
	}

	@Override
	int radius(int players) {
		return Math.min(16, 8 + players / 2);
	}

	@Override
	String subtitle() {
		return "Stay off the red. You can shove";
	}

	@Override
	String barText() {
		long left = game.contestants.values().stream().filter(c -> c.lives > 0).count();
		return left + (left == 1 ? " player left" : " players left") + ", wave " + wave;
	}

	@Override
	void equip(Contestant c, ServerPlayer p) {
		empty(p);
		put(p, 0, shover(p));
		// Whoever comes back for another life has all three again.
		squashed.remove(c.id);
	}

	@Override
	Vec3 startAt(Contestant c) {
		return null;
	}

	@Override
	void start() {
		next = 50;
		wave = 0;
		squashed.clear();
	}

	@Override
	Boolean hurts(Contestant c, ServerPlayer victim, Contestant by, DamageSource source) {
		return shoves(c, by, source);
	}

	@Override
	void onHurt(Contestant by, Contestant c, ServerPlayer attacker, ServerPlayer victim, float amount) {
		victim.setHealth(healthOf(c, victim));
	}

	/** How many more they can take. */
	private int left(Contestant c) {
		return Math.max(0, MOST - squashed.getOrDefault(c.id, 0));
	}

	private float healthOf(Contestant c, ServerPlayer p) {
		return p.getMaxHealth() * Math.max(1, left(c)) / MOST;
	}

	@Override
	String mark(Contestant c) {
		return c.lives <= 0 ? "" : "\u2764".repeat(left(c));
	}

	/** Ticks someone has to get away. */
	private int warning() {
		return Math.max(17, 44 - wave);
	}

	private boolean floor(BlockPos at) {
		double dx = at.getX() - game.center.getX(), dz = at.getZ() - game.center.getZ();
		return dx * dx + dz * dz <= (reach() + 0.4) * (reach() + 0.4);
	}

	@Override
	void tick() {
		super.tick();
		if (game.clock >= next) {
			wave++;
			pattern();
			next = game.clock + Math.max(14, 50 - wave * 2);
		}
		ServerLevel level = game.arenaLevel();
		for (Iterator<Drop> it = drops.values().iterator(); it.hasNext(); ) {
			Drop d = it.next();
			if (game.clock == d.falls) {
				BlockPos from = d.at.above(HIGH);
				d.anvil = FallingBlockEntity.fall(level, from, Blocks.ANVIL.defaultBlockState());
				d.anvil.dropItem = false;
				d.anvil.setHurtsEntities(0, 0);
				d.anvil.setDeltaMovement(0, -0.55, 0);
			}
			if (d.lands == 0 && d.anvil != null) {
				double y = d.anvil.isAlive() ? d.anvil.getY() : d.at.getY();
				// Whoever is under it, or in the way.
				for (Contestant c : game.fighters()) {
					ServerPlayer p = game.player(c);
					if (Math.abs(p.getX() - d.at.getX() - 0.5) < 0.72 && Math.abs(p.getZ() - d.at.getZ() - 0.5) < 0.72 && y < p.getY() + p.getBbHeight() && y > p.getY() - 0.5) flat(c, p);
				}
				if (!d.anvil.isAlive() || d.anvil.onGround() || y <= d.at.getY() + 0.05) {
					d.lands = game.clock;
					d.gone = game.clock + 14;
					level.sendParticles(ParticleTypes.CLOUD, d.at.getX() + 0.5, d.at.getY() + 0.1, d.at.getZ() + 0.5, 5, 0.3, 0.05, 0.3, 0.04);
					if (game.random().nextInt(3) == 0) noise(Vec3.atCenterOf(d.at), "block.anvil.land", 0.35f, 0.8f + game.random().nextFloat() * 0.4f);
				}
			}
			if (d.gone > 0 && game.clock >= d.gone) {
				Displays.remove(d.anvil);
				if (!level.getBlockState(d.at).isAir()) set(d.at, Blocks.AIR);
				set(d.at.below(), plain(d.at));
				it.remove();
			}
		}
	}

	void flat(Contestant c, ServerPlayer p) {
		if (game.clock < c.safeUntil) return;
		int times = squashed.merge(c.id, 1, Integer::sum);
		if (times < MOST) {
			// Flat as a pancake, for a moment.
			c.safeUntil = game.clock + 36;
			p.setHealth(healthOf(c, p));
			Game.setModifier(p, net.minecraft.world.entity.ai.attributes.Attributes.SCALE, SQUASH, -0.6, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
			later(36, () -> Game.setModifier(p, net.minecraft.world.entity.ai.attributes.Attributes.SCALE, SQUASH, 0, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
			p.connection.send(new net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket(p));
			game.flash(p, net.minecraft.network.chat.Component.literal("Squashed! " + (MOST - times == 1 ? "Once more and you're out" : "2 hearts left")).withStyle(net.minecraft.ChatFormatting.RED));
			Game.soundFor(p, net.minecraft.sounds.SoundEvents.ANVIL_LAND, 1.4f);
			Flair.send(p.level(), ParticleTypes.CLOUD, p.position().add(0, 0.4, 0), 12, 0.4, 0.1, 0.04);
			game.showBoard();
			return;
		}
		// Whoever pushed them there gets the point.
		Contestant by = c.hurtBy.entrySet().stream().filter(e -> game.clock - e.getValue() < 60).max(Map.Entry.comparingByValue()).map(e -> game.contestants.get(e.getKey())).orElse(null);
		if (by == null) strike(p, p.damageSources().anvil(p), 1000);
		else strike(by, c);
	}

	private static final net.minecraft.resources.Identifier SQUASH = Matchpoint.id("squashed");

	/** Big plates, with a seam between them. */
	static String plain(int x, int z) {
		return Math.floorMod(x, 4) == 0 || Math.floorMod(z, 4) == 0 ? "polished_andesite" : "smooth_stone";
	}

	private net.minecraft.world.level.block.Block plain(BlockPos at) {
		return block(plain(at.getX() - game.center.getX(), at.getZ() - game.center.getZ()));
	}

	private void drop(BlockPos at, int later) {
		if (!floor(at) || drops.containsKey(at)) return;
		Drop d = new Drop(at);
		// Red from the moment it's known, and it falls so that it lands when the warning is over.
		d.falls = game.clock + Math.max(1, later + warning() - 18);
		drops.put(at, d);
		if (later <= 0) set(at.below(), block("red_concrete"));
		else later(later, () -> {
			if (drops.get(at) == d) set(at.below(), block("red_concrete"));
		});
	}

	private void all(Predicate<int[]> where, java.util.function.ToIntFunction<int[]> later) {
		int r = reach();
		for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
			int[] at = {x, z};
			if (where.test(at)) drop(game.center.offset(x, 0, z), later.applyAsInt(at));
		}
	}

	private void pattern() {
		var random = game.random();
		int r = reach(), kind = wave <= 2 ? 0 : random.nextInt(9);
		noise(middle().add(0, 6, 0), "block.note_block.hat", 1, 0.6f + wave * 0.03f);
		switch (kind) {
			// One for everyone where they stand, and a few more.
			case 0, 1 -> {
				for (Contestant c : game.fighters()) drop(BlockPos.containing(game.player(c).getX(), game.center.getY(), game.player(c).getZ()), 0);
				for (int i = 0; i < r * r * (0.12 + wave * 0.02); i++) drop(game.center.offset(random.nextInt(r * 2 + 1) - r, 0, random.nextInt(r * 2 + 1) - r), random.nextInt(8));
			}
			// Every other row.
			case 2 -> {
				boolean x = random.nextBoolean();
				int odd = random.nextInt(3);
				all(at -> Math.floorMod(x ? at[0] : at[1], 3) != odd, at -> 0);
			}
			// A line that sweeps over the floor with a gap in it.
			case 3 -> {
				boolean x = random.nextBoolean();
				int gap = random.nextInt(r * 2 - 1) - r + 1, way = random.nextBoolean() ? 1 : -1;
				all(at -> Math.abs((x ? at[1] : at[0]) - gap) > 1, at -> ((x ? at[0] : at[1]) * way + r) * 2);
			}
			// Everything but a few islands.
			case 4, 5 -> {
				List<int[]> safe = new ArrayList<>();
				int many = Math.max(1, 4 - wave / 6);
				for (int i = 0; i < many; i++) safe.add(new int[] {random.nextInt(r + 1) - r / 2, random.nextInt(r + 1) - r / 2});
				all(at -> safe.stream().noneMatch(s -> Math.max(Math.abs(s[0] - at[0]), Math.abs(s[1] - at[1])) <= 1), at -> 6);
			}
			// Rings from the outside in, or from the inside out.
			case 6 -> {
				boolean in = random.nextBoolean();
				double gap = random.nextDouble() * Math.TAU;
				all(at -> Math.abs(Math.IEEEremainder(Math.atan2(at[1], at[0]) - gap, Math.TAU)) > 0.45, at -> (int) Math.round((in ? r - Math.hypot(at[0], at[1]) : Math.hypot(at[0], at[1])) * 3));
			}
			// A checkerboard of big squares.
			case 7 -> {
				int odd = random.nextInt(2);
				all(at -> Math.floorMod(Math.floorDiv(at[0], 2) + Math.floorDiv(at[1], 2), 2) == odd, at -> 0);
			}
			// Slices of a cake.
			default -> {
				double turn = random.nextDouble() * Math.TAU;
				int slices = 5;
				all(at -> Math.floorMod((int) Math.floor((Math.atan2(at[1], at[0]) + turn) / Math.TAU * slices * 2), 2) == 0, at -> 2);
			}
		}
	}

	/** Off whatever is red, to the nearest spot that isn't. In between it shoves. */
	@Override
	boolean bot(Brain b) {
		BlockPos here = BlockPos.containing(b.me.getX(), game.center.getY(), b.me.getZ());
		int sees = 6 + b.level * 6;
		Predicate<BlockPos> hot = at -> drops.containsKey(at) && game.clock > drops.get(at).falls - warning() + 18 + (12 - sees / 2);
		boolean danger = false;
		for (BlockPos at : BlockPos.betweenClosed(here.offset(-1, 0, -1), here.offset(1, 0, 1))) if (Math.abs(at.getX() + 0.5 - b.me.getX()) < 0.85 && Math.abs(at.getZ() + 0.5 - b.me.getZ()) < 0.85 && hot.test(at.immutable())) danger = true;
		if (danger) {
			BlockPos best = null;
			double near = 99;
			for (BlockPos p : BlockPos.betweenClosed(here.offset(-5, 0, -5), here.offset(5, 0, 5))) {
				BlockPos at = p.immutable();
				if (!floor(at) || hot.test(at)) continue;
				double d = Math.sqrt(at.distToCenterSqr(b.me.getX(), at.getY() + 0.5, b.me.getZ())) + (hot.test(at.north()) || hot.test(at.south()) || hot.test(at.east()) || hot.test(at.west()) ? 0.3 : 0);
				if (d < near) {
					near = d;
					best = at;
				}
			}
			if (best != null) {
				b.steer(Vec3.atBottomCenterOf(best), true);
				return true;
			}
		}
		var foe = b.foe();
		if (foe != null && b.far(foe) < 4 && b.level > 0) {
			b.look(Brain.middle(foe));
			b.wield();
			if (b.far(foe) < 2.8) b.hit(foe);
			return true;
		}
		// Back toward the middle, but never onto something red.
		Vec3 way = Play.away(b.me.position(), middle());
		boolean clear = true;
		for (double d = 0.5; d <= 2; d += 0.5) if (hot.test(BlockPos.containing(b.me.getX() + way.x * d, game.center.getY(), b.me.getZ() + way.z * d))) clear = false;
		if (clear && Math.hypot(b.me.getX() - middle().x, b.me.getZ() - middle().z) > reach() * 0.6) b.steer(middle(), false);
		return true;
	}

	@Override
	void end() {
		for (Drop d : drops.values()) Displays.remove(d.anvil);
		drops.clear();
		for (ServerPlayer p : game.server.getPlayerList().getPlayers()) Game.setModifier(p, net.minecraft.world.entity.ai.attributes.Attributes.SCALE, SQUASH, 0, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
	}
}
