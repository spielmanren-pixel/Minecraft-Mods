package io.github.somethingsoff.pranks;

import io.github.somethingsoff.Ctx;
import io.github.somethingsoff.Fx;
import io.github.somethingsoff.Kind;
import io.github.somethingsoff.Library;
import io.github.somethingsoff.Triggers;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSwingAnimationPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.Vec3;

import java.util.function.BiPredicate;

/** Makes a friend look guilty. They need someone else in the world. */
public final class Blame {
	private Blame() {
	}

	private static final String LINES = """
			2|k
			2|wait
			2|one sec
			2|nvm
			2|oh
			2|ok
			3|did you hear that
			3|why did you do that
			3|stop
			3|was that you
			3|lol what
			3|who moved my chest
			3|brb feeding the chicken
			3|where did you go
			3|nice
			3|you walked right past me
			4|I can see you
			4|who is Gerald
			4|the cows are looking at me again
			4|don't open that
			4|I didn't type that
			4|are you two people
			4|it's happening again
			4|don't tell the others
			4|count to ten
			4|why are you typing like that
			""";

	/** {@code within} of 0 means anywhere. Otherwise they have to see it happen, unless it's only a noise. */
	private static void frame(int level, String id, String text, double within, BiPredicate<Ctx, ServerPlayer> act) {
		Library.add(level, Kind.BLAME, id, text, c -> {
			ServerPlayer friend = c.any(c.friends().stream().filter(f -> within <= 0 || f.level() == c.level && f.distanceTo(c.p) < within
					&& (id.startsWith("noise") || (id.startsWith("size") || id.startsWith("missing") ? c.sees(f) : c.inView(f)))).toList());
			return friend != null && act.test(c, friend);
		});
	}

	static void say(ServerPlayer to, ServerPlayer from, String words) {
		Fx.chat(to, Component.translatable("chat.type.text", from.getDisplayName(), words));
	}

