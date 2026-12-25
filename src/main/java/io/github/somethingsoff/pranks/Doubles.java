package io.github.somethingsoff.pranks;

import io.github.somethingsoff.Ctx;
import io.github.somethingsoff.Fx;
import io.github.somethingsoff.Kind;
import io.github.somethingsoff.Library;
import io.github.somethingsoff.Triggers.On;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/** Two of something there should only be one of, and things in perfect step. */
public final class Doubles {
	private static final Consumer<Entity> PLAIN = e -> {
	};
	private static final Consumer<Entity> UPSIDE_DOWN = e -> e.setCustomName(Component.literal("Dinnerbone"));

	private Doubles() {
	}

	private static void twin(int level, String id, String text, Predicate<Ctx> act) {
		Library.add(level, Kind.DOUBLE, id, text, act::test);
	}

	private static String who(String mob) {
		return mob.equals("mannequin") ? "a copy of them" : Strange.a(mob);
	}

	/** Shows up in the right place for the ground there. */
	private static Vec3 grounded(Ctx n, Vec3 at) {
		Vec3 floor = n.floor(at);
		return floor == null || Math.abs(floor.y - at.y) > 3 ? at : new Vec3(at.x, Math.max(floor.y, at.y), at.z);
	}

	/** How high off the ground they are, so copies jump when they do. */
	private static double hop(Ctx n) {
		Vec3 floor = n.floor(n.p.position());
		return floor == null ? 0 : Math.clamp(n.p.getY() - floor.y, 0, 3);
	}

	// ---- copies of what's there

	/** One copy (or several) of something real, placed by how the real one moves. */
	private static boolean copy(Ctx c, LivingEntity real, int ticks, int many, Consumer<Entity> setup, Function<Integer, Function<Ctx, Strange.Pose>> where) {
		if (real == null) {
			return false;
		}
		var type = real instanceof ServerPlayer ? Fx.mob("mannequin") : real.getType();
		boolean any = false;
		for (int i = 0; i < many; i++) {
			var at = where.apply(i);
			any |= Strange.puppet(c, type, ticks, e -> {
				if (real instanceof ServerPlayer friend) {
					Fx.lookLike(e, friend);
				} else {
					Strange.same(e, real);
				}
				setup.accept(e);
			}, n -> real.isRemoved() || real.level() != n.level ? null : at.apply(n)) != null;
		}
		return any;
	}

	private static Function<Ctx, Strange.Pose> beside(LivingEntity real, Vec3 by) {
		return n -> new Strange.Pose(grounded(n, real.position().add(by)), real.getYHeadRot(), real.getXRot());
	}

	private static Function<Ctx, Strange.Pose> late(LivingEntity real, Vec3 by, int ticks) {
		ArrayDeque<Strange.Pose> film = new ArrayDeque<>();
		return n -> {
			film.addLast(new Strange.Pose(grounded(n, real.position().add(by)), real.getYHeadRot(), real.getXRot()));
			return film.size() > ticks ? film.removeFirst() : film.getFirst();
		};
	}

	private static Vec3 round(double angle, double away) {
		return new Vec3(Math.cos(angle) * away, 0, Math.sin(angle) * away);
	}

	private interface Way {
		boolean show(Ctx c, LivingEntity real);
	}

	private static void ways(int level, String id, String text, String mobs, Way way) {
		for (String mob : mobs.split(" ")) {
			var type = Fx.mob(mob);
			twin(level, id + " " + mob, Strange.a(mob) + " nearby " + text, c -> {
				Mob real = c.one(c.watched(Mob.class, 24, m -> m.getType() == type), false);
				if (real == null || level > 3) {
					return real != null && way.show(c, real);
				}
				// Nobody sees where the second one came from.
				c.when(2, n -> real.isRemoved() || Strange.off(n, real.position()), n -> {
					if (!real.isRemoved() && real.level() == n.level) {
						way.show(n, real);
					}
				});
				return true;
			});
		}
	}

