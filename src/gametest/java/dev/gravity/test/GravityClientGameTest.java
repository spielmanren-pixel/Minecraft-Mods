package dev.gravity.test;

import com.mojang.blaze3d.platform.InputConstants;
import dev.gravity.Mastery;
import dev.gravity.Moves;
import dev.gravity.Stance;
import dev.gravity.Telekinesis;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.zombie.Zombie;

/** Plays the mod with a real client and real buttons, because player movement and drawing only exist there. */
public class GravityClientGameTest implements FabricClientGameTest {
	private static final AtomicLong SLOWEST_TICK = new AtomicLong();
	private static final AtomicLong SLOWEST_CLIENT = new AtomicLong();
	private static final AtomicInteger INSIDE = new AtomicInteger();
	private static volatile String where = "";
	private ClientGameTestContext context;
	private TestSingleplayerContext world;

	@Override
	public void runTest(final ClientGameTestContext context) {
		this.context = context;
		probe();
		context.runOnClient(client -> {
			client.options.tutorialStep = TutorialSteps.NONE;
			client.options.enableVsync().set(false);
			client.options.framerateLimit().set(260);
		});
		context.getInput().resizeWindow(1280, 720);
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			this.world = singleplayer;
			singleplayer.getConnection().waitForChunksRender();
			this.command("time set noon");
			this.command("difficulty normal");
			this.command("gamerule spawn_mobs false");
			this.command("gamemode survival @a");
			this.command("effect give @a resistance infinite 4 true");
			this.world.getServer().runOnServer(server -> Mastery.add(this.player(), 2200));

			this.scene("orbit", this::orbit);
			this.scene("throwing", this::throwing);
			this.scene("hammer", this::hammer);
			this.scene("wall", this::wall);
			this.scene("friendly", this::friendly);
			this.scene("surf", this::surf);
			this.scene("leap", this::leap);
			this.scene("jet", this::jet);
			this.scene("zip", this::zip);
			this.scene("flow", this::flow);
			this.scene("poses", this::poses);
			this.scene("tunnel", this::tunnel);
			this.scene("meteor", this::meteor);
			this.scene("singularity", this::singularity);
			this.scene("craterKeepsUp", this::craterKeepsUp);
			this.scene("insideHole", this::insideHole);
		}
	}

	/** Runs one scene and reports the longest the game stood still in it, and any time somebody was inside a block. */
	private void scene(final String name, final Runnable scene) {
		SLOWEST_TICK.set(0L);
		SLOWEST_CLIENT.set(0L);
		INSIDE.set(0);
		scene.run();
		System.out.printf("[gravity] %s: slowest server tick %.0f ms, client tick %.0f ms, %d ticks inside a block %s%n", name, SLOWEST_TICK.get() / 1.0E6, SLOWEST_CLIENT.get() / 1.0E6, INSIDE.get(), INSIDE.get() > 0 ? where : "");
	}

	private static void probe() {
		long[] started = new long[2];
		ServerTickEvents.START_SERVER_TICK.register(server -> started[0] = System.nanoTime());
		ServerTickEvents.END_SERVER_TICK.register(server -> SLOWEST_TICK.accumulateAndGet(System.nanoTime() - started[0], Math::max));
		ClientTickEvents.START_CLIENT_TICK.register(client -> started[1] = System.nanoTime());
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			SLOWEST_CLIENT.accumulateAndGet(System.nanoTime() - started[1], Math::max);
			if (client.player != null && !client.level.noCollision(client.player, client.player.getBoundingBox().deflate(0.06))) {
				INSIDE.incrementAndGet();
				where = client.player.position() + " riding " + client.player.getVehicle();
			}
		});
	}

	/** A long wall at an angle, a ledge and a wall too high to hop, all met at full speed. */
	private void flow() {
		this.reset();
		this.course();
		this.command("fill 4 -60 5 4 -50 60 stone_bricks");
		this.run(-25.0F);
		boolean skimmed = false;
		for (int i = 0; i < 24; i++) {
			this.context.waitTick();
			if (i == 9) {
				this.shot("skim");
				this.thirdPerson(true);
			} else if (i == 14) {
				this.shot("skim_third_person");
				this.thirdPerson(false);
			}

			skimmed |= this.context.computeOnClient(client -> client.player.getX() > 3.3);
		}

		double after = this.speed();
		System.out.printf("[gravity] %.2f left of 1.60 after a wall%n", after);
		check(skimmed, "never got to the wall");
		check(after > 0.8, "the wall ate the speed: " + after);
		this.stopRunning();

		this.course();
		this.command("fill -4 -60 14 4 -59 60 stone_bricks");
		this.run(0.0F);
		this.thirdPerson(true);
		double slowest = 9.0;
		for (int i = 0; i < 14; i++) {
			this.context.waitTick();
			if (i >= 6 && i <= 12) {
				this.shot("vault_" + i);
			}

			slowest = Math.min(slowest, this.speed());
		}

		this.thirdPerson(false);
		double far = this.context.computeOnClient(client -> client.player.getZ());
		System.out.printf("[gravity] over a ledge at %.2f or more, to z %.1f%n", slowest, far);
		check(far > 15.0 && this.speed() > 0.8, "stuck at the ledge, z " + far + " speed " + this.speed());
		this.stopRunning();

		this.course();
		this.command("fill -4 -60 14 4 -54 60 stone_bricks");
		this.run(0.0F);
		this.thirdPerson(true);
		double top = -60.0;
		for (int i = 0; i < 30; i++) {
			this.context.waitTick();
			if (i == 10 || i == 12 || i == 15) {
				this.shot("climb_" + i);
			}

			top = Math.max(top, this.y());
		}

		this.thirdPerson(false);
		System.out.printf("[gravity] up a wall to y %.1f, then z %.1f at %.2f%n", top, this.context.computeOnClient(client -> client.player.getZ()), this.speed());
		check(top > -55.0, "did not get up the wall: " + top);
		this.stopRunning();
	}

	private void course() {
		this.command("fill -12 -61 -4 12 -61 60 grass_block");
		this.command("fill -12 -60 -4 12 -45 30 air");
		this.command("fill -12 -60 31 12 -45 60 air");
	}

	/** Sent off at speed, the way a swing would. */
	private void run(final float yaw) {
		this.command("tp @p 0.5 -60 0.5 " + yaw + " 0");
		this.context.waitTicks(4);
		this.context.getInput().holdKey(options -> options.keyJump);
		this.context.getInput().holdKey(options -> options.keyUp);
		this.world.getServer().runOnServer(server -> Moves.coast(this.player(), net.minecraft.world.phys.Vec3.directionFromRotation(0.0F, yaw).scale(1.6).add(0.0, 0.35, 0.0)));
	}

	private void stopRunning() {
		this.context.getInput().releaseKey(options -> options.keyJump);
		this.context.getInput().releaseKey(options -> options.keyUp);
		this.reset();
	}

	private void thirdPerson(final boolean on) {
		this.context.runOnClient(client -> client.options.setCameraType(on ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON));
	}

	/** The mark on a wall, a block top and a mob, and what winding up looks like from outside. */
	private void poses() {
		this.reset();
		this.command("fill -6 -60 16 6 -48 17 deepslate_bricks");
		this.look(0.0F, -12.0F);
		this.context.getInput().holdKey(InputConstants.KEY_R);
		this.context.waitTicks(4);
		this.shot("mark_wall");
		this.context.waitTicks(24);
		this.shot("mark_wound");
		this.look(0.0F, 14.0F);
		this.shot("mark_ground");
		this.thirdPerson(true);
		this.look(20.0F, 4.0F);
		this.context.waitTicks(4);
		this.shot("wind_third_person");
		this.thirdPerson(false);
		this.look(0.0F, -50.0F);
		this.shot("mark_sky");
		this.command("summon zombie 0 -60 9 {NoAI:1b,equipment:{head:{id:\"minecraft:iron_helmet\"}}}");
		this.look(0.0F, 4.0F);
		this.context.waitTicks(6);
		this.shot("mark_prey");
		this.command("clear @p");
		this.context.waitTicks(3);
		this.context.getInput().releaseKey(InputConstants.KEY_R);
	}

	/** Surfing in a place that is two blocks high, and out against an overhang. */
	private void tunnel() {
		this.reset();
		// Two high here, three high further on, and a roof that comes down again at the end.
		this.command("fill -3 -61 -3 3 -56 30 stone");
		this.command("fill 0 -60 -2 0 -59 28 air");
		this.command("fill 0 -58 4 0 -58 20 air");
		this.command("tp @p 0.5 -60 0.5 0 0");
		this.context.waitTicks(5);
		this.context.getInput().pressKey(InputConstants.KEY_B);
		this.context.waitTicks(4);
		check(this.context.computeOnClient(client -> client.player.getVehicle() == null && client.player.getY() >= -60.0), "surfing where nobody fits");
		this.command("tp @p 0.5 -60 5.5 0 0");
		this.context.waitTicks(3);
		this.context.getInput().pressKey(InputConstants.KEY_B);
		this.context.waitTicks(4);
		check(this.context.computeOnClient(client -> client.player.getVehicle() != null), "not surfing");
		this.context.getInput().holdKey(options -> options.keyUp);
		double furthest = 0.0;
		for (int i = 0; i < 40; i++) {
			this.context.waitTick();
			furthest = Math.max(furthest, this.context.computeOnClient(client -> client.player.getZ()));
			if (i == 6) {
				this.shot("tunnel");
			}
		}

		this.context.getInput().releaseKey(options -> options.keyUp);
		System.out.printf("[gravity] surfed through a tunnel to z %.1f%n", furthest);
		check(furthest > 14.0, "stuck in the tunnel at " + furthest);
		check(INSIDE.get() == 0, "inside a block for " + INSIDE.get() + " ticks at " + where);
		this.command("tp @p 0.5 -40 0.5 0 0");
		this.command("fill -3 -61 -3 3 -61 30 grass_block");
		this.command("fill -3 -60 -3 3 -56 30 air");
		this.context.waitTicks(2);
	}

	private void orbit() {
		this.reset();
		this.frameTime("nothing going on");
		this.command("setblock 0 -60 4 iron_block");
		this.look(0.0F, 15.0F);
		this.context.getInput().pressKey(options -> options.keyUse);
		this.context.waitTicks(1);
		this.shot("rip_a");
		this.context.waitTicks(1);
		this.shot("rip_b");
		this.context.waitTicks(1);
		this.shot("rip_c");
		this.reset();
		this.command("setblock -3 -60 6 grass_block");
		this.command("setblock -2 -60 6 slime_block");
		this.command("setblock -1 -60 6 tnt");
		this.command("setblock 0 -60 6 copper_block");
		this.command("setblock 1 -60 6 packed_ice");
		this.command("setblock 2 -60 6 magma_block");
		this.command("setblock 3 -60 6 glass");
		for (int x = -3; x <= 3; x++) {
			this.look((float)-Math.toDegrees(Math.atan2(x, 6.0)), 11.0F);
			this.use();
		}

		this.look(0.0F, 5.0F);
		this.context.waitTicks(12);
		check(this.held() == 7, "expected 7 blocks in orbit, not " + this.held());
		check(
			this.context.computeOnClient(client -> client.player.getAttachedOrElse(Telekinesis.HELD_IDS, List.of()).size()) == 7,
			"the client does not know what is held, so it cannot draw the beams"
		);
		this.shot("orbit");
		this.frameTime("7 blocks in orbit");
		this.context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
		this.context.waitTicks(8);
		this.shot("orbit_third_person");
		this.context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
	}

	private void throwing() {
		this.command("summon zombie 0 -60 14 {NoAI:1b,equipment:{head:{id:\"minecraft:iron_helmet\"}}}");
		this.look(0.0F, 2.0F);
		this.context.waitTicks(8);
		this.shot("target");
		this.context.getInput().pressKey(options -> options.keyAttack);
		this.context.waitTicks(3);
		this.shot("throw");
		this.context.waitTicks(1);
		this.shot("throw_b");
		this.context.waitTicks(2);
		this.shot("throw_c");
		this.context.getInput().holdKeyFor(options -> options.keyAttack, 25);
		this.context.waitTicks(5);
		check(this.held() < 4, "rapid fire left " + this.held());
		check(this.zombiesUnhurt() == 0, "seven blocks and not one hit");
		this.command("kill @e[type=!player]");
	}

	private void hammer() {
		this.reset();
		this.command("fill -2 -60 6 2 -60 6 stone_bricks");
		this.sweep(-2, 2);
		this.stance(Stance.HAMMER);
		for (int x = -2; x <= 2; x += 2) {
			this.command("summon zombie " + x + " -60 5 {NoAI:0b,equipment:{head:{id:\"minecraft:iron_helmet\"}}}");
		}

		this.look(0.0F, -65.0F);
		this.context.waitTicks(10);
		this.look(0.0F, 35.0F);
		this.context.waitTicks(1);
		this.shot("hammer");
		this.context.waitTicks(6);
		check(this.zombiesUnhurt() < 3, "the slam hurt nobody");
	}

	private void wall() {
		this.reset();
		this.command("fill -3 -60 6 4 -60 6 oak_planks");
		this.sweep(-3, 4);
		this.stance(Stance.WALL);
		this.command("summon skeleton 0 -60 14 {equipment:{mainhand:{id:\"minecraft:bow\"},head:{id:\"minecraft:iron_helmet\"}}}");
		this.look(0.0F, 0.0F);
		this.context.waitTicks(15);
		this.shot("wall");
		this.command("effect clear @a resistance");
		this.context.waitTicks(80);
		check(this.world.getServer().computeOnServer(server -> this.player().getHealth() >= this.player().getMaxHealth()), "an arrow got through the wall");
		this.command("effect give @a resistance infinite 4 true");
	}

	private void friendly() {
		this.reset();
		this.stance(Stance.ORBIT);
		this.command("summon pig 0 -60 6");
		this.context.waitTicks(3);
		this.look(0.0F, 12.0F);
		this.use();
		this.context.waitTicks(10);
		check(this.held() == 1, "did not grab the pig");
		this.shot("pig");
	}

	private void surf() {
		this.reset();
		this.command("setblock 0 -60 4 mossy_cobblestone");
		this.look(0.0F, 20.0F);
		this.use();
		this.context.waitTicks(4);
		this.context.getInput().pressKey(InputConstants.KEY_B);
		this.context.waitTicks(4);
		check(this.context.computeOnClient(client -> client.player.isPassenger()), "not surfing");
		this.look(0.0F, -12.0F);
		double start = this.context.computeOnClient(client -> client.player.getZ());
		this.context.getInput().holdKey(options -> options.keyUp);
		double worstStep = 0.0;
		double lastStep = 0.0;
		double lastZ = start;
		for (int i = 0; i < 40; i++) {
			this.context.waitTick();
			double z = this.context.computeOnClient(client -> client.player.getZ());
			if (i > 15) {
				worstStep = Math.max(worstStep, Math.abs(z - lastZ - lastStep));
			}

			lastStep = z - lastZ;
			lastZ = z;
		}

		check(lastZ - start > 15.0, "only surfed " + (lastZ - start));
		check(worstStep < 0.35, "the ride stutters by " + worstStep);
		this.context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_BACK));
		this.look(70.0F, 12.0F);
		this.context.waitTicks(6);
		this.shot("surf");
		this.context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
		this.context.getInput().releaseKey(options -> options.keyUp);
		double height = this.y();
		this.context.getInput().holdKeyFor(options -> options.keyJump, 2);
		check(this.peak(15) - height > 2.0, "the leap off was feeble");
		this.context.waitTicks(80);
	}

	private void leap() {
		this.reset();
		double ground = this.y();
		this.look(0.0F, 90.0F);
		this.context.getInput().pressKey(options -> options.keyAttack);
		double height = this.peak(20) - ground;
		check(height > 3.0, "pushing off the ground only reached " + height);
		this.context.waitTicks(30);
	}

	private void jet() {
		this.reset();
		this.command("fill -6 -60 -8 6 -53 22 water");
		this.command("tp @p 0.5 -57 18.5 0 0");
		this.context.waitTicks(4);
		this.look(0.0F, 0.0F);
		double start = this.context.computeOnClient(client -> client.player.getZ());
		this.context.getInput().pressKey(options -> options.keyAttack);
		this.context.waitTicks(5);
		this.shot("jet");
		this.context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
		this.context.getInput().pressKey(options -> options.keyAttack);
		this.context.waitTicks(5);
		this.shot("jet_front");
		this.context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
		this.context.waitTicks(8);
		double moved = start - this.context.computeOnClient(client -> client.player.getZ());
		System.out.printf("[gravity] two underwater pushes went %.1f blocks%n", moved);
		check(moved > 10.0, "two underwater pushes only went " + moved);
	}

	private void zip() {
		this.reset();
		this.command("fill -2 -60 22 2 -50 24 deepslate_bricks");
		this.look(0.0F, -12.0F);
		double start = this.context.computeOnClient(client -> client.player.getZ());
		this.shot("idle");
		this.context.getInput().pressKey(InputConstants.KEY_R);
		this.context.waitTicks(5);
		check(this.context.computeOnClient(client -> client.player.hasAttached(Moves.ZIP_TO)), "the client cannot see the zip line");
		this.shot("zip");
		this.context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_BACK));
		this.context.waitTicks(2);
		this.shot("zip_third_person");
		this.context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
		this.context.waitTicks(20);
		double moved = this.context.computeOnClient(client -> client.player.getZ()) - start;
		check(moved > 14.0, "only zipped " + moved);
		this.reset();
		this.command("setblock 0 -48 12 stone");
		// Aims well below it, at nothing but sky.
		this.look(0.0F, -30.0F);
		this.context.getInput().pressKey(InputConstants.KEY_R);
		this.context.waitTicks(3);
		check(this.context.computeOnClient(client -> client.player.hasAttached(Moves.ZIP_TO)), "a tap should find the block above the crosshair");
		this.context.waitTicks(30);
		this.reset();
		this.command("setblock 0 -48 12 stone");
		// The TNT from earlier left a crater further out.
		this.command("fill -4 -61 25 4 -61 90 grass_block");
		this.command("fill -4 -60 25 4 -50 90 air");
		this.command("tp @p 0.5 -56 0.5 0 -30");
		this.context.waitTick();
		this.look(0.0F, -30.0F);
		this.context.getInput().pressKey(InputConstants.KEY_R);
		for (int i = 0; i < 30 && !this.coasting(); i++) {
			this.context.waitTick();
		}

		check(this.coasting(), "the swing never let go");
		this.context.getInput().holdKey(options -> options.keyJump);
		this.context.waitTicks(3);
		double fast = this.speed();
		this.shot("coast");
		this.context.waitTicks(30);
		double later = this.speed();
		this.context.getInput().releaseKey(options -> options.keyJump);
		System.out.printf("[gravity] speed %.2f, and %.2f after 30 ticks of hopping%n", fast, later);
		if (later < fast * 0.5) {
			this.shot("stopped");
			System.out.println("[gravity] stopped: " + this.context.computeOnClient(client -> client.player.position() + " water " + client.player.isInWater() + " collided " + client.player.horizontalCollision + " coasting " + client.player.getAttachedOrElse(Moves.COASTING, false)
				+ " ahead " + client.level.getBlockState(client.player.blockPosition().south()) + " / " + client.level.getBlockState(client.player.blockPosition().south().above())));
		}

		check(later > fast * 0.5, "the speed is gone: " + fast + " to " + later);
		this.context.waitTicks(30);
		check(!this.coasting() && this.speed() < 0.1, "standing still should stop it: " + this.speed());
		this.reset();
		// Nothing up there to hold on to, so nothing should happen.
		this.look(0.0F, -80.0F);
		this.context.getInput().holdKey(InputConstants.KEY_R);
		this.context.waitTicks(32);
		this.shot("wind_up");
		this.context.getInput().releaseKey(InputConstants.KEY_R);
		this.context.waitTicks(6);
		check(this.y() < -59.5 && !this.context.computeOnClient(client -> client.player.hasAttached(Moves.ZIP_TO)), "zipped into thin air");
		// Far enough to need winding up.
		this.command("fill -4 -60 74 4 -30 75 deepslate_bricks");
		this.look(0.0F, -12.0F);
		this.context.getInput().holdKey(InputConstants.KEY_R);
		this.context.waitTicks(24);
		this.shot("wind_up_far");
		this.context.getInput().releaseKey(InputConstants.KEY_R);
		int missing = 0;
		for (int i = 0; i < 45; i++) {
			this.context.waitTick();
			missing += this.context.computeOnClient(GravityClientGameTest::undrawn);
			if (i == 14) {
				this.shot("far_zip");
			}
		}

		double flown = this.context.computeOnClient(client -> client.player.getZ());
		System.out.printf("[gravity] zipped %.0f blocks, %d chunk pieces missing from view%n", flown, missing);
		check(flown > 60.0, "a wound up zip only went " + flown);
		check(missing <= 3, missing + " chunk pieces were in view but not drawn");
		this.command("fill -4 -60 74 4 -30 75 air");
		this.reset();
		this.command("summon zombie 0 -60 14 {equipment:{head:{id:\"minecraft:iron_helmet\"}}}");
		this.look(0.0F, 3.0F);
		this.context.getInput().pressKey(InputConstants.KEY_R);
		this.awaitHits();
		check(this.zombiesUnhurt() == 0, "the smash missed: " + this.zombies());
		this.context.waitTicks(2);
		this.shot("smash");
	}

	private boolean coasting() {
		return this.context.computeOnClient(client -> client.player.getAttachedOrElse(Moves.COASTING, false));
	}

	private double speed() {
		return this.context.computeOnClient(client -> client.player.getDeltaMovement().horizontalDistance());
	}

	private void meteor() {
		this.reset();
		this.command("fill -8 -61 -8 8 -61 8 grass_block");
		this.command("summon zombie 2 -60 3 {equipment:{head:{id:\"minecraft:iron_helmet\"}}}");
		this.command("tp @p 0.5 -36 0.5 0 80");
		this.context.waitTicks(2);
		this.look(0.0F, 75.0F);
		this.context.getInput().holdKey(options -> options.keyAttack);
		this.context.waitTicks(9);
		this.shot("meteor_dive");
		for (int i = 0; i < 40 && !this.context.computeOnClient(client -> client.player.onGround()); i++) {
			this.context.waitTick();
		}

		this.context.waitTicks(3);
		this.shot("meteor_impact");
		this.context.getInput().releaseKey(options -> options.keyAttack);
		this.awaitHits();
		check(this.zombiesUnhurt() == 0, "the meteor hurt nobody: " + this.zombies());
		this.reset();
		this.command("tp @p 0.5 -36 0.5 0 80");
		this.context.waitTicks(2);
		this.look(0.0F, 75.0F);
		double from = this.context.computeOnClient(client -> client.player.getZ());
		this.context.getInput().holdKey(options -> options.keyAttack);
		this.context.waitTicks(6);
		this.context.getInput().holdKey(options -> options.keyShift);
		this.context.waitTicks(14);
		this.context.getInput().releaseKey(options -> options.keyAttack);
		this.context.getInput().releaseKey(options -> options.keyShift);
		this.shot("slam_cancel");
		double skimmed = this.context.computeOnClient(client -> client.player.getZ()) - from;
		System.out.printf("[gravity] a cancelled slam went %.1f blocks%n", skimmed);
		check(skimmed > 8.0, "a cancelled slam only went " + skimmed);
		this.context.waitTicks(20);
		this.reset();
		this.command("fill -8 -61 -8 8 -61 8 grass_block");
		this.command("tp @p 0.5 -30 0.5 0 60");
		this.context.waitTicks(2);
		this.context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
		this.look(0.0F, 60.0F);
		this.context.getInput().holdKey(options -> options.keyAttack);
		this.context.waitTicks(8);
		this.look(0.0F, 0.0F);
		this.shot("dive_third_person");
		for (int i = 0; i < 40 && !this.context.computeOnClient(client -> client.player.onGround()); i++) {
			this.context.waitTick();
		}

		this.look(0.0F, -15.0F);
		this.shot("land_a");
		this.context.waitTicks(2);
		this.shot("land_b");
		this.context.getInput().releaseKey(options -> options.keyAttack);
		this.frameTime("a meteor crater");
		this.context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
	}

	/** The hole has to show up while the black hole is eating it, not once it is gone. */
	private void craterKeepsUp() {
		this.reset();
		this.command("gamemode creative @a");
		this.command("time set noon");
		this.command("fill -18 -60 -6 18 -46 30 stone");
		this.command("fill -18 -45 -6 18 -45 30 grass_block");
		this.command("fill -18 -44 -6 18 -30 30 air");
		// The kind of ground that is hard work: things that fall, flow, pop off and wander about.
		this.command("fill -18 -52 -6 18 -50 30 gravel");
		this.command("fill -18 -47 4 -4 -45 30 sand");
		this.command("fill 5 -47 8 12 -45 20 water");
		this.command("fill -3 -44 -2 4 -44 30 short_grass");
		for (int i = 0; i < 40; i++) {
			this.command("summon zombie " + (i % 8 * 3 - 10) + " -44 " + (18 + i / 8 * 2) + " {equipment:{head:{id:\"minecraft:iron_helmet\"}}}");
		}

		this.command("tp @p 0.5 -44 -4.5 0 12");
		this.context.waitTicks(40);
		List<Long> sections = this.context.computeOnClient(client -> client.levelRenderer.viewArea() == null ? List.<Long>of() : java.util.stream.Stream.of(new BlockPos(0, -46, 12), new BlockPos(-3, -46, 12), new BlockPos(0, -46, 17), new BlockPos(-3, -46, 17), new BlockPos(0, -50, 12), new BlockPos(-3, -50, 12)).map(p -> net.minecraft.core.SectionPos.asLong(p)).distinct().toList());
		java.util.Map<Long, Object> meshes = new java.util.HashMap<>();
		java.util.Map<Long, Integer> pending = new java.util.HashMap<>();
		java.util.Map<Long, Integer> blocks = new java.util.HashMap<>();
		this.context.getInput().pressKey(InputConstants.KEY_H);
		int worst = 0;
		int gone = -1;
		double slowest = 0.0;
		double frames = 0.0;
		double busy = 0.0;
		double longest = 0.0;
		StringBuilder log = new StringBuilder();
		for (int i = 0; i < 230; i++) {
			this.context.waitTick();
			double frame = this.context.computeOnClient(client -> client.getFrameTimeNs() / 1.0E6);
			frames += frame;
			longest = Math.max(longest, frame);
			double tick = this.world.getServer().computeOnServer(server -> server.getTickTimesNanos()[(server.getTickCount() + 99) % 100] / 1.0E6);
			slowest = Math.max(slowest, tick);
			if (tick > 15.0) {
				log.append(String.format(" [%d: %.0f ms]", i, tick));
			}

			busy += tick;
			boolean alive = this.context.computeOnClient(client -> client.level.getEntitiesOfClass(dev.gravity.Singularity.class, client.player.getBoundingBox().inflate(64.0)).size() > 0);
			if (!alive && i > 30 && gone < 0) {
				gone = i;
			}

			for (long section : sections) {
				int solid = this.context.computeOnClient(client -> {
					int count = 0;
					BlockPos from = net.minecraft.core.SectionPos.of(section).origin();
					for (BlockPos pos : BlockPos.betweenClosed(from, from.offset(15, 15, 15))) {
						count += client.level.getBlockState(pos).isAir() ? 0 : 1;
					}

					return count;
				});
				Object mesh = this.context.computeOnClient(client -> client.levelRenderer.viewArea().getRenderSectionAt(net.minecraft.core.SectionPos.of(section).center()).getSectionMesh());
				blocks.put(section, solid);
				// A redraw can land in the same tick as the change, so ask the game what it still has to redraw.
				if (mesh != meshes.put(section, mesh) || !this.context.computeOnClient(client -> isStale(client, section))) {
					pending.put(section, 0);
				} else if (pending.merge(section, 1, Integer::sum) > worst) {
					worst = pending.get(section);
					where = "section " + net.minecraft.core.SectionPos.of(section).toShortString() + " at " + i;
				}
			}

			if (i % 15 == 0) {
				log.append(' ').append(i).append(':').append(blocks.values().stream().mapToInt(Integer::intValue).sum());
			}

			if (i == 120 || i == 165) {
				this.shot("crater_" + i);
			}
		}

		check(gone > 0 && worst <= 10, "drawing fell " + worst + " ticks behind in " + where + ", gone at " + gone);
		this.shot("crater_after");
		System.out.printf("[gravity] crater: gone at %d, drawing at most %d ticks behind, server %.1f ms a tick and %.0f at worst, frames %.1f ms, longest %.0f ms, blocks%s%n", gone, worst, busy / 230, slowest, frames / 230, longest, log);
	}

	/** Whether what is drawn there is older than the blocks. */
	/** How many pieces of the world are in view but left out of the drawing. */
	private static int undrawn(final net.minecraft.client.Minecraft client) {
		if (((dev.gravity.client.mixin.OcclusionAccessor)client.levelRenderer.sectionOcclusionGraph()).gravitygauntlet$needsFrustumUpdate().get()) {
			// The next frame will see to it.
			return 0;
		}

		List<net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection> wanted = new java.util.ArrayList<>();
		client.levelRenderer.sectionOcclusionGraph().addSectionsInFrustum(client.gameRenderer.mainCamera().getCullFrustum(), wanted, new java.util.ArrayList<>());
		java.util.Set<Object> drawn = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
		drawn.addAll(client.levelRenderer.visibleSections());
		wanted.removeIf(drawn::contains);
		return wanted.size();
	}

	/** Standing right inside a black hole: never in a block, never dropped into the pit, and out in the open afterwards. */
	private void insideHole() {
		this.reset();
		this.command("gamemode creative @a");
		this.command("fill -18 -63 -18 18 -61 18 stone");
		this.command("fill -18 -60 -18 18 -45 18 stone");
		this.command("fill -18 -44 -18 18 -30 18 air");
		this.command("tp @p 0.5 -44 0.5 0 80");
		this.context.waitTicks(30);
		this.command("gamemode survival @a");
		this.context.getInput().pressKey(InputConstants.KEY_H);
		int inside = 0;
		int stale = 0;
		int missing = 0;
		double lowest = 0.0;
		double drop = 0.0;
		double before = this.y();
		StringBuilder log = new StringBuilder();
		for (int i = 0; i < 230; i++) {
			this.context.waitTick();
			if (i == 20) {
				this.look(0.0F, 10.0F);
			}

			double y = this.y();
			int left = this.context.computeOnClient(GravityClientGameTest::undrawn);
			missing += left;
			if (left > 0) {
				log.append(" [").append(i).append(": ").append(left).append(" missing]");
			}

			drop = Math.max(drop, before - y);
			before = y;
			lowest = i > 175 ? lowest : Math.min(lowest, y + 44.0);
			boolean stuck = this.context.computeOnClient(client -> !client.level.noCollision(client.player, client.player.getBoundingBox().deflate(0.01)));
			boolean late = this.context.computeOnClient(client -> isStale(client, net.minecraft.core.SectionPos.asLong(client.player.blockPosition().below())));
			inside += stuck ? 1 : 0;
			stale += late ? 1 : 0;
			if (i % 8 == 0 || stuck) {
				log.append(String.format(" %d:%.1f%s%s", i, y + 44.0, stuck ? "!" : "", late ? "~" : ""));
			}

			if (i == 60 || i == 130 || i == 182 || i == 200) {
				this.shot("inside_" + i);
			}
		}

		System.out.printf("[gravity] insideHole: %d ticks in a block, %d ticks over ground still being redrawn, " + missing + " pieces not drawn, lowest %.1f, fastest drop %.2f, end %.1f %s%n", inside, stale, lowest, drop, before + 44.0, log);
		check(inside == 0, "stuck in a block for " + inside + " ticks");
		check(lowest > -1.0, "fell " + -lowest + " into the pit");
		check(missing <= 3, missing + " chunk pieces were in view but not drawn");
	}

	private static boolean isStale(final net.minecraft.client.Minecraft client, final long section) {
		try {
			var shown = client.levelRenderer.viewArea().getRenderSectionAt(net.minecraft.core.SectionPos.of(section).center());
			if (!client.levelRenderer.visibleSections().contains(shown)) {
				// Out of sight, so the game leaves it for later.
				return false;
			}

			Object tracker = find(client.levelExtractor, "net.minecraft.client.SectionUpdateTracker");
			return ((net.minecraft.client.SectionUpdateTracker)tracker).getDirtyState(section).isDirty()
				|| shown.hasCompileTaskScheduled();
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private static Object find(final Object owner, final String type) throws ReflectiveOperationException {
		for (java.lang.reflect.Field field : owner.getClass().getDeclaredFields()) {
			if (field.getType().getName().equals(type)) {
				field.setAccessible(true);
				return field.get(owner);
			}
		}

		throw new NoSuchFieldException(type + " in " + owner.getClass());
	}

	private void singularity() {
		this.reset();
		this.command("gamemode creative @a");
		this.command("fill -12 -60 6 12 -57 26 grass_block");
		this.command("fill -5 -56 16 -5 -53 16 oak_log");
		this.command("fill -7 -53 14 -3 -51 18 oak_leaves");
		for (int i = -2; i <= 2; i++) {
			this.command("summon zombie " + i * 2 + " -56 " + (12 + i) + " {equipment:{head:{id:\"minecraft:iron_helmet\"}}}");
		}

		this.command("tp @p 0.5 -56 -9.5 0 6");
		this.context.runOnClient(client -> client.player.getAbilities().flying = true);
		this.context.waitTicks(4);
		this.context.getInput().pressKey(InputConstants.KEY_H);
		this.context.waitTicks(80);
		this.shot("singularity");
		this.frameTime("singularity");
		this.command("time set midnight");
		this.context.waitTicks(10);
		this.shot("singularity_night");
		this.context.waitTicks(68);
		for (int i = 0; i < 4; i++) {
			this.context.waitTicks(3);
			this.shot("nova_" + i);
		}
		this.context.waitTicks(40);
	}

	/** Drawing here happens on the CPU, so only the differences between these numbers mean anything. */
	private void frameTime(final String what) {
		double total = 0.0;
		for (int i = 0; i < 15; i++) {
			this.context.waitTick();
			total += this.context.computeOnClient(client -> client.getFrameTimeNs()) / 1.0E6;
		}

		System.out.printf("[gravity] %.1f ms per frame, %s%n", total / 15, what);
	}

	/** Back to the origin, alone, with empty hands. */
	private void reset() {
		this.command("kill @e[type=!player]");
		this.command("clear @p");
		this.context.waitTicks(12);
		this.command("fill -12 -60 -12 12 -50 24 air");
		this.command("tp @p 0.5 -60 0.5 0 0");
		// Earlier craters.
		this.command("fill -12 -63 -12 12 -62 24 dirt");
		this.command("fill -12 -61 -12 12 -61 24 grass_block");
		this.command("item replace entity @p weapon.mainhand with gravitygauntlet:gravity_gauntlet");
		this.command("kill @e[type=!player]");
		this.context.waitTicks(5);
	}

	/** Holds the button down while turning along a row of blocks six away, like a player would. */
	private void sweep(final int from, final int to) {
		for (int x = from; x <= to; x++) {
			this.look((float)-Math.toDegrees(Math.atan2(x, 6.0)), 11.0F);
			this.use();
		}

		check(this.held() == to - from + 1, "grabbed " + this.held());
	}

	private void stance(final Stance wanted) {
		for (int i = 0; i < 3 && this.world.getServer().computeOnServer(server -> Telekinesis.of(this.player()).stance()) != wanted; i++) {
			this.context.getInput().pressKey(InputConstants.KEY_V);
			this.context.waitTicks(3);
		}

		check(this.world.getServer().computeOnServer(server -> Telekinesis.of(this.player()).stance()) == wanted, "could not get into " + wanted);
	}

	private int held() {
		return this.world.getServer().computeOnServer(server -> Telekinesis.of(this.player()).held().size());
	}

	/** The server can lag behind on a slow machine, so this waits for the hit instead of a set time. */
	private void awaitHits() {
		for (int i = 0; i < 60 && this.zombiesUnhurt() > 0; i++) {
			this.context.waitTick();
		}
	}

	private String zombies() {
		return this.world.getServer().computeOnServer(server -> this.player().position() + " saw " + this.player().level()
			.getEntitiesOfClass(Zombie.class, this.player().getBoundingBox().inflate(30.0)).stream().map(z -> z.position() + " health " + z.getHealth() + " age " + z.tickCount).toList());
	}

	private int zombiesUnhurt() {
		return this.world.getServer().computeOnServer(server ->
			this.player().level().getEntitiesOfClass(Zombie.class, this.player().getBoundingBox().inflate(30.0), z -> z.getHealth() >= z.getMaxHealth()).size()
		);
	}

	private void use() {
		this.context.getInput().pressKey(options -> options.keyUse);
		this.context.waitTicks(2);
	}

	private void look(final float yaw, final float pitch) {
		this.context.runOnClient(client -> {
			client.player.setYRot(yaw);
			client.player.setXRot(pitch);
		});
		this.context.waitTicks(2);
	}

	private double y() {
		return this.context.computeOnClient(client -> client.player.getY());
	}

	private double peak(final int ticks) {
		double peak = this.y();
		for (int i = 0; i < ticks; i++) {
			this.context.waitTick();
			peak = Math.max(peak, this.y());
		}

		return peak;
	}

	private ServerPlayer player() {
		return this.world.getConnection().getServerPlayer();
	}

	private void command(final String command) {
		this.world.getServer().runCommand(command);
	}

	private void shot(final String name) {
		this.context.takeScreenshot(TestScreenshotOptions.of(name).withSize(1280, 720));
	}

	private static void check(final boolean condition, final String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
