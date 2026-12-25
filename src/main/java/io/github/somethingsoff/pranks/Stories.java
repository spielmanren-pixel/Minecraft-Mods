package io.github.somethingsoff.pranks;

import io.github.somethingsoff.Ctx;
import io.github.somethingsoff.Fx;
import io.github.somethingsoff.Kind;
import io.github.somethingsoff.Library;
import io.github.somethingsoff.Triggers;
import io.github.somethingsoff.Triggers.On;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Little plays in several scenes, spread over ten minutes to an hour. */
public final class Stories {
	private Stories() {
	}

	@SafeVarargs
	private static void story(int level, String id, String text, double minutesApart, Consumer<Ctx>... scenes) {
		Library.add(level, Kind.STORY, id, text, c -> {
			if (id.contains("storm") && !Skies.DRY.test(c)) {
				return false;
			}
			for (int i = 0; i < scenes.length; i++) {
				// Never quite on the beat, so nobody spots the timing.
				int wait = (int) (i * minutesApart * 1200) + (i == 0 ? 1 : c.rnd.nextInt(400) + 1);
				c.later(wait, scenes[i]);
			}
			return true;
		});
	}

	/** Sounds from a direction: angle, distance, volume, then "sound@tick~pitch" steps. */
	private static Consumer<Ctx> hear(double angle, double distance, double up, float volume, String steps) {
		return n -> Sounds.story(n, steps, volume, n.offset(angle, distance, up));
	}

	private static Consumer<Ctx> see(String mob, double angle, int near, int far, int seconds, double gone, Consumer<Entity> setup) {
		return n -> soon(n, 12, m -> {
			Vec3 at = m.standing(angle, 45, near, far);
			return at != null && Fx.ghost(m, Fx.mob(mob), at, seconds * 20, gone, true, setup) != null;
		});
	}

	/** If there's nowhere they'd see it just now, it tries again every ten seconds, so a story doesn't lose its middle. */
	private static void soon(Ctx n, int tries, Predicate<Ctx> scene) {
		if (!scene.test(n) && tries > 0) {
			n.later(200, m -> soon(m, tries - 1, scene));
		}
	}

	private static Consumer<Ctx> see(String mob, double angle, int near, int far, int seconds, double gone) {
		return see(mob, angle, near, far, seconds, gone, e -> {
		});
	}

	private static Consumer<Ctx> item(String item, String name, int near, int far) {
		return see("item", 0, near, far, 60, 2, e -> ((ItemEntity) e).setItem(name == null ? new ItemStack(Fx.item(item)) : Fx.named(new ItemStack(Fx.item(item)), name)));
	}

	private static Consumer<Ctx> put(String block, int near, int far) {
		return n -> soon(n, 12, m -> {
			Vec3 at = m.standing(0, 70, near, far);
			if (at == null || !m.level.getBlockState(BlockPos.containing(at)).isAir()) {
				return false;
			}
			Fx.fakeBlock(m, BlockPos.containing(at), Fx.block(block).defaultBlockState(), 2400, true);
			return true;
		});
	}

	private static Consumer<Ctx> toast(String icon, String words) {
		return n -> Fx.toast(n, Fx.item(icon), words, AdvancementType.TASK);
	}

	private static Consumer<Ctx> title(String big, String small) {
		return n -> Fx.title(n.p, Component.literal(big), Component.literal(small), 70);
	}

	private static Consumer<Ctx> bar(String words, float full) {
		return n -> Words.bar(n, words, full, BossEvent.BossBarColor.GREEN, 200);
	}

	@SafeVarargs
	private static Consumer<Ctx> all(Consumer<Ctx>... parts) {
		return n -> List.of(parts).forEach(part -> part.accept(n));
	}

