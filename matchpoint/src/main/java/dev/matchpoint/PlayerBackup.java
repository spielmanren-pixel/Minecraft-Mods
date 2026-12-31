package dev.matchpoint;

import com.mojang.serialization.Codec;
import java.util.List;
import java.util.Set;
import dev.matchpoint.mixin.ShoulderAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Container;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.scores.PlayerTeam;

/** Saves what a player had before the round and hands it back afterwards. */
final class PlayerBackup {
	private static final Codec<List<MobEffectInstance>> EFFECTS = MobEffectInstance.CODEC.listOf();

	private PlayerBackup() {
	}

	static CompoundTag save(ServerPlayer player) {
		if (player.isSleeping()) player.stopSleepInBed(true, true);
		player.stopRiding();
		((ShoulderAccess) player).matchpoint$offShoulder();
		// What they were holding with the mouse or had on the crafting squares goes in their pockets first.
		player.closeContainer();
		player.inventoryMenu.removed(player);
		try (ProblemReporter.ScopedCollector problems = new ProblemReporter.ScopedCollector(player.problemPath(), Matchpoint.LOGGER)) {
			TagValueOutput out = TagValueOutput.createWithContext(problems, player.registryAccess());
			// The game's own way of saving this leaves out what they wear and hold in their other hand.
			saveContainer(player.getInventory(), out.list("inventory", ItemStackWithSlot.CODEC));
			out.putInt("selected", player.getInventory().getSelectedSlot());
			saveContainer(player.getEnderChestInventory(), out.list("ender_chest", ItemStackWithSlot.CODEC));
			out.store("effects", EFFECTS, List.copyOf(player.getActiveEffects()));
			player.getFoodData().addAdditionalSaveData(out.child("food"));
			out.putFloat("health", player.getHealth());
			out.putInt("xp_level", player.experienceLevel);
			out.putInt("xp_total", player.totalExperience);
			out.putFloat("xp_progress", player.experienceProgress);
			out.putInt("game_mode", player.gameMode().getId());
			out.putBoolean("flying", player.getAbilities().flying);
			out.putString("dim", player.level().dimension().identifier().toString());
			out.putDouble("x", player.getX());
			out.putDouble("y", player.getY());
			out.putDouble("z", player.getZ());
			out.putFloat("yaw", player.getYRot());
			out.putFloat("pitch", player.getXRot());
			out.storeNullable("respawn", ServerPlayer.RespawnConfig.CODEC, player.getRespawnConfig());
			PlayerTeam team = player.level().getScoreboard().getPlayersTeam(player.getScoreboardName());
			if (team != null && !team.getName().startsWith("matchpoint_")) out.putString("team", team.getName());
			return out.buildResult();
		}
	}

