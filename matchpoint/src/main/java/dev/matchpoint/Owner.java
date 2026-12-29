package dev.matchpoint;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

/**
 * Who the owner is, and what only they can do: act on one player, or on everyone. {@link Game#onAction} refuses it
 * from anyone else, even from friends who have the mod too.
 */
class Owner {
	private static final Identifier FREEZE = Matchpoint.id("owner_freeze");
	private static final Identifier SIZE = Matchpoint.id("owner_size");
	private static final int LONGEST_MESSAGE = 100;
	/** Meant for the others when nobody is named, so the owner doesn't freeze or launch themselves. */
	private static final Set<String> FOR_OTHERS = Set.of("bring", "freeze", "empty", "limit", "launch", "glow", "size", "lightning", "givehand", "troll", "sneaky");
	/** How much bigger or smaller, by size: tiny, normal, giant. */
	private static final double[] SCALES = {-0.5, 0, 1};
	/** Effects the owner can turn on for someone until they turn them off. */
	static final Map<String, net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>> BOOSTS = new LinkedHashMap<>();
	static final Map<String, Integer> BOOST_LEVELS = Map.of("speed", 1, "strength", 0, "jump", 1, "invisible", 0);
	static final Map<String, String> BOOST_NAMES = Map.of("speed", "Speed", "strength", "Strength", "jump", "Jump boost", "invisible", "Invisible");

	static {
		BOOSTS.put("speed", MobEffects.SPEED);
		BOOSTS.put("strength", MobEffects.STRENGTH);
		BOOSTS.put("jump", MobEffects.JUMP_BOOST);
		BOOSTS.put("invisible", MobEffects.INVISIBILITY);
	}

	/** How fast the whole game runs, as the owner set it. */
	static final List<String> SPEEDS = List.of("slow", "normal", "fast");
	private static final float[] TICK_RATES = {10, 20, 40};

	private final Game game;
	private final Set<UUID> frozen = new HashSet<>();
	private final Set<UUID> safe = new HashSet<>();
	private final Set<UUID> flying = new HashSet<>();
	private final Set<UUID> glowing = new HashSet<>();
	/** -1 tiny, 1 giant. Normal isn't kept. */
	private final Map<UUID, Integer> sizes = new HashMap<>();
	/** What the owner stopped someone from doing. Kept on disk, so leaving and coming back doesn't undo it. */
	private final Map<UUID, Set<Limit>> limits = new HashMap<>();
	/** When someone last heard that they can't, so trying again and again doesn't flood their screen. */
	private final Map<UUID, Integer> warned = new HashMap<>();
	/** Effects someone has from the owner. */
	private final Map<UUID, Set<String>> boosts = new HashMap<>();
	/** The owner watching through someone's eyes, with where they were before. */
	private UUID watched;
	private Before beforeWatching;
	private int speed = 1;

	private record Before(GameType mode, net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> level, net.minecraft.world.phys.Vec3 pos, float yaw, float pitch) {
	}

	/** Took their own gear during this round. */
	private final Set<UUID> geared = new HashSet<>();

	/** On a dedicated server: who owns it. Null until an operator claims it. In a world someone hosts, that's always the host. */
	private UUID ownerId;
	private String ownerName = "";
	private Path file;

	/** Harmless pranks, see {@link Trolls}. */
	final Trolls trolls;
	/** Slow-burn pranks that stay on, see {@link Sneaky}. */
	final Sneaky sneaky;

	Owner(Game game) {
		this.game = game;
		this.trolls = new Trolls(game);
		this.sneaky = new Sneaky(game);
	}

	// Who the owner is

	private static class Saved {
		String owner;
		String name;
		Map<String, List<String>> limits = new LinkedHashMap<>();
	}