	public static void add() {
		story(3, "the lost miner", "someone is digging towards them. In the end they come up, look round, and go home", 4,
				hear(140, 10, -3, 0.5f, "block.stone.hit@0~0.5 block.stone.hit@6~0.5 block.stone.hit@12~0.5 block.stone.break@18~0.8"),
				hear(140, 8, -3, 0.6f, "block.stone.hit@0~0.5 block.stone.hit@6~0.5 block.stone.hit@12~0.5 block.stone.break@18~0.8 entity.villager.no@34~0.8"),
				hear(150, 6, -2, 0.7f, "block.stone.hit@0~0.5 block.stone.hit@6~0.5 block.stone.break@12~0.8 block.stone.hit@18~0.5 block.stone.break@24~0.8"),
				hear(170, 4, -2, 0.8f, "block.gravel.break@0~0.8 block.gravel.break@10~0.8 entity.villager.ambient@24~0.8"),
				see("villager", 30, 11, 16, 25, 6, e -> ((Mob) e).setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Fx.item("iron_pickaxe")))),
				hear(160, 6, 0, 0.6f, "entity.villager.no@0~0.8 block.wood.step@16~1 block.wood.step@23~1 block.wood.step@30~1 block.wooden_door.close@44~1"));
		String[] band = {"bass", "snare", "harp", "flute", "bell"};
		story(3, "the midnight band", "a far-off tune gains one instrument every few minutes, until the last one is terrible", 3,
				n -> play(n, band, 1), n -> play(n, band, 2), n -> play(n, band, 3), n -> play(n, band, 4), n -> play(n, band, 5),
				all(n -> play(n, band, 5), n -> Sounds.tune(n, "didgeridoo", "7:6 5:6 14:6 11:6 17:6 12:6 9:12", n.offset(110, 10, 2), 1.2f)),
				hear(110, 11, 2, 0.9f, "entity.villager.no@0~1 entity.villager.no@12~1.2 block.wooden_door.close@30~1"));
		story(3, "the postman", "someone keeps trying to deliver something. It's an egg", 5,
				hear(170, 6, 0, 0.7f, "block.gravel.step@0~1 block.gravel.step@7~1 block.gravel.step@14~1 entity.zombie.attack_wooden_door@28~1.7 entity.zombie.attack_wooden_door@36~1.7"),
				hear(170, 6, 0, 0.7f, "block.gravel.step@0~1 block.gravel.step@7~1 entity.zombie.attack_wooden_door@20~1.6 entity.zombie.attack_wooden_door@28~1.6 entity.villager.no@50~1 block.gravel.step@64~1 block.gravel.step@71~1"),
				item("paper", "Sorry We Missed You", 5, 8),
				hear(160, 5, 0, 0.8f, "block.gravel.step@0~1 block.gravel.step@7~1 block.wool.fall@20~1 block.gravel.step@34~1.2 block.gravel.step@38~1.2 block.gravel.step@42~1.2"),
				item("egg", null, 4, 7));
		story(3, "moving house", "somebody moves in next door, breaks something, and is quiet about it", 4,
				hear(120, 8, 0, 0.7f, "block.wooden_door.open@0~1 block.wood.step@14~1 block.wood.step@21~1 block.barrel.close@36~1"),
				hear(120, 8, 0, 0.7f, "block.grindstone.use@0~0.5 block.wood.step@30~0.8 block.grindstone.use@40~0.5 block.chest.close@70~1"),
				hear(120, 8, 1, 0.8f, "block.wood.hit@0~1 block.wood.hit@8~1 block.wood.hit@16~1 entity.villager.hurt@22~1"),
				hear(120, 8, 1, 0.9f, "block.wood.step@0~1 block.wood.step@7~1 block.glass.break@16~1 block.wood.step@60~1 block.wood.step@80~1"),
				hear(120, 8, 1, 0.6f, "item.brush.brushing.generic@0~1 item.brush.brushing.generic@14~1 item.brush.brushing.generic@28~1"));
		story(2, "the cat who stayed", "a cat gets a little nearer every few minutes, purrs once, and leaves", 4,
				hear(110, 11, 0, 0.4f, "entity.cat.ambient@0~1"), hear(130, 9, 0, 0.4f, "entity.cat.ambient@0~1.1"), hear(150, 6, 0, 0.4f, "entity.cat.ambient@0~1"),
				hear(170, 3, 0, 0.4f, "entity.cat.purr@0~1 entity.cat.purr@30~1"), hear(120, 11, 0, 0.4f, "entity.cat.ambient@0~0.9"));
		story(3, "the rival builder", "someone nearby is building faster than them, finishes, and celebrates", 3,
				hear(100, 10, 0, 0.7f, "block.stone.place@0~1 block.stone.place@16~1 block.stone.place@32~1"),
				hear(100, 10, 1, 0.7f, "block.stone.place@0~1 block.stone.place@9~1 block.stone.place@18~1 block.stone.place@27~1 block.stone.place@36~1"),
				hear(100, 10, 2, 0.7f, "block.stone.place@0~1 block.stone.place@5~1 block.stone.place@10~1 block.stone.place@15~1 block.stone.place@20~1 block.stone.place@25~1 block.stone.place@30~1"),
				hear(100, 10, 3, 0.8f, "block.glass.place@0~1 block.glass.place@6~1 block.wooden_door.open@24~1 block.wooden_door.close@34~1"),
				all(hear(100, 9, 0, 0.9f, "entity.villager.celebrate@0~1 entity.villager.celebrate@10~1.1"), put("lantern", 7, 11)));
		story(2, "the slow train", "a minecart comes closer over twelve minutes, goes underneath them, and away again", 3,
				hear(60, 13, -3, 0.4f, "entity.minecart.riding@0~0.8"), hear(50, 8, -3, 0.4f, "entity.minecart.riding@0~0.9"), hear(0, 2, -4, 0.5f, "entity.minecart.riding@0~1"),
				hear(-130, 8, -3, 0.4f, "entity.minecart.riding@0~0.9"), hear(-120, 13, -3, 0.4f, "entity.minecart.riding@0~0.8 block.note_block.flute@30~1.4"));
		story(4, "the egg", "an egg turns up. Something hatches from it. It grows. It tells its friends", 5,
				put("turtle_egg", 6, 9),
				hear(150, 5, 0, 0.7f, "entity.turtle.egg_crack@0~1 entity.turtle.egg_crack@20~1 entity.turtle.egg_break@40~1"),
				see("chicken", 0, 9, 13, 30, 5, e -> Walkers.scale(e, 0.5)),
				see("chicken", 0, 11, 15, 30, 6),
				see("chicken", 0, 13, 17, 30, 7, e -> Walkers.scale(e, 1.8)),
				n -> ring(n, "chicken", 7, 9, 13, 400));
		story(2, "the storm that never comes", "it keeps nearly starting to rain", 5,
				n -> gloom(n, 0.25f, 200), hear(60, 12, 4, 0.4f, "entity.lightning_bolt.thunder@0~0.6"), n -> gloom(n, 0.4f, 300),
				all(hear(60, 10, 4, 0.5f, "entity.lightning_bolt.thunder@0~0.6"), n -> gloom(n, 0.6f, 160)), hear(0, 5, 2, 0.4f, "block.pointed_dripstone.drip_water@0~1"));
		story(4, "red carpet", "a carpet is rolled out in front of them, bit by bit. The applause is a bit much", 1,
				n -> carpet(n, 3), n -> carpet(n, 6), all(n -> carpet(n, 10), hear(0, 7, 1, 0.8f, "entity.villager.celebrate@0~1 entity.villager.celebrate@4~1.2 entity.villager.celebrate@9~0.9 entity.firework_rocket.launch@20~1")));
		story(3, "the argument downstairs", "two villagers fall out under the floor. One storms off. Later there's a flower", 3,
				hear(20, 3, -4, 0.7f, "entity.villager.ambient@0~1 entity.villager.no@16~0.8 entity.villager.ambient@30~1.1"),
				hear(20, 3, -4, 0.8f, "entity.villager.no@0~1 entity.villager.no@10~0.8 entity.villager.no@18~1.1 entity.villager.no@24~0.8"),
				hear(20, 3, -4, 0.9f, "entity.villager.no@0~1.2 block.glass.break@14~1 entity.villager.hurt@20~0.8 block.wooden_door.close@40~0.8"),
				hear(20, 3, -4, 0.5f, "item.brush.brushing.generic@0~1 item.brush.brushing.generic@16~1 entity.villager.ambient@50~0.6"),
				put("poppy", 4, 8),
				hear(20, 3, -4, 0.6f, "block.wooden_door.open@0~1 entity.villager.ambient@16~0.9 entity.villager.yes@34~1.1 entity.villager.yes@44~0.9"));
		story(4, "the understudy", "someone who looks like them is learning to be them", 5,
				n -> twin(n, 24, 30, 13), n -> twin(n, 17, 22, 10), hear(180, 4, 0, 0.5f, "block.grass.step@0~1 block.grass.step@6~1 block.grass.step@12~1"),
				n -> Triggers.arm(n, On.JUMP, 3, 4, m -> m.later(8, x -> Fx.play(x.p, "block.grass.fall", x.offset(180, 4, 0), 0.7f, 1))),
				n -> twin(n, 9, 13, 6), toast("player_head", "Thank You, That Will Be All"));
		story(2, "the garden", "flowers come up around them over fifteen minutes, until they check", 3,
				put("dandelion", 6, 10), all(put("poppy", 6, 10), put("dandelion", 6, 10)), all(put("azure_bluet", 6, 11), put("oxeye_daisy", 6, 11), put("poppy", 6, 11)),
				all(put("cornflower", 5, 11), put("poppy", 5, 11), put("allium", 5, 11), put("dandelion", 5, 11)), hear(120, 5, 0, 0.5f, "item.bottle.empty@0~1 item.bottle.empty@20~1"));
		story(5, "the interview", "a job interview they didn't apply for. They don't get the job", 0.4,
				title("Thank you for coming in", "Please don't be nervous"), n -> ring(n, "villager", 3, 4, 7, 1400), title("Your greatest weakness?", "Take your time"),
				hear(0, 3, 1, 0.9f, "entity.villager.ambient@0~1 entity.villager.ambient@14~0.8"), title("Interesting", "He wrote something down"), hear(0, 3, 1, 1, "item.book.page_turn@0~1 item.book.page_turn@20~1"),
				title("We'll let you know", "(We won't)"), toast("paper", "Position Filled by Gerald"));
		story(4, "haunted by a cow", "moo. Moo from below. Moo from above. A cow, floating. It was fine all along", 3,
				hear(150, 8, 0, 0.6f, "entity.cow.ambient@0~1"), hear(0, 2, -5, 0.7f, "entity.cow.ambient@0~0.7"), hear(0, 2, 7, 0.7f, "entity.cow.ambient@0~1.2"),
				n -> {
					Vec3 at = n.offset(0, 14, 5);
					Entity e = Fx.ghost(n, Fx.mob("cow"), at, 220, 3, true, x -> x.setNoGravity(true));
				},
				see("cow", 0, 9, 13, 40, 5), hear(180, 2, 0, 0.8f, "entity.cow.ambient@0~1 entity.generic.eat@24~1"));
		story(5, "limited offer", "a wandering trader follows them about with an offer that keeps getting worse", 1,
				n -> trader(n, "One Emerald", 16, 20), n -> trader(n, "Two Emeralds", 12, 16), n -> trader(n, "Nine Emeralds", 9, 12), n -> trader(n, "All The Emeralds", 6, 8),
				n -> trader(n, "Fine. Keep Your Emeralds", 14, 20), toast("emerald", "Missed Out"));
		story(3, "the clock", "a clock ticks. Then a bit faster. Then backwards. Then it's Thursday", 4,
				n -> ticks(n, 10, 12, 1), n -> ticks(n, 14, 10, 1.05f), n -> ticks(n, 24, 5, 1.15f), all(n -> ticks(n, 8, 20, 0.7f), hear(100, 10, 2, 0.8f, "block.bell.use@165~0.5")));
		story(4, "the visitors", "one chicken watches them. Later, two. Then four. Then eight", 5,
				n -> flock(n, 1), n -> flock(n, 2), n -> flock(n, 4), n -> flock(n, 8), hear(180, 4, 0, 0.7f, "entity.chicken.ambient@0~1 entity.chicken.ambient@6~1.1 entity.chicken.ambient@12~0.9 entity.villager.no@30~1"));
		story(2, "the leak", "a drip gets worse for ten minutes, then somebody fixes it badly", 2.5,
				hear(70, 6, 3, 0.6f, "block.pointed_dripstone.drip_water@0~1"),
				hear(70, 6, 3, 0.6f, "block.pointed_dripstone.drip_water@0~1 block.pointed_dripstone.drip_water@20~1 block.pointed_dripstone.drip_water@40~1"),
				hear(70, 6, 3, 0.6f, "block.pointed_dripstone.drip_water@0~1 block.pointed_dripstone.drip_water@8~1 block.pointed_dripstone.drip_water@16~1 block.pointed_dripstone.drip_water@24~1 item.bucket.fill@34~1"),
				hear(70, 6, 3, 0.6f, "block.metal.hit@0~0.9 block.metal.hit@10~0.9 block.metal.hit@20~0.9 entity.generic.splash@34~1"),
				hear(70, 6, 3, 0.5f, "block.wool.place@0~1 block.wool.place@10~1"));
		story(3, "the loud neighbour", "music comes through the floor. If they sneak, it's turned off at once, with an apology", 5,
				Stories::neighbour, Stories::neighbour, Stories::neighbour, hear(0, 2, -4, 0.7f, "entity.villager.ambient@0~0.8 block.wooden_door.close@24~1"));
		story(4, "the wrong world", "one by one, small things from other dimensions turn up", 4,
				hear(100, 9, 0, 0.7f, "ambient.nether_wastes.additions@0~1"), put("warped_fungus", 7, 11), n -> n.repeat(4, 300, m -> {
					Fx.puff(m.p, Fx.particle("ash"), m.offset(m.between(-60, 60), m.between(3, 8), 2.5), 1, 4);
					return true;
				}), put("chorus_flower", 7, 11), see("strider", 0, 14, 20, 30, 9), hear(180, 5, 1, 0.8f, "block.portal.travel@0~1.6"));
		story(4, "the fan", "a villager is their biggest fan, and wants an autograph", 4,
				n -> Triggers.arm(n, On.BREAK, 4, 4, m -> Fx.play(m.p, "entity.villager.celebrate", m.offset(160, 9, 0), 0.5f, 1.2f)),
				see("villager", 0, 16, 20, 30, 10), see("villager", 0, 10, 14, 30, 6, e -> ((Mob) e).setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Fx.item("feather")))),
				item("paper", "Please Sign Here", 4, 7), hear(170, 8, 0, 0.8f, "entity.villager.celebrate@0~1.2 entity.villager.celebrate@10~1.4 block.grass.step@24~1 block.grass.step@27~1 block.grass.step@30~1"));
		story(5, "software update", "the cows are being updated. It doesn't go well", 0.3,
				bar("Updating cows (1 of 9)", 0.1f), bar("Updating cows (4 of 9)", 0.45f), bar("Updating cows (4 of 9)", 0.4f), bar("Do not turn off your cows", 0.8f), bar("Cows updated. 2 errors", 1),
				n -> n.around(Mob.class, 24, m -> true).forEach(m -> Fx.disguise(n, m, 600, e -> {
					e.setCustomName(Component.literal("Dinnerbone"));
					e.setCustomNameVisible(false);
				})), toast("cow_spawn_egg", "Cow 2.0"));
		story(5, "the auction", "their own things are auctioned off in front of them", 0.35,
				title("Lot 1", "One slightly used hero"), hear(0, 5, 1, 1, "entity.villager.yes@0~1 entity.villager.yes@16~1.2 entity.villager.yes@28~0.9"), title("Going once", ""), hear(0, 4, 1, 1, "block.anvil.land@0~1.6"),
				title("Going twice", ""), hear(0, 4, 1, 1, "block.anvil.land@0~1.6 entity.goat.screaming.ambient@30~1"), title("Sold!", "To the goat, for one wheat"));
		story(3, "the tortoise", "the same turtle is a tiny bit further along every time they look, for half an hour", 5,
				turtle(18), turtle(16), turtle(14), turtle(12), turtle(10), turtle(8), hear(170, 3, 0, 0.6f, "entity.player.levelup@0~0.6"));
		story(3, "somebody's cooking", "somebody nearby cooks a meal, burns it, and eats it anyway", 3,
				hear(110, 6, 0, 0.6f, "block.wood.hit@0~1.8 block.wood.hit@4~1.8 block.wood.hit@8~1.8 block.wood.hit@12~1.8 block.wood.hit@16~1.8"),
				hear(110, 6, 0, 0.6f, "item.flintandsteel.use@0~1 block.smoker.smoke@14~1 block.smoker.smoke@34~1"),
				hear(110, 6, 0, 0.7f, "block.fire.extinguish@0~1 block.note_block.pling@12~2 block.note_block.pling@16~2 block.note_block.pling@20~2 entity.villager.no@40~1"),
				hear(110, 6, 0, 0.6f, "entity.generic.eat@0~1 entity.generic.eat@6~1 entity.generic.eat@12~1 entity.villager.no@34~0.8 entity.generic.eat@50~1"));
		story(4, "the census", "someone is counting them, gets it wrong, and starts again", 3,
				n -> Fx.hint(n.p, Component.literal("1")), see("villager", 0, 12, 16, 20, 8, e -> ((Mob) e).setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Fx.item("writable_book")))),
				n -> Fx.hint(n.p, Component.literal("2")), hear(150, 8, 0, 0.7f, "item.book.page_turn@0~1 entity.villager.no@14~1 item.book.page_turn@30~1"), n -> Fx.hint(n.p, Component.literal("1")));
	}

	private static Consumer<Ctx> turtle(int away) {
		return see("turtle", 0, away, away + 2, 200, 4);
	}

	private static void play(Ctx n, String[] band, int many) {
		for (int i = 0; i < many; i++) {
			Sounds.tune(n, band[i], i == 1 ? "12:12 12:12 12:12 12:12 12:12" : "6:6 10:6 13:6 10:6 11:6 15:6 13:12 6:6", n.offset(110, 10, 2), 0.7f);
		}
	}

	private static void ring(Ctx n, String mob, int many, int near, int far, int ticks) {
		for (int i = 0; i < many; i++) {
			Vec3 at = n.standing(i * 360.0 / many, 12, near, far);
			if (at != null) {
				Fx.ghost(n, Fx.mob(mob), at, ticks, near * 0.5, true, e -> {
				});
			}
		}
	}

	private static void flock(Ctx n, int many) {
		for (int i = 0; i < many; i++) {
			see("chicken", 0, 10, 16, 40, 6).accept(n);
		}
	}

	private static void gloom(Ctx n, float rain, int ticks) {
		if (n.level.isRaining()) {
			return;
		}
		// Clouds over without the rain starting properly.
		Fx.send(n.p, new net.minecraft.network.protocol.game.ClientboundGameEventPacket(net.minecraft.network.protocol.game.ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, rain));
		Fx.send(n.p, new net.minecraft.network.protocol.game.ClientboundGameEventPacket(net.minecraft.network.protocol.game.ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, rain * 0.6f));
		n.undo(ticks, m -> Fx.realRain(m.p));
	}

	private static void carpet(Ctx n, int length) {
		Vec3 from = n.floor(n.offset(0, 3, 0));
		if (from == null) {
			return;
		}
		var path = n.path(from, n.offset(0, 3 + length, 0), 1);
		for (int i = 0; i < path.size(); i++) {
			BlockPos pos = BlockPos.containing(path.get(i));
			n.later(1 + i * 4, m -> {
				if (m.level.getBlockState(pos).isAir()) {
					Fx.fakeBlock(m, pos, Fx.block("red_carpet").defaultBlockState(), 700, false);
					Fx.play(m.p, "block.wool.place", Vec3.atCenterOf(pos), 0.7f, 1);
				}
			});
		}
	}

	private static void twin(Ctx n, int near, int far, double gone) {
		Vec3 at = n.standing(0, 45, near, far);
		if (at != null) {
			Fx.ghost(n, Fx.mob("mannequin"), at, 400, gone, true, e -> Fx.lookLike(e, n.p));
		}
	}

	private static void trader(Ctx n, String words, int near, int far) {
		see("wandering_trader", 0, near, far, 25, near * 0.5, e -> {
			e.setCustomName(Component.literal(words));
			e.setCustomNameVisible(true);
		}).accept(n);
		Fx.play(n.p, "entity.wandering_trader.ambient", n.offset(0, 8, 1), 0.9f, 1);
	}

	private static void ticks(Ctx n, int many, int apart, float pitch) {
		for (int i = 0; i < many; i++) {
			float now = i % 2 == 0 ? pitch : pitch * 0.85f;
			n.later(1 + i * apart, m -> Fx.play(m.p, "block.lever.click", m.offset(100, 5, 1), 0.5f, now * 1.4f));
		}
	}

	private static void neighbour(Ctx n) {
		boolean[] on = {true};
		String[] beat = "6 13 6 15 6 13 11 10".split(" ");
		Triggers.arm(n, On.SNEAK, 1, 1, m -> {
			if (on[0]) {
				on[0] = false;
				Sounds.story(m, "block.lever.click@0~1 entity.villager.no@12~0.7", 0.7f, m.offset(0, 2, -4));
			}
		});
		for (int i = 0; i < 96; i++) {
			int note = Integer.parseInt(beat[i % beat.length]);
			n.later(1 + i * 6, m -> {
				if (on[0]) {
					Fx.play(m.p, "block.note_block.bass", m.offset(0, 2, -4), 0.7f, Sounds.pitch(note));
				}
			});
		}
		n.later(600, m -> on[0] = false);
	}
}
