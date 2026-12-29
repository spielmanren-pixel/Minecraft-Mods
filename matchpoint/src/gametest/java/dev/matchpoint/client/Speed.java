package dev.matchpoint.client;

import dev.matchpoint.Recap;
import dev.matchpoint.RecapInfo;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** How long the pages of the panel take, and how many pictures a second there are. */
public final class Speed {
	private Speed() {
	}

	/** Milliseconds the last picture took to make, or below 0 when the game doesn't say. */
	public static double picture() {
		try {
			Method took = Minecraft.class.getMethod("getFrameTimeNs");
			return ((Number) took.invoke(Minecraft.getInstance())).longValue() / 1e6;
		} catch (ReflectiveOperationException e) {
			return -1;
		}
	}

	/** What the game itself can say about pictures, to know where to look. */
	public static String known() {
		StringBuilder all = new StringBuilder();
		for (Method m : Minecraft.class.getMethods()) if (m.getParameterCount() == 0 && m.getName().toLowerCase().matches(".*(fps|frame).*")) all.append(m.getName()).append(' ');
		return all.toString();
	}

	/** A page with nothing on it, to see what the game itself needs for one. */
	public static void nothing() {
		Minecraft.getInstance().gui.setScreen(new Screen(net.minecraft.network.chat.Component.empty()) {
		});
	}

	private static double open(Screen screen) {
		long from = System.nanoTime();
		Minecraft.getInstance().gui.setScreen(screen);
		return (System.nanoTime() - from) / 1e6;
	}

	/** Milliseconds to open every page and every other screen. The second time counts, as in a game that's been running for a while. */
	public static Map<String, Double> pages() {
		Map<String, Double> all = new LinkedHashMap<>();
		for (int turn = 0; turn < 2; turn++) {
			int pages = MatchpointScreen.pages();
			for (int i = 0; i < pages; i++) {
				MatchpointScreen.go(i);
				all.put("Page " + (i + 1), open(new MatchpointScreen(null)));
			}
			MatchpointScreen.go(MatchpointScreen.HOME);
			MatchpointScreen panel = new MatchpointScreen(null);
			all.put("Find", open(new FindScreen(panel)));
			all.put("Banned items", open(new BannedScreen(panel)));
			all.put("Loadouts", open(new LoadoutsScreen(panel)));
			all.put("A new preset", open(PresetScreen.make(panel, null)));
			all.put("Powers", open(new PowersScreen(panel, PowersScreen.ALL)));
			all.put("Summary editor", open(new SummaryEditor(panel, true, null, null)));
			RecapInfo info = new RecapInfo();
			info.recap = Recap.example(true);
			info.awards = Recap.awards(info.recap, 8, true, true);
			info.parts = List.of(Recap.Part.values());
			info.columns = List.of(Recap.Column.values());
			info.me = info.recap.people.getFirst().id;
			all.put("Summary", open(new SummaryScreen(null, info)));
		}
		Minecraft.getInstance().gui.setScreen(null);
		return all;
	}
}
