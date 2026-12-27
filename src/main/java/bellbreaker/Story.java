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
	private static final int C = Foe.CRAWLER, L = Foe.LOBBER, S = Foe.SHELLBACK, K = Foe.KITE, B = Foe.BURSTER, D = Foe.DELVER;
	/** For each bell, what each wave brings: crawlers, lobbers, shellbacks, kites, bursters, bulls, delvers. */
	private static final int[][][] WAVES = {
		{{6, 1, 0, 0, 0, 0, 0}, {5, 1, 0, 1, 2, 0, 0}, {6, 2, 0, 2, 1, 0, 0}, {7, 2, 1, 2, 3, 0, 0}},
		{{6, 1, 0, 2, 0, 0, 0}, {6, 2, 0, 1, 3, 0, 0}, {4, 2, 0, 5, 1, 0, 0}, {8, 2, 0, 3, 4, 0, 0}},
		{{6, 1, 1, 0, 1, 0, 1}, {5, 1, 1, 3, 2, 0, 1}, {6, 2, 2, 1, 3, 0, 2}, {5, 1, 0, 2, 3, 1, 1}}};

	/** Creatures met on the way: the stage, how far along the canyon someone has to be, and kind, x and distance from the centre line for each. */
	private record Pack(int stage, float trigger, float[][] foes) {}

	private static final Pack[] PACKS = {
		new Pack(0, 18, new float[][] {{C, 44, -8}, {C, 47, 5}, {C, 50, -2}}),
		new Pack(0, 48, new float[][] {{C, 68, -9}, {C, 71, 7}, {C, 74, 0}, {L, 80, 8}}),
		new Pack(0, 74, new float[][] {{C, 96, 12}, {C, 99, -8}, {C, 102, 2}, {C, 104, 14}, {B, 100, -3}, {L, 106, -10}}),
		new Pack(2, 136, new float[][] {{C, 162, -14}, {C, 164, 10}, {C, 170, 0}, {K, 172, 4}, {K, 176, -8}, {L, 176, 9}, {D, 178, -2}}),
		new Pack(2, 178, new float[][] {{L, 221, -13}, {C, 200, 12}, {B, 204, -2}, {C, 208, 8}}),
		new Pack(2, 217, new float[][] {{L, 241, -6}, {L, 258, 10}, {K, 246, 2}}),
		new Pack(2, 150, new float[][] {{C, 184, 8}, {C, 186, -10}, {B, 190, 2}, {B, 192, 6}, {L, 192, 14}}),
		new Pack(4, 250, new float[][] {{S, 280, 0}, {C, 276, 12}, {C, 278, -12}, {D, 284, 6}}),
		new Pack(4, 272, new float[][] {{L, 298, -14}, {S, 294, 0}, {B, 292, 14}, {B, 296, -8}, {K, 290, 6}, {K, 296, 2}, {L, 300, 16}}),
		new Pack(6, 318, new float[][] {{S, 338, 6}, {S, 342, -10}, {L, 350, 0}, {L, 346, 16}, {C, 336, -4}, {B, 334, 12}, {B, 340, 2}, {K, 344, 10}, {K, 340, -6}, {D, 336, 4}, {D, 344, -8}})};

	static final class Player {
		final Vector3f pos = new Vector3f(), vel = new Vector3f();
		int health = HEALTH;
		float down, safe, help, soul;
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
	/** How far along the last group of stragglers came, and how many there have been since the last bell. */
	private float strayAt;
	private int lastPack = -1, nextId = 1, nextShot, wave, stage;
	private float pause, spawnIn, wiped, age, stonesIn;
	/** How far into the scene of a bell that has just been rung. Its first creatures come out while it plays. */
	private float rung;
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
	/** One more mark of health for every time the last fight was lost. */
	private int grace;

	private int most() {
		return most + (stage == 7 ? grace : 0);
	}

	int takeFalls() {
		int n = falls;
		falls = 0;
		return n;
	}

	void setStage(int s) {
		stage = s;
		wave = 0;
		age = stonesIn = rung = 0;
		strayAt = s < 2 ? 30 : s < 6 ? Canyon.BELLS[s / 2 - 1][0] + 14 : 322;
		pause = s == 7 ? 0.8f : Moments.opening(s) + 0.6f;
		if (s == 0) ease = 0;
		grace = 0;
		queue.clear();
		walker = null;
		// Whatever was left behind on the way drops when the bell sounds.
		while (!foes.isEmpty()) kill(foes.getFirst(), 0, 0, 0);
		if (s == 0) Arrays.fill(met, false);
		// A bell that rings makes everybody whole. Otherwise wounds stay until somebody spends souls on them.
		if (s == 0 || s % 2 == 1) for (Player p : players.values()) if (p.down <= 0) p.health = most();
	}

	/** What is left of the current fight, for the tests. */
	int left() {
		return foes.size() + queue.size();
	}

	/** Which wave this is, out of how many, or 0 when nobody is keeping count. */
	private int waves() {
		return stage % 2 == 1 && stage < 7 ? WAVES[stage / 2].length : 0;
	}

	/** Stones shaken loose from the rim. They come down near people, so there is always something to throw. */
	private void stones(int count) {
		List<Player> up = new ArrayList<>();
		for (Player p : players.values()) if (p.down <= 0 && p.placed) up.add(p);
		if (up.isEmpty()) return;
		Vector3f n = new Vector3f();
		for (int i = 0; i < count; i++) {
			Vector3f near = up.get(i % up.size()).pos;
			boolean pillar = stage == 3;
			if (pillar) near = canyon.bell(1);
			for (int tries = 0; tries < 12; tries++) {
				float a = random.nextFloat() * 6.283f, r = pillar ? 2.5f + 3.5f * random.nextFloat() : 4 + 8 * random.nextFloat();
				float x = near.x + r * (float) Math.cos(a), z = near.z + r * (float) Math.sin(a), y = canyon.ground(x, near.y + 5, z);
				canyon.normal(x, y, z, n);
				if (n.y < 0.75f || Math.abs(y - near.y) > 5 || y < Canyon.WATER - 0.4f || canyon.density(x, y + 12, z) > -0.5f) continue;
				tell.accept(new Net.Act(-1, Net.Act.DROP, nextStone++ % 64, x, y, z, 22 + 10 * random.nextFloat(), 0, 0));
				break;
			}
		}
	}

	private int nextStone;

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
		credit = by;
		worth = heavy ? 2 : 1;
		struck(id, v, heavy);
		credit = -1;
		worth = 1;
	}

	private void struck(int id, Vector3f v, boolean heavy) {
		Foe f = find(id);
		if (f == null || v.length() < 7) return;
		if (heavy) {
			for (Foe o : List.copyOf(foes)) {
				if (o != f && o.pos.distance(f.pos) > 4) continue;
				o.health -= 6;
				if (o.health <= 0) {
					kill(o, v.x, v.y + 5, v.z);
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
			f.health -= hard ? 7 : 2;
		} else f.health -= hard ? 3 : 1;
		if (f.health <= 0) kill(f, v.x, v.y, v.z);
		else f.stun(0.7f);
	}

	/** A stone thrown with full weight behind it flies faster than this. */
	public static final float HARD = 60;

	/** What a full meter holds, and what either of the two things it is good for costs. */
	public static final int SOUL = 100, SPEND = 50;
	/** Souls in each kind of creature. */
	private static final int[] SOULS = {6, 11, 20, 8, 6, 50, 14};
	/** Who gets the credit for whatever dies now, or -1, and how much more it is worth than usual. */
	private int credit = -1;
	private float worth = 1;

	private void reap(int player, float amount) {
		Player p = players.get(player);
		if (p != null) p.soul = Math.min(SOUL, p.soul + amount);
	}

	/** Takes the price of a pit or a heal, if they have it. */
	boolean pay(int player) {
		Player p = players.get(player);
		if (p == null || p.down > 0 || p.soul < SPEND) return false;
		p.soul -= SPEND;
		return true;
	}

	boolean heal(int player) {
		Player p = players.get(player);
		if (p == null || p.health >= most() || !pay(player)) return false;
		p.health++;
		return true;
	}

	/** power: 1 for a quick throw, 2 for a full one, 3 for a caught stone. */
	void sac(int part, int power, int by) {
		if (walker == null) return;
		int was = walker.phase, r = walker.hit(part, Math.clamp(power, 1, 2));
		if (walker.phase > was && walker.phase < 4) for (Player p : players.values()) if (p.down <= 0) p.health = Math.min(most(), p.health + 1 + (int) (walker.mercy / 1.8f)); // a third of it done is worth a breath
		if (r > 0) reap(by, power > 2 ? 14 : 4 * power);
		if (r > 0) tell.accept(new Net.Act(-1, Net.Act.BURST, part, r, 0, 0, 0, 0, 0));
	}

	void slam(Vector3f at, float power, int by) {
		credit = by;
		worth = 1.5f;
		slam(at, power);
		credit = -1;
		worth = 1;
	}

	/** The first bell gives this. The further the fall, the wider and the harder. */
	private void slam(Vector3f at, float power) {
		power = Math.clamp(power, 0, 1);
		if (stage < 1 || power < 0.35f) return;
		float reach = 4 + 6 * power, crush = reach * 0.6f;
		for (Foe f : List.copyOf(foes)) {
			boolean under = f.kind == D && (f.state == Foe.MOVE || f.state == Foe.WINDUP);
			float d = (float) Math.hypot(f.pos.x - at.x, f.pos.z - at.z);
			if (!foes.contains(f) || d > reach || Math.abs(f.pos.y - at.y) > 5) continue;
			Vector3f away = new Vector3f(f.pos.x - at.x, 0, f.pos.z - at.z);
			if (away.lengthSquared() < 0.01f) away.x = 1;
			away.normalize(9);
			if (Foe.armoured(f.kind)) { // onto its back, with everything soft on show
				f.health -= 2;
				f.stun((f.kind == Foe.BULL ? 2.5f : 3.5f) + 2 * power);
				f.flipped = f.state == Foe.STUNNED;
			} else if (under) { // shaken out of the ground
				f.pos.y = canyon.ground(f.pos.x, f.pos.y + 3.4f, f.pos.z) + Foe.height(D);
				f.stun(3.5f);
			} else {
				f.health -= d < crush ? 4 : 1;
				f.stun(2.2f);
			}
			if (f.health <= 0) kill(f, away.x, 7, away.z);
			else if (!Foe.armoured(f.kind) && !under) f.fling(away.x, 5.5f, away.z, 0.5f);
		}
		if (walker != null) walker.stamp(at, reach).forEach(part -> sac(part, 2, credit));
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
		// What the pit swallows is gone for good, souls and all.
		if (credit >= 0) reap(credit, SOULS[f.kind] * worth);
		tell.accept(new Net.Act(-1, Net.Act.KILLED, f.id, f.pos.x, f.pos.y, f.pos.z, vx, vy, vz));
		if (f.kind == B) blast(f.pos);
	}

	/** Bursters take whatever is near with them, including each other. */
	private void blast(Vector3f at) {
		tell.accept(new Net.Act(-1, Net.Act.BLAST, 0, at.x, at.y, at.z, 0, 0, 0));
		for (Foe f : List.copyOf(foes)) {
			Vector3f away = new Vector3f(f.pos).sub(at);
			if (!foes.contains(f) || away.length() > 5.2f) continue;
			f.health -= 4;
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
			if (p.down > 0) {
				p.down -= dt;
				boolean helped = false;
				for (Player o : players.values()) helped |= o != p && o.down <= 0 && o.placed && o.pos.distance(p.pos) < 3.2f;
				p.help = helped ? p.help + dt : 0;
				if (p.help > 1.5f) { // a friend got them up, right where they fell
					p.down = 0;
					p.health = 2;
					p.safe = 2;
					tell.accept(new Net.Act(-1, Net.Act.RETURN, e.getKey(), p.pos.x, p.pos.y, p.pos.z, 1, 0, 0));
				} else if (p.down <= 0) {
					p.health = most();
					p.safe = 2;
					Vector3f c = canyon.checkpoint(stage);
					p.pos.set(c);
					tell.accept(new Net.Act(-1, Net.Act.RETURN, e.getKey(), c.x, c.y, c.z, 0, 0, 0));
				}
			} else {
				standing = true;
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
		if (stage % 2 == 1 && (stage < 7 ? wave > 0 && !(queue.isEmpty() && foes.isEmpty()) : walker != null)) {
			stonesIn -= dt;
			if (stonesIn < 0) {
				stonesIn = 8;
				stones(2 + crowd());
			}
		}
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
		if (stage == 7) grace = Math.min(3, grace + 1);
		lean(stage == 7 ? 0.8f : 0.5f); // the last fight has to be won in one go, so it gives way sooner
		foes.clear();
		queue.clear();
		pause = DOWN_TIME + 3;
		if (stage % 2 == 0 && lastPack >= 0) met[lastPack] = false;
		else if (stage < 7) wave = Math.max(0, wave - 1);
		walker = null; // whole again, and from the beginning
	}

	/** Above zero after people have gone down, below it after a clean fight. Everything about the fights leans on it. */
	private float ease;
	private boolean clean = true;

	private void lean(float by) {
		ease = Math.clamp(ease + by, -2, stage == 7 ? 4 : 2.5f);
	}

	private int turns() {
		return Math.max(crowd(), Math.round(1 + crowd() + (stage < 7 ? stage / 2 : 1) - 0.6f * ease));
	}

	private void travel() {
		if (stage == 6) {
			for (Player p : players.values()) {
				if (p.down <= 0 && p.pos.x > Canyon.ARENA_X - 28 && calm(p.pos, false)) {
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
			strayAt = k.trigger;
			for (float[] f : k.foes) {
				float z = Canyon.centre(f[1]) + f[2], y = canyon.ground(f[1], 110, z);
				if (y > 104) y = canyon.ground(f[1], 76, z);
				spawn((int) f[0], new Vector3f(f[1], y + (f[0] == K ? 15 : Foe.height((int) f[0])), z));
			}
			for (int n = 1; n < crowd(); n++) spawn(C, new Vector3f(k.foes[0][1], canyon.ground(k.foes[0][1], 80, Canyon.centre(k.foes[0][1]) + n * 3) + 0.4f, Canyon.centre(k.foes[0][1]) + n * 3));
			return;
		}
		strays();
	}

	/** Between the bells something turns up every so often as people get further, so that no stretch is just a walk. */
	private void strays() {
		if (stage > 5) return;
		Player first = null;
		for (Player p : players.values()) if (p.placed && p.down <= 0 && (first == null || p.pos.x > first.pos.x)) first = p;
		if (first == null || first.pos.x < strayAt + 17 || !foes.isEmpty()) return;
		// Not on the stacks, where a fall costs a climb, and not beside the bell, which wants quiet.
		if (stage == 2 && first.pos.x > 192 || first.pos.x > Canyon.BELLS[stage / 2][0] - 24) return;
		strayAt = first.pos.x;
		int count = 2 + stage / 2 + crowd();
		Vector3f n = new Vector3f();
		for (int i = 0; i < count; i++) {
			for (int tries = 0; tries < 10; tries++) {
				float x = first.pos.x + 11 + 9 * random.nextFloat(), z = Canyon.centre(x) + 26 * (random.nextFloat() - 0.5f), y = canyon.ground(x, first.pos.y + 8, z);
				canyon.normal(x, y, z, n);
				if (n.y < 0.6f || Math.abs(y - first.pos.y) > 9) continue;
				spawn(i == count - 1 && stage > 0 ? new int[] {B, K, stage == 2 ? K : D}[random.nextInt(3)] : C, new Vector3f(x, y + (i == count - 1 && stage > 0 ? 0.6f : 0.4f), z));
				break;
			}
		}
	}

	private void fight(float dt) {
		int bell = stage / 2;
		if (wave == 0) {
			float before = rung;
			rung += dt;
			if (before == 0) fill(bell, 0);
			for (int i = 0; i < Moments.OUT.length; i++) if (before < Moments.OUT[i] && rung >= Moments.OUT[i]) {
				for (int left = Moments.OUT.length - i, n = (queue.size() + left - 1) / left; n > 0; n--) {
					int kind = queue.removeLast();
					Vector3f at = door(bell, kind, true);
					if (at == null) queue.addFirst(kind);
					else spawn(kind, at).timer = Math.max(0.9f, Moments.TOLL + 0.25f - rung); // out, but nobody moves before the scene is over
				}
			}
			if (rung < Moments.TOLL + 0.3f) return;
			wave = 1;
			pause = 1.2f;
			spawnIn = age = 0;
			stonesIn = 8;
			stones(3 + 2 * crowd());
		}
		age += dt;
		// The next lot does not wait for the last straggler of this one.
		boolean more = wave > 0 && wave < WAVES[bell].length && queue.isEmpty() && age > 5 && (foes.size() <= 2 + crowd() || age > 40) && foes.size() < 10;
		if (more || queue.isEmpty() && foes.isEmpty()) {
			pause -= dt;
			if (pause > 0) return;
			if (wave >= WAVES[bell].length) {
				lean(clean ? -0.7f : 0);
				clean = true;
				advance.accept(stage + 1);
				return;
			}
			fill(bell, wave++);
			pause = 1.2f;
			spawnIn = age = 0;
			stonesIn = 8;
			stones(3 + 2 * crowd());
		}
		spawnIn -= dt;
		if (!queue.isEmpty() && spawnIn < 0 && foes.size() < 8 + stage + 2 * crowd()) {
			spawnIn = 0.28f;
			int kind = queue.removeLast();
			Vector3f at = door(bell, kind, false);
			if (at == null) queue.addFirst(kind);
			else spawn(kind, at);
		}
	}

	private void fill(int bell, int number) {
		int[] w = WAVES[bell][number];
		for (int kind = 0; kind < w.length; kind++) {
			int count = kind == C ? Math.round(w[0] * (0.5f + 0.5f * crowd()) * (1 - 0.1f * ease)) : w[kind] == 0 ? 0 : w[kind] + crowd() / 2;
			for (int i = 0; i < count; i++) queue.add(kind);
		}
		java.util.Collections.shuffle(queue, random);
	}

	private Foe spawn(int kind, Vector3f at) {
		Foe f = new Foe(nextId++, kind, at);
		if (kind == Foe.BULL) f.health += 10 * (crowd() - 1);
		Vector3f look = nearest(at, 200);
		if (look != null) f.yaw = (float) Math.atan2(look.x - at.x, look.z - at.z);
		foes.add(f);
		return f;
	}

	/** Somewhere sensible for a creature to appear: out of the walls for climbers, on open ground for the rest. */
	private Vector3f door(int bell, int kind, boolean close) {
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
		// For the scene: around the bell, mostly behind it, where the camera looks.
		for (int tries = 0; close && tries < 80; tries++) {
			float a = (random.nextFloat() - 0.5f) * (tries < 50 ? 3.6f : 6.283f), r = 4.5f + (Foe.armoured(kind) ? 2 : 0) + 5.5f * random.nextFloat();
			float x = c.x + r * (float) Math.cos(a), z = c.z + r * (float) Math.sin(a), y = canyon.ground(x, c.y + 3, z);
			canyon.normal(x, y, z, n);
			if (n.y < 0.72f || Math.abs(y - c.y) > 7 || y < Canyon.WATER - 0.4f || canyon.density(x, y + 2.5f, z) > -0.5f) continue;
			Vector3f at = new Vector3f(x, y + (kind == C || kind == B ? 0.35f : Foe.height(kind)), z), who = nearest(at, 4.5f);
			boolean free = who == null;
			for (Foe f : foes) free &= f.pos.distance(at) > 2.6f;
			if (free) return at;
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
				if (random.nextFloat() < 0.6f) { // up out of the ground, close by
					float r = 11 + 8 * random.nextFloat(), x = c.x + dx * r, z = c.z + dz * r, y = canyon.ground(x, c.y + 7, z);
					canyon.normal(x, y, z, n);
					if (n.y > 0.6f && Math.abs(y - c.y) < 6 && y > Canyon.WATER - 0.8f) return new Vector3f(x, y + 0.35f, z);
				}
				if (t > 14 && t < 38) return new Vector3f(c.x + dx * (t - 0.3f), c.y + 6 + 0.12f * t, c.z + dz * (t - 0.3f));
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
		}
		List<Vector3f> up = new ArrayList<>();
		for (Player p : players.values()) if (p.down <= 0 && p.placed) up.add(p.pos);
		walker.mercy = Math.max(0, ease + 0.3f);
		walker.grace = grace;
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

	/** What answers each roar, by how far along the fight is. Every call brings a different mix. */
	private static final int[][][] CALLS = {
		{{C, C, C, L, K, B}, {C, C, S, K, D}, {C, C, L, B, D, K}},
		{{C, C, S, K, B, L}, {C, C, D, K, K, B}, {C, C, S, L, D, B}},
		{{C, C, S, K, D, B, L}, {C, C, S, K, K, B, B}, {C, C, D, D, S, L, K}}};
	private int calls;

	@Override
	public void roar(Vector3f from, int phase) {
		tell.accept(new Net.Act(-1, Net.Act.ROAR, 0, from.x, from.y, from.z, 0, 0, 0));
		int[][] mixes = CALLS[Math.clamp(phase - 1, 0, 2)];
		int[] mix = mixes[calls++ % mixes.length];
		// Those already there count, so that it never turns into a flood. A gentler game leaves out a crawler or two.
		int room = 9 + 2 * crowd() - foes.size(), skip = Math.max(0, Math.round(ease)), extra = crowd() - 1;
		List<Player> up = new ArrayList<>();
		for (Player p : players.values()) if (p.down <= 0 && p.placed) up.add(p);
		if (up.isEmpty()) return;
		Vector3f n = new Vector3f();
		for (int i = mix.length + extra - 1; i >= Math.min(skip, 3) && room > 0; i--) {
			int kind = i < mix.length ? mix[i] : C;
			Vector3f near = up.get(i % up.size()).pos;
			for (int tries = 0; tries < 24; tries++) {
				float a = random.nextFloat() * 6.283f, r = kind == L ? 17 + 7 * random.nextFloat() : 10 + 7 * random.nextFloat(), x = Math.clamp(near.x + r * (float) Math.cos(a), Canyon.ARENA_X - 26, Canyon.ARENA_X + 32), z = near.z + r * (float) Math.sin(a), y = canyon.ground(x, near.y + 9, z);
				canyon.normal(x, y, z, n);
				if (n.y < 0.65f || Math.abs(y - near.y) > 7 || Math.hypot(x - near.x, z - near.z) < 7) continue;
				spawn(kind, new Vector3f(x, y + (kind == K ? 13 : Foe.height(kind)), z));
				room--;
				break;
			}
		}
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
				if (d > (over ? 9 : 21)) continue;
				if (over) {
					f.health -= 16;
					if (f.health <= 0) kill(f, -to.x * 3, 9, -to.z * 3);
					else {
						f.fling(-to.x * 2, 7, -to.z * 2, 0.4f);
						f.stun(4);
					}
					continue;
				}
				to.div(Math.max(d, 0.4f));
				float a = 390 / (d + 4) * (Foe.armoured(f.kind) ? 0.6f : 1);
				f.vel.fma(a * dt, to).add(-to.z * a * 0.35f * dt, 14 * dt, to.x * a * 0.35f * dt);
				f.vel.mul((float) Math.exp(-dt * 2));
				f.flung = Math.max(f.flung, 0.15f);
				f.stun(Foe.armoured(f.kind) ? 3 : 1);
				if (d < 2.2f && !Foe.armoured(f.kind)) kill(f, 0, 0, 0);
			}
			if (over && walker != null) walker.wrench(at).forEach(part -> sac(part, 2, -1));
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
		if (f.lost > 4.5f && stage % 2 == 1 && stage < 7) {
			Vector3f again = door(stage / 2, f.kind, false);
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
			case D -> delver(f, dt, prey);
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

	/** Comes along under the ground and bursts out of it where somebody stands. Then it needs a moment to get back in. */
	private int delver(Foe f, float dt, Vector3f prey) {
		float d = (float) Math.hypot(prey.x - f.pos.x, prey.z - f.pos.z), deep = 1.9f, top = canyon.ground(f.pos.x, f.pos.y + deep + 1.5f, f.pos.z);
		switch (f.state) {
			case Foe.MOVE -> {
				if (f.pos.y > top - deep + 0.1f) f.pos.y = Math.max(top - deep, f.pos.y - 5 * dt); // on its way down
				else f.burrow(canyon, prey, 7.2f - 0.4f * Math.max(0, ease), deep, dt);
				// Straight under them, or tired of trying to get there.
				if (d < 1.6f && f.timer < 0 && Math.abs(prey.y - top) < 3.5f || f.timer < -7) f.go(Foe.WINDUP, 0.8f + 0.08f * ease);
			}
			case Foe.WINDUP -> {
				if (f.timer < 0) f.go(Foe.ATTACK, 0.4f);
			}
			case Foe.ATTACK -> {
				f.pos.y = Math.min(top + Foe.height(D), f.pos.y + 13 * dt);
				if (f.timer < 0) f.go(Foe.RECOVER, 2.6f);
			}
			default -> {
				f.pos.y = Math.min(top + Foe.height(D), f.pos.y + 13 * dt);
				if (f.timer < 0) f.go(Foe.MOVE, 1.6f);
			}
		}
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
				else if (f.timer < 0) f.go(f.kind == Foe.BULL && f.health < 18 && ++f.charges % 3 != 0 ? Foe.WINDUP : Foe.RECOVER, f.kind == Foe.BULL ? 0.75f : 1.3f);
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
		for (Foe o : foes) f.add(new Net.FoeState(o.id, o.kind, o.flipped ? Foe.FLIPPED : o.state, o.pos.x, o.pos.y, o.pos.z, o.yaw));
		List<Net.Life> l = new ArrayList<>();
		players.forEach((id, p) -> l.add(new Net.Life(id, p.health, p.down, Math.round(p.soul))));
		return new Net.Creatures(f, l, walker == null ? null : walker.snapshot(), wave, waves(), queue.size());
	}
}
