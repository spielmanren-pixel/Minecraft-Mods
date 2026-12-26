package dev.gravity.test;

import com.mojang.authlib.GameProfile;
import dev.gravity.FallGuard;
import dev.gravity.Gravity;
import dev.gravity.GravityBlock;
import dev.gravity.Mastery;
import dev.gravity.Net;
import dev.gravity.Singularity;
import dev.gravity.Stance;
import dev.gravity.Telekinesis;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class GravityGameTest {
	private static final int LEVEL_10 = 1600;

	private static void floor(final GameTestHelper helper) {
		for (int x = 0; x < 8; x++) {
			for (int z = 0; z < 8; z++) {
				helper.setBlock(x, 0, z, Blocks.BEDROCK);
			}
		}
	}

	/** Like the mock player that comes with the framework, which is stuck in creative mode. */
	private static ServerPlayer join(final GameTestHelper helper) {
		var server = helper.getLevel().getServer();
		var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "test-player"), false);
		ServerPlayer player = new ServerPlayer(server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(connection);
		server.getPlayerList().placeNewPlayer(connection, player, cookie);
		return player;
	}

	private static ServerPlayer player(final GameTestHelper helper, final double x, final double y, final double z, final int xp) {
		ServerPlayer player = join(helper);
		player.setGameMode(GameType.SURVIVAL);
		Vec3 pos = helper.absoluteVec(new Vec3(x, y, z));
		player.snapTo(pos.x, pos.y, pos.z, 0.0F, 0.0F);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Gravity.GAUNTLET));
		// Until this arrives the server treats the player as still loading and therefore invulnerable.
		player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
		player.getAbilities().invulnerable = false;
		if (xp > 0) {
			Mastery.add(player, xp);
		}

		return player;
	}

	private static void aim(final ServerPlayer player, final Vec3 at) {
		Vec3 d = at.subtract(player.getEyePosition());
		player.setYRot((float)Math.toDegrees(Math.atan2(-d.x, d.z)));
		player.setXRot((float)-Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
		player.yRotO = player.getYRot();
		player.xRotO = player.getXRot();
	}

	private static void grab(final ServerPlayer player, final Vec3 at) {
		aim(player, at);
		player.getMainHandItem().use(player.level(), player, InteractionHand.MAIN_HAND);
	}

	private static void press(final ServerPlayer player, final Net.Button button) {
		Telekinesis.of(player).press(player, button);
	}

	private static Zombie zombie(final GameTestHelper helper, final double x, final double z) {
		Zombie zombie = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, new Vec3(x, 1.0, z));
		zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
		return zombie;
	}

	private static Vec3 block(final GameTestHelper helper, final int x, final int y, final int z, final Block block) {
		helper.setBlock(x, y, z, block);
		return Vec3.atCenterOf(helper.absolutePos(new BlockPos(x, y, z)));
	}

	private static boolean hurt(final Zombie zombie) {
		return zombie.getHealth() < zombie.getMaxHealth();
	}

	/** Retires mock players so they cannot meddle with later tests. */
	private static void done(final GameTestHelper helper, final ServerPlayer... players) {
		for (ServerPlayer player : players) {
			player.level().getServer().getPlayerList().remove(player);
		}

		helper.succeed();
	}

	@GameTest
	public void dataLoads(final GameTestHelper helper) {
		var server = helper.getLevel().getServer();
		helper.assertTrue(server.getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE, Gravity.id("gravity_gauntlet"))).isPresent(), "missing recipe");
		for (String name : List.of("root", "throw", "caught", "bowling", "slam", "volley", "fastball", "surf", "tandem", "singularity", "master")) {
			helper.assertTrue(server.getAdvancements().get(Gravity.id(name)) != null, "missing advancement " + name);
		}

		ServerPlayer player = join(helper);
		helper.assertTrue(player.getInventory().contains(stack -> stack.is(Gravity.GAUNTLET)), "no gauntlet on first join");
		done(helper, player);
	}

	@GameTest(padding = 16, maxTicks = 100)
	public void thrownBlockHurtsThenLands(final GameTestHelper helper) {
		floor(helper);
		Vec3 stone = block(helper, 1, 1, 4, Blocks.STONE);
		Zombie zombie = zombie(helper, 4.5, 6.5);
		ServerPlayer player = player(helper, 4.5, 1.0, 1.5, 0);
		grab(player, stone);
		helper.assertBlockPresent(Blocks.AIR, new BlockPos(1, 1, 4));
		helper.assertTrue(Telekinesis.of(player).held().size() == 1, "did not pick the block up");
		helper.runAfterDelay(12, () -> {
			helper.assertTrue(Telekinesis.of(player).held().size() == 1, "dropped the block while holding it");
			aim(player, zombie.getEyePosition());
			press(player, Net.Button.THROW);
			helper.assertTrue(Telekinesis.of(player).held().isEmpty(), "still holding after the throw");
		});
		helper.runAfterDelay(20, () -> helper.assertTrue(hurt(zombie), "thrown block did not hurt the zombie"));
		helper.runAfterDelay(90, () -> {
			AABB area = new AABB(player.blockPosition()).inflate(40.0);
			helper.assertTrue(player.level().getEntitiesOfClass(GravityBlock.class, area).isEmpty(), "block never landed");
			long items = player.level().getEntitiesOfClass(ItemEntity.class, area, e -> e.getItem().is(Items.STONE)).size();
			long blocks = BlockPos.betweenClosedStream(area).filter(p -> player.level().getBlockState(p).is(Blocks.STONE)).count();
			helper.assertTrue(items + blocks >= 1, "the block vanished");
			done(helper, player);
		});
	}

	@GameTest(padding = 16)
	public void beginnersHaveLimits(final GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 4.5, 1.0, 0.5, 0);
		Telekinesis state = Telekinesis.of(player);
		grab(player, block(helper, 4, 2, 5, Blocks.OBSIDIAN));
		helper.assertTrue(state.held().isEmpty(), "obsidian should be too heavy");
		for (int x = 1; x < 6; x++) {
			grab(player, block(helper, x, 1, 5, Blocks.DIRT));
		}

		helper.assertTrue(state.held().size() == 3, "level 1 should hold 3 things, not " + state.held().size());
		press(player, Net.Button.STANCE);
		helper.assertTrue(state.stance() == Stance.ORBIT, "hammer should be locked");
		press(player, Net.Button.SURF);
		helper.assertTrue(!state.isSurfing(), "surfing should be locked");
		done(helper, player);
	}

	@GameTest(padding = 16)
	public void someBlocksStayPut(final GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 4.5, 1.0, 0.5, LEVEL_10);
		Telekinesis state = Telekinesis.of(player);
		grab(player, block(helper, 4, 2, 5, Blocks.BEDROCK));
		helper.assertTrue(state.held().isEmpty(), "lifted bedrock");
		grab(player, block(helper, 4, 2, 5, Blocks.CHEST));
		helper.assertTrue(state.held().isEmpty(), "lifted a chest");
		player.setGameMode(GameType.ADVENTURE);
		grab(player, block(helper, 4, 2, 5, Blocks.STONE));
		helper.assertTrue(state.held().isEmpty(), "lifted a block in adventure mode");
		player.setGameMode(GameType.SURVIVAL);
		grab(player, block(helper, 4, 2, 5, Blocks.OBSIDIAN));
		helper.assertTrue(state.held().size() == 1, "a master should lift obsidian");
		done(helper, player);
	}

	@GameTest(padding = 16, maxTicks = 60)
	public void leavingPutsEverythingDown(final GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 4.5, 1.0, 1.5, 0);
		var level = player.level();
		AABB area = new AABB(player.blockPosition()).inflate(8.0);
		grab(player, block(helper, 4, 1, 4, Blocks.STONE));
		helper.runAfterDelay(5, () -> level.getServer().getPlayerList().remove(player));
		helper.runAfterDelay(50, () -> {
			helper.assertTrue(level.getEntitiesOfClass(GravityBlock.class, area).isEmpty(), "block still floating");
			helper.assertTrue(
				BlockPos.betweenClosedStream(area).anyMatch(p -> level.getBlockState(p).is(Blocks.STONE)) || !level.getEntitiesOfClass(ItemEntity.class, area).isEmpty(),
				"the block vanished"
			);
			helper.succeed();
		});
	}

	@GameTest(padding = 24, maxTicks = 60)
	public void friendsCanPlayCatch(final GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 1.5, 1.0, 0.5, 0);
		ServerPlayer friend = player(helper, 1.5, 1.0, 7.5, 0);
		grab(player, block(helper, 4, 1, 2, Blocks.OAK_PLANKS));
		helper.runAfterDelay(6, () -> {
			aim(player, friend.getEyePosition().add(0.0, 1.5, 0.0));
			press(player, Net.Button.THROW);
		});
		helper.runAfterDelay(7, () -> {
			var flying = player.level().getEntitiesOfClass(GravityBlock.class, new AABB(player.blockPosition()).inflate(20.0), b -> b.mode() == GravityBlock.Mode.THROWN);
			helper.assertTrue(flying.size() == 1, "nothing in the air");
			grab(friend, flying.getFirst().center());
			helper.assertTrue(Telekinesis.of(friend).held().contains(flying.getFirst()), "friend missed the catch");
			helper.assertTrue(flying.getFirst().heat() == 1, "the catch did not heat the block up");
			done(helper, player, friend);
		});
	}

	@GameTest(padding = 20, maxTicks = 40)
	public void friendsCanCrouchOutOfIt(final GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 4.5, 1.0, 1.5, 0);
		ServerPlayer friend = player(helper, 4.5, 1.0, 5.5, 0);
		grab(player, friend.getBoundingBox().getCenter());
		helper.assertTrue(Telekinesis.of(player).held().contains(friend), "did not grab the friend");
		friend.setShiftKeyDown(true);
		helper.runAfterDelay(3, () -> {
			helper.assertTrue(Telekinesis.of(player).held().isEmpty(), "crouching did not break free");
			done(helper, player, friend);
		});
	}

	@GameTest(padding = 20, maxTicks = 40)
	public void thrownFriendsAreWeapons(final GameTestHelper helper) {
		floor(helper);
		Zombie zombie = zombie(helper, 4.5, 6.5);
		ServerPlayer player = player(helper, 4.5, 1.0, 0.5, 0);
		ServerPlayer friend = player(helper, 4.5, 1.0, 3.5, 0);
		grab(player, friend.getBoundingBox().getCenter());
		press(player, Net.Button.THROW);
		// Mock players have no client to move them, so stand in for it.
		friend.setPos(zombie.position().subtract(0.0, 0.0, 0.5));
		helper.runAfterDelay(3, () -> {
			helper.assertTrue(hurt(zombie), "zombie was not hurt by the flying friend");
			helper.assertTrue(friend.getHealth() == friend.getMaxHealth(), "friend was hurt");
			helper.assertTrue(FallGuard.isProtected(friend), "friend would take fall damage");
			done(helper, player, friend);
		});
	}

	@GameTest(padding = 24, maxTicks = 80)
	public void slimeBouncesToTheNextMob(final GameTestHelper helper) {
		floor(helper);
		Zombie first = zombie(helper, 2.5, 6.0);
		Zombie second = zombie(helper, 6.5, 5.0);
		ServerPlayer player = player(helper, 2.5, 1.0, 0.5, 0);
		grab(player, block(helper, 5, 1, 2, Blocks.SLIME_BLOCK));
		helper.runAfterDelay(6, () -> {
			aim(player, first.getBoundingBox().getCenter());
			press(player, Net.Button.THROW);
		});
		helper.runAfterDelay(40, () -> {
			helper.assertTrue(hurt(first), "missed the first zombie");
			helper.assertTrue(hurt(second), "slime did not ricochet");
			done(helper, player);
		});
	}

	@GameTest(padding = 24, maxTicks = 60)
	public void iceFreezesAndHoneySticks(final GameTestHelper helper) {
		floor(helper);
		Zombie zombie = zombie(helper, 4.5, 6.0);
		ServerPlayer player = player(helper, 4.5, 1.0, 0.5, 0);
		grab(player, block(helper, 6, 1, 2, Blocks.PACKED_ICE));
		helper.runAfterDelay(6, () -> {
			aim(player, zombie.getBoundingBox().getCenter());
			press(player, Net.Button.THROW);
		});
		helper.runAfterDelay(14, () -> {
			helper.assertTrue(zombie.hasEffect(MobEffects.SLOWNESS), "ice did not slow the zombie");
			done(helper, player);
		});
	}

	@GameTest(padding = 24, maxTicks = 40)
	public void hammerSlamsTheGround(final GameTestHelper helper) {
		floor(helper);
		Zombie zombie = zombie(helper, 4.5, 4.5);
		ServerPlayer player = player(helper, 4.5, 1.0, 1.5, LEVEL_10);
		grab(player, block(helper, 7, 1, 1, Blocks.STONE));
		press(player, Net.Button.STANCE);
		helper.assertTrue(Telekinesis.of(player).stance() == Stance.HAMMER, "no hammer");
		player.setXRot(-70.0F);
		player.setYRot(0.0F);
		helper.runAfterDelay(10, () -> {
			helper.assertTrue(!hurt(zombie), "hurt without a swing");
			player.setXRot(40.0F);
		});
		helper.runAfterDelay(16, () -> {
			helper.assertTrue(hurt(zombie), "the slam did nothing");
			done(helper, player);
		});
	}

	@GameTest(padding = 24, maxTicks = 40)
	public void wallTurnsArrowsAround(final GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 4.5, 1.0, 0.5, LEVEL_10);
		grab(player, block(helper, 7, 1, 1, Blocks.STONE));
		press(player, Net.Button.STANCE);
		press(player, Net.Button.STANCE);
		helper.assertTrue(Telekinesis.of(player).stance() == Stance.WALL, "no wall");
		player.setXRot(0.0F);
		player.setYRot(0.0F);
		helper.runAfterDelay(8, () -> {
			Arrow arrow = helper.spawn(EntityTypes.ARROW, new Vec3(4.5, 2.6, 7.5));
			arrow.setDeltaMovement(0.0, 0.05, -1.5);
			helper.runAfterDelay(4, () -> {
				helper.assertTrue(arrow.getOwner() == player, "the wall never touched the arrow");
				helper.assertTrue(arrow.getZ() > player.getZ() + 2.0, "the arrow kept coming");
				helper.assertTrue(player.getHealth() == player.getMaxHealth(), "the arrow got through");
				arrow.discard();
				done(helper, player);
			});
		});
	}

	@GameTest(padding = 24, maxTicks = 40)
	public void orbitCatchesArrows(final GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 4.5, 1.0, 0.5, 0);
		grab(player, block(helper, 7, 1, 1, Blocks.STONE));
		helper.runAfterDelay(5, () -> {
			Arrow arrow = helper.spawn(EntityTypes.ARROW, new Vec3(4.5, 2.6, 7.5));
			arrow.setDeltaMovement(0.0, 0.05, -1.5);
			helper.runAfterDelay(6, () -> {
				helper.assertTrue(Telekinesis.of(player).held().contains(arrow), "did not catch the arrow");
				helper.assertTrue(player.getHealth() == player.getMaxHealth(), "the arrow got through");
				done(helper, player);
			});
		});
	}

	@GameTest(padding = 32, maxTicks = 60)
	public void surfingGoesWhereYouLook(final GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 4.5, 1.0, 1.5, LEVEL_10);
		grab(player, block(helper, 7, 1, 1, Blocks.STONE));
		press(player, Net.Button.SURF);
		helper.assertTrue(player.getVehicle() instanceof GravityBlock, "not riding");
		player.setXRot(-30.0F);
		player.setYRot(0.0F);
		player.setLastClientInput(new Input(true, false, false, false, false, false, false));
		var board = player.getVehicle();
		Vec3 start = board.position();
		helper.runAfterDelay(20, () -> {
			Vec3 moved = board.position().subtract(start);
			helper.assertTrue(moved.z > 5.0 && moved.y > 2.0, "only moved " + moved);
			helper.assertTrue(Telekinesis.of(player).energy() < 200.0F, "surfing should cost energy");
			player.setLastClientInput(new Input(true, false, false, false, true, false, false));
		});
		helper.runAfterDelay(24, () -> {
			helper.assertTrue(!player.isPassenger(), "jump did not leave the board");
			helper.assertTrue(FallGuard.isProtected(player), "leaping off would hurt");
			done(helper, player);
		});
	}

	@GameTest(padding = 40, maxTicks = 170)
	public void singularityPullsThenBlasts(final GameTestHelper helper) {
		for (int x = 0; x < 8; x++) {
			for (int z = 0; z < 8; z++) {
				helper.setBlock(x, 0, z, Blocks.DIRT);
			}
		}

		Zombie zombie = helper.spawn(EntityTypes.ZOMBIE, new Vec3(6.5, 1.0, 6.5));
		ServerPlayer player = player(helper, 4.5, 1.0, 0.5, LEVEL_10);
		press(player, Net.Button.SINGULARITY);
		var level = player.level();
		AABB area = new AABB(player.blockPosition()).inflate(40.0);
		helper.assertTrue(level.getEntitiesOfClass(Singularity.class, area).isEmpty(), "opened without a charge");
		player.setGameMode(GameType.CREATIVE);
		helper.runAfterDelay(2, () -> {
			aim(player, helper.absoluteVec(new Vec3(4.5, 1.0, 6.5)));
			press(player, Net.Button.SINGULARITY);
			helper.assertTrue(level.getEntitiesOfClass(Singularity.class, area).size() == 1, "nothing opened");
		});
		helper.runAfterDelay(70, () -> helper.assertTrue(
			level.getEntitiesOfClass(GravityBlock.class, area, b -> b.mode() == GravityBlock.Mode.DEBRIS).size() > 5, "it did not tear up the ground"
		));
		helper.runAfterDelay(160, () -> {
			helper.assertTrue(!zombie.isAlive() || hurt(zombie), "the zombie got away unharmed");
			helper.assertTrue(level.getEntitiesOfClass(Singularity.class, area).isEmpty(), "it never closed");
			helper.assertTrue(level.getEntitiesOfClass(GravityBlock.class, area, b -> b.mode() != GravityBlock.Mode.THROWN).isEmpty(), "debris left hanging");
			done(helper, player);
		});
	}
}
