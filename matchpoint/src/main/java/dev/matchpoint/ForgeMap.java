package dev.matchpoint;

/** Anvil rain: the floor of an old ironworks at night. Brick arches all around, fire behind them, and no roof any more. */
final class ForgeMap extends Playground {
	private static final Tones BRICK = Tones.of("nether_bricks", "bricks", "bricks", "bricks");
	private final int arches;

	ForgeMap(Sketch s) {
		super(s);
		arches = r < 11 ? 12 : 16;
	}

	@Override
	void draw() {
		floor(0, 0, 0, r + 0.4, (x, y, z) -> Anvils.plain(x, z));
		s.ring(r + 0.4, r + 1.5, (x, z, d) -> {
			s.set(x, -1, z, "polished_blackstone");
			for (int y = 0; y < 26; y++) s.shut(x, y, z);
		});
		fire();
		hall();
		chimneys();
		beams();
		under();
		for (int i = 0; i < 6; i++) light(Math.cos(Math.TAU * i / 6) * r * 0.6, 5, Math.sin(Math.TAU * i / 6) * r * 0.6);
		clouds(5, r + 4, r + 18, -23);
	}

	/** Iron that melts, in a channel between the floor and the arches. */
	private void fire() {
		s.ring(r + 1.5, r + 4.6, (x, z, d) -> {
			s.set(x, -4, z, "blackstone");
			s.set(x, -3, z, "blackstone");
			s.set(x, -2, z, "lava");
		});
		s.disc(r + 1.5, (x, z, d) -> {
			for (int y = -4; y < -1; y++) s.set(x, y, z, "polished_blackstone_bricks");
		});
	}

	/** Two rows of arches, the upper one half as wide. */
	private void hall() {
		double in = r + 4.6, end = r + 7.6;
		int first = 8, high = 15;
		s.ring(in, end, (x, z, d) -> {
			double a = Math.atan2(z, x), post = Math.abs(Math.IEEEremainder(a, Math.TAU / arches)) * (r + 5.5), half = Math.PI / arches * (r + 5.5), off = half - post;
			double small = Math.abs(Math.IEEEremainder(a, Math.TAU / arches / 2)) * (r + 5.5), half2 = half / 2, off2 = half2 - small;
			for (int y = -4; y <= high; y++) {
				double t = d - in;
				if (y == first || y == high) {
					s.set(x, y, z, t < 1 ? "polished_blackstone" : "bricks");
					continue;
				}
				if (y < 0) {
					s.set(x, y, z, "polished_blackstone_bricks");
					continue;
				}
				double wide = half - 1.15, arch = y < first ? first - 1.6 - y : 0, open = y < first ? y <= first - 1.6 - wide ? wide : Math.sqrt(Math.max(0, wide * wide - Math.pow(y - (first - 1.6 - wide), 2))) : 0;
				double wide2 = half2 - 0.75, base2 = high - 1.4 - wide2, open2 = y > first + 1 ? y <= base2 ? wide2 : Math.sqrt(Math.max(0, wide2 * wide2 - Math.pow(y - base2, 2))) : 0;
				boolean hole = y < first ? off < open : off2 < open2;
				if (hole) {
					// The lower ones glow from the ovens behind them.
					if (y >= first) continue;
					int bay = Math.floorMod((int) Math.floor(a / (Math.TAU / arches)), 4);
					// Three with a fire at the foot of a wall that's red from it, and one where the doors of an oven are.
					if (t > 2) s.set(x, y, z, bay == 1 && y < 4 && off < 1.6 ? y == 3 ? "polished_blackstone" : "blast_furnace[facing=" + facing(-x, -z) + ",lit=true]" : y < 2 && bay != 1 ? "shroomlight" : y < 4 ? "red_nether_bricks" : "nether_bricks");
					else if (y == 0) s.set(x, y, z, bay == 1 ? "polished_blackstone_bricks" : t > 1 ? "magma_block" : "polished_blackstone_brick_slab");
					else if (y > 2 && bay != 1 && t > 1 && off < 0.5 && y > 3) s.set(x, y, z, "iron_chain[axis=y]");
					continue;
				}
				boolean rim = y < first ? off < open + 0.9 : false;
				s.set(x, y, z, rim && t < 1 ? "polished_blackstone_bricks" : BRICK.at(s, 0.35 + y * 0.03, x, y, z));
			}
			s.floor(x, z, high + 1);
		});
		// Where the roof was, the wall broke off: high on one side and low on the other.
		s.ring(in, end, (x, z, d) -> {
			double a = Math.atan2(z, x), top = 2.2 + 2 * Math.cos(a - 2.4) + s.noise(x, z, 4, 290) * 1.8;
			for (int y = 1; y <= top; y++) s.set(x, high + y, z, y > top - 1 && d > in + 1 ? "brick_slab" : BRICK.at(s, 0.7, x, high + y, z));
		});
		// Flat pillars outside, and a ledge on top of them.
		s.ring(end, end + 1.1, (x, z, d) -> {
			double post = Math.abs(Math.IEEEremainder(Math.atan2(z, x), Math.TAU / arches)) * d;
			for (int y = -4; y <= high; y++) if (y == high || y == first || y < -2) s.set(x, y, z, "polished_blackstone_bricks");
			else if (post < 1.2) s.set(x, y, z, "bricks");
		});
	}

