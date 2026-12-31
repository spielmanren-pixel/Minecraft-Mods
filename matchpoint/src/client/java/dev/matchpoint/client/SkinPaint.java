package dev.matchpoint.client;

import java.util.List;
import java.util.Random;

/**
 * Draws the skins that the bots wear, pixel by pixel, the way people draw their own: a face, hair, something to wear, a
 * bit of shading and a few details. Every one is a description of a line, so none of them takes up room in the mod.
 */
final class SkinPaint {
	static final int SIZE = 64;

	/** The parts of a body: where they are on the picture, on the skin itself and on the layer over it, and how big they are. */
	private enum Part {
		HEAD(0, 0, 32, 0, 8, 8, 8), BODY(16, 16, 16, 32, 8, 12, 4), RIGHT_ARM(40, 16, 40, 32, 4, 12, 4), LEFT_ARM(32, 48, 48, 48, 4, 12, 4), RIGHT_LEG(0, 16, 0, 32, 4, 12, 4), LEFT_LEG(16, 48, 0, 48, 4, 12, 4);

		final int x, y, overX, overY, wide, high, deep;

		Part(int x, int y, int overX, int overY, int wide, int high, int deep) {
			this.x = x;
			this.y = y;
			this.overX = overX;
			this.overY = overY;
			this.wide = wide;
			this.high = high;
			this.deep = deep;
		}
	}

	private enum Side {
		RIGHT, FRONT, LEFT, BACK, TOP, BOTTOM
	}

	private static final Side[] AROUND = {Side.RIGHT, Side.FRONT, Side.LEFT, Side.BACK};

	private final int[] pixels = new int[SIZE * SIZE];
	private final Random random;
	private int skin;

	private SkinPaint(long seed) {
		random = new Random(seed);
	}

	/**
	 * Everyone's look, in the order of the bots: the skin, the hair and its cut, the eyes, what's on top with its two colors,
	 * the trousers, the shoes, and extras.
	 */
	private static final List<String> LOOKS = List.of(
		"e8b58d 4a2f1d messy 3f6fb0 hoodie 2f3338 e9e9e9 34466b dddddd",
		"f3cdb0 c98a45 long 4c8a4a sweater d98aa3 f4dfe4 4d6284 f2f2f2",
		"8a5a3c 1c1512 curls 3a2415 tee f0f0f0 c23b36 23262d c23b36 glasses",
		"efc3a0 d9b36a short 3f7fbf stripes 27466f e7e3d6 6f6552 3b3b3b",
		"c98f66 2b1d15 cap 4a3222 jacket 5a6b45 d8d2c3 2e3a55 e6e6e6 capcolor=5a6b45",
		"f0c8ac 7a3f22 bun 5a4030 overalls 4e6fa3 f0d9a0 4e6fa3 8a5b3a",
		"d9a27a 38302b short 2f2f2f armor 8b9098 5a3f8f 5b5f66 3d4046",
		"f5d3ba 9a5f3a ponytail 4f8f7a tee 7fc0b0 ffffff 3a3f4a e98fa0",
		"6d4630 120d0a short 2a1a10 hoodie 7a2c36 e0b84a 24262b f0f0f0 phones",
		"eec0a0 6c4a86 long 7a4fa8 jacket 25232b 8d6fb5 25232b 5d4a7a",
		"e6b48c 8c5a2c messy 4a78a8 plaid a8413a 2b2b2e 3c4e74 6b4a30",
		"b5784f 2a1a12 long 3f2a1a sweater e2b95a ffffff 5c4636 f4f4f4 headband=c9523f",
		"f1c9a8 b5532a short 5b8a4e tee 3f7a4c f2efe0 5a5a60 2f2f2f freckles",
		"f6dcc8 dfe6ee messy 6aa6d8 hoodie 8fb7d6 ffffff 56657a ffffff",
		"8f6142 2a1c14 bun 3a2618 stripes c96f4a f3e7d3 3d4a63 ffffff",
		"6fae4e 6fae4e frog 1c1c1c hoodie 6fae4e d9e8b0 4a6fa5 f0f0f0",
		"edbf9c 3a2a20 long 5f86b8 plaid 3f6f8f e8e8e8 2d2f38 b84d4d",
		"d2cfc6 d2cfc6 skull 1a1a1a suit 23252b b5353a 23252b 15161a",
		"e3ae85 5a3a22 cap 3f3022 tee 2b2f36 58b0d8 7a7f88 e9e9e9 capcolor=2b2f36",
		"f4d0b5 e0a8b8 ponytail 6f9fcf overalls d889a6 ffffff d889a6 f6f6f6");

