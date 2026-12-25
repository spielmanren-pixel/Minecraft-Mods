package io.github.somethingsoff.pranks;

import com.mojang.math.Transformation;
import io.github.somethingsoff.Ctx;
import io.github.somethingsoff.Fx;
import io.github.somethingsoff.Triggers.On;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** What the impossible pranks are made of: noticing when someone looks away, and things that keep up with them. */
final class Strange {
	private Strange() {
	}

	static String nice(String id) {
		return id.replace('_', ' ');
	}

	static String a(String id) {
		return ("aeiou".indexOf(id.charAt(0)) >= 0 ? "an " : "a ") + nice(id);
	}

	static String path(BlockState state) {
		return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
	}

	static String time(int ticks) {
		return ticks < 20 ? "a blink" : ticks < 1200 ? (ticks == 20 ? "a second" : ticks / 20 + " seconds") : ticks == 1200 ? "a minute" : ticks / 1200 + " minutes";
	}

	// ---- looking away

	/** Well off the edge of the screen. */
	static boolean off(Ctx c, Vec3 at) {
		return c.p.getLookAngle().dot(at.subtract(c.p.getEyePosition()).normalize()) < 0.3;
	}

	/**
	 * Calls {@code step} with 0, 1, 2... each time they look away from something, having seen it since the last time.
	 * So whatever changes, nobody ever catches it changing. Stops when {@code step} returns false.
	 */
	static void glances(Ctx c, int ticks, Supplier<Vec3> where, BiPredicate<Ctx, Integer> step) {
		boolean[] seen = {Ctx.hurry || c.glimpses(where.get())};
		int[] count = {0};
		var level = c.level;
		c.repeat(2, ticks, n -> {
			if (n.level != level) {
				return false;
			}
			Vec3 at = where.get();
			boolean off = Ctx.hurry ? seen[0] : off(n, at);
			if (seen[0] && off) {
				seen[0] = false;
				return step.test(n, count[0]++);
			}
			seen[0] |= !off && (Ctx.hurry || n.glimpses(at));
			return true;
		});
	}

	/** Runs once, as soon as this spot is off their screen. So things are simply there when they look back. */
	static void away(Ctx c, Vec3 at, Consumer<Ctx> run) {
		c.when(2, n -> off(n, at), run);
	}

	// ---- blocks

	static void set(ServerPlayer p, BlockPos pos, BlockState state) {
		Fx.send(p, new ClientboundBlockUpdatePacket(pos, state));
	}

	static void real(Ctx c, BlockPos pos) {
		Fx.send(c.p, new ClientboundBlockUpdatePacket(c.level, pos));
	}

	/** Puts these spots right again after a while, whatever was shown there meanwhile. */
	static void restore(Ctx c, Iterable<BlockPos> spots, int ticks) {
		var level = c.level;
		c.undo(ticks, n -> {
			if (n.level == level) {
				spots.forEach(pos -> real(n, pos));
			}
		});
	}

	/** Several pretend blocks at once. They all go together, once somebody is close and looking elsewhere, or very close. */
	static void show(Ctx c, Map<BlockPos, BlockState> what, int ticks, double gone) {
		what.forEach((pos, state) -> set(c.p, pos, state));
		restore(c, what.keySet(), ticks);
		var level = c.level;
		c.repeat(4, ticks, n -> {
			if (n.level != level) {
				return false;
			}
			for (BlockPos pos : what.keySet()) {
				double away = Vec3.atCenterOf(pos).distanceTo(n.p.getEyePosition());
				if (away < 2.6 || away < gone && off(n, Vec3.atCenterOf(pos))) {
					what.keySet().forEach(spot -> real(n, spot));
					return false;
				}
			}
			return true;
		});
	}

	/** "*" is any solid block, "*_log" anything ending that way. Otherwise one name. */
	static Predicate<BlockState> matching(String name) {
		if (name.equals("*")) {
			return BlockState::isSolidRender;
		}
		if (name.startsWith("*")) {
			String end = name.substring(1);
			return b -> path(b).endsWith(end);
		}
		var block = Fx.block(name);
		return b -> b.is(block);
	}

