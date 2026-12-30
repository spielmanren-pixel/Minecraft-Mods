package dev.matchpoint.mixin;

import com.mojang.authlib.GameProfile;
import dev.matchpoint.Bot;
import dev.matchpoint.Bots;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Players the computer plays come back as one, leave no files behind, and come and go without a word. */
@Mixin(PlayerList.class)
abstract class BotMixin {
	@Redirect(method = "respawn", at = @At(value = "NEW", target = "(Lnet/minecraft/server/MinecraftServer;Lnet/minecraft/server/level/ServerLevel;Lcom/mojang/authlib/GameProfile;Lnet/minecraft/server/level/ClientInformation;)Lnet/minecraft/server/level/ServerPlayer;"))
	private ServerPlayer matchpoint$again(MinecraftServer server, ServerLevel level, GameProfile profile, ClientInformation info, ServerPlayer old, boolean alive, Entity.RemovalReason why) {
		return old instanceof Bot bot ? bot.again(level) : new ServerPlayer(server, level, profile, info);
	}

	@Inject(method = "save", at = @At("HEAD"), cancellable = true)
	private void matchpoint$save(ServerPlayer player, CallbackInfo info) {
		if (player instanceof Bot) info.cancel();
	}

	@Inject(method = "broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V", at = @At("HEAD"), cancellable = true)
	private void matchpoint$quietly(Component text, boolean overlay, CallbackInfo info) {
		if (Bots.quiet()) info.cancel();
	}
}
