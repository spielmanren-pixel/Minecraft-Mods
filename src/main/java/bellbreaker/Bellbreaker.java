package bellbreaker;

import bellbreaker.home.Homecoming;
import java.util.Optional;
import net.fabricmc.api.ModInitializer;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.phys.Vec3;

public final class Bellbreaker implements ModInitializer {
	public static final String ID = "bellbreaker";
	public static final ResourceKey<DimensionType> CANYON = ResourceKey.create(Registries.DIMENSION_TYPE, id("canyon"));
	/** The canyon as a place of its own, next to an ordinary Overworld. Before version 2.1 it was the Overworld. */
	public static final ResourceKey<Level> CANYON_LEVEL = ResourceKey.create(Registries.DIMENSION, id("canyon"));
	/** What the canyon was called in worlds made before version 2. They still open. */
	private static final ResourceKey<DimensionType> OLD_CANYON = ResourceKey.create(Registries.DIMENSION_TYPE, Identifier.fromNamespaceAndPath("singularity", "canyon"));
	public static final ResourceKey<WorldPreset> PRESET = ResourceKey.create(Registries.WORLD_PRESET, id("bellbreaker"));

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(ID, path);
	}

	public static boolean isCanyon(Level level) {
		return level != null && isCanyon(level.dimensionTypeRegistration());
	}

	public static boolean isCanyon(net.minecraft.core.Holder<DimensionType> type) {
		return type.is(CANYON) || type.is(OLD_CANYON);
	}

	/** Where the vanilla body waits until the game itself takes over. */
	public static ServerPlayer.SavedPosition canyonStart() {
		return new ServerPlayer.SavedPosition(Optional.of(CANYON_LEVEL), Optional.of(new Vec3(0, 120, 0)), Optional.empty());
	}

	@Override
	public void onInitialize() {
		Net.register();
		SharedWorld.register();
		Homecoming.register();
	}
}
