package bellbreaker.client.game;

import java.util.ArrayList;
import java.util.List;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import bellbreaker.client.render.Scene;
import bellbreaker.client.world.Baked;
import bellbreaker.world.Canyon;
import bellbreaker.world.Noise;

/** Loose stone. Ids below the baked count are scattered rocks, then come slots for ones that fall from the rim, then for the ones spat at people. */
public final class Rocks {
	public static final int DROPPED = 64, SPAT = 64;
	/** Owner of stones thrown by creatures. */
	public static final int HOSTILE = -2;
	public static final int REST = 0, HELD = 1, FLYING = 2, GONE = 3;

	public static final class Rock {
		public final int id;
		public final Vector3f pos = new Vector3f(), vel = new Vector3f(), spin = new Vector3f();
		final Quaternionf rot = new Quaternionf();
		public float scale;
		int variant;
		public int state;
		/** Who holds it or threw it last. */
		public int owner = -1;
		/** Thrown with full weight, and the last creature it went through. */
		public boolean hard;
		int through = -1;
		/** Caught out of the air. */
		public boolean passed;
		float ao = 1, sun = 1, glow, age, still;

		Rock(int id) {
			this.id = id;
		}
	}

	/** What the rocks need to tell the rest of the game. */
	public interface Events {
		void impact(Rock r, float speed);

		void rest(Rock r);

		/** A stone in flight, asked every half metre or so. True if it has hit somebody and should stop. */
		boolean strike(Rock r);

		void bell(Rock r, int index);

		/** One spat by a creature has come down. */
		void landed(Rock r);

		/** A stone that broke instead of coming to rest. */
		void shatter(Rock r);
	}

	/** Middle of a bell above the foot of its frame. */
	public static final float BELL_HEIGHT = 5.6f;

	public final List<Rock> all = new ArrayList<>();
	private final Baked world;
	private final int scattered;
	/** The one the crosshair has found. */
	Rock aimed;

	public Rocks(Baked world) {
		this.world = world;
		scattered = world.rocks.size();
		for (int i = 0; i < scattered + DROPPED + SPAT; i++) all.add(new Rock(i));
		reset();
	}

	public void reset() {
		for (Rock r : all) {
			r.vel.zero();
			r.glow = 0;
			r.owner = -1;
			if (r.id >= scattered) {
				r.state = GONE;
				continue;
			}
			Baked.Rock b = world.rocks.get(r.id);
			r.pos.set(b.x(), b.y(), b.z());
			r.rot.rotationYXZ(b.yaw(), b.yaw() * 0.7f, b.yaw() * 1.3f);
			r.scale = b.scale();
			r.variant = b.variant();
			r.ao = b.ao();
			r.sun = b.sun();
			r.state = REST;
		}
	}

	/** The stone a player means: the one nearest the crosshair, or failing that any loose one lying close in front of them. */
	public Rock find(Vector3f eye, Vector3f dir, Vector3f body, float range, int player) {
		Rock best = null, close = null;
		float score = 0.955f, near = 8;
		for (Rock r : all) {
			if (r.state == GONE || r.state == HELD) continue;
			if (r.state == FLYING && r.owner == player && r.age < 1.5f) continue; // let a throw land first
			Vector3f d = new Vector3f(r.pos).sub(eye);
			float len = d.length();
			if (len > range) continue;
			float c = d.dot(dir) / len, s = c + r.scale / len * 0.35f - len * 0.0006f, reach = r.pos.distance(body);
			if (s > score) {
				score = s;
				best = r;
			}
			if (r.state == REST && c > 0.35f && reach < near) {
				near = reach;
				close = r;
			}
		}
		return best != null ? best : close;
	}

	/** Shaken loose from the rim: falls onto the given spot from some way up, or simply lies there if it fell long ago. */
	public void drop(int slot, Vector3f at, float height) {
		if (slot < 0 || slot >= DROPPED) return;
		Rock r = all.get(scattered + slot);
		if (r.state == HELD || height == 0 && r.state != GONE) return;
		r.scale = 0.6f + 0.35f * Noise.rand(slot, (int) (at.x * 10), (int) (at.z * 10));
		r.variant = slot % world.boulders.length;
		r.rot.identity().rotateXYZ(slot, slot * 2, slot * 3);
		r.sun = r.ao = 1;
		r.owner = -1;
		if (height > 0) launch(r, new Vector3f(at).add(0, height, 0), new Vector3f(0, -9, 0));
		else {
			r.pos.set(at).add(0, r.scale * 0.42f, 0);
			r.vel.zero();
			r.state = REST;
			light(r);
		}
	}

