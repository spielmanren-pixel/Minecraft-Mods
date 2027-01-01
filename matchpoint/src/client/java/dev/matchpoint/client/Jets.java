package dev.matchpoint.client;

import java.util.Arrays;

/**
 * How the water in the lobby's fountain moves. Every drop flies like a real one: a jet isn't a fixed line that wobbles,
 * it's made of water that left the nozzle a moment ago, as fast and in the direction the nozzle had then. So when the
 * jets turn, the turn runs along the water. Nothing here knows the game, it's only where everything is at a time.
 */
public final class Jets {
	/** Where the four pictures are in the texture: from and to, across. The long ones repeat after half of it. */
	private static final float[] SHEET = {0, 0.25f}, JET = {0.25f, 0.375f};
	private static final float[] RING = {0.5f, 0, 0.75f, 0.25f}, DROP = {0.75f, 0, 0.8125f, 0.0625f}, FOAM = {0.5f, 0.5f, 0.75f, 0.75f};
	private static final double G = 9.8, TAU = Math.PI * 2;
	/** The water in the basin and in the bowl, and the two places it leaves from: the ring of nozzles and the one in the middle. */
	private static final double LOW = 0.92, HIGH = 2.9, RIM = 4.02, NOZZLE = 1.03, TOP = 4.02;
	private static final int JETS = 12, STRANDS = 16;
	/** Water is cut into pieces that left within this many seconds. They stay the same pieces all the way. */
	private static final double CUT = 0.075;
	/** How long each of the four parts of the show is, in seconds, and how long one turns into the next. */
	private static final double ACT = 11, TURN = 1.4;

	/** Four corners of x, y, z, u, v for each piece, its color, and how far away it is. */
	private float[] corners = new float[20 * 1024];
	private int[] colors = new int[1024];
	private long[] order = new long[1024];
	private int count;
	private double ex, ey, ez, time;

	public int count() {
		return count;
	}

	/** The pieces from the farthest to the nearest. */
	public int piece(int i) {
		return (int) order[i];
	}

	public float[] corners() {
		return corners;
	}

	public int color(int piece) {
		return colors[piece];
	}

	/** Everything there is at this time, seen from here. Counted from the middle of the fountain, on the floor of the square. */
	public void at(double time, double ex, double ey, double ez, boolean near) {
		this.time = time;
		this.ex = ex;
		this.ey = ey;
		this.ez = ez;
		count = 0;
		curtain();
		for (int i = 0; i < JETS; i++) jet(i, near);
		for (int i = 0; i < STRANDS; i++) strand(i);
		if (near) pool();
		for (int i = 0; i < count; i++) {
			float x = 0, y = 0, z = 0;
			for (int c = 0; c < 4; c++) {
				x += corners[i * 20 + c * 5];
				y += corners[i * 20 + c * 5 + 1];
				z += corners[i * 20 + c * 5 + 2];
			}
			double far = Math.sqrt(square(x / 4 - ex) + square(y / 4 - ey) + square(z / 4 - ez));
			order[i] = (long) ((4096 - far) * 1024) << 32 | i;
		}
		Arrays.sort(order, 0, count);
	}

	private static double square(double a) {
		return a * a;
	}

	// The show

	/** How much of a part of the show there is when water leaves at this time. */
	private static double act(int which, double s) {
		double at = s / ACT % 4, off = Math.abs(at - which - 0.5);
		off = Math.min(off, 4 - off);
		return smooth((0.5 + TURN / ACT / 2 - off) / (TURN / ACT));
	}

	private static double smooth(double a) {
		double c = Math.clamp(a, 0, 1);
		return c * c * (3 - 2 * c);
	}

	private static double part(double a) {
		return a - Math.floor(a);
	}

	/** A number that's always the same for the same thing, from 0 to 1. */
	private static double luck(int a, int b) {
		int h = a * 0x1f1f1f1f ^ b * 0x2c1b3c6d;
		h ^= h >>> 15;
		h *= 0x85ebca6b;
		h ^= h >>> 13;
		h *= 0xc2b2ae35;
		h ^= h >>> 16;
		return (h & 0xffffff) / (double) 0x1000000;
	}

	/** One beat of the last part: a short one, a short one, and a high one. */
	private static double beat(double s) {
		double b = part(s / 3.9) * 3.9;
		return b < 0.55 ? 0.5 : b >= 1.1 && b < 1.65 ? 0.62 : b >= 2.2 && b < 3.1 ? 1 : 0;
	}

