package dev.matchpoint;

/** Sky wars: somebody very big lost a sword here. It went straight through the island in the middle, and the rest is what broke off. */
final class SwordMap extends Playground {
	private final int ring;

	SwordMap(Sketch s) {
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
		sword();
		for (int i = 0; i < s.players; i++) home(i);
		steps();
		s.ring(r + 2, r + 3.4, (x, z, d) -> {
			for (int y = -20; y < Sketch.CEILING; y++) s.add(x, y, z, "barrier");
		});
		clouds(8, ring * 0.4, r + 14, -21);
	}

	/** Grass, burst open where the blade went in. */
	private void middle() {
		Forms.Flat shape = blot(0, 0, 10.5, 0.1, 310);
		isle(0, 0, 14, shape, 17, (x, z) -> 0, "grass_block", GREY);
		s.disc(9, (x, z, d) -> {
			if (s.floor(x, z) != 0) return;
			double a = Math.atan2(z, x), crack = Math.abs(Math.sin(a * 2.5 + 0.6 + s.noise(d, a, 3, 311) * 0.4)) * d;
			if (d < 3.4 || crack < 0.7 && d < 7.5) s.set(x, -1, z, d < 3.4 ? "cobblestone" : "stone");
		});
		// Plates of ground that it pushed up. They lean away from it.
		for (int i = 0; i < 6; i++) {
			double a = Math.TAU * i / 6 + 0.25, d = 4.1 + i % 2 * 0.4;
			Forms.Form f = Forms.lean(Forms.box(Math.cos(a) * d, 0.6, Math.sin(a) * d, 1.1, 1.5 + i % 3 * 0.4, 1.4, 0.2), Math.cos(a) * d, 0, Math.sin(a) * d, a, 0.5);
			if (i == 1 || i == 4) continue;
			sculpt.make(f, Math.cos(a) * d - 3, 0, Math.sin(a) * d - 3, Math.cos(a) * d + 3, 4, Math.sin(a) * d + 3, (x, y, z, up, in) -> GREY.at(s, 0.6 + up * 0.3, x, y, z));
		}
		for (int i = 0; i < 4; i++) {
			double a = Math.TAU * (i + 0.5) / 4;
			int x = (int) Math.round(Math.cos(a) * 6.6), z = (int) Math.round(Math.sin(a) * 6.6);
			for (int y = 0; y < 3; y++) s.clear(x, y, z);
			s.set(x, -1, z, "polished_andesite");
			s.set(x, 0, z, "chest[facing=" + facing(x, z) + "]");
			light(x, 4, z);
		}
		trees.oak(-7.2, 0, 1.2, 0.62, "oak_wood", "oak", "oak", "azalea");
	}

	/** It leans a little. The blade is dull by now, and moss climbs up on it. */
	private void sword() {
		double lean = 0.16, towards = -0.7;
		Forms.Form blade = (x, y, z) -> {
			double w = 3.1 - Math.max(0, -y - 12) * 0.32, u = Math.abs(x), v = Math.abs(z);
			// A flat diamond: thick in the middle, sharp on both sides.
			return Math.max((u / w + v / 1.25 - 1) * 1.1, Math.max(y - 21, -23 - y));
		};
		Forms.Form f = tilt(blade, towards, lean);
		sculpt.make(f, -9, -24, -9, 9, 22, 9, (x, y, z, up, in) -> {
			double[] q = back(x, y, z, towards, lean);
			if (q[1] < 5 + s.noise(x, z, 3, 312) * 3 && q[1] > -3 && Tones.grain(x, y, z) > -0.1) return "mossy_cobblestone!";
			return Math.abs(q[0]) < 0.6 ? "smooth_quartz!" : q[0] > 0 ? "light_gray_concrete" : "iron_block";
		}, true, false);
		// Guard, grip and pommel.
		Forms.Form guard = (x, y, z) -> Math.max(Math.abs(y - 22 - x * x * 0.018) - 1.05, Math.max(Math.abs(x) - 7.5, Math.abs(z) - 1.3));
		sculpt.make(tilt(guard, towards, lean), -14, 19, -14, 14, 29, 14, (x, y, z, up, in) -> "gold_block", true, false);
		sculpt.make(tilt(Forms.drum(0, 23, 0, 31, 1.2, 1.1), towards, lean), -10, 22, -10, 10, 33, 10, (x, y, z, up, in) -> Math.floorMod(y, 3) == 0 ? "stripped_dark_oak_wood" : "dark_oak_wood", true, false);
		sculpt.make(tilt(Forms.ball(0, 32.4, 0, 1.9), towards, lean), -10, 29, -10, 10, 37, 10, (x, y, z, up, in) -> "gold_block", true, false);
		double[] p = out(0, 22, 1.5, towards, lean), q = out(0, 22, -1.5, towards, lean);
		for (double[] at : new double[][] {p, q}) s.set((int) Math.round(at[0]), (int) Math.round(at[1]), (int) Math.round(at[2]), "red_concrete");
		s.heart = 0;
	}

