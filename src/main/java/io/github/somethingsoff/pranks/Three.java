package io.github.somethingsoff.pranks;

import io.github.somethingsoff.Ctx;
import io.github.somethingsoff.Fx;
import io.github.somethingsoff.Kind;
import io.github.somethingsoff.Library;
import io.github.somethingsoff.Prank;
import io.github.somethingsoff.Real;
import io.github.somethingsoff.Triggers;
import io.github.somethingsoff.Triggers.On;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.List;

import static io.github.somethingsoff.pranks.Kit.*;

/** Level 3, "my game must be glitching". Things that go a bit wrong, things that write back, and a chicken with plans. */
public final class Three {
	private Three() {
	}

	private static void add(Kind kind, String id, String text, Prank.Act act) {
		Library.add(3, kind, id, text, act);
	}

	private static boolean made(Ctx c, int wide, int deep, int high, String cue, java.util.function.BiConsumer<Ctx, Site> make) {
		Site s = site(c, wide, deep, high, 180, 150, 8, 18);
		if (s == null) {
			return false;
		}
		away(c, s.mid(0, 1, 0), cue, n -> make.accept(n, s));
		return true;
	}

	public static void add() {
		signs();
		builds();
		home();
		company();
		glitches();
		moments();
	}

	private static void signs() {
		add(Kind.STORY, "keep off the grass", "a sign says keep off the grass. they don't. more signs turn up", c -> {
			BlockPos first = outdoors(c, 6);
			if (first == null) {
				return false;
			}
			String[] say = {"|KEEP OFF|THE GRASS", "|we meant|this grass", "that is|EXACTLY|the grass|we mentioned", "|fine", "|the grass is|telling|everyone"};
			away(c, Vec3.atCenterOf(first), "block.wood.place", n -> sign(n, first, "oak", say[0]));
			int[] next = {1};
			c.repeat(240, 12000, n -> {
				if (!n.level.getBlockState(n.p.blockPosition().below()).is(Blocks.GRASS_BLOCK)) {
					return true;
				}
				BlockPos at = outdoors(n, 4);
				if (at != null && offscreen(n, Vec3.atCenterOf(at)) && sign(n, at, "oak", say[next[0]])) {
					noise(n, "block.wood.place", Vec3.atCenterOf(at), 1, 1);
					next[0]++;
				}
				return next[0] < say.length;
			});
			return true;
		});
		add(Kind.THING, "wet floor", "a wet floor sign next to a bucket. it's right, too: they slip", c -> made(c, 3, 2, 2, "item.bucket.empty", (n, s) -> {
			build(n, s, "w=water_cauldron[level=2]", "w../...");
			sign(n, s, 0, 0, 0, "bamboo", "CAUTION||WET FLOOR|");
			put(n, s, 1, 0, 0, "light_blue_carpet");
			Real.gadget(n, "slip", s.at(1, 0, 0));
		}));
		Real.onStep("slip", (c, pos) -> slip(c));
		add(Kind.THING, "a plaque", "a plaque goes up where they stood doing nothing, to mark the occasion", c -> {
			Triggers.attempt(c, On.IDLE, 1, 30, n -> {
				BlockPos here = n.p.blockPosition();
				n.when(10, m -> m.p.position().distanceTo(Vec3.atCenterOf(here)) > 5 && offscreen(m, Vec3.atCenterOf(here)), m -> {
					if (sign(m, here, "dark_oak", name(m) + "|stood here|and did|nothing")) {
						noise(m, "block.anvil.use", Vec3.atCenterOf(here), 0.4, 1.6);
					}
				});
				return true;
			});
			return true;
		});
		add(Kind.THING, "in loving memory", "a little memorial where they last died, with flowers and a review", c -> {
			var died = c.p.getLastDeathLocation().orElse(null);
			if (died == null || died.dimension() != c.level.dimension() || !c.level.isLoaded(died.pos()) || died.pos().distToCenterSqr(c.p.position()) > 80 * 80) {
				return false;
			}
			Vec3 floor = c.floor(Vec3.atCenterOf(died.pos()));
			if (floor == null) {
				return false;
			}
			BlockPos at = BlockPos.containing(floor);
			String how = c.any(List.of("it was|not close", "we all saw it", "10/10|would watch|again"));
			away(c, floor, n -> {
				if (sign(n, at, "spruce", "RIP " + name(n) + "|" + how)) {
					for (Direction d : Direction.Plane.HORIZONTAL) {
						if (n.level.getBlockState(at.relative(d).below()).isSolidRender()) {
							Real.put(n, at.relative(d), Blocks.POTTED_WITHER_ROSE.defaultBlockState());
						}
					}
				}
			});
			return true;
		});
		add(Kind.STORY, "letterbox", "a letterbox turns up with a letter for them in it. the letters get more personal", c -> {
			Site s = site(c, 1, 1, 3, 0, 120, 6, 14);
			if (s == null) {
				return false;
			}
			away(c, s.mid(0, 1, 0), "block.barrel.close", n -> {
				build(n, s, "f=spruce_fence b=barrel[facing=south]", "f", "b");
				BlockPos box = s.at(0, 1, 0);
				String[][] post = {
						{"To the occupier", "Dear Occupier,\n\nWelcome to the area!\n\nPlease keep the noise down.\n\nYour neighbour"},
						{"To the occupier (2)", "Dear Occupier,\n\nThank you for your letter.\n\nWe know you didn't send one. We were being polite.\n\nYour neighbour"},
						{"FINAL reminder", "Dear " + name(n) + ",\n\nYou have jumped " + n.p.getStats().getValue(Stats.CUSTOM.get(Stats.JUMP)) + " times since you moved in.\n\nWe live downstairs.\n\nYour neighbour"},
						{"Sorry", "Dear " + name(n) + ",\n\nSorry about the last letter. I was tired.\n\nWould you like an egg?\n\nG"}};
				int[] next = {0};
				n.repeat(20, 48000, m -> {
					if (!Real.ours(m.level, box) || m.level.dimension() != n.level.dimension()) {
						return m.level.dimension() != n.level.dimension();
					}
					if (m.level.getBlockEntity(box) instanceof net.minecraft.world.Container in && in.isEmpty() && (next[0] == 0 || m.p.position().distanceTo(Vec3.atCenterOf(box)) > 8)) {
						fill(m, box, book(post[next[0]][0], "Next Door", post[next[0]][1]));
						if (next[0] == 3) {
							fill(m, box, item("egg", 1));
						}
						noise(m, "block.barrel.close", Vec3.atCenterOf(box), 1, 1);
						next[0]++;
					}
					return next[0] < post.length;
				});
			});
			return true;
		});
		add(Kind.THING, "volume four", "a book about them. it's volume four, and it's accurate", c -> {
			var did = Triggers.journal(c.id());
			if (did.size() < 8) {
				return false;
			}
			BlockPos at = c.any(c.seen(s -> s.isSolidRender()).stream().filter(p -> c.level.getBlockState(p.above()).isAir() && Math.abs(p.getY() + 1 - c.p.getBlockY()) < 2).toList());
			if (at == null) {
				return false;
			}
			StringBuilder first = new StringBuilder("Today they");
			did.stream().map(d -> d.on().text).distinct().limit(7).forEach(what -> first.append("\n- had to ").append(what));
			String page = first.append("\n\nNothing new.").toString();
			int dug = Triggers.dug(c.id()).size();
			away(c, Vec3.atCenterOf(at.above()), "item.book.put", n -> drop(n, Vec3.atCenterOf(at.above()),
					book("Watching " + (name(n).length() > 14 ? "Them" : name(n)) + ", Vol. 4", "Anonymous", page, "They broke " + dug + " blocks and looked behind them twice.\n\nI don't think they suspect.", "Volume 5 out soon."), Vec3.ZERO));
			return true;
		});
		add(Kind.THING, "lost cow poster", "a lost cow poster. later on, the cow", c -> {
			Site s = site(c, 2, 1, 3, 180, 150, 7, 15);
			if (s == null) {
				return false;
			}
			away(c, s.mid(0, 1, 0), "item.book.page_turn", n -> {
				build(n, s, "p=stripped_oak_log", "p.", "p.");
				BlockPos post = s.at(-1, 1, 1);
				if (Real.put(n, post, state("oak_wall_sign[facing=south]").rotate(s.turn()))) {
					write(n, post, "LOST COW|brown, 4 legs|answers to|PATRICIA");
				}
				n.later(Ctx.hurry ? 40 : 2400, m -> {
					Vec3 to = m.standing(180, 40, 7, 12);
					if (to != null) {
						Cow cow = stay(m, "cow", to, e -> call(e, "Patricia"));
						if (cow != null) {
							noise(m, "entity.cow.ambient", to, 1.2, 1);
							follow(m, cow, 6000, 3);
						}
					}
				});
			});
			return true;
		});
	}

