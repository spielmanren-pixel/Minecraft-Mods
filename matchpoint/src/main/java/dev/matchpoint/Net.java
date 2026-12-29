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

	private Net() {
	}

	/** Panel to game. {@code data} holds the settings for {@code start} and is empty otherwise. */
	public record Action(String action, String data) implements CustomPacketPayload {
		public static final Type<Action> TYPE = new Type<>(Identifier.fromNamespaceAndPath("matchpoint", "action"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Action> CODEC = StreamCodec.composite(
			ByteBufCodecs.stringUtf8(32), Action::action, ByteBufCodecs.stringUtf8(MAX_TEXT), Action::data, Action::new);

		@Override
		public Type<Action> type() {
			return TYPE;
		}
	}

	/** Where a replay is, for whoever watches it with the mod. See {@link ReplayInfo}. Empty once it's over. */
	public record ReplayMessage(String json) implements CustomPacketPayload {
		public static final Type<ReplayMessage> TYPE = new Type<>(Identifier.fromNamespaceAndPath("matchpoint", "replay"));
		public static final StreamCodec<RegistryFriendlyByteBuf, ReplayMessage> CODEC = StreamCodec.composite(
			ByteBufCodecs.stringUtf8(262144), ReplayMessage::json, ReplayMessage::new);

		@Override
		public Type<ReplayMessage> type() {
			return TYPE;
		}
	}

	/** Lifetime stats and leaderboards, for the page that shows them. See {@link StatsInfo}. */
	public record StatsMessage(String json) implements CustomPacketPayload {
		public static final Type<StatsMessage> TYPE = new Type<>(Identifier.fromNamespaceAndPath("matchpoint", "stats"));
		public static final StreamCodec<RegistryFriendlyByteBuf, StatsMessage> CODEC = StreamCodec.composite(
			ByteBufCodecs.stringUtf8(MAX_TEXT), StatsMessage::json, StatsMessage::new);

		@Override
		public Type<StatsMessage> type() {
			return TYPE;
		}
	}

	/** How a round or a match went. See {@link RecapInfo}. Empty to close it. */
	public record RecapMessage(String json) implements CustomPacketPayload {
		public static final Type<RecapMessage> TYPE = new Type<>(Identifier.fromNamespaceAndPath("matchpoint", "recap"));
		public static final StreamCodec<RegistryFriendlyByteBuf, RecapMessage> CODEC = StreamCodec.composite(
			ByteBufCodecs.stringUtf8(MAX_TEXT), RecapMessage::json, RecapMessage::new);

		@Override
		public Type<RecapMessage> type() {
			return TYPE;
		}
	}

	/** Game to panel. See {@link State}. */
	public record StateMessage(String json) implements CustomPacketPayload {
		public static final Type<StateMessage> TYPE = new Type<>(Identifier.fromNamespaceAndPath("matchpoint", "state"));
		public static final StreamCodec<RegistryFriendlyByteBuf, StateMessage> CODEC = StreamCodec.composite(
			ByteBufCodecs.stringUtf8(MAX_TEXT), StateMessage::json, StateMessage::new);

		@Override
		public Type<StateMessage> type() {
			return TYPE;
		}
	}
}