	static int count() {
		return LOOKS.size();
	}

	/** The picture of one of them, as colors with their strength first. */
	static int[] paint(int which) {
		SkinPaint p = new SkinPaint(which * 7919L + 3);
		String[] w = LOOKS.get(Math.floorMod(which, LOOKS.size())).split(" ");
		p.body(color(w[0]));
		p.wear(w[4], color(w[5]), color(w[6]), color(w[7]), color(w[8]));
		String extras = String.join(" ", List.of(w).subList(9, w.length));
		if (w[2].equals("frog")) p.frog(color(w[1]));
		else if (w[2].equals("skull")) p.skull(color(w[1]));
		else {
			p.face(color(w[3]), color(w[1]), extras);
			p.hair(w[2], color(w[1]), extras);
		}
		return p.pixels;
	}

	private static int color(String hex) {
		return 0xFF000000 | Integer.parseInt(hex, 16);
	}

	// Pixels

	/** Lighter above 1, darker below. */
	private static int shade(int c, double by) {
		int r = (int) Math.clamp((c >> 16 & 255) * by, 0, 255), g = (int) Math.clamp((c >> 8 & 255) * by, 0, 255), b = (int) Math.clamp((c & 255) * by, 0, 255);
		return 0xFF000000 | r << 16 | g << 8 | b;
	}

	private void set(Part part, boolean over, Side side, int x, int y, int color) {
		int px = over ? part.overX : part.x, py = over ? part.overY : part.y;
		switch (side) {
			case TOP -> px += part.deep;
			case BOTTOM -> px += part.deep + part.wide;
			case RIGHT -> py += part.deep;
			case FRONT -> {
				px += part.deep;
				py += part.deep;
			}
			case LEFT -> {
				px += part.deep + part.wide;
				py += part.deep;
			}
			case BACK -> {
				px += part.deep * 2 + part.wide;
				py += part.deep;
			}
		}
		pixels[(py + y) * SIZE + px + x] = color;
	}

	private static int wide(Part part, Side side) {
		return side == Side.RIGHT || side == Side.LEFT ? part.deep : part.wide;
	}

	private static int high(Part part, Side side) {
		return side == Side.TOP || side == Side.BOTTOM ? part.deep : part.high;
	}

	/** One pixel of cloth or hair: never quite the same as the one next to it, and darker toward the edges and the bottom. */
	private int grain(int color, Side side, int x, int y, int wide, int high, double rough) {
		double by = 1 + (random.nextDouble() - 0.5) * rough;
		if (side == Side.RIGHT || side == Side.LEFT) by *= 0.93;
		if (side == Side.BACK) by *= 0.96;
		if (side == Side.BOTTOM) by *= 0.8;
		if (side != Side.TOP && side != Side.BOTTOM) {
			if (x == 0 || x == wide - 1) by *= 0.95;
			by *= 1.04 - 0.1 * y / Math.max(1, high - 1);
		}
		return shade(color, by);
	}

	/** Covers rows of a part all the way around. */
	private void band(Part part, boolean over, int from, int to, int color, double rough) {
		for (Side side : AROUND) for (int y = from; y < to; y++) for (int x = 0; x < wide(part, side); x++) set(part, over, side, x, y, grain(color, side, x, y, wide(part, side), part.high, rough));
	}

	private void lid(Part part, boolean over, Side side, int color, double rough) {
		for (int y = 0; y < part.deep; y++) for (int x = 0; x < part.wide; x++) set(part, over, side, x, y, grain(color, side, x, y, part.wide, part.deep, rough));
	}

	private void whole(Part part, boolean over, int color, double rough) {
		band(part, over, 0, part.high, color, rough);
		lid(part, over, Side.TOP, color, rough);
		lid(part, over, Side.BOTTOM, color, rough);
	}

