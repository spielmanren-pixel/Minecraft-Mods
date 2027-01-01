package dev.matchpoint;

import dev.matchpoint.BedWars.Coin;
import dev.matchpoint.BedWars.Gen;
import dev.matchpoint.BedWars.Team;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * How a bot plays Bed Wars: wait at the forge, buy what's needed, cover the bed, build a bridge to someone, break their
 * bed, and come back for more. Whoever comes near its own bed goes first.
 */
final class BedBrain {
	private final BedWars war;
	private final Brain b;
	private boolean away, covered;
	/** The island its bed is on. Teams can trade them. */
	private int island = -1;
	/** When it came home, or left. */
	private int since, deaths, buyAt, tries;
	/** How many blocks it takes to get to the closest bed that isn't its own. */
	private int enough = 48;
	private Team target;
	private Gen trip;
	/** What it was last told, so it only sets off once. */
	private BedCompass.Told heard;

	BedBrain(BedWars war, Brain b) {
		this.war = war;
		this.b = b;
		since = war.game.clock;
	}

	void play() {
		Team mine = war.team(b.me);
		if (deaths != b.c.deaths) {
			deaths = b.c.deaths;
			goHome();
		}
		Vec3 bed = war.spot(mine, BedPlan.Spot.HEAD);
		if (mine.bed && b.me.position().distanceTo(bed) < 45) {
			ServerPlayer thief = war.game.fighters().stream().map(war.game::player).filter(p -> b.fair(p) && p.position().distanceTo(bed) < 11).min(Comparator.comparingDouble(b::far)).orElse(null);
			if (thief != null) {
				b.rush();
				b.fight(thief);
				return;
			}
		}
		LivingEntity foe = b.foe();
		double far = foe == null ? 99 : b.far(foe);
		if (foe != null && far < (away ? 6 : 9) && b.me.hasLineOfSight(foe)) {
			b.fight(foe);
			return;
		}
		int ball = b.level < 2 || far > 24 || far < 5 ? -1 : b.find(s -> s.is(Items.FIRE_CHARGE));
		if (ball >= 0 && b.me.hasLineOfSight(foe) && !b.me.isUsingItem()) {
			b.fling(ball, foe, 1.25, 0);
			return;
		}
		if (far > 9 && b.mend()) return;
		if (mine.told != null && mine.told != heard) hear(mine);
		if (mine.told != null && mine.told.counts(war) && mine.told.order() == BedCompass.Order.DEFEND && mine.bed) guard(mine);
		else if (away) goOut(mine);
		else stayHome(mine);
	}

	/** Someone on their team said what to do. */
	private void hear(Team mine) {
		heard = mine.told;
		if (!heard.counts(war)) return;
		switch (heard.order()) {
			case ATTACK -> {
				if (b.blocks() < 12) return;
				away = true;
				trip = null;
				target = heard.at();
				since = war.game.clock;
			}
			case DIAMONDS, EMERALDS -> {
				Coin coin = heard.order() == BedCompass.Order.DIAMONDS ? Coin.DIAMOND : Coin.EMERALD;
				Gen near = war.gens.stream().filter(g -> g.team == null && g.coin == coin).min(Comparator.comparingDouble(g -> g.at.distanceTo(b.me.position()) - g.have * 3)).orElse(null);
				if (near == null || b.blocks() < 8) return;
				away = true;
				trip = near;
				since = war.game.clock;
			}
			case HOME, DEFEND -> goHome();
		}
	}

	/** Stays by the bed, makes its cover whole, and keeps an eye on the edge. */
	private void guard(Team mine) {
		Vec3 bed = war.spot(mine, BedPlan.Spot.HEAD);
		if (b.me.position().distanceTo(bed) > 9) {
			b.eager = true;
			b.go(bed, 4);
			return;
		}
		if (b.blocks() >= 4 && !covers(mine)) return;
		b.roam(bed, 5);
	}

	private void goHome() {
		away = false;
		trip = null;
		target = null;
		since = war.game.clock;
	}

	// At home

