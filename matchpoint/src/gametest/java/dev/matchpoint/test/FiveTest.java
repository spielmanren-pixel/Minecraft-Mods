package dev.matchpoint.test;

import static dev.matchpoint.test.ModesTest.reset;
import static dev.matchpoint.test.TestWorld.action;
import static dev.matchpoint.test.TestWorld.check;
import static dev.matchpoint.test.TestWorld.friend;
import static dev.matchpoint.test.TestWorld.host;
import static dev.matchpoint.test.TestWorld.join;
import static dev.matchpoint.test.TestWorld.slay;
import static dev.matchpoint.test.TestWorld.until;
import static dev.matchpoint.test.TestWorld.waitFor;
import static dev.matchpoint.test.TestWorld.wanted;

import dev.matchpoint.ArenaMap;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Peek;
import dev.matchpoint.Phase;
import dev.matchpoint.Settings;
import dev.matchpoint.Twist;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** What came with 5.0: the last blow, the wardrobe, cards that go together, and the newer twists. */
public class FiveTest implements FabricClientGameTest {
	private static final List<String> FRIENDS = List.of("Friend1", "Friend2", "Friend3");

	@Override
	public void runTest(ClientGameTestContext context) {
		if (List.of("feel", "wardrobe", "pairs", "jokes", "newmenus").stream().noneMatch(TestWorld::wanted)) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			server.runOnServer(s -> FRIENDS.forEach(name -> join(s, name)));
			context.waitTicks(20);
			if (wanted("feel")) feel(context, server);
			if (wanted("wardrobe")) wardrobe(context, server);
			if (wanted("jokes")) jokes(context, server);
			if (wanted("newmenus")) menus(context, server);
			if (wanted("pairs")) {
				pairs(context, server);
				twists(context, server);
			}
			server.runOnServer(s -> {
				for (ServerPlayer p : s.getPlayerList().getPlayers()) for (var a : List.of(Attributes.SCALE, Attributes.MOVEMENT_SPEED, Attributes.MAX_HEALTH, Attributes.ATTACK_DAMAGE, Attributes.ATTACK_SPEED, Attributes.KNOCKBACK_RESISTANCE, Attributes.FALL_DAMAGE_MULTIPLIER, Attributes.SNEAKING_SPEED))
					check(p.getAttribute(a).getModifiers().stream().noneMatch(m -> m.id().getNamespace().equals("matchpoint")), p.getPlainTextName() + " is as before: " + a.getRegisteredName());
			});
		}
	}

	private static Settings fight() {
		Settings s = new Settings();
		s.gatherMode = Settings.GatherMode.KIT;
		s.map = ArenaMap.COLOSSEUM;
		s.mapSize = Settings.MapSize.SMALL;
		s.countdown = 1;
		s.graceSeconds = 0;
		s.safeSeconds = 0;
		s.lives = 1;
		return s;
	}

	private static void start(ClientGameTestContext context, TestServerContext server, Settings s) {
		action(server, "start", s);
		waitFor(server, Phase.FIGHT, 2400);
		context.waitTicks(5);
	}

	private static void hit(ServerPlayer by, ServerPlayer victim, float amount) {
		victim.setInvulnerableTime(0);
		victim.damageCooldownTime = 0;
		victim.hurtServer(victim.level(), victim.damageSources().playerAttack(by), amount);
	}

	private static void feel(ClientGameTestContext context, TestServerContext server) {
		start(context, server, fight());
		server.runOnServer(s -> {
			ServerPlayer a = friend(s, "Friend1"), b = friend(s, "Friend2");
			for (int i = 0; i < 4; i++) {
				b.setHealth(20);
				hit(a, b, 2);
			}
			check(Peek.combo("Friend1") == 4, "Four hits in a row: " + Peek.combo("Friend1"));
			hit(b, a, 2);
			check(Peek.combo("Friend1") == 0 && Peek.combo("Friend2") == 1, "Being hit ends it");
			Peek.streak("Friend1", 5);
			// Me: nearly dead, so the edges of the screen turn red.
			host(s).setHealth(3);
		});
		context.waitTicks(25);
		double[] seen = context.computeOnClient(c -> new double[] {c.level.getWorldBorder().getWarningBlocks(), c.level.getWorldBorder().getDistanceToBorder(c.player)});
		check(seen[0] > seen[1], "At three hearts the edges turn red: " + seen[0] + " of " + seen[1]);
		context.takeScreenshot("red-edges");
		server.runOnServer(s -> host(s).setHealth(20));
		context.waitTicks(25);
		double[] after = context.computeOnClient(c -> new double[] {c.level.getWorldBorder().getWarningBlocks(), c.level.getWorldBorder().getDistanceToBorder(c.player)});
		check(after[0] < after[1], "And with full health they don't: " + after[0] + " of " + after[1]);
		slay(server, "Friend2", "Friend1");
		slay(server, "Friend3", "Friend1");
		server.runOnServer(s -> check(!Peek.slowed() && s.tickRateManager().tickrate() == 20, "Nothing slows down while the round goes on"));
		String me = server.computeOnServer(s -> host(s).getPlainTextName());
		slay(server, me, "Friend1");
		until(server, s -> Matchpoint.game().phase() != Phase.FIGHT, 40);
		server.runOnServer(s -> check(Peek.slowed() && s.tickRateManager().tickrate() < 10, "The last blow is in slow motion: " + s.tickRateManager().tickrate()));
		context.takeScreenshot("slow-motion");
		until(server, s -> !Peek.slowed(), 60);
		server.runOnServer(s -> check(s.tickRateManager().tickrate() == 20, "And then everything goes on as before"));
		reset(server);
	}

	private static void wardrobe(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			check(Peek.wardrobePictures().isEmpty(), "Everything in the wardrobe has a picture: " + Peek.wardrobePictures());
			check(Peek.mayLook(host(s), "KILL", "Hearts") && !Peek.mayLook(host(s), "TRAIL", "Stars"), "Some looks come with a level");
			Friend friend = new Friend(s, "Friend1").look();
			Peek.wardrobe(friend(s, "Friend1"));
			check(friend.look().title().equals("Matchpoint: Wardrobe"), "The wardrobe opens without the mod too: " + friend.title());
			friend(s, "Friend1").closeContainer();
			Peek.wardrobe(host(s));
		});
		context.waitTicks(10);
		context.takeScreenshot("wardrobe");
		server.runOnServer(s -> host(s).closeContainer());
		context.waitTicks(5);
		// Everyone wins and dies in every way there is, one after another.
		for (String kill : server.computeOnServer(s -> Peek.looks("KILL"))) {
			server.runOnServer(s -> {
				Peek.look(host(s), "KILL", kill);
				Peek.show(host(s), "KILL", kill);
			});
			context.waitTicks(kill.equals("Rainbow") || kill.equals("Ghost") ? 12 : 5);
			if (List.of("Rainbow", "Ghost", "Gold", "Falling anvil").contains(kill)) context.takeScreenshot("kill-" + kill.toLowerCase().replace(' ', '-'));
		}
		for (String page : List.of("WIN", "DANCE")) for (String look : server.computeOnServer(s -> Peek.looks(page))) {
			server.runOnServer(s -> Peek.show(host(s), page, look));
			context.waitTicks(look.equals("Off") ? 1 : 30);
			if (!look.equals("Off")) context.takeScreenshot(page.toLowerCase() + "-" + look.toLowerCase().replace(' ', '-'));
		}
		context.waitTicks(190);
		server.runOnServer(s -> {
			int left = 0;
			for (var e : s.overworld().getAllEntities()) if (List.of("minecraft:mannequin", "minecraft:item_display", "minecraft:block_display", "minecraft:chicken").contains(e.typeHolder().getRegisteredName()) && e.distanceTo(host(s)) < 24 && !e.typeHolder().getRegisteredName().equals("minecraft:chicken")) left++;
			check(left == 0, "Nothing of a show stays behind: " + left);
			Peek.look(host(s), "TITLE", "the Brave");
			Peek.look(friend(s, "Friend1"), "TITLE", "the Brave");
			Peek.look(friend(s, "Friend1"), "DANCE", "Dancers");
		});
		Friend friend = server.computeOnServer(s -> new Friend(s, "Friend2").look());
		start(context, server, fight());
		String me = server.computeOnServer(s -> host(s).getPlainTextName());
		for (String name : List.of("Friend2", "Friend3", me)) slay(server, name, "Friend1");
		until(server, s -> Matchpoint.game().phase() != Phase.FIGHT, 60);
		context.waitTicks(20);
		context.takeScreenshot("winner-dances");
		server.runOnServer(s -> check(friend.look().chat.stream().anyMatch(l -> l.contains("Friend1 the Brave wins")), "Everyone reads the winner's title: " + friend.chat));
		reset(server);
	}

	private static void prank(TestServerContext server, String what, String player, String text) {
		server.runOnServer(s -> {
			com.google.gson.JsonObject json = new com.google.gson.JsonObject();
			json.addProperty("do", what);
			if (player != null) json.addProperty("player", friend(s, player).getStringUUID());
			if (text != null) json.addProperty("text", text);
			Matchpoint.game().onAction(host(s), "owner", json.toString());
		});
	}

	private static List<net.minecraft.world.entity.Entity> statues(net.minecraft.server.MinecraftServer s) {
		List<net.minecraft.world.entity.Entity> all = new java.util.ArrayList<>();
		for (var e : s.overworld().getAllEntities()) if (e.typeHolder().getRegisteredName().equals("minecraft:mannequin")) all.add(e);
		return all;
	}

	private static void type(TestServerContext server, String who, String command) {
		server.runOnServer(s -> s.getCommands().performPrefixedCommand(friend(s, who).createCommandSourceStack(), command));
	}

	/** The last games to play again, the spin that picks one, and the page with what's new. */
	private static void menus(ClientGameTestContext context, TestServerContext server) {
		Settings settings = new Settings();
		settings.friendsMenu = true;
		context.runOnClient(c -> dev.matchpoint.client.Saving.use(settings));
		context.waitTicks(30);
		Settings first = fight(), second = fight();
		first.friendsMenu = second.friendsMenu = true;
		first.lives = 4;
		second.goal = Settings.Goal.MOST_KILLS;
		for (Settings one : List.of(first, second, first)) {
			start(context, server, one);
			reset(server);
		}
		check(server.computeOnServer(s -> Peek.lately()).equals(List.of("Last one standing on Colosseum", "Most kills on Colosseum")), "The last games, the newest first and none of them twice: " + server.computeOnServer(s -> Peek.lately()));
		server.runOnServer(s -> {
			Friend one = new Friend(s, "Friend1").look();
			s.getCommands().performPrefixedCommand(friend(s, "Friend1").createCommandSourceStack(), "mp");
			one.look().click("My presets");
			one.click("Again: Last one standing");
			check(one.title().equals("Last one standing") && one.shows("Lives: 4") && Peek.menuSettings(friend(s, "Friend1")).lives == 4, "One click brings back everything about it: " + one.says());
			one.click("Back to all games");
			one.click("Again: Most kills");
			check(Peek.menuSettings(friend(s, "Friend1")).goal == Settings.Goal.MOST_KILLS, "Also the one before");
			one.click("Twists");
			one.click("From the sky");
			check(one.shows("Meteors") && one.shows("On now: 0"), "The twists have pages: " + one.says());
			one.click("Meteors");
			one.click("On now: 1");
			check(one.shows("Meteors"), "And one for those that are on");
			one.click("Meteors");
			one.click("Back");
			// What's new, and everywhere it brings you.
			for (String item : Peek.news()) {
				s.getCommands().performPrefixedCommand(friend(s, "Friend1").createCommandSourceStack(), "mp news");
				check(one.look().title().equals("What's new"), "What's new has a page: " + one.title());
				one.click(item);
				check(!one.title().equals("What's new"), item + " goes somewhere");
			}
		});
		context.runOnClient(c -> c.gui.setScreen(new dev.matchpoint.client.MatchpointScreen(null)));
		context.waitTicks(20);
		context.takeScreenshot("panel-lately");
		context.runOnClient(c -> c.gui.setScreen(null));
		type(server, "Friend1", "mp spin");
		context.waitTicks(30);
		context.takeScreenshot("spin");
		context.runOnClient(c -> check(c.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen x && x.getTitle().getString().equals("What's next?"), "Everyone sees it spin: " + c.gui.screen()));
		until(server, s -> Peek.spinStopped(), 300);
		context.waitTicks(4);
		context.takeScreenshot("spin-stopped");
		String luck = server.computeOnServer(s -> Peek.spinned());
		until(server, s -> Matchpoint.game().phase() != Phase.IDLE && Matchpoint.game().phase() != Phase.ENDED, 200);
		check(server.computeOnServer(s -> Peek.settings().goal.label).equals(luck), "And what it stops at starts by itself: " + luck);
		reset(server);
	}

	/** The newer pranks do what they say, and the bots go after whoever the owner picks. */
	private static void jokes(ClientGameTestContext context, TestServerContext server) {
		prank(server, "troll", "Friend1", "twin");
		context.waitTicks(4);
		double far = server.computeOnServer(s -> statues(s).isEmpty() ? -1.0 : statues(s).getFirst().distanceTo(friend(s, "Friend1")));
		context.waitTicks(30);
		double near = server.computeOnServer(s -> statues(s).isEmpty() ? -1.0 : statues(s).getFirst().distanceTo(friend(s, "Friend1")));
		check(far > 9 && near > 0 && near < far - 3, "The twin comes closer behind their back: " + far + " to " + near);
		server.runOnServer(s -> {
			// They turn around, so it stands still.
			ServerPlayer p = friend(s, "Friend1");
			Vec3 to = statues(s).getFirst().position().subtract(p.position());
			p.snapTo(p.getX(), p.getY(), p.getZ(), (float) Math.toDegrees(Math.atan2(-to.x, to.z)), 0);
		});
		context.waitTicks(3);
		double seen = server.computeOnServer(s -> (double) statues(s).getFirst().distanceTo(friend(s, "Friend1")));
		context.waitTicks(20);
		check(Math.abs(server.computeOnServer(s -> (double) statues(s).getFirst().distanceTo(friend(s, "Friend1"))) - seen) < 0.3, "It stands still while they look");
		server.runOnServer(s -> {
			ServerPlayer p = friend(s, "Friend1");
			p.snapTo(p.getX(), p.getY(), p.getZ(), p.getYRot() + 180, 0);
		});
		until(server, s -> statues(s).isEmpty(), 160);
		Friend other = server.computeOnServer(s -> new Friend(s, "Friend2").look());
		prank(server, "troll", "Friend1", "conga");
		prank(server, "troll", "Friend1", "boss");
		prank(server, "troll", "Friend1", "paparazzi");
		prank(server, "sneaky", "Friend1", "stink");
		for (int i = 0; i < 30; i++) {
			server.runOnServer(s -> {
				ServerPlayer p = friend(s, "Friend1");
				p.snapTo(p.getX() + 0.25, p.getY(), p.getZ(), -90, 0);
			});
			context.waitTicks(1);
		}
		context.takeScreenshot("conga");
		check(server.computeOnServer(s -> statues(s).size()) == 4, "Four of them in a line");
		server.runOnServer(s -> check(other.look().bars.containsValue("Friend1, the final boss"), "And a boss bar for everyone: " + other.bars));
		prank(server, "sneaky", "Friend1", "echo");
		server.runOnServer(s -> Matchpoint.game().mentions(friend(s, "Friend1"), "well hello there everyone"));
		context.waitTicks(70);
		server.runOnServer(s -> check(other.look().chat.contains("...hello there everyone") && other.chat.contains("...everyone"), "What they said comes back: " + other.chat));
		prank(server, "undoall", null, null);
		context.waitTicks(3);
		check(server.computeOnServer(s -> statues(s).isEmpty()), "Undo takes all of it away");
		server.runOnServer(s -> check(other.look().bars.isEmpty(), "The boss bar too: " + other.bars));
		Settings settings = fight();
		settings.lives = 9;
		settings.bots = 4;
		settings.botsMakeRoom = false;
		start(context, server, settings);
		server.runOnServer(s -> host(s).setHealth(20));
		prank(server, "sic", "Friend3", null);
		context.waitTicks(50);
		int after = server.computeOnServer(s -> Peek.after("Friend3"));
		check(after >= 3, "The bots go after whoever the owner picks: " + after + " of 4");
		context.takeScreenshot("get-them");
		reset(server);
	}

	private static void pairs(ClientGameTestContext context, TestServerContext server) {
		Settings settings = fight();
		settings.lives = 9;
		settings.starterGear = Settings.StarterGear.NONE;
		start(context, server, settings);
		server.runOnServer(s -> {
			ServerPlayer a = friend(s, "Friend1"), b = friend(s, "Friend2");
			// Fists that count twice as often would make this a matter of luck, so one at a time.
			Peek.giveCard("Friend1", "THICK");
			Peek.giveCard("Friend1", "HUGE");
			Peek.prepare(a);
			check(a.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) >= 1, "Thick skin and Huge: nothing pushes them");
			check(b.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) < 0.5, "Only whoever has both");
			Peek.giveCard("Friend2", "GRUDGE");
			b.setHealth(20);
			a.setHealth(20);
			hit(b, a, 4);
			check(Math.abs(a.getHealth() - 16) < 0.6, "Without a grudge a hit is a hit: " + a.getHealth());
		});
		slay(server, "Friend2", "Friend1");
		TestWorld.respawn(server);
		context.waitTicks(10);
		until(server, s -> friend(s, "Friend2").isAlive() && !friend(s, "Friend2").isSpectator(), 300);
		context.waitTicks(70);
		server.runOnServer(s -> {
			ServerPlayer a = friend(s, "Friend1"), b = friend(s, "Friend2"), c = friend(s, "Friend3");
			a.setHealth(20);
			hit(b, a, 4);
			check(a.getHealth() < 15.2, "With one it's 40% more against whoever got them: " + a.getHealth());
			Peek.giveCard("Friend3", "THUNDER");
			for (int i = 0; i < 6; i++) {
				b.setHealth(20);
				b.clearFire();
				hit(c, b, 1);
			}
			check(b.getHealth() < 17 && b.isOnFire(), "Every sixth hit is a lightning: " + b.getHealth());
			Peek.giveCard("Friend3", "THIEF");
			int had = Peek.cardsHeld("Friend1");
			a.setHealth(1);
			hit(c, a, 50);
			check(a.isDeadOrDying() && Peek.allHeld("Friend1") == had - 1 && Peek.allHeld("Friend3") == 3, "A thief takes one of their cards: " + Peek.allHeld("Friend1") + ", " + Peek.allHeld("Friend3"));
		});
		TestWorld.respawn(server);
		context.waitTicks(5);
		// Everything at once, to see that nothing breaks.
		server.runOnServer(s -> {
			for (String card : Peek.allCards()) if (!card.equals("WILD") && !card.equals("THIEF")) Peek.giveCard("Friend2", card);
			Peek.prepare(friend(s, "Friend2"));
		});
		for (int i = 0; i < 12; i++) {
			server.runOnServer(s -> {
				ServerPlayer b = friend(s, "Friend2"), c = friend(s, "Friend3");
				c.setHealth(20);
				b.setHealth(b.getMaxHealth());
				if (c.isAlive() && b.isAlive()) hit(b, c, 2);
				if (c.isAlive() && b.isAlive()) hit(c, b, 2);
			});
			context.waitTicks(4);
		}
		action(server, "stop", null);
		reset(server);
	}

	private static void twists(ClientGameTestContext context, TestServerContext server) {
		Settings settings = fight();
		settings.lives = 30;
		settings.starterGear = Settings.StarterGear.NONE;
		settings.twists.addAll(List.of(Twist.SHRINK, Twist.CHAIN, Twist.SWITCHEROO));
		start(context, server, settings);
		server.runOnServer(s -> {
			ServerPlayer a = friend(s, "Friend1"), b = friend(s, "Friend2"), c = friend(s, "Friend3");
			Vec3 middle = Vec3.atBottomCenterOf(Peek.center());
			host(s).teleportTo(middle.x + 14, middle.y, middle.z);
			a.teleportTo(middle.x, middle.y, middle.z);
			b.teleportTo(middle.x + 2, middle.y, middle.z);
			c.teleportTo(middle.x + 4, middle.y, middle.z);
			for (ServerPlayer p : List.of(a, b, c)) p.setHealth(20);
			hit(a, b, 6);
			check(b.getScale() < 1, "A hit makes them smaller: " + b.getScale());
			check(c.getHealth() < 20 && c.getHealth() >= 16.5, "And jumps to whoever is next to them: " + c.getHealth());
			b.teleportTo(middle.x + 12, middle.y, middle.z + 2);
			hit(a, b, 2);
			check(a.getX() > middle.x + 10 && b.getX() < middle.x + 2, "From far away they swap places: " + a.getX() + ", " + b.getX());
		});
		action(server, "stop", null);
		reset(server);

		settings = fight();
		settings.lives = 30;
		settings.starterGear = Settings.StarterGear.NONE;
		settings.twists.addAll(List.of(Twist.POTATO, Twist.HEARTS, Twist.DISARM));
		settings.twistPower.put(Twist.POTATO, 8);
		settings.twistPower.put(Twist.HEARTS, 10);
		settings.twistPower.put(Twist.DISARM, 2);
		start(context, server, settings);
		until(server, s -> s.getPlayerList().getPlayers().stream().anyMatch(p -> p.hasEffect(MobEffects.GLOWING)), 200);
		// Nobody can give it right back.
		context.waitTicks(14);
		server.runOnServer(s -> {
			ServerPlayer has = s.getPlayerList().getPlayers().stream().filter(p -> p.hasEffect(MobEffects.GLOWING)).findFirst().orElseThrow();
			ServerPlayer next = s.getPlayerList().getPlayers().stream().filter(p -> p != has).findFirst().orElseThrow();
			has.removeAllEffects();
			next.getInventory().setSelectedSlot(0);
			next.getInventory().setItem(0, new ItemStack(Items.DIAMOND_SWORD));
			for (int i = 0; i < 12 && next.getMainHandItem().is(Items.DIAMOND_SWORD); i++) {
				next.setHealth(20);
				hit(has, next, 1);
			}
			check(!next.getMainHandItem().is(Items.DIAMOND_SWORD) && next.getInventory().countItem(Items.DIAMOND_SWORD) == 1, "Disarmed, but the sword is still theirs");
			check(Peek.potato().equals(next.getPlainTextName()), "A hit passes the bomb on: " + Peek.potato());
		});
		until(server, s -> Peek.potato().isEmpty(), 200);
		check(true, "And it goes off");
		action(server, "stop", null);
		reset(server);

		// Up a wall, for real, with the keys of a real player.
		settings = fight();
		settings.lives = 30;
		settings.twists.add(Twist.CLIMB);
		start(context, server, settings);
		server.runOnServer(s -> {
			// Room to walk in, and a wall at the end of it.
			for (int z = -9; z <= 3; z++) for (int y = -1; y < 8; y++) for (int x = -2; x <= 2; x++) s.overworld().setBlock(Peek.center().offset(x, y, z), (z == 3 || y < 0 ? net.minecraft.world.level.block.Blocks.STONE : net.minecraft.world.level.block.Blocks.AIR).defaultBlockState(), 3);
			Vec3 middle = Vec3.atBottomCenterOf(Peek.center());
			host(s).teleportTo(s.overworld(), middle.x, middle.y, middle.z + 1, java.util.Set.of(), 0, 0, true);
		});
		context.waitTicks(20);
		// The game knows how fast a real player goes, so a gust or a jump doesn't stop them in the middle of a run.
		context.getInput().holdKey(o -> o.keyDown);
		context.waitTicks(12);
		server.runOnServer(s -> check(Peek.speed(host(s)) > 0.1, "Walking counts as walking: " + Peek.speed(host(s)) + ", and the server itself says " + host(s).getDeltaMovement()));
		context.getInput().releaseKey(o -> o.keyDown);
		context.waitTicks(12);
		server.runOnServer(s -> check(Peek.speed(host(s)) < 0.02, "and standing as standing: " + Peek.speed(host(s))));
		double low = server.computeOnServer(s -> host(s).getY());
		context.getInput().holdKeyFor(o -> o.keyUp, 60);
		double high = server.computeOnServer(s -> host(s).getY());
		String how = server.computeOnServer(s -> host(s).position() + " of " + Peek.center() + ", " + host(s).getLastClientInput() + ", " + host(s).gameMode.getGameModeForPlayer() + ", " + Peek.twists()) + context.computeOnClient(c -> ", " + c.gui.screen() + ", " + c.player.position() + " " + c.player.getYRot());
		check(high > low + 2, "Walking into a wall goes up it: " + low + " to " + high + ", " + how);
		context.takeScreenshot("climbing");
		action(server, "stop", null);
		reset(server);

		// Everything that can be in a lucky block, one after the other.
		settings = fight();
		settings.lives = 99;
		settings.respawnSeconds = 1;
		settings.twists.add(Twist.BLOCKS);
		start(context, server, settings);
		until(server, s -> Peek.luckyBlocks(friend(s, "Friend1")) == 1, 200);
		server.runOnServer(s -> {
			check(Peek.luckyBlocks(host(s)) == 1, "Everyone gets a lucky block");
			check(Peek.openLucky(friend(s, "Friend1")) && Peek.luckyBlocks(friend(s, "Friend1")) == 0, "A right-click opens it");
		});
		for (String luck : server.computeOnServer(s -> Peek.lucks())) {
			until(server, s -> s.getPlayerList().getPlayers().stream().allMatch(p -> p.isAlive() && !p.isSpectator()), 200);
			server.runOnServer(s -> {
				for (ServerPlayer p : s.getPlayerList().getPlayers()) p.setHealth(p.getMaxHealth());
				// Someone who's invisible already can't get the cloak, and the first block could have been that.
				friend(s, "Friend1").removeAllEffects();
				check(Peek.luck(friend(s, "Friend1"), luck), "Inside: " + luck);
			});
			context.waitTicks(3);
		}
		context.takeScreenshot("lucky");
		action(server, "stop", null);
		reset(server);

		// What plays when it gets close, and when it's over.
		settings = fight();
		settings.lives = 1;
		start(context, server, settings);
		context.waitTicks(20);
		slay(server, "Friend1", "Player0");
		context.waitTicks(10);
		server.runOnServer(s -> check(Peek.tune(host(s)).isEmpty(), "Nothing plays with three left"));
		slay(server, "Friend2", "Player0");
		context.waitTicks(10);
		server.runOnServer(s -> check(Peek.tune(host(s)).equals("SHOWDOWN") && Peek.tune(friend(s, "Friend1")).equals("SHOWDOWN"), "Everyone hears that it's between two: " + Peek.tune(host(s))));
		slay(server, "Friend3", "Player0");
		waitFor(server, dev.matchpoint.Phase.ENDED, 100);
		server.runOnServer(s -> check(Peek.tune(host(s)).equals("VICTORY") && Peek.tune(friend(s, "Friend3")).equals("DEFEAT"), "The winner hears another tune than the rest: " + Peek.tune(host(s)) + ", " + Peek.tune(friend(s, "Friend3"))));
		context.waitTicks(160);
		server.runOnServer(s -> check(Peek.tune(host(s)).isEmpty(), "And then it's quiet again"));
		action(server, "stop", null);
		reset(server);
	}
}