	public static void add() {
		for (String line : LINES.strip().split("\n")) {
			String[] a = line.split("\\|");
			frame(Integer.parseInt(a[0]), "says " + a[1], "a friend seems to say \"" + a[1] + "\", only to them", 0, (c, f) -> {
				say(c.p, f, a[1]);
				return true;
			});
		}
		frame(4, "echo", "a friend seems to repeat the next thing they type", 0, (c, f) -> {
			Triggers.hear(c, "", 30, n -> say(n.p, f, "same"));
			return true;
		});
		String noises = "1:entity.item.pickup 1:block.wood.step 1:item.armor.equip_leather 2:entity.generic.eat 2:block.chest.open 2:item.flintandsteel.use 2:entity.arrow.shoot 2:entity.sheep.shear 3:entity.player.burp 3:entity.cat.ambient 3:entity.creeper.primed 3:entity.tnt.primed 3:entity.horse.gallop 3:entity.villager.no 4:entity.goat.screaming.ambient 4:entity.panda.sneeze 4:entity.llama.spit 4:entity.pig.ambient";
		for (String s : noises.split(" ")) {
			frame(s.charAt(0) - '0', "noise " + s.substring(2), "a sound seems to come from a friend: " + s.substring(2).replaceAll("[._]", " "), 14, (c, f) -> {
				Fx.play(c.p, s.substring(2), f.position().add(0, 1, 0), 0.7f, 1);
				return true;
			});
		}
		for (String s : "2:iron_ingot 2:bread 2:torch 3:diamond 3:tnt 3:flint_and_steel 3:lava_bucket 3:cod 3:chicken_spawn_egg 3:lead 4:dragon_egg 4:cake 4:player_head 4:totem_of_undying".split(" ")) {
			var item = Fx.item(s.substring(2));
			frame(s.charAt(0) - '0', "holds " + s.substring(2), "a friend seems to be holding " + s.substring(2).replace('_', ' '), 20, (c, f) -> {
				if (f.getMainHandItem().is(item)) {
					return false;
				}
				Fx.fakeWear(c, f, EquipmentSlot.MAINHAND, new ItemStack(item), 200);
				return true;
			});
		}
		frame(3, "holds yours", "a friend seems to be holding exactly what they're holding", 20, (c, f) -> {
			if (c.p.getMainHandItem().isEmpty() || f.getMainHandItem().is(c.p.getMainHandItem().getItem())) {
				return false;
			}
			Fx.fakeWear(c, f, EquipmentSlot.MAINHAND, c.p.getMainHandItem().copy(), 200);
			return true;
		});
		for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
			frame(2, "missing " + slot.getName(), "a friend's " + slot.getName() + " armour looks missing", 24, (c, f) -> {
				if (f.getItemBySlot(slot).isEmpty()) {
					return false;
				}
				Fx.fakeWear(c, f, slot, ItemStack.EMPTY, 600);
				return true;
			});
		}
		for (String hat : "carved_pumpkin creeper_head dragon_head cake chicken_spawn_egg oak_leaves".split(" ")) {
			var item = Fx.item(hat);
			frame(hat.equals("oak_leaves") ? 3 : 4, "wears " + hat, "a friend seems to be wearing " + hat.replace('_', ' ') + " on their head", 24, (c, f) -> {
				if (f.getItemBySlot(EquipmentSlot.HEAD).is(item)) {
					return false;
				}
				Fx.fakeWear(c, f, EquipmentSlot.HEAD, new ItemStack(item), 200);
				return true;
			});
		}
		for (int size : new int[]{96, 104, 88, 112, 75, 130}) {
			int off = Math.abs(size - 100);
			frame(off < 5 ? 1 : off < 15 ? 2 : 3, "size " + size, "a friend looks " + size + "% of their size", 40, (c, f) -> {
				Fx.fakeScale(c, f, size / 100.0, 1200);
				return true;
			});
		}
		frame(2, "swing", "a friend seems to swing at them", 8, (c, f) -> {
			Fx.send(c.p, new ClientboundSwingAnimationPacket(f, InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT));
			return true;
		});
		frame(3, "swing hit", "a friend seems to hit them, but no damage", 5, (c, f) -> {
			Fx.send(c.p, new ClientboundSwingAnimationPacket(f, InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT));
			Fx.send(c.p, new net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket(c.p.getId(), 0));
			Fx.play(c.p, "entity.player.attack.weak", c.p.position(), 0.7f, 1);
			return true;
		});
		frame(2, "hearts", "hearts drift off a friend", 14, (c, f) -> {
			Fx.puff(c.p, ParticleTypes.HEART, f.position().add(0, 2.2, 0), 0.3, 3);
			return true;
		});
		frame(3, "smoke", "a friend is smoking slightly", 14, (c, f) -> {
			c.repeat(6, 200, n -> {
				Fx.puff(n.p, ParticleTypes.SMOKE, f.position().add(0, 2, 0), 0.15, 2);
				return true;
			});
			return true;
		});
		frame(3, "left", "chat says a friend left, but they're still there", 0, (c, f) -> {
			Fx.chat(c.p, Component.translatable("multiplayer.player.left", f.getDisplayName()).withStyle(ChatFormatting.YELLOW));
			return true;
		});
		frame(4, "joined twice", "chat says a friend joined, twice", 0, (c, f) -> {
			for (int i = 0; i < 2; i++) {
				c.later(1 + i * 40, n -> Fx.chat(n.p, Component.translatable("multiplayer.player.joined", f.getDisplayName()).withStyle(ChatFormatting.YELLOW)));
			}
			return true;
		});
		for (String s : "3|Hired Help\n3|Bullseye\n3|When Pigs Fly\n3|Two Birds, One Arrow\n4|Moved Your Chest\n4|Said Nothing\n4|Stood Behind You\n4|Knows What They Did".split("\n")) {
			frame(s.charAt(0) - '0', "made " + s.substring(2), "chat says a friend got the advancement [" + s.substring(2) + "]", 0, (c, f) -> {
				Fx.chat(c.p, Component.translatable("chat.type.advancement.task", f.getDisplayName(), Component.literal("[" + s.substring(2) + "]").withStyle(ChatFormatting.GREEN)));
				return true;
			});
		}
		for (int ping : new int[]{500, 1200}) {
			frame(1, "ping " + ping, "on the Tab list, a friend's signal bars look " + (ping > 1000 ? "empty" : "low"), 0, (c, f) -> {
				Words.tab(c, f, ping, null, 1200);
				return true;
			});
		}
		frame(2, "tab swap", "two names in the Tab list are swapped", 0, (c, f) -> {
			Words.tab(c, f, 20, Component.literal(c.p.getScoreboardName()), 1200);
			Words.tab(c, c.p, 20, Component.literal(f.getScoreboardName()), 1200);
			return true;
		});
		frame(3, "lookalike far", "a friend stands in the distance, watching, though they're somewhere else", 0, (c, f) -> {
			Vec3 at = c.sees(f) ? null : c.standing(0, 50, 22, 32);
			return at != null && Fx.ghost(c, Fx.mob("mannequin"), at, 300, 16, true, e -> Fx.lookLike(e, f)) != null;
		});
		frame(4, "lookalike near", "a friend stands right behind them until they turn round, though they're somewhere else", 0,
				(c, f) -> !c.sees(f) && Fx.lurk(c, Fx.mob("mannequin"), 6, e -> Fx.lookLike(e, f)));
		Library.add(4, Kind.BLAME, "lookalike self", "they see themselves in the distance", c -> {
			Vec3 at = c.standing(0, 50, 20, 30);
			return at != null && Fx.ghost(c, Fx.mob("mannequin"), at, 200, 15, true, e -> Fx.lookLike(e, c.p)) != null;
		});
		frame(4, "both told", "both people are told the other one is standing too close", 0, (c, f) -> {
			say(c.p, f, "you're standing too close");
			if (io.github.somethingsoff.Director.allowed(f)) {
				say(f, c.p, "you're standing too close");
			}
			return true;
		});
	}
}
