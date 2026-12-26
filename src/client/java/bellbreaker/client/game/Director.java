package bellbreaker.client.game;

import static bellbreaker.world.Noise.fbm;
import static bellbreaker.world.Noise.lerp;
import static bellbreaker.world.Noise.rand;
import static bellbreaker.world.Noise.smooth;

import java.util.ArrayList;
import java.util.List;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import bellbreaker.client.render.Scene;
import bellbreaker.world.Canyon;

/**
 * The opening and the ending. Every shot is a function of the shared clock, so all players watch the same moment.
 * Opening: the last blocks of an old world fall into a black hole, and whoever was standing on them comes out somewhere else.
 */
public final class Director {
	public static final float ISLAND = 2.5f, PULL = 13, SKY = 21, FLIGHT = 28, LAND = 37, END = 44;
	private static final float IMPACT = LAND + 1.1f;

	private record Block(float x, float y, float z, int kind, float release, float seed) {}

	private final Canyon canyon;
	private final List<Block> island = new ArrayList<>();
	private final Matrix4f m = new Matrix4f();
	private float last = -1;

	Director(Canyon canyon) {
		this.canyon = canyon;
		for (int x = -9; x <= 9; x++)
			for (int z = -9; z <= 9; z++) {
				float r = (float) Math.hypot(x, z) + 1.6f * rand(x, 3, z);
				if (r > 8.6f) continue;
				int deep = Math.round((8.8f - r) * 0.75f + 1.6f * rand(x, 5, z));
				for (int y = 0; y >= -deep; y--) {
					boolean inside = y < 0 && y > -deep && r < 7;
					if (inside && rand(x, y, z) < 0.35f) continue;
					block(x, y, z, y == 0 ? 0 : y > -3 ? 1 : 2);
				}
			}
		for (int y = 1; y <= 5; y++) block(-4, y, -4, 3);
		for (int x = -2; x <= 2; x++)
			for (int z = -2; z <= 2; z++)
				for (int y = 4; y <= 7; y++) {
					int w = y > 5 ? 1 : 2;
					if (Math.abs(x) > w || Math.abs(z) > w || (x == 0 && z == 0 && y < 6) || (Math.abs(x) == w && Math.abs(z) == w && rand(x, y, z) < 0.6f)) continue;
					block(-4 + x, y, -4 + z, 4);
				}
	}

	/** Blocks nearest the hole go first, crumbling from the edge. */
	private void block(int x, int y, int z, int kind) {
		float toward = x * 0.75f + y * 0.25f;
		float release = 4.4f + (9 - toward) * 0.55f + 2.2f * rand(x, y + 40, z) + (kind == 4 ? -2.5f : kind == 0 ? 0.8f : -0.4f);
		island.add(new Block(x, y, z, kind, release, rand(z, y, x)));
	}

	/** Where each arrival lands. */
	public Vector3f slot(int i) {
		float x = Canyon.LEDGE_X, z = Canyon.LEDGE_Z;
		if (i > 0) {
			// Side by side, so nobody lands in front of someone else's view.
			int row = (i - 1) / 8, place = (i - 1) % 8 / 2 + 1;
			x -= 0.6f * place + 4 * row;
			z += (i % 2 == 0 ? -2.4f : 2.4f) * place;
		}
		return new Vector3f(x, canyon.ground(x, 112, z), z);
	}

	private record Cue(float at, String name, float volume, float pitch) {}

