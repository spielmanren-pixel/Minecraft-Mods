package dev.matchpoint;

/** Houses with rooms in them. A town picks one way to build, and every house of it differs in size, not in style. */
final class Houses {
	/** What they build with here. */
	static final class Style {
		String base = "stone_bricks", wall = "white_terracotta", post = "stripped_dark_oak_log", beam = "stripped_dark_oak_log", trim = "dark_oak_planks", floor = "oak_planks", shutter = "spruce", glass = "glass_pane", step = "stone_brick";
		/** What the roof is made of, or null for a flat one with a wall around it. */
		Tones roof;
		Mason.Bend bend = Mason.SWEPT;
		/** How steep the roof is, how far it hangs over, and how far each floor sticks out over the one below. */
		double pitch = 1.1, out = 1;
		int jut;
		/** A balcony over the door. */
		boolean balcony;
		/** Beams that show between the floors and along the walls. */
		boolean frame = true;
		/** Walls of whole logs that cross at the corners, from this floor on up. Null where nobody builds like that. */
		String logs;
		int from;
	}

	/** How high one floor is, with what separates it from the next. */
	static final int FLOOR = 4;
	private final Sketch s;
	private final Mason mason;

	Houses(Sketch s) {
		this.s = s;
		this.mason = new Mason(s);
	}

	/** Where windows go on a wall this wide, seen from its middle. */
	private static boolean window(int at, int half) {
		int n = Math.max(1, (int) Math.round((2 * half - 1) / 3.2));
		for (int i = 0; i < n; i++) {
			double p = (i + 0.5) / n * 2 * half - half;
			if (at == (p < 0 ? -1 : 1) * (int) Math.round(Math.abs(p))) return true;
		}
		return false;
	}

	/**
	 * A house whose front is at the plot, and that reaches back from there.
	 *
	 * @param half half of its width, @param deep how far back it goes (an even number, 6 or more)
	 * @param gable whether its gable looks at the street
	 */
	void build(Mason.Plot p, int half, int deep, int floors, boolean gable, Style st) {
		int top = floors * FLOOR;
		for (int f = 0; f < floors; f++) {
			int h = f * FLOOR, v0 = f > 0 ? -st.jut : 0, mid = (v0 + deep) / 2, reach = deep - mid;
			for (int u = -half; u <= half; u++) for (int v = v0; v <= deep; v++) {
				boolean side = Math.abs(u) == half, end = v == v0 || v == deep, wall = side || end, corner = side && end;
				for (int y = h; y < h + FLOOR; y++) p.clear(u, y, v);
				p.set(u, h - 1, v, f > 0 && wall && st.frame ? beam(st, end) : f == 0 && wall ? st.base : st.floor);
				if (f == 0) {
					p.floor(u, v, 0);
					for (int y = -2; y > -4; y--) if (!s.solid(p.wx(u, v), p.y + y, p.wz(u, v))) p.set(u, y, v, st.base);
				}
				if (!wall) continue;
				int along = end ? u : v - mid, len = end ? half : reach;
				boolean win = !corner && window(along, len) && !(f == 0 && v == v0 && Math.abs(u) < 2);
				// A post halfway between two windows.
				boolean post = corner || st.frame && f > 0 && !win && !window(along - 1, len) && !window(along + 1, len);
				for (int y = 0; y < FLOOR - 1; y++) p.set(u, h + y, v, post ? st.frame || f == 0 ? st.post : st.wall : f == 0 && y == 0 ? st.base : win && y > 0 ? st.glass : st.wall);
				if (st.logs != null && f >= st.from) {
					for (int y = 0; y < FLOOR; y++) if (corner || !win || y == 0 || y == FLOOR - 1) p.set(u, h + y, v, st.logs + "[axis=" + (corner ? y % 2 == 0 ? "x" : "z" : end ? "x" : "z") + "]");
					// Where two walls meet, the ends of the logs stick out.
					if (corner) for (int y = 0; y < FLOOR; y++) p.add(y % 2 == 0 ? u + Integer.signum(u) : u, h + y, y % 2 == 0 ? v : v == v0 ? v - 1 : v + 1, st.logs + "[axis=" + (y % 2 == 0 ? "x" : "z") + "]");
				} else p.set(u, h + FLOOR - 1, v, st.frame || f == floors - 1 && st.roof == null ? beam(st, end) : st.wall);
				if (win && st.shutter != null) shutters(p, u, v, h, end, v == v0, len, along, st);
			}
			if (st.jut > 0 && f > 0) for (int u = -half; u <= half; u++) if (Math.abs(u) == half || f == 1 && Math.abs(u) == 2) p.add(u, h - 2, v0, st.step + "_stairs[facing=north,half=top]");
		}
		// The way in.
		for (int y = 0; y < 2; y++) p.clear(0, y, 0);
		p.set(0, -1, 0, st.base);
		p.set(0, 2, 0, st.frame ? beam(st, true) : st.base);
		for (int sgn : new int[] {-1, 1}) for (int y = 0; y < 2; y++) p.set(sgn, y, 0, st.frame ? st.post : st.base);
		if (floors > 1) stairs(p, half, deep, floors, st);
		if (floors > 1 && st.balcony) balcony(p, half, st);
		if (st.roof == null) flat(p, half, deep, top, st);
		else roof(p, half, deep, top, floors > 1 ? -st.jut : 0, gable, st);
		for (int f = 0; f < floors; f++) s.light(p.wx(0, deep / 2), p.y + f * FLOOR + 1, p.wz(0, deep / 2), 12);
	}

	private static String beam(Style st, boolean across) {
		return st.beam.endsWith("_log") || st.beam.endsWith("_wood") ? st.beam + "[axis=" + (across ? "x" : "z") + "]" : st.beam;
	}

