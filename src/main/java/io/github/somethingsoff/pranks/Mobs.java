package io.github.somethingsoff.pranks;

import io.github.somethingsoff.Ctx;
import io.github.somethingsoff.Fx;
import io.github.somethingsoff.Kind;
import io.github.somethingsoff.Library;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Mobs that aren't there, mobs that look wrong, and real mobs acting strangely. */
public final class Mobs {
	private Mobs() {
	}

	private static final String GHOSTS = """
			1|cow pig sheep chicken rabbit horse donkey mule fox wolf cat goat llama armadillo parrot turtle frog bee
			2|villager wandering_trader panda polar_bear camel ocelot sniffer iron_golem snow_golem mooshroom bat trader_llama zombie skeleton spider husk stray
			3|squid dolphin axolotl cod pufferfish strider hoglin witch enderman creeper pillager drowned zombie_villager salmon allay armor_stand slime ghast
			4|warden elder_guardian ravager shulker piglin_brute evoker vex breeze phantom happy_ghast
			""";
	private static final String DROPS = "2:stick 2:dirt 2:feather 2:bone 2:wheat_seeds 2:gunpowder 2:string 2:arrow 2:egg 2:leather 3:diamond 3:emerald 3:gold_ingot 3:ender_pearl 3:golden_apple 3:name_tag 3:saddle 3:music_disc_cat 3:trident 3:cake 4:netherite_ingot 4:elytra 4:totem_of_undying 4:nether_star 4:dragon_egg 4:mace";

	private static String nice(String id) {
		return id.replace('_', ' ');
	}

	private static String nice(Entity e) {
		return e.getType().getDescription().getString().toLowerCase(java.util.Locale.ROOT);
	}

	public static void add() {
		for (String line : GHOSTS.strip().split("\n")) {
			String[] a = line.split("\\|");
			int level = Integer.parseInt(a[0]);
			for (String id : a[1].split(" ")) {
				EntityType<?> type = Fx.mob(id);
				Library.add(level, Kind.GHOST, "far " + id, "a " + nice(id) + " in the distance that isn't there when they get close", c -> {
					Vec3 at = c.standing(0, 80, 16, 28);
					return at != null && Fx.ghost(c, type, at, c.between(500, 1000), 11, false, e -> {
					}) != null;
				});
				Library.add(Math.min(4, level + 1), Kind.GHOST, "behind " + id, "a " + nice(id) + " stands right behind them and is gone when they turn round", c -> {
					Vec3 at = c.standing(180, 25, 4, 7);
					if (at == null) {
						return false;
					}
					Entity e = Fx.ghost(c, type, at, 400, 0, true, x -> {
					});
					if (e == null) {
						return false;
					}
					c.repeat(1, 400, n -> {
						boolean seen = n.looking(at);
						if (seen) {
							n.later(level > 2 ? 6 : 2, m -> Fx.send(m.p, new net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket(e.getId())));
						}
						return !seen;
					});
					return true;
				});
			}
		}
		for (String s : DROPS.split(" ")) {
			var item = Fx.item(s.substring(2));
			Library.add(s.charAt(0) - '0', Kind.GHOST, "drop " + s.substring(2), "a dropped " + nice(s.substring(2)) + " that vanishes as they reach it", c -> {
				Vec3 at = c.standing(0, 45, 6, 11);
				return at != null && Fx.ghost(c, Fx.mob("item"), at, 800, 3, false, e -> ((ItemEntity) e).setItem(new ItemStack(item))) != null;
			});
		}
		Library.add(3, Kind.GHOST, "xp", "an XP orb that vanishes as they reach it", c -> {
			Vec3 at = c.standing(0, 45, 6, 11);
			return at != null && Fx.ghost(c, Fx.mob("experience_orb"), at, 800, 3, false, e -> {
			}) != null;
		});
		looks();
		acts();
	}

	// ---- real mobs that look different to one person

	private static LivingEntity near(Ctx c, double range) {
		return c.any(c.around(LivingEntity.class, range, e -> e instanceof Mob));
	}

	private static void look(int level, String id, String text, int ticks, Consumer<Entity> change) {
		Library.add(level, Kind.LOOKS, id, "a nearby mob " + text, c -> {
			LivingEntity e = near(c, 24);
			return e != null && Fx.disguise(c, e, ticks, change);
		});
	}

