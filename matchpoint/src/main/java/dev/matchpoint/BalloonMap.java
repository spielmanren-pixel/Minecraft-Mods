package dev.matchpoint;

/** Bridge battle: two pieces of land that would fall, if a balloon in their own color didn't carry each of them. */
final class BalloonMap extends Playground {
	BalloonMap(Sketch s) {
		super(s);
	}

	@Override
	void draw() {
		for (int side : new int[] {-1, 1}) {
			land(side);
			balloon(side);
		}
		int shore = Bridges.SHORE;
		for (int x = -shore + 1; x < shore; x++) for (int z = -1; z <= 1; z++) {
			s.set(x, -1, z, (x == 0 ? "white" : x < 0 ? "red" : "blue") + "_terracotta");
			s.floor(x, z, 0);
		}
		for (int x = -shore + 3; x < shore; x += 6) light(x, 5, 0);
		wall();
		// Small ones, far away, that have nothing to carry.
		double[][] others = {{1.25, r + 13, 6, 3.4, 0}, {1.75, r + 18, 15, 2.8, 1}, {-1.4, r + 14, 11, 3.8, 2}, {-1.9, r + 18, 0, 2.6, 3}};
		String[] colors = {"yellow", "white", "orange", "lime"};
		for (double[] o : others) small(Math.cos(o[0]) * o[1], (int) o[2], Math.sin(o[0]) * o[1], o[3], colors[(int) o[4]]);
		clouds(7, 6, r + 16, -20);
	}

	private static String color(int side) {
		return side < 0 ? "red" : "blue";
	}

	/** Land as it was torn out of a meadow: a path, a hole with a rim, and a small shed next to it. */
	private void land(int side) {
		int shore = Bridges.SHORE, hole = Bridges.HOLE, isle = Bridges.ISLE;
		String team = color(side);
		for (int x = shore - 1; x <= hole + 6; x++) for (int z = -isle - 2; z <= isle + 2; z++) {
			double t = Math.max(Math.abs(z) / (isle + 1.5), Math.abs(x - (shore + hole + 4) / 2.0) / ((hole + 4 - shore) / 2.0 + 1.2)) + s.noise(x * side, z, 3, 93) * 0.09;
			if (t > 1 && Math.abs(z) > 1 || t > 1.15) continue;
			boolean path = Math.abs(z) <= 1 && x < hole - 2, ring = Math.max(Math.abs(x - hole), Math.abs(z)) == 2, inside = Math.max(Math.abs(x - hole), Math.abs(z)) <= 1;
			if (!inside) s.set(side * x, -1, z, ring ? team + "_concrete" : path ? "dirt_path" : "grass_block");
			int down = (int) Math.round(3 + Math.pow(1 - Math.min(1, t), 0.8) * 13 + s.noise(x, z, 3, 95) * 2.4);
			if (inside || ring) down = Math.max(down, 9);
			for (int k = 2; k <= down; k++) {
				if (inside && k <= 6) continue;
				s.set(side * x, -k, z, inside && k == 7 ? "purple_stained_glass" : inside && k == 8 ? "sea_lantern" : ring ? k < 7 ? team + "_concrete" : "polished_blackstone" : k <= 3 ? "dirt" : GREY.at(s, 0.8 - k * 0.04, side * x, -k, z));
			}
			if (!inside) s.floor(side * x, z, 0);
		}
		for (int z : new int[] {-4, 4}) light(side * (shore + 5), 4, z);
	}

	/** Big enough to carry all that. Its ropes go all the way around the land. */
	private void balloon(int side) {
		double cx = side * (Bridges.HOLE - 3), low = 13, wide = 11, high = wide * 1.1, cy = low + 4 + high * 0.86;
		String team = color(side);
		// Round on top, and drawn together towards its mouth.
		java.util.function.DoubleUnaryOperator w = y -> {
			double t = (y - cy) / high;
			return t > 0 ? wide * Math.sqrt(Math.max(0, 1 - t * t)) : Forms.mix(wide, 2.6, Math.pow(Sketch.clamp((cy - y) / (cy - low - 1), 0, 1), 1.8));
		};
		Forms.Form skin = Forms.turned(cx, 0, low + 1, cy + high, w);
		int gores = 16;
		sculpt.make(Forms.hollow(skin, 1.3), cx - wide - 1, low, -wide - 1, cx + wide + 1, cy + high + 1, wide + 1, (x, y, z, up, in) -> {
			int gore = Math.floorMod((int) Math.floor((Math.atan2(z, x - cx) + Math.PI) / Math.TAU * gores), 2);
			double t = (y - cy) / high;
			return Math.abs(t + 0.02) < 0.09 ? "white_wool" : t > 0.93 ? "white_wool" : gore == 0 && t < -0.02 ? "white_wool" : team + "_wool";
		}, true, false);
		// The burner, and the ring that everything hangs from.
		int x0 = (int) Math.round(cx), y0 = (int) low;
		for (double a = 0; a < Math.TAU; a += 0.15) s.set((int) Math.round(cx + Math.cos(a) * 2.6), y0, (int) Math.round(Math.sin(a) * 2.6), "dark_oak_planks");
		s.set(x0, y0, 0, "shroomlight");
		for (int[] q : SIDES) s.set(x0 + q[0], y0, q[1], "dark_oak_planks");
		// Six ropes, down to the rim of the land. None of them hangs where anyone walks.
		for (int i = 0; i < 6; i++) {
			double a = (i < 3 ? 1 : -1) * (0.95 + i % 3 * 0.62), ex = cx - side + Math.cos(a) * 9.6, ez = Math.sin(a) * 9.8, fx = cx + Math.cos(a) * 2.6, fz = Math.sin(a) * 2.6;
			s.line(fx, low - 1, fz, ex, 0, ez, 0.2, "oak_fence");
			int x = (int) Math.round(ex), z = (int) Math.round(ez);
			s.set(x, -1, z, "stripped_dark_oak_wood");
			s.set(x, 0, z, "stripped_dark_oak_wood");
		}
	}

	private void small(double cx, int y, double cz, double w, String color) {
		double cy = y + 3 + w * 1.5;
		Forms.Form f = Forms.turned(cx, cz, y + 2.5, cy + w, h -> h > cy ? w * Math.sqrt(Math.max(0, 1 - Math.pow((h - cy) / w, 2))) : Forms.mix(w, 0.9, Math.pow((cy - h) / (cy - y - 2.5), 1.8)));
		sculpt.make(f, cx - w - 1, y + 2, cz - w - 1, cx + w + 1, cy + w + 1, cz + w + 1, (x, h, z, up, in) -> Math.abs(h - cy) < 0.6 ? color.equals("white") ? "light_gray_wool" : "white_wool" : color + "_wool", true, false);
		int x = (int) Math.round(cx), z = (int) Math.round(cz);
		s.box(x - 1, y - 1, z - 1, x + 1, y, z + 1, (a, b, c) -> b == y && a == x && c == z ? null : "spruce_planks");
		for (int[] q : new int[][] {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) s.column(x + q[0], y + 1, y + 2, z + q[1], "spruce_fence");
	}
}
