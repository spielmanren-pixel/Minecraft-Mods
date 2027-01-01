package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** The number and the name in front of every plot of the {@link DetailMap}. */
final class Details {
	static final String KEY = "DETAILS";

	private final Lobby lobby;
	private final List<Entity> names = new ArrayList<>();
	private boolean open;

	Details(Lobby lobby) {
		this.lobby = lobby;
	}

	/** The map stands around here. */
	void open(BlockPos middle) {
		open = true;
		if (names.isEmpty()) for (DetailMap.Spot spot : DetailMap.spots()) names.add(lobby.keep(Displays.text(lobby.game.arenaLevel(), Vec3.atBottomCenterOf(middle.offset(spot.x(), 0, spot.z())).add(0, 0.7, 1.4),
			Component.literal(spot.number() + "  ").withStyle(ChatFormatting.GOLD).append(Component.literal(spot.name()).withStyle(ChatFormatting.WHITE)), 1)));
	}

	void close() {
		names.forEach(Displays::remove);
		names.clear();
		open = false;
	}

	boolean open() {
		return open;
	}

	int count() {
		return (int) names.stream().filter(e -> e != null && !e.isRemoved()).count();
	}
}
