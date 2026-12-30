package dev.matchpoint.client.mixin;

import net.minecraft.client.gui.Font;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Where the game's own letters come from, so the mod's can fall back on them. */
@Mixin(Font.class)
public interface FontAccess {
	@Accessor("provider")
	Font.Provider matchpoint$provider();
}
