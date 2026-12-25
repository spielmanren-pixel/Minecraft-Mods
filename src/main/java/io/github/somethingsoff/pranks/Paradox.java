package io.github.somethingsoff.pranks;

import io.github.somethingsoff.Ctx;
import io.github.somethingsoff.Fx;
import io.github.somethingsoff.Kind;
import io.github.somethingsoff.Library;
import io.github.somethingsoff.Triggers;
import io.github.somethingsoff.Triggers.On;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundBlockDestructionPacket;
import net.minecraft.network.protocol.game.ClientboundBlockEventPacket;
import net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/** One thing causing another that it has nothing to do with, every single time. */
public final class Paradox {
	private static final BlockState AIR = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
	private static final int LONG = 3600;
	private static final On[] CAUSES = {On.JUMP, On.SNEAK, On.SLOT, On.LOOK_UP, On.LOOK_DOWN, On.STOP, On.SPRINT, On.HIT};

	private Paradox() {
	}

	private static void paradox(int level, String id, String text, Predicate<Ctx> act) {
		Library.add(level, Kind.PARADOX, id, text, act::test);
	}

	/** {@code effect} picks what it'll happen to, or returns null if there's nothing suitable in sight. */
	private static void because(int level, String id, String text, Function<Ctx, Consumer<Ctx>> effect) {
		for (On cause : CAUSES) {
			paradox(level, id + " " + cause, "every time they " + cause.text + ", " + text, c -> {
				Consumer<Ctx> then = effect.apply(c);
				if (then == null) {
					return false;
				}
				var level0 = c.level;
				Triggers.arm(c, cause, 25, 3, n -> {
					if (n.level == level0) {
						then.accept(n);
					}
				});
				return true;
			});
		}
	}

	/** Takes turns between a pretend look and the real one. */
	private static Function<Ctx, Consumer<Ctx>> toggle(Predicate<BlockState> which, Function<BlockState, BlockState> to, String noise) {
		return c -> {
			BlockPos pos = c.pickNow(which);
			if (pos == null) {
				return null;
			}
			var was = c.level.getBlockState(pos).getBlock();
			List<BlockPos> spots = Memory.halves(c, pos);
			Strange.restore(c, spots, LONG);
			boolean[] on = {false};
			return n -> {
				if (n.level.getBlockState(pos).is(was)) {
					on[0] = !on[0];
					spots.forEach(spot -> Strange.set(n.p, spot, on[0] ? to.apply(n.level.getBlockState(spot)) : n.level.getBlockState(spot)));
					if (noise != null) {
						Fx.play(n.p, noise, Vec3.atCenterOf(pos), 0.7f, 1);
					}
				}
			};
		};
	}

	private static final Predicate<BlockState> SOLID = b -> b.isSolidRender() && !b.hasBlockEntity();

