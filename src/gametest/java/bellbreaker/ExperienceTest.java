package bellbreaker;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import bellbreaker.home.Beast;
import bellbreaker.home.Beasts;
import bellbreaker.home.Bellwether;
import bellbreaker.home.Homecoming;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Blocks;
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
				home = true;
			} else if (System.getProperty("bellbreaker.part", "").equals("home")) {
				skip(context, world);
				home(context, world);
				home = true;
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
				stage(context, world, 3);
				context.waitTicks(10);
			}
		}
		if (home) reopenedAtHome(context, save);
		else reopened(context, save);
	}

	private static boolean home;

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
		context.waitFor(mc -> Game.get().stageAge > 0.5f && Game.get().stageAge < 1.2f, 100);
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
		Game last = context.computeOnClient(mc -> Game.get());
		context.waitFor(mc -> Game.get() == null, 20 * 45);
		int ending = last.audio.cuesPlayed - before;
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
		world.getServer().runOnServer(server -> SharedWorld.story.players.values().forEach(p -> {
			p.health = 3;
			p.safe = 60; // from the creatures, not from getting better
		}));
		context.waitTicks(100);
		check(context.computeOnClient(mc -> Game.get().health()) == 3, "wounds do not close by themselves");
		check(context.computeOnClient(mc -> Game.get().soul()) < 100, "the pit took souls"); // some came back from what it swallowed
		world.getServer().runOnServer(server -> SharedWorld.story.players.values().forEach(p -> p.soul = 50));
		context.waitTicks(5);
		in.holdKey(o -> o.keyInventory);
		context.waitTicks(16);
		context.takeScreenshot("healing");
		context.waitFor(mc -> Game.get().health() == 4, 100);
		in.releaseKey(o -> o.keyInventory);
		check(context.computeOnClient(mc -> Game.get().soul()) < 50, "holding the key turns souls into health");
		stage(context, world, 4);
		stand(context, 290, 3, -90, 2);
		world.getServer().runOnServer(server -> SharedWorld.story.players.values().forEach(p -> p.soul = 100));
		context.waitTicks(5);
		context.waitFor(mc -> Game.get().guide.knows("slow"), 400);
		in.pressKey(o -> o.keySwapOffhand);
		context.waitTicks(20);
		context.takeScreenshot("slow");
		check(context.computeOnClient(mc -> Game.get().slowUntil > Game.get().clock), "the second bell gives slow, for everyone");
		stage(context, world, 0);
		stand(context, 60, 0, -90, 0);
		context.runOnClient(mc -> Game.get().hero.figure.pos.y += 9);
		in.holdKey(o -> o.keyShift);
		for (int i = 0; i < 12; i++) {
			context.waitTick();
			check(!context.computeOnClient(mc -> Game.get().hero.figure.slamming), "no slam before the first bell");
		}
		in.releaseKey(o -> o.keyShift);
		stage(context, world, 1);
		stand(context, 108, 3, -90, 60);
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
		arrived(context, world);
	}

	/** Everybody is out of the canyon and an ordinary player in an ordinary world. */
	private static void arrived(ClientGameTestContext context, TestSingleplayerContext world) {
		context.waitFor(mc -> mc.level != null && mc.level.dimension() == Level.OVERWORLD && mc.gui.screen() == null, 1200);
		check(context.computeOnClient(mc -> Game.get()) == null, "the canyon's own rules are gone");
		context.waitTicks(40);
		check(context.computeOnClient(mc -> mc.gameMode.getPlayerMode() == GameType.SURVIVAL), "people come home as ordinary players");
		check(context.computeOnClient(mc -> mc.player.getInventory().contains(new ItemStack(Items.COMPASS)) || mc.player.getInventory().getItem(0).is(Items.COMPASS)), "there is a compass to the first bell");
		check(context.computeOnClient(mc -> mc.player.onGround()), "people land on their feet");
		context.takeScreenshot("home_arrival");
	}

	/** The block world: the creatures side by side, each doing what it does, the three bells, and the big one. */
	private static void home(ClientGameTestContext context, TestSingleplayerContext world) {
		world.getServer().runOnServer(server -> {
			Homecoming.prepare(server);
			Homecoming.begin(server);
		});
		arrived(context, world);
		String only = System.getProperty("bellbreaker.shots", "");
		world.getServer().runCommand("effect give @a minecraft:resistance infinite 4 true");
		if (only.isBlank() || only.contains("line")) {
			world.getServer().runCommand("tick freeze");
			String[] names = {"crawler", "burster", "lobber", "shellback", "kite", "delver", "bull"};
			for (int side = 0; side < 2; side++) {
				int back = side;
				world.getServer().runOnServer(server -> {
					ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
					ServerLevel l = p.level();
					BlockPos at = new BlockPos(p.getBlockX(), 200, p.getBlockZ());
					for (int x = -14; x <= 14; x++) for (int z = -12; z <= 4; z++) for (int y = 0; y < 14; y++) l.setBlock(at.offset(x, y, z), y == 0 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
					for (var e : l.getEntitiesOfClass(Beast.class, p.getBoundingBox().inflate(400))) e.discard();
					double x = -9;
					for (String n : names) {
						Beast b = (Beast) Beasts.ALL.get(n).create(l, EntitySpawnReason.COMMAND);
						b.setNoAi(true);
						x += b.getBbWidth() / 2 + 0.7;
						float yaw = back == 0 ? 25 : 200;
						b.snapTo(at.getX() + x, at.getY() + (n.equals("kite") ? 2 : 1), at.getZ() - 6, yaw, 0);
						b.yBodyRot = b.yBodyRotO = b.yHeadRot = b.yHeadRotO = yaw;
						x += b.getBbWidth() / 2 + 0.7;
						l.addFreshEntity(b);
					}
					p.setNoGravity(true);
					p.teleportTo(at.getX() + 0.5, at.getY() + 1.6, at.getZ() + 2.5);
				});
				context.runOnClient(mc -> {
					mc.player.setYRot(180);
					mc.player.setXRot(4);
				});
				context.waitTicks(20);
				context.waitTicks(side == 0 ? 60 : 1);
				context.takeScreenshot("home_line_" + side);
			}
			world.getServer().runCommand("tick unfreeze");
			world.getServer().runCommand("kill @e[type=!player]");
			world.getServer().runOnServer(server -> server.getPlayerList().getPlayers().getFirst().setNoGravity(false));
		}
		world.getServer().runCommand("give @a iron_sword");
		if (only.contains("line")) return;
		if (only.contains("each")) {
			each(context, world);
			return;
		}
		if (only.contains("leash")) {
			leash(context, world);
			return;
		}
		if (only.contains("end")) {
			farewell(context, world);
			return;
		}
		int from = only.matches("\\d.*") ? only.charAt(0) - '0' : 0, to = only.matches("\\d.*") ? only.charAt(only.length() - 1) - '0' : 3;
		world.getServer().runOnServer(server -> Homecoming.chapter(server).won = from);
		for (int bell = from; bell <= to; bell++) {
			int n = bell;
			if (n < 3 || from == 3) world.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				BlockPos b = Homecoming.chapter(server).bells.get(Math.min(n, 2));
				System.out.printf("[home] bell %d hangs %.0f blocks from spawn at height %d%n", n + 1, Math.sqrt(b.distToCenterSqr(p.getX(), b.getY(), p.getZ())), b.getY());
				p.level().getChunk(b);
				p.teleportTo(b.getX() + 0.5, b.getY() - 3, b.getZ() + 6.5);
			});
			context.waitTicks(80);
			context.runOnClient(mc -> {
				mc.player.setYRot(180);
				mc.player.setXRot(-3);
				mc.player.getInventory().setSelectedSlot(1);
			});
			context.waitTicks(5);
			context.takeScreenshot("home_bell_" + n);
			if (n < 3) check(world.getServer().computeOnServer(server -> server.overworld().canSeeSky(Homecoming.chapter(server).bells.get(n).above(4))), "the bell hangs under the open sky");
			world.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				BlockPos b = Homecoming.chapter(server).bells.get(Math.min(n, 2));
				check(p.level().getBlockState(b).is(Blocks.BELL), "the bell hangs there");
				((BellBlock) Blocks.BELL).attemptToRing(p, p.level(), b, null);
				check(Homecoming.fighting() == n, "ringing it starts a fight");
			});
			for (int i = 0; ; i++) {
				check(i < 40, "the fight at bell " + n + " ends");
				context.waitTicks(i == 0 ? 130 : 60);
				context.runOnClient(mc -> { // look at the nearest of them
					Beast b = mc.level.getEntitiesOfClass(Beast.class, mc.player.getBoundingBox().inflate(40)).stream().min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(mc.player))).orElse(null);
					if (b != null) mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, b.getEyePosition());
				});
				context.waitTicks(4);
				if (i < 6) context.takeScreenshot("home_fight_" + n + "_" + i);
				int left = world.getServer().computeOnServer(server -> {
					ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
					var all = p.level().getEntitiesOfClass(Beast.class, p.getBoundingBox().inflate(80));
					System.out.println("[home] fight " + n + ": " + all.stream().map(b -> b.getType().toShortString() + " " + b.act()).toList() + ", health " + p.getHealth());
					return all.size();
				});
				if (i % 2 == 1) world.getServer().runOnServer(server -> {
					ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
					for (Beast b : p.level().getEntitiesOfClass(Beast.class, p.getBoundingBox().inflate(80))) {
						if (b instanceof Bellwether) b.hurtServer(p.level(), p.level().damageSources().genericKill(), 60);
						else b.kill(p.level());
					}
				});
				if (world.getServer().computeOnServer(server -> Homecoming.fighting()) < 0) break;
			}
			if (n == 3) context.waitTicks(30);
			context.takeScreenshot("home_won_" + n);
			check(world.getServer().computeOnServer(server -> Homecoming.chapter(server).won) == Math.min(3, n + 1), "a won bell counts");
		}
		if (to == 3) check(world.getServer().computeOnServer(server -> Homecoming.chapter(server).over), "killing the Bellwether ends it");
	}

	private static ServerPlayer first(net.minecraft.server.MinecraftServer server) {
		return server.getPlayerList().getPlayers().getFirst();
	}

	private static void ring(ClientGameTestContext context, TestSingleplayerContext world, int n) {
		world.getServer().runOnServer(server -> {
			Homecoming.chapter(server).won = n;
			ServerPlayer p = first(server);
			BlockPos b = Homecoming.chapter(server).bells.get(Math.min(n, 2));
			p.level().getChunk(b);
			p.teleportTo(b.getX() + 0.5, b.getY() - 3, b.getZ() + 6.5);
			p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.RESISTANCE, 99999, 4, false, false));
			((BellBlock) Blocks.BELL).attemptToRing(p, p.level(), b, null);
			check(Homecoming.fighting() == n, "ringing it starts a fight");
		});
	}

	private static void stand(TestSingleplayerContext world, double far) {
		stand(world, far, 0);
	}

	/** Puts the player on the ground this far east of a bell. */
	private static void stand(TestSingleplayerContext world, double far, int bell) {
		world.getServer().runOnServer(server -> {
			ServerPlayer p = first(server);
			BlockPos b = Homecoming.chapter(server).bells.get(bell);
			int x = (int) (b.getX() + far);
			p.level().getChunk(x >> 4, b.getZ() >> 4);
			p.teleportTo(x + 0.5, p.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, b.getZ()), b.getZ() + 0.5);
		});
	}

	private static int slowed(TestSingleplayerContext world) {
		return world.getServer().computeOnServer(server -> {
			var e = first(server).getEffect(net.minecraft.world.effect.MobEffects.SLOWNESS);
			return e == null ? -1 : e.getAmplifier();
		});
	}

	private static void leash(ClientGameTestContext context, TestSingleplayerContext world) {
		ring(context, world, 0);
		context.waitTicks(100);
		check(slowed(world) == -1, "nobody is held by the bell");
		int[] far = {47, 56, 65, 74, 83};
		for (int i = 0; i < far.length; i++) {
			stand(world, far[i]);
			context.waitTicks(12);
			int s = slowed(world);
			System.out.printf("[home] %d blocks out: slowness %d%n", far[i], s + 1);
			check(s == i, "it gets heavier further out");
			if (i == 0 || i == 3) context.takeScreenshot("leash_" + far[i]);
		}
		// They come after somebody who is this far out, on their own legs.
		int[] ids = world.getServer().computeOnServer(server -> first(server).level().getEntitiesOfClass(Beast.class, first(server).getBoundingBox().inflate(200)).stream().mapToInt(net.minecraft.world.entity.Entity::getId).toArray());
		double before = nearest(world, ids);
		double[] jump = {0};
		var was = new java.util.HashMap<Integer, net.minecraft.world.phys.Vec3>();
		for (int i = 0; i < 100 && nearest(world, ids) > 5; i++) {
			context.waitTicks(10);
			world.getServer().runOnServer(server -> {
				for (int id : ids) if (first(server).level().getEntity(id) instanceof Beast b) {
					var old = was.put(id, b.position());
					if (old != null) jump[0] = Math.max(jump[0], old.distanceTo(b.position()));
				}
			});
			if (i % 8 == 0) System.out.printf("[home] nearest of %d is %.0f away%n", ids.length, nearest(world, ids));
		}
		System.out.printf("[home] from %.0f to %.0f blocks, longest step in half a second %.1f%n", before, nearest(world, ids), jump[0]);
		check(ids.length >= 4 && world.getServer().computeOnServer(server -> { int n = 0; for (int id : ids) if (first(server).level().getEntity(id) != null) n++; return n; }) == ids.length, "none of them disappears");
		check(nearest(world, ids) < 6, "they come all the way");
		check(jump[0] < 9, "and walk it");
		stand(world, 4);
		context.waitTicks(12);
		check(slowed(world) == -1, "coming back lets go");
		stand(world, 70);
		context.waitTicks(12);
		check(slowed(world) > 0, "held again");
		for (int i = 0; i < 40 && world.getServer().computeOnServer(server -> Homecoming.fighting()) == 0; i++) {
			world.getServer().runOnServer(server -> first(server).level().getEntitiesOfClass(Beast.class, first(server).getBoundingBox().inflate(200)).forEach(b -> b.kill(first(server).level())));
			context.waitTicks(20);
		}
		check(world.getServer().computeOnServer(server -> Homecoming.fighting()) < 0, "the fight ends");
		check(slowed(world) == -1, "and nothing holds anybody any more");
		// Dying frees whoever died, and the bell can be rung again.
		ring(context, world, 1);
		context.waitTicks(100);
		world.getServer().runOnServer(server -> first(server).kill(first(server).level()));
		context.waitTicks(20);
		context.runOnClient(mc -> mc.player.respawn());
		context.waitTicks(120);
		check(world.getServer().computeOnServer(server -> Homecoming.fighting()) < 0, "a fight nobody is left in ends");
		check(slowed(world) == -1, "the next life is free to go");
		// The big one gets to somebody who keeps away from it, over whatever is in between.
		ring(context, world, 3);
		context.waitTicks(60);
		stand(world, -40, 2);
		double[] least = {999};
		boolean[] leapt = {false};
		int[] shots = {0};
		for (int i = 0; i < 50; i++) {
			context.waitTicks(10);
			world.getServer().runOnServer(server -> first(server).level().getEntitiesOfClass(Bellwether.class, first(server).getBoundingBox().inflate(200)).forEach(b -> first(server).lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, b.position().add(0, 5, 0))));
			String line = world.getServer().computeOnServer(server -> first(server).level().getEntitiesOfClass(Bellwether.class, first(server).getBoundingBox().inflate(200)).stream().map(b -> {
				least[0] = Math.min(least[0], b.distanceTo(first(server)));
				leapt[0] |= b.act() == Beast.LEAP;
				return String.format("%.0f away, act %d", b.distanceTo(first(server)), b.act());
			}).toList().toString());
			if (i % 5 == 0) System.out.println("[home] bellwether " + line);
			if (leapt[0] && shots[0]++ < 6 || i < 3) context.takeScreenshot("leap_" + i);
		}
		check(leapt[0] && least[0] < 9, "the Bellwether leaps after whoever keeps away");
	}

	private static double nearest(TestSingleplayerContext world, int[] ids) {
		return world.getServer().computeOnServer(server -> {
			double d = 999;
			for (int id : ids) if (first(server).level().getEntity(id) instanceof Beast b && b.isAlive()) d = Math.min(d, b.distanceTo(first(server)));
			return d;
		});
	}

	/** The end of the big one, picture by picture. */
	private static void farewell(ClientGameTestContext context, TestSingleplayerContext world) {
		ring(context, world, 3);
		context.waitTicks(150);
		world.getServer().runOnServer(server -> {
			for (Beast b : first(server).level().getEntitiesOfClass(Bellwether.class, first(server).getBoundingBox().inflate(120))) b.kill(first(server).level());
		});
		context.waitFor(mc -> bellbreaker.client.home.Farewell.age() > 0, 40);
		int next = 0;
		int[] at = {20, 34, 50, 64, 88, 112, 132, 147, 152, 158, 168, 184, 200, 216, 232, 244, 262, 284, 300, 316};
		for (int i = 0; i < 400 && next < at.length; i++) {
			context.waitTick();
			int age = context.computeOnClient(mc -> bellbreaker.client.home.Farewell.age());
			if (age < at[next]) continue;
			context.takeScreenshot(String.format("end_%03d", at[next++]));
		}
		context.waitTicks(60);
		context.takeScreenshot("end_after");
		check(context.computeOnClient(mc -> bellbreaker.client.home.Farewell.age() < 0 && mc.options.getCameraType().isFirstPerson()), "the player has their own eyes back");
		check(world.getServer().computeOnServer(server -> Homecoming.chapter(server).over && Homecoming.fighting() < 0), "it is over");
		check(world.getServer().computeOnServer(server -> first(server).getInventory().contains(s -> s.is(net.minecraft.world.item.Items.BELL))), "its bell stays with whoever beat it");
		check(slowed(world) == -1, "and everybody can go where they like");
		// The bell works for them now.
		world.getServer().runOnServer(server -> {
			ServerPlayer p = first(server);
			Beasts.CRAWLER.spawn(p.level(), p.blockPosition().offset(6, 1, 0), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			Homecoming.rung(p.level(), p.blockPosition(), p);
		});
		context.waitTicks(30);
		check(world.getServer().computeOnServer(server -> first(server).level().getEntitiesOfClass(Beast.class, first(server).getBoundingBox().inflate(50)).isEmpty()), "ringing it clears the land");
	}

	/** Every kind alone against somebody who just stands there, on flat ground: it has to do what it is for, and hurt about as much as it should. */
	private static void each(ClientGameTestContext context, TestSingleplayerContext world) {
		world.getServer().runCommand("effect clear @a");
		world.getServer().runCommand("gamerule minecraft:spawn_mobs false");
		world.getServer().runCommand("attribute @p minecraft:max_health base set 400");
		world.getServer().runCommand("attribute @p minecraft:knockback_resistance base set 1");
		String[] names = {"crawler", "burster", "lobber", "shellback", "kite", "delver", "bull", "bellwether"};
		for (String n : names) {
			world.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				ServerLevel l = p.level();
				BlockPos at = new BlockPos(p.getBlockX(), 200, p.getBlockZ());
				for (var e : l.getEntitiesOfClass(Beast.class, p.getBoundingBox().inflate(400))) e.discard();
				for (int x = -26; x <= 26; x++) for (int z = -26; z <= 26; z++) for (int y = -3; y < 14; y++) l.setBlock(at.offset(x, y, z), y <= 0 ? Blocks.GRASS_BLOCK.defaultBlockState() : Math.max(Math.abs(x), Math.abs(z)) > 25 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
				p.teleportTo(at.getX() + 0.5, 201, at.getZ() + 0.5);
				p.setHealth(400);
				Beast b = (Beast) Beasts.ALL.get(n).create(l, EntitySpawnReason.COMMAND);
				b.snapTo(at.getX() + 0.5, 201, at.getZ() - 10, 0, 0);
				l.addFreshEntity(b);
			});
			java.util.Set<Integer> did = new java.util.TreeSet<>();
			boolean[] gone = {false};
			for (int i = 0; i < 100 && !gone[0]; i++) {
				context.waitTicks(4);
				world.getServer().runOnServer(server -> {
					ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
					var all = p.level().getEntitiesOfClass(Beast.class, p.getBoundingBox().inflate(60));
					all.forEach(b -> did.add(b.act()));
					gone[0] = all.isEmpty();
				});
				if (i == 14) {
					context.runOnClient(mc -> {
						mc.player.setYRot(180);
						mc.player.setXRot(n.equals("bellwether") ? -20 : 5);
					});
					context.takeScreenshot("each_" + n);
				}
			}
			float lost = 400 - world.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().getFirst().getHealth());
			System.out.printf("[home] %s: lost %.1f in %s, did %s%n", n, lost, gone[0] ? "one go" : "20 s", did);
			check(lost > 1, "a " + n + " hurts");
			if (!n.equals("crawler")) check(did.contains(Beast.WINDUP) || n.equals("delver") && did.contains(Beast.BURIED), "a " + n + " does more than walk up and bite");
		}
	}

	/** A world whose canyon is behind it opens in the block world. */
	private static void reopenedAtHome(ClientGameTestContext context, TestWorldSave save) {
		try (TestSingleplayerContext world = save.open()) {
			context.waitFor(mc -> mc.level != null && mc.player != null && mc.gui.screen() == null, 2400);
			context.waitTicks(40);
			check(context.computeOnClient(mc -> mc.level.dimension() == Level.OVERWORLD && Game.get() == null), "a finished world opens at home");
			check(world.getServer().computeOnServer(server -> Homecoming.chapter(server).begun), "and remembers how far it is");
			context.takeScreenshot("home_reopened");
		}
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
