package singularity.client.game;

import static singularity.client.world.Noise.lerp;
import static singularity.client.world.Noise.smooth;

import com.mojang.blaze3d.pipeline.RenderTarget;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import singularity.Net;
import singularity.Singularity;
import singularity.client.render.Renderer;
import singularity.client.render.Scene;
import singularity.client.world.Baked;
import singularity.client.world.Canyon;

/** The experience itself, run once per frame in place of the game's world rendering. */
public final class Game implements Rocks.Events {
	private static Game current;
	/** Survives between worlds: the GPU copy of the canyon is the same for all of them. */
	private static Renderer renderer;
	private static boolean rehearsed;

	private final Minecraft mc = Minecraft.getInstance();
	public final Scene scene = new Scene();
	public final Effects fx = new Effects();
	public final Audio audio = new Audio();
	private Baked world;
	public Canyon canyon;
	public Rocks rocks;
	private Director director;
	public Hero hero;
	private final Map<Integer, Remote> remotes = new HashMap<>();
	private final List<float[]> holes = new ArrayList<>(); // xyz, strength, owner, age

	/** Shared clock in seconds, negative until the opening starts. */
	public float clock = -1;
	private boolean readySent, controlling, dropped;
	public int monoliths;
	public float finale = -1, slowUntil = -1;
	private final float[] woken = {-1, -1, -1};
	private float gateAge = -1;
	private boolean skipped;
	private float skipHeld;
	public float played, holeCooldown, slowCooldown, waveCooldown;
	private long lastFrame;
	private static final float FIXED_STEP = Float.parseFloat(System.getProperty("singularity.step", "0"));
	private float poseTimer, dt;
	private final boolean[] down = new boolean[8], hit = new boolean[8];
	private final Vector3f camera = new Vector3f(), pivot = new Vector3f();
	private float zoom = 3.4f, fov = 62, blend = 1, moan = 20;

	private float scale = Float.parseFloat(System.getProperty("singularity.scale", "0.75"));
	private final boolean fixedScale = System.getProperty("singularity.scale") != null;
	private float ceiling = 1, slowFrames, fastFrames;
	public float frameMs = 16;

	private static final class Remote {
		final Figure figure;
		final Vector3f target = new Vector3f();
		float yaw, aimYaw, aimPitch, silence = 99;
		int flags;

		Remote(int id) {
			figure = new Figure(id);
		}
	}

	public static Game get() {
		return current;
	}

	/** Creates or drops the experience as worlds come and go. Called every client tick. */
	public static void tick(Minecraft mc) {
		boolean here = mc.level != null && mc.player != null && Singularity.isCanyon(mc.level);
		if (here && current == null) {
			current = new Game();
			mc.getMusicManager().stopPlaying();
		} else if (!here && current != null) {
			current.audio.stop();
			current = null;
		}
		if (current != null) current.follow();
	}

	/** Keeps the vanilla body near the hero, so chunks, chat range and the server agree on where we are. */
	private void follow() {
		if (hero == null || mc.player == null) return;
		mc.player.setPos(hero.figure.pos.x, hero.figure.pos.y, hero.figure.pos.z);
		mc.player.setDeltaMovement(0, 0, 0);
	}

	// --- network ---

	public void sync(Net.Sync s) {
		if (clock < 0 || Math.abs(s.clock() - clock) > 0.6f) {
			if (clock < 0 && s.clock() > Director.END) skipped = dropped = true;
			clock = s.clock();
		} else clock += (s.clock() - clock) * 0.15f;
		if (s.monoliths() != monoliths) {
			for (int i = 0; i < 3; i++) {
				boolean on = (s.monoliths() >> i & 1) != 0, was = (monoliths >> i & 1) != 0;
				if (on && !was && world != null) wake(i);
				if (!on) woken[i] = -1;
			}
			monoliths = s.monoliths();
			if (monoliths != 7) gateAge = -1;
		}
		if (finale >= 0 && s.finale() < 0) backToLedge();
		if (s.finale() >= 0 && finale < 0) audio.bed("finale", 1, false, 1);
		finale = s.finale();
		slowUntil = s.slowUntil();
	}

	public void pose(Net.Pose p) {
		Remote r = remotes.computeIfAbsent(p.player(), Remote::new);
		if (r.silence > 2) {
			r.figure.pos.set(p.x(), p.y(), p.z());
			r.figure.teleport();
		}
		r.target.set(p.x(), p.y(), p.z());
		r.figure.vel.set(p.vx(), p.vy(), p.vz());
		r.yaw = p.yaw();
		r.aimYaw = p.aimYaw();
		r.aimPitch = p.aimPitch();
		r.flags = p.flags();
		r.silence = 0;
	}

	public void act(Net.Act a) {
		if (a.kind() == Net.Act.LEAVE) {
			remotes.remove(a.player());
			return;
		}
		if (world == null) return;
		perform(a);
	}