	private static void causes() {
		because(1, "click", "the same block nearby gives a tiny click", c -> {
			BlockPos pos = c.pick(SOLID);
			return pos == null ? null : n -> Fx.play(n.p, "block.stone_button.click_off", Vec3.atCenterOf(pos), 0.3f, 1.6f);
		});
		because(1, "crumbs", "a few crumbs fall off the same block", c -> {
			BlockPos pos = c.pickNow(SOLID);
			return pos == null ? null : n -> Fx.puff(n.p, new BlockParticleOption(ParticleTypes.BLOCK, n.level.getBlockState(pos)), Vec3.atCenterOf(pos).add(Strange.towards(n, pos).getUnitVec3().scale(0.55)), 0.15, 5);
		});
		because(1, "glance", "the same animal looks round at them", c -> {
			Mob mob = c.one(c.watched(Mob.class, 20, m -> true), true);
			return mob == null ? null : n -> {
				if (!mob.isRemoved()) {
					Fx.headTo(n.p, mob, n.p.getEyePosition());
				}
			};
		});
		because(1, "blink", "one block nearby blinks out for an instant", c -> {
			BlockPos pos = c.pickNow(SOLID);
			return pos == null ? null : n -> {
				Strange.set(n.p, pos, AIR);
				Strange.restore(n, List.of(pos), 2);
			};
		});
		because(1, "rustle", "cloth rustles right behind them", c -> n -> Fx.play(n.p, "item.armor.equip_leather", n.offset(160, 1.5, 1.4), 0.35f, 1));
		because(1, "drip", "a single drop falls in front of them, out of nowhere", c -> n -> {
			Vec3 at = n.offset(0, 1.8, 2.2);
			Fx.puff(n.p, ParticleTypes.FALLING_WATER, at, 0, 1);
			n.later(14, m -> Fx.play(m.p, "block.pointed_dripstone.drip_water", at.add(0, -2, 0), 0.5f, 1));
		});
		because(2, "plant", "the same plant is there, then not there, then there", toggle(b -> b.getBlock() instanceof net.minecraft.world.level.block.VegetationBlock, b -> AIR, null));
		because(2, "opens", "the same door, gate or trapdoor opens, or shuts", toggle(b -> b.hasProperty(BlockStateProperties.OPEN), b -> b.cycle(BlockStateProperties.OPEN), "block.wooden_door.open"));
		because(2, "step", "somebody behind them takes one step", c -> n -> {
			Vec3 at = n.offset(180, 4, 0);
			Fx.play(n.p, Strange.noise(n, On.STOP, n.p.position()), at, 0.7f, 1);
		});
		because(2, "later", "it gets a few minutes later", c -> {
			if (!Skies.SKY.test(c)) {
				return null;
			}
			long[] by = {0};
			c.undo(LONG, n -> Fx.realSky(n.p));
			return n -> Fx.sky(n.p, by[0] += 250);
		});
		because(3, "becomes", "the same block is suddenly something else, and next time it's back", c -> {
			String[] others = {"bookshelf", "glass", "oak_planks", "bricks", "white_wool", "hay_block"};
			return toggle(SOLID, b -> Fx.block(others[(int) (Math.abs(c.id().hashCode() / 7L) % others.length)]).defaultBlockState(), null).apply(c);
		});
		because(3, "light", "the same light goes out, or comes back on", toggle(b -> b.getLightEmission() > 6 && !b.hasBlockEntity() && b.getFluidState().isEmpty(), b -> b.hasProperty(BlockStateProperties.LIT) ? b.setValue(BlockStateProperties.LIT, false) : AIR, "block.fire.extinguish"));
		because(3, "lid", "the same chest opens, or closes", c -> {
			BlockPos pos = c.pickNow(b -> b.is(Fx.block("chest")) || b.is(Fx.block("ender_chest")) || b.is(Fx.block("trapped_chest")));
			if (pos == null) {
				return null;
			}
			var chest = c.level.getBlockState(pos).getBlock();
			boolean[] open = {false};
			c.undo(LONG, n -> Fx.send(n.p, new ClientboundBlockEventPacket(pos, chest, 1, 0)));
			return n -> {
				open[0] = !open[0];
				Fx.send(n.p, new ClientboundBlockEventPacket(pos, chest, 1, open[0] ? 1 : 0));
				Fx.play(n.p, "block.chest." + (open[0] ? "open" : "close"), Vec3.atCenterOf(pos), 0.6f, 1);
			};
		});
		because(3, "flinch", "the same animal flinches as if it had been hit", c -> {
			LivingEntity mob = c.one(c.watched(Mob.class, 20, m -> true), true);
			return mob == null ? null : n -> {
				if (!mob.isRemoved()) {
					Fx.send(n.p, new ClientboundHurtAnimationPacket(mob.getId(), 0));
				}
			};
		});
		because(4, "hides", "the same animal vanishes, or comes back", c -> {
			Mob mob = c.one(c.watched(Mob.class, 20, m -> true), true);
			if (mob == null) {
				return null;
			}
			boolean[] gone = {false};
			c.undo(LONG, n -> Fx.unhide(n.p, mob));
			return n -> {
				gone[0] = !gone[0];
				if (gone[0]) {
					Fx.gone(n.p, mob);
				} else {
					Fx.unhide(n.p, mob);
				}
				Fx.play(n.p, "entity.item.pickup", mob.position(), 0.6f, 0.6f);
			};
		});
		because(4, "tune", "the next note of a tune plays", c -> {
			String[] tune = c.any(Sounds.tunes());
			String[] notes = tune[2].split(" ");
			int[] at = {0};
			return n -> Fx.play(n.p, "block.note_block." + tune[1], n.p.getEyePosition(), 0.9f, Sounds.pitch(Integer.parseInt(notes[at[0]++ % notes.length].split(":")[0])));
		});
		because(4, "daynight", "day turns into night, or back", c -> {
			if (!Skies.SKY.test(c)) {
				return null;
			}
			boolean[] on = {false};
			c.undo(LONG, n -> Fx.realSky(n.p));
			return n -> Fx.sky(n.p, (on[0] = !on[0]) ? 12000 : 0);
		});
		because(4, "missing", "another block goes missing from the same place", c -> {
			BlockPos first = c.pickNow(SOLID);
			if (first == null) {
				return null;
			}
			List<BlockPos> all = new ArrayList<>(c.seen(SOLID).stream().filter(pos -> pos.distManhattan(first) < 5 && !pos.equals(c.p.blockPosition().below())).toList());
			all.sort(java.util.Comparator.comparingInt(pos -> pos.distManhattan(first)));
			Strange.restore(c, all, LONG);
			int[] at = {0};
			return n -> {
				if (at[0] < all.size()) {
					BlockPos pos = all.get(at[0]++);
					// Never the ground they're standing on, or they'd start to fall.
					if (Vec3.atCenterOf(pos).distanceTo(n.p.position()) > 3) {
						Strange.set(n.p, pos, AIR);
					}
				}
			};
		});
		because(5, "chicken", "there's one more chicken", c -> {
			int[] many = {0};
			return n -> {
				Vec3 at = n.standing(0, 50, 4, 10);
				if (at != null && many[0]++ < 15) {
					Fx.ghost(n, Fx.mob("chicken"), at, 1200, 2, true, e -> {
					});
					Fx.play(n.p, "entity.chicken.egg", at, 0.8f, 1);
				}
			};
		});
		because(5, "another", "there's one more copy of them, staring", c -> {
			int[] many = {0};
			return n -> {
				Vec3 at = n.standing(0, 60, 5, 13);
				if (at != null && many[0]++ < 12) {
					Fx.ghost(n, Fx.mob("mannequin"), at, 900, 2, true, e -> Fx.lookLike(e, n.p));
				}
			};
		});
		because(5, "scenery", "everything solid in front of them turns into pumpkins, or back", c -> {
			List<BlockPos> all = Strange.some(c, c.onScreen(c.seen(SOLID)), 250);
			if (all.size() < 15) {
				return null;
			}
			Strange.restore(c, all, LONG);
			boolean[] on = {false};
			return n -> {
				on[0] = !on[0];
				for (BlockPos pos : all) {
					if (on[0] && Vec3.atCenterOf(pos).distanceTo(n.p.getEyePosition()) > 5) {
						Strange.set(n.p, pos, Strange.facing(Fx.block("carved_pumpkin").defaultBlockState(), Strange.towards(n, pos)));
					} else {
						Strange.real(n, pos);
					}
				}
			};
		});
		because(5, "sizes", "every animal nearby is a different size", c -> c.watched(Mob.class, 24, m -> true).isEmpty() ? null : n -> {
			double[] sizes = {0.25, 0.5, 2, 3, 4};
			n.around(Mob.class, 24, m -> true).forEach(m -> Fx.fakeScale(n, m, sizes[n.rnd.nextInt(5)], 600));
		});
		because(5, "lightning", "lightning strikes right in front of them, without a scratch on anything", c -> n -> {
			Vec3 at = n.standing(0, 35, 6, 14);
			if (at != null) {
				Fx.ghost(n, Fx.mob("lightning_bolt"), at, 20, 0, false, e -> {
				});
			}
		});
	}

