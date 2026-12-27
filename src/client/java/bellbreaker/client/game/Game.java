package bellbreaker.client.game;

import static bellbreaker.world.Noise.rand;
import static bellbreaker.world.Noise.lerp;
import static bellbreaker.world.Noise.smooth;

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
import bellbreaker.Foe;
import bellbreaker.Net;
import bellbreaker.Bellbreaker;
import bellbreaker.Story;
import bellbreaker.Walker;
import bellbreaker.client.render.Renderer;
import bellbreaker.client.render.Scene;
import bellbreaker.Moments;
import bellbreaker.client.world.Baked;
import bellbreaker.world.Canyon;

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
	public final Guide guide = new Guide();
	private Keepsakes things;
	private final Weather weather = new Weather();
	public Hero hero;
	public Foes foes;
	private final Map<Integer, Remote> remotes = new HashMap<>();
	private final List<float[]> holes = new ArrayList<>(); // xyz, strength, owner, age

	/** Shared clock in seconds, negative until the opening starts. */
	public float clock = -1;
	private boolean readySent, controlling, dropped;
	/** Even while travelling, odd while a fight is on; 8 once the gate is open. */
	public int stage;
	/** Seconds since the stage last changed. */
	public float stageAge = 99;
	private float stageAt = -999;
	/** Lost pieces everybody has found together, a bit each; and what the last pick was, for a line of text. */
	public int found, lastFind = -1;
	public float findAge = 99;
	/** Times this world has been finished, and the length and falls of this run. */
	public int seconds, falls;
	/** It is over, and there is nothing left to do but look around. */
	public boolean won;
	/** How far a throw has been wound up, 0 to 1, and whether the next one needs no winding. */
	public float charge;
	public boolean primed;
	private boolean winding;
	/** Seconds since a blow was dodged at the last moment. */
	public float dodgeAge = 99;
	private float skipMoment, sinceFind;
	private int skippedMoment = -1;
	/** Where they are, by name, and for how long. */
	public int region = -1;
	public float regionAge = 99;
	private static final float[] REGIONS = {-99, 84, 194, 262, 328};
	public float finale = -1, slowUntil = -1;
	/** Swing of each bell, and how hard it is still swinging. */
	private final float[] swing = new float[3];
	private final List<float[]> rings = new ArrayList<>(); // xyz, radius of each stomp's wave
	private float guard, pain, birds;
	private float gateAge = -1;
	private boolean skipped;
	private float skipHeld;
	/** Both powers are paid for in souls. A new pit also waits for the last one to close. */
	public static final float PIT_WAIT = 5;
	/** Seconds of standing still that closing a wound takes, and how far along that is. */
	private static final float MEND = 1.3f;
	public float mending;
	private float slowAsked = -9;
	private static final float SLAM_WAIT = 3;
	public float played, holeCooldown, slamCooldown;
	private long lastFrame;
	/** Tests raise this to play long stretches without drawing each frame. */
	public static int drawEvery = 1;
	/** Seconds left on the mark by the crosshair after a hit, and whether that hit finished something. */
	public float marked;
	public boolean felled;
	/** Time all but stops for a moment when a blow lands. */
	private float held;
	private int struck = -1;
	private int frames;
	private static final float FIXED_STEP = Float.parseFloat(System.getProperty("bellbreaker.step", "0"));
	private float poseTimer, dt;
	private final boolean[] down = new boolean[8], hit = new boolean[8];
	private final Vector3f camera = new Vector3f(), pivot = new Vector3f();
	private float zoom = 3.4f, fov = 62, blend = 1, moan = 20;

	private float scale = Float.parseFloat(System.getProperty("bellbreaker.scale", "0.62"));
	private final boolean fixedScale = System.getProperty("bellbreaker.scale") != null;
	private float ceiling = 0.85f, slowFrames, fastFrames;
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
		boolean here = mc.level != null && mc.player != null && Bellbreaker.isCanyon(mc.level);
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
		stageAt = s.stageAt();
		found = s.found();
		won = s.won();
		seconds = s.seconds();
		falls = s.falls();
		if (s.stage() != stage) {
			boolean onward = s.stage() == stage + 1;
			stage = s.stage();
			stageAge = clock - stageAt;
			skippedMoment = -1;
			if (stage == 0) region = -1;
			if (onward && stage % 2 == 0 && stage < 8) {
				audio.once("earn", 0.8f, 1);
				if (hero != null) fx.wave(hero.figure.pos, 0.4f);
			}
			if (stage != 8) gateAge = -1;
			if (stage == 0 && foes != null) foes.clear();
		}
		if (finale >= 0 && s.finale() < 0) stay();
		if (s.finale() >= 0 && finale < 0) audio.bed("finale", 1, false, 1);
		finale = s.finale();
		slowUntil = s.slowUntil();
	}

	public void pose(Net.Pose p) {
		Remote r = remotes.computeIfAbsent(p.player(), Remote::new);
		if (r.silence > 2 || r.figure.pos.distance(p.x(), p.y(), p.z()) > 12) { // sent somewhere else, not walked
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

	public void creatures(Net.Creatures c) {
		if (foes != null) foes.update(c, camera);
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
			case Net.Act.DROP -> {
				rocks.drop(a.target(), p, d.x);
				if (d.x > 0) audio.at("crack", new Vector3f(p).add(0, d.x, 0), camera, 0.35f, 1.1f, 40);
			}
			case Net.Act.GRAB -> {
				if (rock == null) return;
				rocks.grab(rock, a.player());
				if (rock.passed) {
					fx.sparks(rock.pos, 24, 3, 2.4f, 1.1f, 0.4f);
					audio.at("help", rock.pos, camera, 0.7f, 1.3f, 26);
				}
				fx.dust(rock.pos, 6, 1);
				audio.at("grab", rock.pos, camera, 0.8f, 1, 20);
			}
			case Net.Act.THROW -> {
				if (rock == null) return;
				rock.owner = a.player();
				rocks.launch(rock, p, d);
				if (rock.hard) {
					fx.wave(p, 0.15f);
					fx.sparks(p, 16, 4, 2.2f, 0.9f, 0.3f);
					audio.at("impact", p, camera, 0.45f, 1.5f, 24);
				}
				if (f != null) f.cast = 1;
				fx.dust(p, 5, 1.2f);
				audio.at("throw", p, camera, 0.9f, 1, 24);
			}
			case Net.Act.REST -> rocks.settle(a.target(), p);
			case Net.Act.KILLED -> {
				if (a.target() == struck) {
					marked = 0.3f;
					felled = true;
				}
				foes.killed(a.target(), p, d, camera);
			}
			case Net.Act.SPIT -> rocks.spit(a.target(), p, d);
			case Net.Act.BURST -> {
				if (a.target() >= 0 && a.target() < 7) foes.burst(a.target(), a.a() > 1, camera);
			}
			case Net.Act.STOMP -> {
				rings.add(new float[] {p.x, p.y, p.z, 1.5f});
				fx.dust(p, 40, 6);
				fx.shake(0.95f, p.distance(camera) * 0.5f);
				audio.at("impact", p, camera, 1, 0.75f, 60);
				Vector3f me = hero.figure.pos;
				if (Math.hypot(me.x - p.x, me.z - p.z) < 2.9f && Math.abs(me.y - p.y) < 5) wound(2, p, 13);
			}
			case Net.Act.RETURN -> {
				if (d.x > 0) { // helped up by a friend, where they lay
					audio.at("help", p, camera, 0.9f, 1, 24);
					fx.sparks(new Vector3f(p).add(0, 1, 0), 30, 3, 1.2f, 1.3f, 0.8f);
					if (mc.player != null && a.target() == mc.player.getId()) {
						pain = 0;
						guard = 2;
						hero.figure.act = Figure.Act.MOVE;
					}
					return;
				}
				if (mc.player == null || a.target() != mc.player.getId()) return;
				hero.reset(beside(p));
				pain = 0;
				guard = 1.5f;
				played = Math.min(played, 1.6f);
				blend = 0;
				scene.cut = true;
			}
			case Net.Act.ROAR -> {
				foes.roar();
				audio.once("roar", 1, 1);
				fx.shake(1, p.distance(camera) * 0.4f);
				fx.wave(p, 0.5f);
				fx.dust(new Vector3f(p.x, canyon.ground(p.x, p.y, p.z), p.z), 60, 9);
			}
			case Net.Act.BLAST -> {
				fx.sparks(p, 90, 9, 2.6f, 0.8f, 0.12f);
				fx.dust(p, 26, 6);
				fx.wave(p, 0.25f);
				fx.shake(0.8f, p.distance(camera));
				audio.at("blast", p, camera, 1, 0.92f + 0.16f * (float) Math.random(), 38);
				if (hero.figure.pos.distance(p) < 4.1f) {
					guide.hurtBy = Foe.BURSTER;
					wound(1, p, 12);
				}
			}
			case Net.Act.FIND -> {
				if (a.target() >= Keepsakes.NAMES.length) return;
				lastFind = a.target();
				findAge = 0;
				found |= 1 << a.target();
				Vector3f at = things.at(a.target());
				audio.once("find", 0.9f, 1);
				fx.sparks(at, 60, 4, 1.4f, 1.6f, 0.9f);
				fx.wave(at, 0.2f);
			}
			case Net.Act.HEAL -> {
				fx.sparks(new Vector3f(p).add(0, 1, 0), 34, 2.6f, 1.2f, 1.3f, 0.8f);
				fx.inhale(new Vector3f(p).add(0, 1, 0), 26, 2.5f, 0.9f, 1.1f, 0.8f);
				audio.at("help", p, camera, 0.9f, 1.1f, 24);
			}
			case Net.Act.HOLE -> {
				holes.add(new float[] {p.x, p.y, p.z, 0, a.player(), 0});
				fx.shake(0.5f, p.distance(camera));
				if (f != null) f.cast = 1;
				audio.at("hole", p, camera, 1, 1, 40);
			}
			case Net.Act.SLAM -> {
				float power = Math.clamp(d.x, 0.2f, 1f);
				fx.wave(p, power);
				fx.dust(p, 24, 5 * power + 2.5f);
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
				fx.dust(p, 8, 2);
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
			fx.sparks(r.pos, (int) (12 * p), 5 * p, 1.1f, 0.6f, 0.3f);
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
	public void bell(Rocks.Rock r, int i) {
		float speed = r.vel.length();
		swing[i] = Math.min(1.2f, swing[i] + speed / 40);
		Vector3f at = new Vector3f(world.bells[i]).add(0, Rocks.BELL_HEIGHT, 0);
		audio.at("bell", at, camera, Math.min(1, 0.35f + speed / 50), 1.12f - i * 0.1f, 110);
		if (speed > 20) fx.wave(at, 0.5f);
		if (stage == i * 2 && mc.player != null && r.owner == mc.player.getId()) {
			ClientPlayNetworking.send(new Net.Act(r.owner, Net.Act.BELL, i, 0, 0, 0, 0, 0, 0));
			if (busy(i)) guide.tooBusy();
		}
	}

	@Override
	public void shatter(Rocks.Rock r) {
		float p = Math.min(1, r.vel.length() / 26);
		fx.dust(r.pos, 12, 2 + 2 * p);
		audio.at("rock", r.pos, camera, 0.4f + 0.5f * p, 1.2f - 0.25f * r.scale, 24);
		if (r.owner == Rocks.HOSTILE && hero.figure.pos.distance(r.pos) < 1.4f + r.scale) wound(1, r.pos, 8);
	}

	@Override
	public boolean strike(Rocks.Rock r) {
		float size = r.scale * 0.72f;
		if (r.owner == Rocks.HOSTILE) {
			if (new Vector3f(hero.figure.pos).add(0, 1, 0).distance(r.pos) >= 0.75f + size) return false;
			if (hero.figure.dashing) dodged();
			else guide.hurtBy = Foe.LOBBER;
			return !hero.figure.dashing;
		}
		boolean mine = mc.player != null && r.owner == mc.player.getId();
		float speed = r.vel.length();
		if (speed < 7) return false;
		Foes.View v = foes.touched(r.pos, size);
		int power = rocks.spat(r) ? 2 : 1;
		if (v != null && v.id == r.through) return false;
		if (v != null) {
			boolean shield = power == 1 && Foe.armoured(v.kind) && v.state != Foe.STUNNED && (r.vel.x * Math.sin(v.yaw) + r.vel.z * Math.cos(v.yaw)) / speed < 0.25;
			if (shield) {
				audio.at("horn", r.pos, camera, 0.8f, 0.8f, 26);
				fx.sparks(r.pos, 14, 4, 1.4f, 0.8f, 0.4f);
			} else foes.splash(r.pos, 14);
			if (mine) ClientPlayNetworking.send(new Net.Act(r.owner, Net.Act.HIT, v.id, power, 0, 0, r.vel.x, r.vel.y, r.vel.z));
			if (power > 1) smash(r.pos);
			fx.shake(0.15f, 0);
			if (mine && !shield) landed(v.id, r.hard ? 2 : power);
			// With full weight behind it a stone goes through the small ones and keeps going.
			r.through = v.id;
			return !r.hard || shield || Foe.armoured(v.kind) || power > 1;
		}
		int part = foes.soft(r.pos, size);
		if (part < 0) return false;
		if (mine) ClientPlayNetworking.send(new Net.Act(r.owner, Net.Act.SAC, part, power > 1 ? 3 : r.hard ? 2 : 1, 0, 0, 0, 0, 0));
		if (power > 1) smash(r.pos);
		if (mine) landed(-1, r.hard ? 2 : power);
		return true;
	}

	@Override
	public void landed(Rocks.Rock r) {
		fx.dust(r.pos, 8, 1.6f);
		audio.at("rock", r.pos, camera, 0.6f, 1.2f - 0.25f * r.scale, 26);
		if (hero.figure.pos.distance(r.pos) < 1.2f + r.scale) {
			guide.hurtBy = Foe.LOBBER;
			wound(1, r.pos, 8);
		}
	}

	private void landed(int foe, int power) {
		struck = foe;
		marked = 0.22f;
		felled = false;
		held = power > 1 ? 0.09f : 0.045f;
	}

	/** A returned stone going to pieces. */
	private void smash(Vector3f at) {
		fx.dust(at, 34, 6);
		fx.sparks(at, 26, 9, 1.5f, 0.75f, 0.3f);
		fx.shake(0.45f, at.distance(camera) * 0.4f);
		audio.at("crack", at, camera, 1, 0.7f, 45);
	}

	/** Dashed through something that would have hurt: the next dash and the next full throw are free. */
	private void dodged() {
		if (guard > 0 || dodgeAge < 0.6f) return;
		guard = 0.5f;
		dodgeAge = 0;
		primed = true;
		held = 0.13f;
		hero.refresh();
		audio.once("dodge", 0.8f, 1);
		fx.wave(hero.figure.pos, 0.12f);
		fx.sparks(new Vector3f(hero.figure.pos).add(0, 1, 0), 22, 4, 1.2f, 1.5f, 2.2f);
	}

	/** Something got through. The server keeps count; this client decides whether it was touched at all. */
	private void wound(int amount, Vector3f from, float knock) {
		if (guard > 0 || down() > 0 || !controlling || moment() != 0) return;
		if (hero.figure.slamming) return;
		if (hero.figure.dashing) {
			dodged();
			return;
		}
		guard = 1;
		pain = 1;
		hero.knock(from, knock);
		fx.shake(0.7f, 0);
		audio.once("hurt", 0.9f, 1);
		ClientPlayNetworking.send(new Net.Act(0, Net.Act.HURT, amount, 0, 0, 0, 0, 0, 0));
	}

	/** True when a wave along the ground is about to arrive. */
	public boolean waveAhead() {
		for (float[] w : rings) {
			float d = (float) Math.hypot(hero.figure.pos.x - w[0], hero.figure.pos.z - w[2]) - w[3];
			if (d > 0.6f && d < 4) return true;
		}
		return false;
	}

	/** Names of the things out there, for the text. */
	public String findName() {
		return Keepsakes.NAMES[lastFind];
	}

	/** Where a point appears on a picture w by h, with 1 in z if it is in front of the camera. */
	public Vector3f onScreen(Vector3f at, int w, int h) {
		Vector3f v = new Vector3f(at).sub(scene.camera), right = new Vector3f(scene.forward).cross(scene.up).normalize(), top = new Vector3f(right).cross(scene.forward);
		float depth = v.dot(scene.forward), k = h * 0.5f / (float) Math.tan(Math.toRadians(scene.fov) / 2) / Math.max(0.1f, Math.abs(depth));
		return new Vector3f(w * 0.5f + v.dot(right) * k, h * 0.5f - v.dot(top) * k, depth > 0.1f ? 1 : -1);
	}

	/** Everyone else who is here: name, where, and seconds until they are back up. */
	public record Friend(String name, Vector3f at, int health, float down) {}

	public List<Friend> friends() {
		List<Friend> out = new ArrayList<>();
		if (mc.level == null) return out;
		for (AbstractClientPlayer p : mc.level.players()) {
			Remote r = remotes.get(p.getId());
			if (p == mc.player || r == null || r.silence > 4) continue;
			Net.Life l = foes.lives.get(p.getId());
			out.add(new Friend(p.getGameProfile().name(), r.figure.pos, l == null ? 5 : l.health(), l == null ? 0 : l.down()));
		}
		return out;
	}

	private int grace;

	public int mostHealth() {
		if (stage != 7) grace = 0;
		else if (foes.boss != null) grace = foes.boss.grace();
		return 5 + Integer.bitCount(found) / 3 + grace;
	}

	/** Standing close enough to a bell to throw at it. */
	public boolean beside(int bell) {
		return hero.figure.pos.distance(world.bells[bell]) < 26;
	}

	/** Something is close enough to matter. */
	public boolean fighting() {
		for (Foes.View v : foes.all.values()) if (v.pos.distance(hero.figure.pos) < 32) return true;
		return false;
	}

	/** Where to go next, or null in a fight. */
	public Vector3f goal() {
		if (stage == 3) return world.bells[1];
		if (stage % 2 == 1 || won) return null;
		return stage < 6 ? world.bells[stage / 2] : new Vector3f(Canyon.GATE_X, Canyon.GATE_Y, Canyon.centre(Canyon.GATE_X));
	}

	/** Standing by a bell that has creatures around it. */
	public boolean busy(int bell) {
		Vector3f b = world.bells[bell];
		if (hero.figure.pos.distance(b) > 22) return false;
		for (Foes.View v : foes.all.values()) if (v.pos.distance(b) < 45 && (bell != 1 || v.pos.y > b.y - 2)) return true;
		return false;
	}

	/** Seconds until this player is back up, or 0. */
	public float down() {
		Net.Life l = foes == null || mc.player == null ? null : foes.lives.get(mc.player.getId());
		return l == null ? 0 : l.down();
	}

	public int health() {
		Net.Life l = foes == null || mc.player == null ? null : foes.lives.get(mc.player.getId());
		return l == null ? 5 : l.health();
	}

	/** Souls in the meter, out of 100. */
	public int soul() {
		Net.Life l = foes == null || mc.player == null ? null : foes.lives.get(mc.player.getId());
		return l == null ? 0 : l.soul();
	}

	/** How far along closing a wound is, from 0 to 1. */
	public float mended() {
		return Math.max(0, mending / MEND);
	}

	/** Everything alive that can hurt the player just by touching them. */
	private void dangers(float d) {
		guard -= d;
		pain = Math.max(0, pain - dt * 1.3f);
		Vector3f chest = new Vector3f(hero.figure.pos).add(0, 0.95f, 0);
		for (Foes.View v : foes.all.values()) {
			if (v.state != Foe.ATTACK) continue;
			float reach = switch (v.kind) {
				case Foe.CRAWLER -> 1.05f;
				case Foe.KITE -> 1.35f;
				case Foe.BULL -> 3;
				case Foe.DELVER -> 2.1f;
				default -> 1.75f;
			};
			boolean big = Foe.armoured(v.kind);
			if (v.pos.distance(chest) < reach && moment() == 0 && guard <= 0 && !hero.figure.dashing) guide.hurtBy = v.kind;
			if (v.pos.distance(chest) < reach) wound(big ? 2 : 1, v.pos, v.kind == Foe.BULL ? 20 : big ? 15 : 7);
		}
		for (int i = rings.size() - 1; i >= 0; i--) {
			float[] w = rings.get(i);
			w[3] += Walker.WAVE_SPEED * d;
			if (w[3] > Walker.WAVE_REACH) {
				rings.remove(i);
				continue;
			}
			float fade = 1 - w[3] / Walker.WAVE_REACH;
			scene.shock(w[0], w[1], w[2], w[3]);
			int puffs = (int) (d * 60 * 9 + Math.random());
			for (int n = 0; n < puffs; n++) {
				double a = Math.random() * Math.PI * 2;
				float x = w[0] + (float) Math.cos(a) * w[3], z = w[2] + (float) Math.sin(a) * w[3], y = canyon.ground(x, w[1] + 4, z);
				fx.add(x, y + 0.2f, z, (float) Math.cos(a) * 6, 1.5f + 2 * fade, (float) Math.sin(a) * 6, 0.7f, 0.35f + 0.5f * fade, 0.9f, 1, 0.34f, 0.25f, 0.17f);
			}
			float away = (float) Math.hypot(hero.figure.pos.x - w[0], hero.figure.pos.z - w[2]);
			if (Math.abs(away - w[3]) < 0.8f && hero.figure.pos.y < canyon.ground(hero.figure.pos.x, w[1] + 4, hero.figure.pos.z) + 0.55f) wound(1, new Vector3f(w[0], w[1], w[2]), 9);
		}
	}

	private void stay() {
		hero.reset(beside(canyon.checkpoint(8)));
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
			Figure f = p == mc.player ? hero.figure : remotes.computeIfAbsent(p.getId(), Remote::new).figure;
			f.dye = out.size() & 3;
			out.add(f);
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
		if (frames++ % drawEvery == 0) renderer.render(scene, main);
	}

	private void begin() {
		world = Baked.start().join();
		canyon = world.canyon;
		fx.canyon = canyon;
		rocks = new Rocks(world);
		director = new Director(canyon);
		hero = new Hero(mc.player.getId(), canyon);
		foes = new Foes(canyon, fx, audio);
		things = new Keepsakes(canyon);
		hero.reset(start());
		mc.player.setYRot(-90);
		mc.player.setXRot(4);
	}

	/** Side by side on the ledge, or wherever the journey had got to. */
	private Vector3f start() {
		return stage < 1 ? director.slot(slotOf(mc.player.getId())) : beside(canyon.checkpoint(stage));
	}

	/** A place of one's own next to a checkpoint, so that nobody comes back inside somebody else. */
	private Vector3f beside(Vector3f at) {
		int slot = slotOf(mc.player.getId());
		if (slot == 0) return at;
		float a = slot * 2.4f, far = 1.5f + 0.25f * slot, x = at.x + far * (float) Math.cos(a), z = at.z + far * (float) Math.sin(a), y = canyon.ground(x, at.y + 1.5f, z);
		return Math.abs(y - at.y) > 1.2f || canyon.density(x, y + 1, z) > -0.4f ? at : new Vector3f(x, y, z);
	}

	/** Trades sharpness for smoothness: drops resolution quickly when frames run long, climbs back carefully. */
	private void adaptScale(float real) {
		if (fixedScale || mc.isPaused() || real > 0.25f) return;
		float goal = 1f / Math.clamp(mc.options.framerateLimit().get(), 20, 60);
		// Below half size the picture suffers more than a steady 40 frames would.
		if (scale <= 0.5f) goal = Math.max(goal, 1 / 40f);
		if (real > goal * 1.12f) {
			slowFrames += real;
			fastFrames = 0;
		} else {
			slowFrames = Math.max(0, slowFrames - real * 1.5f);
			fastFrames += real;
		}
		if (slowFrames > 0.5f && scale > 0.4f) {
			if (fastFrames == 0) ceiling = Math.max(0.4f, scale - 0.02f);
			scale = Math.max(0.4f, scale - (frameMs > goal * 1500 ? 0.1f : 0.04f));
			slowFrames = 0;
		} else if (fastFrames > 3 && scale < ceiling - 0.03f) {
			scale = Math.min(ceiling, scale + 0.04f);
			fastFrames = 0;
		} else if (fastFrames > 25) {
			ceiling = Math.min(0.85f, ceiling + 0.06f);
			fastFrames = 0;
		}
	}

	public String stats() {
		return String.format(java.util.Locale.ROOT, "%.1f ms  %s", frameMs, renderer == null ? "" : renderer.describe());
	}

	private static final int JUMP = 0, SHIFT = 1, ATTACK = 2, USE = 3, HOLE = 4, SLOW = 5, HEAL = 6;

	private final int[] seen = new int[8];
	private final boolean[] tapped = new boolean[8];

	private KeyMapping[] keys() {
		var o = mc.options;
		return new KeyMapping[] {o.keyJump, o.keyShift, o.keyAttack, o.keyUse, o.keyDrop, o.keySwapOffhand, o.keyInventory};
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
			audio.cut();
			hero.reset(start());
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
		director.finale(k, dt, scene, cast(), fx, audio, found, things);
		if (scene.mode == Scene.Mode.WORLD) {
			landscape();
			rocks.draw(scene, scene.camera);
			fx.ambient(scene.camera, dt * 3);
			fx.step(dt, scene, canyon);
		}
		camera.set(scene.camera);
		// Everything but the ending's own music and sounds makes way.
		for (String bed : BEDS) audio.bed(bed, 0, true, 0.03f);
	}

	private static final String[] BEDS = {"wind", "score", "score_storm", "score_dusk", "fight", "boss", "rain", "sand", "hum"};

	/** Which short scene has the screen, or 0. */
	public int moment() {
		if (!controlling || foes == null) return 0;
		if (foes.dying >= 0 && foes.dying < Moments.FALL && stage == 7) return skippedMoment == Director.FALL ? 0 : Director.FALL;
		return stageAge >= 0 && stageAge < Moments.opening(stage) && skippedMoment != stage ? stage : 0;
	}

	private float momentAge(int kind) {
		return kind == Director.FALL ? foes.dying : stageAge;
	}

	/** 0 to 1 while the skip key is held during a short scene. */
	public float momentSkip() {
		return Math.min(1, skipMoment / 0.5f);
	}

	private boolean showing;

	private void play() {
		if (!controlling) {
			controlling = true;
			if (dropped) {
				dropped = false;
				hero.reset(start());
				hero.figure.grounded = false;
				hero.figure.pos.y += 60;
				hero.figure.slamming = true;
				hero.figure.vel.set(0, -45, 0);
			}
			for (Remote r : remotes.values()) r.figure.act = Figure.Act.MOVE;
			hero.figure.act = Figure.Act.MOVE;
		}
		played += dt;
		stageAge = stageAt < -900 ? 99 + played : clock - stageAt;
		findAge += dt;
		dodgeAge += dt;
		regionAge += dt;
		sinceFind -= dt;
		int show = moment();
		if (show != 0) {
			skipMoment = down[JUMP] && momentAge(show) > 0.3f ? skipMoment + dt : 0;
			if (skipMoment > 0.5f) {
				skippedMoment = show;
				audio.cut();
				scene.cut = true;
				show = 0;
			}
		} else skipMoment = 0;
		if (show != 0) showing = true;
		else if (showing) {
			showing = false;
			scene.cut = true;
			blend = 0;
		}
		float slow = smooth(slowUntil, slowUntil - 0.7f, clock) * (clock < slowUntil ? 1 : 0);
		marked = Math.max(0, marked - dt);
		held = Math.max(0, held - dt);
		float beat = held > 0 ? 0.12f : 1;
		float simDt = dt * (1 - 0.76f * slow) * beat, selfDt = dt * beat; // people are not slowed, nor is what they throw
		scene.time = clock;
		scene.slow = slow;
		scene.bars = Math.max(0, 1 - played * 0.8f);
		holeCooldown = Math.max(0, holeCooldown - dt);
		slamCooldown = Math.max(0, slamCooldown - dt);

		Figure me = hero.figure;
		me.aimHeading = -(float) Math.toRadians(mc.player.getYRot());
		me.aimPitch = -(float) Math.toRadians(mc.player.getXRot());
		float fallen = down();
		hero.draught = stage >= 3;
		hero.ahead = won ? Canyon.GATE_X - 12 : Canyon.shutAhead(stage);
		hero.behind = Canyon.shutBehind(stage);
		if (fallen > 0) {
			hero.reeling = 0.1f;
			me.gliding = me.slamming = false;
		}
		me.act = fallen > 0 && me.grounded ? Figure.Act.KNEEL : Figure.Act.MOVE;
		if (show == 0) control(selfDt);
		else {
			hero.step(selfDt, 0, 0, false, false, false);
			me.holding = held() != null;
			winding = false;
			charge = 0;
		}
		me.ao = lerp(me.ao, world.occlusion(me.pos.x, me.pos.y + 1, me.pos.z, new Vector3f(0, 1, 0)), Math.min(1, dt * 3));
		me.sun = lerp(me.sun, canyon.sunlight(me.pos.x, me.pos.y + 1.2f, me.pos.z, 1), Math.min(1, dt * 7));
		me.animate(selfDt, clock, canyon);
		if (me.footfall()) {
			boolean wet = me.pos.y < Canyon.WATER + 0.1f;
			audio.once(wet ? "splash" : "step", 0.16f + 0.02f * me.speed(), 0.9f + 0.2f * (float) Math.random());
			if (me.speed() > 9) fx.dust(me.pos, 2, 0.5f);
		}
		cast();
		view();
		adjust();
		weather.step(dt, clock, stage, me.pos.x, scene, canyon, audio);
		if (show != 0) {
			director.moment(show, momentAge(show), show == Director.FALL ? Moments.FALL : Moments.opening(show), dt, scene, fx, audio, show < 7 ? bellAt(show / 2) : null, foes);
			camera.set(scene.camera);
		}
		me.draw(scene, 0);
		foes.step(dt, camera);
		dangers(simDt);
		scene.hurt = Math.max(pain, 0.45f * smooth(2.2f, 0.8f, health()) * (0.8f + 0.2f * (float) Math.sin(clock * 5)));
		scene.black = Math.max(scene.black, fallen > 0 ? smooth(1.4f, 0.3f, fallen) : 1 - smooth(0, 0.8f, played < 1.7f && stage > 0 ? played : 9));
		for (var e : remotes.entrySet()) other(e.getValue(), selfDt);

		for (int i = holes.size() - 1; i >= 0; i--) hole(holes.get(i), i, simDt);
		rocks.step(simDt, selfDt, this::figure, holes, this);
		landscape();
		if (show != 0) scene.shadowFocus.set(show == 7 || show == Director.FALL ? me.pos : director.focus);
		lost();
		guide.step(dt, this, audio);
		rocks.draw(scene, scene.camera);
		weather.draw(clock, scene, canyon, fx, simDt);
		fx.ambient(scene.camera, simDt * (stage == 6 || stage == 7 ? 3 : 1));
		fx.step(simDt, scene, canyon);
		applyShake();
		sendPose();
		ambience(slow);

		if (stage == 8 && !won && show == 0 && me.pos.distance(Canyon.GATE_X, Canyon.GATE_Y, Canyon.centre(Canyon.GATE_X)) < 30 && gateAge > 3) {
			ClientPlayNetworking.send(new Net.Act(0, Net.Act.GATE, 0, 0, 0, 0, 0, 0, 0));
			gateAge = 3;
		}
	}

	/** The lost pieces: drawn, humming when close, and picked up by touch. */
	private void lost() {
		Figure me = hero.figure;
		int near = things.draw(clock, scene, me.pos, found);
		float d = near < 0 ? 99 : things.at(near).distance(new Vector3f(me.pos).add(0, 1, 0));
		audio.bed("hum", moment() == 0 ? 0.55f * smooth(34, 5, d) : 0, true, 0.08f);
		if (d < 2.1f && sinceFind < 0 && down() <= 0) {
			sinceFind = 1;
			ClientPlayNetworking.send(new Net.Act(0, Net.Act.FIND, near, 0, 0, 0, 0, 0, 0));
		}
		int at = 0;
		for (int i = 0; i < REGIONS.length; i++) if (me.pos.x > REGIONS[i]) at = i;
		if (at > region && moment() == 0) {
			if (region >= 0 || at == 0 && stage == 0) regionAge = 0;
			region = at;
		}
	}

	private Rocks.Rock held() {
		for (Rocks.Rock r : rocks.all) if (r.state == Rocks.HELD && r.owner == mc.player.getId()) return r;
		return null;
	}

	private float wantsDash;

	private void control(float d) {
		Figure me = hero.figure;
		var o = mc.options;
		boolean free = mc.gui.screen() == null;
		float fwd = free ? (o.keyUp.isDown() ? 1 : 0) - (o.keyDown.isDown() ? 1 : 0) : 0, side = free ? (o.keyRight.isDown() ? 1 : 0) - (o.keyLeft.isDown() ? 1 : 0) : 0;
		float cp = (float) Math.cos(me.aimPitch);
		Vector3f aim = new Vector3f((float) Math.sin(me.aimHeading) * cp, (float) Math.sin(me.aimPitch), (float) Math.cos(me.aimHeading) * cp);
		if (down() > 0) {
			Rocks.Rock dropped = held();
			if (dropped != null) send(Net.Act.THROW, dropped.id, dropped.pos, new Vector3f());
			hero.step(d, 0, 0, false, false, false);
			return;
		}
		if (hit[SHIFT]) {
			if (!me.grounded && aim.y < -0.45f && slamCooldown <= 0 && guide.knows("slam")) {
				me.slamming = true;
				slamCooldown = SLAM_WAIT;
				audio.once("whoosh", 0.7f, 0.8f);
			}
			else wantsDash = 0.18f; // a press that comes a little early still counts
		}
		wantsDash -= d;
		if (wantsDash > 0 && hero.dash(fwd, side, aim)) {
			wantsDash = 0;
			send(Net.Act.DASH, 0, me.pos, new Vector3f(me.vel).mul(0.1f));
		}
		// Closing a wound: stand there and hold the key. Getting hit spoils it, and nothing is spent.
		boolean mend = down[HEAL] && me.grounded && !me.dashing && pain < 0.6f && soul() >= Story.SPEND && health() < mostHealth();
		if (mend) {
			fwd = side = 0;
			mending += d;
			if (Math.random() < d * 40) fx.inhale(new Vector3f(me.pos).add(0, 1, 0), 2, 2.2f, 0.9f, 1.1f, 0.8f);
			if (mending >= MEND) {
				mending = -0.35f; // until the server has caught up
				send(Net.Act.HEAL, 0, me.pos, new Vector3f());
			}
		} else mending = Math.min(0, mending + d);
		if (hit[HEAL] && !mend) guide.cannotHeal(this);
		float power = hero.step(d, fwd, side, free && !o.keySprint.isDown(), hit[JUMP], down[JUMP]);
		if (hero.leapt) {
			fx.wave(me.pos, 0.1f);
			fx.dust(me.pos, 10, 2);
			audio.once("dash", 0.4f, 1.3f);
		}
		if (power > 0.35f) { // nothing gets at them in the moment they land
			guard = Math.max(guard, 0.45f);
			held = 0.05f + 0.05f * power;
			fov += 7 * power;
			fx.sparks(new Vector3f(me.pos).add(0, 0.3f, 0), Math.round(40 * power), 9 * power, 2.4f, 1.1f, 0.4f);
		}
		if (power > 0) send(Net.Act.SLAM, 0, me.pos, new Vector3f(power, 0, 0));

		Rocks.Rock mine = held();
		me.holding = mine != null;
		rocks.aimed = mine == null ? rocks.find(camera, aim, me.pos, 24, me.id) : null;
		if (hit[USE]) {
			if (mine != null) send(Net.Act.THROW, mine.id, mine.pos, new Vector3f(aim).mul(4).add(0, 2, 0));
			else {
				Rocks.Rock r = rocks.aimed;
				if (r != null) send(Net.Act.GRAB, r.id, r.pos, new Vector3f());
				else {
					guide.empty();
					audio.once("grab", 0.25f, 0.6f);
				}
			}
		}
		if (hit[ATTACK] && mine != null) {
			winding = true;
			charge = primed ? 1 : 0;
		}
		if (mine == null) {
			winding = false;
			charge = 0;
		}
		boolean let = winding && !down[ATTACK];
		if (winding && !let && charge < 1) {
			charge = Math.min(1, charge + d / 0.6f);
			if (charge == 1) {
				audio.once("charge", 0.6f, 1);
				fx.sparks(mine.pos, 18, 2.5f, 2.4f, 1.1f, 0.35f);
			}
		}
		if (hit[ATTACK] || let) {
			if (let) {
				winding = false;
				float t = canyon.raycast(camera.x, camera.y, camera.z, aim.x, aim.y, aim.z, 140);
				boolean full = charge >= 1;
				primed &= !full;
				float speed = full ? 74 : 30 + 16 * charge;
				Vector3f to = foes.target(camera, aim, speed);
				if (to == null) to = new Vector3f(camera).fma(bellAhead(aim, t), aim);
				Vector3f v = to.sub(mine.pos, new Vector3f());
				guide.threw = true;
				float time = v.length() / speed;
				// Aimed high enough to arrive on the crosshair, up to a point: a flick of the wrist only carries so far.
				v.normalize(speed).add(0, 7.5f * Math.min(time, full ? 2 : 0.75f), 0);
				send(Net.Act.THROW, mine.id, mine.pos, v);
				fx.shake(full ? 0.5f : 0.22f, 0);
				fov -= full ? 8 : 3.5f;
				charge = 0;
			}
		}
		if (hit[HOLE] && guide.knows("pit") && soul() < Story.SPEND) guide.noSouls();
		if (hit[HOLE] && holeCooldown <= 0 && guide.knows("pit") && soul() >= Story.SPEND) {
			holeCooldown = PIT_WAIT;
			float t = Math.max(5, canyon.raycast(camera.x, camera.y, camera.z, aim.x, aim.y, aim.z, 26) - 3.5f);
			send(Net.Act.HOLE, 0, new Vector3f(camera).fma(t, aim).add(0, 1, 0), aim);
		}
		if (hit[SLOW] && guide.knows("slow") && clock > slowUntil && soul() < Story.SPEND) guide.noSouls();
		else if (hit[SLOW] && guide.knows("slow") && clock > Math.max(slowUntil, slowAsked + 1)) {
			slowAsked = clock;
			send(Net.Act.SLOW, 0, me.pos, aim);
		}
	}

	/** Distance along the crosshair to a bell, or the given maximum. */
	private float bellAhead(Vector3f aim, float max) {
		for (Vector3f b : world.bells) {
			Vector3f d = new Vector3f(b).add(0, Rocks.BELL_HEIGHT, 0).sub(camera);
			float t = d.dot(aim);
			if (t > 0 && t < max && d.lengthSquared() - t * t < 2.6f) max = t;
		}
		return max;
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
		float size = 2.5f * h[3] * (1 - 0.75f * smooth(life - 0.35f, life, age)) * (1 + 0.04f * (float) Math.sin(age * 23));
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
		if (dist < 9 && dist > 1) me.vel.fma(d * 60 * h[3] / (dist + 2), new Vector3f(p).sub(me.pos).normalize());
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
		if (camera.distanceSquared(f.pos.x, f.pos.y + 1.2f, f.pos.z) > 1.7f) f.draw(scene, 0);
	}

	private void sendPose() {
		poseTimer -= dt;
		if (poseTimer > 0) return;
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
		if (eye.y < Canyon.WATER + 0.3f && canyon.density(eye.x, Canyon.WATER + 0.3f, eye.z) < 0) eye.y = Canyon.WATER + 0.3f;
		fov = lerp(fov, 62 + 16 * fast + (me.holding ? -4 - 7 * charge : 0), Math.min(1, dt * 5));
		camera.set(eye);
		scene.camera.set(eye);
		scene.forward.set(aim);
		scene.fov = fov;
		scene.speed = 0.55f * smooth(16, 34, me.vel.length());
		scene.aberration = 0.5f * scene.slow;
	}

	private float openness = 1;

	/** Eyes get used to the dark at the bottom of the canyon. */
	private void adjust() {
		float lit = 0;
		for (int i = 0; i < 5; i++) {
			float t = i * i * 2.2f;
			float x = pivot.x + scene.forward.x * t, z = pivot.z + scene.forward.z * t;
			lit += canyon.sunlight(x, canyon.ground(x, pivot.y + 3, z) + 1, z, 1) / 5;
		}
		openness = played < 0.2f ? lit : lerp(openness, lit, Math.min(1, dt * 0.9f));
		scene.exposure = lerp(1.75f, 1, smooth(0, 0.75f, openness));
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
		scene.forward.add(a * bellbreaker.world.Noise.n3(t, 1, 3), a * bellbreaker.world.Noise.n3(2, t, 5), a * bellbreaker.world.Noise.n3(4, 6, t)).normalize();
	}

	private void ambience(float slow) {
		Figure me = hero.figure;
		float fast = smooth(6, 34, me.vel.length());
		audio.bed("wind", (0.16f + 0.6f * fast) * (1 - 0.6f * slow), true, 0.12f);
		boolean fighting = stage % 2 == 1 || !foes.all.isEmpty();
		// Scenes bring their own sound; the rest steps back for them.
		float room = moment() != 0 ? 0.25f : 1, calm = (fighting ? 0.2f : 0.5f) * (1 - 0.7f * slow) * room;
		boolean boss = stage == 7, storm = stage == 2 && me.pos.x > 150 || stage == 3, dusk = stage == 6 || stage == 7;
		audio.bed("score", storm || dusk ? 0 : calm, true, 0.02f);
		audio.bed("score_storm", storm ? calm * 1.1f : 0, true, 0.02f);
		audio.bed("score_dusk", dusk ? calm * 1.1f : 0, true, 0.02f);
		audio.bed("fight", fighting && !boss ? (stage % 2 == 1 ? 0.5f : 0.32f) * (1 - 0.6f * slow) * room : 0, true, fighting ? 0.05f : 0.015f);
		audio.bed("boss", boss && foes.dying < 0 ? 0.6f * (1 - 0.6f * slow) * (moment() != 0 ? stageAge > 4.6f ? 0.8f : 0 : 1) : 0, true, 0.06f);
		audio.bed("rain", 0.42f * weather.rain() * (1 - 0.5f * slow), true, 0.05f);
		audio.bed("sand", 0.4f * weather.sand() * (1 - 0.5f * slow), true, 0.05f);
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
			Vector3f b = world.bells[i];
			swing[i] *= (float) Math.exp(-dt * 0.35f);
			m.translation(b).rotateY(0.35f + i * 0.5f);
			scene.batch("frame").add(m, 1, bellSun(i, b), 0, 2);
			m.translate(0.02f, 6.95f, 0).rotateX(0.42f * swing[i] * (float) Math.sin(t * 2.3f) + 0.012f * (float) Math.sin(t * 0.7f + i));
			scene.batch("bell").add(m, 1, bellSun(i, b), 0, 1);
		}
		if (stage >= 3) draught(t);
		shut(t, hero.ahead, -1);
		shut(t, hero.behind, 1);
		if (finale < 0) flock(t);
		gate(t);
		if (stage < 7 && !foes.bossDead) strider(t);
		scene.shadowFocus.set(hero.figure.pos).fma(5, new Vector3f(scene.forward).setComponent(1, 0));
		scene.body.set(hero.figure.pos);
		scene.bodyShown = true;
		foes.cleared = moment() == 8;
		foes.draw(scene);
		if (foes.boss != null) {
			scene.farFocus.set(foes.boss.x(), foes.boss.y() - 6, foes.boss.z());
			scene.shadowReach = 46;
		}
	}

	private final float[] bellSun = {-1, -1, -1};

	private float bellSun(int i, Vector3f b) {
		if (bellSun[i] < 0) bellSun[i] = canyon.sunlight(b.x, b.y + 6, b.z, 4);
		return bellSun[i];
	}

	/** Dust carried up beside the second bell's pillar: soft, slow billows with grit flying up through them. */
	private void draught(float t) {
		float z = Canyon.draughtZ(), far = (float) Math.hypot(scene.camera.x - Canyon.DRAUGHT_X, scene.camera.z - z);
		if (far > 120) return;
		float low = canyon.ground(Canyon.DRAUGHT_X, 80, z), span = Canyon.DRAUGHT_TOP - low + 2, there = smooth(120, 90, far);
		for (int i = 0; i < 30; i++) {
			float q = (rand(i, 1, 61) + t * (0.055f + 0.03f * rand(i, 2, 61))) % 1, a = rand(i, 3, 61) * 6.283f + q * 2.6f, r = (0.6f + 3.2f * rand(i, 4, 61)) * (0.7f + 0.7f * q);
			float fade = there * smooth(0, 0.14f, q) * smooth(1, 0.6f, q), y = low + q * span;
			scene.particle(Canyon.DRAUGHT_X + (float) Math.cos(a) * r, y, z + (float) Math.sin(a) * r, 1.7f + 2.6f * q, 0, 0, 0, Scene.smoke(i), 0.115f * fade, 0.078f * fade, 0.054f * fade, 0.15f * fade);
		}
		for (int i = 0; i < 46; i++) {
			float q = (rand(i, 5, 61) + t * (0.16f + 0.1f * rand(i, 6, 61))) % 1, a = rand(i, 7, 61) * 6.283f + q * 5, r = 1 + 4.5f * rand(i, 8, 61), fade = there * smooth(0, 0.1f, q) * smooth(1, 0.7f, q);
			scene.particle(Canyon.DRAUGHT_X + (float) Math.cos(a) * r, low + q * span, z + (float) Math.sin(a) * r, 0.03f, -(float) Math.sin(a) * 0.12f, 0.42f, (float) Math.cos(a) * 0.12f, 0, 0.30f * fade, 0.20f * fade, 0.12f * fade, 0);
		}
	}

	/** The wind across the canyon that keeps people where the bell is. Only there to be seen from close by. */
	private void shut(float t, float x, int into) {
		float near = smooth(30, 8, Math.abs(scene.camera.x - x));
		if (near <= 0) return;
		Vector3f me = hero.figure.pos;
		for (int i = 0; i < 34; i++) {
			float q = (rand(i, 1, 67) + t * (0.10f + 0.05f * rand(i, 2, 67))) % 1, z = me.z + (q - 0.5f) * 44, h = rand(i, 3, 67), fade = near * smooth(0, 0.2f, q) * smooth(1, 0.8f, q) * (1 - 0.7f * h);
			float y = canyon.ground(x, me.y + 9, z) + 0.6f + 11 * h;
			scene.particle(x - into * (1 + 2.5f * rand(i, 4, 67)), y, z, 2.6f + 1.6f * rand(i, 5, 67), 0, 0, 0, Scene.smoke(i), 0.20f * fade, 0.125f * fade, 0.075f * fade, 0.26f * fade);
		}
		for (int i = 0; i < 60; i++) {
			float q = (rand(i, 6, 67) + t * (0.5f + 0.3f * rand(i, 7, 67))) % 1, z = me.z + (q - 0.5f) * 40, fade = near * smooth(0, 0.1f, q) * smooth(1, 0.9f, q);
			scene.particle(x - into * 3 * rand(i, 8, 67), me.y + 10 * rand(i, 9, 67) - 1, z, 0.018f, into * 0.15f, 0.03f, 0.7f, 0, 0.5f * fade, 0.3f * fade, 0.16f * fade, 0);
		}
	}

	private final Vector3f flock = new Vector3f();

	/** Birds circle over wherever the journey goes next. */
	private void flock(float t) {
		int next = stage / 2;
		Vector3f to = next < 3 ? new Vector3f(world.bells[next]).add(0, 19, 0) : new Vector3f(next == 3 ? Canyon.ARENA_X : Canyon.GATE_X - 14, 101, Canyon.centre(Canyon.ARENA_X));
		if (birds == 0 || flock.distance(to) > 250) flock.set(to);
		birds += dt;
		flock.lerp(to, Math.min(1, dt * 0.25f));
		for (int i = 0; i < 11; i++) {
			float rate = 0.42f + 0.05f * (i % 4), a = i * 2.1f + t * rate, r = 7 + 1.1f * i % 7 + 2 * (float) Math.sin(t * 0.3f + i);
			float x = flock.x + (float) Math.cos(a) * r, y = flock.y + 2.2f * (float) Math.sin(i * 1.7f + t * 0.23f) + i % 5, z = flock.z + (float) Math.sin(a) * r;
			// Beats a few times, then holds still for a while.
			float beat = Math.max(0, (float) Math.sin(t * 0.8f + i * 2.7f)), flap = 0.18f + 0.65f * beat * (float) Math.sin(t * 11 + i);
			for (int w = -1; w <= 1; w += 2) {
				m.translation(x, y, z).rotateY(-a).rotateZ(-0.35f).rotateZ(w * flap).scale(w * 0.95f, 1, 0.95f);
				scene.batch("wing").add(m, 1, 1, 0, 0);
			}
		}
	}

	private void gate(float t) {
		float z = Canyon.centre(Canyon.GATE_X);
		if (stage == 8) {
			if (gateAge < 0) audio.once("gate", 1, 1);
			gateAge = Math.max(0, gateAge) + dt;
		}
		float open = gateAge < 0 ? 0 : smooth(0.8f, 5, gateAge);
		for (int i = 0; i < 12; i++) {
			// Fallen, half sunk by the walls, until the last fight is over. Then one after another they go back up.
			float up = gateAge < 0 ? 0 : smooth(0.3f + 0.16f * i, 2.9f + 0.18f * i, gateAge), a = i * (float) Math.PI / 6 + 0.06f * Math.max(0, gateAge - 3);
			Vector3f lies = fallen(i);
			ringAt.set(0, 30 * (float) Math.cos(a), 30 * (float) Math.sin(a)).add(Canyon.GATE_X, Canyon.GATE_Y, z);
			ringAt.lerp(lies, 1 - up).add(0, 7 * up * (1 - up), 0);
			turned.rotationYXZ(rand(i, 4, 77) * 6.283f, 1.2f + 0.7f * rand(i, 5, 77), 0.5f * rand(i, 6, 77) - 0.25f).slerp(standing.rotationX(a), up);
			scene.batch("rock/gate").add(m.translationRotate(ringAt, turned), up > 0 ? 1 : 0.75f, 0.9f, 0, i);
			if (gateAge >= 0 && up > 0 && up < 0.3f && Math.random() < dt * 14) fx.dust(lies, 2, 4);
		}
		if (open > 0) {
			float g = open * (finale >= 0 ? 1 + 0.25f * Math.max(0, clock - finale) : 1);
			scene.lens(Canyon.GATE_X, Canyon.GATE_Y, z, 15 * open, 0.3f);
			scene.light(Canyon.GATE_X - 6, Canyon.GATE_Y, z, 95, 3.2f * g, 1.7f * g, 0.8f * g);
			for (int i = 0; i < 110; i++) { // grit falling inward
				float q = (rand(i, 1, 7) + t * (0.1f + 0.1f * rand(i, 2, 7))) % 1, a = rand(i, 3, 7) * 6.283f + q * 2.2f, r = (22 + 7 * rand(i, 4, 7)) * (1 - q * 0.6f);
				float sy = (float) Math.sin(a), sz = (float) Math.cos(a), f = g * q * (1 - q) * 4;
				scene.particle(Canyon.GATE_X, Canyon.GATE_Y + sy * r, z + sz * r, 0.03f + 0.05f * rand(i, 5, 7), 0, sz * 0.9f - sy * 0.8f, -sy * 0.9f - sz * 0.8f, 0, 1.5f * f, 0.85f * f, 0.45f * f, 0);
			}
		}
	}

	private final Vector3f ringAt = new Vector3f();
	private final org.joml.Quaternionf turned = new org.joml.Quaternionf(), standing = new org.joml.Quaternionf();
	private final Vector3f[] fallen = new Vector3f[12];

	/** Where a piece of the ring lies while it is broken. */
	private Vector3f fallen(int i) {
		if (fallen[i] == null) {
			float x = Canyon.GATE_X - 12 + 26 * rand(i, 1, 77), side = (i % 2 == 0 ? 1 : -1) * (13 + 12 * rand(i, 2, 77)), z = Canyon.centre(x) + side;
			fallen[i] = new Vector3f(x, canyon.ground(x, Canyon.floorHeight(x) + 12, z) + 0.2f + 0.8f * rand(i, 3, 77), z);
		}
		return fallen[i];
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
		scene.batch("strider").add(m, 1, 1, 0.5f, 0);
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
			scene.batch("striderThigh").add(up.scale(size * 0.8f, 6.4f, size * 0.8f), 1, 1, 0, 0);
			scene.batch("striderShin").add(lo.scale(size * 0.6f, 6.8f, size * 0.6f), 1, 1, 0, 0);
		}
	}

	public boolean gateOpen() {
		return stage == 8;
	}

	/** The bell itself, not the foot of its frame. */
	public Vector3f bellAt(int i) {
		return new Vector3f(world.bells[i]).add(0, Rocks.BELL_HEIGHT, 0);
	}
}
