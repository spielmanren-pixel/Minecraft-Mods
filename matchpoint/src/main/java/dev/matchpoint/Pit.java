package dev.matchpoint;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A second chance. The first time you're out, you land on a small platform high above the map, across from the next
 * one who's out. You both get the same, there's no railing, and whoever wins comes back into the round.
 */
final class Pit {
	private static final int RADIUS = 7;
	/** Ticks before the first hit counts, and until the one with more health wins. */
	private static final int READY = 60, LONGEST = 45 * 20;

	/** What both get, so it's never about who had the better gear. */
	private record Kit(String name, Function<ServerPlayer, List<ItemStack>> items) {
	}

	private static final List<Kit> KITS = List.of(
		new Kit("Swords", p -> List.of(new ItemStack(Items.IRON_SWORD))),
		new Kit("Axes", p -> List.of(new ItemStack(Items.STONE_AXE))),
		new Kit("Knockback sticks", p -> List.of(Play.enchanted(p, new ItemStack(Items.STICK), Enchantments.KNOCKBACK, 2))),
		new Kit("Bare fists", p -> List.of()),
		new Kit("Wind charges", p -> List.of(new ItemStack(Items.WOODEN_SWORD), new ItemStack(Items.WIND_CHARGE, 24))),
		new Kit("Snowballs and a shovel", p -> List.of(Play.enchanted(p, new ItemStack(Items.WOODEN_SHOVEL), Enchantments.KNOCKBACK, 1), new ItemStack(Items.SNOWBALL, 16), new ItemStack(Items.SNOWBALL, 16))));

	private static final Map<EquipmentSlot, Item> ARMOR = Map.of(EquipmentSlot.CHEST, Items.LEATHER_CHESTPLATE, EquipmentSlot.LEGS, Items.LEATHER_LEGGINGS, EquipmentSlot.FEET, Items.LEATHER_BOOTS);

	private final Game game;
	/** Everyone who had their chance this round, so nobody gets two. */
	private final Set<UUID> used = new HashSet<>();
	private final List<Contestant> waiting = new ArrayList<>();
	private Contestant a, b;
	private int since;
	private BlockPos floor;

	Pit(Game game) {
		this.game = game;
	}

	/** Someone is out. Says whether they get another chance. */
	boolean takes(Contestant c, int sidesLeft) {
		if (!open(sidesLeft) || !used.add(c.id)) return false;
		waiting.add(c);
		return true;
	}

	/** Only while there's still a real fight going on below. */
	private boolean open(int sidesLeft) {
		return game.settings.secondChance && game.settings.hasSecondChance() && game.bracket() == null && !game.inSuddenDeath() && sidesLeft >= 2 && game.contestants.size() >= 4;
	}

	boolean running() {
		return a != null;
	}

	/** Fighting up there right now. */
	boolean has(UUID id) {
		return a != null && (a.id.equals(id) || b.id.equals(id));
	}

	/** Someone up there could still come back and make a difference, so the round isn't over yet. */
	boolean undecided(Set<Object> alive) {
		return a != null && (!alive.contains(a.side()) || !alive.contains(b.side()));
	}

	/** Who this one is up against right now, or null. */
	ServerPlayer against(UUID id) {
		Contestant c = game.contestants.get(id);
		Contestant o = c == null ? null : other(c);
		return o == null ? null : game.player(o);
	}

	/** The other one up there. */
	private Contestant other(Contestant c) {
		return c == a ? b : a;
	}

	/** What would have killed them only ends their second chance. Says whether that was so. */
	boolean falls(ServerPlayer p) {
		if (!has(p.getUUID())) return false;
		p.setHealth(1);
		decide(other(a.id.equals(p.getUUID()) ? a : b));
		return true;
	}

	/** Nobody can be hurt before it starts, and only by the other one. */
	boolean mayHurt(ServerPlayer victim, ServerPlayer attacker) {
		return game.clock - since >= READY && (attacker == null || has(attacker.getUUID()));
	}

