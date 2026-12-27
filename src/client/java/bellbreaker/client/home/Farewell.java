package bellbreaker.client.home;

import bellbreaker.Bellbreaker;
import bellbreaker.client.game.Audio;
import bellbreaker.home.Bellwether;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The end of the Bellwether, seen from outside. It staggers with light coming through it, goes down, bursts into the cubes it was
 * made of, and those are drawn up around its bell as that rises into the morning. Everything follows the giant's own death count,
 * so everybody around sees the same moment. Each player can skip the film; the light and the pieces are there either way.
 */
public final class Farewell {
	private static final int FALL = Bellwether.FALL, RISE = Bellwether.RISE, TITLE = Bellwether.TITLE, END = Bellwether.END;
	/** When the film gives way to the player's own eyes. */
	private static final int BACK = END - 24;
	/** Half as long as the dark between the two. */
	private static final int FADE = 8;
	private static final Identifier SKIN = Bellbreaker.id("textures/entity/bellwether.png");
	private static final Identifier EYES = Bellbreaker.id("textures/entity/bellwether_eyes.png");
	private static final int SHARDS = 130;

	private static Audio audio;
	private static Bellwether giant;
	private static Vec3 at = Vec3.ZERO;
	private static float yaw;
	private static int age = -1;
	/** When whoever is watching let go of the film, or a large number. */
	private static float let = 1e6f;
	private static boolean film;
	private static int held;
	private static CameraType before;

	private Farewell() {}

	/** For tests: how far it has got, or -1. */
	public static int age() {
		return age;
	}

	/** The film is on, and the player's own body stands still. */
	public static boolean watching() {
		return age >= 0 && film && age < Math.min(let, BACK);
	}

	/** 0 when seeing through the player's eyes, 1 when all the way out in the film. */
	private static float outside(float t) {
		if (age < 0 || !film) return 0;
		return t < Math.min(let, BACK) + FADE ? 1 : 0;
	}

	static float smooth(float a, float b, float x) {
		float k = Math.clamp((x - a) / (b - a), 0f, 1f);
		return k * k * (3 - 2 * k);
	}

	public static void tick(Minecraft mc) {
		if (mc.level == null || mc.player == null) {
			stop(mc);
			return;
		}
		if (age < 0) {
			if (mc.level.dimension() == Level.OVERWORLD) for (Entity e : mc.level.entitiesForRendering()) {
				if (e instanceof Bellwether b && b.deathTime > 0 && b.deathTime < 30) begin(mc, b);
			}
			return;
		}
		if (mc.isPaused()) return;
		age++;
		if (giant != null && !giant.isRemoved()) {
			age = Math.max(age, giant.deathTime);
			at = giant.position();
		}
		if (film && age > 12 && age < BACK && let > age) {
			held = mc.options.keyJump.isDown() ? held + 1 : 0;
			if (held > 10) {
				let = age;
				audio.cut();
			}
		}
		if (before != null && outside(age) <= 0) {
			mc.options.setCameraType(before);
			before = null;
		}
		if (age > END + 40) stop(mc);
	}

	private static void begin(Minecraft mc, Bellwether b) {
		giant = b;
		at = b.position();
		yaw = b.yBodyRot * Mth.DEG_TO_RAD;
		age = b.deathTime;
		let = 1e6f;
		held = 0;
		audio = new Audio();
		film = mc.player.isAlive() && !mc.player.isSpectator() && mc.player.distanceToSqr(b) < 100 * 100;
		mc.getMusicManager().stopPlaying();
		audio.cue("farewell", 1, 1);
		if (!film) return;
		before = mc.options.getCameraType();
		mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
		plan(mc);
	}

	private static void stop(Minecraft mc) {
		if (before != null) mc.options.setCameraType(before);
		before = null;
		giant = null;
		age = -1;
		film = false;
	}

	// --- the film ---

	/** Every shot in ticks, how far it goes round, how far out from and to, how high from and to, and up to where the giant fills it. */
	private static final float[][] SHOTS = {
		{0, 52, 0.18f, 14, 12, 1.8f, 1.8f, 7.5f},
		{52, 128, 0.6f, 17, 18, 5.5f, 4.5f, 5},
		{128, 186, 0.12f, 20, 22.5f, 3.4f, 3.4f, 2.6f},
		{186, TITLE - 4, 0.35f, 16, 16, 3, 7.5f, 12},
		{TITLE - 4, END, 0.25f, 24, 32, 7, 11, 14},
	};
	/** For each of them the middle of the arc and what was added to the height, so that nothing stands in the way. */
	private static final double[][] PLAN = new double[SHOTS.length][2];

