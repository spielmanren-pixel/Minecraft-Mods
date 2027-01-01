package dev.matchpoint;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Bed Wars. Every team has an island with a bed, and comes back for as long as that bed stands. Iron and gold from the
 * forge, diamonds and emeralds from the islands in between buy everything else. The last team left wins.
 */
final class BedWars extends Play {
	/** The first letter of every team, in the order of their colors. Gray has an S, since green came first. */
	static final String LETTERS = "RBGYAWPSOU";

	/** What things cost. */
	enum Coin {
		IRON("Iron", "iron_ingot", ChatFormatting.WHITE), GOLD("Gold", "gold_ingot", ChatFormatting.GOLD), DIAMOND("Diamond", "diamond", ChatFormatting.AQUA), EMERALD("Emerald", "emerald", ChatFormatting.DARK_GREEN);

		final String label, id;
		final ChatFormatting color;

		Coin(String label, String id, ChatFormatting color) {
			this.label = label;
			this.id = id;
			this.color = color;
		}

		Item item() {
			return Play.item(id);
		}

		String many(int n) {
			return n + " " + label + (n == 1 || this == IRON || this == GOLD ? "" : "s");
		}
	}

	/** What happens to everyone as the game goes on, and after how many seconds. */
	enum Stage {
		DIAMOND2("Diamond II", 360), EMERALD2("Emerald II", 720), DIAMOND3("Diamond III", 1080), EMERALD3("Emerald III", 1440), BEDS("Bed gone", 1800), DRAGONS("Sudden Death", 2400), OVER("Game End", 3000);

		final String label;
		final int seconds;

		Stage(String label, int seconds) {
			this.label = label;
			this.seconds = seconds;
		}
	}

	/** Waits on an island for the first enemy who comes close. */
	enum Trap {
		BLIND("It's a trap!", "Blindness and Slowness for 8 seconds.", "tripwire_hook"), COUNTER("Counter-Offensive Trap", "Speed and Jump Boost for your team near your base, for 15 seconds.", "feather"),
		ALARM("Reveal Trap", "Shows invisible players, with their name and team.", "redstone_torch"), FATIGUE("Miner Fatigue Trap", "Mining Fatigue for 10 seconds.", "iron_pickaxe"),
		ILLUSION("Illusion Trap", "Sends the first enemy back to their own base.", "ender_eye");

		final String label, about, icon;

		Trap(String label, String about, String icon) {
			this.label = label;
			this.about = about;
			this.icon = icon;
		}
	}

	static final class Team {
		final int index;
		/** Whose island they're on. Their own, until teams trade. */
		int island;
		boolean bed = true;
		/** They bought it back once already. */
		boolean rebought;
		boolean gone;
		boolean pool;
		int sharp, armor, haste, forge, boots;
		/** Bought once a game: a trap that sends someone home. */
		boolean illusion;
		final List<Trap> traps = new ArrayList<>();
		int trapReady;
		/** What someone on it said to do, and whether a bot has answered. */
		BedCompass.Told told;
		boolean answered;

		Team(int index) {
			this.index = index;
			island = index;
		}

		String name() {
			return Game.TEAM_NAMES.get(index);
		}

		ChatFormatting color() {
			return Game.TEAM_CHAT.get(index);
		}

		/** Like "R Red", the way it's written at the side. */
		MutableComponent lettered() {
			return Component.literal(LETTERS.charAt(index) + " ").withStyle(color(), ChatFormatting.BOLD);
		}

		MutableComponent shown() {
			return Component.literal(name()).withStyle(color(), ChatFormatting.BOLD);
		}
	}

	/** What someone keeps when they die, and what they've done. */
	static final class Kit {
		/** 0 is leather, then chain, iron and diamond. */
		int armor;
		boolean shears;
		int pick, axe;
		int kills, finals, beds;
		int milkUntil;
		/** Hits that don't count, and until when. */
		int mirror, mirrorUntil;
		/** How often they bought something there's only so much of. */
		final Map<String, Integer> bought = new HashMap<>();
		/** The team their compass looks for, or -1 for their own bed. */
		int tracks = -1;
		int lastThrow = -20;
		/** How often they came back without a bed. */
		int extra;
		final Map<Coin, Integer> spent = new EnumMap<>(Coin.class);
	}

	/** Something that keeps making iron, gold, diamonds or emeralds. */
	final class Gen {
		final Vec3 at;
		Team team;
		final int island;
		final Coin coin;
		int have;
		double wait;
		ItemEntity shown;
		Entity block, title, count, tier;
		float turn;

		Gen(Vec3 at, Team team, Coin coin) {
			this.at = at;
			this.team = team;
			this.coin = coin;
			island = team == null ? -1 : team.island;
		}

		int tier() {
			return coin == Coin.DIAMOND ? reached(Stage.DIAMOND3) ? 3 : reached(Stage.DIAMOND2) ? 2 : 1 : coin == Coin.EMERALD && team == null ? reached(Stage.EMERALD3) ? 3 : reached(Stage.EMERALD2) ? 2 : 1 : 1;
		}

		int most() {
			return switch (coin) {
				case IRON -> 48;
				case GOLD -> 16;
				case DIAMOND -> perTeam() >= 3 ? 8 : 4;
				case EMERALD -> perTeam() >= 3 ? 6 : 2;
			};
		}

		/** Seconds for one. */
		double every() {
			double pace = settings().bedSpeed.factor;
			if (team == null) return (coin == Coin.DIAMOND ? new double[] {30, 23, 12} : perTeam() >= 3 ? new double[] {55, 40, 27} : new double[] {65, 50, 35})[tier() - 1] / Math.min(pace, 3);
			double forge = new double[] {1, 1.5, 2, 2, 3}[team.forge];
			boolean many = perTeam() >= 3;
			return switch (coin) {
				case IRON -> (many ? 0.5 : 2 / 3.0) / (pace * forge);
				case GOLD -> (many ? 5 : 7.5) / (pace * forge);
				default -> team.forge < 3 ? Double.MAX_VALUE : (perTeam() >= 3 ? team.forge > 3 ? 27 : 55 : team.forge > 3 ? 35 : 65) / Math.min(pace, 3);
			};
		}

		void tick() {
			if (team != null && team.gone && game.contested) return;
			if (wait == 0) wait = every() * 20;
			wait = Math.min(wait, every() * 20);
			if (--wait <= 0) {
				// What's left over counts for the next one, so it never falls behind.
				double each = every() * 20;
				int more = 0;
				while (wait <= 0 && more < 64) {
					wait += each;
					more++;
				}
				if (have < most()) {
					have = Math.min(most(), have + more);
					show();
				}
			}
			if (game.clock % 3 == 0 && have > 0) collect();
			if (team == null && game.clock % 2 == 0) spin();
			if (team == null && game.clock % 20 == 0) label();
		}

		/** Whoever stands on it gets all of it. At the forge, every teammate who's there gets as much iron and gold, but only one gets the emeralds. */
		private void collect() {
			List<ServerPlayer> near = new ArrayList<>();
			game.eachFighter((c, p) -> {
				if (p.isAlive() && Math.abs(p.getX() - at.x) < 1.6 && Math.abs(p.getZ() - at.z) < 1.6 && p.getY() > at.y - 1.2 && p.getY() < at.y + 2.4) near.add(p);
			});
			if (near.isEmpty()) return;
			near.sort(Comparator.comparingDouble(p -> p.distanceToSqr(at)));
			ServerPlayer first = near.getFirst();
			int side = team(first).index, most = 0;
			for (ServerPlayer p : near) {
				if (p != first && (team == null || coin == Coin.EMERALD || !settings().bedShare || team(p).index != side)) continue;
				ItemStack stack = new ItemStack(coin.item(), have);
				p.getInventory().add(stack);
				int got = have - stack.getCount();
				if (got <= 0) continue;
				most = Math.max(most, got);
				if (shown != null && p == first) p.take(shown, got);
				if (coin == Coin.DIAMOND || coin == Coin.EMERALD) p.sendSystemMessage(Component.literal("+" + coin.many(got)).withStyle(coin.color));
				Game.soundFor(p, SoundEvents.ITEM_PICKUP, 1.6f);
			}
			if (most == 0) return;
			have -= most;
			if (shown != null) shown.discard();
			shown = null;
			show();
		}

		private void show() {
			if (have <= 0) return;
			if (shown != null && !shown.isRemoved()) {
				shown.setItem(new ItemStack(coin.item(), have));
				if (shown.position().distanceToSqr(at) > 2) shown.teleportTo(at.x, at.y + 0.1, at.z);
				return;
			}
			ServerLevel level = game.arenaLevel();
			shown = new ItemEntity(level, at.x, at.y + 0.1, at.z, new ItemStack(coin.item(), have), 0, 0, 0);
			shown.setNeverPickUp();
			shown.setUnlimitedLifetime();
			level.addFreshEntity(shown);
		}

		void build() {
			if (team != null) return;
			ServerLevel level = game.arenaLevel();
			block = keep(Displays.block(level, at.add(0, 2.2, 0), (coin == Coin.DIAMOND ? Blocks.DIAMOND_BLOCK : Blocks.EMERALD_BLOCK).defaultBlockState(), 0.7f));
			title = keep(Displays.text(level, at.add(0, 3.55, 0), Component.literal(coin.label).withStyle(coin.color, ChatFormatting.BOLD), 1.1f));
			label();
		}

		private void spin() {
			if (block == null) return;
			turn += 9;
			block.snapTo(at.x, at.y + 2.2 + Math.sin(game.clock / 14.0) * 0.2, at.z, turn, 0);
		}

		private void label() {
			Component up = Component.literal("Tier ").withStyle(ChatFormatting.YELLOW).append(Component.literal("I".repeat(tier())).withStyle(ChatFormatting.RED));
			int in = Math.max(1, (int) Math.ceil(wait / 20));
			Component words = Component.literal("Spawns in ").withStyle(ChatFormatting.YELLOW).append(Component.literal(String.valueOf(in)).withStyle(ChatFormatting.RED)).append(in == 1 ? " second" : " seconds");
			if (tier == null || tier.isRemoved()) tier = keep(Displays.text(game.arenaLevel(), at.add(0, 3.95, 0), up, 0.8f));
			else Displays.say(tier, up);
			if (count == null || count.isRemoved()) count = keep(Displays.text(game.arenaLevel(), at.add(0, 3.2, 0), words, 0.8f));
			else Displays.say(count, words);
		}
	}