	private static double[] out(double x, double y, double z, double towards, double lean) {
		double c = Math.cos(towards), sn = Math.sin(towards), cb = Math.cos(lean), sb = Math.sin(lean), u = x * cb + y * sb, y2 = -x * sb + y * cb;
		return new double[] {u * c - z * sn, y2, u * sn + z * c};
	}

	private static double[] back(double x, double y, double z, double towards, double lean) {
		double c = Math.cos(towards), sn = Math.sin(towards), cb = Math.cos(lean), sb = Math.sin(lean), u = x * c + z * sn, v = -x * sn + z * c;
		return new double[] {u * cb - y * sb, u * sb + y * cb, v};
	}

	private static Forms.Form tilt(Forms.Form f, double towards, double lean) {
		return (x, y, z) -> {
			double[] q = back(x, y, z, towards, lean);
			return f.at(q[0], q[1], q[2]);
		};
	}

	/** Everyone gets the same: even ground, three chests, a tree at the back, and a tent to come out of. */
	private void home(int i) {
		int[] at = isle(i, s.players);
		double a = Math.atan2(at[1], at[0]);
		isle(at[0], at[1], 8, blot(at[0], at[1], 6, 0.14, 313 + i), 10 + i % 3 * 2, (x, z) -> 0, "grass_block", GREY);
		s.around(at[0], at[1], -1, 4.6, (x, z, d) -> {
			if (!s.solid(x, -1, z)) s.set(x, -1, z, "grass_block");
			if (!s.solid(x, -2, z)) s.set(x, -2, z, "dirt");
			s.floor(x, z, 0);
		});
		double c = Math.cos(a), sn = Math.sin(a), bx = at[0] + c * 3.9 - sn * 1.6, bz = at[1] + sn * 3.9 + c * 1.6;
		switch (i % 4) {
			case 0 -> trees.birch(bx, 0, bz, 10, 2.6, "birch", "birch", "azalea");
			case 1 -> trees.fir(bx, 0, bz, 10, 2.8, false, "dark_oak", "spruce", "spruce");
			case 2 -> trees.oak(bx, 0, bz, 0.6, "oak_wood", "oak", "oak", "azalea");
			default -> trees.umbrella(bx, 0, bz, 0.75, "acacia_wood", "jungle", "acacia", "acacia");
		}
		// A rock on the other side of it, with a step to look out from.
		int rx = (int) Math.round(at[0] + c * 3.6 + sn * 2.6), rz = (int) Math.round(at[1] + sn * 3.6 - c * 2.6);
		sculpt.make(rocks.shard(rx, 0.3, rz, 1.9, 1.7, 1.7, 0.7), rx - 3, 0, rz - 3, rx + 3, 3, rz + 3, (x, y, z, up, in) -> GREY.at(s, 0.6 + up * 0.3, x, y, z));
		for (int k = 0; k < 3; k++) {
			double b = a + Math.PI + (k - 1) * 1.55 + (k == 1 ? 0.5 : 0);
			int cx = at[0] + (int) Math.round(Math.cos(b) * 3.1), cz = at[1] + (int) Math.round(Math.sin(b) * 3.1);
			for (int y = 0; y < 4; y++) s.clear(cx, y, cz);
			if (!s.solid(cx, -1, cz)) s.set(cx, -1, cz, "grass_block");
			s.set(cx, 0, cz, "chest[facing=" + facing(at[0] - cx, at[1] - cz) + "]");
		}
		for (int y = 0; y < 4; y++) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (!String.valueOf(s.get(at[0] + dx, y, at[1] + dz)).startsWith("chest")) s.clear(at[0] + dx, y, at[1] + dz);
		light(at[0], 4, at[1]);
		s.around(at[0], at[1], 2, 6, (x, z, d) -> {
			if (s.empty(x, 0, z) && "grass_block".equals(s.get(x, -1, z)) && s.noise(x, z, 3, 314) > 0.35) s.set(x, 0, z, "short_grass");
		});
	}

	/** Small rocks between the middle and everyone, to rest on. */
	private void steps() {
		int all = s.players;
		if (ring < 28) return;
		for (int i = 0; i < all; i++) {
			if (all > 10 && i % 2 == 1) continue;
			double a = Math.TAU * (i + 0.5) / all, out = (ring + 9) / 2.0, x = Math.cos(a) * out, z = Math.sin(a) * out;
			int y = i % 2 == 0 ? 2 : -1;
			isle(x, z, 3.6, blot(x, z, 2.6, 0.2, 330 + i), 6, (p, q) -> y, "grass_block", GREY);
		}
	}
}
