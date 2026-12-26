package bellbreaker;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Consumer;
import org.joml.Vector3f;
import bellbreaker.world.Canyon;

/** The fights: who turns up, when, and who is still standing. Runs on the server, twenty times a second. */
public final class Story implements Walker.World {
	static final int HEALTH = 5;
	static final float DOWN_TIME = 4;
	private static final int C = Foe.CRAWLER, L = Foe.LOBBER, S = Foe.SHELLBACK, K = Foe.KITE, B = Foe.BURSTER;
	/** For each bell, what each wave brings: crawlers, lobbers, shellbacks, kites, bursters, bulls. */
	private static final int[][][] WAVES = {
		{{4, 0, 0, 0, 0, 0}, {6, 1, 0, 0, 1, 0}, {6, 0, 0, 2, 0, 0}, {8, 3, 0, 0, 2, 0}, {10, 2, 0, 2, 2, 0}},
		{{6, 1, 0, 2, 0, 0}, {7, 2, 0, 0, 3, 0}, {5, 2, 0, 5, 0, 0}, {8, 4, 0, 1, 3, 0}, {10, 3, 0, 4, 3, 0}},
		{{6, 0, 1, 0, 2, 0}, {6, 2, 1, 3, 0, 0}, {8, 2, 2, 0, 4, 0}, {8, 3, 2, 3, 2, 0}, {5, 1, 0, 2, 3, 1}}};

	/** Creatures met on the way: the stage, how far along the canyon someone has to be, and kind, x and distance from the centre line for each. */
	private record Pack(int stage, float trigger, float[][] foes) {}

	private static final Pack[] PACKS = {
		new Pack(0, 42, new float[][] {{C, 66, -9}, {C, 70, 6}}),
		new Pack(0, 74, new float[][] {{C, 96, 12}, {C, 99, -8}, {C, 102, 2}, {C, 104, 14}, {B, 100, -3}, {L, 106, -10}}),
		new Pack(2, 136, new float[][] {{C, 162, -14}, {C, 164, 10}, {C, 170, 0}, {K, 172, 4}, {K, 176, -8}, {L, 176, 9}}),
		new Pack(2, 178, new float[][] {{L, 221, -13}, {C, 200, 12}, {B, 204, -2}, {C, 208, 8}}),
		new Pack(2, 217, new float[][] {{L, 241, -6}, {L, 258, 10}, {K, 246, 2}}),
		new Pack(2, 150, new float[][] {{C, 184, 8}, {C, 186, -10}, {B, 190, 2}, {B, 192, 6}, {L, 192, 14}}),
		new Pack(4, 250, new float[][] {{S, 280, 0}, {C, 276, 12}, {C, 278, -12}}),
		new Pack(4, 272, new float[][] {{L, 298, -14}, {S, 294, 0}, {B, 292, 14}, {B, 296, -8}, {K, 290, 6}, {K, 296, 2}, {L, 300, 16}}),
		new Pack(6, 318, new float[][] {{S, 338, 6}, {S, 342, -10}, {L, 350, 0}, {L, 346, 16}, {C, 336, -4}, {B, 334, 12}, {B, 340, 2}, {K, 344, 10}, {K, 340, -6}})};

	static final class Player {
		final Vector3f pos = new Vector3f(), vel = new Vector3f();
		int health = HEALTH;
		float down, safe, help, sinceHurt = 99;
		boolean placed;
	}

	private final Canyon canyon;
	private final Consumer<Net.Act> tell;
	private final Consumer<Integer> advance;
	private final Random random = new Random();
	final Map<Integer, Player> players = new HashMap<>();
	final List<Foe> foes = new ArrayList<>();
	private final List<Integer> queue = new ArrayList<>();
	private final List<float[]> holes = new ArrayList<>(); // xyz, age
	private final boolean[] met = new boolean[PACKS.length];
	private int lastPack = -1, nextId = 1, nextShot, wave, stage;
	private float pause, spawnIn, wiped;
	Walker walker;

