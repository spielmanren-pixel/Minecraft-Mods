package dev.matchpoint;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Two panes in every row, and only one of them holds. First across wins. */
final class Glass extends Arcade {
	/** Blocks from one row to the next, and from the middle to the middle of a pane. */
	static final int STEP = 5, ASIDE = 2;
	private boolean[] left = {};
	/** Rows that everyone knows by now. */
	private final Map<Integer, Boolean> known = new HashMap<>();
	private final Map<UUID, Integer> best = new HashMap<>(), fellAt = new HashMap<>();
	private UUID across;

	Glass(Game game) {
		super(game);
	}

	/** Rows of glass, for a bridge this long from the middle to its end. */
	static int rows(int radius) {
		return (radius - 6) * 2 / STEP;
	}

	/** How far from the middle a row is, along the bridge. The first is close to where everyone starts. */
	static int row(int i, int rows) {
		return -(rows - 1) * STEP / 2 + i * STEP;
	}

	@Override
	int radius(int players) {
		return Math.min(38, 24 + players);
	}

	@Override
	String subtitle() {
		return "One pane in each row breaks. First across wins";
	}

	@Override
	Vec3 startAt(Contestant c) {
		int i = 0;
		for (Contestant o : game.contestants.values()) {
			if (o == c) break;
			i++;
		}
		return middle().add(-reach() + 0.5 + i / 7, 0, i % 7 - 3);
	}

	@Override
	Vec3 backAt(Contestant c) {
		return middle().add(-reach() + 1 + game.random().nextInt(3), 0, game.random().nextInt(7) - 3);
	}

	@Override
	void equip(Contestant c, ServerPlayer p) {
		empty(p);
		put(p, 0, shover(p));
	}

	@Override
	Boolean hurts(Contestant c, ServerPlayer victim, Contestant by, DamageSource source) {
		return shoves(c, by, source);
	}

	@Override
	void onHurt(Contestant by, Contestant c, ServerPlayer attacker, ServerPlayer victim, float amount) {
		victim.setHealth(victim.getMaxHealth());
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
	void start() {
		left = new boolean[rows(reach())];
		for (int i = 0; i < left.length; i++) left[i] = game.random().nextBoolean();
	}

	/** The crystals under the bridge catch nobody. */
	@Override
	boolean fallen(Contestant c, ServerPlayer p) {
		return p.getY() < middle().y - (p.onGround() ? 1.5 : 7);
	}

	/** Which row someone is on, or -1 at the start, or as many as there are when they're across. */
	private int on(ServerPlayer p) {
		double x = p.getX() - middle().x;
		int row = (int) Math.floor((x - row(0, left.length) + STEP / 2.0) / STEP);
		return Math.clamp(row, -1, left.length);
	}

	private BlockPos pane(int row, boolean isLeft) {
		return game.center.offset(row(row, left.length), -1, isLeft ? -ASIDE : ASIDE);
	}

	/** For the tests: the pane of a row that holds, or the one that doesn't. */
	BlockPos rightPane(int row, boolean good) {
		return pane(row, good == left[row]);
	}

	int many() {
		return left.length;
	}

	@Override
	void tick() {
		super.tick();
		ServerLevel level = game.arenaLevel();
		game.eachFighter((c, p) -> {
			if (!p.onGround() || p.getY() < middle().y - 0.6) return;
			int row = on(p);
			if (row > best.getOrDefault(c.id, -1)) {
				best.put(c.id, row);
				game.showBoard();
			}
			if (row >= left.length) {
				if (across == null) wins(c, p);
				return;
			}
			if (row < 0) return;
			double side = p.getZ() - middle().z;
			boolean isLeft = side < 0;
			if (isLeft == left[row] || Boolean.TRUE.equals(known.get(row)) && level.getBlockState(pane(row, isLeft)).isAir()) {
				if (known.putIfAbsent(row, true) == null) {
					glow(row, isLeft);
					noise(p.position(), "block.note_block.chime", 1, 0.7f + row * 0.06f);
				}
				return;
			}
			shatter(row, isLeft, c);
		});
		if (every(20)) game.eachFighter((c, p) -> {
			int row = Math.max(0, best.getOrDefault(c.id, -1) + 1), top = best.values().stream().mapToInt(i -> i + 1).max().orElse(0);
			game.steady(p, Component.literal("Row " + row + " of " + left.length).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD).append(Component.literal(row >= top && row > 0 ? ", you're the furthest" : "").withStyle(ChatFormatting.GRAY)));
		});
	}

