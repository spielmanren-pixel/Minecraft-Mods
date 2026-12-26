package io.github.somethingsoff.client;

import io.github.somethingsoff.Kind;
import net.minecraft.client.gui.Font;

/** Colours and wording shared by the whole menu. */
final class Look {
	static final int PANEL = 0xD0101318;
	static final int BUTTON = 0xFF2C313A;
	static final int EDGE = 0xFF464D59;
	static final int YOLK = 0xFFF2C14E;
	static final int WHITE = 0xFFFFFFFF;
	static final int DIM = 0xFFA4ACB8;
	static final int RED = 0xFF9E2F35;
	static final int GREEN = 0xFF33804A;
	private static final int[] LEVELS = {BUTTON, 0xFF33804A, 0xFF2A7189, 0xFF8F721D, 0xFFA9581F, 0xFF9E2F35};
	static final String[] QUOTES = {"", "Huh, that's weird", "Even more \"huh, that's weird\"", "My game must be glitching", "Something is going on here...", "OH MY LORD"};

	private Look() {
	}

	static int level(int level) {
		return LEVELS[level];
	}

	static int lighter(int colour) {
		int r = Math.min(255, (colour >> 16 & 255) + 28);
		int g = Math.min(255, (colour >> 8 & 255) + 28);
		int b = Math.min(255, (colour & 255) + 28);
		return 0xFF000000 | r << 16 | g << 8 | b;
	}

	static String cut(Font font, String text, int width) {
		return font.width(text) <= width ? text : font.plainSubstrByWidth(text, Math.max(0, width - font.width("..."))).stripTrailing() + "...";
	}

	static String sentence(String text) {
		return text.isEmpty() ? text : Character.toUpperCase(text.charAt(0)) + text.substring(1);
	}

	static String name(Kind kind) {
		return switch (kind) {
			case THING -> "Things left behind";
			case BUILD -> "Builds";
			case ANIMAL -> "Animals";
			case VISITOR -> "Visitors";
			case GERALD -> "Gerald";
			case HOME -> "In their house";
			case ITEM -> "Items";
			case REACTION -> "Reactions";
			case GAME -> "Mini games";
			case SOUND -> "Sounds";
			case BODY -> "Their body";
			case SKY -> "Sky and weather";
			case SCREEN -> "Their screen";
			case FRIEND -> "With a friend";
			case STORY -> "Stories";
			case CHAOS -> "Big shows";
			case ACHIEVEMENT -> "Achievements";
		};
	}
}
