package dev.gravity.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.gravity.GauntletItem;
import dev.gravity.client.GloveMotion;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Swaps the stock swing for the glove's own motion. */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class FirstPersonHandsMixin {
	@Inject(method = "applyItemSwingAnimation", at = @At("HEAD"), cancellable = true)
	private void gravitygauntlet$move(
		final InteractionHand hand, final float attack, final PoseStack poseStack, final LivingEntity.@Nullable SwingDescription currentSwing, final int invert, final HumanoidArm arm, final CallbackInfo info
	) {
		Minecraft client = Minecraft.getInstance();
		if (client.player != null && client.player.getItemInHand(hand).getItem() instanceof GauntletItem) {
			GloveMotion.apply(poseStack, invert, client.getDeltaTracker().getGameTimeDeltaPartialTick(false));
			info.cancel();
		}
	}
}
