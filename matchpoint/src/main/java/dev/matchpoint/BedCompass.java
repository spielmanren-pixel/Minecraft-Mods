package dev.matchpoint;

import dev.matchpoint.BedWars.Coin;
import dev.matchpoint.BedWars.Team;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.LodestoneTracker;

/** The compass everyone carries in Bed Wars: quick words for your team, and later on it finds whoever is left. Bots do what it says. */
final class BedCompass {
	static final int PRICE = 2;

	/** What a team was told to do. */
	enum Order {
		DEFEND("Defend our bed!", "red_bed"), ATTACK("Attack %!", "iron_sword"), DIAMONDS("Get diamonds!", "diamond"), EMERALDS("Get emeralds!", "emerald"), HOME("Come back home!", "oak_door");

		final String says, icon;

		Order(String says, String icon) {
			this.says = says;
			this.icon = icon;
		}
	}

	/** @param at the team it's about, or null */
	record Told(Order order, Team at, int since) {
		/** After a minute, everyone goes back to what they think is best. */
		boolean counts(BedWars war) {
			return war.game.clock - since < 1200 && (at == null || !at.gone);
		}
	}

	private static final List<String> WORDS = List.of("Nice one!", "Thank you!", "Sorry!", "Wait for me!");

	private BedCompass() {
	}

