package singularity.client.game;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import org.joml.Vector3f;
import singularity.Singularity;

/** Sounds, placed in our world by hand because the game's own listener does not follow our camera. */
public final class Audio {
	private static final class Bed extends AbstractTickableSoundInstance {
		float target, rate;

		Bed(String name, SoundSource source, boolean loop) {
			super(SoundEvent.createVariableRangeEvent(Singularity.id(name)), source, SoundInstance.createUnseededRandom());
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

	private final Map<String, Bed> beds = new HashMap<>();

	/** Fades a loop or a long cue toward a level. */
	public void bed(String name, float level, boolean loop, float rate) {
		Bed b = beds.get(name);
		var manager = Minecraft.getInstance().getSoundManager();
		if (b == null || (loop && (b.isStopped() || !manager.isActive(b)) && level > 0 && (b.isStopped() || b.target > 0))) {
			if (level <= 0) return;
			b = new Bed(name, loop ? SoundSource.AMBIENT : SoundSource.MUSIC, loop);
			beds.put(name, b);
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
		Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(Singularity.id(name), SoundSource.PLAYERS, Math.min(volume, 1), pitch,
			SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true));
	}

	public void at(String name, Vector3f where, Vector3f ear, float volume, float pitch, float reach) {
		float d = where.distance(ear);
		once(name, volume / (1 + d * d / (reach * reach)), pitch);
	}

	public void stop() {
		beds.values().forEach(b -> Minecraft.getInstance().getSoundManager().stop(b));
		beds.clear();
	}
}
