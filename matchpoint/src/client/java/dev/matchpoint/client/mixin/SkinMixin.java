package dev.matchpoint.client.mixin;

import com.mojang.authlib.GameProfile;
import dev.matchpoint.client.Skins;
import java.util.UUID;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Whoever has no skin gets one of the game's. A bot gets its own. */
@Mixin(DefaultPlayerSkin.class)
abstract class SkinMixin {
	@Inject(method = "get(Ljava/util/UUID;)Lnet/minecraft/world/entity/player/PlayerSkin;", at = @At("HEAD"), cancellable = true)
	private static void matchpoint$own(UUID id, CallbackInfoReturnable<PlayerSkin> result) {
		PlayerSkin own = Skins.of(id);
		if (own != null) result.setReturnValue(own);
	}

	@Inject(method = "get(Lcom/mojang/authlib/GameProfile;)Lnet/minecraft/world/entity/player/PlayerSkin;", at = @At("HEAD"), cancellable = true)
	private static void matchpoint$own(GameProfile profile, CallbackInfoReturnable<PlayerSkin> result) {
		PlayerSkin own = Skins.of(profile.id());
		if (own != null) result.setReturnValue(own);
	}
}
