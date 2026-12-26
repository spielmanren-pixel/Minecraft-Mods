package singularity.client.game;

import static singularity.world.Noise.lerp;
import static singularity.world.Noise.smooth;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import singularity.client.render.Cloth;
import singularity.client.render.Scene;
import singularity.world.Canyon;

/**
 * One wanderer: where they are, and a body posed from that every frame. There are no stored animations. Targets for hips, hands
 * and feet are worked out from speed and state, eased toward, and limbs are solved to reach them.
 */
public class Figure {
	public enum Act { MOVE, FALL, KNEEL, LIFTED }

	public final int id;
	public final Vector3f pos = new Vector3f(), vel = new Vector3f();
	/** Heading: forward is (sin h, 0, cos h). */
	public float heading, aimHeading, aimPitch;
	public boolean grounded, holding, gliding, dashing, slamming;
	public Act act = Act.MOVE;
	public float cast, squash;
	/** Which of the four cloak colours. */
	public int dye;
	public float ao = 1, sun = 1;

	private static final int HIP = 0, PITCH = 1, ROLL = 2, TPITCH = 3, TYAW = 4, HEAD = 5, FL = 6, FR = 9, HL = 12, HR = 15, AIR = 18, N = 19;
	private final float[] now = new float[N], want = new float[N];
	private boolean posed;
	private float phase, lastHeading, turn;
	private int steps;
	private final Vector3f lastVel = new Vector3f(), accel = new Vector3f();
	public final Cloth cloak = new Cloth();
	private final Vector3f breeze = new Vector3f();
	private float wing;
	public final Matrix4f torso = new Matrix4f(), pelvis = new Matrix4f();
	public final Vector3f hand = new Vector3f();
	private final Matrix4f root = new Matrix4f(), body = new Matrix4f(), m = new Matrix4f();
	private final Matrix4f[] bones = new Matrix4f[11];

	public Figure(int id) {
		this.id = id;
		for (int i = 0; i < bones.length; i++) bones[i] = new Matrix4f();
	}

	public void teleport() {
		posed = false;
		cloak.teleport();
	}

	/** True on frames where a foot comes down. */
	public boolean footfall() {
		int s = (int) Math.floor(phase / Math.PI + 0.5);
		boolean hit = s != steps && grounded && speed() > 1.2f && act == Act.MOVE;
		steps = s;
		return hit;
	}

	public Matrix4f[] bones() {
		return bones;
	}

	public float speed() {
		return (float) Math.hypot(vel.x, vel.z);
	}

	private void foot(int at, float x, float y, float z) {
		want[at] = x; want[at + 1] = y; want[at + 2] = z;
	}

