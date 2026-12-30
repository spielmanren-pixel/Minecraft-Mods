package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;

/** A white city at the bottom of a bowl of water. Its towers still reach the air, and so does its king. */
final class SunkenMap extends Craft {
	private static final int BED = -10;
	private final double plaza;

	SunkenMap(Sketch s) {
		super(s);
		s.bottom = -12;
		deep = 12;
		plaza = r < 30 ? 7.5 : r < 50 ? 10 : 13;
	}

	private String wall(int x, int y, int z) {
		double old = s.cloud(x, y, z, 4.5, 211);
		return old > 0.42 ? mix(x, y, z, "prismarine", "mossy_stone_bricks", "prismarine_bricks") : mix(x, y, z, "prismarine_bricks", "calcite", "smooth_quartz", "prismarine_bricks", "calcite");
	}

	void draw() {
		land((x, z, d) -> {
			double hills = Math.max(0, s.rough(x, z, 10, 212)) * 3 * Sketch.smooth(d, plaza + 2, plaza + 7);
			double rim = Sketch.smooth(d + s.noise(x, z, 6, 213) * 2, r - 3, r + 7) * 9.4 + Math.max(0, s.noise(x, z, 6, 214) - 0.25) * 12 * Sketch.smooth(d, r + 3, r + 8);
			return BED + hills + rim;
		}, (x, y, z, steep) -> {
			if (y > -2) return steep > 1.8 ? mix(x, y, z, "stone", "mossy_cobblestone", "andesite") : y > 0 ? "grass_block" : "sand";
			if (steep > 1.8) return mix(x, y, z, "stone", "prismarine", "andesite", "tuff");
			double n = s.noise(x, z, 6, 215);
			return n > 0.45 ? "gravel" : n < -0.55 ? "clay" : "sand";
		}, (x, y, z) -> y > -14 ? mix(x, y, z, "sandstone", "stone", "sandstone") : mix(x, y, z, "stone", "tuff", "prismarine", "andesite", "stone"));
		for (int i = 0; i < s.players; i++) street(i);
		dome();
		for (int i = 0; i < s.players; i++) {
			int[] p = s.start(i);
			spire(p[0], p[1], 3, -1, true);
			s.take(p[0], p[1], 5);
		}
		if (r > 30) king();
		wreck();
		city();
		aqueduct();
		sea(0, "water", 0.9);
		coral();
		green();
		soak(0);
		lights();
		s.glow(12, 9, 8);
	}

	/** A paved road over the sea bed, with columns on both sides that carry nothing any more. */
	private void street(int i) {
		int[] p = s.start(i);
		double away = Math.hypot(p[0], p[1]), dx = p[0] / away, dz = p[1] / away;
		s.lane(p[0], p[1], 0, 0, 2.2);
		for (double d = plaza - 1; d < away + 4; d += 0.5) for (double w = -2.4; w <= 2.4; w += 0.5) {
			int x = (int) Math.round(dx * d - dz * w), z = (int) Math.round(dz * d + dx * w), y = s.floor(x, z);
			if (s.noise(x, z, 4, 216) > 0.45) continue;
			s.set(x, y - 1, z, Math.abs(w) > 1.9 ? "dark_prismarine" : mix(x, y, z, "prismarine_bricks", "smooth_quartz", "prismarine_bricks", "calcite"));
		}
		int n = 0;
		for (double d = plaza + 3; d < away - 5; d += 4.4, n++) {
			boolean[] whole = new boolean[2];
			for (int k = 0; k < 2; k++) {
				double w = k == 0 ? -3.6 : 3.6;
				int x = (int) Math.round(dx * d - dz * w), z = (int) Math.round(dz * d + dx * w), y = s.floor(x, z);
				whole[k] = chance(0.62);
				int tall = whole[k] ? -2 - y : 2 + s.random.nextInt(3);
				for (int[] side : SIDES) s.set(x + side[0], y, z + side[1], stairs("smooth_quartz", facing(-side[0], -side[1])));
				s.column(x, y - 1, y + tall, z, "quartz_pillar");
				if (whole[k]) for (int[] side : SIDES) s.set(x + side[0], y + tall, z + side[1], under("smooth_quartz", facing(-side[0], -side[1])));
				s.set(x, y + tall + 1, z, whole[k] ? "chiseled_quartz_block" : "quartz_slab");
				if (!whole[k] && chance(0.7)) s.set(x + s.pick(-2, 2), y, z + s.pick(-1, 1), "quartz_pillar[axis=x]");
				s.take(x, z, 1.8);
			}
			// Now and then an arch still spans the road, just above the water.
			if (whole[0] && whole[1] && n % 2 == 0) for (double w = -3.6; w <= 3.6; w += 0.4) {
				int x = (int) Math.round(dx * d - dz * w), z = (int) Math.round(dz * d + dx * w);
				s.set(x, -1, z, Math.abs(w) < 0.5 ? "chiseled_quartz_block" : "smooth_quartz");
				s.set(x, 0, z, "smooth_quartz_slab");
			}
		}
	}

