package dev.matchpoint.mixin;

import dev.matchpoint.Bot;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** A hit pushes a real player in their own game, and the server forgets about it. A bot has no game of its own, so for that one it counts here. */
@Mixin(Player.class)
abstract class BotPushMixin {
	@Redirect(method = "causeExtraKnockback", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Entity;syncVelocity:Z", ordinal = 0))
	private boolean matchpoint$push(Entity who) {
		return who.syncVelocity && !(who instanceof Bot);
	}
}