	public void animate(float dt, float time, Canyon canyon) {
		if (dt <= 0) return;
		float speed = speed(), c = (float) Math.cos(heading), s = (float) Math.sin(heading);
		accel.lerp(new Vector3f(vel).sub(lastVel).div(Math.max(dt, 0.004f)), Math.min(1, dt * 7));
		lastVel.set(vel);
		float dh = (float) Math.IEEEremainder(heading - lastHeading, Math.PI * 2);
		lastHeading = heading;
		turn = lerp(turn, Math.clamp(dh / dt, -5f, 5f), Math.min(1, dt * 6));
		float forwardAccel = accel.x * s + accel.z * c;
		squash = Math.max(0, squash - dt * 2.6f);
		cast = Math.max(0, cast - dt * 2.2f);

		java.util.Arrays.fill(want, 0);
		float breathe = (float) Math.sin(time * 1.7f + id) * 0.012f;
		float rate = 13;
		boolean air = !grounded;
		if (act == Act.FALL || act == Act.LIFTED) {
			boolean up = act == Act.LIFTED;
			want[AIR] = 1;
			want[HIP] = 0.9f;
			want[PITCH] = up ? -0.45f : 1.25f;
			want[TPITCH] = up ? -0.25f : -0.3f;
			want[HEAD] = up ? -0.5f : -0.55f;
			float sway = (float) Math.sin(time * 2.1f + id) * 0.1f;
			foot(FL, 0.17f, -0.72f + sway, -0.24f);
			foot(FR, -0.17f, -0.76f - sway, -0.12f);
			foot(HL, 0.42f, up ? -0.22f : -0.1f, up ? 0.05f : -0.28f + sway);
			foot(HR, -0.42f, up ? -0.18f : -0.14f, up ? 0.05f : -0.25f - sway);
			rate = 6;
		} else if (act == Act.KNEEL) {
			want[HIP] = 0.47f;
			want[TPITCH] = 0.55f;
			want[HEAD] = 0.35f;
			foot(FL, 0.15f, 0.045f, 0.3f);
			foot(FR, -0.13f, 0.1f, -0.42f);
			foot(HL, 0.16f, -0.3f, 0.32f);
			foot(HR, -0.1f, -0.55f, 0.2f);
			rate = 9;
		} else if (air) {
			want[AIR] = 1;
			want[HIP] = 0.9f;
			float rising = smooth(-3, 5, vel.y);
			if (slamming) {
				want[PITCH] = 0.35f;
				want[TPITCH] = 0.5f;
				foot(FL, 0.13f, -0.45f, 0.25f);
				foot(FR, -0.13f, -0.5f, -0.2f);
				foot(HL, 0.3f, 0.35f, 0);
				foot(HR, -0.1f, 0.5f, 0.15f);
				rate = 20;
			} else if (gliding || dashing) {
				want[PITCH] = 0.35f + 0.075f * Math.min(speed, 11);
				want[TPITCH] = -0.15f;
				want[HEAD] = -0.6f;
				float sway = (float) Math.sin(time * 3 + id) * 0.05f;
				foot(FL, 0.13f, -0.76f + sway, -0.22f);
				foot(FR, -0.13f, -0.7f - sway, -0.34f);
				foot(HL, 0.4f, -0.12f + sway, -0.25f);
				foot(HR, -0.4f, -0.12f - sway, -0.25f);
				rate = 9;
			} else {
				want[PITCH] = 0.12f + 0.02f * speed;
				want[TPITCH] = lerp(0.12f, 0.2f, rising);
				want[HEAD] = -0.1f;
				foot(FL, 0.12f, lerp(-0.68f, -0.42f, rising), lerp(0.12f, 0.34f, rising));
				foot(FR, -0.12f, lerp(-0.72f, -0.78f, rising), lerp(-0.12f, -0.3f, rising));
				foot(HL, lerp(0.38f, 0.2f, rising), lerp(-0.05f, -0.3f, rising), lerp(0, -0.25f, rising));
				foot(HR, lerp(-0.38f, -0.2f, rising), lerp(0, -0.2f, rising), lerp(0.05f, 0.3f, rising));
			}
		} else if (speed > 0.6f) {
			float run = smooth(3, 8, speed);
			phase += dt * (float) Math.PI * 2 * (1.0f + 0.155f * speed);
			float stride = Math.min(0.2f + 0.075f * speed, 0.68f), lift = lerp(0.1f, 0.3f, run);
			want[HIP] = 0.885f - 0.055f * run + (float) Math.cos(phase * 2 - 0.5f) * lerp(0.018f, 0.042f, run);
			want[PITCH] = Math.clamp(0.018f * speed + forwardAccel * 0.009f, -0.25f, 0.42f);
			want[ROLL] = Math.clamp(turn * speed * 0.013f, -0.32f, 0.32f);
			want[TPITCH] = 0.05f + 0.13f * run;
			want[TYAW] = (float) Math.sin(phase) * lerp(0.1f, 0.24f, run);
			want[HEAD] = -0.16f * run;
			for (int leg = 0; leg < 2; leg++) {
				float p = phase + leg * (float) Math.PI, up = Math.max(0, (float) Math.sin(p));
				float z = -(float) Math.cos(p) * stride + 0.05f;
				// The heel kicks up behind on the way forward.
				float kick = up * lift + run * 0.22f * Math.max(0, (float) Math.sin(p + 0.9f)) * smooth(0.1f, -0.4f, z);
				foot(leg == 0 ? FL : FR, leg == 0 ? 0.085f : -0.085f, 0.045f + kick, z);
				float a = (float) Math.cos(p);
				foot(leg == 0 ? HL : HR, leg == 0 ? 0.13f : -0.13f, -0.4f + run * (0.12f + 0.1f * a), a * lerp(0.16f, 0.36f, run) + 0.08f * run);
			}
			rate = 26;
		} else {
			phase = lerp(phase, Math.round(phase / (float) Math.PI) * (float) Math.PI, Math.min(1, dt * 5));
			want[HIP] = 0.888f + breathe * 0.5f;
			want[TPITCH] = 0.04f + breathe;
			want[TYAW] = 0.08f;
			foot(FL, 0.13f, 0.045f, 0.1f);
			foot(FR, -0.13f, 0.045f, -0.1f);
			foot(HL, 0.13f, -0.54f, 0.05f);
			foot(HR, -0.13f, -0.54f, 0.02f);
			rate = 8;
		}
		want[HIP] -= 0.34f * squash * squash;
		want[TPITCH] += 0.45f * squash * squash;

		float k = posed ? 1 - (float) Math.exp(-rate * dt) : 1;
		for (int i = 0; i < N; i++) now[i] += (want[i] - now[i]) * k;
		float airNow = now[AIR];

		root.translation(pos).rotateY(heading);
		body.set(root).translate(0, now[HIP], 0).rotateX(now[PITCH]).rotateZ(now[ROLL]);
		pelvis.set(body).rotateY(-now[TYAW] * 0.5f);
		torso.set(pelvis).translate(0, 0.07f, 0).rotateY(now[TYAW]).rotateX(now[TPITCH]);
		float look = act == Act.MOVE ? Math.clamp((float) Math.IEEEremainder(aimHeading - heading, Math.PI * 2), -1f, 1f) : 0;
		bones[0].set(pelvis);
		bones[1].set(torso);
		bones[2].set(torso).translate(0, 0.5f, 0.01f).rotateY(look * 0.6f).rotateX(now[HEAD] + (act == Act.MOVE ? -aimPitch * 0.4f : 0));
		Vector3f joint = new Vector3f(), ground = new Vector3f(), free = new Vector3f(), pole = new Vector3f();
		for (int leg = 0; leg < 2; leg++) {
			int f = leg == 0 ? FL : FR;
			pelvis.transformPosition(joint.set(leg == 0 ? 0.095f : -0.095f, -0.04f, 0));
			root.transformPosition(ground.set(now[f], now[f + 1], now[f + 2]));
			if (canyon != null && grounded) { // plant the foot on whatever is really there
				float g = canyon.ground(ground.x, pos.y + 0.55f, ground.z) - pos.y;
				ground.y += Math.clamp(g, -0.3f, 0.45f);
			}
			body.transformPosition(free.set(now[f], now[f + 1], now[f + 2]));
			ground.lerp(free, airNow);
			body.transformDirection(pole.set(leg == 0 ? 0.12f : -0.12f, 0, 1));
			limb(joint, ground, 0.42f, 0.42f, pole, bones[3 + leg * 2], bones[4 + leg * 2]);
		}
		for (int arm = 0; arm < 2; arm++) {
			int h = arm == 0 ? HL : HR;
			torso.transformPosition(joint.set(arm == 0 ? 0.225f : -0.225f, 0.42f, -0.01f));
			ground.set(now[h], now[h + 1], now[h + 2]);
			torso.transformDirection(ground).add(joint);
			if (arm == 1 && (holding || cast > 0)) {
				float reach = holding ? 1 : smooth(0, 0.5f, cast);
				float cp = (float) Math.cos(aimPitch);
				free.set((float) Math.sin(aimHeading) * cp, (float) Math.sin(aimPitch) + 0.12f, (float) Math.cos(aimHeading) * cp).normalize(0.56f).add(joint);
				ground.lerp(free, reach);
			}
			torso.transformDirection(pole.set(arm == 0 ? 0.35f : -0.35f, -0.35f, -1));
			limb(joint, ground, 0.3f, 0.29f, pole, bones[7 + arm * 2], bones[8 + arm * 2]);
			if (arm == 1) bones[10].transformPosition(hand.set(0, -0.34f, 0));
		}
		posed = true;
		breeze.lerp(new Vector3f(-1.9f, 0.1f, -0.7f).sub(new Vector3f(vel).mul(act == Act.FALL ? 0.35f : 0.6f)), 1 - (float) Math.exp(-dt * 9));
		if (breeze.length() > 10.5f) breeze.normalize(10.5f);
		if (act == Act.LIFTED) breeze.set(1.5f, 3.2f, 0.5f);
		wing = lerp(wing, gliding && act == Act.MOVE ? 1 : 0, 1 - (float) Math.exp(-dt * 7));
		cloak.step(bones, heading, breeze, time, dt, wing, act == Act.MOVE || act == Act.KNEEL ? canyon : null);
	}

