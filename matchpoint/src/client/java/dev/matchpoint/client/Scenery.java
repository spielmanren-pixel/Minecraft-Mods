package dev.matchpoint.client;

import dev.matchpoint.ArenaMap;
import dev.matchpoint.BedPlan;
import dev.matchpoint.Place;
import dev.matchpoint.Settings;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;

/** Pictures of the places, slowly passing by. When another one is chosen, it fades over. */
final class Scenery {
	private static final int WIDE = dev.matchpoint.Pictures.WIDE, TALL = dev.matchpoint.Pictures.HIGH;
	private static final Identifier MY_WORLD = Identifier.fromNamespaceAndPath("matchpoint", "textures/maps/my_world.png");
	private static Identifier now, before;
	private static double changed = -10;

	private Scenery() {
	}

	/** Where the picture of a map or a kind of Bed Wars islands is, or null. It may not be painted yet. */
	private static Identifier file(Object what) {
		if (what instanceof Place place && place.map() == ArenaMap.OWN) return Made.own(place.own());
		if (what == ArenaMap.MY_WORLD || what instanceof Place place && place.map() == ArenaMap.MY_WORLD) return MY_WORLD;
		String name = name(what);
		return name == null ? null : Made.map(name);
	}

	private static String name(Object what) {
		if (what instanceof Place place) return name(place.map());
		if (what == ArenaMap.BED_ISLANDS) return "bed_blossom";
		if (what instanceof ArenaMap map) return ArenaMap.BUILT.contains(map) || map.special() && map != ArenaMap.LOBBY ? map.name().toLowerCase(Locale.ROOT) : null;
		return what instanceof BedPlan.Theme theme && BedPlan.BUILT.contains(theme) ? "bed_" + theme.name().toLowerCase(Locale.ROOT) : null;
	}

	/** Whether this isn't one place, but any of them. */
	static boolean any(ArenaMap map) {
		return map == ArenaMap.RANDOM || map == ArenaMap.VOTE || map == ArenaMap.MY_WORLD;
	}

	/** Whether there's a picture of it: of a map, or a kind of Bed Wars islands. */
	static boolean has(Object what) {
		return what == ArenaMap.MY_WORLD || name(what) != null || file(what) != null;
	}

	/** The place with this name, or the one where this game is always played. Null when there's no picture of it. */
	static Object place(String map, String goal) {
		for (ArenaMap m : ArenaMap.values()) if (m.label.equals(map) && has(m)) return m;
		if (MatchpointClient.maps.stream().anyMatch(m -> m.name.equals(map))) return new Place(ArenaMap.OWN, map);
		for (Settings.Goal g : Settings.Goal.values()) if (g.label.equals(goal) && g.arena != null && has(g.arena)) return g.arena;
		return null;
	}

	/** Which one belongs to these settings. When it's a surprise, a different one every few seconds. */
	static Object next(Settings s) {
		if (s.goal == Settings.Goal.BEDWARS) return s.bedTheme == BedPlan.Theme.OWN && has(new Place(ArenaMap.OWN, s.bedMap)) ? new Place(ArenaMap.OWN, s.bedMap) : BedPlan.BUILT.contains(s.bedTheme) ? s.bedTheme : some(BedPlan.BUILT);
		if (s.goal == Settings.Goal.SKYWARS && s.skyTheme == dev.matchpoint.SkyTheme.OWN && has(new Place(ArenaMap.OWN, s.skyMap))) return new Place(ArenaMap.OWN, s.skyMap);
		Object own = s.goal.arena != null ? s.goal.arena : s.place();
		return has(own) ? own : some(ArenaMap.BUILT);
	}

	private static Identifier of(Settings s) {
		return file(next(s));
	}

	private static <T> T some(List<T> all) {
		return all.get((int) (Motion.now() / 7 % all.size()));
	}

	static void show(GuiGraphicsExtractor g, Settings s, float x, float y, float w, float h) {
		Identifier wanted = of(s);
		if (!java.util.Objects.equals(wanted, now)) {
			before = now;
			now = wanted;
			changed = Motion.now();
		}
		Draw.only(g, x, y, w, h);
		Draw.down(g, x, y, w, h, 0xFF42474E, 0xFF1B1C1F);
		float t = Motion.smooth(Motion.since(changed, 0.7)), whole = Draw.alpha;
		if (t < 1 && before != null) {
			Draw.alpha = whole * (1 - t);
			drift(g, before, x, y, w, h, 0);
		}
		Draw.alpha = whole * t;
		if (now != null) drift(g, now, x, y, w, h, 0);
		Draw.alpha = whole;
		g.disableScissor();
	}

	/** A little bigger than the room there is, and wandering about in it. */
	private static void drift(GuiGraphicsExtractor g, Identifier file, float x, float y, float w, float h, double offset) {
		double time = Motion.calm ? offset : Motion.now() + offset;
		float size = Math.max(w / WIDE, h / TALL) * (1.16f + 0.05f * (float) Math.sin(time / 11)), wide = WIDE * size, high = TALL * size;
		float px = (wide - w) * (0.5f + 0.42f * (float) Math.sin(time / 9)), py = (high - h) * (0.45f + 0.35f * (float) Math.cos(time / 13));
		g.pose().pushMatrix();
		g.pose().translate(x - px, y - py);
		g.pose().scale(size, size);
		g.blit(GuiPipeline.TEXTURED, file, 0, 0, 0, 0, WIDE, TALL, WIDE, TALL, Draw.faded(0xFFFFFFFF));
		g.pose().popMatrix();
	}