	/** What each beat of the opening sounds like, on top of the music. Cut to the picture: PULL, SKY, FLIGHT, LAND. */
	private static final Cue[] OPENING = {
		new Cue(1.3f, "whoosh", 0.3f, 0.6f), new Cue(2.6f, "flap", 0.35f, 0.9f), new Cue(4.7f, "rip", 0.4f, 1.1f), new Cue(5.6f, "creak", 0.5f, 1), new Cue(6.9f, "rip", 0.55f, 0.95f), new Cue(7.7f, "creak", 0.7f, 0.8f),
		new Cue(8.7f, "rip", 0.65f, 0.85f), new Cue(9.5f, "flap", 0.5f, 1.1f), new Cue(10.3f, "rip", 0.75f, 0.75f), new Cue(11.4f, "lift", 0.9f, 0.9f), new Cue(12.1f, "rip", 0.9f, 0.65f),
		new Cue(12.95f, "plunge", 1, 1), new Cue(14.4f, "whoosh", 0.5f, 0.8f), new Cue(15.7f, "flap", 0.5f, 0.8f), new Cue(16.3f, "whoosh", 0.6f, 0.95f), new Cue(17.6f, "whoosh", 0.7f, 1.1f), new Cue(18.7f, "whoosh", 0.8f, 1.25f), new Cue(19.6f, "whoosh", 0.9f, 1.45f), new Cue(20.2f, "whoosh", 1, 1.7f),
		new Cue(20.95f, "blast", 0.8f, 0.6f), new Cue(21.3f, "flap", 0.8f, 1.15f), new Cue(21.85f, "thunder", 0.85f, 1.05f), new Cue(22.6f, "flap", 0.8f, 1.25f), new Cue(22.75f, "thunder", 0.9f, 0.95f), new Cue(23.75f, "thunder", 1, 0.85f), new Cue(23.9f, "flap", 0.7f, 1.2f),
		new Cue(24.4f, "whoosh", 0.8f, 0.7f), new Cue(25.2f, "flap", 0.65f, 1.05f), new Cue(26.4f, "flap", 0.6f, 1.1f), new Cue(27.4f, "whoosh", 0.7f, 0.9f),
		new Cue(28.5f, "whoosh", 0.45f, 0.7f), new Cue(29.7f, "strider", 0.8f, 1), new Cue(30.6f, "whoosh", 0.7f, 0.85f), new Cue(31.6f, "whoosh", 0.6f, 0.75f), new Cue(32.7f, "whoosh", 0.8f, 0.9f), new Cue(34.0f, "whoosh", 0.6f, 0.75f), new Cue(35.2f, "meteor", 1, 1),
		new Cue(38.1f, "collapse", 0.75f, 1.15f), new Cue(38.7f, "ember", 0.8f, 1), new Cue(LAND + 2.1f, "title", 0.6f, 1), new Cue(40.9f, "flap", 0.3f, 0.8f), new Cue(41.15f, "rise", 0.7f, 1), new Cue(42.4f, "toll", 0.22f, 0.8f)};
	private static final Cue[] FINALE = {
		new Cue(0.1f, "lift", 1, 0.85f), new Cue(1.4f, "flap", 0.5f, 0.9f), new Cue(2.4f, "lock", 0.5f, 0.7f), new Cue(3.6f, "whoosh", 0.5f, 0.7f), new Cue(5.2f, "lift", 0.8f, 1), new Cue(6.4f, "rip", 0.6f, 0.8f), new Cue(7.4f, "flap", 0.6f, 1),
		new Cue(8.4f, "whoosh", 0.6f, 0.85f), new Cue(9.3f, "rip", 0.8f, 0.7f), new Cue(10.4f, "whoosh", 0.75f, 1), new Cue(11.6f, "flap", 0.7f, 1.2f), new Cue(12.2f, "whoosh", 0.9f, 1.2f), new Cue(13.2f, "whoosh", 1, 1.4f), new Cue(14, "whoosh", 1, 1.7f), new Cue(14.6f, "plunge", 0.9f, 1.1f),
		new Cue(15.7f, "swallow", 1, 1), new Cue(17.4f, "title", 0.8f, 1), new Cue(22.3f, "lock", 0.3f, 1.3f), new Cue(23.1f, "lock", 0.3f, 1.4f), new Cue(23.9f, "lock", 0.3f, 1.5f), new Cue(29.4f, "toll", 0.45f, 0.75f)};
	private static final Cue[] TOLLING = {
		new Cue(0.02f, "toll", 1, 1), new Cue(1.5f, "bell", 0.45f, 1), new Cue(2.35f, "answer", 1, 1), new Cue(2.4f, "whoosh", 0.6f, 0.6f), new Cue(2.9f, "collapse", 0.4f, 1.3f), new Cue(3.3f, "rip", 0.5f, 0.8f), new Cue(4.3f, "rip", 0.6f, 0.7f)};
	private static final Cue[] ARRIVING = {
		new Cue(0.02f, "strider", 0.9f, 0.7f), new Cue(0.3f, "stride", 0.45f, 0.8f), new Cue(1.3f, "stride", 0.6f, 0.85f), new Cue(1.9f, "rip", 0.5f, 0.6f), new Cue(2.5f, "whoosh", 0.7f, 0.5f), new Cue(3.4f, "creak", 0.5f, 0.45f), new Cue(4.85f, "roar", 1, 1), new Cue(5.2f, "collapse", 0.4f, 1.2f)};
	private static final Cue[] FALLING = {
		new Cue(0.02f, "groan", 1, 1), new Cue(0.25f, "crack", 0.9f, 0.6f), new Cue(1.1f, "creak", 0.7f, 0.5f), new Cue(1.6f, "whoosh", 0.6f, 0.5f), new Cue(2.2f, "collapse", 1, 1), new Cue(3.2f, "stride", 0.6f, 0.7f), new Cue(3.7f, "ember", 0.7f, 0.8f), new Cue(4.6f, "earn", 0.8f, 0.5f)};
	private static final Cue[] OPENING_GATE = new Cue[15];
	static {
		for (int i = 0; i < 12; i++) OPENING_GATE[i] = new Cue(0.75f + i * 0.34f, "lock", 0.45f + 0.04f * i, 0.72f + 0.045f * i);
		OPENING_GATE[12] = new Cue(0.05f, "lift", 0.8f, 0.7f);
		OPENING_GATE[13] = new Cue(2.4f, "whoosh", 0.6f, 0.55f);
		OPENING_GATE[14] = new Cue(4.95f, "toll", 0.8f, 0.62f);
	}

	/** How many sounds a scene has: 0 is the opening, 9 the ending, the rest as in {@link #moment}. */
	public static int cues(int scene) {
		return sheet(scene).length;
	}

	private static Cue[] sheet(int scene) {
		return scene == 0 ? OPENING : scene == 9 ? FINALE : scene == 7 ? ARRIVING : scene == 8 ? OPENING_GATE : scene == FALL ? FALLING : TOLLING;
	}

	private static void play(Cue[] cues, float from, float to, Audio audio) {
		if (to - from > 1) return; // the clock was moved: do not play everything that was missed
		for (Cue c : cues) if (from < c.at && to >= c.at) audio.cue(c.name, c.volume, c.pitch);
	}

	private boolean crossed(float t, float mark) {
		return last < mark && t >= mark && t - last < 1;
	}

