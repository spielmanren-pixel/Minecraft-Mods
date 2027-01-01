package dev.matchpoint.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The few signs that no item says better, such as the X that closes a window. Drawn dot by dot, like the rest of the game. */
final class Glyph {
	static final String X = "\ue000";
	static final String CHECK = "\ue001";
	static final String PLUS = "\ue002";
	static final String MINUS = "\ue003";
	static final String CHEVRON_RIGHT = "\ue004";
	static final String CHEVRON_LEFT = "\ue005";
	static final String CHEVRON_DOWN = "\ue006";
	static final String CHEVRON_UP = "\ue007";
	static final String CHEVRONS_LEFT = "\ue008";
	static final String ARROW_LEFT = "\ue009";
	static final String ARROW_RIGHT = "\ue00a";
	static final String PLAY = "\ue00b";
	static final String PAUSE = "\ue00c";
	static final String SQUARE = "\ue00d";
	static final String SKIP_FORWARD = "\ue00e";
	static final String SKIP_BACK = "\ue00f";
	static final String FAST_FORWARD = "\ue010";
	static final String REWIND = "\ue011";
	static final String UNDO_2 = "\ue012";
	static final String TRIANGLE_ALERT = "\ue013";
	static final String PENCIL = "\ue014";
	static final String HEART = "\ue015";
	static final String SKULL = "\ue016";
	static final String EYE = "\ue017";
	static final String CROWN = "\ue018";
	static final String LIST = "\ue019";

	/** Line by line, with a # for every dot. In the same order as the ones above. */
	private static final String[] DOTS = {
		"#.....#|##...##|.##.##.|..###..|.##.##.|##...##|#.....#",
		"......#|.....##|#...##.|##.##..|.###...|..#....",
		"...#...|...#...|...#...|#######|...#...|...#...|...#...",
		"#######",
		"#...|##..|.##.|..##|.##.|##..|#...",
		"...#|..##|.##.|##..|.##.|..##|...#",
		"#.....#|##...##|.##.##.|..###..|...#...",
		"...#...|..###..|.##.##.|##...##|#.....#",
		"...#..#|..#..#.|.#..#..|#..#...|.#..#..|..#..#.|...#..#",
		"..#....|.##....|#######|.##....|..#....",
		"....#..|....##.|#######|....##.|....#..",
		"##...|###..|####.|#####|####.|###..|##...",
		"##.##|##.##|##.##|##.##|##.##|##.##|##.##",
		"######|######|######|######|######|######",
		"#...##|##..##|###.##|######|###.##|##..##|#...##",
		"##...#|##..##|##.###|######|##.###|##..##|##...#",
		"#...#..|##..##.|###.###|##..##.|#...#..",
		"..#...#|.##..##|###.###|.##..##|..#...#",
		"..#.....|.#......|######..|.#....#.|..#....#|.......#|......#.|..####..",
		"##|##|##|##|..|##|##",
		".....##.|....####|...###.#|..###.#.|.###.#..|###.#...|##.#....|####....",
		".##.##.|#######|#######|.#####.|..###..|...#...",
		".#####.|#######|#..#..#|#..#..#|###.###|.#####.|.#.#.#.",
		"..#####..|.#.....#.|#..###..#|.#.....#.|..#####..",
		"#..#..#|##.#.##|#######|#######|.......|#######",
		"#.#####|.......|#.#####|.......|#.#####"
	};

	private Glyph() {
	}

	/** With its middle there. */
	static void draw(GuiGraphicsExtractor g, String icon, float x, float y, int color) {
		String dots = DOTS[icon.charAt(0) - 0xE000];
		int wide = dots.indexOf('|') < 0 ? dots.length() : dots.indexOf('|'), high = (dots.length() + 1) / (wide + 1);
		float left = Draw.snap(x - wide / 2f), top = Draw.snap(y - high / 2f);
		for (int row = 0; row < high; row++) for (int from = 0; from < wide; from++) {
			if (dots.charAt(row * (wide + 1) + from) != '#') continue;
			int to = from + 1;
			while (to < wide && dots.charAt(row * (wide + 1) + to) == '#') to++;
			Draw.rect(g, left + from, top + row, to - from, 1, color);
			from = to;
		}
	}
}
