package dev.matchpoint.client;

import dev.matchpoint.Net;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Settings;
import dev.matchpoint.State;
import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;

public class MatchpointClient implements ClientModInitializer {
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("matchpoint.json");
	private static final Component OPTIONS = Component.translatable("menu.options");
	private static final Path OLD_FILE = FILE.resolveSibling("scramble.json");
	private static final KeyMapping OPEN = new KeyMapping("key.matchpoint.open", InputConstants.KEY_K, KeyMapping.Category.MULTIPLAYER);
	private static Settings settings;
	static State state = new State();

	@Override
	public void onInitializeClient() {
		ClientPlayNetworking.registerGlobalReceiver(Net.StateMessage.TYPE, (message, context) -> state = Settings.GSON.fromJson(message.json(), State.class));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> state = new State());
		KeyMappingHelper.registerKeyMapping(OPEN);
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (OPEN.consumeClick()) {
				if (state.allowed && client.gui.screen() == null) client.gui.setScreen(new MatchpointScreen(null));
			}
		});
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (screen instanceof PauseScreen pause && pause.showsPauseMenu() && state.allowed) addButton(client, pause);
		});
	}

	private static void addButton(Minecraft client, PauseScreen screen) {
		List<AbstractWidget> widgets = Screens.getWidgets(screen);
		AbstractWidget options = widgets.stream().filter(w -> w.getMessage().equals(OPTIONS)).findFirst().orElse(null);
		SpriteIconButton button = SpriteIconButton.builder(Component.literal("Matchpoint"), b -> client.gui.setScreen(new MatchpointScreen(screen)), true)
			.width(20).sprite(Matchpoint.id("icon"), 16, 16).build();
		button.setTooltip(Tooltip.create(Component.literal("Matchpoint: set up a round")));
		if (options != null) button.setPosition(options.getX() - 24, options.getY());
		else button.setPosition(4, 4);
		widgets.add(button);
	}

	static void send(String action, String data) {
		if (data.length() > Net.MAX_TEXT) {
			Minecraft.getInstance().player.sendSystemMessage(Component.literal("Matchpoint: the loadouts are too big to send. Take out some full shulker boxes or books."));
			return;
		}
		if (ClientPlayNetworking.canSend(Net.Action.TYPE)) ClientPlayNetworking.send(new Net.Action(action, data));
	}

	static Settings settings() {
		if (settings == null) {
			try {
				Path file = Files.exists(FILE) ? FILE : OLD_FILE;
				settings = Files.exists(file) ? Settings.fromJson(Files.readString(file)) : new Settings();
			} catch (IOException e) {
				Matchpoint.LOGGER.warn("Could not read {}", FILE, e);
				settings = new Settings();
			}
		}
		return settings;
	}

	static void use(Settings replacement) {
		settings = replacement;
	}

	static void saveSettings() {
		try {
			Files.writeString(FILE, settings().toJson());
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Could not save {}", FILE, e);
		}
	}
}
