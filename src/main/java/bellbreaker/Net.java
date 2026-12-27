package bellbreaker;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Everything that crosses the wire. */
public final class Net {
	private Net() {}

	private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String path) {
		return new CustomPacketPayload.Type<>(Bellbreaker.id(path));
	}

	/**
	 * Sent on join, on change, and once a second to keep clocks aligned. Times are seconds; negative means "not started".
	 * stageAt is when the stage began, so that everybody sees its scene at the same moment. found has a bit for each lost piece.
	 */
	public record Sync(float clock, int stage, float stageAt, float finale, float slowUntil, int found, boolean won, int seconds, int falls) implements CustomPacketPayload {
		public static final Type<Sync> TYPE = Net.type("sync");
		public static final StreamCodec<FriendlyByteBuf, Sync> CODEC = StreamCodec.of(
			(b, s) -> b.writeFloat(s.clock).writeByte(s.stage).writeFloat(s.stageAt).writeFloat(s.finale).writeFloat(s.slowUntil).writeShort(s.found).writeBoolean(s.won).writeInt(s.seconds).writeInt(s.falls),
			b -> new Sync(b.readFloat(), b.readByte(), b.readFloat(), b.readFloat(), b.readFloat(), b.readShort(), b.readBoolean(), b.readInt(), b.readInt()));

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

	public record FoeState(int id, int kind, int state, float x, float y, float z, float yaw) {}

	/** One player's health. down counts seconds until they are back on their feet, soul goes from 0 to 100. */
	public record Life(int player, int health, float down, int soul) {}

	/** The walker. feet holds xyz for six feet; sacs is a bit per leg. */
	/** legs is how many swellings have to burst this round, whole what the belly can take, grace the health everybody has been given on top. */
	public record Boss(int state, float x, float y, float z, float yaw, int phase, int sacs, int core, int legs, int whole, int grace, float[] feet) {}

	/** Everything alive, ten times a second. wave of waves is how far a fight has come (0 of 0 outside one), queued how many are still on their way. */
	public record Creatures(List<FoeState> foes, List<Life> lives, Boss boss, int wave, int waves, int queued) implements CustomPacketPayload {
		public static final Type<Creatures> TYPE = Net.type("creatures");
		public static final StreamCodec<FriendlyByteBuf, Creatures> CODEC = StreamCodec.of((b, c) -> {
			b.writeVarInt(c.foes.size());
			for (FoeState f : c.foes) {
				b.writeVarInt(f.id);
				b.writeByte(f.kind).writeByte(f.state).writeFloat(f.x).writeFloat(f.y).writeFloat(f.z).writeFloat(f.yaw);
			}
			b.writeVarInt(c.lives.size());
			for (Life l : c.lives) {
				b.writeVarInt(l.player);
				b.writeByte(l.health).writeFloat(l.down).writeByte(l.soul);
			}
			b.writeByte(c.wave).writeByte(c.waves).writeShort(c.queued);
			b.writeBoolean(c.boss != null);
			if (c.boss == null) return;
			Boss o = c.boss;
			b.writeByte(o.state).writeFloat(o.x).writeFloat(o.y).writeFloat(o.z).writeFloat(o.yaw).writeByte(o.phase).writeByte(o.sacs).writeByte(o.core).writeByte(o.legs).writeByte(o.whole).writeByte(o.grace);
			for (int i = 0; i < 18; i++) b.writeFloat(o.feet[i]);
		}, b -> {
			List<FoeState> foes = new ArrayList<>();
			for (int n = Math.min(b.readVarInt(), 256); n > 0; n--) {
				foes.add(new FoeState(b.readVarInt(), b.readByte(), b.readByte(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat()));
			}
			List<Life> lives = new ArrayList<>();
			for (int n = Math.min(b.readVarInt(), 256); n > 0; n--) lives.add(new Life(b.readVarInt(), b.readByte(), b.readFloat(), b.readByte()));
			int wave = b.readByte(), waves = b.readByte(), queued = b.readShort();
			if (!b.readBoolean()) return new Creatures(foes, lives, null, wave, waves, queued);
			int state = b.readByte();
			float x = b.readFloat(), y = b.readFloat(), z = b.readFloat(), yaw = b.readFloat();
			int phase = b.readByte(), sacs = b.readByte(), core = b.readByte(), legs = b.readByte(), whole = b.readByte(), grace = b.readByte();
			float[] feet = new float[18];
			for (int i = 0; i < 18; i++) feet[i] = b.readFloat();
			return new Creatures(foes, lives, new Boss(state, x, y, z, yaw, phase, sacs, core, legs, whole, grace, feet), wave, waves, queued);
		});

		@Override
		public Type<Creatures> type() {
			return TYPE;
		}
	}

	/** Something that happened. a..f are usually a position and a direction. */
	public record Act(int player, int kind, int target, float a, float b, float c, float d, float e, float f) implements CustomPacketPayload {
		public static final int READY = 0, GRAB = 2, THROW = 3, REST = 4, HOLE = 5, SLOW = 6, SLAM = 7, BELL = 8, DASH = 9, GATE = 10, LEAVE = 11;
		/** From whoever threw the stone, and from whoever got hurt. For SAC, target 6 is the belly. */
		public static final int HIT = 12, SAC = 13, HURT = 14;
		/** Only ever sent by the server. */
		public static final int KILLED = 15, SPIT = 16, STOMP = 17, RETURN = 18, BURST = 19, BLAST = 20, DROP = 22, ROAR = 24;
		/** Touching a lost piece. */
		public static final int FIND = 21;
		/** Souls spent on closing a wound. */
		public static final int HEAL = 23;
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

	/** How far from its bell a fight lets people go. */
	public static final int FREE = 44;

	/** At home: what kind of fight a player is in, how hard the bell pulls at somebody who tries to leave it, and where that bell is. */
	public record Mood(int what, float pull, float x, float y, float z) implements CustomPacketPayload {
		public static final Type<Mood> TYPE = Net.type("mood");
		public static final StreamCodec<FriendlyByteBuf, Mood> CODEC = StreamCodec.of((b, m) -> b.writeByte(m.what).writeFloat(m.pull).writeFloat(m.x).writeFloat(m.y).writeFloat(m.z), b -> new Mood(b.readByte(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat()));

		@Override
		public Type<Mood> type() {
			return TYPE;
		}
	}

	static void register() {
		PayloadTypeRegistry.clientboundPlay().register(Mood.TYPE, Mood.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Sync.TYPE, Sync.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Pose.TYPE, Pose.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Act.TYPE, Act.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Creatures.TYPE, Creatures.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Pose.TYPE, Pose.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Act.TYPE, Act.CODEC);
	}
}