	/** Looks for a view of the whole of it that hills, trees and houses hide the least of, for each shot. */
	private static void plan(Minecraft mc) {
		double front = yaw + Math.PI / 2;
		for (int n = 0; n < SHOTS.length; n++) {
			float[] s = SHOTS[n];
			double most = -99;
			for (int i = 0; i < 20; i++) for (int lift = 0; lift < 4; lift++) {
				double a = front + i * Math.PI / 10, seen = 0, like = n == 0 ? 1.6 * Math.cos(a - front) : n < 3 ? 0.5 * Math.cos(a - front) : n == 4 ? 2.2 * Math.cos(a - Math.PI) : 0; // the face first, the sunrise last
				for (int k = -1; k <= 1; k++) {
					double b = a + k * s[2], far = s[3] + (s[4] - s[3]) * (k + 1) / 2, up = s[5] + (s[6] - s[5]) * (k + 1) / 2 + lift * 2.5;
					Vec3 eye = ground(mc, round(b, far, up), 0.8);
					for (int j = -1; j <= 1; j++) for (float y : new float[] {0.3f, 1}) {
						Vec3 to = at.add(-Math.sin(b) * 3 * j, Math.max(1.6, s[7] * y), Math.cos(b) * 3 * j);
						HitResult h = mc.level.clip(new ClipContext(eye, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
						seen += h.getType() == HitResult.Type.MISS ? 0.5 : 0;
					}
				}
				seen += like - lift * (n == 0 ? 1.1 : 0.7);
				if (seen <= most) continue;
				most = seen;
				PLAN[n][0] = a;
				PLAN[n][1] = lift * 2.5;
			}
		}
	}

	private static Vec3 ground(Minecraft mc, Vec3 eye, double above) {
		return new Vec3(eye.x, Math.max(eye.y, mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(eye.x), Mth.floor(eye.z)) + above), eye.z);
	}

	private static Vec3 round(double angle, double far, double up) {
		return at.add(far * Math.cos(angle), up, far * Math.sin(angle));
	}

	/** Height of what is left of it above where it fell. */
	static float lift(float t) {
		float k = smooth(FALL + 14, TITLE + 30, t);
		return 2.2f + 13 * k + 0.25f * Mth.sin(t * 0.08f);
	}

	/** Puts the camera where the film wants it. Null leaves it with the player. Position, then what it looks at. */
	public static Vec3[] shot(Minecraft mc, float partial) {
		if (age < 0 || before == null) return null;
		float t = age - 1 + partial;
		int n = 0;
		while (n < SHOTS.length - 1 && t >= SHOTS[n][1]) n++;
		float[] s = SHOTS[n];
		float k = n == 1 || n == 2 ? Math.clamp((t - s[0]) / (s[1] - s[0]), 0f, 1f) : smooth(s[0], s[1], t);
		double look = switch (n) {
			case 0 -> 6.6;
			case 1 -> 5.2 - 1.6 * k;
			case 2 -> 3.8 - 1.4 * smooth(FALL - 14, FALL + 4, t) + 3 * smooth(FALL + 10, 186, t);
			case 3 -> lift(t) + 1;
			default -> 9.5;
		};
		Vec3 to = at.add(0, look, 0), eye = ground(mc, round(PLAN[n][0] + s[2] * (2 * k - 1), s[3] + (s[4] - s[3]) * k, s[5] + (s[6] - s[5]) * k + PLAN[n][1]), 0.8);
		float shake = 0.05f * Math.min(1, t / 50) + jolt(t, 2, 0.35f) + jolt(t, 62, 0.3f) + jolt(t, 86, 0.34f) + jolt(t, 110, 0.4f) + jolt(t, FALL, 1.1f) + jolt(t, TITLE, 0.3f);
		if (t > FALL + 40) shake *= 0.5f;
		eye = eye.add(shake * Mth.sin(t * 2.9f), shake * 0.8 * Mth.sin(t * 3.7f + 1), shake * Mth.sin(t * 3.3f + 2));
		return new Vec3[] {eye, to};
	}

	private static float jolt(float t, float when, float force) {
		return t < when ? 0 : force * (float) Math.exp((when - t) * 0.13f);
	}

	/** How far to go from the player's eyes to the film, for the camera. */
	public static float weight(float partial) {
		return outside(age - 1 + partial);
	}

	public static float fov(float was, float partial) {
		float t = age - 1 + partial, want = t < 52 ? 58 : t < 128 ? 55 : t < 186 ? 62 - 10 * jolt(t, FALL, 1) : 60;
		return Mth.lerp(outside(t), was, want);
	}

	// --- on the screen ---

	/** Bars and the flash. True when nothing else of the usual belongs on the screen but the title. */
	public static boolean overlay(GuiGraphicsExtractor g, float partial) {
		if (age < 0) return false;
		float t = age - 1 + partial, out = outside(t);
		int w = g.guiWidth(), h = g.guiHeight();
		float flash = t < FALL + 1 ? 0 : (Minecraft.getInstance().options.hideLightningFlash().get() ? 0.25f : 0.85f) * (float) Math.exp((FALL + 1 - t) * 0.16f);
		if (flash > 0.01f) g.fill(0, 0, w, h, Math.round(255 * flash) << 24 | 0xFFF3D0);
		float dark = film ? 1 - Math.abs(t - Math.min(let, BACK) - FADE) / FADE : 0;
		if (out > 0) bars(g, t, w, h);
		if (dark > 0.01f) g.fill(0, 0, w, h, Math.round(255 * Math.min(1, dark * 1.3f)) << 24);
		return out > 0;
	}

	/** How far the title moves down, out of the way of what is behind it. */
	public static float below(int height) {
		return outside(age) > 0 ? height * 0.17f : 0;
	}

	private static void bars(GuiGraphicsExtractor g, float t, int w, int h) {
		int bar = Math.round(h * 0.115f * smooth(0, 10, t));
		g.fill(0, 0, w, bar, 0xFF000000);
		g.fill(0, h - bar, w, h, 0xFF000000);
		if (t > 14 && t < BACK && let > t) {
			float a = held > 0 ? 1 : 0.55f * smooth(14, 26, t) * (1 - smooth(110, 125, t));
			Minecraft mc = Minecraft.getInstance();
			net.minecraft.network.chat.Component c = net.minecraft.network.chat.Component.literal("Hold ").append(mc.options.keyJump.getTranslatedKeyMessage()).append(" to skip");
			if (a > 0.05f) g.text(mc.font, c, w - mc.font.width(c) - 8, h - 12, Math.round(255 * a) << 24 | 0xEFE6D6, false);
			if (held > 0) g.fill(w - 8 - 60 * held / 10, h - 3, w - 8, h - 2, 0xFFEFE6D6);
		}
	}

	// --- in the world ---

	private static int gold(float a) {
		return Math.round(255 * Math.clamp(a, 0f, 1f)) << 24 | 0xFFC860;
	}

	public static void draw(LevelSubmitContext c) {
		if (age < 0 || Minecraft.getInstance().level == null) return;
		Minecraft mc = Minecraft.getInstance();
		float t = age - 1 + mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		Vec3 eye = c.levelState().cameraRenderState.pos;
		PoseStack p = c.poseStack();
		SubmitNodeCollector out = c.submitNodeCollector();
		p.pushPose();
		p.translate(at.x - eye.x, at.y - eye.y, at.z - eye.z);
		if (t > 16 && t < FALL + 26) rays(p, out, t);
		if (t > FALL && t < FALL + 44) ring(mc.level, p, out, t);
		if (t > FALL && t < TITLE + 40) shards(p, out, t);
		if (t > RISE - 26 && t < END + 40) beam(p, out, t);
		p.popPose();
	}

	/** Light through the cracks, more of it with every leg that goes. */
	private static void rays(PoseStack p, SubmitNodeCollector out, float t) {
		float k = Math.clamp((t - 16) / (FALL - 16), 0f, 1f), fade = t < FALL ? 1 : 1 - (t - FALL) / 26;
		float y = giantHeight(t);
		p.pushPose();
		p.translate(0, y, 0);
		out.submitCustomGeometry(p, RenderTypes.dragonRays(), (pose, b) -> {
			RandomSource r = RandomSource.createThreadLocalInstance(77L);
			Quaternionf q = new Quaternionf();
			Vector3f o = new Vector3f(), l = new Vector3f(), m = new Vector3f(), n = new Vector3f();
			int count = 3 + (int) (30 * k * k);
			for (int i = 0; i < count; i++) {
				q.rotationXYZ(r.nextFloat() * 6.283f, r.nextFloat() * 6.283f, r.nextFloat() * 6.283f + t * 0.006f * (i % 2 == 0 ? 1 : -1));
				float far = (5 + 15 * r.nextFloat()) * (0.35f + 0.65f * k) + (t > FALL ? (t - FALL) * 0.9f : 0), wide = (0.35f + 1.1f * r.nextFloat()) * (0.4f + k);
				float flicker = 0.55f + 0.45f * Mth.sin(t * (0.21f + 0.1f * r.nextFloat()) + i);
				l.set(-0.87f * wide, far, -0.5f * wide).rotate(q);
				m.set(0.87f * wide, far, -0.5f * wide).rotate(q);
				n.set(0, far, wide).rotate(q);
				int in = gold(0.75f * fade * flicker), edge = 0x00FF9A20;
				for (Vector3f[] f : new Vector3f[][] {{l, m}, {m, n}, {n, l}}) {
					b.addVertex(pose, o).setColor(in);
					b.addVertex(pose, f[0]).setColor(edge);
					b.addVertex(pose, f[1]).setColor(edge);
				}
			}
		});
		p.popPose();
	}

	private static float giantHeight(float t) {
		return 6.3f * (1 - 0.42f * smooth(58, 116, t)) * (1 - 0.55f * smooth(FALL - 9, FALL, t));
	}

	/** The blow going out over the land, lying on whatever is there. */
	private static void ring(Level level, PoseStack p, SubmitNodeCollector out, float t) {
		float far = (float) Bellwether.wave(t), fade = 1 - (t - FALL) / 44;
		int n = 72;
		float[] x = new float[n + 1], z = new float[n + 1], y = new float[n + 1];
		for (int i = 0; i <= n; i++) {
			double a = i * 2 * Math.PI / n;
			x[i] = (float) Math.cos(a);
			z[i] = (float) Math.sin(a);
			y[i] = (float) Math.clamp(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(at.x + far * x[i]), Mth.floor(at.z + far * z[i])) - at.y, -9, 9) + 0.15f;
		}
		out.submitCustomGeometry(p, RenderTypes.lightning(), (pose, b) -> {
			int bright = gold(0.75f * fade * fade), none = 0x00FF9A20;
			float in = Math.max(0, far - 5);
			for (int i = 0; i < n; i++) {
				int j = i + 1;
				quad(pose, b, x[i] * in, y[i], z[i] * in, x[j] * in, y[j], z[j] * in, x[j] * far, y[j], z[j] * far, x[i] * far, y[i], z[i] * far, none, bright); // the light behind it
				quad(pose, b, x[i] * far, y[i], z[i] * far, x[j] * far, y[j], z[j] * far, x[j] * far, y[j] + 2.2f * fade, z[j] * far, x[i] * far, y[i] + 2.2f * fade, z[i] * far, bright, none); // and its front
			}
		});
	}

