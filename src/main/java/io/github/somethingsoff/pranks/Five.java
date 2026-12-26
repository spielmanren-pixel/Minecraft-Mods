package io.github.somethingsoff.pranks;

import io.github.somethingsoff.Ctx;
import io.github.somethingsoff.Fx;
import io.github.somethingsoff.Kind;
import io.github.somethingsoff.Library;
import io.github.somethingsoff.Prank;
import io.github.somethingsoff.Real;
import io.github.somethingsoff.Safe;
import io.github.somethingsoff.Triggers;
import io.github.somethingsoff.Triggers.On;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.phys.Vec3;

import java.util.List;

import static io.github.somethingsoff.pranks.Kit.*;

/** Level 5, the rest: whatever they do, something ridiculous happens. The big scenes are in {@link Shows}. */
public final class Five {
	private Five() {
	}

	private static void add(Kind kind, String id, String text, Prank.Act act) {
		Library.add(5, kind, id, text, act);
	}

	public static void add() {
		reactions();
		bodies();
		world();
		achievements();
	}

	private static void reactions() {
		add(Kind.REACTION, "blocks complain", "every block they break has something to say about it", c -> {
			String[] says = {"OW", "I had a family", "rude", "my back", "not the face", "I was two days from retirement", "tell my gravel I love it", "you'll hear from my lawyer"};
			Triggers.arm(c, On.BREAK, 10, 6, n -> {
				var dug = Triggers.dug(n.id());
				Vec3 at = dug.isEmpty() ? n.offset(0, 2, 1) : Vec3.atCenterOf(dug.getLast().pos());
				gone(n, 45, words(n, at.add(0, 0.7, 0), t(n.any(List.of(says)), ChatFormatting.YELLOW), 1));
				noise(n, "entity.villager.hurt", at, 1.4, 0.8 + n.rnd.nextDouble() * 0.8);
			});
			return true;
		});
		add(Kind.REACTION, "every step explodes", "every tenth step goes off like a landmine", c -> {
			int[] steps = {0};
			c.repeat(5, 500, n -> {
				if ((n.moving() || Ctx.hurry) && n.p.onGround()) {
					noise(n, "block.note_block.hat", n.p.position(), 1, 1 + steps[0] % 10 * 0.1);
					if (++steps[0] % 10 == 0) {
						boom(n, n.p.position());
						hurt(n, 2, "explosion");
						launch(n.p, 0.8);
					}
				}
				return true;
			});
			return true;
		});
		add(Kind.REACTION, "surprise chicken", "every chest or door they open fires a chicken at their face", c -> {
			Triggers.arm(c, On.OPEN, 5, 10, n -> {
				Vec3 from = n.offset(0, 2.2, 1.2);
				Chicken hen = actor(n, "chicken", from, e -> {
				});
				noises(n, from, 1.6, "block.dispenser.launch@1~1 entity.chicken.hurt@3~1");
				if (hen != null) {
					hen.setDeltaMovement(n.p.getEyePosition().subtract(from).normalize().scale(0.8));
					gone(n, 400, hen);
				}
				n.later(4, m -> hurt(m, 1, "thrown"));
			});
			return true;
		});
		add(Kind.REACTION, "cartoon", "everything they do has a cartoon noise", c -> {
			Object[][] all = {{On.JUMP, "entity.slime.jump", 1.6f}, {On.LAND, "block.slime_block.fall", 0.7f}, {On.SNEAK, "block.note_block.didgeridoo", 0.6f}, {On.STAND, "block.note_block.flute", 1.8f},
					{On.SPRINT, "entity.creeper.primed", 2f}, {On.STOP, "block.anvil.land", 1.8f}, {On.SLOT, "block.note_block.xylophone", 1.3f}, {On.HIT, "block.bell.use", 1f}};
			for (Object[] one : all) {
				Triggers.arm(c, (On) one[0], 25, 1, n -> noise(n, (String) one[1], n.p.position(), 1.3, (Float) one[2]));
			}
			return true;
		});
		add(Kind.REACTION, "size matters", "every time they jump they come down a completely different size", c -> {
			double[] sizes = {-0.7, 1.5, -0.4, 2.5, -0.85, 0.6};
			int[] next = {0};
			Triggers.arm(c, On.LAND, 12, 2, n -> {
				Fx.stat(n, Attributes.SCALE, sizes[next[0]++ % sizes.length], Operation.ADD_VALUE, 500);
				noise(n, "entity.puffer_fish.blow_up", n.p.position(), 1.6, 0.6 + n.rnd.nextDouble());
				dust(n, "poof", n.p.position().add(0, 1, 0), 0.5, 14);
			});
			Fx.hint(c.p, t("you feel... bouncy"));
			return true;
		});
		add(Kind.REACTION, "confetti cannon", "everything they hit goes off like a party popper", c -> {
			Triggers.arm(c, On.HIT, 8, 5, n -> {
				firework(n, n.offset(0, 2.5, 1), BRIGHT[n.rnd.nextInt(BRIGHT.length)]);
				noise(n, "entity.villager.celebrate", n.p.position(), 1.4, 1);
			});
			return true;
		});
		add(Kind.REACTION, "dramatic lunch", "they finish eating and it's treated like the greatest thing anyone has ever done", c -> {
			Triggers.arm(c, On.EAT, 1, 15, n -> {
				title(n, "THEY ATE IT", "history was made today", 60, ChatFormatting.GOLD);
				tune(n, "trumpet", "6:3 11:3 15:3 18:5 15:3 18:14", n.p.position(), 2);
				party(n, n.p.position().add(0, 3, 0), 7);
			});
			return c.p.getFoodData().needsFood();
		});
	}

