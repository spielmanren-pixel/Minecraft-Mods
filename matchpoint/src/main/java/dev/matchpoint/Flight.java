package dev.matchpoint;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/**
 * The way a camera takes from high over a map into someone's eyes, as one line without a corner in it. It's as long in
 * time as the countdown is: {@link #way} says how much of it is behind you after any part of that time. The server and
 * the mod both use this, so the picture is the same for everyone.
 */
public final class Flight {
	/** How many places the line is made of. They're all equally far apart. */
	private static final int PLACES = 48;
	/** Blocks in a second that are still nice to look at. */
	private static final double PACE = 19;
	/** From here on it turns into the player's own view, as a part of the time. */
	private static final double OWN = 0.62;

	/** Where it is, and which way it looks: x, y, z, yaw and pitch, the first three from the middle of the map. */
	public double[][] at = {};
	/** How many blocks long it is. */
	public double length;

	// Time

	private static final double[] WAY = new double[513];

	static {
		// Off gently, then quick, and slower and slower until it stands still.
		for (int i = 1; i < WAY.length; i++) {
			double t = (i - 0.5) / (WAY.length - 1), up = Math.min(1, t / 0.2);
			WAY[i] = WAY[i - 1] + up * up * (3 - 2 * up) * Math.pow(1 - t, 1.25);
		}
		double all = WAY[WAY.length - 1];
		for (int i = 0; i < WAY.length; i++) WAY[i] /= all;
	}

	/** How much of the way is done after this part of the time, both from 0 to 1. */
	public static double way(double time) {
		double at = Math.clamp(time, 0, 1) * (WAY.length - 1);
		int i = Math.min(WAY.length - 2, (int) at);
		return WAY[i] + (WAY[i + 1] - WAY[i]) * (at - i);
	}

	/** How fast it is then, from 0 to 1. */
	public static double speed(double time) {
		return Math.clamp((way(time + 0.01) - way(time - 0.01)) / 0.02 / 1.95, 0, 1);
	}

	/** How much of what's seen is what the player sees with their own eyes. */
	public static double own(double time) {
		double t = Math.clamp((time - OWN) / (1 - OWN), 0, 1);
		return t * t * t * (t * (t * 6 - 15) + 10);
	}

	/** Where it is after this part of the way, and which way it looks. */
	public double[] on(double way) {
		double s = Math.clamp(way, 0, 1) * (at.length - 1);
		int i = Math.min(at.length - 2, (int) s);
		double t = s - i;
		double[] a = at[Math.max(0, i - 1)], b = at[i], c = at[i + 1], d = at[Math.min(at.length - 1, i + 2)], is = new double[5];
		for (int k = 0; k < 5; k++) is[k] = 0.5 * (2 * b[k] + (c[k] - a[k]) * t + (2 * a[k] - 5 * b[k] + 4 * c[k] - d[k]) * t * t + (3 * b[k] - a[k] - 3 * c[k] + d[k]) * t * t * t);
		return is;
	}

	// Making one

	/**
	 * @param blocked whether there's anything within half a block of a place
	 * @param eye where it ends, and which way that looks
	 * @param seconds how long it takes
	 * @param side 1 or -1, whichever way around it would rather go
	 */
	static Flight to(Predicate<double[]> blocked, double radius, double[] eye, float yaw, float pitch, double seconds, int side) {
		Flight best = null;
		double least = Double.MAX_VALUE;
		for (double[] in : approaches(blocked, eye, yaw)) for (double more = 0; more < 9; more += 4) for (int way : new int[] {side, -side}) {
			Flight one = new Flight();
			one.line(blocked, radius, eye, yaw, pitch, seconds, way, in, more);
			double hits = one.hits(blocked);
			if (hits < least - 0.5) {
				least = hits;
				best = one;
			}
			if (hits < 0.5) return one;
		}
		return best;
	}

