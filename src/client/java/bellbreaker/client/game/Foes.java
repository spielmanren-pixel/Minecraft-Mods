package bellbreaker.client.game;

import static bellbreaker.world.Noise.lerp;
import static bellbreaker.world.Noise.rand;
import static bellbreaker.world.Noise.smooth;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import bellbreaker.Foe;
import bellbreaker.Net;
import bellbreaker.Walker;
import bellbreaker.client.render.Scene;
import bellbreaker.world.Canyon;

/** What the server says is alive, smoothed between messages and given legs. */
public final class Foes {
	/** Seconds between messages. */
	private static final float BEAT = 0.1f;
	/** What each kind does before it comes at you. */
	private static final String[] CRY = {"hiss", "spit", "horn", "screech", "fuse", "horn", "collapse"};
	/** How much bigger the bull is than the ones it leads. */
	private static final float BULK = 1.85f;

	public static final class View {
		public final int id, kind;
		public int state;
		/** On its back. */
		float over;
		boolean flipped;
		float since = 9, phase, yaw, yawFrom, yawTo, age, sun = 1;
		final Vector3f from = new Vector3f(), to = new Vector3f(), up = new Vector3f(0, 1, 0);
		public final Vector3f pos = new Vector3f(), vel = new Vector3f();
		boolean seen;

		View(int id, int kind) {
			this.id = id;
			this.kind = kind;
		}

		/** Roughly how wide it is to a stone. */
		public float girth() {
			return switch (kind) {
				case Foe.LOBBER -> 0.85f;
				case Foe.SHELLBACK -> 1.25f;
				case Foe.BULL -> 2.3f;
				case Foe.KITE -> 0.95f;
				case Foe.BURSTER -> 0.8f;
				case Foe.DELVER -> 1.1f;
				default -> 0.72f;
			};
		}
	}

	private static final class Corpse {
		int kind;
		float age, spin, yaw, ground;
		final Vector3f pos = new Vector3f(), vel = new Vector3f();
	}

	public final Map<Integer, View> all = new HashMap<>();
	public final Map<Integer, Net.Life> lives = new HashMap<>();
	private final List<Corpse> corpses = new ArrayList<>();
	private final Canyon canyon;
	private final Effects fx;
	private final Audio audio;
	private float beat;
	/** How far the fight has come, and how many are still on their way. */
	public int wave, waves, queued;

	/** The walker, kept after its death so that the body stays where it fell. */
	public Net.Boss boss;
	private Net.Boss bossBefore;
	/** Seconds since the walker began to fall, or negative. */
	public float dying = -1;
	private final float[] air = new float[6];
	private float bossBeat, bossTime, sway;
	public boolean bossDead;
	/** Leaves the fallen walker out of the picture while the gate has the screen: its legs stand right in front of it. */
	boolean cleared;
	private final Vector3f[] sacs = new Vector3f[7];
	private final float[] sore = new float[7];
	private final Matrix4f m = new Matrix4f(), up = new Matrix4f(), lo = new Matrix4f(), body = new Matrix4f();

	Foes(Canyon canyon, Effects fx, Audio audio) {
		this.canyon = canyon;
		this.fx = fx;
		this.audio = audio;
		for (int i = 0; i < 7; i++) sacs[i] = new Vector3f();
	}

	void clear() {
		all.clear();
		corpses.clear();
		boss = bossBefore = null;
		bossDead = false;
		dying = -1;
	}

	// --- messages ---

