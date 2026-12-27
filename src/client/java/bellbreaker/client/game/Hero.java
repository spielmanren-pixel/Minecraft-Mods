package bellbreaker.client.game;

import static bellbreaker.world.Noise.lerp;
import static bellbreaker.world.Noise.smooth;

import org.joml.Vector3f;
import bellbreaker.world.Canyon;

/** Movement for the local player: weighty on the ground, generous in the air. */
public final class Hero {
	public final Figure figure;
	private final Canyon canyon;
	/** A jump pressed just before landing. */
	private float early;
	/** How long they have hung against the rock without falling. */
	private float wedged;
	private float airTime, dashTime, dashCooldown, fallSpeed;
	private int jumps;
	/** What is left of the wind under the cloak: spent by gliding and by dashing in the air, back once they stand. */
	public float lift = 1;
	private boolean dashedUp;
	/** The wind has the way shut beyond these, and which way it is blowing at the moment. */
	float ahead = 9999, behind = -9999;
	int turned;
	/** The wind beside the second bell is blowing. */
	boolean draught;
	/** Cannot act: down, or knocked off their feet for a moment. */
	float reeling;
	/** True for the frame in which a second leap was made in the air. */
	public boolean leapt;
	private final Vector3f n = new Vector3f();
	private final Vector3f safe = new Vector3f();
	private final Vector3f before = new Vector3f();

	Hero(int id, Canyon canyon) {
		figure = new Figure(id);
		this.canyon = canyon;
	}

	public void reset(Vector3f at) {
		figure.pos.set(at);
		safe.set(at);
		figure.vel.zero();
		figure.heading = figure.aimHeading = (float) Math.PI / 2;
		figure.grounded = true;
		figure.holding = figure.gliding = figure.dashing = figure.slamming = false;
		figure.act = Figure.Act.MOVE;
		figure.teleport();
		airTime = dashTime = fallSpeed = reeling = 0;
		lift = 1;
		dashedUp = false;
	}

	/** Thrown back by a blow. */
	void knock(Vector3f from, float strength) {
		Vector3f d = new Vector3f(figure.pos).sub(from);
		d.y = 0;
		if (d.lengthSquared() < 0.01f) d.x = -1;
		d.normalize(strength);
		figure.vel.set(d.x, Math.max(figure.vel.y, strength * 0.5f), d.z);
		figure.grounded = figure.slamming = false;
		airTime = 0.2f;
		reeling = 0.28f;
	}

	/** Another dash straight away, for having timed the last one well. */
	void refresh() {
		dashCooldown = 0;
		dashedUp = false;
		lift = Math.min(1, lift + 0.35f);
	}

	boolean dash(float fwd, float side, Vector3f aim) {
		// Once in the air, then not again until they have stood on something.
		if (dashCooldown > 0 || !figure.grounded && dashedUp) return false;
		if (!figure.grounded) {
			dashedUp = true;
			lift = Math.max(0, lift - 0.3f);
		}
		dashCooldown = 0.75f;
		dashTime = 0.2f;
		Vector3f d = new Vector3f(aim);
		if (figure.grounded) {
			d.y = 0;
			d.normalize();
		}
		if (fwd != 0 || side != 0) {
			Vector3f right = new Vector3f(-aim.z, 0, aim.x).normalize();
			d.mul(fwd).fma(side, right);
			if (d.lengthSquared() < 0.01f) return false;
			d.normalize();
		}
		figure.vel.set(d).mul(31);
		if (!figure.grounded) figure.vel.y = Math.max(figure.vel.y, 2.5f);
		return true;
	}

