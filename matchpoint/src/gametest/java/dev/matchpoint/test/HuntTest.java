package dev.matchpoint.test;

import static dev.matchpoint.test.ModesTest.reset;
import static dev.matchpoint.test.TestWorld.*;

import dev.matchpoint.ArenaMap;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Peek;
import dev.matchpoint.Phase;
import dev.matchpoint.Settings;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.Blocks;

/** Loot chests, asking for a team, bets, and a camera that picks whom to watch. */
public class HuntTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!wanted("hunt")) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			server.runOnServer(s -> {
				for (int i = 1; i <= 3; i++) join(s, "Friend" + i);
			});
			context.waitTicks(20);
			hunt(context, server);
			teams(context, server);
			kits(context, server);
		}
	}

	/** Loadouts, for whoever sets up games without the panel. */
	private static void kits(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			host(s).getInventory().clearContent();
			host(s).getInventory().setItem(3, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TRIDENT));
		});
		type(server, null, "mp saveloadout Spear fisher");
		context.waitTicks(30);
		check(context.computeOnClient(c -> dev.matchpoint.client.Saving.kitNames()).contains("Spear fisher"), "A loadout made with a command is in the panel too: " + context.computeOnClient(c -> dev.matchpoint.client.Saving.kitNames()));
		server.runOnServer(s -> {
			Settings now = Peek.menuSettings(host(s));
			check(now.gatherMode == Settings.GatherMode.LOADOUT && now.loadouts.stream().anyMatch(l -> l.name.equals("Spear fisher") && l.id.equals(now.loadout)), "And the next game is played with it");
		});
		type(server, null, "mp loadout");
		context.waitTicks(10);
		context.takeScreenshot("loadouts-chest");
		server.runOnServer(s -> {
			check(Peek.pictures(host(s)).values().stream().anyMatch(p -> p.startsWith("Spear fisher")), "Without the panel there's a page with pictures of them: " + Peek.pictures(host(s)).values());
			host(s).closeContainer();
		});
	}

	private static void type(TestServerContext server, String who, String command) {
		server.runOnServer(s -> {
			ServerPlayer p = who == null ? host(s) : friend(s, who);
			s.getCommands().performPrefixedCommand(p.createCommandSourceStack(), command);
		});
	}

	private static void hunt(ClientGameTestContext context, TestServerContext server) {
		Settings settings = new Settings();
		settings.gatherMode = Settings.GatherMode.NOTHING;
		settings.starterGear = Settings.StarterGear.NONE;
		settings.lootChests = 18;
		settings.borderMinutes = 4;
		settings.borderDelay = 3;
		settings.map = ArenaMap.TOWN;
		settings.countdown = 1;
		settings.graceSeconds = 0;
		settings.lives = 1;
		settings.lootRefill = 1;
		settings.tidySeconds = 0;
		settings.matchMode = Settings.MatchMode.values()[0];
		action(server, "start", settings);
		waitFor(server, Phase.COUNTDOWN, 2400);
		type(server, "Friend3", "bet");
		context.waitTicks(3);
		server.runOnServer(s -> {
			List<String> page = List.copyOf(Peek.pictures(friend(s, "Friend3")).values());
			check(page.stream().filter(p -> p.contains("% likely to win") && p.contains("points if you're right")).count() == 4, "A page shows everyone's chances: " + page);
			int all = Peek.chances();
			check(all >= 95 && all <= 105, "Together they add up to about 100, and it was " + all);
			friend(s, "Friend3").closeContainer();
		});
		type(server, "Friend3", "bet Friend1");
		type(server, "Friend2", "bet Friend2");
		waitFor(server, Phase.FIGHT, 600);
		context.waitTicks(5);
		context.takeScreenshot("hunt");
		server.runOnServer(s -> {
			List<BlockPos> chests = Peek.treasure();
			check(chests.size() >= 12, "There are chests all over the map: " + chests.size());
			int full = 0, things = 0;
			for (BlockPos at : chests) {
				check(Peek.arena().getBlockState(at).is(Blocks.CHEST) && !Peek.arena().getBlockState(at.below()).isAir(), "A chest stands on the ground at " + at.toShortString());
				int here = 0;
				for (int i = 0; i < 27; i++) if (!((Container) Peek.arena().getBlockEntity(at)).getItem(i).isEmpty()) here++;
				if (here > 0) full++;
				things += here;
			}
			check(Peek.next().equals("Chests refill"), "The scoreboard counts down to what's next: " + Peek.next());
			check(full == chests.size() && things >= chests.size() * 3, "Every one of them has something in it: " + things + " things");
			for (int i = 1; i <= 3; i++) check(friend(s, "Friend" + i).getInventory().isEmpty(), "Everyone starts with nothing");
			for (BlockPos at : chests) ((Container) Peek.arena().getBlockEntity(at)).clearContent();
		});
		server.runOnServer(s -> Peek.clock(1195));
		context.waitTicks(15);
		server.runOnServer(s -> check(Peek.treasure().stream().noneMatch(at -> ((Container) Peek.arena().getBlockEntity(at)).isEmpty()), "They're filled again after a while"));

		slay(server, "Player0", "Friend1");
		context.waitTicks(10);
		context.runOnClient(c -> {
			if (c.player.isDeadOrDying()) c.player.respawn();
		});
		context.waitTicks(20);
		type(server, null, "watch auto");
		context.waitTicks(15);
		server.runOnServer(s -> {
			check(host(s).getCamera() != host(s), "The game picks someone to watch");
			ServerPlayer hit = friend(s, "Friend2");
			hit.setInvulnerableTime(0);
			hit.damageCooldownTime = 0;
			hit.hurtServer(hit.level(), hit.damageSources().playerAttack(friend(s, "Friend3")), 6);
		});
		context.waitTicks(140);
		server.runOnServer(s -> check(host(s).getCamera() == friend(s, "Friend2") || host(s).getCamera() == friend(s, "Friend3"), "And goes to where the fight is: " + host(s).getCamera().getPlainTextName()));
		context.takeScreenshot("hunt-watching");
		type(server, null, "watch free");
		context.waitTicks(15);
		server.runOnServer(s -> check(host(s).getCamera() == host(s), "Until they'd rather look around themselves"));
		slay(server, "Friend2", "Friend1");
		slay(server, "Friend3", "Friend1");
		waitFor(server, Phase.ENDED, 60);
		context.waitTicks(3);
		server.runOnServer(s -> check(Peek.stats("Friend3").called == 1 && Peek.stats("Friend2").called == 0 && Peek.stats("Friend2").bets == 1, "Whoever bet on the winner gets it counted"));
		reset(server);
		server.runOnServer(s -> check(Peek.treasure().isEmpty() || Peek.treasure().stream().noneMatch(at -> s.overworld().getBlockState(at).is(Blocks.CHEST)), "The chests are gone again"));
	}

	private static void teams(ClientGameTestContext context, TestServerContext server) {
		Settings settings = new Settings();
		settings.gatherMode = Settings.GatherMode.TIMER;
		settings.gatherSeconds = 60;
		settings.map = ArenaMap.COLOSSEUM;
		settings.mapSize = Settings.MapSize.SMALL;
		settings.teams = 2;
		settings.countdown = 1;
		settings.tidySeconds = 0;
		action(server, "start", settings);
		waitFor(server, Phase.GATHER, 2400);
		context.waitTicks(8);
		type(server, null, "mp team blue");
		type(server, "Friend1", "mp team blue");
		type(server, "Friend2", "mp team blue");
		type(server, "Friend3", "mp team nonsense");
		type(server, "Friend3", "mp team");
		server.runOnServer(s -> {
			Peek.click(friend(s, "Friend3"), "me:team");
			Peek.click(friend(s, "Friend3"), "me");
		});
		action(server, "skip", null);
		waitFor(server, Phase.FIGHT, 1200);
		server.runOnServer(s -> {
			long blue = List.of("Player0", "Friend1", "Friend2").stream().filter(n -> Peek.team(n) == 1).count();
			check(blue == 2 && Peek.team("Friend3") == 0, "Everyone gets the team they asked for, as long as there's room");
			check(Peek.teamName(1).startsWith("Blue ") && !Peek.teamName(1).equals("Blue team"), "Teams have names: " + Peek.teamName(0) + " against " + Peek.teamName(1));
		});
		type(server, "Friend3", "mp teamname red Soggy Waffles");
		server.runOnServer(s -> check(Peek.teamName(0).equals("Red Soggy Waffles"), "And can choose their own: " + Peek.teamName(0)));
		// Pointing things out, first at the ground and then at someone.
		String red = "Friend3", blue = server.computeOnServer(s -> Peek.team("Friend1") == 1 ? "Friend1" : "Friend2");
		server.runOnServer(s -> {
			ServerPlayer a = friend(s, blue);
			a.setXRot(90);
			s.getCommands().performPrefixedCommand(a.createCommandSourceStack(), "ping");
			String other = Peek.team("Player0") == 1 ? "Player0" : "Friend2";
			ServerPlayer mate = other.equals("Player0") ? host(s) : friend(s, other);
			check(Peek.pings(a).equals(List.of("\u25BC " + blue)) && Peek.pings(mate).equals(Peek.pings(a)), "The whole team sees the mark: " + Peek.pings(a) + " and " + Peek.pings(mate));
			check(Peek.pings(friend(s, red)).isEmpty(), "And nobody else does");
		});
		context.waitTicks(15);
		server.runOnServer(s -> {
			ServerPlayer a = friend(s, blue), foe = friend(s, red);
			a.teleportTo(foe.getX(), foe.getY() + 6, foe.getZ());
			a.setXRot(90);
			s.getCommands().performPrefixedCommand(a.createCommandSourceStack(), "ping");
			check(Peek.pings(a).equals(List.of("! " + red + " !")), "On someone else it says who that is, and the old mark is gone: " + Peek.pings(a));
		});
		action(server, "stop", null);
		context.waitTicks(3);
		server.runOnServer(s -> check(Peek.pings(friend(s, blue)).isEmpty(), "The marks go when the round is over"));
		reset(server);
	}
}