	private void send(int kind, int target, Vector3f p, Vector3f d) {
		Net.Act a = new Net.Act(mc.player.getId(), kind, target, p.x, p.y, p.z, d.x, d.y, d.z);
		perform(a);
		ClientPlayNetworking.send(a);
	}

	private Figure figure(int id) {
		if (mc.player != null && id == mc.player.getId()) return hero.figure;
		Remote r = remotes.get(id);
		return r == null ? null : r.figure;
	}

	/** Plays out an action, whoever did it. */
	private void perform(Net.Act a) {
		Vector3f p = new Vector3f(a.a(), a.b(), a.c()), d = new Vector3f(a.d(), a.e(), a.f());
		Figure f = figure(a.player());
		Rocks.Rock rock = a.target() < rocks.all.size() ? rocks.all.get(a.target()) : null;
		switch (a.kind()) {
			case Net.Act.TEAR -> {
				if (rocks.tear(a.target(), p, a.player()) == null) return;
				fx.dust(p, 26, 3);
				fx.sparks(p, 24, 3.4f, 0.9f, 0.5f, 0.3f);
				fx.shake(0.35f, p.distance(camera));
				audio.at("tear", p, camera, 0.9f, 1, 22);
			}
			case Net.Act.GRAB -> {
				if (rock == null) return;
				rocks.grab(rock, a.player());
				fx.inhale(rock.pos, 30, 1.6f, 0.6f, 1.5f, 3.2f);
				audio.at("grab", rock.pos, camera, 0.8f, 1, 20);
			}
			case Net.Act.THROW -> {
				if (rock == null) return;
				rock.owner = a.player();
				rocks.launch(rock, p, d);
				if (f != null) f.cast = 1;
				fx.wave(p, 0.12f);
				fx.inhale(p, 24, 1.2f, 0.8f, 1.9f, 4);
				audio.at("throw", p, camera, 0.9f, 1, 24);
			}
			case Net.Act.REST -> rocks.settle(a.target(), p);
			case Net.Act.HOLE -> {
				holes.add(new float[] {p.x, p.y, p.z, 0, a.player(), 0});
				if (f != null) f.cast = 1;
				audio.at("hole", p, camera, 1, 1, 40);
			}
			case Net.Act.SLAM -> {
				float power = Math.clamp(d.x, 0.2f, 1f);
				fx.wave(p, power);
				fx.dust(p, 50, 5 * power + 2);
				fx.sparks(p, 50, 5 * power, 3, 1.3f, 0.5f);
				fx.shake(0.9f * power, p.distance(camera));
				audio.at("impact", p, camera, 0.6f + 0.4f * power, 1.15f - 0.2f * power, 30);
				if (f != null) f.squash = 1;
				for (Rocks.Rock r : rocks.all) {
					float dist = r.pos.distance(p);
					if (r.state == Rocks.GONE || r.state == Rocks.HELD || dist > 13 * power + 3) continue;
					Vector3f v = new Vector3f(r.pos).sub(p);
					v.y = 0;
					v.normalize((14 - dist * 0.7f) * power).add(0, 9 * power, 0);
					r.owner = a.player();
					rocks.launch(r, r.pos, v);
				}
			}
			case Net.Act.DASH -> {
				fx.wave(p, 0.08f);
				for (int i = 0; i < 14; i++) fx.add(p.x, p.y + 0.3f + i * 0.09f, p.z, d.x * 3, d.y * 3, d.z * 3, 0.4f, 0.02f, 0, 0, 0.8f, 1.7f, 3.6f);
				audio.at("dash", p, camera, 0.7f, 1, 16);
			}
			case Net.Act.SLOW -> audio.once("slow", 0.9f, 1);
			default -> {}
		}
	}

	@Override
	public void impact(Rocks.Rock r, float speed) {
		float p = Math.min(1, speed / 26);
		fx.dust(r.pos, (int) (6 + 26 * p), 1 + 4 * p);
		if (p > 0.35f) {
			fx.sparks(r.pos, (int) (40 * p), 5 * p, 2.4f, 1.1f, 0.5f);
			fx.shake(0.5f * p, r.pos.distance(camera));
		}
		audio.at("rock", r.pos, camera, 0.25f + 0.75f * p, 1.25f - 0.35f * p * r.scale, 22);
	}

	@Override
	public void rest(Rocks.Rock r) {
		if (mc.player != null && r.owner == mc.player.getId()) {
			ClientPlayNetworking.send(new Net.Act(r.owner, Net.Act.REST, r.id, r.pos.x, r.pos.y, r.pos.z, 0, 0, 0));
		}
	}

	@Override
	public void monolith(Rocks.Rock r, int index) {
		if ((monoliths >> index & 1) == 0 && mc.player != null && r.owner == mc.player.getId()) {
			ClientPlayNetworking.send(new Net.Act(r.owner, Net.Act.MONOLITH, index, r.pos.x, r.pos.y, r.pos.z, 0, 0, 0));
		}
	}