	Story(Canyon canyon, int stage, Consumer<Net.Act> tell, Consumer<Integer> advance) {
		this.canyon = canyon;
		this.stage = stage;
		this.tell = tell;
		this.advance = advance;
	}

	/** Every third lost piece is worth another mark of health. */
	void found(int bits) {
		int now = HEALTH + Integer.bitCount(bits) / 3;
		if (now > most) for (Player p : players.values()) if (p.down <= 0) p.health = Math.min(now, p.health + now - most);
		most = now;
	}

	private int most = HEALTH, falls;
	/** Times the journey has been finished before. Each one makes the next harder. */
	int round;

	int takeFalls() {
		int n = falls;
		falls = 0;
		return n;
	}

	void setStage(int s) {
		stage = s;
		wave = 0;
		pause = s == 7 ? 0.8f : Moments.opening(s) + 0.6f;
		if (s == 0) ease = Math.max(-2, -0.9f * round);
		queue.clear();
		walker = null;
		// Whatever was left behind on the way drops when the bell sounds.
		while (!foes.isEmpty()) kill(foes.getFirst(), 0, 0, 0);
		if (s == 0) Arrays.fill(met, false);
		for (Player p : players.values()) if (p.down <= 0) p.health = most;
	}

	/** What is left of the current fight, for the tests. */
	int left() {
		return foes.size() + queue.size();
	}

	private int crowd() {
		return Math.max(1, players.size());
	}

	private Vector3f nearest(Vector3f at, float within) {
		Vector3f best = null;
		float d = within * within;
		for (Player p : players.values()) {
			if (p.down > 0 || !p.placed) continue;
			float e = p.pos.distanceSquared(at);
			if (e < d) {
				d = e;
				best = p.pos;
			}
		}
		return best;
	}

	// --- things people do ---

	void hurt(int id, int amount) {
		Player p = players.get(id);
		if (p == null || p.down > 0 || p.safe > 0) return;
		p.health -= Math.clamp(amount, 1, 2);
		p.safe = 1;
		p.sinceHurt = 0;
		if (p.health <= 0) {
			p.health = 0;
			// Long enough for a friend to get there, if there is one.
			p.down = crowd() > 1 ? 9 : DOWN_TIME;
			p.help = 0;
			falls++;
			clean = false;
			lean(0.8f / crowd());
		}
	}

	/** heavy: one of their own stones coming back. Shields do not stop it, and whatever stands close by feels it too. */
	void hit(int id, Vector3f v, boolean heavy, int by) {
		Foe f = find(id);
		if (f == null || v.length() < 7) return;
		if (heavy) {
			for (Foe o : List.copyOf(foes)) {
				if (o != f && o.pos.distance(f.pos) > 4) continue;
				o.health -= 3;
				if (o.health <= 0) {
					kill(o, v.x, v.y + 5, v.z);
					if (o == f) mend(by);
				}
				else o.stun(3);
			}
			return;
		}
		boolean hard = v.length() > HARD;
		if (Foe.armoured(f.kind)) {
			float facing = (v.x * (float) Math.sin(f.yaw) + v.z * (float) Math.cos(f.yaw)) / Math.max(1, v.length());
			if (f.state != Foe.STUNNED && facing < 0.25f) { // straight into the shield
				if (hard) f.stun(1.7f);
				return;
			}
			f.health -= hard ? 4 : 2;
		} else f.health--;
		if (f.health <= 0) kill(f, v.x, v.y, v.z);
		else f.stun(0.7f);
	}

	/** A stone thrown with full weight behind it flies faster than this. */
	public static final float HARD = 60;

	private void mend(int player) {
		Player p = players.get(player);
		if (p != null && p.down <= 0) p.health = Math.min(most, p.health + 1);
	}

	void sac(int part) {
		if (walker == null) return;
		int r = walker.hit(part);
		if (r > 0) tell.accept(new Net.Act(-1, Net.Act.BURST, part, r, 0, 0, 0, 0, 0));
	}

