package io.github.somethingsoff.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;

import java.util.UUID;

final class Faces {
	private Faces() {
	}

	static void draw(GuiGraphicsExtractor g, UUID who, int x, int y, int size) {
		var connection = Minecraft.getInstance().getConnection();
		var info = connection == null ? null : connection.getPlayerInfo(who);
		if (info != null) {
			PlayerFaceExtractor.extractRenderState(g, info.getSkin(), x, y, size);
		}
	}
}