	private static void quad(PoseStack.Pose pose, VertexConsumer b, float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3, int from, int to) {
		b.addVertex(pose, x0, y0, z0).setColor(from);
		b.addVertex(pose, x1, y1, z1).setColor(from);
		b.addVertex(pose, x2, y2, z2).setColor(to);
		b.addVertex(pose, x3, y3, z3).setColor(to);
		b.addVertex(pose, x3, y3, z3).setColor(to); // seen from both sides
		b.addVertex(pose, x2, y2, z2).setColor(to);
		b.addVertex(pose, x1, y1, z1).setColor(from);
		b.addVertex(pose, x0, y0, z0).setColor(from);
	}

	/** The cubes it was made of: flung out, slower and slower until they hang there, and then drawn up around the bell. */
	private static void shards(PoseStack p, SubmitNodeCollector out, float t) {
		shards(p, out, t, false);
		shards(p, out, t, true);
	}

	private static void shards(PoseStack p, SubmitNodeCollector out, float t, boolean fire) {
		out.submitCustomGeometry(p, fire ? RenderTypes.eyes(EYES) : RenderTypes.entityCutout(SKIN), (pose, b) -> {
			RandomSource r = RandomSource.createThreadLocalInstance(5L);
			Quaternionf q = new Quaternionf();
			Vector3f c = new Vector3f(), v = new Vector3f(), nrm = new Vector3f();
			float s = t - FALL;
			for (int i = 0; i < SHARDS; i++) {
				float a = r.nextFloat() * 6.283f, fast = 0.35f + 1.15f * r.nextFloat(), up = 0.25f + 0.95f * r.nextFloat(), size = 0.16f + 0.42f * r.nextFloat() * r.nextFloat() + 0.1f, start = RISE - 34 + 44 * r.nextFloat(), spin = r.nextFloat() * 6.283f;
				float ox = (r.nextFloat() - 0.5f) * 3, oy = 1 + 2 * r.nextFloat(), oz = (r.nextFloat() - 0.5f) * 3;
				float gone = (1 - (float) Math.exp(-s * 0.085f)) / 0.085f;
				float far = fast * gone * 0.85f, high = oy + up * gone * 0.8f - 0.0009f * s * s;
				float k = smooth(start, start + 52, t), turn = a + 5.5f * k * k + 0.1f * k;
				float d = far * (1 - k) + 1.3f * k;
				high = Mth.lerp(k, Math.max(0.3f, high), lift(t) + 1.4f + 3 * k);
				c.set(ox * (1 - k) + d * Mth.cos(turn), high, oz * (1 - k) + d * Mth.sin(turn));
				size *= 1 - smooth(start + 34, start + 54, t);
				q.rotationXYZ(spin + s * 0.09f * fast * (float) Math.exp(-s * 0.02f), spin * 2 + s * 0.03f, spin);
				int kind = r.nextInt(20); // its own skin: glowing joints, bone, and the dark of the rest
				float u = (kind < 11 ? 340 + 8 * r.nextInt(8) : kind < 14 ? 180 + 8 * r.nextInt(4) : 192 + 8 * r.nextInt(22)) / 512f, w = (kind < 14 ? 106 + 8 * r.nextInt(1) : 58 + 8 * r.nextInt(2)) / 512f;
				if (size < 0.01f || fire && kind > 10) continue;
				cube(pose, b, c, q, v, nrm, size, u, w, k);
			}
		});
	}