	/** Two tall ones that still smoke, and one that broke. */
	private void chimneys() {
		double[][] all = {{2.35, 34, 2.9}, {2.95, 28, 2.6}, {-0.7, 13, 3.1}};
		for (double[] c : all) {
			double x = Math.cos(c[0]) * (r + 13), z = Math.sin(c[0]) * (r + 13), top = c[1], w = c[2];
			boolean broken = top < 20;
			Forms.Form tube = Forms.turned(x, z, -8, top, y -> w * (1.15 - 0.36 * (y + 8) / 42) + (y > top - 2 && !broken ? 0.5 : 0) + (y < 3 ? 0.7 : 0));
			sculpt.make(Forms.hollow(tube, 1.2), x - w - 3, -8, z - w - 3, x + w + 3, top + 1, z + w + 3, (px, y, pz, up, in) -> broken && y > top - 4 + s.noise(px, pz, 2.5, 291) * 4 ? null : !broken && (y > top - 2 || Math.floorMod(y, 11) == 5) ? "polished_blackstone_bricks!" : BRICK.at(s, 0.3 + (y + 8) * 0.02, px, y, pz) + "!");
			if (broken) continue;
			s.set((int) Math.round(x), (int) top - 3, (int) Math.round(z), "hay_block");
			s.set((int) Math.round(x), (int) top - 2, (int) Math.round(z), "campfire[signal_fire=true]");
		}
	}

	/** What's left of the roof: a wheel of iron, held by its spokes. Anvils hang from it, and one spoke is gone. */
	private void beams() {
		int high = 17, n = 8;
		double hub = r * 0.58;
		s.ring(hub - 0.55, hub + 0.55, (x, z, d) -> s.set(x, high, z, "polished_deepslate"));
		for (int i = 0; i < n; i++) {
			double a = Math.TAU * i / n + 0.2, c = Math.cos(a), sn = Math.sin(a);
			for (double d = hub; d < r + 5.5; d += 0.4) {
				if (i == 5 && d < r + 1) continue;
				s.set((int) Math.round(c * d), high, (int) Math.round(sn * d), "polished_deepslate");
			}
			if (i % 2 != 0) continue;
			int x = (int) Math.round(c * hub), z = (int) Math.round(sn * hub);
			for (int h = 1; h <= 2 + i / 2 % 2; h++) s.set(x, high - h, z, "iron_chain[axis=y]");
			s.set(x, high - 3 - i / 2 % 2, z, "iron_block");
		}
		// On top of the wheel, the biggest anvil there ever was. Two beams carry it.
		for (int d = (int) -hub; d <= hub; d++) for (int side : new int[] {-2, 2}) {
			s.set(d, high, side, "polished_deepslate");
			s.set(side, high, d, "polished_deepslate");
		}
		Forms.Form anvil = Forms.all(Forms.box(0, high + 1, 0, 3.4, 0.9, 2.4, 0.3), Forms.box(0, high + 2, 0, 2.4, 0.8, 1.6, 0.3), Forms.box(0, high + 3.6, 0, 1.5, 1.6, 1.1, 0.3), Forms.box(0.4, high + 6, 0, 5, 1.5, 2.2, 0.4));
		sculpt.make(anvil, -7, high + 1, -4, 7, high + 8, 4, (x, y, z, up, in) -> y >= high + 7 ? "polished_andesite" : "polished_deepslate", true, true);
	}

	private void under() {
		Forms.Form f = Forms.rough(Forms.turned(0, 0, -25, -4.5, y -> (r + 17) * Math.pow(Sketch.clamp((y + 26) / 21, 0, 1), 0.5)), s, 1.6, 6, 292);
		int far = r + 19;
		sculpt.make(f, -far, -25, -far, far, -5, far, (x, y, z, up, in) -> up > 0.7 && in < 1.2 ? s.noise(x, z, 5, 293) > 0.1 ? "coarse_dirt" : "andesite" : Tones.of("blackstone", "cobbled_deepslate", "tuff").at(s, 0.5 + (y + 14) * 0.03, x, y, z), false, false);
		// Heaps of coal and slag.
		for (int i = 0; i < 7; i++) {
			double a = i * 0.9 + 0.4, x = Math.cos(a) * (r + 13.5), z = Math.sin(a) * (r + 13.5);
			if (apart(a, 2.35) < 0.45 || apart(a, 2.95) < 0.4 || apart(a, -0.7) < 0.5) continue;
			sculpt.make(Forms.both(Forms.egg(x, -5.4, z, any(2.2, 3.4), any(2, 3.2), any(2.2, 3.2)), Forms.above(-4.6)), x - 5, -5, z - 5, x + 5, 0, z + 5, (p, y, q, up, in) -> i(p, q) ? "coal_block" : "basalt", false, false);
		}
	}

	private static boolean i(int x, int z) {
		return Tones.grain(x, 1, z) > 0;
	}
}
