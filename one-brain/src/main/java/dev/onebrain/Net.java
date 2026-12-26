package dev.onebrain;

import com.google.gson.Gson;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.codec.StreamMemberEncoder;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Input;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

/** Messages between games that have the mod. Friends without it are never sent any. */
public final class Net {
	private static final Gson GSON = new Gson();
	private static final int LONGEST = 16_000;

	private Net() {
	}

	/** To the body: what the friends are doing with their parts. */
	public record Drive(Input move, int attacks, boolean attackHeld, int uses, boolean useHeld, boolean looks, float yaw, float pitch,
						int flags, Input wander, boolean frozen) implements CustomPacketPayload {
		public static final Type<Drive> TYPE = new Type<>(OneBrain.id("drive"));
		public static final Drive NONE = new Drive(Input.EMPTY, 0, false, 0, false, false, 0, 0, 0, Input.EMPTY, false);
		static final StreamCodec<RegistryFriendlyByteBuf, Drive> CODEC = codec((p, buf) -> {
			Input.STREAM_CODEC.encode(buf, p.move);
			buf.writeByte(p.attacks);
			buf.writeByte(p.uses);
			buf.writeByte((p.attackHeld ? 1 : 0) | (p.useHeld ? 2 : 0) | (p.looks ? 4 : 0) | (p.frozen ? 8 : 0));
			buf.writeFloat(p.yaw);
			buf.writeFloat(p.pitch);
			buf.writeByte(p.flags);
			Input.STREAM_CODEC.encode(buf, p.wander);
		}, buf -> {
			Input move = Input.STREAM_CODEC.decode(buf);
			int attacks = buf.readByte();
			int uses = buf.readByte();
			int bits = buf.readByte();
			return new Drive(move, attacks, (bits & 1) != 0, uses, (bits & 2) != 0, (bits & 4) != 0, buf.readFloat(), buf.readFloat(),
					buf.readByte(), Input.STREAM_CODEC.decode(buf), (bits & 8) != 0);
		});

		@Override
		public Type<Drive> type() {
			return TYPE;
		}
	}

	/** To any friend with the mod: where the head is looking. */
	public record Look(float yaw, float pitch) implements CustomPacketPayload {
		public static final Type<Look> TYPE = new Type<>(OneBrain.id("look"));
		static final StreamCodec<RegistryFriendlyByteBuf, Look> CODEC = codec((p, buf) -> {
			buf.writeFloat(p.yaw);
			buf.writeFloat(p.pitch);
		}, buf -> new Look(buf.readFloat(), buf.readFloat()));

		@Override
		public Type<Look> type() {
			return TYPE;
		}
	}

	/** Your role, and everyone else's. */
	public record State(boolean on, boolean body, int parts, String role, int color, String controls, String others, int seconds, boolean frozen) implements CustomPacketPayload {
		public static final Type<State> TYPE = new Type<>(OneBrain.id("state"));
		public static final State OFF = new State(false, false, 0, "", 0, "", "", -1, false);
		static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = codec((p, buf) -> {
			buf.writeBoolean(p.on);
			buf.writeBoolean(p.body);
			buf.writeVarInt(p.parts);
			buf.writeUtf(p.role);
			buf.writeInt(p.color);
			buf.writeUtf(p.controls);
			buf.writeUtf(p.others);
			buf.writeInt(p.seconds);
			buf.writeBoolean(p.frozen);
		}, buf -> new State(buf.readBoolean(), buf.readBoolean(), buf.readVarInt(), buf.readUtf(), buf.readInt(), buf.readUtf(), buf.readUtf(), buf.readInt(), buf.readBoolean()));

		@Override
		public Type<State> type() {
			return TYPE;
		}
	}

	public record Time(String text) implements CustomPacketPayload {
		public static final Type<Time> TYPE = new Type<>(OneBrain.id("time"));
		static final StreamCodec<RegistryFriendlyByteBuf, Time> CODEC = codec((p, buf) -> buf.writeUtf(p.text), buf -> new Time(buf.readUtf()));

		@Override
		public Type<Time> type() {
			return TYPE;
		}
	}

	/** For the menu, as text. */
	public record Status(String json) implements CustomPacketPayload {
		public static final Type<Status> TYPE = new Type<>(OneBrain.id("status"));
		static final StreamCodec<RegistryFriendlyByteBuf, Status> CODEC = codec((p, buf) -> buf.writeUtf(p.json, LONGEST), buf -> new Status(buf.readUtf(LONGEST)));

		@Override
		public Type<Status> type() {
			return TYPE;
		}
	}

	/** From a friend with the mod: exactly which mouse buttons are down. */
	public record Held(boolean attack, boolean use) implements CustomPacketPayload {
		public static final Type<Held> TYPE = new Type<>(OneBrain.id("held"));
		static final StreamCodec<RegistryFriendlyByteBuf, Held> CODEC = codec((p, buf) -> {
			buf.writeBoolean(p.attack);
			buf.writeBoolean(p.use);
		}, buf -> new Held(buf.readBoolean(), buf.readBoolean()));

		@Override
		public Type<Held> type() {
			return TYPE;
		}
	}

