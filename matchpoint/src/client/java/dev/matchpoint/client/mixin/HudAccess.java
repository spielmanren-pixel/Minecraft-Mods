package dev.matchpoint.client.mixin;

import net.minecraft.client.gui.Hud;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What the game would write over the world right now, and for how much longer. */
@Mixin(Hud.class)
public interface HudAccess {
	@Accessor("title")
	Component matchpoint$title();

	@Accessor("subtitle")
	Component matchpoint$subtitle();

	@Accessor("titleTime")
	int matchpoint$titleTime();

	@Accessor("titleFadeInTime")
	int matchpoint$titleIn();

	@Accessor("titleStayTime")
	int matchpoint$titleStay();

	@Accessor("titleFadeOutTime")
	int matchpoint$titleOut();

	@Accessor("overlayMessageString")
	Component matchpoint$line();

	@Accessor("overlayMessageTime")
	int matchpoint$lineTime();
}
