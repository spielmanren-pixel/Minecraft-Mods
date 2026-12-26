package io.github.somethingsoff.test;

import com.mojang.authlib.GameProfile;
import io.github.somethingsoff.*;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.commands.ServerPlayerSuggestionContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.GameProtocols;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class ServerTests {
	/** How many achievement pop-ups have been sent to anybody. */
	private static int achievements;

	/** A friend's game, as far as the server can tell. */
	private record Fake(ServerPlayer p, EmbeddedChannel wire) {
		/** Packs and unpacks everything sent, as happens on the way to a friend's computer. */
		int check(GameTestHelper helper, String during) {
			var protocol = GameProtocols.CLIENTBOUND_TEMPLATE.bind(RegistryFriendlyByteBuf.decorator(p.level().registryAccess()));
			int n = 0;
			for (Object o; (o = wire.readOutbound()) != null; ) {
				List<Packet<? super ClientGamePacketListener>> all = new ArrayList<>();
				if (o instanceof ClientboundBundlePacket bundle) {
					bundle.subPackets().forEach(all::add);
				} else if (o instanceof Packet<?> packet) {
					@SuppressWarnings("unchecked") var one = (Packet<? super ClientGamePacketListener>) packet;
					all.add(one);
				}
				for (var packet : all) {
					if (!packet.getClass().getName().contains(".protocol.game.")) {
						continue;
					}
					var buffer = Unpooled.buffer();
					try {
						protocol.codec().encode(buffer, packet);
						protocol.codec().decode(buffer);
					} catch (RuntimeException e) {
						throw new IllegalStateException(during + " sent something a friend's game can't read: " + packet, e);
					}
					helper.assertTrue(!buffer.isReadable(), during + " sent leftovers: " + packet);
					buffer.release();
					n++;
					if (packet instanceof net.minecraft.network.protocol.game.ClientboundUpdateAdvancementsPacket) {
						achievements++;
					}
				}
			}
			return n;
		}
	}

	private static Fake join(GameTestHelper helper, String name, BlockPos at) {
		return join(helper.getLevel(), name, at);
	}

	static Fake join(net.minecraft.server.level.ServerLevel level, String name, BlockPos at) {
		var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), name), false);
		ServerPlayer p = new ServerPlayer(level.getServer(), level, cookie.gameProfile(), cookie.clientInformation());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		EmbeddedChannel wire = new EmbeddedChannel(connection);
		level.getServer().getPlayerList().placeNewPlayer(connection, p, cookie);
		p.setGameMode(GameType.SURVIVAL);
		p.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
		p.setOnGround(true);
		p.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
		return new Fake(p, wire);
	}

	@GameTest
	public void theListIsSound(GameTestHelper helper) {
		Set<String> texts = new HashSet<>();
		List<String> same = new ArrayList<>();
		Map<Integer, Integer> levels = new java.util.TreeMap<>();
		Map<Kind, Integer> kinds = new java.util.EnumMap<>(Kind.class);
		for (Prank p : Library.all()) {
			if (!texts.add(p.text())) {
				same.add(p.id() + ": " + p.text());
			}
			levels.merge(p.level(), 1, Integer::sum);
			kinds.merge(p.kind(), 1, Integer::sum);
		}
		System.out.println("PRANKS " + Library.all().size() + " by level " + levels + " by kind " + kinds);
		try {
			java.nio.file.Files.writeString(java.nio.file.Path.of("pranks.txt"), Library.all().stream().map(p -> p.level() + "|" + p.kind() + "|" + p.id() + "|" + p.text() + "\n").sorted().collect(java.util.stream.Collectors.joining()));
		} catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
		helper.assertTrue(same.isEmpty(), "These read the same as another: " + same);
		helper.assertTrue(kinds.size() == Kind.values().length, "Some kinds are empty: " + kinds);
		helper.assertTrue(levels.values().stream().allMatch(n -> n >= 30), "A level is thin: " + levels);
		helper.succeed();
	}

	@GameTest
	public void addsNothingToTheGame(GameTestHelper helper) {
		BuiltInRegistries.REGISTRY.forEach(registry -> registry.keySet().forEach(id ->
				helper.assertTrue(!id.getNamespace().equals(SomethingsOff.ID), "Friends without the mod couldn't join because of " + id)));
		helper.succeed();
	}

	private static final int WIDE = 34;
	private static final int DEEP = 16;
	private static final int HIGH = 14;

	private static void set(net.minecraft.server.level.ServerLevel level, BlockPos pos, String state) {
		level.setBlock(pos, Real.parse(state), 18 | net.minecraft.world.level.block.Block.UPDATE_SKIP_ON_PLACE);
	}

	/** A meadow with trees, a farm, a pond and somebody's house. */
	static void neighbourhood(net.minecraft.server.level.ServerLevel level, BlockPos mid) {
		for (BlockPos pos : BlockPos.betweenClosed(mid.offset(-WIDE, -DEEP, -WIDE), mid.offset(WIDE, -1, WIDE))) {
			int down = mid.getY() - pos.getY();
			level.setBlock(pos, (down == 1 ? Blocks.GRASS_BLOCK : down < 4 ? Blocks.DIRT : Blocks.STONE).defaultBlockState(), 18);
		}
		java.util.Random r = new java.util.Random(4);
		String[] plants = {"short_grass", "short_grass", "poppy", "dandelion", "oxeye_daisy"};
		for (int i = 0; i < 130; i++) {
			set(level, mid.offset(r.nextInt(50) - 25, 0, r.nextInt(50) - 25), plants[r.nextInt(5)]);
		}
		for (int[] at : new int[][]{{-9, -9}, {-15, 4}, {12, -14}, {5, 14}, {-6, 12}, {18, 6}}) {
			for (BlockPos pos : BlockPos.betweenClosed(mid.offset(at[0] - 2, 3, at[1] - 2), mid.offset(at[0] + 2, 6, at[1] + 2))) {
				set(level, pos, "oak_leaves[distance=1]");
			}
			for (int y = 0; y < 5; y++) {
				set(level, mid.offset(at[0], y, at[1]), "oak_log");
			}
		}
		// The house, with its door facing the middle.
		BlockPos h = mid.offset(-4, 0, -14);
		for (BlockPos pos : BlockPos.betweenClosed(h.offset(0, -1, 0), h.offset(8, 4, 7))) {
			int x = pos.getX() - h.getX(), y = pos.getY() - h.getY(), z = pos.getZ() - h.getZ();
			boolean side = x == 0 || x == 8 || z == 0 || z == 7;
			set(level, pos, y == -1 || y == 4 ? "spruce_planks" : side ? y == 1 && (x == 2 || x == 6) || y == 1 && z == 3 ? "glass" : "oak_planks" : "air");
		}
		set(level, h.offset(4, 0, 7), "oak_door[half=lower,facing=south]");
		set(level, h.offset(4, 1, 7), "oak_door[half=upper,facing=south]");
		String[] things = {"chest[facing=east]", "furnace[facing=east]", "crafting_table", "barrel", "bookshelf", "note_block"};
		for (int i = 0; i < things.length; i++) {
			set(level, h.offset(1, 0, 1 + i), things[i]);
		}
		set(level, h.offset(6, 0, 1), "red_bed[part=head,facing=north]");
		set(level, h.offset(6, 0, 2), "red_bed[part=foot,facing=north]");
		set(level, h.offset(7, 0, 4), "lantern");
		set(level, h.offset(7, 0, 5), "potted_poppy");
		set(level, h.offset(7, 0, 6), "torch");
		set(level, h.offset(3, 2, 1), "wall_torch[facing=south]");
		set(level, h.offset(5, 1, 1), "oak_wall_sign[facing=south]");
		set(level, h.offset(6, 0, 9), "oak_sign");
		set(level, h.offset(5, 2, 1), "wall_torch[facing=south]");
		if (level.getBlockEntity(h.offset(1, 0, 1)) instanceof net.minecraft.world.Container chest) {
			chest.setItem(3, new ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 40));
			chest.setItem(9, new ItemStack(net.minecraft.world.item.Items.DIAMOND, 3));
			chest.setItem(14, new ItemStack(net.minecraft.world.item.Items.BREAD, 12));
			chest.setItem(20, new ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE));
		}
		if (level.getBlockEntity(h.offset(1, 0, 4)) instanceof net.minecraft.world.Container barrel) {
			barrel.setItem(0, new ItemStack(net.minecraft.world.item.Items.OAK_LOG, 30));
			barrel.setItem(1, new ItemStack(net.minecraft.world.item.Items.WHEAT_SEEDS, 20));
		}
		for (BlockPos sign : List.of(h.offset(5, 1, 1), h.offset(6, 0, 9))) {
			((SignBlockEntity) level.getBlockEntity(sign)).updateText(t -> t.asMutable().setLine(0, net.minecraft.network.chat.Component.literal("Storage Room")).setLine(1, net.minecraft.network.chat.Component.literal("Keep out")).asImmutable(),
					net.minecraft.world.level.block.entity.SignTextSlot.FRONT);
		}
		set(level, h.offset(3, 0, 6), "candle[lit=true]");
		// A shed, with a door of its own, and a bank of earth.
		for (BlockPos pos : BlockPos.betweenClosed(h.offset(11, 0, 1), h.offset(15, 3, 5))) {
			int x = pos.getX() - h.getX() - 11, y = pos.getY() - h.getY(), z = pos.getZ() - h.getZ() - 1;
			set(level, pos, y == 3 ? "spruce_planks" : x == 0 || x == 4 || z == 0 || z == 4 ? "oak_planks" : "air");
		}
		set(level, h.offset(13, 0, 5), "oak_door[half=lower,facing=south]");
		set(level, h.offset(13, 1, 5), "oak_door[half=upper,facing=south]");
		for (BlockPos pos : BlockPos.betweenClosed(mid.offset(20, 0, -4), mid.offset(27, 3, 4))) {
			set(level, pos, pos.getY() == mid.getY() + 3 ? "grass_block" : "dirt");
		}
		// A cave, not dug by anybody.
		for (BlockPos pos : BlockPos.betweenClosed(mid.offset(-27, -13, -27), mid.offset(-11, -6, -15))) {
			double x = (pos.getX() - mid.getX() + 19) / 7.5, y = (pos.getY() - mid.getY() + 11) / 4.0, z = (pos.getZ() - mid.getZ() + 21) / 5.5;
			if (pos.getY() >= mid.getY() - 12 && x * x + y * y + z * z < 1) {
				set(level, pos, "air");
			}
		}
		// The farm and the pond.
		for (int x = 0; x < 6; x++) {
			for (int z = 0; z < 5; z++) {
				set(level, mid.offset(7 + x, -1, -8 + z), z == 2 ? "water" : "farmland[moisture=7]");
				if (z != 2) {
					set(level, mid.offset(7 + x, 0, -8 + z), "wheat[age=" + (x + z) % 8 + "]");
				}
				set(level, mid.offset(-14 + x, -1, 14 + z), "water");
				set(level, mid.offset(-14 + x, 0, 14 + z), "air");
			}
		}
		for (BlockPos pos : BlockPos.betweenClosed(mid.offset(-2, 0, -2), mid.offset(2, 0, 4))) {
			set(level, pos, "air");
		}
	}

	private static Map<BlockPos, BlockState> picture(net.minecraft.server.level.ServerLevel level, BlockPos mid) {
		Map<BlockPos, BlockState> out = new LinkedHashMap<>();
		for (BlockPos pos : BlockPos.betweenClosed(mid.offset(-WIDE, -DEEP, -WIDE), mid.offset(WIDE, HIGH, WIDE))) {
			out.put(pos.immutable(), level.getBlockState(pos));
		}
		return out;
	}

	private static Map<Item, Integer> count(net.minecraft.world.Container in) {
		Map<Item, Integer> out = new java.util.HashMap<>();
		for (int i = 0; i < in.getContainerSize(); i++) {
			out.merge(in.getItem(i).getItem(), in.getItem(i).getCount(), Integer::sum);
		}
		out.remove(net.minecraft.world.item.Items.AIR);
		return out;
	}

	/** Roughly how wide the game draws this. A sign has room for 90. */
	private static int width(String text) {
		int wide = 0;
		for (char c : text.toCharArray()) {
			wide += "i!,.:;|'".indexOf(c) >= 0 ? 2 : "l`".indexOf(c) >= 0 ? 3 : "It[] ".indexOf(c) >= 0 ? 4 : "fk\"(){}<>*".indexOf(c) >= 0 ? 5 : c == '~' || c == '@' ? 7 : 6;
		}
		return wide;
	}

	private static void empty(ServerPlayer p) {
		if (p.isPassenger()) {
			p.stopRiding();
		}
		p.closeContainer();
	}

	/**
	 * Every prank, somewhere it can happen, right through to the end. Nobody dies, nobody loses anything, signs can be read,
	 * a friend's game can read everything it's sent, and one press of "tidy up" puts the world back exactly.
	 */
	@GameTest(maxTicks = 4000)
	public void everyPrankWorksAndCanBeTidied(GameTestHelper helper) {
		var level = helper.getLevel();
		BlockPos mid = helper.absolutePos(new BlockPos(0, 0, 0)).offset(0, 40, 0);
		neighbourhood(level, mid);
		rainy(level, mid);
		// It takes a moment for the light to go out indoors.
		helper.runAfterDelay(60, () -> tryEverything(helper, mid));
	}

	private static void tryEverything(GameTestHelper helper, BlockPos mid) {
		var level = helper.getLevel();
		BlockPos chest = mid.offset(-3, 0, -13), barrel = mid.offset(-3, 0, -10);
		Fake a = join(helper, "Alex", mid);
		Fake b = join(helper, "Blake", mid.offset(3, 0, -3));
		a.check(helper, "joining");
		b.check(helper, "joining");
		List<net.minecraft.world.entity.LivingEntity> animals = new ArrayList<>();
		String[] kinds = {"cow", "sheep", "chicken", "pig", "villager", "sheep", "cow", "horse", "cat", "wolf"};
		for (int i = 0; i < kinds.length; i++) {
			Mob m = (Mob) Fx.mob(kinds[i]).create(level, EntitySpawnReason.COMMAND);
			m.snapTo(mid.getX() - 4.5 + i, mid.getY(), mid.getZ() - 5.5 + i % 3, 0, 0);
			level.addFreshEntity(m);
			animals.add(m);
		}
		remember(a.p, mid);
		remember(b.p, mid);
		var frame = new net.minecraft.world.entity.decoration.ItemFrame(level, mid.offset(-3, 2, -8), net.minecraft.core.Direction.NORTH);
		frame.setItem(new ItemStack(net.minecraft.world.item.Items.CLOCK), false);
		level.addFreshEntity(frame);
		a.p.setRespawnPosition(new ServerPlayer.RespawnConfig(net.minecraft.world.level.storage.LevelData.RespawnData.of(level.dimension(), mid.offset(2, 0, -12), 0, 0), true), false);
		String[] bag = {"stone_pickaxe", "iron_sword", "torch", "bread", "oak_planks", "cobblestone", "coal", "iron_ingot", "bucket", "dirt", "apple", "egg", "arrow"};
		for (int i = 0; i < bag.length; i++) {
			ItemStack one = new ItemStack(BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(bag[i])));
			one.setCount(Math.min(20, one.getMaxStackSize()));
			a.p.getInventory().setItem(i, one);
		}
		Map<BlockPos, BlockState> before = picture(level, mid);
		Map<Item, Integer> had = count(a.p.getInventory()), inChest = count((net.minecraft.world.Container) level.getBlockEntity(chest)), inBarrel = count((net.minecraft.world.Container) level.getBlockEntity(barrel));
		SomethingsOff.failures = 0;
		Ctx.hurry = true;
		long clock = clock(level, 6000);
		List<Prank> todo = new ArrayList<>(Library.all());
		List<String> wrong = new ArrayList<>();
		Map<String, Long> slow = new java.util.HashMap<>();
		long[] work = {0, 0};
		Map<String, Long> busiest = new java.util.HashMap<>();
		int packets = 0, most = 0, built = 0, stayed = 0, hurt = 0;
		record Where(String name, BlockPos at, float yaw, int time, float rain, boolean friend, boolean weak) {
		}
		BlockPos room = mid.offset(0, 0, -11);
		List<Where> places = List.of(new Where("in the meadow", mid, 180, 6000, 0, true, false), new Where("at home", room, 90, 6000, 0, true, false), new Where("facing the farm", mid.offset(3, 0, -4), 270, 6000, 0, true, true),
				new Where("at home, looking at the door", room, 0, 18000, 0, true, false), new Where("outside at night", mid, 0, 18000, 0, true, false), new Where("in the rain", mid, 180, 6000, 1, true, false), new Where("alone", mid, 90, 6000, 0, false, false),
				new Where("by the pond", mid.offset(-8, 0, 16), 90, 6000, 0, true, false), new Where("at the front door", mid.offset(0, 0, -5), 180, 12500, 0, true, false), new Where("near the end of the day", mid.offset(14, 0, 0), 270, 12000, 0, true, false),
				new Where("sunset", mid, 90, 11700, 0, true, false), new Where("sunrise", mid, 270, 300, 0, true, false), new Where("at home, by the bed", room, 225, 6000, 0, true, false),
				new Where("in a cave", mid.offset(-19, -12, -21), 90, 6000, 0, true, false), new Where("between the house and the shed", mid.offset(5, 0, -6), 180, 6000, 0, true, false));
		for (Where w : places) {
			animals.get(2).setPos(mid.getX() + (w.name.equals("alone") ? 400 : -2.5), mid.getY(), mid.getZ() - 3.5);
			clock(level, w.time);
			level.setRainLevel(w.rain);
			for (int tries = 0; tries < 3; tries++) {
				for (Prank p : List.copyOf(todo)) {
					int turn = tries;
					Runnable ready = () -> {
						empty(a.p);
						a.p.setPos(w.at.getX() + 0.5, w.at.getY(), w.at.getZ() + 0.5);
						a.p.setOnGround(true);
						a.p.setYRot(w.yaw);
						a.p.setXRot(8);
						a.p.setHealth(w.weak ? 5 : 20);
						a.p.getFoodData().setFoodLevel(12);
						a.p.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
						b.p.setHealth(20);
						b.p.setPos(w.at.getX() + (w.friend ? turn == 1 ? 5.5 : 2.5 : 300), w.at.getY(), w.at.getZ() + 1.5);
						b.p.setOnGround(true);
					};
					ready.run();
					long start = System.nanoTime();
					boolean ran = Director.run(p, a.p);
					slow.merge(p.id(), (System.nanoTime() - start) / 1000000, Math::max);
					if (!ran) {
						continue;
					}
					todo.remove(p);
					int pops = achievements;
					for (int t = 0; t < 26000 && (t < 700 || Sched.size() > 0); t++) {
						long began = System.nanoTime();
						Sched.tick();
						long cost = (System.nanoTime() - began) / 1000;
						work[0] += cost;
						work[1]++;
						busiest.merge(p.id(), cost, Math::max);
						if (t == 5 || t == 60 || t == 300) {
							for (var on : Triggers.On.values()) {
								Triggers.fire(a.p, on);
							}
							Triggers.heard(a.p, "gerald cow 42 yes no hello");
						}
						if (t % 40 == 0) {
							a.p.setYRot(w.yaw + t / 40 % 2 * 180);
							most = Math.max(most, TempMobs.count());
							if (TempMobs.count() > (p.id().equals("chaos_the_lot") ? 90 : 70) && wrong.stream().noneMatch(x -> x.startsWith(p.id() + " crowded"))) {
								wrong.add(p.id() + " crowded: " + TempMobs.count() + " at once");
							}
						}
						if (t == 400) {
							for (BlockPos g : Real.gadgets()) {
								Real.touched(a.p, g);
							}
						}
						if (t % 400 == 0) {
							packets += a.check(helper, p.id()) + b.check(helper, p.id());
						}
						if (!a.p.isAlive() || !b.p.isAlive() || a.p.getHealth() < 2 || b.p.getHealth() < 2) {
							wrong.add(p.id() + " took somebody down to " + Math.min(a.p.getHealth(), b.p.getHealth()));
							a.p.setHealth(20);
							b.p.setHealth(20);
						}
					}
					hurt += a.p.getHealth() < (w.weak ? 5 : 20) ? 1 : 0;
					if (p.level() == 1 && a.p.getHealth() < (w.weak ? 5 : 20) - 1 || p.level() < 4 && a.p.getHealth() < (w.weak ? 5 : 20) - 6) {
						wrong.add(p.id() + " hurts a lot for level " + p.level() + ": left them on " + a.p.getHealth());
					}
					packets += a.check(helper, p.id()) + b.check(helper, p.id());
					if (p.level() < 4 && achievements != pops) {
						wrong.add(p.id() + " showed an achievement below level 4");
					}
					Triggers.clear(null);
					Sched.cleanUp(null);
					TempMobs.removeAll();
					empty(a.p);
					for (Fake f : List.of(a, b)) {
						f.p.getAttributes().getSyncableAttributes().forEach(s -> {
							if (s.getModifiers().stream().anyMatch(m -> m.id().getNamespace().equals(SomethingsOff.ID))) {
								wrong.add(p.id() + " left them with " + s.getAttribute());
							}
						});
						if (!f.p.getActiveEffects().isEmpty() || f.p.isInvisible() || f.p.isCurrentlyGlowing()) {
							wrong.add(p.id() + " left an effect: " + f.p.getActiveEffects());
							f.p.removeAllEffects();
							f.p.setInvisible(false);
							f.p.setGlowingTag(false);
						}
					}
					Map<Item, Integer> has = count(a.p.getInventory());
					had.forEach((item, n) -> {
						if (has.getOrDefault(item, 0) < n) {
							wrong.add(p.id() + " took their " + item);
							a.p.getInventory().add(new ItemStack(item, n - has.getOrDefault(item, 0)));
						}
					});
					// Signs people have to be able to read.
					before.keySet().forEach(pos -> {
						if (Real.ours(level, pos) && level.getBlockEntity(pos) instanceof SignBlockEntity sign) {
							boolean hanging = level.getBlockState(pos).getBlock().toString().contains("hanging");
							for (int line = 0; line < 4; line++) {
								String words = sign.getText(net.minecraft.world.level.block.entity.SignTextSlot.FRONT).getMessages(false).get(line).getString();
								if (width(words) > (hanging ? 60 : 90)) {
									wrong.add(p.id() + " has a sign that's too long: " + words + " (" + width(words) + ")");
								}
							}
						}
					});
					built += Real.blocks() > 0 ? 1 : 0;
					stayed += Real.creatures() > 0 ? 1 : 0;
					Real.tidy(level.getServer());
					level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(mid).inflate(WIDE + 20)).forEach(net.minecraft.world.entity.Entity::discard);
					level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, new net.minecraft.world.phys.AABB(mid).inflate(WIDE, 40, WIDE), e -> !(e instanceof net.minecraft.world.entity.player.Player) && e != frame && !animals.contains(e)).forEach(e -> {
						if (e instanceof net.minecraft.world.entity.LivingEntity || e instanceof net.minecraft.world.entity.Display) {
							wrong.add(p.id() + " left behind " + e);
						}
						e.discard();
					});
					int[] bad = {0};
					before.forEach((pos, was) -> {
						BlockState now = level.getBlockState(pos);
						if (now != was) {
							if (bad[0]++ == 0) {
								wrong.add(p.id() + " changed the world for good: " + was + " is now " + now + " at " + pos.subtract(mid));
							}
							level.setBlock(pos, was, 18 | net.minecraft.world.level.block.Block.UPDATE_SKIP_ON_PLACE);
						}
					});
					for (var e : Map.of(chest, inChest, barrel, inBarrel).entrySet()) {
						Map<Item, Integer> now = count((net.minecraft.world.Container) level.getBlockEntity(e.getKey()));
						e.getValue().forEach((item, n) -> {
							if (now.getOrDefault(item, 0) < n) {
								wrong.add(p.id() + " took " + item + " out of a chest");
								((net.minecraft.world.Container) level.getBlockEntity(e.getKey())).setItem(26, new ItemStack(item, n));
							}
						});
					}
					animals.forEach(m -> {
						if (m.isRemoved() || !m.isAlive() || m.getScale() != 1 && !m.isBaby() || m.isInvisible()) {
							wrong.add(p.id() + " harmed the " + m.getType());
						}
					});
				}
			}
		}
		Ctx.hurry = false;
		level.setRainLevel(0);
		clock(level, clock);
		wrong.forEach(x -> System.out.println("WRONG " + x));
		System.out.println("NEVER RAN " + todo.size() + ": " + todo.stream().map(Prank::id).toList());
		System.out.println("MISTAKES " + Library.problems());
		System.out.println("CHECKED " + packets + " packets. Most at once " + most + ". Changed blocks " + built + ", left creatures " + stayed + ", hurt " + hurt);
		System.out.println("TICK COST average " + work[0] / work[1] + " us, worst " + busiest.entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue().reversed()).limit(10).toList());
		System.out.println("SLOWEST TO START " + slow.entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue().reversed()).limit(8).toList());
		animals.forEach(net.minecraft.world.entity.Entity::discard);
		frame.discard();
		before.keySet().forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), 18));
		level.getServer().getPlayerList().remove(a.p);
		level.getServer().getPlayerList().remove(b.p);
		helper.assertTrue(Library.problems().isEmpty(), "Wrong names: " + Library.problems());
		helper.assertTrue(SomethingsOff.failures == 0, SomethingsOff.failures + " pranks had errors, see the log");
		helper.assertTrue(wrong.isEmpty(), wrong.size() + " problems, such as " + wrong.stream().limit(5).toList());
		helper.assertTrue(todo.size() <= 12, "Too many pranks never ran: " + todo.stream().map(Prank::id).toList());
		helper.succeed();
	}

	/** What's been left is still known about after the world is closed and opened, and what people build over it is theirs. */
	@GameTest(maxTicks = 1000)
	public void whatsLeftIsRemembered(GameTestHelper helper) {
		var level = helper.getLevel();
		BlockPos at = helper.absolutePos(new BlockPos(0, 0, 0)).offset(0, 160, 0);
		for (int x = -3; x <= 3; x++) {
			level.setBlock(at.offset(x, 0, 3), (x == 3 ? Blocks.OAK_PLANKS : Blocks.GRASS_BLOCK).defaultBlockState(), 18);
		}
		Real.tidy(level.getServer());
		Fake a = join(helper, "Remy", at);
		Ctx c = new Ctx(a.p);
		helper.assertTrue(Real.swap(c, at.offset(0, 0, 3), Blocks.GOLD_BLOCK.defaultBlockState()), "Couldn't change wild ground");
		helper.assertTrue(Real.put(c, at.offset(0, 1, 3), Real.parse("oak_stairs[facing=north]")), "Couldn't put something down");
		helper.assertTrue(Real.put(c, at.offset(1, 1, 3), Blocks.MELON.defaultBlockState()), "Couldn't put a melon down");
		helper.assertTrue(!Real.swap(c, at.offset(3, 0, 3), Blocks.GOLD_BLOCK.defaultBlockState()), "Changed something somebody built");
		helper.assertTrue(!Real.put(c, at.offset(3, 0, 3), Blocks.GOLD_BLOCK.defaultBlockState()), "Put something where there was something");
		Real.save(level.getServer());
		Real.load(level.getServer());
		helper.assertTrue(Real.blocks() == 3, "It remembered " + Real.blocks() + " of 3");
		// They break the melon and build there.
		level.setBlock(at.offset(1, 1, 3), Blocks.OAK_PLANKS.defaultBlockState(), 18);
		Real.tidy(level.getServer());
		helper.assertTrue(level.getBlockState(at.offset(0, 0, 3)).is(Blocks.GRASS_BLOCK) && level.getBlockState(at.offset(0, 1, 3)).isAir(), "Didn't put it back");
		helper.assertTrue(level.getBlockState(at.offset(1, 1, 3)).is(Blocks.OAK_PLANKS), "Tidied away something they built");
		for (int x = -3; x <= 3; x++) {
			level.setBlock(at.offset(x, 0, 3), Blocks.AIR.defaultBlockState(), 18);
			level.setBlock(at.offset(x, 1, 3), Blocks.AIR.defaultBlockState(), 18);
		}
		level.getServer().getPlayerList().remove(a.p);
		helper.succeed();
	}

	/** Gives someone a past: things they've done, said, and places they've walked. */
	private static void remember(ServerPlayer p, BlockPos mid) {
		var custom = net.minecraft.stats.Stats.CUSTOM;
		boolean first = p.getScoreboardName().equals("Alex");
		for (var id : BuiltInRegistries.CUSTOM_STAT) {
			p.getStats().setValue(p, custom.get(id), first ? 300000 : 400000);
		}
		p.getStats().setValue(p, custom.get(net.minecraft.stats.Stats.DEATHS), 3);
		p.getStats().setValue(p, net.minecraft.stats.Stats.BLOCK_MINED.get(Blocks.STONE), 90);
		p.getStats().setValue(p, net.minecraft.stats.Stats.ENTITY_KILLED.get(Fx.mob("zombie")), 30);
		for (var item : BuiltInRegistries.ITEM) {
			p.getStats().setValue(p, net.minecraft.stats.Stats.ITEM_USED.get(item), 7);
			p.getStats().setValue(p, net.minecraft.stats.Stats.ITEM_CRAFTED.get(item), 7);
		}
		p.setLastDeathLocation(java.util.Optional.of(net.minecraft.core.GlobalPos.of(p.level().dimension(), mid.offset(20, 0, 12))));
		p.setRespawnPosition(new ServerPlayer.RespawnConfig(net.minecraft.world.level.storage.LevelData.RespawnData.of(p.level().dimension(), mid.offset(-20, 0, 12), 0, 0), true), false);
		Triggers.heard(p, "has anyone seen my shovel");
		Triggers.dig(p, p.level(), mid.offset(3, 1, -5), Blocks.STONE.defaultBlockState());
		for (int i = 0; i < 1000; i++) {
			p.setPos(mid.getX() + 0.5 + 12 * Math.cos(i / 40.0), mid.getY(), mid.getZ() + 0.5 + 12 * Math.sin(i / 40.0));
			Triggers.remember(p);
		}
		p.setPos(mid.getX() + 0.5, mid.getY(), mid.getZ() + 0.5);
	}

	/** Somewhere it can rain, because the test world is a void. */
	private static void rainy(net.minecraft.server.level.ServerLevel level, BlockPos at) {
		var server = level.getServer();
		server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(level).withSuppressedOutput(),
				"fillbiome %d %d %d %d %d %d plains".formatted(at.getX() - 8, at.getY() - 8, at.getZ() - 8, at.getX() + 8, at.getY() + 8, at.getZ() + 8));
	}

	/** Sets the time of day at once, and returns what it was. */
	private static long clock(net.minecraft.server.level.ServerLevel level, long to) {
		var clocks = level.getServer().clockManager();
		var clock = level.registryAccess().getOrThrow(net.minecraft.world.clock.WorldClocks.OVERWORLD);
		long was = clocks.getInstance(clock).totalTicks();
		clocks.setTotalTicks(clock, to);
		level.updateSkyBrightness();
		return was;
	}

	/** A prank that can't work right now must do nothing at all, or the picker piles up lots at once while it looks for one that can. */
	@GameTest
	public void pranksThatCantRunLeaveNothing(GameTestHelper helper) {
		Fake a = join(helper, "Robin", helper.absolutePos(new BlockPos(1, 1, 1)));
		List<String> bad = new ArrayList<>();
		int refused = 0;
		for (Prank p : Library.all()) {
			a.wire.runPendingTasks();
			a.wire.outboundMessages().clear();
			int tasks = Sched.size();
			int waiting = Triggers.waiting(a.p.getUUID());
			int mobs = TempMobs.count();
			if (!Director.run(p, a.p)) {
				refused++;
				a.wire.runPendingTasks();
				if (Sched.size() != tasks || Triggers.waiting(a.p.getUUID()) != waiting || TempMobs.count() != mobs || Real.blocks() + Real.creatures() != 0 || !a.wire.outboundMessages().isEmpty()) {
					bad.add(p.id());
				}
			}
			Sched.cleanUp(null);
			Triggers.clear(null);
			TempMobs.removeAll();
			Real.tidy(a.p.level().getServer());
		}
		// And again with a friend close by, for the ones that need two.
		Fake b = join(helper, "Sam", helper.absolutePos(new BlockPos(3, 1, 1)));
		for (Prank p : Library.all()) {
			for (Fake f : List.of(a, b)) {
				f.wire.runPendingTasks();
				f.wire.outboundMessages().clear();
			}
			if (!Director.run(p, a.p)) {
				refused++;
				a.wire.runPendingTasks();
				b.wire.runPendingTasks();
				if (Sched.size() != 0 || Triggers.waiting(a.p.getUUID()) + Triggers.waiting(b.p.getUUID()) != 0 || TempMobs.count() != 0 || Real.blocks() + Real.creatures() != 0
						|| !a.wire.outboundMessages().isEmpty() || !b.wire.outboundMessages().isEmpty()) {
					bad.add(p.id() + " (with a friend)");
				}
			}
			Sched.cleanUp(null);
			Triggers.clear(null);
			TempMobs.removeAll();
			Real.tidy(a.p.level().getServer());
		}
		helper.getLevel().getServer().getPlayerList().remove(b.p);
		System.out.println("REFUSED " + refused + ", of which left something behind: " + bad.size() + " " + bad);
		helper.getLevel().getServer().getPlayerList().remove(a.p);
		helper.assertTrue(refused > 100, "Too few refused to be a fair check: " + refused);
		helper.assertTrue(bad.isEmpty(), "Couldn't run but still did something: " + bad);
		helper.succeed();
	}

	@GameTest
	public void offMeansOff(GameTestHelper helper) {
		Fake a = join(helper, "Casey", helper.absolutePos(new BlockPos(1, 1, 1)));
		var off = Settings.get().off;
		off.add(a.p.getUUID());
		helper.assertTrue(Director.surprise(1, null, a.p) == null, "Someone who is off got pranked");
		off.remove(a.p.getUUID());
		helper.assertTrue(Director.surprise(1, null, a.p) != null, "Someone who is back on didn't get pranked");
		Settings.get().levels.put(a.p.getUUID(), 4);
		helper.assertTrue(Director.autoLevel(a.p) == 4, "Their own level was ignored");
		Settings.get().levels.clear();
		helper.assertTrue(Director.autoLevel(a.p) == 1, "Should start at 1");
		Sched.cleanUp(null);
		Triggers.clear(null);
		helper.getLevel().getServer().getPlayerList().remove(a.p);
		helper.succeed();
	}

	/** An evening at each level at an ordinary base. Hardly any repeats, plenty of variety, and picking one never makes the game stutter. */
	@GameTest(maxTicks = 1000)
	public void anEveningStaysVaried(GameTestHelper helper) {
		var level = helper.getLevel();
		BlockPos mid = helper.absolutePos(new BlockPos(0, 0, 0)).offset(120, 40, 0);
		neighbourhood(level, mid);
		rainy(level, mid);
		helper.runAfterDelay(60, () -> evening(helper, mid));
	}

	private static void evening(GameTestHelper helper, BlockPos mid) {
		var level = helper.getLevel();
		long clock = clock(level, 6000);
		Fake a = join(helper, "Drew", mid);
		Fake b = join(helper, "Abe", mid.offset(3, 0, 0));
		a.p.getFoodData().setFoodLevel(14);
		for (int i = 0; i < 4; i++) {
			a.p.getInventory().setItem(i, new ItemStack(List.of(net.minecraft.world.item.Items.IRON_PICKAXE, net.minecraft.world.item.Items.BREAD, net.minecraft.world.item.Items.TORCH, net.minecraft.world.item.Items.DIRT).get(i)));
		}
		List<net.minecraft.world.entity.Entity> animals = new ArrayList<>();
		for (String name : new String[]{"cow", "sheep", "chicken", "pig", "cow", "sheep"}) {
			animals.add(Fx.mob(name).spawn(level, mid.offset(-3 + animals.size(), 0, 5), EntitySpawnReason.COMMAND));
		}
		List<String> wrong = new ArrayList<>();
		List<Long> took = new ArrayList<>();
		for (int l = 1; l <= 5; l++) {
			Director.freshDecks();
			Map<Kind, Integer> kinds = new java.util.EnumMap<>(Kind.class);
			Set<String> seen = new HashSet<>();
			int repeats = 0, none = 0;
			for (int i = 0; i < 30; i++) {
				BlockPos at = i % 3 == 0 ? mid.offset(0, 0, -11) : mid.offset(i % 5 - 2, 0, i % 4 - 1);
				a.p.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
				a.p.setOnGround(true);
				a.p.setYRot(a.p.getRandom().nextInt(360));
				long start = System.nanoTime();
				Prank p = Director.surprise(l, null, a.p);
				took.add((System.nanoTime() - start) / 1000);
				if (p == null) {
					none++;
				} else {
					kinds.merge(p.kind(), 1, Integer::sum);
					repeats += seen.add(p.id()) ? 0 : 1;
				}
				Sched.cleanUp(null);
				Triggers.clear(null);
				TempMobs.removeAll();
				Real.tidy(level.getServer());
			}
			System.out.println("EVENING " + l + ": " + seen.size() + " different of 30, repeats " + repeats + ", nothing " + none + ", " + kinds);
			if (repeats > 3 || none > 2 || kinds.size() < 6 || kinds.entrySet().stream().anyMatch(e -> e.getValue() > 15)) {
				wrong.add("level " + l + ": repeats " + repeats + ", nothing " + none + ", " + kinds);
			}
		}
		java.util.Collections.sort(took);
		System.out.println("TIME TO PICK middle " + took.get(took.size() / 2) + " us, 95% under " + took.get(took.size() * 95 / 100) + " us, worst " + took.getLast() + " us");
		Director.freshDecks();
		clock(level, clock);
		animals.forEach(net.minecraft.world.entity.Entity::discard);
		for (BlockPos pos : BlockPos.betweenClosed(mid.offset(-WIDE, -DEEP, -WIDE), mid.offset(WIDE, HIGH, WIDE))) {
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), 18);
		}
		level.getServer().getPlayerList().remove(a.p);
		level.getServer().getPlayerList().remove(b.p);
		helper.assertTrue(wrong.isEmpty(), "Too samey: " + wrong);
		helper.succeed();
	}

	@GameTest
	public void friendsCannotSeeTheCommands(GameTestHelper helper) {
		Fake a = join(helper, "Emery", helper.absolutePos(new BlockPos(1, 1, 1)));
		var commands = helper.getLevel().getServer().getCommands().suggestionBox();
		helper.assertTrue(!commands.parse("help", new ServerPlayerSuggestionContext(a.p)).parseResults().getContext().getNodes().isEmpty(), "This check should be able to find /help");
		for (String name : "0 1 2 3 4 5 menu tidy auto level off on again kind mute unmute find prank storm later gerald blame history status quiet pranks story roulette theme noticed report never allow panic".split(" ")) {
			helper.assertTrue(commands.parse(name, new ServerPlayerSuggestionContext(a.p)).parseResults().getContext().getNodes().isEmpty(), "A friend can see /" + name);
		}
		helper.getLevel().getServer().getPlayerList().remove(a.p);
		helper.succeed();
	}

	/** The new things to react to really are spotted from ordinary play, once each. */
	@GameTest
	public void momentsAreNoticed(GameTestHelper helper) {
		var level = helper.getLevel();
		BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
		Fake a = join(helper, "Frankie", at);
		ServerPlayer p = a.p;
		p.setHealth(20);
		Triggers.tick(p);
		List<Triggers.On> heard = new ArrayList<>();
		for (var on : Triggers.On.values()) {
			Triggers.arm(new Ctx(p), on, 99, 5, c -> heard.add(on));
		}
		Map<Triggers.On, Runnable> does = new LinkedHashMap<>();
		does.put(Triggers.On.LEVEL_UP, () -> p.experienceLevel++);
		does.put(Triggers.On.LOW, () -> p.setHealth(4));
		does.put(Triggers.On.DROP, () -> p.awardStat(net.minecraft.stats.Stats.DROP));
		does.put(Triggers.On.KILL, () -> p.awardStat(net.minecraft.stats.Stats.MOB_KILLS));
		Mob pig = (Mob) Fx.mob("pig").create(level, EntitySpawnReason.COMMAND);
		pig.snapTo(at.getX(), at.getY(), at.getZ(), 0, 0);
		level.addFreshEntity(pig);
		does.put(Triggers.On.MOUNT, () -> p.startRiding(pig, true, false));
		does.put(Triggers.On.DISMOUNT, p::stopRiding);
		does.put(Triggers.On.SLEEP, () -> p.setPose(net.minecraft.world.entity.Pose.SLEEPING));
		does.put(Triggers.On.CRAFT, () -> p.openMenu(new net.minecraft.world.SimpleMenuProvider((id, inventory, x) -> new net.minecraft.world.inventory.CraftingMenu(id, inventory), net.minecraft.network.chat.Component.literal("Crafting"))));
		does.remove(Triggers.On.SLEEP);
		does.forEach((on, run) -> {
			heard.clear();
			run.run();
			Triggers.tick(p);
			// What was set off happens a moment later.
			Sched.tick();
			Sched.tick();
			helper.assertTrue(heard.contains(on), "Didn't spot: " + on + ", only " + heard);
			heard.clear();
			for (int i = 0; i < 12; i++) {
				Triggers.tick(p);
				Sched.tick();
			}
			helper.assertTrue(!heard.contains(on), "Spotted twice: " + on);
		});
		p.closeContainer();
		pig.discard();
		Triggers.clear(null);
		Sched.cleanUp(null);
		level.getServer().getPlayerList().remove(p);
		helper.succeed();
	}

	/** Themes, bans, and going easier on someone who noticed. */
	@GameTest
	public void theHostStaysInControl(GameTestHelper helper) {
		try {
			control(helper);
		} finally {
			// Settings are saved, so a failure here mustn't change the next run.
			Settings.get().theme = "";
			Settings.get().banned.clear();
			Settings.get().levels.clear();
		}
	}

	private static void control(GameTestHelper helper) {
		Fake a = join(helper, "Jules", helper.absolutePos(new BlockPos(1, 1, 1)));
		Settings s = Settings.get();
		List<String> thin = new ArrayList<>();
		for (String theme : Themes.names()) {
			s.theme = theme;
			for (int level = 1; level <= 5; level++) {
				int now = level;
				long many = Library.all().stream().filter(p -> p.level() == now && Themes.suits(theme, p)).count();
				if (many < 3) {
					thin.add(theme + " " + level + ": " + many);
				}
			}
			for (int i = 0; i < 25; i++) {
				Prank p = Director.surprise(3, null, a.p);
				helper.assertTrue(p == null || Themes.suits(theme, p), "Doesn't suit " + theme + ": " + p);
				Sched.cleanUp(null);
				Triggers.clear(null);
				TempMobs.removeAll();
			}
		}
		s.theme = "";
		System.out.println("THIN THEMES " + thin);
		helper.assertTrue(thin.isEmpty(), "Not enough to pick from: " + thin);
		Library.of(1, Kind.SOUND).forEach(p -> s.banned.add(p.id()));
		helper.assertTrue(Director.surprise(1, Kind.SOUND, a.p) == null, "A banned prank got picked");
		s.banned.clear();
		Prank did = Director.surprise(3, null, a.p);
		int before = s.noticed[3];
		s.levels.put(a.p.getUUID(), 3);
		helper.assertTrue(Director.noticed(a.p) == did && s.noticed[3] == before + 1, "Noticing wasn't counted");
		helper.assertTrue(Director.autoLevel(a.p) == 2, "Should go easier after being noticed");
		s.levels.clear();
		Sched.cleanUp(null);
		Triggers.clear(null);
		TempMobs.removeAll();
		helper.getLevel().getServer().getPlayerList().remove(a.p);
		helper.succeed();
	}

	/** Whatever a prank brings along can sting, but never kill. Its fireworks don't hurt at all. */
	@GameTest
	public void nothingWeBringCanKill(GameTestHelper helper) {
		var level = helper.getLevel();
		BlockPos at = helper.absolutePos(new BlockPos(0, 2, 0));
		// Somebody new each time, as being hurt once protects you for a moment.
		var una = join(helper, "Una", at).p;
		var vic = join(helper, "Vic", at).p;
		var rocket = TempMobs.spawn(level, net.minecraft.world.entity.EntityTypes.FIREWORK_ROCKET, una.position(), e -> { });
		var bee = TempMobs.spawn(level, net.minecraft.world.entity.EntityTypes.BEE, una.position(), e -> { });
		var real = net.minecraft.world.entity.EntityTypes.BEE.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
		helper.assertTrue(!una.hurtServer(level, level.damageSources().fireworks(rocket, null), 7) && una.getHealth() == 20, "Our fireworks hurt somebody");
		helper.assertTrue(una.hurtServer(level, level.damageSources().mobAttack(bee), 2) && una.getHealth() < 20, "Stings should still hurt");
		vic.setHealth(5);
		helper.assertTrue(!vic.hurtServer(level, level.damageSources().mobAttack(bee), 7) && vic.getHealth() == 5, "One of our bees could have killed somebody");
		helper.assertTrue(vic.hurtServer(level, level.damageSources().mobAttack(real), 7), "Real bees are none of our business");
		rocket.discard();
		bee.discard();
		level.getServer().getPlayerList().remove(una);
		level.getServer().getPlayerList().remove(vic);
		helper.succeed();
	}

	/** Shut in a bare stone box there's still something to do, and never something they'd have no way of seeing. */
	@GameTest(maxTicks = 1000)
	public void onlyWhatTheyWouldNotice(GameTestHelper helper) {
		var level = helper.getLevel();
		BlockPos at = helper.absolutePos(new BlockPos(0, 0, 0)).offset(0, 90, 0);
		for (BlockPos pos : BlockPos.betweenClosed(at.offset(-4, -2, -4), at.offset(4, 5, 4))) {
			BlockPos in = pos.subtract(at);
			boolean wall = Math.abs(in.getX()) >= 3 || Math.abs(in.getZ()) >= 3 || in.getY() < 0 || in.getY() >= 4;
			level.setBlock(pos, (wall ? Blocks.STONE_BRICKS : Blocks.AIR).defaultBlockState(), 18);
		}
		helper.runAfterDelay(60, () -> inABox(helper, at));
	}

	private static void inABox(GameTestHelper helper, BlockPos at) {
		var level = helper.getLevel();
		Fake a = join(helper, "Nia", at);
		List<String> wrong = new ArrayList<>();
		for (int l = 1; l <= 5; l++) {
			Director.freshDecks();
			Set<String> did = new HashSet<>();
			for (int i = 0; i < 30; i++) {
				a.p.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
				a.p.setOnGround(true);
				Prank x = Director.surprise(l, null, a.p);
				if (x == null) {
					wrong.add("nothing to do at level " + l);
				} else {
					did.add(x.id());
					if (EnumSet.of(Kind.SKY, Kind.BUILD, Kind.HOME, Kind.ANIMAL).contains(x.kind())) {
						wrong.add(x.id() + " in a bare box");
					}
				}
				Sched.cleanUp(null);
				Triggers.clear(null);
				TempMobs.removeAll();
				Real.tidy(level.getServer());
			}
			System.out.println("IN A BOX " + l + ": " + did.size() + " different of 30 " + did);
		}
		Director.freshDecks();
		for (BlockPos pos : BlockPos.betweenClosed(at.offset(-4, -2, -4), at.offset(4, 5, 4))) {
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), 18);
		}
		level.getServer().getPlayerList().remove(a.p);
		helper.assertTrue(wrong.isEmpty(), wrong.size() + " wrong, such as " + wrong.stream().distinct().limit(6).toList());
		helper.succeed();
	}

	/** None at 1 to 3, a few at 4, lots at 5. And auto starts gently whatever was set before. */
	@GameTest
	public void achievementsAndAuto(GameTestHelper helper) {
		Fake a = join(helper, "Lee", helper.absolutePos(new BlockPos(1, 1, 1)));
		for (int level = 1; level <= 5; level++) {
			int many = 0;
			for (int i = 0; i < 60; i++) {
				Prank p = Director.surprise(level, null, a.p);
				many += p != null && p.kind() == Kind.ACHIEVEMENT ? 1 : 0;
				Sched.cleanUp(null);
				Triggers.clear(null);
				TempMobs.removeAll();
			}
			System.out.println("ACHIEVEMENTS " + level + ": " + Library.of(level, Kind.ACHIEVEMENT).size() + " exist, " + many + " of 60 picks");
			helper.assertTrue(level < 4 ? many == 0 && Library.of(level, Kind.ACHIEVEMENT).isEmpty() : level == 4 ? many <= 12 && Library.of(level, Kind.ACHIEVEMENT).size() >= 3 : many >= 12, "Wrong amount at level " + level + ": " + many);
		}
		Settings.get().level = 4;
		Settings.get().levels.put(a.p.getUUID(), 5);
		Director.autoStart();
		helper.assertTrue(Director.autoLevel(a.p) == 1, "Auto should start at level 1");
		helper.getLevel().getServer().getPlayerList().remove(a.p);
		helper.succeed();
	}
}
