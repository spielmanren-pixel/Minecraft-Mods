package dev.onebrain;

import net.minecraft.network.protocol.game.ClientboundPlayerRotationPacket;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.Mth;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Turns the view of friends without the mod. The game runs at 20 steps a second, which looks choppy when somebody else is
 * turning your head, so this fills in the steps between at about 60 a second.
 */
final class LookFeed {
	private static final long TICK = 50_000_000L;
	private static ScheduledExecutorService timer;

	private final ServerGamePacketListenerImpl connection;
	private volatile Turn turn;
	private volatile float seenYaw;
	private volatile float seenPitch;
	private float sentYaw = Float.NaN;
	private float sentPitch;

	private record Turn(float fromYaw, float fromPitch, float yaw, float pitch, long at) {
	}

	LookFeed(ServerGamePacketListenerImpl connection) {
		this.connection = connection;
	}

	/** Called every tick with where the head points, and where this friend's game says it's pointing. */
	void aim(float yaw, float pitch, float seenYaw, float seenPitch) {
		Turn last = turn;
		this.seenYaw = seenYaw;
		this.seenPitch = seenPitch;
		turn = last == null ? new Turn(yaw, pitch, yaw, pitch, System.nanoTime()) : new Turn(last.yaw, last.pitch, yaw, pitch, System.nanoTime());
	}

	/** This friend is the head, or gone. */
	void rest() {
		turn = null;
	}

	private void step() {
		Turn t = turn;
		if (t == null) {
			sentYaw = Float.NaN;
			return;
		}
		float part = Math.min(1, (System.nanoTime() - t.at) / (float) TICK);
		float yaw = Mth.rotLerp(part, t.fromYaw, t.yaw);
		float pitch = Mth.lerp(part, t.fromPitch, t.pitch);
		boolean moved = Float.isNaN(sentYaw) || Math.abs(Mth.wrapDegrees(yaw - sentYaw)) > 0.02F || Math.abs(pitch - sentPitch) > 0.02F;
		boolean strayed = Math.abs(Mth.wrapDegrees(yaw - seenYaw)) > 0.5F || Math.abs(pitch - seenPitch) > 0.5F;
		if (moved || strayed) {
			sentYaw = yaw;
			sentPitch = pitch;
			connection.send(new ClientboundPlayerRotationPacket(yaw, false, pitch, false));
		}
	}

	static void start(Game game) {
		end();
		timer = Executors.newSingleThreadScheduledExecutor(r -> {
			Thread thread = new Thread(r, "One Brain view");
			thread.setDaemon(true);
			return thread;
		});
		timer.scheduleAtFixedRate(() -> {
			try {
				for (Rider rider : game.riders.values()) {
					rider.look.step();
				}
			} catch (RuntimeException e) {
				OneBrain.LOG.warn("Could not turn someone's view", e);
			}
		}, 16, 16, TimeUnit.MILLISECONDS);
	}

	static void end() {
		if (timer != null) {
			timer.shutdownNow();
			timer = null;
		}
	}
}