	/** Where it could come from in the end: from behind and above, as low and as straight as there's room for. The best first. */
	private static List<double[]> approaches(Predicate<double[]> blocked, double[] eye, float yaw) {
		double back = Math.toRadians(yaw + 90) + Math.PI;
		List<double[]> all = new ArrayList<>();
		for (int up : new int[] {24, 34, 46, 60, 76}) for (int turn : new int[] {0, 22, -22, 45, -45, 75, -75, 110, -110, 150, -150}) {
			double a = back + Math.toRadians(turn), e = Math.toRadians(up), free = 0;
			for (double t = 0.8; t <= 12; t += 0.4) {
				if (blocked.test(new double[] {eye[0] + Math.cos(a) * Math.cos(e) * t, eye[1] + Math.sin(e) * t, eye[2] + Math.sin(a) * Math.cos(e) * t})) break;
				free = t;
			}
			if (free < 1.5) continue;
			double good = free - Math.abs(turn) * 0.035 - Math.max(0, up - 24) * 0.05;
			all.add(new double[] {eye[0] + Math.cos(a) * Math.cos(e) * free, eye[1] + Math.sin(e) * free, eye[2] + Math.sin(a) * Math.cos(e) * free, good});
		}
		if (all.isEmpty()) all.add(new double[] {eye[0], eye[1] + 3, eye[2], 0});
		all.sort(Comparator.comparingDouble(w -> -w[3]));
		return all.subList(0, Math.min(8, all.size()));
	}

	private void line(Predicate<double[]> blocked, double radius, double[] eye, float yaw, float pitch, double seconds, int side, double[] in, double more) {
		// A short countdown only has time for a short way.
		double wanted = Math.clamp(PACE * seconds, 34, radius * 4.2 + 20), far = radius * 0.9 + 3, high = radius * 0.42 + 9 + more;
		double inAngle = Math.atan2(in[2], in[0]), inFar = Math.hypot(in[0], in[2]);
		double across = Math.hypot(Math.max(0, far - inFar) + 6, high), around = Math.sqrt(Math.max(0, wanted * wanted - across * across));
		double sweep = Math.clamp(around / (radius * 0.72), 0.35, Math.min(4.4, 0.35 + 0.42 * seconds));
		List<double[]> points = new ArrayList<>();
		int count = 10;
		for (int i = 0; i < count; i++) {
			double t = i / (double) count, soft = t * t * (3 - 2 * t);
			double a = inAngle - side * sweep * (1 - t), r = far + (Math.max(inFar, 4) - far) * soft - Math.sin(Math.PI * t) * radius * 0.2;
			double x = Math.cos(a) * r, z = Math.sin(a) * r, y = high + (Math.max(in[1] + 1, 5) - high) * soft;
			while (y < Sketch.CEILING + 8 && tight(blocked, x, y, z)) y++;
			points.add(new double[] {x, y, z});
		}
		// Without sudden hops over whatever stands there.
		for (int pass = 0; pass < 2; pass++) for (int i = 1; i < count - 1; i++) points.get(i)[1] = Math.max(points.get(i)[1], (points.get(i - 1)[1] + points.get(i + 1)[1]) / 2);
		// The last of them has to come down into the gap it goes through, and not through the roof next to it.
		points.add(new double[] {in[0], in[1], in[2]});
		points.add(new double[] {eye[0] + (in[0] - eye[0]) * 0.45, eye[1] + (in[1] - eye[1]) * 0.42, eye[2] + (in[2] - eye[2]) * 0.45});
		points.add(new double[] {eye[0] + (in[0] - eye[0]) * 0.14, eye[1] + (in[1] - eye[1]) * 0.1, eye[2] + (in[2] - eye[2]) * 0.14});
		points.add(eye.clone());
		List<double[]> fine = smooth(points);
		for (int pass = 0; pass < 14; pass++) {
			boolean[] up = new boolean[count];
			boolean any = false;
			for (double[] p : fine) {
				if (!blocked.test(p)) continue;
				int near = -1;
				for (int i = 1; i < count; i++) if (near < 0 || away(points.get(i), p) < away(points.get(near), p)) near = i;
				if (away(points.get(near), p) < away(in, p)) any = up[near] = true;
			}
			if (!any) break;
			for (int i = 1; i < count; i++) if (up[i] || i > 1 && up[i - 1] || i < count - 1 && up[i + 1]) points.get(i)[1] += up[i] ? 2 : 1;
			fine = smooth(points);
		}
		double[] gone = new double[fine.size()];
		for (int i = 1; i < gone.length; i++) gone[i] = gone[i - 1] + away(fine.get(i - 1), fine.get(i));
		length = gone[gone.length - 1];
		at = new double[PLACES][];
		int k = 0;
		for (int i = 0; i < PLACES; i++) {
			double to = length * i / (PLACES - 1);
			while (k < gone.length - 2 && gone[k + 1] < to) k++;
			double t = gone[k + 1] - gone[k] < 1e-6 ? 0 : Math.clamp((to - gone[k]) / (gone[k + 1] - gone[k]), 0, 1);
			double[] a = fine.get(k), b = fine.get(k + 1);
			at[i] = new double[] {a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t, 0, 0};
		}
		look(yaw, pitch);
	}