	private void front(int x, int y, int color) {
		set(Part.HEAD, false, Side.FRONT, x, y, color);
	}

	// The body

	private void body(int skin) {
		this.skin = skin;
		for (Part part : Part.values()) whole(part, false, skin, 0.05);
	}

	private void face(int eyes, int hair, String extras) {
		int brow = shade(hair, 0.85), white = 0xFFF4F4F4;
		front(1, 4, white);
		front(2, 4, eyes);
		front(5, 4, eyes);
		front(6, 4, white);
		for (int x : new int[] {1, 2, 5, 6}) front(x, 3, brow == skin ? shade(skin, 0.8) : brow);
		front(3, 5, shade(skin, 0.92));
		front(4, 5, shade(skin, 0.9));
		front(3, 6, shade(skin, 0.72));
		front(4, 6, shade(skin, 0.72));
		if (random.nextBoolean()) front(5, 6, shade(skin, 0.8));
		if (extras.contains("freckles")) for (int x : new int[] {1, 6}) front(x, 5, shade(skin, 0.86));
		if (extras.contains("glasses")) {
			int frame = 0xFF1E1F24;
			for (int x = 0; x < 8; x++) if (x != 3 && x != 4) set(Part.HEAD, true, Side.FRONT, x, 3, frame);
			for (int x : new int[] {0, 3, 4, 7}) set(Part.HEAD, true, Side.FRONT, x, 4, frame);
			for (int x : new int[] {1, 2, 5, 6}) set(Part.HEAD, true, Side.FRONT, x, 5, frame);
			for (int x = 0; x < 6; x++) {
				set(Part.HEAD, true, Side.RIGHT, 7 - x, 3, frame);
				set(Part.HEAD, true, Side.LEFT, x, 3, frame);
			}
		}
	}

	/** Strands of hair down to some row, on one side of the head. */
	private void strands(boolean over, Side side, int[] down, int color) {
		for (int x = 0; x < 8; x++) for (int y = 0; y < down[x]; y++) {
			double light = (x * 3 + y) % 5 == 0 ? 1.12 : (x + y * 2) % 4 == 0 ? 0.9 : 1;
			set(Part.HEAD, over, side, x, y, grain(shade(color, light), side, x, y, 8, 8, 0.08));
		}
	}