	private void wake(int i) {
		woken[i] = 0;
		Vector3f at = new Vector3f(world.monoliths[i]).add(0, 4, 0);
		fx.wave(at, 1);
		fx.sparks(at, 160, 9, 0.8f, 2, 4.5f);
		fx.shake(0.9f, at.distance(camera) * 0.4f);
		audio.at("monolith", at, camera, 1, 1 + i * 0.122f, 120);
	}

	private void backToLedge() {
		hero.reset(director.slot(slotOf(mc.player.getId())));
		mc.player.setYRot(-90);
		mc.player.setXRot(4);
		played = 0;
		blend = 1;
	}

	// --- frame ---

	private int slotOf(int id) {
		int n = 0;
		for (AbstractClientPlayer p : mc.level.players()) if (p.getId() < id) n++;
		return n;
	}

	/** Everyone in the world in landing order. */
	private List<Figure> cast() {
		List<AbstractClientPlayer> players = new ArrayList<>(mc.level.players());
		players.sort(Comparator.comparingInt(AbstractClientPlayer::getId));
		List<Figure> out = new ArrayList<>();
		for (AbstractClientPlayer p : players) {
			if (p == mc.player) out.add(hero.figure);
			else out.add(remotes.computeIfAbsent(p.getId(), Remote::new).figure);
		}
		return out;
	}

	public void frame(RenderTarget main) {
		long now = System.nanoTime();
		float real = lastFrame == 0 ? 0.016f : (now - lastFrame) / 1e9f;
		lastFrame = now;
		if (FIXED_STEP > 0) real = FIXED_STEP;
		frameMs += (real * 1000 - frameMs) * 0.08f;
		dt = mc.isPaused() ? 0 : Math.min(real, 0.08f);
		if (renderer == null) renderer = new Renderer();
		scene.reset();
		if (!renderer.prepare()) {
			scene.mode = Scene.Mode.BLACK;
			renderer.render(scene, main);
			return;
		}
		if (!rehearsed) {
			rehearsed = true;
			renderer.setScale(scale);
			renderer.rehearse(main);
			scene.mode = Scene.Mode.BLACK;
			renderer.render(scene, main);
			return;
		}
		if (world == null) begin();
		if (!readySent && mc.gui.screen() == null && ClientPlayNetworking.canSend(Net.Act.TYPE)) {
			readySent = true;
			ClientPlayNetworking.send(new Net.Act(0, Net.Act.READY, 0, 0, 0, 0, 0, 0, 0));
		}
		if (clock >= 0 && !mc.isPaused()) clock += Math.min(real, 1);
		adaptScale(real);
		renderer.setScale(scale);
		input();
		if (clock < 0) scene.mode = Scene.Mode.BLACK;
		else if (clock < Director.END && !skipped) opening();
		else if (finale >= 0) ending();
		else play();
		renderer.render(scene, main);
	}

	private void begin() {
		world = Baked.start().join();
		canyon = world.canyon;
		fx.canyon = canyon;
		rocks = new Rocks(world);
		director = new Director(canyon);
		hero = new Hero(mc.player.getId(), canyon);
		hero.reset(director.slot(slotOf(mc.player.getId())));
		mc.player.setYRot(-90);
		mc.player.setXRot(4);
		for (int i = 0; i < 3; i++) if ((monoliths >> i & 1) != 0) woken[i] = 9;
	}

	/** Trades sharpness for smoothness: drops resolution quickly when frames run long, climbs back carefully. */
	private void adaptScale(float real) {
		if (fixedScale || mc.isPaused() || real > 0.25f) return;
		float goal = 1f / Math.clamp(mc.options.framerateLimit().get(), 20, 60);
		if (real > goal * 1.12f) {
			slowFrames += real;
			fastFrames = 0;
		} else {
			slowFrames = Math.max(0, slowFrames - real * 1.5f);
			fastFrames += real;
		}
		if (slowFrames > 0.45f && scale > 0.42f) {
			if (fastFrames == 0) ceiling = Math.max(0.42f, scale - 0.02f);
			scale = Math.max(0.42f, scale - (frameMs > goal * 1500 ? 0.12f : 0.06f));
			slowFrames = 0;
		} else if (fastFrames > 3 && scale < ceiling - 0.03f) {
			scale = Math.min(ceiling, scale + 0.04f);
			fastFrames = 0;
		} else if (fastFrames > 25) {
			ceiling = Math.min(1, ceiling + 0.08f);
			fastFrames = 0;
		}
	}

	public String stats() {
		return String.format(java.util.Locale.ROOT, "%.1f ms  %s", frameMs, renderer == null ? "" : renderer.describe());
	}

	private static final int JUMP = 0, SHIFT = 1, ATTACK = 2, USE = 3, HOLE = 4, SLOW = 5;

	private final int[] seen = new int[8];
	private final boolean[] tapped = new boolean[8];

	private KeyMapping[] keys() {
		var o = mc.options;
		return new KeyMapping[] {o.keyJump, o.keyShift, o.keyAttack, o.keyUse, o.keyDrop, o.keySwapOffhand};
	}