	static ItemStack make(ServerPlayer p, Team home, BedWars war) {
		ItemStack stack = new ItemStack(Items.COMPASS);
		stack.set(DataComponents.ITEM_NAME, Component.literal("Compass").withStyle(ChatFormatting.GREEN).append(Component.literal(" (right-click)").withStyle(ChatFormatting.GRAY)));
		stack.set(DataComponents.LODESTONE_TRACKER, to(p, war.block(home, BedPlan.Spot.HEAD)));
		stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false);
		return Goals.mark(stack, "bedkit");
	}

	static boolean is(ItemStack stack) {
		return stack.is(Items.COMPASS) && Goals.marked(stack, "bedkit");
	}

	private static LodestoneTracker to(ServerPlayer p, net.minecraft.core.BlockPos pos) {
		return new LodestoneTracker(Optional.of(GlobalPos.of(p.level().dimension(), pos)), false);
	}

	/** Every other bed is gone, so there's only people left to find. */
	static boolean mayTrack(BedWars war, Team mine) {
		return war.teams.stream().noneMatch(t -> t != mine && !t.gone && t.bed);
	}

	static void open(BedWars war, ServerPlayer p) {
		Team mine = war.team(p);
		boolean together = war.game.contestants.values().stream().filter(c -> c.team == mine.index).count() > 1;
		Chest.open(p, "Quick Communications", page -> {
			if (together) {
				page.put(9, Chest.picture("oak_sign", Chest.text("Tell your team", ChatFormatting.GOLD), List.of()), (Runnable) null);
				int at = 10;
				for (Order order : Order.values()) if (order != Order.ATTACK) page.put(at++, Chest.picture(order.icon, Chest.text(order.says, ChatFormatting.AQUA), List.of()), () -> tell(war, p, order, null));
				at = 19;
				for (Team t : war.teams) {
					if (t == mine || t.gone || at > 25) continue;
					page.put(at++, Chest.picture(BedMaps.COLORS[t.index] + "_wool", Component.literal(Order.ATTACK.says.replace("%", t.name())).withStyle(t.color()), List.of()), () -> tell(war, p, Order.ATTACK, t));
				}
				at = 15;
				for (String word : WORDS) if (at < 18) page.put(at++, Chest.picture("paper", Chest.text(word, ChatFormatting.WHITE), List.of()), () -> say(war, p, word));
			}
			page.put(40, Chest.picture("compass", Chest.text("Tracker Shop", ChatFormatting.GREEN), List.of()), () -> trackers(war, p));
			page.put(45, Chest.picture("arrow", Chest.text("Close", ChatFormatting.WHITE), List.of()), p::closeContainer);
		});
	}

	/** Which team the compass points at. It costs something, and nobody can be found while there are beds. */
	static void trackers(BedWars war, ServerPlayer p) {
		Team mine = war.team(p);
		p.closeContainer();
		Chest.open(p, "Purchase Enemy Tracker", page -> {
			boolean may = mayTrack(war, mine);
			int at = 10;
			for (Team t : war.teams) {
				if (t == mine || t.gone) continue;
				boolean on = war.kit(p).tracks == t.index;
				List<Component> lines = on ? List.of(Chest.text("PURCHASED", ChatFormatting.GREEN)) : List.of(Chest.text("Cost: ", ChatFormatting.GRAY).copy().append(Component.literal(Coin.EMERALD.many(PRICE)).withStyle(Coin.EMERALD.color)), Component.empty(),
					may ? Chest.text("Click to purchase!", ChatFormatting.YELLOW) : Chest.text("Unlocks when all enemy beds are destroyed!", ChatFormatting.RED));
				page.put(at++, Chest.picture(BedMaps.COLORS[t.index] + "_wool", Component.literal("Track Team " + t.name()).withStyle(may ? ChatFormatting.GREEN : ChatFormatting.RED), lines), () -> track(war, p, t));
				if (at == 17) at = 19;
			}
			page.put(49, Chest.picture("arrow", Chest.text("Close", ChatFormatting.WHITE), List.of()), p::closeContainer);
		});
	}

	static void tell(BedWars war, ServerPlayer p, Order order, Team at) {
		p.closeContainer();
		Team mine = war.team(p);
		mine.told = new Told(order, at, war.game.clock);
		String text = order.says.replace("%", at == null ? "" : at.name());
		war.tellTeam(mine, line(p.getPlainTextName(), mine, text));
		war.game.eachFighter((c, o) -> {
			if (c.team != mine.index || o == p) return;
			war.game.flash(o, Component.literal(p.getPlainTextName() + ": " + text).withStyle(ChatFormatting.GOLD));
			Game.soundFor(o, SoundEvents.NOTE_BLOCK_BELL.value(), 1.4f);
		});
		mine.answered = false;
	}

	private static void say(BedWars war, ServerPlayer p, String word) {
		p.closeContainer();
		Team mine = war.team(p);
		war.tellTeam(mine, line(p.getPlainTextName(), mine, word));
	}

	private static Component line(String who, Team t, String text) {
		return Component.literal("[Team] ").withStyle(t.color()).append(Component.literal(who + ": ").withStyle(ChatFormatting.WHITE)).append(Component.literal(text).withStyle(ChatFormatting.YELLOW));
	}

	static void track(BedWars war, ServerPlayer p, Team t) {
		BedWars.Kit kit = war.kit(p);
		if (kit.tracks == t.index) return;
		String no = !mayTrack(war, war.team(p)) ? "All enemy beds must be destroyed first!" : war.pay(p, Coin.EMERALD, PRICE);
		if (no != null) {
			war.game.flash(p, Component.literal(no).withStyle(ChatFormatting.RED));
			Game.soundFor(p, SoundEvents.VILLAGER_NO, 1);
			return;
		}
		kit.tracks = t.index;
		p.closeContainer();
		Game.soundFor(p, SoundEvents.NOTE_BLOCK_PLING.value(), 1.8f);
		tick(war);
	}

	/** One bot answers for all of them. */
	private static void answer(BedWars war, Team t) {
		if (t.answered || t.told == null || war.game.clock - t.told.since < 20) return;
		t.answered = true;
		war.game.fighters().stream().filter(c -> c.team == t.index).map(war.game::player).filter(o -> o != null && Bots.is(o)).findFirst()
			.ifPresent(bot -> war.tellTeam(t, line(bot.getPlainTextName(), t, List.of("On it!", "Got it!", "Sure!").get(war.game.random().nextInt(3)))));
	}

	/** Points the way, and says how far it is to whoever holds it. */
	static void tick(BedWars war) {
		for (Team t : war.teams) answer(war, t);
		war.game.eachFighter((c, p) -> {
			int tracks = war.kit(p).tracks;
			if (tracks < 0) return;
			ServerPlayer near = war.game.fighters().stream().filter(o -> o.team == tracks).map(war.game::player).filter(o -> o != null && o.isAlive() && o.level() == p.level()).min(Comparator.comparingDouble(o -> o.distanceToSqr(p))).orElse(null);
			if (near == null) {
				if (war.teams.get(tracks).gone) {
					war.kit(p).tracks = -1;
					point(p, war.block(war.team(p), BedPlan.Spot.HEAD));
				}
				return;
			}
			point(p, near.blockPosition());
			if (is(p.getMainHandItem())) war.game.steady(p, Hud.Line.TRACKER, Component.literal("Tracking: " + near.getPlainTextName() + " - Distance: " + Math.round(near.distanceTo(p)) + "m").withStyle(war.teams.get(tracks).color()));
		});
	}

	private static void point(ServerPlayer p, net.minecraft.core.BlockPos pos) {
		for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (is(p.getInventory().getItem(i))) p.getInventory().getItem(i).set(DataComponents.LODESTONE_TRACKER, to(p, pos));
	}
}