	void slam(Vector3f at, float power) {
		boolean full = power > 0.5f && stage >= 6;
		float reach = full ? 10 : 6.5f;
		for (Foe f : List.copyOf(foes)) {
			float d = f.pos.distance(at);
			if (d > reach || Math.abs(f.pos.y - at.y) > 4) continue;
			Vector3f away = new Vector3f(f.pos).sub(at);
			away.y = 0;
			if (away.lengthSquared() < 0.01f) away.x = 1;
			away.normalize(full ? 9 : 11);
			if (Foe.armoured(f.kind)) {
				if (full) f.health--;
				f.stun(full ? 4.5f : 1.4f);
			} else if (full) f.health -= 2;
			else f.stun(1.3f);
			if (f.health <= 0) kill(f, away.x, 7, away.z);
			else if (!Foe.armoured(f.kind)) f.fling(away.x, 5.5f, away.z, 0.5f);
		}
	}

	void hole(Vector3f at) {
		holes.add(new float[] {at.x, at.y, at.z, 0});
	}

	private Foe find(int id) {
		for (Foe f : foes) if (f.id == id) return f;
		return null;
	}

	private void kill(Foe f, float vx, float vy, float vz) {
		foes.remove(f);
		tell.accept(new Net.Act(-1, Net.Act.KILLED, f.id, f.pos.x, f.pos.y, f.pos.z, vx, vy, vz));
		if (f.kind == B) blast(f.pos);
	}

	/** Bursters take whatever is near with them, including each other. */
	private void blast(Vector3f at) {
		tell.accept(new Net.Act(-1, Net.Act.BLAST, 0, at.x, at.y, at.z, 0, 0, 0));
		for (Foe f : List.copyOf(foes)) {
			Vector3f away = new Vector3f(f.pos).sub(at);
			if (!foes.contains(f) || away.length() > 5.2f) continue;
			f.health -= 2;
			away.normalize(9);
			if (f.health <= 0) kill(f, away.x, 8, away.z);
			else f.stun(2.6f);
		}
	}

	// --- each tick ---

	void tick(float dt, boolean slowed) {
		float worldDt = dt * (slowed ? 0.24f : 1);
		boolean standing = false;
		for (var e : players.entrySet()) {
			Player p = e.getValue();
			p.safe -= dt;
			p.sinceHurt += dt;
			if (p.down > 0) {
				p.down -= dt;
				boolean helped = false;
				for (Player o : players.values()) helped |= o != p && o.down <= 0 && o.placed && o.pos.distance(p.pos) < 3.2f;
				p.help = helped ? p.help + dt : 0;
				if (p.help > 1.5f) { // a friend got them up, right where they fell
					p.down = 0;
					p.health = 3;
					p.safe = 2;
					tell.accept(new Net.Act(-1, Net.Act.RETURN, e.getKey(), p.pos.x, p.pos.y, p.pos.z, 1, 0, 0));
				} else if (p.down <= 0) {
					p.health = most;
					p.safe = 2;
					Vector3f c = canyon.checkpoint(stage);
					p.pos.set(c);
					tell.accept(new Net.Act(-1, Net.Act.RETURN, e.getKey(), c.x, c.y, c.z, 0, 0, 0));
				}
			} else {
				standing = true;
				// A quiet spell heals one mark every few seconds.
				if (p.health < most && p.sinceHurt > 8 - 1.4f * ease) {
					p.health++;
					p.sinceHurt -= 3.5f;
				}
			}
		}
		if (!standing && !players.isEmpty()) {
			if (wiped <= 0) {
				regroup();
				for (Player p : players.values()) p.down = Math.min(p.down, DOWN_TIME);
			}
			wiped = 1;
			return;
		}
		wiped = 0;
		pull(worldDt);
		if (stage % 2 == 0) travel();
		else if (stage < 7) fight(worldDt);
		else boss(worldDt);
		int attackers = 0;
		for (Foe f : foes) if (f.kind == C && (f.state == Foe.WINDUP || f.state == Foe.ATTACK)) attackers++;
		for (Foe f : List.copyOf(foes)) {
			if (f.pos.y < 40) {
				kill(f, 0, 0, 0);
				continue;
			}
			attackers += think(f, worldDt, attackers);
		}
	}