	/** Returns the strength of a slam that landed this frame, or 0. */
	float step(float dt, float fwd, float side, boolean run, boolean jump, boolean jumpHeld) {
		Figure f = figure;
		leapt = false;
		if (dt <= 0) return 0;
		dashCooldown -= dt;
		reeling -= dt;
		if (reeling > 0) {
			fwd = side = 0;
			jump = false;
		}
		dashTime -= dt;
		f.dashing = dashTime > 0;
		float sx = (float) Math.sin(f.aimHeading), cz = (float) Math.cos(f.aimHeading);
		float mx = sx * fwd - cz * side, mz = cz * fwd + sx * side, ml = (float) Math.hypot(mx, mz);
		if (ml > 1e-3f) {
			mx /= ml;
			mz /= ml;
		}
		boolean wade = f.pos.y < Canyon.WATER - 0.5f;
		float top = (ml > 0 ? 1 : 0) * (run ? 10.5f : 3.2f) * (f.holding ? 0.75f : 1) * (wade ? 0.6f : 1);
		f.gliding = !f.grounded && jumpHeld && f.vel.y < 1 && airTime > 0.3f && !f.slamming && lift > 0;
		early = jump && jumps >= 2 ? 0.15f : early - dt;
		if (early > 0 && f.grounded) {
			jump = true;
			early = 0;
		}
		if (jump && !f.slamming) {
			if (f.grounded || airTime < 0.12f) {
				f.vel.y = 9.6f;
				f.grounded = false;
				airTime = 0.2f;
				jumps = 1;
			} else if (jumps < 2) {
				jumps = 2;
				f.vel.y = 12.5f;
				leapt = true;
			}
		}
		if (f.slamming) {
			f.vel.x *= (float) Math.exp(-dt * 2);
			f.vel.z *= (float) Math.exp(-dt * 2);
			f.vel.y = Math.max(-52, f.vel.y - 130 * dt);
		} else if (f.gliding) {
			// Trade height for speed along the view.
			float pitch = Math.clamp(f.aimPitch, -1.1f, 0.6f), goal = 17 - 16 * Math.min(0, pitch) - 6 * Math.max(0, pitch);
			float k = Math.min(1, dt * 1.7f);
			float ox = Canyon.DRAUGHT_X - f.pos.x, oz = Canyon.draughtZ() - f.pos.z;
			boolean lifted = draught && f.pos.y < Canyon.DRAUGHT_TOP && Math.hypot(ox, oz) < 9.5f;
			// The rising air takes hold of people, and lets go again once they are above the stacks.
			float caught = lifted ? smooth(Canyon.DRAUGHT_TOP - 2, Canyon.DRAUGHT_TOP - 8, f.pos.y) : 0;
			goal *= 1 - 0.85f * caught;
			k = Math.min(1, dt * (1.7f + 3 * caught));
			f.vel.x = lerp(f.vel.x, sx * goal + 0.9f * caught * ox, k);
			f.vel.z = lerp(f.vel.z, cz * goal + 0.9f * caught * oz, k);
			if (lifted) f.vel.y = lerp(f.vel.y, 15, Math.min(1, dt * 3));
			else f.vel.y = lerp(f.vel.y, -2.1f + 17 * Math.min(0, pitch) + 5 * Math.max(0, pitch) * smooth(17, 26, f.speed()), Math.min(1, dt * 3));
			// Three and a half seconds or so, less when straining upward. The wind by the second bell carries them for nothing.
			lift = lifted ? Math.min(1, lift + dt) : Math.max(0, lift - dt * (0.28f + 0.25f * Math.max(0, pitch)));
		} else if (f.dashing) {
			f.vel.mul((float) Math.exp(-dt * 1.2f));
		} else {
			float k = Math.min(1, dt * (f.grounded ? (ml > 0 ? 9 : 12) : 1.6f));
			if (f.grounded || ml > 0) {
				f.vel.x = lerp(f.vel.x, mx * top, k);
				f.vel.z = lerp(f.vel.z, mz * top, k);
			}
			f.vel.y -= (f.vel.y > 0 && jumpHeld ? 19 : 27) * dt;
			if (f.vel.y < -48) f.vel.y = -48;
		}

		haul(mx, mz, ml > 0);
		fallSpeed = f.grounded ? 0 : -f.vel.y;
		boolean was = f.grounded;
		int steps = Math.clamp((int) Math.ceil(f.vel.length() * dt / 0.25f), 1, 16);
		before.set(f.pos);
		for (int i = 0; i < steps; i++) move(dt / steps, was);
		turned = 0;
		if (before.x <= ahead && f.pos.x > ahead - 3) {
			f.vel.x -= Math.max(0, f.vel.x + 5) * Math.min(1, dt * 9) * smooth(ahead - 3, ahead, f.pos.x);
			f.pos.x = Math.min(f.pos.x, ahead);
			turned = 1;
		} else if (before.x >= behind && f.pos.x < behind + 3) {
			f.vel.x += Math.max(0, 5 - f.vel.x) * Math.min(1, dt * 9) * smooth(behind + 3, behind, f.pos.x);
			f.pos.x = Math.max(f.pos.x, behind);
			turned = -1;
		}
		// Caught between a slope and a wall: that is as good as standing.
		wedged = !f.grounded && !f.dashing && before.distance(f.pos) < 0.7f * dt ? wedged + dt : 0;
		if (wedged > 0.15f) {
			wedged = 0;
			f.grounded = true;
			f.vel.y = 0;
		}
		airTime = f.grounded ? 0 : airTime + dt;
		float landed = 0;
		if (f.grounded) {
			jumps = 0;
			dashedUp = false;
			lift = Math.min(1, lift + dt * 2.2f);
			if (!was) {
				f.squash = smooth(4, 26, fallSpeed);
				if (f.slamming || fallSpeed > 38) landed = f.slamming ? Math.clamp(fallSpeed / 46, 0.4f, 1f) : 0.3f;
			}
			f.slamming = f.gliding = false;
			if (f.pos.y > Canyon.WATER - 1.2f) safe.set(f.pos);
		}
		if (f.pos.y < 46) { // fell out of the world somehow
			f.pos.set(safe).add(0, 1, 0);
			f.vel.zero();
		}

		float turnTo = f.holding || f.cast > 0 ? f.aimHeading : f.speed() > 0.7f ? (float) Math.atan2(f.vel.x, f.vel.z) : f.heading;
		f.heading += (float) Math.IEEEremainder(turnTo - f.heading, Math.PI * 2) * (1 - (float) Math.exp(-dt * (f.grounded ? 11 : 6)));
		return landed;
	}