	/** The great hall in the middle. Half of its copper roof is gone, so there's a way in from above too. */
	private void dome() {
		double w = plaza - 2.4;
		int floor = BED + 1, wallTop = floor + 6;
		s.disc(plaza, (x, z, d) -> {
			s.open(x, z, BED);
			s.set(x, BED - 1, z, "prismarine_bricks");
			if (d > w + 1.3) {
				s.set(x, BED, z, "dark_prismarine_slab");
				s.floor(x, z, BED);
				return;
			}
			double a = angle(x, z);
			s.set(x, BED, z, d < 1.4 ? "gold_block" : Math.abs(d - w * 0.55) < 0.6 ? "sea_lantern" : d < w * 0.55 ? Math.floorMod((int) Math.floor(a / Math.TAU * 16 + 32), 2) == 0 ? "smooth_quartz" : "dark_prismarine" : (x + z & 1) == 0 ? "prismarine_bricks" : "smooth_quartz");
			s.floor(x, z, floor);
		});
		int columns = r < 30 ? 10 : 14;
		for (int i = 0; i < columns; i++) {
			int[] p = s.polar(Math.TAU * (i + 0.5) / columns, w);
			s.set(p[0], floor, p[1], "chiseled_quartz_block");
			s.column(p[0], floor + 1, wallTop - 1, p[1], "quartz_pillar");
			s.set(p[0], wallTop, p[1], "chiseled_quartz_block");
			s.set(p[0], floor + 3, p[1], i % 3 == 0 ? "sea_lantern" : "quartz_pillar");
		}
		s.ring(w - 0.8, w + 1.1, (x, z, d) -> {
			s.set(x, wallTop + 1, z, d > w + 0.4 ? "smooth_quartz" : "prismarine_bricks");
			if (d > w + 0.4) s.set(x, wallTop + 2, z, Math.floorMod(x + z, 3) == 0 ? "gold_block" : "smooth_quartz_slab");
		});
		dome(0, wallTop + 1.6, 0, w + 0.3, w * 0.94, 1.2, (x, y, z) -> {
			if (s.cloud(x, y, z, 5, 217) > 0.2) return null;
			double rib = Math.abs(Math.IEEEremainder(angle(x, z), Math.TAU / 12)) * Math.hypot(x, z);
			return rib < 0.6 ? "waxed_exposed_cut_copper" : mix(x, y, z, "waxed_oxidized_cut_copper", "waxed_weathered_cut_copper", "waxed_oxidized_cut_copper", "waxed_oxidized_copper");
		});
		for (int i = 0; i < 4; i++) {
			int[] p = s.polar(Math.PI / 4 + Math.PI / 2 * i, w * 0.5);
			s.set(p[0], floor, p[1], "prismarine_brick_stairs[facing=north]");
			s.column(p[0], floor, floor + 1, p[1], "dark_prismarine");
			s.set(p[0], floor + 2, p[1], "sea_lantern");
		}
		s.take(0, 0, plaza + 1);
	}