	private void hair(String cut, int color, String extras) {
		lid(Part.HEAD, false, Side.TOP, color, 0.14);
		int[] sides = {6, 5, 5, 4, 3, 3, 2, 2}, back = {6, 6, 7, 7, 7, 7, 6, 6}, brow = {3, 2, 1, 1, 1, 1, 2, 3};
		switch (cut) {
			case "messy" -> brow = new int[] {4, 3, 3, 2, 3, 1, 2, 3};
			case "curls" -> brow = new int[] {3, 2, 3, 2, 2, 3, 2, 3};
			case "long", "ponytail", "bun" -> {
				sides = new int[] {8, 8, 8, 7, 6, 4, 3, 3};
				back = new int[] {8, 8, 8, 8, 8, 8, 8, 8};
				brow = new int[] {cut.equals("long") ? 6 : 4, 3, 2, 1, 1, 2, 2, cut.equals("long") ? 6 : 4};
			}
			default -> {
			}
		}
		if (cut.equals("ponytail") || cut.equals("bun")) back = new int[] {5, 6, 7, 7, 7, 7, 6, 5};
		strands(false, Side.FRONT, brow, color);
		strands(false, Side.RIGHT, sides, color);
		int[] mirrored = new int[8];
		for (int i = 0; i < 8; i++) mirrored[i] = sides[7 - i];
		strands(false, Side.LEFT, mirrored, color);
		strands(false, Side.BACK, back, color);
		// A bit of it stands out from the head.
		switch (cut) {
			case "messy", "curls" -> {
				strands(true, Side.FRONT, new int[] {2, 1, 2, 0, 1, 2, 1, 2}, shade(color, 1.08));
				strands(true, Side.RIGHT, new int[] {3, 2, 3, 2, 1, 2, 1, 1}, shade(color, 1.05));
				strands(true, Side.LEFT, new int[] {1, 1, 2, 1, 2, 3, 2, 3}, shade(color, 1.05));
				strands(true, Side.BACK, new int[] {3, 4, 3, 5, 4, 3, 4, 3}, shade(color, 1.03));
				for (int y = 0; y < 8; y++) for (int x = 0; x < 8; x++) if ((x * 5 + y * 3) % 7 < 4) set(Part.HEAD, true, Side.TOP, x, y, grain(shade(color, 1.08), Side.TOP, x, y, 8, 8, 0.12));
			}
			case "long" -> {
				strands(true, Side.FRONT, new int[] {8, 3, 0, 0, 0, 0, 2, 8}, shade(color, 1.04));
				strands(true, Side.RIGHT, new int[] {8, 8, 8, 8, 8, 7, 8, 8}, color);
				strands(true, Side.LEFT, new int[] {8, 8, 7, 8, 8, 8, 8, 8}, color);
				strands(true, Side.BACK, new int[] {8, 8, 8, 8, 8, 8, 8, 8}, color);
				for (int y = 0; y < 5; y++) for (int x = 0; x < 8; x++) if (y < 3 || (x + y) % 3 > 0) set(Part.BODY, true, Side.BACK, x, y, grain(color, Side.BACK, x, y, 8, 12, 0.1));
			}
			case "ponytail" -> {
				for (int y = 1; y < 8; y++) for (int x = 2; x < 6; x++) set(Part.HEAD, true, Side.BACK, x, y, grain(y == 1 ? shade(color, 0.6) : color, Side.BACK, x, y, 8, 8, 0.12));
				for (int y = 0; y < 5; y++) for (int x = 3; x < 5; x++) set(Part.BODY, true, Side.BACK, x, y, grain(color, Side.BACK, x, y, 8, 12, 0.1));
			}
			case "bun" -> {
				for (int y = 3; y < 8; y++) for (int x = 1; x < 7; x++) set(Part.HEAD, true, Side.TOP, x, 7 - y, grain(shade(color, 1.06), Side.TOP, x, y, 8, 8, 0.12));
				for (int y = 0; y < 3; y++) for (int x = 1; x < 7; x++) set(Part.HEAD, true, Side.BACK, x, y, grain(shade(color, 1.02), Side.BACK, x, y, 8, 8, 0.12));
			}
			case "cap" -> {
				int at = extras.indexOf("capcolor="), cap = color(extras.substring(at + 9, at + 15)), rim = shade(cap, 0.7);
				lid(Part.HEAD, true, Side.TOP, cap, 0.06);
				for (Side side : AROUND) for (int y = 0; y < 3; y++) for (int x = 0; x < 8; x++) {
					if (side == Side.FRONT && y == 2 && (x == 0 || x == 7)) continue;
					set(Part.HEAD, true, side, x, y, side == Side.FRONT && y == 2 ? rim : grain(cap, side, x, y, 8, 8, 0.05));
				}
				set(Part.HEAD, true, Side.FRONT, 3, 0, 0xFFF0F0F0);
				set(Part.HEAD, true, Side.FRONT, 4, 0, 0xFFF0F0F0);
				set(Part.HEAD, true, Side.FRONT, 3, 1, 0xFFDADADA);
				set(Part.HEAD, true, Side.FRONT, 4, 1, 0xFFF0F0F0);
			}
			default -> {
			}
		}
		if (extras.contains("headband=")) {
			int at = extras.indexOf("headband="), band = color(extras.substring(at + 9, at + 15));
			for (Side side : AROUND) for (int x = 0; x < 8; x++) set(Part.HEAD, true, side, x, 1, grain(band, side, x, 1, 8, 8, 0.05));
		}
		if (extras.contains("phones")) {
			int dark = 0xFF24262C, light = 0xFF4FA3D8;
			for (int x = 0; x < 8; x++) set(Part.HEAD, true, Side.TOP, x, 4, dark);
			for (int i = 0; i < 4; i++) {
				set(Part.HEAD, true, Side.RIGHT, 4, i, dark);
				set(Part.HEAD, true, Side.LEFT, 3, i, dark);
			}
			for (int y = 3; y < 7; y++) for (int x = 3; x < 6; x++) {
				int c = y == 3 || y == 6 || x == 3 || x == 5 ? dark : light;
				set(Part.HEAD, true, Side.RIGHT, x, y, c);
				set(Part.HEAD, true, Side.LEFT, 7 - x, y, c);
			}
		}
	}

