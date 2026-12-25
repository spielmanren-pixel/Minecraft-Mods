package io.github.somethingsoff.pranks;

import io.github.somethingsoff.Ctx;
import io.github.somethingsoff.Director;
import io.github.somethingsoff.Fx;
import io.github.somethingsoff.Kind;
import io.github.somethingsoff.Library;
import io.github.somethingsoff.Safe;
import io.github.somethingsoff.Settings;
import io.github.somethingsoff.TempMobs;
import io.github.somethingsoff.Triggers;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Level 5, where there's no hiding it. Plus Gerald, who is in every level. */
public final class Chaos {
	private Chaos() {
	}

	private static void chaos(String id, String text, Predicate<Ctx> act) {
		Library.add(5, Kind.CHAOS, id, text, act::test);
	}

	/** A real mob everyone can see. It has no plans of its own, floats down gently, and is gone in a minute. */
	private static Mob summon(Ctx c, String type, Vec3 at, double size, String name, Consumer<Mob> also) {
		return TempMobs.<Mob>spawn(c.level, Fx.mob(type), at, m -> {
			m.removeFreeWill();
			m.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 1400, 0, false, false));
			var scale = m.getAttribute(Attributes.SCALE);
			if (scale != null && size != 1) {
				scale.setBaseValue(size);
			}
			if (name != null) {
				m.setCustomName(Component.literal(name));
				m.setCustomNameVisible(true);
			}
			also.accept(m);
		});
	}

	/** Places to stand all the way round them, as many as there are. */
	private static List<Vec3> ring(Ctx c, int many, double spread, int near, int far) {
		List<Vec3> out = new ArrayList<>();
		for (int i = 0; i < many; i++) {
			Vec3 at = c.standing(i * 360.0 / many, spread, near, far);
			if (at != null) {
				out.add(at);
			}
		}
		return out;
	}

	private static void stareAt(Ctx c, List<Mob> all, int ticks) {
		c.repeat(1, ticks, n -> {
			all.forEach(m -> m.getLookControl().setLookAt(n.p, 60, 60));
			return true;
		});
	}

	private static boolean moving(Ctx c, Consumer<Ctx> run) {
		c.when(10, Ctx::moving, run);
		return true;
	}

	/** Whose fault it all is. */
	private static String culprit(Ctx c) {
		String name = Settings.get().blameName;
		if (name.isBlank()) {
			var host = c.server.getPlayerList().getPlayers().stream().filter(p -> c.server.isSingleplayerOwner(p.nameAndId())).findFirst();
			name = host.map(ServerPlayer::getScoreboardName).orElse("GERALD");
		}
		return name.toUpperCase(Locale.ROOT);
	}

	private static final String RAIN = "chicken pig cow cat rabbit frog goat fox parrot sheep wolf turtle axolotl villager armadillo panda llama bee bat snow_golem camel polar_bear horse donkey sniffer mooshroom wandering_trader ocelot cod squid";
	private static final String CROWD = "villager chicken cow sheep goat cat pig zombie skeleton iron_golem frog armadillo wandering_trader llama fox";
	private static final String GIANT = "chicken cow pig sheep cat villager rabbit frog bee parrot goat llama bat turtle axolotl wolf panda armadillo camel fox";
	private static final String TOWER = "chicken pig sheep cow rabbit cat frog villager goat turtle";

	private static final String CHANTS = "moo|OPEN THE DOOR|we know about the chest|THE BOSS SAID WE COULD|this is our house now|one of us|WHO TOOK THE GRAVEL|you owe us money|has anyone seen gerald|HELLO|give back the wheat|we unionised|stop punching trees|nice house, whose is it|FREE GERALD";
	private static final String BIG_WORDS = "MOO|RUN|WHY|GERALD|NO|LEFT. NO, LEFT|WHO ATE THE CAKE|THE FLOOR IS SUSPICIOUS|CHICKEN|THIS IS A NORMAL AMOUNT OF COWS|DO NOT PANIC|PANIC|THEY'RE BEHIND THE CHEST|YOUR WARRANTY HAS EXPIRED|SURPRISE INSPECTION|THE GRAVEL REMEMBERS|TOO MANY CHICKENS|EVERYBODY JUMP|WHO TOUCHED IT|HAVE YOU TRIED TURNING IT OFF";
	private static final String SONGS = "entity.goat.screaming.ambient entity.villager.no entity.cat.ambient entity.chicken.ambient entity.cow.ambient entity.pig.ambient entity.panda.sneeze entity.player.burp entity.llama.spit entity.sheep.ambient";

	public static void add() {
		for (String type : RAIN.split(" ")) {
			chaos("rain " + type, "it rains " + type.replace('_', ' ') + "s, floating gently down", c -> {
				if (!c.clear(c.p.getEyePosition().add(0, 9, 0)) || !c.level.getBlockState(c.p.blockPosition().above(12)).isAir()) {
					return false;
				}
				for (int i = 0; i < 25; i++) {
					c.later(1 + i * 4, n -> {
						Vec3 at = n.p.position().add(n.rnd.nextInt(17) - 8, 12, n.rnd.nextInt(17) - 8);
						if (n.level.getBlockState(BlockPos.containing(at)).isAir()) {
							summon(n, type, at, 1, null, m -> {
							});
						}
					});
				}
				return true;
			});
		}
		for (String type : CROWD.split(" ")) {
			chaos("crowd " + type, "they're surrounded by a silent ring of staring " + type.replace('_', ' ') + "s", c -> {
				List<Vec3> spots = ring(c, 20, 4, 5, 7);
				if (spots.size() < 6) {
					return false;
				}
				List<Mob> all = new ArrayList<>();
				for (Vec3 at : spots) {
					Mob m = summon(c, type, at, 1, null, x -> x.setSilent(true));
					if (m != null) {
						all.add(m);
					}
				}
				stareAt(c, all, 1100);
				return !all.isEmpty();
			});
		}
		for (String type : GIANT.split(" ")) {
			chaos("giant " + type, "a house-sized " + type.replace('_', ' ') + " appears and looks at them", c -> {
				Vec3 at = c.standing(0, 30, 14, 20);
				Mob m = at == null || !c.clear(at.add(0, 5, 0)) ? null : summon(c, type, at, 9, null, x -> {
				});
				if (m != null) {
					stareAt(c, List.of(m), 1100);
				}
				return m != null;
			});
		}
		for (String type : TOWER.split(" ")) {
			chaos("tower " + type, "a tower of eight " + type.replace('_', ' ') + "s standing on each other", c -> {
				Vec3 at = c.standing(0, 40, 5, 8);
				if (at == null) {
					return false;
				}
				Entity below = null;
				for (int i = 0; i < 8; i++) {
					Mob m = summon(c, type, at, 1, null, x -> {
					});
					if (m != null && below != null) {
						m.startRiding(below, true, true);
					}
					below = m == null ? below : m;
				}
				return below != null;
			});
		}
		for (String words : CHANTS.split("\\|")) {
			chaos("chant " + words, "every mob nearby has \"" + words + "\" over its head", c -> {
				var all = c.watched(Mob.class, 24, m -> true);
				if (all.size() < 2) {
					return false;
				}
				all.forEach(m -> Fx.disguise(c, m, 600, e -> {
					e.setCustomName(Component.literal(words));
					e.setCustomNameVisible(true);
				}));
				for (int i = 0; i < 6; i++) {
					c.later(1 + i * 20, n -> Fx.play(n.p, "entity.villager.no", n.offset(n.between(0, 359), 4, 1), 1, 0.7f));
				}
				return true;
			});
		}
		for (String words : BIG_WORDS.split("\\|")) {
			chaos("title " + words, "huge words fill the screen: " + words, c -> {
				Fx.title(c.p, Component.literal(words).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Component.empty(), 50);
				Fx.play(c.p, "entity.goat.screaming.ambient", c.p.position(), 1, 0.7f);
				return true;
			});
		}
		for (String sound : SONGS.split(" ")) {
			String name = sound.replaceAll("entity\\.|\\.ambient", "").replaceAll("[._]", " ");
			chaos("choir " + name, "Ode to Joy, performed entirely by " + name, c -> {
				int[] notes = {10, 10, 11, 13, 13, 11, 10, 8, 6, 6, 8, 10, 10, 8, 8};
				for (int i = 0; i < notes.length; i++) {
					float pitch = (float) Math.pow(2, (notes[i] - 10) / 12.0);
					c.later(1 + i * 8, n -> Fx.play(n.p, sound, n.p.position(), 1, pitch));
				}
				return true;
			});
		}
		for (String s : "Jingle_Bells:sheep Ode_to_Joy:goat The_Can-Can:chicken La_Cucaracha:llama Happy_Birthday,_up_to_the_name:villager Wedding_March:pig Beethoven's_Fifth:cow Yankee_Doodle:cat".split(" ")) {
			String[] a = s.split(":");
			String title = a[0].replace('_', ' ');
			String[] tune = Sounds.tunes().stream().filter(t -> t[0].equalsIgnoreCase(title)).findFirst().orElseThrow(() -> new IllegalStateException("No tune called " + title));
			chaos("musical " + a[1], "a full stage musical: " + title + ", with an orchestra and eight dancing " + a[1] + "s", c -> {
				List<net.minecraft.world.entity.Entity> cast = new java.util.ArrayList<>();
				for (int i = 0; i < 8; i++) {
					Vec3 at = c.standing(i * 12 - 42, 2, 7, 9);
					var dancer = at == null ? null : Fx.ghost(c, Fx.mob(a[1]), at, 400, 0, true, e -> {
					});
					if (dancer != null) {
						cast.add(dancer);
					}
				}
				if (cast.isEmpty()) {
					return false;
				}
				Fx.title(c.p, Component.literal("Act One"), Component.literal(title), 40);
				int length = java.util.Arrays.stream(tune[2].split(" ")).mapToInt(x -> Integer.parseInt(x.split(":")[1])).sum();
				for (String instrument : new String[]{tune[1], "harp", "bass", "trumpet"}) {
					for (int round = 0; round < 2; round++) {
						c.later(20 + round * length, n -> Sounds.tune(n, instrument, tune[2], n.p.position().add(0, 1, 0), 0.8f));
					}
				}
				for (var dancer : cast) {
					Vec3 home = dancer.position();
					int[] beat = {cast.indexOf(dancer)};
					c.repeat(3, Math.min(380, 20 + length * 2), n -> {
						beat[0]++;
						Fx.moveTo(n.p, dancer, home.add(0, Math.abs(Math.sin(beat[0] * 0.8)) * 0.8, 0));
						if (beat[0] % 5 == 0) {
							Fx.puff(n.p, Fx.particle("note"), home.add(0, 2, 0), 0.4, 2);
						}
						return true;
					});
				}
				c.later(Math.min(385, 30 + length * 2), n -> Fx.play(n.p, "entity.villager.celebrate", n.p.position(), 1, 1));
				return true;
			});
		}
		for (double size : new double[]{0.25, 0.5, 2, 4}) {
			chaos("size " + (int) (size * 100), "they're " + size + " times their size for 30 seconds", c -> {
				if (size > 1 && !c.level.noCollision(c.p, c.p.getBoundingBox().inflate(size * 0.35, 0, size * 0.35).expandTowards(0, size * 2, 0).move(0, 0.1, 0))) {
					return false;
				}
				return Fx.stat(c, Attributes.SCALE, size - 1, Operation.ADD_MULTIPLIED_TOTAL, 600);
			});
		}
		for (double up : new double[]{1.2, 2.2, 3.4}) {
			chaos("launch " + (int) (up * 10), "launched " + (up < 2 ? "over a house" : up < 3 ? "high into the sky" : "ridiculously high") + ", landing safely", c -> {
				if (!Safe.footing(c) || !c.clear(c.p.getEyePosition().add(0, 6, 0))) {
					return false;
				}
				Fx.shove(c.p, 0, up, 0);
				Safe.fall(c.p, 600);
				Fx.play(c.p, "entity.firework_rocket.launch", c.p.position(), 1, 1);
				return true;
			});
		}
		chaos("pogo", "they bounce like a pogo stick for 20 seconds", c -> {
			if (!c.clear(c.p.getEyePosition().add(0, 3, 0))) {
				return false;
			}
			Safe.fall(c.p, 800);
			c.repeat(5, 400, n -> {
				if (n.p.onGround()) {
					Fx.shove(n.p, 0, 0.9, 0);
					Fx.play(n.p, "entity.slime.jump", n.p.position(), 1, 1);
				}
				return true;
			});
			return true;
		});
		chaos("ice rink", "the whole world is ice for 20 seconds, as soon as they're walking", c -> moving(c, n -> Fx.stat(n, Bodies.attribute("friction_modifier"), -0.95, Operation.ADD_MULTIPLIED_TOTAL, 400)));
		chaos("zoom", "ridiculously fast for 15 seconds, as soon as they're walking", c -> moving(c, n -> Fx.stat(n, Attributes.MOVEMENT_SPEED, 3, Operation.ADD_MULTIPLIED_TOTAL, 300)));
		chaos("moon", "almost no gravity for 20 seconds, as soon as they're walking", c -> moving(c, n -> Fx.stat(n, Attributes.GRAVITY, -0.85, Operation.ADD_MULTIPLIED_TOTAL, 400)));
		chaos("spin", "their view spins right round, twice", c -> {
			c.repeat(1, 48, n -> {
				Fx.look(n.p, 15, 0);
				return true;
			});
			return true;
		});
		for (String s : "melon cake tnt pink_wool gold_block slime_block glowstone jack_o_lantern hay_block bookshelf dirt diamond_block".split(" ")) {
			var block = Fx.block(s);
			chaos("floor " + s, "every block around them turns into " + s.replace('_', ' ') + ", only for them", c -> {
				List<BlockPos> all = c.findAll(b -> b.isSolidRender());
				all.stream().limit(500).forEach(pos -> Fx.fakeBlock(c, pos, block.defaultBlockState(), 300, false));
				return all.size() > 10;
			});
		}
		for (String s : "chicken_spawn_egg:Gerald dirt:Dirt cake:The_Cake_Is_Real pufferfish:Hat cod:Fish? tnt:Do_Not_Drop egg:Gerald's_Nephew player_head:You stick:Excalibur bucket:Empty_Promises".split(" ")) {
			var item = Fx.item(s.split(":")[0]);
			String name = s.split(":")[1].replace('_', ' ');
			chaos("hotbar " + s, "their whole hotbar turns into \"" + name + "\"", c -> {
				boolean any = false;
				for (int i = 0; i < 9; i++) {
					any |= Fx.fakeItem(c, i, 300, x -> Fx.named(new net.minecraft.world.item.ItemStack(item), name));
				}
				return any;
			});
		}
		for (String s : "heart note flame happy_villager totem_of_undying cherry_leaves firework soul_fire_flame snowflake lava".split(" ")) {
			var what = Fx.particle(s);
			chaos("fountain " + s, "a fountain of " + s.replace('_', ' ') + " pours off them", c -> {
				c.repeat(2, 300, n -> {
					Fx.puff(n.p, what, n.offset(0, 1.5, 1.5), 0.9, 14);
					return true;
				});
				return true;
			});
		}
		chaos("disco", "the sky strobes, sheep flash and a tune plays", c -> {
			for (int i = 0; i < 20; i++) {
				long by = i % 2 == 0 ? 12000 : 0;
				c.later(1 + i * 12, n -> Fx.sky(n.p, by));
			}
			c.undo(250, n -> Fx.realSky(n.p));
			for (int i = 0; i < 12; i++) {
				Vec3 at = c.standing(i * 30, 5, 4, 7);
				if (at != null) {
					TempMobs.<Sheep>spawn(c.level, Fx.mob("sheep"), at, m -> {
						m.removeFreeWill();
						m.setColor(DyeColor.values()[c.rnd.nextInt(16)]);
						m.setCustomName(Component.literal("jeb_"));
					});
				}
			}
			Sounds.tune(c, "bit", "10:6 10:6 11:6 13:6 13:6 11:6 10:6 8:6 6:6 6:6 8:6 10:6 10:9 8:3 8:10", c.p.position(), 2);
			return true;
		});
		chaos("parade", "a parade marches past, led by a very large chicken", c -> {
			String[] march = {"chicken", "cow", "pig", "sheep", "goat", "llama", "villager", "cat", "frog", "camel"};
			List<Mob> all = new ArrayList<>();
			List<Vec3> spots = new ArrayList<>();
			for (int i = 0; i < march.length; i++) {
				spots.add(c.standing(-60, 5, 10 + i, 12 + i));
			}
			if (spots.stream().filter(java.util.Objects::nonNull).count() < 4) {
				return false;
			}
			for (int i = 0; i < march.length; i++) {
				Mob m = spots.get(i) == null ? null : summon(c, march[i], spots.get(i), i == 0 ? 3 : 1, i == 0 ? "Gerald" : null, x -> {
				});
				if (m != null) {
					all.add(m);
				}
			}
			Vec3 to = c.offset(60, 14, 0);
			c.repeat(20, 1000, n -> {
				all.forEach(m -> m.getNavigation().moveTo(to.x, to.y, to.z, 0.9));
				Fx.play(n.p, "block.note_block.basedrum", n.p.position(), 1, 1);
				return true;
			});
			return !all.isEmpty();
		});
		chaos("clones", "twelve copies of them stand in a ring, staring", c -> {
			boolean any = false;
			for (int i = 0; i < 12; i++) {
				Vec3 at = c.standing(i * 30, 4, 5, 7);
				any |= at != null && Fx.ghost(c, Fx.mob("mannequin"), at, 400, 1, true, e -> Fx.lookLike(e, c.p)) != null;
			}
			return any;
		});
		chaos("storm of storms", "lightning everywhere, all harmless", c -> {
			if (!Skies.SKY.test(c)) {
				return false;
			}
			Fx.rain(c.p, 1, 1);
			c.repeat(8, 200, n -> {
				Vec3 at = n.offset(n.between(0, 359), n.between(8, 25), 0);
				Fx.ghost(n, Fx.mob("lightning_bolt"), at, 20, 0, false, e -> {
				});
				Fx.play(n.p, "entity.lightning_bolt.thunder", at, 6, 1);
				return true;
			});
			c.undo(210, n -> Fx.realRain(n.p));
			return true;
		});
		chaos("toast flood", "ten advancements in a row, each more upset", c -> {
			String[] all = {"Hello", "Hello?", "Are You There", "Behind You", "Other Behind", "Too Slow", "He's In The Chest", "Don't Open The Chest", "You Opened The Chest", "Gerald"};
			for (int i = 0; i < all.length; i++) {
				String text = all[i];
				c.later(1 + i * 25, n -> Fx.toast(n, Fx.item("egg"), text, AdvancementType.CHALLENGE));
			}
			return true;
		});
		chaos("bars", "eight boss bars, all called Steve", c -> {
			for (int i = 0; i < 8; i++) {
				Words.bar(c, "Steve", 1 - i / 8f, BossEvent.BossBarColor.values()[i % 7], 300);
			}
			return true;
		});
		chaos("swap", "they swap places with a friend", c -> {
			ServerPlayer friend = c.any(c.friends().stream().filter(f -> f.level() == c.level && Director.allowed(f) && !f.isPassenger() && f.onGround()).toList());
			if (friend == null || !c.p.onGround() || c.p.isPassenger()) {
				return false;
			}
			Vec3 mine = c.p.position();
			Vec3 theirs = friend.position();
			Safe.fall(c.p, 100);
			Safe.fall(friend, 100);
			c.p.teleportTo(theirs.x, theirs.y, theirs.z);
			friend.teleportTo(mine.x, mine.y, mine.z);
			return true;
		});
		chaos("scream", "every single thing they do screams back for a minute", c -> {
			for (var on : new Triggers.On[]{Triggers.On.JUMP, Triggers.On.OPEN, Triggers.On.BREAK, Triggers.On.HIT, Triggers.On.SLOT, Triggers.On.SNEAK}) {
				Triggers.arm(c, on, 60, 1, n -> Fx.play(n.p, "entity.goat.screaming.ambient", n.p.position(), 1, 0.7f + n.rnd.nextFloat()));
			}
			return true;
		});
		Library.add(5, Kind.CHAOS, "the lot", "everything at once, and the title on everybody's screen", c -> {
			String name = culprit(c);
			for (ServerPlayer p : Director.targets(c.server)) {
				Ctx n = new Ctx(p);
				// Two halves, because all of it in one go runs off the sides of the screen.
				Fx.title(p, Component.literal("OH MY LORD").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Component.empty(), 35);
				n.later(36, x -> Fx.title(x.p, Component.literal(name).withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Component.literal("WHAT HAVE YOU DONE!?!?").withStyle(ChatFormatting.YELLOW), 120));
				Fx.play(p, "entity.ender_dragon.growl", p.position(), 1, 1);
				Fx.toast(n, Fx.item("egg"), "What Have You Done", AdvancementType.CHALLENGE);
				for (String id : new String[]{"chaos_rain_chicken", "chaos_disco", "chaos_fountain_note", "chaos_floor_melon", "chaos_choir_goat_screaming"}) {
					Library.get(id).act().go(n);
				}
				if (Safe.footing(n)) {
					Fx.shove(p, 0, 1.4, 0);
					Safe.fall(p, 600);
				}
			}
			return true;
		});
		gerald();
	}

	private static void gerald(int level, String id, String text, Predicate<Ctx> act) {
		Library.add(level, Kind.GERALD, id, text, act::test);
	}

	private static boolean see(Ctx c, double angle, double spread, int min, int max, int ticks, double gone, String name, double size) {
		Vec3 at = c.standing(angle, spread, min, max);
		return at != null && Fx.ghost(c, Fx.mob("chicken"), at, ticks, gone, true, e -> {
			((LivingEntity) e).getAttribute(Attributes.SCALE).setBaseValue(size);
			if (name != null) {
				e.setCustomName(Component.literal(name));
				e.setCustomNameVisible(true);
			}
		}) != null;
	}

	private static void gerald() {
		gerald(1, "far", "Gerald watches from far away. He's just a chicken", c -> see(c, 0, 60, 18, 28, 800, 12, null, 1));
		gerald(1, "cluck", "Gerald clucks, somewhere", c -> play(c, "entity.chicken.ambient", 9, 0.35f));
		gerald(1, "egg", "Gerald lays an egg nobody finds", c -> play(c, "entity.chicken.egg", 7, 0.35f));
		gerald(1, "steps", "Gerald walks by, unseen", c -> {
			for (int i = 0; i < 6; i++) {
				c.later(1 + i * 5, n -> play(n, "entity.chicken.step", 4, 0.3f));
			}
			return true;
		});
		gerald(1, "feather", "Gerald leaves a feather, which vanishes", c -> {
			Vec3 at = c.standing(0, 60, 7, 12);
			return at != null && Fx.ghost(c, Fx.mob("item"), at, 900, 3, false, e -> ((net.minecraft.world.entity.item.ItemEntity) e).setItem(new net.minecraft.world.item.ItemStack(Fx.item("feather")))) != null;
		});
		gerald(2, "behind", "Gerald stands behind them", c -> Fx.lurk(c, Fx.mob("chicken"), 4, e -> {
		}));
		gerald(2, "roof", "Gerald's feet, overhead", c -> {
			for (int i = 0; i < 8; i++) {
				Vec3 at = c.p.position().add(i - 4, 4, 0);
				c.later(1 + i * 4, n -> Fx.play(n.p, "entity.chicken.step", at, 0.6f, 1));
			}
			return true;
		});
		gerald(2, "three eggs", "Gerald lays three eggs at once", c -> {
			for (int i = 0; i < 3; i++) {
				c.later(1 + i * 5, n -> play(n, "entity.chicken.egg", 4, 0.5f));
			}
			return true;
		});
		gerald(2, "small", "a very small Gerald, in the distance", c -> see(c, 0, 60, 10, 14, 600, 6, null, 0.5));
		gerald(2, "real egg", "one of their eggs is called \"Gerald's Egg\"", c -> {
			for (int i = 0; i < 9; i++) {
				if (c.p.getInventory().getItem(i).is(Fx.item("egg"))) {
					return Fx.fakeItem(c, i, 1200, s -> Fx.named(s, "Gerald's Egg"));
				}
			}
			return false;
		});
		gerald(3, "pair", "two Geralds, exactly side by side", c -> {
			Vec3 at = c.standing(0, 50, 12, 16);
			if (at == null) {
				return false;
			}
			for (double side : new double[]{0, 0.7}) {
				Fx.ghost(c, Fx.mob("chicken"), at.add(side, 0, 0), 600, 8, true, e -> {
				});
			}
			return true;
		});
		gerald(3, "name", "he's called Gerald now", c -> {
			Vec3 at = c.standing(0, 50, 14, 20);
			return at != null && Fx.ghost(c, Fx.mob("chicken"), at, 500, 9, true, e -> e.setCustomName(Component.literal("Gerald"))) != null;
		});
		gerald(3, "real one", "a real chicken nearby is called Gerald", c -> {
			var bird = c.one(c.watched(net.minecraft.world.entity.animal.chicken.Chicken.class, 24, e -> true), false);
			return bird != null && Fx.disguise(c, bird, 1200, e -> e.setCustomName(Component.literal("Gerald")));
		});
		gerald(3, "steps back", "Gerald follows for 30 seconds, only heard", c -> {
			c.repeat(6, 600, n -> {
				if (n.p.getKnownMovement().horizontalDistance() > 0.05) {
					play(n, "entity.chicken.step", 3, 0.5f);
				}
				return true;
			});
			return true;
		});
		gerald(3, "burp", "Gerald eats something and burps", c -> {
			Vec3 at = c.offset(180, 4, 0);
			for (int i = 0; i < 4; i++) {
				c.later(1 + i * 5, n -> Fx.play(n.p, "entity.generic.eat", at, 0.6f, 1.4f));
			}
			c.later(35, n -> Fx.play(n.p, "entity.player.burp", at, 0.7f, 1.7f));
			return true;
		});
		gerald(4, "toast", "an advancement: \"Gerald\"", c -> {
			Fx.toast(c, Fx.item("egg"), "Gerald", AdvancementType.TASK);
			return true;
		});
		gerald(4, "joined", "chat says Gerald joined the game", c -> {
			Fx.chat(c.p, Component.translatable("multiplayer.player.joined", "Gerald").withStyle(ChatFormatting.YELLOW));
			return true;
		});
		gerald(4, "cluck chat", "Gerald says \"cluck\" in chat", c -> {
			Fx.chat(c.p, Component.translatable("chat.type.text", "Gerald", "cluck"));
			return true;
		});
		gerald(4, "big", "Gerald, slightly too big, in the distance", c -> see(c, 0, 50, 20, 28, 500, 14, "Gerald", 2.5));
		gerald(4, "bar", "a boss bar called Gerald, for a second", c -> {
			Words.bar(c, "Gerald", 1, BossEvent.BossBarColor.YELLOW, 24);
			return true;
		});
		gerald(4, "ring", "five Geralds around them, for three seconds", c -> {
			boolean any = false;
			for (int i = 0; i < 5; i++) {
				any |= see(c, i * 72, 5, 6, 8, 60, 1, null, 1);
			}
			return any;
		});
		gerald(4, "blamed", "chat says they were impressed by Gerald", c -> {
			Fx.chat(c.p, Component.literal(c.p.getScoreboardName() + " was impressed by Gerald"));
			return true;
		});
		gerald(5, "boss", "GERALD, house-sized, with a boss bar", c -> {
			Vec3 at = c.standing(0, 30, 14, 22);
			Mob boss = at == null ? null : summon(c, "chicken", at, 14, "GERALD", m -> {
			});
			if (boss == null) {
				return false;
			}
			stareAt(c, List.of(boss), 1100);
			for (ServerPlayer p : Director.targets(c.server)) {
				Ctx n = new Ctx(p);
				Words.bar(n, "GERALD", 1, BossEvent.BossBarColor.RED, 1100);
				Fx.title(p, Component.literal("GERALD").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Component.literal("remembers every egg"), 70);
				Fx.play(p, "entity.chicken.hurt", p.position(), 1, 0.5f);
				Fx.play(p, "entity.ender_dragon.growl", p.position(), 1, 1.5f);
			}
			c.repeat(40, 1000, n -> {
				boss.getJumpControl().jump();
				Fx.puff(n.p, ParticleTypes.EXPLOSION, boss.position(), 2, 4);
				Fx.play(n.p, "entity.chicken.ambient", boss.position(), 4, 0.5f);
				return boss.isAlive();
			});
			return true;
		});
		gerald(5, "army", "forty Geralds, all called Gerald", c -> {
			for (int i = 0; i < 40; i++) {
				c.later(1 + i * 2, n -> {
					Vec3 at = n.standing(n.between(0, 359), 10, 3, 9);
					if (at != null) {
						summon(n, "chicken", at, 0.6 + n.rnd.nextDouble(), "Gerald", m -> {
						});
					}
				});
			}
			return true;
		});
		gerald(5, "speech", "Gerald gives a speech in chat", c -> {
			String[] lines = {"cluck", "I have been here the whole time", "you walked past me twice", "I counted your chests", "there are not enough", "cluck"};
			for (int i = 0; i < lines.length; i++) {
				String line = lines[i];
				c.later(1 + i * 45, n -> Fx.chat(n.p, Component.translatable("chat.type.text", "Gerald", line)));
			}
			return see(c, 0, 30, 4, 7, 400, 0, "Gerald", 1.5);
		});
	}

	private static boolean play(Ctx c, String sound, double distance, float volume) {
		Fx.play(c.p, sound, c.offset(180 + c.between(-60, 60), distance, 0.5), volume, 1);
		return true;
	}
}
