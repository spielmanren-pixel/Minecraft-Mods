package dev.matchpoint.test;

import static dev.matchpoint.test.TestWorld.*;

import com.mojang.blaze3d.platform.InputConstants;
import dev.matchpoint.ArenaMap;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Phase;
import dev.matchpoint.Settings;
import dev.matchpoint.client.MatchpointScreen;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.scores.DisplaySlot;

/** Matches over several rounds, and the extras that go with them. */
public class MatchTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!wanted("match")) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			panel(context);
			BlockPos middle = server.computeOnServer(s -> {
				for (int i = 1; i <= 3; i++) join(s, "Friend" + i);
				return host(s).blockPosition();
			});
			context.waitTicks(20);
			Map<String, String> before = server.computeOnServer(s -> snapshot(s.overworld(), middle, 40));
			arrows(server);
			randomLoot(server);
			match(context, server);
			teams(server);
			action(server, "reset", null);
			waitFor(server, Phase.IDLE, 400);
			server.runOnServer(s -> {
				same(before, snapshot(s.overworld(), middle, 40), "Everything is put back after a match");
				check(s.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR) == null, "The scoreboard is gone");
			});
		}
	}

	private static void panel(ClientGameTestContext context) {
		context.getInput().pressKey(InputConstants.KEY_K);
		context.waitForScreen(MatchpointScreen.class);
		context.waitTicks(3);
		click(context, "Hardcore");
		context.waitTicks(2);
		click(context, "Save as 1");
		context.waitTicks(2);
		click(context, "Classic");
		context.waitTicks(2);
		context.takeScreenshot("round-tab");
		click(context, "My setup 1");
		context.waitTicks(2);
		context.takeScreenshot("own-setup-loaded");
		check(context.computeOnClient(c -> find(c.gui.screen(), "Time: 5 min")) != null, "A saved setup can be loaded again");
		context.setScreen(() -> null);
	}

	/** Clicks a button inside the scrolling page. */
	private static void click(ClientGameTestContext context, String label) {
		double[] at = context.computeOnClient(c -> {
			AbstractWidget widget = find(c.gui.screen(), label);
			check(widget != null, "There is a button called " + label);
			double scale = c.getWindow().getGuiScale();
			return new double[] {(widget.getX() + widget.getWidth() / 2.0) * scale, (widget.getY() + widget.getHeight() / 2.0) * scale};
		});
		context.getInput().setCursorPos(at[0], at[1]);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
	}

	private static AbstractWidget find(ContainerEventHandler parent, String label) {
		for (GuiEventListener child : parent.children()) {
			if (child instanceof AbstractWidget widget && widget.getMessage().getString().equals(label)) return widget;
			if (child instanceof ContainerEventHandler inner && find(inner, label) instanceof AbstractWidget found) return found;
		}
		return null;
	}

	private static Settings kit() {
		Settings settings = new Settings();
		settings.gatherMode = Settings.GatherMode.KIT;
		settings.spacing = 12;
		return settings;
	}

	private static void arrows(TestServerContext server) {
		server.runOnServer(s -> {
			Inventory inventory = host(s).getInventory();
			inventory.setItem(0, new ItemStack(Items.BOW));
			inventory.setItem(1, new ItemStack(Items.SPECTRAL_ARROW, 20));
			ItemStack crossbow = new ItemStack(Items.CROSSBOW);
			crossbow.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.ofNonEmpty(List.of(new ItemStack(Items.SPECTRAL_ARROW))));
			inventory.setItem(2, crossbow);
		});
		action(server, "start", kit());
		waitFor(server, Phase.FIGHT, 200);
		server.runOnServer(s -> {
			Inventory inventory = friend(s, "Friend1").getInventory();
			check(inventory.getItem(1).is(Items.ARROW) && inventory.getItem(1).getCount() == 20, "Glowing arrows become normal ones");
			check(inventory.getItem(2).get(DataComponents.CHARGED_PROJECTILES).itemCopies().allMatch(a -> a.is(Items.ARROW)), "Also when already loaded in a crossbow");
		});
		Settings glowing = kit();
		glowing.glowingArrows = true;
		action(server, "stop", null);
		server.runOnServer(s -> host(s).getInventory().clearContent());
		action(server, "start", glowing);
		waitFor(server, Phase.COUNTDOWN, 400);
		server.runOnServer(s -> check(friend(s, "Friend1").getInventory().getItem(0).is(Items.BOW), "Playing again uses the first kit, not what was left after the fight"));
		server.runOnServer(s -> check(friend(s, "Friend1").getInventory().getItem(1).is(Items.SPECTRAL_ARROW), "Glowing arrows stay when turned on"));
	}

	private static void randomLoot(TestServerContext server) {
		Settings settings = kit();
		settings.gatherMode = Settings.GatherMode.RANDOM;
		settings.sameLoot = false;
		settings.randomItems = 20;
		for (int i = 0; i < 4; i++) {
			action(server, "stop", null);
			action(server, "start", settings);
			waitFor(server, Phase.COUNTDOWN, 400);
			server.runOnServer(s -> {
				for (ServerPlayer p : s.getPlayerList().getPlayers()) {
					List<ItemStack> items = java.util.stream.IntStream.range(0, 41).mapToObj(p.getInventory()::getItem).filter(x -> !x.isEmpty()).toList();
					boolean bow = items.stream().anyMatch(x -> x.is(Items.BOW) || x.is(Items.CROSSBOW));
					check(bow && items.stream().anyMatch(x -> x.is(Items.ARROW)), p.getPlainTextName() + " got a bow with arrows");
					check(items.stream().noneMatch(x -> x.is(ItemTags.ARROWS) && !x.is(Items.ARROW)), "No glowing arrows in random loot");
					check(items.stream().filter(x -> x.has(DataComponents.POTION_CONTENTS)).allMatch(x -> x.get(DataComponents.POTION_CONTENTS).hasEffects()), "Potions do something");
				}
			});
		}
	}

	private static void kill(TestServerContext server, String name, String killer) {
		server.runOnServer(s -> {
			ServerPlayer victim = friend(s, name);
			ServerPlayer by = friend(s, killer);
			by.setHealth(5);
			victim.setInvulnerableTime(0);
			victim.hurtServer(victim.level(), victim.damageSources().playerAttack(by), 10_000);
			check(victim.isDeadOrDying(), killer + " killed " + name);
		});
	}

	private static void match(ClientGameTestContext context, TestServerContext server) {
		Settings settings = kit();
		settings.winsNeeded = 2;
		settings.healOnKill = 4;
		settings.map = ArenaMap.RANDOM;
		settings.supplyMinutes = 1;
		settings.reveal = Settings.Reveal.LAST_TWO;
		action(server, "reset", null);
		waitFor(server, Phase.IDLE, 400);
		action(server, "start", settings);
		waitFor(server, Phase.FIGHT, 1200);
		context.waitTicks(70);
		server.runOnServer(s -> {
			check(s.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR) != null, "The scoreboard shows");
			int chests = chests(s.overworld(), host(s).blockPosition(), 45);
			Matchpoint.game().dropSupplies();
			check(chests(s.overworld(), host(s).blockPosition(), 45) == chests + 1, "A supply chest with items lands in the arena");
		});
		kill(server, "Friend1", "Friend2");
		server.runOnServer(s -> check(friend(s, "Friend2").getHealth() == 13, "A kill gives health back"));
		kill(server, "Friend3", "Friend2");
		context.waitTicks(25);
		server.runOnServer(s -> check(friend(s, "Friend2").hasEffect(MobEffects.GLOWING), "The last two are outlined"));
		context.takeScreenshot("scoreboard");
		kill(server, "Player0", "Friend2");
		waitFor(server, Phase.ENDED, 20);
		context.waitTicks(20);
		context.takeScreenshot("between-rounds");
		waitFor(server, Phase.FIGHT, 1200);
		server.runOnServer(s -> {
			check(s.getPlayerList().getPlayers().stream().allMatch(ServerPlayer::isAlive), "The next round starts by itself with everyone alive");
			check(friend(s, "Friend1").getInventory().getItem(0).is(Items.BOW), "Everyone has the kit again");
		});
		context.waitTicks(70);
		for (String name : List.of("Friend1", "Friend3", "Player0")) kill(server, name, "Friend2");
		waitFor(server, Phase.ENDED, 20);
		context.waitTicks(10);
		context.takeScreenshot("match-won");
		context.waitTicks(230);
		server.runOnServer(s -> check(Matchpoint.game().phase() == Phase.ENDED, "The match stops once someone has won it"));
	}

	private static int chests(net.minecraft.server.level.ServerLevel level, BlockPos middle, int reach) {
		int found = 0;
		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-reach, -15, -reach), middle.offset(reach, 25, reach))) {
			if (level.getBlockState(pos).is(Blocks.CHEST) && level.getBlockEntity(pos) instanceof ChestBlockEntity chest && !chest.isEmpty()) found++;
		}
		return found;
	}

	private static void teams(TestServerContext server) {
		Settings settings = kit();
		settings.teams = 2;
		server.runOnServer(s -> {
			settings.teamPicks.put(friend(s, "Friend1").getStringUUID(), 1);
			settings.teamPicks.put(friend(s, "Friend2").getStringUUID(), 1);
		});
		action(server, "start", settings);
		waitFor(server, Phase.COUNTDOWN, 400);
		server.runOnServer(s -> {
			for (String name : List.of("Friend1", "Friend2")) check(s.getScoreboard().getPlayersTeam(name).getName().endsWith("blue"), name + " is on the chosen team");
			for (String name : List.of("Friend3", "Player0")) check(s.getScoreboard().getPlayersTeam(name).getName().endsWith("red"), name + " evens out the teams");
		});
	}
}
