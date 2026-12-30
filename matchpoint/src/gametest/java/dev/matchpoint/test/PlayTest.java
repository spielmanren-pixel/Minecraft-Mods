package dev.matchpoint.test;

import static dev.matchpoint.test.ModesTest.*;
import static dev.matchpoint.test.TestWorld.*;

import dev.matchpoint.ArenaMap;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Peek;
import dev.matchpoint.Phase;
import dev.matchpoint.Settings;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** The ways to play that came with 4.0, each from start to finish. */
public class PlayTest implements FabricClientGameTest {
	private static final List<String> EVERYONE = List.of("Player0", "Friend1", "Friend2", "Friend3");

	@Override
	public void runTest(ClientGameTestContext context) {
		if (List.of("partygames", "floorgames", "paintbuild", "hidebluff", "bossfight").stream().noneMatch(TestWorld::wanted)) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			BlockPos middle = server.computeOnServer(s -> {
				for (int i = 1; i <= 3; i++) join(s, "Friend" + i);
				return host(s).blockPosition();
			});
			context.waitTicks(20);
			Map<String, String> before = server.computeOnServer(s -> snapshot(s.overworld(), middle, 40));
			if (wanted("partygames")) {
				smash(context, server);
				sumo(context, server);
				oneShot(context, server);
				zones(context, server);
			}
			if (wanted("floorgames")) {
				spleef(context, server);
				crumble(context, server);
				colors(context, server);
				rising(context, server);
			}
			if (wanted("paintbuild")) {
				paint(context, server);
				build(context, server);
			}
			if (wanted("hidebluff")) {
				freeze(context, server);
				disguise(context, server);
				mystery(context, server);
			}
			if (wanted("bossfight")) for (Settings.BossKind kind : Settings.BossKind.values()) if (kind != Settings.BossKind.RANDOM) boss(context, server, kind);
			reset(server);
			server.runOnServer(s -> {
				same(before, snapshot(s.overworld(), middle, 40), "Everything is put back after all of that");
				for (ServerPlayer p : s.getPlayerList().getPlayers()) {
					for (var a : List.of(Attributes.SCALE, Attributes.GRAVITY, Attributes.MOVEMENT_SPEED, Attributes.MAX_HEALTH)) {
						if (p.getAttribute(a).getModifiers().stream().anyMatch(m -> m.id().getNamespace().equals("matchpoint"))) throw new AssertionError(p.getPlainTextName() + " still has a changed " + a);
					}
					check(p.getActiveEffects().isEmpty() && !p.getAbilities().mayfly == !p.isCreative(), p.getPlainTextName() + " is back to normal");
				}
				int left = 0;
				for (var e : s.overworld().getAllEntities()) if (e.typeHolder().getRegisteredName().contains("display") || e.typeHolder().getRegisteredName().contains("mannequin")) left++;
				check(left == 0, "No floating words or blocks are left: " + left);
			});
		}
	}

	private static void start(ClientGameTestContext context, TestServerContext server, Settings settings, String picture) {
		action(server, "start", settings);
		waitFor(server, Phase.FIGHT, 2400);
		context.waitTicks(4);
		context.takeScreenshot(picture);
	}

	private static Settings goal(Settings.Goal goal) {
		Settings settings = new Settings();
		settings.goal = goal;
		settings.starterGear = Settings.StarterGear.NONE;
		settings.countdown = 1;
		return settings;
	}

	private static boolean has(ServerPlayer p, Item item) {
		return p.getInventory().hasAnyMatching(x -> x.is(item));
	}

	private static void hit(MinecraftServer s, String victim, String by, float amount) {
		ServerPlayer v = friend(s, victim), b = friend(s, by);
		v.setInvulnerableTime(0);
		v.damageCooldownTime = 0;
		v.hurtServer(v.level(), v.damageSources().playerAttack(b), amount);
	}

	/** Far below the map, where nobody comes back from by themselves. */
	private static void drop(TestServerContext server, String name) {
		server.runOnServer(s -> {
			ServerPlayer p = friend(s, name);
			p.teleportTo(p.getX(), p.getY() - 60, p.getZ());
		});
		server.waitFor(s -> friend(s, name).isDeadOrDying(), 40);
	}

	private static void over(ClientGameTestContext context, TestServerContext server, String picture) {
		waitFor(server, Phase.ENDED, 60);
		context.waitTicks(8);
		context.takeScreenshot(picture);
		reset(server);
	}

	private static void smash(ClientGameTestContext context, TestServerContext server) {
		start(context, server, goal(Settings.Goal.SMASH), "play-smash");
		server.runOnServer(s -> {
			check(Matchpoint.game().phase() == Phase.FIGHT && has(friend(s, "Friend1"), Items.WOODEN_SWORD) && Peek.lives("Friend1") == 3, "Everyone gets a bat and three lives");
		});
		for (int i = 0; i < 4; i++) {
			server.runOnServer(s -> hit(s, "Friend2", "Friend1", 4));
			// As fast as a sword really hits.
			context.waitTicks(12);
		}
		server.runOnServer(s -> {
			check(friend(s, "Friend2").getHealth() == 20 && Peek.percent("Friend2") > 40, "Hits don't hurt, but add up: " + Peek.percent("Friend2") + "%");
		});
		drop(server, "Friend2");
		server.runOnServer(s -> check(Peek.kills("Friend1") == 1 && Peek.lives("Friend2") == 2, "Whoever hit them last gets the kill, and they lose a life"));
		respawn(server, context, "Friend2");
		server.runOnServer(s -> check(friend(s, "Friend2").isAlive() && Peek.percent("Friend2") == 0 && has(friend(s, "Friend2"), Items.WOODEN_SWORD), "They're back above the stage, starting from zero"));
		reset(server);
	}

	private static void sumo(ClientGameTestContext context, TestServerContext server) {
		start(context, server, goal(Settings.Goal.SUMO), "play-sumo");
		server.runOnServer(s -> check(has(friend(s, "Friend1"), Items.STICK), "Everyone gets something to push with"));
		// The edge is marked after 20 seconds and falls a moment later.
		context.waitTicks(425);
		context.takeScreenshot("play-sumo-edge");
		int before = server.computeOnServer(s -> solid(s, 1, 14));
		context.waitTicks(45);
		check(server.computeOnServer(s -> solid(s, 1, 14)) < before, "The ring gets smaller");
		drop(server, "Friend1");
		drop(server, "Friend2");
		drop(server, "Friend3");
		over(context, server, "play-sumo-won");
	}

	/** How many blocks there are in the first layer under the middle, this far out. */
	private static int solid(MinecraftServer s, int below, int reach) {
		int count = 0;
		BlockPos center = Peek.center();
		for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) if (!s.overworld().getBlockState(center.offset(dx, -below, dz)).isAir()) count++;
		return count;
	}

	private static void oneShot(ClientGameTestContext context, TestServerContext server) {
		Settings settings = goal(Settings.Goal.ONE_SHOT);
		settings.shotTarget = 2;
		settings.map = ArenaMap.COLOSSEUM;
		settings.mapSize = Settings.MapSize.SMALL;
		start(context, server, settings, "play-one-shot");
		for (int i = 1; i <= 2; i++) {
			int round = i;
			server.runOnServer(s -> {
				ServerPlayer by = friend(s, "Friend1"), victim = friend(s, "Friend2");
				check(by.getInventory().countItem(Items.ARROW) == round, "One arrow to start with, and one more for every kill");
				AbstractArrow arrow = EntityTypes.ARROW.create(by.level(), EntitySpawnReason.TRIGGERED);
				arrow.setOwner(by);
				victim.setInvulnerableTime(0);
				victim.damageCooldownTime = 0;
				victim.hurtServer(victim.level(), victim.damageSources().arrow(arrow, by), 0.5f);
				check(victim.isDeadOrDying(), "An arrow always kills");
			});
			if (i == 1) respawn(server, context, "Friend2");
			context.waitTicks(70);
		}
		over(context, server, "play-one-shot-won");
	}

	private static void zones(ClientGameTestContext context, TestServerContext server) {
		Settings settings = goal(Settings.Goal.ZONES);
		settings.gatherMode = Settings.GatherMode.KIT;
		settings.zoneTarget = 20;
		settings.map = ArenaMap.COLOSSEUM;
		settings.mapSize = Settings.MapSize.SMALL;
		start(context, server, settings, "play-zones");
		List<BlockPos> places = server.computeOnServer(s -> Peek.zones());
		check(places.size() == 3 && !places.get(0).equals(places.get(1)), "There are three zones in different places");
		server.runOnServer(s -> {
			BlockPos at = places.get(1);
			friend(s, "Friend1").teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
			// High enough to be over the seats and columns.
			BlockPos eye = places.get(1).offset(8, 5, 8);
			while (!host(s).level().getBlockState(eye).isAir() || !host(s).level().getBlockState(eye.above()).isAir()) eye = eye.above();
			host(s).teleportTo(eye.getX() + 0.5, eye.getY(), eye.getZ() + 0.5);
		});
		context.waitTicks(150);
		context.takeScreenshot("play-zones-taken");
		server.waitFor(s -> Peek.held("Friend1") >= 1, 200);
		server.runOnServer(s -> friend(s, "Friend1").teleportTo(places.get(1).getX() + 9, places.get(1).getY(), places.get(1).getZ()));
		waitFor(server, Phase.ENDED, 600);
		reset(server);
	}

	private static void spleef(ClientGameTestContext context, TestServerContext server) {
		Settings settings = goal(Settings.Goal.SPLEEF);
		settings.floors = 2;
		start(context, server, settings, "play-spleef");
		server.runOnServer(s -> {
			ServerPlayer p = friend(s, "Friend1");
			BlockPos under = p.blockPosition().below();
			check(p.level().getBlockState(under).is(Blocks.SNOW_BLOCK) && p.level().getBlockState(under.below(8)).is(Blocks.SNOW_BLOCK) && has(p, Items.DIAMOND_SHOVEL), "Two floors of snow, and a shovel");
			p.gameMode.destroyBlock(under.east());
			check(p.level().getBlockState(under.east()).isAir(), "Snow can be dug away");
			BlockPos wall = Peek.center().offset(Peek.radius() + 1, 1, 0);
			check(!p.level().getBlockState(wall).isAir(), "There's a wall around it");
			p.gameMode.destroyBlock(wall);
			check(!p.level().getBlockState(wall).isAir(), "Nothing but snow breaks");
			check(!p.hurtServer(p.level(), p.damageSources().playerAttack(friend(s, "Friend2")), 5), "Only the fall counts");
		});
		context.waitTicks(20);
		for (int i = 1; i <= 3; i++) drop(server, "Friend" + i);
		over(context, server, "play-spleef-won");
	}

	private static void crumble(ClientGameTestContext context, TestServerContext server) {
		start(context, server, goal(Settings.Goal.CRUMBLE), "play-crumble");
		BlockPos under = server.computeOnServer(s -> friend(s, "Friend1").blockPosition().below());
		context.waitTicks(60);
		server.runOnServer(s -> friend(s, "Friend1").setOnGround(true));
		context.waitTicks(20);
		context.takeScreenshot("play-crumble-running");
		server.runOnServer(s -> check(s.overworld().getBlockState(under).isAir(), "The floor falls away where someone stood"));
		reset(server);
	}

	private static void colors(ClientGameTestContext context, TestServerContext server) {
		Settings settings = goal(Settings.Goal.COLORS);
		settings.colorSeconds = 3;
		start(context, server, settings, "play-colors");
		check(server.computeOnServer(s -> solid(s, 1, 15)) >= 900, "The dance floor is whole");
		context.waitTicks(60);
		context.takeScreenshot("play-colors-called");
		server.waitFor(s -> solid(s, 1, 15) < 500, 120);
		context.takeScreenshot("play-colors-gone");
		server.runOnServer(s -> check(solid(s, 1, 15) >= 16, "Only the color that was called stays"));
		reset(server);
	}

	private static void rising(ClientGameTestContext context, TestServerContext server) {
		Settings settings = goal(Settings.Goal.RISING);
		settings.gatherMode = Settings.GatherMode.KIT;
		settings.lavaSeconds = 2;
		settings.map = ArenaMap.CANYON;
		settings.mapSize = Settings.MapSize.SMALL;
		start(context, server, settings, "play-rising");
		server.runOnServer(s -> check(has(friend(s, "Friend1"), Items.COBBLESTONE) && friend(s, "Friend1").gameMode() == GameType.SURVIVAL, "Everyone gets blocks to climb with"));
		server.waitFor(s -> Peek.lava() >= 5, 1200);
		context.waitTicks(20);
		context.takeScreenshot("play-rising-lava");
		server.runOnServer(s -> check(s.overworld().getBlockState(Peek.center().offset(Peek.radius() - 3, 0, 0)).is(Blocks.LAVA) || s.overworld().getBlockState(Peek.center().offset(0, 0, Peek.radius() - 3)).is(Blocks.LAVA), "The lava has come up over the ground"));
		reset(server);
	}

	private static void paint(ClientGameTestContext context, TestServerContext server) {
		start(context, server, goal(Settings.Goal.PAINT), "play-paint");
		for (int i = 0; i < 12; i++) {
			int step = i;
			server.runOnServer(s -> {
				ServerPlayer p = friend(s, "Friend1");
				p.teleportTo(Peek.center().getX() + 8.5 - step, Peek.center().getY(), Peek.center().getZ() + 9.5);
				p.setOnGround(true);
			});
			context.waitTicks(2);
		}
		server.runOnServer(s -> {
			check(Peek.held("Friend1") >= 20, "Walking paints the floor: " + Peek.held("Friend1"));
			host(s).setXRot(40);
		});
		context.waitTicks(10);
		context.takeScreenshot("play-paint-walked");
		server.runOnServer(s -> Peek.finishNow());
		over(context, server, "play-paint-won");
	}

	private static void build(ClientGameTestContext context, TestServerContext server) {
		Settings settings = goal(Settings.Goal.BUILD);
		settings.fightMinutes = 1;
		start(context, server, settings, "play-build");
		server.runOnServer(s -> {
			ServerPlayer p = friend(s, "Friend1");
			check(p.gameMode() == GameType.CREATIVE && !Peek.theme().isEmpty(), "Everyone builds in creative: " + Peek.theme());
			BlockPos at = p.blockPosition();
			for (int y = 0; y < 5; y++) p.level().setBlockAndUpdate(at.offset(3, y, 3), Blocks.GOLD_BLOCK.defaultBlockState());
			ServerPlayer other = friend(s, "Friend2");
			other.gameMode.destroyBlock(at.offset(3, 0, 3));
			check(p.level().getBlockState(at.offset(3, 0, 3)).is(Blocks.GOLD_BLOCK), "Nobody can break what someone else built");
			p.gameMode.destroyBlock(at.offset(3, 4, 3));
			check(p.level().getBlockState(at.offset(3, 4, 3)).isAir(), "Your own blocks break");
		});
		server.waitFor(s -> Peek.phaseText().contains("plot 1"), 1400);
		context.waitTicks(10);
		context.takeScreenshot("play-build-stars");
		// Everyone holds up four stars, and five for Friend1.
		for (int i = 0; i < 160 && server.computeOnServer(s -> Matchpoint.game().phase()) == Phase.FIGHT; i++) {
			server.runOnServer(s -> {
				boolean first = Peek.building("Friend1");
				for (ServerPlayer p : s.getPlayerList().getPlayers()) if (p.gameMode() == GameType.ADVENTURE) p.getInventory().setSelectedSlot(first ? 6 : 4);
			});
			context.waitTicks(8);
		}
		server.runOnServer(s -> check(Peek.held("Friend1") > Peek.held("Friend2") && Peek.held("Friend2") > 0, "The stars decide who built best"));
		over(context, server, "play-build-won");
	}

	private static void freeze(ClientGameTestContext context, TestServerContext server) {
		Settings settings = goal(Settings.Goal.FREEZE);
		settings.map = ArenaMap.TOWN;
		settings.mapSize = Settings.MapSize.SMALL;
		start(context, server, settings, "play-freeze");
		List<String> runners = server.computeOnServer(s -> EVERYONE.stream().filter(n -> Peek.camp(n).equals("RUNNERS")).toList());
		List<String> taggers = server.computeOnServer(s -> EVERYONE.stream().filter(n -> Peek.camp(n).equals("TAGGERS")).toList());
		check(runners.size() == 3 && taggers.size() == 1, "One tagger, three runners");
		context.waitTicks(205);
		String tagger = taggers.getFirst();
		server.runOnServer(s -> {
			hit(s, runners.get(0), tagger, 1);
			check(Peek.frozen(runners.get(0)) && friend(s, runners.get(0)).isAlive(), "A hit freezes a runner");
			ServerPlayer at = friend(s, runners.get(0));
			friend(s, runners.get(1)).teleportTo(at.getX() + 1, at.getY(), at.getZ());
		});
		context.waitTicks(20);
		context.takeScreenshot("play-freeze-thawing");
		server.waitFor(s -> !Peek.frozen(runners.get(0)), 60);
		context.waitTicks(45);
		server.runOnServer(s -> {
			for (String name : runners) hit(s, name, tagger, 1);
		});
		over(context, server, "play-freeze-won");
	}

	private static void disguise(ClientGameTestContext context, TestServerContext server) {
		Settings settings = goal(Settings.Goal.DISGUISE);
		settings.hideSeconds = 5;
		settings.map = ArenaMap.TOWN;
		settings.mapSize = Settings.MapSize.SMALL;
		settings.respawnSeconds = 0;
		start(context, server, settings, "play-disguise");
		List<String> hiders = server.computeOnServer(s -> EVERYONE.stream().filter(n -> Peek.camp(n).equals("HIDERS")).toList());
		String seeker = server.computeOnServer(s -> EVERYONE.stream().filter(n -> Peek.camp(n).equals("SEEKERS")).findFirst().orElseThrow());
		String hider = hiders.stream().filter(n -> n.startsWith("Friend")).findFirst().orElseThrow();
		server.runOnServer(s -> {
			ServerPlayer p = friend(s, hider);
			check(p.hasEffect(MobEffects.INVISIBILITY) && !Peek.disguise(hider).isEmpty(), "A hider looks like " + Peek.disguise(hider));
			p.level().setBlockAndUpdate(p.blockPosition().offset(2, 0, 0), Blocks.BARREL.defaultBlockState());
			check(Matchpoint.game().onClick(p, p.blockPosition().offset(2, 0, 0)) && Peek.disguise(hider).contains("barrel"), "And turns into what they click: " + Peek.disguise(hider));
			// That's where the seeker is going to stand, with nothing in between.
			for (int up = 0; up < 3; up++) for (int out = 1; out <= 2; out++) p.level().setBlockAndUpdate(p.blockPosition().offset(out, up, 0), Blocks.AIR.defaultBlockState());
		});
		context.waitTicks(30);
		context.takeScreenshot("play-disguise-hidden");
		context.waitTicks(80);
		for (int i = 0; i < 3; i++) {
			server.runOnServer(s -> {
				ServerPlayer p = friend(s, seeker), o = friend(s, hider);
				if (!o.isAlive()) return;
				Vec3 at = o.position();
				p.teleportTo(p.level(), at.x + 2, at.y, at.z, java.util.Set.of(), 90, 27, true);
				p.setYHeadRot(90);
				Matchpoint.game().onSwing(p);
			});
			context.waitTicks(12);
		}
		server.runOnServer(s -> check(friend(s, hider).isDeadOrDying() && Peek.kills(seeker) == 1, "A seeker who hits the right block finds them: " + friend(s, hider).getHealth()));
		if (hider.startsWith("Friend")) respawn(server, context, hider);
		context.waitTicks(70);
		server.runOnServer(s -> check(Peek.camp(hider).equals("SEEKERS") && has(friend(s, hider), Items.DIAMOND_SWORD) && !friend(s, hider).hasEffect(MobEffects.INVISIBILITY), "Whoever is found starts seeking"));
		reset(server);
	}

	private static void mystery(ClientGameTestContext context, TestServerContext server) {
		Settings settings = goal(Settings.Goal.MYSTERY);
		settings.map = ArenaMap.TOWN;
		settings.mapSize = Settings.MapSize.SMALL;
		start(context, server, settings, "play-mystery");
		String murderer = server.computeOnServer(s -> EVERYONE.stream().filter(n -> Peek.camp(n).equals("MURDERERS")).findFirst().orElseThrow());
		List<String> innocent = EVERYONE.stream().filter(n -> !n.equals(murderer)).toList();
		server.runOnServer(s -> {
			check(EVERYONE.stream().filter(n -> has(friend(s, n), Items.BOW)).count() == 1, "One detective has a bow");
			check(!friend(s, innocent.getFirst()).hurtServer(s.overworld(), s.overworld().damageSources().playerAttack(friend(s, innocent.get(1))), 5), "Innocent people can't hurt each other by hand");
		});
		context.waitTicks(205);
		context.takeScreenshot("play-mystery-list");
		for (String name : innocent) {
			server.runOnServer(s -> {
				ServerPlayer p = friend(s, murderer);
				check(has(p, Items.IRON_SWORD), "The murderer has a knife by now");
				p.getInventory().setSelectedSlot(1);
				hit(s, name, murderer, 1);
				check(friend(s, name).isDeadOrDying(), "One stab is enough");
			});
			context.waitTicks(3);
		}
		over(context, server, "play-mystery-won");
	}

	private static void boss(ClientGameTestContext context, TestServerContext server, Settings.BossKind kind) {
		Settings settings = goal(Settings.Goal.BOSS);
		settings.gatherMode = Settings.GatherMode.RANDOM;
		settings.boss = kind;
		settings.hearts = 100;
		settings.map = kind == Settings.BossKind.FROST_KING ? ArenaMap.FROZEN_LAKE : ArenaMap.COLOSSEUM;
		settings.mapSize = Settings.MapSize.SMALL;
		start(context, server, settings, "play-boss-" + kind.name().toLowerCase());
		server.runOnServer(s -> {
			check(Peek.boss() != null && Peek.boss().getMaxHealth() > 300 && Peek.boss().getBbHeight() > 2.5, "A giant boss: " + Peek.boss().getMaxHealth() + " health, " + Peek.boss().getBbHeight() + " tall");
			check(!friend(s, "Friend1").hurtServer(s.overworld(), s.overworld().damageSources().playerAttack(friend(s, "Friend2")), 5), "Everyone is on the same side");
		});
		context.waitTicks(260);
		context.takeScreenshot("play-boss-fight-" + kind.name().toLowerCase());
		server.runOnServer(s -> {
			var boss = Peek.boss();
			check(boss.isAlive() && boss.getY() > Peek.center().getY() - 6, "It fights and stays on the map");
			boss.setHealth(boss.getMaxHealth() * 0.3f);
		});
		context.waitTicks(40);
		server.runOnServer(s -> {
			check(friend(s, "Friend1").getInventory().countItem(Items.GOLDEN_APPLE) >= 2 || !friend(s, "Friend1").isAlive(), "It drops something for everyone on the way");
			Peek.boss().hurtServer(s.overworld(), s.overworld().damageSources().playerAttack(friend(s, "Friend1")), 100_000);
		});
		over(context, server, "play-boss-won-" + kind.name().toLowerCase());
	}
}
