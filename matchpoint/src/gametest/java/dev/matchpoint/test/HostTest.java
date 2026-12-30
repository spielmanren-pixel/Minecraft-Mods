package dev.matchpoint.test;

import static dev.matchpoint.test.ModesTest.*;
import static dev.matchpoint.test.TestWorld.*;

import com.google.gson.JsonObject;
import dev.matchpoint.ArenaMap;
import dev.matchpoint.Limit;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Peek;
import dev.matchpoint.Phase;
import dev.matchpoint.Settings;
import dev.matchpoint.Twist;
import dev.matchpoint.client.MatchpointScreen;
import dev.matchpoint.client.Saving;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/** What came with 1.4: the menu for friends, the owner's powers, and more goals, twists and rewards. */
public class HostTest implements FabricClientGameTest {
	private static final List<String> EVERYONE = List.of("Player0", "Friend1", "Friend2", "Friend3");

	@Override
	public void runTest(ClientGameTestContext context) {
		List<String> names = List.of("friends", "owner", "teamgoals", "sologoals", "moretwists", "rewards");
		if (names.stream().noneMatch(TestWorld::wanted)) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			BlockPos middle = server.computeOnServer(s -> {
				for (int i = 1; i <= 3; i++) join(s, "Friend" + i);
				return host(s).blockPosition();
			});
			context.waitTicks(20);
			Map<String, String> before = server.computeOnServer(s -> snapshot(s.overworld(), middle, 40));
			if (wanted("friends")) friends(context, server);
			if (wanted("owner")) {
				gear(context, server);
				owner(context, server);
			}
			if (wanted("teamgoals")) {
				flag(context, server);
				kings(context, server);
				siege(context, server);
			}
			if (wanted("sologoals")) {
				gems(context, server);
				assassins(context, server);
				potato(context, server);
			}
			if (wanted("moretwists")) {
				stacked(context, server);
				falling(context, server);
				clock(context, server);
			}
			if (wanted("rewards")) {
				rewards(context, server);
				underdog(context, server);
				lateJoin(context, server);
			}
			reset(server);
			server.runOnServer(s -> {
				same(before, snapshot(s.overworld(), middle, 40), "Everything is put back after all of that");
				for (ServerPlayer p : s.getPlayerList().getPlayers()) {
					for (var a : List.of(Attributes.SCALE, Attributes.GRAVITY, Attributes.MOVEMENT_SPEED, Attributes.JUMP_STRENGTH, Attributes.MAX_HEALTH, Attributes.ATTACK_DAMAGE, Attributes.STEP_HEIGHT, Attributes.BOUNCINESS, Attributes.FRICTION_MODIFIER, Attributes.FALL_DAMAGE_MULTIPLIER)) {
						if (p.getAttribute(a).getModifiers().stream().anyMatch(m -> m.id().getNamespace().equals("matchpoint"))) throw new AssertionError(p.getPlainTextName() + " still has a changed " + a);
					}
					check(p.getActiveEffects().isEmpty(), p.getPlainTextName() + " is back to normal");
				}
			});
		}
	}

	private static void fight(ClientGameTestContext context, TestServerContext server, Settings settings) {
		action(server, "start", settings);
		waitFor(server, Phase.FIGHT, 1200);
		context.waitTicks(3);
	}

	private static void owner(TestServerContext server, String what, String player, String text) {
		server.runOnServer(s -> Matchpoint.game().onAction(host(s), "owner", power(s, what, player, text)));
	}

	private static String power(MinecraftServer s, String what, String player, String text) {
		JsonObject json = new JsonObject();
		json.addProperty("do", what);
		if (player != null) json.addProperty("player", friend(s, player).getStringUUID());
		if (text != null) json.addProperty("text", text);
		return json.toString();
	}

	private static boolean has(MinecraftServer s, String name, Item item) {
		return count(s, name, item) > 0;
	}

	private static int count(MinecraftServer s, String name, Item item) {
		int count = 0;
		var inventory = friend(s, name).getInventory();
		for (int i = 0; i < inventory.getContainerSize(); i++) if (inventory.getItem(i).is(item)) count += inventory.getItem(i).getCount();
		return count;
	}

	private static void moveTo(TestServerContext server, String name, Vec3 to) {
		server.runOnServer(s -> friend(s, name).teleportTo(to.x, to.y, to.z));
	}

	private static boolean shows(ClientGameTestContext context, String label) {
		return context.computeOnClient(c -> find(c.gui.screen(), label) != null);
	}

	private static void scroll(ClientGameTestContext context, double amount) {
		context.getInput().setCursorPos(420, 300);
		context.getInput().scroll(amount);
		context.waitTicks(3);
	}

	private static void use(ClientGameTestContext context, Settings settings) {
		context.runOnClient(c -> Saving.use(settings));
		// The panel tells the server within a second.
		context.waitTicks(30);
	}

	// Friends

	/** The settings in pictures: all of them are there, and one click changes one. */
	private static void everySetting(Friend one, ServerPlayer p) {
		for (int tab = 0; tab < Peek.tabs(); tab++) {
			one.visit("every:" + tab);
			StringBuilder all = new StringBuilder(one.says());
			for (int i = 0; i < 40 && one.shows("Further down"); i++) {
				one.click("Further down");
				all.append('\n').append(one.says());
			}
			for (String label : Peek.labels(tab, Peek.menuSettings(p))) check(all.indexOf(label) >= 0, "In pictures too: " + label);
		}
		String before = Peek.menuSettings(p).toJson();
		one.visit("every:0");
		one.click("Goal: ");
		check(one.shows("Most kills") && one.shows("Spleef"), "A long list has a page");
		one.click("Back");
		check(one.title().equals("Settings: Goal"), "And goes back to the settings: " + one.title());
		one.click("Rules");
		one.click("Fall damage: On");
		check(one.shows("Fall damage: Off") && !Peek.menuSettings(p).fallDamage, "One click turns something off");
		one.click("Fall damage: Off");
		one.click("Players");
		one.click("Who's playing...");
		one.click("Friend2");
		check(Peek.menuSettings(p).spectators.contains(friend(p.level().getServer(), "Friend2").getStringUUID()) && one.shows("Friend2: Watching"), "A click on someone changes what they do");
		one.click("Friend2");
		check(one.shows("Friend2: Playing"), "And another one changes it back");
		one.click("Back");
		one.click("Items");
		one.click("Banned items...");
		one.click("Shields: Fine");
		check(one.shows("Shields: Banned") && Peek.menuSettings(p).items.contains("minecraft:shield"), "Whole kinds of items are one click");
		one.click("Shields: Banned");
		one.click("Back");
		check(Peek.menuSettings(p).toJson().equals(before), "Everything can be put back with clicks");
		one.click("Type exact numbers");
		check(one.title().equals("Matchpoint: Items") && one.shows("In pictures"), "The form is still there for whoever likes to type");
		one.click("In pictures");
		check(one.title().equals("Settings: Items"), "And goes back to pictures");
	}

	private static void friends(ClientGameTestContext context, TestServerContext server) {
		Friend[] friends = server.computeOnServer(s -> new Friend[] {new Friend(s, "Friend1"), new Friend(s, "Friend2")});
		Friend one = friends[0], two = friends[1];
		String play = Peek.tab("Extras"), winning = Peek.tab("Goal"), players = Peek.tab("Players"), rules = Peek.tab("Rules");
		server.runOnServer(s -> {
			one.look();
			one.visit("main");
			check(!one.hasMenu() || one.title().equals("Matchpoint: You") && !one.shows("Go!") && !one.shows("Rules"), "Friends have no menu until the owner turns it on, only their own page");
			Matchpoint.game().onAction(friend(s, "Friend1"), "start", new Settings().toJson());
			Matchpoint.game().onAction(friend(s, "Friend1"), "sync", Peek.allDifferent().toJson());
			Matchpoint.game().onAction(friend(s, "Friend1"), "owner", power(s, "kick", "Friend2", null));
			check(Matchpoint.game().phase() == Phase.IDLE && friend(s, "Friend2") != null, "Pretending to have the mod gives nobody any power");
		});

		server.runOnServer(s -> {
			// Their own page needs nobody's permission.
			ServerPlayer p = friend(s, "Friend1");
			one.visit("me");
			var page = p.containerMenu;
			check(one.title().equals("Matchpoint: You") && one.shows("My stats") && one.shows("Sit out"), "Everyone has a page of their own");
			one.click("My settings");
			boolean on = one.shows("Hit info: On");
			check(one.title().equals("Matchpoint: My settings") && one.shows("Wardrobe..."), "With their own settings");
			one.click("Hit info");
			check(one.shows(on ? "Hit info: Off" : "Hit info: On"), "One click changes one");
			one.click("Hit info");
			one.click("Back");
			one.click("More info");
			check(one.title().equals("Matchpoint: More info") && one.says().contains("Friend2"), "The answers are right on the page");
			check(p.containerMenu == page, "The mouse stays where it is from page to page");
			one.click("Who's here");
			check(one.chat.stream().anyMatch(m -> m.contains("players here")) && p.containerMenu == p.inventoryMenu, "A click puts one in chat");
		});
		// The same on a real screen, also coming from the other kind of menu.
		server.runOnServer(s -> Peek.click(host(s), "me"));
		context.waitTicks(5);
		context.runOnClient(c -> check(c.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen x && x.getTitle().getString().equals("Matchpoint: You"), "It shows as a page of pictures"));
		context.takeScreenshot("page-you");
		server.runOnServer(s -> Peek.click(host(s), "me:prefs"));
		context.waitTicks(5);
		context.runOnClient(c -> check(c.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen x && x.getTitle().getString().equals("Matchpoint: My settings"), "And turns to the next one"));
		context.takeScreenshot("page-settings");
		server.runOnServer(s -> Peek.click(host(s), "powers"));
		context.waitTicks(5);
		context.runOnClient(c -> check(c.gui.screen() instanceof net.minecraft.client.gui.screens.dialog.DialogScreen, "From there to a page with buttons"));
		server.runOnServer(s -> Peek.click(host(s), "me"));
		context.waitTicks(5);
		context.runOnClient(c -> check(c.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen, "And back"));
		server.runOnServer(s -> Peek.click(host(s), "close"));
		context.waitTicks(5);
		context.runOnClient(c -> check(c.gui.screen() == null, "Close closes it"));

		Settings settings = withLoadouts(server);
		settings.friendsMenu = true;
		use(context, settings);
		server.runOnServer(s -> {
			one.look();
			check(one.chat.stream().anyMatch(m -> m.contains("You can use the Matchpoint menu")), "Friends hear that they can use the menu");
			s.getCommands().performPrefixedCommand(friend(s, "Friend1").createCommandSourceStack(), "matchpoint");
			one.look();
			check(one.title().equals("Matchpoint") && one.shows("Go!") && one.shows("Last one standing") && one.shows("Game Night"), "/matchpoint opens the games, like the owner's panel");
			check(!one.shows("Owner"), "Friends don't get the owner's powers");
			// Pick a game and change it, all with single clicks.
			one.click("Fights");
			one.click("Last one standing");
			check(one.title().equals("Last one standing") && one.shows("Lives: 1") && one.shows("Items from:"), "A click on a game shows what matters most about it");
			one.click("Lives: 1");
			check(one.shows("Lives: 2"), "One click changes a setting, and the page shows it");
			one.click("Map:");
			one.click("Volcano Island");
			check(one.title().equals("Last one standing") && one.shows("Map: Volcano Island"), "Long lists have a page of their own");
			one.click("Twists");
			one.click("Size");
			one.click("Giants");
			one.click("Back");
			// Their own preset of it.
			one.click("Save this as a preset");
			check(one.title().equals("Save as a preset") && one.asks("name"), "A preset gets a name");
			one.click("Save", Map.of("name", StringTag.valueOf("Lava giants")));
			check(one.title().equals("Matchpoint") && one.shows("Lava giants") && Peek.presetNow(friend(s, "Friend1")).equals("Lava giants"), "And is there to pick from then on");
			one.click("Take and hold");
			one.click("Bed Wars");
			check(one.title().equals("Bed Wars") && one.shows("Line-up"), "Every game has its own settings");
			one.click("Back to all games");
			one.click("My presets");
			one.click("Lava giants");
			check(one.title().equals("Lava giants") && one.shows("Lives: 2") && one.shows("Map: Volcano Island") && one.says().contains("Giants"), "One click brings a preset back");
			one.click("Lives: 2");
			check(one.shows("Lives: 3") && Peek.presetNow(friend(s, "Friend1")).equals("Lava giants, changed"), "It says when it isn't the same any more");
			one.click("Undo changes");
			check(one.shows("Lives: 2") && Peek.presetNow(friend(s, "Friend1")).equals("Lava giants"), "And goes back");
			s.getCommands().performPrefixedCommand(friend(s, "Friend1").createCommandSourceStack(), "mp mode sumo");
			check(Peek.menuSettings(friend(s, "Friend1")).goal == Settings.Goal.SUMO, "A game can be typed too");
			s.getCommands().performPrefixedCommand(friend(s, "Friend1").createCommandSourceStack(), "mp preset lava");
			check(Peek.presetNow(friend(s, "Friend1")).equals("Lava giants"), "And so can a preset");
			// One word for anything.
			s.getCommands().performPrefixedCommand(friend(s, "Friend1").createCommandSourceStack(), "mp find volcano");
			one.look();
			check(one.title().equals("Found for: volcano") && one.shows("Volcano Island"), "A word finds a map: " + one.says());
			one.click("Volcano Island");
			check(Peek.menuSettings(friend(s, "Friend1")).map == ArenaMap.VOLCANO, "And a click picks it");
			one.visit("main");
			one.click("Find...");
			check(one.asks("word"), "Without typing a command it asks for the word");
			one.click("Find", Map.of("word", StringTag.valueOf("cps")));
			check(one.title().equals("Found for: cps") && one.shows("PvP style"), "Words that people use find what's called something else");
			Peek.noPresets();
			one.visit("main");
			one.click("Fights");
			one.click("Last one standing");
			one.click("Every setting");
			check(one.title().equals("Settings: Goal") && one.shows("Go!"), "Every setting is one click further");
			for (String page : List.of("Goal", "Items", "Extras", "Players", "Rules", "World", "Display")) check(one.shows(page), "Friends have the " + page + " page");
			check(!one.shows("Owner"), "Friends don't see the Owner page");
			everySetting(one, friend(s, "Friend1"));
			// The menu for friends who have the mod is the very same.
			Matchpoint.game().onAction(friend(s, "Friend1"), "menu", "");
			one.look();
			check(one.title().startsWith("Matchpoint") && one.shows("Go!"), "Friends with the mod get the same menu");
			Matchpoint.game().onAction(friend(s, "Friend1"), "panel", "");
			one.look();
			check(one.title().startsWith("Matchpoint") && one.shows("Go!"), "And the same when they press K");
			for (String form : Peek.forms()) one.visit(form);
			check(true, "Every tab of the menu can be sent and read");

			one.visit("tab:" + play);
			check(one.asks("healing") && !one.asks("killEffectSeconds"), "A whole tab is on one screen, and details stay hidden here too");
			one.click("Save", Map.of("healing", StringTag.valueOf("2"), "killItem", StringTag.valueOf("1")));
			check(one.asks("killItems") && one.says().contains("Saved"), "And show up once they matter");
			one.click("Save", Map.of("killItems", StringTag.valueOf("3 diamond, 1 nonsense")));
			check(one.says().contains("I don't know one of these items"), "A typing mistake is explained");
			one.click("Rules", Map.of("killItems", StringTag.valueOf("3 diamond, bow")));
			check(one.asks("fallDamage"), "Switching tabs keeps what was filled in, and opens the other tab");
			one.visit("tab:" + winning);
			one.click("Goal: Last one standing");
			check(one.shows("Most kills") && !one.shows("Spleef"), "Goals come in groups");
			one.click("Take and hold");
			one.click("Emerald rush");
			check(one.asks("gemTarget"), "Choosing from a list works for friends");
			one.visit("tab:" + play);
			one.click("Choose twists");
			one.click("Size");
			one.click("Fighting", Map.of("twist_GIANT", ByteTag.valueOf(true)));
			one.click("Save", Map.of("twist_FIRE", ByteTag.valueOf(true)));
			check(one.asks("power_GIANT"), "Friends can pick several twists and their strength");
			// Anything can come from someone else's computer.
			var bad = new net.minecraft.nbt.CompoundTag();
			bad.putString("to", "save:" + players + ":tab:" + players);
			bad.putString("friendsMenu", "x");
			bad.putBoolean("askFirst", true);
			bad.putBoolean("startersStop", false);
			bad.putFloat("healOnKill", Float.NaN);
			for (String to : List.of("tab:99", "tab:-1", "save", "save:x", "save:9:tab:0", "choose:1:goal:999", "choose:::", "twists:a", "pick:0:nothing", "settwists:", "settwists:0:SIZE:nothing", "me:pref:x", "me:prefs", "me:info", "tab:7", "save:7:tab:7", "preview", "back", "allow:x", "control:clearRecords", "::", "save:0:save:0:tab:0", "me", "me:nothing", "me:next", "me:free", "me:ready", "me:again", "save:0:me", "resettab:0", "resettab:x", "sureresettab:99", "me:round", "me:here")) one.visit(to);
			friend(s, "Friend1").connection.handleCustomClickAction(new net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket(dev.matchpoint.Menus.CLICK, java.util.Optional.of(bad)));
			friend(s, "Friend1").connection.handleCustomClickAction(new net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket(dev.matchpoint.Menus.CLICK, java.util.Optional.empty()));
		});
		context.waitTicks(10);
		Settings now = context.computeOnClient(c -> Saving.settings());
		check(now.healing == Settings.Healing.FULL && now.killItem == Settings.KillItem.PICKED && now.killItems.size() == 2 && now.goal == Settings.Goal.GEMS && now.twists.equals(Set.of(Twist.GIANT, Twist.FIRE)), "What friends change shows up in the owner's panel");
		check(now.friendsMenu && !now.askFirst && now.startersStop && now.loadout.equals("Knight"), "Nothing else changes, and friends can't give themselves more rights");

		// The owner sees the same screens.
		context.runOnClient(c -> c.gui.setScreen(new MatchpointScreen(null)));
		context.waitTicks(3);
		click(context, "Owner");
		context.waitTicks(3);
		context.takeScreenshot("owner-tab");
		click(context, "See their menu");
		context.waitTicks(20);
		context.takeScreenshot("menu-home");
		server.runOnServer(s -> Peek.click(host(s), "tab:" + players));
		context.waitTicks(10);
		context.takeScreenshot("menu-players");
		scroll(context, -6);
		context.takeScreenshot("menu-players-2");
		server.runOnServer(s -> Peek.click(host(s), "twists:" + play));
		context.waitTicks(10);
		context.takeScreenshot("menu-twists");
		server.runOnServer(s -> Peek.click(host(s), "pick:" + winning + ":goal"));
		context.waitTicks(10);
		context.takeScreenshot("menu-list");
		server.runOnServer(s -> Peek.click(host(s), "close"));
		context.waitTicks(10);
		check(context.computeOnClient(c -> c.gui.screen() == null), "The menu closes");
		context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_G);
		context.waitTicks(10);
		context.takeScreenshot("quick-actions");
		click(context, "Open the menu");
		context.waitTicks(10);
		server.runOnServer(s -> check(Peek.pictures(host(s)).values().stream().anyMatch(p -> p.startsWith("Go!")), "The Quick Actions key opens the menu, also without the mod"));
		context.takeScreenshot("menu-from-quick-actions");
		server.runOnServer(s -> host(s).closeContainer());
		context.waitTicks(5);

		// One friend may only change things, the other only start.
		Settings some = withLoadouts(server);
		some.friendsMenu = true;
		some.askFirst = true;
		server.runOnServer(s -> {
			some.mayStart.put(friend(s, "Friend1").getStringUUID(), false);
			some.mayChange.put(friend(s, "Friend2").getStringUUID(), false);
		});
		use(context, some);
		server.runOnServer(s -> {
			one.visit("main");
			two.visit("main");
			check(!one.shows("Go!") && one.shows("Every setting") && two.shows("Go!") && !two.shows("Every setting"), "Rights are per person");
			two.click("Take and hold");
			two.click("Bed Wars");
			check(two.chat.stream().anyMatch(c -> c.contains("not change the settings")), "Someone who may only start games hears why a click does nothing");
			one.visit("start");
			two.visit("save:" + winning + ":pick:" + winning + ":goal");
			check(Matchpoint.game().phase() == Phase.IDLE && two.title().equals("Matchpoint") && !two.shows("Every setting"), "And hold for clicks that weren't offered");
			two.click("Go!");
			check(Matchpoint.game().phase() == Phase.IDLE, "A friend's game waits for the owner");
			two.visit("allow:" + friend(s, "Friend2").getStringUUID());
			check(Matchpoint.game().phase() == Phase.IDLE, "Friends can't agree with themselves");
		});
		context.waitTicks(5);
		context.takeScreenshot("asked-to-start");
		server.runOnServer(s -> Peek.click(host(s), "allow:" + friend(s, "Friend2").getStringUUID()));
		waitFor(server, Phase.FIGHT, 400);
		server.runOnServer(s -> {
			check(has(s, "Friend3", Items.DIAMOND_SWORD), "A friend's game has the owner's loadouts");
			one.visit("main");
			check(!one.shows("Stop"), "Only who may start may stop");
			two.visit("main");
			two.click("Stop");
			check(Matchpoint.game().phase() == Phase.FIGHT && two.shows("Yes, end it"), "Stopping a fight asks once more");
			two.click("Yes, end it");
			check(Matchpoint.game().phase() != Phase.FIGHT, "And then it stops");
		});
		reset(server);

		Settings own = withLoadouts(server);
		own.friendsMenu = true;
		own.menuKind = Settings.MenuKind.OWN;
		use(context, own);
		server.runOnServer(s -> {
			one.visit("tab:" + rules);
			one.click("Save", Map.of("fallDamage", ByteTag.valueOf(false)));
			two.visit("choose:" + winning + ":goal:1");
		});
		context.waitTicks(10);
		check(context.computeOnClient(c -> Saving.settings().fallDamage && Saving.settings().goal == Settings.Goal.LAST_STANDING), "With settings of their own, friends don't touch yours");
		server.runOnServer(s -> {
			one.visit("main");
			one.click("Go!");
		});
		waitFor(server, Phase.FIGHT, 400);
		server.runOnServer(s -> check(!Peek.settings().fallDamage && Peek.settings().goal == Settings.Goal.LAST_STANDING, "Everyone starts games with their own settings"));
		reset(server);

		use(context, new Settings());
		server.runOnServer(s -> {
			one.look();
			one.forget();
			one.visit("start");
			one.visit("main");
			check((!one.hasMenu() || one.title().equals("Matchpoint: You") && !one.shows("Go!")) && Matchpoint.game().phase() == Phase.IDLE, "Turning it off takes the menu away again");
		});
	}

	// Owner

	private static void gear(ClientGameTestContext context, TestServerContext server) {
		context.runOnClient(c -> c.gui.setScreen(new MatchpointScreen(null)));
		context.waitTicks(3);
		click(context, "Owner");
		context.waitTicks(3);
		click(context, "Make my first gear...");
		context.waitTicks(3);
		context.takeScreenshot("gear-empty");
		click(context, "Make OP gear");
		context.waitTicks(3);
		context.takeScreenshot("gear-op");
		check(Saving.gear().contains("netherite_helmet") && Saving.gear().contains("sharpness"), "Gear is saved to disk right away");
		server.runOnServer(s -> {
			host(s).getInventory().clearContent();
			host(s).getInventory().setItem(0, new ItemStack(Items.DIRT, 5));
		});
		click(context, "Give it to me");
		context.waitTicks(5);
		server.runOnServer(s -> {
			ServerPlayer me = host(s);
			check(me.getInventory().getItem(39).is(Items.NETHERITE_HELMET) && me.getInventory().getItem(0).is(Items.NETHERITE_SWORD) && me.getInventory().getItem(0).isEnchanted(), "One click gives the owner all of it");
			check(count(s, "Player0", Items.DIRT) == 5, "What was in the way isn't lost");
			me.getInventory().getItem(0).setDamageValue(100);
			me.getInventory().removeItem(39, 1);
		});
		context.runOnClient(c -> c.gui.screen().onClose());
		context.waitTicks(3);
		context.takeScreenshot("gear-in-tab");
		click(context, "Get My gear 1");
		context.waitTicks(5);
		server.runOnServer(s -> check(count(s, "Player0", Items.NETHERITE_SWORD) == 1 && host(s).getInventory().getItem(0).getDamageValue() == 0 && count(s, "Player0", Items.NETHERITE_HELMET) == 1 && count(s, "Player0", Items.TOTEM_OF_UNDYING) < 5, "A second click fills it up again without doubles"));
		check(!context.computeOnClient(c -> Saving.text()).contains("sharpness"), "Your gear is never in a copied setup");
		context.runOnClient(c -> c.gui.setScreen(null));
		JsonObject stolen = new JsonObject();
		stolen.addProperty("do", "gear");
		stolen.addProperty("text", "{\"name\":\"x\",\"slots\":[{\"slot\":0,\"item\":{\"id\":\"minecraft:dragon_egg\",\"count\":1}}]}");
		server.runOnServer(s -> {
			Matchpoint.game().onAction(friend(s, "Friend1"), "owner", stolen.toString());
			check(!has(s, "Friend1", Items.DRAGON_EGG) && !has(s, "Player0", Items.DRAGON_EGG), "Nobody else can use it, even with the mod");
		});
		// During a round it isn't taken away by bans.
		Settings settings = withLoadouts(server);
		settings.gatherMode = Settings.GatherMode.RANDOM;
		settings.items.addAll(List.of("minecraft:dragon_egg", "minecraft:netherite_sword"));
		fight(context, server, settings);
		server.runOnServer(s -> Matchpoint.game().onAction(host(s), "owner", stolen.toString()));
		context.waitTicks(30);
		server.runOnServer(s -> check(has(s, "Player0", Items.DRAGON_EGG), "Bans leave the owner's gear alone"));
		reset(server);
		server.runOnServer(s -> host(s).getInventory().clearContent());
	}

	private static void owner(ClientGameTestContext context, TestServerContext server) {
		owner(server, "bring", "Friend1", null);
		server.runOnServer(s -> check(friend(s, "Friend1").distanceTo(host(s)) < 1, "Bring here works"));
		moveTo(server, "Friend2", server.computeOnServer(s -> host(s).position().add(10, 0, 0)));
		owner(server, "goto", "Friend2", null);
		context.waitTicks(3);
		server.runOnServer(s -> {
			check(friend(s, "Friend2").distanceTo(host(s)) < 1, "Go there works");
			friend(s, "Friend1").setHealth(3);
		});
		owner(server, "heal", "Friend1", null);
		owner(server, "freeze", null, null);
		server.runOnServer(s -> {
			check(friend(s, "Friend1").getHealth() == 20, "Heal works");
			check(friend(s, "Friend1").getAttributeValue(Attributes.MOVEMENT_SPEED) == 0 && host(s).getAttributeValue(Attributes.MOVEMENT_SPEED) > 0, "Freeze all stops everyone but the owner");
			ServerPlayer a = friend(s, "Friend1");
			check(!friend(s, "Friend2").hurtServer(a.level(), a.damageSources().playerAttack(a), 3), "Frozen players can't fight");
		});
		owner(server, "freeze", null, null);
		owner(server, "fly", "Friend1", null);
		owner(server, "say", null, "Pizza is here!");
		context.waitTicks(5);
		context.takeScreenshot("owner-message");
		server.runOnServer(s -> check(friend(s, "Friend1").getAttributeValue(Attributes.MOVEMENT_SPEED) > 0 && friend(s, "Friend1").getAbilities().mayfly, "Unfreeze and fly work"));
		owner(server, "fly", "Friend1", null);

		// Stopping someone from one thing.
		owner(server, "limit", "Friend1", "BUILD");
		owner(server, "limit", "Friend1", "FIGHT");
		owner(server, "limit", "Friend1", "CHAT");
		server.runOnServer(s -> {
			ServerPlayer a = friend(s, "Friend1"), b = friend(s, "Friend2");
			check(Matchpoint.game().blocks(a, Limit.BUILD) && Matchpoint.game().blocks(a, Limit.CHAT) && !Matchpoint.game().blocks(b, Limit.BUILD), "The owner can stop one player from building or chatting");
			check(!b.hurtServer(b.level(), a.damageSources().playerAttack(a), 3), "Stopped from fighting means they can't hurt anyone");
			Matchpoint.game().onAction(a, "owner", power(s, "limit", "Friend2", "BUILD"));
			Matchpoint.game().onAction(b, "owner", power(s, "limit", "Friend1", "BUILD"));
			check(!Matchpoint.game().blocks(b, Limit.BUILD) && Matchpoint.game().blocks(a, Limit.BUILD), "Nobody else can stop or allow anything, even with the mod");
		});
		owner(server, "limit", null, "OPEN");
		server.runOnServer(s -> check(Matchpoint.game().blocks(friend(s, "Friend2"), Limit.OPEN) && Matchpoint.game().blocks(friend(s, "Friend3"), Limit.OPEN) && !Matchpoint.game().blocks(host(s), Limit.OPEN), "Stopping everyone leaves the owner alone"));
		owner(server, "unlimit", null, null);
		server.runOnServer(s -> {
			for (ServerPlayer p : s.getPlayerList().getPlayers()) for (Limit limit : Limit.values()) check(!Matchpoint.game().blocks(p, limit), "Allow everything lets " + p.getPlainTextName() + " do everything again");
		});
		// Just for fun.
		owner(server, "size", "Friend1", "giant");
		server.runOnServer(s -> check(friend(s, "Friend1").getAttributeValue(Attributes.SCALE) > 1.5, "Giants are big"));
		owner(server, "size", "Friend1", "normal");
		owner(server, "launch", "Friend2", null);
		server.runOnServer(s -> {
			check(Math.abs(friend(s, "Friend1").getAttributeValue(Attributes.SCALE) - 1) < 0.01, "And back to normal");
			check(friend(s, "Friend2").hasEffect(MobEffects.LEVITATION) && friend(s, "Friend2").hasEffect(MobEffects.SLOW_FALLING), "Launch sends them up and lets them float down");
			friend(s, "Friend2").removeAllEffects();
		});
		// 2.2: boosts, swapping places, lightning, giving, the world, watching, and the same powers without the mod.
		owner(server, "boost", "Friend1", "speed");
		server.runOnServer(s -> check(friend(s, "Friend1").hasEffect(MobEffects.SPEED) && !friend(s, "Friend2").hasEffect(MobEffects.SPEED), "A boost goes to just that player"));
		context.waitTicks(80);
		server.runOnServer(s -> check(friend(s, "Friend1").hasEffect(MobEffects.SPEED), "And it stays on"));
		owner(server, "boost", "Friend1", "speed");
		server.runOnServer(s -> check(!friend(s, "Friend1").hasEffect(MobEffects.SPEED), "Clicking again takes it away"));
		moveTo(server, "Friend2", server.computeOnServer(s -> host(s).position().add(6, 0, 0)));
		context.waitTicks(3);
		Vec3 mine = server.computeOnServer(s -> host(s).position()), theirs2 = server.computeOnServer(s -> friend(s, "Friend2").position());
		owner(server, "swapme", "Friend2", null);
		context.waitTicks(3);
		server.runOnServer(s -> check(host(s).position().distanceTo(theirs2) < 1 && friend(s, "Friend2").position().distanceTo(mine) < 1, "Swap with me trades places"));
		owner(server, "lightning", "Friend1", null);
		context.waitTicks(10);
		server.runOnServer(s -> {
			check(friend(s, "Friend1").getHealth() == 20 && !friend(s, "Friend1").isOnFire(), "Lightning doesn't hurt");
			host(s).setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(Items.DIAMOND, 5));
		});
		owner(server, "givehand", "Friend3", null);
		server.runOnServer(s -> {
			check(has(s, "Friend3", Items.DIAMOND) && host(s).getMainHandItem().getCount() == 5, "Give what I hold copies it");
			host(s).setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
			friend(s, "Friend3").getInventory().clearContent();
		});
		owner(server, "speed", null, "slow");
		server.runOnServer(s -> check(s.tickRateManager().tickrate() == 10, "Slow motion slows the whole game"));
		owner(server, "speed", null, "normal");
		owner(server, "night", null, null);
		owner(server, "storm", null, null);
		server.runOnServer(s -> {
			check(s.tickRateManager().tickrate() == 20, "And normal speed again");
			check(s.overworld().getOverworldClockTime() % 24000 == 13000 && s.getWeatherData().isThundering(), "Night and a storm");
		});
		owner(server, "day", null, null);
		owner(server, "clear", null, null);
		server.runOnServer(s -> check(s.overworld().getOverworldClockTime() % 24000 == 1000 && !s.getWeatherData().isRaining(), "Day and a clear sky"));
		GameType before = server.computeOnServer(s -> host(s).gameMode());
		owner(server, "watch", "Friend2", null);
		context.waitTicks(3);
		server.runOnServer(s -> check(host(s).gameMode() == GameType.SPECTATOR && host(s).getCamera() == friend(s, "Friend2"), "Watch them sees through their eyes"));
		owner(server, "watch", "Friend2", null);
		context.waitTicks(3);
		server.runOnServer(s -> check(host(s).gameMode() == before && host(s).getCamera() == host(s) && host(s).position().distanceTo(theirs2) < 1, "Clicking again puts the owner back"));
		server.runOnServer(s -> {
			String id = friend(s, "Friend1").getStringUUID();
			Peek.click(host(s), "powers");
			Peek.click(host(s), "powers:p:" + id);
			Peek.click(host(s), "powers:p:" + id + ":open:Move");
			Peek.click(host(s), "powers:p:" + id + ":do:Move:freeze:");
			check(friend(s, "Friend1").getAttributeValue(Attributes.MOVEMENT_SPEED) == 0, "Without the mod, the owner's menu has the same powers");
			Peek.click(host(s), "powers:p:" + id + ":do:Move:freeze:");
			Peek.click(host(s), "powers:p:" + id + ":do:Move:kick:");
			check(friend(s, "Friend1").connection != null && s.getPlayerList().getPlayer(friend(s, "Friend1").getUUID()) != null, "A click it doesn't offer does nothing");
			Peek.click(host(s), "powers:all:do:Everyone, you too:boost:jump");
			check(host(s).hasEffect(MobEffects.JUMP_BOOST) && friend(s, "Friend3").hasEffect(MobEffects.JUMP_BOOST), "Boosts for everyone, the owner too");
			Peek.click(host(s), "powers:all:do:Everyone, you too:boost:jump");
			Peek.click(host(s), "powers:world:do:The world:night:");
			check(s.overworld().getOverworldClockTime() % 24000 == 13000, "The world page works");
			Peek.click(host(s), "powers:world:do:The world:day:");
			Peek.click(friend(s, "Friend1"), "powers:all:do:Everyone, you too:heal:");
			Peek.click(host(s), "close");
		});
		// 2.3: harmless pranks.
		for (String troll : List.of("jumpscare", "creeper", "tnt", "hiss", "cave", "spin", "shuffle", "demo", "chickens", "moon")) owner(server, "troll", "Friend2", troll);
		owner(server, "troll", "Friend1", "pumpkin");
		owner(server, "troll", "Friend3", "cage");
		server.runOnServer(s -> {
			check(friend(s, "Friend1").getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).is(Items.CARVED_PUMPKIN), "Pumpkin head puts a pumpkin on");
			BlockPos feet = friend(s, "Friend3").blockPosition();
			check(s.overworld().getBlockState(feet.north()).is(net.minecraft.world.level.block.Blocks.GLASS), "A glass cage goes around them");
			check(friend(s, "Friend2").hasEffect(MobEffects.JUMP_BOOST), "Moon jump");
		});
		context.waitTicks(320);
		server.runOnServer(s -> {
			check(!friend(s, "Friend1").getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).is(Items.CARVED_PUMPKIN), "And the pumpkin comes off by itself");
			check(!s.overworld().getBlockState(friend(s, "Friend3").blockPosition().north()).is(net.minecraft.world.level.block.Blocks.GLASS), "The cage goes away by itself");
			check(s.overworld().getEntities(net.minecraft.world.entity.EntityTypes.CHICKEN, friend(s, "Friend2").getBoundingBox().inflate(40), e -> true).isEmpty(), "So do the chickens");
			Peek.click(host(s), "powers:p:" + friend(s, "Friend2").getStringUUID() + ":do:Scares:jumpscare:");
			Peek.click(host(s), "close");
			// Simulated friends don't move, so their effects never wear off by themselves.
			friend(s, "Friend2").removeAllEffects();
		});
		// 2.4: slow-burn pranks stay on until they're turned off, and turning them off puts everything back.
		for (String sneaky : List.of("sticky", "arms", "heavy", "swap", "lag", "cloud", "phantom")) owner(server, "sneaky", "Friend3", sneaky);
		owner(server, "sneaky", null, "hiccups");
		context.waitTicks(25);
		server.runOnServer(s -> {
			ServerPlayer c = friend(s, "Friend3");
			check(c.getAttributeValue(Attributes.MOVEMENT_SPEED) < host(s).getAttributeValue(Attributes.MOVEMENT_SPEED) && c.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE) < host(s).getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE), "Sticky shoes and short arms are on");
			check(Peek.sneaky("Friend3").containsAll(List.of("swap", "lag", "cloud")) && Peek.sneaky("Friend1").contains("hiccups") && !Peek.sneaky(host(s).getPlainTextName()).contains("hiccups"), "Slow burn for everyone leaves the owner alone");
			Matchpoint.game().onAction(friend(s, "Friend1"), "owner", power(s, "sneaky", "Friend2", "swap"));
			check(!Peek.sneaky("Friend2").contains("swap"), "Friends can't turn slow burn on either");
		});
		owner(server, "sneaky", "Friend3", "sticky");
		server.runOnServer(s -> check(!Peek.sneaky("Friend3").contains("sticky") && friend(s, "Friend3").getAttributeValue(Attributes.MOVEMENT_SPEED) == host(s).getAttributeValue(Attributes.MOVEMENT_SPEED), "Clicking again turns one off"));
		// 2.5: a message for one player, and sounds off for yourself.
		owner(server, "tell", "Friend2", "Nice shot!");
		server.runOnServer(s -> {
			Matchpoint.game().toggleQuiet(friend(s, "Friend2"));
			check(dev.matchpoint.Game.QUIET.contains(friend(s, "Friend2").getUUID()), "/quiet turns the sounds off for one player");
			Matchpoint.game().toggleQuiet(friend(s, "Friend2"));
			check(!dev.matchpoint.Game.QUIET.contains(friend(s, "Friend2").getUUID()), "And on again");
		});
		// 2.6: the last power once more, and a page that's just for you.
		server.runOnServer(s -> friend(s, "Friend2").setHealth(4));
		owner(server, "heal", "Friend2", null);
		server.runOnServer(s -> friend(s, "Friend2").setHealth(4));
		owner(server, "again", null, null);
		server.runOnServer(s -> {
			ServerPlayer b = friend(s, "Friend2");
			check(b.getHealth() == b.getMaxHealth(), "Again does the last power once more");
			b.setHealth(4);
			Matchpoint.game().onAction(friend(s, "Friend1"), "owner", "{\"do\":\"again\"}");
			check(b.getHealth() == 4, "Friends can't use Again");
			b.setHealth(b.getMaxHealth());
			var click = new net.minecraft.nbt.CompoundTag();
			click.putString("to", "me:quiet");
			b.connection.handleCustomClickAction(new net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket(dev.matchpoint.Menus.CLICK, java.util.Optional.of(click)));
			check(dev.matchpoint.Game.QUIET.contains(b.getUUID()), "The You page turns sounds off, also for friends without the mod");
			b.connection.handleCustomClickAction(new net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket(dev.matchpoint.Menus.CLICK, java.util.Optional.of(click)));
			check(!dev.matchpoint.Game.QUIET.contains(b.getUUID()), "And on again");
			check(Matchpoint.game().watchNext(b) != null, "Only someone who is watching can switch to the next player");
			check(Matchpoint.game().shareSpot(b) != null, "Sharing where you are needs a team");
			check(Matchpoint.game().watchList(b) != null, "There's nobody to watch outside a fight");
			Matchpoint.game().help(b);
			Matchpoint.game().tellHow(b);
			Matchpoint.game().tellRound(b);
			Matchpoint.game().tellRecords(b);
			check(Matchpoint.game().chatToTeam(b, "hello") == false, "Chat goes to everyone outside a team game");
		});
		owner(server, "undoall", null, null);
		server.runOnServer(s -> {
			for (String name : List.of("Friend1", "Friend2", "Friend3")) check(Peek.sneaky(name).isEmpty(), "Undo all my powers turns off every prank on " + name);
			check(friend(s, "Friend3").getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE) == host(s).getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE), "And puts everything back");
		});
		// Nobody but the owner gets any power, also friends with the mod, by any way in.
		server.runOnServer(s -> {
			ServerPlayer a = friend(s, "Friend1"), b = friend(s, "Friend2");
			Matchpoint.game().onAction(a, "owner", power(s, "troll", "Friend2", "pumpkin"));
			Matchpoint.game().onAction(a, "owner", power(s, "boost", "Friend2", "strength"));
			Matchpoint.game().onAction(a, "owner", power(s, "speed", null, "fast"));
			Matchpoint.game().onAction(a, "owner", power(s, "freeze", "Friend2", null));
			Matchpoint.game().onAction(a, "replay", "");
			Peek.click(a, "powers:p:" + b.getStringUUID() + ":do:Mess with them:pumpkin:");
			Peek.click(a, "powers:all:do:Everyone, you too:boost:strength");
			Peek.click(a, "replay:watch");
			check(!b.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).is(Items.CARVED_PUMPKIN) && !b.hasEffect(MobEffects.STRENGTH) && !a.hasEffect(MobEffects.STRENGTH), "Friends can't troll or boost anyone");
			check(s.tickRateManager().tickrate() == 20 && b.getAttributeValue(Attributes.MOVEMENT_SPEED) > 0 && !Matchpoint.game().replaying(), "Or change the game speed, freeze anyone or start a replay");
			Matchpoint.game().onAction(a, "friendcontrol", "stop");
			Matchpoint.game().onAction(a, "friendstart", "");
			check(true, "Panel buttons from friends who may not use them do nothing");
		});

		Settings settings = withLoadouts(server);
		settings.lives = 2;
		settings.safeSeconds = 0;
		fight(context, server, settings);
		server.runOnServer(s -> {
			check(Matchpoint.game().bet(friend(s, "Friend2"), "Friend3") == null, "Anyone can bet on who wins early in the fight");
			check(Matchpoint.game().bet(friend(s, "Friend2"), "Nobody") != null, "But only on someone who plays");
		});
		owner(server, "protect", "Friend1", null);
		server.runOnServer(s -> {
			ServerPlayer a = friend(s, "Friend1");
			check(!a.hurtServer(a.level(), a.damageSources().playerAttack(host(s)), 5), "Protected players can't be hurt");
		});
		owner(server, "protect", "Friend1", null);
		owner(server, "life", "Friend1", null);
		owner(server, "empty", "Friend1", null);
		server.runOnServer(s -> check(Peek.lives("Friend1") == 3 && friend(s, "Friend1").getInventory().isEmpty(), "Extra life and empty items work"));
		owner(server, "out", "Friend1", null);
		context.waitTicks(3);
		server.runOnServer(s -> check(!Peek.plays("Friend1") && friend(s, "Friend1").gameMode() == GameType.SPECTATOR && Matchpoint.game().phase() == Phase.FIGHT, "Take out works"));
		context.runOnClient(c -> c.gui.setScreen(new MatchpointScreen(null)));
		context.waitTicks(3);
		click(context, "Owner");
		context.waitTicks(25);
		check(shows(context, "Everyone at once..."), "The Owner page lists everyone, one line each");
		context.takeScreenshot("owner-players");
		context.runOnClient(c -> Saving.openPlayer("Friend1"));
		context.waitTicks(25);
		check(shows(context, "Add to round") && !shows(context, "Remove from round"), "A player's page only offers what makes sense now");
		context.takeScreenshot("owner-powers");
		// The page is long now, so all the way down to This round.
		context.getInput().setCursorPos(420, 300);
		context.getInput().scroll(-60);
		context.waitTicks(3);
		context.takeScreenshot("owner-powers-2");
		click(context, "Add to round");
		context.waitTicks(30);
		check(shows(context, "Remove from round"), "The page follows along");
		context.runOnClient(c -> Saving.openEveryone());
		context.waitTicks(10);
		check(shows(context, "Bring all") && shows(context, "Heal all"), "Everyone at once has its own page");
		check(context.computeOnClient(c -> Saving.forgottenPowers()).isEmpty(), "Every power for everyone has its place in the panel " + context.computeOnClient(c -> Saving.forgottenPowers()));
		context.takeScreenshot("owner-everyone");
		click(context, "The fight");
		context.waitTicks(3);
		check(shows(context, "Supply drop") && shows(context, "Meteor shower"), "What only works in a fight has a page of its own");
		context.takeScreenshot("owner-fight");
		click(context, "Pranks");
		context.waitTicks(3);
		context.takeScreenshot("owner-pranks");
		check(shows(context, "Item swap: Off"), "All the pranks are together");
		click(context, "Say and give");
		context.waitTicks(3);
		context.takeScreenshot("owner-say");
		click(context, "Friend2");
		context.waitTicks(10);
		check(shows(context, "What I hold") && context.computeOnClient(c -> Saving.forgottenPowers()).isEmpty(), "One click goes from one player to the next, on the same page " + context.computeOnClient(c -> Saving.forgottenPowers()));
		click(context, "Pranks");
		context.waitTicks(3);
		click(context, "Item swap: Off");
		context.waitTicks(10);
		check(shows(context, "Item swap: On") && Peek.sneaky("Friend2").contains("swap"), "A click turns one on, and the page shows it");
		click(context, "Item swap: On");
		context.waitTicks(10);
		click(context, "The world");
		context.waitTicks(10);
		check(shows(context, "Speed: Normal") && context.computeOnClient(c -> Saving.forgottenPowers()).isEmpty(), "The world has its own page too");
		context.takeScreenshot("owner-world");
		server.runOnServer(s -> check(Peek.plays("Friend1") && has(s, "Friend1", Items.DIAMOND_SWORD) && friend(s, "Friend1").gameMode() == GameType.SURVIVAL, "Put in gives them gear again"));
		context.runOnClient(c -> c.gui.setScreen(null));
		owner(server, "wave", null, null);
		owner(server, "supplies", null, null);
		owner(server, "swap", null, null);
		context.waitTicks(5);
		check(server.computeOnServer(s -> monsters(s).size()) >= 4, "Monsters on request");
		owner(server, "sudden", null, null);
		context.waitTicks(30);
		server.runOnServer(s -> check(friend(s, "Friend1").hasEffect(MobEffects.GLOWING), "Sudden death on request"));
		slay(server, "Friend1", "Friend2");
		owner(server, "finish", null, null);
		waitFor(server, Phase.ENDED, 20);
		server.runOnServer(s -> {
			check(Matchpoint.game().rematch(friend(s, "Friend1")) == null && Matchpoint.game().phase() == Phase.ENDED, "One vote isn't enough for a rematch");
			check(Matchpoint.game().rematch(friend(s, "Friend1")) != null, "Voting twice doesn't count twice");
			Matchpoint.game().rematch(host(s));
			Matchpoint.game().rematch(friend(s, "Friend2"));
			check(Matchpoint.game().phase() == Phase.ENDED, "Still waiting for the last one");
			Matchpoint.game().rematch(friend(s, "Friend3"));
			check(Matchpoint.game().phase() != Phase.ENDED, "Once everyone wants it, the rematch starts");
		});
		server.waitFor(s -> Matchpoint.game().phase().running(), 1200);
		action(server, "stop", null);
		reset(server);
		owner(server, "kick", "Friend3", null);
		context.waitTicks(5);
		server.runOnServer(s -> {
			boolean told = false;
			for (Object packet; (packet = CHANNELS.get("Friend3").readOutbound()) != null; ) told |= packet instanceof net.minecraft.network.protocol.common.ClientboundDisconnectPacket;
			check(told, "Kick works");
			ServerPlayer gone = friend(s, "Friend3");
			if (gone != null) s.getPlayerList().remove(gone);
			join(s, "Friend3");
		});
	}

	private static List<Mob> monsters(MinecraftServer s) {
		List<Mob> mobs = new ArrayList<>();
		s.overworld().getAllEntities().forEach(e -> {
			if (e instanceof Mob mob && e instanceof net.minecraft.world.entity.monster.Enemy && mob.isAlive() && !mob.getType().equals(EntityTypes.SLIME)) mobs.add(mob);
		});
		return mobs;
	}

	// Goals

	private static void flag(ClientGameTestContext context, TestServerContext server) {
		Settings settings = withLoadouts(server);
		settings.goal = Settings.Goal.FLAG;
		settings.flagTarget = 1;
		settings.starterGear = Settings.StarterGear.IRON;
		settings.safeSeconds = 0;
		fight(context, server, settings);
		int team = Peek.team("Friend1"), other = 1 - team;
		String enemy = EVERYONE.stream().filter(n -> Peek.team(n) == other).findFirst().orElseThrow();
		Vec3 theirs = server.computeOnServer(s -> Peek.home(other)), ours = server.computeOnServer(s -> Peek.home(team));
		moveTo(server, "Friend1", theirs);
		context.waitTicks(5);
		server.runOnServer(s -> {
			ItemStack hat = friend(s, "Friend1").getInventory().getItem(39);
			check(hat.getHoverName().getString().endsWith(" flag"), "Walking into a flag picks it up: " + hat);
			check(s.overworld().getBlockState(BlockPos.containing(theirs)).isAir(), "It's gone from its base");
		});
		// Nobody of theirs stands close enough to take it back at once.
		for (String n : EVERYONE) if (Peek.team(n) == other) moveTo(server, n, theirs.add(0, 0, 6));
		slay(server, "Friend1", enemy);
		context.waitTicks(5);
		server.runOnServer(s -> check(s.overworld().getBlockState(BlockPos.containing(theirs)).isAir(), "The flag lies where its carrier died"));
		context.takeScreenshot("flag-dropped");
		moveTo(server, enemy, theirs.add(0, 0, 0.5));
		context.waitTicks(5);
		server.runOnServer(s -> check(!s.overworld().getBlockState(BlockPos.containing(theirs)).isAir(), "Its own team brings it home by touching it"));
		moveTo(server, enemy, theirs.add(0, 0, 6));
		respawn(server, context, "Friend1");
		server.runOnServer(s -> check(friend(s, "Friend1").getInventory().getItem(39).is(Items.IRON_HELMET), "And the helmet comes back"));
		context.takeScreenshot("flag");
		moveTo(server, "Friend1", theirs);
		context.waitTicks(5);
		moveTo(server, "Friend1", ours);
		waitFor(server, Phase.ENDED, 20);
		context.waitTicks(5);
		context.takeScreenshot("flag-won");
		reset(server);
	}

	private static void kings(ClientGameTestContext context, TestServerContext server) {
		Settings settings = withLoadouts(server);
		settings.goal = Settings.Goal.KINGS;
		settings.kingHearts = 15;
		settings.safeSeconds = 0;
		fight(context, server, settings);
		int team = 1 - Peek.team("Player0");
		String king = EVERYONE.stream().filter(n -> Peek.team(n) == team && Peek.king(n)).findFirst().orElseThrow();
		String mate = EVERYONE.stream().filter(n -> Peek.team(n) == team && !Peek.king(n)).findFirst().orElseThrow();
		server.runOnServer(s -> check(friend(s, king).getMaxHealth() == 50, "The king has more health"));
		context.takeScreenshot("kings");
		slay(server, mate, "Player0");
		respawn(server, context, mate);
		server.runOnServer(s -> check(friend(s, mate).gameMode() == GameType.SURVIVAL, "You come back while your king lives"));
		slay(server, king, "Player0");
		context.waitTicks(3);
		server.runOnServer(s -> check(Matchpoint.game().phase() == Phase.FIGHT && !Peek.plays(king), "The rest of the team fights on without a king"));
		slay(server, mate, "Player0");
		waitFor(server, Phase.ENDED, 20);
		context.waitTicks(5);
		context.takeScreenshot("kings-won");
		reset(server);
	}

	private static void siege(ClientGameTestContext context, TestServerContext server) {
		Settings settings = withLoadouts(server);
		settings.goal = Settings.Goal.SIEGE;
		settings.siegeWaves = 2;
		settings.siegeBreak = 5;
		settings.waveSize = 3;
		settings.waveGrowth = 2;
		// The monsters are the goal, so these don't matter.
		settings.hostileMobs = false;
		settings.maxMobs = 0;
		settings.map = ArenaMap.COLOSSEUM;
		settings.mapSize = Settings.MapSize.SMALL;
		fight(context, server, settings);
		for (int wave = 1; wave <= 2; wave++) {
			int size = wave == 1 ? 3 : 5;
			server.waitFor(s -> monsters(s).size() == size, 200);
			check(true, "Wave " + wave + " has " + size + " monsters");
			context.waitTicks(10);
			if (wave == 2) context.takeScreenshot("siege");
			if (wave == 1) {
				// As if they got lost on a roof.
				server.runOnServer(s -> monsters(s).forEach(m -> {
					m.setNoAi(true);
					m.setNoGravity(true);
					m.teleportTo(m.getX(), m.getY() + 40, m.getZ());
				}));
				context.waitTicks(200);
				String half = server.computeOnServer(s -> Peek.lostMonsters());
				context.waitTicks(240);
				server.runOnServer(s -> check(monsters(s).size() == size && monsters(s).stream().allMatch(m -> m.getY() < Peek.center().getY() + 8), "Monsters nobody can find come to the players: " + Peek.lostMonsters() + ", before that " + half));
			}
			server.runOnServer(s -> monsters(s).forEach(m -> m.hurtServer(s.overworld(), m.damageSources().playerAttack(friend(s, "Friend1")), 1000)));
		}
		waitFor(server, Phase.ENDED, 60);
		context.waitTicks(5);
		context.takeScreenshot("siege-won");
		reset(server);
	}

	private static void gems(ClientGameTestContext context, TestServerContext server) {
		Settings settings = withLoadouts(server);
		settings.goal = Settings.Goal.GEMS;
		settings.gemTarget = 5;
		settings.gemSeconds = 1;
		settings.safeSeconds = 0;
		fight(context, server, settings);
		server.runOnServer(s -> friend(s, "Friend1").getInventory().add(new ItemStack(Items.EMERALD, 30)));
		collect(server, 3);
		context.takeScreenshot("gems");
		server.runOnServer(s -> check(Matchpoint.game().phase() == Phase.FIGHT, "Emeralds from somewhere else don't count"));
		slay(server, "Friend1", "Friend2");
		// The score is counted every 5 ticks.
		context.waitTicks(8);
		server.runOnServer(s -> check(lying(s).stream().mapToInt(e -> e.getItem().getCount()).sum() >= 3 && Peek.held("Friend1") == 0, "Whoever dies drops them"));
		respawn(server, context, "Friend1");
		collect(server, 5);
		waitFor(server, Phase.ENDED, 20);
		context.waitTicks(5);
		context.takeScreenshot("gems-won");
		reset(server);
	}

	private static List<ItemEntity> lying(MinecraftServer s) {
		return new ArrayList<>(s.overworld().getEntities(EntityTypes.ITEM, e -> e.isAlive() && e.getItem().is(Items.EMERALD) && !e.getItem().getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA, CustomData.EMPTY).isEmpty()));
	}

	/** Simulated friends don't walk over items by themselves. */
	private static void collect(TestServerContext server, int count) {
		server.waitFor(s -> {
			if (Matchpoint.game().phase() == Phase.ENDED) return true;
			if (Peek.held("Friend1") < count) lying(s).stream().findFirst().ifPresent(e -> e.playerTouch(friend(s, "Friend1")));
			return Peek.held("Friend1") >= count;
		}, 600);
	}

	private static void assassins(ClientGameTestContext context, TestServerContext server) {
		Settings settings = withLoadouts(server);
		settings.goal = Settings.Goal.ASSASSINS;
		settings.assassinTarget = 2;
		settings.safeSeconds = 0;
		fight(context, server, settings);
		context.waitTicks(25);
		context.takeScreenshot("assassins");
		String target = server.computeOnServer(s -> Peek.target("Friend1"));
		String wrong = List.of("Friend2", "Friend3").stream().filter(n -> !n.equals(target)).findFirst().orElseThrow();
		slay(server, wrong, "Friend1");
		respawn(server, context, wrong);
		check(Peek.held("Friend1") == 0, "Killing the wrong one doesn't count");
		for (int i = 1; i <= 2; i++) {
			String next = server.computeOnServer(s -> Peek.target("Friend1"));
			slay(server, next, "Friend1");
			if (i == 2) break;
			check(Peek.held("Friend1") == 1 && !Peek.target("Friend1").equals(next), "The right one does, and then you get another");
			respawn(server, context, next);
			context.waitTicks(5);
		}
		waitFor(server, Phase.ENDED, 20);
		reset(server);
	}

	private static String holder(MinecraftServer s) {
		return EVERYONE.stream().filter(n -> has(s, n, Items.BAKED_POTATO)).findFirst().orElse("");
	}

	private static void potato(ClientGameTestContext context, TestServerContext server) {
		Settings settings = new Settings();
		settings.goal = Settings.Goal.HOT_POTATO;
		settings.fuseSeconds = 5;
		settings.graceSeconds = 0;
		fight(context, server, settings);
		context.waitTicks(15);
		String first = server.computeOnServer(HostTest::holder);
		String next = first.equals("Friend1") ? "Friend2" : "Friend1";
		server.runOnServer(s -> {
			ServerPlayer victim = friend(s, next);
			float health = victim.getHealth();
			victim.hurtServer(victim.level(), victim.damageSources().playerAttack(friend(s, first)), 5);
			check(holder(s).equals(next) && !has(s, first, Items.TNT), "Hitting someone passes the potato on");
			check(victim.getHealth() == health, "Without hurting them");
		});
		context.waitTicks(10);
		context.takeScreenshot("potato");
		server.waitFor(s -> !Peek.plays(next), 120);
		check(true, "Whoever holds it when time runs out is out");
		waitFor(server, Phase.ENDED, 400);
		server.runOnServer(s -> check(holder(s).isEmpty(), "No potatoes are left behind"));
		reset(server);
	}

	// Twists

	private static void hit(MinecraftServer s, String victim, String by, float damage) {
		ServerPlayer player = friend(s, victim);
		player.setInvulnerableTime(0);
		player.damageCooldownTime = 0;
		player.hurtServer(player.level(), player.damageSources().playerAttack(friend(s, by)), damage);
	}

	private static void stacked(ClientGameTestContext context, TestServerContext server) {
		Settings settings = withLoadouts(server);
		settings.safeSeconds = 0;
		settings.lives = 5;
		settings.twists.addAll(List.of(Twist.GIANT, Twist.SPEED, Twist.FIRE, Twist.FROST, Twist.MIRROR, Twist.SLIPPERY, Twist.BOUNCY));
		settings.twistPower.put(Twist.GIANT, 300);
		settings.twistPower.put(Twist.MIRROR, 100);
		fight(context, server, settings);
		server.runOnServer(s -> {
			ServerPlayer a = friend(s, "Friend1"), b = friend(s, "Friend2");
			check(a.getScale() == 3 && a.getAttributeValue(Attributes.MOVEMENT_SPEED) > 0.15 && a.getAttributeValue(Attributes.FRICTION_MODIFIER) < 0.5 && a.getAttributeValue(Attributes.BOUNCINESS) > 0.5, "Several twists work at the same time, as strong as you like");
			hit(s, "Friend2", "Friend1", 4);
			check(b.isOnFire() && b.hasEffect(MobEffects.SLOWNESS), "Fire fists and frostbite work together");
			check(a.getHealth() == 16, "Mirror hurts you as much: " + a.getHealth());
		});
		context.takeScreenshot("many-twists");
		reset(server);

		settings = withLoadouts(server);
		settings.twists.addAll(List.of(Twist.LEAD, Twist.RAGE, Twist.GROUNDED));
		settings.randomTwists = 3;
		fight(context, server, settings);
		List<Twist> on = server.computeOnServer(s -> Peek.twists());
		check(on.size() == 6 && on.containsAll(settings.twists) && !on.contains(Twist.MOON), "Surprise twists come on top " + on);
		server.runOnServer(s -> {
			check(friend(s, "Friend1").getAttributeValue(Attributes.JUMP_STRENGTH) == 0 && friend(s, "Friend1").getAttributeValue(Attributes.GRAVITY) > 0.1, "No jumping and lead boots work");
		});
		reset(server);

		settings = withLoadouts(server);
		settings.twists.add(Twist.SNOWBALL);
		fight(context, server, settings);
		float size = server.computeOnServer(s -> friend(s, "Friend1").getScale());
		slay(server, "Friend2", "Friend1");
		context.waitTicks(3);
		server.runOnServer(s -> check(friend(s, "Friend1").getScale() > size * 1.1f, "A kill makes you grow: " + friend(s, "Friend1").getScale()));
		reset(server);
	}

	private static void falling(ClientGameTestContext context, TestServerContext server) {
		Settings settings = withLoadouts(server);
		settings.twists.addAll(List.of(Twist.ARROW_RAIN, Twist.ANVILS, Twist.STORM));
		for (Twist twist : settings.twists) settings.twistPower.put(twist, 1);
		settings.lives = 50;
		fight(context, server, settings);
		server.waitFor(s -> !s.overworld().getEntities(EntityTypes.ARROW, e -> true).isEmpty(), 60);
		server.waitFor(s -> !s.overworld().getEntities(EntityTypes.FALLING_BLOCK, e -> true).isEmpty(), 60);
		server.waitFor(s -> !s.overworld().getEntities(EntityTypes.LIGHTNING_BOLT, e -> true).isEmpty(), 60);
		context.waitTicks(20);
		context.takeScreenshot("falling-things");
		check(true, "Arrows, anvils and lightning come down");
		context.waitTicks(60);
		reset(server);
	}

	private static void clock(ClientGameTestContext context, TestServerContext server) {
		Settings settings = withLoadouts(server);
		settings.twists.addAll(List.of(Twist.REGEN, Twist.FLOATY));
		settings.twistPower.put(Twist.REGEN, 1);
		settings.twistPower.put(Twist.FLOATY, 5);
		settings.naturalRegen = false;
		fight(context, server, settings);
		server.runOnServer(s -> friend(s, "Friend1").setHealth(5));
		server.waitFor(s -> friend(s, "Friend1").getHealth() >= 9, 60);
		check(true, "Fast healing works");
		server.waitFor(s -> friend(s, "Friend1").hasEffect(MobEffects.LEVITATION), 120);
		check(true, "Everyone floats up");
		reset(server);
		settings = withLoadouts(server);
		settings.twists.add(Twist.ROULETTE);
		settings.twistPower.put(Twist.ROULETTE, 5);
		fight(context, server, settings);
		server.waitFor(s -> EVERYONE.stream().anyMatch(n -> !friend(s, n).getActiveEffects().isEmpty()), 130);
		check(true, "Potion roulette works");
		reset(server);
	}

	// Rewards

	private static void rewards(ClientGameTestContext context, TestServerContext server) {
		Settings settings = withLoadouts(server);
		settings.goal = Settings.Goal.MOST_KILLS;
		settings.safeSeconds = 0;
		settings.healing = Settings.Healing.FULL;
		settings.killItem = Settings.KillItem.PICKED;
		settings.killItems = new ArrayList<>(List.of(Peek.item("ender_pearl", 2), Peek.item("arrow", 30)));
		settings.killEvery = 2;
		settings.killEffect = Settings.KillEffect.STRENGTH;
		settings.killEffectLevel = 3;
		settings.bounty = true;
		settings.bountyStreak = 2;
		settings.bountyItems = new ArrayList<>(List.of(Peek.item("diamond", 5)));
		settings.bountyGrows = true;
		settings.starterGear = Settings.StarterGear.CUSTOM;
		settings.starterItems = new ArrayList<>(List.of(Peek.item("turtle_helmet", 1), Peek.item("cooked_beef", 64)));
		settings.useHandicaps = true;
		settings.useDamageHandicaps = true;
		server.runOnServer(s -> {
			settings.handicaps.put(friend(s, "Friend1").getStringUUID(), -9);
			settings.handicaps.put(friend(s, "Friend3").getStringUUID(), 100);
			settings.damageHandicaps.put(friend(s, "Friend1").getStringUUID(), 500);
		});
		fight(context, server, settings);
		server.runOnServer(s -> {
			check(friend(s, "Friend1").getMaxHealth() == 2 && friend(s, "Friend3").getMaxHealth() == 220, "Handicaps go from almost nothing to a mountain of hearts");
			check(friend(s, "Friend1").getAttributeValue(Attributes.ATTACK_DAMAGE) > 5 * friend(s, "Friend2").getAttributeValue(Attributes.ATTACK_DAMAGE), "And some hit harder");
			check(friend(s, "Friend1").getInventory().getItem(39).is(Items.TURTLE_HELMET) && count(s, "Friend1", Items.COOKED_BEEF) >= 64, "Starter gear can be anything");
		});
		context.takeScreenshot("many-hearts");
		slay(server, "Friend3", "Friend2");
		server.runOnServer(s -> check(friend(s, "Friend2").getHealth() < 20 && !has(s, "Friend2", Items.ENDER_PEARL), "Rewards can wait for every second kill"));
		respawn(server, context, "Friend3");
		slay(server, "Friend1", "Friend2");
		server.runOnServer(s -> check(friend(s, "Friend2").getHealth() == 20 && count(s, "Friend2", Items.ENDER_PEARL) == 2 && count(s, "Friend2", Items.ARROW) == 30 && friend(s, "Friend2").getEffect(MobEffects.STRENGTH).getAmplifier() == 2, "A kill heals to full, gives your items and a boost"));
		respawn(server, context, "Friend1");
		slay(server, "Friend1", "Friend2");
		respawn(server, context, "Friend1");
		slay(server, "Friend2", "Friend3");
		server.runOnServer(s -> check(count(s, "Friend3", Items.DIAMOND) == 10, "Bounties pay what you chose, and more for longer streaks: " + count(s, "Friend3", Items.DIAMOND)));
		respawn(server, context, "Friend2");
		reset(server);
	}

	private static void underdog(ClientGameTestContext context, TestServerContext server) {
		Settings settings = withLoadouts(server);
		settings.matchMode = Settings.MatchMode.ROUNDS;
		settings.matchTarget = 3;
		settings.breakSeconds = 3;
		settings.underdog = true;
		settings.underdogHelp = Settings.Underdog.SPEED;
		fight(context, server, settings);
		double normal = server.computeOnServer(s -> friend(s, "Friend1").getAttributeValue(Attributes.MOVEMENT_SPEED));
		for (String name : List.of("Player0", "Friend1", "Friend2")) slay(server, name, "Friend3");
		waitFor(server, Phase.ENDED, 20);
		waitFor(server, Phase.FIGHT, 600);
		context.waitTicks(3);
		server.runOnServer(s -> check(friend(s, "Friend1").getAttributeValue(Attributes.MOVEMENT_SPEED) > normal && friend(s, "Friend3").getAttributeValue(Attributes.MOVEMENT_SPEED) == normal && friend(s, "Friend1").getMaxHealth() == 20, "Help for whoever is behind can be speed instead of hearts: " + normal + EVERYONE.stream().map(n -> " " + n + " " + friend(s, n).getAttributeValue(Attributes.MOVEMENT_SPEED) + " " + friend(s, n).getAttribute(Attributes.MOVEMENT_SPEED).getModifiers()).toList()));
		reset(server);
	}

	private static void lateJoin(ClientGameTestContext context, TestServerContext server) {
		Settings settings = withLoadouts(server);
		settings.goal = Settings.Goal.MOST_KILLS;
		settings.lateJoin = true;
		fight(context, server, settings);
		server.runOnServer(s -> join(s, "Friend4"));
		context.waitTicks(10);
		server.runOnServer(s -> check(Peek.plays("Friend4") && friend(s, "Friend4").gameMode() == GameType.SURVIVAL && has(s, "Friend4", Items.DIAMOND_SWORD), "Whoever joins late can play along"));
		reset(server);
		server.runOnServer(s -> s.getPlayerList().remove(friend(s, "Friend4")));
	}
}
