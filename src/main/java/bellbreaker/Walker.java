package bellbreaker;

import java.util.List;
import org.joml.Vector3f;
import bellbreaker.world.Canyon;

/** The last fight. It walks on six legs and kills by stepping on things; the swellings on its legs and belly are the only soft parts. */
public final class Walker {
	public static final int ARRIVE = 0, FIGHT = 1, KNEEL = 2, DYING = 3;
	public static final float STAND = 17, LOW = 5.2f, WAVE_SPEED = 13, WAVE_REACH = 30;
	private static final float RAISE = 1.05f, HOVER = 0.38f;

	/** What the walker does to the rest of the fight. */
	interface World {
		void stomp(Vector3f at);

		void drop(Vector3f at);

		void roar(Vector3f at, int phase);

		void lob(Vector3f from, Vector3f at);
	}

	private final Canyon canyon;
	final Vector3f pos = new Vector3f();
	float yaw = -(float) Math.PI / 2, timer, stompIn = 3, dropIn = 6, lobIn = 5, roarIn = 1;
	int state = ARRIVE, phase = 1, core;
	private final int players;
	private final int[] sacs = new int[6];
	private int burst, turn;
	private final Vector3f[] feet = new Vector3f[6], from = new Vector3f[6], to = new Vector3f[6];
	/** Seconds into the current step, or negative while the foot is down. */
	private final float[] step = new float[6], stuck = new float[6];
	private int stomper = -1;
	private float stompTime;
	private final Vector3f mark = new Vector3f();

	Walker(Canyon canyon, int players) {
		this.canyon = canyon;
		this.players = players;
		pos.set(Canyon.ARENA_X + 34, 0, Canyon.centre(Canyon.ARENA_X + 34) + 4);
		pos.y = floor(pos.x, pos.z) + STAND;
		for (int i = 0; i < 6; i++) {
			sacs[i] = 4;
			feet[i] = home(i, new Vector3f());
			from[i] = new Vector3f(feet[i]);
			to[i] = new Vector3f(feet[i]);
			step[i] = -1;
		}
	}

	private float floor(float x, float z) {
		return canyon.ground(x, 92, z);
	}

	private Vector3f home(int i, Vector3f out) {
		float side = i % 2 == 0 ? 13 : -13, along = (1 - i / 2) * 11, s = (float) Math.sin(yaw), c = (float) Math.cos(yaw);
		out.set(pos.x + c * side + s * along, 0, pos.z - s * side + c * along);
		out.y = floor(out.x, out.z);
		return out;
	}

	int mask() {
		int m = 0;
		for (int i = 0; i < 6; i++) if (sacs[i] > 0) m |= 1 << i;
		return m;
	}

	Net.Boss snapshot() {
		float[] f = new float[18];
		for (int i = 0; i < 6; i++) {
			f[i * 3] = feet[i].x;
			f[i * 3 + 1] = feet[i].y;
			f[i * 3 + 2] = feet[i].z;
		}
		return new Net.Boss(state, pos.x, pos.y, pos.z, yaw, phase, mask(), core, legs(), core(), grace, f);
	}

	/** Legs with something left to burst that stand close enough to a pit to be twisted when it closes. */
	java.util.List<Integer> wrench(Vector3f at) {
		java.util.List<Integer> out = new java.util.ArrayList<>();
		if (state == KNEEL && Math.hypot(pos.x - at.x, pos.z - at.z) < 14) out.add(6);
		for (int i = 0; i < 6; i++) if (Math.hypot(feet[i].x - at.x, feet[i].z - at.z) < 14 && sacs[i] > 0) out.add(i);
		return out;
	}

	/** What a slam right next to a leg, or by the belly while it is down, gets at. */
	java.util.List<Integer> stamp(Vector3f at, float reach) {
		if (state == KNEEL) return Math.hypot(pos.x - at.x, pos.z - at.z) < reach + 2 ? java.util.List.of(6) : java.util.List.of();
		int best = -1;
		double near = 5;
		for (int i = 0; i < 6; i++) {
			double d = Math.hypot(feet[i].x - at.x, feet[i].z - at.z);
			if (sacs[i] > 0 && d < near) {
				near = d;
				best = i;
			}
		}
		return best < 0 ? java.util.List.of() : java.util.List.of(best);
	}