	// ---- paying attention

	/** When they keep their eyes on one block, out of reach, for this long. */
	private static void stare(int level, String id, String text, int hold, java.util.function.BiConsumer<Ctx, BlockPos> then, java.util.function.BiConsumer<Ctx, BlockPos> after) {
		paradox(level, "stare " + id, text, c -> {
			if (c.pick(SOLID) == null) {
				return false;
			}
			BlockPos[] at = {null};
			int[] time = {0};
			Set<BlockPos> touched = new HashSet<>();
			Strange.restore(c, touched, 2400);
			c.repeat(2, 2396, n -> {
				BlockPos now = Ctx.hurry && time[0] == 0 ? n.pick(SOLID) : Ctx.hurry ? at[0] : Strange.lookingAt(n, 28);
				if (now != null && (!SOLID.test(n.level.getBlockState(now)) || Vec3.atCenterOf(now).distanceTo(n.p.getEyePosition()) < 5)) {
					now = null;
				}
				if (now == null || !now.equals(at[0])) {
					if (at[0] != null && time[0] >= hold) {
						after.accept(n, at[0]);
					}
					at[0] = now;
					time[0] = now == null ? 0 : 1;
				} else if (time[0] < hold && (time[0] += 2) >= hold) {
					touched.add(now);
					then.accept(n, now);
				}
				return true;
			});
			return true;
		});
	}