	public void spit(int slot, Vector3f from, Vector3f vel) {
		if (slot < 0 || slot >= SPAT) return;
		Rock r = all.get(scattered + DROPPED + slot);
		if (r.state == HELD) return; // somebody caught the last one and still has it
		r.scale = slot < 32 ? 0.55f : 1.25f;
		r.variant = slot % world.boulders.length;
		r.rot.identity().rotateXYZ(slot, slot * 2, slot * 3);
		r.sun = r.ao = 1;
		r.owner = HOSTILE;
		launch(r, from, vel);
	}

	/** True for stones caught out of the air, from a friend or from a creature. They hit much harder than plain ones. */
	public boolean spat(Rock r) {
		return r.passed;
	}

	public void grab(Rock r, int owner) {
		r.passed = r.state == FLYING && r.owner != -1 && r.owner != owner;
		r.state = HELD;
		r.owner = owner;
		r.age = 0;
		r.spin.set(0.5f, 0.8f, 0.3f);
	}

	public void launch(Rock r, Vector3f from, Vector3f vel) {
		r.pos.set(from);
		r.vel.set(vel);
		r.state = FLYING;
		r.through = -1;
		r.hard = vel.length() > bellbreaker.Story.HARD;
		r.age = r.still = 0;
		r.spin.set(vel.z * 0.12f, 1.4f, -vel.x * 0.12f);
	}

	public void settle(int id, Vector3f at) {
		if (id < 0 || id >= all.size()) return;
		Rock r = all.get(id);
		if (r.state == HELD) return;
		if (r.state == GONE) r.scale = 0.9f;
		r.pos.set(at);
		r.vel.zero();
		r.state = REST;
		light(r);
	}

	private void light(Rock r) {
		r.sun = world.canyon.sunlight(r.pos.x, r.pos.y + r.scale, r.pos.z, 1);
		r.ao = world.occlusion(r.pos.x, r.pos.y + r.scale, r.pos.z, new Vector3f(0, 1, 0));
	}

	/** own: how much time passes for what people hold and throw, which the slow does not touch. pullers: position, strength and owner of each open black hole. */
	public void step(float slowed, float own, java.util.function.IntFunction<Figure> who, List<float[]> pullers, Events events) {
		Canyon c = world.canyon;
		Vector3f n = new Vector3f();
		for (Rock r : all) {
			if (r.state == GONE) continue;
			float dt = r.owner >= 0 ? own : slowed;
			r.age += dt;
			r.glow = Noise.lerp(r.glow, r.state == HELD ? r.passed ? 2.2f : 1 : r.hard && r.state == FLYING ? 1.8f : r == aimed ? 0.75f : 0, Math.min(1, dt * (r.state == HELD || r == aimed ? 9 : 1.4f)));
			for (float[] h : pullers) {
				n.set(h[0], h[1], h[2]).sub(r.pos);
				float d = n.length();
				if (d > 26 || r.state == HELD || r.owner == HOSTILE && d > 14) continue;
				if (r.state == REST) {
					r.state = FLYING;
					r.spin.set(1, 2, 0.5f);
				}
				r.owner = (int) h[4];
				r.age = 0.2f;
				r.still = 0;
				n.div(Math.max(d, 0.5f));
				float a = h[3] * 260 / (d + 3);
				r.vel.fma(a * dt, n).add(new Vector3f(n).cross(0, 1, 0).mul(a * 0.45f * dt));
				r.vel.y += 12 * dt;
				r.vel.mul((float) Math.exp(-dt * 1.1f));
			}
			switch (r.state) {
				case HELD -> {
					Figure f = who.apply(r.owner);
					if (f == null) {
						launch(r, r.pos, new Vector3f());
						break;
					}
					float cp = (float) Math.cos(f.aimPitch), sx = (float) Math.sin(f.aimHeading), cz = (float) Math.cos(f.aimHeading);
					n.set(f.pos.x + sx * cp * 3.4f - cz * 1.5f, f.pos.y + 1.9f + (float) Math.sin(f.aimPitch) * 2.6f + 0.12f * (float) Math.sin(r.age * 2.3f), f.pos.z + cz * cp * 3.4f + sx * 1.5f);
					n.sub(r.pos);
					r.vel.lerp(n.mul(9), Math.min(1, dt * 7));
					r.pos.fma(dt, r.vel);
					turn(r, dt * (0.6f + 2.5f * (float) Math.exp(-r.age * 2)));
				}
				case FLYING -> fly(r, dt, c, n, events);
				default -> {}
			}
		}
	}