	/** Fills in camera, figures and grading for time t. Returns true while the opening owns the screen. */
	void opening(float t, float dt, Scene s, List<Figure> cast, Effects fx, Audio audio, float yaw) {
		if (crossed(t, 0.05f)) audio.bed("opening", 1, false, 1);
		play(OPENING, last, t, audio);
		s.bars = 1;
		s.time = t;
		if (t < PULL + 8) space(t, dt, s, cast);
		else if (t < FLIGHT) sky(t, dt, s, cast, fx);
		else if (t < LAND) flight(t, dt, s, cast, fx);
		else land(t, dt, s, cast, fx, audio);
		if (crossed(t, SKY)) for (Figure f : cast) f.teleport();
		last = t;
	}

	private void space(float t, float dt, Scene s, List<Figure> cast) {
		s.mode = Scene.Mode.SPACE;
		s.fog = 0;
		s.hole.set(0.985f, 0.10f, 0.14f).normalize();
		s.holeUp.set(-0.13f, 0.95f, 0.28f).normalize();
		float fall = Math.max(0, t - PULL);
		s.black = 1 - smooth(1.2f, 4, t);
		if (t < PULL) {
			// Slow push in from behind and above the island.
			float k = smooth(0, PULL, t), a = lerp(0.75f, 0.30f, k), d = lerp(36, 21, k);
			s.camera.set(-(float) Math.cos(a) * d, lerp(4.5f, 1.7f, k), (float) Math.sin(a) * d - 1.5f);
			Vector3f look = new Vector3f(lerp(3, 8, k), lerp(1.6f, 3.2f, k), lerp(0, 0.8f, k));
			s.forward.set(look).sub(s.camera).normalize();
			s.fov = lerp(42, 40, k);
			s.holeDistance = lerp(9.5f, 6.6f, k * k);
			s.exposure = 1.1f;
			shake(s, t, 0.0016f + 0.012f * smooth(7, PULL, t));
			for (Block b : island) {
				float age = t - b.release;
				float x = b.x, y = b.y - 0.5f, z = b.z, spin = 0;
				if (age > 0) {
					float pull = age * age * (1.8f + 1.6f * b.seed) + age * 0.4f;
					x += pull;
					y += pull * 0.10f + (float) Math.sin(age * 1.2f + b.seed * 9) * age * 0.25f + age * (b.kind == 4 || b.kind == 3 ? 0.3f : -0.25f + 0.5f * b.seed);
					z += pull * 0.14f + (b.seed - 0.5f) * age * 1.6f;
					spin = age * (1 + b.seed * 2);
					if (x > 150) continue;
				} else if (age > -0.7f) {
					spin = (float) Math.sin(t * 50 + b.seed * 40) * 0.02f * (age + 0.7f);
				}
				m.translation(x, y, z).rotateXYZ(spin * 0.7f, spin, spin * 0.4f);
				if (age > 0) m.scale(Math.max(0.12f, 1 - age * 0.05f));
				s.batch("voxel").add(m, b.y < 0 ? 0.75f : 1, smooth(16, 100, x), b.seed, b.kind);
				if (age > 0.05f && age < 2.4f && b.seed > 0.4f) {
					float q = (t * 1.7f + b.seed * 11) % 1;
					s.particle(x - q * 1.6f, y - q * 0.3f, z + (b.seed - 0.7f) * q, 0.05f, 0.25f, 0.05f, 0, 0, 1.6f * (1 - q), 0.7f * (1 - q), 0.3f * (1 - q), 0);
				}
			}
			for (int i = 0; i < cast.size(); i++) {
				Figure f = cast.get(i);
				float gone = Math.max(0, t - PULL + 1.6f - i * 0.12f);
				float px = i == 0 ? 0.5f : slotX(i), pz = i == 0 ? 0 : slotZ(i);
				f.act = gone > 0 ? Figure.Act.LIFTED : Figure.Act.MOVE;
				f.pos.set(px + gone * gone * 2.2f, gone * 1.1f, pz + gone * 0.3f);
				f.vel.set(gone * 4.4f, 0, 0);
				if (gone == 0) f.vel.zero();
				pose(f, 1.52f, gone == 0, dt, t, null);
				f.draw(s, 1);
			}
			dustField(s, t, 60);
			return;
		}
		// Through the ring: the figures ahead of us, the hole filling the frame.
		float k = fall / 8;
		s.holeDistance = lerp(6.6f, 2.7f, (float) Math.pow(k, 0.62));
		s.camera.set(0, 0, 0);
		s.forward.set(s.hole).lerp(new Vector3f(0.9f, -0.05f, 0.35f), 0.25f * (1 - k)).normalize();
		float roll = 0.1f + k * k * 1.3f;
		s.up.set(0, (float) Math.cos(roll), (float) Math.sin(roll));
		s.fov = lerp(52, 96, k * k);
		s.aberration = k * 1.2f;
		s.speed = smooth(0.35f, 1, k) * 1.4f;
		s.exposure = lerp(1.0f, 0.42f, smooth(0, 0.7f, k));
		shake(s, t, 0.004f + 0.02f * k * k);
		s.white = (float) Math.pow(smooth(0.84f, 1, k), 2);
		Vector3f right = new Vector3f(s.forward).cross(s.up).normalize(), top = new Vector3f(right).cross(s.forward);
		for (int i = 0; i < cast.size(); i++) {
			Figure f = cast.get(i);
			float d = 5 + fall * fall * 0.75f + (i == 0 ? 0 : 1.5f + i % 3), a = i * 2.4f + 0.7f;
			f.act = Figure.Act.LIFTED;
			f.pos.set(s.forward).mul(d).fma(-0.9f + (i == 0 ? 0 : (float) Math.cos(a) * 3.4f), right).fma(-1.1f + (float) Math.sin(t * 0.8f) * 0.25f + (i == 0 ? 0 : (float) Math.sin(a) * 1.9f), top);
			f.vel.set(6, 0, 0);
			pose(f, 1.5f + (float) Math.sin(t * 0.5f + i) * 0.7f, false, dt, t, null);
			f.draw(s, 1);
		}
		for (int i = 0; i < 46; i++) {
			float r1 = rand(i, 1, 7), r2 = rand(i, 2, 7), r3 = rand(i, 3, 7);
			float d = 60 - ((60 * r3 + fall * (7 + 22 * k)) % 60), a = r1 * 6.283f + fall * 0.15f, rad = 1.8f + 11 * r2;
			Vector3f p = new Vector3f(s.forward).mul(62 - d).fma((float) Math.cos(a) * rad, right).fma((float) Math.sin(a) * rad, top);
			m.translation(p).rotateXYZ(t * r1 * 3, t * r2 * 3, r3 * 6).scale(0.35f + 0.8f * r3);
			s.batch("voxel").add(m, 1, smooth(18, 60, 62 - d), r1, i % 4 == 3 ? 4 : i % 4);
		}
		dustField(s, t, 60);
		float rush = smooth(0.25f, 1, k);
		for (int i = 0; i < 260 * rush; i++) { // light itself being dragged in
			float r1 = rand(i, 31, 0), r2 = rand(i, 32, 0), z = 70 - (r2 * 70 + fall * 38) % 70, a = r1 * 6.283f + fall * 0.5f, rad = 2.5f + 13 * rand(i, 33, 0);
			Vector3f p = new Vector3f(s.forward).mul(z).fma((float) Math.cos(a) * rad, right).fma((float) Math.sin(a) * rad, top);
			float len = 3 + 12 * rush, g = rush * smooth(70, 45, z) * (0.4f + r2), blue = rand(i, 34, 0);
			s.particle(p.x, p.y, p.z, 0.02f, s.forward.x * len, s.forward.y * len, s.forward.z * len, 0, lerp(2.4f, 0.7f, blue) * g, lerp(1.2f, 1.2f, blue) * g, lerp(0.5f, 2.6f, blue) * g, 0);
		}
	}

