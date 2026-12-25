package io.github.somethingsoff.pranks;

import io.github.somethingsoff.Ctx;
import io.github.somethingsoff.Fx;
import io.github.somethingsoff.Kind;
import io.github.somethingsoff.Library;
import io.github.somethingsoff.Triggers;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.phys.Vec3;

import java.util.function.BiConsumer;
import java.util.function.Predicate;

/** Pranks that take ages. Each step is nothing. All of them together is a problem. */
public final class SlowBurns {
	private SlowBurns() {
	}

	/** Runs {@code step} with 1, 2, 3... every so many minutes. */
	private static void burn(int level, String id, String text, double minutes, int steps, BiConsumer<Ctx, Integer> step) {
		burn(level, id, text, minutes, steps, c -> true, step);
	}

	/** {@code ready} says whether there's anything here for it to work on. */
	private static void burn(int level, String id, String text, double minutes, int steps, Predicate<Ctx> ready, BiConsumer<Ctx, Integer> step) {
		Library.add(level, Kind.SLOWBURN, id, text, c -> {
			if (!ready.test(c)) {
				return false;
			}
			for (int i = 1; i <= steps; i++) {
				int now = i;
				c.later((int) ((i - 1) * minutes * 1200) + 1, n -> step.accept(n, now));
			}
			return true;
		});
	}

	private static void knock(Ctx c, String sound, int times, double distance, float volume) {
		for (int i = 0; i < times; i++) {
			c.later(1 + i * 9, n -> Fx.play(n.p, sound, n.offset(180, distance, 1), volume, 1.6f));
		}
	}

