package io.github.somethingsoff.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.somethingsoff.Panel;
import io.github.somethingsoff.Settings;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Puts the way into the menu among the others you get by pressing Escape. Only in a world this computer is hosting. */
public class MenuButton implements ClientModInitializer {
	private static final int GAP = 24;
	private static KeyMapping key;
	private static int inWorld;

	static String keyName() {
		return key.getTranslatedKeyMessage().getString();
	}

	@Override
	public void onInitializeClient() {
		Panel.open = () -> Minecraft.getInstance().execute(() -> open(null));
		key = KeyMappingHelper.registerKeyMapping(new KeyMapping("Prank Menu", InputConstants.KEY_J, KeyMapping.Category.MISC));
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			while (key.consumeClick()) {
				if (mc.gui.screen() == null && mc.player != null) {
					if (mc.hasSingleplayerServer()) {
						open(null);
					} else {
						mc.player.sendOverlayMessage(Component.literal("The prank menu only works in a world you're hosting"));
					}
				}
			}
			// Until they've found it once, each world starts by saying where it is.
			inWorld = mc.player == null || !mc.hasSingleplayerServer() ? 0 : inWorld + 1;
			if (inWorld >= 100 && inWorld <= 300 && inWorld % 40 == 0 && !Settings.get().foundMenu) {
				mc.player.sendOverlayMessage(Component.literal("Prank mod is on. Press " + keyName() + ", or Escape then Prank Menu"));
			}
		});
		ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
			if (screen instanceof PauseScreen pause && pause.showsPauseMenu() && mc.hasSingleplayerServer()) {
				add(screen, height);
			}
		});
	}

	private static void open(Screen from) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.hasSingleplayerServer() && mc.player != null) {
			mc.gui.setScreen(new PrankScreen(from));
		}
	}

	/** Takes the place of the lowest wide button, "Save and Quit", and moves that down one. */
	private static void add(Screen screen, int height) {
		List<AbstractWidget> widgets = Screens.getWidgets(screen);
		AbstractWidget quit = null;
		for (AbstractWidget w : widgets) {
			if (w.getWidth() >= 200 && (quit == null || w.getY() > quit.getY())) {
				quit = w;
			}
		}
		int width = quit == null ? 204 : quit.getWidth();
		int x = quit == null ? screen.width / 2 - 102 : quit.getX();
		int y = quit == null ? height - GAP : quit.getY();
		if (quit != null) {
			int from = quit.getY();
			widgets.stream().filter(w -> w.getY() >= from && w.getX() < x + width && w.getRight() > x).forEach(w -> w.setY(w.getY() + GAP));
			int over = quit.getBottom() + 2 - height;
			if (over > 0) {
				// A very short window: everything shuffles up instead.
				widgets.forEach(w -> w.setY(w.getY() - over));
				y -= over;
			}
		}
		widgets.add(Button.builder(Component.literal(Settings.get().disguised ? "More Options..." : "Prank Menu"), b -> open(screen)).bounds(x, y, width, 20).build());
	}
}
