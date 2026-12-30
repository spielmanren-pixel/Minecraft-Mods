package dev.matchpoint;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** What the ball games, races and other quick games have in common: they have their own way to take someone out. */
abstract class Arcade extends Play {
	/** Someone is being taken out by the rules, so nothing may stop it. */
	private boolean striking;

	private record Later(int at, Runnable what) {
	}

	private final List<Later> laters = new java.util.ArrayList<>();

	Arcade(Game game) {
		super(game);
	}

	/** Does something a little later in this round. */
	void later(int ticks, Runnable what) {
		laters.add(new Later(game.clock + ticks, what));
	}

	@Override
	void tick() {
		for (Later l : List.copyOf(laters)) if (game.clock >= l.at) {
			laters.remove(l);
			l.what.run();
		}
	}

	@Override
	void settle(Settings s) {
		s.pvp = true;
		s.hunger = false;
		s.fallDamage = false;
		s.borderMinutes = 0;
		s.supplyMinutes = 0;
		s.waveMinutes = 0;
		s.pointTheWay = false;
		s.hitInfo = false;
		s.heartbeat = false;
		s.dropLoot = false;
		s.graceSeconds = 0;
	}

	@Override
	Boolean hurts(Contestant c, ServerPlayer victim, Contestant by, DamageSource source) {
		return struck(source);
	}

	/** Only what the rules do, and falling out of the world. */
	boolean struck(DamageSource source) {
		return striking || source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY);
	}

	/** Takes someone out, and it counts for whoever did it. Null when nobody did. */
	void strike(Contestant by, Contestant c) {
		ServerPlayer victim = game.player(c), p = by == null ? null : game.player(by);
		if (victim == null || !Game.fighting(c, victim)) return;
		strike(victim, p == null ? victim.damageSources().generic() : victim.damageSources().playerAttack(p), 1000);
	}

	void strike(ServerPlayer victim, DamageSource how, float amount) {
		striking = true;
		try {
			exposed(victim);
			victim.hurtServer(victim.level(), how, amount);
		} finally {
			striking = false;
		}
	}

	Vec3 middle() {
		return Vec3.atBottomCenterOf(game.center);
	}

	/** 1 for the team in the east, -1 for the team in the west. */
	static int side(Contestant c) {
		return c.team == 1 ? 1 : -1;
	}

	/** Spreads a team over its half: how far out and how wide, both in blocks. */
	Vec3 kickOff(Contestant c, double out, double wide) {
		List<Contestant> mates = game.contestants.values().stream().filter(o -> o.team == c.team).toList();
		int i = mates.indexOf(c), n = Math.max(1, mates.size());
		double z = n == 1 ? 0 : (i / (double) (n - 1) - 0.5) * 2 * wide;
		return middle().add(side(c) * (out + (i % 2) * 1.5), 0, z);
	}

	/** Everything lying around in here. */
	List<ItemEntity> lying(java.util.function.Predicate<ItemStack> what) {
		double r = reach() + 6;
		return game.arenaLevel().getEntitiesOfClass(ItemEntity.class, AABB.ofSize(middle(), r * 2, 60, r * 2), i -> i.isAlive() && what.test(i.getItem()));
	}

	ItemEntity lay(Vec3 at, ItemStack stack, Vec3 goes) {
		ItemEntity item = new ItemEntity(game.arenaLevel(), at.x, at.y, at.z, stack);
		item.setDeltaMovement(goes);
		item.setUnlimitedLifetime();
		item.setPickUpDelay(6);
		game.arenaLevel().addFreshEntity(item);
		return item;
	}

	/** Something that floats in the air to be picked up, with its name on the item. */
	ItemEntity floats(Vec3 at, Item what, String name, String about) {
		ItemStack stack = tool(what, name, ChatFormatting.LIGHT_PURPLE);
		stack.set(net.minecraft.core.component.DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(List.of(Component.literal(about).withStyle(ChatFormatting.GRAY))));
		ItemEntity item = lay(at, stack, Vec3.ZERO);
		item.setGlowingTag(true);
		item.setNoGravity(true);
		return item;
	}

	/** Says something short to everyone, over the bar with the items. */
	void shout(Component text) {
		for (ServerPlayer p : game.server.getPlayerList().getPlayers()) game.flash(p, text);
	}

	/** A name in its side's color. */
	Component named(Contestant c) {
		return Component.literal(c.name).withStyle(Hue.of(game, c.side()).chat());
	}

	static void gone(List<? extends Entity> all) {
		all.forEach(Displays::remove);
		all.clear();
	}

	/** A shove that hurts nobody. */
	static ItemStack shover(ServerPlayer p) {
		return enchanted(p, tool(Items.STICK, "Shove", ChatFormatting.GOLD), net.minecraft.world.item.enchantment.Enchantments.KNOCKBACK, 1);
	}

	/** Hits by others push and nothing more. For the games where that's part of it. */
	Boolean shoves(Contestant c, Contestant by, DamageSource source) {
		return by != null && c != null && by.against(c) && !(source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.Projectile) || struck(source);
	}
}
