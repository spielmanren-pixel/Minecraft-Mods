package bellbreaker;

import java.util.function.Function;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import org.joml.Vector3f;
import bellbreaker.client.game.Figure;
import bellbreaker.client.game.Foes;
import bellbreaker.client.game.Game;
import bellbreaker.client.game.Rocks;
import bellbreaker.world.Canyon;

/** Plays the game through the keyboard and mouse like a reasonable person would: it takes time to aim and does not see behind itself. */
final class Bot {
	private static final int FORWARD = 1, BACK = 2, LEFT = 4, RIGHT = 8, HOLD_JUMP = 16, JUMP = 32, USE = 64, ATTACK = 128, DASH = 256, HOLE = 512, SLOW = 1024, HOLD_ATTACK = 2048, HEAL = 4096;

	private final Vector3f look = new Vector3f();
	private int held, step = -1, sinceJump, sinceUse = 20, holding, turn = 1, still, sinceDash = 99;
	private float mx, mz;
	private final Vector3f last = new Vector3f();
	int falls;
	private final Vector3f mark = new Vector3f();
	private int sinceMark;
	private boolean wasDown, heavy;
	private int slam;

	/** Aims slowly and often misses the moment to dodge, like someone playing for the first time. */
	boolean clumsy;

	/** One tick of play. */
	void act(ClientGameTestContext context) {
		int keys = context.computeOnClient(this::think);
		TestInput in = context.getInput();
		set(in, keys, FORWARD, o -> o.keyUp);
		set(in, keys, BACK, o -> o.keyDown);
		set(in, keys, LEFT, o -> o.keyLeft);
		set(in, keys, RIGHT, o -> o.keyRight);
		set(in, keys, HOLD_JUMP, o -> o.keyJump);
		set(in, keys, HOLD_ATTACK, o -> o.keyAttack);
		set(in, keys, HEAL, o -> o.keyInventory);
		held = keys & (31 | HOLD_ATTACK | HEAL);
		if ((keys & JUMP) != 0) in.pressKey(o -> o.keyJump);
		if ((keys & USE) != 0) in.pressKey(o -> o.keyUse);
		if ((keys & ATTACK) != 0) in.pressKey(o -> o.keyAttack);
		if ((keys & DASH) != 0) in.pressKey(o -> o.keyShift);
		if ((keys & HOLE) != 0) in.pressKey(o -> o.keyDrop);
		if ((keys & SLOW) != 0) in.pressKey(o -> o.keySwapOffhand);
		context.waitTick();
	}

	void letGo(TestInput in) {
		for (int k = 1; k <= HEAL; k *= 2) if ((held & k) != 0) in.releaseKey(key(k));
		held = 0;
	}

	private static Function<Options, KeyMapping> key(int k) {
		return k == FORWARD ? o -> o.keyUp : k == BACK ? o -> o.keyDown : k == LEFT ? o -> o.keyLeft : k == RIGHT ? o -> o.keyRight : k == HOLD_ATTACK ? o -> o.keyAttack : k == HEAL ? o -> o.keyInventory : o -> o.keyJump;
	}

	private void set(TestInput in, int keys, int bit, Function<Options, KeyMapping> k) {
		if ((keys & bit) != 0 && (held & bit) == 0) in.holdKey(k);
		if ((keys & bit) == 0 && (held & bit) != 0) in.releaseKey(k);
	}

	private void toward(Vector3f me, float x, float z) {
		mx = x - me.x;
		mz = z - me.z;
	}

