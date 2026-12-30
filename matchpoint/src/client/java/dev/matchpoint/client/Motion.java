package dev.matchpoint.client;

/** Time and ease for everything that moves on the mod's screens. Nothing depends on how many pictures a second there are. */
final class Motion {
	/** Everything is where it's going right away. For whoever doesn't like things that move. */
	static boolean calm;
	/** Added to the time, so a test can look at any moment. With still, time only passes when this changes. */
	static double shift;
	static boolean still;

	private Motion() {
	}

	/** Seconds, from any starting point. */
	static double now() {
		return still ? shift : System.nanoTime() / 1e9 + shift;
	}

	/** How far something is that began then and takes this long, from 0 to 1. */
	static float since(double began, double takes) {
		return calm ? 1 : (float) Math.clamp((now() - began) / takes, 0, 1);
	}

	/** Fast at first, then it settles. */
	static float out(float t) {
		float u = 1 - Math.clamp(t, 0, 1);
		return 1 - u * u * u;
	}

	/** The same, but a little too far first. */
	static float back(float t) {
		float u = Math.clamp(t, 0, 1) - 1;
		return 1 + 2.4f * u * u * u + 1.4f * u * u;
	}

	static float smooth(float t) {
		t = Math.clamp(t, 0, 1);
		return t * t * (3 - 2 * t);
	}

	static float mix(float a, float b, float t) {
		return a + (b - a) * t;
	}

	/** Goes up and down between 0 and 1, once in so many seconds. */
	static float wave(double seconds) {
		return calm ? 0.5f : (float) (Math.sin(now() / seconds * Math.PI * 2) + 1) / 2;
	}

	private static final java.util.Map<String, Glide> KEPT = new java.util.HashMap<>();

	/** One that goes on where it was when a page is made anew, so nothing jumps after a click that changes the page. */
	static Glide kept(String what, double seconds) {
		Glide glide = KEPT.get(what);
		if (glide != null && now() - glide.last < 0.4) return glide;
		if (KEPT.size() > 400) KEPT.values().removeIf(g -> now() - g.last > 2);
		KEPT.put(what, glide = new Glide(seconds));
		return glide;
	}

	/** A number that glides after where it should be. */
	static final class Glide {
		private float at;
		private double last;
		private final float speed;

		/** @param seconds about how long it takes to get most of the way */
		Glide(double seconds) {
			speed = (float) (2.6 / seconds);
			at = Float.NaN;
		}

		Glide(double seconds, float from) {
			this(seconds);
			at = from;
		}

		/** Where it is now, on its way there. The first time it's there at once. */
		float to(float wanted) {
			double now = now();
			float passed = (float) Math.clamp(now - last, 0, 0.1);
			last = now;
			if (calm || Float.isNaN(at)) return at = wanted;
			at += (wanted - at) * (1 - (float) Math.exp(-passed * speed));
			if (Math.abs(wanted - at) < 0.002f) at = wanted;
			return at;
		}

		float at() {
			return Float.isNaN(at) ? 0 : at;
		}

		void jump(float to) {
			at = to;
		}
	}
}