	private static void point(int level, String block) {
		BlockState state = Fx.block(block).defaultBlockState();
		paradox(level, "point " + block, "whichever block they point at from afar is " + Strange.a(block) + ", and only while they point at it", c -> {
			if (c.pick(SOLID) == null) {
				return false;
			}
			BlockPos[] last = {null};
			c.undo(900, n -> {
				if (last[0] != null) {
					Strange.real(n, last[0]);
				}
			});
			c.repeat(1, 896, n -> {
				BlockPos now = Ctx.hurry ? last[0] == null ? n.pick(SOLID) : last[0] : Strange.lookingAt(n, 32);
				if (now != null && (!SOLID.test(n.level.getBlockState(now)) || Vec3.atCenterOf(now).distanceTo(n.p.getEyePosition()) < 5)) {
					now = null;
				}
				if (!java.util.Objects.equals(now, last[0])) {
					if (last[0] != null) {
						Strange.real(n, last[0]);
					}
					if (now != null) {
						Strange.set(n.p, now, Strange.facing(state, Strange.towards(n, now)));
					}
					last[0] = now;
				}
				return true;
			});
			return true;
		});
	}

	/** When they keep looking straight at an animal. */
	private static void eye(int level, String id, String text, int hold, java.util.function.BiConsumer<Ctx, Mob> then) {
		paradox(level, "eye " + id, text, c -> {
			if (c.watched(Mob.class, 24, m -> true).isEmpty()) {
				return false;
			}
			Mob[] at = {null};
			int[] time = {0};
			c.repeat(2, 2400, n -> {
				Mob now = Ctx.hurry ? at[0] == null ? n.any(n.watched(Mob.class, 24, m -> true)) : at[0]
						: n.any(n.watched(Mob.class, 24, m -> n.p.getLookAngle().dot(m.getBoundingBox().getCenter().subtract(n.p.getEyePosition()).normalize()) > 0.985));
				if (now == null || now != at[0]) {
					at[0] = now;
					time[0] = 0;
				} else if (time[0] < hold && (time[0] += 2) >= hold) {
					then.accept(n, now);
				}
				return true;
			});
			return true;
		});
	}

