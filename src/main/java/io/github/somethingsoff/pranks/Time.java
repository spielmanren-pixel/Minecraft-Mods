package io.github.somethingsoff.pranks;

import io.github.somethingsoff.Ctx;
import io.github.somethingsoff.Fx;
import io.github.somethingsoff.Kind;
import io.github.somethingsoff.Library;
import io.github.somethingsoff.Safe;
import io.github.somethingsoff.Triggers;
import io.github.somethingsoff.Triggers.On;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundBlockEventPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Things happening again, too early, too slowly, or not at all. */
public final class Time {
	private Time() {
	}

	private static void time(int level, String id, String text, Predicate<Ctx> act) {
		Library.add(level, Kind.TIME, id, text, act::test);
	}

	// ---- blocks that come back

	/** Level, how long it takes, whether it waits for them to look away, and what comes back if not the same block. */
	private static final String BACK = """
			1|1200|away| 1|3600|away| 2|600|away| 2|1200|away|mossy_cobblestone 2|1200|away|gravel 3|200|away| 3|600|here| 3|300|away|coarse_dirt 3|300|away|glass 3|300|away|oak_planks
			4|60|here| 4|200|here| 4|200|away|crafting_table 4|200|away|carved_pumpkin 4|100|here|sand 5|10|here| 5|40|here|tnt 5|40|here|cake 5|40|here|diamond_block
			""";

	private static void back() {
		for (String s : BACK.strip().split("\\s+")) {
			String[] a = s.split("\\|", -1);
			int wait = Integer.parseInt(a[1]);
			boolean away = a[2].equals("away");
			BlockState other = a[3].isEmpty() ? null : Fx.block(a[3]).defaultBlockState();
			time(Integer.parseInt(a[0]), "back " + a[1] + a[2] + a[3], (other == null ? "blocks they break are back" : "where they break a block, there's " + Strange.a(a[3]))
					+ " " + (wait == 10 ? "half a second" : Strange.time(wait)) + " later" + (away ? ", next time they look" : "") + ". Gone again when they get close", c -> {
				Triggers.attempt(c, On.BREAK, wait < 100 ? 12 : 6, 10, n -> {
					var all = Triggers.dug(n.id());
					if (all.isEmpty()) {
						return false;
					}
					var dug = all.getLast();
					Vec3 at = Vec3.atCenterOf(dug.pos());
					Consumer<Ctx> put = m -> {
						if (m.level == dug.world() && m.level.getBlockState(dug.pos()).isAir() && !m.p.getBoundingBox().inflate(0.1).intersects(new AABB(dug.pos()))) {
							Strange.set(m.p, dug.pos(), other == null ? dug.was() : other);
							Strange.restore(m, List.of(dug.pos()), 1200);
							// They may well still be standing next to it, so give them a moment to see it.
							m.later(60, x -> Fx.fakeBlock(x, dug.pos(), other == null ? dug.was() : other, 1100, true));
						}
					};
					n.later(wait, m -> {
						if (m.p.position().distanceTo(at) < 24) {
							if (away) {
								Strange.away(m, at, put);
							} else {
								put.accept(m);
							}
						}
					});
					return true;
				});
				return true;
			});
		}
	}

	// ---- noises that come back

	/** Level, what they did, and how long until it's heard again. */
	private static final String ECHOES = """
			1|JUMP|60 1|LAND|100 1|BREAK|200 1|OPEN|600 1|CLOSE|400 1|EAT|1200 1|DROP|300 1|TOUCH|200 1|HIT|600 1|WATER|600
			2|BREAK|60 2|OPEN|200 2|CLOSE|100 2|EAT|300 2|HIT|100 2|LAND|40 2|TOUCH|60 2|HURT|600 2|SNEAK|40 2|SPRINT|60
			3|BREAK|20 3|OPEN|60 3|EAT|60 3|HIT|20 3|HURT|100 3|JUMP|20 3|WATER|60 3|DROP|40
			""";

	private static boolean heard(Ctx n, On on, Vec3 at, float volume, float pitch) {
		String noise = Strange.noise(n, on, at);
		if (noise == null || n.p.position().distanceTo(at) > 14) {
			return false;
		}
		Fx.play(n.p, noise, at, volume, pitch);
		return true;
	}

