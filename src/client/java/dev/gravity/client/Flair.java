package dev.gravity.client;

import dev.gravity.Flow;
import dev.gravity.GauntletItem;
import dev.gravity.Moves;
import dev.gravity.Style;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Watches how everybody moves and works out what that should look like: running along a wall, up it, or tumbling over a
 * ledge. Nothing is sent for it, each client sees it for itself.
 */
final class Flair {
	private static final int TRAIL = 12;
	private static final int MAX_MARKS = 64;
	private static final float MARK_SECONDS = 0.7F;
	private static final double FLIP_SECONDS = 0.5;
	private static final double FAST = 0.45;
	private static final Map<Integer, State> STATES = new HashMap<>();
	private static final List<Mark> MARKS = new ArrayList<>();
	private static final Vec3 UP = new Vec3(0.0, 1.0, 0.0);

	private Flair() {
	}

	static final class State {
		private final Vec3[] trail = new Vec3[TRAIL];
		private int points;
		private double rise;
		private long flipped;
		private @Nullable Vec3 lastMark;
		private int ticks;
		private int grounded;
		/** 1 with a wall on the right, -1 on the left, 0 without. */
		int wall;
		boolean climbing;
		/** In the air at speed with nothing pulling. */
		boolean gliding;

		/** From 0 to 1 through a somersault, or -1. */
		float flip(final long now) {
			double along = (now - this.flipped) / 1.0E9 / FLIP_SECONDS;
			return this.flipped == 0L || along >= 1.0 ? -1.0F : (float)along;
		}
	}

	/** A scratch of light along a wall, or a ring where a foot pushed off it. */
	private record Mark(@Nullable Vec3 from, Vec3 at, Vec3 normal, long start) {
	}

	static @Nullable State of(final int id) {
		return STATES.get(id);
	}

	static boolean isQuiet() {
		return STATES.isEmpty() && MARKS.isEmpty();
	}

	static void clear() {
		STATES.clear();
		MARKS.clear();
	}

	static void tick(final Minecraft client) {
		if (client.level == null) {
			clear();
			return;
		}

		STATES.keySet().removeIf(id -> client.level.getEntity(id) == null);
		for (Player player : client.level.players()) {
			boolean free = player.getAttachedOrElse(Moves.COASTING, false);
			boolean flying = free || player.hasAttached(Moves.ZIP_TO) || player.getAttachedOrElse(Moves.LAUNCHED, false);
			if (!flying || !GauntletItem.isHolding(player) || player.isInvisible()) {
				fade(player);
			} else {
				watch(client, player, STATES.computeIfAbsent(player.getId(), id -> new State()), free);
			}
		}
	}

	private static void fade(final Player player) {
		State state = STATES.get(player.getId());
		if (state != null) {
			state.wall = 0;
			state.climbing = false;
			state.gliding = false;
			state.lastMark = null;
			// The trail runs out behind them.
			state.points = Math.max(0, state.points - 2);
			if (state.points == 0 && state.flip(System.nanoTime()) < 0.0F) {
				STATES.remove(player.getId());
			}
		}
	}

