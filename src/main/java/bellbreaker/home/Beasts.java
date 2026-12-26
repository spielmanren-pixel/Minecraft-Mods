package bellbreaker.home;

import bellbreaker.Bellbreaker;
import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;

/** What came through the gate, and how tough each is. */
public final class Beasts {
	static final SoundEvent DIRT = sound("block.rooted_dirt.break"), GRAVEL = sound("block.gravel.step"), ROCK = sound("block.stone.break");
	/** Every creature by the name of its model. */
	public static final Map<String, EntityType<? extends Monster>> ALL = new LinkedHashMap<>();

	public static final EntityType<Beast.Crawler> CRAWLER = add("crawler", Beast.Crawler::new, 0.9f, 0.8f, 10, 2, 0.3, 0);
	public static final EntityType<Beast.Burster> BURSTER = add("burster", Beast.Burster::new, 0.8f, 1.1f, 10, 2, 0.29, 0);
	public static final EntityType<Beast.Lobber> LOBBER = add("lobber", Beast.Lobber::new, 1.1f, 2.2f, 18, 3, 0.24, 0.2);
	public static final EntityType<Beast.Shellback> SHELLBACK = add("shellback", Beast.Shellback::new, 1.3f, 1.5f, 30, 5, 0.24, 0.7);
	public static final EntityType<Beast.Kite> KITE = add("kite", Beast.Kite::new, 1.0f, 0.6f, 10, 4, 0.3, 0);
	public static final EntityType<Beast.Delver> DELVER = add("delver", Beast.Delver::new, 0.9f, 1.7f, 22, 5, 0.25, 0.4);
	public static final EntityType<Beast.Bull> BULL = add("bull", Beast.Bull::new, 2.3f, 2.7f, 110, 9, 0.25, 1);
	public static final EntityType<Bellwether> BELLWETHER = add("bellwether", Bellwether::new, 3.6f, 8.4f, 260, 10, 0.25, 1);
	public static final EntityType<Stone> STONE = register("stone", EntityType.Builder.<Stone>of(Stone::new, MobCategory.MISC).sized(0.5f, 0.5f).clientTrackingRange(6).updateInterval(5));

	private Beasts() {}

	private static SoundEvent sound(String name) {
		return SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace(name));
	}

	private static <T extends Entity> EntityType<T> register(String name, EntityType.Builder<T> b) {
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, Bellbreaker.id(name));
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, b.build(key));
	}

	private static <T extends Monster> EntityType<T> add(String name, EntityType.EntityFactory<T> f, float width, float height, double health, double damage, double speed, double steady) {
		EntityType<T> t = register(name, EntityType.Builder.of(f, MobCategory.MONSTER).sized(width, height).clientTrackingRange(height > 5 ? 12 : 8).notInPeaceful());
		FabricDefaultAttributeRegistry.register(t, Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, health).add(Attributes.ATTACK_DAMAGE, damage).add(Attributes.MOVEMENT_SPEED, speed)
			.add(Attributes.KNOCKBACK_RESISTANCE, steady).add(Attributes.FOLLOW_RANGE, 48).add(Attributes.STEP_HEIGHT, height > 5 ? 3 : 1.1));
		ALL.put(name, t);
		return t;
	}

	public static void init() {}
}