	void load(Path file) {
		this.file = file;
		try {
			if (!Files.exists(file)) return;
			Saved saved = Settings.GSON.fromJson(Files.readString(file), Saved.class);
			if (saved == null) return;
			if (saved.owner != null) ownerId = UUID.fromString(saved.owner);
			ownerName = saved.name == null ? "" : saved.name;
			if (saved.limits != null) saved.limits.forEach((id, names) -> {
				Set<Limit> set = EnumSet.noneOf(Limit.class);
				if (names != null) names.stream().map(Limit::named).filter(l -> l != null).forEach(set::add);
				if (!set.isEmpty()) limits.put(UUID.fromString(id), set);
			});
		} catch (IOException | JsonParseException | IllegalArgumentException e) {
			Matchpoint.LOGGER.warn("Could not read {}", file, e);
		}
	}

	private void save() {
		if (file == null) return;
		Saved saved = new Saved();
		saved.owner = ownerId == null ? null : ownerId.toString();
		saved.name = ownerName;
		limits.forEach((id, set) -> {
			if (!set.isEmpty()) saved.limits.put(id.toString(), set.stream().map(Limit::name).toList());
		});
		try {
			Files.writeString(file, Settings.GSON.toJson(saved));
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Could not save {}", file, e);
		}
	}

	/** Only one person is the owner, also when others have the mod or are operators. */
	boolean isOwner(ServerPlayer player) {
		if (!game.server.isDedicatedServer()) return game.server.isSingleplayerOwner(player.nameAndId());
		return player.getUUID().equals(ownerId);
	}

	/** On a dedicated server without an owner yet, the first operator who comes along becomes it. */
	void claim(ServerPlayer player) {
		if (!game.server.isDedicatedServer() || ownerId != null || !player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) return;
		handOver(player);
		player.sendSystemMessage(Component.literal("You're the owner of Matchpoint on this server. Only you get the owner's panel and powers, even if others have the mod or are operators. To hand it to someone else: /matchpoint owner <name>").withStyle(ChatFormatting.AQUA));
	}

	void handOver(ServerPlayer to) {
		ownerId = to.getUUID();
		ownerName = to.getPlainTextName();
		limits.remove(ownerId);
		save();
	}

	/** Who it is, for people. Empty when nobody has claimed it yet. */
	String ownerName() {
		return ownerId == null ? "" : ownerName;
	}

	// What someone may do

	boolean isFrozen(Player player) {
		return frozen.contains(player.getUUID());
	}

	boolean isSafe(Player player) {
		return safe.contains(player.getUUID());
	}

	boolean isFlying(Player player) {
		return flying.contains(player.getUUID());
	}

	boolean isGlowing(Player player) {
		return glowing.contains(player.getUUID());
	}

	/** -1 tiny, 0 normal, 1 giant. */
	int size(Player player) {
		return sizes.getOrDefault(player.getUUID(), 0);
	}

	/** Whether the owner stopped this player from doing it. The owner can't be stopped. */
	boolean blocks(Player player, Limit limit) {
		Set<Limit> set = limits.get(player.getUUID());
		if (set == null || !set.contains(limit)) return false;
		return !(player instanceof ServerPlayer p) || !isOwner(p);
	}

	List<String> limitsOf(Player player) {
		Set<Limit> set = limits.get(player.getUUID());
		return set == null ? List.of() : set.stream().map(Limit::name).toList();
	}

	/** Lets them know why nothing happened, now and then. */
	void warn(ServerPlayer player, Limit limit) {
		int now = game.server.getTickCount();
		Integer last = warned.get(player.getUUID());
		if (last != null && now - last < 40) return;
		warned.put(player.getUUID(), now);
		player.sendOverlayMessage(Component.literal("The owner stopped you from " + limit.what).withStyle(ChatFormatting.RED));
	}

	// Powers

	private record Turn(boolean freeze, boolean protect, boolean fly, boolean glow, boolean limit, boolean boost, boolean sneaky) {
	}

