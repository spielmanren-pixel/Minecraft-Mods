package io.github.somethingsoff.pranks;

import io.github.somethingsoff.Ctx;
import io.github.somethingsoff.Fx;
import io.github.somethingsoff.Kind;
import io.github.somethingsoff.Library;
import io.github.somethingsoff.Triggers;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.StatType;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Predicate;

/** The game has been keeping count. These use what they've really done in this world, so the numbers are always right. */
public final class Habits {
	private Habits() {
	}

	private static void habit(int level, String id, String text, Predicate<Ctx> act) {
		Library.add(level, Kind.HABIT, id, text, act::test);
	}

	private static int count(ServerPlayer p, Identifier what) {
		return p.getStats().getValue(Stats.CUSTOM.get(what));
	}

	/** The one they've done most, or null if there's no clear favourite yet. */
	private static <T> T favourite(ServerPlayer p, StatType<T> type, int atLeast) {
		T best = null;
		int most = atLeast - 1;
		for (T each : type.getRegistry()) {
			// Asking about something never done would add it to their list, so check first.
			int n = type.contains(each) ? p.getStats().getValue(type, each) : 0;
			if (n > most) {
				most = n;
				best = each;
			}
		}
		return best;
	}

	private static boolean toast(Ctx c, String icon, String words, boolean ok) {
		if (ok) {
			Fx.toast(c, Fx.item(icon), words, AdvancementType.TASK);
		}
		return ok;
	}

	/** Small print on what they're holding now. */
	private static boolean note(Ctx c, String words) {
		var held = c.p.getMainHandItem().getItem();
		return !c.p.getMainHandItem().isEmpty() && Items.smallPrint(c, s -> s.is(held), words, 1200);
	}

	private record Tally(int level, String id, String icon, String words, Identifier stat, int atLeast, int per) {
	}