	private static final String NAMES = "2:Kevin 2:Steve 2:Bob 2:Cow 2:Mob 2:Not_Kevin 2:Barry 2:Susan 2:Greg 2:Pig 3:Intern 3:Your_Lawyer 3:Tax_Collector 3:Security 3:Undercover_Creeper 3:Lost 3:Employee_of_the_Month 3:Manager 3:Two_Chickens 3:Free_to_Good_Home 3:Rental 3:Horse_(Trust_Me) 3:Bait 4:It_Saw_You 4:Player 4:Not_Real 4:Hi 4:Do_Not_Turn_Around 4:Your_Dentist 4:Witness";

	private static void looks() {
		for (String s : NAMES.split(" ")) {
			String name = s.substring(2).replace('_', ' ');
			look(s.charAt(0) - '0', "name " + name, "is named \"" + name + "\"", 1200, e -> e.setCustomName(Component.literal(name)));
		}
		for (double scale : new double[]{0.95, 1.06, 0.88, 1.15, 0.7, 1.4, 0.4, 2.2}) {
			int level = Math.abs(scale - 1) < 0.08 ? 1 : Math.abs(scale - 1) < 0.2 ? 2 : Math.abs(scale - 1) < 0.5 ? 3 : 4;
			Library.add(level, Kind.LOOKS, "size " + (int) (scale * 100), "a nearby mob is " + (int) (scale * 100) + "% of its size", c -> {
				LivingEntity e = near(c, 24);
				if (e != null) {
					Fx.fakeScale(c, e, scale, 1200);
				}
				return e != null;
			});
		}
		Library.add(4, Kind.LOOKS, "all sizes", "every mob nearby is a slightly different size", c -> {
			var all = c.around(LivingEntity.class, 24, e -> e instanceof Mob);
			all.forEach(e -> Fx.fakeScale(c, e, 0.6 + c.rnd.nextDouble() * 0.9, 1200));
			return all.size() > 1;
		});
		look(4, "upside down", "is upside down", 600, e -> {
			e.setCustomName(Component.literal("Dinnerbone"));
			e.setCustomNameVisible(false);
		});
		look(3, "outline", "glows for a second", 20, e -> e.setGlowingTag(true));
		look(3, "on fire", "looks on fire for a second, but isn't", 20, e -> e.setSharedFlagOnFire(true));
		look(3, "invisible", "vanishes for a few seconds", 60, e -> e.setInvisible(true));
		look(2, "blinks", "vanishes for a blink", 4, e -> e.setInvisible(true));
		look(3, "asleep", "lies down flat", 100, e -> e.setPose(Pose.SLEEPING));
		look(4, "swims", "swims along the ground", 200, e -> e.setPose(Pose.SWIMMING));
		look(3, "shivers", "shivers as if frozen", 300, e -> e.setTicksFrozen(200));
		look(2, "baby", "is a baby", 800, e -> {
			if (e instanceof AgeableMob young) {
				young.setBaby(true);
			}
		});
		for (DyeColor colour : DyeColor.values()) {
			boolean ordinary = List.of(DyeColor.WHITE, DyeColor.GRAY, DyeColor.LIGHT_GRAY, DyeColor.BLACK, DyeColor.BROWN).contains(colour);
			Library.add(ordinary ? 1 : 3, Kind.LOOKS, "sheep " + colour.getName(), "one sheep is " + nice(colour.getName()), c -> {
				Sheep sheep = c.any(c.around(Sheep.class, 24, s -> s.getColor() != colour));
				return sheep != null && Fx.disguise(c, sheep, 1200, e -> ((Sheep) e).setColor(colour));
			});
		}
		Library.add(2, Kind.LOOKS, "sheep bald", "one sheep looks sheared", c -> {
			Sheep sheep = c.any(c.around(Sheep.class, 24, s -> !s.isSheared()));
			return sheep != null && Fx.disguise(c, sheep, 1200, e -> ((Sheep) e).setSheared(true));
		});
		Library.add(4, Kind.LOOKS, "sheep disco", "one sheep cycles through every colour", c -> {
			Sheep sheep = c.any(c.around(Sheep.class, 24, s -> true));
			return sheep != null && Fx.disguise(c, sheep, 300, e -> e.setCustomName(Component.literal("jeb_")));
		});
		for (String hat : "carved_pumpkin leather_helmet golden_helmet turtle_helmet creeper_head dragon_head chicken_spawn_egg cake".split(" ")) {
			var item = Fx.item(hat);
			Library.add(hat.contains("helmet") ? 2 : 3, Kind.LOOKS, "hat " + hat, "a zombie, skeleton or armour stand wears a " + nice(hat), c -> {
				LivingEntity e = c.any(c.around(LivingEntity.class, 24, x -> x instanceof net.minecraft.world.entity.monster.zombie.Zombie
						|| x instanceof net.minecraft.world.entity.monster.skeleton.AbstractSkeleton || x instanceof net.minecraft.world.entity.decoration.ArmorStand));
				if (e != null) {
					Fx.fakeWear(c, e, EquipmentSlot.HEAD, new ItemStack(item), 1200);
				}
				return e != null;
			});
		}
	}