	/** Keys are read every frame for speed. */
	private void input() {
		KeyMapping[] keys = keys();
		boolean free = mc.gui.screen() == null;
		for (int i = 0; i < keys.length; i++) {
			boolean d = free && keys[i].isDown(), fresh = d && !down[i];
			if (fresh) seen[i]++;
			hit[i] = fresh || tapped[i];
			tapped[i] = false;
			down[i] = d;
		}
	}

	/** Once per tick: catches taps so short that they began and ended between two frames. */
	public void clicks() {
		KeyMapping[] keys = keys();
		for (int i = 0; i < keys.length; i++) {
			while (keys[i].consumeClick()) {
				if (seen[i] > 0) {
					seen[i]--;
					continue;
				}
				tapped[i] = true;
				down[i] = keys[i].isDown();
			}
			seen[i] = 0;
		}
	}

	private void opening() {
		controlling = false;
		skipHeld = down[JUMP] ? skipHeld + dt : 0;
		if (skipHeld > 1) {
			skipped = true;
			audio.bed("opening", 0, false, 0.12f);
			hero.reset(director.slot(slotOf(mc.player.getId())));
			fx.clear();
			return;
		}
		director.opening(clock, dt, scene, cast(), fx, audio, 0);
		if (scene.mode == Scene.Mode.WORLD) {
			landscape();
			rocks.draw(scene, scene.camera);
			fx.step(dt * (1 - 0.6f * scene.slow), scene, canyon);
			applyShake();
		}
		camera.set(scene.camera);
		blend = 1;
	}

	/** 0 to 1 while the skip key is held. */
	public float skipProgress() {
		return Math.min(1, skipHeld);
	}

	public boolean inOpening() {
		return clock >= 0 && clock < Director.END && !skipped;
	}

	public boolean waiting() {
		return clock < 0;
	}

	public boolean playing() {
		return controlling;
	}

	private void ending() {
		controlling = false;
		if (!mc.isPaused()) scene.time = clock;
		float k = clock - finale;
		director.finale(k, dt, scene, cast(), fx, audio);
		if (scene.mode == Scene.Mode.WORLD) {
			landscape();
			rocks.draw(scene, scene.camera);
			fx.ambient(scene.camera, dt * 3);
			fx.step(dt, scene, canyon);
		}
		camera.set(scene.camera);
	}

	private void play() {
		if (!controlling) {
			controlling = true;
			if (dropped) {
				dropped = false;
				hero.figure.pos.y += 95;
				hero.figure.slamming = true;
				hero.figure.vel.set(0, -45, 0);
			}
			for (Remote r : remotes.values()) r.figure.act = Figure.Act.MOVE;
			hero.figure.act = Figure.Act.MOVE;
		}
		played += dt;
		float slow = smooth(slowUntil, slowUntil - 0.7f, clock) * (clock < slowUntil ? 1 : 0);
		float simDt = dt * (1 - 0.76f * slow), selfDt = dt * (1 - 0.42f * slow);
		scene.time = clock;
		scene.slow = slow;
		scene.bars = Math.max(0, 1 - played * 0.8f);
		holeCooldown = Math.max(0, holeCooldown - dt);
		slowCooldown = Math.max(0, slowCooldown - dt);
		waveCooldown = Math.max(0, waveCooldown - dt);

		Figure me = hero.figure;
		me.aimHeading = -(float) Math.toRadians(mc.player.getYRot());
		me.aimPitch = -(float) Math.toRadians(mc.player.getXRot());
		control(selfDt);
		me.ao = lerp(me.ao, world.occlusion(me.pos.x, me.pos.y + 1, me.pos.z, new Vector3f(0, 1, 0)), Math.min(1, dt * 3));
		me.sun = lerp(me.sun, canyon.sunlight(me.pos.x, me.pos.y + 1.2f, me.pos.z, 1), Math.min(1, dt * 7));
		me.animate(selfDt, clock, canyon);
		if (me.footfall()) {
			boolean wet = me.pos.y < Canyon.WATER + 0.1f;
			audio.once(wet ? "splash" : "step", 0.16f + 0.02f * me.speed(), 0.9f + 0.2f * (float) Math.random());
			if (me.speed() > 9) fx.dust(me.pos, 2, 0.5f);
		}
		view();
		me.draw(scene, 0);
		for (var e : remotes.entrySet()) other(e.getValue(), simDt);

		for (int i = holes.size() - 1; i >= 0; i--) hole(holes.get(i), i, simDt);
		rocks.step(simDt, this::figure, holes, this);
		landscape();
		rocks.draw(scene, scene.camera);
		fx.ambient(scene.camera, simDt);
		fx.step(simDt, scene, canyon);
		applyShake();
		sendPose();
		ambience(slow);

		if (monoliths == 7 && me.pos.distance(Canyon.GATE_X, Canyon.GATE_Y, Canyon.centre(Canyon.GATE_X)) < 30 && gateAge > 3) {
			ClientPlayNetworking.send(new Net.Act(0, Net.Act.GATE, 0, 0, 0, 0, 0, 0, 0));
			gateAge = 3;
		}
	}