	/**
	 * What nozzle i does at this time: how much water there is, how high it flies, how far around the fountain it aims,
	 * and how far from the middle it comes down. Less than nothing is on the other side.
	 */
	private static void nozzle(int i, double s, double[] out) {
		double a = TAU * i / JETS;
		double wave = act(0, s), leap = act(1, s), weave = act(2, s), pulse = act(3, s);
		// One hill of water that runs around the ring.
		double h = wave * (2.9 + 1.25 * Math.sin(TAU * s / 3.2 - a));
		double on = wave, to = wave * 1.0, turn = 0;
		// Short pieces that leap over everything, one after the other, two at a time.
		double chase = part(s / 1.8 - i * 2.0 / JETS);
		on += leap * (chase < 0.2 ? 1 : 0);
		h += leap * 5.1;
		to += leap * -3.05;
		// A basket: one leans left and the next one right, and then the other way around.
		on += weave;
		h += weave * (3.3 + 0.35 * Math.sin(TAU * s / 2.2));
		to += weave * 1.45;
		turn += weave * (i % 2 == 0 ? 1 : -1) * 1.75 * Math.sin(TAU * s / 7.3);
		// All of them at once.
		double b = beat(s);
		on += pulse * (b > 0 ? 1 : 0);
		h += pulse * (2.2 + 4 * (b > 0 ? b - 0.5 : 0));
		to += pulse * 0.7;
		out[0] = on;
		out[1] = h;
		out[2] = turn;
		out[3] = to;
	}

	/** How high the water in the middle goes. */
	private static double middle(double s) {
		double b = beat(s);
		return act(0, s) * (1.5 + 0.35 * Math.sin(TAU * s / 3.2)) + act(1, s) * 0.55 + act(2, s) * (2.1 + 0.7 * Math.sin(TAU * s / 7.3 * 2)) + act(3, s) * (b > 0.9 ? 4.6 : 0.7 + b * 1.6);
	}

	// Pieces of water

	private final double[] tell = new double[4];

	/** Where water from nozzle i is this long after it left: x, y, z, how much there is, and how long it flies. */
	private void fly(int i, double age, double[] out) {
		nozzle(i, time - age, tell);
		double a = TAU * i / JETS, x0 = Math.cos(a) * RIM, z0 = Math.sin(a) * RIM, x1 = Math.cos(a + tell[2]) * tell[3], z1 = Math.sin(a + tell[2]) * tell[3];
		// On the other side it falls into the basin, and nearer to the middle into the bowl.
		double down = Math.abs(tell[3]) > 2.2 ? LOW : Math.abs(tell[3]) < 1.7 ? HIGH : 2.6;
		double up = Math.sqrt(2 * G * Math.max(tell[1], down - NOZZLE + 0.3)), whole = (up + Math.sqrt(Math.max(0, up * up - 2 * G * (down - NOZZLE)))) / G;
		out[0] = x0 + (x1 - x0) * age / whole;
		out[1] = NOZZLE + up * age - G * age * age / 2;
		out[2] = z0 + (z1 - z0) * age / whole;
		out[3] = tell[0];
		out[4] = whole;
	}

	private final double[] p = new double[5], q = new double[5];