	/** Plays back what they did in the last {@code ago} ticks, where they did it. */
	private static void replay(int level, String id, String text, int ago, double speed, boolean backwards, float volume, float pitch) {
		time(level, "replay " + id, text, c -> {
			Predicate<Ctx> ready = n -> doings(n, ago).size() >= 4;
			c.when(6, ready, n -> {
				long now = Triggers.now();
				for (var did : doings(n, ago)) {
					long when = backwards ? now - did.when() : did.when() - (now - ago);
					n.later(1 + (int) (when / speed), m -> heard(m, did.on(), did.at(), volume, pitch));
				}
			});
			return true;
		});
	}

	private static List<Triggers.Did> doings(Ctx n, int ago) {
		return Triggers.journal(n.id()).stream().filter(d -> d.when() > Triggers.now() - ago && d.world() == n.level && d.at().distanceTo(n.p.position()) < 14 && Strange.noise(n, d.on(), d.at()) != null).toList();
	}

	private static void echoes() {
		for (String s : ECHOES.strip().split("\\s+")) {
			String[] a = s.split("\\|");
			On on = On.valueOf(a[1]);
			int level = Integer.parseInt(a[0]), wait = Integer.parseInt(a[2]);
			time(level, "echo " + a[1] + " " + wait, Strange.time(wait) + " after they " + on.text + ", the sound of it comes again from the same spot, with nobody there", c -> {
				Triggers.attempt(c, on, level * 3, 10, n -> {
					Vec3 at = n.p.position();
					n.later(wait, m -> heard(m, on, at, level > 1 ? 0.8f : 0.45f, 1));
					return true;
				});
				return true;
			});
		}
		for (String s : "3|100 3|200 4|60 4|400 5|20".split(" ")) {
			int level = s.charAt(0) - '0', wait = Integer.parseInt(s.substring(2));
			time(level, "live echo " + wait, "for three minutes, everything they do is heard again " + Strange.time(wait) + " later, exactly where they did it", c -> {
				long[] from = {Triggers.now()};
				c.repeat(2, 3600, n -> {
					long upTo = Triggers.now() - wait;
					for (var did : Triggers.journal(n.id())) {
						if (did.when() > from[0] && did.when() <= upTo && did.world() == n.level) {
							heard(n, did.on(), did.at(), 0.9f, 1);
						}
					}
					from[0] = Math.max(from[0], upTo);
					return true;
				});
				return true;
			});
		}
		replay(2, "faint", "the noise of the last ten seconds plays again, faintly, where it all happened", 200, 1, false, 0.35f, 1);
		replay(3, "again", "the noise of the last twenty seconds plays again, where it all happened", 400, 1, false, 0.9f, 1);
		replay(3, "backwards", "the noise of the last fifteen seconds plays again, last thing first", 300, 1, true, 0.8f, 0.8f);
		replay(4, "fast", "the noise of the last thirty seconds plays again, all in five seconds", 600, 6, false, 1, 1.4f);
		replay(4, "slow", "the noise of the last eight seconds plays again, at a third of the speed", 160, 0.33, false, 1, 0.5f);
		replay(5, "all at once", "the noise of the last minute plays again, all in one second", 1200, 60, false, 1, 1);
	}

	// ---- effects before causes

	/** Early, and again. The block, what about it changes, and the noise. */
	private static final String EARLY = """
			2|3|chest|lid|chest.open 2|3|trapped_chest|lid|chest.open 2|3|barrel|open=true|barrel.open 2|3|*_button|powered=true|stone_button.click_on
			2|2|lever|powered|lever.click 2|3|*_door|open|wooden_door.open 2|3|*_trapdoor|open|wooden_trapdoor.open 2|3|*_fence_gate|open|fence_gate.open
			1|2|*_pressure_plate|powered=true|wooden_pressure_plate.click_on 2|3|furnace|lit|furnace.fire_crackle 3|4|campfire|lit|fire.extinguish
			4|4|bell|bell|bell.use 3|4|ender_chest|lid|ender_chest.open 2|3|note_block|none|note_block.harp 1|2|crafting_table|none|wood.hit
			2|3|composter|level=7|composter.ready 2|4|redstone_lamp|lit|lever.click 4|4|cake|bites=4|wool.break 1|2|*_bed|none|wool.step 2|4|*_candle|lit|candle.extinguish
			""";