	private Rocks.Rock held() {
		for (Rocks.Rock r : rocks.all) if (r.state == Rocks.HELD && r.owner == mc.player.getId()) return r;
		return null;
	}

	private void control(float d) {
		Figure me = hero.figure;
		var o = mc.options;
		boolean free = mc.gui.screen() == null;
		float fwd = free ? (o.keyUp.isDown() ? 1 : 0) - (o.keyDown.isDown() ? 1 : 0) : 0, side = free ? (o.keyRight.isDown() ? 1 : 0) - (o.keyLeft.isDown() ? 1 : 0) : 0;
		float cp = (float) Math.cos(me.aimPitch);
		Vector3f aim = new Vector3f((float) Math.sin(me.aimHeading) * cp, (float) Math.sin(me.aimPitch), (float) Math.cos(me.aimHeading) * cp);
		if (hit[SHIFT]) {
			if (!me.grounded && aim.y < -0.5f) me.slamming = true;
			else if (hero.dash(fwd, side, aim)) send(Net.Act.DASH, 0, me.pos, new Vector3f(me.vel).mul(0.1f));
		}
		float power = hero.step(d, fwd, side, free && !o.keySprint.isDown(), hit[JUMP], down[JUMP]);
		if (hero.leapt) {
			fx.wave(me.pos, 0.1f);
			fx.dust(me.pos, 10, 2);
			audio.once("dash", 0.4f, 1.3f);
		}
		if (power > 0) send(Net.Act.SLAM, 0, me.pos, new Vector3f(power, 0, 0));

		Rocks.Rock mine = held();
		me.holding = mine != null;
		if (hit[USE]) {
			if (mine != null) send(Net.Act.THROW, mine.id, mine.pos, new Vector3f(aim).mul(4).add(0, 2, 0));
			else {
				Rocks.Rock r = rocks.find(camera, aim, 34);
				if (r != null) send(Net.Act.GRAB, r.id, r.pos, new Vector3f());
				else {
					float t = canyon.raycast(camera.x, camera.y, camera.z, aim.x, aim.y, aim.z, 26);
					if (t < 26) send(Net.Act.TEAR, rocks.nextTorn(me.id), new Vector3f(camera).fma(t, aim), new Vector3f());
				}
			}
		}
		if (hit[ATTACK]) {
			if (mine != null) {
				float t = canyon.raycast(camera.x, camera.y, camera.z, aim.x, aim.y, aim.z, 140);
				for (Vector3f m : world.monoliths) t = Math.min(t, pillar(m, aim, t));
				Vector3f to = new Vector3f(camera).fma(t, aim), v = to.sub(mine.pos, new Vector3f());
				float speed = 48, time = v.length() / speed;
				v.normalize(speed).add(0, 7.5f * time, 0); // aim high enough to arrive on the crosshair
				send(Net.Act.THROW, mine.id, mine.pos, v);
				fx.shake(0.22f, 0);
			} else if (waveCooldown <= 0 && me.grounded) {
				waveCooldown = 1.2f;
				send(Net.Act.SLAM, 0, me.pos, new Vector3f(0.45f, 0, 0));
			}
		}
		if (hit[HOLE] && holeCooldown <= 0) {
			holeCooldown = 9;
			float t = Math.max(5, canyon.raycast(camera.x, camera.y, camera.z, aim.x, aim.y, aim.z, 26) - 3.5f);
			send(Net.Act.HOLE, 0, new Vector3f(camera).fma(t, aim).add(0, 1, 0), aim);
		}
		if (hit[SLOW] && slowCooldown <= 0 && clock > slowUntil) {
			slowCooldown = 12;
			send(Net.Act.SLOW, 0, me.pos, aim);
		}
	}

	/** Distance along the crosshair to a monolith, or the given maximum. */
	private float pillar(Vector3f m, Vector3f aim, float max) {
		float dx = m.x - camera.x, dz = m.z - camera.z, l = aim.x * aim.x + aim.z * aim.z;
		if (l < 0.01f) return max;
		float t = (dx * aim.x + dz * aim.z) / l, y = camera.y + aim.y * t;
		float miss = (float) Math.hypot(camera.x + aim.x * t - m.x, camera.z + aim.z * t - m.z);
		return t > 0 && miss < 2.2f && y > m.y - 1 && y < m.y + 10.5f ? t : max;
	}

