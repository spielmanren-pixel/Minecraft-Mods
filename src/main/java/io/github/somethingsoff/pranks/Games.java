package io.github.somethingsoff.pranks;

import io.github.somethingsoff.Ctx;
import io.github.somethingsoff.Fx;
import io.github.somethingsoff.Kind;
import io.github.somethingsoff.Library;
import io.github.somethingsoff.Triggers;
import io.github.somethingsoff.Triggers.On;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.function.BiConsumer;
import java.util.function.Predicate;

/** Games they're playing without having been told. */
public final class Games {
	private static final int[] SCALE = {6, 8, 10, 11, 13, 15, 17, 18};

	private Games() {
	}

	private static void game(int level, String id, String text, Predicate<Ctx> act) {
		Library.add(level, Kind.GAME, id, text, act::test);
	}

	/** Calls {@code step} with 0, 1, 2... each time they've walked another pace. */
	private static void paces(Ctx c, int ticks, BiConsumer<Ctx, Integer> step) {
		double[] walked = {0};
		int[] count = {0};
		Vec3[] last = {c.p.position()};
		c.repeat(2, ticks, n -> {
			double moved = n.p.position().subtract(last[0]).horizontalDistance();
			last[0] = n.p.position();
			if (n.p.onGround() && moved < 3) {
				walked[0] += moved;
			}
			if (walked[0] > 1.7) {
				walked[0] = 0;
				step.accept(n, count[0]++);
			}
			return true;
		});
	}

	/** Calls {@code step} with 0, 1, 2... each time they do {@code on}. */
	private static void each(Ctx c, On on, int times, BiConsumer<Ctx, Integer> step) {
		int[] count = {0};
		Triggers.arm(c, on, times, 15, n -> step.accept(n, count[0]++));
	}

	private static void note(Ctx c, String instrument, int note, float volume) {
		Fx.play(c.p, "block.note_block." + instrument, c.p.position(), volume, Sounds.pitch(note));
	}

