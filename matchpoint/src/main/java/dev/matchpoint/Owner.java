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
	private static final Set<String> FOR_OTHERS = Set.of("bring", "freeze", "empty", "limit", "launch", "glow", "size");
	/** How much bigger or smaller, by size: tiny, normal, giant. */
	private static final double[] SCALES = {-0.5, 0, 1};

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
	/** Took their own gear during this round. */
	private final Set<UUID> geared = new HashSet<>();

	/** On a dedicated server: who owns it. Null until an operator claims it. In a world someone hosts, that's always the host. */
	private UUID ownerId;
	private String ownerName = "";
	private Path file;

	Owner(Game game) {
		this.game = game;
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

	private record Turn(boolean freeze, boolean protect, boolean fly, boolean glow, boolean limit) {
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
		if (everyone(owner, what, text)) return;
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
		if (players.isEmpty()) return;
		// For everyone at once, all of them end up the same.
		Turn turn = new Turn(players.stream().anyMatch(p -> !isFrozen(p)), players.stream().anyMatch(p -> !isSafe(p)), players.stream().anyMatch(p -> !isFlying(p)),
			players.stream().anyMatch(p -> !isGlowing(p)), limit != null && players.stream().anyMatch(p -> !blocks(p, limit)));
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
			default -> null;
		};
		if (done != null) owner.sendOverlayMessage(Component.literal(Character.toUpperCase(done.charAt(0)) + done.substring(1)).withStyle(ChatFormatting.GREEN));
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
		if (frozen.isEmpty() && flying.isEmpty() && glowing.isEmpty() && sizes.isEmpty() || game.server.getTickCount() % 10 != 0) return;
		for (ServerPlayer player : game.server.getPlayerList().getPlayers()) {
			if (isFrozen(player)) hold(player, true);
			if (isFlying(player)) fly(player, true);
			if (isGlowing(player)) player.addEffect(new MobEffectInstance(MobEffects.GLOWING, 40, 0, false, false));
			if (size(player) != 0) resize(player, size(player));
		}
	}

	/** Nobody stays frozen after the round. */
	void end() {
		for (ServerPlayer player : game.server.getPlayerList().getPlayers()) if (frozen.remove(player.getUUID())) hold(player, false);
		frozen.clear();
		geared.clear();
	}

	/** They left. What the owner stopped them from doing stays, the rest is undone. */
	void forget(ServerPlayer player) {
		if (frozen.remove(player.getUUID())) hold(player, false);
		if (flying.remove(player.getUUID())) fly(player, false);
		if (sizes.remove(player.getUUID()) != null) resize(player, 0);
		glowing.remove(player.getUUID());
		safe.remove(player.getUUID());
		warned.remove(player.getUUID());
	}
}