	/** Everyone went down: the fight starts again from the wave they had reached. */
	private void regroup() {
		lean(0.5f);
		foes.clear();
		queue.clear();
		pause = DOWN_TIME + 3;
		if (stage % 2 == 0 && lastPack >= 0) met[lastPack] = false;
		else if (stage < 7) wave = Math.max(0, wave - 1);
		if (walker != null) {
			int phase = walker.phase;
			walker = null;
			if (phase <= 3) resume = phase;
		}
	}

	private int resume = 1;

	/** Above zero after people have gone down, below it after a clean fight. Everything about the fights leans on it. */
	private float ease;
	private boolean clean = true;

	private void lean(float by) {
		ease = Math.clamp(ease + by, -2, 2.5f);
	}

	private int turns() {
		return Math.max(crowd(), Math.round(1 + crowd() + (stage < 7 ? stage / 2 : 1) - 0.6f * ease));
	}

	private void travel() {
		if (stage == 6) {
			for (Player p : players.values()) {
				if (p.down <= 0 && p.pos.x > Canyon.ARENA_X - 28 && calm(p.pos, false)) {
					resume = 1;
					advance.accept(7);
					return;
				}
			}
		}
		for (int i = 0; i < PACKS.length; i++) {
			Pack k = PACKS[i];
			if (met[i] || k.stage != stage) continue;
			boolean here = false;
			for (Player p : players.values()) here |= p.placed && p.down <= 0 && p.pos.x > k.trigger;
			if (!here) continue;
			met[i] = true;
			lastPack = i;
			for (float[] f : k.foes) {
				float z = Canyon.centre(f[1]) + f[2], y = canyon.ground(f[1], 110, z);
				if (y > 104) y = canyon.ground(f[1], 76, z);
				spawn((int) f[0], new Vector3f(f[1], y + (f[0] == K ? 15 : Foe.height((int) f[0])), z));
			}
			for (int n = 1; n < crowd(); n++) spawn(C, new Vector3f(k.foes[0][1], canyon.ground(k.foes[0][1], 80, Canyon.centre(k.foes[0][1]) + n * 3) + 0.4f, Canyon.centre(k.foes[0][1]) + n * 3));
			return;
		}
	}

	private void fight(float dt) {
		int bell = stage / 2;
		if (queue.isEmpty() && foes.isEmpty()) {
			pause -= dt;
			if (pause > 0) return;
			if (wave >= WAVES[bell].length) {
				lean(clean ? -0.7f : 0);
				clean = true;
				advance.accept(stage + 1);
				return;
			}
			int[] w = WAVES[bell][wave++];
			for (int kind = 0; kind < w.length; kind++) {
				int count = kind == C ? Math.round(w[0] * (0.5f + 0.5f * crowd()) * (1 - 0.1f * ease)) : w[kind] == 0 ? 0 : w[kind] + (crowd() + (kind == K || kind == B ? round : 0)) / 2;
				for (int i = 0; i < count; i++) queue.add(kind);
			}
			java.util.Collections.shuffle(queue, random);
			pause = 4;
			spawnIn = 0;
		}
		spawnIn -= dt;
		if (!queue.isEmpty() && spawnIn < 0 && foes.size() < 5 + stage + 2 * crowd()) {
			spawnIn = 0.7f;
			int kind = queue.removeLast();
			Vector3f at = door(bell, kind);
			if (at == null) queue.addFirst(kind);
			else spawn(kind, at);
		}
	}

	private Foe spawn(int kind, Vector3f at) {
		Foe f = new Foe(nextId++, kind, at);
		if (kind == Foe.BULL) f.health += 5 * (crowd() - 1) + 3 * round;
		Vector3f look = nearest(at, 200);
		if (look != null) f.yaw = (float) Math.atan2(look.x - at.x, look.z - at.z);
		foes.add(f);
		return f;
	}

