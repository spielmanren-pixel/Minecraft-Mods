package io.github.somethingsoff.pranks;

import io.github.somethingsoff.Ctx;
import io.github.somethingsoff.Fx;
import io.github.somethingsoff.Kind;
import io.github.somethingsoff.Library;
import io.github.somethingsoff.Safe;
import io.github.somethingsoff.Triggers;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.border.WorldBorder;

import java.util.function.Predicate;

/** Things that feel slightly wrong about their own body or screen. */
public final class Bodies {
	private Bodies() {
	}

	/** level | stat | change (x = times, + = add) | seconds | what it feels like */
	private static final String STATS = """
			1|movement_speed|x0.03|60|walking is 3% faster
			1|movement_speed|x-0.03|60|walking is 3% slower
			1|jump_strength|x0.04|60|jumps are a touch higher
			1|gravity|x-0.05|60|falling is a touch slower
			1|gravity|x0.05|60|falling is a touch faster
			1|scale|x0.02|120|they're 2% taller
			1|scale|x-0.02|120|they're 2% shorter
			1|block_break_speed|x-0.05|90|mining is 5% slower
			1|block_break_speed|x0.06|90|mining is 6% faster
			1|block_interaction_range|+-0.3|90|their arms are slightly short
			1|block_interaction_range|+0.4|90|their arms are slightly long
			1|entity_interaction_range|+0.2|60|they can hit from slightly further
			1|sneaking_speed|x0.15|120|sneaking is a bit quick
			1|sneaking_speed|x-0.15|120|sneaking is a bit slow
			1|camera_distance|+0.4|180|third person sits slightly further back
			1|camera_distance|+-0.4|180|third person sits slightly closer
			1|attack_speed|x-0.05|60|swings recover a hair slower
			1|step_height|+0.15|120|they step up slightly taller things
			2|movement_speed|x0.07|40|walking is 7% faster
			2|movement_speed|x-0.07|40|walking is 7% slower
			2|jump_strength|x0.1|40|jumps are 10% stronger
			2|gravity|x-0.12|40|falling is 12% slower
			2|gravity|x0.12|40|falling is 12% faster
			2|scale|x0.05|90|they're 5% taller
			2|scale|x-0.05|90|they're 5% shorter
			2|block_break_speed|x-0.12|60|mining is 12% slower
			2|block_interaction_range|+-0.8|60|things are just out of reach
			2|block_interaction_range|+1|60|they can reach a block further
			2|sneaking_speed|x0.4|90|sneaking is oddly quick
			2|friction_modifier|x-0.2|30|the ground is a tiny bit slippery
			2|camera_distance|+1.2|120|third person sits further back
			2|step_height|+0.45|60|they walk straight up full blocks
			2|bounciness|+0.1|40|landings have a tiny spring
			2|water_movement_efficiency|+0.2|90|swimming is easier
			2|submerged_mining_speed|x0.5|120|mining underwater is easier
			3|movement_speed|x0.14|20|a burst of speed
			3|movement_speed|x-0.16|15|legs feel heavy
			3|jump_strength|x0.22|25|jumps are clearly too good
			3|gravity|x-0.3|20|everything is floaty
			3|friction_modifier|x-0.5|15|the floor is icy
			3|bounciness|+0.3|20|landings bounce
			3|scale|x0.1|60|they're 10% taller
			3|scale|x-0.1|60|they're 10% shorter
			3|step_height|+0.9|30|they glide up walls and stairs
			3|block_interaction_range|+-1.5|25|nothing is quite in reach
			3|sneaking_speed|x1.5|40|sneaking is as fast as walking
			3|camera_distance|+3|60|third person is far too far back
			4|gravity|x-0.55|20|moon gravity
			4|movement_speed|x-0.35|12|walking through syrup
			4|friction_modifier|x-0.85|12|the floor is glass
			4|bounciness|+0.6|15|they are basically a slime
			4|scale|x0.2|45|they're a fifth taller
			4|scale|x-0.18|45|they're a fifth shorter
			4|block_interaction_range|+4|30|very long arms
			""";

	static Holder<Attribute> attribute(String id) {
		return BuiltInRegistries.ATTRIBUTE.get(Identifier.parse(id)).orElseThrow(() -> new IllegalArgumentException("No stat " + id));
	}

