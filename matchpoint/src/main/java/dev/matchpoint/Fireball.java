package dev.matchpoint;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A fireball someone throws. It flies straight ahead, and whoever hits it in time sends it back. */
final class Fireball extends LargeFireball {
	interface Hit {
		void at(Vec3 where, ServerPlayer by);
	}

	private final double floor;
	private final Hit hits;

	private Fireball(ServerPlayer by, Vec3 way, double floor, Hit hits) {
		super(by.level(), by, way, 0);
		this.floor = floor;
		this.hits = hits;
		setItem(new ItemStack(Items.FIRE_CHARGE));
		fly(way);
	}

	/** Out of someone's hand. @param floor how far down it goes before it's gone, @param hits what happens where it lands */
	static Fireball shoot(ServerPlayer by, double floor, Hit hits) {
		Vec3 look = by.getLookAngle();
		Fireball ball = new Fireball(by, look, floor, hits);
		ball.setPos(by.getEyePosition().add(look.scale(0.6)).subtract(0, 0.5, 0));
		by.level().addFreshEntity(ball);
		return ball;
	}

	/** What a blast does to someone nearby, apart from hurting. Nothing when they're too far away. Their own one carries them on the way they're running. */
	static void launch(Game game, ServerPlayer p, ServerPlayer by, Vec3 at, double reach, double push) {
		Vec3 way = p.position().add(0, 0.9, 0).subtract(at);
		if (way.length() > reach) return;
		double near = 1 - way.length() / reach;
		Vec3 flat = new Vec3(way.x, 0, way.z);
		flat = flat.length() < 0.05 ? p.getLookAngle().multiply(1, 0, 1).normalize().scale(0.3) : flat.normalize();
		double out = (0.55 + near) * push, up = 0.42 + near * 0.62 * push;
		Vec3 speed = game.speed(p), run = new Vec3(speed.x, 0, speed.z);
		boolean jumps = p == by && run.length() > 0.12;
		if (jumps) flat = run.normalize().scale(1.5).add(flat.scale(0.5)).normalize();
		double keeps = jumps ? 0.8 : 0.3;
		Play.push(p, speed.x * keeps + flat.x * out, Math.max(up, speed.y * 0.3 + up), speed.z * keeps + flat.z * out);
		p.resetFallDistance();
	}

	private void fly(Vec3 way) {
		accelerationPower = 0.066;
		setDeltaMovement(way.normalize().scale(1.25));
	}

	@Override
	protected void onDeflection(boolean byPlayer) {
		super.onDeflection(byPlayer);
		fly(getDeltaMovement());
	}

	@Override
	protected void onHit(HitResult hit) {
		if (isRemoved()) return;
		Vec3 at = hit.getLocation().subtract(getDeltaMovement().normalize().scale(hit instanceof EntityHitResult ? 0.6 : 0.15));
		ServerPlayer by = getOwner() instanceof ServerPlayer p ? p : null;
		discard();
		hits.at(at, by);
	}

	@Override
	public void tick() {
		super.tick();
		if (!isRemoved() && (tickCount > 100 || getY() < floor)) discard();
	}

	@Override
	public boolean shouldBeSaved() {
		return false;
	}
}