	private static void watch(final Minecraft client, final Player player, final State state, final boolean free) {
		Vec3 moved = player.position().subtract(player.xo, player.yo, player.zo);
		if (moved.length() > 12.0) {
			// Teleported.
			state.points = 0;
			return;
		}

		System.arraycopy(state.trail, 0, state.trail, 1, TRAIL - 1);
		state.trail[0] = player.position().add(0.0, 0.95, 0.0);
		state.points = Math.min(TRAIL, state.points + 1);
		state.ticks++;
		double speed = moved.horizontalDistance();
		boolean airborne = !player.onGround();
		Vec3 look = Vec3.directionFromRotation(0.0F, player.getYRot());
		boolean wasClimbing = state.climbing;
		state.climbing = airborne && moved.y > 0.2 && speed < 0.35 && !Flow.isFree(player, look.scale(0.45));
		state.wall = airborne && speed > FAST ? Flow.wallBeside(player, moved) : 0;
		// Touching down for a moment between hops does not end it.
		state.grounded = airborne ? 0 : state.grounded + 1;
		state.gliding = free && state.grounded < 3 && speed > FAST && state.wall == 0;
		// Higher and more sudden than any jump.
		if (free && airborne && !state.climbing && moved.y - state.rise > 0.2 && moved.y > 0.47 || wasClimbing && !state.climbing && moved.y > 0.0 && airborne) {
			flip(player, state);
		}

		state.rise = moved.y;
		if (state.wall != 0) {
			Vec3 out = new Vec3(moved.z, 0.0, -moved.x).normalize().scale(state.wall);
			Vec3 at = onWall(player, out.scale(-1.0), 0.75);
			mark(state.lastMark, at, out);
			state.lastMark = at;
			if (state.ticks % 3 == 0) {
				tap(client, at.subtract(out.scale(0.2)), 0.35F);
			}
		} else {
			state.lastMark = null;
		}

		if (state.climbing && state.ticks % 2 == 0) {
			Vec3 side = new Vec3(-look.z, 0.0, look.x).scale(state.ticks % 4 == 0 ? 0.2 : -0.2);
			Vec3 at = onWall(player, look, 0.1).add(side);
			mark(null, at, look.scale(-1.0));
			tap(client, at.add(look.scale(0.2)), 0.5F);
		}
	}

	private static void flip(final Player player, final State state) {
		long now = System.nanoTime();
		if (state.flip(now) < 0.0F) {
			state.flipped = now;
			if (player == Minecraft.getInstance().player) {
				GloveMotion.vault();
			}
		}
	}

	/** Where someone's hand or foot touches the wall that is {@code way} from them. */
	private static Vec3 onWall(final Player player, final Vec3 way, final double height) {
		Vec3 from = player.position().add(0.0, height, 0.0);
		double reach = 0.2;
		while (reach < 1.0 && player.level().getBlockState(BlockPos.containing(from.add(way.scale(reach + 0.05)))).isAir()) {
			reach += 0.05;
		}

		return from.add(way.scale(reach - 0.03));
	}

	private static void mark(final @Nullable Vec3 from, final Vec3 at, final Vec3 normal) {
		if (MARKS.size() >= MAX_MARKS) {
			MARKS.removeFirst();
		}

		MARKS.add(new Mark(from != null && from.distanceTo(at) < 5.0 ? from : null, at, normal, System.nanoTime()));
	}

	/** Every wall sounds like what it is made of. */
	private static void tap(final Minecraft client, final Vec3 at, final float volume) {
		BlockState state = client.level.getBlockState(BlockPos.containing(at));
		if (!state.isAir()) {
			state.getSounds(client.level).stepSound().ifPresent(sound -> client.level.playLocalSound(at.x, at.y, at.z, sound.value(), SoundSource.PLAYERS, volume, 1.2F, false));
		}
	}

	static void render(final Glow glow, final Minecraft client, final Vec3 eye, final float partialTicks, final long now) {
		MARKS.removeIf(mark -> (now - mark.start) / 1.0E9F >= MARK_SECONDS);
		for (Mark mark : MARKS) {
			drawMark(glow, mark, eye, (now - mark.start) / 1.0E9F / MARK_SECONDS);
		}

		for (Map.Entry<Integer, State> entry : STATES.entrySet()) {
			// From behind your own eyes it would only be in the way.
			if (client.level.getEntity(entry.getKey()) instanceof Player player && !(player == client.player && client.options.getCameraType().isFirstPerson())) {
				drawTrail(glow, entry.getValue(), player, eye, partialTicks, player == client.player ? Style.COLORS[Hud.state().rank()] : 0xA97BFF);
			}
		}
	}