	private static void animals() {
		String farm = "cow sheep pig chicken villager horse cat wolf", odd = "cow sheep pig chicken villager horse zombie skeleton";
		ways(1, "beside", "has a double next to it that moves exactly when it does", farm, (c, r) -> copy(c, r, 1800, 1, PLAIN, i -> beside(r, round(c.rnd.nextDouble() * 6, 1.6))));
		ways(1, "far", "has a double some way off that does everything it does", farm, (c, r) -> copy(c, r, 1800, 1, PLAIN, i -> beside(r, round(c.rnd.nextDouble() * 6, 7))));
		ways(2, "late", "is followed by another that does everything it did two seconds ago", farm, (c, r) -> copy(c, r, 1800, 1, PLAIN, i -> late(r, Vec3.ZERO, 40)));
		ways(2, "opposite", "has a double that goes the other way whenever it moves", farm, (c, r) -> {
			if (r == null) {
				return false;
			}
			Vec3 from = r.position(), by = round(c.rnd.nextDouble() * 6, 3);
			return copy(c, r, 1800, 1, PLAIN, i -> n -> {
				Vec3 gone = r.position().subtract(from);
				return new Strange.Pose(grounded(n, from.add(by).subtract(gone.x, -gone.y, gone.z)), r.getYHeadRot() + 180, r.getXRot());
			});
		});
		ways(3, "stacked", "has itself standing on its back", farm, (c, r) -> copy(c, r, 1200, 1, PLAIN, i -> n -> new Strange.Pose(r.position().add(0, r.getBbHeight(), 0), r.getYHeadRot(), r.getXRot())));
		ways(3, "nose", "is nose to nose with itself, whichever way it turns", odd, (c, r) -> copy(c, r, 1200, 1, PLAIN, i -> n -> {
			Vec3 way = Vec3.directionFromRotation(0, r.getYHeadRot());
			return new Strange.Pose(grounded(n, r.position().add(way.scale(r.getBbWidth() + 0.7))), r.getYHeadRot() + 180, r.getXRot());
		}));
		ways(5, "queue", "has three more of itself behind it, each a second behind the last", odd, (c, r) -> copy(c, r, 1200, 3, PLAIN, i -> late(r, Vec3.ZERO, 20 + i * 20)));
		ways(4, "upside down", "has an upside-down double floating over it, doing the same", odd, (c, r) -> copy(c, r, 900, 1, UPSIDE_DOWN, i -> n -> new Strange.Pose(r.position().add(0, r.getBbHeight() + 0.1, 0), r.getYHeadRot(), r.getXRot())));
		ways(4, "tiny", "has a tiny itself riding on its head", odd, (c, r) -> copy(c, r, 900, 1, e -> Walkers.scale(e, 0.3), i -> n -> new Strange.Pose(r.position().add(0, r.getBbHeight(), 0), r.getYHeadRot(), r.getXRot())));
		ways(5, "giant", "has a giant itself behind it, doing the same", odd, (c, r) -> {
			Vec3 away = r == null ? null : r.position().subtract(c.p.position()).multiply(1, 0, 1).normalize().scale(9);
			return r != null && copy(c, r, 700, 1, e -> Walkers.scale(e, 5), i -> beside(r, away));
		});
		ways(5, "ring", "has eight of itself in a ring round it, all in step", odd, (c, r) -> copy(c, r, 700, 8, PLAIN, i -> beside(r, round(Math.PI * i / 4, 3))));
		person(3, "beside", "has a twin next to them, in perfect step", (c, r) -> copy(c, r, 900, 1, PLAIN, i -> beside(r, round(c.rnd.nextDouble() * 6, 1.3))));
		person(3, "late", "is followed by themselves, two seconds behind", (c, r) -> copy(c, r, 900, 1, PLAIN, i -> late(r, Vec3.ZERO, 40)));
		person(4, "nose", "is nose to nose with themselves", (c, r) -> copy(c, r, 700, 1, PLAIN, i -> n -> new Strange.Pose(grounded(n, r.position().add(Vec3.directionFromRotation(0, r.getYHeadRot()).scale(1.2))), r.getYHeadRot() + 180, r.getXRot())));
		person(4, "tiny", "has a tiny version of themselves on their head", (c, r) -> copy(c, r, 700, 1, e -> Walkers.scale(e, 0.3), i -> n -> new Strange.Pose(r.position().add(0, 1.8, 0), r.getYHeadRot(), r.getXRot())));
		person(5, "ring", "is in the middle of a ring of themselves", (c, r) -> copy(c, r, 600, 8, PLAIN, i -> beside(r, round(Math.PI * i / 4, 3))));
		person(5, "giant", "has a giant version of themselves standing behind them", (c, r) -> copy(c, r, 600, 1, e -> Walkers.scale(e, 5), i -> beside(r, r.position().subtract(c.p.position()).multiply(1, 0, 1).normalize().scale(9))));
	}

	private static void person(int level, String id, String text, Way way) {
		twin(level, "friend " + id, "a friend they can see " + text, c -> {
			ServerPlayer friend = c.one(c.watched(ServerPlayer.class, 30, f -> !f.isSpectator()), false);
			return friend != null && way.show(c, friend);
		});
	}

	// ---- things in step with them