	private static float slotX(int i) {
		return -1.2f - (i - 1) / 5 * 1.4f + (i % 2) * 0.5f;
	}

	private static float slotZ(int i) {
		return ((i - 1) % 5 - 2) * 1.5f + 0.7f;
	}

	/** Lit grit streaming toward the hole. */
	private void dustField(Scene s, float t, int count) {
		for (int i = 0; i < count; i++) {
			float r1 = rand(i, 11, 0), r2 = rand(i, 12, 0), r3 = rand(i, 13, 0);
			float x = -20 + (r1 * 80 + t * (4 + 7 * r2)) % 80;
			float fade = smooth(-20, -10, x) * (1 - smooth(45, 60, x));
			s.particle(x, (r2 - 0.4f) * 26, (r3 - 0.5f) * 40, 0.018f, 0.5f, 0.05f, 0.07f, 0, 1.5f * fade, 0.8f * fade, 0.45f * fade, 0);
		}
	}

	private static void shake(Scene s, float t, float amount) {
		s.forward.add(fbm(t * 5, 0, 0, 2) * amount, fbm(0, t * 5, 9, 2) * amount, fbm(5, 0, t * 5, 2) * amount).normalize();
	}

	private static void pose(Figure f, float heading, boolean grounded, float dt, float t, Canyon c) {
		f.heading = f.aimHeading = heading;
		f.aimPitch = 0;
		f.grounded = grounded;
		f.holding = f.gliding = f.dashing = f.slamming = false;
		f.ao = f.sun = 1;
		f.animate(dt, t, c);
	}

