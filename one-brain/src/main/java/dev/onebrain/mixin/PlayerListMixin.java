package dev.onebrain.mixin;

import dev.onebrain.BodyHooks;
import dev.onebrain.Game;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.world.level.storage.PlayerDataStorage;
import net.minecraft.world.entity.player.Player;

@Mixin(PlayerList.class)
public abstract class PlayerListMixin {
	/** The file already holds a friend's own things, from just before they joined the body. The shared things aren't theirs to save. */
	@Redirect(method = "save", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/storage/PlayerDataStorage;save(Lnet/minecraft/world/entity/player/Player;)V"))
	private void onebrain$keep(PlayerDataStorage storage, Player player) {
		if (!Game.isRider(player)) {
			storage.save(player);
		}
	}

	/** The body has to have everything back in its pockets before it's saved. */
	@Inject(method = "remove", at = @At("HEAD"))
	private void onebrain$bodyLeaves(ServerPlayer player, CallbackInfo ci) {
		if (Game.isBody(player)) {
			BodyHooks.leaving(player);
		}
	}

	/** They count as part of the body until the save above is done. */
	@Inject(method = "remove", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/players/PlayerList;save(Lnet/minecraft/server/level/ServerPlayer;)V", shift = At.Shift.AFTER))
	private void onebrain$leave(ServerPlayer player, CallbackInfo ci) {
		BodyHooks.leaving(player);
	}
}
