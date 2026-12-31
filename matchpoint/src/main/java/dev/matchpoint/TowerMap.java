package dev.matchpoint;

/** Spleef: a slim tower of white stone and ice between the peaks. Inside it there's one floor of snow above the other. */
final class TowerMap extends Playground {
	private static final String TRIM = "smooth_quartz", POST = "quartz_pillar", GLASS = "light_blue_stained_glass";
	private static final Tones ICE = Tones.of("blue_ice", "packed_ice", "packed_ice"), ROCK = Tones.of("cobbled_deepslate", "tuff", "andesite", "stone");
	private static final int POSTS = 12;
	private final int floors, low;

	TowerMap(Sketch s, int floors) {
		super(s);
		this.floors = floors;
		low = -(floors - 1) * Floors.GAP - 5;
		s.bottom = low - 20;
	}

	@Override
	void draw() {
		peaks();
		for (int f = 0; f < floors; f++) {
			int y = -1 - f * Floors.GAP;
			s.disc(r, (x, z, d) -> s.set(x, y, z, "snow_block"));
			for (int i = 0; i < 6; i++) light(Math.cos(Math.TAU * i / 6) * r * 0.66, y + 5, Math.sin(Math.TAU * i / 6) * r * 0.66);
			s.light(0, y + 5, 0, 14);
		}
		walls();
		// Nobody climbs out, and nobody watches from the rim.
		s.ring(r, r + 4, (x, z, d) -> {
			for (int y = d > r + 1.5 ? 0 : 5; y < 24; y++) s.add(x, y, z, "barrier");
		});
		clouds(6, r + 6, r + 18, low - 13);
	}

	/** How far it is from here to the middle of the closest post, along the wall. */
	private double post(int x, int z) {
		return Math.abs(Math.IEEEremainder(Math.atan2(z, x), Math.TAU / POSTS)) * far(x, z);
	}

	/** Tall windows with a point at the top, one for every floor, and slim pillars that go all the way up. */
	private void walls() {
		double half = Math.TAU / POSTS * (r + 0.7) / 2;
		s.ring(r, r + 1.5, (x, z, d) -> {
			double post = post(x, z);
			for (int y = low; y < 5; y++) {
				int up = Math.floorMod(y + 1, Floors.GAP);
				double arch = up >= 1 && up <= 4 ? 1.1 : up == 5 ? 1.8 : up == 6 ? half - 0.6 : 99;
				if (post < 0.9) s.set(x, y, z, POST);
				else if (up == 0 || up == 7 || y <= low + 1) s.set(x, y, z, TRIM);
				else s.set(x, y, z, post < arch ? TRIM : GLASS);
			}
		});
		// Outside: a rib on every pillar that leans against the wall, and a ledge under every row of windows.
		s.ring(r + 1.5, r + 4.4, (x, z, d) -> {
			double post = post(x, z);
			for (int y = low; y < 6; y++) {
				int up = Math.floorMod(y + 1, Floors.GAP);
				double out = r + 2.4 + 2 * Math.pow((4.0 - y) / (4 - low), 1.4);
				if (post < 0.8 && d < out) s.set(x, y, z, POST);
				else if (d < r + 2.5 && up == 0) s.set(x, y, z, TRIM + "_slab[type=top]");
			}
		});
		// A crown of ice: a tall point on every pillar, and a low one between them.
		for (int i = 0; i < POSTS * 2; i++) {
			double a = Math.TAU * i / POSTS / 2, x = Math.cos(a) * (r + 1.6), z = Math.sin(a) * (r + 1.6), tall = i % 2 == 0 ? 7 + i % 4 * 1.2 : 3, wide = i % 2 == 0 ? 1.25 : 0.9;
			sculpt.make(Forms.lean(Forms.turned(x, z, 4.5, 5 + tall, h -> wide * (1 - (h - 4.5) / (tall + 0.6))), x, 4.5, z, a, 0.12), x - 4, 5, z - 4, x + 4, 6 + tall, z + 4, (px, y, pz, up, in) -> ICE.at(s, 0.3 + (y - 5) / tall * 0.6, px, y, pz), true, false);
		}
		// Its foot, down into the rock.
		Forms.Form foot = Forms.turned(0, 0, s.bottom, low - 0.5, y -> r + 3.6 + (low - y) * 0.12);
		sculpt.make(Forms.hollow(foot, 2.4), -r - 8, s.bottom, -r - 8, r + 8, low, r + 8, (x, y, z, up, in) -> post(x, z) < 0.8 ? POST : "polished_diorite");
	}

	/** The mountain it stands on, and the ones next to it: sharp, and white where it's flat enough. */
	private void peaks() {
		// Which way, how far from the wall, how wide and how high.
		double[][] all = {{0.45, 11, 9, 14}, {1.15, 9, 6, low + 12}, {1.9, 11, 7.5, low + 7}, {2.75, 12, 8.5, 6}, {3.5, 9, 6, low + 10}, {4.3, 11, 7.5, low + 5}, {5.1, 10, 7, low + 15}, {5.75, 10, 6.5, low + 8}};
		for (double[] p : all) peak(Math.cos(p[0]) * (r + p[1]), Math.sin(p[0]) * (r + p[1]), p[2], p[3], p[0]);
		// Firs on the lower shelves.
		for (int i = 0; i < 26; i++) {
			double a = i * 2.39996, d = r + 6.5 + i % 5 * 2.2;
			int x = (int) Math.round(Math.cos(a) * d), z = (int) Math.round(Math.sin(a) * d);
			for (int y = 0; y > low - 6; y--) if (s.solid(x, y, z)) {
				if (s.solid(x + 1, y, z) && s.solid(x - 1, y, z) && s.solid(x, y, z + 1) && s.solid(x, y, z - 1)) trees.fir(x, y + 1, z, 7 + i % 4 * 1.5, 2.3, true, "dark_oak", "spruce", "spruce");
				break;
			}
		}
	}

	private void peak(double x, double z, double w, double top, double turn) {
		Forms.Form f = Forms.rough(rocks.peak(x, z, low - 12, w * 1.7, top, turn), s, 0.3, 3, 264);
		sculpt.make(f, x - w * 2.4, s.bottom, z - w * 2.4, x + w * 2.4, top + 1, z + w * 2.4, (a, y, b, up, in) -> {
			if (far(a, b) < r + 1.6) return null;
			// White on whatever isn't too steep, and all white near the top.
			double snow = 0.5 - (y - low) / Math.max(1, top - low) * 0.5 + s.noise(a, b, 4, 266) * 0.14;
			return in < 1.6 && up > snow && y > low - 4 ? "snow_block!" : ROCK.at(s, 0.62 + up * 0.3 + (y - low) * 0.012, a, y, b);
		});
	}
}
