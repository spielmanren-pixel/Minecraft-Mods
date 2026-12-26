package dev.gravity;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.block.state.BlockState;

/** Ten levels of getting better at this. Creative players start as masters. */
public final class Mastery {
	public static final int MAX = 10;
	public static final int SURF = 4;
	public static final int SINGULARITY = 5;
	/** Energy comes back faster. */
	public static final int TIRELESS = 6;
	/** Obsidian and everything as tough. */
	public static final int UNBREAKABLE = 7;
	/** Zips cost less. */
	public static final int WEIGHTLESS = 8;
	/** The black hole fills up faster. */
	public static final int HUNGRY = 9;
	private static final int[] XP = {0, 25, 70, 130, 220, 380, 620, 950, 1400, 2000};
	private static final int[] OLD_XP = {0, 25, 70, 130, 220, 350, 520, 740, 1020, 1400};
	/** For every kind of block that hits somebody for the first time. */
	private static final int DISCOVERY = 6;
	/** What one opponent has to teach, before you should go and find another. */
	private static final int LESSON = 60;
	private static final int LESSON_TICKS = 20 * 180;
	private static final int BOUNTY = 20;
	private static final int UPSET = 10;
	private static final AttachmentType<Integer> TOTAL = AttachmentRegistry.create(Gravity.id("experience"), b -> b.persistent(Codec.INT).copyOnDeath());
	/** From when the levels were closer together. Whoever has one keeps their level. */
	private static final AttachmentType<Integer> OLD_TOTAL = AttachmentRegistry.create(Gravity.id("mastery"), b -> b.persistent(Codec.INT).copyOnDeath());
	private static final AttachmentType<List<String>> DISCOVERED = AttachmentRegistry.create(Gravity.id("discovered"), b -> b.persistent(Codec.STRING.listOf()).copyOnDeath());

	private Mastery() {
	}

	static void init() {
	}

	public static int xp(final ServerPlayer player) {
		Integer total = player.getAttached(TOTAL);
		return total != null ? total : convert(player.getAttachedOrElse(OLD_TOTAL, 0));
	}

	/** The same level and the same part of the way to the next one. */
	public static int convert(final int old) {
		int level = levelFor(old, OLD_XP);
		return level == MAX ? XP[MAX - 1] : XP[level - 1] + (old - OLD_XP[level - 1]) * (XP[level] - XP[level - 1]) / (OLD_XP[level] - OLD_XP[level - 1]);
	}

	/** What a hit was worth: most from things that fight back, little from cows, and only so much from any one player. */
	static void learn(final ServerPlayer player, final LivingEntity victim, final float dealt, final boolean killed, final Map<UUID, Lesson> lessons) {
		if (victim instanceof ServerPlayer rival) {
			int now = player.level().getServer().getTickCount();
			Lesson lesson = lessons.get(rival.getUUID());
			if (lesson == null || now - lesson.start > LESSON_TICKS) {
				lessons.put(rival.getUUID(), lesson = new Lesson(now));
			}

			int worth = Math.max(1, Math.round(dealt));
			if (killed && !lesson.won) {
				lesson.won = true;
				add(player, BOUNTY + UPSET * Math.max(0, level(rival) - level(player)));
			}

			worth = Math.min(worth, LESSON - lesson.taught);
			lesson.taught += worth;
			add(player, worth);
		} else if (victim instanceof Enemy) {
			add(player, Math.max(1, Math.round(dealt)) + (killed ? (int)Math.min(30.0F, victim.getMaxHealth() / 10.0F) : 0));
		} else {
			add(player, Math.round(dealt * 0.25F));
		}
	}

	/** How much one opponent has taught lately. */
	static final class Lesson {
		private final int start;
		private int taught;
		private boolean won;

		private Lesson(final int start) {
			this.start = start;
		}
	}

	/** Trying out something new is worth more than another hit with the same old stone. */
	public static void discover(final ServerPlayer player, final BlockState state) {
		String name = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
		List<String> known = player.getAttachedOrElse(DISCOVERED, List.of());
		if (!known.contains(name)) {
			List<String> more = new ArrayList<>(known);
			more.add(name);
			player.setAttached(DISCOVERED, List.copyOf(more));
			add(player, DISCOVERY);
		}
	}

	public static int level(final ServerPlayer player) {
		return player.isCreative() ? MAX : levelFor(xp(player));
	}

	private static int levelFor(final int xp) {
		return levelFor(xp, XP);
	}

	private static int levelFor(final int xp, final int[] steps) {
		int level = 1;
		while (level < MAX && xp >= steps[level]) {
			level++;
		}

		return level;
	}

	/** Percent of the way to the next level. */
	public static int progress(final ServerPlayer player) {
		int level = level(player);
		return level == MAX ? 100 : (xp(player) - XP[level - 1]) * 100 / (XP[level] - XP[level - 1]);
	}

	public static int slots(final int level) {
		return Math.min(8, 3 + level);
	}

	/** The toughest block that can be ripped out. Obsidian comes at level 7. */
	public static float strength(final int level) {
		return level >= UNBREAKABLE ? 50.0F : level >= 4 ? 5.0F : 3.0F;
	}

	/** What practice adds to damage, against anything but players. */
	public static float power(final int level) {
		return 1.0F + 0.06F * (level - 1);
	}

	/** Against players it only adds a little. There, being better has to come from playing better. */
	public static float duel(final int level) {
		return 1.0F + 0.012F * (level - 1);
	}

	public static float recharge(final int level) {
		return level >= TIRELESS ? 1.3F : 1.0F;
	}

	public static float appetite(final int level) {
		return level >= HUNGRY ? 1.5F : 1.0F;
	}

	public static void add(final ServerPlayer player, final int amount) {
		int before = levelFor(xp(player));
		player.setAttached(TOTAL, Math.min(XP[MAX - 1], xp(player) + amount));
		int after = levelFor(xp(player));
		if (after > before && !player.isCreative()) {
			Gravity.sound(player.level(), player.position(), Sounds.LEVEL_UP, 0.8F, 1.0F);
			Net.effect(player.level(), Net.Effect.SHOCKWAVE, player.position().add(0.0, 0.1, 0.0), 4.0F, 0xB58CFF);
		}

		if (after == MAX) {
			Gravity.grant(player, "master");
		}
	}
}
