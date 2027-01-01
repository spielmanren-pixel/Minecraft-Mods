package dev.matchpoint.test;

import static dev.matchpoint.test.TestWorld.*;

import com.mojang.blaze3d.platform.InputConstants;
import dev.matchpoint.Guard;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Peek;
import dev.matchpoint.Phase;
import dev.matchpoint.client.MatchpointScreen;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.server.level.ServerPlayer;

/**
 * Clicks on everything, in no order at all, like someone who lets the cat walk over the keyboard: on every page of the
 * panel, on the pages for people without the mod, and with every command. Nothing of it may ever go wrong.
 */
public class MonkeyTest implements FabricClientGameTest {
	private static final int[] KEYS = {InputConstants.KEY_TAB, InputConstants.KEY_RETURN, InputConstants.KEY_UP, InputConstants.KEY_DOWN, InputConstants.KEY_LEFT, InputConstants.KEY_RIGHT, InputConstants.KEY_1, InputConstants.KEY_5, InputConstants.KEY_A, InputConstants.KEY_BACKSPACE, InputConstants.KEY_ESCAPE, InputConstants.KEY_PAGEDOWN, InputConstants.KEY_DELETE};

	/** What it did last. */
	private static final List<String> LAST = new ArrayList<>();

	@Override
	public void runTest(ClientGameTestContext context) {
		int seed = IntStream.rangeClosed(1, 30).filter(i -> wanted("monkey" + i) && System.getenv("MATCHPOINT_TESTS") != null).findFirst().orElse(0);
		if (seed == 0) return;
		SoakTest.listen();
		Random random = new Random(seed * 77L);
		long end = System.nanoTime() + 5L * 60 * 1_000_000_000;
		int clicks = 0, seen = 0;
		LAST.clear();
		List<String> wrong = new ArrayList<>();
		// It goes on after a mistake, so all of them are found in one go.
		Guard.strict = false;
		Guard.loud = true;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			context.runOnClient(c -> c.options.renderDistance().set(4));
			server.runOnServer(s -> {
				for (int i = 1; i <= 2; i++) join(s, "Friend" + i);
			});
			context.waitTicks(20);
			Friend friend = server.computeOnServer(s -> new Friend(s, "Friend1"));
			while (clicks < 3000 && System.nanoTime() < end) {
				try {
					String did = seed % 2 == 1 ? panel(context, random) : pages(context, server, friend, random);
					if (seed % 2 == 0) LAST.add(did);
				} catch (Throwable e) {
					throw new AssertionError("After " + clicks + " clicks, the last ones on " + LAST, e);
				}
				while (LAST.size() > 8) LAST.removeFirst();
				for (; seen < SoakTest.TROUBLE.size(); seen++) {
					String trouble = SoakTest.TROUBLE.get(seen), kind = trouble.lines().limit(3).toList().toString();
					if (wrong.stream().noneMatch(w -> w.startsWith(kind))) wrong.add(kind + "\nafter " + LAST + "\n" + trouble);
				}
				if (++clicks % 150 == 0) calm(context, server);
			}
			calm(context, server);
		} finally {
			Guard.strict = true;
		}
		for (String w : wrong) Matchpoint.LOGGER.info("MONKEY found: {}", w);
		check(wrong.isEmpty(), wrong.size() + " things went wrong in " + clicks + " clicks");
		Matchpoint.LOGGER.info("MONKEY: {} clicks without anything going wrong", clicks);
		check(clicks > 200, "Many clicks: " + clicks);
	}

	/** Ends whatever it started, and gets everyone back on their feet. */
	private static void calm(ClientGameTestContext context, TestServerContext server) {
		context.runOnClient(c -> {
			c.gui.setScreen(null);
			if (c.player != null && c.player.isDeadOrDying()) c.player.respawn();
		});
		// The last click may have been the one that starts a game. It has to get there first, or the game begins after all.
		context.waitTicks(5);
		respawn(server);
		server.runOnServer(s -> {
			if (Peek.replaying()) s.getCommands().performPrefixedCommand(host(s).createCommandSourceStack(), "replay stop");
			Matchpoint.game().onAction(host(s), "reset", "");
		});
		String then = server.computeOnServer(s -> Peek.where());
		try {
			waitFor(server, Phase.IDLE, 1600);
		} catch (AssertionError e) {
			throw new AssertionError("The world never came back after " + LAST + ". Right after asking for it: " + then + ". Now: " + server.computeOnServer(s -> Peek.where()), e);
		}
		context.waitTicks(5);
	}

	private static String panel(ClientGameTestContext context, Random random) {
		int dice = random.nextInt(100);
		String what = context.computeOnClient(c -> {
			if (c.player != null && c.player.isDeadOrDying()) c.player.respawn();
			if (c.gui.screen() == null || !c.gui.screen().getClass().getName().startsWith("dev.matchpoint")) {
				c.gui.setScreen(new MatchpointScreen(null));
				return "opened";
			}
			return "";
		});
		if (!what.isEmpty()) {
			context.waitTicks(2);
			return what;
		}
		if (dice < 6) {
			int key = KEYS[random.nextInt(KEYS.length)];
			context.getInput().pressKey(key);
			return "key " + key;
		}
		if (dice < 12) {
			context.getInput().scroll(random.nextBoolean() ? 3 : -3);
			return "scroll";
		}
		record Found(String name, double x, double y) {
		}
		Found at = context.computeOnClient(c -> {
			List<AbstractWidget> all = new ArrayList<>();
			gather(c.gui.screen(), all);
			double scale = c.getWindow().getGuiScale();
			if (all.isEmpty()) return new Found("nothing", 5, 5);
			AbstractWidget w = all.get(random.nextInt(all.size()));
			reach(c.gui.screen(), w);
			return new Found(c.gui.screen().getClass().getSimpleName() + ": " + w.getMessage().getString().lines().findFirst().orElse(""), (w.getX() + w.getWidth() * (0.1 + random.nextDouble() * 0.8)) * scale, (w.getY() + w.getHeight() / 2.0) * scale);
		});
		LAST.add(at.name);
		context.getInput().setCursorPos(at.x, at.y);
		context.getInput().pressMouse(dice < 20 ? InputConstants.MOUSE_BUTTON_RIGHT : dice < 24 ? InputConstants.MOUSE_BUTTON_MIDDLE : InputConstants.MOUSE_BUTTON_LEFT);
		return at.name;
	}

	private static void gather(ContainerEventHandler parent, List<AbstractWidget> all) {
		for (GuiEventListener child : parent.children()) {
			if (child instanceof AbstractWidget w && w.isVisible() && w.active) all.add(w);
			if (child instanceof ContainerEventHandler inner) gather(inner, all);
		}
	}

	private static String pages(ClientGameTestContext context, TestServerContext server, Friend friend, Random random) {
		String said = server.computeOnServer(s -> {
			ServerPlayer one = random.nextInt(3) == 0 ? host(s) : friend(s, "Friend1");
			int dice = random.nextInt(100);
			if (dice < 12) {
				List<String> names = Peek.commands();
				String line = "mp " + names.get(random.nextInt(names.size())) + switch (random.nextInt(6)) {
					case 0 -> " Friend2";
					case 1 -> " 2";
					case 2 -> " on";
					case 3 -> " jungle";
					default -> "";
				};
				s.getCommands().performPrefixedCommand(one.createCommandSourceStack(), line);
				if (one == friend(s, "Friend1")) friend.look();
				return one.getPlainTextName() + " /" + line;
			}
			if (one == host(s)) {
				if (!Matchpoint.onPage(one)) {
					Peek.hub(one);
					return "the host's menu";
				}
				int slot = random.nextInt(54);
				Peek.poke(one, slot, random.nextInt(3));
				return "the host's slot " + slot;
			}
			if (friend.look().hasMenu() && dice < 95) return friend.poke(random);
			friend.forget();
			one.closeContainer();
			s.getCommands().performPrefixedCommand(one.createCommandSourceStack(), "mp");
			friend.look();
			return "the friend's menu";
		});
		context.waitTicks(random.nextInt(4) == 0 ? 6 : 1);
		return said;
	}
}