	private int think(Minecraft mc) {
		Game g = Game.get();
		Figure me = g.hero.figure;
		boolean down = g.down() > 0;
		if (down && !wasDown) falls++;
		wasDown = down;
		if (down || !g.playing() || g.moment() != 0) return 0;
		sinceJump++;
		sinceUse++;
		sinceDash++;
		holding = me.holding ? holding + 1 : 0;
		if (holding == 1) heavy = Math.random() < (clumsy ? 0.45 : 0.85);
		mx = mz = 0;
		int keys = 0;
		still = last.distance(me.pos) < 0.12f ? still + 1 : 0;
		last.set(me.pos);

		// Who is closest, and who is about to jump?
		Foes.View near = null, threat = null, prey = null;
		int close = 0;
		for (Foes.View v : g.foes.all.values()) {
			float d = v.pos.distance(me.pos);
			if (near == null || d < near.pos.distance(me.pos)) near = v;
			if (d < 5) close++;
			if (d < (v.kind == Foe.BULL ? 17 : v.kind == Foe.SHELLBACK || v.kind == Foe.KITE ? 13 : 6.5f) && (v.state == Foe.WINDUP || v.state == Foe.ATTACK) && v.kind != Foe.LOBBER) threat = v;
			if (Foe.armoured(v.kind) && v.state != Foe.STUNNED && g.foes.all.size() > 1) continue;
			if (d < 60 && v.state != Foe.EMERGE && sees(g, v.pos) && (prey == null || d + (v.kind == Foe.LOBBER ? 0 : 0) < prey.pos.distance(me.pos))) prey = v;
		}
		boolean fighting = near != null && near.pos.distance(me.pos) < 60 || g.foes.boss != null && g.stage == 7;
		int bell = Math.min(2, g.stage / 2);
		Vector3f aim = null, home = g.stage >= 6 ? new Vector3f(Canyon.ARENA_X, 64, Canyon.centre(Canyon.ARENA_X)) : g.bellAt(bell);
		boolean climbing = g.stage == 2 && me.pos.x > 190 && (prey == null || prey.kind == Foe.LOBBER);

		if (fighting && !climbing) {
			if (prey != null) aim = new Vector3f(prey.pos);
			if (g.stage == 7 && g.foes.boss != null && close == 0) {
				int state = g.foes.boss.state();
				float best = 1e9f;
				if (state == Walker.KNEEL) aim = g.foes.sac(6);
				else if (state == Walker.FIGHT) for (int i = 0; i < 6; i++) {
					if ((g.foes.boss.sacs() >> i & 1) == 0) continue;
					float d = g.foes.sac(i).distance(me.pos);
					if (d < best) {
						best = d;
						aim = g.foes.sac(i);
					}
				}
			}
			// Circle, away from whoever is nearest, and never far from the middle of things.
			Vector3f from = near != null ? near.pos : home;
			float dx = me.pos.x - from.x, dz = me.pos.z - from.z, l = Math.max(0.1f, (float) Math.hypot(dx, dz));
			float out = near != null && l < 8 ? 1 : 0, side = turn;
			mx = dx / l * out - dz / l * side * 0.8f;
			mz = dz / l * out + dx / l * side * 0.8f;
			float roam = g.stage == 3 ? 4.5f : g.stage == 7 ? 24 : g.stage == 2 && me.pos.y > 64 ? 2 : 17;
			Vector3f centre = g.stage == 3 ? new Vector3f(238, 102, Canyon.centre(238) + 15) : g.stage % 2 == 1 ? home : null;
			if (centre != null) {
				float hx = centre.x - me.pos.x, hz = centre.z - me.pos.z, h = (float) Math.hypot(hx, hz);
				if (h > roam) {
					mx = hx / h;
					mz = hz / h;
				} else {
					mx += hx / roam * 0.9f;
					mz += hz / roam * 0.9f;
				}
			}
			if (still > 25 || Math.random() < 0.008) {
				turn = -turn;
				still = 0;
			}
			if (threat != null && sinceDash > 16 && Math.random() < (clumsy ? 0.035 : 0.55)) {
				keys |= DASH;
				sinceDash = 0;
				float tx = me.pos.x - threat.pos.x, tz = me.pos.z - threat.pos.z;
				mx = -tz * turn;
				mz = tx * turn;
				if (centre != null && mx * (centre.x - me.pos.x) + mz * (centre.z - me.pos.z) < 0) {
					mx = -mx;
					mz = -mz;
				}
			}
			if (slam == 0 && g.guide.knows("slam") && g.slamCooldown <= 0 && me.grounded && (close >= 3 || near != null && Foe.armoured(near.kind) && near.state != Foe.STUNNED && near.pos.distance(me.pos) < 7) && Math.random() < (clumsy ? 0.03 : 0.12)) slam = 1;
			if (slam > 0) {
				if (near != null && near.pos.distance(me.pos) > 2) toward(me.pos, near.pos.x, near.pos.z);
				look(mc, g, new Vector3f(me.pos).add(mx * 0.3f, -4, mz * 0.3f), 0.5f);
				int at = slam++;
				if (at > 26) slam = 0;
				return walk(mc) | (at == 1 || at == 9 ? JUMP : at == 15 ? DASH : 0);
			}
			if (g.guide.knows("pit") && g.soul() >= 50 && g.health() > 2 && g.holeCooldown <= 0 && g.foes.all.size() >= 4 && prey != null && prey.pos.distance(me.pos) > 5 && prey.pos.distance(me.pos) < 22 && faces(g, prey.pos, 8)) keys |= HOLE;
			if (g.guide.knows("slow") && g.soul() >= 50 && g.slowUntil < g.clock && g.health() > 3 && (close >= 2 || g.stage == 7) && Math.random() < 0.02) keys |= SLOW;
			if (g.waveAhead() && me.grounded && (!clumsy || Math.random() < 0.15)) {
				keys |= JUMP;
				sinceJump = 0;
			}
			if (g.stage == 3 && me.pos.y < 99) return keys | rise(g, me);
		} else if (climbing) {
			return keys | climb(g, me);
		} else {
			Vector3f goal = switch (g.stage) {
				case 0, 4 -> new Vector3f(home).add(-13, 0, -7);
				case 1, 3, 5 -> new Vector3f(home).add(-3, 0, 0);
				case 2 -> new Vector3f(198, 62, Canyon.centre(198) - 13);
				case 6, 7 -> new Vector3f(Canyon.ARENA_X, 62, Canyon.centre(Canyon.ARENA_X));
				default -> new Vector3f(402, 66, Canyon.centre(402));
			};
			float far = (float) Math.hypot(goal.x - me.pos.x, goal.z - me.pos.z);
			if (g.stage == 3 && me.pos.y < 99) return rise(g, me);
			if (far > 3) toward(me.pos, goal.x, goal.z);
			// Follow the bends of the canyon on long stretches.
			float way = Math.signum(goal.x - me.pos.x) * 12;
			if (Math.abs(goal.x - me.pos.x) > 30) toward(me.pos, me.pos.x + way, Canyon.centre(me.pos.x + way) + 6);
			if (still > 12 && far > 3) {
				keys |= JUMP;
				sinceJump = 0;
				still = 0;
			}
			if ((g.stage == 0 || g.stage == 4) && far < 5) aim = home;
			else {
				Vector3f ahead = new Vector3f(me.pos).add(mx, 1.2f, mz);
				look(mc, g, ahead, 0.25f);
			}
		}

		if (aim != null) {
			if (me.holding) {
				look(mc, g, aim, clumsy ? 0.16f : 0.42f);
				boolean on = holding > (clumsy ? 20 : 7) && faces(g, aim, 2.2f);
				// Wind up and let go once it is ready and on target; a quick click otherwise.
				if (heavy) keys |= g.charge >= 1 && on ? 0 : HOLD_ATTACK;
				else if (on) keys |= ATTACK;
			} else {
				keys |= fetch(mc, g, me, aim);
			}
		}
		// A quiet moment, or nobody close: patch up.
		if (!me.holding && g.soul() >= 50 && g.health() < (fighting ? 4 : g.mostHealth()) && me.grounded && threat == null && (near == null || near.pos.distance(me.pos) > (clumsy ? 7 : 9))) return HEAL;
		return keys | walk(mc);
	}

