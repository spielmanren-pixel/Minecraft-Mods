package dev.onebrain.mixin;

import dev.onebrain.BodyHooks;
import dev.onebrain.Game;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.item.trading.MerchantOffers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.OptionalInt;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {
	/** Friends in the body can't be seen by anyone, and they don't see the inside of the body's head. */
	@Inject(method = "broadcastToPlayer", at = @At("HEAD"), cancellable = true)
	private void onebrain$hide(ServerPlayer viewer, CallbackInfoReturnable<Boolean> cir) {
		ServerPlayer self = (ServerPlayer) (Object) this;
		if (Game.isRider(self) || Game.isBody(self) && Game.isRider(viewer)) {
			cir.setReturnValue(false);
		}
	}

	/** Anything on a friend's cursor drops with the rest. */
	@Inject(method = "die", at = @At("HEAD"))
	private void onebrain$die(DamageSource source, CallbackInfo ci) {
		BodyHooks.dying((ServerPlayer) (Object) this);
	}

	/** Friends' own statistics stay as they were. */
	@Inject(method = "awardStat", at = @At("HEAD"), cancellable = true)
	private void onebrain$stat(Stat<?> stat, int count, CallbackInfo ci) {
		if (Game.isRider(this)) {
			ci.cancel();
		}
	}

	@Inject(method = "openMenu", at = @At("HEAD"), cancellable = true)
	private void onebrain$menu(MenuProvider provider, CallbackInfoReturnable<OptionalInt> cir) {
		ServerPlayer self = (ServerPlayer) (Object) this;
		ServerPlayer owner = Game.menuOwner(self);
		if (owner != self) {
			cir.setReturnValue(owner.openMenu(provider));
		}
	}

	@Inject(method = "openHorseInventory", at = @At("HEAD"), cancellable = true)
	private void onebrain$horse(AbstractHorse horse, Container container, CallbackInfo ci) {
		ServerPlayer self = (ServerPlayer) (Object) this;
		ServerPlayer owner = Game.menuOwner(self);
		if (owner != self) {
			owner.openHorseInventory(horse, container);
			ci.cancel();
		}
	}

	@Inject(method = "sendMerchantOffers", at = @At("HEAD"), cancellable = true)
	private void onebrain$offers(int id, MerchantOffers offers, int level, int xp, boolean bar, boolean restock, CallbackInfo ci) {
		ServerPlayer self = (ServerPlayer) (Object) this;
		ServerPlayer owner = Game.menuOwner(self);
		if (owner != self) {
			owner.sendMerchantOffers(id, offers, level, xp, bar, restock);
			ci.cancel();
		}
	}
}