	/** From the menu. */
	public record Ask(String what, String settings, List<UUID> friends) implements CustomPacketPayload {
		public static final Type<Ask> TYPE = new Type<>(OneBrain.id("ask"));
		static final StreamCodec<RegistryFriendlyByteBuf, Ask> CODEC = codec((p, buf) -> {
			buf.writeUtf(p.what);
			buf.writeUtf(p.settings, LONGEST);
			buf.writeVarInt(p.friends.size());
			p.friends.forEach(buf::writeUUID);
		}, buf -> {
			String what = buf.readUtf();
			String settings = buf.readUtf(LONGEST);
			int count = Math.min(buf.readVarInt(), 64);
			List<UUID> friends = new ArrayList<>();
			for (int i = 0; i < count; i++) {
				friends.add(buf.readUUID());
			}
			return new Ask(what, settings, friends);
		});

		@Override
		public Type<Ask> type() {
			return TYPE;
		}
	}

	public record Person(String id, String name, boolean mod, boolean playing) {
	}

	public static final class Facts {
		public boolean running;
		public boolean frozen;
		/** Whether this player may change things. */
		public boolean boss;
		public Settings settings = new Settings();
		public List<Person> people = new ArrayList<>();
		public String said = "";
		public List<ReportCard.Award> awards = new ArrayList<>();

		public static Facts read(String json) {
			Facts facts = GSON.fromJson(json, Facts.class);
			facts.settings = facts.settings == null ? new Settings() : facts.settings.tidy();
			return facts;
		}
	}

	private static <T extends CustomPacketPayload> StreamCodec<RegistryFriendlyByteBuf, T> codec(
			StreamMemberEncoder<RegistryFriendlyByteBuf, T> write, Function<RegistryFriendlyByteBuf, T> read) {
		return StreamCodec.ofMember(write, read::apply);
	}

	static void init() {
		PayloadTypeRegistry.clientboundPlay().register(Drive.TYPE, Drive.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Look.TYPE, Look.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(State.TYPE, State.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Time.TYPE, Time.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Status.TYPE, Status.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Held.TYPE, Held.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Ask.TYPE, Ask.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Held.TYPE, (held, context) -> {
			Rider rider = Game.rider(context.player());
			if (rider != null) {
				rider.inputs.held(held.attack, held.use);
			}
		});
		ServerPlayNetworking.registerGlobalReceiver(Ask.TYPE, (ask, context) -> asked(context.player(), ask));
	}

	static boolean has(ServerPlayer player, CustomPacketPayload.Type<?> type) {
		return ServerPlayNetworking.canSend(player, type);
	}

	static void send(ServerPlayer player, CustomPacketPayload payload) {
		if (has(player, payload.type())) {
			ServerPlayNetworking.send(player, payload);
		}
	}

	/** The person hosting the world, or an operator on a server. */
	static boolean boss(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		return server.isSingleplayerOwner(player.nameAndId()) || server.getPlayerList().isOp(player.nameAndId());
	}

	private static void asked(ServerPlayer player, Ask ask) {
		if (ask.what.equals("look")) {
			status(player, "");
			return;
		}
		if (!boss(player)) {
			status(player, Commands.ONLY_HOST);
			return;
		}
		MinecraftServer server = player.level().getServer();
		Game game = Game.current();
		Settings settings = Settings.read(ask.settings);
		String wrong = switch (ask.what) {
			case "settings" -> {
				keep(settings);
				if (game != null) {
					game.settings(settings);
				}
				yield null;
			}
			case "start" -> {
				keep(settings);
				List<ServerPlayer> friends = new ArrayList<>();
				for (UUID id : ask.friends) {
					ServerPlayer friend = server.getPlayerList().getPlayer(id);
					if (friend != null && friend != player && !friends.contains(friend)) {
						friends.add(friend);
					}
				}
				yield Game.start(player, friends, settings);
			}
			case "stop", "swap", "continue" -> act(ask.what);
			default -> "Unknown";
		};
		statusToAll(server);
		if (wrong != null) {
			status(player, wrong);
		}
	}

	/** Returns what went wrong, or null. */
	static String act(String what) {
		Game game = Game.current();
		if (game == null) {
			return "No game is going";
		}
		switch (what) {
			case "stop" -> game.stop("Game over!");
			case "swap" -> {
				if (game.frozen()) {
					return "Wait until everyone's back, or go on without them";
				}
				game.swap("Everyone swap!");
			}
			case "continue" -> {
				return game.goOn();
			}
			default -> {
				return "Unknown";
			}
		}
		return null;
	}

	/** What the menu shows, kept for next time. */
	static Settings kept() {
		return Settings.load(OneBrain.settingsFile());
	}

	private static void keep(Settings settings) {
		settings.save(OneBrain.settingsFile());
	}

	static void statusToAll(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			status(player, "");
		}
	}

	private static void status(ServerPlayer player, String said) {
		if (!has(player, Status.TYPE)) {
			return;
		}
		Game game = Game.current();
		Facts facts = new Facts();
		facts.running = game != null;
		facts.frozen = game != null && game.frozen();
		facts.boss = boss(player);
		facts.settings = game != null ? game.settings() : kept();
		facts.said = said;
		facts.awards = Game.awards();
		for (ServerPlayer p : player.level().getServer().getPlayerList().getPlayers()) {
			if (p != player || game != null) {
				facts.people.add(new Person(p.getStringUUID(), p.getPlainTextName(), has(p, State.TYPE), game != null && game.players().contains(p.getUUID())));
			}
		}
		ServerPlayNetworking.send(player, new Status(GSON.toJson(facts)));
	}

	static Component wrong(String what) {
		return Component.literal(what).withStyle(ChatFormatting.RED);
	}

}