	/** Shows one thing about a block differently, like open instead of shut. */
	private static BlockState change(BlockState state, String how) {
		String[] a = how.split("=");
		for (Property<?> property : state.getProperties()) {
			if (property.getName().equals(a[0])) {
				return a.length > 1 ? with(state, property, a[1]) : state.cycle(property);
			}
		}
		return state;
	}

	private static <T extends Comparable<T>> BlockState with(BlockState state, Property<T> property, String value) {
		return property.getValue(value).map(v -> state.setValue(property, v)).orElse(state);
	}

	private static void go(Ctx n, BlockPos pos, String how, String noise, int ticks) {
		BlockState state = n.level.getBlockState(pos);
		if (how.equals("lid") || how.equals("bell")) {
			Fx.send(n.p, new ClientboundBlockEventPacket(pos, state.getBlock(), 1, how.equals("lid") ? 1 : Strange.towards(n, pos).get3DDataValue()));
			if (how.equals("lid")) {
				n.undo(ticks, m -> Fx.send(m.p, new ClientboundBlockEventPacket(pos, state.getBlock(), 1, 0)));
			}
		} else if (!how.equals("none")) {
			List<BlockPos> spots = Memory.halves(n, pos);
			spots.forEach(spot -> Strange.set(n.p, spot, change(n.level.getBlockState(spot), how)));
			Strange.restore(n, spots, ticks);
		}
		Fx.play(n.p, "block." + noise, Vec3.atCenterOf(pos), 0.7f, 1);
	}

	private static void early() {
		for (String s : EARLY.strip().split("\\s+")) {
			String[] a = s.split("\\|");
			Predicate<BlockState> is = Strange.matching(a[2]);
			String name = Strange.nice(a[2].replace("*_", ""));
			time(Integer.parseInt(a[1]), "early " + a[2], "as they walk up to a " + name + " it reacts as if they'd already used it", c -> {
				if (c.pick(is) == null) {
					return false;
				}
				Map<BlockPos, Long> done = new HashMap<>();
				c.repeat(2, 3600, n -> {
					BlockPos pos = Ctx.hurry ? n.pick(is) : Strange.lookingAt(n, 5);
					if (pos != null && is.test(n.level.getBlockState(pos)) && Triggers.now() - done.getOrDefault(pos, -1000L) > 200 && (Ctx.hurry || n.moving() && Vec3.atCenterOf(pos).distanceTo(n.p.getEyePosition()) > 2)) {
						done.put(pos, Triggers.now());
						go(n, pos, a[3], a[4], 25);
					}
					return true;
				});
				return true;
			});
			time(Integer.parseInt(a[0]), "again " + a[2], "a few seconds after they use a " + name + ", it goes off again by itself", c -> {
				if (c.pick(is) == null) {
					return false;
				}
				Triggers.attempt(c, On.TOUCH, 4, 6, n -> {
					BlockPos pos = Ctx.hurry ? n.pick(is) : Strange.lookingAt(n, 5);
					if (pos == null || !is.test(n.level.getBlockState(pos))) {
						return false;
					}
					n.later(n.between(80, 140), m -> {
						if (is.test(m.level.getBlockState(pos)) && m.p.containerMenu == m.p.inventoryMenu && m.p.position().distanceTo(Vec3.atCenterOf(pos)) < 16) {
							go(m, pos, a[3], a[4], 30);
						}
					});
					return true;
				});
				return true;
			});
		}
	}

	// ---- ageing

	private static final String AGES = """
			1|cobblestone>mossy_cobblestone 1|stone_bricks>cracked_stone_bricks 1|grass_block>dirt 1|deepslate_bricks>cracked_deepslate_bricks 1|dirt>coarse_dirt>rooted_dirt 1|sand>sandstone
			2|anvil>chipped_anvil>damaged_anvil 2|stone_bricks>cracked_stone_bricks>mossy_stone_bricks 2|copper_block>exposed_copper>weathered_copper>oxidized_copper 2|stone>cobblestone>mossy_cobblestone>gravel 2|short_grass>tall_grass>dead_bush 2|dandelion>dead_bush
			3|*_planks>stripped_oak_log>oak_log 3|grass_block>podzol>mycelium 3|*_wool>gray_wool>cobweb 3|torch>redstone_torch>air 3|bookshelf>chiseled_bookshelf>oak_planks 3|glass>ice>water
			4|*_log>coal_block>coal_ore>diamond_ore 4|*_leaves>brown_wool>cobweb>air 4|crafting_table>oak_planks>oak_log>oak_sapling 4|furnace>cobblestone>stone>lava 4|chest>oak_planks>oak_sapling 4|stone>deepslate>bedrock
			5|carved_pumpkin>jack_o_lantern>pumpkin>melon>cake 5|*_door>iron_door>air 5|*_bed>hay_block>air 5|hay_block>target>cake 5|dirt>clay>bricks>obsidian
			""";