	/** Wanders along after them. */
	static void follow(Ctx c, net.minecraft.world.entity.Mob mob, int ticks, double gap) {
		c.repeat(15, ticks, n -> {
			if (mob.isRemoved()) {
				return false;
			}
			if (n.level == mob.level() && n.p.distanceTo(mob) > gap && n.p.distanceTo(mob) < 40) {
				mob.getNavigation().moveTo(n.p, 1.25);
			}
			return true;
		});
	}

	/** Feet go one way, they go the other. */
	static void slip(Ctx c) {
		Vec3 way = Vec3.directionFromRotation(0, c.p.getYRot());
		noise(c, "entity.slime.squish", c.p.position(), 1, 1.5);
		Fx.shove(c.p, way.x * 0.7, 0.35, way.z * 0.7);
		Fx.look(c.p, c.p.getYRot() + 150, -70);
		c.later(12, n -> hurt(n, 1, "fall"));
	}

	private static void builds() {
		add(Kind.BUILD, "bricked up", "in a cave: a doorway somebody has bricked up. there is a room behind it", c -> {
			if (c.openSky() || c.p.getY() > 55) {
				return false;
			}
			for (BlockPos pos : c.seen(s -> s.is(Blocks.STONE) || s.is(Blocks.DEEPSLATE))) {
				Direction out = towards(c, pos), in = out.getOpposite();
				if (!Real.free(c.level, pos.relative(out)) || !Real.free(c.level, pos.above().relative(out)) || Vec3.atCenterOf(pos).distanceTo(c.p.position()) < 5) {
					continue;
				}
				boolean solid = true;
				for (BlockPos p : BlockPos.betweenClosed(pos.relative(in, 0).relative(out.getClockWise(), 2).below(), pos.relative(in, 5).relative(out.getCounterClockWise(), 2).above(2))) {
					solid &= Real.wild(c.level.getBlockState(p));
				}
				if (!solid) {
					continue;
				}
				away(c, Vec3.atCenterOf(pos), "block.stone.place", n -> {
					for (int y = 0; y < 2; y++) {
						for (int deep = 1; deep <= 4; deep++) {
							for (int side = -1; side <= 1; side++) {
								Real.swap(n, pos.relative(in, deep).relative(out.getClockWise(), side).above(y), Blocks.AIR.defaultBlockState());
							}
						}
						Real.swap(n, pos.above(y), (y == 0 ? Blocks.CRACKED_STONE_BRICKS : Blocks.BRICKS).defaultBlockState());
					}
					Real.put(n, pos.relative(in, 4), state("oak_stairs[facing=" + in.getName() + "]"));
					Real.put(n, pos.relative(in, 4).relative(out.getClockWise()), Blocks.CRAFTING_TABLE.defaultBlockState());
					Real.put(n, pos.relative(in, 4).relative(out.getClockWise()).above(), Blocks.REDSTONE_TORCH.defaultBlockState());
					BlockPos sign = pos.relative(in, 2);
					if (Real.put(n, sign, state("oak_sign[rotation=" + Math.round(out.toYRot() / 22.5f) % 16 + "]"))) {
						write(n, sign, "|you were not|supposed to|find this");
					}
					BlockPos box = pos.relative(in, 4).relative(out.getCounterClockWise());
					if (Real.put(n, box, state("barrel[facing=up]"))) {
						fill(n, box, item("cookie", 3), book("Day 1", "nobody", "Day 1\n\nBuilt a room. Very happy with it.", "Day 2\n\nForgot to build a door."));
					}
				});
				return true;
			}
			return false;
		});
		add(Kind.BUILD, "bus stop", "a bus stop, with a shelter, a timetable, and someone waiting", c -> made(c, 5, 2, 4, "entity.villager.ambient", (n, s) -> {
			build(n, s, "s=smooth_stone g=glass f=iron_bars b=spruce_stairs[facing=north] r=smooth_stone_slab", "gbbbg/....f", "ggggg/....f", "ggggg/....f", "rrrrr/rrrrr");
			wallSign(n, s, 0, 2, 0, "birch", "BUS 12|every 10 mins|last seen:|never");
			stay(n, "villager", s.mid(1, 0, 0), e -> {
				((net.minecraft.world.entity.Mob) e).setNoAi(true);
				call(e, "waiting since Tuesday");
				Fx.face(e, s.mid(1, 1.5, 8));
			});
		}));
		add(Kind.BUILD, "abandoned camp", "an abandoned camp with a tent, a bed and a diary. the diary is about them", c -> made(c, 5, 4, 3, "block.wool.break", (n, s) -> {
			build(n, s, "w=white_wool b=barrel[facing=up] h=gray_bed[part=head,facing=north] f=gray_bed[part=foot,facing=north] c=campfire[lit=false]",
					"wh.w./wfbw./...../..c..", ".w.w./.w.w./...../.....", "..w../..w../...../.....");
			fill(n, s.at(0, 0, -2), item("bread", 2), item("torch", 3), book("Field Diary", "R.",
					"Day 1\n\nSet up camp. Quiet spot. No neighbours.", "Day 4\n\nSomeone called " + name(n) + " has moved in. They punch trees.", "Day 9\n\nThey put a torch down every three steps. Every three steps.", "Day 12\n\nThey've seen the smoke.\n\nLeaving tonight."));
		}));
		add(Kind.STORY, "the railway", "somebody is building a railway. one piece appears every time they look away, and then a chicken comes down it", c -> {
			Site s = site(c, 13, 1, 2, 0, 80, 7, 14);
			if (s == null) {
				return false;
			}
			int[] next = {0};
			c.repeat(12, 24000, n -> {
				int x = next[0] - 6;
				if (offscreen(n, s.mid(x, 0, 0)) || Ctx.hurry) {
					if (next[0] == 0) {
						s.level(n, 13, 1);
					}
					put(n, s, x, 0, 0, "powered_rail[powered=true,shape=east_west]");
					noise(n, "block.metal.place", s.mid(x, 0, 0), 0.7, 1);
					next[0]++;
				}
				if (next[0] < 13) {
					return true;
				}
				Entity cart = actor(n, "minecart", s.mid(-6, 0.1, 0), e -> {
				});
				Entity hen = cart == null ? null : actor(n, "chicken", s.mid(-6, 0.1, 0), e -> {
				});
				if (hen != null) {
					hen.startRiding(cart, true, false);
					cart.setDeltaMovement(s.front().getCounterClockWise().getUnitVec3().scale(0.35));
					noises(n, s.mid(0, 1, 0), 1.2, "block.note_block.bell@1~1.2 block.note_block.bell@6~1.2 entity.chicken.ambient@20~1");
				}
				return false;
			});
			return true;
		});
		add(Kind.BUILD, "tiny house", "a perfect little house, a few blocks high, with the light on. knocking gets a tiny voice", c -> made(c, 5, 5, 5, "block.wood.place", (n, s) -> {
			build(n, s, "o=oak_log p=birch_planks g=glass_pane d=oak_trapdoor[half=bottom,open=true,facing=south] l=lantern s=spruce_slab r=spruce_planks",
					"...../.opo./.plp./.odo./.....", "...../.pgp./.g.g./.pgp./.....", "sssss/srrrs/srrrs/srrrs/sssss", "...../.sss./.sss./.sss./.....");
			Real.gadget(n, "tiny house", s.at(0, 0, -1));
		}));
		Real.onTouch("tiny house", (c, pos) -> {
			noises(c, Vec3.atCenterOf(pos), 1, "block.wooden_trapdoor.open@1~1.8 entity.villager.no@8~2 block.wooden_trapdoor.close@24~1.8");
			Fx.hint(c.p, t(c.any(List.of("we don't want any", "he's not in", "wipe your feet", "do you have an appointment?"))));
		});
		add(Kind.THING, "flower trail", "flowers come up wherever they've walked. real ones", c -> {
			if (!c.level.getBlockState(c.p.blockPosition().below()).is(Blocks.GRASS_BLOCK)) {
				return false;
			}
			int[] many = {0};
			List<BlockState> kinds = java.util.stream.Stream.of("poppy", "dandelion", "azure_bluet", "oxeye_daisy", "cornflower", "pink_tulip").map(Kit::state).toList();
			c.repeat(6, 1200, n -> {
				BlockPos at = BlockPos.containing(n.offset(180, 1.6, 0.1));
				if (n.level.getBlockState(at.below()).is(Blocks.GRASS_BLOCK) && (n.moving() || Ctx.hurry) && Real.put(n, at, n.any(kinds))) {
					many[0]++;
				}
				return many[0] < 40;
			});
			return true;
		});
		add(Kind.THING, "scarecrow", "a scarecrow in the field. it's facing them. it's always facing them", c -> made(c, 1, 1, 3, "block.wool.place", (n, s) ->
				stay(n, "armor_stand", s.mid(0, 0, 0), (ArmorStand e) -> {
					e.setShowArms(true);
					e.setNoBasePlate(true);
					wear(e, EquipmentSlot.HEAD, "carved_pumpkin");
					wear(e, EquipmentSlot.CHEST, "leather_chestplate");
					wear(e, EquipmentSlot.LEGS, "leather_leggings");
					e.setLeftArmPose(new net.minecraft.core.Rotations(0, 0, -90));
					e.setRightArmPose(new net.minecraft.core.Rotations(0, 0, 90));
					turn(e, n.p.getEyePosition());
					n.repeat(10, 48000, m -> {
						if (m.level == e.level() && offscreen(m, e.position().add(0, 1, 0))) {
							turn(e, m.p.getEyePosition());
						}
						return !e.isRemoved();
					});
				})));
	}