	void update(Net.Creatures c, Vector3f ear) {
		beat = 0;
		wave = c.wave();
		waves = c.waves();
		queued = c.queued();
		all.values().forEach(v -> v.seen = false);
		for (Net.FoeState s : c.foes()) {
			View v = all.get(s.id());
			if (v == null) {
				v = new View(s.id(), s.kind());
				v.to.set(s.x(), s.y(), s.z());
				v.pos.set(v.to);
				v.yaw = v.yawTo = s.yaw();
				all.put(s.id(), v);
				if (s.state() == Foe.EMERGE) {
					fx.dust(v.pos, 15, 3.4f);
					audio.at("rock", v.pos, ear, 0.5f, 1.3f, 24);
				}
			}
			v.seen = true;
			// Start from wherever it was drawn last, so a late message never makes it jump.
			v.from.set(v.pos);
			v.to.set(s.x(), s.y(), s.z());
			if (v.from.distance(v.to) > 6) v.from.set(v.to);
			v.yawFrom = v.yaw;
			v.yawTo = v.yaw + (float) Math.IEEEremainder(s.yaw() - v.yaw, Math.PI * 2);
			v.flipped = s.state() == Foe.FLIPPED;
			int state = v.flipped ? Foe.STUNNED : s.state();
			if (state != v.state) {
				v.since = 0;
				if (s.state() == Foe.WINDUP) audio.at(CRY[v.kind], v.pos, ear, v.kind == Foe.BULL ? 1 : 0.8f, (v.kind == Foe.BULL ? 0.55f : 0.92f) + 0.16f * rand(v.id, 1, 1), v.kind == Foe.KITE || v.kind == Foe.BULL ? 34 : 20);
				v.state = state;
			}
		}
		all.values().removeIf(v -> !v.seen);
		lives.clear();
		for (Net.Life l : c.lives()) lives.put(l.player(), l);
		if (c.boss() != null) {
			if (boss == null || bossDead) {
				bossDead = false;
				bossBefore = c.boss();
				dying = -1;
			} else {
				bossBefore = blended();
				if (c.boss().state() != boss.state() && c.boss().state() != Walker.FIGHT && c.boss().state() != Walker.DYING) audio.once("groan", 0.9f, 1.15f);
				if (c.boss().state() == Walker.DYING && dying < 0) dying = 0;
			}
			boss = c.boss();
			bossBeat = 0;
		} else if (boss != null && boss.state() == Walker.DYING) bossDead = true;
		else if (!bossDead) boss = null;
	}

	void killed(int id, Vector3f at, Vector3f v, Vector3f ear) {
		View f = all.remove(id);
		if (f == null) return;
		Corpse c = new Corpse();
		c.kind = f.kind;
		c.pos.set(f.pos);
		c.yaw = f.yaw;
		c.vel.set(v).mul(0.22f).add(0, 3.5f, 0);
		if (c.vel.length() > 12) c.vel.normalize(12);
		corpses.add(c);
		if (corpses.size() > 12) corpses.removeFirst();
		splash(f.pos, 26);
		fx.dust(f.pos, 8, 1.6f);
		audio.at("crack", f.pos, ear, 0.9f, 0.9f + 0.2f * rand(id, 2, 2), 26);
	}

	/** The dark amber stuff they are full of. */
	void splash(Vector3f at, int count) {
		fx.sparks(at, count, 3.2f, 0.42f, 0.13f, 0.02f);
	}

	void burst(int part, boolean open, Vector3f ear) {
		sore[part] = 1;
		splash(sacs[part], open ? 90 : 30);
		audio.at("crack", sacs[part], ear, 1, open ? 0.6f : 0.8f, 60);
	}

	private Net.Boss blended() {
		float k = Math.min(1.2f, bossBeat / BEAT);
		float[] f = new float[18];
		for (int i = 0; i < 18; i++) f[i] = lerp(bossBefore.feet()[i], boss.feet()[i], k);
		float yaw = bossBefore.yaw() + (float) Math.IEEEremainder(boss.yaw() - bossBefore.yaw(), Math.PI * 2) * k;
		return new Net.Boss(boss.state(), lerp(bossBefore.x(), boss.x(), k), lerp(bossBefore.y(), boss.y(), k), lerp(bossBefore.z(), boss.z(), k), yaw, boss.phase(), boss.sacs(), boss.core(), boss.legs(), boss.whole(), boss.grace(), f);
	}

	// --- what stones and people can touch ---

	/** The creature a stone of this size has run into, or null. */
	View touched(Vector3f p, float radius) {
		for (View v : all.values()) if (v.pos.distance(p) < v.girth() + radius) return v;
		return null;
	}

