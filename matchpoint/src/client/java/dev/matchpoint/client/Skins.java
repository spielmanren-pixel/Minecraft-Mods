package dev.matchpoint.client;

import dev.matchpoint.Bots;
import java.util.UUID;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

/** The bots have skins of their own, like everybody else. Without the mod they wear one of the game's. */
public final class Skins {
	private static final PlayerSkin[] ALL = new PlayerSkin[Bots.MOST];

	private Skins() {
	}

	/** What this bot wears, or null for anyone else. */
	public static PlayerSkin of(UUID id) {
		int which = Bots.which(id);
		if (which < 0) return null;
		if (ALL[which] == null) ALL[which] = new PlayerSkin(new ClientAsset.ResourceTexture(Identifier.fromNamespaceAndPath("matchpoint", "made/skin_" + which)), null, null, PlayerModelType.WIDE, true);
		return ALL[which];
	}
}
