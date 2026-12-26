package dev.gravity;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerPlayer;

/** Ten levels of getting better at this. Creative players start as masters. */
public final class Mastery {
	public static final int MAX = 10;
	public static final int SURF = 4;
	public static final int SINGULARITY = 5;
	private static final int[] XP = {0, 25, 70, 130, 220, 350, 520, 740, 1020, 1400};
	private static final AttachmentType<Integer> TOTAL = AttachmentRegistry.create(Gravity.id("mastery"), b -> b.persistent(Codec.INT).copyOnDeath());

	private Mastery() {
	}

	static void init() {
	}

	public static int xp(final ServerPlayer player) {
		return player.getAttachedOrElse(TOTAL, 0);
	}

	public static int level(final ServerPlayer player) {
		return player.isCreative() ? MAX : levelFor(xp(player));
	}

	private static int levelFor(final int xp) {
		int level = 1;
		while (level < MAX && xp >= XP[level]) {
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
		return level >= 7 ? 50.0F : level >= 4 ? 5.0F : 3.0F;
	}

	public static float power(final int level) {
		return 1.0F + 0.06F * (level - 1);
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
