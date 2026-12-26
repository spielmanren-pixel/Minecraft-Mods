package bellbreaker;

import net.fabricmc.api.ModInitializer;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.presets.WorldPreset;

public final class Bellbreaker implements ModInitializer {
	public static final String ID = "bellbreaker";
	public static final ResourceKey<DimensionType> CANYON = ResourceKey.create(Registries.DIMENSION_TYPE, id("canyon"));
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

	@Override
	public void onInitialize() {
		Net.register();
		SharedWorld.register();
	}
}
