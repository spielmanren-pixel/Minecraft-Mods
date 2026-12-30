package dev.matchpoint.test;

import static dev.matchpoint.test.TestWorld.*;

import dev.matchpoint.ArenaMap;
import dev.matchpoint.Loadout;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Peek;
import dev.matchpoint.Phase;
import dev.matchpoint.Settings;
import dev.matchpoint.Twist;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/** The different ways to play and win. Named parts can run on their own. */
public class ModesTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!wanted("modes") && !wanted("goals")) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			BlockPos middle = server.computeOnServer(s -> {
				for (int i = 1; i <= 3; i++) join(s, "Friend" + i);
				return host(s).blockPosition();
			});
			context.waitTicks(20);
			Map<String, String> before = server.computeOnServer(s -> snapshot(s.overworld(), middle, 40));
			if (wanted("modes")) {
				loadouts(server);
				choosing(context, server);
				twists(context, server);
				pause(context, server);
			}
			if (wanted("goals")) {
				hill(context, server);
				kills(context, server);
				rounds(context, server);
				suddenDeath(context, server);
			}
			reset(server);
			server.runOnServer(s -> {
				same(before, snapshot(s.overworld(), middle, 40), "Everything is put back after all of that");
				for (ServerPlayer p : s.getPlayerList().getPlayers()) {
					for (var a : List.of(Attributes.SCALE, Attributes.GRAVITY, Attributes.MOVEMENT_SPEED, Attributes.ATTACK_SPEED, Attributes.ATTACK_KNOCKBACK, Attributes.MAX_HEALTH, Attributes.ENTITY_INTERACTION_RANGE, Attributes.ATTACK_DAMAGE)) {
						if (!p.getAttribute(a).getModifiers().stream().allMatch(m -> !m.id().getNamespace().equals("matchpoint"))) throw new AssertionError(p.getPlainTextName() + " still has a changed " + a);
					}
				}
				check(!s.tickRateManager().isFrozen(), "Nothing is left changed on players or the game");
			});
		}
	}

	static void reset(TestServerContext server) {
		action(server, "reset", null);
		waitFor(server, Phase.IDLE, 1200);
		if (!Peek.wrongBlocks().isEmpty()) throw new AssertionError("A map asks for blocks that don't exist: " + Peek.wrongBlocks());
	}

	private static Loadout loadout(MinecraftServer s, String name, ItemStack... items) {
		Loadout loadout = new Loadout();
		loadout.id = name;
		loadout.name = name;
		loadout.write(List.of(items), s.registryAccess());
		return loadout;
	}

	static Settings withLoadouts(TestServerContext server) {
		Settings settings = new Settings();
		settings.gatherMode = Settings.GatherMode.LOADOUT;
		settings.spacing = 12;
		settings.starterGear = Settings.StarterGear.NONE;
		settings.loadout = "Knight";
		settings.loadouts = new ArrayList<>(server.computeOnServer(s -> {
			ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
			sword.enchant(s.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS), 5);
			return List.of(loadout(s, "Knight", sword), loadout(s, "Archer", new ItemStack(Items.BOW), new ItemStack(Items.ARROW, 48)));
		}));
		return settings;
	}

	private static void loadouts(TestServerContext server) {
		Settings settings = withLoadouts(server);
		// A ban left over from another kind of round must not eat someone's loadout.
		settings.items.add("minecraft:bow");
		settings.noEnchantments = true;
		server.runOnServer(s -> settings.loadoutPicks.put(friend(s, "Friend1").getStringUUID(), "Archer"));
		action(server, "start", settings);
		waitFor(server, Phase.FIGHT, 400);
		server.waitFor(s -> s.getTickCount() % 10 == 0, 20);
		server.runOnServer(s -> {
			check(friend(s, "Friend1").getInventory().getItem(0).is(Items.BOW) && friend(s, "Friend1").getInventory().getItem(1).getCount() == 48, "One player gets their own loadout");
			for (String name : List.of("Friend2", "Friend3", "Player0")) {
				check(friend(s, name).getInventory().getItem(0).is(Items.DIAMOND_SWORD) && friend(s, name).getInventory().getItem(0).isEnchanted(), name + " gets the shared loadout, enchanted");
			}
		});
		reset(server);
	}

	private static void choosing(ClientGameTestContext context, TestServerContext server) {
		Settings settings = withLoadouts(server);
		settings.loadout = Settings.PLAYERS_CHOOSE;
		action(server, "start", settings);
		waitFor(server, Phase.GATHER, 100);
		context.waitTicks(10);
		context.takeScreenshot("choose-loadout");
		server.runOnServer(s -> {
			Friend one = new Friend(s, "Friend1").look();
			check(one.title().equals("Choose your loadout") && one.shows("Knight") && one.shows("Archer") && one.says().contains("48 Arrow"), "Everyone gets a page with pictures of what there is");
			one.click("Archer");
			check(one.says().contains("This one's yours"), "One click picks one");
			check(friend(s, "Friend1").gameMode() == GameType.ADVENTURE, "Nobody can grab items while choosing");
			for (ServerPlayer p : s.getPlayerList().getPlayers()) s.getCommands().performPrefixedCommand(p.createCommandSourceStack(), p.getPlainTextName().equals("Friend3") ? "loadout 2" : "loadout 1");
		});
		waitFor(server, Phase.FIGHT, 200);
		server.runOnServer(s -> check(friend(s, "Friend3").getInventory().getItem(0).is(Items.BOW) && friend(s, "Friend2").getInventory().getItem(0).is(Items.DIAMOND_SWORD), "Players without the mod can choose their loadout"));
		reset(server);
	}

	private static void twists(ClientGameTestContext context, TestServerContext server) {
		for (Twist twist : Twist.values()) {
			// The newer ones are in ExtrasTest.
			if (!List.of(Twist.MOON, Twist.SPEED, Twist.TINY, Twist.GIANT, Twist.HEAVY, Twist.REACH, Twist.KNOCKBACK, Twist.VAMPIRE, Twist.SWAP).contains(twist)) continue;
			Settings settings = withLoadouts(server);
			settings.twists.add(twist);
			settings.noCooldown = twist == Twist.SPEED;
			settings.showHealth = twist == Twist.GIANT;
			settings.reveal = Settings.Reveal.FLASHING;
			action(server, "start", settings);
			waitFor(server, Phase.FIGHT, 400);
			context.waitTicks(5);
			if (twist == Twist.GIANT) {
				server.runOnServer(s -> check(friend(s, "Friend1").getScale() == 1.5f, "Giants are bigger"));
				context.takeScreenshot("giants");
			}
			if (twist == Twist.SPEED) {
				server.runOnServer(s -> check(friend(s, "Friend1").getAttributeValue(Attributes.ATTACK_SPEED) > 500 && friend(s, "Friend1").getSpeed() > 0.15, "Super speed and no cooldown work"));
			}
			if (twist == Twist.VAMPIRE) {
				context.waitTicks(20);
				server.runOnServer(s -> {
					ServerPlayer by = friend(s, "Friend1"), victim = friend(s, "Friend2");
					by.setHealth(5);
					victim.hurtServer(victim.level(), victim.damageSources().playerAttack(by), 6);
					check(by.getHealth() > 7.5f && by.getHealth() <= 8, "Vampires heal half of what they deal: " + by.getHealth());
				});
			}
			if (twist == Twist.SWAP) {
				Map<String, Vec3> at = server.computeOnServer(s -> {
					Map<String, Vec3> places = new java.util.HashMap<>();
					s.getPlayerList().getPlayers().forEach(p -> places.put(p.getPlainTextName(), p.position()));
					return places;
				});
				server.waitFor(s -> s.getPlayerList().getPlayers().stream().allMatch(p -> p.position().distanceTo(at.get(p.getPlainTextName())) > 5), 950);
				check(true, "Everyone swaps places");
				// From here to the first minute, then watch for three flashes.
				server.waitFor(s -> host(s).hasEffect(MobEffects.GLOWING), 400);
				int flashes = 1;
				boolean lit = true;
				for (int i = 0; i < 100; i++) {
					context.waitTick();
					boolean now = server.computeOnServer(s -> host(s).hasEffect(MobEffects.GLOWING));
					if (now && !lit) flashes++;
					lit = now;
				}
				check(flashes == 3 && !lit, "Players flash three times and go dark again: " + flashes);
			}
			action(server, "stop", null);
			reset(server);
		}
	}

	private static void pause(ClientGameTestContext context, TestServerContext server) {
		Settings settings = withLoadouts(server);
		action(server, "start", settings);
		waitFor(server, Phase.FIGHT, 400);
		context.waitTicks(30);
		server.runOnServer(s -> EntityTypes.PIG.spawn(s.overworld(), host(s).blockPosition().offset(3, 6, 3), EntitySpawnReason.COMMAND));
		action(server, "pause", null);
		context.waitTicks(5);
		double pig = server.computeOnServer(s -> s.overworld().getEntities(EntityTypes.PIG, e -> true).getFirst().getY());
		context.waitTicks(20);
		context.takeScreenshot("paused");
		server.runOnServer(s -> {
			ServerPlayer a = friend(s, "Friend1");
			check(s.overworld().getEntities(EntityTypes.PIG, e -> true).getFirst().getY() == pig, "A pause stops mobs in mid-air");
			check(!a.hurtServer(a.level(), a.damageSources().playerAttack(host(s)), 5), "Nobody can be hurt while paused");
		});
		action(server, "pause", null);
		context.waitTicks(20);
		server.runOnServer(s -> check(s.tickRateManager().isFrozen(), "Resuming counts down 3, 2, 1 first"));
		context.waitTicks(60);
		server.runOnServer(s -> {
			ServerPlayer a = friend(s, "Friend1");
			check(s.overworld().getEntities(EntityTypes.PIG, e -> true).getFirst().getY() < pig, "Resume carries on");
			check(a.hurtServer(a.level(), a.damageSources().playerAttack(host(s)), 5), "And fighting works again");
		});
		// Stopping while paused must not leave the world frozen.
		action(server, "pause", null);
		reset(server);
		server.runOnServer(s -> check(!s.tickRateManager().isFrozen(), "Reset ends a pause"));
	}

	private static void hill(ClientGameTestContext context, TestServerContext server) {
		Settings settings = withLoadouts(server);
		settings.goal = Settings.Goal.HILL;
		settings.hillSeconds = 10;
		settings.map = ArenaMap.LAVA_BRIDGES;
		settings.mapSize = Settings.MapSize.SMALL;
		action(server, "start", settings);
		waitFor(server, Phase.FIGHT, 1200);
		server.runOnServer(s -> {
			Vec3 middle = Vec3.ZERO;
			for (ServerPlayer p : s.getPlayerList().getPlayers()) middle = middle.add(p.position().scale(0.25));
			BlockPos top = s.overworld().getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, BlockPos.containing(middle));
			friend(s, "Friend1").teleportTo(middle.x, top.getY(), middle.z);
			host(s).setXRot(20);
		});
		context.waitTicks(120);
		context.takeScreenshot("hill");
		server.runOnServer(s -> check(Matchpoint.game().phase() == Phase.FIGHT, "Holding the hill takes the full time"));
		waitFor(server, Phase.ENDED, 140);
		context.waitTicks(10);
		context.takeScreenshot("hill-won");
	}

	/** Clicks Respawn for a friend. */
	static void respawn(TestServerContext server, ClientGameTestContext context, String name) {
		server.runOnServer(s -> {
			ServerPlayer p = friend(s, name);
			p.connection.handleClientCommand(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
			p.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
		});
		context.waitTicks(4);
	}

	private static void kills(ClientGameTestContext context, TestServerContext server) {
		reset(server);
		Settings settings = withLoadouts(server);
		settings.goal = Settings.Goal.MOST_KILLS;
		settings.fightMinutes = 1;
		settings.killItem = Settings.KillItem.PICKED;
		settings.lightning = true;
		settings.starterGear = Settings.StarterGear.IRON;
		settings.building = false;
		action(server, "start", settings);
		waitFor(server, Phase.FIGHT, 400);
		server.runOnServer(s -> check(friend(s, "Friend1").getInventory().getItem(38).is(Items.IRON_CHESTPLATE) && friend(s, "Friend1").gameMode() == GameType.ADVENTURE, "Starter gear and no building work"));
		context.waitTicks(70);
		for (int i = 0; i < 3; i++) {
			slay(server, "Friend1", "Friend2");
			respawn(server, context, "Friend1");
			server.runOnServer(s -> {
				ServerPlayer p = friend(s, "Friend1");
				check(p.isAlive() && p.gameMode() == GameType.ADVENTURE && p.getInventory().getItem(0).is(Items.DIAMOND_SWORD) && p.getInventory().getItem(38).is(Items.IRON_CHESTPLATE), "You come back with your gear");
				check(!p.hurtServer(p.level(), p.damageSources().playerAttack(friend(s, "Friend2")), 5), "Nobody can attack you right after you come back");
			});
			context.waitTicks(80);
		}
		server.runOnServer(s -> {
			check(friend(s, "Friend2").getInventory().hasAnyMatching(x -> x.is(Items.GOLDEN_APPLE) && x.getCount() == 3), "A kill gives a golden apple");
			check(Matchpoint.game().phase() == Phase.FIGHT, "Dying doesn't end a race for kills");
		});
		context.takeScreenshot("kill-race");
		waitFor(server, Phase.ENDED, 1300);
		context.waitTicks(10);
		context.takeScreenshot("kill-race-won");
	}

	/** A set number of rounds, won by kills. Friend3 survives every round but Friend1 gets the kills. */
	private static void rounds(ClientGameTestContext context, TestServerContext server) {
		reset(server);
		Settings settings = withLoadouts(server);
		settings.matchMode = Settings.MatchMode.ROUNDS;
		settings.matchTarget = 2;
		settings.winBy = Settings.WinBy.KILLS;
		settings.breakSeconds = 3;
		settings.underdog = true;
		action(server, "start", settings);
		for (int round = 1; round <= 2; round++) {
			waitFor(server, Phase.FIGHT, 600);
			if (round == 2) server.runOnServer(s -> check(friend(s, "Friend1").getMaxHealth() == 22 && friend(s, "Friend3").getMaxHealth() == 20, "Whoever is behind gets an extra heart"));
			context.waitTicks(5);
			slay(server, "Friend2", "Friend1");
			slay(server, "Player0", "Friend1");
			slay(server, "Friend1", "Friend3");
			waitFor(server, Phase.ENDED, 20);
		}
		context.waitTicks(10);
		context.takeScreenshot("rounds-won");
		context.waitTicks(100);
		server.runOnServer(s -> check(Matchpoint.game().phase() == Phase.ENDED, "The match stops after the chosen number of rounds"));
	}

	private static void suddenDeath(ClientGameTestContext context, TestServerContext server) {
		reset(server);
		Settings settings = withLoadouts(server);
		settings.fightMinutes = 1;
		action(server, "start", settings);
		waitFor(server, Phase.FIGHT, 400);
		server.waitFor(s -> friend(s, "Friend1").hasEffect(MobEffects.GLOWING), 1300);
		context.waitTicks(20);
		context.takeScreenshot("sudden-death");
		server.runOnServer(s -> check(Matchpoint.game().phase() == Phase.FIGHT && s.overworld().getWorldBorder().getSize() < 100, "Time up starts sudden death"));
		for (String name : List.of("Friend1", "Friend2", "Friend3")) slay(server, name, "Player0");
		waitFor(server, Phase.ENDED, 20);
	}
}