	private void stayHome(Team mine) {
		if (mine.island != island) {
			island = mine.island;
			covered = false;
			tries = 0;
			Vec3 bed = war.spot(mine, BedPlan.Spot.HEAD);
			double near = war.teams.stream().filter(t -> t != mine && !t.gone).mapToDouble(t -> war.spot(t, BedPlan.Spot.HEAD).distanceTo(bed)).min().orElse(60);
			enough = (int) Math.clamp(near - 12, 32, 100);
		}
		Vec3 shop = war.spot(mine, BedPlan.Spot.SHOP), upgrades = war.spot(mine, BedPlan.Spot.UPGRADES);
		int waited = war.game.clock - since;
		boolean there = b.me.position().distanceTo(war.spot(mine, BedPlan.Spot.SPAWN)) < 20;
		if (!there) {
			b.eager = true;
			b.go(war.spot(mine, BedPlan.Spot.FORGE), 1);
			// No way back: it fights where it is.
			if (waited > 500) away = true;
			return;
		}
		String want = wish();
		if (want != null && BedShop.affords(war, b.me, want)) {
			if (!b.go(shop, 2.6)) return;
			b.look(shop.add(0, 1.5, 0));
			if (b.now < buyAt) return;
			buyAt = b.now + 5 + (3 - b.level) * 5;
			BedShop.buy(war, b.me, want);
			b.swing();
			return;
		}
		String better = upgrade(mine);
		if (better != null) {
			if (!b.go(upgrades, 2.6)) return;
			b.look(upgrades.add(0, 1.5, 0));
			if (b.now < buyAt) return;
			buyAt = b.now + 20;
			BedShop.improve(war, b.me, better);
			b.swing();
			return;
		}
		if (!covered && mine.bed && b.blocks() >= 8) {
			covered = covers(mine);
			return;
		}
		int patience = (int) (new int[] {1500, 1000, 640, 420}[b.level] / Math.max(1, war.settings().bedSpeed.factor));
		if (b.blocks() >= enough && waited > (armed() ? patience / 3 : patience) || b.blocks() >= 32 && waited > patience * 2) {
			away = true;
			since = war.game.clock;
			trip = b.level > 0 && b.random.nextInt(3) == 0 ? treasure() : null;
			return;
		}
		b.go(war.spot(mine, BedPlan.Spot.FORGE), 0.7);
	}

	private boolean armed() {
		return b.find(s -> Brain.might(s) >= 5) >= 0;
	}

	/** What it would like next, best first. */
	private String wish() {
		BedWars.Kit kit = war.kit(b.me);
		double sword = 0;
		for (int i = 0; i < 36; i++) sword = Math.max(sword, Brain.might(b.bag().getItem(i)));
		List<String> list = new ArrayList<>();
		if (b.blocks() < 16) list.add("wool");
		if (sword < 5) list.add("stone_sword");
		if (sword < 7) list.add("diamond_sword");
		if (sword < 6) list.add("iron_sword");
		if (kit.armor < 3) list.add("diamond");
		if (kit.armor < 2) list.add("iron");
		if (kit.armor < 1 && b.level > 0) list.add("chain");
		if (b.blocks() < enough) list.add("wool");
		if (b.level > 1 && !kit.shears) list.add("shears");
		if (b.level > 0 && kit.pick < (b.level > 1 ? 2 : 1)) list.add("pickaxe");
		if (b.level > 0 && Play.count(b.me, s -> s.is(Items.GOLDEN_APPLE)) < b.level) list.add("golden_apple");
		if (b.level > 1 && Play.count(b.me, s -> s.is(Items.FIRE_CHARGE)) < 2) list.add("fireball");
		if (b.level > 1 && Play.count(b.me, s -> s.is(Items.ENDER_PEARL)) < 1 && kit.armor > 2) list.add("pearl");
		for (String key : list) if (BedShop.affords(war, b.me, key)) return key;
		return null;
	}

	private String upgrade(Team mine) {
		if (BedShop.improves(war, b.me, "bed")) return "bed";
		if (Play.count(b.me, s -> s.is(Coin.DIAMOND.item())) == 0) return null;
		for (String key : List.of("sharp", "armor", "forge", "haste", "trap:BLIND", "pool", "trap:FATIGUE")) if (BedShop.improves(war, b.me, key)) return key;
		return null;
	}