	public static void add() {
		for (String[] tune : Sounds.tunes()) {
			String[] notes = tune[2].split(" ");
			game(4, "walk " + tune[0], "each step they take plays the next note of " + tune[0] + ", for two minutes", c -> {
				paces(c, 2400, (n, i) -> note(n, tune[1], Integer.parseInt(notes[i % notes.length].split(":")[0]), 0.35f));
				return true;
			});
		}
		for (String s : "Twinkle_Twinkle Ode_to_Joy Jingle_Bells Frere_Jacques".split(" ")) {
			String[] tune = Sounds.tunes().stream().filter(t -> t[0].equals(s.replace('_', ' '))).findFirst().orElseThrow();
			String[] notes = tune[2].split(" ");
			game(3, "mine " + tune[0], "each block they break plays the next note of " + tune[0] + ", once through", c -> {
				each(c, On.BREAK, notes.length, (n, i) -> note(n, "harp", Integer.parseInt(notes[i % notes.length].split(":")[0]), 0.3f));
				return true;
			});
		}
		game(3, "jump scale", "each jump is one note higher. The eighth is wrong", c -> {
			each(c, On.JUMP, 8, (n, i) -> note(n, "xylophone", i == 7 ? 1 : SCALE[i], 0.4f));
			return true;
		});
		game(4, "hotbar piano", "their hotbar is a piano for two minutes", c -> {
			each(c, On.SLOT, 200, (n, i) -> note(n, "harp", new int[]{6, 8, 10, 11, 13, 15, 17, 18, 20}[n.p.getInventory().getSelectedSlot() % 9], 0.4f));
			return true;
		});
		game(2, "tenth step", "every tenth step clicks", c -> {
			paces(c, 3600, (n, i) -> {
				if (i % 10 == 9) {
					Fx.play(n.p, "block.stone_button.click_on", n.p.position(), 0.35f, 1.2f);
				}
			});
			return true;
		});
		game(3, "loose floorboard", "the same patch of floor creaks every time they cross it", c -> {
			Vec3 spot = c.p.position();
			boolean[] on = {true};
			c.repeat(4, 6000, n -> {
				boolean here = n.p.position().distanceTo(spot) < 1.3;
				if (here && !on[0]) {
					Fx.play(n.p, "block.wooden_door.open", spot, 0.5f, 0.5f);
				}
				on[0] = here;
				return true;
			});
			return true;
		});
		game(3, "copycat", "something repeats however many times they sneak, a second later", c -> {
			int[] sneaks = {0};
			Triggers.arm(c, On.SNEAK, 30, 5, n -> {
				int now = ++sneaks[0];
				n.later(26, m -> {
					if (sneaks[0] == now) {
						for (int i = 0; i < now; i++) {
							m.later(1 + i * 6, x -> Fx.play(x.p, "entity.zombie.attack_wooden_door", x.offset(180, 5, 1), 0.4f, 1.7f));
						}
						sneaks[0] = 0;
					}
				});
			});
			return true;
		});
		game(4, "hot and cold", "a ping gets faster as they near a certain spot. At the spot is an egg", c -> {
			Vec3 spot = c.standing(0, 180, 14, 22);
			if (spot == null) {
				return false;
			}
			int[] wait = {0};
			c.repeat(2, 2400, n -> {
				double away = n.p.position().distanceTo(spot);
				if (away < 2) {
					Fx.play(n.p, "entity.player.levelup", spot, 0.6f, 1.4f);
					Fx.ghost(n, Fx.mob("item"), spot.add(0, 0.3, 0), 100, 0, false, e -> ((net.minecraft.world.entity.item.ItemEntity) e).setItem(new net.minecraft.world.item.ItemStack(Fx.item("egg"))));
					return false;
				}
				if (--wait[0] <= 0 && away < 40) {
					wait[0] = (int) Math.max(3, away * 2);
					Fx.play(n.p, "block.note_block.pling", n.p.position().add(spot.subtract(n.p.position()).normalize().scale(3)), 0.4f, 1.4f);
				}
				return true;
			});
			return true;
		});
		game(4, "breadcrumbs", "bread on the ground leads somewhere. Each piece vanishes as they reach the next. At the end: a chicken", c -> {
			Vec3 from = c.standing(0, 40, 5, 7);
			var path = from == null ? null : c.path(from, from.add(from.subtract(c.p.position()).normalize().scale(24)), 1);
			if (path == null || path.size() < 10) {
				return false;
			}
			for (int i = 0; i < path.size() - 3; i += 3) {
				Fx.ghost(c, Fx.mob("item"), path.get(i), 2400, 2, false, e -> ((net.minecraft.world.entity.item.ItemEntity) e).setItem(new net.minecraft.world.item.ItemStack(Fx.item("bread"))));
			}
			Fx.ghost(c, Fx.mob("chicken"), path.getLast(), 2400, 1.5, true, e -> {
			});
			return true;
		});
		game(4, "sky count", "one more cow is floating overhead every time they look up", c -> {
			if (!c.openSky()) {
				return false;
			}
			int[] seen = {0};
			Triggers.attempt(c, On.LOOK_UP, 12, 15, n -> {
				if (!n.level.canSeeSky(net.minecraft.core.BlockPos.containing(n.p.getEyePosition()))) {
					return false;
				}
				int i = seen[0]++;
				for (int k = 0; k <= i; k++) {
					Fx.ghost(n, Fx.mob("cow"), n.p.position().add(n.between(-9, 9), n.between(16, 24), n.between(-9, 9)), 160, 0, false, e -> e.setNoGravity(true));
				}
				return true;
			});
			return true;
		});
		game(4, "wrong way", "a villager says no whenever they walk north, for two minutes", c -> {
			paces(c, 2400, (n, i) -> {
				if (i % 4 == 0 && Math.abs(net.minecraft.util.Mth.wrapDegrees(n.p.getYRot() - 180)) < 45) {
					Fx.play(n.p, "entity.villager.no", n.offset(180, 2, 1), 0.5f, 1);
				}
			});
			return true;
		});
		game(4, "red light", "a bell rings. If they move in the next three seconds, a chicken tells on them", c -> {
			Fx.play(c.p, "block.bell.use", c.offset(0, 6, 2), 1, 1);
			Vec3[] at = new Vec3[1];
			c.later(14, n -> at[0] = n.p.position());
			c.later(70, n -> {
				boolean moved = at[0] != null && at[0].distanceTo(n.p.position()) > 0.6;
				Fx.play(n.p, moved ? "entity.chicken.hurt" : "entity.villager.yes", n.offset(180, 2, 1), 0.9f, 1);
			});
			return true;
		});
		game(3, "chest roulette", "one of the next five things they open gives a tiny cheer", c -> {
			int lucky = c.rnd.nextInt(5);
			each(c, On.OPEN, 5, (n, i) -> {
				if (i == lucky) {
					Fx.play(n.p, "entity.villager.celebrate", n.offset(180, 3, 1), 0.5f, 1.4f);
				}
			});
			return true;
		});
		game(3, "combo", "every hit in a row is a note higher, like a video game", c -> {
			long[] last = {0};
			int[] row = {0};
			Triggers.arm(c, On.HIT, 60, 10, n -> {
				long now = n.level.getGameTime();
				row[0] = now - last[0] < 40 ? Math.min(12, row[0] + 1) : 0;
				last[0] = now;
				note(n, "bit", 6 + row[0], 0.35f);
			});
			return true;
		});
		game(5, "score", "a score appears above the hotbar and goes up when they jump and down when they hit things", c -> {
			int[] score = {0};
			Triggers.arm(c, On.JUMP, 200, 3, n -> Fx.hint(n.p, Component.literal("Score: " + (score[0] += 10))));
			Triggers.arm(c, On.HIT, 200, 3, n -> Fx.hint(n.p, Component.literal("Score: " + (score[0] -= 50) + " (penalty)")));
			Fx.hint(c.p, Component.literal("Score: 0"));
			return true;
		});
		game(5, "quest", "a quest: look up, sneak, then jump. The reward is a certificate from Gerald", c -> {
			Fx.hint(c.p, Component.literal("Quest: look straight up"));
			Triggers.arm(c, On.LOOK_UP, 1, 10, a -> {
				Fx.play(a.p, "entity.experience_orb.pickup", a.p.position(), 0.6f, 1);
				Fx.hint(a.p, Component.literal("Good. Now sneak"));
				Triggers.arm(a, On.SNEAK, 1, 10, b -> {
					Fx.play(b.p, "entity.experience_orb.pickup", b.p.position(), 0.6f, 1.2f);
					Fx.hint(b.p, Component.literal("Now jump. Like you mean it"));
					Triggers.arm(b, On.JUMP, 1, 10, d -> {
						Fx.play(d.p, "ui.toast.challenge_complete", d.p.position(), 0.7f, 1);
						Fx.title(d.p, Component.literal("Certified"), Component.literal("Signed, Gerald"), 60);
					});
				});
			});
			return true;
		});
		game(5, "lava floor", "the floor around them turns to lava one block at a time. It's just orange wool", c -> {
			BlockPos at = c.p.blockPosition().below();
			java.util.List<BlockPos> spots = new java.util.ArrayList<>();
			for (BlockPos pos : BlockPos.betweenClosed(at.offset(-6, 0, -6), at.offset(6, 0, 6))) {
				if (c.level.getBlockState(pos).isSolidRender() && pos.distSqr(at) > 3) {
					spots.add(pos.immutable());
				}
			}
			java.util.Collections.shuffle(spots);
			for (int i = 0; i < spots.size(); i++) {
				BlockPos pos = spots.get(i);
				c.later(1 + i, n -> Fx.fakeBlock(n, pos, Fx.block("orange_wool").defaultBlockState(), 300, false));
			}
			return spots.size() > 20;
		});
	}
}