	/** A soft part of the walker: 0 to 5 for the legs, 6 for the belly, -1 for none. */
	int soft(Vector3f p, float radius) {
		if (boss == null || bossDead) return -1;
		if (boss.state() == Walker.KNEEL && p.distance(sacs[6]) < 4.2f + radius) return 6;
		if (boss.state() == Walker.FIGHT) for (int i = 0; i < 6; i++) if ((boss.sacs() >> i & 1) != 0 && p.distance(sacs[i]) < 1.75f + radius) return i;
		return -1;
	}

	/** Whatever is closest to the crosshair within a few degrees, led by the time a stone takes to arrive. */
	Vector3f target(Vector3f eye, Vector3f aim, float speed) {
		Vector3f best = null, d = new Vector3f();
		float score = 0.994f;
		for (View v : all.values()) {
			if (v.state == Foe.EMERGE && v.age < 0.3f) continue;
			d.set(v.pos).sub(eye);
			float l = d.length(), s = d.dot(aim) / l + 0.012f * v.girth() / Math.max(1, l * 0.12f);
			if (l > 75 || s < score || canyon.raycast(eye.x, eye.y, eye.z, d.x / l, d.y / l, d.z / l, l - 1.5f) < l - 1.6f) continue;
			score = s;
			best = new Vector3f(v.pos).fma(l / speed, v.vel);
		}
		if (boss == null || bossDead) return best;
		for (int i = 0; i < 7; i++) {
			if (i == 6 ? boss.state() != Walker.KNEEL : boss.state() != Walker.FIGHT || (boss.sacs() >> i & 1) == 0) continue;
			d.set(sacs[i]).sub(eye);
			float l = d.length(), s = d.dot(aim) / l + 0.002f;
			if (s < score) continue;
			score = s;
			best = new Vector3f(sacs[i]);
		}
		return best;
	}

	// --- frame ---

	/** The walker's own footsteps. */
	private void tread(Vector3f ear) {
		if (boss == null || bossDead) return;
		float[] f = blended().feet();
		for (int i = 0; i < 6; i++) {
			float h = f[i * 3 + 1] - canyon.ground(f[i * 3], f[i * 3 + 1] + 1, f[i * 3 + 2]);
			if (h > 1.2f) air[i] = 1;
			else if (h < 0.3f && air[i] > 0) {
				air[i] = 0;
				Vector3f at = new Vector3f(f[i * 3], f[i * 3 + 1], f[i * 3 + 2]);
				audio.at("stride", at, ear, 0.7f, 0.9f + 0.2f * rand(i, (int) (bossTime * 9), 5), 42);
				fx.dust(at, 12, 3);
				fx.shake(0.3f, at.distance(ear) * 0.5f);
			}
		}
	}