	private static void ages() {
		for (String s : AGES.strip().split("\\s+")) {
			String[] a = s.substring(2).split(">");
			List<BlockState> steps = new ArrayList<>();
			for (int i = 1; i < a.length; i++) {
				steps.add(Fx.block(a[i].replace("*", "")).defaultBlockState());
			}
			Predicate<BlockState> from = Strange.matching(a[0]);
			String name = Strange.nice(a[0].replace("*_", ""));
			time(s.charAt(0) - '0', "ages " + String.join(" ", a), "each time they look away from " + (name.endsWith("s") ? name : Strange.a(name)) + ", it has aged: "
					+ java.util.Arrays.stream(a).skip(1).map(x -> x.equals("air") ? "gone" : Strange.nice(x)).collect(java.util.stream.Collectors.joining(", then ")), c -> {
				BlockPos pos = c.pick(from);
				if (pos == null) {
					return false;
				}
				var was = c.level.getBlockState(pos).getBlock();
				List<BlockPos> spots = Memory.halves(c, pos);
				Strange.restore(c, spots, 3600);
				Strange.glances(c, 3596, () -> Vec3.atCenterOf(pos), (n, i) -> {
					if (!n.level.getBlockState(pos).is(was)) {
						return false;
					}
					spots.forEach(spot -> Strange.set(n.p, spot, steps.get(i)));
					return i + 1 < steps.size();
				});
				return true;
			});
		}
	}

	// ---- stops and slow motion

	/** Something on the move that would be seen to stop. */
	private static boolean alive(Ctx c) {
		return !c.watched(Mob.class, 28, m -> true).isEmpty() || c.level.isRaining() && c.rainShows();
	}

	private static void slow(Ctx n, float rate, boolean frozen, int ticks) {
		Fx.pace(n.p, rate, frozen);
		n.undo(ticks, m -> Fx.realPace(m.p));
	}

	private static void paces() {
		On[] all = {On.JUMP, On.LAND, On.HIT, On.BREAK, On.OPEN, On.SPRINT, On.SLOT, On.STOP};
		for (On on : all) {
			time(1, "hitch " + on, "the world catches for an instant when they " + on.text + ", as if it lagged", c -> {
				Triggers.arm(c, on, 5, 4, n -> slow(n, 6, false, 3));
				return true;
			});
			time(4, "held " + on, "every animal and drop of rain stops dead for a second each time they " + on.text + ". They don't", c -> {
				if (!alive(c)) {
					return false;
				}
				Triggers.attempt(c, on, 6, 4, n -> {
					if (!alive(n)) {
						return false;
					}
					slow(n, 20, true, 20);
					return true;
				});
				return true;
			});
			time(5, "slow " + on, "everything goes into slow motion for a moment each time they " + on.text, c -> {
				Triggers.arm(c, on, 6, 4, n -> slow(n, 7, false, 24));
				return true;
			});
		}
		mode(2, "drags", "the whole world runs a touch slowly for twenty seconds", 400, n -> 16f);
		mode(3, "looking up", "time slows down the further up they look", 900, n -> n.p.getXRot() > -20 ? 20f : Math.max(6, 20 + n.p.getXRot() / 6));
		mode(4, "crouching", "time runs at half speed whenever they crouch", 1200, n -> n.p.isShiftKeyDown() ? 9f : 20f);
		mode(4, "north", "time runs slowly whenever they face north, and normally any other way", 1200, n -> Math.abs(net.minecraft.util.Mth.wrapDegrees(n.p.getYRot() - 180)) < 50 ? 10f : 20f);
		time(5, "pace winding down", "the world gets slower and slower until it's almost stopped, then jumps back to normal", c -> {
			float[] rate = {20};
			c.undo(300, n -> Fx.realPace(n.p));
			c.repeat(10, 290, n -> {
				Fx.pace(n.p, rate[0] = Math.max(2, rate[0] - 0.65f), false);
				return true;
			});
			return true;
		});
		still(4, "stops when they stop", "whenever they stand still, everything else does too", 1200, n -> !n.moving());
		still(5, "moves when they move", "everything around them freezes unless they're moving, and nothing else moves until they do", 2400, n -> !n.moving() && !n.p.isSwinging());
		still(3, "only while watched", "animals only move while they aren't looking straight at one", 900, n -> n.around(Mob.class, 24, m -> n.looking(m.getEyePosition())).size() > 0);
		still(5, "ten seconds", "everything but them stops dead for ten seconds", 200, n -> true);
		still(5, "stutter", "the world stops and starts twice a second", 200, n -> Triggers.now() % 10 < 5);
		still(4, "crouch to pause", "crouching pauses everything else in the world", 1200, n -> n.p.isShiftKeyDown());
	}

