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
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.BossEvent.BossBarColor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

import static io.github.somethingsoff.pranks.Kit.*;

/**
 * Level 5, the big ones. Each is a whole scene with a beginning, a middle and a mess. Everyone nearby sees the same thing,
 * and most of them leave something behind to argue about.
 */
public final class Shows {
	private Shows() {
	}

	private static void show(String id, String text, Prank.Act act) {
		Library.add(5, Kind.CHAOS, id, text, act);
	}

	/** Open ground in front of them for a scene. */
	private static Site stage(Ctx c, int wide, int deep, int high) {
		Site s = site(c, wide, deep, high, 0, 50, 6, 13);
		Site best = s == null ? site(c, wide, deep, high, 0, 180, 5, 18) : s;
		if (best != null) {
			c.later(4, n -> gaze(n, best.mid(0, Math.min(high / 2.0, 3), 0)));
		}
		return best;
	}

	/** Whisks them into the middle of it, looking the right way. Nobody watches their own trial from across a field. */
	private static void bring(Ctx c, Site s, double x, double y, double z, boolean outwards) {
		c.later(5, n -> {
			Vec3 to = s.mid(x, y, z);
			BlockPos feet = BlockPos.containing(to);
			if (n.p.isPassenger() || n.p.isSleeping() || !n.level.getBlockState(feet.above()).getCollisionShape(n.level, feet.above()).isEmpty()
					|| !n.level.noCollision(n.p, n.p.getDimensions(n.p.getPose()).makeBoundingBox(to.add(0, 0.1, 0)))) {
				return;
			}
			dust(n, "poof", n.p.position().add(0, 1, 0), 0.4, 20);
			// Only a chest or the like. This would shut the host's prank menu too.
			if (n.p.containerMenu != n.p.inventoryMenu) {
				n.p.closeContainer();
			}
			n.p.teleportTo(n.level, to.x, to.y + 0.05, to.z, java.util.Set.of(), outwards ? s.yaw() : s.yaw() + 180, outwards ? 10 : 0, true);
			noise(n, "entity.illusioner.mirror_move", to, 1, 1);
			dust(n, "poof", to.add(0, 1, 0), 0.4, 20);
		});
	}

	/** They're outside, with nothing overhead for things to come down through. */
	private static boolean open(Ctx c) {
		return sky(c, c.p.blockPosition().above(2));
	}

	/** Everyone close gets hurt and thrown clear of it. */
	private static void blast(Ctx c, Vec3 at, double range, double much, double up, String how) {
		for (ServerPlayer o : by(c, at, range)) {
			Vec3 way = o.position().subtract(at).multiply(1, 0, 1).normalize();
			Safe.fall(o, 200);
			hurt(o, much, how);
			Fx.shove(o, way.x * 0.9, up, way.z * 0.9);
		}
	}

	private static int stat(Ctx c, String which) {
		return c.p.getStats().getValue(Stats.CUSTOM.get(net.minecraft.core.registries.BuiltInRegistries.CUSTOM_STAT.getValue(net.minecraft.resources.Identifier.parse(which))));
	}

	public static void add() {
		fromAbove();
		people();
		games();
		gerald();
		breakdowns();
	}

