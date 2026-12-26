package dev.gravity.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.gravity.GauntletItem;
import dev.gravity.GravityBlock;
import dev.gravity.Net;
import dev.gravity.Telekinesis;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Beams and one-off flashes. Everything goes into a single batch, however much is going on. */
final class Effects {
	private static final int MAX_ACTIVE = 48;
	private static final int BEAM_SEGMENTS = 14;
	private static final int BEAM_COLOR = 0xA97BFF;
	private static final int STRAND_COLOR = 0xD9BCFF;
	private static final Vec3 X = new Vec3(1.0, 0.0, 0.0);
	private static final Vec3 Y = new Vec3(0.0, 1.0, 0.0);
	private static final Vec3 Z = new Vec3(0.0, 0.0, 1.0);
	private static final List<Active> ACTIVE = new ArrayList<>();

	private Effects() {
	}

	private record Active(Net.Effect effect, Vec3 pos, Vec3 direction, float size, int color, long start) {
		private float progress(final long now) {
			float seconds = switch (this.effect) {
				case SHOCKWAVE -> 0.32F + this.size * 0.03F;
				case PULSE -> this.size == 0.0F ? 0.22F : 0.3F;
				default -> 0.2F;
			};
			return (now - this.start) / 1.0E9F / seconds;
		}
	}

	private record Beam(Vec3 from, Vec3 to, int seed, float strength) {
	}

	static void add(final Net.Fx fx) {
		Net.Effect effect = Net.Effect.values()[Math.clamp(fx.effect(), 0, Net.Effect.values().length - 1)];
		Player player = Minecraft.getInstance().player;
		if (effect == Net.Effect.HIT_MARKER) {
			Hud.hit(fx.size() > 1.0F);
			CameraFeel.shake(fx.size() > 1.0F ? 0.35F : 0.2F);
			return;
		}

		if (effect == Net.Effect.SHOCKWAVE && player != null) {
			CameraFeel.shake(fx.size() * 0.22F * (float)Math.max(0.0, 1.0 - player.position().distanceTo(fx.pos()) / 28.0));
		}

		if (ACTIVE.size() >= MAX_ACTIVE) {
			ACTIVE.removeFirst();
		}

		ACTIVE.add(new Active(effect, fx.pos(), fx.direction(), fx.size(), fx.color(), System.nanoTime()));
	}

	static void clear() {
		ACTIVE.clear();
	}

	static void render(final LevelSubmitContext context) {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null) {
			return;
		}

		long now = System.nanoTime();
		ACTIVE.removeIf(active -> active.progress(now) >= 1.0F);
		List<Active> active = List.copyOf(ACTIVE);
		List<Beam> beams = beams(client);
		if (active.isEmpty() && beams.isEmpty()) {
			return;
		}

