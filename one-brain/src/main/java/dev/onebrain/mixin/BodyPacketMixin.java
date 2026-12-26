package dev.onebrain.mixin;

import dev.onebrain.BodyHooks;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps score for the report card. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class BodyPacketMixin {
	@Shadow
	public ServerPlayer player;

	@Inject(method = "handleAttack", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;attack(Lnet/minecraft/world/entity/Entity;)V"))
	private void onebrain$hit(ServerboundAttackPacket packet, CallbackInfo ci) {
		BodyHooks.hit(player);
	}

	@Inject(method = "handlePunch", at = @At("TAIL"))
	private void onebrain$punch(ServerboundPunchPacket packet, CallbackInfo ci) {
		BodyHooks.punched(player);
	}

	@Inject(method = "handlePlayerAction", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;drop(Z)V"))
	private void onebrain$drop(ServerboundPlayerActionPacket packet, CallbackInfo ci) {
		BodyHooks.dropped(player);
	}
}
