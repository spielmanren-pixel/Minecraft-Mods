package dev.matchpoint;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;

/** What only the owner can do: act on one player, or on everyone. {@link Game#onAction} refuses it from anyone else. */
class Owner {
	private static final Identifier FREEZE = Matchpoint.id("owner_freeze");
	private static final int LONGEST_MESSAGE = 100;

	private final Game game;
	private final Set<UUID> frozen = new HashSet<>();
	private final Set<UUID> safe = new HashSet<>();
	private final Set<UUID> flying = new HashSet<>();

	Owner(Game game) {
		this.game = game;
	}

	/** Took their own gear during this round. */
	private final Set<UUID> geared = new HashSet<>();

	boolean isFrozen(net.minecraft.world.entity.player.Player player) {
		return frozen.contains(player.getUUID());
	}

	boolean isSafe(net.minecraft.world.entity.player.Player player) {
		return safe.contains(player.getUUID());
	}

	boolean isFlying(net.minecraft.world.entity.player.Player player) {
		return flying.contains(player.getUUID());
	}

	/** The data says what to do, and to whom. Without a player it's for everyone. */
	void act(ServerPlayer owner, String data) {
		JsonObject json;
		try {
			json = Settings.GSON.fromJson(data, JsonObject.class);
		} catch (JsonParseException e) {
			return;
		}
		if (json == null || !json.has("do")) return;
		String what = json.get("do").getAsString();
		if (everyone(owner, what, json.has("text") ? json.get("text").getAsString() : "")) return;
		List<ServerPlayer> players = new ArrayList<>(game.server.getPlayerList().getPlayers());
		if (json.has("player")) {
			String id = json.get("player").getAsString();
			players.removeIf(p -> !p.getStringUUID().equals(id));
		} else if (what.equals("bring") || what.equals("freeze") || what.equals("empty")) {
			// Meant for the others.
			players.remove(owner);
		}
		if (players.isEmpty()) return;
		// For everyone at once, all of them end up the same.
		boolean freeze = players.stream().anyMatch(p -> !isFrozen(p));
		boolean protect = players.stream().anyMatch(p -> !isSafe(p));
		boolean fly = players.stream().anyMatch(p -> !isFlying(p));
		for (ServerPlayer player : players) one(owner, player, what, freeze, protect, fly);
	}

	private void one(ServerPlayer owner, ServerPlayer player, String what, boolean freeze, boolean protect, boolean fly) {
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
				if (freeze) frozen.add(player.getUUID());
				else frozen.remove(player.getUUID());
				hold(player, freeze);
				tell(player, freeze ? "The owner froze you" : "You can move again");
			}
			case "protect" -> {
				if (protect) safe.add(player.getUUID());
				else safe.remove(player.getUUID());
				tell(player, protect ? "Nothing can hurt you now" : "You can be hurt again");
			}
			case "fly" -> {
				if (fly) flying.add(player.getUUID());
				else flying.remove(player.getUUID());
				fly(player, fly);
				tell(player, fly ? "You can fly. Press jump twice" : "You can't fly any more");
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
				if (player != owner && !game.mayControl(player)) player.connection.disconnect(Component.literal("The owner took you out of the game"));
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

	private static void fly(ServerPlayer player, boolean on) {
		GameType mode = player.gameMode();
		if (mode == GameType.CREATIVE || mode == GameType.SPECTATOR || player.getAbilities().mayfly == on) return;
		player.getAbilities().mayfly = on;
		if (!on) player.getAbilities().flying = false;
		player.onUpdateAbilities();
	}

	/** Coming back to life or changing game mode undoes these, so they are kept up. */
	void tick() {
		if (frozen.isEmpty() && flying.isEmpty() || game.server.getTickCount() % 10 != 0) return;
		for (ServerPlayer player : game.server.getPlayerList().getPlayers()) {
			if (isFrozen(player)) hold(player, true);
			if (isFlying(player)) fly(player, true);
		}
	}

	/** Nobody stays frozen after the round. */
	void end() {
		for (ServerPlayer player : game.server.getPlayerList().getPlayers()) if (frozen.remove(player.getUUID())) hold(player, false);
		frozen.clear();
		geared.clear();
	}

	void forget(ServerPlayer player) {
		if (frozen.remove(player.getUUID())) hold(player, false);
		if (flying.remove(player.getUUID())) fly(player, false);
		safe.remove(player.getUUID());
	}
}