	/** Something flying this way gets caught. Otherwise it is off to the nearest loose stone, preferably one on the way to what it is for. */
	private int fetch(Minecraft mc, Game g, Figure me, Vector3f target) {
		Rocks.Rock best = null;
		float score = 1e9f;
		for (Rocks.Rock r : g.rocks.all) {
			float d = r.pos.distance(me.pos);
			boolean coming = r.state == Rocks.FLYING && r.owner == Rocks.HOSTILE && d < 14;
			if (!coming && (r.state != Rocks.REST || d > 45 || Math.abs(r.pos.y - me.pos.y) > (g.stage == 3 || me.pos.y > 100 ? 3 : 7))) continue;
			float s = coming ? clumsy ? d + 8 : 0 : d + 0.15f * r.pos.distance(target) + (d > 6 && !sees(g, r.pos) ? 15 : 0);
			if (s < score) {
				score = s;
				best = r;
			}
		}
		if (best == null) return 0;
		look(mc, g, best.pos, 0.5f);
		float d = best.pos.distance(me.pos);
		if (d > 9) {
			toward(me.pos, best.pos.x, best.pos.z);
			if (still > 12) {
				still = 0;
				return JUMP;
			}
		} else if (sinceUse > (clumsy ? 12 : 5) && faces(g, best.pos, 6)) {
			sinceUse = 0;
			return USE;
		}
		return 0;
	}