	// What they wear

	private void wear(String top, int main, int other, int legs, int shoes) {
		Part[] arms = {Part.RIGHT_ARM, Part.LEFT_ARM};
		for (Part leg : new Part[] {Part.RIGHT_LEG, Part.LEFT_LEG}) {
			band(leg, false, 0, 10, legs, 0.07);
			lid(leg, false, Side.TOP, legs, 0.05);
			band(leg, false, 9, 12, shoes, 0.05);
			lid(leg, false, Side.BOTTOM, shade(shoes, 0.6), 0.04);
			// A fold at the knee, and the sole.
			for (int x = 0; x < 4; x++) {
				set(leg, false, Side.FRONT, x, 5, shade(legs, x == 0 || x == 3 ? 0.84 : 0.9));
				for (Side side : AROUND) set(leg, false, side, x, 11, shade(shoes, 0.62));
			}
			set(leg, false, Side.FRONT, 1, 10, shade(shoes, 1.25));
			set(leg, false, Side.FRONT, 2, 10, shade(shoes, 0.8));
		}
		int sleeve = switch (top) {
			case "tee", "overalls" -> 5;
			default -> 10;
		};
		int cloth = top.equals("overalls") ? other : main;
		whole(Part.BODY, false, cloth, 0.06);
		for (Part arm : arms) {
			band(arm, false, 0, sleeve, cloth, 0.06);
			lid(arm, false, Side.TOP, cloth, 0.05);
			for (Side side : AROUND) for (int x = 0; x < 4; x++) set(arm, false, side, x, sleeve - 1, shade(cloth, 0.78));
		}
		// The neck.
		for (int x = 3; x < 5; x++) set(Part.BODY, false, Side.FRONT, x, 0, shade(skin, 0.86));
		for (int x = 0; x < 8; x++) for (Side side : new Side[] {Side.FRONT, Side.BACK}) set(Part.BODY, false, side, x, 11, shade(legs, 0.7));
		switch (top) {
			case "hoodie" -> {
				// The hood lies on the shoulders, the strings hang down, and there's a pocket.
				for (int x = 1; x < 7; x++) set(Part.BODY, true, Side.FRONT, x, 0, shade(main, x < 3 || x > 4 ? 1.12 : 0.8));
				for (int y = 0; y < 3; y++) for (int x = 1; x < 7; x++) set(Part.BODY, true, Side.BACK, x, y, shade(main, y == 2 ? 0.8 : 1.12));
				for (int y = 1; y < 4; y++) {
					set(Part.BODY, false, Side.FRONT, 3, y, y == 3 ? shade(other, 0.8) : other);
					if (y < 3) set(Part.BODY, false, Side.FRONT, 5, y, other);
				}
				for (int x = 1; x < 7; x++) for (int y = 7; y < 10; y++) if (y > 7 || x > 1 && x < 6) set(Part.BODY, false, Side.FRONT, x, y, shade(main, y == 7 ? 0.76 : 0.9));
				for (Part arm : arms) for (Side side : AROUND) for (int x = 0; x < 4; x++) set(arm, false, side, x, 9, shade(main, 0.72));
			}
			case "sweater" -> {
				for (Side side : AROUND) for (int x = 0; x < wide(Part.BODY, side); x++) {
					set(Part.BODY, false, side, x, 4, (x & 1) == 0 ? other : shade(main, 0.9));
					set(Part.BODY, false, side, x, 5, (x & 1) == 1 ? other : shade(main, 0.9));
					set(Part.BODY, false, side, x, 10, shade(main, (x & 1) == 0 ? 0.8 : 0.88));
				}
				for (Part arm : arms) for (Side side : AROUND) for (int x = 0; x < 4; x++) {
					set(arm, false, side, x, 4, (x & 1) == 0 ? other : shade(main, 0.9));
					set(arm, false, side, x, 9, shade(main, (x & 1) == 0 ? 0.8 : 0.88));
				}
			}
			case "tee" -> {
				// A small print on the chest.
				for (int x = 2; x < 6; x++) set(Part.BODY, false, Side.FRONT, x, 3, other);
				set(Part.BODY, false, Side.FRONT, 3, 4, other);
				set(Part.BODY, false, Side.FRONT, 4, 4, shade(other, 0.85));
				set(Part.BODY, false, Side.FRONT, 2, 0, shade(main, 0.8));
				set(Part.BODY, false, Side.FRONT, 5, 0, shade(main, 0.8));
			}
			case "stripes" -> {
				for (int y = 1; y < 11; y++) if (y % 4 < 2) {
					for (Side side : AROUND) for (int x = 0; x < wide(Part.BODY, side); x++) set(Part.BODY, false, side, x, y, grain(other, side, x, y, wide(Part.BODY, side), 12, 0.05));
					for (Part arm : arms) if (y < 9) for (Side side : AROUND) for (int x = 0; x < 4; x++) set(arm, false, side, x, y, grain(other, side, x, y, 4, 12, 0.05));
				}
			}
			case "jacket" -> {
				// Open at the front, with a shirt under it.
				for (int y = 0; y < 11; y++) for (int x = 2; x < 6; x++) set(Part.BODY, false, Side.FRONT, x, y, y == 0 && x > 2 && x < 5 ? shade(skin, 0.86) : grain(other, Side.FRONT, x, y, 8, 12, 0.05));
				for (int y = 0; y < 11; y++) {
					set(Part.BODY, true, Side.FRONT, 1, y, shade(main, 0.78));
					set(Part.BODY, true, Side.FRONT, 6, y, shade(main, 0.78));
				}
				for (int x = 0; x < 8; x++) if (x < 2 || x > 5) set(Part.BODY, true, Side.FRONT, x, 0, shade(main, 1.15));
				for (int x = 0; x < 8; x++) set(Part.BODY, true, Side.BACK, x, 0, shade(main, 1.12));
				set(Part.BODY, false, Side.FRONT, 0, 7, shade(main, 0.7));
				set(Part.BODY, false, Side.FRONT, 7, 7, shade(main, 0.7));
			}
			case "plaid" -> {
				for (Side side : AROUND) for (int y = 0; y < 11; y++) for (int x = 0; x < wide(Part.BODY, side); x++) if (x % 3 == 1 || y % 4 == 2) set(Part.BODY, false, side, x, y, shade(x % 3 == 1 && y % 4 == 2 ? other : mix(main, other), 1));
				for (Part arm : arms) for (Side side : AROUND) for (int y = 0; y < 9; y++) for (int x = 0; x < 4; x++) if (x % 3 == 1 || y % 4 == 2) set(arm, false, side, x, y, x % 3 == 1 && y % 4 == 2 ? other : mix(main, other));
				for (int y = 1; y < 11; y++) set(Part.BODY, false, Side.FRONT, 4, y, shade(main, y % 3 == 1 ? 1.5 : 0.72));
				for (int x = 3; x < 5; x++) set(Part.BODY, false, Side.FRONT, x, 0, shade(skin, 0.86));
			}
			case "overalls" -> {
				for (Side side : AROUND) for (int y = side == Side.FRONT ? 4 : 6; y < 12; y++) for (int x = 0; x < wide(Part.BODY, side); x++) {
					if (y < 6 && (x < 1 || x > 6)) continue;
					set(Part.BODY, false, side, x, y, grain(main, side, x, y, wide(Part.BODY, side), 12, 0.06));
				}
				for (int y = 0; y < 4; y++) for (int x : new int[] {1, 6}) set(Part.BODY, false, Side.FRONT, x, y, shade(main, 0.9));
				for (int y = 0; y < 6; y++) for (int x : new int[] {2, 5}) set(Part.BODY, false, Side.BACK, x, y, shade(main, 0.9));
				set(Part.BODY, false, Side.FRONT, 1, 4, 0xFFE3C15A);
				set(Part.BODY, false, Side.FRONT, 6, 4, 0xFFE3C15A);
				for (int x = 3; x < 5; x++) set(Part.BODY, false, Side.FRONT, x, 6, shade(main, 0.76));
			}
			case "armor" -> {
				for (int x = 1; x < 7; x++) set(Part.BODY, false, Side.FRONT, x, 2, shade(main, 1.25));
				for (int y = 3; y < 9; y++) for (int x = 2; x < 6; x++) set(Part.BODY, false, Side.FRONT, x, y, shade(other, y == 3 || x == 2 ? 1.12 : 0.95));
				for (int x = 0; x < 8; x++) set(Part.BODY, false, Side.FRONT, x, 9, 0xFF5A4030);
				set(Part.BODY, false, Side.FRONT, 3, 9, 0xFFD9B95A);
				set(Part.BODY, false, Side.FRONT, 4, 9, 0xFFD9B95A);
				for (Part arm : arms) {
					band(arm, true, 0, 3, shade(main, 1.1), 0.08);
					lid(arm, true, Side.TOP, shade(main, 1.18), 0.06);
				}
			}
			case "suit" -> {
				for (int y = 0; y < 8; y++) for (int x = 3 - Math.max(0, (3 - y) / 2); x < 5 + Math.max(0, (3 - y) / 2); x++) set(Part.BODY, false, Side.FRONT, x, y, 0xFFECECEC);
				for (int y = 0; y < 8; y++) set(Part.BODY, false, Side.FRONT, y < 7 && y > 0 ? 3 : 4, y, y == 0 ? 0xFFECECEC : other);
				for (int y = 1; y < 7; y++) set(Part.BODY, false, Side.FRONT, 4, y, shade(other, 0.8));
				set(Part.BODY, false, Side.FRONT, 4, 9, 0xFF0F1013);
				for (Part arm : arms) for (Side side : AROUND) for (int x = 0; x < 4; x++) set(arm, false, side, x, 9, 0xFFE4E4E4);
			}
			default -> {
			}
		}
	}