	private void hole(float[] h, int index, float d) {
		h[5] += d;
		float age = h[5], life = 4.6f;
		Vector3f p = new Vector3f(h[0], h[1], h[2]);
		h[3] = smooth(0, 0.5f, age) * (age < life ? 1 : 0);
		if (age > life) {
			holes.remove(index);
			fx.wave(p, 1);
			fx.sparks(p, 170, 10, 4, 1.9f, 0.8f);
			fx.shake(1, p.distance(camera));
			audio.at("impact", p, camera, 1, 0.8f, 45);
			for (Rocks.Rock r : rocks.all) {
				float dist = r.pos.distance(p);
				if (r.state != Rocks.FLYING || dist > 14) continue;
				r.vel.set(r.pos).sub(p).normalize(16 + 8 * (float) Math.random()).add(0, 4, 0);
			}
			return;
		}
		float size = 1.7f * h[3] * (1 - 0.75f * smooth(life - 0.35f, life, age)) * (1 + 0.04f * (float) Math.sin(age * 23));
		scene.lens(p.x, p.y, p.z, size, 0.34f);
		scene.light(p.x, p.y, p.z, 17, 3.4f * h[3], 1.6f * h[3], 0.7f * h[3]);
		if (Math.random() < d * 60) fx.inhale(p, 3, 5 + 3 * (float) Math.random(), 2.6f, 1.2f, 0.5f);
		for (int i = 0; i < 34; i++) { // the disc
			float a = i * 0.1848f + age * 5.5f, r = size * (0.8f + 0.55f * ((i * 0.618f + age * 0.8f) % 1));
			float x = (float) Math.cos(a), z = (float) Math.sin(a), g = h[3] * 1.5f;
			scene.particle(p.x + x * r, p.y + z * r * 0.22f, p.z + z * r, 0.045f, -z * 0.5f, x * 0.11f, x * 0.5f, 0, 3.2f * g, 1.5f * g, 0.6f * g, 0);
		}
		Figure me = hero.figure; // it tugs at you too
		float dist = me.pos.distance(p);
		if (dist < 12 && dist > 1) me.vel.fma(d * 60 * h[3] / (dist + 2), new Vector3f(p).sub(me.pos).normalize());
	}

	private void other(Remote r, float d) {
		r.silence += dt;
		if (r.silence > 4) return;
		Figure f = r.figure;
		if (r.silence < 0.4f) r.target.fma(d, f.vel);
		f.pos.lerp(r.target, Math.min(1, dt * 12));
		f.heading += (float) Math.IEEEremainder(r.yaw - f.heading, Math.PI * 2) * Math.min(1, dt * 14);
		f.aimHeading += (float) Math.IEEEremainder(r.aimYaw - f.aimHeading, Math.PI * 2) * Math.min(1, dt * 14);
		f.aimPitch = lerp(f.aimPitch, r.aimPitch, Math.min(1, dt * 14));
		f.grounded = (r.flags & Net.Pose.GROUNDED) != 0;
		f.holding = (r.flags & Net.Pose.HOLDING) != 0;
		f.gliding = (r.flags & Net.Pose.GLIDING) != 0;
		f.dashing = (r.flags & Net.Pose.DASHING) != 0;
		f.slamming = (r.flags & Net.Pose.SLAMMING) != 0;
		f.ao = 1;
		f.sun = lerp(f.sun, canyon.sunlight(f.pos.x, f.pos.y + 1.2f, f.pos.z, 1), Math.min(1, dt * 5));
		f.animate(d, clock, canyon);
		f.draw(scene, 0);
	}

	private void sendPose() {
		poseTimer -= dt;
		if (poseTimer > 0 || remotes.isEmpty() && mc.level.players().size() < 2) return;
		poseTimer = 0.05f;
		Figure f = hero.figure;
		int flags = (f.grounded ? Net.Pose.GROUNDED : 0) | (f.holding ? Net.Pose.HOLDING : 0) | (f.gliding ? Net.Pose.GLIDING : 0)
			| (f.dashing ? Net.Pose.DASHING : 0) | (f.slamming ? Net.Pose.SLAMMING : 0);
		ClientPlayNetworking.send(new Net.Pose(0, f.pos.x, f.pos.y, f.pos.z, f.vel.x, f.vel.y, f.vel.z, f.heading, f.aimHeading, f.aimPitch, flags));
	}