	/** Something away from them that does whatever they do. {@code x} and {@code z} say which way it goes when they go. */
	private static boolean mimic(Ctx c, String mob, double angle, int near, int far, int ticks, double x, double z, boolean moves, Consumer<Entity> setup) {
		Vec3 at = c.standing(angle, angle > 0 ? 110 : 45, near, far), from = c.p.position();
		if (at == null) {
			return false;
		}
		// "Towards them" is worked out once, from where they each started.
		Vec3 to = from.subtract(at).multiply(1, 0, 1).normalize(), side = new Vec3(-to.z, 0, to.x);
		float mirror = Strange.yaw(to);
		return Strange.puppet(c, Fx.mob(mob), ticks, e -> {
			Fx.lookLike(e, c.p);
			setup.accept(e);
		}, n -> {
			Vec3 gone = n.p.position().subtract(from);
			double on = gone.dot(to) * z, across = gone.dot(side) * x;
			Vec3 now = moves ? at.add(to.scale(on)).add(side.scale(across)) : at;
			if (now.distanceTo(n.p.position()) < 1.8) {
				return null;
			}
			Vec3 floor = n.floor(now);
			// Facing the same way, or as a reflection would.
			float yaw = z < 0 ? 2 * mirror + 180 - n.p.getYHeadRot() : x < 0 ? n.p.getYHeadRot() + 180 : n.p.getYHeadRot();
			return new Strange.Pose((floor == null ? now : floor).add(0, moves ? hop(n) : 0, 0), yaw, n.p.getXRot());
		}) != null;
	}

	/** Walks exactly where they walked, that many ticks later, never closer than that. */
	private static boolean trail(Ctx c, String mob, int late, int ticks, Consumer<Entity> setup) {
		ArrayDeque<Strange.Pose> film = new ArrayDeque<>();
		var level = c.level;
		c.repeat(1, ticks, n -> {
			if (n.level != level) {
				return false;
			}
			film.addLast(new Strange.Pose(n.p.position(), n.p.getYHeadRot(), n.p.getXRot()));
			if (film.size() < (Ctx.hurry ? 3 : late) || film.getFirst().at().distanceTo(n.p.position()) < 2 && !Ctx.hurry) {
				if (film.size() > late) {
					film.removeFirst();
				}
				return true;
			}
			Strange.puppet(n, Fx.mob(mob), ticks, e -> {
				Fx.lookLike(e, n.p);
				setup.accept(e);
			}, m -> {
				film.addLast(new Strange.Pose(m.p.position(), m.p.getYHeadRot(), m.p.getXRot()));
				Strange.Pose next = film.removeFirst();
				// Stops rather than walking into them.
				if (next.at().distanceTo(m.p.position()) < 1.5) {
					return null;
				}
				return next;
			});
			return false;
		});
		return true;
	}

	private static void mimics() {
		for (String mob : "cow sheep pig chicken cat rabbit horse villager".split(" ")) {
			twin(1, "head " + mob, Strange.a(mob) + " in the distance turns its head exactly when they turn theirs", c -> mimic(c, mob, 180, 14, 22, 1800, 1, 1, false, PLAIN));
			twin(2, "step " + mob, Strange.a(mob) + " in the distance walks when they walk and stops when they stop", c -> mimic(c, mob, 180, 12, 18, 1500, 1, 1, true, PLAIN));
			twin(4, "mirror " + mob, Strange.a(mob) + " mirrors them: comes closer when they do, backs off when they do, and jumps when they jump", c -> mimic(c, mob, 180, 12, 18, 1200, 1, -1, true, PLAIN));
		}
		for (String mob : "zombie skeleton enderman creeper iron_golem snow_golem witch wandering_trader".split(" ")) {
			twin(5, "mirror " + mob, Strange.a(mob) + " mirrors every move they make, jumps and all", c -> mimic(c, mob, 0, 10, 15, 900, 1, -1, true, PLAIN));
		}
		for (String s : "2:chicken:30 2:cat:30 2:pig:20 2:rabbit:20 2:sheep:30 3:cow:10 3:villager:10 3:chicken:5 3:wolf:10 3:horse:20 4:zombie:10 4:villager:5 4:iron_golem:10 4:enderman:20 4:armor_stand:5 5:mannequin:2 5:mannequin:5 5:mannequin:10 5:mannequin:30 5:mannequin:60".split(" ")) {
			String[] a = s.split(":");
			int late = Integer.parseInt(a[2]);
			twin(Integer.parseInt(a[0]), "trail " + a[1] + " " + late, who(a[1]) + " walks exactly where they walked, turning where they turned, " + Strange.time(late * 20) + " behind",
					c -> trail(c, a[1], late * 20, 2400, PLAIN));
		}
		twin(5, "me mirror", "a copy of them mirrors every move they make, like a mirror with no glass", c -> mimic(c, "mannequin", 0, 8, 12, 900, 1, -1, true, PLAIN));
		twin(5, "me step", "a copy of them walks ahead, doing exactly what they do", c -> mimic(c, "mannequin", 0, 7, 10, 900, 1, 1, true, PLAIN));
		twin(5, "me opposite", "a copy of them goes left when they go right, and right when they go left", c -> mimic(c, "mannequin", 0, 8, 12, 900, -1, 1, true, PLAIN));
		twin(5, "me upside down", "a copy of them does everything they do, upside down", c -> mimic(c, "mannequin", 0, 8, 12, 900, 1, 1, true, UPSIDE_DOWN));
		twin(5, "me above", "a copy of them walks about in the air just over their head", c -> c.clear(c.p.getEyePosition().add(0, 3, 0)) && Strange.puppet(c, Fx.mob("mannequin"), 900, e -> Fx.lookLike(e, c.p),
				n -> new Strange.Pose(n.p.position().add(0, 2.6, 0), n.p.getYHeadRot(), n.p.getXRot())) != null);
		twin(5, "me ring", "six copies of them stand round them in a ring, moving as they move", c -> {
			for (int i = 0; i < 6; i++) {
				Vec3 by = round(Math.PI * i / 3, 5);
				Strange.puppet(c, Fx.mob("mannequin"), 600, e -> Fx.lookLike(e, c.p), n -> new Strange.Pose(grounded(n, n.p.position().add(by)), n.p.getYHeadRot(), n.p.getXRot()));
			}
			return true;
		});
		twin(5, "me giant", "a giant copy of them on the horizon does whatever they do", c -> c.openSky() && mimic(c, "mannequin", 0, 28, 36, 700, 1, -1, true, e -> Walkers.scale(e, 8)));
	}

