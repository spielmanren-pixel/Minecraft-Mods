package dev.matchpoint;

import it.unimi.dsi.fastutil.ints.IntList;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Unit;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.WeatherData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.TeamColor;

/** One world's round: who plays, what happens next, and cleaning up afterwards. */
public class Game {
	private static final int READY_TICKS = 40;
	private static final int COUNT_FROM = 3;
	private static final int CHOOSE_SECONDS = 30;
	private static final int SAFE_TICKS = 60;
	private static final int SWAP_TICKS = 900;
	private static final int SUDDEN_DEATH_TICKS = 1800;
	private static final double HILL_RADIUS = 4.5;
	private static final Identifier TWIST = Matchpoint.id("twist");
	private static final Identifier COOLDOWN = Matchpoint.id("cooldown");
	private static final Identifier FREEZE = Matchpoint.id("freeze");
	private static final Identifier HEARTS = Matchpoint.id("hearts");
	private static final Identifier ROLE = Matchpoint.id("role");
	private static final int VOTE_SECONDS = 20;
	/** From best to worst. Fewer weapons are picked evenly from this. */
	private static final List<Item> LADDER = List.of(Items.DIAMOND_SWORD, Items.DIAMOND_AXE, Items.BOW, Items.IRON_SWORD, Items.CROSSBOW, Items.IRON_AXE,
		Items.STONE_SWORD, Items.STONE_AXE, Items.GOLDEN_SWORD, Items.WOODEN_AXE, Items.WOODEN_SWORD, Items.WOODEN_HOE);
	private static final String TEAM_PREFIX = "matchpoint_";
	private static final List<TeamColor> TEAM_COLORS = List.of(TeamColor.RED, TeamColor.BLUE, TeamColor.GREEN, TeamColor.YELLOW);
	private static final List<ChatFormatting> TEAM_CHAT = List.of(ChatFormatting.RED, ChatFormatting.BLUE, ChatFormatting.GREEN, ChatFormatting.YELLOW);
	public static final List<String> TEAM_NAMES = List.of("Red", "Blue", "Green", "Yellow");

	/** The two sides of an infection round. */
	private enum Camp { SURVIVORS, INFECTED }

	private static final class Contestant {
		final UUID id;
		final String name;
		int team = -1;
		int lives;
		int kills;
		int streak;
		/** Tick they were knocked out, or -1 while still in. */
		int outAt = -1;
		/** Just respawned, so nobody can hurt them until this tick. */
		int safeUntil;
		int bonusHearts;
		/** Health a moment ago, so a killing blow counts for what it really took. */
		float health;
		int deaths;
		int bestStreak;
		Camp camp;
		int infectedAt = -1;
		/** Weapons finished in an arms race. */
		int level;
		/** Watching until this tick before coming back, or 0. */
		int backAt;
		String loadout;
		List<ItemStack> gear = List.of();
		boolean ready;
		Vec3 spot;
		float yaw;
		Vec3 diedAt;

		Contestant(UUID id, String name) {
			this.id = id;
			this.name = name;
		}
	}

	private final MinecraftServer server;
	private final WorldJournal journal = Matchpoint.JOURNAL;
	private final ServerBossEvent bar = new ServerBossEvent(UUID.randomUUID(), Component.empty(), BossEvent.BossBarColor.GREEN, BossEvent.BossBarOverlay.PROGRESS);
	private final Map<UUID, Contestant> contestants = new LinkedHashMap<>();
	/** What players had before the first round. Entries stay until that player is next online to get them back. */
	private final Map<UUID, CompoundTag> backups = new HashMap<>();
	private CompoundTag worldBackup;
	private Settings settings = new Settings();
	private ItemRules itemRules = new ItemRules(settings);
	private Phase phase = Phase.IDLE;
	/** Ticks since this phase started. */
	private int clock;
	private ResourceKey<Level> arena = Level.OVERWORLD;
	private BlockPos center = BlockPos.ZERO;
	private MapBuilder builder;
	/** Starting spots on a built map, or null when playing in the world itself. */
	private List<Vec3> starts;
	/** Players who came back to life this tick. The game only finishes swapping them in afterwards. */
	private final Set<UUID> respawned = new HashSet<>();
	private final Board board;
	private boolean tidied;
	/** Kept so a match can start its next round by itself. */
	private UUID host;
	private String chosenJson;
	private List<ItemStack> kit = List.of();
	private Match match = new Match(settings);
	private boolean matchRunning;
	/** Ticks until the match continues, or 0 when nothing is waiting. */
	private int nextRoundIn;
	private ArenaMap lastMap;
	private BlockPos supplyChest;
	private Twist twist = Twist.NONE;
	private Twist lastTwist;
	/** Seconds each side has held the hill. */
	private final Map<Object, Integer> held = new HashMap<>();
	private boolean suddenDeath;
	private int extraTicks;
	private boolean paused;
	private final Map<UUID, Vec3> pausedAt = new HashMap<>();
	private int mobs;
	private boolean contested;
	private boolean returnItems = true;
	private List<ArenaMap> ballot = List.of();
	private final Map<UUID, ArenaMap> votes = new HashMap<>();
	/** Gathering is skipped, but there is still a map to vote on. */
	private boolean voteOnly;
	private UUID juggernaut;
	private List<Item> ladder = List.of();
	private Optional<Object> armsWinner = Optional.empty();
	private int wave;
	private final Records records;

	public Game(MinecraftServer server) {
		this.server = server;
		board = new Board(server);
		bar.setVisible(false);
		records = new Records(file().resolveSibling("matchpoint-records.json"));
		load();
	}

	public Phase phase() {
		return phase;
	}

	// Who may do what

	public boolean mayControl(ServerPlayer player) {
		if (server.isSingleplayerOwner(player.nameAndId())) return true;
		return server.isDedicatedServer() && player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
	}

	public void onAction(ServerPlayer player, String action, String data) {
		if (mayControl(player)) {
			switch (action) {
				case "start" -> start(player, Settings.fromJson(data));
				case "stop" -> {
					cancelMatch();
					stop();
				}
				case "skip" -> skip();
				case "more" -> moreTime();
				case "pause" -> setPaused(!paused);
				case "reset" -> {
					cancelMatch();
					reset(null);
				}
				case "keep" -> {
					cancelMatch();
					keepChanges();
				}
				case "clearRecords" -> records.clear();
				default -> {
				}
			}
		}
		sendState(player);
	}

	public void sendState(ServerPlayer player) {
		if (!ServerPlayNetworking.canSend(player, Net.StateMessage.TYPE)) return;
		State state = new State();
		state.allowed = mayControl(player);
		if (state.allowed) {
			state.phase = phase;
			state.canReset = journal.isActive() && phase != Phase.RESTORING;
			state.nextRound = nextRoundIn > 0;
			state.canExtend = phase == Phase.GATHER && gatherLimit() > 0;
			state.paused = paused;
			state.match = matchRunning ? match.label() : "";
			state.records = records.lines();
			state.changedBlocks = journal.changedBlocks();
			for (ServerPlayer p : server.getPlayerList().getPlayers()) {
				state.players.add(new State.PlayerInfo(p.getStringUUID(), p.getPlainTextName()));
			}
		}
		ServerPlayNetworking.send(player, new Net.StateMessage(Settings.GSON.toJson(state)));
	}

	// Starting

	private void start(ServerPlayer host, Settings chosen) {
		if (phase == Phase.RESTORING || phase.running()) return;
		long playing = server.getPlayerList().getPlayers().stream().filter(p -> !chosen.spectators.contains(p.getStringUUID())).count();
		if (playing == 0) {
			host.sendSystemMessage(Component.literal("Matchpoint: nobody is set to play. Check the Players tab.").withStyle(ChatFormatting.RED));
			return;
		}
		if (chosen.usesItems() && chosen.gatherMode == Settings.GatherMode.LOADOUT && chosen.loadouts.isEmpty()) {
			host.sendSystemMessage(Component.literal("Matchpoint: make a loadout first, in the Items tab.").withStyle(ChatFormatting.RED));
			return;
		}
		if (chosen.goal == Settings.Goal.INFECTION) chosen.teams = 0;
		if (!matchRunning || !match.continuesWith(chosen)) {
			match = new Match(chosen);
			matchRunning = !match.single();
		}
		nextRoundIn = 0;
		UUID hostId = host.getUUID();
		// The kit is what the host holds right now, so take it before anything is put back.
		// On a replay that would only be what survived the last fight, so use the same kit again.
		boolean replay = phase == Phase.ENDED && journal.isActive() && settings.gatherMode == Settings.GatherMode.KIT && !this.kit.isEmpty();
		if (!replay) {
			this.kit = new ArrayList<>();
			for (int i = 0; i < host.getInventory().getContainerSize(); i++) this.kit.add(host.getInventory().getItem(i).copy());
		}
		List<ItemStack> kit = this.kit;
		this.host = hostId;
		chosenJson = chosen.toJson();
		if (journal.isActive() && chosen.autoReset) {
			reset(() -> begin(hostId, chosen, kit));
		} else {
			begin(hostId, chosen, kit);
		}
	}

