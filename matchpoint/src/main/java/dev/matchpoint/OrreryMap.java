package dev.matchpoint;

/**
 * Sky wars: somebody once built a model of the sky up here. Rings of copper turn around a small sun, the island below it
 * is its floor, and the planets hang further out, behind everyone.
 */
final class OrreryMap extends Playground {
	private static final String RING = "waxed_cut_copper", STAND = "waxed_oxidized_cut_copper", PALE = "smooth_quartz";
	private final int ring;

	OrreryMap(Sketch s) {
		super(s);
		ring = SkyWars.ring(s.players);
	}

	/** Where someone's island is, when there are this many. */
	static int[] isle(int i, int all) {
		double a = Math.TAU * i / all;
		int far = SkyWars.ring(all);
		return new int[] {(int) Math.round(Math.cos(a) * far), (int) Math.round(Math.sin(a) * far)};
	}

	@Override
	void draw() {
		middle();
		sphere();
		for (int i = 0; i < s.players; i++) home(i);
		steps();
		planets();
		s.ring(r + 2, r + 3.4, (x, z, d) -> {
			for (int y = -20; y < Sketch.CEILING; y++) s.shut(x, y, z);
		});
		clouds(5, ring * 0.4, r + 14, -21);
	}

	/** Round, green at its rim, with a floor of pale stone that shows the hours. */
	private void middle() {
		isle(0, 0, 15, blot(0, 0, 12.4, 0.09, 310), 15, (x, z) -> 0, "grass_block", GREY);
		s.disc(9.4, (x, z, d) -> {
			boolean ray = x == 0 || z == 0 || Math.abs(x) == Math.abs(z);
			s.set(x, -1, z, d > 8.4 ? "polished_andesite" : d > 5.2 && ray ? RING : d < 5.2 ? "polished_andesite" : PALE);
			s.set(x, -2, z, "stone");
			s.floor(x, z, 0);
		});
		for (int i = 0; i < 4; i++) {
			double a = Math.TAU * (i + 0.5) / 4;
			int x = (int) Math.round(Math.cos(a) * 6.6), z = (int) Math.round(Math.sin(a) * 6.6);
			s.set(x, 0, z, "chest[facing=" + facing(x, z) + "]");
			light(x, 4, z);
		}
		for (int i = 0; i < 6; i++) drift(Math.cos(i * 1.047 + 0.3) * 10.9, Math.sin(i * 1.047 + 0.3) * 10.9, 2.2, 0.8, "oxeye_daisy", "short_grass", "short_grass");
	}

	private static final int HIGH = 14;
	private static final double WIDE = 9.2;

	/** Two rings for the sky and one for the ground, on a slim white foot. High enough to fight below. */
	private void sphere() {
		sculpt.make(Forms.drum(0, 0, 0, 0.5, 4.6, 4.6), -6, 0, -6, 6, 1, 6, (x, y, z, up, in) -> PALE);
		sculpt.make(Forms.drum(0, 0, 0, 1, 3.6, 3.6), -6, 0, -6, 6, 1, 6, (x, y, z, up, in) -> PALE);
		s.disc(4.9, (x, z, d) -> {
			int y = s.solid(x, 0, z) || !s.empty(x, 0, z) ? 1 : 0;
			s.floor(x, z, y);
		});
		// A foot as slim as it can be. The upright ring stands on it.
		sculpt.make(Forms.turned(0, 0, 0.5, HIGH - WIDE + 0.2, h -> h < 1.6 ? 2.5 : h > HIGH - WIDE - 1.2 ? 1.7 : 1.2), -4, 1, -4, 4, HIGH - WIDE + 1, 4, (x, y, z, up, in) -> PALE, true, true);
		// The one that lies flat is wide, and carries the names of the winds.
		sculpt.make((x, y, z) -> Math.max(Math.abs(y - HIGH) - 0.55, Math.abs(Forms.len(x, z) - WIDE - 0.7) - 1.1), -12, HIGH - 1, -12, 12, HIGH + 1, 12, (x, y, z, up, in) -> Math.abs(Math.IEEEremainder(Math.atan2(z, x), Math.TAU / 16)) * WIDE < 0.6 ? "gold_block" : RING, true, false);
		hoop(WIDE, 0, 0, RING);
		hoop(WIDE - 2.6, Math.PI / 4, 0, STAND);
		// A small sun in the middle, and two that go around it.
		sculpt.make(Forms.ball(0, HIGH, 0, 2.4), -4, HIGH - 4, -4, 4, HIGH + 4, 4, (x, y, z, up, in) -> "ochre_froglight", true, false);
		double[] at = on(WIDE - 2.6, Math.PI / 4, 0, 0.9), other = on(WIDE, 0, 0, 2.3);
		sculpt.make(Forms.ball(at[0], at[1], at[2], 1.35), at[0] - 3, at[1] - 3, at[2] - 3, at[0] + 3, at[1] + 3, at[2] + 3, (x, y, z, up, in) -> "light_blue_terracotta", true, false);
		sculpt.make(Forms.ball(other[0], other[1], other[2], 1.6), other[0] - 3, other[1] - 3, other[2] - 3, other[0] + 3, other[1] + 3, other[2] + 3, (x, y, z, up, in) -> "red_sandstone", true, false);
		s.light(0, HIGH - 4, 0, 14);
		s.heart = 1;
	}