	/** Somewhere sensible for a creature to appear: out of the walls for climbers, on open ground for the rest. */
	private Vector3f door(int bell, int kind) {
		Vector3f c = canyon.bell(bell), n = new Vector3f();
		if (kind == K) {
			for (int tries = 0; tries < 20; tries++) {
				float a = random.nextFloat() * 6.283f;
				Vector3f at = new Vector3f(c.x + 24 * (float) Math.cos(a), c.y + 17 + 5 * random.nextFloat(), c.z + 24 * (float) Math.sin(a));
				if (canyon.density(at.x, at.y, at.z) < -3) return at;
			}
			return new Vector3f(c).add(0, 22, 0);
		}
		if (bell == 1 && kind == L) {
			for (float[] s : Canyon.PERCHES) {
				Vector3f at = new Vector3f(s[0], 0, Canyon.centre(s[0]) + s[1]);
				at.y = canyon.ground(at.x, s[2] + 5, at.z) + Foe.height(kind);
				boolean free = true;
				for (Foe f : foes) free &= f.pos.distance(at) > 4;
				if (free) return at;
			}
			return null; // wait for one to come free
		}
		for (int tries = 0; tries < 60; tries++) {
			float a = random.nextFloat() * 6.283f, dx = (float) Math.cos(a), dz = (float) Math.sin(a);
			if (bell == 1) { // up the sides of the pillar
				for (float r = 20; r > 3; r -= 0.4f) {
					float x = c.x + dx * r, y = c.y - 9 - 5 * a / 6.283f, z = Canyon.centre(238) + 15 + dz * r;
					if (canyon.density(x, y, z) > -0.4f) return new Vector3f(x, y, z);
				}
			} else if (kind == C || kind == B) {
				float t = canyon.raycast(c.x, c.y + 6, c.z, dx, 0.12f, dz, 60);
				if (t > 16 && t < 48) return new Vector3f(c.x + dx * (t - 0.3f), c.y + 6 + 0.12f * t, c.z + dz * (t - 0.3f));
			} else {
				float r = kind == L ? 20 + 12 * random.nextFloat() : 24, x = c.x + dx * r, z = c.z + dz * r, y = canyon.ground(x, c.y + 9, z);
				canyon.normal(x, y, z, n);
				if (n.y < 0.75f || Math.abs(y - c.y) > 7 || y < Canyon.WATER - 0.3f) continue;
				if (canyon.density(x, y + 2.5f, z) > -0.5f) continue;
				return new Vector3f(x, y + Foe.height(kind), z);
			}
		}
		return new Vector3f(c).add(8, 3, 0);
	}

	private void boss(float dt) {
		if (walker == null) {
			pause -= dt;
			if (pause > 0) return;
			walker = new Walker(canyon, crowd());
			walker.phase = resume;
		}
		List<Vector3f> up = new ArrayList<>();
		for (Player p : players.values()) if (p.down <= 0 && p.placed) up.add(p.pos);
		walker.mercy = Math.max(0, ease);
		if (!up.isEmpty() && walker.tick(dt, up, this)) advance.accept(8);
	}

	@Override
	public void stomp(Vector3f at) {
		tell.accept(new Net.Act(-1, Net.Act.STOMP, 0, at.x, at.y, at.z, 0, 0, 0));
	}

	@Override
	public void drop(Vector3f at) {
		if (foes.size() < Math.round(4 - 0.7f * ease) + crowd()) spawn(C, at).go(Foe.MOVE, 0);
	}

	@Override
	public void lob(Vector3f from, Vector3f at) {
		for (int i = -1; i <= 1; i++) spit(from, new Vector3f(at).add(i * 4.5f, 0, i * i * 3), 1.9f + 0.15f * i, 1.5f);
	}

	/** A stone in the air, timed to land where asked. Gravity matches the stones people throw. */
	private void spit(Vector3f from, Vector3f at, float time, float size) {
		Vector3f v = new Vector3f(at).sub(from).div(time);
		v.y += 7.5f * time;
		tell.accept(new Net.Act(-1, Net.Act.SPIT, nextShot++ % 32 + (size > 1.2f ? 32 : 0), from.x, from.y, from.z, v.x, v.y, v.z));
	}

