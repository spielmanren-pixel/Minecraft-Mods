package io.github.somethingsoff.test;

import io.github.somethingsoff.Director;
import io.github.somethingsoff.Library;
import io.github.somethingsoff.Sched;
import io.github.somethingsoff.Settings;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.PauseScreen;

import java.util.List;
import java.util.function.Predicate;

import static io.github.somethingsoff.test.ClientTests.check;

/** Uses the menu with a mouse and keyboard, the way a person would. */
@SuppressWarnings("UnstableApiUsage")
final class MenuTest {
	private static final int ESCAPE = 41;
	private static final int ENTER = 40;

	private MenuTest() {
	}

	private static AbstractWidget find(ContainerEventHandler in, Predicate<String> words, int skip) {
		int[] left = {skip};
		return find(in, words, left);
	}

	private static AbstractWidget find(ContainerEventHandler in, Predicate<String> words, int[] skip) {
		for (GuiEventListener child : in.children()) {
			if (child instanceof AbstractWidget w && w.active && words.test(w.getMessage().getString()) && skip[0]-- == 0) {
				return w;
			}
			if (child instanceof ContainerEventHandler more) {
				AbstractWidget w = find(more, words, skip);
				if (w != null) {
					return w;
				}
			}
		}
		return null;
	}

	private static void click(ClientGameTestContext context, String words) {
		click(context, words, 0);
	}

	/** Clicks whatever button says this, scrolling to it if it's out of sight. */
	private static void click(ClientGameTestContext context, String words, int skip) {
		for (int tries = 0; tries < 60; tries++) {
			// Where it is, and which way to scroll to see it.
			double[] at = context.computeOnClient(mc -> {
				var screen = mc.gui.screen();
				AbstractWidget w = find(screen, t -> t.startsWith(words), skip);
				check(w != null, "No button says " + words);
				double scale = mc.getWindow().getGuiScale();
				boolean loose = screen.children().contains(w);
				var page = screen.children().stream().filter(c -> c.getClass().getSimpleName().equals("Rows")).findFirst();
				int top = loose || page.isEmpty() ? 0 : page.get().getRectangle().top();
				int bottom = loose || page.isEmpty() ? screen.height : page.get().getRectangle().bottom();
				double way = !loose && w.getY() == 0 && w.getX() == 0 && page.isPresent() || w.getBottom() > bottom ? -1 : w.getY() < top ? 1 : 0;
				return new double[]{(w.getX() + w.getWidth() / 2.0) * scale, (w.getY() + w.getHeight() / 2.0) * scale, way, screen.width * scale / 2, (top + bottom) * scale / 2};
			});
			if (at[2] == 0) {
				context.getInput().setCursorPos(at[0], at[1]);
				context.waitTick();
				context.getInput().pressMouse(1);
				context.waitTicks(3);
				return;
			}
			context.getInput().setCursorPos(at[3], at[4]);
			context.getInput().scroll(at[2]);
			context.waitTick();
		}
		throw new AssertionError("Couldn't scroll to " + words);
	}

	private static boolean showing(ClientGameTestContext context, String words) {
		return context.computeOnClient(mc -> find(mc.gui.screen(), t -> t.startsWith(words), 0) != null);
	}

	private static boolean in(ClientGameTestContext context, String screen) {
		return context.computeOnClient((Minecraft mc) -> mc.gui.screen() != null && mc.gui.screen().getClass().getSimpleName().equals(screen));
	}

	private static int done(TestServerContext server) {
		return server.computeOnServer(s -> Director.log().size());
	}

	/** The title screen says the mod is there, and which one. */
	static void title(ClientGameTestContext context) {
		context.waitTicks(5);
		context.takeScreenshot("menu_title");
		click(context, "Prank mod 2");
		context.waitTicks(3);
		context.takeScreenshot("menu_title_about");
		check(in(context, "AlertScreen"), "The title screen button did nothing");
		click(context, "Back");
		check(in(context, "TitleScreen"), "Back should go back");
	}

