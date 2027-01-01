package dev.matchpoint.test;

import static dev.matchpoint.test.TestWorld.*;

import com.mojang.blaze3d.platform.InputConstants;
import dev.matchpoint.ArenaMap;
import dev.matchpoint.Peek;
import dev.matchpoint.Phase;
import dev.matchpoint.Settings;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.Vec3;

/** Maps that people build themselves: saving one, playing on it, voting for it, and what happens to it later. */
public class OwnTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (wanted("ownbeds")) beds(context);
		if (wanted("workshop")) workshop(context);
		if (!wanted("ownmaps")) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			BlockPos middle = server.computeOnServer(s -> {
				ServerPlayer me = host(s);
				ServerLevel level = me.level();
				BlockPos at = me.blockPosition();
				for (int x = -10; x <= 10; x++) for (int z = -10; z <= 10; z++) {
					level.setBlockAndUpdate(at.offset(x, -1, z), Blocks.OAK_PLANKS.defaultBlockState());
					if (Math.abs(x) == 10 || Math.abs(z) == 10) for (int y = 0; y < 3; y++) level.setBlockAndUpdate(at.offset(x, y, z), Blocks.BRICKS.defaultBlockState());
				}
				for (int y = 0; y < 5; y++) level.setBlockAndUpdate(at.offset(4, y, 4), Blocks.QUARTZ_PILLAR.defaultBlockState());
				level.setBlockAndUpdate(at.offset(4, 5, 4), Blocks.SEA_LANTERN.defaultBlockState());
				level.setBlockAndUpdate(at.offset(-4, 0, 4), Blocks.CHEST.defaultBlockState());
				((ChestBlockEntity) level.getBlockEntity(at.offset(-4, 0, 4))).setItem(3, new ItemStack(Items.DIAMOND, 7));
				for (int[] spot : new int[][] {{-8, -8}, {8, -8}, {-8, 8}, {8, 8}}) level.setBlockAndUpdate(at.offset(spot[0], 0, spot[1]), Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE.defaultBlockState());
				return at;
			});
			Map<String, String> before = server.computeOnServer(s -> snapshot(s.overworld(), middle, 20));

			// With the menu.
			openMaps(context);
			click(context, "Save a new map");
			context.waitTicks(10);
			context.takeScreenshot("own-new");
			for (int i = 0; i < 12; i++) context.getInput().pressKey(InputConstants.KEY_BACKSPACE);
			context.getInput().typeChars("Brick Yard");
			context.waitTicks(3);
			// There's no page for typing a size, so a right click does nothing.
			click(context, "Size: 49 x 49", InputConstants.MOUSE_BUTTON_RIGHT);
			context.waitTicks(3);
			click(context, "Save");
			until(server, s -> Peek.own("brick yard").length > 0, 100);
			until(server, s -> Peek.own("Brick Yard")[3] > 0, 1200);
			int[] saved = server.computeOnServer(s -> Peek.own("Brick Yard")), disk = server.computeOnServer(s -> Peek.fromDisk("Brick Yard"));
			check(saved[0] == 24 && saved[1] == 4 && saved[2] > 1000, "It has everything that was there, and the four starts: " + java.util.Arrays.toString(saved));
			check(java.util.Arrays.equals(saved, disk), "And it's on the disk: " + java.util.Arrays.toString(disk));
			until(server, s -> true, 5);
			check(context.computeOnClient(c -> dev.matchpoint.client.Knows.map()).equals("Brick Yard"), "It's chosen for the next game");

			// A round on it.
			Settings settings = new Settings();
			settings.map = ArenaMap.OWN;
			settings.ownMap = "Brick Yard";
			settings.bots = 3;
			settings.gatherMode = Settings.GatherMode.NOTHING;
			settings.countdown = 1;
			settings.lives = 1;
			settings.summarySeconds = 0;
			action(server, "start", settings);
			waitFor(server, Phase.FIGHT, 2400);
			BlockPos up = server.computeOnServer(s -> Peek.center());
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				check(up.getY() > middle.getY() + 10, "It's up in the sky: " + up + " over " + middle);
				check(level.getBlockState(up.offset(4, 5, 4)).is(Blocks.SEA_LANTERN) && level.getBlockState(up.offset(10, 1, 0)).is(Blocks.BRICKS), "Everything stands where it stood");
				check(level.getBlockEntity(up.offset(-4, 0, 4)) instanceof ChestBlockEntity chest && chest.getItem(3).is(Items.DIAMOND), "The chest has in it what it had");
				check(level.getBlockState(up.offset(-8, 0, -8)).isAir(), "The plates aren't there");
				check(level.getBlockState(up.offset(25, 2, 0)).is(Blocks.BARRIER), "Nobody falls off its edge");
				List<Vec3> starts = Peek.starts();
				for (int[] spot : new int[][] {{-8, -8}, {8, -8}, {-8, 8}, {8, 8}}) check(starts.stream().anyMatch(v -> v.distanceTo(Vec3.atBottomCenterOf(up.offset(spot[0], 0, spot[1]))) < 0.1), "Someone starts on every plate: " + starts);
			});
			context.waitTicks(40);
			context.takeScreenshot("own-round");
			action(server, "stop", null);
			// Once more on the same one, which stands there already, and then everything is back.
			action(server, "start", settings);
			waitFor(server, Phase.FIGHT, 2400);
			check(server.computeOnServer(s -> Peek.center()).equals(up), "A rematch uses the map that's there");
			action(server, "stop", null);
			action(server, "reset", null);
			waitFor(server, Phase.IDLE, 2400);
			same(before, server.computeOnServer(s -> snapshot(s.overworld(), middle, 20)), "after a round on a map of one's own");

			// More players than plates, and people can vote for it.
			settings.map = ArenaMap.VOTE;
			settings.voteMaps = 3;
			settings.voteSeconds = 30;
			settings.bots = 9;
			action(server, "start", settings);
			waitFor(server, Phase.GATHER, 200);
			List<String> ballot = server.computeOnServer(s -> Peek.offeredMaps());
			check(ballot.size() == 3 && ballot.contains("Brick Yard"), "It's one of the maps to vote on: " + ballot);
			context.waitTicks(20);
			context.takeScreenshot("own-vote");
			int number = ballot.indexOf("Brick Yard") + 1;
			server.runOnServer(s -> {
				for (ServerPlayer p : s.getPlayerList().getPlayers()) Peek.voteMap(p, number);
			});
			waitFor(server, Phase.FIGHT, 2400);
			server.runOnServer(s -> {
				check(Peek.place().equals("Brick Yard"), "They play on it: " + Peek.place());
				List<Vec3> starts = Peek.starts();
				check(starts.size() == 10 && starts.stream().distinct().count() == 10, "Everyone has a place of their own to start: " + starts);
				for (Vec3 v : starts) check(s.overworld().getBlockState(BlockPos.containing(v)).isAir() && !s.overworld().getBlockState(BlockPos.containing(v).below()).isAir(), "Nobody starts in a wall or in the air: " + v);
			});
			action(server, "stop", null);
			action(server, "reset", null);
			waitFor(server, Phase.IDLE, 2400);

			// Another name, and away with it.
			openMaps(context);
			context.waitTicks(30);
			context.takeScreenshot("own-maps");
			click(context, "Brick Yard", InputConstants.MOUSE_BUTTON_RIGHT);
			context.waitTicks(5);
			context.takeScreenshot("own-one");
			click(context, "Delete");
			context.waitTicks(2);
			click(context, "Sure?");
			until(server, s -> Peek.owns().isEmpty(), 100);
			check(server.computeOnServer(s -> Peek.fromDisk("Brick Yard")).length == 0, "It's gone from the disk too");
			context.setScreen(() -> null);

			// The same without the menu, with words.
			server.runOnServer(s -> {
				ServerPlayer me = host(s);
				me.teleportTo(middle.getX() + 0.5, middle.getY(), middle.getZ() + 0.5);
				check(Peek.saveMap(me, "", 12) == null, "It works without a name");
				check(Peek.owns().equals(List.of("My map 1")), "Then it gets one: " + Peek.owns());
				check(Peek.own("My map 1")[0] == 12, "And the size that was chosen");
				check(Peek.saveMap(me, "../../bad/name", 12) == null && Peek.owns().size() == 2, "A strange name doesn't end up anywhere else: " + Peek.owns());
				for (String name : List.copyOf(Peek.owns())) Peek.deleteMap(me, name);
				check(Peek.owns().isEmpty(), "All gone");
			});
		}
	}

	private static void press(ServerPlayer p, BlockPos at, net.minecraft.core.Direction side) {
		Boolean says = dev.matchpoint.Matchpoint.game().onUseOn(p, net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(at), side, at, false));
		check(Boolean.TRUE.equals(says), "The building tools do something with a block");
	}

	/** Building on a map that was saved, with the building tools, and everything that marks a place on it. */
	private static void workshop(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			BlockPos middle = server.computeOnServer(s -> {
				ServerPlayer me = host(s);
				BlockPos at = me.blockPosition().above(30);
				for (int x = -12; x <= 12; x++) for (int z = -12; z <= 12; z++) me.level().setBlockAndUpdate(at.offset(x, -1, z), Blocks.STONE_BRICKS.defaultBlockState());
				me.level().setBlockAndUpdate(at.offset(-9, 0, 0), Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE.defaultBlockState());
				me.level().setBlockAndUpdate(at.offset(9, 0, 0), Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE.defaultBlockState());
				me.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
				me.getInventory().setItem(2, new ItemStack(Items.EMERALD, 5));
				me.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
				check(Peek.saveMap(me, "Yard", 14) == null, "The map is saved");
				return at;
			});
			until(server, s -> Peek.own("Yard")[3] > 0, 1200);
			Map<String, String> before = server.computeOnServer(s -> snapshot(s.overworld(), middle, 20));
			server.runOnServer(s -> {
				String problem = Peek.changeMap(host(s), "Yard");
				check(problem == null, "It opens: " + problem);
			});
			waitFor(server, Phase.EDITING, 1200);
			context.waitTicks(10);
			BlockPos up = server.computeOnServer(s -> Peek.center());
			server.runOnServer(s -> {
				ServerPlayer me = host(s);
				ServerLevel level = s.overworld();
				check(me.gameMode() == net.minecraft.world.level.GameType.CREATIVE && me.blockPosition().closerThan(up, 14), "They're on it, in creative: " + me.position() + " and " + up);
				check(!me.getInventory().hasAnyMatching(x -> x.is(Items.EMERALD)) && me.getInventory().getItem(0).is(Items.BLAZE_ROD), "With the building tools, and without their own things");
				check(level.getBlockState(up.offset(-9, 0, 0)).is(Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE), "The plates are there again");
				check(level.getBlockState(up.offset(15, 2, 0)).isAir(), "Nothing keeps them in");

				// Two corners, and what's between them.
				dev.matchpoint.Matchpoint.game().onKnock(me, up.offset(2, 0, 2));
				press(me, up.offset(4, 1, 2), net.minecraft.core.Direction.UP);
				Peek.wandFill(me, Blocks.OAK_STAIRS.defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.FACING, net.minecraft.core.Direction.EAST));
				for (int x = 2; x <= 4; x++) for (int y = 0; y < 2; y++) check(level.getBlockState(up.offset(x, y, 2)).is(Blocks.OAK_STAIRS), "It's full of stairs");
				level.setBlockAndUpdate(up.offset(4, 0, 2), Blocks.GOLD_BLOCK.defaultBlockState());

				// The same again somewhere else, turned and the other way round.
				check(Peek.wandCopy(me), "It's copied");
				press(me, up.offset(-5, -1, -5), net.minecraft.core.Direction.UP);
				check(level.getBlockState(up.offset(-4, 0, -5)).is(Blocks.GOLD_BLOCK) && level.getBlockState(up.offset(-6, 1, -5)).is(Blocks.OAK_STAIRS), "The copy stands where they clicked");
				Peek.wandTurn(me, false);
				press(me, up.offset(5, -1, -5), net.minecraft.core.Direction.UP);
				check(level.getBlockState(up.offset(5, 0, -4)).is(Blocks.GOLD_BLOCK), "A quarter turn");
				check(level.getBlockState(up.offset(5, 0, -6)).getValue(net.minecraft.world.level.block.StairBlock.FACING) == net.minecraft.core.Direction.SOUTH, "The stairs turned with it");
				Peek.wandUndo(me);
				check(level.getBlockState(up.offset(5, 0, -4)).isAir() && level.getBlockState(up.offset(-4, 0, -5)).is(Blocks.GOLD_BLOCK), "Only the last one is gone again");
				Peek.wandTurn(me, true);
				press(me, up.offset(5, -1, -5), net.minecraft.core.Direction.UP);
				check(level.getBlockState(up.offset(5, 0, -4)).is(Blocks.GOLD_BLOCK) ^ level.getBlockState(up.offset(5, 0, -6)).is(Blocks.GOLD_BLOCK), "It's there in the mirror too");

				// The ring and two flags, placed by hand.
				for (ItemStack mark : Peek.marks()) {
					String name = mark.getHoverName().getString();
					BlockPos on = name.equals("Ring") ? up.offset(0, -1, 6) : name.equals("Red flag") ? up.offset(-11, -1, 0) : name.equals("Blue flag") ? up.offset(11, -1, 0) : null;
					if (on == null) continue;
					me.teleportTo(on.getX() + 0.5, on.getY() + 1, on.getZ() + 2.5);
					me.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, mark.copy());
					mark.copy().useOn(new net.minecraft.world.item.context.UseOnContext(me, net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(on).add(0, 0.5, 0), net.minecraft.core.Direction.UP, on, false)));
					check(!level.getBlockState(on.above()).isAir(), name + " stands there");
				}
				me.teleportTo(up.getX() + 0.5, up.getY(), up.getZ() + 12.5);
				me.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, Peek.wand());
			});
			context.waitTicks(12);
			context.takeScreenshot("workshop");
			server.runOnServer(s -> dev.matchpoint.Matchpoint.game().onUse(host(s), Peek.wand()));
			context.waitTicks(25);
			context.takeScreenshot("workshop-tools");
			context.setScreen(() -> new dev.matchpoint.client.MatchpointScreen(null));
			context.waitTicks(15);
			context.takeScreenshot("workshop-panel");
			check(shows(context, "Save and close") && shows(context, "Don't save"), "The panel closes it too");
			context.setScreen(() -> null);
			server.runOnServer(s -> {
				// Far away is only their own world, so they come back.
				host(s).teleportTo(up.getX() + 0.5, up.getY() - 70, up.getZ() + 0.5);
			});
			context.waitTicks(12);
			server.runOnServer(s -> {
				check(host(s).blockPosition().closerThan(up, 16), "Nobody gets down into their own world: " + host(s).position());
				Peek.closeWorkshop(host(s), true);
			});
			waitFor(server, Phase.IDLE, 1200);
			same(before, server.computeOnServer(s -> snapshot(s.overworld(), middle, 20)), "after building on a map");
			server.runOnServer(s -> {
				ServerPlayer me = host(s);
				check(me.gameMode() == net.minecraft.world.level.GameType.SURVIVAL && me.getInventory().getItem(2).getCount() == 5 && me.blockPosition().closerThan(middle, 2), "They're back with their own things");
				check(Peek.ownMarks("Yard").equals("[0, 0, 6] 0[-11, 0, 0] 1[11, 0, 0]"), "The map knows the ring and the flags: " + Peek.ownMarks("Yard"));
			});

			// Capture the flag and King of the hill go by them.
			Settings settings = new Settings();
			settings.map = ArenaMap.OWN;
			settings.ownMap = "Yard";
			settings.goal = Settings.Goal.FLAG;
			settings.teams = 2;
			settings.bots = 3;
			settings.gatherMode = Settings.GatherMode.NOTHING;
			settings.countdown = 1;
			settings.graceSeconds = 60;
			settings.summarySeconds = 0;
			action(server, "start", settings);
			waitFor(server, Phase.FIGHT, 2400);
			context.waitTicks(25);
			server.runOnServer(s -> {
				BlockPos at = Peek.center();
				for (int team = 0; team < 2; team++) {
					int x = team == 0 ? -11 : 11;
					check(s.overworld().getBlockState(at.offset(x, 0, 0)).is(Peek.flagBlock(team)), "The flag of team " + team + " is where it was put: " + s.overworld().getBlockState(at.offset(x, 0, 0)));
				}
				check(s.overworld().getBlockState(at.offset(0, 0, 6)).isAir(), "The ring's mark isn't there");
				// Two places are marked, and the other two are in between.
				check(Peek.teamSpots(0).stream().allMatch(v -> v.x < at.getX() + 1) && Peek.teamSpots(1).stream().allMatch(v -> v.x > at.getX()) && Peek.teamSpots(0).stream().anyMatch(v -> v.x < at.getX() - 5) && Peek.teamSpots(1).stream().anyMatch(v -> v.x > at.getX() + 5), "Everyone starts on their own side: " + Peek.teamSpots(0) + " and " + Peek.teamSpots(1));
			});
			context.takeScreenshot("workshop-flags");
			action(server, "stop", null);
			settings.goal = Settings.Goal.HILL;
			settings.teams = 0;
			action(server, "start", settings);
			waitFor(server, Phase.FIGHT, 2400);
			server.runOnServer(s -> check(Peek.hill().equals(Peek.center().offset(0, 0, 6)), "The ring is where it was put: " + Peek.hill() + " and " + Peek.center()));
			action(server, "stop", null);

			// Right after a game, then thrown away.
			int[] saved = server.computeOnServer(s -> Peek.own("Yard"));
			server.runOnServer(s -> check(Peek.changeMap(host(s), "Yard") == null, "It opens after a game too"));
			waitFor(server, Phase.EDITING, 2400);
			server.runOnServer(s -> {
				s.overworld().setBlockAndUpdate(Peek.center().offset(1, 3, 1), Blocks.DIAMOND_BLOCK.defaultBlockState());
				Peek.closeWorkshop(host(s), false);
			});
			waitFor(server, Phase.IDLE, 1200);
			check(server.computeOnServer(s -> Peek.own("Yard"))[2] == saved[2], "Without saving, the map stays what it was");
			same(before, server.computeOnServer(s -> snapshot(s.overworld(), middle, 20)), "after throwing it away");

			// The game stops in the middle of it, and Go! saves it by itself.
			server.runOnServer(s -> Peek.changeMap(host(s), "Yard"));
			waitFor(server, Phase.EDITING, 2400);
			server.runOnServer(s -> {
				s.overworld().setBlockAndUpdate(Peek.center().offset(1, 3, 1), Blocks.DIAMOND_BLOCK.defaultBlockState());
				Peek.crashWorkshop();
				check(Peek.own("Yard")[2] == saved[2] + 1, "What was built isn't lost when the game stops: " + Peek.own("Yard")[2] + " and " + saved[2]);
			});
			action(server, "stop", null);
			waitFor(server, Phase.IDLE, 1200);
			server.runOnServer(s -> Peek.changeMap(host(s), "Yard"));
			waitFor(server, Phase.EDITING, 2400);
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(Peek.center().offset(1, 4, 1), Blocks.DIAMOND_BLOCK.defaultBlockState()));
			action(server, "start", settings);
			waitFor(server, Phase.FIGHT, 2400);
			server.runOnServer(s -> check(s.overworld().getBlockState(Peek.center().offset(1, 4, 1)).is(Blocks.DIAMOND_BLOCK), "Go! plays on it the way it is now"));
			action(server, "stop", null);
			action(server, "reset", null);
			waitFor(server, Phase.IDLE, 2400);
			same(before, server.computeOnServer(s -> snapshot(s.overworld(), middle, 20)), "after all of that");

			// Sky wars on islands somebody built.
			BlockPos sky = middle.offset(0, 30, 0);
			server.runOnServer(s -> {
				ServerPlayer me = host(s);
				ServerLevel level = me.level();
				for (int side : new int[] {-1, 1}) {
					island(level, sky.offset(side * 20, 0, 0), 4, Blocks.STONE);
					level.setBlockAndUpdate(sky.offset(side * 20, 0, 0), Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE.defaultBlockState());
					level.setBlockAndUpdate(sky.offset(side * 22, 0, 1), Blocks.CHEST.defaultBlockState());
				}
				island(level, sky, 4, Blocks.STONE);
				for (int z : new int[] {-2, 2}) level.setBlockAndUpdate(sky.offset(0, 0, z), Blocks.CHEST.defaultBlockState());
				((ChestBlockEntity) level.getBlockEntity(sky.offset(0, 0, 2))).setItem(4, new ItemStack(Items.ELYTRA));
				me.teleportTo(sky.getX() + 0.5, sky.getY(), sky.getZ() + 0.5);
				check(Peek.saveMap(me, "Cloud isles", 26) == null, "The islands are saved");
			});
			Settings skies = new Settings();
			skies.goal = Settings.Goal.SKYWARS;
			skies.skyTheme = dev.matchpoint.SkyTheme.OWN;
			skies.skyMap = "Yard";
			skies.countdown = 1;
			skies.summarySeconds = 0;
			skies.bots = 2;
			action(server, "start", skies);
			context.waitTicks(5);
			check(server.computeOnServer(s -> dev.matchpoint.Matchpoint.game().phase()) == Phase.IDLE, "There's no chest in the yard, so it's nothing for Sky wars");
			skies.skyMap = "Cloud isles";
			action(server, "start", skies);
			waitFor(server, Phase.FIGHT, 2400);
			server.runOnServer(s -> {
				BlockPos at = Peek.center();
				check(Peek.place().equals("Cloud isles"), "They play on it: " + Peek.place());
				for (int side : new int[] {-1, 1}) {
					check(s.overworld().getBlockEntity(at.offset(side * 22, 0, 1)) instanceof ChestBlockEntity chest && !chest.isEmpty(), "There's something to find on every island");
					check(Peek.starts().stream().anyMatch(v -> v.distanceTo(Vec3.atBottomCenterOf(at.offset(side * 20, 0, 0))) < 0.1), "Someone starts on every plate: " + Peek.starts());
				}
				check(s.overworld().getBlockEntity(at.offset(0, 0, -2)) instanceof ChestBlockEntity chest && !chest.isEmpty(), "And in the middle");
				check(s.overworld().getBlockEntity(at.offset(0, 0, 2)) instanceof ChestBlockEntity chest && chest.getItem(4).is(Items.ELYTRA) && chest.countItem(Items.ELYTRA) == 1, "What they put in a chest themselves stays in it");
			});
			context.takeScreenshot("workshop-sky");
			action(server, "stop", null);
			action(server, "reset", null);
			waitFor(server, Phase.IDLE, 2400);
		}
	}

	/** Two islands with beds, one with everything marked and one with only the bed. */
	private static void beds(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			BlockPos middle = server.computeOnServer(s -> {
				ServerPlayer me = host(s);
				BlockPos at = me.blockPosition().above(40);
				island(me.level(), at.offset(-22, 0, 0), 8, block("red_wool"));
				island(me.level(), at.offset(22, 0, 0), 8, block("green_wool"));
				island(me.level(), at, 5, Blocks.EMERALD_BLOCK);
				island(me.level(), at.offset(0, 0, 15), 2, Blocks.DIAMOND_BLOCK);
				island(me.level(), at.offset(0, 0, -15), 2, Blocks.DIAMOND_BLOCK);
				bed(me.level(), at.offset(-17, 0, 0), net.minecraft.core.Direction.EAST, block("red_bed"));
				bed(me.level(), at.offset(17, 0, 0), net.minecraft.core.Direction.WEST, block("green_bed"));
				int[][] spots = {{-22, 0}, {-28, 0}, {-24, 5}, {-24, -5}, {-26, 3}};
				net.minecraft.world.level.block.Block[] marks = {Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE, Blocks.HEAVY_WEIGHTED_PRESSURE_PLATE, Blocks.LECTERN, Blocks.ENCHANTING_TABLE, Blocks.CHEST};
				for (int i = 0; i < marks.length; i++) me.level().setBlockAndUpdate(at.offset(spots[i][0], 0, spots[i][1]), marks[i].defaultBlockState());
				me.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
				return at;
			});
			context.waitTicks(10);
			server.runOnServer(s -> {
				ServerPlayer me = host(s);
				Peek.chooseBeds(me);
				check(Peek.saveMap(me, "Two Islands", 34) == null, "It's saved");
				check(Peek.bedsOn("Two Islands") == 2, "It has two beds: " + Peek.bedsOn("Two Islands"));
				check(Peek.chosenBedMap(me).equals("Two Islands"), "Bed Wars is on it next: " + Peek.chosenBedMap(me));
				me.getInventory().clearContent();
				net.minecraft.world.level.GameType was = me.gameMode();
				check(Peek.mapMarks(me) != null, "Only someone who builds needs them");
				me.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
				check(Peek.mapMarks(me) == null, "Someone who builds gets them");
				check(me.getInventory().hasAnyMatching(x -> x.is(Items.LECTERN) && x.getHoverName().getString().equals("Item shop")), "Whoever builds one gets the blocks for it: " + me.getInventory().getNonEquipmentItems());
				me.setGameMode(was);
			});
			context.setScreen(() -> new dev.matchpoint.client.MatchpointScreen(null));
			context.waitTicks(5);
			context.waitTicks(15);
			context.takeScreenshot("own-beds-game");
			click(context, "This game");
			context.waitTicks(5);
			click(context, "Map: Two Islands...");
			context.waitTicks(15);
			context.takeScreenshot("own-beds-list");
			context.setScreen(() -> null);

			Settings settings = new Settings();
			settings.goal = Settings.Goal.BEDWARS;
			settings.bedTheme = dev.matchpoint.BedPlan.Theme.OWN;
			settings.bedMap = "Two Islands";
			settings.countdown = 1;
			settings.bots = 5;
			settings.bedStart = Settings.BedStart.RICH;
			settings.bedSpeed = Settings.BedSpeed.CRAZY;
			action(server, "start", settings);
			waitFor(server, Phase.FIGHT, 2400);
			server.runOnServer(s -> {
				BlockPos up = Peek.center();
				ServerLevel level = Peek.arena();
				check(Peek.bedTeams() == 2, "Two beds make two teams: " + Peek.bedTeams());
				check(Peek.bedSpots(0).equals("FORGE -28 0 0, SPAWN -22 0 0, SHOP -24 0 5, UPGRADES -24 0 -5, CHEST -26 0 3"), "Everything is where it was marked: " + Peek.bedSpots(0));
				check(level.getBlockState(up.offset(-24, 0, 5)).isAir() && level.getBlockState(up.offset(-28, 0, 0)).isAir(), "The marks themselves aren't there");
				check(level.getBlockState(up.offset(17, 0, 0)).is(block("blue_bed")) && level.getBlockState(up.offset(22, -1, 6)).is(block("blue_wool")), "The second team is blue, and so is its island: " + level.getBlockState(up.offset(22, -1, 6)));
				BlockPos forge = Peek.forgeAt(1), shop = Peek.shopAt(1);
				for (BlockPos at : List.of(forge, shop)) check(at.getX() > up.getX() + 12 && !level.getBlockState(at.below()).isAir(), "What wasn't marked is on the island too: " + Peek.bedSpots(1));
				check(Peek.generators("DIAMOND") == 2 && Peek.generators("EMERALD") == 1, "Diamonds and emeralds: " + Peek.generators("DIAMOND") + " and " + Peek.generators("EMERALD"));
				check(level.getBlockState(up.offset(35, 2, 0)).is(Blocks.BARRIER), "It ends where the map ends");
			});
			context.waitTicks(20);
			context.takeScreenshot("own-beds-round");
			until(server, s -> Peek.farFromHome() > 16, 2400);
			check(true, "Bots find their way across");
			action(server, "stop", null);
			action(server, "reset", null);
			waitFor(server, Phase.IDLE, 2400);
			server.runOnServer(s -> {
				Peek.deleteMap(host(s), "Two Islands");
				check(Peek.chosenBedMap(host(s)).isEmpty(), "Without the map it's back to the islands that come with the mod");
			});
		}
	}

	private static void island(ServerLevel level, BlockPos at, int wide, net.minecraft.world.level.block.Block top) {
		for (int x = -wide; x <= wide; x++) for (int z = -wide; z <= wide; z++) if (x * x + z * z <= wide * wide + 1) {
			boolean inside = x * x + z * z <= (top == Blocks.EMERALD_BLOCK || top == Blocks.DIAMOND_BLOCK ? 1 : wide * wide + 1);
			level.setBlockAndUpdate(at.offset(x, -1, z), (inside ? top : Blocks.STONE).defaultBlockState());
			level.setBlockAndUpdate(at.offset(x, -2, z), Blocks.STONE.defaultBlockState());
		}
	}

	/** @param foot where its foot is, @param way where the head is from there */
	private static void bed(ServerLevel level, BlockPos foot, net.minecraft.core.Direction way, net.minecraft.world.level.block.Block bed) {
		var state = bed.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.FACING, way);
		level.setBlock(foot, state, 2 | 16);
		level.setBlock(foot.relative(way), state.setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD), 2 | 16);
	}

	private static net.minecraft.world.level.block.Block block(String name) {
		return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(name));
	}

	private static void openMaps(ClientGameTestContext context) {
		context.setScreen(() -> dev.matchpoint.client.Knows.maps());
		context.waitTicks(10);
	}
}