	private static void home() {
		add(Kind.HOME, "bedside chair", "they wake up and there's a chair pulled up to the bed, facing it", c -> {
			Triggers.attempt(c, On.WAKE, 1, 40, n -> {
				BlockPos bed = null;
				for (BlockPos pos : BlockPos.betweenClosed(n.p.blockPosition().offset(-2, -1, -2), n.p.blockPosition().offset(2, 1, 2))) {
					if (n.level.getBlockState(pos).is(BlockTags.BEDS)) {
						bed = pos.immutable();
					}
				}
				if (bed == null) {
					return false;
				}
				for (Direction d : Direction.Plane.HORIZONTAL) {
					BlockPos at = bed.relative(d);
					if (n.level.getBlockState(at).isAir() && n.level.getBlockState(at.below()).isSolidRender() && Real.put(n, at, state("dark_oak_stairs[facing=" + d.getName() + "]"))) {
						noise(n, "block.wood.step", Vec3.atCenterOf(at), 0.6, 0.7);
						return true;
					}
				}
				return false;
			});
			return !c.seen(s -> s.is(BlockTags.BEDS)).isEmpty();
		});
		add(Kind.GERALD, "room mate", "a second bed next to theirs, with a chicken in it", c -> {
			for (BlockPos bed : c.seen(s -> s.is(BlockTags.BEDS) && s.getValue(net.minecraft.world.level.block.BedBlock.PART) == net.minecraft.world.level.block.state.properties.BedPart.HEAD)) {
				Direction way = c.level.getBlockState(bed).getValue(net.minecraft.world.level.block.BedBlock.FACING);
				for (Direction side : List.of(way.getClockWise(), way.getCounterClockWise())) {
					BlockPos head = bed.relative(side, 2), foot = head.relative(way.getOpposite());
					if (c.level.getBlockState(head).isAir() && c.level.getBlockState(foot).isAir() && c.level.getBlockState(head.below()).isSolidRender() && c.level.getBlockState(foot.below()).isSolidRender()) {
						away(c, Vec3.atCenterOf(head), "entity.chicken.ambient", n -> {
							Real.put(n, head, state("yellow_bed[part=head,facing=" + way.getName() + "]"));
							Real.put(n, foot, state("yellow_bed[part=foot,facing=" + way.getName() + "]"));
							stay(n, "chicken", Vec3.atBottomCenterOf(head).add(0, 0.57, 0), (Chicken e) -> {
								e.setNoAi(true);
								call(e, "Gerald");
							});
						});
						return true;
					}
				}
			}
			return false;
		});
		add(Kind.HOME, "a cake arrives", "a cake turns up in the house. somebody is eating it, one slice at a time, when nobody is looking", c -> {
			BlockPos at = indoors(c, 4);
			if (at == null) {
				return false;
			}
			away(c, Vec3.atCenterOf(at), n -> {
				Real.put(n, at, Blocks.CAKE.defaultBlockState());
				n.repeat(120, 12000, m -> {
					BlockState cake = m.level.getBlockState(at);
					if (!cake.is(Blocks.CAKE)) {
						return false;
					}
					int bites = cake.getValue(net.minecraft.world.level.block.CakeBlock.BITES);
					if (offscreen(m, Vec3.atCenterOf(at)) && bites < 6) {
						Real.alter(m, at, cake.setValue(net.minecraft.world.level.block.CakeBlock.BITES, bites + 1));
						noise(m, "entity.generic.eat", Vec3.atCenterOf(at), 0.8, 1);
						if (bites == 5) {
							noises(m, Vec3.atCenterOf(at), 1, "entity.player.burp@40~0.6");
						}
					}
					return true;
				});
			});
			return true;
		});
		add(Kind.HOME, "pots", "a flowerpot on the floor. there are more every time they look", c -> {
			BlockPos first = indoors(c, 3);
			if (first == null) {
				return false;
			}
			int[] many = {0};
			c.repeat(80, 12000, n -> {
				BlockPos at = first.offset(n.between(-3, 3), 0, n.between(-3, 3));
				if (offscreen(n, Vec3.atCenterOf(at)) && n.level.getBlockState(at).isAir() && n.level.getBlockState(at.below()).isSolidRender() && Real.put(n, at, Blocks.FLOWER_POT.defaultBlockState())) {
					many[0]++;
				}
				return many[0] < 14;
			});
			return true;
		});
		add(Kind.HOME, "biting chest", "a chest snaps shut on their fingers", c -> {
			Triggers.attempt(c, On.CLOSE, 1, 20, n -> {
				noise(n, "block.chest.close", n.p.position(), 1, 1.5);
				noise(n, "entity.fox.bite", n.p.position(), 1, 1);
				return hurt(n, 2, "generic");
			});
			return !c.findAll(s -> s.is(Blocks.CHEST) || s.is(Blocks.BARREL)).isEmpty();
		});
		add(Kind.HOME, "chest review", "a review of their chest, inside the chest. two stars", c -> {
			Box box = box(c, 3);
			return box != null && box.add(c, book("Honest Review", "A Customer", "Two stars.\n\nVisited this chest on a whim. Found " + box.things() + " things in it and no system whatsoever.", "Staff were friendly but kept walking in front of me and hitting trees.\n\nWould not store here again."));
		});
	}

