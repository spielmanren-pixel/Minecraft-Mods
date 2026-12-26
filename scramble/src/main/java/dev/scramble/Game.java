package dev.scramble;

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
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRules;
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
	private static final Identifier FREEZE = Scramble.id("freeze");
	private static final Identifier HEARTS = Scramble.id("hearts");
	private static final String TEAM_PREFIX = "scramble_";
	private static final List<TeamColor> TEAM_COLORS = List.of(TeamColor.RED, TeamColor.BLUE, TeamColor.GREEN, TeamColor.YELLOW);
	private static final List<String> TEAM_NAMES = List.of("Red", "Blue", "Green", "Yellow");

	private static final class Contestant {
		final UUID id;
		final String name;
		int team = -1;
		int lives;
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
	private final WorldJournal journal = Scramble.JOURNAL;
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
	private int mobs;
	private boolean contested;
	private boolean returnItems = true;

	public Game(MinecraftServer server) {
		this.server = server;
		bar.setVisible(false);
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
				case "stop" -> stop();
				case "skip" -> skip();
				case "reset" -> reset(null);
				case "keep" -> keepChanges();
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
			host.sendSystemMessage(Component.literal("Scramble: nobody is set to play. Check the Players tab.").withStyle(ChatFormatting.RED));
			return;
		}
		UUID hostId = host.getUUID();
		// The kit is what the host holds right now, so take it before anything is put back.
		List<ItemStack> kit = new ArrayList<>();
		for (int i = 0; i < host.getInventory().getContainerSize(); i++) kit.add(host.getInventory().getItem(i).copy());
		if (journal.isActive() && chosen.autoReset) {
			reset(() -> begin(hostId, chosen, kit));
		} else {
			begin(hostId, chosen, kit);
		}
	}

	private void begin(UUID hostId, Settings chosen, List<ItemStack> kit) {
		ServerPlayer host = server.getPlayerList().getPlayer(hostId);
		if (host == null) return;
		settings = chosen;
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
		switch (settings.gatherMode) {
			case TIMER, ITEM_LIMIT -> startGathering();
			case KIT -> {
				eachContestant((c, p) -> {
					for (int i = 0; i < kit.size(); i++) p.getInventory().setItem(i, kit.get(i).copy());
					itemRules.enforce(p, true);
				});
				buildMap();
			}
			case RANDOM -> {
				List<ItemStack> shared = itemRules.randomLoot(server.overworld().getRandom());
				eachContestant((c, p) -> {
					List<ItemStack> loot = settings.sameLoot ? shared : itemRules.randomLoot(p.getRandom());
					loot.forEach(stack -> p.getInventory().add(stack.copy()));
				});
				buildMap();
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

	// Gathering

	private void startGathering() {
		setPhase(Phase.GATHER);
		boolean timer = settings.gatherMode == Settings.GatherMode.TIMER;
		String rule = timer ? "Grab what you need. " + Settings.duration(settings.gatherSeconds) + "!"
			: "Pick " + settings.itemSlots + (settings.itemSlots == 1 ? " item" : " items") + " to fight with";
		eachContestant((c, p) -> p.setGameMode(GameType.CREATIVE));
		title(Component.literal("Gather!").withStyle(ChatFormatting.GREEN), Component.literal(rule), 50);
		Component ready = Component.literal("[I'm ready]").withStyle(s -> s.withColor(ChatFormatting.GREEN).withBold(true).withClickEvent(new ClickEvent.RunCommand("/ready")));
		eachContestant((c, p) -> p.sendSystemMessage(Component.literal("Open your inventory to grab items. Done early? Click ").append(ready).append(" or type /ready")));
		bar.setVisible(true);
	}

	private int gatherLimit() {
		return settings.gatherMode == Settings.GatherMode.TIMER ? settings.gatherSeconds : settings.limitSeconds;
	}

	private void tickGathering() {
		eachContestant((c, p) -> {
			itemRules.enforce(p, true);
			if (settings.gatherMode == Settings.GatherMode.ITEM_LIMIT && clock % 40 == 20) {
				p.sendOverlayMessage(Component.literal(ItemRules.usedSlots(p) + " / " + settings.itemSlots + " items"));
			}
		});
		long online = contestants.values().stream().filter(c -> player(c) != null).count();
		long ready = contestants.values().stream().filter(c -> player(c) != null && c.ready).count();
		int limit = gatherLimit() * 20;
		int left = limit - clock;
		if (clock % 10 == 0) {
			String text = limit > 0 ? "Gather items: " + clockText(left) : "Pick your items";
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
			itemRules.enforce(p, true);
			// Stops anyone placing blocks or dropping items while the map is being prepared.
			p.setGameMode(GameType.ADVENTURE);
			freeze(p, true);
		});
		if (settings.cleanBeforeFight) {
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
			c.lives = settings.lives;
			c.spot = spots.get(i);
			c.yaw = yawTowards(c.spot, middle);
			ServerPlayer player = revive(player(c));
			moveTo(player, c.spot, c.yaw);
			prepareFighter(player);
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (!contestants.containsKey(player.getUUID())) moveTo(player, middle.add(0, 12, 0), 0);
		}
		contested = sidesAlive().size() > 1;
		bar.setName(Component.literal("Get ready"));
		bar.setColor(BossEvent.BossBarColor.YELLOW);
		bar.setProgress(1);
	}

	private void prepareFighter(ServerPlayer player) {
		setModifier(player, Attributes.MAX_HEALTH, HEARTS, (settings.hearts - 10) * 2, AttributeModifier.Operation.ADD_VALUE);
		PlayerBackup.heal(player);
		if (settings.glowing) player.addEffect(new MobEffectInstance(MobEffects.GLOWING, MobEffectInstance.INFINITE_DURATION, 0, false, false));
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
		eachContestant((c, p) -> {
			freeze(p, false);
			p.setGameMode(GameType.SURVIVAL);
			PlayerBackup.heal(p);
			if (settings.starterFood) p.getInventory().add(new ItemStack(Items.COOKED_BEEF, 16));
		});
		String subtitle = settings.graceSeconds > 0 ? "No fighting for " + Settings.duration(settings.graceSeconds) : settings.pvp ? "Last one standing wins" : "Survive!";
		title(Component.literal("GO!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Component.literal(subtitle), 30);
		sound(SoundEvents.NOTE_BLOCK_PLING.value(), 2);
		if (settings.borderMinutes > 0) {
			WorldBorder border = arenaLevel().getWorldBorder();
			double reach = settings.map != ArenaMap.MY_WORLD ? settings.mapSize.radius + 4
				: Math.max(Arena.radius(contestants.size(), settings.spacing) + 30, 40);
			border.setCenter(center.getX() + 0.5, center.getZ() + 0.5);
			border.setSize(reach * 2);
			border.lerpSizeBetween(reach * 2, 10, settings.borderMinutes * 1200L, arenaLevel().getGameTime());
		}
		setPhase(Phase.FIGHT);
	}

	private void tickFight() {
		if (clock % 5 == 0) eachContestant((c, p) -> itemRules.enforce(p, false));
		if (starts != null) {
			eachContestant((c, p) -> {
				if (c.lives > 0 && p.isAlive() && p.getY() < center.getY() - MapBuilder.DEATH_DEPTH) {
					p.hurtServer(p.level(), p.damageSources().fellOutOfWorld(), Float.MAX_VALUE);
				}
			});
		}
		int limit = settings.fightMinutes * 1200;
		int left = limit - clock;
		int grace = settings.graceSeconds * 20 - clock;
		if (grace == 0 && settings.graceSeconds > 0) {
			title(Component.literal("Fight!").withStyle(ChatFormatting.RED), Component.literal("The grace period is over"), 30);
			sound(SoundEvents.NOTE_BLOCK_PLING.value(), 2);
		}
		if (clock % 10 == 0) {
			long alive = contestants.values().stream().filter(c -> c.lives > 0).count();
			String text = alive + (alive == 1 ? " player left" : " players left");
			if (grace > 0) text += "  -  grace " + clockText(grace);
			else if (limit > 0) text += "  -  " + clockText(left);
			bar.setName(Component.literal(text));
			bar.setColor(BossEvent.BossBarColor.RED);
			bar.setProgress(limit > 0 ? Math.clamp((float) left / limit, 0f, 1f) : contestants.isEmpty() ? 0 : (float) alive / contestants.size());
		}
		checkForWinner();
		if (phase == Phase.FIGHT && limit > 0 && left <= 0) finish(timeUpWinner());
	}

	private Set<Object> sidesAlive() {
		Set<Object> sides = new HashSet<>();
		for (Contestant c : contestants.values()) if (c.lives > 0) sides.add(side(c));
		return sides;
	}

	private static Object side(Contestant c) {
		return c.team >= 0 ? c.team : c.id;
	}

	private String sideName(Object side) {
		return side instanceof Integer team ? TEAM_NAMES.get(team) + " team" : contestants.get(side).name;
	}

	private void checkForWinner() {
		Set<Object> alive = sidesAlive();
		if (alive.isEmpty()) finish(Optional.empty());
		// Playing alone is practice, so it only ends when that player dies.
		else if (contested && alive.size() == 1) finish(Optional.of(alive.iterator().next()));
	}

	/** Most lives wins, then most health. */
	private Optional<Object> timeUpWinner() {
		Map<Object, Float> scores = new HashMap<>();
		for (Contestant c : contestants.values()) {
			ServerPlayer p = player(c);
			if (c.lives > 0 && p != null) scores.merge(side(c), c.lives * 10_000f + p.getHealth() + p.getAbsorptionAmount(), Float::sum);
		}
		float best = scores.values().stream().max(Float::compare).orElse(0f);
		List<Object> top = scores.entrySet().stream().filter(e -> e.getValue() == best).map(Map.Entry::getKey).toList();
		return top.size() == 1 ? Optional.of(top.getFirst()) : Optional.empty();
	}

	private void finish(Optional<Object> winner) {
		if (contested) {
			Component text = winner.isPresent() ? Component.literal(sideName(winner.get()) + " wins!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
				: Component.literal("It's a draw!").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD);
			title(text, Component.empty(), 80);
			broadcast(text);
		} else {
			title(Component.literal("Round over").withStyle(ChatFormatting.GOLD), Component.empty(), 60);
		}
		sound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value(), 1);
		endRound();
	}

	/** Ends the round early, without a winner. */
	private void stop() {
		if (!phase.running()) return;
		title(Component.literal("Round stopped").withStyle(ChatFormatting.YELLOW), Component.empty(), 40);
		endRound();
	}

	private void endRound() {
		builder = null;
		bar.setVisible(false);
		restoreBorder();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			clearModifiers(player);
			player.removeEffect(MobEffects.GLOWING);
			if (mayControl(player)) {
				player.sendSystemMessage(Component.literal("Press Esc and click the Scramble button to reset the world or play again.").withStyle(ChatFormatting.GRAY));
			}
		}
		setPhase(Phase.ENDED);
	}

	// Things that happen to players

	public boolean allowDamage(ServerPlayer victim, DamageSource source) {
		if (phase == Phase.COUNTDOWN || phase == Phase.BUILDING || phase == Phase.RESTORING) return !contestants.containsKey(victim.getUUID());
		boolean byPlayer = source.getEntity() instanceof ServerPlayer attacker && attacker != victim;
		if (phase == Phase.ENDED) return !byPlayer;
		return !(phase == Phase.FIGHT && byPlayer && clock < settings.graceSeconds * 20);
	}

	/** During the countdown nobody may use items or touch blocks. */
	public boolean handsTied(net.minecraft.world.entity.player.Player player) {
		return (phase == Phase.COUNTDOWN || phase == Phase.BUILDING || phase == Phase.RESTORING) && contestants.containsKey(player.getUUID());
	}

	public void onDeath(ServerPlayer player) {
		Contestant c = contestants.get(player.getUUID());
		if (phase != Phase.FIGHT || c == null || c.lives <= 0) return;
		c.lives--;
		c.diedAt = player.position();
		if (c.lives == 0) {
			broadcast(Component.literal(c.name + " is out!").withStyle(ChatFormatting.RED));
		} else {
			player.sendSystemMessage(Component.literal(c.lives + (c.lives == 1 ? " life left" : " lives left")).withStyle(ChatFormatting.YELLOW));
		}
	}

	public void onRespawn(ServerPlayer player) {
		respawned.add(player.getUUID());
	}

	private void placeRespawned(ServerPlayer player) {
		Contestant c = contestants.get(player.getUUID());
		if (c == null || phase != Phase.FIGHT && phase != Phase.ENDED) return;
		if (c.lives > 0 && phase == Phase.FIGHT) {
			List<Contestant> all = new ArrayList<>(contestants.values());
			Contestant at = all.get(player.getRandom().nextInt(all.size()));
			moveTo(player, at.spot, at.yaw);
			prepareFighter(player);
			if (settings.starterFood && !settings.keepInventory) player.getInventory().add(new ItemStack(Items.COOKED_BEEF, 16));
		} else {
			player.setGameMode(GameType.SPECTATOR);
			Vec3 where = c.diedAt != null && c.diedAt.y > arenaLevel().getMinY() ? c.diedAt : Vec3.atBottomCenterOf(center);
			moveTo(player, where.add(0, 2, 0), c.yaw);
		}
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
				player.setGameMode(GameType.CREATIVE);
			} else {
				if (!returning) resetPlayer(player);
				player.setGameMode(GameType.SPECTATOR);
				player.sendSystemMessage(Component.literal("A round is being played. You're watching this one.").withStyle(ChatFormatting.GRAY));
			}
		} else if (mayControl(player)) {
			player.sendSystemMessage(Component.literal("Your last Scramble round can still be reset: press Esc and click the Scramble button.").withStyle(ChatFormatting.GRAY));
		}
		sendState(player);
	}

	public void onLeave(ServerPlayer player) {
		bar.removePlayer(player);
		clearModifiers(player);
		Contestant c = contestants.get(player.getUUID());
		if (c != null && c.lives > 0 && (phase == Phase.FIGHT || phase == Phase.COUNTDOWN)) {
			c.lives = 0;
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
		if (phase == Phase.RESTORING) {
			journal.tickRestore(server);
			return;
		}
		if (!phase.running()) return;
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
		rule(GameRules.KEEP_INVENTORY, settings.keepInventory);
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
		for (int i = 0; i < shuffled.size(); i++) {
			Contestant c = shuffled.get(i);
			c.team = i % settings.teams;
			scoreboard.addPlayerToTeam(c.name, teams.get(c.team));
			player(c).sendSystemMessage(Component.literal("You're on the " + TEAM_NAMES.get(c.team) + " team"));
		}
	}

	private void removeTeams() {
		Scoreboard scoreboard = server.getScoreboard();
		for (PlayerTeam team : List.copyOf(scoreboard.getPlayerTeams())) {
			if (team.getName().startsWith(TEAM_PREFIX)) scoreboard.removePlayerTeam(team);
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
		return server.getWorldPath(LevelResource.ROOT).resolve("scramble.dat");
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
			Path temp = file.resolveSibling("scramble.dat.tmp");
			NbtIo.writeCompressed(tag, temp);
			Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			Scramble.LOGGER.error("Could not save the Scramble undo data", e);
		}
	}

	private void load() {
		journal.close();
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
			Scramble.LOGGER.error("Could not read the Scramble undo data", e);
		}
	}
}
