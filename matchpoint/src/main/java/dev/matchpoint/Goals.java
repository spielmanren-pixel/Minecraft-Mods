package dev.matchpoint;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** The goals with moving parts of their own: flags, kings, emeralds, assassins, the hot potato, and monsters. */
class Goals {
	private static final Identifier CARRY = Matchpoint.id("carry");
	private static final int HELMET = 39;
	/** More emeralds than this don't lie around at once. */
	private static final int MOST_GEMS = 30;
	private static final List<DyeColor> BANNERS = List.of(DyeColor.RED, DyeColor.BLUE, DyeColor.LIME, DyeColor.YELLOW, DyeColor.CYAN, DyeColor.PINK, DyeColor.ORANGE, DyeColor.WHITE, DyeColor.GRAY, DyeColor.PURPLE);

	private static final class Flag {
		final int team;
		final BlockPos home;
		UUID carrier;
		ItemStack hat = ItemStack.EMPTY;
		/** Where it lies after its carrier died, and until when. Null at home or on someone's head. */
		Vec3 fallen;
		int until;
		Entity lies, says;

		Flag(int team, BlockPos home) {
			this.team = team;
			this.home = home;
		}
	}

	private final Game game;
	private final List<Flag> flags = new ArrayList<>();
	private final List<ItemEntity> gems = new ArrayList<>();
	private UUID potato;
	private UUID potatoFrom;
	private int potatoSince;
	private int fuse;
	int wave;
	/** Monsters of a siege. They are part of the goal, so the mob settings leave them alone. */
	private final List<Mob> monsters = new ArrayList<>();
	private int nextWave;
	/** When a monster was last hurt, or there was none to hurt. */
	private int quietSince;
	boolean summoning;
	/** Mobs that came with a surprise. The mob settings leave them alone, and they are nobody's points. */
	final java.util.Set<Mob> guests = new java.util.HashSet<>();

	Goals(Game game) {
		this.game = game;
	}

	private Settings settings() {
		return game.settings;
	}

	private Contestant contestant(UUID id) {
		return id == null ? null : game.contestants.get(id);
	}

	void begin() {
		flags.clear();
		gems.clear();
		monsters.clear();
		potato = null;
		wave = 0;
	}

	/** Everyone is standing at their start. */
	void start() {
		switch (settings().goal) {
			case FLAG -> {
				for (int team = 0; team < settings().teamCount(); team++) {
					int t = team;
					game.contestants.values().stream().filter(c -> c.team == t && c.spot != null).findFirst().ifPresent(c -> flags.add(new Flag(t, BlockPos.containing(c.spot))));
				}
				flags.forEach(this::plant);
			}
			case KINGS -> {
				for (int team = 0; team < settings().teamCount(); team++) {
					int t = team;
					List<Contestant> mates = new ArrayList<>(game.contestants.values().stream().filter(c -> c.team == t && game.player(c) != null).toList());
					if (mates.isEmpty()) continue;
					Contestant king = mates.get(game.random().nextInt(mates.size()));
					king.king = true;
					ServerPlayer player = game.player(king);
					game.applyRole(king, player);
					player.setHealth(player.getMaxHealth());
					game.broadcast(Component.literal(king.name + " is king of the " + game.teamNames.of(t) + "!").withStyle(Game.TEAM_CHAT.get(t)));
				}
			}
			case SIEGE -> nextWave = Math.max(60, settings().graceSeconds * 20);
			default -> {
			}
		}
	}

	void tick() {
		switch (settings().goal) {
			case FLAG -> tickFlags();
			case KINGS -> {
				if (settings().kingOutline && game.clock % 20 == 0) game.eachFighter((c, p) -> {
					if (c.king) outline(p);
				});
				// Everyone on a team knows how their king is doing and where they are.
				if (game.clock % 20 == 10) game.eachFighter((c, p) -> {
					if (c.king) {
						game.steady(p, Component.literal("You're the king. Stay alive!").withStyle(Game.TEAM_CHAT.get(c.team), ChatFormatting.BOLD));
						return;
					}
					for (Contestant k : game.contestants.values()) {
						ServerPlayer kp = game.player(k);
						if (!k.king || k.team != c.team || k.lives <= 0 || kp == null || kp.level() != p.level()) continue;
						game.steady(p, Component.literal("Your king " + k.name + ": \u2764 " + Math.round(kp.getHealth()) / 2.0 + ", " + Math.round(kp.distanceTo(p)) + " blocks " + Game.direction(p.position(), kp.position())).withStyle(Game.TEAM_CHAT.get(c.team)));
					}
				});
			}
			case GEMS -> tickGems();
			case ASSASSINS -> tickAssassins();
			case HOT_POTATO -> tickPotato();
			case SIEGE -> tickSiege();
			default -> {
			}
		}
	}

	private static void outline(ServerPlayer player) {
		player.addEffect(new MobEffectInstance(MobEffects.GLOWING, 30, 0, false, false));
	}

