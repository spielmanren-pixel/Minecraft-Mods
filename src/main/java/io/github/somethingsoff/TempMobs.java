package io.github.somethingsoff;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Real mobs for level 5. They carry a tag, and anything with the tag is removed after a bit over a minute.
 * That still holds if the world was closed with some left in it.
 */
public final class TempMobs {
	private static final String TAG = "somethingsoff_temp";
	private static final int LIFE = 1600;
	private static final int MOST = 90;
	private static final Map<Entity, Integer> LEFT = new IdentityHashMap<>();

	private TempMobs() {
	}

	private static final List<Entity> TRIED = new ArrayList<>();

	static void trying() {
		TRIED.clear();
	}

	static void takeBack() {
		TRIED.forEach(Entity::discard);
		TRIED.clear();
	}

	static void register() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity.entityTags().contains(TAG)) {
				LEFT.put(entity, LIFE);
			}
		});
		ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> LEFT.remove(entity));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			List<Entity> over = new ArrayList<>();
			LEFT.replaceAll((e, left) -> {
				if (left <= 1) {
					over.add(e);
				}
				return left - 1;
			});
			over.forEach(Entity::discard);
		});
	}

	public static <T extends Entity> T spawn(ServerLevel level, EntityType<T> type, Vec3 at, Consumer<T> setup) {
		if (LEFT.size() >= MOST) {
			return null;
		}
		T e = type.create(level, EntitySpawnReason.COMMAND);
		if (e == null) {
			return null;
		}
		e.snapTo(at.x, at.y, at.z, level.getRandom().nextFloat() * 360, 0);
		e.addTag(TAG);
		e.setPermanentlyInvulnerable(true);
		if (e instanceof Mob mob) {
			mob.setCanPickUpLoot(false);
		}
		setup.accept(e);
		level.addFreshEntity(e);
		Director.note(TRIED, e);
		return e;
	}

	/** Something a prank brought along. */
	static boolean is(Entity e) {
		return e != null && e.entityTags().contains(TAG);
	}

	public static void removeAll() {
		List.copyOf(LEFT.keySet()).forEach(Entity::discard);
	}

	public static int count() {
		return LEFT.size();
	}
}