	void step(float dt, Vector3f ear) {
		if (dying >= 0) dying += dt;
		tread(ear);
		beat += dt;
		bossBeat += dt;
		bossTime += dt;
		float k = Math.min(1.2f, beat / BEAT);
		Vector3f n = new Vector3f(), was = new Vector3f();
		for (View v : all.values()) {
			v.since += dt;
			v.age += dt;
			was.set(v.pos);
			v.pos.set(v.from).lerp(v.to, k);
			if (dt > 0) v.vel.lerp(n.set(v.pos).sub(was).div(dt), Math.min(1, dt * 8));
			v.yaw = lerp(v.yawFrom, v.yawTo, Math.min(1, k));
			v.phase += v.vel.length() * dt * (v.kind == Foe.SHELLBACK ? 1.5f : v.kind == Foe.BULL ? 0.85f : 2.1f);
			if ((v.kind == Foe.CRAWLER || v.kind == Foe.BURSTER) && v.state != Foe.ATTACK) canyon.normal(v.pos.x, v.pos.y, v.pos.z, n);
			else n.set(0, 1, 0);
			v.up.lerp(n, Math.min(1, dt * 9)).normalize();
			v.sun = lerp(v.sun, canyon.sunlight(v.pos.x, v.pos.y + 0.6f, v.pos.z, 1), Math.min(1, dt * 6));
			if (v.kind == Foe.DELVER) furrow(v, dt, ear);
			if (v.state == Foe.EMERGE && v.age < 0.6f && Math.random() < dt * 14) fx.dust(v.pos, 1, 1.2f);
		}
		for (int i = corpses.size() - 1; i >= 0; i--) {
			Corpse c = corpses.get(i);
			c.age += dt;
			if (c.age > 6) {
				corpses.remove(i);
				continue;
			}
			float h = c.kind == Foe.BULL ? 1.3f : c.kind == Foe.SHELLBACK ? 0.7f : 0.3f;
			if (c.age < 4) {
				c.vel.y -= 22 * dt;
				c.pos.fma(dt, c.vel);
				if (canyon.density(c.pos.x, c.pos.y - h, c.pos.z) > 0) {
					canyon.normal(c.pos.x, c.pos.y - h, c.pos.z, n);
					c.pos.fma(Math.min(0.4f, canyon.density(c.pos.x, c.pos.y - h, c.pos.z) + 0.02f), n);
					float into = c.vel.dot(n);
					if (into < 0) c.vel.fma(-into * 1.3f, n);
					c.vel.mul((float) Math.exp(-dt * 6));
				}
				c.spin = Math.min((float) Math.PI, c.spin + dt * 6);
			} else c.pos.y -= dt * 0.5f;
		}
		for (int i = 0; i < 7; i++) sore[i] = Math.max(0, sore[i] - dt * 1.6f);
	}

	/** What shows of a delver while it is under: the ground heaving along above it. */
	private void furrow(View v, float dt, Vector3f ear) {
		boolean rising = v.state == Foe.ATTACK && v.since < 0.25f, about = v.state == Foe.WINDUP;
		if (v.state == Foe.RECOVER || v.state == Foe.STUNNED || v.state == Foe.ATTACK && !rising) return;
		Vector3f at = new Vector3f(v.pos.x, canyon.ground(v.pos.x, v.pos.y + 3.4f, v.pos.z), v.pos.z);
		if (Math.random() < dt * (rising ? 90 : about ? 45 : 26)) fx.dust(at, rising ? 4 : 2, rising ? 5 : about ? 2.6f : 1.5f);
		if (Math.random() < dt * (about ? 60 : 18)) fx.sparks(at, 2, about ? 3 : 1.6f, 0.16f, 0.10f, 0.07f);
		if (about) fx.shake(0.12f, at.distance(ear) * 0.7f);
		if (rising && v.since < dt * 1.5f) {
			fx.shake(0.5f, at.distance(ear) * 0.6f);
			audio.at("impact", at, ear, 0.8f, 1.15f, 34);
		}
	}

	/** The mound it pushes up, and all of it once it is out. */
	private void delver(Scene s, Matrix4f at, int state, float since, float sun, int id) {
		boolean out = state == Foe.ATTACK || state == Foe.RECOVER || state == Foe.STUNNED || state < 0;
		if (!out && (state != Foe.MOVE || since > 0.6f)) return;
		float sway = state == Foe.RECOVER ? 0.16f * (float) Math.sin(since * 7) : state == Foe.STUNNED ? 0.5f * (float) Math.sin(since * 5) : 0;
		b.set(at).rotateX(state < 0 ? 1.3f : 0.12f + sway * 0.6f).rotateZ(sway).rotateY(state == Foe.ATTACK ? since * 16 : id).scale(1.2f);
		s.batch("delver").add(b, 0.9f, sun, state < 0 ? 0 : state == Foe.RECOVER ? 2.2f : 1.4f, 0);
	}

