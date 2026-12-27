package bellbreaker.client.game;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import org.joml.Vector3f;
import bellbreaker.Bellbreaker;

/** Sounds, placed in our world by hand because the game's own listener does not follow our camera. */
public final class Audio {
	private static final class Bed extends AbstractTickableSoundInstance {
		float target, rate;

		Bed(String name, SoundSource source, boolean loop) {
			super(SoundEvent.createVariableRangeEvent(Bellbreaker.id(name)), source, SoundInstance.createUnseededRandom());
			looping = loop;
			delay = 0;
			volume = 0.001f;
			relative = true;
			attenuation = Attenuation.NONE;
		}

		@Override
		public boolean canStartSilent() {
			return true;
		}

		@Override
		public void tick() {
			volume += (target - volume) * rate;
			if (target == 0 && volume < 0.004f) stop();
		}
	}

	/** A sound belonging to a scene. It fades out if the scene is skipped. */
	private static final class Cue extends AbstractTickableSoundInstance {
		boolean cut;

		Cue(String name, float level, float speed) {
			super(SoundEvent.createVariableRangeEvent(Bellbreaker.id(name)), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
			volume = level;
			pitch = speed;
			relative = true;
			attenuation = Attenuation.NONE;
		}

		@Override
		public void tick() {
			if (!cut) return;
			volume *= 0.7f;
			if (volume < 0.01f) stop();
		}
	}

	/** Tests print what plays and when. */
	private static final boolean LOG = System.getProperty("bellbreaker.step") != null;

	private static final Map<String, Long> LOGGED = new HashMap<>();

	private static void log(String kind, String name, float volume) {
		if (!LOG) return;
		// Without a sound device tracks are started over and over: once every few seconds is enough.
		if (kind.equals("track")) {
			Long was = LOGGED.put(name, System.nanoTime());
			if (was != null && System.nanoTime() - was < 2_000_000_000L) return;
		}
		if (LOG && Game.drawEvery == 1) System.out.printf("[sound] %s %s %.2f at %.1f%n", kind, name, volume, Game.get() == null ? -1 : Game.get().clock);
	}

	private final java.util.List<Cue> cues = new java.util.ArrayList<>();

	/** How many scene sounds have been started, for tests. */
	public int cuesPlayed;

	public void cue(String name, float volume, float pitch) {
		cuesPlayed++;
		log("scene", name, volume);
		Cue c = new Cue(name, Math.min(volume, 1), pitch);
		cues.removeIf(AbstractTickableSoundInstance::isStopped);
		cues.add(c);
		Minecraft.getInstance().getSoundManager().play(c);
	}

	/** Ends whatever the current scene is still playing. */
	public void cut() {
		cues.forEach(c -> c.cut = true);
		cues.clear();
	}

	private final Map<String, Bed> beds = new HashMap<>();

	/** Fades a loop or a long cue toward a level. */
	public void bed(String name, float level, boolean loop, float rate) {
		Bed b = beds.get(name);
		var manager = Minecraft.getInstance().getSoundManager();
		if (b == null || (loop && (b.isStopped() || !manager.isActive(b)) && level > 0 && (b.isStopped() || b.target > 0))) {
			if (level <= 0) return;
			b = new Bed(name, loop ? SoundSource.AMBIENT : SoundSource.MUSIC, loop);
			beds.put(name, b);
			log("track", name, level);
			b.target = level;
			b.rate = rate;
			if (!loop) b.tick();
			manager.play(b);
		}
		b.target = level;
		b.rate = rate;
	}

	public void once(String name, float volume, float pitch) {
		if (volume < 0.02f) return;
		log("play", name, volume);
		Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(Bellbreaker.id(name), SoundSource.PLAYERS, Math.min(volume, 1), pitch,
			SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true));
	}

	public void at(String name, Vector3f where, Vector3f ear, float volume, float pitch, float reach) {
		float d = where.distance(ear);
		once(name, volume / (1 + d * d / (reach * reach)), pitch);
	}

	public void stop() {
		cut();
		beds.values().forEach(b -> Minecraft.getInstance().getSoundManager().stop(b));
		beds.clear();
	}
}
