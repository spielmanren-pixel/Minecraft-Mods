package singularity.client.mixin;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import singularity.client.game.Game;

@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@Shadow
	@Final
	public Options options;
	@Shadow
	@Final
	public Gui gui;

	/** Inventory, hotbar, digging and building do not exist here. Chat and hiding the interface still do. */
	@Inject(method = "handleKeybinds", at = @At("HEAD"), cancellable = true)
	private void singularity$keys(CallbackInfo ci) {
		if (Game.get() == null) return;
		ci.cancel();
		gui.handleKeybinds();
		for (KeyMapping k : new KeyMapping[] {options.keyInventory, options.keyDrop, options.keySwapOffhand, options.keyAttack, options.keyUse, options.keyPickItem,
			options.keyTogglePerspective, options.keyQuickActions, options.keySpectatorHotbar}) {
			while (k.consumeClick()) {}
		}
	}
}
