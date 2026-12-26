package singularity;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Everything that crosses the wire. */
public final class Net {
	private Net() {}

	private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String path) {
		return new CustomPacketPayload.Type<>(Singularity.id(path));
	}

	/** Shared state, sent on join, on change, and once a second to keep clocks aligned. Times are seconds; negative means "not started". */
	public record Sync(float clock, int monoliths, float finale, float slowUntil) implements CustomPacketPayload {
		public static final Type<Sync> TYPE = Net.type("sync");
		public static final StreamCodec<FriendlyByteBuf, Sync> CODEC = StreamCodec.of(
			(b, s) -> b.writeFloat(s.clock).writeByte(s.monoliths).writeFloat(s.finale).writeFloat(s.slowUntil),
			b -> new Sync(b.readFloat(), b.readByte(), b.readFloat(), b.readFloat()));

		@Override
		public Type<Sync> type() {
			return TYPE;
		}
	}

	/** Where a figure is and what it is doing. The server fills in who. */
	public record Pose(int player, float x, float y, float z, float vx, float vy, float vz, float yaw, float aimYaw, float aimPitch, int flags)
		implements CustomPacketPayload {
		public static final int GROUNDED = 1, HOLDING = 2, GLIDING = 4, DASHING = 8, SLAMMING = 16;
		public static final Type<Pose> TYPE = Net.type("pose");
		public static final StreamCodec<FriendlyByteBuf, Pose> CODEC = StreamCodec.of((b, p) -> {
			b.writeVarInt(p.player);
			b.writeFloat(p.x).writeFloat(p.y).writeFloat(p.z).writeFloat(p.vx).writeFloat(p.vy).writeFloat(p.vz);
			b.writeFloat(p.yaw).writeFloat(p.aimYaw).writeFloat(p.aimPitch).writeByte(p.flags);
		}, b -> new Pose(b.readVarInt(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(),
			b.readFloat(), b.readFloat(), b.readFloat(), b.readByte()));

		@Override
		public Type<Pose> type() {
			return TYPE;
		}

		public boolean valid() {
			return Float.isFinite(x + y + z + vx + vy + vz + yaw + aimYaw + aimPitch) && Math.abs(x) < 2000 && Math.abs(y) < 4000 && Math.abs(z) < 2000;
		}
	}

	/** Something a player did. a..f are a position and a direction, meaning depends on the kind. */
	public record Act(int player, int kind, int target, float a, float b, float c, float d, float e, float f) implements CustomPacketPayload {
		public static final int READY = 0, TEAR = 1, GRAB = 2, THROW = 3, REST = 4, HOLE = 5, SLOW = 6, SLAM = 7, MONOLITH = 8, DASH = 9, GATE = 10, LEAVE = 11;
		public static final Type<Act> TYPE = Net.type("act");
		public static final StreamCodec<FriendlyByteBuf, Act> CODEC = StreamCodec.of((b, p) -> {
			b.writeVarInt(p.player);
			b.writeByte(p.kind);
			b.writeVarInt(p.target);
			b.writeFloat(p.a).writeFloat(p.b).writeFloat(p.c).writeFloat(p.d).writeFloat(p.e).writeFloat(p.f);
		}, b -> new Act(b.readVarInt(), b.readByte(), b.readVarInt(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat()));

		@Override
		public Type<Act> type() {
			return TYPE;
		}

		public Act from(int id) {
			return new Act(id, kind, target, a, b, c, d, e, f);
		}

		public boolean valid() {
			return Float.isFinite(a + b + c + d + e + f) && target >= 0 && target < 4096;
		}
	}

	static void register() {
		PayloadTypeRegistry.clientboundPlay().register(Sync.TYPE, Sync.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Pose.TYPE, Pose.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Act.TYPE, Act.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Pose.TYPE, Pose.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Act.TYPE, Act.CODEC);
	}
}
