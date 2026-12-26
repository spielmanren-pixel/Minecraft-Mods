package io.github.somethingsoff.pranks;

import io.github.somethingsoff.Ctx;
import io.github.somethingsoff.Fx;
import io.github.somethingsoff.Kind;
import io.github.somethingsoff.Library;
import io.github.somethingsoff.Prank;
import io.github.somethingsoff.Real;
import io.github.somethingsoff.Triggers;
import io.github.somethingsoff.Triggers.On;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.network.protocol.game.ClientboundSetCameraPacket;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.List;

import static io.github.somethingsoff.pranks.Kit.*;

/** Level 4, "I think something is going on here". Whoever it is has set up offices. */
public final class Four {
	private Four() {
	}

	private static void add(Kind kind, String id, String text, Prank.Act act) {
		Library.add(4, kind, id, text, act);
	}

	private static boolean made(Ctx c, int wide, int deep, int high, String cue, java.util.function.BiConsumer<Ctx, Site> make) {
		Site s = site(c, wide, deep, high, 180, 160, 7, 18);
		if (s == null) {
			return false;
		}
		away(c, s.mid(0, 1, 0), cue, n -> make.accept(n, s));
		return true;
	}

	public static void add() {
		builds();
		visitors();
		pain();
		paperwork();
		oddities();
		achievements();
	}

