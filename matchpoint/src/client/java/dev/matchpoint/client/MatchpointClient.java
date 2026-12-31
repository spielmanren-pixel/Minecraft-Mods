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
import net.minecraft.client.gui.components.AbstractButton;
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
	/** Once you're out: the next player to watch. */
	static final KeyMapping NEXT = new KeyMapping("key.matchpoint.next", InputConstants.UNKNOWN.getValue(), KeyMapping.Category.MULTIPLAYER);
	/** Done gathering, or ready for the next round. */
	static final KeyMapping READY = new KeyMapping("key.matchpoint.ready", InputConstants.UNKNOWN.getValue(), KeyMapping.Category.MULTIPLAYER);
	/** Marks what you look at for your team. */
	static final KeyMapping PING = new KeyMapping("key.matchpoint.ping", InputConstants.KEY_B, KeyMapping.Category.MULTIPLAYER);
	private static Settings settings;
	static State state = new State();
	/** The key was pressed before the server said who's the owner. */
	private static boolean wantsPanel;
	/** What the server last heard of the settings, for the menu that friends use. */
	private static String synced;
	private static int ticks;
	/** For a friend with the mod: the settings the owner lets them see and change, from the server. */
	/** The line on which key opens what shows once each time the game starts. */
	private static boolean toastShown;
	private static Settings friendView;
	/** What the server last had of them, so only real changes are sent. */
	private static String friendSent;

	@Override
	public void onInitializeClient() {
		Probe.start();
		ClientPlayNetworking.registerGlobalReceiver(Net.StateMessage.TYPE, (message, context) -> Stage.safely(() -> receive(Settings.GSON.fromJson(message.json(), State.class))));
		ClientPlayNetworking.registerGlobalReceiver(Net.StatsMessage.TYPE, (message, context) -> Stage.safely(() -> receiveStats(message.json())));
		ClientPlayNetworking.registerGlobalReceiver(Net.RecapMessage.TYPE, (message, context) -> Stage.safely(() -> {
			// Nothing on it means that the next round begins.
			if (message.json().isEmpty()) SummaryScreen.over();
			else SummaryScreen.show(Settings.GSON.fromJson(message.json(), dev.matchpoint.RecapInfo.class));
		}));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			StatsTab.forget();
			SummaryScreen.forget();
			state = new State();
			presets = List.of();
			brought = false;
			Tour.stop();
			wantsPanel = false;
			synced = null;
			friendView = null;
			friendSent = null;
			ReplayHud.info = null;
			Display.forget();
			pit = null;
			answered = false;
		});
		KeyMappingHelper.registerKeyMapping(OPEN);
		KeyMappingHelper.registerKeyMapping(NEXT);
		KeyMappingHelper.registerKeyMapping(READY);
		KeyMappingHelper.registerKeyMapping(PING);
		Display.register();
		Gallery.open();
		ReplayHud.register();
		ClientTickEvents.START_CLIENT_TICK.register(client -> Stage.safely(WatchBar::tick));
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			Stage.tidy(client);
			Stage.safely(() -> tick(client));
		});
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			Sure.forget();
			// Everyone on a Matchpoint server gets the button.
			if (screen instanceof PauseScreen pause && pause.showsPauseMenu() && (state.allowed || ClientPlayNetworking.canSend(Net.Action.TYPE))) Stage.safely(() -> addButton(client, pause));
		});
	}

	private static void tick(Minecraft client) {
		while (OPEN.consumeClick()) {
			if (client.gui.screen() != null) continue;
			// During a replay the key opens its controls, or for friends their own camera.
			if (ReplayHud.info != null) client.gui.setScreen(new ReplayScreen());
			else if (state.allowed && state.replaying) send("replay", "");
			else if (state.allowed || friendMode()) client.gui.setScreen(new MatchpointScreen(null));
			else if (!ClientPlayNetworking.canSend(Net.Action.TYPE) && ClientPlayNetworking.canSend(Net.OLD_ACTION)) client.player.sendSystemMessage(Component.literal("This server has an older Matchpoint. Type /mp to open its menu.").withStyle(ChatFormatting.GRAY));
			else if (!ClientPlayNetworking.canSend(Net.Action.TYPE)) client.player.sendSystemMessage(Component.literal("This server doesn't have Matchpoint.").withStyle(ChatFormatting.GRAY));
			else {
				// Right after joining the server may not have said yet that this is the owner. It answers either way.
				wantsPanel = true;
				send("panel", "");
			}
		}
		while (READY.consumeClick()) {
			if (client.gui.screen() == null && client.player != null) client.player.connection.sendCommand("ready");
		}
		while (PING.consumeClick()) {
			// Only while there's a round, so the key does nothing the rest of the time.
			if (client.gui.screen() == null && client.player != null && state.phase == dev.matchpoint.Phase.FIGHT) client.player.connection.sendCommand("ping");
		}
		while (NEXT.consumeClick()) {
			if (client.gui.screen() == null && client.player != null) client.player.connection.sendCommand("watch next");
		}
		ReplayHud.tick(client);
		tickPit(client);
		tickDrawn(client);
		calmHand(client);
		Sure.tick();
		SummaryScreen.tickWaiting();
		// What they choose is known right away, so the map can go up while they're still looking at the menu.
		if (++ticks % (client.gui.screen() == null ? 20 : 5) == 0) sync();
		if (ticks % 20 == 0) friendSync();
	}

	private static ChoiceScreen<Settings.BotSkill> pit;
	private static boolean answered;

	/** Alone in the pit: how good should the bot be? It asks once, and closes when nobody has to know any more. */
	private static void tickPit(Minecraft client) {
		if (state.pit == null) {
			answered = false;
			if (pit != null && client.gui.screen() == pit) client.gui.setScreen(null);
			pit = null;
		} else if (!answered && client.gui.screen() == null && client.player != null) {
			answered = true;
			pit = new ChoiceScreen<>(null, "Bot difficulty", java.util.Arrays.stream(Settings.BotSkill.values()).filter(s -> s != Settings.BotSkill.MIXED).toList(), Settings.BotSkill.valueOf(state.pit), s -> s.label, s -> s.help, s -> send("pit", s.name())).skipped(() -> send("pit", ""));
			client.gui.setScreen(pit);
		}
	}

	/**
	 * The hand follows the head a little late, and the game only looks after that while someone looks through their own
	 * eyes. Whoever looked through a camera had a hand that hung between two places and shook.
	 */
	private static void calmHand(Minecraft client) {
		if (client.player == null || client.getCameraEntity() == client.player) return;
		client.player.xBobO = client.player.xBob = client.player.getXRot();
		client.player.yBobO = client.player.yBob = client.player.getYRot();
	}

	private static int stillDrawn;

	/** Whether a game is on, or how one was. Then the mod looks after what's drawn. */
	static boolean on() {
		return state.phase != dev.matchpoint.Phase.IDLE || ReplayHud.info != null;
	}

	/** While a camera flies around the map, or before a replay begins, the server hears once everything in view is drawn, so nobody lands in nothing. */
	private static void tickDrawn(Minecraft client) {
		boolean flying = client.level != null && client.player != null && (state.phase == dev.matchpoint.Phase.COUNTDOWN && client.getCameraEntity() != client.player || ReplayHud.info != null && ReplayHud.info.waits);
		stillDrawn = flying && WorldDrawing.done(client) ? stillDrawn + 1 : 0;
		if (stillDrawn >= 4 && stillDrawn % 4 == 0 && ClientPlayNetworking.canSend(Net.Action.TYPE)) send("drawn", "");
	}

	private static void receiveStats(String json) {
		boolean fresh = StatsTab.receive(json);
		String open = StatsTab.info.open;
		Minecraft client = Minecraft.getInstance();
		if (open != null) {
			// Kept as one of the others from here on, or the next answer would look different from this one.
			StatsTab.info.open = null;
			StatsTab.tab = open.isEmpty() || open.equals(StatsTab.WORLD) ? open : StatsTab.YOU;
			StatsTab.who = open.equals(StatsTab.WORLD) ? "" : open;
			if (state.allowed || friendMode()) client.gui.setScreen(MatchpointScreen.onStats(null));
		} else if (fresh) MatchpointScreen.statsCame();
	}

	/** Everyone's own presets, as the server last told them. */
	static List<dev.matchpoint.Presets.Shown> presets = List.of();
	private static boolean brought;

	/** Does something with a preset. The server knows what's chosen now before it hears this. */
	static void preset(String what, String id, String name, String icon, String settings) {
		saveSettings();
		sync();
		com.google.gson.JsonObject json = new com.google.gson.JsonObject();
		json.addProperty("do", what);
		json.addProperty("id", id);
		json.addProperty("name", name);
		json.addProperty("icon", icon);
		json.addProperty("settings", settings);
		send("preset", json.toString());
	}

	/** The maps people built themselves, as the server last told them. */
	static List<dev.matchpoint.OwnMaps.Shown> maps = List.of();

	/** Does something with one of those. The server knows what's chosen now before it hears this. */
	static void map(String what, String name, String to, int size) {
		if (!what.equals("edge") && !what.equals("picture")) {
			saveSettings();
			sync();
		}
		com.google.gson.JsonObject json = new com.google.gson.JsonObject();
		json.addProperty("do", what);
		json.addProperty("name", name);
		json.addProperty("to", to);
		json.addProperty("size", "" + size);
		send("map", json.toString());
	}

	/** The one these settings came from, or null. */
	static dev.matchpoint.Presets.Shown presetNow() {
		String id = settings().preset;
		return id.isEmpty() ? null : presets.stream().filter(p -> p.id.equals(id)).findFirst().orElse(null);
	}

	private static void receive(State received) {
		State before = state;
		state = received;
		// What someone may do can change while they have it open.
		if ((before.presetChanged != state.presetChanged || before.menu != state.menu || before.mayChange != state.mayChange || before.mayStart != state.mayStart) && Minecraft.getInstance().gui.screen() instanceof MatchpointScreen screen) screen.refreshSoon();
		if (state.presets != null) {
			boolean same = Settings.GSON.toJson(presets).equals(Settings.GSON.toJson(state.presets));
			presets = state.presets;
			// The owner's own ones come along to a server somewhere else that has none.
			if (state.allowed && presets.isEmpty() && !brought && !Minecraft.getInstance().hasSingleplayerServer()) {
				brought = true;
				String mine = Setups.mine();
				if (mine != null) preset("bring", "", "", "", mine);
			}
			if (!same && Minecraft.getInstance().gui.screen() instanceof MatchpointScreen screen) screen.refreshSoon();
		}
		if (state.maps != null) {
			maps = state.maps;
			if (Minecraft.getInstance().gui.screen() instanceof MapScreen screen) screen.came();
			else if (Minecraft.getInstance().gui.screen() instanceof MatchpointScreen screen) screen.refreshSoon();
		}
		if (state.picture != null && !state.picture.isEmpty()) Made.came(state.pictureOf, state.picture);
		if (state.tour && state.mayTour()) Minecraft.getInstance().gui.setScreen(MatchpointScreen.around());
		// Someone else's world has a worldwide leaderboard: from now on the rounds hosted here count on it as well.
		if (!state.allowed && state.leaderboard != null && !state.leaderboard.isEmpty() && !state.leaderboard.equals(learned)) {
			learned = state.leaderboard;
			dev.matchpoint.Online.learn(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir(), learned);
		}
		// Once per game, a small note in the corner says which key opens what, so nobody has to look it up.
		Minecraft mc = Minecraft.getInstance();
		if (!toastShown && mc.player != null) {
			toastShown = true;
			mc.player.sendSystemMessage(Component.literal("Press ").withStyle(ChatFormatting.GRAY).append(OPEN.getTranslatedKeyMessage().copy().withStyle(ChatFormatting.YELLOW)).append(Component.literal(" for Matchpoint").withStyle(ChatFormatting.GRAY)));
		}
		if (state.allowed) friendView = null;
		MapScreen.voting(state.vote);
		if (state.settings != null) {
			boolean changed = !state.settings.equals(friendSent);
			friendView = Settings.fromJson(state.settings);
			friendSent = state.settings;
			if (changed && Minecraft.getInstance().gui.screen() instanceof MatchpointScreen screen) screen.refreshSoon();
		}
		if (state.open != null && (state.allowed || friendMode())) {
			if (ReplayHud.info != null) mc.gui.setScreen(new ReplayScreen());
			else {
				MatchpointScreen.go(state.open.equals("game") ? MatchpointScreen.GAME : MatchpointScreen.HOME);
				mc.gui.setScreen(new MatchpointScreen(null));
			}
		}
		if (wantsPanel) {
			Minecraft client = Minecraft.getInstance();
			if ((state.allowed || friendMode()) && client.gui.screen() == null) {
				wantsPanel = false;
				client.gui.setScreen(new MatchpointScreen(null));
			} else if (!state.allowed && !state.menu) {
				wantsPanel = false;
			}
		}
		if (state.changes == null && state.loadouts == null) return;
		// A friend changed something in their menu, or someone made a loadout without the panel.
		Settings next = state.changes == null ? settings().copy() : Menus.merge(settings(), state.changes);
		if (state.loadouts != null) {
			next.loadouts = new java.util.ArrayList<>(List.of(Settings.GSON.fromJson(state.loadouts, dev.matchpoint.Loadout[].class)));
			next = Setups.use(next);
		}
		use(next);
		saveSettings();
		if (Minecraft.getInstance().gui.screen() instanceof MatchpointScreen screen) screen.refreshSoon();
	}

	/** The worldwide leaderboard this heard about already. */
	private static String learned = "";

	/** A friend with the mod. Their panel is the owner's, without the Owner tab, and with only their own things in it when the owner doesn't let them use the menu. */
	static boolean friendMode() {
		return !state.allowed && friendView != null;
	}

	/** A friend's changes go to the server, which keeps only what they may change. */
	static void friendSync() {
		if (!friendMode() || !state.mayChange) return;
		String now = friendView.toJson();
		if (now.equals(friendSent)) return;
		send("friendsync", now);
		friendSent = now;
	}

	/** Everything the server needs to play with these settings. */
	static String complete(Settings settings) {
		Settings sent = settings.copy();
		sent.loadouts = Loadouts.GAME.all();
		return sent.toJson();
	}

	/** The menu for friends, and /mp go, use these settings too, so the server always knows them. */
	static void sync() {
		if (!state.allowed) return;
		String now = complete(settings());
		if (now.equals(synced)) return;
		send("sync", now);
		synced = now;
	}

	private static void addButton(Minecraft client, PauseScreen screen) {
		List<AbstractWidget> widgets = Screens.getWidgets(screen);
		AbstractWidget options = widgets.stream().filter(w -> w.getMessage().equals(OPTIONS)).findFirst().orElse(null);
		Runnable opens = () -> {
			if (state.allowed && !state.replaying || friendMode()) {
				client.gui.setScreen(new MatchpointScreen(screen));
				return;
			}
			client.gui.setScreen(null);
			send(state.allowed && state.replaying ? "replay" : state.allowed || state.menu ? "menu" : "me", "");
		};
		// Next to the game's own buttons, at the top of them, when there's room for a real one.
		int left = widgets.stream().filter(w -> w instanceof AbstractButton).mapToInt(AbstractWidget::getX).min().orElse(0), top = widgets.stream().filter(w -> w instanceof AbstractButton).mapToInt(AbstractWidget::getY).min().orElse(0), room = left - 16;
		if (room >= PauseCard.LEAST) {
			PauseCard card = new PauseCard(Math.min(room, PauseCard.MOST), opens);
			card.setPosition(left - 8 - card.getWidth(), top);
			widgets.add(card);
			return;
		}
		SpriteIconButton button = SpriteIconButton.builder(Component.literal("Matchpoint"), b -> opens.run(), true)
			.width(20).sprite(Matchpoint.id("icon"), 16, 16).build();
		button.setTooltip(Tooltip.create(Component.literal("Matchpoint")));
		if (options != null) button.setPosition(options.getX() - 24, options.getY());
		else button.setPosition(4, 4);
		widgets.add(button);
	}

	static void send(String action, String data) {
		if (data.length() > Net.MAX_TEXT) {
			Minecraft.getInstance().player.sendSystemMessage(Component.literal("Matchpoint: your loadouts are too big. Take out some full shulker boxes or books."));
			return;
		}
		if (ClientPlayNetworking.canSend(Net.Action.TYPE)) ClientPlayNetworking.send(new Net.Action(action, data));
	}

	static Settings settings() {
		if (friendMode()) return friendView;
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
		if (friendMode()) {
			friendView = replacement;
			return;
		}
		settings = replacement;
	}

	static void saveSettings() {
		// A friend's settings live on the server, not on their computer.
		if (friendMode()) {
			friendSync();
			return;
		}
		try {
			Files.writeString(FILE, settings().toJson());
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Could not save {}", FILE, e);
		}
	}
}
