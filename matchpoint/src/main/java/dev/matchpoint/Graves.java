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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** A small gravestone where someone went down, with their name. One for each player, and gone after a while. */
final class Graves {
	private static final int STAYS = 90 * 20;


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
			.append(killer(p)), 0.55f);
		graves.put(c.id, new Grave(stone, words, game.clock + STAYS));
	}

	private static Component killer(ServerPlayer p) {
		return p.getKillCredit() instanceof ServerPlayer by && by != p ? Component.literal("\nKilled by " + by.getPlainTextName()).withStyle(s -> s.withColor(ChatFormatting.GRAY).withBold(false)) : Component.empty();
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