	/** One picture that passes by, for a card that's all about it. Every one of them is somewhere else on its way. */
	static void moving(GuiGraphicsExtractor g, Object what, float x, float y, float w, float h, double offset) {
		Identifier file = file(what);
		if (file == null) {
			still(g, what, x, y, w, h);
			return;
		}
		Draw.only(g, x, y, w, h);
		Draw.down(g, x, y, w, h, 0xFF42474E, 0xFF1B1C1F);
		drift(g, file, x, y, w, h, offset);
		g.disableScissor();
	}

	/**
	 * One picture with corners that are really round, for on top of something that isn't one plain color. It's drawn
	 * line by line there, and the pixels at the ends of a line are only partly there.
	 *
	 * @param which corners are round, as in {@link Draw}
	 */
	static void round(GuiGraphicsExtractor g, Object what, float x, float y, float w, float h, float r, int which, float zoom, double offset) {
		Identifier file = file(what);
		if (file == null) {
			Draw.round(g, x, y, w, h, r, 0xFF2B2E33, which);
			return;
		}
		int s = Type.scale, x0 = Math.round(x * s), y0 = Math.round(y * s), wide = Math.round((x + w) * s) - x0, tall = Math.round((y + h) * s) - y0, round = Math.min(Math.round(r * s), Math.min(wide, tall) / 2);
		double time = Motion.calm || offset < 0 ? Math.max(0, offset) : Motion.now() + offset;
		double size = Math.max(wide / (double) WIDE, tall / (double) TALL) * zoom * (offset < 0 ? 1 : 1.13 + 0.05 * Math.sin(time / 11));
		int whole = (int) Math.round(WIDE * size), high = (int) Math.round(TALL * size);
		double px = (whole - wide) * (offset < 0 ? 0.5 : 0.5 + 0.42 * Math.sin(time / 9)), py = (high - tall) * (offset < 0 ? 0.5 : 0.45 + 0.35 * Math.cos(time / 13));
		Identifier id = file;
		int color = Draw.faded(0xFFFFFFFF), top = (which & Draw.TOP) != 0 ? round : 0, bottom = (which & Draw.BOTTOM) != 0 ? round : 0;
		if (color >>> 24 == 0) return;
		g.pose().pushMatrix();
		g.pose().scale(1f / s, 1f / s);
		strip(g, id, x0, y0 + top, wide, tall - top - bottom, px, py + top, whole, high, color);
		for (int i = 0; i < Math.max(top, bottom); i++) {
			// How far the corner reaches in at this line. Its last pixel is only as visible as the circle covers it.
			double up = round - i - 0.5, in = round - Math.sqrt(Math.max(0, round * (double) round - up * up));
			int from = (int) Math.ceil(in), soft = Math.round((color >>> 24) * (float) (from - in));
			for (int side = 0; side < 2; side++) {
				if (i >= (side == 0 ? top : bottom)) continue;
				boolean left = (which & (side == 0 ? Draw.TOP_LEFT : Draw.BOTTOM_LEFT)) != 0, right = (which & (side == 0 ? Draw.TOP_RIGHT : Draw.BOTTOM_RIGHT)) != 0;
				int line = side == 0 ? i : tall - 1 - i, a = left ? from : 0, b = right ? from : 0;
				strip(g, id, x0 + a, y0 + line, wide - a - b, 1, px + a, py + line, whole, high, color);
				if (soft < 6 || from < 1) continue;
				if (left) strip(g, id, x0 + a - 1, y0 + line, 1, 1, px + a - 1, py + line, whole, high, color & 0xFFFFFF | soft << 24);
				if (right) strip(g, id, x0 + wide - b, y0 + line, 1, 1, px + wide - b, py + line, whole, high, color & 0xFFFFFF | soft << 24);
			}
		}
		g.pose().popMatrix();
	}

	private static void strip(GuiGraphicsExtractor g, Identifier id, int x, int y, int w, int h, double u, double v, int whole, int high, int color) {
		if (w > 0 && h > 0) g.blit(GuiPipeline.TEXTURED, id, x, y, (float) u, (float) v, w, h, w, h, whole, high, color);
	}

	/** One picture, as it is, with a bit of sky behind it. */
	static void still(GuiGraphicsExtractor g, Object what, float x, float y, float w, float h) {
		still(g, what, x, y, w, h, 1);
	}

	/** @param zoom how much bigger than it has to be */
	static void still(GuiGraphicsExtractor g, Object what, float x, float y, float w, float h, float zoom) {
		Identifier file = file(what);
		Draw.down(g, x, y, w, h, 0xFF42474E, 0xFF1B1C1F);
		if (file == null) {
			Look.item(g, Look.picture(dev.matchpoint.Icons.value(what instanceof Place place ? place.map() : what)), x + w / 2 - 12, y + h / 2 - 12, 1.5f);
			return;
		}
		Draw.only(g, x, y, w, h);
		float size = Math.max(w / WIDE, h / TALL) * zoom;
		g.pose().pushMatrix();
		g.pose().translate(x + (w - WIDE * size) / 2, y + (h - TALL * size) / 2);
		g.pose().scale(size, size);
		g.blit(GuiPipeline.TEXTURED, file, 0, 0, 0, 0, WIDE, TALL, WIDE, TALL, Draw.faded(0xFFFFFFFF));
		g.pose().popMatrix();
		g.disableScissor();
	}
}