	void tick() {
		if (a == null) {
			if (game.clock % 10 == 0) next();
			return;
		}
		ServerPlayer pa = game.player(a), pb = game.player(b);
		if (gone(pa) || gone(pb)) {
			// Off the edge, or not here any more.
			if (gone(pa) && gone(pb)) nobody();
			else decide(gone(pa) ? b : a);
			return;
		}
		int in = game.clock - since;
		if (in <= READY && in % 20 == 0) {
			String text = in == READY ? "GO!" : String.valueOf((READY - in) / 20);
			for (ServerPlayer p : List.of(pa, pb)) {
				game.titleFor(p, Component.literal(text).withStyle(in == READY ? ChatFormatting.GOLD : ChatFormatting.YELLOW, ChatFormatting.BOLD), Component.literal(in == READY ? "Win to get back in" : "Second chance against " + (p == pa ? b.name : a.name)).withStyle(ChatFormatting.GRAY), 25);
				Game.soundFor(p, SoundEvents.NOTE_BLOCK_PLING.value(), in == READY ? 2 : 1);
			}
			if (in < READY) for (ServerPlayer p : List.of(pa, pb)) game.moveTo(p, corner(p == pa), p == pa ? -90 : 90);
		}
		int left = LONGEST - (in - READY);
		if (in > READY && game.clock % 10 == 0) for (ServerPlayer p : List.of(pa, pb)) {
			ServerPlayer o = p == pa ? pb : pa;
			game.steady(p, Hud.Line.BACK, Component.literal(o.getPlainTextName() + " has " + Game.hearts(o.getHealth())).withStyle(ChatFormatting.WHITE).append(Component.literal("  " + (left + 19) / 20 + "s").withStyle(left < 200 ? ChatFormatting.RED : ChatFormatting.GRAY)));
		}
		if (game.clock % 40 == 0) for (ItemEntity item : game.arenaLevel().getEntitiesOfClass(ItemEntity.class, new AABB(floor).inflate(RADIUS + 3, 6, RADIUS + 3))) item.discard();
		if (left <= 0) {
			if (pa.getHealth() == pb.getHealth()) decide(pa.getRandom().nextBoolean() ? a : b);
			else decide(pa.getHealth() > pb.getHealth() ? a : b);
		}
	}

	private boolean gone(ServerPlayer p) {
		return p == null || !p.isAlive() || p.getY() < floor.getY() - 4;
	}

	/** The next two, as soon as there are two who aren't on the same side. */
	private void next() {
		waiting.removeIf(c -> c.lives > 0 || game.player(c) == null);
		if (waiting.isEmpty()) return;
		for (Contestant one : waiting) for (Contestant two : waiting) {
			if (one == two || !one.against(two) || !ready(one) || !ready(two)) continue;
			waiting.remove(one);
			waiting.remove(two);
			begin(one, two);
			return;
		}
		if (game.clock % 20 == 0) for (Contestant c : waiting) game.steady(game.player(c), Hud.Line.BACK, Component.literal("Second chance: against whoever is out next").withStyle(ChatFormatting.LIGHT_PURPLE));
	}

	/** Off the death screen, or it's been long enough. */
	private boolean ready(Contestant c) {
		ServerPlayer p = game.player(c);
		return p != null && (p.isAlive() || game.clock - c.outAt > 60);
	}