	private static void attention() {
		java.util.function.BiConsumer<Ctx, BlockPos> back = Strange::real, nothing = (n, pos) -> {
		};
		stare(1, "blink", "any far block they stare at for three seconds blinks", 60, (n, pos) -> {
			Strange.set(n.p, pos, AIR);
			Strange.restore(n, List.of(pos), 2);
		}, nothing);
		stare(1, "tap", "any far block they stare at for three seconds makes a tapping noise", 60, (n, pos) -> Fx.play(n.p, Strange.noise(n, n.level.getBlockState(pos), "hit"), Vec3.atCenterOf(pos), 1, 1), nothing);
		stare(2, "crumble", "any far block they stare at for three seconds sheds dust", 60, (n, pos) -> Fx.puff(n.p, new BlockParticleOption(ParticleTypes.BLOCK, n.level.getBlockState(pos)), Vec3.atCenterOf(pos), 0.6, 25), nothing);
		stare(3, "cracks", "cracks spread through any far block they stare at, and heal when they look away", 30, (n, pos) -> {
			for (int i = 0; i < 9; i++) {
				int much = i;
				n.later(1 + i * 5, m -> Fx.send(m.p, new ClientboundBlockDestructionPacket(-7000 - Math.floorMod(pos.hashCode(), 900), pos, much)));
			}
			n.undo(160, m -> Fx.send(m.p, new ClientboundBlockDestructionPacket(-7000 - Math.floorMod(pos.hashCode(), 900), pos, -1)));
		}, nothing);
		stare(3, "shy", "any far block they stare at for two seconds disappears until they look away", 40, (n, pos) -> Strange.set(n.p, pos, AIR), back);
		stare(4, "stays gone", "any far block they stare at for two seconds disappears for good, as far as they can tell", 40, (n, pos) -> Strange.set(n.p, pos, AIR), nothing);
		stare(4, "looks back", "any far block they stare at grows a face", 40, (n, pos) -> Strange.set(n.p, pos, Strange.facing(Fx.block("carved_pumpkin").defaultBlockState(), Strange.towards(n, pos))), back);
		stare(5, "burns through", "staring at something burns a hole right through it", 20, (n, pos) -> {
			List<BlockPos> hole = new ArrayList<>();
			for (BlockPos near : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
				if (n.p.position().distanceTo(Vec3.atCenterOf(near)) > 3.5) {
					hole.add(near.immutable());
				}
			}
			hole.forEach(spot -> Strange.set(n.p, spot, AIR));
			Fx.play(n.p, "block.fire.extinguish", Vec3.atCenterOf(pos), 1, 1);
			Strange.restore(n, hole, 1200);
		}, nothing);
		for (String s : "5:bookshelf 5:packed_ice 5:oak_planks 5:end_gateway 5:pink_wool 5:beacon 4:gold_block 4:black_concrete 4:melon 5:tnt 5:jack_o_lantern 5:cake 5:slime_block".split(" ")) {
			point(s.charAt(0) - '0', s.substring(2));
		}
		eye(1, "looks back", "any animal they look at for two seconds looks straight back", 40, (n, m) -> Fx.headTo(n.p, m, n.p.getEyePosition()));
		eye(2, "hiccup", "any animal they look at for three seconds flinches", 60, (n, m) -> Fx.send(n.p, new ClientboundHurtAnimationPacket(m.getId(), 0)));
		eye(3, "shrinks", "any animal they look at for two seconds is a bit smaller", 40, (n, m) -> Fx.fakeScale(n, m, 0.7, 900));
		eye(4, "swells", "any animal they look at for two seconds is twice the size", 40, (n, m) -> Fx.fakeScale(n, m, 2, 600));
		eye(4, "gone", "any animal they look at for two seconds isn't there any more", 40, (n, m) -> Fx.hide(n, m, 500));
		eye(5, "them", "any animal they look at for two seconds turns into them", 40, (n, m) -> {
			Fx.hide(n, m, 600);
			Strange.puppet(n, Fx.mob("mannequin"), 600, e -> Fx.lookLike(e, n.p), x -> m.isRemoved() ? null : new Strange.Pose(m.position(), m.getYHeadRot(), 0));
		});
	}

	public static void add() {
		causes();
		attention();
	}
}