	private static void mode(int level, String id, String text, int ticks, java.util.function.Function<Ctx, Float> rate) {
		time(level, "pace " + id, text, c -> {
			float[] last = {20};
			c.undo(ticks, n -> Fx.realPace(n.p));
			c.repeat(2, ticks - 2, n -> {
				float now = rate.apply(n);
				if (Math.abs(now - last[0]) > 0.4) {
					last[0] = now;
					Fx.pace(n.p, now, false);
				}
				return true;
			});
			return true;
		});
	}

	private static void still(int level, String id, String text, int ticks, Predicate<Ctx> frozen) {
		time(level, "still " + id, text, c -> {
			if (!alive(c)) {
				return false;
			}
			boolean[] last = {false};
			c.undo(ticks, n -> Fx.realPace(n.p));
			c.repeat(2, ticks - 2, n -> {
				boolean now = frozen.test(n);
				if (now != last[0]) {
					last[0] = now;
					Fx.pace(n.p, 20, now);
				}
				return true;
			});
			return true;
		});
	}

	// ---- the sun

	private static void sun(int level, String id, String text, int ticks, java.util.function.ToLongFunction<Ctx> offset) {
		time(level, "sun " + id, text, c -> {
			if (!Skies.SKY.test(c)) {
				return false;
			}
			c.undo(ticks, n -> Fx.realSky(n.p));
			c.repeat(4, ticks - 4, n -> {
				Fx.sky(n.p, offset.applyAsLong(n));
				return true;
			});
			return true;
		});
	}

	private static boolean faces(Ctx n, int yaw) {
		return Math.abs(net.minecraft.util.Mth.wrapDegrees(n.p.getYRot() - yaw)) < 45;
	}

	private static void suns() {
		Map<String, Predicate<Ctx>> when = new java.util.LinkedHashMap<>();
		when.put("face north", n -> faces(n, 180));
		when.put("face south", n -> faces(n, 0));
		when.put("face east", n -> faces(n, -90));
		when.put("face west", n -> faces(n, 90));
		when.put("crouch", n -> n.p.isShiftKeyDown());
		when.put("run", n -> n.p.isSprinting());
		when.put("stand still", n -> !n.moving());
		when.put("have an empty hand", n -> n.p.getMainHandItem().isEmpty());
		when.forEach((what, test) -> {
			sun(1, "minutes " + what, "the sun is a hair further along whenever they " + what, 2400, n -> test.test(n) ? 250 : 0);
			sun(2, "hour " + what, "it's an hour later whenever they " + what, 2400, n -> test.test(n) ? 1000 : 0);
			sun(4, "night " + what, "it's the opposite time of day whenever they " + what, 1200, n -> test.test(n) ? 12000 : 0);
		});
		for (String s : "1:20:creeps along 3:120:moves 5:600:races across the sky".split("(?<=[a-z]) (?=\\d:)")) {
			String[] a = s.split(":");
			int by = Integer.parseInt(a[1]);
			time(Integer.parseInt(a[0]), "sun walks " + by, "the sun " + a[2] + " while they walk, and stops when they do", c -> {
				if (!Skies.SKY.test(c)) {
					return false;
				}
				long[] at = {0};
				c.undo(1200, n -> Fx.realSky(n.p));
				c.repeat(4, 1196, n -> {
					at[0] += n.moving() ? by : 0;
					Fx.sky(n.p, at[0]);
					return true;
				});
				return true;
			});
		}
		time(3, "sun follows head", "the sun goes up and down as they look up and down", c -> {
			if (!Skies.DAY.test(c)) {
				return false;
			}
			c.undo(900, n -> Fx.realSky(n.p));
			c.repeat(2, 896, n -> {
				Fx.sky(n.p, (long) (n.p.getXRot() * 25));
				return true;
			});
			return true;
		});
		time(5, "sun disco", "a whole day goes past every second", c -> {
			if (!Skies.SKY.test(c)) {
				return false;
			}
			long[] at = {0};
			c.undo(200, n -> Fx.realSky(n.p));
			c.repeat(1, 198, n -> {
				Fx.sky(n.p, at[0] += 1200);
				return true;
			});
			return true;
		});
	}

