package dev.onebrain;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/** What must never go wrong. There's only ever one game at a time, so these run one after another. */
public class BodyTests {
	private static final AtomicInteger COUNT = new AtomicInteger();
	private GameTestHelper helper;

	private static void check(boolean ok, String problem) {
		if (!ok) {
			throw new AssertionError(problem);
		}
	}

	private ServerPlayer join(GameProfile profile) {
		MinecraftServer server = helper.getLevel().getServer();
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
		ServerPlayer player = new ServerPlayer(server, helper.getLevel(), profile, cookie.clientInformation());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(connection);
		server.getPlayerList().placeNewPlayer(connection, player, cookie);
		player.setGameMode(GameType.SURVIVAL);
		player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
		Vec3 at = helper.absoluteVec(new Vec3(2 + COUNT.get() % 4, 1, 2));
		player.snapTo(at.x, at.y, at.z, 0, 0);
		return player;
	}

	private ServerPlayer join() {
		return join(new GameProfile(UUID.randomUUID(), "Tester" + COUNT.incrementAndGet()));
	}

	private void leave(ServerPlayer player) {
		player.level().getServer().getPlayerList().remove(player);
	}

	private static int count(ServerPlayer player, Item item) {
		int n = 0;
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
			ItemStack stack = player.getInventory().getItem(i);
			n += stack.is(item) ? stack.getCount() : 0;
		}
		return n;
	}

	private record Group(ServerPlayer body, List<ServerPlayer> friends, Game game) {
		ServerPlayer friend(int i) {
			return friends.get(i);
		}
	}

	private Group group(int players, Extra... extras) {
		Settings settings = new Settings();
		settings.players = players;
		settings.extras.addAll(List.of(extras));
		ServerPlayer body = join();
		body.getInventory().add(new ItemStack(Items.IRON_INGOT, 10));
		List<ServerPlayer> friends = new ArrayList<>();
		for (int i = 1; i < players; i++) {
			ServerPlayer friend = join();
			friend.getInventory().add(new ItemStack(Items.DIAMOND, i));
			friends.add(friend);
		}
		return new Group(body, friends, Game.begin(body, friends, settings));
	}

	private void end(Group g) {
		if (Game.current() != null) {
			Game.current().stop(null);
		}
		MinecraftServer server = helper.getLevel().getServer();
		for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers())) {
			leave(p);
		}
	}

	@GameTest(maxTicks = 400)
	public void everything(GameTestHelper helper) {
		this.helper = helper;
		for (int x = 0; x < 8; x++) {
			for (int z = 0; z < 8; z++) {
				helper.setBlock(x, 0, z, net.minecraft.world.level.block.Blocks.STONE);
			}
		}
		for (int players = 2; players <= 4; players++) {
			sharingAndGivingBack(players);
			walkingGoesToTheRightPerson(players);
		}
		leavingKeepsYourThings();
		autosaveKeepsYourThings();
		backAndForth();
		cursorItemSurvivesASwap();
		onlyTheInventoryRoleMayClick();
		cursorItemSurvivesTheHostQuitting();
		cursorItemDropsOnDeath();
		anotherWorld();
		death();
		sleeping();
		spendingLevels();
		aim();
		mutiny();
		funStuff();
		offMeansOff();
		OneBrain.LOG.info("[tests] everything passed");
		helper.succeed();
	}

	private void sharingAndGivingBack(int players) {
		Group g = group(players);
		ServerPlayer friend = g.friend(0);
		Vec3 home = helper.absoluteVec(new Vec3(3, 1, 2));
		check(count(friend, Items.IRON_INGOT) == 10 && count(friend, Items.DIAMOND) == 0, "the friend should see only the body's things");
		check(friend.getVehicle() instanceof Seat, "the friend should be on a seat");
		friend.getInventory().add(new ItemStack(Items.GOLD_INGOT));
		check(count(g.body, Items.GOLD_INGOT) == 1, "adding to one inventory should add to both");
		g.body.setHealth(7);
		g.game.tick();
		check(friend.getHealth() == 7, "health should be shared");
		check(!friend.hurtServer(friend.level(), friend.damageSources().generic(), 5), "friends can't be hurt");
		g.game.stop(null);
		check(count(friend, Items.DIAMOND) == 1 && count(friend, Items.IRON_INGOT) == 0 && count(friend, Items.GOLD_INGOT) == 0, "the friend should get exactly their own things back");
		check(count(g.body, Items.IRON_INGOT) == 10 && count(g.body, Items.GOLD_INGOT) == 1 && count(g.body, Items.DIAMOND) == 0, "the body should keep exactly its own things");
		check(friend.getHealth() == 20 && !friend.isPassenger() && friend.gameMode() == GameType.SURVIVAL, "the friend should be back to normal");
		check(friend.position().distanceTo(home) < 4, "the friend should be back where they were");
		check(Game.current() == null && !Game.isRider(friend), "nothing should be left running");
		end(g);
	}

	private void walkingGoesToTheRightPerson(int players) {
		Group g = group(players);
		for (int turn = 0; turn < players; turn++) {
			int walkers = 0;
			for (UUID id : g.game.players()) {
				walkers += g.game.has(id, Part.WALK) ? 1 : 0;
			}
			check(walkers == 1, "exactly one person should walk");
			g.game.swap(null);
		}
		end(g);
	}

	private void leavingKeepsYourThings() {
		Group g = group(3);
		ServerPlayer friend = g.friend(1);
		GameProfile who = friend.getGameProfile();
		leave(friend);
		check(g.game.frozen(), "the body should wait");
		check(!g.body.hurtServer(g.body.level(), g.body.damageSources().generic(), 5), "a waiting body can't be hurt");
		g.game.stop(null);
		ServerPlayer again = join(who);
		load(again);
		check(count(again, Items.DIAMOND) == 2 && count(again, Items.IRON_INGOT) == 0, "leaving should keep exactly your own things, not " + count(again, Items.DIAMOND) + " and " + count(again, Items.IRON_INGOT));
		end(g);
	}

	/** Reads the player's file the way joining does. */
	private void load(ServerPlayer player) {
		CompoundTag tag = helper.getLevel().getServer().getPlayerList().loadPlayerData(player.nameAndId()).orElseThrow(() -> new AssertionError("no file"));
		player.getInventory().clearContent();
		player.load(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, player.registryAccess(), tag));
	}

	/** If the game crashed after an autosave, the file is all that's left. */
	private void autosaveKeepsYourThings() {
		Group g = group(2);
		helper.getLevel().getServer().getPlayerList().saveAll();
		ServerPlayer friend = g.friend(0);
		GameProfile who = friend.getGameProfile();
		g.game.stop(null);
		friend.getInventory().clearContent();
		CompoundTag tag = helper.getLevel().getServer().getPlayerList().loadPlayerData(new net.minecraft.server.players.NameAndId(who)).orElseThrow();
		String text = tag.toString();
		check(text.contains("minecraft:diamond") && !text.contains("iron_ingot"), "an autosave should keep the friend's own things: " + tag.get("Inventory"));
		check(!text.contains("RootVehicle"), "nobody should be saved on a seat");
		end(g);
	}

	private void backAndForth() {
		Group g = group(3);
		ServerPlayer friend = g.friend(0);
		GameProfile who = friend.getGameProfile();
		leave(friend);
		ServerPlayer again = join(who);
		g.game.tick();
		check(!g.game.frozen() && Game.isRider(again), "coming back should put you back in the body");
		leave(again);
		check(g.game.goOn() == null, "should be able to go on without them");
		check(!g.game.frozen() && g.game.players().size() == 2 && g.game.has(g.game.owner(Part.LOOK), Part.INVENTORY), "three players minus one should use the two player roles");
		leave(g.friend(1));
		check(Game.current() == null, "the last friend leaving should end it");
		end(g);
	}

	private void cursorItemSurvivesASwap() {
		Group g = group(2);
		g.game.deal(0, 1);
		ServerPlayer friend = g.friend(0);
		ItemStack taken = friend.getInventory().removeItem(0, 10);
		friend.containerMenu.setCarried(taken);
		friend.inventoryMenu.getSlot(1).set(new ItemStack(Items.OAK_LOG, 3));
		check(count(g.body, Items.IRON_INGOT) == 0, "it should be on the cursor now");
		g.game.swap(null);
		check(count(g.body, Items.IRON_INGOT) == 10, "the cursor should go back in the shared inventory");
		check(count(g.body, Items.OAK_LOG) == 3, "so should the crafting grid");
		friend.containerMenu.setCarried(friend.getInventory().removeItem(0, 10));
		g.game.stop(null);
		check(count(g.body, Items.IRON_INGOT) == 10 && count(friend, Items.IRON_INGOT) == 0, "stopping should put it back in the body's inventory");
		end(g);
	}

	private void onlyTheInventoryRoleMayClick() {
		Group g = group(3);
		g.game.deal(0, 1, 2);
		check(PacketHooks.refuseMenu(g.friend(0)), "the head may not click in the inventory");
		check(!PacketHooks.refuseMenu(g.friend(1)), "the hands may");
		check(PacketHooks.refuseSlot(g.body, 5), "the legs may not pick a slot");
		check(!PacketHooks.refuseSlot(g.friend(1), 5), "the hands may");
		g.friend(1).getInventory().setSelectedSlot(5);
		PacketHooks.slotMoved(g.friend(1));
		check(g.body.getInventory().getSelectedSlot() == 5 && g.friend(0).getInventory().getSelectedSlot() == 5, "everyone should hold the same slot");
		g.body.openMenu(new net.minecraft.world.SimpleMenuProvider((id, inventory, p) -> net.minecraft.world.inventory.ChestMenu.threeRows(id, inventory), net.minecraft.network.chat.Component.literal("Chest")));
		check(g.friend(1).containerMenu != g.friend(1).inventoryMenu && g.body.containerMenu == g.body.inventoryMenu, "chests should open for the hands");
		g.game.swap(null);
		check(g.friend(1).containerMenu == g.friend(1).inventoryMenu, "a swap should close the chest");
		g.friend(0).connection.handlePlayerInput(new ServerboundPlayerInputPacket(new Input(true, false, false, false, false, true, false)));
		check(g.friend(0).getVehicle() instanceof Seat && !g.friend(0).isShiftKeyDown(), "sneaking shouldn't get anyone off the seat");
		end(g);
	}

	private void cursorItemSurvivesTheHostQuitting() {
		Group g = group(2);
		g.game.deal(0, 1);
		ServerPlayer friend = g.friend(0);
		friend.containerMenu.setCarried(friend.getInventory().removeItem(0, 10));
		GameProfile who = g.body.getGameProfile();
		leave(g.body);
		check(Game.current() == null, "the body leaving should end the game");
		check(count(friend, Items.DIAMOND) == 1 && count(friend, Items.IRON_INGOT) == 0, "the friend should have their own things");
		ServerPlayer again = join(who);
		load(again);
		check(count(again, Items.IRON_INGOT) == 10, "what the friend was holding should be saved with the body");
		end(g);
	}

	private void cursorItemDropsOnDeath() {
		Group g = group(2);
		g.game.deal(0, 1);
		ServerPlayer friend = g.friend(0);
		friend.containerMenu.setCarried(friend.getInventory().removeItem(0, 10));
		g.body.hurtServer(g.body.level(), g.body.damageSources().generic(), 1000);
		var dropped = g.body.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, g.body.getBoundingBox().inflate(8), i -> i.getItem().is(Items.IRON_INGOT));
		check(dropped.stream().mapToInt(i -> i.getItem().getCount()).sum() == 10, "what the friend was holding should drop with the rest");
		dropped.forEach(net.minecraft.world.entity.Entity::discard);
		end(g);
	}

	private void anotherWorld() {
		Group g = group(2);
		ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
		check(nether != null, "there should be a Nether");
		g.body.teleportTo(nether, 0.5, 70, 0.5, Set.of(), 0, 0, true);
		g.game.tick();
		check(g.friend(0).level() == nether && g.friend(0).getVehicle() instanceof Seat, "friends should come along");
		g.game.stop(null);
		check(g.friend(0).level() == helper.getLevel(), "and go home afterwards");
		end(g);
	}

	private void death() {
		Group g = group(2);
		UUID walker = g.game.owner(Part.WALK);
		g.body.hurtServer(g.body.level(), g.body.damageSources().fall(), 1000);
		check(g.body.isDeadOrDying(), "the body should die");
		check(g.game.card.of(walker, "").deaths == 1, "whoever was walking should get the blame");
		g.game.tick();
		ServerPlayer friend = g.friend(0);
		check(friend.isAlive(), "friends shouldn't die");
		ServerPlayer body = helper.getLevel().getServer().getPlayerList().respawn(g.body, false, net.minecraft.world.entity.Entity.RemovalReason.KILLED);
		body.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
		g.game.tick();
		check(!g.game.owner(Part.WALK).equals(walker), "dying should swap the roles");
		body.getInventory().add(new ItemStack(Items.APPLE, 4));
		check(count(friend, Items.APPLE) == 4, "the inventory should still be shared after respawning");
		check(friend.getVehicle() instanceof Seat && friend.getEyePosition().distanceTo(body.getEyePosition()) < 1, "the friend should be back at the body's eyes");
		g.game.stop(null);
		check(count(friend, Items.DIAMOND) == 1 && count(friend, Items.APPLE) == 0, "their own things should survive all that");
		end(g);
	}

	private void sleeping() {
		Group g = group(3);
		var status = new net.minecraft.server.players.SleepStatus();
		var bed = g.body.blockPosition().above(2);
		g.body.level().setBlockAndUpdate(bed, net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.withDefaultNamespace("red_bed")).defaultBlockState());
		check(g.body.startSleeping(bed), "the body should get into bed");
		status.update(helper.getLevel().players());
		check(status.areEnoughSleeping(100), "one sleeping body should be enough");
		g.body.stopSleepInBed(true, true);
		end(g);
	}

	private void spendingLevels() {
		Group g = group(2);
		g.body.giveExperienceLevels(30);
		g.game.tick();
		check(g.friend(0).experienceLevel == 30, "levels should be shared");
		g.friend(0).giveExperienceLevels(-3);
		g.game.tick();
		check(g.body.experienceLevel == 27, "spending levels should spend the body's");
		g.game.stop(null);
		check(g.friend(0).experienceLevel == 0, "the friend's own levels should come back");
		end(g);
	}

	private void aim() {
		Group g = group(2);
		g.body.setXRot(-90);
		for (int i = 0; i < 6; i++) {
			g.body.connection.handlePunch(net.minecraft.network.protocol.game.ServerboundPunchPacket.INSTANCE);
		}
		for (int i = 0; i < 2; i++) {
			BodyHooks.hit(g.body);
			g.body.connection.handlePunch(net.minecraft.network.protocol.game.ServerboundPunchPacket.INSTANCE);
		}
		ReportCard.Marks marks = g.game.card.of(g.game.owner(Part.ATTACK), "");
		check(marks.hits == 2 && marks.swings == 8, "2 hits out of 8, not " + marks.hits + " out of " + marks.swings);
		end(g);
	}

	private void mutiny() {
		Group g = group(3, Extra.MUTINY);
		UUID walker = g.game.owner(Part.WALK);
		check(g.game.mutiny(g.friend(0)) == null, "one vote should count");
		check(g.game.mutiny(g.friend(0)) != null, "twice shouldn't");
		check(g.game.owner(Part.WALK).equals(walker), "one vote isn't enough");
		check(g.game.mutiny(g.body) == null && !g.game.owner(Part.WALK).equals(walker), "two of three should swap");
		end(g);
	}

	private void funStuff() {
		Group g = group(2, Extra.values());
		ServerPlayer body = g.body;
		Fun fun = g.game.fun;
		fun.happen(body, Extra.OPPOSITE_DAY);
		check((fun.flags() & Fun.OPPOSITE) != 0, "opposite day");
		for (int i = 0; i < 15 * 20; i++) {
			fun.tick(body);
		}
		fun.onRespawn(body);
		fun.happen(body, Extra.SLEEPWALKING);
		check((fun.flags() & Fun.WANDERING) != 0, "sleepwalking");
		fun.happen(body, Extra.HICCUPS);
		boolean hopped = false;
		for (int i = 0; i < 40; i++) {
			hopped |= (fun.flags() & Fun.HICCUP) != 0;
			fun.tick(body);
		}
		check(hopped, "hiccups");
		body.getInventory().setSelectedSlot(0);
		body.getInventory().setItem(0, new ItemStack(Items.IRON_INGOT, 10));
		fun.happen(body, Extra.BUTTERFINGERS);
		check(body.getInventory().getItem(0).getCount() == 9, "butterfingers should drop one");
		fun.happen(body, Extra.SNEEZE);
		check(body.getDeltaMovement().horizontalDistance() > 0.5, "sneeze should push");
		body.removeAllEffects();
		fun.onEat(body, new ItemStack(Items.COOKIE));
		check(body.hasEffect(MobEffects.SPEED), "sugar rush");
		body.removeAllEffects();
		g.game.swap(null);
		check(body.hasEffect(MobEffects.NAUSEA), "dizzy switch");
		check(body.getActiveEffects().size() >= 2, "lucky swap");
		check(body.getAttributeValue(Attributes.SCALE) != 1, "growth spurt");
		UUID walker = g.game.owner(Part.WALK);
		body.setHealth(20);
		body.removeAllEffects();
		body.hurtServer(body.level(), body.damageSources().generic(), 8);
		g.game.tick();
		check(!g.game.owner(Part.WALK).equals(walker), "a big hit should swap");
		g.game.stop(null);
		check(body.getAttributeValue(Attributes.SCALE) == 1, "stopping should put the size back");
		end(g);
	}

	private void offMeansOff() {
		Group g = group(2);
		ServerPlayer body = g.body;
		g.game.settings().often = Settings.Often.CONSTANT;
		for (int i = 0; i < 2000; i++) {
			g.game.fun.tick(body);
			check(g.game.fun.flags() == 0, "nothing should happen by itself");
		}
		g.game.fun.onEat(body, new ItemStack(Items.COOKIE));
		g.game.swap(null);
		check(body.getActiveEffects().isEmpty() && body.getAttributeValue(Attributes.SCALE) == 1, "swaps should be plain");
		check(g.game.mutiny(body) != null, "no mutiny");
		check(count(body, Items.IRON_INGOT) == 10, "nothing dropped");
		end(g);
	}
}