	private void pull(float dt) {
		for (int i = holes.size() - 1; i >= 0; i--) {
			float[] h = holes.get(i);
			h[3] += dt;
			Vector3f at = new Vector3f(h[0], h[1], h[2]);
			boolean over = h[3] > 4.6f;
			for (Foe f : List.copyOf(foes)) {
				Vector3f to = new Vector3f(at).sub(f.pos);
				float d = to.length();
				if (d > (over ? 6 : 15)) continue;
				if (over) {
					f.health -= 3;
					if (f.health <= 0) kill(f, -to.x * 3, 9, -to.z * 3);
					else f.fling(-to.x * 2, 7, -to.z * 2, 0.4f);
					continue;
				}
				to.div(Math.max(d, 0.4f));
				float a = 230 / (d + 3) * (Foe.armoured(f.kind) ? 0.55f : 1);
				f.vel.fma(a * dt, to).add(-to.z * a * 0.35f * dt, 14 * dt, to.x * a * 0.35f * dt);
				f.vel.mul((float) Math.exp(-dt * 2));
				f.flung = Math.max(f.flung, 0.15f);
				f.stun(Foe.armoured(f.kind) ? 3 : 1);
				if (d < 1.5f && !Foe.armoured(f.kind)) kill(f, 0, 0, 0);
			}
			if (over) holes.remove(i);
		}
	}

	/** Returns 1 if the creature has just begun an attack. */
	private int think(Foe f, float dt, int attackers) {
		f.timer -= dt;
		if (f.flung > 0) {
			f.flung -= dt;
			f.tumble(canyon, dt);
			return 0;
		}
		if (f.state == Foe.EMERGE) {
			if (f.timer < 0) f.go(Foe.MOVE, f.kind == L ? 1 + random.nextFloat() * 1.5f : 0.4f);
			return 0;
		}
		if (f.state == Foe.STUNNED) {
			f.tumble(canyon, dt);
			if (f.timer < 0) f.go(Foe.MOVE, 0.5f);
			return 0;
		}
		Vector3f prey = nearest(f.pos, stage % 2 == 1 ? 160 : 75);
		if (prey == null) return 0;
		Vector3f chest = new Vector3f(prey).add(0, 1, 0);
		float d = chest.distance(f.pos);
		// Anything that has lost touch comes back by another way.
		boolean fell = stage == 3 && f.kind != K && f.pos.y < canyon.bell(1).y - 16;
		f.lost = fell || f.kind != L && f.kind != K && d > (Foe.armoured(f.kind) ? 26 : 17) || d > 70 ? f.lost + dt : Math.max(0, f.lost - dt);
		if (f.lost > 9 && stage % 2 == 1 && stage < 7) {
			Vector3f again = door(stage / 2, f.kind);
			if (again == null) return 0; // its place is taken: wait for it
			f.pos.set(again);
			f.vel.zero();
			f.lost = 0;
			f.go(Foe.EMERGE, 0.9f);
			return 0;
		}
		return switch (f.kind) {
			case C -> crawler(f, dt, chest, d, attackers);
			case L -> lobber(f, dt, prey, d);
			case K -> kite(f, dt, chest, d);
			case B -> burster(f, dt, chest, d);
			default -> shellback(f, dt, prey, d);
		};
	}

