package io.github.somethingsoff.pranks;

import io.github.somethingsoff.Ctx;
import io.github.somethingsoff.Fx;
import io.github.somethingsoff.Kind;
import io.github.somethingsoff.Library;
import io.github.somethingsoff.Triggers;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Things that aren't there, going for a walk. Only the victim sees them. */
public final class Walkers {
	private static final Consumer<Entity> PLAIN = e -> {
	};

	private Walkers() {
	}

	private static void walker(int level, String id, String text, Predicate<Ctx> act) {
		Library.add(level, Kind.WALKER, id, text, act::test);
	}

	/** A walk across in front of them, from one side to the other. */
	private static List<Vec3> across(Ctx c, double near, double far, double step) {
		for (int tries = 0; tries < 8; tries++) {
			int side = c.rnd.nextBoolean() ? 1 : -1;
			double away = near + c.rnd.nextDouble() * (far - near);
			Vec3 from = c.floor(c.offset(-55 * side, away, 0));
			if (from != null) {
				List<Vec3> path = c.path(from, c.offset(55 * side, away, 0), step);
				if (path.size() * step > 9 && c.mostly(path, 0.6)) {
					return path;
				}
			}
		}
		return null;
	}

	private static Entity send(Ctx c, String mob, List<Vec3> path, int period, int start, boolean backwards, Consumer<Entity> setup) {
		int arrives = path.size() * period + start + 20;
		Entity e = Fx.ghost(c, Fx.mob(mob), path.getFirst(), arrives + 1200, 3.5, false, setup);
		if (e != null) {
			// Popping out of existence in plain sight gives the game away, so it waits for them to look elsewhere.
			c.later(arrives, n -> n.repeat(5, 1160, m -> {
				if (m.looking(e.position().add(0, 1, 0))) {
					return true;
				}
				gone(m, e);
				return false;
			}));
			if (start == 0) {
				Fx.walk(c, e, path, period, backwards);
			} else {
				c.later(start, n -> Fx.walk(n, e, path, period, backwards));
			}
		}
		return e;
	}

	private static void gone(Ctx c, Entity e) {
		Fx.send(c.p, new net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket(e.getId()));
	}

	private static List<Vec3> raised(List<Vec3> path, double from, double to) {
		List<Vec3> out = new ArrayList<>();
		for (int i = 0; i < path.size(); i++) {
			out.add(path.get(i).add(0, from + (to - from) * i / path.size(), 0));
		}
		return out;
	}

	private static List<Vec3> reversed(List<Vec3> path) {
		return path.reversed();
	}

	static void scale(Entity e, double size) {
		if (e instanceof LivingEntity living && living.getAttribute(Attributes.SCALE) != null) {
			living.getAttribute(Attributes.SCALE).setBaseValue(size);
		}
	}

	/** Holds one lookalike of someone, walking wherever {@code path} goes. */
	private static boolean copy(Ctx c, ServerPlayer who, List<Vec3> path, int period) {
		return path != null && path.size() > 6 && send(c, "mannequin", path, period, 0, false, e -> Fx.lookLike(e, who)) != null;
	}

	/** A stretch of somebody's real walk from a while ago that passes 7 to 30 blocks from the victim. */
	private static List<Vec3> memory(Ctx c, ServerPlayer who, boolean heard) {
		List<Triggers.Spot> all = Triggers.trail(who.getUUID());
		int length = 80;
		List<Integer> starts = new ArrayList<>();
		for (int i = 0; i + length < all.size() - 200; i += 10) {
			starts.add(i);
		}
		while (!starts.isEmpty()) {
			int start = starts.remove(c.rnd.nextInt(starts.size()));
			List<Triggers.Spot> part = all.subList(start, start + length);
			double nearest = part.stream().mapToDouble(s -> s.at().distanceTo(c.p.position())).min().orElse(0);
			double moved = part.getFirst().at().distanceTo(part.getLast().at());
			if (nearest > 7 && nearest < 30 && moved > 8 && part.stream().allMatch(s -> s.world() == c.level)) {
				List<Vec3> path = part.stream().map(Triggers.Spot::at).toList();
				// Heard, not seen, means near rather than in sight.
				if (heard ? path.stream().filter(at -> at.distanceTo(c.p.position()) < 14).count() > length / 3 : c.mostly(path, 0.4)) {
					return path;
				}
			}
		}
		return null;
	}