	/** Over the shoulder, pulled in by walls, flying in from wherever the last shot ended. */
	private void view() {
		Figure me = hero.figure;
		float cp = (float) Math.cos(me.aimPitch), sx = (float) Math.sin(me.aimHeading), cz = (float) Math.cos(me.aimHeading);
		Vector3f aim = new Vector3f(sx * cp, (float) Math.sin(me.aimPitch), cz * cp), right = new Vector3f(-cz, 0, sx);
		Vector3f want = new Vector3f(me.pos).add(0, 1.62f - 0.3f * me.squash * me.squash, 0);
		if (played <= dt * 1.5f || pivot.distance(want) > 8) pivot.set(want);
		pivot.x = want.x;
		pivot.z = want.z;
		pivot.y = lerp(pivot.y, want.y, Math.min(1, dt * (me.grounded ? 14 : 24)));
		float fast = smooth(9, 30, me.vel.length());
		float reach = me.holding ? 2.9f : lerp(3.3f, 4.6f, fast), shoulder = 0.62f;
		Vector3f from = new Vector3f(pivot).fma(shoulder * Math.min(1, clear(pivot, right, shoulder + 0.3f) / (shoulder + 0.3f)), right);
		float room = Math.max(0.5f, clear(from, new Vector3f(aim).negate(), reach + 0.3f) - 0.3f);
		zoom = room < zoom ? lerp(zoom, room, Math.min(1, dt * 26)) : lerp(zoom, room, Math.min(1, dt * 4));
		Vector3f eye = from.fma(-zoom, aim);
		if (blend > 0) {
			blend = Math.max(0, blend - dt / 1.6f);
			float b = blend * blend * (3 - 2 * blend);
			if (played < 0.1f && scene.camera.distance(eye) > 40) blend = 0;
			else {
				eye.lerp(camera, b * 0.94f);
				aim.lerp(new Vector3f(me.pos).add(0, 1.2f, 0).sub(eye).normalize(), b).normalize();
			}
		}
		fov = lerp(fov, 62 + 16 * fast + (me.holding ? -4 : 0), Math.min(1, dt * 5));
		camera.set(eye);
		scene.camera.set(eye);
		scene.forward.set(aim);
		scene.fov = fov;
		scene.speed = 0.55f * smooth(16, 34, me.vel.length());
		scene.aberration = 0.5f * scene.slow;
	}

	private float clear(Vector3f from, Vector3f dir, float max) {
		for (float t = 0; t < max; t += 0.12f) {
			if (canyon.density(from.x + dir.x * t, from.y + dir.y * t, from.z + dir.z * t) > -0.22f) return Math.max(0, t - 0.12f);
		}
		return max;
	}

	private void applyShake() {
		float a = fx.shake * fx.shake * 0.045f, t = clock * 17;
		if (a < 1e-5f) return;
		scene.forward.add(a * singularity.client.world.Noise.n3(t, 1, 3), a * singularity.client.world.Noise.n3(2, t, 5), a * singularity.client.world.Noise.n3(4, 6, t)).normalize();
	}

	private void ambience(float slow) {
		Figure me = hero.figure;
		float fast = smooth(6, 34, me.vel.length());
		audio.bed("wind", (0.16f + 0.6f * fast) * (1 - 0.6f * slow), true, 0.12f);
		audio.bed("score", 0.5f * (1 - 0.7f * slow), true, 0.02f);
		if (Float.isNaN(moan)) moan = 40;
		moan -= dt;
		if (moan < 0) {
			moan = 38 + 30 * (float) Math.random();
			audio.once("strider", 0.55f, 0.95f + 0.1f * (float) Math.random());
		}
	}

	private final Matrix4f m = new Matrix4f(), up = new Matrix4f(), lo = new Matrix4f();

	/** The big set pieces, drawn the same in shots and in play. */
	private void landscape() {
		float t = clock;
		for (int i = 0; i < 3; i++) {
			Vector3f b = world.monoliths[i];
			if (woken[i] >= 0) woken[i] += dt;
			float on = woken[i] < 0 ? 0 : smooth(0, 0.6f, woken[i]);
			m.translation(b).rotateY(1.2f + i).scale(1.05f);
			scene.batch("monolith").add(m, 1, canyonSun(i, b), 0.13f + 0.07f * (float) Math.sin(t * 1.3f + i) + 1.3f * on, 0);
			if (on > 0) {
				float burst = 1 + 5 * (float) Math.exp(-woken[i] * 1.5f);
				for (int n = 0; n < 5; n++) scene.particle(b.x, b.y + 9 + n * 46, b.z, 0.35f + n * 0.05f, 0, 60, 0, 0, 0.45f * burst, 1.15f * burst, 2.4f * burst, 0);
				scene.light(b.x, b.y + 5, b.z, 26, 0.6f * burst, 1.5f * burst, 3 * burst);
			} else if (b.distance(scene.camera) < 60) scene.light(b.x, b.y + 4, b.z, 9, 0.05f, 0.12f, 0.24f);
		}
		gate(t);
		strider(t);
	}

	private final float[] monolithSun = {-1, -1, -1};

	private float canyonSun(int i, Vector3f b) {
		if (monolithSun[i] < 0) monolithSun[i] = canyon.sunlight(b.x, b.y + 6, b.z, 4);
		return monolithSun[i];
	}