	static void restore(ServerPlayer player, CompoundTag tag, boolean items) {
		MinecraftServer server = player.level().getServer();
		clear(player);
		try (ProblemReporter.ScopedCollector problems = new ProblemReporter.ScopedCollector(player.problemPath(), Matchpoint.LOGGER)) {
			ValueInput in = TagValueInput.create(problems, player.registryAccess(), tag);
			ServerLevel level = server.getLevel(WorldJournal.dimKey(in.getStringOr("dim", "minecraft:overworld")));
			if (level != null) {
				player.teleportTo(level, in.getDoubleOr("x", 0), in.getDoubleOr("y", 100), in.getDoubleOr("z", 0), Set.of(),
					in.getFloatOr("yaw", 0), in.getFloatOr("pitch", 0), true);
			}
			player.setGameMode(GameType.byId(in.getIntOr("game_mode", 0)));
			if (player.getAbilities().mayfly && in.getBooleanOr("flying", false)) {
				player.getAbilities().flying = true;
				player.onUpdateAbilities();
			}
			if (items) {
				for (ItemStackWithSlot stack : in.listOrEmpty("inventory", ItemStackWithSlot.CODEC)) {
					if (stack.isValidInContainer(player.getInventory().getContainerSize())) player.getInventory().setItem(stack.slot(), stack.stack());
				}
				int selected = in.getIntOr("selected", 0);
				player.getInventory().setSelectedSlot(selected);
				player.connection.send(new ClientboundSetHeldSlotPacket(selected));
				player.experienceLevel = in.getIntOr("xp_level", 0);
				player.totalExperience = in.getIntOr("xp_total", 0);
				player.experienceProgress = in.getFloatOr("xp_progress", 0);
				player.giveExperiencePoints(0);
			}
			// Ender chests are private storage, so they always come back.
			for (ItemStackWithSlot stack : in.listOrEmpty("ender_chest", ItemStackWithSlot.CODEC)) {
				if (stack.isValidInContainer(player.getEnderChestInventory().getContainerSize())) player.getEnderChestInventory().setItem(stack.slot(), stack.stack());
			}
			in.read("effects", EFFECTS).ifPresent(effects -> effects.forEach(e -> player.addEffect(new MobEffectInstance(e))));
			in.child("food").ifPresent(player.getFoodData()::readAdditionalSaveData);
			player.setHealth(in.getFloatOr("health", 20));
			player.setRespawnPosition(in.read("respawn", ServerPlayer.RespawnConfig.CODEC).orElse(null), false);
			PlayerTeam team = in.getString("team").map(server.getScoreboard()::getPlayerTeam).orElse(null);
			PlayerTeam now = server.getScoreboard().getPlayersTeam(player.getScoreboardName());
			if (team != null) server.getScoreboard().addPlayerToTeam(player.getScoreboardName(), team);
			else if (now != null && now.getName().equals("matchpoint_lobby")) server.getScoreboard().removePlayerFromTeam(player.getScoreboardName(), now);
		}
		player.inventoryMenu.broadcastChanges();
	}

	/** What they were carrying then, slot by slot. */
	static List<ItemStack> items(ServerPlayer player, CompoundTag tag) {
		List<ItemStack> items = new java.util.ArrayList<>(java.util.Collections.nCopies(player.getInventory().getContainerSize(), ItemStack.EMPTY));
		try (ProblemReporter.ScopedCollector problems = new ProblemReporter.ScopedCollector(player.problemPath(), Matchpoint.LOGGER)) {
			for (ItemStackWithSlot stack : TagValueInput.create(problems, player.registryAccess(), tag).listOrEmpty("inventory", ItemStackWithSlot.CODEC)) if (stack.isValidInContainer(items.size())) items.set(stack.slot(), stack.stack());
		}
		return items;
	}

	/** Closes the chest they're in. A menu that only their own game knows about stays open. */
	static void shut(ServerPlayer player) {
		if (player.containerMenu != player.inventoryMenu) player.closeContainer();
	}

	/** Empties everything the player carries and returns them to full health. */
	static void clear(ServerPlayer player) {
		player.stopRiding();
		shut(player);
		player.getInventory().clearContent();
		player.inventoryMenu.getCraftSlots().clearContent();
		player.containerMenu.setCarried(ItemStack.EMPTY);
		player.getEnderChestInventory().clearContent();
		player.removeAllEffects();
		player.setExperienceLevels(0);
		player.setExperiencePoints(0);
		player.inventoryMenu.broadcastChanges();
		heal(player);
	}

	static void heal(ServerPlayer player) {
		player.setHealth(player.getMaxHealth());
		player.getFoodData().setFoodLevel(20);
		player.getFoodData().setSaturation(5);
		player.setRemainingFireTicks(0);
		player.setTicksFrozen(0);
		player.setAirSupply(player.getMaxAirSupply());
		player.resetFallDistance();
	}

	private static void saveContainer(Container container, ValueOutput.TypedOutputList<ItemStackWithSlot> out) {
		for (int i = 0; i < container.getContainerSize(); i++) {
			if (!container.getItem(i).isEmpty()) out.add(new ItemStackWithSlot(i, container.getItem(i)));
		}
	}
}