	void draw(Scene s) {
		for (View v : all.values()) {
			if (blocks(s, v.pos, v.kind)) continue;
			float out = v.state == Foe.EMERGE ? smooth(0, 0.8f, v.age) : 1;
			frame(m, v.pos, v.up, v.yaw);
			v.over += ((v.flipped ? 1 : 0) - v.over) * 0.16f;
			if (v.over > 0.01f) m.translate(0, 0.5f * (float) Math.sin(v.over * Math.PI) - 0.25f * v.over, 0).rotateZ(2.7f * v.over + (v.flipped ? 0.1f * (float) Math.sin(v.since * 9) : 0));
			switch (v.kind) {
				case Foe.CRAWLER -> crawler(s, m, v.state, v.since, v.phase, v.sun, out, v.vel.length(), v.id);
				case Foe.LOBBER -> lobber(s, m, v.state, v.since, v.sun, out, v.id);
				case Foe.KITE -> kite(s, m, v.state, v.since, v.vel, v.sun, v.id);
				case Foe.BURSTER -> burster(s, m, v.state, v.since, v.phase, v.sun, out, v.vel.length(), v.id);
				case Foe.BULL -> bull(s, m, v.state, v.since, v.phase, v.sun, out);
				case Foe.DELVER -> delver(s, m, v.state, v.since, v.sun, v.id);
				default -> shellback(s, m, v.state, v.since, v.phase, v.sun, out);
			}
			if (v.pos.distanceSquared(s.camera) < 1600) s.occluder(v.pos.x, v.pos.y - 0.1f, v.pos.z, v.kind == Foe.BULL ? 1.6f : v.kind == Foe.SHELLBACK ? 0.9f : 0.42f);
		}
		for (Corpse c : corpses) {
			if (blocks(s, c.pos, c.kind)) continue;
			frame(m, c.pos, new Vector3f(0, 1, 0), c.yaw).rotateZ(c.spin);
			switch (c.kind) {
				case Foe.CRAWLER -> crawler(s, m, -1, c.age, 0, 0.7f, 1, 0, 0);
				case Foe.LOBBER -> lobber(s, m, -1, c.age, 0.7f, 1, 0);
				case Foe.KITE -> kite(s, m, -1, c.age, c.vel, 0.7f, 0);
				case Foe.BURSTER -> {} // nothing left to draw
				case Foe.BULL -> bull(s, m, -1, c.age, 0, 0.7f, 1);
				case Foe.DELVER -> delver(s, m, -1, c.age, 0.7f, 0);
				default -> shellback(s, m, -1, c.age, 0, 0.7f, 1);
			}
		}
		if (boss != null && !(cleared && bossDead)) walker(s);
	}

	/** True for something right in front of the camera, which would hide everything else. */
	private static boolean blocks(Scene s, Vector3f at, int kind) {
		float r = kind == Foe.BULL ? 4.2f : kind == Foe.SHELLBACK ? 2.7f : kind == Foe.LOBBER ? 1.9f : 1.5f;
		return at.distanceSquared(s.camera) < r * r;
	}

	private static Matrix4f frame(Matrix4f out, Vector3f pos, Vector3f up, float yaw) {
		Vector3f z = new Vector3f((float) Math.sin(yaw), 0, (float) Math.cos(yaw)), x = new Vector3f(up).cross(z);
		if (x.lengthSquared() < 1e-3f) x.set(1, 0, 0);
		x.normalize();
		z.set(x).cross(up);
		return out.set(x.x, x.y, x.z, 0, up.x, up.y, up.z, 0, z.x, z.y, z.z, 0, pos.x, pos.y, pos.z, 1);
	}

	private final Vector3f hip = new Vector3f(), foot = new Vector3f(), pole = new Vector3f();

	/** One jointed leg given in the body's own space. */
	private void leg(Scene s, Matrix4f at, float hx, float hy, float hz, float fx, float fy, float fz, float a, float b, float thick, float sun) {
		at.transformPosition(hip.set(hx, hy, hz));
		at.transformPosition(foot.set(fx, fy, fz));
		at.transformDirection(pole.set(fx - hx, 1.1f * Math.abs(fx - hx) + 0.3f, (fz - hz) * 0.5f));
		a *= size;
		b *= size;
		thick *= size;
		Figure.limb(hip, foot, a, b, pole, up, lo);
		s.batch("thigh2").add(up.scale(thick, a / 10, thick), 0.8f, sun, 0, 0);
		s.batch("shin2").add(lo.scale(thick * 0.72f, b / 10, thick * 0.72f), 0.8f, sun, 0, 0);
	}