	// ---- second footsteps

	private static void steps(int level, String id, String text, double angle, double away, double up, String on, int late, float pitch, double stride) {
		twin(level, "steps " + id, text, c -> {
			double[] gone = {0};
			Vec3[] last = {c.p.position()};
			c.repeat(1, 1800, n -> {
				double moved = n.p.position().subtract(last[0]).horizontalDistance();
				last[0] = n.p.position();
				gone[0] += moved < 2 && n.p.onGround() ? moved : 0;
				if (gone[0] >= stride) {
					gone[0] = 0;
					n.later(Math.max(1, late), m -> Fx.play(m.p, on == null ? Strange.noise(m, On.STOP, m.p.position()) : on, m.offset(angle, away, up), 0.6f, pitch));
				}
				return true;
			});
			return true;
		});
	}

	private static void feet() {
		steps(1, "left", "their footsteps also come from a few blocks to the left, in perfect step", -90, 4, 0, null, 0, 1, 2);
		steps(1, "right", "their footsteps also come from a few blocks to the right, in perfect step", 90, 4, 0, null, 0, 1, 2);
		steps(1, "ahead", "their footsteps also come from just ahead of them", 0, 5, 0, null, 0, 1, 2);
		steps(1, "above", "their footsteps also come from right overhead", 0, 0, 5, null, 0, 1, 2);
		steps(1, "below", "their footsteps also come from under the floor", 0, 0, -5, null, 0, 0.9f, 2);
		steps(1, "beat late", "their footsteps have an echo half a step late", 180, 3, 0, null, 5, 1, 2);
		steps(2, "wood", "somebody walks in step with them, on wood", -90, 4, 0, "block.wood.step", 0, 1, 2);
		steps(2, "snow", "somebody walks in step with them, on snow", 90, 4, 0, "block.snow.step", 0, 1, 2);
		steps(2, "metal", "somebody walks in step with them, on metal, overhead", 0, 0, 5, "block.metal.step", 0, 1, 2);
		steps(2, "ladder", "somebody climbs a ladder whenever they walk", 180, 4, 0, "block.ladder.step", 0, 1, 2);
		steps(2, "extra", "they seem to have twice as many feet", 180, 1, 0, null, 0, 1.1f, 0.9);
		steps(3, "heavy", "something very heavy walks in step with them, behind", 180, 9, 0, "entity.iron_golem.step", 0, 0.5f, 3);
		steps(3, "hooves", "a horse trots in step with them, right beside them", -90, 2.5, 0, "entity.horse.step", 0, 1, 1);
		steps(3, "wet", "their feet squelch, wherever they walk", 0, 0, 0, "block.slime_block.step", 0, 1, 2);
		steps(4, "giant", "the ground booms with every step they take", 0, 0, 0, "entity.warden.step", 0, 0.5f, 2);
	}

	public static void add() {
		animals();
		mimics();
		feet();
	}
}
