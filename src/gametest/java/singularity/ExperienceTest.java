package singularity;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.minecraft.client.Minecraft;
import org.joml.Vector3f;
import singularity.client.game.Game;
import singularity.client.world.Canyon;

/** Creates a world with untouched settings and walks through the experience, taking pictures. */
public final class ExperienceTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.getInput().resizeWindow(1280, 720);
		try (TestSingleplayerContext world = context.worldBuilder().setUseConsistentSettings(false).create()) {
			context.waitFor(mc -> Game.get() != null && Game.get().clock >= 0, 2400);
			if (System.getProperty("singularity.part", "").equals("skip")) {
				jump(context, world, 6);
				context.getInput().holdKey(o -> o.keyJump);
				context.waitFor(mc -> Game.get().playing(), 100);
				context.getInput().releaseKey(o -> o.keyJump);
				check(context.computeOnClient(mc -> Game.get().clock) < 20, "holding space skips the opening early");
				context.waitTicks(60);
				check(context.computeOnClient(mc -> Game.get().hero.figure.grounded), "skipping puts the figure on the ground");
				context.takeScreenshot("skipped");
				context.runOnClient(mc -> aim(mc, Game.get().striderAt()));
				context.waitTicks(40);
				context.takeScreenshot("strider");
				for (int at : new int[] {90, 150, 250}) {
					jump(context, world, at);
					context.runOnClient(mc -> aim(mc, Game.get().striderAt()));
					context.waitTicks(20);
					context.takeScreenshot("strider_" + at);
				}
				return;
			}
			String shots = System.getProperty("singularity.shots");
			for (String shot : (shots.isBlank() ? "5,10,16,20,22,25,27,30,34,36.6,38.4,40.5,43" : shots).split(",")) {
				if (shot.equals("none")) break;
				float at = Float.parseFloat(shot);
				jump(context, world, Math.max(0, at - 0.6f));
				context.waitTicks(12);
				context.takeScreenshot("opening_" + shot);
			}
			if (System.getProperty("singularity.part", "").equals("opening")) return;
			jump(context, world, 43.8f);
			context.waitFor(mc -> Game.get().playing(), 100);
			context.waitTicks(50);
			context.takeScreenshot("play_start");
			play(context, world);
		}
	}

	/** Uses every power once with real key presses, then opens the gate and goes through it. */
	private static void play(ClientGameTestContext context, TestSingleplayerContext world) {
		TestInput in = context.getInput();
		float startX = context.computeOnClient(mc -> Game.get().hero.figure.pos.x);
		in.holdKey(o -> o.keyUp);
		context.waitTicks(30);
		context.takeScreenshot("run");
		check(context.computeOnClient(mc -> Game.get().hero.figure.pos.x) > startX + 6, "running moves the figure");
		in.pressKey(o -> o.keyJump);
		context.waitTicks(9);
		in.pressKey(o -> o.keyJump);
		context.waitTicks(4);
		context.takeScreenshot("leap");
		in.holdKey(o -> o.keyJump);
		context.waitTicks(22);
		context.takeScreenshot("glide");
		in.releaseKey(o -> o.keyJump);
		in.releaseKey(o -> o.keyUp);
		context.waitFor(mc -> Game.get().hero.figure.grounded, 200);
		context.waitTicks(20);

		// Stand in front of the first monolith and throw a piece of the ground at it.
		context.runOnClient(mc -> {
			Game g = Game.get();
			Vector3f m = g.monolithAt(0);
			g.hero.figure.pos.set(m.x - 24, g.canyon.ground(m.x - 24, m.y + 8, m.z - 3), m.z - 3);
			mc.player.setYRot(-90);
			mc.player.setXRot(20);
		});
		context.waitTicks(25);
		in.pressKey(o -> o.keyUse);
		context.waitTicks(20);
		check(context.computeOnClient(mc -> Game.get().hero.figure.holding), "right click lifts stone");
		context.takeScreenshot("hold");
		context.runOnClient(mc -> aim(mc, new Vector3f(Game.get().monolithAt(0)).add(0, 4, 0)));
		context.waitTicks(4);
		context.runOnClient(mc -> aim(mc, new Vector3f(Game.get().monolithAt(0)).add(0, 4, 0)));
		context.waitTicks(2);
		in.pressKey(o -> o.keyAttack);
		context.waitTicks(3);
		context.takeScreenshot("throw");
		context.waitFor(mc -> Game.get().monoliths == 1, 60);
		context.waitTicks(8);
		context.takeScreenshot("monolith");

		context.runOnClient(mc -> mc.player.setXRot(8));
		in.pressKey(o -> o.keyDrop);
		context.waitTicks(45);
		context.takeScreenshot("collapse");
		context.waitTicks(60);
		in.pressKey(o -> o.keySwapOffhand);
		context.waitTicks(25);
		context.takeScreenshot("still_time");
		check(context.computeOnClient(mc -> Game.get().slowUntil > Game.get().clock), "time slows for everyone through the server");

		world.getServer().runOnServer(server -> SharedWorld.monoliths = 7);
		context.waitFor(mc -> Game.get().gateOpen(), 60);
		context.runOnClient(mc -> {
			Game g = Game.get();
			g.hero.figure.pos.set(345, g.canyon.ground(345, 80, Canyon.centre(345)), Canyon.centre(345));
			mc.player.setXRot(-12);
			mc.player.setYRot(-90);
		});
		context.waitTicks(130);
		context.takeScreenshot("gate_open");
		context.runOnClient(mc -> Game.get().hero.figure.pos.set(396, Game.get().canyon.ground(396, 100, Canyon.centre(396)), Canyon.centre(396)));
		context.waitFor(mc -> Game.get().finale >= 0, 100);
		for (int at : new int[] {4, 9, 13, 20}) {
			context.waitFor(mc -> Game.get().clock - Game.get().finale > at, 400);
			context.takeScreenshot("finale_" + at);
		}
		context.waitFor(mc -> Game.get().finale < 0 && Game.get().playing(), 400);
		check(context.computeOnClient(mc -> Game.get().monoliths) == 0, "the ending resets the monoliths");
	}

	private static void aim(Minecraft mc, Vector3f at) {
		Vector3f d = new Vector3f(at).sub(Game.get().scene.camera).normalize();
		mc.player.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
		mc.player.setXRot((float) Math.toDegrees(-Math.asin(d.y)));
	}

	private static void check(boolean ok, String what) {
		if (!ok) throw new AssertionError("Expected: " + what);
	}

	private static void jump(ClientGameTestContext context, TestSingleplayerContext world, float seconds) {
		world.getServer().runOnServer(server -> SharedWorld.clock = Math.round(seconds * 20));
		context.runOnClient(mc -> Game.get().clock = seconds);
	}
}
