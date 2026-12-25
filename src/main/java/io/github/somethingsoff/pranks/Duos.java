package io.github.somethingsoff.pranks;

import io.github.somethingsoff.Ctx;
import io.github.somethingsoff.Director;
import io.github.somethingsoff.Fx;
import io.github.somethingsoff.Kind;
import io.github.somethingsoff.Library;
import io.github.somethingsoff.Triggers;
import io.github.somethingsoff.Triggers.On;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;
import java.util.function.BiPredicate;

/** Two people, two halves. Neither half makes sense until they compare notes, and then it's worse. */
public final class Duos {
	private Duos() {
	}

	/** {@code within} of 0 means anywhere. Both people have to be up for being pranked. */
	private static void duo(int level, String id, String text, double within, BiPredicate<Ctx, Ctx> act) {
		Library.add(level, Kind.DUO, id, text, c -> {
			// How they look to each other only matters if they can see each other.
			boolean looks = id.startsWith("both") || id.equals("held swap");
			ServerPlayer friend = c.any(c.friends().stream().filter(Director::allowed)
					.filter(f -> within <= 0 || f.level() == c.level && f.distanceTo(c.p) < within && (!looks || c.sees(f))).toList());
			return friend != null && act.test(c, new Ctx(friend));
		});
	}

	/** When one of them does something, the other one hears about it. */
	private static final String LINKS = """
			2|JUMP|entity.frog.long_jump|0.35
			3|JUMP|entity.goat.long_jump|0.5
			2|SNEAK|block.wooden_door.open|0.3
			3|SNEAK|entity.armor_stand.hit|0.5
			3|EAT|entity.player.burp|0.7
			2|EAT|entity.pig.ambient|0.4
			3|LAND|block.anvil.land|0.25
			4|LAND|entity.generic.explode|0.25
			3|SLOT|block.note_block.xylophone|0.4
			2|SLOT|block.lever.click|0.4
			3|OPEN|entity.villager.no|0.6
			4|OPEN|entity.sheep.ambient|0.7
			3|HIT|block.bell.use|0.5
			4|HIT|entity.villager.hurt|0.6
			3|STOP|entity.horse.breathe|0.5
			4|SPRINT|entity.horse.gallop|0.7
			4|BREAK|entity.cat.ambient|0.5
			3|DROP|entity.item.break|0.6
			""";

	private static String nice(String sound) {
		return sound.substring(sound.indexOf('.') + 1).replaceAll("[._]", " ");
	}

	private static void toast(Ctx c, String icon, String words) {
		Fx.toast(c, Fx.item(icon), words, AdvancementType.TASK);
	}

	/** Runs for both people, each seeing the other. */
	private static boolean both(Ctx a, Ctx b, BiPredicate<Ctx, Ctx> each) {
		boolean first = each.test(a, b);
		return each.test(b, a) || first;
	}

	private static boolean twin(Ctx sees, ServerPlayer who, double angle, int near, int far, int ticks, double gone) {
		Vec3 at = sees.standing(angle, 45, near, far);
		return at != null && Fx.ghost(sees, Fx.mob("mannequin"), at, ticks, gone, true, e -> Fx.lookLike(e, who)) != null;
	}

