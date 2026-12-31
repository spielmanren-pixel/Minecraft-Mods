package dev.matchpoint.client;

import dev.matchpoint.Phase;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

/**
 * Where the hotbar was, for whoever is out: everyone who's still in, how fast they fly, and the menu. Each has a number
 * key. The one they're looking through is lit up, and its key again lets go of them.
 */
final class WatchBar {
	private static final int CELL = 22, FACES = 7;
	private static final float[] SPEEDS = {0.05f, 0.1f, 0.2f};
	private static final Motion.Glide HERE = new Motion.Glide(0.16, 0);
	private static ItemStack fast, menu, next;
	private static List<PlayerInfo> all = List.of();
	/** More of them than there are keys come in pages. */
	private static int page;

	private WatchBar() {
	}

	private static Minecraft client() {
		return Minecraft.getInstance();
	}

	static boolean on() {
		Player me = client().player;
		return me != null && me.isSpectator() && (MatchpointClient.state.phase == Phase.FIGHT || tests() && MatchpointClient.state.phase == Phase.ENDED) && ReplayHud.info == null && client().getCameraEntity() instanceof Player && client().getConnection() != null;
	}

	/** The owner goes through every test, so there's a key that leads on where the last face would be. */
	private static boolean tests() {
		return MatchpointClient.state.walk != null;
	}

	private static int faces() {
		return tests() ? FACES - 1 : FACES;
	}

	/** Everyone who can be watched, one team after the other. */
	private static List<PlayerInfo> players() {
		return client().getConnection().getListedOnlinePlayers().stream().filter(p -> p.getGameMode() != GameType.SPECTATOR && !p.getProfile().id().equals(client().player.getUUID()))
			.sorted(Comparator.comparing((PlayerInfo p) -> p.getTeam() == null ? "" : p.getTeam().getName()).thenComparing(p -> p.getProfile().name(), String.CASE_INSENSITIVE_ORDER)).toList();
	}

	private static boolean pages() {
		return all.size() > faces();
	}

	private static int each() {
		return pages() ? faces() - 1 : faces();
	}

	/** Whose picture is in a place of the bar, or null. */
	private static PlayerInfo at(int slot) {
		int i = page * each() + slot;
		return slot < each() && i < all.size() ? all.get(i) : null;
	}

	/** Before the game itself looks at the number keys, which would open its own menu for spectators. */
	static void tick() {
		if (!on()) {
			page = 0;
			return;
		}
		all = players();
		if (page * each() >= all.size()) page = 0;
		for (int i = 0; i < 9; i++) while (client().options.keyHotbarSlots[i].consumeClick()) if (client().gui.screen() == null) press(i);
	}

	static void press(int slot) {
		if (slot == 8) {
			if (MatchpointClient.state.allowed || MatchpointClient.friendMode()) client().gui.setScreen(new MatchpointScreen(null));
		} else if (slot == 7) {
			var can = client().player.getAbilities();
			int now = 0;
			while (now < SPEEDS.length - 1 && can.getFlyingSpeed() > SPEEDS[now] + 0.001f) now++;
			can.setFlyingSpeed(SPEEDS[(now + 1) % SPEEDS.length]);
		} else if (tests() && slot == FACES - 1) client().player.connection.sendCommand("mp next");
		else if (pages() && slot == faces() - 1) page = (page + 1) * each() >= all.size() ? 0 : page + 1;
		else if (at(slot) != null) client().player.connection.sendCommand("watch " + (seen(at(slot)) ? "free" : at(slot).getProfile().name()));
	}

	private static boolean seen(PlayerInfo p) {
		return client().getCameraEntity() != client().player && client().getCameraEntity() != null && client().getCameraEntity().getUUID().equals(p.getProfile().id());
	}

	/** The color of their name, which is the color of their team. */
	private static int color(PlayerInfo p) {
		return new Words(client().gui.hud.getTabList().getNameForDisplay(p)).color(0xFFFFFFFF);
	}

	static boolean draw(GuiGraphicsExtractor g) {
		boolean on = on();
		float in = HERE.to(on ? 1 : 0);
		if (in < 0.01f || client().player == null) return true;
		if (on && all.isEmpty()) all = players();
		Overlay.scaled(g, (wide, high) -> bar(g, wide, high, in));
		return true;
	}

	private static void bar(GuiGraphicsExtractor g, float wide, float high, float in) {
		if (fast == null) {
			fast = new ItemStack(Items.FEATHER);
			menu = new ItemStack(Items.NETHER_STAR);
			next = new ItemStack(Items.LIME_DYE);
		}
		int faces = Math.min(faces(), all.size()), more = tests() ? 3 : 2;
		float w = (faces + more) * CELL + 14, x = (wide - w) / 2, y = high - CELL - 8 + (1 - Motion.out(in)) * 14, before = Draw.alpha;
		Draw.alpha = before * in;
		Overlay.glass(g, x, y, w, CELL + 4, Look.ROUND);
		for (int i = 0; i < faces; i++) {
			PlayerInfo p = at(i);
			float cx = x + 3 + i * CELL, cy = y + 2;
			if (pages() && i == faces() - 1) {
				Type.icon(g, Glyph.CHEVRON_RIGHT, cx + CELL / 2f, cy + CELL / 2f, Look.TEXT);
				key(g, i, cx, cy);
			} else if (p != null) {
				int color = color(p);
				boolean seen = seen(p);
				if (seen) Draw.round(g, cx + 1, cy + 1, CELL - 2, CELL - 2, Look.ROUND, Look.fade(Look.accent(), 0.35f));
				Look.face(g, p.getProfile().id().toString(), cx + 4, cy + 3, 14);
				Draw.rect(g, cx + 4, cy + CELL - 4, 14, 1.5f, color);
				if (seen) Draw.ring(g, cx + 1, cy + 1, CELL - 2, CELL - 2, Look.ROUND, Look.accent());
				key(g, i, cx, cy);
			}
		}
		float right = x + 11 + faces * CELL;
		Draw.rect(g, right - 4.5f, y + 6, 1, CELL - 8, 0x30FFFFFF);
		if (tests()) {
			Look.item(g, next, right + 3, y + 5, 1);
			key(g, FACES - 1, right, y + 2);
			right += CELL;
		}
		int speed = Math.round(client().player.getAbilities().getFlyingSpeed() / SPEEDS[0]);
		Look.item(g, fast, right + 3, y + 5, 1);
		Type.STRONG.right(g, Math.max(1, speed) + "x", right + CELL - 1, y + CELL - 1, CELL, Look.TEXT);
		key(g, 7, right, y + 2);
		Look.item(g, menu, right + CELL + 3, y + 5, 1);
		key(g, 8, right + CELL, y + 2);
		Draw.alpha = before;
	}

	private static void key(GuiGraphicsExtractor g, int slot, float x, float y) {
		Type.SMALL.at(g, String.valueOf(slot + 1), x + 1, y + 6, 0xFFBCBEC2);
	}

	/** What stands on it, for the tests. */
	static List<String> names() {
		return on() ? java.util.stream.IntStream.range(0, FACES).mapToObj(WatchBar::at).filter(p -> p != null).map(p -> p.getProfile().name()).toList() : List.of();
	}
}
