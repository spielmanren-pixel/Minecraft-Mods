package dev.matchpoint.test;

import static dev.matchpoint.test.ModesTest.*;
import static dev.matchpoint.test.TestWorld.*;

import dev.matchpoint.ArenaMap;
import dev.matchpoint.BedPlan;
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
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Bed Wars from the first ingot to the last team, and fighting the way it was in 1.8.9. */
public class BedTest implements FabricClientGameTest {
	private static final List<String> EVERYONE = List.of("Player0", "Friend1", "Friend2", "Friend3");

	@Override
	public void runTest(ClientGameTestContext context) {
		if (List.of("bedwars", "bedteams", "bedextras", "bedrules", "bedlooks", "combat").stream().noneMatch(TestWorld::wanted)) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			BlockPos middle = server.computeOnServer(s -> {
				for (int i = 1; i <= 3; i++) join(s, "Friend" + i);
				return host(s).blockPosition();
			});
			context.waitTicks(20);
			Map<String, String> before = server.computeOnServer(s -> snapshot(s.overworld(), middle, 40));
			if (wanted("bedwars")) {
				server.runOnServer(s -> check(Peek.bedMapProblems().isEmpty(), "Every block on the islands exists: " + Peek.bedMapProblems()));
				solo(context, server);
			}
			if (wanted("bedteams")) {
				teams(context, server);
				listens(context, server);
			}
			if (wanted("bedextras")) extras(context, server);
			if (wanted("bedrules")) rules(context, server);
			if (wanted("bedlooks")) looks(context, server);
			if (wanted("combat")) combat(context, server);
			reset(server);
			server.runOnServer(s -> {
				same(before, snapshot(s.overworld(), middle, 40), "Everything is put back after all of that");
				for (ServerPlayer p : s.getPlayerList().getPlayers()) {
					for (var a : List.of(Attributes.ATTACK_SPEED, Attributes.ARMOR_TOUGHNESS)) {
						if (p.getAttribute(a).getModifiers().stream().anyMatch(m -> m.id().getNamespace().equals("matchpoint"))) throw new AssertionError(p.getPlainTextName() + " still has a changed " + a);
					}
				}
			});
		}
	}

	private static void start(ClientGameTestContext context, TestServerContext server, Settings settings, String picture) {
		action(server, "start", settings);
		waitFor(server, Phase.FIGHT, 2400);
		context.waitTicks(10);
		context.takeScreenshot(picture);
	}

	private static Settings beds() {
		Settings s = new Settings();
		s.goal = Settings.Goal.BEDWARS;
		s.countdown = 1;
		s.bedRespawn = 1;
		return s;
	}

	private static boolean has(ServerPlayer p, Item item) {
		return p.getInventory().hasAnyMatching(x -> x.is(item));
	}

	private static int many(ServerPlayer p, Item item) {
		int n = 0;
		for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(item)) n += p.getInventory().getItem(i).getCount();
		return n;
	}

	private static void give(ServerPlayer p, Item item, int n) {
		p.getInventory().add(new ItemStack(item, n));
	}

	private static void go(ServerPlayer p, BlockPos to) {
		p.teleportTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5);
	}

	private static void place(ServerPlayer p, BlockPos on, Item what) {
		p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(what, 16));
		p.gameMode.useItemOn(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(on).add(0, 0.5, 0), Direction.UP, on, false));
	}

	/** Everyone for themselves: four islands. */
	private static void solo(ClientGameTestContext context, TestServerContext server) {
		start(context, server, beds(), "bed-solo");
		server.runOnServer(s -> {
			check(Peek.bedTeams() == 4, "Four players get four islands");
			check(EVERYONE.stream().map(Peek::bedTeam).distinct().count() == 4, "Everyone has their own");
			check(Peek.generators("DIAMOND") >= 2 && Peek.generators("EMERALD") >= 2, "There are diamonds and emeralds to fight over");
			for (String name : EVERYONE) {
				ServerPlayer p = friend(s, name);
				BlockPos bed = Peek.bedAt(Peek.bedTeam(name));
				check(p.level().getBlockState(bed).getBlock() instanceof BedBlock, name + " has a bed");
				check(p.blockPosition().distSqr(bed) < 200, name + " starts at home");
				check(has(p, Items.WOODEN_SWORD) && p.getInventory().hasAnyMatching(x -> x.is(Items.LEATHER_CHESTPLATE)), name + " starts with a wooden sword and leather armor");
			}
			ServerPlayer p = friend(s, "Friend1");
			check(p.getInventory().hasAnyMatching(x -> x.is(Items.WOODEN_SWORD) && x.has(DataComponents.BLOCKS_ATTACKS)), "Swords block, as they did in 1.8.9");
			go(p, Peek.forgeAt(Peek.bedTeam("Friend1")).above());
		});
		until(server, s -> many(friend(s, "Friend1"), Items.IRON_INGOT) >= 4 && many(friend(s, "Friend1"), Items.GOLD_INGOT) >= 1, 600);
		server.runOnServer(s -> {
			ServerPlayer p = friend(s, "Friend1");
			check(true, "The forge makes iron and gold");
			go(p, Peek.shopAt(Peek.bedTeam("Friend1")).above());
			int iron = many(p, Items.IRON_INGOT);
			check(Peek.bedBuy("Friend1", "wool") == null, "The shop sells wool");
			check(many(p, Items.IRON_INGOT) == iron - 4, "It costs 4 iron");
			check(p.getInventory().hasAnyMatching(x -> net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(x.getItem()).getPath().endsWith("_wool") && x.getCount() == 16), "That's 16 of your own color");
			check(Peek.bedBuy("Friend1", "diamond_sword") != null, "No emeralds, no diamond sword");
			give(p, Items.IRON_INGOT, 64);
			give(p, Items.GOLD_INGOT, 64);
			give(p, Items.EMERALD, 40);
			check(Peek.bedBuy("Friend1", "stone_sword") == null && has(p, Items.STONE_SWORD) && !has(p, Items.WOODEN_SWORD), "A better sword takes the place of the wooden one");
			check(Peek.bedBuy("Friend1", "iron") == null && has(p, Items.IRON_BOOTS) && has(p, Items.IRON_LEGGINGS), "Armor goes on right away");
			check(Peek.bedBuy("Friend1", "chain") != null, "Worse armor than you have isn't for sale");
			check(Peek.bedBuy("Friend1", "pickaxe") == null && has(p, Items.WOODEN_PICKAXE), "The first pickaxe is wood");
			check(Peek.bedBuy("Friend1", "pickaxe") == null && has(p, Items.IRON_PICKAXE) && !has(p, Items.WOODEN_PICKAXE), "The next one is better");
			check(Peek.bedBuy("Friend1", "shears") == null && has(p, Items.SHEARS), "Shears");
			for (String key : List.of("planks", "end_stone", "glass", "obsidian", "bow", "arrows", "speed", "jump", "invisibility", "golden_apple", "fireball", "tnt", "pearl", "water", "bridge", "milk", "sponge", "bedbug", "golem", "tower")) {
				give(p, Items.IRON_INGOT, 64);
				give(p, Items.IRON_INGOT, 64);
				give(p, Items.GOLD_INGOT, 20);
				give(p, Items.EMERALD, 8);
				String no = Peek.bedBuy("Friend1", key);
				check(no == null, "The shop sells " + key + (no == null ? "" : ", but: " + no));
				p.getInventory().clearContent();
			}
		});
		context.waitTicks(10);
		server.runOnServer(s -> {
			ServerPlayer p = friend(s, "Friend1");
			check(has(p, Items.WOODEN_SWORD) && has(p, Items.IRON_BOOTS) && has(p, Items.IRON_PICKAXE) && has(p, Items.SHEARS), "What's yours for good comes back by itself");
			// Building
			int home = Peek.bedTeam("Friend1");
			BlockPos bed = Peek.bedAt(home);
			go(p, bed.above(2));
			BlockPos side = null;
			for (Direction d : Direction.Plane.HORIZONTAL) if (p.level().getBlockState(bed.relative(d)).isAir() && !p.level().getBlockState(bed.relative(d).below()).isAir()) side = bed.relative(d);
			check(side != null, "There's room next to the bed");
			place(p, side.below(), Items.OAK_PLANKS);
			check(p.level().getBlockState(side).is(Blocks.OAK_PLANKS), "You can build around your bed");
			p.gameMode.destroyBlock(side.below());
			check(!p.level().getBlockState(side.below()).isAir(), "Nobody can break the island itself");
			p.gameMode.destroyBlock(side);
			check(p.level().getBlockState(side).isAir(), "What someone built can be broken");
			p.gameMode.destroyBlock(bed);
			check(Peek.hasBed(home) && p.level().getBlockState(bed).getBlock() instanceof BedBlock, "Not your own bed");
			BlockPos forge = Peek.forgeAt(home);
			go(p, forge.above());
			place(p, forge.east().below(), Items.OAK_PLANKS);
			check(!p.level().getBlockState(forge.east()).is(Blocks.OAK_PLANKS), "Nobody builds on a forge");
			// Explosions
			go(p, bed.above(8));
			place(p, side.below(), Items.OAK_PLANKS);
			Peek.bedBlast(Vec3.atCenterOf(side.above()));
			check(!p.level().getBlockState(side).is(Blocks.OAK_PLANKS), "Explosions break what people built");
			check(Peek.bedMapBroken().isEmpty(), "but never the island: " + Peek.bedMapBroken());
			check(Peek.hasBed(home), "and not a bed either");
		});
		// Someone whose bed still stands comes back.
		slay(server, "Friend2", "Friend1");
		server.runOnServer(s -> respawn(friend(s, "Friend2")));
		until(server, s -> friend(s, "Friend2").gameMode.isSurvival() && friend(s, "Friend2").isAlive() && friend(s, "Friend2").blockPosition().distSqr(Peek.bedAt(Peek.bedTeam("Friend2"))) < 200, 160);
		server.runOnServer(s -> {
			check(true, "With a bed you come back, at home");
			ServerPlayer p = friend(s, "Friend1");
			for (String name : List.of("Player0", "Friend2", "Friend3")) {
				BlockPos bed = Peek.bedAt(Peek.bedTeam(name));
				go(p, bed.above(2));
				p.gameMode.destroyBlock(bed);
				check(!Peek.hasBed(Peek.bedTeam(name)), "Friend1 broke the bed of " + name);
				check(p.level().getBlockState(bed).isAir(), "It's gone, both halves");
			}
		});
		// Whoever just came back is safe for a moment.
		context.waitTicks(100);
		context.takeScreenshot("bed-broken");
		slay(server, "Friend2", "Friend1");
		server.runOnServer(s -> respawn(friend(s, "Friend2")));
		until(server, s -> Peek.isOut("Friend2"), 60);
		server.runOnServer(s -> check(Peek.bedFinals("Friend1") == 1, "Without a bed that was a final kill"));
		slay(server, "Friend3", "Friend1");
		server.runOnServer(s -> {
			ServerPlayer p = host(s);
			p.hurtServer(p.level(), p.damageSources().playerAttack(friend(s, "Friend1")), 10_000);
		});
		waitFor(server, Phase.ENDED, 60);
		context.waitTicks(8);
		context.takeScreenshot("bed-over");
		reset(server);
	}

	private static void respawn(ServerPlayer p) {
		if (!p.isDeadOrDying()) return;
		p.connection.handleClientCommand(new net.minecraft.network.protocol.game.ServerboundClientCommandPacket(net.minecraft.network.protocol.game.ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
		p.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
	}

	/** Two against two, with everything a team can buy together. */
	private static void teams(ClientGameTestContext context, TestServerContext server) {
		Settings settings = beds();
		settings.bedLineup = Settings.BedLineup.D2;
		settings.bedStart = Settings.BedStart.RICH;
		settings.bedCover = Settings.BedCover.FORT;
		settings.bedTheme = BedPlan.Theme.FROST;
		start(context, server, settings, "bed-teams");
		String[] sides = server.computeOnServer(s -> {
			check(Peek.bedTeams() == 2, "2v2 is two islands");
			int red = (int) EVERYONE.stream().filter(n -> Peek.bedTeam(n) == 0).count();
			check(red == 2, "with two players each");
			check(many(friend(s, "Friend1"), Items.IRON_INGOT) == 64 && many(friend(s, "Friend1"), Items.EMERALD) == 4, "Everyone starts loaded, as chosen");
			check(!friend(s, "Friend1").level().getBlockState(Peek.bedAt(0).above()).isAir(), "The beds start in a small fort");
			String mate = EVERYONE.stream().filter(n -> !n.equals("Friend1") && Peek.bedTeam(n) == Peek.bedTeam("Friend1")).findFirst().orElseThrow();
			String enemy = EVERYONE.stream().filter(n -> n.startsWith("Friend") && Peek.bedTeam(n) != Peek.bedTeam("Friend1")).findFirst().orElseThrow();
			for (String name : List.of("Friend1", mate)) go(friend(s, name), Peek.shopAt(Peek.bedTeam(name)).above());
			ServerPlayer p = friend(s, "Friend1");
			give(p, Items.DIAMOND, 64);
			for (String key : List.of("sharp", "armor", "armor", "haste", "forge", "pool", "boots", "trap:BLIND", "trap:COUNTER")) {
				String no = Peek.bedUpgrade("Friend1", key);
				check(no == null, "The team buys " + key + (no == null ? "" : ", but: " + no));
			}
			return new String[] {mate, enemy};
		});
		context.waitTicks(20);
		server.runOnServer(s -> {
			ServerPlayer mate = friend(s, sides[0]);
			check(mate.hasEffect(net.minecraft.world.effect.MobEffects.HASTE), "The whole team is faster at breaking things");
			check(mate.getInventory().hasAnyMatching(x -> x.is(Items.WOODEN_SWORD) && x.isEnchanted()), "and has a sharp sword");
			check(mate.getInventory().hasAnyMatching(x -> x.is(Items.LEATHER_BOOTS) && x.isEnchanted()), "and better armor");
			go(friend(s, sides[1]), Peek.bedAt(Peek.bedTeam("Friend1")).above(3));
		});
		until(server, s -> friend(s, sides[1]).hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS), 40);
		context.takeScreenshot("bed-trap");
		server.runOnServer(s -> {
			check(true, "The trap caught someone");
			// Everyone has a compass with words for their team.
			ServerPlayer p = friend(s, "Friend1");
			check(p.getInventory().getItem(8).is(Items.COMPASS), "There's a compass on the last slot: " + p.getInventory().getItem(8));
			Friend one = new Friend(s, "Friend1").look();
			check(dev.matchpoint.Matchpoint.game().onUse(p, p.getInventory().getItem(8)) && one.look().title().equals("Quick Communications"), "A right-click opens it: " + one.title());
			check(one.shows("Defend our bed!") && one.shows("Tracker Shop"), "with words for the team and a way to find the others: " + one.says());
			one.click("Defend our bed!");
			check(p.containerMenu == p.inventoryMenu, "Saying something closes it");
			dev.matchpoint.Matchpoint.game().onUse(p, p.getInventory().getItem(8));
			one.click("Tracker Shop");
			one.click("Track Team " + color(Peek.bedTeam(sides[1])));
			check(Peek.tracks(p) == -1, "Nobody can be tracked while there are beds");
			Peek.bedClock(1799);
		});
		until(server, s -> !Peek.hasBed(0) && !Peek.hasBed(1), 100);
		server.runOnServer(s -> {
			check(true, "All beds break after half an hour");
			ServerPlayer p = friend(s, "Friend1");
			int had = many(p, Items.EMERALD);
			Friend one = new Friend(s, "Friend1").look();
			dev.matchpoint.Matchpoint.game().onUse(p, p.getInventory().getItem(8));
			one.click("Tracker Shop");
			one.click("Track Team " + color(Peek.bedTeam(sides[1])));
			check(Peek.tracks(p) == Peek.bedTeam(sides[1]) && many(p, Items.EMERALD) == had - 2, "Without beds, 2 emeralds show where they are");
			check(Peek.bedMapBroken().isEmpty(), "The islands are still whole: " + Peek.bedMapBroken());
			Peek.bedClock(2399);
		});
		context.waitTicks(120);
		context.takeScreenshot("bed-dragons");
		server.runOnServer(s -> {
			int dragons = 0;
			for (var e : Peek.arena().getAllEntities()) if (e.typeHolder().getRegisteredName().contains("ender_dragon")) dragons++;
			// They fly right through the islands, and leave holes.
			check(dragons == 2, "Every team has a dragon: " + dragons);
			Peek.bedClock(2999);
		});
		waitFor(server, Phase.ENDED, 100);
		reset(server);
	}

	/** What the shop only sells some weeks, and the small things that make it feel right. */
	private static void extras(ClientGameTestContext context, TestServerContext server) {
		Settings settings = beds();
		settings.bedLineup = Settings.BedLineup.D2;
		settings.bedExtras = Settings.Rotating.ALL;
		start(context, server, settings, "bed-extras");
		context.waitTicks(25);
		String enemy = server.computeOnServer(s -> EVERYONE.stream().filter(n -> n.startsWith("Friend") && Peek.bedTeam(n) != Peek.bedTeam("Friend1")).findFirst().orElseThrow());
		// The list at the side, with a line only you see.
		String side = context.computeOnClient(c -> {
			var board = c.level.getScoreboard();
			var shown = board.getDisplayObjective(net.minecraft.world.scores.DisplaySlot.SIDEBAR);
			return shown == null ? "" : board.listPlayerScores(shown).stream().sorted(java.util.Comparator.comparingInt(e -> -e.value())).map(e -> e.ownerName().getString()).collect(java.util.stream.Collectors.joining("|"));
		});
		check(side.contains("Diamond II in ") && side.contains(" YOU") && side.contains("R Red: \u2714") && side.contains("Final Kills: 0"), "The list at the side: " + side);
		BlockPos bed = server.computeOnServer(s -> Peek.bedAt(Peek.bedTeam("Friend1")));
		server.runOnServer(s -> {
			ServerPlayer p = friend(s, "Friend1");
			check(s.getScoreboard().getPlayersTeam("Friend1").getPlayerPrefix().getString().matches("[RB] "), "Names begin with the letter of the team");
			go(p, bed.above(1));
			for (String key : Peek.bedExtras()) {
				p.getInventory().clearContent();
				give(p, Items.IRON_INGOT, 64);
				give(p, Items.GOLD_INGOT, 64);
				give(p, Items.EMERALD, 64);
				String no = Peek.bedBuy("Friend1", key);
				check(no == null, "The shop sells " + key + (no == null ? "" : ", but: " + no));
			}
			check(Peek.bedBuy("Friend1", "miracle") != null, "Only one miracle for each player");
			p.getInventory().clearContent();
			// Hits that don't count
			use(p, "mirror");
			ServerPlayer by = friend(s, enemy);
			for (int i = 0; i < 3; i++) {
				Peek.bedOpen(p);
				p.hurtServer(p.level(), p.damageSources().playerAttack(by), 3);
			}
			check(p.getHealth() == p.getMaxHealth(), "Three hits don't count: " + p.getHealth());
			Peek.bedOpen(p);
			p.hurtServer(p.level(), p.damageSources().playerAttack(by), 3);
			check(p.getHealth() < p.getMaxHealth(), "The fourth one does");
			// Wool in a row, higher than anything on any of the islands
			List<BlockPos> row = new java.util.ArrayList<>();
			for (int i = 0; i < 6; i++) row.add(bed.above(28).east(i));
			for (BlockPos pos : row) p.level().setBlockAndUpdate(pos, wool(p));
			go(p, bed.above(29));
			use(p, "bridge_zapper");
			check(row.stream().allMatch(pos -> p.level().getBlockState(pos).isAir()), "All of the wool goes at once");
			// Anything a player placed
			p.level().setBlockAndUpdate(bed.above(4), Blocks.OBSIDIAN.defaultBlockState());
			p.setItemInHand(InteractionHand.MAIN_HAND, Peek.bedExtra("block_zapper"));
			p.gameMode.useItemOn(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(bed.above(4)), Direction.UP, bed.above(4), false));
			check(p.level().getBlockState(bed.above(4)).isAir(), "Even obsidian");
			// A bow that shoots with a left click
			p.setItemInHand(InteractionHand.MAIN_HAND, Peek.bedExtra("machine_bow"));
			give(p, Items.ARROW, 5);
			dev.matchpoint.Matchpoint.game().onSwing(p);
			dev.matchpoint.Matchpoint.game().onSwing(p);
			check(many(p, Items.ARROW) == 3, "Two clicks, two arrows: " + many(p, Items.ARROW));
			// A punch puts things away
			p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_INGOT, 30));
			dev.matchpoint.Matchpoint.game().onKnock(p, Peek.enderAt(Peek.bedTeam("Friend1")));
			check(p.getMainHandItem().isEmpty() && p.getEnderChestInventory().getItem(0).getCount() == 30, "A punch puts it in the ender chest");
			// Slots
			Peek.slots(p, "SWORD", "BOW", "BLOCKS", "", "", "", "", "", "");
			p.getInventory().clearContent();
			give(p, Items.GOLD_INGOT, 40);
			give(p, Items.IRON_INGOT, 40);
			check(Peek.bedBuy("Friend1", "bow") == null && Peek.bedBuy("Friend1", "wool") == null, "Buys a bow and wool");
			check(p.getInventory().getItem(1).is(Items.BOW) && p.getInventory().getItem(2).is(net.minecraft.tags.ItemTags.WOOL), "Both go where they belong: " + p.getInventory().getItem(1) + ", " + p.getInventory().getItem(2));
			Peek.slots(p);
			// A shop anywhere, a bridge of ice, a snowman and TNT that goes through glass
			p.level().setBlockAndUpdate(bed.above(6), Blocks.GLASS.defaultBlockState());
			go(p, bed.above(1));
			use(p, "ice_bridge");
			context(p);
			use(p, "keeper");
			context(p);
			use(p, "snowman");
			context(p);
			use(p, "teleporter");
			context(p);
			go(p, bed.above(1));
			use(p, "cookie");
			check(p.hasEffect(net.minecraft.world.effect.MobEffects.SPEED), "A cookie makes you fast");
			context(p);
			use(p, "black_hole");
		});
		context.waitTicks(20);
		context.takeScreenshot("bed-extras-used");
		server.runOnServer(s -> {
			ServerPlayer p = friend(s, "Friend1");
			int ice = 0, shops = 0, snow = 0;
			for (BlockPos pos : BlockPos.betweenClosed(bed.offset(-40, -1, -40), bed.offset(40, 3, 40))) if (p.level().getBlockState(pos).is(Blocks.PACKED_ICE)) ice++;
			for (var e : Peek.arena().getAllEntities()) {
				if (e.typeHolder().getRegisteredName().endsWith("villager")) shops++;
				if (e.typeHolder().getRegisteredName().endsWith("snow_golem")) snow++;
			}
			check(ice > 0 && shops == 5 && snow == 1, "Ice " + ice + ", shopkeepers " + shops + ", snowmen " + snow);
			// A fireball, and someone who hits it back
			go(p, bed.above(8));
			p.setYRot(0);
			p.setXRot(0);
			p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FIRE_CHARGE));
			check(dev.matchpoint.Matchpoint.game().onUse(p, p.getMainHandItem()), "It flies");
			net.minecraft.world.entity.Entity ball = null;
			for (var e : Peek.arena().getAllEntities()) if (e instanceof net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball) ball = e;
			check(ball != null && ball.getDeltaMovement().z > 1, "Straight ahead");
			ServerPlayer by = friend(s, enemy);
			by.setYRot(180);
			by.setXRot(0);
			by.setYHeadRot(180);
			by.attack(ball);
			check(ball.getDeltaMovement().z < -1, "and back again: " + ball.getDeltaMovement());
			ball.discard();
			Peek.bedMega(Vec3.atCenterOf(bed.above(8)));
			check(p.level().getBlockState(bed.above(6)).isAir() && Peek.hasBed(Peek.bedTeam("Friend1")), "Mega TNT breaks glass, but not a bed");
			// Out for good: the ender chest empties at the forge.
			p.getEnderChestInventory().setItem(3, new ItemStack(Items.DIAMOND, 7));
			go(by, Peek.bedAt(Peek.bedTeam("Friend1")).above(2));
			by.gameMode.destroyBlock(bed);
			check(!Peek.hasBed(Peek.bedTeam("Friend1")), "Their bed is gone");
		});
		context.waitTicks(100);
		slay(server, "Friend1", enemy);
		server.runOnServer(s -> {
			boolean there = false;
			for (var e : Peek.arena().getAllEntities()) if (e instanceof net.minecraft.world.entity.item.ItemEntity i && i.getItem().is(Items.DIAMOND) && i.getItem().getCount() == 7) there = true;
			check(there, "What was in their ender chest lies at the forge");
		});
		server.runOnServer(s -> Peek.bedClock(2999));
		waitFor(server, Phase.ENDED, 200);
		reset(server);
		server.runOnServer(s -> check(Peek.bedStats("Friend1").contains("1 lost") && Peek.bedStats(enemy).contains("1 broken"), "It counts in Bed Wars: " + Peek.bedStats("Friend1") + " / " + Peek.bedStats(enemy)));
	}

	private static net.minecraft.world.level.block.state.BlockState wool(ServerPlayer p) {
		return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.withDefaultNamespace("red_wool")).defaultBlockState();
	}

	/** Something from the last page of the shop, used in the air. */
	/** What's off until somebody turns it on. */
	private static void rules(ClientGameTestContext context, TestServerContext server) {
		Settings settings = beds();
		check(settings.bedLives == 0 && !settings.bedRebuy && !settings.bedSafeVoid && settings.bedFade == 0 && settings.bedSwap == 0 && settings.bedUpgrades, "All of it is off to begin with");
		settings.bedLives = 1;
		settings.bedRebuy = true;
		settings.bedSafeVoid = true;
		settings.bedFade = 10;
		settings.bedSwap = 10;
		settings.bedUpgrades = false;
		start(context, server, settings, "bed-rules");
		BlockPos laid = server.computeOnServer(s -> {
			ServerPlayer p = friend(s, "Friend1");
			check(!Peek.bedSells("Friend1", "sharp") && !Peek.bedSells("Friend1", "trap:BLIND") && Peek.bedSells("Friend1", "bed"), "The upgrades only have a new bed");
			BlockPos bed = Peek.bedAt(Peek.bedTeam("Friend1"));
			check(Peek.bedLay(bed.above(10)) && Peek.bedLay(bed.above(3)), "Two blocks in the air");
			go(p, bed.above(2));
			p.teleportTo(p.getX(), Peek.center().getY() - 14, p.getZ());
			return bed;
		});
		context.waitTicks(10);
		server.runOnServer(s -> {
			ServerPlayer p = friend(s, "Friend1");
			check(p.isAlive() && p.getY() > Peek.center().getY() - 2 && p.blockPosition().distSqr(laid) < 300, "Falling puts you back on your island: " + p.blockPosition());
			BlockPos bed = Peek.bedAt(Peek.bedTeam("Friend2"));
			go(p, bed.above(2));
			p.gameMode.destroyBlock(bed);
			check(!Peek.hasBed(Peek.bedTeam("Friend2")), "The bed of Friend2 is gone");
		});
		context.waitTicks(100);
		slay(server, "Friend2", "Friend1");
		server.runOnServer(s -> respawn(friend(s, "Friend2")));
		until(server, s -> friend(s, "Friend2").gameMode.isSurvival() && friend(s, "Friend2").isAlive(), 160);
		server.runOnServer(s -> check(!Peek.isOut("Friend2") && Peek.bedFinals("Friend1") == 0, "One more life without a bed, and no final kill"));
		until(server, s -> Peek.arena().getBlockState(laid.above(10)).isAir(), 300);
		server.runOnServer(s -> {
			check(!Peek.arena().getBlockState(laid.above(3)).isAir(), "Blocks vanish, but not around a bed");
			// Bought back, once.
			ServerPlayer by = friend(s, "Friend3");
			go(by, laid.above(2));
			by.gameMode.destroyBlock(laid);
			int team = Peek.bedTeam("Friend1");
			check(!Peek.hasBed(team), "The bed of Friend1 is gone");
			check(Peek.bedUpgrade("Friend1", "bed") != null, "A new one isn't free");
			give(friend(s, "Friend1"), Items.EMERALD, 8);
			String no = Peek.bedUpgrade("Friend1", "bed");
			check(no == null && Peek.hasBed(team) && Peek.arena().getBlockState(laid).getBlock() instanceof BedBlock, "Eight emeralds bring it back: " + no);
			go(by, laid.above(2));
			by.gameMode.destroyBlock(laid);
			give(friend(s, "Friend1"), Items.EMERALD, 8);
			check(!Peek.hasBed(team) && Peek.bedUpgrade("Friend1", "bed") != null, "but only once");
			// Trading islands
			int host = Peek.bedTeam("Player0"), third = Peek.bedTeam("Friend3");
			BlockPos was = Peek.bedAt(host), forge = Peek.forgeAt(host);
			go(host(s), was.above(1));
			var color = Peek.arena().getBlockState(was).getBlock();
			Peek.bedSwap();
			BlockPos now = Peek.bedAt(host);
			check(!now.equals(was) && Peek.arena().getBlockState(now).is(color) && Peek.hasBed(host), "The bed moved along: " + was + " to " + now);
			check(host(s).blockPosition().distSqr(now) < 300, "and so did its owner: " + host(s).blockPosition());
			check(Peek.bedForge(forge) != host && Peek.bedForge(Peek.forgeAt(host)) == host, "Every forge works for whoever lives there");
			check(Peek.hasBed(third) && Peek.arena().getBlockState(Peek.bedAt(third)).getBlock() instanceof BedBlock, "Everyone's bed that was there still is");
		});
		context.waitTicks(20);
		context.takeScreenshot("bed-swapped");
		slay(server, "Friend2", "Friend1");
		server.runOnServer(s -> respawn(friend(s, "Friend2")));
		until(server, s -> Peek.isOut("Friend2"), 60);
		server.runOnServer(s -> check(Peek.bedFinals("Friend1") == 1, "The last life was a final kill"));
		action(server, "stop", null);
		reset(server);
	}

	private static void use(ServerPlayer p, String key) {
		Peek.bedReady(p);
		p.setItemInHand(InteractionHand.MAIN_HAND, Peek.bedExtra(key));
		check(dev.matchpoint.Matchpoint.game().onUse(p, p.getMainHandItem()) && p.getMainHandItem().isEmpty(), "Using " + key + " takes one");
	}

	/** They can use the next thing right away. */
	private static void context(ServerPlayer p) {
		Peek.bedReady(p);
	}

	/** Bots on your team do what you say. */
	private static void listens(ClientGameTestContext context, TestServerContext server) {
		Settings settings = beds();
		settings.bedLineup = Settings.BedLineup.P2;
		settings.bots = 6;
		settings.bedStart = Settings.BedStart.RICH;
		settings.bedSpeed = Settings.BedSpeed.CRAZY;
		String found = "";
		// Teams are drawn by lot. Once in twenty times, no friend gets a bot.
		for (int go = 0; go < 4 && found.isEmpty(); go++) {
			if (go > 0) reset(server);
			start(context, server, settings, "bed-bots");
			found = server.computeOnServer(s -> EVERYONE.stream().filter(n -> n.startsWith("Friend") && !Peek.botsFromBed(friend(s, n)).isEmpty()).findFirst().orElse(""));
		}
		String boss = found;
		check(!boss.isEmpty(), "A friend has a bot on their team");
		say(server, boss, "Defend our bed!");
		context.waitTicks(240);
		server.runOnServer(s -> check(Peek.botsFromBed(friend(s, boss)).stream().allMatch(far -> far < 18), "They stay with the bed: " + Peek.botsFromBed(friend(s, boss))));
		context.takeScreenshot("bed-defend");
		String enemy = server.computeOnServer(s -> color(1 - Peek.bedTeam(boss)));
		say(server, boss, "Attack " + enemy + "!");
		until(server, s -> friend(s, boss) != null && Peek.botsFromBed(friend(s, boss)).stream().anyMatch(far -> far > 24), 1600);
		check(true, "And they go where they're told");
		action(server, "stop", null);
		reset(server);
	}

	private static String color(int team) {
		return Peek.teamName(team).split(" ")[0];
	}

	private static void say(TestServerContext server, String who, String what) {
		server.runOnServer(s -> {
			ServerPlayer p = friend(s, who);
			Friend one = new Friend(s, who).look();
			for (int i = 0; i < 36; i++) if (p.getInventory().getItem(i).is(Items.COMPASS)) {
				dev.matchpoint.Matchpoint.game().onUse(p, p.getInventory().getItem(i));
				break;
			}
			one.click(what);
		});
	}

	/** Every look, with more and more teams than there are players. */
	private static void looks(ClientGameTestContext context, TestServerContext server) {
		Settings.BedLineup[] lineups = {Settings.BedLineup.S10, Settings.BedLineup.S3, Settings.BedLineup.D5, Settings.BedLineup.P2, Settings.BedLineup.S8, Settings.BedLineup.T3};
		int i = 0;
		for (BedPlan.Theme theme : BedPlan.THEMES) {
			if (theme == BedPlan.Theme.RANDOM || theme == BedPlan.Theme.FROST) continue;
			Settings settings = beds();
			settings.bedTheme = theme;
			settings.bedLineup = lineups[i++ % lineups.length];
			start(context, server, settings, "bed-" + theme.name().toLowerCase());
			server.runOnServer(s -> {
				check(Peek.bedTeams() == settings.bedLineup.teams, settings.bedLineup.label + " has " + settings.bedLineup.teams + " islands");
				for (String name : EVERYONE) {
					ServerPlayer p = name.equals("Player0") ? host(s) : friend(s, name);
					check(Peek.hasBed(Peek.bedTeam(name)) && !p.level().getBlockState(p.blockPosition().below()).isAir(), name + " stands on an island with a bed");
				}
			});
			context.waitTicks(60);
			server.runOnServer(s -> check(Peek.bedMapBroken().isEmpty(), "Nothing falls off the " + theme.label() + " islands: " + Peek.bedMapBroken()));
			reset(server);
		}
	}

	/** The old way of fighting, in a normal round. */
	private static void combat(ClientGameTestContext context, TestServerContext server) {
		Settings settings = new Settings();
		settings.combat = Settings.Pvp.OLD;
		settings.gatherMode = Settings.GatherMode.NOTHING;
		settings.map = ArenaMap.COLOSSEUM;
		settings.countdown = 1;
		start(context, server, settings, "combat-old");
		server.runOnServer(s -> {
			ServerPlayer a = friend(s, "Friend1"), b = friend(s, "Friend2");
			a.getInventory().add(new ItemStack(Items.DIAMOND_SWORD));
			a.getInventory().add(new ItemStack(Items.SHIELD));
			go(b, a.blockPosition().east(2));
		});
		context.waitTicks(8);
		server.runOnServer(s -> {
			ServerPlayer a = friend(s, "Friend1"), b = friend(s, "Friend2");
			check(a.getAttributeValue(Attributes.ATTACK_SPEED) > 500, "No waiting between hits");
			ItemStack sword = ItemStack.EMPTY, shield = ItemStack.EMPTY;
			for (int i = 0; i < a.getInventory().getContainerSize(); i++) {
				if (a.getInventory().getItem(i).is(Items.DIAMOND_SWORD)) sword = a.getInventory().getItem(i);
				if (a.getInventory().getItem(i).is(Items.SHIELD)) shield = a.getInventory().getItem(i);
			}
			check(sword.has(DataComponents.BLOCKS_ATTACKS), "Swords can block");
			check(!shield.has(DataComponents.BLOCKS_ATTACKS), "There are no shields");
			double damage = sword.get(DataComponents.ATTRIBUTE_MODIFIERS).modifiers().stream().filter(e -> e.attribute().equals(Attributes.ATTACK_DAMAGE)).mapToDouble(e -> e.modifier().amount()).sum();
			check(damage == 7, "A diamond sword does what it did: " + damage);
			b.setDeltaMovement(Vec3.ZERO);
			b.setInvulnerableTime(0);
			b.damageCooldownTime = 0;
			float health = b.getHealth();
			Snowball ball = new Snowball(a.level(), a, new ItemStack(Items.SNOWBALL));
			ball.setPos(b.getX() - 0.5, b.getY() + 1, b.getZ());
			ball.setDeltaMovement(1, 0, 0);
			a.level().addFreshEntity(ball);
			check(health == b.getHealth(), "Nothing happened yet");
		});
		until(server, s -> friend(s, "Friend2").getDeltaMovement().horizontalDistanceSqr() > 0.01, 20);
		server.runOnServer(s -> {
			ServerPlayer a = friend(s, "Friend1"), b = friend(s, "Friend2");
			check(b.getHealth() > b.getMaxHealth() - 0.5f, "A snowball pushes but doesn't hurt: " + b.getHealth());
			// Blocking takes half.
			a.setItemInHand(InteractionHand.MAIN_HAND, a.getInventory().getItem(a.getInventory().findSlotMatchingItem(find(a, Items.DIAMOND_SWORD))));
			a.startUsingItem(InteractionHand.MAIN_HAND);
		});
		context.waitTicks(3);
		server.runOnServer(s -> {
			ServerPlayer a = friend(s, "Friend1"), b = friend(s, "Friend2");
			check(a.isUsingItem(), "Friend1 holds up their sword");
			a.setHealth(20);
			a.setInvulnerableTime(0);
			a.damageCooldownTime = 0;
			a.hurtServer(a.level(), a.damageSources().playerAttack(b), 8);
			check(a.getHealth() < 20 && a.getHealth() >= 15, "Blocking takes half of a hit: " + a.getHealth());
		});
		// Somebody else's rounds stay as they are.
		reset(server);
		Settings modern = beds();
		modern.combat = Settings.Pvp.MODERN;
		start(context, server, modern, "combat-modern-beds");
		server.runOnServer(s -> check(friend(s, "Friend1").getAttributeValue(Attributes.ATTACK_SPEED) < 10 && friend(s, "Friend1").getInventory().hasAnyMatching(x -> x.is(Items.WOODEN_SWORD) && !x.has(DataComponents.BLOCKS_ATTACKS)), "Bed Wars with modern fighting works too"));
		reset(server);
	}

	private static ItemStack find(ServerPlayer p, Item item) {
		for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(item)) return p.getInventory().getItem(i);
		throw new AssertionError("No " + item);
	}
}
