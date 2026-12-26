package dev.gravity;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** One slot per move. tools/make_assets.py fills them from the voice and audio folders. */
public final class Sounds {
	public static final SoundEvent GRAB = register("grab");
	public static final SoundEvent CATCH = register("catch");
	public static final SoundEvent THROW = register("throw");
	public static final SoundEvent HIT = register("hit");
	public static final SoundEvent SLAM = register("slam");
	public static final SoundEvent PUSH = register("push");
	public static final SoundEvent ZIP = register("zip");
	public static final SoundEvent SURF = register("surf");
	public static final SoundEvent LEVEL_UP = register("level_up");
	public static final SoundEvent BLACK_HOLE = register("black_hole");
	public static final SoundEvent NOVA = register("nova");

	private Sounds() {
	}

	static void init() {
	}

	private static SoundEvent register(final String name) {
		Identifier id = Gravity.id(name);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
	}
}