	private int crawler(Foe f, float dt, Vector3f prey, float d, int attackers) {
		switch (f.state) {
			case Foe.MOVE -> {
				Vector3f goal = new Vector3f(prey);
				boolean turn = attackers < turns();
				if (!turn && d < 9) { // wait in a loose circle
					float a = (float) Math.atan2(f.pos.z - prey.z, f.pos.x - prey.x) + 0.5f * Math.signum(f.turnBias);
					goal.add((float) Math.cos(a) * 7.5f, -0.6f, (float) Math.sin(a) * 7.5f);
				}
				for (Foe o : foes) {
					if (o == f || o.kind != C) continue;
					float e = o.pos.distanceSquared(f.pos);
					if (e < 2.6f && e > 1e-3f) goal.fma(2.2f / e, new Vector3f(f.pos).sub(o.pos));
				}
				f.crawl(canyon, goal, (d > 16 ? 8.8f : 6.4f) + f.turnBias * 0.5f, dt);
				if (turn && d < 4.8f && f.timer < 0) {
					f.go(Foe.WINDUP, 0.55f + 0.06f * ease);
					return 1;
				}
			}
			case Foe.WINDUP -> {
				f.crawl(canyon, f.pos, 0, dt);
				f.face(prey, 9, dt);
				if (f.timer < 0) {
					Vector3f v = new Vector3f(prey).sub(f.pos);
					// Later ones have learned to jump where you are going.
					for (Player p : players.values()) if (p.pos.distanceSquared(prey.x, prey.y - 1, prey.z) < 0.01f) v.add(p.vel.x * lead(), 0, p.vel.z * lead());
					float l = Math.min(v.length(), 6.5f);
					v.normalize(l / 0.42f);
					f.vel.set(v.x, v.y + 4.4f, v.z);
					f.go(Foe.ATTACK, 0.95f);
				}
			}
			case Foe.ATTACK -> {
				f.vel.y -= 21 * dt;
				f.pos.fma(dt, f.vel);
				if (f.timer < 0 || f.timer < 0.7f && canyon.density(f.pos.x, f.pos.y, f.pos.z) > -0.35f) f.go(Foe.RECOVER, 1.1f);
			}
			default -> {
				f.crawl(canyon, f.pos, 0, dt);
				if (f.timer < 0) f.go(Foe.MOVE, (0.8f + 1.2f * random.nextFloat()) * (1 - 0.08f * Math.min(stage, 5)));
			}
		}
		return 0;
	}

	private float lead() {
		return Math.clamp(0.16f + 0.06f * Math.min(stage, 5) - 0.08f * ease, 0, 0.42f);
	}

	/** Bells stay quiet while something close by would hear. */
	boolean calm(Vector3f bell, boolean high) {
		for (Foe f : foes) if (f.pos.distance(bell) < 45 && !(high && f.pos.y < bell.y - 2)) return false;
		return true;
	}

	private int lobber(Foe f, float dt, Vector3f prey, float d) {
		f.trudge(canyon, 0, dt);
		f.face(prey, 2.5f, dt);
		if (f.state == Foe.MOVE && f.timer < 0 && d < 62) f.go(Foe.WINDUP, 0.95f);
		else if (f.state == Foe.WINDUP && f.timer < 0) {
			Vector3f from = new Vector3f((float) Math.sin(f.yaw) * 0.5f, 1.1f, (float) Math.cos(f.yaw) * 0.5f).add(f.pos);
			float time = Math.clamp(d / 17, 1, 2.3f);
			Vector3f at = new Vector3f(prey);
			for (Player p : players.values()) if (p.pos == prey) at.fma(time * 0.75f, new Vector3f(p.vel.x, 0, p.vel.z));
			spit(from, at.add(0, 0.5f, 0), time, 1);
			f.go(Foe.MOVE, 2.2f + 0.35f * ease + random.nextFloat() * 1.6f);
		}
		return 0;
	}

