package dev.matchpoint;

/**
 * Spleef: a watchtower on a needle of rock, in the middle of the night. A storm took its roof, and since then a fire
 * burns up there that everybody in the mountains finds their way by. Inside there's one floor of snow above the other.
 */
final class TowerMap extends Playground {
	private static final String WALL = "stone_bricks", POST = "polished_deepslate", BEAM = "spruce_planks", LOG = "stripped_spruce_wood";
	private static final Tones ROCK = Tones.of("tuff", "andesite", "stone", "stone");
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
			// So many lights that the snow is as white in one place as in the next.
			for (int x = -r; x <= r; x += 3) for (int z = -r; z <= r; z += 3) if (far(x, z) < r - 0.5) light(x, y + 5, z);
		}
		walls();
		crown();
		turret();
		foot();
		fire();
		// Nobody climbs out, and nobody watches from the rim.
		s.ring(r, r + 4, (x, z, d) -> {
			for (int y = d > r + 1.5 ? 0 : 5; y < 34; y++) s.shut(x, y, z);
		});
		clouds(6, r + 8, r + 20, low - 13);
	}

	/** How far it is from here to the middle of the closest post, along the wall. */
	private double post(int x, int z) {
		return Math.abs(Math.IEEEremainder(Math.atan2(z, x), Math.TAU / POSTS)) * far(x, z);
	}

	/** Which part of the wall this is, counted from post to post. */
	private int bay(int x, int z) {
		return Math.floorMod((int) Math.floor(Math.atan2(z, x) / Math.TAU * POSTS), POSTS);
	}

	/** Dark brick with a foot of smooth stone, one window with a point in every bay, and beams where the next floor is. */
	private void walls() {
		double half = Math.TAU / POSTS * (r + 0.7) / 2;
		s.ring(r, r + 1.5, (x, z, d) -> {
			double post = post(x, z);
			for (int y = low; y < 2; y++) {
				int up = Math.floorMod(y + 1, Floors.GAP);
				boolean top = y >= 0;
				double sill = up == 5 ? half - 0.45 : up >= 2 && up <= 4 ? half - Math.min(1.5, half * 0.52) : 99;
				if (post < 0.75) s.set(x, y, z, up == 4 && !top ? "shroomlight" : POST);
				else if (up == 7 || up == 0) s.set(x, y, z, up == 0 ? POST : BEAM);
				else if (up == 1) s.set(x, y, z, POST);
				else if (!top && post > sill) s.set(x, y, z, "light_blue_stained_glass");
				else s.set(x, y, z, WALL);
			}
		});
		s.ring(r + 1.5, r + 4.4, (x, z, d) -> {
			double post = post(x, z);
			for (int y = low; y < 3; y++) {
				int up = Math.floorMod(y + 1, Floors.GAP);
				double out = r + 2.4 + 2 * Math.pow((3.0 - y) / (3 - low), 1.4);
				if (post < 0.8 && d < out) s.set(x, y, z, POST);
				else if (d < r + 2.5 && (up == 0 || up == 7)) s.set(x, y, z, up == 0 ? "polished_deepslate_slab" : BEAM);
			}
		});
	}

	/** What's left of the storey above: whole behind, with its windows still in it, and torn off step by step to the front. */
	private void crown() {
		double back = -Math.PI / 2, half = Math.TAU / POSTS * (r + 0.7) / 2;
		s.ring(r, r + 2.4, (x, z, d) -> {
			double a = apart(Math.atan2(z, x), back), post = post(x, z);
			int tall = (int) Math.round(a < 0.75 ? 12 : a < 1.75 ? 12 - (a - 0.75) * 9 : 2.6);
			tall += bay(x, z) * 5 % 3 - 1;
			// To the front nothing is left of it, so one sees how far down it goes.
			if (a > 1.75) tall = post < 0.8 ? new int[] {7, 3, 5, 9, 2}[Math.floorMod((int) Math.round(Math.atan2(z, x) / Math.TAU * POSTS), 5)] : bay(x, z) % 3 == 0 ? 4 : 1;
			if (d > r + 1.5 && post > 0.8 && a < 1.75) return;
			if (d > r + 1.5 && a >= 1.75) return;
			for (int y = 2; y < tall; y++) {
				boolean open = a < 1.6 && y > 2 && y < 9 && post > (y == 8 ? half - 0.4 : y == 7 ? half - 1 : half - Math.min(1.7, half * 0.6)) && d < r + 1.5;
				if (!open) s.set(x, y, z, post < 0.8 ? POST : y == 10 || y == 2 ? POST : WALL);
			}
			if (s.empty(x, tall, z) && s.solid(x, tall - 1, z)) s.set(x, tall, z, "snow[layers=" + (1 + Math.floorMod(x + z, 3)) + "]");
		});
		// A light in every window that's left, and on the posts where there aren't any.
		for (int i = 0; i < POSTS; i++) {
			double a = Math.TAU * i / POSTS;
			int x = (int) Math.round(Math.cos(a) * (r + 1)), z = (int) Math.round(Math.sin(a) * (r + 1));
			for (int y = 12; y > 1; y--) if (POST.equals(s.get(x, y, z))) {
				if (apart(a, back) < 1.6) s.set(x, 4, z, "shroomlight");
				else if (i % 2 == 0) s.set(x, y + 1, z, "lantern");
				break;
			}
		}
		// The ends of its rafters, still up there.
		for (int i = -2; i <= 2; i++) {
			double a = back + i * Math.TAU / POSTS, c = Math.cos(a), sn = Math.sin(a), long1 = new double[] {3, 5.5, 4, 6, 2.6}[i + 2];
			trees.wood(new double[][] {{c * (r + 1.4), 10.5, sn * (r + 1.4), 0.6}, {c * (r + 1.4 - long1), 10.5 + long1 * 0.8, sn * (r + 1.4 - long1), 0.5}}, LOG);
		}
	}

	/** The only part that still has its roof: a slim tower that leans on the back wall, with the light on. */
	private void turret() {
		double a = -Math.PI / 2 + 1.25, x = Math.cos(a) * (r + 4.6), z = Math.sin(a) * (r + 4.6), w = 3.4;
		int top = 19;
		sculpt.make(Forms.turned(x, z, low - 6, top, y -> w + (y > top - 2 ? 0.8 : 0)), x - 6, low - 6, z - 6, x + 6, top, z + 6, (px, y, pz, up, in) -> {
			if (far(px, pz) < r + 0.5) return null;
			double side = Math.abs(Math.IEEEremainder(Math.atan2(pz - z, px - x) - a, Math.TAU / 6)) * w;
			if (y >= top - 1 || y == 11 || y == 2) return POST;
			return in < 1.1 && side < 0.6 && (y > 13 && y < 17 || y > 5 && y < 9) ? "shroomlight" : WALL;
		}, true, false);
		new Mason(s).cone(x, top + 0.6, z, w + 1.7, 10, Tones.of("deepslate_tiles"), "polished_deepslate");
		light(x - Math.cos(a) * 5, 15, z - Math.sin(a) * 5);
	}

	/** Three ribs of dark stone lean together over the tower, and the fire hangs from them in a basket of copper. */
	private void fire() {
		double tip = 27, hang = 15.5, big = Math.min(4.2, 2.4 + r * 0.12);
		for (int i = 0; i < 3; i++) {
			double a = -Math.PI / 2 + Math.TAU * (i + 0.5) / 3, c = Math.cos(a), sn = Math.sin(a), out = r + 2.6;
			trees.wood(Forms.curve(new double[][] {{c * out, -7, sn * out, 0.9}, {c * (out + 0.6), 4, sn * (out + 0.6), 0.95}, {c * out * 0.5, 19, sn * out * 0.5, 0.8}, {-c * 1.4, tip + 1.5, -sn * 1.4, 0.6}}, 7), POST);
			// Iron straps where they're tied to the wall.
			for (int y : new int[] {-5, 1}) s.around((int) Math.round(c * (out + 0.4)), (int) Math.round(sn * (out + 0.4)), -1, 1.6, (x, z, d) -> {
				if (d > 0.4 && POST.equals(s.get(x, y, z))) s.set(x, y, z, "waxed_oxidized_copper");
			});
		}
		sculpt.make(Forms.drum(0, tip - 2.2, 0, tip - 0.4, 1.5, 1.3), -3, tip - 3, -3, 3, tip, 3, (x, y, z, up, in) -> "waxed_oxidized_copper", true, false);
		s.column(0, (int) hang + 3, (int) tip - 3, 0, "iron_chain[axis=y]");
		for (int[] side : SIDES) {
			int e = (int) Math.round(big);
			for (int j = 1; j <= e; j++) s.set(side[0] * j, (int) hang + 5 - (j > 1 ? 1 : 0), side[1] * j, "waxed_weathered_copper");
			for (int y = (int) hang; y < hang + 4; y++) s.set(side[0] * e, y, side[1] * e, "waxed_weathered_copper");
		}
		s.set(0, (int) hang + 5, 0, "waxed_weathered_copper");
		Forms.Form bowl = Forms.both(Forms.egg(0, hang, 0, big, big * 0.95, big), Forms.below(hang + 0.4));
		sculpt.make(bowl, -6, hang - 6, -6, 6, hang + 1, 6, (x, y, z, up, in) -> y >= hang - 0.6 && far(x, z) > big - 1.1 ? "waxed_oxidized_copper" : in > 1.1 ? y > hang - 1.5 ? "magma_block" : "shroomlight" : Math.floorMod((int) Math.round(Math.atan2(z, x) * 3), 2) == 0 ? "waxed_weathered_copper" : "shroomlight", true, false);
		// Tongues of fire.
		for (int i = 0; i < 6; i++) {
			double a = Math.TAU * i / 5, d = i == 5 ? 0 : big * 0.5, tall = i == 5 ? 3.6 : 1.6 + i % 3 * 0.8;
			sculpt.make(Forms.turned(Math.cos(a) * d, Math.sin(a) * d, hang, hang + tall, y -> 1.35 * (1 - (y - hang) / (tall + 0.6))), -5, hang, -5, 5, hang + 5, 5, (x, y, z, up, in) -> y > hang + tall * 0.55 ? "ochre_froglight" : "shroomlight", false, false);
		}
		int e = (int) Math.round(big) - 1;
		for (int[] side : SIDES) s.set(side[0] * e, (int) hang + 1, side[1] * e, "campfire[lit=true]");
	}

	/** Down into the rock, wider and rougher with every storey. */
	private void foot() {
		Forms.Form foot = Forms.turned(0, 0, s.bottom, low - 0.5, y -> r + 2.6 + (low - y) * 0.1);
		sculpt.make(Forms.hollow(foot, 2.4), -r - 8, s.bottom, -r - 8, r + 8, low, r + 8, (x, y, z, up, in) -> post(x, z) < 0.8 ? POST : y > low - 2 ? WALL : "cobbled_deepslate");
		// The needle grows up around it, with a ledge of snow here and there.
		for (int i = 0; i < 9; i++) {
			double a = Math.TAU * i / 9 + 0.3, tall = 7 + i * 5 % 4 * 3.2, x = Math.cos(a) * (r + 3.4), z = Math.sin(a) * (r + 3.4);
			Forms.Form f = Forms.rough(rocks.crag(x, z, s.bottom, 5, 4, low + tall, a, 0.75), s, 0.4, 3, 262);
			sculpt.make(f, x - 9, s.bottom, z - 9, x + 9, low + tall + 1, z + 9, (px, y, pz, up, in) -> far(px, pz) < r + 1.6 ? null : in < 1.5 && up > 0.6 ? "snow_block!" : ROCK.at(s, 0.5 + up * 0.3, px, y, pz));
		}
	}

	/** Sharp and far enough away to leave the sky open. Whatever looks up is white, and the rest is one kind of rock. */
	private void peaks() {
		double[][] all = {{-2.2, 17, 9, 12}, {-1.25, 21, 10.5, 19}, {-0.35, 17, 7.5, 3}, {0.7, 19, 9, 8}, {1.75, 18, 7, -2}, {2.6, 20, 9.5, 13}, {3.5, 16, 6.5, 0}};
		for (double[] p : all) {
			double x = Math.cos(p[0]) * (r + p[1]), z = Math.sin(p[0]) * (r + p[1]), w = p[2], top = p[3];
			Forms.Form f = Forms.rough(rocks.peak(x, z, low - 12, w * 1.8, top, p[0]), s, 0.5, 5, 264);
			sculpt.make(f, x - w * 2.4, s.bottom, z - w * 2.4, x + w * 2.4, top + 1, z + w * 2.4, (a, y, b, up, in) -> {
				if (far(a, b) < r + 5) return null;
				return in < 1.8 && (up > 0.6 || (a - x) * 0.8 + (b - z) * 0.6 + s.noise(a, b, 7, 265) * 2.5 > 0 || y > top - 6 - s.noise(a, b, 5, 265) * 3) ? "snow_block!" : ROCK.at(s, 0.55 + up * 0.3, a, y, b);
			});
		}
		for (int i = 0; i < 40; i++) {
			double a = i * 2.39996, d = r + 9 + i % 6 * 2.2;
			int x = (int) Math.round(Math.cos(a) * d), z = (int) Math.round(Math.sin(a) * d);
			for (int y = 6; y > low - 6; y--) if (s.solid(x, y, z)) {
				if (s.solid(x + 1, y, z) && s.solid(x - 1, y, z) && s.solid(x, y, z + 1) && s.solid(x, y, z - 1)) trees.fir(x, y + 1, z, 6 + i % 4 * 1.5, 2.2, true, "dark_oak", "spruce", "spruce");
				break;
			}
		}
	}
}
