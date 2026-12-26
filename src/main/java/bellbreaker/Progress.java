package bellbreaker;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** How far this world has got, kept with the save. */
final class Progress extends SavedData {
	private static final Codec<Progress> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.INT.optionalFieldOf("found", 0).forGetter(p -> p.found),
		Codec.BOOL.optionalFieldOf("won", false).forGetter(p -> p.won),
		Codec.INT.optionalFieldOf("ticks", 0).forGetter(p -> p.ticks),
		Codec.INT.optionalFieldOf("falls", 0).forGetter(p -> p.falls),
		Codec.INT.optionalFieldOf("stage", 0).forGetter(p -> p.stage),
		Codec.BOOL.optionalFieldOf("arrived", false).forGetter(p -> p.arrived)).apply(i, Progress::new));
	static final SavedDataType<Progress> TYPE = type(Bellbreaker.id("progress"));
	/** Where versions before 2 kept it. */
	private static final SavedDataType<Progress> OLD = type(Identifier.fromNamespaceAndPath("singularity", "progress"));

	private static SavedDataType<Progress> type(Identifier id) {
		return new SavedDataType<>(id, () -> new Progress(0, false, 0, 0, 0, false), CODEC, DataFixTypes.SAVED_DATA_RANDOM_SEQUENCES);
	}

	static Progress load(MinecraftServer server) {
		var storage = server.getDataStorage();
		Progress old = storage.get(TYPE) == null ? storage.get(OLD) : null;
		Progress p = storage.computeIfAbsent(TYPE);
		if (old != null) p.set(old.stage, old.arrived);
		return p;
	}

	/** Even while travelling, odd while a fight is on. Fights start over when the world is reopened. */
	int stage;
	/** The opening has been seen. */
	boolean arrived;

	/** Lost pieces, one bit each. */
	int found;
	/** Somebody has been through the gate. From then on the canyon is quiet and everybody may stay. */
	boolean won;
	int ticks, falls;

	private Progress(int found, boolean won, int ticks, int falls, int stage, boolean arrived) {
		this.found = found;
		this.won = won;
		this.ticks = ticks;
		this.falls = falls;
		this.stage = Math.clamp(stage, 0, 8);
		this.arrived = arrived;
	}

	void set(int stage, boolean arrived) {
		this.stage = stage;
		this.arrived = arrived;
		setDirty();
	}
}