	private static void body(int level, String id, String text, Predicate<Ctx> act) {
		Library.add(level, Kind.BODY, id, text, act::test);
	}

	private static void screen(int level, String id, String text, Predicate<Ctx> act) {
		Library.add(level, Kind.SCREEN, id, text, act::test);
	}

	/** When a changed stat would first be felt. */
	private static String starts(String stat) {
		return switch (stat) {
			case "block_break_speed", "block_interaction_range" -> "from the next block they mine, ";
			case "submerged_mining_speed" -> "from the next block they mine underwater, ";
			case "attack_speed", "entity_interaction_range" -> "from the next thing they hit, ";
			case "sneaking_speed" -> "from when they next sneak, ";
			case "jump_strength", "gravity", "bounciness" -> "from their next jump, ";
			case "water_movement_efficiency" -> "from when they next get in water, ";
			case "movement_speed", "friction_modifier", "step_height" -> "as soon as they're walking, ";
			case "camera_distance" -> "(only shows in third person) ";
			default -> "";
		};
	}

	/** Mining speed means nothing to someone who's fishing, so it waits until it matters. */
	private static boolean starting(Ctx c, String stat, Predicate<Ctx> run) {
		Triggers.On on = switch (stat) {
			case "block_break_speed", "block_interaction_range", "submerged_mining_speed" -> Triggers.On.BREAK;
			case "attack_speed", "entity_interaction_range" -> Triggers.On.HIT;
			case "sneaking_speed" -> Triggers.On.SNEAK;
			case "jump_strength", "gravity", "bounciness" -> Triggers.On.JUMP;
			case "water_movement_efficiency" -> Triggers.On.WATER;
			default -> null;
		};
		if (on != null) {
			Triggers.attempt(c, on, 1, 30, n -> (!stat.equals("submerged_mining_speed") || n.p.isUnderWater()) && run.test(n));
			return true;
		}
		if (stat.equals("movement_speed") || stat.equals("friction_modifier") || stat.equals("step_height")) {
			c.when(10, Ctx::moving, run::test);
			return true;
		}
		return run.test(c);
	}