	private static void builds() {
		add(Kind.BUILD, "the statue", "a statue of them, on a plinth, with their real numbers on the plaque", c -> made(c, 3, 3, 5, "block.anvil.land", (n, s) -> {
			build(n, s, "q=quartz_block s=quartz_stairs[facing=north] c=chiseled_quartz_block l=lantern", "l.l/.c./...");
			stay(n, "mannequin", s.mid(0, 1, -1), (Mannequin m) -> {
				Fx.lookLike(m, n.p);
				m.setCustomName(null);
				m.setPermanentlyInvulnerable(true);
				m.setNoGravity(true);
				turn(m, s.mid(0, 2.6, 9));
			});
			wallSign(n, s, 0, 0, 0, "dark_oak", name(n) + "|" + n.p.getStats().getValue(Stats.CUSTOM.get(Stats.DEATHS)) + " deaths|" + n.p.getStats().getValue(Stats.CUSTOM.get(Stats.JUMP)) + " jumps|0 regrets");
		}));
		add(Kind.BUILD, "the museum", "a museum of the last thing they broke. it has a rope, a plaque and a gift shop", c -> {
			var dug = Triggers.dug(c.id());
			if (dug.isEmpty() || dug.getLast().was().hasBlockEntity() || !dug.getLast().was().isSolidRender()) {
				return false;
			}
			var was = dug.getLast().was();
			String what = was.getBlock().getName().getString();
			return made(c, 5, 4, 4, "block.bell.use", (n, s) -> {
				build(n, s, "q=polished_andesite f=dark_oak_fence b=barrel[facing=south] p=quartz_pillar", "p...p/..q../.f.f./....b", "p...p/...../...../.....", "p...p/...../...../.....");
				Real.put(n, s.at(0, 1, -2), was);
				sign(n, s, 0, 0, -1, "dark_oak", (what.length() > 15 ? "Exhibit A" : what) + "|killed by|" + name(n) + "|please no flash");
				fill(n, s.at(2, 0, 0), item("brick", "Souvenir Brick", "as seen in the museum"), item("paper", "Gift Shop", "everything 40 emeralds", "nothing is for sale"));
			});
		});
		add(Kind.BUILD, "vending machine", "a vending machine. press the button. it mostly works", c -> made(c, 1, 1, 3, "block.beacon.activate", (n, s) -> {
			build(n, s, "r=red_concrete g=light_blue_stained_glass", "r", "g", "r");
			put(n, s, 0, 0, 1, "stone_button[face=wall,facing=south]");
			put(n, s, 0, 2, 1, "crimson_wall_sign[facing=south]");
			write(n, s.at(0, 2, 1), "SNACKS|1 press each|no refunds|");
			Real.gadget(n, "vending", s.at(0, 0, 1));
		}));
		Real.onTouch("vending", (c, pos) -> {
			Vec3 at = Vec3.atCenterOf(pos);
			noises(c, at, 1, "block.dispenser.dispense@1~1 block.piston.extend@10~1.5 block.iron.place@18~1");
			int roll = c.rnd.nextInt(7);
			c.later(24, n -> {
				if (roll == 0) {
					Chicken hen = actor(n, "chicken", at, e -> {
					});
					noise(n, "entity.chicken.hurt", at, 1, 1);
					if (hen != null) {
						hen.setDeltaMovement(Vec3.atLowerCornerOf(towards(n, pos).getUnitVec3i()).scale(0.4).add(0, 0.3, 0));
					}
				} else if (roll == 1) {
					noise(n, "block.dispenser.fail", at, 1, 1);
					n.later(20, m -> Fx.hint(m.p, t("it's stuck. try hitting it")));
				} else if (roll == 2) {
					// It kicks back.
					noise(n, "entity.iron_golem.attack", at, 1, 1.4);
					Vec3 way = n.p.position().subtract(at).normalize();
					hurt(n, 3, "generic");
					Fx.shove(n.p, way.x * 0.9, 0.35, way.z * 0.9);
				} else {
					toss(n, at, n.any(List.of(item("cookie", 2), item("poisonous_potato", "Crisps"), item("honey_bottle", "Fizzy Drink"), item("dried_kelp", "Jerky (seaweed)"), item("egg", "Do Not Shake"))));
				}
			});
		});
		add(Kind.BUILD, "road works", "road works, with cones, a hole nobody is working on, and a sign saying sorry", c -> made(c, 5, 4, 2, "block.anvil.use", (n, s) -> {
			build(n, s, "o=orange_concrete f=red_sandstone_wall t=orange_candle[lit=true]", "t...t/...../...../tfffo");
			ground(n, s, "g=gravel s=coarse_dirt", "...../.gsg./.sgs./.....");
			for (int x = -1; x <= 1; x++) {
				Real.swap(n, s.at(x, -1, -1), Blocks.AIR.defaultBlockState());
			}
			wallSign(n, s, 0, 0, 1, "bamboo", "SORRY FOR THE|INCONVENIENCE|we don't know|what this is");
			stay(n, "villager", s.mid(1, 0, -3), e -> {
				((Mob) e).setNoAi(true);
				wear(e, EquipmentSlot.HEAD, "golden_helmet");
				call(e, "on a break");
				Fx.face(e, s.mid(0, 1.5, 8));
			});
		}));
		add(Kind.BUILD, "toll booth", "a toll booth on the way they always walk. stepping past without paying gets a fine and a clip round the ear", c -> made(c, 4, 2, 4, "block.fence_gate.close", (n, s) -> {
			build(n, s, "b=red_terracotta w=white_terracotta g=glass f=oak_fence_gate[facing=south] p=light_weighted_pressure_plate r=smooth_stone_slab", "bb../..f.", "gg../....", "rr../....");
			sign(n, s, 0, 0, 0, "oak", "TOLL|1 emerald|(chickens|go free)");
			put(n, s, 1, 0, 0, "light_weighted_pressure_plate");
			Real.gadget(n, "toll", s.at(1, 0, 0));
			stay(n, "chicken", s.mid(-1.5, 3, -1), (Chicken e) -> {
				e.setNoAi(true);
				call(e, "Gerald, Toll Officer");
			});
		}));
		Real.onStep("toll", (c, pos) -> {
			noises(c, Vec3.atCenterOf(pos), 1, "block.note_block.didgeridoo@1~0.6 block.note_block.didgeridoo@8~0.6 entity.chicken.hurt@16~0.8");
			Fx.hint(c.p, t("UNPAID TOLL. Fine: 1 heart", ChatFormatting.RED));
			hurt(c, 2, "generic");
		});
		add(Kind.BUILD, "the lift", "a lift with a button. it plays lift music, shakes for a while, and opens on the same floor", c -> made(c, 3, 3, 4, "block.piston.contract", (n, s) -> {
			build(n, s, "i=iron_block b=smooth_stone l=sea_lantern", "iii/i.i/i.i", "iii/i.i/i.i", "iii/i.i/i.i", "iii/ili/iii");
			put(n, s, 0, 1, -1, "stone_button[face=wall,facing=south]");
			wallSign(n, s, 1, 2, 1, "pale_oak", "LIFT|floors:|this one|");
			Real.gadget(n, "lift", s.at(0, 1, -1));
		}));
		Real.onTouch("lift", (c, pos) -> {
			Vec3 at = Vec3.atCenterOf(pos);
			noises(c, at, 1, "block.piston.extend@1~0.7 block.iron_door.close@4~1");
			int over = tune(c, "bit", "10:6 13:6 15:6 13:6 17:12 15:6 13:6 10:6 8:6 10:12 13:6 10:6 8:6 6:18", at, 0.6);
			c.repeat(4, over, n -> {
				if (n.p.position().distanceTo(at) < 3) {
					Fx.nudge(n.p, n.between(-1, 1), n.between(-1, 1));
				}
				return true;
			});
			c.later(over + 10, n -> {
				noises(n, at, 1, "block.note_block.bell@1~1.4 block.iron_door.open@8~1");
				Fx.hint(n.p, t(n.any(List.of("Ground floor", "Ground floor (again)", "Floor 13", "This is as far as we go"))));
			});
		});
		add(Kind.BUILD, "wishing well", "a wishing well. throw something in and it comes flying back out", c -> made(c, 3, 3, 5, "item.bucket.empty", (n, s) -> {
			build(n, s, "w=cobblestone_wall c=water_cauldron[level=3] b=mossy_cobblestone f=oak_fence s=spruce_slab p=spruce_planks", "bbb/bcb/bbb", "f.f/.../f.f", "f.f/.../f.f", "sss/sps/sss");
			wallSign(n, s, 0, 0, 1, "spruce", "WISHING WELL|one wish each|no wishing|for diamonds");
			Vec3 mouth = s.mid(0, 1.2, -1);
			var level = n.level;
			n.repeat(10, 72000, m -> {
				if (m.level != level || m.p.position().distanceTo(mouth) > 16) {
					return true;
				}
				for (ItemEntity it : m.level.getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(mouth, mouth).inflate(0.9), e -> e.getAge() > 12)) {
					noises(m, mouth, 1, "entity.generic.splash@1~1.2 entity.villager.no@16~0.6");
					Vec3 way = m.p.position().subtract(it.position());
					it.setDeltaMovement(way.x * 0.11, 0.5, way.z * 0.11);
					it.needsSync = true;
					Fx.hint(m.p, t(m.any(List.of("no", "we have enough of these", "wish denied", "try something nicer"))));
				}
				return Real.ours(m.level, s.at(0, 0, -1));
			});
		}));
		add(Kind.BUILD, "tiny neighbour", "a very small villager moves in next door, with a very small garden. he's called Brian and he has opinions", c -> made(c, 5, 5, 4, "entity.villager.yes", (n, s) -> {
			build(n, s, "p=cherry_planks g=glass_pane d=cherry_trapdoor[half=bottom,open=true,facing=south] f=cherry_fence r=red_nether_brick_slab n=red_nether_bricks o=potted_oxeye_daisy l=lantern",
					"ppp../p.p../pdp../...../o...l", "ggg../g.g../ppp../...../.....", "rrr../rnr../rrr../...../.....");
			sign(n, s, 1, 0, 0, "cherry", "BRIAN|no hawkers|no creepers|no " + name(n));
			Entity brian = stay(n, "villager", s.mid(1, 0, -1), e -> {
				size(e, 0.4);
				((Mob) e).setNoAi(true);
				call(e, "Brian");
				Fx.face(e, n.p.getEyePosition());
			});
			if (brian != null) {
				String[] says = {"Morning.", "Your trees are over my side.", "I can hear you jumping.", "I used to be tall, you know.", "Is that your cow?", "Lovely weather. Shame about the view."};
				int[] next = {0};
				n.repeat(200, 24000, m -> {
					if (!brian.isRemoved() && m.level == brian.level() && m.p.distanceTo(brian) < 9) {
						Fx.face(brian, m.p.getEyePosition());
						say(m, brian, says[next[0]++ % says.length], 90);
						noise(m, "entity.villager.ambient", brian.position(), 1, 1.9);
					}
					return !brian.isRemoved();
				});
			}
		}));
		add(Kind.BUILD, "flat pack", "a crate of parts and instructions for a house. the house has already been put together, wrongly", c -> made(c, 6, 4, 4, "block.wood.break", (n, s) -> {
			build(n, s, "p=oak_planks d=oak_door[half=lower,facing=north] u=oak_door[half=upper,facing=north] g=glass c=crafting_table b=barrel[facing=up] s=oak_stairs[facing=south,half=top] l=oak_log[axis=x]",
					"pgp.../g..s../ppp.../....b.", "p.p.../....../.pp.../......", "pll.../.p..../ss..../......");
			put(n, s, -1, 3, -1, "oak_door[half=lower,facing=north]");
			put(n, s, -1, 4, -1, "oak_door[half=upper,facing=north]");
			fill(n, s.at(1, 0, 0), item("stick", "Part C (important)"), item("stick", "Part C (spare)"), item("iron_nugget", "One Screw Left Over"),
					book("HÜS: Instructions", "HÜS", "Step 1\n\nOpen the box.", "Step 2\n\nPut the door on the roof.", "Step 7\n\nIf you have one screw left, start again."));
		}));
	}

	private static void visitors() {
		add(Kind.VISITOR, "nonsense trader", "a trader who sells complete rubbish, and means it", c -> {
			Vec3 at = c.standing(180, 120, 6, 12);
			if (at == null) {
				return false;
			}
			away(c, at, "entity.wandering_trader.yes", n -> stay(n, "wandering_trader", at, e -> {
				call(e, "Honest Keith");
				MerchantOffers offers = new MerchantOffers();
				offers.add(new MerchantOffer(new ItemCost(Blocks.DIRT, 1), new ItemStack(Blocks.DIRT, 1), 99, 0, 0));
				offers.add(new MerchantOffer(new ItemCost(Fx.item("stick"), 2), item("stick", "Slightly Better Stick", "you can tell by looking at it"), 9, 0, 0));
				offers.add(new MerchantOffer(new ItemCost(Fx.item("cobblestone"), 5), item("glass_bottle", "Air (used)", "one previous owner"), 9, 0, 0));
				offers.add(new MerchantOffer(new ItemCost(Fx.item("wheat_seeds"), 1), item("feather", "Gerald's Autograph", "smudged"), 3, 0, 0));
				offers.add(new MerchantOffer(new ItemCost(Fx.item("dirt"), 16), item("map", "Map To Here", "you are here"), 3, 0, 0));
				((AbstractVillager) e).overrideOffers(offers);
			}));
			return true;
		});
		add(Kind.VISITOR, "health inspector", "a health inspector looks round the house, tuts at everything, and leaves a certificate", c -> {
			if (!home(c)) {
				return false;
			}
			Vec3 at = c.standing(0, 90, 5, 9);
			Entity him = at == null ? null : actor(c, "villager", at, e -> {
				wear(e, EquipmentSlot.MAINHAND, "writable_book");
				call(e, "Health Inspector");
			});
			if (him == null) {
				return false;
			}
			for (int i = 0; i < 4; i++) {
				c.later(50 + i * 90, n -> {
					BlockPos to = n.pick(s -> s.is(Blocks.CHEST) || s.is(Blocks.FURNACE) || s.is(Blocks.CRAFTING_TABLE) || s.is(net.minecraft.tags.BlockTags.BEDS));
					go(him, to == null ? n.p.position() : Vec3.atCenterOf(to), 0.6);
				});
			}
			int over = lines(c, him, "entity.villager.no", 80, 85, "Hmm.|Oh dear.|Is this where you eat?|I'm going to need a bigger form.");
			c.later(over, n -> {
				BlockPos on = BlockPos.containing(him.position());
				if (sign(n, on, "birch", "FOOD HYGIENE|0 / 5|(there was|a cow)")) {
					noise(n, "block.anvil.land", him.position(), 0.6, 1.4);
				}
				him.discard();
				dust(n, "poof", Vec3.atCenterOf(on), 0.3, 12);
			});
			gone(c, over + 20, him);
			return true;
		});
		add(Kind.VISITOR, "estate agent", "an estate agent puts their house up for sale", c -> {
			BlockPos door = door(c);
			BlockPos at = door == null ? null : outdoors(c, 3);
			if (at == null) {
				return false;
			}
			away(c, Vec3.atCenterOf(at), "block.wood.place", n -> {
				sign(n, at, "crimson", "FOR SALE|1 bed, 0 taste|haunted (nice)|ask for Gerald");
				Entity agent = extra(n, "villager", Vec3.atBottomCenterOf(at.relative(towards(n, at).getClockWise())), n.p.position(), "Estate Agent");
				lines(n, agent, "entity.villager.ambient", 40, 75, "And this is the garden.|Don't mind them, they come with it.|" + n.any(List.of("We've had an offer of 3 eggs.", "It's bigger on the outside.")));
				gone(n, 320, agent);
			});
			return true;
		});
		add(Kind.VISITOR, "traffic warden", "they sprint past a speed camera. there's a flash, and a real fine in the post", c -> {
			Site s = site(c, 1, 1, 3, 0, 60, 7, 13);
			if (s == null) {
				return false;
			}
			build(c, s, "i=iron_bars o=observer[facing=south]", "i", "i", "o");
			Vec3 lens = s.mid(0, 2.5, 0.6);
			c.repeat(2, 12000, n -> {
				if (!Ctx.hurry && (!n.p.isSprinting() || n.p.position().distanceTo(lens) > 7)) {
					return true;
				}
				dust(n, "end_rod", lens, 0.1, 12);
				effect(n, "blindness", 25, 0);
				noise(n, "block.note_block.snare", lens, 2, 2);
				n.later(80, m -> {
					noise(m, "item.book.page_turn", m.p.position(), 1, 1);
					toss(m, m.offset(20, 3, 1.5), item("paper", "Speeding Fine", "you were doing 5.6 in a 4.3 zone", "pay 1 egg within 3 days", "- Traffic Officer Gerald"));
				});
				return false;
			});
			return true;
		});
		add(Kind.GERALD, "hide and seek", "Gerald is hiding. he clucks. finding him wins a prize, and he's a bad loser", c -> {
			Vec3 at = c.standing(180, 90, 12, 22);
			Chicken hen = at == null ? null : actor(c, "chicken", at, (Chicken e) -> {
				e.setNoAi(true);
				call(e, null);
			});
			if (hen == null) {
				return false;
			}
			Fx.hint(c.p, t("...ready or not"));
			c.repeat(40, 1140, n -> {
				if (hen.isRemoved()) {
					return false;
				}
				if (n.p.distanceTo(hen) < 3.5) {
					say(n, hen, "you peeked", 60);
					noise(n, "entity.chicken.hurt", hen.position(), 1, 1);
					dust(n, "happy_villager", hen.position().add(0, 0.6, 0), 0.5, 12);
					drop(n, hen.position().add(0, 0.5, 0), item("golden_apple", "Well Done I Suppose"), new Vec3(0, 0.2, 0));
					gone(n, 60, hen);
					return false;
				}
				noise(n, "entity.chicken.ambient", hen.position(), 1.4, 1);
				return true;
			});
			return true;
		});
		add(Kind.ANIMAL, "copycat parrot", "a parrot that repeats the last thing they said in chat", c -> {
			var said = Triggers.said(c.id());
			Vec3 at = said.isEmpty() ? null : c.standing(0, 60, 3, 7);
			if (at == null) {
				return false;
			}
			Entity bird = stay(c, "parrot", at, e -> {
			});
			if (bird == null) {
				return false;
			}
			int[] next = {0};
			c.repeat(140, 6000, n -> {
				var words = Triggers.said(n.id());
				if (!bird.isRemoved() && n.p.distanceTo(bird) < 24) {
					say(n, bird, "\"" + words.get(next[0]++ % words.size()) + "\"", 70);
					noise(n, "entity.parrot.ambient", bird.position(), 1.2, 1);
				}
				return !bird.isRemoved();
			});
			return true;
		});
		add(Kind.VISITOR, "time traveller", "somebody exactly like them runs up, warns them about the chicken, and vanishes", c -> {
			Vec3 at = c.standing(0, 50, 9, 14);
			Mannequin me = at == null ? null : twin(c, c.p, at);
			if (me == null) {
				return false;
			}
			call(me, name(c) + " (tomorrow)");
			lightning(c, at);
			List<Vec3> way = c.path(at, c.offset(0, 2.5, 0), 0.25);
			for (int i = 0; i < way.size(); i++) {
				Vec3 step = way.get(i);
				c.later(10 + i, n -> {
					me.setPos(step);
					turn(me, n.p.getEyePosition());
				});
			}
			int over = lines(c, me, "entity.player.breath", 20 + way.size(), 55, "Listen carefully.|I don't have long.|Whatever you do tomorrow|do NOT trust the");
			c.later(over - 15, n -> {
				noise(n, "entity.enderman.teleport", me.position(), 1, 1);
				dust(n, "portal", me.position().add(0, 1, 0), 0.4, 40);
				drop(n, me.position().add(0, 1, 0), item("feather", 1), new Vec3(0, 0.1, 0));
				me.discard();
			});
			gone(c, over, me);
			return true;
		});
	}

	private static void pain() {
		add(Kind.THING, "the rake", "a rake left lying in the grass. they step on it. it goes how you'd think", c -> {
			BlockPos at = outdoors(c, 4);
			if (at == null) {
				return false;
			}
			away(c, Vec3.atCenterOf(at), n -> {
				if (Real.put(n, at, state("spruce_pressure_plate"))) {
					Real.gadget(n, "rake", at);
				}
			});
			return true;
		});
		Real.onStep("rake", (c, pos) -> {
			var rake = floating(c, c.offset(0, 0.9, 1.2), c.p.getYRot() + 180, item("iron_hoe", 1), 1.6f);
			gone(c, 25, rake);
			noises(c, c.p.position(), 1.2, "entity.player.attack.sweep@1~1.4 block.bamboo_wood.hit@3~0.6 entity.player.hurt@4~1");
			Fx.look(c.p, c.p.getYRot(), -85);
			hurt(c, 3, "generic");
			dust(c, "crit", c.p.getEyePosition(), 0.3, 12);
		});
		add(Kind.REACTION, "food poisoning", "that food was off. they feel it about ten seconds later", c -> {
			Triggers.arm(c, On.EAT, 1, 20, n -> n.later(200, m -> {
				noise(m, "entity.hoglin.ambient", m.p.position(), 0.7, 0.6);
				effect(m, "nausea", 200, 0);
				effect(m, "hunger", 200, 1);
				m.later(60, k -> {
					noise(k, "entity.player.burp", k.p.position(), 1, 0.5);
					hurt(k, 2, "generic");
				});
			}));
			return c.p.getFoodData().needsFood();
		});
		add(Kind.BODY, "hiccups", "hiccups. each one is a real little jump, and the last one hurts", c -> {
			for (int i = 0; i < 9; i++) {
				boolean last = i == 8;
				c.later(1 + i * 42 + c.rnd.nextInt(14), n -> {
					noise(n, "entity.frog.ambient", n.p.position(), 1, 1.7);
					Fx.shove(n.p, 0, last ? 0.75 : 0.32, 0);
					if (last) {
						hurt(n, 2, "generic");
					}
				});
			}
			return true;
		});
		add(Kind.REACTION, "static shock", "they touch a door and get a proper electric shock", c -> {
			Triggers.attempt(c, On.TOUCH, 1, 15, n -> {
				BlockPos door = door(n);
				if (door == null || Vec3.atCenterOf(door).distanceTo(n.p.position()) > 5) {
					return false;
				}
				noise(n, "entity.creeper.primed", n.p.position(), 0.8, 2);
				dust(n, "electric_spark", n.offset(0, 0.8, 1.1), 0.3, 25);
				Vec3 way = n.offset(180, 1, 0).subtract(n.p.position());
				Fx.shove(n.p, way.x * 0.6, 0.3, way.z * 0.6);
				return hurt(n, 3, "lightning_bolt");
			});
			return door(c) != null;
		});
		add(Kind.THING, "falling flowerpot", "a flowerpot falls out of the sky onto their head", c -> {
			if (!sky(c, c.p.blockPosition().above())) {
				return false;
			}
			noise(c, "entity.arrow.shoot", c.p.position().add(0, 9, 0), 1.4, 0.5);
			Prop pot = prop(c, c.p.position().add(0, 14, 0), 0, 1, "p=potted_red_tulip", "p");
			c.later(2, n -> pot.glide(n.p.position().add(0, 1.8, 0), 0, 12));
			c.later(15, n -> {
				pot.gone();
				crumbs(n, state("terracotta"), n.p.getEyePosition(), 0.3, 30);
				noise(n, "block.decorated_pot.shatter", n.p.position(), 1.5, 1);
				hurt(n, 4, "falling_block");
				Fx.look(n.p, n.p.getYRot(), 80);
				drop(n, n.p.position().add(0, 2, 0), item("red_tulip", 1), Vec3.ZERO);
			});
			gone(c, 20, pot);
			return true;
		});
		add(Kind.SKY, "personal raincloud", "a small dark cloud follows them about. then it finds its lightning", c -> {
			if (!sky(c, c.p.blockPosition().above(2))) {
				return false;
			}
			Prop cloud = prop(c, c.p.position().add(0, 5, 0), 0, 0.7f, "g=gray_concrete_powder l=light_gray_concrete_powder", ".ggg./ggggg/ggggg/.ggg.", "...../.ll../.lll./.....");
			c.repeat(4, 700, n -> {
				Vec3 at = n.p.position().add(0, 5, 0);
				cloud.glide(at, 0, 8);
				n.level.sendParticles(Fx.particle("falling_water"), at.x, at.y - 0.1, at.z, 6, 0.9, 0, 0.9, 0);
				return true;
			});
			c.later(640, n -> {
				noise(n, "entity.lightning_bolt.thunder", n.p.position(), 1, 1.5);
				dust(n, "electric_spark", n.p.position().add(0, 2, 0), 0.4, 40);
				hurt(n, 5, "lightning_bolt");
				Fx.shove(n.p, 0, 0.45, 0);
			});
			gone(c, 720, cloud);
			return true;
		});
		add(Kind.ANIMAL, "sheep with a grudge", "a sheep remembers what they did. it lines up, and charges", c -> {
			var sheep = c.one(c.watched(net.minecraft.world.entity.animal.sheep.Sheep.class, 16, e -> !e.isNoAi()), false);
			if (sheep == null) {
				return false;
			}
			sheep.getNavigation().stop();
			c.repeat(2, 40, n -> {
				sheep.getLookControl().setLookAt(n.p, 90, 90);
				return true;
			});
			noises(c, sheep.position(), 1.4, "entity.goat.screaming.prepare_ram@1~0.8 entity.ravager.step@20~1 entity.ravager.step@30~1");
			c.repeat(2, 160, n -> {
				if (sheep.isRemoved()) {
					return false;
				}
				sheep.getNavigation().moveTo(n.p, 2.6);
				if (sheep.distanceTo(n.p) < 1.8) {
					Vec3 way = n.p.position().subtract(sheep.position()).normalize();
					noise(n, "entity.goat.ram_impact", n.p.position(), 1.4, 1);
					hurt(n, 4, "generic");
					Fx.shove(n.p, way.x * 1.4, 0.5, way.z * 1.4);
					return false;
				}
				return true;
			});
			return true;
		});
		add(Kind.BODY, "banana skin", "someone has left a banana skin exactly where they're running", c -> {
			Triggers.arm(c, On.SPRINT, 1, 15, n -> n.later(8, m -> {
				Three.slip(m);
				drop(m, m.p.position().add(0, 0.2, 0), item("yellow_dye", "Banana Skin"), Vec3.ZERO);
			}));
			return true;
		});
	}

	private static void paperwork() {
		add(Kind.STORY, "parking fine", "a parking fine on their bed, boat or horse. ignoring it makes it bigger", c -> {
			BlockPos bed = c.pick(s -> s.is(net.minecraft.tags.BlockTags.BEDS));
			BlockPos at = bed == null ? null : c.any(Direction.Plane.HORIZONTAL.stream().map(bed::relative).filter(p -> c.level.getBlockState(p).isAir() && c.level.getBlockState(p.below()).isSolidRender()).toList());
			if (at == null) {
				return false;
			}
			away(c, Vec3.atCenterOf(at), "item.book.page_turn", n -> {
				sign(n, at, "crimson", "PARKING FINE|bed left here|over 8 hours|owed: 4 emeralds");
				n.later(Ctx.hurry ? 60 : 3600, m -> {
					write(m, at, "FINAL NOTICE|still here|owed: 400|emeralds + bed");
					noise(m, "block.anvil.land", Vec3.atCenterOf(at), 0.5, 1.5);
				});
				n.later(Ctx.hurry ? 120 : 7200, m -> {
					write(m, at, "never mind|we lost the|paperwork|- G");
					noise(m, "entity.chicken.ambient", Vec3.atCenterOf(at), 1, 1);
				});
			});
			return true;
		});
		add(Kind.ITEM, "their own diary", "their own diary turns up. they didn't write it, but it knows things", c -> {
			if (c.p.getInventory().getFreeSlot() < 0 || c.p.hasInfiniteMaterials()) {
				return false;
			}
			int deaths = c.p.getStats().getValue(Stats.CUSTOM.get(Stats.DEATHS)), walked = c.p.getStats().getValue(Stats.CUSTOM.get(Stats.WALK_ONE_CM)) / 100;
			noise(c, "item.book.put", c.p.position(), 1, 1);
			return c.p.getInventory().add(book("My Diary", name(c), "Dear Diary,\n\nI walked " + walked + " blocks today. For what.", deaths == 0 ? "I haven't died once.\n\nPeople are starting to talk." : "I have died " + deaths + " times.\n\nI told everyone it was lag.",
					"I think " + someone(c) + " knows about the eggs.\n\nI must hide the eggs.", "If you are reading this, put it back EXACTLY where you found it."));
		});
		add(Kind.ITEM, "terms and conditions", "the terms and conditions for walking about. there's a clause about chickens", c -> {
			if (c.p.getInventory().getFreeSlot() < 0 || c.p.hasInfiniteMaterials()) {
				return false;
			}
			noises(c, c.p.position(), 1, "entity.villager.work_librarian@1~1 block.note_block.bell@12~1");
			return c.p.getInventory().add(book("Terms & Conditions", "Legal", "1. By standing here you have agreed to these terms.", "2. All eggs remain the property of Gerald.", "3. You may not jump more than is reasonable.\n\n(You have.)", "17b. In the event of a cow on your roof, the cow is right."));
		});
		add(Kind.THING, "wanted poster", "a wanted poster with their name on it, for crimes they really did", c -> made(c, 1, 1, 3, "block.wood.hit", (n, s) -> {
			build(n, s, "p=stripped_dark_oak_log", "p", "p");
			put(n, s, 0, 1, 1, "dark_oak_wall_sign[facing=south]");
			int cows = n.p.getStats().getValue(Stats.CUSTOM.get(Stats.MOB_KILLS));
			write(n, s.at(0, 1, 1), "WANTED|" + name(n) + "|" + (cows > 0 ? cows + " victims" : "for loitering") + "|reward: 1 egg");
		}));
		add(Kind.SCREEN, "loading tips", "loading screen tips pop up, and get steadily less helpful", c -> {
			String[] tips = {"Tip: You can open chests by opening them.", "Tip: Creepers are more scared of you than you are of them. No they aren't.", "Tip: If you're lost, try being somewhere else.", "Tip: Behind you."};
			for (int i = 0; i < tips.length; i++) {
				String tip = tips[i];
				c.later(1 + i * 90, n -> Fx.hint(n.p, t(tip, ChatFormatting.YELLOW)));
			}
			c.later(280, n -> noise(n, "entity.chicken.ambient", n.offset(180, 1.5, 0), 1.2, 0.8));
			return true;
		});
		add(Kind.SCREEN, "free trial", "the real Minecraft demo screen comes up and thanks them for trying the game", c -> {
			Fx.send(c.p, new ClientboundGameEventPacket(ClientboundGameEventPacket.DEMO_EVENT, 0));
			c.later(200, n -> Fx.hint(n.p, t("Your free trial ends in 3 minutes")));
			return true;
		});
		add(Kind.GAME, "satisfaction survey", "a survey: how was your crafting today? answering in chat gets a reply", c -> {
			Fx.chat(c.p, t("How was your crafting today? Reply GOOD or BAD.", ChatFormatting.AQUA));
			Triggers.hear(c, "good", 3, n -> {
				Fx.chat(n.p, t("We have written down \"adequate\".", ChatFormatting.AQUA));
				toss(n, n.offset(0, 4, 2), item("cookie", "Loyalty Cookie"));
			});
			Triggers.hear(c, "bad", 3, n -> {
				Fx.chat(n.p, t("Sorry to hear that. A chicken has been told off.", ChatFormatting.AQUA));
				noise(n, "entity.chicken.hurt", n.offset(120, 5, 0), 1.2, 1);
			});
			return true;
		});
		add(Kind.GAME, "treasure map", "a note with real directions to a real buried chest", c -> {
			if (c.p.getInventory().getFreeSlot() < 0 || c.p.hasInfiniteMaterials()) {
				return false;
			}
			Site s = site(c, 3, 3, 2, 0, 180, 16, 34);
			if (s == null || !Real.wild(c.level.getBlockState(s.at(0, -2, -1)))) {
				return false;
			}
			ground(c, s, "r=red_sand", "r.r/.r./r.r");
			BlockPos box = s.at(0, -2, -1);
			Real.swap(c, box, state("barrel[facing=up]"));
			fill(c, box, item("emerald", 3), item("golden_carrot", 4), item("cookie", 6), item("paper", "Well Dug", "you missed a bit", "- G"));
			BlockPos from = c.p.blockPosition();
			int x = box.getX() - from.getX(), z = box.getZ() - from.getZ();
			noise(c, "ui.cartography_table.take_result", c.p.position(), 1, 1);
			return c.p.getInventory().add(item("map", "Treasure Map", "stand where you are now", Math.abs(x) + " steps " + (x > 0 ? "east" : "west"), Math.abs(z) + " steps " + (z > 0 ? "south" : "north"), "X marks the spot. dig 2 down"));
		});
	}

	private static void oddities() {
		add(Kind.ITEM, "the potato", "a potato that comes back every time they throw it away. it's getting upset", c -> {
			if (c.p.getInventory().getFreeSlot() < 0 || c.p.hasInfiniteMaterials()) {
				return false;
			}
			String[] names = {"Potato", "Potato (Hurt)", "Potato (Why)", "Potato (I Came Back)", "Potato (We're Family Now)"};
			int[] next = {0};
			c.p.getInventory().add(item("potato", names[0]));
			c.repeat(40, 24000, n -> {
				boolean here = false;
				for (int i = 0; i < n.p.getInventory().getContainerSize(); i++) {
					here |= n.p.getInventory().getItem(i).getHoverName().getString().startsWith("Potato");
				}
				if (!here && n.p.containerMenu == n.p.inventoryMenu && n.p.getInventory().getFreeSlot() >= 0) {
					n.level.getEntitiesOfClass(ItemEntity.class, n.p.getBoundingBox().inflate(40), e -> e.getItem().getHoverName().getString().startsWith("Potato (") || e.getItem().getHoverName().getString().equals("Potato") && e.getItem().getCount() == 1 && next[0] == 0 && e.getOwner() == n.p).forEach(Entity::discard);
					n.p.getInventory().add(item("potato", names[++next[0]]));
					noise(n, "entity.item.pickup", n.p.position(), 0.6, 0.7);
				}
				return next[0] < names.length - 1;
			});
			return true;
		});
		add(Kind.SCREEN, "cow's eye view", "for five seconds they're looking out through a cow. it's looking at them", c -> {
			Animal cow = c.one(c.watched(Animal.class, 20, a -> a.distanceTo(c.p) > 4), false);
			if (cow == null) {
				return false;
			}
			effect(c, "resistance", 140, 4);
			c.repeat(1, 100, n -> {
				cow.getNavigation().stop();
				cow.getLookControl().setLookAt(n.p, 90, 90);
				return true;
			});
			Fx.send(c.p, new ClientboundSetCameraPacket(cow));
			c.undo(100, n -> {
				Fx.send(n.p, new ClientboundSetCameraPacket(n.p));
				noise(n, "entity.cow.ambient", n.p.position(), 1, 1);
			});
			return true;
		});
		add(Kind.STORY, "creeping snowman", "a snowman outside. he's closer every time they look away. at the end he has a sign", c -> {
			Site s = site(c, 1, 1, 3, 0, 70, 14, 22);
			if (s == null) {
				return false;
			}
			BlockPos[] at = {s.base()};
			raise(c, at[0]);
			int[] moves = {0};
			c.repeat(30, 24000, n -> {
				if (n.level.dimension() != c.level.dimension() || !offscreen(n, Vec3.atCenterOf(at[0].above())) && !Ctx.hurry) {
					return true;
				}
				double far = Math.max(3, n.p.position().distanceTo(Vec3.atCenterOf(at[0])) - 4);
				Site next = site(n, 1, 1, 3, 180, 180, (int) far, (int) far + 2);
				if (next == null || !offscreen(n, Vec3.atCenterOf(next.base().above()))) {
					return true;
				}
				for (int y = 2; y >= 0; y--) {
					if (Real.ours(n.level, at[0].above(y))) {
						Real.swap(n, at[0].above(y), Blocks.AIR.defaultBlockState());
					}
				}
				at[0] = next.base();
				raise(n, at[0]);
				noise(n, "block.snow.step", Vec3.atCenterOf(at[0]), 1, 0.7);
				if (++moves[0] >= 5 || far <= 3) {
					BlockPos beside = at[0].relative(towards(n, at[0]).getClockWise());
					sign(n, beside, "spruce", "|do you have|a carrot");
					return false;
				}
				return true;
			});
			return true;
		});
		add(Kind.SOUND, "theme tune", "they get their own theme tune. it plays whenever they open something, a bit longer each time", c -> {
			String[] parts = "11:3 11:3 11:3 16:8 15:3 13:3 11:3 20:10".split(" ");
			int[] times = {1};
			Triggers.arm(c, On.OPEN, 7, 15, n -> tune(n, "trumpet", String.join(" ", java.util.Arrays.copyOf(parts, Math.min(parts.length, ++times[0]))), n.p.position(), 1));
			return true;
		});
		add(Kind.SOUND, "sports commentary", "a commentator describes what they're doing, badly, above the hotbar", c -> {
			c.repeat(70, 700, n -> {
				String what = n.p.isSprinting() ? "And they're off! Running, for some reason!" : n.p.isShiftKeyDown() ? "They've gone small. Bold choice." : n.p.isInWater() ? "They're wet now, Dave." : !n.p.onGround() ? "AIRBORNE! The crowd goes mild!" : n.moving() ? "Walking. Left foot. Right foot. Textbook." : "They've stopped. Is this tactical, Dave?";
				Fx.hint(n.p, t(what, ChatFormatting.GOLD));
				noise(n, "entity.villager.ambient", n.offset(180, 5, 2), 0.7, 1.3);
				return true;
			});
			return true;
		});
		add(Kind.BODY, "moon legs", "they jump and just keep going. everyone can see it", c -> {
			Fx.stat(c, Attributes.JUMP_STRENGTH, 1.1, Operation.ADD_MULTIPLIED_TOTAL, 500);
			Fx.stat(c, Attributes.GRAVITY, -0.6, Operation.ADD_MULTIPLIED_TOTAL, 500);
			Triggers.arm(c, On.JUMP, 4, 1, n -> noise(n, "entity.slime.jump", n.p.position(), 1, 0.7));
			return true;
		});
		add(Kind.REACTION, "skill level up", "a role-playing game breaks out: WALKING is now level 2", c -> {
			String[][] ups = {{"JUMP", "Jumping"}, {"OPEN", "Opening Things"}, {"BREAK", "Hitting Rocks"}, {"SNEAK", "Being Short"}, {"EAT", "Chewing"}};
			for (String[] up : ups) {
				Triggers.arm(c, On.valueOf(up[0]), 1, 10, n -> {
					Fx.title(n.p, t(""), t(up[1] + " increased to level " + n.between(2, 4), ChatFormatting.GREEN), 40);
					Fx.play(n.p, "entity.player.levelup", n.p.position(), 0.7f, 1);
				});
			}
			return true;
		});
		add(Kind.THING, "phone box", "a red phone box, and it's ringing. picking up is a mistake", c -> made(c, 1, 1, 4, "block.note_block.bell", (n, s) -> {
			build(n, s, "r=red_concrete g=red_stained_glass l=redstone_lamp[lit=true]", "r", "g", "l");
			put(n, s, 0, 1, 1, "stone_button[face=wall,facing=south]");
			BlockPos phone = s.at(0, 1, 1);
			Real.gadget(n, "phone", phone);
			int[] rings = {0};
			n.repeat(60, 2400, m -> {
				if (m.p.position().distanceTo(Vec3.atCenterOf(phone)) < 40 && rings[0]++ < 30 && Real.gadget(m, "phone", 60) != null) {
					for (int i = 0; i < 6; i++) {
						m.later(1 + i * 2, k -> noise(k, "block.note_block.bell", Vec3.atCenterOf(phone), 1.3, 1.6));
					}
				}
				return true;
			});
		}));
		Real.onTouch("phone", (c, pos) -> {
			noise(c, "block.wooden_button.click_on", Vec3.atCenterOf(pos), 1, 1);
			String[] calls = {"hello? is the cow there?|...no?|then why is it on your roof", "your call is important to us|you are number 4,012 in the queue|cluck cluck cluck", "we've been trying to reach you|about your bed's extended warranty", "don't turn around|...|you turned around"};
			int when = 15;
			for (String line : c.any(List.of(calls)).split("\\|")) {
				c.later(when, n -> {
					Fx.hint(n.p, t("\"" + line + "\"", ChatFormatting.WHITE));
					noise(n, "entity.villager.ambient", Vec3.atCenterOf(pos), 0.7, 1.7);
				});
				when += 55;
			}
			c.later(when, n -> noise(n, "block.wooden_button.click_off", Vec3.atCenterOf(pos), 1, 0.8));
		});
		add(Kind.FRIEND, "swap places", "they blink and they're standing where their friend was. so is the friend", c -> {
			var f = c.any(c.friends().stream().filter(o -> o.level() == c.level && o.distanceTo(c.p) < 60 && o.distanceTo(c.p) > 4 && !o.isPassenger() && io.github.somethingsoff.Director.allowed(o) && steady(o)).toList());
			if (f == null || !steady(c.p) || c.p.isPassenger()) {
				return false;
			}
			Vec3 mine = c.p.position(), theirs = f.position();
			c.p.teleportTo(theirs.x, theirs.y, theirs.z);
			f.teleportTo(mine.x, mine.y, mine.z);
			for (var who : List.of(c.p, f)) {
				noise(new Ctx(who), "entity.enderman.teleport", who.position(), 1, 1.2);
				dust(new Ctx(who), "portal", who.position().add(0, 1, 0), 0.4, 30);
			}
			return true;
		});
	}

	private static boolean steady(net.minecraft.server.level.ServerPlayer p) {
		return io.github.somethingsoff.Safe.footing(new Ctx(p));
	}

	private static void achievements() {
		moment("Oxygen Thief", "stood still for a while", On.IDLE, "clock");
		moment("Property Damage", "broke a block", On.BREAK, "iron_pickaxe");
		moment("Hydrated", "got in some water", On.WATER, "water_bucket");
		moment("Personal Space", "stood too close to a friend", On.CLOSE_FRIEND, "leather_boots");
		moment("Ow", "got hurt", On.HURT, "bone");
	}

	private static void moment(String title, String when, On on, String icon) {
		add(Kind.ACHIEVEMENT, title, "an achievement when they've " + when + ": " + title, c -> {
			if (on == On.CLOSE_FRIEND && c.friends().isEmpty()) {
				return false;
			}
			Triggers.arm(c, on, 1, 20, n -> Fx.toast(n, Fx.item(icon), title, AdvancementType.TASK));
			return true;
		});
	}

	/** Three snowballs high, looking right at them. */
	private static void raise(Ctx c, BlockPos at) {
		Real.put(c, at, Blocks.SNOW_BLOCK.defaultBlockState());
		Real.put(c, at.above(), Blocks.SNOW_BLOCK.defaultBlockState());
		Real.put(c, at.above(2), state("carved_pumpkin[facing=" + towards(c, at).getName() + "]"));
	}

}