	private void begin(Contestant one, Contestant two) {
		if (floor == null) build();
		a = one;
		b = two;
		since = game.clock;
		Kit kit = KITS.get(game.arenaLevel().getRandom().nextInt(KITS.size()));
		for (Contestant c : List.of(a, b)) {
			ServerPlayer p = game.enterPit(c, corner(c == a), c == a ? -90 : 90);
			List<ItemStack> items = kit.items.apply(p);
			for (int i = 0; i < items.size(); i++) p.getInventory().setItem(i, items.get(i));
			ARMOR.forEach((slot, item) -> p.setItemSlot(slot, new ItemStack(item)));
			p.sendSystemMessage(Component.literal("Second chance! ").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD).append(Component.literal(kit.name + ". Beat " + other(c).name + " to get back in.").withStyle(s -> s.withColor(ChatFormatting.GRAY).withBold(false))));
		}
		game.broadcast(Component.literal(a.name + " and " + b.name + " fight for a second chance!").withStyle(ChatFormatting.LIGHT_PURPLE));
	}

	private void decide(Contestant winner) {
		Contestant loser = other(winner);
		a = null;
		b = null;
		loser.outAt = game.clock;
		game.leavePit(loser);
		game.backFromPit(winner);
		ServerPlayer p = game.player(loser);
		if (p != null) p.sendSystemMessage(Component.literal("You lost your second chance. Fly around and watch.").withStyle(ChatFormatting.GRAY));
		game.broadcast(Component.literal(winner.name + " won a second chance and is back in!").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
	}

	private void nobody() {
		Contestant one = a, two = b;
		a = null;
		b = null;
		game.leavePit(one);
		game.leavePit(two);
	}

	/** The round is over, or everything starts again. */
	void end() {
		if (a != null) nobody();
		waiting.clear();
		used.clear();
		floor = null;
	}

	private Vec3 corner(boolean first) {
		return Vec3.atBottomCenterOf(floor.above()).add(first ? -4.5 : 4.5, 0, 0);
	}

	// The platform

	private void build() {
		ServerLevel level = game.arenaLevel();
		int y = game.center.getY() + Sketch.CEILING + 16, top = level.getMaxY() - 12;
		// In someone's own world there can be a mountain in the way.
		while (y < top && !clear(level, y)) y += 8;
		floor = game.center.atY(Math.min(y, top));
		for (int x = -RADIUS; x <= RADIUS; x++) for (int z = -RADIUS; z <= RADIUS; z++) {
			double d = Math.sqrt(x * x + z * z);
			if (d > RADIUS + 0.4) continue;
			put(level, x, 0, z, d < 1 ? "sea_lantern" : d < 2.4 ? "purpur_block" : d > RADIUS - 0.8 ? "gold_block" : (x + z) % 2 == 0 ? "smooth_quartz" : "quartz_block");
			for (int h = 1; h <= 4; h++) put(level, x, h, z, "air");
			if (d < RADIUS - 1.2) put(level, x, -1, z, "quartz_bricks");
			if (d < RADIUS - 3) put(level, x, -2, z, "purpur_block");
			if (d < RADIUS - 5) put(level, x, -3, z, "purpur_pillar");
			if (d < 1) put(level, x, -4, z, "end_rod[facing=down]");
		}
		for (int i = 0; i < 8; i++) {
			int x = (int) Math.round(Math.cos(Math.TAU * i / 8) * (RADIUS - 1)), z = (int) Math.round(Math.sin(Math.TAU * i / 8) * (RADIUS - 1));
			put(level, x, -1, z, "iron_chain[axis=y]");
			put(level, x, -2, z, "lantern[hanging=true]");
		}
	}

	private boolean clear(ServerLevel level, int y) {
		BlockPos at = game.center.atY(y);
		for (int x = -RADIUS; x <= RADIUS; x += 2) for (int z = -RADIUS; z <= RADIUS; z += 2) for (int h = -4; h <= 4; h += 2) if (!level.getBlockState(at.offset(x, h, z)).isAir()) return false;
		return true;
	}

	private void put(ServerLevel level, int x, int y, int z, String block) {
		level.setBlock(floor.offset(x, y, z), block.equals("air") ? Blocks.AIR.defaultBlockState() : MapBuilder.state(block), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE);
	}

	/** For the tests: who's up there. */
	List<String> names() {
		return a == null ? List.of() : List.of(a.name, b.name);
	}
}