	private final Matrix4f b = new Matrix4f();
	private float size = 1;

	private void bull(Scene s, Matrix4f at, int state, float since, float phase, float sun, float out) {
		size = BULK;
		shellback(s, at.scale(BULK), state, since, phase, sun, out);
		size = 1;
	}

	/** A crawler that has swallowed something it should not have. */
	private void burster(Scene s, Matrix4f at, int state, float since, float phase, float sun, float out, float speed, int id) {
		crawler(s, at, state == Foe.WINDUP ? Foe.MOVE : state, since, phase, sun, out, speed, id);
		float beat = state == Foe.WINDUP ? 0.5f + 0.5f * (float) Math.sin(since * (14 + 26 * since)) : 0.5f + 0.5f * (float) Math.sin(since * 4 + id), swell = state == Foe.WINDUP ? 1 + 0.75f * smooth(0, 0.9f, since) : 1;
		b.set(at).translate(0, 0.3f - 0.7f * (1 - out), -0.22f).rotateX(-0.35f).scale(0.55f * swell * (1 + 0.05f * beat), 0.42f * swell, 0.62f * swell);
		s.batch("blister").add(b, 1, sun, (state == Foe.WINDUP ? 3 : 1.5f) * (0.45f + 0.8f * beat), 0);
		if (state == Foe.WINDUP) s.light(at.m30(), at.m31() + 0.6f, at.m32(), 6, 2.4f * beat, 0.8f * beat, 0.15f * beat);
	}

	private void kite(Scene s, Matrix4f at, int state, float since, Vector3f v, float sun, int id) {
		float fast = v.length(), pitch = fast > 1 ? (float) -Math.asin(Math.clamp(v.y / fast, -1f, 1f)) * Math.min(1, fast / 9) : 0;
		float beat = state == Foe.WINDUP ? 0.75f * (float) Math.sin(since * 24) : state == Foe.ATTACK ? -0.55f : state < 0 || state == Foe.STUNNED ? 0.9f * (float) Math.sin(since * 9) * (float) Math.exp(-Math.max(0, since)) : 0.5f * (float) Math.sin(since * 7.5f + id * 1.7f);
		b.set(at).rotateX(state == Foe.WINDUP ? -0.6f : pitch).scale(1.25f);
		s.batch("kite").add(b, 0.95f, sun, state < 0 ? 0 : state == Foe.WINDUP ? 3 : state == Foe.ATTACK ? 2.2f : 0.9f, 0);
		for (int w = -1; w <= 1; w += 2) {
			m2.set(b).translate(w * 0.24f, 0.05f, 0.05f).rotateZ(w * beat).rotateY(state == Foe.ATTACK ? w * 0.6f : 0).scale(w * 1.5f, 1.5f, 1.9f);
			s.batch("wing").add(m2, 0.9f, sun, 0, 0);
			// A second pair, half a beat behind.
			m2.set(b).translate(w * 0.18f, 0.03f, -0.45f).rotateZ(w * beat * 0.7f - w * 0.15f).rotateY(w * 0.5f).scale(w * 0.9f, 0.9f, 1.1f);
			s.batch("wing").add(m2, 0.8f, sun, 0, 0);
		}
	}

	private final Matrix4f m2 = new Matrix4f();

