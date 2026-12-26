package dev.gravity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Picks targets near the crosshair. The client uses the same rules, so the marker shows what a throw will go for. */
public final class Aim {
	public static final double REACH = 64.0;
	public static final double CONE = 0.09;

	private Aim() {
	}

	private record Candidate(LivingEntity entity, double angle) {
	}

	public static @Nullable LivingEntity best(final Player player, final double reach, final double cone, final Predicate<LivingEntity> allowed) {
		List<LivingEntity> all = all(player, reach, cone, allowed);
		return all.isEmpty() ? null : all.getFirst();
	}

	/** Everything visible within the cone, closest to the crosshair first. */
	public static List<LivingEntity> all(final Player player, final double reach, final double cone, final Predicate<LivingEntity> allowed) {
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getLookAngle();
		List<Candidate> found = new ArrayList<>();
		for (LivingEntity entity : player.level().getEntitiesOfClass(
			LivingEntity.class, player.getBoundingBox().expandTowards(look.scale(reach)).inflate(4.0 + reach * Math.sin(Math.min(cone, 1.0)) * 0.7), e -> e != player && allowed.test(e)
		)) {
			Vec3 to = entity.getBoundingBox().getCenter().subtract(eye);
			double distance = to.length();
			double angle = Math.acos(Math.clamp(to.dot(look) / Math.max(0.01, distance), -1.0, 1.0));
			if (distance < reach && angle < cone + Math.atan2(entity.getBbWidth() * 0.5, distance) && player.hasLineOfSight(entity)) {
				found.add(new Candidate(entity, angle));
			}
		}

		found.sort(Comparator.comparingDouble(Candidate::angle));
		return found.stream().map(Candidate::entity).toList();
	}
}