	private static void company() {
		add(Kind.ANIMAL, "cow on the roof", "there's a cow on the roof. it's fine. it won't say how", c -> {
			int top = c.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, c.p.getBlockX(), c.p.getBlockZ());
			if (!Kit.home(c)) {
				return false;
			}
			for (int tries = 0; tries < 40; tries++) {
				BlockPos door = c.p.blockPosition().offset(c.between(-8, 8), 0, c.between(-8, 8));
				int y = c.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, door.getX(), door.getZ());
				BlockPos at = door.atY(y);
				BlockState under = c.level.getBlockState(at.below());
				if (y > c.p.getBlockY() + 2 && y < c.p.getBlockY() + 14 && y >= top - 6 && !Real.wild(under) && !under.is(BlockTags.LEAVES) && !under.is(BlockTags.LOGS) && under.isFaceSturdy(c.level, at.below(), Direction.UP)) {
					stay(c, "cow", Vec3.atBottomCenterOf(at), e -> {
					});
					noise(c, "entity.cow.ambient", Vec3.atCenterOf(at), 1.5, 1);
					return true;
				}
			}
			return false;
		});
		add(Kind.ANIMAL, "stacked", "a chicken is riding a sheep. they both seem to think this is normal", c -> {
			Sheep sheep = c.one(c.watched(Sheep.class, 20, s -> s.getPassengers().isEmpty()), false);
			if (sheep == null) {
				return false;
			}
			away(c, sheep.position(), "entity.chicken.ambient", n -> {
				Entity hen = stay(n, "chicken", sheep.position(), e -> {
				});
				if (hen != null) {
					hen.startRiding(sheep, true, false);
				}
			});
			return true;
		});
		add(Kind.ANIMAL, "the captain", "a turtle in a boat, in a captain's hat, on dry land", c -> {
			BlockPos at = outdoors(c, 8);
			if (at == null) {
				return false;
			}
			away(c, Vec3.atCenterOf(at), "block.bell.use", n -> {
				Entity boat = stay(n, "dark_oak_boat", Vec3.atBottomCenterOf(at), e -> call(e, "HMS Turtle"));
				Entity turtle = boat == null ? null : stay(n, "turtle", Vec3.atBottomCenterOf(at), e -> call(e, "The Captain"));
				if (turtle != null) {
					turtle.startRiding(boat, true, false);
				}
			});
			return true;
		});
		add(Kind.ANIMAL, "adopted", "a cow has decided they're its mum", c -> {
			Cow cow = c.one(c.watched(Cow.class, 20, e -> !e.isNoAi()), false);
			if (cow == null) {
				return false;
			}
			follow(c, cow, 9600, 2.5);
			c.repeat(260, 9600, n -> {
				if (!cow.isRemoved() && n.p.distanceTo(cow) < 10) {
					dust(n, "heart", cow.position().add(0, 1.6, 0), 0.3, 2);
				}
				return !cow.isRemoved();
			});
			return true;
		});
		add(Kind.GERALD, "through the wall", "a chicken digs its way out of the hillside, looks around, and carries on", c -> {
			for (BlockPos pos : c.seen(s -> s.is(BlockTags.DIRT) || s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.STONE))) {
				Direction out = towards(c, pos);
				if (pos.getY() >= c.p.getBlockY() && pos.getY() <= c.p.getBlockY() + 1 && Real.free(c.level, pos.relative(out)) && c.level.getBlockState(pos.relative(out.getOpposite())).isSolidRender()
						&& Vec3.atCenterOf(pos).distanceTo(c.p.position()) > 5) {
					Vec3 at = Vec3.atCenterOf(pos);
					BlockState was = c.level.getBlockState(pos);
					for (int i = 0; i < 4; i++) {
						c.later(1 + i * 9, n -> {
							noise(n, "block.gravel.hit", at, 1.2, 0.8);
							crumbs(n, was, at.add(out.getUnitVec3().scale(0.6)), 0.2, 12);
						});
					}
					c.later(40, n -> {
						if (Real.swap(n, pos, Blocks.AIR.defaultBlockState())) {
							noise(n, "block.gravel.break", at, 1.2, 0.8);
							Chicken hen = stay(n, "chicken", Vec3.atBottomCenterOf(pos), (Chicken e) -> {
								wear(e, EquipmentSlot.HEAD, "golden_helmet");
								call(e, "Gerald");
							});
							if (hen != null) {
								n.later(20, m -> go(hen, at.add(out.getUnitVec3().scale(12)), 1.3));
								noise(n, "entity.chicken.ambient", at, 1.3, 1);
							}
						}
					});
					return true;
				}
			}
			return false;
		});
		add(Kind.GERALD, "it hatches", "the egg in their pocket hatches. it thinks they're its mum", c -> {
			int slot = c.p.getInventory().findSlotMatchingItem(item("egg", 1));
			if (slot < 0) {
				return false;
			}
			Chicken chick = stay(c, "chicken", c.offset(20, 1.2, 0.2), (Chicken e) -> e.setBaby(true));
			if (chick == null) {
				return false;
			}
			noises(c, c.p.position(), 1, "entity.turtle.egg_crack@1~1.4 entity.chicken.egg@8~1.6 entity.chicken.ambient@16~1.8");
			follow(c, chick, 9600, 1.5);
			return true;
		});
	}

	private static void glitches() {
		add(Kind.BODY, "heavy boots", "their legs stop working properly for ten seconds", c -> {
			Fx.stat(c, Attributes.MOVEMENT_SPEED, -0.55, Operation.ADD_MULTIPLIED_TOTAL, 200);
			return true;
		});
		add(Kind.BODY, "sneeze", "they sneeze. it throws their aim off, scares the animals and hurts a tiny bit", c -> {
			noise(c, "entity.panda.pre_sneeze", c.p.position(), 1, 1);
			c.later(24, n -> {
				noise(n, "entity.panda.sneeze", n.p.position(), 1.2, 0.8);
				dust(n, "sneeze", n.offset(0, 0.8, 1.4), 0.1, 6);
				Fx.look(n.p, n.p.getYRot() + n.between(-25, 25), 50);
				hurt(n, 1, "generic");
				Two.herd(n, 12).forEach(a -> go(a, a.position().add(a.position().subtract(n.p.position()).normalize().scale(9)), 1.8));
			});
			return true;
		});
		add(Kind.BODY, "pins and needles", "they stood still too long and their foot's gone to sleep. walking hurts at first", c -> {
			Triggers.arm(c, On.IDLE, 1, 20, n -> n.when(3, Ctx::moving, m -> {
				Fx.stat(m, Attributes.MOVEMENT_SPEED, -0.4, Operation.ADD_MULTIPLIED_TOTAL, 100);
				hurt(m, 1, "generic");
				m.later(30, k -> hurt(k, 1, "generic"));
			}));
			return true;
		});
		add(Kind.SKY, "skipping sky", "the sky skips back a few hours like a scratched record, then catches up", c -> {
			if (!c.overworld() || !c.openSky()) {
				return false;
			}
			for (int i = 0; i < 4; i++) {
				c.later(1 + i * 14, n -> Fx.sky(n.p, -1800));
				c.later(6 + i * 14, n -> Fx.sky(n.p, 0));
			}
			c.undo(70, n -> Fx.realSky(n.p));
			return true;
		});
		add(Kind.SKY, "rain in the wrong place", "it rains, only for them, only for a minute", c -> {
			if (!c.rainShows() || c.level.isRaining()) {
				return false;
			}
			Fx.rain(c.p, 1, 0);
			c.undo(1100, n -> Fx.realRain(n.p));
			return true;
		});
		add(Kind.SCREEN, "someone sighs", "words above the hotbar, like subtitles: [someone sighs]", c -> {
			String line = c.any(List.of("[someone sighs]", "[chair creaks]", "[distant clucking]", "[they still haven't noticed]", "[door closes quietly]"));
			Fx.hint(c.p, t(line, net.minecraft.ChatFormatting.GRAY));
			return true;
		});
		add(Kind.SCREEN, "autosave", "the game says it's saving. then that it's saved the wrong one", c -> {
			Fx.hint(c.p, t("Autosaving..."));
			c.later(45, n -> Fx.hint(n.p, t("Autosaving... done")));
			c.later(95, n -> Fx.hint(n.p, t("Autosaving... oh no")));
			return true;
		});
		add(Kind.ITEM, "wrong hand luggage", "what they're holding looks like a raw fish for a bit. it still works", c -> {
			int slot = c.p.getInventory().getSelectedSlot();
			return !c.p.getInventory().getItem(slot).isEmpty() && Fx.fakeItem(c, slot, 160, was -> new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SALMON, was.getCount()));
		});
	}

	private static void moments() {
		add(Kind.REACTION, "please stop", "the block they broke comes back with a sign on: please stop", c -> {
			Triggers.attempt(c, On.BREAK, 1, 20, n -> {
				var dug = Triggers.dug(n.id());
				if (dug.isEmpty() || !Real.wild(dug.getLast().was()) || !sky(n, dug.getLast().pos().above())) {
					return false;
				}
				var last = dug.getLast();
				away(n, Vec3.atCenterOf(last.pos()), "block.stone.place", m -> {
					Real.put(m, last.pos(), last.was());
					sign(m, last.pos().above(), "oak", "|please|stop");
				});
				return true;
			});
			return true;
		});
		add(Kind.REACTION, "receipt", "they finish crafting and get a receipt", c -> {
			Triggers.arm(c, On.CRAFT, 1, 20, n -> n.when(3, m -> m.p.containerMenu == m.p.inventoryMenu, m -> {
				noise(m, "block.note_block.bell", m.p.position(), 0.8, 1.8);
				drop(m, m.offset(0, 1.2, 1), item("paper", "Receipt", "1x use of table ... 2 emeralds", "1x thinking about it ... 1 emerald", "service charge ... 9 emeralds", "thank you, come again"), new Vec3(0, 0.1, 0));
			}));
			return !c.findAll(s -> s.is(Blocks.CRAFTING_TABLE)).isEmpty();
		});
		add(Kind.REACTION, "steps in tune", "every step they take plays the next note of a song. it only works while they keep walking", c -> {
			int[] notes = {6, 6, 13, 13, 15, 15, 13, 11, 11, 10, 10, 8, 8, 6};
			int[] next = {0};
			c.repeat(6, 900, n -> {
				if (n.p.onGround() && n.moving() || Ctx.hurry) {
					noise(n, "block.note_block.xylophone", n.p.position(), 0.7, Math.pow(2, (notes[next[0]++ % notes.length] - 12) / 12.0));
				}
				return true;
			});
			return true;
		});
		add(Kind.REACTION, "well done", "they win a fight and get a round of polite applause from nowhere", c -> {
			Triggers.arm(c, On.KILL, 1, 20, n -> {
				for (int i = 0; i < 26; i++) {
					n.later(4 + i * 2, m -> Fx.play(m.p, "entity.player.attack.nodamage", m.offset(m.between(90, 270), 6, 1), 0.5f, 1.5f + m.rnd.nextFloat() * 0.5f));
				}
				n.later(60, m -> Fx.play(m.p, "entity.villager.celebrate", m.offset(180, 6, 1), 0.7f, 1));
			});
			return true;
		});
		add(Kind.REACTION, "nettles", "the grass stings them. just that one bit", c -> {
			if (c.seen(s -> s.is(Blocks.SHORT_GRASS) || s.is(Blocks.TALL_GRASS) || s.is(Blocks.FERN)).isEmpty()) {
				return false;
			}
			c.when(5, n -> n.level.getBlockState(n.p.blockPosition()).is(Blocks.SHORT_GRASS) || n.level.getBlockState(n.p.blockPosition()).is(Blocks.FERN), n -> {
				hurt(n, 1, "sweet_berry_bush");
				n.later(20, m -> hurt(m, 1, "sweet_berry_bush"));
				noise(n, "block.sweet_berry_bush.pick_berries", n.p.position(), 1, 0.8);
			});
			return true;
		});
		add(Kind.SOUND, "ice cream van", "an ice cream van drives past. there's no road, and no van", c -> {
			String[] tune = "10 11 13 13 11 10 8 6 6 8 10 10 8 8 10 11 13 13 11 10 8 6 6 8 10 8 6 6".split(" ");
			Vec3 from = c.offset(-70, 34, 2), to = c.offset(70, 34, 2);
			for (int i = 0; i < tune.length; i++) {
				Vec3 at = from.lerp(to, i / (double) tune.length);
				float pitch = (float) Math.pow(2, (Integer.parseInt(tune[i]) - 12) / 12.0);
				c.later(1 + i * 6, n -> Fx.play(n.p, "block.note_block.chime", at, 2.6f, pitch));
			}
			return true;
		});
		add(Kind.SOUND, "ding", "a lift goes ding as they walk through a door", c -> {
			BlockPos door = door(c);
			if (door == null) {
				return false;
			}
			close(c, Vec3.atCenterOf(door), 1.3, 10, n -> noises(n, Vec3.atCenterOf(door), 1, "block.note_block.bell@1~1.4 block.piston.extend@8~1.6"));
			return true;
		});
		add(Kind.FRIEND, "letter from a friend", "a letter from a friend that the friend never wrote. the friend gets one too", c -> {
			var f = c.friend();
			if (f == null || f.hasInfiniteMaterials() || c.p.hasInfiniteMaterials() || f.getInventory().getFreeSlot() < 0 || c.p.getInventory().getFreeSlot() < 0) {
				return false;
			}
			c.p.getInventory().add(book("Read this alone", f.getScoreboardName(), "Don't say anything out loud.\n\nJust nod if you've seen the chicken."));
			f.getInventory().add(book("Read this alone", name(c), "Don't say anything out loud.\n\nJust nod if you've seen the chicken."));
			for (var who : List.of(c.p, f)) {
				Fx.play(who, "item.book.page_turn", who.position(), 1, 1);
				Fx.play(who, "entity.item.pickup", who.position(), 0.4f, 1);
			}
			return true;
		});
		add(Kind.FRIEND, "swapped faces", "a friend looks like a different friend, or like nobody they know, until they get close", c -> {
			var f = c.any(c.friends().stream().filter(c::sees).toList());
			if (f == null) {
				return false;
			}
			Fx.fakeWear(c, f, EquipmentSlot.HEAD, item("carved_pumpkin", 1), 200);
			Fx.fakeScale(c, f, 1.25, 200);
			return true;
		});
		add(Kind.GAME, "odd one out", "five potted poppies in a row, one is a tulip. touching the odd one wins a real prize", c -> made(c, 5, 1, 2, "block.decorated_pot.place", (n, s) -> {
			s.level(n, 5, 1);
			int odd = n.between(-2, 2);
			for (int x = -2; x <= 2; x++) {
				put(n, s, x, 0, 0, x == odd ? "potted_red_tulip" : "potted_poppy");
			}
			Real.gadget(n, "odd pot", s.at(odd, 0, 0));
		}));
		Real.onTouch("odd pot", (c, pos) -> {
			tune(c, "bell", "13:3 17:3 20:3 25:6", Vec3.atCenterOf(pos), 1);
			dust(c, "happy_villager", Vec3.atCenterOf(pos), 0.5, 14);
			drop(c, Vec3.atCenterOf(pos).add(0, 0.6, 0), c.any(List.of(item("emerald", 2), item("golden_carrot", 3), item("egg", "Second Place"))), new Vec3(0, 0.25, 0));
			c.later(1, n -> Real.swap(n, pos, Blocks.POTTED_POPPY.defaultBlockState()));
		});
	}
}
