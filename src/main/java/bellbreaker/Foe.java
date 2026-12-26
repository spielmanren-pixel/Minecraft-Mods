package bellbreaker;

import org.joml.Vector3f;
import bellbreaker.world.Canyon;

/** One creature on the server. */
public final class Foe {
	public static final int CRAWLER = 0, LOBBER = 1, SHELLBACK = 2, KITE = 3, BURSTER = 4, BULL = 5;
	public static final int EMERGE = 0, MOVE = 1, WINDUP = 2, ATTACK = 3, RECOVER = 4, STUNNED = 5;

	final int id, kind;
	final Vector3f pos = new Vector3f(), vel = new Vector3f();
	float yaw, timer, turnBias, lost;
	int state = EMERGE, health, charges;
	/** Set while something else decides where it goes: a black hole, or the kick of a blow. */
	float flung;
	private final Vector3f n = new Vector3f(), t = new Vector3f();

	Foe(int id, int kind, Vector3f at) {
		this.id = id;
		this.kind = kind;
		pos.set(at);
		health = kind == SHELLBACK ? 4 : kind == BULL ? 16 : 1;
		turnBias = (id * 0.618f) % 1 * 2 - 1;
		timer = kind == LOBBER ? 1.2f : 0.9f;
	}

	/** Height of the middle of the body above what it stands on. */
	static float height(int kind) {
		return switch (kind) {
			case LOBBER -> 1.75f;
			case SHELLBACK -> 0.95f;
			case BULL -> 1.75f;
			case KITE -> 0.5f;
			default -> 0.42f;
		};
	}

	/** Stones from the front do nothing to these. */
	public static boolean armoured(int kind) {
		return kind == SHELLBACK || kind == BULL;
	}

	void go(int state, float time) {
		this.state = state;
		timer = time;
	}

	void stun(float time) {
		if (state != EMERGE) go(STUNNED, Math.max(time, state == STUNNED ? timer : 0));
	}

	void fling(float x, float y, float z, float time) {
		vel.set(x, y, z);
		flung = Math.max(flung, time);
	}

	boolean face(Vector3f at, float rate, float dt) {
		float want = (float) Math.atan2(at.x - pos.x, at.z - pos.z), d = (float) Math.IEEEremainder(want - yaw, Math.PI * 2);
		yaw += Math.clamp(d, -rate * dt, rate * dt);
		return Math.abs(d) < 0.25f;
	}

	/** Falls, slides and comes to rest like anything else. True once it is lying on something. */
	boolean tumble(Canyon c, float dt) {
		vel.y -= 24 * dt;
		pos.fma(dt, vel);
		float d = c.density(pos.x, pos.y - height(kind) * 0.8f, pos.z);
		if (d <= -0.1f) return false;
		c.normal(pos.x, pos.y - height(kind) * 0.8f, pos.z, n);
		pos.fma(Math.min(Math.max(d, 0) + 0.02f, 0.6f), n);
		float into = vel.dot(n);
		if (into < 0) vel.fma(-into * 1.2f, n);
		vel.mul((float) Math.exp(-dt * 5));
		return true;
	}

	/** Crawlers hold on to any surface, walls included. */
	void crawl(Canyon c, Vector3f goal, float speed, float dt) {
		float d = c.density(pos.x, pos.y, pos.z);
		if (d < -1.6f) {
			vel.y -= 24 * dt;
			pos.fma(dt, vel);
			return;
		}
		c.normal(pos.x, pos.y, pos.z, n);
		t.set(goal).sub(pos);
		if (t.lengthSquared() > 0.01f) t.normalize();
		if (n.y < 0.5f && goal.y > pos.y - 1) t.y += 0.9f;
		// A little sideways, so that a pack does not arrive in a line.
		t.add(-(goal.z - pos.z) * 0.025f * turnBias, 0, (goal.x - pos.x) * 0.025f * turnBias);
		t.fma(-t.dot(n), n);
		if (t.lengthSquared() > 1e-4f) t.normalize(speed);
		vel.lerp(t, Math.min(1, dt * 6));
		pos.fma(dt, vel);
		d = c.density(pos.x, pos.y, pos.z);
		c.normal(pos.x, pos.y, pos.z, n);
		pos.fma(Math.clamp(d + 0.3f, -0.5f, 0.6f), n);
		if (vel.x * vel.x + vel.z * vel.z > 0.3f) yaw += (float) Math.IEEEremainder(Math.atan2(vel.x, vel.z) - yaw, Math.PI * 2) * Math.min(1, dt * 10);
	}

	/** Through the air, giving rock a wide berth. */
	void fly(Canyon c, float vx, float vy, float vz, float grip, float dt) {
		vel.lerp(t.set(vx, vy, vz), Math.min(1, dt * grip));
		float d = c.density(pos.x, pos.y, pos.z);
		if (d > -3) vel.fma((d + 3) * 9 * dt, c.normal(pos.x, pos.y, pos.z, n));
		pos.fma(dt, vel);
		if (vel.x * vel.x + vel.z * vel.z > 1) yaw += (float) Math.IEEEremainder(Math.atan2(vel.x, vel.z) - yaw, Math.PI * 2) * Math.min(1, dt * 6);
	}

	/** Heavy things keep to the floor. False if rock is in the way. */
	boolean trudge(Canyon c, float speed, float dt) {
		float dx = (float) Math.sin(yaw), dz = (float) Math.cos(yaw), h = height(kind), nose = kind == BULL ? 2.5f : 1.3f;
		if (speed > 0 && c.density(pos.x + dx * nose, pos.y + 0.5f, pos.z + dz * nose) > 0) return false;
		pos.x += dx * speed * dt;
		pos.z += dz * speed * dt;
		float y = c.ground(pos.x, pos.y + 0.9f, pos.z) + h;
		pos.y = y < pos.y - 0.6f ? pos.y - 14 * dt : pos.y + (y - pos.y) * Math.min(1, dt * 12);
		return true;
	}
}