	/** Something in the air: a bridge egg or a bedbug. */
	private static final class Flying {
		final Contestant by;
		final String what;
		Vec3 at, speed;
		final double gravity;
		final int since;
		Entity shown;

		Flying(Contestant by, String what, Vec3 at, Vec3 speed, double gravity, int since) {
			this.by = by;
			this.what = what;
			this.at = at;
			this.speed = speed;
			this.gravity = gravity;
			this.since = since;
		}
	}

	private record Lit(PrimedTnt tnt, Contestant by, boolean mega) {
	}

	private static final class Dragon {
		final Mob dragon;
		final Team team;
		Vec3 speed = Vec3.ZERO;

		Dragon(Mob dragon, Team team) {
			this.dragon = dragon;
			this.team = team;
		}
	}

	private static BedPlan.Theme lastTheme;
	/** What the shop only sells some weeks. */
	final BedExtras extras = new BedExtras(this);

	BedPlan plan;
	final List<Team> teams = new ArrayList<>();
	final Map<UUID, Kit> kits = new HashMap<>();
	final List<Gen> gens = new ArrayList<>();
	private final List<AABB> zones = new ArrayList<>();
	/** Everything that was there before anyone built anything. Nobody can break it. */
	final LongOpenHashSet ours = new LongOpenHashSet();
	private final List<Entity> made = new ArrayList<>();
	/** Who sells what, and for whom. */
	private final Map<UUID, Boolean> sellers = new HashMap<>();
	private final List<Flying> flying = new ArrayList<>();
	private final List<Lit> lit = new ArrayList<>();
	private final List<Entity> balls = new ArrayList<>();
	/** Golems and bedbugs: whose they are and when they go. */
	private final Map<Mob, Contestant> helpers = new HashMap<>();
	private final Map<Mob, Integer> helpersUntil = new HashMap<>();
	private final List<Dragon> dragons = new ArrayList<>();
	private final List<Runnable> building = new ArrayList<>();
	private final Map<UUID, Component> notes = new HashMap<>();
	private final Set<UUID> hidden = new HashSet<>();
	private int stage;
	final BedRules rules = new BedRules(this);
	private boolean over;

	BedWars(Game game) {
		super(game);
	}

	// Getting ready

	/** How many teams there are for so many players. */
	static int teams(Settings s, int players) {
		if (s.bedLineup.teams > 0) return s.bedLineup.teams;
		if (players <= 5) return Math.max(2, players);
		return players <= 10 ? (players + 1) / 2 : 4;
	}

	/** Where everything will be in a game with these settings. Islands that are a surprise are only drawn from the hat once. */
	static BedPlan plan(Game game, Settings s, int players) {
		int teams = s.againstBots() && s.bedLineup.teams == 0 ? 2 : teams(s, players);
		OwnMaps.Own own = s.bedTheme == BedPlan.Theme.OWN ? game.ownMaps.find(s.bedMap) : null;
		if (own != null && BedOwn.beds(own) > 1) return new BedPlan(new BedOwn(own, teams));
		BedPlan.Theme theme = s.bedTheme;
		if (!BedPlan.BUILT.contains(theme)) {
			if (game.nextIslands == null) {
				List<BedPlan.Theme> all = new ArrayList<>(BedPlan.BUILT);
				all.remove(lastTheme);
				game.nextIslands = all.get(game.random().nextInt(all.size()));
			}
			theme = game.nextIslands;
		}
		return new BedPlan(teams, theme, s.bedBridges);
	}

	@Override
	void settle(Settings s) {
		int players = (int) game.contestantsHere();
		s.pvp = true;
		s.building = true;
		s.hunger = false;
		s.fallDamage = true;
		s.borderMinutes = 0;
		s.supplyMinutes = 0;
		s.fightMinutes = 0;
		s.graceSeconds = 0;
		s.respawnSeconds = s.bedRespawn;
		s.dropLoot = false;
		s.autoArmor = false;
		s.glowDrops = false;
		s.mobGriefing = true;
		s.friendlyFire = false;
		s.noCooldown = s.noCooldown || s.oldCombat();
		s.teamChatDefault |= players > s.teams;
		if (s.difficulty == Settings.Difficulty.PEACEFUL) s.difficulty = Settings.Difficulty.EASY;
		plan = plan(game, s, players);
		s.teams = plan.teams;
		if (plan.theme == game.nextIslands) {
			lastTheme = plan.theme;
			game.nextIslands = null;
		}
		for (int i = 0; i < plan.teams; i++) teams.add(new Team(i));
	}

	/** The map whose sky, colors and time of day fit these islands. */
	ArenaMap look() {
		return switch (plan.theme) {
			case OASIS, COVE -> ArenaMap.CASTLE;
			case FROST -> ArenaMap.SNOW_TOWER;
			case RUINS -> ArenaMap.JUNGLE;
			case EMBER -> ArenaMap.ROOFTOPS;
			case ENDLESS -> ArenaMap.GLASS_BRIDGE;
			case CANDY -> ArenaMap.SKY_ISLANDS;
			case PUMPKIN -> ArenaMap.HAUNTED_MANOR;
			case NEON -> ArenaMap.ROOFTOPS;
			case COPPER -> ArenaMap.TOWN;
			case OWN -> ArenaMap.OWN;
			default -> ArenaMap.SKY_RING;
		};
	}

	/** The air of some islands, where it's not like any map's. */
	String biome() {
		return switch (plan.theme) {
			case EMBER -> "crimson_forest";
			case ENDLESS -> "the_end";
			case OASIS -> "lukewarm_ocean";
			case COVE -> "warm_ocean";
			default -> null;
		};
	}

	/** The time of day that suits these islands. Ice looks best at noon. */
	int time() {
		return plan.theme == BedPlan.Theme.FROST ? 6000 : look().time();
	}

	@Override
	int radius(int players) {
		return plan.radius();
	}

	/** The map is there: from now on this is what nobody can break. */
	void built(long[] blocks) {
		for (long pos : blocks) ours.add(pos);
	}

	Vec3 spot(Team t, BedPlan.Spot on) {
		return Vec3.atBottomCenterOf(block(t, on));
	}

	BlockPos block(Team t, BedPlan.Spot on) {
		return at(plan.at(t.island, on));
	}

	/** Counted from the middle of the map. */
	BlockPos at(int[] spot) {
		return game.center.offset(spot[0], spot[1], spot[2]);
	}

	@Override
	Vec3 startAt(Contestant c) {
		Team t = teams.get(Math.clamp(c.team, 0, teams.size() - 1));
		List<Contestant> mates = game.contestants.values().stream().filter(o -> o.team == c.team).toList();
		return Vec3.atBottomCenterOf(at(plan.start(t.island, Math.max(0, mates.indexOf(c)))));
	}

	@Override
	Vec3 backAt(Contestant c) {
		return spot(team(c), BedPlan.Spot.SPAWN);
	}

	Team team(Contestant c) {
		return teams.get(Math.clamp(c.team, 0, teams.size() - 1));
	}

	Team team(ServerPlayer p) {
		Contestant c = game.contestants.get(p.getUUID());
		return c == null ? teams.getFirst() : team(c);
	}

	Kit kit(ServerPlayer p) {
		return kits.computeIfAbsent(p.getUUID(), id -> new Kit());
	}

	private int each;

	/** How many a team is meant to have, for the prices: from three on, upgrades cost more. */
	int perTeam() {
		if (each == 0 || every(200)) each = countEach();
		return each;
	}

	private int countEach() {
		int most = 1;
		for (Team t : teams) most = Math.max(most, (int) game.contestants.values().stream().filter(c -> c.team == t.index).count());
		return settings().bedLineup.size > 0 ? Math.max(settings().bedLineup.size, most) : most;
	}

	private Entity keep(Entity e) {
		if (e != null) made.add(e);
		return e;
	}