	// ---- loops

	/** Swaps a real animal for a recording of itself. {@code frame} says which moment to show. */
	private static void loop(int level, String id, String text, int length, int ticks, java.util.function.IntUnaryOperator frame) {
		time(level, "loop " + id, text, c -> {
			Mob real = c.one(c.watched(Mob.class, 24, m -> true), false);
			if (real == null) {
				return false;
			}
			List<Strange.Pose> film = new ArrayList<>();
			c.repeat(1, 2400, n -> {
				if (real.isRemoved() || n.level != real.level()) {
					return false;
				}
				film.add(new Strange.Pose(real.position(), real.getYHeadRot(), real.getXRot()));
				if (film.size() > length) {
					film.removeFirst();
				}
				boolean moved = film.size() >= length && film.getFirst().at().distanceTo(film.getLast().at()) > 1;
				if (!moved && !(Ctx.hurry && film.size() > 4) || !Ctx.hurry && !n.inView(real)) {
					return true;
				}
				int[] i = {0};
				Fx.hide(n, real, ticks);
				Entity copy = Strange.puppet(n, real.getType(), ticks, e -> Strange.same(e, real), m -> film.get(Math.floorMod(frame.applyAsInt(i[0]++), film.size())));
				return copy == null;
			});
			return true;
		});
	}

	private static void loops() {
		loop(2, "once more", "an animal does the last three seconds again", 60, 60, i -> i);
		loop(3, "stuck", "an animal does the same two seconds over and over", 40, 400, i -> i);
		loop(3, "rewinds", "an animal goes back the way it came, exactly, tail first", 100, 100, i -> 99 - i);
		loop(4, "there and back", "an animal plays forwards, then backwards, then forwards again", 50, 500, i -> i / 50 % 2 == 0 ? i % 50 : 49 - i % 50);
		loop(4, "skips", "an animal jumps between where it is and where it was", 60, 300, i -> i / 8 % 2 == 0 ? 59 : 0);
		loop(5, "fast forward", "an animal does everything at six times the speed, over and over", 100, 300, i -> i * 6);
	}

	/** Puts them back where they were a moment ago. Only ever onto solid ground they were just standing on. */
	private static void rewinds() {
		for (String s : "3:1:a step back 4:3:three seconds back 5:8:eight seconds back".split("(?<=[a-z]) (?=\\d:)")) {
			String[] a = s.split(":");
			int back = Integer.parseInt(a[1]) * 4;
			time(Integer.parseInt(a[0]), "rewound " + a[1], "they're suddenly " + a[2] + " from where they were, facing the same way", c -> {
				Predicate<Ctx> ready = n -> {
					var trail = Triggers.trail(n.id());
					if (!n.moving() || trail.size() <= back || !Safe.footing(n) || n.p.isPassenger()) {
						return false;
					}
					var spot = trail.get(trail.size() - 1 - back);
					Vec3 floor = n.floor(spot.at());
					double away = spot.at().distanceTo(n.p.position());
					return spot.world() == n.level && away > 1.5 && away < 45 && floor != null && Math.abs(floor.y - spot.at().y) < 0.1 && n.level.noCollision(n.p, n.p.getBoundingBox().move(spot.at().subtract(n.p.position())));
				};
				c.repeat(4, 3600, n -> {
					if (!ready.test(n)) {
						return true;
					}
					var trail = Triggers.trail(n.id());
					Vec3 at = trail.get(trail.size() - 1 - back).at();
					Safe.fall(n.p, 60);
					n.p.connection.teleport(at.x, at.y, at.z, n.p.getYRot(), n.p.getXRot());
					return false;
				});
				return true;
			});
		}
	}

	public static void add() {
		back();
		echoes();
		early();
		ages();
		paces();
		suns();
		loops();
		rewinds();
	}
}
