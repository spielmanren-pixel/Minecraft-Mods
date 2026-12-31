package dev.matchpoint;

/** Slime soccer: a bowl of seats around the grass, and a white roof that floats over all of them like a ring. */
final class StadiumMap extends Playground {
	private final int wide;
	/** How far the front row is from the lines, how many rows there are, and how high the first one is. */
	private static final int FRONT = 5, ROWS = 11, LOW = 1;

	StadiumMap(Sketch s) {
		super(s);
		wide = Soccer.wide(r);
	}

	@Override
	void draw() {
		grass();
		goals();
		boards();
		stands();
		roof();
		outside();
		for (int x = -r + 4; x < r; x += 8) for (int z : new int[] {-wide / 2, wide / 2}) light(x, 6, z);
	}

	/** How far a spot is from the lines. The corners are round, more so the further out it is. */
	private double out(double x, double z) {
		double round = 6, ax = Math.abs(x) - (r - round), az = Math.abs(z) - (wide - round);
		return Math.min(Math.max(ax, az), 0) + far(Math.max(ax, 0), Math.max(az, 0)) - round;
	}

	private void grass() {
		for (int x = -r; x <= r; x++) for (int z = -wide; z <= wide; z++) {
			int ax = Math.abs(x), az = Math.abs(z);
			boolean line = ax == r || az == wide || x == 0 || Math.abs(Math.hypot(x, z) - 5) < 0.55
				|| (ax == r - 6 && az <= 7 || ax > r - 6 && az == 7) || (ax == r - 3 && az <= 5 || ax > r - 3 && az == 5);
			s.set(x, -1, z, line ? "white_concrete" : Math.floorMod(Math.floorDiv(x + r, 4), 2) == 0 ? "grass_block" : "moss_block");
			s.set(x, -2, z, "dirt");
			s.floor(x, z, 0);
		}
	}

	private void goals() {
		int goal = (int) Soccer.GOAL_WIDE, tall = 4;
		for (int side : new int[] {-1, 1}) for (int k = 1; k <= 4; k++) for (int z = -goal - 1; z <= goal + 1; z++) {
			boolean post = Math.abs(z) == goal + 1;
			int x = side * (r + k);
			s.set(x, -1, z, side < 0 ? "red_concrete" : "blue_concrete");
			s.set(x, -2, z, "dirt");
			for (int y = 0; y <= tall; y++) {
				boolean bar = y == tall;
				if (k == 1 && (post || bar)) s.set(x, y, z, "white_concrete");
				else if (bar && k == 4) s.set(x, y, z, "smooth_quartz_slab");
				else if (post && y < tall || k == 4) s.set(x, y, z, "iron_bars");
			}
		}
	}

	/** A low wall along the lines: white, with one stripe that says whose half it is. */
	private void boards() {
		int goal = (int) Soccer.GOAL_WIDE;
		for (int x = -r - 1; x <= r + 1; x++) for (int z = -wide - 1; z <= wide + 1; z++) {
			boolean end = Math.abs(x) == r + 1, long1 = Math.abs(z) == wide + 1;
			if (!end && !long1 || end && Math.abs(z) <= goal + 1) continue;
			s.set(x, -1, z, "smooth_stone");
			s.set(x, 0, z, end || Math.abs(x) > r - 8 ? x < 0 ? "red_concrete" : "blue_concrete" : Math.floorMod(x + 3, 14) < 6 ? "yellow_concrete" : "white_concrete");
			s.set(x, 1, z, "smooth_quartz_slab");
		}
		for (int y = 1; y <= 16; y++) {
			for (int x = -r - 1; x <= r + 1; x++) for (int side : new int[] {-1, 1}) s.shut(x, y, side * (wide + 1));
			for (int z = -wide - 1; z <= wide + 1; z++) for (int side : new int[] {-1, 1}) if (Math.abs(z) > goal || y >= 4) s.shut(side * (r + 1), y, z);
		}
	}

	/** Rows of seats: red around one half, blue around the other, and white where they meet. */
	private void stands() {
		int far = r + FRONT + ROWS + 6;
		for (int x = -far; x <= far; x++) for (int z = -far; z <= far; z++) {
			double out = out(x, z);
			if (out <= 1.2) continue;
			if (out < FRONT) {
				// The running track.
				if (s.empty(x, -1, z)) {
					s.set(x, -1, z, out > FRONT - 1 ? "smooth_stone" : "red_terracotta");
					s.set(x, -2, z, "smooth_stone");
				}
				continue;
			}
			int row = (int) Math.floor(out - FRONT);
			if (row > ROWS) continue;
			// Aisles run straight away from the grass, and one of them goes through every corner.
			double cx = Math.abs(x) - (r - 6), cz = Math.abs(z) - (wide - 6), along = cx > 0 && cz > 0 ? (cx - cz) * 0.71 : cx > 0 ? Math.IEEEremainder(z, 9) : Math.IEEEremainder(x + 4.5, 9);
			boolean stairs = Math.abs(along) < 0.75, mouth = Math.abs(x) < 2 && row < 4 || Math.abs(z) < 2 && Math.abs(x) > r && row < 4;
			int y = LOW + row;
			if (row == ROWS) {
				// The wall outside: a band of glass between two of stone, and gates at its foot.
				for (int b = -2; b <= y; b++) s.set(x, b, z, b > 3 && b < 8 ? "light_blue_stained_glass" : b < 1 && Math.abs(along) < 2 ? "gray_concrete" : b == 3 || b == 8 || b == y ? "smooth_quartz" : "light_gray_concrete");
				continue;
			}
			double share = x / (double) (r + FRONT);
			// One half each, and white where they meet. Two tones, so one sees every row.
			boolean second = row % 2 == 1;
			String seat = share < -0.1 ? second ? "red_terracotta" : "red_concrete" : share > 0.1 ? second ? "blue_terracotta" : "blue_concrete" : second ? "light_gray_concrete" : "white_concrete";
			if (row == ROWS - 1) seat = "smooth_quartz";
			for (int b = -2; b < y; b++) s.set(x, b, z, b == y - 1 && !stairs ? seat : b == y - 1 || row == 0 ? "light_gray_concrete" : "smooth_stone");
			if (mouth) {
				// The way in for the players: cut into the seats, with a door in the color of the half it's in.
				String frame = Math.abs(z) < 2 && x < 0 ? "red_concrete" : Math.abs(z) < 2 ? "blue_concrete" : "smooth_quartz";
				boolean edge = (Math.abs(x) > r ? Math.abs(z) : Math.abs(x)) == 1;
				if (row < 3) {
					for (int b = 0; b < y + 1; b++) s.clear(x, b, z);
					s.set(x, -1, z, "polished_andesite");
				} else for (int b = 0; b < y; b++) s.set(x, b, z, b == y - 1 || edge ? frame : "black_concrete");
			} else if (stairs && row < ROWS - 1) s.set(x, y, z, "smooth_stone_slab");
		}
	}

