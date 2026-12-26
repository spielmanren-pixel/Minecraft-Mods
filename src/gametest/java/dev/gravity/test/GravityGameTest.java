package dev.gravity.test;

import com.mojang.authlib.GameProfile;
import dev.gravity.BlockPowers;
import dev.gravity.Combat;
import dev.gravity.Fair;
import dev.gravity.FallGuard;
import dev.gravity.Gravity;
import dev.gravity.GravityBlock;
import dev.gravity.Mastery;
import dev.gravity.MobPowers;
import dev.gravity.Moves;
import dev.gravity.Net;
import dev.gravity.Power;
import dev.gravity.Singularity;
import dev.gravity.Stance;
import dev.gravity.Telekinesis;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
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
import org.slf4j.LoggerFactory;

@SuppressWarnings("unchecked")
public class GravityGameTest {
	/** Names matter: teams go by name. */
	private static final AtomicInteger PLAYERS = new AtomicInteger();
	private static final int LEVEL_10 = 2200;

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
		var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "p" + PLAYERS.incrementAndGet()), false);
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
		for (String name : List.of("root", "throw", "caught", "bowling", "slam", "volley", "fastball", "surf", "tandem", "singularity", "zip", "meteor", "style", "master")) {
			helper.assertTrue(server.getAdvancements().get(Gravity.id(name)) != null, "missing advancement " + name);
		}

		ServerPlayer player = join(helper);
		helper.assertTrue(!player.getInventory().contains(stack -> stack.is(Gravity.GAUNTLET)), "gauntlets are for crafting, not for free");
		helper.assertTrue(player.getRecipeBook().contains(ResourceKey.create(Registries.RECIPE, Gravity.id("gravity_gauntlet"))), "the recipe book does not show how");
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
		for (int x = 1; x < 7; x++) {
			grab(player, block(helper, x, 1, 5, Blocks.DIRT));
		}

		helper.assertTrue(state.held().size() == 4, "level 1 should hold 4 things, not " + state.held().size());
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
		team(helper, player, friend);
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
		player.setXRot(-20.0F);
		player.setYRot(0.0F);
		press(player, Net.Button.SURF);
		helper.assertTrue(player.getVehicle() instanceof GravityBlock, "not riding");
		player.setLastClientInput(new Input(true, false, false, false, false, false, false));
		var board = player.getVehicle();
		Vec3 start = board.position();
		helper.runAfterDelay(20, () -> {
			Vec3 moved = board.position().subtract(start);
			helper.assertTrue(moved.z > 5.0 && moved.y > 1.0, "only moved " + moved);
			helper.assertTrue(Telekinesis.of(player).energy() < 200.0F, "surfing should cost energy");
			player.setLastClientInput(new Input(true, false, false, false, true, false, false));
		});
		helper.runAfterDelay(24, () -> {
			helper.assertTrue(!player.isPassenger(), "jump did not leave the board");
			helper.assertTrue(FallGuard.isProtected(player), "leaping off would hurt");
			done(helper, player);
		});
	}

	@GameTest(padding = 48, maxTicks = 300)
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
		helper.runAfterDelay(250, () -> {
			helper.assertTrue(helper.getBlockState(new BlockPos(4, 0, 6)).isAir(), "no crater");
			helper.assertTrue(!zombie.isAlive() || hurt(zombie), "the zombie got away unharmed");
			helper.assertTrue(level.getEntitiesOfClass(Singularity.class, area).isEmpty(), "it never closed");
			helper.assertTrue(level.getEntitiesOfClass(GravityBlock.class, area, b -> b.mode() != GravityBlock.Mode.THROWN).isEmpty(), "debris left hanging");
			done(helper, player);
		});
	}

	/** Same team, no friendly fire. */
	private static void team(final GameTestHelper helper, final ServerPlayer... players) {
		var scoreboard = helper.getLevel().getScoreboard();
		var team = scoreboard.addPlayerTeam(UUID.randomUUID().toString().substring(0, 12));
		team.setAllowFriendlyFire(false);
		for (ServerPlayer player : players) {
			scoreboard.addPlayerToTeam(player.getScoreboardName(), team);
		}
	}

	private static Object field(final Class<?> owner, final String name) {
		try {
			var field = owner.getDeclaredField(name);
			field.setAccessible(true);
			return field.get(null);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	/** Every rule has to match something real, and enough of the game has to be covered by one. */
	@GameTest
	public void powersCoverTheGame(final GameTestHelper helper) {
		int own = 0;
		int liftable = 0;
		Set<String> plain = new TreeSet<>();
		var patterns = new ArrayList<>(((Map<Pattern, Power>)field(BlockPowers.class, "RULES")).keySet());
		Set<Pattern> used = new HashSet<>();
		Pattern dyed = (Pattern)field(BlockPowers.class, "DYED");
		for (Block block : BuiltInRegistries.BLOCK) {
			String name = BuiltInRegistries.BLOCK.getKey(block).getPath();
			helper.assertTrue(BlockPowers.of(block.defaultBlockState()).damage() > 0.0F, name + " does nothing");
			if (!block.defaultBlockState().isCollisionShapeFullBlock(helper.getLevel(), BlockPos.ZERO) || block.defaultDestroyTime() < 0.0F || block.defaultBlockState().hasBlockEntity()) {
				patterns.stream().filter(p -> p.matcher(name).matches()).findFirst().ifPresent(used::add);
				continue;
			}

			liftable++;
			var rule = patterns.stream().filter(p -> p.matcher(name).matches()).findFirst();
			rule.ifPresent(used::add);
			if (rule.isPresent() || dyed.matcher(name).matches()) {
				own++;
			} else {
				plain.add(name);
			}
		}

		var unused = patterns.stream().filter(p -> !used.contains(p)).toList();
		LoggerFactory.getLogger("gravity-test").info("[gravity] block rules {}, full blocks {} of {} covered, by weight: {}", patterns.size(), own, liftable, plain);
		helper.assertTrue(unused.isEmpty(), "rules that match nothing: " + unused);
		helper.assertTrue(own > liftable * 0.95, "too many blocks without a power: " + plain);

		Map<String, Power> mobs = (Map<String, Power>)field(MobPowers.class, "ALL");
		Set<String> missing = new TreeSet<>();
		for (String name : mobs.keySet()) {
			helper.assertTrue(BuiltInRegistries.ENTITY_TYPE.containsKey(Identifier.withDefaultNamespace(name)), "no such mob: " + name);
		}

		for (var type : BuiltInRegistries.ENTITY_TYPE) {
			if (type.getCategory() != MobCategory.MISC && !mobs.containsKey(BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath())) {
				missing.add(BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath());
			}
		}

		LoggerFactory.getLogger("gravity-test").info("[gravity] mobs {}, distinct {}, by size: {}", mobs.size(), new HashSet<>(mobs.values().stream().map(System::identityHashCode).toList()).size(), missing);
		helper.assertTrue(missing.size() < 8, "mobs without a power: " + missing);
		helper.succeed();
	}

	/** Fires every single power once, high in the air where explosions have nothing to break. */
	@GameTest(padding = 32, maxTicks = 60)
	public void everyPowerWorks(final GameTestHelper helper) {
		ServerPlayer player = player(helper, 4.5, 30.0, 0.5, 0);
		player.setNoGravity(true);
		ServerPlayer rival = player(helper, 4.5, 30.0, 6.5, 0);
		var level = player.level();
		List<Power> all = new ArrayList<>(((Map<Pattern, Power>)field(BlockPowers.class, "RULES")).values());
		all.addAll(((Map<String, Power>)field(MobPowers.class, "ALL")).values());
		for (String dye : List.of("white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black")) {
			for (String kind : List.of("wool", "concrete", "concrete_powder", "terracotta", "glazed_terracotta", "stained_glass")) {
				all.add(BlockPowers.of(BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(dye + "_" + kind)).defaultBlockState()));
			}
		}

		Vec3 at = helper.absoluteVec(new Vec3(4.5, 31.0, 6.5));
		for (Power power : all) {
			Zombie zombie = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, new Vec3(4.5, 30.0, 6.5));
			zombie.setHealth(20.0F);
			rival.setHealth(20.0F);
			for (LivingEntity victim : List.of(zombie, rival)) {
				GravityBlock missile = new GravityBlock(Gravity.BLOCK, level);
				missile.setPos(at);
				level.addFreshEntity(missile);
				power.hit().apply(new Power.Impact(level, player, missile, at, victim, power.damage(), new Vec3(0.0, 0.0, 2.0), power.color()));
				power.burst().apply(new Power.Impact(level, player, missile, at, null, power.damage(), new Vec3(0.0, 0.0, 2.0), power.color()));
				missile.discard();
			}

			zombie.discard();
		}

		helper.assertTrue(rival.getHealth() >= 20.0F - Fair.MAX_BURST - 0.01F, "the damage cap leaks: " + rival.getHealth());
		done(helper, player, rival);
	}

	@GameTest(padding = 24, maxTicks = 60)
	public void throwsCurveIntoTheirTarget(final GameTestHelper helper) {
		floor(helper);
		Zombie zombie = zombie(helper, 4.5, 7.5);
		ServerPlayer player = player(helper, 4.5, 1.0, 0.5, 0);
		grab(player, block(helper, 6, 1, 2, Blocks.STONE));
		helper.runAfterDelay(8, () -> {
			// Close to the zombie, but not on it.
			aim(player, zombie.getBoundingBox().getCenter().add(0.75, 0.0, 0.0));
			press(player, Net.Button.THROW);
		});
		helper.runAfterDelay(20, () -> {
			helper.assertTrue(hurt(zombie), "the throw sailed past");
			done(helper, player);
		});
	}

	@GameTest(padding = 24, maxTicks = 60)
	public void aVolleyPicksDifferentTargets(final GameTestHelper helper) {
		floor(helper);
		Zombie left = zombie(helper, 2.0, 7.0);
		Zombie right = zombie(helper, 7.0, 7.0);
		ServerPlayer player = player(helper, 4.5, 1.0, 3.0, 0);
		grab(player, block(helper, 3, 1, 6, Blocks.STONE));
		grab(player, block(helper, 6, 1, 6, Blocks.STONE));
		helper.runAfterDelay(10, () -> {
			aim(player, helper.absoluteVec(new Vec3(4.5, 2.0, 7.0)));
			press(player, Net.Button.THROW_ALL);
		});
		helper.runAfterDelay(30, () -> {
			helper.assertTrue(hurt(left) && hurt(right), "both should be hit: " + hurt(left) + " " + hurt(right));
			done(helper, player);
		});
	}

	@GameTest(padding = 24, maxTicks = 40)
	public void zippingAtAMobKicksIt(final GameTestHelper helper) {
		floor(helper);
		Zombie zombie = zombie(helper, 4.5, 7.5);
		ServerPlayer player = player(helper, 4.5, 1.0, 0.5, 0);
		aim(player, zombie.getBoundingBox().getCenter());
		press(player, Net.Button.ZIP);
		helper.assertTrue(Telekinesis.of(player).moves().isZipping() && player.hasAttached(Moves.ZIP_TO), "not zipping");
		helper.assertTrue(player.getDeltaMovement().z > 0.5, "not moving");
		// Mock players have no client to move them, so stand in for it.
		player.setPos(zombie.position().subtract(0.0, 0.0, 1.5));
		helper.runAfterDelay(3, () -> {
			helper.assertTrue(hurt(zombie), "no kick");
			helper.assertTrue(!Telekinesis.of(player).moves().isZipping() && !player.hasAttached(Moves.ZIP_TO), "still zipping");
			helper.assertTrue(Telekinesis.of(player).style().percent() > 0, "a flying kick deserves some style");
			done(helper, player);
		});
	}

	@GameTest(padding = 24, maxTicks = 60)
	public void meteorsHitHard(final GameTestHelper helper) {
		floor(helper);
		Zombie zombie = zombie(helper, 5.5, 4.5);
		ServerPlayer player = player(helper, 4.5, 14.0, 4.5, 0);
		player.setOnGround(false);
		player.setXRot(90.0F);
		press(player, Net.Button.DIVE);
		helper.assertTrue(Telekinesis.of(player).moves().isMeteor(), "did not dive");
		Vec3 ground = helper.absoluteVec(new Vec3(4.5, 1.0, 4.5));
		helper.runAfterDelay(5, () -> {
			player.setPos(ground);
			player.setOnGround(true);
		});
		helper.runAfterDelay(9, () -> {
			helper.assertTrue(hurt(zombie) || !zombie.isAlive(), "no impact");
			helper.assertTrue(player.getHealth() == player.getMaxHealth(), "it hurt the wrong one");
			done(helper, player);
		});
	}

	@GameTest(padding = 32, maxTicks = 60)
	public void slamWavesHitTheGroundedAndMissTheJumpers(final GameTestHelper helper) {
		floor(helper);
		Zombie standing = zombie(helper, 1.5, 6.5);
		Zombie jumping = zombie(helper, 6.5, 1.5);
		jumping.setNoGravity(true);
		jumping.setPos(jumping.position().add(0.0, 1.3, 0.0));
		ServerPlayer player = player(helper, 1.5, 14.0, 1.5, 0);
		player.setOnGround(false);
		player.setXRot(90.0F);
		press(player, Net.Button.DIVE);
		Vec3 ground = helper.absoluteVec(new Vec3(1.5, 1.0, 1.5));
		helper.runAfterDelay(5, () -> {
			player.setPos(ground);
			player.setOnGround(true);
		});
		helper.runAfterDelay(35, () -> {
			helper.assertTrue(hurt(standing) || !standing.isAlive(), "the wave did nothing");
			helper.assertTrue(!hurt(jumping), "the wave hit someone in the air");
			done(helper, player);
		});
	}

	/** Looking down while getting on must not grind it to a halt. */
	@GameTest(padding = 48, maxTicks = 80)
	public void boardsPullAwayFromTheGround(final GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 4.5, 1.0, 0.5, LEVEL_10);
		grab(player, block(helper, 7, 1, 1, Blocks.STONE));
		player.setYRot(0.0F);
		player.setXRot(20.0F);
		press(player, Net.Button.SURF);
		player.setLastClientInput(new Input(false, false, false, false, false, false, false));
		var board = player.getVehicle();
		Vec3 start = board.position();
		helper.runAfterDelay(6, () -> {
			player.setXRot(-12.0F);
			player.setLastClientInput(new Input(true, false, false, false, false, false, false));
		});
		helper.runAfterDelay(20, () -> {
			helper.assertTrue(board.getZ() - start.z > 5.0, "ground to a halt after " + (board.getZ() - start.z));
			done(helper, player);
		});
	}

	@GameTest(padding = 48, maxTicks = 80)
	public void boardsRideOverLedges(final GameTestHelper helper) {
		floor(helper);
		for (int x = 0; x < 8; x++) {
			helper.setBlock(x, 1, 5, Blocks.STONE);
		}

		ServerPlayer player = player(helper, 4.5, 1.0, 0.5, LEVEL_10);
		grab(player, block(helper, 7, 1, 1, Blocks.STONE));
		player.setYRot(0.0F);
		player.setXRot(0.0F);
		press(player, Net.Button.SURF);
		player.setLastClientInput(new Input(true, false, false, false, false, false, false));
		var board = player.getVehicle();
		helper.runAfterDelay(25, () -> {
			double z = board.getZ() - helper.absoluteVec(Vec3.ZERO).z;
			helper.assertTrue(z > 6.0, "stuck at the ledge at " + z);
			done(helper, player);
		});
	}

	/** Boards are heavy: they can trade speed for height, but not climb forever. */
	@GameTest(padding = 48, maxTicks = 140)
	public void boardsCannotClimbForever(final GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 4.5, 1.0, 1.5, LEVEL_10);
		grab(player, block(helper, 7, 1, 1, Blocks.STONE));
		player.setXRot(-75.0F);
		press(player, Net.Button.SURF);
		player.setLastClientInput(new Input(true, false, false, false, false, false, false));
		var board = player.getVehicle();
		double start = board.getY();
		helper.runAfterDelay(100, () -> {
			helper.assertTrue(board.getY() - start < 16.0, "climbed " + (board.getY() - start));
			done(helper, player);
		});
	}

	@GameTest(padding = 24, maxTicks = 40)
	public void lettingGoPullsOutOfADive(final GameTestHelper helper) {
		ServerPlayer player = player(helper, 4.5, 14.0, 4.5, 0);
		player.setOnGround(false);
		player.setXRot(90.0F);
		press(player, Net.Button.DIVE);
		helper.assertTrue(player.hasAttached(Moves.DIVING), "did not dive");
		press(player, Net.Button.DIVE_END);
		helper.assertTrue(!Telekinesis.of(player).moves().isMeteor() && !player.hasAttached(Moves.DIVING), "still diving");
		done(helper, player);
	}

	/** The client sees the ground a moment before the server does, and lets go then. */
	@GameTest(padding = 24, maxTicks = 40)
	public void divesCannotBeCalledOffAtTheGround(final GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 4.5, 14.0, 4.5, 0);
		player.setOnGround(false);
		player.setXRot(90.0F);
		press(player, Net.Button.DIVE);
		player.setPos(helper.absoluteVec(new Vec3(4.5, 2.0, 4.5)));
		press(player, Net.Button.DIVE_END);
		helper.assertTrue(Telekinesis.of(player).moves().isMeteor(), "called off at the last moment");
		done(helper, player);
	}

	@GameTest(padding = 24, maxTicks = 60)
	public void flyingThroughSomeoneSmashesThem(final GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 4.5, 14.0, 4.5, 0);
		Zombie zombie = zombie(helper, 4.5, 5.5);
		helper.setBlock(4, 20, 8, Blocks.STONE);
		aim(player, helper.absoluteVec(new Vec3(4.5, 20.5, 8.5)));
		press(player, Net.Button.ZIP_CHARGE);
		helper.runAfterDelay(20, () -> {
			press(player, Net.Button.ZIP);
			helper.assertTrue(Telekinesis.of(player).moves().isZipping(), "not zipping");
			player.setPos(helper.absoluteVec(new Vec3(4.5, 1.0, 5.0)));
		});
		helper.runAfterDelay(23, () -> {
			helper.assertTrue(hurt(zombie), "flew straight through");
			helper.assertTrue(Telekinesis.of(player).moves().isZipping(), "should keep going");
			done(helper, player);
		});
	}

	@GameTest(padding = 24, maxTicks = 80)
	public void holdingZipWindsItUp(final GameTestHelper helper) {
		helper.assertTrue(Moves.reach(0) == 48.0 && Moves.reach(30) > 150.0 && Moves.reach(125) == 500.0, "wrong distances");
		ServerPlayer player = player(helper, 4.5, 14.0, 4.5, 0);
		player.setXRot(-80.0F);
		press(player, Net.Button.ZIP_CHARGE);
		helper.assertTrue(player.hasAttached(Moves.CHARGING), "not winding up");
		helper.runAfterDelay(30, () -> {
			press(player, Net.Button.ZIP);
			helper.assertTrue(!player.hasAttached(Moves.CHARGING), "still winding up");
			helper.assertTrue(!Telekinesis.of(player).moves().isZipping() && player.getDeltaMovement().y < 0.5, "zipped to thin air");
			helper.assertTrue(Telekinesis.of(player).energy() == 200.0F, "paid for nothing");
			done(helper, player);
		});
	}

	/** Opened at the sky, it still comes down on something to eat. */
	@GameTest(padding = 48, maxTicks = 220)
	public void aBlackHoleAimedAtTheSkyStillDigs(final GameTestHelper helper) {
		slab(helper, Blocks.STONE);
		ServerPlayer player = player(helper, 4.5, 30.0, 4.5, Mastery.SINGULARITY);
		player.setYRot(0.0F);
		player.setXRot(0.0F);
		player.setGameMode(GameType.CREATIVE);
		press(player, Net.Button.SINGULARITY);
		helper.runAfterDelay(175, () -> {
			int left = leftOver(helper, Blocks.STONE);
			helper.assertTrue(left < SLAB - 300, "only dug " + (SLAB - left));
			done(helper, player);
		});
	}

	/** Water and tall plants go the same way as everything else. */
	@GameTest(padding = 48, maxTicks = 220)
	public void aBlackHoleDrinksWater(final GameTestHelper helper) {
		slab(helper, Blocks.WATER);
		ServerPlayer player = player(helper, 4.5, 7.0, 4.5, Mastery.SINGULARITY);
		aim(player, helper.absoluteVec(new Vec3(4.5, 5.9, 12.5)));
		player.setGameMode(GameType.CREATIVE);
		press(player, Net.Button.SINGULARITY);
		helper.runAfterDelay(155, () -> {
			int left = leftOver(helper, Blocks.WATER);
			helper.assertTrue(left < SLAB - 300, "only drank " + (SLAB - left));
			done(helper, player);
		});
	}

	private static final int SLAB = 31 * 5 * 51;

	private static void slab(final GameTestHelper helper, final net.minecraft.world.level.block.Block block) {
		// The arena has an invisible lid.
		for (BlockPos pos : BlockPos.betweenClosed(-11, 6, -11, 19, 29, 39)) {
			BlockPos at = helper.absolutePos(pos);
			if (!helper.getLevel().getBlockState(at).isAir()) {
				helper.getLevel().setBlock(at, Blocks.AIR.defaultBlockState(), 2 | 16);
			}
		}

		for (BlockPos pos : BlockPos.betweenClosed(-11, 1, -11, 19, 5, 39)) {
			helper.getLevel().setBlock(helper.absolutePos(pos), block.defaultBlockState(), 2 | 16);
		}
	}

	private static int leftOver(final GameTestHelper helper, final net.minecraft.world.level.block.Block block) {
		int left = 0;
		for (BlockPos pos : BlockPos.betweenClosed(-11, 1, -11, 19, 5, 39)) {
			BlockPos at = helper.absolutePos(pos);
			left += helper.getLevel().getBlockState(at).is(block) ? 1 : 0;
			helper.getLevel().setBlock(at, Blocks.AIR.defaultBlockState(), 2 | 16);
		}

		return left;
	}

	@GameTest(padding = 24, maxTicks = 40)
	public void aZipLetsGoWhenItsBlockIsGone(final GameTestHelper helper) {
		ServerPlayer player = player(helper, 4.5, 14.0, 4.5, 0);
		helper.setBlock(4, 26, 8, Blocks.STONE);
		aim(player, helper.absoluteVec(new Vec3(4.5, 26.5, 8.5)));
		press(player, Net.Button.ZIP);
		helper.assertTrue(Telekinesis.of(player).moves().isZipping(), "not zipping");
		helper.setBlock(4, 26, 8, Blocks.AIR);
		helper.runAfterDelay(2, () -> {
			helper.assertTrue(!Telekinesis.of(player).moves().isZipping(), "hanging on to thin air");
			done(helper, player);
		});
	}

	/** Pressed a moment before it is ready, a push goes off as soon as it is. */
	@GameTest(padding = 24, maxTicks = 40)
	public void pressingEarlyStillCounts(final GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 4.5, 1.0, 1.5, 0);
		player.setXRot(0.0F);
		press(player, Net.Button.THROW);
		float once = Telekinesis.of(player).energy();
		helper.assertTrue(once == 160.0F, "a push should cost one cell, not " + (200.0F - once));
		helper.runAfterDelay(6, () -> {
			press(player, Net.Button.THROW);
			helper.assertTrue(Telekinesis.of(player).energy() >= once, "too soon");
		});
		helper.runAfterDelay(13, () -> {
			helper.assertTrue(Telekinesis.of(player).energy() < once, "the second push was forgotten");
			done(helper, player);
		});
	}

	@GameTest(padding = 24, maxTicks = 40)
	public void tapsSwingFromThingsOverhead(final GameTestHelper helper) {
		floor(helper);
		helper.setBlock(4, 7, 4, Blocks.STONE);
		ServerPlayer player = player(helper, 4.5, 1.0, 0.5, 0);
		player.setOnGround(false);
		aim(player, helper.absoluteVec(new Vec3(4.5, 7.5, 4.5)));
		press(player, Net.Button.ZIP);
		helper.assertTrue(Telekinesis.of(player).moves().isSwinging(), "should swing past the block overhead");
		float energy = Telekinesis.of(player).energy();
		press(player, Net.Button.ZIP);
		helper.assertTrue(energy - Telekinesis.of(player).energy() < Moves.ZIP_COST, "swinging on should be cheap");
		done(helper, player);
	}

	@GameTest(padding = 24, maxTicks = 120)
	public void opponentsCanStruggleFree(final GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 4.5, 1.0, 1.5, 0);
		ServerPlayer rival = player(helper, 4.5, 1.0, 5.5, 0);
		grab(player, rival.getBoundingBox().getCenter());
		Supplier<List<Entity>> held = () -> Telekinesis.of(player).held();
		helper.assertTrue(held.get().contains(rival), "did not grab the rival");
		for (int tap = 0; tap < 3; tap++) {
			boolean last = tap == 2;
			helper.runAfterDelay(4 + tap * 4, () -> {
				helper.assertTrue(held.get().contains(rival), "free too soon");
				rival.setShiftKeyDown(true);
			});
			helper.runAfterDelay(6 + tap * 4, () -> {
				rival.setShiftKeyDown(false);
				helper.assertTrue(held.get().contains(rival) != last, last ? "three taps should do it" : "one tap should not");
			});
		}

		helper.runAfterDelay(20, () -> {
			grab(player, rival.getBoundingBox().getCenter());
			helper.assertTrue(held.get().isEmpty(), "grabbed again right away");
		});
		helper.runAfterDelay(116, () -> {
			grab(player, rival.getBoundingBox().getCenter());
			helper.assertTrue(held.get().contains(rival), "immune forever");
			done(helper, player, rival);
		});
	}

	@GameTest(padding = 24, maxTicks = 100)
	public void nobodyIsHeldForLong(final GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 4.5, 1.0, 1.5, 0);
		ServerPlayer rival = player(helper, 4.5, 1.0, 5.5, 0);
		grab(player, rival.getBoundingBox().getCenter());
		helper.runAfterDelay(50, () -> helper.assertTrue(Telekinesis.of(player).held().contains(rival), "let go too soon"));
		helper.runAfterDelay(70, () -> {
			helper.assertTrue(Telekinesis.of(player).held().isEmpty(), "held for more than three seconds");
			done(helper, player, rival);
		});
	}

	@GameTest(padding = 24, maxTicks = 40)
	public void aHeldGauntletPlayerCanBlastFree(final GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 4.5, 1.0, 1.5, 0);
		ServerPlayer rival = player(helper, 4.5, 1.0, 5.5, 0);
		grab(player, rival.getBoundingBox().getCenter());
		helper.runAfterDelay(4, () -> {
			press(rival, Net.Button.THROW);
			helper.assertTrue(Telekinesis.of(player).held().isEmpty(), "still held");
			helper.assertTrue(player.getHealth() < player.getMaxHealth(), "the holder should feel that");
			done(helper, player, rival);
		});
	}

	@GameTest(padding = 24, maxTicks = 40)
	public void aTimedPulseSendsThrowsBack(final GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 4.5, 1.0, 0.5, 0);
		ServerPlayer rival = player(helper, 4.5, 1.0, 7.5, 0);
		var level = player.level();
		GravityBlock block = GravityBlock.lift(level, helper.absolutePos(new BlockPos(1, 1, 1)), Blocks.STONE.defaultBlockState());
		block.setCenter(helper.absoluteVec(new Vec3(4.5, 2.4, 4.0)));
		block.launch(player, new Vec3(0.0, 0.0, 0.6));
		aim(rival, player.getEyePosition());
		press(rival, Net.Button.THROW);
		helper.assertTrue(block.getDeltaMovement().z < -1.0, "not sent back: " + block.getDeltaMovement());
		helper.runAfterDelay(8, () -> {
			helper.assertTrue(player.getHealth() < player.getMaxHealth(), "it missed the thrower");
			helper.assertTrue(rival.getHealth() == rival.getMaxHealth(), "the parry hurt");
			done(helper, player, rival);
		});
	}

	@GameTest(padding = 24, maxTicks = 60)
	public void damageToPlayersIsCapped(final GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 4.5, 1.0, 0.5, LEVEL_10);
		ServerPlayer rival = player(helper, 4.5, 1.0, 5.5, 0);
		rival.setNoGravity(true);
		Combat.strike(player, rival, 100.0F, Vec3.ZERO);
		helper.assertTrue(rival.getHealth() == 20.0F - Fair.MAX_HIT, "one hit took " + (20.0F - rival.getHealth()));
		for (int i = 0; i < 5; i++) {
			Combat.strike(player, rival, 100.0F, Vec3.ZERO);
		}

		helper.assertTrue(rival.getHealth() == 20.0F - Fair.MAX_BURST, "a flurry took " + (20.0F - rival.getHealth()));
		done(helper, player, rival);
	}

	/** Turning a run into a zip must not cost speed, whichever way the run was going. */
	@GameTest(padding = 24, maxTicks = 40)
	public void zipsKeepTheSpeedYouHad(final GameTestHelper helper) {
		ServerPlayer player = player(helper, 4.5, 10.0, 0.5, 0);
		helper.setBlock(4, 7, 7, Blocks.STONE);
		player.setOnGround(false);
		player.setKnownMovement(new Vec3(2.6, 0.0, 0.0));
		aim(player, helper.absoluteVec(new Vec3(4.5, 7.5, 7.5)));
		press(player, Net.Button.ZIP);
		helper.assertTrue(Telekinesis.of(player).moves().isZipping(), "not zipping");
		Vec3 moving = player.getDeltaMovement();
		helper.assertTrue(moving.length() > 2.5 && Math.abs(moving.x) < 0.2, "went from 2.6 to " + moving);
		done(helper, player);
	}

	@GameTest(padding = 24, maxTicks = 60)
	public void crouchingTurnsASlamIntoSpeed(final GameTestHelper helper) {
		floor(helper);
		Zombie zombie = zombie(helper, 5.5, 4.5);
		ServerPlayer player = player(helper, 4.5, 14.0, 4.5, 0);
		player.setOnGround(false);
		player.setXRot(90.0F);
		press(player, Net.Button.DIVE);
		helper.runAfterDelay(5, () -> {
			player.setPos(helper.absoluteVec(new Vec3(4.5, 1.0, 4.5)));
			player.setShiftKeyDown(true);
			player.setOnGround(true);
		});
		helper.runAfterDelay(7, () -> {
			helper.assertTrue(!Telekinesis.of(player).moves().isMeteor(), "still diving");
			helper.assertTrue(player.hasAttached(Moves.COASTING) && player.getDeltaMovement().z > 1.4, "no speed: " + player.getDeltaMovement());
		});
		helper.runAfterDelay(16, () -> {
			helper.assertTrue(!hurt(zombie), "it slammed anyway");
			done(helper, player);
		});
	}

	@GameTest(padding = 24, maxTicks = 40)
	public void aTimedPushSendsASmashBack(final GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 4.5, 1.0, 0.5, 0);
		ServerPlayer rival = player(helper, 4.5, 1.0, 6.5, 0);
		aim(player, rival.getBoundingBox().getCenter());
		aim(rival, player.getBoundingBox().getCenter());
		press(player, Net.Button.ZIP);
		player.setPos(rival.position().subtract(0.0, 0.0, 2.0));
		// Too far off to be pushed by it when it starts, close enough by the time it lands.
		press(rival, Net.Button.THROW);
		helper.runAfterDelay(4, () -> {
			helper.assertTrue(rival.getHealth() == rival.getMaxHealth(), "the smash went through");
			helper.assertTrue(player.getHealth() < player.getMaxHealth(), "nothing came back");
			helper.assertTrue(!Telekinesis.of(player).moves().isZipping(), "still zipping");
			helper.assertTrue(Telekinesis.of(rival).energy() > 199.0F, "a good one should be free");
			done(helper, player, rival);
		});
	}

	@GameTest(padding = 24, maxTicks = 60)
	public void pushesOnlyParryInTimeAndInFront(final GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 4.5, 1.0, 1.5, 0);
		Zombie zombie = zombie(helper, 4.5, 3.5);
		zombie.setNoGravity(true);
		var bite = player.level().damageSources().mobAttack(zombie);
		aim(player, zombie.getBoundingBox().getCenter());
		press(player, Net.Button.THROW);
		player.hurtServer(player.level(), bite, 4.0F);
		helper.assertTrue(player.getHealth() == player.getMaxHealth(), "bitten through a parry");
		player.setYRot(180.0F);
		player.hurtServer(player.level(), bite, 4.0F);
		helper.assertTrue(player.getHealth() == player.getMaxHealth(), "the moment after should cover every side");
		helper.runAfterDelay(20, () -> {
			press(player, Net.Button.THROW);
			player.hurtServer(player.level(), bite, 4.0F);
			helper.assertTrue(player.getHealth() < player.getMaxHealth(), "parried with its back turned");
			player.setHealth(player.getMaxHealth());
			player.damageCooldownTime = 0;
		});
		helper.runAfterDelay(40, () -> {
			aim(player, zombie.getBoundingBox().getCenter());
			player.hurtServer(player.level(), bite, 4.0F);
			helper.assertTrue(player.getHealth() < player.getMaxHealth(), "parried without a push");
			done(helper, player);
		});
	}

	@GameTest(padding = 24, maxTicks = 40)
	public void theFasterOneWinsAClash(final GameTestHelper helper) {
		helper.assertTrue(Moves.clashShare(2.0, 2.0) == 0.5 && Moves.clashShare(3.0, 1.5) > 0.7, "speed should decide");
		ServerPlayer player = player(helper, 4.5, 14.0, 0.5, 0);
		ServerPlayer rival = player(helper, 4.5, 14.0, 7.5, 0);
		player.setOnGround(false);
		rival.setOnGround(false);
		aim(player, rival.getBoundingBox().getCenter());
		aim(rival, player.getBoundingBox().getCenter());
		player.setKnownMovement(new Vec3(0.0, 0.0, 3.2));
		press(player, Net.Button.ZIP);
		press(rival, Net.Button.ZIP);
		player.setPos(rival.position().subtract(0.0, 0.0, 2.0));
		helper.runAfterDelay(3, () -> {
			float mine = player.getMaxHealth() - player.getHealth();
			float theirs = rival.getMaxHealth() - rival.getHealth();
			helper.assertTrue(theirs > mine && mine > 0.0F, "the faster one took " + mine + ", the slower one " + theirs);
			helper.assertTrue(!Telekinesis.of(rival).moves().isZipping(), "the loser went on");
			helper.assertTrue(player.getDeltaMovement().z > 1.0, "the winner should go on through: " + player.getDeltaMovement());
			done(helper, player, rival);
		});
	}

	@GameTest(padding = 24, maxTicks = 40)
	public void theFasterThrowWins(final GameTestHelper helper) {
		ServerPlayer player = player(helper, 1.5, 10.0, 0.5, 0);
		ServerPlayer rival = player(helper, 6.5, 10.0, 7.5, 0);
		var level = player.level();
		GravityBlock fast = GravityBlock.lift(level, helper.absolutePos(new BlockPos(1, 1, 1)), Blocks.STONE.defaultBlockState());
		GravityBlock slow = GravityBlock.lift(level, helper.absolutePos(new BlockPos(2, 1, 1)), Blocks.STONE.defaultBlockState());
		fast.setCenter(helper.absoluteVec(new Vec3(4.0, 11.0, 2.5)));
		slow.setCenter(helper.absoluteVec(new Vec3(4.0, 11.0, 5.0)));
		fast.launch(player, new Vec3(0.0, 0.0, 2.0));
		slow.launch(rival, new Vec3(0.0, 0.0, -1.0));
		helper.runAfterDelay(2, () -> {
			helper.assertTrue(fast.getDeltaMovement().z > 1.0, "the faster one stopped: " + fast.getDeltaMovement());
			helper.assertTrue(slow.getDeltaMovement().z > 0.0, "the slower one went on: " + slow.getDeltaMovement());
			done(helper, player, rival);
		});
	}

	@GameTest(padding = 24, maxTicks = 40)
	public void pushingUnderwaterSendsYouTheOtherWay(final GameTestHelper helper) {
		for (int x = 2; x < 7; x++) {
			for (int y = 1; y < 6; y++) {
				for (int z = 2; z < 7; z++) {
					helper.setBlock(x, y, z, Blocks.WATER);
				}
			}
		}

		ServerPlayer player = player(helper, 4.5, 2.0, 4.5, 0);
		helper.runAfterDelay(3, () -> {
			// Mock players are not ticked, so they have to be told that they are wet.
			player.baseTick();
			player.baseTick();
			helper.assertTrue(player.isUnderWater(), "not underwater");
			player.setYRot(0.0F);
			player.setXRot(0.0F);
			press(player, Net.Button.THROW);
			helper.assertTrue(player.getDeltaMovement().z < -1.5, "not pushed back: " + player.getDeltaMovement());
			done(helper, player);
		});
	}

	/** When the server falls behind, the black hole has to wait for it on screen as well. */
	@GameTest
	public void aBlackHoleNeverVanishesBeforeItIsDone(final GameTestHelper helper) {
		Singularity hole = new Singularity(Gravity.SINGULARITY, helper.getLevel());
		for (int age = 1; age <= 60; age++) {
			hole.follow(age);
		}

		helper.assertTrue(hole.age(1.0F) == 60.0F, "out of step at " + hole.age(1.0F));
		for (int i = 0; i < 200; i++) {
			hole.follow(60);
		}

		helper.assertTrue(hole.age(1.0F) < 65.0F, "ran ahead to " + hole.age(1.0F) + " of a server that is stuck at 60");
		hole.follow(100);
		helper.assertTrue(hole.age(1.0F) == 100.0F, "did not catch up: " + hole.age(1.0F));
		helper.succeed();
	}

	/** What full diamond adds up to. Mock players do not work that out from what they wear. */
	private static void dress(final ServerPlayer player) {
		player.getAttribute(Attributes.ARMOR).setBaseValue(20.0);
		player.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(8.0);
	}

	/** Armour is worth wearing, but does not switch the glove off. */
	@GameTest(padding = 24, maxTicks = 60)
	public void armorHalvesHitsAtMost(final GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 4.5, 1.0, 0.5, LEVEL_10);
		ServerPlayer rival = player(helper, 4.5, 1.0, 5.5, 0);
		dress(rival);
		helper.runAfterDelay(3, () -> {
			helper.assertTrue(rival.getArmorValue() == 20, "armour " + rival.getArmorValue());
			Combat.strike(player, rival, 100.0F, Vec3.ZERO);
			float took = 20.0F - rival.getHealth();
			helper.assertTrue(took >= Fair.MAX_HIT * 0.49F && took < Fair.MAX_HIT * 0.6F, "took " + took);
			done(helper, player, rival);
		});
	}

	/** Practice decides fights with mobs, not fights with friends. */
	@GameTest(padding = 24, maxTicks = 60)
	public void levelsHardlyMatterBetweenPlayers(final GameTestHelper helper) {
		floor(helper);
		ServerPlayer master = player(helper, 4.5, 1.0, 0.5, LEVEL_10);
		ServerPlayer novice = player(helper, 4.5, 1.0, 5.5, 0);
		// The same hit, with what each of them adds to it.
		Combat.strike(master, novice, 6.0F * Mastery.power(Mastery.level(master)), Vec3.ZERO);
		Combat.strike(novice, master, 6.0F * Mastery.power(Mastery.level(novice)), Vec3.ZERO);
		float byMaster = 20.0F - novice.getHealth();
		float byNovice = 20.0F - master.getHealth();
		helper.assertTrue(byMaster > byNovice && byMaster < byNovice * 1.15F, byMaster + " against " + byNovice);
		done(helper, master, novice);
	}

	@GameTest(padding = 24, maxTicks = 60)
	public void onlyWorthyFoesTeach(final GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 4.5, 1.0, 0.5, 0);
		ServerPlayer rival = player(helper, 1.5, 1.0, 5.5, 0);
		var cow = helper.spawnWithNoFreeWill(EntityTypes.COW, new Vec3(6.5, 1.0, 5.5));
		Combat.strike(player, cow, 4.0F, Vec3.ZERO);
		int fromCow = Mastery.xp(player);
		Combat.strike(player, zombie(helper, 4.5, 5.5), 8.0F, Vec3.ZERO);
		int fromZombie = Mastery.xp(player) - fromCow;
		helper.assertTrue(fromCow <= 1 && fromZombie >= 5, "a cow taught " + fromCow + " and a zombie " + fromZombie);
		int before = Mastery.xp(player);
		for (int i = 0; i < 60; i++) {
			rival.setHealth(20.0F);
			Fair.forgive(rival);
			Combat.strike(player, rival, 10.0F, Vec3.ZERO);
		}

		int farmed = Mastery.xp(player) - before;
		helper.assertTrue(farmed == 60, "hitting a friend over and over taught " + farmed);
		done(helper, player, rival);
	}

	@GameTest
	public void nobodyLosesTheirLevel(final GameTestHelper helper) {
		int[] old = {0, 25, 70, 130, 220, 350, 520, 740, 1020, 1400};
		int[] now = {0, 25, 70, 130, 220, 380, 620, 950, 1400, 2000};
		for (int i = 0; i < old.length; i++) {
			helper.assertTrue(Mastery.convert(old[i]) == now[i], "level " + (i + 1) + " became " + Mastery.convert(old[i]));
			helper.assertTrue(i == 0 || Mastery.convert(old[i] - 1) < now[i], "a level for free at " + (i + 1));
		}

		helper.succeed();
	}

	/** A hitch on their end looks like standing still from here. The zip has to wait for them. */
	@GameTest(padding = 24, maxTicks = 60)
	public void aHitchDoesNotEndAZip(final GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 4.5, 1.0, 0.5, LEVEL_10);
		Zombie zombie = zombie(helper, 4.5, 7.5);
		aim(player, zombie.getBoundingBox().getCenter());
		press(player, Net.Button.ZIP);
		helper.assertTrue(player.hasAttached(Moves.ZIP_TO), "no zip");
		helper.runAfterDelay(14, () -> {
			helper.assertTrue(player.hasAttached(Moves.ZIP_TO), "gave up on them");
			Vec3 near = helper.absoluteVec(new Vec3(4.5, 1.0, 6.0));
			player.setPos(near.x, near.y, near.z);
		});
		helper.runAfterDelay(18, () -> {
			helper.assertTrue(zombie.getHealth() < zombie.getMaxHealth(), "the smash missed");
			done(helper, player);
		});
	}

	/** A master gets everything back for a kill, a beginner only some. */
	@GameTest(padding = 24, maxTicks = 60)
	public void mastersNeverRunDry(final GameTestHelper helper) {
		floor(helper);
		ServerPlayer master = player(helper, 4.5, 1.0, 0.5, LEVEL_10);
		ServerPlayer novice = player(helper, 1.5, 1.0, 0.5, 0);
		helper.setBlock(4, 7, 7, Blocks.STONE);
		helper.setBlock(1, 7, 7, Blocks.STONE);
		aim(master, helper.absoluteVec(new Vec3(4.5, 7.5, 7.5)));
		aim(novice, helper.absoluteVec(new Vec3(1.5, 7.5, 7.5)));
		float full = Telekinesis.of(master).energy();
		press(master, Net.Button.ZIP);
		press(novice, Net.Button.ZIP);
		float masterPaid = full - Telekinesis.of(master).energy();
		float novicePaid = full - Telekinesis.of(novice).energy();
		helper.assertTrue(masterPaid > 0.0F && masterPaid < novicePaid, "a zip cost " + masterPaid + " and " + novicePaid);
		Combat.strike(master, zombie(helper, 4.5, 5.5), 100.0F, Vec3.ZERO);
		helper.assertTrue(Telekinesis.of(master).energy() == full, "only got back to " + Telekinesis.of(master).energy());
		done(helper, master, novice);
	}

	/** Hitting somebody with a new kind of block is worth something once. */
	@GameTest(padding = 24, maxTicks = 100)
	public void newBlocksTeachOnce(final GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 4.5, 1.0, 0.5, 0);
		int before = Mastery.xp(player);
		Mastery.discover(player, Blocks.STONE.defaultBlockState());
		int first = Mastery.xp(player);
		Mastery.discover(player, Blocks.STONE.defaultBlockState());
		int again = Mastery.xp(player);
		Mastery.discover(player, Blocks.DIRT.defaultBlockState());
		helper.assertTrue(first > before && again == first && Mastery.xp(player) > again, before + ", " + first + ", " + again + ", " + Mastery.xp(player));
		done(helper, player);
	}

	/** Dying costs you your things, but never the glove or what you learned with it. */
	@GameTest(padding = 24, maxTicks = 60)
	public void theGloveSurvivesDeath(final GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 4.5, 1.0, 4.5, 300);
		player.getInventory().setItem(5, new ItemStack(Items.DIAMOND, 3));
		player.getInventory().setItem(12, new ItemStack(Gravity.GAUNTLET));
		player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Gravity.GAUNTLET));
		int slot = player.getInventory().getSelectedSlot();
		int xp = Mastery.xp(player);
		player.hurtServer(helper.getLevel(), helper.getLevel().damageSources().genericKill(), 1000.0F);
		helper.assertTrue(player.isDeadOrDying(), "still alive");
		var dropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(6.0));
		helper.assertTrue(dropped.stream().noneMatch(e -> e.getItem().is(Gravity.GAUNTLET)), "the glove was dropped");
		helper.assertTrue(dropped.stream().anyMatch(e -> e.getItem().is(Items.DIAMOND)), "the diamonds were not");
		ServerPlayer back = helper.getLevel().getServer().getPlayerList().respawn(player, false, Entity.RemovalReason.KILLED);
		helper.assertTrue(back != player && back.getInventory().getItem(slot).is(Gravity.GAUNTLET), "came back without it");
		helper.assertTrue(back.getInventory().getItem(12).is(Gravity.GAUNTLET) && back.getOffhandItem().is(Gravity.GAUNTLET), "lost a spare");
		helper.assertTrue(back.getInventory().countItem(Gravity.GAUNTLET) == 3 && back.getInventory().countItem(Items.DIAMOND) == 0, "wrong things came back");
		helper.assertTrue(Mastery.xp(back) == xp && Mastery.level(back) == Mastery.level(player), "forgot " + (xp - Mastery.xp(back)));
		done(helper, back);
	}
}