	private void turn(Rock r, float a) {
		float l = r.spin.length();
		if (l > 1e-4f) r.rot.premul(new Quaternionf().rotationAxis(l * a, r.spin.x / l, r.spin.y / l, r.spin.z / l));
	}

	private void fly(Rock r, float dt, Canyon c, Vector3f n, Events events) {
		int steps = Math.clamp((int) Math.ceil(r.vel.length() * dt / 0.45f), 1, 12);
		float h = dt / steps, radius = r.scale * 0.72f;
		for (int i = 0; i < steps; i++) {
			r.vel.y -= 15 * h;
			r.pos.fma(h, r.vel);
			for (int b = 0; b < world.bells.length; b++) {
				n.set(world.bells[b]).add(0, BELL_HEIGHT, 0).sub(r.pos).negate();
				float d = n.length();
				if (d > 1.35f + radius) continue;
				float speed = r.vel.length();
				if (speed > 7) events.bell(r, b);
				n.div(Math.max(d, 0.01f));
				r.pos.set(world.bells[b]).add(0, BELL_HEIGHT, 0).fma(1.37f + radius, n);
				float vn = r.vel.dot(n);
				if (vn < 0) r.vel.fma(-1.4f * vn, n);
			}
			if (r.owner != -1 && events.strike(r)) {
				if (r.id >= scattered + DROPPED || r.passed) {
					events.shatter(r);
					r.state = GONE;
					return;
				}
				r.vel.mul(-0.25f).add(0, 3, 0);
				r.owner = -1;
			}
			float d = c.density(r.pos.x, r.pos.y - radius * 0.6f, r.pos.z);
			if (d > 0) {
				if (r.owner == HOSTILE) { // it missed: whoever wants it can have it
					events.landed(r);
					r.owner = -1;
					r.vel.mul(0.45f);
				}
				c.normal(r.pos.x, r.pos.y - radius * 0.6f, r.pos.z, n);
				r.pos.fma(Math.min(d + 0.02f, 0.5f), n);
				float vn = r.vel.dot(n);
				if (vn < 0) {
					if (vn < -4.5f) events.impact(r, -vn);
					r.vel.fma(-vn * 1.32f, n).mul(0.72f);
					r.spin.set(r.vel.z, 0.3f, -r.vel.x).mul(1 / Math.max(0.3f, radius));
				}
			}
		}
		turn(r, dt);
		if (r.pos.y < Canyon.WATER - 0.5f) r.vel.mul((float) Math.exp(-dt * 3));
		if (r.age > 0.1f && (int) (r.age * 5) != (int) ((r.age - dt) * 5)) light(r);
		r.still = r.vel.length() < 0.9f ? r.still + dt : 0;
		if (r.still > 0.35f || r.age > 14) {
			r.state = REST;
			r.passed = false;
			r.vel.zero();
			events.rest(r);
		}
		if (r.pos.y < 40) r.state = GONE;
	}

	private final Matrix4f m = new Matrix4f();

	public void draw(Scene s, Vector3f cam) {
		for (Rock r : all) {
			if (r.state == GONE) continue;
			m.translationRotateScale(r.pos, r.rot, r.scale * (r.state == HELD ? Math.min(1, 0.4f + r.age * 3) : 1));
			s.batch("rock/" + r.variant).add(m, r.ao, r.sun, r.glow, r.id % 17);
			if (r.state != REST || r.pos.distanceSquared(cam) < 330) s.occluder(r.pos.x, r.pos.y, r.pos.z, r.scale * 0.8f);
		}
	}
}