	/** Two bones from a to b, bending toward pole. Both matrices point their -Y along the bone. */
	static void limb(Vector3f a, Vector3f b, float la, float lb, Vector3f pole, Matrix4f upper, Matrix4f lower) {
		Vector3f d = new Vector3f(b).sub(a);
		float len = Math.clamp(d.length(), 0.12f, (la + lb) * 0.998f);
		d.normalize();
		float along = (la * la - lb * lb + len * len) / (2 * len), out = (float) Math.sqrt(Math.max(0, la * la - along * along));
		Vector3f side = new Vector3f(pole).sub(new Vector3f(d).mul(pole.dot(d)));
		if (side.lengthSquared() < 1e-6f) side.set(0, 0, 1);
		side.normalize();
		Vector3f mid = new Vector3f(a).add(new Vector3f(d).mul(along)).add(new Vector3f(side).mul(out));
		Vector3f end = new Vector3f(a).add(new Vector3f(d).mul(len));
		Vector3f z = new Vector3f(pole).normalize();
		if (pole.dot(d) < 0 && la < 0.4f) z.negate();
		aim(a, mid, z, upper);
		aim(mid, end, z, lower);
	}

	private static void aim(Vector3f from, Vector3f to, Vector3f zHint, Matrix4f out) {
		Vector3f y = new Vector3f(from).sub(to).normalize();
		Vector3f x = new Vector3f(y).cross(zHint).normalize();
		Vector3f z = new Vector3f(x).cross(y);
		out.set(x.x, x.y, x.z, 0, y.x, y.y, y.z, 0, z.x, z.y, z.z, 0, from.x, from.y, from.z, 1);
	}

	private static final String[] MESHES = {"pelvis", "torso", "head", "thigh", "shin", "thigh", "shin", "upperArm", "forearm", "upperArm", "forearm"};

	public void draw(Scene s, int palette) {
		if (!posed) return;
		for (int i = 0; i < bones.length; i++) s.batch("hero/" + MESHES[i]).add(bones[i], ao, sun, 0, palette);
		cloak.emit(s.cloth, ao, sun, dye);
		s.occluder(pos.x, pos.y + 0.75f, pos.z, 0.42f);
	}
}
