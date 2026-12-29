package dev.matchpoint.test;

import static dev.matchpoint.test.ModesTest.*;
import static dev.matchpoint.test.TestWorld.*;

import com.mojang.blaze3d.platform.InputConstants;
import dev.matchpoint.ArenaMap;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Peek;
import dev.matchpoint.Phase;
import dev.matchpoint.Settings;
import dev.matchpoint.Twist;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

/** What came with 1.3: arms race, infection, juggernaut, voting and the smaller options. */
public class ExtrasTest implements FabricClientGameTest {
	private static final List<String> EVERYONE = List.of("Player0", "Friend1", "Friend2", "Friend3");

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!wanted("newgoals") && !wanted("extras") && !wanted("twists")) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			BlockPos middle = server.computeOnServer(s -> {
				for (int i = 1; i <= 3; i++) join(s, "Friend" + i);
				return host(s).blockPosition();
			});
			context.waitTicks(20);
			Map<String, String> before = server.computeOnServer(s -> snapshot(s.overworld(), middle, 40));
			if (wanted("newgoals")) {
				armsRace(context, server);
				infection(context, server);
				infectionTimeUp(context, server);
				juggernaut(context, server);
			}
			if (wanted("extras")) {
				vote(context, server);
				options(context, server);
			}
			if (wanted("twists")) {
				twists(context, server);
				waves(context, server);
			}
			reset(server);
			server.runOnServer(s -> {
				same(before, snapshot(s.overworld(), middle, 40), "Everything is put back after all of that");
				for (ServerPlayer p : s.getPlayerList().getPlayers()) {
					for (var a : List.of(Attributes.SCALE, Attributes.MOVEMENT_SPEED, Attributes.MAX_HEALTH, Attributes.ATTACK_DAMAGE)) {
						if (p.getAttribute(a).getModifiers().stream().anyMatch(m -> m.id().getNamespace().equals("matchpoint"))) throw new AssertionError(p.getPlainTextName() + " still has a changed " + a);
					}
					check(!p.hasEffect(MobEffects.DARKNESS) && !p.hasEffect(MobEffects.GLOWING), p.getPlainTextName() + " is back to normal");
				}
				check(s.getScoreboard().getPlayerTeams().stream().noneMatch(t -> t.getName().startsWith("matchpoint_")), "No teams are left behind");
			});
		}
	}

	private static void fight(ClientGameTestContext context, TestServerContext server, Settings settings) {
		action(server, "start", settings);
		waitFor(server, Phase.FIGHT, 1200);
		context.waitTicks(3);
	}

	private static Item0 weapon(MinecraftServer s, String name) {
		return new Item0(friend(s, name).getInventory().getItem(0));
	}

	private record Item0(ItemStack stack) {
		boolean is(net.minecraft.world.item.Item item) {
			return stack.is(item);
		}
	}

	private static void armsRace(ClientGameTestContext context, TestServerContext server) {
		Settings settings = new Settings();
		settings.goal = Settings.Goal.ARMS_RACE;
		settings.weapons = 3;
		settings.spacing = 12;
		// None of these may get in the way: the goal decides the items.
		settings.gatherMode = Settings.GatherMode.LOADOUT;
		settings.items.add("minecraft:netherite_sword");
		settings.noEnchantments = true;
		fight(context, server, settings);
		server.runOnServer(s -> EVERYONE.forEach(n -> check(weapon(s, n).is(Items.NETHERITE_SWORD) && friend(s, n).getInventory().getItem(38).is(Items.CHAINMAIL_CHESTPLATE), n + " starts the arms race with the first weapon")));
		slay(server, "Friend1", "Friend2");
		respawn(server, context, "Friend1");
		server.runOnServer(s -> check(weapon(s, "Friend2").is(Items.COPPER_SWORD) && weapon(s, "Friend1").is(Items.NETHERITE_SWORD), "A kill gives the next weapon, dying doesn't take one away"));
		server.runOnServer(s -> friend(s, "Friend2").getInventory().clearContent());
		context.waitTicks(25);
		server.runOnServer(s -> check(weapon(s, "Friend2").is(Items.COPPER_SWORD), "Nobody can lose their weapon"));
		context.takeScreenshot("arms-race");
		slay(server, "Friend3", "Friend2");
		check(server.computeOnServer(s -> weapon(s, "Friend2").is(Items.STICK)), "The last weapon is a stick");
		slay(server, "Player0", "Friend2");
		waitFor(server, Phase.ENDED, 10);
		context.waitTicks(10);
		context.takeScreenshot("arms-race-won");
		reset(server);
	}

	private static String infected(MinecraftServer s) {
		return EVERYONE.stream().filter(n -> s.getScoreboard().getPlayersTeam(n) != null && s.getScoreboard().getPlayersTeam(n).getName().equals("matchpoint_infected")).findFirst().orElse("");
	}

	private static void infection(ClientGameTestContext context, TestServerContext server) {
		Settings settings = withLoadouts(server);
		settings.goal = Settings.Goal.INFECTION;
		settings.teams = 2;
		fight(context, server, settings);
		String zero = server.computeOnServer(ExtrasTest::infected);
		List<String> survivors = EVERYONE.stream().filter(n -> !n.equals(zero)).toList();
		server.runOnServer(s -> {
			check(EVERYONE.stream().filter(n -> s.getScoreboard().getPlayersTeam(n).getName().equals("matchpoint_infected")).count() == 1, "One player starts infected");
			check(friend(s, zero).getInventory().getItem(39).is(Items.ZOMBIE_HEAD), "You can see who is infected");
			ServerPlayer a = friend(s, survivors.get(0));
			check(!a.hurtServer(a.level(), a.damageSources().playerAttack(friend(s, survivors.get(1))), 2), "Survivors can't hurt each other");
		});
		context.waitTicks(20);
		context.takeScreenshot("infection");
		slay(server, survivors.get(0), zero);
		if (!survivors.get(0).equals("Player0")) respawn(server, context, survivors.get(0));
		context.waitTicks(10);
		server.runOnServer(s -> check(friend(s, survivors.get(0)).getInventory().getItem(39).is(Items.ZOMBIE_HEAD) && friend(s, survivors.get(0)).gameMode() == GameType.SURVIVAL, "Whoever is caught comes back infected"));
		slay(server, survivors.get(1), zero);
		server.runOnServer(s -> check(Matchpoint.game().phase() == Phase.FIGHT, "One survivor is enough to keep going"));
		slay(server, survivors.get(2), zero);
		waitFor(server, Phase.ENDED, 10);
		context.waitTicks(10);
		context.takeScreenshot("infection-over");
		reset(server);
	}

	private static void infectionTimeUp(ClientGameTestContext context, TestServerContext server) {
		Settings settings = withLoadouts(server);
		settings.goal = Settings.Goal.INFECTION;
		settings.fightMinutes = 1;
		fight(context, server, settings);
		waitFor(server, Phase.ENDED, 1300);
		context.waitTicks(5);
		context.takeScreenshot("survivors-win");
		reset(server);
	}

	private static void juggernaut(ClientGameTestContext context, TestServerContext server) {
		Settings settings = withLoadouts(server);
		settings.goal = Settings.Goal.JUGGERNAUT;
		settings.hillSeconds = 15;
		fight(context, server, settings);
		server.waitFor(s -> EVERYONE.stream().anyMatch(n -> friend(s, n).getMaxHealth() == 40), 40);
		String first = server.computeOnServer(s -> EVERYONE.stream().filter(n -> friend(s, n).getMaxHealth() == 40).findFirst().orElseThrow());
		String killer = first.equals("Friend1") ? "Friend2" : "Friend1";
		slay(server, first, killer);
		if (!first.equals("Player0")) respawn(server, context, first);
		context.waitTicks(10);
		server.runOnServer(s -> {
			check(friend(s, killer).getMaxHealth() == 40 && friend(s, killer).getScale() > 1.2f, "Killing the juggernaut makes you the juggernaut");
			check(friend(s, first).getMaxHealth() == 20 && friend(s, first).getScale() == 1, "And the old one is normal again");
		});
		context.takeScreenshot("juggernaut");
		waitFor(server, Phase.ENDED, 340);
		context.waitTicks(5);
		context.takeScreenshot("juggernaut-won");
		reset(server);
	}

	private static void vote(ClientGameTestContext context, TestServerContext server) {
		Settings settings = withLoadouts(server);
		settings.map = ArenaMap.VOTE;
		settings.mapSize = Settings.MapSize.SMALL;
		settings.tracker = true;
		action(server, "start", settings);
		waitFor(server, Phase.GATHER, 100);
		context.waitTicks(10);
		check(open(context, "MapScreen"), "The vote opens by itself, with pictures");
		context.takeScreenshot("map-vote");
		context.getInput().pressKey(InputConstants.KEY_1);
		context.waitTicks(5);
		server.runOnServer(s -> {
			ServerPlayer p = friend(s, "Friend1");
			var pictures = Peek.pictures(p);
			check(Peek.voters(0).equals(List.of("Player0")), "A number key votes " + Peek.voters(0));
			int second = pictures.entrySet().stream().filter(o -> o.getValue().startsWith(Peek.mapBallot().get(1))).map(java.util.Map.Entry::getKey).findFirst().orElse(-1);
			Peek.press(p, second);
			check(Peek.voters(0).size() + Peek.voters(1).size() == 2, "Without the mod it's a page of pictures: " + pictures);
		});
		context.waitTicks(25);
		context.takeScreenshot("map-vote-two");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(30);
		check(!open(context, "MapScreen"), "It doesn't come back when it was closed");
		server.runOnServer(s -> s.getCommands().performPrefixedCommand(host(s).createCommandSourceStack(), "mapvote"));
		context.waitTicks(5);
		check(open(context, "MapScreen"), "/mapvote opens it again");
		server.runOnServer(s -> {
			for (ServerPlayer p : List.copyOf(s.getPlayerList().getPlayers())) s.getCommands().performPrefixedCommand(p.createCommandSourceStack(), p.getPlainTextName().equals("Friend3") ? "mapvote 1" : "mapvote 2");
		});
		waitFor(server, Phase.BUILDING, 1200);
		context.waitTicks(10);
		check(!open(context, "MapScreen") && server.computeOnServer(s -> Peek.pictures(friend(s, "Friend1")).isEmpty()), "The vote closes for everyone once it's decided");
		waitFor(server, Phase.FIGHT, 1200);
		context.waitTicks(25);
		server.runOnServer(s -> {
			ServerPlayer p = friend(s, "Friend1");
			check(p.getInventory().getItem(0).is(Items.DIAMOND_SWORD), "Voting keeps the loadouts");
			ItemStack compass = ItemStack.EMPTY;
			for (int i = 0; i < 41; i++) if (p.getInventory().getItem(i).is(Items.COMPASS)) compass = p.getInventory().getItem(i);
			var target = compass.get(DataComponents.LODESTONE_TRACKER).target().orElseThrow().pos();
			double nearest = s.getPlayerList().getPlayers().stream().filter(o -> o != p).mapToDouble(o -> o.blockPosition().distSqr(p.blockPosition())).min().orElse(0);
			check(Math.abs(target.distSqr(p.blockPosition()) - nearest) < 1, "The tracker points at the nearest enemy");
		});
		reset(server);
	}

	private static void options(ClientGameTestContext context, TestServerContext server) {
		Settings settings = withLoadouts(server);
		settings.goal = Settings.Goal.MOST_KILLS;
		settings.fightMinutes = 1;
		settings.respawnSeconds = 3;
		settings.bounty = true;
		settings.useHandicaps = true;
		settings.trophies = true;
		settings.supplyMinutes = 1;
		server.runOnServer(s -> {
			settings.handicaps.put(friend(s, "Friend1").getStringUUID(), 3);
			settings.handicaps.put(friend(s, "Friend2").getStringUUID(), -4);
		});
		fight(context, server, settings);
		server.runOnServer(s -> check(friend(s, "Friend1").getMaxHealth() == 26 && friend(s, "Friend2").getMaxHealth() == 12 && friend(s, "Friend3").getMaxHealth() == 20, "Handicaps change hearts per player"));
		for (int i = 0; i < 3; i++) {
			slay(server, "Friend1", "Friend2");
			respawn(server, context, "Friend1");
			server.runOnServer(s -> check(friend(s, "Friend1").gameMode() == GameType.SPECTATOR, "You watch before you come back"));
			server.waitFor(s -> friend(s, "Friend1").gameMode() == GameType.SURVIVAL, 80);
			context.waitTicks(65);
		}
		slay(server, "Friend2", "Friend3");
		server.runOnServer(s -> {
			check(friend(s, "Friend3").getInventory().hasAnyMatching(x -> x.is(Items.GOLDEN_APPLE) && x.getCount() == 2), "Ending a streak pays a bounty");
			check(!s.overworld().getEntities(EntityTypes.ITEM, e -> e.getItem().is(Items.PLAYER_HEAD)).isEmpty(), "Killed players drop their head");
		});
		respawn(server, context, "Friend2");
		server.waitFor(s -> friend(s, "Friend2").gameMode() == GameType.SURVIVAL, 80);
		waitFor(server, Phase.ENDED, 1300);
		// slay leaves the killer hurt and handicaps just ended, so start from full health to see what the fireworks do.
		server.runOnServer(s -> s.getPlayerList().getPlayers().forEach(p -> p.setHealth(p.getMaxHealth())));
		server.waitFor(s -> !s.overworld().getEntities(EntityTypes.FIREWORK_ROCKET, e -> true).isEmpty(), 5);
		server.waitFor(s -> s.overworld().getEntities(EntityTypes.FIREWORK_ROCKET, e -> true).isEmpty(), 80);
		context.takeScreenshot("fireworks");
		server.runOnServer(s -> {
			for (ServerPlayer p : s.getPlayerList().getPlayers()) check(p.getHealth() == p.getMaxHealth() && !p.hurtServer(p.level(), p.damageSources().source(net.minecraft.world.damagesource.DamageTypes.FIREWORKS), 5), "Fireworks don't hurt " + p.getPlainTextName() + ": " + p.getHealth() + " of " + p.getMaxHealth() + ", last hurt by " + p.getLastDamageSource());
			s.getCommands().performPrefixedCommand(host(s).createCommandSourceStack(), "records");
		});
		context.waitTicks(5);
		context.takeScreenshot("records");
		reset(server);
	}

	private static void twists(ClientGameTestContext context, TestServerContext server) {
		for (Twist twist : List.of(Twist.GLASS, Twist.GHOSTS, Twist.TNT_RAIN, Twist.LUCKY, Twist.LAST_STAND, Twist.RADAR, Twist.BLACKOUT)) {
			Settings settings = withLoadouts(server);
			settings.twists.add(twist);
			if (twist == Twist.RADAR) settings.twistPower.put(Twist.RADAR, 5);
			settings.supplyMinutes = 1;
			settings.supplyAnywhere = true;
			fight(context, server, settings);
			switch (twist) {
				case GLASS -> server.runOnServer(s -> check(friend(s, "Friend1").getMaxHealth() == 2, "Glass hearts means one heart"));
				case GHOSTS -> {
					server.runOnServer(s -> friend(s, "Friend1").setShiftKeyDown(true));
					context.waitTicks(6);
					server.runOnServer(s -> check(friend(s, "Friend1").hasEffect(MobEffects.INVISIBILITY) && !friend(s, "Friend2").hasEffect(MobEffects.INVISIBILITY), "Only sneaking makes you invisible"));
				}
				case TNT_RAIN -> {
					server.waitFor(s -> s.overworld().getEntities(EntityTypes.TNT, e -> true).size() >= 4, 100);
					context.waitTicks(15);
					context.takeScreenshot("tnt-rain");
					context.waitTicks(60);
				}
				case LAST_STAND -> {
					server.runOnServer(s -> friend(s, "Friend1").setHealth(1));
					context.waitTicks(4);
					server.runOnServer(s -> check(friend(s, "Friend1").hasEffect(MobEffects.STRENGTH) && !friend(s, "Friend2").hasEffect(MobEffects.STRENGTH), "Last stand kicks in at the last heart, only for them"));
				}
				case RADAR -> {
					server.waitFor(s -> friend(s, "Friend1").hasEffect(MobEffects.GLOWING) && friend(s, "Friend2").hasEffect(MobEffects.GLOWING), 140);
					check(true, "Radar lights everyone up");
				}
				case LUCKY -> {
					int items = server.computeOnServer(s -> count(friend(s, "Friend1")));
					server.waitFor(s -> count(friend(s, "Friend1")) > items || !s.overworld().getEntities(EntityTypes.ITEM, e -> true).isEmpty(), 620);
					check(true, "Everyone gets a random item");
				}
				default -> {
					context.waitTicks(20);
					server.runOnServer(s -> check(friend(s, "Friend1").hasEffect(MobEffects.DARKNESS), "Blackout is dark"));
					context.takeScreenshot("blackout");
					server.runOnServer(s -> Matchpoint.game().dropSupplies());
				}
			}
			action(server, "stop", null);
			reset(server);
		}
	}

	private static int count(ServerPlayer player) {
		int n = 0;
		for (int i = 0; i < 41; i++) n += player.getInventory().getItem(i).getCount();
		return n;
	}

	private static void waves(ClientGameTestContext context, TestServerContext server) {
		Settings settings = withLoadouts(server);
		settings.waveMinutes = 1;
		settings.fightMinutes = 5;
		settings.passiveMobs = false;
		fight(context, server, settings);
		server.waitFor(s -> s.overworld().getEntities(EntityTypes.HUSK, e -> true).size() + s.overworld().getEntities(EntityTypes.SPIDER, e -> true).size() >= 6, 230);
		context.waitTicks(20);
		context.takeScreenshot("wave");
		check(true, "A monster wave arrives");
		action(server, "stop", null);
	}
}