	/** Falling through storm cloud with lightning, then out of the bottom of it. */
	private void sky(float t, float dt, Scene s, List<Figure> cast, Effects fx) {
		float k = t - SKY, len = FLIGHT - SKY;
		float y = 1150 - 88 * k;
		s.white = 1 - smooth(0, 0.7f, k);
		float clear = smooth(3.1f, 4.4f, k);
		s.fog = lerp(0.075f, 0.0034f, (float) Math.pow(clear, 0.35));
		float strike = Math.max(flash(k, 0.8f), Math.max(flash(k, 1.7f), flash(k, 2.7f)));
		s.flash = strike;
		s.exposure = lerp(0.8f, 1, clear);
		s.aberration = 0.25f;
		s.speed = 0.35f * (1 - clear * 0.6f);
		float a = lerp(2.7f, 3.6f, smooth(0, len, k));
		s.camera.set(-40 + (float) Math.cos(a) * 4.6f, y + lerp(-0.9f, 2.1f, smooth(1.5f, 5.2f, k)), (float) Math.sin(a) * 4.6f);
		s.forward.set(-39.5f, y - lerp(-0.3f, 1.1f, clear), 0).sub(s.camera).normalize();
		s.fov = lerp(48, 66, smooth(2, 6, k));
		shake(s, t * 2, 0.022f);
		for (int i = 0; i < cast.size(); i++) {
			Figure f = cast.get(i);
			float b = i * 2.4f;
			f.act = Figure.Act.FALL;
			f.pos.set(-40 + (i == 0 ? 0 : (float) Math.cos(b) * (2 + 0.5f * i)), y - 0.7f + 0.2f * (float) Math.sin(t * 1.7f + i) - (i == 0 ? 0 : i % 3), i == 0 ? 0 : (float) Math.sin(b) * (2 + 0.5f * i));
			f.vel.set(8, -26, 0);
			pose(f, 1.57f, false, dt, t, null);
			f.draw(s, 0);
		}
		for (int i = 0; i < 70; i++) { // cloud rags and rain rushing upward past the lens
			float r1 = rand(i, 21, 0), r2 = rand(i, 22, 0), r3 = rand(i, 23, 0);
			float up = (r1 * 60 + k * (55 + 30 * r2)) % 60 - 30, ang = r2 * 6.283f, rad = 2.2f + 15 * r3;
			float x = s.camera.x + (float) Math.cos(ang) * rad, z = s.camera.z + (float) Math.sin(ang) * rad;
			if (i % 3 == 0) {
				float c = (1 - clear) * 0.16f * (1 - Math.abs(up) / 30), l = 0.10f + strike * 1.1f;
				s.particle(x, s.camera.y + up, z, 3.4f, 0, 0, 0, Scene.smoke(i), c * l * 1.1f, c * l, c * l * 1.25f, c);
			} else {
				float c = 0.35f * (1 - clear * 0.8f);
				s.particle(x, s.camera.y + up, z, 0.006f, 0, 2.2f, 0, 0, c * 0.7f, c * 0.8f, c, 0);
			}
		}
		if (strike > 0.05f) s.light(s.camera.x - 4, s.camera.y + 5, s.camera.z + 6, 22, strike * 7, strike * 8, strike * 12);
	}

	static float flash(float t, float at) {
		float a = t - at;
		return a < 0 || a > 0.7f ? 0 : (float) (Math.exp(-a * 7) * (0.6 + 0.4 * Math.cos(a * 60)));
	}

	private static final float[][] PATH = {{26, 132, -4}, {74, 108, 6}, {122, 92, 9}, {168, 82, 4}, {216, 82, -7}, {262, 86, -4}, {306, 88, 3}, {334, 90, 5}};

	/** Down the canyon toward the sun and the broken gate, with the falling figures burning past overhead. */
	private void flight(float t, float dt, Scene s, List<Figure> cast, Effects fx) {
		float k = (t - FLIGHT) / (LAND - FLIGHT);
		float u = smoother(k) * (PATH.length - 1.001f) * 0.94f + 0.03f;
		path(u, s.camera);
		Vector3f ahead = path(Math.min(u + 0.45f, PATH.length - 1.001f), new Vector3f());
		s.forward.set(ahead).sub(s.camera).normalize();
		if (k > 0.6f) s.forward.lerp(new Vector3f(Canyon.GATE_X, Canyon.GATE_Y + 8, Canyon.centre(Canyon.GATE_X)).sub(s.camera).normalize(), smooth(0.6f, 0.9f, k)).normalize();
		float bank = (path(Math.min(u + 0.9f, PATH.length - 1.001f), new Vector3f()).sub(s.camera).normalize().z - s.forward.z) * 0.9f;
		s.up.set(0, 1, Math.clamp(bank, -0.4f, 0.4f)).normalize();
		s.fov = 72;
		s.speed = 0.12f;
		s.exposure = 1.15f;
		shake(s, t, 0.004f);
		fx.ambient(s.camera, dt * 2);
		for (int i = 0; i < cast.size(); i++) {
			float at = t - FLIGHT - 5.4f - i * 0.23f;
			if (at < 0) continue;
			meteor(s, i, Math.min(at / (IMPACT - FLIGHT - 5.4f), 1.2f), 1);
		}
	}

	private void meteor(Scene s, int i, float k, float bright) {
		Vector3f to = slot(i), from = new Vector3f(330 + i * 9, 300, 60 - i * 22), dir = new Vector3f(to).sub(from).normalize();
		for (int n = 0; n < 26; n++) {
			float at = k - n * 0.0065f;
			if (at < 0) break;
			Vector3f p = new Vector3f(from).lerp(to, Math.min(at, 1));
			float f = (1 - n / 26f) * bright;
			s.particle(p.x, p.y, p.z, 0.35f + n * 0.06f, dir.x * 3.4f, dir.y * 3.4f, dir.z * 3.4f, 0, 14 * f * f, 5.5f * f * f, 1.8f * f, 0);
		}
	}

	private static Vector3f path(float u, Vector3f out) {
		int i = Math.clamp((int) u, 0, PATH.length - 2);
		float f = u - i;
		float[] a = PATH[Math.max(0, i - 1)], b = PATH[i], c = PATH[i + 1], d = PATH[Math.min(PATH.length - 1, i + 2)];
		float[] r = new float[3];
		for (int n = 0; n < 3; n++) {
			r[n] = 0.5f * (2 * b[n] + (c[n] - a[n]) * f + (2 * a[n] - 5 * b[n] + 4 * c[n] - d[n]) * f * f + (3 * b[n] - a[n] - 3 * c[n] + d[n]) * f * f * f);
		}
		return out.set(r[0], r[1], r[2] + Canyon.centre(r[0]));
	}

