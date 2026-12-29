package dev.matchpoint;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** One arrow each, and it always kills. */
final class OneShot extends Play {
	/** The arrow's real damage is dealt from inside the check for it. */
	private boolean striking;

	OneShot(Game game) {
		super(game);
	}

	@Override
	void settle(Settings s) {
		s.pvp = true;
		s.supplyMinutes = 0;
	}

	@Override
	String subtitle() {
		return "One arrow. First to " + settings().shotTarget + (settings().shotTarget == 1 ? " kill wins" : " kills wins");
	}

	@Override
	String barText() {
		return game.leaderText("First to " + settings().shotTarget);
	}

	@Override
	void equip(Contestant c, ServerPlayer p) {
		empty(p);
		put(p, 0, tool(Items.STONE_SWORD, "Backup plan", ChatFormatting.GRAY));
		put(p, 1, tool(Items.BOW, "Your one shot", ChatFormatting.GOLD));
		put(p, 2, arrow());
	}

	private static ItemStack arrow() {
		return Goals.mark(new ItemStack(Items.ARROW), "tool");
	}

	@Override
	Boolean hurts(Contestant c, ServerPlayer victim, Contestant by, DamageSource source) {
		if (striking || c == null || by == null || !by.against(c) || !(source.getDirectEntity() instanceof AbstractArrow)) return null;
		striking = true;
		try {
			victim.setInvulnerableTime(0);
			victim.hurtServer(victim.level(), source, 1000);
		} finally {
			striking = false;
		}
		return false;
	}

	@Override
	void onKill(Contestant killer, Contestant victim) {
		ServerPlayer p = game.player(killer);
		if (p != null && Game.fighting(killer, p)) Game.hand(p, arrow());
		game.score(killer, 1);
	}

	@Override
	void tick() {
		if (!every(40)) return;
		int top = game.held.values().stream().mapToInt(i -> i).max().orElse(0);
		game.eachFighter((c, p) -> {
			int mine = game.held.getOrDefault(c.side(), 0), arrows = count(p, s -> s.is(Items.ARROW));
			game.steady(p, Component.literal(arrows + (arrows == 1 ? " arrow" : " arrows")).withStyle(arrows > 0 ? ChatFormatting.GOLD : ChatFormatting.RED)
				.append(Component.literal("  -  " + mine + " of " + settings().shotTarget + (mine >= top && mine > 0 ? ", you lead" : "")).withStyle(ChatFormatting.GRAY)));
		});
	}
}