	/** power: 1 for a quick throw, 2 for a full one. Returns 1 for a hit, 2 when something burst, 0 if it did nothing. */
	int hit(int part, int power) {
		if (part == 6) {
			if (state != KNEEL || core <= 0) return 0;
			if ((core -= power) > 0) return 1;
			phase++;
			if (phase > 3) go(DYING, 7);
			else rise(true);
			return 2;
		}
		if (part < 0 || part > 5 || state != FIGHT || sacs[part] <= 0) return 0;
		if ((sacs[part] -= power) > 0) return 1;
		if (++burst >= legs()) { // never more than are left after it gets up undone
			go(KNEEL, 14 + 2 * mercy);
			// What was done to it the last time it knelt still counts.
			if (core <= 0) core = core();
			stomper = -1;
		}
		return 2;
	}

	/** Swellings to burst before it goes down on its knees. */
	int legs() {
		return Math.max(2, Math.min(4, 2 + phase) - (int) (mercy / 1.8f));
	}

	/** What its belly can take each time. */
	int core() {
		return Math.max(4, 2 * (1 + players + phase) - 2 * (int) (mercy / 1.8f));
	}

	private void rise(boolean all) {
		go(FIGHT, 0);
		// Getting back up undone costs you part of the work.
		int grow = all ? 6 : 2;
		for (int i = 0; i < 6 && grow > 0; i++) {
			if (sacs[i] > 0) continue;
			sacs[i] = 4;
			grow--;
		}
		burst = 6 - Integer.bitCount(mask());
		stompIn = 2.4f;
		roarIn = 0.8f;
	}

	private void go(int s, float t) {
		state = s;
		timer = t;
	}

	/** Players are positions of everyone still standing. Returns true when it is over. */
	boolean tick(float dt, List<Vector3f> players, World world) {
		timer -= dt;
		Vector3f near = null;
		for (Vector3f p : players) if (near == null || p.distanceSquared(pos) < near.distanceSquared(pos)) near = p;
		if (state == DYING) { // tries to get up one more time, then drops
			float low = floor(pos.x, pos.z), t = 7 - timer;
			if (t < 1.4f) pos.y += (low + 14 - pos.y) * Math.min(1, dt * 2.4f);
			else pos.y = Math.max(low + 3.2f, pos.y - (2 + 24 * (t - 1.4f)) * dt);
		} else pos.y += (floor(pos.x, pos.z) + (state == KNEEL ? LOW : STAND) - pos.y) * Math.min(1, dt * (state == KNEEL ? 3.2f : 1.3f));
		switch (state) {
			case ARRIVE -> {
				walk(new Vector3f(Canyon.ARENA_X + 8, 0, Canyon.centre(Canyon.ARENA_X + 8)), 5.5f, dt);
				if (Math.abs(pos.x - Canyon.ARENA_X - 8) < 2) go(FIGHT, 0);
			}
			case FIGHT -> {
				if (near != null) fight(dt, near, players, world);
			}
			case KNEEL -> {
				if (timer < 0) rise(false);
			}
			default -> {
				return timer < 0;
			}
		}
		legs(dt, world);
		return false;
	}

	private void walk(Vector3f goal, float speed, float dt) {
		float dx = goal.x - pos.x, dz = goal.z - pos.z, d = (float) Math.hypot(dx, dz);
		if (d < 0.5f) return;
		pos.x += dx / d * speed * dt;
		pos.z += dz / d * speed * dt;
	}

	/** Grows when people keep going down: it aims worse, takes longer over everything and has less in it. */
	float mercy;
	int grace;

