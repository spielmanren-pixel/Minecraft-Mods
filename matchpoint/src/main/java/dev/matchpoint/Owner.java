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
	private static final Identifier HEARTS = Matchpoint.id("owner_hearts");
	private static final int LONGEST_MESSAGE = 100;
	/** Meant for the others when nobody is named, so the owner doesn't freeze or launch themselves. */
	private static final Set<String> FOR_OTHERS = Set.of("sic", "bring", "freeze", "empty", "limit", "launch", "glow", "size", "lightning", "givehand", "troll", "sneaky", "surprise", "fireworks");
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
	/** Hearts on top of what everyone has, or below zero for fewer. None isn't kept. */
	private final Map<UUID, Integer> hearts = new HashMap<>();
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
		player.sendSystemMessage(Component.literal("You're the owner of Matchpoint here. Only you have the owner powers. To give them to someone else: /matchpoint owner <name>").withStyle(ChatFormatting.AQUA));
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
			case "twist" -> "Added a twist";
			case "event" -> Events.named(text) == null ? "Something happens" : Events.named(text).label();
			case "flip" -> "Flipped a coin";
			case "pick" -> "Picked someone";
			case "dice" -> "Rolled a die";
			case "swaptwo" -> "Swapped two players";
			case "show" -> "Set off fireworks";
			case "reveal" -> "Showed where everyone is";
			case "loot" -> "Gave everyone random loot";
			default -> null;
		};
		result = null;
		if (everyone(owner, what, text)) {
			if (result == null) result = world;
			else if (world != null) {
				owner.sendOverlayMessage(Component.literal(result).withStyle(ChatFormatting.GRAY));
				return;
			}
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
			if (json.has("player")) owner.sendOverlayMessage(Component.literal("They left").withStyle(ChatFormatting.GRAY));
			return;
		}
		// For everyone at once, all of them end up the same.
		Turn turn = new Turn(players.stream().anyMatch(p -> !isFrozen(p)), players.stream().anyMatch(p -> !isSafe(p)), players.stream().anyMatch(p -> !isFlying(p)),
			players.stream().anyMatch(p -> !isGlowing(p)), limit != null && players.stream().anyMatch(p -> !blocks(p, limit)), players.stream().anyMatch(p -> !boosts(p).contains(text)), players.stream().anyMatch(p -> !sneaky.has(p, text)));
		int worked = 0;
		for (ServerPlayer player : players) if (one(owner, player, what, text, turn)) worked++;
		if (what.equals("limit")) save();
		String whom = players.size() == 1 ? players.getFirst() == owner ? "you" : players.getFirst().getPlainTextName() : "anyone";
		if (worked == 0) {
			// Saying it worked when it didn't would only confuse.
			result = switch (what) {
				case "life", "lesslife" -> game.phase() != Phase.FIGHT ? "You can only do that during a fight" : !game.settings.usesLives() ? "There are no lives in this game" : "That can't be done for " + whom + " right now";
				case "in" -> "Can't put " + whom + " in right now";
				case "out" -> "Not in the round right now: " + whom;
				case "start" -> "There's no start to go back to for " + whom;
				case "givehand" -> owner.getMainHandItem().isEmpty() ? "Hold something first" : "Can't give that to " + whom + " right now";
				case "repair" -> "Nothing to repair for " + whom;
				case "troll" -> "That one doesn't work on " + whom + " right now";
				case "watch" -> null;
				case "kick" -> "The owner can't be kicked";
				default -> "That did nothing for " + whom + " right now";
			};
			if (result != null) owner.sendOverlayMessage(Component.literal(result).withStyle(ChatFormatting.GRAY));
			return;
		}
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
			case "sic" -> "The bots are after " + who;
			case "launch" -> "Launched " + who;
			case "glow" -> who + (turn.glow() ? " glows" : " stopped glowing");
			case "size" -> who + (text.equals("tiny") ? " is tiny" : text.equals("giant") ? " is a giant" : " is back to normal size");
			case "empty" -> "Emptied the items of " + who;
			case "life" -> "Gave " + who + " an extra life";
			case "lesslife" -> "Took a life from " + who;
			case "hearts" -> text.equals("normal") ? who + (players.size() == 1 ? " has" : " have") + " normal hearts again" : "Gave " + who + (text.equals("more") ? " two more hearts" : " two hearts less");
			case "start" -> "Sent " + who + " back to the start";
			case "repair" -> "Repaired the items of " + who;
			case "surprise" -> "Gave " + who + " a surprise";
			case "fireworks" -> "Fireworks for " + who;
			case "out" -> "Took " + who + " out of the round";
			case "in" -> "Put " + who + " in the round";
			case "boost" -> (turn.boost() ? "Gave " + who + " " : "Took away the ") + BOOST_NAMES.getOrDefault(text, "").toLowerCase() + (turn.boost() ? "" : " of " + who);
			case "swapme" -> "You swapped places with " + who;
			case "tell" -> "Sent to " + who;
			case "lightning" -> "Lightning on " + who;
			case "troll" -> text.equals("random") ? "A random prank on " + who : Trolls.named(text) == null ? null : Trolls.named(text).name() + ": " + who;
			case "sneaky" -> Sneaky.named(text) == null ? null : Sneaky.named(text).name() + (turn.sneaky() ? " is on for " : " is off for ") + who;
			case "givegear", "givehand" -> "Gave " + who + " the items";
			default -> null;
		};
		if (done == null) return;
		done = Character.toUpperCase(done.charAt(0)) + done.substring(1);
		result = done;
		owner.sendOverlayMessage(Component.literal(done).withStyle(ChatFormatting.GREEN));
		if (REPEATABLE.contains(what)) remember(data, done);
	}

	/** Powers that do the same thing again, not turn something off again. */
	private static final Set<String> REPEATABLE = Set.of("bring", "goto", "heal", "launch", "life", "lightning", "troll", "givegear", "givehand", "swapme", "tell", "size", "start", "repair", "surprise", "fireworks", "hearts");
	/** How the last power went, for the menu that asked for it. Null when there's nothing to say. */
	private String result;

	String result() {
		return result;
	}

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

	/** False when it did nothing. */
	private boolean one(ServerPlayer owner, ServerPlayer player, String what, String text, Turn turn) {
		Contestant c = game.contestants.get(player.getUUID());
		switch (what) {
			case "bring" -> {
				if (player == owner || !player.isAlive()) return false;
				player.stopRiding();
				player.teleportTo(owner.level(), owner.getX(), owner.getY(), owner.getZ(), Set.of(), player.getYRot(), player.getXRot(), true);
				player.resetFallDistance();
			}
			case "goto" -> {
				if (player == owner) return false;
				owner.stopRiding();
				owner.teleportTo(player.level(), player.getX(), player.getY(), player.getZ(), Set.of(), owner.getYRot(), owner.getXRot(), true);
				owner.resetFallDistance();
			}
			case "heal" -> {
				if (!player.isAlive()) return false;
				PlayerBackup.heal(player);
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
				if (limit == null || isOwner(player)) return false;
				Set<Limit> set = limits.computeIfAbsent(player.getUUID(), id -> EnumSet.noneOf(Limit.class));
				if (turn.limit()) set.add(limit);
				else set.remove(limit);
				if (set.isEmpty()) limits.remove(player.getUUID());
				player.sendOverlayMessage(Component.literal(turn.limit() ? "The owner stopped you from " + limit.what : "You can go back to " + limit.what).withStyle(turn.limit() ? ChatFormatting.RED : ChatFormatting.GREEN));
			}
			case "launch" -> {
				if (!player.isAlive() || player.isSpectator()) return false;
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
				if (c == null || c.lives <= 0 || !game.settings.usesLives()) return false;
				c.lives++;
				game.showBoard();
				tell(player, "You got an extra life");
			}
			case "lesslife" -> {
				if (c == null || c.lives <= 1 || !game.settings.usesLives()) return false;
				c.lives--;
				game.showBoard();
				tell(player, "The owner took a life. You have " + c.lives + " left");
			}
			case "hearts" -> {
				int now = text.equals("normal") ? 0 : Math.clamp(hearts(player) + (text.equals("less") ? -2 : 2), -9, 100);
				if (now == hearts(player)) return false;
				if (now == 0) hearts.remove(player.getUUID());
				else hearts.put(player.getUUID(), now);
				boolean full = player.getHealth() >= player.getMaxHealth();
				moreHearts(player, now);
				if (full && player.isAlive()) player.setHealth(player.getMaxHealth());
				tell(player, now == 0 ? "You have your normal hearts again" : "You have " + Math.abs(now) + (now > 0 ? " more hearts" : " hearts less"));
			}
			case "start" -> {
				if (c == null || c.spot == null || !c.in() || game.phase() != Phase.FIGHT || !player.isAlive()) return false;
				player.stopRiding();
				game.moveTo(player, c.spot, c.yaw);
				player.resetFallDistance();
				tell(player, "Back to the start");
			}
			case "repair" -> {
				boolean any = false;
				for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
					ItemStack stack = player.getInventory().getItem(i);
					if (stack.isEmpty() || !stack.isDamaged()) continue;
					stack.setDamageValue(0);
					any = true;
				}
				if (!any) return false;
				tell(player, "Your items are as good as new");
			}
			case "surprise" -> {
				if (!player.isAlive() || player.isSpectator()) return false;
				ItemStack gift = game.itemRules.randomItem(player.getRandom(), player.level().registryAccess());
				if (gift.isEmpty()) return false;
				tell(player, "A surprise from the owner: " + gift.getHoverName().getString());
				Game.hand(player, gift);
				Game.soundFor(player, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.6f);
			}
			case "fireworks" -> game.fireworks(player.level(), player.position(), 3);
			case "out" -> {
				if (c == null || !c.in() || game.phase() != Phase.FIGHT) return false;
				game.takeOut(player);
			}
			case "in" -> {
				if (!game.canPutIn(player)) return false;
				game.putIn(player);
			}
			case "sic" -> {
				if (game.phase() != Phase.FIGHT || !game.bots.sic(player.getUUID())) return false;
			}
			case "kick" -> {
				if (player == owner || isOwner(player)) return false;
				if (Bots.is(player)) {
					game.bots.leave(player.getUUID());
					return true;
				}
				player.connection.disconnect(Component.literal("The owner took you out of this round"));
			}
			case "boost" -> {
				var effect = BOOSTS.get(text);
				if (effect == null) return false;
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
				if (player == owner || !player.isAlive() || !owner.isAlive()) return false;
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
				if (bolt == null) return false;
				bolt.setVisualOnly(true);
				bolt.snapTo(player.position());
				player.level().addFreshEntity(bolt);
			}
			case "watch" -> watch(owner, player);
			case "tell" -> {
				// A message on just their screen, and in their chat.
				String message = text.strip();
				if (message.isEmpty()) return false;
				if (message.length() > LONGEST_MESSAGE) message = message.substring(0, LONGEST_MESSAGE);
				Component shown = Component.literal(message).withStyle(ChatFormatting.YELLOW);
				player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket(0, 70, 10));
				player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(shown));
				player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(Component.empty()));
				player.sendSystemMessage(Component.literal(owner.getPlainTextName() + " to you: ").withStyle(ChatFormatting.GOLD).append(shown));
				Game.soundFor(player, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.2f);
			}
			case "troll" -> {
				return trolls.play(player, text.equals("random") ? Trolls.GENTLE.get(player.getRandom().nextInt(Trolls.GENTLE.size())) : text);
			}
			case "sneaky" -> sneaky.set(player, text, turn.sneaky());
			case "givegear" -> {
				Loadout loadout;
				try {
					loadout = Settings.GSON.fromJson(text, Loadout.class);
				} catch (JsonParseException e) {
					return false;
				}
				if (loadout == null || loadout.slots == null || !player.isAlive()) return false;
				for (ItemStack stack : loadout.read(player.level().registryAccess())) if (!stack.isEmpty()) Game.hand(player, stack);
				tell(player, "The owner gave you " + (loadout.name == null ? "some gear" : loadout.name));
				player.playSound(SoundEvents.ARMOR_EQUIP_NETHERITE.value(), 1, 1);
			}
			case "givehand" -> {
				ItemStack held = owner.getMainHandItem();
				if (held.isEmpty() || player == owner || !player.isAlive()) return false;
				Game.hand(player, held.copy());
				tell(player, "The owner gave you " + held.getCount() + " " + held.getHoverName().getString());
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	/** Hearts from the owner, on top of or below what everyone has. */
	int hearts(Player player) {
		return hearts.getOrDefault(player.getUUID(), 0);
	}

	private static void moreHearts(ServerPlayer player, int more) {
		Game.setModifier(player, Attributes.MAX_HEALTH, HEARTS, more * 2, AttributeModifier.Operation.ADD_VALUE);
		if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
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
				if (inFight()) game.dropSupplies();
			}
			case "wave" -> {
				if (inFight()) game.waveNow();
			}
			case "sudden" -> {
				if (inFight()) game.suddenDeathNow();
			}
			case "finish" -> {
				if (inFight()) game.finishNow();
			}
			case "swap" -> {
				if (inFight()) game.swapNow();
			}
			case "swaptwo" -> {
				if (inFight() && !game.twists.swapTwo()) result = "You need 2 players for that";
			}
			case "twist" -> {
				if (inFight() && game.twists.surprise() == null) result = "Every twist is already on";
			}
			case "event" -> {
				if (!inFight()) break;
				String problem = game.events.now(text);
				if (problem != null) result = problem;
			}
			case "minute" -> {
				if (inFight()) result = game.changeTime(text.equals("less") ? -1 : 1);
			}
			case "reveal" -> {
				if (inFight()) game.eachFighter((c, p) -> p.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200, 0, false, false)));
			}
			case "loot" -> {
				if (inFight()) game.eachFighter((c, p) -> {
					for (int i = 0; i < 3; i++) Game.hand(p, game.itemRules.randomItem(p.getRandom(), p.level().registryAccess()));
					tell(p, "3 random items from the owner");
				});
			}
			case "show" -> showLeft = 200;
			case "countdown" -> {
				int from = text.matches("[0-9]{1,2}") ? Math.clamp(Integer.parseInt(text), 1, 60) : 3;
				countLeft = from * 20 + 1;
				result = "Counting down from " + from;
			}
			case "flip" -> {
				spinning = new Spin(List.of("Heads", "Tails"), "It's ", 24);
			}
			case "dice" -> {
				spinning = new Spin(List.of("1", "2", "3", "4", "5", "6"), "It's a ", 24);
			}
			case "pick" -> {
				List<String> names = game.server.getPlayerList().getPlayers().stream().map(ServerPlayer::getPlainTextName).toList();
				spinning = new Spin(names, "It's ", 40);
			}
			case "machine" -> {
				machine = !machine;
				nextPrank = game.server.getTickCount() + 600;
				result = machine ? "The prank machine is on: a small prank every few minutes" : "The prank machine is off";
				owner.sendOverlayMessage(Component.literal(result).withStyle(machine ? ChatFormatting.GREEN : ChatFormatting.GRAY));
			}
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
					if (hearts.remove(player.getUUID()) != null) moreHearts(player, 0);
				}
				machine = false;
				sneaky.clear(null);
				trolls.undo(null);
				if (watched != null) stopWatching();
				owner.sendOverlayMessage(Component.literal("All your powers are off").withStyle(ChatFormatting.GREEN));
			}
			case "unlimit" -> {
				// Lets everyone do everything again, also who isn't here right now.
				limits.clear();
				save();
				for (ServerPlayer player : game.server.getPlayerList().getPlayers()) if (!isOwner(player)) tell(player, "You can do everything again");
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	private boolean inFight() {
		if (game.phase() == Phase.FIGHT) return true;
		result = "You can only do that during a fight";
		return false;
	}

	// Things on everyone's screen that take a moment

	/** A name, a side of a coin or a number that spins before it lands. */
	private static final class Spin {
		final List<String> choices;
		final String before;
		int left;
		String now = "";

		Spin(List<String> choices, String before, int left) {
			this.choices = choices;
			this.before = before;
			this.left = left;
		}
	}

	private Spin spinning;
	/** Ticks left of the big countdown and the fireworks show. */
	private int countLeft;
	private int showLeft;
	/** A small random prank on a random friend, every few minutes. */
	private boolean machine;
	private int nextPrank;

	boolean machine() {
		return machine;
	}

	private void tickShow() {
		var random = game.server.overworld().getRandom();
		int now = game.server.getTickCount();
		if (countLeft > 0) {
			countLeft--;
			if (countLeft % 20 == 0) {
				int n = countLeft / 20;
				if (n > 0) {
					game.title(Component.literal(String.valueOf(n)).withStyle(n == 1 ? ChatFormatting.RED : n == 2 ? ChatFormatting.YELLOW : ChatFormatting.GREEN, ChatFormatting.BOLD), Component.empty(), 20);
					game.sound(SoundEvents.NOTE_BLOCK_PLING.value(), 1);
				} else {
					game.title(Component.literal("GO!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Component.empty(), 30);
					game.sound(SoundEvents.NOTE_BLOCK_PLING.value(), 2);
				}
			}
		}
		if (spinning != null) {
			Spin s = spinning;
			s.left--;
			// Slower and slower, like a wheel.
			int every = s.left > 24 ? 2 : s.left > 10 ? 4 : 6;
			if (s.left <= 0) {
				s.now = s.choices.get(random.nextInt(s.choices.size()));
				game.title(Component.literal(s.now + "!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Component.empty(), 50);
				game.broadcast(Component.literal(s.before).withStyle(ChatFormatting.GRAY).append(Component.literal(s.now + "!").withStyle(ChatFormatting.GOLD)));
				game.sound(SoundEvents.PLAYER_LEVELUP, 1.2f);
				spinning = null;
			} else if (s.left % every == 0) {
				List<String> others = s.choices.stream().filter(x -> !x.equals(s.now)).toList();
				if (!others.isEmpty()) s.now = others.get(random.nextInt(others.size()));
				game.title(Component.literal(s.now).withStyle(ChatFormatting.WHITE), Component.empty(), 12);
				game.sound(SoundEvents.NOTE_BLOCK_HAT.value(), 1.5f);
			}
		}
		if (showLeft > 0 && showLeft-- % 10 == 0) {
			List<ServerPlayer> here = game.server.getPlayerList().getPlayers();
			if (!here.isEmpty()) {
				ServerPlayer p = here.get(random.nextInt(here.size()));
				game.fireworks(p.level(), p.position().add(random.nextInt(17) - 8, 2, random.nextInt(17) - 8), 1);
			}
		}
		if (machine && now >= nextPrank) {
			nextPrank = now + 1800 + random.nextInt(2400);
			List<ServerPlayer> friends = new ArrayList<>(game.server.getPlayerList().getPlayers().stream().filter(p -> !isOwner(p) && p.isAlive() && !p.isSpectator()).toList());
			if (friends.isEmpty()) return;
			ServerPlayer victim = friends.get(random.nextInt(friends.size()));
			String key = Trolls.GENTLE.get(random.nextInt(Trolls.GENTLE.size()));
			ServerPlayer owner = ownerOnline();
			if (trolls.play(victim, key) && owner != null) owner.sendSystemMessage(Component.literal("Prank machine: " + Trolls.named(key).name() + " on " + victim.getPlainTextName()).withStyle(ChatFormatting.DARK_GRAY));
		}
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
			owner.sendOverlayMessage(Component.literal("You're playing. You can watch them when you're out.").withStyle(ChatFormatting.YELLOW));
			return;
		}
		if (watched == null) beforeWatching = new Before(owner.gameMode(), owner.level().dimension(), owner.position(), owner.getYRot(), owner.getXRot());
		watched = player.getUUID();
		owner.setGameMode(GameType.SPECTATOR);
		owner.teleportTo(player.level(), player.getX(), player.getY(), player.getZ(), Set.of(), player.getYRot(), player.getXRot(), true);
		owner.setCamera(player);
		owner.sendOverlayMessage(Component.literal("Watching " + player.getPlainTextName() + ". Click Stop watching to come back.").withStyle(ChatFormatting.AQUA));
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
		Game.wideView(player, on);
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
		tickShow();
		if (watched != null) keepWatching();
		if (frozen.isEmpty() && flying.isEmpty() && glowing.isEmpty() && sizes.isEmpty() && hearts.isEmpty() && boosts.isEmpty() || game.server.getTickCount() % 10 != 0) return;
		for (ServerPlayer player : game.server.getPlayerList().getPlayers()) {
			if (isFrozen(player)) hold(player, true);
			if (isFlying(player)) fly(player, true);
			if (isGlowing(player)) player.addEffect(new MobEffectInstance(MobEffects.GLOWING, 40, 0, false, false));
			if (size(player) != 0) resize(player, size(player));
			if (hearts(player) != 0) moreHearts(player, hearts(player));
			for (String boost : boosts(player)) player.addEffect(new MobEffectInstance(BOOSTS.get(boost), 60, BOOST_LEVELS.get(boost), false, false));
		}
	}

	/** The owner is gone. What only they can undo is undone, so nobody is stuck in slow motion or frozen for good. */
	private void ownerLeft() {
		machine = false;
		spinning = null;
		countLeft = 0;
		showLeft = 0;
		for (ServerPlayer p : game.server.getPlayerList().getPlayers()) if (frozen.remove(p.getUUID())) hold(p, false);
		trolls.undo(null);
		sneaky.clear(null);
		if (speed != 1) {
			speed = 1;
			game.server.tickRateManager().setTickRate(20);
			for (ServerPlayer p : game.server.getPlayerList().getPlayers()) tell(p, "The game runs at normal speed again");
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
		if (hearts.remove(player.getUUID()) != null) moreHearts(player, 0);
		glowing.remove(player.getUUID());
		boosts.remove(player.getUUID());
		// Nobody else can undo these, so they don't outlast the owner.
		if (isOwner(player)) ownerLeft();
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