		Vec3 eye = context.levelState().cameraRenderState.pos;
		double time = now / 1.0E9 % 3600.0;
		PoseStack poseStack = context.poseStack();
		context.submitNodeCollector().submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, buffer) -> {
			Glow glow = new Glow(pose, buffer);
			for (Beam beam : beams) {
				drawBeam(glow, beam, eye, time);
			}

			for (Active effect : active) {
				Vec3 at = effect.pos.subtract(eye);
				float progress = effect.progress(now);
				switch (effect.effect) {
					case SHOCKWAVE -> drawShockwave(glow, at, effect.size, effect.color, progress);
					case PULSE -> drawPulse(glow, at, effect, progress);
					default -> drawSpark(glow, at, effect, progress);
				}
			}
		});
	}

	private static List<Beam> beams(final Minecraft client) {
		List<Beam> beams = new ArrayList<>();
		float partialTicks = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		for (Player player : client.level.players()) {
			List<Integer> held = player.getAttachedOrElse(Telekinesis.HELD_IDS, List.of());
			if (held.isEmpty() || player.isInvisible()) {
				continue;
			}

			Vec3 hand = hand(client, player, partialTicks);
			boolean ownEyes = player == client.player && client.options.getCameraType().isFirstPerson();
			Vec3 eye = player.getEyePosition(partialTicks);
			Vec3 look = player.getViewVector(partialTicks);
			for (int id : held) {
				Entity entity = client.level.getEntity(id);
				if (entity == null || entity == client.player) {
					continue;
				}

				Vec3 end = entity instanceof GravityBlock block ? BlockVisual.of(block).position : entity.getPosition(partialTicks).add(0.0, entity.getBbHeight() * 0.5, 0.0);
				// A beam to something beside or behind your own head would smear across the whole screen.
				float strength = ownEyes ? (float)Math.clamp((end.subtract(eye).normalize().dot(look) - 0.35) * 3.0, 0.0, 1.0) : 1.0F;
				if (strength > 0.0F) {
					beams.add(new Beam(hand, end, id, strength));
				}
			}
		}

		return beams;
	}

	private static Vec3 hand(final Minecraft client, final Player player, final float partialTicks) {
		boolean mainHand = player.getMainHandItem().getItem() instanceof GauntletItem;
		int side = (mainHand ? player.getMainArm() : player.getMainArm().getOpposite()) == HumanoidArm.RIGHT ? 1 : -1;
		float yaw = player.getViewYRot(partialTicks);
		if (player == client.player && client.options.getCameraType().isFirstPerson()) {
			float pitch = player.getViewXRot(partialTicks);
			return player.getEyePosition(partialTicks)
				.add(Vec3.directionFromRotation(pitch, yaw).scale(0.75))
				.add(Vec3.directionFromRotation(0.0F, yaw + 90.0F).scale(0.42 * side))
				.add(Vec3.directionFromRotation(pitch + 90.0F, yaw).scale(0.3));
		}

		float body = Mth.rotLerp(partialTicks, player.yBodyRotO, player.yBodyRot);
		return player.getPosition(partialTicks)
			.add(0.0, player.getBbHeight() * 0.48, 0.0)
			.add(Vec3.directionFromRotation(0.0F, body + 90.0F).scale(0.38 * side))
			.add(Vec3.directionFromRotation(0.0F, body).scale(0.3));
	}

	/** A soft wide glow with a thin bright strand twisting inside it. */
	private static void drawBeam(final Glow glow, final Beam beam, final Vec3 eye, final double time) {
		Vec3 from = beam.from.subtract(eye);
		Vec3 path = beam.to.subtract(beam.from);
		double length = path.length();
		if (length < 0.2) {
			return;
		}

		Vec3 side = path.cross(Math.abs(path.y) > length * 0.9 ? X : Y).normalize();
		Vec3 up = side.cross(path).normalize();
		Vec3 lastGlow = from;
		Vec3 lastStrand = from;
		double lastTaper = 0.25;
		for (int i = 1; i <= BEAM_SEGMENTS; i++) {
			double along = (double)i / BEAM_SEGMENTS;
			double belly = Math.sin(along * Math.PI);
			// Starts thin: the hand is right next to the camera.
			double taper = Math.min(1.0, 0.25 + along * 1.5);
			Vec3 middle = from.add(path.scale(along)).add(0.0, belly * Math.min(0.3, length * 0.05), 0.0);
			double phase = along * 7.0 - time * 9.0 + beam.seed;
			Vec3 strand = middle.add(side.scale(Math.sin(phase) * belly * 0.05)).add(up.scale(Math.cos(phase * 0.8) * belly * 0.05));
			int soft = Glow.color(BEAM_COLOR, 0.38F * beam.strength);
			int bright = Glow.color(STRAND_COLOR, 0.8F * beam.strength);
			glow.ribbon(lastGlow, middle, Vec3.ZERO, 0.1 * lastTaper, 0.1 * taper, soft, soft);
			glow.ribbon(lastStrand, strand, Vec3.ZERO, 0.016 * lastTaper, 0.016 * taper, bright, bright);
			lastGlow = middle;
			lastStrand = strand;
			lastTaper = taper;
		}
	}

	private static void drawShockwave(final Glow glow, final Vec3 at, final float size, final int color, final float progress) {
		float eased = 1.0F - (1.0F - progress) * (1.0F - progress) * (1.0F - progress);
		float fade = (1.0F - progress) * (1.0F - progress);
		double radius = size * (0.25 + eased);
		Vec3 ground = at.add(0.0, 0.06, 0.0);
		glow.ring(ground, X, Z, radius * 0.62, radius, Glow.color(color, 0.0F), Glow.color(color, 0.9F * fade), 40);
		glow.ring(ground, X, Z, radius, radius * 1.05, Glow.color(0xFFFFFF, fade), Glow.color(color, 0.0F), 40);
		double height = 0.9 * (1.0 - progress);
		Vec3 last = X;
		for (int i = 1; i <= 40; i++) {
			double angle = Math.PI * 2.0 * i / 40;
			Vec3 next = new Vec3(Math.cos(angle), 0.0, Math.sin(angle));
			Vec3 a = ground.add(last.scale(radius));
			Vec3 b = ground.add(next.scale(radius));
			glow.quad(a, Glow.color(color, 0.5F * fade), b, Glow.color(color, 0.5F * fade), b.add(0.0, height, 0.0), Glow.color(color, 0.0F), a.add(0.0, height, 0.0), Glow.color(color, 0.0F));
			last = next;
		}
	}

	private static void drawPulse(final Glow glow, final Vec3 at, final Active effect, final float progress) {
		float fade = 1.0F - progress;
		if (effect.size == 0.0F) {
			// An arc of electricity between two points.
			Vec3 last = at;
			for (int i = 1; i <= 7; i++) {
				double along = i / 7.0;
				double jitter = i == 7 ? 0.0 : 0.22;
				long seed = effect.start / 1000L + i * 7919L + (long)(progress * 5.0F) * 104729L;
				Vec3 next = at.add(effect.direction.scale(along)).add(noise(seed) * jitter, noise(seed + 1) * jitter, noise(seed + 2) * jitter);
				glow.ribbon(last, next, Vec3.ZERO, 0.09, 0.09, Glow.color(effect.color, 0.6F * fade), Glow.color(effect.color, 0.6F * fade));
				glow.ribbon(last, next, Vec3.ZERO, 0.025, 0.025, Glow.color(0xFFFFFF, fade), Glow.color(0xFFFFFF, fade));
				last = next;
			}

			return;
		}

		Vec3 forward = effect.direction.normalize();
		Vec3 u = forward.cross(Math.abs(forward.y) > 0.9 ? X : Y).normalize();
		Vec3 v = u.cross(forward);
		for (int i = 0; i < 3; i++) {
			float ring = progress * 1.25F - i * 0.13F;
			if (ring > 0.0F && ring < 1.0F) {
				float eased = 1.0F - (1.0F - ring) * (1.0F - ring);
				double radius = effect.size * (0.25 + eased * effect.direction.length() * 0.3);
				Vec3 center = at.add(effect.direction.scale(eased * 0.75));
				glow.ring(center, u, v, radius * 0.72, radius, Glow.color(effect.color, 0.0F), Glow.color(effect.color, 0.6F * (1.0F - ring)), 28);
			}
		}
	}

	private static void drawSpark(final Glow glow, final Vec3 at, final Active effect, final float progress) {
		float eased = 1.0F - (1.0F - progress) * (1.0F - progress);
		float fade = 1.0F - progress;
		Vec3 forward = at.lengthSqr() < 1.0E-4 ? Z : at.normalize();
		Vec3 u = forward.cross(Math.abs(forward.y) > 0.95 ? X : Y).normalize();
		Vec3 v = u.cross(forward);
		for (int i = 0; i < 9; i++) {
			long seed = effect.start / 1000L + i * 7919L;
			double angle = Math.PI * 2.0 * (i + noise(seed) * 0.35) / 9.0;
			Vec3 ray = u.scale(Math.cos(angle)).add(v.scale(Math.sin(angle)));
			double reach = effect.size * (0.9 + noise(seed + 1) * 0.4);
			glow.ribbon(
				at.add(ray.scale(reach * eased * 0.55)), at.add(ray.scale(reach * (0.25 + eased))), Vec3.ZERO, 0.07 * fade, 0.0, Glow.color(0xFFFFFF, fade), Glow.color(effect.color, fade)
			);
		}

		double flash = effect.size * 0.55 * (0.5 + eased);
		glow.ring(at, u, v, 0.0, flash, Glow.color(0xFFFFFF, 0.7F * fade * fade), Glow.color(effect.color, 0.0F), 16);
	}

	/** Repeatable noise from -1 to 1. */
	private static double noise(final long seed) {
		long x = seed * 0x9E3779B97F4A7C15L;
		x ^= x >>> 32;
		x *= 0xD6E8FEB86659FD93L;
		x ^= x >>> 32;
		return (x & 0xFFFF) / 32767.5 - 1.0;
	}
}
