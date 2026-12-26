package singularity;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** How far this world has got, kept with the save. */
final class Progress extends SavedData {
	private static final Codec<Progress> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.INT.optionalFieldOf("stage", 0).forGetter(p -> p.stage),
		Codec.BOOL.optionalFieldOf("arrived", false).forGetter(p -> p.arrived)).apply(i, Progress::new));
	static final SavedDataType<Progress> TYPE = new SavedDataType<>(Singularity.id("progress"), () -> new Progress(0, false), CODEC, DataFixTypes.SAVED_DATA_RANDOM_SEQUENCES);

	/** Even while travelling, odd while a fight is on. Fights start over when the world is reopened. */
	int stage;
	/** The opening has been seen. */
	boolean arrived;

	private Progress(int stage, boolean arrived) {
		this.stage = Math.clamp(stage, 0, 8);
		this.arrived = arrived;
	}

	void set(int stage, boolean arrived) {
		this.stage = stage;
		this.arrived = arrived;
		setDirty();
	}
}