	private void fight(float dt, Vector3f near, List<Vector3f> players, World world) {
		float dx = near.x - pos.x, dz = near.z - pos.z, d = (float) Math.hypot(dx, dz);
		float want = (float) Math.atan2(dx, dz);
		yaw += Math.clamp((float) Math.IEEEremainder(want - yaw, Math.PI * 2), -0.3f * dt, 0.3f * dt);
		// Keep whoever it is after under the front legs, and stay in the wide part of the canyon.
		if (d > 15 || d < 7) {
			float k = d > 15 ? 1 : -1;
			Vector3f goal = new Vector3f(pos.x + dx * k, 0, pos.z + dz * k);
			goal.x = Math.clamp(goal.x, 346, 392);
			goal.z = Math.clamp(goal.z, Canyon.centre(goal.x) - 17, Canyon.centre(goal.x) + 17);
			walk(goal, 2 + phase * 0.6f, dt);
		}
		// It calls for help: when it first sees them, whenever it gets back up, and every so often in between.
		if (stomper < 0 && (roarIn -= dt) < 0) {
			roarIn = 28 - phase + 4 * mercy;
			stompIn = Math.max(stompIn, 2.2f);
			world.roar(pos, phase);
		} else roarIn = Math.max(roarIn, -1);
		stompIn -= dt;
		if (stompIn < 0 && stomper < 0) {
			Vector3f at = players.get(turn++ % players.size());
			int best = -1;
			float score = 30;
			for (int i = 0; i < 6; i++) {
				if (step[i] >= 0 || stuck[i] > 0) continue;
				float far = (float) Math.hypot(feet[i].x - at.x, feet[i].z - at.z);
				if (far < score) {
					score = far;
					best = i;
				}
			}
			if (best >= 0 && Math.hypot(at.x - pos.x, at.z - pos.z) < 27) {
				stomper = best;
				stompTime = 0;
				from[best].set(feet[best]);
				mark.set(at);
			}
			// From the second round on they come in pairs, then in threes.
			stompIn = turn % phase != 0 ? 0.25f + 0.25f * mercy : 3.9f - 0.35f * phase + 0.7f * mercy;
		}
		if (stomper >= 0 && stompTime < RAISE) {
			Vector3f at = null;
			for (Vector3f p : players) if (at == null || p.distanceSquared(mark) < at.distanceSquared(mark)) at = p;
			if (at != null) {
				Vector3f move = new Vector3f(at).sub(mark);
				float l = move.length(), most = Math.max(3.4f, 8.7f - 1.3f * mercy) * dt;
				if (l > most) move.mul(most / l);
				mark.add(move);
			}
		}
		if (phase >= 2 && (dropIn -= dt) < 0) {
			dropIn = 17 - phase + 3 * mercy;
			for (int i = 0; i < 1 + phase; i++) world.drop(new Vector3f(pos.x + (i - 1) * 2.2f, pos.y - 5, pos.z + (i % 2) * 2));
		}
		if (phase >= 3 && (lobIn -= dt) < 0) {
			lobIn = 7.5f + 2 * mercy;
			world.lob(new Vector3f(pos).add((float) Math.sin(yaw) * 14, -1, (float) Math.cos(yaw) * 14), near);
		}
	}

	private void legs(float dt, World world) {
		int moving = 0;
		for (int i = 0; i < 6; i++) {
			stuck[i] -= dt;
			if (step[i] >= 0) moving++;
		}
		Vector3f h = new Vector3f();
		for (int i = 0; i < 6; i++) {
			if (i == stomper) continue;
			if (step[i] < 0) {
				home(i, h);
				if (stuck[i] > 0 || moving >= 2 || state == KNEEL || Math.hypot(feet[i].x - h.x, feet[i].z - h.z) < 4.5f) continue;
				step[i] = 0;
				from[i].set(feet[i]);
				// Land a little ahead of where the hip is now.
				to[i].set(h).add((h.x - feet[i].x) * 0.45f, 0, (h.z - feet[i].z) * 0.45f);
				to[i].y = floor(to[i].x, to[i].z);
				moving++;
			}
			step[i] += dt / 0.75f;
			float k = Math.min(1, step[i]), e = k * k * (3 - 2 * k);
			feet[i].set(from[i]).lerp(to[i], e);
			feet[i].y += 3.6f * (float) Math.sin(k * Math.PI);
			if (k >= 1) step[i] = -1;
		}
		if (stomper < 0) return;
		Vector3f f = feet[stomper];
		float ground = floor(mark.x, mark.z);
		stompTime += dt;
		if (stompTime < RAISE + HOVER) {
			float k = Math.min(1, stompTime / RAISE), e = k * k * (3 - 2 * k);
			f.set(from[stomper]).lerp(h.set(mark.x, ground + 10, mark.z), e);
			f.y += 2.5f * (float) Math.sin(k * Math.PI);
		} else {
			float k = Math.min(1, (stompTime - RAISE - HOVER) / 0.16f);
			f.set(mark.x, ground + 10 * (1 - k * k), mark.z);
			if (k >= 1) {
				stuck[stomper] = 2.7f;
				step[stomper] = -1;
				stomper = -1;
				world.stomp(new Vector3f(f));
			}
		}
	}
}
