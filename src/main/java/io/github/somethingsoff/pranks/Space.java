package io.github.somethingsoff.pranks;

import com.mojang.math.Transformation;
import io.github.somethingsoff.Ctx;
import io.github.somethingsoff.Fx;
import io.github.somethingsoff.Kind;
import io.github.somethingsoff.Library;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;

/** Places that don't add up. */
public final class Space {
	private static final BlockState AIR = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();

	private Space() {
	}

	private static void space(int level, String id, String text, Predicate<Ctx> act) {
		Library.add(level, Kind.SPACE, id, text, act::test);
	}

	/** Level, whether it's set into the wall or stuck on it, the block, and what to call it if not by name. */
	private static final String WALLS = """
			1|on|stone_button 1|on|tripwire_hook 1|on|vine 1|on|glow_lichen 1|in|infested_stone=block_that's_just_the_wrong_stone 1|in|mossy_cobblestone 1|in|gravel 1|in|coal_ore 1|in|tuff 1|in|clay 1|in|oak_log 1|in|copper_ore 1|in|cobblestone
			2|on|lever 2|on|oak_button 2|on|ladder 2|on|wall_torch=torch 2|in|glass=window 2|in|dispenser 2|in|barrel 2|in|chiseled_bookshelf 2|in|emerald_ore 2|in|iron_bars=barred_window
			3|on|redstone_wall_torch=redstone_torch 3|in|furnace 3|in|observer 3|in|redstone_lamp 3|in|bookshelf 3|in|loom 3|in|beehive 3|in|bone_block 3|in|air=hole
			4|on|player_wall_head=head 4|in|carved_pumpkin 4|in|sea_lantern 4|in|black_concrete=pitch-dark_opening 4|in|water=square_of_upright_water 4|in|spawner 4|in|honey_block 4|on|bell
			5|in|end_gateway=window_full_of_stars 5|in|jack_o_lantern 5|in|nether_portal=window_into_a_portal 5|in|command_block 5|in|cake 5|in|dragon_egg 5|in|structure_block 5|in|tnt 5|in|diamond_block
			""";