	private void crawler(Scene s, Matrix4f at, int state, float since, float phase, float sun, float out, float speed, int id) {
		float rear = state == Foe.WINDUP ? smooth(0, 0.3f, since) : state == Foe.ATTACK ? 0.5f * (1 - smooth(0, 0.25f, since)) : 0;
		float shiver = state == Foe.WINDUP ? 0.03f * (float) Math.sin(since * 70) : state == Foe.STUNNED ? 0.05f * (float) Math.sin(since * 40) : 0;
		float bob = 0.03f * (float) Math.sin(phase * 2);
		b.set(at).translate(shiver, bob - 0.7f * (1 - out) + 0.1f * rear, -0.12f * rear).rotateX(-0.62f * rear + (state == Foe.ATTACK ? 0.25f : 0)).scale(1.15f);
		if (state == Foe.STUNNED) b.rotateZ(0.5f * (float) Math.sin(since * 5));
		s.batch("crawler").add(b, 0.9f, sun, state == Foe.WINDUP ? 2.6f : state < 0 ? 0 : 1.1f, 0);
		boolean curled = state < 0, reach = state == Foe.ATTACK;
		for (int i = 0; i < 6; i++) {
			float side = i % 2 == 0 ? 1 : -1, row = 1 - i / 2, p = phase * 1.5f + (i % 2 ^ i / 2 & 1) * (float) Math.PI;
			float step = Math.min(1, speed * 0.25f), z = row * 0.52f + 0.24f * step * (float) Math.cos(p), y = -0.42f + 0.22f * step * Math.max(0, (float) Math.sin(p)), x = side * (0.78f - 0.1f * Math.abs(row));
			if (curled) {
				x = side * 0.3f;
				y = -0.38f;
				z = row * 0.22f;
			} else if (reach) {
				z = row * 0.5f + (row >= 0 ? 0.4f : -0.4f);
				y = row > 0 ? 0.1f : -0.2f;
			} else if (rear > 0 && row > 0) {
				y += 0.75f * rear;
				z += 0.25f * rear;
			}
			leg(s, at, side * 0.22f, 0.02f + bob - 0.7f * (1 - out), row * 0.26f, x, y - 0.5f * (1 - out), z, 0.5f, 0.56f, 0.062f, sun);
		}
	}

	private void lobber(Scene s, Matrix4f at, int state, float since, float sun, float out, int id) {
		float swell = state == Foe.WINDUP ? smooth(0, 0.9f, since) : state == Foe.MOVE ? 1 - smooth(0, 0.16f, since) : 0;
		float kick = state == Foe.MOVE ? (float) Math.exp(-since * 5) * (float) Math.sin(Math.min(since * 14, Math.PI)) : 0, idle = (float) Math.sin((since + id) * 1.6f) * 0.04f;
		float drop = 1.9f * (1 - out) + (state == Foe.STUNNED ? 0.4f : 0) + (state < 0 ? 0.9f : 0) - idle + 0.25f * swell;
		b.set(at).translate(0, -drop, -0.25f * kick).rotateX(-0.35f * swell + 0.45f * kick).scale(1.25f + 0.22f * swell, 1.25f - 0.05f * swell, 1.25f + 0.22f * swell);
		s.batch("lobber").add(b, 0.9f, sun, state < 0 ? 0 : 0.7f + 2.2f * swell, 0);
		for (int i = 0; i < 3; i++) {
			float a = i * 2.094f + 0.4f, x = (float) Math.sin(a), z = (float) Math.cos(a);
			leg(s, at, x * 0.3f, -0.25f - drop, z * 0.3f - 0.1f, x * (state < 0 ? 0.6f : 1.25f), -1.75f, z * (state < 0 ? 0.6f : 1.25f), 1.25f, 1.35f, 0.1f, sun);
		}
	}

	private void shellback(Scene s, Matrix4f at, int state, float since, float phase, float sun, float out) {
		boolean stunned = state == Foe.STUNNED;
		float low = state == Foe.WINDUP ? smooth(0, 0.5f, since) : state == Foe.ATTACK ? 0.7f : 0, sag = stunned ? smooth(0, 0.3f, since) : state < 0 ? 0.6f : 0;
		float bob = 0.05f * (float) Math.sin(phase * 2), scrape = state == Foe.WINDUP ? 0.12f * (float) Math.sin(since * 13) : 0;
		b.set(at).translate(0, bob - 0.45f * sag - 1.9f * (1 - out), scrape).rotateX(0.2f * low - 0.25f * sag).rotateZ((stunned ? 0.35f * (float) Math.sin(since * 3) : 0.04f * (float) Math.sin(phase)));
		s.batch("shellback").add(b, 0.9f, sun, state < 0 ? 0 : stunned ? 2.4f : 1, 0);
		for (int i = 0; i < 4; i++) {
			float side = i % 2 == 0 ? 1 : -1, row = i < 2 ? 0.35f : -0.85f, p = phase * 1.3f + (i == 0 || i == 3 ? 0 : (float) Math.PI);
			float step = stunned || state < 0 ? 0 : Math.min(1, 0.35f + 0.2f * low) * (float) Math.cos(p) * 0.45f, lift = Math.max(0, (float) Math.sin(p)) * 0.2f;
			leg(s, at, side * 0.55f, -0.1f - 0.4f * sag - 1.9f * (1 - out), row, side * (0.95f + 0.5f * sag), -0.95f + lift, row + step, 0.62f, 0.66f, 0.15f, sun);
		}
	}

