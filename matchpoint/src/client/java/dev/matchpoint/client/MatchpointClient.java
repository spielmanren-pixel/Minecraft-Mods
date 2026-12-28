package dev.matchpoint.client;

import dev.matchpoint.Net;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Menus;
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
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

public class MatchpointClient implements ClientModInitializer {
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("matchpoint.json");
	private static final Component OPTIONS = Component.translatable("menu.options");
	private static final Path OLD_FILE = FILE.resolveSibling("scramble.json");
	static final KeyMapping OPEN = new KeyMapping("key.matchpoint.open", InputConstants.KEY_K, KeyMapping.Category.MULTIPLAYER);
	private static Settings settings;
	static State state = new State();
	/** The key was pressed before the server said who's the owner. */
	private static boolean wantsPanel;
	/** What the server last heard of the settings, for the menu that friends use. */
	private static String synced;
	private static boolean sharing;
	private static int ticks;

	@Override
	public void onInitializeClient() {
		ClientPlayNetworking.registerGlobalReceiver(Net.StateMessage.TYPE, (message, context) -> receive(Settings.GSON.fromJson(message.json(), State.class)));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			state = new State();
			wantsPanel = false;
			synced = null;
			sharing = false;
		});
		KeyMappingHelper.registerKeyMapping(OPEN);
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (OPEN.consumeClick()) {
				if (client.gui.screen() != null) continue;
				// Friends get the same menu as friends without the mod. The server says so if the owner hasn't turned it on.
				// During a replay the key gives the owner its controls.
				if (state.allowed && state.replaying) send("replay", "");
				else if (state.allowed) client.gui.setScreen(new MatchpointScreen(null));
				else if (!ClientPlayNetworking.canSend(Net.Action.TYPE)) client.player.sendSystemMessage(Component.literal("Matchpoint isn't on this server, so there's no menu here.").withStyle(ChatFormatting.GRAY));
				else {
					// Right after joining the server may not have said yet that this is the owner. It answers either way.
					wantsPanel = true;
					send("panel", "");
				}
			}
			if (++ticks % 20 == 0) sync();
		});
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (screen instanceof PauseScreen pause && pause.showsPauseMenu() && (state.allowed || state.menu)) addButton(client, pause);
		});
	}

	private static void receive(State received) {
		state = received;
		if (wantsPanel) {
			wantsPanel = false;
			Minecraft client = Minecraft.getInstance();
			if (state.allowed && client.gui.screen() == null) client.gui.setScreen(new MatchpointScreen(null));
		}
		if (state.changes == null) return;
		// A friend changed something in their menu.
		use(Menus.merge(settings(), state.changes));
		saveSettings();
		if (Minecraft.getInstance().gui.screen() instanceof MatchpointScreen screen) screen.refreshSoon();
	}

	/** Everything the server needs to play with these settings. */
	static String complete(Settings settings) {
		Settings sent = settings.copy();
		sent.loadouts = Loadouts.GAME.all();
		return sent.toJson();
	}

	/** Friends use these settings too, so the server has to know them. Only while the menu for friends is on. */
	static void sync() {
		if (!state.allowed || !settings().friendsMenu && !sharing) return;
		String now = complete(settings());
		if (now.equals(synced)) return;
		send("sync", now);
		synced = now;
		sharing = settings().friendsMenu;
	}

	private static void addButton(Minecraft client, PauseScreen screen) {
		List<AbstractWidget> widgets = Screens.getWidgets(screen);
		AbstractWidget options = widgets.stream().filter(w -> w.getMessage().equals(OPTIONS)).findFirst().orElse(null);
		SpriteIconButton button = SpriteIconButton.builder(Component.literal("Matchpoint"), b -> {
			if (state.allowed && !state.replaying) {
				client.gui.setScreen(new MatchpointScreen(screen));
				return;
			}
			client.gui.setScreen(null);
			send(state.allowed && state.replaying ? "replay" : "menu", "");
		}, true)
			.width(20).sprite(Matchpoint.id("icon"), 16, 16).build();
		button.setTooltip(Tooltip.create(Component.literal(state.allowed ? state.replaying ? "Matchpoint: the replay controls" : "Matchpoint: set up a round" : "Matchpoint: the menu the owner shares with you")));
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