	/** What a ring's plane looks at: how far it leans over from lying flat, and which way. */
	private static double[] normal(double lean, double turn) {
		double a = lean == 0 ? Math.PI / 2 : lean;
		return new double[] {Math.sin(a) * Math.cos(turn), Math.cos(a), Math.sin(a) * Math.sin(turn)};
	}

	private void hoop(double wide, double lean, double turn, String of) {
		double[] n = normal(lean, turn);
		sculpt.make((x, y, z) -> {
			double h = y - HIGH, off = x * n[0] + h * n[1] + z * n[2], flat = Math.sqrt(Math.max(0, x * x + h * h + z * z - off * off));
			return Math.max(Math.abs(off) - 0.62, Math.abs(flat - wide) - 0.62);
		}, -wide - 2, HIGH - wide - 2, -wide - 2, wide + 2, HIGH + wide + 2, wide + 2, (x, y, z, up, in) -> of, true, false);
	}

	/** A place on a ring. */
	private static double[] on(double wide, double lean, double turn, double t) {
		double[] n = normal(lean, turn), u = {-Math.sin(turn), 0, Math.cos(turn)}, v = {n[1] * u[2] - n[2] * u[1], n[2] * u[0] - n[0] * u[2], n[0] * u[1] - n[1] * u[0]};
		double c = Math.cos(t) * wide, q = Math.sin(t) * wide;
		return new double[] {u[0] * c + v[0] * q, HIGH + u[1] * c + v[1] * q, u[2] * c + v[2] * q};
	}

	/** Everyone gets the same: even ground, three chests, a tree at the back and a planet of their own. */
	private void home(int i) {
		int[] at = isle(i, s.players);
		double a = Math.atan2(at[1], at[0]), c = Math.cos(a), sn = Math.sin(a);
		isle(at[0], at[1], 9, blot(at[0], at[1], 6.7, 0.13, 320 + i), 11 + i % 3 * 2, (x, z) -> 0, "grass_block", GREY);
		s.around(at[0], at[1], -1, 4.6, (x, z, d) -> {
			if (!s.solid(x, -1, z)) s.set(x, -1, z, "grass_block");
			if (!s.solid(x, -2, z)) s.set(x, -2, z, "dirt");
			s.floor(x, z, 0);
		});
		tree(i, at[0] + c * 3.9 - sn * 2.5, 0, at[1] + sn * 3.9 + c * 2.5);
		int rx = (int) Math.round(at[0] + c * 4 + sn * 3), rz = (int) Math.round(at[1] + sn * 4 - c * 3);
// A small model of one of the planets, on a stand of copper.
		s.column(rx, 0, 1, rz, RING);
		globe(i % 6, rx, 4, rz, 2.2, 0);
		for (int k = 0; k < 3; k++) {
			double b = a + Math.PI + (k - 1) * 1.55 + (k == 1 ? 0.5 : 0);
			int cx = at[0] + (int) Math.round(Math.cos(b) * 3.1), cz = at[1] + (int) Math.round(Math.sin(b) * 3.1);
			for (int y = 0; y < 4; y++) s.clear(cx, y, cz);
			if (!s.solid(cx, -1, cz)) s.set(cx, -1, cz, "grass_block");
			s.set(cx, 0, cz, "chest[facing=" + facing(at[0] - cx, at[1] - cz) + "]");
		}
		for (int y = 0; y < 4; y++) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (!String.valueOf(s.get(at[0] + dx, y, at[1] + dz)).startsWith("chest")) s.clear(at[0] + dx, y, at[1] + dz);
		light(at[0], 4, at[1]);
		drift(at[0] + c * 5 - sn * 5, at[1] + sn * 5 + c * 5, 3, 0.9, "short_grass", "oxeye_daisy");
		drift(at[0] - c * 4.6 + sn * 4, at[1] - sn * 4.6 - c * 4, 2.2, 0.8, "short_grass", "oxeye_daisy", "short_grass");
	}

