package dev.matchpoint.client.mixin;

import java.util.List;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The list of players behind the Tab key. */
@Mixin(PlayerTabOverlay.class)
public interface TabAccess {
	@Accessor("header")
	Component matchpoint$header();

	@Accessor("footer")
	Component matchpoint$footer();

	@Invoker("getPlayerInfos")
	List<PlayerInfo> matchpoint$players();
}