	private static float smoother(float k) {
		return lerp(k, k * k * (3 - 2 * k), 0.6f);
	}

	private void land(float t, float dt, Scene s, List<Figure> cast, Effects fx, Audio audio) {
		Vector3f ledge = slot(0);
		float after = t - IMPACT;
		// Time thickens for a moment on contact.
		float k = smooth(LAND, END, t);
		float a = lerp(2.55f, 3.3f, smooth(LAND, END - 1, t)), d = lerp(5.2f, 4.3f, k);
		s.camera.set(ledge.x + (float) Math.cos(a) * d, ledge.y + lerp(0.4f, 1.35f, smooth(LAND + 2, END, t)), ledge.z + (float) Math.sin(a) * d);
		s.camera.y = Math.max(s.camera.y, canyon.ground(s.camera.x, s.camera.y + 3, s.camera.z) + 0.35f);
		s.forward.set(ledge.x, ledge.y + lerp(1.05f, 1.5f, smooth(2.5f, 5, after)), ledge.z).sub(s.camera).normalize();
		s.fov = lerp(58, 50, k);
		s.slow = after > 0 ? 0.55f * (1 - smooth(1.2f, 2.6f, after)) : 0;
		if (after < 0) s.flash = 0.25f * smooth(-0.5f, 0, after);
		for (int i = 0; i < cast.size(); i++) {
			float mine = after - i * 0.23f, before = last - IMPACT - i * 0.23f;
			Figure f = cast.get(i);
			Vector3f at = slot(i);
			if (mine < 0) {
				meteor(s, i, 1 + mine / (IMPACT - FLIGHT - 5.4f), 1.3f);
				if (mine > -0.8f) s.light(at.x, at.y + 3 - mine * 40, at.z, 16, 9 * (0.8f + mine), 4 * (0.8f + mine), 1.5f);
				continue;
			}
			if (before < 0) {
				if (i > 0) audio.cue("impact", 0.7f, 0.9f + 0.05f * (i % 5));
				f.teleport();
				f.squash = 0;
				fx.wave(at, i == 0 ? 1 : 0.5f);
				fx.dust(at, i == 0 ? 30 : 16, 7);
				fx.sparks(new Vector3f(at).add(0, 0.3f, 0), i == 0 ? 130 : 50, 6, 5, 2, 0.6f);
				fx.shake(i == 0 ? 1.1f : 0.5f, 3);
			}
			f.act = mine < 3.1f ? Figure.Act.KNEEL : Figure.Act.MOVE;
			f.pos.set(at);
			f.vel.zero();
			pose(f, 1.57f, true, dt * (1 - 0.65f * s.slow), t, canyon);
			f.draw(s, 0);
			float glow = (float) Math.exp(-mine * 1.6f);
			s.light(at.x, at.y + 0.5f, at.z, 9, 7 * glow, 2.6f * glow, 0.7f * glow);
		}
		s.white = after > 0 ? 0.65f * (float) Math.exp(-after * 9) : 0;
	}

	private float lastFinale = -1, lastMoment = -1;
	private int momentKind;

	/** What was saved of the old world, put back together in front of the thing that took it. The more was found, the more there is. */
	private void remnant(float k, float dt, Scene s, List<Figure> cast, Audio audio, int found, Keepsakes things) {
		int count = Integer.bitCount(found);
		float share = 0.10f + 0.90f * count / Canyon.PIECES.length, turn = 0.5f + 0.02f * k;
		Matrix4f base = new Matrix4f().translation(s.hole.x * 40 + 3, s.hole.y * 40 - 4.5f, s.hole.z * 40 + 9).rotateY(turn);
		Matrix4f at = new Matrix4f();
		for (Block b : island) {
			float order = (float) Math.hypot(b.x, b.z) / 10 + 0.12f * b.seed;
			if (order > share || b.kind > 2 && count < Canyon.PIECES.length) continue;
			float in = smooth(0, 1, (k - 16.4f - order * 5) / 1.6f);
			if (in <= 0) continue;
			float off = 1 - in;
			at.set(base).translate(b.x - off * (30 + 20 * b.seed), b.y - 0.5f + off * 9 * (b.seed - 0.5f), b.z + off * 14 * (b.seed - 0.3f)).rotateXYZ(off * 5 * b.seed, off * 7, off * 3);
			s.batch("voxel").add(at, b.y < 0 ? 1.9f : 2.6f, 0, b.seed, b.kind);
		}
		int n = 0;
		for (int i = 0; i < Canyon.PIECES.length; i++) {
			if ((found >> i & 1) == 0) continue;
			float a = i * 2.4f, r = 1.6f + 0.5f * (i % 3) * share * 2, when = 18.2f + n++ * 0.42f, drop = Math.max(0, when - k);
			if (k > when && k - dt <= when) audio.cue("grab", 0.35f, 1.1f + 0.09f * n);
			if (drop > 0.6f) continue;
			at.set(base).translate((float) Math.cos(a) * r, 0.42f + drop * drop * 22, (float) Math.sin(a) * r).rotateY(a).scale(0.8f);
			things.shape(s, at, i, 2.4f, 0);
		}
		if (count == Canyon.PIECES.length) for (int i = 0; i < cast.size(); i++) { // home
			Figure f = cast.get(i);
			f.act = Figure.Act.MOVE;
			f.pos.set(base.transformPosition(new Vector3f(3.6f, 0.02f, (i - (cast.size() - 1) / 2f) * 1.3f)));
			f.vel.zero();
			pose(f, 1.35f, true, dt, k, null);
			if (k > 20) f.draw(s, 1);
		}
		dustField(s, k, 40);
	}

