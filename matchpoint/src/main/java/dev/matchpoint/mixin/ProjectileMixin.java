package dev.matchpoint.mixin;

import dev.matchpoint.Game;
import dev.matchpoint.Matchpoint;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Something thrown reaches someone. In 1.8.9 fights even a snowball pushes. */
@Mixin(Projectile.class)
abstract class ProjectileMixin {
	@Inject(method = "hitTargetOrDeflectSelf", at = @At("HEAD"))
	private void matchpoint$hits(HitResult hit, CallbackInfoReturnable<Object> info) {
		Projectile self = (Projectile) (Object) this;
		Game game = Matchpoint.game();
		if (game != null && self.level() instanceof ServerLevel) game.onProjectile(self, hit);
	}
}
