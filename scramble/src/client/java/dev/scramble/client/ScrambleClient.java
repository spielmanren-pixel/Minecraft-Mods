package dev.scramble.client;

import dev.scramble.Net;
import dev.scramble.Scramble;
import dev.scramble.Settings;
import dev.scramble.State;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;

public class ScrambleClient implements ClientModInitializer {
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("scramble.json");
	private static final Component OPTIONS = Component.translatable("menu.options");
	private static Settings settings;
	static State state = new State();

	@Override
	public void onInitializeClient() {
		ClientPlayNetworking.registerGlobalReceiver(Net.StateMessage.TYPE, (message, context) -> state = Settings.GSON.fromJson(message.json(), State.class));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> state = new State());
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (screen instanceof PauseScreen pause && pause.showsPauseMenu() && state.allowed) addButton(client, pause);
		});
	}

	private static void addButton(Minecraft client, PauseScreen screen) {
		List<AbstractWidget> widgets = Screens.getWidgets(screen);
		AbstractWidget options = widgets.stream().filter(w -> w.getMessage().equals(OPTIONS)).findFirst().orElse(null);
		SpriteIconButton button = SpriteIconButton.builder(Component.literal("Scramble"), b -> client.gui.setScreen(new ScrambleScreen(screen)), true)
			.width(20).sprite(Scramble.id("icon"), 16, 16).build();
		button.setTooltip(Tooltip.create(Component.literal("Scramble: set up a round")));
		if (options != null) button.setPosition(options.getX() - 24, options.getY());
		else button.setPosition(4, 4);
		widgets.add(button);
	}

	static void send(String action, String data) {
		if (ClientPlayNetworking.canSend(Net.Action.TYPE)) ClientPlayNetworking.send(new Net.Action(action, data));
	}

	static Settings settings() {
		if (settings == null) {
			try {
				settings = Files.exists(FILE) ? Settings.fromJson(Files.readString(FILE)) : new Settings();
			} catch (IOException e) {
				Scramble.LOGGER.warn("Could not read {}", FILE, e);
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
			Scramble.LOGGER.warn("Could not save {}", FILE, e);
		}
	}
}
