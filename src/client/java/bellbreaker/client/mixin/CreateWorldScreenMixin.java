package bellbreaker.client.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import java.util.Optional;
import java.util.OptionalLong;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import bellbreaker.Bellbreaker;
import bellbreaker.client.BellbreakerClient;

/** New worlds are Bellbreaker worlds unless another type is picked. */
@Mixin(CreateWorldScreen.class)
abstract class CreateWorldScreenMixin {
	@Shadow
	@Final
	private WorldCreationUiState uiState;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void bellbreaker$default(CallbackInfo ci, @Local(argsOnly = true) Optional<ResourceKey<WorldPreset>> preset, @Local(argsOnly = true) OptionalLong seed) {
		BellbreakerClient.warmUp();
		// A seed means an existing world is being copied: leave its type alone.
		if (seed.isPresent() || !preset.equals(Optional.of(WorldPresets.NORMAL))) return;
		for (WorldCreationUiState.WorldTypeEntry entry : uiState.getNormalPresetList()) {
			if (entry.preset() != null && entry.preset().is(Bellbreaker.PRESET)) {
				uiState.setWorldType(entry);
				return;
			}
		}
	}
}