	/** Keeps a camera on this side of any rock between it and what it looks at. */
	private void place(Scene s, Vector3f look, Vector3f eye) {
		Vector3f d = new Vector3f(eye).sub(look);
		float l = d.length();
		d.div(l);
		float free = canyon.raycast(look.x, look.y, look.z, d.x, d.y, d.z, l);
		s.camera.set(look).fma(Math.max(1.5f, Math.min(l, free - 0.6f)), d);
		s.camera.y = Math.max(s.camera.y, canyon.ground(s.camera.x, s.camera.y + 2, s.camera.z) + 0.45f);
		s.forward.set(look).sub(s.camera).normalize();
	}

	/** The walker going down has no stage of its own. */
	static final int FALL = 70;
	/** What the camera is on, for the sharp shadows. */
	final Vector3f focus = new Vector3f();

	/** The short scenes: 1, 3 and 5 are bells, 7 the walker coming in, 8 the gate. k is seconds since the scene began. */
	void moment(int kind, float k, float length, float dt, Scene s, Effects fx, Audio audio, Vector3f bell, Foes foes) {
		if (kind != momentKind || k < lastMoment) lastMoment = -0.001f;
		momentKind = kind;
		boolean cut = lastMoment < 0;
		play(sheet(kind), lastMoment, k, audio);
		s.bars = smooth(0, 0.35f, k) * (1 - smooth(length - 0.4f, length, k));
		s.up.set(0, 1, 0);
		s.speed = s.aberration = 0;
		switch (kind) {
			case 7 -> cut |= arrival(k, s, fx, foes);
			case 8 -> {
				float gz = Canyon.centre(Canyon.GATE_X), q = smooth(0, length, k), a = lerp(2.72f, 3.35f, q), d = lerp(66, 46, q);
				focus.set(Canyon.GATE_X, Canyon.GATE_Y - 6 + 4 * q, gz);
				place(s, focus, new Vector3f(Canyon.GATE_X + (float) Math.cos(a) * d, Canyon.GATE_Y - 17 + 6 * q, gz + (float) Math.sin(a) * d * 0.5f));
				s.fov = lerp(66, 58, q);
				for (int i = 0; i < 12; i++) if (lastMoment < 0.75f + i * 0.34f && k >= 0.75f + i * 0.34f) {
					fx.shake(0.3f + 0.03f * i, 0);
					float r = i * (float) Math.PI / 6;
					fx.sparks(new Vector3f(Canyon.GATE_X, Canyon.GATE_Y + 28 * (float) Math.cos(r), gz + 28 * (float) Math.sin(r)), 40, 7, 4, 1.7f, 0.6f);
				}
			}
			case FALL -> {
				Vector3f b = foes.bossAt();
				float q = smooth(0, length, k), a = lerp(2.5f, 3.25f, q), d = lerp(42, 33, q), floor = canyon.ground(b.x, b.y + 2, b.z);
				focus.set(b.x, Math.max(b.y - 2, floor + 2), b.z);
				place(s, focus, new Vector3f(b.x + (float) Math.cos(a) * d, floor + lerp(5, 13, q), b.z + (float) Math.sin(a) * d));
				s.fov = lerp(66, 54, q);
				if (lastMoment < 2.25f && k >= 2.25f) {
					Vector3f g = new Vector3f(b.x, floor, b.z);
					fx.shake(1.6f, 0);
					fx.wave(g, 1);
					for (int i = 0; i < 9; i++) fx.dust(new Vector3f(b.x + 9 * (float) Math.cos(i * 0.7f), floor, b.z + 9 * (float) Math.sin(i * 0.7f)), 22, 8);
				}
				if (k > 2.3f && Math.random() < dt * 8) fx.sparks(new Vector3f(b.x, b.y, b.z), 8, 5, 2.6f, 0.9f, 0.2f);
			}
			default -> {
				focus.set(bell);
				if (k < 2.3f) {
					float a = 2.25f + 0.17f * k;
					place(s, bell, new Vector3f(bell.x + 6.4f * (float) Math.cos(a), bell.y - 2.6f + 0.5f * k, bell.z + 6.4f * (float) Math.sin(a)));
					s.fov = lerp(56, 48, k / 2.3f);
					s.white = 0.25f * (float) Math.exp(-k * 7);
					if (cut) {
						fx.shake(0.9f, 0);
						fx.wave(bell, 1);
					}
				} else {
					cut |= lastMoment < 2.3f;
					float q = smooth(2.3f, length, k), a = 3.45f - 0.3f * q, d = lerp(15, 25, q);
					place(s, new Vector3f(bell).add(0, -1 - q, 0), new Vector3f(bell.x + d * (float) Math.cos(a), bell.y + 5 + 8 * q, bell.z + d * (float) Math.sin(a)));
					s.fov = 60;
					for (float at : new float[] {2.35f, 2.9f, 3.3f, 3.8f, 4.3f}) if (lastMoment < at && k >= at) { // things working their way out
						for (int i = 0; i < 5; i++) {
							float r = i * 1.26f + at * 3, far = 9 + 9 * rand(i, (int) (at * 10), 3), x = bell.x + far * (float) Math.cos(r), z = bell.z + far * (float) Math.sin(r);
							fx.dust(new Vector3f(x, canyon.ground(x, bell.y + 8, z), z), 14, 3.5f);
						}
						fx.shake(0.45f, 0);
					}
				}
			}
		}
		shake(s, k * 2, 0.0025f);
		s.cut |= cut;
		lastMoment = k;
	}