	/** When it last roared, by its own clock. */
	float roared = -99;

	void roar() {
		roared = bossTime;
	}

	private void walker(Scene s) {
		Net.Boss o = bossDead ? boss : blended();
		boolean dead = bossDead, kneel = o.state() == Walker.KNEEL, dying = o.state() == Walker.DYING;
		float still = dead ? 0 : 1;
		sway = lerp(sway, dying || dead ? 0.22f : 0, 0.03f);
		body.translation(o.x(), o.y() + 0.25f * still * (float) Math.sin(bossTime * 1.6f), o.z()).rotateY(o.yaw()).rotateZ(0.03f * still * (float) Math.sin(bossTime * 0.9f) + sway).rotateX((kneel ? 0.05f : 0) - 0.2f * smooth(0, 0.35f, bossTime - roared) * (1 - smooth(1.5f, 2.4f, bossTime - roared)));
		float pulse = 0.75f + 0.25f * (float) Math.sin(bossTime * 5);
		s.batch("strider").add(body, 1, 1, dead ? 0 : dying ? 0.4f : kneel ? 3.2f * pulse : 0.7f, 0);
		body.transformPosition(sacs[6].set(0, -2.9f, -1.5f));
		if (kneel) s.light(sacs[6].x, sacs[6].y - 1, sacs[6].z, 17, 3 * pulse, 1.1f * pulse, 0.25f * pulse);
		Vector3f h = new Vector3f(), f = new Vector3f(), knee = new Vector3f(), out = new Vector3f();
		for (int i = 0; i < 6; i++) {
			float side = i % 2 == 0 ? 1 : -1, along = 1 - i / 2;
			body.transformPosition(h.set(side * 3.4f, -0.4f, along * 5.6f - 0.5f));
			f.set(o.feet()[i * 3], o.feet()[i * 3 + 1], o.feet()[i * 3 + 2]);
			body.transformDirection(out.set(side, 1.25f, along * 0.35f));
			Figure.limb(h, f, 17, 18.5f, out, up, lo);
			knee.set(lo.m30(), lo.m31(), lo.m32());
			sacs[i].set(f).lerp(knee, 0.26f).fma(0.55f, out.set(knee).sub(h).setComponent(1, 0).normalize());
			s.batch("striderThigh").add(up.scale(1.25f, 1.7f, 1.25f), 1, 1, 0, 0);
			s.batch("striderShin").add(lo.scale(0.95f, 1.85f, 0.95f), 1, 1, 0, 0);
			if ((o.sacs() >> i & 1) != 0 && !dying && !dead) {
				float hot = 0.8f + 0.25f * (float) Math.sin(bossTime * 3 + i) + 2.5f * sore[i], big = 1.75f * (1 + 0.12f * sore[i]);
				m.translation(sacs[i]).rotateY(i).scale(big);
				s.batch("striderSac").add(m, 1, 1, hot, 0);
				if (sacs[i].distanceSquared(s.camera) < 900) s.light(sacs[i].x, sacs[i].y, sacs[i].z, 8, 0.9f * hot, 0.33f * hot, 0.07f * hot);
			}
			if (f.distanceSquared(s.camera) < 900) s.occluder(f.x, f.y + 0.7f, f.z, 1.3f);
		}
	}

	/** Where to look for the walker. */
	public Vector3f bossAt() {
		return new Vector3f(boss.x(), boss.y(), boss.z());
	}

	public Vector3f sac(int i) {
		return sacs[i];
	}
}
