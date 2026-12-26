package singularity;

import net.fabricmc.api.ModInitializer;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.presets.WorldPreset;

public final class Singularity implements ModInitializer {
	public static final String ID = "singularity";
	public static final ResourceKey<DimensionType> CANYON = ResourceKey.create(Registries.DIMENSION_TYPE, id("canyon"));
	public static final ResourceKey<WorldPreset> PRESET = ResourceKey.create(Registries.WORLD_PRESET, id("singularity"));

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(ID, path);
	}

	public static boolean isCanyon(Level level) {
		return level != null && level.dimensionTypeRegistration().is(CANYON);
	}

	@Override
	public void onInitialize() {
		Net.register();
		SharedWorld.register();
	}
}