	/** Thin and white, and higher on the outside. Slim ribs hold it, and lamps run along its inner rim. */
	private void roof() {
		double in = FRONT + 3.5, end = FRONT + ROWS + 3.5;
		int far = r + 28;
		Forms.Form skin = (x, y, z) -> {
			double out = out(x, z), t = (out - in) / (end - in), h = 17 + 2.4 * Math.sin(Sketch.clamp(t, 0, 1) * Math.PI * 0.6);
			return Math.max(Math.max(in - out, out - end), Math.max(y - h - 0.5, h - 1 - y));
		};
		sculpt.make(skin, -far, 14, -far, far, 21, far, (x, y, z, up, inside) -> {
			if (out(x, z) < in + 1.1) return "sea_lantern";
			double cx = Math.abs(x) - (r - 6), cz = Math.abs(z) - (wide - 6), along = cx > 0 && cz > 0 ? (cx - cz) * 0.71 : cx > 0 ? Math.IEEEremainder(z, 9) : Math.IEEEremainder(x + 4.5, 9);
			return Math.abs(along) < 0.7 ? "light_gray_concrete" : "smooth_quartz";
		});
		// Ribs from the ground behind the seats up to the roof.
		for (int i = 0; i < 20; i++) {
			double a = Math.TAU * (i + 0.5) / 20, dx = Math.cos(a), dz = Math.sin(a) / 1.25, l = far(dx, dz), d = 0;
			dx /= l;
			dz /= l;
			while (out(dx * d, dz * d) < FRONT + ROWS + 1.3) d += 0.1;
			double fx = dx * (d + 3.2), fz = dz * (d + 3.2), kx = dx * (d + 2.6), kz = dz * (d + 2.6), tx = dx * (d + 0.4), tz = dz * (d + 0.4);
			trees.wood(new double[][] {{fx, -3, fz, 0.8}, {kx, 9, kz, 0.6}, {tx, 18, tz, 0.5}}, "smooth_quartz");
		}
		// Two boards for the score hang over the short sides.
		for (int side : new int[] {-1, 1}) for (int z = -6; z <= 6; z++) for (int y = 11; y <= 15; y++) {
			int x = side * (r + FRONT + 4);
			boolean rim = Math.abs(z) == 6 || y == 11 || y == 15;
			// Nil to nil, in both colors.
			int left = z * side + 3, right = z * side - 3;
			boolean red = Math.abs(left) == 1 || Math.abs(left) < 2 && y != 13, blue = Math.abs(right) == 1 || Math.abs(right) < 2 && y != 13;
			s.set(x, y, z, rim ? "gray_concrete" : z == 0 && y != 13 ? "sea_lantern" : red ? "red_concrete" : blue ? "light_blue_concrete" : "black_concrete");
			s.set(x + side, y, z, "gray_concrete");
		}
	}

	/** What all of it stands on: a round plaza with trees, on a disc of rock in the sky. */
	private void outside() {
		double end = FRONT + ROWS + 9;
		int far = r + 30;
		Forms.Form under = (x, y, z) -> {
			double out = out(x, z) - end - s.noise(x, z, 9, 270) * 1.2, t = Sketch.clamp((-3 - y) / 20, 0, 1);
			return Math.max(out + t * t * 22 + s.noise(x, z, 5, 271) * 3 * t, y + 2.5) * 0.8;
		};
		sculpt.make(under, -far, -24, -far, far, -3, far, (x, y, z, up, in) -> y == -3 ? null : GREY.at(s, 0.4 + (y + 14) * 0.03, x, y, z), false, false);
		for (int x = -far; x <= far; x++) for (int z = -far; z <= far; z++) {
			double out = out(x, z) - s.noise(x, z, 9, 270) * 1.2;
			if (out > end) continue;
			boolean green = out > FRONT + ROWS + 5;
			s.add(x, -3, z, green ? "grass_block" : "polished_andesite");
			if (s.floor(x, z) != 0 || out > 2) s.floor(x, z, -2);
		}
		for (int i = 0; i < 34; i++) {
			double a = Math.TAU * i / 34, dx = Math.cos(a), dz = Math.sin(a) / 1.25, l = far(dx, dz), d = r * 0.5;
			dx /= l;
			dz /= l;
			while (out(dx * d, dz * d) < FRONT + ROWS + 7) d += 0.2;
			trees.oak(dx * d, -2, dz * d, 0.45 + i % 3 * 0.08, "oak_wood", "oak", "oak", "azalea");
		}
		clouds(6, r, r + 26, -25);
	}
}