	private static void bodies() {
		add(Kind.BODY, "can't stop dancing", "disco music starts and their body won't stop dancing", c -> {
			title(c, "", "\u266a you can't help it \u266a", 40);
			int[] tune = {6, 9, 11, 6, 13, 11, 9, 6};
			int[] beat = {0};
			c.repeat(5, 320, n -> {
				int b = beat[0]++;
				noise(n, "block.note_block.bit", n.p.position(), 1.6, Math.pow(2, (tune[b % 8] - 12) / 12.0));
				noise(n, b % 2 == 0 ? "block.note_block.basedrum" : "block.note_block.hat", n.p.position(), 1.6, 1);
				if (b % 2 == 0) {
					Fx.look(n.p, n.p.getYRot() + (b % 8 < 4 ? 45 : -45), b % 4 == 0 ? 25 : -25);
				}
				if (b % 4 == 0) {
					Fx.shove(n.p, 0, 0.36, 0);
				}
				n.level.sendParticles(Fx.particle("note"), n.p.getX(), n.p.getY() + 2.3, n.p.getZ(), 1, 0.4, 0.1, 0.4, 1);
				return true;
			});
			return true;
		});
		add(Kind.BODY, "too much coffee", "SPEED. SO MUCH SPEED. then the crash", c -> {
			title(c, "COFFEE", "", 25, ChatFormatting.GOLD);
			effect(c, "speed", 260, 7);
			Fx.stat(c, Attributes.STEP_HEIGHT, 1, Operation.ADD_VALUE, 260);
			c.repeat(6, 250, n -> {
				noise(n, "entity.warden.heartbeat", n.p.position(), 1, 2);
				Fx.nudge(n.p, n.between(-4, 4), n.between(-4, 4));
				return true;
			});
			c.later(265, n -> {
				effect(n, "slowness", 160, 3);
				hurt(n, 2, "generic");
				noise(n, "entity.player.breath", n.p.position(), 2, 0.6);
				title(n, "", "that was a mistake", 40);
			});
			return true;
		});
		add(Kind.BODY, "pinball", "invisible bumpers. they get batted about like a pinball, and it keeps score", c -> {
			if (!Safe.footing(c)) {
				return false;
			}
			int[] score = {0};
			for (int i = 0; i < 9; i++) {
				c.later(10 + i * 16, n -> {
					Vec3 way = Vec3.directionFromRotation(0, n.rnd.nextInt(360));
					Fx.shove(n.p, way.x * 1.1, 0.35, way.z * 1.1);
					noises(n, n.p.position(), 2, "block.note_block.bell@1~1.8 block.note_block.bit@3~2");
					dust(n, "electric_spark", n.p.position().add(0, 1, 0), 0.4, 15);
					score[0] += n.between(5, 50) * 100;
					title(n, "", "SCORE  " + score[0], 20);
					if (n.rnd.nextInt(3) == 0) {
						hurt(n, 1, "fly_into_wall");
					}
				});
			}
			c.later(170, n -> title(n, "TILT", "insert egg to continue", 45, ChatFormatting.RED));
			return true;
		});
		add(Kind.BODY, "balloon", "somebody ties balloons to them. a chicken with a pin turns up", c -> {
			if (!sky(c, c.p.blockPosition().above(2))) {
				return false;
			}
			Safe.fall(c.p, 700);
			Prop balloons = prop(c, c.p.position().add(0, 3, 0), 0, 0.7f, "r=red_wool y=yellow_wool b=light_blue_wool", "r.y/.../.b.", "r.y/.../.b.", "r.y/.../.b.");
			effect(c, "levitation", 110, 1);
			c.repeat(2, 130, n -> {
				balloons.glide(n.p.position().add(0, 2.6, 0), 0, 3);
				return true;
			});
			Mob[] pin = {null};
			c.later(80, n -> {
				pin[0] = extra(n, "chicken", n.offset(0, 2.5, 2.8), n.p.position(), "hello");
				if (pin[0] != null) {
					pin[0].setNoGravity(true);
					wear(pin[0], EquipmentSlot.MAINHAND, "iron_sword");
				}
			});
			c.later(112, n -> {
				noises(n, n.p.position(), 2, "entity.firework_rocket.blast@1~1.6 entity.firework_rocket.blast@5~1.7 entity.firework_rocket.blast@9~1.8 entity.goat.screaming.ambient@14~1.2");
				balloons.gone();
				if (pin[0] != null) {
					say(n, pin[0], "goodbye", 30);
					gone(n, 40, pin[0]);
				}
				n.when(1, m -> m.p.onGround(), m -> {
					hurt(m, 4, "fall");
					crumbs(m, state("dirt"), m.p.position(), 0.8, 50);
				});
			});
			gone(c, 135, balloons);
			return true;
		});
		add(Kind.BODY, "wrong way up", "their view keeps getting spun round to look at whatever is behind them. nothing is behind them", c -> {
			for (int i = 0; i < 5; i++) {
				boolean last = i == 4;
				c.later(1 + i * 60, n -> {
					Fx.look(n.p, n.p.getYRot() + 180, 0);
					noise(n, "entity.enderman.stare", n.p.position(), 0.7, 1.5);
					title(n, "", last ? "ok NOW there is" : "behind you", 25);
					if (last) {
						Mob big = extra(n, "chicken", n.offset(180, 2.2, 0), n.p.position(), "boo");
						size(big == null ? n.p : big, big == null ? 1 : 3);
						hurt(n, 2, "generic");
						noise(n, "entity.ghast.scream", n.p.position(), 2, 1);
						gone(n, 60, big);
					}
				});
			}
			return true;
		});
	}