	/**
	 * A tower that you can swim up inside of.
	 *
	 * @param top where its roof is. -1 is level with the water.
	 */
	private void spire(int x, int z, int half, int top, boolean start) {
		int bed = s.floor(x, z);
		for (int a = -half; a <= half; a++) for (int c = -half; c <= half; c++) bed = Math.min(bed, s.floor(x + a, z + c));
		Place p = new Place(x, 0, z, lookIn(x, z));
		String post = s.pick("smooth_quartz", "calcite", "dark_prismarine");
		int fb = bed;
		p.box(-half, bed - 1, -half, half, top, half, (a, y, c) -> {
			boolean ex = Math.abs(a) == half, ez = Math.abs(c) == half;
			int up = y - fb, floor = Math.floorMod(up, 5);
			if (y == top) return ex || ez ? "smooth_quartz" : (a + c & 1) == 0 ? "prismarine_bricks" : "dark_prismarine";
			if (up == -1) return "prismarine_bricks";
			if (!ex && !ez) return floor == 4 && up > 0 && !(Math.abs(a) <= 1 && Math.abs(c) <= 1) ? "prismarine_bricks" : "";
			if (ex && ez) return post;
			if (floor == 4) return "smooth_quartz";
			int off = ex ? Math.abs(c) : Math.abs(a);
			// A gate on the ground, tall windows above.
			if (up < 4 ? off <= 1 && up < (off == 0 ? 3 : 2) + 0 : off <= (half > 2 ? 1 : 0) && floor > 0 && floor < (off == 0 ? 4 : 3)) return "";
			return wall(p.atX(a, c), y, p.atZ(a, c));
		});
		for (int a = -half; a <= half; a++) for (int c = -half; c <= half; c++) {
			for (int y = bed; y < top; y++) if ("".equals(p.get(a, y, c))) p.clear(a, y, c);
			for (int y = top + 1; y < 6; y++) p.clear(a, y, c);
			s.floor(p.atX(a, c), p.atZ(a, c), top + 1);
		}
		// A hole in the roof to dive through.
		if (half > 2 || !start) {
			int hx = start ? half - 1 : 0, hz = start ? half - 1 : 0;
			for (int a = hx - (start ? 1 : 0); a <= hx; a++) for (int c = hz - (start ? 1 : 0); c <= hz; c++) p.clear(a, top, c);
		}
		p.set(-half + 1, bed + 1, -half + 1, "sea_lantern");
		if (top > -4) for (int a : new int[] {-half, half}) for (int c : new int[] {-half, half}) {
			p.set(a, top + 1, c, post);
			if (start || chance(0.5)) p.set(a, top + 2, c, start && a == half ? "lantern" : "smooth_quartz_slab");
		}
		if (start) {
			// A low wall with gaps, and two columns behind it with what's left of a gate.
			for (int side : new int[] {-1, 1}) {
				p.column(side * half, top + 1, top + 5, -half, "quartz_pillar");
				p.set(side * half, top + 6, -half, "chiseled_quartz_block");
				p.set(side * (half - 1), top + 6, -half, under("smooth_quartz", side > 0 ? "east" : "west"));
				
			}
			for (int a = -half; a <= half; a++) if (Math.abs(a) != 1 || chance(0.5)) p.set(a, top + 7, -half, a == 0 ? "gold_block" : "smooth_quartz");
			p.set(-half + 1, top + 1, -half, "azalea");
		} else if (top >= -1) {
			// Something grows wherever there's air.
			if (chance(0.5)) tree(x, top + 1, z + 1, "oak", between(4, 5.5), between(2.2, 3), 0.6, 3, 4, "azalea", "flowering_azalea", "oak");
			else for (int side : new int[] {-1, 1}) {
				p.column(side * (half - 1), top + 1, top + 4, half - 1, "quartz_pillar");
				p.set(side * (half - 1), top + 5, half - 1, "smooth_quartz_slab");
			}
		}
	}