	/** Pulls the player over an edge they have almost reached. */
	private void haul(float mx, float mz, boolean pushing) {
		Figure f = figure;
		if (f.grounded || f.slamming || !pushing || f.vel.y > 4 || f.vel.y < -14) return;
		float x = f.pos.x + mx * 0.95f, z = f.pos.z + mz * 0.95f, top = canyon.ground(x, f.pos.y + 2.7f, z), rise = top - f.pos.y;
		if (rise < 0.25f || rise > 2.5f || canyon.density(x, top + 1, z) > -0.3f || canyon.density(f.pos.x, top + 1.5f, f.pos.z) > -0.3f) return;
		canyon.normal(x, top, z, n);
		if (n.y < 0.6f) return;
		f.vel.y = Math.max(f.vel.y, (float) Math.sqrt(54 * (rise + 0.4f)));
		f.vel.x = lerp(f.vel.x, mx * 5, 0.5f);
		f.vel.z = lerp(f.vel.z, mz * 5, 0.5f);
		f.gliding = false;
	}

	private void move(float h, boolean wasGrounded) {
		Figure f = figure;
		f.pos.fma(h, f.vel);
		// Three spheres up the body keep it out of walls and ceilings.
		for (int s = 0; s < 3; s++) {
			float y = f.pos.y + 0.62f + s * 0.55f, d = canyon.density(f.pos.x, y, f.pos.z) + 0.34f;
			if (d <= 0) continue;
			canyon.normal(f.pos.x, y, f.pos.z, n);
			if (n.y > 0.55f && s == 0) continue; // that is floor
			f.pos.fma(Math.min(d, 0.4f), n);
			float into = f.vel.dot(n);
			if (into < 0) f.vel.fma(-into, n);
		}
		if (f.vel.y > 3) {
			f.grounded = false;
			return;
		}
		float ground = canyon.ground(f.pos.x, f.pos.y + 0.75f, f.pos.z), gap = f.pos.y - ground;
		boolean land = gap <= 0.02f || (f.grounded && wasGrounded && gap < 0.42f);
		if (!land) {
			f.grounded = false;
			return;
		}
		canyon.normal(f.pos.x, ground, f.pos.z, n);
		if (n.y < 0.42f) { // too steep to stand on
			f.pos.y = Math.max(f.pos.y, ground);
			float into = f.vel.dot(n);
			if (into < 0) f.vel.fma(-into, n);
			f.pos.fma(0.03f, n);
			f.grounded = false;
			return;
		}
		f.pos.y = f.grounded ? lerp(f.pos.y, ground, gap < 0 ? 0.6f : 0.35f) : ground;
		f.vel.y = 0;
		f.grounded = true;
	}
}