	/** No two next to each other have the same. */
	private void tree(int kind, double x, int y, double z) {
		switch (Math.floorMod(kind, 4)) {
			case 0 -> trees.birch(x, y, z, 9.5, 2.5, "oak", "birch", "birch");
			case 1 -> trees.oak(x, y, z, 0.62, "oak_wood", "oak", "oak", "azalea");
			case 2 -> trees.umbrella(x, y, z, 0.72, "spruce_wood", "dark_oak", "spruce", "spruce");
			default -> trees.oak(x, y, z, 0.56, "dark_oak_wood", "azalea", "azalea", "flowering_azalea");
		}
	}

	/** Small ones between the middle and everyone, to rest on. */
	private void steps() {
		int all = s.players;
		if (ring < 28) return;
		for (int i = 0; i < all; i++) {
			if (all > 10 && i % 2 == 1) continue;
			double a = Math.TAU * (i + 0.5) / all, out = (ring + 9) / 2.0, x = Math.cos(a) * out, z = Math.sin(a) * out;
			int y = i % 2 == 0 ? 2 : -1;
			isle(x, z, 4.4, blot(x, z, 2.9, 0.12, 340 + i), 6, (p, q) -> y, "grass_block", GREY);
		}
	}

	/** Behind everyone, too far away to get to: the planets, each on an orbit of its own. */
	private void planets() {
		int n = Math.max(5, Math.min(8, s.players));
		for (int i = 0; i < n; i++) {
			double a = Math.TAU * (i + 0.5) / n + (i * 5 % 3 - 1) * 0.1, d = r + 10 + i * 3 % 4, x = Math.cos(a) * d, z = Math.sin(a) * d;
			int y = new int[] {13, 3, 19, 8, 15, 1, 10, 21}[i];
			planet(i % 6, x, y, z);
		}
	}

	private void planet(int kind, double x, double y, double z) {
		double size = new double[] {4.6, 2.5, 3.4, 5.2, 3, 3.8}[kind], lean = kind == 0 ? 0.35 : 0.12;
		globe(kind, x, y, z, size, lean);
		// Two thin rings around the pale one, with the sky in between.
		if (kind == 0) sculpt.make((px, py, pz) -> {
			double off = ((py - y) + (px - x) * lean) / Math.sqrt(1 + lean * lean), flat = Math.sqrt(Math.max(0, (px - x) * (px - x) + (py - y) * (py - y) + (pz - z) * (pz - z) - off * off));
			return Math.max(Math.abs(off) - 0.5, Math.max(size * 1.35 - flat, Math.max(flat - size * 2.1, 0.6 - Math.abs(flat - size * 1.72))));
		}, x - size * 2.3, y - size, z - size * 2.3, x + size * 2.3, y + size, z + size * 2.3, (px, py, pz, up, in) -> PALE, false, false);
	}

	/** Round and calm: two tones that are close to each other, and one thing that everybody knows it by. */
	private void globe(int kind, double x, double y, double z, double size, double lean) {
		sculpt.make(Forms.ball(x, y, z, size), x - size - 1, y - size - 1, z - size - 1, x + size + 1, y + size + 1, z + size + 1, (px, py, pz, up, in) -> {
			double h = ((py - y) + (px - x) * lean) / size;
			int band = Math.floorMod((int) Math.floor(h * 2.6 + 10), 2);
			return switch (kind) {
				case 0 -> band == 0 ? "smooth_sandstone" : "birch_planks";
				case 1 -> s.cloud(px, py, pz, 2.2, 350) > 0.2 ? "andesite" : "polished_andesite";
				case 2 -> h > 0.78 ? "white_terracotta" : s.cloud(px, py, pz, 3, 351) > 0.15 ? "terracotta" : "orange_terracotta";
				case 3 -> h < -0.2 && h > -0.5 && Math.abs(Math.atan2(pz - z, px - x) - Math.atan2(-z, -x)) < 0.45 ? "red_terracotta" : Math.floorMod((int) Math.floor(h * 4 + 10), 2) == 0 ? "white_terracotta" : "packed_mud";
				case 4 -> band == 0 ? "light_blue_wool" : "cyan_wool";
				default -> Math.abs(h) > 0.82 ? "snow_block" : s.cloud(px, py, pz, 3.4, 352) > 0.12 ? "moss_block" : "blue_wool";
			};
		}, true, false);
	}
}