	private void jet(int i, boolean near) {
		double first = Math.floor(time / CUT), before = 0;
		fly(i, 0, p);
		for (int k = 0; before < p[4]; k++) {
			double age = time - (first - k) * CUT;
			nozzle(i, (first - k + 0.5) * CUT, tell);
			double on = tell[0];
			fly(i, age, q);
			// The last one ends in the water.
			if (age > q[4]) fly(i, age = Math.max(before + 0.001, q[4]), q);
			// It gets wider and thinner on its way.
			if (on > 0.05) ribbon(p, q, 0.11 + 0.1 * before / p[4], 0.11 + 0.1 * age / q[4], time - before, time - age, 255 * on * (0.95 - 0.35 * before / p[4]), i);
			System.arraycopy(q, 0, p, 0, 5);
			before = age;
		}
		if (!near) return;
		// Drops that left it on the way.
		for (int k = 0; k < 5; k++) {
			double turn = time / 1.1 + luck(i, k), age = part(turn) * 1.6;
			int which = (int) Math.floor(turn);
			fly(i, age, p);
			if (p[3] < 0.5 || age > p[4]) continue;
			double off = age * 0.35;
			drop(p[0] + off * (luck(which, i * 31 + k) - 0.5), p[1] - off * 0.3, p[2] + off * (luck(which, i * 31 + k + 7) - 0.5), 0.05 + 0.03 * luck(which, k), 210);
		}
		// Where it comes down: rings on the water, and drops that jump up again.
		for (int k = 0; k < 3; k++) {
			double turn = time / 0.9 + k / 3.0 + luck(i, 3), age = part(turn) * 0.9;
			if (landed(i, age)) ring(q[0], q[1] + 0.012, q[2], 0.1 + age * (Math.hypot(q[0], q[2]) < 1.8 ? 0.45 : 0.75), 170 * (1 - age / 0.9));
		}
		for (int k = 0; k < 6; k++) {
			double life = 0.42, turn = time / life + luck(i, 40 + k), age = part(turn) * life;
			if (!landed(i, age)) continue;
			int which = (int) Math.floor(turn) * 8 + k;
			double a = TAU * luck(which, i), out = 0.3 + 0.7 * luck(which, i + 50), up = 1.3 + 1.1 * luck(which, i + 90);
			drop(q[0] + Math.cos(a) * out * age, q[1] + up * age - G * age * age / 2, q[2] + Math.sin(a) * out * age, 0.06, 230);
		}
	}

	/** Whether water of nozzle i came down this long ago. If so, the place is in {@link #q}. */
	private boolean landed(int i, double ago) {
		double flight = 1.3;
		for (int n = 0; n < 4; n++) {
			fly(i, ago + flight, q);
			flight = q[4];
		}
		fly(i, ago + flight, q);
		if (q[3] < 0.5) return false;
		nozzle(i, time - ago - flight, tell);
		double a = TAU * i / JETS + tell[2];
		q[0] = Math.cos(a) * tell[3];
		q[2] = Math.sin(a) * tell[3];
		q[1] = Math.abs(tell[3]) > 2.2 ? LOW : HIGH;
		return Math.abs(tell[3]) > 2.8 || Math.abs(tell[3]) < 1.7;
	}

	private void rise(int i, double age, double[] out) {
		double s = time - age, high = Math.max(0.3, middle(s)) * (1 - 0.3 * luck(i, 5)), up = Math.sqrt(2 * G * high);
		double a = TAU * i / STRANDS + s * 0.9, side = (i % 2 == 0 ? 0.55 : 0.22) + 0.12 * luck(i, 6);
		out[0] = Math.cos(a) * side * age;
		out[1] = TOP + up * age - G * age * age / 2;
		out[2] = Math.sin(a) * side * age;
		out[4] = (up + Math.sqrt(up * up + 2 * G * (TOP - HIGH))) / G;
	}

	private void strand(int i) {
		double first = Math.floor(time / CUT), before = 0;
		rise(i, 0, p);
		for (int k = 0; before < p[4]; k++) {
			double age = time - (first - k) * CUT;
			rise(i, age, q);
			if (age > q[4]) rise(i, age = Math.max(before + 0.001, q[4]), q);
			ribbon(p, q, 0.1 + 0.1 * before / p[4], 0.1 + 0.1 * age / q[4], time - before, time - age, 225 - 110 * before / p[4], i + 20);
			System.arraycopy(q, 0, p, 0, 5);
			before = age;
		}
		for (int k = 0; k < 4; k++) {
			double turn = time / 1.3 + luck(i + 20, k), age = part(turn) * 1.5;
			int which = (int) Math.floor(turn);
			rise(i, age, p);
			if (age > p[4]) continue;
			double off = age * 0.6;
			drop(p[0] + off * (luck(which, i * 17 + k) - 0.5), p[1], p[2] + off * (luck(which, i * 17 + k + 9) - 0.5), 0.05 + 0.03 * luck(which, k), 200);
		}
	}

	/** The rim of the bowl: straight on four sides, and cut off at the corners. */
	private static final double[][] BOWL = {{2.5, -1.5}, {2.5, 1.5}, {1.5, 2.5}, {-1.5, 2.5}, {-2.5, 1.5}, {-2.5, -1.5}, {-1.5, -2.5}, {1.5, -2.5}};
	private static final int PARTS = 6;
	/** How long the water has been falling at each line of the curtain. Before that it runs over the rim. */
	private static final double[] FALLS = {-0.35, 0, 0.14, 0.26, 0.37, 0.48, 0.58};

