package dev.matchpoint;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** The ball for soccer. It rolls, bounces off walls, goes along with whoever walks into it and flies when it's kicked. */
final class Slimeball {
	/** How big it is, from its middle. */
	static final double BALL = 0.65;

	/** The grass it's on: its middle, how far it is to the ends and the sides, and how big the goals are. */
	record Pitch(Vec3 middle, double half, double wide, double goalWide, double goalTall) {
	}

	private final ServerLevel level;
	Vec3 at, goes;
	private final Displays.Ball shown;
	/** When it was last heard, so rolling along with someone doesn't become one long noise. */
	private int heard = -100;

	Slimeball(ServerLevel level, Vec3 at, Vec3 goes) {
		this.level = level;
		this.at = at;
		this.goes = goes;
		shown = Displays.ball(level, at, Blocks.SLIME_BLOCK.defaultBlockState(), (float) BALL * 2);
	}

	void gone() {
		if (shown != null) shown.gone();
	}

	/** Shows where it is now. */
	void show() {
		if (shown != null) shown.move(at, goes);
		if (goes.lengthSqr() > 1.1) level.sendParticles(ParticleTypes.ITEM_SLIME, at.x, at.y, at.z, 3, 0.3, 0.3, 0.3, 0);
	}

	/** Whoever walks into it takes it along, a little faster than they are. True when they touch it. */
	boolean walked(ServerPlayer p, Vec3 now, Vec3 pace) {
		double dx = at.x - now.x, dz = at.z - now.z, far = Math.hypot(dx, dz);
		if (far > BALL + 0.42 || at.y < now.y - BALL || at.y > now.y + p.getBbHeight() + BALL) return false;
		Vec3 out = far < 0.05 ? Play.away(Vec3.ZERO, new Vec3(p.getLookAngle().x, 0, p.getLookAngle().z)) : new Vec3(dx / far, 0, dz / far);
		at = new Vec3(now.x + out.x * (BALL + 0.43), at.y, now.z + out.z * (BALL + 0.43));
		double along = goes.x * out.x + goes.z * out.z, wants = Math.max(pace.length() * 1.35, 0.1);
		// Their body stops a shot, too.
		if (along < wants) squish(4, (float) Math.clamp(0.45 + pace.length() * 1.2 + Math.max(0, -along) * 0.6, 0.5, 1.1));
		if (along < wants) goes = new Vec3(goes.x + out.x * (wants - along * (along < -0.25 ? 1.25 : 1)), Math.max(goes.y, pace.length() > 0.24 ? 0.08 : 0), goes.z + out.z * (wants - along * (along < -0.25 ? 1.25 : 1)));
		return true;
	}

	/** Close enough, and more or less where they look. Nobody has to aim at their feet. */
	boolean reached(ServerPlayer p) {
		Vec3 to = at.subtract(p.getEyePosition());
		return at.distanceTo(p.position().add(0, 0.8, 0)) <= 3.1 && (to.multiply(1, 0, 1).length() <= 0.9 || to.multiply(1, 0, 1).normalize().dot(Play.away(Vec3.ZERO, p.getLookAngle())) >= 0.35);
	}

	void kick(ServerPlayer p, Vec3 look) {
		double power = p.isSprinting() ? 1.45 : 1.1;
		Vec3 flat = Play.away(Vec3.ZERO, look);
		double up = Math.clamp(look.y * 0.9 + 0.22, 0.1, 0.75);
		goes = new Vec3(flat.x * power, up * power * 0.75, flat.z * power);
		at = at.add(0, 0.05, 0);
		noise("entity.slime.squish", 1.2f, p.isSprinting() ? 0.7f : 1);
		heard = level.getServer().getTickCount();
		noise("entity.player.attack.strong", 0.6f, 1.2f);
		level.sendParticles(ParticleTypes.ITEM_SLIME, at.x, at.y, at.z, 12, 0.3, 0.3, 0.3, 0.1);
	}

	/** A part of a tick: falls, bounces, and maybe goes in. Says at which end it did, 1 or -1, and otherwise 0. */
	int roll(double part, Pitch on) {
		goes = goes.add(0, -0.055 * part, 0);
		at = at.add(goes.scale(part));
		Vec3 middle = on.middle;
		double floor = middle.y + BALL, wide = on.wide + 0.5 - BALL, x = at.x - middle.x, z = at.z - middle.z;
		if (at.y < floor) {
			at = new Vec3(at.x, floor, at.z);
			if (goes.y < -0.14) squish(2, (float) Math.clamp(-goes.y * 1.6, 0.35, 1));
			goes = new Vec3(goes.x, goes.y < -0.14 ? -goes.y * 0.6 : 0, goes.z);
		}
		if (at.y <= floor + 0.02) goes = goes.multiply(1 - 0.03 * part * 2, 1, 1 - 0.03 * part * 2);
		if (at.y > middle.y + 13) goes = new Vec3(goes.x, -Math.abs(goes.y), goes.z);
		if (Math.abs(z) > wide) {
			at = new Vec3(at.x, at.y, middle.z + Math.signum(z) * wide);
			goes = new Vec3(goes.x, goes.y, -goes.z * 0.75);
			bounce();
		}
		boolean mouth = Math.abs(z) < on.goalWide + 0.5 - BALL * 0.6 && at.y < middle.y + on.goalTall;
		if (Math.abs(x) > on.half + 0.5 - BALL && !mouth) {
			at = new Vec3(middle.x + Math.signum(x) * (on.half + 0.5 - BALL), at.y, at.z);
			goes = new Vec3(-goes.x * 0.75, goes.y, goes.z);
			bounce();
		}
		return mouth && Math.abs(x) > on.half + 0.5 + BALL ? (int) Math.signum(x) : 0;
	}

	/** What a goal looks like. */
	void burst() {
		level.sendParticles(ParticleTypes.ITEM_SLIME, at.x, at.y, at.z, 80, 0.8, 0.8, 0.8, 0.3);
	}

	private void bounce() {
		if (goes.lengthSqr() > 0.0016) squish(2, (float) Math.clamp(0.4 + goes.length() * 0.5, 0.4, 1));
	}

	/** Whatever it touches, it's made of slime. Not again within a few ticks. */
	private void squish(int apart, float volume) {
		int now = level.getServer().getTickCount();
		if (now - heard < apart) return;
		heard = now;
		noise("entity.slime.squish_small", volume, 0.95f + level.getRandom().nextFloat() * 0.25f);
	}

	private void noise(String sound, float volume, float pitch) {
		BuiltInRegistries.SOUND_EVENT.get(Identifier.withDefaultNamespace(sound)).ifPresent(s -> level.playSound(null, at.x, at.y, at.z, s.value(), SoundSource.PLAYERS, volume, pitch));
	}
}
