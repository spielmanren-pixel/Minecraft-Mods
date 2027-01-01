package dev.matchpoint.client;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** What the mod draws over the game itself, in the same letters and shapes as its screens. */
final class Overlay {
	interface Drawing {
		void draw(float wide, float high);
	}

	private Overlay() {
	}

	/** Draws at the size the mod's screens have, whatever the game's interface is set to. */
	static void scaled(GuiGraphicsExtractor g, Drawing drawing) {
		Window window = Minecraft.getInstance().getWindow();
		at(g, Stage.fitting(window.getWidth(), window.getHeight()), drawing);
	}

	/** A step smaller than that, where there's room for a step. */
	static void smaller(GuiGraphicsExtractor g, Drawing drawing) {
		Window window = Minecraft.getInstance().getWindow();
		int size = Stage.fitting(window.getWidth(), window.getHeight());
		at(g, size > 3 ? size - 1 : size, drawing);
	}

	/** Draws at the size of the game's own interface. The panel changes that size while it's open. */
	static void own(GuiGraphicsExtractor g, Drawing drawing) {
		Minecraft game = Minecraft.getInstance();
		at(g, Math.max(1, game.getWindow().calculateScale(game.options.guiScale().get(), game.options.forceUnicodeFont().get())), drawing);
	}

	private static void at(GuiGraphicsExtractor g, int size, Drawing drawing) {
		Window window = Minecraft.getInstance().getWindow();
		int own = window.getGuiScale(), before = Type.scale;
		Type.scale = size;
		g.pose().pushMatrix();
		g.pose().scale(size / (float) own, size / (float) own);
		drawing.draw(window.getWidth() / (float) size, window.getHeight() / (float) size);
		g.pose().popMatrix();
		Type.scale = before;
	}

	/** Dark glass: the game shines through a little. */
	static void glass(GuiGraphicsExtractor g, float x, float y, float w, float h, float r) {
		Draw.shadow(g, x, y + 2, w, h, 8, 0x60000000);
		Draw.round(g, x, y, w, h, r, 0xB80F1012);
		Draw.ring(g, x, y, w, h, r, 0x28FFFFFF);
	}
}