	public static void add() {
		burn(2, "knocks", "one knock now, two in five minutes, then three, up to ten", 5, 10, (c, i) -> knock(c, "entity.zombie.attack_wooden_door", i, 7, 0.3f));
		burn(2, "clicks", "one lever click, then two, then three, over half an hour", 4, 8, (c, i) -> knock(c, "block.lever.click", i, 5, 0.4f));
		burn(3, "bell", "a far-off bell strikes one, then two, up to twelve, over an hour", 5, 12, (c, i) -> {
			for (int k = 0; k < i; k++) {
				c.later(1 + k * 30, n -> Fx.play(n.p, "block.bell.use", n.offset(40, 11, 3), 0.9f, 0.7f));
			}
		});
		for (String who : "cow:2 villager:3 cat:2 chicken:2 ghast:3 goat:2".split(" ")) {
			String mob = who.split(":")[0];
			burn(who.charAt(who.length() - 1) - '0', mob + " closer", "the same " + mob + " noise, a little closer every four minutes for 40 minutes", 4, 10,
					(c, i) -> Fx.play(c.p, "entity." + mob + ".ambient", c.offset(180, 14 - i * 1.3, 0), 0.5f, 1));
		}
		for (String who : "cow:2 pig:2 sheep:2 villager:3 armor_stand:3 enderman:4 chicken:2 iron_golem:3 wandering_trader:3 snow_golem:3".split(" ")) {
			String mob = who.split(":")[0];
			burn(who.charAt(who.length() - 1) - '0', mob + " nearer", "a motionless " + mob.replace('_', ' ') + " that's closer each time they see it, over 24 minutes", 3, 8, n -> n.standing(0, 70, 20, 30) != null, (c, i) -> {
				Vec3 at = c.standing(0, 70, 30 - i * 3, 33 - i * 3);
				if (at != null) {
					Fx.ghost(c, Fx.mob(mob), at, 700, 5, true, e -> {
					});
				}
			});
		}
		for (String plant : "poppy:2 red_mushroom:3 candle:3 dandelion:2 short_grass:1 sniffer_egg:4 oak_sapling:2 white_carpet:3".split(" ")) {
			var block = Fx.block(plant.split(":")[0]);
			String name = block.getName().getString().toLowerCase(java.util.Locale.ROOT);
			burn(plant.charAt(plant.length() - 1) - '0', "gathering " + plant.split(":")[0], "one " + name + " nearby, then two, then three, over 20 minutes", 2, 10, n -> n.standing(0, 180, 4, 10) != null, (c, i) -> {
				for (int k = 0; k < i; k++) {
					Vec3 at = c.standing(0, 180, 4, 10);
					if (at != null && c.level.getBlockState(BlockPos.containing(at)).isAir()) {
						Fx.fakeBlock(c, BlockPos.containing(at), block.defaultBlockState(), 2300, true);
					}
				}
			});
		}
		for (int way : new int[]{1, -1}) {
			burn(way > 0 ? 2 : 3, way > 0 ? "growing" : "shrinking", "they get 1% " + (way > 0 ? "taller" : "shorter") + " every three minutes, up to 15%", 3, 15,
					(c, i) -> Fx.stat(c, Bodies.attribute("scale"), way * i / 100.0, Operation.ADD_MULTIPLIED_TOTAL, 3700));
			burn(2, way > 0 ? "quicker" : "slower", "they walk 1% " + (way > 0 ? "faster" : "slower") + " every three minutes, up to 10%", 3, 10,
					(c, i) -> Fx.stat(c, Bodies.attribute("movement_speed"), way * i / 100.0, Operation.ADD_MULTIPLIED_TOTAL, 3700));
			burn(3, way > 0 ? "friend grows" : "friend shrinks", "a friend looks 3% " + (way > 0 ? "bigger" : "smaller") + " every three minutes, only to them", 3, 12, n -> n.friends().stream().anyMatch(f -> f.level() == n.level && f.distanceTo(n.p) < 64), (c, i) -> {
				var friend = c.p.level().players().stream().filter(o -> o != c.p).min(java.util.Comparator.comparing(o -> o.getScoreboardName()));
				friend.ifPresent(f -> Fx.fakeScale(c, f, 1 + way * i * 0.03, 3700));
			});
			burn(2, way > 0 ? "sun fast" : "sun slow", "the sun gets a few minutes " + (way > 0 ? "ahead" : "behind") + " every two minutes", 2, 12, Skies.SKY, (c, i) -> {
				Fx.sky(c.p, way * i * 80L);
				c.undo(2300, n -> Fx.realSky(n.p));
			});
		}
		burn(3, "moon gravity", "gravity fades by 3% every two minutes, then comes back", 2, 12, (c, i) -> Fx.stat(c, Bodies.attribute("gravity"), -0.03 * i, Operation.ADD_MULTIPLIED_TOTAL, 2500));
		burn(2, "reach fades", "their reach shrinks a tiny bit every two minutes, then comes back", 2, 10, (c, i) -> Fx.stat(c, Bodies.attribute("block_interaction_range"), -0.12 * i, Operation.ADD_VALUE, 2500));
		Library.add(2, Kind.SLOWBURN, "name fades", "one hotbar item loses a letter of its name every two minutes", c -> {
			int slot = Items.held(c, s -> !s.has(DataComponents.CUSTOM_NAME) && s.getHoverName().getString().length() > 5);
			if (slot < 0 || c.p.hasInfiniteMaterials()) {
				return false;
			}
			for (int i = 1; i <= 10; i++) {
				int gone = i;
				c.later((i - 1) * 2400 + 1, n -> Fx.fakeItem(n, slot, 2300, s -> {
					String name = s.getHoverName().getString();
					return s.isEmpty() || s.has(DataComponents.CUSTOM_NAME) ? null : Fx.named(s, name.substring(0, Math.max(1, name.length() - gone)));
				}));
			}
			return true;
		});
		burn(3, "tune builds", "a far-off tune that gets one note longer every three minutes", 3, 12, (c, i) -> {
			String[] all = "6:6 6:6 13:6 13:6 15:6 15:6 13:12 11:6 11:6 10:6 10:6 8:6".split(" ");
			Sounds.tune(c, "harp", String.join(" ", java.util.Arrays.copyOf(all, i)), c.offset(120, 10, 2), 0.7f);
		});
		burn(3, "flat tune", "the same three notes every four minutes, each time a little lower", 4, 12, (c, i) -> {
			int down = i;
			for (int k = 0; k < 3; k++) {
				float pitch = (float) Math.pow(2, (new int[]{10, 8, 6}[k] - down) / 12.0);
				c.later(1 + k * 8, n -> Fx.play(n.p, "block.note_block.harp", n.offset(90, 9, 1), 0.6f, Math.max(0.5f, pitch)));
			}
		});
		burn(4, "countdown", "a tiny number above the hotbar: 10, then 9 three minutes later, and so on. Nothing happens at 0", 3, 11,
				(c, i) -> Fx.hint(c.p, net.minecraft.network.chat.Component.literal("" + (11 - i))));
		burn(4, "watched", "\"Being Watched (1/5)\", then 2/5, over 40 minutes", 10, 5, (c, i) -> Fx.toast(c, Fx.item("spyglass"), "Being Watched (" + i + "/5)", AdvancementType.TASK));
		burn(3, "steps closer", "one footstep behind them every minute, always a bit nearer", 1, 20, (c, i) -> Fx.play(c.p, "block.wood.step", c.offset(180, 13 - i * 0.55, 0), 0.4f, 1));
		burn(3, "mobs grow", "mobs nearby look 4% bigger every two minutes", 2, 15, n -> !n.watched(Mob.class, 24, e -> true).isEmpty(), (c, i) -> c.around(LivingEntity.class, 24, e -> e instanceof Mob).forEach(e -> Fx.fakeScale(c, e, 1 + i * 0.04, 2500)));
		burn(3, "fov zoom", "(only shows in third person) the camera creeps further back every two minutes", 2, 15, (c, i) -> Fx.stat(c, Bodies.attribute("camera_distance"), i * 0.25, Operation.ADD_VALUE, 2500));
		burn(3, "answer", "every ten minutes, the next thing they open answers with a villager \"hmm\"", 10, 6,
				(c, i) -> Triggers.arm(c, Triggers.On.OPEN, 1, 10, n -> Fx.play(n.p, "entity.villager.ambient", n.offset(180, 2, 1), 0.4f, 1)));
		burn(4, "anniversary", "every five minutes exactly, a chicken", 5, 12, (c, i) -> Fx.play(c.p, "entity.chicken.ambient", c.offset(180, 2, 1), 0.7f, 1));
		burn(2, "drips", "a drip that gets faster over 20 minutes", 2, 10, (c, i) -> {
			for (int k = 0; k < i * 2; k++) {
				c.later(1 + k * (60 / i), n -> Fx.play(n.p, "block.pointed_dripstone.drip_water", n.offset(60, 5, 3), 0.7f, 1));
			}
		});
		Library.add(3, Kind.SLOWBURN, "wrong hour", "nothing for an hour, then one very loud chicken", c -> {
			c.later(72000, n -> Fx.play(n.p, "entity.chicken.hurt", n.offset(180, 1, 1), 1, 0.6f));
			return true;
		});
		Library.add(3, Kind.SLOWBURN, "remember", "remembers where they're standing and shows them there an hour later", c -> {
			Vec3 at = c.p.position();
			var world = c.level;
			c.later(72000, n -> {
				if (n.level == world && n.p.position().distanceTo(at) < 60) {
					Fx.ghost(n, Fx.mob("mannequin"), at, 1200, 8, true, e -> Fx.lookLike(e, n.p));
				}
			});
			return true;
		});
	}
}