	/** The data says what to do, and to whom. Without a player it's for everyone. */
	void act(ServerPlayer owner, String data) {
		JsonObject json;
		try {
			json = Settings.GSON.fromJson(data, JsonObject.class);
		} catch (JsonParseException e) {
			return;
		}
		if (json == null || !json.has("do") || !json.get("do").isJsonPrimitive()) return;
		String what = json.get("do").getAsString();
		String text = json.has("text") && json.get("text").isJsonPrimitive() ? json.get("text").getAsString() : "";
		// The last power once more, with the same player and text.
		if (what.equals("again")) {
			int i = text.matches("[0-2]") ? Integer.parseInt(text) : 0;
			if (i < recent.size()) act(owner, recent.get(i)[0]);
			return;
		}
		String world = switch (what) {
			case "day" -> "Made it day";
			case "night" -> "Made it night";
			case "clear" -> "Cleared the sky";
			case "rain" -> "Made it rain";
			case "storm" -> "Started a storm";
			case "supplies" -> "Dropped supplies";
			case "wave" -> "Sent a wave";
			default -> null;
		};
		if (everyone(owner, what, text)) {
			if (world != null) remember(data, world);
			return;
		}
		List<ServerPlayer> players = new ArrayList<>(game.server.getPlayerList().getPlayers());
		if (json.has("player") && json.get("player").isJsonPrimitive()) {
			String id = json.get("player").getAsString();
			players.removeIf(p -> !p.getStringUUID().equals(id));
		} else if (FOR_OTHERS.contains(what)) {
			players.remove(owner);
		}
		Limit limit = Limit.named(text);
		if (what.equals("limit")) {
			// The owner can't stop themselves.
			players.removeIf(this::isOwner);
			if (limit == null) return;
		}
		if (players.isEmpty()) {
			// A power, or an Again button, for someone who has left since.
			if (json.has("player")) owner.sendOverlayMessage(Component.literal("They aren't here any more").withStyle(ChatFormatting.GRAY));
			return;
		}
		// For everyone at once, all of them end up the same.
		Turn turn = new Turn(players.stream().anyMatch(p -> !isFrozen(p)), players.stream().anyMatch(p -> !isSafe(p)), players.stream().anyMatch(p -> !isFlying(p)),
			players.stream().anyMatch(p -> !isGlowing(p)), limit != null && players.stream().anyMatch(p -> !blocks(p, limit)), players.stream().anyMatch(p -> !boosts(p).contains(text)), players.stream().anyMatch(p -> !sneaky.has(p, text)));
		for (ServerPlayer player : players) one(owner, player, what, text, turn);
		if (what.equals("limit")) save();
		// A quiet word that it worked, unless they did it to themselves and already got told.
		if (players.size() == 1 && players.getFirst() == owner) return;
		String who = players.size() == 1 ? players.getFirst().getPlainTextName() : "everyone";
		String done = switch (what) {
			case "bring" -> "Brought " + who + " to you";
			case "goto" -> "You're with " + who;
			case "heal" -> "Healed " + who;
			case "freeze" -> (turn.freeze() ? "Froze " : "Unfroze ") + who;
			case "protect" -> (turn.protect() ? "Protected " : "Stopped protecting ") + who;
			case "fly" -> who + (turn.fly() ? " can fly" : " can't fly any more");
			case "limit" -> turn.limit() ? "Stopped " + who + " from " + limit.what : who + " can go back to " + limit.what;
			case "launch" -> "Launched " + who;
			case "glow" -> who + (turn.glow() ? " glows" : " stopped glowing");
			case "size" -> who + (text.equals("tiny") ? " is tiny" : text.equals("giant") ? " is a giant" : " is back to normal size");
			case "empty" -> "Emptied the items of " + who;
			case "life" -> "Gave " + who + " an extra life";
			case "out" -> "Took " + who + " out of the round";
			case "in" -> "Put " + who + " in the round";
			case "boost" -> (turn.boost() ? "Gave " + who + " " : "Took away the ") + BOOST_NAMES.getOrDefault(text, "").toLowerCase() + (turn.boost() ? "" : " of " + who);
			case "swapme" -> "You swapped places with " + who;
			case "tell" -> "Sent to " + who;
			case "lightning" -> "Lightning on " + who;
			case "troll" -> Trolls.named(text) == null ? null : Trolls.named(text).name() + ": " + who;
			case "sneaky" -> Sneaky.named(text) == null ? null : Sneaky.named(text).name() + (turn.sneaky() ? " is on for " : " is off for ") + who;
			case "givegear", "givehand" -> "Gave " + who + " the items";
			default -> null;
		};
		if (done == null) return;
		done = Character.toUpperCase(done.charAt(0)) + done.substring(1);
		owner.sendOverlayMessage(Component.literal(done).withStyle(ChatFormatting.GREEN));
		if (REPEATABLE.contains(what)) remember(data, done);
	}