	private static void walls() {
		for (String s : WALLS.strip().split("\\s+")) {
			String[] a = s.split("\\|");
			boolean in = a[1].equals("in");
			String[] b = a[2].split("=");
			String name = Strange.nice(b[b.length - 1]);
			BlockState what = Fx.block(b[0]).defaultBlockState();
			space(Integer.parseInt(a[0]), "wall " + b[0], "there's " + Strange.a(name) + (in ? " set into" : " on") + " a wall that was bare a second ago, until they get close", c -> {
				BlockPos wall = Strange.wall(c, false);
				if (wall == null || c.level.getBlockState(wall).is(what.getBlock())) {
					return false;
				}
				Direction out = Strange.towards(c, wall);
				BlockPos pos = in ? wall : wall.relative(out);
				Strange.away(c, Vec3.atCenterOf(wall), n -> {
					if (n.level.getBlockState(wall).isSolidRender()) {
						BlockState state = Strange.facing(what, out);
						// Vines and lichen say which side they're clinging to.
						var side = side(out.getOpposite());
						state = !in && state.hasProperty(side) ? state.setValue(side, true) : state;
						Strange.show(n, Map.of(pos, state), 2400, 5);
					}
				});
				return true;
			});
		}
		for (String s : "3:oak 3:spruce 3:birch 3:jungle 4:dark_oak 4:iron 4:warped 4:copper".split(" ")) {
			String wood = s.substring(2);
			BlockState door = Fx.block(wood + "_door").defaultBlockState();
			space(s.charAt(0) - '0', "door " + wood, "there's " + Strange.a(wood) + " door in a wall that never had one, until they reach for it", c -> {
				BlockPos wall = Strange.wall(c, true);
				if (wall == null) {
					return false;
				}
				BlockState low = Strange.facing(door, Strange.towards(c, wall).getOpposite());
				Strange.away(c, Vec3.atCenterOf(wall), n -> Strange.show(n, Map.of(wall, low, wall.above(), low.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER)), 2400, 4));
				return true;
			});
		}
	}

	private static net.minecraft.world.level.block.state.properties.BooleanProperty side(Direction d) {
		return switch (d) {
			case NORTH -> BlockStateProperties.NORTH;
			case SOUTH -> BlockStateProperties.SOUTH;
			case EAST -> BlockStateProperties.EAST;
			case WEST -> BlockStateProperties.WEST;
			case UP -> BlockStateProperties.UP;
			case DOWN -> BlockStateProperties.DOWN;
		};
	}

	/** Level, flat or standing, name, rows from the top (or the back), and what each letter is. */
	private static final String SHAPES = """
			1|flat|a pair of mushrooms, close together|AB|A=red_mushroom B=brown_mushroom
			1|flat|a neat row of three tufts of grass|A.A.A|A=short_grass
			1|flat|a single slab lying about|A|A=oak_slab
			1|flat|a couple of pebbles and a twig|A.B|A=stone_button B=dead_bush
			1|flat|a patch of leaf litter|AA/.A|A=leaf_litter
			1|flat|a set of four flowers, exactly in a square|A.A/.../A.A|A=dandelion
			1|flat|one fence post on its own|A|A=oak_fence
			1|flat|a short line of cobblestone|AAA|A=cobblestone_slab
			1|stand|a tree stump|A|A=stripped_oak_log
			1|flat|a dropped carpet|A|A=green_carpet
			2|flat|a ring of mushrooms|.AAA./A...A/A...A/A...A/.AAA.|A=red_mushroom
			2|flat|a bit of railway that goes nowhere|A/A|A=rail
			2|stand|a stone doorstep with nothing behind it|A|A=stone_brick_stairs
			2|flat|a path that starts and stops|A/A/A/A|A=stone_slab
			2|stand|a wall one block wide and three high|A/A/A|A=cobblestone
			2|flat|a tiny garden with a fence round it|AAA/ABA/AAA|A=oak_fence B=poppy
			2|flat|a trail of snowy footprints|A../..A/A../..A|A=snow
			2|stand|a chair facing them|A|A=oak_stairs
			2|flat|a chessboard with no pieces|ABA/BAB/ABA|A=white_carpet B=black_carpet
			3|stand|a doorway with no building|AAA/A.A/A.A|A=stone_bricks
			3|stand|a staircase up to nothing|...A/..AA/.AAA/AAAA|A=cobblestone
			3|stand|a ladder up a single post|A/A/A/A|A=oak_log
			3|flat|a table laid for two|CTC|C=oak_stairs T=crafting_table
			3|stand|a square arch|AAAA/A..A/A..A|A=sandstone
			3|flat|a bed out in the open, made of wool|WR|W=white_wool R=red_wool
			3|stand|a wall with a window, and no house|AAA/AGA/AAA|A=oak_planks G=glass
			3|flat|a perfect circle of torches|.AAA./A...A/A...A/A...A/.AAA.|A=torch
			3|stand|a pile of four chests|A/A/A/A|A=barrel
			3|flat|a crossroads for something small|.A./AAA/.A.|A=dirt_path
			4|stand|a fireplace, lit, with no room|AAA/ACA|A=bricks C=campfire
			4|stand|a stone face|AAAAA/ABABA/AAAAA/AA.AA/AAAAA|A=stone B=black_concrete
			4|stand|an arrow pointing down|.A./.A./AAA/.A.|A=red_wool
			4|flat|a giant footprint|A.A.A/AAAAA/.AAA./.AAA.|A=coarse_dirt
			4|stand|a question mark|AAA/..A/.AA/.../.A.|A=yellow_wool
			4|stand|a shelf of books in the open|AAA/AAA|A=bookshelf
			4|flat|a ring of candles with something in the middle|.A.A./A...A/..B../A...A/.A.A.|A=candle B=player_head
			4|stand|a shop counter with a bell|.B./AAA|A=barrel B=bell
			4|flat|a spiral|AAAAA/....A/AAA.A/A...A/AAAAA|A=polished_andesite_slab
			5|stand|a doorway full of stars|AAA/ASA/ASA|A=obsidian S=end_gateway
			5|stand|the word NO|A..A.AAA/AA.A.A.A/A.AA.A.A/A..A.AAA|A=red_concrete
			5|stand|the word HI|A.A.A/A.A.A/AAA.A/A.A.A/A.A.A|A=white_concrete
			5|stand|a giant chicken's face|AAA/BAB/YYY/.R.|A=white_wool B=black_wool Y=orange_wool R=red_wool
			5|flat|a birthday cake, with nine guests' chairs|CCCCC/C.K.C/CCCCC|C=oak_stairs K=cake
			5|stand|a cow, done in wool|AA..../AAAAAB/.ABBAA/.A..A.|A=brown_wool B=white_wool
			""";

	private static void shapes() {
		for (String line : SHAPES.strip().split("\n")) {
			String[] a = line.split("\\|");
			Map<Character, BlockState> of = new HashMap<>();
			for (String s : a[4].split(" ")) {
				of.put(s.charAt(0), Fx.block(s.substring(2)).defaultBlockState());
			}
			int level = Integer.parseInt(a[0]);
			space(level, "built " + a[2], "they look back and there's " + a[2] + ". It wasn't there before, and it's gone when they get close",
					c -> Strange.sneakIn(c, Strange.shape(c, a[3], of, level > 2 ? 9 : 6, level > 2 ? 18 : 12, a[1].equals("flat")), 2400, level > 2 ? 6 : 4));
		}
	}

	/** Holds one real block up as something that can be tilted, stretched and moved. */
	private static boolean loose(Ctx c, int ticks, Transformation start, java.util.function.BiConsumer<Ctx, Entity> then) {
		BlockPos pos = c.pickNow(b -> b.isSolidRender() && !b.hasBlockEntity());
		if (pos == null) {
			return false;
		}
		BlockState state = c.level.getBlockState(pos);
		Vec3 middle = Vec3.atCenterOf(pos);
		Entity e = Strange.block(c, state, middle, start, ticks);
		if (e == null) {
			return false;
		}
		Strange.set(c.p, pos, AIR);
		Strange.restore(c, List.of(pos), ticks);
		boolean[] on = {true};
		c.repeat(3, ticks, n -> {
			if (n.level != e.level() || n.p.getEyePosition().distanceTo(middle) < 2.6 || n.level.getBlockState(pos) != state) {
				on[0] = false;
				Fx.gone(n.p, e);
				if (n.level == e.level()) {
					Strange.real(n, pos);
				}
				return false;
			}
			return true;
		});
		c.later(2, n -> {
			if (on[0]) {
				then.accept(n, e);
			}
		});
		return true;
	}

	private static final Vector3f ONE = new Vector3f(1, 1, 1), STILL = new Vector3f();

	private static void loose(int level, String id, String text, int ticks, Transformation pose) {
		space(level, "loose " + id, "one block nearby " + text + " until they get close", c -> loose(c, ticks, pose, (n, e) -> {
		}));
	}

	/** Goes from normal to {@code pose} and back, over and over. */
	private static void moves(int level, String id, String text, int ticks, int each, Transformation... poses) {
		space(level, "loose " + id, "one block nearby " + text, c -> loose(c, ticks, Strange.pose(0, 0, 0, ONE, STILL), (n, e) -> {
			int[] step = {0};
			Strange.morph(n, e, poses[0], each);
			n.repeat(each, ticks - 4, m -> {
				Strange.morph(m, e, poses[++step[0] % poses.length], each);
				return true;
			});
		}));
	}

	private static Vector3f v(double x, double y, double z) {
		return new Vector3f((float) x, (float) y, (float) z);
	}

	private static void blocks() {
		Transformation normal = Strange.pose(0, 0, 0, ONE, STILL);
		loose(1, "tilt 2", "is two degrees out of line", 1800, Strange.pose(2, 0, 0, ONE, STILL));
		loose(1, "small 97", "is very slightly too small", 1800, Strange.pose(0, 0, 0, v(0.97, 0.97, 0.97), STILL));
		loose(1, "low", "has sunk by a hair", 1800, Strange.pose(0, 0, 0, ONE, v(0, -0.04, 0)));
		loose(1, "proud", "sticks up a tiny bit", 1800, Strange.pose(0, 0, 0, ONE, v(0, 0.03, 0)));
		loose(1, "lean 1", "leans, just slightly", 1800, Strange.pose(0, 0, 1.5f, ONE, STILL));
		loose(1, "narrow", "is a tiny bit too narrow", 1800, Strange.pose(0, 0, 0, v(0.96, 1, 0.96), STILL));
		loose(2, "tilt 6", "is crooked", 1500, Strange.pose(6, 0, 0, ONE, STILL));
		loose(2, "lean 5", "leans to one side", 1500, Strange.pose(0, 0, 5, ONE, STILL));
		loose(2, "small 88", "has shrunk", 1500, Strange.pose(0, 0, 0, v(0.88, 0.88, 0.88), v(0, -0.06, 0)));
		loose(2, "raised", "is hovering just off the ground", 1500, Strange.pose(0, 0, 0, ONE, v(0, 0.12, 0)));
		moves(2, "settles", "sinks a little and comes back up, very slowly", 1200, 80, Strange.pose(0, 0, 0, ONE, v(0, -0.08, 0)), normal);
		moves(2, "breathes", "seems to be breathing", 900, 40, Strange.pose(0, 0, 0, v(1.03, 1.03, 1.03), STILL), Strange.pose(0, 0, 0, v(0.98, 0.98, 0.98), STILL));
		loose(3, "corner", "is balancing on its corner", 1200, Strange.pose(45, 35, 0, ONE, v(0, 0.35, 0)));
		loose(3, "half", "is half the size it was", 1200, Strange.pose(0, 0, 0, v(0.5, 0.5, 0.5), v(0, -0.25, 0)));
		loose(3, "turned 45", "is turned halfway round to its corner", 1200, Strange.pose(45, 0, 0, ONE, STILL));
		loose(3, "thin", "is as thin as a door", 1200, Strange.pose(0, 0, 0, v(1, 1, 0.15), STILL));
		moves(3, "lifts", "lifts off, thinks about it, and comes down again", 260, 60, Strange.pose(0, 0, 0, ONE, v(0, 0.8, 0)), Strange.pose(0, 0, 0, ONE, v(0, 0.8, 0)), normal, normal);
		moves(3, "drawer", "slides out like a drawer, and back in", 240, 40, Strange.pose(0, 0, 0, ONE, v(0, 0.55, 0)), normal);
		moves(3, "rocks", "rocks gently from side to side", 600, 20, Strange.pose(0, 0, 7, ONE, STILL), Strange.pose(0, 0, -7, ONE, STILL));
		moves(4, "spins", "is slowly turning round", 600, 10, Strange.pose(30, 0, 0, ONE, STILL), Strange.pose(60, 0, 0, ONE, STILL), normal);
		moves(4, "jelly", "wobbles like jelly", 400, 5, Strange.pose(0, 0, 0, v(1.2, 0.8, 1.2), STILL), Strange.pose(0, 0, 0, v(0.85, 1.2, 0.85), STILL));
		moves(4, "leaves", "floats up into the sky", 320, 300, Strange.pose(170, 40, 0, ONE, v(0, 24, 0)));
		moves(4, "shrinks away", "shrinks to nothing, then grows back", 260, 60, Strange.pose(0, 0, 0, v(0.02, 0.02, 0.02), STILL), normal);
		loose(4, "tall", "is three times as tall as it should be", 900, Strange.pose(0, 0, 0, v(1, 3, 1), v(0, 1, 0)));
		moves(5, "huge", "swells up to the size of a house", 400, 120, Strange.pose(0, 0, 0, v(7, 7, 7), v(0, 3, 0)), normal);
		moves(5, "somersault", "does somersaults", 400, 8, Strange.pose(0, 90, 0, ONE, v(0, 1.6, 0)), Strange.pose(0, 180, 0, ONE, v(0, 2.2, 0)), Strange.pose(0, 270, 0, ONE, v(0, 1.6, 0)), normal);
		moves(5, "needle", "stretches up as far as they can see", 400, 100, Strange.pose(0, 0, 0, v(0.6, 60, 0.6), v(0, 30, 0)), normal);
	}

	private static void size(Ctx c, LivingEntity e, double scale) {
		var size = e.getAttribute(Attributes.SCALE);
		if (size != null) {
			size.setBaseValue(Math.clamp(scale, 0.0625, 16));
			Fx.send(c.p, new ClientboundUpdateAttributesPacket(e.getId(), List.of(size)));
		}
	}

	private static void company() {
		for (String s : "2:cow 2:sheep 2:pig 3:chicken 3:villager 3:armor_stand 4:iron_golem 4:zombie".split(" ")) {
			String mob = s.substring(2);
			space(s.charAt(0) - '0', "same size " + mob, Strange.a(mob) + " looks exactly as big however near or far they are, because it shrinks as they come closer", c -> {
				Vec3 at = c.standing(180, 110, 14, 20);
				if (at == null) {
					return false;
				}
				double usual = at.distanceTo(c.p.position());
				Entity e = Fx.ghost(c, Fx.mob(mob), at, 2400, 1.5, false, x -> {
				});
				c.repeat(2, 2396, n -> {
					size(n, (LivingEntity) e, n.p.position().distanceTo(at) / usual);
					return true;
				});
				return true;
			});
		}
		for (String s : "2:cow 2:rabbit 2:fox 3:villager 3:armor_stand 3:horse 3:wandering_trader 4:enderman 4:snow_golem 5:mannequin".split(" ")) {
			String mob = s.substring(2);
			space(s.charAt(0) - '0', "never nearer " + mob, (mob.equals("mannequin") ? "a copy of them" : Strange.a(mob)) + " is always exactly as far away, however far they walk towards it", c -> {
				Vec3 at = c.standing(180, 110, 15, 19);
				if (at == null) {
					return false;
				}
				double usual = at.distanceTo(c.p.position());
				Vec3[] now = {at};
				return Strange.puppet(c, Fx.mob(mob), 1800, e -> Fx.lookLike(e, c.p), n -> {
					Vec3 way = now[0].subtract(n.p.position());
					if (way.horizontalDistance() < usual - 0.3) {
						Vec3 next = n.floor(n.p.position().add(way.multiply(1, 0, 1).normalize().scale(usual)).add(0, now[0].y - n.p.getY(), 0));
						if (next != null && Math.abs(next.y - now[0].y) < 2.1) {
							now[0] = next;
						}
					}
					return new Strange.Pose(now[0], yaw(now[0], n.p.position()), 0);
				}) != null;
			});
		}
		for (String s : "4:chicken 4:villager 4:armor_stand 5:cow 5:mannequin".split(" ")) {
			String mob = s.substring(2);
			space(s.charAt(0) - '0', "corner of the eye " + mob, (mob.equals("mannequin") ? "another them" : Strange.a(mob)) + " stays at the very edge of the screen, however fast they turn", c ->
					Strange.puppet(c, Fx.mob(mob), 500, e -> Fx.lookLike(e, c.p), n -> {
						Vec3 at = n.floor(n.offset(44, 8, 0));
						return at == null ? null : new Strange.Pose(at, yaw(at, n.p.position()), 0);
					}) != null);
		}
		for (String s : "5:cow 5:chicken 5:mannequin 5:sheep 5:villager 5:pig".split(" ")) {
			String mob = s.substring(2);
			space(5, "horizon " + mob, (mob.equals("mannequin") ? "they themselves, as tall as a hill," : Strange.a(mob) + " as tall as a hill") + " looks down at them from the horizon", c -> {
				for (int i = 0; i < 12 && c.openSky(); i++) {
					Vec3 at = c.offset(c.between(-40, 40), c.between(38, 55), 0);
					at = new Vec3(at.x, c.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(at.x), (int) Math.floor(at.z)), at.z);
					if (at.y < c.p.getY() - 30 || !c.clear(at.add(0, 14, 0))) {
						continue;
					}
					return Fx.ghost(c, Fx.mob(mob), at, 500, 12, true, e -> {
						Fx.lookLike(e, c.p);
						Walkers.scale(e, 14);
					}) != null;
				}
				return false;
			});
		}
	}

	static float yaw(Vec3 from, Vec3 to) {
		return (float) Math.toDegrees(Math.atan2(from.x - to.x, to.z - from.z));
	}

	/** Patches of ground that are something else, seen from a few steps away. */
	private static void ground() {
		for (String s : "1:coarse_dirt 1:gravel 1:rooted_dirt 2:mud 2:packed_ice 2:farmland 2:oak_planks 3:glass 3:sand 3:water 3:white_wool 4:black_concrete 4:tinted_glass 4:light_blue_concrete 4:magma_block 5:end_portal=stars 5:end_gateway=deep_space 5:tnt 5:slime_block 5:diamond_block 5:cake".split(" ")) {
			String[] a = s.substring(2).split("=");
			int level = s.charAt(0) - '0', wide = level > 2 ? 2 : 1;
			BlockState what = Fx.block(a[0]).defaultBlockState();
			space(level, "ground " + a[0], "a neat " + (wide * 2 + 1) + " by " + (wide * 2 + 1) + " square of the ground is " + Strange.nice(a[a.length - 1]) + " when they look back, until they get close", c -> {
				Vec3 at = c.standing(0, 180, 8, 13);
				if (at == null) {
					return false;
				}
				BlockPos mid = BlockPos.containing(at).below();
				Map<BlockPos, BlockState> all = new LinkedHashMap<>();
				for (BlockPos pos : BlockPos.betweenClosed(mid.offset(-wide, 0, -wide), mid.offset(wide, 0, wide))) {
					if (c.level.getBlockState(pos).isSolidRender() && !c.level.getBlockState(pos).is(what.getBlock()) && !c.level.getBlockState(pos.above()).isSolidRender()) {
						all.put(pos.immutable(), what);
					}
				}
				if (all.size() < 6) {
					return false;
				}
				Strange.away(c, at, n -> Strange.show(n, all, 2400, 5));
				return true;
			});
		}
	}

	/** Level, what it's stuck to, and what it says. */
	private static final String LABELS = """
			3|*_log|tree
			3|chest|chest (1)
			3|*_leaves|leaves, various
			4|crafting_table|do not move
			4|furnace|warm
			4|torch|on
			5|*|temporary
			5|*_log|Tree 4 of 11
			5|chest|contents may vary
			5|grass_block|grass goes here
			5|stone|TODO: more stone
			4|*_planks|not load bearing
			5|*_door|this one's fake
			5|*|back of house. staff only
			5|crafting_table|table (returned)
			4|furnace|see inside for details
			4|*_bed|slept in: yes
			5|*|WET PAINT
			5|*_log|INSERT TREE
			5|grass_block|LAWN SAMPLE A
			5|*|THIS SIDE UP
			5|chest|EVIDENCE
			5|*|ERROR: hill not found
			5|*_leaves|LEAVES (HAND MADE)
			""";

	private static boolean label(Ctx c, Vec3 at, String words, float size, int ticks) {
		return Fx.ghost(c, Fx.mob("text_display"), at, ticks, 3, false, e -> {
			e.setYRot(0);
			((Display.TextDisplay) e).setText(Component.literal(words));
			((Display) e).setBillboardConstraints(Display.BillboardConstraints.CENTER);
			((Display) e).setTransformation(new Transformation(new Vector3f(), new org.joml.Quaternionf(), v(size, size, size), new org.joml.Quaternionf()));
		}) != null;
	}

	private static void labels() {
		for (String line : LABELS.strip().split("\n")) {
			String[] a = line.split("\\|");
			var on = Strange.matching(a[1]);
			int level = Integer.parseInt(a[0]);
			space(level, "label " + a[1] + " " + a[2], "a small label floats by " + (a[1].equals("*") ? "a block" : Strange.a(a[1].replace("*_", ""))) + ": \"" + a[2] + "\"", c -> {
				BlockPos pos = c.pick(b -> on.test(b));
				Vec3 at = pos == null ? null : Vec3.atCenterOf(pos).add(Strange.towards(c, pos).getUnitVec3().scale(0.75));
				if (at != null && !c.clear(at)) {
					// Part of the ground, so it hangs just over the top instead.
					at = Vec3.atCenterOf(pos).add(0, 1, 0);
				}
				return at != null && c.clear(at) && label(c, at, a[2], level > 4 ? 1 : 0.5f, 900);
			});
		}
		Map<String, Function<Ctx, String>> facts = new LinkedHashMap<>();
		facts.put("where they are, to the block", n -> n.p.getBlockX() + " " + n.p.getBlockY() + " " + n.p.getBlockZ());
		facts.put("what they're holding", n -> n.p.getMainHandItem().isEmpty() ? "nothing" : n.p.getMainHandItem().getHoverName().getString().toLowerCase(java.util.Locale.ROOT));
		facts.put("how far away they are", n -> "%.1f m");
		int[] level = {3};
		facts.forEach((what, say) -> space(++level[0] > 5 ? 5 : level[0], "fact " + what, "words hang in the air ahead of them: " + what + ". They keep up", c -> {
			Vec3 at = c.standing(0, 40, 8, 13);
			if (at == null) {
				return false;
			}
			Vec3 up = at.add(0, 1.6, 0);
			String[] last = {""};
			Entity e = Fx.ghost(c, Fx.mob("text_display"), up, 900, 2.5, false, x -> {
				x.setYRot(0);
				((Display) x).setBillboardConstraints(Display.BillboardConstraints.CENTER);
			});
			c.repeat(4, 896, n -> {
				String now = say.apply(n).replace("%.1f", String.format(java.util.Locale.ROOT, "%.1f", n.p.position().distanceTo(at)));
				if (!now.equals(last[0])) {
					last[0] = now;
					((Display.TextDisplay) e).setText(Component.literal(now));
					Fx.update(n.p, e);
				}
				return true;
			});
			return true;
		}));
	}

	private static void models() {
		space(5, "model", "there's a tiny model of exactly where they are on the ground, with a tiny them in it, who does whatever they do", c -> {
			Vec3 at = c.standing(0, 35, 4, 6);
			if (at == null) {
				return false;
			}
			float small = 0.125f;
			BlockPos mid = c.p.blockPosition();
			List<BlockPos> all = new ArrayList<>();
			for (BlockPos pos : BlockPos.betweenClosed(mid.offset(-7, -1, -7), mid.offset(7, 4, 7))) {
				BlockState state = c.level.getBlockState(pos);
				if (!state.isAir() && state.getFluidState().isEmpty() && !state.hasBlockEntity()) {
					all.add(pos.immutable());
				}
			}
			if (all.size() < 60) {
				return false;
			}
			Vec3 middle = c.p.position().multiply(1, 0, 1).add(0, mid.getY() - 1, 0);
			for (BlockPos pos : Strange.some(c, all, 420)) {
				Vec3 spot = at.add(Vec3.atCenterOf(pos).subtract(middle).scale(small));
				Strange.block(c, c.level.getBlockState(pos), spot, Strange.pose(0, 0, 0, v(small, small, small), STILL), 900);
			}
			return Strange.puppet(c, Fx.mob("mannequin"), 900, e -> {
				Fx.lookLike(e, c.p);
				e.setCustomName(null);
				Walkers.scale(e, small);
			}, n -> new Strange.Pose(at.add(n.p.position().subtract(middle).scale(small)), n.p.getYHeadRot(), n.p.getXRot())) != null;
		});
		for (String s : "4:0.1:a mouse-sized them walks about by their feet, doing whatever they do:3 4:0.25:a knee-high them stands ahead of them, doing whatever they do:5 5:3:a them three times their size stands ahead, doing whatever they do:14".split("(?<=:\\d{1,2}) (?=\\d:)")) {
			String[] a = s.split(":");
			space(Integer.parseInt(a[0]), "size copy " + a[1].replace('.', '_'), a[2], c -> {
				double away = Double.parseDouble(a[3]);
				Vec3 at = c.standing(0, 30, (int) away, (int) away + 2), from = c.p.position();
				double small = Double.parseDouble(a[1]);
				return at != null && Strange.puppet(c, Fx.mob("mannequin"), 900, e -> {
					Fx.lookLike(e, c.p);
					Walkers.scale(e, small);
				}, n -> new Strange.Pose(at.add(n.p.position().subtract(from).scale(small)), n.p.getYHeadRot(), n.p.getXRot())) != null;
			});
		}
	}

	public static void add() {
		walls();
		shapes();
		blocks();
		company();
		ground();
		labels();
		models();
	}
}