	private static void drawMark(final Glow glow, final Mark mark, final Vec3 eye, final float progress) {
		float fade = (1.0F - progress) * (1.0F - progress);
		Vec3 at = mark.at.subtract(eye);
		Vec3 along = mark.normal.cross(UP).normalize();
		if (mark.from == null) {
			double size = 0.12 + 0.55 * (1.0 - Math.pow(1.0 - progress, 3.0));
			glow.ring(at, along, UP, size * 0.7, size, Glow.color(0xFFB45A, 0.0F), Glow.color(0xFFE0A8, 0.9F * fade), 20);
		} else {
			// Lying on the wall, so turned away from it instead of towards the camera.
			Vec3 from = mark.from.subtract(eye);
			Vec3 facing = at.add(mark.normal.scale(40.0));
			glow.ribbon(from, at, facing, 0.16 * fade, 0.16 * fade, Glow.color(0xFF8A3D, 0.7F * fade), Glow.color(0xFF8A3D, 0.7F * fade));
			glow.ribbon(from, at, facing, 0.05 * fade, 0.05 * fade, Glow.color(0xFFF2C8, fade), Glow.color(0xFFF2C8, fade));
		}

		Vec3 back = mark.from == null ? UP.scale(-1.0) : mark.from.subtract(mark.at).normalize();
		float seconds = progress * MARK_SECONDS;
		for (int i = 0; i < 4; i++) {
			long seed = mark.start / 1000L + i * 6007L;
			Vec3 velocity = back.scale(1.5 + Effects.noise(seed)).add(mark.normal.scale(1.6 + Effects.noise(seed + 1))).add(UP.scale(1.4 + Effects.noise(seed + 2) * 1.6));
			Vec3 spot = at.add(velocity.scale(seconds)).add(0.0, -5.0 * seconds * seconds, 0.0);
			Vec3 tail = velocity.add(0.0, -10.0 * seconds, 0.0).scale(0.05);
			glow.ribbon(spot, spot.subtract(tail), Vec3.ZERO, 0.03 * (1.0 - progress), 0.0, Glow.color(0xFFF2C8, 1.0F - progress), Glow.color(0xFF7A20, 0.0F));
		}
	}

	/** Two ribbons of light that twist around each other in someone's wake. */
	private static void drawTrail(final Glow glow, final State state, final Player player, final Vec3 eye, final float partialTicks, final int color) {
		if (state.points < 3) {
			return;
		}

		for (int strand = 0; strand < 2; strand++) {
			Vec3 before = null;
			float fadeBefore = 0.0F;
			for (int i = 0; i < state.points; i++) {
				// Slides along with the time between ticks, or it would crawl after them in jerks.
				Vec3 at = i == 0 ? player.getPosition(partialTicks).add(0.0, 0.95, 0.0) : state.trail[i].lerp(state.trail[i - 1], partialTicks);
				Vec3 way = state.trail[Math.max(0, i - 1)].subtract(state.trail[Math.min(state.points - 1, i + 1)]);
				Vec3 side = way.cross(UP);
				side = side.lengthSqr() < 1.0E-4 ? new Vec3(1.0, 0.0, 0.0) : side.normalize();
				double angle = (state.ticks - i + partialTicks) * 0.55 + strand * Math.PI;
				double wide = 0.34 * (1.0 - (double)i / TRAIL);
				Vec3 next = at.add(side.scale(Math.cos(angle) * wide)).add(0.0, Math.sin(angle) * wide, 0.0).subtract(eye);
				float fade = 1.0F - (float)i / (state.points - 1);
				if (before != null) {
					glow.ribbon(before, next, Vec3.ZERO, 0.09 * fadeBefore, 0.09 * fade, Glow.color(color, 0.5F * fadeBefore), Glow.color(color, 0.5F * fade));
					glow.ribbon(before, next, Vec3.ZERO, 0.025 * fadeBefore, 0.025 * fade, Glow.color(0xFFFFFF, 0.8F * fadeBefore), Glow.color(0xFFFFFF, 0.8F * fade));
				}

				before = next;
				fadeBefore = fade;
			}
		}
	}

	/** Eases in and out, for turning all the way around once. */
	static float turn(final float flip) {
		return flip < 0.0F ? 0.0F : 360.0F * Mth.smoothstep(flip);
	}
}
