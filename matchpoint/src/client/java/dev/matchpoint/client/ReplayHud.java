package dev.matchpoint.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.matchpoint.Net;
import dev.matchpoint.ReplayInfo;
import dev.matchpoint.Settings;
import java.util.List;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/** The time line of a replay at the bottom of the screen, and the keys that move it. */
final class ReplayHud {
	/** The replay that plays now, or null. */
	static ReplayInfo info;
	/** When it was last heard of, to keep the line moving in between. */
	private static long heard;

	private static final KeyMapping PAUSE = key("pause", InputConstants.KEY_RETURN), BACK = key("back", InputConstants.KEY_LEFT), FORWARD = key("forward", InputConstants.KEY_RIGHT),
		SLOWER = key("slower", InputConstants.KEY_DOWN), FASTER = key("faster", InputConstants.KEY_UP), CAMERA = key("camera", InputConstants.KEY_C);

	private ReplayHud() {
	}

	private static KeyMapping key(String name, int code) {
		return new KeyMapping("key.matchpoint.replay_" + name, code, KeyMapping.Category.SPECTATOR);
	}

	static void register() {
		for (KeyMapping key : List.of(PAUSE, BACK, FORWARD, SLOWER, FASTER, CAMERA)) KeyMappingHelper.registerKeyMapping(key);
		ClientPlayNetworking.registerGlobalReceiver(Net.ReplayMessage.TYPE, (message, context) -> receive(message.json()));
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("matchpoint", "replay"), g -> draw(g));
	}

	private static void receive(String json) {
		info = json.isEmpty() ? null : Settings.GSON.fromJson(json, ReplayInfo.class);
		heard = System.currentTimeMillis();
		if (Minecraft.getInstance().gui.screen() instanceof ReplayScreen screen) screen.update();
	}

	static void tick(Minecraft client) {
		boolean may = info != null && client.gui.screen() == null;
		press(PAUSE, may, "pause");
		press(BACK, may, "back5");
		press(FORWARD, may, "forward5");
		press(SLOWER, may, "slower");
		press(FASTER, may, "faster");
		while (CAMERA.consumeClick()) if (may) MatchpointClient.send("look", switch (info.camera) {
			case "FREE" -> "director";
			case "DIRECTOR" -> "follow:" + whoever();
			case "FOLLOW" -> "eyes:" + info.whom;
			default -> "free";
		});
	}

	private static String whoever() {
		return info.players.stream().filter(p -> p.here).map(p -> p.id).findFirst().orElse("");
	}

	private static void press(KeyMapping key, boolean may, String what) {
		while (key.consumeClick()) if (may && info.controls) MatchpointClient.send("replay", what);
	}

	/** Where it is by now, in ticks. */
	static double now() {
		if (info == null) return 0;
		double at = info.at;
		if (!info.paused) at += Math.min(1000, System.currentTimeMillis() - heard) / 50.0 * info.speed;
		return Math.clamp(at, 0, Math.max(1, info.length));
	}

	static String clock(double ticks) {
		int s = (int) (ticks / 20);
		return s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60;
	}

	static String speed() {
		double s = info.speed;
		return info.paused ? "Paused" : s == 1 ? "Normal speed" : (s == (int) s ? String.valueOf((int) s) : String.valueOf(s)) + "x speed";
	}

	static String camera() {
		String who = info.players.stream().filter(p -> p.id.equals(info.whom)).map(p -> p.name).findFirst().orElse("?");
		return switch (info.camera) {
			case "DIRECTOR" -> "Auto camera";
			case "FOLLOW" -> "Following " + who;
			case "EYES" -> "Through the eyes of " + who;
			default -> "Flying around";
		};
	}

	/** The line itself: how far it is, when the fight began and when someone went down. */
	static void line(GuiGraphicsExtractor g, int x, int y, int w, int h, double at) {
		int length = Math.max(1, info.length);
		Look.box(g, x, y, w, h, Look.CARD, Look.EDGE);
		int to = (int) Math.round((w - 2) * at / length);
		g.fill(x + 1, y + 1, x + 1 + to, y + h - 1, info.paused ? Look.GOLD : Look.ACCENT);
		int fight = x + 1 + (int) ((w - 3) * (double) info.fight / length);
		if (info.fight > 0) g.fill(fight, y - 2, fight + 1, y + h + 2, Look.GOLD);
		for (int mark : info.marks) {
			int mx = x + 1 + (int) ((w - 3) * (double) mark / length);
			g.fill(mx, y - 1, mx + 1, y + h + 1, Look.BAD);
		}
		g.fill(x + to, y - 2, x + to + 2, y + h + 2, Look.TEXT);
	}

	private static void draw(GuiGraphicsExtractor g) {
		Minecraft client = Minecraft.getInstance();
		if (info == null || client.gui.screen() instanceof ReplayScreen) return;
		int wide = client.getWindow().getGuiScaledWidth(), high = client.getWindow().getGuiScaledHeight();
		int w = Math.min(wide - 24, 380), x = (wide - w) / 2, y = high - 38;
		Look.box(g, x, y, w, 32, Look.fade(Look.WINDOW, 0xC0), Look.fade(Look.EDGE, 0xC0));
		String title = info.rounds.isEmpty() ? "Replay" : info.rounds.get(Math.clamp(info.round, 0, info.rounds.size() - 1));
		Look.text(g, title, x + 8, y + 5, w / 2 - 12, Look.TEXT);
		String right = speed() + ", " + camera().toLowerCase(java.util.Locale.ROOT);
		int rw = Math.min(w / 2, Look.font().width(right));
		Look.text(g, right, x + w - 8 - rw, y + 5, w / 2, info.paused ? Look.GOLD : Look.QUIET);
		double at = now();
		String left = clock(at), end = clock(info.length);
		Look.text(g, left, x + 8, y + 19, 40, Look.TEXT);
		Look.text(g, end, x + w - 8 - Look.font().width(end), y + 19, 40, Look.QUIET);
		line(g, x + 40, y + 20, w - 80, 6, at);
		String help = MatchpointClient.OPEN.getTranslatedKeyMessage().getString() + (info.controls ? ": controls   Arrows: time and speed   Enter: pause   C: camera" : ": cameras   C: next camera");
		Look.centered(g, net.minecraft.network.chat.Component.literal(help), wide / 2, y - 11, w, Look.fade(Look.QUIET, 0xB0));
	}
}
