package dev.matchpoint.client;

import dev.matchpoint.ArenaMap;
import dev.matchpoint.Mode;
import dev.matchpoint.Phase;
import dev.matchpoint.Settings;
import dev.matchpoint.State;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** The way in from the game's own menu: a picture of the game that's on or comes next, and how it stands. */
final class PauseCard extends Piece {
	/** Narrower than this it's no use, and a small picture does it. */
	static final int LEAST = 84, MOST = 132;
	private final Runnable opens;

	PauseCard(int width, Runnable opens) {
		super(width, Math.round(width * 0.52f) + 8, Component.literal("Matchpoint"));
		this.opens = opens;
	}

	@Override
	void press(int button) {
		opens.run();
	}

	@Override
	float round() {
		return 7;
	}

	@Override
	void paint(GuiGraphicsExtractor g, float over) {
		// This is on the game's own screen, which has the size that's set in its options.
		int before = Type.scale;
		Type.scale = Minecraft.getInstance().getWindow().getGuiScale();
		State state = MatchpointClient.state;
		boolean on = state.phase.running() || state.nextRound;
		Settings s = MatchpointClient.settings();
		int x = getX(), y = getY(), accent = Look.accent();
		Draw.shadow(g, x + 1, y + 2, width - 2, height - 2, 8 + 4 * over, Look.fade(over > 0 ? Look.mix(0xFF000000, accent, over * 0.6f) : 0xFF000000, 0.45f));
		Scenery.round(g, on && map(state.map) != null ? map(state.map) : Scenery.next(s), x, y, width, height, round(), Draw.ALL, 1.04f + 0.08f * over, -1);
		float end = height - round();
		Draw.down(g, x, y + height * 0.25f, width, end - height * 0.25f, 0x00080B12, 0xE6080B12);
		Draw.round(g, x, y + end, width, round(), round(), 0xE6080B12, Draw.BOTTOM);
		Draw.ring(g, x, y, width, height, round(), Look.fade(over > 0 ? accent : 0xFFFFFFFF, 0.22f + 0.6f * over));
		String how = on ? state.phase == Phase.FIGHT && state.paused ? "Paused" : state.live.isEmpty() ? state.phase.label : state.live : MatchpointClient.state.allowed || MatchpointClient.friendMode() ? "Next: " + Mode.of(s.goal).label() : "Your own page";
		float room = width - 16;
		Type small = Type.SMALL;
		small.at(g, small.cut(how, room), x + 8, y + height - 8, Look.mix(Look.QUIET, 0xFFFFFFFF, 0.25f + 0.4f * over));
		Type.TITLE.at(g, getMessage(), x + 8, y + height - 19, 0xFFFFFFFF);
		// Its key, so next time there's no need to come here.
		String key = MatchpointClient.OPEN.isUnbound() ? "" : MatchpointClient.OPEN.getTranslatedKeyMessage().getString();
		if (!key.isEmpty() && Type.LABEL.width(key) < 40) {
			float wide = Math.max(13, Type.LABEL.width(key) + 8);
			Draw.round(g, x + width - wide - 5, y + 5, wide, 13, 4, 0xD00C1018);
			Type.LABEL.mid(g, key, x + width - 5 - wide / 2, y + 11.5f, wide, 0xFFFFFFFF);
		}
		Type.scale = before;
	}

	private static Object map(String name) {
		for (ArenaMap map : ArenaMap.values()) if (map.name().equals(name) && Scenery.has(map)) return map;
		return null;
	}
}