	public static void add() {
		// Their real numbers, politely presented.
		for (Tally t : List.of(
				new Tally(4, "jumps", "rabbit_foot", "Jumped # Times", Stats.JUMP, 200, 1),
				new Tally(4, "chests", "chest", "Opened # Chests", Stats.OPEN_CHEST, 20, 1),
				new Tally(4, "drops", "hopper", "Dropped # Things", Stats.DROP, 10, 1),
				new Tally(4, "deaths", "bone", "Got Up # Times", Stats.DEATHS, 2, 1),
				new Tally(4, "beds", "red_bed", "Slept # Nights", Stats.SLEEP_IN_BED, 3, 1),
				new Tally(4, "sneaks", "leather_boots", "Sneaked for # Seconds", Stats.CROUCH_TIME, 1200, 20),
				new Tally(4, "crafts", "crafting_table", "Used a Table # Times", Stats.INTERACT_WITH_CRAFTING_TABLE, 15, 1),
				new Tally(4, "walked", "iron_boots", "Walked # Blocks", Stats.WALK_ONE_CM, 100000, 100),
				new Tally(4, "fell", "feather", "Fell # Blocks", Stats.FALL_ONE_CM, 10000, 100),
				new Tally(4, "kills", "iron_sword", "# Mobs Remember", Stats.MOB_KILLS, 20, 1),
				new Tally(4, "awake", "clock", "Awake for # Minutes", Stats.TIME_SINCE_REST, 12000, 1200),
				new Tally(4, "swam", "cod", "Swam # Blocks", Stats.SWIM_ONE_CM, 5000, 100))) {
			habit(t.level, "count " + t.id, "an advancement with their real number: \"" + t.words + "\"",
					c -> toast(c, t.icon, t.words.replace("#", "" + count(c.p, t.stat) / t.per), count(c.p, t.stat) >= t.atLeast));
		}
		habit(2, "worn tool", "their tool's description says how many times they've really used it", c -> {
			ItemStack held = c.p.getMainHandItem();
			int used = held.isEmpty() ? 0 : c.p.getStats().getValue(Stats.ITEM_USED, held.getItem());
			return used >= 5 && note(c, "Used " + used + " times");
		});
		habit(3, "worn tool judged", "their tool's description says how many times they've used it, and that it's keeping count", c -> {
			ItemStack held = c.p.getMainHandItem();
			int used = held.isEmpty() ? 0 : c.p.getStats().getValue(Stats.ITEM_USED, held.getItem());
			return used >= 5 && note(c, used + " times now. Not that I'm counting");
		});
		habit(3, "crafted by", "an item's description names who really made it: them", c -> {
			ItemStack held = c.p.getMainHandItem();
			return !held.isEmpty() && Stats.ITEM_CRAFTED.contains(held.getItem()) && c.p.getStats().getValue(Stats.ITEM_CRAFTED, held.getItem()) > 0
					&& note(c, "Made by " + c.p.getScoreboardName() + ", eventually");
		});

		// Their favourite block follows them about.
		habit(2, "block nearby", "the block they've mined most turns up somewhere it shouldn't", c -> {
			Block block = favourite(c.p, Stats.BLOCK_MINED, 20);
			Vec3 at = block == null ? null : c.standing(0, 80, 7, 12);
			if (at == null) {
				return false;
			}
			Fx.fakeBlock(c, BlockPos.containing(at), block.defaultBlockState(), 2400, true);
			return true;
		});
		habit(4, "block ring", "the block they've mined most appears in a neat ring around them", c -> {
			Block block = favourite(c.p, Stats.BLOCK_MINED, 20);
			if (block == null) {
				return false;
			}
			int placed = 0;
			for (int i = 0; i < 12; i++) {
				Vec3 at = c.floor(c.p.position().add(Math.cos(i * Math.PI / 6) * 7, 0, Math.sin(i * Math.PI / 6) * 7));
				if (at != null && c.clear(at.add(0, 0.5, 0)) && c.level.getBlockState(BlockPos.containing(at)).isAir()) {
					Fx.fakeBlock(c, BlockPos.containing(at), block.defaultBlockState(), 600, true);
					placed++;
				}
			}
			return placed > 0;
		});
		habit(2, "block sounds", "somebody nearby is mining the exact block they mine most", c -> {
			Block block = favourite(c.p, Stats.BLOCK_MINED, 20);
			if (block == null) {
				return false;
			}
			var sounds = block.defaultBlockState().getSounds(c.level);
			if (sounds.hitSound().isEmpty() || sounds.breakSound().isEmpty()) {
				return false;
			}
			Vec3 at = c.offset(140, 8, 0);
			for (int i = 0; i < 9; i++) {
				boolean last = i == 8;
				String id = (last ? sounds.breakSound() : sounds.hitSound()).get().value().location().toString();
				c.later(1 + i * 5, n -> Fx.play(n.p, id, at, 0.6f, 0.8f));
			}
			return true;
		});
		habit(3, "block pops", "a drop of the block they've mined most lies on the ground until they reach it", c -> {
			Block block = favourite(c.p, Stats.BLOCK_MINED, 20);
			Vec3 at = block == null || new ItemStack(block).isEmpty() ? null : c.standing(0, 50, 8, 12);
			return at != null && Fx.ghost(c, Fx.mob("item"), at, 1200, 3, false, e -> ((net.minecraft.world.entity.item.ItemEntity) e).setItem(new ItemStack(block))) != null;
		});

		// Everything they've defeated has friends.
		habit(3, "one remembers", "the mob they've defeated most stands far off, looking at them", c -> crowd(c, 1, 18, 24));
		habit(4, "three remember", "three of the mob they've defeated most stand far off, looking at them", c -> crowd(c, 3, 16, 24));
		habit(5, "they all remember", "sixteen of the mob they've defeated most surround them, and stare", c -> crowd(c, 16, 7, 11));
		habit(3, "sorry sound", "the mob they've defeated most sighs behind them", c -> {
			EntityType<?> most = favourite(c.p, Stats.ENTITY_KILLED, 3);
			Entity e = most == null ? null : most.create(c.level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			if (!(e instanceof Mob)) {
				return false;
			}
			String id = "entity." + net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(most).getPath() + ".ambient";
			if (!net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.containsKey(Identifier.parse(id))) {
				return false;
			}
			Fx.play(c.p, id, c.offset(180, 4, 1), 0.6f, 0.7f);
			return true;
		});
		habit(4, "avenger", "a nearby mob is named after how many they've defeated", c -> {
			int kills = count(c.p, Stats.MOB_KILLS);
			var mobs = c.watched(Mob.class, 14, m -> !m.hasCustomName());
			return kills >= 5 && !mobs.isEmpty() && Fx.disguise(c, c.one(mobs, false), 900, e -> {
				e.setCustomName(Component.literal("Number " + (kills + 1)));
				e.setCustomNameVisible(true);
			});
		});

		// Where they've been.
		habit(4, "where they died", "a copy of them stands exactly where they last died", c -> {
			var spot = c.p.getLastDeathLocation();
			if (spot.isEmpty() || spot.get().dimension() != c.level.dimension()) {
				return false;
			}
			Vec3 at = Vec3.atBottomCenterOf(spot.get().pos());
			double away = at.distanceTo(c.p.position());
			return away > 6 && away < 50 && c.clear(at.add(0, 1, 0)) && Fx.ghost(c, Fx.mob("mannequin"), at, 1200, 5, true, e -> Fx.lookLike(e, c.p)) != null;
		});
		habit(3, "death spot chime", "a soft bell from the direction of the place they last died", c -> {
			var spot = c.p.getLastDeathLocation();
			if (spot.isEmpty() || spot.get().dimension() != c.level.dimension()) {
				return false;
			}
			Vec3 way = Vec3.atCenterOf(spot.get().pos()).subtract(c.p.position());
			Fx.play(c.p, "block.bell.resonate", c.p.position().add(way.normalize().scale(Math.min(10, way.length()))), 0.8f, 0.8f);
			return true;
		});
		habit(3, "bed visitor", "a chicken stands next to their bed", c -> {
			var home = c.p.getRespawnConfig();
			if (home == null || home.respawnData().dimension() != c.level.dimension()) {
				return false;
			}
			BlockPos bed = home.respawnData().pos();
			double away = Vec3.atCenterOf(bed).distanceTo(c.p.position());
			Vec3 at = away < 5 || away > 40 ? null : c.floor(Vec3.atBottomCenterOf(bed.offset(1, 0, 1)));
			return at != null && c.clear(at.add(0, 0.5, 0)) && Fx.ghost(c, Fx.mob("chicken"), at, 1200, 2.5, true, e -> {
			}) != null;
		});
		habit(2, "deja vu step", "one footstep, exactly where they were standing two minutes ago", c -> {
			var trail = Triggers.trail(c.id());
			if (trail.size() < 500) {
				return false;
			}
			var spot = trail.get(trail.size() - 480);
			if (spot.world() != c.level || spot.at().distanceTo(c.p.position()) > 14) {
				return false;
			}
			Fx.play(c.p, "block.wood.step", spot.at(), 0.7f, 1);
			return true;
		});

		// What they say.
		habit(4, "quoted sign", "a sign nearby says the last thing they typed", c -> {
			var said = Triggers.said(c.id());
			return !said.isEmpty() && Words.signSays(c, said.getLast(), 1200);
		});
		habit(4, "quoted friend", "a friend seems to say exactly what they said a while ago", c -> {
			var said = Triggers.said(c.id());
			ServerPlayer friend = c.friend();
			if (said.isEmpty() || friend == null) {
				return false;
			}
			Blame.say(c.p, friend, said.getFirst());
			return true;
		});
		habit(4, "quoted mob", "a nearby mob is named after the last thing they typed", c -> {
			var said = Triggers.said(c.id());
			var mobs = c.watched(Mob.class, 14, m -> !m.hasCustomName());
			return !said.isEmpty() && !mobs.isEmpty() && Fx.disguise(c, c.one(mobs, false), 900, e -> {
				e.setCustomName(Component.literal(said.getLast()));
				e.setCustomNameVisible(true);
			});
		});
		habit(5, "quoted title", "the last thing they typed fills the screen", c -> {
			var said = Triggers.said(c.id());
			if (said.isEmpty()) {
				return false;
			}
			Fx.title(c.p, Component.literal("\"" + said.getLast() + "\""), Component.literal("- " + c.p.getScoreboardName()), 60);
			return true;
		});
		habit(3, "quoted item", "tiny text under an item: the last thing they typed", c -> {
			var said = Triggers.said(c.id());
			return !said.isEmpty() && note(c, "\"" + said.getLast() + "\"");
		});

		// Gentle competition.
		for (Object[] a : new Object[][]{{"jumping", Stats.JUMP, "rabbit_foot"}, {"walking", Stats.WALK_ONE_CM, "leather_boots"}, {"opening chests", Stats.OPEN_CHEST, "chest"},
				{"sneaking", Stats.CROUCH_TIME, "white_wool"}, {"not dying", Stats.TIME_SINCE_DEATH, "totem_of_undying"}}) {
			String what = (String) a[0];
			Identifier stat = (Identifier) a[1];
			habit(4, "second at " + what, "an advancement: \"Second Best at " + title(what) + "\", but only if a friend really has done more", c ->
					toast(c, (String) a[2], "Second Best at " + title(what), c.friends().stream().anyMatch(f -> count(f, stat) > count(c.p, stat))));
		}
		habit(4, "knocks for deaths", "one knock for every time they've died", c -> {
			int deaths = Math.min(20, count(c.p, Stats.DEATHS));
			for (int i = 0; i < deaths; i++) {
				c.later(1 + i * 14, n -> Fx.play(n.p, "entity.zombie.attack_wooden_door", n.offset(180, 6, 1), 0.4f, 1.4f));
			}
			return deaths > 0;
		});
		habit(5, "report card", "a school report on how they play, with real numbers", c -> {
			Fx.chat(c.p, Component.literal("--- Report card: " + c.p.getScoreboardName() + " ---"));
			Fx.chat(c.p, Component.literal("Jumping: " + count(c.p, Stats.JUMP) + (count(c.p, Stats.JUMP) > 200 ? ". Excessive." : ". Is everything all right?")));
			Fx.chat(c.p, Component.literal("Dying: " + count(c.p, Stats.DEATHS) + (count(c.p, Stats.DEATHS) > 0 ? ". Shows promise." : ". Must try harder.")));
			Fx.chat(c.p, Component.literal("Dropping things: " + count(c.p, Stats.DROP) + (count(c.p, Stats.DROP) > 0 ? ". Please pick these up." : ". Hoarding.")));
			Fx.chat(c.p, Component.literal("Works well with chickens: No. Signed, Gerald"));
			return true;
		});
	}

	private static String title(String words) {
		StringBuilder out = new StringBuilder();
		for (String word : words.split(" ")) {
			out.append(out.isEmpty() ? "" : " ").append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
		}
		return out.toString();
	}

	private static boolean crowd(Ctx c, int many, int near, int far) {
		EntityType<?> most = favourite(c.p, Stats.ENTITY_KILLED, 3);
		if (most == null || !(most.create(c.level, net.minecraft.world.entity.EntitySpawnReason.COMMAND) instanceof LivingEntity)) {
			return false;
		}
		boolean any = false;
		for (int i = 0; i < many; i++) {
			Vec3 at = many > 4 ? c.standing(i * 360.0 / many, 8, near, far) : c.standing(0, 50, near, far);
			any |= at != null && Fx.ghost(c, most, at, 500, near * 0.6, true, e -> {
			}) != null;
		}
		return any;
	}
}
