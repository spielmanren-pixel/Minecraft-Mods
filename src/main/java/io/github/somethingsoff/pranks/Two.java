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
import net.minecraft.core.Rotations;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static io.github.somethingsoff.pranks.Kit.*;

/** Level 2, more "huh, that's weird". Somebody has clearly been here. They leave nice things. It's a bit much. */
public final class Two {
	private Two() {
	}

	private static void add(Kind kind, String id, String text, Prank.Act act) {
		Library.add(2, kind, id, text, act);
	}

	/** A small build, put up behind their back, with a noise so they turn round. */
	private static boolean small(Ctx c, int wide, int deep, int high, String cue, java.util.function.BiConsumer<Ctx, Site> make) {
		Site s = site(c, wide, deep, high, 180, 150, 8, 16);
		if (s == null) {
			return false;
		}
		away(c, s.mid(0, 1, 0), cue, n -> make.accept(n, s));
		return true;
	}

	public static void add() {
		things();
		home();
		company();
		moments();
	}

	private static void things() {
		add(Kind.THING, "tiny front door", "a tree gets a tiny front door, with a doorbell and a porch light. ringing it gets an answer", c -> {
			BlockPos log = trunk(c);
			if (log == null) {
				return false;
			}
			while (c.level.getBlockState(log.below()).is(BlockTags.LOGS)) {
				log = log.below();
			}
			Direction way = towards(c, log);
			BlockPos front = log.relative(way);
			if (!Real.free(c.level, front) || !Real.free(c.level, front.above()) || !c.level.getBlockState(log.above()).is(BlockTags.LOGS)) {
				return false;
			}
			away(c, Vec3.atCenterOf(front), "block.wooden_trapdoor.close", n -> {
				Real.put(n, front, state("spruce_trapdoor[half=bottom,open=true,facing=" + way.getName() + "]"));
				Real.put(n, front.above(), state("oak_button[face=wall,facing=" + way.getName() + "]"));
				Real.gadget(n, "doorbell", front.above());
				BlockPos beside = front.relative(way.getClockWise());
				if (n.level.getBlockState(beside.below()).isSolidRender()) {
					Real.put(n, beside, Blocks.LANTERN.defaultBlockState());
				}
			});
			return true;
		});
		Real.onTouch("doorbell", (c, pos) -> {
			noises(c, Vec3.atCenterOf(pos), 1, "block.note_block.bell@1~1.19 block.note_block.bell@9~0.94 "
					+ c.any(List.of("block.wooden_trapdoor.open@40~1.6 entity.villager.no@48~1.9 block.wooden_trapdoor.close@66~1.6",
					"entity.chicken.ambient@44~1", "entity.villager.ambient@44~2 entity.villager.ambient@60~2 block.wooden_trapdoor.close@80~1.6")));
		});
		add(Kind.THING, "still warm", "a small camp with the fire only just put out, and nobody there", c -> small(c, 5, 3, 2, "block.fire.extinguish", (n, s) -> {
			build(n, s, "c=campfire[lit=false] l=oak_log[axis=x] m=oak_log[axis=z]", ".l.../..c.m/.....");
			dust(n, "campfire_cosy_smoke", s.mid(0, 0.6, -1), 0.1, 6);
			n.repeat(20, 2400, m -> {
				dust(m, "smoke", s.mid(0, 0.5, -1), 0.1, 2);
				return true;
			});
		}));
		add(Kind.THING, "fairy ring", "a perfect ring of mushrooms. standing in the middle of it hums", c -> small(c, 5, 5, 2, "block.fungus.place", (n, s) -> {
			s.level(n, 5, 5);
			for (int[] at : new int[][]{{-1, 0}, {0, 0}, {1, 0}, {2, -1}, {2, -2}, {2, -3}, {1, -4}, {0, -4}, {-1, -4}, {-2, -3}, {-2, -2}, {-2, -1}}) {
				BlockPos pos = s.at(at[0], 0, at[1]);
				// Mushrooms fall over in daylight on grass, so they get something shadier to stand on.
				Real.swap(n, pos.below(), Blocks.PODZOL.defaultBlockState());
				Real.put(n, pos, (n.rnd.nextInt(3) == 0 ? Blocks.BROWN_MUSHROOM : Blocks.RED_MUSHROOM).defaultBlockState());
			}
			Real.gadget(n, "fairy ring", s.at(0, 0, -2));
			Real.swap(n, s.at(0, -1, -2), Blocks.MOSS_BLOCK.defaultBlockState());
			Real.put(n, s.at(0, 0, -2), Blocks.PINK_PETALS.defaultBlockState());
		}));
		Real.onStep("fairy ring", (c, pos) -> {
			tune(c, "chime", "6:5 10:5 13:5 18:12", Vec3.atCenterOf(pos), 0.8);
			dust(c, "end_rod", Vec3.atCenterOf(pos).add(0, 1, 0), 1.2, 14);
		});
		add(Kind.THING, "gravel arrow", "an arrow laid out in the ground in gravel, pointing at nothing in particular", c -> small(c, 5, 6, 1, "block.gravel.place", (n, s) -> {
			s.level(n, 5, 6);
			ground(n, s, "g=gravel", "..g../.ggg./g.g.g/..g../..g../..g..");
		}));
		add(Kind.THING, "chair with a view", "a chair in the wild, turned to face the view, with a little table", c -> small(c, 3, 2, 2, "block.wood.place", (n, s) ->
				build(n, s, "s=spruce_stairs[facing=south] f=spruce_fence p=spruce_pressure_plate g=short_grass", "sf./...", ".p./...")));
		add(Kind.THING, "door to nowhere", "a door standing in a field. going through it makes a doorbell ring", c -> small(c, 3, 1, 3, "block.wooden_door.close", (n, s) -> {
			build(n, s, "l=stripped_dark_oak_log d=dark_oak_door[half=lower,facing=north] u=dark_oak_door[half=upper,facing=north] p=dark_oak_slab", "ldl", "lul", "ppp");
			Real.gadget(n, "shop door", s.at(0, 0, 0));
		}));
		Real.onStep("shop door", (c, pos) -> noises(c, Vec3.atCenterOf(pos), 1, "block.note_block.bell@1~1.78 block.note_block.bell@5~1.41"));
		add(Kind.THING, "polite gate", "a garden gate with no fence, no garden, and a neat little path through it", c -> small(c, 3, 3, 2, "block.fence_gate.close", (n, s) -> {
			s.level(n, 3, 3);
			ground(n, s, "p=dirt_path", ".p./.../.p.");
			build(n, s, "f=oak_fence g=oak_fence_gate[facing=south] l=oak_leaves[persistent=true]", ".../fgf/...");
		}));
		add(Kind.THING, "reading corner", "somebody's reading spot in the woods, with the book left open", c -> small(c, 4, 3, 2, "item.book.page_turn", (n, s) -> {
			build(n, s, "b=bookshelf s=birch_stairs[facing=north] l=lantern t=lectern[facing=south] c=moss_carpet", "bb.l/..../.s..", "l.../..../....");
			fill(n, s.at(-1, 0, 0), item("book", 1));
			put(n, s, 1, 0, 0, "lectern[facing=south,has_book=true]");
			if (n.level.getBlockEntity(s.at(1, 0, 0)) instanceof net.minecraft.world.level.block.entity.LecternBlockEntity desk) {
				desk.setBook(book("Sitting Quietly", "Volume 2 of 1", "Chapter 9\n\nOnce you have found a spot to sit, look around.\n\nSomeone was sitting there before you.", "They will be back for this book.\n\nPlease don't lose my place."));
			}
		}));
		add(Kind.THING, "picnic", "a picnic for two, laid out nicely. one slice is already gone", c -> small(c, 3, 3, 1, "entity.generic.eat", (n, s) -> {
			build(n, s, "w=white_carpet r=red_carpet c=cake[bites=1]", "rwr/w.w/rwr");
			put(n, s, 0, 0, -1, "cake[bites=1]");
		}));
		add(Kind.THING, "washing line", "someone's washing is hanging out to dry", c -> small(c, 5, 2, 3, "block.wool.place", (n, s) -> {
			build(n, s, "f=birch_fence", "f...f/.....", "f...f/.....", "fffff/.....");
			for (int x = -1; x <= 1; x++) {
				put(n, s, x, 2, 0, new String[]{"light_blue", "white", "pink"}[x + 1] + "_wall_banner[facing=south]");
			}
		}));
		add(Kind.THING, "warm snowman", "a snowman, standing about where it never snows. he isn't melting", c -> {
			BlockPos here = c.p.blockPosition();
			return !c.level.getBiome(here).value().coldEnoughToSnow(here, c.level.getSeaLevel()) && small(c, 1, 1, 3, "block.snow.place",
					(n, s) -> build(n, s, "s=snow_block p=carved_pumpkin[facing=south]", "s", "s", "p"));
		});
		add(Kind.THING, "made bed", "a bed in the middle of a field, made, with a bedside lamp on", c -> small(c, 3, 2, 2, "block.wool.place", (n, s) ->
				build(n, s, "h=light_blue_bed[part=head,facing=north] f=light_blue_bed[part=foot,facing=north] n=oak_planks l=lantern", ".hn/.f.", "..l/...")));
		add(Kind.THING, "the corner man", "an armour stand with its face to a wall, like it's thinking about what it did", c -> {
			for (BlockPos pos : c.seen(BlockState::isSolidRender)) {
				Direction way = towards(c, pos);
				BlockPos at = pos.relative(way);
				if (c.level.getBlockState(at).isAir() && c.level.getBlockState(at.above()).isAir() && c.level.getBlockState(at.below()).isSolidRender()
						&& c.level.getBlockState(pos.above()).isSolidRender() && Vec3.atCenterOf(at).distanceTo(c.p.position()) > 6) {
					away(c, Vec3.atCenterOf(at), "entity.armor_stand.place", n -> stay(n, "armor_stand", Vec3.atBottomCenterOf(at), (ArmorStand e) -> {
						e.setYRot(way.getOpposite().toYRot());
						e.setHeadPose(new Rotations(35, 0, 0));
						e.setShowArms(true);
						wear(e, net.minecraft.world.entity.EquipmentSlot.CHEST, "leather_chestplate");
					}));
					return true;
				}
			}
			return false;
		});
		add(Kind.THING, "growing cairn", "a neat stack of stones, and every time they look back it's one taller", c -> {
			Site s = site(c, 1, 1, 7, 0, 100, 7, 15);
			if (s == null) {
				return false;
			}
			String[] stones = {"cobblestone", "cobblestone_wall", "andesite_wall", "stone_brick_wall", "mossy_cobblestone_wall", "stone_button[face=floor]"};
			int[] next = {0};
			c.repeat(20, 24000, n -> {
				if (n.level.dimension() == c.level.dimension() && (Ctx.hurry || offscreen(n, s.mid(0, next[0], 0)))) {
					put(n, s, 0, next[0], 0, stones[next[0]]);
					next[0]++;
				}
				return next[0] < stones.length;
			});
			return true;
		});
	}

