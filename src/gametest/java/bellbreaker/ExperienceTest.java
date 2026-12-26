package bellbreaker;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.client.Minecraft;
import org.joml.Vector3f;
import bellbreaker.client.game.Game;
import bellbreaker.world.Canyon;

/** Creates a world with untouched settings and walks through the experience, taking pictures. */
public final class ExperienceTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.getInput().resizeWindow(1280, 720);
		TestWorldSave save;
		try (TestSingleplayerContext world = context.worldBuilder().setUseConsistentSettings(false).create()) {
			save = world.getWorldSave();
			context.waitFor(mc -> Game.get() != null && Game.get().clock >= 0, 2400);
			if (System.getProperty("bellbreaker.part", "").equals("skip")) {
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
			if (System.getProperty("bellbreaker.part", "").equals("journey")) {
				journey(context, world);
				return;
			}
			if (System.getProperty("bellbreaker.part", "").equals("powers")) {
				skip(context, world);
				powers(context, world);
				return;
			}
			if (System.getProperty("bellbreaker.part", "").equals("look")) {
				look(context, world);
				return;
			}
			if (System.getProperty("bellbreaker.part", "").equals("sounds")) {
				sounds(context, world);
				return;
			}
			if (System.getProperty("bellbreaker.part", "").equals("idle")) {
				idle(context, world);
				return;
			}
			if (System.getProperty("bellbreaker.part", "").equals("scenes")) {
				skip(context, world);
				scenes(context, world);
				return;
			}
			if (System.getProperty("bellbreaker.part", "").equals("ending")) {
				skip(context, world);
				ending(context, world);
				stage(context, world, 3);
				context.waitTicks(10);
			} else {
				String shots = System.getProperty("bellbreaker.shots");
				for (String shot : (shots.isBlank() ? "5,10,16,20,22,25,27,30,34,36.6,38.4,40.5,43" : shots).split(",")) {
					if (shot.equals("none")) break;
					float at = Float.parseFloat(shot);
					jump(context, world, Math.max(0, at - 0.6f));
					context.waitTicks(12);
					context.takeScreenshot("opening_" + shot);
				}
				if (System.getProperty("bellbreaker.part", "").equals("opening")) return;
				jump(context, world, 43.8f);
				context.waitFor(mc -> Game.get().playing(), 100);
				context.waitTicks(50);
				context.takeScreenshot("play_start");
				powers(context, world);
				ending(context, world);
				stage(context, world, 3);
				context.waitTicks(10);
			}
		}
		reopened(context, save);
	}

	/** Stands in a few places at a few moments and looks around, for judging the picture. */
	private static void look(ClientGameTestContext context, TestSingleplayerContext world) {
		skip(context, world);
		float[][] views = {{0, 0, 112, 8, -90, 4}, {0, 60, 100, 2, -90, 6}, {0, 98, 80, 2, -100, -4}, {1, 104, 80, 4, -120, 2}, {2, 150, 80, 3, -60, -6}, {2, 196, 80, -6, -88, -14},
			{3, 230, 112, 12, -120, 8}, {4, 290, 80, 4, -90, -8}, {5, 300, 80, 2, 60, 0}, {7, 338, 80, 3, -90, -12}, {8, 372, 80, 2, -90, -14}};
		String only = System.getProperty("bellbreaker.shots", "");
		for (int i = 0; i < views.length; i++) {
			if (!only.isBlank() && !java.util.List.of(only.split(",")).contains("" + i)) continue;
			float[] v = views[i];
			world.getServer().runOnServer(server -> SharedWorld.advance(server, (int) v[0]));
			world.getServer().runOnServer(server -> SharedWorld.story.players.values().forEach(p -> p.safe = 60));
			context.runOnClient(mc -> {
				float z = Canyon.centre(v[1]) + v[3];
				Game.get().hero.reset(new Vector3f(v[1], Game.get().canyon.ground(v[1], v[2], z), z));
				mc.player.setYRot(v[4]);
				mc.player.setXRot(v[5]);
			});
			context.waitTicks(v[0] == 7 ? 260 : v[0] % 2 == 1 ? 130 : 50);
			context.takeScreenshot("look_" + i);
		}
	}

	/** Every short scene, start to end, and that nobody can be hurt while one plays. */
	private static void scenes(ClientGameTestContext context, TestSingleplayerContext world) {
		String only = System.getProperty("bellbreaker.shots", "");
		float[][] all = {{1, 100, 0.7f, 1.8f, 2.7f, 4.6f}, {3, 236, 0.7f, 4.6f}, {5, 290, 1.5f, 4.6f}, {7, 338, 1, 2.2f, 3.6f, 4.6f, 5.7f}, {8, 345, 0.8f, 2.5f, 4.5f, 5.6f}};
		for (float[] v : all) {
			int stage = (int) v[0];
			if (!only.isBlank() && !java.util.List.of(only.split(",")).contains("" + stage)) continue;
			stand(context, v[1], 4, -90, 0);
			int before = context.computeOnClient(mc -> Game.get().audio.cuesPlayed);
			stage(context, world, stage);
			for (int i = 2; i < v.length; i++) {
				float at = v[i];
				context.waitFor(mc -> Game.get().stageAge >= at, 200);
				check(context.computeOnClient(mc -> Game.get().moment()) == stage, "the scene of stage " + stage + " is playing");
				context.takeScreenshot("scene_" + stage + "_" + at);
			}
			context.waitFor(mc -> Game.get().moment() == 0, 200);
			int played = context.computeOnClient(mc -> Game.get().audio.cuesPlayed) - before, want = bellbreaker.client.game.Director.cues(stage);
			System.out.println("[sound] scene " + stage + " played " + played + " of " + want);
			check(played >= want, "every sound of the scene plays");
			check(context.computeOnClient(mc -> Game.get().health()) >= 5, "nobody is hurt during a scene");
			context.waitTicks(15);
			context.takeScreenshot("scene_" + stage + "_after");
			if (stage != 7) continue;
			world.getServer().runOnServer(server -> {
				SharedWorld.story.players.values().forEach(p -> p.safe = 60);
				Walker w = SharedWorld.story.walker;
				w.phase = 3;
				w.state = Walker.KNEEL;
				w.core = 1;
				SharedWorld.story.sac(6, 1, 0);
			});
			int fallen = context.computeOnClient(mc -> Game.get().audio.cuesPlayed);
			context.waitFor(mc -> Game.get().moment() != 0, 100);
			for (float at : new float[] {0.8f, 1.6f, 3.4f, 5.6f}) {
				context.waitFor(mc -> Game.get().foes.dying >= at, 200);
				context.takeScreenshot("scene_fall_" + at);
			}
			context.waitFor(mc -> Game.get().moment() == 0, 200);
			int fall = context.computeOnClient(mc -> Game.get().audio.cuesPlayed) - fallen;
			System.out.println("[sound] the fall played " + fall + " of " + bellbreaker.client.game.Director.cues(70));
			check(fall >= bellbreaker.client.game.Director.cues(70) - 1, "every sound of the fall plays");
			context.waitFor(mc -> Game.get().stage == 8, 200);
		}
		if (!only.isBlank() && !only.startsWith("1")) return;
		// Holding jump gets out of one early, here only.
		stage(context, world, 1);
		context.waitFor(mc -> Game.get().stageAge > 0.5f, 100);
		context.getInput().holdKey(o -> o.keyJump);
		context.waitFor(mc -> Game.get().moment() == 0, 30);
		context.getInput().releaseKey(o -> o.keyJump);
		check(context.computeOnClient(mc -> Game.get().stageAge) < 2, "holding jump skips a scene");
	}

	/** One tick per frame, however quickly frames come. */
	private static void everyFrameTicks(Minecraft mc) {
		try {
			var f = Minecraft.class.getDeclaredField("deltaTracker");
			f.setAccessible(true);
			f.set(mc, new net.minecraft.client.DeltaTracker.Timer(20, 0, ms -> ms) {
				@Override
				public int advanceGameTime(long now) {
					super.advanceGameTime(now);
					return 1;
				}
			});
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	/** Watches the opening and the ending without touching anything: every sound in their cue sheets has to play. */
	private static void sounds(ClientGameTestContext context, TestSingleplayerContext world) {
		context.getInput().resizeWindow(320, 180);
		context.waitFor(mc -> Game.get().playing(), 20 * 60);
		int opening = context.computeOnClient(mc -> Game.get().audio.cuesPlayed);
		System.out.println("[sound] opening played " + opening + " of " + bellbreaker.client.game.Director.cues(0));
		check(opening >= bellbreaker.client.game.Director.cues(0), "every sound of the opening plays");
		stage(context, world, 8);
		context.waitFor(mc -> Game.get().stageAge > 1 && Game.get().moment() == 0, 300);
		stand(context, 396, 0, -90, 0);
		context.waitFor(mc -> Game.get().finale >= 0, 100);
		int before = context.computeOnClient(mc -> Game.get().audio.cuesPlayed);
		context.waitFor(mc -> Game.get().finale < 0, 20 * 45);
		int ending = context.computeOnClient(mc -> Game.get().audio.cuesPlayed) - before;
		System.out.println("[sound] gate played " + (before - opening) + " of " + bellbreaker.client.game.Director.cues(8) + ", ending " + ending + " of " + bellbreaker.client.game.Director.cues(9));
		check(before - opening >= bellbreaker.client.game.Director.cues(8), "every sound of the gate plays");
		check(ending >= bellbreaker.client.game.Director.cues(9) - 1, "every sound of the ending plays");
	}

	private static void fast(ClientGameTestContext context, TestSingleplayerContext world) {
		context.getInput().resizeWindow(160, 90);
		// Several times faster than real time; every tick still counts as a twentieth of a second.
		context.runOnClient(mc -> {
			Game.drawEvery = 1 << 30;
			mc.options.framerateLimit().set(260);
			everyFrameTicks(mc);
		});
		world.getServer().runCommand("tick rate 200");
	}

	/** Stands about for three minutes: the goal comes up, goes away, and comes back only after a long while. */
	private static void idle(ClientGameTestContext context, TestSingleplayerContext world) {
		skip(context, world);
		fast(context, world);
		int lines = 0;
		String was = "";
		for (int i = 0; i < 20 * 180; i++) {
			context.waitTick();
			String now = context.computeOnClient(mc -> Game.get().guide.line());
			if (!now.equals(was) && !now.isEmpty()) {
				lines++;
				System.out.printf("[guide] %.0f s: %s%n", i / 20f, now);
			}
			was = now;
		}
		check(lines >= 3 && lines <= 7, "a player who does nothing sees a few lines, not a stream of them: " + lines);
	}

	/** The whole game from the first step to the gate, played by the bot. -Pshots=2,4 starts at one stage and stops at another. */
	private static void journey(ClientGameTestContext context, TestSingleplayerContext world) {
		skip(context, world);
		String[] range = System.getProperty("bellbreaker.shots", "").split(",");
		int first = range.length > 1 ? Integer.parseInt(range[0]) : 0, last = range.length > 1 ? Integer.parseInt(range[1]) : 9;
		if (first > 0) {
			world.getServer().runOnServer(server -> SharedWorld.advance(server, first));
			context.waitFor(mc -> Game.get().stage == first, 100);
			context.runOnClient(mc -> Game.get().hero.reset(Game.get().canyon.checkpoint(first)));
		}
		fast(context, world);
		Bot bot = new Bot();
		bot.clumsy = range.length > 2;
		int stage = first, ticks = 0, since = 0;
		String said = "";
		while (ticks++ < 20 * 60 * 30) {
			bot.act(context);
			String line = context.computeOnClient(mc -> Game.get().guide.line());
			if (!line.equals(said) && !line.isEmpty()) System.out.printf("[guide] %.0f s, stage %d: %s%n", ticks / 20f, stage, line);
			said = line;
			int now = context.computeOnClient(mc -> Game.get().finale >= 0 ? 9 : Game.get().stage);
			if (now != stage) {
				System.out.printf("[journey] stage %d took %.0f s, falls so far %d, total %.1f min%n", stage, (ticks - since) / 20f, bot.falls, ticks / 1200f);
				stage = now;
				since = ticks;
			}
			if (ticks % 600 == 0) {
				String where = context.computeOnClient(mc -> String.format("[journey] %s stage %d at %.0f %.0f %.0f health %d foes %d %s", Game.get().clock, Game.get().stage, Game.get().hero.figure.pos.x,
					Game.get().hero.figure.pos.y, Game.get().hero.figure.pos.z - Canyon.centre(Game.get().hero.figure.pos.x), Game.get().health(), Game.get().foes.all.size(),
					Game.get().foes.boss == null ? Game.get().foes.all.values().stream().map(v -> v.kind + ":" + Math.round(v.pos.distance(Game.get().hero.figure.pos)) + "@" + Math.round(v.pos.y)).toList().toString() : "boss phase " + Game.get().foes.boss.phase() + " sacs " + Integer.toBinaryString(Game.get().foes.boss.sacs())));
				System.out.println(where);
			}
			if (now >= last && context.computeOnClient(mc -> Game.get().moment()) == 0) break;
			check(ticks - since < 20 * 60 * 9, "stage " + stage + " can be finished in nine minutes");
		}
		bot.letGo(context.getInput());
		check(stage >= last, "the journey can be finished");
	}

	private static void skip(ClientGameTestContext context, TestSingleplayerContext world) {
		jump(context, world, 43.8f);
		context.waitFor(mc -> Game.get().playing(), 200);
	}

	private static void stage(ClientGameTestContext context, TestSingleplayerContext world, int stage) {
		world.getServer().runOnServer(server -> SharedWorld.advance(server, stage));
		context.waitFor(mc -> Game.get().stage == stage, 100);
	}

	private static void stand(ClientGameTestContext context, float x, float side, float yaw, float pitch) {
		context.runOnClient(mc -> {
			float z = Canyon.centre(x) + side;
			Game.get().hero.reset(new Vector3f(x, Game.get().canyon.ground(x, 80, z), z));
			mc.player.setYRot(yaw);
			mc.player.setXRot(pitch);
		});
		context.waitTicks(25);
	}

	/** Moves, throws, rings the first bell, falls, and uses each power as it is earned, all with real keys. */
	private static void powers(ClientGameTestContext context, TestSingleplayerContext world) {
		TestInput in = context.getInput();
		float startX = context.computeOnClient(mc -> Game.get().hero.figure.pos.x);
		in.holdKey(o -> o.keyUp);
		context.waitTicks(30);
		check(context.computeOnClient(mc -> Game.get().hero.figure.pos.x) > startX + 6, "running moves the figure");
		in.pressKey(o -> o.keyJump);
		context.waitTicks(9);
		in.pressKey(o -> o.keyJump);
		context.waitTicks(4);
		in.holdKey(o -> o.keyJump);
		context.waitTicks(16);
		check(context.computeOnClient(mc -> Game.get().hero.figure.gliding), "holding jump glides");
		context.takeScreenshot("glide");
		in.releaseKey(o -> o.keyJump);
		in.releaseKey(o -> o.keyUp);
		context.waitFor(mc -> Game.get().hero.figure.grounded, 200);

		// Powers that are not earned yet stay shut.
		in.pressKey(o -> o.keyDrop);
		in.pressKey(o -> o.keySwapOffhand);
		context.waitTicks(10);
		check(context.computeOnClient(mc -> Game.get().holeCooldown <= 0 && Game.get().slowUntil < Game.get().clock), "powers are locked at the start");

		// Creatures near the bell keep it quiet; without them it rings.
		world.getServer().runOnServer(server -> SharedWorld.story.foes.clear());
		stand(context, 110, 4, -90, 24);
		world.getServer().runOnServer(server -> {
			SharedWorld.story.foes.clear();
			SharedWorld.story.players.values().forEach(p -> p.safe = 60);
		});
		context.waitTicks(5);
		in.pressKey(o -> o.keyUse);
		context.waitTicks(20);
		check(context.computeOnClient(mc -> Game.get().hero.figure.holding), "right click lifts stone");
		context.takeScreenshot("hold");
		for (int i = 0; i < 4; i++) {
			context.runOnClient(mc -> aim(mc, Game.get().bellAt(0)));
			context.waitTicks(3);
		}
		in.pressKey(o -> o.keyAttack);
		context.waitFor(mc -> Game.get().stage == 1, 80);
		context.waitFor(mc -> !Game.get().foes.all.isEmpty(), 200);
		context.waitTicks(40);
		context.takeScreenshot("first_fight");

		// Going down: back at the bell after a few seconds, in one piece.
		world.getServer().runOnServer(server -> SharedWorld.story.players.keySet().forEach(id -> {
			SharedWorld.story.players.get(id).safe = 0;
			SharedWorld.story.players.get(id).health = 1;
			SharedWorld.story.hurt(id, 1);
		}));
		context.waitFor(mc -> Game.get().down() > 0, 40);
		context.waitTicks(25);
		context.takeScreenshot("down");
		context.waitFor(mc -> Game.get().down() <= 0 && Game.get().health() == 5, 300);
		check(context.computeOnClient(mc -> Game.get().hero.figure.pos.distance(Game.get().canyon.checkpoint(1)) < 12), "a fall ends at the checkpoint");

		stage(context, world, 2);
		stand(context, 150, 3, -70, 4);
		in.pressKey(o -> o.keyDrop);
		context.waitTicks(10);
		check(context.computeOnClient(mc -> Game.get().holeCooldown <= 0), "a pit costs souls");
		context.waitFor(mc -> Game.get().guide.knows("pit"), 400);
		world.getServer().runOnServer(server -> SharedWorld.story.players.values().forEach(p -> p.soul = 100));
		context.waitTicks(5);
		in.pressKey(o -> o.keyDrop);
		context.waitTicks(35);
		context.takeScreenshot("pit");
		check(context.computeOnClient(mc -> Game.get().holeCooldown > 0), "the first bell gives the pit");
		world.getServer().runOnServer(server -> SharedWorld.story.players.values().forEach(p -> p.health = 3));
		context.waitTicks(100);
		check(context.computeOnClient(mc -> Game.get().health()) == 3, "wounds do not close by themselves");
		check(context.computeOnClient(mc -> Game.get().soul()) == 50, "the pit took half the souls");
		in.holdKey(o -> o.keyInventory);
		context.waitTicks(16);
		context.takeScreenshot("healing");
		context.waitTicks(24);
		in.releaseKey(o -> o.keyInventory);
		check(context.computeOnClient(mc -> Game.get().health()) == 4 && context.computeOnClient(mc -> Game.get().soul()) == 0, "holding the key turns souls into health");
		stage(context, world, 4);
		stand(context, 290, 3, -90, 2);
		world.getServer().runOnServer(server -> SharedWorld.story.players.values().forEach(p -> p.soul = 100));
		context.waitTicks(5);
		context.waitFor(mc -> Game.get().guide.knows("slow"), 400);
		in.pressKey(o -> o.keySwapOffhand);
		context.waitTicks(20);
		context.takeScreenshot("slow");
		check(context.computeOnClient(mc -> Game.get().slowUntil > Game.get().clock), "the second bell gives slow, for everyone");
		stage(context, world, 1);
		stand(context, 108, 3, -90, 60);
		check(context.computeOnClient(mc -> {
			Game g = Game.get();
			return g.stage < 1 || g.guide.knows("slam") || g.slamCooldown == 0;
		}), "no slam before it has been introduced");
		context.waitFor(mc -> Game.get().guide.knows("slam"), 400);
		context.waitTicks(20);
		world.getServer().runOnServer(server -> {
			SharedWorld.story.foes.clear();
			for (int i = 0; i < 2; i++) {
				Vector3f at = new Vector3f(SharedWorld.story.players.values().iterator().next().pos).add(i == 0 ? -4 : -5, 0, i == 0 ? 0 : 3);
				at.y = Canyon.get().ground(at.x, at.y + 8, at.z) + Foe.height(i == 0 ? Foe.CRAWLER : Foe.SHELLBACK);
				Foe f = new Foe(998 + i, i == 0 ? Foe.CRAWLER : Foe.SHELLBACK, at);
				f.go(i == 0 ? Foe.STUNNED : Foe.RECOVER, 30);
				SharedWorld.story.foes.add(f);
			}
		});
		in.pressKey(o -> o.keyJump);
		context.waitTicks(9);
		in.pressKey(o -> o.keyJump);
		context.waitTicks(7);
		in.pressKey(o -> o.keyShift);
		context.waitTicks(9);
		context.takeScreenshot("slam");
		context.waitTicks(10);
		context.takeScreenshot("slam_after");
		check(world.getServer().computeOnServer(server -> SharedWorld.story.foes.stream().noneMatch(f -> f.id == 998)), "a slam crushes a crawler close by");
		check(world.getServer().computeOnServer(server -> SharedWorld.story.foes.stream().anyMatch(f -> f.id == 999 && f.flipped)), "and turns a shellback over");
	}

	/** Opens the gate and goes through it. */
	private static void ending(ClientGameTestContext context, TestSingleplayerContext world) {
		stage(context, world, 8);
		stand(context, 345, 0, -90, -12);
		context.waitFor(mc -> Game.get().stageAge > 1 && Game.get().moment() == 0, 200);
		context.waitTicks(10);
		context.takeScreenshot("gate_open");
		// Pieces are picked up by touch, once, and every third makes everybody tougher.
		int pieces = System.getProperty("bellbreaker.shots", "").equals("few") ? 3 : Canyon.PIECES.length;
		for (int i = 0; i < pieces; i++) {
			int n = i;
			context.runOnClient(mc -> {
				Vector3f p = Game.get().canyon.piece(n);
				Game.get().hero.reset(new Vector3f(p.x + 2.9f, Game.get().canyon.ground(p.x + 2.9f, p.y + 3, p.z), p.z));
				aim(mc, p);
			});
			context.waitTicks(8);
			context.runOnClient(mc -> aim(mc, Game.get().canyon.piece(n)));
			context.waitTicks(3);
			context.takeScreenshot("piece_" + i);
			context.runOnClient(mc -> Game.get().hero.reset(new Vector3f(Game.get().canyon.piece(n)).add(0, -0.9f, 0)));
			context.waitFor(mc -> (Game.get().found >> n & 1) != 0, 60);
			context.waitTicks(22);
		}
		context.takeScreenshot("piece_text");
		check(context.computeOnClient(mc -> Game.get().mostHealth()) == 5 + pieces / 3, "every third piece adds health");
		stand(context, 396, 0, -90, 0);
		context.waitFor(mc -> Game.get().finale >= 0, 100);
		for (int at : new int[] {4, 9, 13, 20, 27}) {
			context.waitFor(mc -> Game.get().clock - Game.get().finale > at, 400);
			context.takeScreenshot("finale_" + at);
		}
		context.waitFor(mc -> Game.get().finale < 0 && Game.get().playing(), 400);
		check(context.computeOnClient(mc -> Game.get().won && Game.get().stage == 8), "after the ending everybody stays where they are");
		context.waitTicks(60);
		context.takeScreenshot("after");
		stand(context, 392, 0, -90, 0);
		context.waitTicks(60);
		check(context.computeOnClient(mc -> Game.get().finale) < 0, "the ending does not start again");
	}

	/** Leaves in the middle of a fight and comes back. */
	private static void reopened(ClientGameTestContext context, TestWorldSave save) {
		try (TestSingleplayerContext world = save.open()) {
			context.waitFor(mc -> Game.get() != null && Game.get().clock >= 0, 2400);
			context.waitFor(mc -> Game.get().playing(), 200);
			context.waitTicks(20);
			check(context.computeOnClient(mc -> Game.get().stage) == 2, "a fight that was left starts again from its bell");
			check(context.computeOnClient(mc -> Game.get().hero.figure.pos.distance(Game.get().canyon.checkpoint(2)) < 15), "coming back starts at the last checkpoint");
			context.takeScreenshot("reopened");
		}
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