	/** Puts wool around the bed, from the ground up. True once there's nothing left to do. */
	private boolean covers(Team mine) {
		BlockPos foot = war.block(mine, BedPlan.Spot.FOOT), head = war.block(mine, BedPlan.Spot.HEAD);
		for (BlockPos half : List.of(foot, head)) for (BlockPos pos : List.of(half.north(), half.south(), half.east(), half.west(), half.above())) {
			if (!b.me.level().getBlockState(pos).canBeReplaced()) continue;
			if (++tries > 900) return true;
			Vec3 at = Vec3.atCenterOf(pos);
			if (b.me.getBoundingBox().intersects(net.minecraft.world.phys.AABB.unitCubeFromLowerCorner(Vec3.atLowerCornerOf(pos)))) {
				b.move(b.me.position().subtract(at).add(0.01, 0, 0.02), false);
				return false;
			}
			if (b.me.getEyePosition().distanceTo(at) > 4) b.go(at.add(0, -0.5, 0), 2.2);
			b.look(at);
			if (b.me.getEyePosition().distanceTo(at) <= 4.6) b.lay(pos);
			return false;
		}
		return true;
	}

	// Away

	/** Wherever the most diamonds or emeralds are waiting. */
	private Gen treasure() {
		return war.gens.stream().filter(g -> g.team == null && g.have > 0).max(Comparator.comparingDouble(g -> g.have * (g.coin == Coin.EMERALD ? 2 : 1) - g.at.distanceTo(b.me.position()) / 20)).orElse(null);
	}

	private void goOut(Team mine) {
		b.eager = true;
		int gone = war.game.clock - since;
		if (trip != null) {
			if (gone > 1800 || b.go(trip.at, 1) && trip.have == 0) goHome();
			return;
		}
		if (target == null || target.gone || !target.bed && war.standing(target) == 0) {
			// Beds first, and then whoever is left.
			Vec3 at = b.me.position();
			target = war.teams.stream().filter(t -> t != mine && !t.gone && (t.bed || war.standing(t) > 0)).min(Comparator.comparingDouble(t -> war.spot(t, BedPlan.Spot.HEAD).distanceTo(at) + (t.bed ? 0 : 40) + b.random.nextDouble() * 12)).orElse(null);
			if (target == null) {
				b.brawl();
				return;
			}
		}
		Vec3 bed = war.spot(target, BedPlan.Spot.HEAD);
		double far = Math.hypot(b.me.getX() - bed.x, b.me.getZ() - bed.z);
		if (b.blocks() < 4 && far > 16 && !b.gets()) {
			goHome();
			return;
		}
		if (gone > 3600) {
			goHome();
			return;
		}
		if (!target.bed) {
			ServerPlayer last = war.game.fighters().stream().filter(c -> c.team == target.index).map(war.game::player).filter(b::fair).min(Comparator.comparingDouble(b::far)).orElse(null);
			if (last != null) b.fight(last);
			else if (far > 8) b.go(bed, 6);
			else b.roam(bed, 7);
			return;
		}
		if (far > 2.8 || Math.abs(b.me.getY() - bed.y) > 3) {
			b.go(bed, 2.4);
			if (far > 4.5) return;
		}
		breaksIn(target);
	}

	/** Whatever is between it and the bed goes, and then the bed. */
	private void breaksIn(Team t) {
		Vec3 eye = b.me.getEyePosition();
		for (BedPlan.Spot half : List.of(BedPlan.Spot.HEAD, BedPlan.Spot.FOOT)) {
			BlockPos bed = war.block(t, half);
			for (double high : new double[] {0.3, 0.5}) {
				BlockHitResult hit = b.me.level().clip(new ClipContext(eye, Vec3.atBottomCenterOf(bed).add(0, high, 0), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, b.me));
				BlockPos pos = hit.getType() == HitResult.Type.MISS ? bed : hit.getBlockPos();
				boolean is = b.me.level().getBlockState(pos).getBlock() instanceof BedBlock;
				if (!is && war.ours.contains(pos.asLong())) continue;
				b.mine(pos);
				return;
			}
		}
		b.roam(war.spot(t, BedPlan.Spot.FOOT), 3);
	}
}