	/** Nobody should have to look for it. */
	static void opensByItself(ClientGameTestContext context) {
		for (int i = 0; i < 200 && !in(context, "PrankScreen"); i++) {
			context.waitTick();
		}
		check(in(context, "PrankScreen"), "The menu should open by itself the first time");
		context.getInput().pressKey(ESCAPE);
		context.waitTicks(3);
		context.takeScreenshot("menu_chat");
		context.waitTicks(120);
		check(context.computeOnClient(mc -> mc.gui.screen() == null), "The menu should only open by itself once");
	}

	static void run(ClientGameTestContext context, TestServerContext server) {
		var input = context.getInput();
		server.runOnServer(s -> {
			for (String name : List.of("Lee", "Sam", "Jordan_The_Great", "Alexandria")) {
				ServerTests.join(s.overworld(), name, s.getPlayerList().getPlayers().getFirst().blockPosition().offset(3, 0, 3));
			}
		});
		context.waitTicks(10);
		// In through the Escape menu.
		input.pressKey(ESCAPE);
		context.waitForScreen(PauseScreen.class);
		context.waitTicks(2);
		context.takeScreenshot("menu_0_pause");
		click(context, "\u2605 Prank Menu");
		check(in(context, "PrankScreen"), "The button in the Escape menu didn't open the menu");

		// Quick: a level, straight at the host.
		click(context, "Me");
		context.takeScreenshot("menu_1_quick");
		int before = done(server);
		click(context, "2 ");
		check(done(server) == before + 1, "The level 2 button did nothing");
		// Some level 5 pranks take over the whole screen, so this one's for somebody else.
		click(context, "Lee");
		click(context, "5 ");
		check(done(server) == before + 1, "Level 5 should ask first");
		click(context, "Sure?");
		check(done(server) == before + 2, "Level 5 should go on the second click");
		click(context, "Me");
		server.runOnServer(s -> check(Director.run(Library.get("chaos_the_wedding"), s.getPlayerList().getPlayers().getFirst()), "No room for a wedding"));
		context.waitTicks(10);
		check(in(context, "PrankScreen"), "Being whisked into a show shut the menu");
		click(context, "STOP");
		check(server.computeOnServer(s -> Sched.size()) == 0, "STOP left something running");
		click(context, "Gerald");
		check(done(server) == before + 4, "Gerald didn't come");
		click(context, "Start");
		context.waitTicks(40);
		check(done(server) > before + 4, "The storm didn't start");
		click(context, "STOP");

		click(context, "Lee");
		click(context, "1 ");
		check(server.computeOnServer(s -> Director.log().getFirst().who()).equals("Lee"), "Lee was chosen, so Lee should get it");
		click(context, "Me");

		before = done(server);
		click(context, "All friends");
		click(context, "1 ");
		check(done(server) == before + 4 && server.computeOnServer(s -> Director.log().stream().limit(4).noneMatch(d -> d.who().equals(s.getPlayerList().getPlayers().getFirst().getScoreboardName()))), "All friends should be the four friends and not me");
		click(context, "Me");
		int seen = done(server);
		click(context, "They noticed the last one");
		check(done(server) == seen - 1, "Noticed did nothing");
		click(context, "Same again");
		check(done(server) == seen, "Same again did nothing");
		click(context, "Set it");
		check(server.computeOnServer(s -> Sched.size()) > 0, "One for later did nothing");
		click(context, "STOP");
		click(context, "Random story");
		check(done(server) == seen + 1, "Random story did nothing");
		click(context, "Spin");
		check(done(server) == seen + 2, "Roulette did nothing");
		click(context, "STOP");
		ClientTests.type(server, "prank build_statue_of_gerald me");
		context.waitTicks(60);
		if (server.computeOnServer(s -> io.github.somethingsoff.Real.blocks()) > 0) {
			// The words catch up when the page does.
			click(context, "Pranks");
			click(context, "Quick");
			context.waitTicks(25);
			click(context, "Tidy up everything");
			click(context, "Sure?");
			check(server.computeOnServer(s -> io.github.somethingsoff.Real.blocks()) == 0, "Tidying up did nothing");
		}

		// Pranks: search, pick, do, star, ban.
		click(context, "Pranks");
		context.waitTicks(2);
		context.takeScreenshot("menu_2_pranks");
		click(context, "Search");
		input.typeChars("sheep dyed");
		context.waitTicks(3);
		context.takeScreenshot("menu_3_search");
		check(context.computeOnClient(mc -> rows(mc)) == Library.all().stream().filter(p -> (p.text() + " " + p.id().replace('_', ' ')).toLowerCase().contains("sheep")
				&& (p.text() + " " + p.id()).toLowerCase().contains("dyed")).count(), "The search found the wrong number");
		for (int i = 0; i < 10; i++) {
			input.pressKey(42);
		}
		input.typeChars("painful");
		context.waitTicks(3);
		check(context.computeOnClient(MenuTest::rows) == Library.all().stream().filter(p -> io.github.somethingsoff.Themes.suits("painful", p) || p.text().contains("painful")).count(), "Searching for a mood should find everything that suits it");
		for (int i = 0; i < 10; i++) {
			input.pressKey(42);
		}
		input.typeChars("adverts");
		context.waitTicks(3);
		firstRow(context, false);
		context.takeScreenshot("menu_4_picked");
		before = done(server);
		click(context, "Do it");
		check(done(server) == before + 1, "Do it did nothing");
		firstRow(context, true);
		check(done(server) == before + 2, "Double clicking did nothing");
		context.waitTicks(3);
		input.pressKey(ENTER);
		context.waitTicks(3);
		check(done(server) == before + 3, "Enter did nothing");
		click(context, "Keep trying");
		check(done(server) == before + 4, "Keep trying should do it at once when it can");
		click(context, "\u2606 Favourite");
		check(server.computeOnServer(s -> Settings.get().stars.size()) == 1, "The star did nothing");
		click(context, "Never pick");
		check(server.computeOnServer(s -> Settings.get().banned.size()) == 1, "Never pick did nothing");
		click(context, "Allow again");
		check(server.computeOnServer(s -> Settings.get().banned.isEmpty()), "Allow again did nothing");
		click(context, "\u2605");
		check(context.computeOnClient(MenuTest::rows) == 1, "There should be one favourite");
		before = done(server);
		click(context, "Play them all");
		context.waitTicks(5);
		check(done(server) == before + 1, "Play them all did nothing");
		click(context, "\u2605");
		click(context, "Search");
		for (int i = 0; i < 10; i++) {
			input.pressKey(42);
		}
		click(context, "Any kind");
		context.takeScreenshot("menu_5_kinds");
		click(context, "Gerald (");
		check(showing(context, "Gerald") && !showing(context, "Any kind"), "Picking a kind did nothing");
		before = done(server);
		click(context, "Any of these");
		check(done(server) == before + 1, "Any of these did nothing");

		// People.
		click(context, "People");
		context.waitTicks(3);
		context.takeScreenshot("menu_6_people");
		click(context, "On");
		check(server.computeOnServer(s -> Settings.get().off.size()) == 1, "Turning someone off did nothing");
		click(context, "Off", 1);
		check(server.computeOnServer(s -> Settings.get().off.isEmpty()), "Turning someone on did nothing");
		click(context, "Usual");
		check(server.computeOnServer(s -> Settings.get().levels.size()) == 1, "Their own level didn't stick");

		// Auto always starts from level 1.
		click(context, "Auto");
		click(context, "Auto is OFF");
		check(server.computeOnServer(s -> Settings.get().auto && Director.autoLevel(s.getPlayerList().getPlayers().getFirst()) == 1), "Auto should start at level 1");
		click(context, "3", 1);
		check(server.computeOnServer(s -> Settings.get().level) == 3, "The level button did nothing");
		click(context, "about every");
		check(server.computeOnServer(s -> Settings.get().minutes) > 10, "The slider did nothing");
		click(context, "Farmyard");
		check(server.computeOnServer(s -> Settings.get().theme).equals("farmyard"), "The mood did nothing");
		context.takeScreenshot("menu_7_auto");
		click(context, "Anything");
		click(context, "Auto is ON");
		check(!server.computeOnServer(s -> Settings.get().auto), "Auto should be off");

		click(context, "History");
		context.takeScreenshot("menu_8_history");
		before = done(server);
		click(context, "Again");
		check(done(server) == before + 1, "Again did nothing");

		click(context, "Options");
		context.takeScreenshot("menu_9_options");
		click(context, "Animals");
		check(server.computeOnServer(s -> Settings.get().mutedKinds.size()) == 1, "Banning a kind did nothing");
		click(context, "\u2718 Animals");
		check(server.computeOnServer(s -> Settings.get().mutedKinds.isEmpty()), "Allowing a kind did nothing");
		click(context, "Ban every sort");
		check(server.computeOnServer(s -> Settings.get().mutedKinds.size()) == io.github.somethingsoff.Kind.values().length, "Banning every sort did nothing");
		click(context, "Allow every sort");
		check(server.computeOnServer(s -> Settings.get().mutedKinds.isEmpty()), "Allowing every sort did nothing");
		click(context, "Name");
		input.typeChars("Bob");
		click(context, "Save");
		check(server.computeOnServer(s -> Settings.get().blameName).equals("Bob"), "The name didn't save");
		click(context, "Put every setting back to normal");
		click(context, "Sure?");
		check(server.computeOnServer(s -> Settings.get().blameName.isEmpty() && Settings.get().level == 0 && Settings.get().stars.size() == 1), "Resetting the settings did nothing");
		// Back to the top of the page.
		click(context, "Options");
		click(context, "No");
		check(server.computeOnServer(s -> Settings.get().disguised), "The disguise did nothing");

		// Back out to the Escape menu, which now has the disguise on, and out again.
		click(context, "Done");
		check(in(context, "PauseScreen") && showing(context, "More Options..."), "Done should go back to a disguised Escape menu");
		server.runOnServer(s -> Settings.get().disguised = false);
		input.pressKey(ESCAPE);
		context.waitTicks(3);

		// The J key and the command, then a very small window and a big one.
		input.pressKey(13);
		context.waitTicks(3);
		check(in(context, "PrankScreen"), "J should open the menu");
		for (int[] size : new int[][]{{640, 480}, {1920, 1080}}) {
			input.resizeWindow(size[0], size[1]);
			for (String tab : List.of("Quick", "Pranks", "People", "Auto", "History", "Options")) {
				click(context, size[0] > 640 ? tab : tab.equals("History") ? "Log" : tab.equals("Options") ? "Setup" : tab);
				context.takeScreenshot("menu_" + size[0] + "_" + tab);
			}
		}
		input.pressKey(ESCAPE);
		context.waitTicks(3);
		ClientTests.type(server, "menu");
		context.waitTicks(3);
		check(in(context, "PrankScreen"), "/menu should open the menu");
		click(context, "Quick");
		click(context, "PANIC");
		check(server.computeOnServer(s -> Sched.size()) == 0, "Panic left something running");
	}

	private static ContainerEventHandler list(Minecraft mc) {
		return (ContainerEventHandler) mc.gui.screen().children().stream().filter(c -> c.getClass().getSimpleName().equals("PrankList")).findFirst().orElseThrow();
	}

	private static long rows(Minecraft mc) {
		return list(mc).children().size();
	}

	private static void firstRow(ClientGameTestContext context, boolean twice) {
		double[] at = context.computeOnClient(mc -> {
			var box = list(mc).getRectangle();
			double scale = mc.getWindow().getGuiScale();
			return new double[]{box.left() * scale + 120 * scale, (box.top() + 12) * scale};
		});
		context.getInput().setCursorPos(at[0], at[1]);
		context.waitTick();
		context.getInput().pressMouse(1);
		if (twice) {
			context.getInput().pressMouse(1);
		}
		context.waitTicks(3);
	}
}