	/** Circles out of easy reach, stops dead, then comes straight down. */
	private int kite(Foe f, float dt, Vector3f prey, float d) {
		switch (f.state) {
			case Foe.MOVE -> {
				float side = f.turnBias < 0 ? -1 : 1, a = (float) Math.atan2(f.pos.z - prey.z, f.pos.x - prey.x) + 0.55f * side, r = 11.5f + 2 * f.turnBias;
				Vector3f to = new Vector3f(prey.x + (float) Math.cos(a) * r, prey.y + 8.5f + 2 * f.turnBias, prey.z + (float) Math.sin(a) * r).sub(f.pos);
				float l = to.length(), speed = l > 14 ? 15 : 9.5f;
				if (l > 0.1f) to.mul(speed / l);
				f.fly(canyon, to.x, to.y, to.z, 2.6f, dt);
				if (f.timer < 0 && d < 21 && canyon.density((f.pos.x + prey.x) / 2, (f.pos.y + prey.y) / 2, (f.pos.z + prey.z) / 2) < 0) f.go(Foe.WINDUP, 0.8f + 0.08f * ease);
			}
			case Foe.WINDUP -> {
				f.fly(canyon, 0, 1.5f, 0, 7, dt);
				f.face(prey, 9, dt);
				if (f.timer < 0) {
					Vector3f v = new Vector3f(prey).sub(f.pos);
					for (Player p : players.values()) if (p.pos.distanceSquared(prey.x, prey.y - 1, prey.z) < 0.01f) v.add(p.vel.x * lead(), 0, p.vel.z * lead());
					float l = v.length();
					f.vel.set(v.mul(21 / l));
					f.go(Foe.ATTACK, l / 21 + 0.22f);
				}
			}
			case Foe.ATTACK -> {
				f.pos.fma(dt, f.vel);
				if (canyon.density(f.pos.x, f.pos.y, f.pos.z) > -0.45f) f.stun(2.2f); // nose first into the ground
				else if (f.timer < 0) f.go(Foe.RECOVER, 0.9f);
			}
			default -> {
				f.fly(canyon, f.vel.x * 0.9f, 10, f.vel.z * 0.9f, 4, dt);
				if (f.timer < 0) f.go(Foe.MOVE, 1.8f + 2.4f * random.nextFloat() + 0.4f * ease);
			}
		}
		return 0;
	}

	/** Runs straight at people and goes off beside them. */
	private int burster(Foe f, float dt, Vector3f prey, float d) {
		if (f.state == Foe.WINDUP) {
			f.crawl(canyon, prey, 1.6f, dt);
			if (f.timer < 0) kill(f, 0, 3, 0);
			return 0;
		}
		f.crawl(canyon, prey, d > 16 ? 9 : 6.9f, dt);
		if (d < 3) f.go(Foe.WINDUP, 0.9f + 0.08f * ease);
		return 0;
	}

	private int shellback(Foe f, float dt, Vector3f prey, float d) {
		switch (f.state) {
			case Foe.MOVE -> {
				boolean aimed = f.face(prey, 1.25f, dt);
				if (!f.trudge(canyon, d > 4 ? f.kind == Foe.BULL ? 4.4f : 3.4f : 0, dt)) f.yaw += dt * 1.5f;
				if (aimed && d < (f.kind == Foe.BULL ? 24 : 15) && f.timer < 0 && Math.abs(prey.y - f.pos.y) < 4) f.go(Foe.WINDUP, 0.95f);
			}
			case Foe.WINDUP -> {
				f.trudge(canyon, 0, dt);
				if (f.timer > 0.35f) f.face(prey, 2.2f, dt);
				if (f.timer < 0) f.go(Foe.ATTACK, f.kind == Foe.BULL ? 1.7f : 1.35f);
			}
			case Foe.ATTACK -> {
				if (!f.trudge(canyon, 14.5f, dt)) f.stun(3.4f); // headlong into the rock
				// Once it is hurt the big one turns straight round and comes again.
				else if (f.timer < 0) f.go(f.kind == Foe.BULL && f.health < 9 && ++f.charges % 3 != 0 ? Foe.WINDUP : Foe.RECOVER, f.kind == Foe.BULL ? 0.75f : 1.3f);
			}
			default -> {
				f.trudge(canyon, 0, dt);
				if (f.timer < 0) f.go(Foe.MOVE, 1.8f);
			}
		}
		return 0;
	}

	Net.Creatures snapshot() {
		List<Net.FoeState> f = new ArrayList<>();
		for (Foe o : foes) f.add(new Net.FoeState(o.id, o.kind, o.state, o.pos.x, o.pos.y, o.pos.z, o.yaw));
		List<Net.Life> l = new ArrayList<>();
		players.forEach((id, p) -> l.add(new Net.Life(id, p.health, p.down)));
		return new Net.Creatures(f, l, walker == null ? null : walker.snapshot());
	}
}
