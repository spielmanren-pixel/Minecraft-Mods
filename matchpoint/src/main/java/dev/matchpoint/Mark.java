package dev.matchpoint;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerPlayer;

/**
 * What a message is about, hidden in the message itself. The game's own titles, lines and bars carry everything that
 * happens, so friends without the mod see all of it. This adds a piece without any letters to them that only the mod
 * looks for. With it the mod can show a kill, a countdown or a win in its own way, and everyone else sees the words.
 */
public final class Mark {
	private static final String OURS = "matchpoint:";
	/** Something of the mod's, and nothing more to say about it. */
	public static final String PLAIN = "plain";
	/** A number that counts down, the word at its end, where the game goes to, and how it ended. */
	public static final String COUNT = "count", GO = "go", PLACE = "place", WIN = "win", OVER = "over", ALARM = "alarm";
	/** The time, or another number, that belongs to the words before it. */
	public static final String SIDE = "side";
	/** Two lines next to each other. */
	public static final String NEXT = "next";
	/** Who knocked whom out. After it come more pieces, see {@link #kill}. */
	public static final String KILL = "kill";

	private Mark() {
	}

	/** The same words, and what they're about. */
	public static MutableComponent on(Component text, String what) {
		return Component.empty().append(text).append(hint(what));
	}

	private static Component hint(String what) {
		return Component.literal("").withStyle(Style.EMPTY.withInsertion(OURS + what));
	}

	/** Two short lines next to each other. */
	public static MutableComponent both(Component one, Component other) {
		return Component.empty().append(one).append(Component.literal("   |   ").withStyle(hint(NEXT).getStyle().withColor(ChatFormatting.DARK_GRAY))).append(other);
	}

	/** A bar's words, with the time after them: "Three players left   4:32". */
	public static MutableComponent bar(String text, String side) {
		MutableComponent bar = Component.empty().append(Component.literal(text));
		if (!side.isEmpty()) bar.append(Component.literal("   ").withStyle(hint(SIDE).getStyle())).append(Component.literal(side).withStyle(ChatFormatting.BOLD));
		return bar.append(hint(PLAIN));
	}

	/**
	 * What a kill was like. Everything but the names is short, because it's part of a chat line.
	 *
	 * @param killer who did it, or empty, with their color, @param weapon the item, or empty, @param note what
	 * happened when nobody did it
	 */
	static String kill(String killer, String killerId, int killerColor, String victim, String victimId, int victimColor, String weapon, int far, boolean out, String note) {
		return String.join("|", KILL, killer, killerId, Integer.toHexString(killerColor), victim, victimId, Integer.toHexString(victimColor), weapon, String.valueOf(far), out ? "1" : "", note.replace('|', '/'));
	}

	/** Something that just happened, above the hotbar. */
	static final String MOMENT = "moment";

	/** Says something above the hotbar of one player. */
	static void tell(ServerPlayer p, Component text) {
		p.sendOverlayMessage(text.getString().isEmpty() ? text : on(text, MOMENT));
	}

	/** Big words in the middle of one player's screen, with smaller ones under them. */
	static void title(ServerPlayer p, Component title, Component subtitle, int in, int stay) {
		p.connection.send(new ClientboundSetTitlesAnimationPacket(in, stay, 10));
		p.connection.send(new ClientboundSetSubtitleTextPacket(marked(subtitle)));
		Component big = marked(slim(title));
		if (!Moves.title(p, big)) p.connection.send(new ClientboundSetTitleTextPacket(big));
	}

	/** Thick letters run into each other at that size, and only capitals can take it. */
	public static Component slim(Component text) {
		String all = text.getString();
		return all.equals(all.toUpperCase(java.util.Locale.ROOT)) ? text : thin(text);
	}

	private static MutableComponent thin(Component text) {
		MutableComponent same = text.plainCopy().withStyle(text.getStyle().withBold(false));
		for (Component part : text.getSiblings()) same.append(thin(part));
		return same;
	}

	private static Component marked(Component text) {
		return of(text) == null ? on(text, PLAIN) : text;
	}

	/** What a message is about, or null when it isn't one of the mod's. */
	public static String of(Component text) {
		if (text == null) return null;
		List<Component> parts = text.getSiblings();
		for (int i = parts.size() - 1; i >= 0; i--) {
			String own = own(parts.get(i));
			if (own != null) return own;
			String deeper = parts.get(i).getSiblings().isEmpty() ? null : of(parts.get(i));
			if (deeper != null) return deeper;
		}
		return null;
	}

	/** What this one piece says, or null when it's an ordinary one. */
	public static String own(Component part) {
		String said = part.getStyle().getInsertion();
		return said != null && said.startsWith(OURS) ? said.substring(OURS.length()) : null;
	}

	/** Everything before a certain mark, or everything after it. The whole text when it isn't there. */
	public static Component part(Component text, String mark, boolean before) {
		List<Component> parts = text.getSiblings();
		int at = -1;
		for (int i = 0; i < parts.size(); i++) if (mark.equals(own(parts.get(i)))) at = i;
		if (at < 0) return before ? text : Component.empty();
		MutableComponent some = Component.empty().withStyle(text.getStyle());
		for (int i = before ? 0 : at + 1; i < (before ? at : parts.size()); i++) if (own(parts.get(i)) == null) some.append(parts.get(i));
		return some;
	}

	/** Whether there's such a mark in it. */
	public static boolean has(Component text, String mark) {
		for (Component part : text.getSiblings()) if (mark.equals(own(part))) return true;
		return false;
	}
}
