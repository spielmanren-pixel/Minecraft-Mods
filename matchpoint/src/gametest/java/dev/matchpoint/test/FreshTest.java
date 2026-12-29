package dev.matchpoint.test;

import static dev.matchpoint.test.ModesTest.*;
import static dev.matchpoint.test.TestWorld.*;

import com.google.gson.JsonObject;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Peek;
import dev.matchpoint.Phase;
import dev.matchpoint.Settings;
import dev.matchpoint.Trolls;
import dev.matchpoint.Sneaky;
import dev.matchpoint.Twist;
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
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

/** What came with 4.0 around the round itself: losing your connection, sitting out, commands, your own settings and the owner's new tools. */
public class FreshTest implements FabricClientGameTest {
	private static final List<String> EVERYONE = List.of("Player0", "Friend1", "Friend2", "Friend3");

	@Override
	public void runTest(ClientGameTestContext context) {
		if (List.of("rejoin", "tools", "freshtwists").stream().noneMatch(TestWorld::wanted)) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			BlockPos middle = server.computeOnServer(s -> {
				for (int i = 1; i <= 3; i++) join(s, "Friend" + i);
				return host(s).blockPosition();
			});
			context.waitTicks(20);
			Map<String, String> before = server.computeOnServer(s -> snapshot(s.overworld(), middle, 40));
			if (wanted("rejoin")) {
				rejoin(context, server);
				sitOut(context, server);
				tidy(context, server);
			}
			if (wanted("tools")) {
				typed(context, server);
				tools(context, server);
				pranks(context, server);
			}
			if (wanted("freshtwists")) twists(context, server);
			reset(server);
			server.runOnServer(s -> {
				same(before, snapshot(s.overworld(), middle, 40), "Everything is put back after all of that");
				for (ServerPlayer p : s.getPlayerList().getPlayers()) {
					for (var a : List.of(Attributes.SCALE, Attributes.GRAVITY, Attributes.MOVEMENT_SPEED, Attributes.JUMP_STRENGTH, Attributes.MAX_HEALTH, Attributes.ATTACK_DAMAGE, Attributes.ATTACK_SPEED, Attributes.STEP_HEIGHT)) {
						if (p.getAttribute(a).getModifiers().stream().anyMatch(m -> m.id().getNamespace().equals("matchpoint"))) throw new AssertionError(p.getPlainTextName() + " still has a changed " + a);
					}
					check(p.getActiveEffects().isEmpty() && !p.getAbilities().mayfly == !p.isCreative(), p.getPlainTextName() + " is back to normal");
				}
			});
		}
	}

	private static void fight(ClientGameTestContext context, TestServerContext server, Settings settings) {
		action(server, "start", settings);
		waitFor(server, Phase.FIGHT, 1200);
		context.waitTicks(3);
	}

	static void leave(TestServerContext server, String name) {
		server.runOnServer(s -> {
			ServerPlayer p = friend(s, name);
			Matchpoint.game().onLeave(p);
			s.getPlayerList().remove(p);
		});
	}

	private static void owner(TestServerContext server, String what, String player, String text) {
		server.runOnServer(s -> power(s, what, player, text));
	}

	private static void power(MinecraftServer s, String what, String player, String text) {
		JsonObject json = new JsonObject();
		json.addProperty("do", what);
		if (player != null) json.addProperty("player", friend(s, player).getStringUUID());
		if (text != null) json.addProperty("text", text);
		Matchpoint.game().onAction(host(s), "owner", json.toString());
	}

	private static void type(TestServerContext server, String who, String command) {
		server.runOnServer(s -> {
			ServerPlayer p = who == null ? host(s) : friend(s, who);
			s.getCommands().performPrefixedCommand(p.createCommandSourceStack(), command);
		});
	}

	private static boolean has(ServerPlayer p, net.minecraft.world.item.Item item) {
		return p.getInventory().hasAnyMatching(x -> x.is(item));
	}

	/** A lost connection keeps your place for a while. */
	private static void rejoin(ClientGameTestContext context, TestServerContext server) {
		Settings settings = withLoadouts(server);
		settings.rejoinSeconds = 5;
		fight(context, server, settings);
		server.runOnServer(s -> friend(s, "Friend1").setHealth(9));
		context.waitTicks(3);
		leave(server, "Friend1");
		context.waitTicks(20);
		check(Peek.plays("Friend1") && server.computeOnServer(s -> Matchpoint.game().phase()) == Phase.FIGHT, "Someone who loses their connection isn't out right away");
		server.runOnServer(s -> join(s, "Friend1"));
		context.waitTicks(5);
		server.runOnServer(s -> {
			ServerPlayer p = friend(s, "Friend1");
			check(p.gameMode() == GameType.SURVIVAL && has(p, Items.DIAMOND_SWORD) && Math.abs(p.getHealth() - 9) < 1.5, "They carry on with their items and their health: " + p.getHealth() + " " + p.gameMode());
			check(!p.hurtServer(p.level(), p.damageSources().playerAttack(friend(s, "Friend2")), 5), "Nobody can hurt them right after they're back");
		});
		leave(server, "Friend1");
		context.waitTicks(130);
		check(!Peek.plays("Friend1"), "Whoever stays away is out after a while");
		server.runOnServer(s -> join(s, "Friend1"));
		context.waitTicks(5);
		server.runOnServer(s -> check(friend(s, "Friend1").gameMode() == GameType.SPECTATOR, "And watches when they come back too late"));
		// Leaving a fight you're losing still gives the kill away.
		server.runOnServer(s -> {
			ServerPlayer victim = friend(s, "Friend2");
			victim.setInvulnerableTime(0);
			victim.damageCooldownTime = 0;
			victim.hurtServer(victim.level(), victim.damageSources().playerAttack(friend(s, "Friend3")), 3);
		});
		leave(server, "Friend2");
		check(!Peek.plays("Friend2"), "Leaving in the middle of a fight is still losing it");
		server.runOnServer(s -> join(s, "Friend2"));
		// The owner stops a paused round: nothing stays frozen, and nobody is told to go.
		action(server, "pause", null);
		context.waitTicks(3);
		action(server, "stop", null);
		context.waitTicks(3);
		server.runOnServer(s -> check(Matchpoint.game().phase() == Phase.ENDED && !s.tickRateManager().isFrozen(), "Stopping a paused round lets the game run again"));
		reset(server);

		// During the countdown and while gathering, a place is kept too.
		settings = withLoadouts(server);
		settings.countdown = 5;
		action(server, "start", settings);
		waitFor(server, Phase.COUNTDOWN, 1200);
		leave(server, "Friend1");
		context.waitTicks(5);
		server.runOnServer(s -> join(s, "Friend1"));
		waitFor(server, Phase.FIGHT, 600);
		context.waitTicks(5);
		server.runOnServer(s -> check(Peek.plays("Friend1") && friend(s, "Friend1").gameMode() == GameType.SURVIVAL && has(friend(s, "Friend1"), Items.DIAMOND_SWORD), "Coming back during the countdown, they fight along"));
		action(server, "stop", null);
		reset(server);
	}

	private static void sitOut(ClientGameTestContext context, TestServerContext server) {
		Settings settings = new Settings();
		settings.gatherMode = Settings.GatherMode.ITEM_LIMIT;
		action(server, "start", settings);
		waitFor(server, Phase.GATHER, 200);
		type(server, "Friend1", "mp sitout");
		context.waitTicks(3);
		server.runOnServer(s -> check(!Peek.listed("Friend1") && friend(s, "Friend1").gameMode() == GameType.SPECTATOR, "Sitting out while everyone gathers counts right away"));
		type(server, "Friend1", "mp sitout");
		context.waitTicks(3);
		server.runOnServer(s -> check(Peek.listed("Friend1") && friend(s, "Friend1").gameMode() == GameType.CREATIVE, "And so does changing your mind"));
		type(server, null, "mp stop");
		context.waitTicks(3);
		check(server.computeOnServer(s -> Matchpoint.game().phase()) == Phase.ENDED, "The owner can stop it with a command");
		type(server, null, "mp reset");
		waitFor(server, Phase.IDLE, 600);
		for (String name : EVERYONE) type(server, name.equals("Player0") ? null : name, "mp sitout");
		action(server, "start", settings);
		context.waitTicks(5);
		check(server.computeOnServer(s -> Matchpoint.game().phase()) == Phase.IDLE, "Nothing starts when everyone sits out");
		for (String name : EVERYONE) type(server, name.equals("Player0") ? null : name, "mp sitout");
		check(server.computeOnServer(s -> EVERYONE.stream().noneMatch(n -> Matchpoint.game().sitsOut(s.getPlayerList().getPlayer(n).getUUID()))), "Everyone plays again");
	}

	/** The world goes back by itself after a game, unless someone says not yet. */
	private static void tidy(ClientGameTestContext context, TestServerContext server) {
		Settings settings = withLoadouts(server);
		settings.tidySeconds = 3;
		fight(context, server, settings);
		for (String name : List.of("Friend1", "Friend2", "Friend3")) slay(server, name, "Player0");
		waitFor(server, Phase.ENDED, 40);
		type(server, null, "mp wait");
		context.waitTicks(80);
		check(server.computeOnServer(s -> Matchpoint.game().phase()) == Phase.ENDED, "Not yet keeps the world as it is");
		fight(context, server, settings);
		for (String name : List.of("Friend1", "Friend2", "Friend3")) slay(server, name, "Player0");
		waitFor(server, Phase.ENDED, 40);
		waitFor(server, Phase.IDLE, 900);
		check(true, "After a game the world goes back by itself");
	}

	private static void typed(ClientGameTestContext context, TestServerContext server) {
		for (String command : List.of("mp help", "mp help watch", "mp pasue", "mp round", "mp who", "mp stats", "mp stats fri", "mp how", "mp twists", "mp gg", "matchpoint join", "matchpoint putin nobody", "records", "watch", "again", "ready", "t hello", "bet x", "mp zzzzzz")) {
			type(server, "Friend1", command);
			type(server, null, command);
		}
		// Some of them open a page.
		context.waitTicks(5);
		context.runOnClient(c -> c.gui.setScreen(null));
		check(server.computeOnServer(s -> Matchpoint.game().phase()) == Phase.IDLE, "Every command answers, also when there's nothing to do");
		type(server, "Friend1", "mp go");
		context.waitTicks(3);
		check(server.computeOnServer(s -> Matchpoint.game().phase()) == Phase.IDLE, "Friends can't start a game with a command");
		server.runOnServer(s -> {
			ServerPlayer p = friend(s, "Friend1");
			for (String pref : Peek.prefs()) Peek.click(p, "me:pref:" + pref);
			for (String to : List.of("me:prefs", "me:info", "me:pref:nothing", "me:pref")) Peek.click(p, to);
			check(!Peek.pref(p, "HITS").equals("On") && Peek.pref(host(s), "HITS").equals("On"), "Everyone has settings of their own");
			while (!Peek.pref(p, "SOUNDS").equals("On")) Peek.click(p, "me:pref:SOUNDS");
		});
	}

	private static void tools(ClientGameTestContext context, TestServerContext server) {
		Settings settings = withLoadouts(server);
		settings.lives = 3;
		settings.fightMinutes = 5;
		settings.safeSeconds = 0;
		fight(context, server, settings);
		type(server, null, "mp pause");
		context.waitTicks(3);
		check(server.computeOnServer(s -> s.tickRateManager().isFrozen()), "/mp pause pauses");
		type(server, null, "mp pause");
		server.waitFor(s -> !s.tickRateManager().isFrozen(), 200);
		owner(server, "lesslife", "Friend1", null);
		check(Peek.lives("Friend1") == 2, "The owner can take a life");
		owner(server, "lesslife", "Friend1", null);
		owner(server, "lesslife", "Friend1", null);
		check(Peek.lives("Friend1") == 1, "But never the last one");
		owner(server, "hearts", "Friend1", "more");
		server.runOnServer(s -> check(friend(s, "Friend1").getMaxHealth() == 24, "Two more hearts"));
		owner(server, "hearts", "Friend1", "normal");
		server.runOnServer(s -> {
			check(friend(s, "Friend1").getMaxHealth() == 20, "And back to normal");
			ItemStack sword = friend(s, "Friend1").getInventory().getItem(0);
			sword.setDamageValue(50);
		});
		owner(server, "repair", "Friend1", null);
		server.runOnServer(s -> check(friend(s, "Friend1").getInventory().getItem(0).getDamageValue() == 0, "Repair makes items as good as new"));
		server.runOnServer(s -> friend(s, "Friend1").teleportTo(friend(s, "Friend1").getX() + 5, friend(s, "Friend1").getY() + 1, friend(s, "Friend1").getZ()));
		owner(server, "start", "Friend1", null);
		server.runOnServer(s -> check(friend(s, "Friend1").position().distanceTo(Peek.spot("Friend1")) < 1, "Back to the start"));
		for (String what : List.of("twist", "reveal", "loot", "swaptwo", "show", "flip", "dice", "pick", "machine", "surprise", "fireworks")) owner(server, what, null, null);
		owner(server, "minute", null, "more");
		owner(server, "countdown", null, "2");
		check(server.computeOnServer(s -> Peek.settings().fightMinutes) == 6 && server.computeOnServer(s -> Peek.twists().size()) == 1, "A minute more and a twist in the middle of the fight");
		context.waitTicks(60);
		context.takeScreenshot("tools");
		server.runOnServer(s -> check(EVERYONE.stream().allMatch(n -> s.getPlayerList().getPlayer(n).isAlive()), "None of it hurts anyone"));
		owner(server, "undoall", null, null);
		action(server, "stop", null);
		reset(server);
	}

	/** Every prank there is, on the same player, and then everything undone. */
	private static void pranks(ClientGameTestContext context, TestServerContext server) {
		context.waitTicks(220);
		server.runOnServer(s -> {
			ServerPlayer p = friend(s, "Friend2");
			p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET));
			p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.STICK));
		});
		for (Trolls.Troll troll : Trolls.ALL) if (!List.of("nearby", "butter", "yeet").contains(troll.key())) owner(server, "troll", "Friend2", troll.key());
		owner(server, "troll", "Friend2", "pumpkin");
		for (Sneaky.Troll troll : Sneaky.ALL) owner(server, "sneaky", "Friend2", troll.key());
		context.waitTicks(40);
		server.runOnServer(s -> check(friend(s, "Friend2").isAlive() && Peek.sneaky("Friend2").size() == Sneaky.ALL.size(), "All of the pranks at once don't hurt anyone"));
		owner(server, "undoall", null, null);
		context.waitTicks(5);
		server.runOnServer(s -> {
			ServerPlayer p = friend(s, "Friend2");
			check(p.getItemBySlot(EquipmentSlot.HEAD).is(Items.GOLDEN_HELMET) && p.getActiveEffects().isEmpty() && Peek.sneaky("Friend2").isEmpty(), "And undoing them puts every single thing back: " + p.getActiveEffects() + " " + p.getItemBySlot(EquipmentSlot.HEAD));
			check(p.getAttributeValue(Attributes.ATTACK_SPEED) == host(s).getAttributeValue(Attributes.ATTACK_SPEED), "Also the ones you can hardly notice");
			p.getInventory().clearContent();
		});
		context.waitTicks(20);
	}

	private static void twists(ClientGameTestContext context, TestServerContext server) {
		Settings settings = withLoadouts(server);
		settings.lives = 50;
		settings.safeSeconds = 0;
		settings.twists.addAll(List.of(Twist.DASH, Twist.DOUBLE_JUMP, Twist.SHAPESHIFT, Twist.UPPERCUT, Twist.BERSERK, Twist.GOLDEN, Twist.ENDLESS_ARROWS, Twist.SPOTLIGHT, Twist.PRESENTS, Twist.SHUFFLE, Twist.MAGNET, Twist.EXPLOSIVE, Twist.LONG_SHOTS));
		for (Twist twist : List.of(Twist.SHAPESHIFT, Twist.PRESENTS, Twist.SHUFFLE, Twist.MAGNET, Twist.SPOTLIGHT)) settings.twistPower.put(twist, 5);
		settings.twistPower.put(Twist.GOLDEN, 3);
		fight(context, server, settings);
		server.runOnServer(s -> check(friend(s, "Friend1").getAbilities().mayfly, "Everyone can jump twice"));
		server.waitFor(s -> has(friend(s, "Friend1"), Items.BOW) && has(friend(s, "Friend1"), Items.ARROW), 100);
		server.waitFor(s -> friend(s, "Friend1").getAbsorptionAmount() == 4, 160);
		check(true, "Golden hearts for staying out of trouble, and arrows that never run out");
		server.waitFor(s -> friend(s, "Friend1").getScale() != 1, 160);
		server.waitFor(s -> EVERYONE.stream().anyMatch(n -> s.getPlayerList().getPlayer(n).hasEffect(MobEffects.GLOWING)), 200);
		check(true, "Shapeshifters change size and the spotlight finds someone");
		slay(server, "Friend2", "Friend1");
		context.waitTicks(3);
		server.runOnServer(s -> check(friend(s, "Friend1").getAttributeValue(Attributes.ATTACK_SPEED) > friend(s, "Friend3").getAttributeValue(Attributes.ATTACK_SPEED), "A kill makes you faster"));
		context.waitTicks(30);
		context.takeScreenshot("fresh-twists");
		action(server, "stop", null);
		reset(server);

		settings = withLoadouts(server);
		settings.twists.addAll(List.of(Twist.HOT_FEET, Twist.RED_LIGHT));
		settings.twistPower.put(Twist.HOT_FEET, 2);
		settings.twistPower.put(Twist.RED_LIGHT, 10);
		settings.graceSeconds = 0;
		settings.lives = 50;
		fight(context, server, settings);
		server.waitFor(s -> friend(s, "Friend1").isOnFire(), 120);
		check(true, "Standing still gets hot");
		server.waitFor(s -> Peek.redLight(), 260);
		context.waitTicks(30);
		float health = server.computeOnServer(s -> {
			ServerPlayer p = friend(s, "Friend2");
			p.setHealth(20);
			p.clearFire();
			p.setInvulnerableTime(0);
			p.damageCooldownTime = 0;
			p.teleportTo(p.getX() + 2, p.getY(), p.getZ());
			return p.getHealth();
		});
		context.waitTicks(8);
		server.runOnServer(s -> check(friend(s, "Friend2").getHealth() < health, "Moving on a red light hurts"));
		action(server, "stop", null);
		reset(server);
	}
}
