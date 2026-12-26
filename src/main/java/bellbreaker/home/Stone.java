package bellbreaker.home;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableBallProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;

/** What a lobber throws. Hit it back with anything and it changes sides. */
public final class Stone extends ThrowableBallProjectile {
	public Stone(EntityType<? extends Stone> type, Level level) {
		super(type, level);
	}

	Stone(Level level, LivingEntity from) {
		super(Beasts.STONE, from, level, new ItemStack(Items.COBBLESTONE));
	}

	@Override
	protected Item getDefaultItem() {
		return Items.COBBLESTONE;
	}

	@Override
	protected double getDefaultGravity() {
		return 0.05;
	}

	@Override
	public boolean isPickable() {
		return true;
	}

	@Override
	public boolean hurtServer(net.minecraft.server.level.ServerLevel level, net.minecraft.world.damagesource.DamageSource source, float amount) {
		if (!(source.getEntity() instanceof net.minecraft.world.entity.player.Player p)) return false;
		setOwner(p);
		setDeltaMovement(p.getLookAngle().scale(1.5));
		syncVelocity = true;
		playSound(SoundEvents.PLAYER_ATTACK_STRONG, 1, 0.8f);
		return true;
	}

	@Override
	protected int getDamage(EntityHitResult hit) {
		return getOwner() instanceof net.minecraft.world.entity.player.Player ? 12 : 5;
	}

	@Override
	protected SoundEvent getHitSound() {
		return Beasts.ROCK;
	}
}