	private void shutters(Mason.Plot p, int u, int v, int h, boolean end, boolean front, int len, int along, Style st) {
		String facing = end ? front ? "south" : "north" : u < 0 ? "west" : "east";
		for (int sgn : new int[] {-1, 1}) {
			if (Math.abs(along + sgn) >= len) continue;
			int a = end ? u + sgn : u + (u < 0 ? -1 : 1), b = end ? v + (front ? -1 : 1) : v + sgn;
			for (int y = 1; y < 3; y++) p.add(a, h + y, b, st.shutter + "_trapdoor[facing=" + facing + ",open=true,half=" + (y == 1 ? "bottom" : "top") + "]");
		}
	}

	private void balcony(Mason.Plot p, int half, Style st) {
		String wood = Tones.steps(st.trim);
		int v0 = -st.jut;
		for (int u = -half; u <= half; u++) {
			for (int v = v0 - 2; v < v0; v++) p.set(u, FLOOR - 1, v, wood + "_slab[type=top]");
			p.set(u, FLOOR, v0 - 2, wood + "_fence");
			if (Math.abs(u) == half) {
				p.set(u, FLOOR, v0 - 1, wood + "_fence");
				p.set(u, FLOOR - 2, v0 - 1, wood + "_stairs[facing=north,half=top]");
			}
		}
		for (int y = 0; y < 2; y++) p.clear(0, FLOOR + y, v0);
	}

	/** Whether nobody starts where a house like this would stand, and nothing else is there. */
	boolean free(Mason.Plot p, int half, int deep, int margin) {
		for (int u = -half - margin; u <= half + margin; u++) for (int v = -margin; v <= deep + margin; v++) {
			int x = p.wx(u, v), z = p.wz(u, v);
			if (s.toStart(x, z) < 3) return false;
			for (int y = 1; y < 5; y++) if (!s.empty(x, p.y + y, z) && !String.valueOf(s.get(x, p.y + y, z)).matches("(snow|snow_block|grass_block|dirt|stone|moss_block)(\\[.*)?")) return false;
		}
		return true;
	}

	/** Even ground under a house: what's too high goes, and what's too low gets a wall. */
	void level(Mason.Plot p, int half, int deep, String foot, String ground) {
		for (int u = -half - 1; u <= half + 1; u++) for (int v = -2; v <= deep + 1; v++) {
			int x = p.wx(u, v), z = p.wz(u, v);
			boolean in = Math.abs(u) <= half && v >= 0 && v <= deep;
			for (int y = p.y; y < p.y + 12; y++) s.clear(x, y, z);
			for (int y = p.y - 1; y > p.y - 8 && !s.solid(x, y, z); y--) s.set(x, y, z, y == p.y - 1 && !in ? ground : foot);
			s.floor(x, z, p.y);
		}
	}

	/** Up along the back wall. */
	private void stairs(Mason.Plot p, int half, int deep, int floors, Style st) {
		String wood = Tones.steps(st.floor);
		for (int f = 0; f + 1 < floors; f++) {
			int sgn = f % 2 == 0 ? 1 : -1, h = f * FLOOR, from = half - 1;
			for (int i = 0; i < FLOOR; i++) {
				int u = sgn * (from - (FLOOR - 1) + i) - sgn * Math.max(0, 0);
				p.set(u, h + i, deep - 1, wood + "_stairs[facing=" + (sgn > 0 ? "east" : "west") + "]");
				for (int y = i + 1; y < i + 4; y++) if (h + y < floors * FLOOR) p.clear(u, h + y, deep - 1);
				if (i > 0) for (int y = 0; y < i; y++) p.set(u, h + y, deep - 1, st.floor);
			}
		}
	}

	private void roof(Mason.Plot p, int half, int deep, int top, int v0, boolean gable, Style st) {
		if (gable) {
			Mason.Plot q = new Mason.Plot(s, p.wx(-half, 0), p.y, p.wz(-half, 0), p.turn + 1);
			double rise = (half + 0.5 + st.out) * st.pitch;
			mason.gableEnds(q, -deep, 0, -v0, half * 2, top, rise, st.out, st.bend, st.wall, st.frame ? st.post : null);
			mason.gable(q, -deep, 0, -v0, half * 2, top, rise, st.out, st.out * 0.8, st.bend, st.roof, st.trim);
			for (int v : new int[] {v0, deep}) for (int y = top; y < top + 2; y++) p.set(0, y, v, st.glass);
		} else {
			double rise = ((deep - v0) / 2.0 + 0.5 + st.out) * st.pitch;
			mason.gableEnds(p, -half, v0, half, deep, top, rise, st.out, st.bend, st.wall, st.frame ? st.post : null);
			mason.gable(p, -half, v0, half, deep, top, rise, st.out, st.out * 0.8, st.bend, st.roof, st.trim);
			int mid = (v0 + deep) / 2;
			for (int u : new int[] {-half, half}) for (int y = top; y < top + 2; y++) p.set(u, y, mid, st.glass);
		}
	}

	private void flat(Mason.Plot p, int half, int deep, int top, Style st) {
		for (int u = -half; u <= half; u++) for (int v = 0; v <= deep; v++) {
			boolean rim = Math.abs(u) == half || v == 0 || v == deep;
			p.set(u, top - 1, v, rim ? st.trim : st.floor);
			if (rim) p.set(u, top, v, st.wall);
			p.floor(u, v, 0);
		}
	}

	/** A chimney that goes through the roof. */
	void chimney(Mason.Plot p, int u, int v, int from, int to, String brick) {
		for (int h = from; h <= to; h++) p.set(u, h, v, brick);
		p.set(u, to + 1, v, Tones.steps(brick) + "_slab");
	}
}