	/** The king of the city, up to his waist in water, made of copper that turned green. */
	private void king() {
		for (int i = 0; i < 900; i++) {
			int[] at = s.polar(s.random.nextDouble() * Math.TAU, between(plaza + 7, r - 7));
			if (!s.free(at[0], at[1], 5) || s.toStart(at[0], at[1]) < 10) continue;
			int x = at[0], z = at[1], y = s.floor(x, z);
			Place p = new Place(x, 0, z, lookIn(x, z));
			Block copper = (a, b, c) -> mix(a, b, c, "waxed_oxidized_copper", "waxed_weathered_copper", "waxed_oxidized_copper", "waxed_oxidized_cut_copper");
			s.around(x, z, -1, 5.4, (a, c, d) -> {
				for (int b = s.floor(a, c); b < BED + 2; b++) s.set(a, b, c, "dark_prismarine");
				if (s.floor(a, c) < BED + 2) s.floor(a, c, BED + 2);
			});
			// A robe, a chest, two arms, and a head with a beard.
			shape(x - 5, y - 1, z - 5, x + 5, 0, z + 5, (a, b, c) -> {
				double w = 4.2 - (b - y) * 0.14, fold = 0.35 * Math.cos(Math.atan2(c - z, a - x) * 7);
				return w + fold - Math.hypot(a - x, c - z);
			}, copper);
			p.box(-3, 0, -2, 3, 5, 2, (a, b, c) -> Math.pow(a / (2.2 + b * 0.28), 2) + Math.pow(c / 2.2, 2) <= 1.05 ? copper.at(p.atX(a, c), b, p.atZ(a, c)) : null);
			p.box(-2, 6, -2, 2, 10, 2, (a, b, c) -> Math.pow(a / 2.0, 2) + Math.pow(c / 2.0, 2) + Math.pow((b - 8) / 2.6, 2) <= 1.1 ? copper.at(p.atX(a, c), b, p.atZ(a, c)) : null);
			for (int b = 3; b <= 7; b++) for (int a = -1; a <= 1; a++) if (b > 4 || a == 0) p.set(a, b, 2 + (b < 7 ? 1 : 0), "waxed_weathered_cut_copper");
			for (int side : new int[] {-1, 1}) p.set(side, 8, 2, "sea_lantern");
			for (int k = 0; k < 8; k++) {
				double a = Math.TAU * k / 8;
				p.set((int) Math.round(Math.cos(a) * 2), 10, (int) Math.round(Math.sin(a) * 2), "gold_block");
				if (k % 2 == 0) p.set((int) Math.round(Math.cos(a) * 2), 11, (int) Math.round(Math.sin(a) * 2), "gold_block");
			}
			// One arm holds a trident up into the sky, the other one points at the middle.
			line(p, 3, 5, 0, 6, 7, 1, copper);
			line(p, -3, 5, 0, -4, 3, 4, copper);
			for (int b = -6; b <= 14; b++) p.set(6, b, 2, b > 11 ? "gold_block" : "waxed_weathered_cut_copper");
			for (int side : new int[] {-1, 1}) {
				p.set(6 + side, 12, 2, "gold_block");
				p.set(6 + side * 2, 12, 2, "gold_block");
				p.set(6 + side * 2, 13, 2, "gold_block");
				p.set(6 + side * 2, 14, 2, "gold_block");
			}
			p.set(6, 15, 2, "gold_block");
			s.take(x, z, 7);
			return;
		}
	}