	private void gate(float t) {
		float z = Canyon.centre(Canyon.GATE_X);
		if (monoliths == 7) {
			if (gateAge < 0) audio.once("gate", 1, 1);
			gateAge = Math.max(0, gateAge) + dt;
		}
		float open = gateAge < 0 ? 0 : smooth(0.8f, 5, gateAge);
		int lit = Integer.bitCount(monoliths);
		for (int i = 0; i < 12; i++) {
			float seed = i * 1.7f, loose = 1 - open;
			float drift = loose * (4 + 3 * (float) Math.sin(seed * 3)), a = i * (float) Math.PI / 6 + t * lerp(0.004f, 0.10f, open);
			float bob = loose * (float) Math.sin(t * 0.35f + seed) * 1.6f;
			m.translation(Canyon.GATE_X + loose * 5 * (float) Math.sin(seed * 5), Canyon.GATE_Y + bob, z).rotateX(a).translate(0, 30 + drift, 0)
				.rotateX(loose * 0.35f * (float) Math.sin(seed * 2 + t * 0.12f)).rotateY(loose * 0.6f * (float) Math.sin(seed + t * 0.09f));
			scene.batch("gate").add(m, 1, 0.85f, 0.12f + (i < lit * 4 ? 0.7f : 0) + 1.6f * open, open > 0.5f ? 1 : 0);
		}
		if (open > 0) {
			float g = open * (finale >= 0 ? 1 + 0.25f * Math.max(0, clock - finale) : 1);
			scene.lens(Canyon.GATE_X, Canyon.GATE_Y, z, 15 * open, 0.3f);
			scene.light(Canyon.GATE_X - 6, Canyon.GATE_Y, z, 95, 4.5f * g, 2 * g, 0.8f * g);
			for (int i = 0; i < 150; i++) {
				float q = (i * 0.618f + t * 0.16f) % 1, a = i * 2.4f + t * 0.5f + (1 - q) * 3, r = 27 * (1 - q * 0.45f);
				float sy = (float) Math.sin(a), sz = (float) Math.cos(a), f = g * q * (1 - q) * 7;
				scene.particle(Canyon.GATE_X, Canyon.GATE_Y + sy * r, z + sz * r, 0.13f, 0, sz * 3.4f, -sy * 3.4f, 0, 2.4f * f, 1.05f * f, 0.4f * f, 0);
			}
		}
		// Broken stone hanging in the air around it.
		for (int i = 0; i < 16; i++) {
			float a = i * 2.39996f, r = 38 + 16 * ((i * 0.37f) % 1);
			float fx = Canyon.GATE_X + 14 * (float) Math.sin(i * 7.1f), fy = Canyon.GATE_Y + 6 + (float) Math.sin(a) * r * 0.7f + (float) Math.sin(t * 0.2f + i) * 1.4f, fz = z + (float) Math.cos(a) * r;
			if (fy < 66) continue;
			m.translation(fx, fy, fz).rotateXYZ(i + t * 0.03f, i * 2 + t * 0.05f, i * 3).scale(1.6f + 3 * ((i * 0.618f) % 1));
			scene.batch("rock/" + i % 6).add(m, 1, 0.9f, 0.1f + 0.5f * open, i);
		}
	}

	private final Vector3f strider = new Vector3f();

	public Vector3f striderAt() {
		return strider;
	}

	/** Something enormous, walking above the canyon with a row of feet on each rim. It does not care about you. */
	private void strider(float t) {
		float size = 5, x = -40 + (t * 2.1f + 190) % 620, z = Canyon.centre(Math.clamp(x, -80f, 480f));
		float base = 0, stride = 26, cycle = t * 2.1f / stride;
		for (int i = -5; i <= 5; i++) base += (Canyon.height(x + i * 14, z - 70) + Canyon.height(x + i * 14, z + 70)) / 22;
		float y = base + 48 + 1.6f * (float) Math.sin(cycle * 12.566f);
		m.translation(x, y, z).rotateY((float) Math.PI / 2).rotateZ(0.03f * (float) Math.sin(cycle * 6.283f)).scale(size * 0.62f);
		scene.batch("strider").add(m, 1, 1, 0.8f, 1);
		strider.set(x, y, z);
		Vector3f hip = new Vector3f(), foot = new Vector3f(), pole = new Vector3f();
		for (int i = 0; i < 6; i++) {
			float side = i % 2 == 0 ? 1 : -1, along = (i / 2 - 1) * 14;
			float p = cycle + (i % 2 == 0 ? 0 : 0.5f) + i / 2 * 0.33f, ph = p - (float) Math.floor(p), plant;
			float lift = 0;
			if (ph < 0.68f) plant = 0.34f - ph;
			else {
				float s = (ph - 0.68f) / 0.32f;
				plant = lerp(-0.34f, 0.34f, s * s * (3 - 2 * s));
				lift = 10 * (float) Math.sin(s * Math.PI);
			}
			hip.set(x + along, y - 3, z + side * 8);
			foot.set(x + along * 1.7f + plant * stride, 0, z + side * 70);
			foot.y = Canyon.height(foot.x, foot.z) + lift;
			pole.set(along * 0.03f, 1.1f, side);
			Figure.limb(hip, foot, 64, 68, pole, up, lo);
			scene.batch("limb").add(up.scale(size * 0.8f, 6.4f, size * 0.8f), 1, 1, 0.5f, 1);
			scene.batch("limb").add(lo.scale(size * 0.6f, 6.8f, size * 0.6f), 1, 1, 0.5f, 1);
		}
	}

	public boolean gateOpen() {
		return monoliths == 7;
	}

	public Vector3f monolithAt(int i) {
		return world.monoliths[i];
	}
}