	/** At the middle of the map first, and then more and more the way the player looks. */
	private void look(float yaw, float pitch) {
		for (int i = 0; i < PLACES; i++) {
			double x = -at[i][0], y = 4 - at[i][1], z = -at[i][2];
			at[i][3] = Math.toDegrees(Math.atan2(z, x)) - 90;
			at[i][4] = -Math.toDegrees(Math.atan2(y, Math.max(3, Math.hypot(x, z))));
			if (i > 0) at[i][3] = at[i - 1][3] + Math.IEEEremainder(at[i][3] - at[i - 1][3], 360);
		}
		double end = at[PLACES - 1][3] + Math.IEEEremainder(yaw - at[PLACES - 1][3], 360);
		for (int i = 0; i < PLACES; i++) {
			double left = 1 - i / (PLACES - 1.0), t = Math.clamp(1 - left / 0.46, 0, 1), s = t * t * t * (t * (t * 6 - 15) + 10);
			at[i][3] += (end - at[i][3]) * s;
			at[i][4] += (pitch - at[i][4]) * s;
		}
		// Nothing turns all at once.
		for (int pass = 0; pass < 6; pass++) for (int i = 1; i < PLACES - 1; i++) for (int k = 3; k < 5; k++) at[i][k] = (at[i - 1][k] + 2 * at[i][k] + at[i + 1][k]) / 4;
	}

	/** Through all of these, as round as it gets. */
	private static List<double[]> smooth(List<double[]> through) {
		List<double[]> all = new ArrayList<>(through);
		// Corners get cut twice, and then it goes through them in a curve. Both ends stay where they are.
		for (int pass = 0; pass < 4; pass++) {
			List<double[]> next = new ArrayList<>();
			next.add(all.getFirst());
			for (int i = 0; i < all.size() - 1; i++) {
				double[] a = all.get(i), b = all.get(i + 1);
				if (i > 0) next.add(mix(a, b, 0.25));
				if (i < all.size() - 2) next.add(mix(a, b, 0.75));
			}
			next.add(all.getLast());
			all = next;
		}
		return all;
	}

	private static double[] mix(double[] a, double[] b, double t) {
		return new double[] {a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
	}

	private static double away(double[] a, double[] b) {
		return Math.sqrt((a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1]) + (a[2] - b[2]) * (a[2] - b[2]));
	}

	private static boolean tight(Predicate<double[]> blocked, double x, double y, double z) {
		for (int dx = -2; dx <= 2; dx++) for (int dy = -2; dy <= 1; dy++) for (int dz = -2; dz <= 2; dz++) if (blocked.test(new double[] {x + dx, y + dy, z + dz})) return true;
		return false;
	}

	/** How much of it goes through something, in blocks. */
	double hits(Predicate<double[]> blocked) {
		double hits = 0, step = 0.4;
		for (double way = 0; way < length - 1.2; way += step) if (blocked.test(on(way / length))) hits += step;
		return hits;
	}
}
