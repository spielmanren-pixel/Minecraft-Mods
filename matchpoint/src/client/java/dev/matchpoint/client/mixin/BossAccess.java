package dev.matchpoint.client.mixin;

import java.util.Map;
import java.util.UUID;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.components.LerpingBossEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The bars at the top of the screen. */
@Mixin(BossHealthOverlay.class)
public interface BossAccess {
	@Accessor("events")
	Map<UUID, LerpingBossEvent> matchpoint$bars();
}
