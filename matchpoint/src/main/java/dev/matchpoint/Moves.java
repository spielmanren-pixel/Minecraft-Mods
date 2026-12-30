package dev.matchpoint;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.protocol.game.ClientboundSetObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;

/**
 * Big words and the name of the list at the side that move for whoever plays without the mod: twenty times a second they
 * get the next picture of it. The mod draws its own, so nobody who has it gets any of these.
 */
final class Moves {
	private Moves() {
	}

	private record Running(List<Component> pictures, int[] at) {
	}

	private static final Map<UUID, Running> TITLES = new HashMap<>();
	/** A light runs over the list's name once in so many steps. */
	private static final int PAUSE = 130;
	private static int light;

	/** Whether someone gets these. */
	private static boolean plain(ServerPlayer p) {
		return Matchpoint.game() != null && !Bots.is(p) && !ServerPlayNetworking.canSend(p, Net.StateMessage.TYPE) && Matchpoint.game().prefs.on(p.getUUID(), Prefs.Pref.MOTION);
	}

	/** Whether these big words move. If they do, the first picture of them has been sent. */
	static boolean title(ServerPlayer p, Component title) {
		TITLES.remove(p.getUUID());
		String kind = Mark.of(title);
		if (kind == null || title.getString().isBlank() || !plain(p)) return false;
		List<Component> pictures = pictures(title, kind);
		if (pictures.isEmpty()) return false;
		TITLES.put(p.getUUID(), new Running(pictures, new int[] {1}));
		p.connection.send(new ClientboundSetTitleTextPacket(pictures.getFirst()));
		return true;
	}

	/** Every picture of it, the last one is the words as they are. */
	static List<Component> pictures(Component title, String kind) {
		String text = title.getString();
		Style style = first(title);
		List<Component> all = new ArrayList<>();
		switch (kind) {
			// Two arrows that close in on the number.
			case Mark.COUNT -> {
				for (int gap = 4; gap >= 1; gap--) all.add(between("\u00BB", "\u00AB", gap, text, gap > 2 ? style.withColor(ChatFormatting.WHITE) : style));
			}
			// And two that fly away when it starts.
			case Mark.GO -> {
				for (int gap = 1; gap <= 6; gap++) all.add(between("\u00AB", "\u00BB", gap, text, gap < 3 ? style.withColor(ChatFormatting.WHITE) : style));
			}
			// A light that runs over the words.
			case Mark.WIN, Mark.PLACE, Mark.OVER -> {
				for (int i = 0; i < text.length() + 3; i += Math.max(1, text.length() / 10)) all.add(lit(text, style, i));
			}
			// Three slow beats.
			case Mark.ALARM -> {
				for (int i = 0; i < 24; i++) all.add(Component.literal(text).withStyle(i / 4 % 2 == 0 ? style : style.withColor(ChatFormatting.WHITE)));
			}
			default -> {
				return List.of();
			}
		}
		all.add(title);
		return all;
	}

	private static Component between(String before, String after, int gap, String text, Style style) {
		String space = " ".repeat(gap);
		Style side = Style.EMPTY.withColor(ChatFormatting.GRAY);
		return Component.empty().append(Component.literal(before + space).withStyle(side)).append(Component.literal(text).withStyle(style)).append(Component.literal(space + after).withStyle(side));
	}

	/** The words in their own color, with a few letters in white. */
	private static Component lit(String text, Style style, int at) {
		int from = Math.clamp(at - 2, 0, text.length()), to = Math.clamp(at + 1, 0, text.length());
		MutableComponent all = Component.empty();
		if (from > 0) all.append(Component.literal(text.substring(0, from)).withStyle(style));
		if (to > from) all.append(Component.literal(text.substring(from, to)).withStyle(style.withColor(ChatFormatting.WHITE)));
		if (to < text.length()) all.append(Component.literal(text.substring(to)).withStyle(style));
		return all;
	}

	/** How the first letters look. */
	private static Style first(Component text) {
		Style[] found = {Style.EMPTY};
		text.visitUnbounded((style, part) -> {
			if (part.isBlank()) return java.util.Optional.empty();
			found[0] = style.withInsertion(null);
			return java.util.Optional.of(true);
		}, Style.EMPTY);
		return found[0];
	}

	static void tick(MinecraftServer server) {
		if (!TITLES.isEmpty()) TITLES.entrySet().removeIf(e -> {
			ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
			Running running = e.getValue();
			if (p == null) return true;
			p.connection.send(new ClientboundSetTitleTextPacket(running.pictures.get(running.at[0]++)));
			return running.at[0] >= running.pictures.size();
		});
		Objective board = Matchpoint.game() == null ? null : server.getScoreboard().getObjective(Board.NAME);
		if (board == null || server.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR) != board) {
			light = 0;
			return;
		}
		String name = board.getDisplayName().getString();
		light = (light + 1) % (PAUSE + name.length());
		if (light < PAUSE - 3) return;
		int at = light - PAUSE + 3;
		if (at > name.length() + 3) return;
		Component shown = at == name.length() + 3 ? board.getDisplayName() : lit(name, first(board.getDisplayName()), at);
		ClientboundSetObjectivePacket packet = null;
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			if (!plain(p)) continue;
			if (packet == null) packet = new ClientboundSetObjectivePacket(new Objective(server.getScoreboard(), Board.NAME, board.getCriteria(), shown, board.getRenderType(), false, null), ClientboundSetObjectivePacket.METHOD_CHANGE);
			p.connection.send(packet);
		}
	}

	static void forget() {
		TITLES.clear();
		light = 0;
	}
}