	/** Water that runs over the rim of the bowl all around and falls into the basin as one sheet. */
	private void curtain() {
		int n = BOWL.length * PARTS;
		for (int i = 0; i < n; i++) {
			for (int k = 1; k < FALLS.length; k++) {
				float u0 = SHEET[0] + (SHEET[1] - SHEET[0]) * (i % 2) / 2f, u1 = u0 + (SHEET[1] - SHEET[0]) / 2;
				double a = alpha(i, FALLS[k]) * 0.5 + alpha(i + 1, FALLS[k]) * 0.5;
				float v0 = (float) (part((time - FALLS[k - 1]) * 1.15) / 2), v1 = v0 - (float) ((FALLS[k] - FALLS[k - 1]) * 1.15 / 2);
				if (v1 < 0) {
					v0 += 0.5f;
					v1 += 0.5f;
				}
				sheet(i, FALLS[k - 1], p);
				sheet(i + 1, FALLS[k - 1], q);
				double x0 = p[0], y0 = p[1], z0 = p[2], x1 = q[0], y1 = q[1], z1 = q[2];
				sheet(i, FALLS[k], p);
				sheet(i + 1, FALLS[k], q);
				piece(x0, y0, z0, u0, v0, x1, y1, z1, u1, v0, q[0], q[1], q[2], u1, v1, p[0], p[1], p[2], u0, v1, color(a));
			}
			// Foam where it hits the water, always a little different.
			sheet(i, FALLS[FALLS.length - 1], p);
			sheet(i + 1, FALLS[FALLS.length - 1], q);
			double out = 1.1 + 0.05 * Math.sin(time * 5 + i * 2.1), next = 1.1 + 0.05 * Math.sin(time * 5 + (i + 1) * 2.1), in = 0.93;
			int step = (int) Math.floor(time * 7 + luck(i, 2)), pick = (int) (luck(i, step) * 4);
			float u = FOAM[0] + pick * (FOAM[2] - FOAM[0]) / 4, w = (FOAM[2] - FOAM[0]) / 4;
			piece(p[0] * in, LOW + 0.03, p[2] * in, u, FOAM[1], q[0] * in, LOW + 0.03, q[2] * in, u + w, FOAM[1], q[0] * next, LOW + 0.015, q[2] * next, u + w, FOAM[3], p[0] * out, LOW + 0.015, p[2] * out, u, FOAM[3], color(215));
		}
	}

	private double alpha(int i, double fall) {
		double a = TAU * i / (BOWL.length * PARTS);
		return 205 + 30 * Math.sin(a * 5 - (time - fall) * 2.3) - 70 * Math.max(0, fall);
	}

	private void sheet(int i, double fall, double[] out) {
		int n = BOWL.length * PARTS, at = Math.floorMod(i, n), side = at / PARTS;
		double f = at % PARTS / (double) PARTS;
		double[] a = BOWL[side], b = BOWL[(side + 1) % BOWL.length];
		double x = a[0] + (b[0] - a[0]) * f, z = a[1] + (b[1] - a[1]) * f, turn = Math.atan2(z, x);
		// What left the rim a moment ago was a little more or a little less.
		double push = 0.72 + 0.16 * Math.sin(turn * 3 - (time - fall) * 2.1) + 0.08 * Math.sin(turn * 7 + (time - fall) * 3.7);
		double far = Math.hypot(x, z), by = fall < 0 ? (far + fall * 2) / far : 1 + (0.02 + push * fall) / far;
		out[0] = x * by;
		out[1] = fall < 0 ? 2.57 - fall * 0.9 : Math.max(LOW, 2.57 - G * fall * fall / 2);
		out[2] = z * by;
	}

	/** Rings that go out from the curtain, and drops at its foot. */
	private void pool() {
		for (int k = 0; k < 14; k++) {
			double life = 1.5, turn = time / life + k / 14.0 * 3, age = part(turn) * life;
			int which = (int) Math.floor(turn);
			double a = TAU * luck(which, k + 200), far = 3.0 + 0.25 * luck(which, k + 230);
			ring(Math.cos(a) * far, LOW + 0.01, Math.sin(a) * far, 0.08 + age * 0.3, 150 * (1 - age / life));
		}
		for (int k = 0; k < 34; k++) {
			double life = 0.5, turn = time / life + luck(k, 300), age = part(turn) * life;
			int which = (int) Math.floor(turn);
			double a = TAU * luck(which, k + 310), far = 2.95 + age * 0.9 * luck(which, k + 350), up = 1.2 + 1.3 * luck(which, k + 390);
			drop(Math.cos(a) * far, LOW + up * age - G * age * age / 2, Math.sin(a) * far, 0.05, 220);
		}
	}

