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
		ClientPlayNetworking.registerGlobalReceiver(Net.ReplayMessage.TYPE, (message, context) -> Stage.safely(() -> receive(message.json())));
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("matchpoint", "replay"), g -> Stage.safely(() -> draw(g)));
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

	/** The line itself: how far it is, when the fight began and when someone went down. @param y its middle */
	static void line(GuiGraphicsExtractor g, float x, float y, float w, float h, double at, float knob) {
		int length = Math.max(1, info.length), tone = info.paused ? Look.GOLD : Look.accent();
		float to = (float) (w * at / length);
		Draw.round(g, x, y - h / 2, w, h, h / 2, 0x50FFFFFF);
		// What comes before the fight is quieter.
		float fight = info.fight > 0 ? w * info.fight / length : 0;
		if (to > 0.5f) Draw.round(g, x, y - h / 2, Math.max(h, to), h, h / 2, tone);
		if (fight > 2) Draw.rect(g, x + fight - 0.5f, y - h / 2 - 2, 1, h + 4, Look.GOLD);
		for (int mark : info.marks) Draw.circle(g, x + w * mark / length, y, h / 2 + 0.8f, Look.BAD);
		if (knob > 0) {
			Draw.circle(g, x + to, y, 3 + knob * 1.4f, 0xFFFFFFFF);
			Draw.circle(g, x + to, y, 1.6f + knob * 0.6f, tone);
		}
	}

	private static void draw(GuiGraphicsExtractor g) {
		if (info == null || Minecraft.getInstance().gui.screen() instanceof ReplayScreen) return;
		Overlay.scaled(g, (wide, high) -> {
			float w = Math.min(wide - 32, 460), x = (wide - w) / 2, y = high - 50;
			Overlay.glass(g, x, y, w, 36, 9);
			String title = info.rounds.isEmpty() ? "Replay" : info.rounds.get(Math.clamp(info.round, 0, info.rounds.size() - 1)), state = speed() + ", " + camera().toLowerCase(java.util.Locale.ROOT);
			Type.STRONG.left(g, title, x + 12, y + 11, w / 2 - 16, Look.TEXT);
			Type.BODY.right(g, state, x + w - 12, y + 11, w / 2 - 16, info.paused ? Look.GOLD : 0xFFCACDD0);
			double at = now();
			Type.STRONG.clock(g, clock(at), x + 12, y + 28.5f, Look.TEXT);
			Type.BODY.right(g, clock(info.length), x + w - 12, y + 25.5f, 40, 0xFFCACDD0);
			line(g, x + 44, y + 25.5f, w - 88, 4, at, 0.4f);
			String help = MatchpointClient.OPEN.getTranslatedKeyMessage().getString() + (info.controls ? ": controls     Arrows: time and speed     Enter: pause     C: camera" : ": cameras     C: next camera");
			Type.SMALL.mid(g, help, wide / 2f, y - 8, w, 0xB0FFFFFF);
		});
	}
}
