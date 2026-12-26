package dev.onebrain.mixin;

import dev.onebrain.PacketHooks;
import dev.onebrain.Rider;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundPickItemFromBlockPacket;
import net.minecraft.network.protocol.game.ServerboundPickItemFromEntityPacket;
import net.minecraft.network.protocol.game.ServerboundPlaceRecipePacket;
import net.minecraft.network.protocol.game.ServerboundPlayerAbilitiesPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** What a friend in the body presses goes to the body, if it's theirs to press. Nothing else gets through. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class PacketMixin {
	private static final String READY = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V";

	@Shadow
	public ServerPlayer player;

	@Inject(method = "handlePlayerInput", at = @At(value = "INVOKE", target = READY, shift = At.Shift.AFTER), cancellable = true)
	private void onebrain$handlePlayerInput(ServerboundPlayerInputPacket packet, CallbackInfo ci) {
		Rider rider = PacketHooks.friend(player);
		if (rider != null) {
			PacketHooks.move(rider, packet.input());
			player.setLastClientInput(packet.input());
			player.resetLastActionTime();
			ci.cancel();
		}
	}

	@Inject(method = "handlePlayerAction", at = @At(value = "INVOKE", target = READY, shift = At.Shift.AFTER), cancellable = true)
	private void onebrain$handlePlayerAction(ServerboundPlayerActionPacket packet, CallbackInfo ci) {
		Rider rider = PacketHooks.friend(player);
		if (rider != null) {
			if (PacketHooks.action(rider, packet)) {
				ci.cancel();
			}
		}
	}

	@Inject(method = "handleUseItemOn", at = @At(value = "INVOKE", target = READY, shift = At.Shift.AFTER), cancellable = true)
	private void onebrain$handleUseItemOn(ServerboundUseItemOnPacket packet, CallbackInfo ci) {
		Rider rider = PacketHooks.friend(player);
		if (rider != null) {
			PacketHooks.use(rider, packet.sequence(), false);
			ci.cancel();
		}
	}

	@Inject(method = "handleUseItem", at = @At(value = "INVOKE", target = READY, shift = At.Shift.AFTER), cancellable = true)
	private void onebrain$handleUseItem(ServerboundUseItemPacket packet, CallbackInfo ci) {
		Rider rider = PacketHooks.friend(player);
		if (rider != null) {
			PacketHooks.use(rider, packet.sequence(), true);
			ci.cancel();
		}
	}

	@Inject(method = "handleInteract", at = @At(value = "INVOKE", target = READY, shift = At.Shift.AFTER), cancellable = true)
	private void onebrain$handleInteract(ServerboundInteractPacket packet, CallbackInfo ci) {
		Rider rider = PacketHooks.friend(player);
		if (rider != null) {
			PacketHooks.use(rider, -1, false);
			ci.cancel();
		}
	}

	@Inject(method = "handleAttack", at = @At(value = "INVOKE", target = READY, shift = At.Shift.AFTER), cancellable = true)
	private void onebrain$handleAttack(ServerboundAttackPacket packet, CallbackInfo ci) {
		Rider rider = PacketHooks.friend(player);
		if (rider != null) {
			PacketHooks.attack(rider);
			player.resetLastActionTime();
			ci.cancel();
		}
	}

	@Inject(method = "handlePunch", at = @At(value = "INVOKE", target = READY, shift = At.Shift.AFTER), cancellable = true)
	private void onebrain$handlePunch(ServerboundPunchPacket packet, CallbackInfo ci) {
		Rider rider = PacketHooks.friend(player);
		if (rider != null) {
			PacketHooks.punch(rider);
			player.resetLastActionTime();
			ci.cancel();
		}
	}

	@Inject(method = "handlePlayerCommand", at = @At(value = "INVOKE", target = READY, shift = At.Shift.AFTER), cancellable = true)
	private void onebrain$handlePlayerCommand(ServerboundPlayerCommandPacket packet, CallbackInfo ci) {
		Rider rider = PacketHooks.friend(player);
		if (rider != null) {
			ci.cancel();
		}
	}

	@Inject(method = "handlePlayerAbilities", at = @At(value = "INVOKE", target = READY, shift = At.Shift.AFTER), cancellable = true)
	private void onebrain$handlePlayerAbilities(ServerboundPlayerAbilitiesPacket packet, CallbackInfo ci) {
		Rider rider = PacketHooks.friend(player);
		if (rider != null) {
			ci.cancel();
		}
	}

	@Inject(method = "handleContainerClick", at = @At(value = "INVOKE", target = READY, shift = At.Shift.AFTER), cancellable = true)
	private void onebrain$handleContainerClick(ServerboundContainerClickPacket packet, CallbackInfo ci) {
		if (PacketHooks.refuseMenu(player)) {
			ci.cancel();
		}
	}

	@Inject(method = "handlePlaceRecipe", at = @At(value = "INVOKE", target = READY, shift = At.Shift.AFTER), cancellable = true)
	private void onebrain$handlePlaceRecipe(ServerboundPlaceRecipePacket packet, CallbackInfo ci) {
		if (PacketHooks.refuseMenu(player)) {
			ci.cancel();
		}
	}

	@Inject(method = "handleSetCreativeModeSlot", at = @At(value = "INVOKE", target = READY, shift = At.Shift.AFTER), cancellable = true)
	private void onebrain$handleSetCreativeModeSlot(ServerboundSetCreativeModeSlotPacket packet, CallbackInfo ci) {
		if (PacketHooks.refuseMenu(player)) {
			ci.cancel();
		}
	}

	@Inject(method = "handleSetCarriedItem", at = @At(value = "INVOKE", target = READY, shift = At.Shift.AFTER), cancellable = true)
	private void onebrain$slot(ServerboundSetCarriedItemPacket packet, CallbackInfo ci) {
		if (PacketHooks.refuseSlot(player, packet.getSlot())) {
			ci.cancel();
		}
	}

	@Inject(method = "handleSetCarriedItem", at = @At("TAIL"))
	private void onebrain$slotDone(ServerboundSetCarriedItemPacket packet, CallbackInfo ci) {
		PacketHooks.slotMoved(player);
	}

	@Inject(method = "handlePickItemFromBlock", at = @At(value = "INVOKE", target = READY, shift = At.Shift.AFTER), cancellable = true)
	private void onebrain$pickBlock(ServerboundPickItemFromBlockPacket packet, CallbackInfo ci) {
		if (PacketHooks.refuseSlot(player, -1)) {
			ci.cancel();
		}
	}

	@Inject(method = "handlePickItemFromBlock", at = @At("TAIL"))
	private void onebrain$pickedBlock(ServerboundPickItemFromBlockPacket packet, CallbackInfo ci) {
		PacketHooks.slotMoved(player);
	}

	@Inject(method = "handlePickItemFromEntity", at = @At(value = "INVOKE", target = READY, shift = At.Shift.AFTER), cancellable = true)
	private void onebrain$pickEntity(ServerboundPickItemFromEntityPacket packet, CallbackInfo ci) {
		if (PacketHooks.refuseSlot(player, -1)) {
			ci.cancel();
		}
	}

	@Inject(method = "handlePickItemFromEntity", at = @At("TAIL"))
	private void onebrain$pickedEntity(ServerboundPickItemFromEntityPacket packet, CallbackInfo ci) {
		PacketHooks.slotMoved(player);
	}
}
