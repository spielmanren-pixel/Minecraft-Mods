package dev.matchpoint;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** A small gravestone where someone went down, with a few last words. One for each player, and gone after a while. */
final class Graves {
	private static final int STAYS = 90 * 20;

	private static final List<String> FELL = List.of("Forgot about gravity", "Flew. Briefly.", "The ground won", "Took the short way down", "It wasn't the fall. It was the landing"),
		BURNED = List.of("Warm to the very end", "Thought it was orange juice", "Well done", "The floor really was lava"),
		DROWNED = List.of("Held their breath, just not long enough", "Should have come up for air", "Sleeps with the fishes"),
		BLOWN = List.of("Went out with a bang", "Found the TNT", "Is a bit everywhere now"),
		SHOT = List.of("Never saw it coming", "Took an arrow, and not to the knee", "%s says hi from over there"),
		HIT = List.of("Should have blocked", "%s sends their regards", "Was winning, honest", "Said: watch this", "Brought a stick to a sword fight", "Lag. Definitely lag", "Told everyone they'd win", "Trusted %s", "One more hit and they'd have had it", "Asked %s for a truce"),
		OTHER = List.of("Nobody knows how", "Had other plans today", "Last seen doing fine", "It seemed like a good idea");

	private record Grave(Entity stone, Entity words, int until) {
	}

	private final Game game;
	private final Map<UUID, Grave> graves = new HashMap<>();

	Graves(Game game) {
		this.game = game;
	}

	void dig(Contestant c, ServerPlayer p) {
		if (!game.settings.gravestones) return;
		ServerLevel level = p.level();
		// Down to the ground, as long as there is some close by.
		BlockPos at = p.blockPosition();
		int fell = 0;
		while (fell < 12 && !level.getBlockState(at.below()).isSolidRender()) {
			at = at.below();
			fell++;
		}
		if (fell >= 12 || !level.getBlockState(at).getFluidState().isEmpty()) return;
		remove(c.id);
		Vec3 spot = Vec3.atBottomCenterOf(at);
		Entity stone = Displays.block(level, spot, MapBuilder.state("mossy_stone_brick_wall[up=true]"), 0.9f);
		Entity words = Displays.text(level, spot.add(0, 1.15, 0), Component.literal(c.name).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD)
			.append(Component.literal("\n" + words(p)).withStyle(s -> s.withColor(ChatFormatting.GRAY).withBold(false).withItalic(true))), 0.55f);
		graves.put(c.id, new Grave(stone, words, game.clock + STAYS));
	}

	private static String words(ServerPlayer p) {
		DamageSource how = p.getLastDamageSource();
		Entity by = p.getKillCredit();
		List<String> lines = how == null ? OTHER : how.is(DamageTypeTags.IS_FALL) ? FELL : how.is(DamageTypeTags.IS_FIRE) ? BURNED : how.is(DamageTypeTags.IS_DROWNING) ? DROWNED : how.is(DamageTypeTags.IS_EXPLOSION) ? BLOWN
			: how.is(DamageTypeTags.IS_PROJECTILE) ? SHOT : by != null ? HIT : OTHER;
		boolean named = by instanceof ServerPlayer && by != p;
		List<String> fitting = lines.stream().filter(l -> named || !l.contains("%s")).toList();
		return String.format(fitting.get(p.getRandom().nextInt(fitting.size())), named ? by.getPlainTextName() : "");
	}

	private void remove(UUID id) {
		Grave old = graves.remove(id);
		if (old == null) return;
		Displays.remove(old.stone);
		Displays.remove(old.words);
	}

	void tick() {
		if (game.clock % 20 == 0) for (UUID id : List.copyOf(graves.keySet())) if (game.clock >= graves.get(id).until) remove(id);
	}

	void end() {
		for (UUID id : List.copyOf(graves.keySet())) remove(id);
	}

	int count() {
		return graves.size();
	}
}
