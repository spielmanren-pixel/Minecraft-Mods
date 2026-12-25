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
			case SOUND -> "Sounds";
			case STEPS -> "Footsteps";
			case REACTION -> "Reactions";
			case PATTERN -> "Every time they...";
			case MUSIC -> "Music";
			case BLOCK -> "Blocks";
			case GADGET -> "Gadgets";
			case PARTICLE -> "Particles";
			case ITEM -> "Items";
			case BODY -> "Their body";
			case SCREEN -> "Screen";
			case MOB -> "Mobs";
			case GHOST -> "Ghosts";
			case LOOKS -> "Makeovers";
			case SIGN -> "Signs";
			case TEXT -> "Messages";
			case SKY -> "Sky and weather";
			case MENU -> "Chests and menus";
			case BLAME -> "Blame a friend";
			case SLOWBURN -> "Slow burns";
			case CHAOS -> "Chaos";
			case GERALD -> "Gerald";
			case MEMORY -> "When they look away";
			case SPACE -> "Impossible places";
			case TIME -> "Time goes wrong";
			case PARADOX -> "Cause and effect";
			case DOUBLE -> "Doubles";
			case WALKER -> "Walkers";
			case HABIT -> "Things they do";
			case PLACE -> "Places";
			case MOMENT -> "Big moments";
			case GAME -> "Mini games";
			case DUO -> "Two friends";
			case STORY -> "Stories";
			case ACHIEVEMENT -> "Achievements";
		};
	}
}