	// ---- real mobs doing odd, harmless things

	private static void act(int level, String id, String text, int needs, int period, int ticks, BiConsumer<Ctx, List<Mob>> each) {
		Library.add(level, Kind.MOB, id, text, c -> {
			List<Mob> all = c.around(Mob.class, 16, m -> !m.isNoAi() && m.getTarget() == null && !m.isPassenger() && !m.isLeashed());
			if (all.size() < needs) {
				return false;
			}
			List<Mob> chosen = needs == 1 ? List.of(c.any(all)) : all;
			c.repeat(period, ticks, n -> {
				each.accept(n, chosen.stream().filter(m -> m.isAlive() && m.getTarget() == null).toList());
				return true;
			});
			return true;
		});
	}

	private static void hold(Mob m) {
		m.getNavigation().stop();
	}

	private static void acts() {
		for (int seconds : new int[]{5, 20, 60}) {
			int level = seconds < 10 ? 1 : seconds < 30 ? 2 : 3;
			act(level, "stare " + seconds, "one mob stares at them for " + seconds + "s", 1, 1, seconds * 20, (c, all) -> all.forEach(m -> {
				hold(m);
				m.getLookControl().setLookAt(c.p, 30, 30);
			}));
			act(level + 1, "all stare " + seconds, "every mob nearby stares at them for " + seconds + "s", 3, 1, seconds * 20, (c, all) -> all.forEach(m -> {
				hold(m);
				m.getLookControl().setLookAt(c.p, 30, 30);
			}));
		}
		act(1, "up", "one mob looks at the sky for a while", 1, 1, 200, (c, all) -> all.forEach(m -> m.getLookControl().setLookAt(m.getX(), m.getY() + 40, m.getZ() + 1)));
		act(3, "all up", "every mob nearby looks at the sky", 3, 1, 200, (c, all) -> all.forEach(m -> m.getLookControl().setLookAt(m.getX(), m.getY() + 40, m.getZ() + 1)));
		act(1, "down", "one mob studies the ground", 1, 1, 200, (c, all) -> all.forEach(m -> m.getLookControl().setLookAt(m.getX(), m.getY() - 3, m.getZ() + 0.6)));
		act(1, "still", "one mob stops dead for 10 seconds", 1, 1, 200, (c, all) -> all.forEach(Mobs::hold));
		act(3, "all still", "every mob nearby stops dead for 10 seconds", 3, 1, 200, (c, all) -> all.forEach(Mobs::hold));
		act(1, "hop", "one mob hops, once", 1, 1, 1, (c, all) -> all.forEach(m -> m.getJumpControl().jump()));
		act(2, "hops", "one mob keeps hopping for 10 seconds", 1, 14, 200, (c, all) -> all.forEach(m -> m.getJumpControl().jump()));
		act(3, "all hop", "every mob nearby hops at the same moment", 3, 1, 1, (c, all) -> all.forEach(m -> m.getJumpControl().jump()));
		act(4, "hop in time", "every mob nearby hops in time for 10 seconds", 3, 16, 200, (c, all) -> all.forEach(m -> m.getJumpControl().jump()));
		act(2, "follow", "one mob follows them for 30 seconds", 1, 10, 600, (c, all) -> all.forEach(m -> {
			if (m.distanceTo(c.p) > 4) {
				m.getNavigation().moveTo(c.p, 1);
			} else {
				hold(m);
			}
		}));
		act(3, "all follow", "every mob nearby follows them for 30 seconds", 3, 10, 600, (c, all) -> all.forEach(m -> {
			if (m.distanceTo(c.p) > 5) {
				m.getNavigation().moveTo(c.p, 1);
			} else {
				hold(m);
			}
		}));
		act(4, "statues", "mobs creep closer only when they aren't looking", 3, 5, 1200, (c, all) -> all.forEach(m -> {
			if (c.looking(m.getEyePosition()) || m.distanceTo(c.p) < 3) {
				hold(m);
			} else {
				m.getNavigation().moveTo(c.p, 1.3);
			}
		}));
		act(2, "shy", "one mob keeps walking away from them", 1, 15, 400, (c, all) -> all.forEach(m -> {
			Vec3 away = m.position().subtract(c.p.position()).normalize().scale(8).add(m.position());
			m.getNavigation().moveTo(away.x, away.y, away.z, 1.1);
		}));
		act(3, "north", "every mob nearby faces north", 3, 1, 400, (c, all) -> all.forEach(m -> {
			hold(m);
			m.getLookControl().setLookAt(m.getX(), m.getEyeY(), m.getZ() - 20);
			m.setYBodyRot(180);
		}));
		act(4, "circle", "mobs nearby arrange themselves in a circle around them", 4, 20, 800, (c, all) -> {
			for (int i = 0; i < all.size(); i++) {
				double angle = Math.PI * 2 * i / all.size();
				all.get(i).getNavigation().moveTo(c.p.getX() + Math.cos(angle) * 6, c.p.getY(), c.p.getZ() + Math.sin(angle) * 6, 1.1);
				all.get(i).getLookControl().setLookAt(c.p);
			}
		});
		act(4, "line", "mobs nearby line up in a queue behind them", 3, 20, 800, (c, all) -> {
			for (int i = 0; i < all.size(); i++) {
				Vec3 at = c.offset(180, 3 + i * 2, 0);
				all.get(i).getNavigation().moveTo(at.x, at.y, at.z, 1.2);
			}
		});
		act(3, "meeting", "mobs nearby gather round one mob, like a meeting", 4, 20, 600, (c, all) -> {
			for (int i = 1; i < all.size(); i++) {
				if (all.get(i).distanceTo(all.getFirst()) > 2.5) {
					all.get(i).getNavigation().moveTo(all.getFirst(), 1);
				}
				all.get(i).getLookControl().setLookAt(all.getFirst());
			}
		});
		act(2, "crush", "one mob seems to be in love with them", 1, 30, 300, (c, all) -> all.forEach(m -> Fx.puff(c.p, ParticleTypes.HEART, m.position().add(0, m.getBbHeight() + 0.3, 0), 0.2, 1)));
		act(2, "grumpy", "one mob is annoyed at them", 1, 40, 200, (c, all) -> all.forEach(m -> Fx.puff(c.p, ParticleTypes.ANGRY_VILLAGER, m.position().add(0, m.getBbHeight() + 0.3, 0), 0.2, 1)));
		for (String s : "1:cow 1:pig 2:sheep 2:cat 2:wolf 3:villager 3:goat 3:parrot 3:llama 3:horse 4:ghast 4:creeper 4:panda 4:frog".split(" ")) {
			String voice = s.substring(2);
			String sound = switch (voice) {
				case "goat" -> "entity.goat.screaming.ambient";
				case "creeper" -> "entity.creeper.hurt";
				default -> "entity." + voice + ".ambient";
			};
			Library.add(s.charAt(0) - '0', Kind.MOB, "voice " + voice, "a nearby mob makes the wrong noise: " + voice, c -> {
				Mob m = c.any(c.around(Mob.class, 14, x -> !nice(x).equals(voice)));
				if (m != null) {
					Fx.play(c.p, sound, m.position(), 0.7f, 1);
				}
				return m != null;
			});
		}
	}
}