	private void begin(UUID hostId, Settings chosen, List<ItemStack> kit) {
		ServerPlayer host = server.getPlayerList().getPlayer(hostId);
		if (host == null) {
			cancelMatch();
			return;
		}
		settings = chosen;
		match.round++;
		supplyChest = null;
		held.clear();
		suddenDeath = false;
		voteOnly = false;
		juggernaut = null;
		armsWinner = Optional.empty();
		wave = 0;
		votes.clear();
		if (settings.twist == Twist.RANDOM) {
			List<Twist> choices = Twist.REAL.stream().filter(t -> t != lastTwist && (t != Twist.TNT_RAIN || settings.tntExplodes)).toList();
			twist = choices.get(server.overworld().getRandom().nextInt(choices.size()));
		} else {
			twist = settings.twist;
		}
		lastTwist = twist;
		itemRules = new ItemRules(settings);
		returnItems = settings.returnItems;
		if (!journal.isActive()) {
			journal.begin(server);
			worldBackup = saveWorldState();
		}
		for (ServerPlayer player : List.copyOf(server.getPlayerList().getPlayers())) backUp(revive(player));
		save();
		arena = host.level().dimension();
		center = host.blockPosition();
		contestants.clear();
		applyRules();
		trimMobs();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			resetPlayer(player);
			if (settings.spectators.contains(player.getStringUUID())) {
				player.setGameMode(GameType.SPECTATOR);
			} else {
				contestants.put(player.getUUID(), new Contestant(player.getUUID(), player.getPlainTextName()));
			}
			bar.addPlayer(player);
		}
		if (settings.map == ArenaMap.RANDOM) {
			List<ArenaMap> choices = ArenaMap.BUILT.stream().filter(m -> m != lastMap).toList();
			settings.map = choices.get(server.overworld().getRandom().nextInt(choices.size()));
		}
		if (settings.map == ArenaMap.VOTE) {
			List<ArenaMap> choices = new ArrayList<>(ArenaMap.BUILT.stream().filter(m -> m != lastMap).toList());
			Collections.shuffle(choices);
			ballot = choices.subList(0, 4);
		} else {
			lastMap = settings.map;
		}
		if (settings.mapSize == Settings.MapSize.AUTO) settings.mapSize = Settings.MapSize.fitting(contestants.size());
		if (matchRunning) showBoard();
		if (!settings.usesItems()) {
			voteOrBuild();
			return;
		}
		switch (settings.gatherMode) {
			case TIMER, ITEM_LIMIT -> startGathering();
			case LOADOUT -> {
				if (settings.loadout.equals(Settings.PLAYERS_CHOOSE)) {
					startChoosing();
				} else {
					Loadout random = settings.loadouts.get(server.overworld().getRandom().nextInt(settings.loadouts.size()));
					eachContestant((c, p) -> c.loadout = settings.loadoutPicks.getOrDefault(c.id.toString(), settings.loadout.equals(Settings.RANDOM_LOADOUT) ? random.id : settings.loadout));
					giveLoadouts();
					voteOrBuild();
				}
			}
			case KIT -> {
				eachContestant((c, p) -> {
					for (int i = 0; i < kit.size(); i++) p.getInventory().setItem(i, kit.get(i).copy());
					itemRules.enforce(p, true);
				});
				voteOrBuild();
			}
			case RANDOM -> {
				List<ItemStack> shared = itemRules.randomLoot(server.overworld().getRandom(), server.registryAccess());
				eachContestant((c, p) -> {
					List<ItemStack> loot = settings.sameLoot ? shared : itemRules.randomLoot(p.getRandom(), server.registryAccess());
					loot.forEach(stack -> p.getInventory().add(stack.copy()));
				});
				voteOrBuild();
			}
		}
	}

	private void backUp(ServerPlayer player) {
		backups.computeIfAbsent(player.getUUID(), id -> PlayerBackup.save(player));
	}

	private void resetPlayer(ServerPlayer player) {
		clearModifiers(player);
		PlayerBackup.clear(player);
	}

	private void setPhase(Phase next) {
		phase = next;
		clock = 0;
		server.getPlayerList().getPlayers().forEach(this::sendState);
	}

	// Voting

	/** Votes are cast while gathering when there is gathering. Otherwise this makes time for it. */
	private void voteOrBuild() {
		if (settings.map != ArenaMap.VOTE) {
			buildMap();
			return;
		}
		voteOnly = true;
		extraTicks = 0;
		setPhase(Phase.GATHER);
		eachContestant((c, p) -> p.setGameMode(GameType.ADVENTURE));
		title(Component.literal("Vote for a map").withStyle(ChatFormatting.AQUA), Component.literal("Open chat and click one"), 60);
		bar.setVisible(true);
		offerVote();
	}

	private void offerVote() {
		if (settings.map != ArenaMap.VOTE) return;
		MutableComponent message = Component.literal("Vote for the map: ").withStyle(ChatFormatting.AQUA);
		for (int i = 0; i < ballot.size(); i++) {
			int number = i + 1;
			message.append(Component.literal("[" + ballot.get(i).label + "]").withStyle(s -> s.withColor(ChatFormatting.GREEN).withClickEvent(new ClickEvent.RunCommand("/mapvote " + number)))).append(" ");
		}
		eachContestant((c, p) -> p.sendSystemMessage(message));
	}

	public String vote(ServerPlayer player, int number) {
		Contestant c = contestants.get(player.getUUID());
		if (phase != Phase.GATHER || settings.map != ArenaMap.VOTE || c == null) return "There is nothing to vote on right now.";
		if (number < 1 || number > ballot.size()) return "Choose a number from 1 to " + ballot.size() + ".";
		ArenaMap map = ballot.get(number - 1);
		if (votes.put(c.id, map) != map) broadcast(Component.literal(c.name + " votes for " + map.label).withStyle(ChatFormatting.GRAY));
		if (voteOnly) c.ready = true;
		return null;
	}

	private void countVotes() {
		if (settings.map != ArenaMap.VOTE) return;
		List<ArenaMap> order = new ArrayList<>(ballot);
		// Ties are settled by luck.
		Collections.shuffle(order);
		settings.map = order.stream().max(Comparator.comparingLong(m -> votes.values().stream().filter(v -> v == m).count())).orElse(ArenaMap.COLOSSEUM);
		lastMap = settings.map;
		broadcast(Component.literal("The map is " + settings.map.label + "!").withStyle(ChatFormatting.GREEN));
	}

	// Gathering

	private static final Component CHOOSE = Component.literal("Choose your loadout: ").withStyle(ChatFormatting.AQUA);

	/** Everyone clicks the loadout they want in chat. Works without the mod. */
	private void startChoosing() {
		extraTicks = 0;
		setPhase(Phase.GATHER);
		eachContestant((c, p) -> {
			p.setGameMode(GameType.ADVENTURE);
			c.loadout = settings.loadoutPicks.get(c.id.toString());
			if (c.loadout != null) {
				c.ready = true;
				return;
			}
			MutableComponent message = CHOOSE.copy();
			for (int i = 0; i < settings.loadouts.size(); i++) {
				int number = i + 1;
				message.append(Component.literal("[" + settings.loadouts.get(i).name + "]").withStyle(s -> s.withColor(ChatFormatting.GREEN).withClickEvent(new ClickEvent.RunCommand("/loadout " + number)))).append(" ");
			}
			p.sendSystemMessage(message);
		});
		title(Component.literal("Pick a loadout").withStyle(ChatFormatting.AQUA), Component.literal("Open chat and click one"), 60);
		bar.setVisible(true);
		offerVote();
	}

	public String chooseLoadout(ServerPlayer player, int number) {
		Contestant c = contestants.get(player.getUUID());
		if (phase != Phase.GATHER || settings.gatherMode != Settings.GatherMode.LOADOUT || c == null) return "There is no loadout to choose right now.";
		if (number < 1 || number > settings.loadouts.size()) return "Choose a number from 1 to " + settings.loadouts.size() + ".";
		Loadout chosen = settings.loadouts.get(number - 1);
		c.loadout = chosen.id;
		c.ready = true;
		player.sendSystemMessage(Component.literal("You'll play with " + chosen.name).withStyle(ChatFormatting.GREEN));
		return null;
	}

	private void giveLoadouts() {
		eachContestant((c, p) -> {
			Loadout loadout = settings.loadouts.stream().filter(l -> l.id.equals(c.loadout)).findFirst()
				.or(() -> settings.loadouts.stream().filter(l -> l.id.equals(settings.loadout)).findFirst()).orElse(settings.loadouts.getFirst());
			setItems(p, loadout.read(server.registryAccess()));
		});
	}

	private static void setItems(ServerPlayer player, List<ItemStack> items) {
		for (int i = 0; i < Math.min(items.size(), player.getInventory().getContainerSize()); i++) player.getInventory().setItem(i, items.get(i).copy());
	}

	private static List<ItemStack> copyItems(ServerPlayer player) {
		List<ItemStack> items = new ArrayList<>();
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) items.add(player.getInventory().getItem(i).copy());
		return items;
	}

	private void moreTime() {
		if (phase != Phase.GATHER || gatherLimit() == 0) return;
		extraTicks += 1200;
		broadcast(Component.literal("1 more minute!").withStyle(ChatFormatting.GREEN));
		sound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1);
	}

	private void startGathering() {
		extraTicks = 0;
		setPhase(Phase.GATHER);
		boolean timer = settings.gatherMode == Settings.GatherMode.TIMER;
		String rule = timer ? "Grab what you need. " + Settings.duration(settings.gatherSeconds) + "!"
			: "Pick " + settings.itemSlots + (settings.itemSlots == 1 ? " item" : " items") + " to fight with";
		eachContestant((c, p) -> p.setGameMode(GameType.CREATIVE));
		title(Component.literal("Gather!").withStyle(ChatFormatting.GREEN), Component.literal(rule), 50);
		Component ready = Component.literal("[I'm ready]").withStyle(s -> s.withColor(ChatFormatting.GREEN).withBold(true).withClickEvent(new ClickEvent.RunCommand("/ready")));
		eachContestant((c, p) -> p.sendSystemMessage(Component.literal("Open your inventory to grab items. Done early? Click ").append(ready).append(" or type /ready")));
		bar.setVisible(true);
		offerVote();
	}

	private int gatherLimit() {
		if (voteOnly) return VOTE_SECONDS;
		if (settings.gatherMode == Settings.GatherMode.LOADOUT) return CHOOSE_SECONDS;
		return settings.gatherMode == Settings.GatherMode.TIMER ? settings.gatherSeconds : settings.limitSeconds;
	}

	private void tickGathering() {
		eachContestant((c, p) -> {
			if (voteOnly) return;
			itemRules.enforce(p, true);
			if (settings.gatherMode == Settings.GatherMode.ITEM_LIMIT && clock % 40 == 20) {
				p.sendOverlayMessage(Component.literal(ItemRules.usedSlots(p) + " / " + settings.itemSlots + " items"));
			}
		});
		long online = contestants.values().stream().filter(c -> player(c) != null).count();
		long ready = contestants.values().stream().filter(c -> player(c) != null && c.ready).count();
		int limit = gatherLimit() == 0 ? 0 : gatherLimit() * 20 + extraTicks;
		int left = limit - clock;
		if (clock % 10 == 0) {
			String text = limit > 0 ? (voteOnly ? "Vote for a map: " : settings.gatherMode == Settings.GatherMode.LOADOUT ? "Choose a loadout: " : "Gather items: ") + clockText(left) : "Pick your items";
			if (ready > 0 || limit == 0) text += "  (" + ready + "/" + online + " ready)";
			bar.setName(Component.literal(text));
			bar.setProgress(limit > 0 ? Math.clamp((float) left / limit, 0f, 1f) : online == 0 ? 0 : (float) ready / online);
			bar.setColor(limit > 0 && left < 200 ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.GREEN);
		}
		if (limit > 0 && left > 0 && left <= 100 && left % 20 == 0) sound(SoundEvents.NOTE_BLOCK_HAT.value(), 1);
		if (online > 0 && (ready == online || limit > 0 && left <= 0)) endGathering();
	}

	public String markReady(ServerPlayer player) {
		Contestant c = contestants.get(player.getUUID());
		if (phase != Phase.GATHER || c == null) return "There is nothing to get ready for right now.";
		c.ready = !c.ready;
		broadcast(Component.literal(c.name + (c.ready ? " is ready" : " is no longer ready")).withStyle(c.ready ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
		return null;
	}

	/** The host's "start the fight now" button. */
	private void skip() {
		if (phase == Phase.GATHER) endGathering();
	}

	private void endGathering() {
		eachContestant((c, p) -> {
			p.closeContainer();
			p.containerMenu.setCarried(ItemStack.EMPTY);
			if (!voteOnly) itemRules.enforce(p, true);
			// Stops anyone placing blocks or dropping items while the map is being prepared.
			p.setGameMode(GameType.ADVENTURE);
			freeze(p, true);
		});
		if (voteOnly) {
			buildMap();
		} else if (settings.gatherMode == Settings.GatherMode.LOADOUT) {
			giveLoadouts();
			buildMap();
		} else if (settings.cleanBeforeFight) {
			bar.setName(Component.literal("Tidying up"));
			setPhase(Phase.RESTORING);
			journal.startRestore(server, true, () -> {
				trimMobs();
				buildMap();
			});
		} else {
			buildMap();
		}
	}

	private void buildMap() {
		countVotes();
		contestants.values().removeIf(c -> player(c) == null);
		starts = null;
		eachContestant((c, p) -> {
			p.setGameMode(GameType.ADVENTURE);
			freeze(p, true);
		});
		bar.setVisible(true);
		if (settings.map == ArenaMap.MY_WORLD) {
			startCountdown();
			return;
		}
		bar.setName(Component.literal("Building the map"));
		builder = new MapBuilder(arenaLevel(), center, settings.map, settings.mapSize.radius, Math.max(1, contestants.size()));
		setPhase(Phase.BUILDING);
	}

	private void tickBuilding() {
		if (!builder.tick()) return;
		center = builder.center;
		starts = builder.starts();
		builder = null;
		startCountdown();
	}

	// Countdown

	private ServerLevel arenaLevel() {
		ServerLevel level = server.getLevel(arena);
		return level != null ? level : server.overworld();
	}

	private void startCountdown() {
		contestants.values().removeIf(c -> player(c) == null);
		if (contestants.isEmpty()) {
			stop();
			return;
		}
		setPhase(Phase.COUNTDOWN);
		assignTeams();
		List<Contestant> order = new ArrayList<>(contestants.values());
		Collections.shuffle(order);
		// Teammates start next to each other.
		order.sort(Comparator.comparingInt(c -> c.team));
		List<Vec3> spots = starts != null ? starts : Arena.spots(arenaLevel(), center, order.size(), settings.spacing);
		Vec3 middle = Vec3.atBottomCenterOf(center);
		for (int i = 0; i < order.size(); i++) {
			Contestant c = order.get(i);
			// When you always come back, one life is all the counting there is.
			c.lives = settings.endless() ? 1 : settings.lives;
			c.bonusHearts = matchRunning && settings.underdog ? bonusHearts(c) : 0;
			c.spot = spots.get(i);
			c.yaw = yawTowards(c.spot, middle);
			ServerPlayer player = revive(player(c));
			moveTo(player, c.spot, c.yaw);
			prepareFighter(c, player);
			if (c.bonusHearts > 0) player.sendSystemMessage(Component.literal("You're behind, so you get " + c.bonusHearts + (c.bonusHearts == 1 ? " extra heart" : " extra hearts") + " this round").withStyle(ChatFormatting.LIGHT_PURPLE));
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (!contestants.containsKey(player.getUUID())) moveTo(player, middle.add(0, 12, 0), 0);
		}
		contested = sidesAlive().size() > 1;
		showBoard();
		bar.setName(Component.literal(matchRunning ? match.label() : "Get ready"));
		bar.setColor(BossEvent.BossBarColor.YELLOW);
		bar.setProgress(1);
	}

	/** One heart for each round the best player is ahead. */
	private int bonusHearts(Contestant c) {
		int best = contestants.values().stream().mapToInt(o -> match.stats(o.id, o.name).wins).max().orElse(0);
		return Math.min(5, best - match.stats(c.id, c.name).wins);
	}

	private void prepareFighter(Contestant c, ServerPlayer player) {
		setModifier(player, Attributes.MAX_HEALTH, HEARTS, (startingHearts(c) - 10) * 2, AttributeModifier.Operation.ADD_VALUE);
		setModifier(player, Attributes.ATTACK_SPEED, COOLDOWN, settings.noCooldown ? 1000 : 0, AttributeModifier.Operation.ADD_VALUE);
		twist.changes.forEach((attribute, share) -> setModifier(player, attribute, TWIST, share, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		if (twist == Twist.KNOCKBACK) setModifier(player, Attributes.ATTACK_KNOCKBACK, TWIST, 3, AttributeModifier.Operation.ADD_VALUE);
		if (twist == Twist.BLACKOUT) player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, MobEffectInstance.INFINITE_DURATION, 0, false, false));
		applyRole(c, player);
		c.health = player.getMaxHealth();
		PlayerBackup.heal(player);
		if (settings.reveal == Settings.Reveal.ALWAYS) reveal(player);
	}

	private int startingHearts(Contestant c) {
		int hearts = twist == Twist.GLASS ? 1 : settings.hearts + settings.handicaps.getOrDefault(c.id.toString(), 0);
		return Math.max(1, hearts) + c.bonusHearts;
	}

	private static void reveal(ServerPlayer player) {
		player.addEffect(new MobEffectInstance(MobEffects.GLOWING, MobEffectInstance.INFINITE_DURATION, 0, false, false));
	}

	private void tickCountdown() {
		eachContestant((c, p) -> {
			if (p.position().distanceToSqr(c.spot) > 0.3) moveTo(p, c.spot, p.getYRot());
		});
		int counting = clock - READY_TICKS;
		if (counting < 0 || counting % 20 != 0) return;
		int number = COUNT_FROM - counting / 20;
		if (number > 0) {
			ChatFormatting color = number == 3 ? ChatFormatting.GREEN : number == 2 ? ChatFormatting.YELLOW : ChatFormatting.RED;
			title(Component.literal(String.valueOf(number)).withStyle(color, ChatFormatting.BOLD), Component.empty(), 20);
			sound(SoundEvents.NOTE_BLOCK_PLING.value(), 1);
		} else {
			startFight();
		}
	}

	// Fighting

	private void startFight() {
		ladder = new ArrayList<>();
		for (int i = 0; i < settings.weapons; i++) ladder.add(LADDER.get(Math.round(i * (LADDER.size() - 1f) / (settings.weapons - 1))));
		eachContestant((c, p) -> {
			freeze(p, false);
			p.setGameMode(fightMode());
			PlayerBackup.heal(p);
			if (settings.goal == Settings.Goal.ARMS_RACE) giveWeapon(c, p);
			else itemRules.giveStarterGear(p);
			giveTracker(p);
			c.gear = copyItems(p);
		});
		if (settings.showHealth) board.showHealth();
		String subtitle = settings.graceSeconds > 0 ? "No fighting for " + Settings.duration(settings.graceSeconds) : switch (settings.goal) {
			case LAST_STANDING -> settings.pvp ? "Last one standing wins" : "Survive!";
			case MOST_KILLS -> "Most kills in " + settings.fightMinutes + " min wins";
			case HILL -> "Hold the middle for " + Settings.duration(settings.hillSeconds);
			case JUGGERNAUT -> "Kill the juggernaut to become it";
			case ARMS_RACE -> "Every kill gives you the next weapon";
			case INFECTION -> "Don't get caught by the infected";
		};
		if (twist != Twist.NONE) {
			broadcast(Component.literal("This round's twist: " + twist.label + ". ").withStyle(ChatFormatting.LIGHT_PURPLE).append(Component.literal(twist.description).withStyle(ChatFormatting.GRAY)));
			if (settings.graceSeconds == 0) subtitle = twist.label + "!  " + subtitle;
		}
		title(Component.literal("GO!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Component.literal(subtitle), 30);
		sound(SoundEvents.NOTE_BLOCK_PLING.value(), 2);
		if (settings.borderMinutes > 0) {
			shrinkBorder(borderReach() * 2, settings.borderMinutes * 1200L);
		}
		setPhase(Phase.FIGHT);
		if (settings.goal == Settings.Goal.INFECTION && contested) startInfection();
	}

	private GameType fightMode() {
		return settings.building ? GameType.SURVIVAL : GameType.ADVENTURE;
	}

	/** Far enough out that nobody starts outside it. */
	private double borderReach() {
		return settings.map != ArenaMap.MY_WORLD ? settings.mapSize.radius + 4 : Math.max(Arena.radius(contestants.size(), settings.spacing) + 30, 40);
	}

	private void shrinkBorder(double from, long ticks) {
		WorldBorder border = arenaLevel().getWorldBorder();
		border.setCenter(center.getX() + 0.5, center.getZ() + 0.5);
		border.setSize(from);
		border.lerpSizeBetween(from, Math.min(from, suddenDeath ? Math.min(10, settings.borderSize) : settings.borderSize), ticks, arenaLevel().getGameTime());
	}

	/** Time is up, but nobody has won yet: outline everyone and close in fast. */
	private void startSuddenDeath() {
		suddenDeath = true;
		double wide = borderReach() * 2;
		shrinkBorder(settings.borderMinutes > 0 ? Math.min(wide, arenaLevel().getWorldBorder().getSize()) : wide, SUDDEN_DEATH_TICKS / 2);
		rule(GameRules.NATURAL_HEALTH_REGENERATION, false);
		eachContestant((c, p) -> {
			if (c.lives > 0) reveal(p);
		});
		title(Component.literal("Sudden death!").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD), Component.literal("No healing, and the border is closing in"), 60);
		sound(SoundEvents.NOTE_BLOCK_PLING.value(), 0.5f);
	}

	private void tickFight() {
		if (clock % 5 == 0) {
			eachContestant((c, p) -> {
				if (c.camp != Camp.INFECTED) itemRules.enforce(p, false);
			});
		}
		bringBack();
		if (starts != null) {
			eachContestant((c, p) -> {
				if (fighting(c, p) && p.getY() < center.getY() - MapBuilder.DEATH_DEPTH) {
					p.hurtServer(p.level(), p.damageSources().fellOutOfWorld(), Float.MAX_VALUE);
				}
			});
		}
		eachContestant((c, p) -> c.health = p.getHealth() + p.getAbsorptionAmount());
		tickReveal();
		tickTwist();
		if (settings.tracker && clock % 20 == 0) tickTrackers();
		if (settings.waveMinutes > 0 && settings.hostileMobs && clock % (settings.waveMinutes * 1200) == 200) spawnWave();
		if (settings.goal == Settings.Goal.HILL) tickHill();
		if (settings.goal == Settings.Goal.JUGGERNAUT) tickJuggernaut();
		if (settings.goal == Settings.Goal.ARMS_RACE) tickArmsRace();
		if (phase != Phase.FIGHT) return;
		if (settings.supplyMinutes > 0 && clock % (settings.supplyMinutes * 1200) == 0) dropSupplies();
		int limit = settings.fightMinutes * 1200 + (suddenDeath ? SUDDEN_DEATH_TICKS : 0);
		int left = limit - clock;
		int grace = settings.graceSeconds * 20 - clock;
		if (grace == 0 && settings.graceSeconds > 0) {
			title(Component.literal("Fight!").withStyle(ChatFormatting.RED), Component.literal("The grace period is over"), 30);
			sound(SoundEvents.NOTE_BLOCK_PLING.value(), 2);
		}
		if (clock % 10 == 0) {
			long alive = contestants.values().stream().filter(c -> c.lives > 0).count();
			String text = switch (settings.goal) {
				case LAST_STANDING -> suddenDeath ? "Sudden death" : alive + (alive == 1 ? " player left" : " players left");
				case MOST_KILLS -> "Most kills wins";
				case HILL -> leaderText("Hold the ring in the middle");
				case JUGGERNAUT -> leaderText("Kill the juggernaut");
				case ARMS_RACE -> contestants.values().stream().max(Comparator.comparingInt(c -> c.level)).filter(c -> c.level > 0)
					.map(c -> c.name + " leads: weapon " + (c.level + 1) + " of " + ladder.size()).orElse("Get a kill for the next weapon");
				case INFECTION -> {
					long survivors = contestants.values().stream().filter(c -> c.lives > 0 && c.camp == Camp.SURVIVORS).count();
					yield survivors + (survivors == 1 ? " survivor left" : " survivors left");
				}
			};
			if (grace > 0) text += "  -  grace " + clockText(grace);
			else if (limit > 0) text += "  -  " + clockText(left);
			bar.setName(Component.literal(text));
			bar.setColor(BossEvent.BossBarColor.RED);
			bar.setProgress(limit > 0 ? Math.clamp((float) left / limit, 0f, 1f) : settings.goal.timed() ? Math.clamp((float) held.values().stream().mapToInt(i -> i).max().orElse(0) / settings.hillSeconds, 0f, 1f)
				: contestants.isEmpty() ? 0 : (float) alive / contestants.size());
		}
		checkForWinner();
		if (phase == Phase.FIGHT && limit > 0 && left <= 0) {
			if (settings.goal == Settings.Goal.LAST_STANDING && settings.suddenDeath && contested && !suddenDeath) startSuddenDeath();
			else finish(timeUpWinner());
		}
	}

	private void tickReveal() {
		switch (settings.reveal) {
			case FLASHING -> {
				int flash = clock % 1200;
				if (clock >= 1200 && flash <= 40 && flash % 20 == 0) {
					eachContestant((c, p) -> {
						if (c.lives > 0) p.addEffect(new MobEffectInstance(MobEffects.GLOWING, 10, 0, false, false));
					});
				}
			}
			case LAST_TWO -> {
				if (clock % 20 != 0 || contestants.size() <= 2 || contestants.values().stream().filter(c -> c.lives > 0).count() != 2) return;
				eachContestant((c, p) -> {
					if (c.lives > 0 && !p.hasEffect(MobEffects.GLOWING)) reveal(p);
				});
			}
			case LEADER -> {
				if (clock % 20 != 0 || suddenDeath) return;
				int best = contestants.values().stream().mapToInt(this::lead).max().orElse(0);
				eachContestant((c, p) -> {
					if (best > 0 && c.lives > 0 && lead(c) == best) p.addEffect(new MobEffectInstance(MobEffects.GLOWING, 30, 0, false, false));
				});
			}
			case NEVER, ALWAYS -> {
			}
		}
	}

	/** Match score first, then kills this round. */
	private int lead(Contestant c) {
		return (matchRunning ? match.score(match.byTeam() && c.team >= 0 ? c.team : c.id) * 1000 : 0) + c.kills;
	}

	private void swapPlaces() {
		List<ServerPlayer> players = new ArrayList<>();
		eachContestant((c, p) -> {
			if (fighting(c, p)) players.add(p);
		});
		if (players.size() < 2) return;
		List<Vec3> places = new ArrayList<>(players.stream().map(Entity::position).toList());
		Collections.rotate(places, 1);
		for (int i = 0; i < players.size(); i++) {
			players.get(i).stopRiding();
			moveTo(players.get(i), places.get(i), players.get(i).getYRot());
			players.get(i).resetFallDistance();
		}
		title(Component.empty(), Component.literal("Swap!").withStyle(ChatFormatting.LIGHT_PURPLE), 20);
		sound(SoundEvents.PLAYER_TELEPORT, 1);
	}

	private void tickHill() {
		ServerLevel level = arenaLevel();
		if (clock % 10 == 0) {
			for (int i = 0; i < 24; i++) {
				double x = center.getX() + 0.5 + Math.cos(Math.TAU * i / 24) * HILL_RADIUS, z = center.getZ() + 0.5 + Math.sin(Math.TAU * i / 24) * HILL_RADIUS;
				BlockPos column = BlockPos.containing(x, center.getY(), z);
				double y = level.dimensionType().hasCeiling() ? center.getY() : level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column).getY();
				level.sendParticles(ParticleTypes.HAPPY_VILLAGER, x, y + 0.3, z, 1, 0, 0.1, 0, 0);
			}
		}
		if (clock % 20 != 0 || clock < settings.graceSeconds * 20) return;
		Set<Object> there = new HashSet<>();
		eachContestant((c, p) -> {
			double dx = p.getX() - center.getX() - 0.5, dz = p.getZ() - center.getZ() - 0.5;
			if (fighting(c, p) && dx * dx + dz * dz <= HILL_RADIUS * HILL_RADIUS && Math.abs(p.getY() - center.getY()) < 10) there.add(side(c));
		});
		if (there.size() != 1) return;
		Object holder = there.iterator().next();
		int seconds = held.merge(holder, 1, Integer::sum);
		showBoard();
		if (seconds >= settings.hillSeconds) finish(Optional.of(holder));
	}

	private String leaderText(String nobody) {
		return held.entrySet().stream().max(Map.Entry.comparingByValue())
			.map(e -> sideName(e.getKey()) + " leads: " + e.getValue() + " of " + settings.hillSeconds + " seconds").orElse(nobody);
	}

	/** In the round and on their feet, not watching until they come back. */
	private static boolean fighting(Contestant c, ServerPlayer p) {
		return c.lives > 0 && c.backAt == 0 && p.isAlive();
	}

	private List<Contestant> fighters() {
		List<Contestant> fighters = new ArrayList<>();
		eachContestant((c, p) -> {
			if (fighting(c, p)) fighters.add(c);
		});
		return fighters;
	}

	// Twists that keep happening

	private void tickTwist() {
		RandomSource random = arenaLevel().getRandom();
		switch (twist) {
			case SWAP -> {
				if (clock % SWAP_TICKS == 0) swapPlaces();
			}
			case GHOSTS -> {
				if (clock % 5 == 0) eachContestant((c, p) -> {
					if (fighting(c, p) && p.isShiftKeyDown()) p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 10, 0, false, false));
				});
			}
			case TNT_RAIN -> {
				if (clock % 80 == 0) eachContestant((c, p) -> {
					if (!fighting(c, p)) return;
					PrimedTnt tnt = new PrimedTnt(p.level(), p.getX() + random.nextInt(11) - 5, p.getY() + 14, p.getZ() + random.nextInt(11) - 5, null);
					tnt.setFuse(50);
					p.level().addFreshEntity(tnt);
				});
			}
			case LUCKY -> {
				if (clock % 600 == 0) eachContestant((c, p) -> {
					if (!fighting(c, p)) return;
					ItemStack item = itemRules.randomItem(random, server.registryAccess());
					if (item.isEmpty()) return;
					p.sendOverlayMessage(Component.literal("Lucky dip: ").append(item.getHoverName()).withStyle(ChatFormatting.LIGHT_PURPLE));
					hand(p, item);
				});
			}
			default -> {
			}
		}
	}

	private static void hand(ServerPlayer player, ItemStack item) {
		if (!player.getInventory().add(item)) player.spawnAtLocation(player.level(), item);
	}

	// Tracker

	private static boolean isTracker(ItemStack stack) {
		return stack.is(Items.COMPASS) && stack.has(DataComponents.LODESTONE_TRACKER);
	}

	private void giveTracker(ServerPlayer player) {
		if (!settings.tracker || player.getInventory().hasAnyMatching(Game::isTracker)) return;
		ItemStack compass = new ItemStack(Items.COMPASS);
		compass.set(DataComponents.ITEM_NAME, Component.literal("Tracker"));
		compass.set(DataComponents.LODESTONE_TRACKER, new LodestoneTracker(Optional.empty(), false));
		player.getInventory().add(compass);
	}

	private void tickTrackers() {
		eachContestant((c, p) -> {
			if (!fighting(c, p)) return;
			ServerPlayer nearest = null;
			for (Contestant o : fighters()) {
				ServerPlayer enemy = player(o);
				if (!side(o).equals(side(c)) && enemy.level() == p.level() && (nearest == null || enemy.distanceToSqr(p) < nearest.distanceToSqr(p))) nearest = enemy;
			}
			LodestoneTracker target = new LodestoneTracker(Optional.ofNullable(nearest).map(n -> GlobalPos.of(n.level().dimension(), n.blockPosition())), false);
			for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
				ItemStack stack = p.getInventory().getItem(i);
				if (isTracker(stack)) stack.set(DataComponents.LODESTONE_TRACKER, target);
			}
			if (nearest != null && (isTracker(p.getMainHandItem()) || isTracker(p.getOffhandItem()))) {
				p.sendOverlayMessage(Component.literal(nearest.getPlainTextName() + ": " + Math.round(nearest.distanceTo(p)) + " blocks away"));
			}
		});
	}

	// Monster waves

	private void spawnWave() {
		wave++;
		ServerLevel level = arenaLevel();
		RandomSource random = level.getRandom();
		List<Vec3> spots = contestants.values().stream().map(c -> c.spot).filter(java.util.Objects::nonNull).toList();
		List<Contestant> fighters = fighters();
		if (spots.isEmpty() || fighters.isEmpty()) return;
		int size = Math.min(4 + wave * 2, 24);
		for (int i = 0; i < size; i++) {
			BlockPos at = BlockPos.containing(spots.get(random.nextInt(spots.size()))).offset(random.nextInt(3) - 1, 0, random.nextInt(3) - 1);
			var type = wave >= 3 && random.nextInt(4) == 0 ? EntityTypes.VINDICATOR : random.nextInt(3) == 0 ? EntityTypes.SPIDER : EntityTypes.HUSK;
			Mob mob = type.spawn(level, at, EntitySpawnReason.EVENT);
			if (mob != null) mob.setTarget(player(fighters.get(random.nextInt(fighters.size()))));
		}
		title(Component.empty(), Component.literal("Monster wave " + wave + "!").withStyle(ChatFormatting.RED), 40);
		sound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.5f);
	}

	// Juggernaut

	/** Changes that come with being the juggernaut or infected. */
	private void applyRole(Contestant c, ServerPlayer player) {
		boolean big = c.id.equals(juggernaut);
		setModifier(player, Attributes.MAX_HEALTH, ROLE, big ? 20 : 0, AttributeModifier.Operation.ADD_VALUE);
		setModifier(player, Attributes.ATTACK_DAMAGE, ROLE, big ? 0.5 : 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		setModifier(player, Attributes.SCALE, ROLE, big ? 0.3 : 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		setModifier(player, Attributes.MOVEMENT_SPEED, ROLE, c.camp == Camp.INFECTED ? 0.15 : 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
	}

	private void crown(Contestant c) {
		Contestant before = juggernaut == null ? null : contestants.get(juggernaut);
		juggernaut = c.id;
		if (before != null && player(before) != null) applyRole(before, player(before));
		ServerPlayer player = player(c);
		applyRole(c, player);
		player.setHealth(player.getMaxHealth());
		player.addEffect(new MobEffectInstance(MobEffects.GLOWING, 30, 0, false, false));
		title(Component.empty(), Component.literal(c.name + " is the juggernaut!").withStyle(ChatFormatting.GOLD), 40);
		broadcast(Component.literal(c.name + " is the juggernaut!").withStyle(ChatFormatting.GOLD));
		sound(SoundEvents.NOTE_BLOCK_PLING.value(), 0.7f);
	}

	private void tickJuggernaut() {
		if (clock % 20 != 0) return;
		Contestant c = juggernaut == null ? null : contestants.get(juggernaut);
		if (c == null || c.lives <= 0 || player(c) == null) {
			List<Contestant> fighters = fighters();
			if (fighters.isEmpty()) return;
			crown(fighters.get(arenaLevel().getRandom().nextInt(fighters.size())));
			return;
		}
		if (!fighting(c, player(c))) return;
		player(c).addEffect(new MobEffectInstance(MobEffects.GLOWING, 30, 0, false, false));
		if (clock < settings.graceSeconds * 20) return;
		int seconds = held.merge(side(c), 1, Integer::sum);
		showBoard();
		if (seconds >= settings.hillSeconds) finish(Optional.of(side(c)));
	}

	// Arms race

	private void giveWeapon(Contestant c, ServerPlayer player) {
		List<ItemStack> items = new ArrayList<>(Collections.nCopies(41, ItemStack.EMPTY));
		Item item = ladder.get(Math.min(c.level, ladder.size() - 1));
		ItemStack weapon = new ItemStack(item);
		weapon.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
		items.set(0, weapon);
		items.set(8, new ItemStack(Items.COOKED_BEEF, 16));
		if (item == Items.BOW || item == Items.CROSSBOW) items.set(27, new ItemStack(Items.ARROW, 64));
		items.set(36, new ItemStack(Items.CHAINMAIL_BOOTS));
		items.set(37, new ItemStack(Items.CHAINMAIL_LEGGINGS));
		items.set(38, new ItemStack(Items.CHAINMAIL_CHESTPLATE));
		items.set(39, new ItemStack(Items.CHAINMAIL_HELMET));
		setItems(player, items);
		giveTracker(player);
	}

	private void tickArmsRace() {
		if (armsWinner.isPresent()) {
			finish(armsWinner);
			return;
		}
		if (clock % 20 != 0) return;
		eachContestant((c, p) -> {
			Item item = ladder.get(Math.min(c.level, ladder.size() - 1));
			boolean shoots = item == Items.BOW || item == Items.CROSSBOW;
			boolean armed = p.getInventory().hasAnyMatching(s -> s.is(item)) || p.containerMenu.getCarried().is(item);
			if (fighting(c, p) && (!armed || shoots && !p.getInventory().hasAnyMatching(s -> s.is(Items.ARROW)))) giveWeapon(c, p);
		});
	}

	// Infection

	private void startInfection() {
		Scoreboard scoreboard = server.getScoreboard();
		for (Camp camp : Camp.values()) {
			PlayerTeam team = scoreboard.addPlayerTeam(campTeam(camp));
			team.setDisplayName(Component.literal(camp == Camp.SURVIVORS ? "Survivors" : "Infected"));
			team.setColor(Optional.of(camp == Camp.SURVIVORS ? TeamColor.GREEN : TeamColor.RED));
			team.setAllowFriendlyFire(false);
		}
		List<Contestant> order = new ArrayList<>(contestants.values());
		Collections.shuffle(order);
		int first = Math.max(1, order.size() / 5);
		for (int i = 0; i < order.size(); i++) {
			Contestant c = order.get(i);
			c.camp = Camp.SURVIVORS;
			scoreboard.addPlayerToTeam(c.name, scoreboard.getPlayerTeam(campTeam(Camp.SURVIVORS)));
			if (i >= first || player(c) == null) continue;
			infect(c, 0);
			giveInfectedGear(player(c));
			applyRole(c, player(c));
		}
		showBoard();
	}

	private static String campTeam(Camp camp) {
		return TEAM_PREFIX + camp.name().toLowerCase(java.util.Locale.ROOT);
	}

	private void infect(Contestant c, int when) {
		c.camp = Camp.INFECTED;
		c.infectedAt = when;
		Scoreboard scoreboard = server.getScoreboard();
		scoreboard.addPlayerToTeam(c.name, scoreboard.getPlayerTeam(campTeam(Camp.INFECTED)));
		broadcast(Component.literal(c.name + " is infected!").withStyle(ChatFormatting.RED));
		ServerPlayer player = player(c);
		if (player != null) player.sendSystemMessage(Component.literal("You're infected. Catch the survivors! You always come back.").withStyle(ChatFormatting.YELLOW));
	}

	private void giveInfectedGear(ServerPlayer player) {
		List<ItemStack> items = new ArrayList<>(Collections.nCopies(41, ItemStack.EMPTY));
		items.set(0, new ItemStack(Items.IRON_SWORD));
		items.set(8, new ItemStack(Items.COOKED_BEEF, 16));
		items.set(39, new ItemStack(Items.ZOMBIE_HEAD));
		setItems(player, items);
		giveTracker(player);
	}

	private Set<Object> sidesAlive() {
		Set<Object> sides = new HashSet<>();
		for (Contestant c : contestants.values()) if (c.lives > 0) sides.add(side(c));
		return sides;
	}

	private static Object side(Contestant c) {
		return c.camp != null ? c.camp : c.team >= 0 ? c.team : c.id;
	}

	/** A round is won by a side, or by one infected player who held out the longest. */
	private static boolean won(Contestant c, Optional<Object> winner) {
		return winner.isPresent() && (winner.get().equals(side(c)) || winner.get().equals(c.id));
	}

	private String sideName(Object side) {
		if (side instanceof Camp camp) return camp == Camp.SURVIVORS ? "Survivors" : "Infected";
		return side instanceof Integer team ? TEAM_NAMES.get(team) + " team" : contestants.get(side).name;
	}

	private void checkForWinner() {
		if (settings.goal == Settings.Goal.INFECTION && contested) {
			Set<Object> camps = sidesAlive();
			if (!camps.contains(Camp.SURVIVORS)) {
				finish(contestants.values().stream().filter(c -> c.infectedAt > 0).max(Comparator.comparingInt(c -> c.infectedAt)).map(c -> c.id));
			} else if (!camps.contains(Camp.INFECTED)) {
				finish(Optional.of(Camp.SURVIVORS));
			}
			return;
		}
		Set<Object> alive = sidesAlive();
		if (alive.isEmpty()) finish(Optional.empty());
		// Playing alone is practice, so it only ends when that player dies.
		else if (contested && alive.size() == 1) finish(Optional.of(alive.iterator().next()));
	}

	/** What the round is about, or most lives and then most health. */
	private Optional<Object> timeUpWinner() {
		Map<Object, Float> scores = new HashMap<>();
		for (Contestant c : contestants.values()) {
			ServerPlayer p = player(c);
			if (c.lives <= 0 || p == null) continue;
			switch (settings.goal) {
				case LAST_STANDING -> scores.merge(side(c), c.lives * 10_000f + p.getHealth() + p.getAbsorptionAmount(), Float::sum);
				case MOST_KILLS -> scores.merge(side(c), (float) c.kills, Float::sum);
				case HILL, JUGGERNAUT -> scores.put(side(c), (float) held.getOrDefault(side(c), 0));
				case ARMS_RACE -> scores.merge(side(c), (float) c.level, Float::max);
				case INFECTION -> {
					if (c.camp == Camp.SURVIVORS) scores.put(side(c), 1f);
				}
			}
		}
		float best = scores.values().stream().max(Float::compare).orElse(0f);
		List<Object> top = scores.entrySet().stream().filter(e -> e.getValue() == best).map(Map.Entry::getKey).toList();
		return top.size() == 1 ? Optional.of(top.getFirst()) : Optional.empty();
	}

	/** How well a contestant's side did, better is higher. */
	private long rank(Contestant c, Optional<Object> winner) {
		if (won(c, winner)) return Long.MAX_VALUE;
		if (settings.goal == Settings.Goal.INFECTION) return c.infectedAt < 0 ? 1_000_000_000L : c.infectedAt;
		long best = 0;
		for (Contestant mate : contestants.values()) {
			if (!side(mate).equals(side(c))) continue;
			switch (settings.goal) {
				case LAST_STANDING -> best = Math.max(best, mate.outAt < 0 ? 1_000_000_000L + mate.lives : mate.outAt);
				case MOST_KILLS -> best += mate.kills;
				case HILL, JUGGERNAUT -> best = held.getOrDefault(side(c), 0);
				case ARMS_RACE -> best = Math.max(best, mate.level);
				case INFECTION -> {
				}
			}
		}
		return best;
	}

	/** Puts a chest in the middle, or fills the last one again. */
	public void dropSupplies() {
		ServerLevel level = arenaLevel();
		List<ItemStack> supplies = itemRules.supplies(level.getRandom(), server.registryAccess());
		if (supplies.isEmpty()) return;
		if (supplyChest == null || settings.supplyAnywhere || !level.getBlockState(supplyChest).is(Blocks.CHEST)) {
			supplyChest = settings.supplyAnywhere ? supplySpot(level) : level.dimensionType().hasCeiling() ? center : level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, center);
			level.setBlockAndUpdate(supplyChest, Blocks.CHEST.defaultBlockState());
		}
		if (!(level.getBlockEntity(supplyChest) instanceof ChestBlockEntity chest)) return;
		chest.clearContent();
		int slot = 1;
		for (ItemStack stack : supplies) {
			chest.setItem(slot, stack);
			slot += 4;
		}
		level.sendParticles(ParticleTypes.END_ROD, supplyChest.getX() + 0.5, supplyChest.getY() + 8, supplyChest.getZ() + 0.5, 150, 0.1, 5, 0.1, 0);
		broadcast(Component.literal(settings.supplyAnywhere ? "Supply drop!" : "Supply drop in the middle!").withStyle(ChatFormatting.AQUA)
			.append(Component.literal("  (" + supplyChest.getX() + ", " + supplyChest.getY() + ", " + supplyChest.getZ() + ")").withStyle(ChatFormatting.GRAY)));
		sound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.5f);
	}

	/** Somewhere random with solid ground, inside the border. */
	private BlockPos supplySpot(ServerLevel level) {
		RandomSource random = level.getRandom();
		double reach = Math.min(borderReach() - 8, level.getWorldBorder().getSize() / 2 - 2);
		for (int attempt = 0; attempt < 40 && !level.dimensionType().hasCeiling(); attempt++) {
			double angle = random.nextDouble() * Math.TAU, away = Math.sqrt(random.nextDouble()) * reach;
			BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, center.offset((int) (Math.cos(angle) * away), 0, (int) (Math.sin(angle) * away)));
			boolean onMap = starts == null || Math.abs(at.getY() - center.getY()) < 12;
			if (onMap && level.getBlockState(at.below()).isSolidRender() && level.getBlockState(at).isAir()) return at;
		}
		return level.dimensionType().hasCeiling() ? center : level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, center);
	}

	private Object matchKey(Contestant c) {
		return match.byTeam() && c.team >= 0 ? c.team : c.id;
	}

	private void showBoard() {
		if (!settings.scoreboard) return;
		List<Board.Row> rows = new ArrayList<>();
		for (Contestant c : contestants.values()) {
			boolean out = phase == Phase.FIGHT && c.lives <= 0;
			MutableComponent name = Component.literal(c.name);
			name.withStyle(out ? ChatFormatting.DARK_GRAY : c.camp != null ? c.camp == Camp.INFECTED ? ChatFormatting.RED : ChatFormatting.GREEN : c.id.equals(juggernaut) ? ChatFormatting.GOLD : c.team >= 0 ? TEAM_CHAT.get(c.team) : ChatFormatting.WHITE);
			MutableComponent value = Component.empty();
			int score = matchRunning || !match.single() ? match.score(matchKey(c)) : 0;
			if (!match.single()) value.append(Component.literal(score + "\u2605 ").withStyle(ChatFormatting.YELLOW));
			if (!settings.endless() && settings.lives > 1 && phase != Phase.GATHER) value.append(Component.literal(c.lives + "\u2764 ").withStyle(ChatFormatting.RED));
			if (settings.goal == Settings.Goal.ARMS_RACE && phase == Phase.FIGHT) value.append(Component.literal(Math.min(c.level + 1, ladder.size()) + "/" + ladder.size() + " ").withStyle(ChatFormatting.GREEN));
			if (settings.goal.timed()) value.append(Component.literal(held.getOrDefault(side(c), 0) + "s ").withStyle(ChatFormatting.GREEN));
			value.append(Component.literal(c.kills + "\u2694").withStyle(ChatFormatting.GRAY));
			rows.add(new Board.Row(c.name, score * 1000 + c.kills, name, value));
		}
		board.show(Component.literal(match.single() ? "Matchpoint" : match.label()).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), rows);
	}

	private void sendResults(Optional<Object> winner) {
		List<Contestant> order = new ArrayList<>(contestants.values());
		order.sort(Comparator.comparingLong((Contestant c) -> -rank(c, winner)).thenComparing(c -> -c.kills));
		for (int i = 0; i < Math.min(order.size(), 8); i++) {
			Contestant c = order.get(i);
			broadcast(Component.literal((i + 1) + ". " + c.name).withStyle(i == 0 ? ChatFormatting.GOLD : ChatFormatting.WHITE)
				.append(Component.literal("  " + roundScore(c) + c.kills + (c.kills == 1 ? " kill" : " kills")
					+ (matchRunning ? "  -  " + match.scoreText(match.score(matchKey(c))) + " so far" : "")).withStyle(ChatFormatting.GRAY)));
		}
	}

	/** How far they got at what the round was about. */
	private String roundScore(Contestant c) {
		return switch (settings.goal) {
			case HILL -> held.getOrDefault(side(c), 0) + "s on the hill, ";
			case JUGGERNAUT -> held.getOrDefault(side(c), 0) + "s as juggernaut, ";
			case ARMS_RACE -> c.level + " of " + ladder.size() + " weapons, ";
			case INFECTION -> c.infectedAt < 0 ? "survived, " : c.infectedAt == 0 ? "started infected, " : "lasted " + clockText(c.infectedAt) + ", ";
			case LAST_STANDING, MOST_KILLS -> "";
		};
	}

	/** Adds this round to the match. Kills and damage were already counted as they happened. */
	private void countRound(Optional<Object> winner) {
		List<Long> places = contestants.values().stream().map(c -> rank(c, winner)).distinct().sorted(Comparator.reverseOrder()).toList();
		Set<Object> counted = new HashSet<>();
		for (Contestant c : contestants.values()) {
			for (Match.Stats stats : statsOf(c)) {
				if (!counted.add(stats)) continue;
				if (won(c, winner)) stats.wins++;
				stats.points += Math.max(0, 3 - places.indexOf(rank(c, winner)));
				stats.secondsAlive += contestants.values().stream().filter(o -> side(o).equals(side(c))).filter(o -> stats == match.stats(o.id, o.name) || stats != match.stats(c.id, c.name))
					.mapToInt(o -> (o.infectedAt >= 0 ? o.infectedAt : o.outAt < 0 ? clock : o.outAt) / 20).max().orElse(0);
			}
		}
	}

	/** The player's own numbers, and their team's when teams stay together. */
	private List<Match.Stats> statsOf(Contestant c) {
		Match.Stats own = match.stats(c.id, c.name);
		return match.byTeam() && c.team >= 0 ? List.of(own, match.stats(c.team, TEAM_NAMES.get(c.team) + " team")) : List.of(own);
	}

	private void finish(Optional<Object> winner) {
		if (contested) {
			countRound(winner);
			sendResults(winner);
			contestants.values().forEach(c -> records.add(c.id.toString(), c.name, won(c, winner), c.kills, c.deaths, c.bestStreak));
			records.save();
			if (settings.fireworks) celebrate(winner);
		}
		List<String> champions = matchRunning && contested ? match.champions() : List.of();
		if (!champions.isEmpty()) {
			matchRunning = false;
			String names = String.join(" and ", champions);
			String won = (champions.size() == 1 ? "wins" : "win") + " the match!";
			broadcast(Component.literal("Final score").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
			match.standings().stream().limit(8).forEach(e -> broadcast(Component.literal(e.getValue().name).append(Component.literal("  " + match.scoreText(match.score(e.getKey()))).withStyle(ChatFormatting.GRAY))));
			match.awards().forEach(award -> broadcast(Component.literal(award).withStyle(ChatFormatting.LIGHT_PURPLE)));
			title(Component.literal(champions.size() > 2 ? "It's a tie!" : names).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Component.literal(champions.size() > 2 ? "Shared between " + champions.size() : won).withStyle(ChatFormatting.YELLOW), 100);
			broadcast(Component.literal(names + " " + won).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
		} else if (contested) {
			Component text = winner.isPresent() ? Component.literal(sideName(winner.get()) + (winner.get() instanceof Camp ? " win!" : " wins!")).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
				: Component.literal("It's a draw!").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD);
			title(text, matchRunning && match.tied() ? Component.literal("Tied on top. One more round!") : Component.empty(), 80);
			broadcast(text);
		} else {
			title(Component.literal("Round over").withStyle(ChatFormatting.GOLD), Component.empty(), 60);
		}
		sound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value(), 1);
		showBoard();
		if (!contested) matchRunning = false;
		if (matchRunning) nextRoundIn = settings.breakSeconds * 20;
		endRound();
	}

	/** Fireworks over whoever won. They can't hurt anyone. */
	private void celebrate(Optional<Object> winner) {
		FireworkExplosion star = new FireworkExplosion(FireworkExplosion.Shape.LARGE_BALL, IntList.of(0xFFAA00, 0x55FFFF), IntList.of(0xFFFFFF), true, true);
		ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
		rocket.set(DataComponents.FIREWORKS, new Fireworks(1, List.of(star)));
		eachContestant((c, p) -> {
			if (!won(c, winner)) return;
			for (int i = -1; i <= 1; i++) p.level().addFreshEntity(new FireworkRocketEntity(p.level(), p.getX() + i * 2, p.getY() + 2, p.getZ(), rocket.copy()));
		});
	}

	public void tellRecords(ServerPlayer player) {
		List<String> lines = records.lines();
		player.sendSystemMessage(Component.literal(lines.isEmpty() ? "No rounds have been finished in this world yet." : "Records in this world").withStyle(ChatFormatting.AQUA));
		lines.forEach(line -> player.sendSystemMessage(Component.literal(line)));
	}

	private void cancelMatch() {
		matchRunning = false;
		if (nextRoundIn > 0) bar.setVisible(false);
		nextRoundIn = 0;
	}

	private void tickBetweenRounds() {
		if (nextRoundIn % 20 == 0) {
			bar.setName(Component.literal("Next round in " + clockText(nextRoundIn)));
			bar.setProgress(Math.clamp((float) nextRoundIn / (settings.breakSeconds * 20), 0f, 1f));
		}
		if (--nextRoundIn > 0) return;
		UUID id = host;
		List<ItemStack> items = kit;
		reset(() -> begin(id, Settings.fromJson(chosenJson), items));
	}

	/** Ends the round early, without a winner. */
	private void stop() {
		if (!phase.running()) return;
		title(Component.literal("Round stopped").withStyle(ChatFormatting.YELLOW), Component.empty(), 40);
		endRound();
	}

	/** Everything holds still: players, mobs, arrows and clocks. */
	private void setPaused(boolean pause) {
		if (pause == paused || pause && phase != Phase.FIGHT) return;
		paused = pause;
		server.tickRateManager().setFrozen(pause);
		pausedAt.clear();
		eachContestant((c, p) -> {
			freeze(p, pause);
			if (pause) pausedAt.put(c.id, p.position());
		});
		title(Component.literal(pause ? "Paused" : "Go!").withStyle(pause ? ChatFormatting.YELLOW : ChatFormatting.GOLD, ChatFormatting.BOLD), Component.empty(), pause ? 40 : 20);
		if (pause) bar.setName(Component.literal("Paused"));
		server.getPlayerList().getPlayers().forEach(this::sendState);
	}

	private void endRound() {
		setPaused(false);
		builder = null;
		bar.setVisible(nextRoundIn > 0);
		bar.setColor(BossEvent.BossBarColor.BLUE);
		restoreBorder();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			clearModifiers(player);
			player.removeEffect(MobEffects.GLOWING);
			player.removeEffect(MobEffects.DARKNESS);
			if (mayControl(player) && nextRoundIn == 0) {
				player.sendSystemMessage(Component.literal("Press Esc and click the Matchpoint button to reset the world or play again.").withStyle(ChatFormatting.GRAY));
			}
		}
		setPhase(Phase.ENDED);
	}

	// Things that happen to players

	public boolean allowDamage(ServerPlayer victim, DamageSource source) {
		if (phase == Phase.COUNTDOWN || phase == Phase.BUILDING || phase == Phase.RESTORING || paused) return !contestants.containsKey(victim.getUUID());
		boolean byPlayer = source.getEntity() instanceof ServerPlayer attacker && attacker != victim;
		if (phase == Phase.ENDED) return !byPlayer && !source.is(DamageTypes.FIREWORKS);
		if (phase != Phase.FIGHT || !byPlayer) return true;
		Contestant c = contestants.get(victim.getUUID());
		Contestant by = contestants.get(source.getEntity().getUUID());
		if (c != null && by != null && c.camp != null && c.camp == by.camp) return false;
		// Attacking gives up your own protection.
		if (by != null) by.safeUntil = 0;
		return clock >= settings.graceSeconds * 20 && (c == null || clock >= c.safeUntil);
	}

	/** During the countdown nobody may use items or touch blocks. */
	public boolean handsTied(net.minecraft.world.entity.player.Player player) {
		return (phase == Phase.COUNTDOWN || phase == Phase.BUILDING || phase == Phase.RESTORING || paused) && contestants.containsKey(player.getUUID());
	}

	/** Decides what happens to the items of a player who is about to die. On the last life they always drop. */
	public void beforeDeath(ServerPlayer player) {
		if (phase != Phase.FIGHT) return;
		Contestant c = contestants.get(player.getUUID());
		boolean back = c != null && (settings.endless() || c.lives > 1);
		boolean keep = back && (settings.goal.ownGear() || settings.afterDying != Settings.AfterDying.DROP);
		if (server.getGameRules().get(GameRules.KEEP_INVENTORY) != keep) rule(GameRules.KEEP_INVENTORY, keep);
	}

	public void onHurt(ServerPlayer victim, ServerPlayer attacker, float amount) {
		Contestant c = contestants.get(victim.getUUID());
		Contestant by = contestants.get(attacker.getUUID());
		if (phase != Phase.FIGHT || c == null || by == null || side(c).equals(side(by))) return;
		countDamage(by, attacker, Math.min(amount, c.health));
		c.health = victim.getHealth() + victim.getAbsorptionAmount();
	}

	private void countDamage(Contestant by, ServerPlayer attacker, float amount) {
		statsOf(by).forEach(s -> s.damage += amount);
		if (twist == Twist.VAMPIRE && attacker.isAlive()) attacker.heal(amount / 2);
	}

	public void onDeath(ServerPlayer player) {
		Contestant c = contestants.get(player.getUUID());
		if (phase != Phase.FIGHT || c == null || c.lives <= 0) return;
		if (!settings.endless()) c.lives--;
		c.diedAt = player.position();
		c.deaths++;
		c.backAt = 0;
		boolean wasJuggernaut = c.id.equals(juggernaut);
		if (wasJuggernaut) juggernaut = null;
		if (player.getKillCredit() instanceof ServerPlayer killer) {
			creditKill(killer, c);
			Contestant by = contestants.get(killer.getUUID());
			if (by != null && !side(by).equals(side(c))) {
				if (wasJuggernaut && fighting(by, killer)) crown(by);
				if (settings.trophies) {
					ItemStack head = new ItemStack(Items.PLAYER_HEAD);
					head.set(DataComponents.PROFILE, ResolvableProfile.createResolved(player.getGameProfile()));
					player.spawnAtLocation(player.level(), head);
				}
			}
		}
		c.streak = 0;
		if (c.camp == Camp.SURVIVORS) infect(c, clock);
		if (settings.lightning) {
			LightningBolt bolt = EntityTypes.LIGHTNING_BOLT.create(player.level(), EntitySpawnReason.TRIGGERED);
			if (bolt != null) {
				bolt.setVisualOnly(true);
				bolt.snapTo(player.position());
				player.level().addFreshEntity(bolt);
			}
		}
		if (c.lives == 0) {
			c.outAt = clock;
			broadcast(Component.literal(c.name + " is out!").withStyle(ChatFormatting.RED));
		} else if (!settings.endless()) {
			player.sendSystemMessage(Component.literal(c.lives + (c.lives == 1 ? " life left" : " lives left")).withStyle(ChatFormatting.YELLOW));
		}
		showBoard();
	}

	private void creditKill(ServerPlayer killer, Contestant victim) {
		Contestant c = contestants.get(killer.getUUID());
		if (c == null || side(c).equals(side(victim))) return;
		c.kills++;
		c.streak++;
		c.bestStreak = Math.max(c.bestStreak, c.streak);
		statsOf(c).forEach(s -> {
			s.kills++;
			s.points++;
		});
		countDamage(c, killer, victim.health);
		if (c.streak >= 3) broadcast(Component.literal(c.name + " is on a streak of " + c.streak + "!").withStyle(ChatFormatting.GOLD));
		if (settings.goal == Settings.Goal.ARMS_RACE) {
			c.level++;
			if (c.level >= ladder.size()) {
				armsWinner = Optional.of(side(c));
			} else if (fighting(c, killer)) {
				giveWeapon(c, killer);
				killer.sendOverlayMessage(Component.literal("Weapon " + (c.level + 1) + " of " + ladder.size() + ": ").append(new ItemStack(ladder.get(c.level)).getHoverName()).withStyle(ChatFormatting.GREEN));
			}
		}
		if (!fighting(c, killer)) return;
		if (settings.bounty && victim.streak >= 3) {
			broadcast(Component.literal(c.name + " claims the bounty on " + victim.name + ": 2 golden apples").withStyle(ChatFormatting.GOLD));
			hand(killer, new ItemStack(Items.GOLDEN_APPLE, 2));
		}
		if (settings.healOnKill > 0) killer.heal(settings.healOnKill * 2);
		ItemStack reward = switch (settings.killItem) {
			case NONE -> ItemStack.EMPTY;
			case GOLDEN_APPLE -> new ItemStack(Items.GOLDEN_APPLE);
			case ARROWS -> new ItemStack(Items.ARROW, 16);
			case RANDOM -> itemRules.randomItem(killer.getRandom(), server.registryAccess());
		};
		if (!reward.isEmpty()) hand(killer, reward);
	}

	public void onRespawn(ServerPlayer player) {
		respawned.add(player.getUUID());
	}

	/** The start that is furthest from anyone who could attack. */
	private Contestant safestSpot(Contestant c) {
		List<Vec3> enemies = new ArrayList<>();
		eachContestant((o, p) -> {
			if (fighting(o, p) && !side(o).equals(side(c))) enemies.add(p.position());
		});
		return contestants.values().stream().max(Comparator.comparingDouble(o -> enemies.stream().mapToDouble(e -> e.distanceToSqr(o.spot)).min().orElse(0))).orElse(c);
	}

	private void placeRespawned(ServerPlayer player) {
		Contestant c = contestants.get(player.getUUID());
		if (c == null || phase != Phase.FIGHT && phase != Phase.ENDED) return;
		if (c.lives > 0 && phase == Phase.FIGHT) {
			if (settings.respawnSeconds > 0) {
				c.backAt = clock + settings.respawnSeconds * 20;
				watch(c, player);
			} else {
				comeBack(c, player);
			}
		} else {
			watch(c, player);
		}
	}

	private void watch(Contestant c, ServerPlayer player) {
		player.setGameMode(GameType.SPECTATOR);
		Vec3 where = c.diedAt != null && c.diedAt.y > arenaLevel().getMinY() ? c.diedAt : Vec3.atBottomCenterOf(center);
		moveTo(player, where.add(0, 2, 0), c.yaw);
	}

	/** Lets players back in once they've waited long enough. */
	private void bringBack() {
		if (settings.respawnSeconds == 0) return;
		eachContestant((c, p) -> {
			if (c.backAt == 0 || c.lives <= 0 || !p.isAlive()) return;
			if (clock >= c.backAt) comeBack(c, p);
			else if (clock % 10 == 0) p.sendOverlayMessage(Component.literal("Back in " + Mth.ceil((c.backAt - clock) / 20f)));
		});
	}

	private void comeBack(Contestant c, ServerPlayer player) {
		c.backAt = 0;
		Contestant at = safestSpot(c);
		moveTo(player, at.spot, at.yaw);
		player.setGameMode(fightMode());
		prepareFighter(c, player);
		if (settings.goal == Settings.Goal.ARMS_RACE) giveWeapon(c, player);
		else if (c.camp == Camp.INFECTED) giveInfectedGear(player);
		else if (settings.afterDying == Settings.AfterDying.REFILL) setItems(player, c.gear);
		else if (settings.afterDying == Settings.AfterDying.DROP) itemRules.giveStarterGear(player);
		giveTracker(player);
		c.safeUntil = clock + SAFE_TICKS;
		if (paused) pausedAt.put(c.id, at.spot);
		if (suddenDeath) reveal(player);
	}

	public void onJoin(ServerPlayer player) {
		if (!journal.isActive()) {
			CompoundTag backup = backups.remove(player.getUUID());
			if (backup != null) {
				resetPlayer(player);
				PlayerBackup.restore(player, backup, returnItems);
			}
		} else if (phase.running() || phase == Phase.RESTORING) {
			boolean returning = backups.containsKey(player.getUUID());
			backUp(player);
			bar.addPlayer(player);
			Contestant c = contestants.get(player.getUUID());
			if (phase == Phase.GATHER && c != null) {
				player.setGameMode(settings.gathering() && !voteOnly ? GameType.CREATIVE : GameType.ADVENTURE);
			} else {
				if (!returning) resetPlayer(player);
				player.setGameMode(GameType.SPECTATOR);
				player.sendSystemMessage(Component.literal("A round is being played. You're watching this one.").withStyle(ChatFormatting.GRAY));
			}
		} else if (mayControl(player)) {
			player.sendSystemMessage(Component.literal("Your last Matchpoint round can still be reset: press Esc and click the Matchpoint button.").withStyle(ChatFormatting.GRAY));
		}
		sendState(player);
	}

	public void onLeave(ServerPlayer player) {
		bar.removePlayer(player);
		clearModifiers(player);
		Contestant c = contestants.get(player.getUUID());
		if (c != null && c.lives > 0 && (phase == Phase.FIGHT || phase == Phase.COUNTDOWN)) {
			c.lives = 0;
			c.outAt = phase == Phase.FIGHT ? clock : 0;
			broadcast(Component.literal(c.name + " left and is out!").withStyle(ChatFormatting.RED));
		}
	}

	// Mobs

	private boolean mobRulesApply() {
		return phase.running();
	}

	/** Whether the mob settings leave room for this mob. */
	public boolean mayMobJoin(Entity entity) {
		if (!mobRulesApply() || !(entity instanceof Mob mob)) return true;
		if (!isMobTypeAllowed(mob)) return false;
		if (settings.maxMobs < Settings.NO_MOB_LIMIT) {
			if (mobs >= settings.maxMobs) return false;
			mobs++;
		}
		return true;
	}

	private boolean isMobTypeAllowed(Mob mob) {
		return mob.getType().getCategory() == MobCategory.MONSTER ? settings.hostileMobs : settings.passiveMobs;
	}

	/** Removes mobs the settings don't allow. Pets and named mobs are left alone. Reset brings the others back. */
	private void trimMobs() {
		int count = 0;
		List<Mob> extra = new ArrayList<>();
		for (ServerLevel level : server.getAllLevels()) {
			for (Entity entity : level.getAllEntities()) {
				if (!(entity instanceof Mob mob)) continue;
				boolean special = mob.hasCustomName() || mob instanceof OwnableEntity pet && pet.getOwnerReference() != null;
				if (!special && (!isMobTypeAllowed(mob) || settings.maxMobs < Settings.NO_MOB_LIMIT && count >= settings.maxMobs)) extra.add(mob);
				else count++;
			}
		}
		extra.forEach(Entity::discard);
		mobs = count;
	}

	// Tick

	public void tick() {
		for (UUID id : List.copyOf(respawned)) {
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			if (player != null) placeRespawned(player);
		}
		respawned.clear();
		if (!tidied) {
			tidied = true;
			// Left over when the game was closed in the middle of a round.
			board.hide();
			removeTeams();
		}
		if (phase == Phase.ENDED && nextRoundIn > 0) {
			tickBetweenRounds();
			return;
		}
		if (phase == Phase.RESTORING) {
			journal.tickRestore(server);
			return;
		}
		if (!phase.running()) return;
		if (paused) {
			// Nobody drifts off or falls while the game is paused.
			eachContestant((c, p) -> {
				Vec3 at = pausedAt.get(c.id);
				if (at != null && p.isAlive() && p.position().distanceToSqr(at) > 0.05) moveTo(p, at, p.getYRot());
			});
			return;
		}
		clock++;
		if (clock % 20 == 0) trimMobs();
		if (!settings.hunger) eachContestant((c, p) -> p.getFoodData().setFoodLevel(20));
		switch (phase) {
			case GATHER -> tickGathering();
			case BUILDING -> tickBuilding();
			case COUNTDOWN -> tickCountdown();
			case FIGHT -> tickFight();
			default -> {
			}
		}
	}

	// Resetting

	private void reset(Runnable then) {
		if (!journal.isActive() || phase == Phase.RESTORING) return;
		if (phase.running()) endRound();
		broadcast(Component.literal("Putting the world back...").withStyle(ChatFormatting.GRAY));
		setPhase(Phase.RESTORING);
		journal.startRestore(server, false, () -> {
			putPlayersAndRulesBack();
			broadcast(Component.literal("The world is back to how it was.").withStyle(ChatFormatting.GREEN));
			if (then != null) then.run();
		});
	}

	/** Keeps the world as it is now, but still gives players their things back. */
	private void keepChanges() {
		if (!journal.isActive() || phase == Phase.RESTORING) return;
		if (phase.running()) endRound();
		journal.forget();
		putPlayersAndRulesBack();
	}

	private void putPlayersAndRulesBack() {
		contestants.clear();
		removeTeams();
		board.hide();
		bar.setVisible(false);
		if (worldBackup != null) loadWorldState(worldBackup);
		worldBackup = null;
		for (ServerPlayer player : List.copyOf(server.getPlayerList().getPlayers())) {
			clearModifiers(player);
			CompoundTag backup = backups.remove(player.getUUID());
			if (backup != null) PlayerBackup.restore(revive(player), backup, returnItems);
		}
		setPhase(Phase.IDLE);
		save();
	}

	// Rules

	private <T> void rule(GameRule<T> rule, T value) {
		server.getGameRules().set(rule, value, server);
	}

	private void applyRules() {
		rule(GameRules.KEEP_INVENTORY, false);
		rule(GameRules.PVP, settings.pvp);
		rule(GameRules.NATURAL_HEALTH_REGENERATION, settings.naturalRegen);
		rule(GameRules.FALL_DAMAGE, settings.fallDamage);
		rule(GameRules.FIRE_DAMAGE, settings.fireDamage);
		if (!settings.fireSpread) rule(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0);
		rule(GameRules.TNT_EXPLODES, settings.tntExplodes);
		rule(GameRules.LOCATOR_BAR, settings.locatorBar);
		rule(GameRules.MOB_GRIEFING, settings.mobGriefing);
		rule(GameRules.IMMEDIATE_RESPAWN, true);
		rule(GameRules.SHOW_ADVANCEMENT_MESSAGES, false);
		server.setDifficulty(Difficulty.byName(settings.difficulty.name().toLowerCase(java.util.Locale.ROOT)), true);
		if (settings.time != Settings.Time.KEEP) {
			rule(GameRules.ADVANCE_TIME, settings.time == Settings.Time.CYCLE);
			setTime(settings.time == Settings.Time.NIGHT ? 18000 : 6000);
		}
		if (settings.weather != Settings.Weather.KEEP) {
			rule(GameRules.ADVANCE_WEATHER, false);
			boolean rain = settings.weather != Settings.Weather.CLEAR;
			server.setWeatherParameters(rain ? 0 : 1_000_000, rain ? 1_000_000 : 0, rain, settings.weather == Settings.Weather.THUNDER);
		}
	}

	private void setTime(long ticks) {
		server.registryAccess().get(net.minecraft.world.clock.WorldClocks.OVERWORLD).ifPresent(clock -> server.clockManager().setTotalTicks(clock, ticks));
	}

	private CompoundTag saveWorldState() {
		CompoundTag tag = new CompoundTag();
		CompoundTag rules = new CompoundTag();
		GameRules current = server.getGameRules();
		current.availableRules().forEach(rule -> rules.putString(rule.id(), current.getAsString(rule)));
		tag.put("rules", rules);
		tag.putString("difficulty", server.getWorldData().getDifficulty().getSerializedName());
		tag.putLong("time", server.overworld().getOverworldClockTime());
		WeatherData weather = server.getWeatherData();
		tag.store("weather", WeatherData.CODEC, new WeatherData(weather.getClearWeatherTime(), weather.getRainTime(), weather.getThunderTime(), weather.isRaining(), weather.isThundering()));
		CompoundTag borders = new CompoundTag();
		for (ServerLevel level : server.getAllLevels()) {
			borders.store(level.dimension().identifier().toString(), WorldBorder.Settings.CODEC, new WorldBorder.Settings(level.getWorldBorder()));
		}
		tag.put("borders", borders);
		return tag;
	}

	private void loadWorldState(CompoundTag tag) {
		CompoundTag rules = tag.getCompoundOrEmpty("rules");
		server.getGameRules().availableRules().forEach(rule -> rules.getString(rule.id()).ifPresent(value -> loadRule(rule, value)));
		server.setDifficulty(Difficulty.byName(tag.getStringOr("difficulty", "normal")), true);
		setTime(tag.getLongOr("time", 0));
		tag.read("weather", WeatherData.CODEC).ifPresent(saved -> {
			WeatherData weather = server.getWeatherData();
			weather.setClearWeatherTime(saved.getClearWeatherTime());
			weather.setRainTime(saved.getRainTime());
			weather.setThunderTime(saved.getThunderTime());
			weather.setRaining(saved.isRaining());
			weather.setThundering(saved.isThundering());
		});
		restoreBorder(tag);
	}

	private <T> void loadRule(GameRule<T> rule, String value) {
		rule.deserialize(value).ifSuccess(v -> {
			if (!v.equals(server.getGameRules().get(rule))) rule(rule, v);
		});
	}

	private void restoreBorder() {
		if (worldBackup != null) restoreBorder(worldBackup);
	}

	private void restoreBorder(CompoundTag tag) {
		CompoundTag borders = tag.getCompoundOrEmpty("borders");
		for (ServerLevel level : server.getAllLevels()) {
			borders.read(level.dimension().identifier().toString(), WorldBorder.Settings.CODEC).ifPresent(saved -> {
				WorldBorder border = level.getWorldBorder();
				border.setCenter(saved.centerX(), saved.centerZ());
				border.setSize(saved.size());
				if (saved.lerpTime() > 0) border.lerpSizeBetween(saved.size(), saved.lerpTarget(), saved.lerpTime(), level.getGameTime());
			});
		}
	}

	// Teams

	private void assignTeams() {
		removeTeams();
		if (settings.teams == 0) return;
		Scoreboard scoreboard = server.getScoreboard();
		List<PlayerTeam> teams = new ArrayList<>();
		for (int i = 0; i < settings.teams; i++) {
			PlayerTeam team = scoreboard.addPlayerTeam(TEAM_PREFIX + TEAM_NAMES.get(i).toLowerCase(java.util.Locale.ROOT));
			team.setDisplayName(Component.literal(TEAM_NAMES.get(i)));
			team.setColor(Optional.of(TEAM_COLORS.get(i)));
			team.setAllowFriendlyFire(settings.friendlyFire);
			teams.add(team);
		}
		List<Contestant> shuffled = new ArrayList<>(contestants.values());
		Collections.shuffle(shuffled);
		int[] sizes = new int[settings.teams];
		for (int i = 0; i < shuffled.size(); i++) {
			Contestant c = shuffled.get(i);
			Integer pick = settings.teamPicks.get(c.id.toString());
			if (pick == null && match.byTeam()) pick = match.teams.get(c.id);
			c.team = pick != null && pick >= 0 && pick < settings.teams ? pick : -1;
			if (c.team >= 0) sizes[c.team]++;
		}
		for (Contestant c : shuffled) {
			if (c.team < 0) {
				for (int t = 0; t < sizes.length; t++) if (c.team < 0 || sizes[t] < sizes[c.team]) c.team = t;
				sizes[c.team]++;
			}
			match.teams.put(c.id, c.team);
			scoreboard.addPlayerToTeam(c.name, teams.get(c.team));
			player(c).sendSystemMessage(Component.literal("You're on the " + TEAM_NAMES.get(c.team) + " team"));
		}
	}

	private void removeTeams() {
		Scoreboard scoreboard = server.getScoreboard();
		for (PlayerTeam team : List.copyOf(scoreboard.getPlayerTeams())) {
			if (team.getName().startsWith(TEAM_PREFIX) || team.getName().startsWith("scramble_")) scoreboard.removePlayerTeam(team);
		}
	}

	// Helpers

	private interface ForContestant {
		void run(Contestant c, ServerPlayer player);
	}

	private void eachContestant(ForContestant action) {
		for (Contestant c : List.copyOf(contestants.values())) {
			ServerPlayer player = player(c);
			if (player != null) action.run(c, player);
		}
	}

	private ServerPlayer player(Contestant c) {
		return server.getPlayerList().getPlayer(c.id);
	}

	/** Takes a player off the death screen, the same way as if they had clicked Respawn. */
	private ServerPlayer revive(ServerPlayer player) {
		if (!player.isDeadOrDying()) return player;
		player.connection.handleClientCommand(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
		respawned.remove(player.getUUID());
		return player.connection.player;
	}

	private void moveTo(ServerPlayer player, Vec3 pos, float yaw) {
		player.teleportTo(arenaLevel(), pos.x, pos.y, pos.z, Set.of(), yaw, 0, true);
	}

	private static float yawTowards(Vec3 from, Vec3 to) {
		return (float) Math.toDegrees(Math.atan2(to.z - from.z, to.x - from.x)) - 90;
	}

	private static void freeze(ServerPlayer player, boolean on) {
		setModifier(player, Attributes.MOVEMENT_SPEED, FREEZE, on ? -1 : 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		setModifier(player, Attributes.JUMP_STRENGTH, FREEZE, on ? -1 : 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
	}

	private static void clearModifiers(ServerPlayer player) {
		freeze(player, false);
		setModifier(player, Attributes.MAX_HEALTH, HEARTS, 0, AttributeModifier.Operation.ADD_VALUE);
		setModifier(player, Attributes.ATTACK_SPEED, COOLDOWN, 0, AttributeModifier.Operation.ADD_VALUE);
		for (Holder<Attribute> a : List.of(Attributes.MAX_HEALTH, Attributes.ATTACK_DAMAGE, Attributes.SCALE, Attributes.MOVEMENT_SPEED)) setModifier(player, a, ROLE, 0, AttributeModifier.Operation.ADD_VALUE);
		setModifier(player, Attributes.ATTACK_KNOCKBACK, TWIST, 0, AttributeModifier.Operation.ADD_VALUE);
		for (Twist t : Twist.REAL) t.changes.keySet().forEach(a -> setModifier(player, a, TWIST, 0, AttributeModifier.Operation.ADD_VALUE));
		if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
	}

	private static void setModifier(ServerPlayer player, Holder<Attribute> attribute, Identifier id, double amount, AttributeModifier.Operation operation) {
		AttributeInstance instance = player.getAttribute(attribute);
		if (instance == null) return;
		if (amount == 0) instance.removeModifier(id);
		else instance.addOrUpdateTransientModifier(new AttributeModifier(id, amount, operation));
	}

	private static String clockText(int ticks) {
		int seconds = Math.max(0, Mth.ceil(ticks / 20f));
		return String.format("%d:%02d", seconds / 60, seconds % 60);
	}

	private void broadcast(Component text) {
		server.getPlayerList().broadcastSystemMessage(text, false);
	}

	private void title(Component title, Component subtitle, int stay) {
		server.getPlayerList().broadcastAll(new ClientboundSetTitlesAnimationPacket(0, stay, 10));
		server.getPlayerList().broadcastAll(new ClientboundSetSubtitleTextPacket(subtitle));
		server.getPlayerList().broadcastAll(new ClientboundSetTitleTextPacket(title));
	}

	private void sound(SoundEvent sound, float pitch) {
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			p.connection.send(new ClientboundSoundPacket(Holder.direct(sound), SoundSource.MASTER, p.getX(), p.getY(), p.getZ(), 1, pitch, p.getRandom().nextLong()));
		}
	}

	// Saving

	private Path file() {
		return server.getWorldPath(LevelResource.ROOT).resolve("matchpoint.dat");
	}

	public void save() {
		Path file = file();
		try {
			if (!journal.needsSaving() && backups.isEmpty()) {
				Files.deleteIfExists(file);
				return;
			}
			CompoundTag tag = new CompoundTag();
			tag.put("journal", journal.save());
			tag.put("presence", journal.savePresence(server));
			CompoundTag players = new CompoundTag();
			backups.forEach((id, backup) -> players.put(id.toString(), backup));
			tag.put("players", players);
			tag.putBoolean("return_items", returnItems);
			if (worldBackup != null) tag.put("world", worldBackup);
			// Write beside the real file first, so a crash can't leave half a backup.
			Path temp = file.resolveSibling("matchpoint.dat.tmp");
			NbtIo.writeCompressed(tag, temp);
			Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			Matchpoint.LOGGER.error("Could not save the Matchpoint undo data", e);
		}
	}

	/** The mod used to be called Scramble. A round played with it can still be reset. */
	private void moveOldFile() {
		Path old = file().resolveSibling("scramble.dat");
		try {
			if (Files.exists(old) && !Files.exists(file())) Files.move(old, file());
		} catch (IOException e) {
			Matchpoint.LOGGER.error("Could not take over the old undo data", e);
		}
	}

	private void load() {
		journal.close();
		moveOldFile();
		if (!Files.exists(file())) return;
		try {
			CompoundTag tag = NbtIo.readCompressed(file(), NbtAccounter.unlimitedHeap());
			journal.load(tag.getCompoundOrEmpty("journal"), tag.getCompoundOrEmpty("presence"));
			CompoundTag players = tag.getCompoundOrEmpty("players");
			for (String id : players.keySet()) backups.put(UUID.fromString(id), players.getCompoundOrEmpty(id));
			returnItems = tag.getBooleanOr("return_items", true);
			worldBackup = tag.getCompound("world").orElse(null);
			// A round that was cut off by quitting can't continue, but it can be reset.
			if (journal.isActive()) phase = Phase.ENDED;
		} catch (IOException e) {
			Matchpoint.LOGGER.error("Could not read the Matchpoint undo data", e);
		}
	}
}
