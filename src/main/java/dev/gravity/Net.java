package dev.gravity;

import java.util.function.Function;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.codec.StreamMemberEncoder;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Packets. Buttons go up; the HUD and one-off effects come down, so effects are drawn as cheap geometry by each client. */
public final class Net {
	private static final double EFFECT_RANGE = 72.0;

	private Net() {
	}

	public enum Button {
		THROW, THROW_ALL, STANCE, SURF, SINGULARITY
	}

	public enum Effect {
		/** A ring racing along the ground, with camera shake. */
		SHOCKWAVE,
		/** A cone-shaped push from someone's hand. */
		PULSE,
		/** A star of light where something was hit. */
		SPARK,
		/** The hit marker on the attacker's crosshair. */
		HIT_MARKER
	}

	public record Press(int button) implements CustomPacketPayload {
		public static final Type<Press> TYPE = new Type<>(Gravity.id("press"));
		private static final StreamCodec<RegistryFriendlyByteBuf, Press> CODEC = codec((p, buf) -> buf.writeVarInt(p.button), buf -> new Press(buf.readVarInt()));

		@Override
		public Type<Press> type() {
			return TYPE;
		}
	}

	public record Hud(int stance, int held, int slots, int energy, int charge, int level, int progress, int heat) implements CustomPacketPayload {
		public static final Type<Hud> TYPE = new Type<>(Gravity.id("hud"));
		private static final StreamCodec<RegistryFriendlyByteBuf, Hud> CODEC = codec((p, buf) -> {
			for (int value : new int[]{p.stance, p.held, p.slots, p.energy, p.charge, p.level, p.progress, p.heat}) {
				buf.writeVarInt(value);
			}
		}, buf -> new Hud(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));

		@Override
		public Type<Hud> type() {
			return TYPE;
		}
	}

	public record Popup(String key, int count, int color) implements CustomPacketPayload {
		public static final Type<Popup> TYPE = new Type<>(Gravity.id("popup"));
		private static final StreamCodec<RegistryFriendlyByteBuf, Popup> CODEC = codec((p, buf) -> {
			buf.writeUtf(p.key);
			buf.writeVarInt(p.count);
			buf.writeInt(p.color);
		}, buf -> new Popup(buf.readUtf(), buf.readVarInt(), buf.readInt()));

		@Override
		public Type<Popup> type() {
			return TYPE;
		}
	}

	public record Fx(int effect, Vec3 pos, Vec3 direction, float size, int color) implements CustomPacketPayload {
		public static final Type<Fx> TYPE = new Type<>(Gravity.id("fx"));
		private static final StreamCodec<RegistryFriendlyByteBuf, Fx> CODEC = codec((p, buf) -> {
			buf.writeVarInt(p.effect);
			writeVec(buf, p.pos);
			writeVec(buf, p.direction);
			buf.writeFloat(p.size);
			buf.writeInt(p.color);
		}, buf -> new Fx(buf.readVarInt(), readVec(buf), readVec(buf), buf.readFloat(), buf.readInt()));

		@Override
		public Type<Fx> type() {
			return TYPE;
		}
	}

	private static void writeVec(final RegistryFriendlyByteBuf buf, final Vec3 vec) {
		buf.writeDouble(vec.x);
		buf.writeDouble(vec.y);
		buf.writeDouble(vec.z);
	}

	private static Vec3 readVec(final RegistryFriendlyByteBuf buf) {
		return new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
	}

	private static <T extends CustomPacketPayload> StreamCodec<RegistryFriendlyByteBuf, T> codec(
		final StreamMemberEncoder<RegistryFriendlyByteBuf, T> write, final Function<RegistryFriendlyByteBuf, T> read
	) {
		return StreamCodec.ofMember(write, read::apply);
	}

	static void init() {
		PayloadTypeRegistry.serverboundPlay().register(Press.TYPE, Press.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Hud.TYPE, Hud.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Popup.TYPE, Popup.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Fx.TYPE, Fx.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Press.TYPE, (press, context) -> {
			if (press.button >= 0 && press.button < Button.values().length) {
				Telekinesis.of(context.player()).press(context.player(), Button.values()[press.button]);
			}
		});
	}

	static void send(final ServerPlayer player, final CustomPacketPayload payload) {
		if (ServerPlayNetworking.canSend(player, payload.type())) {
			ServerPlayNetworking.send(player, payload);
		}
	}

	public static void effect(final ServerLevel level, final Effect effect, final Vec3 pos, final Vec3 direction, final float size, final int color) {
		Fx payload = new Fx(effect.ordinal(), pos, direction, size, color);
		for (ServerPlayer player : level.players()) {
			if (player.distanceToSqr(pos) < EFFECT_RANGE * EFFECT_RANGE) {
				send(player, payload);
			}
		}
	}

	public static void effect(final ServerLevel level, final Effect effect, final Vec3 pos, final float size, final int color) {
		effect(level, effect, pos, Vec3.ZERO, size, color);
	}
}