	public static void add() {
		for (String s : "cow:1 pig:1 sheep:1 chicken:1 rabbit:1 wolf:1 cat:1 horse:2 fox:2 goat:2 villager:2 iron_golem:3 wandering_trader:2 mooshroom:3 camel:3 panda:3 polar_bear:3 snow_golem:3 armor_stand:4 strider:4 warden:5".split(" ")) {
			String mob = s.split(":")[0];
			walker(s.charAt(s.length() - 1) - '0', "past " + mob, "a " + mob.replace('_', ' ') + " that isn't there walks past", c -> {
				var path = across(c, 13, 20, 0.22);
				return path != null && send(c, mob, path, 2, 0, false, PLAIN) != null;
			});
		}
		for (String s : "cow:3 pig:3 sheep:3 chicken:3 villager:3 wolf:3 horse:3 iron_golem:4".split(" ")) {
			String mob = s.split(":")[0];
			walker(s.charAt(s.length() - 1) - '0', "moonwalk " + mob, "a " + mob.replace('_', ' ') + " walks past backwards", c -> {
				var path = across(c, 13, 19, 0.2);
				return path != null && send(c, mob, path, 2, 0, true, PLAIN) != null;
			});
		}
		for (String s : "cow pig chicken villager sheep snow_golem".split(" ")) {
			walker(3, "sprint " + s, "a " + s.replace('_', ' ') + " crosses their view at a ridiculous speed", c -> {
				var path = across(c, 16, 24, 1.3);
				return path != null && send(c, s, path, 1, 0, false, PLAIN) != null;
			});
			walker(4, "rises " + s, "a " + s.replace('_', ' ') + " walks along, then slowly up into the sky", c -> {
				var path = across(c, 14, 20, 0.2);
				if (path == null) {
					return false;
				}
				int half = path.size() / 2;
				List<Vec3> all = new ArrayList<>(path.subList(0, half));
				all.addAll(raised(path.subList(half, path.size()), 0, 14));
				return send(c, s, all, 2, 0, false, PLAIN) != null;
			});
			walker(4, "sinks " + s, "a " + s.replace('_', ' ') + " walks down into the ground as if there were stairs", c -> {
				var path = across(c, 11, 16, 0.18);
				return path != null && send(c, s, raised(path, 0, -4), 2, 0, false, PLAIN) != null;
			});
		}
		for (String s : "villager cat chicken wandering_trader iron_golem cow".split(" ")) {
			walker(3, "visits " + s, "a " + s.replace('_', ' ') + " walks up, stops, thinks better of it and leaves", c -> {
				Vec3 from = c.standing(20, 40, 17, 22);
				if (from == null) {
					return false;
				}
				Vec3 to = c.p.position().add(from.subtract(c.p.position()).normalize().scale(6));
				var path = c.path(from, to, 0.2);
				if (path.size() < 40) {
					return false;
				}
				Entity e = Fx.ghost(c, Fx.mob(s), from, path.size() * 4 + 90, 3.5, false, PLAIN);
				if (e == null) {
					return false;
				}
				Fx.walk(c, e, path, 2, false);
				c.later(path.size() * 2 + 10, n -> {
					Fx.face(e, n.p.getEyePosition());
					Fx.turn(n.p, e);
				});
				c.later(path.size() * 2 + 50, n -> Fx.walk(n, e, reversed(path), 2, false));
				return true;
			});
		}
		for (String s : "zombie:4 villager:4 chicken:4 armor_stand:4 enderman:5 creeper:5".split(" ")) {
			String mob = s.split(":")[0];
			walker(s.charAt(s.length() - 1) - '0', "statue " + mob, "a " + mob.replace('_', ' ') + " that only moves when they aren't looking", c -> {
				Vec3 from = c.standing(180, 60, 14, 18);
				if (from == null) {
					return false;
				}
				Entity e = Fx.ghost(c, Fx.mob(mob), from, 1200, 2.5, false, PLAIN);
				if (e == null) {
					return false;
				}
				c.repeat(4, 1200, n -> {
					Vec3 gap = n.p.position().subtract(e.position());
					if (!n.looking(e.position().add(0, 1, 0)) && gap.horizontalDistance() > 3.5) {
						Vec3 next = n.floor(e.position().add(gap.normalize().scale(0.45)));
						if (next != null) {
							Fx.face(e, n.p.getEyePosition());
							Fx.moveTo(n.p, e, next);
						}
					}
					return true;
				});
				return true;
			});
		}
		for (String s : "chicken:4 cat:3 bat:3 allay:4 pig:4".split(" ")) {
			String mob = s.split(":")[0];
			walker(s.charAt(s.length() - 1) - '0', "orbit " + mob, "a " + mob + " walks in one big circle around them", c -> {
				Vec3 middle = c.p.position();
				List<Vec3> path = new ArrayList<>();
				for (int i = 0; i <= 160; i++) {
					double turn = Math.PI * 2 * i / 160;
					Vec3 at = c.floor(middle.add(Math.cos(turn) * 7, 0, Math.sin(turn) * 7));
					if (at == null) {
						return false;
					}
					path.add(at);
				}
				return c.mostly(path, 0.4) && send(c, mob, path, 2, 0, false, PLAIN) != null;
			});
		}
		walker(3, "square", "a chicken walks in a perfect square", c -> {
			Vec3 at = c.standing(0, 40, 10, 14);
			if (at == null) {
				return false;
			}
			List<Vec3> path = new ArrayList<>();
			Vec3 from = at;
			for (Vec3 side : List.of(new Vec3(4, 0, 0), new Vec3(0, 0, 4), new Vec3(-4, 0, 0), new Vec3(0, 0, -4))) {
				path.addAll(c.path(from, from.add(side), 0.2));
				from = from.add(side);
			}
			return path.size() > 70 && send(c, "chicken", path, 2, 0, false, PLAIN) != null;
		});
		walker(2, "pacing", "a villager paces up and down in the distance", c -> {
			Vec3 at = c.standing(0, 50, 17, 24);
			if (at == null) {
				return false;
			}
			var there = c.path(at, at.add(5, 0, 0), 0.2);
			if (there.size() < 20) {
				return false;
			}
			List<Vec3> path = new ArrayList<>();
			for (int i = 0; i < 4; i++) {
				path.addAll(there);
				path.addAll(reversed(there));
			}
			return send(c, "villager", path, 2, 0, false, PLAIN) != null;
		});
		for (String s : "cow pig sheep".split(" ")) {
			walker(3, "deja vu " + s, "a " + s + " walks past. Then the same " + s + " walks past again", c -> {
				var path = across(c, 12, 17, 0.25);
				Entity first = path == null ? null : send(c, s, path, 2, 0, false, PLAIN);
				if (first == null) {
					return false;
				}
				c.later(path.size() * 2 + 80, n -> {
					gone(n, first);
					send(n, s, path, 2, 0, false, PLAIN);
				});
				return true;
			});
		}
		walker(3, "chase", "a fox chases a chicken past. A moment later the chicken chases the fox back", c -> {
			var path = across(c, 13, 19, 0.45);
			if (path == null) {
				return false;
			}
			send(c, "chicken", path, 2, 0, false, PLAIN);
			send(c, "fox", path, 2, 10, false, PLAIN);
			c.later(path.size() * 2 + 60, n -> {
				send(n, "fox", reversed(path), 2, 0, false, PLAIN);
				send(n, "chicken", reversed(path), 2, 10, false, PLAIN);
			});
			return true;
		});
		walker(3, "meeting", "two villagers meet, nod, and walk off the way they came", c -> {
			var path = across(c, 13, 18, 0.2);
			if (path == null) {
				return false;
			}
			int half = path.size() / 2 - 3;
			var left = path.subList(0, half);
			var right = reversed(path).subList(0, half);
			for (var side : List.of(left, right)) {
				List<Vec3> all = new ArrayList<>(side);
				for (int i = 0; i < 25; i++) {
					all.add(side.getLast());
				}
				all.addAll(reversed(side));
				send(c, "villager", all, 2, 0, false, PLAIN);
			}
			c.later(half * 2 + 20, n -> Fx.play(n.p, "entity.villager.yes", left.getLast(), 0.8f, 1));
			return true;
		});
		for (String s : "chicken:4 pig:4 villager:4 cow:5 cat:4".split(" ")) {
			String mob = s.split(":")[0];
			walker(s.charAt(s.length() - 1) - '0', "parade " + mob, "six " + mob + "s walk past in a neat line", c -> {
				var path = across(c, 11, 16, 0.2);
				if (path == null) {
					return false;
				}
				for (int i = 0; i < 6; i++) {
					send(c, mob, path, 2, i * 16, false, PLAIN);
				}
				return true;
			});
			walker(5, "big to small " + mob, "a line of " + mob + "s walks past, each one smaller than the last", c -> {
				var path = across(c, 13, 18, 0.2);
				if (path == null) {
					return false;
				}
				for (int i = 0; i < 7; i++) {
					double size = 2.6 * Math.pow(0.7, i);
					send(c, mob, path, 2, i * 20, false, e -> scale(e, size));
				}
				return true;
			});
		}
		walker(4, "counting sheep", "sheep hop over a fence that isn't there, one after another", c -> {
			var path = across(c, 11, 16, 0.22);
			if (path == null) {
				return false;
			}
			int middle = path.size() / 2;
			List<Vec3> hop = new ArrayList<>();
			for (int i = 0; i < path.size(); i++) {
				double up = 1 - Math.pow((i - middle) / 5.0, 2);
				hop.add(path.get(i).add(0, Math.max(0, up * 1.5), 0));
			}
			for (int i = 0; i < 8; i++) {
				send(c, "sheep", hop, 2, i * 34, false, PLAIN);
			}
			return true;
		});
		walker(5, "torch march", "ten villagers march past holding torches", c -> {
			var path = across(c, 12, 17, 0.16);
			if (path == null) {
				return false;
			}
			for (int i = 0; i < 10; i++) {
				send(c, "zombie_villager", path, 2, i * 14, false, e -> ((LivingEntity) e).setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Fx.item("torch"))));
			}
			return true;
		});
		walker(4, "air", "a cow walks past, three blocks off the ground", c -> {
			var path = across(c, 13, 18, 0.2);
			return path != null && send(c, "cow", raised(path, 3, 3), 2, 0, false, PLAIN) != null;
		});
		walker(4, "stand walks", "an armour stand slides past at walking speed", c -> {
			var path = across(c, 10, 15, 0.16);
			return path != null && send(c, "armor_stand", path, 2, 0, false, e -> ((LivingEntity) e).setItemSlot(EquipmentSlot.HEAD, new ItemStack(Fx.item("leather_helmet")))) != null;
		});
		walker(3, "item crawls", "a dropped piece of bread slides off by itself", c -> {
			Vec3 at = c.standing(0, 30, 5, 7);
			if (at == null) {
				return false;
			}
			Vec3 away = at.subtract(c.p.position()).normalize().scale(9);
			var path = c.path(at, at.add(away), 0.12);
			return path.size() > 30 && send(c, "item", path, 2, 0, false, e -> ((net.minecraft.world.entity.item.ItemEntity) e).setItem(new ItemStack(Fx.item("bread")))) != null;
		});
		walker(4, "diamond runs", "a dropped diamond moves away every time they get close, five times", c -> {
			Vec3 at = c.standing(0, 30, 7, 9);
			if (at == null) {
				return false;
			}
			Entity e = Fx.ghost(c, Fx.mob("item"), at, 1200, 0, false, i -> ((net.minecraft.world.entity.item.ItemEntity) i).setItem(new ItemStack(Fx.item("diamond"))));
			if (e == null) {
				return false;
			}
			int[] moves = {0};
			c.repeat(4, 1200, n -> {
				if (n.p.position().distanceTo(e.position()) < 3.5) {
					if (moves[0]++ == 5) {
						Fx.send(n.p, new net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket(e.getId()));
						Fx.play(n.p, "entity.chicken.egg", e.position(), 0.8f, 1);
						return false;
					}
					Vec3 next = n.standing(n.rnd.nextInt(80) - 40, 20, 6, 9);
					if (next != null) {
						Fx.moveTo(n.p, e, next);
					}
				}
				return true;
			});
			return true;
		});

		// People, or something like them.
		walker(3, "friend jogs", "a friend jogs past, though they're somewhere else", c -> {
			ServerPlayer friend = c.absentFriend();
			return friend != null && copy(c, friend, across(c, 18, 26, 0.5), 2);
		});
		walker(4, "friend moonwalks", "a friend walks past backwards, though they're somewhere else", c -> {
			ServerPlayer friend = c.absentFriend();
			var path = friend == null ? null : across(c, 13, 18, 0.2);
			return path != null && send(c, "mannequin", path, 2, 0, true, e -> Fx.lookLike(e, friend)) != null;
		});
		walker(4, "friend escorted", "a friend walks past, followed closely by a chicken", c -> {
			ServerPlayer friend = c.absentFriend();
			var path = friend == null ? null : across(c, 15, 21, 0.25);
			if (path == null) {
				return false;
			}
			send(c, "mannequin", path, 2, 0, false, e -> Fx.lookLike(e, friend));
			return send(c, "chicken", path, 2, 8, false, PLAIN) != null;
		});
		walker(3, "friend replay", "a friend's real walk from a few minutes ago happens again, without the friend", c -> {
			ServerPlayer friend = c.absentFriend();
			return friend != null && copy(c, friend, memory(c, friend, false), 5);
		});
		walker(4, "own replay", "a copy of them walks exactly where they walked a few minutes ago", c -> copy(c, c.p, memory(c, c.p, false), 5));
		walker(4, "own footsteps", "footsteps follow the route they took a few minutes ago", c -> {
			var path = memory(c, c.p, true);
			if (path == null) {
				return false;
			}
			for (int i = 0; i < path.size(); i += 2) {
				Vec3 at = path.get(i);
				c.later(1 + i * 5, n -> Fx.play(n.p, "block.grass.step", at, 1, 1));
			}
			return true;
		});
		walker(5, "own army", "eight copies of them jog past in a line", c -> {
			var path = across(c, 12, 16, 0.35);
			if (path == null) {
				return false;
			}
			for (int i = 0; i < 8; i++) {
				send(c, "mannequin", path, 2, i * 10, false, e -> Fx.lookLike(e, c.p));
			}
			return true;
		});
		walker(5, "traffic", "every kind of animal charges past at once", c -> {
			boolean any = false;
			for (String mob : "cow pig sheep chicken horse goat llama camel panda fox wolf rabbit".split(" ")) {
				var path = across(c, 9, 22, 0.4 + c.rnd.nextDouble() * 0.3);
				any |= path != null && send(c, mob, path, 2, c.rnd.nextInt(60), false, PLAIN) != null;
			}
			return any;
		});
	}
}
