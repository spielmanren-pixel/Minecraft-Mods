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
		return new Fake(p, wire);
	}

	@GameTest
	public void thereAreEnough(GameTestHelper helper) {
		Set<String> texts = new HashSet<>();
		List<String> same = new ArrayList<>();
		Map<Integer, Integer> levels = new LinkedHashMap<>();
		Map<Kind, Integer> kinds = new LinkedHashMap<>();
		for (Prank p : Library.all()) {
			if (!texts.add(p.kind().key() + p.text())) {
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
		helper.assertTrue(Library.all().size() >= 1000, "Only " + Library.all().size());
		helper.assertTrue(kinds.size() == Kind.values().length, "Some kinds are empty");
		helper.succeed();
	}

	@GameTest
	public void addsNothingToTheGame(GameTestHelper helper) {
		BuiltInRegistries.REGISTRY.forEach(registry -> registry.keySet().forEach(id ->
				helper.assertTrue(!id.getNamespace().equals(SomethingsOff.ID), "Friends without the mod couldn't join because of " + id)));
		helper.succeed();
	}

	@GameTest(maxTicks = 400)
	public void everyPrankWorksAndNothingRealChanges(GameTestHelper helper) {
		var level = helper.getLevel();
		BlockPos mid = helper.absolutePos(new BlockPos(0, 0, 0)).offset(0, 40, 0);
		Map<BlockPos, BlockState> scene = new LinkedHashMap<>();
		for (BlockPos pos : BlockPos.betweenClosed(mid.offset(-34, -1, -34), mid.offset(34, -1, 34))) {
			level.setBlock(pos, Blocks.GRASS_BLOCK.defaultBlockState(), 18);
		}
		// One of every block, laid out around them.
		List<BlockPos> spots = new ArrayList<>();
		for (int y = 0; y <= 4; y += 2) {
			for (int x = -10; x <= 10; x += 2) {
				for (int z = -10; z <= 10; z += 2) {
					if (x * x + z * z > 40) {
						spots.add(mid.offset(x, y, z));
					}
				}
			}
		}
		Fake a = join(helper, "Alex", mid);
		Fake b = join(helper, "Blake", mid.offset(2, 0, 2));
		a.check(helper, "joining");
		b.check(helper, "joining");
		for (String mob : new String[]{"cow", "sheep", "zombie", "chicken", "pig", "villager"}) {
			Mob m = (Mob) Fx.mob(mob).create(level, EntitySpawnReason.COMMAND);
			m.snapTo(mid.getX() + 3.5, mid.getY(), mid.getZ() + 1.5, 0, 0);
			level.addFreshEntity(m);
		}
		SomethingsOff.failures = 0;
		remember(a.p, mid);
		remember(b.p, mid);
		io.github.somethingsoff.pranks.Places.anywhere = true;
		Set<Prank> todo = new java.util.LinkedHashSet<>(Library.all());
		List<net.minecraft.world.level.block.Block> blocks = BuiltInRegistries.BLOCK.stream().filter(x -> !x.defaultBlockState().isAir() && x != Blocks.LAVA && x != Blocks.FIRE).toList();
		List<Item> items = BuiltInRegistries.ITEM.stream().filter(i -> i != net.minecraft.world.item.Items.AIR).toList();

		// Go through every block and item in the game, so each prank finds what it needs at some point.
		int packets = 0;
		for (int round = 0; !todo.isEmpty() && round * spots.size() < blocks.size(); round++) {
			for (int i = 0; i < spots.size(); i++) {
				int n = round * spots.size() + i;
				BlockState state = n < blocks.size() ? blocks.get(n).defaultBlockState() : Blocks.AIR.defaultBlockState();
				level.setBlock(spots.get(i), state, 18);
				if (level.getBlockEntity(spots.get(i)) instanceof SignBlockEntity sign) {
					sign.updateText(t -> t.asMutable().setLine(0, net.minecraft.network.chat.Component.literal("Storage Room")).setLine(1, net.minecraft.network.chat.Component.literal("Keep out")).asImmutable(),
							net.minecraft.world.level.block.entity.SignTextSlot.FRONT);
				}
			}
			spots.forEach(pos -> scene.put(pos, level.getBlockState(pos)));
			packets += tryAll(helper, a, b, todo, mid);
			scene.forEach((pos, was) -> helper.assertTrue(level.getBlockState(pos) == was, "The real world changed at " + was));
		}
		// Again, with everything the other way round: doors open, crops grown, someone hurt and hungry, a chest open.
		a.p.setHealth(14);
		a.p.getFoodData().setFoodLevel(12);
		a.p.experienceLevel = 30;
		b.p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(net.minecraft.world.item.Items.IRON_HELMET));
		b.p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(net.minecraft.world.item.Items.IRON_CHESTPLATE));
		b.p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, new ItemStack(net.minecraft.world.item.Items.IRON_LEGGINGS));
		b.p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, new ItemStack(net.minecraft.world.item.Items.IRON_BOOTS));
		b.p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(net.minecraft.world.item.Items.STICK));
		level.getEntitiesOfClass(net.minecraft.world.entity.animal.sheep.Sheep.class, a.p.getBoundingBox().inflate(20)).forEach(s -> s.setColor(net.minecraft.world.item.DyeColor.BLUE));
		Set<Prank> menus = new java.util.LinkedHashSet<>(Library.all().stream().filter(p -> p.kind() == Kind.MENU).toList());
		todo.addAll(menus);
		List<BlockState> turned = new ArrayList<>();
		for (var block : blocks) {
			var state = block.defaultBlockState();
			for (var property : state.getProperties()) {
				if (property instanceof net.minecraft.world.level.block.state.properties.BooleanProperty || property instanceof net.minecraft.world.level.block.state.properties.IntegerProperty) {
					state = state.cycle(property);
				}
			}
			if (state != block.defaultBlockState()) {
				turned.add(state);
			}
		}
		for (int i = 0; i < turned.size(); i += spots.size()) {
			for (int k = 0; k < spots.size() && i + k < turned.size(); k++) {
				level.setBlock(spots.get(k), turned.get(i + k), 18);
			}
			a.p.openMenu(new net.minecraft.world.SimpleMenuProvider((id, inventory, p) -> net.minecraft.world.inventory.ChestMenu.threeRows(id, inventory), net.minecraft.network.chat.Component.literal("Chest")));
			packets += tryAll(helper, a, b, todo, mid);
		}
		a.p.closeContainer();
		spots.forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), 18));
		packets += tryAll(helper, a, b, todo, mid);
		for (int i = 0; i < items.size() && !todo.isEmpty(); i += 9) {
			for (int s = 0; s < 9; s++) {
				ItemStack stack = i + s < items.size() ? new ItemStack(items.get(i + s)) : ItemStack.EMPTY;
				if (stack.isDamageableItem()) {
					stack.setDamageValue(1);
				}
				a.p.getInventory().setItem(s, stack.copyWithCount(Math.min(30, stack.getMaxStackSize())));
			}
			List<ItemStack> before = bag(a.p);
			todo.stream().filter(p -> EnumSet.of(Kind.ITEM, Kind.LOOKS, Kind.CHAOS, Kind.GERALD, Kind.BLAME, Kind.PARTICLE, Kind.HABIT, Kind.DUO, Kind.ACHIEVEMENT).contains(p.kind())).toList().forEach(p -> {
				if (Director.run(p, a.p)) {
					todo.remove(p);
				}
			});
			Sched.cleanUp(null);
			packets += a.check(helper, "items");
			List<ItemStack> after = bag(a.p);
			for (int s = 0; s < 9; s++) {
				helper.assertTrue(ItemStack.matches(before.get(s), after.get(s)), "A real item changed: " + before.get(s));
			}
		}
		System.out.println("CHECKED " + packets + " packets, couldn't set up " + todo.size() + ": " + todo.stream().map(Prank::id).toList());
		System.out.println("MISTAKES " + Library.problems());
		helper.assertTrue(Library.problems().isEmpty(), "Wrong names: " + Library.problems());
		helper.assertTrue(SomethingsOff.failures == 0, SomethingsOff.failures + " pranks had errors, see the log");
		helper.assertTrue(todo.size() < 25, "Too many pranks never ran: " + todo.size());

		io.github.somethingsoff.pranks.Places.anywhere = false;
		// Afterwards: nothing left over.
		for (Fake f : List.of(a, b)) {
			helper.assertTrue(f.p.isAlive() && f.p.getHealth() == (f == a ? 14 : 20), "Somebody got hurt");
			f.p.getAttributes().getSyncableAttributes().forEach(s -> helper.assertTrue(
					s.getModifiers().stream().noneMatch(m -> m.id().getNamespace().equals(SomethingsOff.ID)), "Still changed: " + s.getAttribute()));
		}
		TempMobs.removeAll();
		helper.assertTrue(Sched.size() == 0 && TempMobs.count() == 0, "Something was left behind");
		level.getServer().getPlayerList().remove(a.p);
		level.getServer().getPlayerList().remove(b.p);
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
		for (int i = 0; i < 1000; i++) {
			p.setPos(mid.getX() + 0.5 + 12 * Math.cos(i / 40.0), mid.getY(), mid.getZ() + 0.5 + 12 * Math.sin(i / 40.0));
			Triggers.remember(p);
		}
		p.setPos(mid.getX() + 0.5, mid.getY(), mid.getZ() + 0.5);
	}

	private static List<ItemStack> bag(ServerPlayer p) {
		List<ItemStack> all = new ArrayList<>();
		for (int i = 0; i < 9; i++) {
			all.add(p.getInventory().getItem(i).copy());
		}
		return all;
	}

	private static int tryAll(GameTestHelper helper, Fake a, Fake b, Set<Prank> todo, BlockPos mid) {
		int packets = 0;
		List<Prank> done = new ArrayList<>();
		int last = 0;
		// Lowest levels first, never mixing the ones that may show achievements with the ones that mustn't.
		for (Prank p : todo.stream().sorted(java.util.Comparator.comparingInt(Prank::level)).toList()) {
			if (last < 4 && p.level() >= 4) {
				packets += finish(helper, a, b, done);
			}
			last = p.level();
			a.p.setPos(mid.getX() + 0.5, mid.getY(), mid.getZ() + 0.5);
			a.p.setOnGround(true);
			if (Director.run(p, a.p)) {
				done.add(p);
				todo.remove(p);
			}
			if (done.size() == 60) {
				packets += finish(helper, a, b, done);
			}
		}
		return packets + finish(helper, a, b, done);
	}

	/** Sets off everything that was waiting for an action, then runs the clock past the longest prank. */
	private static int finish(GameTestHelper helper, Fake a, Fake b, List<Prank> done) {
		if (done.isEmpty()) {
			return 0;
		}
		String names = "One of " + done.getFirst().id() + " to " + done.getLast().id();
		boolean slow = done.stream().anyMatch(p -> p.kind() == Kind.SLOWBURN || p.kind() == Kind.STORY);
		int before = achievements;
		int packets = 0;
		for (int t = 0; t < (slow ? 74000 : 2700); t++) {
			if (t == 5 || t == 60) {
				for (var on : Triggers.On.values()) {
					Triggers.fire(a.p, on);
				}
			}
			Sched.tick();
			if (t % 200 == 0) {
				packets += a.check(helper, names) + b.check(helper, names);
			}
		}
		packets += a.check(helper, names) + b.check(helper, names);
		if (done.stream().allMatch(p -> p.level() < 4)) {
			helper.assertTrue(achievements == before, names + " showed an achievement below level 4");
		}
		Triggers.clear(null);
		Sched.cleanUp(null);
		TempMobs.removeAll();
		done.clear();
		return packets;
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
				if (Sched.size() != tasks || Triggers.waiting(a.p.getUUID()) != waiting || TempMobs.count() != mobs || !a.wire.outboundMessages().isEmpty()) {
					bad.add(p.id());
				}
			}
			Sched.cleanUp(null);
			Triggers.clear(null);
			TempMobs.removeAll();
		}
		// And again with a friend close by, for the ones that need two.
		Fake b = join(helper, "Sam", helper.absolutePos(new BlockPos(3, 1, 1)));
		for (Prank p : Library.all()) {
			if (!EnumSet.of(Kind.BLAME, Kind.DUO, Kind.GHOST, Kind.WALKER, Kind.LOOKS, Kind.ACHIEVEMENT).contains(p.kind())) {
				continue;
			}
			for (Fake f : List.of(a, b)) {
				f.wire.runPendingTasks();
				f.wire.outboundMessages().clear();
			}
			if (!Director.run(p, a.p)) {
				refused++;
				a.wire.runPendingTasks();
				b.wire.runPendingTasks();
				if (Sched.size() != 0 || Triggers.waiting(a.p.getUUID()) + Triggers.waiting(b.p.getUUID()) != 0 || TempMobs.count() != 0
						|| !a.wire.outboundMessages().isEmpty() || !b.wire.outboundMessages().isEmpty()) {
					bad.add(p.id() + " (with a friend)");
				}
			}
			Sched.cleanUp(null);
			Triggers.clear(null);
			TempMobs.removeAll();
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

	@GameTest
	public void itStaysVaried(GameTestHelper helper) {
		Fake a = join(helper, "Drew", helper.absolutePos(new BlockPos(1, 1, 1)));
		Set<String> seen = new HashSet<>();
		Set<Kind> kinds = EnumSet.noneOf(Kind.class);
		long slowest = 0;
		for (int i = 0; i < 60; i++) {
			long start = System.nanoTime();
			Prank p = Director.surprise(2, null, a.p);
			slowest = Math.max(slowest, System.nanoTime() - start);
			helper.assertTrue(p != null && seen.add(p.id()), "Repeated too soon: " + p);
			kinds.add(p.kind());
		}
		System.out.println("SLOWEST PICK " + slowest / 1000000 + " ms");
		helper.assertTrue(kinds.size() >= 9, "Too samey: " + kinds);
		Sched.cleanUp(null);
		Triggers.clear(null);
		helper.getLevel().getServer().getPlayerList().remove(a.p);
		helper.succeed();
	}

	@GameTest
	public void friendsCannotSeeTheCommands(GameTestHelper helper) {
		Fake a = join(helper, "Emery", helper.absolutePos(new BlockPos(1, 1, 1)));
		var commands = helper.getLevel().getServer().getCommands().suggestionBox();
		helper.assertTrue(!commands.parse("help", new ServerPlayerSuggestionContext(a.p)).parseResults().getContext().getNodes().isEmpty(), "This check should be able to find /help");
		for (String name : "0 1 2 3 4 5 auto level off on again kind mute unmute find prank storm later gerald blame history status quiet pranks story roulette theme noticed report never allow panic".split(" ")) {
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
				if (many < 8) {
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

	/** Place pranks only happen in their own sort of place. */
	@GameTest
	public void placesAreRight(GameTestHelper helper) {
		Fake a = join(helper, "Kit", helper.absolutePos(new BlockPos(0, 0, 0)).offset(0, 60, 0));
		var where = io.github.somethingsoff.pranks.Places.WHERE;
		for (String no : "cave nether end water riding furnace farm forest desert village home library".split(" ")) {
			helper.assertTrue(!where.get(no).test(new Ctx(a.p)), "Thinks an empty sky is: " + no);
		}
		for (int x = -2; x <= 2; x++) {
			for (int y = 0; y <= 1; y++) {
				helper.getLevel().setBlock(a.p.blockPosition().offset(x, y, 4), Blocks.BOOKSHELF.defaultBlockState(), 18);
			}
		}
		helper.assertTrue(where.get("library").test(new Ctx(a.p)), "Didn't see the bookshelves");
		for (int x = -2; x <= 2; x++) {
			for (int y = 0; y <= 1; y++) {
				helper.getLevel().setBlock(a.p.blockPosition().offset(x, y, 4), Blocks.AIR.defaultBlockState(), 18);
			}
		}
		helper.getLevel().getServer().getPlayerList().remove(a.p);
		helper.succeed();
	}

	/**
	 * Long sessions at each level, for someone at an ordinary base with a friend, animals and a full hotbar.
	 * No kind takes over, early or late. Several sessions are added up, so luck doesn't decide it.
	 */
	@GameTest
	public void balance(GameTestHelper helper) {
		int sessions = 5;
		var level = helper.getLevel();
		BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
		Fake a = join(helper, "Bea", at);
		Fake b = join(helper, "Abe", at.offset(3, 0, 0));
		String[] items = {"stone_pickaxe", "iron_sword", "torch", "bread", "oak_planks", "cobblestone", "coal", "iron_ingot", "bucket"};
		for (int i = 0; i < items.length; i++) {
			a.p.getInventory().setItem(i, new ItemStack(BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(items[i]))));
		}
		String[] blocks = {"grass_block", "stone", "cobblestone", "oak_log", "oak_planks", "andesite", "gravel", "chest", "furnace", "crafting_table", "oak_sign", "birch_leaves", "oak_fence_gate", "lever", "oak_trapdoor", "white_wool", "glass", "barrel"};
		List<BlockPos> built = new ArrayList<>();
		for (int i = 0; i < blocks.length; i++) {
			BlockPos pos = at.offset(i % 6 - 2, 0, 3 + i / 6 * 2);
			level.setBlock(pos, BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(blocks[i])).defaultBlockState(), 18);
			built.add(pos);
		}
		List<net.minecraft.world.entity.Entity> animals = new ArrayList<>();
		for (String name : new String[]{"cow", "sheep", "chicken", "pig"}) {
			animals.add(BuiltInRegistries.ENTITY_TYPE.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(name)).spawn(level, at.offset(-3, 0, animals.size()), EntitySpawnReason.COMMAND));
		}
		List<String> wrong = new ArrayList<>();
		for (int l = 1; l <= 5; l++) {
			List<Map<Kind, Integer>> halves = List.of(new java.util.EnumMap<>(Kind.class), new java.util.EnumMap<>(Kind.class));
			int repeats = 0;
			for (int session = 0; session < sessions; session++) {
				Director.freshDecks();
				Set<String> seen = new HashSet<>();
				for (int i = 0; i < 200; i++) {
					Prank p = Director.surprise(l, null, a.p);
					helper.assertTrue(p != null, "Nothing to do at level " + l);
					halves.get(i / 100).merge(p.kind(), 1, Integer::sum);
					repeats += seen.add(p.id()) ? 0 : 1;
					Sched.cleanUp(null);
					Triggers.clear(null);
					TempMobs.removeAll();
				}
			}
			for (int half = 0; half < 2; half++) {
				Map<Kind, Integer> percent = halves.get(half);
				percent.replaceAll((k, n) -> Math.round(n / (float) sessions));
				System.out.println("BALANCE " + l + (half == 0 ? " early " : " late ") + percent);
				for (var e : percent.entrySet()) {
					boolean loud = l == 5 && (e.getKey() == Kind.ACHIEVEMENT || e.getKey() == Kind.CHAOS);
					if (e.getValue() > (loud ? 40 : 18)) {
						wrong.add("level " + l + (half == 0 ? " early " : " late ") + e);
					}
				}
			}
			System.out.println("BALANCE " + l + " repeats " + repeats);
		}
		Director.freshDecks();
		animals.forEach(net.minecraft.world.entity.Entity::discard);
		built.forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), 18));
		level.getServer().getPlayerList().remove(a.p);
		level.getServer().getPlayerList().remove(b.p);
		helper.assertTrue(wrong.isEmpty(), "Too much of one kind: " + wrong);
		helper.succeed();
	}

	/** None at 1 to 3, a few at 4, lots at 5. And auto starts gently whatever was set before. */
	@GameTest
	public void achievementsAndAuto(GameTestHelper helper) {
		Fake a = join(helper, "Lee", helper.absolutePos(new BlockPos(1, 1, 1)));
		for (int level = 1; level <= 5; level++) {
			int many = 0;
			for (int i = 0; i < 150; i++) {
				Prank p = Director.surprise(level, null, a.p);
				many += p != null && p.kind() == Kind.ACHIEVEMENT ? 1 : 0;
				Sched.cleanUp(null);
				Triggers.clear(null);
				TempMobs.removeAll();
			}
			System.out.println("ACHIEVEMENTS " + level + ": " + Library.of(level, Kind.ACHIEVEMENT).size() + " exist, " + many + " of 150 picks");
			helper.assertTrue(level < 4 ? many == 0 && Library.of(level, Kind.ACHIEVEMENT).isEmpty() : level == 4 ? many >= 1 && many <= 15 : many >= 30, "Wrong amount at level " + level + ": " + many);
		}
		Settings.get().level = 4;
		Settings.get().levels.put(a.p.getUUID(), 5);
		Director.autoStart();
		helper.assertTrue(Director.autoLevel(a.p) == 1, "Auto should start at level 1");
		helper.getLevel().getServer().getPlayerList().remove(a.p);
		helper.succeed();
	}
}