	private void line(Place p, double x0, double y0, double z0, double x1, double y1, double z1, Block paint) {
		for (double t = 0; t <= 1; t += 0.08) for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) for (int c = -1; c <= 1; c++) {
			if (Math.abs(a) + Math.abs(b) + Math.abs(c) > 1) continue;
			int x = (int) Math.round(x0 + (x1 - x0) * t) + a, y = (int) Math.round(y0 + (y1 - y0) * t) + b, z = (int) Math.round(z0 + (z1 - z0) * t) + c;
			p.set(x, y, z, paint.at(p.atX(x, z), y, p.atZ(x, z)));
		}
	}

	/** A ship that came to look for the gold and stayed. */
	private void wreck() {
		int size = r < 30 ? 6 : 8;
		for (int i = 0; i < 700; i++) {
			int[] at = s.polar(s.random.nextDouble() * Math.TAU, between(plaza + size, r - 5));
			if (!s.free(at[0], at[1], size * 0.75) || s.toStart(at[0], at[1]) < size + 5) continue;
			int y = s.floor(at[0], at[1]);
			new Ship(this, new Place(at[0], y + 3, at[1], s.random.nextInt(4)), new Ship.Look("spruce", "dark_oak", "dark_oak", "spruce", "spruce", "white", "light_gray", "red"), size, 3, 1, true).draw();
			s.take(at[0], at[1], size);
			return;
		}
	}

	/** Towers of all sizes, small temples, and houses without roofs. */
	private void city() {
		List<int[]> tops = new ArrayList<>();
		int want = r < 30 ? 6 : r < 50 ? 15 : 36;
		for (int i = 0, made = 0; i < 4000 && made < want; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(plaza + 4, r - 3));
			int kind = made % 5, half = kind == 0 ? 3 : 2;
			if (!s.free(p[0], p[1], half + 1.3) || s.toStart(p[0], p[1]) < 8) continue;
			if (kind == 3 || kind == 4) temple(p[0], p[1], kind == 3);
			else {
				int top = kind == 0 ? -1 : kind == 1 ? s.random.nextInt(4) : -4 - s.random.nextInt(2);
				spire(p[0], p[1], half, top, false);
				if (top >= -1) tops.add(new int[] {p[0], top, p[1]});
			}
			s.take(p[0], p[1], half + 1.6);
			made++;
		}
		// Rafts between the roofs, for everyone who'd rather stay dry.
		int rafts = r * r / 100;
		for (int i = 0; i < rafts; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(plaza, r - 5));
			boolean room = s.toStart(p[0], p[1]) > 5;
			for (int a = -2; a <= 3; a++) for (int c = -2; c <= 2; c++) room &= s.empty(p[0] + a, -1, p[1] + c) && s.empty(p[0] + a, 0, p[1] + c);
			if (!room) continue;
			for (int a = -1; a <= 2; a++) for (int c = -1; c <= 1; c++) if (chance(0.9)) s.set(p[0] + a, -1, p[1] + c, a == 0 ? "stripped_spruce_log[axis=z]" : "spruce_planks");
			if (chance(0.5)) s.set(p[0], 0, p[1], s.pick("barrel[facing=up]", "lantern", "barrel[facing=east]"));
		}
	}

	/** Round or square, with a roof on columns. */
	private void temple(int x, int z, boolean round) {
		int y = s.floor(x, z);
		s.around(x, z, -1, 4, (a, c, d) -> {
			if (round ? d > 3.4 : Math.max(Math.abs(a - x), Math.abs(c - z)) > 3) return;
			for (int b = Math.min(s.floor(a, c), y); b <= y; b++) s.set(a, b, c, b == y ? (a + c & 1) == 0 ? "smooth_quartz" : "prismarine_bricks" : "prismarine_bricks");
			s.floor(a, c, y + 1);
		});
		int tall = 4;
		if (round) {
			for (int i = 0; i < 7; i++) {
				double a = Math.TAU * i / 7;
				s.column((int) Math.round(x + Math.cos(a) * 2.8), y + 1, y + tall, (int) Math.round(z + Math.sin(a) * 2.8), "quartz_pillar");
			}
			s.around(x, z, 2, 3.5, (a, c, d) -> s.set(a, y + tall + 1, c, "smooth_quartz"));
			dome(x, y + tall + 1.4, z, 3.2, 3, 1.3, (a, b, c) -> s.cloud(a, b, c, 3, 218) > 0.45 ? null : mix(a, b, c, "waxed_oxidized_cut_copper", "waxed_weathered_cut_copper"));
			s.set(x, y + 1, z, "dark_prismarine");
			s.set(x, y + 2, z, "sea_lantern");
		} else {
			for (int a = -3; a <= 3; a += 3) for (int c = -3; c <= 3; c += 3) if (a != 0 || c != 0) {
				int up = chance(0.8) ? tall : 2;
				s.column(x + a, y + 1, y + up, z + c, "quartz_pillar");
			}
			for (int row = 0; row < 3; row++) for (int a = -3 + row; a <= 3 - row; a++) for (int c = -4; c <= 4; c++) {
				if (Math.abs(a) < 3 - row && Math.abs(c) < 4 && row < 2 || s.cloud(x + a, y + row, z + c, 3, 219) > 0.4) continue;
				s.set(x + a, y + tall + 1 + row, z + c, Math.abs(a) == 3 - row && a != 0 ? stairs("dark_prismarine", a > 0 ? "west" : "east") : Math.abs(c) == 4 ? "smooth_quartz" : "dark_prismarine");
			}
			s.set(x, y + 1, z, "decorated_pot");
		}
	}

	/** Arches along the rim that once brought the water here. They did it too well. */
	private void aqueduct() {
		double from = Math.PI / s.players + 0.4, wide = 1.9;
		int spans = Math.max(14, (int) (Math.TAU * (r + 5) / 7));
		s.ring(r + 3.6, r + 6.6, (x, z, d) -> {
			double off = Math.IEEEremainder(angle(x, z) - from, Math.TAU), limit = 9.4 - Sketch.smooth(Math.abs(off) + s.noise(x, z, 4, 220) * 0.12, wide * 0.72, wide) * 11;
			if (Math.abs(off) > wide) return;
			double post = beside(x, z, spans, 0), half = Math.PI * d / spans;
			for (int y = Math.min(s.floor(x, z), -1); y <= limit; y++) {
				double open = half - post;
				if (y > 0 && y < 7 && open < (y > 5 ? 1.2 : 2.3)) continue;
				if (y == 9 && d > r + 4.4 && d < r + 5.8) {
					s.set(x, y, z, "water");
					continue;
				}
				s.set(x, y, z, y >= 8 ? "smooth_quartz" : mix(x, y, z, "stone_bricks", "mossy_stone_bricks", "calcite", "stone_bricks"));
			}
			s.floor(x, z, Math.max(s.floor(x, z), (int) limit + 1));
		});
	}

	/** Gardens of coral, forests of kelp, and grass on the sand. */
	private void coral() {
		String[] kinds = {"tube", "brain", "bubble", "fire", "horn"};
		s.disc(r + 9, (x, z, d) -> {
			int bed = -1;
			while (bed > -14 && !s.solid(x, bed, z)) bed--;
			if (bed > -3 || !"water".equals(s.get(x, bed + 1, z)) || s.toLane(x, z) < 0 && chance(0.8)) return;
			String ground = String.valueOf(s.get(x, bed, z));
			boolean soft = ground.equals("sand") || ground.equals("gravel") || ground.equals("clay");
			double garden = s.noise(x, z, 6, 221);
			if (garden > 0.28 && soft) {
				String kind = kinds[Math.floorMod((int) Math.floor((s.noise(x, z, 8, 222) + 1) * 6), 5)];
				if (chance(0.16)) {
					double w = between(0.8, 1.8);
					int fb = bed;
					shape(x - w, bed, z - w, x + w, bed + 3, z + w, (a, b, c) -> "water".equals(s.get((int) a, (int) b, (int) c)) && b < -2 ? w * w - Math.pow(a - x, 2) - Math.pow(c - z, 2) - Math.pow((b - fb) * 0.8, 2) - s.random.nextDouble() * 0.7 : 0, (a, b, c) -> kind + "_coral_block");
				} else if (chance(0.3)) s.set(x, bed + 1, z, s.pick(kind + "_coral[waterlogged=true]", kind + "_coral_fan[waterlogged=true]", "sea_pickle[pickles=3,waterlogged=true]"));
				return;
			}
			if (!soft) return;
			if (garden < -0.42 && chance(0.3)) {
				int tall = 2 + s.random.nextInt(Math.max(1, -bed - 3));
				for (int up = 1; up <= tall; up++) if ("water".equals(s.get(x, bed + up, z)) && bed + up < -1) s.set(x, bed + up, z, up == tall ? "kelp" : "kelp_plant");
			} else if (chance(0.3)) {
				if (chance(0.3) && "water".equals(s.get(x, bed + 2, z))) {
					s.set(x, bed + 1, z, "tall_seagrass[half=lower]");
					s.set(x, bed + 2, z, "tall_seagrass[half=upper]");
				} else s.set(x, bed + 1, z, "seagrass");
			}
		});
	}

	private void green() {
		for (int i = 0; i < r * 3; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(r + 2, r + 10));
			int y = s.floor(p[0], p[1]);
			if (y < 1 || y > 8 || !s.free(p[0], p[1], 1.6) || !"grass_block".equals(s.get(p[0], y - 1, p[1]))) continue;
			if (chance(0.5)) palmTree(p[0], y, p[1], between(5, 8));
			else shrub(p[0], y, p[1], between(1, 1.7), "azalea", "oak", "flowering_azalea");
			s.take(p[0], p[1], 2);
		}
		bloom(0.5, 0.5, r, r + 12, "poppy", "oxeye_daisy", "cornflower");
		vines(0.03, r + 7, 4);
		s.disc(r, (x, z, d) -> {
			if (s.get(x, -1, z) != null && s.get(x, -1, z).equals("water") && s.empty(x, 0, z) && s.noise(x, z, 5, 223) > 0.5 && chance(0.2)) s.set(x, 0, z, "lily_pad");
		});
	}

	/** Lamps in the sand, or nobody would see a thing down there. */
	private void lights() {
		for (int x = -r; x <= r; x += 7) for (int z = -r; z <= r; z += 7) {
			if (!s.inside(x, z, 2)) continue;
			for (int y = -2; y > -14; y--) if (s.solid(x, y, z)) {
				String ground = Sketch.name(s.get(x, y, z));
				if (y < -5 && (ground.equals("sand") || ground.equals("gravel") || ground.equals("clay") || ground.startsWith("prismarine"))) s.set(x, y, z, "sea_lantern");
				break;
			}
		}
	}
}
