package dev.matchpoint;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** The messages between the panel and the game. All of them carry JSON. */
public final class Net {
	public static final int MAX_BYTES = 4 * 1024 * 1024;
	/** The longest text one message can carry. */
	public static final int MAX_TEXT = MAX_BYTES / 4;

	/**
	 * Part of every message's name. It goes up whenever an older mod couldn't make sense of them any more. Then someone
	 * who still has that one is treated like someone without the mod: they get the pages, and nothing breaks.
	 */
	private static final String VERSION = "v4/";
	/** What the messages were called before there was a version. Whoever only knows this one has 3.5 or older. */
	public static final Identifier OLD_STATE = Identifier.fromNamespaceAndPath("matchpoint", "state"), OLD_ACTION = Identifier.fromNamespaceAndPath("matchpoint", "action");

	private Net() {
	}

	private static Identifier id(String name) {
		return Identifier.fromNamespaceAndPath("matchpoint", VERSION + name);
	}

	/** Panel to game. {@code data} holds the settings for {@code start} and is empty otherwise. */
	public record Action(String action, String data) implements CustomPacketPayload {
		public static final Type<Action> TYPE = new Type<>(id("action"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Action> CODEC = StreamCodec.composite(
			ByteBufCodecs.stringUtf8(32), Action::action, ByteBufCodecs.stringUtf8(MAX_TEXT), Action::data, Action::new);

		@Override
		public Type<Action> type() {
			return TYPE;
		}
	}

	/** Where a replay is, for whoever watches it with the mod. See {@link ReplayInfo}. Empty once it's over. */
	public record ReplayMessage(String json) implements CustomPacketPayload {
		public static final Type<ReplayMessage> TYPE = new Type<>(id("replay"));
		public static final StreamCodec<RegistryFriendlyByteBuf, ReplayMessage> CODEC = StreamCodec.composite(
			ByteBufCodecs.stringUtf8(262144), ReplayMessage::json, ReplayMessage::new);

		@Override
		public Type<ReplayMessage> type() {
			return TYPE;
		}
	}

	/** Lifetime stats and leaderboards, for the page that shows them. See {@link StatsInfo}. */
	public record StatsMessage(String json) implements CustomPacketPayload {
		public static final Type<StatsMessage> TYPE = new Type<>(id("stats"));
		public static final StreamCodec<RegistryFriendlyByteBuf, StatsMessage> CODEC = StreamCodec.composite(
			ByteBufCodecs.stringUtf8(MAX_TEXT), StatsMessage::json, StatsMessage::new);

		@Override
		public Type<StatsMessage> type() {
			return TYPE;
		}
	}

	/** How a round or a match went. See {@link RecapInfo}. Empty to close it. */
	public record RecapMessage(String json) implements CustomPacketPayload {
		public static final Type<RecapMessage> TYPE = new Type<>(id("recap"));
		public static final StreamCodec<RegistryFriendlyByteBuf, RecapMessage> CODEC = StreamCodec.composite(
			ByteBufCodecs.stringUtf8(MAX_TEXT), RecapMessage::json, RecapMessage::new);

		@Override
		public Type<RecapMessage> type() {
			return TYPE;
		}
	}

	/** The way the camera takes down to a map, and how long it has for that. See {@link Flyover.Told}. Empty once it's over. */
	public record FlightMessage(String json) implements CustomPacketPayload {
		public static final Type<FlightMessage> TYPE = new Type<>(id("flight"));
		public static final StreamCodec<RegistryFriendlyByteBuf, FlightMessage> CODEC = StreamCodec.composite(
			ByteBufCodecs.stringUtf8(65536), FlightMessage::json, FlightMessage::new);

		@Override
		public Type<FlightMessage> type() {
			return TYPE;
		}
	}

	/** Recordings of the owner's that are heard in place of the game's sounds. See {@link SoundSwaps.Told}. */
	public record SoundsMessage(String json) implements CustomPacketPayload {
		public static final Type<SoundsMessage> TYPE = new Type<>(id("sounds"));
		public static final StreamCodec<RegistryFriendlyByteBuf, SoundsMessage> CODEC = StreamCodec.composite(
			ByteBufCodecs.stringUtf8(MAX_TEXT), SoundsMessage::json, SoundsMessage::new);

		@Override
		public Type<SoundsMessage> type() {
			return TYPE;
		}
	}

	/** Game to panel. See {@link State}. */
	public record StateMessage(String json) implements CustomPacketPayload {
		public static final Type<StateMessage> TYPE = new Type<>(id("state"));
		public static final StreamCodec<RegistryFriendlyByteBuf, StateMessage> CODEC = StreamCodec.composite(
			ByteBufCodecs.stringUtf8(MAX_TEXT), StateMessage::json, StateMessage::new);

		@Override
		public Type<StateMessage> type() {
			return TYPE;
		}
	}
}