	private static void home() {
		add(Kind.HOME, "alphabetical", "one of their chests has been sorted into alphabetical order", c -> {
			Box box = box(c, 5);
			if (box == null) {
				return false;
			}
			List<ItemStack> all = new ArrayList<>();
			for (int i = 0; i < box.in().getContainerSize(); i++) {
				all.add(box.in().getItem(i));
			}
			all.sort(Comparator.comparing((ItemStack s) -> s.isEmpty()).thenComparing(s -> s.getHoverName().getString()));
			for (int i = 0; i < all.size(); i++) {
				box.in().setItem(i, all.get(i));
			}
			box.in().setChanged();
			return true;
		});
		add(Kind.HOME, "IOU", "a note in a chest: IOU one cobblestone", c -> {
			Box box = box(c, 2);
			return box != null && box.add(c, item("paper", "IOU 1 cobblestone", "will bring it back tuesday", "dont count the others"));
		});
		add(Kind.HOME, "someone's lunch", "somebody has been keeping their lunch in this chest", c -> {
			Box box = box(c, 2);
			return box != null && box.add(c, item("baked_potato", "My Lunch", "please do not eat", "i counted them"));
		});
		add(Kind.HOME, "parcel", "a knock at the door, and a parcel on the step", c -> {
			BlockPos door = door(c);
			if (door == null) {
				return false;
			}
			for (Direction side : Direction.Plane.HORIZONTAL) {
				BlockPos at = door.relative(side, 2);
				if (c.level.getBlockState(at).isAir() && sky(c, at) && c.level.getBlockState(at.below()).isSolidRender()) {
					away(c, Vec3.atCenterOf(at), n -> {
						if (Real.put(n, at, state("barrel[facing=up]"))) {
							fill(n, at, item("cookie", 5), item("paper", "Sorry we missed you", "we knocked", "you were standing right there"));
							noises(n, Vec3.atCenterOf(door), 1, "entity.zombie.attack_wooden_door@1~1.7 entity.zombie.attack_wooden_door@7~1.7 entity.zombie.attack_wooden_door@13~1.7");
						}
					});
					return true;
				}
			}
			return false;
		});
		add(Kind.HOME, "welcome mat", "a mat at the front door, and everyone who steps on it gets a ding-dong", c -> {
			BlockPos door = door(c);
			if (door == null) {
				return false;
			}
			for (Direction side : Direction.Plane.HORIZONTAL) {
				BlockPos at = door.relative(side);
				if (c.level.getBlockState(at).isAir() && sky(c, at) && c.level.getBlockState(at.below()).isSolidRender()) {
					away(c, Vec3.atCenterOf(at), n -> {
						if (Real.put(n, at, state("brown_carpet"))) {
							Real.gadget(n, "mat", at);
						}
					});
					return true;
				}
			}
			return false;
		});
		Real.onStep("mat", (c, pos) -> noises(c, Vec3.atCenterOf(pos), 0.8, "block.note_block.chime@1~1.19 block.note_block.chime@9~0.94"));
		add(Kind.HOME, "indoor mushrooms", "one mushroom on the floor. then two. then four", c -> {
			BlockPos first = indoors(c, 4);
			if (first == null || c.level.getMaxLocalRawBrightness(first) > 12) {
				return false;
			}
			List<BlockPos> grown = new ArrayList<>(List.of(first));
			c.repeat(200, 24000, n -> {
				BlockPos from = n.any(grown);
				BlockPos at = grown.size() == 1 && Real.free(n.level, first) ? first : from.offset(n.between(-2, 2), 0, n.between(-2, 2));
				if (offscreen(n, Vec3.atCenterOf(at)) && n.level.getBlockState(at).isAir() && n.level.getBlockState(at.below()).isSolidRender()
						&& Real.put(n, at, Blocks.BROWN_MUSHROOM.defaultBlockState())) {
					grown.add(at);
				}
				return grown.size() < 9;
			});
			return true;
		});
		add(Kind.HOME, "house of open doors", "every door nearby opens, one after another, as if someone is walking through", c -> {
			List<BlockPos> all = c.findAll(s -> s.is(BlockTags.WOODEN_DOORS) && !s.getValue(net.minecraft.world.level.block.DoorBlock.OPEN)
					&& s.getValue(net.minecraft.world.level.block.DoorBlock.HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER);
			if (all.size() < 2) {
				return false;
			}
			int when = 5;
			for (BlockPos door : all.subList(0, Math.min(5, all.size()))) {
				c.later(when, n -> swing(n, door, true));
				c.undo(when + 45, n -> swing(n, door, false));
				when += 28;
			}
			return true;
		});
	}

	private static void company() {
		add(Kind.ANIMAL, "Susan", "one of the cows has a name tag. it says Susan. nobody did that", c -> {
			Cow cow = c.one(c.watched(Cow.class, 20, e -> !e.hasCustomName()), false);
			if (cow == null) {
				return false;
			}
			String name = c.any(List.of("Susan", "Deborah", "Not Susan", "Mr Peterson", "Cow (retired)"));
			away(c, cow.position(), n -> cow.setCustomName(t(name)));
			return true;
		});
		add(Kind.ANIMAL, "dyed", "a sheep has been dyed while nobody was looking. it looks pleased", c -> {
			Sheep sheep = c.one(c.watched(Sheep.class, 20, s -> !s.isSheared()), false);
			if (sheep == null) {
				return false;
			}
			away(c, sheep.position(), "entity.sheep.ambient", n -> sheep.setColor(n.any(List.of(DyeColor.LIME, DyeColor.MAGENTA, DyeColor.CYAN, DyeColor.ORANGE, DyeColor.PINK))));
			return true;
		});
		add(Kind.ANIMAL, "cat gets about", "a cat that's sitting somewhere closer every time they look away", c -> {
			BlockPos first = outdoors(c, 9);
			if (first == null) {
				return false;
			}
			Cat cat = stay(c, "cat", Vec3.atBottomCenterOf(first), (Cat e) -> {
				e.setNoAi(true);
				e.setInSittingPose(true);
				turn(e, c.p.getEyePosition());
			});
			if (cat == null) {
				return false;
			}
			int[] moves = {0};
			c.repeat(60, 12000, n -> {
				if (cat.isRemoved()) {
					return false;
				}
				if (n.level == cat.level() && offscreen(n, cat.position().add(0, 0.4, 0))) {
					Vec3 to = n.standing(180, 70, Math.max(2, 9 - moves[0]), Math.max(3, 11 - moves[0]));
					if (to != null && offscreen(n, to.add(0, 0.4, 0))) {
						cat.teleportTo(to.x, to.y, to.z);
						turn(cat, n.p.getEyePosition());
						if (++moves[0] % 3 == 0) {
							noise(n, "entity.cat.ambient", to, 0.7, 1);
						}
					}
				}
				return moves[0] < 9;
			});
			return true;
		});
		add(Kind.ANIMAL, "pig in charge", "a pig in the boat. it's got a carrot on a stick and somewhere to be", c -> {
			BlockPos at = outdoors(c, 8);
			if (at == null) {
				return false;
			}
			away(c, Vec3.atCenterOf(at), "entity.pig.ambient", n -> {
				Entity boat = stay(n, "spruce_boat", Vec3.atBottomCenterOf(at), e -> {
				});
				Entity pig = boat == null ? null : stay(n, "pig", Vec3.atBottomCenterOf(at), e -> wear(e, net.minecraft.world.entity.EquipmentSlot.MAINHAND, "carrot_on_a_stick"));
				if (pig != null) {
					pig.startRiding(boat, true, false);
				}
			});
			return true;
		});
		add(Kind.GERALD, "being followed", "a chicken is following them. it stops dead whenever they turn round", c -> {
			Vec3 at = c.standing(180, 30, 8, 12);
			Chicken hen = at == null ? null : actor(c, "chicken", at, e -> {
			});
			if (hen == null) {
				return false;
			}
			c.repeat(5, 1150, n -> {
				if (hen.isRemoved()) {
					return false;
				}
				if (n.inView(hen) || hen.distanceTo(n.p) < 4) {
					hen.getNavigation().stop();
					Fx.face(hen, n.p.getEyePosition());
				} else {
					go(hen, n.p.position(), 1.5);
				}
				return true;
			});
			return true;
		});
		add(Kind.GERALD, "a nest", "a nest made of hay with one egg and a very small sign", c -> small(c, 2, 1, 2, "entity.chicken.ambient", (n, s) -> {
			build(n, s, "h=hay_block", "h.");
			sign(n, s, 0, 0, 0, "birch", "|back in 5 mins|- G");
			drop(n, s.mid(-1, 1.1, 0), item("egg", 1), Vec3.ZERO);
		}));
	}

	private static void moments() {
		add(Kind.REACTION, "put back", "the block they just broke is back when they turn round", c -> {
			Triggers.attempt(c, On.BREAK, 3, 10, n -> {
				var dug = Triggers.dug(n.id());
				if (dug.isEmpty() || !Real.wild(dug.getLast().was())) {
					return false;
				}
				var last = dug.getLast();
				away(n, Vec3.atCenterOf(last.pos()), m -> {
					if (m.p.position().distanceTo(Vec3.atCenterOf(last.pos())) > 2) {
						Real.put(m, last.pos(), last.was());
					}
				});
				return true;
			});
			return true;
		});
		add(Kind.REACTION, "excuse me", "they finish eating. someone behind them burps", c -> {
			Triggers.arm(c, On.EAT, 1, 20, n -> n.later(14, m -> Fx.play(m.p, "entity.player.burp", m.offset(180, 2, 1.5), 0.9f, 0.7f)));
			return c.p.getFoodData().needsFood();
		});
		add(Kind.REACTION, "after you", "they open something, and something else nearby opens too", c -> {
			Triggers.attempt(c, On.OPEN, 1, 10, n -> {
				BlockPos other = n.pickNow(s -> s.is(BlockTags.WOODEN_TRAPDOORS) || s.is(Blocks.BARREL));
				if (other == null) {
					other = door(n);
				}
				if (other == null) {
					Fx.play(n.p, "block.barrel.open", n.offset(180, 4, 1), 0.8f, 1);
					n.later(60, m -> Fx.play(m.p, "block.barrel.close", m.offset(180, 4, 1), 0.8f, 1));
					return true;
				}
				BlockPos at = other;
				BlockState was = n.level.getBlockState(at);
				Fx.fakeBlock(n, at, was.cycle(net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN), 70, false);
				Fx.play(n.p, "block.barrel.open", Vec3.atCenterOf(at), 0.8f, 1);
				return true;
			});
			return true;
		});
		add(Kind.REACTION, "wrong animal", "they hit something and it makes the noise of a completely different animal", c -> {
			Triggers.arm(c, On.HIT, 3, 10, n -> noise(n, n.any(List.of("entity.cow.ambient", "entity.goat.ambient", "entity.cat.ambient", "entity.pig.ambient")), n.offset(0, 2, 1), 0.8, 1));
			return true;
		});
		add(Kind.SKY, "sun slips", "the sun slips down the sky a bit, then hops back as if it got caught", c -> {
			if (!c.sunInView(false)) {
				return false;
			}
			for (int i = 1; i <= 30; i++) {
				int down = i * 22;
				c.later(i, n -> Fx.sky(n.p, down));
			}
			c.undo(44, n -> Fx.realSky(n.p));
			return true;
		});
		add(Kind.REACTION, "tail lands too", "every time they jump, something lands just after them", c -> {
			Triggers.arm(c, On.LAND, 6, 5, n -> n.later(7, m -> Fx.play(m.p, "entity.generic.small_fall", m.offset(180, 2, 0), 0.6f, 0.9f)));
			return true;
		});
		add(Kind.REACTION, "dropped something", "they throw something away. it gets thrown back", c -> {
			Triggers.attempt(c, On.DROP, 1, 20, n -> {
				ItemEntity it = n.level.getEntitiesOfClass(ItemEntity.class, n.p.getBoundingBox().inflate(6), e -> e.getAge() < 10 && e.getOwner() == n.p).stream().findFirst().orElse(null);
				if (it == null) {
					return false;
				}
				n.later(45, m -> {
					if (!it.isRemoved()) {
						Vec3 way = m.p.position().subtract(it.position());
						it.setDeltaMovement(way.x * 0.1, 0.32, way.z * 0.1);
						it.needsSync = true;
						noise(m, "entity.arrow.shoot", it.position(), 0.6, 1.4);
					}
				});
				return true;
			});
			return !c.p.getInventory().isEmpty();
		});
		add(Kind.REACTION, "splinter", "chopping wood gives them a splinter. it really hurts, a bit", c -> {
			Triggers.arm(c, On.LOG, 1, 20, n -> hurt(n, 1, "generic"));
			return !c.seen(s -> s.is(BlockTags.LOGS)).isEmpty();
		});
		add(Kind.REACTION, "hot stove", "they touch a furnace that's on and burn their fingers", c -> {
			Triggers.attempt(c, On.FURNACE, 1, 20, n -> {
				BlockPos at = n.any(n.findAll(s -> s.getBlock() instanceof net.minecraft.world.level.block.AbstractFurnaceBlock && s.getValue(net.minecraft.world.level.block.AbstractFurnaceBlock.LIT)));
				noise(n, "entity.generic.extinguish_fire", n.p.position(), 0.5, 1.6);
				return hurt(n, 1, "on_fire") || at != null;
			});
			return !c.findAll(s -> s.getBlock() instanceof net.minecraft.world.level.block.AbstractFurnaceBlock).isEmpty();
		});
		add(Kind.SOUND, "neighbours", "muffled music through the wall, like next door are having a party. there is no next door", c -> {
			Vec3 at = c.offset(c.between(70, 290), 11, 0);
			for (int i = 0; i < 24; i++) {
				int beat = i;
				c.later(1 + i * 10, n -> {
					Fx.play(n.p, "block.note_block.basedrum", at, 0.75f, 0.6f);
					if (beat % 4 == 2) {
						Fx.play(n.p, "block.note_block.bass", at, 0.6f, beat % 8 == 2 ? 0.7f : 0.84f);
					}
				});
			}
			c.later(245, n -> noises(n, at, 0.6, "entity.villager.celebrate@1~1 entity.villager.celebrate@5~0.8 block.wooden_door.close@30~1"));
			return true;
		});
		add(Kind.SOUND, "humming", "someone close by is humming to themselves, and stops when they do", c -> {
			if (!c.moving() && !Ctx.hurry) {
				return false;
			}
			int[] notes = {6, 8, 10, 6, 10, 11, 13, 13, 11, 10, 8, 6};
			int[] next = {0};
			c.repeat(8, 600, n -> {
				if (n.moving() || Ctx.hurry) {
					Fx.play(n.p, "block.note_block.flute", n.offset(160, 4, 1.5), 0.3f, (float) Math.pow(2, (notes[next[0]++ % notes.length] - 12) / 12.0));
				}
				return true;
			});
			return true;
		});
		Library.add(3, Kind.SOUND, "phone somewhere", "a phone is ringing somewhere. it stops just before they find it", c -> {
			Vec3 at = c.offset(c.between(-70, 70), 18, 1);
			c.repeat(50, 700, n -> {
				if (n.p.position().distanceTo(at) < 6) {
					Fx.play(n.p, "block.wooden_button.click_off", at, 1, 1.4f);
					return false;
				}
				for (int i = 0; i < 6; i++) {
					n.later(1 + i * 2, m -> Fx.play(m.p, "block.note_block.bell", at, 1.3f, 1.6f));
				}
				return true;
			});
			return true;
		});
		Library.add(3, Kind.SKY, "early evening", "the sun is setting a good two hours early. then it remembers", c -> {
			if (!c.sunInView(false) && !Ctx.hurry || !c.overworld() || c.level.isDarkOutside()) {
				return false;
			}
			long to = 12800 - c.level.getDefaultClockTime() % 24000;
			for (int i = 0; i <= 40; i++) {
				long off = to * i / 40;
				c.later(1 + i * 3, n -> Fx.sky(n.p, off));
			}
			c.undo(260, n -> Fx.realSky(n.p));
			return true;
		});
		add(Kind.ITEM, "one bite gone", "a cookie in their pocket with a bite taken out. they never had a cookie", c -> {
			if (c.p.getInventory().getFreeSlot() < 0 || c.p.hasInfiniteMaterials()) {
				return false;
			}
			return c.p.getInventory().add(item("cookie", "Cookie (one bite gone)"));
		});
		add(Kind.BODY, "bit taller", "they're very slightly taller. everything looks a tiny bit wrong for five minutes", c ->
				Fx.stat(c, net.minecraft.world.entity.ai.attributes.Attributes.SCALE, 0.12, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE, 6000));
		add(Kind.FRIEND, "matching flowers", "the same flower turns up next to them and next to a friend, at the same moment", c -> {
			var friend = c.friend();
			if (friend == null) {
				return false;
			}
			BlockPos mine = outdoors(c, 3), theirs = outdoors(new Ctx(friend), 3);
			if (mine == null || theirs == null || !Blocks.BLUE_ORCHID.defaultBlockState().canSurvive(c.level, mine) || !Blocks.BLUE_ORCHID.defaultBlockState().canSurvive(friend.level(), theirs)) {
				return false;
			}
			Real.put(c, mine, Blocks.BLUE_ORCHID.defaultBlockState());
			Real.put(new Ctx(friend), theirs, Blocks.BLUE_ORCHID.defaultBlockState());
			noise(c, "block.azalea.place", Vec3.atCenterOf(mine), 1, 1);
			noise(new Ctx(friend), "block.azalea.place", Vec3.atCenterOf(theirs), 1, 1);
			return true;
		});
		add(Kind.FRIEND, "call from a friend", "a friend's footsteps come running up behind them, but the friend is miles away", c -> {
			if (c.absentFriend() == null) {
				return false;
			}
			for (int i = 0; i < 12; i++) {
				double away = 14 - i;
				c.later(1 + i * 4, n -> Fx.play(n.p, "block.grass.step", n.offset(180, away, 0), 0.5f, 1));
			}
			return true;
		});
	}

	/** Animals that would come along if asked. */
	static List<Animal> herd(Ctx c, double range) {
		return c.watched(Animal.class, range, a -> !((Mob) a).isNoAi());
	}
}