	private static void fromAbove() {
		show("the foot", "a gigantic bare foot comes down out of the sky. it leaves a real footprint", c -> {
			if (!open(c)) {
				return false;
			}
			Vec3 at = c.floor(c.offset(0, 6, 0));
			if (at == null) {
				return false;
			}
			tune(c, "trumpet", "6:4 11:4 10:4 11:4 13:10", c.p.position(), 1.5);
			Prop foot = prop(c, at.add(0, 45, 0), c.p.getYRot(), 1.3f, "p=pink_terracotta w=white_terracotta n=pink_concrete",
					".ppp./.ppp./.ppp./.ppp./ppppp/ppppp/n.n.n", ".ppp./.ppp./.ppp./.ppp./.ppp./...../.....", ".ppp./.ppp./.ppp./...../...../...../.....", ".ppp./.ppp./.ppp./...../...../...../.....",
					".ppp./.ppp./.ppp./...../...../...../.....", ".www./.www./.www./...../...../...../.....", ".www./.www./.www./...../...../...../.....");
			c.later(26, n -> foot.glide(at, n.p.getYRot(), 7));
			c.later(34, n -> {
				boom(n, at);
				blast(n, at, 9, 6, 0.9, "falling_block");
				title(n, "SPLAT", "", 30, ChatFormatting.RED);
				for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(at).offset(-2, -1, -3), BlockPos.containing(at).offset(2, -1, 3))) {
					if (Real.free(n.level, pos.above())) {
						Real.swap(n, pos.immutable(), state(n.rnd.nextInt(3) == 0 ? "gravel" : "coarse_dirt"));
					}
				}
			});
			for (int i = 0; i < 3; i++) {
				c.later(60 + i * 8, n -> noise(n, "block.slime_block.step", at, 2, 0.5));
				double side = i % 2 == 0 ? 0.6 : -0.6;
				c.later(60 + i * 8, n -> foot.glide(at.add(side, 0, 0), foot.parts().isEmpty() ? 0 : foot.parts().getFirst().getYRot(), 6));
			}
			c.later(95, n -> foot.glide(at.add(0, 50, 0), 0, 20));
			gone(c, 120, foot);
			return true;
		});
		show("the abduction", "a flying saucer beams up a cow, thinks about it, and gives it back. there's a real crop circle", c -> {
			Vec3 at = open(c) ? c.standing(0, 40, 9, 14) : null;
			if (at == null) {
				return false;
			}
			Prop ship = prop(c, at.add(-30, 26, 0), 0, 1, "i=light_gray_concrete g=lime_stained_glass l=sea_lantern", "...lll.../..iiiii../.iiiiiii./liiiiiiil/liiiiiiil/liiiiiiil/.iiiiiii./..iiiii../...lll...",
					"........./........./...ggg.../..ggggg../..ggggg../..ggggg../...ggg.../........./.........");
			Mob cow = extra(c, "cow", at, c.p.position(), "Susan");
			if (cow == null) {
				ship.gone();
				return false;
			}
			for (int i = 0; i < 12; i++) {
				c.later(1 + i * 14, n -> noise(n, "block.beacon.ambient", ship.at(), 4, 1.8));
			}
			c.later(3, n -> ship.glide(at.add(0, 9, 0), 180, 40));
			c.later(20, n -> gaze(n, at.add(0, 7, 0)));
			c.later(70, n -> gaze(n, at.add(0, 5, 0)));
			c.repeat(2, 200, n -> {
				if (ship.at().distanceTo(at.add(0, 9, 0)) < 1) {
					for (int y = 0; y < 9; y += 2) {
						n.level.sendParticles(Fx.particle("happy_villager"), at.x, at.y + y, at.z, 3, 0.7, 0.6, 0.7, 0);
					}
				}
				return true;
			});
			c.repeat(1, 130, n -> {
				if (ship.at().distanceTo(at.add(0, 9, 0)) < 1 && cow.getY() < at.y + 8.4) {
					cow.setPos(cow.getX(), cow.getY() + 0.1, cow.getZ());
					cow.setYRot(cow.getYRot() + 14);
					cow.setYBodyRot(cow.getYRot());
				}
				return true;
			});
			lines(c, cow, "entity.cow.ambient", 60, 40, "um|excuse me");
			c.later(140, n -> {
				cow.setInvisible(true);
				noises(n, ship.at(), 3, "block.piston.contract@1~1 entity.villager.trade@14~2 entity.villager.no@30~2 entity.villager.no@38~2 block.piston.extend@50~1");
			});
			c.later(200, n -> {
				cow.setInvisible(false);
				cow.setNoAi(false);
				call(cow, "Susan (returned, 1 star)");
				noise(n, "entity.cow.hurt", cow.position(), 2, 1);
			});
			c.later(222, n -> {
				ship.glide(at.add(60, 60, 30), 720, 14);
				noise(n, "entity.firework_rocket.launch", at, 4, 0.5);
				for (int a = 0; a < 360; a += 12) {
					for (double r : new double[]{3, 5}) {
						Vec3 spot = n.floor(at.add(Math.cos(Math.toRadians(a)) * r, 0, Math.sin(Math.toRadians(a)) * r));
						if (spot != null && (r == 3 || a % 90 < 40)) {
							Real.swap(n, BlockPos.containing(spot).below(), Blocks.HAY_BLOCK.defaultBlockState());
						}
					}
				}
			});
			gone(c, 245, ship);
			gone(c, 700, cow);
			return true;
		});
		show("the anvil", "a whistle, a shadow that keeps growing, and an anvil the size of a house. somebody has left a sorry note", c -> {
			if (!open(c)) {
				return false;
			}
			Vec3 at = c.p.position();
			for (int i = 0; i < 16; i++) {
				float pitch = 2 - i * 0.09f;
				c.later(1 + i * 3, n -> noise(n, "block.note_block.flute", at.add(0, 6, 0), 2, pitch));
				int size = i;
				c.later(1 + i * 3, n -> n.level.sendParticles(Fx.particle("smoke"), at.x, at.y + 0.1, at.z, 8 + size * 2, size * 0.13, 0, size * 0.13, 0));
			}
			Prop anvil = prop(c, at.add(0, 58, 0), 0, 4, "a=anvil", "a");
			c.later(24, n -> gaze(n, n.p.getEyePosition().add(n.p.getLookAngle().scale(0.5)).add(0, 20, 0)));
			c.later(38, n -> anvil.glide(at, 0, 10));
			c.later(54, n -> gaze(n, n.offset(0, 8, 0)));
			c.later(49, n -> {
				boom(n, at);
				noise(n, "block.anvil.land", at, 4, 0.5);
				crumbs(n, state("dirt"), at, 2, 80);
				blast(n, at, 6, 8, 1.1, "falling_anvil");
				title(n, "", "ACME Ltd. accepts no responsibility", 50);
			});
			c.later(130, n -> {
				anvil.gone();
				dust(n, "poof", at.add(0, 1.5, 0), 1.5, 40);
				Vec3 floor = n.floor(at);
				if (floor != null) {
					sign(n, BlockPos.containing(floor), "oak", "sorry|wrong person||");
				}
			});
			gone(c, 135, anvil);
			return true;
		});
		show("the meteor", "a burning rock crosses the sky and lands next to them. real crater. there's an egg in the middle", c -> {
			Site s = open(c) ? stage(c, 7, 7, 3) : null;
			if (s == null) {
				return false;
			}
			Vec3 at = s.mid(0, 0, -3), from = at.add(38, 60, -30);
			Prop rock = prop(c, from, 0, 1.2f, "m=magma_block b=blackstone", ".m./mbm/.m.", "mbm/bbb/mbm", ".m./mbm/.m.");
			title(c, "", "that doesn't look right", 40);
			c.later(1, n -> gaze(n, from));
			c.later(16, n -> gaze(n, from.lerp(at, 0.7)));
			c.later(32, n -> gaze(n, at.add(0, 1, 0)));
			c.later(4, n -> rock.glide(at, 180, 36));
			for (int i = 0; i < 18; i++) {
				Vec3 way = from.lerp(at, i / 18.0);
				c.later(4 + i * 2, n -> {
					n.level.sendParticles(Fx.particle("flame"), way.x, way.y, way.z, 14, 0.8, 0.8, 0.8, 0.02);
					n.level.sendParticles(Fx.particle("large_smoke"), way.x, way.y + 1, way.z, 6, 0.8, 0.8, 0.8, 0.02);
					noise(n, "entity.blaze.shoot", way, 4, 0.5);
				});
			}
			c.later(41, n -> {
				rock.gone();
				boom(n, at);
				blast(n, at, 9, 6, 1, "explosion");
				for (int x = -3; x <= 3; x++) {
					for (int z = -6; z <= 0; z++) {
						double far = Math.sqrt(x * x + (z + 3) * (z + 3));
						for (int y = 0; y > (far < 1.5 ? -3 : far < 2.6 ? -2 : far < 3.4 ? -1 : 0); y--) {
							Real.swap(n, s.at(x, y - 1, z), Blocks.AIR.defaultBlockState());
							Real.swap(n, s.at(x, y - 2, z), state(n.rnd.nextInt(3) == 0 ? "magma_block" : "blackstone"));
						}
					}
				}
				Real.swap(n, s.at(0, -4, -3), state("blackstone"));
				drop(n, at.add(0, -1, 0), item("egg", "Space Egg", "still warm", "do not let it hatch"), new Vec3(0, 0.6, 0));
			});
			gone(c, 45, rock);
			return true;
		});
		show("cow rain", "it starts raining cows. they moo all the way down", c -> {
			if (!open(c)) {
				return false;
			}
			title(c, "WEATHER WARNING", "scattered cows, heavy at times", 50, ChatFormatting.YELLOW);
			c.later(18, n -> gaze(n, n.offset(0, 7, 14)));
			c.later(48, n -> gaze(n, n.offset(0, 7, 0)));
			for (int i = 0; i < 20; i++) {
				int number = i;
				c.later(24 + i * 9, n -> {
					// Mostly where they're looking, or they'd miss it.
					Vec3 over = number == 0 ? n.offset(0, 7, 24) : n.offset(n.between(-75, 75), 3 + n.rnd.nextDouble() * 9, 26);
					Mob cow = actor(n, n.rnd.nextInt(6) == 0 ? "mooshroom" : "cow", over, e -> {
					});
					if (cow == null) {
						return;
					}
					noise(n, "entity.cow.ambient", over.add(0, -14, 0), 3, 0.7);
					n.repeat(1, 90, m -> {
						if (!cow.onGround()) {
							return !cow.isRemoved();
						}
						noise(m, "entity.cow.hurt", cow.position(), 1.6, 1.2);
						crumbs(m, m.level.getBlockState(cow.blockPosition().below()), cow.position(), 0.8, 25);
						blast(m, cow.position(), 2.6, 4, 0.6, "falling_block");
						m.later(60, k -> go(cow, cow.position().add(6, 0, 3), 1));
						return false;
					});
					gone(n, 560, cow);
				});
			}
			return true;
		});
		show("air drop", "a supply crate parachutes down, very politely, onto their head. what's inside is real", c -> {
			Site s = open(c) ? stage(c, 1, 1, 3) : null;
			if (s == null) {
				return false;
			}
			Vec3 at = s.mid(0, 0, 0);
			Prop crate = prop(c, at.add(0, 34, 0), 0, 1, "b=barrel w=white_wool r=red_wool", "...../...../..b../...../.....", "...../...../...../...../.....", "...../...../...../...../.....", ".rwr./rwrwr/wrwrw/rwrwr/.rwr.");
			hint(c, "\"Supplies inbound. Please stand directly underneath.\"");
			for (int i = 0; i < 5; i++) {
				int step = i;
				c.later(2 + i * 26, n -> {
					if (step < 4) {
						gaze(n, at.add(0, 34 - (step + 1) * 6.8, 0));
					}
					crate.glide(at.add(Math.sin(step) * 1.5, 34 - (step + 1) * 6.8, Math.cos(step)), step * 25, 26);
					noise(n, "item.elytra.flying", crate.at(), 1, 1.6);
				});
			}
			c.later(136, n -> gaze(n, at.add(0, 0.5, 0)));
			c.later(134, n -> {
				crate.gone();
				blast(n, at, 2.5, 4, 0.5, "falling_block");
				noises(n, at, 2, "block.wood.break@1~0.6 entity.chicken.ambient@16~1");
				if (put(n, s, 0, 0, 0, "barrel[facing=up]")) {
					fill(n, s.base(), item("golden_carrot", 5), item("firework_rocket", 8), item("egg", 16), item("cake", 1), item("paper", "Packing Slip", "1x supplies", "15x eggs (please ignore)"));
				}
			});
			gone(c, 140, crate);
			return true;
		});
		show("banner plane", "a little plane flies over towing a banner about them, runs out of fuel, and drops its passengers", c -> {
			if (!open(c)) {
				return false;
			}
			Vec3 from = c.offset(-80, 48, 15), to = c.offset(80, 48, 13);
			float yaw = (float) Math.toDegrees(Math.atan2(-(to.x - from.x), to.z - from.z));
			Prop plane = prop(c, from, yaw, 1, "r=red_concrete w=white_concrete g=light_blue_stained_glass p=dark_oak_planks", "...w.../...w.../...r.../rrrrrrr/rrrrrrr/...r.../..ppp..", "...r.../......./......./...g.../......./......./.......");
			String message = c.any(List.of(name(c).toUpperCase() + " STILL SLEEPS WITH THE LIGHT ON", "HAS ANYONE SEEN " + name(c).toUpperCase() + "'S DIGNITY", "HAPPY BIRTHDAY " + name(c).toUpperCase() + " (IT ISN'T)"));
			Vec3 back = from.subtract(to).normalize().scale(16);
			var banner = words(c, from.add(back), t(message, ChatFormatting.BOLD, ChatFormatting.YELLOW), 4);
			for (int i = 1; i <= 10; i++) {
				Vec3 at = from.lerp(to, i / 10.0);
				c.later(2 + (i - 1) * 24, n -> {
					plane.glide(at, yaw, 24);
					gaze(n, at);
					noise(n, "entity.minecart.riding", at, 3, 1.9);
					if (banner != null) {
						banner.setPosRotInterpolationDuration(24);
						banner.setPos(at.add(back));
					}
				});
			}
			for (int i = 0; i < 5; i++) {
				c.later(100 + i * 9, n -> {
					Mob hen = actor(n, "chicken", plane.at().add(0, -1, 0), e -> wear(e, EquipmentSlot.HEAD, "leather_helmet"));
					if (hen != null) {
						noise(n, "entity.chicken.hurt", hen.position(), 2, 1);
					}
				});
			}
			c.later(236, n -> noises(n, n.p.position().add(0, 6, 0), 2, "block.fire.extinguish@1~0.5 entity.villager.hurt@12~1 entity.generic.explode@50~1.3"));
			gone(c, 246, plane);
			gone(c, 246, banner);
			return true;
		});
		show("the tornado", "a real tornado picks them up, spins them round with the scenery, and spits them out", c -> {
			if (!open(c)) {
				return false;
			}
			List<Prop> bits = new ArrayList<>();
			String[] junk = {"grass_block", "oak_log", "hay_block", "chest", "oak_leaves", "melon", "red_bed[part=foot]", "bookshelf", "cake", "barrel", "dirt", "note_block"};
			Vec3 from = c.offset(20, 24, 0);
			for (String j : junk) {
				bits.add(prop(c, from, 0, 0.8f, "j=" + j, "j"));
			}
			title(c, "", "a bit breezy", 40);
			c.later(8, n -> gaze(n, from.add(0, 4, 0)));
			Vec3[] eye = {from};
			int[] time = {0};
			c.repeat(4, 420, n -> {
				int now = time[0]++;
				Vec3 way = n.p.position().subtract(eye[0]).multiply(1, 0, 1);
				if (way.length() > 1.2 && now < 60) {
					eye[0] = eye[0].add(way.normalize().scale(0.9));
				}
				Vec3 floor = n.floor(new Vec3(eye[0].x, n.p.getY(), eye[0].z));
				double ground = floor == null ? eye[0].y : floor.y;
				eye[0] = new Vec3(eye[0].x, ground, eye[0].z);
				for (int i = 0; i < bits.size(); i++) {
					double turn = now * 0.55 + i * 1.9, high = 0.6 + (i * 1.1 + now * 0.12) % 11, wide = 1.2 + high * 0.38;
					bits.get(i).glide(eye[0].add(Math.cos(turn) * wide, high, Math.sin(turn) * wide), now * 40, 5);
				}
				for (int y = 0; y < 12; y += 2) {
					n.level.sendParticles(Fx.particle("cloud"), eye[0].x, eye[0].y + y, eye[0].z, 5, 0.5 + y * 0.18, 0.4, 0.5 + y * 0.18, 0.01);
				}
				if (now % 6 == 0) {
					noise(n, "item.elytra.flying", eye[0], 1.6, 0.6);
				}
				if (way.length() < 3 && now < 90) {
					Safe.fall(n.p, 300);
					Fx.look(n.p, n.p.getYRot() + 55, 0);
					n.p.setDeltaMovement(-way.z * 0.12, n.p.getY() > ground + 8 ? -0.05 : 0.38, way.x * 0.12);
					Fx.send(n.p, new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(n.p));
				}
				if (now == 90) {
					Vec3 out = Vec3.directionFromRotation(-30, n.rnd.nextInt(360)).scale(1.2);
					n.p.setDeltaMovement(out);
					Fx.send(n.p, new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(n.p));
					noise(n, "entity.player.burp", n.p.position(), 2, 0.5);
					hurt(n, 4, "generic");
				}
				return true;
			});
			c.undo(425, n -> bits.forEach(Prop::gone));
			return true;
		});
	}

	private static void people() {
		show("the trial", "they're put on trial in front of a chicken judge and a jury of livestock. the charges are real numbers. guilty", c -> {
			Site s = stage(c, 9, 6, 5);
			if (s == null) {
				return false;
			}
			build(c, s, "d=dark_oak_planks s=dark_oak_slab f=dark_oak_fence r=red_carpet", "...ddd.../........./........./f.......f/f.......f/fff...fff", "...sds.../........./........./........./........./.........");
			sign(c, s, -4, 1, 0, "dark_oak", "ROYAL COURT|OF CHICKEN|no refunds|no laughing");
			Entity judge = extra(c, "chicken", s.mid(0, 2, -5), c.p.position(), "Judge Gerald");
			if (judge == null) {
				return false;
			}
			size(judge, 1.8);
			List<Entity> jury = new ArrayList<>();
			String[] kinds = {"cow", "pig", "sheep", "villager", "goat"};
			for (int i = 0; i < 5; i++) {
				jury.add(extra(c, kinds[i], s.mid(i < 3 ? -3 : 3, 0, i < 3 ? -4 + i * 1.6 : -3.6 + (i - 3) * 1.8), s.mid(0, 0, -1), null));
			}
			bring(c, s, 0, 0, -0.6, false);
			int jumps = stat(c, "jump"), deaths = stat(c, "deaths");
			noises(c, judge.position(), 2, "block.wood.hit@1~0.6 block.wood.hit@8~0.6 block.wood.hit@15~0.6");
			title(c, "ORDER! ORDER!", "The Court v. " + name(c), 50, ChatFormatting.GOLD);
			int over = lines(c, judge, "entity.chicken.ambient", 60, 62, "How do you plead?|Silence! That's " + jumps + " counts of jumping.|And " + deaths + " counts of dying in public.|One count of being near a sheep.|Has the jury reached a verdict?");
			c.later(over, n -> {
				jury.forEach(j -> say(n, j, "GUILTY", 70));
				noises(n, s.mid(0, 1, -3), 2, "entity.cow.ambient@1~1 entity.pig.ambient@4~1 entity.sheep.ambient@7~1 entity.villager.no@10~1 entity.goat.screaming.ambient@16~1");
				title(n, "GUILTY", "Sentence: 1 bonk", 50, ChatFormatting.RED);
			});
			c.later(over + 60, n -> {
				var hammer = prop(n, n.p.position().add(0, 9, 0), n.p.getYRot(), 1, "w=stripped_oak_log[axis=x] h=oak_fence", "www/www", ".h./...", ".h./...");
				n.later(3, m -> hammer.glide(m.p.position().add(0, 1.8, 0), m.p.getYRot(), 5));
				n.later(9, m -> {
					noise(m, "block.anvil.land", m.p.position(), 2, 0.7);
					hurt(m, 5, "generic");
					Fx.stat(m, Attributes.SCALE, -0.6, Operation.ADD_VALUE, 400);
					sign(m, BlockPos.containing(s.mid(1, 0, -3)), "dark_oak", name(m) + "|was found|GUILTY|of everything");
				});
				gone(n, 40, hammer);
				lines(n, judge, "entity.chicken.ambient", 40, 60, "Next!");
			});
			gone(c, over + 180, judge);
			jury.forEach(j -> gone(c, over + 180, j));
			return true;
		});
		show("the wedding", "surprise, it's their wedding. the other half is a pig. there's cake, and it's real", c -> {
			Site s = stage(c, 7, 7, 5);
			if (s == null) {
				return false;
			}
			build(c, s, "f=birch_fence l=azalea_leaves[persistent=true] p=pink_petals w=white_carpet b=birch_stairs[facing=south] c=cake", ".f...f./.....c./...w.../...w.../bb.w.bb/...w.../bb.w.bb", ".f...f.", ".f...f.", ".lllll.");
			Entity priest = extra(c, "villager", s.mid(0, 0, -6), c.p.position(), "The Vicar");
			Entity bride = extra(c, "pig", s.mid(1, 0.06, -5), c.p.position(), "Beatrice");
			if (bride == null) {
				return false;
			}
			wear(bride, EquipmentSlot.HEAD, "white_banner");
			String[] guests = {"cow", "chicken", "sheep", "villager", "llama", "goat"};
			List<Entity> all = new ArrayList<>(List.of(priest, bride));
			for (int i = 0; i < 6; i++) {
				all.add(extra(c, guests[i], s.mid(new double[]{-3, -2, 2, 3}[i % 4], 0.5, i < 4 ? -2 : 0), s.mid(0, 0, -6), null));
			}
			bring(c, s, -0.4, 0, -3, false);
			int when = tune(c, "harp", "6:10 11:7 11:3 11:16 6:10 13:7 10:3 11:16", s.mid(0, 1, -5), 2);
			int over = lines(c, priest, "entity.villager.ambient", when, 62, "Dearly beloved...|...do you, " + name(c) + ", take Beatrice?|They nodded! We all saw it!|You may now kiss the pig.");
			c.later(over, n -> {
				title(n, "JUST MARRIED", name(n) + " & Beatrice", 60, ChatFormatting.LIGHT_PURPLE);
				noises(n, bride.position(), 2, "entity.pig.ambient@1~1 entity.villager.celebrate@10~1 entity.cow.ambient@20~1 block.bell.use@30~1 block.bell.use@44~1 block.bell.use@58~1");
				dust(n, "heart", bride.position().add(0, 1.2, 0), 0.6, 16);
				party(n, s.mid(0, 4, -4), 8);
				sign(n, s, 3, 0, -5, "birch", "JUST MARRIED|" + name(n) + "|+ a pig|no gifts please");
				Mob pig = stay(n, "pig", bride.position(), e -> call(e, "Beatrice (your wife)"));
				bride.discard();
				if (pig != null) {
					Three.follow(n, pig, 12000, 2.5);
				}
			});
			all.forEach(e -> gone(c, over + 200, e));
			return true;
		});
		show("house party", "a disco lands on the lawn with a real dance floor. then the police turn up", c -> {
			Site s = stage(c, 7, 7, 4);
			if (s == null) {
				return false;
			}
			s.level(c, 7, 7);
			String[] tiles = {"magenta", "lime", "light_blue", "yellow", "orange", "purple"};
			for (int x = -2; x <= 2; x++) {
				for (int z = -5; z <= -1; z++) {
					Real.swap(c, s.at(x, -1, z), state(tiles[c.rnd.nextInt(6)] + "_concrete"));
				}
			}
			put(c, s, 0, 0, -6, "jukebox");
			put(c, s, -1, 0, -6, "note_block");
			put(c, s, 1, 0, -6, "note_block");
			List<Entity> dancers = new ArrayList<>();
			String[] who = {"villager", "pig", "creeper", "sheep", "villager", "cow", "enderman", "goat"};
			for (int i = 0; i < 8; i++) {
				Entity e = extra(c, who[i], s.mid(-2 + (i % 3) * 2, 0, -5 + i / 3 * 2), c.p.position(), i == 0 ? "DJ Brian" : null);
				if (e != null) {
					dancers.add(e);
				}
			}
			bring(c, s, 0, 0, 1.4, false);
			int[] beat = {0};
			int[] bass = {6, 6, 9, 6, 11, 6, 13, 11};
			c.repeat(5, 480, n -> {
				int b = beat[0]++;
				Vec3 at = s.mid(0, 0.5, -6);
				if (b % 2 == 0) {
					noise(n, "block.note_block.basedrum", at, 2, 0.8);
				} else {
					noise(n, "block.note_block.hat", at, 1.4, 1.4);
				}
				noise(n, "block.note_block.bit", at, 1.4, Math.pow(2, (bass[b % 8] - 12) / 12.0));
				for (int i = 0; i < dancers.size(); i++) {
					Entity e = dancers.get(i);
					e.setYRot(e.getYRot() + (i % 2 == 0 ? 45 : -45));
					e.setYHeadRot(e.getYRot());
					e.setYBodyRot(e.getYRot());
					e.setPos(e.getX(), s.base().getY() + (b + i) % 2 * 0.35, e.getZ());
				}
				if (b % 2 == 0) {
					n.level.sendParticles(Fx.particle("note"), at.x, at.y + 1, at.z, 4, 2, 0.5, 2, 1);
					Real.swap(n, s.at(n.between(-2, 2), -1, n.between(-5, -1)), state(tiles[b / 2 % 6] + "_concrete"));
				}
				return true;
			});
			c.later(330, n -> {
				Mob police = actor(n, "iron_golem", n.standing(180, 60, 7, 11) instanceof Vec3 v ? v : s.mid(3, 0, 0), e -> call(e, "The Police"));
				for (int i = 0; i < 10; i++) {
					boolean high = i % 2 == 0;
					n.later(1 + i * 10, m -> noise(m, "block.note_block.bell", s.mid(0, 1, 0), 2.4, high ? 1.4 : 1));
				}
				if (police != null) {
					go(police, s.mid(0, 0, -3), 1.2);
					n.later(30, m -> gaze(m, police.getEyePosition()));
					lines(n, police, "entity.iron_golem.step", 50, 50, "Alright, party's over.|Whose house is this?|Oh, it's " + name(n) + "'s house.");
					n.later(210, m -> {
						turn(police, m.p.getEyePosition());
						noise(m, "entity.iron_golem.attack", m.p.position(), 2, 1);
						if (police.distanceTo(m.p) < 14) {
							hurt(m, 5, "generic");
							Fx.shove(m.p, 0, 1.2, 0);
						}
						hint(m, "You have been fined for: noise");
					});
					gone(n, 300, police);
				}
			});
			dancers.forEach(e -> gone(c, 490, e));
			return true;
		});
		show("the musical", "a stage goes up, the curtain rises, and it's a musical about them. the words use their real numbers", c -> {
			Site s = stage(c, 9, 4, 6);
			if (s == null) {
				return false;
			}
			build(c, s, "s=spruce_planks r=red_wool l=sea_lantern", "sssssssss/sssssssss/sssssssss/l.l.l.l.l", "rrrrrrrrr/r.......r/........./.........", "rrrrrrrrr/r.......r/........./.........", "rrrrrrrrr/r.......r/........./.........", "rrrrrrrrr/rrrrrrrrr/........./.........");
			List<Entity> cast = new ArrayList<>();
			String[] who = {"villager", "chicken", "villager", "pig", "villager"};
			for (int i = 0; i < 5; i++) {
				Entity e = extra(c, who[i], s.mid(-3 + i * 1.5, 1, -1.6), c.p.position(), null);
				if (e == null) {
					return false;
				}
				cast.add(e);
			}
			bring(c, s, 0, 0, 3.5, false);
			title(c, name(c).toUpperCase(), "THE MUSICAL", 60, ChatFormatting.GOLD);
			String[] song = {"Ohhh, " + name(c) + "...", "...jumped " + stat(c, "jump") + " times!", "And died, and died, and died!", "(" + stat(c, "deaths") + " times!)", "They walked " + stat(c, "walk_one_cm") / 100 + " blocks", "to get to... HERE!", "JAZZ HANDS!"};
			String[] tunes = {"6:6 10:6 13:6 18:12", "18:4 17:4 15:4 13:4 15:12", "13:4 11:4 10:4 11:4 10:4 8:10", "6:8 6:8", "6:5 8:5 10:5 11:5 13:10", "15:5 17:5 18:5 22:14", "18:5 18:5 20:5 22:5 25:18"};
			int when = 70;
			for (int i = 0; i < song.length; i++) {
				int line = i;
				c.later(when, n -> {
					tune(n, "pling", tunes[line], s.mid(0, 2, -1), 2);
					title(n, "", "\u266a " + song[line] + " \u266a", 42);
					say(n, cast.get(line % 5), song[line], 46);
				});
				when += 50;
			}
			int over = when;
			c.repeat(6, over, n -> {
				for (int i = 0; i < cast.size(); i++) {
					Entity e = cast.get(i);
					boolean up = (n.server.getTickCount() / 6 + i) % 2 == 0;
					e.setPos(e.getX(), s.base().getY() + 1 + (up ? 0.4 : 0), e.getZ());
				}
				return true;
			});
			c.later(over, n -> {
				party(n, s.mid(0, 6, -2), 8);
				noises(n, s.mid(0, 2, 0), 2, "entity.villager.celebrate@1~1 entity.villager.celebrate@6~1.2 entity.chicken.ambient@14~1");
				for (int i = 0; i < 6; i++) {
					n.later(20 + i * 5, m -> toss(m, s.mid(0, 2, 0), item(m.any(List.of("poppy", "rose_bush", "dandelion", "rotten_flesh")), 1)));
				}
				sign(n, BlockPos.containing(s.mid(4, 0, 1)), "crimson", "TONIGHT ONLY|" + name(n) + "|THE MUSICAL|\u2605 \u2606 \u2606 \u2606 \u2606");
			});
			cast.forEach(e -> gone(c, over + 100, e));
			return true;
		});
		show("breaking news", "a news crew turns up to report live on whatever they're doing, which is nothing", c -> {
			Vec3 at = c.standing(0, 35, 5, 8);
			Entity host = at == null ? null : extra(c, "villager", at, c.p.position(), "Chip Dale, News 5");
			if (host == null) {
				return false;
			}
			Vec3 side = at.add(c.p.position().subtract(at).normalize().yRot(1).scale(2.5));
			Entity camera = extra(c, "pillager", c.floor(side) == null ? at : c.floor(side), at, "camera 2");
			wear(camera == null ? host : camera, EquipmentSlot.HEAD, "observer");
			String[] ticker = {"BREAKING: " + name(c) + " STANDS IN FIELD", "EXPERTS: \"IT'S JUST A PERSON\"", "CHICKEN DENIES EVERYTHING", "MORE ON THIS AT 11"};
			var bar = bar(c, "\u25cf LIVE  " + ticker[0], 1, BossBarColor.RED, 420);
			for (int i = 1; i < 4; i++) {
				int line = i;
				c.later(i * 100, n -> bar.setName(t("\u25cf LIVE  " + ticker[line])));
			}
			tune(c, "bit", "13:3 13:3 13:3 18:8 13:3 13:3 18:12", at, 2);
			int blocks = stat(c, "walk_one_cm") / 100;
			lines(c, host, "entity.villager.ambient", 45, 72, "I'm here with local disaster " + name(c) + ".|After " + blocks + " blocks of walking, they've arrived... here.|Do you regret anything? No? Terrifying.|Back to you, Gerald.");
			c.repeat(30, 330, n -> {
				turn(host, n.p.getEyePosition());
				if (camera != null) {
					turn(camera, n.p.getEyePosition());
					dust(n, "end_rod", camera.getEyePosition(), 0.15, 5);
					noise(n, "block.note_block.snare", camera.position(), 1, 2);
				}
				return true;
			});
			c.later(340, n -> {
				Mob cow = actor(n, "ravager", at.add(at.subtract(n.p.position()).normalize().scale(9)), e -> call(e, "sports section"));
				if (cow != null) {
					go(cow, n.p.position(), 1.7);
					n.repeat(2, 70, m -> {
						if (cow.distanceTo(m.p) < 3) {
							noise(m, "entity.ravager.roar", cow.position(), 2, 1.3);
							blast(m, cow.position(), 4, 5, 0.8, "generic");
							return false;
						}
						return true;
					});
					gone(n, 90, cow);
				}
			});
			gone(c, 430, host, camera);
			return true;
		});
		show("extended warranty", "zombies in suits surround them. they've been trying to reach them about their bed's extended warranty", c -> {
			List<Mob> all = new ArrayList<>();
			for (int i = 0; i < 9; i++) {
				Vec3 at = c.standing(i * 40, 12, 9, 13);
				Mob e = at == null ? null : actor(c, "husk", at, m -> {
					wear(m, EquipmentSlot.CHEST, "netherite_chestplate");
					wear(m, EquipmentSlot.MAINHAND, "paper");
					m.setSilent(true);
				});
				if (e != null) {
					all.add(e);
				}
			}
			if (all.size() < 4) {
				all.forEach(Entity::discard);
				return false;
			}
			String[] pitch = {"Hello!", "Is this the bed's owner?", "It's about your warranty", "Final chance", "Do you have a minute", "It's not a scam", "Sir? Madam?", "BED. WARRANTY.", "please I have a family"};
			c.repeat(20, 560, n -> {
				for (Mob e : all) {
					if (e.distanceTo(n.p) > 2) {
						go(e, n.p.position(), 1.05);
					} else {
						turn(e, n.p.getEyePosition());
						if (n.rnd.nextInt(4) == 0) {
							e.swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
							hurt(n, 1, "generic");
							noise(n, "item.book.page_turn", e.position(), 1.4, 0.8);
						}
					}
				}
				Mob talker = n.any(all);
				say(n, talker, n.any(List.of(pitch)), 50);
				noise(n, "entity.zombie.ambient", talker.position(), 0.7, 1.5);
				return true;
			});
			c.later(565, n -> {
				all.forEach(e -> dust(n, "poof", e.position().add(0, 1, 0), 0.3, 8));
				noise(n, "entity.enderman.teleport", n.p.position(), 1, 0.8);
				for (int i = 0; i < 4; i++) {
					drop(n, n.p.position().add(0, 2, 0), item("paper", "Extended Warranty", "covers: bed", "does not cover: exploding"), new Vec3(n.rnd.nextDouble() * 0.3 - 0.15, 0.2, n.rnd.nextDouble() * 0.3 - 0.15));
				}
			});
			all.forEach(e -> gone(c, 570, e));
			return true;
		});
		show("mariachi", "a band of llamas follows them about and plays faster the faster they run", c -> {
			List<Mob> band = new ArrayList<>();
			for (int i = 0; i < 4; i++) {
				Vec3 at = c.standing(-45 + i * 30, 12, 5, 8);
				int who = i;
				Mob e = at == null ? null : actor(c, i == 3 ? "chicken" : "llama", at, m -> call(m, new String[]{"Pedro", "Pablo", "Also Pablo", "Gerald (maracas)"}[who]));
				if (e != null) {
					band.add(e);
				}
			}
			if (band.size() < 2) {
				band.forEach(Entity::discard);
				return false;
			}
			int[] tune = {6, 6, 6, 11, 15, 0, 6, 6, 6, 11, 15, 0, 11, 11, 10, 10, 8, 8, 6, 0, 6, 6, 6, 10, 13, 0, 6, 6, 6, 10, 13, 0, 13, 15, 13, 11, 10, 8, 6, 0};
			int[] next = {0};
			int[] wait = {0};
			c.repeat(1, 900, n -> {
				if (n.server.getTickCount() % 15 == 0) {
					band.forEach(e -> {
						if (e.distanceTo(n.p) > 4) {
							go(e, n.p.position(), n.p.isSprinting() ? 2.2 : 1.4);
						} else {
							turn(e, n.p.getEyePosition());
						}
					});
				}
				if (--wait[0] > 0) {
					return true;
				}
				wait[0] = n.p.isSprinting() ? 2 : n.moving() ? 4 : 8;
				int note = tune[next[0]++ % tune.length];
				Vec3 at = band.getFirst().position();
				if (note > 0) {
					noise(n, "block.note_block.guitar", at, 1.6, Math.pow(2, (note - 12) / 12.0));
					noise(n, "block.note_block.trumpet", at, 0.9, Math.pow(2, (note - 5) / 12.0));
				} else {
					noise(n, "entity.llama.spit", at, 1, 1);
				}
				if (next[0] % 4 == 0) {
					noise(n, "block.note_block.hat", at, 1, 1);
				}
				return true;
			});
			c.later(880, n -> hint(n, "Pablo is passing round a hat. You feel obliged."));
			band.forEach(e -> gone(c, 905, e));
			return true;
		});
		show("the coronation", "a real gold throne, a crown, a fanfare. they're king for about eight seconds", c -> {
			Site s = stage(c, 5, 5, 5);
			if (s == null) {
				return false;
			}
			build(c, s, "g=gold_block s=quartz_stairs[facing=north] r=red_carpet q=quartz_block b=red_wall_banner[facing=south]", ".ggg./.qqq./.sss./..r../..r..", ".ggg./...../...../...../.....", ".g.g./...../...../...../.....", ".g.g./...../...../...../.....");
			put(c, s, 0, 1, -3, "red_carpet");
			List<Entity> court = new ArrayList<>();
			for (int side : new int[]{-2, 2}) {
				Entity e = extra(c, "piglin_brute", s.mid(side, 0, -1), s.mid(0, 0, 0), "Royal Guard");
				if (e != null) {
					court.add(e);
				}
			}
			Entity herald = extra(c, "villager", s.mid(1, 0, 0), c.p.position(), "Herald");
			// Sat on the throne, like it or not.
			bring(c, s, 0, 1.1, -3, true);
			tune(c, "trumpet", "6:3 6:3 6:3 11:8 6:3 11:3 15:16", s.mid(0, 2, -2), 2);
			title(c, "ALL HAIL", "King " + name(c) + " the Adequate", 70, ChatFormatting.GOLD);
			ItemCrown.give(c);
			int over = lines(c, herald, "entity.villager.celebrate", 50, 66, "Long live " + name(c) + "!|Bringer of torches! Puncher of trees!|Wait. There's been a letter.|It says it's meant to be the chicken.");
			c.later(over, n -> {
				title(n, "BOOOO", "", 40, ChatFormatting.DARK_RED);
				court.forEach(e -> turn(e, n.p.getEyePosition()));
				noise(n, "entity.piglin_brute.angry", s.mid(0, 1, -1), 2, 1);
				if (n.p.distanceToSqr(s.mid(0, 1, -3)) < 4) {
					Vec3 out = s.mid(0, 0, 1).subtract(s.mid(0, 0, 0));
					Safe.fall(n.p, 100);
					Fx.shove(n.p, out.x * 0.9, 0.6, out.z * 0.9);
				}
				for (int i = 0; i < 9; i++) {
					n.later(4 + i * 5, m -> splat(m, s.mid(m.between(-2, 2), 2, -1), m.p));
				}
				stay(n, "chicken", s.mid(0, 1.2, -3), (Chicken e) -> {
					e.setNoAi(true);
					wear(e, EquipmentSlot.HEAD, "golden_helmet");
					call(e, "King Gerald");
					Fx.face(e, s.mid(0, 1.2, 6));
				});
				sign(n, s, 2, 0, -3, "dark_oak", "LONG LIVE|KING GERALD|the last one did|8 seconds");
			});
			court.forEach(e -> gone(c, over + 90, e));
			gone(c, over + 90, herald);
			return true;
		});
		show("paparazzi", "photographers. everywhere. flash, flash, flash", c -> {
			List<Mob> all = new ArrayList<>();
			for (int i = 0; i < 7; i++) {
				Vec3 at = c.standing(i * 51, 20, 7, 11);
				Mob e = at == null ? null : actor(c, "vindicator", at, m -> wear(m, EquipmentSlot.HEAD, "observer"));
				if (e != null) {
					e.setSilent(true);
					all.add(e);
				}
			}
			if (all.size() < 3) {
				all.forEach(Entity::discard);
				return false;
			}
			title(c, "OVER HERE!", "", 30, ChatFormatting.WHITE);
			String[] shouts = {"OVER HERE!", name(c) + "! " + name(c) + "!", "Is it true about the cow?", "Who are you wearing?", "Sign my face!", "Show us the egg!"};
			c.repeat(7, 420, n -> {
				Mob e = n.any(all);
				if (e.distanceTo(n.p) > 3.5) {
					go(e, n.p.position(), 1.4);
				}
				dust(n, "end_rod", e.getEyePosition(), 0.1, 8);
				noise(n, "block.note_block.snare", e.position(), 1.4, 2);
				if (n.rnd.nextInt(4) == 0) {
					say(n, e, n.any(List.of(shouts)), 40);
					effect(n, "blindness", 22, 0);
				}
				return true;
			});
			c.later(425, n -> hint(n, "Tomorrow's headline: \"" + name(n) + " LOOKS TIRED\""));
			all.forEach(e -> gone(c, 430, e));
			return true;
		});
		show("evil twin", "a portal opens and out steps their evil twin. it copies them, insults them, and slaps them with a fish", c -> {
			Vec3 at = c.standing(0, 30, 6, 9);
			Mannequin twin = at == null ? null : twin(c, c.p, at);
			if (twin == null) {
				return false;
			}
			String backwards = new StringBuilder(name(c)).reverse().toString();
			call(twin, backwards);
			wear(twin, EquipmentSlot.MAINHAND, "salmon");
			dust(c, "portal", at.add(0, 1, 0), 0.8, 120);
			noise(c, "block.portal.travel", at, 0.5, 1.6);
			Vec3 middle = c.p.position().lerp(at, 0.5);
			c.repeat(1, 200, n -> {
				Vec3 mirror = middle.scale(2).subtract(n.p.position());
				Vec3 floor = n.floor(mirror);
				if (floor != null) {
					twin.setPos(mirror.x, Math.max(floor.y, floor.y + n.p.getY() - middle.y), mirror.z);
				}
				twin.setYRot(n.p.getYRot() + 180);
				twin.setYHeadRot(twin.getYRot());
				twin.setYBodyRot(twin.getYRot());
				twin.setXRot(n.p.getXRot());
				twin.setPose(n.p.getPose());
				return true;
			});
			int over = lines(c, twin, "entity.player.breath", 60, 48, "Oh. You're shorter than me.|I took the good inventory.|You smell like gravel.");
			c.later(Math.max(over, 205), n -> {
				Vec3 near = n.offset(0, 1.4, 0);
				twin.setPos(near.x, n.p.getY(), near.z);
				turn(twin, n.p.getEyePosition());
				noise(n, "entity.cod.flop", near, 2, 0.7);
				noise(n, "entity.player.attack.strong", near, 2, 1);
				hurt(n, 4, "generic");
				Vec3 way = n.offset(180, 1, 0).subtract(n.p.position());
				Fx.shove(n.p, way.x * 1.1, 0.5, way.z * 1.1);
				drop(n, near.add(0, 1, 0), item("salmon", "Slapping Fish"), new Vec3(0, 0.2, 0));
			});
			c.later(over + 60, n -> {
				dust(n, "portal", twin.position().add(0, 1, 0), 0.6, 80);
				noise(n, "entity.witch.celebrate", twin.position(), 2, 1.2);
			});
			gone(c, over + 64, twin);
			return true;
		});
		show("food fight", "somebody shouts FOOD FIGHT and every villager in the world is throwing pie", c -> {
			List<Mob> all = new ArrayList<>();
			for (int i = 0; i < 6; i++) {
				Vec3 at = c.standing(i * 60, 20, 7, 10);
				Mob e = at == null ? null : extra(c, "villager", at, c.p.position(), null);
				if (e != null) {
					all.add(e);
				}
			}
			if (all.size() < 3) {
				all.forEach(Entity::discard);
				return false;
			}
			title(c, "FOOD FIGHT!", "", 35, ChatFormatting.YELLOW);
			noise(c, "entity.villager.celebrate", c.p.position(), 2, 1);
			c.repeat(7, 320, n -> {
				Mob e = n.any(all);
				var people = by(n, n.p.position(), 14);
				ServerPlayer at = people.isEmpty() ? n.p : n.any(people);
				turn(e, at.getEyePosition());
				splat(n, e.getEyePosition(), at);
				return true;
			});
			c.later(330, n -> lines(n, all.getFirst(), "entity.villager.ambient", 1, 60, "Who's cleaning this up?|...not it"));
			all.forEach(e -> gone(c, 460, e));
			return true;
		});
	}

	/** One pie, thrown at one person. It leaves a mark. */
	static void splat(Ctx c, Vec3 from, ServerPlayer at) {
		var pie = floating(c, from, 0, item(c.any(List.of("pumpkin_pie", "cake", "egg", "melon_slice", "beetroot")), 1), 0.7f);
		if (pie == null) {
			return;
		}
		noise(c, "entity.snowball.throw", from, 1, 0.8);
		pie.setPosRotInterpolationDuration(8);
		c.later(2, n -> {
			Vec3 to = at.getEyePosition();
			pie.setPos(to);
			n.later(8, m -> {
				boolean hit = at.getEyePosition().distanceTo(to) < 1.6;
				noise(m, "block.slime_block.break", to, 1.4, 1.2);
				crumbs(m, state("honey_block"), to, 0.25, 16);
				if (hit && hurt(at, 1, "thrown")) {
					Fx.nudge(at, m.between(-15, 15), at.getXRot() > 15 ? -10 : m.between(-10, 10));
				}
				pie.discard();
			});
		});
		gone(c, 14, pie);
	}

	/** A crown that only looks like it's on their head, so it never swaps with a real helmet. */
	private static final class ItemCrown {
		static void give(Ctx c) {
			for (ServerPlayer o : crowd(c)) {
				if (o != c.p) {
					Fx.fakeWear(new Ctx(o), c.p, EquipmentSlot.HEAD, item("golden_helmet", 1), 300);
				}
			}
			noise(c, "item.armor.equip_gold", c.p.position(), 1.4, 1);
		}
	}

	private static void games() {
		show("floor is lava", "THE FLOOR IS LAVA, five seconds to get off the ground. anyone still on it really burns", c -> {
			if (!c.p.onGround()) {
				return false;
			}
			title(c, "THE FLOOR IS LAVA", "get off the grass", 40, ChatFormatting.RED);
			for (int i = 0; i < 5; i++) {
				int left = 5 - i;
				c.later(40 + i * 20, n -> {
					title(n, String.valueOf(left), "", 15, ChatFormatting.GOLD);
					noise(n, "block.note_block.pling", n.p.position(), 2, 1);
				});
			}
			c.later(140, n -> {
				BlockPos at = n.p.blockPosition();
				for (ServerPlayer o : crowd(n)) {
					Ctx them = new Ctx(o);
					for (BlockPos pos : BlockPos.betweenClosed(at.offset(-6, -3, -6), at.offset(6, 1, 6))) {
						if (Real.wild(n.level.getBlockState(pos)) && n.level.getBlockState(pos.above()).canBeReplaced()) {
							Fx.fakeBlock(them, pos.immutable(), Blocks.MAGMA_BLOCK.defaultBlockState(), 160, false);
						}
					}
				}
				noise(n, "item.bucket.empty_lava", n.p.position(), 2, 0.8);
				n.repeat(10, 150, m -> {
					for (ServerPlayer o : by(m, Vec3.atCenterOf(at), 12)) {
						if (o.onGround() && Real.wild(m.level.getBlockState(o.blockPosition().below()))) {
							hurt(o, 1, "hot_floor");
							Fx.shove(o, 0, 0.42, 0);
							noise(m, "block.lava.extinguish", o.position(), 0.7, 1.4);
							m.level.sendParticles(Fx.particle("flame"), o.getX(), o.getY(), o.getZ(), 6, 0.3, 0.1, 0.3, 0.02);
						}
					}
					return true;
				});
			});
			c.later(305, n -> title(n, "", "the floor is floor again", 40));
			return true;
		});
		show("red light green light", "a huge doll turns round. anyone who moves on red gets zapped", c -> {
			Vec3 at = c.standing(0, 30, 12, 18);
			if (at == null) {
				return false;
			}
			Entity doll = extra(c, "villager", at, c.p.position(), "The Doll");
			if (doll == null) {
				return false;
			}
			size(doll, 3.4);
			title(c, "GREEN LIGHT", "come closer...", 30, ChatFormatting.GREEN);
			int when = 1;
			for (int round = 0; round < 5; round++) {
				int go = c.between(45, 80);
				c.later(when, n -> {
					turn(doll, doll.position().add(doll.position().subtract(n.p.position())).add(0, 5, 0));
					title(n, "GREEN LIGHT", "", 30, ChatFormatting.GREEN);
					tune(n, "bell", "13:6 13:6 10:6 13:6 13:6 10:6", at, 2);
				});
				c.later(when + go, n -> {
					turn(doll, n.p.getEyePosition());
					title(n, "RED LIGHT", "don't. move.", 40, ChatFormatting.RED);
					noise(n, "block.note_block.didgeridoo", at, 3, 0.6);
				});
				for (int look = 18; look < 55; look += 6) {
					c.later(when + go + look, n -> {
						for (ServerPlayer o : by(n, at, 30)) {
							if (o.getKnownMovement().horizontalDistance() > 0.03 && hurt(o, 2, "lightning_bolt")) {
								dust(n, "electric_spark", o.position().add(0, 1, 0), 0.4, 30);
								noise(n, "entity.creeper.primed", o.position(), 1.2, 2);
								Vec3 way = o.position().subtract(at).normalize();
								Fx.shove(o, way.x * 0.8, 0.4, way.z * 0.8);
							}
						}
					});
				}
				when += go + 58;
			}
			int over = when;
			c.later(over, n -> {
				title(n, "", "you all lose", 40);
				toss(n, doll.position().add(0, 3, 0), item("dead_bush", "Participation Trophy"));
			});
			gone(c, over + 30, doll);
			return true;
		});
		show("simon says", "Simon says jump. Simon says sneak. Simon is a chicken, and Simon has lightning", c -> {
			Vec3 at = c.standing(0, 30, 4, 7);
			Entity simon = at == null ? null : extra(c, "chicken", at, c.p.position(), "Simon");
			if (simon == null) {
				return false;
			}
			size(simon, 2);
			String[] say = {"Simon says JUMP", "Simon says SNEAK", "JUMP", "Simon says LOOK UP", "Simon says STAND STILL"};
			for (int i = 0; i < say.length; i++) {
				String what = say[i];
				c.later(20 + i * 75, n -> {
					title(n, what.startsWith("Simon says ") ? what.substring(11) : what, what.startsWith("Simon") ? "Simon says" : "", 35, ChatFormatting.AQUA);
					say(n, simon, what, 60);
					noise(n, "entity.chicken.ambient", at, 1.5, 0.8);
					boolean[] did = {false};
					n.repeat(1, 50, m -> {
						did[0] |= switch (what) {
							case "Simon says JUMP", "JUMP" -> !m.p.onGround();
							case "Simon says SNEAK" -> m.p.isShiftKeyDown();
							case "Simon says LOOK UP" -> m.p.getXRot() < -60;
							default -> m.moving();
						};
						return true;
					});
					n.later(54, m -> {
						boolean wanted = what.startsWith("Simon") && !what.endsWith("STILL");
						if (did[0] == wanted) {
							noise(m, "entity.experience_orb.pickup", m.p.position(), 1, 1);
							dust(m, "happy_villager", m.p.position().add(0, 2, 0), 0.4, 8);
						} else {
							lightning(m, m.p.position());
							hurt(m, 3, "lightning_bolt");
							Fx.shove(m.p, 0, 0.5, 0);
							say(m, simon, what.startsWith("Simon") ? "Simon is disappointed" : "I didn't say Simon says", 20);
						}
					});
				});
			}
			gone(c, 420, simon);
			return true;
		});
		show("wheel of misfortune", "a game show wheel spins and lands on something. whatever it says really happens", c -> {
			Vec3 at = c.offset(0, 7, 4.6), hub = c.offset(0, 7, 1.4), right = c.offset(90, 7, 1.4).subtract(c.offset(0, 0, 1.4)).normalize();
			if (!c.clear(at) || !c.clear(hub)) {
				return false;
			}
			var wheel = words(c, at, t("WHEEL OF MISFORTUNE", ChatFormatting.GOLD), 1.6f);
			if (wheel == null) {
				return false;
			}
			// One colour for each thing. Whichever is at the top is what they get.
			List<Prop> rim = new ArrayList<>();
			for (String colour : List.of("red", "orange", "yellow", "lime", "light_blue", "magenta", "white")) {
				rim.add(prop(c, hub, c.p.getYRot(), 0.9f, "a=" + colour + "_concrete", "a"));
			}
			rim.add(prop(c, hub, c.p.getYRot(), 0.8f, "a=gold_block", "a"));
			for (int i = 0; i < 7; i++) {
				double turn = i * Math.PI * 2 / 7;
				rim.get(i).glide(hub.add(right.scale(Math.sin(turn) * 1.7)).add(0, Math.cos(turn) * 1.7, 0), c.p.getYRot(), 1);
			}
			float facing = c.p.getYRot();
			c.later(1, n -> gaze(n, hub.add(0, 1, 0)));
			String[] slots = {"A NEW CAR", "TINY", "HOLIDAY (UP)", "ONE MILLION EGGS", "BEES", "LOSE A HEART", "A FREE COW"};
			int end = c.rnd.nextInt(slots.length), spins = 22 + end;
			int when = 40;
			for (int i = 0; i <= spins; i++) {
				String slot = slots[(i + slots.length * 4 - 22 % slots.length) % slots.length];
				boolean last = i == spins;
				int top = java.util.Arrays.asList(slots).indexOf(slot), pace = 2 + i / 4;
				c.later(when, n -> {
					for (int k = 0; k < 7; k++) {
						double turn = (k - top) * Math.PI * 2 / 7;
						rim.get(k).glide(hub.add(right.scale(Math.sin(turn) * 1.7)).add(0, Math.cos(turn) * 1.7, 0), facing, pace);
					}
					wheel.setText(t((last ? "\u2605 " : "") + slot + (last ? " \u2605" : ""), last ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
					noise(n, "block.note_block.hat", at, 1.4, last ? 0.6 : 1.4);
					if (last) {
						title(n, slot, "congratulations?", 45, ChatFormatting.GOLD);
						prize(n, slot);
					}
				});
				when += 2 + i / 4;
			}
			gone(c, when + 60, wheel);
			for (Prop bit : rim) {
				gone(c, when + 60, bit);
			}
			return true;
		});
		show("judges", "olympic judges sit down and score every jump they do", c -> {
			Site s = stage(c, 5, 2, 3);
			if (s == null) {
				return false;
			}
			build(c, s, "w=white_concrete s=quartz_stairs[facing=south]", ".s.s./wwwww");
			List<Entity> judges = new ArrayList<>();
			String[] who = {"villager", "chicken", "witch"};
			for (int i = 0; i < 3; i++) {
				Entity e = extra(c, who[i], s.mid(-1.6 + i * 1.6, 0.5, -1), c.p.position(), new String[]{"Judge 1", "Gerald", "Judge 3"}[i]);
				if (e != null) {
					judges.add(e);
				}
			}
			bring(c, s, 0, 0, 3.5, false);
			title(c, "JUMP!", "the judges are watching", 40, ChatFormatting.AQUA);
			double[] best = {0, -1};
			c.repeat(1, 700, n -> {
				boolean air = !n.p.onGround();
				if (air) {
					best[0] = Math.max(best[0], n.p.getY());
					best[1] = 1;
				} else if (best[1] > 0) {
					best[1] = -1;
					int total = 0;
					for (int i = 0; i < judges.size(); i++) {
						int score = i == 1 ? 0 : n.between(1, 9);
						total += score;
						say(n, judges.get(i), score + ".0", 40);
						noise(n, "block.note_block.pling", judges.get(i).position(), 1, 0.8 + score * 0.1);
					}
					hint(n, "Total: " + total + ".0  (" + (total > 13 ? "personal best!" : "the crowd looks away") + ")");
				}
				return true;
			});
			c.later(710, n -> {
				title(n, "BRONZE", "out of three", 40, ChatFormatting.GOLD);
				toss(n, s.mid(0, 2, 0), item("copper_ingot", "Bronze Medal", "event: jumping", "competitors: 1", "position: 3rd"));
			});
			judges.forEach(e -> gone(c, 760, e));
			return true;
		});
		show("pi\u00f1ata", "a pi\u00f1ata llama. hit it and real sweets fly out. hit it enough and it hits back", c -> {
			Vec3 at = c.standing(0, 30, 3, 6);
			Mob llama = at == null ? null : extra(c, "llama", at.add(0, 0.6, 0), c.p.position(), "HIT ME");
			if (llama == null) {
				return false;
			}
			wear(llama, EquipmentSlot.BODY, "pink_carpet");
			title(c, "PI\u00d1ATA!", "", 30, ChatFormatting.LIGHT_PURPLE);
			tune(c, "xylophone", "6:4 11:4 15:4 18:8", at, 2);
			c.repeat(2, 600, n -> {
				llama.setYRot(llama.getYRot() + 6);
				llama.setYBodyRot(llama.getYRot());
				return !llama.isRemoved();
			});
			int[] hits = {0};
			Triggers.arm(c, On.HIT, 9, 1, n -> {
				if (llama.isRemoved()) {
					return;
				}
				int hit = ++hits[0];
				noise(n, "entity.llama.hurt", llama.position(), 1.2, 1.3);
				crumbs(n, state(n.any(List.of("pink_wool", "yellow_wool", "lime_wool"))), llama.position().add(0, 1.2, 0), 0.4, 25);
				drop(n, llama.position().add(0, 1.4, 0), item(n.any(List.of("cookie", "sugar", "sweet_berries", "honey_bottle", "gold_nugget")), 1), new Vec3(n.rnd.nextDouble() * 0.4 - 0.2, 0.3, n.rnd.nextDouble() * 0.4 - 0.2));
				if (hit == 5) {
					say(n, llama, "ok ow", 60);
				}
				if (hit == 9) {
					say(n, llama, "MY TURN", 60);
					n.later(25, m -> {
						boom(m, llama.position());
						blast(m, llama.position(), 7, 6, 1.2, "generic");
						party(m, llama.position().add(0, 3, 0), 5);
						for (int i = 0; i < 14; i++) {
							drop(m, llama.position().add(0, 1, 0), item(m.any(List.of("cookie", "cake", "emerald", "sweet_berries")), 1), new Vec3(m.rnd.nextDouble() * 0.7 - 0.35, 0.5, m.rnd.nextDouble() * 0.7 - 0.35));
						}
						llama.discard();
					});
				}
			});
			gone(c, 610, llama);
			return true;
		});
		show("steve the ordinary cow", "BOSS FIGHT: Steve the Ordinary Cow. health bar, music, phases. he is just a cow", c -> {
			Vec3 at = c.standing(0, 30, 9, 13);
			Mob steve = at == null ? null : actor(c, "cow", at, e -> call(e, "Steve"));
			if (steve == null) {
				return false;
			}
			lightning(c, at);
			title(c, "STEVE", "the Ordinary Cow", 60, ChatFormatting.DARK_RED);
			var bar = bar(c, "Steve, the Ordinary Cow", 1, BossBarColor.RED, 1000);
			noise(c, "entity.wither.spawn", at, 2, 1.2);
			int[] left = {12};
			int[] note = {0};
			int[] bass = {6, 6, 6, 9, 6, 6, 11, 10};
			c.repeat(5, 980, n -> {
				if (steve.isRemoved()) {
					return false;
				}
				noise(n, "block.note_block.bass", steve.position(), 2, Math.pow(2, (bass[note[0] % 8] - 12) / 12.0));
				if (note[0]++ % 2 == 0) {
					noise(n, "block.note_block.basedrum", steve.position(), 1.6, 0.8);
				}
				if (note[0] % 40 > 26) {
					go(steve, n.p.position(), 2.3);
					if (steve.distanceTo(n.p) < 2) {
						noise(n, "entity.goat.ram_impact", n.p.position(), 2, 0.8);
						blast(n, steve.position(), 2.6, 3, 0.6, "generic");
					}
				} else if (note[0] % 40 == 26) {
					title(n, "", n.any(List.of("Steve is using MOO", "Steve is thinking about grass", "Steve is charging up")), 30);
					noise(n, "entity.cow.ambient", steve.position(), 3, 0.5);
				}
				return true;
			});
			Triggers.arm(c, On.HIT, 12, 1, n -> {
				if (steve.isRemoved() || left[0] <= 0) {
					return;
				}
				bar.setProgress(Math.max(0, --left[0] / 12f));
				noise(n, "entity.cow.hurt", steve.position(), 1.5, 0.9);
				if (left[0] == 6) {
					title(n, "PHASE TWO", "he is slightly bigger", 40, ChatFormatting.RED);
					size(steve, 2.2);
				} else if (left[0] == 0) {
					title(n, "STEVE IS UPSET", "you've done it now", 60, ChatFormatting.GOLD);
					say(n, steve, "I have a family", 60);
					n.later(50, m -> {
						party(m, steve.position().add(0, 3, 0), 7);
						drop(m, steve.position().add(0, 1, 0), item("leather", "Steve's Business Card", "Ordinary Cow", "weddings, parties, boss fights"), new Vec3(0, 0.4, 0));
						drop(m, steve.position().add(0, 1, 0), item("golden_apple", 1), new Vec3(0, 0.4, 0.1));
						dust(m, "poof", steve.position().add(0, 1, 0), 0.8, 30);
						steve.discard();
						bar.removeAllPlayers();
					});
				}
			});
			gone(c, 1000, steve);
			return true;
		});
	}

	private static void prize(Ctx c, String slot) {
		switch (slot) {
			case "A NEW CAR" -> {
				Vec3 at = c.floor(c.offset(0, 3, 0));
				if (at != null) {
					stay(c, "minecart", at, e -> call(e, "A New Car"));
				}
				noise(c, "entity.minecart.riding", c.p.position(), 1, 1.4);
			}
			case "TINY" -> Fx.stat(c, Attributes.SCALE, -0.8, Operation.ADD_VALUE, 700);
			case "HOLIDAY (UP)" -> {
				effect(c, "levitation", 70, 6);
				Safe.fall(c.p, 500);
			}
			case "ONE MILLION EGGS" -> {
				for (int i = 0; i < 40; i++) {
					c.later(1 + i, n -> {
						drop(n, n.p.position().add(n.rnd.nextDouble() * 4 - 2, 5, n.rnd.nextDouble() * 4 - 2), item("egg", 1), Vec3.ZERO);
						noise(n, "entity.chicken.egg", n.p.position(), 1, 1);
					});
				}
			}
			case "BEES" -> bees(c, 9);
			case "LOSE A HEART" -> {
				hurt(c, 2, "generic");
				noise(c, "entity.player.hurt", c.p.position(), 1, 1);
			}
			default -> {
				Vec3 at = c.standing(0, 60, 2, 4);
				stay(c, "cow", at == null ? c.p.position() : at, e -> call(e, "Your Prize"));
			}
		}
	}

	static void bees(Ctx c, int many) {
		List<Mob> all = new ArrayList<>();
		for (int i = 0; i < many; i++) {
			Mob bee = actor(c, "bee", c.offset(i * 40, 6, 3), e -> wear(e, EquipmentSlot.HEAD, "golden_helmet"));
			if (bee != null) {
				bee.setNoAi(true);
				all.add(bee);
			}
		}
		c.repeat(2, 320, n -> {
			for (int i = 0; i < all.size(); i++) {
				Mob bee = all.get(i);
				double turn = n.server.getTickCount() * 0.13 + i * 0.7;
				Vec3 to = n.p.getEyePosition().add(Math.cos(turn) * 1.6, Math.sin(turn * 1.7) * 0.7, Math.sin(turn) * 1.6);
				Vec3 step = to.subtract(bee.position());
				bee.setPos(bee.position().add(step.scale(Math.min(1, 0.7 / Math.max(0.1, step.length())))));
				turn(bee, n.p.getEyePosition());
			}
			if (n.server.getTickCount() % 16 < 2 && !all.isEmpty() && all.getFirst().distanceTo(n.p) < 3) {
				hurt(n, 1, "sting");
				noise(n, "entity.bee.sting", n.p.position(), 1, 1);
			}
			if (n.server.getTickCount() % 24 < 2) {
				noise(n, "entity.bee.loop_aggressive", n.p.position(), 1, 1);
			}
			return true;
		});
		all.forEach(e -> gone(c, 325, e));
	}

	private static void gerald() {
		show("GERALD RISES", "the sky goes dark, the ground shakes, and Gerald comes up out of it, thirty feet tall. he lays an egg. the egg stays", c -> {
			Site s = open(c) ? site(c, 5, 5, 7, 0, 60, 13, 20) : null;
			if (s == null) {
				return false;
			}
			Vec3 at = s.mid(0, 0, -2);
			for (ServerPlayer o : crowd(c)) {
				Ctx them = new Ctx(o);
				Fx.sky(o, (13300 - o.level().getServer().overworld().getDefaultClockTime() % 24000 + 24000) % 24000);
				them.undo(560, n -> Fx.realSky(n.p));
			}
			title(c, "HE COMES", "", 50, ChatFormatting.DARK_RED);
			for (int i = 0; i < 8; i++) {
				int step = i;
				c.later(1 + i * 14, n -> {
					noise(n, "entity.warden.heartbeat", n.p.position(), 3, 0.6);
					crumbs(n, state("dirt"), at.add(0, 0.3, 0), 2.5, 60);
					crowd(n).forEach(o -> Fx.nudge(o, n.between(-3, 3), n.between(-3, 3)));
					if (step % 3 == 2) {
						lightning(n, at.add(n.between(-8, 8), 0, n.between(-8, 8)));
					}
				});
			}
			c.later(110, n -> {
				Mob bird = extra(n, "chicken", at.add(0, -10, 0), n.p.position(), "GERALD");
				if (bird == null) {
					return;
				}
				size(bird, 13);
				var bar = bar(n, "GERALD, FIRST OF HIS NAME", 1, BossBarColor.PURPLE, 440);
				bird.setGlowingTag(true);
				gaze(n, at.add(0, 5, 0));
				n.later(50, m -> gaze(m, at.add(0, 6, 0)));
				n.repeat(1, 60, m -> {
					bird.setPos(at.x, Math.min(at.y, bird.getY() + 0.17), at.z);
					return true;
				});
				noises(n, at, 5, "entity.ender_dragon.growl@1~0.6 entity.chicken.ambient@62~0.5 entity.chicken.ambient@74~0.5");
				n.later(66, m -> title(m, "BAWK", "", 40, ChatFormatting.GOLD));
				for (int i = 0; i < 3; i++) {
					n.later(130 + i * 34, m -> {
						bird.setPos(at.x, at.y + 2.4, at.z);
						m.later(5, k -> {
							bird.setPos(at.x, at.y, at.z);
							boom(k, at);
							turn(bird, k.p.getEyePosition());
							blast(k, at, 26, 3, 0.75, "generic");
						});
					});
				}
				lines(n, bird, "entity.chicken.ambient", 240, 60, "WHO ATE MY FAMILY|...IT WAS " + name(n).toUpperCase() + ", WASN'T IT");
				n.later(370, m -> {
					noise(m, "entity.chicken.egg", at, 5, 0.5);
					title(m, "*plop*", "", 40);
					dust(m, "poof", at.add(0, 2, 0), 3, 120);
					bird.discard();
					build(m, s, "w=white_concrete b=bone_block c=cracked_stone_bricks", "...../.www./.www./.www./.....", ".www./wwwww/wwwww/wwwww/.www.", ".www./wwwww/wwwww/wwwww/.www.", ".www./wwwww/wwwww/wwwww/.www.", "...../.www./.wbw./.www./.....", "...../...../..w../...../.....");
					sign(m, BlockPos.containing(s.mid(3, 0, 1)), "pale_oak", "DO NOT HATCH|back soon||- Gerald");
				});
				gone(n, 440, bird);
			});
			return true;
		});
		show("chicken bomb", "a chicken with a lit fuse runs straight at them. everybody run", c -> {
			Vec3 at = c.standing(0, 60, 14, 20);
			Mob hen = at == null ? null : actor(c, "chicken", at, e -> wear(e, EquipmentSlot.HEAD, "tnt"));
			if (hen == null) {
				return false;
			}
			title(c, "!", "is that chicken ticking?", 35, ChatFormatting.RED);
			int[] left = {24};
			c.repeat(8, 200, n -> {
				if (hen.isRemoved()) {
					return false;
				}
				go(hen, n.p.position(), 2.1);
				call(hen, String.format("0:%02d", left[0]));
				noise(n, "block.note_block.hat", hen.position(), 2, 2 - left[0] * 0.04);
				dust(n, "smoke", hen.position().add(0, 1, 0), 0.1, 4);
				if (--left[0] > 0 && (left[0] > 14 || hen.distanceTo(n.p) > 1.8)) {
					return true;
				}
				Vec3 bang = hen.position();
				noise(n, "entity.tnt.primed", bang, 2, 1);
				n.later(14, m -> {
					boom(m, bang);
					blast(m, bang, 7, 8, 1.3, "explosion");
					for (int i = 0; i < 20; i++) {
						drop(m, bang.add(0, 0.6, 0), item(i % 5 == 0 ? "cooked_chicken" : "feather", 1), new Vec3(m.rnd.nextDouble() * 0.8 - 0.4, 0.4 + m.rnd.nextDouble() * 0.4, m.rnd.nextDouble() * 0.8 - 0.4));
					}
					hen.discard();
				});
				return false;
			});
			gone(c, 230, hen);
			return true;
		});
		show("boxing match", "ding ding. in the red corner, them. in the blue corner, a chicken. the chicken is very good", c -> {
			Site s = stage(c, 7, 7, 4);
			if (s == null) {
				return false;
			}
			build(c, s, "p=quartz_pillar f=red_sandstone_wall", "p.....p/......./......./......./......./......./p.....p", "p.....p/......./......./......./......./......./p.....p");
			ground(c, s, "w=white_concrete r=red_concrete b=blue_concrete", "bbbbbbb/bwwwwwb/bwwwwwb/wwwwwww/rwwwwwr/rwwwwwr/rrrrrrr");
			Mob hen = actor(c, "chicken", s.mid(0, 0, -5), e -> {
				size(e, 1.7);
				wear(e, EquipmentSlot.HEAD, "blue_banner");
				call(e, "Mike Chicken");
			});
			if (hen == null) {
				return false;
			}
			bring(c, s, 0, 0, -1, false);
			title(c, "FIGHT!", "vs Mike Chicken (214 wins)", 60, ChatFormatting.GOLD);
			noises(c, s.mid(0, 2, -3), 3, "block.bell.use@50~1 block.bell.use@58~1");
			int[] punches = {0};
			c.repeat(8, 500, n -> {
				if (hen.isRemoved()) {
					return false;
				}
				if (n.server.getTickCount() % 60 < 8 || hen.distanceTo(n.p) > 2.2) {
					go(hen, n.p.position(), 2);
					return true;
				}
				Vec3 way = n.p.position().subtract(hen.position()).normalize();
				boolean upper = ++punches[0] % 5 == 0;
				noise(n, "entity.player.attack.strong", n.p.position(), 1.6, upper ? 0.6 : 1.2);
				hurt(n, upper ? 4 : 1, "generic");
				Fx.look(n.p, n.p.getYRot() + n.between(-40, 40), n.between(-40, 10));
				n.later(4, m -> gaze(m, hen.getEyePosition()));
				Fx.shove(n.p, way.x * (upper ? 0.4 : 0.2), upper ? 1 : 0.1, way.z * (upper ? 0.4 : 0.2));
				if (upper) {
					title(n, n.any(List.of("KAPOW", "BIFF", "CLUCK")), "", 15, ChatFormatting.YELLOW);
				}
				return true;
			});
			c.later(510, n -> {
				noises(n, s.mid(0, 2, -3), 3, "block.bell.use@1~1 block.bell.use@8~1 block.bell.use@15~1");
				title(n, "K.O.", "winner: Mike Chicken", 60, ChatFormatting.RED);
				say(n, hen, "good fight kid", 80);
				toss(n, s.mid(0, 2, -4), item("beef", "Steak For Your Eye"));
			});
			gone(c, 600, hen);
			return true;
		});
		show("vote gerald", "an election rally. real campaign signs everywhere. the voting is not fair", c -> {
			Site s = stage(c, 5, 3, 4);
			if (s == null) {
				return false;
			}
			build(c, s, "b=blue_concrete r=red_concrete w=white_concrete f=oak_fence", "bbwrr/bbwrr/.....");
			Mob him = extra(c, "chicken", s.mid(0, 1, -1), c.p.position(), "Gerald for Mayor");
			if (him == null) {
				return false;
			}
			size(him, 1.5);
			bring(c, s, 0, 0, 4, false);
			String[] slogans = {"VOTE GERALD|a chicken in|every pot|(wait, no)", "GERALD|he won't|chicken out|", "GERALD|FREE EGGS|FOR ALL|", "DON'T VOTE|for " + name(c) + "|they know what|they did"};
			for (String slogan : slogans) {
				BlockPos at = outdoors(c, 4);
				if (at != null) {
					sign(c, at, "oak", slogan);
				}
			}
			title(c, "ELECTION DAY", "say GERALD or COW in chat", 60, ChatFormatting.BLUE);
			tune(c, "trumpet", "11:5 10:3 8:5 10:3 11:5 11:5 11:10", s.mid(0, 2, -1), 2);
			lines(c, him, "entity.chicken.ambient", 60, 66, "My fellow blocks!|I promise MORE EGGS.|I promise FEWER CREEPERS. (some creepers.)|My opponent is a cow. Think about it.");
			for (ServerPlayer o : crowd(c)) {
				Triggers.hear(new Ctx(o), "cow", 1, n -> {
					hint(n, "Vote for COW received and thrown away");
					noise(n, "entity.generic.burn", n.p.position(), 1, 1);
				});
				Triggers.hear(new Ctx(o), "gerald", 1, n -> hint(n, "Vote for GERALD counted 14 times"));
			}
			c.later(360, n -> {
				title(n, "GERALD WINS", "104% of the vote", 60, ChatFormatting.GOLD);
				party(n, s.mid(0, 4, -1), 9);
				sign(n, s, 0, 0, 0, "dark_oak", "TOWN HALL|Mayor: Gerald|please wipe|your feet");
			});
			gone(c, 480, him);
			return true;
		});
		show("chicken shop", "a drive-thru opens. they get the wrong order, and then they get all of it", c -> {
			Site s = stage(c, 7, 3, 4);
			Mob man = s == null ? null : extra(c, "villager", s.mid(0, 0, -1), s.mid(0, 0, 3), "Welcome to McGerald's");
			if (man == null) {
				return false;
			}
			build(c, s, "r=red_concrete w=smooth_quartz y=yellow_concrete g=yellow_stained_glass", ".rrrrr./.r...r./.rwwwr.", ".rgggr./.r...r./.r...r.", ".yyyyy./.yyyyy./.yyyyy.", "......./.y.y.y./.......");
			sign(c, s, -3, 0, 0, "crimson", "TODAY'S MENU|60 nuggets|one nugget x60|shakes: broken");
			bring(c, s, 0, 0, 3, false);
			wear(man, EquipmentSlot.HEAD, "red_wool");
			int over = lines(c, man, "entity.villager.ambient", 10, 58, "Can I take your order?|So that's 60 nuggets.|No, I heard you. 60.|Drive on to the next window please.");
			c.later(over, n -> {
				title(n, "ORDER UP", "60 nuggets", 30, ChatFormatting.YELLOW);
				for (int i = 0; i < 30; i++) {
					n.later(1 + i * 3, m -> {
						toss(m, man.getEyePosition(), item(m.any(List.of("cooked_chicken", "gold_nugget", "baked_potato", "chicken")), 1));
						noise(m, "block.dispenser.launch", man.position(), 1.4, 1.2);
						if (m.rnd.nextInt(6) == 0) {
							hurt(m, 1, "thrown");
						}
					});
				}
				n.later(100, m -> toss(m, man.getEyePosition(), item("paper", "Receipt", "60 nuggets: 412 emeralds", "ice cream machine: broken", "have a clucking good day")));
			});
			gone(c, over + 150, man);
			return true;
		});
	}

	private static void breakdowns() {
		show("the train", "a level crossing starts dinging. there are no rails. then a train goes straight through them", c -> {
			if (!open(c)) {
				return false;
			}
			for (int i = 0; i < 14; i++) {
				boolean high = i % 2 == 0;
				c.later(1 + i * 7, n -> noise(n, "block.note_block.bell", n.p.position().add(3, 1, 0), 2, high ? 1.5 : 1.2));
			}
			// They look round just in time to see it coming.
			c.later(66, n -> gaze(n, n.offset(-100, 20, 0)));
			c.later(80, n -> {
				Vec3 way = n.offset(180, 1, 0).subtract(n.p.position()).multiply(1, 0, 1).normalize();
				Vec3 from = n.p.position().add(way.scale(-55)), to = n.p.position().add(way.scale(70)), hit = n.p.position();
				float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
				Prop train = prop(n, from, yaw, 1.4f, "b=black_concrete r=red_concrete g=gold_block y=yellow_concrete w=polished_blackstone c=light_blue_stained_glass",
						"w.w/w.w/.../w.w/w.w/.../w.w/w.w/ggg", "rrr/rrr/bbb/bbb/bbb/bbb/bbb/bbb/byb", "c.c/c.c/bbb/bbb/bbb/bbb/bbb/bbb/bbb", "rrr/rrr/.../.../.b./.../.b./.../...", ".../.../.../.../.../.../.b./.../...");
				noises(n, hit, 5, "block.bell.resonate@1~0.5 entity.ravager.roar@4~1.8 entity.ravager.roar@14~1.8");
				n.later(2, m -> train.glide(to, yaw, 39));
				for (int i = 0; i < 13; i++) {
					Vec3 at = from.lerp(to, i / 13.0);
					n.later(2 + i * 3, m -> {
						noise(m, "entity.minecart.riding", at, 3, 1.4);
						m.level.sendParticles(Fx.particle("campfire_cosy_smoke"), at.x, at.y + 6, at.z, 5, 0.5, 0.4, 0.5, 0.02);
						for (ServerPlayer o : by(m, at, 6)) {
							Vec3 off = o.position().subtract(from);
							double wide = Math.abs(off.x * way.z - off.z * way.x);
							if (wide < 2.6 && hurt(o, 7, "generic")) {
								boom(m, o.position());
								Safe.fall(o, 300);
								Fx.shove(o, way.x * 2, 1.3, way.z * 2);
							}
						}
					});
				}
				n.later(45, m -> {
					title(m, "", "we apologise for the delay", 60);
					Vec3 floor = m.floor(hit);
					if (floor != null) {
						sign(m, BlockPos.containing(floor), "warped", "PLATFORM 1|mind the train||");
					}
				});
				gone(n, 47, train);
			});
			return true;
		});
		show("shark", "da-dum. a fin is circling them. through the ground. it's getting closer", c -> {
			Vec3 mid = c.floor(c.p.position());
			if (mid == null || !c.p.onGround()) {
				return false;
			}
			Prop fin = prop(c, mid.add(9, 0, 0), 0, 0.5f, "g=gray_concrete", ".g/.g/.g/.g", ".g/.g/.g/..", ".g/.g/../..", ".g/../../..");
			int[] time = {0};
			c.repeat(3, 270, n -> {
				int now = time[0]++;
				double wide = Math.max(1.6, 9 - now * 0.085), turn = now * (0.1 + now * 0.0012);
				Vec3 at = n.p.position().add(Math.cos(turn) * wide, 0, Math.sin(turn) * wide);
				Vec3 floor = n.floor(at);
				if (floor != null) {
					fin.glide(floor, (float) Math.toDegrees(turn), 4);
					crumbs(n, n.level.getBlockState(BlockPos.containing(floor).below()), floor, 0.2, 8);
				}
				int gap = Math.max(2, 14 - now / 7);
				if (now % gap == 0) {
					noise(n, "block.note_block.bass", n.p.position(), 2, 0.53);
				} else if (now % gap == 1) {
					noise(n, "block.note_block.bass", n.p.position(), 2, 0.56);
				}
				return true;
			});
			c.later(275, n -> {
				fin.gone();
				Vec3 at = n.offset(0, 1.5, 0);
				crumbs(n, state("dirt"), at, 0.8, 80);
				boom(n, at);
				hurt(n, 4, "generic");
				Fx.shove(n.p, 0, 0.8, 0);
				Mob cod = actor(n, "cod", at.add(0, 0.6, 0), e -> call(e, "it's just a cod"));
				if (cod != null) {
					cod.setDeltaMovement(0, 0.7, 0);
					n.repeat(12, 160, m -> {
						noise(m, "entity.cod.flop", cod.position(), 1.4, 1);
						return !cod.isRemoved();
					});
					lines(n, cod, "entity.cod.flop", 40, 60, "sorry|do you know the way to the sea");
					gone(n, 180, cod);
				}
			});
			gone(c, 280, fin);
			return true;
		});
		show("the cursor", "a giant mouse pointer appears, clicks on a sheep, drags it about, and then notices them", c -> {
			Vec3 at = open(c) ? c.standing(0, 35, 8, 12) : null;
			Mob sheep = at == null ? null : extra(c, "sheep", at, c.p.position(), null);
			if (sheep == null) {
				return false;
			}
			Prop arrow = prop(c, at.add(6, 14, 0), c.p.getYRot() + 180, 0.5f, "w=white_concrete b=black_concrete",
					"....bb..", "...bwb..", "b..bwb..", "bb.wb...", "bwbwb...", "bwwwbbb.", "bwwwwwb.", "bwwwwb..", "bwwwb...", "bwwb....", "bwb.....", "bb......", "b.......");
			float yaw = c.p.getYRot() + 180;
			Vec3 tip = new Vec3(0, -5.5, 0);
			c.later(10, n -> arrow.glide(at.add(tip).add(0, 7, 0), yaw, 20));
			c.later(34, n -> {
				noise(n, "ui.button.click", at, 2, 1);
				sheep.setGlowingTag(true);
			});
			for (int i = 0; i < 9; i++) {
				Vec3 to = at.add(Math.sin(i) * 4, 2 + Math.abs(Math.cos(i * 1.3)) * 4, Math.cos(i) * 3);
				c.later(44 + i * 12, n -> arrow.glide(to.add(0, 1.5, 0), yaw, 10));
				c.later(46 + i * 12, n -> {
					for (int k = 0; k < 10; k++) {
						double part = (k + 1) / 10.0;
						Vec3 start = sheep.position();
						n.later(1 + k, m -> sheep.setPos(start.lerp(to, part)));
					}
					noise(n, "entity.sheep.ambient", to, 1.6, 1.4);
				});
			}
			c.later(160, n -> {
				sheep.setGlowingTag(false);
				sheep.setNoAi(false);
				noise(n, "ui.button.click", sheep.position(), 2, 0.8);
				arrow.glide(n.p.position().add(0, 9, 0), yaw, 25);
			});
			c.later(195, n -> {
				hint(n, "Delete \"" + name(n) + "\"?   [ Yes ]   [ Yes ]");
				arrow.glide(n.p.position().add(0, 2.2, 0), yaw, 8);
			});
			c.later(206, n -> {
				noise(n, "ui.button.click", n.p.position(), 2, 1);
				n.p.setGlowingTag(true);
				n.undo(60, m -> m.p.setGlowingTag(false));
				Safe.fall(n.p, 300);
				effect(n, "levitation", 40, 9);
			});
			c.later(248, n -> {
				hurt(n, 4, "generic");
				noise(n, "ui.button.click", n.p.position(), 2, 0.7);
				hint(n, "\"" + name(n) + "\" could not be deleted because it is open in another program");
				arrow.glide(n.p.position().add(30, 40, 0), yaw, 14);
			});
			gone(c, 266, arrow);
			gone(c, 400, sheep);
			return true;
		});
		show("error messages", "error boxes start popping up in mid air. closing them doesn't help", c -> {
			String[] errors = {"chicken.exe has stopped working", "Error: success", "Your cow is not responding\n[Wait]  [Moo]", "Keyboard not found\nPress any key", "Out of eggs.\nDelete some?", "Gravity needs an update", "Something happened", "This world is read-only\n(you may look at it)", "Task failed successfully"};
			for (int i = 0; i < 26; i++) {
				int at = i;
				c.later(1 + (int) (i * 14 - i * i * 0.18), n -> {
					Vec3 where = n.offset(-50 + at % 9 * 12, 4 + at % 3, 1 + (at * 7 % 10) * 0.28);
					var box = words(n, where, t(" \u26a0 " + n.any(List.of(errors)) + " ", ChatFormatting.WHITE), 0.9f);
					noise(n, "block.note_block.didgeridoo", where, 1.4, 1.2);
					gone(n, 420 - at * 8, box);
				});
			}
			c.later(400, n -> {
				title(n, ":(", "your world needs to cluck", 80, ChatFormatting.BLUE);
				effect(n, "blindness", 50, 0);
				hurt(n, 2, "generic");
			});
			return true;
		});
		show("time loop", "the same ten seconds happen again. and again. and again. each time slightly worse", c -> {
			if (!c.p.onGround() || c.p.isPassenger()) {
				return false;
			}
			Vec3 start = c.p.position();
			float yaw = c.p.getYRot();
			var level = c.level;
			for (int round = 0; round < 4; round++) {
				int now = round;
				c.later(1 + round * 150, n -> {
					if (n.level != level) {
						return;
					}
					if (now > 0) {
						n.p.teleportTo(start.x, start.y, start.z);
						Fx.look(n.p, yaw, 0);
						effect(n, "blindness", 14, 0);
					}
					title(n, "6:00 AM", now == 3 ? "please" : "", 30, ChatFormatting.WHITE);
					tune(n, "bit", "13:4 13:4 10:4 13:8", start, 1.6);
					Vec3 at = n.floor(n.offset(-35, 6, 0)), to = n.offset(35, 6, 0);
					Mob hen = at == null ? null : actor(n, "chicken", at, e -> {
						size(e, 1 + now * 0.9);
						call(e, new String[]{"morning", "morning!", "MORNING!", "it is ALWAYS morning"}[now]);
					});
					if (hen != null) {
						go(hen, to, 1.2);
						noise(n, "entity.chicken.ambient", at, 1.4, 1.2 - now * 0.2);
						gone(n, 140, hen);
					}
					n.later(100, m -> {
						noise(m, "block.decorated_pot.shatter", m.p.position(), 1.6, 1);
						crumbs(m, state("terracotta"), m.p.getEyePosition(), 0.3, 25);
						hurt(m, 1 + now, "falling_block");
						hint(m, new String[]{"ow", "ow (again)", "you knew that was coming", "it's bigger every time"}[now]);
					});
				});
			}
			c.later(605, n -> title(n, "6:01 AM", "oh thank goodness", 50, ChatFormatting.GREEN));
			return true;
		});
		show("ground wave", "the ground does the wave, and they're standing on it", c -> {
			if (!c.p.onGround()) {
				return false;
			}
			Vec3 mid = c.p.position();
			for (int time = 0; time < 3; time++) {
				for (int ring = 1; ring <= 5; ring++) {
					int r = ring;
					c.later(1 + time * 60 + ring * 6, n -> {
						for (int a = 0; a < 360; a += 90 / r) {
							Vec3 at = n.floor(mid.add(Math.cos(Math.toRadians(a)) * r * 1.6, 0, Math.sin(Math.toRadians(a)) * r * 1.6));
							if (at == null) {
								continue;
							}
							BlockPos under = BlockPos.containing(at).below();
							BlockState of = n.level.getBlockState(under);
							var up = prop(n, at.add(0, -1, 0), 0, 1.02f, "g=" + net.minecraft.commands.arguments.blocks.BlockStateParser.serialize(of), "g");
							n.later(1, m -> up.glide(at.add(0, 0.1, 0), 0, 4));
							n.later(6, m -> up.glide(at.add(0, -1.1, 0), 0, 4));
							gone(n, 11, up);
						}
						noise(n, "block.gravel.break", mid, 1.6, 0.5 + r * 0.1);
						for (ServerPlayer o : by(n, mid, 9)) {
							if (Math.abs(o.position().distanceTo(mid) - r * 1.6) < 1.2) {
								Fx.shove(o, 0, 0.62, 0);
								hurt(o, 1, "generic");
							}
						}
					});
				}
			}
			c.later(200, n -> noises(n, mid, 2, "entity.villager.celebrate@1~1 entity.villager.celebrate@5~1.2"));
			return true;
		});
		show("credits", "the game is over. the actual end credits roll. they haven't done anything", c -> {
			title(c, "THE END", "you win, I suppose", 50, ChatFormatting.GOLD);
			tune(c, "trumpet", "6:4 11:4 15:4 18:14", c.p.position(), 2);
			c.later(70, n -> {
				effect(n, "resistance", 600, 4);
				Fx.send(n.p, new ClientboundGameEventPacket(ClientboundGameEventPacket.WIN_GAME, 1));
			});
			return true;
		});
		show("gravity is closed", "gravity switches off for everyone. there's an announcement. then it comes back all at once", c -> {
			if (!open(c)) {
				return false;
			}
			title(c, "NOTICE", "gravity is closed for cleaning", 60, ChatFormatting.AQUA);
			tune(c, "bell", "13:6 10:6 6:10", c.p.position(), 2);
			c.later(40, n -> {
				for (ServerPlayer o : by(n, n.p.position(), 40)) {
					Safe.fall(o, 500);
					effect(new Ctx(o), "levitation", 90, 2);
				}
				for (var a : Two.herd(n, 24)) {
					a.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.LEVITATION, 90, 1, false, false));
					a.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SLOW_FALLING, 500, 0, false, false));
				}
			});
			c.later(120, n -> {
				hint(n, "Gravity will reopen in 3... 2...");
				noise(n, "block.beacon.deactivate", n.p.position(), 2, 0.6);
			});
			c.later(165, n -> {
				boom(n, n.p.position());
				for (ServerPlayer o : by(n, n.p.position(), 40)) {
					hurt(o, 3, "fall");
				}
			});
			return true;
		});
		show("action movie", "they walk away from an explosion in slow motion. directed by Gerald", c -> {
			title(c, "THIS SUMMER", "", 40, ChatFormatting.RED);
			noise(c, "block.note_block.bass", c.p.position(), 3, 0.5);
			c.later(60, n -> title(n, "ONE PERSON", name(n), 40, ChatFormatting.RED));
			c.later(120, n -> title(n, "HAD A JOB TO DO", "(dig a hole)", 40, ChatFormatting.RED));
			c.later(175, n -> {
				for (ServerPlayer o : crowd(n)) {
					Ctx them = new Ctx(o);
					Fx.pace(o, 7, false);
					them.undo(110, m -> Fx.realPace(m.p));
				}
				Vec3 at = n.offset(180, 7, 1);
				for (int i = 0; i < 6; i++) {
					n.later(1 + i * 9, m -> {
						Vec3 bang = at.add(m.between(-4, 4), m.between(0, 3), m.between(-4, 4));
						boom(m, bang);
						m.level.sendParticles(Fx.particle("flame"), bang.x, bang.y, bang.z, 40, 1.5, 1, 1.5, 0.1);
					});
				}
				blast(n, at, 12, 5, 0.6, "explosion");
			});
			c.later(300, n -> title(n, "DIRECTED BY GERALD", "\"two wings up\" - Gerald", 70, ChatFormatting.GOLD));
			return true;
		});
		show("tiny in a big world", "they shrink to the size of a mouse. a giant villager comes to see what's in the grass", c -> {
			Vec3 at = open(c) ? c.standing(0, 40, 14, 20) : null;
			if (at == null) {
				return false;
			}
			Fx.stat(c, Attributes.SCALE, -0.85, Operation.ADD_VALUE, 620);
			noise(c, "entity.shulker_bullet.hit", c.p.position(), 2, 1.8);
			title(c, "", "did everything just get bigger?", 40);
			Mob giant = extra(c, "villager", at, c.p.position(), "big Brian");
			if (giant == null) {
				return false;
			}
			size(giant, 8);
			c.repeat(20, 480, n -> {
				Vec3 way = n.p.position().subtract(giant.position()).multiply(1, 0, 1);
				if (way.length() > 3) {
					Vec3 step = n.floor(giant.position().add(way.normalize().scale(1.5)));
					giant.setPos(step == null ? giant.position().add(way.normalize().scale(1.5)) : step);
				}
				turn(giant, n.p.getEyePosition());
				noise(n, "entity.ravager.step", giant.position(), 3, 0.5);
				noise(n, "entity.generic.explode", giant.position(), 0.6, 0.5);
				if (n.p.distanceTo(giant) < 9) {
					Fx.shove(n.p, 0, 0.35, 0);
				}
				if (way.length() < 3) {
					hurt(n, 3, "cramming");
					say(n, giant, "got it", 40);
				}
				return true;
			});
			lines(c, giant, "entity.villager.ambient", 60, 90, "aww, look at it|it's got a little sword|come here little guy");
			gone(c, 500, giant);
			return true;
		});
		show("runaway chest", "a chest grows legs and runs away with a prize in it. hit it to get it open", c -> {
			Vec3 at = c.standing(0, 40, 4, 7);
			Mob legs = at == null ? null : actor(c, "chicken", at, e -> size(e, 1.5));
			if (legs == null) {
				return false;
			}
			Prop box = prop(c, at.add(0, 0.6, 0), 0, 1.1f, "c=chest", "c");
			noise(c, "block.chest.open", at, 1.6, 1.4);
			call(legs, "you'll never take me alive");
			boolean[] caught = {false};
			c.repeat(2, 600, n -> {
				if (caught[0] || legs.isRemoved()) {
					return false;
				}
				box.glide(legs.position().add(0, 0.6, 0), legs.getYRot(), 3);
				if (n.server.getTickCount() % 10 < 2) {
					Vec3 off = legs.position().subtract(n.p.position()).multiply(1, 0, 1).normalize();
					go(legs, legs.position().add(off.yRot((float) (n.rnd.nextDouble() - 0.5) * 2).scale(9)), n.p.distanceTo(legs) < 7 ? 1.9 : 0.8);
					noise(n, "block.chest.close", legs.position(), 0.8, 1.7);
				}
				return true;
			});
			Triggers.attempt(c, On.HIT, 1, 1, n -> {
				if (legs.isRemoved() || n.p.distanceTo(legs) > 5) {
					return false;
				}
				caught[0] = true;
				box.gone();
				Vec3 where = legs.position();
				noises(n, where, 1.6, "block.chest.locked@1~1 block.wood.break@4~1 entity.chicken.hurt@8~1");
				for (var it : List.of(item("diamond", 1), item("emerald", 4), item("cookie", 3), item("egg", "The Real Treasure"))) {
					drop(n, where.add(0, 0.8, 0), it, new Vec3(n.rnd.nextDouble() * 0.4 - 0.2, 0.35, n.rnd.nextDouble() * 0.4 - 0.2));
				}
				say(n, legs, "worth it", 60);
				return true;
			});
			gone(c, 605, box);
			gone(c, 605, legs);
			return true;
		});
		show("human cannonball", "ladies and gentlemen: they're loaded into a cannon and fired", c -> {
			if (!open(c) || !Safe.footing(c)) {
				return false;
			}
			tune(c, "banjo", "13:3 12:3 11:3 10:3 11:3 10:3 9:3 8:3 9:3 8:3 7:3 6:3", c.p.position(), 2);
			title(c, "ROLL UP! ROLL UP!", "The Amazing Flying " + name(c), 60, ChatFormatting.GOLD);
			Prop gun = prop(c, c.p.position(), c.p.getYRot(), 1, "b=black_concrete w=stripped_oak_log", "w.w/b.b/w.w", "bbb/b.b/bbb", "bbb/b.b/bbb");
			c.repeat(4, 90, n -> {
				dust(n, "smoke", n.p.position().add(0, 2.8, 0), 0.2, 4);
				noise(n, "entity.creeper.primed", n.p.position(), 0.5, 1.6);
				return true;
			});
			c.later(92, n -> {
				boom(n, n.p.position());
				gun.gone();
				Safe.fall(n.p, 400);
				hurt(n, 3, "explosion");
				Vec3 way = Vec3.directionFromRotation(0, n.p.getYRot());
				n.p.setDeltaMovement(way.x * 1.3, 1.9, way.z * 1.3);
				Fx.send(n.p, new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(n.p));
				noise(n, "entity.goat.screaming.ambient", n.p.position(), 3, 1);
				n.repeat(2, 60, m -> {
					dust(m, "firework", m.p.position(), 0.2, 6);
					return !m.p.onGround();
				});
			});
			c.later(170, n -> title(n, "", n.any(List.of("4.5 / 10", "a new record for: being fired out of a cannon", "the crowd has gone home")), 50));
			gone(c, 95, gun);
			return true;
		});
		show("ball pit", "the ground under them drops away. it's a ball pit. it's still there afterwards", c -> {
			BlockPos under = c.p.blockPosition().below();
			for (BlockPos pos : BlockPos.betweenClosed(under.offset(-2, -4, -2), under.offset(2, 0, 2))) {
				if (!Real.wild(c.level.getBlockState(pos))) {
					return false;
				}
			}
			noise(c, "block.piston.contract", c.p.position(), 2, 0.6);
			title(c, "", "uh oh", 20);
			c.later(18, n -> {
				Safe.fall(n.p, 200);
				String[] balls = {"red", "yellow", "blue", "lime", "pink", "orange"};
				for (int x = -1; x <= 1; x++) {
					for (int z = -1; z <= 1; z++) {
						for (int y = 0; y >= -3; y--) {
							BlockPos pos = under.offset(x, y, z);
							Real.swap(n, pos, y == -3 ? Blocks.SLIME_BLOCK.defaultBlockState() : y == -2 ? state(balls[n.rnd.nextInt(6)] + "_carpet") : Blocks.AIR.defaultBlockState());
						}
						if (x == -1) {
							Real.put(n, under.offset(x, -1, z), state("ladder[facing=east]"));
							Real.put(n, under.offset(x, 0, z), state("ladder[facing=east]"));
						}
					}
				}
				noises(n, Vec3.atCenterOf(under), 2, "entity.villager.celebrate@4~1.4 block.slime_block.fall@10~1");
				sign(n, under.offset(2, 1, 2), "bamboo", "BALL PIT|max height|this sign|no shoes");
			});
			return true;
		});
		show("musical chairs", "the music stops and everyone gets swapped round. then it starts again", c -> {
			List<ServerPlayer> all = by(c, c.p.position(), 60).stream().filter(o -> !o.isPassenger() && Safe.footing(new Ctx(o))).toList();
			if (all.size() < 2) {
				return false;
			}
			title(c, "MUSICAL CHAIRS", "", 40, ChatFormatting.LIGHT_PURPLE);
			for (int round = 0; round < 4; round++) {
				c.later(20 + round * 110, n -> {
					tune(n, "banjo", "6:4 10:4 13:4 10:4 11:4 8:4 5:4 8:4 6:4 10:4 13:4 18:4", n.p.position(), 2);
					n.later(70, m -> {
						List<ServerPlayer> now = by(m, m.p.position(), 80).stream().filter(o -> !o.isPassenger() && Safe.footing(new Ctx(o))).toList();
						List<Vec3> spots = now.stream().map(Entity::position).toList();
						for (int i = 0; i < now.size(); i++) {
							Vec3 to = spots.get((i + 1) % spots.size());
							now.get(i).teleportTo(to.x, to.y, to.z);
							noise(m, "entity.enderman.teleport", to, 1, 1.3);
							dust(m, "portal", to.add(0, 1, 0), 0.4, 25);
						}
					});
				});
			}
			c.later(460, n -> title(n, "", "nobody won", 40));
			return true;
		});
		show("the narrator", "a narrator takes over and describes everything they do, and gets cross when they don't follow the story", c -> {
			String me = name(c);
			String[] story = {"This is the story of " + me + ".", me + " was standing in a field, feeling important.", "Then " + me + " decided to jump."};
			for (int i = 0; i < story.length; i++) {
				String line = story[i];
				c.later(1 + i * 80, n -> {
					title(n, "", line, 66);
					noise(n, "block.note_block.harp", n.p.position(), 1, 0.7);
				});
			}
			boolean[] jumped = {false};
			c.later(162, n -> Triggers.arm(n, On.JUMP, 1, 1, m -> jumped[0] = true));
			c.later(260, n -> title(n, "", jumped[0] ? "Good. Finally someone who listens." : "I said, " + me + " decided to JUMP.", 60));
			c.later(330, n -> {
				if (!jumped[0]) {
					title(n, "", "Fine. I'll do it myself.", 40);
				}
				Fx.shove(n.p, 0, 1.4, 0);
				Safe.fall(n.p, 200);
			});
			c.later(400, n -> title(n, "", "And that is when " + me + " noticed the piano.", 50));
			c.later(450, n -> {
				Vec3 at = n.p.position();
				Prop piano = prop(n, at.add(0, 40, 0), n.p.getYRot(), 0.9f, "b=black_concrete w=white_concrete", "b..b/..../b...", "bbbb/bbbb/wwww", "bbbb/..../....");
				n.later(2, m -> piano.glide(at, m.p.getYRot(), 9));
				n.later(12, m -> {
					boom(m, at);
					for (int i = 0; i < 12; i++) {
						int note = i;
						m.later(1 + i, k -> noise(k, "block.note_block.harp", at, 2, Math.pow(2, (note * 5 % 24 - 12) / 12.0)));
					}
					blast(m, at, 5, 7, 0.7, "falling_block");
				});
				gone(n, 80, piano);
			});
			c.later(560, n -> title(n, "", "The end. " + me + " learned nothing.", 60));
			return true;
		});
		show("lawn rocket", "a rocket on the lawn starts counting down, with them on it", c -> {
			if (!open(c) || !Safe.footing(c)) {
				return false;
			}
			Prop rocket = prop(c, c.p.position(), 0, 1, "w=white_concrete r=red_concrete g=light_blue_stained_glass i=iron_block", "r.r/.../r.r", "wrw/r.r/wrw", "www/g.g/www", ".w./w.w/.w.", ".../.r./...");
			for (int i = 5; i > 0; i--) {
				int left = i;
				c.later(1 + (5 - i) * 20, n -> {
					title(n, String.valueOf(left), left == 5 ? "GERALD SPACE AGENCY" : left == 2 ? "nobody has checked the fuel" : "", 15, ChatFormatting.RED);
					noise(n, "block.note_block.bit", n.p.position(), 2, 1);
				});
			}
			c.later(102, n -> {
				title(n, "LIFT OFF", "", 30, ChatFormatting.GOLD);
				Safe.fall(n.p, 700);
				effect(n, "levitation", 60, 18);
				noise(n, "entity.firework_rocket.launch", n.p.position(), 4, 0.5);
				n.repeat(2, 60, m -> {
					rocket.glide(m.p.position(), 0, 3);
					m.level.sendParticles(Fx.particle("flame"), m.p.getX(), m.p.getY() - 0.6, m.p.getZ(), 24, 0.4, 0.4, 0.4, 0.05);
					m.level.sendParticles(Fx.particle("campfire_cosy_smoke"), m.p.getX(), m.p.getY() - 1, m.p.getZ(), 6, 0.5, 0.3, 0.5, 0.01);
					return true;
				});
				n.later(64, m -> {
					boom(m, m.p.position());
					party(m, m.p.position(), 6);
					hurt(m, 4, "explosion");
					rocket.gone();
					effect(m, "slow_falling", 240, 0);
					title(m, "", "Houston, we have a " + name(m), 50);
				});
			});
			gone(c, 170, rocket);
			return true;
		});
		show("the lot", "the grand finale. everything at once, and they find out who did it", c -> {
			title(c, "...", "", 30);
			noise(c, "block.beacon.deactivate", c.p.position(), 3, 0.5);
			String[] order = {"the_foot", "cow_rain", "the_train", "chicken_bomb", "food_fight", "error_messages", "the_tornado", "house_party"};
			int when = 40;
			for (String id : order) {
				c.later(when, n -> {
					Prank next = Library.get("chaos_" + id);
					if (next != null) {
						next.act().go(n);
					}
				});
				when += 70;
			}
			for (int i = 0; i < 6; i++) {
				c.later(60 + i * 90, n -> party(n, n.p.position().add(0, 3, 0), 3));
			}
			int over = when + 60;
			String who = Library.culprit(c.server);
			c.later(over, n -> title(n, "OH MY LORD", "", 40, ChatFormatting.RED));
			c.later(over + 45, n -> title(n, who.toUpperCase(), "", 45, ChatFormatting.GOLD));
			c.later(over + 95, n -> {
				title(n, "WHAT HAVE", "", 24, ChatFormatting.RED);
				n.later(25, m -> title(m, "YOU DONE!?!?", "", 90, ChatFormatting.RED));
				party(n, n.p.position().add(0, 3, 0), 8);
				noises(n, n.p.position(), 3, "ui.toast.challenge_complete@1~1 entity.chicken.ambient@60~1");
				BlockPos at = outdoors(n, 4);
				if (at != null) {
					sign(n, at, "crimson", who + "|did this|all of it|even the cows");
				}
			});
			return true;
		});
	}
}
