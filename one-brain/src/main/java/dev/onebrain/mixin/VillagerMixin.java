package dev.onebrain.mixin;

import dev.onebrain.Game;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Trades with whoever has the inventory. */
@Mixin(AbstractVillager.class)
public abstract class VillagerMixin {
	@ModifyVariable(method = "setTradingPlayer", at = @At("HEAD"), argsOnly = true)
	private Player onebrain$trader(Player player) {
		return player instanceof ServerPlayer p ? Game.menuOwner(p) : player;
	}
}