	private static final float[][] FACES = {{0, 0, 1}, {0, 0, -1}, {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}};

	private static void cube(PoseStack.Pose pose, VertexConsumer b, Vector3f at, Quaternionf q, Vector3f v, Vector3f n, float size, float u, float w, float glow) {
		int light = 0xF000F0, tint = ((int) Mth.lerp(glow, 235, 255)) << 16 | ((int) Mth.lerp(glow, 215, 214)) << 8 | (int) Mth.lerp(glow, 190, 120) | 0xFF000000;
		for (float[] f : FACES) {
			float ax = f[1] != 0 || f[2] != 0 ? 1 : 0, az = f[0] != 0 ? 1 : 0; // one edge of the face
			float bx = f[1] * 0 - f[2] * 0, by = f[1] != 0 ? 0 : 1, bz = f[1] != 0 ? 1 : 0; // and the other
			n.set(f[0], f[1], f[2]).rotate(q);
			boolean turned = (ax * by * f[2] - ax * bz * f[1] - az * by * f[0]) < 0;
			for (int i = 0; i < 4; i++) {
				int k = turned ? 3 - i : i;
				float s = k == 1 || k == 2 ? 1 : -1, t = k > 1 ? 1 : -1;
				v.set(f[0] + s * ax + t * bx, f[1] + t * by, f[2] + s * az + t * bz).mul(size).rotate(q).add(at);
				b.addVertex(pose, v.x, v.y, v.z).setColor(tint).setUv(u + (s + 1) / 2 * 8 / 512f, w + (1 - t) / 2 * 8 / 512f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, n.x, n.y, n.z);
			}
		}
	}

	/** From the bell up into the sky. */
	private static void beam(PoseStack p, SubmitNodeCollector out, float t) {
		float wide = smooth(RISE - 26, RISE + 10, t) * (1 - smooth(END - 6, END + 38, t));
		if (wide < 0.02f) return;
		wide += 0.6f * jolt(t, TITLE, 1);
		p.pushPose();
		p.translate(-0.5, 0, -0.5);
		BeaconRenderer.submitBeaconBeam(p, out, BeaconRenderer.BEAM_LOCATION, 1, t, 0, 320, 0xFFFFCB66, 0.32f * wide, 0.75f * wide);
		p.popPose();
	}
}
