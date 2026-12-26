package bellbreaker.home;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import bellbreaker.Bellbreaker;

/** How far the block world is with what followed everybody home. Kept with the save. */
public final class Chapter extends SavedData {
	private static final Codec<Chapter> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.BOOL.optionalFieldOf("begun", false).forGetter(c -> c.begun),
		Codec.INT.optionalFieldOf("won", 0).forGetter(c -> c.won),
		Codec.BOOL.optionalFieldOf("over", false).forGetter(c -> c.over),
		BlockPos.CODEC.listOf().optionalFieldOf("bells", List.of()).forGetter(c -> c.bells),
		Codec.STRING.listOf().optionalFieldOf("home", List.of()).forGetter(c -> c.home)).apply(i, Chapter::new));
	static final SavedDataType<Chapter> TYPE = new SavedDataType<>(Bellbreaker.id("home"), () -> new Chapter(false, 0, false, List.of(), List.of()), CODEC, DataFixTypes.SAVED_DATA_RANDOM_SEQUENCES);

	/** Somebody has come through the gate. */
	public boolean begun;
	/** Bells won so far, always in order. */
	public int won;
	/** The Bellwether is dead. */
	public boolean over;
	/** Where the three bells hang, once that is decided. */
	public final List<BlockPos> bells;
	/** Players who have arrived. */
	final List<String> home;

	private Chapter(boolean begun, int won, boolean over, List<BlockPos> bells, List<String> home) {
		this.begun = begun;
		this.won = won;
		this.over = over;
		this.bells = new ArrayList<>(bells);
		this.home = new ArrayList<>(home);
	}
}