	@Override
	void start() {
		ServerLevel level = game.arenaLevel();
		for (Team t : teams) {
			Vec3 forge = spot(t, BedPlan.Spot.FORGE);
			gens.add(new Gen(forge.add(-0.35, 0, 0), t, Coin.IRON));
			gens.add(new Gen(forge.add(0.35, 0, 0), t, Coin.GOLD));
			gens.add(new Gen(forge.add(0, 0, 0.35), t, Coin.EMERALD));
			zone(forge, 2.5, 4);
			zone(spot(t, BedPlan.Spot.SPAWN), 1.5, 3);
			seller(t, BedPlan.Spot.SHOP, true);
			if (settings().bedUpgrades || settings().bedRebuy) seller(t, BedPlan.Spot.UPGRADES, false);
			for (BedPlan.Spot box : List.of(BedPlan.Spot.CHEST, BedPlan.Spot.ENDER)) keep(Displays.text(level, spot(t, box).add(0, 1.35, 0), Component.literal("PUNCH TO\nDEPOSIT").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), 0.6f));
			boolean empty = game.contestants.values().stream().noneMatch(c -> c.team == t.index);
			if (empty && game.contested) {
				t.bed = false;
				t.gone = true;
				removeBed(t);
			} else cover(t);
		}
		for (int[] d : plan.diamonds) gens.add(new Gen(Vec3.atBottomCenterOf(at(d)), null, Coin.DIAMOND));
		for (int[] e : plan.emeralds) gens.add(new Gen(Vec3.atBottomCenterOf(at(e)), null, Coin.EMERALD));
		for (Gen g : gens) {
			g.build();
			if (g.team == null) zone(g.at, 2.5, 5);
		}
		game.eachFighter((c, p) -> {
			if (settings().bedStart == Settings.BedStart.NOTHING) return;
			boolean rich = settings().bedStart == Settings.BedStart.RICH;
			Game.hand(p, new ItemStack(Coin.IRON.item(), rich ? 64 : 24));
			Game.hand(p, new ItemStack(Coin.GOLD.item(), rich ? 32 : 6));
			if (!rich) return;
			Game.hand(p, new ItemStack(Coin.DIAMOND.item(), 8));
			Game.hand(p, new ItemStack(Coin.EMERALD.item(), 4));
		});
		rules.start();
		level.playSound(null, game.center, SoundEvents.ENDER_DRAGON_GROWL, net.minecraft.sounds.SoundSource.PLAYERS, 0.4f, 1.6f);
	}

	private void zone(Vec3 at, double wide, double high) {
		zones.add(new AABB(at.x - wide, at.y - 1, at.z - wide, at.x + wide, at.y + high, at.z + wide));
	}

	private void seller(Team t, BedPlan.Spot on, boolean shop) {
		Vec3 at = spot(t, on);
		zone(at, 1.5, 3);
		stand(at, Game.yawTowards(at, plan.own != null ? spot(t, BedPlan.Spot.SPAWN) : Vec3.atBottomCenterOf(at(new int[] {plan.bases.get(t.index).atX(0, on.z), 0, plan.bases.get(t.index).atZ(0, on.z)}))), shop).forEach(this::keep);
	}

	/** A shopkeeper with the words above. */
	List<Entity> stand(Vec3 at, float yaw, boolean shop) {
		ServerLevel level = game.arenaLevel();
		CompoundTag tag = new CompoundTag();
		tag.putString("id", "minecraft:villager");
		tag.store("Pos", Vec3.CODEC, at);
		tag.putBoolean("NoAI", true);
		tag.putBoolean("Silent", true);
		tag.putBoolean("Invulnerable", true);
		tag.putBoolean("NoGravity", true);
		tag.putBoolean("PersistenceRequired", true);
		CompoundTag looks = new CompoundTag();
		looks.putString("type", switch (plan.theme) {
			case OASIS -> "minecraft:desert";
			case FROST -> "minecraft:snow";
			case RUINS -> "minecraft:jungle";
			case EMBER -> "minecraft:savanna";
			case ENDLESS -> "minecraft:swamp";
			case COVE -> "minecraft:desert";
			default -> "minecraft:plains";
		});
		looks.putString("profession", shop ? "minecraft:weaponsmith" : "minecraft:librarian");
		looks.putInt("level", 5);
		tag.put("VillagerData", looks);
		Entity made = EntityType.loadEntityRecursive(tag, level, new EntitySpawnRequest(EntitySpawnReason.TRIGGERED, false), e -> {
			e.snapTo(at.x, at.y, at.z, yaw, 0);
			return e;
		});
		if (!(made instanceof Mob mob)) return List.of();
		game.goals.guests.add(mob);
		if (!level.addFreshEntity(mob)) return List.of();
		mob.setYHeadRot(yaw);
		mob.setYBodyRot(yaw);
		sellers.put(mob.getUUID(), shop);
		List<Entity> all = new ArrayList<>(List.of(mob));
		all.add(Displays.text(level, at.add(0, 2.55, 0), Component.literal(shop ? "ITEM SHOP" : perTeam() > 1 ? "TEAM UPGRADES" : "SOLO UPGRADES").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), 0.75f));
		all.add(Displays.text(level, at.add(0, 2.25, 0), Component.literal("RIGHT CLICK").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD), 0.6f));
		all.removeIf(java.util.Objects::isNull);
		return all;
	}

	/** Puts something around every bed before the game begins, when that was chosen. */
	private void cover(Team t) {
		if (settings().bedCover == Settings.BedCover.NONE) return;
		boolean fort = settings().bedCover == Settings.BedCover.FORT;
		BlockPos foot = block(t, BedPlan.Spot.FOOT), head = block(t, BedPlan.Spot.HEAD);
		int layers = fort ? 3 : 1;
		Block wool = Play.block(BedMaps.COLORS[t.index] + "_wool");
		Block[] what = fort ? new Block[] {Blocks.OAK_PLANKS, wool, Blocks.END_STONE} : new Block[] {wool};
		for (int dx = -layers; dx <= layers; dx++) for (int dz = -layers; dz <= layers; dz++) for (int dy = 0; dy <= layers; dy++) for (BlockPos half : List.of(foot, head)) {
			BlockPos pos = half.offset(dx, dy, dz);
			int far = Math.min(Math.abs(pos.getX() - foot.getX()) + Math.abs(pos.getZ() - foot.getZ()), Math.abs(pos.getX() - head.getX()) + Math.abs(pos.getZ() - head.getZ())) + dy;
			if (far < 1 || far > layers || !game.arenaLevel().getBlockState(pos).isAir()) continue;
			set(pos, what[far - 1]);
			ours.remove(pos.asLong());
		}
	}

	// What it looks like

	@Override
	String subtitle() {
		return "";
	}

	/** How many seconds the owner skipped to see what comes next. */
	private int skipped;

	private int left(Stage s) {
		return (int) Math.max(0, Math.round(s.seconds * settings().bedPace.factor) - game.clock / 20 - skipped);
	}

	/** For the owner: the next thing that happens to everyone comes in 3 seconds. */
	void hurry() {
		Stage s = next();
		if (s != null) skipped += Math.max(0, left(s) - 3);
	}

	/** For the owner: every bed but the one of this team is gone. */
	void breakBeds(int but) {
		for (Team t : teams) if (t.index != but) breakBed(t, null);
	}

	boolean reached(Stage s) {
		return stage > s.ordinal();
	}

	private Stage next() {
		for (Stage s : Stage.values()) if (s.ordinal() >= stage && applies(s)) return s;
		return null;
	}

	private boolean applies(Stage s) {
		return s == Stage.BEDS ? settings().bedGone : s != Stage.DRAGONS || settings().bedDragons;
	}

	@Override
	String barText() {
		Stage s = next();
		return s == null ? "Last team left wins" : s.label + " in " + Game.clockText(left(s) * 20);
	}

	@Override
	float progress() {
		Stage s = next();
		if (s == null) return 1;
		int before = 0;
		for (Stage o : Stage.values()) if (o.ordinal() < s.ordinal() && applies(o)) before = o.seconds;
		return (float) Math.clamp(left(s) / ((s.seconds - before) * settings().bedPace.factor), 0.0, 1.0);
	}

	@Override
	String mark(Contestant c) {
		return kitOf(c).finals > 0 ? kitOf(c).finals + " final" : "";
	}

	@Override
	String score(Contestant c) {
		Kit k = kitOf(c);
		return k.beds + (k.beds == 1 ? " bed, " : " beds, ") + k.finals + (k.finals == 1 ? " final kill" : " final kills");
	}

	Kit kitOf(Contestant c) {
		return kits.computeIfAbsent(c.id, id -> new Kit());
	}

	private Component standing(Team t, boolean yours) {
		List<Contestant> all = game.contestants.values().stream().filter(c -> c.team == t.index).toList();
		long in = all.stream().filter(c -> c.lives > 0).count();
		MutableComponent line = t.lettered().append(Component.literal(t.name() + ": ").withStyle(st -> st.withColor(ChatFormatting.WHITE).withBold(false)));
		line.append(t.bed && !t.gone ? Component.literal("\u2714").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD) : in > 0 && !t.gone ? Component.literal(String.valueOf(in)).withStyle(st -> st.withColor(ChatFormatting.GREEN).withBold(false)) : Component.literal("\u2718").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
		return yours ? line.append(Component.literal(" YOU").withStyle(st -> st.withColor(ChatFormatting.GRAY).withBold(false))) : line;
	}

	private static Board.Row row(String key, int order, Component text) {
		return new Board.Row(key, order, text, Component.empty());
	}

	private static Component number(String what, int n) {
		return Component.literal(what + ": ").withStyle(ChatFormatting.WHITE).append(Component.literal(String.valueOf(n)).withStyle(ChatFormatting.GREEN));
	}

	/** The next thing to happen, and how every team is doing. */
	@Override
	List<Board.Row> board() {
		List<Board.Row> rows = new ArrayList<>();
		rows.add(row("~date", 100, Component.literal(java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("MM/dd/yy", Locale.ROOT))).withStyle(ChatFormatting.GRAY)));
		rows.add(row("~gap", 99, Component.empty()));
		Stage s = next();
		if (s != null) {
			rows.add(row("~next", 98, Component.literal(s.label + " in ").withStyle(ChatFormatting.WHITE).append(Component.literal(Game.clockText(left(s) * 20)).withStyle(ChatFormatting.GREEN))));
			rows.add(row("~gap2", 97, Component.empty()));
		}
		for (Team t : teams) rows.add(row("~team" + t.index, 90 - t.index, standing(t, false)));
		if (teams.size() <= 4) {
			rows.add(row("~gap3", 60, Component.empty()));
			rows.add(row("~kills", 59, number("Kills", 0)));
			rows.add(row("~finals", 58, number("Final Kills", 0)));
			rows.add(row("~beds", 57, number("Beds Broken", 0)));
		}
		return rows;
	}

	@Override
	List<Board.Row> board(ServerPlayer p) {
		Contestant c = game.contestants.get(p.getUUID());
		if (c == null) return List.of();
		Kit k = kitOf(c);
		List<Board.Row> rows = new ArrayList<>();
		rows.add(row("~team" + team(c).index, 90 - team(c).index, standing(team(c), true)));
		if (teams.size() <= 4) {
			rows.add(row("~kills", 59, number("Kills", k.kills - k.finals)));
			rows.add(row("~finals", 58, number("Final Kills", k.finals)));
			rows.add(row("~beds", 57, number("Beds Broken", k.beds)));
		}
		return rows;
	}

	@Override
	boolean plain() {
		return true;
	}

	@Override
	Component backText() {
		return Component.literal("RESPAWNED!").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD);
	}

	// The round

	private final Map<UUID, BedBrain> bots = new HashMap<>();

	@Override
	boolean bot(Brain b) {
		bots.computeIfAbsent(b.id, id -> new BedBrain(this, b)).play();
		return true;
	}

	/** What was there from the start can't be broken, so there's no way through it. */
	@Override
	boolean firm(BlockPos at) {
		return ours.contains(at.asLong());
	}

	@Override
	GameType mode() {
		return GameType.SURVIVAL;
	}

	@Override
	void tick() {
		tickStages();
		for (Gen g : gens) g.tick();
		tickFlying();
		extras.tick();
		rules.tick();
		tickTnt();
		tickBuilding();
		if (every(5)) game.eachFighter((c, p) -> {
			if (p.isAlive()) dress(c, p);
		});
		if (every(10)) {
			tickIslands();
			tickHelpers();
			tickHidden();
			tickDead();
		}
		tickDragons();
		if (every(20)) {
			BedCompass.tick(this);
			game.showBoard();
		}
	}

	private void tickStages() {
		if (stage >= Stage.values().length) return;
		Stage s = Stage.values()[stage];
		if (applies(s) && left(s) > 0) {
			int left = left(s);
			if (every(20) && (s == Stage.BEDS || s == Stage.DRAGONS || s == Stage.OVER) && (left == 60 || left == 30 || left == 10)) game.broadcast(Component.literal(s.label + " in " + left + " seconds!").withStyle(ChatFormatting.RED));
			return;
		}
		stage++;
		if (!applies(s)) return;
		switch (s) {
			case DIAMOND2, DIAMOND3 -> upgraded(Coin.DIAMOND, s == Stage.DIAMOND2 ? "II" : "III");
			case EMERALD2, EMERALD3 -> upgraded(Coin.EMERALD, s == Stage.EMERALD2 ? "II" : "III");
			case BEDS -> {
				for (Team t : teams) {
					if (!t.bed) continue;
					t.bed = false;
					removeBed(t);
				}
				lost("All beds have been destroyed!");
				game.title(Component.literal("BED DESTROYED!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Component.literal("All beds have been destroyed!").withStyle(ChatFormatting.WHITE), 60);
				game.sound(SoundEvents.WITHER_DEATH, 1);
			}
			case DRAGONS -> {
				game.title(Component.literal("Sudden Death").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Component.empty(), 60);
				game.sound(SoundEvents.ENDER_DRAGON_GROWL, 1);
				for (Team t : teams) {
					if (t.gone || standing(t) == 0 && game.contested) continue;
					release(t);
					game.broadcast(Component.literal("SUDDEN DEATH: ").withStyle(ChatFormatting.RED).append(Component.literal("+1 " + t.name() + " Dragon!").withStyle(t.color())));
				}
			}
			case OVER -> {
				over = true;
				game.finishNow();
			}
		}
	}

	private void upgraded(Coin coin, String tier) {
		game.broadcast(Component.literal(coin.label + " Generators").withStyle(coin.color).append(Component.literal(" have been upgraded to Tier ").withStyle(ChatFormatting.YELLOW)).append(Component.literal(tier).withStyle(ChatFormatting.RED)));
	}

	long standing(Team t) {
		return game.contestants.values().stream().filter(c -> c.team == t.index && c.lives > 0).count();
	}

	@Override
	void end() {
		for (Entity e : made) if (!e.isRemoved()) e.discard();
		made.clear();
		for (Gen g : gens) if (g.shown != null) g.shown.discard();
		gens.clear();
		for (Flying f : flying) Displays.remove(f.shown);
		flying.clear();
		for (Lit l : lit) l.tnt.discard();
		for (Entity ball : balls) ball.discard();
		balls.clear();
		lit.clear();
		helpers.keySet().forEach(Entity::discard);
		helpers.clear();
		for (Dragon d : dragons) d.dragon.discard();
		dragons.clear();
		extras.end();
		building.clear();
		for (ServerPlayer p : game.server.getPlayerList().getPlayers()) if (p.containerMenu instanceof BedShop) p.closeContainer();
	}

	// Beds

	void removeBed(Team t) {
		for (BedPlan.Spot half : List.of(BedPlan.Spot.FOOT, BedPlan.Spot.HEAD)) set(block(t, half), Blocks.AIR);
	}

	private Team bedAt(BlockPos pos) {
		for (Team t : teams) if (pos.equals(block(t, BedPlan.Spot.FOOT)) || pos.equals(block(t, BedPlan.Spot.HEAD))) return t;
		return null;
	}

	private void lost(String text) {
		game.broadcast(Component.empty());
		game.broadcast(Component.literal("BED DESTRUCTION > ").withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD).append(Component.literal(text).withStyle(s -> s.withColor(ChatFormatting.GRAY).withBold(false))));
		game.broadcast(Component.empty());
	}

	void breakBed(Team t, Contestant by) {
		if (!t.bed) return;
		t.bed = false;
		removeBed(t);
		Vec3 at = spot(t, BedPlan.Spot.HEAD);
		noise(at, "entity.generic.explode", 1, 1.4f);
		game.arenaLevel().sendParticles(ParticleTypes.POOF, at.x, at.y + 0.5, at.z, 40, 0.6, 0.4, 0.6, 0.05);
		if (by != null) {
			for (Contestant c : game.contestants.values()) if (c.team == t.index) c.bedless = true;
			kitOf(by).beds++;
			by.beds++;
			game.bedBroken(by);
		}
		t.traps.clear();
		for (ServerPlayer p : game.server.getPlayerList().getPlayers()) {
			Contestant c = game.contestants.get(p.getUUID());
			boolean own = c != null && c.team == t.index;
			MutableComponent line = Component.literal("BED DESTRUCTION > ").withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD).append(Component.literal(own ? "Your Bed" : t.name() + " Bed").withStyle(s -> s.withColor(own ? ChatFormatting.GRAY : t.color()).withBold(false)));
			line.append(Component.literal(by == null ? " was destroyed!" : " was destroyed by ").withStyle(s -> s.withColor(ChatFormatting.GRAY).withBold(false)));
			if (by != null) line.append(Component.literal(by.name).withStyle(s -> s.withColor(team(by).color()).withBold(false))).append(Component.literal("!").withStyle(s -> s.withColor(ChatFormatting.GRAY).withBold(false)));
			for (Component said : List.of(Component.empty(), line, Component.empty())) p.sendSystemMessage(said);
		}
		game.eachContestant((c, p) -> {
			if (c.team == t.index) {
				game.titleFor(p, Mark.on(Component.literal("BED DESTROYED!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Mark.ALARM), Component.literal(lastWords(c)).withStyle(ChatFormatting.WHITE), 60);
				Game.soundFor(p, SoundEvents.WITHER_DEATH, 1);
			} else Game.soundFor(p, SoundEvents.ENDER_DRAGON_GROWL, 1);
		});
		game.showBoard();
	}

	private String lastWords(Contestant c) {
		int left = settings().bedLives - kitOf(c).extra;
		return left <= 0 ? "You will no longer respawn!" : "You can come back " + (left == 1 ? "once more." : left + " more times.");
	}

	@Override
	Boolean comesBack(Contestant c) {
		return team(c).bed || kitOf(c).extra < settings().bedLives;
	}

	@Override
	void onDown(Contestant c, ServerPlayer p) {
		Kit k = kitOf(c);
		if (!team(c).bed && c.lives > 0) k.extra++;
		if (!settings().bedKeepTools) {
			k.pick = Math.max(Math.min(k.pick, 1), k.pick - 1);
			k.axe = Math.max(Math.min(k.axe, 1), k.axe - 1);
		}
		check(team(c));
	}

	/** Nobody left, and nobody coming back: that team is out. */
	private void check(Team t) {
		if (!t.gone && standing(t) == 0 && game.contested) {
			t.gone = true;
			if (t.bed) removeBed(t);
			t.bed = false;
			game.broadcast(Component.empty());
			game.broadcast(Component.literal("TEAM ELIMINATED > ").withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD).append(Component.literal(t.name() + " Team ").withStyle(s -> s.withColor(t.color()).withBold(false))).append(Component.literal("has been eliminated!").withStyle(s -> s.withColor(ChatFormatting.RED).withBold(false))));
			game.broadcast(Component.empty());
		}
	}

	/** Whoever got them takes what they had. */
	@Override
	void beforeDeath(Contestant c, ServerPlayer p) {
		if (!p.isDeadOrDying()) return;
		ServerPlayer killer = p.getKillCredit() instanceof ServerPlayer k && k != p && game.contestants.containsKey(k.getUUID()) ? k : null;
		boolean fell = p.getY() < game.center.getY() + plan.lowest() - 12, last = !comesBack(c);
		MutableComponent loot = Component.empty();
		boolean any = false;
		for (Coin coin : Coin.values()) {
			int n = count(p, s -> s.is(coin.item()));
			if (n == 0) continue;
			if (killer != null && killer.isAlive() && !killer.isSpectator()) {
				for (int left = n; left > 0; left -= 64) give(killer, new ItemStack(coin.item(), Math.min(left, 64)));
				loot.append(Component.literal((any ? "  " : "") + "+" + coin.many(n)).withStyle(coin.color));
				any = true;
			} else if (!fell) for (int left = n; left > 0; left -= 64) p.spawnAtLocation(p.level(), new ItemStack(coin.item(), Math.min(left, 64)));
		}
		if (any) killer.sendSystemMessage(loot);
		p.closeContainer();
		empty(p);
		if (last) spill(c, p);
		MutableComponent line = Component.literal(c.name).withStyle(team(c).color());
		if (killer != null) {
			Contestant k = game.contestants.get(killer.getUUID());
			line.append(Component.literal(fell ? " was knocked into the void by " : " was killed by ").withStyle(ChatFormatting.GRAY)).append(Component.literal(k.name).withStyle(team(k).color())).append(Component.literal(".").withStyle(ChatFormatting.GRAY));
			if (last) {
				kitOf(k).finals++;
				k.finals++;
			}
			kitOf(k).kills++;
		} else line.append(Component.literal(fell ? " fell into the void." : " died.").withStyle(ChatFormatting.GRAY));
		if (last) line.append(Component.literal(" FINAL KILL!").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
		notes.put(c.id, line);
	}

	/** What someone kept in their ender chest falls out at their own forge when they're out for good. */
	private void spill(Contestant c, ServerPlayer p) {
		var box = p.getEnderChestInventory();
		Vec3 at = spot(team(c), BedPlan.Spot.FORGE);
		for (int i = 0; i < box.getContainerSize(); i++) {
			ItemStack stack = box.removeItemNoUpdate(i);
			if (stack.isEmpty()) continue;
			ItemEntity drop = new ItemEntity(game.arenaLevel(), at.x, at.y + 0.5, at.z, stack);
			drop.setUnlimitedLifetime();
			game.arenaLevel().addFreshEntity(drop);
		}
	}

	@Override
	Component deathText(Contestant c) {
		return notes.remove(c.id);
	}

	private void tickDead() {
		game.eachContestant((c, p) -> {
			int left = (c.backAt - game.clock + 19) / 20;
			if (c.lives > 0 && c.backAt > 0 && left > 0 && every(20))
				game.titleFor(p, Component.literal("YOU DIED!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Component.literal("You will respawn in ").withStyle(ChatFormatting.YELLOW).append(Component.literal(String.valueOf(Math.max(1, left))).withStyle(ChatFormatting.RED)).append(Component.literal(left == 1 ? " second!" : " seconds!").withStyle(ChatFormatting.YELLOW)), 25);
		});
	}

	// What everyone wears and carries

	private static final int[] LEATHER = {0xFF5555, 0x5555FF, 0x55FF55, 0xFFFF55, 0x55FFFF, 0xFFFFFF, 0xFF55FF, 0x555555, 0xFFAA00, 0xAA00AA};
	static final List<String> PICKS = List.of("wooden_pickaxe", "iron_pickaxe", "golden_pickaxe", "diamond_pickaxe"), AXES = List.of("wooden_axe", "stone_axe", "iron_axe", "diamond_axe");
	private static final List<String> ARMOR = List.of("leather", "chainmail", "iron", "diamond");

	/** Something that always belongs to them: it comes back by itself and can't be thrown away. */
	private static ItemStack own(ItemStack stack) {
		stack.set(DataComponents.UNBREAKABLE, net.minecraft.util.Unit.INSTANCE);
		return Goals.mark(stack, "bedkit");
	}

	static ItemStack tool(ServerPlayer p, boolean pick, int tier) {
		ItemStack stack = own(new ItemStack(item((pick ? PICKS : AXES).get(tier - 1))));
		int power = pick ? new int[] {1, 2, 3, 3}[tier - 1] : new int[] {1, 1, 2, 3}[tier - 1];
		if (pick && tier == 3) enchanted(p, stack, Enchantments.SHARPNESS, 2);
		return enchanted(p, stack, Enchantments.EFFICIENCY, power);
	}

	private ItemStack armor(ServerPlayer p, Contestant c, EquipmentSlot slot) {
		boolean low = slot == EquipmentSlot.LEGS || slot == EquipmentSlot.FEET;
		String kind = ARMOR.get(low ? kitOf(c).armor : 0), piece = switch (slot) {
			case HEAD -> "helmet";
			case CHEST -> "chestplate";
			case LEGS -> "leggings";
			default -> "boots";
		};
		ItemStack stack = own(new ItemStack(item(kind + "_" + piece)));
		if (kind.equals("leather")) stack.set(DataComponents.DYED_COLOR, new DyedItemColor(LEATHER[c.team % LEATHER.length]));
		int guard = team(c).armor;
		if (guard > 0) enchanted(p, stack, Enchantments.PROTECTION, guard);
		if (slot == EquipmentSlot.FEET && team(c).boots > 0) enchanted(p, stack, Enchantments.FEATHER_FALLING, team(c).boots);
		return stack;
	}

	private static final List<EquipmentSlot> WORN = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);

	@Override
	void equip(Contestant c, ServerPlayer p) {
		empty(p);
		Kit k = kitOf(c);
		put(p, 0, own(new ItemStack(Items.WOODEN_SWORD)));
		if (k.pick > 0) give(p, tool(p, true, k.pick));
		if (k.axe > 0) give(p, tool(p, false, k.axe));
		if (k.shears) give(p, own(new ItemStack(Items.SHEARS)));
		put(p, 8, BedCompass.make(p, team(c), this));
		dress(c, p);
		Slots.arrange(p);
	}

	private static int level(ServerPlayer p, ItemStack stack, ResourceKey<Enchantment> what) {
		return net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(p.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(what), stack);
	}

	static boolean isSword(ItemStack stack) {
		return stack.is(net.minecraft.tags.ItemTags.SWORDS);
	}

	/** Puts right whatever isn't: armor they took off, tools they threw away, upgrades their team bought. */
	private void dress(Contestant c, ServerPlayer p) {
		Kit k = kitOf(c);
		Team t = team(c);
		for (EquipmentSlot slot : WORN) {
			ItemStack worn = p.getItemBySlot(slot), right = armor(p, c, slot);
			if (!worn.is(right.getItem()) || level(p, worn, Enchantments.PROTECTION) != t.armor || slot == EquipmentSlot.FEET && level(p, worn, Enchantments.FEATHER_FALLING) != t.boots) p.setItemSlot(slot, right);
		}
		Inventory bag = p.getInventory();
		ItemStack held = p.containerMenu.getCarried();
		boolean compass = BedCompass.is(held), sword = isSword(held), better = false, pick = held.is(net.minecraft.tags.ItemTags.PICKAXES), axe = held.is(net.minecraft.tags.ItemTags.AXES), shears = held.is(Items.SHEARS);
		for (int i = 0; i < 36; i++) {
			ItemStack s = bag.getItem(i);
			if (s.isEmpty()) continue;
			boolean mine = Goals.marked(s, "bedkit");
			if (mine && s.is(Items.COMPASS)) {
				if (compass) bag.setItem(i, ItemStack.EMPTY);
				compass = true;
			} else if (isSword(s)) {
				sword = true;
				better |= !s.is(Items.WOODEN_SWORD);
				if (level(p, s, Enchantments.SHARPNESS) < t.sharp) enchanted(p, s, Enchantments.SHARPNESS, t.sharp);
			} else if (mine && s.is(net.minecraft.tags.ItemTags.PICKAXES)) {
				if (pick || k.pick == 0 || !s.is(item(PICKS.get(k.pick - 1)))) bag.setItem(i, pick || k.pick == 0 ? ItemStack.EMPTY : tool(p, true, k.pick));
				pick = true;
			} else if (mine && s.is(net.minecraft.tags.ItemTags.AXES)) {
				if (axe || k.axe == 0 || !s.is(item(AXES.get(k.axe - 1)))) bag.setItem(i, axe || k.axe == 0 ? ItemStack.EMPTY : tool(p, false, k.axe));
				axe = true;
				if (!bag.getItem(i).isEmpty() && level(p, bag.getItem(i), Enchantments.SHARPNESS) < t.sharp) enchanted(p, bag.getItem(i), Enchantments.SHARPNESS, t.sharp);
			} else if (s.is(Items.SHEARS)) shears = true;
			// Armor that was taken off is only a copy of what they wear.
			else if (mine && s.has(DataComponents.EQUIPPABLE)) bag.setItem(i, ItemStack.EMPTY);
			else if (s.is(Items.GLASS_BOTTLE) || s.is(Items.BUCKET)) bag.setItem(i, ItemStack.EMPTY);
		}
		if (better) for (int i = 0; i < 36; i++) if (bag.getItem(i).is(Items.WOODEN_SWORD)) bag.setItem(i, ItemStack.EMPTY);
		if (!sword) give(p, own(new ItemStack(Items.WOODEN_SWORD)));
		if (!compass) give(p, BedCompass.make(p, t, this));
		if (!pick && k.pick > 0) give(p, tool(p, true, k.pick));
		if (!axe && k.axe > 0) give(p, tool(p, false, k.axe));
		if (!shears && k.shears) give(p, own(new ItemStack(Items.SHEARS)));
		// Nothing can be made by hand here. Everything comes from the shop.
		var craft = p.inventoryMenu.getCraftSlots();
		for (int i = 0; i < craft.getContainerSize(); i++) {
			ItemStack s = craft.getItem(i);
			if (s.isEmpty()) continue;
			craft.setItem(i, ItemStack.EMPTY);
			give(p, s);
		}
	}

	/** Something was bought, so what they wear and carry changes now, not in a moment. */
	void refit(ServerPlayer p) {
		Contestant c = game.contestants.get(p.getUUID());
		if (c != null && p.isAlive() && !p.isSpectator()) dress(c, p);
	}

	/** Into their inventory, or at their feet when it's full. */
	static void give(ServerPlayer p, ItemStack stack) {
		Game.hand(p, stack);
	}

	/** Thrown away, it's simply gone: they have it back already. */
	@Override
	boolean mayDrop(ItemStack stack) {
		return !Goals.marked(stack, "bedkit");
	}

	// Islands

	boolean home(Team t, ServerPlayer p, double reach) {
		BlockPos home = at(plan.home(t.island));
		return p.distanceToSqr(home.getX() + 0.5, p.getY(), home.getZ() + 0.5) < reach * reach;
	}

	private void tickIslands() {
		for (Team t : teams) {
			check(t);
			if (t.gone) continue;
			game.eachFighter((c, p) -> {
				if (!p.isAlive()) return;
				if (c.team == t.index) {
					if (t.haste > 0) effect(p, MobEffects.HASTE, 60, t.haste - 1);
					if (t.pool && home(t, p, 15) && !p.hasEffect(MobEffects.REGENERATION)) effect(p, MobEffects.REGENERATION, 60, 0);
				} else if (home(t, p, 15)) intruder(t, c, p);
			});
			if (t.pool && every(20)) {
				double a = game.random().nextFloat() * Math.TAU, far = 3 + game.random().nextFloat() * 9;
				BlockPos home = at(plan.home(t.island));
				game.arenaLevel().sendParticles(ParticleTypes.HAPPY_VILLAGER, home.getX() + Math.cos(a) * far, home.getY() + 0.6, home.getZ() + Math.sin(a) * far, 3, 0.5, 0.3, 0.5, 0);
			}
		}
	}

	private static void effect(ServerPlayer p, net.minecraft.core.Holder<MobEffect> what, int ticks, int level) {
		p.addEffect(new MobEffectInstance(what, ticks, level, false, false, true));
	}

	private void intruder(Team t, Contestant c, ServerPlayer p) {
		if (!t.bed && game.contested || t.traps.isEmpty() || game.clock < t.trapReady || game.clock < kitOf(c).milkUntil || standing(t) == 0) return;
		Trap trap = t.traps.removeFirst();
		t.trapReady = game.clock + 600;
		switch (trap) {
			case BLIND -> {
				effect(p, MobEffects.BLINDNESS, 160, 0);
				effect(p, MobEffects.SLOWNESS, 160, 0);
			}
			case FATIGUE -> effect(p, MobEffects.MINING_FATIGUE, 200, 0);
			case COUNTER -> game.eachFighter((o, q) -> {
				if (o.team != t.index || !home(t, q, 24)) return;
				effect(q, MobEffects.SPEED, 300, 1);
				effect(q, MobEffects.JUMP_BOOST, 300, 1);
			});
			case ALARM -> p.removeEffect(MobEffects.INVISIBILITY);
			case ILLUSION -> {
				Vec3 home = spot(team(c), BedPlan.Spot.SPAWN);
				game.moveTo(p, home, p.getYRot());
				p.resetFallDistance();
				noise(home, "entity.enderman.teleport", 1, 1);
			}
		}
		game.eachContestant((o, q) -> {
			if (o.team != t.index) return;
			game.titleFor(q, Component.literal(trap == Trap.ALARM ? "ALARM!!!" : "TRAP TRIGGERED!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), trap == Trap.ALARM ? Component.literal("Reveal Trap set off by ").withStyle(ChatFormatting.WHITE).append(Component.literal(c.name).withStyle(team(c).color())).append(" from " + team(c).name() + " team!") : Component.literal("Your " + trap.label + " has been set off!").withStyle(ChatFormatting.WHITE), 40);
			q.sendSystemMessage(Component.literal(trap.label + " was set off!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
			Game.soundFor(q, SoundEvents.NOTE_BLOCK_BELL.value(), 0.6f);
		});
		p.sendSystemMessage(Component.literal("You set off " + (trap == Trap.BLIND ? "a trap!" : "a " + trap.label + "!")).withStyle(ChatFormatting.RED));
	}

	/** Invisible means everything: nobody sees their armor either. */
	private void tickHidden() {
		game.eachFighter((c, p) -> {
			boolean now = p.hasEffect(MobEffects.INVISIBILITY);
			if (count(p, s -> s.is(Items.TNT)) > 0) game.arenaLevel().sendParticles(new net.minecraft.core.particles.DustParticleOptions(0xFF2020, 1), p.getX(), p.getY() + 2.3, p.getZ(), 1, 0.12, 0.05, 0.12, 0);
			if (now) {
				if (p.onGround() && game.speed(p).horizontalDistanceSqr() > 0.004) game.arenaLevel().sendParticles(ParticleTypes.SMOKE, p.getX(), p.getY() + 0.05, p.getZ(), 1, 0.05, 0, 0.05, 0);
				hidden.add(p.getUUID());
				game.heroes.undressed(p);
			} else if (hidden.remove(p.getUUID())) game.heroes.dressed(p);
		});
	}

	@Override
	void onHurt(Contestant by, Contestant c, ServerPlayer attacker, ServerPlayer victim, float amount) {
		if (victim.hasEffect(MobEffects.INVISIBILITY)) {
			victim.removeEffect(MobEffects.INVISIBILITY);
			game.flash(victim, Component.literal("You took damage and lost your invisibility!").withStyle(ChatFormatting.RED));
		}
	}

	// Breaking and building

	/** Whether the map says no, and why. */
	String refuses(BlockPos pos) {
		if (pos.getY() > game.center.getY() + plan.highest() + settings().bedHeight) return "Build height limit reached!";
		double dx = pos.getX() - game.center.getX(), dz = pos.getZ() - game.center.getZ();
		if (!plan.inside(dx, dz) || pos.getY() < game.center.getY() + plan.lowest() - 20) return "You can't place blocks here!";
		for (AABB z : zones) if (z.contains(Vec3.atCenterOf(pos))) return "You can't place blocks here!";
		return null;
	}

	@Override
	boolean breaks(Contestant c, ServerPlayer p, BlockPos pos, BlockState state) {
		if (state.getBlock() instanceof BedBlock) {
			Team t = bedAt(pos);
			if (t != null) {
				if (t.index == c.team) game.flash(p, Component.literal("You can't destroy your own bed!").withStyle(ChatFormatting.RED));
				else breakBed(t, c);
				return false;
			}
		}
		if (!ours.contains(pos.asLong())) return true;
		boolean plant = state.getCollisionShape(p.level(), pos).isEmpty() && state.canBeReplaced();
		if (!plant) game.flash(p, Component.literal("You can only break blocks placed by a player!").withStyle(ChatFormatting.RED));
		return plant;
	}

	/** A punch puts whatever they hold into their team's chest or their own ender chest. */
	@Override
	void knocks(Contestant c, ServerPlayer p, BlockPos pos) {
		BlockState state = p.level().getBlockState(pos);
		ItemStack held = p.getMainHandItem();
		if (held.isEmpty() || Goals.marked(held, "bedkit") || isSword(held)) return;
		net.minecraft.world.Container box = state.is(Blocks.ENDER_CHEST) ? p.getEnderChestInventory() : pos.equals(block(team(c), BedPlan.Spot.CHEST)) && p.level().getBlockEntity(pos) instanceof net.minecraft.world.Container chest ? chest : null;
		if (box == null) return;
		String what = held.getHoverName().getString();
		int had = held.getCount();
		for (int pass = 0; pass < 2; pass++) for (int i = 0; i < box.getContainerSize() && !held.isEmpty(); i++) {
			ItemStack there = box.getItem(i);
			if (pass == 0 ? there.isEmpty() || !ItemStack.isSameItemSameComponents(there, held) : !there.isEmpty()) continue;
			int n = Math.min(held.getCount(), held.getMaxStackSize() - there.getCount());
			if (n <= 0) continue;
			box.setItem(i, held.copyWithCount(there.getCount() + n));
			held.shrink(n);
		}
		box.setChanged();
		int put = had - held.getCount();
		if (put == 0) return;
		p.sendSystemMessage(Component.literal("You deposited x" + put + " " + what + " into your " + (state.is(Blocks.ENDER_CHEST) ? "Ender Chest!" : "Team Chest!")).withStyle(ChatFormatting.GRAY));
		Game.soundFor(p, SoundEvents.CHEST_OPEN, 1);
	}

	/** A pearl costs nothing but itself. */
	@Override
	Boolean hurts(Contestant c, ServerPlayer victim, Contestant by, net.minecraft.world.damagesource.DamageSource source) {
		if (source.is(net.minecraft.world.damagesource.DamageTypes.ENDER_PEARL)) return false;
		Kit k = kitOf(c);
		if (k.mirror > 0 && game.clock < k.mirrorUntil && by != null && source.getDirectEntity() instanceof ServerPlayer) {
			k.mirror--;
			noise(victim.position(), "block.amethyst_block.break", 1, 1);
			return false;
		}
		return null;
	}

	@Override
	Boolean usesOn(Contestant c, ServerPlayer p, InteractionHand hand, BlockHitResult hit) {
		ServerLevel level = p.level();
		BlockPos pos = hit.getBlockPos();
		BlockState state = level.getBlockState(pos);
		ItemStack held = p.getItemInHand(hand);
		boolean sneaks = p.isShiftKeyDown(), bed = state.getBlock() instanceof BedBlock;
		if (!sneaks && state.is(Blocks.CHEST)) {
			for (Team t : teams) if (pos.equals(block(t, BedPlan.Spot.CHEST)) && t.index != c.team && !t.gone && standing(t) > 0) {
				game.flash(p, Component.literal("You can't open this chest as the " + t.name() + " Team has not been eliminated!").withStyle(ChatFormatting.RED));
				return true;
			}
			return null;
		}
		if (!sneaks && state.is(Blocks.ENDER_CHEST)) return null;
		Boolean extra = extras.usesOn(c, p, held, hit);
		if (extra != null) return extra;
		if (uses(c, p, held)) return true;
		// Furnaces and the like are only there to look good.
		boolean dead = ours.contains(pos.asLong()) && state.getMenuProvider(level, pos) != null;
		if (held.getItem() instanceof BlockItem item) {
			BlockPlaceContext at = new BlockPlaceContext(p, hand, held, hit);
			BlockPos spot = at.getClickedPos();
			String no = refuses(spot);
			if (no != null) {
				game.flash(p, Component.literal(no).withStyle(ChatFormatting.RED));
				p.containerMenu.sendAllDataToRemote();
				return true;
			}
			boolean box = Goals.marked(held, "tower");
			// There's something in the way.
			if ((held.is(Items.TNT) || box) && !at.canPlace()) return true;
			if (held.is(Items.TNT)) {
				light(c, p, Vec3.atBottomCenterOf(spot), Goals.marked(held, "mega"));
				held.shrink(1);
				return true;
			}
			if (box) {
				tower(c, p, spot);
				held.shrink(1);
				return true;
			}
			ours.remove(spot.asLong());
			rules.put(spot);
			// A bed would have them sleep in it. What they want is to cover it.
			if ((bed || dead) && !sneaks) {
				item.place(at);
				p.containerMenu.sendAllDataToRemote();
				return true;
			}
			return null;
		}
		if (held.getItem() instanceof BucketItem) {
			String no = refuses(pos.relative(hit.getDirection()));
			if (no == null) return null;
			game.flash(p, Component.literal(no).withStyle(ChatFormatting.RED));
			p.containerMenu.sendAllDataToRemote();
			return true;
		}
		return bed || dead ? true : null;
	}

	@Override
	void swings(Contestant c, ServerPlayer p) {
		extras.swings(c, p);
	}

	/** Someone clicks one of the shopkeepers. */
	@Override
	boolean meets(Contestant c, ServerPlayer p, Entity who) {
		Boolean shop = sellers.get(who.getUUID());
		if (shop == null) return false;
		if (!(p.containerMenu instanceof BedShop)) BedShop.open(this, p, shop);
		return true;
	}

	// Things to throw

	private static ItemStack use(ItemStack held) {
		held.shrink(1);
		return held;
	}

	@Override
	boolean uses(Contestant c, ServerPlayer p, ItemStack held) {
		if (held.is(Items.WATER_BUCKET) && p.pick(p.blockInteractionRange(), 0, false) instanceof BlockHitResult hit && hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) {
			String no = refuses(hit.getBlockPos().relative(hit.getDirection()));
			if (no == null) return false;
			game.flash(p, Component.literal(no).withStyle(ChatFormatting.RED));
			p.containerMenu.sendAllDataToRemote();
			return true;
		}
		if (BedCompass.is(held)) {
			BedCompass.open(this, p);
			return true;
		}
		Boolean extra = extras.uses(c, p, held);
		if (extra != null) return extra;
		String what = held.is(Items.FIRE_CHARGE) ? "fireball" : Goals.marked(held, "bridge") ? "bridge" : Goals.marked(held, "bug") ? "bug" : Goals.marked(held, "golem") ? "golem" : Goals.marked(held, "milk") ? "milk" : null;
		if (what == null) return false;
		Kit k = kitOf(c);
		if (game.clock - k.lastThrow < (what.equals("fireball") ? 10 : 4)) {
			p.containerMenu.sendAllDataToRemote();
			return true;
		}
		k.lastThrow = game.clock;
		Vec3 look = p.getLookAngle(), eye = p.getEyePosition();
		switch (what) {
			case "fireball" -> {
				balls.add(Fireball.shoot(p, game.center.getY() - 24, (at, by) -> {
					if (game.phase() == Phase.FIGHT) blast(at, by == null ? null : game.contestants.get(by.getUUID()), 2.6f, 4.6, 5, 1, Blast.SOFT);
				}));
				noise(eye, "entity.ghast.shoot", 1, 1);
			}
			case "bridge" -> {
				fly(new Flying(c, what, eye, look.scale(1.15), 0.03, game.clock), Items.EGG, 0.6f);
				noise(eye, "entity.egg.throw", 1, 1);
			}
			case "bug" -> {
				fly(new Flying(c, what, eye, look.scale(1.5), 0.03, game.clock), Items.SNOWBALL, 0.5f);
				noise(eye, "entity.snowball.throw", 1, 1);
			}
			case "golem" -> helper(c, EntityTypes.IRON_GOLEM, p.position().add(look.x * 2, 0, look.z * 2), 240, "Dream Defender");
			case "milk" -> {
				k.milkUntil = game.clock + 600;
				p.sendSystemMessage(Component.literal("You're immune to traps for 30 seconds!").withStyle(ChatFormatting.GREEN));
				noise(eye, "entity.generic.drink", 1, 1);
			}
			default -> {
			}
		}
		use(held);
		p.containerMenu.sendAllDataToRemote();
		return true;
	}

	private void fly(Flying f, Item looks, float size) {
		f.shown = Displays.item(game.arenaLevel(), f.at, new ItemStack(looks), size);
		flying.add(f);
	}

	private void tickFlying() {
		if (flying.isEmpty()) return;
		ServerLevel level = game.arenaLevel();
		for (Flying f : List.copyOf(flying)) {
			Vec3 from = f.at, to = f.at.add(f.speed);
			BlockHitResult wall = level.clip(new net.minecraft.world.level.ClipContext(from, to, net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
			boolean lands = wall.getType() != net.minecraft.world.phys.HitResult.Type.MISS;
			if (lands) to = wall.getLocation();
			Vec3 end = to;
			ServerPlayer[] met = {null};
			game.eachFighter((c, p) -> {
				if (met[0] != null || !p.isAlive() || c == f.by && game.clock - f.since < 5 || c.team == f.by.team) return;
				if (p.getBoundingBox().inflate(0.35).clip(from, end).isPresent() || p.getBoundingBox().inflate(0.35).contains(end)) met[0] = p;
			});
			f.at = to;
			if (f.shown != null) f.shown.snapTo(to.x, to.y, to.z, f.shown.getYRot() + 20, 0);
			if (f.what.equals("bridge")) bridge(f, from, to);
			boolean done = lands || met[0] != null || game.clock - f.since > (f.what.equals("bridge") ? 34 : 100) || to.y < game.center.getY() - 24;
			if (!done) {
				f.speed = f.speed.add(0, -f.gravity, 0);
				continue;
			}
			flying.remove(f);
			Displays.remove(f.shown);
			ServerPlayer by = game.player(f.by);
			switch (f.what) {
				case "bug" -> {
					if (met[0] != null && by != null) met[0].hurtServer(level, level.damageSources().thrown(by, by), 1);
					// That one hit may have ended it.
					if (game.phase() == Phase.FIGHT) helper(f.by, EntityTypes.SILVERFISH, to, 15, "Bedbug");
				}
				default -> {
				}
			}
			if (game.phase() != Phase.FIGHT) return;
		}
	}

	private void bridge(Flying f, Vec3 from, Vec3 to) {
		ServerPlayer by = game.player(f.by);
		for (int i = 0; i < 3; i++) {
			Vec3 at = from.lerp(to, i / 3.0);
			if (by != null && at.distanceToSqr(by.getEyePosition()) < 9) continue;
			BlockPos under = BlockPos.containing(at).below(2);
			for (BlockPos pos : List.of(under, under.offset(1, 0, 0), under.offset(0, 0, 1))) lay(pos, Play.block(BedMaps.COLORS[f.by.team] + "_wool"), true);
		}
	}

	/** Puts a block somewhere, as if a player did. */
	boolean lay(BlockPos pos, Block block, boolean sound) {
		ServerLevel level = game.arenaLevel();
		if (refuses(pos) != null || !level.getBlockState(pos).canBeReplaced()) return false;
		if (!level.getEntitiesOfClass(ServerPlayer.class, new AABB(pos), q -> !q.isSpectator()).isEmpty()) return false;
		level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_ALL);
		ours.remove(pos.asLong());
		rules.put(pos);
		if (sound) noise(Vec3.atCenterOf(pos), "entity.chicken.egg", 0.6f, 1.2f);
		return true;
	}

	// Explosions

	/** TNT that's already lit. A mega one takes longer and goes through everything. */
	PrimedTnt light(Contestant c, ServerPlayer p, Vec3 at, boolean mega) {
		ServerLevel level = p.level();
		PrimedTnt tnt = new PrimedTnt(level, at.x, at.y, at.z, p);
		tnt.setDeltaMovement(0, 0.1, 0);
		// Ours goes off by hand, because it must leave the map alone.
		tnt.setFuse(mega ? 100 : 52);
		level.addFreshEntity(tnt);
		lit.add(new Lit(tnt, c, mega));
		noise(at, "entity.tnt.primed", 1, 1);
		return tnt;
	}

	private void tickTnt() {
		for (Lit l : List.copyOf(lit)) {
			if (!l.tnt.isRemoved() && l.tnt.getFuse() > 2) continue;
			lit.remove(l);
			if (l.tnt.isRemoved()) continue;
			Vec3 at = l.tnt.position().add(0, 0.5, 0);
			l.tnt.discard();
			if (l.mega) blast(at, l.by, 7, 9, 12, 1.4, Blast.MEGA);
			else blast(at, l.by, 3.6f, 6.5, 8, 1.15);
			if (game.phase() != Phase.FIGHT) return;
		}
	}

	/** What a blast goes through: not end stone or obsidian, anything but glass, or everything. */
	enum Blast {
		SOFT, NORMAL, MEGA
	}

	void blast(Vec3 at, Contestant by, float power, double reach, float hurt, double push) {
		blast(at, by, power, reach, hurt, push, Blast.NORMAL);
	}

	/** Breaks what players built, but never the map, and throws everyone near it. A short jump on your own is part of the game. */
	void blast(Vec3 at, Contestant by, float power, double reach, float hurt, double push, Blast kind) {
		ServerLevel level = game.arenaLevel();
		level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y, at.z, 1, 0, 0, 0, 0);
		game.replays.onFlash(level, at.x, at.y, at.z, power);
		noise(at, "entity.generic.explode", 2, 0.9f + game.random().nextFloat() * 0.2f);
		Set<BlockPos> gone = new HashSet<>();
		for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) {
			if (x > 0 && x < 15 && y > 0 && y < 15 && z > 0 && z < 15) continue;
			Vec3 way = new Vec3(x / 7.5 - 1, y / 7.5 - 1, z / 7.5 - 1).normalize().scale(0.3);
			double px = at.x, py = at.y, pz = at.z;
			for (float left = power * (0.7f + game.random().nextFloat() * 0.6f); left > 0; left -= 0.225f) {
				BlockPos pos = BlockPos.containing(px, py, pz);
				BlockState state = level.getBlockState(pos);
				if (!state.isAir()) {
					// Glass from the shop holds, and so does everything behind it.
					if (kind != Blast.MEGA && state.getBlock().getDescriptionId().endsWith("glass") && !ours.contains(pos.asLong())) break;
					if (kind == Blast.SOFT && (state.is(Blocks.END_STONE) || state.is(Blocks.OBSIDIAN))) break;
					left -= (Math.min(state.getBlock().getExplosionResistance(), kind == Blast.MEGA ? 6 : 1200) + 0.3f) * 0.3f;
					if (left > 0 && !ours.contains(pos.asLong()) && !(state.getBlock() instanceof BedBlock) && state.getFluidState().isEmpty()) gone.add(pos);
				}
				px += way.x;
				py += way.y;
				pz += way.z;
			}
		}
		for (BlockPos pos : gone) level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		ServerPlayer from = by == null ? null : game.player(by);
		game.eachFighter((c, p) -> {
			if (!p.isAlive() || game.phase() != Phase.FIGHT) return;
			Vec3 body = p.position().add(0, 0.9, 0), way = body.subtract(at);
			double far = way.length();
			if (far > reach) return;
			double near = 1 - far / reach;
			boolean friend = by != null && c.team == by.team;
			exposed(p);
			float amount = (float) (hurt * near * (friend ? 0.25 : 1));
			if (amount > 0.4f) p.hurtServer(level, friend ? level.damageSources().generic() : level.damageSources().explosion(from, from), amount);
			if (!p.isAlive()) return;
			if (!friend && from != null) game.blame(p, from);
			Fireball.launch(game, p, from, at, reach, push);
		});
	}

	// A tower in a box

	/** Five blocks up in a second: a hollow tower with a ladder, and room to stand on top. */
	private void tower(Contestant c, ServerPlayer p, BlockPos at) {
		Block wool = Play.block(BedMaps.COLORS[c.team] + "_wool");
		Direction back = p.getDirection(), side = back.getClockWise();
		List<Map.Entry<BlockPos, BlockState>> blocks = new ArrayList<>();
		for (int y = 0; y < 5; y++) {
			for (int a = -1; a <= 1; a++) for (int b = 0; b <= 2; b++) {
				if (a == 0 && b == 1 || a == 0 && b == 0 && y < 3) continue;
				blocks.add(Map.entry(at.relative(side, a).relative(back, b).above(y), wool.defaultBlockState()));
			}
			blocks.add(Map.entry(at.relative(back, 1).above(y), Blocks.LADDER.defaultBlockState().setValue(net.minecraft.world.level.block.LadderBlock.FACING, back.getOpposite())));
		}
		for (int a = -2; a <= 2; a++) for (int b = -1; b <= 3; b++) {
			boolean edge = Math.abs(a) == 2 || b == -1 || b == 3;
			if (a == 0 && b == 1) continue;
			if (edge || Math.abs(a) == 1 || b == 0 || b == 2) blocks.add(Map.entry(at.relative(side, a).relative(back, b).above(5), wool.defaultBlockState()));
			if (edge && (a + b & 1) == 1) blocks.add(Map.entry(at.relative(side, a).relative(back, b).above(6), wool.defaultBlockState()));
		}
		blocks.add(Map.entry(at.relative(back, 1).above(5), Blocks.LADDER.defaultBlockState().setValue(net.minecraft.world.level.block.LadderBlock.FACING, back.getOpposite())));
		int each = 6;
		for (int i = 0; i < blocks.size(); i += each) {
			List<Map.Entry<BlockPos, BlockState>> some = List.copyOf(blocks.subList(i, Math.min(blocks.size(), i + each)));
			building.add(() -> {
				ServerLevel level = game.arenaLevel();
				for (var e : some) {
					if (refuses(e.getKey()) != null || !level.getBlockState(e.getKey()).canBeReplaced() || !level.getEntitiesOfClass(ServerPlayer.class, new AABB(e.getKey()), q -> !q.isSpectator()).isEmpty()) continue;
					level.setBlock(e.getKey(), e.getValue(), Block.UPDATE_ALL);
					ours.remove(e.getKey().asLong());
					rules.put(e.getKey());
				}
				noise(Vec3.atCenterOf(at), "block.wool.place", 1, 0.9f + game.random().nextFloat() * 0.4f);
			});
		}
	}

	private void tickBuilding() {
		if (!building.isEmpty()) building.removeFirst().run();
	}

	// Golems, bedbugs and dragons

	void helper(Contestant c, EntityType<? extends Mob> type, Vec3 at, int seconds, String name) {
		Mob mob = game.events.spawnAt(type, at);
		if (mob == null) return;
		mob.setCustomName(Component.literal(team(c).name() + " " + name).withStyle(team(c).color()));
		mob.setCustomNameVisible(true);
		mob.setPersistenceRequired();
		helpers.put(mob, c);
		helpersUntil.put(mob, game.clock + seconds * 20);
	}

	private void tickHelpers() {
		for (Map.Entry<Mob, Contestant> e : List.copyOf(helpers.entrySet())) {
			Mob mob = e.getKey();
			if (mob.isRemoved() || !mob.isAlive() || game.clock > helpersUntil.get(mob)) {
				if (!mob.isRemoved() && mob.isAlive()) mob.discard();
				helpers.remove(mob);
				helpersUntil.remove(mob);
				continue;
			}
			ServerPlayer[] near = {null};
			game.eachFighter((c, p) -> {
				if (c.team == e.getValue().team || !p.isAlive() || p.distanceToSqr(mob) > 20 * 20) return;
				if (near[0] == null || p.distanceToSqr(mob) < near[0].distanceToSqr(mob)) near[0] = p;
			});
			if (mob.getTarget() != near[0]) mob.setTarget(near[0]);
		}
	}

	/** Golems and dragons leave their own team alone, and whoever hits them on their own team does nothing. */
	@Override
	boolean spares(Entity who, Entity by) {
		int a = side(who), b = side(by);
		return a >= 0 && a == b && (who instanceof Mob || by instanceof Mob);
	}

	private int side(Entity e) {
		if (e instanceof ServerPlayer p) return game.contestants.containsKey(p.getUUID()) ? team(p).index : -1;
		if (!(e instanceof Mob m)) return -1;
		if (helpers.containsKey(m)) return helpers.get(m).team;
		return dragons.stream().filter(d -> d.dragon == m).map(d -> d.team.index).findFirst().orElse(-1);
	}

	/** What a golem does counts for whoever put it there. */
	@Override
	void credit(ServerPlayer victim, Mob by) {
		Contestant c = helpers.get(by);
		ServerPlayer owner = c == null ? null : game.player(c);
		if (owner != null && owner != victim) game.blame(victim, owner);
	}

	private void release(Team t) {
		Mob dragon = game.events.spawnAt(EntityTypes.ENDER_DRAGON, Vec3.atBottomCenterOf(at(plan.home(t.island))).add(0, 22, 0));
		if (dragon == null) return;
		dragon.setCustomName(Component.literal(t.name() + " dragon").withStyle(t.color()));
		dragons.add(new Dragon(dragon, t));
	}

	private void tickDragons() {
		for (Dragon d : List.copyOf(dragons)) {
			if (d.dragon.isRemoved() || !d.dragon.isAlive()) {
				if (d.dragon.isRemoved()) dragons.remove(d);
				continue;
			}
			ServerPlayer[] prey = {null};
			game.eachFighter((c, p) -> {
				if (c.team != d.team.index && p.isAlive() && (prey[0] == null || p.distanceToSqr(d.dragon) < prey[0].distanceToSqr(d.dragon))) prey[0] = p;
			});
			// It swoops: down on them, past them, up and around again.
			double round = game.clock / 50.0 + d.team.index;
			Vec3 at = d.dragon.position(), over = Vec3.atCenterOf(game.center).add(Math.cos(round) * plan.ring * 0.7, 14, Math.sin(round) * plan.ring * 0.7);
			boolean dives = prey[0] != null && (game.clock / 100 + d.team.index) % 3 != 0;
			Vec3 way = (dives ? prey[0].position().add(0, 1, 0) : over).subtract(at);
			Vec3 old = d.speed;
			Vec3 speed = way.length() < 1 ? old : old.scale(0.9).add(way.normalize().scale(0.07));
			if (speed.length() > 0.75) speed = speed.normalize().scale(0.75);
			Vec3 to = at.add(speed);
			d.dragon.snapTo(to.x, to.y, to.z, (float) Math.toDegrees(Math.atan2(speed.z, speed.x)) + 90, 0);
			d.speed = speed;
		}
	}

	// Who wins

	@Override
	Long rank(Contestant c) {
		Team t = team(c);
		long finals = 0, kills = 0;
		for (Contestant o : game.contestants.values()) if (o.team == c.team) {
			finals += kitOf(o).finals;
			kills += o.kills;
		}
		int out = game.contestants.values().stream().filter(o -> o.team == c.team).mapToInt(o -> o.outAt < 0 ? 1_000_000 : o.outAt).max().orElse(0);
		return (t.bed ? 1L : 0) * 4_000_000_000_000L + standing(t) * 400_000_000_000L + out * 100_000L + finals * 1000 + kills;
	}

	@Override
	Optional<Object> timeUp() {
		if (!over) return null;
		Map<Integer, Long> scores = new LinkedHashMap<>();
		for (Contestant c : game.contestants.values()) if (c.lives > 0) scores.putIfAbsent(c.team, rank(c));
		long best = scores.values().stream().mapToLong(l -> l).max().orElse(0);
		List<Integer> top = scores.entrySet().stream().filter(e -> e.getValue() == best).map(Map.Entry::getKey).toList();
		return top.size() == 1 ? Optional.of(top.getFirst()) : Optional.empty();
	}

	@Override
	boolean addTime(int minutes) {
		return false;
	}

	/** For the menus: who a team is and how they're doing, in one line. */
	String about(ServerPlayer p) {
		Kit k = kit(p);
		return k.kills + (k.kills == 1 ? " kill, " : " kills, ") + k.finals + " final, " + k.beds + (k.beds == 1 ? " bed" : " beds");
	}

	/** Pays for something. Gives back what went wrong, or null. */
	String pay(ServerPlayer p, Coin coin, int price) {
		int have = count(p, s -> s.is(coin.item()));
		if (have < price) return "You don't have enough " + coin.label + (coin == Coin.DIAMOND || coin == Coin.EMERALD ? "s" : "") + "! Need " + (price - have) + " more!";
		int left = price;
		Inventory bag = p.getInventory();
		for (int i = 0; i < bag.getContainerSize() && left > 0; i++) {
			ItemStack s = bag.getItem(i);
			if (!s.is(coin.item())) continue;
			int n = Math.min(left, s.getCount());
			s.shrink(n);
			left -= n;
		}
		kit(p).spent.merge(coin, price, Integer::sum);
		return null;
	}

	void tellTeam(Team t, Component text) {
		game.eachContestant((c, p) -> {
			if (c.team == t.index) p.sendSystemMessage(text);
		});
	}

	static String lower(String s) {
		return s.toLowerCase(Locale.ROOT);
	}
}
