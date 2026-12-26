package dev.gravity.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.gravity.Aim;
import dev.gravity.GauntletItem;
import dev.gravity.GravityBlock;
import dev.gravity.Moves;
import dev.gravity.Net;
import dev.gravity.Style;
import dev.gravity.Telekinesis;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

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
	private static final int STREAKS = 26;
	private static @Nullable Vec3 hold;
	private static @Nullable Vec3 holdShown;
	/** Which way the surface there faces, or null out in the open. */
	private static @Nullable Vec3 holdFace;
	private static boolean holdPrey;
	private static long holdFound;
	private static final Map<Integer, Long> ZIPS = new HashMap<>();
	private static @Nullable LivingEntity target;
	private static boolean locked;
	private static float marker;
	private static long lastFrame;

	private Effects() {
	}

	private record Active(Net.Effect effect, Vec3 pos, Vec3 direction, float size, int color, long start, boolean grounded) {
		private float progress(final long now) {
			float seconds = switch (this.effect) {
				case SHOCKWAVE -> this.grounded ? 0.75F + this.size * 0.05F : 0.32F + this.size * 0.03F;
				case METEOR -> 1.3F;
				case NOVA -> 1.6F;
				case RIP -> 0.55F;
				case PULSE -> this.size == 0.0F ? 0.22F : 0.3F;
				default -> 0.45F;
			};
			return (now - this.start) / 1.0E9F / seconds;
		}
	}

	private record Beam(Vec3 from, Vec3 to, int seed, float strength, int color, double slack) {
	}

	static void add(final Net.Fx fx) {
		Net.Effect effect = Net.Effect.values()[Math.clamp(fx.effect(), 0, Net.Effect.values().length - 1)];
		Player player = Minecraft.getInstance().player;
		if (effect == Net.Effect.HIT_MARKER) {
			Hud.hit(fx.size() > 1.0F);
			CameraFeel.shake(fx.size() > 1.0F ? 0.4F : 0.2F);
			if (fx.size() > 1.0F) {
				CameraFeel.recoil(0.8F);
			}

			return;
		}

		if (effect == Net.Effect.DENY) {
			Hud.deny();
			return;
		}

		if (effect == Net.Effect.SHOCKWAVE && player != null) {
			CameraFeel.shake(fx.size() * 0.22F * (float)Math.max(0.0, 1.0 - player.position().distanceTo(fx.pos()) / 28.0));
		}

		if (effect == Net.Effect.NOVA && player != null) {
			CameraFeel.shake(2.0F * (float)Math.max(0.0, 1.0 - player.position().distanceTo(fx.pos()) / 60.0));
		}

		boolean grounded = false;
		if (effect == Net.Effect.SHOCKWAVE && Minecraft.getInstance().level != null) {
			grounded = Ground.shake(Minecraft.getInstance().level, fx.pos(), fx.size());
			if (player != null && fx.size() > 3.0F && player.position().distanceTo(fx.pos()) < fx.size() * 1.6F) {
				GloveMotion.jolt(Math.min(1.5F, fx.size() * 0.2F));
				CameraFeel.recoil(-Math.min(3.0F, fx.size() * 0.4F));
			}
		}

		if (ACTIVE.size() >= MAX_ACTIVE) {
			ACTIVE.removeFirst();
		}

		ACTIVE.add(new Active(effect, fx.pos(), fx.direction(), fx.size(), fx.color(), System.nanoTime(), grounded));
	}

	static void clear() {
		ACTIVE.clear();
		Ground.clear();
		ZIPS.clear();
		Flair.clear();
		hold = null;
		target = null;
		marker = 0.0F;
	}

	/** Works out what the next throw would go for. Once a tick is plenty: the marker glides in between. */
	static void tick(final Minecraft client) {
		findHold(client);
		LivingEntity next = null;
		if (client.player != null && GauntletItem.isHolding(client.player) && Hud.state().held() > 0) {
			List<Integer> held = client.player.getAttachedOrElse(Telekinesis.HELD_IDS, List.of());
			next = Aim.best(client.player, Aim.REACH, Aim.CONE, e -> canTarget(client.player, e) && !held.contains(e.getId()));
		}

		if (next != null) {
			if (next != target) {
				marker = Math.min(marker, 0.2F);
			}

			target = next;
			locked = true;
		} else {
			locked = false;
		}
	}

	/** Shows what a zip would grab, while winding one up and in mid-air. */
	private static void findHold(final Minecraft client) {
		int ticks = GravityClient.zipHeldFor();
		boolean wanted = client.player != null && GauntletItem.isHolding(client.player) && !client.player.isPassenger() && (ticks >= 0 || !client.player.onGround() && !client.player.getAbilities().flying);
		LivingEntity prey = wanted ? Aim.best(client.player, Math.min(Moves.PREY_REACH, Moves.reach(Math.max(0, ticks))), 0.05, e -> canTarget(client.player, e)) : null;
		Moves.Hold found = wanted && prey == null ? Moves.find(client.player, Math.max(0, ticks)) : null;
		// Too close to be worth a zip.
		boolean here = found != null && found.pos().distanceTo(client.player.getEyePosition()) < Moves.NEAREST;
		if (here || found == null && prey == null) {
			hold = null;
			return;
		}

		// Glides along a surface, but never through the air from one thing to the next.
		boolean fresh = hold == null || holdPrey != (prey != null) || found != null && (holdFace == null || holdFace.x != found.face().getStepX() || holdFace.y != found.face().getStepY() || holdFace.z != found.face().getStepZ());
		hold = prey != null ? prey.getBoundingBox().getCenter() : found.pos();
		holdFace = found == null ? null : new Vec3(found.face().getStepX(), found.face().getStepY(), found.face().getStepZ());
		holdPrey = prey != null;
		if (fresh || holdShown == null || holdShown.distanceTo(hold) > 4.0 + hold.distanceTo(client.player.getEyePosition()) * 0.12) {
			boolean far = hold == null || holdShown == null || holdShown.distanceTo(hold) > 3.0;
			holdShown = hold;
			if (far) {
				holdFound = System.nanoTime();
			}
		}
	}

	/**
	 * Where a zip will take you: a seal of light that snaps shut on the spot and lies on the surface it found. Drawn with
	 * ordinary paint over a dark rim, so it stays readable against the sky as well as in a cave.
	 */
	private static void drawHold(final @Nullable Glow paint, final @Nullable Glow glow, final Vec3 at, final double time, final float age) {
		double distance = Math.max(0.5, at.length());
		Vec3 toEye = at.scale(-1.0 / distance);
		// Mostly facing the camera, but leaning with the surface, so that it never thins out to a line.
		Vec3 normal = holdFace == null ? toEye : toEye.scale(0.75).add(holdFace.scale(0.6)).normalize();
		Vec3 u = normal.cross(Math.abs(normal.y) > 0.95 ? X : Y).normalize();
		Vec3 v = u.cross(normal);
		float wound = Hud.wound();
		boolean winding = GravityClient.zipHeldFor() >= 0;
		// Overshoots a little as it closes.
		double shut = Math.min(1.0, age / 0.24);
		double back = shut - 1.0;
		double closed = 1.0 + 2.4 * back * back * back + 1.4 * back * back;
		float shown = (float)shut * (winding ? 1.0F : 0.8F);
		double size = Math.max(0.42, distance * 0.05) * (winding ? 1.12 + wound * 0.15 : 0.9) * (2.3 - 1.3 * closed);
		// Off the surface far enough that no edge of it sinks in.
		Vec3 center = at.add(toEye.scale(Math.min(size * 0.75, distance * 0.3)));
		int main = holdPrey ? 0xFF4A5E : ARGB.srgbLerp(wound, 0xFFFFB45A, 0xFFFF7A2A) & 0xFFFFFF;
		int light = holdPrey ? 0xFFC0C8 : 0xFFEFCB;
		int core = holdPrey ? 0xFFE3E6 : 0x86F0FF;
		int dark = Glow.color(0x140B26, 0.62F * shown);
		int clear = Glow.color(0x140B26, 0.0F);
		double spin = time * (0.9 + wound * 3.0) + (1.0 - shut) * 2.6;
		if (glow != null) {
			// A soft halo, and a ripple spreading out from the spot.
			glow.ring(center, u, v, size * 0.3, size * 1.5, Glow.color(main, 0.22F * shown), Glow.color(main, 0.0F), 24);
			double ripple = time * 0.9 % 1.0;
			double out = size * (1.0 + ripple * 1.1);
			glow.ring(center, u, v, out * 0.93, out, Glow.color(main, 0.0F), Glow.color(light, (float)(1.0 - ripple) * 0.5F * shown), 28);
			if (holdFace != null) {
				glow.ribbon(at, at.add(holdFace.scale(size * (2.6 + wound * 2.0))), Vec3.ZERO, size * 0.16, 0.0, Glow.color(core, 0.55F * shown), Glow.color(main, 0.0F));
			}
		}

		if (paint == null) {
			return;
		}

		Vec3 front = center.add(toEye.scale(size * 0.02));
		for (int i = 0; i < 3; i++) {
			double start = spin + i * Math.PI * 2.0 / 3.0;
			paint.arc(center, u, v, size * 0.7, size * 1.1, start - 0.06, start + 1.56, dark, dark, 10);
			paint.arc(front, u, v, size * 0.78, size * 0.92, start, start + 1.5, Glow.color(main, shown), Glow.color(main, shown), 10);
			paint.arc(front, u, v, size * 0.92, size, start, start + 1.5, Glow.color(light, shown), Glow.color(light, shown), 10);
		}

		// Ticks running the other way.
		for (int i = 0; i < 12; i++) {
			double angle = -spin * 0.7 + i * Math.PI / 6.0;
			paint.arc(front, u, v, size * 0.54, size * (i % 3 == 0 ? 0.68 : 0.61), angle, angle + 0.11, Glow.color(core, 0.9F * shown), Glow.color(core, 0.9F * shown), 1);
		}

		// Four pointers, breathing in and out.
		double breath = 1.24 + 0.07 * Math.sin(time * 6.0) + (1.0 - closed) * 0.9;
		for (int i = 0; i < 4; i++) {
			double angle = Math.PI * 0.25 + i * Math.PI * 0.5;
			Vec3 ray = u.scale(Math.cos(angle)).add(v.scale(Math.sin(angle)));
			Vec3 side = u.scale(-Math.sin(angle)).add(v.scale(Math.cos(angle)));
			pointer(paint, center, ray, side, size, breath - 0.06, 0.3, 0.2, dark);
			pointer(paint, front, ray, side, size, breath, 0.2, 0.13, Glow.color(light, shown));
		}

		// The heart of it: a cut crystal like the one on the glove.
		double gem = size * (0.25 + 0.03 * Math.sin(time * 7.0));
		Vec3 top = front.add(v.scale(gem * 1.25));
		Vec3 bottom = front.subtract(v.scale(gem * 1.25));
		Vec3 left = front.subtract(u.scale(gem * 0.85));
		Vec3 right = front.add(u.scale(gem * 0.85));
		paint.ring(center, u, v, 0.0, gem * 1.7, dark, clear, 14);
		int bright = Glow.color(0xFFFFFF, shown);
		int cut = Glow.color(core, shown);
		int deep = Glow.color(holdPrey ? 0xE0304A : 0x2FA8D8, shown);
		paint.quad(top, bright, left, cut, front, cut, front, cut);
		paint.quad(top, cut, right, deep, front, cut, front, cut);
		paint.quad(bottom, deep, left, cut, front, cut, front, cut);
		paint.quad(bottom, deep, right, deep, front, deep, front, deep);

		// Filling up around the outside while you hold on.
		if (wound > 0.0F) {
			double end = -Math.PI * 0.5 + Math.PI * 2.0 * wound;
			paint.arc(front, u, v, size * 1.62, size * 1.72, -Math.PI * 0.5, end, Glow.color(main, shown), Glow.color(light, shown), 6 + (int)(wound * 34.0F));
		}
	}

	private static void pointer(final Glow paint, final Vec3 center, final Vec3 ray, final Vec3 side, final double size, final double from, final double length, final double wide, final int color) {
		Vec3 tip = center.add(ray.scale(size * from));
		Vec3 end = center.add(ray.scale(size * (from + length)));
		paint.quad(tip, color, end.add(side.scale(size * wide)), color, end.subtract(ray.scale(size * length * 0.35)), color, end.subtract(side.scale(size * wide)), color);
	}

	private static boolean canTarget(final Player player, final LivingEntity entity) {
		return entity.isAlive()
			&& !(entity instanceof ArmorStand)
			&& !entity.isInvisibleTo(player)
			&& !(entity instanceof Player other && (other.isCreative() || other.isSpectator() || !player.canHarmPlayer(other)))
			&& !(entity instanceof OwnableEntity pet && pet.getOwner() == player);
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
		List<Diver> divers = divers(client);
		float seconds = Math.clamp((now - lastFrame) / 1.0E9F, 0.0F, 0.1F);
		lastFrame = now;
		marker += ((locked ? 1.0F : 0.0F) - marker) * (float)BlockVisual.ease(16.0, seconds);
		LivingEntity aimedAt = marker > 0.02F && target != null && !target.isRemoved() ? target : null;
		float rush = client.options.getCameraType().isFirstPerson() ? CameraFeel.rush() : 0.0F;
		if (active.isEmpty() && beams.isEmpty() && aimedAt == null && rush < 0.03F && hold == null && Ground.isQuiet() && divers.isEmpty() && Flair.isQuiet()) {
			return;
		}

		float partialTicks = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Vec3 aimedPos = aimedAt == null ? Vec3.ZERO : aimedAt.getPosition(partialTicks).add(0.0, aimedAt.getBbHeight() * 0.5, 0.0);
		if (hold != null && holdShown != null) {
			holdShown = holdShown.lerp(hold, BlockVisual.ease(22.0, seconds));
		}

		Vec3 shown = hold == null ? null : holdShown;
		Vec3 heading = heading(client.player);
		Vec3 eye = context.levelState().cameraRenderState.pos;
		double time = now / 1.0E9 % 3600.0;
		PoseStack poseStack = context.poseStack();
		Ground.render(poseStack, context.submitNodeCollector(), eye, forward(client), now);
		if (shown != null || !divers.isEmpty() || active.stream().anyMatch(effect -> effect.effect == Net.Effect.METEOR)) {
			// Added light turns white against a bright sky. Fire has to cover what is behind it to stay orange.
			context.submitNodeCollector().submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, buffer) -> {
				Glow fire = new Glow(pose, buffer);
				if (shown != null) {
					drawHold(fire, null, shown.subtract(eye), time, (now - holdFound) / 1.0E9F);
				}

				for (Diver diver : divers) {
					drawDive(fire, diver.pos.subtract(eye), diver.velocity, time);
				}

				for (Active effect : active) {
					if (effect.effect == Net.Effect.METEOR) {
						drawPillar(fire, effect.pos.subtract(eye), effect, effect.progress(now));
					}
				}
			});
		}

		context.submitNodeCollector().submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, buffer) -> {
			Glow glow = new Glow(pose, buffer);
			for (Beam beam : beams) {
				drawBeam(glow, beam, eye, time);
			}

			if (aimedAt != null) {
				drawMarker(glow, aimedPos.subtract(eye), Math.max(aimedAt.getBbWidth(), aimedAt.getBbHeight() * 0.6), time);
			}

			if (shown != null) {
				drawHold(null, glow, shown.subtract(eye), time, (now - holdFound) / 1.0E9F);
			}

			Flair.render(glow, client, eye, partialTicks, now);
			for (Player player : client.level.players()) {
				if (player.getAttachedOrElse(Moves.CHARGING, false) && !(player == client.player && client.options.getCameraType().isFirstPerson())) {
					drawGather(glow, hand(client, player, partialTicks).subtract(eye), player.getId(), time);
				}
			}

			if (rush >= 0.03F) {
				drawRush(glow, heading, rush, time);
			}

			for (Active effect : active) {
				Vec3 at = effect.pos.subtract(eye);
				float progress = effect.progress(now);
				switch (effect.effect) {
					case SHOCKWAVE -> {
						float age = (now - effect.start) / 1.0E9F;
						float ring = age / (0.32F + effect.size * 0.03F);
						if (ring < 1.0F) {
							drawShockwave(glow, at, effect.size, effect.color, ring);
						}

						if (effect.grounded) {
							drawCracks(glow, at, effect.size * 0.85, effect.color, effect.start, progress);
						}
					}
					case METEOR -> drawMeteor(glow, at, effect, progress);
					case NOVA -> drawNova(glow, at, effect, progress);
					case RIP -> drawRip(glow, at, effect, progress);
					case PULSE -> drawPulse(glow, at, effect, progress);
					default -> drawSpark(glow, at, effect, progress);
				}
			}
		});
	}

	/** Light being drawn into a hand that is winding up. */
	private static void drawGather(final Glow glow, final Vec3 at, final int seed, final double time) {
		for (int i = 0; i < 9; i++) {
			double cycle = time * 2.2 + i / 9.0;
			double along = cycle - Math.floor(cycle);
			long roll = seed * 31L + i * 7919L + (long)Math.floor(cycle) * 104729L;
			Vec3 way = new Vec3(noise(roll), noise(roll + 1), noise(roll + 2)).normalize();
			double far = 1.3 * (1.0 - along * along);
			glow.ribbon(at.add(way.scale(far)), at.add(way.scale(far + 0.4 * along)), Vec3.ZERO, 0.045, 0.0, Glow.color(0xFFFFFF, (float)along), Glow.color(0xFFB45A, 0.0F));
		}

		Vec3 forward = at.lengthSqr() < 0.01 ? Z : at.normalize();
		Vec3 u = forward.cross(Math.abs(forward.y) > 0.95 ? X : Y).normalize();
		glow.ring(at, u, u.cross(forward), 0.0, 0.34 + 0.05 * Math.sin(time * 23.0), Glow.color(0xFFF2D0, 0.85F), Glow.color(0xFFB45A, 0.0F), 16);
	}

	private static Vec3 forward(final Minecraft client) {
		var forward = client.gameRenderer.mainCamera().forwardVector();
		return new Vec3(forward.x(), forward.y(), forward.z());
	}

	private record Diver(Vec3 pos, Vec3 velocity) {
	}

	/** Everyone coming down as a meteor, except behind your own eyes. */
	private static List<Diver> divers(final Minecraft client) {
		List<Diver> divers = new ArrayList<>();
		float partialTicks = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		for (Player player : client.level.players()) {
			if (player.getAttachedOrElse(Moves.DIVING, false) && !(player == client.player && client.options.getCameraType().isFirstPerson())) {
				divers.add(new Diver(player.getPosition(partialTicks).add(0.0, 0.7, 0.0), new Vec3(player.getX() - player.xo, Math.min(-0.5, player.getY() - player.yo), player.getZ() - player.zo)));
			}
		}

		return divers;
	}

	/** A falling star: a hot bow wave below, and tongues of fire licking upwards. */
	private static void drawDive(final Glow glow, final Vec3 at, final Vec3 velocity, final double time) {
		Vec3 up = velocity.normalize().reverse();
		Vec3 u = up.cross(Math.abs(up.y) > 0.95 ? X : Y).normalize();
		Vec3 v = u.cross(up);
		for (int i = 0; i < 16; i++) {
			double angle = Math.PI * 2.0 * i / 16.0 + time * 3.0;
			Vec3 ray = u.scale(Math.cos(angle)).add(v.scale(Math.sin(angle)));
			double flicker = 0.75 + 0.25 * Math.sin(time * 31.0 + i * 2.4);
			Vec3 nose = at.subtract(up.scale(1.15));
			Vec3 shoulder = at.add(ray.scale(0.75));
			Vec3 tip = at.add(ray.scale(0.35)).add(up.scale(3.2 + flicker * 2.6));
			glow.ribbon(nose, shoulder, Vec3.ZERO, 0.1, 0.24, Glow.color(0xFFF2C0, 0.8F), Glow.color(0xFF9A30, 0.7F));
			glow.ribbon(shoulder, tip, Vec3.ZERO, 0.24, 0.02, Glow.color(0xFF9A30, 0.7F), Glow.color(0xFF3A10, 0.0F));
		}
	}

	/** Glowing cracks racing outwards over the ground, then cooling down. */
	private static void drawCracks(final Glow glow, final Vec3 at, final double size, final int color, final long start, final float progress) {
		double grown = Math.min(1.0, progress * 6.0);
		float fade = progress < 0.25F ? 1.0F : (1.0F - progress) / 0.75F;
		int arms = 6 + (int)Math.min(5.0, size * 0.6);
		Vec3 ground = at.add(0.0, 0.03, 0.0);
		Vec3 above = ground.add(0.0, 40.0, 0.0);
		for (int arm = 0; arm < arms; arm++) {
			long seed = start / 1000L + arm * 7919L;
			double angle = Math.PI * 2.0 * (arm + noise(seed) * 0.35) / arms;
			double length = size * (0.75 + noise(seed + 1) * 0.25) * grown;
			Vec3 last = ground;
			for (int i = 1; i <= 5; i++) {
				double along = i / 5.0;
				angle += noise(seed + 10 + i) * 0.38;
				Vec3 next = last.add(Math.cos(angle) * length / 5.0, 0.0, Math.sin(angle) * length / 5.0);
				double wide = 0.13 * (1.0 - along * 0.85) * (0.4 + fade * 0.6);
				double before = 0.13 * (1.0 - (along - 0.2) * 0.85) * (0.4 + fade * 0.6);
				// Lying flat, so turned towards a point straight above instead of the camera.
				glow.ribbon(last, next, above, before * 2.4, wide * 2.4, Glow.color(color, 0.6F * fade), Glow.color(color, 0.6F * fade));
				glow.ribbon(last, next, above, before * 0.7, wide * 0.7, Glow.color(0xFFFFFF, fade * fade), Glow.color(0xFFFFFF, fade * fade));
				if (i == 2 || i == 3) {
					double fork = angle + (noise(seed + 20 + i) > 0.0 ? 0.9 : -0.9);
					Vec3 end = next.add(Math.cos(fork) * length * 0.2, 0.0, Math.sin(fork) * length * 0.2);
					glow.ribbon(next, end, above, wide * 1.6, 0.0, Glow.color(color, 0.6F * fade), Glow.color(color, 0.0F));
				}

				last = next;
			}
		}
	}

	/** Fire erupting from the crater, twisting as it climbs. */
	private static void drawPillar(final Glow glow, final Vec3 at, final Active effect, final float progress) {
		float burn = Math.min(1.0F, progress * 2.4F);
		if (burn < 1.0F) {
			double rise = 1.0 - (1.0 - burn) * (1.0 - burn);
			float fade = (1.0F - burn) * (1.0F - burn * 0.5F);
			double height = effect.size * 1.35;
			for (int i = 0; i < 18; i++) {
				long seed = effect.start / 1000L + i * 7919L;
				double angle = Math.PI * 2.0 * i / 18.0;
				double radius = effect.size * (0.16 + rise * 0.3) * (0.8 + noise(seed) * 0.3);
				double top = height * (0.6 + noise(seed + 1) * 0.4) * rise;
				Vec3 last = null;
				for (int step = 0; step <= 4; step++) {
					double along = step / 4.0;
					double turned = angle + along * 1.1 + burn * 1.6;
					double wide = radius * (1.0 - along * 0.45);
					Vec3 next = at.add(Math.cos(turned) * wide, along * top, Math.sin(turned) * wide);
					if (last != null) {
						float a = fade * (1.0F - (step - 1) / 4.0F);
						float b = fade * (1.0F - step / 4.0F);
						glow.ribbon(last, next, Vec3.ZERO, 0.34, 0.26, Glow.color(step == 1 ? 0xFFE08A : 0xFF7A20, a * 0.8F), Glow.color(0xFF5A18, b * 0.8F));
					}

					last = next;
				}
			}
		}
	}

	private static void drawMeteor(final Glow glow, final Vec3 at, final Active effect, final float progress) {
		drawCracks(glow, at, effect.size * 1.15, effect.color, effect.start + 5_000_000L, progress);
		float burn = Math.min(1.0F, progress * 2.4F);
		if (burn < 1.0F) {
			float fade = (1.0F - burn) * (1.0F - burn * 0.5F);
			glow.ring(at.add(0.0, 0.08, 0.0), X, Z, 0.0, effect.size * (0.8 - 0.5 * (1.0 - burn) * (1.0 - burn)), Glow.color(0xFFFFFF, fade), Glow.color(0xFF6A18, 0.0F), 28);
		}

		// Embers hang in the air a little longer.
		float seconds = (System.nanoTime() - effect.start) / 1.0E9F;
		drawEmbers(glow, at, effect.start, 16, effect.size * 1.2, seconds, 1.0F - progress, 0xFF9A30);
	}

	/** Everything a black hole swallowed, back at once: a shell of light, a needle through the sky and a ring across the land. */
	private static void drawNova(final Glow glow, final Vec3 at, final Active effect, final float progress) {
		float fade = (1.0F - progress) * (1.0F - progress);
		double out = 1.0 - Math.pow(1.0 - progress, 3.0);
		double size = effect.size;
		Vec3 up = at.lengthSqr() < 0.01 ? Y : at.normalize();
		Vec3 u = up.cross(Math.abs(up.y) > 0.95 ? X : Y).normalize();
		Vec3 v = u.cross(up);
		float flash = Math.max(0.0F, 1.0F - progress * 5.0F);
		if (flash > 0.0F) {
			glow.ring(at, u, v, 0.0, size * (0.25 + out * 0.5), Glow.color(0xFFFFFF, flash), Glow.color(effect.color, 0.0F), 40);
		}

		// The edge of the shell, always facing the camera.
		double shell = size * 1.25 * out;
		glow.ring(at, u, v, shell * 0.8, shell, Glow.color(effect.color, 0.0F), Glow.color(0xE9D8FF, 0.9F * fade), 64);
		glow.ring(at, u, v, shell, shell * 1.05, Glow.color(0xE9D8FF, 0.9F * fade), Glow.color(effect.color, 0.0F), 64);
		Vec3 tiltX = new Vec3(1.0, 0.18, 0.0).normalize();
		Vec3 tiltZ = new Vec3(-0.08, 0.32, 1.0).normalize();
		double wave = size * 2.6 * out;
		glow.ring(at, tiltX, tiltZ, wave * 0.72, wave, Glow.color(0xFF7A2A, 0.0F), Glow.color(0xFFD9A0, 0.95F * fade), 72);
		glow.ring(at, tiltX, tiltZ, wave, wave * 1.03, Glow.color(0xFFD9A0, 0.95F * fade), Glow.color(0x7A2BFF, 0.0F), 72);
		double needle = 90.0 * Math.min(1.0, progress * 7.0);
		double wide = 1.9 * (1.0 - progress) * (1.0 - progress);
		for (int side = -1; side <= 1; side += 2) {
			Vec3 tip = at.add(0.0, needle * side, 0.0);
			glow.ribbon(at, tip, Vec3.ZERO, wide * 1.6, wide * 0.3, Glow.color(0x9A5BFF, 0.8F * fade), Glow.color(0x5A2BFF, 0.0F));
			glow.ribbon(at, tip, Vec3.ZERO, wide * 0.5, wide * 0.1, Glow.color(0xFFFFFF, fade), Glow.color(0xFFFFFF, 0.0F));
		}

		for (int i = 0; i < 28; i++) {
			long seed = effect.start / 1000L + i * 7919L;
			Vec3 way = new Vec3(noise(seed), noise(seed + 1) + 0.2, noise(seed + 2)).normalize();
			double far = size * 1.7 * out * (0.7 + noise(seed + 3) * 0.3);
			glow.ribbon(at.add(way.scale(far)), at.add(way.scale(far * 0.72)), Vec3.ZERO, 0.14, 0.0, Glow.color(0xFFFFFF, fade), Glow.color(i % 2 == 0 ? 0xFF9A3C : effect.color, 0.0F));
		}

		drawEmbers(glow, at, effect.start, 20, size * 0.7, (System.nanoTime() - effect.start) / 1.0E9F, fade, 0xFFB45A);
	}

	/** Light bursting out of the hole where a block used to be. */
	private static void drawRip(final Glow glow, final Vec3 at, final Active effect, final float progress) {
		float fade = 1.0F - progress;
		double shoot = 1.0 - (1.0 - progress) * (1.0 - progress) * (1.0 - progress);
		for (int corner = 0; corner < 8; corner++) {
			double angle = Math.PI * 2.0 * corner / 8.0 + Math.PI / 8.0;
			Vec3 edge = at.add(Math.cos(angle) * 0.5, 0.45, Math.sin(angle) * 0.5);
			Vec3 tip = edge.add(Math.cos(angle) * 0.45 * shoot, 1.5 * shoot * fade + 0.1, Math.sin(angle) * 0.45 * shoot);
			glow.ribbon(edge, tip, Vec3.ZERO, 0.17 * fade, 0.0, Glow.color(effect.color, 0.75F * fade), Glow.color(effect.color, 0.0F));
		}

		glow.ring(at.add(0.0, 0.53, 0.0), X, Z, 0.5 + shoot * 0.7, 0.62 + shoot * 1.0, Glow.color(0xFFFFFF, 0.7F * fade * fade), Glow.color(effect.color, 0.0F), 24);
		drawEmbers(glow, at.add(0.0, 0.5, 0.0), effect.start, 7, 1.6, progress * 0.55F, fade, effect.color);
	}

	private static void drawEmbers(final Glow glow, final Vec3 at, final long start, final int count, final double force, final float seconds, final float fade, final int color) {
		for (int i = 0; i < count; i++) {
			long seed = start / 1000L + i * 6007L;
			double angle = Math.PI * 2.0 * (i + noise(seed)) / count;
			double out = force * (1.0 + noise(seed + 1) * 0.6);
			double up = force * (1.5 + noise(seed + 2) * 0.8);
			Vec3 velocity = new Vec3(Math.cos(angle) * out, up - 9.0 * seconds, Math.sin(angle) * out);
			Vec3 spot = at.add(Math.cos(angle) * out * seconds, up * seconds - 4.5 * seconds * seconds, Math.sin(angle) * out * seconds);
			glow.ribbon(spot, spot.subtract(velocity.scale(0.05)), Vec3.ZERO, 0.05 * fade, 0.0, Glow.color(0xFFFFFF, fade), Glow.color(color, 0.0F));
		}
	}

	private static Vec3 heading(final @Nullable Player player) {
		if (player == null) {
			return Z;
		}

		Vec3 motion = player.getVehicle() instanceof GravityBlock board ? board.position().subtract(board.xo, board.yo, board.zo) : player.getDeltaMovement();
		return motion.lengthSqr() < 0.01 ? player.getLookAngle() : motion.normalize();
	}

	/** Three arcs closing in on whatever the next throw will hit. */
	private static void drawMarker(final Glow glow, final Vec3 at, final double size, final double time) {
		Vec3 forward = at.normalize();
		Vec3 u = forward.cross(Math.abs(forward.y) > 0.95 ? X : Y).normalize();
		Vec3 v = u.cross(forward);
		double distance = at.length();
		double radius = (size * 0.75 + 0.2) * (1.0 + (1.0 - marker) * 1.4);
		double width = 0.03 + distance * 0.0035;
		int bright = Glow.color(Style.COLORS[Hud.state().rank()], 0.95F * marker);
		int white = Glow.color(0xFFFFFF, 0.85F * marker);
		// Nudged towards the eye, so it is not buried in the mob.
		Vec3 center = at.subtract(forward.scale(Math.min(size * 0.8, distance * 0.5)));
		for (int arc = 0; arc < 3; arc++) {
			double start = time * 1.6 + arc * Math.PI * 2.0 / 3.0 + (1.0 - marker) * 3.0;
			Vec3 last = null;
			for (int i = 0; i <= 8; i++) {
				double angle = start + i * 0.16;
				Vec3 ray = u.scale(Math.cos(angle)).add(v.scale(Math.sin(angle)));
				Vec3 next = center.add(ray.scale(radius));
				if (last != null) {
					glow.ribbon(last, next, Vec3.ZERO, width, width, bright, bright);
				}

				last = next;
			}

			double tip = start + 0.64;
			Vec3 ray = u.scale(Math.cos(tip)).add(v.scale(Math.sin(tip)));
			glow.ribbon(center.add(ray.scale(radius * 1.02)), center.add(ray.scale(radius * 0.72)), Vec3.ZERO, width * 1.6, 0.0, white, white);
		}
	}

	/** Streaks of light rushing past, faster and denser the faster you go. */
	private static void drawRush(final Glow glow, final Vec3 heading, final float rush, final double time) {
		Vec3 u = heading.cross(Math.abs(heading.y) > 0.95 ? X : Y).normalize();
		Vec3 v = u.cross(heading);
		// Falling this fast sets the air on fire.
		boolean burning = heading.y < -0.8;
		int head = burning ? 0xFFD060 : 0xFFFFFF;
		int tail = burning ? 0xFF4A10 : 0xBFA0FF;
		double width = burning ? 0.055 : 0.02;
		for (int i = 0; i < STREAKS; i++) {
			double cycle = time * (2.2 + noise(i * 31L) * 0.5) + noise(i * 17L);
			double run = Math.floor(cycle);
			double along = cycle - run;
			long seed = i * 7919L + (long)run * 104729L;
			double angle = Math.PI * 2.0 * (i + noise(seed)) / STREAKS;
			double radius = 2.2 + (noise(seed + 1) + 1.0) * 1.3;
			Vec3 offset = u.scale(Math.cos(angle) * radius).add(v.scale(Math.sin(angle) * radius));
			Vec3 front = offset.add(heading.scale(15.0 - along * 18.0));
			float fade = rush * (burning ? 0.9F : 0.55F) * (float)Math.sin(along * Math.PI);
			glow.ribbon(front, front.add(heading.scale(-1.5 - rush * 3.0)), Vec3.ZERO, width, 0.0, Glow.color(head, fade), Glow.color(tail, 0.0F));
		}
	}

	private static List<Beam> beams(final Minecraft client) {
		List<Beam> beams = new ArrayList<>();
		float partialTicks = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		for (Player player : client.level.players()) {
			List<Integer> held = player.getAttachedOrElse(Telekinesis.HELD_IDS, List.of());
			Vec3 zip = player.getAttached(Moves.ZIP_TO);
			if (zip == null) {
				ZIPS.remove(player.getId());
			}

			if (held.isEmpty() && zip == null || player.isInvisible()) {
				continue;
			}

			Vec3 hand = hand(client, player, partialTicks);
			boolean ownEyes = player == client.player && client.options.getCameraType().isFirstPerson();
			Vec3 eye = player.getEyePosition(partialTicks);
			Vec3 look = player.getViewVector(partialTicks);
			if (zip != null) {
				// Shoots out of the hand instead of just being there.
				double age = (System.nanoTime() - ZIPS.computeIfAbsent(player.getId(), id -> System.nanoTime())) / 1.0E9;
				// It cracks like a whip, then pulls taut.
				beams.add(new Beam(hand, hand.lerp(zip, Math.min(1.0, age / 0.09)), 3, 1.0F, 0xFFB45A, Math.exp(-age * 7.0)));
			}

			int color = player == client.player ? Style.COLORS[Hud.state().rank()] : BEAM_COLOR;
			for (int id : held) {
				Entity entity = client.level.getEntity(id);
				if (entity == null || entity == client.player) {
					continue;
				}

				Vec3 end = entity instanceof GravityBlock block ? BlockVisual.of(block).position : entity.getPosition(partialTicks).add(0.0, entity.getBbHeight() * 0.5, 0.0);
				// A beam to something beside or behind your own head would smear across the whole screen.
				float strength = ownEyes ? (float)Math.clamp((end.subtract(eye).normalize().dot(look) - 0.35) * 3.0, 0.0, 1.0) : 1.0F;
				if (strength > 0.0F) {
					beams.add(new Beam(hand, end, id, strength, color, 0.0));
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
			// At the end of an arm that is stretched out to where they are looking.
			.add(0.0, player.getBbHeight() * 0.74, 0.0)
			.add(Vec3.directionFromRotation(0.0F, body + 90.0F).scale(0.34 * side))
			.add(player.getViewVector(partialTicks).scale(0.8));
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
			if (beam.slack > 0.01) {
				double crack = beam.slack * belly * Math.min(1.1, length * 0.07);
				middle = middle.add(side.scale(Math.sin(along * 13.0 - time * 38.0) * crack)).add(up.scale(Math.cos(along * 13.0 - time * 38.0) * crack));
			}

			double phase = along * 7.0 - time * 9.0 + beam.seed;
			Vec3 strand = middle.add(side.scale(Math.sin(phase) * belly * 0.05)).add(up.scale(Math.cos(phase * 0.8) * belly * 0.05));
			int soft = Glow.color(beam.color, 0.38F * beam.strength);
			int bright = Glow.color(STRAND_COLOR, 0.8F * beam.strength);
			glow.ribbon(lastGlow, middle, Vec3.ZERO, 0.1 * lastTaper, 0.1 * taper, soft, soft);
			glow.ribbon(lastStrand, strand, Vec3.ZERO, 0.016 * lastTaper, 0.016 * taper, bright, bright);
			lastGlow = middle;
			lastStrand = strand;
			lastTaper = taper;
		}

		// Beads of light running up into the hand.
		for (int i = 0; i < 2; i++) {
			double along = 1.0 - (time * 1.7 + i * 0.5 + beam.seed * 0.37) % 1.0;
			double end = Math.min(1.0, along + 0.07);
			Vec3 a = from.add(path.scale(along)).add(0.0, Math.sin(along * Math.PI) * Math.min(0.3, length * 0.05), 0.0);
			Vec3 b = from.add(path.scale(end)).add(0.0, Math.sin(end * Math.PI) * Math.min(0.3, length * 0.05), 0.0);
			double wide = 0.07 * Math.min(1.0, 0.25 + along * 1.5);
			glow.ribbon(a, b, Vec3.ZERO, wide, 0.0, Glow.color(0xFFFFFF, 0.9F * beam.strength), Glow.color(beam.color, 0.0F));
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

	private static void drawSpark(final Glow glow, final Vec3 at, final Active effect, final float whole) {
		drawEmbers(glow, at, effect.start, 6, 2.0 + effect.size, whole * 0.45F, 1.0F - whole, effect.color);
		float progress = whole * 2.2F;
		if (progress >= 1.0F) {
			return;
		}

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

		double burst = effect.size * (0.3 + eased * 0.95);
		glow.ring(at, u, v, burst * 0.86, burst, Glow.color(effect.color, 0.0F), Glow.color(0xFFFFFF, 0.75F * fade), 24);
		double flash = effect.size * 0.55 * (0.5 + eased);
		glow.ring(at, u, v, 0.0, flash, Glow.color(0xFFFFFF, 0.7F * fade * fade), Glow.color(effect.color, 0.0F), 16);
	}

	/** Repeatable noise from -1 to 1. */
	static double noise(final long seed) {
		long x = seed * 0x9E3779B97F4A7C15L;
		x ^= x >>> 32;
		x *= 0xD6E8FEB86659FD93L;
		x ^= x >>> 32;
		return (x & 0xFFFF) / 32767.5 - 1.0;
	}
}