	/** Up the stacks with double jumps, gliding the last bit. */
	private int climb(Game g, Figure me) {
		Minecraft mc = Minecraft.getInstance();
		int n = Canyon.STEPS.length;
		Vector3f pillar = new Vector3f(238, 102, Canyon.centre(238) + 15);
		if (me.pos.y > 100 && Math.hypot(me.pos.x - pillar.x, me.pos.z - pillar.z) < 9) { // there
			Vector3f bell = g.bellAt(1);
			if (me.holding) {
				look(mc, g, bell, 0.4f);
				return holding > 7 && faces(g, bell, 3) ? ATTACK : 0;
			}
			if (Math.hypot(me.pos.x - bell.x, me.pos.z - bell.z) < 5) {
				toward(me.pos, 2 * me.pos.x - bell.x, 2 * me.pos.z - bell.z);
				look(mc, g, bell, 0.4f);
				return walk(mc);
			}
			mx = mz = 0;
			return fetch(mc, g, me, bell) | walk(mc);
		}
		if (me.grounded) {
			step = -1;
			for (int i = 0; i < n; i++) {
				float[] s = Canyon.STEPS[i];
				if (Math.abs(me.pos.y - s[2]) < 1.5f && Math.hypot(me.pos.x - s[0], me.pos.z - Canyon.centre(s[0]) - s[1]) < s[3] + 1.5f) step = i;
			}
		}
		Vector3f to = step + 1 < n ? new Vector3f(Canyon.STEPS[step + 1][0], Canyon.STEPS[step + 1][2], Canyon.centre(Canyon.STEPS[step + 1][0]) + Canyon.STEPS[step + 1][1]) : pillar;
		float d = (float) Math.hypot(to.x - me.pos.x, to.z - me.pos.z), reach = step + 1 < n ? Canyon.STEPS[step + 1][3] : 9;
		look(mc, g, new Vector3f(to).add(0, 1, 0), 0.35f);
		if (d > 1.2f) toward(me.pos, to.x, to.z);
		// Ten seconds without getting anywhere: go round, as anyone would.
		if (me.pos.distance(mark) > 3) {
			mark.set(me.pos);
			sinceMark = 0;
		} else if (++sinceMark > 200) {
			if (sinceMark == 201) System.out.printf("[journey] no way through at %s, going round%n", me.pos);
			float a = sinceMark / 40 * 1.9f;
			toward(me.pos, me.pos.x + (float) Math.cos(a), me.pos.z + (float) Math.sin(a));
		}
		int keys = walk(mc);
		if (me.grounded) {
			if (d < reach + 4.2f && sinceJump > 6 && me.speed() > 3 || still > 10) {
				keys |= HOLD_JUMP;
				sinceJump = 0;
				still = 0;
			}
		} else if (sinceJump > 60) sinceJump = 0; // slipped off an edge
		else if (sinceJump < 10 && me.vel.y > 1.2f) keys |= HOLD_JUMP;
		else if (sinceJump < 38) sinceJump = 38; // let go for a moment, then jump again and glide
		else if (sinceJump > 39) keys |= HOLD_JUMP;
		return keys;
	}

	/** Back up to the second bell on the wind. */
	private int rise(Game g, Figure me) {
		Minecraft mc = Minecraft.getInstance();
		Vector3f to = me.pos.y > 104 ? new Vector3f(236, 103, Canyon.centre(238) + 15) : new Vector3f(Canyon.DRAUGHT_X, me.pos.y, Canyon.draughtZ());
		look(mc, g, new Vector3f(to).add(0, 1, 0), 0.4f);
		float d = (float) Math.hypot(to.x - me.pos.x, to.z - me.pos.z);
		if (d > 2) toward(me.pos, to.x, to.z);
		int keys = walk(mc);
		if (me.grounded && d < 6) {
			keys |= JUMP;
			sinceJump = 0;
		} else if (!me.grounded && sinceJump > 3) keys |= HOLD_JUMP;
		else if (still > 12) {
			still = 0;
			keys |= JUMP;
		}
		return keys;
	}

	/** Keys that move along mx, mz from where the camera points. */
	private int walk(Minecraft mc) {
		float l = (float) Math.hypot(mx, mz);
		if (l < 0.05f) return 0;
		float h = -(float) Math.toRadians(mc.player.getYRot()), s = (float) Math.sin(h), c = (float) Math.cos(h);
		float f = (mx * s + mz * c) / l, r = (-mx * c + mz * s) / l;
		return (f > 0.38f ? FORWARD : f < -0.38f ? BACK : 0) | (r > 0.38f ? RIGHT : r < -0.38f ? LEFT : 0);
	}

	private void look(Minecraft mc, Game g, Vector3f at, float rate) {
		look.set(at).sub(g.scene.camera).normalize();
		float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z)), pitch = (float) Math.toDegrees(-Math.asin(look.y));
		float dy = (float) Math.IEEEremainder(yaw - mc.player.getYRot(), 360);
		mc.player.setYRot(mc.player.getYRot() + Math.clamp(dy * rate, -28, 28));
		mc.player.setXRot(mc.player.getXRot() + Math.clamp((pitch - mc.player.getXRot()) * rate, -20, 20));
	}

	private static boolean sees(Game g, Vector3f at) {
		Vector3f d = new Vector3f(at).sub(g.scene.camera);
		float l = d.length();
		d.div(l);
		return g.canyon.raycast(g.scene.camera.x, g.scene.camera.y, g.scene.camera.z, d.x, d.y, d.z, l - 1.5f) > l - 1.6f;
	}

	private static boolean faces(Game g, Vector3f at, float degrees) {
		Vector3f d = new Vector3f(at).sub(g.scene.camera);
		return Math.toDegrees(d.angle(g.scene.forward)) < degrees + 40 / Math.max(6, d.length());
	}
}