	private static int mix(int a, int b) {
		return 0xFF000000 | ((a >> 16 & 255) + (b >> 16 & 255)) / 2 << 16 | ((a >> 8 & 255) + (b >> 8 & 255)) / 2 << 8 | ((a & 255) + (b & 255)) / 2;
	}

	// Two who don't look like people

	private void frog(int color) {
		whole(Part.HEAD, false, color, 0.07);
		int belly = 0xFFD9E8B0;
		for (int x = 1; x < 7; x++) for (int y = 5; y < 8; y++) front(x, y, shade(belly, y == 5 ? 1.03 : 0.95));
		for (int x = 1; x < 7; x++) front(x, 5, x == 1 || x == 6 ? shade(color, 0.6) : shade(belly, 0.62));
		// Eyes on top, like a frog has them.
		for (int side = 0; side < 2; side++) {
			int from = side == 0 ? 0 : 5;
			for (int y = 0; y < 3; y++) for (int x = 0; x < 3; x++) set(Part.HEAD, true, Side.FRONT, from + x, y, y == 0 || x == (side == 0 ? 0 : 2) ? shade(color, 1.15) : 0xFFF7F7F0);
			set(Part.HEAD, true, Side.FRONT, side == 0 ? 2 : 5, 1, 0xFF17181A);
			set(Part.HEAD, true, Side.FRONT, side == 0 ? 2 : 5, 2, 0xFF17181A);
			for (int y = 5; y < 8; y++) for (int x = 0; x < 3; x++) set(Part.HEAD, true, Side.TOP, from + x, y, shade(color, 1.12));
		}
		front(2, 6, 0xFFE9A6A0);
		front(5, 6, 0xFFE9A6A0);
	}

	private void skull(int color) {
		whole(Part.HEAD, false, color, 0.08);
		int dark = 0xFF1B1B1E;
		for (int y = 3; y < 5; y++) for (int x : new int[] {1, 2, 5, 6}) front(x, y, dark);
		front(2, 4, 0xFFB5353A);
		front(5, 4, 0xFFB5353A);
		front(3, 5, shade(color, 0.6));
		front(4, 5, shade(color, 0.55));
		for (int x = 1; x < 7; x++) front(x, 6, (x & 1) == 0 ? dark : shade(color, 0.9));
		for (int x = 2; x < 6; x++) front(x, 7, shade(color, 0.8));
		for (Part arm : new Part[] {Part.RIGHT_ARM, Part.LEFT_ARM}) band(arm, false, 10, 12, color, 0.08);
	}
}