	public static void add() {
		for (String line : LINKS.strip().split("\n")) {
			String[] a = line.split("\\|");
			On on = On.valueOf(a[1]);
			duo(Integer.parseInt(a[0]), "linked " + a[1] + " " + a[2], "for 5 minutes, now and then when a friend happens to " + on.text + ", only they hear, if they're close enough: " + nice(a[2]), 40, (c, f) -> {
				UUID hears = c.id();
				Triggers.arm(f, on, 40, 5, n -> {
					ServerPlayer p = n.server.getPlayerList().getPlayer(hears);
					if (p != null && p.level() == n.level && p.distanceTo(n.p) < 14 && Director.allowed(p) && n.rnd.nextInt(4) == 0) {
						Fx.play(p, a[2], n.p.position().add(0, 1, 0), Float.parseFloat(a[3]), 1);
					}
				});
				return true;
			});
		}
		for (String s : "4:gold_block:dirt 4:diamond_block:coal_block 3:poppy:dandelion 3:red_wool:green_wool 4:cake:melon 4:chest:barrel 3:oak_log:birch_log".split(" ")) {
			String[] a = s.split(":");
			String one = a[1].replace('_', ' '), two = a[2].replace('_', ' ');
			duo(Integer.parseInt(a[0]), "disagree " + a[1], "in the same spot, one of them sees " + one + " and the other sees " + two, 18, (c, f) -> {
				Vec3 at = c.standing(0, 60, 5, 9);
				if (at == null || !f.clear(at.add(0, 0.5, 0)) || !c.level.getBlockState(BlockPos.containing(at)).isAir()) {
					return false;
				}
				BlockPos pos = BlockPos.containing(at);
				Fx.fakeBlock(c, pos, Fx.block(a[1]).defaultBlockState(), 900, true);
				Fx.fakeBlock(f, pos, Fx.block(a[2]).defaultBlockState(), 900, true);
				return true;
			});
		}
		for (String s : "3:cow:pig 3:sheep:goat 4:villager:zombie_villager 4:chicken:parrot 4:creeper:cat 3:wolf:fox".split(" ")) {
			String[] a = s.split(":");
			String one = a[1].replace('_', ' '), two = a[2].replace('_', ' ');
			duo(Integer.parseInt(a[0]), "which animal " + a[1], "one of them sees a " + one + ", the other sees a " + two + ", in the same place. Neither is there", 20, (c, f) -> {
				Vec3 at = c.standing(0, 50, 9, 14);
				if (at == null || !f.clear(at.add(0, 0.5, 0))) {
					return false;
				}
				Fx.ghost(c, Fx.mob(a[1]), at, 900, 4, true, e -> {
				});
				Fx.ghost(f, Fx.mob(a[2]), at, 900, 4, true, e -> {
				});
				return true;
			});
		}
		for (String s : "Twinkle_Twinkle Ode_to_Joy Jingle_Bells Row_Your_Boat Yankee_Doodle".split(" ")) {
			String[] tune = Sounds.tunes().stream().filter(t -> t[0].equals(s.replace('_', ' '))).findFirst().orElseThrow();
			duo(3, "half " + tune[0], "one of them hears the first half of " + tune[0] + ". The other hears the second half", 0, (c, f) -> {
				String[] notes = tune[2].split(" ");
				int half = notes.length / 2, wait = 0;
				for (int i = 0; i < half; i++) {
					wait += Integer.parseInt(notes[i].split(":")[1]);
				}
				Sounds.tune(c, tune[1], String.join(" ", java.util.Arrays.copyOfRange(notes, 0, half)), c.offset(100, 9, 2), 0.8f);
				f.later(wait + 1, n -> Sounds.tune(n, tune[1], String.join(" ", java.util.Arrays.copyOfRange(notes, half, notes.length)), n.offset(100, 9, 2), 0.8f));
				return true;
			});
		}
		duo(2, "one gets rain", "it rains on one of them and not on the other, side by side", 30, (c, f) -> {
			boolean wet = c.level.isRaining();
			if (!c.rainShows()) {
				return false;
			}
			Fx.rain(c.p, wet ? 0 : 1, 0);
			c.undo(600, n -> Fx.realRain(n.p));
			return true;
		});
		duo(4, "day and night", "it's midnight for one of them and noon for the other, for fifteen seconds", 40, (c, f) -> {
			if (!Skies.SKY.test(c) || !Skies.SKY.test(f)) {
				return false;
			}
			long now = c.server.overworld().getDefaultClockTime() % 24000;
			Fx.sky(c.p, 18000 - now + 24000);
			Fx.sky(f.p, 6000 - now + 24000);
			c.undo(300, n -> Fx.realSky(n.p));
			f.undo(300, n -> Fx.realSky(n.p));
			return true;
		});
		duo(3, "both small", "each of them looks slightly small to the other", 40, (c, f) -> both(c, f, (a, b) -> {
			Fx.fakeScale(a, b.p, 0.85, 1200);
			return true;
		}));
		duo(4, "both tall", "each of them looks a third taller to the other", 40, (c, f) -> both(c, f, (a, b) -> {
			Fx.fakeScale(a, b.p, 1.33, 900);
			return true;
		}));
		duo(5, "both giant", "each of them looks three times their size to the other", 40, (c, f) -> both(c, f, (a, b) -> {
			Fx.fakeScale(a, b.p, 3, 600);
			return true;
		}));
		duo(5, "both tiny", "each of them looks knee high to the other", 40, (c, f) -> both(c, f, (a, b) -> {
			Fx.fakeScale(a, b.p, 0.25, 600);
			return true;
		}));
		duo(4, "watching each other", "each of them sees the other standing far off, staring", 0, (c, f) -> !c.sees(f.p) && both(c, f, (a, b) -> twin(a, b.p, 0, 20, 28, 300, 14)));
		duo(4, "right behind", "each of them has the other standing right behind them, until they turn round", 0, (c, f) -> !c.sees(f.p) && both(c, f, (a, b) -> Fx.lurk(a, Fx.mob("mannequin"), 6, e -> Fx.lookLike(e, b.p))));
		duo(3, "swapped steps", "each of them hears footsteps where the other one is", 13, (c, f) -> both(c, f, (a, b) -> {
			for (int i = 0; i < 8; i++) {
				a.later(1 + i * 7, n -> Fx.play(n.p, "block.wood.step", b.p.position(), 0.7f, 1));
			}
			return true;
		}));
		duo(3, "passing it on", "a chicken noise next to one of them, then next to the other, back and forth", 40, (c, f) -> {
			for (int i = 0; i < 6; i++) {
				Ctx who = i % 2 == 0 ? c : f;
				who.later(1 + i * 40, n -> Fx.play(n.p, "entity.chicken.ambient", n.offset(180, 2, 0), 0.6f, 1));
			}
			return true;
		});
		duo(3, "knock and answer", "one of them hears a knock. The other hears the door being answered", 40, (c, f) -> {
			for (int i = 0; i < 3; i++) {
				c.later(1 + i * 8, n -> Fx.play(n.p, "entity.zombie.attack_wooden_door", n.offset(180, 5, 1), 0.5f, 1.5f));
			}
			f.later(40, n -> Sounds.story(n, "block.wood.step@0~1 block.wood.step@7~1 block.wooden_door.open@16~1 entity.villager.ambient@26~1 block.wooden_door.close@44~1", 0.7f, n.offset(180, 5, 0)));
			return true;
		});
		duo(3, "held swap", "to each of them, the other seems to be holding what they're holding themselves", 24, (c, f) -> !c.p.getMainHandItem().isEmpty() && !f.p.getMainHandItem().isEmpty()
				&& both(c, f, (a, b) -> {
			Fx.fakeWear(a, b.p, net.minecraft.world.entity.EquipmentSlot.MAINHAND, a.p.getMainHandItem().copy(), 300);
			return true;
		}));
		duo(4, "names swapped", "their names are swapped in the Tab list, but only for the two of them", 0, (c, f) -> both(c, f, (a, b) -> {
			Words.tab(a, b.p, 20, Component.literal(a.p.getScoreboardName()), 1200);
			Words.tab(a, a.p, 20, Component.literal(b.p.getScoreboardName()), 1200);
			return true;
		}));
		duo(4, "numbered", "one is told \"1 of 2\". The other is told \"3 of 2\"", 0, (c, f) -> {
			Fx.hint(c.p, Component.literal("1 of 2"));
			Fx.hint(f.p, Component.literal("3 of 2"));
			return true;
		});
		duo(4, "who said that", "each of them seems to say \"what?\" to the other", 0, (c, f) -> both(c, f, (a, b) -> {
			Blame.say(a.p, b.p, "what?");
			return true;
		}));
		duo(5, "the other one", "both get an advancement for being the normal one", 0, (c, f) -> both(c, f, (a, b) -> {
			toast(a, "player_head", "It's " + b.p.getScoreboardName() + ", Isn't It");
			return true;
		}));
		duo(5, "traitor", "both are secretly told they're the traitor", 0, (c, f) -> both(c, f, (a, b) -> {
			Fx.title(a.p, Component.literal("You are the traitor"), Component.literal("Don't tell " + b.p.getScoreboardName()), 60);
			return true;
		}));
		duo(4, "handshake", "the next time these two stand close together, both hear a tiny round of applause", 0, (c, f) -> {
			UUID other = f.id();
			Triggers.arm(c, On.CLOSE_FRIEND, 1, 30, n -> {
				for (UUID who : new UUID[]{n.id(), other}) {
					ServerPlayer p = n.server.getPlayerList().getPlayer(who);
					if (p != null && Director.allowed(p)) {
						Sounds.story(new Ctx(p), "entity.slime.squish_small@0~1 entity.slime.squish_small@3~1.1 entity.slime.squish_small@5~0.9 entity.slime.squish_small@8~1 entity.slime.squish_small@10~1.2", 0.7f, p.position().add(0, 3, 0));
					}
				}
			});
			return true;
		});
		duo(5, "pointing", "a crowd of villagers surrounds each of them, looking at the other", 40, (c, f) -> both(c, f, (a, b) -> {
			boolean any = false;
			for (int i = 0; i < 10; i++) {
				Vec3 at = a.standing(i * 36, 8, 4, 7);
				any |= at != null && Fx.ghost(a, Fx.mob("villager"), at, 300, 1.5, false, e -> Fx.face(e, b.p.getEyePosition())) != null;
			}
			return any;
		}));
	}
}