	private static void world() {
		add(Kind.SKY, "disco sun", "the sun goes round and round like a disco ball for everyone", c -> {
			if (!c.overworld() || !c.openSky()) {
				return false;
			}
			for (ServerPlayer o : crowd(c)) {
				Ctx them = new Ctx(o);
				int[] at = {0};
				them.repeat(2, 260, n -> {
					Fx.sky(n.p, at[0] += 900);
					return true;
				});
				them.undo(262, n -> Fx.realSky(n.p));
			}
			c.repeat(10, 255, n -> {
				noise(n, "block.note_block.basedrum", n.p.position(), 1.6, 1);
				return true;
			});
			return true;
		});
		add(Kind.SKY, "real lightning", "lightning strikes in a circle round them, closer and closer, then says something", c -> {
			if (!sky(c, c.p.blockPosition().above(2))) {
				return false;
			}
			for (int i = 0; i < 12; i++) {
				int step = i;
				c.later(1 + i * 12, n -> lightning(n, n.offset(step * 47, Math.max(1.5, 13 - step), 0)));
			}
			c.later(150, n -> {
				hurt(n, 6, "lightning_bolt");
				launch(n.p, 0.9);
				title(n, "", "sorry, wrong number", 50);
			});
			return true;
		});
		add(Kind.ANIMAL, "animals on parade floats", "every animal nearby swells up, floats off like a balloon, and drifts back down", c -> {
			List<Animal> all = Two.herd(c, 24).stream().limit(14).toList();
			if (all.size() < 2) {
				return false;
			}
			for (Animal a : all) {
				size(a, 2.2);
				a.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.LEVITATION, 120, 1, false, false));
				a.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SLOW_FALLING, 700, 0, false, false));
				noise(c, "entity.puffer_fish.blow_up", a.position(), 1.4, 0.7);
			}
			c.undo(260, n -> all.forEach(a -> size(a, 1)));
			title(c, "", "someone has overfilled the animals", 50);
			return true;
		});
		add(Kind.ANIMAL, "sheep traffic lights", "the sheep turn into traffic lights and everyone has to stop at red", c -> {
			List<Sheep> all = c.watched(Sheep.class, 24, s -> !s.isSheared()).stream().limit(10).toList();
			if (all.isEmpty()) {
				return false;
			}
			List<DyeColor> were = all.stream().map(Sheep::getColor).toList();
			DyeColor[] lights = {DyeColor.GREEN, DyeColor.YELLOW, DyeColor.RED};
			for (int i = 0; i < 9; i++) {
				DyeColor now = lights[i % 3];
				c.later(1 + i * 50, n -> {
					all.forEach(s -> s.setColor(now));
					title(n, "", now == DyeColor.RED ? "STOP" : now == DyeColor.YELLOW ? "wait for it" : "GO", 25);
					noise(n, "block.note_block.bit", n.p.position(), 2, now == DyeColor.RED ? 0.6 : now == DyeColor.YELLOW ? 1 : 1.5);
					if (now == DyeColor.RED) {
						n.later(20, m -> {
							if (m.moving()) {
								hint(m, "Running a red sheep: 2 hearts");
								hurt(m, 4, "generic");
								noise(m, "entity.sheep.hurt", m.p.position(), 2, 0.6);
							}
						});
					}
				});
			}
			c.undo(460, n -> {
				for (int i = 0; i < all.size(); i++) {
					all.get(i).setColor(were.get(i));
				}
			});
			return true;
		});
		add(Kind.VISITOR, "pizza", "pizza delivery. they didn't order it. forty of them", c -> {
			Vec3 at = c.standing(180, 60, 9, 14);
			Mob guy = at == null ? null : actor(c, "villager", at, e -> {
				call(e, "Pizza!");
				wear(e, EquipmentSlot.HEAD, "red_banner");
			});
			if (guy == null) {
				return false;
			}
			noises(c, at, 2, "block.note_block.bell@1~1.2 block.note_block.bell@8~0.9");
			go(guy, c.offset(180, 2.5, 0), 1.1);
			c.later(52, n -> gaze(n, guy.getEyePosition()));
			lines(c, guy, "entity.villager.ambient", 60, 55, "Pizza for " + name(c) + "?|That's 40 large pineapple.|Paid for by... it just says G.");
			c.later(230, n -> {
				for (int i = 0; i < 20; i++) {
					n.later(1 + i * 3, m -> {
						toss(m, guy.getEyePosition(), item("pumpkin_pie", "Pineapple Pizza", "cold"));
						noise(m, "entity.snowball.throw", guy.position(), 1.2, 0.7);
					});
				}
				n.later(70, m -> say(m, guy, "no tip? unbelievable", 60));
			});
			gone(c, 380, guy);
			return true;
		});
		add(Kind.VISITOR, "angry parents", "two villagers arrive to pick them up. it's past their bedtime", c -> {
			Vec3 at = c.standing(0, 40, 6, 9), next = at == null ? null : c.floor(at.add(1.3, 0, 0));
			if (next == null) {
				return false;
			}
			Mob mum = extra(c, "villager", at, c.p.position(), "Mum"), dad = extra(c, "villager", next, c.p.position(), "Dad");
			if (dad == null) {
				gone(c, 1, mum);
				return false;
			}
			size(mum, 1.5);
			size(dad, 1.7);
			title(c, name(c).toUpperCase(), "GET IN THE BOAT", 45, ChatFormatting.RED);
			lines(c, mum, "entity.villager.no", 50, 80, "We've been worried sick.|You told us you were at " + someone(c) + "'s.|Is that a SWORD?");
			lines(c, dad, "entity.villager.ambient", 90, 80, "Your mother's right.|I'm not angry. I'm disappointed.|...is that a diamond?");
			c.later(320, n -> {
				noise(n, "entity.player.attack.knockback", n.p.position(), 2, 1);
				hurt(n, 1, "generic");
				hint(n, "You have been grounded. No jumping for 20 seconds");
				Fx.stat(n, Attributes.JUMP_STRENGTH, -1, Operation.ADD_MULTIPLIED_TOTAL, 400);
			});
			gone(c, 380, mum, dad);
			return true;
		});
		add(Kind.SCREEN, "adverts", "adverts start popping up all over the screen", c -> {
			String[][] ads = {{"HOT CHICKENS IN YOUR AREA", "(they are on fire. please help)"}, {"TIRED OF WALKING?", "try falling"}, {"ONE WEIRD TRICK", "creepers hate it"}, {"YOU ARE VISITOR 1,000,000", "claim your free cow"}, {"SKIP AD IN 5", ""}, {"SKIP AD IN 6", ""}, {"SKIP AD IN 7", ""}};
			for (int i = 0; i < ads.length; i++) {
				String[] ad = ads[i];
				ChatFormatting how = i % 2 == 0 ? ChatFormatting.YELLOW : ChatFormatting.LIGHT_PURPLE;
				c.later(1 + i * 48, n -> {
					Fx.title(n.p, t(ad[0], how), t(ad[1]), 36);
					noise(n, "block.note_block.pling", n.p.position(), 1.4, 1.5);
				});
			}
			return true;
		});
		add(Kind.SCREEN, "boss bars", "health bars for everything: Chair. Tuesday. Your Reputation", c -> {
			String[] all = {"Chair", "Tuesday", "Your Reputation", "The Concept Of Soup", "A Nearby Pebble"};
			for (int i = 0; i < all.length; i++) {
				String who = all[i];
				int at = i;
				c.later(1 + i * 30, n -> {
					var bar = bar(n, who, 1, net.minecraft.world.BossEvent.BossBarColor.values()[at % 7], 420 - at * 30);
					noise(n, "entity.wither.spawn", n.p.position(), 0.4, 1.8);
					n.repeat(10, 380 - at * 30, m -> {
						bar.setProgress(Math.max(0, bar.getProgress() - (who.equals("Your Reputation") ? 0.09f : 0.02f)));
						return true;
					});
				});
			}
			return true;
		});
		add(Kind.ITEM, "pockets full of fish", "their whole hotbar turns into fish. it flops", c -> {
			boolean any = false;
			for (int i = 0; i < 9; i++) {
				int slot = i;
				any |= !c.p.getInventory().getItem(i).isEmpty() && Fx.fakeItem(c, i, 260, was -> item(slot % 2 == 0 ? "cod" : "pufferfish", 1));
			}
			c.repeat(12, 250, n -> {
				noise(n, "entity.cod.flop", n.p.position(), 1.2, 0.8 + n.rnd.nextDouble() * 0.5);
				return true;
			});
			return any;
		});
		add(Kind.SOUND, "opera", "a chicken sings opera at them. all of it", c -> {
			Vec3 at = c.standing(0, 40, 4, 7);
			Mob hen = at == null ? null : extra(c, "chicken", at, c.p.position(), "Gerald Pavarotti");
			if (hen == null) {
				return false;
			}
			size(hen, 2);
			int[] notes = {6, 6, 10, 13, 18, 17, 15, 13, 15, 13, 11, 10, 18, 22, 24};
			for (int i = 0; i < notes.length; i++) {
				double pitch = Math.pow(2, (notes[i] - 12) / 12.0);
				boolean last = i == notes.length - 1;
				c.later(1 + i * 14, n -> {
					noise(n, "entity.chicken.ambient", at, 2, pitch);
					noise(n, "block.note_block.harp", at, 1.4, pitch);
					if (last) {
						n.later(16, m -> {
							noise(m, "block.glass.break", m.p.position(), 2, 1);
							hurt(m, 2, "sonic_boom");
							title(m, "", "*glass shatters somewhere*", 40);
						});
					}
				});
			}
			c.later(260, n -> toss(n, at.add(0, 2, 0), item("poppy", "For You")));
			gone(c, 320, hen);
			return true;
		});
		add(Kind.BUILD, "statue of Gerald", "a huge gold statue of a chicken, with a plaque blaming them for it. it stays", c -> {
			Site s = site(c, 5, 6, 7, 0, 180, 9, 18);
			if (s == null) {
				return false;
			}
			lightning(c, s.mid(0, 0, -2));
			build(c, s, "q=quartz_block o=orange_terracotta w=white_concrete b=black_concrete r=red_concrete y=orange_concrete", "...../.qqq./.qqq./.qqq./.qqq./.....", "...../...../.o.o./...../...../.....", "...../.www./wwwww/wwwww/.www./.....", "..w../.www./wwwww/wwwww/.www./.....",
					"...../...../...../.www./.www./.yyy.", "...../...../...../.www./.bwb./.rrr.", "...../...../...../..r../..r../.....");
			sign(c, BlockPos.containing(s.mid(2, 0, 1)), "dark_oak", "GERALD|paid for by|" + name(c) + "|thank you");
			title(c, "", "a gift to the community", 50);
			noises(c, s.mid(0, 3, -2), 3, "block.anvil.land@1~0.6 entity.chicken.ambient@20~0.6");
			return true;
		});
		add(Kind.BUILD, "luxury toilet", "a solid gold toilet lands on the lawn. flushing it is a bad idea", c -> {
			Site s = site(c, 3, 3, 4, 0, 180, 6, 14);
			if (s == null) {
				return false;
			}
			boom(c, s.mid(0, 0, -1));
			build(c, s, "g=gold_block c=water_cauldron[level=3] t=light_weighted_pressure_plate", "ggg/gcg/.g.", "ggg/.../...");
			put(c, s, 0, 1, -1, "iron_trapdoor[half=bottom,open=true,facing=south]");
			put(c, s, 1, 2, -2, "stone_button[face=floor]");
			Real.gadget(c, "flush", s.at(1, 2, -2));
			sign(c, s, 1, 0, 0, "bamboo", "PLEASE FLUSH|(button on top)||");
			return true;
		});
		Real.onTouch("flush", (c, pos) -> {
			Vec3 at = Vec3.atCenterOf(pos);
			noises(c, at, 2, "item.bucket.empty@1~0.6 entity.generic.splash@8~0.6 block.bubble_column.whirlpool_inside@14~1 entity.player.burp@50~0.4");
			for (ServerPlayer o : by(c, at, 6)) {
				Ctx them = new Ctx(o);
				them.repeat(2, 40, n -> {
					Fx.look(n.p, n.p.getYRot() + 40, 40);
					dust(n, "splash", n.p.position().add(0, 1, 0), 0.6, 12);
					return true;
				});
				them.later(46, n -> {
					Safe.fall(n.p, 300);
					hurt(n, 3, "drown");
					launch(n.p, 1.7);
					title(n, "", "FLUSHED", 40);
				});
			}
		});
		add(Kind.GERALD, "chicken hat", "a chicken lands on their head and won't get off. everyone can see it", c -> {
			Chicken hen = actor(c, "chicken", c.p.position().add(0, 2.2, 0), e -> {
				e.setNoAi(true);
				call(e, "this is mine now");
			});
			if (hen == null) {
				return false;
			}
			int[] time = {0};
			c.repeat(1, 1000, n -> {
				hen.setPos(n.p.getX(), n.p.getY() + n.p.getBbHeight() + 0.1, n.p.getZ());
				hen.setYRot(n.p.getYRot());
				hen.setYHeadRot(n.p.getYRot());
				hen.setYBodyRot(n.p.getYRot());
				if (++time[0] % 70 == 0) {
					noise(n, "entity.chicken.ambient", hen.position(), 1.4, 1);
					say(n, hen, n.any(List.of("left a bit", "nice hair", "don't look down", "are we there yet", "duck!")), 50);
				}
				if (time[0] % 210 == 0) {
					noise(n, "entity.chicken.egg", hen.position(), 1.4, 1);
					drop(n, hen.position(), item("egg", 1), new Vec3(0, 0.2, 0));
					hurt(n, 1, "generic");
				}
				return !hen.isRemoved();
			});
			gone(c, 1005, hen);
			return true;
		});
		add(Kind.GERALD, "bees in hats", "bees. in little gold hats. angry ones", c -> {
			if (!c.openSky()) {
				return false;
			}
			title(c, "BEES", "", 35, ChatFormatting.YELLOW);
			Shows.bees(c, 10);
			return true;
		});
		add(Kind.FRIEND, "everyone is a chicken", "everybody's friends all look like chickens. everybody sees everybody else as a chicken", c -> {
			List<ServerPlayer> all = crowd(c);
			if (all.size() < 2) {
				return false;
			}
			for (ServerPlayer who : all) {
				Chicken hen = actor(c, "chicken", who.position(), e -> {
					e.setNoAi(true);
					size(e, 2);
					call(e, who.getScoreboardName());
				});
				who.setInvisible(true);
				new Ctx(who).undo(500, n -> n.p.setInvisible(false));
				if (hen != null) {
					Fx.gone(who, hen);
					new Ctx(who).repeat(1, 500, n -> {
						hen.setPos(n.p.position());
						hen.setYRot(n.p.getYRot());
						hen.setYHeadRot(n.p.getYRot());
						hen.setYBodyRot(n.p.getYRot());
						return !hen.isRemoved();
					});
					gone(c, 505, hen);
				}
			}
			title(c, "", "something is different about everyone", 50);
			noise(c, "entity.illusioner.mirror_move", c.p.position(), 2, 1);
			return true;
		});
		add(Kind.FRIEND, "tug of war", "they and a friend are tied together. every time one gets too far, they both go flying back", c -> {
			ServerPlayer f = c.any(by(c, c.p.position(), 24).stream().filter(o -> o != c.p).toList());
			if (f == null) {
				return false;
			}
			title(c, "", name(c) + " + " + f.getScoreboardName() + " = tied together", 60);
			c.repeat(4, 700, n -> {
				if (f.isRemoved() || f.level() != n.level) {
					return false;
				}
				Vec3 way = f.position().subtract(n.p.position());
				for (int i = 1; i < 7; i++) {
					Vec3 at = n.p.position().add(0, 1, 0).add(way.scale(i / 7.0));
					n.level.sendParticles(Fx.particle("crit"), at.x, at.y, at.z, 1, 0, 0, 0, 0);
				}
				if (way.length() > 7) {
					Vec3 pull = way.normalize().scale(0.9);
					Fx.shove(n.p, pull.x, 0.35, pull.z);
					Fx.shove(f, -pull.x, 0.35, -pull.z);
					noise(n, "entity.leash_knot.break", n.p.position(), 2, 0.6);
				}
				return true;
			});
			return true;
		});
		add(Kind.GAME, "maths test", "a pop quiz in chat. the wrong answer hurts. so does the right one, a bit", c -> {
			int a = c.between(2, 9), b = c.between(2, 9);
			title(c, "POP QUIZ", "what is " + a + " x " + b + "? answer in chat", 70, ChatFormatting.AQUA);
			boolean[] right = {false};
			Triggers.hear(c, String.valueOf(a * b), 1, n -> {
				right[0] = true;
				title(n, "CORRECT", "but you didn't show your working", 45, ChatFormatting.GREEN);
				hurt(n, 1, "generic");
				toss(n, n.offset(0, 4, 2), item("gold_nugget", "Gold Star"));
			});
			c.later(300, n -> {
				if (!right[0]) {
					title(n, "TIME'S UP", "it was fish. the answer was fish", 50, ChatFormatting.RED);
					lightning(n, n.p.position());
					hurt(n, 4, "lightning_bolt");
					toss(n, n.offset(0, 4, 2), item("cod", "The Answer"));
				}
			});
			return true;
		});
		add(Kind.STORY, "rent is due", "a landlord wants rent. in eggs. he comes back three times, bigger every time", c -> {
			Vec3 first = c.standing(0, 40, 4, 7);
			if (first == null) {
				return false;
			}
			String[][] says = {{"Rent's due.", "Twelve eggs. By Tuesday."}, {"It's Tuesday.", "Where are my eggs."}, {"EGGS.", "NOW."}};
			for (int i = 0; i < 3; i++) {
				int visit = i;
				c.later(1 + i * 260, n -> {
					Vec3 at = n.standing(0, 50, 4 + visit, 7 + visit);
					Mob him = at == null ? null : extra(n, "vindicator", at, n.p.position(), "The Landlord");
					if (him == null) {
						return;
					}
					size(him, 1 + visit * 1.2);
					noises(n, at, 2, "entity.zombie.attack_wooden_door@1~1 entity.zombie.attack_wooden_door@8~1");
					lines(n, him, "entity.vindicator.ambient", 20, 65, String.join("|", says[visit]));
					if (visit == 2) {
						n.later(150, m -> {
							boom(m, him.position());
							hurt(m, 6, "generic");
							launch(m.p, 1.1);
							title(m, "EVICTED", "", 50, ChatFormatting.RED);
							Vec3 floor = m.floor(m.p.position());
							if (floor != null) {
								sign(m, BlockPos.containing(floor.add(1, 0, 0)), "crimson", "EVICTED|" + name(m) + "|owes 36 eggs|- G");
							}
						});
					}
					gone(n, 190, him);
				});
			}
			return true;
		});
	}

	/** When, title, icon. */
	private static final String POPUPS = """
			JUMP|Gravity's Least Favourite|rabbit_foot
			JUMP|Up|feather
			LAND|And Back Down Again|anvil
			SNEAK|Technically A Crouch|leather_leggings
			SNEAK|You're Not Fooling Anyone|carved_pumpkin
			SPRINT|Late For Something|golden_boots
			STOP|Gave Up|barrier
			OPEN|It's Still Just A Chest|chest
			CLOSE|Found Nothing, Learned Nothing|chest_minecart
			SLOT|Indecisive|compass
			BREAK|That Was Load-Bearing|tnt
			BREAK|Somebody Lived There|brick
			HIT|Violence Was The Answer|wooden_sword
			USE|Clicked On A Thing|stick
			HURT|Skill Issue|bone
			HURT|Have You Tried Not Doing That|shield
			LOOK_UP|Yep, Sky|spyglass
			LOOK_DOWN|Nice Shoes|leather_boots
			IDLE|Professional Statue|stone
			WATER|Soggy|wet_sponge
			EAT|Ate It Off The Floor|rotten_flesh
			CLOSE_FRIEND|Get A Room|red_bed
			SLEEP|Sleeping On The Job|white_bed
			WAKE|Five More Minutes|clock
			LOW|This Is Fine|campfire
			DROP|Littering|dirt
			KILL|That Was Somebody's Dad|skeleton_skull
			CRAFT|Arts And Crafts|crafting_table
			ORE|Shiny!!!|raw_gold
			LOG|Tree Puncher, First Class|oak_log
			LAND|10/10 From The Chicken|egg
			STAND|Congratulations On Being Tall|ladder
			""";

	private static void achievements() {
		for (String line : POPUPS.strip().split("\n")) {
			String[] a = line.split("\\|");
			On on = On.valueOf(a[0]);
			add(Kind.ACHIEVEMENT, a[1], "achievement when they " + on.text + ": " + a[1], c -> {
				if (on == On.CLOSE_FRIEND && c.friends().isEmpty() || on == On.EAT && !c.p.getFoodData().needsFood()) {
					return false;
				}
				Triggers.arm(c, on, 1, 20, n -> Fx.toast(n, Fx.item(a[2]), a[1], AdvancementType.CHALLENGE));
				return true;
			});
		}
	}
}
