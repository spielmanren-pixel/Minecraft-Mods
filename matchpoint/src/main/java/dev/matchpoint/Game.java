package dev.matchpoint;

import it.unimi.dsi.fastutil.ints.IntList;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import dev.matchpoint.Contestant.Camp;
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
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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
	/** The longest the countdown waits for everyone's game to have the map. */
	private static final int LONGEST_LOAD = 15 * 20;
	/** When everyone's game had the map, so the countdown can start. -1 while it's still coming. */
	private int loadedAt = -1;
	/** The first look at a map from above, while it's being built. Null when there's none. */
	Flyover flyover;
	private static final Identifier COOLDOWN = Matchpoint.id("cooldown");
	private static final Identifier FREEZE = Matchpoint.id("freeze");
	private static final Identifier HEARTS = Matchpoint.id("hearts");
	private static final Identifier ROLE = Matchpoint.id("role");
	private static final Identifier HANDICAP = Matchpoint.id("handicap");
	private static final Identifier UNDERDOG = Matchpoint.id("underdog");
	/** From best to worst. Fewer weapons are picked evenly from this. */
	private static final List<Item> LADDER = List.of(Items.NETHERITE_SWORD, Items.MACE, Items.DIAMOND_SWORD, Items.TRIDENT, Items.DIAMOND_AXE, Items.BOW, Items.IRON_SWORD, Items.CROSSBOW, Items.IRON_AXE,
		Items.IRON_SPEAR, Items.COPPER_SWORD, Items.STONE_SWORD, Items.STONE_AXE, Items.GOLDEN_SWORD, Items.WOODEN_AXE, Items.WOODEN_SWORD, Items.STONE_SHOVEL, Items.WOODEN_PICKAXE, Items.WOODEN_HOE, Items.STICK);
	private static final String TEAM_PREFIX = "matchpoint_";
	private static final List<TeamColor> TEAM_COLORS = List.of(TeamColor.RED, TeamColor.BLUE, TeamColor.GREEN, TeamColor.YELLOW, TeamColor.AQUA, TeamColor.LIGHT_PURPLE, TeamColor.GOLD, TeamColor.WHITE, TeamColor.GRAY, TeamColor.DARK_PURPLE);
	static final List<ChatFormatting> TEAM_CHAT = List.of(ChatFormatting.RED, ChatFormatting.BLUE, ChatFormatting.GREEN, ChatFormatting.YELLOW, ChatFormatting.AQUA, ChatFormatting.LIGHT_PURPLE, ChatFormatting.GOLD, ChatFormatting.WHITE, ChatFormatting.GRAY, ChatFormatting.DARK_PURPLE);
	public static final List<String> TEAM_NAMES = List.of("Red", "Blue", "Green", "Yellow", "Aqua", "Pink", "Orange", "White", "Gray", "Purple");

	final MinecraftServer server;
	/** The line above each player's hotbar. */
	final Hud hud;
	final Events events = new Events(this);
	final Perks perks = new Perks(this);
	final Heroes heroes = new Heroes(this);
	final Feel feel = new Feel(this);
	final Tunes tunes = new Tunes(this);
	final Lucky lucky = new Lucky(this);
	final Wardrobe wardrobe = new Wardrobe(this);
	/** The game night that's on, or null. */
	Night night;
	/** The summaries of the last rounds, and who's looking at one. */
	final Recaps recaps;
	final Pace pace = new Pace();
	/** The countdown is longer, so everyone can pick a hero. */
	private boolean choosingHeroes;
	private final WorldJournal journal = Matchpoint.JOURNAL;
	final ServerBossEvent bar = new ServerBossEvent(UUID.randomUUID(), Component.empty(), BossEvent.BossBarColor.GREEN, BossEvent.BossBarOverlay.PROGRESS);
	final Map<UUID, Contestant> contestants = new LinkedHashMap<>();
	/** What players had before the first round. Entries stay until that player is next online to get them back. */
	private final Map<UUID, CompoundTag> backups = new HashMap<>();
	private CompoundTag worldBackup;
	Settings settings = new Settings();
	ItemRules itemRules = new ItemRules(settings);
	private Phase phase = Phase.IDLE;
	/** Ticks since this phase started. */
	int clock;
	private ResourceKey<Level> arena = Level.OVERWORLD;
	BlockPos center = BlockPos.ZERO;
	MapBuilder builder;
	/** Starting spots on a built map, or null when playing in the world itself. */
	List<Vec3> starts;
	/** Where people can stand on a built map, or null in someone's own world. */
	private Ground ground;
	/** What the map looks like, so the camera doesn't fly into anything. */
	private Sketch scenery;
	/** Players who came back to life this tick. The game only finishes swapping them in afterwards. */
	private final Set<UUID> respawned = new HashSet<>();
	private final Board board;
	private boolean tidied;
	/** Kept so a match can start its next round by itself. */
	private UUID host;
	private String chosenJson;
	private List<ItemStack> kit = List.of();
	Match match = new Match(settings);
	private boolean matchRunning;
	/** Ticks until the match continues, or 0 when nothing is waiting. */
	private int nextRoundIn;
	/** How long the break is this time. */
	private int breakLength = 200;
	/** The maps that were played, latest first, so the next surprise is one that hasn't been seen for a while. */
	private final java.util.ArrayDeque<ArenaMap> played = new java.util.ArrayDeque<>();
	private BlockPos supplyChest;
	/** Chests with loot all over the map. */
	final Treasure treasure = new Treasure(this);
	final Twists twists = new Twists(this);
	final Goals goals = new Goals(this);
	final Combat combat = new Combat(this);
	private final Owner owner = new Owner(this);

	/** The settings each friend's panel was last sent, so they're only sent again when they change. */
	private final Map<UUID, String> sentSettings = new HashMap<>();

	/** The same powers in the game's own dialogs, for an owner without the mod. */
	final OwnerMenus ownerMenus = new OwnerMenus(this, owner);

	Owner owner() {
		return owner;
	}
	final Menus menus;
	private Settings.Goal lastGoal;
	/** The middle of the ring in king of the hill. */
	private BlockPos hill = BlockPos.ZERO;
	/** What each side has collected: seconds, flags, emeralds or targets. */
	final Map<Object, Integer> held = new HashMap<>();
	private boolean suddenDeath;
	private int extraTicks;
	boolean paused;
	private final Map<UUID, Vec3> pausedAt = new HashMap<>();
	private int mobs;
	boolean contested;
	private boolean returnItems = true;
	private List<ArenaMap> ballot = List.of();
	private final Map<UUID, ArenaMap> votes = new HashMap<>();
	/** Gathering is skipped, but there is still a map to vote on. */
	private boolean voteOnly;
	private UUID juggernaut;
	private List<Item> ladder = List.of();
	/** Won by something that happened halfway through a tick, such as a kill. */
	private Optional<Object> pendingWinner = Optional.empty();
	final Records records;
	/** Everyone's lifetime, over all worlds, and the board that adds up everyone else's games too. */
	final Stats stats;
	final Online online;
	/** The games people put together themselves. */
	final Presets presets;
	/** Showing someone around the first time. */
	final Tours tours;
	/** What everyone said they'd like to play. */
	final Map<UUID, Settings.Goal> wishes = new LinkedHashMap<>();
	final Poll poll = new Poll(this);
	final Wheel wheel = new Wheel(this);
	/** Players the computer plays. */
	final Bots bots = new Bots(this);
	final Snow snow = new Snow(this);
	/** Who bet on whom this round, by player id. */
	private final Map<UUID, UUID> bets = new LinkedHashMap<>();
	/** Who wants to play the same again, after the round. */
	private final Set<UUID> rematchVotes = new HashSet<>();
	final Graves graves = new Graves(this);
	final Numbers numbers = new Numbers();
	final Pings pings = new Pings(this);
	private final Refill refill = new Refill();
	/** Where whoever is out can win their way back. */
	final Pit pit = new Pit(this);
	final Heads heads = new Heads(this);
	/** Whoever is watching this game. The game's own see-through picture of them is hidden, so only their head is there. */
	private Set<UUID> unseen = Set.of();
	public final Replays replays = new Replays(this);
	public final Air air = new Air(this);
	private boolean recheckRematch;
	/** Only after a round that offered it. */
	private boolean rematchOpen;
	private boolean firstBlood;

	public Game(MinecraftServer server) {
		this.server = server;
		hud = new Hud(server);
		board = new Board(server);
		bar.setVisible(false);
		prefs = new Prefs(file().resolveSibling("matchpoint-prefs.json"));
		records = new Records(file().resolveSibling("matchpoint-records.json"));
		stats = Stats.load(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir());
		stats.bring(file().toAbsolutePath().normalize().toString(), records);
		presets = new Presets(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir());
		tours = new Tours(this, net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir());
		online = new Online(this, net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir());
		menus = new Menus(this, file().resolveSibling("matchpoint-menus.json"));
		recaps = new Recaps(this, file().resolveSibling("matchpoint-summaries.json"));
		owner.load(file().resolveSibling("matchpoint-owner.json"));
		load();
		loadQuiet();
	}

	/** What each player set just for themselves. */
	final Prefs prefs;

	/** Whoever turned the sounds off keeps them off. Before 4.0 that was a file of its own. */
	private void loadQuiet() {
		java.nio.file.Path old = file().resolveSibling("matchpoint-quiet.txt");
		try {
			if (java.nio.file.Files.exists(old)) {
				for (String line : java.nio.file.Files.readAllLines(old)) {
					try {
						if (!line.isBlank()) prefs.set(UUID.fromString(line.strip()), Prefs.Pref.SOUNDS, "Off");
					} catch (IllegalArgumentException ignored) {
						// A line someone edited by hand.
					}
				}
				java.nio.file.Files.delete(old);
			}
		} catch (java.io.IOException e) {
			Matchpoint.LOGGER.warn("Couldn't read who turned sounds off", e);
		}
		QUIET.clear();
		QUIET.addAll(prefs.silent());
	}

	RandomSource random() {
		return server.overworld().getRandom();
	}

	public Phase phase() {
		return phase;
	}

	// Who may do what

	/** Only the owner: whoever hosts the world, or on a dedicated server the one operator who owns it. */
	public boolean mayControl(ServerPlayer player) {
		return owner.isOwner(player);
	}

	/** Whether the owner stopped this player from doing it. */
	public boolean blocks(net.minecraft.world.entity.player.Player player, Limit limit) {
		return owner.blocks(player, limit);
	}

	/** The same, and tells them why nothing happens. */
	public boolean refuses(net.minecraft.world.entity.player.Player player, Limit limit) {
		if (!owner.blocks(player, limit)) return false;
		if (player instanceof ServerPlayer p) owner.warn(p, limit);
		return true;
	}

	/** Who owns a dedicated server, or empty. */
	String ownerName() {
		return owner.ownerName();
	}

	/** /matchpoint owner */
	public void tellOwner(CommandSourceStack source) {
		if (!server.isDedicatedServer()) {
			source.sendSystemMessage(Component.literal("The host of the world is always the owner.").withStyle(ChatFormatting.GRAY));
			return;
		}
		String name = owner.ownerName();
		source.sendSystemMessage(Component.literal(name.isEmpty() ? "Nobody owns Matchpoint here yet. The first operator who joins becomes the owner." : name + " owns Matchpoint on this server.").withStyle(ChatFormatting.GRAY));
	}

	/** /matchpoint owner name: only the owner, or the server's console, can hand it over. */
	public void handOver(CommandSourceStack source, String name) {
		if (!server.isDedicatedServer()) {
			source.sendFailure(Component.literal("You host this world, so you're always the owner."));
			return;
		}
		ServerPlayer by = source.getPlayer();
		if (by != null && !mayControl(by)) {
			source.sendFailure(Component.literal("Only the owner can do that."));
			return;
		}
		ServerPlayer to = server.getPlayerList().getPlayerByName(name);
		if (to == null) {
			source.sendFailure(Component.literal("Nobody called " + name + " is here."));
			return;
		}
		owner.handOver(to);
		source.sendSystemMessage(Component.literal(to.getPlainTextName() + " is the owner now.").withStyle(ChatFormatting.GREEN));
		to.sendSystemMessage(Component.literal("You're the owner now! Press K to open Matchpoint, or type /matchpoint if you don't have the mod.").withStyle(ChatFormatting.AQUA));
		for (ServerPlayer p : server.getPlayerList().getPlayers()) sendState(p);
	}

	public void onAction(ServerPlayer player, String action, String data) {
		owner.claim(player);
		// The panel asks how things are once a second while it's open.
		if (action.equals("state") && (mayControl(player) || menus.mayStart(player))) looked();
		// Everyone who watches a replay has their own camera.
		if (action.equals("look")) {
			String problem = replays.look(player, data);
			if (problem != null) Mark.tell(player, Component.literal(problem).withStyle(ChatFormatting.YELLOW));
			return;
		}
		if (action.equals("drawn")) {
			if (flyover != null) flyover.drawn(player);
			return;
		}
		if (action.equals("looknext")) {
			replays.lookNext(player);
			return;
		}
		if (action.equals("stats")) {
			onStats(player, data);
			return;
		}
		if (action.equals("recap")) {
			recaps.onAction(player, data);
			return;
		}
		if (action.equals("preset")) {
			menus.onPreset(player, data);
			return;
		}
		if (action.equals("poll")) {
			String problem = poll.start(player);
			if (problem != null) player.sendSystemMessage(Component.literal(problem).withStyle(ChatFormatting.YELLOW));
			return;
		}
		if (action.equals("spin")) {
			String problem = wheel.spin(player);
			if (problem != null) player.sendSystemMessage(Component.literal(problem).withStyle(ChatFormatting.YELLOW));
			return;
		}
		if (action.equals("toured")) {
			tours.done(player);
			return;
		}
		if (action.equals("vote")) {
			String problem = vote(player, Menus.number(data) + 1);
			if (problem != null) Mark.tell(player, Component.literal(problem).withStyle(ChatFormatting.YELLOW));
			return;
		}
		// Friends who have the mod get the same menu as friends who don't.
		// "panel" is the key or button: the owner gets their panel from the state below, everyone else the menu.
		if (!mayControl(player)) {
			switch (action) {
				// With the mod, K gives friends the same panel as the owner's, without the Owner tab. Their settings
				// come with the next state, and the panel opens then.
				case "panel" -> {
					if (ServerPlayNetworking.canSend(player, Net.StateMessage.TYPE) && menus.mayOpen(player)) {
						sentSettings.remove(player.getUUID());
						sendState(player);
					} else {
						menus.open(player);
					}
				}
				case "menu" -> menus.open(player);
				case "me" -> menus.me(player, new String[] {"me"});
				case "friendsync" -> menus.changeFromPanel(player, Settings.fromJson(data));
				case "friendstart" -> menus.startFromPanel(player);
				case "friendnight" -> menus.askForNight(player, data);
				case "friendcontrol" -> menus.controlFromPanel(player, data);
				default -> {
				}
			}
			// Nothing else is for anyone but the owner, also when they have the mod.
			sendState(player);
			return;
		}
		if (mayControl(player)) {
			switch (action) {
				case "start" -> start(player, Settings.fromJson(data));
				case "stop", "skip", "more", "pause", "reset" -> control(player, action);
				case "keep" -> {
					if (replays.playing()) {
						player.sendSystemMessage(Component.literal("A replay is on. Stop it first.").withStyle(ChatFormatting.GRAY));
					} else {
						cancelMatch();
						keepChanges();
					}
				}
				case "clearRecords" -> records.clear();
				case "night" -> {
					String problem = startNight(player, data);
					if (problem != null) player.sendSystemMessage(Component.literal("Matchpoint: " + problem).withStyle(ChatFormatting.RED));
				}
				case "sync" -> menus.sync(player, Settings.fromJson(data));
				case "menu" -> menus.open(player, data.equals("preview"));
				case "owner" -> owner.act(player, data);
				case "target" -> powersFor = data;
				case "me" -> menus.me(player, new String[] {"me"});
				case "replay" -> {
					if (data.isEmpty()) replays.open(player, null);
					else replays.click(player, ("replay:" + data).split(":"));
				}
				default -> {
				}
			}
		}
		sendState(player);
	}

	/** Whom the owner has their powers open for: a player's id, "all", "world", or nobody. */
	private String powersFor = "";

	public void sendState(ServerPlayer player) {
		if (!ServerPlayNetworking.canSend(player, Net.StateMessage.TYPE)) return;
		State state = new State();
		// Also for someone who may not open the menu: the key that marks something for a team needs it.
		state.phase = phase;
		state.toured = !tours.needs(player);
		state.allowed = mayControl(player);
		state.menu = !state.allowed && menus.mayOpen(player);
		state.owner = owner.ownerName();
		state.replaying = replays.playing();
		state.speed = owner.speed();
		state.leaderboard = online.address();
		state.vote = mapVote(player);
		if (state.allowed || state.menu) {
			menus.presetState(player, state);
			for (Map.Entry<UUID, Settings.Goal> e : wishes.entrySet()) {
				ServerPlayer who = server.getPlayerList().getPlayer(e.getKey());
				if (who != null) state.wishes.computeIfAbsent(e.getValue().name(), k -> new ArrayList<>()).add(who.getPlainTextName());
			}
			// What the panel's footer and status line need, the same for the owner and friends.
			state.phase = phase;
			state.canReset = canReset();
			state.nextRound = nextRoundIn > 0;
			state.canExtend = canExtend();
			state.paused = paused;
			state.match = matchRunning ? match.label() : "";
			state.map = phase.running() || nextRoundIn > 0 ? settings.map.name() : "";
			state.records = records.lines();
			state.changedBlocks = journal.changedBlocks();
			state.live = liveLine();
			if (state.allowed && phase == Phase.FIGHT) state.events = Events.ALL.stream().filter(events::can).map(Events.Event::key).toList();
		}
		if (state.menu) {
			state.mayChange = menus.friendMayChange(player);
			state.mayStart = menus.friendMayStart(player);
			state.mayStop = menus.friendMayStop(player);
			Settings view = menus.viewFor(player);
			String json = view == null ? null : view.toJson();
			if (json != null && !json.equals(sentSettings.get(player.getUUID()))) {
				state.settings = json;
				sentSettings.put(player.getUUID(), json);
			}
			// Who's here, for choosing who plays. Nothing about the owner's powers.
			for (ServerPlayer p : server.getPlayerList().getPlayers()) {
				Contestant c = contestants.get(p.getUUID());
				State.PlayerInfo info = new State.PlayerInfo(p.getStringUUID(), p.getPlainTextName());
				info.in = c != null && c.lives > 0;
				info.owner = mayControl(p);
				info.about = aboutFor(p, c);
				state.players.add(info);
			}
		} else {
			sentSettings.remove(player.getUUID());
		}
		if (state.allowed) {
			state.phase = phase;
			state.canReset = canReset();
			state.changes = menus.takeChanges(player);
			state.nextRound = nextRoundIn > 0;
			state.canExtend = canExtend();
			state.paused = paused;
			state.match = matchRunning ? match.label() : "";
			state.map = phase.running() || nextRoundIn > 0 ? settings.map.name() : "";
			state.records = records.lines();
			state.changedBlocks = journal.changedBlocks();
			state.again = owner.lastLabel();
			if (!powersFor.isEmpty()) {
				state.target = powersFor;
				state.powers = ownerMenus.forPanel(player, powersFor);
			}
			state.recent = owner.recentLabels();
			for (ServerPlayer p : server.getPlayerList().getPlayers()) {
				Contestant c = contestants.get(p.getUUID());
				State.PlayerInfo info = new State.PlayerInfo(p.getStringUUID(), p.getPlainTextName());
				info.in = c != null && c.lives > 0;
				info.frozen = owner.isFrozen(p);
				info.safe = owner.isSafe(p);
				info.flying = owner.isFlying(p);
				info.glowing = owner.isGlowing(p);
				info.size = owner.size(p);
				info.boosts = List.copyOf(owner.boosts(p));
				info.sneaky = List.copyOf(owner.sneaky.of(p.getUUID()));
				info.watched = p.getUUID().equals(owner.watched());
				info.limits = owner.limitsOf(p);
				info.owner = mayControl(p);
				info.canJoin = canPutIn(p);
				info.about = aboutFor(p, c);
				state.players.add(info);
			}
		}
		ServerPlayNetworking.send(player, new Net.StateMessage(Settings.GSON.toJson(state)));
	}

	/** A line on one player for the panel: health, how the round goes for them, and whether they sit out. */
	private String aboutFor(ServerPlayer p, Contestant c) {
		return halves(p.getHealth()) + " of " + halves(p.getMaxHealth()) + " hearts" + (c == null || !phase.running() ? "" : c.lives <= 0 ? ", out" : ", " + c.kills + (c.kills == 1 ? " kill" : " kills"))
			+ (sittingOut.contains(p.getUUID()) ? ", sitting out" : "");
	}

	// Starting

	/** One of the buttons, already allowed. */
	void control(ServerPlayer player, String action) {
		// A reset would change the blocks everyone sees in the replay.
		if (replays.playing()) {
			player.sendSystemMessage(Component.literal("A replay is on. Stop it first.").withStyle(ChatFormatting.GRAY));
			return;
		}
		// While the world is put back for the next round, both mean that there shouldn't be one.
		if (phase == Phase.RESTORING && afterReset != null && (action.equals("stop") || action.equals("reset"))) {
			cancelMatch();
			afterReset = null;
			return;
		}
		switch (action) {
			case "stop" -> {
				if (night != null && phase != Phase.FIGHT && phase != Phase.COUNTDOWN && phase != Phase.GATHER) stopNight();
				else if (nextRoundIn > 0) endMatchEarly(player);
				else {
					cancelMatch();
					stop();
				}
			}
			case "skip" -> skip();
			case "more" -> moreTime();
			case "pause" -> {
				// Resuming counts down 3, 2, 1, so nobody is caught with their hands off the keys.
				if (paused && resumeIn == 0) resumeIn = 60;
				else if (paused) resumeIn = 0;
				else setPaused(true);
			}
			case "reset" -> {
				cancelMatch();
				reset(null);
			}
			default -> {
			}
		}
	}

	public boolean replaying() {
		return replays.playing();
	}

	/** A round, the reset before one, or the break between two. A replay can't start then. */
	boolean matchHappening() {
		return phase.running() || phase == Phase.RESTORING || nextRoundIn > 0;
	}

	boolean isPaused() {
		return paused;
	}

	boolean canReset() {
		return journal.isActive() && phase != Phase.RESTORING;
	}

	boolean canExtend() {
		return phase == Phase.GATHER && gatherLimit() > 0 || phase == Phase.LOBBY && night.choosing();
	}

	boolean isBetweenRounds() {
		return nextRoundIn > 0;
	}

	private void start(ServerPlayer host, Settings chosen) {
		start(host, chosen, host);
	}

	/** Starts at the host. Whoever asked for it hears why it can't. */
	void start(ServerPlayer host, Settings chosen, ServerPlayer by) {
		forgetHighlight();
		if (phase == Phase.RESTORING || phase.running()) return;
		if (night != null) {
			by.sendSystemMessage(Component.literal("Matchpoint: Game Night is on. Type /mp stop to end it.").withStyle(ChatFormatting.RED));
			return;
		}
		if (replays.playing()) {
			by.sendSystemMessage(Component.literal("Matchpoint: a replay is on. Stop it first.").withStyle(ChatFormatting.RED));
			return;
		}
		long playing = bots.people().stream().filter(p -> !chosen.spectators.contains(p.getStringUUID()) && !sittingOut.contains(p.getUUID())).count() + bots.wanted(chosen);
		if (playing == 0) {
			boolean out = server.getPlayerList().getPlayers().stream().anyMatch(p -> sittingOut.contains(p.getUUID()));
			by.sendSystemMessage(Component.literal(out ? "Matchpoint: everyone is sitting out. " : "Matchpoint: nobody is playing. Check the Players page.").withStyle(ChatFormatting.RED)
				.append(!out || !sittingOut.contains(by.getUUID()) ? Component.empty() : Component.literal("[I'll play]").withStyle(st -> st.withColor(ChatFormatting.GREEN).withClickEvent(new ClickEvent.RunCommand("/mp sitout")))));
			return;
		}
		if (chosen.usesItems() && chosen.gatherMode == Settings.GatherMode.LOADOUT && chosen.loadouts.isEmpty()) {
			by.sendSystemMessage(Component.literal("Matchpoint: make a loadout on the Items page first.").withStyle(ChatFormatting.RED));
			return;
		}
		// The bots come before anyone is counted.
		bots.fill(chosen);
		if (playing == 1 && !toldAlone && Mode.of(chosen.goal).least() > 1) by.sendSystemMessage(Component.literal("You're the only one here. ").withStyle(ChatFormatting.GRAY).append(Component.literal("[Add 5 bots]").withStyle(st -> st.withColor(ChatFormatting.GREEN).withClickEvent(new ClickEvent.RunCommand("/mp bots 5")))).append(Component.literal(" to the next game?").withStyle(ChatFormatting.GRAY)));
		toldAlone |= playing == 1;
		chosen.teams = chosen.teamCount();
		if (chosen.goal.together()) chosen.matchMode = Settings.MatchMode.SINGLE;
		boolean knockout = chosen.matchMode == Settings.MatchMode.KNOCKOUT;
		if (knockout) {
			if (playing < 2 || !chosen.goal.duels()) {
				by.sendSystemMessage(Component.literal(playing < 2 ? "Matchpoint: a tournament needs at least 2 players." : "Matchpoint: " + chosen.goal.label + " doesn't work as a tournament. Pick another goal or play rounds.").withStyle(ChatFormatting.RED));
				return;
			}
			chosen.forTournament();
		}
		if (!matchRunning || !match.continuesWith(chosen)) {
			match = new Match(chosen.copy());
			perks.clear();
			matchRunning = !match.single();
			if (knockout) match.bracket = bracket(chosen);
		}
		nextRoundIn = 0;
		presets.played(chosen);
		wishes.values().removeIf(goal -> goal == chosen.goal);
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
		if (keeps(chosen)) {
			again(() -> begin(hostId, chosen, kit));
		} else if (journal.isActive() && chosen.autoReset) {
			reset(() -> begin(hostId, chosen, kit));
		} else {
			keeping = false;
			begin(hostId, chosen, kit);
		}
	}

	// Tournament

	/** Whether this player can fight when it's their turn. */
	private boolean mayFight(UUID id) {
		ServerPlayer p = server.getPlayerList().getPlayer(id);
		return p != null && !sittingOut.contains(id);
	}

	private String nameOf(UUID id) {
		ServerPlayer p = server.getPlayerList().getPlayer(id);
		return p != null ? p.getPlainTextName() : contestants.containsKey(id) ? contestants.get(id).name : "Someone";
	}

	/** Everyone who's here in a tree. The best ones only meet late, unless it's left to chance. */
	private Bracket bracket(Settings chosen) {
		List<UUID> players = new ArrayList<>(server.getPlayerList().getPlayers().stream().filter(p -> !chosen.spectators.contains(p.getStringUUID()) && !sittingOut.contains(p.getUUID())).map(ServerPlayer::getUUID).toList());
		Collections.shuffle(players);
		if (chosen.bracketSeeded) players.sort(Comparator.comparingDouble(id -> -skill(id)));
		return new Bracket(Bracket.pair(players, this::nameOf, chosen.duelSize), chosen.duelWins, chosen.bracketThird);
	}

	/** The tournament that's going on, or null. */
	Bracket bracket() {
		return matchRunning ? match.bracket : null;
	}

	/** The last tournament there was, for looking back at it. */
	Bracket lastBracket() {
		return match.bracket;
	}

	/** Everyone the next round waits for. */
	private List<UUID> waitsFor() {
		return bracket() != null ? bracket().upNext() : contestants.values().stream().map(c -> c.id).toList();
	}

	boolean waitsFor(UUID id) {
		return waitsFor().contains(id);
	}

	/** Whose turn it is. Gives back false when nobody has to fight any more, because the others left. */
	private boolean nextTie() {
		List<String> given = new ArrayList<>();
		Bracket.Tie tie = match.bracket.ready(this::mayFight, given);
		given.forEach(line -> broadcast(Component.literal(line).withStyle(ChatFormatting.YELLOW)));
		if (tie == null) {
			crown();
			return false;
		}
		if (settings.teams > 0) {
			tie.a.who.forEach(id -> settings.teamPicks.put(id.toString(), 0));
			tie.b.who.forEach(id -> settings.teamPicks.put(id.toString(), 1));
		}
		String score = tie.winsA + tie.winsB > 0 ? ", " + tie.winsA + " : " + tie.winsB : match.bracket.needed > 1 ? ", first to " + match.bracket.needed : "";
		broadcast(Component.empty());
		broadcast(Component.literal(match.bracket.label(tie) + "  ").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD).append(Component.literal(tie.a.name() + " against " + tie.b.name() + score).withStyle(st -> st.withColor(ChatFormatting.WHITE).withBold(false))));
		title(Component.literal(match.bracket.label(tie)).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Component.literal(tie.a.name() + " against " + tie.b.name()).withStyle(ChatFormatting.WHITE), 60);
		return true;
	}

	/** Someone won all of it without a last fight. */
	private void crown() {
		matchRunning = false;
		Bracket.Side best = match.bracket.champion();
		if (best == null) return;
		String won = (best.who.size() == 1 ? " wins" : " win") + " the tournament!";
		broadcast(Component.literal(best.name() + won).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
		title(Component.literal(best.name()).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Component.literal(won.strip()).withStyle(ChatFormatting.YELLOW), 100);
		sound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value(), 1);
		tunes.playAll(Tunes.Tune.CROWN);
	}

	/** One of the two sides left just before it began. The other one goes on. */
	private void giveAway() {
		List<String> given = new ArrayList<>();
		Bracket.Tie tie = match.bracket.ready(this::mayFight, given);
		given.forEach(line -> broadcast(Component.literal(line).withStyle(ChatFormatting.YELLOW)));
		if (tie == null) crown();
		else {
			nextRoundIn = breakLength = 100;
			breakReady.clear();
		}
		endRound();
	}

	/** Who fights whom, for /mp bracket. */
	String showBracket(ServerPlayer player) {
		if (match.bracket == null) return "There's no tournament right now.";
		Chest.open(player, "Tournament", page -> BracketPage.draw(this, player, page));
		return null;
	}

	private void begin(UUID hostId, Settings chosen, List<ItemStack> kit) {
		ServerPlayer host = server.getPlayerList().getPlayer(hostId);
		// Whoever started it left during the break: the owner carries on, if they're here.
		if (host == null) host = server.getPlayerList().getPlayers().stream().filter(this::mayControl).findFirst().orElse(null);
		// On a game night it doesn't matter who started it.
		if (host == null && night != null) host = bots.people().stream().findFirst().orElse(null);
		if (host == null) {
			cancelMatch();
			broadcast(Component.literal("The match ended because the player who started it left.").withStyle(ChatFormatting.GRAY));
			return;
		}
		// The round puts everyone where they belong, the owner too.
		if (owner.watched() != null) owner.stopWatching();
		// Someone may have come or gone since the last round. In a tournament everyone keeps their place.
		if (bracket() == null) bots.fill(chosen);
		settings = chosen;
		if (bracket() != null && !nextTie()) return;
		match.round++;
		supplyChest = null;
		treasure.clear();
		held.clear();
		suddenDeath = false;
		voteOnly = false;
		juggernaut = null;
		pendingWinner = Optional.empty();
		votes.clear();
		bets.clear();
		rematchVotes.clear();
		rematchOpen = false;
		firstBlood = false;
		goals.begin();
		perks.newRound();
		chooseGoal();
		twists.choose();
		itemRules = new ItemRules(settings);
		returnItems = settings.returnItems;
		// A pumpkin head or anything else that's only a joke isn't something to give back later.
		owner.trolls.undo(null);
		for (ServerPlayer player : List.copyOf(server.getPlayerList().getPlayers())) backUp(revive(player));
		// Only now, so whatever didn't fit in anyone's pockets is on the ground when everything comes back.
		if (!journal.isActive()) {
			journal.begin(server);
			worldBackup = saveWorldState();
		}
		save();
		if (night == null) {
			arena = keeping ? standing.where : host.level().dimension();
			center = keeping ? standing.center : host.blockPosition();
		} else center = night.anchor;
		replays.roundStarted(match.round == 1, arena, center, settings.goal.label, match.round);
		contestants.clear();
		applyRules();
		trimMobs();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			resetPlayer(player);
			if (settings.spectators.contains(player.getStringUUID()) || sittingOut.contains(player.getUUID()) || bracket() != null && bracket().sideOf(player.getUUID()) == null) {
				player.setGameMode(GameType.SPECTATOR);
			} else {
				contestants.put(player.getUUID(), new Contestant(player.getUUID(), player.getPlainTextName()));
			}
			bar.addPlayer(player);
		}
		if (settings.map == ArenaMap.RANDOM) {
			List<ArenaMap> choices = freshMaps(1);
			settings.map = ahead != null && choices.contains(ahead) ? ahead : choices.get(random().nextInt(choices.size()));
			ahead = null;
		}
		if (settings.map == ArenaMap.VOTE) {
			List<ArenaMap> choices = new ArrayList<>(freshMaps(settings.voteMaps));
			Collections.shuffle(choices);
			ballot = choices.subList(0, Math.min(settings.voteMaps, choices.size()));
		} else {
			played(settings.map);
		}
		if (settings.mapSize == Settings.MapSize.AUTO) settings.mapSize = Settings.MapSize.fitting(contestants.size());
		heroes.hand();
		choosingHeroes = heroes.undecided();
		if (choosingHeroes) settings.countdown = Math.max(settings.countdown, 15);
		if (matchRunning) showBoard();
		if (settings.usesItems() && settings.gathering()) {
			startGathering();
			return;
		}
		if (settings.usesItems() && settings.gatherMode == Settings.GatherMode.LOADOUT && settings.loadout.equals(Settings.PLAYERS_CHOOSE)) {
			startChoosing();
			return;
		}
		sharedLoot = settings.usesItems() && settings.gatherMode == Settings.GatherMode.RANDOM ? itemRules.randomLoot(random(), server.registryAccess()) : List.of();
		surpriseLoadout = settings.loadouts.isEmpty() ? null : settings.loadouts.get(random().nextInt(settings.loadouts.size())).id;
		eachContestant(this::outfit);
		voteOrBuild();
	}

	/** What everyone gets when the loot is random but the same for all. */
	private List<ItemStack> sharedLoot = List.of();
	/** The loadout everyone plays with when it's a surprise. */
	private String surpriseLoadout;

	/** Gives someone their items when there's nothing to pick: the kit, random loot or a set loadout. */
	private void outfit(Contestant c, ServerPlayer p) {
		if (!settings.usesItems()) return;
		switch (settings.gatherMode) {
			case LOADOUT -> {
				c.loadout = settings.loadoutPicks.getOrDefault(c.id.toString(), settings.loadout.equals(Settings.RANDOM_LOADOUT) ? surpriseLoadout : settings.loadout);
				giveLoadout(c, p);
			}
			case KIT -> {
				for (int i = 0; i < kit.size(); i++) p.getInventory().setItem(i, kit.get(i).copy());
				enforce(p, true);
			}
			case RANDOM -> {
				List<ItemStack> loot = settings.sameLoot ? sharedLoot : itemRules.randomLoot(p.getRandom(), server.registryAccess());
				loot.forEach(stack -> p.getInventory().add(stack.copy()));
			}
			default -> {
			}
		}
	}

	/** Settles a surprise, and makes sure the round has what its goal needs. */
	private void chooseGoal() {
		if (settings.goal == Settings.Goal.RANDOM) {
			List<Settings.Goal> choices = new ArrayList<>(List.of(Settings.Goal.values()));
			// A siege isn't a contest, and a match can't change who is on whose side halfway.
			choices.removeIf(g -> g == Settings.Goal.RANDOM || g == Settings.Goal.BEDWARS || g.together() || g == lastGoal || bracket() != null && !g.duels() || settings.teams > 0 && g.noTeams() || contestantsHere() < 3 && g.kind == Settings.Goal.Kind.SECRETS);
			settings.goal = choices.get(random().nextInt(choices.size()));
			broadcast(Component.literal("This round: " + settings.goal.label + ". ").withStyle(ChatFormatting.AQUA).append(Component.literal(settings.goal.help).withStyle(ChatFormatting.GRAY)));
			explained.add(settings.goal);
			settings.teams = settings.teamCount();
		}
		lastGoal = settings.goal;
		if (settings.goal == Settings.Goal.HOT_POTATO) settings.pvp = true;
		if (settings.goal == Settings.Goal.SIEGE && settings.difficulty == Settings.Difficulty.PEACEFUL) settings.difficulty = Settings.Difficulty.EASY;
		play = Play.of(settings.goal, this);
		if (settings.goal.arena != null) settings.map = settings.goal.arena;
		// Only for this round: what was chosen in the panel stays as it is.
		if (play != null) play.settle(settings);
		deathDepth = MapBuilder.depth(settings.map, settings.floors);
	}

	/** The rules of this round's goal, or null for a goal the game knows by itself. */
	Play play;
	/** Falling this far below the middle of the map counts as leaving it. */
	int deathDepth = MapBuilder.DEATH_DEPTH;

	// Ready before anyone needs it

	/** Maps that are drawn already. */
	final Blueprints plans = new Blueprints();
	/** What a surprise map is going to be. */
	ArenaMap ahead;
	/** When someone who may start last had the menu open. */
	private int lookedAt = -1000;

	/** Someone who may start a game is looking at the menu, so the map in it could be needed any moment. */
	void looked() {
		lookedAt = server.getTickCount();
	}

	/** How many there will be in a round with these settings, once the bots have come or gone. */
	private int expected(Settings next) {
		if (bracket() != null) return bracket().upNext().size();
		return Math.max(1, (int) bots.people().stream().filter(p -> !next.spectators.contains(p.getStringUUID()) && !sittingOut.contains(p.getUUID())).count() + bots.wanted(next));
	}

	/** What the map of a round with these settings depends on. Null when that's not known yet, or nothing has to be drawn. */
	private Blueprints.Key planOf(Settings next, ArenaMap map) {
		if (next.goal == Settings.Goal.RANDOM || next.goal.arena != null || !ArenaMap.BUILT.contains(map)) return null;
		int players = expected(next);
		Settings.MapSize size = next.mapSize == Settings.MapSize.AUTO ? Settings.MapSize.fitting(players) : next.mapSize;
		return new Blueprints.Key(map, size == Settings.MapSize.CUSTOM ? next.mapRadius : size.radius, players, next.floors);
	}

	/** Draws whatever map comes next while there's time, once a second. */
	private void drawAhead() {
		if (night != null || phase == Phase.BUILDING || phase == Phase.COUNTDOWN || phase == Phase.RESTORING) return;
		if (phase == Phase.FIGHT) {
			plans.clear();
			return;
		}
		if (phase == Phase.GATHER) {
			for (ArenaMap map : ballot().isEmpty() ? List.of(settings.map) : ballot) plans.want(new Blueprints.Key(map, mapRadius(), Math.max(1, contestants.size()), settings.floors));
			return;
		}
		Settings next = nextRoundIn > 0 ? Settings.fromJson(chosenJson) : server.getTickCount() - lookedAt < 200 ? menus.startSettings() : null;
		if (next == null || keeps(next)) return;
		if (next.map == ArenaMap.RANDOM) {
			List<ArenaMap> choices = freshMaps(next.mapsIn(), 1);
			if (ahead == null || !choices.contains(ahead)) ahead = choices.get(random().nextInt(choices.size()));
		}
		Blueprints.Key plan = planOf(next, next.map == ArenaMap.RANDOM ? ahead : next.map);
		if (plan != null) plans.want(plan);
	}

	/** A map that's still there after a round, and everything that has to be the same to play on it again. */
	private record Standing(Blueprints.Key plan, ResourceKey<Level> where, BlockPos center, List<Vec3> starts, Ground ground, Sketch scenery) {
	}

	private Standing standing;
	/** The next round is on the map that stands there already. */
	private boolean keeping;

	/** Whether a round with these settings can simply use the map from the last one. */
	private boolean keeps(Settings next) {
		return standing != null && journal.marked() && night == null && !(next.usesItems() && next.gathering()) && standing.plan.equals(planOf(next, next.map));
	}

	/** Makes the map as good as new and plays on it once more. */
	private void again(Runnable then) {
		rematchOpen = false;
		forgetHighlight();
		if (phase.running()) endRound();
		tidyIn = 0;
		owner.trolls.undo(null);
		hud.clear();
		contestants.clear();
		removeTeams();
		board.hide();
		if (worldBackup != null) loadWorldState(worldBackup);
		journal.rewind(server);
		keeping = true;
		then.run();
	}

	/** How many would play if the round started now. */
	long contestantsHere() {
		if (bracket() != null) return bracket().upNext().size();
		return server.getPlayerList().getPlayers().stream().filter(p -> !settings.spectators.contains(p.getStringUUID()) && !sittingOut.contains(p.getUUID())).count();
	}

	/** Nobody may find out who is on whose side, so nothing gives it away. */
	boolean secret() {
		return play != null && play.secret() && phase == Phase.FIGHT;
	}

	int mapRadius() {
		if (settings.goal.arena != null && play != null) return play.radius(starts != null ? starts.size() : contestants.size());
		return settings.mapSize == Settings.MapSize.CUSTOM ? settings.mapRadius : settings.mapSize.radius;
	}

	private void backUp(ServerPlayer player) {
		if (Bots.is(player)) return;
		backups.computeIfAbsent(player.getUUID(), id -> PlayerBackup.save(player));
	}

	private void resetPlayer(ServerPlayer player) {
		clearModifiers(player);
		PlayerBackup.clear(player);
	}

	private void setPhase(Phase next) {
		phase = next;
		clock = 0;
		if (next == Phase.FIGHT) recaps.begin();
		else if (next != Phase.ENDED && next != Phase.IDLE && next != Phase.LOBBY) recaps.forget();
		if (next == Phase.GATHER) {
			nudged.clear();
			fullNoted.clear();
		}
		server.getPlayerList().getPlayers().forEach(this::sendState);
	}

	// Voting

	private void played(ArenaMap map) {
		played.remove(map);
		played.addFirst(map);
	}

	/** Maps that can come up now. The ones that were played last stay out, as long as there's enough left to choose from. */
	private List<ArenaMap> freshMaps(int atLeast) {
		return freshMaps(settings.mapsIn(), atLeast);
	}

	private List<ArenaMap> freshMaps(List<ArenaMap> in, int atLeast) {
		List<ArenaMap> fresh = new ArrayList<>(in);
		for (ArenaMap map : played) {
			if (fresh.size() <= Math.max(Math.max(atLeast, 1), in.size() / 3)) break;
			fresh.remove(map);
		}
		return fresh;
	}

	/** Votes are cast while gathering when there is gathering. Otherwise this makes time for it. */
	private void voteOrBuild() {
		if (settings.map != ArenaMap.VOTE) {
			buildMap();
			return;
		}
		voteOnly = true;
		extraTicks = 0;
		still(false);
		setPhase(Phase.GATHER);
		eachContestant((c, p) -> p.setGameMode(GameType.ADVENTURE));
		title(Component.literal("Vote for a map").withStyle(ChatFormatting.AQUA), Component.literal("Click the one you want"), 40);
		bar.setVisible(true);
		offerVote();
		// With the mod there's a page with pictures. Everyone else gets it as a chest.
		tellVote();
		eachContestant((c, p) -> {
			if (!ServerPlayNetworking.canSend(p, Net.StateMessage.TYPE) && p.containerMenu == p.inventoryMenu) VotePage.open(this, p);
		});
	}

	/** Everyone with the mod sees how the vote stands. */
	private void tellVote() {
		for (ServerPlayer p : server.getPlayerList().getPlayers()) sendState(p);
	}

	/** How the vote stands for one player, or null when there's none. */
	private State.MapVote mapVote(ServerPlayer p) {
		if (ballot().isEmpty()) return null;
		State.MapVote vote = new State.MapVote();
		for (ArenaMap map : ballot) {
			vote.maps.add(map.name());
			vote.voters.add(voters(map));
		}
		Contestant c = contestants.get(p.getUUID());
		vote.canVote = c != null;
		vote.mine = c == null ? -1 : ballot.indexOf(votes.get(c.id));
		vote.alone = voteOnly;
		vote.asked = p.getUUID().equals(askedForVote);
		vote.seconds = gatherLimit() == 0 ? 0 : Math.max(0, (gatherLimit() * 20 + extraTicks - clock) / 20);
		return vote;
	}

	/** Opens the page with pictures for whoever asks, also while they're still gathering. */
	String openVote(ServerPlayer p) {
		if (ballot().isEmpty()) return "There's no vote right now.";
		if (!ServerPlayNetworking.canSend(p, Net.StateMessage.TYPE)) VotePage.open(this, p);
		else {
			askedForVote = p.getUUID();
			sendState(p);
			askedForVote = null;
		}
		return null;
	}

	private UUID askedForVote;

	/** Who voted for a map, by name. */
	List<String> voters(ArenaMap map) {
		return contestants.values().stream().filter(c -> votes.get(c.id) == map).map(c -> c.name).toList();
	}

	/** Seconds left to vote, when there's nothing else to do meanwhile. */
	int voteSeconds() {
		return Math.max(0, (gatherLimit() * 20 + extraTicks - clock + 19) / 20);
	}

	private void offerVote() {
		if (settings.map != ArenaMap.VOTE) return;
		Component message = voteLine();
		eachContestant((c, p) -> p.sendSystemMessage(message));
	}

	/** The same, for one player who came in later. */
	private void offerVoteTo(ServerPlayer player) {
		if (settings.map == ArenaMap.VOTE && !ballot.isEmpty()) player.sendSystemMessage(voteLine());
	}

	private Component voteLine() {
		MutableComponent message = Component.literal("Vote for the map: ").withStyle(ChatFormatting.AQUA);
		for (int i = 0; i < ballot.size(); i++) {
			int number = i + 1;
			String about = Hints.value(ballot.get(i));
			message.append(Component.literal("[" + ballot.get(i).label + "]").withStyle(s -> s.withColor(ChatFormatting.GREEN).withClickEvent(new ClickEvent.RunCommand("/mapvote " + number))).withStyle(s -> Hints.hover(s, about))).append(" ");
		}
		if (!voteOnly) message.append(Component.literal("[See them]").withStyle(s -> s.withColor(ChatFormatting.YELLOW).withClickEvent(new ClickEvent.RunCommand("/mapvote"))));
		return message;
	}

	// Bets

	private boolean betsOpen() {
		return phase == Phase.GATHER || phase == Phase.BUILDING || phase == Phase.COUNTDOWN || phase == Phase.FIGHT && clock < 15 * 20;
	}

	/** Everyone, also who watches, can guess who wins. A click in chat is enough. */
	private void offerBets() {
		if (!settings.bets || contestants.size() < 2 || settings.goal.together()) return;
		MutableComponent message = Component.literal("Who will win? Bet: ").withStyle(ChatFormatting.AQUA);
		for (Contestant c : contestants.values()) message.append(button("[" + c.name + "]", "/bet " + c.name, chance(c) + "% likely to win\n+" + worth(c) + " points if you're right", true)).append(" ");
		if (contestants.size() > 2) message.append(Component.literal("[Compare them]").withStyle(s -> s.withColor(ChatFormatting.YELLOW).withClickEvent(new ClickEvent.RunCommand("/bet"))));
		broadcast(message);
	}

	/** There are bets this round, though maybe not any more. */
	boolean betsOn() {
		return phase.running() && settings.bets && !settings.goal.together() && contestants.size() >= 2;
	}

	/** Seconds left to bet, or -1 as long as the fight hasn't begun. */
	int betSeconds() {
		return phase == Phase.FIGHT ? Math.max(0, 15 - clock / 20) : -1;
	}

	/** How good someone is, going by all of their games. For a bot it's known. */
	private double skill(UUID id) {
		Brain bot = bots.brain(id);
		return bot != null ? new double[] {0.35, 0.6, 0.85, 1.15}[bot.level] : stats.skill(id.toString());
	}

	/** How likely someone's side is to win, in percent, going by what everyone did in all their games so far. */
	int chance(Contestant c) {
		double mine = 0, all = 0;
		for (Contestant o : contestants.values()) {
			// Two camps would give away who is what, so there everyone is on their own.
			boolean with = c.camp != null || o.camp != null ? c == o : c.side().equals(o.side());
			double skill = 0.1 + skill(o.id);
			all += skill;
			if (with) mine += skill;
		}
		return all == 0 ? 0 : (int) Math.clamp(Math.round(100 * mine / all), 1, 99);
	}

	/** The points for being right about someone. The less likely it was, the more. */
	int worth(Contestant c) {
		int chance = chance(c);
		return Math.clamp(Math.round(10f * (100 - chance) / Math.max(1, chance)), 5, 60);
	}

	/** Who bet on this one. */
	List<String> backers(UUID on) {
		return bets.entrySet().stream().filter(b -> b.getValue().equals(on)).map(b -> server.getPlayerList().getPlayer(b.getKey())).filter(java.util.Objects::nonNull).map(ServerPlayer::getPlainTextName).toList();
	}

	public String bet(ServerPlayer player, String name) {
		if (name.isBlank() && betsOn()) {
			BetPage.open(this, player);
			return null;
		}
		if (!phase.running()) return "There's nothing to bet on right now.";
		if (!settings.bets || settings.goal.together()) return "Bets are off this round.";
		if (!betsOpen()) return "Too late, you can bet until 15 seconds into the fight.";
		Contestant on = contestants.values().stream().filter(c -> c.name.equalsIgnoreCase(name)).findFirst().orElse(null);
		// The start of a name is enough.
		ServerPlayer near = on == null ? find(name) : null;
		if (near != null) on = contestants.get(near.getUUID());
		if (on == null) return "Nobody called " + name + " is playing.";
		UUID before = bets.put(player.getUUID(), on.id);
		if (on.id.equals(before)) return null;
		long backing = bets.values().stream().filter(on.id::equals).count();
		broadcast(Component.literal(player.getPlainTextName() + (on.id.equals(player.getUUID()) ? " bets on themselves" : " bets on " + on.name) + (backing > 1 ? "  (" + backing + " bets on " + on.name + ")" : chance(on) <= 60 / contestants.size() ? "  (" + chance(on) + "% likely!)" : "")).withStyle(ChatFormatting.GRAY));
		ServerPlayer backed = player(on);
		if (backed != null && backed != player) flash(backed, Component.literal(player.getPlainTextName() + " is counting on you!").withStyle(ChatFormatting.LIGHT_PURPLE));
		return null;
	}

	// Rematch

	private void offerRematch() {
		rematchVotes.clear();
		rematchOpen = true;
		broadcast(Component.literal("Play again? ").withStyle(ChatFormatting.AQUA).append(Component.literal("[Play again]")
			.withStyle(s -> s.withColor(ChatFormatting.GREEN).withBold(true).withClickEvent(new ClickEvent.RunCommand("/again")))).append(Component.literal(" Starts when everyone clicks it.").withStyle(ChatFormatting.GRAY)));
	}

	/** Who has to agree to a rematch: everyone here who played or would play. */
	private List<ServerPlayer> rematchVoters() {
		return bots.people().stream().filter(p -> !settings.spectators.contains(p.getStringUUID()) && !sittingOut.contains(p.getUUID())).toList();
	}

	/** For /again now: the owner starts the rematch without waiting for everyone. */
	public String rematchNow(ServerPlayer player) {
		if (!mayControl(player)) return "Only the owner can do that.";
		if (phase != Phase.ENDED || nextRoundIn > 0 || chosenJson == null || !rematchOpen) return "There's no game to play again right now.";
		if (replays.playing()) return "A replay is on. Stop it first.";
		rematchVotes.clear();
		broadcast(Component.literal("Rematch!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
		start(player, Settings.fromJson(chosenJson), player);
		return null;
	}

	public String rematch(ServerPlayer player) {
		if (sittingOut.contains(player.getUUID()) || settings.spectators.contains(player.getStringUUID())) return "You're sitting out. Type /mp sitout to play again.";
		if (phase != Phase.ENDED || nextRoundIn > 0 || chosenJson == null || !settings.rematch || !rematchOpen) return "There's no game to play again right now.";
		if (replays.playing()) return "A replay is on. Vote after it.";
		if (!rematchVotes.add(player.getUUID())) return "You already voted. Waiting for the others.";
		checkRematch(player);
		return null;
	}

	/** Starts the rematch once everyone here wants it. Also when the last one who didn't leaves. */
	private void checkRematch(ServerPlayer by) {
		if (phase != Phase.ENDED || nextRoundIn > 0 || chosenJson == null || rematchVotes.isEmpty() || replays.playing()) return;
		List<ServerPlayer> voters = rematchVoters();
		if (voters.isEmpty()) return;
		long yes = voters.stream().filter(p -> rematchVotes.contains(p.getUUID())).count();
		if (yes < voters.size()) {
			if (by == null) return;
			List<String> waiting = voters.stream().filter(p -> !rematchVotes.contains(p.getUUID())).map(ServerPlayer::getPlainTextName).toList();
			broadcast(Component.literal(by.getPlainTextName() + " wants a rematch (" + yes + " of " + voters.size() + "). Waiting for " + String.join(", ", waiting) + " ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal("[Play again]").withStyle(st -> st.withColor(ChatFormatting.GREEN).withClickEvent(new ClickEvent.RunCommand("/again")))));
			if (yes == 1) for (ServerPlayer o : server.getPlayerList().getPlayers()) if (mayControl(o)) o.sendSystemMessage(Component.literal("Owner: ").withStyle(ChatFormatting.GOLD)
				.append(Component.literal("[Start it now]").withStyle(st -> st.withColor(ChatFormatting.GREEN).withClickEvent(new ClickEvent.RunCommand("/again now"))))
				.append(Component.literal(" without waiting").withStyle(ChatFormatting.GRAY)));
			return;
		}
		ServerPlayer starter = server.getPlayerList().getPlayer(host);
		if (starter == null) starter = server.getPlayerList().getPlayers().stream().filter(this::mayControl).findFirst().orElse(null);
		if (starter == null) {
			broadcast(Component.literal("Everyone wants a rematch, but the owner isn't here to start it.").withStyle(ChatFormatting.GRAY));
			return;
		}
		rematchVotes.clear();
		broadcast(Component.literal("Rematch!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
		start(starter, Settings.fromJson(chosenJson), by == null ? starter : by);
	}

	// Team chat

	/** /t: only your own team hears it. */
	public String teamChat(ServerPlayer player, String text) {
		Contestant c = contestants.get(player.getUUID());
		if (!phase.running() || settings.teams == 0 || c == null || c.team < 0) return "You're not on a team right now.";
		if (refuses(player, Limit.CHAT)) return null;
		String message = text.strip();
		if (message.isEmpty()) return null;
		if (message.length() > 200) message = message.substring(0, 200);
		Component line = Component.literal("[" + TEAM_NAMES.get(c.team) + " team] " + c.name + ": ").withStyle(TEAM_CHAT.get(c.team)).append(Component.literal(message).withStyle(ChatFormatting.WHITE));
		eachContestant((o, p) -> {
			if (o.team != c.team) return;
			p.sendSystemMessage(line);
			// A soft blip for teammates, so a call in the middle of a fight gets noticed.
			if (p != player) soundFor(p, SoundEvents.NOTE_BLOCK_BIT.value(), 1.8f);
		});
		return null;
	}

	/**
	 * With team chat by default, a normal chat line goes to your team, and one that starts with ! goes to everyone.
	 * Says whether the line was handled here.
	 */
	public boolean chatToTeam(ServerPlayer player, String text) {
		Contestant c = contestants.get(player.getUUID());
		if (!(settings.teamChatDefault || teamChatOn.contains(player.getUUID())) || !phase.running() || settings.teams == 0 || c == null || c.team < 0 || text.startsWith("!")) return false;
		teamChat(player, text);
		return true;
	}

	/**
	 * With "Private spectator chat", a chat line from someone who is out goes only to whoever is out or watching.
	 * Says whether the line was handled here.
	 */
	public boolean watcherChat(ServerPlayer player, String text) {
		if (!settings.quietWatchers || phase != Phase.FIGHT || mayControl(player)) return false;
		Contestant c = contestants.get(player.getUUID());
		boolean watching = c == null ? player.isSpectator() : c.lives <= 0;
		if (!watching) return false;
		String message = text.strip();
		if (message.isEmpty()) return true;
		Component line = Component.literal("[Spectator] " + player.getPlainTextName() + ": ").withStyle(ChatFormatting.GRAY).append(Component.literal(message.length() > 200 ? message.substring(0, 200) : message).withStyle(ChatFormatting.WHITE));
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			Contestant o = contestants.get(p.getUUID());
			if (o == null || o.lives <= 0 || mayControl(p)) p.sendSystemMessage(line);
		}
		return true;
	}

	/** Who turned team chat on for themselves with /t. */
	private final Set<UUID> teamChatOn = new HashSet<>();

	/** For /t on its own: chat goes to your team until you type /t again. */
	public String toggleTeamChat(ServerPlayer player) {
		boolean on = teamChatOn.add(player.getUUID());
		if (!on) teamChatOn.remove(player.getUUID());
		player.sendSystemMessage(Component.literal(on ? "Only your team sees your chat now. Start with ! to talk to everyone, or type /t to switch back." : "Everyone sees your chat again.").withStyle(ChatFormatting.GRAY));
		return null;
	}

	/** Health as hearts, to the half: "3.5". */
	static String halves(float health) {
		int half = health > 0 ? Math.max(1, Math.round(health)) : 0;
		return half / 2 + (half % 2 == 1 ? ".5" : "");
	}

	/** Half hearts, in words: "3.5 hearts". */
	static String hearts(float health) {
		// Someone still standing never has "0 hearts" left.
		int half = health > 0 ? Math.max(1, Math.round(health)) : 0;
		return half / 2 + (half % 2 == 1 ? ".5" : "") + (half == 2 ? " heart" : " hearts");
	}

	/** Who guessed right, and the round's best moments. */
	private void shoutOuts(Optional<Object> winner) {
		if (settings.bets && !bets.isEmpty() && winner.isPresent()) {
			List<String> right = new ArrayList<>();
			bets.forEach((by, on) -> {
				Contestant c = contestants.get(on);
				if (c == null) return;
				ServerPlayer p = server.getPlayerList().getPlayer(by);
				String name = p != null ? p.getPlainTextName() : contestants.containsKey(by) ? contestants.get(by).name : "someone";
				boolean yes = won(c, winner);
				int row = stats.guess(this, by.toString(), name, yes, worth(c));
				if (yes) right.add(name + (row >= 2 ? " (" + row + " in a row)" : ""));
				if (p == null) return;
				flash(p, yes ? Component.literal("You guessed right: " + c.name + ", +" + worth(c) + " points" + (row >= 2 ? ", " + row + " right in a row" : "")).withStyle(ChatFormatting.LIGHT_PURPLE) : Component.literal("Wrong guess: you bet on " + c.name).withStyle(ChatFormatting.GRAY));
				if (yes) soundFor(p, SoundEvents.AMETHYST_BLOCK_CHIME, 1.2f);
			});
			broadcast(right.isEmpty() ? Component.literal("Nobody guessed the winner.").withStyle(ChatFormatting.GRAY)
				: Component.literal(right.size() == 1 && bets.size() >= 3 ? "Only " + right.getFirst() + " saw that coming!" : "Good call, " + String.join(" and ", right) + "!").withStyle(ChatFormatting.LIGHT_PURPLE));
		}
		if (!settings.shoutOuts || !settings.resultsInChat || contestants.size() < 2) return;
		// All the round's best moments in one line, so the chat doesn't scroll away.
		List<String> moments = new ArrayList<>();
		contestants.values().stream().filter(c -> c.bestStreak >= 2).max(Comparator.comparingInt((Contestant c) -> c.bestStreak))
			.ifPresent(c -> moments.add("best streak " + c.name + " (" + c.bestStreak + ")"));
		contestants.values().stream().filter(c -> c.dealt >= 10).max(Comparator.comparingDouble((Contestant c) -> c.dealt))
			.ifPresent(c -> moments.add("most damage " + c.name + " (" + hearts(c.dealt) + ")"));
		contestants.values().stream().filter(c -> c.deaths >= 2).max(Comparator.comparingInt((Contestant c) -> c.deaths))
			.ifPresent(c -> moments.add("never gave up: " + c.name + " (respawned " + c.deaths + " times)"));
		if (!moments.isEmpty()) broadcast(Component.literal("Highlights: ").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD).append(Component.literal(String.join(", ", moments)).withStyle(ChatFormatting.LIGHT_PURPLE)));
	}

	/** The maps there's a vote on, in order. */
	List<String> mapNames() {
		return phase == Phase.GATHER && settings.map == ArenaMap.VOTE ? ballot.stream().map(m -> m.label).toList() : List.of();
	}

	public String vote(ServerPlayer player, int number) {
		Contestant c = contestants.get(player.getUUID());
		if (phase != Phase.GATHER || settings.map != ArenaMap.VOTE || c == null) return "There's no vote right now.";
		if (number < 1 || number > ballot.size()) return "Pick a number from 1 to " + ballot.size() + ".";
		ArenaMap map = ballot.get(number - 1);
		if (votes.put(c.id, map) != map) {
			// Everyone sees how it stands, most votes first.
			String tally = String.join(", ", ballot.stream().filter(m -> votes.containsValue(m)).sorted(Comparator.comparingLong((ArenaMap m) -> -votes.values().stream().filter(v -> v == m).count()))
				.map(m -> m.label + " " + votes.values().stream().filter(v -> v == m).count()).toList());
			broadcast(Component.literal(c.name + " votes for " + map.label).withStyle(ChatFormatting.GRAY).append(Component.literal("  (" + tally + ")").withStyle(ChatFormatting.DARK_GRAY)));
			tellVote();
		}
		if (voteOnly) {
			c.ready = true;
			showBoard();
		}
		return null;
	}

	private void countVotes() {
		if (settings.map != ArenaMap.VOTE) return;
		List<ArenaMap> order = new ArrayList<>(ballot);
		// Ties are settled by luck.
		Collections.shuffle(order);
		settings.map = order.stream().max(Comparator.comparingLong(m -> votes.values().stream().filter(v -> v == m).count())).orElse(ArenaMap.COLOSSEUM);
		played(settings.map);
		long got = votes.values().stream().filter(v -> v == settings.map).count();
		String why = votes.isEmpty() ? "  (nobody voted)" : "  (" + got + (got == 1 ? " vote" : " votes") + ")";
		String about = Hints.value(settings.map);
		broadcast(Component.literal("The map is " + settings.map.label + "!").withStyle(st -> Hints.hover(st.withColor(ChatFormatting.GREEN), about))
			.append(Component.literal(why).withStyle(ChatFormatting.GRAY)));
	}

	// Gathering

	private static final Component CHOOSE = Component.literal("Choose your loadout: ").withStyle(ChatFormatting.AQUA);

	/** Everyone clicks the loadout they want in chat. Works without the mod. */
	private void startChoosing() {
		extraTicks = 0;
		still(false);
		setPhase(Phase.GATHER);
		eachContestant((c, p) -> {
			p.setGameMode(GameType.ADVENTURE);
			if (Bots.is(p)) {
				c.loadout = settings.loadoutPicks.getOrDefault(c.id.toString(), settings.loadouts.get(random().nextInt(settings.loadouts.size())).id);
				c.ready = true;
			} else offerLoadouts(p);
		});
		title(Component.literal("Pick a loadout").withStyle(ChatFormatting.AQUA), Component.literal("Click the one you like"), 60);
		bar.setVisible(true);
		offerVote();
	}

	/** The loadouts to click on, for one player who may choose. */
	private void offerLoadouts(ServerPlayer p) {
		Contestant c = contestants.get(p.getUUID());
		if (c == null) return;
		String set = settings.loadoutPicks.get(c.id.toString());
		if (set != null) {
			c.loadout = set;
			c.ready = true;
			settings.loadouts.stream().filter(l -> l.id.equals(set)).findFirst().ifPresent(l -> p.sendSystemMessage(Component.literal("You play with " + l.name + " this round. ").withStyle(ChatFormatting.GREEN)
				.append(Component.literal("[What's in it]").withStyle(st -> st.withColor(ChatFormatting.GRAY).withHoverEvent(new net.minecraft.network.chat.HoverEvent.ShowText(Component.literal(loadoutContents(l))))))));
			return;
		}
		MutableComponent message = CHOOSE.copy();
		// What they played with last time comes first.
		String last = lastLoadout.get(c.id);
		for (int i = 0; i < settings.loadouts.size(); i++) if (settings.loadouts.get(i).id.equals(last)) message.append(loadoutButton(i, "Same as last time: ", ChatFormatting.GOLD)).append(" ");
		// Hovering shows what's in it, so nobody has to guess from the name.
		for (int i = 0; i < settings.loadouts.size(); i++) if (!settings.loadouts.get(i).id.equals(last)) message.append(loadoutButton(i, "", ChatFormatting.GREEN)).append(" ");
		if (settings.loadouts.size() > 1) message.append(Component.literal("[Surprise me]").withStyle(st -> st.withColor(ChatFormatting.LIGHT_PURPLE).withClickEvent(new ClickEvent.RunCommand("/loadout " + (random().nextInt(settings.loadouts.size()) + 1)))));
		p.sendSystemMessage(message.append(Component.literal(" [Show them]").withStyle(st -> st.withColor(ChatFormatting.GRAY).withClickEvent(new ClickEvent.RunCommand("/loadout")))));
		LoadoutPage.choose(this, p);
	}

	private Component loadoutButton(int i, String before, ChatFormatting color) {
		Loadout l = settings.loadouts.get(i);
		String inside = loadoutContents(l);
		return Component.literal("[" + before + l.name + "]").withStyle(st -> st.withColor(color).withClickEvent(new ClickEvent.RunCommand("/loadout " + (i + 1)))
			.withHoverEvent(new net.minecraft.network.chat.HoverEvent.ShowText(Component.literal(inside))));
	}

	public String chooseLoadout(ServerPlayer player, int number) {
		Contestant c = contestants.get(player.getUUID());
		if (phase != Phase.GATHER || settings.gatherMode != Settings.GatherMode.LOADOUT || c == null) return "You can't pick a loadout right now.";
		if (number < 1 || number > settings.loadouts.size()) return "Pick a number from 1 to " + settings.loadouts.size() + ".";
		Loadout chosen = settings.loadouts.get(number - 1);
		c.loadout = chosen.id;
		c.ready = true;
		lastLoadout.put(c.id, chosen.id);
		showBoard();
		player.sendSystemMessage(Component.literal("You'll play with " + chosen.name).withStyle(ChatFormatting.GREEN));
		return null;
	}

	private void giveLoadout(Contestant c, ServerPlayer p) {
		Loadout loadout = settings.loadouts.stream().filter(l -> l.id.equals(c.loadout)).findFirst()
			.or(() -> settings.loadouts.stream().filter(l -> l.id.equals(lastLoadout.get(c.id))).findFirst())
			.or(() -> settings.loadouts.stream().filter(l -> l.id.equals(settings.loadout)).findFirst()).orElse(settings.loadouts.getFirst());
		setItems(p, loadout.read(server.registryAccess()));
	}

	private void setItems(ServerPlayer player, List<ItemStack> items) {
		for (int i = 0; i < Math.min(items.size(), player.getInventory().getContainerSize()); i++) player.getInventory().setItem(i, items.get(i).copy());
		arrangeHotbar(player);
	}

	/** Where each player kept each kind of item on their hotbar last round, so a loadout comes the way they like it. */
	private final Map<UUID, Map<net.minecraft.world.item.Item, Integer>> hotbars = new HashMap<>();

	private void rememberHotbars() {
		if (settings.gatherMode != Settings.GatherMode.LOADOUT || phase != Phase.FIGHT && phase != Phase.ENDED) return;
		eachContestant((c, p) -> {
			Map<net.minecraft.world.item.Item, Integer> where = new HashMap<>();
			for (int i = 0; i < 9; i++) {
				ItemStack stack = p.getInventory().getItem(i);
				if (!stack.isEmpty()) where.putIfAbsent(stack.getItem(), i);
			}
			if (!where.isEmpty()) hotbars.put(c.id, where);
		});
	}

	private void arrangeHotbar(ServerPlayer player) {
		Map<net.minecraft.world.item.Item, Integer> where = hotbars.get(player.getUUID());
		if (where == null) return;
		var inventory = player.getInventory();
		// A few passes, since a swap can move something else out of its place.
		for (int pass = 0; pass < 3; pass++) {
			for (int i = 0; i < inventory.getContainerSize() && i < 36; i++) {
				ItemStack stack = inventory.getItem(i);
				Integer wanted = stack.isEmpty() ? null : where.get(stack.getItem());
				if (wanted == null || wanted == i) continue;
				ItemStack there = inventory.getItem(wanted);
				// Leave a slot alone that already holds what belongs there.
				if (!there.isEmpty() && where.get(there.getItem()) != null && where.get(there.getItem()).intValue() == wanted) continue;
				inventory.setItem(wanted, stack);
				inventory.setItem(i, there);
			}
		}
	}

	private static List<ItemStack> copyItems(ServerPlayer player) {
		List<ItemStack> items = new ArrayList<>();
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) items.add(player.getInventory().getItem(i).copy());
		return items;
	}

	private void moreTime() {
		if (phase == Phase.LOBBY) {
			night.more();
			return;
		}
		if (phase != Phase.GATHER || gatherLimit() == 0) return;
		extraTicks += 1200;
		broadcast(Component.literal("1 more minute!").withStyle(ChatFormatting.GREEN));
		sound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1);
	}

	private void startGathering() {
		extraTicks = 0;
		still(false);
		setPhase(Phase.GATHER);
		boolean timer = settings.gatherMode == Settings.GatherMode.TIMER;
		String rule = timer ? "Grab your items! " + Settings.duration(settings.gatherSeconds) + "!"
			: "Pick " + settings.itemSlots + (settings.itemSlots == 1 ? " item" : " items") + " to fight with";
		eachContestant((c, p) -> p.setGameMode(GameType.CREATIVE));
		title(Component.literal("Gather!").withStyle(ChatFormatting.GREEN), Component.literal(rule), 50);
		Component ready = Component.literal("[I'm ready]").withStyle(s -> s.withColor(ChatFormatting.GREEN).withBold(true).withClickEvent(new ClickEvent.RunCommand("/ready")));
		eachContestant((c, p) -> {
			p.sendSystemMessage(Component.literal("Open your inventory to grab items. Done? Click ").append(ready).append(" or type /ready"));
			// What they took last round is one click away.
			if (lastTaken.containsKey(c.id) && !voteOnly) p.sendSystemMessage(Component.literal("[Same items as last round]").withStyle(st -> st.withColor(ChatFormatting.AQUA)
				.withClickEvent(new ClickEvent.RunCommand("/mp sameitems"))));
		});
		ownerButtons(button("[+1 minute]", "/mp more", null, true), button("[Fight now]", "/mp skip", null, true));
		bannedNote().ifPresent(note -> eachContestant((c, p) -> p.sendSystemMessage(note)));
		bots.gather();
		bar.setVisible(true);
		offerVote();
	}

	private int gatherLimit() {
		if (voteOnly) return settings.voteSeconds;
		if (settings.gatherMode == Settings.GatherMode.LOADOUT) return settings.chooseSeconds;
		return settings.gatherMode == Settings.GatherMode.TIMER ? settings.gatherSeconds : settings.limitSeconds;
	}

	/** Seconds until gathering or choosing is over, or 0 when there's no limit. */
	int gatherLeft() {
		return gatherLimit() == 0 ? 0 : Math.max(0, gatherLimit() * 20 + extraTicks - clock + 19) / 20;
	}

	/** Everyone picks a loadout now. */
	boolean choosingLoadouts() {
		return phase == Phase.GATHER && !voteOnly && settings.gatherMode == Settings.GatherMode.LOADOUT;
	}

	String lastLoadoutOf(UUID id) {
		return lastLoadout.get(id);
	}

	/** For /loadout on its own: the page to pick one from. */
	String openLoadouts(ServerPlayer p) {
		Contestant c = contestants.get(p.getUUID());
		if (choosingLoadouts() && c != null) {
			if (settings.loadoutPicks.containsKey(c.id.toString())) return "You already have your loadout for this round.";
			LoadoutPage.choose(this, p);
			return null;
		}
		menus.begin(p);
		if (!menus.mayChange(p)) return "You can't pick a loadout right now.";
		LoadoutPage.manage(this, p);
		return null;
	}

	private void tickGathering() {
		if (clock == 5 && settings.pickTeams && settings.teams > 0 && !(matchRunning && match.byTeam() && !match.teams.isEmpty())) eachContestant((c, p) -> offerTeams(p));
		eachContestant((c, p) -> {
			if (voteOnly) return;
			enforce(p, true);
			if (settings.gatherMode == Settings.GatherMode.ITEM_LIMIT && clock % 20 == 0 && !c.ready && ItemRules.usedSlots(p) == settings.itemSlots && fullNoted.add(c.id)) {
				// Their picks are done, so getting ready is one click away.
				p.sendSystemMessage(Component.literal("That's all " + settings.itemSlots + " of your items. ").withStyle(ChatFormatting.GRAY).append(Component.literal("[I'm ready]")
					.withStyle(st -> st.withColor(ChatFormatting.GREEN).withBold(true).withClickEvent(new ClickEvent.RunCommand("/ready")))));
			}
			if (settings.gatherMode == Settings.GatherMode.ITEM_LIMIT && clock % 40 == 20) {
				int used = ItemRules.usedSlots(p);
				steady(p, Component.literal(used + " / " + settings.itemSlots + " items" + (used == settings.itemSlots ? ", full" : used > settings.itemSlots ? ", too many! Put some back" : ""))
					.withStyle(used > settings.itemSlots ? ChatFormatting.RED : used == settings.itemSlots ? ChatFormatting.GOLD : ChatFormatting.WHITE));
			}
		});
		if (clock <= 1) {
			stillAt.clear();
			awayNoted.clear();
		}
		// Someone who hasn't moved for a minute while everyone gathers has probably stepped away: a nudge for them, a button for the owner.
		if (!voteOnly && clock % 20 == 0) eachContestant((c, p) -> {
			long here = p.blockPosition().asLong();
			long[] seen = stillAt.get(c.id);
			if (seen == null || seen[0] != here) {
				stillAt.put(c.id, new long[] {here, clock});
				return;
			}
			if (c.ready || Bots.is(p) || clock - seen[1] < 1200 || !awayNoted.add(c.id)) return;
			Mark.title(p, Component.literal("Still there?").withStyle(ChatFormatting.YELLOW), Component.literal("Everyone's gathering").withStyle(ChatFormatting.GRAY), 5, 40);
			soundFor(p, SoundEvents.NOTE_BLOCK_BELL.value(), 1.2f);
			for (ServerPlayer o : server.getPlayerList().getPlayers()) if (mayControl(o) && o != p) o.sendSystemMessage(Component.literal(c.name + " hasn't moved for a minute. ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal("[Sit them out]").withStyle(st -> st.withColor(ChatFormatting.YELLOW).withClickEvent(new ClickEvent.RunCommand("/mp sitout " + c.name)))));
		});
		// The bots are always done, so only people count. When they only watch, there's nobody to wait for.
		boolean onlyBots = contestants.values().stream().filter(c -> player(c) != null).allMatch(c -> Bots.is(player(c))) && !contestants.isEmpty() && !bots.people().isEmpty();
		long online = contestants.values().stream().filter(c -> player(c) != null && (onlyBots || !Bots.is(player(c)))).count();
		long ready = contestants.values().stream().filter(c -> player(c) != null && (onlyBots || !Bots.is(player(c))) && (c.ready || onlyBots)).count();
		int limit = gatherLimit() == 0 ? 0 : gatherLimit() * 20 + extraTicks;
		int left = limit - clock;
		if (clock % 10 == 0) {
			String text = limit == 0 ? "Pick your items" : voteOnly ? "Vote for a map" : settings.gatherMode == Settings.GatherMode.LOADOUT ? "Choose a loadout" : "Gather items";
			if (ready > 0 || limit == 0) text += ", " + ready + " of " + online + " ready";
			// When it's down to one or two, everyone sees who it's waiting for.
			List<String> waitingFor = ready > 0 && online - ready <= 2 ? contestants.values().stream().filter(c -> !c.ready && player(c) != null).map(c -> c.name).toList() : List.of();
			if (!voteOnly && !waitingFor.isEmpty()) text += ", waiting for " + String.join(" and ", waitingFor);
			bar.setName(Mark.bar(text, limit > 0 ? clockText(left) : ""));
			bar.setProgress(limit > 0 ? Math.clamp((float) left / limit, 0f, 1f) : online == 0 ? 0 : (float) ready / online);
			bar.setColor(limit > 0 && left < 200 ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.GREEN);
		}
		if (limit > 0 && left > 0 && left <= 100 && left % 20 == 0) sound(SoundEvents.NOTE_BLOCK_HAT.value(), 1);
		if (limit > 0 && (left == 600 && limit > 1200 || left == 200 && limit > 400)) eachContestant((c, p) -> flash(p, Component.literal(left / 20 + " seconds left" + (voteOnly ? " to vote" : settings.gatherMode == Settings.GatherMode.LOADOUT ? " to choose" : " to gather")).withStyle(ChatFormatting.YELLOW)));
		// When only one or two are left to get ready, they get a button for it, once.
		if (!voteOnly && clock % 20 == 0 && online >= 2 && ready > 0 && online - ready <= 2 && ready < online) eachContestant((c, p) -> {
			if (c.ready || !nudged.add(c.id)) return;
			p.sendSystemMessage(Component.literal("Everyone else is ready. ").withStyle(ChatFormatting.GRAY).append(Component.literal("[I'm ready]")
				.withStyle(st -> st.withColor(ChatFormatting.GREEN).withBold(true).withClickEvent(new ClickEvent.RunCommand("/ready")))));
			soundFor(p, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.4f);
		});
		// Without a time limit, one player who stepped away could hold everyone up, so after 30 seconds the owner can go on without them.
		if (limit == 0 && ready > 0 && ready < online) {
			if (almostReadySince < 0) almostReadySince = clock;
			else if (clock - almostReadySince == 600) for (ServerPlayer o : server.getPlayerList().getPlayers()) if (mayControl(o)) o.sendSystemMessage(Component.literal("Still waiting for " + (online - ready) + " to get ready. ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal("[Start the fight now]").withStyle(st -> st.withColor(ChatFormatting.GREEN).withClickEvent(new ClickEvent.RunCommand("/mp skip")))));
		} else almostReadySince = -1;
		if (settings.tabInfo && clock % 20 == 0 && !voteOnly) showTabInfo((limit > 0 ? clockText(Math.max(0, left)) + " to " + (settings.gatherMode == Settings.GatherMode.LOADOUT ? "choose" : "gather") : "Gathering") + ", " + ready + "/" + online + " ready");
		if (online == 0) {
			// Everyone who played is gone. Someone who just lost their connection gets a moment to come back.
			if (nobodySince < 0) nobodySince = clock;
			else if (clock - nobodySince > 200) {
				broadcast(Component.literal("Everyone left, so the round is off.").withStyle(ChatFormatting.GRAY));
				cancelMatch();
				stop();
			}
			return;
		}
		nobodySince = -1;
		if (ready == online || limit > 0 && left <= 0) endGathering();
	}

	/** Since when nobody who plays has been online while gathering. */
	private int nobodySince = -1;

	public String markReady(ServerPlayer player) {
		Contestant c = contestants.get(player.getUUID());
		if (isBetweenRounds() && waitsFor(player.getUUID())) {
			UUID me = player.getUUID();
			boolean now = breakReady.add(me);
			if (!now) breakReady.remove(me);
			List<UUID> next = waitsFor().stream().filter(id -> server.getPlayerList().getPlayer(id) != null && !Bots.is(id)).toList();
			long here = next.size(), set = next.stream().filter(breakReady::contains).count();
			broadcast(Component.literal(player.getPlainTextName() + (now ? " is ready for the next round" : " isn't ready yet") + " (" + set + "/" + here + ")").withStyle(now ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
			soundFor(player, now ? SoundEvents.NOTE_BLOCK_CHIME.value() : SoundEvents.NOTE_BLOCK_BASS.value(), now ? 1.8f : 0.9f);
			return null;
		}
		if (phase != Phase.GATHER || c == null) return "There's nothing to get ready for right now.";
		c.ready = !c.ready;
		broadcast(Component.literal(c.name + (c.ready ? " is ready" : " is no longer ready")).withStyle(c.ready ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
		// A small sound so they know it took, also with the chat closed.
		soundFor(player, c.ready ? SoundEvents.NOTE_BLOCK_CHIME.value() : SoundEvents.NOTE_BLOCK_BASS.value(), c.ready ? 1.8f : 0.9f);
		showBoard();
		return null;
	}

	/** The host's "start the fight now" button. */
	private void skip() {
		if (phase == Phase.LOBBY) {
			night.skip();
			return;
		}
		if (breakLeft() > 0) {
			// Between two rounds: the next one starts now.
			nextRoundIn = Math.min(nextRoundIn, 60);
			return;
		}
		if (phase == Phase.GATHER) endGathering();
	}

	/** Everyone's bag goes to somebody else. */
	private void passItOn() {
		List<Contestant> order = new ArrayList<>(contestants.values().stream().filter(c -> player(c) != null).toList());
		if (order.size() < 2) return;
		Collections.shuffle(order);
		List<List<ItemStack>> bags = order.stream().map(c -> copyItems(player(c))).toList();
		for (int i = 0; i < order.size(); i++) {
			Contestant from = order.get((i + 1) % order.size());
			ServerPlayer p = player(order.get(i));
			setItems(p, bags.get((i + 1) % order.size()));
			p.sendSystemMessage(Component.literal("Surprise! ").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD).append(Component.literal("You fight with what " + from.name + " picked.").withStyle(st -> st.withBold(false).withColor(ChatFormatting.GRAY))));
			titleFor(p, Component.literal("Swapped!").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), Component.literal("You got " + from.name + "'s bag").withStyle(ChatFormatting.GRAY), 50);
			soundFor(p, SoundEvents.BUNDLE_DROP_CONTENTS, 1);
		}
	}

	private void endGathering() {
		eachContestant((c, p) -> {
			p.closeContainer();
			p.containerMenu.setCarried(ItemStack.EMPTY);
			if (!voteOnly) enforce(p, true);
			if (!voteOnly && settings.gatherMode != Settings.GatherMode.LOADOUT) {
				tellTaking(p);
				lastTaken.put(c.id, copyItems(p));
			}
			// Stops anyone placing blocks or dropping items while the map is being prepared.
			p.setGameMode(GameType.ADVENTURE);
			freeze(p, true);
		});
		if (!voteOnly && settings.passItOn && settings.gatherMode != Settings.GatherMode.LOADOUT) passItOn();
		if (voteOnly) {
			buildMap();
		} else if (settings.gatherMode == Settings.GatherMode.LOADOUT) {
			eachContestant(this::giveLoadout);
			buildMap();
		} else if (settings.cleanBeforeFight) {
			bar.setName(Mark.bar("Tidying up", ""));
			restoringWhat = "Tidying up";
			setPhase(Phase.RESTORING);
			journal.startRestore(server, true, () -> {
				trimMobs();
				buildMap();
			});
		} else {
			buildMap();
		}
	}

	/** What's in a loadout, one item to a line. */
	String loadoutContents(Loadout loadout) {
		Map<String, Integer> counts = new LinkedHashMap<>();
		try {
			for (ItemStack stack : loadout.read(server.registryAccess())) if (!stack.isEmpty()) counts.merge(stack.getHoverName().getString(), stack.getCount(), Integer::sum);
		} catch (RuntimeException e) {
			return loadout.name;
		}
		if (counts.isEmpty()) return "Nothing in it";
		List<String> lines = new ArrayList<>(counts.entrySet().stream().limit(12).map(e -> (e.getValue() > 1 ? e.getValue() + " " : "") + e.getKey()).toList());
		if (counts.size() > 12) lines.add("and " + (counts.size() - 12) + " more");
		return String.join(", ", lines);
	}

	/** What each player took into their last fight, for "Same items as last round". */
	private final Map<UUID, List<ItemStack>> lastTaken = new HashMap<>();

	/** Whether "Same items as last round" can be offered to this player now. */
	boolean canTakeSame(UUID id) {
		return phase == Phase.GATHER && !voteOnly && settings.gatherMode != Settings.GatherMode.LOADOUT && lastTaken.containsKey(id) && contestants.containsKey(id);
	}

	/** For /mp sameitems: what they took last round, back in their inventory while gathering. */
	public String sameItems(ServerPlayer player) {
		Contestant c = contestants.get(player.getUUID());
		List<ItemStack> items = lastTaken.get(player.getUUID());
		if (phase != Phase.GATHER || c == null || voteOnly || settings.gatherMode == Settings.GatherMode.LOADOUT) return "You can only do that while gathering.";
		if (items == null) return "You have no last round to copy.";
		setItems(player, items.stream().map(ItemStack::copy).toList());
		enforce(player, true);
		flash(player, Component.literal("Your items from last round are back").withStyle(ChatFormatting.AQUA));
		return null;
	}

	/** One line with what someone takes into the fight, so nobody finds out at the start that they forgot the arrows. */
	private void tellTaking(ServerPlayer p) {
		Map<String, Integer> counts = new LinkedHashMap<>();
		net.minecraft.world.entity.player.Inventory inventory = p.getInventory();
		for (int i = 0; i < inventory.getContainerSize(); i++) {
			ItemStack stack = inventory.getItem(i);
			if (!stack.isEmpty()) counts.merge(stack.getHoverName().getString(), stack.getCount(), Integer::sum);
		}
		if (counts.isEmpty()) {
			p.sendSystemMessage(Component.literal("You're bringing nothing.").withStyle(ChatFormatting.YELLOW));
			return;
		}
		List<String> parts = counts.entrySet().stream().limit(10).map(e -> (e.getValue() > 1 ? e.getValue() + " " : "") + e.getKey()).toList();
		p.sendSystemMessage(Component.literal("You're bringing: ").withStyle(ChatFormatting.DARK_AQUA)
			.append(Component.literal(String.join(", ", parts) + (counts.size() > 10 ? " and " + (counts.size() - 10) + " more" : "")).withStyle(ChatFormatting.GRAY)));
	}

	private void buildMap() {
		countVotes();
		eachContestant((c, p) -> VotePage.close(p));
		contestants.values().removeIf(c -> player(c) == null);
		starts = null;
		ground = null;
		scenery = null;
		eachContestant((c, p) -> {
			p.setGameMode(GameType.ADVENTURE);
			// On the island they can keep running around until it's ready.
			if (night == null) freeze(p, true);
		});
		bar.setVisible(true);
		if (settings.map == ArenaMap.MY_WORLD) {
			still(false);
			startCountdown();
			return;
		}
		// It may have been voted for only just now.
		if (settings.time == Settings.Time.FITS) setTime(look().time());
		if (keeping) {
			keeping = false;
			if (standing.plan.equals(new Blueprints.Key(settings.map, mapRadius(), contestants.size(), settings.floors))) {
				center = standing.center;
				starts = standing.starts;
				ground = standing.ground;
				scenery = standing.scenery;
				still(true);
				replays.arenaAt(center);
				flown = true;
				startCountdown();
				return;
			}
			// Someone came or went in the very last moment, so it takes a new one after all.
			match.round--;
			UUID id = host;
			List<ItemStack> items = kit;
			reset(() -> begin(id, Settings.fromJson(chosenJson), items));
			return;
		}
		bar.setName(Mark.bar("Building the map", ""));
		builder = new MapBuilder(arenaLevel(), center, settings.map, mapRadius(), Math.max(1, contestants.size()), settings.floors, play instanceof BedWars war ? war.plan : null, plans);
		flown = false;
		air.begin(arenaLevel(), builder.center, mapRadius(), look());
		still(true);
		setPhase(Phase.BUILDING);
		tellVote();
	}

	/** Everyone has seen this map from above already, and it's on their screen. */
	private boolean flown;

	/** Looks at the map from above until it's there and drawn. On the island everyone keeps running around until it's built. */
	private void fly(Vec3 middle, Sketch map) {
		if (flyover != null || flown || Flyover.off || !settings.flyover) return;
		flyover = new Flyover(arenaLevel(), middle, mapRadius(), map, random().nextDouble() * Math.TAU);
		title(Mark.on(Component.literal(settings.map.label).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Mark.PLACE), Component.literal(settings.goal.label).withStyle(ChatFormatting.WHITE), 50);
	}

	private void tickBuilding() {
		if (night != null && night.island != null) night.catchFallers();
		if (night == null && flyover == null && builder.progress() > 0) fly(Vec3.atBottomCenterOf(builder.center), builder.sketch());
		if (!builder.tick()) {
			if (clock % 5 == 0) {
				bar.setName(Mark.bar("Building " + settings.map.label, Math.round(builder.progress() * 100) + "%"));
				bar.setProgress(builder.progress());
			}
			return;
		}
		if (night != null && night.island == null) {
			night.built(builder.center, builder.starts());
			builder = null;
			enterLobby();
			return;
		}
		center = builder.center;
		replays.arenaAt(center);
		starts = builder.starts();
		ground = builder.ground();
		scenery = builder.sketch();
		if (play instanceof BedWars war) war.built(builder.blocks());
		standing = null;
		if (night == null && ArenaMap.BUILT.contains(settings.map)) {
			standing = new Standing(new Blueprints.Key(settings.map, builder.radius, builder.players, settings.floors), arena, center, starts, ground, scenery);
			journal.mark(arenaLevel(), builder.blocks());
		}
		builder = null;
		startCountdown();
	}

	// Game Night

	/** Whether this player joins in, instead of only watching. */
	boolean plays(ServerPlayer p) {
		return !settings.spectators.contains(p.getStringUUID()) && !sittingOut.contains(p.getUUID());
	}

	WorldJournal journal() {
		return journal;
	}

	/** A whole evening: this many games, with an island in the sky in between. Gives back what went wrong, or null. */
	String startNight(ServerPlayer by, String text) {
		int games = text.matches("[0-9]{1,2}") ? Math.clamp(Integer.parseInt(text), 1, 20) : 5;
		if (night != null || phase == Phase.RESTORING || phase.running() || nextRoundIn > 0) return "A game is already going.";
		if (replays.playing()) return "A replay is on. Stop it first.";
		ServerPlayer owner = server.getPlayerList().getPlayers().stream().filter(this::mayControl).findFirst().orElse(by);
		Settings chosen = menus.startSettings().copy();
		UUID id = owner.getUUID();
		this.host = id;
		cancelMatch();
		if (journal.isActive()) reset(() -> openNight(id, chosen, games));
		else openNight(id, chosen, games);
		return null;
	}

	private void openNight(UUID id, Settings chosen, int games) {
		ServerPlayer host = server.getPlayerList().getPlayer(id);
		if (host == null) return;
		if (owner.watched() != null) owner.stopWatching();
		night = new Night(this, id, host.blockPosition(), chosen, games);
		settings = Night.quiet();
		settings.spectators.addAll(chosen.spectators);
		play = null;
		contestants.clear();
		owner.trolls.undo(null);
		for (ServerPlayer player : List.copyOf(server.getPlayerList().getPlayers())) backUp(revive(player));
		journal.begin(server);
		worldBackup = saveWorldState();
		bots.fill(chosen);
		save();
		arena = host.level().dimension();
		center = host.blockPosition();
		starts = null;
		ground = null;
		scenery = null;
		applyRules();
		trimMobs();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			resetPlayer(player);
			player.setGameMode(GameType.ADVENTURE);
			freeze(player, true);
			bar.addPlayer(player);
		}
		bar.setVisible(true);
		bar.setColor(BossEvent.BossBarColor.PURPLE);
		title(Component.literal("Game Night").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Component.literal(games + (games == 1 ? " game" : " games") + ", one crown").withStyle(ChatFormatting.GRAY), 80);
		sound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value(), 1);
		builder = new MapBuilder(arenaLevel(), night.beside(), ArenaMap.LOBBY, Night.RADIUS, 12, 1);
		still(true);
		setPhase(Phase.BUILDING);
	}

	/** Everyone comes to the island. What's left of the last game is cleared away while they choose. */
	void enterLobby() {
		BlockPos stage = center;
		int reach = play != null || starts != null ? mapRadius() + 45 : 0;
		contestants.clear();
		play = null;
		starts = null;
		ground = null;
		scenery = null;
		removeTeams();
		board.hide();
		hud.clear();
		settings = Night.quiet();
		settings.spectators.addAll(menus.startSettings().spectators);
		applyRules();
		setPhase(Phase.LOBBY);
		int i = 0;
		for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers())) enterIsland(p, i++);
		if (reach > 0) {
			List<Entity> left = new ArrayList<>();
			for (Entity e : arenaLevel().getAllEntities()) if (!(e instanceof ServerPlayer) && !night.isIsland(e.blockPosition()) && Math.abs(e.getX() - stage.getX()) < reach && Math.abs(e.getZ() - stage.getZ()) < reach && e.getY() > stage.getY() - 70) left.add(e);
			left.forEach(Entity::discard);
		}
		journal.startTidying(arenaLevel(), night::isIsland);
		night.open();
	}

	/** One player, brought to the island with empty hands and full health. */
	void enterIsland(ServerPlayer player, int i) {
		ServerPlayer p = revive(player);
		if (p.isSpectator() && p.getCamera() != p) p.setCamera(p);
		resetPlayer(p);
		p.setGameMode(GameType.ADVENTURE);
		PlayerBackup.heal(p);
		moveTo(p, night.spot(i), yawTowards(night.spot(i), Vec3.atBottomCenterOf(night.island)));
		hand(p, new ItemStack(Items.SNOWBALL, 16));
		bar.addPlayer(p);
	}

	void playNight(Settings chosen) {
		match = new Match(chosen.copy());
		matchRunning = false;
		perks.clear();
		chosenJson = chosen.toJson();
		begin(host, chosen, List.of());
	}

	/** Who came first, second and third gets stars for it. */
	private void nightResult(Optional<Object> winner) {
		boolean together = settings.goal.together();
		Map<UUID, Integer> places = new LinkedHashMap<>();
		if (together) contestants.values().forEach(c -> places.put(c.id, winner.isPresent() ? 0 : 1));
		else {
			List<Long> ranks = contestants.values().stream().map(c -> rank(c, winner)).distinct().sorted(Comparator.reverseOrder()).toList();
			contestants.values().forEach(c -> places.put(c.id, ranks.indexOf(rank(c, winner))));
		}
		night.finished(places, together, settings.teams > 0 || settings.goal.noTeams());
	}

	/** Stop on the island: the crown goes to whoever has the most stars now. Once more ends it for good. */
	private void stopNight() {
		if (phase == Phase.BUILDING || phase == Phase.LOBBY && (night.finale || night.best().isEmpty())) {
			endNight();
			return;
		}
		night.finale = true;
		if (phase == Phase.LOBBY) {
			setPhase(Phase.LOBBY);
			night.open();
		} else enterLobby();
	}

	void endNight() {
		broadcast(Component.literal("That was Game Night. Thanks for playing!").withStyle(ChatFormatting.GOLD));
		reset(this::offerWhatsNext);
	}

	void nightButtons() {
		ownerButtons(button("[Start now]", "/mp skip", "The game with the most players", true), button("[More time]", "/mp more", null, true), button("[End the night]", "/mp stop", null, false));
	}

	// Countdown

	ServerLevel arenaLevel() {
		ServerLevel level = server.getLevel(arena);
		return level != null ? level : server.overworld();
	}

	private void startCountdown() {
		startWithUs.clear();
		missed.clear();
		contestants.values().removeIf(c -> player(c) == null && missed.add(c.id));
		if (contestants.isEmpty()) {
			stop();
			return;
		}
		setPhase(Phase.COUNTDOWN);
		loadedAt = -1;
		if (settings.map != ArenaMap.MY_WORLD) fly(Vec3.atBottomCenterOf(center), scenery);
		assignTeams();
		offerBets();
		List<Contestant> order = new ArrayList<>(contestants.values());
		Collections.shuffle(order);
		// Teammates start next to each other.
		order.sort(Comparator.comparingInt(c -> c.team));
		List<Vec3> spots = starts != null ? starts : Arena.spots(arenaLevel(), center, order.size(), settings.spacing);
		Vec3 middle = Vec3.atBottomCenterOf(center);
		for (int i = 0; i < order.size(); i++) {
			Contestant c = order.get(i);
			// When you always come back, one life is all the counting there is.
			c.lives = settings.livesEach() + perks.extraLives(c.id);
			if (settings.goal.together()) c.camp = Camp.DEFENDERS;
			c.help = matchRunning && settings.underdog ? help(c) : 0;
			Vec3 own = play == null ? null : play.startAt(c);
			c.spot = own != null ? own : spots.get(i);
			// Everyone looks at the middle. In the maze that's a wall, so there they look down the corridor.
			Float looks = play == null ? null : play.looks(c.spot);
			c.yaw = looks != null ? looks : yawTowards(c.spot, middle) + (settings.map == ArenaMap.MAZE && starts != null ? 90 : 0);
			ServerPlayer player = revive(player(c));
			moveTo(player, c.spot, c.yaw);
			prepareFighter(c, player);
			// Anyone who starts with more or fewer hearts than the rest hears it, so it's no surprise mid-fight.
			int hearts = startingHearts(c);
			int usual = Math.max(1, twists.startingHearts(settings.hearts));
			if (hearts != usual && c.help == 0) player.sendSystemMessage(Component.literal("You start with " + hearts + (hearts == 1 ? " heart" : " hearts") + " this round. The others have " + usual + ".").withStyle(ChatFormatting.LIGHT_PURPLE));
			if (c.help > 0) player.sendSystemMessage(Component.literal("You're behind, so you get " + switch (settings.underdogHelp) {
				case HEARTS -> c.help + (c.help == 1 ? " extra heart" : " extra hearts");
				case SPEED -> c.help + "% more speed";
				case DAMAGE -> c.help + "% more damage";
			} + " this round").withStyle(ChatFormatting.LIGHT_PURPLE));
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (!contestants.containsKey(player.getUUID())) moveTo(player, middle.add(0, 12, 0), 0);
		}
		contested = sidesAlive().size() > 1;
		if (bracket() != null && !contested) {
			giveAway();
			return;
		}
		treasure.place();
		showBoard();
		heroes.ask();
		// A goal nobody has played here yet gets one line on how it works.
		if (settings.explainGoal && explained.add(settings.goal)) broadcast(howToPlay(settings.goal));
		if (settings.explainGoal) broadcast(Component.literal("This round: ").withStyle(ChatFormatting.DARK_AQUA).append(Component.literal(settings.summary()).withStyle(ChatFormatting.GRAY)));
		if (settings.tips) {
			int pick = random().nextInt(TIPS.size());
			lastTip = pick == lastTip ? (pick + 1) % TIPS.size() : pick;
			Component tip = Component.literal("Tip: ").withStyle(ChatFormatting.DARK_GREEN).append(Component.literal(TIPS.get(lastTip)).withStyle(ChatFormatting.DARK_GRAY));
			for (ServerPlayer p : server.getPlayerList().getPlayers()) if (prefs.on(p.getUUID(), Prefs.Pref.TIPS)) p.sendSystemMessage(tip);
		}
		bar.setName(Mark.bar((matchRunning ? match.label() : "Get ready") + ": " + settings.goal.label + (settings.map == ArenaMap.MY_WORLD ? "" : " on " + settings.map.label), ""));
		bar.setColor(BossEvent.BossBarColor.YELLOW);
		bar.setProgress(1);
	}

	/** Something for each round the best player is ahead. */
	private int help(Contestant c) {
		int best = contestants.values().stream().mapToInt(o -> match.stats(o.id, o.name).wins).max().orElse(0);
		int behind = best - match.stats(c.id, c.name).wins;
		return settings.underdogHelp == Settings.Underdog.HEARTS ? Math.min(settings.underdogMaxHearts, behind * settings.underdogHearts) : Math.min(settings.underdogMaxPercent, behind * settings.underdogPercent);
	}

	private void prepareFighter(Contestant c, ServerPlayer player) {
		setModifier(player, Attributes.MAX_HEALTH, HEARTS, (startingHearts(c) - 10) * 2, AttributeModifier.Operation.ADD_VALUE);
		setModifier(player, Attributes.ATTACK_SPEED, COOLDOWN, settings.noCooldown ? 1000 : 0, AttributeModifier.Operation.ADD_VALUE);
		setModifier(player, Attributes.ATTACK_DAMAGE, HANDICAP, settings.useDamageHandicaps ? settings.damageHandicaps.getOrDefault(c.id.toString(), 0) / 100.0 : 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		setModifier(player, Attributes.MOVEMENT_SPEED, UNDERDOG, settings.underdogHelp == Settings.Underdog.SPEED ? c.help / 100.0 : 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		setModifier(player, Attributes.ATTACK_DAMAGE, UNDERDOG, settings.underdogHelp == Settings.Underdog.DAMAGE ? c.help / 100.0 : 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		combat.prepare(player);
		twists.prepare(c, player);
		perks.prepare(c, player);
		heroes.prepare(c, player);
		MapRules.apply(player, settings.map);
		applyRole(c, player);
		c.health = player.getMaxHealth();
		PlayerBackup.heal(player);
		if (settings.reveal == Settings.Reveal.ALWAYS) reveal(player);
	}

	/** Whether this player's game has every chunk this close to the spot, sent and not waiting to be. */
	static boolean hasChunksAround(ServerPlayer player, BlockPos at, int radius) {
		if (Bots.is(player)) return true;
		int cx = at.getX() >> 4, cz = at.getZ() >> 4;
		for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) if (!hasChunk(player, cx + dx, cz + dz)) return false;
		return true;
	}

	static boolean hasChunk(ServerPlayer player, int x, int z) {
		return player.getChunkTrackingView().contains(new net.minecraft.world.level.ChunkPos(x, z))
			&& !player.connection.chunkSender.isPending(net.minecraft.world.level.ChunkPos.pack(new BlockPos(x << 4, 0, z << 4)));
	}

	private int startingHearts(Contestant c) {
		int hearts = twists.startingHearts(settings.hearts + (settings.useHandicaps ? settings.handicaps.getOrDefault(c.id.toString(), 0) : 0));
		return Math.max(1, hearts) + (settings.underdogHelp == Settings.Underdog.HEARTS ? c.help : 0);
	}

	private static void reveal(ServerPlayer player) {
		player.addEffect(new MobEffectInstance(MobEffects.GLOWING, MobEffectInstance.INFINITE_DURATION, 0, false, false));
	}

	private void tickCountdown() {
		eachContestant((c, p) -> {
			if (p.position().distanceToSqr(c.spot) > 0.3) moveTo(p, c.spot, p.getYRot());
			if (clock % 10 == 0) wideView(p, true);
		});
		// Nobody sees the map before their game has it, so the countdown waits for that, instead of
		// leaving people standing among blocks they can't see yet.
		if (loadedAt < 0) {
			boolean ready = clock >= LONGEST_LOAD || clock >= 10 && contestants.values().stream().allMatch(c -> {
				ServerPlayer p = player(c);
				return p == null || c.spot == null || hasChunksAround(p, BlockPos.containing(c.spot), 2);
			});
			if (flyover != null) {
				if (!flyover.over(ready)) return;
				flyover = null;
				loadedAt = clock - READY_TICKS + 6;
				return;
			}
			if (!ready) {
				if (clock % 10 == 0) eachContestant((c, p) -> steady(p, Hud.Line.LOADING, Component.literal("Loading the map...").withStyle(ChatFormatting.AQUA)));
				return;
			}
			// A moment more, so their game can draw what just arrived.
			loadedAt = clock + 10;
		}
		int counting = clock - loadedAt - READY_TICKS;
		if (counting < 0 || counting % 20 != 0) return;
		int number = settings.countdown - counting / 20;
		// Nobody waits any longer than it takes everyone to choose.
		if (choosingHeroes && (!heroes.undecided() || number <= 3)) {
			choosingHeroes = false;
			if (number > 4) {
				settings.countdown -= number - 4;
				number = 4;
			} else eachContestant((c, p) -> Menus.close(p));
		}
		if (number > 0) {
			// Which side you're on, right under the numbers.
			if (settings.teams > 0) eachContestant((c, p) -> {
				if (c.team >= 0) {
					long mates = contestants.values().stream().filter(o -> o != c && o.team == c.team).count();
					flash(p, Component.literal("You're on the " + teamNames.of(c.team) + (mates > 0 ? " with " + mates + (mates == 1 ? " other" : " others") : "")).withStyle(TEAM_CHAT.get(c.team), ChatFormatting.BOLD));
				}
			});
			else if (contestants.size() > 1 && !settings.goal.noTeams()) eachContestant((c, p) -> flash(p, Component.literal("You against " + (contestants.size() - 1) + (contestants.size() == 2 ? " other" : " others")
				+ (settings.usesLives() && c.lives > 1 ? ", " + c.lives + " lives each" : "")).withStyle(ChatFormatting.AQUA)));
			ChatFormatting color = number >= 3 ? ChatFormatting.GREEN : number == 2 ? ChatFormatting.YELLOW : ChatFormatting.RED;
			// The first number says where and what, under it.
			Component under = number == settings.countdown ? Component.literal(settings.goal.label + (settings.map == ArenaMap.MY_WORLD ? "" : " on " + settings.map.label)).withStyle(ChatFormatting.GRAY) : Component.empty();
			title(Mark.on(Component.literal(String.valueOf(number)).withStyle(color, ChatFormatting.BOLD), Mark.COUNT), under, 20);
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
			if (c.lives > 0) equip(c, p);
		});
		if (settings.showHealth) board.showHealth();
		String subtitle = settings.graceSeconds > 0 ? "No fighting for " + Settings.duration(settings.graceSeconds) : switch (settings.goal) {
			case LAST_STANDING -> settings.pvp ? "Last one standing wins" : "Survive!";
			case MOST_KILLS -> settings.killTarget > 0 ? "First to " + settings.killTarget + (settings.killTarget == 1 ? " kill wins" : " kills wins") : "Most kills in " + settings.fightMinutes + " min wins";
			case HILL -> "Hold the ring for " + Settings.duration(settings.hillSeconds);
			case FLAG -> "Capture " + settings.flagTarget + (settings.flagTarget == 1 ? " flag" : " flags");
			case KINGS -> "Protect your king";
			case GEMS -> "Collect " + settings.gemTarget + " emeralds";
			case ASSASSINS -> "Find your target";
			case HOT_POTATO -> "Don't hold the potato when it explodes";
			case SIEGE -> "Survive " + settings.siegeWaves + (settings.siegeWaves == 1 ? " wave" : " waves");
			case JUGGERNAUT -> "Kill the juggernaut to take over";
			case ARMS_RACE -> "Every kill gives you the next weapon";
			case INFECTION -> "Don't get caught by the infected";
			default -> play == null ? "" : play.subtitle();
		};
		twists.announce();
		if (settings.graceSeconds == 0 && !twists.title().isEmpty()) subtitle = twists.title() + "  " + subtitle;
		title(Mark.on(Component.literal("GO!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Mark.GO), Component.literal(subtitle), 30);
		sound(SoundEvents.NOTE_BLOCK_PLING.value(), 2);
		if (settings.borderMinutes > 0) {
			if (settings.borderDelay == 0) shrinkBorder(borderReach() * 2, settings.borderMinutes * 1200L);
			else holdBorder(borderReach() * 2);
		}
		hill = ground == null ? center : ground.heart();
		lastHit = 0;
		setPhase(Phase.FIGHT);
		bots.newRound();
		for (ServerPlayer p : server.getPlayerList().getPlayers()) if (!contestants.containsKey(p.getUUID()) && p.isSpectator()) offerWatching(p);
		ownerButtons(button("[Pause]", "/mp pause", null, true), button("[End the round]", "/mp stop", null, false));
		if (settings.goal == Settings.Goal.INFECTION && contested) startInfection();
		goals.start();
		if (play != null) play.start();
		events.start();
		// Whoever came back while the map was being prepared plays along after all.
		for (UUID id : List.copyOf(startWithUs)) {
			ServerPlayer p = server.getPlayerList().getPlayer(id);
			if (p != null) putIn(p);
		}
		startWithUs.clear();
	}

	/** Played along, but weren't here when the spots were given out. */
	private final Set<UUID> missed = new HashSet<>();

	/** Lost their connection before the fight and came back during the countdown. They're put in once it starts. */
	private final Set<UUID> startWithUs = new HashSet<>();

	private GameType fightMode() {
		if (play != null && play.mode() != null) return play.mode();
		return settings.building ? GameType.SURVIVAL : GameType.ADVENTURE;
	}

	/** Far enough out that nobody starts outside it. */
	private double borderReach() {
		return settings.map != ArenaMap.MY_WORLD ? mapRadius() + 4 : Math.max(Arena.radius(contestants.size(), settings.spacing) + 30, 40);
	}

	/** How far the round reaches from its middle. */
	double reach() {
		return borderReach();
	}

	private WorldBorder holdBorder(double size) {
		WorldBorder border = arenaLevel().getWorldBorder();
		border.setCenter(center.getX() + 0.5, center.getZ() + 0.5);
		border.setSize(size);
		return border;
	}

	private void shrinkBorder(double from, long ticks) {
		WorldBorder border = holdBorder(from);
		border.lerpSizeBetween(from, Math.min(from, suddenDeath ? Math.min(10, settings.borderSize) : settings.borderSize), ticks, arenaLevel().getGameTime());
	}

	/** Time is up, but nobody has won yet: outline everyone and close in fast. */
	void startSuddenDeath() {
		suddenDeath = true;
		double wide = borderReach() * 2;
		shrinkBorder(settings.borderMinutes > 0 ? Math.min(wide, arenaLevel().getWorldBorder().getSize()) : wide, settings.suddenSeconds * 10L);
		rule(GameRules.NATURAL_HEALTH_REGENERATION, false);
		eachContestant((c, p) -> {
			if (c.lives > 0) reveal(p);
		});
		title(Mark.on(Component.literal("Sudden death!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Mark.ALARM), Component.literal("No healing, and the border is closing in"), 60);
		sound(SoundEvents.NOTE_BLOCK_PLING.value(), 0.5f);
	}

	private void tickFight() {
		tickDrops();
		if (clock % 20 == 0) tickGone();
		if (clock % 20 == 0) tickWatchers();
		if (settings.heartbeat && clock % 30 == 0) eachFighter((c, p) -> {
			if (p.isAlive() && p.getHealth() <= 6 && prefs.on(c.id, Prefs.Pref.HEARTBEAT) && !QUIET.contains(c.id)) p.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.WARDEN_HEARTBEAT), net.minecraft.sounds.SoundSource.PLAYERS, p.getX(), p.getY(), p.getZ(), 0.8f, 1, p.getRandom().nextLong()));
		});
		if (clock % 5 == 0) {
			eachContestant((c, p) -> {
				if (c.camp != Camp.INFECTED && (play == null || !settings.goal.ownGear()) && !pit.has(c.id)) enforce(p, false);
			});
		}
		bringBack();
		pit.tick();
		graves.tick();
		eachFighter((c, p) -> {
			if (prefs.on(c.id, Prefs.Pref.REFILL)) refill.tick(p);
		});
		if (starts != null) {
			eachContestant((c, p) -> {
				if (fighting(c, p) && p.getY() < center.getY() - deathDepth) {
					p.hurtServer(p.level(), p.damageSources().fellOutOfWorld(), Float.MAX_VALUE);
				}
			});
		}
		eachContestant((c, p) -> c.health = p.getHealth() + p.getAbsorptionAmount());
		// After coming back, how long nothing can hurt them.
		if (settings.safeTimer && clock % 10 == 0) eachFighter((c, p) -> {
			int left = c.safeUntil - clock;
			if (left > 0 && p.isAlive()) steady(p, Hud.Line.SAFE, Component.literal("Safe for " + (left + 19) / 20 + "s").withStyle(ChatFormatting.GREEN));
		});
		if (settings.warnings && clock % 20 == 0) eachFighter((c, p) -> {
			if (p.isAlive() && prefs.on(c.id, Prefs.Pref.TIPS)) warn(p);
		});
		if (settings.autoArmor && clock % 20 == 10) eachFighter((c, p) -> {
			if (p.isAlive() && !Goals.isPartOfGoal(p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD))) putOnArmor(p);
		});
		tickReveal();
		pace.part("twists");
		combat.tick();
		twists.tick();
		perks.tick();
		heroes.tick();
		if (phase != Phase.FIGHT) return;
		events.tick();
		if (phase != Phase.FIGHT) return;
		if (settings.tracker && clock % 20 == 0) tickTrackers();
		if (settings.borderMinutes > 0 && settings.borderDelay > 0 && clock == settings.borderDelay * 1200 && !suddenDeath) {
			shrinkBorder(borderReach() * 2, settings.borderMinutes * 1200L);
			title(Component.empty(), Component.literal("The border is closing in!").withStyle(ChatFormatting.RED), 40);
		}
		if (settings.waveMinutes > 0 && settings.hostileMobs && !settings.goal.together() && clock % (settings.waveMinutes * 1200) == 200) goals.spawnWave();
		// A heads-up before things happen, so nobody is caught by surprise.
		if (settings.headsUp) {
			if (settings.borderMinutes > 0 && settings.borderDelay > 0 && !suddenDeath && clock == settings.borderDelay * 1200 - 600) headsUp("The border closes in 30 seconds");
			if (settings.waveMinutes > 0 && settings.hostileMobs && !settings.goal.together() && clock > 0 && clock % (settings.waveMinutes * 1200) == 0) headsUp("Monsters are coming in 10 seconds");
			if (settings.supplyMinutes > 0 && phase == Phase.FIGHT && clock % (settings.supplyMinutes * 1200) == settings.supplyMinutes * 1200 - 200) headsUp("Supply drop in 10 seconds");
			int timeLimit = settings.fightMinutes * 1200;
			if (timeLimit >= 2400 && !suddenDeath && (clock == timeLimit - 1200 || clock == timeLimit - 600)) headsUp(clock == timeLimit - 1200 ? "1 minute left" : "30 seconds left");
		}
		int last = settings.fightMinutes * 1200 - 600;
		if (last >= 600 && !suddenDeath && clock == last || suddenDeath && clock == settings.fightMinutes * 1200 + 20) {
			tunes.showdown();
		}
		if (settings.pointTheWay && clock % 100 == 0) pointTheWay();
		// Most kills and arms race: where you stand next to whoever leads.
		if ((settings.goal == Settings.Goal.MOST_KILLS || settings.goal == Settings.Goal.ARMS_RACE) && clock % 40 == 25 && settings.teams == 0) {
			boolean race = settings.goal == Settings.Goal.ARMS_RACE;
			Contestant lead = contestants.values().stream().max(Comparator.comparingInt((Contestant o) -> race ? o.level : o.kills)).orElse(null);
			eachFighter((c, p) -> {
				if (lead == null) return;
				int mine = race ? c.level + 1 : c.kills, top = race ? lead.level + 1 : lead.kills;
				String what = race ? "Weapon " + mine + " of " + ladder.size() : mine + (mine == 1 ? " kill" : " kills");
				String rest = lead == c || mine >= top ? ", you lead" : ", " + lead.name + " leads with " + (race ? "weapon " + top : top + (top == 1 ? " kill" : " kills"));
				steady(p, Component.literal(what).withStyle(ChatFormatting.GOLD).append(Component.literal(rest).withStyle(ChatFormatting.GRAY)));
			});
		}
		// Siege: how many monsters are still around.
		if (settings.goal == Settings.Goal.SIEGE && clock % 40 == 25) {
			int left = goals.monstersLeft();
			if (left > 0) eachFighter((c, p) -> steady(p, Component.literal("Wave " + goals.wave + ": " + left + (left == 1 ? " monster left" : " monsters left")).withStyle(ChatFormatting.RED)));
		}
		// Infection: the infected see the nearest survivor, and survivors the nearest infected.
		if (settings.goal == Settings.Goal.INFECTION && clock % 20 == 15) eachFighter((c, p) -> {
			ServerPlayer nearest = null;
			for (Contestant o : fighters()) {
				ServerPlayer op = player(o);
				if (op == null || o.camp == c.camp || op.level() != p.level()) continue;
				if (nearest == null || op.distanceToSqr(p) < nearest.distanceToSqr(p)) nearest = op;
			}
			if (nearest == null) return;
			boolean hunting = c.camp == Camp.INFECTED;
			steady(p, Component.literal((hunting ? "Nearest survivor: " : "Nearest infected: ") + Math.round(nearest.distanceTo(p)) + " blocks " + direction(p.position(), nearest.position())).withStyle(hunting ? ChatFormatting.DARK_GREEN : ChatFormatting.RED));
		});
		pace.part("goal");
		if (settings.goal == Settings.Goal.HILL) tickHill();
		if (settings.goal == Settings.Goal.JUGGERNAUT) tickJuggernaut();
		if (settings.goal == Settings.Goal.ARMS_RACE) tickArmsRace();
		goals.tick();
		if (phase == Phase.FIGHT) recaps.tickFight();
		if (play != null && phase == Phase.FIGHT) play.tick();
		pace.part("round");
		if (settings.bounty && settings.bountyOutline && clock % 20 == 0) eachFighter((c, p) -> {
			if (c.streak >= settings.bountyStreak) p.addEffect(new MobEffectInstance(MobEffects.GLOWING, 30, 0, false, false));
		});
		if (phase == Phase.FIGHT && pendingWinner.isPresent()) finish(pendingWinner);
		if (settings.tabInfo && clock % 20 == 0) {
			int timeLimit = settings.fightMinutes * 1200 + (suddenDeath ? settings.suddenSeconds * 20 : 0);
			showTabInfo(timeLimit > 0 ? clockText(Math.max(0, timeLimit - clock)) + " left" : clockText(clock) + " played");
		}
		if (phase != Phase.FIGHT) return;
		if (settings.supplyMinutes > 0 && clock % (settings.supplyMinutes * 1200) == 0) dropSupplies();
		treasure.tick(clock);
		if (settings.boardNext && settings.scoreboard && clock % 20 == 0 && (nextShown || next() != null)) showBoard();
		tickAutoWatch();
		int limit = settings.fightMinutes * 1200 + (suddenDeath ? settings.suddenSeconds * 20 : 0);
		int left = limit - clock;
		int grace = settings.graceSeconds * 20 - clock;
		if (grace == 0 && settings.graceSeconds > 0) {
			title(Component.literal("Fight!").withStyle(ChatFormatting.RED), Component.literal("You can hurt each other now"), 30);
			sound(SoundEvents.NOTE_BLOCK_PLING.value(), 2);
		}
		// While nobody can be hurt yet, everyone sees how long that lasts.
		if (grace > 0 && clock % 20 == 0) eachFighter((c, p) -> steady(p, Hud.Line.GRACE, Component.literal("Fighting starts in " + (grace + 19) / 20 + "s").withStyle(grace <= 100 ? ChatFormatting.YELLOW : ChatFormatting.GREEN)));
		if (grace > 0 && grace <= 60 && grace % 20 == 0) sound(SoundEvents.NOTE_BLOCK_HAT.value(), 1.4f);
		if (clock % 10 == 0) {
			long alive = contestants.values().stream().filter(c -> c.lives > 0).count();
			String text = switch (settings.goal) {
				case MOST_KILLS -> settings.killTarget > 0 ? "First to " + settings.killTarget + (settings.killTarget == 1 ? " kill" : " kills") : "Most kills wins";
				case HILL -> leaderText("Hold the ring");
				case JUGGERNAUT -> leaderText("Kill the juggernaut");
				case ARMS_RACE -> contestants.values().stream().max(Comparator.comparingInt(c -> c.level)).filter(c -> c.level > 0)
					.map(c -> c.name + " leads: weapon " + (c.level + 1) + " of " + ladder.size()).orElse("Get a kill for your next weapon");
				case FLAG, KINGS, GEMS, ASSASSINS, HOT_POTATO, SIEGE -> goals.barText();
				case INFECTION -> {
					long survivors = contestants.values().stream().filter(c -> c.lives > 0 && c.camp == Camp.SURVIVORS).count();
					yield survivors + (survivors == 1 ? " survivor left" : " survivors left");
				}
				default -> play != null ? play.barText() : suddenDeath ? "Sudden death" : alive + (alive == 1 ? " player left" : " players left");
			};
			// Until anyone can be hurt, that's all that matters.
			bar.setName(grace > 0 ? Mark.bar("Fighting starts in", clockText(grace)) : Mark.bar(text, limit > 0 ? clockText(left) : ""));
			bar.setColor(BossEvent.BossBarColor.RED);
			bar.setProgress(play != null && play.progress() >= 0 ? play.progress() : limit > 0 ? Math.clamp((float) left / limit, 0f, 1f) : settings.goal == Settings.Goal.HOT_POTATO ? goals.potatoProgress() : settings.goal.counted() ? Math.clamp((float) held.values().stream().mapToInt(i -> i).max().orElse(0) / settings.target(), 0f, 1f)
				: contestants.isEmpty() ? 0 : (float) alive / contestants.size());
		}
		// The last ten seconds tick, so nobody is surprised by the end.
		if (phase == Phase.FIGHT && !paused && limit > 0 && left > 0 && left <= 200 && left % 20 == 0) {
			int seconds = left / 20;
			sound(SoundEvents.NOTE_BLOCK_HAT.value(), 0.8f + (10 - seconds) * 0.08f);
			eachFighter((c, p) -> flash(p, Component.literal(seconds + (seconds == 1 ? " second left" : " seconds left")).withStyle(seconds <= 3 ? ChatFormatting.RED : ChatFormatting.YELLOW)));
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
				int every = settings.flashSeconds * 20;
				int flash = clock % every;
				if (clock >= every && flash < settings.flashCount * 20 && flash % 20 == 0) {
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
	BlockPos hill() {
		return hill == null ? center : hill;
	}

	UUID juggernaut() {
		return juggernaut;
	}

	private int lead(Contestant c) {
		return (matchRunning ? match.score(match.byTeam() && c.team >= 0 ? c.team : c.id) * 1000 : 0) + c.kills;
	}

	private void tickHill() {
		ServerLevel level = arenaLevel();
		double reach = settings.hillRadius + 0.5;
		if (settings.hillMoveSeconds > 0 && clock > 0 && clock % (settings.hillMoveSeconds * 20) == 0) {
			hill = supplySpot(level);
			title(Component.empty(), Component.literal("The ring moved!").withStyle(ChatFormatting.AQUA), 40);
			broadcast(Component.literal("The ring is at " + hill.getX() + ", " + hill.getY() + ", " + hill.getZ()).withStyle(ChatFormatting.AQUA));
			sound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.2f);
		}
		if (clock % 10 == 0) {
			if (settings.hillMoveSeconds > 0) level.sendParticles(ParticleTypes.END_ROD, hill.getX() + 0.5, hill.getY() + 8, hill.getZ() + 0.5, 20, 0.05, 4, 0.05, 0);
			int dots = Math.max(24, settings.hillRadius * 6);
			for (int i = 0; i < dots; i++) {
				double x = hill.getX() + 0.5 + Math.cos(Math.TAU * i / dots) * reach, z = hill.getZ() + 0.5 + Math.sin(Math.TAU * i / dots) * reach;
				BlockPos column = BlockPos.containing(x, hill.getY(), z);
				double y = surface(level, column).getY();
				level.sendParticles(ParticleTypes.HAPPY_VILLAGER, x, y + 0.3, z, 1, 0, 0.1, 0, 0);
			}
		}
		if (clock % 20 != 0 || clock < settings.graceSeconds * 20) return;
		Set<Object> there = new HashSet<>();
		eachContestant((c, p) -> {
			double dx = p.getX() - hill.getX() - 0.5, dz = p.getZ() - hill.getZ() - 0.5;
			if (fighting(c, p) && dx * dx + dz * dz <= reach * reach && Math.abs(p.getY() - hill.getY()) < 10) there.add(side(c));
		});
		// Everyone knows where the ring is, and how their side is doing on it.
		Vec3 ring = Vec3.atBottomCenterOf(hill);
		eachFighter((c, p) -> {
			double dx = p.getX() - ring.x, dz = p.getZ() - ring.z;
			boolean on = dx * dx + dz * dz <= reach * reach && Math.abs(p.getY() - hill.getY()) < 10;
			int mine = held.getOrDefault(side(c), 0);
			Component text = on ? Component.literal(there.size() > 1 ? "Push them off the ring!" : "On the ring: " + Math.min(mine + 1, settings.target()) + " of " + settings.target() + "s").withStyle(there.size() > 1 ? ChatFormatting.RED : ChatFormatting.GREEN)
				: Component.literal("The ring is " + Math.round(Math.sqrt(dx * dx + dz * dz)) + " blocks " + direction(p.position(), ring) + ", you have " + mine + " of " + settings.target() + "s").withStyle(ChatFormatting.AQUA);
			steady(p, text);
		});
		if (there.size() != 1) return;
		if (score(there.iterator().next(), 1)) finish(pendingWinner);
	}

	/** Counts something towards winning. True when that was enough; the round then ends this tick. */
	boolean score(Object side, int amount) {
		int now = held.merge(side, amount, Integer::sum);
		showBoard();
		if (now < settings.target()) return false;
		pendingWinner = Optional.of(side);
		return true;
	}

	boolean score(Contestant c, int amount) {
		return score(c.side(), amount);
	}

	String leaderText(String nobody) {
		return held.entrySet().stream().filter(e -> e.getValue() > 0).max(Map.Entry.comparingByValue())
			.map(e -> leads(e.getKey()) + ": " + e.getValue() + " of " + settings.target() + (settings.goal.timed() ? " seconds" : "")).orElse(nobody);
	}

	/** In the round and on their feet, not watching until they come back. */
	static boolean fighting(Contestant c, ServerPlayer p) {
		return c.in() && p.isAlive();
	}

	void eachFighter(ForContestant action) {
		eachContestant((c, p) -> {
			if (fighting(c, p)) action.run(c, p);
		});
	}

	List<Contestant> fighters() {
		List<Contestant> fighters = new ArrayList<>();
		eachFighter((c, p) -> fighters.add(c));
		return fighters;
	}

	private void enforce(ServerPlayer player, boolean gathering) {
		if (owner.hasGear(player)) return;
		String taken = itemRules.enforce(player, gathering);
		if (taken != null) flash(player, Component.literal(taken).withStyle(ChatFormatting.RED));
	}

	static void hand(ServerPlayer player, ItemStack item) {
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
				if (settings.goal == Settings.Goal.ASSASSINS && !o.id.equals(c.target)) continue;
				if (!side(o).equals(side(c)) && enemy.level() == p.level() && (nearest == null || enemy.distanceToSqr(p) < nearest.distanceToSqr(p))) nearest = enemy;
			}
			LodestoneTracker target = new LodestoneTracker(Optional.ofNullable(nearest).map(n -> GlobalPos.of(n.level().dimension(), n.blockPosition())), false);
			for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
				ItemStack stack = p.getInventory().getItem(i);
				if (isTracker(stack)) stack.set(DataComponents.LODESTONE_TRACKER, target);
			}
			if (nearest != null && (isTracker(p.getMainHandItem()) || isTracker(p.getOffhandItem()))) {
				steady(p, Hud.Line.TRACKER, Component.literal(nearest.getPlainTextName() + ": " + Math.round(nearest.distanceTo(p)) + " blocks away"));
			}
		});
	}

	// Juggernaut

	/** Changes that come with being the juggernaut or infected. */
	void applyRole(Contestant c, ServerPlayer player) {
		boolean big = c.id.equals(juggernaut);
		setModifier(player, Attributes.MAX_HEALTH, ROLE, big ? settings.juggernautHearts * 2 : c.king ? settings.kingHearts * 2 : 0, AttributeModifier.Operation.ADD_VALUE);
		setModifier(player, Attributes.ATTACK_DAMAGE, ROLE, big ? settings.juggernautDamage / 100.0 : 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		setModifier(player, Attributes.SCALE, ROLE, big ? settings.juggernautSize / 100.0 : 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		setModifier(player, Attributes.MOVEMENT_SPEED, ROLE, c.camp == Camp.INFECTED ? settings.infectedSpeed / 100.0 : 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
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
		ServerPlayer jug = player(c);
		eachFighter((o, p) -> {
			if (o == c) steady(p, Component.literal("You're the juggernaut: " + held.getOrDefault(side(c), 0) + " of " + settings.target() + "s").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
			else if (p.level() == jug.level()) steady(p, Component.literal("Juggernaut " + c.name + " is " + Math.round(p.distanceTo(jug)) + " blocks " + direction(p.position(), jug.position())).withStyle(ChatFormatting.RED));
		});
		if (clock < settings.graceSeconds * 20) return;
		score(c, 1);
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
		List<Item> armor = switch (settings.armsArmor) {
			case NONE -> List.of();
			case LEATHER -> List.of(Items.LEATHER_BOOTS, Items.LEATHER_LEGGINGS, Items.LEATHER_CHESTPLATE, Items.LEATHER_HELMET);
			case CHAIN -> List.of(Items.CHAINMAIL_BOOTS, Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_CHESTPLATE, Items.CHAINMAIL_HELMET);
			case IRON -> List.of(Items.IRON_BOOTS, Items.IRON_LEGGINGS, Items.IRON_CHESTPLATE, Items.IRON_HELMET);
			case DIAMOND -> List.of(Items.DIAMOND_BOOTS, Items.DIAMOND_LEGGINGS, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_HELMET);
		};
		for (int i = 0; i < armor.size(); i++) items.set(Loadout.FIRST_ARMOR + i, new ItemStack(armor.get(i)));
		setItems(player, items);
		giveTracker(player);
	}

	private void tickArmsRace() {
		if (clock % 20 != 0) return;
		eachContestant((c, p) -> {
			Item item = ladder.get(Math.min(c.level, ladder.size() - 1));
			boolean shoots = item == Items.BOW || item == Items.CROSSBOW;
			boolean armed = p.getInventory().hasAnyMatching(s -> s.is(item)) || p.containerMenu.getCarried().is(item);
			if (fighting(c, p) && (!armed || shoots && !p.getInventory().hasAnyMatching(s -> s.is(Items.ARROW)))) giveWeapon(c, p);
		});
	}

	// Infection

	/** Sides that belong to the goal, such as hiders and seekers. */
	void camps(List<Camp> camps) {
		Scoreboard scoreboard = server.getScoreboard();
		for (Camp camp : camps) {
			PlayerTeam team = scoreboard.getPlayerTeam(campTeam(camp));
			if (team == null) team = scoreboard.addPlayerTeam(campTeam(camp));
			team.setDisplayName(Component.literal(camp.label));
			team.setColor(Optional.of(camp.hunts ? TeamColor.RED : TeamColor.GREEN));
			team.setAllowFriendlyFire(false);
			// A hider's name over a block would give them away, to their friends as well.
			if (camp == Camp.HIDERS) {
				team.setNameTagVisibility(net.minecraft.world.scores.Team.Visibility.NEVER);
				team.setSeeFriendlyInvisibles(false);
			}
		}
	}

	/** Puts someone on one of the goal's sides. When sides are secret, everyone looks the same and shows no name. */
	void join(Contestant c, Camp camp) {
		c.camp = camp;
		Scoreboard scoreboard = server.getScoreboard();
		String id = play != null && play.secret() ? TEAM_PREFIX + "secret" : campTeam(camp);
		PlayerTeam team = scoreboard.getPlayerTeam(id);
		if (team == null) {
			team = scoreboard.addPlayerTeam(id);
			team.setNameTagVisibility(net.minecraft.world.scores.Team.Visibility.NEVER);
			team.setAllowFriendlyFire(true);
		}
		scoreboard.addPlayerToTeam(c.name, team);
	}

	private void startInfection() {
		Scoreboard scoreboard = server.getScoreboard();
		camps(List.of(Camp.SURVIVORS, Camp.INFECTED));
		List<Contestant> order = new ArrayList<>(contestants.values());
		Collections.shuffle(order);
		int first = settings.firstInfected == 0 ? Math.max(1, order.size() / 5) : Math.min(settings.firstInfected, order.size() - 1);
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
		if (player != null) player.sendSystemMessage(Component.literal("You're infected. Catch the survivors!").withStyle(ChatFormatting.YELLOW));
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
		return c.side();
	}

	/** A round is won by a side, or by one infected player who held out the longest. */
	private static boolean won(Contestant c, Optional<Object> winner) {
		return winner.isPresent() && (winner.get().equals(side(c)) || winner.get().equals(c.id));
	}

	/** " wins!" for one, " win!" for more. */
	private String wins(Object side) {
		return many(side) ? " win!" : " wins!";
	}

	/** Whether a side's name stands for more than one, such as the Red Rascals. */
	boolean many(Object side) {
		return side instanceof Camp camp ? camp != Camp.MURDERERS : side instanceof Integer team && teamNames.named(team);
	}

	/** Such as "Red Rascals lead". */
	String leads(Object side) {
		return sideName(side) + (many(side) ? " lead" : " leads");
	}

	/** The winner's name, with the title they chose for themselves. */
	private String winnerName(Object side) {
		return side instanceof UUID id && contestants.containsKey(id) ? wardrobe.full(id, contestants.get(id).name) : sideName(side);
	}

	String sideName(Object side) {
		if (side instanceof Camp camp) return camp.label;
		return side instanceof Integer team ? teamNames.of(team) : contestants.get(side).name;
	}

	/** What teams are called this time. */
	final TeamNames teamNames = new TeamNames();

	/** For /mp teamname: what the team someone is on is called from now on. On its own it's another one from the list. */
	String nameTeam(ServerPlayer player, String typed) {
		Contestant c = contestants.get(player.getUUID());
		if (c == null || c.team < 0 || settings.teams == 0) return "You're not on a team right now.";
		if (!teamNames.named(c.team)) return "You can't name teams in this game.";
		String name = typed.isBlank() ? teamNames.another(c.team, random()) : TeamNames.clean(typed, c.team);
		if (name == null) return "That name doesn't work. Try another.";
		teamNames.choose(c.team, name);
		PlayerTeam team = server.getScoreboard().getPlayerTeam(teamId(c.team));
		if (team != null) team.setDisplayName(Component.literal(teamNames.of(c.team)));
		broadcast(Component.literal(player.getPlainTextName() + "'s team is called the ").withStyle(ChatFormatting.GRAY).append(Component.literal(teamNames.of(c.team)).withStyle(TEAM_CHAT.get(c.team), ChatFormatting.BOLD)).append(Component.literal(" now")));
		sound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.3f);
		showBoard();
		return null;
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
		if (play != null && play.decides()) return;
		Set<Object> alive = sidesAlive();
		if (alive.size() <= 1 && pit.undecided(alive)) return;
		if (alive.isEmpty()) finish(Optional.empty());
		// Playing alone is practice, so it only ends when that player dies.
		else if (contested && alive.size() == 1) finish(Optional.of(alive.iterator().next()));
	}

	/** What the round is about, or most lives and then most health. */
	private Optional<Object> timeUpWinner() {
		if (play != null && play.timeUp() != null) return play.timeUp();
		Map<Object, Float> scores = new HashMap<>();
		for (Contestant c : contestants.values()) {
			ServerPlayer p = player(c);
			if (c.lives <= 0 || p == null) continue;
			switch (settings.goal) {
				case MOST_KILLS -> scores.merge(side(c), (float) c.kills, Float::sum);
				case ARMS_RACE -> scores.merge(side(c), (float) c.level, Float::max);
				case INFECTION -> {
					if (c.camp == Camp.SURVIVORS) scores.put(side(c), 1f);
				}
				default -> {
					if (settings.goal.counted()) scores.put(side(c), (float) held.getOrDefault(side(c), 0));
					else scores.merge(side(c), c.lives * 10_000f + p.getHealth() + p.getAbsorptionAmount(), Float::sum);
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
		Long own = play == null ? null : play.rank(c);
		if (own != null) return own;
		if (settings.goal == Settings.Goal.INFECTION) return c.infectedAt < 0 ? 1_000_000_000L : c.infectedAt;
		long best = 0;
		for (Contestant mate : contestants.values()) {
			if (!side(mate).equals(side(c))) continue;
			switch (settings.goal) {
				case MOST_KILLS -> best += mate.kills;
				case ARMS_RACE -> best = Math.max(best, mate.level);
				case INFECTION -> {
				}
				default -> best = settings.goal.counted() ? held.getOrDefault(side(c), 0) : Math.max(best, mate.outAt < 0 ? 1_000_000_000L + mate.lives : mate.outAt);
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
			supplyChest = settings.supplyAnywhere ? supplySpot(level) : middle(level);
			level.setBlockAndUpdate(supplyChest, Blocks.CHEST.defaultBlockState());
		}
		if (!(level.getBlockEntity(supplyChest) instanceof ChestBlockEntity chest)) return;
		chest.clearContent();
		int slot = supplies.size() > 6 ? 0 : 1;
		for (ItemStack stack : supplies) {
			chest.setItem(slot, stack);
			slot = supplies.size() > 6 ? slot + 1 : slot + 4;
		}
		level.sendParticles(ParticleTypes.END_ROD, supplyChest.getX() + 0.5, supplyChest.getY() + 8, supplyChest.getZ() + 0.5, 150, 0.1, 5, 0.1, 0);
		BlockPos at = supplyChest;
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			String where = p.level() == level ? "  " + Math.round(Math.sqrt(p.distanceToSqr(Vec3.atCenterOf(at)))) + " blocks " + direction(p.position(), Vec3.atCenterOf(at)) : "";
			p.sendSystemMessage(Component.literal(settings.supplyAnywhere ? "Supply drop!" : "Supply drop in the middle!").withStyle(ChatFormatting.AQUA)
				.append(Component.literal(where + "  (" + at.getX() + ", " + at.getY() + ", " + at.getZ() + ")").withStyle(ChatFormatting.GRAY)));
		}
		sound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.5f);
	}

	/** Which way something is, the way a map says it: north, south-east and so on. */
	static String direction(Vec3 from, Vec3 to) {
		double dx = to.x - from.x, dz = to.z - from.z;
		if (dx * dx + dz * dz < 9) return "right here";
		String[] names = {"south", "south-west", "west", "north-west", "north", "north-east", "east", "south-east"};
		double angle = Math.toDegrees(Math.atan2(-dx, dz));
		int i = (int) Math.floorMod(Math.round(angle / 45), 8);
		return names[i];
	}

	/** What the game itself shows of watchers is gone while they watch, and back the moment they play. */
	private void tickUnseen() {
		if (server.getTickCount() % 4 != 0) return;
		Set<UUID> now = new HashSet<>();
		List<ServerPlayer> players = server.getPlayerList().getPlayers();
		if (phase != Phase.IDLE || replaying()) for (ServerPlayer p : players) if (p.isSpectator()) now.add(p.getUUID());
		if (now.equals(unseen)) return;
		Set<UUID> before = unseen;
		unseen = now;
		// The game only looks at who sees whom when somebody moves.
		for (ServerPlayer p : players) if (before.contains(p.getUUID()) != now.contains(p.getUUID())) p.level().getChunkSource().move(p);
	}

	/** Whether this player is watching, so the game shouldn't show them by itself. */
	boolean unseen(ServerPlayer p) {
		return p.isSpectator() && unseen.contains(p.getUUID());
	}

	/** Somewhere random with solid ground, inside the border. */
	BlockPos supplySpot(ServerLevel level) {
		RandomSource random = level.getRandom();
		double reach = Math.min(borderReach() - 8, level.getWorldBorder().getSize() / 2 - 2);
		if (ground != null) {
			BlockPos at = ground.random(level, random, reach);
			return at == null ? ground.middle(level) : at;
		}
		for (int attempt = 0; attempt < 40 && !level.dimensionType().hasCeiling(); attempt++) {
			double angle = random.nextDouble() * Math.TAU, away = Math.sqrt(random.nextDouble()) * reach;
			BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, center.offset((int) (Math.cos(angle) * away), 0, (int) (Math.sin(angle) * away)));
			boolean onMap = starts == null || Math.abs(at.getY() - center.getY()) < 12;
			if (onMap && level.getBlockState(at.below()).isSolidRender() && level.getBlockState(at).isAir()) return at;
		}
		return middle(level);
	}

	/** The first open air above whatever people walk on at a spot. */
	BlockPos surface(ServerLevel level, BlockPos column) {
		return ground != null ? ground.at(column) : Ground.highest(level, column);
	}

	/** A free spot to stand in the middle of it all. */
	BlockPos middle(ServerLevel level) {
		return ground != null ? ground.middle(level) : Ground.highest(level, center);
	}

	/** The same, with room for something big. */
	BlockPos clearing(ServerLevel level, int size, int high) {
		return ground != null ? ground.clearing(level, size, high) : Ground.highest(level, center);
	}

	private Object matchKey(Contestant c) {
		return match.byTeam() && c.team >= 0 ? c.team : c.id;
	}

	/** One line for a player: their name on the left, what counts on the right. */
	private Board.Row boardRow(Contestant c, int order, String place) {
		boolean out = phase == Phase.FIGHT && c.lives <= 0;
		if (secret()) return new Board.Row(c.name, order, Component.literal(c.name).withStyle(out ? ChatFormatting.DARK_GRAY : ChatFormatting.WHITE), Component.literal(out ? "dead" : "alive").withStyle(out ? ChatFormatting.DARK_GRAY : ChatFormatting.GREEN));
		MutableComponent name = Component.literal(place + c.name);
		name.withStyle(out ? ChatFormatting.DARK_GRAY : c.camp != null ? c.camp.color() : c.id.equals(juggernaut) ? ChatFormatting.GOLD : c.team >= 0 ? TEAM_CHAT.get(c.team) : ChatFormatting.WHITE);
		MutableComponent value = Component.empty();
		if (phase == Phase.GATHER && c.ready) value.append(Component.literal("ready ").withStyle(ChatFormatting.GREEN));
		if (!match.single() && !match.byTeam()) value.append(Component.literal(match.score(matchKey(c)) + "\u2605 ").withStyle(ChatFormatting.YELLOW));
		if (out) {
			value.append(Component.literal("out ").withStyle(ChatFormatting.DARK_GRAY));
		} else {
			if (settings.livesEach() > 1 && phase != Phase.GATHER) value.append(Component.literal(c.lives + "\u2764 ").withStyle(ChatFormatting.RED));
			if (settings.goal == Settings.Goal.ARMS_RACE && phase == Phase.FIGHT) value.append(Component.literal(Math.min(c.level + 1, ladder.size()) + "/" + ladder.size() + " ").withStyle(ChatFormatting.GREEN));
			if (c.king) value.append(Component.literal("\u265A ").withStyle(ChatFormatting.GOLD));
			if (c.streak >= 3 && settings.boardStreaks) value.append(Component.literal(c.streak + "\u26A1 ").withStyle(ChatFormatting.GOLD));
		}
		if (play != null && phase == Phase.FIGHT && !play.mark(c).isEmpty()) value.append(Component.literal(play.mark(c) + " ").withStyle(ChatFormatting.GREEN));
		// On a team, the team's line already counts the goal.
		else if (settings.goal.counted() && c.team < 0 && c.camp == null) value.append(Component.literal(held.getOrDefault(side(c), 0) + goalMark()).withStyle(ChatFormatting.GREEN));
		value.append(Component.literal(c.kills + "\u2694").withStyle(ChatFormatting.GRAY));
		if (settings.boardDeaths) value.append(Component.literal(" " + c.deaths + "\u2620").withStyle(ChatFormatting.DARK_GRAY));
		return new Board.Row(c.name, order, name, value);
	}

	/** Something that's about to happen in the fight, and how many ticks from now. */
	record Coming(String what, int in) {
	}

	/** The scoreboard has a line about it now, so it also has to go again. */
	private boolean nextShown;

	/** What happens next, or null when nothing is planned. */
	Coming next() {
		if (phase != Phase.FIGHT) return null;
		List<Coming> all = new ArrayList<>();
		if (settings.borderMinutes > 0 && settings.borderDelay > 0 && !suddenDeath) all.add(new Coming("Border closes", settings.borderDelay * 1200 - clock));
		if (settings.supplyMinutes > 0) all.add(new Coming("Supply drop", settings.supplyMinutes * 1200 - clock % (settings.supplyMinutes * 1200)));
		if (settings.waveMinutes > 0 && settings.hostileMobs && !settings.goal.together()) all.add(new Coming("Monsters", settings.waveMinutes * 1200 - Math.floorMod(clock - 200, settings.waveMinutes * 1200)));
		if (settings.goal == Settings.Goal.LAST_STANDING && settings.suddenDeath && contested && !suddenDeath && settings.fightMinutes > 0) all.add(new Coming("Sudden death", settings.fightMinutes * 1200 - clock));
		all.add(new Coming("Chests refill", treasure.refillIn(clock)));
		return all.stream().filter(n -> n.in > 0).min(Comparator.comparingInt(Coming::in)).orElse(null);
	}

	private String goalMark() {
		return settings.goal.timed() ? "s " : settings.goal == Settings.Goal.FLAG ? "\u2691 " : settings.goal == Settings.Goal.GEMS ? "\u25C6 " : "\u25CE ";
	}

	/**
	 * The list at the side of everyone's screen. Players are in the order they stand, best first. In a round with
	 * sides each side gets a line with its total, its players under it, and when that's too many lines for the
	 * screen, only the sides and their best players.
	 */
	void showBoard() {
		if (!settings.scoreboard) return;
		List<Board.Row> own = play == null || phase != Phase.FIGHT ? null : play.board();
		if (own != null) {
			board.show(Component.literal(match.single() ? settings.goal.label.toUpperCase(java.util.Locale.ROOT) : match.label()).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD), own);
			return;
		}
		List<Contestant> all = new ArrayList<>(contestants.values());
		Comparator<Contestant> best = Comparator.comparingInt((Contestant c) -> match.single() ? 0 : match.score(matchKey(c)))
			.thenComparingLong(c -> rank(c, Optional.empty())).thenComparingInt(c -> phase == Phase.FIGHT && c.lives <= 0 ? 0 : 1)
			.thenComparingInt(c -> c.kills).thenComparingInt(c -> -c.deaths).reversed();
		// Who's doing well would say who is who.
		if (secret()) best = Comparator.comparing((Contestant c) -> c.lives <= 0).thenComparing(c -> c.name);
		all.sort(best);
		List<Board.Row> rows = new ArrayList<>();
		// The sidebar sorts by number, highest on top, and shows 15 lines.
		int order = 1000;
		Map<Object, List<Contestant>> sides = new LinkedHashMap<>();
		boolean grouped = !secret() && all.stream().anyMatch(c -> c.team >= 0 || c.camp != null) && all.stream().map(Game::side).distinct().count() > 1;
		if (grouped && settings.boardTeams) {
			for (Contestant c : all) sides.computeIfAbsent(side(c), k -> new ArrayList<>()).add(c);
			int room = 15 - sides.size();
			int each = Math.max(1, room / Math.max(1, sides.size()));
			boolean trim = all.size() + sides.size() > 15;
			for (Map.Entry<Object, List<Contestant>> e : sides.entrySet()) {
				List<Contestant> mates = e.getValue();
				Contestant first = mates.getFirst();
				ChatFormatting color = first.camp != null ? first.camp.color() : first.team >= 0 ? TEAM_CHAT.get(first.team) : ChatFormatting.WHITE;
				MutableComponent value = Component.empty();
				if (match.byTeam() && !match.single()) value.append(Component.literal(match.score(matchKey(first)) + "\u2605 ").withStyle(ChatFormatting.YELLOW));
				long left = mates.stream().filter(c -> c.lives > 0).count();
				if (phase == Phase.FIGHT) value.append(Component.literal(left + " in ").withStyle(ChatFormatting.WHITE));
				if (settings.goal.counted()) value.append(Component.literal(held.getOrDefault(e.getKey(), 0) + goalMark()).withStyle(ChatFormatting.GREEN));
				value.append(Component.literal(mates.stream().mapToInt(c -> c.kills).sum() + "\u2694").withStyle(ChatFormatting.GRAY));
				rows.add(new Board.Row("~side" + rows.size(), order--, Component.literal(sideName(e.getKey())).withStyle(color, ChatFormatting.BOLD), value));
				List<Contestant> shown = trim ? mates.subList(0, Math.min(mates.size(), each)) : mates;
				for (Contestant c : shown) rows.add(boardRow(c, order--, " "));
			}
		} else {
			for (int i = 0; i < all.size(); i++) rows.add(boardRow(all.get(i), order--, settings.boardPlaces && !grouped && all.size() > 1 && phase != Phase.GATHER ? (i + 1) + ". " : ""));
		}
		Coming next = settings.boardNext && rows.size() <= 13 ? next() : null;
		nextShown = next != null;
		if (next != null) {
			rows.add(new Board.Row("~gap", order--, Component.empty(), Component.empty()));
			rows.add(new Board.Row("~next", order--, Component.literal(next.what).withStyle(ChatFormatting.GRAY), Component.literal(clockText(next.in)).withStyle(next.in <= 200 ? ChatFormatting.RED : ChatFormatting.WHITE)));
		}
		String title = match.single() ? settings.goal.label : match.label();
		board.show(Component.literal(title).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), rows);
	}

	/** The round in two lines: who won and how everyone did, with the rest one hover away. Then a line for each player about their own round. */
	private void sendResults(Optional<Object> winner) {
		roundEnd.clear();
		List<Contestant> order = new ArrayList<>(contestants.values());
		order.sort(Comparator.comparingLong((Contestant c) -> -rank(c, winner)).thenComparing(c -> -c.kills));
		boolean say = settings.resultsInChat;
		MutableComponent line = Component.empty();
		for (int i = 0; i < Math.min(order.size(), 8); i++) {
			Contestant c = order.get(i);
			String stats = String.join("\n", stats(c).stream().limit(4).toList()) + (matchRunning ? "\n" + match.scoreText(match.score(matchKey(c))) + " so far" : "");
			if (i > 0) line.append(Component.literal("   "));
			line.append(Component.literal((i + 1) + ". ").withStyle(ChatFormatting.DARK_GRAY)).append(nameOf(c).withStyle(st -> st.withHoverEvent(new net.minecraft.network.chat.HoverEvent.ShowText(Component.literal(stats)))))
				.append(Component.literal(" " + short_(c)).withStyle(ChatFormatting.GRAY));
		}
		if (say) broadcast(line);
		if (say && settings.teams > 0) {
			// With teams, how each team did together.
			Map<Integer, Integer> teamKills = new java.util.TreeMap<>();
			contestants.values().forEach(c -> {
				if (c.team >= 0) teamKills.merge(c.team, c.kills, Integer::sum);
			});
			if (teamKills.size() > 1) {
				MutableComponent teams = Component.literal("Team kills: ").withStyle(ChatFormatting.GRAY);
				teamKills.forEach((team, kills) -> teams.append(Component.literal(teamNames.of(team) + " " + kills + "  ").withStyle(TEAM_CHAT.get(team))));
				broadcast(teams);
			}
		}
		saidGg.clear();
		finishedOne = true;
		if (order.size() < 2) return;
		// Everyone hears how their own round went, and where they ended up, also below the top eight.
		// Sides make places meaningless, so places only when everyone plays for themselves.
		boolean places = order.size() >= 3 && settings.teams == 0 && order.stream().noneMatch(c -> c.camp != null);
		for (int i = 0; i < order.size(); i++) {
			Contestant c = order.get(i);
			ServerPlayer p = player(c);
			if (p == null) continue;
			boolean first = won(c, winner);
			String head = first ? "You won this round!" : places ? "You came " + ordinal(i + 1) + " of " + order.size() : "Your round:";
			roundEnd.put(c.id, first ? "You won!" : places ? "You came " + ordinal(i + 1) + " of " + order.size() : "Not this time");
			if (say) p.sendSystemMessage(Component.literal(head).withStyle(first ? ChatFormatting.GOLD : ChatFormatting.AQUA).append(Component.literal("  " + String.join(", ", stats(c))).withStyle(ChatFormatting.GRAY)));
		}
	}

	/** What's worth saying next to a name when there's little room. */
	private String short_(Contestant c) {
		String score = roundScore(c).replaceAll(", $", "");
		return score.isEmpty() ? c.kills + (c.kills == 1 ? " kill" : " kills") : score;
	}

	/** Everything about someone's round, one thing each. */
	private List<String> stats(Contestant c) {
		List<String> parts = new ArrayList<>();
		String score = roundScore(c).replaceAll(", $", "");
		if (!score.isEmpty()) parts.add(score);
		parts.add(c.kills + (c.kills == 1 ? " kill" : " kills"));
		if (c.assists > 0) parts.add(c.assists + (c.assists == 1 ? " assist" : " assists"));
		if (c.deaths > 0) parts.add(c.deaths + (c.deaths == 1 ? " death" : " deaths"));
		if (c.dealt > 0) parts.add(hearts(c.dealt) + " of damage");
		if (c.bestStreak >= 2) parts.add("best streak " + c.bestStreak);
		return parts;
	}

	/** What everyone can do now that the round is over, in one line. */
	private void offerAfterwards(int lasted) {
		broadcast(Component.literal(lasted > 0 ? clockText(lasted) + "  " : "").withStyle(ChatFormatting.DARK_GRAY)
			.append(settings.roundSummary == Settings.Summary.OFF ? Component.literal("[Everyone's stats]  ").withStyle(st -> st.withColor(ChatFormatting.AQUA).withClickEvent(new ClickEvent.RunCommand("/mp round"))) : Component.empty()).append(recaps.buttons())
			.append(Component.literal("[Say gg]").withStyle(st -> st.withColor(ChatFormatting.GOLD).withClickEvent(new ClickEvent.RunCommand("/mp gg")))));
	}


	static String ordinal(int n) {
		String end = n % 100 >= 11 && n % 100 <= 13 ? "th" : switch (n % 10) {
			case 1 -> "st";
			case 2 -> "nd";
			case 3 -> "rd";
			default -> "th";
		};
		return n + end;
	}

	/** How far they got at what the round was about. */
	private String roundScore(Contestant c) {
		return switch (settings.goal) {
			case HILL -> held.getOrDefault(side(c), 0) + "s on the hill, ";
			case JUGGERNAUT -> held.getOrDefault(side(c), 0) + "s as juggernaut, ";
			case ARMS_RACE -> c.level + " of " + ladder.size() + " weapons, ";
			case INFECTION -> c.infectedAt < 0 ? "survived, " : c.infectedAt == 0 ? "started infected, " : "lasted " + clockText(c.infectedAt) + ", ";
			case FLAG -> held.getOrDefault(side(c), 0) + (held.getOrDefault(side(c), 0) == 1 ? " flag, " : " flags, ");
			case GEMS -> held.getOrDefault(side(c), 0) + (held.getOrDefault(side(c), 0) == 1 ? " emerald, " : " emeralds, ");
			case ASSASSINS -> held.getOrDefault(side(c), 0) + (held.getOrDefault(side(c), 0) == 1 ? " target, " : " targets, ");
			case KINGS -> c.king ? "king, " : "";
			default -> play == null || play.score(c).isEmpty() ? "" : play.score(c) + ", ";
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
				stats.points += switch (places.indexOf(rank(c, winner))) {
					case 0 -> settings.pointsFirst;
					case 1 -> settings.pointsSecond;
					case 2 -> settings.pointsThird;
					default -> 0;
				};
				stats.secondsAlive += contestants.values().stream().filter(o -> side(o).equals(side(c))).filter(o -> stats == match.stats(o.id, o.name) || stats != match.stats(c.id, c.name))
					.mapToInt(o -> (o.infectedAt >= 0 ? o.infectedAt : o.outAt < 0 ? clock : o.outAt) / 20).max().orElse(0);
			}
		}
	}

	/** The player's own numbers, and their team's when teams stay together. */
	private List<Match.Stats> statsOf(Contestant c) {
		Match.Stats own = match.stats(c.id, c.name);
		return match.byTeam() && c.team >= 0 ? List.of(own, match.stats(c.team, teamNames.of(c.team))) : List.of(own);
	}

	void finish(Optional<Object> winner) {
		if (phase != Phase.FIGHT) return;
		feel.finish();
		boolean siege = settings.goal.together();
		// An empty line first, so the end of the fight stands apart from everything said during it.
		if (contested || siege) broadcast(Component.empty());
		if (contested) broadcast((winner.isPresent() ? Component.literal(winnerName(winner.get()) + wins(winner.get())).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
			: Component.literal("It's a draw!").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD))
			.append(Component.literal("  " + settings.goal.label + (settings.map == ArenaMap.MY_WORLD ? "" : " on " + settings.map.label)).withStyle(st -> st.withColor(ChatFormatting.DARK_GRAY).withBold(false))));
		if (siege) {
			sendResults(winner);
			stats.round(this, contestants.values(), c -> winner.isPresent());
			recaps.round(winner, play != null ? play.verdict(winner.isPresent()) : winner.isPresent() ? "You survived!" : "The monsters won!", winner.isPresent() ? 0xFFC94D : 0xFF6B6B, true);
			if (winner.isPresent() && settings.fireworks) celebrate(winner);
		}
		boolean through = false;
		if (contested) {
			countRound(winner);
			if (bracket() != null) {
				Bracket.Side side = contestants.values().stream().filter(c -> won(c, winner)).map(c -> match.bracket.sideOf(c.id)).filter(java.util.Objects::nonNull).findFirst().orElse(null);
				through = match.bracket.won(side);
			}
			sendResults(winner);
			List<String> firsts = new ArrayList<>();
			contestants.values().forEach(c -> {
				if (Bots.is(c.id)) return;
				String best = records.add(c.id.toString(), c.name, won(c, winner), c.kills, c.deaths, c.bestStreak);
				ServerPlayer p = player(c);
				if (best != null && p != null) p.sendSystemMessage(Component.literal(best).withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
				if (best != null) firsts.add(c.name + ": " + best);
			});
			records.save();
			shoutOuts(winner);
			stats.round(this, contestants.values(), c -> won(c, winner));
			bots.over(id -> contestants.containsKey(id) && won(contestants.get(id), winner));
			recaps.round(winner, winner.isPresent() ? sideName(winner.get()) + (through && match.bracket.champion() == null ? many(winner.get()) ? " go on!" : " goes on!" : wins(winner.get())) : "It's a draw!", winner.isPresent() ? colorOf(winner.get()) : 0xFFE66B, false);
			firsts.forEach(recaps::news);
			if (settings.fireworks) celebrate(winner);
		}
		String champion = null;
		List<String> champions = matchRunning && contested ? match.champions() : List.of();
		if (!champions.isEmpty()) {
			matchRunning = false;
			stats.match(this, contestants.values(), champions);
			contestants.values().stream().filter(c -> champions.size() == 1 && c.name.equals(champions.getFirst())).findFirst().ifPresent(c -> wardrobe.crowned(c.id));
			String names = String.join(" and ", champions);
			String won = (champions.size() == 1 ? "wins" : "win") + (match.bracket != null ? " the tournament!" : " the match!");
			champion = names + " " + won;
			broadcast(Component.literal(names + " " + won).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
			if (match.bracket != null) broadcast(Component.literal("Second is " + match.bracket.decider().loser().name() + (match.bracket.third != null && match.bracket.third.winner != null ? ", and " + match.bracket.third.winner.name() + " is third" : "") + ".").withStyle(ChatFormatting.AQUA));
			else broadcast(Component.literal("Final score: ").withStyle(ChatFormatting.AQUA).append(Component.literal(String.join(",  ", match.standings().stream().limit(8).map(e -> e.getValue().name + " " + match.scoreText(match.score(e.getKey()))).toList())).withStyle(ChatFormatting.WHITE)));
			List<String> awards = match.awards();
			if (!awards.isEmpty()) broadcast(Component.literal(String.join("   ", awards)).withStyle(ChatFormatting.LIGHT_PURPLE));
			title(Mark.on(Component.literal(champions.size() > 2 ? "It's a tie!" : names).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Mark.WIN), Component.literal(champions.size() > 2 ? "Shared between " + champions.size() : won).withStyle(ChatFormatting.YELLOW), 100);
		} else if (contested) {
			Component text = winner.isPresent() ? Component.literal(winnerName(winner.get()) + wins(winner.get())).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
				: Component.literal("It's a draw!").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD);
			if (matchRunning && match.tied()) title(Mark.on(text, Mark.OVER), Component.literal("It's a tie. One more round!"), 80);
			else {
				// Under the winner's name, everyone sees how it went for them.
				for (ServerPlayer p : server.getPlayerList().getPlayers()) {
					String mine = roundEnd.get(p.getUUID());
					titleFor(p, Mark.on(text, "You won!".equals(mine) ? Mark.WIN : Mark.OVER), mine == null ? Component.empty() : Component.literal(mine).withStyle(mine.equals("You won!") ? ChatFormatting.GREEN : ChatFormatting.GRAY), 80);
					// A sound of their own on top: bright for winners, a soft low note for everyone else who played.
					boolean tune = mine != null && tunes.play(p, mine.equals("You won!") ? Tunes.Tune.VICTORY : Tunes.Tune.DEFEAT);
					if (mine != null && !tune) soundFor(p, mine.equals("You won!") ? SoundEvents.PLAYER_LEVELUP : SoundEvents.NOTE_BLOCK_BASS.value(), mine.equals("You won!") ? 1.2f : 0.7f);
					// Winners get a shower of sparks around them that everyone can see.
					if ("You won!".equals(mine) && p.isAlive()) {
						p.level().sendParticles(ParticleTypes.TOTEM_OF_UNDYING, p.getX(), p.getY() + 1.2, p.getZ(), 60, 0.6, 0.8, 0.6, 0.4);
						p.level().sendParticles(ParticleTypes.FIREWORK, p.getX(), p.getY() + 2.5, p.getZ(), 40, 0.8, 0.8, 0.8, 0.15);
						soundFor(p, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1);
					}
				}
			}
			roundEnd.clear();
		} else if (siege) {
			int beaten = winner.isPresent() ? goals.wave : Math.max(0, goals.wave - 1);
			String how = play != null ? play.together(winner.isPresent()) : beaten + (beaten == 1 ? " wave beaten" : " waves beaten");
			Component text = Component.literal(play != null ? play.verdict(winner.isPresent()) : winner.isPresent() ? "You survived!" : "The monsters won!").withStyle(winner.isPresent() ? ChatFormatting.GOLD : ChatFormatting.RED, ChatFormatting.BOLD);
			title(Mark.on(text, winner.isPresent() ? Mark.WIN : Mark.OVER), Component.literal(how), 80);
			broadcast(text.copy().append(Component.literal("  " + how).withStyle(ChatFormatting.GRAY)));
		} else {
			// Practising alone: how long they lasted, and what they did.
			int kills = contestants.values().stream().mapToInt(c -> c.kills).sum();
			String how = "You lasted " + clockText(clock) + (kills > 0 ? " with " + kills + (kills == 1 ? " kill" : " kills") : "");
			title(Mark.on(Component.literal("Round over").withStyle(ChatFormatting.GOLD), Mark.OVER), Component.literal(how).withStyle(ChatFormatting.GRAY), 60);
			broadcast(Component.literal("Round over. ").withStyle(ChatFormatting.GOLD).append(Component.literal(how).withStyle(ChatFormatting.GRAY)));
		}
		// The winner first, then the best moment again, then everything else.
		boolean show = contested && settings.highlights && replays.worthShowing();
		sound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value(), 1);
		showBoard();
		if (!contested) matchRunning = false;
		if (matchRunning) {
			nextRoundIn = settings.breakSeconds * 20;
			breakReady.clear();
			breakLength = nextRoundIn;
			if (settings.cards != Settings.Cards.OFF) {
				List<Contestant> to = contestants.values().stream().filter(c -> settings.cards == Settings.Cards.EVERYONE || !won(c, winner)).toList();
				Runnable deal = () -> {
					perks.deal(to);
					// Reading three cards takes a moment.
					if (perks.waiting()) nextRoundIn = Math.max(nextRoundIn, 400);
					breakLength = nextRoundIn;
				};
				if (show) afterShow = deal;
				else deal.run();
			}
			if (match.bracket != null) {
				Bracket.Tie next = match.bracket.next();
				broadcast(Component.literal("Next: ").withStyle(ChatFormatting.DARK_AQUA).append(Component.literal(match.bracket.line(next) + "  ").withStyle(ChatFormatting.WHITE)).append(button("[See everyone]", "/mp bracket", null, true)));
				for (UUID id : match.bracket.upNext()) {
					ServerPlayer p = server.getPlayerList().getPlayer(id);
					if (p != null) p.sendSystemMessage(Component.literal("You're up next! ").withStyle(ChatFormatting.GREEN).append(Component.literal("[I'm ready]").withStyle(st -> st.withColor(ChatFormatting.GREEN).withBold(true).withClickEvent(new ClickEvent.RunCommand("/ready")))));
				}
			} else if (settings.breakSeconds > 5) eachContestant((c, p) -> p.sendSystemMessage(Component.literal("Next round in " + Settings.duration(nextRoundIn / 20) + ". ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal("[I'm ready]").withStyle(st -> st.withColor(ChatFormatting.GREEN).withBold(true).withClickEvent(new ClickEvent.RunCommand("/ready"))))
				.append(Component.literal(" It starts when everyone is ready." + snow.invites()).withStyle(ChatFormatting.GRAY))));
		}
		else if (contested && settings.rematch) offerRematch();
		if (night != null && (contested || siege)) nightResult(winner);
		// The owner without the mod has no Play again button of a panel, so it's in chat.
		boolean played = contested || siege;
		// How it stood on the clock, before that starts again.
		int lasted = clock;
		endRound();
		recaps.finished(champion, null, show);
		if (played) offerAfterwards(lasted);
		showIn = show ? 65 : 0;
	}

	/** The color of whoever won. */
	private int colorOf(Object side) {
		ChatFormatting color = side instanceof Camp camp ? camp.color() : side instanceof Integer team ? TEAM_CHAT.get(team) : ChatFormatting.GOLD;
		return Hue.rgb(color);
	}

	// For the summaries

	boolean matchRunning() {
		return matchRunning;
	}

	long rankOf(Contestant c, Optional<Object> winner) {
		return rank(c, winner);
	}

	boolean hasWon(Contestant c, Optional<Object> winner) {
		return won(c, winner);
	}

	String scoreOf(Contestant c) {
		return roundScore(c).replaceAll(", $", "");
	}

	/** Their score in the match so far. */
	int totalOf(Contestant c) {
		return match.score(matchKey(c));
	}

	/** Ticks until the next round of the match, or 0. */
	int breakLeft() {
		return phase == Phase.ENDED ? nextRoundIn : 0;
	}

	/** There's something to look at, so the break is at least this long from now. */
	void breakAtLeast(int ticks) {
		if (nextRoundIn == 0 || nextRoundIn >= ticks) return;
		nextRoundIn = ticks;
		breakLength = Math.max(breakLength, ticks);
	}

	boolean mayVoteAgain(ServerPlayer p) {
		return phase == Phase.ENDED && nextRoundIn == 0 && settings.rematch && rematchOpen && !rematchVotes.contains(p.getUUID()) && !settings.spectators.contains(p.getStringUUID()) && !sittingOut.contains(p.getUUID());
	}

	boolean maySayGg(ServerPlayer p) {
		return (isBetweenRounds() || !phase.running() && finishedOne) && !saidGg.contains(p.getUUID());
	}

	/** Ticks until the play of the game is shown, or 0. */
	private int showIn;
	/** What had to wait for it. */
	private Runnable afterShow;

	/** Everyone has seen the play of the game, or skipped it. */
	void highlightOver() {
		Runnable next = afterShow;
		afterShow = null;
		if (next != null && phase == Phase.ENDED) next.run();
		recheckRematch = true;
		recaps.shown();
	}

	/** Something new starts, so nobody has to look at the last round any more. */
	private void forgetHighlight() {
		showIn = 0;
		afterShow = null;
		replays.skipHighlight();
		recaps.forget();
	}

	/** Two for a kill nobody would forget: how it looked, in points and words. */
	private void moment(ServerPlayer killer, ServerPlayer victim, Contestant c, int run) {
		double far = killer.level() == victim.level() ? killer.distanceTo(victim) : 0;
		int points = 10;
		String how = "";
		if (victim.getY() < center.getY() - deathDepth + 2 && starts != null) {
			points += 7;
			how = "Over the edge";
		}
		if (run >= 3) {
			points += 5;
			how = "Ended a streak of " + run;
		}
		if (killer.getHealth() <= 5) {
			points += 7;
			how = "With " + hearts(killer.getHealth()) + " left";
		}
		if (far >= 18) {
			points += 8 + (int) Math.min(10, (far - 18) / 4);
			how = "From " + Math.round(far) + " blocks away";
		}
		if (!killer.onGround() && far < 6) points += 2;
		replays.moment(killer.getUUID(), victim.getUUID(), points, how);
	}

	/** Fireworks over whoever won. They can't hurt anyone. */
	private void celebrate(Optional<Object> winner) {
		eachContestant((c, p) -> {
			if (!won(c, winner)) return;
			wardrobe.win(p, p.position().add(0, 1.5, 0), prefs.shown(c.id, Prefs.Pref.WIN));
			wardrobe.dance(p, prefs.shown(c.id, Prefs.Pref.DANCE));
		});
	}

	/** Lightning that's only for show. */
	void flash(ServerLevel level, Vec3 at) {
		LightningBolt bolt = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
		if (bolt == null) return;
		bolt.setVisualOnly(true);
		bolt.snapTo(at);
		level.addFreshEntity(bolt);
	}

	/** A few rockets in bright colors. They can't hurt anyone after a round, and hardly do in one. */
	void fireworks(ServerLevel level, Vec3 at, int count) {
		int[][] colors = {{0xFFAA00, 0x55FFFF}, {0xFF5555, 0xFFFF55}, {0x55FF55, 0xFFFFFF}, {0xFF55FF, 0x5555FF}};
		FireworkExplosion.Shape[] shapes = {FireworkExplosion.Shape.LARGE_BALL, FireworkExplosion.Shape.STAR, FireworkExplosion.Shape.BURST};
		for (int i = 0; i < count; i++) {
			int[] pair = colors[random().nextInt(colors.length)];
			FireworkExplosion star = new FireworkExplosion(shapes[random().nextInt(shapes.length)], IntList.of(pair[0], pair[1]), IntList.of(0xFFFFFF), true, true);
			ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
			rocket.set(DataComponents.FIREWORKS, new Fireworks(1, List.of(star)));
			level.addFreshEntity(new FireworkRocketEntity(level, at.x + (i - (count - 1) / 2.0) * 2, at.y + 2, at.z, rocket));
		}
	}


	/** Whether someone playing alone has heard about bots already. */
	private boolean toldAlone;

	/** A soft ding for everyone named in a chat line, apart from whoever wrote it. */
	public void mentions(ServerPlayer sender, String text) {
		owner.sneaky.typed(sender, text);
		String lower = " " + text.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_]+", " ") + " ";
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			String name = p.getPlainTextName().toLowerCase(java.util.Locale.ROOT);
			if (p != sender && name.length() >= 3 && lower.contains(" " + name + " ")) soundFor(p, SoundEvents.NOTE_BLOCK_BELL.value(), 1.6f);
		}
	}

	/** What each player last looked at on the page with stats. */
	private final Map<UUID, StatsInfo.Ask> asked = new HashMap<>();

	/** For the panel: everyone's lifetime stats, and the best in the world when that's what they're looking at. */
	void sendStats(ServerPlayer player, StatsInfo.Ask ask) {
		sendStats(player, ask, null);
	}

	private void sendStats(ServerPlayer player, StatsInfo.Ask ask, String open) {
		if (ask != null) asked.put(player.getUUID(), ask);
		if (!ServerPlayNetworking.canSend(player, Net.StatsMessage.TYPE)) return;
		StatsInfo.Ask now = asked.getOrDefault(player.getUUID(), new StatsInfo.Ask());
		StatsInfo info = new StatsInfo();
		info.players = stats.board(Stats.Sort.LEVEL).stream().limit(200).toList();
		info.me = player.getStringUUID();
		info.online = !online.address().isEmpty();
		info.canReturn = online.canReturn();
		info.shares = online.shares();
		info.hidden = online.hides(info.me);
		info.waiting = online.waiting();
		info.open = open;
		info.today = Daily.shown();
		info.day = Daily.today();
		info.minutes = Daily.minutesLeft();
		if (now.world && info.online) info.world = online.board(player, now.by, now.goal);
		ServerPlayNetworking.send(player, new Net.StatsMessage(Settings.GSON.toJson(info)));
	}

	/** Someone clicked on the page with stats, in the panel or in the menu without the mod. */
	void onStats(ServerPlayer player, String what) {
		switch (what) {
			case "hide", "show" -> online.hide(player, what.equals("hide"));
			case "share", "alone" -> {
				if (mayControl(player)) online.share(what.equals("share"));
			}
			default -> {
				StatsInfo.Ask ask = new StatsInfo.Ask();
				String[] parts = what.split(":", -1);
				if (parts.length == 3 && parts[0].equals("world")) {
					ask.world = true;
					for (Stats.Sort sort : Stats.Sort.values()) if (sort.key.equals(parts[1])) ask.by = parts[1];
					for (Settings.Goal goal : Settings.Goal.values()) if (goal.name().equals(parts[2])) ask.goal = parts[2];
				}
				asked.put(player.getUUID(), ask);
			}
		}
		sendStats(player, null);
	}

	/** Opens the page with stats: someone's own, someone else's, or one of the two leaderboards ("" and "world"). */
	void openStats(ServerPlayer player, String who, String tab) {
		boolean panel = ServerPlayNetworking.canSend(player, Net.StatsMessage.TYPE) && (mayControl(player) || menus.mayOpen(player));
		if (panel) Menus.close(player);
		if (panel) sendStats(player, tab.equals("world") ? new StatsInfo.Ask("xp", "") : new StatsInfo.Ask(), tab.equals("you") ? who : tab);
		else menus.stats.open(player, tab, who);
	}

	/** For /mp leaderboard: opens it, or changes who's on it. */
	String leaderboard(ServerPlayer player, String text) {
		String what = text.strip();
		switch (what.toLowerCase(java.util.Locale.ROOT)) {
			case "" -> {
				if (online.canReturn()) return mayControl(player) ? "The worldwide leaderboard is off. Type /mp leaderboard on to turn it on." : "The worldwide leaderboard is off. Type /mp top for the best players here.";
				if (online.address().isEmpty()) return mayControl(player) ? "There's no worldwide leaderboard yet. Type /mp leaderboard and its address to add one." : "There's no worldwide leaderboard yet. Type /mp top for the best players here.";
				openStats(player, "", "world");
			}
			case "hide", "show" -> {
				boolean hide = what.equalsIgnoreCase("hide");
				online.hide(player, hide);
				player.sendSystemMessage(Component.literal(hide ? "You're off the worldwide leaderboard. Type /mp leaderboard show to come back." : "You're back on the worldwide leaderboard.").withStyle(ChatFormatting.GREEN));
			}
			case "on", "off" -> {
				if (!mayControl(player)) return "Only the owner can change that.";
				online.share(what.equalsIgnoreCase("on"));
				player.sendSystemMessage(Component.literal(online.shares() ? "Games here count for the worldwide leaderboard." : "Games here don't count for the worldwide leaderboard. Stats here still do.").withStyle(ChatFormatting.GREEN));
			}
			default -> {
				if (!mayControl(player)) return "Only the owner can change that.";
				String problem = online.use(what.equalsIgnoreCase("none") ? "" : what);
				if (problem != null) return problem;
				player.sendSystemMessage(Component.literal(online.address().isEmpty() ? "The worldwide leaderboard is gone." + (online.canReturn() ? " Type /mp leaderboard on to bring it back." : "") : "The worldwide leaderboard is on. Games played here so far count too.").withStyle(ChatFormatting.GREEN));
				for (ServerPlayer p : server.getPlayerList().getPlayers()) {
					sendState(p);
					online.greet(p);
				}
			}
		}
		return null;
	}

	/** For /mp stats <name>: how someone has done in every game so far. */
	public void tellStats(ServerPlayer player, String name) {
		Stats.Line line = stats.named(name);
		if (line == null) {
			player.sendSystemMessage(Component.literal(name + " hasn't played a round yet.").withStyle(ChatFormatting.GRAY));
			return;
		}
		int place = stats.place(line.id, Stats.Sort.LEVEL);
		player.sendSystemMessage(Component.literal(line.name).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD).append(Component.literal("  Level " + line.level() + ", " + line.title() + ", number " + place + " here").withStyle(st -> st.withBold(false).withColor(ChatFormatting.GRAY))));
		player.sendSystemMessage(Component.literal(line.wins + (line.wins == 1 ? " win" : " wins") + " in " + line.rounds + (line.rounds == 1 ? " round" : " rounds") + ", " + line.kills + (line.kills == 1 ? " kill" : " kills") + ", best streak " + line.streak).withStyle(ChatFormatting.WHITE));
		openStats(player, line.id, "you");
	}

	public void tellRecords(ServerPlayer player) {
		List<String> lines = records.lines();
		player.sendSystemMessage(Component.literal(lines.isEmpty() ? "Nobody has played a round here yet." : "Records in this world").withStyle(ChatFormatting.AQUA));
		lines.forEach(line -> player.sendSystemMessage(Component.literal(line)));
		String mine = records.lineOf(player.getStringUUID());
		if (mine != null) player.sendSystemMessage(Component.literal(mine).withStyle(ChatFormatting.GREEN));
	}

	/** Ticks until the world goes back by itself after the game, or 0. */
	private int tidyIn;

	private void tickTidy() {
		if (tidyIn == 0) return;
		if (phase != Phase.ENDED || nextRoundIn > 0 || !journal.isActive()) {
			tidyIn = 0;
			return;
		}
		// Nothing changes under a replay, or while someone still wants to play again.
		if (replays.playing()) return;
		if (tidyIn % 20 == 0) {
			bar.setVisible(true);
			bar.setName(Mark.bar("The world goes back in", clockText(tidyIn)));
			bar.setProgress(Math.clamp((float) tidyIn / Math.max(1, settings.tidySeconds * 20), 0f, 1f));
			bar.setColor(BossEvent.BossBarColor.BLUE);
		}
		if (--tidyIn == 0) reset(null);
	}

	/** Stop during the break between two rounds: the match is over, and everyone hears it. */
	private void endMatchEarly(ServerPlayer by) {
		List<Match.Stats> best = match.standings().stream().map(Map.Entry::getValue).toList();
		forgetHighlight();
		cancelMatch();
		hud.clear();
		title(Component.literal("Match over").withStyle(ChatFormatting.YELLOW), Component.literal(best.isEmpty() || match.bracket != null ? "" : best.getFirst().name + " was ahead").withStyle(ChatFormatting.GRAY), 50);
		broadcast(Component.literal(by.getPlainTextName() + " ended the match after " + match.round + (match.round == 1 ? " round" : " rounds")).withStyle(ChatFormatting.GRAY));
		sound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.8f);
		offerWhatsNext();
		server.getPlayerList().getPlayers().forEach(this::sendState);
	}

	private void cancelMatch() {
		matchRunning = false;
		perks.newRound();
		if (nextRoundIn > 0) bar.setVisible(false);
		nextRoundIn = 0;
		snow.over();
	}

	private void tickBetweenRounds() {
		perks.tickBreak();
		snow.tick();
		// Once everyone says they're ready, the break is cut short.
		List<UUID> next = waitsFor().stream().filter(id -> server.getPlayerList().getPlayer(id) != null && !Bots.is(id)).toList();
		long here = next.size();
		long set = next.stream().filter(id -> breakReady.contains(id) && !perks.waiting(id)).count();
		if (here > 0 && set == here && nextRoundIn > 60) {
			nextRoundIn = 60;
			broadcast(Component.literal("Everyone's ready. Next round in 3 seconds!").withStyle(ChatFormatting.GREEN));
		}
		// The last three seconds before the next round tick down where everyone looks.
		if (nextRoundIn % 20 == 0 && nextRoundIn >= 20 && nextRoundIn <= 60) {
			int n = nextRoundIn / 20;
			server.getPlayerList().getPlayers().forEach(p -> flash(p, Component.literal("Next round in " + n).withStyle(ChatFormatting.YELLOW)));
			sound(SoundEvents.NOTE_BLOCK_HAT.value(), 1.2f);
		}
		if (nextRoundIn % 20 == 0) {
			// Who leads the match so far, so the break says what's at stake.
			String lead = bracket() != null ? ": " + bracket().line(bracket().next()) : match.standings().stream().findFirst().map(e -> ", " + e.getValue().name + " leads with " + match.scoreText(match.score(e.getKey()))).orElse("");
			bar.setName(Mark.bar("Next round" + (bracket() == null && set > 0 ? ", " + set + " of " + here + " ready" : "") + lead, clockText(nextRoundIn)));
			bar.setProgress(Math.clamp((float) nextRoundIn / breakLength, 0f, 1f));
		}
		if (--nextRoundIn > 0) return;
		snow.over();
		perks.settle();
		UUID id = host;
		List<ItemStack> items = kit;
		Settings again = Settings.fromJson(chosenJson);
		if (keeps(again)) again(() -> begin(id, again, items));
		else reset(() -> begin(id, Settings.fromJson(chosenJson), items));
	}

	/** Ends the round early, without a winner. */
	private void stop() {
		rematchOpen = false;
		if (!phase.running()) return;
		title(Component.literal("Round stopped").withStyle(ChatFormatting.YELLOW), Component.empty(), 40);
		endRound();
	}

	/** Everything holds still: players, mobs, arrows and clocks. */
	/** Ticks until a paused fight goes on again, or 0. */
	private int resumeIn;
	/** The server tick the pause started at. The game's own clock stands still then. */
	private int pausedSince;

	private void setPaused(boolean pause) {
		setPaused(pause, false);
	}

	/** Quiet when the round ends while it's paused: nobody is told to go when there's nothing to go to. */
	private void setPaused(boolean pause, boolean quiet) {
		resumeIn = 0;
		if (pause == paused || pause && phase != Phase.FIGHT) return;
		paused = pause;
		pausedSince = server.getTickCount();
		if (!pause) server.getPlayerList().getPlayers().forEach(p -> hud.gone(p, Hud.Line.PAUSED));
		server.tickRateManager().setFrozen(pause);
		pausedAt.clear();
		eachContestant((c, p) -> {
			freeze(p, pause);
			if (pause) pausedAt.put(c.id, p.position());
		});
		if (quiet) return;
		title(Mark.on(Component.literal(pause ? "Paused" : "GO!").withStyle(pause ? ChatFormatting.YELLOW : ChatFormatting.GOLD, ChatFormatting.BOLD), pause ? Mark.PLAIN : Mark.GO), Component.empty(), pause ? 40 : 20);
		if (pause) bar.setName(Mark.bar("Paused", ""));
		server.getPlayerList().getPlayers().forEach(this::sendState);
	}

	private void endRound() {
		rememberHotbars();
		clearTabInfo();
		glowingDrops.keySet().forEach(item -> item.setGlowingTag(false));
		// The night vision watchers got goes with the round.
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			MobEffectInstance sight = p.getEffect(MobEffects.NIGHT_VISION);
			if (sight != null && !sight.isInfiniteDuration() && sight.getDuration() <= 400) p.removeEffect(MobEffects.NIGHT_VISION);
		}
		glowingDrops.clear();
		dropsAt.clear();
		setPaused(false, true);
		hud.clear();
		pit.end();
		graves.end();
		pings.end();
		refill.clear();
		if (play != null) play.end();
		heroes.end();
		events.end();
		goals.end();
		server.getPlayerList().getPlayers().forEach(twists::grounded);
		twists.end();
		owner.end();
		builder = null;
		bar.setVisible(nextRoundIn > 0);
		bar.setColor(BossEvent.BossBarColor.BLUE);
		restoreBorder();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			clearModifiers(player);
			player.removeEffect(MobEffects.GLOWING);
			// Whoever was watching through someone's eyes gets their own view back with the round.
			if (player.isSpectator() && player.getCamera() != player && !replays.playing()) player.setCamera(player);
		}
		setPhase(Phase.ENDED);
		tidyIn = nextRoundIn == 0 && night == null ? settings.tidySeconds * 20 : 0;
		if (nextRoundIn == 0 && night == null) offerWhatsNext();
	}

	/** After a round, the owner's next step is one click away in chat, with or without the mod. */
	private void offerWhatsNext() {
		if (tidyIn > 0) {
			ownerButtons(button("[Play again]", "/mp go", null, true),
				button("[Reset now]", "/mp reset", null, true),
				Component.literal("[Not yet]").withStyle(st -> st.withColor(ChatFormatting.YELLOW).withClickEvent(new ClickEvent.RunCommand("/mp wait"))));
			return;
		}
		ownerButtons(button("[Play again]", "/mp go", null, true),
			Component.literal("[Reset the world]").withStyle(st -> st.withColor(ChatFormatting.AQUA).withClickEvent(new ClickEvent.RunCommand("/mp reset"))),
			button("[Keep it like this]", "/mp keep", null, false));
	}

	// Things that happen to players

	public boolean allowDamage(ServerPlayer victim, DamageSource source) {
		// Except from falling out of the world, or it would never end.
		if (source.getEntity() instanceof ServerPlayer by && by != victim && (owner.isFrozen(by) || owner.blocks(by, Limit.FIGHT))) return false;
		if (owner.isSafe(victim) && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
		// On the island nothing hurts, but a snowball still pushes.
		if (phase == Phase.LOBBY || night != null && phase == Phase.BUILDING) return source.is(DamageTypes.GENERIC_KILL) || source.getDirectEntity() != null && source.getDirectEntity().getType() == EntityTypes.SNOWBALL;
		// Bots don't get hurt while there's nothing to play.
		if (phase != Phase.FIGHT && Bots.is(victim)) return source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY);
		if (phase == Phase.COUNTDOWN || phase == Phase.BUILDING || phase == Phase.RESTORING || paused) return !contestants.containsKey(victim.getUUID());
		boolean byPlayer = source.getEntity() instanceof ServerPlayer attacker && attacker != victim;
		if (phase == Phase.ENDED) return !byPlayer && !source.is(DamageTypes.FIREWORKS) && (!snow.protects(victim) || source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY));
		if (pit.has(victim.getUUID())) return pit.mayHurt(victim, byPlayer ? (ServerPlayer) source.getEntity() : null);
		// Fireworks that are only for show don't hurt. A crossbow full of them does.
		if (source.is(DamageTypes.FIREWORKS) && source.getEntity() == null) return false;
		Contestant c = contestants.get(victim.getUUID());
		Contestant by = byPlayer ? contestants.get(source.getEntity().getUUID()) : null;
		if (phase == Phase.FIGHT && play != null && c != null) {
			if (by != null && by.against(c) && (clock < c.safeUntil || clock < settings.graceSeconds * 20)) return false;
			Boolean says = play.hurts(c, victim, by, source);
			if (says != null) {
				if (says && by != null) by.safeUntil = 0;
				return says;
			}
		}
		if (phase != Phase.FIGHT || !byPlayer) return true;
		if (c != null && by != null && c.camp != null && c.camp == by.camp) return false;
		if (settings.goal == Settings.Goal.HOT_POTATO) {
			if (c != null && clock >= c.safeUntil) goals.onHit(by, c);
			return false;
		}
		// Attacking gives up your own protection.
		if (by != null) by.safeUntil = 0;
		return clock >= settings.graceSeconds * 20 && (c == null || clock >= c.safeUntil);
	}

	/** During the countdown nobody may use items or touch blocks. */
	public boolean handsTied(net.minecraft.world.entity.player.Player player) {
		return owner.isFrozen(player) || (phase == Phase.COUNTDOWN || phase == Phase.BUILDING || phase == Phase.RESTORING || paused) && contestants.containsKey(player.getUUID());
	}

	/** Decides what happens to the items of a player who is about to die. On the last life they always drop. */
	/** Falling out of the world, or a command: nothing saves them from that. */
	public boolean goesDown(ServerPlayer player) {
		beforeDeath(player);
		return true;
	}

	/** Says whether they go down after all. */
	public boolean allowDeath(ServerPlayer player) {
		if (pit.falls(player)) return false;
		Contestant c = contestants.get(player.getUUID());
		if (phase == Phase.FIGHT && c != null && c.lives > 0 && !settings.goal.ownGear() && perks.saves(c, player)) return false;
		beforeDeath(player);
		return true;
	}

	private void beforeDeath(ServerPlayer player) {
		if (phase != Phase.FIGHT) return;
		Contestant c = contestants.get(player.getUUID());
		if (c != null) {
			owner.trolls.undo(player.getUUID());
			goals.beforeDeath(c, player);
			if (play != null) play.beforeDeath(c, player);
			c.deathNote = player.getCombatTracker().getDeathMessage();
		}
		boolean keep = c != null && (comesBack(c) ? settings.goal.ownGear() || settings.afterDying != Settings.AfterDying.DROP : !settings.dropLoot);
		if (server.getGameRules().get(GameRules.KEEP_INVENTORY) != keep) rule(GameRules.KEEP_INVENTORY, keep);
	}

	/** Whether this death isn't the end for them. */
	private boolean comesBack(Contestant c) {
		if (settings.goal == Settings.Goal.KINGS) return !c.king && goals.kingAlive(c);
		if (play != null && play.comesBack(c) != null) return play.comesBack(c);
		return settings.endless() || c.lives > 1;
	}

	/** Going down doesn't cost them a life. */
	private boolean freeDeath(Contestant c) {
		return settings.endless() || (settings.goal == Settings.Goal.KINGS || play != null && play.comesBack(c) != null) && comesBack(c);
	}

	/** Monsters count as kills when they are what the round is about. */
	public void onMobKilled(Mob mob, ServerPlayer killer) {
		Contestant c = contestants.get(killer.getUUID());
		if (phase != Phase.FIGHT || c == null || !goals.isPartOfSiege(mob)) return;
		c.kills++;
		showBoard();
		if (fighting(c, killer)) {
			twists.onKill(c, killer);
			reward(c, killer);
		}
	}

	public void onHurt(ServerPlayer victim, ServerPlayer attacker, float amount) {
		Contestant c = contestants.get(victim.getUUID());
		Contestant by = contestants.get(attacker.getUUID());
		if (phase != Phase.FIGHT || c == null || by == null || side(c).equals(side(by))) return;
		c.busyAt = by.busyAt = clock;
		if (amount > 0) feel.hit(by, c);
		// How much the hit did, and what's left, right where the attacker looks.
		if (settings.hitInfo && victim.isAlive() && amount >= 0.25f && prefs.on(by.id, Prefs.Pref.HITS)) flash(attacker, Component.literal(victim.getPlainTextName() + "  ").withStyle(ChatFormatting.WHITE)
			.append(Component.literal("-" + halves(amount) + "  ").withStyle(ChatFormatting.RED)).append(Component.literal("\u2764 " + halves(victim.getHealth())).withStyle(ChatFormatting.GOLD)).append(by.combo >= 3 ? Component.literal("  " + by.combo + " in a row").withStyle(ChatFormatting.AQUA) : Component.empty()));
		// Close up it's a sword or a fist. Arrows already ding by themselves.
		if (settings.hitInfo && amount >= 0.25f && prefs.on(by.id, Prefs.Pref.NUMBERS)) numbers.show(attacker, victim, amount, !victim.isAlive());
		if (settings.hitSound && amount > 0 && prefs.on(by.id, Prefs.Pref.TICK) && attacker.distanceToSqr(victim) < 36) soundFor(attacker, SoundEvents.NOTE_BLOCK_HAT.value(), victim.isAlive() ? Feel.pitch(by) : 2f);
		float counted = Math.min(amount, c.health);
		lastHit = clock;
		combat.onHurt(victim, attacker);
		c.hurtBy.put(by.id, clock);
		c.takenFrom.merge(by.id, counted, Float::sum);
		c.taken += counted;
		by.hits++;
		countDamage(by, counted);
		by.dealtTo.merge(c.id, counted, Float::sum);
		twists.onDamage(attacker, victim, counted);
		if (play != null && victim.isAlive()) play.onHurt(by, c, attacker, victim, amount);
		perks.onHurt(by, c, attacker, victim, counted);
		heroes.onHurt(by, c, attacker, counted);
		c.health = victim.getHealth() + victim.getAbsorptionAmount();
	}

	private void countDamage(Contestant by, float amount) {
		by.dealt += amount;
		statsOf(by).forEach(s -> s.damage += amount);
	}

	/** What they'd want to know about whoever just got them, in one line. The rest is there when they hover over it. */
	private void recap(Contestant c, ServerPlayer player, ServerPlayer killer, ItemStack weapon) {
		List<String> more = new ArrayList<>();
		float gave = c.dealtTo.getOrDefault(killer.getUUID(), 0f);
		if (gave >= 1) more.add("You did " + hearts(gave));
		// When more than one had a go at them, they see who did how much.
		if (c.takenFrom.size() > 1) more.add("Damage you took: " + String.join(", ", c.takenFrom.entrySet().stream().sorted(Map.Entry.<UUID, Float>comparingByValue().reversed()).limit(4)
			.map(e -> (contestants.containsKey(e.getKey()) ? contestants.get(e.getKey()).name : "?") + " " + hearts(e.getValue())).toList()));
		// Old rivals: how it stands between these two in this world, counting this one.
		if (!Bots.is(killer) && !Bots.is(player)) records.addTakedown(killer.getStringUUID(), player.getStringUUID());
		if (!Bots.is(killer) && !Bots.is(player)) stats.took(killer.getStringUUID(), killer.getPlainTextName(), player.getStringUUID());
		int[] between = records.between(killer.getStringUUID(), player.getStringUUID());
		if (between[0] + between[1] >= 3) more.add("They've killed you " + between[0] + (between[0] == 1 ? " time" : " times") + ", you've killed them " + between[1]);
		MutableComponent line = Component.literal(killer.getPlainTextName() + " killed you" + (weapon.isEmpty() ? "" : " with " + weapon.getHoverName().getString()) + ". They had " + hearts(killer.getHealth()) + " left.").withStyle(ChatFormatting.GRAY);
		if (!more.isEmpty()) line.append(Component.literal(" [More]").withStyle(st -> st.withColor(ChatFormatting.DARK_AQUA).withHoverEvent(new net.minecraft.network.chat.HoverEvent.ShowText(Component.literal(String.join("\n", more))))));
		player.sendSystemMessage(line);
	}

	/** Someone's name in the color of their side, so a line about them reads at a glance. */
	private MutableComponent nameOf(Contestant c) {
		return Component.literal(c.name).withStyle(c.camp == Camp.INFECTED ? ChatFormatting.DARK_GREEN : secret() ? ChatFormatting.WHITE : play != null && c.camp != null ? c.camp.color() : settings.teams > 0 && c.team >= 0 ? TEAM_CHAT.get(c.team) : ChatFormatting.WHITE);
	}

	/** Like "\u2620 Friend2 took out Friend1  -  out, 2 left  First blood!". */
	private Component deathLine(Contestant c, String killerName, Component how, List<String> shouts) {
		MutableComponent line = Component.literal("\u2620 ").withStyle(ChatFormatting.DARK_GRAY);
		Contestant killer = killerName == null ? null : contestants.values().stream().filter(o -> o.name.equals(killerName)).findFirst().orElse(null);
		if (killerName != null) line.append(killer == null ? Component.literal(killerName).withStyle(ChatFormatting.WHITE) : nameOf(killer)).append(Component.literal(" killed ").withStyle(ChatFormatting.GRAY)).append(nameOf(c));
		else line.append(c.deathNote == null ? Component.literal(c.name + " died").withStyle(ChatFormatting.GRAY) : Component.empty().append(c.deathNote).withStyle(ChatFormatting.GRAY));
		String note = killerName != null || c.deathNote == null ? "" : c.deathNote.getString();
		c.deathNote = null;
		if (c.lives == 0) {
			long left = contestants.values().stream().filter(o -> o.lives > 0).count();
			line.append(Component.literal("  Out").withStyle(ChatFormatting.RED, ChatFormatting.BOLD)).append(Component.literal(left > 1 ? ", " + left + " left" : "").withStyle(ChatFormatting.GRAY));
		} else if (settings.usesLives()) line.append(Component.literal("  " + c.lives + (c.lives == 1 ? " life left" : " lives left")).withStyle(c.lives == 1 ? ChatFormatting.RED : ChatFormatting.DARK_GRAY));
		line.append(shouts(shouts));
		ServerPlayer by = killer == null ? null : player(killer), gone = player(c);
		ItemStack weapon = by == null ? ItemStack.EMPTY : by.getMainHandItem();
		line = Mark.on(line, Mark.kill(killerName == null ? "" : killerName, killer == null ? "" : killer.id.toString(), killer == null ? 0xFFFFFF : colorIn(nameOf(killer)), c.name, c.id.toString(), colorIn(nameOf(c)),
			weapon.isEmpty() ? "" : net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(weapon.getItem()).toString(), by == null || gone == null || by.level() != gone.level() ? 0 : Math.round(by.distanceTo(gone)), c.lives == 0,
			shouts.isEmpty() ? "" : capital(String.join(", ", shouts)) + "!", note));
		if (how != null) line.withStyle(st -> st.withHoverEvent(new net.minecraft.network.chat.HoverEvent.ShowText(how)));
		return line;
	}

	private static int colorIn(Component text) {
		return text.getStyle().getColor() == null ? 0xFFFFFF : text.getStyle().getColor().getValue();
	}

	private static Component shouts(List<String> shouts) {
		return shouts.isEmpty() ? Component.empty() : Component.literal("  " + capital(String.join(", ", shouts)) + "!").withStyle(ChatFormatting.GOLD);
	}

	static String capital(String text) {
		return text.isEmpty() ? text : Character.toUpperCase(text.charAt(0)) + text.substring(1);
	}

	public void onDeath(ServerPlayer player) {
		Contestant c = contestants.get(player.getUUID());
		if (phase != Phase.FIGHT || c == null || c.lives <= 0) return;
		if (!freeDeath(c)) c.lives--;
		c.diedAt = player.position();
		c.deaths++;
		c.combo = 0;
		feel.blow();
		feel.calm(c.id);
		owner.sneaky.died(player);
		replays.knockedOut();
		twists.onDeath(player);
		perks.onDeath(c, player);
		heroes.onDeath(c);
		// A small puff of soul flames where they fell, so everyone nearby sees it happen.
		String effect = !secret() && player.getKillCredit() instanceof ServerPlayer k && k != player ? prefs.shown(k.getUUID(), Prefs.Pref.KILL) : "Souls";
		wardrobe.kill(player.level(), player.position().add(0, 1, 0), effect, player);
		c.backAt = 0;
		recaps.down(c, player.getKillCredit() instanceof ServerPlayer k && contestants.containsKey(k.getUUID()) ? k : null, player.getKillCredit() instanceof ServerPlayer k ? k.getMainHandItem() : null);
		boolean wasJuggernaut = c.id.equals(juggernaut);
		if (wasJuggernaut) juggernaut = null;
		String killerName = null;
		int run = c.streak;
		List<String> shouts = List.of();
		// Hovering over the line in chat shows how it happened.
		Component killHow = null;
		if (player.getKillCredit() instanceof ServerPlayer killer) {
			if (killer != player) {
				killerName = killer.getPlainTextName();
				ItemStack weapon = killer.getMainHandItem();
				int far = (int) Math.round(killer.distanceTo(player));
				killHow = Component.literal((weapon.isEmpty() ? "With their fists" : "With " + weapon.getHoverName().getString()) + (far >= 10 && killer.level() == player.level() ? ", from " + far + " blocks away" : "")
					+ "\n" + killer.getPlainTextName() + " had " + hearts(killer.getHealth()) + " left");
				recap(c, player, killer, weapon);
			}
			shouts = creditKill(killer, c);
			if (killer != player) moment(killer, player, c, run);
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
		if (run >= 3 && settings.shoutOuts && killerName != null) {
			shouts = new ArrayList<>(shouts);
			shouts.add("ended a streak of " + run);
		}
		c.streak = 0;
		// Everyone who helped in the last 10 seconds, apart from whoever got the kill, gets an assist.
		UUID gotIt = player.getKillCredit() instanceof ServerPlayer k ? k.getUUID() : null;
		c.hurtBy.forEach((who, when) -> {
			Contestant helper = contestants.get(who);
			if (helper == null || who.equals(gotIt) || clock - when > 200 || !helper.against(c)) return;
			helper.assists++;
			ServerPlayer hp = player(helper);
			if (hp != null) flash(hp, Component.literal("Assist on " + c.name).withStyle(ChatFormatting.YELLOW));
		});
		c.hurtBy.clear();
		c.takenFrom.clear();
		if (!secret()) bots.died(c.id, gotIt);
		// They come back with full health, so what anyone did to them before doesn't count for the recap any more.
		contestants.values().forEach(o -> o.dealtTo.remove(c.id));
		if (c.camp == Camp.SURVIVORS) infect(c, clock);
		if (play != null) play.onDown(c, player);
		if (!secret()) graves.dig(c, player);
		if (settings.glowDrops) dropsAt.add(new Drop(player.level(), player.position(), clock));
		if (settings.lightning) flash(player.level(), player.position());
		if (c.lives == 0) {
			c.outAt = clock;
			long left = contestants.values().stream().filter(o -> o.lives > 0).count();
			boolean again = pit.takes(c, sidesAlive().size());
			if (again) player.sendSystemMessage(Component.literal("You're out, but you get a second chance: ").withStyle(ChatFormatting.LIGHT_PURPLE).append(Component.literal("beat the next player who's out to get back in.").withStyle(ChatFormatting.GRAY)));
			else player.sendSystemMessage(Component.literal("You're out. Fly around and watch" + (left > 1 ? ", " + left + " still in." : ".")).withStyle(ChatFormatting.GRAY));
			// Everyone for themselves: where they ended up, right away.
			if (!again && settings.teams == 0 && c.camp == null && contestants.size() >= 3 && left >= 1 && lastOneWins())
				flash(player, Component.literal("You came " + ordinal((int) left + 1) + " of " + contestants.size()).withStyle(ChatFormatting.GOLD));
			if (settings.followKiller && player.getKillCredit() instanceof ServerPlayer killer && killer != player) follow.put(c.id, new Follow(killer.getUUID(), clock + 30));
			offerWatching(player);
			if (c.king) broadcast(Component.literal("The king of the " + teamNames.of(c.team) + " is dead! They can't respawn any more.").withStyle(TEAM_CHAT.get(c.team), ChatFormatting.BOLD));
			if (settings.bigMoments && !again && !pit.running()) bigMoment(c);
		}
		// Teammates hear it right away, above the hotbar, so they know they're a player down.
		if (settings.teams > 0 && c.team >= 0) {
			boolean gone = c.lives <= 0;
			eachFighter((o, p) -> {
				if (o != c && o.team == c.team && p.isAlive()) flash(p, Component.literal(gone ? "Your teammate " + c.name + " is out" : "Your teammate " + c.name + " died").withStyle(TEAM_CHAT.get(c.team)));
			});
		}
		// Everyone reads what happened in one line. Someone going out is always worth telling.
		Component special = play == null ? null : play.deathText(c);
		if (special != null) {
			if (!special.getString().isEmpty()) broadcast(special);
		} else if (settings.killFeed || c.lives == 0) broadcast(deathLine(c, killerName, killHow, shouts));
		showBoard();
	}

	/** Whether the round is simply about being the last one in. */
	private boolean lastOneWins() {
		return settings.goal == Settings.Goal.LAST_STANDING || settings.goal == Settings.Goal.SKYWARS || settings.goal.kind == Settings.Goal.Kind.PARTY && !settings.endless();
	}

	/** The final two get a title, and whoever is the last one left on a team hears it. */
	private void bigMoment(Contestant out) {
		if (secret()) return;
		List<Contestant> in = contestants.values().stream().filter(o -> o.lives > 0).toList();
		boolean alone = settings.teams == 0 && contestants.values().stream().allMatch(o -> o.camp == null);
		if (alone && in.size() == 2 && contestants.size() > 2 && lastOneWins()) {
			title(Component.literal("Final two").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Component.literal(in.get(0).name + " vs " + in.get(1).name), 50);
			tunes.showdown();
			sound(SoundEvents.NOTE_BLOCK_BELL.value(), 1);
			return;
		}
		if (alone) return;
		List<Contestant> mates = contestants.values().stream().filter(o -> side(o).equals(side(out))).toList();
		List<Contestant> left = mates.stream().filter(o -> o.lives > 0).toList();
		if (mates.size() > 1 && left.size() == 1 && sidesAlive().size() > 1) {
			ServerPlayer last = player(left.getFirst());
			if (last == null) return;
			last.sendSystemMessage(Component.literal("You're the last one on your team!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
			soundFor(last, SoundEvents.NOTE_BLOCK_BELL.value(), 1.2f);
		}
	}

	private final Set<ItemStack> warnedWear = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
	private final Map<UUID, Integer> arrowsSeen = new HashMap<>();
	private final Set<UUID> warnedHungry = new HashSet<>();

	/** A quiet word before something goes wrong: gear about to break, the last arrows, hunger, the border. */
	private void warn(ServerPlayer p) {
		for (net.minecraft.world.entity.EquipmentSlot slot : List.of(net.minecraft.world.entity.EquipmentSlot.MAINHAND, net.minecraft.world.entity.EquipmentSlot.HEAD,
			net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET)) {
			ItemStack stack = p.getItemBySlot(slot);
			if (stack.isEmpty() || !stack.isDamageableItem() || stack.getMaxDamage() < 40) continue;
			int left = stack.getMaxDamage() - stack.getDamageValue();
			if (left > stack.getMaxDamage() / 10 || !warnedWear.add(stack)) continue;
			flash(p, Component.literal("Your " + stack.getHoverName().getString() + " is about to break").withStyle(ChatFormatting.YELLOW));
			soundFor(p, SoundEvents.NOTE_BLOCK_BASS.value(), 0.8f);
			return;
		}
		ItemStack held = p.getMainHandItem();
		if (held.is(Items.BOW) || held.is(Items.CROSSBOW)) {
			int arrows = p.getInventory().countItem(Items.ARROW) + p.getInventory().countItem(Items.SPECTRAL_ARROW) + p.getInventory().countItem(Items.TIPPED_ARROW);
			Integer before = arrowsSeen.put(p.getUUID(), arrows);
			if (before != null && arrows < before && arrows <= 3) {
				flash(p, Component.literal(arrows == 0 ? "Out of arrows" : arrows + (arrows == 1 ? " arrow left" : " arrows left")).withStyle(ChatFormatting.YELLOW));
				return;
			}
		}
		if (settings.hunger) {
			int food = p.getFoodData().getFoodLevel();
			if (food > 6) warnedHungry.remove(p.getUUID());
			else if (warnedHungry.add(p.getUUID())) {
				flash(p, Component.literal("You're hungry. Eat to heal").withStyle(ChatFormatting.YELLOW));
				return;
			}
		}
		if (settings.borderMinutes > 0 && p.level() == arenaLevel()) {
			WorldBorder border = arenaLevel().getWorldBorder();
			double inside = border.getSize() / 2 - Math.max(Math.abs(p.getX() - border.getCenterX()), Math.abs(p.getZ() - border.getCenterZ()));
			if (inside < 6) flash(p, Component.literal("The border is close. Move toward the middle").withStyle(ChatFormatting.RED));
		}
	}

	/** Armor picked up goes on by itself when that slot is empty. */
	private void putOnArmor(ServerPlayer p) {
		net.minecraft.world.entity.player.Inventory inventory = p.getInventory();
		for (int i = 0; i < 36; i++) {
			ItemStack stack = inventory.getItem(i);
			if (stack.isEmpty() || Goals.isPartOfGoal(stack)) continue;
			net.minecraft.world.item.equipment.Equippable worn = stack.get(DataComponents.EQUIPPABLE);
			if (worn == null || worn.slot().getType() != net.minecraft.world.entity.EquipmentSlot.Type.HUMANOID_ARMOR || !p.getItemBySlot(worn.slot()).isEmpty()) continue;
			// A carved pumpkin or a head is worn too, but nobody wants that by surprise.
			if (worn.slot() == net.minecraft.world.entity.EquipmentSlot.HEAD && !stack.isDamageableItem()) continue;
			// Armor that can't be taken off again is left for them to choose.
			if (net.minecraft.world.item.enchantment.EnchantmentHelper.has(stack, net.minecraft.world.item.enchantment.EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE)) continue;
			p.setItemSlot(worn.slot(), stack.copy());
			inventory.setItem(i, ItemStack.EMPTY);
			flash(p, Component.literal("Put on " + stack.getHoverName().getString()).withStyle(ChatFormatting.GREEN));
			return;
		}
	}

	/** For /here: your team hears where you are, and how far that is from each of them. */
	public String shareSpot(ServerPlayer player) {
		Contestant c = contestants.get(player.getUUID());
		if (!phase.running() || settings.teams == 0 || c == null || c.team < 0) return "You need a team for that.";
		if (refuses(player, Limit.CHAT)) return null;
		BlockPos at = player.blockPosition();
		eachContestant((o, p) -> {
			if (o.team != c.team) return;
			String far = p == player ? "" : p.level() == player.level() ? " (" + Math.round(p.distanceTo(player)) + " blocks from you)" : "";
			p.sendSystemMessage(Component.literal("[" + TEAM_NAMES.get(c.team) + " team] " + c.name + " is here: ").withStyle(TEAM_CHAT.get(c.team))
				.append(Component.literal(at.getX() + ", " + at.getY() + ", " + at.getZ() + far).withStyle(ChatFormatting.WHITE)));
		});
		return null;
	}

	/** Above and below the list of players you see when you hold Tab: what's being played, and how it stands. */
	private void showTabInfo(String time) {
		long in = contestants.values().stream().filter(c -> c.lives > 0).count();
		Component header = Component.literal("Matchpoint").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
			.append(Component.literal("\n" + (matchRunning ? match.label() + ": " : "") + settings.goal.label + (settings.map == ArenaMap.VOTE ? ", map vote" : " on " + settings.map.label)).withStyle(ChatFormatting.AQUA))
			.append(Component.literal(phase == Phase.FIGHT && !twists.title().isEmpty() ? "\n" + twists.title() : "").withStyle(ChatFormatting.LIGHT_PURPLE));
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			Contestant c = contestants.get(p.getUUID());
			String you = standing(c);
			long watching = server.getPlayerList().getPlayers().stream().filter(o -> o.isSpectator() && !contestants.containsKey(o.getUUID())).count();
			// How far the border is, once it's closing in.
			String edge = "";
			if (phase == Phase.FIGHT && settings.borderMinutes > 0 && c != null && c.lives > 0 && p.level() == arenaLevel()) {
				WorldBorder border = arenaLevel().getWorldBorder();
				double inside = border.getSize() / 2 - Math.max(Math.abs(p.getX() - border.getCenterX()), Math.abs(p.getZ() - border.getCenterZ()));
				if (inside < 60) edge = "\nThe border is " + Math.max(0, Math.round(inside)) + " blocks away";
			}
			Coming next = next();
			Component footer = Component.literal((next == null ? "" : next.what + " in " + clockText(next.in) + "\n") + time + (phase == Phase.FIGHT ? ", " + in + " still in" : "") + (watching > 0 ? ", " + watching + " watching" : "")).withStyle(ChatFormatting.GRAY).append(Component.literal("\n" + you).withStyle(ChatFormatting.WHITE))
				.append(Component.literal(edge).withStyle(ChatFormatting.RED))
				.append(Component.literal("\n/mp me for your page").withStyle(ChatFormatting.DARK_GRAY));
			p.connection.send(new net.minecraft.network.protocol.game.ClientboundTabListPacket(header, footer));
			tabShown = true;
		}
	}

	private boolean tabShown;

	/** The owner's buttons in chat, for an owner without the mod, who has no panel to press them in. */
	private void ownerButtons(Component... buttons) {
		for (ServerPlayer o : server.getPlayerList().getPlayers()) {
			if (!mayControl(o) || ServerPlayNetworking.canSend(o, Net.StateMessage.TYPE)) continue;
			net.minecraft.network.chat.MutableComponent line = Component.literal("Owner: ").withStyle(ChatFormatting.GOLD);
			for (Component b : buttons) line.append(b).append(" ");
			o.sendSystemMessage(line);
		}
	}

	/** A button in chat. Run straight away, or only put in the chat box for something that can't be undone. */
	private static Component button(String label, String command, String hover, boolean run) {
		return Component.literal(label).withStyle(st -> st.withColor(run ? ChatFormatting.GREEN : ChatFormatting.RED)
			.withClickEvent(run ? new ClickEvent.RunCommand(command) : new ClickEvent.SuggestCommand(command)))
			.withStyle(st -> Hints.hover(st, run ? hover : "Then press Enter"));
	}

	/** How the round stands right now, in a few words, for the panel's status line and the menu. Empty when nothing is going on. */
	String liveLine() {
		long online = contestants.values().stream().filter(c -> player(c) != null).count();
		if (phase == Phase.GATHER) {
			long ready = contestants.values().stream().filter(c -> player(c) != null && c.ready).count();
			int limit = gatherLimit() == 0 ? 0 : gatherLimit() * 20 + extraTicks;
			return (limit > 0 ? clockText(Math.max(0, limit - clock)) + " left, " : "") + ready + " of " + online + " ready";
		}
		if (phase == Phase.FIGHT) {
			int limit = settings.fightMinutes * 1200 + (suddenDeath ? settings.suddenSeconds * 20 : 0);
			long in = contestants.values().stream().filter(c -> c.lives > 0).count();
			return (limit > 0 ? clockText(Math.max(0, limit - clock)) + " left" : clockText(clock) + " in") + ", " + in + " still in" + (paused ? ", paused" : "");
		}
		if (phase == Phase.BUILDING) return "building " + settings.map.label;
		if (phase == Phase.COUNTDOWN) return "about to start";
		if (phase == Phase.RESTORING) return "resetting the world";
		if (nextRoundIn > 0) return "Next round in " + clockText(nextRoundIn);
		return "";
	}

	/** How a player is doing right now, in a few words, for Tab and their own page. */
	String standing(Contestant c) {
		return c == null ? "You're watching" : phase == Phase.GATHER ? c.ready ? "You're ready" : "Not ready yet. Type /ready when you are" : phase != Phase.FIGHT ? "Get ready" : c.lives <= 0 ? "You're out"
			: c.kills + (c.kills == 1 ? " kill" : " kills") + (c.assists > 0 ? ", " + c.assists + (c.assists == 1 ? " assist" : " assists") : "") + (c.streak >= 2 ? ", " + c.streak + " in a row" : "")
			+ (settings.usesLives() ? ", " + c.lives + (c.lives == 1 ? " life" : " lives") : "");
	}

	private void clearTabInfo() {
		if (!tabShown) return;
		tabShown = false;
		server.getPlayerList().broadcastAll(new net.minecraft.network.protocol.game.ClientboundTabListPacket(Component.empty(), Component.empty()));
	}

	void headsUp(String text) {
		server.getPlayerList().getPlayers().forEach(p -> flash(p, Component.literal(text).withStyle(ChatFormatting.YELLOW)));
		sound(SoundEvents.NOTE_BLOCK_BIT.value(), 1.2f);
	}

	/** What the bar calls the reset that's running. */
	private String restoringWhat = "Resetting the world";

	/** Who already heard that their items are all picked. */
	private final Set<UUID> fullNoted = new HashSet<>();

	/** Since when some, but not all, have been ready while gathering without a time limit. */
	private int almostReadySince = -1;

	/** How the round ended for each player, for under the winner's name. */
	private final Map<UUID, String> roundEnd = new HashMap<>();

	/** A one-off message above the hotbar, like a hit or a warning. It stays readable for 2 seconds before ongoing lines come back. */
	/** Whatever happens to them now counts as someone's doing, like being pushed off an edge. */
	void blame(ServerPlayer victim, ServerPlayer by) {
		victim.setLastHurtByMob(by);
		Contestant c = contestants.get(victim.getUUID());
		if (c != null) c.hurtBy.put(by.getUUID(), clock);
	}

	// What someone does while they play, for goals with rules about it

	private Contestant playing(ServerPlayer p) {
		if (play == null || phase != Phase.FIGHT || paused) return null;
		Contestant c = contestants.get(p.getUUID());
		return c != null && fighting(c, p) ? c : null;
	}

	/** Whether the game may break this block the normal way. */
	public boolean onBreak(ServerPlayer p, BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
		Contestant c = playing(p);
		return c == null || play.breaks(c, p, pos, state);
	}

	/** True when right-clicking this block was all there is to it. */
	public boolean onClick(ServerPlayer p, BlockPos pos) {
		Contestant c = playing(p);
		return c != null && play.clicks(c, p, pos, p.level().getBlockState(pos));
	}

	/** True when using this item was all there is to it. */
	public boolean onUse(ServerPlayer p, ItemStack held) {
		Contestant c = playing(p), me = contestants.get(p.getUUID());
		// Lucky blocks also come in plain fights, which have no rules of their own.
		if (Lucky.is(held) && phase == Phase.FIGHT && !paused && me != null && fighting(me, p)) {
			lucky.open(p, held);
			return true;
		}
		return c != null && !held.isEmpty() && play.uses(c, p, held);
	}

	public void onKnock(ServerPlayer p, BlockPos pos) {
		Contestant c = playing(p);
		if (c != null) play.knocks(c, p, pos);
	}

	/** What right-clicking a block with something in hand comes to: null for nothing special. */
	public Boolean onUseOn(ServerPlayer p, net.minecraft.world.InteractionHand hand, net.minecraft.world.phys.BlockHitResult hit) {
		Contestant c = playing(p);
		return c == null ? null : play.usesOn(c, p, hand, hit);
	}

	/** True when clicking this was all there is to it. */
	public boolean onMeet(ServerPlayer p, Entity who) {
		Contestant c = playing(p);
		return c != null && play.meets(c, p, who);
	}

	/** Whether these two can't hurt each other, because one of them belongs to the other's side. */
	public boolean spares(Entity who, Entity by) {
		return heroes.spares(who, by) || by != null && play != null && phase == Phase.FIGHT && play.spares(who, by);
	}

	/** What a mob does may count for whoever it belongs to. */
	public void credit(ServerPlayer victim, Mob by) {
		heroes.credit(victim, by);
		if (play != null && phase == Phase.FIGHT) play.credit(victim, by);
	}

	public boolean mayDrop(ItemStack stack) {
		return play == null || phase != Phase.FIGHT || play.mayDrop(stack);
	}

	public boolean fightsOldWay(ServerPlayer p, Entity target) {
		return combat.between(p, target);
	}

	public boolean criticalNow(ServerPlayer p, Entity target) {
		return combat.critical(p, target);
	}

	public void onProjectile(net.minecraft.world.entity.projectile.Projectile what, net.minecraft.world.phys.HitResult hit) {
		Guard.run("something thrown", () -> projectile(what, hit));
	}

	private void projectile(net.minecraft.world.entity.projectile.Projectile what, net.minecraft.world.phys.HitResult hit) {
		combat.onProjectile(what, hit);
		snow.lands(what, hit);
		if (play != null && phase == Phase.FIGHT) play.lands(what, hit);
	}

	/** Whether what someone types belongs to the game itself. */
	public boolean typed(ServerPlayer p, String text) {
		Contestant c = play == null || phase != Phase.FIGHT ? null : contestants.get(p.getUUID());
		return c != null && fighting(c, p) && play.says(c, p, text);
	}

	/** This side has won, as soon as everything that happens now is over. */
	void champion(Object side) {
		pendingWinner = Optional.of(side);
		feel.blow();
	}

	/** Someone broke a bed. */
	void bedBroken(Contestant by) {
		flash(player(by), Component.literal("Bed destroyed!").withStyle(ChatFormatting.GREEN));
	}

	public void onSwing(ServerPlayer p) {
		Guard.run("a swing", () -> swing(p));
	}

	private void swing(ServerPlayer p) {
		replays.onSwing(p);
		Contestant c = playing(p);
		if (c != null) play.swings(c, p);
		snow.swing(p);
	}

	void flash(ServerPlayer p, Component text) {
		hud.moment(p, text);
	}

	/** An ongoing line above the hotbar about the goal, like the ring or the item count. */
	void steady(ServerPlayer p, Component text) {
		hud.ongoing(p, Hud.Line.GOAL, text);
	}

	void steady(ServerPlayer p, Hud.Line line, Component text) {
		hud.ongoing(p, line, text);
	}

	/** When the last tick someone got hurt by another player. */
	private int lastHit;

	/**
	 * When only a few are left and nobody has found anyone for a while, each of them sees which way the nearest
	 * enemy is, so a round doesn't end in hide and seek.
	 */
	private void pointTheWay() {
		if (phase != Phase.FIGHT || clock - Math.max(lastHit, settings.graceSeconds * 20) < 45 * 20) return;
		List<Contestant> in = fighters();
		if (in.size() < 2 || in.size() > 3) return;
		for (Contestant c : in) {
			ServerPlayer p = player(c);
			ServerPlayer nearest = null;
			for (Contestant o : in) {
				ServerPlayer e = player(o);
				if (e == null || !c.against(o) || e.level() != p.level()) continue;
				if (nearest == null || e.distanceToSqr(p) < nearest.distanceToSqr(p)) nearest = e;
			}
			if (nearest == null) continue;
			flash(p, Component.literal("Can't find anyone? " + nearest.getPlainTextName() + " is " + Math.round(nearest.distanceTo(p)) + " blocks " + direction(p.position(), nearest.position())).withStyle(ChatFormatting.LIGHT_PURPLE));
		}
	}

	/** What can't be taken this round, as one line to hover over. Leaves out what nobody could take anyway. */
	private Optional<Component> bannedNote() {
		List<String> ids = settings.items.stream().filter(id -> settings.listMode != Settings.ListMode.BAN || !ItemGroups.OPERATOR_ITEMS.contains(id)).sorted().toList();
		if (ids.isEmpty()) return Optional.empty();
		boolean ban = settings.listMode == Settings.ListMode.BAN;
		List<String> names = ids.stream().map(id -> {
			String path = id.substring(id.indexOf(':') + 1).replace('_', ' ');
			return Character.toUpperCase(path.charAt(0)) + path.substring(1);
		}).toList();
		String shown = String.join(", ", names.subList(0, Math.min(30, names.size()))) + (names.size() > 30 ? " and " + (names.size() - 30) + " more" : "");
		return Optional.of(Component.literal(ban ? names.size() + (names.size() == 1 ? " item is" : " items are") + " banned this round " : "Only " + names.size() + (names.size() == 1 ? " item is" : " items are") + " allowed this round ").withStyle(ChatFormatting.GRAY)
			.append(Component.literal("[Which?]").withStyle(st -> st.withColor(ChatFormatting.YELLOW).withHoverEvent(new net.minecraft.network.chat.HoverEvent.ShowText(Component.literal(shown))))));
	}

	/** One line on how a goal works. */
	static Component howToPlay(Settings.Goal goal) {
		return Component.literal("How to play " + goal.label + ": ").withStyle(ChatFormatting.AQUA).append(Component.literal(goal.help).withStyle(ChatFormatting.GRAY));
	}

	/** For /matchpoint how: the goal being played, or the one that's chosen. */
	public void tellHow(ServerPlayer player) {
		Settings.Goal goal = phase.running() ? settings.goal : menus.goalFor(player);
		player.sendSystemMessage(goal == Settings.Goal.RANDOM ? Component.literal("Surprise me: a different game every round.").withStyle(ChatFormatting.GRAY) : howToPlay(goal));
		if (phase.running()) player.sendSystemMessage(Component.literal("This round: ").withStyle(ChatFormatting.DARK_AQUA).append(Component.literal(settings.summary()).withStyle(ChatFormatting.GRAY)));
		else {
			// Between games, what the next one would be.
			Settings next = menus.startSettings();
			if (next != null) player.sendSystemMessage(Component.literal("The next game: ").withStyle(ChatFormatting.DARK_AQUA).append(Component.literal(next.summary()).withStyle(ChatFormatting.GRAY)));
		}
	}

	/** Where someone died, so what they dropped can glow. */
	private record Drop(net.minecraft.server.level.ServerLevel level, Vec3 at, int when) {
	}

	private final List<Drop> dropsAt = new ArrayList<>();
	private final Map<net.minecraft.world.entity.item.ItemEntity, Integer> glowingDrops = new HashMap<>();

	/** The items show up a moment after the death, then glow for 30 seconds. */
	private void tickDrops() {
		for (java.util.Iterator<Drop> it = dropsAt.iterator(); it.hasNext();) {
			Drop d = it.next();
			if (clock < d.when() + 2) continue;
			it.remove();
			for (var item : d.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(d.at(), d.at()).inflate(4), e -> e.getAge() < 100)) {
				item.setGlowingTag(true);
				glowingDrops.put(item, clock + 600);
			}
		}
		glowingDrops.entrySet().removeIf(e -> {
			if (e.getKey().isAlive() && clock < e.getValue()) return false;
			if (e.getKey().isAlive()) e.getKey().setGlowingTag(false);
			return true;
		});
	}

	/** Watching is easy: the view moves on when the one you watch is out, it's never too dark, and nobody gets lost. */
	private void tickWatchers() {
		ServerLevel level = arenaLevel();
		List<ServerPlayer> fighting = new ArrayList<>();
		eachFighter((c, p) -> {
			if (c.lives > 0 && p.isAlive() && !p.isSpectator()) fighting.add(p);
		});
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			if (!p.isSpectator() || replays.playing()) continue;
			// Right after being knocked out, the view goes to whoever did it for a moment.
			Follow pending = follow.get(p.getUUID());
			if (pending != null && clock >= pending.at()) {
				follow.remove(p.getUUID());
				ServerPlayer killer = server.getPlayerList().getPlayer(pending.who());
				if (killer != null && fighting.contains(killer) && p.getCamera() == p && watch(p, killer.getPlainTextName()) == null) {
					flash(p, Component.literal("Watching " + killer.getPlainTextName() + ", who got you. Sneak to fly free").withStyle(ChatFormatting.AQUA));
					continue;
				}
			}
			boolean ownerWatching = p.getUUID().equals(owner.watchedBy());
			if (p.getCamera() instanceof ServerPlayer seen && seen != p && !ownerWatching && (!seen.isAlive() || seen.isSpectator() || !fighting.contains(seen))) {
				ServerPlayer next = fighting.stream().filter(f -> f != p).findFirst().orElse(null);
				p.setCamera(next == null ? p : next);
				if (next != null) flash(p, Component.literal("Now watching " + next.getPlainTextName() + ". /watch next to switch").withStyle(ChatFormatting.AQUA));
			} else if (p.getCamera() instanceof ServerPlayer seen && seen != p && clock % 40 == 0) {
				// How the one you watch is doing, now and then.
				Contestant sc = contestants.get(seen.getUUID());
				steady(p, Hud.Line.WATCHING, Component.literal("Watching " + seen.getPlainTextName() + "  ").withStyle(ChatFormatting.AQUA)
					.append(Component.literal("\u2764 " + halves(seen.getHealth())).withStyle(ChatFormatting.RED))
					.append(Component.literal(sc == null ? "" : "  " + sc.kills + (sc.kills == 1 ? " kill" : " kills") + (sc.streak >= 2 ? ", " + sc.streak + " in a row" : "")
						+ (settings.usesLives() ? ", " + sc.lives + (sc.lives == 1 ? " life" : " lives") : "")).withStyle(ChatFormatting.GRAY)));
			}
			if (settings.watcherNightVision && clock % 100 == 0) p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 400, 0, false, false));
			if (!mayControl(p) && p.level() == level && p.getCamera() == p && p.distanceToSqr(Vec3.atCenterOf(center)) > 300 * 300) {
				p.teleportTo(level, center.getX() + 0.5, center.getY() + 20, center.getZ() + 0.5, java.util.Set.of(), p.getYRot(), 30, true);
				flash(p, Component.literal("Back to the fight").withStyle(ChatFormatting.GRAY));
			}
		}
	}

	/** Whoever is out can click a name to watch through that player's eyes. */
	/** When each watcher last cheered or threw something. */
	private final Map<UUID, Integer> cheered = new HashMap<>();

	/** Whoever watches has something to do: cheer for someone, or throw a tomato that does nothing at all. */
	String cheer(ServerPlayer from, String name, boolean tomato) {
		Contestant me = contestants.get(from.getUUID());
		if (!settings.cheers || secret() || settings.goal.kind == Settings.Goal.Kind.SECRETS) return "Cheering is off in this game.";
		if (phase != Phase.FIGHT || me != null && fighting(me, from) || pit.has(from.getUUID())) return "You can only do that while watching a fight.";
		if (server.getTickCount() - cheered.getOrDefault(from.getUUID(), -1000) < 50) return "One at a time!";
		ServerPlayer to = null;
		if (!name.isEmpty()) to = server.getPlayerList().getPlayerByName(name);
		else if (from.getCamera() instanceof ServerPlayer seen && seen != from) to = seen;
		if (to == null && name.isEmpty()) to = fighters().stream().map(this::player).filter(java.util.Objects::nonNull).min(Comparator.comparingDouble(p -> p.distanceToSqr(from))).orElse(null);
		Contestant c = to == null ? null : contestants.get(to.getUUID());
		if (c == null || !fighting(c, to)) return name.isEmpty() ? "Nobody is fighting right now." : name + " isn't in the fight.";
		cheered.put(from.getUUID(), server.getTickCount());
		ServerLevel level = to.level();
		if (tomato) {
			level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, MapBuilder.state("red_wool")), to.getX(), to.getY() + 1.5, to.getZ(), 30, 0.25, 0.25, 0.25, 0.1);
			level.playSound(null, to.getX(), to.getY(), to.getZ(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 0.7f, 1.3f);
			flash(to, Component.literal(from.getPlainTextName() + " threw a tomato at you!").withStyle(ChatFormatting.RED));
		} else {
			level.sendParticles(net.minecraft.core.particles.ParticleTypes.NOTE, to.getX(), to.getY() + 2.2, to.getZ(), 8, 0.4, 0.3, 0.4, 1);
			level.playSound(null, to.getX(), to.getY(), to.getZ(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 0.6f, 1.5f);
			flash(to, Component.literal(from.getPlainTextName() + " cheers for you!").withStyle(ChatFormatting.LIGHT_PURPLE));
		}
		Mark.tell(from, Component.literal(tomato ? "Splat! Right on " + to.getPlainTextName() : "You cheer for " + to.getPlainTextName()).withStyle(tomato ? ChatFormatting.RED : ChatFormatting.LIGHT_PURPLE));
		return null;
	}

	private void offerWatching(ServerPlayer player) {
		List<ServerPlayer> still = new ArrayList<>();
		eachFighter((c, p) -> {
			if (p != player && c.lives > 0) still.add(p);
		});
		if (still.isEmpty()) return;
		net.minecraft.network.chat.MutableComponent line = Component.literal("Watch someone: ").withStyle(ChatFormatting.GRAY);
		for (ServerPlayer p : still.subList(0, Math.min(8, still.size()))) {
			Contestant pc = contestants.get(p.getUUID());
			String how = "\u2764 " + halves(p.getHealth()) + (pc == null ? "" : ", " + pc.kills + (pc.kills == 1 ? " kill" : " kills"));
			line.append(Component.literal("[" + p.getPlainTextName() + "]").withStyle(st -> st.withColor(ChatFormatting.AQUA)
				.withClickEvent(new net.minecraft.network.chat.ClickEvent.RunCommand("/watch " + p.getPlainTextName()))
				.withHoverEvent(new net.minecraft.network.chat.HoverEvent.ShowText(Component.literal(how)))));
			line.append(" ");
		}
		line.append(Component.literal("[Next]").withStyle(st -> st.withColor(ChatFormatting.YELLOW)
			.withClickEvent(new net.minecraft.network.chat.ClickEvent.RunCommand("/watch next"))));
		if (still.size() > 2) line.append(" ").append(Component.literal("[Leader]").withStyle(st -> st.withColor(ChatFormatting.GOLD)
			.withClickEvent(new net.minecraft.network.chat.ClickEvent.RunCommand("/watch best"))));
		if (still.size() > 2) line.append(" ").append(Component.literal("[Auto]").withStyle(st -> Hints.hover(st.withColor(ChatFormatting.LIGHT_PURPLE), "Always shows the action")
			.withClickEvent(new net.minecraft.network.chat.ClickEvent.RunCommand("/watch auto"))));
		player.sendSystemMessage(line);
	}

	/** For the You page: the maps to vote on, who voted for what, and whether bets are open. */
	List<ArenaMap> ballot() {
		return phase == Phase.GATHER && settings.map == ArenaMap.VOTE ? ballot : List.of();
	}

	ArenaMap votedFor(UUID id) {
		return votes.get(id);
	}

	boolean takingBets() {
		return phase.running() && settings.bets && !settings.goal.together() && betsOpen() && contestants.size() >= 2;
	}

	UUID betOf(UUID id) {
		return bets.get(id);
	}

	boolean readyForNext(UUID id) {
		return breakReady.contains(id);
	}

	/** Who's in the round, for typing a name after /watch or /bet. */
	public List<String> playingNames() {
		return contestants.values().stream().filter(c -> phase != Phase.FIGHT || c.lives > 0).map(c -> c.name).toList();
	}

	/** For /watch on its own: everyone still in, to click. */
	public String watchList(ServerPlayer player) {
		if (replays.playing()) {
			replays.controls(player, false);
			return null;
		}
		if (phase != Phase.FIGHT) return "There's nobody to watch right now.";
		offerWatching(player);
		return null;
	}

	/** For /watch next: the next player who's still in, after whoever they watch now. */
	/** Whoever this is about: the one they watch, themselves, or whoever is closest. */
	private Contestant scene(ServerPlayer p) {
		Contestant own = contestants.get(p.getUUID());
		if (own != null && own.lives > 0 && p.isAlive() && !p.isSpectator()) return own;
		if (p.getCamera() instanceof ServerPlayer seen && seen != p && contestants.get(seen.getUUID()) instanceof Contestant c) return c;
		Contestant[] near = new Contestant[1];
		double[] least = {Double.MAX_VALUE};
		eachFighter((c, o) -> {
			double far = o.distanceToSqr(p);
			if (o.isSpectator() || far >= least[0]) return;
			least[0] = far;
			near[0] = c;
		});
		return near[0] != null ? near[0] : own;
	}

	/** Someone wants to see that again: it's in the best moments of this match. */
	String clip(ServerPlayer p) {
		if (phase != Phase.FIGHT || replaying()) return "You can clip things during a fight.";
		Contestant about = scene(p);
		String problem = about == null ? "There's nothing to clip right now." : replays.clip(p, about.id);
		if (problem != null) return problem;
		broadcast(Component.literal(p.getPlainTextName() + " clipped that!").withStyle(ChatFormatting.GRAY));
		for (ServerPlayer o : server.getPlayerList().getPlayers()) soundFor(o, SoundEvents.SPYGLASS_USE, 1.6f);
		return null;
	}

	public String watchNext(ServerPlayer player) {
		if (replays.playing()) return replays.lookNext(player);
		if (!player.isSpectator()) return "You can only do that when you're out or watching.";
		List<ServerPlayer> playing = new ArrayList<>();
		eachFighter((c, p) -> {
			if (p != player && c.lives > 0 && p.isAlive() && !p.isSpectator()) playing.add(p);
		});
		if (playing.isEmpty()) return "Nobody is playing right now.";
		int at = player.getCamera() instanceof ServerPlayer seen ? playing.indexOf(seen) : -1;
		ServerPlayer next = playing.get((at + 1) % playing.size());
		String problem = watch(player, next.getPlainTextName());
		if (problem == null) flash(player, Component.literal("Now watching " + next.getPlainTextName() + " (" + ((at + 1) % playing.size() + 1) + " of " + playing.size() + ")").withStyle(ChatFormatting.AQUA));
		return problem;
	}

	/** For /watch best: whoever is doing best, most kills first and then most damage. */
	public String watchBest(ServerPlayer player) {
		if (replays.playing()) return replays.look(player, "director");
		if (!player.isSpectator()) return "You can only do that when you're out or watching.";
		Contestant best = null;
		for (Contestant c : fighters()) {
			ServerPlayer p = player(c);
			if (p == null || p == player || p.isSpectator() || !p.isAlive()) continue;
			if (best == null || c.kills > best.kills || c.kills == best.kills && c.dealt > best.dealt) best = c;
		}
		if (best == null) return "Nobody is playing right now.";
		String problem = watch(player, best.name);
		if (problem == null) flash(player, Component.literal("Watching " + best.name + ", who's doing best: " + standing(best)).withStyle(ChatFormatting.AQUA));
		return problem;
	}

	/** Who lets the game choose whom they watch. */
	private final Set<UUID> autoWatch = new HashSet<>();
	private final Map<UUID, Integer> switchedAt = new HashMap<>();

	/** For /watch auto: always wherever the most is going on, like the picture on television. Again to stop. */
	public String watchAuto(ServerPlayer player) {
		if (replays.playing()) return replays.look(player, "director");
		if (!player.isSpectator()) return "You can only do that when you're out or watching.";
		if (!autoWatch.add(player.getUUID())) {
			watchFree(player);
			flash(player, Component.literal("You choose who to watch again").withStyle(ChatFormatting.GRAY));
			return null;
		}
		switchedAt.remove(player.getUUID());
		if (mostExciting(player) == null) return "Nobody is playing right now. It starts with the next fight.";
		player.sendSystemMessage(Component.literal("You now watch wherever the action is. ").withStyle(ChatFormatting.GRAY).append(Component.literal("[Stop]").withStyle(st -> st.withColor(ChatFormatting.AQUA).withClickEvent(new ClickEvent.RunCommand("/watch free")))));
		return null;
	}

	/** Whoever hit someone or got hit last, and of those the one who's closest to losing. */
	private Contestant mostExciting(ServerPlayer watcher) {
		Contestant best = null;
		double most = -1;
		for (Contestant c : fighters()) {
			ServerPlayer p = player(c);
			if (p == null || p == watcher || p.isSpectator() || !p.isAlive() || secret() && c.camp != null) continue;
			double now = Math.max(0, 200 - (clock - c.busyAt)) + (1 - p.getHealth() / p.getMaxHealth()) * 60 + c.kills * 4;
			if (now > most) {
				most = now;
				best = c;
			}
		}
		return best;
	}

	private void tickAutoWatch() {
		if (autoWatch.isEmpty() || clock % 10 != 0) return;
		for (UUID id : List.copyOf(autoWatch)) {
			ServerPlayer watcher = server.getPlayerList().getPlayer(id);
			if (watcher == null || !watcher.isSpectator()) {
				autoWatch.remove(id);
				continue;
			}
			boolean gone = !(watcher.getCamera() instanceof ServerPlayer seen) || seen == watcher || seen.isSpectator() || !seen.isAlive();
			// Long enough to follow what happens, unless there's nobody left to follow.
			if (!gone && clock - switchedAt.getOrDefault(id, -1000) < 120) continue;
			Contestant next = mostExciting(watcher);
			ServerPlayer to = next == null ? null : player(next);
			if (to == null || to == watcher.getCamera()) continue;
			switchedAt.put(id, clock);
			watch(watcher, next.name);
			autoWatch.add(id);
			flash(watcher, Component.literal(next.name).withStyle(ChatFormatting.AQUA).append(Component.literal("  " + standing(next)).withStyle(ChatFormatting.GRAY)));
		}
	}

	/** For /watch free: back to flying around on their own. */
	public String watchFree(ServerPlayer player) {
		if (replays.playing()) return replays.look(player, "free");
		autoWatch.remove(player.getUUID());
		if (!player.isSpectator()) return "You aren't watching anyone.";
		player.setCamera(player);
		return null;
	}

	/** For /watch: only someone who is watching anyway, and only someone who is playing. */
	public String watch(ServerPlayer player, String name) {
		if (replays.playing()) return replays.look(player, name);
		autoWatch.remove(player.getUUID());
		if (!player.isSpectator()) return "You can only do that when you're out or watching.";
		ServerPlayer target = find(name);
		if (target == null || target == player || target.isSpectator()) return "Nobody called " + name + " is playing right now.";
		if (target.level() != player.level() || target.distanceToSqr(player) > 64 * 64) player.teleportTo(target.level(), target.getX(), target.getY(), target.getZ(), java.util.Set.of(), player.getYRot(), player.getXRot(), true);
		player.setCamera(target);
		return null;
	}

	/** Counts a kill. What it gives is worth a word in the line about it: first blood, revenge, a streak. */
	List<String> creditKill(ServerPlayer killer, Contestant victim) {
		Contestant c = contestants.get(killer.getUUID());
		if (c == null || side(c).equals(side(victim))) return List.of();
		List<String> shouts = new ArrayList<>();
		c.kills++;
		if (secret()) {
			// Not a word that could give anyone away.
			statsOf(c).forEach(s -> s.kills++);
			play.onKill(c, victim);
			return shouts;
		}
		c.streak++;
		c.bestStreak = Math.max(c.bestStreak, c.streak);
		// A small sign that it counted. Goals with their own messages write over it.
		String toGo = settings.goal == Settings.Goal.MOST_KILLS && settings.killTarget > 0 ? ", " + c.kills + " of " + settings.killTarget : "";
		flash(killer, Component.literal("You killed " + victim.name + toGo + (c.streak >= 2 ? ", " + c.streak + " in a row" : "") + (killer.getHealth() <= 2 && killer.isAlive() ? ", close one!" : "")).withStyle(ChatFormatting.GOLD));
		wardrobe.killed(killer, c.streak);
		// Kills within 5 seconds of each other count up: double, triple, and so on.
		c.quickKills = clock - c.lastKillAt <= 100 ? c.quickKills + 1 : 1;
		c.lastKillAt = clock;
		if (c.quickKills == 2) c.doubles++;
		if (c.quickKills == 3) c.triples++;
		if (!firstBlood) c.firsts++;
		if (killer.isAlive() && killer.getHealth() <= 2) c.close++;
		ItemStack held = killer.getMainHandItem();
		c.weapons.merge(held.isEmpty() ? "" : net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(held.getItem()).getPath(), 1, Integer::sum);
		ServerPlayer gone = player(victim);
		if (gone != null && gone.level() == killer.level() && killer.distanceTo(gone) >= 12) c.longest = Math.max(c.longest, Math.round(killer.distanceTo(gone)));
		if (settings.shoutOuts && c.quickKills >= 2) {
			String what = switch (c.quickKills) {
				case 2 -> "Double kill";
				case 3 -> "Triple kill";
				case 4 -> "Quadruple kill";
				default -> c.quickKills + " in a row";
			};
			shouts.add(what.toLowerCase(java.util.Locale.ROOT));
			Mark.title(killer, Component.empty(), Component.literal(what + "!").withStyle(ChatFormatting.GOLD), 0, 30);
		}
		if (settings.shoutOuts) {
			if (!firstBlood) shouts.add("first blood");
			else if (victim.id.equals(c.nemesis)) shouts.add("revenge");
		}
		firstBlood = true;
		if (victim.id.equals(c.nemesis)) c.nemesis = null;
		victim.nemesis = c.id;
		statsOf(c).forEach(s -> {
			s.kills++;
			s.points += settings.pointsKill;
		});
		countDamage(c, victim.health);
		twists.onDamage(killer, null, victim.health);
		goals.onKill(c, victim);
		if (play != null) play.onKill(c, victim);
		events.onKill(c, victim);
		if (settings.goal == Settings.Goal.MOST_KILLS && settings.killTarget > 0
			&& contestants.values().stream().filter(o -> side(o).equals(side(c))).mapToInt(o -> o.kills).sum() >= settings.killTarget) pendingWinner = Optional.of(side(c));
		if (c.streak >= 3) shouts.add(c.streak + " in a row");
		if (settings.goal == Settings.Goal.ARMS_RACE) {
			c.levelKills++;
			boolean next = c.levelKills >= settings.killsPerWeapon;
			if (next) {
				c.levelKills = 0;
				c.level++;
			}
			if (!next) {
				int more = settings.killsPerWeapon - c.levelKills;
				flash(killer, Component.literal(more + (more == 1 ? " more kill" : " more kills") + " for the next weapon").withStyle(ChatFormatting.GREEN));
			} else if (c.level >= ladder.size()) {
				pendingWinner = Optional.of(side(c));
			} else if (fighting(c, killer)) {
				giveWeapon(c, killer);
				flash(killer, Component.literal("Weapon " + (c.level + 1) + " of " + ladder.size() + ": ").append(new ItemStack(ladder.get(c.level)).getHoverName()).withStyle(ChatFormatting.GREEN));
			}
		}
		if (!fighting(c, killer)) return shouts;
		twists.onKill(c, killer);
		perks.onKill(c, victim, killer);
		heroes.onKill(c);
		if (settings.bounty && victim.streak >= settings.bountyStreak) {
			int times = settings.bountyGrows ? victim.streak - settings.bountyStreak + 1 : 1;
			shouts.add("claims the bounty");
			for (int i = 0; i < Math.min(times, 64); i++) Stacks.read(settings.bountyItems, server.registryAccess()).forEach(item -> hand(killer, item));
		}
		if (settings.bounty && c.streak == settings.bountyStreak) broadcast(Component.literal("There's a bounty on " + c.name + "! Kill them for a reward.").withStyle(ChatFormatting.GOLD));
		reward(c, killer);
		return shouts;
	}

	/** What the settings give for a kill. */
	private void reward(Contestant c, ServerPlayer killer) {
		if (c.kills % settings.killEvery != 0) return;
		switch (settings.healing) {
			case NONE -> {
			}
			case SOME -> killer.heal(settings.healOnKill * 2);
			case FULL -> killer.setHealth(killer.getMaxHealth());
		}
		List<ItemStack> picked = settings.killItem.picked() ? Stacks.read(settings.killItems, server.registryAccess()) : List.of();
		switch (settings.killItem) {
			case NONE -> {
			}
			case PICKED -> picked.forEach(item -> hand(killer, item));
			case ONE_OF -> {
				if (!picked.isEmpty()) hand(killer, picked.get(killer.getRandom().nextInt(picked.size())));
			}
			case RANDOM -> {
				ItemStack item = itemRules.randomItem(killer.getRandom(), server.registryAccess());
				if (!item.isEmpty()) hand(killer, item);
			}
		}
		Holder<net.minecraft.world.effect.MobEffect> boost = switch (settings.killEffect) {
			case NONE -> null;
			case SPEED -> MobEffects.SPEED;
			case STRENGTH -> MobEffects.STRENGTH;
			case RESISTANCE -> MobEffects.RESISTANCE;
			case REGENERATION -> MobEffects.REGENERATION;
			case INVISIBILITY -> MobEffects.INVISIBILITY;
			case ABSORPTION -> MobEffects.ABSORPTION;
			case JUMP -> MobEffects.JUMP_BOOST;
		};
		if (boost != null) killer.addEffect(new MobEffectInstance(boost, settings.killEffectSeconds * 20, settings.killEffectLevel - 1));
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
			else if (clock % 10 == 0) steady(p, Hud.Line.BACK, Component.literal("Respawn in " + Mth.ceil((c.backAt - clock) / 20f)));
		});
	}

	private void comeBack(Contestant c, ServerPlayer player) {
		c.backAt = 0;
		Contestant at = safestSpot(c);
		Vec3 back = play == null ? null : play.backAt(c);
		moveTo(player, back != null ? back : at.spot, back != null ? yawTowards(back, Vec3.atBottomCenterOf(center)) : at.yaw);
		player.setGameMode(fightMode());
		prepareFighter(c, player);
		if (settings.goal == Settings.Goal.ARMS_RACE) giveWeapon(c, player);
		else if (c.camp == Camp.INFECTED) giveInfectedGear(player);
		else if (play != null && settings.goal.ownGear()) play.equip(c, player);
		else if (settings.afterDying == Settings.AfterDying.REFILL) setItems(player, c.gear);
		else if (settings.afterDying == Settings.AfterDying.DROP) itemRules.giveStarterGear(player);
		giveTracker(player);
		c.safeUntil = clock + settings.safeSeconds * 20;
		// A clear sign they're back in, and how many tries are left.
		boolean last = settings.usesLives() && c.lives == 1 && c.deaths > 0;
		Mark.title(player, Component.literal(last ? "Last life!" : "You're back!").withStyle(last ? ChatFormatting.RED : ChatFormatting.GREEN), Component.literal(last ? "One more and you're out" : settings.usesLives() ? c.lives + (c.lives == 1 ? " life left" : " lives left") : "Go get them").withStyle(ChatFormatting.GRAY), 0, last ? 35 : 25);
		soundFor(player, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.2f);
		if (paused) pausedAt.put(c.id, at.spot);
		if (suddenDeath) reveal(player);
		if (play != null) play.joined(c, player);
	}

	/** Up to the platform, with nothing but what's handed out there. */
	ServerPlayer enterPit(Contestant c, Vec3 at, float yaw) {
		ServerPlayer p = revive(player(c));
		follow.remove(c.id);
		resetPlayer(p);
		p.setGameMode(GameType.ADVENTURE);
		moveTo(p, at, yaw);
		combat.prepare(p);
		PlayerBackup.heal(p);
		return p;
	}

	/** Not this time. */
	void leavePit(Contestant c) {
		ServerPlayer p = player(c);
		if (p == null) return;
		p = revive(p);
		resetPlayer(p);
		c.diedAt = Vec3.atBottomCenterOf(center);
		watch(c, p);
	}

	/** Back into the round, with what they had at the start of it. */
	void backFromPit(Contestant c) {
		ServerPlayer p = player(c);
		if (p == null) return;
		c.lives = 1;
		c.outAt = -1;
		c.streak = 0;
		p = revive(p);
		resetPlayer(p);
		comeBack(c, p);
		if (settings.usesItems()) setItems(p, c.gear);
		giveTracker(p);
		showBoard();
	}

	boolean canPutIn(ServerPlayer player) {
		Contestant c = contestants.get(player.getUUID());
		return bracket() == null && phase == Phase.FIGHT && !pit.has(player.getUUID()) && (c == null || c.lives <= 0) && contestants.values().stream().anyMatch(o -> o.spot != null);
	}

	// For the owner

	void waveNow() {
		if (phase == Phase.FIGHT && !settings.goal.together()) goals.spawnWave();
	}

	boolean inSuddenDeath() {
		return suddenDeath;
	}

	void suddenDeathNow() {
		if (phase == Phase.FIGHT && !suddenDeath) startSuddenDeath();
	}

	/** Whoever is ahead wins. */
	void finishNow() {
		if (phase == Phase.FIGHT) finish(timeUpWinner());
	}

	/** A minute more or less to fight. Only for this round. */
	String changeTime(int minutes) {
		if (phase != Phase.FIGHT) return "You can only do that during a fight";
		if (play != null && play.addTime(minutes)) {
			broadcast(Component.literal(minutes > 0 ? "One more minute!" : "One minute less!").withStyle(ChatFormatting.YELLOW));
			sound(SoundEvents.NOTE_BLOCK_BELL.value(), 1);
			return minutes > 0 ? "Added a minute" : "Took off a minute";
		}
		if (settings.fightMinutes == 0) return "This round has no time limit";
		if (suddenDeath) return "It's too late for that: sudden death is on";
		int left = settings.fightMinutes * 1200 + minutes * 1200 - clock;
		if (left < 200) return "There's less than a minute left";
		settings.fightMinutes += minutes;
		broadcast(Component.literal(minutes > 0 ? "One more minute!" : "One minute less!").withStyle(ChatFormatting.YELLOW).append(Component.literal("  " + clockText(left) + " left").withStyle(ChatFormatting.GRAY)));
		sound(SoundEvents.NOTE_BLOCK_BELL.value(), 1);
		return minutes > 0 ? "Added a minute" : "Took off a minute";
	}

	void swapNow() {
		if (phase == Phase.FIGHT) twists.swapPlaces();
	}

	/** Lets someone play who wasn't in this round, or was out. */
	void putIn(ServerPlayer player) {
		if (!canPutIn(player)) return;
		Contestant other = contestants.values().stream().filter(o -> o.spot != null && !o.id.equals(player.getUUID())).findAny().orElse(null);
		Contestant c = contestants.computeIfAbsent(player.getUUID(), id -> new Contestant(id, player.getPlainTextName()));
		if (c.spot == null) {
			if (other == null) return;
			c.spot = other.spot;
			c.yaw = other.yaw;
		}
		if (c.gear.isEmpty() && settings.gathering() && lastTaken.containsKey(c.id)) c.gear = lastTaken.get(c.id).stream().filter(x -> x.isEmpty() || itemRules.isAllowed(x.getItem())).map(ItemStack::copy).toList();
		if (c.gear.stream().allMatch(ItemStack::isEmpty) && other != null) c.gear = other.gear.stream().map(ItemStack::copy).toList();
		c.lives = settings.livesEach() + perks.extraLives(c.id);
		c.outAt = -1;
		c.streak = 0;
		if (settings.teamCount() > 0 && c.team < 0) {
			int[] sizes = new int[settings.teamCount()];
			contestants.values().stream().filter(o -> o.team >= 0 && o.lives > 0).forEach(o -> sizes[o.team]++);
			c.team = 0;
			for (int t = 0; t < sizes.length; t++) if (sizes[t] < sizes[c.team]) c.team = t;
			match.teams.put(c.id, c.team);
			PlayerTeam team = server.getScoreboard().getPlayerTeam(teamId(c.team));
			if (team != null) server.getScoreboard().addPlayerToTeam(c.name, team);
		}
		if (settings.goal.together()) c.camp = Camp.DEFENDERS;
		if (settings.goal == Settings.Goal.INFECTION && contested) {
			infect(c, 0);
		}
		ServerPlayer alive = revive(player);
		resetPlayer(alive);
		bar.addPlayer(alive);
		comeBack(c, alive);
		if (settings.usesItems() && c.camp != Camp.INFECTED) setItems(alive, c.gear);
		giveTracker(alive);
		contested |= sidesAlive().size() > 1;
		broadcast(Component.literal(c.name + " is in!").withStyle(ChatFormatting.GREEN));
		showBoard();
	}

	/** For /mp join: someone watching asks to play in this round. The owner lets them in with a click. */
	/** When each player last asked to join, so asking doesn't flood the owner's chat. */
	private final Map<UUID, Integer> askedToJoin = new HashMap<>();

	public String askToJoin(ServerPlayer player) {
		if (bracket() != null) return "You can't join a tournament halfway. Type /mp bracket to see who's in it.";
		if (!canPutIn(player)) return "You can only ask that while others are playing.";
		if (settings.spectators.contains(player.getStringUUID())) return "The owner set you to watch this game.";
		if (mayControl(player)) {
			putIn(player);
			return null;
		}
		if (settings.lateJoin && settings.endless()) {
			putIn(player);
			return null;
		}
		List<ServerPlayer> owners = server.getPlayerList().getPlayers().stream().filter(this::mayControl).toList();
		if (owners.isEmpty()) return "The owner isn't here to let you in.";
		// Asking again right away would only fill the owner's chat.
		Integer asked = askedToJoin.get(player.getUUID());
		if (asked != null && server.getTickCount() - asked < 300) return "You already asked. Wait for the owner.";
		askedToJoin.put(player.getUUID(), server.getTickCount());
		String name = player.getPlainTextName();
		for (ServerPlayer o : owners) {
			o.sendSystemMessage(Component.literal(name + " wants to join this round. ").withStyle(ChatFormatting.AQUA)
				.append(Component.literal("[Let them in]").withStyle(st -> st.withColor(ChatFormatting.GREEN).withBold(true).withClickEvent(new ClickEvent.RunCommand("/mp putin " + name)))));
			soundFor(o, SoundEvents.NOTE_BLOCK_BELL.value(), 1.2f);
		}
		player.sendSystemMessage(Component.literal("You asked the owner to let you in.").withStyle(ChatFormatting.GRAY));
		return null;
	}

	/** The owner's buttons, typed: /mp go, stop, pause, more, skip, putin <name>. */
	/** Whoever is called this. The first few letters are enough when they fit only one player. */
	ServerPlayer find(String name) {
		ServerPlayer exact = server.getPlayerList().getPlayerByName(name);
		if (exact != null || name.isBlank()) return exact;
		String part = name.strip().toLowerCase(java.util.Locale.ROOT);
		List<ServerPlayer> starts = server.getPlayerList().getPlayers().stream().filter(p -> p.getPlainTextName().toLowerCase(java.util.Locale.ROOT).startsWith(part)).toList();
		if (starts.size() == 1) return starts.getFirst();
		List<ServerPlayer> has = server.getPlayerList().getPlayers().stream().filter(p -> p.getPlainTextName().toLowerCase(java.util.Locale.ROOT).contains(part)).toList();
		return starts.isEmpty() && has.size() == 1 ? has.getFirst() : null;
	}

	/** Why {@link #find} found nobody. */
	String notHere(String name) {
		List<String> here = server.getPlayerList().getPlayers().stream().map(ServerPlayer::getPlainTextName).toList();
		List<String> fits = here.stream().filter(n -> n.toLowerCase(java.util.Locale.ROOT).contains(name.strip().toLowerCase(java.util.Locale.ROOT))).toList();
		if (fits.size() > 1) return "More than one name fits " + name + ": " + String.join(", ", fits) + ".";
		String near = here.stream().filter(n -> Typed.distance(n.toLowerCase(java.util.Locale.ROOT), name.toLowerCase(java.util.Locale.ROOT)) <= 2).findFirst().orElse(null);
		return "Nobody called " + name + " is here." + (near == null ? "" : " Did you mean " + near + "?");
	}

	public String ownerCommand(ServerPlayer player, String what, String name) {
		if (!mayControl(player)) return "Only the owner can do that.";
		switch (what) {
			case "go" -> {
				if (phase.running() || phase == Phase.RESTORING || nextRoundIn > 0) return "A game is already going.";
				if (replays.playing()) return "A replay is on. Stop it first.";
				if (!name.isBlank()) {
					Presets.Preset preset = presets.named(name);
					if (preset == null) return presets.all().isEmpty() ? "You have no presets yet. Set up a game in the menu and save it there." : "There's no preset called " + name + ". Yours are: " + String.join(", ", presets.all().stream().map(p -> p.name).toList()) + ".";
					String problem = menus.usePreset(player, preset.id);
					if (problem != null) return problem;
				}
				start(player, menus.startSettings());
			}
			case "putin" -> {
				ServerPlayer target = find(name);
				if (target == null) return notHere(name);
				if (!canPutIn(target)) return target.getPlainTextName() + " can't join right now.";
				putIn(target);
			}
			case "night" -> {
				return startNight(player, name);
			}
			case "event" -> {
				if (phase != Phase.FIGHT) return "You can only do that during a fight.";
				if (!name.isEmpty()) return events.now(name);
				events.list(player);
			}
			case "savelast" -> {
				String said = replays.saveShown(player);
				player.sendSystemMessage(Component.literal(said).withStyle(said.startsWith("Saved") ? ChatFormatting.GREEN : ChatFormatting.GRAY));
			}
			case "reset", "keep" -> {
				if (!canReset()) return "There's nothing to reset.";
				if (phase.running()) return "A round is on. Type /mp stop to end it first.";
				onAction(player, what, "");
			}
			case "wait" -> {
				if (tidyIn == 0) return "The world isn't about to reset.";
				tidyIn = 0;
				bar.setVisible(false);
				broadcast(Component.literal("The world stays like this for now.").withStyle(ChatFormatting.GRAY));
				offerWhatsNext();
			}
			case "stop" -> {
				if (!phase.running() && nextRoundIn == 0 && night == null) return "There's no round to end.";
				control(player, what);
			}
			case "pause" -> {
				if (phase != Phase.FIGHT) return "You can only pause during the fight.";
				control(player, what);
			}
			case "more" -> {
				if (!canExtend()) return "Nobody is gathering right now.";
				control(player, what);
			}
			case "skip" -> {
				if (phase != Phase.GATHER && phase != Phase.LOBBY && breakLeft() == 0) return "Nobody is gathering right now.";
				control(player, what);
			}
			default -> {
				return "Try go, stop, pause, more or skip.";
			}
		}
		return null;
	}

	/** The key that swaps hands. Says whether it was for something else, so nothing changes hands. */
	public boolean onSwapHands(ServerPlayer player) {
		return Guard.ask("a hero's power", false, () -> heroes.use(player));
	}

	/** Between rounds: one of their three cards. */
	public String pickCard(ServerPlayer player, int number) {
		if (nextRoundIn == 0) return "You pick cards between rounds.";
		String problem = perks.pick(player, number);
		if (problem == null) {
			Menus.close(player);
			recaps.afterCard(player);
		}
		return problem;
	}

	/** Makes someone watch the rest of the round, without anyone getting the kill. */
	void takeOut(ServerPlayer player) {
		Contestant c = contestants.get(player.getUUID());
		if (phase != Phase.FIGHT || c == null || c.lives <= 0) return;
		goals.beforeDeath(c, player);
		c.lives = 0;
		c.outAt = clock;
		c.diedAt = player.position();
		if (c.id.equals(juggernaut)) juggernaut = null;
		clearModifiers(player);
		player.removeEffect(MobEffects.GLOWING);
		player.getInventory().clearContent();
		watch(c, revive(player));
		broadcast(Component.literal(c.name + " is out!").withStyle(ChatFormatting.RED));
		showBoard();
	}

	/** Who heard what Matchpoint lets them do, so they only hear it once. */
	private final Set<UUID> greeted = new java.util.HashSet<>();
	/** Goals someone already heard how to play, so a match doesn't explain the same one every round. */
	private final Set<Settings.Goal> explained = java.util.EnumSet.noneOf(Settings.Goal.class);
	/** Who already got the button to get ready this time. */
	private final Set<UUID> nudged = new HashSet<>();
	/** Who to watch after being knocked out, and from when. */
	private record Follow(UUID who, int at) {
	}

	private final Map<UUID, Follow> follow = new HashMap<>();
	/** Who is ready for the next round of a match. */
	private final Set<UUID> breakReady = new HashSet<>();
	/** The loadout each player picked last, offered first next time and used when they don't pick. */
	private final Map<UUID, String> lastLoadout = new HashMap<>();

	/** What everyone can do, for /matchpoint help and once when someone joins. */
	/** Small things worth knowing, one before each round. */
	private static final List<String> TIPS = List.of(
		"Type /mp me for your own page: sounds, effects and more.",
		"Type /mp stats for your level, badges and records.",
		"Type /mp top to see the best players here.",
		"Badges come in bronze, silver and gold.",
		"When you're out, /watch auto always shows the action.",
		"When you're out, /watch next shows the next player.",
		"When you're out, you can vote on surprises by typing a number.",
		"Type /here to show your team where you are.",
		"Type /ping to mark a spot for your team.",
		"Type /mp team and a color to pick your team.",
		"Type /mp round for everyone's kills and damage.",
		"Press Ctrl+F in the menu to search for a setting.",
		"Press Ctrl+Z in the menu to undo a change.",
		"Right-click a slider to type a number.",
		"Middle-click a setting to reset it.",
		"Type /quiet to turn Matchpoint's sounds off for you.",
		"Type /bet and a name to guess who wins.",
		"Type /ready between rounds to start sooner.",
		"Type /mp how if you don't get the game.",
		"Armor you pick up goes on by itself.",
		"Hold Tab to see the time and who's left.",
		"You can set keys for your page, ready and more in Controls.",
		"Late? Type /mp join to ask to join the round.",
		"Type /again after a round to vote for a rematch.",
		"Type /t to talk to just your team. Type it again to stop.",
		"Point at a kill in chat to see what did it.",
		"Use the inventory search to find items fast.",
		"Type /mp who to see how everyone's doing.",
		"Pick your win dance, trail and more in your wardrobe: /mp wardrobe.",
		"In a replay you can fly around or follow anyone.",
		"Type /mp and a space to see everything it can do.");
	private int lastTip = -1;

	public void help(ServerPlayer player) {
		Typed.help(this, player, "");
	}


	/** For /mp round: how everyone is doing in this round so far. */
	public void tellTwists(ServerPlayer player) {
		twists.tell(player);
	}

	/** This round's twists by name, for the menu, or empty. */
	String twistsThisRound() {
		return twists.names();
	}

	/** At least one round finished since the server started. */
	boolean playedOnce() {
		return finishedOne;
	}

	/** Who said gg since the last round ended, so the button can't be spammed. */
	private final Set<UUID> saidGg = new HashSet<>();
	private boolean finishedOne;

	/** For /mp gg: a good game to everyone, once a round. */
	public String sayGg(ServerPlayer player) {
		if (!saidGg.add(player.getUUID())) return "You already said gg this round.";
		broadcast(Component.literal(player.getPlainTextName()).withStyle(ChatFormatting.GOLD).append(Component.literal(": gg!").withStyle(ChatFormatting.YELLOW)));
		return null;
	}

	/** Where each gatherer stood and since when, to notice someone who stepped away. */
	private final Map<UUID, long[]> stillAt = new HashMap<>();
	private final Set<UUID> awayNoted = new HashSet<>();

	/** For /mp sitout <name>: the owner sits someone out, or puts them back in. A player sat out mid-gathering leaves the round. */
	public String sitOutOther(ServerPlayer owner, String name) {
		if (!mayControl(owner)) return "Only the owner can do that.";
		ServerPlayer target = find(name);
		if (target == null) return notHere(name);
		toggleSitOut(target);
		boolean out = sittingOut.contains(target.getUUID());
		if (target != owner) owner.sendSystemMessage(Component.literal(target.getPlainTextName() + (phase == Phase.GATHER ? out ? " watches this round and the next ones." : " plays along again." : out ? " sits out from the next game." : " plays again from the next game.")).withStyle(ChatFormatting.GRAY));
		return null;
	}

	/** Players who chose to sit out the next games, until they say otherwise. Not saved: a restart puts everyone back in. */
	private final Set<UUID> sittingOut = new HashSet<>();

	public boolean sitsOut(UUID id) {
		return sittingOut.contains(id);
	}

	/** For /mp sitout: watch the next games instead of playing, or play again. */
	public String toggleSitOut(ServerPlayer player) {
		boolean now = sittingOut.add(player.getUUID());
		if (!now) sittingOut.remove(player.getUUID());
		// While everyone is still gathering it counts for this round too, both ways.
		Contestant c = contestants.get(player.getUUID());
		boolean gathering = phase == Phase.GATHER;
		if (gathering && now && c != null) leaveGathering(player);
		else if (gathering && !now && c == null && !settings.spectators.contains(player.getStringUUID())) joinGathering(player);
		player.sendSystemMessage(Component.literal(now ? (gathering ? "You're watching this round and the next games. " : "You'll watch the next games. ") : gathering ? "You're playing again. " : "You'll play in the next game. ").withStyle(ChatFormatting.GRAY)
			.append(Component.literal(now ? "[Play again]" : "[Sit out]").withStyle(st -> st.withColor(ChatFormatting.AQUA).withClickEvent(new ClickEvent.RunCommand("/mp sitout")))));
		broadcast(Component.literal(player.getPlainTextName() + (now ? " is sitting out the next games" : " is playing again")).withStyle(ChatFormatting.DARK_GRAY));
		recheckRematch = true;
		sendState(player);
		return null;
	}

	/** For /mp powers: the owner's powers, or one player's page of them. */
	public String openPowers(ServerPlayer player, String name) {
		if (!mayControl(player)) return "Only the owner has powers.";
		if (name == null) {
			ownerMenus.list(player, null);
			return null;
		}
		ServerPlayer target = find(name);
		if (target == null) return notHere(name);
		ownerMenus.openFor(player, target);
		return null;
	}

	/** What someone is up to, in a few words. */
	String doing(ServerPlayer p) {
		Contestant c = contestants.get(p.getUUID());
		if (c == null) return settings.spectators.contains(p.getStringUUID()) ? "watching by choice" : sittingOut.contains(p.getUUID()) ? "sitting out" : phase.running() ? "watching" : "here";
		if (phase == Phase.GATHER) return c.ready ? "ready" : "still picking";
		if (phase != Phase.FIGHT) return "playing";
		return c.lives <= 0 ? "out" : "\u2764 " + halves(p.getHealth()) + ", " + c.kills + (c.kills == 1 ? " kill" : " kills") + (settings.usesLives() ? ", " + c.lives + (c.lives == 1 ? " life" : " lives") : "");
	}

	/** Everyone in the round, the best first. */
	java.util.stream.Stream<Contestant> byScore() {
		return contestants.values().stream().sorted(Comparator.comparingInt((Contestant c) -> -c.kills).thenComparingDouble(c -> -c.dealt));
	}

	/** Shows someone what the effect they chose looks like. Not during a round, where it would show others where they are. */
	void showEffect(ServerPlayer p, Prefs.Pref pref) {
		if (phase.running()) return;
		Vec3 at = p.getEyePosition().add(p.getLookAngle().scale(3));
		if (pref == Prefs.Pref.WIN) wardrobe.win(p, at, prefs.shown(p.getUUID(), pref));
		else wardrobe.kill(p.level(), at, prefs.shown(p.getUUID(), pref), p);
	}

	/** For /mp who: everyone here, and how each of them is doing. */
	public void tellWho(ServerPlayer player) {
		List<ServerPlayer> here = server.getPlayerList().getPlayers();
		player.sendSystemMessage(Component.literal(here.size() + (here.size() == 1 ? " player here" : " players here")).withStyle(ChatFormatting.AQUA));
		for (ServerPlayer p : here) {
			Contestant c = contestants.get(p.getUUID());
			String state = doing(p);
			ChatFormatting color = c != null && c.team >= 0 ? TEAM_CHAT.get(c.team) : p == player ? ChatFormatting.GREEN : ChatFormatting.WHITE;
			player.sendSystemMessage(Component.literal(p.getPlainTextName()).withStyle(color).append(Component.literal((mayControl(p) ? " (owner)" : "") + "  " + state).withStyle(ChatFormatting.GRAY))
				.append(Component.literal("  " + p.connection.latency() + " ms").withStyle(p.connection.latency() > 250 ? ChatFormatting.RED : ChatFormatting.DARK_GRAY))
				// The owner can go straight to that player's powers.
				.append(mayControl(player) ? Component.literal("  [Powers]").withStyle(st -> st.withColor(ChatFormatting.GOLD).withClickEvent(new ClickEvent.RunCommand("/mp powers " + p.getPlainTextName()))) : Component.empty()));
		}
	}

	/** Whether this player's chat goes to their team. */
	boolean teamChatFor(UUID id) {
		return settings.teamChatDefault || teamChatOn.contains(id);
	}

	public void tellRound(ServerPlayer player) {
		// After a round, until the next one, it's that round's.
		boolean over = !phase.running() && !contestants.isEmpty() && (phase == Phase.ENDED || nextRoundIn > 0);
		if (!phase.running() && !over || contestants.isEmpty()) {
			player.sendSystemMessage(Component.literal("No round is being played right now.").withStyle(ChatFormatting.GRAY));
			return;
		}
		player.sendSystemMessage(Component.literal(over ? "The last round" : "This round so far" + (phase == Phase.FIGHT ? "  (" + clockText(clock) + " in)" : "")).withStyle(ChatFormatting.AQUA));
		byScore().limit(10).forEach(c -> {
			String state = phase == Phase.FIGHT ? c.lives <= 0 ? "out" : settings.usesLives() ? c.lives + (c.lives == 1 ? " life" : " lives") : "in" : "";
			player.sendSystemMessage(Component.literal(c.name).withStyle(c.id.equals(player.getUUID()) ? ChatFormatting.GREEN : ChatFormatting.WHITE)
				.append(Component.literal("  " + c.kills + (c.kills == 1 ? " kill" : " kills") + (c.assists > 0 ? ", " + c.assists + (c.assists == 1 ? " assist" : " assists") : "")
					+ (c.deaths > 0 ? ", " + c.deaths + (c.deaths == 1 ? " death" : " deaths") : "") + ", " + hearts(c.dealt) + " damage" + (state.isEmpty() ? "" : ", " + state)).withStyle(ChatFormatting.GRAY)));
		});
	}

	/** Who came in a moment ago, and when. What their mod can do isn't known right away. */
	private final Map<UUID, Integer> cameAt = new HashMap<>();

	/** Someone with an older Matchpoint gets the pages like anyone without it, and hears why their key does nothing. */
	private void tickOldVersions() {
		cameAt.entrySet().removeIf(e -> {
			if (server.getTickCount() - e.getValue() < 100) return false;
			ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
			if (p != null && !ServerPlayNetworking.canSend(p, Net.StateMessage.TYPE) && ServerPlayNetworking.canSend(p, Net.OLD_STATE)) {
				p.sendSystemMessage(Component.literal("Your Matchpoint is an older version. ").withStyle(ChatFormatting.YELLOW).append(Component.literal("Update it to get the new menu. Until then, /mp works too.").withStyle(ChatFormatting.GRAY)));
			}
			return true;
		});
	}

	public void onJoin(ServerPlayer player) {
		if (Bots.is(player)) return;
		if (greeted.add(player.getUUID()) && !mayControl(player)) player.sendSystemMessage(Component.literal("This world has Matchpoint. ").withStyle(ChatFormatting.GOLD)
			.append(Component.literal("[Your page]").withStyle(st -> st.withColor(ChatFormatting.AQUA).withClickEvent(new ClickEvent.RunCommand("/mp me"))))
			.append(" ").append(Component.literal("[Commands]").withStyle(st -> st.withColor(ChatFormatting.AQUA).withClickEvent(new ClickEvent.RunCommand("/matchpoint help")))));
		owner.claim(player);
		menus.invite(player);
		tours.onJoin(player);
		online.greet(player);
		cameAt.put(player.getUUID(), server.getTickCount());
		if (!journal.isActive()) {
			CompoundTag backup = backups.remove(player.getUUID());
			if (backup != null) {
				resetPlayer(player);
				PlayerBackup.restore(player, backup, returnItems);
			}
		} else if (phase == Phase.LOBBY) {
			backUp(player);
			enterIsland(player, server.getPlayerList().getPlayers().size());
			player.sendSystemMessage(Component.literal("It's Game Night! ").withStyle(ChatFormatting.GOLD).append(Component.literal("Stand on the game you want to play next.").withStyle(ChatFormatting.GRAY)));
		} else if (phase.running() || phase == Phase.RESTORING) {
			boolean returning = backups.containsKey(player.getUUID());
			backUp(player);
			bar.addPlayer(player);
			Contestant c = contestants.get(player.getUUID());
			boolean mayPlay = !settings.spectators.contains(player.getStringUUID()) && !sittingOut.contains(player.getUUID());
			if (phase == Phase.GATHER && c == null && !returning && mayPlay && bracket() == null) {
				// Someone who comes in while everyone is still picking items can still play this round.
				joinGathering(player);
			} else if (phase == Phase.GATHER && c != null) {
				player.setGameMode(settings.gathering() && !voteOnly ? GameType.CREATIVE : GameType.ADVENTURE);
				offerVoteTo(player);
				if (!voteOnly && settings.gatherMode == Settings.GatherMode.LOADOUT) offerLoadouts(player);
			} else if (c != null && (c.goneAt >= 0 && c.lives > 0 || phase == Phase.BUILDING || phase == Phase.RESTORING && nextRoundIn == 0 && c.outAt < 0 && c.spot == null)) {
				welcomeBack(c, player);
			} else {
				if (!returning) resetPlayer(player);
				player.setGameMode(GameType.SPECTATOR);
				if (phase == Phase.COUNTDOWN && missed.contains(player.getUUID())) {
					startWithUs.add(player.getUUID());
					player.sendSystemMessage(Component.literal("Welcome back! You're in when the fight starts.").withStyle(ChatFormatting.GREEN));
				} else if (settings.lateJoin && settings.endless() && mayPlay && canPutIn(player)) putIn(player);
				else {
					boolean mayAsk = canPutIn(player) && !settings.spectators.contains(player.getStringUUID()) && !mayControl(player);
					String live = liveLine();
					String what = phase == Phase.RESTORING ? "The world is being reset. You can play in the next round." : "A round is being played" + (live.isEmpty() ? "" : " (" + live + ")") + ". You're watching this one.";
					player.sendSystemMessage(Component.literal(what + (mayAsk ? " " : "")).withStyle(ChatFormatting.GRAY)
						.append(mayAsk ? Component.literal("[Ask to join]").withStyle(st -> st.withColor(ChatFormatting.GREEN).withClickEvent(new ClickEvent.RunCommand("/mp join"))) : Component.empty()));
					if (phase == Phase.FIGHT) offerWatching(player);
				}
			}
		} else if (phase == Phase.ENDED && rematchOpen && settings.rematch) {
			player.sendSystemMessage(Component.literal("They may play again. ").withStyle(ChatFormatting.AQUA).append(Component.literal("[Play again]")
				.withStyle(st -> st.withColor(ChatFormatting.GREEN).withBold(true).withClickEvent(new ClickEvent.RunCommand("/again")))));
		} else if (isBetweenRounds()) {
			// It would only be told that the world isn't reset yet, with buttons that don't work now.
			boolean in = plays(player) && bracket() == null;
			player.sendSystemMessage(Component.literal(in ? "The next round starts soon, and you're in!" : "The next round starts soon.").withStyle(in ? ChatFormatting.GREEN : ChatFormatting.GRAY));
		} else if (mayControl(player) && night == null) {
			player.sendSystemMessage(Component.literal("The world isn't reset yet.").withStyle(ChatFormatting.GRAY));
			offerWhatsNext();
		}
		replays.onJoin(player);
		sendState(player);
	}

	private void out(Contestant c) {
		c.lives = 0;
		c.goneAt = -1;
		c.outAt = phase == Phase.FIGHT ? clock : 0;
	}

	/** Whoever lost their connection is out once their time is up. */
	private void tickGone() {
		for (Contestant c : List.copyOf(contestants.values())) {
			if (c.goneAt < 0 || c.lives <= 0 || player(c) != null || clock - c.goneAt < settings.rejoinSeconds * 20) continue;
			out(c);
			broadcast(Component.literal(c.name + " didn't come back and is out!").withStyle(ChatFormatting.RED));
			if (settings.bigMoments) bigMoment(c);
			showBoard();
		}
	}

	/** Back from a lost connection, with everything they had, where they were. */
	private void welcomeBack(Contestant c, ServerPlayer player) {
		c.goneAt = -1;
		if (player.getInventory().isEmpty()) for (int i = 0; i < c.carried.size(); i++) player.getInventory().setItem(i, c.carried.get(i));
		c.carried = List.of();
		if (phase != Phase.FIGHT) {
			// The round hasn't started yet, so they stand where they'll begin.
			player.setGameMode(GameType.ADVENTURE);
			if (phase == Phase.COUNTDOWN && c.spot != null) {
				ServerPlayer here = revive(player);
				moveTo(here, c.spot, c.yaw);
				prepareFighter(c, here);
				freeze(here, true);
			} else freeze(player, true);
		} else if (player.isDeadOrDying()) {
			return;
		} else if (c.backAt > 0) {
			watch(c, player);
		} else {
			boolean fresh = !c.started;
			float health = c.health;
			player.setGameMode(fightMode());
			prepareFighter(c, player);
			if (fresh) {
				moveTo(player, c.spot, c.yaw);
				equip(c, player);
			} else player.setHealth(Math.clamp(health, 1, player.getMaxHealth()));
			c.safeUntil = clock + 60;
			if (suddenDeath) reveal(player);
			if (play != null) play.joined(c, player);
			if (paused) {
				freeze(player, true);
				pausedAt.put(c.id, player.position());
			}
		}
		Mark.title(player, Component.literal("Welcome back!").withStyle(ChatFormatting.GREEN), Component.literal(phase == Phase.FIGHT ? "Nothing can hurt you for 3 seconds" : "The round is about to start").withStyle(ChatFormatting.GRAY), 0, 30);
		broadcast(Component.literal(c.name + " is back!").withStyle(ChatFormatting.GREEN));
		showBoard();
	}

	/** What a fighter starts with, on top of what they gathered. */
	private void equip(Contestant c, ServerPlayer p) {
		freeze(p, false);
		p.setGameMode(fightMode());
		PlayerBackup.heal(p);
		if (settings.goal == Settings.Goal.ARMS_RACE) giveWeapon(c, p);
		else if (play == null || settings.usesItems()) itemRules.giveStarterGear(p);
		if (play != null) play.equip(c, p);
		perks.equip(c, p);
		giveTracker(p);
		c.gear = copyItems(p);
		c.started = true;
	}

	/** Puts someone in the round everyone is still gathering for. */
	private void joinGathering(ServerPlayer player) {
		resetPlayer(player);
		Contestant c = new Contestant(player.getUUID(), player.getPlainTextName());
		contestants.put(player.getUUID(), c);
		if (voteOnly) outfit(c, player);
		player.setGameMode(settings.gathering() && !voteOnly ? GameType.CREATIVE : GameType.ADVENTURE);
		player.sendSystemMessage(Component.literal("You're in this round! Everyone is still " + (voteOnly ? "voting for a map" : settings.gatherMode == Settings.GatherMode.LOADOUT ? "choosing a loadout" : "picking items") + ". ").withStyle(ChatFormatting.GREEN)
			.append(voteOnly || settings.gatherMode == Settings.GatherMode.LOADOUT ? Component.empty() : Component.literal("[I'm ready]").withStyle(st -> st.withColor(ChatFormatting.GREEN).withBold(true).withClickEvent(new ClickEvent.RunCommand("/ready")))));
		if (!voteOnly && settings.gatherMode == Settings.GatherMode.LOADOUT) offerLoadouts(player);
		offerVoteTo(player);
		broadcast(Component.literal(player.getPlainTextName() + " joined in time for this round").withStyle(ChatFormatting.GRAY));
		showBoard();
	}

	/** Takes someone out of the round before it has started. */
	private void leaveGathering(ServerPlayer player) {
		contestants.remove(player.getUUID());
		votes.remove(player.getUUID());
		player.closeContainer();
		resetPlayer(player);
		player.setGameMode(GameType.SPECTATOR);
		showBoard();
	}

	/** Someone would like to play this. Whoever sets up the games hears it, and sees it on that game. */
	void wish(ServerPlayer p, Settings.Goal goal) {
		if (goal == null) {
			wishes.remove(p.getUUID());
			return;
		}
		if (wishes.put(p.getUUID(), goal) == goal) return;
		for (ServerPlayer o : server.getPlayerList().getPlayers()) {
			if (o == p || !mayControl(o) && !menus.mayChange(o)) continue;
			o.sendSystemMessage(Component.literal(p.getPlainTextName() + " would like to play ").withStyle(ChatFormatting.GRAY).append(Component.literal(goal.label).withStyle(ChatFormatting.LIGHT_PURPLE))
				.append(phase.running() ? Component.empty() : Component.literal("  [Pick it]").withStyle(st -> st.withColor(ChatFormatting.GREEN).withClickEvent(new ClickEvent.RunCommand("/mp mode " + goal.label)))));
			soundFor(o, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.4f);
		}
	}

	/** Such as "Alex and Sam want this", or nothing. */
	String whoWants(Settings.Goal goal) {
		List<String> who = wishes.entrySet().stream().filter(e -> e.getValue() == goal).map(e -> server.getPlayerList().getPlayer(e.getKey())).filter(java.util.Objects::nonNull).map(ServerPlayer::getPlainTextName).toList();
		if (who.isEmpty()) return "";
		String names = who.size() == 1 ? who.getFirst() : who.size() > 3 ? who.size() + " players" : String.join(", ", who.subList(0, who.size() - 1)) + " and " + who.getLast();
		return names + (who.size() == 1 ? " wants this" : " want this");
	}

	public void onLeave(ServerPlayer player) {
		wishes.remove(player.getUUID());
		tours.forget(player);
		poll.forget(player);
		recaps.leave(player);
		sentSettings.remove(player.getUUID());
		hud.forget(player);
		owner.forget(player);
		rematchVotes.remove(player.getUUID());
		replays.onLeave(player);
		// Only the owner can stop a replay, so it can't outlast them.
		if (replays.playing() && mayControl(player) && server.getPlayerList().getPlayers().stream().noneMatch(p -> p != player && mayControl(p))) replays.stop();
		// Nobody else could carry on, so nobody stays frozen in a pause.
		if (paused && resumeIn == 0 && mayControl(player)) {
			resumeIn = 60;
			broadcast(Component.literal("The owner left, so the game goes on.").withStyle(ChatFormatting.YELLOW));
		}
		// They're still in the list until this returns, so look again next tick.
		recheckRematch = true;
		menus.forget(player);
		online.forget(player);
		heads.forget(player);
		if (flyover != null) flyover.forget(player);
		asked.remove(player.getUUID());
		bar.removePlayer(player);
		twists.grounded(player);
		clearModifiers(player);
		Contestant c = contestants.get(player.getUUID());
		if (c == null || c.lives <= 0 || phase != Phase.FIGHT && phase != Phase.COUNTDOWN) return;
		goals.beforeDeath(c, player);
		if (play != null) play.beforeDeath(c, player);
		// Leaving in the middle of a fight doesn't take the kill away from whoever was winning it.
		ServerPlayer chaser = null;
		int when = -1;
		for (Map.Entry<UUID, Integer> e : c.hurtBy.entrySet()) {
			ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
			Contestant o = contestants.get(e.getKey());
			if (p != null && p != player && o != null && o.against(c) && clock - e.getValue() <= 200 && e.getValue() > when) {
				chaser = p;
				when = e.getValue();
			}
		}
		if (phase == Phase.FIGHT && chaser != null) {
			out(c);
			List<String> shouts = creditKill(chaser, c);
			broadcast(Component.literal(c.name + " left in the middle of a fight, so " + chaser.getPlainTextName() + " gets the kill").withStyle(ChatFormatting.RED).append(shouts(shouts)));
		} else if (settings.rejoinSeconds > 0) {
			// A lost connection happens to everyone, so their place is kept for a while.
			c.goneAt = phase == Phase.FIGHT ? clock : 0;
			c.carried = copyItems(player);
			broadcast(Component.literal(c.name + " lost connection. They can come back within " + Settings.duration(settings.rejoinSeconds)).withStyle(ChatFormatting.YELLOW));
		} else {
			out(c);
			broadcast(Component.literal(c.name + " left and is out!").withStyle(ChatFormatting.RED));
		}
		showBoard();
	}

	// Mobs

	private boolean mobRulesApply() {
		return phase.running();
	}

	/** Whether the mob settings leave room for this mob. */
	public boolean mayMobJoin(Entity entity) {
		if (!mobRulesApply() || !(entity instanceof Mob mob) || goals.isPartOfSiege(mob) || goals.guests.contains(mob)) return true;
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
		// With nothing to keep out there's nothing to look for.
		if (settings.maxMobs >= Settings.NO_MOB_LIMIT && settings.hostileMobs && settings.passiveMobs) {
			mobs = 0;
			return;
		}
		int count = 0;
		List<Mob> extra = new ArrayList<>();
		for (ServerLevel level : server.getAllLevels()) {
			for (Entity entity : level.getAllEntities()) {
				if (!(entity instanceof Mob mob)) continue;
				boolean special = goals.isPartOfSiege(mob) || goals.guests.contains(mob) || mob.hasCustomName() || mob instanceof OwnableEntity pet && pet.getOwnerReference() != null;
				if (!special && (!isMobTypeAllowed(mob) || settings.maxMobs < Settings.NO_MOB_LIMIT && count >= settings.maxMobs)) extra.add(mob);
				else count++;
			}
		}
		extra.forEach(Entity::discard);
		mobs = count;
	}

	// Tick

	/**
	 * How fast everyone is going, over the last few ticks. People's own computers move them, so the game itself doesn't
	 * know: {@code getDeltaMovement} only has what the server last pushed them with.
	 */
	private final Map<UUID, Vec3> was = new HashMap<>(), going = new HashMap<>();

	private void measure() {
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			Vec3 now = p.position(), before = was.put(p.getUUID(), now);
			// Nobody walks three blocks in one tick. They were moved.
			Vec3 step = before == null || before.distanceToSqr(now) > 9 ? Vec3.ZERO : now.subtract(before);
			going.merge(p.getUUID(), step, (a, b) -> a.scale(0.5).add(b.scale(0.5)));
		}
		if (was.size() > 200) {
			was.clear();
			going.clear();
		}
	}

	Vec3 speed(ServerPlayer p) {
		return going.getOrDefault(p.getUUID(), Vec3.ZERO);
	}

	/** On top of how fast they're already going. */
	void nudge(ServerPlayer p, double x, double y, double z) {
		Vec3 now = speed(p);
		Play.push(p, now.x + x, now.y + y, now.z + z);
	}

	/** Up into the air, and on in the same direction. */
	void lift(ServerPlayer p, double up) {
		Vec3 now = speed(p);
		Play.push(p, now.x, up, now.z);
	}

	public void tick() {
		measure();
		pace.begin();
		pace.part("online");
		online.tick();
		pace.part("replays");
		play();
		// They decide now what they do in the next tick.
		pace.part("bots");
		bots.tick();
		// Last, so everything that happened this tick is in it.
		pace.part("hud");
		hud.tick();
		if (pace.end()) for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			if (mayControl(p)) p.sendSystemMessage(Component.literal("The game is lagging. ").withStyle(ChatFormatting.YELLOW).append(Component.literal(Pace.advice() + " Type /mp speed to see why.").withStyle(ChatFormatting.GRAY)));
		}
	}

	private void play() {
		feel.tick();
		tunes.tick();
		wardrobe.tick();
		tickUnseen();
		if (flyover != null) {
			if (phase == Phase.BUILDING || phase == Phase.COUNTDOWN) flyover.tick();
			else {
				flyover.stop();
				flyover = null;
			}
		}
		heads.tick();
		air.tick();
		numbers.tick();
		pings.tick();
		tours.tick();
		poll.tick();
		wheel.tick();
		if (server.getTickCount() % 20 == 7) drawAhead();
		if (!cameAt.isEmpty()) tickOldVersions();
		replays.tick(phase.running() && phase != Phase.LOBBY, phase == Phase.FIGHT, !matchRunning && nextRoundIn == 0 && phase != Phase.RESTORING && !phase.running(), paused, contestants.keySet());
		for (UUID id : List.copyOf(respawned)) {
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			if (player != null) placeRespawned(player);
		}
		respawned.clear();
		pace.part("rest");
		if (!tidied) {
			tidied = true;
			// Left over when the game was closed in the middle of a round.
			board.hide();
			removeTeams();
			online.start();
		}
		if (phase == Phase.RESTORING) {
			journal.tickRestore(server);
			// A big reset can take a while, so everyone sees it moving.
			if (phase == Phase.RESTORING && server.getTickCount() % 10 == 0) {
				float done = journal.restoreProgress();
				bar.setVisible(true);
				bar.setName(Mark.bar(restoringWhat, Math.round(done * 100) + "%"));
				bar.setProgress(done);
				bar.setColor(BossEvent.BossBarColor.BLUE);
			}
			return;
		}
		owner.tick();
		// Everything else waits while everyone looks at the best moment of the round.
		if (replays.highlighting()) return;
		if (showIn > 0) {
			if (phase != Phase.ENDED) showIn = 0;
			else if (--showIn == 0 && !replays.showHighlight()) highlightOver();
			if (phase == Phase.ENDED) return;
		}
		if (recheckRematch) {
			recheckRematch = false;
			checkRematch(null);
		}
		recaps.tick();
		journal.tickTidying();
		if (phase == Phase.ENDED && night != null) {
			night.tickAfter();
			return;
		}
		if (phase == Phase.ENDED && nextRoundIn > 0) {
			tickBetweenRounds();
			return;
		}
		tickTidy();
		if (!phase.running()) return;
		if (paused) {
			if (resumeIn > 0) {
				if (resumeIn % 20 == 0) {
					int n = resumeIn / 20;
					title(Mark.on(Component.literal(String.valueOf(n)).withStyle(n == 1 ? ChatFormatting.RED : ChatFormatting.YELLOW, ChatFormatting.BOLD), Mark.COUNT), Component.literal("Back to the fight"), 20);
					sound(SoundEvents.NOTE_BLOCK_PLING.value(), 1);
				}
				if (--resumeIn == 0) {
					setPaused(false);
					return;
				}
			}
			// The title fades, so everyone keeps seeing why nothing moves.
			else if (server.getTickCount() % 20 == 0) {
				int seconds = (server.getTickCount() - pausedSince) / 20;
				Component text = Component.literal("Paused").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD)
					.append(Component.literal(seconds < 5 ? "" : ", " + seconds / 60 + ":" + String.format("%02d", seconds % 60)).withStyle(st -> st.withColor(ChatFormatting.GRAY).withBold(false)));
				server.getPlayerList().getPlayers().forEach(p -> steady(p, Hud.Line.PAUSED, text));
			}
			// Nobody drifts off or falls while the game is paused.
			eachContestant((c, p) -> {
				Vec3 at = pausedAt.get(c.id);
				if (at != null && p.isAlive() && p.position().distanceToSqr(at) > 0.05) moveTo(p, at, p.getYRot());
			});
			return;
		}
		clock++;
		pace.part("round");
		if (clock % 20 == 0) trimMobs();
		if (!settings.hunger) eachContestant((c, p) -> p.getFoodData().setFoodLevel(20));
		switch (phase) {
			case GATHER -> tickGathering();
			case BUILDING -> tickBuilding();
			case COUNTDOWN -> tickCountdown();
			case FIGHT -> tickFight();
			case LOBBY -> night.tick();
			default -> {
			}
		}
	}

	// Resetting

	/** What comes as soon as the world is back. */
	private Runnable afterReset;

	private void reset(Runnable then) {
		rematchOpen = false;
		forgetHighlight();
		if (!journal.isActive() || phase == Phase.RESTORING) return;
		night = null;
		standing = null;
		keeping = false;
		if (phase.running() && phase != Phase.LOBBY) endRound();
		tidyIn = 0;
		broadcast(Component.literal("Resetting the world...").withStyle(ChatFormatting.GRAY));
		restoringWhat = "Resetting the world";
		setPhase(Phase.RESTORING);
		afterReset = then;
		journal.startRestore(server, false, () -> {
			putPlayersAndRulesBack();
			broadcast(Component.literal("The world is back to how it was.").withStyle(ChatFormatting.GREEN));
			Runnable next = afterReset;
			afterReset = null;
			if (next != null) next.run();
		});
	}

	/** Something in here went wrong. The game is over, and everything comes back. */
	void recover() {
		if (!journal.isActive()) {
			// Then it can only have been a replay.
			replays.stop();
			return;
		}
		if (phase == Phase.RESTORING) return;
		broadcast(Component.literal("Something went wrong in Matchpoint, so this game is over. Your world and everyone's things are coming back.").withStyle(ChatFormatting.RED));
		cancelMatch();
		if (phase.running() && phase != Phase.LOBBY) {
			try {
				endRound();
			} catch (RuntimeException e) {
				Matchpoint.LOGGER.error("The round couldn't end the usual way", e);
				// Then every part of it on its own, as far as it goes.
				contestants.clear();
				play = null;
				builder = null;
				for (Runnable part : List.<Runnable>of(() -> setPaused(false, true), hud::clear, pit::end, graves::end, pings::end, heroes::end, events::end, goals::end, twists::end, owner::end, this::restoreBorder)) {
					try {
						part.run();
					} catch (RuntimeException more) {
						Matchpoint.LOGGER.error("And neither could a part of it", more);
					}
				}
				setPhase(Phase.ENDED);
			}
		}
		contestants.clear();
		reset(null);
	}

	/** Keeps the world as it is now, but still gives players their things back. */
	private void keepChanges() {
		if (!journal.isActive() || phase == Phase.RESTORING) return;
		night = null;
		standing = null;
		keeping = false;
		if (phase.running() && phase != Phase.LOBBY) endRound();
		journal.forget();
		putPlayersAndRulesBack();
	}

	private void putPlayersAndRulesBack() {
		owner.trolls.undo(null);
		air.end();
		hud.clear();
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

	/** On a map nothing melts, grows or withers by itself. In the world outside it does, as always. */
	private void still(boolean still) {
		GameRule<Integer> growing = GameRules.RANDOM_TICK_SPEED;
		if (still) rule(growing, 0);
		else if (worldBackup != null) worldBackup.getCompoundOrEmpty("rules").getString(growing.id()).ifPresent(before -> loadRule(growing, before));
	}

	private void applyRules() {
		rule(GameRules.KEEP_INVENTORY, false);
		rule(GameRules.PVP, settings.pvp);
		rule(GameRules.NATURAL_HEALTH_REGENERATION, settings.naturalRegen && !settings.oldCombat());
		rule(GameRules.FALL_DAMAGE, settings.fallDamage);
		rule(GameRules.FIRE_DAMAGE, settings.fireDamage);
		if (!settings.fireSpread) rule(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0);
		rule(GameRules.TNT_EXPLODES, settings.tntExplodes);
		rule(GameRules.LOCATOR_BAR, settings.locatorBar);
		rule(GameRules.MOB_GRIEFING, settings.mobGriefing);
		rule(GameRules.IMMEDIATE_RESPAWN, true);
		rule(GameRules.SHOW_ADVANCEMENT_MESSAGES, false);
		// Matchpoint tells it in a line of its own, with who did it, how, and what it means for the round.
		rule(GameRules.SHOW_DEATH_MESSAGES, false);
		server.setDifficulty(Difficulty.byName(settings.difficulty.name().toLowerCase(java.util.Locale.ROOT)), true);
		if (settings.time != Settings.Time.KEEP) {
			rule(GameRules.ADVANCE_TIME, settings.time == Settings.Time.CYCLE);
			setTime(settings.time == Settings.Time.NIGHT ? 18000 : settings.time == Settings.Time.FITS ? look().time() : 6000);
		}
		if (settings.weather != Settings.Weather.KEEP) {
			rule(GameRules.ADVANCE_WEATHER, false);
			boolean rain = settings.weather != Settings.Weather.CLEAR;
			server.setWeatherParameters(rain ? 0 : 1_000_000, rain ? 1_000_000 : 0, rain, settings.weather == Settings.Weather.THUNDER);
		}
	}

	/** Whose sky and colors this round has. In Bed Wars that depends on the islands. */
	private ArenaMap look() {
		return play instanceof BedWars war && war.plan != null ? war.look() : settings.map;
	}

	void setTime(long ticks) {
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

	private static String teamId(int team) {
		return TEAM_PREFIX + TEAM_NAMES.get(team).toLowerCase(java.util.Locale.ROOT);
	}

	/** Which team everyone would like to be on, for as long as this world is open. */
	private final Map<UUID, Integer> teamWishes = new HashMap<>();

	/** For /mp team: the team someone wants to be on from the next round, or any of them. */
	String wishTeam(ServerPlayer player, String name) {
		if (!settings.pickTeams) return "The teams are made for you in this game.";
		if (matchRunning && match.byTeam() && !match.teams.isEmpty()) return "The teams stay the same until this match is over.";
		if (name.isEmpty()) {
			offerTeams(player);
			return null;
		}
		int team = -1;
		for (int i = 0; i < TEAM_NAMES.size(); i++) if (TEAM_NAMES.get(i).equalsIgnoreCase(name)) team = i;
		if (team < 0 && !name.equalsIgnoreCase("any")) return "There's no team called " + name + ".";
		if (team >= 0 && settings.teams > 0 && team >= settings.teams) return "There's no " + TEAM_NAMES.get(team) + " team this time.";
		if (team < 0) teamWishes.remove(player.getUUID());
		else teamWishes.put(player.getUUID(), team);
		boolean now = phase == Phase.GATHER;
		Component said = team < 0 ? Component.literal(player.getPlainTextName() + " doesn't mind which team") : Component.literal(player.getPlainTextName() + " wants to be on the ").append(Component.literal(TEAM_NAMES.get(team)).withStyle(TEAM_CHAT.get(team))).append(" team" + (now ? "" : " next round"));
		broadcast(said.copy().withStyle(ChatFormatting.GRAY));
		return null;
	}

	/** On to the next team in the row, for the button on someone's own page. */
	String nextWish(ServerPlayer player) {
		int next = teamWish(player.getUUID()) + 1;
		return wishTeam(player, next >= Math.max(2, settings.teams) ? "any" : TEAM_NAMES.get(next));
	}

	/** Asking for a team does something now. */
	boolean canWish() {
		return settings.pickTeams && settings.teams > 0 && (phase == Phase.GATHER || isBetweenRounds() || phase == Phase.ENDED) && !(matchRunning && match.byTeam() && !match.teams.isEmpty());
	}

	/** The team they asked for, or -1. */
	int teamWish(UUID id) {
		return teamWishes.getOrDefault(id, -1);
	}

	private void offerTeams(ServerPlayer player) {
		MutableComponent line = Component.literal("Which team? ").withStyle(ChatFormatting.GRAY);
		for (int i = 0; i < Math.max(2, settings.teams); i++) {
			String name = TEAM_NAMES.get(i);
			ChatFormatting color = TEAM_CHAT.get(i);
			long others = teamWishes.values().stream().filter(Integer.valueOf(i)::equals).count();
			line.append(Component.literal("[" + name + (others > 0 ? " " + others : "") + "]").withStyle(st -> st.withColor(color).withClickEvent(new ClickEvent.RunCommand("/mp team " + name.toLowerCase(java.util.Locale.ROOT))))).append(" ");
		}
		player.sendSystemMessage(line.append(Component.literal("[Any]").withStyle(st -> st.withColor(ChatFormatting.WHITE).withClickEvent(new ClickEvent.RunCommand("/mp team any")))));
	}

	private void assignTeams() {
		removeTeams();
		if (settings.teams == 0) return;
		Scoreboard scoreboard = server.getScoreboard();
		List<PlayerTeam> teams = new ArrayList<>();
		// A match keeps the names it began with. In Bed Wars the colors are all anyone needs.
		if (!settings.teamTitles || settings.goal == Settings.Goal.BEDWARS) teamNames.clear();
		else if (!match.byTeam() || match.teams.isEmpty() || !teamNames.named(settings.teams - 1)) teamNames.roll(settings.teams, random());
		for (int i = 0; i < settings.teams; i++) {
			PlayerTeam team = scoreboard.addPlayerTeam(teamId(i));
			team.setDisplayName(Component.literal(teamNames.named(i) ? teamNames.of(i) : TEAM_NAMES.get(i)));
			team.setColor(Optional.of(TEAM_COLORS.get(i)));
			team.setAllowFriendlyFire(settings.friendlyFire);
			teams.add(team);
		}
		List<Contestant> shuffled = new ArrayList<>(contestants.values());
		Collections.shuffle(shuffled);
		int[] sizes = new int[settings.teams];
		double[] strength = new double[settings.teams];
		for (int i = 0; i < shuffled.size(); i++) {
			Contestant c = shuffled.get(i);
			// People on the first team, bots on the rest.
			Integer pick = settings.teamPicks.get(c.id.toString());
			if (settings.againstBots()) pick = Bots.is(c.id) ? 1 + i % (settings.teams - 1) : 0;
			if (pick == null && match.byTeam()) pick = match.teams.get(c.id);
			// What they asked for, as long as there's room, so nobody ends up alone against everyone.
			if (pick == null && settings.pickTeams && teamWish(c.id) >= 0 && teamWish(c.id) < settings.teams && sizes[teamWish(c.id)] < Math.ceilDiv(shuffled.size(), settings.teams)) pick = teamWish(c.id);
			c.team = pick != null && pick >= 0 && pick < settings.teams ? pick : -1;
			if (c.team >= 0) {
				sizes[c.team]++;
				strength[c.team] += skill(c.id);
			}
		}
		// The best go first, each to the weakest of the smallest teams.
		List<Contestant> open = new ArrayList<>(shuffled.stream().filter(c -> c.team < 0).toList());
		if (settings.fairTeams) open.sort(Comparator.comparingDouble((Contestant c) -> -skill(c.id)));
		for (Contestant c : open) {
			int best = 0;
			for (int t = 1; t < sizes.length; t++) if (sizes[t] < sizes[best] || sizes[t] == sizes[best] && settings.fairTeams && strength[t] < strength[best]) best = t;
			c.team = best;
			sizes[best]++;
			strength[best] += skill(c.id);
		}
		if (settings.fairTeams && !open.isEmpty()) broadcast(Component.literal("The teams are made fair by skill.").withStyle(ChatFormatting.GRAY));
		for (Contestant c : shuffled) {
			match.teams.put(c.id, c.team);
			scoreboard.addPlayerToTeam(c.name, teams.get(c.team));
			player(c).sendSystemMessage(Component.literal("You're on the " + teamNames.of(c.team) + ". ").append(Component.literal("Talk to your team with /t and mark spots with /ping" + (ServerPlayNetworking.canSend(player(c), Net.StateMessage.TYPE) ? ", or its key" : "") + ".").withStyle(ChatFormatting.GRAY)));
		}
	}

	private void removeTeams() {
		Scoreboard scoreboard = server.getScoreboard();
		for (PlayerTeam team : List.copyOf(scoreboard.getPlayerTeams())) {
			if (team.getName().startsWith(TEAM_PREFIX) || team.getName().startsWith("scramble_")) scoreboard.removePlayerTeam(team);
		}
	}

	// Helpers

	interface ForContestant {
		void run(Contestant c, ServerPlayer player);
	}

	void eachContestant(ForContestant action) {
		for (Contestant c : List.copyOf(contestants.values())) {
			ServerPlayer player = player(c);
			if (player != null) action.run(c, player);
		}
	}

	ServerPlayer player(Contestant c) {
		return server.getPlayerList().getPlayer(c.id);
	}

	/** Takes a player off the death screen, the same way as if they had clicked Respawn. */
	private ServerPlayer revive(ServerPlayer player) {
		if (!player.isDeadOrDying()) return player;
		player.connection.handleClientCommand(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
		respawned.remove(player.getUUID());
		return player.connection.player;
	}

	void moveTo(ServerPlayer player, Vec3 pos, float yaw) {
		player.teleportTo(arenaLevel(), pos.x, pos.y, pos.z, Set.of(), yaw, 0, true);
	}

	static float yawTowards(Vec3 from, Vec3 to) {
		return (float) Math.toDegrees(Math.atan2(to.z - from.z, to.x - from.x)) - 90;
	}

	static void freeze(ServerPlayer player, boolean on) {
		setModifier(player, Attributes.MOVEMENT_SPEED, FREEZE, on ? -1 : 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		setModifier(player, Attributes.JUMP_STRENGTH, FREEZE, on ? -1 : 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		wideView(player, on);
	}

	/**
	 * The slower someone is, the narrower the game makes their view, and whoever can't walk at all sees everything twice
	 * as big. Unless their game thinks that standing still is as fast as they ever go, so that's what it hears.
	 */
	static void wideView(ServerPlayer player, boolean still) {
		net.minecraft.world.entity.player.Abilities can = player.getAbilities();
		float speed = can.getWalkingSpeed();
		if (still) can.setWalkingSpeed(0);
		player.onUpdateAbilities();
		can.setWalkingSpeed(speed);
	}

	private void clearModifiers(ServerPlayer player) {
		freeze(player, false);
		setModifier(player, Attributes.MAX_HEALTH, HEARTS, 0, AttributeModifier.Operation.ADD_VALUE);
		setModifier(player, Attributes.ATTACK_SPEED, COOLDOWN, 0, AttributeModifier.Operation.ADD_VALUE);
		combat.clear(player);
		for (Holder<Attribute> a : List.of(Attributes.MAX_HEALTH, Attributes.ATTACK_DAMAGE, Attributes.SCALE, Attributes.MOVEMENT_SPEED)) setModifier(player, a, ROLE, 0, AttributeModifier.Operation.ADD_VALUE);
		for (Holder<Attribute> a : List.of(Attributes.ATTACK_DAMAGE, Attributes.MOVEMENT_SPEED)) {
			setModifier(player, a, HANDICAP, 0, AttributeModifier.Operation.ADD_VALUE);
			setModifier(player, a, UNDERDOG, 0, AttributeModifier.Operation.ADD_VALUE);
		}
		Twists.clear(player);
		Perks.clear(player);
		Heroes.clear(player);
		MapRules.clear(player);
		Goals.clearModifiers(player);
		if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
	}

	static void setModifier(ServerPlayer player, Holder<Attribute> attribute, Identifier id, double amount, AttributeModifier.Operation operation) {
		AttributeInstance instance = player.getAttribute(attribute);
		if (instance == null) return;
		if (amount == 0) instance.removeModifier(id);
		else instance.addOrUpdateTransientModifier(new AttributeModifier(id, amount, operation));
	}

	static String clockText(int ticks) {
		int seconds = Math.max(0, Mth.ceil(ticks / 20f));
		return String.format("%d:%02d", seconds / 60, seconds % 60);
	}

	void broadcast(Component text) {
		server.getPlayerList().broadcastSystemMessage(text, false);
	}

	void title(Component title, Component subtitle, int stay) {
		for (ServerPlayer p : server.getPlayerList().getPlayers()) titleFor(p, title, subtitle, stay);
	}

	/** Words in the middle of someone's screen. Who turned those off still gets the countdown, and the rest above the hotbar. */
	void titleFor(ServerPlayer p, Component title, Component subtitle, int stay) {
		if (!prefs.on(p.getUUID(), Prefs.Pref.TITLES) && phase != Phase.COUNTDOWN) {
			boolean big = !title.getString().isEmpty();
			if (big || !subtitle.getString().isEmpty()) flash(p, big ? title : subtitle);
			return;
		}
		Mark.title(p, title, subtitle, 0, stay);
	}

	/** A sound only this player hears. */
	static void soundFor(ServerPlayer p, SoundEvent sound, float pitch) {
		if (QUIET.contains(p.getUUID())) return;
		p.connection.send(new ClientboundSoundPacket(Holder.direct(sound), SoundSource.MASTER, p.getX(), p.getY(), p.getZ(), 0.8f, pitch, p.getRandom().nextLong()));
	}

	/** Players who turned Matchpoint's sounds off for themselves with /quiet. */
	public static final Set<UUID> QUIET = new java.util.HashSet<>();

	public String toggleQuiet(ServerPlayer player) {
		boolean now = !QUIET.contains(player.getUUID());
		prefs.set(player.getUUID(), Prefs.Pref.SOUNDS, now ? "Off" : "On");
		player.sendSystemMessage(Component.literal(now ? "Matchpoint's sounds are off for you. Type /quiet to turn them on." : "Matchpoint's sounds are on again.").withStyle(ChatFormatting.GRAY));
		return null;
	}

	void sound(SoundEvent sound, float pitch) {
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			if (QUIET.contains(p.getUUID())) continue;
			float volume = prefs.shown(p.getUUID(), Prefs.Pref.SOUNDS).equals("Quiet") ? 0.35f : 1;
			p.connection.send(new ClientboundSoundPacket(Holder.direct(sound), SoundSource.MASTER, p.getX(), p.getY(), p.getZ(), volume, pitch, p.getRandom().nextLong()));
		}
	}

	// Saving

	private Path file() {
		return server.getWorldPath(LevelResource.ROOT).resolve("matchpoint.dat");
	}

	public void save() {
		menus.saveShared();
		prefs.save();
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