	/** Powers that do the same thing again, not turn something off again. */
	private static final Set<String> REPEATABLE = Set.of("bring", "goto", "heal", "launch", "life", "lightning", "troll", "givegear", "givehand", "swapme", "tell", "size");
	/** The last three powers that can be done again, newest first: as they came, and what they did. */
	private final List<String[]> recent = new ArrayList<>();

	private void remember(String data, String label) {
		recent.removeIf(r -> r[1].equals(label));
		recent.addFirst(new String[] {data, label});
		while (recent.size() > 3) recent.removeLast();
	}

	String lastLabel() {
		return recent.isEmpty() ? "" : recent.getFirst()[1];
	}

	List<String> recentLabels() {
		return recent.stream().map(r -> r[1]).toList();
	}

	private void one(ServerPlayer owner, ServerPlayer player, String what, String text, Turn turn) {
		Contestant c = game.contestants.get(player.getUUID());
		switch (what) {
			case "bring" -> {
				if (player == owner || !player.isAlive()) return;
				player.stopRiding();
				player.teleportTo(owner.level(), owner.getX(), owner.getY(), owner.getZ(), Set.of(), player.getYRot(), player.getXRot(), true);
				player.resetFallDistance();
			}
			case "goto" -> {
				if (player == owner) return;
				owner.stopRiding();
				owner.teleportTo(player.level(), player.getX(), player.getY(), player.getZ(), Set.of(), owner.getYRot(), owner.getXRot(), true);
				owner.resetFallDistance();
			}
			case "heal" -> {
				if (player.isAlive()) PlayerBackup.heal(player);
			}
			case "freeze" -> {
				if (turn.freeze()) frozen.add(player.getUUID());
				else frozen.remove(player.getUUID());
				hold(player, turn.freeze());
				tell(player, turn.freeze() ? "The owner froze you" : "You can move again");
			}
			case "protect" -> {
				if (turn.protect()) safe.add(player.getUUID());
				else safe.remove(player.getUUID());
				tell(player, turn.protect() ? "Nothing can hurt you now" : "You can be hurt again");
			}
			case "fly" -> {
				if (turn.fly()) flying.add(player.getUUID());
				else flying.remove(player.getUUID());
				fly(player, turn.fly());
				tell(player, turn.fly() ? "You can fly. Press jump twice" : "You can't fly any more");
			}
			case "limit" -> {
				Limit limit = Limit.named(text);
				if (limit == null || isOwner(player)) return;
				Set<Limit> set = limits.computeIfAbsent(player.getUUID(), id -> EnumSet.noneOf(Limit.class));
				if (turn.limit()) set.add(limit);
				else set.remove(limit);
				if (set.isEmpty()) limits.remove(player.getUUID());
				player.sendOverlayMessage(Component.literal(turn.limit() ? "The owner stopped you from " + limit.what : "You can go back to " + limit.what).withStyle(turn.limit() ? ChatFormatting.RED : ChatFormatting.GREEN));
			}
			case "launch" -> {
				if (!player.isAlive() || player.isSpectator()) return;
				player.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 10, 30, false, false));
				// Coming down gently, so it's only for fun.
				player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 120, 0, false, false));
				player.playSound(SoundEvents.NOTE_BLOCK_PLING.value(), 1, 2);
				tell(player, "Wheee!");
			}
			case "glow" -> {
				if (turn.glow()) {
					glowing.add(player.getUUID());
					player.addEffect(new MobEffectInstance(MobEffects.GLOWING, 40, 0, false, false));
				} else {
					glowing.remove(player.getUUID());
					// Sudden death and other rules outline people for good. Only take away the owner's glow.
					MobEffectInstance glow = player.getEffect(MobEffects.GLOWING);
					if (glow != null && !glow.isInfiniteDuration()) player.removeEffect(MobEffects.GLOWING);
				}
			}
			case "size" -> {
				int size = switch (text) {
					case "tiny" -> -1;
					case "giant" -> 1;
					default -> 0;
				};
				if (size == 0) sizes.remove(player.getUUID());
				else sizes.put(player.getUUID(), size);
				resize(player, size);
				tell(player, size < 0 ? "You're tiny now" : size > 0 ? "You're a giant now" : "You're your normal size again");
			}
			case "empty" -> player.getInventory().clearContent();
			case "life" -> {
				if (c == null || c.lives <= 0 || !game.settings.usesLives()) return;
				c.lives++;
				game.showBoard();
				tell(player, "You got an extra life");
			}
			case "out" -> game.takeOut(player);
			case "in" -> game.putIn(player);
			case "kick" -> {
				if (player != owner && !isOwner(player)) player.connection.disconnect(Component.literal("The owner took you out of the game"));
			}
			case "boost" -> {
				var effect = BOOSTS.get(text);
				if (effect == null) return;
				Set<String> set = boosts.computeIfAbsent(player.getUUID(), id -> new HashSet<>());
				if (turn.boost()) {
					set.add(text);
					player.addEffect(new MobEffectInstance(effect, 60, BOOST_LEVELS.get(text), false, false));
				} else {
					set.remove(text);
					MobEffectInstance now = player.getEffect(effect);
					if (now != null && !now.isInfiniteDuration()) player.removeEffect(effect);
				}
				if (set.isEmpty()) boosts.remove(player.getUUID());
				tell(player, (turn.boost() ? "The owner gave you " : "No more ") + BOOST_NAMES.get(text).toLowerCase());
			}
			case "swapme" -> {
				if (player == owner || !player.isAlive() || !owner.isAlive()) return;
				var at = owner.position();
				var level = owner.level();
				float yaw = owner.getYRot(), pitch = owner.getXRot();
				owner.teleportTo(player.level(), player.getX(), player.getY(), player.getZ(), Set.of(), player.getYRot(), player.getXRot(), true);
				player.teleportTo(level, at.x, at.y, at.z, Set.of(), yaw, pitch, true);
				owner.resetFallDistance();
				player.resetFallDistance();
				tell(player, "The owner swapped places with you");
			}
			case "lightning" -> {
				// Only for show: it doesn't hurt or set anything on fire.
				var bolt = net.minecraft.world.entity.EntityTypes.LIGHTNING_BOLT.create(player.level(), net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
				if (bolt == null) return;
				bolt.setVisualOnly(true);
				bolt.snapTo(player.position());
				player.level().addFreshEntity(bolt);
			}
			case "watch" -> watch(owner, player);
			case "tell" -> {
				// A message on just their screen, and in their chat.
				String message = text.strip();
				if (message.isEmpty()) return;
				if (message.length() > LONGEST_MESSAGE) message = message.substring(0, LONGEST_MESSAGE);
				Component shown = Component.literal(message).withStyle(ChatFormatting.YELLOW);
				player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket(0, 70, 10));
				player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(shown));
				player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(Component.empty()));
				player.sendSystemMessage(Component.literal(owner.getPlainTextName() + " to you: ").withStyle(ChatFormatting.GOLD).append(shown));
				Game.soundFor(player, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.2f);
			}
			case "troll" -> trolls.play(player, text);
			case "sneaky" -> sneaky.set(player, text, turn.sneaky());
			case "givegear" -> {
				Loadout loadout;
				try {
					loadout = Settings.GSON.fromJson(text, Loadout.class);
				} catch (JsonParseException e) {
					return;
				}
				if (loadout == null || loadout.slots == null || !player.isAlive()) return;
				for (ItemStack stack : loadout.read(player.level().registryAccess())) if (!stack.isEmpty()) Game.hand(player, stack);
				tell(player, "The owner gave you " + (loadout.name == null ? "some gear" : loadout.name));
				player.playSound(SoundEvents.ARMOR_EQUIP_NETHERITE.value(), 1, 1);
			}
			case "givehand" -> {
				ItemStack held = owner.getMainHandItem();
				if (held.isEmpty() || player == owner || !player.isAlive()) return;
				Game.hand(player, held.copy());
				tell(player, "The owner gave you " + held.getCount() + " " + held.getHoverName().getString());
			}
			default -> {
			}
		}
	}

	/** True when it was something for the whole round instead of for players. */
	private boolean everyone(ServerPlayer owner, String what, String text) {
		switch (what) {
			case "say" -> {
				String message = text.strip();
				if (message.isEmpty()) return true;
				if (message.length() > LONGEST_MESSAGE) message = message.substring(0, LONGEST_MESSAGE);
				// Big letters only fit so much.
				Component shown = Component.literal(message).withStyle(ChatFormatting.YELLOW);
				game.title(message.length() <= 20 ? shown : Component.empty(), message.length() <= 20 ? Component.empty() : shown, 80);
				game.broadcast(Component.literal(owner.getPlainTextName() + ": ").withStyle(ChatFormatting.GOLD).append(shown));
				game.sound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1);
			}
			case "gear" -> gear(owner, text);
			case "supplies" -> {
				if (game.phase() == Phase.FIGHT) game.dropSupplies();
			}
			case "wave" -> game.waveNow();
			case "sudden" -> game.suddenDeathNow();
			case "finish" -> game.finishNow();
			case "swap" -> game.swapNow();
			case "speed" -> {
				int i = SPEEDS.indexOf(text);
				if (i < 0) return true;
				speed = i;
				game.server.tickRateManager().setTickRate(TICK_RATES[i]);
				for (ServerPlayer player : game.server.getPlayerList().getPlayers()) tell(player, i == 1 ? "The game runs at normal speed again" : i == 0 ? "Slow motion!" : "Everything is fast now!");
			}
			case "day", "night" -> {
				// The next morning or nightfall, so the day count still goes forward.
				long now = game.server.overworld().getOverworldClockTime();
				long at = what.equals("day") ? 1000 : 13000;
				game.setTime(now - Math.floorMod(now, 24000) + at + (Math.floorMod(now, 24000) >= at ? 24000 : 0));
			}
			case "clear", "rain", "storm" -> game.server.setWeatherParameters(what.equals("clear") ? 6000 : 0, what.equals("clear") ? 0 : 6000, !what.equals("clear"), what.equals("storm"));
			case "undoall" -> {
				// Everything the owner did to anyone, undone at once. What they stopped people from doing stays.
				for (ServerPlayer player : game.server.getPlayerList().getPlayers()) {
					if (frozen.remove(player.getUUID())) hold(player, false);
					if (flying.remove(player.getUUID())) fly(player, false);
					if (sizes.remove(player.getUUID()) != null) resize(player, 0);
					if (glowing.remove(player.getUUID())) {
						MobEffectInstance glow = player.getEffect(MobEffects.GLOWING);
						if (glow != null && !glow.isInfiniteDuration()) player.removeEffect(MobEffects.GLOWING);
					}
					for (String boost : List.copyOf(boosts(player))) {
						MobEffectInstance now = player.getEffect(BOOSTS.get(boost));
						if (now != null && !now.isInfiniteDuration()) player.removeEffect(BOOSTS.get(boost));
					}
					boosts.remove(player.getUUID());
					safe.remove(player.getUUID());
				}
				sneaky.clear(null);
				trolls.undo(null);
				if (watched != null) stopWatching();
				owner.sendOverlayMessage(Component.literal("Undid all your powers on everyone").withStyle(ChatFormatting.GREEN));
			}
			case "unlimit" -> {
				// Lets everyone do everything again, also who isn't here right now.
				limits.clear();
				save();
				for (ServerPlayer player : game.server.getPlayerList().getPlayers()) if (!isOwner(player)) tell(player, "The owner let everyone do everything again");
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	/** Gives the owner everything in their own gear. What was in the way moves aside, so nothing is lost. */
	private void gear(ServerPlayer owner, String data) {
		Loadout loadout;
		try {
			loadout = Settings.GSON.fromJson(data, Loadout.class);
		} catch (JsonParseException e) {
			return;
		}
		if (loadout == null || loadout.slots == null || !owner.isAlive()) return;
		List<ItemStack> items = loadout.read(owner.level().registryAccess());
		Inventory inventory = owner.getInventory();
		List<ItemStack> aside = new ArrayList<>();
		for (int i = 0; i < items.size(); i++) {
			if (items.get(i).isEmpty()) continue;
			ItemStack before = inventory.getItem(i);
			// The same kind of item is just made new again, so a second click doesn't double it.
			if (!before.isEmpty() && !before.is(items.get(i).getItem())) aside.add(before);
			inventory.setItem(i, items.get(i));
		}
		aside.forEach(stack -> Game.hand(owner, stack));
		geared.add(owner.getUUID());
		owner.sendOverlayMessage(Component.literal("You got " + (loadout.name == null ? "your gear" : loadout.name)).withStyle(ChatFormatting.LIGHT_PURPLE));
		owner.playSound(SoundEvents.ARMOR_EQUIP_NETHERITE.value(), 1, 1);
	}

	Set<String> boosts(Player player) {
		return boosts.getOrDefault(player.getUUID(), Set.of());
	}

	String speed() {
		return SPEEDS.get(speed);
	}

	UUID watched() {
		return watched;
	}

	/** The owner, while they look through someone's eyes, so the game leaves their view alone. */
	UUID watchedBy() {
		return watched == null ? null : ownerId != null ? ownerId : game.server.getPlayerList().getPlayers().stream().filter(this::isOwner).map(ServerPlayer::getUUID).findFirst().orElse(null);
	}

	/** The owner sees through someone's eyes, in spectator mode. A second time puts them back. */
	private void watch(ServerPlayer owner, ServerPlayer player) {
		if (player == owner || game.replaying()) return;
		if (player.getUUID().equals(watched)) {
			stopWatching();
			return;
		}
		Contestant mine = game.contestants.get(owner.getUUID());
		if (watched == null && mine != null && mine.in() && game.phase().running()) {
			owner.sendOverlayMessage(Component.literal("You're in the round. Watch them once you're out or the round is over.").withStyle(ChatFormatting.YELLOW));
			return;
		}
		if (watched == null) beforeWatching = new Before(owner.gameMode(), owner.level().dimension(), owner.position(), owner.getYRot(), owner.getXRot());
		watched = player.getUUID();
		owner.setGameMode(GameType.SPECTATOR);
		owner.teleportTo(player.level(), player.getX(), player.getY(), player.getZ(), Set.of(), player.getYRot(), player.getXRot(), true);
		owner.setCamera(player);
		owner.sendOverlayMessage(Component.literal("Watching " + player.getPlainTextName() + ". Click Stop watching on their page to come back.").withStyle(ChatFormatting.AQUA));
	}

	private ServerPlayer ownerOnline() {
		return game.server.getPlayerList().getPlayers().stream().filter(this::isOwner).findFirst().orElse(null);
	}

	/** Sneaking or a new round would let go of the camera, so it's held on to. */
	private void keepWatching() {
		ServerPlayer owner = ownerOnline();
		ServerPlayer target = game.server.getPlayerList().getPlayer(watched);
		if (owner == null || target == null) {
			stopWatching();
			return;
		}
		if (owner.getCamera() != target && game.server.getTickCount() % 10 == 0) {
			if (owner.level() != target.level() || owner.distanceToSqr(target) > 64 * 64) owner.teleportTo(target.level(), target.getX(), target.getY(), target.getZ(), Set.of(), owner.getYRot(), owner.getXRot(), true);
			owner.setCamera(target);
		}
	}

	void stopWatching() {
		if (watched == null) return;
		ServerPlayer owner = ownerOnline();
		watched = null;
		Before b = beforeWatching;
		beforeWatching = null;
		if (owner == null) return;
		owner.setCamera(owner);
		if (b != null) putBack(owner, b);
	}

	private void putBack(ServerPlayer player, Before b) {
		var level = game.server.getLevel(b.level());
		if (level == null) level = game.server.overworld();
		player.teleportTo(level, b.pos().x, b.pos().y, b.pos().z, Set.of(), b.yaw(), b.pitch(), true);
		player.setGameMode(b.mode());
	}

	/** Banned items and limits don't take the owner's own gear away for the rest of the round. */
	boolean hasGear(ServerPlayer player) {
		return geared.contains(player.getUUID());
	}

	private static void tell(ServerPlayer player, String text) {
		player.sendOverlayMessage(Component.literal(text).withStyle(ChatFormatting.AQUA));
	}

	private static void hold(ServerPlayer player, boolean on) {
		Game.setModifier(player, Attributes.MOVEMENT_SPEED, FREEZE, on ? -1 : 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		Game.setModifier(player, Attributes.JUMP_STRENGTH, FREEZE, on ? -1 : 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
	}

	private static void resize(ServerPlayer player, int size) {
		Game.setModifier(player, Attributes.SCALE, SIZE, SCALES[size + 1], AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
	}

	private static void fly(ServerPlayer player, boolean on) {
		GameType mode = player.gameMode();
		if (mode == GameType.CREATIVE || mode == GameType.SPECTATOR || player.getAbilities().mayfly == on) return;
		player.getAbilities().mayfly = on;
		if (!on) player.getAbilities().flying = false;
		player.onUpdateAbilities();
	}

	/** Coming back to life, a new round or changing game mode undoes these, so they are kept up. */
	void tick() {
		trolls.tick();
		sneaky.tick();
		if (watched != null) keepWatching();
		if (frozen.isEmpty() && flying.isEmpty() && glowing.isEmpty() && sizes.isEmpty() && boosts.isEmpty() || game.server.getTickCount() % 10 != 0) return;
		for (ServerPlayer player : game.server.getPlayerList().getPlayers()) {
			if (isFrozen(player)) hold(player, true);
			if (isFlying(player)) fly(player, true);
			if (isGlowing(player)) player.addEffect(new MobEffectInstance(MobEffects.GLOWING, 40, 0, false, false));
			if (size(player) != 0) resize(player, size(player));
			for (String boost : boosts(player)) player.addEffect(new MobEffectInstance(BOOSTS.get(boost), 60, BOOST_LEVELS.get(boost), false, false));
		}
	}

	/** Nobody stays frozen after the round. */
	void end() {
		for (ServerPlayer player : game.server.getPlayerList().getPlayers()) if (frozen.remove(player.getUUID())) hold(player, false);
		frozen.clear();
		geared.clear();
		trolls.undo(null);
		if (watched != null) stopWatching();
		// The game's speed doesn't outlast the round, so nobody is left in slow motion.
		if (speed != 1) {
			speed = 1;
			game.server.tickRateManager().setTickRate(20);
		}
	}

	/** They left. What the owner stopped them from doing stays, the rest is undone. */
	void forget(ServerPlayer player) {
		if (frozen.remove(player.getUUID())) hold(player, false);
		if (flying.remove(player.getUUID())) fly(player, false);
		if (sizes.remove(player.getUUID()) != null) resize(player, 0);
		glowing.remove(player.getUUID());
		boosts.remove(player.getUUID());
		trolls.undo(player.getUUID());
		sneaky.forget(player);
		if (player.getUUID().equals(watched)) stopWatching();
		if (isOwner(player) && watched != null) {
			watched = null;
			ServerPlayer self = player;
			Before b = beforeWatching;
			beforeWatching = null;
			if (b != null) putBack(self, b);
		}
		safe.remove(player.getUUID());
		warned.remove(player.getUUID());
	}
}
