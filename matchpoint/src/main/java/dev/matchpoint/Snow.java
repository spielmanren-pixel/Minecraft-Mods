package dev.matchpoint;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * In the break between two rounds there's nothing to lose, so every swing throws a snowball. They only push a little,
 * and nobody gets an item for it, so nothing is left in anyone's bag.
 */
final class Snow {
	/** Ticks between two of them, and how many hits it takes to be named at the end. */
	private static final int APART = 5, NAMED = 3;

	private final Game game;
	/** Thrown, and not landed yet. */
	private final Set<UUID> flying = new HashSet<>();
	/** Who's in it already. */
	private final Set<UUID> joined = new HashSet<>();
	private final Map<UUID, Integer> last = new HashMap<>(), hits = new HashMap<>();

	Snow(Game game) {
		this.game = game;
	}

	/** Not in the small arenas, where the floor may be gone by now, or on islands over nothing. */
	private boolean on() {
		return game.settings.breakSnow && game.settings.goal.arena == null && game.settings.goal != Settings.Goal.RISING && game.phase() == Phase.ENDED && game.isBetweenRounds() && !game.replaying();
	}

	/** Nothing hurts whoever is in it. */
	boolean protects(ServerPlayer p) {
		return on() && game.contestants.containsKey(p.getUUID());
	}

	/** Whoever was out is back on the ground for it, so it isn't only for the winner. */
	void tick() {
		if (!on() || game.breakLeft() % 5 != 0) return;
		for (Contestant c : game.contestants.values()) {
			ServerPlayer p = game.player(c);
			if (p == null || !p.isAlive() || !joined.add(c.id)) continue;
			if (p.isSpectator() && c.spot != null) {
				p.setCamera(p);
				game.moveTo(p, c.spot, c.yaw);
				p.setGameMode(GameType.ADVENTURE);
			}
			game.flash(p, Component.literal("Snowball fight! Every swing throws one").withStyle(ChatFormatting.AQUA));
		}
	}

	/** Someone swings their arm. At a block that means something else. */
	void swing(ServerPlayer p) {
		if (!on() || p.isSpectator() || !p.isAlive() || game.blocks(p, Limit.FIGHT) || p.pick(4.5, 1, false).getType() != HitResult.Type.MISS) return;
		int now = game.server.getTickCount();
		if (now - last.getOrDefault(p.getUUID(), -100) < APART) return;
		last.put(p.getUUID(), now);
		ServerLevel level = p.level();
		Snowball ball = new Snowball(level, p, new ItemStack(Items.SNOWBALL));
		ball.setDeltaMovement(p.getLookAngle().scale(1.5));
		level.addFreshEntity(ball);
		flying.add(ball.getUUID());
		level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, 0.5f, 0.6f);
	}

	/** One of them lands. */
	void lands(Projectile what, HitResult hit) {
		if (!flying.remove(what.getUUID()) || !(hit instanceof EntityHitResult e) || !(e.getEntity() instanceof ServerPlayer victim) || !(what.getOwner() instanceof ServerPlayer by) || by == victim || victim.isSpectator()) return;
		Vec3 way = what.getDeltaMovement().multiply(1, 0, 1).normalize();
		Play.push(victim, way.x * 0.3, 0.2, way.z * 0.3);
		victim.level().sendParticles(ParticleTypes.SNOWFLAKE, victim.getX(), victim.getEyeY(), victim.getZ(), 12, 0.25, 0.25, 0.25, 0.1);
		int all = hits.merge(by.getUUID(), 1, Integer::sum);
		game.flash(by, Component.literal("Got " + victim.getPlainTextName() + "!" + (all > 1 ? "  " + all + " hits" : "")).withStyle(ChatFormatting.AQUA));
		game.flash(victim, Component.literal(by.getPlainTextName() + " got you with a snowball").withStyle(ChatFormatting.GRAY));
		Game.soundFor(by, SoundEvents.ARROW_HIT_PLAYER, 1.4f);
		Game.soundFor(victim, SoundEvents.SNOWBALL_THROW, 1.6f);
	}

	/** For the message about the break. */
	String invites() {
		return game.settings.breakSnow && game.settings.goal.arena == null && game.settings.goal != Settings.Goal.RISING ? " Until then, every swing throws a snowball." : "";
	}

	/** The break is over. Whoever hit the most is named, and all of it starts again next time. */
	void over() {
		hits.entrySet().stream().filter(h -> h.getValue() >= NAMED).max(Map.Entry.comparingByValue()).ifPresent(best -> {
			ServerPlayer p = game.server.getPlayerList().getPlayer(best.getKey());
			if (p != null) game.broadcast(Component.literal(p.getPlainTextName() + " won the snowball fight, with " + best.getValue() + " hits.").withStyle(ChatFormatting.AQUA));
		});
		joined.clear();
		flying.clear();
		last.clear();
		hits.clear();
	}

	/** Who hit how often, for the tests. */
	int hits(UUID id) {
		return hits.getOrDefault(id, 0);
	}
}
