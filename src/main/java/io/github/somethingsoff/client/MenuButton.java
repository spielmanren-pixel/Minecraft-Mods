package io.github.somethingsoff.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.somethingsoff.Panel;
import io.github.somethingsoff.Settings;
import io.github.somethingsoff.SomethingsOff;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Every way into the menu: a gold button when you press Escape, a key, a line in chat, and the menu opening by itself once
 * after each update. The title screen says which version is running, since an old copy left in the mods folder looks just
 * like a missing button.
 */
public class MenuButton implements ClientModInitializer {
	private static final int GAP = 24;
	private static KeyMapping key;
	private static int inWorld;
	/** The world writes it down a moment later, so this stops it opening twice if they close it at once. */
	private static boolean welcomed;

	static String keyName() {
		return key.getTranslatedKeyMessage().getString();
	}

	private static String label() {
		return Settings.get().disguised ? "More Options..." : "\u2605 Prank Menu \u2605";
	}

	@Override
	public void onInitializeClient() {
		Panel.open = () -> Minecraft.getInstance().execute(() -> open(null));
		key = KeyMappingHelper.registerKeyMapping(new KeyMapping("Prank Menu", InputConstants.KEY_J, KeyMapping.Category.MISC));
		ClientTickEvents.END_CLIENT_TICK.register(MenuButton::tick);
		ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
			if (screen instanceof PauseScreen pause && pause.showsPauseMenu()) {
				pause(mc, screen, height);
			} else if (screen instanceof TitleScreen && !Settings.get().disguised) {
				Screens.getWidgets(screen).add(Button.builder(Component.literal("Prank mod " + SomethingsOff.version() + " is on").withStyle(ChatFormatting.GOLD), b -> about(mc, screen))
						.bounds(4, 4, 130, 20).build());
			}
		});
	}

	private static void tick(Minecraft mc) {
		while (key.consumeClick()) {
			if (mc.gui.screen() == null && mc.player != null) {
				if (mc.hasSingleplayerServer()) {
					open(null);
				} else {
					mc.player.sendOverlayMessage(Component.literal("The prank menu only works in a world you're hosting"));
				}
			}
		}
		inWorld = mc.player == null || !mc.hasSingleplayerServer() ? 0 : inWorld + 1;
		if (inWorld == 60 && Settings.get().sayWhere) {
			mc.player.sendSystemMessage(Component.literal("\u2605 Prank mod " + SomethingsOff.version() + " is on. ").withStyle(ChatFormatting.GOLD)
					.append(Component.literal("Press " + keyName() + ", or press Escape and click " + label() + ". Only you can see this.").withStyle(ChatFormatting.GRAY)));
		}
		// Waits for whatever else is on the screen to be closed.
		if (inWorld >= 80 && !welcomed && mc.gui.screen() == null && !SomethingsOff.version().equals(Settings.get().shownIn)) {
			welcomed = true;
			open(null);
		}
	}

	/** From the title screen there's no world to prank yet, so this says what to do. */
	private static void about(Minecraft mc, Screen from) {
		mc.gui.setScreen(new AlertScreen(() -> mc.gui.setScreen(from), Component.literal("Prank mod " + SomethingsOff.version()),
				Component.literal("It's working. Open a world, then press " + keyName() + ", or press Escape and click " + label() + ".\n\nIt only works in worlds you host. Friends don't have this button."),
				CommonComponents.GUI_BACK, true));
	}

	private static void open(Screen from) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.hasSingleplayerServer() && mc.player != null) {
			mc.gui.setScreen(new PrankScreen(from));
		}
	}

	private static void pause(Minecraft mc, Screen screen, int height) {
		boolean hosting = mc.hasSingleplayerServer();
		if (!hosting && Settings.get().disguised) {
			return;
		}
		Button button = Button.builder(Settings.get().disguised ? Component.literal(label()) : Component.literal(label()).withStyle(ChatFormatting.GOLD), b -> open(screen)).size(204, 20).build();
		if (!hosting) {
			button.active = false;
			button.setTooltip(Tooltip.create(Component.literal("Only works in a world you're hosting")));
		}
		place(screen, button, height);
		// Another mod might rearrange this screen, or take buttons off it. If ours goes missing it comes back in the corner.
		ScreenEvents.afterTick(screen).register(s -> {
			List<AbstractWidget> widgets = Screens.getWidgets(s);
			boolean there = widgets.contains(button) && button.isVisible();
			boolean inside = button.getX() >= 0 && button.getY() >= 0 && button.getRight() <= s.width && button.getBottom() <= s.height;
			boolean covered = widgets.stream().anyMatch(w -> w != button && w.isVisible() && w.getX() < button.getRight() && w.getRight() > button.getX() && w.getY() < button.getBottom() && w.getBottom() > button.getY());
			if (!there || !inside || covered && button.getY() != 4) {
				button.setVisible(true);
				button.setRectangle(110, 20, 4, 4);
				if (!widgets.contains(button)) {
					widgets.add(button);
				}
			}
		});
	}

	/** Takes the place of the lowest wide button, "Save and Quit", and moves that down one. */
	private static void place(Screen screen, Button button, int height) {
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
		button.setRectangle(width, 20, x, y);
		widgets.add(button);
	}
}