	public static void add() {
		for (String line : STATS.strip().split("\n")) {
			String[] a = line.split("\\|");
			var what = attribute(a[1]);
			var how = a[2].charAt(0) == 'x' ? Operation.ADD_MULTIPLIED_TOTAL : Operation.ADD_VALUE;
			double amount = Double.parseDouble(a[2].substring(1));
			int ticks = Integer.parseInt(a[3]) * 20;
			body(Integer.parseInt(a[0]), a[1] + (amount < 0 ? " less " : " more ") + a[2].replaceAll("[^0-9]", ""), starts(a[1]) + a[4] + " for " + a[3] + "s", c -> starting(c, a[1], n -> Fx.stat(n, what, amount, how, ticks)));
		}

		// Look nudges.
		Object[][] looks = {{1, 0.7f, 0f, "right by a hair"}, {1, -0.7f, 0f, "left by a hair"}, {1, 0f, 0.6f, "down by a hair"}, {1, 0f, -0.6f, "up by a hair"},
				{2, 2.5f, 0f, "a little right"}, {2, -2.5f, 0f, "a little left"}, {2, 0f, 2f, "a little down"}, {3, 9f, 0f, "right, noticeably"}, {3, -9f, 0f, "left, noticeably"},
				{3, 0f, -8f, "up, noticeably"}, {4, 180f, 0f, "all the way round"}, {4, 0f, -60f, "at the sky"}};
		for (Object[] l : looks) {
			body((int) l[0], "look " + l[3], "their view nudges " + l[3], c -> {
				Fx.look(c.p, (float) l[1], (float) l[2]);
				return true;
			});
		}
		body(2, "drift", "their view drifts right very slowly for 10 seconds", c -> {
			c.repeat(4, 200, n -> {
				Fx.look(n.p, 0.25f, 0);
				return true;
			});
			return true;
		});
		body(3, "nod", "their head nods, as if agreeing", c -> {
			for (int i = 0; i < 8; i++) {
				int step = i;
				c.later(1 + i * 3, n -> Fx.look(n.p, 0, step % 4 < 2 ? 4 : -4));
			}
			return true;
		});
		body(3, "shake", "their head shakes, as if saying no", c -> {
			for (int i = 0; i < 8; i++) {
				int step = i;
				c.later(1 + i * 3, n -> Fx.look(n.p, step % 4 < 2 ? 5 : -5, 0));
			}
			return true;
		});
		body(4, "sway", "their view sways like they're on a boat for 15 seconds", c -> {
			c.repeat(2, 300, n -> {
				Fx.look(n.p, (float) Math.sin(n.p.tickCount / 12.0) * 0.8f, 0);
				return true;
			});
			return true;
		});

		// Pushes.
		Object[][] pushes = {{2, "hiccup", 0.0, 0.14, "one tiny hiccup"}, {3, "hop", 0.0, 0.3, "one hop they didn't ask for"}, {2, "tap", 0.12, 0.0, "a tap from behind"},
				{3, "bump", 0.3, 0.05, "a bump from behind"}, {4, "shoved", 0.6, 0.1, "a proper shove from behind"}, {4, "leap", 0.0, 0.62, "a big jump for no reason"}};
		for (Object[] s : pushes) {
			body((int) s[0], (String) s[1], (String) s[4], c -> {
				if (!Safe.footing(c)) {
					return false;
				}
				var push = c.offset(0, (double) s[2], 0).subtract(c.p.position());
				Fx.shove(c.p, push.x, (double) s[3], push.z);
				return true;
			});
		}
		body(4, "hiccups", "hiccups for a minute", c -> {
			c.repeat(70, 1200, n -> {
				Fx.shove(n.p, 0, 0.2, 0);
				Fx.play(n.p, "entity.player.burp", n.p.position(), 0.25f, 1.8f);
				return true;
			});
			return true;
		});
		for (int back : new int[]{6, 14, 30}) {
			body(back < 10 ? 2 : 3, "rubber band " + back, "snaps back to where they were " + back / 20.0 + " seconds ago, like lag", c -> {
				if (!c.p.onGround() || !Ctx.hurry && !c.moving()) {
					return false;
				}
				var from = c.p.position();
				var world = c.level;
				c.later(back, n -> {
					if (n.level == world && n.p.position().distanceTo(from) < 12 && !n.p.isPassenger()) {
						n.p.teleportTo(from.x, from.y, from.z);
					}
				});
				return true;
			});
		}
		body(3, "stutter", "a few seconds of bad lag", c -> {
			if (!Ctx.hurry && !c.moving()) {
				return false;
			}
			for (int i = 1; i <= 4; i++) {
				c.later(i * 16, n -> {
					if (n.p.onGround() && !n.p.isPassenger()) {
						n.p.teleportTo(n.p.getX(), n.p.getY(), n.p.getZ());
						n.p.setDeltaMovement(0, 0, 0);
						Fx.send(n.p, new ClientboundSetEntityMotionPacket(n.p));
					}
				});
			}
			return true;
		});

		for (int by : new int[]{1, -1, 4}) {
			body(by == 4 ? 3 : 2, "hotbar " + (by < 0 ? "back" : "on") + Math.abs(by), "their hotbar moves " + Math.abs(by) + (by < 0 ? " back" : " along"), c -> {
				int slot = Math.floorMod(c.p.getInventory().getSelectedSlot() + by, 9);
				c.p.getInventory().setSelectedSlot(slot);
				Fx.send(c.p, new ClientboundSetHeldSlotPacket(slot));
				return true;
			});
		}
		body(4, "hotbar roll", "their hotbar rolls all the way round", c -> {
			int from = c.p.getInventory().getSelectedSlot();
			for (int i = 1; i <= 9; i++) {
				int slot = (from + i) % 9;
				c.later(i * 2, n -> {
					n.p.getInventory().setSelectedSlot(slot);
					Fx.send(n.p, new ClientboundSetHeldSlotPacket(slot));
				});
			}
			return true;
		});
		body(2, "swing", "their arm swings by itself, once", c -> swing(c, InteractionHand.MAIN_HAND));
		body(2, "swing off", "their other arm swings by itself, once", c -> !c.p.getOffhandItem().isEmpty() && swing(c, InteractionHand.OFF_HAND));
		body(4, "wave", "both arms wave for five seconds", c -> {
			c.repeat(6, 100, n -> swing(n, n.p.tickCount / 6 % 2 == 0 ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND));
			return true;
		});
		body(3, "close", "whatever menu they have open closes", c -> {
			boolean open = c.p.containerMenu != c.p.inventoryMenu;
			if (open) {
				c.p.closeContainer();
			}
			return open;
		});
		body(3, "sprint stops", "the next time they sprint, they can't keep it up for five seconds", c -> {
			Triggers.arm(c, Triggers.On.SPRINT, 1, 30, a -> {
				a.repeat(10, 100, n -> {
					Fx.health(n.p, n.p.getHealth(), 6);
					return true;
				});
				a.undo(102, n -> Fx.realHealth(n.p));
			});
			return true;
		});

		// The bits around the edge of the screen.
		for (int hearts : new int[]{-1, 1, -4, 3}) {
			screen(Math.abs(hearts) == 1 ? 1 : 2, "health " + (hearts < 0 ? "less " : "more ") + Math.abs(hearts), "health shows " + Math.abs(hearts) / 2.0 + " hearts " + (hearts < 0 ? "less" : "more") + " for a moment", c -> {
				float show = c.p.getHealth() + hearts;
				if (show < 1 || show > c.p.getMaxHealth() || !bars(c)) {
					return false;
				}
				Fx.health(c.p, show, c.p.getFoodData().getFoodLevel());
				c.undo(40, n -> Fx.realHealth(n.p));
				return true;
			});
		}
		screen(3, "half heart", "health shows half a heart for a blink", c -> {
			if (!bars(c)) {
				return false;
			}
			Fx.health(c.p, 1, c.p.getFoodData().getFoodLevel());
			c.undo(6, n -> Fx.realHealth(n.p));
			return true;
		});
		for (int food : new int[]{-1, 2, -5}) {
			screen(food == -5 ? 2 : 1, "food " + (food < 0 ? "less " : "more ") + Math.abs(food), "food shows " + Math.abs(food) + (food < 0 ? " less" : " more") + " for a moment", c -> {
				int show = c.p.getFoodData().getFoodLevel() + food;
				if (show < 1 || show > 20 || !bars(c) || c.p.isPassenger()) {
					return false;
				}
				Fx.health(c.p, c.p.getHealth(), show);
				c.undo(80, n -> Fx.realHealth(n.p));
				return true;
			});
		}
		for (int xp : new int[]{1, -1, 5, 69, 1000}) {
			screen(Math.abs(xp) == 1 ? 1 : xp == 5 ? 2 : xp == 69 ? 3 : 4, "level " + (xp < 0 ? "less " : "more ") + Math.abs(xp), "their level shows " + Math.abs(xp) + (xp < 0 ? " lower" : " higher"), c -> {
				int show = c.p.experienceLevel + xp;
				if (show < 0 || !bars(c)) {
					return false;
				}
				Fx.send(c.p, new ClientboundSetExperiencePacket(c.p.experienceProgress, c.p.totalExperience, show));
				c.undo(xp > 50 ? 30 : 200, n -> Fx.realXp(n.p));
				return true;
			});
		}
		screen(1, "xp bar", "the XP bar jumps to half for a moment", c -> xp(c, 0.5f, 40));
		screen(1, "xp full", "the XP bar looks nearly full", c -> xp(c, 0.97f, 160));
		screen(3, "xp backwards", "the XP bar slowly drains and comes back", c -> {
			if (!bars(c)) {
				return false;
			}
			for (int i = 0; i < 20; i++) {
				float show = 1 - i / 20f;
				c.later(1 + i * 3, n -> Fx.send(n.p, new ClientboundSetExperiencePacket(show, n.p.totalExperience, n.p.experienceLevel)));
			}
			c.undo(70, n -> Fx.realXp(n.p));
			return true;
		});
		screen(2, "flinch", "the screen flinches as if they were hit, but no damage", c -> flinch(c, 0));
		screen(3, "flinch sound", "a hit with a sound, but no damage", c -> {
			Fx.play(c.p, "entity.player.hurt", c.p.position(), 0.7f, 1);
			return flinch(c, 90);
		});
		screen(4, "flinch many", "flinches every few seconds for 20 seconds", c -> {
			c.repeat(50, 400, n -> flinch(n, n.rnd.nextFloat() * 360));
			return true;
		});
		screen(3, "red edge", "the edge of the screen goes red for a few seconds", c -> {
			WorldBorder border = new WorldBorder();
			border.setCenter(c.p.getX(), c.p.getZ());
			border.setSize(600);
			border.setWarningBlocks(420);
			Fx.send(c.p, new ClientboundInitializeBorderPacket(border));
			c.undo(80, n -> Fx.send(n.p, new ClientboundInitializeBorderPacket(n.level.getWorldBorder())));
			return true;
		});
		screen(4, "wall", "a world border shimmers in the distance for ten seconds", c -> {
			boolean shows = false;
			for (var side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
				shows |= c.clear(c.p.getEyePosition().add(side.getUnitVec3().scale(23)).add(0, 2, 0));
			}
			if (!shows) {
				return false;
			}
			WorldBorder border = new WorldBorder();
			border.setCenter(c.p.getX(), c.p.getZ());
			border.setSize(50);
			border.setWarningBlocks(0);
			Fx.send(c.p, new ClientboundInitializeBorderPacket(border));
			c.undo(200, n -> Fx.send(n.p, new ClientboundInitializeBorderPacket(n.level.getWorldBorder())));
			return true;
		});
		// Effect icons and their looks only. The server never gives the effect, so nothing really happens.
		for (String s : "1:luck:3 1:saturation:2 1:hero_of_the_village:4 2:unluck:5 2:water_breathing:6 2:fire_resistance:6 2:conduit_power:5 2:dolphins_grace:5 2:bad_omen:6 2:glowing:4 3:hunger:5 3:poison:3 3:wither:2 3:weakness:5 3:night_vision:8 3:oozing:5 3:infested:5 3:weaving:5 3:trial_omen:5 3:raid_omen:5 4:darkness:6 4:nausea:6 4:blindness:3 4:slow_falling:10 4:levitation:1".split(" ")) {
			String[] a = s.split(":");
			var effect = BuiltInRegistries.MOB_EFFECT.get(Identifier.parse(a[1])).orElseThrow();
			screen(Integer.parseInt(a[0]), "effect " + a[1], "a " + a[1].replace('_', ' ') + " icon appears for " + a[2] + "s, doing nothing real", c -> {
				if (c.p.hasEffect(effect) || a[1].equals("levitation") && !Safe.footing(c)) {
					return false;
				}
				int ticks = Integer.parseInt(a[2]) * 20;
				Safe.fall(c.p, ticks + 200);
				Fx.send(c.p, new ClientboundUpdateMobEffectPacket(c.p.getId(), new MobEffectInstance(effect, ticks + 600), false));
				c.undo(ticks, n -> {
					if (!n.p.hasEffect(effect)) {
						Fx.send(n.p, new ClientboundRemoveMobEffectPacket(n.p.getId(), effect));
					}
				});
				return true;
			});
		}
	}

	/** Hearts, food and XP aren't on the screen in creative. */
	private static boolean bars(Ctx c) {
		return !c.p.hasInfiniteMaterials();
	}

	private static boolean xp(Ctx c, float bar, int ticks) {
		if (!bars(c) || Math.abs(c.p.experienceProgress - bar) < 0.08) {
			return false;
		}
		Fx.send(c.p, new ClientboundSetExperiencePacket(bar, c.p.totalExperience, c.p.experienceLevel));
		c.undo(ticks, n -> Fx.realXp(n.p));
		return true;
	}

	private static boolean flinch(Ctx c, float from) {
		Fx.send(c.p, new ClientboundHurtAnimationPacket(c.p.getId(), from));
		return true;
	}

	private static boolean swing(Ctx c, InteractionHand hand) {
		Fx.send(c.p, new ClientboundSwingAnimationPacket(c.p, hand, SwingAnimation.DEFAULT));
		return true;
	}
}