	/** Turns something to face them, if it's the sort of thing that faces anywhere. */
	static BlockState facing(BlockState state, Direction way) {
		if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
			return state.setValue(BlockStateProperties.HORIZONTAL_FACING, way);
		}
		if (state.hasProperty(BlockStateProperties.FACING)) {
			return state.setValue(BlockStateProperties.FACING, way);
		}
		return state;
	}

	/** Which side of a block they'd see first. */
	static Direction towards(Ctx c, BlockPos pos) {
		Vec3 d = c.p.position().subtract(Vec3.atCenterOf(pos));
		return Math.abs(d.x) > Math.abs(d.z) ? d.x > 0 ? Direction.EAST : Direction.WEST : d.z > 0 ? Direction.SOUTH : Direction.NORTH;
	}

	/** A solid wall block at about head height with nothing in front of it, or null. */
	static BlockPos wall(Ctx c, boolean tall) {
		int feet = c.p.blockPosition().getY();
		List<BlockPos> all = c.seen(BlockState::isSolidRender).stream().filter(pos -> pos.getY() >= feet && pos.getY() <= feet + 2
				&& c.level.getBlockState(pos.relative(towards(c, pos))).isAir() && Vec3.atCenterOf(pos).distanceTo(c.p.position()) > 4.5
				&& c.level.getBlockState(pos.above()).isSolidRender() && (!tall || pos.getY() == feet && c.level.getBlockState(pos.above().relative(towards(c, pos))).isAir())).toList();
		List<BlockPos> front = c.onScreen(all);
		return c.any(front.isEmpty() ? all : front);
	}

	/** The block in the middle of their screen, within {@code reach}, or null. */
	static BlockPos lookingAt(Ctx c, double reach) {
		return c.p.pick(reach, 1, false) instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos() : null;
	}

	/** Builds a shape out of rows of letters, top row first, standing up and facing them. Dots are gaps. Null if there's no room. */
	static Map<BlockPos, BlockState> shape(Ctx c, String rows, Map<Character, BlockState> of, int near, int far, boolean flat) {
		String[] lines = rows.split("/");
		int wide = lines[0].length();
		for (int tries = 0; tries < 6; tries++) {
			Vec3 at = c.standing(0, 180, near, far);
			if (at == null) {
				return null;
			}
			BlockPos base = BlockPos.containing(at);
			Direction front = towards(c, base), right = front.getCounterClockWise();
			Map<BlockPos, BlockState> out = new LinkedHashMap<>();
			boolean room = true;
			for (int row = 0; row < lines.length && room; row++) {
				for (int col = 0; col < wide && room; col++) {
					BlockState state = of.get(lines[row].charAt(col));
					if (state != null) {
						int up = lines.length - 1 - row;
						BlockPos pos = base.relative(right, col - wide / 2);
						pos = flat ? pos.relative(front, -up) : pos.above(up);
						room = c.level.getBlockState(pos).isAir() && (!(flat || up == 0) || c.level.getBlockState(pos.below()).isSolidRender());
						out.put(pos, facing(state, front));
					}
				}
			}
			if (room && !out.isEmpty()) {
				return out;
			}
		}
		return null;
	}

	/** Shows a shape as soon as they're looking somewhere else. */
	static boolean sneakIn(Ctx c, Map<BlockPos, BlockState> what, int ticks, double gone) {
		if (what == null) {
			return false;
		}
		away(c, Vec3.atCenterOf(what.keySet().iterator().next()), n -> {
			if (what.keySet().stream().allMatch(pos -> n.level.getBlockState(pos).isAir())) {
				show(n, what, ticks, gone);
			}
		});
		return true;
	}

	/** What a block sounds like. */
	static String noise(Ctx c, BlockState state, String what) {
		var set = state.getSounds(c.level);
		var sound = switch (what) {
			case "break" -> set.breakSound();
			case "hit" -> set.hitSound();
			case "fall" -> set.fallSound();
			default -> set.stepSound();
		};
		return sound.map(s -> s.value().location().toString()).orElse("minecraft:block.stone.step");
	}

	/** The noise somebody makes doing this, going by what's under their feet. Null if it's silent. */
	static String noise(Ctx c, On on, Vec3 at) {
		BlockState under = c.level.getBlockState(BlockPos.containing(at.add(0, -0.2, 0)));
		return switch (on) {
			case JUMP, SNEAK, STAND, SPRINT, STOP -> noise(c, under, "step");
			case LAND -> noise(c, under, "fall");
			case BREAK, ORE, LOG -> noise(c, under, "break");
			case TOUCH -> noise(c, under, "hit");
			case HIT -> "minecraft:entity.player.attack.strong";
			case HURT -> "minecraft:entity.player.hurt";
			case OPEN -> "minecraft:block.chest.open";
			case CLOSE -> "minecraft:block.chest.close";
			case EAT -> "minecraft:entity.generic.eat";
			case WATER, DIVE -> "minecraft:entity.generic.splash";
			case DROP -> "minecraft:entity.item.pickup";
			case SLOT -> "minecraft:item.armor.equip_generic";
			default -> null;
		};
	}

	// ---- displays

	/** Turned, sized and moved about its own middle. */
	static Transformation pose(float turn, float tilt, float roll, Vector3f size, Vector3f move) {
		var way = new Quaternionf().rotationYXZ((float) Math.toRadians(turn), (float) Math.toRadians(tilt), (float) Math.toRadians(roll));
		Vector3f corner = way.transform(new Vector3f(size).mul(-0.5f)).add(move);
		return new Transformation(corner, way, new Vector3f(size), new Quaternionf());
	}

	static Entity block(Ctx c, BlockState state, Vec3 middle, Transformation pose, int ticks) {
		return Fx.ghost(c, EntityTypeOf.BLOCK_DISPLAY, middle, ticks, 0, false, e -> {
			e.setYRot(0);
			e.setYHeadRot(0);
			((Display.BlockDisplay) e).setBlockState(state);
			((Display) e).setTransformation(pose);
		});
	}

	static void morph(Ctx c, Entity display, Transformation to, int ticks) {
		Display d = (Display) display;
		d.setTransformation(to);
		d.setTransformationInterpolationDelay(0);
		d.setTransformationInterpolationDuration(ticks);
		Fx.update(c.p, d);
	}

	private static final class EntityTypeOf {
		static final EntityType<?> BLOCK_DISPLAY = Fx.mob("block_display");
	}

	// ---- company

	/** Where a companion should be, and which way it should face. */
	record Pose(Vec3 at, float yaw, float pitch) {
	}

	/** A ghost whose place is worked out afresh every tick or two. {@code where} may return null to leave it be. */
	static Entity puppet(Ctx c, EntityType<?> type, int ticks, Consumer<Entity> setup, Function<Ctx, Pose> where) {
		Pose first = where.apply(c);
		if (first == null) {
			return null;
		}
		Entity e = Fx.ghost(c, type, first.at, ticks, 0, false, x -> {
			setup.accept(x);
			x.setYRot(first.yaw);
			x.setYHeadRot(first.yaw);
			x.setXRot(first.pitch);
		});
		if (e != null) {
			var level = c.level;
			Pose[] last = {first};
			c.repeat(1, ticks, n -> {
				if (n.level != level) {
					return false;
				}
				Pose now = where.apply(n);
				if (now != null && !now.equals(last[0])) {
					last[0] = now;
					e.setYRot(now.yaw);
					e.setYHeadRot(now.yaw);
					e.setXRot(now.pitch);
					Fx.moveTo(n.p, e, now.at);
				}
				return true;
			});
		}
		return e;
	}

	/** A lookalike of a real mob: same age, colour, clothes and so on. */
	static void same(Entity copy, Entity real) {
		var from = real.getEntityData().itemsById;
		var to = copy.getEntityData().itemsById;
		if (copy.getType() == real.getType()) {
			for (int i = 0; i < to.length; i++) {
				@SuppressWarnings("unchecked") var item = (net.minecraft.network.syncher.SynchedEntityData.DataItem<Object>) to[i];
				copy.getEntityData().set(item.getAccessor(), from[i].getValue());
			}
			if (copy instanceof net.minecraft.world.entity.LivingEntity a && real instanceof net.minecraft.world.entity.LivingEntity b) {
				for (var slot : net.minecraft.world.entity.EquipmentSlot.VALUES) {
					a.setItemSlot(slot, b.getItemBySlot(slot).copy());
				}
			}
		}
	}

	static float yaw(Vec3 way) {
		return (float) Math.toDegrees(Math.atan2(-way.x, way.z));
	}

	static <T> List<T> some(Ctx c, List<T> all, int most) {
		List<T> out = new ArrayList<>(all);
		while (out.size() > most) {
			out.remove(c.rnd.nextInt(out.size()));
		}
		return out;
	}
}