	// Shapes

	private static int color(double alpha) {
		return (int) Math.clamp(alpha, 0, 255) << 24 | 0xffffff;
	}

	/** A piece of a jet, turned so that its wide side always faces whoever looks. */
	private void ribbon(double[] a, double[] b, double wide, double wider, double left, double later, double alpha, int i) {
		double tx = b[0] - a[0], ty = b[1] - a[1], tz = b[2] - a[2], vx = ex - a[0], vy = ey - a[1], vz = ez - a[2];
		double sx = ty * vz - tz * vy, sy = tz * vx - tx * vz, sz = tx * vy - ty * vx, l = Math.sqrt(sx * sx + sy * sy + sz * sz);
		if (l < 1e-6) return;
		sx /= l;
		sy /= l;
		sz /= l;
		// The picture goes with the water: the same water always has the same part of it.
		double rate = 2.6, v0 = part(left * rate + i * 0.37) / 2, v1 = v0 - (left - later) * rate / 2;
		if (v1 < 0) {
			v0 += 0.5;
			v1 += 0.5;
		}
		piece(a[0] - sx * wide, a[1] - sy * wide, a[2] - sz * wide, JET[0], (float) v0, a[0] + sx * wide, a[1] + sy * wide, a[2] + sz * wide, JET[1], (float) v0,
			b[0] + sx * wider, b[1] + sy * wider, b[2] + sz * wider, JET[1], (float) v1, b[0] - sx * wider, b[1] - sy * wider, b[2] - sz * wider, JET[0], (float) v1, color(alpha));
	}

	/** Flat on the water. */
	private void ring(double x, double y, double z, double wide, double alpha) {
		if (alpha < 8) return;
		piece(x - wide, y, z - wide, RING[0], RING[1], x + wide, y, z - wide, RING[2], RING[1], x + wide, y, z + wide, RING[2], RING[3], x - wide, y, z + wide, RING[0], RING[3], color(alpha));
	}

	/** A small square that faces whoever looks. */
	private void drop(double x, double y, double z, double wide, double alpha) {
		double vx = ex - x, vz = ez - z, flat = Math.hypot(vx, vz);
		if (flat < 1e-6) return;
		double sx = -vz / flat * wide, sz = vx / flat * wide;
		piece(x - sx, y + wide, z - sz, DROP[0], DROP[1], x + sx, y + wide, z + sz, DROP[2], DROP[1], x + sx, y - wide, z + sz, DROP[2], DROP[3], x - sx, y - wide, z - sz, DROP[0], DROP[3], color(alpha));
	}

	private void piece(double x0, double y0, double z0, float u0, float v0, double x1, double y1, double z1, float u1, float v1,
			double x2, double y2, double z2, float u2, float v2, double x3, double y3, double z3, float u3, float v3, int color) {
		if (color >>> 24 < 6) return;
		if (count == colors.length) {
			corners = Arrays.copyOf(corners, corners.length * 2);
			colors = Arrays.copyOf(colors, count * 2);
			order = Arrays.copyOf(order, count * 2);
		}
		// The game only draws the front of a piece, so its front is always on the side that's looked at.
		double ax = x1 - x0, ay = y1 - y0, az = z1 - z0, bx = x2 - x0, by = y2 - y0, bz = z2 - z0;
		boolean front = (ay * bz - az * by) * (ex - x0) + (az * bx - ax * bz) * (ey - y0) + (ax * by - ay * bx) * (ez - z0) > 0;
		int at = count * 20;
		corner(at, x0, y0, z0, u0, v0);
		corner(at + (front ? 5 : 15), x1, y1, z1, u1, v1);
		corner(at + 10, x2, y2, z2, u2, v2);
		corner(at + (front ? 15 : 5), x3, y3, z3, u3, v3);
		colors[count++] = color;
	}

	private void corner(int at, double x, double y, double z, float u, float v) {
		corners[at] = (float) x;
		corners[at + 1] = (float) y;
		corners[at + 2] = (float) z;
		corners[at + 3] = u;
		corners[at + 4] = v;
	}
}
