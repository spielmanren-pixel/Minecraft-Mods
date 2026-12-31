package dev.matchpoint.client;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;

/** Lets the tests look at what the display over the game shows. */
public final class Seen {
	private static final List<String> CHAT = new CopyOnWriteArrayList<>();
	private static boolean listens;

	private Seen() {
	}

	/** Keeps what comes into chat from now on. */
	public static void listen() {
		CHAT.clear();
		if (listens) return;
		listens = true;
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			if (!overlay) CHAT.add(message.getString());
		});
	}

	public static List<String> chat() {
		return List.copyOf(CHAT);
	}

	public static boolean broken() {
		return Display.broken();
	}

	/** Everything that's on the screen right now, in one line. */
	public static String now() {
		return "score " + Display.SCORE.visible() + ", bars " + Display.BARS.words() + ", title " + (Display.TITLE.visible() ? Display.TITLE.kind() + ":" + Display.TITLE.words() : "none") + ", line " + (Display.LINE.visible() ? Display.LINE.words() : "none") + ", feed " + Display.FEED.words() + ", cinema " + Display.CINEMA.visible()
			+ ", tab " + Display.TAB.visible();
	}

	/** The names on the bar for whoever is out. */
	public static List<String> watching() {
		return WatchBar.names();
	}

	/** Turns the mod's own look for the game on or off. */
	public static void display(boolean on) {
		Taste.get().display = on;
	}

	public static void motion(boolean on) {
		Taste.get().motion = on;
		Motion.calm = !on;
	}

	/** Where someone dragged the score or the timer to. */
	public static String spot(boolean score) {
		Taste taste = Taste.get();
		return score ? taste.scoreX + " " + taste.scoreY : taste.barX + " " + taste.barY;
	}

	/** The middle of the score or the timer on the page for moving them. */
	public static double[] middle(boolean score) {
		return ((MoveScreen) net.minecraft.client.Minecraft.getInstance().gui.screen()).middle(score);
	}

	/** How many pictures of maps are painted. */
	public static int pictures() {
		return (int) dev.matchpoint.Pictures.names().stream().filter(Gallery::has).count();
	}

	/** Whether the game can load one of them. */
	public static boolean picture(String name) {
		try {
			net.minecraft.server.packs.resources.Resource file = net.minecraft.client.Minecraft.getInstance().getResourceManager().getResource(Made.map(name)).orElseThrow();
			file.metadata();
			try (java.io.InputStream in = file.open(); com.mojang.blaze3d.platform.NativeImage image = com.mojang.blaze3d.platform.NativeImage.read(in)) {
				return image.getWidth() == dev.matchpoint.Pictures.WIDE;
			}
		} catch (java.io.IOException e) {
			throw new IllegalStateException(e);
		}
	}

	/** Something goes wrong on the page that's open. */
	public static void mistake() {
		Stage.safely(() -> {
			throw new IllegalStateException("Only a test");
		});
	}
}