	/** Its feet first. */
	private boolean arrival(float k, Scene s, Effects fx, Foes foes) {
		float x = Canyon.ARENA_X + 30, z = Canyon.centre(x) + 4, floor = canyon.ground(Canyon.ARENA_X + 6, 92, Canyon.centre(Canyon.ARENA_X + 6));
		Vector3f b = foes.boss == null ? new Vector3f(x, floor + 17, z) : foes.bossAt();
		for (float at : new float[] {0.3f, 1.3f}) if (lastMoment < at && k >= at) fx.shake(0.6f, 0);
		if (k < 2.5f) { // from the ground, where the grit jumps with every step
			float cx = Canyon.ARENA_X + 2, cz = Canyon.centre(cx) - 5;
			focus.set(b.x - 6, floor + 3 + k, b.z);
			s.camera.set(cx, canyon.ground(cx, 92, cz) + 0.7f, cz);
			s.forward.set(focus).sub(s.camera).normalize();
			s.fov = 46;
			if (Math.random() < 0.4) fx.dust(new Vector3f(cx + 3, s.camera.y - 0.6f, cz + 1.5f), 1, 0.8f);
			return false;
		}
		if (k < 4.8f) { // all the way up
			float q = smooth(2.5f, 4.8f, k), cx = b.x - 17, cz = b.z - 9 + 3 * q;
			focus.set(b.x - 3, b.y - 13 + 13 * q, b.z);
			s.camera.set(cx, canyon.ground(cx, floor + 6, cz) + 1.2f, cz);
			s.forward.set(focus).sub(s.camera).normalize();
			s.fov = 72;
			return lastMoment < 2.5f;
		}
		float q = smooth(4.8f, 6.8f, k), cx = Canyon.ARENA_X - 27 - 2 * q, cz = Canyon.centre(cx) + 3;
		focus.set(b.x, b.y - 3, b.z);
		place(s, focus, new Vector3f(cx, canyon.ground(cx, 80, cz) + 2.4f + q, cz));
		s.fov = lerp(44, 50, q);
		if (lastMoment < 4.9f && k >= 4.9f) fx.shake(1.2f, 0);
		return lastMoment < 4.8f;
	}

	/** The ending: everything lets go of the ground and goes through the gate. k is seconds since it began. */
	void finale(float k, float dt, Scene s, List<Figure> cast, Effects fx, Audio audio, int found, Keepsakes things) {
		play(FINALE, lastFinale, k, audio);
		lastFinale = k;
		s.bars = smooth(0, 1.2f, k);
		float gz = Canyon.centre(Canyon.GATE_X);
		Vector3f gate = new Vector3f(Canyon.GATE_X, Canyon.GATE_Y, gz);
		float rise = smooth(0, 14, k), a = lerp(2.75f, 3.5f, smooth(0, 15, k)), d = lerp(58, 34, smooth(3, 14, k));
		s.camera.set(gate.x + (float) Math.cos(a) * d, gate.y + lerp(-14, 6, rise), gate.z + (float) Math.sin(a) * d * 0.55f);
		float floor = canyon.ground(s.camera.x, s.camera.y + 12, s.camera.z) + 1.5f;
		s.camera.y = Math.max(s.camera.y, floor);
		s.forward.set(gate).sub(s.camera).normalize();
		s.fov = lerp(60, 78, smooth(9, 16, k));
		s.aberration = smooth(8, 16, k);
		s.speed = smooth(11, 16, k) * 1.2f;
		shake(s, k * 2, 0.003f + 0.02f * smooth(6, 16, k));
		s.white = smooth(14.2f, 16, k) * (1 - smooth(16.4f, 18, k));
		if (k > 16.2f) {
			s.mode = Scene.Mode.SPACE;
			s.fog = 0;
			s.holeDistance = lerp(16, 26, smooth(16, 32, k));
			s.camera.zero();
			s.forward.set(s.hole);
			remnant(k, dt, s, cast, audio, found, things);
			s.fov = 50;
			s.speed = s.aberration = 0;
			s.bars = 1;
			s.black = smooth(30, 31.6f, k);
			return;
		}
		for (int i = 0; i < cast.size(); i++) {
			Figure f = cast.get(i);
			float g = Math.max(0, k - 1 - i * 0.4f), q = smooth(0, 13, g), spin = i * 2.1f + g * 0.35f, rad = (1 - q) * (7 + i);
			f.act = Figure.Act.LIFTED;
			f.pos.set(lerp(gate.x - 24, gate.x + 1, q * q), lerp(gate.y - 17, gate.y - 1, q) + (float) Math.sin(g + i) * 0.5f, gate.z + (float) Math.sin(spin) * rad);
			f.vel.set(1.5f, 1, 0);
			pose(f, 1.57f, false, dt, k, null);
			f.draw(s, 0);
		}
	}
}
