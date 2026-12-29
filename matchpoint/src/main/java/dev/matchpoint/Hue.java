package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.world.level.block.Block;

/** A color for someone, or for a team: how it reads in chat, and its blocks. */
record Hue(String id, String name, ChatFormatting chat) {
	/** The first ten are the team colors, in the same order. */
	static final List<Hue> ALL = List.of(new Hue("red", "Red", ChatFormatting.RED), new Hue("blue", "Blue", ChatFormatting.BLUE), new Hue("lime", "Green", ChatFormatting.GREEN), new Hue("yellow", "Yellow", ChatFormatting.YELLOW),
		new Hue("light_blue", "Aqua", ChatFormatting.AQUA), new Hue("pink", "Pink", ChatFormatting.LIGHT_PURPLE), new Hue("orange", "Orange", ChatFormatting.GOLD), new Hue("white", "White", ChatFormatting.WHITE),
		new Hue("gray", "Gray", ChatFormatting.GRAY), new Hue("purple", "Purple", ChatFormatting.DARK_PURPLE), new Hue("cyan", "Teal", ChatFormatting.DARK_AQUA), new Hue("green", "Dark green", ChatFormatting.DARK_GREEN), new Hue("magenta", "Magenta", ChatFormatting.LIGHT_PURPLE),
		new Hue("brown", "Brown", ChatFormatting.GOLD), new Hue("black", "Black", ChatFormatting.DARK_GRAY), new Hue("light_gray", "Light gray", ChatFormatting.GRAY));

	/** A color of the chat as a number, a little softer than the chat's own, for pages with a dark background. */
	static int rgb(ChatFormatting chat) {
		return switch (chat) {
			case BLACK, DARK_GRAY -> 0x6B7688;
			case DARK_BLUE, BLUE -> 0x6F9BFF;
			case DARK_GREEN -> 0x3FA861;
			case DARK_AQUA -> 0x35B5B5;
			case DARK_RED -> 0xC94A4A;
			case DARK_PURPLE -> 0xB46BE8;
			case GOLD -> 0xFFB03B;
			case GRAY -> 0xB4BECC;
			case GREEN -> 0x62E07A;
			case AQUA -> 0x5FE3EE;
			case RED -> 0xFF6E6E;
			case LIGHT_PURPLE -> 0xF58CE8;
			case YELLOW -> 0xFFE66B;
			default -> 0xF2F6FF;
		};
	}

	Block block(String kind) {
		return Play.block(id + "_" + kind);
	}

	/** A side's color: its team's, or one of its own. White is left out for who plays alone, because floors are white. */
	static Hue of(Game game, Object side) {
		if (side instanceof Integer team) return ALL.get(Math.floorMod(team, 10));
		List<Hue> own = new ArrayList<>(ALL);
		own.remove(7);
		int i = 0;
		for (Contestant c : game.contestants.values()) {
			if (c.side().equals(side) || c.id.equals(side)) return own.get(i % own.size());
			i++;
		}
		return own.getFirst();
	}
}