	/** Items a goal needs have a mark, so nobody can bring their own. */
	static ItemStack mark(ItemStack stack, String as) {
		CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putString("matchpoint", as));
		return stack;
	}

	static boolean marked(ItemStack stack, String as) {
		return stack.has(DataComponents.CUSTOM_DATA) && stack.get(DataComponents.CUSTOM_DATA).copyTag().getStringOr("matchpoint", "").equals(as);
	}

	/** Belongs to a goal, so banning the item doesn't take it away. */
	static boolean isPartOfGoal(ItemStack stack) {
		return marked(stack, "gem") || marked(stack, "flag") || marked(stack, "potato") || marked(stack, "tool") || marked(stack, "gold");
	}

	/** Takes away every marked item, and says how many there were. */
	static int take(ServerPlayer player, String as) {
		int count = 0;
		Inventory inventory = player.getInventory();
		for (int i = 0; i < inventory.getContainerSize(); i++) {
			if (!marked(inventory.getItem(i), as)) continue;
			count += inventory.getItem(i).getCount();
			inventory.setItem(i, ItemStack.EMPTY);
		}
		ItemStack carried = player.containerMenu.getCarried();
		if (marked(carried, as)) {
			count += carried.getCount();
			player.containerMenu.setCarried(ItemStack.EMPTY);
		}
		return count;
	}

	// Capture the flag

	private void plant(Flag flag) {
		ServerLevel level = game.arenaLevel();
		Block banner = Blocks.BANNER.pick(BANNERS.get(flag.team));
		if (!level.getBlockState(flag.home).is(banner)) level.setBlockAndUpdate(flag.home, banner.defaultBlockState());
	}

	private static double away(ServerPlayer player, Flag flag) {
		return player.position().distanceTo(Vec3.atBottomCenterOf(flag.home));
	}

	private void tickFlags() {
		if (game.clock % 2 != 0) return;
		ServerLevel level = game.arenaLevel();
		for (Flag flag : flags) {
			String name = Game.TEAM_NAMES.get(flag.team);
			ChatFormatting color = Game.TEAM_CHAT.get(flag.team);
			if (flag.carrier == null) {
				if (flag.fallen != null) {
					onTheGround(flag, level);
					if (flag.fallen == null) continue;
				} else if (game.clock % 20 == 0) {
					plant(flag);
					level.sendParticles(ParticleTypes.END_ROD, flag.home.getX() + 0.5, flag.home.getY() + 6, flag.home.getZ() + 0.5, 12, 0.05, 3, 0.05, 0);
				}
				if (game.clock < settings().graceSeconds * 20) continue;
				for (Contestant c : game.fighters()) {
					boolean busy = flags.stream().anyMatch(f -> c.id.equals(f.carrier));
					if (c.team == flag.team || busy || (flag.fallen == null ? away(game.player(c), flag) : game.player(c).position().distanceTo(flag.fallen)) > 1.5) continue;
					flag.carrier = c.id;
					if (flag.fallen == null) level.setBlockAndUpdate(flag.home, Blocks.AIR.defaultBlockState());
					pickUp(flag);
					ServerPlayer player = game.player(c);
					flag.hat = player.getInventory().getItem(HELMET).copy();
					player.getInventory().setItem(HELMET, banner(flag));
					Game.setModifier(player, Attributes.MOVEMENT_SPEED, CARRY, -settings().flagSlow / 100.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
					game.title(Component.empty(), Component.literal(c.name + " has the " + name + " flag!").withStyle(color), 40);
					game.broadcast(Component.literal(c.name + " took the " + name + " flag").withStyle(color));
					game.sound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.5f);
					break;
				}
				continue;
			}
			Contestant c = contestant(flag.carrier);
			ServerPlayer player = c == null ? null : game.player(c);
			if (player == null || !Game.fighting(c, player)) {
				giveBack(flag);
				continue;
			}
			if (settings().flagOutline && game.clock % 20 == 0) outline(player);
			if (!marked(player.getInventory().getItem(HELMET), "flag")) {
				take(player, "flag");
				Game.hand(player, player.getInventory().getItem(HELMET).copy());
				player.getInventory().setItem(HELMET, banner(flag));
			}
			Flag own = flags.stream().filter(f -> f.team == c.team).findFirst().orElse(null);
			// The carrier always knows the way home, and the team that lost the flag knows where it went.
			if (game.clock % 20 == 0) {
				if (own != null) game.steady(player, Component.literal("Take it home: " + Math.round(away(player, own)) + " blocks " + Game.direction(player.position(), Vec3.atBottomCenterOf(own.home))).withStyle(color));
				for (Contestant o : game.fighters()) {
					ServerPlayer op = game.player(o);
					if (o.team != flag.team || op == null || op.level() != player.level()) continue;
					game.steady(op, Component.literal(c.name + " has your flag: " + Math.round(op.distanceTo(player)) + " blocks " + Game.direction(op.position(), player.position())).withStyle(ChatFormatting.RED));
				}
			}
			if (own == null || away(player, own) > 2) continue;
			if (settings().flagHome && (own.carrier != null || own.fallen != null)) {
				if (game.clock % 20 == 0) game.flash(player, Component.literal("Your own flag must be home first!").withStyle(ChatFormatting.RED));
				continue;
			}
			giveBack(flag);
			game.broadcast(Component.literal(c.name + " captured the " + name + " flag!").withStyle(Game.TEAM_CHAT.get(c.team), ChatFormatting.BOLD));
			game.title(Component.empty(), Component.literal(Game.TEAM_NAMES.get(c.team) + " scores!").withStyle(Game.TEAM_CHAT.get(c.team)), 40);
			game.sound(SoundEvents.PLAYER_LEVELUP, 1);
			if (game.score(c, 1)) return;
		}
	}

	private static ItemStack banner(Flag flag) {
		ItemStack banner = mark(new ItemStack(Items.BANNER.pick(BANNERS.get(flag.team))), "flag");
		banner.set(DataComponents.ITEM_NAME, Component.literal(Game.TEAM_NAMES.get(flag.team) + " flag"));
		return banner;
	}

	/** Nobody carries it, and it isn't home. Its own team brings it back by touching it, or it goes by itself. */
	private void onTheGround(Flag flag, ServerLevel level) {
		String name = Game.TEAM_NAMES.get(flag.team);
		ChatFormatting color = Game.TEAM_CHAT.get(flag.team);
		for (Contestant c : game.fighters()) {
			if (c.team != flag.team || game.player(c).position().distanceTo(flag.fallen) > 1.5) continue;
			giveBack(flag);
			game.broadcast(Component.literal(c.name + " brought the " + name + " flag back").withStyle(color));
			game.sound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1);
			return;
		}
		int left = flag.until - game.clock;
		if (left <= 0) {
			giveBack(flag);
			game.broadcast(Component.literal("The " + name + " flag is back home").withStyle(color));
			return;
		}
		if (game.clock % 20 != 0) return;
		if (flag.says != null) Displays.say(flag.says, onGround(flag));
		level.sendParticles(ParticleTypes.END_ROD, flag.fallen.x, flag.fallen.y + 3, flag.fallen.z, 6, 0.05, 1.5, 0.05, 0);
		for (Contestant c : game.fighters()) {
			ServerPlayer p = game.player(c);
			if (c.team != flag.team || p.level() != level) continue;
			game.steady(p, Component.literal("Your flag is on the ground: " + Math.round(p.position().distanceTo(flag.fallen)) + " blocks " + Game.direction(p.position(), flag.fallen)).withStyle(ChatFormatting.RED));
		}
	}

	private Component onGround(Flag flag) {
		return Component.literal(Game.TEAM_NAMES.get(flag.team) + " flag").withStyle(Game.TEAM_CHAT.get(flag.team), ChatFormatting.BOLD)
			.append(Component.literal("\n" + Math.max(0, flag.until - game.clock + 19) / 20 + "s").withStyle(s -> s.withColor(ChatFormatting.WHITE).withBold(false)));
	}

	/** Where something that falls here comes to lie, or null when there's nothing below. */
	private Vec3 ground(Vec3 from) {
		ServerLevel level = game.arenaLevel();
		BlockPos.MutableBlockPos pos = BlockPos.containing(from).mutable();
		for (int down = 0; down < 12; down++, pos.move(0, -1, 0)) if (!level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty()) return Vec3.atBottomCenterOf(pos);
		return null;
	}

	private void pickUp(Flag flag) {
		if (flag.lies != null) Displays.remove(flag.lies);
		if (flag.says != null) Displays.remove(flag.says);
		flag.lies = flag.says = null;
		flag.fallen = null;
	}

	/** The flag goes home, and whoever carried it gets their helmet back. */
	private void giveBack(Flag flag) {
		letGo(flag);
		pickUp(flag);
		plant(flag);
	}

	private void letGo(Flag flag) {
		Contestant c = contestant(flag.carrier);
		ServerPlayer player = c == null ? null : game.player(c);
		if (player != null) {
			take(player, "flag");
			if (player.getInventory().getItem(HELMET).isEmpty()) player.getInventory().setItem(HELMET, flag.hat);
			else if (!flag.hat.isEmpty()) Game.hand(player, flag.hat);
			Game.setModifier(player, Attributes.MOVEMENT_SPEED, CARRY, 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		}
		flag.carrier = null;
		flag.hat = ItemStack.EMPTY;
	}

	private void dropFlag(Contestant c, ServerPlayer player) {
		for (Flag flag : flags) {
			if (!c.id.equals(flag.carrier)) continue;
			Vec3 at = settings().flagGround > 0 && player.level() == game.arenaLevel() ? ground(player.position()) : null;
			if (at != null) {
				letGo(flag);
				flag.fallen = at;
				flag.until = game.clock + settings().flagGround * 20;
				flag.lies = Displays.item(game.arenaLevel(), at.add(0, 0.9, 0), banner(flag), 1.6f);
				flag.says = Displays.text(game.arenaLevel(), at.add(0, 2.2, 0), onGround(flag), 1);
				game.broadcast(Component.literal(c.name + " dropped the " + Game.TEAM_NAMES.get(flag.team) + " flag").withStyle(Game.TEAM_CHAT.get(flag.team)));
				game.sound(SoundEvents.NOTE_BLOCK_BASS.value(), 1);
				continue;
			}
			giveBack(flag);
			game.broadcast(Component.literal("The " + Game.TEAM_NAMES.get(flag.team) + " flag is back home").withStyle(Game.TEAM_CHAT.get(flag.team)));
		}
	}

	// Bots

	/** What a bot does in the goals that live here. False leaves it to the usual. */
	boolean bot(Brain b) {
		switch (settings().goal) {
			case HILL -> {
				b.guard(Vec3.atBottomCenterOf(game.hill()), settings().hillRadius);
				return true;
			}
			case JUGGERNAUT -> {
				Contestant j = contestant(game.juggernaut());
				ServerPlayer p = j == null || j == b.c ? null : game.player(j);
				if (p == null || !b.fair(p)) return false;
				if (b.foe() != null && b.far(b.foe()) < 4 && b.level < 2) return false;
				b.fight(p);
				return true;
			}
			case INFECTION -> {
				if (b.c.camp != Contestant.Camp.SURVIVORS || b.foe() == null || b.far(b.foe()) > 12) return b.c.camp == Contestant.Camp.SURVIVORS && b.foe() != null && runsOrShoots(b);
				if (b.far(b.foe()) < 4 && b.health() > 0.5f) return false;
				b.run(b.foe().position());
				return true;
			}
			case KINGS -> {
				return king(b);
			}
			case FLAG -> {
				return flag(b);
			}
			case GEMS -> {
				ItemEntity near = gems.stream().filter(i -> i.isAlive() && i.level() == b.me.level()).min(java.util.Comparator.comparingDouble(b::far)).orElse(null);
				if (near == null || b.foe() != null && b.far(b.foe()) < Math.min(6, b.far(near))) return false;
				b.go(near.position(), 0.4);
				b.swat();
				return true;
			}
			case ASSASSINS -> {
				Contestant t = contestant(b.c.target);
				ServerPlayer p = t == null ? null : game.player(t);
				if (p == null || !b.fair(p) || b.foe() != null && b.foe() != p && b.far(b.foe()) < 3.5 && b.me.hurtTime > 0) return false;
				b.fight(p);
				return true;
			}
			case HOT_POTATO -> {
				ServerPlayer hot = potato == null ? null : contestant(potato) == null ? null : game.player(contestant(potato));
				if (hot == b.me) {
					if (b.foe() == null) return false;
					// Never back to whoever it came from, as long as there's someone else.
					ServerPlayer to = game.fighters().stream().filter(o -> b.fair(game.player(o)) && (!o.id.equals(potatoFrom) || game.fighters().size() < 3)).map(game::player).min(java.util.Comparator.comparingDouble(b::far)).orElse(null);
					if (to != null) b.fight(to);
				} else if (hot != null && b.far(hot) < 9 + b.level * 2) b.run(hot.position());
				else b.wander();
				return true;
			}
			case SIEGE -> {
				Mob near = monsters.stream().filter(m -> m.isAlive() && m.level() == b.me.level()).min(java.util.Comparator.comparingDouble(b::far)).orElse(null);
				if (near == null) {
					if (!b.mend()) b.roam(Vec3.atBottomCenterOf(game.center), 10);
					return true;
				}
				if (b.health() < 0.35f && b.far(near) > 4 && b.mend()) return true;
				if (b.health() < 0.25f && b.far(near) < 8 && b.level > 0) b.run(near.position());
				else b.fight(near);
				return true;
			}
			default -> {
				return false;
			}
		}
	}

	private boolean runsOrShoots(Brain b) {
		if (b.shoot(b.foe())) return true;
		if (b.mend()) return true;
		b.wander();
		return true;
	}

	/** The king keeps out of trouble. The others look after theirs first, and then go for somebody else's. */
	private boolean king(Brain b) {
		if (b.c.king) {
			if (b.foe() != null && b.far(b.foe()) < 9 && b.health() < 0.6f && b.level > 0) {
				b.run(b.foe().position());
				return true;
			}
			if (b.foe() != null && b.far(b.foe()) < 7) return false;
			if (b.c.spot != null) b.guard(b.c.spot, 5);
			return b.c.spot != null;
		}
		ServerPlayer mine = null, theirs = null;
		for (Contestant o : game.contestants.values()) {
			ServerPlayer p = o.king && o.lives > 0 ? game.player(o) : null;
			if (p == null) continue;
			if (o.team == b.c.team) mine = p;
			else if (b.fair(p) && (theirs == null || b.far(p) < b.far(theirs))) theirs = p;
		}
		if (mine != null) {
			ServerPlayer king = mine;
			ServerPlayer danger = game.fighters().stream().map(game::player).filter(p -> b.fair(p) && p.distanceTo(king) < 9).min(java.util.Comparator.comparingDouble(p -> p.distanceToSqr(king))).orElse(null);
			if (danger != null && b.far(danger) < 30) {
				b.fight(danger);
				return true;
			}
		}
		if (theirs == null || b.foe() != null && b.far(b.foe()) < 5) return false;
		b.fight(theirs);
		return true;
	}

	/** One of every three stays home. The others go and get a flag, and everyone gets their own back. */
	private boolean flag(Brain b) {
		Flag own = null, other = null;
		for (Flag f : flags) {
			if (f.team == b.c.team) {
				own = f;
				continue;
			}
			if (f.carrier != null && !f.carrier.equals(b.id)) continue;
			if (other == null || b.id.equals(f.carrier) || at(f).distanceToSqr(b.me.position()) < at(other).distanceToSqr(b.me.position()) && !b.id.equals(other.carrier)) other = f;
		}
		if (own == null) return false;
		boolean gone = own.carrier != null || own.fallen != null;
		if (other != null && b.id.equals(other.carrier)) {
			Vec3 home = Vec3.atBottomCenterOf(own.home);
			if (gone && settings().flagHome && b.me.position().distanceTo(home) < 8) b.guard(home, 5);
			else {
				b.go(home, 0.8);
				b.swat();
			}
			return true;
		}
		if (own.fallen != null && b.me.position().distanceTo(own.fallen) < 40) {
			b.go(own.fallen, 0.7);
			b.swat();
			return true;
		}
		ServerPlayer thief = own.carrier == null || contestant(own.carrier) == null ? null : game.player(contestant(own.carrier));
		if (thief != null && b.fair(thief) && b.far(thief) < 45) {
			b.fight(thief);
			return true;
		}
		if (b.foe() != null && b.far(b.foe()) < 5 && b.me.hasLineOfSight(b.foe())) return false;
		long before = game.contestants.values().stream().filter(o -> o.team == b.c.team).takeWhile(o -> o != b.c).count();
		if (before % 3 == 2 || other == null) b.guard(Vec3.atBottomCenterOf(own.home), 7);
		else b.go(at(other), 0.8);
		return true;
	}

	private static Vec3 at(Flag f) {
		return f.fallen != null ? f.fallen : Vec3.atBottomCenterOf(f.home);
	}

	// Kings

	boolean kingAlive(Contestant c) {
		return game.contestants.values().stream().anyMatch(o -> o.king && o.lives > 0 && o.team == c.team);
	}

	// Emeralds

	private ItemStack gem(int count) {
		ItemStack gem = mark(new ItemStack(Items.EMERALD, count), "gem");
		gem.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		return gem;
	}

	private void dropGems(Vec3 at, int count) {
		ServerLevel level = game.arenaLevel();
		RandomSource random = game.random();
		while (count > 0) {
			int some = Math.min(count, 5);
			count -= some;
			ItemEntity item = new ItemEntity(level, at.x, at.y + 0.5, at.z, gem(some), random.nextDouble() * 0.3 - 0.15, 0.25, random.nextDouble() * 0.3 - 0.15);
			item.setUnlimitedLifetime();
			item.setGlowingTag(true);
			item.setDefaultPickUpDelay();
			level.addFreshEntity(item);
			gems.add(item);
		}
	}

	private void tickGems() {
		if (game.clock % (settings().gemSeconds * 20) == 1) {
			gems.removeIf(item -> !item.isAlive());
			if (gems.size() < MOST_GEMS) dropGems(Vec3.atBottomCenterOf(game.supplySpot(game.arenaLevel())), 1);
		}
		if (game.clock % 5 != 0) return;
		// Fell out of the world: lost ones come back as new ones.
		if (game.starts != null) gems.stream().filter(item -> item.isAlive() && item.getY() < game.center.getY() - game.deathDepth).toList().forEach(ItemEntity::discard);
		java.util.Map<Object, Integer> now = new java.util.HashMap<>();
		game.eachFighter((c, p) -> {
			int count = 0;
			for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (marked(p.getInventory().getItem(i), "gem")) count += p.getInventory().getItem(i).getCount();
			if (marked(p.containerMenu.getCarried(), "gem")) count += p.containerMenu.getCarried().getCount();
			now.merge(c.side(), count, Integer::sum);
			// What you carry, and where the nearest loose emerald is.
			if (game.clock % 20 == 0) {
				ItemEntity nearest = null;
				for (ItemEntity item : gems) if (item.isAlive() && item.level() == p.level() && (nearest == null || item.distanceToSqr(p) < nearest.distanceToSqr(p))) nearest = item;
				game.steady(p, Component.literal("You carry " + count + (count == 1 ? " emerald" : " emeralds")).withStyle(ChatFormatting.GREEN)
					.append(Component.literal(nearest == null ? "" : "  -  nearest " + Math.round(nearest.distanceTo(p)) + " blocks " + Game.direction(p.position(), nearest.position())).withStyle(ChatFormatting.GRAY)));
			}
		});
		if (!now.equals(game.held)) {
			game.held.clear();
			game.held.putAll(now);
			game.showBoard();
		}
		now.entrySet().stream().filter(e -> e.getValue() >= settings().gemTarget).max(java.util.Map.Entry.comparingByValue()).ifPresent(e -> game.finish(Optional.of(e.getKey())));
	}

	// Assassins

	private void tickAssassins() {
		if (game.clock % 20 != 0) return;
		for (Contestant c : game.fighters()) {
			Contestant target = contestant(c.target);
			if (target == null || target.lives <= 0 || game.player(target) == null) {
				target = newTarget(c);
				if (target == null) continue;
			}
			ServerPlayer player = game.player(c);
			boolean near = target.in() && game.player(target).level() == player.level();
			// Whoever hunts you, close by, is worth knowing about too.
			boolean hunted = game.fighters().stream().anyMatch(h -> c.id.equals(h.target) && game.player(h) != null && game.player(h).level() == player.level() && game.player(h).distanceTo(player) < 20);
			game.steady(player, Component.literal("Your target: ").withStyle(ChatFormatting.GRAY).append(Component.literal(target.name).withStyle(ChatFormatting.RED, ChatFormatting.BOLD))
				.append(Component.literal(near ? "  " + Math.round(player.distanceTo(game.player(target))) + " blocks " + Game.direction(player.position(), game.player(target).position()) : "").withStyle(ChatFormatting.GRAY))
				.append(Component.literal(hunted ? "  -  your hunter is close!" : "").withStyle(ChatFormatting.GOLD)));
		}
	}

	private Contestant newTarget(Contestant c) {
		List<Contestant> choices = new ArrayList<>(game.contestants.values().stream().filter(o -> o.lives > 0 && o.against(c) && game.player(o) != null).toList());
		if (choices.size() > 1) choices.removeIf(o -> o.id.equals(c.target));
		if (choices.isEmpty()) return null;
		Contestant target = choices.get(game.random().nextInt(choices.size()));
		c.target = target.id;
		game.player(c).sendSystemMessage(Component.literal("Your target is " + target.name).withStyle(ChatFormatting.RED));
		return target;
	}

	/** Whether that was the right one. */
	void onKill(Contestant killer, Contestant victim) {
		if (settings().goal != Settings.Goal.ASSASSINS) return;
		if (victim.id.equals(killer.target)) {
			game.broadcast(Component.literal(killer.name + " killed their target!").withStyle(ChatFormatting.GOLD));
			newTarget(killer);
			game.score(killer, 1);
		} else if (game.player(killer) != null) {
			game.player(killer).sendSystemMessage(Component.literal("That wasn't your target.").withStyle(ChatFormatting.GRAY));
		}
	}

	// Hot potato

	private void give(Contestant to, Contestant from) {
		Contestant before = contestant(potato);
		if (before != null && game.player(before) != null) {
			take(game.player(before), "potato");
			Game.setModifier(game.player(before), Attributes.MOVEMENT_SPEED, CARRY, 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
			game.player(before).removeEffect(MobEffects.GLOWING);
		}
		potato = to.id;
		potatoFrom = from == null ? null : from.id;
		potatoSince = game.clock;
		ServerPlayer player = game.player(to);
		ItemStack hot = mark(new ItemStack(Items.BAKED_POTATO), "potato");
		hot.set(DataComponents.ITEM_NAME, Component.literal("Hot potato").withStyle(ChatFormatting.RED));
		player.getInventory().setItem(0, hot);
		player.getInventory().setItem(HELMET, mark(new ItemStack(Items.TNT), "potato"));
		Game.setModifier(player, Attributes.MOVEMENT_SPEED, CARRY, settings().potatoSpeed / 100.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		outline(player);
		game.title(Component.empty(), Component.literal(to.name + " has the potato!").withStyle(ChatFormatting.RED), 20);
		game.sound(SoundEvents.NOTE_BLOCK_PLING.value(), 1.6f);
	}

	/** Every hit counts, but nobody gets hurt by it. */
	void onHit(Contestant by, Contestant victim) {
		if (by == null || victim == null || !by.id.equals(potato) || !victim.in() || !by.against(victim) || game.clock - potatoSince < 10) return;
		give(victim, by);
	}

	private void tickPotato() {
		Contestant holder = contestant(potato);
		if (holder == null || holder.lives <= 0 || game.player(holder) == null || !Game.fighting(holder, game.player(holder))) {
			List<Contestant> fighters = game.fighters();
			if (fighters.isEmpty()) return;
			fuse = settings().fuseSeconds * 20;
			give(fighters.get(game.random().nextInt(fighters.size())), null);
			return;
		}
		ServerPlayer player = game.player(holder);
		if (game.clock % 20 == 0) outline(player);
		// Everyone else knows who has it and how close it is.
		if (game.clock % 20 == 0) game.eachFighter((c, p) -> {
			if (c == holder || p.level() != player.level()) return;
			game.steady(p, Component.literal(holder.name + " has the potato: " + Math.round(p.distanceTo(player)) + " blocks " + Game.direction(p.position(), player.position())).withStyle(ChatFormatting.GOLD));
		});
		fuse--;
		// The one holding it always knows how long they have.
		if (fuse > 0 && fuse % 10 == 0) game.steady(player, Component.literal("You have the potato! Hit someone  -  " + (fuse + 19) / 20 + "s").withStyle(fuse <= 100 ? ChatFormatting.RED : ChatFormatting.GOLD, ChatFormatting.BOLD));
		if (fuse > 0) {
			if (fuse % 20 == 0 && fuse <= 100) game.sound(SoundEvents.NOTE_BLOCK_HAT.value(), 1 + (100 - fuse) / 100f);
			if (game.clock % 4 == 0) player.level().sendParticles(ParticleTypes.SMOKE, player.getX(), player.getY() + 2.5, player.getZ(), 3, 0.1, 0.1, 0.1, 0.01);
			return;
		}
		player.level().sendParticles(ParticleTypes.EXPLOSION_EMITTER, player.getX(), player.getY() + 1, player.getZ(), 1, 0, 0, 0, 0);
		game.sound(SoundEvents.GENERIC_EXPLODE.value(), 1);
		game.broadcast(Component.literal("Boom! " + holder.name + " had the potato").withStyle(ChatFormatting.RED));
		Contestant from = contestant(potatoFrom);
		take(player, "potato");
		potato = null;
		if (from != null && from.in() && game.player(from) != null) game.creditKill(game.player(from), holder);
		player.hurtServer(player.level(), player.damageSources().genericKill(), Float.MAX_VALUE);
	}

	// Monsters

	/** The next of the waves that come every few minutes, on top of what the round is about. */
	void spawnWave() {
		wave++;
		int left = settings().maxMobs == Settings.NO_MOB_LIMIT ? Integer.MAX_VALUE : settings().maxMobs;
		summon(Math.min(left, settings().waveSize + (wave - 1) * settings().waveGrowth));
	}

	private List<Mob> summon(int size) {
		ServerLevel level = game.arenaLevel();
		RandomSource random = game.random();
		List<Vec3> spots = game.contestants.values().stream().map(c -> c.spot).filter(java.util.Objects::nonNull).toList();
		List<Contestant> fighters = game.fighters();
		List<Mob> mobs = new ArrayList<>();
		if (spots.isEmpty() || fighters.isEmpty()) return mobs;
		for (int i = 0; i < Math.min(size, 150); i++) {
			// On a map, half of them come from anywhere. The starting spots are always safe to stand on.
			BlockPos at = game.starts != null && random.nextBoolean() ? game.supplySpot(level) : BlockPos.containing(spots.get(random.nextInt(spots.size()))).offset(random.nextInt(3) - 1, 0, random.nextInt(3) - 1);
			Mob mob = monster(random).spawn(level, at, EntitySpawnReason.EVENT);
			if (mob == null) continue;
			// Keeps them from burning in daylight.
			if (mob.getType() == EntityTypes.SKELETON && mob.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) {
				mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
				mob.setDropChance(EquipmentSlot.HEAD, 0);
			}
			mob.setTarget(game.player(fighters.get(random.nextInt(fighters.size()))));
			mobs.add(mob);
		}
		game.title(Component.empty(), Component.literal("Monster wave " + wave + "!").withStyle(ChatFormatting.RED), 40);
		game.sound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.5f);
		return mobs;
	}

	private EntityType<? extends Mob> monster(RandomSource random) {
		return switch (settings().waveMonsters) {
			case MIXED -> wave >= 3 && random.nextInt(4) == 0 ? EntityTypes.VINDICATOR : random.nextInt(3) == 0 ? EntityTypes.SPIDER : EntityTypes.HUSK;
			case ZOMBIES -> EntityTypes.HUSK;
			case SKELETONS -> EntityTypes.SKELETON;
			case SPIDERS -> random.nextInt(4) == 0 ? EntityTypes.CAVE_SPIDER : EntityTypes.SPIDER;
			case CREEPERS -> EntityTypes.CREEPER;
			case ILLAGERS -> random.nextInt(3) == 0 ? EntityTypes.VINDICATOR : EntityTypes.PILLAGER;
			case NETHER -> random.nextInt(4) == 0 ? EntityTypes.BLAZE : random.nextInt(5) == 0 ? EntityTypes.PIGLIN_BRUTE : EntityTypes.WITHER_SKELETON;
		};
	}

	/** Whether the mob settings have nothing to say about this one. */
	boolean isPartOfSiege(Mob mob) {
		return summoning || monsters.contains(mob) || game.play instanceof Boss boss && boss.isPart(mob);
	}

	int monstersLeft() {
		return monsters.size();
	}

	private void tickSiege() {
		int before = monsters.size();
		monsters.removeIf(mob -> !mob.isAlive() || mob.isRemoved());
		if (game.starts != null) monsters.stream().filter(m -> m.getY() < game.center.getY() - game.deathDepth).toList().forEach(m -> m.hurtServer(game.arenaLevel(), m.damageSources().fellOutOfWorld(), Float.MAX_VALUE));
		if (before > 0 && monsters.isEmpty()) {
			if (wave >= settings().siegeWaves) {
				game.finish(Optional.of(Contestant.Camp.DEFENDERS));
				return;
			}
			nextWave = game.clock + settings().siegeBreak * 20;
			game.title(Component.empty(), Component.literal("Wave " + wave + " beaten!").withStyle(ChatFormatting.GREEN), 40);
			game.sound(SoundEvents.PLAYER_LEVELUP, 1);
		}
		if (monsters.isEmpty() && game.clock >= nextWave) {
			wave++;
			summoning = true;
			try {
				monsters.addAll(summon(settings().waveSize + (wave - 1) * settings().waveGrowth));
			} finally {
				summoning = false;
			}
			// Far away from everyone they'd disappear after a while, and the wave would beat itself.
			monsters.forEach(Mob::setPersistenceRequired);
			if (monsters.isEmpty()) {
				wave--;
				nextWave = game.clock + 40;
			}
		}
		if (monsters.isEmpty() || monsters.size() != before || monsters.stream().anyMatch(m -> m.hurtTime > 0)) quietSince = game.clock;
		if (game.clock - quietSince >= 400) comeCloser();
		if (game.clock % 40 != 0) return;
		List<Contestant> fighters = game.fighters();
		if (fighters.isEmpty()) return;
		for (Mob mob : monsters) {
			// Nobody has to go looking for the last few, and none of them wander off.
			if (monsters.size() <= 5) mob.addEffect(new MobEffectInstance(MobEffects.GLOWING, 60, 0, false, false));
			if (mob.getTarget() == null) mob.setTarget(game.player(Collections.min(fighters, java.util.Comparator.comparingDouble(c -> game.player(c).distanceToSqr(mob)))));
		}
	}

	/** For the play tests. */
	String lost() {
		return "quiet since " + quietSince + " of " + game.clock + ", " + game.fighters().size() + " fighters, " + monsters.stream().map(m -> m.getPlainTextName() + " at " + m.blockPosition().toShortString() + (m.hurtTime > 0 ? ", hurt" : "")).toList();
	}

	/** Spiders end up on roofs and others get lost. When nobody finds one for a while, they all come to whoever is left. */
	private void comeCloser() {
		quietSince = game.clock;
		List<Contestant> fighters = game.fighters();
		List<Vec3> spots = game.contestants.values().stream().map(c -> c.spot).filter(java.util.Objects::nonNull).toList();
		if (fighters.isEmpty()) return;
		for (Mob mob : monsters) {
			ServerPlayer p = game.player(fighters.get(game.random().nextInt(fighters.size())));
			// Close by, but not in anyone's face.
			Vec3 to = spots.stream().filter(s -> s.distanceTo(p.position()) > 5).min(java.util.Comparator.comparingDouble(s -> s.distanceToSqr(p.position()))).orElse(null);
			if (to == null) continue;
			game.arenaLevel().sendParticles(ParticleTypes.LARGE_SMOKE, mob.getX(), mob.getY() + 0.8, mob.getZ(), 10, 0.3, 0.5, 0.3, 0.02);
			mob.teleportTo(to.x + game.random().nextDouble() - 0.5, to.y, to.z + game.random().nextDouble() - 0.5);
			game.arenaLevel().sendParticles(ParticleTypes.LARGE_SMOKE, mob.getX(), mob.getY() + 0.8, mob.getZ(), 10, 0.3, 0.5, 0.3, 0.02);
			mob.setTarget(p);
		}
		game.broadcast(Component.literal(monsters.size() == 1 ? "The last monster found you!" : "The monsters found you!").withStyle(ChatFormatting.RED));
		game.sound(SoundEvents.PLAYER_TELEPORT, 0.6f);
	}

	// Whatever the goal

	/** What the bar at the top says, or null when the goal has nothing special to say. */
	String barText() {
		return switch (settings().goal) {
			case FLAG -> game.leaderText("Bring the other flag home");
			case KINGS -> settings().teamCount() > 2 ? "Kill the other kings" : "Kill the other king";
			case GEMS -> game.leaderText("Collect emeralds");
			case ASSASSINS -> game.leaderText("Find your target");
			case HOT_POTATO -> {
				Contestant holder = contestant(potato);
				yield holder == null ? "Hot potato" : holder.name + " has the potato: " + Math.max(0, (fuse + 19) / 20);
			}
			case SIEGE -> monsters.isEmpty() ? (wave == 0 ? "Get ready" : "Wave " + (wave + 1) + " in " + Math.max(0, (nextWave - game.clock + 19) / 20))
				: "Wave " + wave + " of " + settings().siegeWaves + ": " + monsters.size() + (monsters.size() == 1 ? " monster left" : " monsters left");
			default -> null;
		};
	}

	float potatoProgress() {
		return Math.clamp((float) fuse / (settings().fuseSeconds * 20), 0f, 1f);
	}

	/** Called while the player still has their items. */
	void beforeDeath(Contestant c, ServerPlayer player) {
		dropFlag(c, player);
		int count = take(player, "gem");
		if (count > 0) {
			boolean lost = game.starts != null && player.getY() < game.center.getY() - 8 || player.getY() < player.level().getMinY();
			dropGems(lost ? Vec3.atBottomCenterOf(game.supplySpot(game.arenaLevel())) : player.position(), count);
		}
		take(player, "potato");
	}

	/** Takes everything that belongs to the goal from players again. */
	void end() {
		for (Flag flag : flags) if (flag.carrier != null || flag.fallen != null) giveBack(flag);
		game.eachContestant((c, p) -> {
			for (String mark : List.of("gem", "flag", "potato", "tool", "gold")) take(p, mark);
		});
		gems.stream().filter(ItemEntity::isAlive).forEach(ItemEntity::discard);
		gems.clear();
		flags.clear();
		monsters.clear();
		guests.clear();
		potato = null;
	}

	static void clearModifiers(ServerPlayer player) {
		Game.setModifier(player, Attributes.MOVEMENT_SPEED, CARRY, 0, AttributeModifier.Operation.ADD_VALUE);
		Game.setModifier(player, Attributes.SCALE, Play.SIZE, 0, AttributeModifier.Operation.ADD_VALUE);
	}
}