	/** The right one turns green for everyone, once someone stood on it. */
	private void glow(int row, boolean isLeft) {
		for (BlockPos at : BlockPos.betweenClosed(pane(row, isLeft).offset(-1, 0, -1), pane(row, isLeft).offset(1, 0, 1))) set(at.immutable(), block("lime_stained_glass"));
	}

	private void shatter(int row, boolean isLeft, Contestant by) {
		ServerLevel level = game.arenaLevel();
		BlockPos middle = pane(row, isLeft);
		if (level.getBlockState(middle).isAir()) return;
		for (BlockPos at : BlockPos.betweenClosed(middle.offset(-1, 0, -1), middle.offset(1, 0, 1))) {
			level.levelEvent(2001, at, net.minecraft.world.level.block.Block.getId(level.getBlockState(at)));
			set(at.immutable(), Blocks.AIR);
		}
		noise(Vec3.atCenterOf(middle), "block.glass.break", 1.4f, 0.8f);
		if (known.putIfAbsent(row, true) == null) glow(row, !isLeft);
		shout(Component.empty().append(named(by)).append(Component.literal(" found out the hard way").withStyle(ChatFormatting.GRAY)));
	}

	private void wins(Contestant c, ServerPlayer p) {
		across = c.id;
		game.sound(SoundEvents.PLAYER_LEVELUP, 1);
		game.champion(c.side());
	}

	@Override
	Optional<Object> timeUp() {
		int top = best.values().stream().mapToInt(i -> i).max().orElse(-1);
		var first = game.contestants.values().stream().filter(c -> best.getOrDefault(c.id, -1) == top && top >= 0).map(c -> (Object) c.side()).distinct().toList();
		return first.size() == 1 ? Optional.of(first.getFirst()) : Optional.empty();
	}

	@Override
	Long rank(Contestant c) {
		return (long) best.getOrDefault(c.id, -1) + 1;
	}

	@Override
	String barText() {
		int top = best.values().stream().mapToInt(i -> i + 1).max().orElse(0);
		return top == 0 ? "Get across" : "Furthest: row " + Math.min(top, left.length) + " of " + left.length;
	}

	@Override
	String score(Contestant c) {
		return "row " + Math.max(0, best.getOrDefault(c.id, -1) + 1);
	}

	@Override
	String mark(Contestant c) {
		int row = best.getOrDefault(c.id, -1) + 1;
		return row <= 0 ? "" : row + "";
	}

	/** Jumps from pane to pane. Nobody told it which one holds, so it goes by what's still there. */
	@Override
	boolean bot(Brain b) {
		int row = b.me.getY() < middle().y - 0.6 ? -1 : on(b.me), next = row + 1;
		Vec3 me = b.me.position();
		if (next >= left.length) {
			b.steer(middle().add(reach(), 0, 0), true);
			if (b.me.onGround() && me.x - middle().x > row(left.length - 1, left.length) + 0.9) b.jump();
			return true;
		}
		boolean isLeft;
		if (known.containsKey(next)) isLeft = left[next];
		else {
			// It makes up its mind once for every row.
			if (b.step != next || b.mark == null) {
				b.step = next;
				b.mark = b.id;
				b.actAt = b.now + 6 + b.random.nextInt(30 - b.level * 6);
				b.block = b.random.nextBoolean() ? BlockPos.ZERO : null;
			}
			isLeft = b.block != null;
			if (b.now < b.actAt && b.me.onGround()) {
				b.look(Vec3.atCenterOf(pane(next, isLeft)));
				return true;
			}
		}
		Vec3 to = Vec3.atBottomCenterOf(pane(next, isLeft)).add(0, 1, 0);
		double edge = row < 0 ? row(0, left.length) - STEP + 1.4 : row(row, left.length) + 0.9;
		if (row < 0 && me.x - middle().x < edge - 1.5) to = middle().add(edge - 0.5, 0, isLeft ? -ASIDE : ASIDE);
		b.steer(to, true);
		if (b.me.onGround() && me.x - middle().x > edge && row >= 0 || row < 0 && b.me.onGround() && me.x - middle().x > edge - 0.2) b.jump();
		return true;
	}
}
