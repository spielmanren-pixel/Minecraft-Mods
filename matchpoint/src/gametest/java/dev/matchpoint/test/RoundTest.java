package dev.matchpoint.test;

import static dev.matchpoint.test.TestWorld.*;

import dev.matchpoint.Phase;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Settings;
import dev.matchpoint.client.MatchpointScreen;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.gamerules.GameRules;

/** Plays whole rounds the way a host would, in a real game. */
public class RoundTest implements FabricClientGameTest {
	private static BlockPos middle;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!wanted("round")) return;
		TestWorldSave save;
		Map<String, String> before;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			save = world.getWorldSave();
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			panel(context);
			buttons(context, server);
			prepareWorld(server);
			context.waitTicks(20);
			before = server.computeOnServer(s -> snapshot(s.overworld(), middle, 40));
			timedRound(context, server);
			reset(server, before);
			livesAndTeams(server);
			reset(server, before);
			// Fails after a timeout if reset leaves the host on the death screen.
			context.waitFor(c -> !(c.gui.screen() instanceof DeathScreen));
			itemLimitAndReady(server);
			reset(server, before);
			kitAndRandom(server);
			reset(server, before);
			startAndQuit(server);
		}
		// The same as a round played with the mod's old name.
		try {
			Files.move(save.getSaveDirectory().resolve("matchpoint.dat"), save.getSaveDirectory().resolve("scramble.dat"));
		} catch (IOException e) {
			throw new AssertionError("The undo data is saved with the world", e);
		}
		try (TestSingleplayerContext world = save.open()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			server.runOnServer(s -> check(Matchpoint.game().phase() == Phase.ENDED, "A round cut off by quitting can still be reset"));
			reset(server, before);
		}
	}

	private static void panel(ClientGameTestContext context) {
		context.setScreen(() -> new PauseScreen(true));
		context.waitTicks(3);
		context.takeScreenshot("pause-menu");
		context.waitTicks(3);
		context.takeScreenshot("pause-menu");
		click(context, "Matchpoint");
		context.waitForScreen(MatchpointScreen.class);
		context.waitTicks(3);
		context.setScreen(() -> null);
	}

	/** Go and Reset with real clicks. */
	private static void buttons(ClientGameTestContext context, TestServerContext server) {
		context.setScreen(() -> new MatchpointScreen(null));
		context.waitTicks(3);
		click(context, "Go!");
		waitFor(server, Phase.GATHER, 40);
		// Starting closes any open menu. Creative mode is sent after that, so once it arrives the panel stays open.
		context.waitFor(c -> c.gameMode.getPlayerMode() == GameType.CREATIVE);
		context.setScreen(() -> new MatchpointScreen(null));
		context.waitTicks(25);
		context.takeScreenshot("panel-during-round");
		click(context, "Reset world");
		context.waitTicks(3);
		context.takeScreenshot("reset-question");
		click(context, "Reset world");
		waitFor(server, Phase.IDLE, 100);
	}

	private static void prepareWorld(TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			ServerPlayer host = host(s);
			middle = host.blockPosition();
			host.setGameMode(GameType.CREATIVE);
			level.setBlockAndUpdate(middle.offset(4, 0, 4), Blocks.CHEST.defaultBlockState());
			((ChestBlockEntity) level.getBlockEntity(middle.offset(4, 0, 4))).setItem(3, new ItemStack(Items.DIAMOND, 7));
			level.setBlockAndUpdate(middle.offset(-4, 0, 4), Blocks.BARREL.defaultBlockState());
			for (int y = 0; y < 5; y++) level.setBlockAndUpdate(middle.offset(6, y, 0), Blocks.SAND.defaultBlockState());
			level.setBlockAndUpdate(middle.offset(6, 5, 0), Blocks.TORCH.defaultBlockState());
			EntityTypes.COW.spawn(level, middle.offset(8, 0, 8), EntitySpawnReason.COMMAND);
			EntityTypes.PIG.spawn(level, middle.offset(-8, 0, 8), EntitySpawnReason.COMMAND);
			host.getInventory().setItem(0, new ItemStack(Items.EMERALD, 5));
			host.experienceLevel = 7;
			s.getGameRules().set(GameRules.KEEP_INVENTORY, true, s);
			join(s, "Friend1").getInventory().setItem(2, new ItemStack(Items.APPLE, 3));
			// Also what they wear, hold in their other hand, have on the crafting squares, and hold with the mouse.
			ServerPlayer dressed = friend(s, "Friend1");
			dressed.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
			dressed.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, new ItemStack(Items.GOLDEN_BOOTS));
			dressed.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
			dressed.inventoryMenu.getCraftSlots().setItem(1, new ItemStack(Items.STICK, 2));
			dressed.inventoryMenu.setCarried(new ItemStack(Items.COAL, 4));
			dressed.getInventory().setSelectedSlot(5);
			friend(s, "Friend1").setGameMode(GameType.SURVIVAL);
			join(s, "Friend2");
		});
	}

	private static void wreck(TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			level.explode(null, middle.getX() + 5, middle.getY() + 1, middle.getZ() + 3, 6, true, Level.ExplosionInteraction.TNT);
			if (level.getBlockEntity(middle.offset(-4, 0, 4)) instanceof net.minecraft.world.Container barrel) barrel.setItem(0, new ItemStack(Items.DIRT));
			level.setBlockAndUpdate(middle.offset(-10, 3, -10), Blocks.LAVA.defaultBlockState());
			level.setBlockAndUpdate(middle.offset(10, 3, -10), Blocks.WATER.defaultBlockState());
			for (int y = 0; y < 3; y++) level.setBlockAndUpdate(middle.offset(0, 10 + y, 12), Blocks.GRAVEL.defaultBlockState());
			level.getEntities(EntityTypes.COW, e -> true).forEach(cow -> cow.kill(level));
			EntityTypes.ZOMBIE.spawn(level, middle.offset(3, 0, -8), EntitySpawnReason.COMMAND);
		});
	}

	private static void timedRound(ClientGameTestContext context, TestServerContext server) {
		Settings settings = new Settings();
		settings.gatherSeconds = 10;
		settings.items.add("minecraft:tnt");
		settings.maxSameItem = 1;
		settings.hearts = 15;
		settings.borderMinutes = 5;
		settings.spacing = 20;
		action(server, "start", settings);
		waitFor(server, Phase.GATHER, 20);
		server.runOnServer(s -> {
			for (ServerPlayer p : s.getPlayerList().getPlayers()) {
				check(p.getInventory().isEmpty(), p.getPlainTextName() + " starts with nothing");
				check(p.gameMode() == GameType.CREATIVE, p.getPlainTextName() + " is in creative");
			}
			Inventory inventory = friend(s, "Friend1").getInventory();
			inventory.setItem(0, new ItemStack(Items.TNT, 64));
			inventory.setItem(1, new ItemStack(Items.DIAMOND_SWORD));
			inventory.setItem(2, new ItemStack(Items.TOTEM_OF_UNDYING));
			ItemStack shulker = new ItemStack(Items.CHEST);
			shulker.set(net.minecraft.core.component.DataComponents.CONTAINER, net.minecraft.world.item.component.ItemContainerContents.fromItems(java.util.List.of(new ItemStack(Items.TNT))));
			inventory.setItem(3, shulker);
		});
		context.waitTicks(3);
		context.takeScreenshot("gathering");
		server.runOnServer(s -> {
			Inventory inventory = friend(s, "Friend1").getInventory();
			check(inventory.getItem(0).isEmpty(), "Banned TNT is taken away");
			check(inventory.getItem(3).isEmpty(), "TNT hidden in a container is taken away");
			check(inventory.getItem(1).is(Items.DIAMOND_SWORD), "Allowed items stay");
			inventory.setItem(4, new ItemStack(Items.TOTEM_OF_UNDYING));
		});
		context.waitTicks(3);
		server.runOnServer(s -> {
			Inventory inventory = friend(s, "Friend1").getInventory();
			check(inventory.getItem(4).isEmpty() && !inventory.getItem(2).isEmpty(), "The same-item limit removes the newest one");
		});
		wreck(server);
		waitFor(server, Phase.COUNTDOWN, 400);
		server.runOnServer(s -> {
			check(s.overworld().getBlockState(middle.offset(6, 5, 0)).is(Blocks.TORCH), "Building is undone before the fight");
			ServerPlayer a = host(s), b = friend(s, "Friend1"), c = friend(s, "Friend2");
			double ab = a.position().distanceTo(b.position()), bc = b.position().distanceTo(c.position()), ca = c.position().distanceTo(a.position());
			check(Math.abs(ab - 20) < 1.5 && Math.abs(bc - 20) < 1.5 && Math.abs(ca - 20) < 1.5, "Players are 20 apart: " + ab + " " + bc + " " + ca);
			check(b.getMaxHealth() == 30, "Hearts setting applies");
		});
		context.waitTicks(50);
		context.takeScreenshot("countdown");
		waitFor(server, Phase.FIGHT, 100);
		server.runOnServer(s -> {
			for (ServerPlayer p : s.getPlayerList().getPlayers()) check(p.gameMode() == GameType.SURVIVAL, p.getPlainTextName() + " is in survival");
			check(friend(s, "Friend1").getInventory().getItem(1).is(Items.DIAMOND_SWORD), "Gathered items are kept for the fight");
			check(!s.getGameRules().get(GameRules.KEEP_INVENTORY), "Rules apply");
		});
		wreck(server);
		context.waitTicks(60);
		context.takeScreenshot("fight");
		kill(server, "Friend1", true);
		kill(server, "Friend2", true);
		waitFor(server, Phase.ENDED, 40);
		context.waitTicks(10);
		context.takeScreenshot("winner");
	}

	private static void reset(TestServerContext server, Map<String, String> before) {
		action(server, "reset", null);
		waitFor(server, Phase.IDLE, 400);
		server.runOnServer(s -> {
			same(before, snapshot(s.overworld(), middle, 40), "Reset puts the world back");
			ServerPlayer host = host(s);
			check(host.getInventory().getItem(0).is(Items.EMERALD) && host.getInventory().getItem(0).getCount() == 5 && host.experienceLevel == 7, "The host's items and XP are back");
			check(host.gameMode() == GameType.CREATIVE && host.blockPosition().closerThan(middle, 2), "The host is back in creative where they started");
			check(s.getGameRules().get(GameRules.KEEP_INVENTORY), "Rules are back");
			check(s.overworld().getWorldBorder().getSize() > 1_000_000, "The world border is back");
			check(!s.tickRateManager().isFrozen(), "The game is not left frozen");
			ServerPlayer friend = friend(s, "Friend1");
			if (friend != null) {
				for (ServerPlayer p : s.getPlayerList().getPlayers()) check(p.isAlive() && p.connection.player == p, p.getPlainTextName() + " is alive and in control");
				check(friend.getInventory().getItem(2).is(Items.APPLE) && friend.gameMode() == GameType.SURVIVAL && friend.getMaxHealth() == 20, "Friends get their things back too");
				check(friend.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).is(Items.IRON_HELMET) && friend.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.FEET).is(Items.GOLDEN_BOOTS) && friend.getOffhandItem().is(Items.SHIELD), "Also what they wore and held");
				check(friend.getInventory().countItem(Items.STICK) == 2 && friend.getInventory().countItem(Items.COAL) == 4 && friend.getInventory().getSelectedSlot() == 5, "And what was on the crafting squares or in the mouse's hand");
			}
		});
	}

	private static void livesAndTeams(TestServerContext server) {
		Settings settings = new Settings();
		settings.gatherMode = Settings.GatherMode.RANDOM;
		settings.lives = 2;
		settings.teams = 2;
		settings.graceSeconds = 60;
		settings.maxMobs = 1;
		action(server, "start", settings);
		waitFor(server, Phase.FIGHT, 200);
		server.runOnServer(s -> {
			ServerPlayer a = friend(s, "Friend1");
			check(s.getScoreboard().getPlayersTeam("Friend1") != null, "Teams are assigned");
			check(!a.hurtServer(a.level(), a.damageSources().playerAttack(host(s)), 5), "The grace period blocks player damage");
			EntityTypes.ZOMBIE.spawn(s.overworld(), middle.offset(3, 0, -8), EntitySpawnReason.COMMAND);
			EntityTypes.ZOMBIE.spawn(s.overworld(), middle.offset(4, 0, -8), EntitySpawnReason.COMMAND);
			long mobs = 0;
			for (var e : s.overworld().getAllEntities()) if (e instanceof net.minecraft.world.entity.Mob) mobs++;
			check(mobs <= 1, "The mob limit holds: " + mobs);
		});
		kill(server, "Friend1", true);
		server.runOnServer(s -> check(friend(s, "Friend1").gameMode() == GameType.SURVIVAL && Matchpoint.game().phase() == Phase.FIGHT, "Losing one of two lives keeps you in"));
		kill(server, "Friend1", true);
		server.runOnServer(s -> check(friend(s, "Friend1").gameMode() == GameType.SPECTATOR, "Losing the last life makes you a spectator"));
		// Reset has to cope with someone who never clicked Respawn.
		kill(server, "Friend2", false);
		kill(server, "Player0", false);
	}

	private static void itemLimitAndReady(TestServerContext server) {
		Settings settings = new Settings();
		settings.gatherMode = Settings.GatherMode.ITEM_LIMIT;
		settings.itemSlots = 2;
		settings.listMode = Settings.ListMode.ONLY_ALLOW;
		settings.items = new java.util.TreeSet<>(java.util.Set.of("minecraft:bow", "minecraft:arrow", "minecraft:bread"));
		action(server, "start", settings);
		waitFor(server, Phase.GATHER, 20);
		server.runOnServer(s -> {
			Inventory inventory = friend(s, "Friend1").getInventory();
			inventory.setItem(0, new ItemStack(Items.BOW));
			inventory.setItem(1, new ItemStack(Items.DIAMOND_SWORD));
			inventory.setItem(2, new ItemStack(Items.ARROW, 64));
		});
		until(server, s -> friend(s, "Friend1").getInventory().getItem(1).isEmpty(), 10);
		server.runOnServer(s -> friend(s, "Friend1").getInventory().setItem(5, new ItemStack(Items.BREAD)));
		until(server, s -> friend(s, "Friend1").getInventory().getItem(5).isEmpty(), 10);
		server.runOnServer(s -> {
			check(friend(s, "Friend1").getInventory().getItem(2).is(Items.ARROW), "Only-allow list and item limit work");
			for (ServerPlayer p : s.getPlayerList().getPlayers()) s.getCommands().performPrefixedCommand(p.createCommandSourceStack(), "ready");
		});
		waitFor(server, Phase.FIGHT, 200);
	}

	private static void kitAndRandom(TestServerContext server) {
		Settings settings = new Settings();
		settings.gatherMode = Settings.GatherMode.KIT;
		action(server, "start", settings);
		waitFor(server, Phase.FIGHT, 200);
		server.runOnServer(s -> check(friend(s, "Friend2").getInventory().getItem(0).is(Items.EMERALD), "Everyone gets the host's kit"));
		// Going again straight away resets first.
		wreck(server);
		action(server, "stop", null);
		settings.gatherMode = Settings.GatherMode.RANDOM;
		settings.sameLoot = true;
		action(server, "start", settings);
		waitFor(server, Phase.COUNTDOWN, 400);
		server.runOnServer(s -> {
			Inventory a = friend(s, "Friend1").getInventory(), b = friend(s, "Friend2").getInventory();
			check(!a.isEmpty() && ItemStack.matches(a.getItem(0), b.getItem(0)), "Random loot is the same for everyone");
			check(s.overworld().getBlockState(middle.offset(6, 5, 0)).is(Blocks.TORCH), "Playing again resets the world first");
		});
	}

	private static void startAndQuit(TestServerContext server) {
		Settings settings = new Settings();
		settings.gatherSeconds = 600;
		action(server, "start", settings);
		waitFor(server, Phase.GATHER, 20);
		wreck(server);
		until(server, s -> s.getTickCount() % 40 == 0, 60);
	}
}
